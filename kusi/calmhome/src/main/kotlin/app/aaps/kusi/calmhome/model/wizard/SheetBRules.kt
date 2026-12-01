package app.aaps.kusi.calmhome.model.wizard

import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * KUSI: calm wizard B calm "Ein Blatt". RENDER-ONLY PROTOTYPE (docs/kusi/insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md §23).
 *
 * The pure rules of the calm sheet: where it opens, where it sits on the screen, which start words the value bar shows,
 * what the insulin slot of the number line says, the one quiet text (the active insulin exactly once), the helper line,
 * the dock's label and style, and the rows of "Mehr". Nothing here computes a dose: the numbers are the stock
 * calculator's (`insulinAfterConstraints`) or the user's own amount. Choosing a value never gives anything; giving stays
 * the flow's own prepare, confirm (S6) and hold.
 */

/** How the sheet was opened from Calm home's Insulin button */
enum class SheetBEntry { TAP, LONG_PRESS }

/**
 * §23.1: a tap opens the calculator (Kohlenhydrate), the long press your own amount (Insulin, owner 1 Dec 2026). One
 * gesture, one result; the safer default (the calculator counts active insulin and a low) stays behind the plain tap.
 * Switching to "the last used tab" is a change of this one function (open point 23.26-1).
 */
object SheetBOpening {

    fun tab(entry: SheetBEntry): WizardMode = when (entry) {
        SheetBEntry.TAP        -> WizardMode.CARBS
        SheetBEntry.LONG_PRESS -> WizardMode.INSULIN
    }
}

/** The sheet's pages: the calm main page, and three pages that grow the sheet on purpose */
enum class SheetBPage { MAIN, MEHR, DETAILS, EXACT }

/**
 * §23.5: where the sheet's top sits (dp from the top of the window, a 4 dp grid). Either it leaves Calm home's whole hero
 * visible (top ≥ the hero's bottom + 12) or it covers all of it (full height, its top 8 dp under the capsule). It never
 * cuts the home's number, it grows only on purpose, it never shrinks while open (except back to the main page), and a
 * tab switch never changes it.
 */
object SheetBGeometry {

    const val HERO_GAP = 12f
    const val AIR_MAX = 136f
    const val AIR_MIN = 20f
    const val CAPSULE_GAP = 8f
    const val GRID = 4f

    /** a cue card needs this much air besides its own height: 8 dp under the header, 12 dp above the number */
    const val CUE_MARGIN = 20f

    /** §23.4: the fixed bands above the air (grabber + header) and below it (number to the bottom padding) */
    data class Bands(val topStack: Float, val bottomStack: Float)

    val BANDS_100 = Bands(topStack = 68f, bottomStack = 325f)
    val BANDS_130 = Bands(topStack = 76f, bottomStack = 352f)

    fun bands(fontScale: Float): Bands = if (fontScale >= 1.15f) BANDS_130 else BANDS_100

    fun snap(x: Float): Float = ceil(x / GRID - 1e-4f) * GRID

    data class Placement(val top: Float, val full: Boolean)

    /**
     * The calm top: under the whole hero, and no more air than [AIR_MAX]. [belowHeroTop] is where Calm home's next block
     * under the hero starts (the curve, its summary or the loop line). When the top would leave a sliver of that block
     * above the sheet, the sheet starts at the block's top (on the grid) and covers it whole, so nothing of the home is
     * half-sliced behind it: the air cap then gives way (more air, never a cut), and the 12 dp under the hero shrinks
     * to what is free above the block. The hero itself is never covered.
     */
    fun calmTop(screenH: Float, heroBottom: Float?, b: Bands, belowHeroTop: Float? = null): Float {
        val under = heroBottom?.let { snap(it + HERO_GAP) } ?: 0f
        val capped = max(under, screenH - (b.topStack + b.bottomStack + AIR_MAX))
        if (belowHeroTop == null || belowHeroTop >= capped - 0.5f) return capped
        val block = floor(belowHeroTop / GRID + 1e-4f) * GRID
        return max(min(under, block), heroBottom?.let { snap(it) } ?: 0f)
    }

    /** Full height: 8 dp under the capsule (row 1), so the capsule stays readable */
    fun fullTop(capsuleBottom: Float?): Float = (capsuleBottom ?: 0f) + CAPSULE_GAP

    /** The air the calm placement leaves between the header and the number */
    fun air(screenH: Float, top: Float, b: Bands): Float = screenH - top - b.topStack - b.bottomStack

    /** A cue of [cueHeight] dp fits into [air] */
    fun cueFits(cueHeight: Float, air: Float): Boolean = cueHeight <= 0f || cueHeight + CUE_MARGIN <= air + 0.5f

    /**
     * The placement for content that needs [needed] dp (the stacks plus any cue or growth; ≤ 0 = the calm state): the
     * calm top when it fits, else full height. [page] other than MAIN is always full height.
     */
    fun place(screenH: Float, heroBottom: Float?, capsuleBottom: Float?, b: Bands, needed: Float, page: SheetBPage = SheetBPage.MAIN, belowHeroTop: Float? = null): Placement {
        val calm = calmTop(screenH, heroBottom, b, belowHeroTop)
        return if (page == SheetBPage.MAIN && needed <= screenH - calm + 0.5f) Placement(calm, false) else Placement(fullTop(capsuleBottom), true)
    }

    /**
     * Grow only: while open the sheet takes [wanted] only when it is taller (a smaller top) than [current]; leaving a page
     * ([leavingPage]) is the one way back to the main page's height.
     */
    fun next(current: Placement, wanted: Placement, leavingPage: Boolean): Placement = when {
        leavingPage               -> wanted
        wanted.top < current.top  -> wanted
        else                      -> current
    }
}

/**
 * §23.10: the start words inside the value bar. Carbs 15 · 30 · 45 g up to the max carbs (no dead word: a word above the
 * max is not offered). Insulin: exactly today's quick amounts (X1), only those not above the max bolus; none when quick is
 * off (the reason goes to the helper) or hidden. They show while the finger is up at 0 or a word's value.
 */
object QuickWords {

    val CARBS: List<Int> = listOf(15, 30, 45)

    data class Word(
        /** the value on the mode's scale */
        val index: Int,
        /** grams, or the quick amount in units */
        val amount: Double,
        /** insulin: the quick pill's nominal amount (the Quick path's key) */
        val nominal: Double? = null
    )

    fun carbs(scale: WizardScale): List<Word> = CARBS.filter { it <= scale.maxIndex }.map { Word(it, it.toDouble()) }

    fun insulin(quick: QuickAmountRules.State, scale: WizardScale): List<Word> = when (quick) {
        is QuickAmountRules.State.Offered -> quick.pills.filter { !it.aboveMax && it.amount <= scale.maxValue + 0.0005 }.map { Word(scale.indexOf(it.amount), it.amount, it.nominal) }
        else                              -> emptyList()
    }

    /** the reason the insulin words are missing (the helper says it), null when they are offered or hidden */
    fun insulinOff(quick: QuickAmountRules.State): QuickAmountRules.Off? = (quick as? QuickAmountRules.State.Disabled)?.off

    /** the words show while the finger is up and the value is 0 or one of theirs; else the grip shows */
    fun visible(words: List<Word>, index: Int, touching: Boolean): Boolean = words.isNotEmpty() && !touching && (index == 0 || words.any { it.index == index })

    /** the word the value came from (drawn chosen), null when the bar moved off it */
    fun chosen(words: List<Word>, index: Int): Word? = if (index == 0) null else words.firstOrNull { it.index == index }
}

/**
 * §23.8: what the number line's insulin slot says on the carbs tab. Never a number for other grams or an older glucose:
 * the prototype's dimmed old number is gone.
 */
sealed interface IeSlot {

    /** "…": the finger is down, the value is settling, no result yet, or the result is for other grams or an older glucose */
    data object Pending : IeSlot

    /** the calculator's `insulinAfterConstraints` for exactly the grams and glucose on screen, > 0 */
    data class Number(val insulin: Double) : IeSlot

    /** "kein Insulin nötig": the result is 0 */
    data object NoneNeeded : IeSlot

    /** 0 g and the 0-g calculator gives > 0: words, never the big blue number, never the primary */
    data class Correction(val insulin: Double) : IeSlot

    /** "erst Glukose": the calculator has no fresh glucose (`InsulinFlowModel.sensorMissing`) */
    data object NeedGlucose : IeSlot

    companion object {

        private const val EPS = 0.0005

        /**
         * @param resultCarbs the grams the calculator's result is for (`wiz.carbs`), null = no result yet
         * @param resultGlucoseAt the time of the glucose the result was computed with, null = unknown
         * @param shownGlucoseAt the newest glucose the sheet shows, null = unknown
         */
        fun of(
            grams: Int, touching: Boolean, settled: Boolean, resultCarbs: Int?, insulin: Double, sensorMissing: Boolean, withoutGlucose: Boolean,
            resultGlucoseAt: Long? = null, shownGlucoseAt: Long? = null
        ): IeSlot = when {
            touching || !settled                                                                -> Pending
            sensorMissing && !withoutGlucose                                                    -> NeedGlucose
            resultCarbs == null || resultCarbs != grams                                         -> Pending
            resultGlucoseAt != null && shownGlucoseAt != null && resultGlucoseAt < shownGlucoseAt -> Pending
            grams <= 0 && insulin > EPS                                                         -> Correction(insulin)
            insulin > EPS                                                                       -> Number(insulin)
            else                                                                                -> NoneNeeded
        }
    }
}

/**
 * §23.8: the one quiet text under the number: a reasons segment and a facts segment, one element, one TalkBack node.
 * The active insulin appears exactly once per tab: inside the sum ("− 1,25 IE aktiv") or in the facts.
 */
object QuietText {

    enum class Fact {
        /** "7,4 ↗": only while the sheet covers Calm home's hero */
        GLUCOSE,

        /** "1,25 IE aktiv" */
        IOB,

        /** "1,25 IE aktiv, nicht gezählt" (amber) */
        IOB_NOT_COUNTED,

        /** "Letzter Bolus 1,00 IE vor 42 Min." / insulin tab: "Bolus 1,00 IE vor 42 Min." */
        LAST_BOLUS,

        /** "Heute noch kein Bolus" */
        NO_BOLUS
    }

    sealed interface Reasons {
        data object None : Reasons

        /** the summing line (carbs tab) */
        data class Sum(val line: WizardReasons.Line) : Reasons

        /** insulin tab: "Deine Menge · fest, ohne Rechner" · "Rechner jetzt: …" */
        data class Own(val calcNow: CalcNow) : Reasons
    }

    sealed interface CalcNow {
        data object NoInsulin : CalcNow
        data class Amount(val insulin: Double) : CalcNow
        data object NeedGlucose : CalcNow
        data object Pending : CalcNow
    }

    data class Model(val reasons: Reasons, val facts: List<Fact>) {

        /** how often the active insulin is said: always exactly once */
        val iobMentions: Int get() = (if ((reasons as? Reasons.Sum)?.line?.iobInLine == true) 1 else 0) + facts.count { it == Fact.IOB || it == Fact.IOB_NOT_COUNTED }
    }

    private fun bolus(hasLastBolus: Boolean) = if (hasLastBolus) Fact.LAST_BOLUS else Fact.NO_BOLUS

    /** The carbs tab: the sum only when the slot shows the calculator's answer for exactly these grams */
    fun carbs(slot: IeSlot, line: WizardReasons.Line?, hasLastBolus: Boolean, coversHero: Boolean): Model {
        val glucose = if (coversHero) listOf(Fact.GLUCOSE) else emptyList()
        val answer = slot is IeSlot.Number || slot is IeSlot.NoneNeeded || slot is IeSlot.Correction
        if (!answer || line == null || line.isEmpty) {
            val iob = if (answer && line?.active is WizardReasons.Active.NotCounted) Fact.IOB_NOT_COUNTED else Fact.IOB
            return Model(Reasons.None, glucose + iob + bolus(hasLastBolus))
        }
        val facts = when {
            line.iobInLine                                 -> listOf(bolus(hasLastBolus))
            line.active is WizardReasons.Active.NotCounted -> listOf(Fact.IOB_NOT_COUNTED, bolus(hasLastBolus))
            else                                           -> listOf(Fact.IOB, bolus(hasLastBolus))
        }
        return Model(Reasons.Sum(line), glucose + facts)
    }

    /** The insulin tab: your amount's label and the calculator now (V5), then the anti-stacking facts */
    fun insulin(calcNow: CalcNow, hasLastBolus: Boolean, coversHero: Boolean): Model =
        Model(Reasons.Own(calcNow), (if (coversHero) listOf(Fact.GLUCOSE) else emptyList()) + Fact.IOB + bolus(hasLastBolus))
}

/** §23.11: the helper line under the value bar, by priority; empty in the calm state */
sealed interface SheetBHelper {

    /** "Stopp: AAPS nimmt höchstens 48 g auf einmal." / "Stopp: dein Max-Bolus ist 6,00 IE." (amber, spoken once per push) */
    data class Wall(val mode: WizardMode) : SheetBHelper

    /** "Nahe deinem Max-Bolus (6,00 IE)." (amber) */
    data object NearMax : SheetBHelper

    /** "Schnellmengen aus: Glukose fällt schnell." (text2) */
    data class QuickOff(val off: QuickAmountRules.Off) : SheetBHelper

    /** Genau only: "0 bis 48 g" / "0 bis 6,00 IE (dein Max-Bolus)" */
    data class Range(val mode: WizardMode) : SheetBHelper

    companion object {

        fun of(scale: WizardScale, index: Int, quick: QuickAmountRules.State, page: SheetBPage): SheetBHelper? {
            val atMax = scale.maxIndex > 0 && index >= scale.maxIndex
            val off = if (scale.mode == WizardMode.INSULIN) QuickWords.insulinOff(quick) else null
            return when {
                atMax                                                                         -> Wall(scale.mode)
                scale.mode == WizardMode.INSULIN && MagnitudePips.nearMax(scale.value(index), scale.maxValue) -> NearMax
                page == SheetBPage.EXACT                                                      -> Range(scale.mode)
                off != null                                                                   -> QuickOff(off)
                else                                                                          -> null
            }
        }
    }
}

/** §23.13: the dock's primary: its words, its style and where it goes */
object SheetBDock {

    /** §23.13: a role change the user did not cause ignores taps this long after the new role appears */
    const val ROLE_LOCK_MS = 800L

    enum class Style {
        /** blue fill, onBlue ink: "… IE prüfen" */
        PRIMARY,

        /** text fill, surface ink: the safe carbs-only action under the thumb, "Fingerstich eingeben" */
        NEUTRAL,

        /** surface, dashed hair2 border, words always */
        DISABLED
    }

    sealed interface Label {
        data object Choose : Label
        data object LetGo : Label
        data object Wait : Label
        data class Review(val insulin: Double) : Label
        data class CarbsEnter(val grams: Int) : Label
        data class LowCarbsOnly(val grams: Int) : Label
        data object Fingerstick : Label
    }

    data class Dock(val label: Label, val style: Style, val handOff: WizardHandOff, val fingerstick: Boolean = false) {

        val enabled: Boolean get() = style != Style.DISABLED
    }

    /**
     * @param low Calm home's low rule says low (the red card shows): a warning, never a lock. On the carbs tab the safe
     *   action becomes the primary ("Nur 15 g KH eintragen", neutral) and the insulin path the first row of Mehr
     *   (two taps). On the insulin tab the amount stays the primary; the red card warns.
     * @param glucoseMissing the calculator has no fresh glucose and the user has not chosen "Ohne Glukose rechnen"
     * @param word the start word the insulin value came from (not moved): Quick semantics (X1)
     */
    fun of(
        mode: WizardMode, scale: WizardScale, index: Int, touching: Boolean, settled: Boolean, slot: IeSlot?, low: Boolean, glucoseMissing: Boolean,
        word: QuickWords.Word? = null
    ): Dock {
        if (index <= 0) return Dock(Label.Choose, Style.DISABLED, WizardHandOff.Nothing)
        if (touching) return Dock(Label.LetGo, Style.DISABLED, WizardHandOff.Nothing)
        return when (mode) {
            WizardMode.CARBS   -> when {
                glucoseMissing              -> Dock(Label.Fingerstick, Style.NEUTRAL, WizardHandOff.Nothing, fingerstick = true)
                // the safe action does not wait for the calculator
                low                         -> Dock(Label.LowCarbsOnly(index), Style.NEUTRAL, WizardHandOff.CarbsOnly(index))
                slot is IeSlot.Number       -> Dock(Label.Review(slot.insulin), Style.PRIMARY, WizardHandOff.Calculator(index))
                slot is IeSlot.NoneNeeded   -> Dock(Label.CarbsEnter(index), Style.NEUTRAL, WizardHandOff.Calculator(index))
                else                        -> Dock(Label.Wait, Style.DISABLED, WizardHandOff.Nothing)
            }

            WizardMode.INSULIN -> {
                val value = scale.value(index)
                val handOff = if (word != null && word.index == index) WizardHandOff.Quick(word.nominal ?: word.amount) else WizardHandOff.Own(value)
                if (settled) Dock(Label.Review(value), Style.PRIMARY, handOff) else Dock(Label.Review(value), Style.DISABLED, WizardHandOff.Nothing)
            }
        }
    }

    /**
     * The role-change lockout: [update] with every new dock; a change the user did not cause starts [ROLE_LOCK_MS] in
     * which [accepts] is false (a low arrives, glucose goes old, a new reading changes the answer). Drag, word and tab
     * changes are the user's and are not locked out.
     */
    class RoleLock {

        private var role: Pair<Label, Style>? = null
        private var lockedUntil = Long.MIN_VALUE

        fun update(dock: Dock, userCaused: Boolean, now: Long) {
            val next = roleOf(dock)
            val prev = role
            if (prev != null && prev != next && !userCaused) lockedUntil = now + ROLE_LOCK_MS
            role = next
        }

        fun accepts(now: Long): Boolean = now >= lockedUntil

        /** the label's kind and the style: a new amount on the same kind of button is not a new role */
        private fun roleOf(d: Dock): Pair<Label, Style> = (when (d.label) {
            is Label.Review       -> Label.Review(0.0)
            is Label.CarbsEnter   -> Label.CarbsEnter(0)
            is Label.LowCarbsOnly -> Label.LowCarbsOnly(0)
            else                  -> d.label
        }) to d.style
    }
}

/** §23.14: the text rows of "Mehr" per state; Pen-Dosis and Ganzer AAPS-Rechner always, on both tabs */
object SheetBMehr {

    sealed interface Row {
        /** low, grams > 0, result > 0: the insulin path, first and in blue (two taps, never a lock) */
        data class LowInsulin(val insulin: Double) : Row

        /** glucose old or missing: "Kein Messgerät? Ohne Glukose rechnen" */
        data object WithoutGlucose : Row

        /** "So rechnet AAPS": a result exists */
        data object How : Row

        /** "Genau eingeben": always */
        data object Exact : Row

        /** "Nur KH eintragen · 45 g": grams > 0, result > 0, no low */
        data class CarbsOnly(val grams: Int) : Row

        /** "Korrektur 1,25 IE prüfen": the 0-g calculator gives > 0 */
        data class Correction(val insulin: Double) : Row

        /** "Anpassen" (carbs tab; today's S3 in the wired build) */
        data object Adjust : Row

        data object Pen : Row
        data object FullCalculator : Row
    }

    /**
     * @param result the carbs tab's slot answer (> 0 = a number), the insulin tab's calculator now
     * @param hasResult the calculator has a result to explain
     * @param correction0g the 0-g calculator's answer
     */
    fun rows(mode: WizardMode, grams: Int, slot: IeSlot?, low: Boolean, glucoseMissing: Boolean, hasResult: Boolean, correction0g: Double): List<Row> = buildList {
        val number = (slot as? IeSlot.Number)?.insulin
        when (mode) {
            WizardMode.CARBS   -> {
                if (low && grams > 0 && number != null) add(Row.LowInsulin(number))
                if (glucoseMissing) add(Row.WithoutGlucose)
                if (hasResult) add(Row.How)
                add(Row.Exact)
                if (grams > 0 && number != null && !low) add(Row.CarbsOnly(grams))
                if (grams == 0 && correction0g > 0.0005) add(Row.Correction(correction0g))
                add(Row.Adjust)
                add(Row.Pen)
                add(Row.FullCalculator)
            }

            WizardMode.INSULIN -> {
                if (hasResult) add(Row.How)
                add(Row.Exact)
                if (correction0g > 0.0005) add(Row.Correction(correction0g))
                add(Row.Pen)
                add(Row.FullCalculator)
            }
        }
    }
}
