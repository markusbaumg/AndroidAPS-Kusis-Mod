package app.aaps.kusi.whatif.input

/** Local-date range as epoch ms, both ends inclusive. */
data class TimeRange(val from: Long = Long.MIN_VALUE, val to: Long = Long.MAX_VALUE)

/** One item of a source: a loop, or a row that could not become one (control status SKIPPED). */
sealed class SourceItem {

    abstract val key: LoopKey
    abstract val build: BuildEra

    class Loop(val input: LoopInput) : SourceItem() {

        override val key get() = input.key
        override val build get() = input.build
    }

    class Failed(override val key: LoopKey, override val build: BuildEra, val rowId: Long, val reason: String) : SourceItem()
}

/**
 * Where loops come from (DESIGN 3.1). M1: the imported database exports ([app.aaps.kusi.whatif.input.db.DbExportSource]);
 * M2 adds Nightscout. Items come in timestamp order.
 */
interface LoopInputSource {

    fun forEach(range: TimeRange, each: (SourceItem) -> Unit)

    /** Test seam: only the tests collect a source into a list; the tool streams it with [forEach]. */
    fun toList(range: TimeRange = TimeRange()): List<SourceItem> = ArrayList<SourceItem>().also { l -> forEach(range) { l += it } }
}

/** The items of a list as a source, in list order (tests: shuffled input; M2 caches). */
class ListSource(private val items: List<SourceItem>) : LoopInputSource {

    override fun forEach(range: TimeRange, each: (SourceItem) -> Unit) = items.filter { it.key.timestamp in range.from..range.to }.forEach(each)
}
