package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** FINAL_SPEC S1-F: a fingerstick first from 9 min (the stock wizard's own threshold); old glucose is never used */
class FlowGlucoseTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L
    private fun facts(ageMin: Long?, bg: Double? = 140.0) = InsulinFlowFacts(bgMgdl = bg, bgTimestamp = ageMin?.let { now - it * min })

    @Test
    fun `fresh below 9 min, a fingerstick from 9 min`() {
        assertThat(FlowGlucose.needsFingerstick(facts(8), InsulinAvailability.Normal, now)).isFalse()
        assertThat(FlowGlucose.needsFingerstick(facts(9), InsulinAvailability.Normal, now)).isTrue()
        assertThat(FlowGlucose.needsFingerstick(facts(null), InsulinAvailability.Normal, now)).isTrue()
        assertThat(FlowGlucose.needsFingerstick(facts(2, bg = null), InsulinAvailability.Normal, now)).isTrue()
    }

    @Test
    fun `a reading from the future is not fresh`() {
        assertThat(FlowGlucose.freshAt(now + 2 * min, now)).isFalse()
        assertThat(FlowGlucose.freshAt(now + 30_000L, now)).isTrue()
    }

    @Test
    fun `flagged glucose needs a fingerstick even when young`() {
        listOf(DialogsOnlyReason.GLUCOSE_OLD, DialogsOnlyReason.BG_FROZEN, DialogsOnlyReason.BG_QUALITY).forEach {
            assertThat(FlowGlucose.needsFingerstick(facts(1), InsulinAvailability.DialogsOnly(it), now)).isTrue()
        }
        assertThat(FlowGlucose.needsFingerstick(facts(1), InsulinAvailability.DialogsOnly(DialogsOnlyReason.LOOP_LATE), now)).isFalse()
    }

    @Test
    fun `age in whole minutes`() {
        assertThat(FlowGlucose.ageMin(now - 9 * min - 59_000L, now)).isEqualTo(9)
        assertThat(FlowGlucose.ageMin(null, now)).isNull()
    }
}
