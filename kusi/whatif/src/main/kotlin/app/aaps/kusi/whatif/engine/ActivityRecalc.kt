package app.aaps.kusi.whatif.engine

import app.aaps.kusi.whatif.input.ActivityCategory
import app.aaps.kusi.whatif.input.ActivityInput
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState

/**
 * Scale-factor what-ifs for the activity monitor (DESIGN 4.3, knob class C). The phone's category does not
 * depend on the scale factors, so the ratio is recomputed exactly from the stored category, with the
 * formulas of OpenAPSAutoISFPlugin.activityMonitor (OpenAPSAutoISFPlugin.kt:620-632), and the printed line is
 * rewritten with the new ratio. Neutral and disabled loops stay unchanged.
 */
object ActivityRecalc {

    fun apply(input: ActivityInput, activityScaleFactor: Double?, inactivityScaleFactor: Double?): ActivityInput {
        val ratio = when (input.category) {
            ActivityCategory.ACTIVITY           -> activityScaleFactor?.let { 1 - 0.3 * it }
            ActivityCategory.PARTIAL_ACTIVITY   -> activityScaleFactor?.let { 1 - 0.15 * it }
            ActivityCategory.INACTIVITY         -> inactivityScaleFactor?.let { 1 + 0.2 * it }
            ActivityCategory.PARTIAL_INACTIVITY -> inactivityScaleFactor?.let { 1 + 0.1 * it }
            ActivityCategory.NEUTRAL_OR_DISABLED -> null
        } ?: return input
        return input.copy(
            // as invoke(): activityDetected = ratio < 1, inactivityDetected = ratio > 1
            state = ActivityState(ratio = ratio, activityDetected = ratio < 1, inactivityDetected = ratio > 1),
            line = line(input.category, input.source, ratio)
        )
    }

    /** The line activityMonitor() prints, e.g. "Activity monitor detected activity (watch steps), sensitivity ratio: 0.7". */
    fun line(category: ActivityCategory, source: String?, ratio: Double): String =
        "Activity monitor detected ${category.label}${source?.let { " ($it steps)" } ?: ""}, sensitivity ratio: $ratio"
}
