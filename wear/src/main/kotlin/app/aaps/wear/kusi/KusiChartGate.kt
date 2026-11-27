package app.aaps.wear.kusi

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.sharedPreferences.SP
import app.aaps.wear.R
import app.aaps.wear.data.ComplicationData

/**
 * KUSI: wear battery. When the stock watch faces (BaseWatchFace) rebuild their BG chart (port of 3.4.2.6 kusi
 * fe418ea985, BaseWatchFace `chartDirty` / `rebuildChartIfDirty`).
 *
 * The stock faces rebuild the chart (BgGraphBuilder over the whole graph, predictions, basals and boluses) on every
 * call of setColorDark(), which ends every setDataFields(): every emission of the complication data (twice: the
 * collector builds once more before it), every minute tick and every mode change. The chart only changes with
 *  - the graph or treatment data (the graph gains a bucketed point every 5 min; predictions change per loop run),
 *  - the resolution mode (low-bit colours),
 *  - its style: colours, point size, time frame and the chart preferences BgGraphBuilder reads (see [style]),
 *  - the wall-clock minute: the chart's x axis labels "now" with the time (BgGraphBuilder.xAxis) and its window
 *    ends at the build time.
 * Now it is rebuilt only when one of those changed since the last build. The minute rule keeps the "now" label and
 * the window exactly as current as the stock face (which rebuilds on every minute tick); the saving is the rebuilds
 * of the emissions in between. (3.4 rebuilt only on a data or style change; the minute rule is a deliberate addition.)
 * Never while the simple UI is shown (the stock build draws nothing then); the pending rebuild waits for the return.
 *
 * Display only. Not thread-safe: used on the face's main thread only, like the chart itself.
 */
class KusiChartGate(private val clock: () -> Long = System::currentTimeMillis) {

    private var graph: EventData.GraphData? = null
    private var treatments: EventData.TreatmentData? = null
    private var lowRes: Boolean? = null
    private var style: Any? = null
    private var dirty = true
    private var builtMinute = Long.MIN_VALUE

    /**
     * Records the face's current inputs and tells whether the chart must be rebuilt now; on true the caller builds it
     * at once (the gate counts it as built). [style] is the chart's current style, see [style].
     */
    fun shouldRebuild(data: ComplicationData, lowResMode: Boolean, simpleUi: Boolean, style: Any): Boolean {
        val lastGraph = graph
        val lastTreatments = treatments
        if (lastGraph == null || !KusiChangeOnlyStore.sameGraph(lastGraph, data.graphData)) dirty = true
        if (lastTreatments == null || !KusiChangeOnlyStore.sameTreatments(lastTreatments, data.treatmentData)) dirty = true
        if (lowRes != lowResMode) dirty = true
        if (this.style != style) dirty = true
        graph = data.graphData
        treatments = data.treatmentData
        lowRes = lowResMode
        this.style = style
        if (simpleUi) return false
        val minute = Math.floorDiv(clock(), MINUTE_MS)
        if (!dirty && minute == builtMinute) return false
        dirty = false
        builtMinute = minute
        return true
    }

    companion object {

        private const val MINUTE_MS = 60_000L

        /**
         * Everything besides the data that the stock chart build (BaseWatchFace.setupCharts + BgGraphBuilder) reads:
         * the face's chart [colours] and point size as the face set them, the time frame and the chart preferences.
         * Compared by equality: a new custom watch face definition, a dynamic colour or a changed preference rebuilds.
         */
        fun style(sp: SP, vararg colours: Int): List<Any> = colours.toList() + listOf(
            sp.getString(R.string.key_chart_time_frame, "3"),
            sp.getBoolean(R.string.key_prediction_lines, true),
            sp.getBoolean(R.string.key_show_graph_grid, true),
            sp.getBoolean(R.string.key_highlight_basals, false),
            sp.getBoolean(R.string.key_show_graph_temp_basal, true),
            sp.getBoolean(R.string.key_show_graph_basal, true),
            sp.getBoolean(R.string.key_show_graph_carbs, true),
            sp.getBoolean(R.string.key_show_graph_bolus, true),
        )
    }
}
