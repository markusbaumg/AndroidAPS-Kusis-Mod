package app.aaps.kusi.whatif.engine

import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.core.interfaces.utils.Round
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.DoubleKey
import app.aaps.core.keys.IntKey
import app.aaps.kusi.whatif.engine.fakes.MapPreferences
import app.aaps.kusi.whatif.input.ActivityInput
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.kusi.whatif.variants.Knob
import app.aaps.kusi.whatif.variants.KnobClass
import app.aaps.kusi.whatif.variants.KnobType
import app.aaps.kusi.whatif.variants.Knobs
import kotlin.math.max
import kotlin.math.min

/** `set` puts in an absolute value, `scale` multiplies the value stored in each loop (DESIGN 5.2). */
enum class Op { SET, SCALE }

/** One knob change that applies to one loop (the variant compiler resolves windows into these). */
data class KnobChange(val knob: Knob, val op: Op, val value: Any) {

    init {
        require(op == Op.SET || knob.numeric) { "scale is only for numbers; '${knob.name}' is a switch" }
        require(knob.type != KnobType.BOOLEAN || value is Boolean) { "'${knob.name}' takes true or false" }
        require(knob.type == KnobType.BOOLEAN || value is Number) { "'${knob.name}' takes a number" }
    }
}

/** The settings of one loop: what the plugin, autoISF() and determine_basal get. */
data class LoopSettings(
    val profile: OapsProfileAutoIsf,
    val activity: ActivityInput,
    /** Profile ISF and target that autoISF() reads (RunProfile), mg/dL. */
    val isfMgdl: Double,
    val targetMgdl: Double,
    /** Text notes per clamped value, e.g. "autoISF_max 3.6 -> 3.0 (AAPS limit)"; CSV column `clamps`. */
    val clamps: List<String>,
    /**
     * The what-if is approximate in this loop: a class D knob applied, or `autosens_max` changed in a loop where autosens
     * was on (the stored autosens ratio was limited with the phone's autosens_max, and v1 cannot recompute it).
     */
    val approx: Boolean,
    /** Knobs that matched the loop but could not apply to it (e.g. target_low in a temp-target loop). */
    val notApplied: List<String>,
    /** Knobs that apply to this loop (a variant is in its window only when this is not empty). */
    val applied: List<String>,
    /** A `scale` result was clamped to the AAPS range (warning W04). */
    val scaleClamped: Boolean = false,
    /**
     * microBolusAllowed for loop_smb and determine_basal, null = the stored one. `use_smb: false` sets it to false, as
     * the phone's constraint chain does (isSMBModeEnabled is false when use_smb is off).
     */
    val microBolusAllowed: Boolean? = null
)

/**
 * Builds the settings of one loop in three steps (DESIGN 4.3): the stored OapsProfileAutoIsf (mirrored into
 * MapPreferences for every pre-step key), the `phone:` block, then the variant's changes for this loop.
 * A knob that is both a profile field and a preference key is always written to both: [mirror] fills the
 * preferences from the final profile.
 */
object Settings {

    fun baseline(input: LoopInput): LoopSettings = build(input, emptyList(), null)

    fun build(input: LoopInput, changes: List<KnobChange>, phone: PhoneSettings?): LoopSettings {
        val stored = input.profile
        val p = stored.copy()
        val clamps = mutableListOf<String>()
        val notApplied = mutableListOf<String>()
        val applied = mutableListOf<String>()
        var approx = false
        var activityScale: Double? = null
        var inactivityScale: Double? = null
        var targetLow: Double? = null
        var targetHigh: Double? = null
        var maxBasalSetting: Double? = null
        var maxIobSetting: Double? = null
        var reclampBasal = false
        var microBolusAllowed: Boolean? = null

        var scaleClamped = false
        for (change in changes) {
            val knob = change.knob
            val value: Any = when (knob.type) {
                KnobType.BOOLEAN -> change.value as Boolean
                else             -> {
                    val before = clamps.size
                    resolveNumber(knob, change, stored, clamps).also { if (change.op == Op.SCALE && clamps.size > before) scaleClamped = true }
                }
            }
            if (knob.cls == KnobClass.D || (knob == Knobs.autosensMax && autosensOn(input))) approx = true
            when (knob) {
                Knobs.useSmb                -> {
                    require(value == false) { "use_smb: true is not supported (the stored SMB switches already hold use_smb)" }
                    // as on the phone with use_smb off: the switches are AND-ed with it, and isSMBModeEnabled() is false
                    Knobs.smbSwitches.forEach { it.write!!(p, false) }
                    microBolusAllowed = false
                }

                Knobs.maxIob                -> maxIobSetting = value as Double
                Knobs.maxBasal              -> maxBasalSetting = value as Double
                Knobs.maxDailyMultiplier, Knobs.currentBasalMultiplier -> {
                    knob.write!!(p, value)
                    reclampBasal = true
                }

                Knobs.targetLow             -> targetLow = value as Double
                Knobs.targetHigh            -> targetHigh = value as Double
                Knobs.activityScaleFactor   -> activityScale = value as Double
                Knobs.inactivityScaleFactor -> inactivityScale = value as Double
                else                        -> knob.write!!(p, value)
            }
            applied += knob.name
        }

        // Constraint chain (max_iob, max_basal): only when a knob touched it, from the `phone:` settings.
        if (maxIobSetting != null) {
            val pt = phone?.patientType ?: error("'max_iob' needs phone.patient_type (E11)")
            if (ConstraintClamp.isLgs(stored.max_iob, phone.maxIobSetting ?: maxIobSetting)) {
                notApplied += "max_iob (LGS loop: max_iob forced to 0)"
                applied -= Knobs.maxIob.name
            } else p.max_iob = ConstraintClamp.maxIob(maxIobSetting, pt).also { if (it != maxIobSetting) clamps += "max_iob $maxIobSetting -> $it (hard limit)" }
        }
        if (maxBasalSetting != null || reclampBasal) {
            val pt = phone?.patientType ?: error("max_basal and the basal multipliers need phone.patient_type (E11)")
            val setting = maxBasalSetting ?: phone.maxBasalSetting ?: error("the basal multipliers need phone.max_basal_setting (E11)")
            p.max_basal = ConstraintClamp.maxBasal(setting, pt, p.max_daily_basal, p.current_basal, p.max_daily_safety_multiplier, p.current_basal_safety_multiplier)
                .also { if (it != setting) clamps += "max_basal $setting -> $it (constraint chain)" }
        }

        // Profile target: only in loops without a temp target (with one, the TT decides min/max/target).
        if (targetLow != null || targetHigh != null) {
            if (input.tempTarget != null) {
                notApplied += "target (temp target active)"
                applied -= Knobs.targetLow.name
                applied -= Knobs.targetHigh.name
            } else {
                val low = targetLow ?: stored.min_bg
                val high = max(targetHigh ?: stored.max_bg, low)
                // as invoke(): min/max rounded to 0.1 and hard-limited, target = verifyHardLimits((low + high) / 2)
                p.min_bg = clampTo(Round.roundTo(low, 0.1), HardLimits.LIMIT_MIN_BG)
                p.max_bg = clampTo(Round.roundTo(high, 0.1), HardLimits.LIMIT_MAX_BG)
                p.target_bg = clampTo((low + high) / 2, HardLimits.LIMIT_TARGET_BG)
            }
        }

        val activity = if (activityScale != null || inactivityScale != null) ActivityRecalc.apply(input.activity, activityScale, inactivityScale) else input.activity
        return LoopSettings(p, activity, p.sens, p.target_bg, clamps, approx, notApplied, applied, scaleClamped, microBolusAllowed)
    }

    /** invoke() stores sensResult "autosens disabled" when autosens is off; then the ratio is 1.0 whatever autosens_max is. */
    fun autosensOn(input: LoopInput): Boolean = input.autosens.sensResult != AUTOSENS_DISABLED

    const val AUTOSENS_DISABLED = "autosens disabled"

    /** `set` or `scale` of a numeric knob, rounded for Int knobs and clamped to the AAPS range. */
    private fun resolveNumber(knob: Knob, change: KnobChange, stored: OapsProfileAutoIsf, clamps: MutableList<String>): Double {
        val raw = (change.value as Number).toDouble()
        var v = when (change.op) {
            Op.SET   -> raw
            Op.SCALE -> {
                val base = (knob.read?.invoke(stored) as? Number)?.toDouble() ?: error("'${knob.name}' has no stored value to scale")
                base * raw
            }
        }
        if (knob.type == KnobType.INT) v = Math.round(v).toDouble()
        val lo = knob.min
        val hi = knob.max
        if (lo != null && hi != null && (v < lo || v > hi)) {
            val c = min(max(v, lo), hi)
            clamps += "${knob.name} ${fmt(v)} -> ${fmt(c)} (AAPS range)"
            v = c
        }
        return if (knob.type == KnobType.INT) Math.round(v).toDouble() else v
    }

    private fun clampTo(v: Double, r: ClosedFloatingPointRange<Double>) = min(max(v, r.start), r.endInclusive)

    private fun fmt(v: Double): String = if (v == Math.rint(v)) v.toLong().toString() else v.toString()

    /**
     * Preference key <- OapsProfileAutoIsf field, for every setting the pre-step reads (DESIGN 4.3 step 1).
     * The plugin builds these profile fields from the same keys, so both sides always agree.
     */
    fun mirror(preferences: MapPreferences, p: OapsProfileAutoIsf) {
        preferences.put(BooleanKey.ApsUseAutoIsfWeights, p.enable_autoISF)
        preferences.put(DoubleKey.ApsAutoIsfMin, p.autoISF_min)
        preferences.put(DoubleKey.ApsAutoIsfMax, p.autoISF_max)
        preferences.put(DoubleKey.ApsAutoIsfBgAccelWeight, p.bgAccel_ISF_weight)
        preferences.put(DoubleKey.ApsAutoIsfBgBrakeWeight, p.bgBrake_ISF_weight)
        preferences.put(DoubleKey.ApsAutoIsfPpWeight, p.pp_ISF_weight)
        preferences.put(DoubleKey.ApsAutoIsfLowBgWeight, p.lower_ISFrange_weight)
        preferences.put(DoubleKey.ApsAutoIsfHighBgWeight, p.higher_ISFrange_weight)
        preferences.put(DoubleKey.ApsAutoIsfDuraWeight, p.dura_ISF_weight)
        preferences.put(DoubleKey.ApsAutoIsfSmbDeliveryRatio, p.smb_delivery_ratio)
        preferences.put(DoubleKey.ApsAutoIsfSmbDeliveryRatioMin, p.smb_delivery_ratio_min)
        preferences.put(DoubleKey.ApsAutoIsfSmbDeliveryRatioMax, p.smb_delivery_ratio_max)
        preferences.put(DoubleKey.ApsAutoIsfSmbDeliveryRatioBgRange, p.smb_delivery_ratio_bg_range)
        preferences.put(DoubleKey.ApsAutoIsfSmbMaxRangeExtension, p.smb_max_range_extension)
        preferences.put(BooleanKey.ApsAutoIsfSmbOnEvenTarget, p.enableSMB_EvenOn_OddOff_always)
        preferences.put(IntKey.ApsAutoIsfIobThPercent, p.iob_threshold_percent)
        // profile value = SMBDefaults.exercise_mode (false) || preference
        preferences.put(BooleanKey.ApsAutoIsfHighTtRaisesSens, p.high_temptarget_raises_sensitivity)
        preferences.put(BooleanKey.ApsAutoIsfLowTtLowersSens, p.low_temptarget_lowers_sensitivity)
        preferences.put(IntKey.ApsAutoIsfHalfBasalExerciseTarget, p.half_basal_exercise_target)
        preferences.put(DoubleKey.AutosensMax, p.autosens_max)
    }
}
