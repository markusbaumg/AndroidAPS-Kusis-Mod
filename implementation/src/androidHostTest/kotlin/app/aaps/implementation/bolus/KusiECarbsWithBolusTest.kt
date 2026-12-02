package app.aaps.implementation.bolus

import app.aaps.core.data.model.BCR
import app.aaps.core.data.model.BS
import app.aaps.core.data.model.CA
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.pump.defs.PumpDescription
import app.aaps.core.data.pump.defs.PumpType
import app.aaps.core.data.time.T
import app.aaps.core.data.ue.Action
import app.aaps.core.data.ue.Sources
import app.aaps.core.data.ue.ValueWithUnit
import app.aaps.core.interfaces.alerts.EatReminder
import app.aaps.core.interfaces.alerts.LocalAlertUtils
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.automation.Automation
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.bolus.MasterActionExecutor
import app.aaps.core.interfaces.constraints.Constraint
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.UserEntryLogger
import app.aaps.core.interfaces.profile.EffectiveProfile
import app.aaps.core.interfaces.pump.BolusProgressData
import app.aaps.core.interfaces.pump.DetailedBolusInfo
import app.aaps.core.interfaces.pump.PumpEnactResult
import app.aaps.core.interfaces.pump.PumpSync
import app.aaps.core.interfaces.pump.defs.fillFor
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.smsCommunicator.SmsCommunicator
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.objects.constraints.ConstraintObject
import app.aaps.core.objects.runningMode.RunningModeGuard
import app.aaps.core.objects.wizard.BolusWizard
import app.aaps.core.objects.wizard.QuickWizard
import app.aaps.core.objects.wizard.QuickWizardEntry
import app.aaps.implementation.profile.ProfileSwitchSilentGate
import app.aaps.implementation.queue.CommandExecutor
import app.aaps.implementation.queue.CommandQueueImplementation
import app.aaps.implementation.queue.SmbPauseImpl
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.reflect.KClass

/**
 * KUSI: ecarbs-failed-bolus (upstream 646ed8b55b, #5491). The eCarbs of a meal are stored exactly when its carbs are.
 *
 * The REAL chain from the confirm to the database: [MasterActionExecutorImpl] → [CommandQueueImplementation].bolus →
 * [PersistenceLayer.insertOrUpdateCarbs]. Only the pump is played by hand: the queued bolus waits until the test
 * completes it with the answer a pump driver gives (failed, stopped part-way, success), or drops or replaces it as
 * the queue itself does. `appScope` is `Unconfined`, so every step runs synchronously within the call that starts it.
 *
 * The meal is the calm sheet's Pizza: 100 g as 80 g now and 35 g of eCarbs from +60 min over 3 h
 * ([app.aaps.core.data.model.CarbsType.PIZZA]). Before the fix, the confirm sent the eCarbs as a second, carbs-only
 * entry, which the queue stored at once, before the pump had answered: after a failed, refused, dropped or replaced
 * bolus the database held 35 g of future carbs without their bolus and without their 80 g.
 */
class KusiECarbsWithBolusTest : TestBaseWithProfile() {

    @Mock lateinit var quickWizard: QuickWizard
    @Mock lateinit var bolusWizardProvider: () -> BolusWizard
    @Mock lateinit var runningModeGuard: RunningModeGuard
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var uel: UserEntryLogger
    @Mock lateinit var loop: Loop
    @Mock lateinit var automation: Automation
    @Mock lateinit var masterRecordWriter: MasterRecordWriter
    @Mock lateinit var eatReminder: EatReminder
    @Mock lateinit var pumpSync: PumpSync
    @Mock lateinit var localAlertUtils: LocalAlertUtils
    @Mock lateinit var smsCommunicator: SmsCommunicator
    @Mock lateinit var commandExecutor: CommandExecutor

    private val appScope = CoroutineScope(Dispatchers.Unconfined)
    private val bolusProgressData by lazy { BolusProgressData(ch, appScope) }
    private val smbPause by lazy { SmbPauseImpl(aapsLogger, dateUtil) }

    private lateinit var queue: CommandQueueImplementation
    private lateinit var executor: MasterActionExecutorImpl

    /** The time of the eCarbs: the confirm time ([now], dateUtil is fixed) plus the Pizza delay. */
    private val eCarbsTime get() = now + T.mins(60).msecs()

    @BeforeEach
    fun setUp() = runBlocking {
        whenever(persistenceLayer.observeChanges(anyOrNull<KClass<*>>())).thenReturn(emptyFlow())
        // The executor of the queue is not running: a queued bolus waits until the test answers for the pump.
        queue = CommandQueueImplementation(
            aapsLogger, rxBus, baseText, constraintsChecker, profileFunction, activePlugin, config, dateUtil,
            fabricPrivacy, notificationManager, persistenceLayer, decimalFormatter, { pumpEnactResultProvider() },
            pumpSync, preferences, ProfileSwitchSilentGate(), { localAlertUtils }, { smsCommunicator }, { commandExecutor },
            appScope, bolusProgressData, smbPause
        )
        executor = MasterActionExecutorImpl(
            aapsLogger, baseText, config, quickWizard, bolusWizardProvider, profileFunction, profileRepository, iobCobCalculator, constraintsChecker, activePlugin,
            runningModeGuard, queue, persistenceLayer, uel, loop, dateUtil, decimalFormatter, profileUtil, automation, notificationManager, bolusProgressData,
            appScope, masterRecordWriter, smbPause, eatReminder
        )
        whenever(config.appInitialized).thenReturn(true)
        whenever(runningModeGuard.rejectionMessage(any())).thenReturn(null)
        whenever(constraintsChecker.applyBolusConstraints(any())).thenAnswer { it.getArgument<Constraint<Double>>(0) }
        whenever(constraintsChecker.applyCarbsConstraints(any())).thenAnswer { it.getArgument<Constraint<Int>>(0) }
        whenever(constraintsChecker.getMaxBolusAllowed()).thenReturn(ConstraintObject(12.0, aapsLogger))
        // The batch confirmation lines read strings and the unit
        whenever(rh.gs(any<Int>())).thenReturn("s")
        whenever(rh.gs(any<Int>(), anyOrNull())).thenReturn("s")
        whenever(rh.gs(any<Int>(), anyOrNull(), anyOrNull())).thenReturn("s")
        whenever(profileFunction.getUnits()).thenReturn(GlucoseUnit.MGDL)
        testPumpPlugin.pumpDescription = PumpDescription().fillFor(PumpType.OMNIPOD_DASH)
    }

    // ---- the phone wizard / calm sheet / watch / client wizard: prepareWizard + confirm ----

    /** A manual wizard of [calculated] U for the Pizza meal, prepared on the master as the calm sheet does. */
    private suspend fun preparedPizza(calculated: Double = 2.0): MasterActionExecutor.PrepareResult.Preview {
        whenever(profileFunction.getProfile()).thenReturn(mock<EffectiveProfile>())
        whenever(profileFunction.getProfileName()).thenReturn("Test")
        val bw = mock<BolusWizard>()
        whenever(bolusWizardProvider.invoke()).thenReturn(bw)
        whenever(
            bw.doCalc(
                anyOrNull(), any(), anyOrNull(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), anyOrNull()
            )
        ).thenReturn(bw)
        whenever(bw.calculatedTotalInsulin).thenReturn(calculated)
        whenever(bw.unclampedCalculatedInsulin).thenReturn(calculated)
        whenever(bw.insulinAfterConstraints).thenReturn(calculated)
        whenever(bw.carbs).thenReturn(80)
        // Read before the stubbing: dateUtil is a mock too, and a mock call inside thenReturn breaks the stubbing.
        val stamp = dateUtil.now()
        whenever(bw.timeStamp).thenReturn(stamp)
        whenever(bw.createBolusCalculatorResult()).thenReturn(mock<BCR>())
        whenever(bw.buildWizardDetail()).thenReturn(
            EventData.WizardDetail(
                totalInsulin = calculated, carbs = 80, insulinFromBG = 0.0, insulinFromTrend = 0.0, insulinFromCOB = 0.0, insulinFromCarbs = calculated,
                insulinFromBolusIOB = 0.0, insulinFromBasalIOB = 0.0, includeBolusIOB = true, includeBasalIOB = true, percentageCorrection = 100, cob = 0.0,
                tempTargetLabel = null, ic = 10.0, sens = 50.0
            )
        )
        val inputs = MasterActionExecutor.WizardInputs(
            bg = 0.0, carbs = 80, percentage = 100, directCorrection = 0.0, carbTime = 0, useBg = false, useCob = false, useIob = false,
            useTt = false, useTrend = false, alarm = false, notes = "pizza",
            eCarbsGrams = 35, eCarbsDelayMinutes = 60, eCarbsDurationHours = 3
        )
        return executor.prepareWizard(inputs) as MasterActionExecutor.PrepareResult.Preview
    }

    /** The bolus the confirm queued, taken by the pump as the executor would take it. */
    private fun pumpAnswers(result: PumpEnactResult) {
        queue.pickup()
        queue.performing()!!.completion.complete(result)
    }

    private suspend fun storedCarbs(): List<CA> {
        val captor = argumentCaptor<CA>()
        verify(persistenceLayer, org.mockito.Mockito.atLeast(0)).insertOrUpdateCarbs(captor.capture(), any(), any(), anyOrNull())
        return captor.allValues
    }

    /** The row r19's deliverECarbs stored for the Pizza eCarbs: a carbs-only DetailedBolusInfo through the queue. */
    private fun todaysECarbsRow(): CA = DetailedBolusInfo().apply {
        carbs = 35.0
        carbsTimestamp = eCarbsTime
        carbsDuration = T.hours(3).msecs()
        notes = "pizza"
    }.createCarbs()

    @Test
    fun `a failed bolus stores neither the carbs nor the eCarbs of the meal`() = runTest {
        val prepared = preparedPizza()
        var failure: MasterActionExecutor.Failure? = null

        executor.confirm(prepared.bolusId, Sources.WizardDialog, { failure = it })
        // The bolus waits for the pump. Before the fix the 35 g were stored right here.
        assertThat(storedCarbs()).isEmpty()

        pumpAnswers(pumpEnactResultProvider().success(false).enacted(false).comment("pod did not answer"))

        assertThat(failure).isNotNull()
        verify(persistenceLayer, never()).insertOrUpdateCarbs(anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
    }

    @Test
    fun `a bolus refused by the running mode at the confirm stores no eCarbs`() = runTest {
        val prepared = preparedPizza()
        // The pump was disconnected (or the loop suspended) between the prepare and the tap
        whenever(runningModeGuard.rejectionMessage(any())).thenReturn("pump disconnected")
        var failure: MasterActionExecutor.Failure? = null

        executor.confirm(prepared.bolusId, Sources.WizardDialog, { failure = it })

        assertThat(failure).isNotNull()
        assertThat(queue.size()).isEqualTo(0)
        verify(persistenceLayer, never()).insertOrUpdateCarbs(anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        verify(uel, never()).log(eq(Action.EXTENDED_CARBS), any(), anyOrNull(), any<List<ValueWithUnit>>())
    }

    @Test
    fun `a bolus dropped from the queue stores no eCarbs`() = runTest {
        val prepared = preparedPizza()
        executor.confirm(prepared.bolusId, Sources.WizardDialog, { })
        assertThat(queue.size()).isEqualTo(1)

        // A settings import, or a pump that is not configured, clears the queue
        queue.cancelAll(TextRef.Literal("pump not configured"), success = false)
        yield()

        verify(persistenceLayer, never()).insertOrUpdateCarbs(anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
    }

    @Test
    fun `a bolus replaced by a newer one stores no eCarbs`() = runTest {
        val prepared = preparedPizza()
        executor.confirm(prepared.bolusId, Sources.WizardDialog, { })
        assertThat(queue.size()).isEqualTo(1)

        backgroundScope.launch { queue.bolus(DetailedBolusInfo().apply { insulin = 0.5 }) }
        yield() // the newer bolus replaces the waiting one
        yield()

        assertThat(queue.size()).isEqualTo(1)
        verify(persistenceLayer, never()).insertOrUpdateCarbs(anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
    }

    @Test
    fun `a bolus the user stopped part-way stores the carbs and the eCarbs, as it stores the carbs`() = runTest {
        val prepared = preparedPizza()
        executor.confirm(prepared.bolusId, Sources.WizardDialog, { })
        queue.pickup()

        // The user taps stop; the pod stops and the DASH driver answers success with the part that was given
        queue.cancelAllBoluses(null)
        queue.performing()!!.completion.complete(pumpEnactResultProvider().success(true).enacted(true).bolusDelivered(0.6))

        assertThat(storedCarbs().map { it.amount }).containsExactly(80.0, 35.0).inOrder()
        assertThat(storedCarbs()[1]).isEqualTo(todaysECarbsRow())
    }

    @Test
    fun `after a successful bolus the carbs and then the eCarbs are stored, the eCarbs row as before`() = runTest {
        val prepared = preparedPizza()
        executor.confirm(prepared.bolusId, Sources.WizardDialog, { })
        assertThat(storedCarbs()).isEmpty()

        pumpAnswers(pumpEnactResultProvider().success(true).enacted(true).bolusDelivered(2.0))

        val carbsNow = DetailedBolusInfo().apply { carbs = 80.0; carbsTimestamp = now; notes = "pizza" }.createCarbs()
        assertThat(storedCarbs()).containsExactly(carbsNow, todaysECarbsRow()).inOrder()
        // The same action, source and note as the row deliverECarbs stored through the queue's carbs-only path
        verify(persistenceLayer).insertOrUpdateCarbs(eq(todaysECarbsRow()), eq(Action.CARBS), eq(Sources.Database), isNull())
        // and the same single user-entry line for the eCarbs
        verify(uel, times(1)).log(
            eq(Action.EXTENDED_CARBS), eq(Sources.WizardDialog), eq("pizza"),
            eq(listOf(ValueWithUnit.Timestamp(eCarbsTime), ValueWithUnit.Gram(35), ValueWithUnit.Minute(60), ValueWithUnit.Hour(3)))
        )
    }

    @Test
    fun `no insulin after the constraints - the carbs and the eCarbs are stored at once, as before`() = runTest {
        val prepared = preparedPizza(calculated = 2.0)
        // A limit at the confirm leaves no insulin (closed loop / max bolus lowered)
        whenever(constraintsChecker.applyBolusConstraints(any())).thenReturn(ConstraintObject(0.0, aapsLogger))

        executor.confirm(prepared.bolusId, Sources.WizardDialog, { })

        assertThat(queue.size()).isEqualTo(0) // nothing for the pump
        assertThat(storedCarbs().map { it.amount }).containsExactly(80.0, 35.0).inOrder()
        assertThat(storedCarbs()[1]).isEqualTo(todaysECarbsRow())
    }

    // ---- FIXED entries: prepareBatch + confirm (QuickWizard CARBS mode, a client's batch, record only) ----

    private suspend fun preparedBatch(bolus: BatchAction.Bolus): MasterActionExecutor.PrepareResult.Preview =
        executor.prepareBatch(listOf(bolus)) as MasterActionExecutor.PrepareResult.Preview

    @Test
    fun `a CARBS-mode QuickWizard with eCarbs stores both at once, as before`() = runTest {
        whenever(quickWizard.get("qw-1")).thenReturn(mock<QuickWizardEntry>())
        val prepared = preparedBatch(
            BatchAction.Bolus(
                insulin = 0.0, carbs = 20, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = false, notes = "pizza", timestamp = 0L, iCfg = null,
                eCarbsGrams = 35, eCarbsDelayMinutes = 60, eCarbsDurationHours = 3, quickWizardGuid = "qw-1"
            )
        )

        executor.confirm(prepared.bolusId, Sources.QuickWizard, { })

        assertThat(queue.size()).isEqualTo(0)
        assertThat(storedCarbs().map { it.amount }).containsExactly(20.0, 35.0).inOrder()
        assertThat(storedCarbs()[1]).isEqualTo(todaysECarbsRow())
    }

    @Test
    fun `a FIXED bolus with eCarbs that fails stores no eCarbs`() = runTest {
        val prepared = preparedBatch(
            BatchAction.Bolus(
                insulin = 1.0, carbs = 20, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = false, notes = "pizza", timestamp = 0L, iCfg = null,
                eCarbsGrams = 35, eCarbsDelayMinutes = 60, eCarbsDurationHours = 3
            )
        )

        executor.confirm(prepared.bolusId, Sources.QuickWizard, { })
        assertThat(storedCarbs()).isEmpty()
        pumpAnswers(pumpEnactResultProvider().success(false).enacted(false))

        verify(persistenceLayer, never()).insertOrUpdateCarbs(anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
    }

    @Test
    fun `a FIXED bolus with eCarbs that succeeds stores both after the bolus`() = runTest {
        val prepared = preparedBatch(
            BatchAction.Bolus(
                insulin = 1.0, carbs = 20, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = false, notes = "pizza", timestamp = 0L, iCfg = null,
                eCarbsGrams = 35, eCarbsDelayMinutes = 60, eCarbsDurationHours = 3
            )
        )

        executor.confirm(prepared.bolusId, Sources.QuickWizard, { })
        assertThat(storedCarbs()).isEmpty()
        pumpAnswers(pumpEnactResultProvider().success(true).enacted(true).bolusDelivered(1.0))

        assertThat(storedCarbs().map { it.amount }).containsExactly(20.0, 35.0).inOrder()
        assertThat(storedCarbs()[1]).isEqualTo(todaysECarbsRow())
    }

    /** Record only has no pump answer to wait for: the bolus, its carbs and its eCarbs are stored at once, unchanged. */
    @Test
    fun `record only - the bolus, the carbs and the eCarbs are stored at once, as before`() = runTest {
        val prepared = preparedBatch(
            BatchAction.Bolus(
                insulin = 1.0, carbs = 20, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = true, notes = "pizza", timestamp = 0L, iCfg = someICfg,
                eCarbsGrams = 35, eCarbsDelayMinutes = 60, eCarbsDurationHours = 3
            )
        )

        executor.confirm(prepared.bolusId, Sources.InsulinDialog, { })

        assertThat(queue.size()).isEqualTo(0)
        val bolus = argumentCaptor<BS>()
        verify(persistenceLayer).insertOrUpdateBolus(bolus.capture(), any(), any(), anyOrNull())
        assertThat(bolus.firstValue.amount).isEqualTo(1.0)
        assertThat(storedCarbs().map { it.amount }).containsExactly(20.0, 35.0).inOrder()
        // The eCarbs row and how it is stored are those of deliverECarbs, as before
        verify(persistenceLayer).insertOrUpdateCarbs(eq(todaysECarbsRow()), eq(Action.CARBS), eq(Sources.Database), isNull())
        verify(uel, times(1)).log(
            eq(Action.EXTENDED_CARBS), eq(Sources.InsulinDialog), eq("pizza"),
            eq(listOf(ValueWithUnit.Timestamp(eCarbsTime), ValueWithUnit.Gram(35), ValueWithUnit.Minute(60), ValueWithUnit.Hour(3)))
        )
    }
}
