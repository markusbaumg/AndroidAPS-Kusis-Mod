package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.data.model.CarbsType
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import app.aaps.ui.compose.wizardDialog.waitsForSmb
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * KUSI: insulin flow (FINAL_SPEC S1 table, §3.4, §3.5, S6 purpose; ENGINEERING_PLAN §7.1). The Insulin sheet's answer,
 * primary button, counted line, chips and the confirm's purpose, from the stock calculator view model's own state and
 * the master's prepared result. It computes no dose: every number is a [WizardDialogUiState] field (BolusWizard's own
 * result) or `Prepared`'s.
 */
object InsulinFlowModel {

    private const val EPS = 0.0005

    // ---- S1 answer ----

    enum class AnswerKind {
        /** 0 g, the calculator total ≤ 0: "Without carbs · 0 · no insulin now" */
        ZERO_NO_CARBS,

        /** 0 g, total > 0: a correction */
        CORRECTION,

        /** carbs typed, total > 0 */
        MEAL,

        /** carbs typed, total ≤ 0: carbs only, no insulin */
        CARBS_NO_INSULIN
    }

    data class Answer(
        val kind: AnswerKind,
        /** the calculator's capped preview (`insulinAfterConstraints`) */
        val insulin: Double,
        val carbs: Int,
        /** the preview was capped by the max bolus (`constraintApplied`) */
        val limited: Boolean,
        /** before the cap (`totalInsulin`), shown when [limited] */
        val uncapped: Double,
        /** the carbs the active insulin even covers ("Missing x g"), 0 when none */
        val carbsEquivalent: Int
    )

    fun answer(s: WizardDialogUiState): Answer {
        val insulin = s.insulinAfterConstraints
        val kind = when {
            s.carbs <= 0 && insulin > EPS -> AnswerKind.CORRECTION
            s.carbs <= 0                  -> AnswerKind.ZERO_NO_CARBS
            insulin > EPS                 -> AnswerKind.MEAL
            else                          -> AnswerKind.CARBS_NO_INSULIN
        }
        return Answer(
            kind = kind, insulin = insulin.coerceAtLeast(0.0), carbs = s.carbs, limited = s.constraintApplied,
            uncapped = s.totalInsulin, carbsEquivalent = s.carbsEquivalent.takeIf { it.isFinite() && it > 0.0 }?.roundToInt() ?: 0
        )
    }

    // ---- S1 primary ----

    sealed interface Primary {
        /** the view model has not finished its init (MC2) */
        data object NotReady : Primary

        /** a prepare is running: "Checking with AAPS …" */
        data object Checking : Primary

        /** an SMB is being delivered: the stock OK waits */
        data object WaitingSmb : Primary

        /** the master can only record: no prepare, the card and "Record pen dose ›" */
        data object PodCannotGive : Primary

        /** S1-F: a fingerstick (or "Calculate without glucose") first */
        data object FingerstickFirst : Primary

        /** the typed fingerstick is out of the stock range, or far and not yet confirmed */
        data class FingerstickRefused(val result: FingerstickRules.Result) : Primary

        /**
         * S1-F with a fingerstick that passed its checks: "Use 8,4" hands it to the calculator and leaves the field (as a
         * tap on Carbs does). Only then does the calculator see it, so the field always shows what goes in (F1)
         */
        data class UseFingerstick(val mgdl: Double) : Primary

        /** typed carbs above max carbs: kept visible in amber, never clamped (MC5) */
        data class CarbsAboveMax(val typed: Int, val max: Int) : Primary

        /** 0 g and the calculator total ≤ 0 */
        data object NoneNeeded : Primary

        data class ReviewCorrection(val insulin: Double) : Primary
        data class Review(val insulin: Double) : Primary
        data class ReviewCarbsOnly(val carbs: Int) : Primary
    }

    val Primary.enabled: Boolean
        get() = this is Primary.Review || this is Primary.ReviewCorrection || this is Primary.ReviewCarbsOnly

    /**
     * @param typedCarbs the carbs field (null = empty), checked here before the view model sees it
     * @param fingerstickStep S1-F applies (the controller's `needsFingerstickNow`: old, missing or flagged sensor glucose,
     *   or a view model without glucose, and no fingerstick handed to the calculator yet); "without glucose" lifts it
     * @param fingerstick the typed fingerstick's check (null = none typed)
     * @param hasAction the stock `hasAction()` (something to send)
     */
    fun primary(
        s: WizardDialogUiState,
        typedCarbs: Int?,
        fingerstickStep: Boolean,
        fingerstick: FingerstickRules.Result?,
        busy: Boolean,
        hasAction: Boolean
    ): Primary {
        val carbs = typedCarbs ?: 0
        return when {
            !s.initialized                                           -> Primary.NotReady
            busy                                                     -> Primary.Checking
            s.forcedRecordOnly                                       -> Primary.PodCannotGive
            s.maxCarbs > 0 && carbs > s.maxCarbs                     -> Primary.CarbsAboveMax(carbs, s.maxCarbs)
            fingerstickStep                                          -> when (fingerstick) {
                is FingerstickRules.Result.Ok                 -> Primary.UseFingerstick(fingerstick.mgdl)
                null, FingerstickRules.Result.Empty           -> Primary.FingerstickFirst
                else                                          -> Primary.FingerstickRefused(fingerstick)
            }

            s.waitsForSmb                                            -> Primary.WaitingSmb
            // the view model has not taken the typed carbs yet (its recalculation is on the way)
            carbs != s.carbs                                         -> Primary.Checking
            carbs <= 0 && s.insulinAfterConstraints > EPS && hasAction -> Primary.ReviewCorrection(s.insulinAfterConstraints)
            carbs <= 0                                               -> Primary.NoneNeeded
            s.insulinAfterConstraints > EPS && hasAction             -> Primary.Review(s.insulinAfterConstraints)
            hasAction                                                -> Primary.ReviewCarbsOnly(carbs)
            else                                                     -> Primary.NotReady
        }
    }

    /**
     * F2: the calculator would use the sensor but its view model has no glucose (none within its own 9 minutes when it
     * started, or 0): `doCalc` then leaves the glucose part out. The flow asks for a fingerstick instead, never "sensor"
     * without one.
     */
    fun sensorMissing(s: WizardDialogUiState): Boolean = s.initialized && s.useBg && !s.bgEdited && (!s.hasBgData || s.bg <= 0.0)

    // ---- counted line (line A) ----

    enum class PartKind { CARBS, GLUCOSE, TREND, COB, ACTIVE, CORRECTION }

    data class Part(val kind: PartKind, val insulin: Double)

    /**
     * The calculator's own non-zero parts, each with the sign it has in the calculator's total, largest first; the UI
     * shows 3 and "+n more". They add up to the total before the percentage and the limits (`totalBeforePercentage`).
     */
    fun parts(s: WizardDialogUiState): List<Part> = listOf(
        Part(PartKind.CARBS, s.insulinFromCarbs),
        Part(PartKind.GLUCOSE, s.insulinFromBG),
        Part(PartKind.TREND, s.insulinFromTrend),
        Part(PartKind.COB, s.insulinFromCOB),
        Part(PartKind.ACTIVE, activePart(s)),
        Part(PartKind.CORRECTION, s.insulinFromCorrection)
    ).filter { abs(it.insulin) >= 0.005 }.sortedByDescending { abs(it.insulin) }

    /**
     * Build 1613 (F-1): what the active insulin does to the calculator's total, with the calculator's sign. AAPS 4's
     * BolusWizard keeps `insulinFromBolusIOB` / `insulinFromBasalIOB` as the positive active insulin and subtracts them
     * (BolusWizard.doCalc: `calculatedTotalIOB = ... else -calculatedTotalIOB`); WizardDialogViewModel copies them
     * unchanged and never sets `positiveIOBOnly`, so the part is exactly −(bolus + basal). Builds 1611 and 1612 showed
     * the sum itself ("+1,25 active"): the sheet took these fields as negative, which AAPS's calculator has not had
     * since AAPS 3.3 (the 3.4 line keeps them positive too). Display only.
     */
    fun activePart(s: WizardDialogUiState): Double = -(s.insulinFromBolusIOB + s.insulinFromBasalIOB)

    /** The Why row of the active insulin: AAPS's active insulin (bolus, basal) in the label, [part] as the row's amount */
    data class WhyActive(val bolus: Double, val basal: Double, val part: Double)

    /** null when the calculator does not count the active insulin (no row) */
    fun whyActive(s: WizardDialogUiState): WhyActive? =
        if (s.useIOB) WhyActive(bolus = s.insulinFromBolusIOB, basal = s.insulinFromBasalIOB, part = activePart(s)) else null

    /** Line A shows at most this many parts */
    const val PARTS_SHOWN = 3

    // ---- not counted (line B) ----

    enum class NotCounted { TREND, COB, TT }

    fun notCounted(s: WizardDialogUiState): List<NotCounted> = buildList {
        if (!s.useTrend) add(NotCounted.TREND)
        if (!s.useCOB && s.currentCOB >= 1.0) add(NotCounted.COB)
        if (s.hasTempTarget && !s.useTT) add(NotCounted.TT)
    }

    // ---- chips (§3.4): every input that changes the dose, against neutral values ----

    sealed interface Chip {
        data class Percentage(val percent: Int) : Chip
        data object TempTarget : Chip
        data object Fingerstick : Chip
        data object WithoutGlucose : Chip
        data object CobCounted : Chip
        data object TrendCounted : Chip
        data object IobNotCounted : Chip
        data class Correction(val insulin: Double) : Chip
        data class CarbTime(val minutes: Int) : Chip
        data class CarbType(val type: CarbsType) : Chip
        data object OtherProfile : Chip
    }

    fun chips(s: WizardDialogUiState): List<Chip> = buildList {
        if (s.percentage != 100) add(Chip.Percentage(s.percentage))
        if (s.useBg && s.useTT && s.hasTempTarget) add(Chip.TempTarget)
        if (s.useBg && s.bgEdited) add(Chip.Fingerstick)
        if (!s.useBg) add(Chip.WithoutGlucose)
        if (s.useCOB) add(Chip.CobCounted)
        if (s.useTrend) add(Chip.TrendCounted)
        if (!s.useIOB) add(Chip.IobNotCounted)
        if (abs(s.directCorrection) >= 0.005) add(Chip.Correction(s.directCorrection))
        if (s.carbTime != 0) add(Chip.CarbTime(s.carbTime))
        if (s.carbsType != CarbsType.BREAD) add(Chip.CarbType(s.carbsType))
        if (s.selectedProfileIndex != 0) add(Chip.OtherProfile)
    }

    // the glucose source of a calculator request is the controller's (`InsulinFlowController.glucoseSource()`, F1): a view
    // model glucose that is not the fingerstick field's is never "fingerstick" (re-check N4 removed the old helper here)

    // ---- S6 purpose and recalculated note ----

    sealed interface Purpose {
        data class Meal(val carbs: Int, val eCarbs: Int, val eCarbsHours: Int) : Purpose
        data object Correction : Purpose
        data class CarbsOnly(val carbs: Int) : Purpose
        data object Own : Purpose
        data object Quick : Purpose
        data object Pen : Purpose

        /** the advisor branch: insulin now, the carbs are not recorded yet */
        data class Advisor(val carbs: Int) : Purpose
    }

    fun purpose(intent: FlowIntent, p: ActionProgress.Prepared, asAdvisor: Boolean?): Purpose = when (intent) {
        is FlowIntent.Own   -> Purpose.Own
        is FlowIntent.Quick -> Purpose.Quick
        is FlowIntent.Pen   -> Purpose.Pen
        is FlowIntent.Wizard -> {
            val carbs = p.offeredCarbs ?: p.wizardDetail?.carbs ?: intent.carbs
            val insulin = p.offeredInsulin ?: p.wizardDetail?.totalInsulin ?: 0.0
            when {
                asAdvisor == true && carbs > 0 -> Purpose.Advisor(carbs)
                insulin <= EPS && carbs > 0    -> Purpose.CarbsOnly(carbs)
                carbs > 0                      -> Purpose.Meal(carbs, p.wizardDetail?.eCarbsGrams ?: 0, p.wizardDetail?.eCarbsDurationHours ?: 0)
                else                           -> Purpose.Correction
            }
        }
    }

    /**
     * Build panel §15 (display only): the quick confirm says, in a neutral line, that the calculator answers 0 U right now.
     * A fixed amount never asks the calculator (its amount and hold are unchanged); the line only says what S1 showed.
     * Only for a quick amount, and only once the calculator is ready.
     */
    fun calculatorSaysZero(intent: FlowIntent, s: WizardDialogUiState): Boolean =
        intent is FlowIntent.Quick && s.initialized && answer(s).insulin <= EPS

    /** "AAPS recalculated on the newest data": the master's offer differs from the S1 preview by at least one step */
    data class Recalc(val offered: Double, val preview: Double) {

        val higher: Boolean get() = offered > preview + EPS
    }

    fun recalculated(intent: FlowIntent, offered: Double?, step: Double): Recalc? {
        val preview = (intent as? FlowIntent.Wizard)?.previewInsulin ?: return null
        if (offered == null) return null
        val s = if (step > 0.0) step else 0.05
        return if (abs(offered - preview) >= s - EPS) Recalc(offered, preview) else null
    }
}
