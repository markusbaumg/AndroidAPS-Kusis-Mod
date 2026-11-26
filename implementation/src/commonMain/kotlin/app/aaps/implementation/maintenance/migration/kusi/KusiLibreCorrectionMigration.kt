package app.aaps.implementation.maintenance.migration.kusi

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.sharedPreferences.KeyValueStore
import kotlin.math.roundToLong

/**
 * KUSI: moves the fixed CGM correction of AutoISF 3.2.1 (`fslCal_Slope`, `fslCal_Offset`) to the keys the port
 * reads (`bgsource_correction_slope`, `bgsource_correction_offset`), once, when 3.4 really applied it.
 *
 * ## What 3.4 did
 *
 * The xDrip source of AutoISF 3.2.1 corrected a value as `max(40, value * slope + offset)`, with the offset in
 * the user's units (times 18.0 for mmol/L), and then smoothed it exponentially with `fsl_exp1_factor`. It did
 * that only for a value without raw (`EXTRA_RAW == 0`) from a sensor xDrip tagged `Libre2`, `Libre2 Native`,
 * `Libre3` or `G7`, and it wrote `fsl_last_time_raw` (and `fsl_last_raw`, `fsl_last_smooth`) only on that path.
 * All of these keys were `defaultedBySM`: in simple mode 3.4 used slope 1.0, offset 0 and factor 1.0 whatever
 * was stored.
 *
 * ## What the port does
 *
 * `BgSlopeOffset` applies `max(40, value * slope + offset)` to EVERY value that comes in through xDrip, with the
 * offset in mg/dL (slope 0.5 to 1.5, offset -50 to +50), also in simple mode. There is no smoothing and no
 * calibration window. The old keys are read by nothing.
 *
 * ## What this does
 *
 * When any of the old keys is there:
 *
 * - slope and offset are copied only when 3.4 applied them: 3.4 was not in simple mode, they are not neutral
 *   (1.0 and 0), and `fsl_last_time_raw` shows that values went through the correction. The offset becomes
 *   mg/dL with the factor 18.0 of 3.4 (for a user in mmol/L), rounded to 0.01. A value outside the limits of
 *   the port is clamped to them, with a warning (the port would clamp it on every value anyway).
 * - nothing is copied when one of the new keys exists already: that is a choice made in the port, and it wins.
 * - the smoothing factor, the calibration window and the stored last values have no counterpart. They are not
 *   migrated; a non-neutral smoothing factor is logged as a warning.
 * - all old keys are then removed, so this runs once. Every decision is logged with the old values.
 *
 * A slope or offset that is not a number is left in place with a warning, and nothing is copied or removed;
 * the next start tries again (the rule of `PreferenceMigrations.skip`).
 *
 * It reads and writes only through the store it is given, so it works on the device store at start-up and on
 * the text store of a settings import.
 */
object KusiLibreCorrectionMigration {

    const val OLD_SLOPE = "fslCal_Slope"
    const val OLD_OFFSET = "fslCal_Offset"
    const val OLD_SMOOTHING = "fsl_exp1_factor"

    /** Written by 3.4 only on the path that applied the correction. */
    const val OLD_LAST_TIME = "fsl_last_time_raw"

    /** The other keys of the 3.4 correction, calibration window and smoothing. None has a counterpart. */
    val OLD_STATE_KEYS = listOf("fsl_last_raw", "fsl_last_smooth", "fsl_cal_start_time", "calibration_stops_SMB", "calibration_end", "Calibration_Duration")

    val OLD_KEYS = listOf(OLD_SLOPE, OLD_OFFSET, OLD_SMOOTHING, OLD_LAST_TIME) + OLD_STATE_KEYS

    const val NEW_SLOPE = "bgsource_correction_slope"
    const val NEW_OFFSET = "bgsource_correction_offset"

    const val SLOPE_MIN = 0.5
    const val SLOPE_MAX = 1.5
    const val OFFSET_MIN_MGDL = -50.0
    const val OFFSET_MAX_MGDL = 50.0

    /** `Constants.MMOLL_TO_MGDL` of AAPS 3.4, the factor 3.4 applied to the offset. */
    const val LEGACY_MMOLL_TO_MGDL = 18.0

    private const val UNITS = "units"
    private const val UNITS_MGDL = "mg/dl"
    private const val SIMPLE_MODE = "simple_mode"

    fun migrate(sp: KeyValueStore, aapsLogger: AAPSLogger) {
        val all = sp.getAll()
        if (OLD_KEYS.none { it in all }) return
        fun log(message: String) = aapsLogger.warn(LTag.CORE, "KUSI: Libre correction of AutoISF 3.2.1: $message")

        val hasSlope = OLD_SLOPE in all
        val hasOffset = OLD_OFFSET in all
        val slope = if (hasSlope) asNumber(all[OLD_SLOPE]) else 1.0
        val offset = if (hasOffset) asNumber(all[OLD_OFFSET]) else 0.0
        if (slope == null || offset == null) {
            log("'$OLD_SLOPE' = ${all[OLD_SLOPE]}, '$OLD_OFFSET' = ${all[OLD_OFFSET]}: not a number. Left in place, nothing migrated.")
            return
        }

        val smoothing = asNumber(all[OLD_SMOOTHING])
        if (smoothing != null && smoothing != 1.0)
            log("'$OLD_SMOOTHING' = $smoothing (exponential smoothing) is not migrated: the port has no such smoothing. Choose a smoothing plugin instead.")

        if (hasSlope || hasOffset) decide(sp, all, slope, offset, ::log) { aapsLogger.info(LTag.CORE, "KUSI: Libre correction of AutoISF 3.2.1: $it") }

        val removed = OLD_KEYS.filter { it in all }
        removed.forEach(sp::remove)
        aapsLogger.info(LTag.CORE, "KUSI: Libre correction of AutoISF 3.2.1: removed the old keys $removed")
    }

    private fun decide(sp: KeyValueStore, all: Map<String, *>, slope: Double, offset: Double, log: (String) -> Unit, info: (String) -> Unit) {
        val old = "slope $slope, offset $offset"
        val mmol = (all[UNITS] as? String ?: UNITS_MGDL) != UNITS_MGDL
        val simpleMode = asBoolean(all[SIMPLE_MODE]) ?: true
        val lastTime = asNumber(all[OLD_LAST_TIME]) ?: -1.0
        when {
            slope == 1.0 && offset == 0.0 ->
                info("$old is neutral, nothing to migrate.")
            simpleMode ->
                log("$old not migrated: simple mode is on, and 3.4 ignored the values in simple mode.")
            lastTime <= 0.0 ->
                log("$old not migrated: 3.4 never applied it (no value without raw from Libre 2, Libre 3 or G7 went through the correction).")
            NEW_SLOPE in all || NEW_OFFSET in all ->
                log("$old not migrated: the port has its own correction already ('$NEW_SLOPE' = ${all[NEW_SLOPE]}, '$NEW_OFFSET' = ${all[NEW_OFFSET]}).")
            else -> {
                val newSlope = slope.coerceIn(SLOPE_MIN, SLOPE_MAX)
                val offsetMgdl = round2(if (mmol) offset * LEGACY_MMOLL_TO_MGDL else offset)
                val newOffset = offsetMgdl.coerceIn(OFFSET_MIN_MGDL, OFFSET_MAX_MGDL)
                if (newSlope != slope) log("slope $slope is outside $SLOPE_MIN..$SLOPE_MAX, migrated as $newSlope.")
                if (newOffset != offsetMgdl) log("offset $offsetMgdl mg/dL is outside $OFFSET_MIN_MGDL..$OFFSET_MAX_MGDL, migrated as $newOffset mg/dL.")
                if (newSlope != 1.0) sp.putDouble(NEW_SLOPE, newSlope)
                if (newOffset != 0.0) sp.putDouble(NEW_OFFSET, newOffset)
                info("$old (${if (mmol) "mmol/L" else "mg/dL"}) migrated to '$NEW_SLOPE' = $newSlope, '$NEW_OFFSET' = $newOffset mg/dL. " +
                        "The port applies it to every xDrip value, not only to Libre 2, Libre 3 and G7 without raw.")
            }
        }
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    /** Every form a number can have in the device store (typed) or in an import file (text, maybe with a comma). */
    private fun asNumber(value: Any?): Double? = when (value) {
        is Double -> value
        is Float  -> value.toString().toDouble()
        is Int    -> value.toDouble()
        is Long   -> value.toDouble()
        is String -> value.trim().replace(',', '.').toDoubleOrNull()
        else      -> null
    }?.takeIf { it.isFinite() }

    private fun asBoolean(value: Any?): Boolean? = when (value) {
        is Boolean -> value
        is String  -> value.trim().toBooleanStrictOrNull()
        else       -> null
    }
}
