package app.aaps.kusi.widget

import app.aaps.core.data.model.BS
import app.aaps.core.data.ue.Sources
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.automation.Automation
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.bolus.BatchExecutor
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.clientcontrol.FailureReason
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.insulin.ConcentrationHelper
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.Round
import app.aaps.core.objects.constraints.ConstraintObject
import app.aaps.core.objects.extensions.round
import dev.zacsweers.metro.Inject

/**
 * KUSI: phone widgets. The data and pump side of the widget quick bolus, without any UI (unit tested).
 *
 * Delivery is the 4.x insulin dialog's path and nothing else (InsulinDialogViewModel.buildActions / prepareAndConfirm /
 * commit): one [BatchAction.Bolus] with the amount floored to the pump's bolus step, [BatchExecutor.prepare] (the master
 * checks the running mode and the pump, applies the bolus constraints, pauses SMBs and builds the confirmation lines)
 * and, after the user confirmed those lines, [BatchExecutor.commit]. This class never calls CommandQueue.bolus, never
 * writes a treatment and never changes an amount itself.
 *
 * On top of that path it only adds refusals: the kusi locks ([WidgetLogic.bolusBlock]) are read here on fresh data.
 */
@Inject
class WidgetBolusFlow(
    private val config: Config,
    private val constraintChecker: ConstraintsChecker,
    private val commandQueue: CommandQueue,
    private val activePlugin: ActivePlugin,
    private val iobCobCalculator: IobCobCalculator,
    private val persistenceLayer: PersistenceLayer,
    private val lastBgData: LastBgData,
    private val loop: Loop,
    private val dateUtil: DateUtil,
    private val batchExecutor: BatchExecutor,
    private val ch: ConcentrationHelper,
    private val automation: Automation,
    private val aapsLogger: AAPSLogger
) {

    /** [KusiWidgets.QUICK_BOLUS_ENABLED]; a field only so the unit tests can exercise the enabled path */
    internal var quickBolusEnabled = KusiWidgets.QUICK_BOLUS_ENABLED

    data class Snapshot(
        val input: WidgetLogic.BolusInput,
        /** the requested amount after the bolus constraints (read-only check; the master applies them again in prepare) */
        val amountAfterConstraints: Double,
        /** id and timestamp of the newest valid NORMAL bolus */
        val newestBolus: Pair<Long, Long>?,
        val iob: Double
    )

    /** All read-only. [amount] = the widget button's amount in U. */
    suspend fun readSnapshot(amount: Double, screenLocked: Boolean): Snapshot {
        val now = dateUtil.now()
        val after = constraintChecker.applyBolusConstraints(ConstraintObject(amount, aapsLogger)).value()
        val newest = persistenceLayer.getNewestBolusOfType(BS.Type.NORMAL)?.takeIf { it.isValid }
        val bg = lastBgData.lastBg()
        val input = WidgetLogic.BolusInput(
            aps = config.APS,
            appInitialized = config.appInitialized,
            pumpInitialized = activePlugin.activePump.isInitialized(),
            // RM.Mode.isSuspended() of 3.4 is pausesLoopExecution() in 4.x (the same five modes)
            suspended = loop.runningMode().pausesLoopExecution(),
            bolusInQueue = commandQueue.bolusInQueue(),
            bgMgdl = bg?.recalculated,
            bgTimestamp = bg?.timestamp,
            now = now,
            screenLocked = screenLocked,
            lastBolusAt = newest?.timestamp,
            amount = amount,
            amountAfterConstraints = after
        )
        val iob = iobCobCalculator.calculateIobFromBolus().round().iob + iobCobCalculator.calculateIobFromTempBasalsIncludingConvertedExtended().round().basaliob
        return Snapshot(input, after, newest?.let { Pair(it.id, it.timestamp) }, iob)
    }

    /**
     * The batch the insulin dialog builds for a plain delivered bolus: the raw amount floored to the deliverable step,
     * no carbs, no temp target, not record-only, time = now. The master caps it. Empty when the floored amount is 0
     * (or the amount is not a finite positive number: Round.floorTo throws on NaN).
     */
    fun actions(amount: Double): List<BatchAction> {
        if (!amount.isFinite() || amount <= 0.0) return emptyList()
        val insulin = Round.floorTo(amount, ch.bolusStep(amount))
        if (!(insulin > 0)) return emptyList()
        return listOf(
            BatchAction.Bolus(
                insulin = insulin, carbs = 0, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0,
                recordOnly = false, notes = NOTE, timestamp = dateUtil.now(), iCfg = null
            )
        )
    }

    /** Ask the master to prepare the bolus. [ActionProgress.Prepared] carries the id and the lines to confirm. */
    suspend fun prepare(amount: Double, label: String): ActionProgress {
        if (!quickBolusEnabled) return ActionProgress.Rejected(FailureReason.NoAction)
        val actions = actions(amount)
        if (actions.isEmpty()) return ActionProgress.Rejected(FailureReason.NoAction)
        return batchExecutor.prepare(actions, SOURCE, label)
    }

    /** Deliver the prepared bolus exactly once. Removes the bolus reminder on success, as the insulin dialog does. */
    suspend fun commit(id: Long, label: String): ActionProgress {
        if (!quickBolusEnabled) {
            batchExecutor.discard(id)
            return ActionProgress.Rejected(FailureReason.NoAction)
        }
        aapsLogger.debug(LTag.WIDGET, "Widget bolus: commit $id")
        val result = batchExecutor.commit(id, SOURCE, label)
        if (result is ActionProgress.Applied) automation.removeAutomationEventBolusReminder()
        return result
    }

    /** The confirmation was cancelled, expired or refused: drop the prepared bolus so the loop can give SMBs again. */
    fun discard(id: Long) = batchExecutor.discard(id)

    companion object {

        /** Logged like an insulin dialog bolus with the note "Widget" (owner decision in 3.4: no new Sources entry) */
        val SOURCE = Sources.InsulinDialog
        const val NOTE = "Widget"
    }
}
