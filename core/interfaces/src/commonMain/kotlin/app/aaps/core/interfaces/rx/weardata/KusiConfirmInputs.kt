package app.aaps.core.interfaces.rx.weardata

import kotlinx.serialization.Serializable

/**
 * KUSI: watch confirm screen. Display-only extras of a treatment confirm, sent by the phone with
 * [EventData.ConfirmAction.kusiConfirm] (port of the 3.4.2.6 kusi `EventData.ConfirmDetails`; in 4.x the phone sends
 * the plain values and the watch computes the estimates, so that the watch wizard's ± correction is estimated with the
 * dose it shows).
 *
 * DISPLAY ONLY: nothing here is delivered, checked or sent back. The watch's confirm sends the stock
 * [EventData.ConfirmAction.returnCommand] (the parked bolusId, consume-once) exactly as without these values, and the
 * master delivers only what it parked. [bolusId] names the prepare these values were read for: the watch shows them
 * only when it is the id of the returnCommand of the same ConfirmAction, and of the matching [kind].
 *
 * All glucose values are mg/dL, amounts U and g, times epoch ms of the phone. Absent values are null and leave their
 * row out on the watch. Keep new fields at the END: the ProtoBuf wire format numbers fields by declaration order.
 */
@Serializable
data class KusiConfirmInputs(
    /** The returnCommand's id: ActionBolusConfirmed / ActionECarbsConfirmed .bolusId, ActionWizardConfirmed .timeStamp. */
    val bolusId: Long,
    /** One of the KIND_ constants. */
    val kind: String,
    /** Insulin and carbs as offered (after the master's caps); for the wizard its total before the watch's correction. */
    val insulin: Double = 0.0,
    val carbs: Int = 0,
    /** Insulin and carbs as requested (before constraints); null when not applicable (wizard). */
    val requestedInsulin: Double? = null,
    val requestedCarbs: Int? = null,
    /** The quick wizard's button text, or empty. */
    val label: String = "",
    val unitsMgdl: Boolean = true,
    /** When the phone read these values. */
    val now: Long = 0L,
    val bgMgdl: Double? = null,
    val bgTimestamp: Long? = null,
    /** BG delta per 5 min (mg/dL) of the newest reading. */
    val deltaMgdl: Double? = null,
    val arrow: String = "",
    val lowMarkMgdl: Double? = null,
    /** The plain profile ISF (mg/dL per U) and IC (g per U) now: Profile.getProfileIsfMgdl / getIc, never AutoISF's ISF. */
    val isfMgdl: Double? = null,
    val ic: Double? = null,
    val iobNow: Double? = null,
    val cobNow: Double? = null,
    /** Pump delivery speed (s per U of insulin), null when unknown for the pump. */
    val secondsPerUnit: Double? = null,
    val insulinPeakMin: Int? = null,
    val lastBolusAt: Long? = null,
    val lastBolusAmount: Double? = null,
    val maxBolus: Double? = null,
    /** Extended carbs: their start and duration. */
    val carbsStart: Long? = null,
    val carbsDurationH: Int? = null,
    /** Quick wizard: its carbs are entered this many minutes from now (with an alarm when [carbsAlarm]). */
    val carbsDelayMin: Int? = null,
    val carbsAlarm: Boolean = false,
    /** Wizard: extended carbs entered besides [carbs] (g), over [eCarbsDurationH] h from [eCarbsOffsetMin] min. */
    val eCarbs: Int? = null,
    val eCarbsDurationH: Int? = null,
    val eCarbsOffsetMin: Int? = null,
) {

    companion object {

        const val KIND_BOLUS = "bolus"
        const val KIND_CARBS = "carbs"
        const val KIND_WIZARD = "wizard"
        const val KIND_ECARBS = "ecarbs"
    }
}
