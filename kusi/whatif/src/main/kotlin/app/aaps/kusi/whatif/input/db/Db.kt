package app.aaps.kusi.whatif.input.db

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_CREATE
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import java.nio.file.Path

/**
 * Raw SQL on a private copy of the phone database, with the same SQLite engine as the phone
 * (androidx sqlite-bundled). Room and the AAPS database modules are not used: the JVM Room builder has no
 * migrations and writes when it opens (DESIGN 3.2).
 */
class Db private constructor(private val conn: SQLiteConnection) : AutoCloseable {

    fun exec(sql: String) = conn.prepare(sql).use { it.step() }

    fun <T> query(sql: String, vararg args: Any?, row: (SQLiteStatement) -> T): List<T> = conn.prepare(sql).use { st ->
        bind(st, args)
        val out = ArrayList<T>()
        while (st.step()) out += row(st)
        out
    }

    /** Streams rows to [each] without collecting them (the apsResults JSON is ~22 KB a row). */
    fun forEach(sql: String, vararg args: Any?, each: (SQLiteStatement) -> Unit) = conn.prepare(sql).use { st ->
        bind(st, args)
        while (st.step()) each(st)
    }

    fun scalarLong(sql: String, vararg args: Any?): Long? = query(sql, *args) { if (it.isNull(0)) null else it.getLong(0) }.firstOrNull()
    fun scalarText(sql: String, vararg args: Any?): String? = query(sql, *args) { if (it.isNull(0)) null else it.getText(0) }.firstOrNull()

    fun insert(sql: String, vararg args: Any?) = conn.prepare(sql).use { st ->
        bind(st, args)
        st.step()
    }

    fun columns(table: String): List<String> = query("PRAGMA table_info(`$table`)") { it.getText(1) }

    fun tableExists(table: String): Boolean = (scalarLong("SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name = ?", table) ?: 0L) > 0

    private fun bind(st: SQLiteStatement, args: Array<out Any?>) {
        args.forEachIndexed { i, a ->
            val idx = i + 1
            when (a) {
                null       -> st.bindNull(idx)
                is Long    -> st.bindLong(idx, a)
                is Int     -> st.bindLong(idx, a.toLong())
                is Boolean -> st.bindLong(idx, if (a) 1L else 0L)
                is Double  -> st.bindDouble(idx, a)
                is String  -> st.bindText(idx, a)
                else       -> error("cannot bind ${a::class.simpleName}")
            }
        }
    }

    override fun close() = conn.close()

    companion object {

        private val driver by lazy { BundledSQLiteDriver() }

        /** Opens read-write: only ever a private copy (SQLite writes -shm even when opened read-only). */
        fun open(path: Path): Db = Db(driver.open(path.toString(), SQLITE_OPEN_READWRITE))

        fun create(path: Path): Db = Db(driver.open(path.toString(), SQLITE_OPEN_READWRITE or SQLITE_OPEN_CREATE))
    }
}
