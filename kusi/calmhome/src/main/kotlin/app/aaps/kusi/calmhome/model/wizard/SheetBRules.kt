package app.aaps.kusi.calmhome.model.wizard

import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.insulin.FlowGlucose
import app.aaps.kusi.calmhome.model.insulin.FlowLowWarning
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowFacts
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.confirmcore.KusiConfirmBuilder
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
 * §23.1, §25.2 decision 1 (build 1615, owner 2 Dec 2026): a tap opens the tab of the setting "Insulin-Blatt öffnet mit"
 * ([first], Kohlenhydrate by default), the long press the other one. One gesture, one result.
 *
 * In a low (the red card) or with old or missing glucose ([carbsFirst]) the sheet always opens on Kohlenhydrate, by tap
 * and by hold: the calculator counts the low and the active insulin, and the carbs tab leads with "Nur KH eintragen".
 * Insulin stays one tab tap away, never locked (owner, 30 Nov 2026: a low warns, it never locks).
 */
object SheetBOpening {

    fun tab(entry: SheetBEntry, first: WizardMode = WizardMode.CARBS, carbsFirst: Boolean = false): WizardMode = when {
        carbsFirst               -> WizardMode.CARBS
        entry == SheetBEntry.TAP -> first
        else                     -> other(first)
    }

    fun other(mode: WizardMode): WizardMode = if (mode == WizardMode.CARBS) WizardMode.INSULIN else WizardMode.CARBS

    /**
     * The sheet opens on Kohlenhydrate whatever the setting: Calm home's low rule says low (the red card, also a stale
     * low: [FlowLowWarning]), or the flow's glucose rule wants a fingerstick (old, missing, frozen or flagged, 9 min:
     * [FlowGlucose.needsFingerstick])
     */
    fun carbsFirst(heroRange: GlucoseRange?, flow: InsulinFlowFacts, availability: InsulinAvailability, now: Long): Boolean =
        FlowLowWarning.source(heroRange, null) != null || FlowGlucose.needsFingerstick(flow, availability, now)
}

/**
 * The sheet's pages: the calm main page, and the pages that grow the sheet on purpose. [ADJUST] is today's S3
 * ("Anpassen", the wired build's Mehr row: trend, COB, TT, %, correction, eating time, carbs type)
 */
enum class SheetBPage { MAIN, MEHR, DETAILS, EXACT, ADJUST }

/**
 * §23.5: where the sheet's top sits (dp from the top of the window, a 4 dp grid). Either it leaves Calm home's whole hero
 * visible (top ≥ the hero's bottom + 12) or it covers all of it: at content height, its top in Calm home's empty band
 * between the capsule and the hero (§23.29 F6), or full height, its top 8 dp under the capsule. It never cuts the home's
 * number, it grows only on purpose, it never shrinks while open (except back to the main page), and a tab switch never
 * changes it: both tabs size the cue zone for the larger of their cues ([need]).
 */
object SheetBGeometry {

    const val HERO_GAP = 12f

    /** the render-only prototype's air cap (B2's frames, kept byte for byte) */
    const val AIR_MAX = 136f

    /**
     * KUSI: calm wizard (build 1615, §25.2 decision 5): the wired sheet's air cap. It changes the sheet only where the
     * air was above 96 dp: 412 × 836 dp at font 1,0 (136 → 96 dp) and 776 dp at font 1,0 (119 → 96 dp); at 745 dp and
     * at font 1,3 the top under the hero decides as before
     */
    const val AIR_MAX_WIRED = 96f
    const val AIR_MIN = 20f
    const val CAPSULE_GAP = 8f
    const val GRID = 4f

    /** a cue card needs this much air besides its own height: 8 dp under the header, 12 dp above the number */
    const val CUE_MARGIN = 20f

    /** FlowFrame's chrome above the sheet's content: the grabber, 10 + 4 + 6 dp (plus the navigation bar on a phone) */
    const val CHROME = 20f

    /** §23.4: the fixed bands above the air (grabber + header) and below it (number to the bottom padding) */
    data class Bands(val topStack: Float, val bottomStack: Float)

    val BANDS_100 = Bands(topStack = 68f, bottomStack = 325f)
    val BANDS_130 = Bands(topStack = 76f, bottomStack = 352f)

    fun bands(fontScale: Float): Bands = if (fontScale >= 1.15f) BANDS_130 else BANDS_100

    fun snap(x: Float): Float = ceil(x / GRID - 1e-4f) * GRID

    private fun floor4(x: Float): Float = floor(x / GRID + 1e-4f) * GRID

    enum class Kind {
        /** under the whole hero: the home's number stays visible */
        CALM,

        /** content height: the top in the home's empty band between the capsule and the hero, the hero covered whole */
        CONTENT,

        /** full height, 8 dp under the capsule */
        FULL
    }

    data class Placement(val top: Float, val kind: Kind) {

        val full: Boolean get() = kind == Kind.FULL

        /** the sheet covers Calm home's hero: the quiet text then starts with the glucose */
        val coversHero: Boolean get() = kind != Kind.CALM
    }

    /**
     * The calm top: under the whole hero, and no more air than [AIR_MAX]. [belowHeroTop] is where Calm home's next block
     * under the hero starts (the curve, its summary or the loop line). When the top would leave a sliver of that block
     * above the sheet, the sheet starts at the block's top (on the grid) and covers it whole, so nothing of the home is
     * half-sliced behind it: the air cap then gives way (more air, never a cut), and the 12 dp under the hero shrinks
     * to what is free above the block. The hero itself is never covered.
     */
    fun calmTop(screenH: Float, heroBottom: Float?, b: Bands, belowHeroTop: Float? = null, airMax: Float = AIR_MAX): Float {
        val under = heroBottom?.let { snap(it + HERO_GAP) } ?: 0f
        val capped = max(under, screenH - (b.topStack + b.bottomStack + airMax))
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
     * The height the sheet needs (dp), from the natural heights of its parts: the chrome, the header, everything under
     * the air (number, bar, helper, dock), and the air: the largest of [cues] (each with its 20 dp margins; both tabs'
     * cue stacks on the main page, so a tab switch never changes the height), at least [AIR_MIN].
     */
    fun need(header: Float, lower: Float, cues: List<Float>, chrome: Float = CHROME): Float =
        chrome + header + lower + max(AIR_MIN, cues.maxOrNull() ?: 0f)

    /**
     * The placement for content that needs [needed] dp (≤ 0 = the calm state): the calm top when it fits; else the
     * content top in the home's empty band between the capsule and [heroTop] (the top of the first home block under
     * the capsule: the sheet then covers the hero whole); else full height. Mehr and Details are always full height
     * (scrolling lists). Without [heroTop] there is no band: full height.
     */
    fun place(
        screenH: Float, heroBottom: Float?, capsuleBottom: Float?, b: Bands, needed: Float, page: SheetBPage = SheetBPage.MAIN, belowHeroTop: Float? = null,
        heroTop: Float? = null, airMax: Float = AIR_MAX
    ): Placement {
        val full = fullTop(capsuleBottom)
        if (page == SheetBPage.MEHR || page == SheetBPage.DETAILS || page == SheetBPage.ADJUST) return Placement(full, Kind.FULL)
        val calm = calmTop(screenH, heroBottom, b, belowHeroTop, airMax)
        if (needed <= screenH - calm + 0.5f) return Placement(calm, Kind.CALM)
        if (heroTop == null) return Placement(full, Kind.FULL)
        val top = min(floor4(screenH - needed), floor4(heroTop))
        return if (top <= full + 0.5f) Placement(full, Kind.FULL) else Placement(top, Kind.CONTENT)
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
 * off (the reason goes to the helper) or hidden. They show whenever the finger is up (§23.29 F2: under the gauge, the
 * carbs words at their values, the insulin words as one centred row); the grip shows only while the finger is on.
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

    /** the words show whenever the finger is up; while it is on, the grip shows in their place */
    fun visible(words: List<Word>, touching: Boolean): Boolean = words.isNotEmpty() && !touching

    /**
     * Where a carbs word's label is centred on the track, as a share of its width (0 … 1): at its value (§23.29 F2), so
     * "15 g" sits where the 15 g fill ends. The insulin words are not placed on the gauge (0,50 and 1,00 are 19 dp
     * apart on six segments); they are one centred row.
     */
    fun share(word: Word, scale: WizardScale): Float = if (scale.maxIndex > 0) (word.index.toFloat() / scale.maxIndex).coerceIn(0f, 1f) else 0f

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
         * @param resultCarbs the grams the calculator's result is for, null = no result yet. The wired host must take it
         *   from the result, not from the typed grams (the view model writes `carbs` before the result: §23.29 W4)
         * @param resultGlucoseAt the time of the reading the result was computed with (the view model's followed
         *   reading), null = unknown: then the result is pending unless no glucose is used (§23.29 W2, required)
         * @param shownGlucoseAt the newest reading the sheet shows, null = none
         */
        fun of(
            grams: Int, touching: Boolean, settled: Boolean, resultCarbs: Int?, insulin: Double, sensorMissing: Boolean, withoutGlucose: Boolean,
            resultGlucoseAt: Long?, shownGlucoseAt: Long?
        ): IeSlot = when {
            touching || !settled                                                  -> Pending
            sensorMissing && !withoutGlucose                                      -> NeedGlucose
            resultCarbs == null || resultCarbs != grams                           -> Pending
            !withoutGlucose && staleGlucose(resultGlucoseAt, shownGlucoseAt)      -> Pending
            grams <= 0 && insulin > EPS                                           -> Correction(insulin)
            insulin > EPS                                                         -> Number(insulin)
            else                                                                  -> NoneNeeded
        }

        /** the result's reading is unknown or older than the newest one on screen */
        fun staleGlucose(resultGlucoseAt: Long?, shownGlucoseAt: Long?): Boolean =
            resultGlucoseAt == null || (shownGlucoseAt != null && resultGlucoseAt < shownGlucoseAt)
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

        /** "Letzter Bolus 1,00 IE vor 42 Min." (both tabs, §23.29 F12) */
        LAST_BOLUS,

        /** "Heute noch kein Bolus" */
        NO_BOLUS
    }

    sealed interface Reasons {
        data object None : Reasons

        /** the summing line (carbs tab) */
        data class Sum(val line: WizardReasons.Line) : Reasons

        /**
         * insulin tab: "Feste Menge, ohne Rechner" · "Rechner jetzt: …". [start]: KUSI: calm wizard (build 1615, UX review
         * F4): the value is the untouched start value, so the label says where it comes from right under the number
         * ("Startwert, ohne Rechner"): never read as the app's advice next to "Rechner jetzt"
         */
        data class Own(val calcNow: CalcNow, val start: Boolean = false) : Reasons
    }

    sealed interface CalcNow {
        data object NoInsulin : CalcNow
        data class Amount(val insulin: Double) : CalcNow
        data object NeedGlucose : CalcNow
        data object Pending : CalcNow

        /** the calculator's 0-g answer is on screen (an amount or "kein Insulin") */
        val current: Boolean get() = this is Amount || this == NoInsulin
    }

    /**
     * §23.29 F4: the insulin tab's "Rechner jetzt" is the calculator's answer for 0 g and the newest reading, or "…".
     * Right after a tab switch (the result is still for the grams of the carbs tab) or a new reading it is pending, so
     * no amount of another state is shown, and the Korrektur row of Mehr is not offered.
     */
    fun calcNow(
        initialized: Boolean, hasResult: Boolean, resultCarbs: Int?, insulin: Double, sensorMissing: Boolean, withoutGlucose: Boolean,
        resultGlucoseAt: Long?, shownGlucoseAt: Long?
    ): CalcNow = when {
        sensorMissing && !withoutGlucose                                         -> CalcNow.NeedGlucose
        !initialized || !hasResult || resultCarbs != 0                           -> CalcNow.Pending
        !withoutGlucose && IeSlot.staleGlucose(resultGlucoseAt, shownGlucoseAt)  -> CalcNow.Pending
        insulin > 0.0005                                                         -> CalcNow.Amount(insulin)
        else                                                                     -> CalcNow.NoInsulin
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

    /**
     * The insulin tab: your amount's label and the calculator now (V5), then the anti-stacking facts, worded as on the
     * carbs tab. [start]: the untouched start value (build 1615, UX review F4: "Startwert, ohne Rechner")
     */
    fun insulin(calcNow: CalcNow, hasLastBolus: Boolean, coversHero: Boolean, start: Boolean = false): Model =
        Model(Reasons.Own(calcNow, start), (if (coversHero) listOf(Fact.GLUCOSE) else emptyList()) + Fact.IOB + bolus(hasLastBolus))

    /**
     * §23.29 F5: packs the facts into lines: as many as fit on a line, joined by " · ", a new line for the next. No line
     * ever ends or starts with "·". [fits] measures one line.
     */
    fun <T> packLines(parts: List<T>, join: (List<T>) -> T, fits: (T) -> Boolean): List<T> {
        val lines = mutableListOf<T>()
        var current = mutableListOf<T>()
        parts.forEach { p ->
            if (current.isNotEmpty() && !fits(join(current + p))) {
                lines += join(current)
                current = mutableListOf()
            }
            current += p
        }
        if (current.isNotEmpty()) lines += join(current)
        return lines
    }
}

/** §23.11: the helper line under the value bar, by priority; empty in the calm state */
sealed interface SheetBHelper {

    /** "Stopp: AAPS nimmt höchstens 48 g auf einmal." / "Stopp: dein Max-Bolus ist 6,00 IE." (amber, spoken once per push) */
    data class Wall(val mode: WizardMode) : SheetBHelper

    /** "Nahe deinem Max-Bolus (6,00 IE)." (amber): the insulin tab's own amount, or the carbs tab's answer (§23.29 F2) */
    data class NearMax(val maxBolus: Double) : SheetBHelper

    /**
     * "Schnellmengen aus: Glukose fällt schnell." (text2); "Schnellmengen aus." when the cue zone already says why
     * ([short], the insulin tab's amber "Glukose fällt schnell", §23.29 F7). [amber]: KUSI: calm wizard (build 1615,
     * §25.2 decision 10), at font 1,15 and up the wired insulin tab says falling fast here in amber, one line, in place
     * of the cue ("Glukose fällt schnell: Schnellmengen aus."). [noStart]: KUSI: calm wizard (build 1615, UX review F2):
     * a start value is set for this tab and withheld, so the words say that too ("Kein Startwert · Schnellmengen aus.",
     * at a large font "Glukose fällt schnell: kein Startwert")
     */
    data class QuickOff(val off: QuickAmountRules.Off, val short: Boolean = false, val amber: Boolean = false, val noStart: Boolean = false) : SheetBHelper

    /** KUSI: calm wizard (build 1615, R11-7): a start value withheld, and why ("Kein Startwert: Bolus vor 12 Min.") */
    data class StartOff(val why: StartValueRules.Why) : SheetBHelper

    /** KUSI: calm wizard (build 1615, R11-7): the untouched start value: "Startwert aus den Einstellungen" (quiet, text2) */
    data object StartShown : SheetBHelper

    /** Genau only: "0 bis 48 g" / "0 bis 6,00 IE (dein Max-Bolus)" */
    data class Range(val mode: WizardMode) : SheetBHelper

    companion object {

        /**
         * @param carbsAnswer the carbs tab's number (`IeSlot.Number`), so 5,25 IE is told from 0,45 IE by more than its
         *   digits (§23.29 F2); null on the insulin tab and while there is no number
         * @param maxBolus the max bolus (the insulin scale's max; the carbs scale's max is grams)
         * @param fallingCue the cue zone says "Glukose fällt schnell" (the helper then only says that quick is off)
         * @param fallingLarge KUSI: calm wizard (build 1615, §25.2 decision 10): the wired insulin tab at font 1,15 and up,
         *   glucose falling fast: no cue, the helper says it in amber (one line, no extra height)
         * @param startWhy KUSI: calm wizard (build 1615, R11-7): a withheld start value's reason, while the value is the
         *   untouched 0; only reasons with their own words ([StartValueRules.Why.ownWords]) show here
         * @param startShown the value is the untouched start value: the quiet provenance line, lowest priority
         *
         * Order (R11-7; build 1615 review fixes: code review F3, UX review F2): the wall (and the near-max and Genau's
         * range words), then falling fast at a large font, then the quick-off words, then a withheld start value's own
         * words, then the provenance line. The quick amounts' state is the live one, so when they go off later in the
         * open the line says why the words are off; a start value that is set and withheld adds "kein Startwert" to the
         * quick-off words ([QuickOff.noStart]), so its 0 is never left without words while the quick amounts are off.
         */
        fun of(
            scale: WizardScale, index: Int, quick: QuickAmountRules.State, page: SheetBPage, carbsAnswer: Double? = null,
            maxBolus: Double = scale.maxValue, fallingCue: Boolean = false, fallingLarge: Boolean = false,
            startWhy: StartValueRules.Why? = null, startShown: Boolean = false
        ): SheetBHelper? {
            val atMax = scale.maxIndex > 0 && index >= scale.maxIndex
            val off = if (scale.mode == WizardMode.INSULIN) QuickWords.insulinOff(quick) else null
            return when {
                atMax                                                                                          -> Wall(scale.mode)
                scale.mode == WizardMode.INSULIN && MagnitudePips.nearMax(scale.value(index), scale.maxValue)  -> NearMax(scale.maxValue)
                scale.mode == WizardMode.CARBS && carbsAnswer != null && MagnitudePips.nearMax(carbsAnswer, maxBolus) -> NearMax(maxBolus)
                page == SheetBPage.EXACT                                                                       -> Range(scale.mode)
                scale.mode == WizardMode.INSULIN && fallingLarge                                               -> QuickOff(QuickAmountRules.Off.FallingFast, amber = true, noStart = startWhy != null)
                off != null                                                                                    -> QuickOff(off, short = fallingCue && off == QuickAmountRules.Off.FallingFast, noStart = startWhy != null)
                startWhy != null && startWhy.ownWords                                                          -> StartOff(startWhy)
                startShown                                                                                     -> StartShown
                else                                                                                           -> null
            }
        }
    }
}

/** §23.12: which state cues the cue zone shows besides the low card and the old-glucose card */
object SheetBCues {

    /**
     * §23.29 F7: the insulin tab says "Glukose fällt schnell" in amber, as the carbs tab's hints line does (a fixed amount
     * counts no trend at all); in a low the red card speaks for the glucose instead
     */
    fun insulinFallingFast(deltaMgdl: Double?, low: Boolean): Boolean = !low && deltaMgdl != null && deltaMgdl <= KusiConfirmBuilder.FALLING_FAST_MGDL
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

        /** KUSI: calm wizard (wired): the flow's own reason keeps the primary off, in its words ([SheetBLive.Gate]) */
        data class Gated(val gate: SheetBLive.Gate) : Label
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
     * @param gate KUSI: calm wizard (wired): the flow's own reason to keep the primary off ([SheetBLive.gate]); the
     *   prototype's renders keep [SheetBLive.Gate.Open]. Only the two navigations of the carbs tab (the fingerstick, the
     *   carbs-only route in a low) pass a gate other than "not ready" and "checking": neither gives insulin
     *
     * @param lowAtZero KUSI: calm wizard (build 1615, §25.2 decision 2, wired only): in a low the carbs tab leads with
     *   "Nur KH eintragen" also at 0 g (the sheet opens on Kohlenhydrate at 0 g in a low), as the neutral primary that
     *   opens the stock carbs dialog: no insulin. The order stays: "Fingerstich eingeben" (old glucose) comes first
     * @param start KUSI: calm wizard (build 1615, R11-4): the insulin value is the untouched start value: its hand-off is
     *   [WizardHandOff.Start] (the fixed-amount path with the quick amounts' checks), never an own amount
     * @param fingerstickAtZero KUSI: calm wizard (build 1615, UX review F1, wired only): with old or missing glucose the
     *   carbs tab offers "Fingerstich eingeben" also at 0 g (the sheet opens on Kohlenhydrate at 0 g then). It only
     *   navigates to build 1613's fingerstick field: no insulin, no carbs. The prototype keeps "Menge wählen" at 0 g
     *
     * Every hand-off carries the insulin the sheet drew (dosing review R10, R2), so the flow can refuse a tap whose value
     * changed under the thumb instead of taking the live one.
     */
    fun of(
        mode: WizardMode, scale: WizardScale, index: Int, touching: Boolean, settled: Boolean, slot: IeSlot?, low: Boolean, glucoseMissing: Boolean,
        word: QuickWords.Word? = null, gate: SheetBLive.Gate = SheetBLive.Gate.Open, lowAtZero: Boolean = false, start: Boolean = false,
        fingerstickAtZero: Boolean = false
    ): Dock {
        // at 0 g only the two navigations of the carbs tab (neither gives insulin): the carbs-only route in a low, the fingerstick
        val atZero = mode == WizardMode.CARBS && ((lowAtZero && low) || (fingerstickAtZero && glucoseMissing))
        if (index <= 0 && !atZero) return Dock(Label.Choose, Style.DISABLED, WizardHandOff.Nothing)
        if (touching) return Dock(Label.LetGo, Style.DISABLED, WizardHandOff.Nothing)
        if (gate == SheetBLive.Gate.NotReady || gate == SheetBLive.Gate.Checking) return Dock(Label.Gated(gate), Style.DISABLED, WizardHandOff.Nothing)
        return when (mode) {
            WizardMode.CARBS   -> when {
                glucoseMissing              -> Dock(Label.Fingerstick, Style.NEUTRAL, WizardHandOff.Nothing, fingerstick = true)
                // the safe action does not wait for the calculator
                low                         -> Dock(Label.LowCarbsOnly(index), Style.NEUTRAL, WizardHandOff.CarbsOnly(index))
                !gate.open                  -> Dock(Label.Gated(gate), Style.DISABLED, WizardHandOff.Nothing)
                slot is IeSlot.Number       -> Dock(Label.Review(slot.insulin), Style.PRIMARY, WizardHandOff.Calculator(index, slot.insulin))
                slot is IeSlot.NoneNeeded   -> Dock(Label.CarbsEnter(index), Style.NEUTRAL, WizardHandOff.Calculator(index, 0.0))
                else                        -> Dock(Label.Wait, Style.DISABLED, WizardHandOff.Nothing)
            }

            WizardMode.INSULIN -> {
                val value = scale.value(index)
                val handOff = when {
                    word != null && word.index == index -> WizardHandOff.Quick(word.nominal ?: word.amount, value)
                    start                               -> WizardHandOff.Start(value)
                    else                                -> WizardHandOff.Own(value)
                }
                when {
                    !gate.open -> Dock(Label.Gated(gate), Style.DISABLED, WizardHandOff.Nothing)
                    settled    -> Dock(Label.Review(value), Style.PRIMARY, handOff)
                    else       -> Dock(Label.Review(value), Style.DISABLED, WizardHandOff.Nothing)
                }
            }
        }
    }

    /**
     * The role-change lockout: [update] with every new dock; a change the user did not cause starts [ROLE_LOCK_MS] in
     * which [accepts] is false: a low arrives, glucose goes old, and (§23.29 W2) a new reading or the IOB changes the
     * amount under the thumb ("2,80 IE prüfen" becomes "2,55 IE prüfen"). Drag, word and tab changes are the user's and
     * are not locked out.
     */
    class RoleLock {

        private var role: Any? = null
        private var lockedUntil = Long.MIN_VALUE

        /** the dock's role: its words, its style and the kind of its hand-off (R3: Quick never turns into Own unseen) */
        fun update(dock: Dock, userCaused: Boolean, now: Long) = update(Triple(dock.label, dock.style, dock.handOff::class), userCaused, now)

        /** any role, e.g. the rows of Mehr with their amounts (dosing review R10, R2) */
        fun update(next: Any, userCaused: Boolean, now: Long) {
            val prev = role
            if (prev != null && prev != next && !userCaused) lockedUntil = now + ROLE_LOCK_MS
            role = next
        }

        fun accepts(now: Long): Boolean = now >= lockedUntil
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
     * The 0-g calculator's answer that Mehr may offer as "Korrektur … prüfen", only when it is on screen as that answer
     * (§23.29 F4): the carbs tab's IE slot says "Korrektur 1,25 IE" (0 g, current), the insulin tab's "Rechner jetzt"
     * is a current amount. Never `insulinAfterConstraints` of another state (45 g right after 45 → 0 g, a tab switch).
     */
    fun correction0g(mode: WizardMode, slot: IeSlot?, calcNow: QuietText.CalcNow?): Double = when (mode) {
        WizardMode.CARBS   -> (slot as? IeSlot.Correction)?.insulin ?: 0.0
        WizardMode.INSULIN -> (calcNow as? QuietText.CalcNow.Amount)?.insulin ?: 0.0
    }

    /** "So rechnet AAPS" explains a result that is on screen: the carbs tab's answer, the insulin tab's current "Rechner jetzt" */
    fun hasResult(mode: WizardMode, slot: IeSlot?, calcNow: QuietText.CalcNow?): Boolean = when (mode) {
        WizardMode.CARBS   -> slot is IeSlot.Number || slot is IeSlot.NoneNeeded || slot is IeSlot.Correction
        WizardMode.INSULIN -> calcNow?.current == true
    }

    /**
     * @param hasResult the calculator has a result to explain ([hasResult])
     * @param correction0g the 0-g calculator's answer, as on screen ([correction0g])
     */
    fun rows(
        mode: WizardMode, grams: Int, slot: IeSlot?, low: Boolean, glucoseMissing: Boolean, hasResult: Boolean, correction0g: Double,
        /** KUSI: calm wizard (wired): the rows whose route this phone has (the stock carbs dialog, calculator, pen dose) */
        carbsOnly: Boolean = true, fullCalculator: Boolean = true, pen: Boolean = true
    ): List<Row> = buildList {
        val number = (slot as? IeSlot.Number)?.insulin
        when (mode) {
            WizardMode.CARBS   -> {
                if (low && grams > 0 && number != null) add(Row.LowInsulin(number))
                if (glucoseMissing) add(Row.WithoutGlucose)
                if (hasResult) add(Row.How)
                add(Row.Exact)
                if (grams > 0 && number != null && !low && carbsOnly) add(Row.CarbsOnly(grams))
                if (grams == 0 && correction0g > 0.0005) add(Row.Correction(correction0g))
                add(Row.Adjust)
                if (pen) add(Row.Pen)
                if (fullCalculator) add(Row.FullCalculator)
            }

            WizardMode.INSULIN -> {
                if (hasResult) add(Row.How)
                add(Row.Exact)
                if (correction0g > 0.0005) add(Row.Correction(correction0g))
                if (pen) add(Row.Pen)
                if (fullCalculator) add(Row.FullCalculator)
            }
        }
    }
}
