// KUSI: replay harness. TEST-ONLY, never shipped.
//
// The small part of the AAPS 3.4.2.6 app surface that the reference copies in this package read.
// The names are the 3.4 names on purpose: the copied files do not import the port's classes of the
// same name, so `Constants`, `GlucoseUnit`, `Preferences`, `BooleanKey` ... resolve to these shims and
// the copied code stays unchanged. Values are those of upstream/3.4.2.6+aisf3.2.1.
package kusi.reference321

import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.GlucoseStatus
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** core/data Constants of 3.4.2.6: the mmol factor is 18.0 (the port: 18.01559). */
object Constants {

    const val MMOLL_TO_MGDL = 18.0 // 18.0182;
    const val MGDL_TO_MMOLL = 1 / MMOLL_TO_MGDL
    const val NORMAL_TARGET_MGDL = 99 // 5.5 mmol/l = 99.1 mg/dL; use 99 to ensure consistent behavior across mg/dL and mmol/l units
}

/** GlucoseUnit.Companion of 3.4.2.6. */
object GlucoseUnit {

    const val MMOLL_TO_MGDL = 18.0 // 18.0182;
    const val MGDL_TO_MMOLL = 1 / MMOLL_TO_MGDL
}

/** SMBDefaults.exercise_mode of 3.4.2.6. */
object SMBDefaults {

    const val exercise_mode = false
}

/** HardLimits of 3.4.2.6: the limits AutoISF uses, and the clamp of HardLimitsImpl.verifyHardLimits. */
object HardLimits {

    val LIMIT_TARGET_BG = doubleArrayOf(80.0, 200.0)
    val LIMIT_TEMP_TARGET_BG = doubleArrayOf(72.0, 200.0)

    @Suppress("UNUSED_PARAMETER")
    fun verifyHardLimits(value: Double, valueName: Int, lowLimit: Double, highLimit: Double): Double {
        var newValue = value
        if (newValue < lowLimit || newValue > highLimit) {
            newValue = max(newValue, lowLimit)
            newValue = min(newValue, highLimit)
        }
        return newValue
    }
}

enum class BooleanKey {
    ApsUseAutoIsfWeights, ApsAutoIsfHighTtRaisesSens, ApsAutoIsfLowTtLowersSens, ApsAutoIsfSmbOnEvenTarget,
    ApsActivityDetection, ActivityMonitorOvernight, ActivityMonitorStepsActive, ActivityMonitorStepsInactive,
    ActivityMonitorShowStepsFromSmartphone, FslCalibrationEnd, FslCalibrationTrigger
}

enum class DoubleKey {
    ApsAutoIsfMax, ApsAutoIsfMin, ApsAutoIsfBgAccelWeight, ApsAutoIsfBgBrakeWeight, ApsAutoIsfPpWeight,
    ApsAutoIsfLowBgWeight, ApsAutoIsfHighBgWeight, ApsAutoIsfDuraWeight, ApsAutoIsfSmbDeliveryRatio,
    ApsAutoIsfSmbDeliveryRatioMin, ApsAutoIsfSmbDeliveryRatioMax, ApsAutoIsfSmbDeliveryRatioBgRange,
    ApsAutoIsfSmbMaxRangeExtension, ActivityMonitorRatio, ActivityScaleFactor, InactivityScaleFactor, AutosensMax
}

enum class IntKey { ApsAutoIsfIobThPercent, FslCalibrationDuration, ActivityMonitorIdleStart, ActivityMonitorIdleEnd }

enum class LongKey { FslCalibrationStart, AppStart }

/**
 * Preferences of the reference code. A value that was not set fails the test instead of silently
 * answering a default, so every comparison states its settings.
 */
class Preferences {

    private val booleans = mutableMapOf<BooleanKey, Boolean>()
    private val doubles = mutableMapOf<DoubleKey, Double>()
    private val ints = mutableMapOf<IntKey, Int>()
    private val longs = mutableMapOf<LongKey, Long>()

    fun get(key: BooleanKey): Boolean = booleans[key] ?: error("reference321 preference $key not set")
    fun get(key: DoubleKey): Double = doubles[key] ?: error("reference321 preference $key not set")
    fun get(key: IntKey): Int = ints[key] ?: error("reference321 preference $key not set")
    fun get(key: LongKey): Long = longs[key] ?: error("reference321 preference $key not set")
    fun put(key: BooleanKey, value: Boolean) { booleans[key] = value }
    fun put(key: DoubleKey, value: Double) { doubles[key] = value }
    fun put(key: IntKey, value: Int) { ints[key] = value }
    fun put(key: LongKey, value: Long) { longs[key] = value }

    /**
     * FreeStyle Libre calibration is not running: the 3.2.1 "calibration stops SMB / the parabola"
     * block stays off. The port removed that feature (commit e1969ebecf).
     */
    fun noCalibration(): Preferences = apply {
        put(IntKey.FslCalibrationDuration, 20)
        put(LongKey.FslCalibrationStart, 0L)
        put(BooleanKey.FslCalibrationEnd, false)
        put(BooleanKey.FslCalibrationTrigger, false)
    }
}

/** AIV (the AutoISF values row) of 3.4.2.6. */
data class AIV(
    var timestamp: Long = 0L,
    var acceIsf: Double = 1.0,
    var bgIsf: Double = 1.0,
    var ppIsf: Double = 1.0,
    var driftIsf: Double = 1.0,
    var duraIsf: Double = 1.0,
    var finalIsf: Double = 1.0,
    var iobThEffective: Double = 0.0
)

/** What autoISF() reads from the profile. */
interface Profile {

    fun getProfileIsfMgdl(): Double
    fun getTargetMgdl(): Double
}

/** A running temp target, as far as autoISF() reads it. */
class TempTarget321(private val targetMgdl: Double) {

    fun target(): Double = targetMgdl
}

class Flag321(private val value: Boolean) {

    fun value(): Boolean = value
}

class AutosensData321(val autosensResult: AutosensResult)

/** ProfileUtilImpl.fromMgdlToStringInUnits of 3.4.2.6: 0 decimals in mg/dL, 1 decimal in mmol/L with the factor 18.0. */
class ProfileUtil321(private val mmol: Boolean) {

    private val symbols = DecimalFormatSymbols(Locale.US)
    fun fromMgdlToStringInUnits(valueInMgdl: Double?): String =
        valueInMgdl?.let {
            if (mmol) DecimalFormat("0.0", symbols).format(it * GlucoseUnit.MGDL_TO_MMOLL) else DecimalFormat("0", symbols).format(it)
        } ?: ""
}

/**
 * Everything the reference AutoISF code reads from the running app, as plain values a test sets.
 * One object stands in for dateUtil, persistenceLayer, glucoseStatusProvider, constraintsChecker,
 * iobCobCalculator and automationStateService of the plugin.
 */
class Env321(
    val preferences: Preferences = Preferences().noCalibration(),
    var mmol: Boolean = false
) {

    var nowMillis: Long = 0L
    var tempTargetMgdl: Double? = null
    var glucoseStatusData: GlucoseStatus? = null
    var autosensEnabled: Boolean = true
    var autosensRatio: Double? = 1.0
    var halfBasalExerciseTargetUserUnits: Double = 160.0
    var recentSteps5Minutes: Int = 0
    var recentSteps10Minutes: Int = 0
    var recentSteps15Minutes: Int = 0
    var recentSteps30Minutes: Int = 0
    var recentSteps60Minutes: Int = 0
    var phoneMoved: Boolean = false
    val states = mutableMapOf<String, String>()
    val profileUtil get() = ProfileUtil321(mmol)

    fun now(): Long = nowMillis

    @Suppress("UNUSED_PARAMETER")
    fun getTemporaryTargetActiveAt(timestamp: Long): TempTarget321? = tempTargetMgdl?.let { TempTarget321(it) }
    fun isAutosensModeEnabled() = Flag321(autosensEnabled)

    @Suppress("UNUSED_PARAMETER")
    fun getLastAutosensDataWithWaitForCalculationFinish(reason: String): AutosensData321? =
        autosensRatio?.let { AutosensData321(AutosensResult(ratio = it)) }

    fun hasStateValues(name: String): Boolean = states.containsKey(name)
    fun inState(name: String, value: String): Boolean = states[name] == value
    fun getState(name: String): String = states[name] ?: ""
    fun setState(name: String, value: String) { states[name] = value }
}
