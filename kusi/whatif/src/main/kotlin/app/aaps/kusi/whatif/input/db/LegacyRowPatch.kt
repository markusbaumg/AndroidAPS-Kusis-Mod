package app.aaps.kusi.whatif.input.db

import app.aaps.core.keys.IntKey
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

/**
 * The two patches rows written by the AAPS 3.4 fork (AutoISF 3.2.0, schema 32) need before the 4.0 classes
 * decode them (DESIGN 3.2; without them the 4.0 classes refuse every 3.4 row):
 *
 * 1. `profile.half_basal_exercise_target` was a Double in user units; 4.0 has an Int in mg/dL. Values below
 *    36 are mmol/L, so round(v * 18), else round(v); then the range guard of KusiHalfBasalTarget (120..200,
 *    else the default). The change is recorded as a deviation.
 * 2. `RT.runningDynamicIsf` is required in 4.0 and was never written by 3.4 (`runningAutoIsf` instead):
 *    injected as `runningAutoIsf ?: false`. It is not a compared column.
 */
object LegacyRowPatch {

    /** A row counts as legacy when resultJson has `runningAutoIsf` or lacks `runningDynamicIsf`. */
    fun isLegacy(resultJson: String): Boolean = resultJson.contains("\"runningAutoIsf\"") || !resultJson.contains("\"runningDynamicIsf\"")

    class Patched(val json: JsonObject, val deviation: String?)

    fun profile(p: JsonObject): Patched {
        val prim = p["half_basal_exercise_target"]?.jsonPrimitive ?: return Patched(p, null)
        val v = prim.doubleOrNull ?: return Patched(p, null)
        val key = IntKey.ApsAutoIsfHalfBasalExerciseTarget
        val mgdl = if (v < 36) (v * 18).roundToInt() else v.roundToInt()
        val guarded = if (mgdl in key.min..key.max) mgdl else key.defaultValue
        val unchanged = prim.content == guarded.toString()
        return Patched(
            JsonObject(p + ("half_basal_exercise_target" to JsonPrimitive(guarded))),
            if (unchanged) null else "half_basal_exercise_target ${prim.content} -> $guarded (3.4 row)"
        )
    }

    fun result(r: JsonObject): JsonObject {
        if (r.containsKey("runningDynamicIsf")) return r
        val running = r["runningAutoIsf"]?.jsonPrimitive?.booleanOrNull ?: false
        return JsonObject(r + ("runningDynamicIsf" to JsonPrimitive(running)))
    }
}
