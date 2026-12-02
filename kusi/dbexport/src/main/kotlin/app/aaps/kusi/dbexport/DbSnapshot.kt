package app.aaps.kusi.dbexport

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * KUSI: db-export. One consistent copy of the live AAPS database in a single file, made with SQLite's
 * `VACUUM INTO` (DESIGN D2 of What-If, route B).
 *
 * How it stays away from the loop:
 * - Its own connection, opened **read-only**, through the bundled SQLite that Room uses ([BundledSQLiteDriver]: one
 *   native library per process, so both share SQLite's bookkeeping of the file locks; a second SQLite library in the
 *   same process could drop Room's locks and corrupt the database). Room's connections are never borrowed: a writer
 *   would hold up every loop write for the whole copy, and a Room reader may run with `query_only`, which refuses
 *   `VACUUM INTO`.
 * - Only in WAL mode ([Problem.NOT_WAL] otherwise): a WAL reader never blocks a writer. The copy is one read
 *   transaction, a snapshot of the last commit; a write that commits meanwhile goes on and is not in the copy.
 * - Only when the database has the schema of this build ([Problem.SCHEMA]): a different `user_version` means Room has
 *   not opened or not finished migrating it, and a copy would be of a half-updated or old database.
 * - `VACUUM INTO` builds no temporary database (a plain VACUUM does, which is what ran out of memory at startup); it
 *   writes the copy straight into [out].
 *
 * What it checks on the copy before anyone sees it: `PRAGMA integrity_check` = `ok`, the same `user_version`, rollback
 * journal mode in the file header (bytes 18 and 19 = 1, so the copy needs and makes no `-wal` / `-shm`), no side file
 * next to it. The copy is owner-only (mode 600). Any failure deletes the copy and its side files.
 *
 * Plain JVM code ([java.io.File] and the androidx.sqlite API), so the unit tests run it against real SQLite.
 */
class DbSnapshot(
    /** The schema the copy must have: `DATABASE_VERSION` of `:database:impl` */
    val expectedUserVersion: Int,
    /** Opens a connection; `readOnly` = SQLITE_OPEN_READONLY. Tests may wrap it; the app uses [bundledOpen]. */
    private val open: (path: String, readOnly: Boolean) -> SQLiteConnection = ::bundledOpen,
    private val clock: () -> Long = System::currentTimeMillis
) {

    enum class Problem {

        /** no database file at the path the app opens */
        NO_DATABASE,

        /** the database is not in WAL mode: a copy would block the loop's writes for its whole run */
        NOT_WAL,

        /** `user_version` differs from this build's schema: Room has not opened or not finished migrating it */
        SCHEMA,

        /** `VACUUM INTO` failed (for example disk full) */
        COPY,

        /** the copy failed its checks */
        CHECK
    }

    class SnapshotException(val problem: Problem, message: String, val found: Int? = null, cause: Throwable? = null) : Exception(message, cause)

    enum class Phase { COPYING, CHECKING }

    data class Result(
        val file: File,
        val bytes: Long,
        /** sha256 of the file, lower-case hex; What-If's import id is its first 12 characters */
        val sha256: String,
        val userVersion: Int,
        val copyMs: Long,
        val checkMs: Long
    )

    /**
     * Copies [live] into [out] (which must not exist yet; its folder must exist). On success [out] is a checked,
     * owner-only, single-file database; on any failure [out] and its side files are gone and a [SnapshotException]
     * says why.
     */
    fun copy(live: File, out: File, onPhase: (Phase) -> Unit = {}): Result {
        if (!live.isFile) throw SnapshotException(Problem.NO_DATABASE, "no database file")
        deleteWithSideFiles(out)
        try {
            val t0 = clock()
            onPhase(Phase.COPYING)
            val source = open(live.path, true)
            try {
                // a WAL reader waits for nothing but the short WAL-index recovery; give it time instead of failing
                source.exec("PRAGMA busy_timeout = 5000")
                val mode = source.text("PRAGMA journal_mode")
                if (!mode.equals("wal", ignoreCase = true)) throw SnapshotException(Problem.NOT_WAL, "journal mode $mode")
                val version = source.long("PRAGMA user_version").toInt()
                if (version != expectedUserVersion) throw SnapshotException(Problem.SCHEMA, "schema $version, expected $expectedUserVersion", found = version)
                try {
                    source.prepare("VACUUM INTO ?").use { st ->
                        st.bindText(1, out.path)
                        st.step()
                    }
                } catch (e: Exception) {
                    throw SnapshotException(Problem.COPY, e.message ?: e.javaClass.simpleName, cause = e)
                }
            } finally {
                source.close()
            }
            ownerOnly(out)
            val t1 = clock()
            onPhase(Phase.CHECKING)
            if (headerJournalBytes(out) != 1 to 1) {
                // A copy marked for WAL would make side files when opened. Switch it to a rollback journal once.
                open(out.path, false).use { it.exec("PRAGMA journal_mode = DELETE") }
                deleteSideFiles(out)
            }
            check(out)
            val leftovers = sideFiles(out).filter { it.exists() }
            if (leftovers.isNotEmpty()) throw SnapshotException(Problem.CHECK, "side file ${leftovers.first().name}")
            val sha = sha256(out)
            val t2 = clock()
            return Result(out, out.length(), sha, expectedUserVersion, t1 - t0, t2 - t1)
        } catch (e: SnapshotException) {
            deleteWithSideFiles(out)
            throw e
        } catch (e: Exception) {
            deleteWithSideFiles(out)
            throw SnapshotException(Problem.CHECK, e.message ?: e.javaClass.simpleName, cause = e)
        }
    }

    /** integrity, schema and journal mode of the copy, through a read-only connection (which writes nothing) */
    private fun check(out: File) {
        open(out.path, true).use { c ->
            val integrity = c.allText("PRAGMA integrity_check")
            if (integrity != listOf("ok")) throw SnapshotException(Problem.CHECK, "integrity_check: ${integrity.firstOrNull()?.take(80)}")
            val version = c.long("PRAGMA user_version").toInt()
            if (version != expectedUserVersion) throw SnapshotException(Problem.CHECK, "copy has schema $version", found = version)
            val mode = c.text("PRAGMA journal_mode")
            if (mode.equals("wal", ignoreCase = true)) throw SnapshotException(Problem.CHECK, "copy is in WAL mode")
        }
        if (headerJournalBytes(out) != 1 to 1) throw SnapshotException(Problem.CHECK, "copy header is not rollback mode")
    }

    companion object {

        /** The connection the app uses: the bundled SQLite, read-only or read-write (never create for the source) */
        fun bundledOpen(path: String, readOnly: Boolean): SQLiteConnection =
            BundledSQLiteDriver().open(path, if (readOnly) SQLITE_OPEN_READONLY else SQLITE_OPEN_READWRITE)

        /** the files SQLite may keep next to a database */
        fun sideFiles(db: File): List<File> = listOf("-wal", "-shm", "-journal").map { File(db.path + it) }

        fun deleteSideFiles(db: File) = sideFiles(db).forEach { it.delete() }

        fun deleteWithSideFiles(db: File) {
            db.delete()
            deleteSideFiles(db)
        }

        /** bytes 18 and 19 of the header: 1 = rollback journal, 2 = WAL */
        fun headerJournalBytes(db: File): Pair<Int, Int> =
            RandomAccessFile(db, "r").use { f ->
                if (f.length() < 100) return -1 to -1
                f.seek(18)
                f.read() to f.read()
            }

        /** owner read and write only (600); a folder: owner only (700) */
        fun ownerOnly(f: File) {
            f.setReadable(false, false)
            f.setWritable(false, false)
            f.setExecutable(false, false)
            f.setReadable(true, true)
            f.setWritable(true, true)
            if (f.isDirectory) f.setExecutable(true, true)
        }

        fun sha256(f: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().buffered(1 shl 16).use { input ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().toHex()
        }

        fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

        private fun SQLiteConnection.exec(sql: String) = prepare(sql).use { it.step() }

        private fun SQLiteConnection.text(sql: String): String = prepare(sql).use { st -> if (st.step()) st.getText(0) else "" }

        private fun SQLiteConnection.long(sql: String): Long = prepare(sql).use { st -> if (st.step()) st.getLong(0) else 0L }

        private fun SQLiteConnection.allText(sql: String): List<String> = prepare(sql).use { st ->
            buildList { while (st.step()) add(st.getText(0)) }
        }
    }
}
