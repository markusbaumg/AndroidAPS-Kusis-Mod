package app.aaps.kusi.dbexport

import app.aaps.kusi.dbexport.DbSnapshot.Companion.toHex
import app.aaps.kusi.dbexport.ExportState.Failed
import app.aaps.kusi.dbexport.ExportState.Reason
import app.aaps.kusi.dbexport.ExportState.Running
import app.aaps.kusi.dbexport.ExportState.Step
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.ZoneId

/**
 * KUSI: db-export. One export, start to end, on the caller's (background) thread:
 *
 * 1. refuse while the startup VACUUM runs, while a bolus is given or queued, without an AAPS folder, without a
 *    database file, or without room for the copy twice plus [MARGIN_BYTES] (a full disk would stop the loop's own
 *    writes);
 * 2. [DbSnapshot]: the checked copy in the private [stagingDir] (`no_backup`, mode 700, owner-only file);
 * 3. write it to the AAPS folder as `….db.part`, read it back and compare the sha256, then rename it to `….db`;
 * 4. delete the staged copy in every case, and remove older copies so that [ExportNames.KEEP] remain.
 *
 * A part file that a stop of AAPS left behind goes with the next export or the next [tidy] (the screen opens).
 *
 * Never writes to the live database. Nothing here sends, shares or uploads anything.
 */
class DbExportJob(
    private val live: File,
    private val stagingDir: File,
    /** the AAPS folder's `exports`, or null when no AAPS folder is chosen. Called once per run, on this thread. */
    private val folder: () -> ExportFolder?,
    private val snapshot: DbSnapshot,
    private val startupMaintenance: () -> Boolean,
    private val bolusInQueue: () -> Boolean,
    private val freeBytes: (File) -> Long = { it.usableSpace },
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault
) {

    data class Outcome(val state: ExportState, val copies: List<ExportCopy>?)

    fun run(report: (Running) -> Unit): Outcome {
        val started = clock()
        report(Running(Step.CHECKING, started))
        if (startupMaintenance()) return failed(Failed(Reason.STARTUP_MAINTENANCE))
        if (bolusInQueue()) return failed(Failed(Reason.BOLUS))
        if (!live.isFile) return failed(Failed(Reason.NO_DATABASE))
        val target = try {
            folder()
        } catch (e: SecurityException) {
            return failed(Failed(Reason.NO_FOLDER, e.message))
        } ?: return failed(Failed(Reason.NO_FOLDER))

        val liveBytes = live.length() + File(live.path + "-wal").length()
        stagingDir.mkdirs()
        DbSnapshot.ownerOnly(stagingDir)
        clearStaging(stagingDir)
        val need = 2 * liveBytes + MARGIN_BYTES
        val free = freeBytes(stagingDir)
        if (free < need) return Outcome(Failed(Reason.LOW_SPACE, needBytes = need, freeBytes = free), copiesOf(target))

        val name = ExportNames.fileName(clock(), zone())
        val staged = File(stagingDir, name)
        try {
            val result = try {
                snapshot.copy(live, staged) { phase ->
                    report(Running(if (phase == DbSnapshot.Phase.COPYING) Step.COPYING else Step.VERIFYING, started))
                }
            } catch (e: DbSnapshot.SnapshotException) {
                return Outcome(snapshotFailure(e), copiesOf(target))
            }
            val part = ExportNames.partName(name)
            val written = target.create(part) ?: return Outcome(Failed(Reason.WRITE, "cannot create $part"), copiesOf(target))
            try {
                report(Running(Step.SAVING, started, 0))
                val sent = target.output(written).use { out -> copyHashing(staged.inputStream(), out, result.bytes) { report(Running(Step.SAVING, started, it)) } }
                report(Running(Step.READING_BACK, started, 0))
                val back = target.input(written).use { input -> copyHashing(input, OutputStream.nullOutputStream(), result.bytes) { report(Running(Step.READING_BACK, started, it)) } }
                if (sent != result.sha256 || back != result.sha256) throw WriteFailure("the saved copy differs from the checked one")
                if (!target.rename(written, name)) throw WriteFailure("cannot rename $written")
            } catch (e: Exception) {
                target.delete(written)
                return Outcome(Failed(Reason.WRITE, e.message ?: e.javaClass.simpleName), copiesOf(target))
            }
            val removed = ExportNames.toPrune(target.list().map { it.name }).filter { it != name }.count { target.delete(it) }
            val done = ExportState.Done(name, result.bytes, result.sha256.take(12), (clock() - started + 500) / 1000, removed)
            return Outcome(done, copiesOf(target))
        } finally {
            DbSnapshot.deleteWithSideFiles(staged)
        }
    }

    /** "Delete copies": every copy and part file in the export folder, nothing else */
    fun deleteAll(): Outcome {
        val target = try {
            folder()
        } catch (e: SecurityException) {
            return Outcome(Failed(Reason.NO_FOLDER, e.message), null)
        } ?: return Outcome(Failed(Reason.NO_FOLDER), null)
        val count = ExportNames.toDelete(target.list().map { it.name }).count { target.delete(it) }
        return Outcome(ExportState.Deleted(count), copiesOf(target))
    }

    /** the copies in the export folder, newest first (null without a folder) */
    fun list(): List<ExportCopy>? = try {
        folder()?.let { copiesOf(it) }
    } catch (_: SecurityException) {
        null
    }

    data class Tidied(val copies: List<ExportCopy>?, val partsRemoved: Int)

    /**
     * The copies, newest first, after deleting left-over part files. A run that a stop of AAPS cut short (an app
     * update, a reboot, the system ending AAPS) during SAVING or READING_BACK leaves a nearly complete copy of the
     * health data as `….db.part` in shared storage, which the list would not show. Only this class writes these
     * names, so the caller runs this only while no export runs.
     */
    fun tidy(): Tidied {
        val target = try {
            folder()
        } catch (_: SecurityException) {
            null
        } ?: return Tidied(null, 0)
        val removed = target.list().map { it.name }.filter(ExportNames::isPart).count { target.delete(it) }
        return Tidied(copiesOf(target), removed)
    }

    private fun failed(state: Failed) = Outcome(state, list())

    private fun snapshotFailure(e: DbSnapshot.SnapshotException): Failed = when (e.problem) {
        DbSnapshot.Problem.NO_DATABASE -> Failed(Reason.NO_DATABASE)
        DbSnapshot.Problem.NOT_WAL     -> Failed(Reason.NOT_WAL, e.message)
        DbSnapshot.Problem.SCHEMA      -> Failed(Reason.SCHEMA, e.message, foundSchema = e.found, expectedSchema = snapshot.expectedUserVersion)
        DbSnapshot.Problem.COPY        -> Failed(Reason.COPY, e.message)
        DbSnapshot.Problem.CHECK       -> Failed(Reason.CHECK, e.message)
    }

    private class WriteFailure(message: String) : Exception(message)

    companion object {

        /** free space kept on top of the copy (staged + saved), so the loop's own writes never run out of room */
        const val MARGIN_BYTES = 512L * 1024 * 1024

        fun copiesOf(folder: ExportFolder): List<ExportCopy> {
            val all = folder.list().associateBy { it.name }
            return ExportNames.copies(all.keys).mapNotNull { all[it] }
        }

        /** removes whatever an earlier run left in the private staging folder (a copy of health data) */
        fun clearStaging(dir: File) {
            dir.listFiles()?.forEach { it.delete() }
        }

        /** copies [input] to [out], returns the sha256 of what passed; [onPercent] on each whole percent */
        fun copyHashing(input: InputStream, out: OutputStream, total: Long, onPercent: (Int) -> Unit): String {
            val md = MessageDigest.getInstance("SHA-256")
            var done = 0L
            var last = -1
            input.use { s ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    md.update(buf, 0, n)
                    done += n
                    val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 100
                    if (pct != last) {
                        last = pct
                        onPercent(pct)
                    }
                }
            }
            out.flush()
            return md.digest().toHex()
        }
    }
}
