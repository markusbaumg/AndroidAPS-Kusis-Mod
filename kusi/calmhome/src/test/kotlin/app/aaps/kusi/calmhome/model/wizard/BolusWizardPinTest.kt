package app.aaps.kusi.calmhome.model.wizard

import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.io.File

/**
 * §23.29 N6: [BolusWizardReference] (the display mirror the B renders and the summing line are tested against) copies
 * these lines of AAPS 4's BolusWizard and its view model. If upstream changes one of them, this test fails, and the
 * mirror, the summing line (WizardReasons) and the spec must be read against the new code before anything ships. It
 * reads the sources only; nothing here doses.
 */
class BolusWizardPinTest {

    private fun source(path: String): String {
        // Gradle runs unit tests in the module directory (kusi/calmhome); the IDE may run them from the repo root
        val file = listOf(File("../../$path"), File(path)).firstOrNull { it.isFile }
        assertWithMessage("source $path not found from ${File(".").absolutePath}").that(file).isNotNull()
        return file!!.readText()
    }

    @Test
    fun `the BolusWizard lines the display mirror copies are unchanged`() {
        val wizard = source("core/objects/src/commonMain/kotlin/app/aaps/core/objects/wizard/BolusWizard.kt")
        listOf(
            // the IOB fields are positive, the total is negative
            "insulinFromBolusIOB = if (includeBolusIOB) bolusIob.iob else 0.0",
            "calculatedTotalIOB = if (positiveIOBOnly && calculatedTotalIOB < 0.0) 0.0 else -calculatedTotalIOB",
            // #2561: the percentage on the scaled parts only, IOB and the correction unscaled
            "val scaledComponents = insulinFromBG + insulinFromTrend + insulinFromCarbs + insulinFromCOB",
            "val unscaledComponents = calculatedTotalIOB + insulinFromCorrection",
            "calculatedTotalInsulin = scaledComponents * percentage / 100.0 + unscaledComponents",
            // below 0: the carbs equivalent, then the clamp
            "carbsEquivalent = (-calculatedTotalInsulin) * ic",
            // rounding to the pump's step (the constraints come after it)
            "calculatedTotalInsulin = Round.roundTo(calculatedTotalInsulin, bolusStep)"
        ).forEach { line -> assertWithMessage("BolusWizard.kt no longer has: $line").that(wizard).contains(line) }
    }

    @Test
    fun `the view model leaves the targets at 0, so Details derives the target`() {
        val vm = source("ui/src/commonMain/kotlin/app/aaps/ui/compose/wizardDialog/WizardDialogViewModel.kt")
        assertWithMessage("WizardDialogViewModel.kt: targetBGLow").that(vm).contains("targetBGLow = 0.0")
        assertWithMessage("WizardDialogViewModel.kt: targetBGHigh").that(vm).contains("targetBGHigh = 0.0")
    }
}
