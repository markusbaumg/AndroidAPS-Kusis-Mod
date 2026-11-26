package app.aaps.ui.kusi

import app.aaps.core.interfaces.overview.graph.TbrState

/**
 * Kusi: display rules of the overview chips, as plain functions so they can be tested.
 * Display only: nothing here is read by the loop.
 */
object OverviewDisplayRules {

    /**
     * Whether the temp basal chip shows the rate as a number.
     *
     * The port used `rate > 0.0` to mean "no profile yet, nothing to show". But a zero temp also
     * has the rate 0.0, so the number disappeared exactly while delivery was stopped and only the
     * small icon was left. A running temp basal ([state] HIGH or LOW) always has a real rate, also
     * when it is 0; only without one does 0 mean "not known".
     */
    fun tbrChipShowsRate(state: TbrState, rate: Double): Boolean = state != TbrState.NONE || rate > 0.0
}
