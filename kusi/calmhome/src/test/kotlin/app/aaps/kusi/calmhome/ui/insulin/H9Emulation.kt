package app.aaps.kusi.calmhome.ui.insulin

import app.aaps.core.interfaces.bolus.MasterActionExecutor
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState

/**
 * KUSI: calm wizard. What the stock view model does for the calm sheet, for the test ports ([FakeWizard], [RenderWizard]):
 * H8's `wizardInputs(state)` (copied from WizardDialogViewModel, whose own test pins it to the old inline mapping) and
 * H9's tag on a result: the inputs with this calculation's eCarbs (dosing review R10, R1) and the reading it started from.
 * Test data only; nothing here doses.
 */
object H9Emulation {

    fun inputsOf(s: WizardDialogUiState): MasterActionExecutor.WizardInputs = MasterActionExecutor.WizardInputs(
        bg = s.bg, carbs = s.carbsType.carbsNow(s.carbs), percentage = s.percentage, directCorrection = s.directCorrection,
        carbTime = s.carbTime, useBg = s.useBg, useCob = s.useCOB, useIob = s.useIOB, useTt = s.useTT, useTrend = s.useTrend,
        alarm = s.alarmChecked, notes = s.notes, eCarbsGrams = s.eCarbs, eCarbsDelayMinutes = s.eCarbsDelayMinutes + s.carbTime,
        eCarbsDurationHours = s.eCarbsDurationHours,
        profileName = if (s.selectedProfileIndex == 0) null else s.profileNames.getOrNull(s.selectedProfileIndex)
    )

    /** [result] (a state with its result fields written) for the inputs of [inputs]: eCarbs, the tag and the reading, as recalculateSuspend writes them */
    fun tag(inputs: WizardDialogUiState, result: WizardDialogUiState): WizardDialogUiState {
        val t = inputs.carbsType
        val withECarbs = inputs.copy(eCarbs = t.eCarbs(inputs.carbs), eCarbsDelayMinutes = t.eCarbsDelayMinutes, eCarbsDurationHours = t.eCarbsDurationHours)
        return result.copy(
            eCarbs = withECarbs.eCarbs, eCarbsDelayMinutes = withECarbs.eCarbsDelayMinutes, eCarbsDurationHours = withECarbs.eCarbsDurationHours,
            hasResult = true, resultInputs = inputsOf(withECarbs), resultReadingAt = inputs.readingAt
        )
    }
}
