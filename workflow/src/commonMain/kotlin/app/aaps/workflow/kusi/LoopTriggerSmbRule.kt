package app.aaps.workflow.kusi

import app.aaps.core.interfaces.aps.SmbIntervalGate

/**
 * KUSI: loop-timing. The SMB part of the loop trigger (`PostCalculationRunner.isLoopRunDue`), asked
 * with the SMB interval rule itself, [SmbIntervalGate].
 *
 * Between the normal runs the trigger leaves a run out when no SMB is allowed in it yet, but one
 * will be allowed before the next normal run could come. The community port computed "allowed" as
 * `lastBolusTime + SMB interval`, while the APS, the loop and the queue allow an SMB from
 * `lastBolusTime + SMB interval - SmbIntervalGate.TOLERANCE_MS` (6 s) on. With a loop interval of 1
 * minute a bolus recorded 1 to 6 s after the trigger of a run therefore made the trigger drop the
 * next run, although an SMB would have been allowed in it (REPLAY_RESULTS.md section 4).
 *
 * Both questions below go to [SmbIntervalGate.tooSoon], so the trigger cannot count the SMB interval
 * differently from the gate again: it can only leave out a run in which the gate refuses an SMB.
 */
object LoopTriggerSmbRule {

    /**
     * True when the run at [now] is to be left out: [SmbIntervalGate] refuses an SMB at [now], and
     * allows one strictly before [nextRunIn] milliseconds from [now], when the next normal run could
     * come at the earliest.
     *
     * "Strictly before": the last millisecond before `now + nextRunIn` is asked. That keeps the
     * comparison the trigger had (`smbFreeAt < now + nextRunIn`), only with the gate's free time.
     */
    fun waitForNextRun(lastBolusTime: Long, smbIntervalMinutes: Int, now: Long, nextRunIn: Long): Boolean =
        SmbIntervalGate.tooSoon(lastBolusTime, smbIntervalMinutes, now) &&
            !SmbIntervalGate.tooSoon(lastBolusTime, smbIntervalMinutes, now + nextRunIn - 1)

    /** The loop interval, in milliseconds, at which the loop runs on every reading: 1 minute, the smallest setting. */
    const val EVERY_READING_LOOP_INTERVAL_MS = 60_000L

    /**
     * KUSI: every-reading (round 3, owner-approved loop timing). True when the trigger has no SMB rule
     * at all: with a loop interval of 1 minute ([loopIntervalMs], `IntKey.ApsLoopInterval` in
     * milliseconds) every new reading that is at least 30 s newer than the last looped one runs the
     * loop, whatever the last bolus is. That is what the installed 3.4 build does on 1 minute readings
     * (`InvokeLoopWorker`: every new reading runs), apart from the 30 s rule, which 3.4 does not have.
     *
     * Why: [waitForNextRun] left a reading out when the gate refused an SMB at the trigger's moment
     * and would open within 30 s. On the owner's readings (every 59.8 s, SMB interval 1 minute) that
     * was 2.2 % of the runs, each one a reading without a loop decision (no temp basal update, no
     * prediction), and an SMB the gate would have allowed a few seconds after the trigger came one
     * reading later.
     *
     * What this does not change: how soon after a bolus an SMB may go out. The trigger only starts a
     * loop run; it hands the run nothing about the bolus. The APS (`DetermineBasalAutoISF`),
     * `LoopPlugin.applySMBRequest` and `CommandSMBBolus` each ask [SmbIntervalGate] with the clock of
     * their own moment, as before. A run that comes while the gate refuses calculates, may set a temp
     * basal, and delivers no SMB.
     *
     * Loop interval 2 and above: false, the trigger is the one of round 2 ([waitForNextRun]).
     */
    fun runsOnEveryReading(loopIntervalMs: Long): Boolean = loopIntervalMs <= EVERY_READING_LOOP_INTERVAL_MS
}
