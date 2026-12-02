package app.aaps.kusi.dbexport

import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.aaps.database.DATABASE_VERSION
import app.aaps.kusi.dbexport.DbSnapshot.Problem
import app.aaps.kusi.dbexport.DbSnapshot.SnapshotException
import app.aaps.kusi.dbexport.LiveDb.Companion.exec
import app.aaps.kusi.dbexport.LiveDb.Companion.text
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/**
 * KUSI: db-export. [DbSnapshot] against real SQLite (the bundled engine Room uses, its JVM build) on a database with
 * the real schema of this build ([LiveDb]): the copy is checked, a single WAL-free file with the same `user_version`;
 * the live database is not changed, an open writer is neither blocked nor copied; a wrong schema, a non-WAL database
 * and a failed copy leave no file behind.
 */
class DbSnapshotTest {

    @TempDir lateinit var tmp: File

    private val snapshot = DbSnapshot(LiveDb.SCHEMA_VERSION)
    private fun stagingDir() = File(tmp, "staging").apply { mkdirs() }
    private fun out() = File(stagingDir(), "androidaps-2026-12-02_013012.db")

    private fun readOnly(f: File) = BundledSQLiteDriver().open(f.path, SQLITE_OPEN_READONLY)

    @Test
    fun `the fixture is the schema of this build`() {
        // DATABASE_VERSION is what the app passes as the expected schema; the fixture must be that schema's real file
        assertThat(LiveDb.schema.version).isEqualTo(DATABASE_VERSION)
        assertThat(LiveDb.schema.tables).hasSize(21)
    }

    @Test
    fun `a live WAL database becomes one checked file with the same schema`() {
        LiveDb(tmp).use { live ->
            live.fill(rows = 40)
            // the rows are committed, but still only in the -wal file
            assertThat(File(live.file.path + "-wal").length()).isGreaterThan(0L)
            val phases = mutableListOf<DbSnapshot.Phase>()
            val result = snapshot.copy(live.file, out()) { phases += it }

            assertThat(phases).containsExactly(DbSnapshot.Phase.COPYING, DbSnapshot.Phase.CHECKING).inOrder()
            assertThat(result.file).isEqualTo(out())
            assertThat(result.bytes).isEqualTo(out().length())
            assertThat(result.sha256).isEqualTo(DbSnapshot.sha256(out()))
            assertThat(result.sha256).hasLength(64)
            assertThat(result.userVersion).isEqualTo(36)
            // WAL-free single file: rollback journal in the header, no side file
            assertThat(DbSnapshot.headerJournalBytes(out())).isEqualTo(1 to 1)
            DbSnapshot.sideFiles(out()).forEach { assertThat(it.exists()).isFalse() }
            readOnly(out()).use { c ->
                assertThat(c.text("PRAGMA integrity_check")).isEqualTo("ok")
                assertThat(c.text("PRAGMA user_version")).isEqualTo("36")
                assertThat(c.text("PRAGMA journal_mode")).isEqualTo("delete")
                // every table with every committed row, Room's identity hash included
                LiveDb.schema.tables.forEach { t -> assertThat(live.count(t.name, c)).isEqualTo(40L) }
                assertThat(c.text("SELECT identity_hash FROM room_master_table")).isEqualTo(live.writer.text("SELECT identity_hash FROM room_master_table"))
            }
            // opening the copy read-only made no side file either, and VACUUM INTO left no temporary file
            DbSnapshot.sideFiles(out()).forEach { assertThat(it.exists()).isFalse() }
            assertThat(stagingDir().list()!!.toList()).containsExactly(out().name)
        }
    }

    @Test
    fun `the copy is owner only`() {
        LiveDb(tmp).use { live ->
            live.fill(rows = 3)
            snapshot.copy(live.file, out())
            assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(out().toPath()))).isEqualTo("rw-------")
        }
    }

    @Test
    fun `the live database is not changed`() {
        LiveDb(tmp).use { live ->
            live.fill(rows = 25)
            val wal = File(live.file.path + "-wal")
            val dbBefore = DbSnapshot.sha256(live.file)
            val walBefore = DbSnapshot.sha256(wal)
            val sizeBefore = live.file.length() to wal.length()

            snapshot.copy(live.file, out())

            assertThat(DbSnapshot.sha256(live.file)).isEqualTo(dbBefore)
            assertThat(DbSnapshot.sha256(wal)).isEqualTo(walBefore)
            assertThat(live.file.length() to wal.length()).isEqualTo(sizeBefore)
            // and the loop's writer goes on as before
            live.fill(rows = 1)
            assertThat(live.count("glucoseValues")).isEqualTo(26L)
            assertThat(live.writer.text("PRAGMA integrity_check")).isEqualTo("ok")
            assertThat(live.writer.text("PRAGMA journal_mode")).isEqualTo("wal")
        }
    }

    @Test
    fun `an open write transaction is neither blocked nor copied`() {
        LiveDb(tmp).use { live ->
            live.fill(rows = 10)
            // Room's writer is in the middle of a transaction (the loop stores a result) while the copy runs
            live.writer.exec("BEGIN IMMEDIATE")
            repeat(5) { live.writer.exec(LiveDb.schema.tables.first { t -> t.name == "glucoseValues" }.insert(100 + it)) }

            val result = snapshot.copy(live.file, out())

            // the writer commits afterwards, as if nothing happened
            live.writer.exec("COMMIT")
            assertThat(live.count("glucoseValues")).isEqualTo(15L)
            // the copy is the last commit before it: the open transaction is not in it
            readOnly(result.file).use { c -> assertThat(live.count("glucoseValues", c)).isEqualTo(10L) }
        }
    }

    @Test
    fun `a writer committing during the copy keeps going`() {
        LiveDb(tmp).use { live ->
            live.fill(rows = 200)
            val writes = Thread {
                repeat(20) { live.fill(rows = 1) }
            }
            writes.start()
            val result = snapshot.copy(live.file, out())
            writes.join()
            assertThat(live.count("glucoseValues")).isEqualTo(220L)
            readOnly(result.file).use { c ->
                assertThat(c.text("PRAGMA integrity_check")).isEqualTo("ok")
                // a consistent snapshot: every table has the same number of rows (fill writes all tables per commit)
                val counts = LiveDb.schema.tables.map { live.count(it.name, c) }.toSet()
                assertThat(counts).hasSize(1)
                assertThat(counts.single()).isIn(200L..220L)
            }
        }
    }

    @Test
    fun `a database of another schema is refused (Room has not finished migrating)`() {
        LiveDb(tmp, userVersion = 35).use { live ->
            live.fill(rows = 2)
            val e = assertThrows<SnapshotException> { snapshot.copy(live.file, out()) }
            assertThat(e.problem).isEqualTo(Problem.SCHEMA)
            assertThat(e.found).isEqualTo(35)
            assertThat(stagingDir().listFiles()).isEmpty()
        }
    }

    @Test
    fun `a database without WAL is refused (the copy would block the loop's writes)`() {
        LiveDb(tmp, wal = false).use { live ->
            live.fill(rows = 2)
            val e = assertThrows<SnapshotException> { snapshot.copy(live.file, out()) }
            assertThat(e.problem).isEqualTo(Problem.NOT_WAL)
            assertThat(stagingDir().listFiles()).isEmpty()
        }
    }

    @Test
    fun `no database file`() {
        val e = assertThrows<SnapshotException> { snapshot.copy(File(tmp, "androidaps.db"), out()) }
        assertThat(e.problem).isEqualTo(Problem.NO_DATABASE)
        // and the fixture's driver never created it
        assertThat(File(tmp, "androidaps.db").exists()).isFalse()
    }

    @Test
    fun `a failed copy leaves nothing behind`() {
        LiveDb(tmp).use { live ->
            live.fill(rows = 2)
            val target = File(File(tmp, "missing-folder"), "copy.db")
            val e = assertThrows<SnapshotException> { snapshot.copy(live.file, target) }
            assertThat(e.problem).isEqualTo(Problem.COPY)
            assertThat(target.exists()).isFalse()
            DbSnapshot.sideFiles(target).forEach { assertThat(it.exists()).isFalse() }
        }
    }

    @Test
    fun `a copy that fails its check is deleted`() {
        LiveDb(tmp).use { live ->
            live.fill(rows = 2)
            // VACUUM INTO works, but the copy cannot be opened for its check: it must not survive
            val failing = DbSnapshot(LiveDb.SCHEMA_VERSION, open = { path, readOnly ->
                if (path == out().path && readOnly) throw IllegalStateException("cannot open the copy")
                DbSnapshot.bundledOpen(path, readOnly)
            })
            val e = assertThrows<SnapshotException> { failing.copy(live.file, out()) }
            assertThat(e.problem).isEqualTo(Problem.CHECK)
            assertThat(out().exists()).isFalse()
        }
    }

    @Test
    fun `an old copy at the same path is replaced, never mixed`() {
        LiveDb(tmp).use { live ->
            live.fill(rows = 2)
            out().writeText("left over from a run that was cut short")
            File(out().path + "-journal").writeText("x")
            val result = snapshot.copy(live.file, out())
            readOnly(result.file).use { c -> assertThat(c.text("PRAGMA integrity_check")).isEqualTo("ok") }
            assertThat(File(out().path + "-journal").exists()).isFalse()
        }
    }
}
