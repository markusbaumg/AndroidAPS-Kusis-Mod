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
        // every reading is newer than the last decision; only the age of the decision counts
        assertThat(evaluate(lastLoopDecision = now - mins(14), lastBgTimestamp = now)).isEqualTo(LoopAlertAction.DISMISS)
        assertThat(evaluate(lastLoopDecision = now - mins(15), lastBgTimestamp = now)).isEqualTo(LoopAlertAction.RAISE)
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
