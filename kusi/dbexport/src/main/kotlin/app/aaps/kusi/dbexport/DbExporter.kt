package app.aaps.kusi.dbexport

import android.content.Context
import app.aaps.core.data.ue.Action
import app.aaps.core.data.ue.Sources
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.logging.UserEntryLogger
import app.aaps.core.interfaces.maintenance.FileListProvider
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.keys.BooleanNonKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.database.DATABASE_VERSION
import app.aaps.database.di.DatabaseConfig
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * KUSI: db-export. Runs [DbExportJob] in the background, one at a time, and holds the screen's line ([state]) and the
 * list of copies ([copies]). Lives as long as the app, so an export goes on when the screen is left.
 *
 * Reads: the database file (through [DbSnapshot]), the startup-VACUUM marker, the command queue's bolus state and the
 * AAPS folder. Writes: the private staging folder, the AAPS folder's `exports`, one user entry (EXPORT_DATABASES,
 * with the file name only) and log lines without paths or health data.
 *
 * It runs in the process that runs the loop, so nothing it throws may end that process: each job catches
 * [Throwable] (an Error such as OutOfMemoryError too, as the startup VACUUM does), and the scope has a handler for
 * anything that still gets through.
 */
@SingleIn(AppScope::class)
class DbExporter @Inject constructor(
    private val context: Context,
    private val aapsLogger: AAPSLogger,
    private val preferences: Preferences,
    private val commandQueue: CommandQueue,
    private val fileListProvider: FileListProvider,
    private val uel: UserEntryLogger,
    private val databaseConfig: DatabaseConfig
) {

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> aapsLogger.error(LTag.CORE, "KUSI db-export: uncaught ${failure(e)}") }
    )

    /** an export or a delete runs (or waits for [folderLock]): a second one is refused */
    private val busy = AtomicBoolean(false)

    /** one export, delete or listing at a time: the listing deletes left-over part files, never the one an export writes */
    private val folderLock = Mutex()

    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state.asStateFlow()

    private val _copies = MutableStateFlow<List<ExportCopy>?>(null)

    /** the copies in AAPS/exports, newest first; null without an AAPS folder (or before [copiesRead]) */
    val copies: StateFlow<List<ExportCopy>?> = _copies.asStateFlow()

    private val _copiesRead = MutableStateFlow(false)

    /** false until the folder was looked at once, so the screen does not say "No AAPS folder chosen" meanwhile */
    val copiesRead: StateFlow<Boolean> = _copiesRead.asStateFlow()

    private fun setCopies(copies: List<ExportCopy>?) {
        _copies.value = copies
        _copiesRead.value = true
    }

    /** the private folder the copy is made and checked in (no_backup: never in a backup, owner only) */
    val stagingDir: File get() = File(context.noBackupFilesDir, STAGING)

    private fun job(): DbExportJob {
        val live = if (databaseConfig.inMemory) File("") else context.getDatabasePath(databaseConfig.fileName)
        return DbExportJob(
            live = live,
            stagingDir = stagingDir,
            folder = { fileListProvider.ensureExportDirExists()?.let { SafExportFolder(context, it) } },
            snapshot = DbSnapshot(DATABASE_VERSION),
            startupMaintenance = { preferences.get(BooleanNonKey.VacuumInProgress) },
            bolusInQueue = { commandQueue.bolusInQueue() }
        )
    }

    /** Starts an export; false (and nothing happens) while an export or a delete runs */
    fun export(): Boolean {
        if (!busy.compareAndSet(false, true)) return false
        scope.launch {
            try {
                folderLock.withLock {
                    aapsLogger.info(LTag.CORE, "KUSI db-export: start")
                    val outcome = job().run { _state.value = it }
                    _state.value = outcome.state
                    setCopies(outcome.copies)
                    when (val s = outcome.state) {
                        is ExportState.Done   -> {
                            aapsLogger.info(LTag.CORE, "KUSI db-export: done, ${s.bytes / MB} MB, ${s.seconds} s, id ${s.id}, removed ${s.removed}")
                            // the copy is saved: a user entry that cannot be written does not make it a failed export
                            try {
                                uel.log(Action.EXPORT_DATABASES, Sources.Maintenance, note = s.fileName)
                            } catch (e: Exception) {
                                aapsLogger.warn(LTag.CORE, "KUSI db-export: no user entry (${e.javaClass.simpleName})")
                            }
                        }

                        is ExportState.Failed -> aapsLogger.warn(LTag.CORE, "KUSI db-export: not exported, ${s.reason}${s.detail?.let { " (${noPaths(it)})" } ?: ""}")
                        else                  -> Unit
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Throwable, not just Exception: an Error in this optional feature must not end the loop's process
                aapsLogger.error(LTag.CORE, "KUSI db-export: failed, ${failure(e)}")
                _state.value = ExportState.Failed(ExportState.Reason.COPY, e.message ?: e.javaClass.simpleName)
                clearStaging(always = true)
            } finally {
                busy.set(false)
            }
        }
        return true
    }

    /** Deletes every copy in AAPS/exports (only `androidaps-….db` and its part files); false while something runs */
    fun deleteCopies(): Boolean {
        if (!busy.compareAndSet(false, true)) return false
        scope.launch {
            try {
                folderLock.withLock {
                    _state.value = ExportState.Running(ExportState.Step.DELETING, System.currentTimeMillis())
                    val outcome = job().deleteAll()
                    _state.value = outcome.state
                    setCopies(outcome.copies)
                    (outcome.state as? ExportState.Deleted)?.let { aapsLogger.info(LTag.CORE, "KUSI db-export: deleted ${it.count} copies") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                aapsLogger.error(LTag.CORE, "KUSI db-export: delete failed, ${failure(e)}")
                _state.value = ExportState.Failed(ExportState.Reason.WRITE, e.message ?: e.javaClass.simpleName)
            } finally {
                busy.set(false)
            }
        }
        return true
    }

    /**
     * Reads the list of copies again (the screen opens; the owner may have deleted files by USB). It first deletes the
     * part files that a stop of AAPS left in AAPS/exports ([DbExportJob.tidy]); behind [folderLock], so never while an
     * export writes its own part file. While an export or a delete runs, it waits for it.
     */
    fun refreshCopies() {
        scope.launch {
            try {
                folderLock.withLock {
                    val tidied = job().tidy()
                    setCopies(tidied.copies)
                    if (tidied.partsRemoved > 0) aapsLogger.info(LTag.CORE, "KUSI db-export: removed ${tidied.partsRemoved} part files that a stop of AAPS left")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                aapsLogger.warn(LTag.CORE, "KUSI db-export: cannot list copies (${e.javaClass.simpleName})")
                _copiesRead.value = true
            }
        }
    }

    /** At start: a staged copy left by a run that did not end (AAPS stopped) is health data; delete it */
    fun clearStaging() = clearStaging(always = false)

    private fun clearStaging(always: Boolean) {
        if (!always && busy.get()) return
        try {
            DbExportJob.clearStaging(stagingDir)
        } catch (e: Exception) {
            aapsLogger.warn(LTag.CORE, "KUSI db-export: cannot clear staging (${e.javaClass.simpleName})")
        }
    }

    companion object {

        const val STAGING = "kusi_db_export"
        private const val MB = 1024L * 1024

        private val PATH = Regex("""(content|file)://\S+|(?<![\w.])/(?:[^\s/()'"]+/)+[^\s/()'"]*""")

        /** A log line names no path or document URI: SQLite and the storage provider put them into their messages */
        fun noPaths(text: String?): String = text?.replace(PATH, "<path>").orEmpty()

        /** the exception's class, its message without paths and where it was thrown (no stack trace: it may name paths) */
        private fun failure(e: Throwable): String =
            "${e.javaClass.simpleName}: ${noPaths(e.message)}" + (e.stackTrace.firstOrNull()?.let { " at ${it.className.substringAfterLast('.')}.${it.methodName}" } ?: "")
    }
}
