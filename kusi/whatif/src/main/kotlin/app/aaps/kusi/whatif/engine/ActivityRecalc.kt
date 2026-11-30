package app.aaps.kusi.whatif.engine

import app.aaps.kusi.whatif.input.ActivityCategory
import app.aaps.kusi.whatif.input.ActivityInput
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState

/**
 * Activity what-ifs (DESIGN 4.3, knob class C, and the target knobs).
 *
 * [apply]: the phone's category does not depend on the scale factors, so the ratio is recomputed exactly from the
 * stored category, with the formulas of OpenAPSAutoISFPlugin.activityMonitor (OpenAPSAutoISFPlugin.kt:620-632), and the
 * printed line is rewritten with the new ratio. Neutral and disabled loops stay unchanged.
 *
 * [forTarget]: the category does depend on the target in one condition, `bg < target_bg && steps.last60 <= 200`
 * (OpenAPSAutoISFPlugin.kt:626, also in 3.4), checked after the activity conditions and before the inactivity ones.
 */
object ActivityRecalc {

    /** The line activityMonitor() prints when BG is below the target and inactivity detection is skipped (4.0 and 3.4). */
    const val BG_BELOW_TARGET = "Activity monitor disabled inactivity detection: bg < target"

    fun apply(input: ActivityInput, activityScaleFactor: Double?, inactivityScaleFactor: Double?): ActivityInput {
        val ratio = when (input.category) {
            ActivityCategory.ACTIVITY           -> activityScaleFactor?.let { 1 - 0.3 * it }
            ActivityCategory.PARTIAL_ACTIVITY   -> activityScaleFactor?.let { 1 - 0.15 * it }
            ActivityCategory.INACTIVITY         -> inactivityScaleFactor?.let { 1 + 0.2 * it }
            ActivityCategory.PARTIAL_INACTIVITY -> inactivityScaleFactor?.let { 1 + 0.1 * it }
            ActivityCategory.NEUTRAL_OR_DISABLED -> null
        } ?: return input
        return input.copy(state = state(ratio), line = line(input.category, input.source, ratio))
    }

    /** The activity of a loop after a target change, and why it is approximate (null: exact). */
    class TargetResult(val activity: ActivityInput, val approxReason: String?)

    /**
     * The activity monitor's result with the profile target changed to [newTarget] (mg/dL, hard-limited as invoke() does).
     * [bg] is the stored glucose, [steps60] the stored recent_steps_60_minutes. Only two stored results can change:
     * - inactivity or partial inactivity (so BG was at or above the old target, and steps60 <= 200): with BG below the new
     *   target the monitor prints [BG_BELOW_TARGET] and the ratio is 1. Exact.
     * - [BG_BELOW_TARGET] (steps60 <= 200, and every earlier condition false): with BG at or above the new target it detects
     *   inactivity (steps60 < 50) or partial inactivity. The ratio needs inactivity_scale_factor, which the loop does not
     *   store: exact when the variant sets it ([inactivityScaleFactor]; the printed line then has no step source, text only),
     *   otherwise (or without stored steps) the stored result is kept and the loop is APPROX.
     * Every other result is decided before that condition, or does not reach it, and stays.
     */
    fun forTarget(input: ActivityInput, bg: Double, newTarget: Double, steps60: Int?, inactivityScaleFactor: Double?): TargetResult {
        val inactivity = input.category == ActivityCategory.INACTIVITY || input.category == ActivityCategory.PARTIAL_INACTIVITY
        if (inactivity && bg < newTarget)
            return TargetResult(ActivityInput(ActivityCategory.NEUTRAL_OR_DISABLED, null, ActivityState(), BG_BELOW_TARGET), null)
        if (input.line == BG_BELOW_TARGET && bg >= newTarget) {
            val i = inactivityScaleFactor ?: return TargetResult(input, Approx.TARGET_INACTIVITY)
            if (steps60 == null) return TargetResult(input, Approx.TARGET_INACTIVITY)
            val category = if (steps60 < 50) ActivityCategory.INACTIVITY else ActivityCategory.PARTIAL_INACTIVITY
            val ratio = if (category == ActivityCategory.INACTIVITY) 1 + 0.2 * i else 1 + 0.1 * i
            return TargetResult(ActivityInput(category, null, state(ratio), line(category, null, ratio)), null)
        }
        return TargetResult(input, null)
    }

    /** as invoke(): activityDetected = ratio < 1, inactivityDetected = ratio > 1 */
    private fun state(ratio: Double) = ActivityState(ratio = ratio, activityDetected = ratio < 1, inactivityDetected = ratio > 1)

    /** The line activityMonitor() prints, e.g. "Activity monitor detected activity (watch steps), sensitivity ratio: 0.7". */
    fun line(category: ActivityCategory, source: String?, ratio: Double): String =
        "Activity monitor detected ${category.label}${source?.let { " ($it steps)" } ?: ""}, sensitivity ratio: $ratio"
}
