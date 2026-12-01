package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.data.model.CarbsType
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel.AnswerKind
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel.Chip
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel.Primary
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel.Purpose
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** ENGINEERING_PLAN §7.1: the S1 answer, the primary button, the chips and the confirm's purpose; no dose is computed here */
class InsulinFlowModelTest {

    private fun s(
        carbs: Int = 0,
        insulin: Double = 0.0,
        initialized: Boolean = true,
        forcedRecordOnly: Boolean = false,
        maxCarbs: Int = 120,
        smb: Boolean = false
    ) = WizardDialogUiState(
        initialized = initialized, carbs = carbs, insulinAfterConstraints = insulin, totalInsulin = insulin, maxCarbs = maxCarbs,
        forcedRecordOnly = forcedRecordOnly, smbBeingDelivered = smb, bg = 7.4, useBg = true
    )

    private fun primary(
        st: WizardDialogUiState, typed: Int? = st.carbs.takeIf { it > 0 }, needsFs: Boolean = false, fs: FingerstickRules.Result? = null,
        busy: Boolean = false, hasAction: Boolean = true
    ) = InsulinFlowModel.primary(st, typed, fingerstickStep = needsFs, fingerstick = fs, busy = busy, hasAction = hasAction)

    @Test
    fun `answer kinds - zero, correction, meal, carbs without insulin`() {
        assertThat(InsulinFlowModel.answer(s()).kind).isEqualTo(AnswerKind.ZERO_NO_CARBS)
        assertThat(InsulinFlowModel.answer(s(insulin = 1.25)).kind).isEqualTo(AnswerKind.CORRECTION)
        assertThat(InsulinFlowModel.answer(s(carbs = 45, insulin = 4.0)).kind).isEqualTo(AnswerKind.MEAL)
        assertThat(InsulinFlowModel.answer(s(carbs = 4)).kind).isEqualTo(AnswerKind.CARBS_NO_INSULIN)
        // a negative total is shown as 0, never below
        assertThat(InsulinFlowModel.answer(s(insulin = -0.4)).insulin).isEqualTo(0.0)
    }

    @Test
    fun `the quick confirm's neutral line - a quick amount while the calculator answers 0 U, once it is ready`() {
        val quick = FlowIntent.Quick(0.5)
        assertThat(InsulinFlowModel.calculatorSaysZero(quick, s())).isTrue()
        assertThat(InsulinFlowModel.calculatorSaysZero(quick, s(insulin = -0.4))).isTrue()
        assertThat(InsulinFlowModel.calculatorSaysZero(quick, s(insulin = 0.76))).isFalse()
        assertThat(InsulinFlowModel.calculatorSaysZero(quick, s(initialized = false))).isFalse()
        // never on another confirm
        assertThat(InsulinFlowModel.calculatorSaysZero(FlowIntent.Own(0.5, null), s())).isFalse()
        assertThat(InsulinFlowModel.calculatorSaysZero(FlowIntent.Wizard(GlucoseSource.SENSOR, 0.0, 4), s(carbs = 4))).isFalse()
        assertThat(InsulinFlowModel.calculatorSaysZero(FlowIntent.Pen(0.5, 0L, null, 0), s())).isFalse()
    }

    @Test
    fun `primary - ready states in order`() {
        assertThat(primary(s(initialized = false))).isEqualTo(Primary.NotReady)
        assertThat(primary(s(carbs = 45, insulin = 4.0), busy = true)).isEqualTo(Primary.Checking)
        assertThat(primary(s(forcedRecordOnly = true))).isEqualTo(Primary.PodCannotGive)
        assertThat(primary(s(), typed = 150)).isEqualTo(Primary.CarbsAboveMax(150, 120))
        assertThat(primary(s(), needsFs = true)).isEqualTo(Primary.FingerstickFirst)
        assertThat(primary(s(), needsFs = true, fs = FingerstickRules.Result.Far)).isEqualTo(Primary.FingerstickRefused(FingerstickRules.Result.Far))
        assertThat(primary(s(insulin = 1.0, smb = true))).isEqualTo(Primary.WaitingSmb)
        // the view model has not taken the typed carbs yet
        assertThat(primary(s(carbs = 0), typed = 45)).isEqualTo(Primary.Checking)
    }

    @Test
    fun `primary - review, correction, nothing needed, carbs only`() {
        assertThat(primary(s(carbs = 45, insulin = 4.0))).isEqualTo(Primary.Review(4.0))
        assertThat(primary(s(insulin = 1.25))).isEqualTo(Primary.ReviewCorrection(1.25))
        assertThat(primary(s())).isEqualTo(Primary.NoneNeeded)
        assertThat(primary(s(carbs = 4))).isEqualTo(Primary.ReviewCarbsOnly(4))
        // F1: a fingerstick that is Ok is handed over first ("Use 8,4"); only then is it the calculator's and S1-F lifts
        assertThat(primary(s(carbs = 45, insulin = 4.0), needsFs = true, fs = FingerstickRules.Result.Ok(144.0))).isEqualTo(Primary.UseFingerstick(144.0))
        assertThat(primary(s(carbs = 45, insulin = 4.0), needsFs = true, fs = FingerstickRules.Result.Empty)).isEqualTo(Primary.FingerstickFirst)
        // a low fingerstick is a value like any other (owner, 30 Nov 2026)
        assertThat(primary(s(carbs = 45, insulin = 4.0), needsFs = true, fs = FingerstickRules.Result.Ok(60.0))).isEqualTo(Primary.UseFingerstick(60.0))
        with(InsulinFlowModel) {
            assertThat(Primary.Review(1.0).enabled).isTrue()
            assertThat(Primary.NoneNeeded.enabled).isFalse()
            assertThat(Primary.FingerstickFirst.enabled).isFalse()
            // "Use 8,4" is its own button (it hands the value over), never a Review
            assertThat(Primary.UseFingerstick(144.0).enabled).isFalse()
        }
    }

    @Test
    fun `F2 - a calculator on the sensor without its own glucose is missing it`() {
        val ready = WizardDialogUiState(initialized = true, useBg = true, hasBgData = true, bg = 7.4)
        assertThat(InsulinFlowModel.sensorMissing(ready)).isFalse()
        assertThat(InsulinFlowModel.sensorMissing(ready.copy(hasBgData = false))).isTrue()
        assertThat(InsulinFlowModel.sensorMissing(ready.copy(bg = 0.0))).isTrue()
        // a fingerstick (edited) or "without glucose" is not the sensor's
        assertThat(InsulinFlowModel.sensorMissing(ready.copy(hasBgData = false, bgEdited = true))).isFalse()
        assertThat(InsulinFlowModel.sensorMissing(ready.copy(hasBgData = false, useBg = false))).isFalse()
        assertThat(InsulinFlowModel.sensorMissing(ready.copy(initialized = false, hasBgData = false))).isFalse()
    }

    @Test
    fun `chips name every input that changes the dose`() {
        val st = WizardDialogUiState(
            percentage = 80, useTT = true, hasTempTarget = true, useBg = true, bgEdited = true, useCOB = true, useTrend = true, useIOB = false,
            directCorrection = 0.5, carbTime = 15, carbsType = CarbsType.PIZZA, selectedProfileIndex = 1
        )
        assertThat(InsulinFlowModel.chips(st)).containsExactly(
            Chip.Percentage(80), Chip.TempTarget, Chip.Fingerstick, Chip.CobCounted, Chip.TrendCounted, Chip.IobNotCounted, Chip.Correction(0.5),
            Chip.CarbTime(15), Chip.CarbType(CarbsType.PIZZA), Chip.OtherProfile
        ).inOrder()
        assertThat(InsulinFlowModel.chips(WizardDialogUiState())).isEmpty()
        assertThat(InsulinFlowModel.chips(WizardDialogUiState(useBg = false))).containsExactly(Chip.WithoutGlucose)
    }

    @Test
    fun `parts are the calculator's own, largest first`() {
        // AAPS 4's BolusWizard (BolusWizard.kt:244-248): the IOB fields are the positive active insulin, the total subtracts them
        val st = WizardDialogUiState(insulinFromCarbs = 4.5, insulinFromBG = 0.4, insulinFromBolusIOB = 0.6, insulinFromBasalIOB = 0.1, insulinFromTrend = 0.001)
        assertThat(InsulinFlowModel.parts(st).map { it.kind }).containsExactly(
            InsulinFlowModel.PartKind.CARBS, InsulinFlowModel.PartKind.ACTIVE, InsulinFlowModel.PartKind.GLUCOSE
        ).inOrder()
        assertThat(InsulinFlowModel.parts(st).single { it.kind == InsulinFlowModel.PartKind.ACTIVE }.insulin).isWithin(1e-9).of(-0.7)
    }

    @Test
    fun `purpose from the master's result`() {
        val p = ActionProgress.Prepared(id = 1, offeredInsulin = 4.0, offeredCarbs = 45)
        val w = FlowIntent.Wizard(GlucoseSource.SENSOR, 4.0, 45)
        assertThat(InsulinFlowModel.purpose(w, p, null)).isInstanceOf(Purpose.Meal::class.java)
        assertThat(InsulinFlowModel.purpose(w, p, true)).isEqualTo(Purpose.Advisor(45))
        assertThat(InsulinFlowModel.purpose(w, p.copy(offeredCarbs = 0), null)).isEqualTo(Purpose.Correction)
        assertThat(InsulinFlowModel.purpose(w, p.copy(offeredInsulin = 0.0, offeredCarbs = 4), null)).isEqualTo(Purpose.CarbsOnly(4))
        assertThat(InsulinFlowModel.purpose(FlowIntent.Quick(1.0), p, null)).isEqualTo(Purpose.Quick)
        assertThat(InsulinFlowModel.purpose(FlowIntent.Own(1.0, null), p, null)).isEqualTo(Purpose.Own)
        assertThat(InsulinFlowModel.purpose(FlowIntent.Pen(1.0, 0L, null, 0), p, null)).isEqualTo(Purpose.Pen)
    }

    @Test
    fun `recalculated note only from one pump step, higher marked`() {
        val w = FlowIntent.Wizard(GlucoseSource.SENSOR, 4.0, 45)
        assertThat(InsulinFlowModel.recalculated(w, 4.0, 0.05)).isNull()
        assertThat(InsulinFlowModel.recalculated(w, 4.02, 0.05)).isNull()
        val r = InsulinFlowModel.recalculated(w, 4.05, 0.05)!!
        assertThat(r.higher).isTrue()
        assertThat(InsulinFlowModel.recalculated(w, 3.9, 0.05)!!.higher).isFalse()
        assertThat(InsulinFlowModel.recalculated(FlowIntent.Quick(1.0), 0.5, 0.05)).isNull()
    }
}
