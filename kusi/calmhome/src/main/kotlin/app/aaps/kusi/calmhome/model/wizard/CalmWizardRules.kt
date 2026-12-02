package app.aaps.kusi.calmhome.model.wizard

import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.confirmcore.KusiConfirmBuilder
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sign

/*
 * KUSI: calm wizard. RENDER-ONLY PROTOTYPE (docs/kusi/insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md §8, §9, §14).
 *
 * Nothing in the live insulin flow uses this file yet: build 1611 behaves exactly as before. It computes no dose. It
 * only holds the number the user chooses (grams or units) as an integer index on a fixed scale, and says which of
 * today's paths that number would go to (§17). Choosing a number never gives anything: giving stays the flow's own
 * prepare, confirm and hold.
 */

/** What the user enters: either carbs or insulin, never both on one screen (owner, 1 Dec 2026) */
enum class WizardMode { CARBS, INSULIN }

/**
 * One mode's scale (§8.1): the value is always `index × step`, the index an integer from 0 to [maxIndex], so no float
 * drift can build up while the bar moves (Band graft). Carbs: 1 g a step up to AAPS's max carbs. Insulin: the pump's
 * bolus step up to the max bolus.
 */
data class WizardScale(val mode: WizardMode, val step: Double, val maxIndex: Int) {

    fun value(index: Int): Double = index.coerceIn(0, maxIndex) * step

    /** The index of [value], never above it (a value between two steps goes down to the lower one) */
    fun indexOf(value: Double): Int = floor(value / step + EPS).toInt().coerceIn(0, maxIndex)

    val maxValue: Double get() = maxIndex * step

    companion object {

        private const val EPS = 1e-6

        fun carbs(maxCarbs: Int): WizardScale = WizardScale(WizardMode.CARBS, 1.0, maxCarbs.coerceAtLeast(0))

        fun insulin(maxBolus: Double, bolusStep: Double): WizardScale {
            val s = if (bolusStep > 0.0) bolusStep else 0.05
            return WizardScale(WizardMode.INSULIN, s, floor(maxBolus.coerceAtLeast(0.0) / s + EPS).toInt())
        }
    }
}

/** The bar's two ends */
enum class Wall { MIN, MAX }

/** What one drag or nudge did: a step to [index] (one detent tick), or a push against a wall (one bump) */
sealed interface BarEvent {
    data class Step(val index: Int) : BarEvent
    data class Bump(val wall: Wall) : BarEvent
}

/**
 * The value bar's fixed rules (§8). One place, so the spec, the tests and a later build read the same numbers.
 */
object ValueBarRules {

    /**
     * Fixed gearing: one step per 7 dp of finger travel in both modes (build 1615, owner 2 Dec 2026: "dragging the bar is
     * a bit slow"; 1614 had 12 dp). Finger travel for k steps = [FIRST_STEP_DP] + (k − 1) × 7 dp, 1,6× to 1,7× less than
     * 1614 from 7 steps on (spec §25.1). Band R2's "8 dp blurred the haptics" was 8 dp for the first step too; here the
     * first step still needs [FIRST_STEP_DP] and every detent keeps its dead band ([HYSTERESIS_DP])
     */
    const val PITCH_DP = 7f

    /**
     * The first step from rest (and after a wall) needs this much travel, as in 1614 (half of 12 + 4): a finger that
     * lands and wobbles never makes a step, and a tap stays a tap
     */
    const val FIRST_STEP_DP = 10f

    /**
     * Between two detents a dead band of 2 × this (8 dp): a resting or trembling finger never makes the ticks chatter
     * (panel 2, P3). A step back needs half a pitch plus this from the last detent
     */
    const val HYSTERESIS_DP = 4f

    /** X3: a step made in the last 100 ms before the finger lifts is the lift's roll, not a choice: it is undone */
    const val LIFT_GRACE_MS = 100L

    /**
     * X3 at 7 dp: a lift that rolls the finger 10 to 15 dp can make two steps in those 100 ms, so up to two are undone,
     * never more (a quick deliberate drag that ends in a lift keeps all but its last two detents' worth of roll)
     */
    const val LIFT_UNDO_MAX = 2

    /**
     * The detent spacing the render-only prototypes A ("Zwei Schritte") and C ("Band") draw, as they were rendered on
     * 1 Dec (12 dp). Display only, never wired: B's bar (the one that ships) draws no per-step marks
     */
    const val DRAWN_PITCH_A_C_DP = 12f

    /** The finger travel for [steps] steps from rest, dp (the spec's gearing table, §25.1) */
    fun travelFor(steps: Int): Float = if (steps <= 0) 0f else FIRST_STEP_DP + (steps - 1) * PITCH_DP

    /** X5 / I5: the value must be still this long, finger up, before "… prüfen" turns on and the hero is final */
    const val SETTLE_MS = 500L

    /** X4: holding − or + repeats after this delay ... */
    const val REPEAT_DELAY_MS = 500L

    /** ... at this fixed rate (5 steps a second), never faster */
    const val REPEAT_MS = 200L

    /** X9: a drag belongs to the bar only when it is this much more sideways than up or down (else the sheet's) */
    const val DIRECTION_RATIO = 1.5f

    /** Steps a held − or + has made after [heldMs]: one at once, then one every [REPEAT_MS] from [REPEAT_DELAY_MS] */
    fun stepsWhileHeld(heldMs: Long): Int = when {
        heldMs < REPEAT_DELAY_MS -> 1
        else                     -> 2 + ((heldMs - REPEAT_DELAY_MS) / REPEAT_MS).toInt()
    }

    /** X9: whether a first move of ([dx], [dy]) dp starts a bar drag (sideways) or is left to the sheet */
    fun isBarDrag(dx: Float, dy: Float): Boolean = abs(dx) >= abs(dy) * DIRECTION_RATIO
}

/**
 * The relative value bar ("Wertleiste", §8): it moves the value by fixed steps of finger travel from wherever it is,
 * with no momentum (nothing moves after the finger lifts), no tap-to-jump (a tap on the bar does nothing), and a wall
 * at each end that bumps once and keeps no stored travel (pulling back answers at once).
 *
 * Times are the caller's clock in ms (the UI passes the frame time, tests a plain number).
 */
class ValueBar(val scale: WizardScale, start: Int = 0) {

    var index: Int = start.coerceIn(0, scale.maxIndex)
        private set

    /** the finger is on the bar */
    var touching: Boolean = false
        private set

    /** the last time the value changed (Long.MIN_VALUE = never: a value set when the screen opened is settled) */
    var lastChangeAt: Long = Long.MIN_VALUE
        private set

    /** the wall the value sits at, null between them */
    val atWall: Wall?
        get() = when {
            scale.maxIndex > 0 && index >= scale.maxIndex -> Wall.MAX
            index <= 0                                    -> Wall.MIN
            else                                          -> null
        }

    private var travel = 0f
    private var bumped: Wall? = null

    /** the first step from rest (or after a wall) is made: from here on every [ValueBarRules.PITCH_DP] is a step */
    private var engaged = false

    /** the steps of this touch, newest last: (time, direction), for the lift's undo (X3) */
    private val steps = ArrayDeque<Pair<Long, Int>>()

    private fun threshold(): Float = ValueBarRules.PITCH_DP / 2f + ValueBarRules.HYSTERESIS_DP

    fun down(now: Long) {
        touching = true
        travel = 0f
        bumped = null
        engaged = false
        steps.clear()
    }

    /** [dx] dp of sideways travel (right = more): the steps it made and any bump, in order */
    fun drag(dx: Float, now: Long): List<BarEvent> {
        if (!touching) return emptyList()
        val events = mutableListOf<BarEvent>()
        travel += dx
        val t = threshold()
        if (!engaged) {
            // from rest: nothing until the finger has travelled FIRST_STEP_DP; then it is geared as a detent's threshold,
            // so the first step comes at FIRST_STEP_DP and every later one a pitch further
            if (abs(travel) < ValueBarRules.FIRST_STEP_DP) return events
            engaged = true
            travel = sign(travel) * (t + (abs(travel) - ValueBarRules.FIRST_STEP_DP))
        }
        while (travel >= t) {
            if (index >= scale.maxIndex) {
                if (bumped != Wall.MAX) events += BarEvent.Bump(Wall.MAX)
                bumped = Wall.MAX
                // no stored travel: pulling back answers after the same first step as from rest, never a jump over the wall
                travel = 0f
                engaged = false
                break
            }
            index++
            travel -= ValueBarRules.PITCH_DP
            changed(now, +1)
            events += BarEvent.Step(index)
        }
        while (travel <= -t) {
            if (index <= 0) {
                if (bumped != Wall.MIN) events += BarEvent.Bump(Wall.MIN)
                bumped = Wall.MIN
                travel = 0f
                engaged = false
                break
            }
            index--
            travel += ValueBarRules.PITCH_DP
            changed(now, -1)
            events += BarEvent.Step(index)
        }
        if (bumped == Wall.MAX && index < scale.maxIndex || bumped == Wall.MIN && index > 0) bumped = null
        return events
    }

    /**
     * The finger lifts: the steps made in the last [ValueBarRules.LIFT_GRACE_MS] are undone (X3), at most
     * [ValueBarRules.LIFT_UNDO_MAX]. The value it keeps. Nothing moves after this (no momentum, no fling)
     */
    fun up(now: Long): Int {
        if (!touching) return index
        touching = false
        var undone = 0
        while (undone < ValueBarRules.LIFT_UNDO_MAX) {
            val last = steps.lastOrNull() ?: break
            if (now - last.first >= ValueBarRules.LIFT_GRACE_MS) break
            index = (index - last.second).coerceIn(0, scale.maxIndex)
            steps.removeAt(steps.lastIndex)
            undone++
        }
        if (undone > 0) lastChangeAt = now
        travel = 0f
        engaged = false
        steps.clear()
        return index
    }

    /** − / + (or one TalkBack adjust): one step; at a wall a bump and no change */
    fun nudge(direction: Int, now: Long): BarEvent {
        val d = direction.coerceIn(-1, 1)
        val next = index + d
        return when {
            d == 0                -> BarEvent.Step(index)
            next > scale.maxIndex -> BarEvent.Bump(Wall.MAX)
            next < 0              -> BarEvent.Bump(Wall.MIN)
            else                  -> {
                index = next
                lastChangeAt = now
                BarEvent.Step(index)
            }
        }
    }

    /** A chip or the exact keypad sets the value at once (above the max it stops at the wall: [atWall] says so) */
    fun set(newIndex: Int, now: Long) {
        val v = newIndex.coerceIn(0, scale.maxIndex)
        if (v != index) {
            index = v
            lastChangeAt = now
        }
    }

    /** X5 / I5: the value has been still for [ValueBarRules.SETTLE_MS] with the finger up */
    fun settled(now: Long): Boolean = !touching && (lastChangeAt == Long.MIN_VALUE || now - lastChangeAt >= ValueBarRules.SETTLE_MS)

    val value: Double get() = scale.value(index)

    private fun changed(now: Long, direction: Int) {
        lastChangeAt = now
        steps.addLast(now to direction)
        // only the newest few can ever be undone
        while (steps.size > ValueBarRules.LIFT_UNDO_MAX) steps.removeFirst()
    }
}

/**
 * The chip row (§9): one tap sets a common value. Carbs: 15 / 30 / 45 / 60 g. Insulin: exactly today's two quick
 * amounts (X1: they keep Quick's semantics, checks and words), so a chip above the max bolus or with the quick amounts
 * off is shown off, with the reason, never hidden.
 */
object WizardChips {

    val CARBS: List<Int> = listOf(15, 30, 45, 60)

    data class Chip(
        /** the value on the mode's scale */
        val index: Int,
        /** grams, or the quick pill's amount in units */
        val amount: Double,
        /** above max carbs or the max bolus: drawn off with the limit */
        val aboveMax: Boolean,
        /** the quick amounts are off (insulin only): drawn off, [off] says why */
        val off: QuickAmountRules.Off? = null,
        /** insulin: the quick pill's nominal amount (the Quick path's key) */
        val nominal: Double? = null
    ) {

        val enabled: Boolean get() = !aboveMax && off == null
    }

    fun carbs(scale: WizardScale): List<Chip> = CARBS.map { g -> Chip(index = g.coerceAtMost(scale.maxIndex), amount = g.toDouble(), aboveMax = g > scale.maxIndex) }

    /** The insulin chips from today's quick state: none when Quick is hidden for this phone's role */
    fun insulin(quick: QuickAmountRules.State, scale: WizardScale): List<Chip> = when (quick) {
        QuickAmountRules.State.Hidden      -> emptyList()
        is QuickAmountRules.State.Disabled -> QuickAmountRules.NOMINALS.map { n ->
            Chip(index = scale.indexOf(n), amount = n, aboveMax = n > scale.maxValue + 0.0005, off = quick.off, nominal = n)
        }

        is QuickAmountRules.State.Offered  -> quick.pills.map { p ->
            Chip(index = scale.indexOf(p.amount), amount = p.amount, aboveMax = p.aboveMax, nominal = p.nominal)
        }
    }

    /** The chip that matches the value, if any (drawn selected; a moved bar leaves it) */
    fun selected(chips: List<Chip>, index: Int): Chip? = chips.firstOrNull { it.enabled && it.index == index }
}

/**
 * Where a chosen value would go (§17): today's paths, unchanged. A carbs value always asks the calculator; an insulin
 * chip is today's quick amount; an insulin value from the bar or the keypad is today's own amount. A correction is
 * never a fixed amount (X2): it is the calculator with 0 g.
 */
sealed interface WizardHandOff {

    /**
     * The stock calculator with these carbs (0 = the S0 correction row) → prepare → S6 confirm → hold. B's wired build
     * carries the [insulin] it drew (dosing review R10, R2): the flow refuses the tap when the live result differs
     */
    data class Calculator(val carbs: Int, val insulin: Double? = null) : WizardHandOff

    /** Today's quick amount (FlowIntent.Quick with this nominal) → prepare → S6 → hold; B carries the [amount] it drew (R2) */
    data class Quick(val nominal: Double, val amount: Double? = null) : WizardHandOff

    /** Today's own amount (FlowIntent.Own) → prepare → S6 → hold */
    data class Own(val amount: Double) : WizardHandOff

    /**
     * KUSI: calm wizard (build 1615, dosing review R11-4). The untouched insulin start value (the setting "Startwert
     * Insulin"): a fixed amount the user did not pick on this screen. It goes the quick amounts' way (FlowIntent.Quick,
     * the identical batch an own amount builds, S6 "feste Menge, ohne Rechner", the quick checks at the end of the hold),
     * only while the start value's own rules still allow exactly this [amount] at the tap
     */
    data class Start(val amount: Double) : WizardHandOff

    /**
     * B calm (§23.19): "Nur 15 g KH eintragen" in a low, or Mehr "Nur KH eintragen · 45 g": today's carbs route (the
     * flow's onCarbs), no insulin. Whether the grams are carried into the carbs dialog is open (§23.26-3).
     */
    data class CarbsOnly(val grams: Int) : WizardHandOff

    /** Nothing chosen yet: "… prüfen" stays off */
    data object Nothing : WizardHandOff

    companion object {

        fun of(mode: WizardMode, bar: ValueBar, chip: WizardChips.Chip?): WizardHandOff = when (mode) {
            WizardMode.CARBS   -> if (bar.index > 0) Calculator(bar.index) else Nothing
            WizardMode.INSULIN -> when {
                bar.index <= 0                                       -> Nothing
                chip != null && chip.enabled && chip.index == bar.index -> Quick(chip.nominal ?: chip.amount)
                else                                                 -> Own(bar.value)
            }
        }

        /** The S0 line's correction: the calculator with 0 g, never Own(1,25) (X2) */
        fun correction(): WizardHandOff = Calculator(0)
    }
}

/**
 * The magnitude cue under an insulin value (§10.3, Band R3 and Drehrad graft): one slot per whole unit up to the max
 * bolus, each filled by its share, so "0,50" (half a slot) and "5,00" (five slots) never look alike; amber from
 * [KusiConfirmBuilder.NEAR_MAX_FRACTION] of the max bolus (the watch's NEAR MAX).
 */
object MagnitudePips {

    const val MAX_SLOTS = 10

    fun slots(maxBolus: Double): Int = ceil(maxBolus.coerceAtLeast(0.0) - 1e-9).toInt().coerceIn(1, MAX_SLOTS)

    /** Each slot's fill, 0..1 */
    fun fills(units: Double, maxBolus: Double): List<Float> = (0 until slots(maxBolus)).map { i -> (units - i).coerceIn(0.0, 1.0).toFloat() }

    fun nearMax(units: Double, maxBolus: Double): Boolean = maxBolus > 0.0 && units > 0.0 && units >= maxBolus * KusiConfirmBuilder.NEAR_MAX_FRACTION - 0.0005
}
