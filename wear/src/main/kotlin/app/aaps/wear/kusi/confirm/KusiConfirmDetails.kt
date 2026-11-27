package app.aaps.wear.kusi.confirm

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * KUSI: watch confirm screen. What the confirm screen shows besides the master's lines: rough estimates of the
 * treatment's effect, its timing and warnings (port of the 3.4.2.6 kusi `EventData.ConfirmDetails`, built from the
 * phone's [KusiConfirmInputs] by [KusiConfirmBuilder]).
 *
 * DISPLAY ONLY: nothing here is sent back or delivered, and no warning blocks the confirm.
 */
data class KusiConfirmDetails(
    val kind: String = "",
    val insulin: Double = 0.0,
    val carbs: Int = 0,
    val label: String = "",
    val unitsMgdl: Boolean = true,
    val bgMgdl: Double? = null,
    val bgAgeMin: Int? = null,
    val deltaMgdl: Double? = null,
    val arrow: String = "",
    val bgEffectMgdl: Double? = null,
    val carbsCovered: Double? = null,
    val isfMgdl: Double? = null,
    val ic: Double? = null,
    val iobNow: Double? = null,
    val iobAfter: Double? = null,
    val cobNow: Double? = null,
    val cobAfter: Double? = null,
    val deliverySeconds: Int? = null,
    val insulinPeakMin: Int? = null,
    val lastBolusMinAgo: Int? = null,
    val lastBolusAmount: Double? = null,
    val carbsStart: Long? = null,
    val carbsDurationH: Int? = null,
    val carbsDelayMin: Int? = null,
    val carbsAlarm: Boolean = false,
    val eCarbs: Int? = null,
    val eCarbsDurationH: Int? = null,
    val eCarbsOffsetMin: Int? = null,
    val warnings: List<KusiConfirmWarning> = emptyList()
)

/**
 * A warning on the confirm screen (display only, never blocks). [code] is one of the W_ constants (an unknown code is
 * shown generically), [level] 1 = caution (amber), 2 = danger (red); [value] / [value2] its numbers (see the codes).
 */
data class KusiConfirmWarning(val code: String, val level: Int = LEVEL_CAUTION, val value: Double? = null, val value2: Double? = null) {

    companion object {

        const val LEVEL_CAUTION = 1
        const val LEVEL_DANGER = 2

        /** BG below the low mark. value = BG mg/dL */
        const val W_BG_LOW = "bg_low"
        /** BG falling. value = delta mg/dL per 5 min */
        const val W_BG_FALLING = "bg_falling"
        /** Last BG reading old. value = age in minutes */
        const val W_BG_STALE = "bg_stale"
        /** No BG reading at all. */
        const val W_NO_BG = "no_bg"
        /** A manual bolus shortly before. value = minutes ago, value2 = its amount U */
        const val W_RECENT_BOLUS = "recent_bolus"
        /** Close to the max bolus. value = max bolus U */
        const val W_NEAR_MAX_BOLUS = "near_max_bolus"
        /** Constraints changed the request. value = requested insulin U (or null), value2 = requested carbs g (or null) */
        const val W_CONSTRAINT = "constraint"
        /** Watch only: BG low and falling shown as one chip. value = BG mg/dL, value2 = delta mg/dL per 5 min */
        const val W_LOW_FALLING = "bg_low_falling"
    }
}

/**
 * Builds the [KusiConfirmDetails] from the phone's plain values (port of the 3.4.2.6 kusi `WearConfirmDetails.build`;
 * in 3.4 it ran on the phone, in 4.x on the watch, so that the wizard's ± correction is estimated with the dose shown).
 *
 * Effect and timing are rough estimates (shown with "≈"): BG change = insulin × ISF, carbs covered = insulin × IC, no
 * loop forecast. ISF and IC are the plain profile values (not AutoISF's adjusted ISF); the screen names them as the
 * source of the estimate.
 */
object KusiConfirmBuilder {

    /** A manual bolus less than this many minutes before is warned about. */
    const val RECENT_BOLUS_MIN = 15

    /** The last BG reading counts as stale from this age (minutes), as on the watch faces. */
    const val STALE_MIN = 12

    /** Delta per 5 min (mg/dL) from which BG counts as falling, and as falling fast. */
    const val FALLING_MGDL = -5.0
    const val FALLING_FAST_MGDL = -10.0

    /** A dose of at least this fraction of the max bolus is warned about. */
    const val NEAR_MAX_FRACTION = 0.8

    /** The last bolus is shown when it is younger than this (minutes). */
    const val LAST_BOLUS_SHOWN_MIN = 12 * 60

    /** Tolerance when comparing insulin amounts (U). */
    const val EPS = 1e-6

    fun build(i: KusiConfirmInputs): KusiConfirmDetails {
        val dosing = i.insulin > EPS
        val isf = i.isfMgdl?.takeIf { it.isFinite() && it > 0.0 }
        val ic = i.ic?.takeIf { it.isFinite() && it > 0.0 }
        val positiveCarbs = i.carbs > 0

        val bgEffect = when {
            dosing && isf != null                      -> -i.insulin * isf
            positiveCarbs && isf != null && ic != null -> i.carbs * isf / ic
            else                                       -> null
        }
        val carbsCovered = if (dosing && ic != null) i.insulin * ic else null
        // no "insulin these carbs need" for carbs alone: carbs from the watch are often the treatment of a low, and
        // such a number would read like advice to bolus
        val iobNow = i.iobNow?.takeIf { it.isFinite() }
        val iobAfter = if (dosing && iobNow != null) iobNow + i.insulin else null
        val cobNow = i.cobNow?.takeIf { it.isFinite() && it >= 0.0 }
        val delayMin = i.carbsDelayMin?.takeIf { it > 0 }
        // carbs entered later (extended, or the quick wizard's delayed carbs) are not on board right after the confirm
        val immediateCarbs = i.kind != KusiConfirmInputs.KIND_ECARBS && i.carbs != 0 && delayMin == null
        val cobAfter = if (immediateCarbs && cobNow != null) (cobNow + i.carbs).coerceAtLeast(0.0) else null

        val deliverySeconds = i.secondsPerUnit?.takeIf { it > 0.0 && dosing }?.let { (i.insulin * it).roundToInt().coerceAtLeast(1) }

        val bgAgeMin = i.bgTimestamp?.let { ((i.now - it) / 60_000L).coerceAtLeast(0L).toInt() }
        val lastBolusMinAgo = i.lastBolusAt?.let { ((i.now - it) / 60_000L).toInt() }?.takeIf { it in 0 until LAST_BOLUS_SHOWN_MIN }

        val warnings = ArrayList<KusiConfirmWarning>()
        if (dosing) {
            val bg = i.bgMgdl?.takeIf { it > 0.0 && bgAgeMin != null }
            val stale = bgAgeMin != null && bgAgeMin >= STALE_MIN
            if (bg == null) warnings += KusiConfirmWarning(KusiConfirmWarning.W_NO_BG, KusiConfirmWarning.LEVEL_CAUTION)
            else {
                val low = i.lowMarkMgdl?.let { bg < it } == true
                if (low) warnings += KusiConfirmWarning(KusiConfirmWarning.W_BG_LOW, KusiConfirmWarning.LEVEL_DANGER, bg)
                val delta = i.deltaMgdl?.takeIf { it.isFinite() && !stale }
                if (delta != null && delta <= FALLING_MGDL) {
                    val level = if (low || delta <= FALLING_FAST_MGDL) KusiConfirmWarning.LEVEL_DANGER else KusiConfirmWarning.LEVEL_CAUTION
                    warnings += KusiConfirmWarning(KusiConfirmWarning.W_BG_FALLING, level, delta)
                }
                if (stale) warnings += KusiConfirmWarning(KusiConfirmWarning.W_BG_STALE, KusiConfirmWarning.LEVEL_CAUTION, bgAgeMin.toDouble())
            }
            if (lastBolusMinAgo != null && lastBolusMinAgo < RECENT_BOLUS_MIN)
                warnings += KusiConfirmWarning(KusiConfirmWarning.W_RECENT_BOLUS, KusiConfirmWarning.LEVEL_CAUTION, lastBolusMinAgo.toDouble(), i.lastBolusAmount)
        }
        val max = i.maxBolus?.takeIf { it > 0.0 }
        if (dosing && max != null && i.insulin >= max * NEAR_MAX_FRACTION - EPS)
            warnings += KusiConfirmWarning(KusiConfirmWarning.W_NEAR_MAX_BOLUS, KusiConfirmWarning.LEVEL_CAUTION, max)
        val insulinChanged = i.requestedInsulin?.let { abs(it - i.insulin) > EPS } == true
        val carbsChanged = i.requestedCarbs != null && i.requestedCarbs != i.carbs
        if (insulinChanged || carbsChanged)
            warnings += KusiConfirmWarning(
                KusiConfirmWarning.W_CONSTRAINT, KusiConfirmWarning.LEVEL_CAUTION,
                if (insulinChanged) i.requestedInsulin else null, if (carbsChanged) i.requestedCarbs?.toDouble() else null
            )
        // danger first, then in the order added
        warnings.sortByDescending { it.level }

        val fresh = bgAgeMin != null && bgAgeMin < STALE_MIN
        return KusiConfirmDetails(
            kind = i.kind,
            insulin = i.insulin,
            carbs = i.carbs,
            label = i.label,
            unitsMgdl = i.unitsMgdl,
            bgMgdl = i.bgMgdl,
            bgAgeMin = bgAgeMin,
            // trend only for a current reading: an old arrow or delta would look like the present trend
            deltaMgdl = i.deltaMgdl.takeIf { fresh },
            arrow = if (fresh) i.arrow else "",
            bgEffectMgdl = bgEffect,
            carbsCovered = carbsCovered,
            // the profile values the estimates come from, shown as their source
            isfMgdl = if (bgEffect != null) isf else null,
            ic = if (carbsCovered != null || (bgEffect != null && !dosing)) ic else null,
            iobNow = if (dosing) iobNow else null,
            iobAfter = iobAfter,
            cobNow = if (cobAfter != null) cobNow else null,
            cobAfter = cobAfter,
            deliverySeconds = deliverySeconds,
            insulinPeakMin = if (dosing) i.insulinPeakMin?.takeIf { it > 0 } else null,
            lastBolusMinAgo = lastBolusMinAgo,
            lastBolusAmount = if (lastBolusMinAgo == null) null else i.lastBolusAmount,
            carbsStart = i.carbsStart,
            carbsDurationH = i.carbsDurationH,
            carbsDelayMin = if (i.carbs > 0) delayMin else null,
            carbsAlarm = i.carbs > 0 && delayMin != null && i.carbsAlarm,
            eCarbs = i.eCarbs?.takeIf { it > 0 },
            eCarbsDurationH = if ((i.eCarbs ?: 0) > 0) i.eCarbsDurationH else null,
            eCarbsOffsetMin = if ((i.eCarbs ?: 0) > 0) i.eCarbsOffsetMin else null,
            warnings = warnings
        )
    }
}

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
