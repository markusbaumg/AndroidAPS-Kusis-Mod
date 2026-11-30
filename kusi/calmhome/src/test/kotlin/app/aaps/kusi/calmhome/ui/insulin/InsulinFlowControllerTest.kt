package app.aaps.kusi.calmhome.ui.insulin

import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.clientcontrol.FailureReason
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.insulin.ConfirmFrame
import app.aaps.kusi.calmhome.model.insulin.FlowHomeEvents
import app.aaps.kusi.calmhome.model.insulin.FlowIntent
import app.aaps.kusi.calmhome.model.insulin.FlowNotice
import app.aaps.kusi.calmhome.model.insulin.FlowScreen
import app.aaps.kusi.calmhome.model.insulin.GlucoseSource
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel
import app.aaps.kusi.calmhome.model.insulin.KeypadRules
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

/**
 * ENGINEERING_PLAN §4.2 and §8.3: the flow's state machine against a synthetic AAPS. Every exit discards the shown id
 * exactly once; a late prepare is discarded; the hold commits once and never again; a record-only is never pumped;
 * the amount sent is the amount confirmed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InsulinFlowControllerTest {

    private companion object {

        /** mg/dL per mmol/L, as AAPS converts */
        const val MMOL = app.aaps.core.data.configuration.Constants.MMOLL_TO_MGDL
    }

    private val backend = FakeInsulinFlowBackend()
    private var mono = 0L

    private fun TestScope.flow(home: InsulinFlowController.Home = InsulinFlowController.Home(deltaMgdl = 1.0, bgMgdl = 133.0, bgTimestamp = backend.clock - 120_000L)) =
        InsulinFlowController(backend, this, UnconfinedTestDispatcher(testScheduler)) { mono }.also { it.home = home }

    private val InsulinFlowController.wiz get() = wizard as FakeWizard
    private val InsulinFlowController.confirm get() = screen.value as FlowScreen.Confirm

    private fun InsulinFlowController.carbs(text: String) = text.forEach { keyCarbs(KeypadRules.Key.Digit(it.digitToInt())) }
    private fun InsulinFlowController.own(text: String) = text.forEach { if (it == ',') keyOwn(KeypadRules.Key.Sep) else keyOwn(KeypadRules.Key.Digit(it.digitToInt())) }
    private fun InsulinFlowController.pen(text: String) = text.forEach { if (it == ',') keyPen(KeypadRules.Key.Sep) else keyPen(KeypadRules.Key.Digit(it.digitToInt())) }
    private fun InsulinFlowController.quickPill(nominal: Double) =
        (quickState() as QuickAmountRules.State.Offered).pills.first { it.nominal == nominal }

    /** A complete hold as the gesture reports it: as many holds as the confirm asks for */
    private fun InsulinFlowController.hold() = holdDone((screen.value as? FlowScreen.Confirm)?.holdsRequired ?: 1)
    private fun InsulinFlowController.fs(text: String) =
        text.forEach { if (it == ',') keyFingerstick(KeypadRules.Key.Sep) else keyFingerstick(KeypadRules.Key.Digit(it.digitToInt())) }

    /** Calm home in a low: the availability stays Normal (InsulinRules leaves the low out), the master's snapshot is low */
    private fun lowHome(bg: Double = 60.0, delta: Double = 1.0) = InsulinFlowController.Home(
        deltaMgdl = delta, bgMgdl = bg, bgTimestamp = backend.clock - 120_000L
    ).also {
        backend.snapshot = InsulinFlowBackend.HoldSnapshot(
            app.aaps.kusi.widget.WidgetLogic.BolusInput(
                aps = true, appInitialized = true, pumpInitialized = true, suspended = false, bolusInQueue = false, bgMgdl = bg,
                bgTimestamp = backend.lastBg, now = backend.clock, lastBolusAt = backend.newestBolus?.second
            ),
            backend.newestBolus
        )
    }

    // ---------------------------------------------------------------- the calculator path

    @Test
    fun `a meal goes through the stock calculator prepare, the confirm shows the master's offer`() = runTest {
        val c = flow()
        c.carbs("45")
        assertThat(c.wiz.state.value.carbs).isEqualTo(45)
        val p = c.primary()
        assertThat(p).isInstanceOf(InsulinFlowModel.Primary.Review::class.java)
        c.review()
        advanceUntilIdle()
        val s = c.confirm
        assertThat(s.intent).isEqualTo(FlowIntent.Wizard(GlucoseSource.SENSOR, c.wiz.state.value.insulinAfterConstraints, 45, bgMgdl = 7.4 * MMOL))
        assertThat(s.prepared.offeredInsulin).isEqualTo(c.wiz.state.value.insulinAfterConstraints)
        assertThat(s.frame).isInstanceOf(ConfirmFrame.Result.Pump::class.java)
        assertThat(c.wiz.prepares).isEqualTo(1)
        c.close()
    }

    @Test
    fun `carbs above max are never sent to the view model, nothing is clamped silently`() = runTest {
        val c = flow()
        c.carbs("150")
        assertThat(c.carbsText.value).isEqualTo("150")
        assertThat(c.wiz.state.value.carbs).isEqualTo(15)
        assertThat(c.primary()).isEqualTo(InsulinFlowModel.Primary.CarbsAboveMax(150, 120))
        c.review()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Entry::class.java)
        c.close()
    }

    @Test
    fun `the advisor - nothing preselected, the choice reaches the stock commit`() = runTest {
        val c = flow()
        c.wiz.advisor = true
        c.carbs("30")
        c.review()
        advanceUntilIdle()
        assertThat(c.confirm.advisorPending).isTrue()
        c.hold()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Confirm::class.java)
        c.pickAdvisor(true)
        val id = c.confirm.prepared.id
        c.hold()
        advanceUntilIdle()
        assertThat(c.wiz.committed).containsExactly(id to true)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Outcome::class.java)
    }

    // ---------------------------------------------------------------- quick, own, pen

    @Test
    fun `a quick pill prepares a FIXED pump batch, never a one-tap dose`() = runTest {
        val c = flow()
        c.quick(c.quickPill(0.5))
        advanceUntilIdle()
        val bolus = backend.prepared.single().single() as BatchAction.Bolus
        assertThat(bolus.insulin).isEqualTo(0.5)
        assertThat(bolus.recordOnly).isFalse()
        assertThat(backend.committedBatch).isEmpty()
        assertThat(c.confirm.intent).isEqualTo(FlowIntent.Quick(0.5))
        c.close()
    }

    @Test
    fun `quick pills are off while carbs are typed or glucose falls fast`() = runTest {
        val c = flow()
        c.carbs("10")
        assertThat(c.quickState()).isEqualTo(QuickAmountRules.State.Disabled(QuickAmountRules.Off.CarbsTyped))
        val d = flow(InsulinFlowController.Home(deltaMgdl = -12.0, bgMgdl = 133.0, bgTimestamp = backend.clock))
        assertThat(d.quickState()).isEqualTo(QuickAmountRules.State.Disabled(QuickAmountRules.Off.FallingFast))
        c.close(); d.close()
    }

    @Test
    fun `own amount is floored to the step, the eating soon target only when picked`() = runTest {
        val c = flow()
        c.openOwn()
        c.own("1,27")
        assertThat(c.ownFloored()).isWithin(1e-9).of(1.25)
        c.reviewOwn()
        advanceUntilIdle()
        assertThat(backend.prepared.single().single()).isInstanceOf(BatchAction.Bolus::class.java)
        c.cancelConfirm()
        c.ownEatingSoon.value = true
        c.reviewOwn()
        advanceUntilIdle()
        assertThat(backend.prepared[1].first()).isInstanceOf(BatchAction.TempTarget::class.java)
        c.close()
    }

    @Test
    fun `own amount above max bolus cannot be reviewed`() = runTest {
        val c = flow()
        c.openOwn()
        c.own("7")
        assertThat(c.ownAboveMax()).isTrue()
        assertThat(c.ownReviewEnabled()).isFalse()
        c.reviewOwn()
        assertThat(backend.prepared).isEmpty()
        c.close()
    }

    @Test
    fun `a pen dose is recorded only, as typed, at the chosen time`() = runTest {
        val c = flow()
        c.openPen()
        advanceUntilIdle()
        assertThat(c.penText.value).isEmpty()
        c.pen("4")
        c.penOffsetMin.value = 30
        c.reviewPen()
        advanceUntilIdle()
        val b = backend.prepared.single().single() as BatchAction.Bolus
        assertThat(b.recordOnly).isTrue()
        assertThat(b.insulin).isEqualTo(4.0)
        assertThat(b.timestamp).isEqualTo(backend.clock - 30 * 60_000L)
        assertThat(c.confirm.frame).isEqualTo(ConfirmFrame.Result.Pen(1))
        c.hold()
        advanceUntilIdle()
        assertThat(backend.committedBatch).containsExactly(c.committed.single())
        // a pen dose 30 min ago keeps the stock bolus reminder (only an offset of 0 removes it)
        assertThat(backend.reminderRemoved).isEqualTo(0)
    }

    @Test
    fun `a pen dose above max bolus needs two holds, above the hard limit it is refused`() = runTest {
        val c = flow()
        c.openPen()
        c.pen("8")
        c.reviewPen()
        advanceUntilIdle()
        assertThat(c.confirm.holdsRequired).isEqualTo(2)
        c.cancelConfirm()
        c.penText.value = ""
        c.pen("18")
        assertThat(c.penReviewEnabled()).isFalse()
        c.reviewPen()
        assertThat(backend.prepared).hasSize(1)
        c.close()
    }

    // ---------------------------------------------------------------- frame follows the action

    @Test
    fun `a pump request that comes back record only is refused and discarded`() = runTest {
        backend.batchAnswer = { a ->
            val b = a.filterIsInstance<BatchAction.Bolus>().single()
            ActionProgress.Prepared(id = 55, lines = backend.linesFor(b.insulin, 0, true), offeredInsulin = b.insulin, recordOnly = true)
        }
        val c = flow()
        c.quick(c.quickPill(1.0))
        advanceUntilIdle()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Entry(notice = FlowNotice.CannotDeliver))
        assertThat(backend.discardedBatch).containsExactly(55L)
        c.close()
        assertThat(backend.discardedBatch).containsExactly(55L)
    }

    @Test
    fun `a pen request that comes back as a pump bolus is refused, never committed`() = runTest {
        backend.batchAnswer = { ActionProgress.Prepared(id = 56, lines = backend.linesFor(4.0, 0, false), offeredInsulin = 4.0, recordOnly = false) }
        val c = flow()
        c.openPen()
        c.pen("4")
        c.reviewPen()
        advanceUntilIdle()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Pen(FlowNotice.Mismatch))
        assertThat(backend.discardedBatch).containsExactly(56L)
        c.hold()
        assertThat(backend.committedBatch).isEmpty()
    }

    @Test
    fun `big number and BOLUS line differ - refused`() = runTest {
        backend.batchAnswer = { ActionProgress.Prepared(id = 57, lines = backend.linesFor(0.45, 0, false), offeredInsulin = 0.5, recordOnly = false) }
        val c = flow()
        c.quick(c.quickPill(0.5))
        advanceUntilIdle()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Entry(notice = FlowNotice.LinesDiffer))
        assertThat(backend.discardedBatch).containsExactly(57L)
    }

    @Test
    fun `a refused prepare shows the master's words`() = runTest {
        backend.batchAnswer = { ActionProgress.Rejected(FailureReason.NotAllowedForRole, null) }
        val c = flow()
        c.quick(c.quickPill(0.5))
        advanceUntilIdle()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Entry(notice = FlowNotice.Refused(null, FailureReason.NotAllowedForRole)))
        c.close()
    }

    // ---------------------------------------------------------------- exits discard

    private fun TestScope.atConfirm(): Pair<InsulinFlowController, Long> {
        val c = flow()
        c.quick(c.quickPill(0.5))
        advanceUntilIdle()
        return c to c.confirm.prepared.id
    }

    @Test
    fun `every exit discards the shown id exactly once`() = runTest {
        val exits: List<Pair<String, (InsulinFlowController) -> Unit>> = listOf(
            "cancel" to { c -> c.cancelConfirm() },
            "close (back, scrim, swipe, screen off, urgent, dispose)" to { c -> c.close() },
            "expiry" to { c -> c.expire() },
            "lock view" to { c -> c.apply(FlowHomeEvents.Action.LOCK_VIEW, InsulinLock.POD_FAULT) },
            "back to entry" to { c -> c.apply(FlowHomeEvents.Action.BACK_TO_ENTRY, null) },
            "to fingerstick" to { c -> c.apply(FlowHomeEvents.Action.TO_FINGERSTICK, null) },
            "pen dose opened over it" to { c -> c.penFromLock() }
        )
        exits.forEach { (name, exit) ->
            backend.discardedBatch.clear()
            val (c, id) = atConfirm()
            exit(c)
            c.close()
            c.close()
            assertWithMessage(name).that(backend.discardedBatch).containsExactly(id)
            assertWithMessage(name).that(backend.committedBatch).isEmpty()
        }
    }

    @Test
    fun `the expiry says so on the entry`() = runTest {
        val (c, _) = atConfirm()
        c.expire()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Entry(notice = FlowNotice.Expired))
    }

    @Test
    fun `a prepare that arrives after the flow closed is discarded at once`() = runTest {
        backend.gate = CompletableDeferred()
        val c = flow()
        c.quick(c.quickPill(0.5))
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Preparing::class.java)
        c.close()
        backend.gate!!.complete(Unit)
        advanceUntilIdle()
        assertThat(backend.discardedBatch).hasSize(1)
        assertThat(c.pendingId).isNull()
    }

    @Test
    fun `a prepare that arrives after Back is discarded too`() = runTest {
        backend.gate = CompletableDeferred()
        val c = flow()
        c.openOwn()
        c.own("1")
        c.reviewOwn()
        c.apply(FlowHomeEvents.Action.LOCK_VIEW, InsulinLock.BOLUS_RUNNING)
        backend.gate!!.complete(Unit)
        advanceUntilIdle()
        assertThat(backend.discardedBatch).hasSize(1)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.LockView::class.java)
        c.close()
    }

    // ---------------------------------------------------------------- the hold

    @Test
    fun `the hold commits the shown id once, nothing re-arms, a later exit discards nothing`() = runTest {
        val (c, id) = atConfirm()
        c.hold()
        c.hold()
        advanceUntilIdle()
        assertThat(backend.committedBatch).containsExactly(id)
        assertThat((c.screen.value as FlowScreen.Outcome).result).isEqualTo(ActionProgress.Applied)
        c.hold()
        c.close()
        advanceUntilIdle()
        assertThat(backend.committedBatch).containsExactly(id)
        assertThat(backend.discardedBatch).isEmpty()
        assertThat(backend.reminderRemoved).isEqualTo(1)
    }

    @Test
    fun `a lock at the end of the hold refuses and discards`() = runTest {
        val (c, id) = atConfirm()
        c.home = c.home.copy(insulin = InsulinAvailability.Locked(InsulinLock.POD_FAULT))
        c.hold()
        advanceUntilIdle()
        assertThat(c.screen.value).isEqualTo(FlowScreen.LockView(InsulinLock.POD_FAULT, 0, FlowNotice.NotGiven(InsulinLock.POD_FAULT)))
        assertThat(backend.discardedBatch).containsExactly(id)
        assertThat(backend.committedBatch).isEmpty()
    }

    @Test
    fun `a bolus given meanwhile refuses at the end of the hold`() = runTest {
        val (c, id) = atConfirm()
        backend.newestBolus = 9L to backend.clock - 5 * 60_000L
        c.hold()
        advanceUntilIdle()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Entry(notice = FlowNotice.BolusMeanwhile))
        assertThat(backend.discardedBatch).containsExactly(id)
    }

    @Test
    fun `old glucose at the end of a sensor-based hold refuses, back to the fingerstick`() = runTest {
        val (c, id) = atConfirm()
        backend.lastBg = backend.clock - 10 * 60_000L
        c.hold()
        advanceUntilIdle()
        assertThat((c.screen.value as FlowScreen.Entry).notice).isInstanceOf(FlowNotice.GlucoseOldNow::class.java)
        assertThat(backend.discardedBatch).containsExactly(id)
    }

    @Test
    fun `falling fast at the end of a quick hold refuses`() = runTest {
        val (c, _) = atConfirm()
        c.home = c.home.copy(deltaMgdl = -11.0)
        c.hold()
        advanceUntilIdle()
        assertThat(backend.committedBatch).isEmpty()
        assertThat((c.screen.value as FlowScreen.Entry).notice).isEqualTo(FlowNotice.QuickOff(QuickAmountRules.Off.FallingFast))
    }

    @Test
    fun `no snapshot on the master - refused, never committed blind`() = runTest {
        val (c, id) = atConfirm()
        backend.snapshotFails = true
        c.hold()
        advanceUntilIdle()
        assertThat(backend.committedBatch).isEmpty()
        assertThat(backend.discardedBatch).containsExactly(id)
    }

    @Test
    fun `a dialogs-only reason that came up while open refuses at the end`() = runTest {
        val c = flow()
        c.openOwn()
        c.own("1")
        c.reviewOwn()
        advanceUntilIdle()
        val id = c.confirm.prepared.id
        c.home = c.home.copy(insulin = InsulinAvailability.DialogsOnly(DialogsOnlyReason.PUMP_NOT_REACHED))
        c.hold()
        advanceUntilIdle()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Own(FlowNotice.Changed(DialogsOnlyReason.PUMP_NOT_REACHED)))
        assertThat(backend.discardedBatch).containsExactly(id)
    }

    // ---------------------------------------------------------------- open, close, reopen

    @Test
    fun `every open gets a fresh calculator at 0 g, closing clears it`() = runTest {
        val a = flow()
        a.carbs("45")
        a.close()
        val b = flow()
        assertThat(backend.wizards).hasSize(2)
        assertThat(backend.wizards[0].closed).isTrue()
        assertThat(b.wiz.state.value.carbs).isEqualTo(0)
        assertThat(b.carbsText.value).isEmpty()
        b.close()
    }

    // ---------------------------------------------------------------- fingerstick (F1, F2)

    @Test
    fun `F1 - an mmol fingerstick is typed whole, the calculator gets it only when it is handed over`() = runTest {
        val c = flow(InsulinFlowController.Home(needsFingerstick = true, mmol = true, deltaMgdl = 1.0))
        assertThat(c.needsFingerstickNow()).isTrue()
        assertThat(c.primary()).isEqualTo(InsulinFlowModel.Primary.FingerstickFirst)
        // "8" is a valid glucose, but S1-F, its field and its "," stay: nothing reaches the calculator yet
        c.fs("8")
        assertThat(c.needsFingerstickNow()).isTrue()
        assertThat(c.wiz.state.value.bgEdited).isFalse()
        c.fs(",4")
        assertThat(c.fingerstickText.value).isEqualTo("8,4")
        assertThat(c.primary()).isInstanceOf(InsulinFlowModel.Primary.UseFingerstick::class.java)
        assertThat(c.glucoseSource()).isEqualTo(GlucoseSource.SENSOR)
        c.useFingerstick()
        assertThat(c.wiz.state.value.bg).isEqualTo(8.4)
        assertThat(c.needsFingerstickNow()).isFalse()
        assertThat(c.glucoseSource()).isEqualTo(GlucoseSource.FINGERSTICK)
        c.carbs("20")
        c.review()
        advanceUntilIdle()
        assertThat((c.confirm.intent as FlowIntent.Wizard).glucose).isEqualTo(GlucoseSource.FINGERSTICK)
        c.close()
    }

    @Test
    fun `F1 - 12,4 is not cut to 12, a tap on Carbs hands it over too`() = runTest {
        val c = flow(InsulinFlowController.Home(needsFingerstick = true, mmol = true, deltaMgdl = 1.0))
        c.fs("12,4")
        assertThat(c.fingerstickText.value).isEqualTo("12,4")
        assertThat(c.wiz.state.value.bgEdited).isFalse()
        c.focusCarbs()
        assertThat(c.wiz.state.value.bg).isEqualTo(12.4)
        assertThat(c.fingerstickFocused.value).isFalse()
        assertThat(c.glucoseSource()).isEqualTo(GlucoseSource.FINGERSTICK)
        c.close()
    }

    @Test
    fun `F1 - a key after the hand-over takes it back, deleting to empty never leaves a value behind`() = runTest {
        val c = flow(InsulinFlowController.Home(needsFingerstick = true, mmol = true, deltaMgdl = 1.0))
        c.fs("8,4")
        c.useFingerstick()
        assertThat(c.glucoseSource()).isEqualTo(GlucoseSource.FINGERSTICK)
        c.focusFingerstick()
        c.keyFingerstick(KeypadRules.Key.Clear)
        assertThat(c.fingerstickText.value).isEmpty()
        // the view model still holds 8,4, the field is empty: S1-F again, never a review on a value the field does not show
        assertThat(c.needsFingerstickNow()).isTrue()
        assertThat(c.glucoseSource()).isEqualTo(GlucoseSource.SENSOR)
        assertThat(c.primary()).isEqualTo(InsulinFlowModel.Primary.FingerstickFirst)
        c.carbs("20")
        c.review()
        advanceUntilIdle()
        assertThat(c.wiz.prepares).isEqualTo(0)
        c.close()
    }

    @Test
    fun `F2 - a calculator without its own glucose asks for a fingerstick, never sends 'sensor'`() = runTest {
        backend.initial = backend.initial.copy(hasBgData = false, bg = 0.0)
        val c = flow()
        assertThat(c.needsFingerstickNow()).isTrue()
        c.carbs("30")
        assertThat(c.primary()).isEqualTo(InsulinFlowModel.Primary.FingerstickFirst)
        c.review()
        advanceUntilIdle()
        assertThat(c.wiz.prepares).isEqualTo(0)
        c.close()
    }

    @Test
    fun `keys before the calculator is ready and while checking are ignored`() = runTest {
        backend.initial = backend.initial.copy(initialized = false)
        val c = flow()
        c.carbs("45")
        assertThat(c.carbsText.value).isEmpty()
        c.wiz.set { it.copy(initialized = true) }
        c.carbs("45")
        assertThat(c.carbsText.value).isEqualTo("45")
        backend.gate = CompletableDeferred()
        c.review()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Preparing::class.java)
        c.carbs("9")
        assertThat(c.carbsText.value).isEqualTo("45")
        backend.gate!!.complete(Unit)
        advanceUntilIdle()
        assertThat(c.confirm.intent).isEqualTo(FlowIntent.Wizard(GlucoseSource.SENSOR, c.wiz.state.value.insulinAfterConstraints, 45, bgMgdl = 7.4 * MMOL))
        c.close()
    }

    // ---------------------------------------------------------------- a low warns, it never locks (owner, 30 Nov 2026)

    @Test
    fun `low - the quick pill is offered and doses through prepare, confirm and hold`() = runTest {
        val c = flow(lowHome())
        val pill = c.quickPill(0.5)
        // never one tap: the pill only prepares
        c.quick(pill)
        advanceUntilIdle()
        assertThat(backend.committedBatch).isEmpty()
        val id = c.confirm.prepared.id
        c.hold()
        advanceUntilIdle()
        assertThat(backend.committedBatch).containsExactly(id)
        assertThat((c.screen.value as FlowScreen.Outcome).result).isEqualTo(ActionProgress.Applied)
    }

    @Test
    fun `low - own amount and the calculator dose through the confirm and the hold`() = runTest {
        val c = flow(lowHome(bg = 50.0))
        c.openOwn()
        c.own("1")
        c.reviewOwn()
        advanceUntilIdle()
        val own = c.confirm.prepared.id
        c.hold()
        advanceUntilIdle()
        assertThat(backend.committedBatch).containsExactly(own)
        c.close()
        // the calculator's own glucose is low too (3,3 mmol/L): it counts it
        backend.initial = backend.initial.copy(bg = 3.3)
        val d = flow(lowHome(bg = 60.0))
        d.carbs("40")
        d.review()
        advanceUntilIdle()
        val wiz = d.confirm.prepared.id
        d.hold()
        advanceUntilIdle()
        assertThat(d.wiz.committed).containsExactly(wiz to false)
    }

    @Test
    fun `low - a low fingerstick is used by the calculator and doses through the hold`() = runTest {
        val c = flow(lowHome(bg = 70.0).copy(needsFingerstick = true, mmol = true))
        c.fs("3,4")
        assertThat(c.primary()).isInstanceOf(InsulinFlowModel.Primary.UseFingerstick::class.java)
        c.useFingerstick()
        assertThat(c.wiz.state.value.bg).isEqualTo(3.4)
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Entry::class.java)
        c.carbs("40")
        c.review()
        advanceUntilIdle()
        assertThat((c.confirm.intent as FlowIntent.Wizard).glucose).isEqualTo(GlucoseSource.FINGERSTICK)
        val id = c.confirm.prepared.id
        c.hold()
        advanceUntilIdle()
        assertThat(c.wiz.committed).containsExactly(id to false)
    }

    @Test
    fun `M1 - a new reading on S1 changes the answer, an edited glucose does not`() = runTest {
        val c = flow()
        c.carbs("45")
        val before = c.wiz.state.value.insulinAfterConstraints
        // the stock followNewReading: the field follows a new reading until it is edited, then recalculates
        c.wiz.newReading(3.8)
        val after = c.wiz.state.value.insulinAfterConstraints
        assertThat(after).isLessThan(before)
        assertThat(c.primary()).isEqualTo(InsulinFlowModel.Primary.Review(after))
        c.review()
        advanceUntilIdle()
        // the confirm knows the glucose the prepare took: the low one
        assertThat((c.confirm.intent as FlowIntent.Wizard).bgMgdl).isWithin(1e-9).of(3.8 * MMOL)
        assertThat(c.confirm.prepared.offeredInsulin).isEqualTo(after)
        c.close()
        // an edited glucose (a fingerstick in the calculator) stays: the new reading changes nothing
        val d = flow(InsulinFlowController.Home(needsFingerstick = true, mmol = true, deltaMgdl = 1.0))
        d.fs("8,4")
        d.useFingerstick()
        d.carbs("45")
        val edited = d.wiz.state.value.insulinAfterConstraints
        d.wiz.newReading(3.8)
        assertThat(d.wiz.state.value.bg).isEqualTo(8.4)
        assertThat(d.wiz.state.value.insulinAfterConstraints).isEqualTo(edited)
        d.review()
        advanceUntilIdle()
        assertThat(d.confirm.intent).isEqualTo(FlowIntent.Wizard(GlucoseSource.FINGERSTICK, edited, 45, bgMgdl = 8.4 * MMOL))
        d.close()
    }

    @Test
    fun `M2 - the Review records the glucose it prepared with, none without glucose`() = runTest {
        val c = flow()
        c.carbs("20")
        c.withoutGlucose()
        c.review()
        advanceUntilIdle()
        assertThat(c.confirm.intent).isEqualTo(FlowIntent.Wizard(GlucoseSource.NONE, c.wiz.state.value.insulinAfterConstraints, 20, bgMgdl = null))
        c.close()
    }

    @Test
    fun `low - a low that comes up while the confirm is open keeps it, the pills still hide while falling fast`() = runTest {
        val (c, id) = atConfirm()
        val action = FlowHomeEvents.decide(c.step(), FlowHomeEvents.Event.Guard(app.aaps.kusi.calmhome.model.SafetyState.URGENT_LOW), false, false, c.calculatorEntry(), c.sensorBased())
        assertThat(action).isEqualTo(FlowHomeEvents.Action.KEEP)
        assertThat(c.apply(action, null)).isFalse()
        assertThat(c.confirm.prepared.id).isEqualTo(id)
        c.close()
        val d = flow(lowHome(delta = -12.0))
        assertThat(d.quickState()).isEqualTo(QuickAmountRules.State.Disabled(QuickAmountRules.Off.FallingFast))
        d.close()
    }

    @Test
    fun `every non-low lock still locks - at the tap, during checking and at the end of the hold`() = runTest {
        InsulinLock.entries.forEach { lock ->
            backend.discardedBatch.clear()
            backend.committedBatch.clear()
            backend.prepared.clear()
            // at the tap (the lock view may not have been drawn yet): nothing is prepared (F7)
            val a = flow()
            a.openOwn()
            a.own("1")
            a.home = a.home.copy(insulin = InsulinAvailability.Locked(lock))
            assertWithMessage("$lock quick").that(a.quickState()).isEqualTo(QuickAmountRules.State.Hidden)
            a.reviewOwn()
            advanceUntilIdle()
            assertWithMessage("$lock tap").that(a.screen.value).isEqualTo(FlowScreen.LockView(lock, 0))
            assertWithMessage("$lock tap").that(backend.prepared).isEmpty()
            a.close()
            // during "Checking …": the result is refused and discarded
            backend.gate = CompletableDeferred()
            val b = flow()
            b.openOwn()
            b.own("1")
            b.reviewOwn()
            b.home = b.home.copy(insulin = InsulinAvailability.Locked(lock))
            backend.gate!!.complete(Unit)
            backend.gate = null
            advanceUntilIdle()
            assertWithMessage("$lock checking").that(b.screen.value).isEqualTo(FlowScreen.LockView(lock, 0, FlowNotice.NotGiven(lock)))
            assertWithMessage("$lock checking").that(backend.discardedBatch).hasSize(1)
            b.close()
            // at the end of the hold
            val (c, id) = atConfirm()
            c.home = c.home.copy(insulin = InsulinAvailability.Locked(lock))
            c.hold()
            advanceUntilIdle()
            assertWithMessage("$lock hold").that(backend.committedBatch).isEmpty()
            assertWithMessage("$lock hold").that(backend.discardedBatch).contains(id)
            c.close()
        }
    }

    // ---------------------------------------------------------------- review findings F3–F9

    @Test
    fun `F3 - a bolus that lands while AAPS checks counts as new at the end of the hold`() = runTest {
        backend.gate = CompletableDeferred()
        val c = flow()
        c.quick(c.quickPill(0.5))
        runCurrent()
        // the newest bolus was read before the master's prepare; one lands meanwhile
        backend.newestBolus = 9L to backend.clock - 5 * 60_000L
        backend.gate!!.complete(Unit)
        advanceUntilIdle()
        val id = c.confirm.prepared.id
        c.hold()
        advanceUntilIdle()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Entry(notice = FlowNotice.BolusMeanwhile))
        assertThat(backend.committedBatch).isEmpty()
        assertThat(backend.discardedBatch).containsExactly(id)
    }

    @Test
    fun `F4 - a dialogs-only reason that comes up while AAPS checks refuses the result`() = runTest {
        backend.gate = CompletableDeferred()
        val c = flow()
        c.openOwn()
        c.own("1")
        c.reviewOwn()
        c.home = c.home.copy(insulin = InsulinAvailability.DialogsOnly(DialogsOnlyReason.LOOP_LATE))
        backend.gate!!.complete(Unit)
        advanceUntilIdle()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Own(FlowNotice.Changed(DialogsOnlyReason.LOOP_LATE)))
        assertThat(backend.discardedBatch).hasSize(1)
        c.close()
    }

    @Test
    fun `F4 - the reason shown at the tap is the one the end check compares with`() = runTest {
        val c = flow(InsulinFlowController.Home(insulin = InsulinAvailability.DialogsOnly(DialogsOnlyReason.LOOP_LATE), deltaMgdl = 1.0, bgMgdl = 133.0, bgTimestamp = backend.clock))
        c.openOwn()
        c.own("1")
        c.reviewOwn()
        advanceUntilIdle()
        assertThat(c.confirm.dialogsAtOpen).isEqualTo(DialogsOnlyReason.LOOP_LATE)
        val id = c.confirm.prepared.id
        c.hold()
        advanceUntilIdle()
        assertThat(backend.committedBatch).containsExactly(id)
    }

    @Test
    fun `F6 - give now, carbs later - the outcome knows the carbs were not recorded`() = runTest {
        val c = flow()
        c.wiz.advisor = true
        c.carbs("30")
        c.review()
        advanceUntilIdle()
        c.pickAdvisor(true)
        c.hold()
        advanceUntilIdle()
        assertThat((c.screen.value as FlowScreen.Outcome).asAdvisor).isTrue()
    }

    @Test
    fun `F8 - the lock view names the newest lock, and leads back when it clears`() = runTest {
        val c = flow()
        c.apply(FlowHomeEvents.Action.LOCK_VIEW, InsulinLock.BOLUS_RUNNING)
        assertThat((c.screen.value as FlowScreen.LockView).lock).isEqualTo(InsulinLock.BOLUS_RUNNING)
        c.apply(FlowHomeEvents.Action.LOCK_VIEW, InsulinLock.WAITING_FOR_POD)
        assertThat((c.screen.value as FlowScreen.LockView).lock).isEqualTo(InsulinLock.WAITING_FOR_POD)
        c.lockCleared()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Entry())
        c.close()
    }

    @Test
    fun `F9 - a pen dose without an insulin configuration is refused in words, nothing prepared`() = runTest {
        backend.penNoInsulin = true
        val c = flow()
        c.openPen()
        c.pen("4")
        c.reviewPen()
        advanceUntilIdle()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Pen(FlowNotice.PenNoInsulin))
        assertThat(backend.prepared).isEmpty()
        c.close()
    }

    @Test
    fun `a pen dose above max bolus is not committed after one hold`() = runTest {
        val c = flow()
        c.openPen()
        c.pen("8")
        c.reviewPen()
        advanceUntilIdle()
        assertThat(c.confirm.holdsRequired).isEqualTo(2)
        c.holdDone(1)
        advanceUntilIdle()
        assertThat(backend.committedBatch).isEmpty()
        assertThat(c.screen.value).isInstanceOf(FlowScreen.Confirm::class.java)
        c.holdDone(2)
        advanceUntilIdle()
        assertThat(backend.committedBatch).hasSize(1)
    }

    @Test
    fun `Back while checking returns to where the request came from, the late result is discarded`() = runTest {
        backend.gate = CompletableDeferred()
        val c = flow()
        c.openOwn()
        c.own("1")
        c.reviewOwn()
        c.cancelPreparing()
        assertThat(c.screen.value).isEqualTo(FlowScreen.Own())
        backend.gate!!.complete(Unit)
        advanceUntilIdle()
        assertThat(backend.discardedBatch).hasSize(1)
        assertThat(c.screen.value).isEqualTo(FlowScreen.Own())
        assertThat(c.pendingId).isNull()
        c.close()
    }
}
