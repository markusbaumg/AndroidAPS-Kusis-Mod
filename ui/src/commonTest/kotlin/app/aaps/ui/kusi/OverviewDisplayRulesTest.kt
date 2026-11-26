package app.aaps.ui.kusi

import app.aaps.core.interfaces.overview.graph.TbrState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OverviewDisplayRulesTest {

    private val now = 100_000_000L
    private fun mins(m: Int) = m * 60_000L

    private fun smbBlocked(
        autoIsfActive: Boolean = true,
        lastApsRun: Long? = now - mins(1),
        stoppedEarly: Boolean = false,
        smbOn: Boolean? = true
    ) = OverviewDisplayRules.smbBlocked(autoIsfActive, lastApsRun, stoppedEarly, smbOn, now)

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

    // ---- SMB triangle ----

    @Test
    fun aRecentAutoIsfRunThatAllowedSmbIsNotBlocked() {
        assertFalse(smbBlocked(lastApsRun = now - mins(1), smbOn = true))
        assertFalse(smbBlocked(lastApsRun = now - mins(15), smbOn = true))
    }

    @Test
    fun aRecentAutoIsfRunThatDidNotAllowSmbIsBlocked() {
        assertTrue(smbBlocked(smbOn = false))
    }

    @Test
    fun anUnknownStateIsNeverShownAsAllowedWithAutoIsf() {
        // no loop run since app start
        assertTrue(smbBlocked(lastApsRun = null, smbOn = null))
        // the run did not reach the SMB decision
        assertTrue(smbBlocked(smbOn = null))
        // the last run is too old to say anything, whatever it said
        assertTrue(smbBlocked(lastApsRun = now - mins(15) - 1, smbOn = true))
        assertTrue(smbBlocked(lastApsRun = now - mins(60), smbOn = null))
    }

    @Test
    fun aRunThatStoppedAtTheCgmChecksIsNotShownAsAllowed() {
        // smbOn is still the earlier run's decision on that return
        assertTrue(smbBlocked(stoppedEarly = true, smbOn = true))
        assertTrue(smbBlocked(stoppedEarly = true, smbOn = null))
    }

    @Test
    fun otherApsNeverShowBlocked() {
        assertFalse(smbBlocked(autoIsfActive = false, lastApsRun = null, smbOn = null))
        assertFalse(smbBlocked(autoIsfActive = false, smbOn = null))
        assertFalse(smbBlocked(autoIsfActive = false, lastApsRun = now - mins(60), smbOn = false))
        assertFalse(smbBlocked(autoIsfActive = false, stoppedEarly = true, smbOn = null))
    }
}
