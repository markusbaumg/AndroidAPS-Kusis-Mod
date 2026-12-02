package app.aaps.kusi.calmhome.ui.insulin

import android.content.Context
import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.model.CarbsType
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.ui.ConfirmationLine
import app.aaps.core.data.ui.ConfirmationRole
import app.aaps.core.interfaces.InterfacesStringIds
import app.aaps.core.interfaces.InterfacesStrings
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.ui.CoreUiStringIds
import app.aaps.core.ui.CoreUiStrings
import app.aaps.kusi.calmhome.model.insulin.CalmBatchActions
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import app.aaps.ui.compose.wizardDialog.withNewReading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * The synthetic AAPS behind the insulin flow's renders ([InsulinFlowRenderTest]), profile "Generic ABC": IC 10 g/U,
 * calculator ISF 2,5 mmol/L/U, target 5,5, max bolus 6,00, max carbs 48 g, hard limit 17, pod step 0,05.
 *
 * Unlike [FakeInsulinFlowBackend] it writes the master's lines in the phone's language with AAPS's own strings
 * (`confirmation_line`, `bolus`, `format_insulin_units`, `bolus_constraint_applied_warn`, `bolus_recorded_only`,
 * `selected_insulin`), and its calculator counts active insulin, so the frames read like the real flow: "Bolus: 4,00 IE".
 * A new reading ([newReading]) reaches the calculator as in the real flow: the stock `WizardDialogViewModel.followNewReading`
 * applies the stock `withNewReading` (unless the glucose was edited) and recalculates (build panel M1).
 * The arithmetic below only makes believable numbers for a picture; it is test data, never used to dose.
 */
class RenderInsulinBackend(
    private val context: Context,
    private val clock: Long,
    /** the home's glucose (mmol/L) the calculator starts with */
    bgMmol: Double,
    private val bolusIob: Double,
    private val basalIob: Double,
    private val cob: Double,
    lastBgAt: Long?,
    private val newestBolus: Pair<Long, Long>?,
    private val advisor: Boolean = false,
    private val client: Boolean = false
) : InsulinFlowBackend {

    /** build 1615: settable, a lower max bolus withholds an insulin start value (frame "start_near_max") */
    var maxBolusValue = 6.0
    val hardLimitValue = 17.0
    val step = 0.05
    private var nextId = 500L

    /** the newest reading (mmol/L): the master's snapshot at the end of the hold reads it */
    private var bgMmol: Double = bgMmol

    /** the newest reading's time: a calculator opened later starts from it (the stock `initialize`, H9 readingAt) */
    private var lastBgAt: Long? = lastBgAt
    private val wizards = mutableListOf<RenderWizard>()

    /**
     * A new sensor reading while the flow is open, as AAPS delivers it to the open calculator: the stock
     * `withNewReading` (the field follows unless the user edited it), then a recalculation (M1)
     */
    fun newReading(mmol: Double, at: Long? = null) {
        bgMmol = mmol
        if (at != null) lastBgAt = at
        wizards.forEach { it.followNewReading(mmol, at) }
    }

    /** the open calculator's answer (for the render's own checks) */
    fun wizardAnswer(): Double = wizards.lastOrNull()?.state?.value?.insulinAfterConstraints ?: 0.0

    /** KUSI: calm wizard: the open calculator's state (for the render's own checks) */
    fun wizardState(): WizardDialogUiState? = wizards.lastOrNull()?.state?.value

    /** KUSI: calm wizard (R10-1 test): when set, a prepare waits for it (AAPS still checking) */
    var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    val committed = mutableListOf<Long>()
    val discarded = mutableListOf<Long>()

    /** AAPS's own string, through the same id maps as `stringResource(TextRef)`, so Android picks the language */
    private fun gs(ref: TextRef, vararg args: Any): String {
        val id = when (ref) {
            is TextRef.AndroidRes -> ref.id
            is TextRef.Named      -> when (ref.owner) {
                "interfaces" -> InterfacesStringIds.idOf(ref.name)
                "coreUi"     -> CoreUiStringIds.idOf(ref.name)
                else         -> null
            }

            is TextRef.Literal    -> null
        } ?: error("no id for $ref")
        return context.getString(id, *args)
    }

    /** A master line "Label: value", exactly as `confirmation_line` joins them */
    private fun line(role: ConfirmationRole, label: TextRef, value: String) = ConfirmationLine(role, gs(InterfacesStrings.confirmation_line, gs(label), value))

    fun bolusLine(insulin: Double) = line(ConfirmationRole.BOLUS, InterfacesStrings.bolus, gs(InterfacesStrings.format_insulin_units, insulin))
    fun carbsLine(carbs: Int) = line(ConfirmationRole.CARBS, InterfacesStrings.carbs, gs(InterfacesStrings.format_carbs, carbs))
    fun limitLine(requested: Double, offered: Double) = ConfirmationLine(ConfirmationRole.WARNING, gs(InterfacesStrings.bolus_constraint_applied_warn, requested, offered))

    /** every prepare (calculator or batch) takes one id: the render tests count them */
    var prepares = 0
        private set

    fun newId(): Long = nextId++.also { prepares++ }

    override fun newWizard(): WizardPort = RenderWizard(
        this,
        WizardDialogUiState(
            initialized = true, bg = bgMmol, maxCarbs = 48, maxBolus = maxBolusValue, bolusStep = step, units = GlucoseUnit.MMOL,
            isf = 2.5, ic = 10.0, useBg = true, useIOB = true, hasBgData = lastBgAt != null, targetBGLow = 5.5, targetBGHigh = 5.5,
            currentCOB = cob, totalIOB = -(bolusIob + basalIob), useBolusAdvisor = advisor,
            // KUSI: calm wizard (H9): the reading the field follows is the home's; as the stock `initialize`, none when it
            // is older than 9 minutes (`actualStatusBg()` is null then: dosing review R10-2)
            readingAt = lastBgAt?.takeIf { clock - it <= FakeInsulinFlowBackend.STALE_MS }
        ),
        bolusIob, basalIob, advisor
    ).also { wizards += it }

    override suspend fun prepareBatch(actions: List<BatchAction>): ActionProgress {
        gate?.await()
        val b = actions.filterIsInstance<BatchAction.Bolus>().single()
        val offered = if (b.recordOnly) b.insulin else min(b.insulin, maxBolusValue)
        val lines = buildList {
            add(bolusLine(offered))
            if (b.recordOnly) {
                add(ConfirmationLine(ConfirmationRole.WARNING, gs(InterfacesStrings.bolus_recorded_only)))
                add(ConfirmationLine(ConfirmationRole.NORMAL, gs(CoreUiStrings.selected_insulin, "Fiasp")))
            } else if (b.insulin > offered + 0.0005) add(limitLine(b.insulin, offered))
        }
        return ActionProgress.Prepared(
            id = newId(), lines = lines, offeredInsulin = offered, requestedInsulin = b.insulin, offeredCarbs = 0, recordOnly = b.recordOnly
        )
    }

    override suspend fun commitBatch(id: Long): ActionProgress = ActionProgress.Applied.also { committed += id }
    override fun discardBatch(id: Long) {
        discarded += id
    }

    override fun removeBolusReminder() = Unit
    override fun bolusStep(amount: Double): Double = step
    override fun maxBolus(): Double = maxBolusValue
    override fun hardLimit(): Double = hardLimitValue
    override fun eatingSoon(): CalmBatchActions.EatingSoon = CalmBatchActions.EatingSoon(5.0 * Constants.MMOLL_TO_MGDL, 45)
    override suspend fun penInsulins(): Pair<List<PenInsulin>, Int> = listOf(PenInsulin("Fiasp", 0), PenInsulin("Lyumjev", 1)) to 0
    override suspend fun penActions(amount: Double, timestamp: Long, index: Int?): List<BatchAction> = CalmBatchActions.pen(amount, timestamp, null)
    override suspend fun holdEndSnapshot(): InsulinFlowBackend.HoldSnapshot = InsulinFlowBackend.HoldSnapshot(
        WidgetLogic.BolusInput(
            aps = true, appInitialized = true, pumpInitialized = true, suspended = false, bolusInQueue = false,
            bgMgdl = bgMmol * Constants.MMOLL_TO_MGDL, bgTimestamp = lastBgAt, now = clock, lastBolusAt = newestBolus?.second
        ),
        newestBolus
    )

    override fun lastBgTimestamp(): Long? = lastBgAt
    override fun now(): Long = clock
    override val isClient: Boolean get() = client
}

/**
 * The stock calculator as a port, with a picture-only sum of BolusWizard's parts (carbs, glucose, active insulin) in AAPS 4's
 * convention: the IOB fields positive and subtracted, the percentage on the suggestions only (BolusWizard.doCalc)
 */
class RenderWizard(
    private val backend: RenderInsulinBackend,
    initial: WizardDialogUiState,
    private val bolusIob: Double,
    private val basalIob: Double,
    private val advisor: Boolean
) : WizardPort {

    private val flow = MutableStateFlow(recalc(initial))
    override val state: StateFlow<WizardDialogUiState> = flow

    private fun set(f: (WizardDialogUiState) -> WizardDialogUiState) = flow.update { recalc(f(it)) }

    /** the stock `followNewReading`: `withNewReading` (a no-op once the glucose was edited), then `recalculate()` */
    fun followNewReading(mmol: Double, at: Long? = null) = set { s -> s.withNewReading(mmol, 0).let { if (it.bgEdited) it else it.copy(readingAt = at ?: it.readingAt) } }

    /** KUSI: calm wizard: the result with H9's tag */
    private fun recalc(s: WizardDialogUiState): WizardDialogUiState = H9Emulation.tag(s, calc(s))

    private fun calc(s: WizardDialogUiState): WizardDialogUiState {
        // as the stock view model: the calculator counts the carbs eaten now (Kuchen, Pizza: the rest is AAPS's eCarbs;
        // dosing review R10-4)
        val fromCarbs = s.carbsType.carbsNow(s.carbs) / s.ic
        val fromBg = when {
            !s.useBg                -> 0.0
            s.bg > s.targetBGHigh   -> (s.bg - s.targetBGHigh) / s.isf
            s.bg < s.targetBGLow    -> (s.bg - s.targetBGLow) / s.isf
            else                    -> 0.0
        }
        // AAPS 4's sign (BolusWizard.kt:244-248): the IOB fields are the positive active insulin, the total subtracts them
        val fromBolusIob = if (s.useIOB) bolusIob else 0.0
        val fromBasalIob = if (s.useIOB) basalIob else 0.0
        val fromCob = if (s.useCOB) s.currentCOB / s.ic else 0.0
        // AAPS 4 (#2561): the percentage scales the suggestions (carbs, glucose, COB), never the active insulin or the correction
        val scaled = fromCarbs + fromBg + fromCob
        val unscaled = -(fromBolusIob + fromBasalIob) + s.directCorrection
        val before = scaled + unscaled
        val raw = scaled * s.percentage / 100.0 + unscaled
        val total = if (raw <= 0.0) 0.0 else (raw / s.bolusStep).roundToLong() * s.bolusStep
        val after = min(total, s.maxBolus)
        return s.copy(
            insulinFromCarbs = fromCarbs, insulinFromBG = fromBg, insulinFromCOB = fromCob, insulinFromBolusIOB = fromBolusIob,
            insulinFromBasalIOB = fromBasalIob, insulinFromCorrection = s.directCorrection, totalInsulin = total, totalBeforePercentage = before,
            totalIOB = -(fromBolusIob + fromBasalIob),
            insulinAfterConstraints = after, constraintApplied = total > s.maxBolus + 0.0005, carbsEquivalent = if (raw < 0.0) -raw * s.ic else 0.0,
            hasResult = true, okVisible = s.carbs > 0 || after > 0.0
        )
    }

    override fun updateCarbs(value: Int) = set { it.copy(carbs = value.coerceIn(0, it.maxCarbs)) }
    override fun updateBg(value: Double) = set { it.copy(bg = value, bgEdited = true) }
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
        val s = flow.value
        val insulin = s.insulinAfterConstraints
        val lines = buildList {
            if (insulin > 0.0) add(backend.bolusLine(insulin))
            if (s.carbs > 0) add(backend.carbsLine(s.carbs))
            if (abs(insulin - s.totalInsulin) > s.bolusStep) add(backend.limitLine(s.totalInsulin, insulin))
        }
        return ActionProgress.Prepared(
            id = backend.newId(), lines = lines, advisorApplies = advisor && s.carbs > 0,
            advisorLines = if (advisor) listOf(backend.bolusLine(insulin)) else emptyList(),
            offeredInsulin = insulin, requestedInsulin = s.totalInsulin, offeredCarbs = s.carbs, recordOnly = false
        )
    }

    override suspend fun commit(prepared: ActionProgress.Prepared, asAdvisor: Boolean): ActionProgress = ActionProgress.Applied.also { backend.committed += prepared.id }
    override fun discard(id: Long) {
        backend.discarded += id
    }

    override fun close() = Unit

    override fun inputsOf(s: WizardDialogUiState) = H9Emulation.inputsOf(s)
}
