package app.aaps.kusi.safety.loopwatchdog

import kotlin.math.max

/**
 * The decisions of the loop-not-running alarm, without any dependency, so they can be tested as
 * plain functions. Ported from the kusi 3.4.2.6 build (LocalAlertUtilsImpl.evaluateLoopNotRunning).
 */
object LoopWatchdogLogic {

    enum class LoopAlertAction { RAISE, DISMISS, NONE }

    private const val MINUTE = 60_000L

    /** The loop only uses BG not older than this (AutosensDataStore.actualStatusBg: 9 minutes). */
    const val LOOP_BG_MAX_AGE = 9 * MINUTE

    /** A new alarm is held back this long after app start, if no snooze is pending. */
    const val STARTUP_SNOOZE = 5 * MINUTE

    /**
     * Margin between the loop interval and the shortest usable threshold. Between two normal runs
     * the port may leave out one run shortly before the SMB interval ends (PostCalculationRunner),
     * and a run takes time; 5 minutes covers both.
     */
    const val LOOP_INTERVAL_MARGIN_MINUTES = 5

    /**
     * The threshold in ms that is really used: the user's value, but never less than the loop
     * interval (IntKey.ApsLoopInterval, 1 to 10 minutes on 4.x) plus [LOOP_INTERVAL_MARGIN_MINUTES].
     * Otherwise a loop that is set to run every 10 minutes would raise the alarm at a threshold of
     * 10 minutes although it works as configured. With the default of 15 minutes this changes nothing.
     */
    fun effectiveThreshold(thresholdMinutes: Int, loopIntervalMinutes: Int): Long =
        max(thresholdMinutes, loopIntervalMinutes + LOOP_INTERVAL_MARGIN_MINUTES) * MINUTE

    /**
     * Pure decision for the loop-not-running alarm.
     * Raise only if the loop should run, BG is fresh (and newer than the last decision, so the loop
     * had something to act on), no decision for at least [threshold] since [referenceTime] and the
     * snooze expired. Missing / stale BG is left to the missed-BG alarm.
     *
     * @param lastLoopDecision time of the last loop decision (Loop.lastRun.lastAPSRun), 0 if none since app start
     * @param referenceTime the time "no decision" is measured from: never earlier than app start or
     *   the last check that saw the loop deliberately not running
     * @param nextAlarm snooze: no alarm before this time
     */
    fun evaluateLoopNotRunning(
        now: Long,
        alertEnabled: Boolean,
        isLoopActive: Boolean,
        lastLoopDecision: Long,
        referenceTime: Long,
        lastBgTimestamp: Long,
        threshold: Long,
        nextAlarm: Long
    ): LoopAlertAction {
        if (!alertEnabled || !isLoopActive) return LoopAlertAction.DISMISS
        if (lastLoopDecision > 0 && now - lastLoopDecision < threshold) return LoopAlertAction.DISMISS
        val bgFresh = lastBgTimestamp > 0 && now - lastBgTimestamp <= LOOP_BG_MAX_AGE && lastBgTimestamp > lastLoopDecision
        if (!bgFresh) return LoopAlertAction.NONE
        if (now - referenceTime < threshold) return LoopAlertAction.NONE
        if (nextAlarm > now) return LoopAlertAction.NONE
        return LoopAlertAction.RAISE
    }
}
