package app.aaps.kusi.calmhome.nav

import app.aaps.core.data.model.EPS
import app.aaps.core.data.model.RM
import app.aaps.core.data.ue.Action
import app.aaps.core.data.ue.Sources
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.bolus.BatchExecutor
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.protection.ProtectionCheck
import app.aaps.core.interfaces.protection.ProtectionResult
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.interfaces.rx.bus.RxBus
import app.aaps.core.interfaces.rx.events.Event
import app.aaps.core.interfaces.rx.events.EventShowDialog
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.Translator
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.ui.CoreUiStrings
import app.aaps.ui.compose.runningMode.RunningModeManagementViewModel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

/**
 * More → Loop and pump (design §10 step 4, MoreSheetTest's core): every button is the stock RunningModeScreen button,
 * the same (mode, action, minutes) on the same view model, behind the stock protection, and nothing changes before the
 * stock master confirm. The second half drives the **real** stock `RunningModeManagementViewModel` (mocked
 * collaborators, as its own test does).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LoopPumpTest {

    // ---------------------------------------------------------------- the stock arguments

    @Test
    fun `the commands are the stock screen's buttons`() {
        assertThat(LoopPump.PAUSE_1H).isEqualTo(RunningModeCommand(RM.Mode.SUSPENDED_BY_USER, Action.SUSPEND, 60))
        assertThat(LoopPump.RESUME).isEqualTo(RunningModeCommand(RM.Mode.RESUME, Action.RESUME, 0))
        assertThat(LoopPump.RECONNECT).isEqualTo(RunningModeCommand(RM.Mode.RESUME, Action.RECONNECT, 0))
        assertThat(LoopPump.disconnect(30)).isEqualTo(RunningModeCommand(RM.Mode.DISCONNECTED_PUMP, Action.DISCONNECT, 30))
    }

    @Test
    fun `disconnect durations - 15 and 30 min only where the pump allows them`() {
        assertThat(LoopPump.disconnectMinutes(step15mAllowed = false, step30mAllowed = false)).containsExactly(60, 120, 180).inOrder()
        assertThat(LoopPump.disconnectMinutes(step15mAllowed = false, step30mAllowed = true)).containsExactly(30, 60, 120, 180).inOrder()
        assertThat(LoopPump.disconnectMinutes(step15mAllowed = true, step30mAllowed = true)).containsExactly(15, 30, 60, 120, 180).inOrder()
    }

    @Test
    fun `the offer follows the stock allowedNextModes rules`() {
        val closed = LoopPump.offer(RM.Mode.CLOSED_LOOP, "Closed loop", listOf(RM.Mode.SUSPENDED_BY_USER, RM.Mode.DISCONNECTED_PUMP, RM.Mode.OPEN_LOOP), false, true, loading = false)
        assertThat(closed.pause1h).isEqualTo(LoopPump.PAUSE_1H)
        assertThat(closed.resume).isNull()
        assertThat(closed.disconnect.map { it.minutes }).containsExactly(30, 60, 120, 180).inOrder()
        assertThat(closed.reconnect).isNull()
        assertThat(closed.currentModeText).isEqualTo("Closed loop")

        val paused = LoopPump.offer(RM.Mode.SUSPENDED_BY_USER, "Paused", listOf(RM.Mode.RESUME, RM.Mode.SUSPENDED_BY_USER), false, false, loading = false)
        assertThat(paused.resume).isEqualTo(LoopPump.RESUME)
        // finding (b): while paused, "Pause loop 1 h" is not offered as a silent replacement of the running pause
        assertThat(paused.pause1h).isNull()
        assertThat(paused.disconnect).isEmpty()

        val disconnected = LoopPump.offer(RM.Mode.DISCONNECTED_PUMP, "Disconnected", listOf(RM.Mode.RESUME), false, false, loading = false)
        assertThat(disconnected.reconnect).isEqualTo(LoopPump.RECONNECT)
        assertThat(disconnected.resume).isNull()
        assertThat(disconnected.pause1h).isNull()

        // RESUME allowed while not paused / disconnected offers neither (stock: isSuspended / isDisconnected)
        val other = LoopPump.offer(RM.Mode.CLOSED_LOOP, "", listOf(RM.Mode.RESUME), false, false, loading = false)
        assertThat(other.resume).isNull()
        assertThat(other.reconnect).isNull()

        // pump-forced suspend: nothing allowed, nothing offered
        val forced = LoopPump.offer(RM.Mode.SUSPENDED_BY_PUMP, "", emptyList(), true, true, loading = false)
        assertThat(listOf(forced.pause1h, forced.resume, forced.reconnect)).containsExactly(null, null, null)
        assertThat(forced.disconnect).isEmpty()

        val loading = LoopPump.offer(RM.Mode.CLOSED_LOOP, "", listOf(RM.Mode.SUSPENDED_BY_USER), false, false, loading = true)
        assertThat(loading.loading).isTrue()
        assertThat(loading.pause1h).isNull()
    }

    @Test
    fun `the protection is the stock running-mode screen's`() {
        assertThat(LoopPump.PROTECTION).isEqualTo(ProtectionCheck.Protection.BOLUS)
    }

    @Test
    fun `run asks the protection first and executes only when granted`() {
        val executed = mutableListOf<Triple<RM.Mode, Action, Int>>()
        val asked = mutableListOf<ProtectionCheck.Protection>()
        fun run(result: ProtectionResult, protection: ProtectionCheck.Protection = LoopPump.PROTECTION) = LoopPump.run(
            LoopPump.PAUSE_1H, protection, { p, cb -> asked += p; cb(result) }, { m, a, n -> executed += Triple(m, a, n) }
        )
        run(ProtectionResult.DENIED)
        run(ProtectionResult.CANCELLED)
        assertThat(executed).isEmpty()
        run(ProtectionResult.GRANTED)
        assertThat(executed).containsExactly(Triple(RM.Mode.SUSPENDED_BY_USER, Action.SUSPEND, 60))
        assertThat(asked).containsExactly(ProtectionCheck.Protection.BOLUS, ProtectionCheck.Protection.BOLUS, ProtectionCheck.Protection.BOLUS)
        // no protection set up: straight away, nothing asked
        run(ProtectionResult.DENIED, ProtectionCheck.Protection.NONE)
        assertThat(executed).hasSize(2)
        assertThat(asked).hasSize(3)
    }

    // ---------------------------------------------------------------- through the real stock view model

    @Mock private lateinit var loop: Loop
    @Mock private lateinit var activePlugin: ActivePlugin
    @Mock private lateinit var profileFunction: ProfileFunction
    @Mock private lateinit var translator: Translator
    @Mock private lateinit var preferences: Preferences
    @Mock private lateinit var persistenceLayer: PersistenceLayer
    @Mock private lateinit var aapsLogger: AAPSLogger
    @Mock private lateinit var rxBus: RxBus
    @Mock private lateinit var rh: ResourceHelper
    @Mock private lateinit var dateUtil: DateUtil
    @Mock private lateinit var config: Config
    @Mock private lateinit var batchExecutor: BatchExecutor

    private lateinit var vm: RunningModeManagementViewModel

    @BeforeEach
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        Dispatchers.setMain(UnconfinedTestDispatcher())
        whenever(persistenceLayer.observeChanges(RM::class)).thenReturn(emptyFlow())
        whenever(persistenceLayer.observeChanges(EPS::class)).thenReturn(emptyFlow())
        whenever(rh.gs(CoreUiStrings.running_mode)).thenReturn("Running mode")
        vm = RunningModeManagementViewModel(
            loop, activePlugin, profileFunction, translator, preferences, persistenceLayer, aapsLogger,
            rxBus, rh, dateUtil, config, batchExecutor, CoroutineScope(UnconfinedTestDispatcher())
        )
        // the view model's own start (loadState on bare mocks) may post a snackbar; only what Calm home starts counts
        clearInvocations(rxBus, batchExecutor)
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun runOnVm(cmd: RunningModeCommand, result: ProtectionResult) =
        LoopPump.run(cmd, LoopPump.PROTECTION, { _, cb -> cb(result) }, vm::executeAction)

    private fun okCancel(): EventShowDialog.OkCancel {
        val events = argumentCaptor<Event>()
        verify(rxBus, times(1)).send(events.capture())
        return events.allValues.filterIsInstance<EventShowDialog.OkCancel>().single()
    }

    @Test
    fun `Pause loop 1 h prepares exactly the stock batch and waits for the stock master confirm`() = runBlocking {
        whenever(batchExecutor.prepare(any(), any(), any())).thenReturn(ActionProgress.Prepared(id = 7))
        whenever(batchExecutor.commit(any(), any(), any(), any())).thenReturn(ActionProgress.Applied)
        runOnVm(LoopPump.PAUSE_1H, ProtectionResult.GRANTED)

        verify(batchExecutor).prepare(eq(listOf(BatchAction.RunningMode(RM.Mode.SUSPENDED_BY_USER, 60))), eq(Sources.LoopDialog), eq("Running mode"))
        val dialog = okCancel()
        assertThat(dialog.title).isEqualTo("Running mode")
        // nothing is committed before OK
        verify(batchExecutor, never()).commit(any(), any(), any(), any())
        dialog.onOk()
        verify(batchExecutor, times(1)).commit(eq(7L), eq(Sources.LoopDialog), eq("Running mode"), any())
    }

    @Test
    fun `Disconnect prepares the stock batch with the chosen duration, Cancel commits nothing`() = runBlocking {
        whenever(batchExecutor.prepare(any(), any(), any())).thenReturn(ActionProgress.Prepared(id = 9))
        runOnVm(LoopPump.disconnect(120), ProtectionResult.GRANTED)

        verify(batchExecutor).prepare(eq(listOf(BatchAction.RunningMode(RM.Mode.DISCONNECTED_PUMP, 120))), eq(Sources.LoopDialog), eq("Running mode"))
        val dialog = okCancel()
        dialog.onCancel?.invoke()
        verify(batchExecutor, never()).commit(any(), any(), any(), any())
    }

    @Test
    fun `Resume and Reconnect prepare the stock RESUME batch`() = runBlocking {
        whenever(batchExecutor.prepare(any(), any(), any())).thenReturn(ActionProgress.Prepared(id = 3))
        runOnVm(LoopPump.RESUME, ProtectionResult.GRANTED)
        runOnVm(LoopPump.RECONNECT, ProtectionResult.GRANTED)
        verify(batchExecutor, times(2)).prepare(eq(listOf(BatchAction.RunningMode(RM.Mode.RESUME, 0))), eq(Sources.LoopDialog), eq("Running mode"))
    }

    @Test
    fun `denied protection reaches neither the batch executor nor the confirm`() {
        runOnVm(LoopPump.PAUSE_1H, ProtectionResult.DENIED)
        runOnVm(LoopPump.disconnect(60), ProtectionResult.CANCELLED)
        verifyNoInteractions(batchExecutor)
        verify(rxBus, never()).send(any())
    }
}
