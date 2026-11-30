package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules.Off
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules.State
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** Owner decision Q2 (ENGINEERING_PLAN §7.3): two pills, never in a lock, off with words, floored to the step, never above max */
class QuickAmountRulesTest {

    private fun state(
        availability: InsulinAvailability = InsulinAvailability.Normal,
        needsFingerstick: Boolean = false,
        delta: Double? = 1.0,
        carbsTyped: Boolean = false,
        initialized: Boolean = true,
        forcedRecordOnly: Boolean = false,
        smb: Boolean = false,
        busy: Boolean = false,
        anyAmountAllowed: Boolean = true,
        maxBolus: Double = 6.0,
        step: Double = 0.05
    ) = QuickAmountRules.state(availability, needsFingerstick, delta, carbsTyped, initialized, forcedRecordOnly, smb, busy, anyAmountAllowed, maxBolus) { step }

    @Test
    fun `offered on a calm screen, 0,5 and 1,0`() {
        val s = state() as State.Offered
        assertThat(s.pills.map { it.amount }).containsExactly(0.5, 1.0).inOrder()
        assertThat(s.pills.none { it.aboveMax }).isTrue()
    }

    @Test
    fun `hidden in every lock, viewing only and without the insulin dialog`() {
        InsulinLock.entries.forEach { assertThat(state(availability = InsulinAvailability.Locked(it))).isEqualTo(State.Hidden) }
        assertThat(state(availability = InsulinAvailability.ViewingOnly)).isEqualTo(State.Hidden)
        assertThat(state(anyAmountAllowed = false)).isEqualTo(State.Hidden)
    }

    @Test
    fun `off with its reason, first match in the plan's order`() {
        assertThat(state(availability = InsulinAvailability.DialogsOnly(DialogsOnlyReason.LOOP_LATE)))
            .isEqualTo(State.Disabled(Off.Dialogs(DialogsOnlyReason.LOOP_LATE)))
        assertThat(state(needsFingerstick = true)).isEqualTo(State.Disabled(Off.NoFreshGlucose))
        assertThat(state(delta = null)).isEqualTo(State.Disabled(Off.TrendUnknown))
        assertThat(state(delta = Double.NaN)).isEqualTo(State.Disabled(Off.TrendUnknown))
        assertThat(state(delta = -10.0)).isEqualTo(State.Disabled(Off.FallingFast))
        assertThat(state(delta = -9.9)).isInstanceOf(State.Offered::class.java)
        assertThat(state(forcedRecordOnly = true)).isEqualTo(State.Disabled(Off.PodCannotGive))
        assertThat(state(carbsTyped = true)).isEqualTo(State.Disabled(Off.CarbsTyped))
        assertThat(state(initialized = false)).isEqualTo(State.Disabled(Off.NotReady))
        assertThat(state(smb = true)).isEqualTo(State.Disabled(Off.SmbDelivering))
        assertThat(state(busy = true)).isEqualTo(State.Disabled(Off.Busy))
        // falling fast wins over typed carbs
        assertThat(state(delta = -12.0, carbsTyped = true)).isEqualTo(State.Disabled(Off.FallingFast))
    }

    @Test
    fun `floored to the pump step, a pill that floors to 0 is dropped`() {
        val s = state(step = 0.2) as State.Offered
        assertThat(s.pills[0].amount).isWithin(1e-9).of(0.4)
        assertThat(s.pills[1].amount).isWithin(1e-9).of(1.0)
        val big = state(step = 1.0) as State.Offered
        assertThat(big.pills.map { it.nominal }).containsExactly(1.0)
    }

    @Test
    fun `a pill above max bolus is marked, never offered as below`() {
        val s = state(maxBolus = 0.8) as State.Offered
        assertThat(s.pills.first { it.nominal == 1.0 }.aboveMax).isTrue()
        assertThat(s.pills.first { it.nominal == 0.5 }.aboveMax).isFalse()
    }
}
