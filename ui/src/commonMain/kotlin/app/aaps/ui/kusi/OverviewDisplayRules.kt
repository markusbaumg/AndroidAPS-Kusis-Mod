package app.aaps.ui.kusi

import app.aaps.core.interfaces.overview.graph.TbrState

/**
 * Kusi: two display rules of the overview chips, as plain functions so they can be tested.
 * Display only: nothing here is read by the loop.
 */
object OverviewDisplayRules {

    /** A loop run older than this says nothing about SMBs now. */
    const val SMB_STATE_MAX_AGE_MS = 15 * 60_000L

    /**
     * Whether the temp basal chip shows the rate as a number.
     *
     * The port used `rate > 0.0` to mean "no profile yet, nothing to show". But a zero temp also
     * has the rate 0.0, so the number disappeared exactly while delivery was stopped and only the
     * small icon was left. A running temp basal ([state] HIGH or LOW) always has a real rate, also
     * when it is 0; only without one does 0 mean "not known".
     */
    fun tbrChipShowsRate(state: TbrState, rate: Double): Boolean = state != TbrState.NONE || rate > 0.0

    /**
     * Whether the SMB triangle on the loop chip is drawn as "paused" (SMB is switched on in the
     * settings, but is not being given now).
     *
     * The port drew it as "allowed" whenever it did not know: no loop run yet, the last run older
     * than 15 minutes, or a run that never came to the SMB decision ([smbOn] null). With AutoISF as
     * the active APS all three mean that no SMB was allowed by a current run, so the triangle must
     * not say "allowed". Only a run of the last 15 minutes that allowed SMBs shows it as allowed.
     *
     * A run that [stoppedEarly] (the CGM data checks: old, flat or noisy BG) did not come to the SMB
     * decision either. Such a run gives no SMB, so it counts as not allowed here. Since round 2
     * DetermineBasalAutoISF also clears `lastSmbOn` at the start of every run, so [smbOn] is null for
     * it (and for the non-finite abort); before, it kept the run before's decision and the triangle
     * could show that run's "allowed". The [stoppedEarly] rule stays as a second guard.
     *
     * Other APS do not report the state at all; there the triangle stays as upstream draws it
     * (never "paused").
     *
     * @param autoIsfActive AutoISF is the active APS
     * @param lastApsRun time of the last loop decision, null if none since app start
     * @param stoppedEarly that run ended at the CGM data checks (APSResult.stoppedEarly)
     * @param smbOn what that run said about SMBs (AutoIsfFactors.smbOn), null if it did not say
     */
    fun smbBlocked(autoIsfActive: Boolean, lastApsRun: Long?, stoppedEarly: Boolean, smbOn: Boolean?, now: Long): Boolean {
        if (!autoIsfActive) return false
        if (lastApsRun == null || lastApsRun < now - SMB_STATE_MAX_AGE_MS) return true
        if (stoppedEarly) return true
        return smbOn != true
    }
}
