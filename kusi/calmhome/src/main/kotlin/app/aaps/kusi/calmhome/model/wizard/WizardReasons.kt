package app.aaps.kusi.calmhome.model.wizard

import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import kotlin.math.abs
import kotlin.math.roundToLong

/*
 * KUSI: calm wizard B calm. RENDER-ONLY PROTOTYPE (docs/kusi/insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md §23.9).
 *
 * A pure display model: it reads the stock calculator's results and says them as one line that sums, every amount with
 * its unit. It computes no dose. The number on screen is always `insulinAfterConstraints`; this file only explains it.
 *
 * It mirrors core/objects/.../wizard/BolusWizard.kt:228–298 (AAPS 4):
 * - scaled = insulinFromBG + insulinFromTrend + insulinFromCarbs + insulinFromCOB;
 * - active = −(insulinFromBolusIOB + insulinFromBasalIOB): the fields hold the active insulin as a POSITIVE number
 *   (BolusWizard.kt:244–248, copied unchanged by WizardDialogViewModel.kt:510–511); with positiveIOBOnly and a negative
 *   sum the term is 0 (shown as not counted);
 * - unscaled = active + insulinFromCorrection;
 * - raw = scaled × p / 100 + unscaled; raw < 0 → 0 with carbsEquivalent = −raw × IC; Round.roundTo(total, bolusStep)
 *   gives totalInsulin; the constraints give insulinAfterConstraints.
 */
object WizardReasons {

    /** terms are shown rounded to this, as computed */
    const val SHOWN_STEP = 0.01

    /** a term under this is dropped from the line (Details keeps it in "Rundung") */
    const val DROP_BELOW = 0.005

    /** "gekappt" whenever the cap moved the number by at least this (not only above one step as constraintApplied) */
    const val CAP_DIFF = 0.005

    enum class Term { CARBS, GLUCOSE, TREND, COB, MORE, CORRECTION, ACTIVE, ROUNDING }

    /** One term: its exact value and the value the line shows (rounded to 0,01) */
    data class Shown(val term: Term, val exact: Double) {

        val shown: Double get() = round2(exact)
    }

    /** The active insulin: counted (a term of the line) or not counted (it goes into the facts, in amber) */
    sealed interface Active {

        /** [exact] is the term, −(bolus + basal): negative for a positive IOB */
        data class Counted(val exact: Double, val bolus: Double, val basal: Double) : Active {

            val shown: Double get() = round2(exact)
            val iob: Double get() = bolus + basal
        }

        /** useIOB off, or the positive-only clamp: [realIob] is Calm home's IOB (the same source as A's facts line) */
        data class NotCounted(val realIob: Double) : Active
    }

    /** How the line ends */
    sealed interface Ending {
        data object None : Ending

        /** ", gerundet": Σ shown ≠ totalInsulin */
        data object Rounded : Ending

        /** " = −0,49 IE": raw < 0 (the number line says "kein Insulin nötig") */
        data class Negative(val sum: Double) : Ending

        /** " = 6,24 IE, gekappt auf 6,00 IE (Max-Bolus)": the "=" value is Σ of the shown terms */
        data class Capped(val sum: Double, val after: Double) : Ending
    }

    data class Line(
        /** the scaled group in the fixed order Essen, Glukose, then Trend / KH aktiv (both non-zero: one term, "Trend und KH aktiv", §23.29 N5) */
        val scaled: List<Shown>,
        /** the percentage when it is not 100 */
        val percent: Int?,
        /** the exact scaled group × p / 100 when [percent] is set */
        val scaledResult: Double?,
        val correction: Shown?,
        val active: Active,
        /** BolusWizard's calculatedTotalInsulin before the clamp at 0 and the rounding (exact) */
        val raw: Double,
        /** totalInsulin: rounded to the bolus step */
        val total: Double,
        /** insulinAfterConstraints: the number on screen */
        val after: Double,
        val carbsEquivalent: Double,
        val ic: Double,
        val bolusStep: Double
    ) {

        /** The active term when it is counted and not 0,00 (aktiv is pinned last) */
        val activeShown: Active.Counted? get() = (active as? Active.Counted)?.takeIf { abs(it.exact) >= DROP_BELOW }

        /** Σ of the shown terms, as the line reads it (p applied to the shown scaled group) */
        val shownSum: Double
            get() {
                val group = scaled.sumOf { it.shown }
                val scaledPart = if (percent != null) group * percent / 100.0 else group
                return scaledPart + (correction?.shown ?: 0.0) + (activeShown?.shown ?: 0.0)
            }

        /** Details' exact "Rundung" term: totalInsulin − Σ shown (0 when raw < 0: the clamp says it) */
        val rounding: Double get() = if (raw < 0.0) 0.0 else total - shownSum

        /** the capped number, when the constraints moved it */
        val capped: Double? get() = after.takeIf { abs(after - total) >= CAP_DIFF }

        val ending: Ending
            get() = when {
                capped != null                        -> Ending.Capped(shownSum, after)
                raw < 0.0                             -> Ending.Negative(shownSum)
                abs(shownSum - total) >= DROP_BELOW   -> Ending.Rounded
                else                                  -> Ending.None
            }

        /** no term at all: no reasons segment */
        val isEmpty: Boolean get() = scaled.isEmpty() && correction == null && activeShown == null

        /** The IOB is in the line: the facts then carry only the last bolus (IOB once per tab) */
        val iobInLine: Boolean get() = activeShown != null
    }

    fun round2(x: Double): Double = (if (x < 0) -1.0 else 1.0) * ((abs(x) * 100.0) + 1e-9).roundToLong() / 100.0

    /**
     * The line for the calculator state [s]. [realIob] is Calm home's active insulin (CalmHomeState.facts.iob), shown when
     * the calculator does not count it. [positiveIobOnly] is BolusWizard's positiveIOBOnly (false in the calm flow).
     * Whether the IOB was counted is decided from the flags, never by comparing numbers: a minute of IOB decay must
     * never print "nicht gezählt".
     */
    fun of(s: WizardDialogUiState, realIob: Double, positiveIobOnly: Boolean = false): Line {
        val scaled = buildList {
            if (abs(s.insulinFromCarbs) >= DROP_BELOW) add(Shown(Term.CARBS, s.insulinFromCarbs))
            if (abs(s.insulinFromBG) >= DROP_BELOW) add(Shown(Term.GLUCOSE, s.insulinFromBG))
            val trend = abs(s.insulinFromTrend) >= DROP_BELOW
            val cob = abs(s.insulinFromCOB) >= DROP_BELOW
            when {
                trend && cob -> add(Shown(Term.MORE, s.insulinFromTrend + s.insulinFromCOB))
                trend        -> add(Shown(Term.TREND, s.insulinFromTrend))
                cob          -> add(Shown(Term.COB, s.insulinFromCOB))
            }
        }
        val iob = s.insulinFromBolusIOB + s.insulinFromBasalIOB
        val active: Active = when {
            !s.useIOB                    -> Active.NotCounted(realIob)
            positiveIobOnly && iob < 0.0 -> Active.NotCounted(realIob)
            else                         -> Active.Counted(-iob, s.insulinFromBolusIOB, s.insulinFromBasalIOB)
        }
        val activeExact = (active as? Active.Counted)?.exact ?: 0.0
        val scaledExact = s.insulinFromBG + s.insulinFromTrend + s.insulinFromCarbs + s.insulinFromCOB
        val p = s.percentage
        val raw = scaledExact * p / 100.0 + activeExact + s.insulinFromCorrection
        return Line(
            scaled = scaled,
            percent = p.takeIf { it != 100 },
            scaledResult = (scaledExact * p / 100.0).takeIf { p != 100 },
            correction = Shown(Term.CORRECTION, s.insulinFromCorrection).takeIf { abs(s.insulinFromCorrection) >= DROP_BELOW },
            active = active,
            raw = raw,
            total = s.totalInsulin,
            after = s.insulinAfterConstraints,
            carbsEquivalent = if (raw < 0.0) -raw * s.ic else 0.0,
            ic = s.ic,
            bolusStep = s.bolusStep
        )
    }

    // ---------------------------------------------------------------- words (the UI passes Android's strings)

    /** The words of the line; the UI builds them from `strings_calm_wizard.xml`, the tests from the German texts */
    interface Words {

        /** "4,50 IE": 2 decimals, NBSP, the unit word */
        fun amount(x: Double): String

        /** "4,50 IE Essen" (the amount comes formatted) */
        fun term(t: Term, amount: String): String

        /** "0,40 IE (aktiv −0,40 IE)" */
        fun activeNegative(amount: String, iob: String): String
        val rounded: String

        /** "× 80 %" */
        fun percent(p: Int): String

        /** "gekappt auf 6,00 IE (Max-Bolus)" */
        fun capped(amount: String): String
    }

    enum class PieceKind { OP, TERM, ENDING, CAPPED }

    /** One piece of the line: an operator, a term (its [amount] drawn in the amount ink) or the ending */
    data class Piece(val text: String, val kind: PieceKind, val amount: String? = null)

    const val NBSP = " "
    const val MINUS = "−"

    /** A line break may come only before an operator, before "=" and after ", " (whole terms, §23.4) */
    fun pieces(line: Line, w: Words): List<Piece> = buildList {
        fun op(negative: Boolean, first: Boolean) {
            when {
                first && negative -> add(Piece(MINUS + NBSP, PieceKind.OP))
                first             -> Unit
                negative          -> add(Piece(" $MINUS$NBSP", PieceKind.OP))
                else              -> add(Piece(" +$NBSP", PieceKind.OP))
            }
        }

        fun term(t: Term, x: Double, first: Boolean) {
            op(x < 0.0, first)
            val a = w.amount(abs(x))
            add(Piece(w.term(t, a).replace(" ", NBSP), PieceKind.TERM, a))
        }

        var first = true
        if (line.scaled.isNotEmpty()) {
            if (line.percent != null) add(Piece("(", PieceKind.OP))
            line.scaled.forEach { s ->
                term(s.term, s.shown, first)
                first = false
            }
            if (line.percent != null) add(Piece(")" + NBSP + w.percent(line.percent).replace(" ", NBSP), PieceKind.OP))
        }
        line.correction?.let {
            term(Term.CORRECTION, it.shown, first)
            first = false
        }
        line.activeShown?.let { a ->
            if (a.shown < 0.0) term(Term.ACTIVE, a.shown, first)
            else {
                // a negative IOB adds insulin: "+ 0,40 IE (aktiv −0,40 IE)"
                op(false, first)
                val amount = w.amount(a.shown)
                add(Piece(w.activeNegative(amount, MINUS + w.amount(abs(a.iob))).replace(" ", NBSP), PieceKind.TERM, amount))
            }
            first = false
        }
        if (first) return@buildList
        when (val e = line.ending) {
            Ending.None        -> Unit
            Ending.Rounded     -> add(Piece(", " + w.rounded, PieceKind.ENDING))
            is Ending.Negative -> add(Piece(" =$NBSP" + signedAmount(e.sum, w), PieceKind.ENDING))
            is Ending.Capped   -> {
                add(Piece(" =$NBSP" + signedAmount(e.sum, w), PieceKind.ENDING))
                add(Piece(", " + w.capped(w.amount(e.after)).replace(" ", NBSP).replace("-", "-⁠"), PieceKind.CAPPED))
            }
        }
    }

    private fun signedAmount(x: Double, w: Words): String = (if (x < -DROP_BELOW / 2) MINUS else "") + w.amount(abs(x))

    /** The line as plain text (TalkBack, the tests) */
    fun text(line: Line, w: Words): String = pieces(line, w).joinToString("") { it.text }

    // ---------------------------------------------------------------- Details: sum first (§23.14)

    data class DetailRow(val term: Term, val value: Double)

    /**
     * Details' rows: every term apart (Trend and KH aktiv never merged), the correction, aktiv (counted), and an exact
     * "Rundung" = totalInsulin − Σ shown, so the rows sum to the result.
     */
    fun details(line: Line, s: WizardDialogUiState): List<DetailRow> = buildList {
        if (abs(s.insulinFromCarbs) >= DROP_BELOW) add(DetailRow(Term.CARBS, round2(s.insulinFromCarbs)))
        if (abs(s.insulinFromBG) >= DROP_BELOW) add(DetailRow(Term.GLUCOSE, round2(s.insulinFromBG)))
        if (abs(s.insulinFromTrend) >= DROP_BELOW) add(DetailRow(Term.TREND, round2(s.insulinFromTrend)))
        if (abs(s.insulinFromCOB) >= DROP_BELOW) add(DetailRow(Term.COB, round2(s.insulinFromCOB)))
        line.correction?.let { add(DetailRow(Term.CORRECTION, it.shown)) }
        line.activeShown?.let { add(DetailRow(Term.ACTIVE, it.shown)) }
        if (abs(line.detailsRounding(s)) >= DROP_BELOW && line.raw >= 0.0) add(DetailRow(Term.ROUNDING, line.detailsRounding(s)))
    }

    /**
     * Details' rounding over its own rows (Trend and KH aktiv apart). With a percentage it is taken against the subtotal
     * as Details shows it (two decimals), so the rows on screen sum to the result by reading (§23.29 N2).
     */
    fun Line.detailsRounding(s: WizardDialogUiState): Double {
        val rows = listOf(s.insulinFromCarbs, s.insulinFromBG, s.insulinFromTrend, s.insulinFromCOB).filter { abs(it) >= DROP_BELOW }.sumOf { round2(it) }
        val scaledPart = if (percent != null) detailsSubtotal(rows, percent) else rows
        val sum = scaledPart + (correction?.shown ?: 0.0) + (activeShown?.shown ?: 0.0)
        return if (raw < 0.0) 0.0 else total - sum
    }

    /** Details' "Zwischensumme × p %": the scaled rows × p / 100, shown and summed with two decimals */
    fun detailsSubtotal(scaledRows: Double, percent: Int): Double = round2(scaledRows * percent / 100.0)
}
