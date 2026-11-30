package app.aaps.kusi.whatif.variants

import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.DoubleKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.UnitDoubleKey
import kotlin.reflect.KMutableProperty1

/**
 * The knobs of v1 (DESIGN 5.3) and the settings v1 refuses (5.4, error E02). Classes A, B, C and D are all
 * listed here; dropping a class later is one filter in [all] (whether class D stays is still open).
 */
object Knobs {

    private fun dbl(name: String, cls: KnobClass, key: DoubleKey, p: KMutableProperty1<OapsProfileAutoIsf, Double>, enters: String, needs: Set<PhoneField> = emptySet(), note: String = "") =
        Knob(name, cls, KnobType.DOUBLE, key, p.name, { p.get(it) }, { o, v -> p.set(o, v as Double) }, key.min, key.max, enters, needs, note)

    private fun int(name: String, cls: KnobClass, key: IntKey, p: KMutableProperty1<OapsProfileAutoIsf, Int>, enters: String, note: String = "") =
        Knob(name, cls, KnobType.INT, key, p.name, { p.get(it) }, { o, v -> p.set(o, (v as Number).toInt()) }, key.min.toDouble(), key.max.toDouble(), enters, emptySet(), note)

    private fun bool(name: String, cls: KnobClass, key: BooleanKey?, p: KMutableProperty1<OapsProfileAutoIsf, Boolean>, enters: String, note: String = "") =
        Knob(name, cls, KnobType.BOOLEAN, key, p.name, { p.get(it) }, { o, v -> p.set(o, v as Boolean) }, null, null, enters, emptySet(), note)

    // ---- class A: AutoISF pre-step (exact) ----
    val enableAutoIsf = bool("enable_autoISF", KnobClass.A, BooleanKey.ApsUseAutoIsfWeights, OapsProfileAutoIsf::enable_autoISF, "autoISF(); false: variable_sens = profile ISF")
    val autoIsfMin = dbl("autoISF_min", KnobClass.A, DoubleKey.ApsAutoIsfMin, OapsProfileAutoIsf::autoISF_min, "autoISF() final limits")
    val autoIsfMax = dbl("autoISF_max", KnobClass.A, DoubleKey.ApsAutoIsfMax, OapsProfileAutoIsf::autoISF_max, "autoISF() final limits")
    val bgAccelWeight = dbl("bgAccel_ISF_weight", KnobClass.A, DoubleKey.ApsAutoIsfBgAccelWeight, OapsProfileAutoIsf::bgAccel_ISF_weight, "acce factor")
    val bgBrakeWeight = dbl("bgBrake_ISF_weight", KnobClass.A, DoubleKey.ApsAutoIsfBgBrakeWeight, OapsProfileAutoIsf::bgBrake_ISF_weight, "acce factor")
    val ppWeight = dbl("pp_ISF_weight", KnobClass.A, DoubleKey.ApsAutoIsfPpWeight, OapsProfileAutoIsf::pp_ISF_weight, "pp factor")
    val lowerRangeWeight = dbl("lower_ISFrange_weight", KnobClass.A, DoubleKey.ApsAutoIsfLowBgWeight, OapsProfileAutoIsf::lower_ISFrange_weight, "bg factor")
    val higherRangeWeight = dbl("higher_ISFrange_weight", KnobClass.A, DoubleKey.ApsAutoIsfHighBgWeight, OapsProfileAutoIsf::higher_ISFrange_weight, "bg factor")
    val duraWeight = dbl("dura_ISF_weight", KnobClass.A, DoubleKey.ApsAutoIsfDuraWeight, OapsProfileAutoIsf::dura_ISF_weight, "dura factor")
    val smbRatio = dbl("smb_delivery_ratio", KnobClass.A, DoubleKey.ApsAutoIsfSmbDeliveryRatio, OapsProfileAutoIsf::smb_delivery_ratio, "determine_varSMBratio -> smb_ratio")
    val smbRatioMin = dbl("smb_delivery_ratio_min", KnobClass.A, DoubleKey.ApsAutoIsfSmbDeliveryRatioMin, OapsProfileAutoIsf::smb_delivery_ratio_min, "determine_varSMBratio -> smb_ratio")
    val smbRatioMax = dbl("smb_delivery_ratio_max", KnobClass.A, DoubleKey.ApsAutoIsfSmbDeliveryRatioMax, OapsProfileAutoIsf::smb_delivery_ratio_max, "determine_varSMBratio -> smb_ratio")
    val smbRatioBgRange = dbl(
        "smb_delivery_ratio_bg_range", KnobClass.A, DoubleKey.ApsAutoIsfSmbDeliveryRatioBgRange, OapsProfileAutoIsf::smb_delivery_ratio_bg_range,
        "determine_varSMBratio", note = "passed raw: the plugin treats values below 10 as mmol/L"
    )
    val smbMaxRangeExtension = dbl("smb_max_range_extension", KnobClass.A, DoubleKey.ApsAutoIsfSmbMaxRangeExtension, OapsProfileAutoIsf::smb_max_range_extension, "determine_basal argument")
    val evenOnOddOff = bool("enableSMB_EvenOn_OddOff_always", KnobClass.A, BooleanKey.ApsAutoIsfSmbOnEvenTarget, OapsProfileAutoIsf::enableSMB_EvenOn_OddOff_always, "loop_smb")
    val iobThresholdPercent = int("iob_threshold_percent", KnobClass.A, IntKey.ApsAutoIsfIobThPercent, OapsProfileAutoIsf::iob_threshold_percent, "glue (iobTHvirtual), loop_smb, determine_basal")
    val autosensMax = dbl(
        "autosens_max", KnobClass.A, DoubleKey.AutosensMax, OapsProfileAutoIsf::autosens_max, "glue: resistanceMax, activitySensitivityRatio",
        note = "APPROX in loops where autosens was on: the stored autosens ratio was limited with the phone's autosens_max; exact with autosens off"
    )
    val lowTtLowersSens = bool("low_temptarget_lowers_sensitivity", KnobClass.A, BooleanKey.ApsAutoIsfLowTtLowersSens, OapsProfileAutoIsf::low_temptarget_lowers_sensitivity, "glue resistance mode, autoISF()")

    // ---- class B: determine_basal profile fields (exact) ----
    val maxIob = dbl(
        "max_iob", KnobClass.B, DoubleKey.ApsSmbMaxIob, OapsProfileAutoIsf::max_iob, "determine_basal and the pre-step iobTHvirtual",
        needs = setOf(PhoneField.PATIENT_TYPE), note = "the setting; clamped by the hard limit of the patient type; scale multiplies phone.max_iob_setting"
    )
    val maxBasal = dbl(
        "max_basal", KnobClass.B, DoubleKey.ApsMaxBasal, OapsProfileAutoIsf::max_basal, "determine_basal",
        needs = setOf(PhoneField.PATIENT_TYPE),
        note = "the setting; clamped as the constraint chain does (APPROX without phone.temp_basal_step); scale multiplies phone.max_basal_setting"
    )
    val maxDailyMultiplier = dbl(
        "max_daily_safety_multiplier", KnobClass.B, DoubleKey.ApsMaxDailyMultiplier, OapsProfileAutoIsf::max_daily_safety_multiplier, "determine_basal; re-clamps max_basal",
        needs = setOf(PhoneField.PATIENT_TYPE, PhoneField.MAX_BASAL_SETTING)
    )
    val currentBasalMultiplier = dbl(
        "current_basal_safety_multiplier", KnobClass.B, DoubleKey.ApsMaxCurrentBasalMultiplier, OapsProfileAutoIsf::current_basal_safety_multiplier,
        "determine_basal; re-clamps max_basal", needs = setOf(PhoneField.PATIENT_TYPE, PhoneField.MAX_BASAL_SETTING)
    )
    private const val SMB_SWITCH_NOTE = "stored value is already AND-ed with use_smb; true only where the phone had use_smb on (W06)"
    private const val FILTERED_SMB_SWITCH_NOTE = "stored value is already AND-ed with use_smb and advanced filtering; true only where the phone had both on (W06)"
    val smbAlways = bool("enableSMB_always", KnobClass.B, BooleanKey.ApsUseSmbAlways, OapsProfileAutoIsf::enableSMB_always, "determine_basal enable_smb", FILTERED_SMB_SWITCH_NOTE)
    val smbWithCob = bool("enableSMB_with_COB", KnobClass.B, BooleanKey.ApsUseSmbWithCob, OapsProfileAutoIsf::enableSMB_with_COB, "determine_basal enable_smb", SMB_SWITCH_NOTE)
    val smbWithLowTt = bool("enableSMB_with_temptarget", KnobClass.B, BooleanKey.ApsUseSmbWithLowTt, OapsProfileAutoIsf::enableSMB_with_temptarget, "determine_basal enable_smb", SMB_SWITCH_NOTE)
    val smbWithHighTt = bool("allowSMB_with_high_temptarget", KnobClass.B, BooleanKey.ApsUseSmbWithHighTt, OapsProfileAutoIsf::allowSMB_with_high_temptarget, "determine_basal enable_smb", SMB_SWITCH_NOTE)
    val smbAfterCarbs = bool("enableSMB_after_carbs", KnobClass.B, BooleanKey.ApsUseSmbAfterCarbs, OapsProfileAutoIsf::enableSMB_after_carbs, "determine_basal enable_smb", FILTERED_SMB_SWITCH_NOTE)

    /**
     * Shortcut: `use_smb: false` turns SMB off as the phone does: microBolusAllowed false (isSMBModeEnabled) and the
     * five SMB switches above false (`true` is E02).
     */
    val useSmb = Knob(
        "use_smb", KnobClass.B, KnobType.BOOLEAN, BooleanKey.ApsUseSmb, null, null, null, null, null,
        "microBolusAllowed (loop_smb, determine_basal) and the five SMB switches", note = "only false; true is refused (the stored switches already hold use_smb)"
    )
    /**
     * The phone stores constraintsChecker.isUAMEnabled(). In this build that chain is the preference alone
     * (OpenAPSAutoISFPlugin.isUAMEnabled; SensitivityOref1Plugin's check only runs while Oref1 is enabled, so it never
     * refuses), so a what-if on it is exact and needs no W06.
     */
    val enableUam = bool("enableUAM", KnobClass.B, BooleanKey.ApsUseUam, OapsProfileAutoIsf::enableUAM, "determine_basal", "the isUAMEnabled chain is the preference alone")
    val maxSmbBasalMinutes = int("maxSMBBasalMinutes", KnobClass.B, IntKey.ApsMaxMinutesOfBasalToLimitSmb, OapsProfileAutoIsf::maxSMBBasalMinutes, "determine_basal SMB cap")
    val maxUamSmbBasalMinutes = int("maxUAMSMBBasalMinutes", KnobClass.B, IntKey.ApsUamMaxMinutesOfBasalToLimitSmb, OapsProfileAutoIsf::maxUAMSMBBasalMinutes, "determine_basal SMB cap")
    val smbInterval = int("SMBInterval", KnobClass.B, IntKey.ApsMaxSmbFrequency, OapsProfileAutoIsf::SMBInterval, "determine_basal")
    val carbsReqThreshold = int("carbsReqThreshold", KnobClass.B, IntKey.ApsCarbsRequestThreshold, OapsProfileAutoIsf::carbsReqThreshold, "determine_basal")
    val lgsThreshold = Knob(
        "lgsThreshold", KnobClass.B, KnobType.BG, UnitDoubleKey.ApsLgsThreshold, OapsProfileAutoIsf::lgsThreshold.name,
        { OapsProfileAutoIsf::lgsThreshold.get(it) }, { o, v -> OapsProfileAutoIsf::lgsThreshold.set(o, (v as Number).toDouble().toInt()) },
        UnitDoubleKey.ApsLgsThreshold.minMgdl.toDouble(), UnitDoubleKey.ApsLgsThreshold.maxMgdl.toDouble(), "determine_basal", note = "mg/dL; stored as a whole number"
    )
    val bolusIncrement = Knob(
        "bolus_increment", KnobClass.B, KnobType.DOUBLE, null, OapsProfileAutoIsf::bolus_increment.name,
        { OapsProfileAutoIsf::bolus_increment.get(it) }, { o, v -> OapsProfileAutoIsf::bolus_increment.set(o, v as Double) }, 0.01, 1.0,
        "determine_basal SMB rounding", note = "the pump's bolus step, not a preference"
    )
    val sensitivityRaisesTarget = bool("sensitivity_raises_target", KnobClass.B, BooleanKey.ApsSensitivityRaisesTarget, OapsProfileAutoIsf::sensitivity_raises_target, "determine_basal target adjustment")
    val resistanceLowersTarget = bool("resistance_lowers_target", KnobClass.B, BooleanKey.ApsResistanceLowersTarget, OapsProfileAutoIsf::resistance_lowers_target, "determine_basal target adjustment")
    val targetLow = Knob(
        "target_low", KnobClass.B, KnobType.BG, null, OapsProfileAutoIsf::min_bg.name, { OapsProfileAutoIsf::min_bg.get(it) }, null,
        HardLimits.LIMIT_MIN_BG.start, HardLimits.LIMIT_MIN_BG.endInclusive, "min_bg, target_bg, the autoISF() target, the activity monitor's bg < target",
        note = "profile target; only loops without a temp target; APPROX where it turns inactivity detection on and inactivity_scale_factor is not set"
    )
    val targetHigh = Knob(
        "target_high", KnobClass.B, KnobType.BG, null, OapsProfileAutoIsf::max_bg.name, { OapsProfileAutoIsf::max_bg.get(it) }, null,
        HardLimits.LIMIT_MAX_BG.start, HardLimits.LIMIT_MAX_BG.endInclusive, "max_bg, target_bg, the autoISF() target, the activity monitor's bg < target",
        note = "profile target; only loops without a temp target; APPROX where it turns inactivity detection on and inactivity_scale_factor is not set"
    )

    // ---- class C: activity (exact, recomputed from the stored category) ----
    val activityScaleFactor = Knob(
        "activity_scale_factor", KnobClass.C, KnobType.DOUBLE, DoubleKey.ActivityScaleFactor, null, null, null,
        DoubleKey.ActivityScaleFactor.min, DoubleKey.ActivityScaleFactor.max, "activity ratio (1 - 0.3a, partial 1 - 0.15a)",
        note = "the stored value is not in the loop: scale is refused, use set"
    )
    val inactivityScaleFactor = Knob(
        "inactivity_scale_factor", KnobClass.C, KnobType.DOUBLE, DoubleKey.InactivityScaleFactor, null, null, null,
        DoubleKey.InactivityScaleFactor.min, DoubleKey.InactivityScaleFactor.max, "inactivity ratio (1 + 0.2i, partial 1 + 0.1i)",
        note = "the stored value is not in the loop: scale is refused, use set"
    )

    // ---- class D: approximate ----
    val isf = Knob(
        "isf", KnobClass.D, KnobType.BG, null, OapsProfileAutoIsf::sens.name, { OapsProfileAutoIsf::sens.get(it) }, { o, v -> OapsProfileAutoIsf::sens.set(o, v as Double) },
        HardLimits.LIMIT_ISF.start, HardLimits.LIMIT_ISF.endInclusive, "autoISF() profile ISF and determine_basal",
        note = "APPROX: the stored meal slopes and autosens used the phone's ISF; use scale, ISF varies by hour; outside 2..1000 mg/dL the phone does not loop (W07)"
    )
    val highTtRaisesSens = bool(
        "high_temptarget_raises_sensitivity", KnobClass.D, BooleanKey.ApsAutoIsfHighTtRaisesSens, OapsProfileAutoIsf::high_temptarget_raises_sensitivity,
        "glue exercise mode, autoISF()", "APPROX: only in a high temp target; the stored IOB array used the phone's value"
    )
    val halfBasalExerciseTarget = int(
        "half_basal_exercise_target", KnobClass.D, IntKey.ApsAutoIsfHalfBasalExerciseTarget, OapsProfileAutoIsf::half_basal_exercise_target,
        "glue and autoISF() in exercise or resistance mode", "APPROX: only in exercise or resistance TT; the stored IOB array used the phone's value"
    )

    val all: List<Knob> = listOf(
        enableAutoIsf, autoIsfMin, autoIsfMax, bgAccelWeight, bgBrakeWeight, ppWeight, lowerRangeWeight, higherRangeWeight, duraWeight,
        smbRatio, smbRatioMin, smbRatioMax, smbRatioBgRange, smbMaxRangeExtension, evenOnOddOff, iobThresholdPercent, autosensMax, lowTtLowersSens,
        maxIob, maxBasal, maxDailyMultiplier, currentBasalMultiplier, smbAlways, smbWithCob, smbWithLowTt, smbWithHighTt, smbAfterCarbs, useSmb,
        enableUam, maxSmbBasalMinutes, maxUamSmbBasalMinutes, smbInterval, carbsReqThreshold, lgsThreshold, bolusIncrement,
        sensitivityRaisesTarget, resistanceLowersTarget, targetLow, targetHigh,
        activityScaleFactor, inactivityScaleFactor,
        isf, highTtRaisesSens, halfBasalExerciseTarget
    )

    private val byName: Map<String, Knob> = all.associateBy { it.name }

    fun find(name: String): Knob? = byName[name]

    /** The five SMB switches `use_smb: false` turns off. */
    val smbSwitches: List<Knob> = listOf(smbAlways, smbWithCob, smbWithLowTt, smbWithHighTt, smbAfterCarbs)

    /** The two SMB switches the phone also AND-s with advanced filtering (isAdvancedFilteringEnabled: the BG source). */
    val filteredSmbSwitches: List<Knob> = listOf(smbAlways, smbAfterCarbs)

    private const val M2_PARABOLA = "the phone stores the glucose status already fitted; needs milestone 2 (rebuild)"
    private const val M2_INPUTS = "the IOB array, COB and meal data are stored precomputed; needs milestone 2"
    private const val M2_AUTOSENS = "the autosens ratio is stored; needs milestone 2"
    private const val M3_ACTIVITY = "needs the activity monitor from the stored steps (sleep state not stored); milestone 3"
    private const val NOT_A_SETTING = "computed by the phone in every loop, not a setting"

    /** Settings refused in v1 (DESIGN 5.4) with the reason for E02. Keys and profile names both. */
    val unsupported: Map<String, String> = linkedMapOf(
        "autoisf_parabola_smoothed" to M2_PARABOLA, "autoisf_parabola_min_minutes" to M2_PARABOLA, "parabola" to M2_PARABOLA,
        "basal" to M2_INPUTS, "current_basal" to M2_INPUTS, "profile_percentage" to M2_INPUTS, "dia" to M2_INPUTS, "insulin_peak" to M2_INPUTS,
        "insulin_end_time" to M2_INPUTS, "insulin_concentration" to M2_INPUTS, "carb_ratio" to M2_INPUTS, "max_daily_basal" to M2_INPUTS,
        "use_autosens" to M2_AUTOSENS, "autosens_min" to M2_AUTOSENS, "autosens_adjust_targets" to M2_AUTOSENS,
        "inactivity_idle_start" to M3_ACTIVITY, "inactivity_idle_end" to M3_ACTIVITY, "ignore_inactivity_overnight" to M3_ACTIVITY,
        "activity_detection" to M3_ACTIVITY, "activity_step_source" to M3_ACTIVITY,
        "variable_sens" to NOT_A_SETTING, "temptargetSet" to NOT_A_SETTING, "recent_steps_5_minutes" to NOT_A_SETTING,
        "recent_steps_10_minutes" to NOT_A_SETTING, "recent_steps_15_minutes" to NOT_A_SETTING, "recent_steps_30_minutes" to NOT_A_SETTING,
        "recent_steps_60_minutes" to NOT_A_SETTING, "phone_moved" to NOT_A_SETTING, "now" to NOT_A_SETTING, "time_since_start" to NOT_A_SETTING,
        "out_units" to NOT_A_SETTING, "autoISF_version" to NOT_A_SETTING, "skip_neutral_temps" to NOT_A_SETTING, "maxCOB" to NOT_A_SETTING,
        "remainingCarbsCap" to NOT_A_SETTING, "A52_risk_enable" to NOT_A_SETTING, "min_5m_carbimpact" to NOT_A_SETTING,
        "adv_target_adjustments" to NOT_A_SETTING, "exercise_mode" to NOT_A_SETTING, "min_bg" to "use target_low", "max_bg" to "use target_high",
        "target_bg" to "use target_low and target_high", "sens" to "use isf"
    )
}
