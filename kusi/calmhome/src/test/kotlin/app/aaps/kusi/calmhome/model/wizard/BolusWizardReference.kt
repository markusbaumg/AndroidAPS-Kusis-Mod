package app.aaps.kusi.calmhome.model.wizard

import app.aaps.core.interfaces.utils.Round
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import kotlin.math.min

/**
 * TEST ONLY: a line-by-line mirror of AAPS 4's `core/objects/src/commonMain/kotlin/app/aaps/core/objects/wizard/
 * BolusWizard.kt` lines 208–298 (glucose, trend, carbs, COB, IOB, correction, the #2561 split into scaled and unscaled
 * parts, the negative clamp with carbsEquivalent, the rounding to the bolus step and the max-bolus constraint), and of
 * `WizardDialogViewModel.kt` 504–525, which copies BolusWizard's fields into [WizardDialogUiState] unchanged.
 *
 * It is the reference [WizardReasons] is checked against (CALM_WIZARD_SPEC.md §23.9, §23.23), and the adapter the B
 * renders go through (`bolusWizardLike()`, F-1). It is not the app's calculator and it never doses. Superbolus and the
 * "use percentage" correction path are not mirrored: B never sets them.
 */
object BolusWizardReference {

    data class Input(
        val bg: Double,
        val useBg: Boolean = true,
        val targetLow: Double = 5.5,
        val targetHigh: Double = 5.5,
        val isf: Double = 2.5,
        /** BolusWizard's `insulinFromTrend` (the trend's own maths is not part of the sum's rules) */
        val insulinFromTrend: Double = 0.0,
        val carbs: Int,
        val ic: Double = 10.0,
        val cob: Double = 0.0,
        val useCob: Boolean = false,
        /** the active insulin as AAPS's IOB calculator returns it (positive while insulin is active) */
        val bolusIob: Double,
        val basalIob: Double,
        val includeIob: Boolean = true,
        val positiveIobOnly: Boolean = false,
        val correction: Double = 0.0,
        val percentage: Int = 100,
        val bolusStep: Double = 0.05,
        val maxBolus: Double = 6.0
    )

    data class Result(
        val insulinFromBG: Double,
        val insulinFromTrend: Double,
        val insulinFromCarbs: Double,
        val insulinFromCOB: Double,
        val insulinFromBolusIOB: Double,
        val insulinFromBasalIOB: Double,
        val insulinFromCorrection: Double,
        /** `calculatedTotalInsulin` before the clamp: scaled × p / 100 + unscaled */
        val raw: Double,
        val totalBeforePercentage: Double,
        /** `calculatedTotalInsulin` after the clamp and the rounding */
        val total: Double,
        val insulinAfterConstraints: Double,
        val carbsEquivalent: Double
    )

    fun compute(i: Input): Result {
        // BolusWizard.kt 208–222: insulin from BG
        var insulinFromBG = 0.0
        if (i.useBg && i.bg > 0) {
            val bgDiff = when {
                i.bg in i.targetLow..i.targetHigh -> 0.0
                i.bg <= i.targetLow               -> i.bg - i.targetLow
                else                              -> i.bg - i.targetHigh
            }
            insulinFromBG = bgDiff / i.isf
        }
        // 235–238: insulin from carbs and COB
        val insulinFromCarbs = i.carbs / i.ic
        val insulinFromCOB = if (i.useCob) i.cob / i.ic else 0.0
        // 240–248: IOB (positive fields; the term is their negative, or 0 with positive-IOB-only and a negative sum)
        val insulinFromBolusIOB = if (i.includeIob) i.bolusIob else 0.0
        val insulinFromBasalIOB = if (i.includeIob) i.basalIob else 0.0
        var calculatedTotalIOB = insulinFromBolusIOB + insulinFromBasalIOB
        calculatedTotalIOB = if (i.positiveIobOnly && calculatedTotalIOB < 0.0) 0.0 else -calculatedTotalIOB
        // 250–251: correction (usePercentage false)
        val insulinFromCorrection = i.correction
        // 261–274: the scaled suggestion parts × p, the facts (IOB, correction) unscaled (#2561)
        val scaled = insulinFromBG + i.insulinFromTrend + insulinFromCarbs + insulinFromCOB
        val unscaled = calculatedTotalIOB + insulinFromCorrection
        val percentage = i.percentage.toDouble()
        val totalBeforePercentage = scaled + unscaled
        var calculatedTotalInsulin = scaled * percentage / 100.0 + unscaled
        val raw = calculatedTotalInsulin
        // 277–290: the negative clamp
        var carbsEquivalent = 0.0
        if (calculatedTotalInsulin < 0) {
            carbsEquivalent = (-calculatedTotalInsulin) * i.ic
            calculatedTotalInsulin = 0.0
        }
        // 292–295: the pump's step
        calculatedTotalInsulin = Round.roundTo(calculatedTotalInsulin, i.bolusStep)
        // 298: the constraints (here only the max bolus)
        val after = min(calculatedTotalInsulin, i.maxBolus)
        return Result(
            insulinFromBG, i.insulinFromTrend, insulinFromCarbs, insulinFromCOB, insulinFromBolusIOB, insulinFromBasalIOB, insulinFromCorrection,
            raw, totalBeforePercentage, calculatedTotalInsulin, after, carbsEquivalent
        )
    }

    /** WizardDialogViewModel.kt 504–525: BolusWizard's fields into the UI state */
    fun state(base: WizardDialogUiState, i: Input): WizardDialogUiState {
        val r = compute(i)
        return base.copy(
            bg = i.bg, carbs = i.carbs, useBg = i.useBg, useIOB = i.includeIob, useCOB = i.useCob, percentage = i.percentage, directCorrection = i.correction,
            // the view model leaves the targets at 0 (WizardDialogViewModel.kt:526-527); Details derives the target (§23.29 W1)
            targetBGLow = 0.0, targetBGHigh = 0.0, isf = i.isf, ic = i.ic, currentCOB = i.cob, bolusStep = i.bolusStep, maxBolus = i.maxBolus,
            insulinFromBG = r.insulinFromBG, insulinFromTrend = r.insulinFromTrend, insulinFromCarbs = r.insulinFromCarbs, insulinFromCOB = r.insulinFromCOB,
            insulinFromBolusIOB = r.insulinFromBolusIOB, insulinFromBasalIOB = r.insulinFromBasalIOB, insulinFromCorrection = r.insulinFromCorrection,
            totalBeforePercentage = r.totalBeforePercentage, totalInsulin = r.total, insulinAfterConstraints = r.insulinAfterConstraints,
            carbsEquivalent = r.carbsEquivalent, constraintApplied = r.insulinAfterConstraints < r.total - 0.0005,
            totalIOB = -(r.insulinFromBolusIOB + r.insulinFromBasalIOB), initialized = true, hasResult = true,
            okVisible = i.carbs > 0 || r.insulinAfterConstraints > 0.0
        )
    }

    /** A state's own inputs through the reference (the B fixtures' `bolusWizardLike()`) */
    fun apply(s: WizardDialogUiState, bolusIob: Double, basalIob: Double, positiveIobOnly: Boolean = false): WizardDialogUiState = state(
        s, Input(
            bg = s.bg, useBg = s.useBg, targetLow = s.targetBGLow, targetHigh = s.targetBGHigh, isf = s.isf, insulinFromTrend = if (s.useTrend) s.insulinFromTrend else 0.0,
            carbs = s.carbs, ic = s.ic, cob = s.currentCOB, useCob = s.useCOB, bolusIob = bolusIob, basalIob = basalIob, includeIob = s.useIOB,
            positiveIobOnly = positiveIobOnly, correction = s.directCorrection, percentage = s.percentage, bolusStep = s.bolusStep, maxBolus = s.maxBolus
        )
    )
}
