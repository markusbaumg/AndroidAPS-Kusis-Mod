package app.aaps.kusi.whatif.input.db

/** A temporary target row (mg/dL, ms). */
data class TempTargetRow(val timestamp: Long, val duration: Long, val low: Double, val high: Double)

/**
 * Read-only context tables (DESIGN 3.2). M1 reads `temporaryTargets` for the race classifier (a target that
 * starts or ends right at a loop); the other tables wait for M2.
 */
object ContextTables {

    fun temporaryTargets(db: Db, from: Long, to: Long): List<TempTargetRow> =
        if (!db.tableExists("temporaryTargets")) emptyList()
        else db.query(
            "SELECT timestamp, duration, lowTarget, highTarget FROM temporaryTargets " +
                "WHERE isValid = 1 AND referenceId IS NULL AND timestamp + duration >= ? AND timestamp <= ? ORDER BY timestamp",
            from, to
        ) { TempTargetRow(it.getLong(0), it.getLong(1), it.getDouble(2), it.getDouble(3)) }
}
