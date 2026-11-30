package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.data.model.ICfg
import app.aaps.core.data.model.TT
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.utils.Round

/**
 * KUSI: insulin flow (ENGINEERING_PLAN §7.8). The batches Calm home's own amount, quick amounts and pen dose prepare,
 * built exactly as the stock insulin dialog's `InsulinDialogViewModel.buildActions` builds them: a pump amount floored
 * to the pump step, an optional eating-soon TT from the stock preset, a pen dose recorded as typed (`recordOnly = true`).
 * The master then checks, caps and authors the lines (`MasterActionExecutorImpl.prepareBatch`). No new math.
 */
object CalmBatchActions {

    /** The stock eating-soon preset (`preferences.ttTargetMgdl(EATING_SOON)` / `ttDurationMinutes(EATING_SOON)`) */
    data class EatingSoon(val targetMgdl: Double, val durationMinutes: Int)

    /**
     * A pump bolus of [amount], floored to [step] (the pump's `ConcentrationHelper.bolusStep(amount)`), with the eating-soon
     * TT first when [tt] is set. Empty when the floored amount is 0 (nothing to send).
     */
    fun pump(amount: Double, step: Double, tt: EatingSoon?, now: Long): List<BatchAction> {
        val insulin = Round.floorTo(amount, step)
        if (insulin <= 0.0) return emptyList()
        return buildList {
            if (tt != null) add(BatchAction.TempTarget(TT.Reason.EATING_SOON.text, tt.targetMgdl, tt.targetMgdl, tt.durationMinutes, 0))
            add(BatchAction.Bolus(insulin = insulin, carbs = 0, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = false, notes = "", timestamp = now, iCfg = null))
        }
    }

    /** A pen dose: recorded only, by construction, as typed, at [timestamp] with the chosen insulin */
    fun pen(amount: Double, timestamp: Long, iCfg: ICfg?): List<BatchAction> =
        if (amount <= 0.0 || amount.isNaN()) emptyList()
        else listOf(BatchAction.Bolus(insulin = amount, carbs = 0, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = true, notes = "", timestamp = timestamp, iCfg = iCfg))
}
