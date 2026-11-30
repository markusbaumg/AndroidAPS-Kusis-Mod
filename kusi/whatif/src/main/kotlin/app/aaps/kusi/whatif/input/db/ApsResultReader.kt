package app.aaps.kusi.whatif.input.db

/** One apsResults row as stored: the JSON columns are kotlinx-serialized AAPS classes. */
class RawRow(
    val id: Long,
    val timestamp: Long,
    val utcOffset: Long,
    val algorithm: String,
    val glucoseStatusJson: String?,
    val currentTempJson: String?,
    val iobDataJson: String?,
    val profileJson: String?,
    val autosensDataJson: String?,
    val mealDataJson: String?,
    val resultJson: String
) {

    /** sha256 over all JSON columns: two exports hold the same loop when it is equal. */
    fun contentHash(): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        for (c in listOf(glucoseStatusJson, currentTempJson, iobDataJson, profileJson, autosensDataJson, mealDataJson, resultJson)) {
            md.update((c ?: "\u0000null").toByteArray())
            md.update(0x1e)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

/**
 * Reads the AutoISF loops of an export, the same query for schema 32 (AAPS 3.4 fork) and 36 (AAPS 4.0).
 * History copies (`referenceId` set) and invalidated rows are left out (DESIGN 3.2).
 */
object ApsResultReader {

    /** Columns the reader needs; ExportImporter requires all of them. */
    val REQUIRED_COLUMNS = listOf(
        "id", "timestamp", "utcOffset", "algorithm", "isValid", "referenceId", "glucoseStatusJson", "currentTempJson", "iobDataJson",
        "profileJson", "autosensDataJson", "mealDataJson", "resultJson"
    )

    private const val WHERE = "algorithm = 'AUTO_ISF' AND isValid = 1 AND referenceId IS NULL AND timestamp BETWEEN ? AND ?"

    const val QUERY = "SELECT id, timestamp, utcOffset, algorithm, glucoseStatusJson, currentTempJson, iobDataJson, " +
        "profileJson, autosensDataJson, mealDataJson, resultJson FROM apsResults WHERE $WHERE ORDER BY timestamp, id"

    fun count(db: Db, from: Long = Long.MIN_VALUE, to: Long = Long.MAX_VALUE): Long = db.scalarLong("SELECT count(*) FROM apsResults WHERE $WHERE", from, to) ?: 0L

    fun range(db: Db): Pair<Long, Long>? =
        db.query("SELECT min(timestamp), max(timestamp) FROM apsResults WHERE $WHERE", Long.MIN_VALUE, Long.MAX_VALUE) {
            if (it.isNull(0)) null else it.getLong(0) to it.getLong(1)
        }.firstOrNull()

    fun read(db: Db, from: Long, to: Long, each: (RawRow) -> Unit) = db.forEach(QUERY, from, to) { st ->
        fun text(i: Int) = if (st.isNull(i)) null else st.getText(i)
        each(RawRow(st.getLong(0), st.getLong(1), st.getLong(2), st.getText(3), text(4), text(5), text(6), text(7), text(8), text(9), st.getText(10)))
    }

    /** Timestamps and content hashes only, for merging overlapping exports without holding the JSON. */
    fun index(db: Db, from: Long, to: Long): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        read(db, from, to) { out += it.timestamp to it.contentHash() }
        return out
    }
}
