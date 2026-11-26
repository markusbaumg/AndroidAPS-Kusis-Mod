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

    /** Fresh BG that is newer than the last decision: the loop has something to act on. */
    fun isBgPending(now: Long, lastLoopDecision: Long, lastBgTimestamp: Long): Boolean =
        lastBgTimestamp > 0 && now - lastBgTimestamp <= LOOP_BG_MAX_AGE && lastBgTimestamp > lastLoopDecision

    /**
     * A stretch of checks that all saw BG pending ([isBgPending]) without a break.
     *
     * @property since time of the check that saw it first: from then on the loop is known to have had
     *   BG to act on
     * @property decision the last loop decision during the stretch; a newer one ends it
     * @property freshUntil the newest BG seen so far is usable for the loop until then
     */
    data class PendingBg(val since: Long, val decision: Long, val freshUntil: Long)

    /**
     * The [PendingBg] stretch after a check at [now], given the one of the check before ([previous]).
     *
     * Why: the loop decides only on fresh BG, so during a CGM gap (sensor warm-up, Bluetooth dropout)
     * it makes no decision, on purpose. When BG comes back, the check runs at once on the new BG,
     * seconds before the loop decides. Measured from the last decision alone, that check would raise
     * the alarm after every gap at least as long as the threshold. Measured from [PendingBg.since], the
     * loop gets the full threshold from the moment it had BG again. (On 3.4 the check ran from the
     * 5-minute KeepAliveWorker, which almost never fell into those seconds.)
     *
     * The time is that of the check, never that of a reading: a backfill after a dropout (Juggluco,
     * Libre) carries old measurement times the loop could not have used at the time.
     *
     * The stretch ends (null) at a check without pending BG. It starts again at [now] after a newer
     * decision, and when the BG seen by the check before went stale before this check (no check in
     * between, e.g. the phone slept through a gap): there may have been a time without usable BG.
     * A loop that is stuck while BG keeps arriving sees one unbroken stretch, because every new BG runs
     * a check; the alarm then comes one threshold after the first reading the loop did not handle.
     */
    fun nextPendingBg(previous: PendingBg?, now: Long, lastLoopDecision: Long, lastBgTimestamp: Long): PendingBg? {
        if (!isBgPending(now, lastLoopDecision, lastBgTimestamp)) return null
        val since =
            if (previous != null && previous.decision == lastLoopDecision && now <= previous.freshUntil) previous.since
            else now
        return PendingBg(since = since, decision = lastLoopDecision, freshUntil = lastBgTimestamp + LOOP_BG_MAX_AGE)
    }

    /**
     * Pure decision for the loop-not-running alarm.
     * Raise only if the loop should run, BG is fresh (and newer than the last decision, so the loop
     * had something to act on), no decision for at least [threshold] since [referenceTime] and the
     * snooze expired. Missing / stale BG is left to the missed-BG alarm.
     *
     * This function can not tell "BG just came back after a gap" from "stuck while BG kept arriving";
     * the caller tells them apart through [referenceTime] (see [nextPendingBg]).
     *
     * @param lastLoopDecision time of the last loop decision (Loop.lastRun.lastAPSRun), 0 if none since app start
     * @param referenceTime the time "no decision" is measured from: never earlier than app start, the
     *   last check that saw the loop deliberately not running, or [PendingBg.since] of the current stretch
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
        if (!isBgPending(now, lastLoopDecision, lastBgTimestamp)) return LoopAlertAction.NONE
        if (now - referenceTime < threshold) return LoopAlertAction.NONE
        if (nextAlarm > now) return LoopAlertAction.NONE
        return LoopAlertAction.RAISE
    }
}
