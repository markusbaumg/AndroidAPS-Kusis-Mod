package app.aaps.plugins.sync.nsclientV3.extensions

import app.aaps.core.data.model.BS
import app.aaps.core.data.model.CA
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.ICfg
import app.aaps.core.data.model.IDs
import app.aaps.core.data.pump.defs.PumpType
import app.aaps.core.data.ue.Sources
import app.aaps.core.interfaces.alerts.EatReminder
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.automation.Automation
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.bolus.MasterActionExecutor
import app.aaps.core.interfaces.constraints.Constraint
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.UserEntryLogger
import app.aaps.core.interfaces.pump.BolusProgressData
import app.aaps.core.interfaces.pump.DetailedBolusInfo
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.nssdk.localmodel.treatment.EventType
import app.aaps.core.nssdk.localmodel.treatment.NSBolus
import app.aaps.core.nssdk.localmodel.treatment.NSCarbs
import app.aaps.core.nssdk.localmodel.treatment.NSTreatment
import app.aaps.core.nssdk.mapper.convertToRemoteAndBack
import app.aaps.core.objects.runningMode.RunningModeGuard
import app.aaps.core.objects.wizard.BolusWizard
import app.aaps.core.objects.wizard.QuickWizard
import app.aaps.implementation.bolus.MasterActionExecutorImpl
import app.aaps.implementation.bolus.MasterRecordWriter
import app.aaps.implementation.queue.SmbPauseImpl
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * KUSI: ns-bolus (the round 6 fix, ported onto the 4.x tip in round 8).
 *
 * The two ways a dose with carbs is stored on the owner's setup (Omnipod DASH), from the real
 * [MasterActionExecutorImpl] that stores them to the documents Nightscout keeps of them:
 *
 * - **Record-only with carbs.** The treatment dialog forces record-only while the pump is not initialised (no
 *   active pod, for example during a pod change); a pen dose is the other case. The executor then stores the bolus
 *   and the carbs itself. The carbs time is read from the clock in `confirm()`, the bolus time a few lines later when
 *   `deliver()` builds its [DetailedBolusInfo], so both are usually the same millisecond. Nightscout v3 takes two
 *   treatments with the same date and eventType for one, and the carbs, uploaded after the bolus, replaced it: the
 *   insulin was gone from Nightscout. The app's own database always had both.
 * - **Pump bolus with carbs.** The queue stores the carbs at the confirmation time after the pod has confirmed the
 *   bolus (`CommandQueueImplementation.bolus`). The DASH driver syncs the bolus at the time of its pod command
 *   (`OmnipodDashPumpPlugin.pumpSyncBolusStart`, `historyEntry.createdAt`), which is later. Two dates, so two
 *   documents before this change and after it. Only the label of a carbs document of 12 g and more changes.
 *
 * [FakeNightscoutV3] is Nightscout's create rule only, as [KusiBolusCarbsNsCollisionTest] models it, not a server.
 */
class KusiRecordOnlyCarbsNsTest : TestBaseWithProfile() {

    @Mock lateinit var quickWizard: QuickWizard
    @Mock lateinit var bolusWizardProvider: () -> BolusWizard
    @Mock lateinit var runningModeGuard: RunningModeGuard
    @Mock lateinit var commandQueue: CommandQueue
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var uel: UserEntryLogger
    @Mock lateinit var loop: Loop
    @Mock lateinit var automation: Automation
    @Mock lateinit var bolusProgressData: BolusProgressData
    @Mock lateinit var masterRecordWriter: MasterRecordWriter
    @Mock lateinit var eatReminder: EatReminder

    private val pen = ICfg(insulinLabel = "Pen", insulinEndTime = 6 * 3600 * 1000L, insulinPeakTime = 75 * 60 * 1000L, concentration = 1.0)

    // appScope Unconfined: the record-only persist and the queue call run inside confirm(), as in MasterActionExecutorImplTest.
    private fun executor() = MasterActionExecutorImpl(
        aapsLogger, baseText, config, quickWizard, bolusWizardProvider, profileFunction, profileRepository, iobCobCalculator, constraintsChecker, activePlugin,
        runningModeGuard, commandQueue, persistenceLayer, uel, loop, dateUtil, decimalFormatter, profileUtil, automation, notificationManager, bolusProgressData,
        CoroutineScope(Dispatchers.Unconfined), masterRecordWriter, SmbPauseImpl(aapsLogger, dateUtil), eatReminder
    )

    @BeforeEach
    fun stubCollaborators() {
        // As MasterActionExecutorImplTest: the caps pass the amounts through, and the confirmation lines get texts.
        whenever(constraintsChecker.applyBolusConstraints(any())).thenAnswer { it.getArgument<Constraint<Double>>(0) }
        whenever(constraintsChecker.applyCarbsConstraints(any())).thenAnswer { it.getArgument<Constraint<Int>>(0) }
        whenever(rh.gs(any<Int>())).thenReturn("s")
        whenever(rh.gs(any<Int>(), anyOrNull())).thenReturn("s")
        whenever(rh.gs(any<Int>(), anyOrNull(), anyOrNull())).thenReturn("s")
        whenever(profileFunction.getUnits()).thenReturn(GlucoseUnit.MGDL)
        runBlocking { whenever(runningModeGuard.rejectionMessage(any())).thenReturn(null) }
    }

    /** The batch the treatment dialog sends (`TreatmentDialogViewModel.buildActions`): no offset, no duration, time 0 = now. */
    private fun treatment(insulin: Double, carbs: Int, recordOnly: Boolean, timestamp: Long = 0L) = BatchAction.Bolus(
        insulin = insulin, carbs = carbs, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0,
        recordOnly = recordOnly, notes = "", timestamp = timestamp, iCfg = if (recordOnly) pen else null
    )

    /** Prepare and confirm, as the dialog's confirm button does. */
    private suspend fun commit(entry: BatchAction.Bolus) {
        val executor = executor()
        val preview = executor.prepareBatch(listOf(entry)) as MasterActionExecutor.PrepareResult.Preview
        val result = executor.confirm(preview.bolusId, Sources.TreatmentDialog, { error("refused: ${it.comment}") })
        assertThat(result).isEqualTo(MasterActionExecutor.ConfirmResult.Delivered)
    }

    private suspend fun storedBolus(): BS =
        argumentCaptor<BS>().also { verify(persistenceLayer).insertOrUpdateBolus(it.capture(), any(), any(), anyOrNull()) }.firstValue

    private suspend fun storedCarbs(): CA =
        argumentCaptor<CA>().also { verify(persistenceLayer).insertOrUpdateCarbs(it.capture(), any(), any(), anyOrNull()) }.firstValue

    /** The upload of one pass of `DataSyncSelectorV3.doUpload`: boluses first, then carbs. */
    private fun upload(bolus: BS, carbs: CA, carbsEventType: EventType? = null) = FakeNightscoutV3().apply {
        post(bolus.toNSBolus())
        post(carbs.toNSCarbs().let { if (carbsEventType != null) it.copy(eventType = carbsEventType) else it })
    }

    @Test
    fun `a record-only dose with carbs in one millisecond keeps both documents in Nightscout`() = runTest {
        // Both stamps on T: the bolus by the entry's own time, the carbs by the clock. The dialog sends time 0 and gets
        // this result whenever its two clock reads fall in one millisecond (see the next test).
        whenever(dateUtil.now()).thenReturn(T)
        commit(treatment(insulin = 2.0, carbs = 30, recordOnly = true, timestamp = T))

        val bolus = storedBolus()
        val carbs = storedCarbs()
        assertThat(bolus.timestamp).isEqualTo(T)
        assertThat(carbs.timestamp).isEqualTo(T)
        assertThat(bolus.amount).isEqualTo(2.0)
        assertThat(carbs.amount).isEqualTo(30.0)
        // Not sent to the pump: it is a record.
        verify(commandQueue, never()).bolus(anyOrNull())

        val ns = upload(bolus, carbs)
        assertThat(ns.documents).hasSize(2)
        assertThat(ns.insulin()).containsExactly(2.0)
        assertThat(ns.carbs()).containsExactly(30.0)
        assertThat(ns.eventTypes()).containsExactly(EventType.MEAL_BOLUS, EventType.CARBS_CORRECTION)
    }

    /** The bug this fixes, and a check that the fake reproduces it: the upstream label left one document, the carbs. */
    @Test
    fun `with the upstream carbs label the same dose left only its carbs in Nightscout`() = runTest {
        whenever(dateUtil.now()).thenReturn(T)
        commit(treatment(insulin = 2.0, carbs = 30, recordOnly = true, timestamp = T))

        val ns = upload(storedBolus(), storedCarbs(), carbsEventType = upstreamCarbsEventType(30.0))
        assertThat(ns.documents).hasSize(1)
        assertThat(ns.insulin()).isEmpty()
        assertThat(ns.carbs()).containsExactly(30.0)
    }

    @Test
    fun `the treatment dialog stamps a record-only dose and its carbs at the same moment`() = runTest {
        whenever(dateUtil.now()).thenAnswer { System.currentTimeMillis() }
        val before = System.currentTimeMillis()
        commit(treatment(insulin = 2.0, carbs = 30, recordOnly = true))
        val after = System.currentTimeMillis()

        val bolus = storedBolus()
        val carbs = storedCarbs()
        // Two clock reads a few lines apart, carbs first: usually one millisecond, never minutes.
        assertThat(carbs.timestamp).isAtLeast(before)
        assertThat(bolus.timestamp).isAtLeast(carbs.timestamp)
        assertThat(bolus.timestamp).isAtMost(after)
        // Whichever the clock gave, Nightscout keeps both.
        val ns = upload(bolus, carbs)
        assertThat(ns.insulin()).containsExactly(2.0)
        assertThat(ns.carbs()).containsExactly(30.0)
    }

    @Test
    fun `a pump bolus with carbs uploads its bolus as before and keeps both documents`() = runTest {
        whenever(dateUtil.now()).thenReturn(T)
        whenever(commandQueue.bolus(anyOrNull())).thenReturn(pumpEnactResultProvider().success(true))
        commit(treatment(insulin = 2.0, carbs = 30, recordOnly = false))

        // Nothing stored directly: the dose went to the pump queue, carbs and all.
        verify(persistenceLayer, never()).insertOrUpdateBolus(any(), any(), any(), anyOrNull())
        verify(persistenceLayer, never()).insertOrUpdateCarbs(any(), any(), any(), anyOrNull())
        val queued = argumentCaptor<DetailedBolusInfo>().also { verify(commandQueue).bolus(it.capture()) }.firstValue
        assertThat(queued.insulin).isEqualTo(2.0)
        assertThat(queued.carbs).isEqualTo(30.0)
        assertThat(queued.carbsTimestamp).isEqualTo(T)

        // What the queue stores after the pod confirmed ...
        val carbs = queued.createCarbs()
        assertThat(carbs.timestamp).isEqualTo(T)
        // ... and the bolus as the DASH driver syncs it (PumpSyncImplementation.syncBolusWithPumpId), at the time of
        // its pod command. That is later than the confirmation; the same millisecond is not seen, but not excluded.
        for (podCommandAt in listOf(T + 1_400, T + 1, T)) {
            val bolus = BS(
                timestamp = podCommandAt, amount = queued.insulin, type = BS.Type.NORMAL,
                ids = IDs(pumpId = 4711L, pumpType = PumpType.OMNIPOD_DASH, pumpSerial = "4241"), iCfg = someICfg
            )

            // The bolus document is the upstream one: this change does not touch it.
            val nsBolus = bolus.toNSBolus()
            assertThat(nsBolus.eventType).isEqualTo(EventType.MEAL_BOLUS)
            assertThat(nsBolus.date).isEqualTo(podCommandAt)
            assertThat(nsBolus.insulin).isEqualTo(2.0)
            assertThat(nsBolus.type).isEqualTo(NSBolus.BolusType.NORMAL)
            assertThat(nsBolus.pumpId).isEqualTo(4711L)
            assertThat(nsBolus.pumpType).isEqualTo("OMNIPOD_DASH")
            assertThat(nsBolus.pumpSerial).isEqualTo("4241")
            assertThat(nsBolus.identifier).isNull()
            // The carbs document keeps its content; only its label is new for 12 g and more.
            val nsCarbs = carbs.toNSCarbs()
            assertThat(nsCarbs.carbs).isEqualTo(30.0)
            assertThat(nsCarbs.date).isEqualTo(T)
            assertThat(nsCarbs.duration).isNull()
            assertThat(nsCarbs.eventType).isEqualTo(EventType.CARBS_CORRECTION)

            val ns = upload(bolus, carbs)
            assertThat(ns.insulin()).containsExactly(2.0)
            assertThat(ns.carbs()).containsExactly(30.0)
            // At different times the upstream label kept both too: for a normal pump bolus nothing else changes.
            if (podCommandAt != T) assertThat(upload(bolus, carbs, carbsEventType = upstreamCarbsEventType(30.0)).documents).hasSize(2)
        }
    }

    /**
     * Nightscout v3's create rule for a treatment posted without identifier and without device, as DOSING_REVIEW_R6 read
     * it in the 15.0.9 source: the identifier is derived from device, date and eventType (`calculateIdentifier`), and a
     * POST whose identifier exists replaces that document (`isDeduplication`). Stores what it would hand back.
     */
    private class FakeNightscoutV3 {

        val documents = linkedMapOf<String, NSTreatment>()

        fun post(treatment: NSTreatment) {
            assertThat(treatment.identifier).isNull() // a new record
            val stored = treatment.convertToRemoteAndBack() ?: error("not a treatment: $treatment")
            documents["${stored.device}_${stored.date}_${stored.eventType.text}"] = stored
        }

        fun insulin() = documents.values.filterIsInstance<NSBolus>().map { it.insulin }
        fun carbs() = documents.values.filterIsInstance<NSCarbs>().map { it.carbs }
        fun eventTypes() = documents.values.map { it.eventType }
    }

    private companion object {

        /** 27 Nov 2026 22:50:25.515, the observed dose of DOSING_REVIEW_R6. */
        const val T = 1795816225515L

        /** Upstream `CA.toNSCarbs()` before this change, for the comparison only. */
        fun upstreamCarbsEventType(amount: Double) = if (amount < 12) EventType.CARBS_CORRECTION else EventType.MEAL_BOLUS
    }
}
