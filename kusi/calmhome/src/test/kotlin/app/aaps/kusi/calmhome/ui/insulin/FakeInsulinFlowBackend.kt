package app.aaps.kusi.calmhome.ui.insulin

import app.aaps.core.data.model.CarbsType
import app.aaps.core.data.ui.ConfirmationLine
import app.aaps.core.data.ui.ConfirmationRole
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.kusi.calmhome.model.insulin.CalmBatchActions
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import app.aaps.ui.compose.wizardDialog.withNewReading
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * A synthetic AAPS for the insulin flow's tests (profile "Generic ABC": IC 10, ISF 2,5 mmol/L, target 5,5, max bolus 6,00,
 * hard limit 17, step 0,05). It records every prepare, commit and discard, so a test can prove the id that is committed
 * is the one shown, and that every exit discards it exactly once. Nothing here doses.
 */
class FakeInsulinFlowBackend(var clock: Long = 1_800_000_000_000L) : InsulinFlowBackend {

    companion object {

        /** the stock calculator takes no sensor reading older than this (`actualStatusBg`, 9 minutes) */
        const val STALE_MS = 9 * 60_000L
    }

    var maxBolusValue = 6.0
    var hardLimitValue = 17.0
    var step = 0.05
    var initial = WizardDialogUiState(
        initialized = true, bg = 7.4, maxCarbs = 120, maxBolus = 6.0, bolusStep = 0.05, isf = 2.5, ic = 10.0, useBg = true, useIOB = true,
        hasBgData = true, targetBGLow = 5.5, targetBGHigh = 5.5
    )
    val wizards = mutableListOf<FakeWizard>()

    /** the master's answer to a batch prepare (null = built from the actions as the master would) */
    var batchAnswer: ((List<BatchAction>) -> ActionProgress)? = null

    /** when set, a prepare waits for it (a late prepare) */
    var gate: CompletableDeferred<Unit>? = null
    var nextId = 100L
    val prepared = mutableListOf<List<BatchAction>>()
    val committedBatch = mutableListOf<Long>()
    val discardedBatch = mutableListOf<Long>()
    var reminderRemoved = 0
    var commitAnswer: ActionProgress = ActionProgress.Applied
    var snapshot: InsulinFlowBackend.HoldSnapshot? = null
    var snapshotFails = false
    var newestBolus: Pair<Long, Long>? = 7L to clock - 40 * 60_000L
    var lastBg: Long? = clock - 2 * 60_000L
    var client = false

    /** AAPS without any insulin configuration: the pen batch cannot be built (the real deps return no actions, F9) */
    var penNoInsulin = false

    // KUSI: calm wizard (dosing review R10-2): as the stock `initialize`, a reading older than 9 minutes is no reading
    // for the calculator (`actualStatusBg()` is null): its readingAt is null
    override fun newWizard(): WizardPort = FakeWizard(this, initial.let { s -> if (s.readingAt?.let { clock - it > STALE_MS } == true) s.copy(readingAt = null) else s })
        .also { wizards += it }

    override suspend fun prepareBatch(actions: List<BatchAction>): ActionProgress {
        gate?.await()
        prepared += actions
        batchAnswer?.let { return it(actions) }
        val b = actions.filterIsInstance<BatchAction.Bolus>().single()
        val offered = if (b.recordOnly) b.insulin else min(b.insulin, maxBolusValue)
        return ActionProgress.Prepared(
            id = nextId++, lines = linesFor(offered, 0, b.recordOnly), offeredInsulin = offered, requestedInsulin = b.insulin, offeredCarbs = 0,
            recordOnly = b.recordOnly
        )
    }

    override suspend fun commitBatch(id: Long): ActionProgress = commitAnswer.also { committedBatch += id }
    override fun discardBatch(id: Long) {
        discardedBatch += id
    }

    override fun removeBolusReminder() {
        reminderRemoved++
    }

    override fun bolusStep(amount: Double): Double = step
    override fun maxBolus(): Double = maxBolusValue
    override fun hardLimit(): Double = hardLimitValue
    override fun eatingSoon(): CalmBatchActions.EatingSoon = CalmBatchActions.EatingSoon(90.0, 45)
    override suspend fun penInsulins(): Pair<List<PenInsulin>, Int> = listOf(PenInsulin("Fiasp", 0), PenInsulin("Lyumjev", 1)) to 0
    override suspend fun penActions(amount: Double, timestamp: Long, index: Int?): List<BatchAction> =
        if (penNoInsulin) emptyList() else CalmBatchActions.pen(amount, timestamp, null)
    override suspend fun holdEndSnapshot(): InsulinFlowBackend.HoldSnapshot? {
        if (snapshotFails) error("no snapshot")
        return snapshot ?: InsulinFlowBackend.HoldSnapshot(
            WidgetLogic.BolusInput(
                aps = true, appInitialized = true, pumpInitialized = true, suspended = false, bolusInQueue = false, bgMgdl = 133.0,
                bgTimestamp = lastBg, now = clock, lastBolusAt = newestBolus?.second
            ),
            newestBolus
        )
    }

    override fun lastBgTimestamp(): Long? = lastBg
    override fun now(): Long = clock
    override val isClient: Boolean get() = client

    /** build 1615: the log lines (start values applied, withheld, taken back) */
    val logs = mutableListOf<String>()
    override fun log(message: String) {
        logs += message
    }

    /** The master's lines: a BOLUS line exactly as `format_insulin_units` writes it (en), carbs, the record-only warning */
    fun linesFor(insulin: Double, carbs: Int, recordOnly: Boolean): List<ConfirmationLine> = buildList {
        if (insulin > 0.0) add(ConfirmationLine(ConfirmationRole.BOLUS, "Bolus: " + String.format(Locale.US, "%.2f U", insulin)))
        if (carbs > 0) add(ConfirmationLine(ConfirmationRole.CARBS, "Carbs: $carbs g"))
        if (recordOnly) add(ConfirmationLine(ConfirmationRole.WARNING, "Bolus will be recorded only (not delivered by pump)"))
    }
}

/** The stock calculator view model as a port: a synthetic BolusWizard (carbs / IC 10 + correction), clamped as the stock one */
class FakeWizard(private val backend: FakeInsulinFlowBackend, initial: WizardDialogUiState) : WizardPort {

    private val flow = MutableStateFlow(recalc(initial))
    override val state: StateFlow<WizardDialogUiState> = flow
    var closed = false
    val discarded = mutableListOf<Long>()
    val committed = mutableListOf<Pair<Long, Boolean>>()
    var prepares = 0

    /** the master's wizard answer (null = from the state) */
    var answer: ((WizardDialogUiState) -> ActionProgress)? = null
    var advisor = false

    /**
     * KUSI: calm wizard. While true, an input change is written at once and its result only on [release], as the stock
     * view model writes `carbs` before its recalculation ends (§23.29 W4)
     */
    var holdResults = false

    fun set(f: (WizardDialogUiState) -> WizardDialogUiState) = flow.update { if (holdResults) f(it) else recalc(f(it)) }

    /** the held calculation ends: its result for the inputs now */
    fun release() = flow.update { recalc(it) }

    /** A new sensor reading, as the stock `followNewReading` applies it: the stock `withNewReading`, then a recalculation */
    fun newReading(bg: Double, at: Long? = null) = set { s -> s.withNewReading(bg, 0).let { if (it.bgEdited) it else it.copy(readingAt = at ?: it.readingAt) } }

    private fun recalc(s: WizardDialogUiState): WizardDialogUiState = H9Emulation.tag(s, calc(s))

    private fun calc(s: WizardDialogUiState): WizardDialogUiState {
        // as the stock view model: the carbs eaten now (Kuchen, Pizza: the rest is AAPS's eCarbs; dosing review R10-4)
        val fromCarbs = s.carbsType.carbsNow(s.carbs) / 10.0
        val fromBg = if (s.useBg) (s.bg - 5.5) / 2.5 else 0.0
        // as AAPS 4's BolusWizard (#2561): the percentage scales the suggestions, never the correction
        val total = (fromCarbs + fromBg) * s.percentage / 100.0 + s.directCorrection
        val capped = max(0.0, min(total, s.maxBolus))
        return s.copy(
            insulinFromCarbs = fromCarbs, insulinFromBG = fromBg, insulinFromCorrection = s.directCorrection, totalInsulin = total,
            totalBeforePercentage = fromCarbs + fromBg + s.directCorrection, insulinAfterConstraints = capped,
            constraintApplied = total > s.maxBolus, carbsEquivalent = if (total < 0) -total * 10.0 else 0.0
        )
    }

    override fun updateCarbs(value: Int) = set { it.copy(carbs = value.coerceIn(0, it.maxCarbs)) }
    // as the stock view model: an unchanged value is not "edited"
    override fun updateBg(value: Double) = set { if (it.bg == value) it else it.copy(bg = value, bgEdited = true) }
    override fun toggleBg(checked: Boolean) = set { it.copy(useBg = checked, useTT = if (checked) it.useTT else false) }
    override fun toggleTT(checked: Boolean) = set { it.copy(useTT = checked) }
    override fun toggleTrend(checked: Boolean) = set { it.copy(useTrend = checked) }
    override fun toggleCOB(checked: Boolean) = set { it.copy(useCOB = checked) }
    override fun updatePercentage(value: Int) = set { it.copy(percentage = value) }
    override fun updateDirectCorrection(value: Double) = set { it.copy(directCorrection = value) }
    override fun updateCarbTime(value: Int) = set { it.copy(carbTime = value) }
    override fun toggleAlarm(checked: Boolean) = set { it.copy(alarmChecked = checked) }
    override fun updateCarbsType(value: CarbsType) = set { it.copy(carbsType = value) }
    override fun selectProfile(index: Int) = set { it.copy(selectedProfileIndex = index) }
    override fun hasAction(): Boolean = flow.value.carbs > 0 || flow.value.insulinAfterConstraints > 0.0

    override suspend fun prepare(): ActionProgress {
        backend.gate?.await()
        prepares++
        val s = flow.value
        answer?.let { return it(s) }
        val insulin = s.insulinAfterConstraints
        return ActionProgress.Prepared(
            id = backend.nextId++, lines = backend.linesFor(insulin, s.carbs, false), advisorApplies = advisor,
            advisorLines = backend.linesFor(insulin, 0, false), offeredInsulin = insulin, requestedInsulin = s.totalInsulin,
            offeredCarbs = s.carbs, recordOnly = false
        )
    }

    override suspend fun commit(prepared: ActionProgress.Prepared, asAdvisor: Boolean): ActionProgress {
        committed += prepared.id to asAdvisor
        return backend.commitAnswer
    }

    override fun discard(id: Long) {
        discarded += id
    }

    override fun close() {
        closed = true
    }

    override fun inputsOf(s: WizardDialogUiState) = H9Emulation.inputsOf(s)
}
