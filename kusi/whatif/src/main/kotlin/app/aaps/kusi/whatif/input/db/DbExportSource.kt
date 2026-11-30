package app.aaps.kusi.whatif.input.db

import app.aaps.kusi.whatif.control.TtBoundaries
import app.aaps.kusi.whatif.input.InputFlag
import app.aaps.kusi.whatif.input.LoopInputFactory
import app.aaps.kusi.whatif.input.LoopInputSource
import app.aaps.kusi.whatif.input.LoopKey
import app.aaps.kusi.whatif.input.SourceItem
import app.aaps.kusi.whatif.input.TimeRange
import java.util.TimeZone

/**
 * All imported exports as one source (DESIGN 3.2, several exports). Exports overlap (16 days kept on the
 * phone), so loops are merged by timestamp: identical JSON is kept once; different JSON for the same
 * timestamp is taken from the newest export and flagged CONFLICT.
 *
 * Rows are streamed: only timestamps and content hashes of the overlapping exports are held in memory.
 */
class DbExportSource(private val store: ExportStore, ids: List<String>? = null, private val zone: TimeZone = TimeZone.getDefault()) : LoopInputSource {

    /** Oldest data first (ExportStore.manifests), so the export with the newest rows wins a conflict. */
    val manifests: List<Manifest> = store.manifests().filter { ids == null || it.id in ids }

    private val equivalent = BuildEras.equivalentBuilds()

    override fun forEach(range: TimeRange, each: (SourceItem) -> Unit) {
        if (manifests.isEmpty()) return
        // owner per timestamp: the newest export that has it; conflicts where the content differs
        val owner = HashMap<Long, String>()
        val conflicts = HashSet<Long>()
        if (manifests.size > 1) {
            val firstHash = HashMap<Long, String>()
            for (m in manifests) Db.open(store.database(m.id)).use { db ->
                for ((ts, hash) in ApsResultReader.index(db, range.from, range.to)) {
                    val prev = firstHash.putIfAbsent(ts, hash)
                    if (prev != null && prev != hash) conflicts += ts
                    owner[ts] = m.id
                }
            }
        }
        // stream each export, keep its rows it owns, then merge the streams in timestamp order
        val iterators = manifests.map { m -> ExportRows(m, range, owner.takeIf { manifests.size > 1 }) }
        try {
            val heads = iterators.map { it.next() }.toMutableList()
            while (true) {
                var best = -1
                for (i in heads.indices) {
                    val h = heads[i] ?: continue
                    if (best < 0 || h.key < heads[best]!!.key) best = i
                }
                if (best < 0) break
                val item = heads[best]!!
                each(if (item.key.timestamp in conflicts) flagConflict(item) else item)
                heads[best] = iterators[best].next()
            }
        } finally {
            iterators.forEach { it.close() }
        }
    }

    /**
     * Starts and ends of the temporary targets of every export around [range] (RACE_TT, DESIGN 6.3). The table is
     * small, so all of it is read at once.
     */
    fun tempTargetBoundaries(range: TimeRange): TtBoundaries {
        val from = if (range.from == Long.MIN_VALUE) Long.MIN_VALUE else range.from - DAY_MS
        val to = if (range.to == Long.MAX_VALUE) Long.MAX_VALUE else range.to + DAY_MS
        val starts = HashSet<Long>()
        val ends = HashSet<Long>()
        for (m in manifests) Db.open(store.database(m.id)).use { db ->
            for (t in ContextTables.temporaryTargets(db, from, to)) {
                starts += t.timestamp
                ends += t.timestamp + t.duration
            }
        }
        return TtBoundaries(starts.sorted(), ends.sorted())
    }

    private fun flagConflict(item: SourceItem): SourceItem = when (item) {
        is SourceItem.Loop   -> SourceItem.Loop(item.input.copy(flags = item.input.flags + InputFlag.CONFLICT))
        is SourceItem.Failed -> item
    }

    /** Pull iterator over one export (a background-free streaming read: rows are read in pages). */
    private inner class ExportRows(private val m: Manifest, private val range: TimeRange, private val owner: Map<Long, String>?) : AutoCloseable {

        private val db = Db.open(store.database(m.id))
        private val eras = BuildEras(m.versionChanges, equivalent)
        private var lastTs = range.from
        private var lastId = Long.MIN_VALUE
        private val page = ArrayDeque<RawRow>()
        private var done = false

        fun next(): SourceItem? {
            while (true) {
                if (page.isEmpty() && !done) fill()
                val raw = page.removeFirstOrNull() ?: return null
                if (owner != null && owner[raw.timestamp] != m.id) continue
                return toItem(raw)
            }
        }

        private fun fill() {
            // keyset paging on (timestamp, id) so a page never holds more than PAGE rows of JSON
            val rows = db.query(
                ApsResultReader.QUERY.replace("ORDER BY timestamp, id", "AND (timestamp > ? OR (timestamp = ? AND id > ?)) ORDER BY timestamp, id LIMIT $PAGE"),
                range.from, range.to, lastTs, lastTs, lastId
            ) { st ->
                fun text(i: Int) = if (st.isNull(i)) null else st.getText(i)
                RawRow(st.getLong(0), st.getLong(1), st.getLong(2), st.getText(3), text(4), text(5), text(6), text(7), text(8), text(9), st.getText(10))
            }
            if (rows.size < PAGE) done = true
            rows.lastOrNull()?.let { lastTs = it.timestamp; lastId = it.id }
            page.addAll(rows)
        }

        private fun toItem(raw: RawRow): SourceItem {
            val legacy = LegacyRowPatch.isLegacy(raw.resultJson)
            val era = eras.at(raw.timestamp, legacy)
            return try {
                SourceItem.Loop(LoopInputFactory.from(RowDecoder.decode(raw), m.id, era, zone))
            } catch (e: RowDecodeException) {
                SourceItem.Failed(LoopKey(m.id, raw.timestamp), era, raw.id, e.message ?: "decode error")
            }
        }

        override fun close() = db.close()
    }

    companion object {

        const val PAGE = 500
        private const val DAY_MS = 86_400_000L
    }
}
