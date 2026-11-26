package app.aaps.kusi.safety.loopwatchdog

import app.aaps.kusi.safety.loopwatchdog.LoopWatchdogLogic.LoopAlertAction
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** Ported from LocalAlertUtilsImplTest ("loop not running") of the kusi 3.4.2.6 build. */
class LoopWatchdogLogicTest {

    private val now = 100_000_000L
    private fun mins(m: Int) = m * 60_000L
    private val threshold = mins(15)

    private fun evaluate(
        alertEnabled: Boolean = true,
        isLoopActive: Boolean = true,
        lastLoopDecision: Long = now - mins(20),
        referenceTime: Long = lastLoopDecision,
        lastBgTimestamp: Long = now - mins(1),
        nextAlarm: Long = 0L
    ) = LoopWatchdogLogic.evaluateLoopNotRunning(now, alertEnabled, isLoopActive, lastLoopDecision, referenceTime, lastBgTimestamp, threshold, nextAlarm)

    @Test
    fun `loop alarm raised when no decision for threshold and BG fresh`() {
        assertThat(evaluate()).isEqualTo(LoopAlertAction.RAISE)
        assertThat(evaluate(lastLoopDecision = now - threshold)).isEqualTo(LoopAlertAction.RAISE)
    }

    @Test
    fun `loop alarm not raised before threshold`() {
        assertThat(evaluate(lastLoopDecision = now - threshold + 1)).isEqualTo(LoopAlertAction.DISMISS)
        assertThat(evaluate(lastLoopDecision = now - mins(1), lastBgTimestamp = now)).isEqualTo(LoopAlertAction.DISMISS)
    }

    @Test
    fun `loop alarm dismissed when disabled or loop not active`() {
        assertThat(evaluate(alertEnabled = false)).isEqualTo(LoopAlertAction.DISMISS)
        assertThat(evaluate(isLoopActive = false)).isEqualTo(LoopAlertAction.DISMISS)
    }

    @Test
    fun `loop alarm not raised without fresh BG`() {
        assertThat(evaluate(lastBgTimestamp = 0L)).isEqualTo(LoopAlertAction.NONE)
        assertThat(evaluate(lastBgTimestamp = now - mins(10))).isEqualTo(LoopAlertAction.NONE)
        assertThat(evaluate(lastBgTimestamp = now - mins(9))).isEqualTo(LoopAlertAction.RAISE)
        // newest BG already handled by the last decision -> BG not arriving, missed-BG alarm territory
        assertThat(evaluate(lastLoopDecision = now - mins(20), lastBgTimestamp = now - mins(21))).isEqualTo(LoopAlertAction.NONE)
    }

    @Test
    fun `loop alarm respects startup and resume grace via reference time`() {
        // no decision since app start 10 min ago
        assertThat(evaluate(lastLoopDecision = 0L, referenceTime = now - mins(10))).isEqualTo(LoopAlertAction.NONE)
        // no decision since app start 15 min ago
        assertThat(evaluate(lastLoopDecision = 0L, referenceTime = now - threshold)).isEqualTo(LoopAlertAction.RAISE)
        // loop resumed (last seen inactive) 5 min ago, last decision 2 h ago
        assertThat(evaluate(lastLoopDecision = now - mins(120), referenceTime = now - mins(5))).isEqualTo(LoopAlertAction.NONE)
    }

    @Test
    fun `loop alarm respects snooze`() {
        assertThat(evaluate(nextAlarm = now + 1)).isEqualTo(LoopAlertAction.NONE)
        assertThat(evaluate(nextAlarm = now)).isEqualTo(LoopAlertAction.RAISE)
    }

    // ---- 4.x: 1-minute CGM and the loop interval setting ----

    @Test
    fun `a loop deciding on every 1-minute reading never raises`() {
        // decision 1 min ago, a newer reading just arrived and is not handled yet
        assertThat(evaluate(lastLoopDecision = now - mins(1), lastBgTimestamp = now)).isEqualTo(LoopAlertAction.DISMISS)
    }

    @Test
    fun `1-minute readings keep arriving while the loop is stuck - raised at the threshold, not before`() {
        // every reading is newer than the last decision; the caller measures from the first one the
        // loop did not handle (here 1 min after the decision), see nextPendingBg
        assertThat(evaluate(lastLoopDecision = now - mins(14), referenceTime = now - mins(13), lastBgTimestamp = now)).isEqualTo(LoopAlertAction.DISMISS)
        assertThat(evaluate(lastLoopDecision = now - mins(15), referenceTime = now - mins(14), lastBgTimestamp = now)).isEqualTo(LoopAlertAction.NONE)
        assertThat(evaluate(lastLoopDecision = now - mins(16), referenceTime = now - mins(15), lastBgTimestamp = now)).isEqualTo(LoopAlertAction.RAISE)
    }

    @Test
    fun `BG just back after a gap - the caller's reference of now keeps it silent`() {
        // same inputs as a stuck loop, except the reference: the stretch of pending BG starts now
        assertThat(evaluate(lastLoopDecision = now - mins(20), referenceTime = now, lastBgTimestamp = now)).isEqualTo(LoopAlertAction.NONE)
        assertThat(evaluate(lastLoopDecision = now - mins(65), referenceTime = now - mins(14), lastBgTimestamp = now)).isEqualTo(LoopAlertAction.NONE)
    }

    // ---- nextPendingBg: since when the loop has had BG to act on ----

    private val decision = now - mins(20)

    @Test
    fun `no pending BG without a fresh reading newer than the last decision`() {
        assertThat(LoopWatchdogLogic.nextPendingBg(null, now, decision, lastBgTimestamp = 0L)).isNull()
        assertThat(LoopWatchdogLogic.nextPendingBg(null, now, decision, lastBgTimestamp = now - mins(10))).isNull()
        // the newest reading was handled by the last decision
        assertThat(LoopWatchdogLogic.nextPendingBg(null, now, decision, lastBgTimestamp = decision - 1)).isNull()
        // a stretch ends at a check without pending BG
        val previous = LoopWatchdogLogic.PendingBg(since = now - mins(5), decision = decision, freshUntil = now + mins(4))
        assertThat(LoopWatchdogLogic.nextPendingBg(previous, now, lastLoopDecision = now - 1, lastBgTimestamp = now - 2)).isNull()
    }

    @Test
    fun `a stretch starts at the check, not at the time of the reading`() {
        // a backfill after a dropout: the newest reading is 8 minutes old when it reaches AAPS
        val pending = LoopWatchdogLogic.nextPendingBg(null, now, decision, lastBgTimestamp = now - mins(8))
        assertThat(pending).isEqualTo(LoopWatchdogLogic.PendingBg(since = now, decision = decision, freshUntil = now + mins(1)))
    }

    @Test
    fun `a stretch goes on while the reading seen before is still fresh and no decision came`() {
        val previous = LoopWatchdogLogic.PendingBg(since = now - mins(10), decision = decision, freshUntil = now)
        val pending = LoopWatchdogLogic.nextPendingBg(previous, now, decision, lastBgTimestamp = now - mins(1))
        assertThat(pending).isEqualTo(LoopWatchdogLogic.PendingBg(since = now - mins(10), decision = decision, freshUntil = now + mins(8)))
    }

    @Test
    fun `a stretch starts again after a new decision`() {
        val previous = LoopWatchdogLogic.PendingBg(since = now - mins(10), decision = decision, freshUntil = now + mins(8))
        val newDecision = now - mins(1)
        val pending = LoopWatchdogLogic.nextPendingBg(previous, now, newDecision, lastBgTimestamp = now)
        assertThat(pending?.since).isEqualTo(now)
        assertThat(pending?.decision).isEqualTo(newDecision)
    }

    @Test
    fun `a stretch starts again when the reading seen before went stale before this check`() {
        // no check in between (phone asleep through a gap): there may have been a time without usable BG
        val previous = LoopWatchdogLogic.PendingBg(since = now - mins(20), decision = decision, freshUntil = now - 1)
        val pending = LoopWatchdogLogic.nextPendingBg(previous, now, decision, lastBgTimestamp = now)
        assertThat(pending?.since).isEqualTo(now)
    }

    @Test
    fun `the threshold is the user's value when it is above loop interval plus margin`() {
        assertThat(LoopWatchdogLogic.effectiveThreshold(thresholdMinutes = 15, loopIntervalMinutes = 1)).isEqualTo(mins(15))
        assertThat(LoopWatchdogLogic.effectiveThreshold(thresholdMinutes = 15, loopIntervalMinutes = 5)).isEqualTo(mins(15))
        assertThat(LoopWatchdogLogic.effectiveThreshold(thresholdMinutes = 15, loopIntervalMinutes = 10)).isEqualTo(mins(15))
        assertThat(LoopWatchdogLogic.effectiveThreshold(thresholdMinutes = 180, loopIntervalMinutes = 10)).isEqualTo(mins(180))
    }

    @Test
    fun `the threshold never falls below loop interval plus margin`() {
        // shortest setting (10) with the longest loop interval (10): the loop works as set, no alarm at 10 min
        assertThat(LoopWatchdogLogic.effectiveThreshold(thresholdMinutes = 10, loopIntervalMinutes = 10)).isEqualTo(mins(15))
        assertThat(LoopWatchdogLogic.effectiveThreshold(thresholdMinutes = 10, loopIntervalMinutes = 7)).isEqualTo(mins(12))
        assertThat(LoopWatchdogLogic.effectiveThreshold(thresholdMinutes = 10, loopIntervalMinutes = 5)).isEqualTo(mins(10))
    }
}
