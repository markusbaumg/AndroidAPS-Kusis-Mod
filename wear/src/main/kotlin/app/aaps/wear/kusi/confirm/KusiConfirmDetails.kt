package app.aaps.wear.kusi.confirm

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs
import app.aaps.kusi.confirmcore.KusiConfirmBuilder
import app.aaps.kusi.confirmcore.KusiConfirmDetails
import kotlinx.serialization.json.Json
import kotlin.math.abs

// KUSI: insulin flow. KusiConfirmDetails, KusiConfirmWarning and KusiConfirmBuilder moved unchanged to the shared
// module :kusi:confirmcore (package app.aaps.kusi.confirmcore), so the phone uses the same warnings and thresholds.

/** KUSI: watch confirm screen. The intent extra, and which values belong to which confirm. */
object KusiConfirm {

    /** Intent extra of AcceptActivity carrying [KusiConfirmInputs] as JSON. */
    const val KEY_INPUTS = "kusi_confirm_inputs"

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(inputs: KusiConfirmInputs): String = json.encodeToString(KusiConfirmInputs.serializer(), inputs)

    /** The values from the intent extra, or null (absent or unreadable: the stock screen is shown). */
    fun decode(s: String?): KusiConfirmInputs? = if (s.isNullOrBlank()) null else try {
        json.decodeFromString(KusiConfirmInputs.serializer(), s)
    } catch (_: Exception) {
        null
    }

    /**
     * [inputs] only when they were read for the treatment the confirm sends: [actionKey] (the serialized
     * returnCommand) carries their bolusId and is of their kind; for the wizard they also name exactly the master's
     * result [wizardDetail]. Otherwise null, and the screen stays stock.
     */
    fun matching(inputs: KusiConfirmInputs?, actionKey: String, wizardDetail: EventData.WizardDetail?): KusiConfirmInputs? {
        inputs ?: return null
        if (actionKey.isEmpty()) return null
        val matches = when (val cmd = EventData.deserialize(actionKey)) {
            is EventData.ActionBolusConfirmed  ->
                wizardDetail == null && cmd.bolusId == inputs.bolusId && (inputs.kind == KusiConfirmInputs.KIND_BOLUS || inputs.kind == KusiConfirmInputs.KIND_CARBS)

            is EventData.ActionECarbsConfirmed -> wizardDetail == null && cmd.bolusId == inputs.bolusId && inputs.kind == KusiConfirmInputs.KIND_ECARBS
            is EventData.ActionWizardConfirmed ->
                wizardDetail != null && cmd.timeStamp == inputs.bolusId && inputs.kind == KusiConfirmInputs.KIND_WIZARD &&
                    abs(inputs.insulin - wizardDetail.unclampedInsulin) <= KusiConfirmBuilder.EPS && inputs.carbs == wizardDetail.carbs

            else                               -> false
        }
        return if (matches) inputs else null
    }

    /**
     * The details for the dose on screen: [shownTotal] is the wizard's total after the watch's ± correction
     * (AcceptActivity's adjustedTotal), null for the other confirms.
     */
    fun details(inputs: KusiConfirmInputs, shownTotal: Double?): KusiConfirmDetails =
        KusiConfirmBuilder.build(if (shownTotal == null || inputs.kind != KusiConfirmInputs.KIND_WIZARD) inputs else inputs.copy(insulin = shownTotal.coerceAtLeast(0.0)))
}
