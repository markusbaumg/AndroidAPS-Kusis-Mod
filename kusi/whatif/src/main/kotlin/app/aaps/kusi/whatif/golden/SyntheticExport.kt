package app.aaps.kusi.whatif.golden

import app.aaps.kusi.whatif.engine.oracle.InvokeOracle
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.kusi.whatif.input.db.BuildEras
import app.aaps.kusi.whatif.input.db.Db
import app.aaps.kusi.whatif.input.db.RawRow
import app.aaps.kusi.whatif.input.db.RowDecoder
import app.aaps.kusi.whatif.input.db.RowEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.nio.file.Files
import java.nio.file.Path

/**
 * Builds fabricated phone databases (DESIGN 2.2; in main because `whatif selftest` runs it in CI): the real
 * invoke() (route B) decides synthetic loops and the rows are written as APSResult.toDb() writes them, into
 * the tables of Room schema 36 or 32. Schema 32 rows are turned into what the 3.4 fork wrote (half basal
 * target in mmol/L as a Double, `runningAutoIsf` instead of `runningDynamicIsf`, no `autoIsf`).
 */
object SyntheticExport {

    const val V36_VERSION = "4.0.0-synthetic"
    const val V32_VERSION = "3.4.2.6-synthetic"

    /** The real invoke() on each loop, stored as 4.0 rows. */
    fun rows(loops: List<LoopInput>, oracle: InvokeOracle = InvokeOracle()): List<RawRow> = loops.mapIndexed { i, input ->
        val r = oracle.invoke(input)
        RowEncoder.encode(i + 1L, input.timestamp, input.utcOffsetMs, r.glucoseStatus, r.currentTemp, r.iob, r.profile, r.autosens, r.meal, r.rt)
    }

    /** A 4.0 row as the 3.4 fork stored it (the input to LegacyRowPatch). */
    fun toLegacy(row: RawRow): RawRow {
        val p = RowDecoder.plainJson.parseToJsonElement(row.profileJson!!).jsonObject
        val hb = (p["half_basal_exercise_target"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 160.0
        val profile = JsonObject(p + ("half_basal_exercise_target" to JsonPrimitive(Math.round(hb / 18.0 * 10) / 10.0)))
        val r = RowDecoder.rtJson.parseToJsonElement(row.resultJson).jsonObject
        val running = (r["runningDynamicIsf"] as? JsonPrimitive)?.content?.toBoolean() ?: true
        val result = JsonObject(r - "runningDynamicIsf" - "autoIsf" + ("runningAutoIsf" to JsonPrimitive(running)))
        return RawRow(row.id, row.timestamp, row.utcOffset, row.algorithm, row.glucoseStatusJson, row.currentTempJson, row.iobDataJson, profile.toString(),
            row.autosensDataJson, row.mealDataJson, result.toString())
    }

    /**
     * Writes a database with [rows] and one versionChanges row before them. Schema 36 rows are attributed to the
     * first build of dosing-equivalent-builds.txt (so they are SAME_CODE), schema 32 to a 3.4 version.
     */
    fun write(path: Path, schema: Int, rows: List<RawRow>) {
        require(schema == 32 || schema == 36) { "schema 32 or 36" }
        Files.deleteIfExists(path)
        Db.create(path).use { db ->
            db.exec(APS_RESULTS)
            db.exec(TEMPORARY_TARGETS)
            db.exec(VERSION_CHANGES)
            db.exec("PRAGMA user_version = $schema")
            val first = rows.minOfOrNull { it.timestamp } ?: SyntheticLoops.START
            val commit = if (schema == 36) BuildEras.equivalentBuilds().first() else "0000000000"
            db.insert(
                "INSERT INTO versionChanges (timestamp, utcOffset, versionCode, versionName, gitRemote, commitHash) VALUES (?, ?, ?, ?, NULL, ?)",
                first - 86_400_000L, 3_600_000L, if (schema == 36) 1600 else 1500, if (schema == 36) V36_VERSION else V32_VERSION, commit
            )
            db.exec("BEGIN")
            for (r in rows) {
                val row = if (schema == 32) toLegacy(r) else r
                db.insert(
                    "INSERT INTO apsResults (version, dateCreated, isValid, referenceId, timestamp, utcOffset, algorithm, glucoseStatusJson, currentTempJson, " +
                        "iobDataJson, profileJson, autosensDataJson, mealDataJson, resultJson) VALUES (0, ?, 1, NULL, ?, ?, 'AUTO_ISF', ?, ?, ?, ?, ?, ?, ?)",
                    row.timestamp, row.timestamp, row.utcOffset, row.glucoseStatusJson, row.currentTempJson, row.iobDataJson, row.profileJson,
                    row.autosensDataJson, row.mealDataJson, row.resultJson
                )
            }
            // one history copy and one invalid row: the reader must leave both out
            rows.firstOrNull()?.let { r ->
                db.insert(
                    "INSERT INTO apsResults (version, dateCreated, isValid, referenceId, timestamp, utcOffset, algorithm, resultJson) VALUES (1, ?, 1, 1, ?, ?, 'AUTO_ISF', ?)",
                    r.timestamp, r.timestamp, r.utcOffset, r.resultJson
                )
                db.insert(
                    "INSERT INTO apsResults (version, dateCreated, isValid, referenceId, timestamp, utcOffset, algorithm, resultJson) VALUES (0, ?, 0, NULL, ?, ?, 'AUTO_ISF', ?)",
                    r.timestamp + 1, r.timestamp + 1, r.utcOffset, r.resultJson
                )
            }
            db.exec("COMMIT")
        }
    }

    // Room schema 36 (database/impl/.../AppDatabase/36.json); identical for these tables in 32
    private const val APS_RESULTS = "CREATE TABLE IF NOT EXISTS `apsResults` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `version` INTEGER NOT NULL, " +
        "`dateCreated` INTEGER NOT NULL, `isValid` INTEGER NOT NULL, `referenceId` INTEGER, `timestamp` INTEGER NOT NULL, `utcOffset` INTEGER NOT NULL, " +
        "`algorithm` TEXT NOT NULL, `glucoseStatusJson` TEXT, `currentTempJson` TEXT, `iobDataJson` TEXT, `profileJson` TEXT, `autosensDataJson` TEXT, " +
        "`mealDataJson` TEXT, `resultJson` TEXT NOT NULL, `nightscoutSystemId` TEXT, `nightscoutId` TEXT, `pumpType` TEXT, `pumpSerial` TEXT, " +
        "`temporaryId` INTEGER, `pumpId` INTEGER, `startId` INTEGER, `endId` INTEGER, FOREIGN KEY(`referenceId`) REFERENCES `apsResults`(`id`) " +
        "ON UPDATE NO ACTION ON DELETE NO ACTION )"
    private const val TEMPORARY_TARGETS = "CREATE TABLE IF NOT EXISTS `temporaryTargets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `version` INTEGER NOT NULL, " +
        "`dateCreated` INTEGER NOT NULL, `isValid` INTEGER NOT NULL, `referenceId` INTEGER, `timestamp` INTEGER NOT NULL, `utcOffset` INTEGER NOT NULL, " +
        "`reason` TEXT NOT NULL, `highTarget` REAL NOT NULL, `lowTarget` REAL NOT NULL, `duration` INTEGER NOT NULL, `nightscoutSystemId` TEXT, " +
        "`nightscoutId` TEXT, `pumpType` TEXT, `pumpSerial` TEXT, `temporaryId` INTEGER, `pumpId` INTEGER, `startId` INTEGER, `endId` INTEGER, " +
        "FOREIGN KEY(`referenceId`) REFERENCES `temporaryTargets`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )"
    private const val VERSION_CHANGES = "CREATE TABLE IF NOT EXISTS `versionChanges` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, " +
        "`utcOffset` INTEGER NOT NULL, `versionCode` INTEGER NOT NULL, `versionName` TEXT NOT NULL, `gitRemote` TEXT, `commitHash` TEXT)"
}
