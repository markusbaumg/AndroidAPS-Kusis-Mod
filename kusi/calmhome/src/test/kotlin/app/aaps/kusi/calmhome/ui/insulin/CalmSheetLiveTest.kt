package app.aaps.kusi.calmhome.ui.insulin

import app.aaps.core.data.model.CarbsType
import app.aaps.kusi.calmhome.model.insulin.CalmBatchActions
import app.aaps.kusi.calmhome.model.insulin.FlowIntent
import app.aaps.kusi.calmhome.model.insulin.FlowScreen
import app.aaps.kusi.calmhome.model.insulin.GlucoseSource
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel.Primary as p
import app.aaps.kusi.calmhome.model.insulin.KeypadRules
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.calmhome.model.wizard.QuickWords
import app.aaps.kusi.calmhome.model.wizard.SheetBEntry
import app.aaps.kusi.calmhome.model.wizard.SheetBLive
import app.aaps.kusi.calmhome.model.wizard.SheetBPage
import app.aaps.kusi.calmhome.model.wizard.WizardHandOff
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.ui.wizard.CalmWizardHost
import app.aaps.kusi.calmhome.ui.wizard.CalmWizardSession
import app.aaps.kusi.calmhome.ui.wizard.WizardAction
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

/**
 * KUSI: calm wizard B, wired (build 1614, CALM_WIZARD_SPEC.md §24, dosing review R10 veto R1 to R5). The calm sheet's
 * entry points into the insulin flow against a synthetic AAPS ([FakeInsulinFlowBackend], profile "Generic ABC"):
 * choosing never gives; the one way on is today's review, quick or own-amount prepare, and only for exactly the value
 * the sheet drew; a result for other grams, another carbs type or an older reading is never offered. Synthetic data
 * only; nothing here doses.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalmSheetLiveTest {

    private val backend = FakeInsulinFlowBackend().apply {
        // the reading the calculator follows is Calm home's (the same source, H9 readingAt)
        initial = initial.copy(readingAt = clock - 120_000L)
    }
    private var mono = 0L
    private val closed = mutableListOf<String>()

    private fun TestScope.flow(
        home: InsulinFlowController.Home = InsulinFlowController.Home(deltaMgdl = 1.0, bgMgdl = 133.0, bgTimestamp = backend.clock - 120_000L)
    ) = InsulinFlowController(backend, this, UnconfinedTestDispatcher(testScheduler)) { mono }.also { it.home = home }

    private val InsulinFlowController.wiz get() = wizard as FakeWizard

    private fun host(c: InsulinFlowController, entry: SheetBEntry = SheetBEntry.TAP) =
        CalmWizardHost(c, CalmWizardSession(entry, 1), onClose = { closed += "close" }, onCarbs = { closed += "carbs" }, onCalculator = { closed += "calculator" }) { mono }

    private fun nothingPrepared(c: InsulinFlowController) {
        assertWithMessage("no prepare").that(backend.prepared).isEmpty()
        assertWithMessage("no calculator prepare").that(c.wiz.prepares).isEqualTo(0)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Entry::class.java)
    }

    // ---------------------------------------------------------------- the controller's sheet entry points

    @Test
    fun `setCarbs is the carbs field's own path, refused while the keys are closed or above the max carbs`() = runTest {
        val c = flow()
        assertThat(c.setCarbs(45)).isTrue()
        assertThat(c.carbsText.value).isEqualTo("45")
        assertThat(c.wiz.state.value.carbs).isEqualTo(45)
        // above the max: nothing changes, the bar goes back (never a silent clamp, MC5)
        assertThat(c.setCarbs(121)).isFalse()
        assertThat(c.carbsText.value).isEqualTo("45")
        assertThat(c.wiz.state.value.carbs).isEqualTo(45)
        assertThat(c.setCarbs(-1)).isFalse()
        // 0 g is the empty field, as on 1613's keypad
        assertThat(c.setCarbs(0)).isTrue()
        assertThat(c.carbsText.value).isEmpty()
        assertThat(c.wiz.state.value.carbs).isEqualTo(0)
        c.close()
        assertThat(c.setCarbs(10)).isFalse()
        assertThat(c.sheetOpen).isFalse()
        nothingPrepared(c)
    }

    @Test
    fun `before the calculator's init and while a prepare runs the sheet's values do not count (R5)`() = runTest {
        backend.initial = backend.initial.copy(initialized = false)
        val c = flow()
        assertThat(c.sheetOpen).isFalse()
        assertThat(c.setCarbs(30)).isFalse()
        assertThat(c.carbsText.value).isEmpty()
        assertThat(c.sheetAmountEnabled(1.0)).isFalse()
        assertThat(c.reviewSheetAmount(1.0)).isFalse()
        c.close()
    }

    @Test
    fun `the calculator's primary starts today's review only for the grams and amount drawn and a current result (R2)`() = runTest {
        val c = flow()
        c.setCarbs(45)
        val s = c.wiz.state.value
        assertThat(c.resultCurrent()).isTrue()
        val shown = s.insulinAfterConstraints
        // another amount (a new reading changed it under the thumb) or other grams: refused, nothing prepared
        assertThat(c.reviewCalculator(shown + 0.05, 45)).isFalse()
        assertThat(c.reviewCalculator(shown, 40)).isFalse()
        nothingPrepared(c)
        assertThat(c.reviewCalculator(shown, 45)).isTrue()
        advanceUntilIdle()
        val confirm = c.screen.value as FlowScreen.Confirm
        assertThat(confirm.intent).isEqualTo(FlowIntent.Wizard(GlucoseSource.SENSOR, shown, 45, bgMgdl = 7.4 * app.aaps.core.data.configuration.Constants.MMOLL_TO_MGDL))
        assertThat(confirm.prepared.offeredInsulin).isEqualTo(shown)
        assertThat(c.wiz.prepares).isEqualTo(1)
        // the confirm came from the sheet's own screen: Cancel goes back there
        assertThat(confirm.from).isInstanceOf(FlowScreen.Entry::class.java)
        c.close()
    }

    @Test
    fun `a result for other grams is never offered while the view model still calculates (W4)`() = runTest {
        val c = flow()
        c.setCarbs(45)
        c.wiz.holdResults = true
        // the stock view model writes the grams first, the result later
        c.setCarbs(40)
        val s = c.wiz.state.value
        assertThat(s.carbs).isEqualTo(40)
        assertThat(s.hasResult).isTrue()
        assertThat(c.resultCurrent()).isFalse()
        assertThat(c.reviewCalculator(s.insulinAfterConstraints, 40)).isFalse()
        assertThat(c.reviewCalculator(s.insulinAfterConstraints, 45)).isFalse()
        nothingPrepared(c)
        c.wiz.release()
        assertThat(c.resultCurrent()).isTrue()
        assertThat(c.reviewCalculator(c.wiz.state.value.insulinAfterConstraints, 40)).isTrue()
        c.close()
    }

    @Test
    fun `Kuchen - a changed carbs type is a changed input until its own result is there (R1)`() = runTest {
        val c = flow()
        c.setCarbs(40)
        assertThat(c.resultCurrent()).isTrue()
        c.wiz.holdResults = true
        c.wizard.updateCarbsType(CarbsType.CAKE)
        // the old result was for 40 g now; Kuchen sends 36 g now and 4 g later: not this result
        assertThat(c.resultCurrent()).isFalse()
        assertThat(c.reviewCalculator(c.wiz.state.value.insulinAfterConstraints, 40)).isFalse()
        nothingPrepared(c)
        c.wiz.release()
        assertThat(c.resultCurrent()).isTrue()
        // and back to Normal the same way
        c.wizard.updateCarbsType(CarbsType.BREAD)
        assertThat(c.resultCurrent()).isFalse()
        c.wiz.release()
        assertThat(c.resultCurrent()).isTrue()
        c.close()
    }

    @Test
    fun `a value computed for an older reading is never offered (W2)`() = runTest {
        val c = flow()
        c.setCarbs(45)
        assertThat(c.resultCurrent()).isTrue()
        // Calm home shows a newer reading than the calculator follows: wait, and say so
        c.home = c.home.copy(bgTimestamp = backend.clock + 60_000L)
        assertThat(c.resultCurrent()).isFalse()
        assertThat(SheetBLive.waitsForReading(c.wiz.state.value, c.home.bgTimestamp)).isTrue()
        assertThat(c.reviewCalculator(c.wiz.state.value.insulinAfterConstraints, 45)).isFalse()
        // the view model follows it; while its result for it is still calculating, the old one is not offered
        c.wiz.holdResults = true
        c.wiz.newReading(8.0, at = backend.clock + 60_000L)
        assertThat(c.wiz.state.value.readingAt).isEqualTo(backend.clock + 60_000L)
        assertThat(c.resultCurrent()).isFalse()
        nothingPrepared(c)
        c.wiz.release()
        assertThat(c.resultCurrent()).isTrue()
        assertThat(SheetBLive.waitsForReading(c.wiz.state.value, c.home.bgTimestamp)).isFalse()
        c.close()
    }

    @Test
    fun `a typed glucose is not a sensor reading - the reading check does not apply to it`() {
        val s = backend.initial.copy(bgEdited = true, readingAt = null)
        val tagged = H9Emulation.tag(s, s)
        assertThat(SheetBLive.resultCurrent(tagged, H9Emulation.inputsOf(tagged), homeBgAt = backend.clock)).isTrue()
        // without glucose neither
        val off = backend.initial.copy(useBg = false, readingAt = null).let { H9Emulation.tag(it, it) }
        assertThat(SheetBLive.resultCurrent(off, H9Emulation.inputsOf(off), homeBgAt = backend.clock)).isTrue()
        // with the sensor: an unknown reading is pending
        val sensor = backend.initial.copy(readingAt = null).let { H9Emulation.tag(it, it) }
        assertThat(SheetBLive.resultCurrent(sensor, H9Emulation.inputsOf(sensor), homeBgAt = null)).isFalse()
        // no result, or no tag: never current
        assertThat(SheetBLive.resultCurrent(backend.initial.copy(hasResult = false), H9Emulation.inputsOf(backend.initial), null)).isFalse()
        assertThat(SheetBLive.resultCurrent(backend.initial.copy(hasResult = true, resultInputs = null), H9Emulation.inputsOf(backend.initial), null)).isFalse()
    }

    @Test
    fun `the insulin tab's amount is today's own-amount prepare - on the pump grid, at most the max, never floored silently`() = runTest {
        val c = flow()
        assertThat(c.sheetAmountEnabled(1.35)).isTrue()
        assertThat(c.sheetAmountEnabled(1.37)).isFalse()
        assertThat(c.reviewSheetAmount(1.37)).isFalse()
        assertThat(c.sheetAmountEnabled(6.05)).isFalse()
        assertThat(c.sheetAmountEnabled(0.0)).isFalse()
        nothingPrepared(c)
        assertThat(c.reviewSheetAmount(1.35)).isTrue()
        advanceUntilIdle()
        val confirm = c.screen.value as FlowScreen.Confirm
        assertThat(confirm.intent).isEqualTo(FlowIntent.Own(1.35, null))
        assertThat(confirm.from).isInstanceOf(FlowScreen.Entry::class.java)
        // the same batch as today's S4 builds (no eating soon)
        assertThat(backend.prepared.single()).isEqualTo(CalmBatchActions.pump(1.35, 0.05, null, backend.clock))
        c.close()
    }

    @Test
    fun `S4's own amount is unchanged - the same batch for the same amount`() = runTest {
        val c = flow()
        c.openOwn()
        "1,35".forEach { if (it == ',') c.keyOwn(KeypadRules.Key.Sep) else c.keyOwn(KeypadRules.Key.Digit(it.digitToInt())) }
        c.reviewOwn()
        advanceUntilIdle()
        val confirm = c.screen.value as FlowScreen.Confirm
        assertThat(confirm.intent).isEqualTo(FlowIntent.Own(1.35, null))
        assertThat(confirm.from).isInstanceOf(FlowScreen.Own::class.java)
        assertThat(backend.prepared.single()).isEqualTo(CalmBatchActions.pump(1.35, 0.05, null, backend.clock))
        c.close()
    }

    @Test
    fun `without the stock insulin dialog element the sheet has no own amount`() = runTest {
        val c = flow(InsulinFlowController.Home(deltaMgdl = 1.0, bgMgdl = 133.0, bgTimestamp = backend.clock - 120_000L, anyAmountAllowed = false))
        assertThat(c.sheetAmountEnabled(1.0)).isFalse()
        assertThat(c.reviewSheetAmount(1.0)).isFalse()
        nothingPrepared(c)
        c.close()
    }

    @Test
    fun `a start word is today's quick amount, only while it is offered and gives the drawn amount (R2, R3)`() = runTest {
        val c = flow()
        val pill = (c.quickState() as QuickAmountRules.State.Offered).pills.first { it.nominal == 1.0 }
        assertThat(c.quickNominal(1.0, pill.amount + 0.05)).isFalse()
        assertThat(c.quickNominal(3.0, pill.amount)).isFalse()
        nothingPrepared(c)
        assertThat(c.quickNominal(1.0, pill.amount)).isTrue()
        advanceUntilIdle()
        assertThat((c.screen.value as FlowScreen.Confirm).intent).isEqualTo(FlowIntent.Quick(pill.amount))
        c.close()
    }

    @Test
    fun `falling fast the quick amounts are off - a word's value is not handed on, not even as an own amount (R3)`() = runTest {
        val c = flow(InsulinFlowController.Home(deltaMgdl = -20.0, bgMgdl = 133.0, bgTimestamp = backend.clock - 120_000L))
        assertThat(c.quickState()).isInstanceOf(QuickAmountRules.State.Disabled::class.java)
        assertThat(c.quickNominal(1.0, 1.0)).isFalse()
        nothingPrepared(c)
        // the sheet's gate for a word that is no longer offered
        val gate = SheetBLive.gate(WizardMode.INSULIN, c.wiz.state.value, c.busy, null, false, fromWord = true, quick = c.quickState(), wordOffered = false, anyAmountAllowed = true)
        assertThat(gate).isInstanceOf(SheetBLive.Gate.QuickOff::class.java)
        assertThat(gate.open).isFalse()
        c.close()
    }

    // ---------------------------------------------------------------- the gate

    @Test
    fun `the gate keeps 1613's order - init, prepare, record only, max carbs, fingerstick before the SMB wait`() {
        val ok = backend.initial
        val q = QuickAmountRules.State.Hidden
        fun gate(mode: WizardMode, s: app.aaps.ui.compose.wizardDialog.WizardDialogUiState = ok, busy: Boolean = false, carbs: Int? = 45, missing: Boolean = false) =
            SheetBLive.gate(mode, s, busy, carbs, missing, fromWord = false, quick = q, wordOffered = false, anyAmountAllowed = true)
        assertThat(gate(WizardMode.CARBS, ok.copy(initialized = false), busy = true)).isEqualTo(SheetBLive.Gate.NotReady)
        assertThat(gate(WizardMode.CARBS, busy = true)).isEqualTo(SheetBLive.Gate.Checking)
        assertThat(gate(WizardMode.INSULIN, busy = true)).isEqualTo(SheetBLive.Gate.Checking)
        assertThat(gate(WizardMode.CARBS, ok.copy(forcedRecordOnly = true), carbs = 200)).isEqualTo(SheetBLive.Gate.PodCannotGive)
        assertThat(gate(WizardMode.INSULIN, ok.copy(forcedRecordOnly = true))).isEqualTo(SheetBLive.Gate.PodCannotGive)
        // typed above the max (Genau): kept, never clamped
        assertThat(gate(WizardMode.CARBS, carbs = 150)).isEqualTo(SheetBLive.Gate.CarbsAboveMax(150, 120))
        val smb = ok.copy(smbBeingDelivered = true, totalInsulin = 2.0)
        assertThat(gate(WizardMode.CARBS, smb)).isEqualTo(SheetBLive.Gate.WaitingSmb)
        assertThat(gate(WizardMode.CARBS, smb, missing = true)).isEqualTo(SheetBLive.Gate.Open)
        assertThat(gate(WizardMode.CARBS)).isEqualTo(SheetBLive.Gate.Open)
        assertThat(SheetBLive.gate(WizardMode.INSULIN, ok, false, null, false, fromWord = false, quick = q, wordOffered = false, anyAmountAllowed = false))
            .isEqualTo(SheetBLive.Gate.OwnOff)
    }

    // ---------------------------------------------------------------- the host

    @Test
    fun `choosing never gives - bar, words, steps, tabs and pages only set the value`() = runTest {
        val c = flow()
        val h = host(c)
        h.act(WizardAction.Bar(20, touching = true))
        // the value goes to the flow when the finger lifts
        assertThat(c.carbsText.value).isEmpty()
        h.act(WizardAction.Bar(30, touching = false))
        assertThat(c.carbsText.value).isEqualTo("30")
        assertThat(c.wiz.state.value.carbs).isEqualTo(30)
        h.act(WizardAction.Nudge(+1))
        assertThat(c.typedCarbs()).isEqualTo(31)
        h.act(WizardAction.QuickWord(45))
        assertThat(c.typedCarbs()).isEqualTo(45)
        h.act(WizardAction.OpenMehr)
        assertThat(h.session.page).isEqualTo(SheetBPage.MEHR)
        h.act(WizardAction.Adjust)
        assertThat(h.session.page).isEqualTo(SheetBPage.ADJUST)
        h.act(WizardAction.BackPage)
        h.act(WizardAction.Details)
        h.act(WizardAction.BackPage)
        assertThat(h.session.page).isEqualTo(SheetBPage.MAIN)
        h.act(WizardAction.Choose(WizardMode.INSULIN))
        h.act(WizardAction.Nudge(+1))
        h.act(WizardAction.Bar(20, touching = false))
        h.act(WizardAction.Choose(WizardMode.CARBS))
        nothingPrepared(c)
        assertThat(closed).isEmpty()
        c.close()
    }

    @Test
    fun `a tab switch clears the tab you leave - the calculator keeps no grams the sheet does not show (R5)`() = runTest {
        val c = flow()
        val h = host(c)
        h.act(WizardAction.Bar(45, touching = false))
        h.act(WizardAction.Choose(WizardMode.INSULIN))
        assertThat(h.session.mode).isEqualTo(WizardMode.INSULIN)
        assertThat(c.carbsText.value).isEmpty()
        assertThat(c.wiz.state.value.carbs).isEqualTo(0)
        h.act(WizardAction.Bar(27, touching = false))
        assertThat(h.session.insulinIndex).isEqualTo(27)
        h.act(WizardAction.Choose(WizardMode.CARBS))
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.index()).isEqualTo(0)
        c.close()
    }

    @Test
    fun `while a prepare runs the tab switch, bar and words are refused`() = runTest {
        val c = flow()
        val h = host(c)
        h.act(WizardAction.Bar(45, touching = false))
        backend.gate = kotlinx.coroutines.CompletableDeferred()
        assertThat(h.review(WizardHandOff.Calculator(45, c.wiz.state.value.insulinAfterConstraints))).isTrue()
        assertThat(c.busy).isTrue()
        h.act(WizardAction.Choose(WizardMode.INSULIN))
        assertThat(h.session.mode).isEqualTo(WizardMode.CARBS)
        h.act(WizardAction.Bar(10, touching = false))
        h.act(WizardAction.Nudge(-1))
        assertThat(c.typedCarbs()).isEqualTo(45)
        backend.gate!!.complete(Unit)
        advanceUntilIdle()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Confirm::class.java)
        c.close()
    }

    @Test
    fun `the long press opens the insulin tab, a word records its quick nominal, a step makes it an own amount (R3)`() = runTest {
        val c = flow()
        val h = host(c, SheetBEntry.LONG_PRESS)
        assertThat(h.session.mode).isEqualTo(WizardMode.INSULIN)
        val w = QuickWords.insulin(c.quickState(), h.insulinScale()).first { it.nominal == 1.0 }
        h.act(WizardAction.QuickWord(w.index))
        assertThat(h.session.wordNominal).isEqualTo(1.0)
        assertThat(h.word()).isEqualTo(w)
        h.act(WizardAction.Nudge(+1))
        assertThat(h.session.wordNominal).isNull()
        assertThat(h.word()).isNull()
        assertThat(h.session.insulinIndex).isEqualTo(w.index + 1)
        c.close()
    }

    @Test
    fun `the hand-offs reach today's paths, each only with the amount it drew`() = runTest {
        val c = flow()
        val h = host(c)
        assertThat(h.review(WizardHandOff.Calculator(45, null))).isFalse()
        assertThat(h.review(WizardHandOff.Quick(1.0, null))).isFalse()
        assertThat(h.review(WizardHandOff.Nothing)).isFalse()
        nothingPrepared(c)
        // carbs only: the stock carbs dialog, no insulin
        assertThat(h.review(WizardHandOff.CarbsOnly(45))).isTrue()
        assertThat(closed).containsExactly("carbs")
        nothingPrepared(c)
        assertThat(h.review(WizardHandOff.Own(1.35))).isTrue()
        advanceUntilIdle()
        assertThat((c.screen.value as FlowScreen.Confirm).intent).isEqualTo(FlowIntent.Own(1.35, null))
        c.close()
    }

    @Test
    fun `Genau on the insulin tab is today's own amount screen, on the carbs tab the sheet's keys on the carbs field (R4)`() = runTest {
        val c = flow()
        val h = host(c)
        h.act(WizardAction.Exact)
        assertThat(h.session.page).isEqualTo(SheetBPage.EXACT)
        h.act(WizardAction.Key(KeypadRules.Key.Digit(1)))
        h.act(WizardAction.Key(KeypadRules.Key.Digit(5)))
        h.act(WizardAction.Key(KeypadRules.Key.Digit(0)))
        // above the max: kept as typed, never clamped, and the view model never gets it
        assertThat(c.carbsText.value).isEqualTo("150")
        assertThat(h.index()).isEqualTo(150)
        assertThat(c.wiz.state.value.carbs).isEqualTo(15)
        h.act(WizardAction.BackPage)
        val i = host(c, SheetBEntry.LONG_PRESS)
        i.act(WizardAction.Exact)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Own::class.java)
        c.close()
    }

    @Test
    fun `the fingerstick and the full calculator go to 1613's paths`() = runTest {
        val c = flow()
        val h = host(c)
        h.act(WizardAction.Fingerstick)
        assertThat(h.session.fingerstick).isTrue()
        h.act(WizardAction.FullCalculator)
        assertThat(closed).containsExactly("calculator")
        h.act(WizardAction.Close)
        assertThat(closed).containsExactly("calculator", "close").inOrder()
        nothingPrepared(c)
        c.close()
    }

    // ---------------------------------------------------------------- review fixes (dosing review R10, UX and code reviews)

    @Test
    fun `R10-1 - a review brings the sheet to its main page, and Anpassen does not count while AAPS checks`() = runTest {
        val c = flow()
        val h = host(c)
        h.act(WizardAction.Bar(45, touching = false))
        h.act(WizardAction.OpenMehr)
        h.act(WizardAction.Adjust)
        assertThat(h.session.page).isEqualTo(SheetBPage.ADJUST)
        backend.gate = kotlinx.coroutines.CompletableDeferred()
        val shown = c.wiz.state.value.insulinAfterConstraints
        assertThat(h.review(WizardHandOff.Calculator(45, shown))).isTrue()
        // while AAPS checks: the main page, and the sheet is not open (Anpassen's switches are off: enabled = sheetOpen)
        assertThat(h.session.page).isEqualTo(SheetBPage.MAIN)
        assertThat(c.busy).isTrue()
        assertThat(c.sheetOpen).isFalse()
        backend.gate!!.complete(Unit)
        advanceUntilIdle()
        assertThat((c.screen.value as FlowScreen.Confirm).prepared.offeredInsulin).isEqualTo(shown)
        // Cancel: back on the sheet's main page
        c.cancelConfirm()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Entry::class.java)
        assertThat(h.session.page).isEqualTo(SheetBPage.MAIN)
        assertThat(c.sheetOpen).isTrue()
        // a refused review leaves the page alone
        h.act(WizardAction.OpenMehr)
        assertThat(h.review(WizardHandOff.Calculator(45, shown + 0.05))).isFalse()
        assertThat(h.session.page).isEqualTo(SheetBPage.MEHR)
        c.close()
    }

    @Test
    fun `R10-5 - Pizza 45 to 46 g - the same carbs now but other later carbs is not the old result`() = runTest {
        val c = flow()
        c.wizard.updateCarbsType(CarbsType.PIZZA)
        c.setCarbs(45)
        assertThat(c.resultCurrent()).isTrue()
        assertThat(c.wiz.state.value.eCarbs).isEqualTo(15)
        c.wiz.holdResults = true
        c.setCarbs(46)
        val s = c.wiz.state.value
        // 80 % now: 36 g for 45 g and for 46 g; the later carbs 15 g → 16 g are not in the state yet
        assertThat(CarbsType.PIZZA.carbsNow(46)).isEqualTo(CarbsType.PIZZA.carbsNow(45))
        assertThat(s.eCarbs).isEqualTo(15)
        assertWithMessage("the tag alone would match").that(s.resultInputs).isEqualTo(c.wizard.inputsOf(s))
        assertThat(c.resultCurrent()).isFalse()
        assertThat(c.reviewCalculator(s.insulinAfterConstraints, 46)).isFalse()
        nothingPrepared(c)
        c.wiz.release()
        assertThat(c.wiz.state.value.eCarbs).isEqualTo(16)
        assertThat(c.resultCurrent()).isTrue()
        c.close()
    }

    @Test
    fun `R10-2 - a reading older than 9 minutes is no reading for the calculator, so nothing waits for a new one`() = runTest {
        backend.initial = backend.initial.copy(readingAt = backend.clock - 14 * 60_000L)
        val c = flow(InsulinFlowController.Home(deltaMgdl = 1.0, bgMgdl = 133.0, bgTimestamp = backend.clock - 14 * 60_000L, needsFingerstick = true))
        assertWithMessage("as the stock initialize: actualStatusBg() is null").that(c.wiz.state.value.readingAt).isNull()
        // the waits test alone would say "waits"; the wired line is shown only without old or missing glucose
        assertThat(SheetBLive.waitsForReading(c.wiz.state.value, c.home.bgTimestamp)).isTrue()
        assertThat(c.needsFingerstickNow()).isTrue()
        c.close()
    }

    @Test
    fun `R10-3 - Mehr's calculator rows follow 1613's primary - open, off with its words, or not offered`() {
        assertThat(SheetBLive.calcRowGate(p.Review(1.0), busy = false)).isEqualTo(SheetBLive.Gate.Open)
        assertThat(SheetBLive.calcRowGate(p.ReviewCorrection(0.5), busy = false)).isEqualTo(SheetBLive.Gate.Open)
        assertThat(SheetBLive.calcRowGate(p.Review(1.0), busy = true)).isEqualTo(SheetBLive.Gate.Checking)
        assertThat(SheetBLive.calcRowGate(p.NotReady, busy = false)).isEqualTo(SheetBLive.Gate.NotReady)
        assertThat(SheetBLive.calcRowGate(p.Checking, busy = false)).isEqualTo(SheetBLive.Gate.Checking)
        assertThat(SheetBLive.calcRowGate(p.WaitingSmb, busy = false)).isEqualTo(SheetBLive.Gate.WaitingSmb)
        assertThat(SheetBLive.calcRowGate(p.PodCannotGive, busy = false)).isEqualTo(SheetBLive.Gate.PodCannotGive)
        assertThat(SheetBLive.calcRowGate(p.CarbsAboveMax(150, 120), busy = false)).isEqualTo(SheetBLive.Gate.CarbsAboveMax(150, 120))
        // a fingerstick first, nothing needed: the rows are not offered
        assertThat(SheetBLive.calcRowGate(p.FingerstickFirst, busy = false)).isNull()
        assertThat(SheetBLive.calcRowGate(p.NoneNeeded, busy = false)).isNull()
    }

    @Test
    fun `R10-3 - an SMB being delivered keeps the calculator rows off, as 1613's primary`() = runTest {
        backend.initial = backend.initial.copy(smbBeingDelivered = true)
        val c = flow()
        c.setCarbs(45)
        assertThat(SheetBLive.calcRowGate(c.primary(), c.busy)).isEqualTo(SheetBLive.Gate.WaitingSmb)
        assertThat(c.primary()).isEqualTo(p.WaitingSmb)
        c.close()
    }

    @Test
    fun `code F2 - a start word that went away between the frame and the tap does nothing`() = runTest {
        val c = flow()
        val h = host(c, SheetBEntry.LONG_PRESS)
        val w = QuickWords.insulin(c.quickState(), h.insulinScale()).first { it.nominal == 1.0 }
        // the tap carries another nominal than the word offered now at that value: nothing
        h.act(WizardAction.QuickWord(w.index, nominal = 3.0))
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.session.wordNominal).isNull()
        // the quick amounts go off (falling fast) before the tap lands: the tap is not an own amount either
        c.home = c.home.copy(deltaMgdl = -20.0)
        assertThat(c.quickState()).isInstanceOf(QuickAmountRules.State.Disabled::class.java)
        h.act(WizardAction.QuickWord(w.index, w.nominal))
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.session.wordNominal).isNull()
        nothingPrepared(c)
        c.close()
    }

    @Test
    fun `code F3 - a lift always ends the touch, also while AAPS checks`() = runTest {
        val c = flow()
        val h = host(c)
        h.act(WizardAction.Bar(45, touching = false))
        h.act(WizardAction.Bar(20, touching = true))
        assertThat(h.session.touching).isTrue()
        backend.gate = kotlinx.coroutines.CompletableDeferred()
        assertThat(c.reviewCalculator(c.wiz.state.value.insulinAfterConstraints, 45)).isTrue()
        h.act(WizardAction.Bar(30, touching = false))
        assertThat(h.session.touching).isFalse()
        // the value did not count (the sheet is not open)
        assertThat(c.typedCarbs()).isEqualTo(45)
        // and no new touch starts while it checks
        h.act(WizardAction.Bar(30, touching = true))
        assertThat(h.session.touching).isFalse()
        backend.gate!!.complete(Unit)
        advanceUntilIdle()
        c.close()
    }

    @Test
    fun `code N6 - a new insulin amount clears the words of an expired confirm`() = runTest {
        val c = flow()
        val h = host(c, SheetBEntry.LONG_PRESS)
        h.act(WizardAction.Bar(27, touching = false))
        assertThat(h.review(WizardHandOff.Own(1.35))).isTrue()
        advanceUntilIdle()
        c.expire()
        assertThat((c.screen.value as FlowScreen.Entry).notice).isNotNull()
        // the same value again: the words stay
        h.act(WizardAction.Bar(27, touching = false))
        assertThat((c.screen.value as FlowScreen.Entry).notice).isNotNull()
        h.act(WizardAction.Nudge(+1))
        assertThat((c.screen.value as FlowScreen.Entry).notice).isNull()
        c.close()
    }

    @Test
    fun `code F5 - the host takes the newest callbacks`() = runTest {
        val c = flow()
        val h = host(c)
        h.update(onClose = { closed += "close2" }, onCarbs = null, onCalculator = { closed += "calculator2" })
        h.act(WizardAction.FullCalculator)
        h.act(WizardAction.CarbsOnly)
        h.act(WizardAction.Close)
        assertThat(closed).containsExactly("calculator2", "close2").inOrder()
        assertThat(h.review(WizardHandOff.CarbsOnly(45))).isFalse()
        c.close()
    }

    @Test
    fun `code N2 - the WizardInputs fields the sheet compares are the ones the core class has`() {
        // the H9 tag and the sheet's own comparison read these fields by name; a renamed or added field in core shows here
        val fields = app.aaps.core.interfaces.bolus.MasterActionExecutor.WizardInputs::class.java.declaredFields
            .filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.sorted()
        assertThat(fields).containsExactly(
            "alarm", "bg", "carbTime", "carbs", "directCorrection", "eCarbsDelayMinutes", "eCarbsDurationHours", "eCarbsGrams",
            "notes", "percentage", "profileName", "source", "useBg", "useCob", "useIob", "useTrend", "useTt"
        )
    }

    @Test
    fun `the wall words name AAPS's hard limit only when it is the insulin scale's top (N7)`() {
        assertThat(SheetBLive.wallIsHardLimit(maxBolus = 6.0, hardLimit = 17.0)).isFalse()
        assertThat(SheetBLive.wallIsHardLimit(maxBolus = 17.0, hardLimit = 17.0)).isTrue()
        // no own max bolus: the callers fall back to the hard limit
        assertThat(SheetBLive.wallIsHardLimit(maxBolus = 0.0, hardLimit = 17.0)).isTrue()
    }
}
