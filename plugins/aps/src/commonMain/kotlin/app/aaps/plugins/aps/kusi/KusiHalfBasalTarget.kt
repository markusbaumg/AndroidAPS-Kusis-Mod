package app.aaps.plugins.aps.kusi

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.keys.IntKey

/**
 * KUSI: range guard for `half_basal_exercise_target` where the loop reads it.
 *
 * The preference store hands out whatever is stored, without looking at the limits of the key. A value that
 * came from AutoISF 3.2.1 on AAPS 3.4 can be in mmol/L (see `KusiHalfBasalTargetMigration`), and 9 read as
 * 9 mg/dL turns the exercise formula upside down: `c = 9 - 100` is negative, so a high temp target gives the
 * autosens maximum as sensitivity ratio instead of a ratio below 1.
 *
 * The migration repairs the stored value. This guard is the second line: whatever is stored, a value outside
 * the limits of the key (120 to 200 mg/dL) never reaches the IOB calculation or `determine_basal`. The
 * default 160 mg/dL is used and a line is logged in every run, so it shows up in the log. A value inside the
 * limits is returned unchanged.
 */
internal object KusiHalfBasalTarget {

    fun guarded(storedMgdl: Int, aapsLogger: AAPSLogger): Int {
        val key = IntKey.ApsAutoIsfHalfBasalExerciseTarget
        if (storedMgdl in key.min..key.max) return storedMgdl
        aapsLogger.warn(LTag.APS, "KUSI: ${key.key} = $storedMgdl is outside ${key.min}..${key.max} mg/dL, using the default ${key.defaultValue} mg/dL")
        return key.defaultValue
    }
}
