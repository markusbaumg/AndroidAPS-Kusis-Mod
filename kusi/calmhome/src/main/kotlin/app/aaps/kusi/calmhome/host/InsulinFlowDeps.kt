package app.aaps.kusi.calmhome.host

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.aaps.core.data.model.CarbsType
import app.aaps.core.data.model.TT
import app.aaps.core.data.ue.Sources
import app.aaps.core.interfaces.InterfacesStrings
import app.aaps.core.interfaces.automation.Automation
import app.aaps.core.interfaces.bolus.MasterActionExecutor
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.bolus.BatchExecutor
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.insulin.ConcentrationHelper
import app.aaps.core.interfaces.insulin.InsulinManager
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.interfaces.tempTargets.ttDurationMinutes
import app.aaps.core.interfaces.tempTargets.ttTargetMgdl
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.kusi.calmhome.model.insulin.CalmBatchActions
import app.aaps.kusi.calmhome.ui.insulin.InsulinFlowBackend
import app.aaps.kusi.calmhome.ui.insulin.PenInsulin
import app.aaps.kusi.calmhome.ui.insulin.WizardPort
import app.aaps.kusi.widget.WidgetBolusFlow
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import app.aaps.ui.compose.wizardDialog.WizardDialogViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * KUSI: insulin flow (ENGINEERING_PLAN §4.1). The real [InsulinFlowBackend]: every call is an existing AAPS path.
 *
 * - The calculator is the stock `WizardDialogViewModel`, a fresh one per open flow in its own [ViewModelStore] (D8),
 *   through its hooks H8 (`prepareManualWizard` / `commitManualWizard` / `discardManualWizard`): the same WizardInputs,
 *   prepare, commit and reminder cleanup as the stock calculator's OK.
 * - Own amount, quick amounts and pen dose go through `BatchExecutor` with the stock insulin dialog's source and label,
 *   built by [CalmBatchActions] as its `buildActions` does (D3: no hook in `InsulinDialogViewModel`).
 * - Limits are read, never set: `ConstraintsChecker.getMaxBolusAllowed`, `HardLimits.maxBolus`, `ConcentrationHelper.bolusStep`.
 * - The end-of-hold snapshot is the kusi widget's own read-only `WidgetBolusFlow.readSnapshot`.
 */
@SingleIn(AppScope::class)
@Inject
class InsulinFlowDeps(
    private val wizardVmFactory: WizardDialogViewModel.Factory,
    private val batchExecutor: BatchExecutor,
    private val constraintChecker: ConstraintsChecker,
    private val hardLimits: HardLimits,
    private val ch: ConcentrationHelper,
    private val automation: Automation,
    private val profileFunction: ProfileFunction,
    private val profileUtil: ProfileUtil,
    private val preferences: Preferences,
    private val insulinManager: InsulinManager,
    private val widgetBolusFlow: WidgetBolusFlow,
    private val lastBgData: LastBgData,
    private val dateUtil: DateUtil,
    private val config: Config,
    private val rh: ResourceHelper,
    val appScope: CoroutineScope,
    private val aapsLogger: AAPSLogger
) : InsulinFlowBackend {

    override fun newWizard(): WizardPort = VmWizard(wizardVmFactory)

    override suspend fun prepareBatch(actions: List<BatchAction>): ActionProgress =
        batchExecutor.prepare(actions, Sources.InsulinDialog, rh.gs(InterfacesStrings.bolus))

    override suspend fun commitBatch(id: Long): ActionProgress =
        batchExecutor.commit(id, Sources.InsulinDialog, rh.gs(InterfacesStrings.bolus))

    override fun discardBatch(id: Long) = batchExecutor.discard(id)

    override fun removeBolusReminder() = automation.removeAutomationEventBolusReminder()

    override fun bolusStep(amount: Double): Double = ch.bolusStep(amount)

    override fun maxBolus(): Double = constraintChecker.getMaxBolusAllowed().value()

    override fun hardLimit(): Double = hardLimits.maxBolus()

    /** The stock preset, converted through the profile's units and back exactly as `InsulinDialogViewModel` does */
    override fun eatingSoon(): CalmBatchActions.EatingSoon {
        val units = profileFunction.getUnits()
        val shown = profileUtil.fromMgdlToUnits(preferences.ttTargetMgdl(TT.Reason.EATING_SOON), units)
        return CalmBatchActions.EatingSoon(profileUtil.convertToMgdl(shown, units), preferences.ttDurationMinutes(TT.Reason.EATING_SOON))
    }

    override suspend fun penInsulins(): Pair<List<PenInsulin>, Int> {
        val list = insulinManager.insulins.toList()
        val running = profileFunction.getRunningOrRequestedICfg()
        val runningIndex = list.indexOfFirst { it.insulinLabel == running?.insulinLabel }.coerceAtLeast(0)
        return list.mapIndexed { i, c -> PenInsulin(c.insulinLabel, i) } to runningIndex
    }

    /**
     * The pen batch with the chosen insulin (stock: `selectedIcfg`, default the running one). Without any insulin
     * configuration nothing is prepared (the flow then refuses in words): the master would log the record-only bolus as
     * not stored and still report it applied, and an unrecorded pen dose under-counts active insulin.
     */
    override suspend fun penActions(amount: Double, timestamp: Long, index: Int?): List<BatchAction> {
        val iCfg = index?.let { insulinManager.insulins.toList().getOrNull(it) } ?: profileFunction.getRunningOrRequestedICfg()
        if (iCfg == null) {
            aapsLogger.warn(LTag.UI, "KUSI insulin flow: no insulin configuration, the pen dose is not prepared")
            return emptyList()
        }
        return CalmBatchActions.pen(amount, timestamp, iCfg)
    }

    override suspend fun holdEndSnapshot(): InsulinFlowBackend.HoldSnapshot? {
        if (config.AAPSCLIENT) return null
        val s = widgetBolusFlow.readSnapshot(0.0, screenLocked = false)
        return InsulinFlowBackend.HoldSnapshot(s.input, s.newestBolus)
    }

    override fun lastBgTimestamp(): Long? = lastBgData.lastBg()?.timestamp

    override fun now(): Long = dateUtil.now()

    override val isClient: Boolean get() = config.AAPSCLIENT

    // KUSI: calm wizard (build 1615, R11): the start values' log lines
    override fun log(message: String) = aapsLogger.info(LTag.UI, "KUSI calm wizard: $message")

    /** The stock calculator view model, alone in its own store; [close] clears the store (D8) */
    private inner class VmWizard(factory: WizardDialogViewModel.Factory) : WizardPort {

        private val store = ViewModelStore()
        private val vm: WizardDialogViewModel =
            ViewModelProvider.create(store, viewModelFactory { initializer { factory.create(SavedStateHandle()) } })[WizardDialogViewModel::class]

        override val state: StateFlow<WizardDialogUiState> get() = vm.uiState
        override fun updateCarbs(value: Int) = vm.updateCarbs(value)
        override fun updateBg(value: Double) = vm.updateBg(value)
        override fun toggleBg(checked: Boolean) = vm.toggleBg(checked)
        override fun toggleTT(checked: Boolean) = vm.toggleTT(checked)
        override fun toggleTrend(checked: Boolean) = vm.toggleTrend(checked)
        override fun toggleCOB(checked: Boolean) = vm.toggleCOB(checked)
        override fun updatePercentage(value: Int) = vm.updatePercentage(value)
        override fun updateDirectCorrection(value: Double) = vm.updateDirectCorrection(value)
        override fun updateCarbTime(value: Int) = vm.updateCarbTime(value)
        override fun toggleAlarm(checked: Boolean) = vm.toggleAlarm(checked)
        override fun updateCarbsType(value: CarbsType) = vm.updateCarbsType(value)
        override fun selectProfile(index: Int) = vm.selectProfile(index)
        override fun hasAction(): Boolean = vm.hasAction()
        override suspend fun prepare(): ActionProgress = vm.prepareManualWizard()
        override suspend fun commit(prepared: ActionProgress.Prepared, asAdvisor: Boolean): ActionProgress = vm.commitManualWizard(prepared, asAdvisor)
        override fun discard(id: Long) = vm.discardManualWizard(id)

        // KUSI: calm wizard. H8's mapping, the object a prepare sends
        override fun inputsOf(s: WizardDialogUiState): MasterActionExecutor.WizardInputs = vm.wizardInputs(s)
        override fun close() {
            aapsLogger.debug(LTag.UI, "KUSI insulin flow: calculator view model cleared")
            store.clear()
        }
    }
}
