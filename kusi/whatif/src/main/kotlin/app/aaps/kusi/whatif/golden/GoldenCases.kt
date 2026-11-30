package app.aaps.kusi.whatif.golden

import app.aaps.core.data.configuration.Constants
import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusSMB
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.kusi.whatif.engine.fakes.TextProfileUtil
import app.aaps.kusi.whatif.engine.fakes.strict
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import kotlin.math.abs
import kotlin.math.exp

/**
 * The 11 hand-made cases of kusi/replay `DetermineBasalReplayTest` (same inputs, same expected values), run on
 * the jvm build of DetermineBasalAutoISF: the control that this build decides what the androidHostTest build of
 * the same code decides (CI smoke, `whatif golden`). Synthetic data only.
 */
object GoldenCases {

    const val AT = 1_767_268_800_000L // SeriesGenerator.END
    private const val TAU = 70.0
    private const val PROFILE_BASAL = 1.0

    data class Out(val units: Double?, val rate: Double?, val duration: Int?, val eventualBG: Double?, val insulinReq: Double?) {

        fun sameAs(o: Out) = close(units, o.units) && close(rate, o.rate) && duration == o.duration && close(eventualBG, o.eventualBG) && close(insulinReq, o.insulinReq)
        private fun close(a: Double?, b: Double?) = if (a == null || b == null) a == b else abs(a - b) <= 1e-9
    }

    fun RT.out() = Out(units, rate, duration, eventualBG, insulinReq)

    data class ProfileIn(
        val sens: Double = 50.0, val target: Double = 100.0, val tempTarget: Boolean = false,
        val allowSmbHighTt: Boolean = true, val mmol: Boolean = false, val halfBasalMgdl: Int = 160
    )

    class Case(
        val name: String, val bg: Double, val delta: Double, val iob: Double, val lastBolusAgoMs: Long = 60 * 60_000L,
        val profile: ProfileIn = ProfileIn(), val autosens: Double = 1.0, val activity: ActivityState = ActivityState(),
        val expected: Out
    ) {

        fun iobArray(): Array<IobTotal> = Array(48) { i ->
            val time = AT + i * 5 * 60_000L
            val v = iob * exp(-i * 5 / TAU)
            IobTotal(time = time, iob = v, activity = v / TAU, lastBolusTime = AT - lastBolusAgoMs, iobWithZeroTemp = IobTotal(time = time, iob = v, activity = v / TAU))
        }

        /** determine_basal with the arguments of the original test (pre-step outputs fixed: AAPS level, SMB ratio 0.5). */
        fun run(determineBasal: DetermineBasalAutoISF): RT = determineBasal.determine_basal(
            glucose_status = GlucoseStatusSMB(glucose = bg, delta = delta, shortAvgDelta = delta, longAvgDelta = delta, date = AT),
            currenttemp = CurrentTemp(0, 0.0, null),
            iob_data_array = iobArray(),
            profile = profile(profile),
            autosens_data = AutosensResult(ratio = autosens),
            meal_data = MealData(lastBolusTime = AT - lastBolusAgoMs, lastCarbTime = AT - 6 * 3600_000L, slopeFromMinDeviation = 0.0),
            microBolusAllowed = true,
            currentTime = AT,
            flatBGsDetected = false,
            autoIsfMode = true,
            loop_wanted_smb = "AAPS",
            profile_percentage = 100,
            smb_ratio = 0.5,
            smb_max_range_extension = 1.0,
            iob_threshold_percent = 100,
            activity_consoleLog = "",
            auto_isf_consoleError = mutableListOf(),
            auto_isf_consoleLog = mutableListOf(),
            activity = activity
        )
    }

    fun profile(p: ProfileIn) = OapsProfileAutoIsf(
        dia = 0.0, min_5m_carbimpact = 8.0, max_iob = 7.0, max_daily_basal = 1.0, max_basal = 4.0,
        min_bg = p.target, max_bg = p.target, target_bg = p.target, carb_ratio = 10.0, sens = p.sens,
        autosens_adjust_targets = false, max_daily_safety_multiplier = 3.0, current_basal_safety_multiplier = 4.0,
        high_temptarget_raises_sensitivity = false, low_temptarget_lowers_sensitivity = false,
        sensitivity_raises_target = false, resistance_lowers_target = false, adv_target_adjustments = false, exercise_mode = false,
        half_basal_exercise_target = p.halfBasalMgdl, maxCOB = 120, skip_neutral_temps = false, remainingCarbsCap = 90, enableUAM = true,
        A52_risk_enable = false, SMBInterval = 3, enableSMB_with_COB = false, enableSMB_with_temptarget = false,
        allowSMB_with_high_temptarget = p.allowSmbHighTt, enableSMB_always = true, enableSMB_after_carbs = false,
        maxSMBBasalMinutes = 30, maxUAMSMBBasalMinutes = 30, bolus_increment = 0.05, carbsReqThreshold = 1, current_basal = PROFILE_BASAL,
        temptargetSet = p.tempTarget, autosens_max = 1.2, out_units = if (p.mmol) "mmol/L" else "mg/dl", lgsThreshold = null,
        variable_sens = p.sens, autoISF_version = "3.2.1", enable_autoISF = true, autoISF_max = 2.0, autoISF_min = 0.5,
        bgAccel_ISF_weight = 0.0, bgBrake_ISF_weight = 0.0, pp_ISF_weight = 0.0, lower_ISFrange_weight = 0.0, higher_ISFrange_weight = 0.0,
        dura_ISF_weight = 0.0, smb_delivery_ratio = 0.5, smb_delivery_ratio_min = 0.5, smb_delivery_ratio_max = 0.5,
        smb_delivery_ratio_bg_range = 0.0, smb_max_range_extension = 1.0, enableSMB_EvenOn_OddOff_always = false,
        iob_threshold_percent = 100, profile_percentage = 100
    )

    private val mmol = ProfileIn(sens = 2.8 * Constants.MMOLL_TO_MGDL, target = 5.5 * Constants.MMOLL_TO_MGDL, mmol = true, halfBasalMgdl = 160)

    val all = listOf(
        Case("baseline: BG 160 +4, IOB 2.5", 160.0, 4.0, 2.5, expected = Out(0.2, 0.0, 30, 261.0, 0.48)),
        Case("short low temp: BG 120 +6, IOB 1.5", 120.0, 6.0, 1.5, expected = Out(0.15, 0.03, 30, 244.0, 0.32)),
        Case("short low temp: BG 110 +0, IOB 0.5", 110.0, 0.0, 0.5, expected = Out(0.05, 0.6, 30, 116.0, 0.12)),
        Case("short low temp, no SMB: BG 120 +0, IOB 1.0", 120.0, 0.0, 1.0, expected = Out(null, 0.2, 30, 133.0, -0.04)),
        Case("mmol profile: BG 160 +4, IOB 1.0", 160.0, 4.0, 1.0, profile = mmol, expected = Out(0.5, 3.0, 30, 243.0, 1.94)),
        Case("mmol profile, short low temp: BG 120 +6, IOB 1.5", 120.0, 6.0, 1.5, profile = mmol, expected = Out(0.15, 0.07, 30, 244.0, 0.34)),
        Case(
            "TT 100 mg/dL, SMB with high TT off: BG 160 +4, IOB 1.0", 160.0, 4.0, 1.0,
            profile = ProfileIn(target = 100.0, tempTarget = true, allowSmbHighTt = false), expected = Out(null, 3.0, 30, 243.0, 1.94)
        ),
        Case(
            "TT 101 mg/dL, SMB with high TT off: BG 160 +4, IOB 1.0", 160.0, 4.0, 1.0,
            profile = ProfileIn(target = 101.0, tempTarget = true, allowSmbHighTt = false), expected = Out(null, 3.0, 30, 243.0, 1.92)
        ),
        Case(
            "TT 5.5 mmol/L, SMB with high TT off: BG 160 +4, IOB 1.0", 160.0, 4.0, 1.0,
            profile = mmol.copy(tempTarget = true, allowSmbHighTt = false), expected = Out(0.5, 3.0, 30, 243.0, 1.94)
        ),
        Case("last bolus 2:54 ago: BG 160 +4, IOB 1.0", 160.0, 4.0, 1.0, lastBolusAgoMs = 174_000L, expected = Out(0.5, 3.0, 30, 243.0, 1.94)),
        Case(
            "inactivity 1.3, autosens 0.7: BG 140 +0, IOB 0.5", 140.0, 0.0, 0.5, autosens = 0.7,
            activity = ActivityState(ratio = 1.3, activityDetected = false, inactivityDetected = true), expected = Out(0.35, 2.14, 30, 146.0, 0.72)
        ),
    )

    /** Runs every case; returns the failures (empty = all pass). */
    fun check(): List<String> = all.mapNotNull { c ->
        val units = c.profile.mmol
        val db = DetermineBasalAutoISF(TextProfileUtil(units), strict<Preferences>())
        val out = c.run(db).out()
        if (out.sameAs(c.expected)) null else "${c.name}: expected ${c.expected}, got $out"
    }
}
