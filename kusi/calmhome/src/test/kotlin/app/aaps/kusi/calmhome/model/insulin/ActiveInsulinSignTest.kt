package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.data.pump.defs.PumpDescription
import app.aaps.core.interfaces.alerts.EatReminder
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.automation.Automation
import app.aaps.core.interfaces.bolus.MasterActionExecutor
import app.aaps.core.interfaces.constraints.Constraint
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.interfaces.logging.UserEntryLogger
import app.aaps.core.interfaces.profile.Profile
import app.aaps.core.objects.constraints.ConstraintObject
import app.aaps.core.objects.runningMode.RunningModeGuard
import app.aaps.core.objects.wizard.BolusWizard
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel.PartKind
import app.aaps.kusi.calmhome.ui.insulin.minusNumber
import app.aaps.kusi.calmhome.ui.insulin.signed
import app.aaps.shared.tests.TestBaseWithProfile
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.invocation.InvocationOnMock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * Build 1613 (finding F-1): the insulin sheet shows the active insulin with the calculator's own sign.
 *
 * Driven by the real AAPS 4 [BolusWizard] (core/objects/.../wizard/BolusWizard.kt:244-248): `insulinFromBolusIOB` and
 * `insulinFromBasalIOB` are the POSITIVE active insulin (`bolusIob.iob`, `basalIob.basaliob`) and the calculator
 * subtracts them (`calculatedTotalIOB = -calculatedTotalIOB`). WizardDialogViewModel copies them into its state
 * unchanged ([fromWizard]). The sheet must therefore show "−1,25 aktiv", never "+1,25 aktiv" (builds 1611 and 1612
 * did: the sheet and its test fixtures took these fields as negative, which AAPS's calculator has not had since AAPS
 * 3.3, the 3.4 line included). The dose is not touched here:
 * it stays `insulinAfterConstraints`.
 */
class ActiveInsulinSignTest : TestBaseWithProfile() {

    @Mock lateinit var constraintChecker: ConstraintsChecker
    @Mock lateinit var loop: Loop
    @Mock lateinit var autosensDataStore: AutosensDataStore
    @Mock lateinit var uel: UserEntryLogger
    @Mock lateinit var automation: Automation
    @Mock lateinit var eatReminder: EatReminder
    @Mock lateinit var glucoseStatusProvider: GlucoseStatusProvider
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var runningModeGuard: RunningModeGuard
    @Mock lateinit var masterActionExecutor: MasterActionExecutor

    /** Synthetic profile "Generic ABC" in mg/dL: target 100, ISF 45 mg/dL/U, IC 10 g/U, step 0,05, no cap */
    private fun profile(bolusIob: Double, basalIob: Double): Profile {
        val profile: Profile = mock()
        whenever(profile.getTargetLowMgdl()).thenReturn(100.0)
        whenever(profile.getTargetHighMgdl()).thenReturn(100.0)
        // no stored loop results: the wizard counts with the profile ISF (IsfForCarbs)
        whenever(profile.getIsfMgdlTimeFromMidnight(any())).thenReturn(45.0)
        runBlocking { whenever(persistenceLayer.getLoopSensitivities(any(), any())).thenReturn(emptyList()) }
        whenever(profile.getIc()).thenReturn(10.0)
        // AAPS's own IOB: positive = insulin on board
        runBlocking { whenever(iobCobCalculator.calculateIobFromBolus()).thenReturn(IobTotal(now).also { it.iob = bolusIob }) }
        runBlocking { whenever(iobCobCalculator.calculateIobFromTempBasalsIncludingConvertedExtended()).thenReturn(IobTotal(now).also { it.basaliob = basalIob }) }
        whenever(iobCobCalculator.ads).thenReturn(autosensDataStore)
        testPumpPlugin.pumpDescription = PumpDescription().also { it.bolusStep = 0.05 }
        doAnswer { i: InvocationOnMock -> i.getArgument<Constraint<Double>>(0) }.whenever(constraintChecker).applyBolusConstraints(anyOrNull())
        whenever(constraintChecker.getMaxBolusAllowed()).thenReturn(ConstraintObject(100.0, aapsLogger))
        return profile
    }

    /** The stock Compose calculator's call (WizardDialogViewModel.recalculate: bolus and basal IOB both from useIOB, no superbolus) */
    private fun calc(carbs: Int, bgMgdl: Double, bolusIob: Double, basalIob: Double, percentage: Int = 100): BolusWizard = runBlocking {
        BolusWizard(
            aapsLogger, rh, rxBus, preferences, profileFunction, profileUtil, constraintChecker, loop, iobCobCalculator, dateUtil, config, uel,
            automation, eatReminder, glucoseStatusProvider, persistenceLayer, runningModeGuard, ch, masterActionExecutor,
            CoroutineScope(Dispatchers.Unconfined)
        ).doCalc(
            profile(bolusIob, basalIob), "", null, carbs, 0.0, bgMgdl, 0.0, percentage,
            useBg = true, useCob = false, includeBolusIOB = true, includeBasalIOB = true, useSuperBolus = false, useTT = false,
            useTrend = false, useAlarm = false
        )
    }

    /**
     * The fields WizardDialogViewModel.recalculate() copies from `BolusWizard.data` into its state, unchanged
     * (ui/.../wizardDialog/WizardDialogViewModel.kt, the `_uiState.update` after `doCalc`)
     */
    private fun fromWizard(w: BolusWizard) = WizardDialogUiState(
        initialized = true, useBg = true, useIOB = true, percentage = w.data.percentageCorrection, carbs = w.data.carbs,
        insulinFromBG = w.data.insulinFromBG, insulinFromTrend = w.data.insulinFromTrend, insulinFromCarbs = w.data.insulinFromCarbs,
        insulinFromCOB = w.data.insulinFromCOB, insulinFromBolusIOB = w.data.insulinFromBolusIOB, insulinFromBasalIOB = w.data.insulinFromBasalIOB,
        insulinFromCorrection = w.data.insulinFromCorrection, totalInsulin = w.data.calculatedTotalInsulin,
        totalBeforePercentage = w.data.totalBeforePercentageAdjustment, insulinAfterConstraints = w.data.insulinAfterConstraints,
        carbsEquivalent = w.data.carbsEquivalent, calculatedPercentage = w.data.calculatedPercentage, isf = w.data.sens, ic = w.data.ic,
        totalIOB = -(w.data.insulinFromBolusIOB + w.data.insulinFromBasalIOB), hasResult = true
    )

    private fun active(s: WizardDialogUiState) = InsulinFlowModel.parts(s).single { it.kind == PartKind.ACTIVE }.insulin

    @Test
    fun `AAPS 4 BolusWizard keeps the active insulin positive and subtracts it`() {
        // 45 g at 134 mg/dL with 1,00 U bolus and 0,25 U basal insulin active
        val w = calc(carbs = 45, bgMgdl = 134.0, bolusIob = 1.0, basalIob = 0.25)
        assertThat(w.insulinFromBolusIOB).isWithin(1e-9).of(1.0)
        assertThat(w.insulinFromBasalIOB).isWithin(1e-9).of(0.25)
        // 4,50 carbs + 0,76 glucose − 1,25 active = 4,01
        assertThat(w.totalBeforePercentageAdjustment).isWithin(1e-9).of(4.5 + 34.0 / 45.0 - 1.25)
        assertThat(w.insulinAfterConstraints).isWithin(1e-9).of(4.0)
    }

    @Test
    fun `line A shows the active part with the calculator's sign - minus 1,25 aktiv`() {
        val s = fromWizard(calc(carbs = 45, bgMgdl = 134.0, bolusIob = 1.0, basalIob = 0.25))
        assertThat(active(s)).isWithin(1e-9).of(-1.25)
        // the words line A is built from: kusi_ins_part = "%1$s %2$s" with signed(part) and "aktiv" / "active"
        assertThat(signed(active(s))).isEqualTo("−1,25")
        // largest first, as line A lists them: carbs, active, glucose
        assertThat(InsulinFlowModel.parts(s).map { it.kind }).containsExactly(PartKind.CARBS, PartKind.ACTIVE, PartKind.GLUCOSE).inOrder()
        assertThat(InsulinFlowModel.parts(s).map { signed(it.insulin) }).containsExactly("+4,50", "−1,25", "+0,76").inOrder()
    }

    @Test
    fun `the shown parts add up to the calculator's total before its percentage and limits`() {
        for (percentage in listOf(100, 80, 120)) {
            val w = calc(carbs = 45, bgMgdl = 134.0, bolusIob = 1.0, basalIob = 0.25, percentage = percentage)
            val s = fromWizard(w)
            assertThat(InsulinFlowModel.parts(s).sumOf { it.insulin }).isWithin(1e-9).of(s.totalBeforePercentage)
            // AAPS 4 (#2561): the percentage scales the suggestions (carbs, glucose), never the active insulin
            assertThat(active(s)).isWithin(1e-9).of(-1.25)
            // the number given is still the calculator's own
            assertThat(InsulinFlowModel.answer(s).insulin).isEqualTo(w.insulinAfterConstraints)
        }
    }

    @Test
    fun `the Why row - label with AAPS's active insulin, amount with the calculator's sign, both from one place`() {
        val s = fromWizard(calc(carbs = 45, bgMgdl = 134.0, bolusIob = 1.0, basalIob = 0.25))
        val why = InsulinFlowModel.whyActive(s)!!
        assertThat(why.bolus).isWithin(1e-9).of(1.0)
        assertThat(why.basal).isWithin(1e-9).of(0.25)
        assertThat(why.part).isWithin(1e-9).of(-1.25)
        assertThat(why.part).isWithin(1e-9).of(active(s))
        assertThat(signed(why.part)).isEqualTo("−1,25")
        // not counted: no row
        assertThat(InsulinFlowModel.whyActive(s.copy(useIOB = false))).isNull()
    }

    @Test
    fun `negative basal insulin (a low temp) adds to the dose, as the calculator counts it`() {
        val s = fromWizard(calc(carbs = 45, bgMgdl = 134.0, bolusIob = 0.20, basalIob = -0.45))
        // active −0,25 U in all: the calculator adds 0,25
        assertThat(active(s)).isWithin(1e-9).of(0.25)
        assertThat(signed(active(s))).isEqualTo("+0,25")
        assertThat(InsulinFlowModel.parts(s).sumOf { it.insulin }).isWithin(1e-9).of(s.totalBeforePercentage)
        // the Why label names the negative basal IOB with the real minus of every amount, never the hyphen
        val why = InsulinFlowModel.whyActive(s)!!
        assertThat(minusNumber(why.bolus)).isEqualTo("0,20")
        assertThat(minusNumber(why.basal)).isEqualTo("−0,45")
    }

    @Test
    fun `an amount that rounds to 0 has no minus - Why amount and label`() {
        // a tiny positive IOB: the part is −0,003, shown as "+0,00" as an exact 0 is, never "−0,00"
        assertThat(signed(-0.003)).isEqualTo("+0,00")
        assertThat(signed(0.0)).isEqualTo("+0,00")
        assertThat(signed(-0.006)).isEqualTo("−0,01")
        assertThat(minusNumber(-0.003)).isEqualTo("0,00")
        assertThat(minusNumber(0.0)).isEqualTo("0,00")
        assertThat(minusNumber(-1.25)).isEqualTo("−1,25")
        assertThat(minusNumber(0.9)).isEqualTo("0,90")
    }

    @Test
    fun `0 g in range with active insulin - the zero answer, the active part negative`() {
        val w = calc(carbs = 0, bgMgdl = 100.0, bolusIob = 1.0, basalIob = 0.25)
        val s = fromWizard(w)
        assertThat(InsulinFlowModel.answer(s).kind).isEqualTo(InsulinFlowModel.AnswerKind.ZERO_NO_CARBS)
        assertThat(InsulinFlowModel.answer(s).carbsEquivalent).isEqualTo(13)
        assertThat(InsulinFlowModel.parts(s).map { signed(it.insulin) }).containsExactly("−1,25")
    }
}
