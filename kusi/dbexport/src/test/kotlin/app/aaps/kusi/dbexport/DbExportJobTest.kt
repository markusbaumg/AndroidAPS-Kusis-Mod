package app.aaps.kusi.dbexport

import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.aaps.kusi.dbexport.ExportState.Reason
import app.aaps.kusi.dbexport.ExportState.Step
import app.aaps.kusi.dbexport.LiveDb.Companion.text
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * KUSI: db-export. One export through [DbExportJob] with real SQLite and a plain folder as the AAPS folder: the order
 * of the steps, the checked copy in the folder under its final name, the staged copy gone, the pruning, every
 * refusal before anything is written, and a failed write, read-back or rename that keeps nothing.
 */
class DbExportJobTest {

    @TempDir lateinit var tmp: File

    private val zone = ZoneId.of("Europe/Zurich")
    private val t0 = LocalDateTime.of(2026, 12, 2, 1, 30, 12).atZone(zone).toInstant().toEpochMilli()
    private val name = "androidaps-2026-12-02_013012.db"

    private val exportsDir by lazy { File(tmp, "AAPS/exports").apply { mkdirs() } }
    private val staging by lazy { File(tmp, "no_backup/kusi_db_export") }

    private fun job(
        live: File,
        folder: () -> ExportFolder? = { FileExportFolder(exportsDir) },
        startup: Boolean = false,
        bolus: Boolean = false,
        free: Long = Long.MAX_VALUE
    ) = DbExportJob(
        live = live, stagingDir = staging, folder = folder, snapshot = DbSnapshot(LiveDb.SCHEMA_VERSION),
        startupMaintenance = { startup }, bolusInQueue = { bolus }, freeBytes = { free }, clock = { t0 }, zone = { zone }
    )

    private fun live(rows: Int = 20) = LiveDb(File(tmp, "databases").apply { mkdirs() }).also { it.fill(rows) }

    private fun exportsNames() = exportsDir.list()!!.sorted()

    @Test
    fun `an export saves one checked copy under its final name`() {
        live().use { db ->
            val steps = mutableListOf<Step>()
            val outcome = job(db.file).run { if (steps.lastOrNull() != it.step) steps += it.step }

            val done = outcome.state as ExportState.Done
            assertThat(done.fileName).isEqualTo(name)
            assertThat(steps).containsExactly(Step.CHECKING, Step.COPYING, Step.VERIFYING, Step.SAVING, Step.READING_BACK).inOrder()
            assertThat(exportsNames()).containsExactly(name)
            val saved = File(exportsDir, name)
            assertThat(done.bytes).isEqualTo(saved.length())
            assertThat(done.id).isEqualTo(DbSnapshot.sha256(saved).take(12))
            assertThat(done.removed).isEqualTo(0)
            BundledSQLiteDriver().open(saved.path, SQLITE_OPEN_READONLY).use { c ->
                assertThat(c.text("PRAGMA integrity_check")).isEqualTo("ok")
                assertThat(c.text("PRAGMA user_version")).isEqualTo("36")
                assertThat(db.count("apsResults", c)).isEqualTo(20L)
            }
            // the private staged copy is gone, the folder stays (owner only)
            assertThat(staging.listFiles()).isEmpty()
            assertThat(outcome.copies!!.map { it.name }).containsExactly(name)
            // -Pkusi.dbexport.sampleDir=<dir>: keep the synthetic copy, to feed it to `whatif import` by hand
            System.getProperty("kusi.dbexport.sampleDir")?.let { saved.copyTo(File(File(it).apply { mkdirs() }, name), overwrite = true) }
        }
    }

    @Test
    fun `an export keeps the newest two copies and leaves other files alone`() {
        live().use { db ->
            val older = listOf("androidaps-2026-11-04_080000.db", "androidaps-2026-11-18_200000.db", "androidaps-2026-11-30_141500.db")
            val others = listOf("2026-12-01_120000_Full.json", "2026-12-01_120000_UserEntry.csv")
            (older + others + "androidaps-2026-11-30_141500.db.part").forEach { File(exportsDir, it).writeText("x") }

            val done = job(db.file).run {}.state as ExportState.Done

            assertThat(done.removed).isEqualTo(3)
            assertThat(exportsNames()).containsExactlyElementsIn(others + "androidaps-2026-11-30_141500.db" + name)
        }
    }

    @Test
    fun `a staged copy left by an earlier run is removed`() {
        live().use { db ->
            staging.mkdirs()
            File(staging, "androidaps-2026-11-30_141500.db").writeText("cut short")
            job(db.file).run {}
            assertThat(staging.listFiles()).isEmpty()
        }
    }

    @Test
    fun `refusals before anything is written`() {
        live().use { db ->
            fun refused(j: DbExportJob, reason: Reason) {
                val s = j.run {}.state as ExportState.Failed
                assertThat(s.reason).isEqualTo(reason)
                assertThat(exportsNames()).isEmpty()
                assertThat(staging.listFiles() ?: emptyArray()).isEmpty()
            }
            refused(job(db.file, startup = true), Reason.STARTUP_MAINTENANCE)
            refused(job(db.file, bolus = true), Reason.BOLUS)
            refused(job(db.file, folder = { null }), Reason.NO_FOLDER)
            refused(job(db.file, folder = { throw SecurityException("permission gone") }), Reason.NO_FOLDER)
            refused(job(File(tmp, "nothing.db")), Reason.NO_DATABASE)
            refused(job(db.file, free = 1024), Reason.LOW_SPACE)
        }
    }

    @Test
    fun `low space says how much is needed`() {
        live().use { db ->
            val walBytes = File(db.file.path + "-wal").length()
            val s = job(db.file, free = 100L).run {}.state as ExportState.Failed
            assertThat(s.needBytes).isEqualTo(2 * (db.file.length() + walBytes) + DbExportJob.MARGIN_BYTES)
            assertThat(s.freeBytes).isEqualTo(100L)
        }
    }

    @Test
    fun `a schema the build does not have is refused with both numbers`() {
        LiveDb(File(tmp, "databases").apply { mkdirs() }, userVersion = 35).use { db ->
            db.fill(2)
            val s = job(db.file).run {}.state as ExportState.Failed
            assertThat(s.reason).isEqualTo(Reason.SCHEMA)
            assertThat(s.foundSchema).isEqualTo(35)
            assertThat(s.expectedSchema).isEqualTo(36)
            assertThat(exportsNames()).isEmpty()
            assertThat(staging.listFiles()).isEmpty()
        }
    }

    /** a folder whose writes, reads or renames fail */
    private open inner class Faulty(dir: File) : ExportFolder by FileExportFolder(dir)

    @Test
    fun `a write that fails keeps nothing`() {
        live().use { db ->
            val folder = object : Faulty(exportsDir) {
                override fun output(name: String): OutputStream = object : FilterOutputStream(FileExportFolder(exportsDir).output(name)) {
                    var n = 0L
                    override fun write(b: ByteArray, off: Int, len: Int) {
                        n += len
                        if (n > 8192) throw IOException("disk full")
                        out.write(b, off, len)
                    }
                }
            }
            val s = job(db.file, folder = { folder }).run {}.state as ExportState.Failed
            assertThat(s.reason).isEqualTo(Reason.WRITE)
            assertThat(s.detail).contains("disk full")
            assertThat(exportsNames()).isEmpty()
            assertThat(staging.listFiles()).isEmpty()
        }
    }

    @Test
    fun `a copy that reads back different keeps nothing`() {
        live().use { db ->
            val folder = object : Faulty(exportsDir) {
                override fun input(name: String): InputStream = ByteArrayInputStream(ByteArray(4096))
            }
            val s = job(db.file, folder = { folder }).run {}.state as ExportState.Failed
            assertThat(s.reason).isEqualTo(Reason.WRITE)
            assertThat(s.detail).contains("differs")
            assertThat(exportsNames()).isEmpty()
        }
    }

    @Test
    fun `a rename that fails keeps nothing`() {
        live().use { db ->
            val folder = object : Faulty(exportsDir) {
                override fun rename(from: String, to: String): Boolean = false
            }
            val s = job(db.file, folder = { folder }).run {}.state as ExportState.Failed
            assertThat(s.reason).isEqualTo(Reason.WRITE)
            assertThat(exportsNames()).isEmpty()
        }
    }

    @Test
    fun `delete copies removes only the copies and part files`() {
        listOf("androidaps-2026-11-04_080000.db", "androidaps-2026-11-18_200000.db.part", "2026-12-01_120000_Full.json", "AAPS Halo.zip")
            .forEach { File(exportsDir, it).writeText("x") }
        val outcome = job(File(tmp, "unused.db")).deleteAll()
        assertThat((outcome.state as ExportState.Deleted).count).isEqualTo(2)
        assertThat(exportsNames()).containsExactly("2026-12-01_120000_Full.json", "AAPS Halo.zip")
        assertThat(outcome.copies).isEmpty()
    }

    @Test
    fun `a part file that a stop of AAPS left is removed when the copies are read again`() {
        // AAPS was ended during SAVING or READING_BACK (an update, a reboot): a nearly complete copy of the health data
        // stays as a part file, which the list does not show
        val part = "androidaps-2026-11-30_141500.db.part"
        val others = listOf("androidaps-2026-11-18_200000.db", "2026-12-01_120000_Full.json", "androidaps-2026-11-30_141500.db.part.txt")
        (others + part).forEach { File(exportsDir, it).writeText("x") }

        val tidied = job(File(tmp, "unused.db")).tidy()

        assertThat(tidied.partsRemoved).isEqualTo(1)
        assertThat(exportsNames()).containsExactlyElementsIn(others)
        assertThat(tidied.copies!!.map { it.name }).containsExactly("androidaps-2026-11-18_200000.db")
        // nothing left to tidy, and without a folder (or its permission) nothing happens
        assertThat(job(File(tmp, "unused.db")).tidy().partsRemoved).isEqualTo(0)
        assertThat(job(File(tmp, "unused.db"), folder = { null }).tidy()).isEqualTo(DbExportJob.Tidied(null, 0))
        assertThat(job(File(tmp, "unused.db"), folder = { throw SecurityException("permission gone") }).tidy()).isEqualTo(DbExportJob.Tidied(null, 0))
    }

    @Test
    fun `the list shows the copies newest first, null without a folder`() {
        listOf("androidaps-2026-11-04_080000.db", "androidaps-2026-11-18_200000.db", "2026-12-01_120000_Full.json").forEach { File(exportsDir, it).writeText("x") }
        assertThat(job(File(tmp, "unused.db")).list()!!.map { it.name }).containsExactly("androidaps-2026-11-18_200000.db", "androidaps-2026-11-04_080000.db").inOrder()
        assertThat(job(File(tmp, "unused.db"), folder = { null }).list()).isNull()
    }
}
