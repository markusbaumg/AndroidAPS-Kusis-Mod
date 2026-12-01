package app.aaps.kusi.calmhome.model.wizard

import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The calm wizard's value rules (CALM_WIZARD_SPEC.md §8, §9, §14, §15): integer scale, fixed gearing with hysteresis,
 * walls that bump and store no travel, the lift-off rule (X3), no accelerating repeat (X4), the settle gate (X5), the
 * direction lock against the sheet (X9), the chips (X1, X6), the hand-off to today's paths (X2) and the magnitude cue.
 * Render-only prototype: nothing here doses.
 */
class CalmWizardRulesTest {

    private val carbs = WizardScale.carbs(48)
    private val insulin = WizardScale.insulin(maxBolus = 6.0, bolusStep = 0.05)
    private val pitch = ValueBarRules.PITCH_DP

    // ---- scale

    @Test
    fun `scales are integer indices up to the limit`() {
        assertThat(carbs.maxIndex).isEqualTo(48)
        assertThat(insulin.maxIndex).isEqualTo(120)
        assertThat(insulin.value(20)).isWithin(1e-9).of(1.0)
        assertThat(insulin.value(999)).isWithin(1e-9).of(6.0)
        // a value between two steps goes down, never up
        assertThat(insulin.indexOf(1.04)).isEqualTo(20)
        assertThat(insulin.indexOf(1.05)).isEqualTo(21)
        assertThat(insulin.indexOf(9.0)).isEqualTo(120)
        // a max bolus that is not a multiple of the step stops below it
        assertThat(WizardScale.insulin(maxBolus = 2.33, bolusStep = 0.05).maxValue).isWithin(1e-9).of(2.30)
        // no step from the pump: the pod's 0,05
        assertThat(WizardScale.insulin(maxBolus = 1.0, bolusStep = 0.0).step).isEqualTo(0.05)
    }

    @Test
    fun `120 steps of plus land on exactly 6,00, no float drift`() {
        val bar = ValueBar(insulin)
        repeat(130) { bar.nudge(+1, it.toLong()) }
        assertThat(bar.index).isEqualTo(120)
        assertThat(bar.value).isWithin(1e-9).of(6.0)
    }

    // ---- gearing and hysteresis

    @Test
    fun `fixed gearing, one step per 12 dp, the first after half a pitch plus the hysteresis`() {
        val bar = ValueBar(carbs, start = 45)
        bar.down(0)
        assertThat(bar.drag(pitch / 2 + ValueBarRules.HYSTERESIS_DP - 0.5f, 10)).isEmpty()
        assertThat(bar.drag(1f, 20)).containsExactly(BarEvent.Step(46))
        // the next needs a full pitch more
        assertThat(bar.drag(pitch - 1f, 30)).isEmpty()
        assertThat(bar.drag(1f, 40)).containsExactly(BarEvent.Step(47))
    }

    @Test
    fun `45 to 42 g is about 36 dp to the left`() {
        val bar = ValueBar(carbs, start = 45)
        bar.down(0)
        bar.drag(-36f, 100)
        assertThat(bar.index).isEqualTo(42)
        bar.up(1_000)
        assertThat(bar.index).isEqualTo(42)
    }

    @Test
    fun `a finger that trembles 8 dp right at a detent never chatters`() {
        val bar = ValueBar(insulin, start = 20)
        bar.down(0)
        assertThat(bar.drag(pitch / 2 + ValueBarRules.HYSTERESIS_DP, 10)).containsExactly(BarEvent.Step(21))
        repeat(200) { i -> assertThat(bar.drag(if (i % 2 == 0) -4f else 4f, 20 + i * 10L)).isEmpty() }
        assertThat(bar.index).isEqualTo(21)
    }

    @Test
    fun `just after a step a small move back does not step back`() {
        val bar = ValueBar(insulin, start = 20)
        bar.down(0)
        bar.drag(pitch / 2 + ValueBarRules.HYSTERESIS_DP, 10)
        assertThat(bar.index).isEqualTo(21)
        assertThat(bar.drag(-(pitch / 2), 20)).isEmpty()
        assertThat(bar.index).isEqualTo(21)
    }

    @Test
    fun `no tap-to-jump and no momentum, nothing moves without travel`() {
        val bar = ValueBar(carbs, start = 30)
        bar.down(0)
        bar.up(50)
        assertThat(bar.index).isEqualTo(30)
        // a drag after the lift is not the bar's
        assertThat(bar.drag(500f, 60)).isEmpty()
        assertThat(bar.index).isEqualTo(30)
    }

    // ---- walls

    @Test
    fun `the max wall bumps once, stops, and keeps no stored travel`() {
        val bar = ValueBar(carbs, start = 46)
        bar.down(0)
        val events = bar.drag(10 * pitch, 10)
        assertThat(events).containsExactly(BarEvent.Step(47), BarEvent.Step(48), BarEvent.Bump(Wall.MAX)).inOrder()
        assertThat(bar.atWall).isEqualTo(Wall.MAX)
        // pushing on bumps no more
        assertThat(bar.drag(10 * pitch, 20)).isEmpty()
        // pulling back answers after half a pitch plus the hysteresis, as from rest (nothing was stored past the wall)
        assertThat(bar.drag(-(pitch / 2 + ValueBarRules.HYSTERESIS_DP), 30)).containsExactly(BarEvent.Step(47))
        // back to the wall: a new bump
        assertThat(bar.drag(pitch * 3, 40)).containsExactly(BarEvent.Step(48), BarEvent.Bump(Wall.MAX)).inOrder()
    }

    @Test
    fun `the zero wall bumps and plus at the max bumps`() {
        val bar = ValueBar(insulin, start = 0)
        assertThat(bar.nudge(-1, 0)).isEqualTo(BarEvent.Bump(Wall.MIN))
        assertThat(bar.atWall).isEqualTo(Wall.MIN)
        val top = ValueBar(insulin, start = 120)
        assertThat(top.nudge(+1, 0)).isEqualTo(BarEvent.Bump(Wall.MAX))
        assertThat(top.index).isEqualTo(120)
    }

    @Test
    fun `a chip above the max stops at the wall and says so`() {
        val bar = ValueBar(carbs, start = 0)
        bar.set(60, 0)
        assertThat(bar.index).isEqualTo(48)
        assertThat(bar.atWall).isEqualTo(Wall.MAX)
    }

    // ---- X3 lift-off, X4 repeat, X5 settle

    @Test
    fun `X3, one step made in the last 100 ms before the lift is undone`() {
        val bar = ValueBar(insulin, start = 20)
        bar.down(0)
        bar.drag(pitch / 2 + ValueBarRules.HYSTERESIS_DP, 500)
        assertThat(bar.index).isEqualTo(21)
        // the finger rolls as it lifts: 1,00 → 1,05 within 100 ms of the lift
        assertThat(bar.up(560)).isEqualTo(20)
    }

    @Test
    fun `X3, a step well before the lift stays`() {
        val bar = ValueBar(insulin, start = 20)
        bar.down(0)
        bar.drag(pitch / 2 + ValueBarRules.HYSTERESIS_DP, 500)
        assertThat(bar.up(500 + ValueBarRules.LIFT_GRACE_MS)).isEqualTo(21)
    }

    @Test
    fun `X3 undoes at most one step`() {
        val bar = ValueBar(carbs, start = 30)
        bar.down(0)
        bar.drag(pitch * 4, 990)
        assertThat(bar.index).isEqualTo(34)
        assertThat(bar.up(1_000)).isEqualTo(33)
    }

    @Test
    fun `X4, a held end repeats at a fixed rate and never faster`() {
        assertThat(ValueBarRules.stepsWhileHeld(0)).isEqualTo(1)
        assertThat(ValueBarRules.stepsWhileHeld(499)).isEqualTo(1)
        assertThat(ValueBarRules.stepsWhileHeld(500)).isEqualTo(2)
        val second = ValueBarRules.stepsWhileHeld(2_500) - ValueBarRules.stepsWhileHeld(1_500)
        val later = ValueBarRules.stepsWhileHeld(9_500) - ValueBarRules.stepsWhileHeld(8_500)
        assertThat(second).isEqualTo(5)
        assertThat(later).isEqualTo(second)
    }

    @Test
    fun `X5, settled only with the finger up and the value still for 500 ms`() {
        val bar = ValueBar(carbs, start = 45)
        assertThat(bar.settled(0)).isTrue()
        bar.down(0)
        // the finger is on: never settled
        assertThat(bar.settled(10_000)).isFalse()
        bar.drag(-36f, 100)
        bar.drag(-12f, 900)
        assertThat(bar.up(1_200)).isEqualTo(41)
        // 500 ms after the last change (900 ms)
        assertThat(bar.settled(900 + ValueBarRules.SETTLE_MS - 1)).isFalse()
        assertThat(bar.settled(900 + ValueBarRules.SETTLE_MS)).isTrue()
        val chip = ValueBar(carbs, start = 0)
        chip.set(30, 2_000)
        assertThat(chip.settled(2_400)).isFalse()
        assertThat(chip.settled(2_500)).isTrue()
    }

    @Test
    fun `X9, only a sideways drag is the bar's`() {
        assertThat(ValueBarRules.isBarDrag(12f, 4f)).isTrue()
        assertThat(ValueBarRules.isBarDrag(-12f, 7f)).isTrue()
        assertThat(ValueBarRules.isBarDrag(6f, 12f)).isFalse()
        assertThat(ValueBarRules.isBarDrag(10f, 8f)).isFalse()
    }

    // ---- chips

    @Test
    fun `carbs chips, 60 above max carbs is off and never clamped silently`() {
        val chips = WizardChips.carbs(carbs)
        assertThat(chips.map { it.amount }).containsExactly(15.0, 30.0, 45.0, 60.0).inOrder()
        assertThat(chips.last().aboveMax).isTrue()
        assertThat(chips.last().enabled).isFalse()
        assertThat(chips.take(3).all { it.enabled }).isTrue()
    }

    @Test
    fun `X1, insulin chips are exactly today's quick amounts with their checks`() {
        val offered = QuickAmountRules.State.Offered(listOf(QuickAmountRules.Pill(0.5, 0.5, false), QuickAmountRules.Pill(1.0, 1.0, false)))
        val chips = WizardChips.insulin(offered, insulin)
        assertThat(chips.map { it.index }).containsExactly(10, 20).inOrder()
        assertThat(chips.map { it.nominal }).containsExactly(0.5, 1.0).inOrder()
        assertThat(chips.all { it.enabled }).isTrue()
        // off with the reason (falling fast), never hidden
        val off = WizardChips.insulin(QuickAmountRules.State.Disabled(QuickAmountRules.Off.FallingFast), insulin)
        assertThat(off).hasSize(2)
        assertThat(off.all { !it.enabled && it.off == QuickAmountRules.Off.FallingFast }).isTrue()
        // hidden for this phone's role: no chips
        assertThat(WizardChips.insulin(QuickAmountRules.State.Hidden, insulin)).isEmpty()
        // a pill above the max bolus is off
        val small = WizardScale.insulin(maxBolus = 0.8, bolusStep = 0.05)
        val above = WizardChips.insulin(QuickAmountRules.State.Offered(listOf(QuickAmountRules.Pill(0.5, 0.5, false), QuickAmountRules.Pill(1.0, 1.0, true))), small)
        assertThat(above.map { it.enabled }).containsExactly(true, false).inOrder()
    }

    // ---- the hand-off to today's paths (§17)

    @Test
    fun `carbs always ask the calculator, an insulin chip is Quick, a moved bar is Own`() {
        assertThat(WizardHandOff.of(WizardMode.CARBS, ValueBar(carbs, 45), null)).isEqualTo(WizardHandOff.Calculator(45))
        assertThat(WizardHandOff.of(WizardMode.CARBS, ValueBar(carbs, 0), null)).isEqualTo(WizardHandOff.Nothing)
        val chips = WizardChips.insulin(QuickAmountRules.State.Offered(listOf(QuickAmountRules.Pill(0.5, 0.5, false), QuickAmountRules.Pill(1.0, 1.0, false))), insulin)
        val one = ValueBar(insulin, 20)
        assertThat(WizardHandOff.of(WizardMode.INSULIN, one, WizardChips.selected(chips, one.index))).isEqualTo(WizardHandOff.Quick(1.0))
        // nudged off the chip: no longer the quick amount, today's own amount
        one.nudge(+1, 0)
        assertThat(WizardChips.selected(chips, one.index)).isNull()
        val own = WizardHandOff.of(WizardMode.INSULIN, one, WizardChips.selected(chips, one.index)) as WizardHandOff.Own
        assertThat(own.amount).isWithin(1e-9).of(1.05)
        assertThat(WizardHandOff.of(WizardMode.INSULIN, ValueBar(insulin, 0), null)).isEqualTo(WizardHandOff.Nothing)
    }

    @Test
    fun `X2, the correction is the calculator with 0 g, never a fixed amount`() {
        assertThat(WizardHandOff.correction()).isEqualTo(WizardHandOff.Calculator(0))
    }

    @Test
    fun `B calm, Nur KH hands on the grams only, never an amount of insulin`() {
        val h: WizardHandOff = WizardHandOff.CarbsOnly(15)
        assertThat(h).isEqualTo(WizardHandOff.CarbsOnly(15))
        assertThat(h).isNotEqualTo(WizardHandOff.Calculator(15))
        assertThat(h is WizardHandOff.Own || h is WizardHandOff.Quick).isFalse()
        // the A paths stay as they were: carbs go to the calculator, never to carbs only
        assertThat(WizardHandOff.of(WizardMode.CARBS, ValueBar(carbs, 15), null)).isEqualTo(WizardHandOff.Calculator(15))
    }

    @Test
    fun `I6, a new mode starts from 0`() {
        // each mode has its own bar; switching builds a new one (the value is discarded)
        val first = ValueBar(carbs, 45)
        val next = ValueBar(insulin)
        assertThat(first.index).isEqualTo(45)
        assertThat(next.index).isEqualTo(0)
    }

    // ---- magnitude

    @Test
    fun `0,50 and 5,00 never look alike`() {
        assertThat(MagnitudePips.fills(0.5, 6.0)).containsExactly(0.5f, 0f, 0f, 0f, 0f, 0f).inOrder()
        assertThat(MagnitudePips.fills(5.0, 6.0)).containsExactly(1f, 1f, 1f, 1f, 1f, 0f).inOrder()
        assertThat(MagnitudePips.slots(0.8)).isEqualTo(1)
        assertThat(MagnitudePips.slots(25.0)).isEqualTo(MagnitudePips.MAX_SLOTS)
    }

    @Test
    fun `amber from 80 percent of the max bolus, the watch's NEAR MAX`() {
        assertThat(MagnitudePips.nearMax(4.75, 6.0)).isFalse()
        assertThat(MagnitudePips.nearMax(4.80, 6.0)).isTrue()
        assertThat(MagnitudePips.nearMax(6.0, 6.0)).isTrue()
        assertThat(MagnitudePips.nearMax(0.0, 0.0)).isFalse()
    }
}
