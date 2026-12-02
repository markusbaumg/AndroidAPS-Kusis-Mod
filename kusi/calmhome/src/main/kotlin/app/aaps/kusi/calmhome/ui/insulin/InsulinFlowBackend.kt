package app.aaps.kusi.calmhome.ui.insulin

import app.aaps.core.data.model.CarbsType
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.bolus.MasterActionExecutor
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.kusi.calmhome.model.insulin.CalmBatchActions
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import kotlinx.coroutines.flow.StateFlow

/**
 * KUSI: insulin flow. The stock calculator view model as the flow uses it (one per open flow, ENGINEERING_PLAN D8). The
 * real one wraps `WizardDialogViewModel` and its hooks (H8); tests use a fake. Every setter is the view model's own.
 */
interface WizardPort {

    val state: StateFlow<WizardDialogUiState>

    fun updateCarbs(value: Int)
    fun updateBg(value: Double)
    fun toggleBg(checked: Boolean)
    fun toggleTT(checked: Boolean)
    fun toggleTrend(checked: Boolean)
    fun toggleCOB(checked: Boolean)
    fun updatePercentage(value: Int)
    fun updateDirectCorrection(value: Double)
    fun updateCarbTime(value: Int)
    fun toggleAlarm(checked: Boolean)
    fun updateCarbsType(value: CarbsType)
    fun selectProfile(index: Int)

    /** the stock `hasAction()`: something to send */
    fun hasAction(): Boolean

    /** H8 `prepareManualWizard()`: the same WizardInputs as the stock OK */
    suspend fun prepare(): ActionProgress

    /** H8 `commitManualWizard()`: commit once, then the stock reminder cleanup */
    suspend fun commit(prepared: ActionProgress.Prepared, asAdvisor: Boolean): ActionProgress

    /** H8 `discardManualWizard()` */
    fun discard(id: Long)

    /** the view model's store is cleared (after the last discard) */
    fun close()

    /**
     * KUSI: calm wizard. H8's `wizardInputs(state)`: the inputs a prepare of [s] would send. The calm sheet shows a
     * result only while its tag (H9 `resultInputs`) equals this, so it never shows a number for other inputs
     */
    fun inputsOf(s: WizardDialogUiState): MasterActionExecutor.WizardInputs
}

/** An insulin the pen screen offers (the stock insulin list) */
data class PenInsulin(val label: String, val index: Int)

/**
 * KUSI: insulin flow. Everything else the flow needs from AAPS, as narrow functions so the controller is a unit test.
 * The real implementation is [app.aaps.kusi.calmhome.host.InsulinFlowDeps].
 */
interface InsulinFlowBackend {

    /** a fresh calculator view model for one open flow (empty fields: 0 g) */
    fun newWizard(): WizardPort

    /** `BatchExecutor.prepare(actions, Sources.InsulinDialog, bolus)`: the stock insulin dialog's prepare */
    suspend fun prepareBatch(actions: List<BatchAction>): ActionProgress

    /** `BatchExecutor.commit(id, Sources.InsulinDialog, bolus)` */
    suspend fun commitBatch(id: Long): ActionProgress

    fun discardBatch(id: Long)

    /** the stock insulin dialog's reminder cleanup after an applied bolus */
    fun removeBolusReminder()

    /** `ConcentrationHelper.bolusStep(amount)` */
    fun bolusStep(amount: Double): Double

    /** `ConstraintsChecker.getMaxBolusAllowed().value()` (may be ≤ 0: the callers fall back to [hardLimit]) */
    fun maxBolus(): Double

    /** `HardLimits.maxBolus()`: the limit SafetyPlugin caps every bolus with */
    fun hardLimit(): Double

    /** the stock eating-soon preset; null when this phone's role cannot set a temp target */
    fun eatingSoon(): CalmBatchActions.EatingSoon?

    /** the configured insulins and the index of the running one */
    suspend fun penInsulins(): Pair<List<PenInsulin>, Int>

    /** the actions for a pen dose of [amount] at [timestamp] with insulin [index] (iCfg resolved here) */
    suspend fun penActions(amount: Double, timestamp: Long, index: Int?): List<BatchAction>

    /** the widget input on fresh data at the end of the hold; null on a client (the master checks in confirm) */
    suspend fun holdEndSnapshot(): HoldSnapshot?

    /** the newest reading's time (`LastBgData.lastBg()`) */
    fun lastBgTimestamp(): Long?

    fun now(): Long

    val isClient: Boolean

    /**
     * KUSI: calm wizard (build 1615, dosing review R11, recommended): one line in AAPS's log (UI tag): a start value
     * applied, withheld or taken back, with its reason, for a read-only review of the thresholds. Log only
     */
    fun log(message: String) = Unit

    data class HoldSnapshot(val input: WidgetLogic.BolusInput, val newestBolus: Pair<Long, Long>?)
}
