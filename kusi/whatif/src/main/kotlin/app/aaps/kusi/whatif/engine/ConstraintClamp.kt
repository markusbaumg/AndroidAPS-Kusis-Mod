package app.aaps.kusi.whatif.engine

import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.core.interfaces.utils.Round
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

/**
 * The `phone:` block of a variants file: settings the rows do not store (DESIGN 5.5). No defaults.
 * [tempBasalStep] is the pump's temp basal step in U/h (PumpDescription.tempAbsoluteStep; Omnipod DASH 0.05,
 * from PumpType.OMNIPOD_DASH tbrSettings). Without it a recomputed max_basal can be up to one step too high, so
 * those loops are APPROX.
 */
data class PhoneSettings(
    val patientType: PatientType? = null,
    val maxBasalSetting: Double? = null,
    val maxIobSetting: Double? = null,
    val tempBasalStep: Double? = null
)

/**
 * How SafetyPlugin.applyBasalConstraints rounds max_basal to the pump's temp basal step: the 4.0 kusi build floors
 * (`Round.floorTo`, so a limit is never rounded up), the 3.4 fork rounded to the nearest step (`Round.roundTo`).
 */
enum class StepRounding { FLOOR, NEAREST }

/**
 * Re-applies what invoke() normally gets from the constraint chain (DESIGN 4.3): max_iob and max_basal are
 * outputs of ConstraintsChecker on the phone, so a what-if on their settings must clamp them the same way.
 *
 * - max_iob = min(setting, HardLimits.MAX_IOB_SMB[patient type]) (OpenAPSAutoISFPlugin.applyMaxIOBConstraints);
 *   LoopPlugin's LGS mode and a doubled-BG source force 0, which [isLgs] detects in the stored row.
 * - max_basal: the chain runs OpenAPSAutoISFPlugin.applyBasalConstraints (plugin order 230) before SafetyPlugin
 *   (800), in 3.4 too (225 before 265). The first gives the setting, raised to max daily basal, and the floor of the
 *   current-basal and max-daily multipliers to 0.01; SafetyPlugin then applies HardLimits.MAX_BASAL[patient type],
 *   the pump's maximum and the pump's temp basal step ([StepRounding]).
 *
 * Approximations, all named here:
 * - The pump's maximum is not modelled: Omnipod DASH allows 30 U/h, above every patient type's hard limit, so it
 *   never decides.
 * - The temp basal step is applied only when `phone.temp_basal_step` is given; without it the result can be up to
 *   one step too high (Settings labels such loops APPROX, and [sameMaxBasal] allows one step).
 * - The current-basal multiplier uses the row's `current_basal` (the pump's base rate, what the rows store), where
 *   applyBasalConstraints uses profile.getBasal(). The two are equal while the pump runs the profile; with
 *   `phone.max_basal_setting`, E12 checks the result against every stored max_basal, so a loop where they differ
 *   and that term decides shows up there.
 */
object ConstraintClamp {

    fun maxIob(setting: Double, patientType: PatientType): Double = min(setting, HardLimits.MAX_IOB_SMB.getValue(patientType.ageType))

    fun maxBasal(
        setting: Double, patientType: PatientType, maxDailyBasal: Double, currentBasal: Double, maxDailyMultiplier: Double, currentBasalMultiplier: Double,
        tempBasalStep: Double? = null, rounding: StepRounding = StepRounding.FLOOR
    ): Double {
        // OpenAPSAutoISFPlugin.applyBasalConstraints
        var maxBasal = setting
        if (maxBasal < maxDailyBasal) maxBasal = maxDailyBasal
        val fromBasalMultiplier = floor(currentBasalMultiplier * currentBasal * 100) / 100
        val fromDaily = floor(maxDailyBasal * maxDailyMultiplier * 100) / 100
        // SafetyPlugin.applyBasalConstraints: not below 0, hard limit, then the pump's step
        val v = maxOf(0.0, min(HardLimits.MAX_BASAL.getValue(patientType.ageType), min(maxBasal, min(fromBasalMultiplier, fromDaily))))
        if (tempBasalStep == null) return v
        return when (rounding) {
            StepRounding.FLOOR   -> Round.floorTo(v, tempBasalStep)
            StepRounding.NEAREST -> Round.roundTo(v, tempBasalStep)
        }
    }

    /** A stored max_iob of 0 with a positive setting: LGS mode or a doubled BG source forced it. */
    fun isLgs(storedMaxIob: Double, setting: Double): Boolean = storedMaxIob == 0.0 && setting > 0.0

    /**
     * Stored vs recomputed max_basal (E12). With the pump's step known ([stepKnown]) the two must be equal. Without it the
     * step is not applied, so the stored value may lie one step (up to 0.1 U/h) below the recomputed one ([StepRounding.FLOOR],
     * 4.0) or up to half a step on either side ([StepRounding.NEAREST], 3.4).
     */
    fun sameMaxBasal(stored: Double, computed: Double, stepKnown: Boolean = false, rounding: StepRounding = StepRounding.FLOOR): Boolean = when {
        abs(stored - computed) < 1e-9 -> true
        stepKnown                     -> false
        rounding == StepRounding.FLOOR -> stored <= computed && computed - stored < MAX_STEP - 1e-9
        else                          -> abs(stored - computed) <= MAX_STEP / 2 + 1e-9
    }

    fun sameMaxIob(stored: Double, computed: Double): Boolean = abs(stored - computed) < 1e-9

    /** The largest temp basal step of the AAPS pump types (U/h). */
    const val MAX_STEP = 0.1
}
