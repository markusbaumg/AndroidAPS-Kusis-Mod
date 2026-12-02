package app.aaps.kusi.dbexport

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.SQLITE_OPEN_CREATE
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * A stand-in for the phone's live database: the real Room schema of this build (`36.json` of `:database:impl`, all
 * 21 tables with their indexes and Room's master table), in WAL mode, `user_version` 36, with synthetic rows. The
 * [writer] stays open like Room's writer connection, so committed rows sit in the `-wal` file and are not
 * checkpointed into the main file: the copy must read them from the WAL.
 */
class LiveDb(dir: File, val userVersion: Int = SCHEMA_VERSION, wal: Boolean = true) : AutoCloseable {

    val file = File(dir, "androidaps.db")
    val writer: SQLiteConnection = BundledSQLiteDriver().open(file.path, SQLITE_OPEN_READWRITE or SQLITE_OPEN_CREATE)

    init {
        writer.exec(if (wal) "PRAGMA journal_mode = WAL" else "PRAGMA journal_mode = DELETE")
        // the phone never checkpoints on its own while the test looks: keep WAL frames in the -wal file
        writer.exec("PRAGMA wal_autocheckpoint = 0")
        schema.statements.forEach { writer.exec(it) }
        writer.exec("PRAGMA user_version = $userVersion")
    }

    /** [rows] synthetic rows in every table (each column a neutral value of its type) */
    fun fill(rows: Int) {
        writer.exec("BEGIN IMMEDIATE")
        schema.tables.forEach { t -> repeat(rows) { k -> writer.exec(t.insert(k)) } }
        writer.exec("COMMIT")
    }

    fun count(table: String, c: SQLiteConnection = writer): Long = c.prepare("SELECT count(*) FROM `$table`").use { it.step(); it.getLong(0) }

    override fun close() = writer.close()

    class Table(val name: String, private val columns: List<Column>) {

        fun insert(k: Int): String {
            val cols = columns.filterNot { it.autoId }
            return "INSERT INTO `$name` (${cols.joinToString { "`${it.name}`" }}) VALUES (${cols.joinToString { it.value(k) }})"
        }
    }

    class Column(val name: String, private val affinity: String, val autoId: Boolean) {

        fun value(k: Int): String = when (affinity) {
            "INTEGER" -> (1_700_000_000_000L + k * 60_000L).toString()
            "REAL"    -> "${k}.5"
            "TEXT"    -> "'synthetic $k ${"x".repeat(200)}'"
            else      -> "NULL"
        }
    }

    class Schema(val version: Int, val tables: List<Table>, val statements: List<String>)

    companion object {

        const val SCHEMA_VERSION = 36

        /** The Room schema file of [SCHEMA_VERSION], found from the module up to the repository root */
        val schemaFile: File by lazy {
            var dir: File? = File("").absoluteFile
            while (dir != null && !File(dir, "settings.gradle").isFile) dir = dir.parentFile
            File(requireNotNull(dir) { "repository root not found" }, "database/impl/src/androidDeviceTest/assets/app.aaps.database.AppDatabase/$SCHEMA_VERSION.json")
        }

        val schema: Schema by lazy {
            val db = Json.parseToJsonElement(schemaFile.readText()).jsonObject.getValue("database").jsonObject
            val statements = mutableListOf<String>()
            val tables = mutableListOf<Table>()
            db.getValue("entities").jsonArray.map { it.jsonObject }.forEach { e ->
                val name = e.str("tableName")
                statements += e.str("createSql").replace("\${TABLE_NAME}", name)
                e["indices"]?.jsonArray?.forEach { i -> statements += i.jsonObject.str("createSql").replace("\${TABLE_NAME}", name) }
                val pk = e.getValue("primaryKey").jsonObject
                val autoPk = pk["autoGenerate"]?.jsonPrimitive?.boolean == true
                val pkCols = pk.getValue("columnNames").jsonArray.map { it.jsonPrimitive.content }.toSet()
                val columns = e.getValue("fields").jsonArray.map { it.jsonObject }.map { f ->
                    val col = f.str("columnName")
                    Column(col, f.str("affinity"), autoId = autoPk && col in pkCols)
                }
                tables += Table(name, columns)
            }
            db.getValue("setupQueries").jsonArray.forEach { statements += it.jsonPrimitive.content }
            Schema(db.getValue("version").jsonPrimitive.int, tables, statements)
        }

        private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content

        fun SQLiteConnection.exec(sql: String) = prepare(sql).use { it.step() }

        fun SQLiteConnection.text(sql: String): String = prepare(sql).use { it.step(); it.getText(0) }
    }
}
