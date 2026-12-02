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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * KUSI: db-export. Runs [DbExportJob] in the background, one at a time, and holds the screen's line ([state]) and the
 * list of copies ([copies]). Lives as long as the app, so an export goes on when the screen is left.
 *
 * Reads: the database file (through [DbSnapshot]), the startup-VACUUM marker, the command queue's bolus state and the
 * AAPS folder. Writes: the private staging folder, the AAPS folder's `exports`, one user entry (EXPORT_DATABASES,
 * with the file name only) and log lines without paths or health data.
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val busy = AtomicBoolean(false)

    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state.asStateFlow()

    private val _copies = MutableStateFlow<List<ExportCopy>?>(null)

    /** the copies in AAPS/exports, newest first; null before the first look or without an AAPS folder */
    val copies: StateFlow<List<ExportCopy>?> = _copies.asStateFlow()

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
                aapsLogger.info(LTag.CORE, "KUSI db-export: start")
                val outcome = job().run { _state.value = it }
                _state.value = outcome.state
                outcome.copies?.let { _copies.value = it }
                when (val s = outcome.state) {
                    is ExportState.Done   -> {
                        aapsLogger.info(LTag.CORE, "KUSI db-export: done, ${s.bytes / MB} MB, ${s.seconds} s, id ${s.id}, removed ${s.removed}")
                        uel.log(Action.EXPORT_DATABASES, Sources.Maintenance, note = s.fileName)
                    }

                    is ExportState.Failed -> aapsLogger.warn(LTag.CORE, "KUSI db-export: not exported, ${s.reason}${s.detail?.let { " (${noPaths(it)})" } ?: ""}")
                    else                  -> Unit
                }
            } catch (e: Exception) {
                aapsLogger.error(LTag.CORE, "KUSI db-export: failed, ${failure(e)}")
                _state.value = ExportState.Failed(ExportState.Reason.COPY, e.message ?: e.javaClass.simpleName)
                DbExportJob.clearStaging(stagingDir)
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
                _state.value = ExportState.Running(ExportState.Step.DELETING, System.currentTimeMillis())
                val outcome = job().deleteAll()
                _state.value = outcome.state
                _copies.value = outcome.copies
                (outcome.state as? ExportState.Deleted)?.let { aapsLogger.info(LTag.CORE, "KUSI db-export: deleted ${it.count} copies") }
            } catch (e: Exception) {
                aapsLogger.error(LTag.CORE, "KUSI db-export: delete failed, ${failure(e)}")
                _state.value = ExportState.Failed(ExportState.Reason.WRITE, e.message ?: e.javaClass.simpleName)
            } finally {
                busy.set(false)
            }
        }
        return true
    }

    /** Reads the list of copies again (the screen opens; the owner may have deleted files by USB) */
    fun refreshCopies() {
        if (busy.get()) return
        scope.launch {
            try {
                _copies.value = job().list()
            } catch (e: Exception) {
                aapsLogger.warn(LTag.CORE, "KUSI db-export: cannot list copies (${e.javaClass.simpleName})")
            }
        }
    }

    /** At start: a staged copy left by a run that did not end (AAPS stopped) is health data; delete it */
    fun clearStaging() {
        if (busy.get()) return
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
        private fun failure(e: Exception): String =
            "${e.javaClass.simpleName}: ${noPaths(e.message)}" + (e.stackTrace.firstOrNull()?.let { " at ${it.className.substringAfterLast('.')}.${it.methodName}" } ?: "")
    }
}
