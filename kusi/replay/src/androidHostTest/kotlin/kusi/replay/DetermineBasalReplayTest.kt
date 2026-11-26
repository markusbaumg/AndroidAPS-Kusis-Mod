package kusi.replay

import app.aaps.core.data.configuration.Constants
import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusSMB
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.shared.tests.TestBaseWithProfile
import kusi.reference321.DetermineBasalAutoISF321
import kusi.reference321.GlucoseUnit as RefGlucoseUnit
import kusi.reference321.ProfileUtil321
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kusi.reference321.BooleanKey as RefBooleanKey
import kusi.reference321.DoubleKey as RefDoubleKey
import kusi.reference321.Preferences as RefPreferences

/**
 * End to end: one fixed input set through the port's `DetermineBasalAutoISF` and through the 3.2.1 copy
 * (`kusi.reference321.DetermineBasalAutoISF321`, upstream/3.4.2.6+aisf3.2.1), case by case, with the dose
 * each one decides.
 *
 * Inputs: glucose status, a 4 h IOB array, meal data, an OapsProfileAutoIsf, the autosens ratio and the
 * activity state. Both sides get identical inputs, except where a case says the two versions build them
 * differently (mmol conversion 18.01559 against 18.0). AutoISF factors are not part of this test: the profile's
 * variable_sens is the profile ISF, so every difference here comes from determine_basal itself
 * ([GlucoseStatusReplayTest] and [ActivityAndExerciseTest] compare the factors).
 *
 * The IOB array is synthetic (exponential decay, time constant [TAU] minutes, activity = iob / [TAU] per
 * minute), the same for both sides. Profile: basal 1 U/h, max basal 4, max IOB 7, SMB always on, UAM on, SMB
 * interval 3, maxSMB/UAM basal minutes 30, bolus increment 0.05, SMB delivery ratio 0.5, no temp running.
 *
 * "insulin next 30 min" = SMB + 30 minutes of the temp basal the run sets, or of the profile basal (1 U/h)
 * when it sets none.
 */
class DetermineBasalReplayTest : TestBaseWithProfile() {

    private val at = SeriesGenerator.END

    /** The profile values one version hands to determine_basal (mg/dL; [halfBasalUserUnits] in the profile's units). */
    data class ProfileIn(
        val sens: Double = 50.0,
        val target: Double = 100.0,
        val tempTarget: Boolean = false,
        val allowSmbHighTt: Boolean = true,
        val mmol: Boolean = false,
        val halfBasalMgdl: Int = 160,
        val halfBasalUserUnits: Double = 160.0
    )

    /** The dose a run decides. */
    data class Out(val units: Double?, val rate: Double?, val duration: Int?, val eventualBG: Double?, val insulinReq: Double?) {

        val insulin30: Double get() = (units ?: 0.0) + (if (rate != null && (duration ?: 0) > 0) rate * min(duration!!, 30) + PROFILE_BASAL * (30 - min(duration, 30)) else PROFILE_BASAL * 30) / 60.0

        fun sameAs(o: Out): Boolean = close(units, o.units) && close(rate, o.rate) && duration == o.duration && close(eventualBG, o.eventualBG) && close(insulinReq, o.insulinReq)
        override fun toString() = "Out(${units}, ${rate}, ${duration}, ${eventualBG}, ${insulinReq})"
    }

    class Case(
        val name: String,
        val bg: Double, val delta: Double, val iob: Double, val lastBolusAgoMs: Long = 60 * 60_000L,
        val port: ProfileIn = ProfileIn(), val ref: ProfileIn = port,
        val autosens: Double = 1.0, val activity: ActivityState = ActivityState(),
        val expectedPort: Out, val expectedRef: Out,
        val cause: String
    )

    private fun iobArray(c: Case) = Array(48) { i ->
        val time = at + i * 5 * 60_000L
        val iob = c.iob * exp(-i * 5 / TAU)
        IobTotal(time = time, iob = iob, activity = iob / TAU, lastBolusTime = at - c.lastBolusAgoMs, iobWithZeroTemp = IobTotal(time = time, iob = iob, activity = iob / TAU))
    }

    private fun profile(p: ProfileIn) = OapsProfileAutoIsf(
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

    private fun gs(c: Case) = GlucoseStatusSMB(glucose = c.bg, delta = c.delta, shortAvgDelta = c.delta, longAvgDelta = c.delta, date = at)
    private fun meal(c: Case) = MealData(lastBolusTime = at - c.lastBolusAgoMs, lastCarbTime = at - 6 * 3600_000L, slopeFromMinDeviation = 0.0)

    private fun port(c: Case): RT = DetermineBasalAutoISF(profileUtil, preferences).determine_basal(
        glucose_status = gs(c), currenttemp = CurrentTemp(0, 0.0, null), iob_data_array = iobArray(c), profile = profile(c.port),
        autosens_data = AutosensResult(ratio = c.autosens), meal_data = meal(c), microBolusAllowed = true, currentTime = at,
        flatBGsDetected = false, autoIsfMode = true, loop_wanted_smb = "AAPS", profile_percentage = 100, smb_ratio = 0.5,
        smb_max_range_extension = 1.0, iob_threshold_percent = 100, activity_consoleLog = "", auto_isf_consoleError = mutableListOf(),
        auto_isf_consoleLog = mutableListOf(), activity = c.activity
    )

    private fun reference(c: Case): RT {
        val sut = DetermineBasalAutoISF321(ProfileUtil321(c.ref.mmol))
        sut.preferences = RefPreferences().apply {
            put(RefDoubleKey.ActivityMonitorRatio, c.activity.ratio)
            put(RefBooleanKey.ActivityMonitorStepsActive, c.activity.activityDetected)
            put(RefBooleanKey.ActivityMonitorStepsInactive, c.activity.inactivityDetected)
        }
        sut.halfBasalExerciseTargetUserUnits = c.ref.halfBasalUserUnits
        return sut.determine_basal(
            glucose_status = gs(c), currenttemp = CurrentTemp(0, 0.0, null), iob_data_array = iobArray(c), profile = profile(c.ref),
            autosens_data = AutosensResult(ratio = c.autosens), meal_data = meal(c), microBolusAllowed = true, currentTime = at,
            flatBGsDetected = false, autoIsfMode = true, loop_wanted_smb = "AAPS", profile_percentage = 100, smb_ratio = 0.5,
            smb_max_range_extension = 1.0, iob_threshold_percent = 100, activity_consoleLog = "", auto_isf_consoleError = mutableListOf(),
            auto_isf_consoleLog = mutableListOf()
        )
    }

    private fun RT.out() = Out(units, rate, duration, eventualBG, insulinReq)

    // mmol profile: ISF 2.8 mmol/L/U, target 5.5 mmol/L, half basal exercise target 8.9 mmol/L, converted as each version does
    private val mmolPort = ProfileIn(sens = 2.8 * Constants.MMOLL_TO_MGDL, target = 5.5 * Constants.MMOLL_TO_MGDL, mmol = true, halfBasalMgdl = 160)
    private val mmolRef = ProfileIn(sens = 2.8 * RefGlucoseUnit.MMOLL_TO_MGDL, target = 5.5 * RefGlucoseUnit.MMOLL_TO_MGDL, mmol = true, halfBasalUserUnits = 8.9)

    private val cases = listOf(
        Case(
            "baseline: BG 160 +4, IOB 2.5", 160.0, 4.0, 2.5,
            expectedPort = Out(0.2, 0.0, 30, 261.0, 0.48), expectedRef = Out(0.2, 0.0, 30, 261.0, 0.48),
            cause = "equal: SMB with a 30 min zero temp"
        ),
        Case(
            "short low temp: BG 120 +6, IOB 1.5", 120.0, 6.0, 1.5,
            expectedPort = Out(0.15, 0.03, 30, 244.0, 0.32), expectedRef = Out(0.15, 0.97, 30, 244.0, 0.32),
            cause = SMB_LOW_TEMP
        ),
        Case(
            "short low temp: BG 110 +0, IOB 0.5", 110.0, 0.0, 0.5,
            expectedPort = Out(0.05, 0.6, 30, 116.0, 0.12), expectedRef = Out(0.05, 0.4, 30, 116.0, 0.12),
            cause = SMB_LOW_TEMP
        ),
        Case(
            "short low temp, no SMB (insulinReq < 0): BG 120 +0, IOB 1.0", 120.0, 0.0, 1.0,
            expectedPort = Out(null, 0.2, 30, 133.0, -0.04), expectedRef = Out(null, 0.8, 30, 133.0, -0.04),
            cause = SMB_LOW_TEMP
        ),
        Case(
            "mmol profile: BG 160 +4, IOB 1.0", 160.0, 4.0, 1.0, port = mmolPort, ref = mmolRef,
            expectedPort = Out(0.5, 3.0, 30, 243.0, 1.94), expectedRef = Out(0.5, 3.0, 30, 243.0, 1.94),
            cause = MMOL
        ),
        // The mmol factor moves nothing here: both sides take durationReq 28 (29 with the mg/dL target 100), so
        // the difference is the smbLowTempReq formula alone.
        Case(
            "mmol profile, short low temp: BG 120 +6, IOB 1.5", 120.0, 6.0, 1.5, port = mmolPort, ref = mmolRef,
            expectedPort = Out(0.15, 0.07, 30, 244.0, 0.34), expectedRef = Out(0.15, 0.93, 30, 244.0, 0.34),
            cause = SMB_LOW_TEMP
        ),
        Case(
            "TT 100 mg/dL, SMB with high TT off: BG 160 +4, IOB 1.0", 160.0, 4.0, 1.0,
            port = ProfileIn(target = 100.0, tempTarget = true, allowSmbHighTt = false),
            expectedPort = Out(null, 3.0, 30, 243.0, 1.94), expectedRef = Out(0.5, 3.0, 30, 243.0, 1.94),
            cause = TT_100
        ),
        Case(
            "TT 101 mg/dL, SMB with high TT off: BG 160 +4, IOB 1.0", 160.0, 4.0, 1.0,
            port = ProfileIn(target = 101.0, tempTarget = true, allowSmbHighTt = false),
            expectedPort = Out(null, 3.0, 30, 243.0, 1.92), expectedRef = Out(null, 3.0, 30, 243.0, 1.92),
            cause = "equal: both disable SMB above 100"
        ),
        Case(
            "TT 5.5 mmol/L, SMB with high TT off: BG 160 +4, IOB 1.0", 160.0, 4.0, 1.0,
            port = mmolPort.copy(tempTarget = true, allowSmbHighTt = false), ref = mmolRef.copy(tempTarget = true, allowSmbHighTt = false),
            expectedPort = Out(0.5, 3.0, 30, 243.0, 1.94), expectedRef = Out(0.5, 3.0, 30, 243.0, 1.94),
            cause = "both keep SMB on (99.0857 rounds to 99, 99.0 is not above 100); the rest as in the mmol case"
        ),
        Case(
            "last bolus SMB interval - 6 s ago (2:54): BG 160 +4, IOB 1.0", 160.0, 4.0, 1.0, lastBolusAgoMs = 174_000L,
            expectedPort = Out(0.5, 3.0, 30, 243.0, 1.94), expectedRef = Out(null, 3.0, 30, 243.0, 1.94),
            cause = SMB_GATE
        ),
        Case(
            "inactivity 1.3, autosens 0.7: BG 140 +0, IOB 0.5", 140.0, 0.0, 0.5, autosens = 0.7,
            activity = ActivityState(ratio = 1.3, activityDetected = false, inactivityDetected = true),
            expectedPort = Out(0.35, 2.14, 30, 146.0, 0.72), expectedRef = Out(0.35, 2.74, 30, 146.0, 0.72),
            cause = INACTIVITY
        ),
    )

    @Test
    fun `port and 3_2_1 determine_basal on the same inputs`() {
        val rows = ArrayList<List<String>>()
        val problems = ArrayList<String>()
        for (c in cases) {
            val p = port(c)
            val r = reference(c)
            val po = p.out()
            val ro = r.out()
            rows += listOf(
                c.name, fmt(po.units), fmt(ro.units), temp(po), temp(ro), fmt(po.eventualBG), fmt(ro.eventualBG), fmt(po.insulinReq), fmt(ro.insulinReq),
                ReplayReport.num(po.insulin30, 3), ReplayReport.num(ro.insulin30, 3), ReplayReport.num(po.insulin30 - ro.insulin30, 3), c.cause
            )
            if (!po.sameAs(c.expectedPort) || !ro.sameAs(c.expectedRef)) problems += "${c.name}: expected ${c.expectedPort} / ${c.expectedRef}, measured $po / $ro"
            try {
                checkCause(c, p, r)
            } catch (e: AssertionError) {
                problems += "${c.name}: cause check: ${e.message}"
            }
        }
        ReplayReport.write(
            "determine-basal", "determine_basal on the same inputs: port against 3.2.1",
            listOf(
                "case", "SMB port", "SMB 3.2.1", "temp port", "temp 3.2.1", "eventualBG port", "eventualBG 3.2.1", "insulinReq port", "insulinReq 3.2.1",
                "insulin next 30 min port", "3.2.1", "port - 3.2.1", "cause"
            ),
            rows,
            "Profile basal 1 U/h, ISF 50 mg/dL/U, target 100 mg/dL unless the case says otherwise; temp = rate U/h for minutes. Synthetic IOB array."
        )
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    /**
     * The mmol factor alone: the port's determine_basal on a grid of inputs, once with the mmol profile
     * (ISF 2.8 mmol/L/U, target 5.5 mmol/L) converted with 18.01559 as the port does, once with 18.0 as 3.4 did.
     * Same algorithm on both runs, so only the conversion differs. Grid: BG 80..260 step 4, delta -6..10
     * step 2, IOB 0..3 step 0.5 (2898 inputs).
     *
     * Measured: most differences are rounding (0.05 U SMB steps, 0.02 U/h rate steps). The six above 0.2 U are
     * threshold flips, written with their reasons to `mmol-factor-sweep-reasons.txt`:
     * - eventualBG 99 against target 99.0857 (port) or 99.0 (18.0): "99 < 99.0857" takes the low branch with a
     *   neutral temp of 1 U/h, "99 >= 99" a 60 min zero temp. The port gives 0.5 U more over 30 min.
     * - durationReq 1 against 0: the slightly higher target makes worstCaseInsulinReq just positive, the SMB
     *   branch sets the 30 min low temp (0.97 U/h) and returns before the high temp of 2.86..3 U/h. The port
     *   gives up to 1.015 U less over 30 min. (With the 3.2.1 formula that low temp would be 0.03 U/h.)
     */
    @Test
    fun `the mmol factor alone, swept over a grid of inputs`() {
        var total = 0
        var differing = 0
        var maxDiff = 0.0
        var maxCase = ""
        var maxRow = listOf<String>()
        val buckets = IntArray(3) // |difference| <= 0.05 U, <= 0.2 U, > 0.2 U
        val examples = ArrayList<List<String>>()
        val reasons = StringBuilder()
        for (bgStep in 0..45) for (deltaStep in 0..8) for (iobStep in 0..6) {
            val bg = 80.0 + 4 * bgStep
            val delta = -6.0 + 2 * deltaStep
            val iob = 0.5 * iobStep
            val c18 = Case("", bg, delta, iob, port = mmolRef, expectedPort = NONE, expectedRef = NONE, cause = "")
            val cPort = Case("", bg, delta, iob, port = mmolPort, expectedPort = NONE, expectedRef = NONE, cause = "")
            val aRt = port(cPort)
            val bRt = port(c18)
            val a = aRt.out()
            val b = bRt.out()
            total++
            if (!close(a.units, b.units) || !close(a.rate, b.rate) || a.duration != b.duration) {
                differing++
                val d = a.insulin30 - b.insulin30
                buckets[if (abs(d) <= 0.05 + 1e-9) 0 else if (abs(d) <= 0.2 + 1e-9) 1 else 2]++
                val row = listOf("BG ${bg.toInt()}, delta ${delta.toInt()}, IOB $iob", fmt(a.units), fmt(b.units), temp(a), temp(b), ReplayReport.num(d, 3))
                if (abs(d) > abs(maxDiff)) {
                    maxDiff = d
                    maxCase = "BG ${bg.toInt()}, delta ${delta.toInt()}, IOB $iob"
                    maxRow = row
                }
                if (abs(d) > 0.2 + 1e-9 && examples.size < 8) {
                    examples += row
                    reasons.append("${row[0]}\n  18.01559: ${aRt.reason}\n  18.0:     ${bRt.reason}\n")
                }
            }
        }
        if (maxRow !in examples) examples += maxRow
        ReplayReport.dir.mkdirs()
        java.io.File(ReplayReport.dir, "mmol-factor-sweep-reasons.txt").writeText(reasons.toString())
        ReplayReport.write(
            "mmol-factor-sweep",
            "mmol factor alone (port algorithm, 18.01559 against 18.0): $differing of $total decisions differ " +
                "(${buckets[0]} by at most 0.05 U, ${buckets[1]} by 0.05 to 0.2 U, ${buckets[2]} by more than 0.2 U over 30 min); largest ${ReplayReport.num(maxDiff, 3)} U at $maxCase",
            listOf("inputs", "SMB 18.01559", "SMB 18.0", "temp 18.01559", "temp 18.0", "insulin next 30 min, difference"), examples,
            "Differing inputs of the grid with more than 0.2 U, and the largest. ISF 2.8 mmol/L/U = 50.4437 / 50.4 mg/dL/U, target 5.5 mmol/L = 99.0857 / 99.0 mg/dL."
        )
        assertEquals(EXPECTED_MMOL_SWEEP, listOf(total, differing, buckets[0], buckets[1], buckets[2]) to round3(maxDiff), "total, differing, buckets, largest difference of insulin next 30 min")
    }

    /**
     * Port against 3.2.1 on the same grid with the mg/dL profile (no temp target, no activity, last bolus 1 h
     * ago): every decision that differs is explained by the smbLowTempReq formula, nothing else differs.
     */
    @Test
    fun `port against 3_2_1 swept over a grid of inputs, mg per dL profile`() {
        var total = 0
        var lowTemp = 0
        var lowTempSum = 0.0
        var lowTempMax = 0.0
        val other = ArrayList<String>()
        for (bgStep in 0..45) for (deltaStep in 0..8) for (iobStep in 0..6) {
            val c = Case("", 80.0 + 4 * bgStep, -6.0 + 2 * deltaStep, 0.5 * iobStep, expectedPort = NONE, expectedRef = NONE, cause = "")
            val p = port(c)
            val r = reference(c)
            total++
            if (p.out().sameAs(r.out())) continue
            val d = r.rate?.let { (it * 30 / PROFILE_BASAL).roundToInt() }
            val explained = d != null && d in 1..29 && r.duration == 30 && p.duration == 30 && close(p.units, r.units) &&
                close(r.rate, round2(PROFILE_BASAL * d / 30.0)) && close(p.rate, round2(PROFILE_BASAL * (30 - d) / 30.0)) &&
                r.reason.contains("setting 30m low temp of") && close(p.eventualBG, r.eventualBG) && close(p.insulinReq, r.insulinReq)
            if (explained) {
                lowTemp++
                val diff = p.out().insulin30 - r.out().insulin30
                lowTempSum += diff
                if (abs(diff) > abs(lowTempMax)) lowTempMax = diff
            } else other += "BG ${c.bg} delta ${c.delta} IOB ${c.iob}: port ${p.out()} 3.2.1 ${r.out()}"
        }
        ReplayReport.write(
            "determine-basal-sweep", "Port against 3.2.1 over $total inputs (mg/dL profile, no TT, no activity)",
            listOf("decisions", "count", "insulin next 30 min, mean difference port - 3.2.1", "largest difference"),
            listOf(
                listOf("equal", (total - lowTemp - other.size).toString(), "0", "0"),
                listOf("differ by the smbLowTempReq formula only", lowTemp.toString(), ReplayReport.num(if (lowTemp == 0) 0.0 else lowTempSum / lowTemp, 3), ReplayReport.num(lowTempMax, 3)),
                listOf("differ for another reason", other.size.toString(), "", "")
            ),
            "Grid: BG 80..260 step 4, delta -6..10 step 2, IOB 0..3 step 0.5. Synthetic IOB array."
        )
        assertTrue(other.isEmpty(), other.take(5).joinToString("\n"))
        assertEquals(EXPECTED_LOW_TEMP_SWEEP, Triple(total, lowTemp, round3(lowTempMax)), "total, smbLowTempReq differences, largest difference")
    }

    /** The difference of a case comes from the cause it names, and from nothing else. */
    private fun checkCause(c: Case, p: RT, r: RT) {
        val pr = p.reason.toString()
        val rr = r.reason.toString()
        when (c.cause) {
            SMB_LOW_TEMP -> {
                // Both took the "durationReq < 30" branch with the same durationReq; only the rate formula differs.
                val d = (r.rate!! * 30 / PROFILE_BASAL).roundToInt()
                assertTrue(d in 1..29, "durationReq $d")
                assertEquals(round2(PROFILE_BASAL * d / 30.0), r.rate!!, 1e-9, "3.2.1 basal * durationReq / 30")
                assertEquals(round2(PROFILE_BASAL * (30 - d) / 30.0), p.rate!!, 1e-9, "port basal * (30 - durationReq) / 30")
                assertTrue(pr.contains("setting 30m low temp of") && rr.contains("setting 30m low temp of"), "both set the SMB low temp")
                assertEquals(p.units, r.units, "same SMB")
            }

            TT_100 -> {
                assertTrue(p.consoleError!!.any { it.startsWith("SMB disabled due to high temptarget") }, "port disables SMB")
                assertTrue(r.consoleError!!.none { it.startsWith("SMB disabled") }, "3.2.1 keeps SMB")
            }

            SMB_GATE -> {
                assertTrue(pr.contains("Microbolusing"), "port delivers")
                assertTrue(rr.contains("Waiting 0m 6s to microbolus again"), "3.2.1 waits: $rr")
            }

            else -> Unit
        }
    }

    private fun temp(o: Out) = if (o.rate == null) "none" else "${fmt(o.rate)} for ${o.duration} min"
    private fun fmt(v: Double?) = if (v == null) "none" else ReplayReport.num(v, 2)

    companion object {

        const val TAU = 70.0
        const val PROFILE_BASAL = 1.0

        const val SMB_LOW_TEMP = "smbLowTempReq inverted (upstream AAPS #5082): port basal * (30 - durationReq) / 30, 3.2.1 basal * durationReq / 30"
        const val MMOL = "mmol factor: port 18.01559 (ISF 50.4437, target 99.0857), 3.2.1 18.0 (ISF 50.4, target 99.0); equal after rounding here, see the sweep"
        const val TT_100 = "SMB with high TT: port off when round(target) > 99 (Constants.isAboveNormalTarget), 3.2.1 off when target > 100"
        const val SMB_GATE = "SMB interval: port SmbIntervalGate allows at interval - 6 s exactly, 3.2.1 needs more than interval - 6 s"
        const val INACTIVITY = "inactivity: port sensitivity ratio = autosens 0.7 when autosens < 1 (activitySensitivityRatio), 3.2.1 = activity ratio 1.3"

        /** Measured: inputs of the grid, decisions that differ, largest difference of "insulin next 30 min". */
        val EXPECTED_MMOL_SWEEP = listOf(2898, 132, 108, 18, 6) to -1.015
        val EXPECTED_LOW_TEMP_SWEEP = Triple(2898, 277, -0.47)
        private val NONE = Out(null, null, null, null, null)

        private fun round2(v: Double) = Math.round(v * 100) / 100.0
        private fun round3(v: Double) = Math.round(v * 1000) / 1000.0
        private fun close(a: Double?, b: Double?) = if (a == null || b == null) a == b else abs(a - b) <= 1e-9
    }
}
