package app.aaps.implementation.bolus

import app.aaps.core.data.model.BCR
import app.aaps.core.data.model.BS
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.ICfg
import app.aaps.core.data.model.TT
import app.aaps.core.data.pump.defs.PumpDescription
import app.aaps.core.data.pump.defs.PumpType
import app.aaps.core.data.ue.Sources
import app.aaps.core.data.ui.ConfirmationLine
import app.aaps.core.data.ui.ConfirmationRole
import app.aaps.core.interfaces.alerts.EatReminder
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.automation.Automation
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.bolus.MasterActionExecutor
import app.aaps.core.interfaces.bolus.WizardExecutor
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.clientcontrol.ClientControlActionDispatcher
import app.aaps.core.interfaces.constraints.Constraint
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.interfaces.logging.UserEntryLogger
import app.aaps.core.interfaces.profile.EffectiveProfile
import app.aaps.core.interfaces.pump.BolusProgressData
import app.aaps.core.interfaces.pump.DetailedBolusInfo
import app.aaps.core.interfaces.pump.defs.fillFor
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.sync.NsClient
import app.aaps.core.keys.BooleanKey
import app.aaps.core.objects.constraints.ConstraintObject
import app.aaps.core.objects.runningMode.RunningModeGuard
import app.aaps.core.objects.wizard.BolusWizard
import app.aaps.core.objects.wizard.QuickWizard
import app.aaps.core.objects.wizard.QuickWizardEntry
import app.aaps.implementation.queue.SmbPauseImpl
import app.aaps.implementation.utils.DecimalFormatterImpl
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min

/**
 * KUSI: insulin flow. The thin hooks on [MasterActionExecutor.PrepareResult.Preview] / [ActionProgress.Prepared] must
 * leave every value the existing callers read exactly as it was.
 *
 * Each stock path (the Bolus Wizard dialog, the watch wizard, the insulin dialog, the widget quick bolus, the watch
 * bolus, a temp target, the quick wizard) runs here through the REAL chain: [WizardExecutorImpl] / [BatchExecutorImpl]
 * → [RoleBranch] (master) → [MasterActionExecutorImpl], with a real [BolusWizard] and the real English strings. The
 * fields that existed before the hooks are rendered to text and compared with goldens that were recorded from the
 * code BEFORE the hooks were added (worktree at a3431e96dd, 30 Nov 2026). A changed golden is a changed computed value.
 */
class InsulinFlowHookTest : TestBaseWithProfile() {

    @Mock lateinit var quickWizard: QuickWizard
    @Mock lateinit var runningModeGuard: RunningModeGuard
    @Mock lateinit var commandQueue: CommandQueue
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var uel: UserEntryLogger
    @Mock lateinit var loop: Loop
    @Mock lateinit var automation: Automation
    @Mock lateinit var bolusProgressData: BolusProgressData
    @Mock lateinit var masterRecordWriter: MasterRecordWriter
    @Mock lateinit var eatReminder: EatReminder
    @Mock lateinit var glucoseStatusProvider: GlucoseStatusProvider
    @Mock lateinit var dispatcher: ClientControlActionDispatcher
    @Mock lateinit var nsClient: NsClient
    @Mock lateinit var unusedExecutor: MasterActionExecutor

    private val smbPause by lazy { SmbPauseImpl(aapsLogger, dateUtil) }
    private lateinit var savedLocale: Locale

    /** Profile "Generic ABC" (synthetic, mg/dL): target 100, ISF 45 mg/dL/U, IC 10 g/U, max bolus 6 U, pod step 0.05 U. */
    private val maxBolus = 6.0
    private var bolusIob = 0.0

    /** The applyBolusConstraints of the test: cap at max bolus, then floor to [constraintStep] (as a pump that floors). */
    private var constraintStep = 0.05

    @BeforeEach
    fun setUpChain() {
        // The goldens hold formatted numbers; one locale for every machine (CI is en_US).
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        whenever(config.appInitialized).thenReturn(true)
        whenever(config.AAPSCLIENT).thenReturn(false)
        whenever(constraintsChecker.applyBolusConstraints(any())).thenAnswer {
            val v = min(it.getArgument<Constraint<Double>>(0).value(), maxBolus)
            ConstraintObject(floor(v / constraintStep + 1e-9) * constraintStep, aapsLogger)
        }
        whenever(constraintsChecker.applyCarbsConstraints(any())).thenAnswer { it.getArgument<Constraint<Int>>(0) }
        whenever(constraintsChecker.getMaxBolusAllowed()).thenReturn(ConstraintObject(maxBolus, aapsLogger))
        testPumpPlugin.pumpDescription = PumpDescription().fillFor(PumpType.OMNIPOD_DASH).also { it.bolusStep = 0.05 }
        val profile = mock<EffectiveProfile>()
        whenever(profile.getTargetLowMgdl()).thenReturn(100.0)
        whenever(profile.getTargetHighMgdl()).thenReturn(100.0)
        whenever(profile.getIsfMgdlTimeFromMidnight(any())).thenReturn(45.0)
        whenever(profile.getIc()).thenReturn(10.0)
        whenever(profile.units).thenReturn(GlucoseUnit.MGDL)
        whenever(profileFunction.getUnits()).thenReturn(GlucoseUnit.MGDL)
        runBlocking {
            whenever(runningModeGuard.rejectionMessage(any())).thenReturn(null)
            whenever(profileFunction.getProfile()).thenReturn(profile)
            whenever(profileFunction.getProfileName()).thenReturn("Generic ABC")
            whenever(persistenceLayer.getLoopSensitivities(any(), any())).thenReturn(emptyList())
            whenever(persistenceLayer.getTemporaryTargetActiveAt(any())).thenReturn(null)
            whenever(iobCobCalculator.calculateIobFromBolus()).thenAnswer { IobTotal(now).also { t -> t.iob = bolusIob } }
            whenever(iobCobCalculator.calculateIobFromTempBasalsIncludingConvertedExtended()).thenReturn(IobTotal(now))
            whenever(commandQueue.bolus(anyOrNull())).thenReturn(pumpEnactResultProvider().success(true))
        }
        whenever(iobCobCalculator.ads).thenReturn(mock<AutosensDataStore>())
        whenever(glucoseStatusProvider.glucoseStatusData).thenReturn(null)
    }

    @AfterEach
    fun restoreLocale() = Locale.setDefault(savedLocale)

    // ---- the real chain ----

    private fun bolusWizard() = BolusWizard(
        aapsLogger, baseText, rxBus, preferences, profileFunction, profileUtil, constraintsChecker, loop, iobCobCalculator, dateUtil, config, uel, automation,
        eatReminder, glucoseStatusProvider, persistenceLayer, runningModeGuard, ch, unusedExecutor, CoroutineScope(Dispatchers.Unconfined)
    )

    private val master by lazy {
        MasterActionExecutorImpl(
            aapsLogger, baseText, config, quickWizard, { bolusWizard() }, profileFunction, profileRepository, iobCobCalculator, constraintsChecker, activePlugin,
            runningModeGuard, commandQueue, persistenceLayer, uel, loop, dateUtil, DecimalFormatterImpl(baseText), profileUtil, automation, notificationManager,
            bolusProgressData, CoroutineScope(Dispatchers.Unconfined), masterRecordWriter, smbPause, eatReminder
        )
    }

    /** Remembers the master's last [MasterActionExecutor.PrepareResult], so a test sees both ends of the role branch. */
    private inner class Recording(private val d: MasterActionExecutor) : MasterActionExecutor by d {

        var last: MasterActionExecutor.PrepareResult? = null
        override suspend fun prepareWizard(inputs: MasterActionExecutor.WizardInputs, caller: app.aaps.core.interfaces.bolus.RemoteCaller?) =
            d.prepareWizard(inputs, caller).also { last = it }

        override suspend fun prepareBatch(actions: List<BatchAction>, caller: app.aaps.core.interfaces.bolus.RemoteCaller?) =
            d.prepareBatch(actions, caller).also { last = it }

        override suspend fun prepareQuickWizard(guid: String, caller: app.aaps.core.interfaces.bolus.RemoteCaller?) =
            d.prepareQuickWizard(guid, caller).also { last = it }
    }

    private val recording by lazy { Recording(master) }
    private val roleBranch by lazy { RoleBranch(dispatcher, nsClient, config) }
    private val wizardExecutor by lazy { WizardExecutorImpl(roleBranch, recording) }
    private val batchExecutor by lazy { BatchExecutorImpl(roleBranch, recording) }

    private class Both(val preview: MasterActionExecutor.PrepareResult.Preview, val prepared: ActionProgress.Prepared)

    private fun both(prepared: ActionProgress): Both {
        assertThat(prepared).isInstanceOf(ActionProgress.Prepared::class.java)
        val preview = recording.last as MasterActionExecutor.PrepareResult.Preview
        return Both(preview, prepared as ActionProgress.Prepared)
    }

    private suspend fun wizard(inputs: MasterActionExecutor.WizardInputs): Both =
        both(wizardExecutor.prepare(WizardExecutor.WizardSource.Manual(inputs), "label"))

    private suspend fun batch(vararg actions: BatchAction): Both = both(batchExecutor.prepare(actions.toList(), Sources.InsulinDialog, "label"))

    /** The inputs the stock Bolus Wizard dialog sends (WizardDialogViewModel.deliverManualWizard). */
    private fun dialogInputs(bg: Double = 100.0, carbs: Int = 0, percentage: Int = 100, iob: Boolean = true) = MasterActionExecutor.WizardInputs(
        bg = bg, carbs = carbs, percentage = percentage, directCorrection = 0.0, carbTime = 0, useBg = true, useCob = false, useIob = iob,
        useTt = false, useTrend = false, alarm = false, notes = ""
    )

    private fun pumpBolus(insulin: Double, notes: String = "") =
        BatchAction.Bolus(insulin = insulin, carbs = 0, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = false, notes = notes, timestamp = now, iCfg = null)

    private val pen = ICfg("Fiasp", 55, 7.0, 1.0)

    private fun penDose(insulin: Double, minutesAgo: Int = 0) = BatchAction.Bolus(
        insulin = insulin, carbs = 0, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = true, notes = "",
        timestamp = now - minutesAgo * 60_000L, iCfg = pen
    )

    private val eatingSoon = BatchAction.TempTarget(reason = TT.Reason.EATING_SOON.text, lowMgdl = 90.0, highMgdl = 90.0, durationMinutes = 45, startOffsetMinutes = 0)

    // ---- the fields that existed before the hooks, as text ----

    private fun List<ConfirmationLine>.text() = joinToString(" | ") { "${it.role}:${it.text}" }

    /** Everything a stock caller can read from the [Both] pair, apart from the new fields. */
    private fun legacy(b: Both): String {
        assertThat(b.prepared.id).isEqualTo(b.preview.bolusId)
        val p = b.preview
        return "insulin=${p.insulin} carbs=${p.carbs} lines=[${p.lines.text()}] advisor=${p.advisorApplies} advisorLines=[${p.advisorLines.text()}] " +
            "detail=${p.wizardDetail} | prepared lines=[${b.prepared.lines.text()}] advisor=${b.prepared.advisorApplies} " +
            "advisorLines=[${b.prepared.advisorLines.text()}] detail=${b.prepared.wizardDetail}"
    }

    // ---- goldens: recorded before the hooks ----

    @Test fun legacy_stockWizardMeal() = runTest {
        assertThat(legacy(wizard(dialogInputs(carbs = 40)))).isEqualTo(GOLDEN_WIZARD_MEAL)
    }

    @Test fun legacy_stockWizardCapped() = runTest {
        // 60 g + 0.25 U correction = 6.25 U, max bolus 6 U
        assertThat(legacy(wizard(dialogInputs(bg = 111.25, carbs = 60)))).isEqualTo(GOLDEN_WIZARD_CAPPED)
    }

    @Test fun legacy_stockWizardPercentage() = runTest {
        assertThat(legacy(wizard(dialogInputs(carbs = 40, percentage = 80)))).isEqualTo(GOLDEN_WIZARD_PERCENT)
    }

    @Test fun legacy_stockWizardCarbsOnly() = runTest {
        bolusIob = 2.0
        assertThat(legacy(wizard(dialogInputs(carbs = 10)))).isEqualTo(GOLDEN_WIZARD_CARBS_ONLY)
    }

    @Test fun legacy_stockWizardAdvisor() = runTest {
        whenever(preferences.get(BooleanKey.OverviewUseBolusAdvisor)).thenReturn(true)
        assertThat(legacy(wizard(dialogInputs(bg = 190.0, carbs = 30)))).isEqualTo(GOLDEN_WIZARD_ADVISOR)
    }

    /** The watch wizard (DataHandlerMobile): its own toggles, eCarbs and source; the same prepareWizard. */
    @Test fun legacy_watchWizardWithECarbs() = runTest {
        val inputs = dialogInputs(carbs = 30).copy(alarm = false, eCarbsGrams = 20, eCarbsDelayMinutes = 30, eCarbsDurationHours = 3, source = Sources.Wear)
        assertThat(legacy(wizard(inputs))).isEqualTo(GOLDEN_WATCH_WIZARD)
    }

    @Test fun legacy_insulinDialogBolus() = runTest {
        assertThat(legacy(batch(pumpBolus(1.0)))).isEqualTo(GOLDEN_INSULIN_DIALOG)
    }

    @Test fun legacy_insulinDialogCappedWithEatingSoon() = runTest {
        assertThat(legacy(batch(eatingSoon, pumpBolus(6.25)))).isEqualTo(GOLDEN_INSULIN_DIALOG_CAPPED_TT)
    }

    @Test fun legacy_insulinDialogPenRecordAboveMax() = runTest {
        assertThat(legacy(batch(penDose(25.0, minutesAgo = 30)))).isEqualTo(GOLDEN_PEN_RECORD)
    }

    /** The widget quick bolus (WidgetBolusFlow.actions): a FIXED bolus with a note, the amount already floored, Sources.InsulinDialog. */
    @Test fun legacy_widgetQuickBolus() = runTest {
        assertThat(legacy(batch(pumpBolus(0.5, notes = "widget")))).isEqualTo(GOLDEN_WIDGET)
    }

    /** The watch bolus (DataHandlerMobile.sendBatchPreCheck): a FIXED bolus with carbs. */
    @Test fun legacy_watchBolusWithCarbs() = runTest {
        val bolus = BatchAction.Bolus(insulin = 1.5, carbs = 15, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = false, notes = "", timestamp = 0L, iCfg = null)
        assertThat(legacy(both(batchExecutor.prepare(listOf(bolus), Sources.Wear, "label")))).isEqualTo(GOLDEN_WATCH_BOLUS)
    }

    @Test fun legacy_tempTargetOnly() = runTest {
        assertThat(legacy(batch(eatingSoon))).isEqualTo(GOLDEN_TT_ONLY)
    }

    /** The quick wizard (watch tile, client, overview button): prepareQuickWizard, not touched by the hooks. */
    @Test fun legacy_quickWizard() = runTest {
        assertThat(legacy(quickWizard())).isEqualTo(GOLDEN_QUICK_WIZARD)
    }

    private suspend fun quickWizard(): Both {
        val ads = mock<AutosensDataStore>()
        whenever(ads.actualBg()).thenReturn(mock())
        whenever(iobCobCalculator.ads).thenReturn(ads)
        val entry = mock<QuickWizardEntry>()
        whenever(quickWizard.get("g")).thenReturn(entry)
        whenever(entry.carbs()).thenReturn(20)
        val bw = mock<BolusWizard>()
        whenever(entry.doCalc(anyOrNull(), anyOrNull(), anyOrNull())).thenReturn(bw)
        whenever(bw.calculatedTotalInsulin).thenReturn(2.0)
        whenever(bw.insulinAfterConstraints).thenReturn(2.0)
        whenever(bw.carbs).thenReturn(20)
        whenever(bw.createBolusCalculatorResult()).thenReturn(mock<BCR>())
        whenever(bw.buildWizardDetail()).thenReturn(
            EventData.WizardDetail(
                totalInsulin = 2.0, carbs = 20, insulinFromBG = 0.0, insulinFromTrend = 0.0, insulinFromCOB = 0.0, insulinFromCarbs = 2.0,
                insulinFromBolusIOB = 0.0, insulinFromBasalIOB = 0.0, includeBolusIOB = true, includeBasalIOB = true, percentageCorrection = 100, cob = 0.0,
                tempTargetLabel = null, ic = 10.0, sens = 45.0
            )
        )
        return both(wizardExecutor.prepare(WizardExecutor.WizardSource.QuickWizard("g"), "label"))
    }

    // ---- T-H3: the new fields. offeredInsulin is the BOLUS line and the dose confirm gives ----

    private data class Fields(val offered: Double?, val requested: Double?, val carbs: Int?, val recordOnly: Boolean?)

    /** The 4 new fields; the Preview and the Prepared must carry the same values (RoleBranch copies them). */
    private fun fields(b: Both): Fields {
        val f = Fields(b.preview.offeredInsulin, b.preview.requestedInsulin, b.preview.offeredCarbs, b.preview.recordOnly)
        assertThat(Fields(b.prepared.offeredInsulin, b.prepared.requestedInsulin, b.prepared.offeredCarbs, b.prepared.recordOnly)).isEqualTo(f)
        return f
    }

    /** The number on the BOLUS line, in any locale ("6.00 U" / "6,00 U"); null without a BOLUS line. */
    private fun bolusLineUnits(b: Both): Double? =
        b.prepared.lines.firstOrNull { it.role == ConfirmationRole.BOLUS }?.let { line ->
            val m = Regex("""(\d+)[.,](\d+)""").find(line.text) ?: error("no number in '${line.text}'")
            "${m.groupValues[1]}.${m.groupValues[2]}".toDouble()
        }

    /**
     * The insulin the pump was asked for on commit. At most one command carries insulin; a wizard with eCarbs sends them
     * with that bolus (KUSI: ecarbs-failed-bolus) or, without insulin, as a second command with insulin 0, and carbs
     * only send a single command with insulin 0.
     */
    private suspend fun deliveredByPump(): Double {
        val dbi = argumentCaptor<DetailedBolusInfo>()
        verify(commandQueue, atLeastOnce()).bolus(dbi.capture())
        val withInsulin = dbi.allValues.filter { it.insulin > 0.0 }
        assertThat(withInsulin.size).isAtMost(1)
        return withInsulin.sumOf { it.insulin }
    }

    /** The insulin stored for a record-only commit (no pump command at all). */
    private suspend fun recorded(): Double {
        val bs = argumentCaptor<BS>()
        verify(persistenceLayer).insertOrUpdateBolus(bs.capture(), any(), any(), anyOrNull())
        verify(commandQueue, never()).bolus(anyOrNull())
        return bs.lastValue.amount
    }

    private suspend fun commitWizard(b: Both) =
        assertThat(wizardExecutor.commit(b.prepared.id, false, Sources.WizardDialog, "label")).isEqualTo(ActionProgress.Applied)

    private suspend fun commitBatch(b: Both) =
        assertThat(batchExecutor.commit(b.prepared.id, Sources.InsulinDialog, "label")).isEqualTo(ActionProgress.Applied)

    /** offered == the BOLUS line (2 decimals as text) == what the pump is asked for (the same double, exactly). */
    private suspend fun assertWizardOfferIsDelivered(b: Both, offered: Double) {
        assertThat(fields(b).offered).isEqualTo(offered)
        assertThat(bolusLineUnits(b)!!).isWithin(1e-9).of(offered)
        commitWizard(b)
        assertThat(deliveredByPump()).isEqualTo(offered)
    }

    @Test fun hooks_stockWizardMeal() = runTest {
        val b = wizard(dialogInputs(carbs = 40))
        assertThat(fields(b)).isEqualTo(Fields(4.0, 4.0, 40, false))
        assertWizardOfferIsDelivered(b, 4.0)
    }

    @Test fun hooks_stockWizardCapped() = runTest {
        val b = wizard(dialogInputs(bg = 111.25, carbs = 60))
        assertThat(fields(b)).isEqualTo(Fields(6.0, 6.25, 60, false))
        // Preview.insulin keeps its own meaning (before the cap); the new field is the capped dose.
        assertThat(b.preview.insulin).isEqualTo(6.25)
        assertWizardOfferIsDelivered(b, 6.0)
    }

    @Test fun hooks_stockWizardPercentage() = runTest {
        val b = wizard(dialogInputs(carbs = 40, percentage = 80))
        assertThat(fields(b)).isEqualTo(Fields(3.2, 3.2, 40, false))
        assertWizardOfferIsDelivered(b, 3.2)
    }

    /** A constraint that floors to a coarser step than the wizard rounds to: 3.25 U → 3.2 U everywhere. */
    @Test fun hooks_stockWizardStepFloor() = runTest {
        constraintStep = 0.1
        val b = wizard(dialogInputs(bg = 111.25, carbs = 30))
        assertThat(fields(b)).isEqualTo(Fields(3.2, 3.25, 30, false))
        assertWizardOfferIsDelivered(b, 3.2)
    }

    @Test fun hooks_stockWizardCarbsOnly() = runTest {
        bolusIob = 2.0
        val b = wizard(dialogInputs(carbs = 10))
        assertThat(fields(b)).isEqualTo(Fields(0.0, 0.0, 10, false))
        assertThat(bolusLineUnits(b)).isNull() // no BOLUS line: nothing for the pump
        commitWizard(b)
        assertThat(deliveredByPump()).isEqualTo(0.0)
    }

    /** offeredInsulin is the normal (non-advisor) dose; the advisor dose stays on its own lines. */
    @Test fun hooks_stockWizardAdvisor() = runTest {
        whenever(preferences.get(BooleanKey.OverviewUseBolusAdvisor)).thenReturn(true)
        val b = wizard(dialogInputs(bg = 190.0, carbs = 30))
        assertThat(b.prepared.advisorApplies).isTrue()
        assertThat(fields(b)).isEqualTo(Fields(5.0, 5.0, 30, false))
        assertWizardOfferIsDelivered(b, 5.0)
    }

    /** The advisor's BOLUS line and its delivery ("correct now, eat later") equal offeredInsulin too. */
    @Test fun hooks_stockWizardAdvisorCommittedAsAdvisor() = runTest {
        whenever(preferences.get(BooleanKey.OverviewUseBolusAdvisor)).thenReturn(true)
        val b = wizard(dialogInputs(bg = 190.0, carbs = 30))
        val offered = fields(b).offered!!
        val advisorLine = b.prepared.advisorLines.first { it.role == ConfirmationRole.BOLUS }
        assertThat(Regex("""(\d+)[.,](\d+)""").find(advisorLine.text)!!.value.replace(',', '.').toDouble()).isWithin(1e-9).of(offered)
        assertThat(wizardExecutor.commit(b.prepared.id, true, Sources.WizardDialog, "label")).isEqualTo(ActionProgress.Applied)
        assertThat(deliveredByPump()).isEqualTo(offered)
    }

    @Test fun hooks_watchWizardWithECarbs() = runTest {
        val inputs = dialogInputs(carbs = 30).copy(eCarbsGrams = 20, eCarbsDelayMinutes = 30, eCarbsDurationHours = 3, source = Sources.Wear)
        val b = wizard(inputs)
        // offeredCarbs = the carbs now (the eCarbs are their own line and stay in wizardDetail).
        assertThat(fields(b)).isEqualTo(Fields(3.0, 3.0, 30, false))
        assertWizardOfferIsDelivered(b, 3.0)
    }

    @Test fun hooks_insulinDialogBolus() = runTest {
        val b = batch(pumpBolus(1.0))
        assertThat(fields(b)).isEqualTo(Fields(1.0, 1.0, 0, false))
        assertThat(bolusLineUnits(b)!!).isWithin(1e-9).of(1.0)
        commitBatch(b)
        assertThat(deliveredByPump()).isEqualTo(1.0)
    }

    @Test fun hooks_insulinDialogCappedWithEatingSoon() = runTest {
        val b = batch(eatingSoon, pumpBolus(6.25))
        assertThat(fields(b)).isEqualTo(Fields(6.0, 6.25, 0, false))
        assertThat(bolusLineUnits(b)!!).isWithin(1e-9).of(6.0)
        commitBatch(b)
        assertThat(deliveredByPump()).isEqualTo(6.0)
    }

    /** The batch parks the constraint's value as it comes (here 12 × 0.1 = 1.2000000000000002): offered is that value. */
    @Test fun hooks_insulinDialogStepFloor() = runTest {
        constraintStep = 0.1
        val b = batch(pumpBolus(1.25))
        val f = fields(b)
        assertThat(f.offered!!).isWithin(1e-9).of(1.2)
        assertThat(f.copy(offered = null)).isEqualTo(Fields(null, 1.25, 0, false))
        assertThat(bolusLineUnits(b)!!).isWithin(1e-9).of(1.2)
        commitBatch(b)
        assertThat(deliveredByPump()).isEqualTo(f.offered)
    }

    /** A pen dose is recorded as typed, above max bolus too (it is not a pump dose): offered = typed = stored. */
    @Test fun hooks_insulinDialogPenRecordAboveMax() = runTest {
        val b = batch(penDose(25.0, minutesAgo = 30))
        assertThat(fields(b)).isEqualTo(Fields(25.0, 25.0, 0, true))
        assertThat(bolusLineUnits(b)!!).isWithin(1e-9).of(25.0)
        commitBatch(b)
        assertThat(recorded()).isEqualTo(25.0)
    }

    @Test fun hooks_widgetQuickBolus() = runTest {
        val b = batch(pumpBolus(0.5, notes = "widget"))
        assertThat(fields(b)).isEqualTo(Fields(0.5, 0.5, 0, false))
        assertThat(bolusLineUnits(b)!!).isWithin(1e-9).of(0.5)
        commitBatch(b)
        assertThat(deliveredByPump()).isEqualTo(0.5)
    }

    @Test fun hooks_watchBolusWithCarbs() = runTest {
        val bolus = BatchAction.Bolus(insulin = 1.5, carbs = 15, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = false, notes = "", timestamp = 0L, iCfg = null)
        val b = both(batchExecutor.prepare(listOf(bolus), Sources.Wear, "label"))
        assertThat(fields(b)).isEqualTo(Fields(1.5, 1.5, 15, false))
        assertThat(bolusLineUnits(b)!!).isWithin(1e-9).of(1.5)
        assertThat(batchExecutor.commit(b.prepared.id, Sources.Wear, "label")).isEqualTo(ActionProgress.Applied)
        assertThat(deliveredByPump()).isEqualTo(1.5)
    }

    @Test fun hooks_tempTargetOnly_statesNothing() = runTest {
        assertThat(fields(batch(eatingSoon))).isEqualTo(Fields(null, null, null, null))
    }

    @Test fun hooks_quickWizard_statesNothing() = runTest {
        assertThat(fields(quickWizard())).isEqualTo(Fields(null, null, null, null))
    }

    private companion object {

        const val GOLDEN_WIZARD_MEAL =
            "insulin=4.0 carbs=40 lines=[BOLUS:Bolus: 4.00 U | CARBS:Carbs: 40 g] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=4.0, unclampedInsulin=4.0, carbs=40, insulinFromBG=0.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=4.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)" +
                " | prepared lines=[BOLUS:Bolus: 4.00 U | CARBS:Carbs: 40 g] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=4.0, unclampedInsulin=4.0, carbs=40, insulinFromBG=0.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=4.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)"
        const val GOLDEN_WIZARD_CAPPED =
            "insulin=6.25 carbs=60 lines=[BOLUS:Bolus: 6.00 U | CARBS:Carbs: 60 g | WARNING:Bolus constraint applied: 6.25 U to 6.00 U] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=6.25, unclampedInsulin=6.0, carbs=60, insulinFromBG=0.25, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=6.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)" +
                " | prepared lines=[BOLUS:Bolus: 6.00 U | CARBS:Carbs: 60 g | WARNING:Bolus constraint applied: 6.25 U to 6.00 U] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=6.25, unclampedInsulin=6.0, carbs=60, insulinFromBG=0.25, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=6.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)"
        const val GOLDEN_WIZARD_PERCENT =
            "insulin=3.2 carbs=40 lines=[BOLUS:Bolus: 3.20 U (80%) | CARBS:Carbs: 40 g] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=3.2, unclampedInsulin=3.2, carbs=40, insulinFromBG=0.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=4.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=80, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)" +
                " | prepared lines=[BOLUS:Bolus: 3.20 U (80%) | CARBS:Carbs: 40 g] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=3.2, unclampedInsulin=3.2, carbs=40, insulinFromBG=0.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=4.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=80, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)"
        const val GOLDEN_WIZARD_CARBS_ONLY =
            "insulin=0.0 carbs=10 lines=[CARBS:Carbs: 10 g] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=0.0, unclampedInsulin=-1.0, carbs=10, insulinFromBG=0.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=1.0, insulinFromBolusIOB=2.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)" +
                " | prepared lines=[CARBS:Carbs: 10 g] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=0.0, unclampedInsulin=-1.0, carbs=10, insulinFromBG=0.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=1.0, insulinFromBolusIOB=2.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)"
        const val GOLDEN_WIZARD_ADVISOR =
            "insulin=5.0 carbs=30 lines=[BOLUS:Bolus: 5.00 U | CARBS:Carbs: 30 g] advisor=true advisorLines=[BOLUS:Bolus: 5.00 U | INFO:Run alarm when is time to eat] detail=WizardDetail(totalInsulin=5.0, unclampedInsulin=5.0, carbs=30, insulinFromBG=2.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=3.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)" +
                " | prepared lines=[BOLUS:Bolus: 5.00 U | CARBS:Carbs: 30 g] advisor=true advisorLines=[BOLUS:Bolus: 5.00 U | INFO:Run alarm when is time to eat] detail=WizardDetail(totalInsulin=5.0, unclampedInsulin=5.0, carbs=30, insulinFromBG=2.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=3.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)"
        const val GOLDEN_WATCH_WIZARD =
            "insulin=3.0 carbs=30 lines=[BOLUS:Bolus: 3.00 U | CARBS:Carbs: 30 g | INFO:eCarbs 20 g / 3 h (+30 min)] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=3.0, unclampedInsulin=3.0, carbs=30, insulinFromBG=0.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=3.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=20, eCarbsDelayMinutes=30, eCarbsDurationHours=3, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)" +
                " | prepared lines=[BOLUS:Bolus: 3.00 U | CARBS:Carbs: 30 g | INFO:eCarbs 20 g / 3 h (+30 min)] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=3.0, unclampedInsulin=3.0, carbs=30, insulinFromBG=0.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=3.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=20, eCarbsDelayMinutes=30, eCarbsDurationHours=3, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)"
        const val GOLDEN_INSULIN_DIALOG =
            "insulin=1.0 carbs=0 lines=[BOLUS:Bolus: 1.00 U] advisor=false advisorLines=[] detail=null" +
                " | prepared lines=[BOLUS:Bolus: 1.00 U] advisor=false advisorLines=[] detail=null"
        const val GOLDEN_INSULIN_DIALOG_CAPPED_TT =
            "insulin=6.0 carbs=0 lines=[BOLUS:Bolus: 6.00 U | WARNING:Bolus constraint applied: 6.25 U to 6.00 U | TEMP_TARGET:Temporary target: 90.0 mg/dL | NORMAL:Duration: 45 min | NORMAL:Reason: Eating Soon] advisor=false advisorLines=[] detail=null" +
                " | prepared lines=[BOLUS:Bolus: 6.00 U | WARNING:Bolus constraint applied: 6.25 U to 6.00 U | TEMP_TARGET:Temporary target: 90.0 mg/dL | NORMAL:Duration: 45 min | NORMAL:Reason: Eating Soon] advisor=false advisorLines=[] detail=null"
        const val GOLDEN_PEN_RECORD =
            "insulin=25.0 carbs=0 lines=[BOLUS:Bolus: 25.00 U | WARNING:Bolus will be recorded only (not delivered by pump) | NORMAL:Selected Insulin: Fiasp] advisor=false advisorLines=[] detail=null" +
                " | prepared lines=[BOLUS:Bolus: 25.00 U | WARNING:Bolus will be recorded only (not delivered by pump) | NORMAL:Selected Insulin: Fiasp] advisor=false advisorLines=[] detail=null"
        const val GOLDEN_WIDGET =
            "insulin=0.5 carbs=0 lines=[BOLUS:Bolus: 0.50 U | NORMAL:Notes: widget] advisor=false advisorLines=[] detail=null" +
                " | prepared lines=[BOLUS:Bolus: 0.50 U | NORMAL:Notes: widget] advisor=false advisorLines=[] detail=null"
        const val GOLDEN_WATCH_BOLUS =
            "insulin=1.5 carbs=15 lines=[BOLUS:Bolus: 1.50 U | CARBS:Carbs: 15 g] advisor=false advisorLines=[] detail=null" +
                " | prepared lines=[BOLUS:Bolus: 1.50 U | CARBS:Carbs: 15 g] advisor=false advisorLines=[] detail=null"
        const val GOLDEN_TT_ONLY =
            "insulin=0.0 carbs=0 lines=[TEMP_TARGET:Target: 90.0 mg/dL | NORMAL:Duration: 45 min | NORMAL:Reason: Eating Soon] advisor=false advisorLines=[] detail=null" +
                " | prepared lines=[TEMP_TARGET:Target: 90.0 mg/dL | NORMAL:Duration: 45 min | NORMAL:Reason: Eating Soon] advisor=false advisorLines=[] detail=null"
        const val GOLDEN_QUICK_WIZARD =
            "insulin=2.0 carbs=20 lines=[] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=2.0, unclampedInsulin=2.0, carbs=20, insulinFromBG=0.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=2.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)" +
                " | prepared lines=[] advisor=false advisorLines=[] detail=WizardDetail(totalInsulin=2.0, unclampedInsulin=2.0, carbs=20, insulinFromBG=0.0, insulinFromTrend=0.0, insulinFromCOB=0.0, insulinFromCarbs=2.0, insulinFromBolusIOB=0.0, insulinFromBasalIOB=0.0, includeBolusIOB=true, includeBasalIOB=true, percentageCorrection=100, cob=0.0, tempTargetLabel=null, ic=10.0, sens=45.0, eCarbsGrams=0, eCarbsDelayMinutes=0, eCarbsDurationHours=0, carbTimeMinutes=0, alarm=false, maxBolus=6.0, bolusStep=0.05)"
    }
}
