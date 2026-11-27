package app.aaps.wear.kusi

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.wear.data.ComplicationData

/**
 * KUSI: wear battery. When the stock watch faces (BaseWatchFace) rebuild their BG chart (port of 3.4.2.6 kusi
 * fe418ea985, BaseWatchFace `chartDirty`).
 *
 * The stock face rebuilds the chart (BgGraphBuilder over the whole graph, predictions, basals and boluses) on every
 * emission of the complication data, i.e. also for every status and BG update, while the chart only changes with the
 * graph or treatment data (the graph gains a bucketed point every 5 min) or the resolution mode (its colours). Now it is
 * rebuilt when one of those changed since the last build, and otherwise at most every [MAX_AGE_MS]: the chart's time
 * window ends at the build time, so it keeps moving during a sensor gap or a run of unchanged graphs (3.4 rebuilt only on
 * a change; the bound is a deliberate addition). Never while the simple UI is shown (the stock build draws nothing
 * then); the pending rebuild waits for the return.
 *
 * Display only. Not thread-safe: used on the face's main thread only, like the chart itself.
 */
class KusiChartGate(private val clock: () -> Long = System::currentTimeMillis) {

    private var graph: EventData.GraphData? = null
    private var treatments: EventData.TreatmentData? = null
    private var lowRes: Boolean? = null
    private var dirty = true
    private var builtAt = 0L

    /**
     * Records the face's current inputs and tells whether the chart must be rebuilt now; on true the caller builds it
     * at once (the gate counts it as built).
     */
    fun shouldRebuild(data: ComplicationData, lowResMode: Boolean, simpleUi: Boolean): Boolean {
        val lastGraph = graph
        val lastTreatments = treatments
        if (lastGraph == null || !KusiChangeOnlyStore.sameGraph(lastGraph, data.graphData)) dirty = true
        if (lastTreatments == null || !KusiChangeOnlyStore.sameTreatments(lastTreatments, data.treatmentData)) dirty = true
        if (lowRes != lowResMode) dirty = true
        graph = data.graphData
        treatments = data.treatmentData
        lowRes = lowResMode
        if (simpleUi) return false
        val now = clock()
        if (!dirty && now - builtAt < MAX_AGE_MS && now >= builtAt) return false
        dirty = false
        builtAt = now
        return true
    }

    companion object {

        /** The longest a built chart is kept while its data does not change. */
        const val MAX_AGE_MS = 5 * 60_000L
    }
}
