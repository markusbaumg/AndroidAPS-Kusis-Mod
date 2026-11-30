package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.confirmcore.KusiConfirmBuilder
import app.aaps.kusi.confirmcore.KusiConfirmWarning
import app.aaps.kusi.widget.WidgetLogic

/**
 * KUSI: insulin flow (FINAL_SPEC S6 "Warning chips", ENGINEERING_PLAN §2.1). The confirm's warning chips are the watch's
 * own ([KusiConfirmBuilder] in `:kusi:confirmcore`, one source for codes and thresholds). Display only: a chip never
 * blocks and never changes an amount.
 */
object ConfirmChips {

    /**
     * @param glucoseMgdl the glucose the confirm was calculated with: the sensor reading, the fingerstick, or null
     *   (calculated without glucose)
     */
    fun inputs(
        p: ActionProgress.Prepared,
        intent: FlowIntent,
        glucoseMgdl: Double?,
        glucoseTimestamp: Long?,
        deltaMgdl: Double?,
        mmol: Boolean,
        iob: Double?,
        lastBolus: LastBolus?,
        maxBolus: Double,
        now: Long
    ): KusiConfirmInputs = KusiConfirmInputs(
        bolusId = p.id,
        kind = if (intent is FlowIntent.Wizard) KusiConfirmInputs.KIND_WIZARD else KusiConfirmInputs.KIND_BOLUS,
        insulin = p.offeredInsulin ?: 0.0,
        carbs = p.offeredCarbs ?: 0,
        requestedInsulin = p.requestedInsulin,
        unitsMgdl = !mmol,
        now = now,
        bgMgdl = glucoseMgdl,
        bgTimestamp = glucoseTimestamp,
        deltaMgdl = deltaMgdl,
        lowMarkMgdl = WidgetLogic.LOW_MGDL,
        iobNow = iob,
        lastBolusAt = lastBolus?.at,
        lastBolusAmount = lastBolus?.amount,
        maxBolus = maxBolus.takeIf { it > 0.0 }
    )

    fun warnings(i: KusiConfirmInputs): List<KusiConfirmWarning> = KusiConfirmBuilder.build(i).warnings
}
