package app.aaps.ui.kusi

import app.aaps.core.interfaces.overview.graph.TbrState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OverviewDisplayRulesTest {

    // ---- temp basal chip ----

    @Test
    fun aZeroTempShowsItsRate() {
        // 0 U/h against a profile rate above 0 is TbrState.LOW
        assertTrue(OverviewDisplayRules.tbrChipShowsRate(TbrState.LOW, 0.0))
    }

    @Test
    fun aRunningTempBasalShowsItsRate() {
        assertTrue(OverviewDisplayRules.tbrChipShowsRate(TbrState.LOW, 0.35))
        assertTrue(OverviewDisplayRules.tbrChipShowsRate(TbrState.HIGH, 1.8))
        assertTrue(OverviewDisplayRules.tbrChipShowsRate(TbrState.HIGH, 0.0))
    }

    @Test
    fun withoutTempBasalTheProfileRateIsShown() {
        assertTrue(OverviewDisplayRules.tbrChipShowsRate(TbrState.NONE, 0.8))
    }

    @Test
    fun withoutTempBasalAndWithoutProfileNothingIsShown() {
        assertFalse(OverviewDisplayRules.tbrChipShowsRate(TbrState.NONE, 0.0))
    }
}
