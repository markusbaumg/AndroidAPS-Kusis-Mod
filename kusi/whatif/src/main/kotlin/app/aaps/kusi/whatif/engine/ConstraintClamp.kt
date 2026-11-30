package app.aaps.kusi.whatif.engine

import app.aaps.core.interfaces.utils.HardLimits
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

/** Patient type of AAPS > Preferences > General (decides the hard limits). */
enum class PatientType(val yaml: String, val ageType: HardLimits.AgeType) {
    CHILD("child", HardLimits.AgeType.CHILD),
    TEENAGE("teenage", HardLimits.AgeType.TEENAGE),
    ADULT("adult", HardLimits.AgeType.ADULT),
    RESISTANT_ADULT("resistantadult", HardLimits.AgeType.RESISTANT_ADULT),
    PREGNANT("pregnant", HardLimits.AgeType.PREGNANT);

    companion object {

        fun parse(text: String): PatientType? = entries.firstOrNull { it.yaml == text.trim().lowercase() }
    }
}

/** The `phone:` block of a variants file: settings the rows do not store (DESIGN 5.5). No defaults. */
data class PhoneSettings(val patientType: PatientType? = null, val maxBasalSetting: Double? = null, val maxIobSetting: Double? = null)

/**
 * Re-applies what invoke() normally gets from the constraint chain (DESIGN 4.3): max_iob and max_basal are
 * outputs of ConstraintsChecker on the phone, so a what-if on their settings must clamp them the same way.
 *
 * - max_iob = min(setting, HardLimits.MAX_IOB_SMB[patient type]) (OpenAPSAutoISFPlugin.applyMaxIOBConstraints);
 *   LoopPlugin's LGS mode and a doubled-BG source force 0, which [isLgs] detects in the stored row.
 * - max_basal: OpenAPSAutoISFPlugin.applyBasalConstraints (setting, raised to max daily basal; floor of
 *   current-basal and max-daily multipliers to 0.01) and SafetyPlugin (HardLimits.MAX_BASAL[patient type];
 *   the pump's own maximum and its temp-basal step are not stored, see [sameMaxBasal]).
 */
object ConstraintClamp {

    fun maxIob(setting: Double, patientType: PatientType): Double = min(setting, HardLimits.MAX_IOB_SMB.getValue(patientType.ageType))

    fun maxBasal(setting: Double, patientType: PatientType, maxDailyBasal: Double, currentBasal: Double, maxDailyMultiplier: Double, currentBasalMultiplier: Double): Double {
        var maxBasal = setting
        if (maxBasal < maxDailyBasal) maxBasal = maxDailyBasal
        val fromBasalMultiplier = floor(currentBasalMultiplier * currentBasal * 100) / 100
        val fromDaily = floor(maxDailyBasal * maxDailyMultiplier * 100) / 100
        return min(HardLimits.MAX_BASAL.getValue(patientType.ageType), min(maxBasal, min(fromBasalMultiplier, fromDaily)))
    }

    /** A stored max_iob of 0 with a positive setting: LGS mode or a doubled BG source forced it. */
    fun isLgs(storedMaxIob: Double, setting: Double): Boolean = storedMaxIob == 0.0 && setting > 0.0

    /**
     * Stored vs recomputed max_basal. SafetyPlugin floors the result to the pump's temp-basal step, which the
     * row does not store, so a recomputed value one step (up to 0.1 U/h) above the stored one still counts.
     */
    fun sameMaxBasal(stored: Double, computed: Double): Boolean = abs(stored - computed) < 1e-9 || (stored <= computed && computed - stored < 0.1 - 1e-9)

    fun sameMaxIob(stored: Double, computed: Double): Boolean = abs(stored - computed) < 1e-9
}
