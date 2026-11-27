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
}
