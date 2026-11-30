package app.aaps.kusi.whatif.engine

import app.aaps.core.data.configuration.Constants
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.DoubleKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState
import app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin
import kotlin.math.min

/** What the invoke() glue hands on to loop_smb, determine_varSMBratio and determine_basal. */
data class GlueResult(
    val sensitivityRatio: Double,
    val targetBg: Double,
    val useIobTh: Boolean,
    val iobTHvirtual: Double,
    val exerciseModeActive: Boolean,
    val resistanceModeActive: Boolean
) {

    /** The effective iobTH in U that loop_smb receives: iobTHvirtual / iobTHtolerance * 100. */
    val iobThEffective: Double get() = iobTHvirtual / InvokeGlue.IOB_TH_TOLERANCE * 100.0
}

/**
 * COPY of OpenAPSAutoISFPlugin.invoke() lines 379-406 (feature/kusi/4.0.0 79f3f528de): the ~25 lines between
 * autoISF() and loop_smb() that are not a function of their own (sensitivityRatio for exercise/resistance
 * mode or activity, iobTH_reduction_ratio, iobTHvirtual).
 *
 * This is the only copied dosing logic in the tool. GlueParityTest runs the real invoke() (InvokeOracle) and
 * route A on synthetic loops that reach every branch, and fails on any difference, so an upstream change to
 * these lines breaks the build instead of quietly diverging. Keep the statements as in the original.
 */
object InvokeGlue {

    const val IOB_TH_TOLERANCE = 130.0

    fun compute(
        plugin: OpenAPSAutoISFPlugin,
        preferences: Preferences,
        oapsProfile: OapsProfileAutoIsf,
        isTempTarget: Boolean,
        autosensRatio: Double,
        activity: ActivityState
    ): GlueResult {
        val minBg = oapsProfile.min_bg
        val maxBg = oapsProfile.max_bg
        val highTemptargetRaisesSensitivity = preferences.get(BooleanKey.ApsAutoIsfHighTtRaisesSens)
        val stepActivityDetected = activity.activityDetected
        val stepInactivityDetected = activity.inactivityDetected
        val activityRatio = activity.ratio
        val normalTarget = plugin.normalTarget
        val profile_percentage = oapsProfile.profile_percentage
        val iobThresholdPercent = plugin.iobThresholdPercent

        // ---- copy of OpenAPSAutoISFPlugin.kt:379-406 ----
        var sensitivityRatio = 1.0
        // TODO eliminate
        val target_bg = (minBg + maxBg) / 2
        val exerciseModeActive = highTemptargetRaisesSensitivity && isTempTarget && Constants.isAboveNormalTarget(target_bg)
        val resistanceModeActive = oapsProfile.low_temptarget_lowers_sensitivity && isTempTarget && Constants.isBelowNormalTarget(target_bg)
        if (exerciseModeActive || resistanceModeActive || stepActivityDetected || stepInactivityDetected) {
            if (exerciseModeActive || resistanceModeActive) {
                val resistanceMax = min(1.5, preferences.get(DoubleKey.AutosensMax))
                val c = (oapsProfile.half_basal_exercise_target - normalTarget).toDouble()
                if (c * (c + target_bg - normalTarget) <= 0.0) {
                    sensitivityRatio = resistanceMax
                } else {
                    sensitivityRatio = c / (c + target_bg - normalTarget)
                    sensitivityRatio = min(sensitivityRatio, resistanceMax)
                    sensitivityRatio = plugin.round(sensitivityRatio, 2)
                }
            } else {
                sensitivityRatio = AapsInternals.activitySensitivityRatio(autosensRatio, activityRatio, stepActivityDetected, preferences.get(DoubleKey.AutosensMax))
            }
        }
        var iobTH_reduction_ratio = 1.0
        var use_iobTH = false
        if (iobThresholdPercent != 100) {
            iobTH_reduction_ratio = profile_percentage / 100.0 * sensitivityRatio
            use_iobTH = true
        }
        val iobTHtolerance = IOB_TH_TOLERANCE
        val iobTHvirtual = iobThresholdPercent * iobTHtolerance / 10000.0 * oapsProfile.max_iob * iobTH_reduction_ratio
        // ---- end of copy ----

        return GlueResult(sensitivityRatio, target_bg, use_iobTH, iobTHvirtual, exerciseModeActive, resistanceModeActive)
    }
}
