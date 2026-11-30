package app.aaps.kusi.whatif.input

import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusAutoIsf
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState

/** Identity of one loop: where it came from and when it ran (epoch ms UTC). Unique per loop. */
data class LoopKey(val sourceId: String, val timestamp: Long) : Comparable<LoopKey> {

    override fun compareTo(other: LoopKey): Int = compareValuesBy(this, other, { it.timestamp }, { it.sourceId })
}

/** How the phone build that wrote a row relates to the engine's dosing code (DESIGN 3.2, build eras). */
enum class EraKind {
    /** The commit is listed in dosing-equivalent-builds.txt: replay must equal the phone. */
    SAME_CODE,

    /** The AAPS 3.4 fork (AutoISF 3.2.0): only the pre-step is comparable. */
    CROSS_VERSION,

    /** A build not verified yet: treated like SAME_CODE, with a banner. */
    UNKNOWN_BUILD
}

/** The phone build of a row, from the newest versionChanges row at or before it. */
data class BuildEra(val kind: EraKind, val versionName: String?, val versionCode: Int?, val commit: String?) {

    val label: String get() = listOfNotNull(versionName, versionCode?.toString(), commit?.take(10)).joinToString(" ").ifEmpty { "unknown build" }
}

/** Category of the activity monitor line the phone printed (consoleError[0]). */
enum class ActivityCategory(val label: String) {
    ACTIVITY("activity"),
    PARTIAL_ACTIVITY("partial activity"),
    INACTIVITY("inactivity"),
    PARTIAL_INACTIVITY("partial inactivity"),
    NEUTRAL_OR_DISABLED("neutral or disabled");

    val detected: Boolean get() = this != NEUTRAL_OR_DISABLED
}

/**
 * What the activity monitor decided in this loop, as the phone printed it. The category does not depend on
 * the scale factors, so a scale-factor what-if can recompute the ratio exactly (ActivityRecalc).
 */
data class ActivityInput(
    val category: ActivityCategory,
    /** Step source in the printed line ("watch", "phone"), null when the line has none. */
    val source: String?,
    val state: ActivityState,
    /** The printed line itself; determine_basal puts it first into consoleError (activity_consoleLog). */
    val line: String
) {

    companion object {

        val NEUTRAL = ActivityInput(ActivityCategory.NEUTRAL_OR_DISABLED, null, ActivityState(), "")
    }
}

/**
 * The console line OpenAPSAutoISFPlugin.parabolaSourceLine() adds when "parabola on smoothed values" is on.
 * The setting is not stored in the profile; it changes only this text, never a number.
 */
data class ParabolaEcho(val smoothed: Boolean, val shortestMinutes: Int?)

/** The temp target active in the loop: profile min_bg / max_bg (mg/dL, already hard-limited by invoke()). */
data class TempTargetAtRun(val low: Double, val high: Double)

/** Where an input value came from (DESIGN 3.1). */
enum class Provenance { EXACT_DB, PATCHED_LEGACY, FROM_ECHO, REBUILT, PINNED_TO_PHONE, ASSUMED }

/** The inputs of one loop, named for provenance. */
enum class InputField {
    GLUCOSE_STATUS, CURRENT_TEMP, IOB, PROFILE, AUTOSENS, MEAL, CURRENT_TIME, MICRO_BOLUS_ALLOWED, FLAT_BGS, ACTIVITY, TEMP_TARGET, PHONE_RESULT
}

/** Reasons a loop is kept out of the comparisons (control status SKIPPED). */
enum class InputFlag { TZ_MISMATCH, CONFLICT, NON_FINITE_INPUT }

/**
 * The common record of one loop. Both sources (the database export in M1, Nightscout or the rebuild in M2)
 * produce it, so the engine, the control gate and the reports do not care where a loop came from.
 */
data class LoopInput(
    val key: LoopKey,
    /** apsResults.timestamp (M2: suggested.deliverAt). */
    val timestamp: Long,
    /** apsResults.utcOffset, checked against the time zone (DESIGN 4.5). */
    val utcOffsetMs: Long,
    val build: BuildEra,
    /** RT.timestamp (ms), else [timestamp]: determine_basal's currentTime and the plugin clock. */
    val currentTime: Long,
    val glucoseStatus: GlucoseStatusAutoIsf,
    val currentTemp: CurrentTemp,
    /** 48 points, [0] = now, incl. iobWithZeroTemp. */
    val iob: Array<IobTotal>,
    /** As the phone built it; variable_sens = the phone's autoISF result. */
    val profile: OapsProfileAutoIsf,
    /** ratio defaults to 1.0 when the row omitted it (encodeDefaults=false). */
    val autosens: AutosensResult,
    val meal: MealData,
    val microBolusAllowed: Boolean,
    val flatBGsDetected: Boolean,
    val activity: ActivityInput,
    /** low/high mg/dL when profile.temptargetSet, else null. */
    val tempTarget: TempTargetAtRun?,
    /** The phone's decision (null only for rebuilt loops without truth). */
    val phone: RT?,
    val provenance: Map<InputField, Provenance>,
    /** Human text, e.g. "half_basal_exercise_target 8.3 -> 150 (3.4 row)". */
    val deviations: List<String>,
    /** True when the row was written by the 3.4 fork and needed the legacy patch. */
    val legacy: Boolean = false,
    /** Reasons to skip the loop in comparisons; empty for a normal loop. */
    val flags: Set<InputFlag> = emptySet(),
    /** The parabola-smoothing line the phone printed (text only), null when the setting was off. */
    val parabolaEcho: ParabolaEcho? = null,
    /** apsResults.id in its export (control.csv `row_id`); -1 for loops that are not database rows. */
    val rowId: Long = -1L
) {

    // Arrays have identity equality in data classes: compare the IOB points by content.
    override fun equals(other: Any?): Boolean =
        other is LoopInput && key == other.key && timestamp == other.timestamp && utcOffsetMs == other.utcOffsetMs && build == other.build &&
            currentTime == other.currentTime && glucoseStatus == other.glucoseStatus && currentTemp == other.currentTemp && iob.contentEquals(other.iob) &&
            profile == other.profile && autosens == other.autosens && meal == other.meal && microBolusAllowed == other.microBolusAllowed &&
            flatBGsDetected == other.flatBGsDetected && activity == other.activity && tempTarget == other.tempTarget && phone == other.phone &&
            provenance == other.provenance && deviations == other.deviations && legacy == other.legacy && flags == other.flags &&
            parabolaEcho == other.parabolaEcho && rowId == other.rowId

    override fun hashCode(): Int = 31 * key.hashCode() + iob.contentHashCode()

    /** A fresh copy of every mutable AAPS object, so a run can never change the stored inputs. */
    fun iobCopy(): Array<IobTotal> = Array(iob.size) { i -> iob[i].copy(iobWithZeroTemp = iob[i].iobWithZeroTemp?.copy()) }
}
