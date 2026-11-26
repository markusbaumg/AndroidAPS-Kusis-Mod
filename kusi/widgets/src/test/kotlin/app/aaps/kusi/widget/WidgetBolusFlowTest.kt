package app.aaps.kusi.widget

import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.BS
import app.aaps.core.data.model.ICfg
import app.aaps.core.data.model.RM
import app.aaps.core.data.ue.Sources
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.automation.Automation
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.bolus.BatchExecutor
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.clientcontrol.FailureReason
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.constraints.Constraint
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.insulin.ConcentrationHelper
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.pump.PumpWithConcentration
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.objects.constraints.ConstraintObject
import app.aaps.shared.tests.TestBase
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

/**
 * The widget quick bolus goes through the 4.x insulin dialog's path only (BatchExecutor prepare / commit / discard with
 * Sources.InsulinDialog), never through CommandQueue.bolus, and the build switch refuses before anything is prepared.
 */
class WidgetBolusFlowTest : TestBase() {

    private val now = 1_700_000_000_000L

    private val config: Config = mock()
    private val constraintChecker: ConstraintsChecker = mock()
    private val commandQueue: CommandQueue = mock()
    private val activePlugin: ActivePlugin = mock()
    private val pump: PumpWithConcentration = mock()
    private val iobCobCalculator: IobCobCalculator = mock()
    private val persistenceLayer: PersistenceLayer = mock()
    private val lastBgData: LastBgData = mock()
    private val loop: Loop = mock()
    private val dateUtil: DateUtil = mock()
    private val batchExecutor: BatchExecutor = mock()
    private val ch: ConcentrationHelper = mock()
    private val automation: Automation = mock()

    private lateinit var flow: WidgetBolusFlow

    @BeforeEach
    fun setup() = runTest {
        whenever(dateUtil.now()).thenReturn(now)
        whenever(ch.bolusStep(any())).thenReturn(0.05)
        whenever(config.APS).thenReturn(true)
        whenever(config.appInitialized).thenReturn(true)
        whenever(activePlugin.activePump).thenReturn(pump)
        whenever(pump.isInitialized()).thenReturn(true)
        whenever(loop.runningMode()).thenReturn(RM.Mode.CLOSED_LOOP)
        whenever(commandQueue.bolusInQueue()).thenReturn(false)
        whenever(lastBgData.lastBg()).thenReturn(InMemoryGlucoseValue(timestamp = now - 60_000L, value = 120.0))
        whenever(constraintChecker.applyBolusConstraints(any())).thenAnswer { it.arguments[0] }
        whenever(iobCobCalculator.calculateIobFromBolus()).thenReturn(IobTotal(now, iob = 1.2))
        whenever(iobCobCalculator.calculateIobFromTempBasalsIncludingConvertedExtended()).thenReturn(IobTotal(now, basaliob = 0.3))
        whenever(persistenceLayer.getNewestBolusOfType(BS.Type.NORMAL)).thenReturn(null)
        flow = WidgetBolusFlow(
            config, constraintChecker, commandQueue, activePlugin, iobCobCalculator, persistenceLayer, lastBgData, loop,
            dateUtil, batchExecutor, ch, automation, aapsLogger
        )
    }

    private fun bolus(insulin: Double) = BatchAction.Bolus(
        insulin = insulin, carbs = 0, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0,
        recordOnly = false, notes = "Widget", timestamp = now, iCfg = null
    )

    @Test
    fun `the build ships with the quick bolus switched off`() {
        assertThat(KusiWidgets.QUICK_BOLUS_ENABLED).isFalse()
        assertThat(flow.quickBolusEnabled).isFalse()
    }

    @Test
    fun `the batch is the insulin dialog's plain bolus, floored to the pump step`() {
        assertThat(flow.actions(0.5)).containsExactly(bolus(0.5))
        assertThat(flow.actions(0.07)).containsExactly(bolus(0.05))
        assertThat(flow.actions(0.04)).isEmpty()
        assertThat(flow.actions(0.0)).isEmpty()
        assertThat(flow.actions(Double.NaN)).isEmpty()
        assertThat(flow.actions(Double.POSITIVE_INFINITY)).isEmpty()
        assertThat(flow.actions(-0.5)).isEmpty()
        // U200: step 0.1 U
        whenever(ch.bolusStep(any())).thenReturn(0.1)
        assertThat(flow.actions(0.55)).containsExactly(bolus(0.5))
    }

    @Test
    fun `switched off - nothing is prepared, a commit is discarded`() = runTest {
        assertThat(flow.prepare(0.5, "Widget bolus")).isEqualTo(ActionProgress.Rejected(FailureReason.NoAction))
        verify(batchExecutor, never()).prepare(any(), any(), any())
        assertThat(flow.commit(7L, "Widget bolus")).isEqualTo(ActionProgress.Rejected(FailureReason.NoAction))
        verify(batchExecutor).discard(7L)
        verify(batchExecutor, never()).commit(any(), any(), any(), any())
        verifyNoInteractions(commandQueue, automation)
    }

    @Test
    fun `prepare hands the batch to the master with the insulin dialog source`() = runTest {
        flow.quickBolusEnabled = true
        val prepared = ActionProgress.Prepared(id = 42L)
        whenever(batchExecutor.prepare(any(), any(), any())).thenReturn(prepared)
        assertThat(flow.prepare(0.5, "Widget bolus")).isEqualTo(prepared)
        verify(batchExecutor).prepare(eq(listOf(bolus(0.5))), eq(Sources.InsulinDialog), eq("Widget bolus"))
        verifyNoInteractions(commandQueue)
    }

    @Test
    fun `prepare of an amount below one pump step is refused without the master`() = runTest {
        flow.quickBolusEnabled = true
        assertThat(flow.prepare(0.04, "Widget bolus")).isEqualTo(ActionProgress.Rejected(FailureReason.NoAction))
        verify(batchExecutor, never()).prepare(any(), any(), any())
    }

    @Test
    fun `commit delivers once through the master and removes the bolus reminder only when applied`() = runTest {
        flow.quickBolusEnabled = true
        whenever(batchExecutor.commit(any(), any(), any(), any())).thenReturn(ActionProgress.Applied)
        assertThat(flow.commit(42L, "Widget bolus")).isEqualTo(ActionProgress.Applied)
        verify(batchExecutor).commit(eq(42L), eq(Sources.InsulinDialog), eq("Widget bolus"), eq(false))
        verify(automation).removeAutomationEventBolusReminder()
        verifyNoInteractions(commandQueue)
    }

    @Test
    fun `a rejected commit keeps the bolus reminder`() = runTest {
        flow.quickBolusEnabled = true
        val rejected = ActionProgress.Rejected(FailureReason.ExecutionFailed, "pump error")
        whenever(batchExecutor.commit(any(), any(), any(), any())).thenReturn(rejected)
        assertThat(flow.commit(42L, "Widget bolus")).isEqualTo(rejected)
        verify(automation, never()).removeAutomationEventBolusReminder()
    }

    @Test
    fun `discard drops the prepared bolus`() {
        flow.discard(5L)
        verify(batchExecutor).discard(5L)
    }

    @Test
    fun `snapshot reads the lock inputs and changes nothing`() = runTest {
        val s = flow.readSnapshot(0.5, screenLocked = false)
        assertThat(s.input.aps).isTrue()
        assertThat(s.input.suspended).isFalse()
        assertThat(s.input.bgMgdl).isEqualTo(120.0)
        assertThat(s.input.bgTimestamp).isEqualTo(now - 60_000L)
        assertThat(s.input.amount).isEqualTo(0.5)
        assertThat(s.amountAfterConstraints).isEqualTo(0.5)
        assertThat(s.newestBolus).isNull()
        assertThat(s.iob).isWithin(1e-9).of(1.5)
        assertThat(WidgetLogic.bolusBlock(s.input)).isNull()
        verifyNoInteractions(batchExecutor, automation)
        verify(commandQueue, never()).bolus(any())
    }

    @Test
    fun `snapshot - the five loop-pausing modes lock as SUSPENDED`() = runTest {
        for (mode in listOf(RM.Mode.DISCONNECTED_PUMP, RM.Mode.SUSPENDED_BY_PUMP, RM.Mode.SUSPENDED_BY_USER, RM.Mode.SUSPENDED_BY_DST, RM.Mode.SUPER_BOLUS)) {
            whenever(loop.runningMode()).thenReturn(mode)
            assertThat(WidgetLogic.bolusBlock(flow.readSnapshot(0.5, false).input)).isEqualTo(WidgetLogic.Block.SUSPENDED)
        }
        for (mode in listOf(RM.Mode.CLOSED_LOOP, RM.Mode.OPEN_LOOP, RM.Mode.CLOSED_LOOP_LGS)) {
            whenever(loop.runningMode()).thenReturn(mode)
            assertThat(WidgetLogic.bolusBlock(flow.readSnapshot(0.5, false).input)).isNull()
        }
    }

    @Test
    fun `snapshot - constraints to zero lock, a newest invalid bolus is ignored`() = runTest {
        whenever(constraintChecker.applyBolusConstraints(any())).thenAnswer { ConstraintObject(0.0, aapsLogger) as Constraint<Double> }
        val iCfg = ICfg(insulinLabel = "x", insulinEndTime = 0, insulinPeakTime = 0)
        whenever(persistenceLayer.getNewestBolusOfType(BS.Type.NORMAL)).thenReturn(BS(id = 3, timestamp = now - 10_000L, amount = 1.0, type = BS.Type.NORMAL, isValid = false, iCfg = iCfg))
        val s = flow.readSnapshot(0.5, false)
        assertThat(s.amountAfterConstraints).isEqualTo(0.0)
        assertThat(s.newestBolus).isNull()
        assertThat(WidgetLogic.bolusBlock(s.input)).isEqualTo(WidgetLogic.Block.CONSTRAINED_TO_ZERO)
        // a valid one 10 s ago: recent bolus
        whenever(constraintChecker.applyBolusConstraints(any())).thenAnswer { it.arguments[0] }
        whenever(persistenceLayer.getNewestBolusOfType(BS.Type.NORMAL)).thenReturn(BS(id = 4, timestamp = now - 10_000L, amount = 1.0, type = BS.Type.NORMAL, iCfg = iCfg))
        val r = flow.readSnapshot(0.5, false)
        assertThat(r.newestBolus).isEqualTo(Pair(4L, now - 10_000L))
        assertThat(WidgetLogic.bolusBlock(r.input)).isEqualTo(WidgetLogic.Block.RECENT_BOLUS)
    }
}
