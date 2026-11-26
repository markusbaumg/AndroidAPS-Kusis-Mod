package app.aaps.implementation.maintenance.migration.kusi

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.sharedPreferences.KeyValueStore
import kotlin.math.roundToInt

/**
 * KUSI: brings `half_basal_exercise_target` from the form AutoISF 3.2.1 on AAPS 3.4 kept it in to the whole
 * mg/dL number AAPS 4 reads.
 *
 * ## What 3.4 stored
 *
 * The key was a `UnitDoubleKey` there. The settings screen saved the value converted to mg/dL as a Float
 * (`AdaptiveUnitPreference.persistString`), or as text when that failed, and `Preferences.put` saved whatever
 * number it was given. On reading, 3.4 did not trust either: `valueInCurrentUnitsDetect` took a number below
 * 36 for mmol/L and everything else for mg/dL, and the plugin then multiplied by 18.0 for a mmol/L user. So the
 * mg/dL value 3.4 dosed with was `stored < 36 ? stored * 18.0 : stored`, whatever the units setting said.
 *
 * ## What 4.x does with that
 *
 * The same name is an `IntKey` in mg/dL now, read without a range check. A stored Float or the text "162.0"
 * is not a whole number, so the default 160 is used and the user's value is silently gone. The text "9" or a
 * whole number 9 is read as 9 mg/dL. With a high temp target that gives `c = 9 - 100 < 0` in the exercise
 * formula, and the sensitivity ratio becomes the autosens maximum instead of a value below 1: more insulin
 * during exercise instead of less.
 *
 * ## What this does
 *
 * It applies the reading rule of 3.4 once and writes the result as a whole mg/dL number:
 *
 * - below 36: mmol/L, times 18.0 (the factor of 3.4, not the 18.01559 of 4.x, so the mg/dL value is the one
 *   3.4 worked with), rounded to the nearest whole number;
 * - 36 and above: already mg/dL, rounded.
 *
 * A result outside the limits of the key (120 to 200 mg/dL) cannot be a value the user set: the key is
 * removed, so the default 160 applies, and a line is logged. A value that is not a number is left alone and
 * logged; 4.x reads the default for it.
 *
 * It runs with the other preference migrations, on every start and on every import, and is guarded by its
 * own data: a whole number inside the limits is the migrated form and is never touched again. The limits 120
 * to 200 mg/dL are 6.7 to 11.1 mmol/L, far from 36 on both sides, so the magnitude test cannot take one form
 * for the other.
 */
object KusiHalfBasalTargetMigration {

    const val KEY = "half_basal_exercise_target"
    const val MIN_MGDL = 120
    const val MAX_MGDL = 200
    const val DEFAULT_MGDL = 160

    /** `GlucoseUnit.MMOLL_TO_MGDL` of AAPS 3.4. */
    const val LEGACY_MMOLL_TO_MGDL = 18.0

    /** Below this a number is mmol/L (`ProfileUtil.isMmol` of 3.4 and 4.x). */
    const val MGDL_FROM = 36.0

    fun migrate(sp: KeyValueStore, aapsLogger: AAPSLogger) {
        if (!sp.contains(KEY)) return
        val raw = sp.getAll()[KEY]
        if (raw is Int && raw in MIN_MGDL..MAX_MGDL) return
        val stored = asNumber(raw)
        if (stored == null) {
            aapsLogger.warn(LTag.CORE, "KUSI: not migrating '$KEY': not a number. Left in place, the default $DEFAULT_MGDL mg/dL is used.")
            return
        }
        val mgdl = toMgdl(stored)
        if (mgdl == null) {
            sp.remove(KEY)
            aapsLogger.warn(LTag.CORE, "KUSI: '$KEY' = $stored is outside $MIN_MGDL..$MAX_MGDL mg/dL in either unit. Removed, the default $DEFAULT_MGDL mg/dL is used.")
            return
        }
        sp.putInt(KEY, mgdl)
        aapsLogger.info(LTag.CORE, "KUSI: migrated '$KEY' from $stored to $mgdl mg/dL")
    }

    /** The mg/dL value 3.4 worked with for [stored], as a whole number, or null when it is outside the limits. */
    fun toMgdl(stored: Double): Int? {
        if (!stored.isFinite()) return null
        val mgdl = if (stored < MGDL_FROM) stored * LEGACY_MMOLL_TO_MGDL else stored
        // Compared before rounding to Int, so a huge number cannot wrap around into the limits.
        if (mgdl < MIN_MGDL - 0.5 || mgdl >= MAX_MGDL + 0.5) return null
        return mgdl.roundToInt().takeIf { it in MIN_MGDL..MAX_MGDL }
    }

    /** Every form a number can have in the device store (typed) or in an import file (text, maybe with a comma). */
    private fun asNumber(value: Any?): Double? = when (value) {
        is Double -> value
        is Float  -> value.toString().toDouble()
        is Int    -> value.toDouble()
        is Long   -> value.toDouble()
        is String -> value.trim().replace(',', '.').toDoubleOrNull()
        else      -> null
    }
}
