package app.aaps.kusi.calmhome.ui.insulin

import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.clientcontrol.FailureReason
import app.aaps.kusi.calmhome.model.insulin.CalmBatchActions
import app.aaps.kusi.calmhome.model.insulin.FlowIntent
import app.aaps.kusi.calmhome.model.insulin.FlowScreen
import app.aaps.kusi.calmhome.model.insulin.KeypadRules
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.calmhome.model.wizard.QuickWords
import app.aaps.kusi.calmhome.model.wizard.SheetBEntry
import app.aaps.kusi.calmhome.model.wizard.SheetBOpening
import app.aaps.kusi.calmhome.model.wizard.SheetBPage
import app.aaps.kusi.calmhome.model.wizard.SheetBStart
import app.aaps.kusi.calmhome.model.wizard.StartValueRules
import app.aaps.kusi.calmhome.model.wizard.ValueBar
import app.aaps.kusi.calmhome.model.wizard.WizardHandOff
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.ui.wizard.CalmWizardHost
import app.aaps.kusi.calmhome.ui.wizard.CalmWizardSession
import app.aaps.kusi.calmhome.ui.wizard.StartState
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
 * KUSI: calm wizard (build 1615, CALM_WIZARD_SPEC.md §25, dosing review R11-3 to R11-5 and R11-9). The start values on
 * the wired sheet against a synthetic AAPS ([FakeInsulinFlowBackend]): applied at most once per open, on the opening tab
 * only, within 2 s and before any action; taken back to 0 on the first "no", never applied again; the untouched insulin
 * start value goes the quick amounts' way only while its rules still allow it at the tap, and not before the tap lock.
 * Choosing or pre-filling never gives. Synthetic data only; nothing here doses.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalmSheetStartTest {

    private val backend = FakeInsulinFlowBackend().apply { initial = initial.copy(readingAt = clock - 120_000L) }
    private var mono = 0L
    private val closed = mutableListOf<String>()
    private val start = SheetBStart(carbsG = 20, insulinU = 2.0)

    private fun TestScope.flow(
        home: InsulinFlowController.Home = InsulinFlowController.Home(deltaMgdl = 1.0, bgMgdl = 133.0, bgTimestamp = backend.clock - 120_000L)
    ) = InsulinFlowController(backend, this, UnconfinedTestDispatcher(testScheduler)) { mono }.also { it.home = home }

    private val InsulinFlowController.wiz get() = wizard as FakeWizard

    private fun host(c: InsulinFlowController, mode: WizardMode, s: SheetBStart = start, entry: SheetBEntry = SheetBEntry.TAP) =
        CalmWizardHost(
            c, CalmWizardSession(entry, 1, initialMode = mode, start = s, openedAt = 0L),
            onClose = { closed += "close" }, onCarbs = { closed += "carbs" }, onCalculator = { closed += "calculator" }
        ) { mono }

    /** A quiet afternoon at 14:00: 7,4 mmol/L flat, 0,30 IE active, the last bolus and carbs over 2 h ago */
    private fun home(
        low: Boolean = false, iob: Double = 0.30, lastBolusAt: Long? = backend.clock - 180 * 60_000L, lastCarbsAt: Long? = null, hour: Int = 14,
        delta: Double? = 1.0, bg: Double? = 133.0, availabilityNormal: Boolean = true
    ) = StartValueRules.Home(
        now = backend.clock, hourOfDay = hour, low = low, availabilityNormal = availabilityNormal, bgMgdl = bg, deltaMgdl = delta, lastLowAt = null,
        iobKnown = true, iob = iob, iobBolus = 0.20, lastBolusAt = lastBolusAt, bolusOpen = false, lastCarbsAt = lastCarbsAt, carbsPending = false,
        cobActive = false, zeroTemp = false, ttAboveProfile = false, profileModified = false
    )

    private fun nothingPrepared(c: InsulinFlowController) {
        assertWithMessage("no prepare").that(backend.prepared).isEmpty()
        assertWithMessage("no calculator prepare").that(c.wiz.prepares).isEqualTo(0)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Entry::class.java)
    }

    // ---------------------------------------------------------------- applied once, on the opening tab

    @Test
    fun `the insulin start value is set once on the opening tab, nothing is prepared`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        assertThat(h.session.startState).isEqualTo(StartState.Due)
        mono = 100
        h.startTick(home())
        assertThat(h.session.insulinIndex).isEqualTo(h.insulinScale().indexOf(2.0))
        assertThat(h.insulinScale().value(h.session.insulinIndex)).isEqualTo(2.0)
        assertThat(h.session.startState).isEqualTo(StartState.Applied(WizardMode.INSULIN, 2.0, h.session.insulinIndex, 100))
        assertThat(h.session.autoSeq).isEqualTo(1)
        assertThat(h.startShown()).isTrue()
        assertThat(h.session.settled(mono)).isTrue()
        // the next frames change nothing
        repeat(3) { mono += 16; h.startTick(home()) }
        assertThat(h.session.autoSeq).isEqualTo(1)
        // the carbs tab's start value is not touched by the insulin tab
        assertThat(c.carbsText.value).isEmpty()
        nothingPrepared(c)
        c.close()
    }

    @Test
    fun `the carbs start value goes into the carbs field by the bar's own call, nothing is recorded`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.CARBS)
        mono = 50
        h.startTick(home())
        assertThat(c.carbsText.value).isEqualTo("20")
        assertThat(c.wiz.state.value.carbs).isEqualTo(20)
        assertThat(h.index()).isEqualTo(20)
        assertThat(h.session.startState).isEqualTo(StartState.Applied(WizardMode.CARBS, 20.0, 20, 50))
        assertThat(h.session.insulinIndex).isEqualTo(0)
        nothingPrepared(c)
        assertThat(closed).isEmpty()
        c.close()
    }

    @Test
    fun `no start value set - nothing happens, no words`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN, SheetBStart())
        assertThat(h.session.startState).isEqualTo(StartState.Spent)
        h.startTick(home())
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.startWhy()).isNull()
        assertThat(h.startShown()).isFalse()
        // only the opening tab's value counts: carbs set, the sheet opens on Insulin
        val i = host(c, WizardMode.INSULIN, SheetBStart(carbsG = 20))
        assertThat(i.session.startState).isEqualTo(StartState.Spent)
        c.close()
    }

    @Test
    fun `deferred until AAPS is ready, dropped after 2 s with words`() = runTest {
        backend.initial = backend.initial.copy(initialized = false)
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        mono = 500
        h.startTick(home())
        assertThat(h.session.startState).isEqualTo(StartState.Due)
        assertThat(h.session.insulinIndex).isEqualTo(0)
        c.wiz.set { it.copy(initialized = true) }
        mono = 2_000
        h.startTick(home())
        assertThat(h.session.startState).isInstanceOf(StartState.Applied::class.java)
        c.close()

        backend.initial = backend.initial.copy(initialized = false)
        val d = flow()
        val late = host(d, WizardMode.CARBS)
        mono = 1_000
        late.startTick(home())
        d.wiz.set { it.copy(initialized = true) }
        mono = 2_001
        late.startTick(home())
        assertThat(late.session.startState).isEqualTo(StartState.Withheld(StartValueRules.Why.Late, withdrawn = false))
        assertThat(d.carbsText.value).isEmpty()
        assertThat(late.startWhy()).isEqualTo(StartValueRules.Why.Late)
        // never later
        mono = 2_100
        late.startTick(home())
        assertThat(d.carbsText.value).isEmpty()
        d.close()
    }

    @Test
    fun `any action before the first frame spends it - Mehr too`() = runTest {
        for (first in listOf<WizardAction>(WizardAction.OpenMehr, WizardAction.Nudge(+1), WizardAction.Exact, WizardAction.Choose(WizardMode.CARBS))) {
            backend.prepared.clear()
            val c = flow()
            val h = host(c, WizardMode.INSULIN)
            h.act(first)
            h.act(WizardAction.BackPage)
            mono = 100
            h.startTick(home())
            assertWithMessage("$first").that(h.session.startState).isEqualTo(StartState.Spent)
            assertWithMessage("$first").that(h.insulinScale().value(h.session.insulinIndex)).isLessThan(1.0)
            c.close()
        }
    }

    @Test
    fun `withheld at the open - 0 with the reason, the low and old glucose in the sheet's own words`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home(lastBolusAt = backend.clock - 12 * 60_000L))
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.session.startState).isEqualTo(StartState.Withheld(StartValueRules.Why.RecentBolus(12), withdrawn = false))
        assertThat(h.startWhy()).isEqualTo(StartValueRules.Why.RecentBolus(12))
        val low = host(c, WizardMode.CARBS)
        low.startTick(home(low = true))
        assertThat(low.startWhy()).isEqualTo(StartValueRules.Why.Low)
        assertThat(low.startWhy()!!.ownWords).isFalse()
        assertThat(c.carbsText.value).isEmpty()
        nothingPrepared(c)
        c.close()
    }

    // ---------------------------------------------------------------- the provenance flag and its withdrawal

    @Test
    fun `the first no takes it back to 0 on both tabs, it never comes back`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        mono = 3_000
        h.startTick(home(iob = 1.20))
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.session.startState).isEqualTo(StartState.Withheld(StartValueRules.Why.Active(1.20), withdrawn = true))
        assertThat(h.session.autoSeq).isEqualTo(2)
        mono = 4_000
        h.startTick(home())
        assertThat(h.session.insulinIndex).isEqualTo(0)
        // the live rules too: falling fast turns the quick amounts off
        val k = host(c, WizardMode.INSULIN)
        mono = 0
        k.startTick(home())
        c.home = c.home.copy(deltaMgdl = -12.0)
        k.startTick(home(delta = -12.0))
        assertThat(k.session.insulinIndex).isEqualTo(0)
        assertThat(k.session.startState).isEqualTo(StartState.Withheld(StartValueRules.Why.Quick(QuickAmountRules.Off.FallingFast), withdrawn = true))
        nothingPrepared(c)
        c.close()

        val d = flow()
        val carbs = host(d, WizardMode.CARBS)
        mono = 0
        carbs.startTick(home())
        assertThat(d.carbsText.value).isEqualTo("20")
        carbs.startTick(home(lastCarbsAt = backend.clock - 60_000L))
        assertThat(d.carbsText.value).isEmpty()
        assertThat(d.wiz.state.value.carbs).isEqualTo(0)
        assertThat(carbs.startWhy()).isEqualTo(StartValueRules.Why.RecentCarbs(1))
        carbs.startTick(home())
        assertThat(d.carbsText.value).isEmpty()
        nothingPrepared(d)
        d.close()
    }

    @Test
    fun `never taken back under the finger - a lift on another value is the user's own`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        val i = h.session.insulinIndex
        h.act(WizardAction.Bar(i + 2, touching = true))
        // dosing review R11-F1: the touch alone changes no value; under the finger the rules pause
        assertThat(h.session.startState).isInstanceOf(StartState.Applied::class.java)
        h.startTick(home(iob = 3.0))
        assertThat(h.session.insulinIndex).isEqualTo(i)
        h.act(WizardAction.Bar(i + 2, touching = false))
        assertThat(h.session.startState).isEqualTo(StartState.Spent)
        h.startTick(home(iob = 3.0))
        // the user's value stays: the rules only ever withdraw an untouched start value
        assertThat(h.session.insulinIndex).isEqualTo(i + 2)
        c.close()
    }

    @Test
    fun `never taken back while AAPS checks or the confirm shows - the next frame on the sheet does (code review F2)`() = runTest {
        backend.gate = kotlinx.coroutines.CompletableDeferred()
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        val i = h.session.insulinIndex
        mono = 2_000
        assertThat(h.review(WizardHandOff.Start(2.0))).isTrue()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Preparing::class.java)
        // AAPS still checks: a "no" (3,00 IE active) changes nothing under the running prepare
        h.startTick(home(iob = 3.0))
        assertThat(h.session.startState).isInstanceOf(StartState.Applied::class.java)
        assertThat(h.session.insulinIndex).isEqualTo(i)
        backend.gate!!.complete(Unit)
        advanceUntilIdle()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Confirm::class.java)
        // on the confirm neither
        h.startTick(home(iob = 3.0))
        assertThat(h.session.startState).isInstanceOf(StartState.Applied::class.java)
        assertThat(h.session.insulinIndex).isEqualTo(i)
        // Abbrechen: back on the sheet, the next frame takes it back to 0 with its reason
        c.cancelConfirm()
        h.startTick(home(iob = 3.0))
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.session.startState).isEqualTo(StartState.Withheld(StartValueRules.Why.Active(3.0), withdrawn = true))
        assertThat(c.committed).isEmpty()
        c.close()
    }

    // ---------------------------------------------------------------- dosing review R11-F1: only a changed value spends it

    @Test
    fun `R11-F1 a touch and lift on the start value keeps it untouched - Own refused, Start goes the quick way`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        mono = 100
        h.startTick(home())
        val applied = h.session.startState as StartState.Applied
        val i = h.session.insulinIndex
        // a sideways move past the touch slop but under the first step: the bar sends the touch and a lift on the same index
        mono = 1_000
        h.act(WizardAction.Bar(i, touching = true))
        h.act(WizardAction.Bar(i, touching = false))
        // the same flag, the same time, no code change (no autoSeq bump), the line still shows
        assertThat(h.session.startState).isEqualTo(applied)
        assertThat(h.session.autoSeq).isEqualTo(1)
        assertThat(h.startShown()).isTrue()
        assertThat(h.session.settled(mono)).isTrue()
        mono = 2_000
        h.startTick(home())
        assertThat(h.review(WizardHandOff.Own(2.0))).isFalse()
        nothingPrepared(c)
        assertThat(h.review(WizardHandOff.Start(2.0))).isTrue()
        advanceUntilIdle()
        assertThat((c.screen.value as FlowScreen.Confirm).intent).isEqualTo(FlowIntent.Quick(2.0))
        c.close()
    }

    @Test
    fun `R11-F1 a flick the lift undoes keeps it untouched - a later no takes it back`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        val i = h.session.insulinIndex
        // the real bar: two quick steps (10 dp, then 7 dp) and a lift within 100 ms undo both (X3)
        val bar = ValueBar(h.insulinScale(), i)
        bar.down(1_000)
        h.act(WizardAction.Bar(bar.index, touching = true))
        bar.drag(10f, 1_010)
        h.act(WizardAction.Bar(bar.index, touching = true))
        bar.drag(7f, 1_030)
        h.act(WizardAction.Bar(bar.index, touching = true))
        assertThat(bar.index).isEqualTo(i + 2)
        val lifted = bar.up(1_060)
        assertThat(lifted).isEqualTo(i)
        h.act(WizardAction.Bar(lifted, touching = false))
        assertThat(h.session.startState).isInstanceOf(StartState.Applied::class.java)
        // 1,50 IE active and falling −6 (both withhold a start value; falling is the first rule): back to 0, never again
        mono = 3_000
        h.startTick(home(iob = 1.5, delta = -6.0))
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.session.startState).isEqualTo(StartState.Withheld(StartValueRules.Why.Falling, withdrawn = true))
        assertThat(h.review(WizardHandOff.Start(2.0))).isFalse()
        nothingPrepared(c)
        c.close()
    }

    @Test
    fun `R11-F1 Genau on the Insulin tab, S4 and back keeps it untouched under its rules`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        val applied = h.session.startState as StartState.Applied
        h.act(WizardAction.Exact)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Own::class.java)
        // on S4 the sheet is not open: no frame changes anything
        h.startTick(home(iob = 1.5))
        assertThat(h.session.startState).isEqualTo(applied)
        c.backToEntry()
        assertThat(h.session.startState).isEqualTo(applied)
        assertThat(h.session.insulinIndex).isEqualTo(applied.index)
        mono = 2_000
        h.startTick(home())
        assertThat(h.review(WizardHandOff.Own(2.0))).isFalse()
        nothingPrepared(c)
        // a "no" takes it back to 0
        h.startTick(home(iob = 1.5))
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.session.startState).isEqualTo(StartState.Withheld(StartValueRules.Why.Active(1.5), withdrawn = true))
        c.close()

        // and Start goes the quick way after S4 and back
        backend.prepared.clear()
        val d = flow()
        val k = host(d, WizardMode.INSULIN)
        mono = 0
        k.startTick(home())
        k.act(WizardAction.Exact)
        d.backToEntry()
        mono = 2_000
        k.startTick(home())
        assertThat(k.review(WizardHandOff.Start(2.0))).isTrue()
        advanceUntilIdle()
        assertThat((d.screen.value as FlowScreen.Confirm).intent).isEqualTo(FlowIntent.Quick(2.0))
        d.close()
    }

    @Test
    fun `R11-F1 on the carbs tab Genau keeps it, the first key makes it the user's own, a step against the wall changes nothing`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.CARBS)
        h.startTick(home())
        val applied = h.session.startState as StartState.Applied
        h.act(WizardAction.Exact)
        assertThat(h.session.page).isEqualTo(SheetBPage.EXACT)
        assertThat(h.session.startState).isEqualTo(applied)
        h.act(WizardAction.BackPage)
        assertThat(h.session.startState).isEqualTo(applied)
        h.act(WizardAction.Exact)
        h.act(WizardAction.Key(KeypadRules.Key.Back))
        assertThat(h.session.startState).isEqualTo(StartState.Spent)
        assertThat(c.carbsText.value).isEqualTo("2")
        c.close()

        // withheld (0 g, its words): − at the wall changes nothing and keeps the words; + is the user's value
        val d = flow()
        val k = host(d, WizardMode.CARBS)
        k.startTick(home(lastCarbsAt = backend.clock - 30 * 60_000L))
        val withheld = k.session.startState
        assertThat(withheld).isEqualTo(StartState.Withheld(StartValueRules.Why.RecentCarbs(30), withdrawn = false))
        k.act(WizardAction.Nudge(-1))
        assertThat(k.session.startState).isEqualTo(withheld)
        k.act(WizardAction.Nudge(+1))
        assertThat(k.session.startState).isEqualTo(StartState.Spent)
        assertThat(d.carbsText.value).isEqualTo("1")
        d.close()
    }

    @Test
    fun `a tab switch starts at 0, never at the other tab's start value`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        h.act(WizardAction.Choose(WizardMode.CARBS))
        assertThat(h.session.mode).isEqualTo(WizardMode.CARBS)
        h.startTick(home())
        assertThat(c.carbsText.value).isEmpty()
        h.act(WizardAction.Choose(WizardMode.INSULIN))
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.session.startState).isEqualTo(StartState.Spent)
        nothingPrepared(c)
        c.close()
    }

    // ---------------------------------------------------------------- the hand-off (R11-4, R11-5)

    @Test
    fun `the untouched insulin start value goes the quick way - the same batch as an own amount, not before the tap lock`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        mono = 100
        h.startTick(home())
        mono = 1_419
        assertThat(h.review(WizardHandOff.Start(2.0))).isFalse()
        nothingPrepared(c)
        // never as an own amount or a quick amount while it is the untouched start value
        mono = 1_421
        assertThat(h.review(WizardHandOff.Own(2.0))).isFalse()
        assertThat(h.review(WizardHandOff.Quick(1.0, 1.0))).isFalse()
        // another amount than the one set
        assertThat(h.review(WizardHandOff.Start(1.5))).isFalse()
        nothingPrepared(c)
        assertThat(h.review(WizardHandOff.Start(2.0))).isTrue()
        advanceUntilIdle()
        val confirm = c.screen.value as FlowScreen.Confirm
        assertThat(confirm.intent).isEqualTo(FlowIntent.Quick(2.0))
        assertThat(confirm.from).isInstanceOf(FlowScreen.Entry::class.java)
        assertThat(backend.prepared.single()).isEqualTo(CalmBatchActions.pump(2.0, 0.05, null, backend.clock))
        c.close()
    }

    @Test
    fun `a start value drawn late waits 800 ms after it showed`() = runTest {
        backend.initial = backend.initial.copy(initialized = false)
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        c.wiz.set { it.copy(initialized = true) }
        mono = 1_000
        h.startTick(home())
        mono = 1_799
        assertThat(h.review(WizardHandOff.Start(2.0))).isFalse()
        nothingPrepared(c)
        mono = 1_800
        assertThat(h.review(WizardHandOff.Start(2.0))).isTrue()
        c.close()
    }

    @Test
    fun `rules that turn no before the next frame refuse the tap - nothing prepared`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        mono = 2_000
        // falling fast arrives with the controller's facts; no frame ran since
        c.home = c.home.copy(deltaMgdl = -15.0)
        assertThat(h.review(WizardHandOff.Start(2.0))).isFalse()
        // a max bolus lowered under it
        c.home = c.home.copy(deltaMgdl = 1.0)
        backend.maxBolusValue = 2.4
        assertThat(h.review(WizardHandOff.Start(2.0))).isFalse()
        nothingPrepared(c)
        c.close()
    }

    @Test
    fun `a moved value is an own amount, a word a quick amount, as always`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        mono = 2_000
        h.act(WizardAction.Nudge(+1))
        val moved = h.insulinScale().value(h.session.insulinIndex)
        assertThat(moved).isWithin(1e-9).of(2.05)
        assertThat(h.review(WizardHandOff.Start(moved))).isFalse()
        assertThat(h.review(WizardHandOff.Own(moved))).isTrue()
        advanceUntilIdle()
        assertThat((c.screen.value as FlowScreen.Confirm).intent).isEqualTo(FlowIntent.Own(2.05, null))
        c.close()

        backend.prepared.clear()
        val d = flow()
        val w = host(d, WizardMode.INSULIN)
        w.startTick(home())
        val word = QuickWords.insulin(d.quickState(), w.insulinScale()).first { it.nominal == 1.0 }
        w.act(WizardAction.QuickWord(word.index))
        assertThat(w.session.startState).isEqualTo(StartState.Spent)
        assertThat(w.review(WizardHandOff.Quick(1.0, word.amount))).isTrue()
        d.close()
    }

    @Test
    fun `the carbs start value - the tap lock and its rules again at the tap, then today's review`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.CARBS)
        mono = 100
        h.startTick(home())
        val shown = c.wiz.state.value.insulinAfterConstraints
        mono = 1_419
        assertThat(h.review(WizardHandOff.Calculator(20, shown))).isFalse()
        nothingPrepared(c)
        mono = 1_421
        assertThat(h.review(WizardHandOff.Calculator(20, shown))).isTrue()
        advanceUntilIdle()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Confirm::class.java)
        c.close()

        val d = flow()
        val k = host(d, WizardMode.CARBS)
        mono = 0
        k.startTick(home())
        mono = 2_000
        // night came between the frame and the tap (the newest frame's facts): refused
        k.startTick(home(hour = 23))
        assertThat(d.carbsText.value).isEmpty()
        assertThat(k.review(WizardHandOff.Calculator(20, d.wiz.state.value.insulinAfterConstraints))).isFalse()
        d.close()
    }

    @Test
    fun `a cancelled confirm keeps the value, the start value is never applied again`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        mono = 2_000
        assertThat(h.review(WizardHandOff.Start(2.0))).isTrue()
        advanceUntilIdle()
        c.cancelConfirm()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Entry::class.java)
        h.startTick(home())
        assertThat(h.session.insulinIndex).isEqualTo(h.insulinScale().indexOf(2.0))
        assertThat(h.session.autoSeq).isEqualTo(1)
        c.close()
    }

    @Test
    fun `a refused confirm keeps the untouched value, nothing is applied again`() = runTest {
        backend.batchAnswer = { ActionProgress.Rejected(FailureReason.NotAllowedForRole, null) }
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        mono = 2_000
        assertThat(h.review(WizardHandOff.Start(2.0))).isTrue()
        advanceUntilIdle()
        // AAPS refused: back on the sheet with its words, the value still the untouched start value
        assertThat((c.screen.value as FlowScreen.Entry).notice).isNotNull()
        repeat(5) { mono += 16; h.startTick(home()) }
        assertThat(h.session.startState).isInstanceOf(StartState.Applied::class.java)
        assertThat(h.session.autoSeq).isEqualTo(1)
        assertThat(c.committed).isEmpty()
        c.close()
    }

    @Test
    fun `taken back, it never comes back - not after S4 (Genau), S1-F, Mehr, Anpassen or a cancelled confirm`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        h.startTick(home())
        mono = 2_000
        h.startTick(home(iob = 1.5))
        assertThat(h.session.startState).isEqualTo(StartState.Withheld(StartValueRules.Why.Active(1.5), withdrawn = true))
        // Mehr and Anpassen, back: still withheld, still 0
        for (a in listOf(WizardAction.OpenMehr, WizardAction.Adjust, WizardAction.Details)) {
            h.act(a)
            h.act(WizardAction.BackPage)
            h.startTick(home())
            assertWithMessage("$a").that(h.session.insulinIndex).isEqualTo(0)
            assertWithMessage("$a").that(h.session.startState).isInstanceOf(StartState.Withheld::class.java)
        }
        // S1-F ("Fingerstich eingeben") and back
        h.act(WizardAction.Fingerstick)
        h.session.fingerstick = false
        h.startTick(home())
        assertThat(h.session.insulinIndex).isEqualTo(0)
        // S4 (Genau on the Insulin tab) and back: still 0, still withheld with its words (R11-F1: Genau changes no value)
        h.act(WizardAction.Exact)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Own::class.java)
        c.backToEntry()
        h.startTick(home())
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(h.session.startState).isEqualTo(StartState.Withheld(StartValueRules.Why.Active(1.5), withdrawn = true))
        // an own amount and a cancelled confirm: back to the user's value, no start value
        h.act(WizardAction.Nudge(+1))
        mono = 3_000
        assertThat(h.review(WizardHandOff.Own(0.05))).isTrue()
        advanceUntilIdle()
        c.cancelConfirm()
        h.startTick(home())
        assertThat(h.insulinScale().value(h.session.insulinIndex)).isWithin(1e-9).of(0.05)
        assertThat(h.session.startState).isEqualTo(StartState.Spent)
        assertThat(c.committed).isEmpty()
        c.close()
    }

    @Test
    fun `on every frame and every state, no prepare without the review tap`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN)
        val homes = listOf(
            home(), home(iob = 0.9), home(hour = 22), home(delta = -4.0), home(bg = 95.0), home(), home(lastCarbsAt = backend.clock - 130 * 60_000L)
        )
        for ((k, f) in (homes + homes + homes).withIndex()) {
            mono = k * 16L
            h.startTick(f)
            assertWithMessage("frame $k").that(backend.prepared).isEmpty()
            assertWithMessage("frame $k").that(c.wiz.prepares).isEqualTo(0)
        }
        // the carbs tab too
        val d = flow()
        val k = host(d, WizardMode.CARBS)
        for ((i, f) in homes.withIndex()) {
            mono = i * 16L
            k.startTick(f)
        }
        nothingPrepared(d)
        c.close()
        d.close()
    }

    @Test
    fun `each start value applied, withheld or taken back is one log line with its reason`() = runTest {
        val c = flow()
        host(c, WizardMode.INSULIN).also { h ->
            h.startTick(home())
            mono = 2_000
            h.startTick(home(iob = 1.2))
        }
        host(c, WizardMode.CARBS).startTick(home(hour = 23))
        assertThat(backend.logs).hasSize(3)
        assertThat(backend.logs[0]).isEqualTo("start value 2.0 U on INSULIN applied")
        assertThat(backend.logs[1]).startsWith("start value 2.0 U on INSULIN taken back: Active")
        assertThat(backend.logs[2]).isEqualTo("start value 20.0 g on CARBS withheld: Night")
        c.close()
    }

    // ---------------------------------------------------------------- R10 hardened (R11-9): only the entry screen counts

    @Test
    fun `sheetOpen needs the entry screen - on the confirm, S4 and S5 the sheet's actions change nothing`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.CARBS)
        assertThat(c.sheetOpen).isTrue()
        assertThat(c.reviewSheetAmount(1.0)).isTrue()
        advanceUntilIdle()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Confirm::class.java)
        assertThat(c.sheetOpen).isFalse()
        assertThat(c.setCarbs(10)).isFalse()
        assertThat(c.reviewStartAmount(1.0)).isFalse()
        val prepares = backend.prepared.size
        h.act(WizardAction.Exact)
        h.act(WizardAction.Key(KeypadRules.Key.Digit(4)))
        h.act(WizardAction.Nudge(+1))
        h.act(WizardAction.Bar(12, touching = true))
        h.act(WizardAction.Bar(12, touching = false))
        h.act(WizardAction.QuickWord(15))
        h.act(WizardAction.Choose(WizardMode.INSULIN))
        h.act(WizardAction.WithoutGlucose)
        h.act(WizardAction.Fingerstick)
        h.act(WizardAction.Pen)
        h.act(WizardAction.Review(WizardHandOff.Own(0.5)))
        h.act(WizardAction.Review(WizardHandOff.Start(1.0)))
        h.startTick(home())
        assertThat(c.carbsText.value).isEmpty()
        assertThat(c.wiz.state.value.carbs).isEqualTo(0)
        assertThat(h.session.mode).isEqualTo(WizardMode.CARBS)
        assertThat(h.session.page).isEqualTo(SheetBPage.MAIN)
        assertThat(h.session.fingerstick).isFalse()
        assertThat(h.session.insulinIndex).isEqualTo(0)
        assertThat(backend.prepared).hasSize(prepares)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Confirm::class.java)
        c.cancelConfirm()
        assertThat(c.sheetOpen).isTrue()
        assertThat(c.setCarbs(10)).isTrue()
        // S4 (own amount) and S5 (pen)
        c.openOwn()
        assertThat(c.sheetOpen).isFalse()
        assertThat(c.setCarbs(30)).isFalse()
        c.backToEntry()
        c.openPen()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Pen::class.java)
        assertThat(c.sheetOpen).isFalse()
        h.act(WizardAction.Key(KeypadRules.Key.Digit(4)))
        assertThat(c.setCarbs(30)).isFalse()
        c.backToEntry()
        assertThat(c.carbsText.value).isEqualTo("10")
        c.close()
    }

    @Test
    fun `the controller refuses a start amount while the quick amounts are off on the controller only (R11-F2)`() = runTest {
        val c = flow()
        // the host is not asked (its rule 4 would refuse first): the controller's own check, defence in depth
        assertThat(c.quickState()).isInstanceOf(QuickAmountRules.State.Offered::class.java)
        // an SMB being delivered
        c.wiz.set { it.copy(smbBeingDelivered = true) }
        assertThat(c.reviewStartAmount(2.0)).isFalse()
        c.wiz.set { it.copy(smbBeingDelivered = false) }
        // falling fast
        c.home = c.home.copy(deltaMgdl = -15.0)
        assertThat(c.reviewStartAmount(2.0)).isFalse()
        nothingPrepared(c)
        // the same amount with the quick amounts offered again: the quick path
        c.home = c.home.copy(deltaMgdl = 1.0)
        assertThat(c.reviewStartAmount(2.0)).isTrue()
        advanceUntilIdle()
        assertThat((c.screen.value as FlowScreen.Confirm).intent).isEqualTo(FlowIntent.Quick(2.0))
        c.close()
    }

    @Test
    fun `Pen-Dosis opens S5 while the calculator is not ready, never on the confirm (code review F1)`() = runTest {
        backend.initial = backend.initial.copy(initialized = false)
        val c = flow()
        val h = host(c, WizardMode.CARBS, SheetBStart())
        assertThat(c.sheetOpen).isFalse()
        assertThat(c.onEntry).isTrue()
        h.act(WizardAction.Pen)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Pen::class.java)
        c.close()

        backend.initial = backend.initial.copy(initialized = true)
        val d = flow()
        val k = host(d, WizardMode.INSULIN, SheetBStart())
        assertThat(d.reviewSheetAmount(1.0)).isTrue()
        advanceUntilIdle()
        assertThat(d.screen.value).isInstanceOf(FlowScreen.Confirm::class.java)
        assertThat(d.onEntry).isFalse()
        k.act(WizardAction.Pen)
        assertThat(d.screen.value).isInstanceOf(FlowScreen.Confirm::class.java)
        d.close()
    }

    @Test
    fun `every insulin hand-off counts only on the entry screen (code review F8), Nur KH always`() = runTest {
        val c = flow()
        val h = host(c, WizardMode.INSULIN, SheetBStart())
        h.act(WizardAction.Nudge(+1))
        // S4 (own amount) is open: the sheet's hand-offs reach nothing
        c.openOwn()
        assertThat(h.review(WizardHandOff.Own(0.05))).isFalse()
        assertThat(h.review(WizardHandOff.Quick(1.0, 1.0))).isFalse()
        assertThat(h.review(WizardHandOff.Calculator(0, 0.5))).isFalse()
        assertThat(backend.prepared).isEmpty()
        assertThat(c.wiz.prepares).isEqualTo(0)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Own::class.java)
        // "Nur KH eintragen" gives no insulin and never waits
        assertThat(h.review(WizardHandOff.CarbsOnly(0))).isTrue()
        assertThat(closed).containsExactly("carbs")
        c.backToEntry()
        assertThat(h.review(WizardHandOff.Own(0.05))).isTrue()
        advanceUntilIdle()
        assertThat((c.screen.value as FlowScreen.Confirm).intent).isEqualTo(FlowIntent.Own(0.05, null))
        c.close()
    }

    @Test
    fun `the opening tab - the setting, the hold the other one, Kohlenhydrate in a low`() {
        assertThat(SheetBOpening.tab(SheetBEntry.TAP, WizardMode.INSULIN)).isEqualTo(WizardMode.INSULIN)
        assertThat(SheetBOpening.tab(SheetBEntry.LONG_PRESS, WizardMode.INSULIN)).isEqualTo(WizardMode.CARBS)
        assertThat(SheetBOpening.tab(SheetBEntry.LONG_PRESS, WizardMode.INSULIN, carbsFirst = true)).isEqualTo(WizardMode.CARBS)
        assertThat(CalmWizardSession(SheetBEntry.TAP, 1, initialMode = WizardMode.INSULIN).mode).isEqualTo(WizardMode.INSULIN)
    }
}
