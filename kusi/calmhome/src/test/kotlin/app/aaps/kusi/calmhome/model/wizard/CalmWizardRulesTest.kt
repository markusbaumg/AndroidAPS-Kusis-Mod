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

    private val first = ValueBarRules.FIRST_STEP_DP

    @Test
    fun `fixed gearing (build 1615), the first step after 10 dp, every later one 7 dp further`() {
        assertThat(pitch).isEqualTo(7f)
        assertThat(first).isEqualTo(10f)
        val bar = ValueBar(carbs, start = 45)
        bar.down(0)
        assertThat(bar.drag(first - 0.5f, 10)).isEmpty()
        assertThat(bar.drag(1f, 20)).containsExactly(BarEvent.Step(46))
        // the next needs a full pitch more
        assertThat(bar.drag(pitch - 1f, 30)).isEmpty()
        assertThat(bar.drag(1f, 40)).containsExactly(BarEvent.Step(47))
    }

    @Test
    fun `45 to 40 g is 38 dp to the left (1614 - 58 dp)`() {
        val bar = ValueBar(carbs, start = 45)
        bar.down(0)
        bar.drag(-38f, 100)
        assertThat(bar.index).isEqualTo(40)
        bar.up(1_000)
        assertThat(bar.index).isEqualTo(40)
    }

    /**
     * Spec §25.1, measured: the finger travel for k steps, in one move and in 1 dp moves (a real drag), against 1614's
     * 10 + (k − 1) × 12. Never more than one step per pitch, never a step before the travel is there.
     */
    @Test
    fun `measured gearing - travel for k steps is 10 + (k - 1) x 7 dp, 1,6 to 1,7 times less than 1614 from 7 steps on`() {
        val wide = WizardScale.insulin(maxBolus = 10.0, bolusStep = 0.05)
        fun old(k: Int) = 10f + (k - 1) * 12f
        val table = mutableListOf<String>()
        for (k in listOf(1, 3, 7, 10, 20, 40)) {
            val need = ValueBarRules.travelFor(k)
            assertThat(need).isEqualTo(10f + (k - 1) * 7f)
            // one move: just short is one step less, the full travel is k steps
            ValueBar(wide).let { b -> b.down(0); b.drag(need - 0.01f, 10); assertThat(b.index).isEqualTo(k - 1) }
            ValueBar(wide).let { b -> b.down(0); b.drag(need, 10); assertThat(b.index).isEqualTo(k) }
            // 1 dp moves: the same count, one step per event at most
            ValueBar(wide).let { b ->
                b.down(0)
                var events = 0
                repeat(need.toInt()) { i -> b.drag(1f, 10L + i).also { e -> assertThat(e.size).isAtMost(1); events += e.size } }
                assertThat(b.index).isEqualTo(k)
                assertThat(events).isEqualTo(k)
            }
            table += "$k:${old(k).toInt()}/${need.toInt()}"
        }
        assertThat(table).containsExactly("1:10/10", "3:34/24", "7:82/52", "10:118/73", "20:238/143", "40:478/283").inOrder()
        assertThat(old(7) / ValueBarRules.travelFor(7).toDouble()).isWithin(0.01).of(1.58)
        assertThat(old(40) / ValueBarRules.travelFor(40).toDouble()).isWithin(0.01).of(1.69)
        // one swipe across a 268 dp track (S24, font 1,0): 37 steps (1614: 22)
        ValueBar(wide).let { b -> b.down(0); b.drag(268f, 10); assertThat(b.index).isEqualTo(37) }
        // from a 2,00 start one 240 dp swipe reaches 3,65 (+33 steps, 1614: +20 to 3,00)
        ValueBar(wide, start = 40).let { b -> b.down(0); b.drag(240f, 10); assertThat(b.value).isWithin(1e-9).of(3.65) }
    }

    @Test
    fun `a finger that lands and wobbles 9 dp makes no step`() {
        val bar = ValueBar(insulin, start = 20)
        bar.down(0)
        repeat(100) { i -> assertThat(bar.drag(if (i % 2 == 0) 9f else -9f, 10 + i * 10L)).isEmpty() }
        assertThat(bar.index).isEqualTo(20)
    }

    @Test
    fun `a finger that trembles 8 dp right at a detent never chatters`() {
        val bar = ValueBar(insulin, start = 20)
        bar.down(0)
        assertThat(bar.drag(first, 10)).containsExactly(BarEvent.Step(21))
        repeat(200) { i -> assertThat(bar.drag(if (i % 2 == 0) -4f else 4f, 20 + i * 10L)).isEmpty() }
        assertThat(bar.index).isEqualTo(21)
    }

    @Test
    fun `just after a step a small move back does not step back, 8 dp back does`() {
        val bar = ValueBar(insulin, start = 20)
        bar.down(0)
        bar.drag(first, 10)
        assertThat(bar.index).isEqualTo(21)
        assertThat(bar.drag(-(pitch / 2), 20)).isEmpty()
        assertThat(bar.index).isEqualTo(21)
        assertThat(bar.drag(-(pitch / 2 + 1f), 30)).containsExactly(BarEvent.Step(20))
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
        // pulling back answers after the first step's 10 dp, as from rest (nothing was stored past the wall)
        assertThat(bar.drag(-(first - 0.5f), 25)).isEmpty()
        assertThat(bar.drag(-0.5f, 30)).containsExactly(BarEvent.Step(47))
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
        bar.drag(first, 500)
        assertThat(bar.index).isEqualTo(21)
        // the finger rolls as it lifts: 1,00 → 1,05 within 100 ms of the lift
        assertThat(bar.up(560)).isEqualTo(20)
    }

    @Test
    fun `X3, a step well before the lift stays`() {
        val bar = ValueBar(insulin, start = 20)
        bar.down(0)
        bar.drag(first, 500)
        assertThat(bar.up(500 + ValueBarRules.LIFT_GRACE_MS)).isEqualTo(21)
    }

    @Test
    fun `X3 undoes at most two steps (7 dp - a lift's roll can make two)`() {
        assertThat(ValueBarRules.LIFT_UNDO_MAX).isEqualTo(2)
        val bar = ValueBar(carbs, start = 30)
        bar.down(0)
        bar.drag(ValueBarRules.travelFor(4), 990)
        assertThat(bar.index).isEqualTo(34)
        assertThat(bar.up(1_000)).isEqualTo(32)
        // and only the steps of the last 100 ms: two at 800 ms stay, the one at 950 ms is undone
        val b = ValueBar(carbs, start = 30)
        b.down(0)
        b.drag(ValueBarRules.travelFor(2), 800)
        b.drag(pitch, 950)
        assertThat(b.index).isEqualTo(33)
        assertThat(b.up(1_000)).isEqualTo(32)
        // nothing moves after the lift, and it settles 500 ms later
        assertThat(b.drag(500f, 1_010)).isEmpty()
        assertThat(b.settled(1_499)).isFalse()
        assertThat(b.settled(1_500)).isTrue()
    }

    /**
     * Dosing review R11 (gearing): the lift's undo never crosses a wall and never goes past the value the bar had 100 ms
     * before the lift; a step made more than 100 ms before the lift is kept
     */
    @Test
    fun `X3 at 7 dp - the undo never crosses a wall and never goes past the value 100 ms before the lift`() {
        // into the max wall within the last 100 ms: back to the value before, never further
        val max = ValueBar(carbs, start = 46)
        max.down(0)
        assertThat(max.drag(first, 950)).containsExactly(BarEvent.Step(47))
        assertThat(max.drag(pitch, 960)).containsExactly(BarEvent.Step(48))
        assertThat(max.drag(100f, 970)).containsExactly(BarEvent.Bump(Wall.MAX))
        assertThat(max.up(1_000)).isEqualTo(46)
        // into the min wall: back up to the value before, never below 0 and never past it
        val min = ValueBar(carbs, start = 2)
        min.down(0)
        min.drag(-first, 950)
        min.drag(-pitch, 960)
        assertThat(min.drag(-50f, 970)).containsExactly(BarEvent.Bump(Wall.MIN))
        assertThat(min.index).isEqualTo(0)
        assertThat(min.up(1_000)).isEqualTo(2)
        // a step back and forth within the last 100 ms: the value 100 ms before the lift (21), never past it
        val turn = ValueBar(insulin, start = 20)
        turn.down(0)
        turn.drag(first, 500)
        assertThat(turn.index).isEqualTo(21)
        assertThat(turn.drag(-8f, 950)).containsExactly(BarEvent.Step(20))
        assertThat(turn.drag(8f, 960)).containsExactly(BarEvent.Step(21))
        assertThat(turn.up(1_000)).isEqualTo(21)
        // a long drag ending at the wall 150 ms before the lift keeps everything (nothing was in the last 100 ms)
        val kept = ValueBar(carbs, start = 40)
        kept.down(0)
        kept.drag(200f, 850)
        assertThat(kept.index).isEqualTo(48)
        assertThat(kept.up(1_000)).isEqualTo(48)
        // every lift time: the value is always between the one 100 ms before the lift and the one at the lift
        for (lift in 1_000L..1_200L step 10) {
            val b = ValueBar(insulin, start = 20)
            b.down(0)
            val at = mutableListOf(0L to 20)
            for ((k, t) in listOf(800L, 880L, 940L, 990L).withIndex()) {
                b.drag(if (k == 0) first else pitch, t)
                at += t to b.index
            }
            val before = at.last { it.first <= lift - ValueBarRules.LIFT_GRACE_MS }.second
            val now = b.index
            val kept2 = b.up(lift)
            assertThat(kept2).isAtLeast(minOf(before, now))
            assertThat(kept2).isAtMost(maxOf(before, now))
            assertThat(now - kept2).isAtMost(ValueBarRules.LIFT_UNDO_MAX)
        }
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
        // build 1615's gearing: 48 dp of travel = 10 + 5 × 7 dp + rest = 6 steps (1614: 4)
        bar.drag(-36f, 100)
        bar.drag(-12f, 900)
        assertThat(bar.up(1_200)).isEqualTo(39)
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
