package kusi.replay

import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusSMB
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.shared.tests.TestBaseWithProfile
import org.junit.jupiter.api.Test
import kotlin.math.exp
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Track every-reading (round 3), the temp basal side of the extra run.
 *
 * The run round 2 left out is a run in which `SmbIntervalGate` refuses the SMB. It still is a full determine_basal
 * run: it gives no bolus, but it can change the temp basal, one reading (about 60 s) before round 2's next run
 * would have. This test pins what such a run does with the real `DetermineBasalAutoISF` (untouched by this track),
 * so that DOSING_REVIEW_R3.md (1) "Effect on temp basal against round 2" rests on a run and not on reading the code:
 *
 * - no SMB in it, whatever insulin is required;
 * - the temp basal it asks for is the one the same run would ask for with the gate open (the gate decides the
 *   bolus only);
 * - a running temp more than 20 % below the required rate is raised, to at most max safe basal; a running temp at,
 *   above or within 20 % below it is left alone; with a zero or low temp required (durationReq > 0) that low temp
 *   is set.
 *
 * Inputs as in [DetermineBasalReplayTest]: basal 1 U/h, max basal 4, max IOB 7, ISF 50, target 100, SMB always on,
 * synthetic IOB decay; here SMB interval 1 and the last bolus 50 s ago (gate closed: 50 s < 60 s - 6 s) or 1 h ago
 * (gate open).
 */
class EveryReadingTempBasalTest : TestBaseWithProfile() {

    private val at = SeriesGenerator.END

    private fun profile() = OapsProfileAutoIsf(
        dia = 0.0, min_5m_carbimpact = 8.0, max_iob = 7.0, max_daily_basal = 1.0, max_basal = MAX_BASAL,
        min_bg = 100.0, max_bg = 100.0, target_bg = 100.0, carb_ratio = 10.0, sens = 50.0,
        autosens_adjust_targets = false, max_daily_safety_multiplier = 3.0, current_basal_safety_multiplier = 4.0,
        high_temptarget_raises_sensitivity = false, low_temptarget_lowers_sensitivity = false,
        sensitivity_raises_target = false, resistance_lowers_target = false, adv_target_adjustments = false, exercise_mode = false,
        half_basal_exercise_target = 160, maxCOB = 120, skip_neutral_temps = false, remainingCarbsCap = 90, enableUAM = true,
        A52_risk_enable = false, SMBInterval = 1, enableSMB_with_COB = false, enableSMB_with_temptarget = false,
        allowSMB_with_high_temptarget = true, enableSMB_always = true, enableSMB_after_carbs = false,
        maxSMBBasalMinutes = 30, maxUAMSMBBasalMinutes = 30, bolus_increment = 0.05, carbsReqThreshold = 1, current_basal = 1.0,
        temptargetSet = false, autosens_max = 1.2, out_units = "mg/dl", lgsThreshold = null,
        variable_sens = 50.0, autoISF_version = "3.2.1", enable_autoISF = true, autoISF_max = 2.0, autoISF_min = 0.5,
        bgAccel_ISF_weight = 0.0, bgBrake_ISF_weight = 0.0, pp_ISF_weight = 0.0, lower_ISFrange_weight = 0.0, higher_ISFrange_weight = 0.0,
        dura_ISF_weight = 0.0, smb_delivery_ratio = 0.5, smb_delivery_ratio_min = 0.5, smb_delivery_ratio_max = 0.5,
        smb_delivery_ratio_bg_range = 0.0, smb_max_range_extension = 1.0, enableSMB_EvenOn_OddOff_always = false,
        iob_threshold_percent = 100, profile_percentage = 100
    )

    private fun run(bg: Double, delta: Double, iob: Double, lastBolusAgoMs: Long, temp: CurrentTemp): RT {
        val lastBolus = at - lastBolusAgoMs
        val iobArray = Array(48) { i ->
            val time = at + i * 5 * 60_000L
            val v = iob * exp(-i * 5 / TAU)
            IobTotal(time = time, iob = v, activity = v / TAU, lastBolusTime = lastBolus, iobWithZeroTemp = IobTotal(time = time, iob = v, activity = v / TAU))
        }
        return DetermineBasalAutoISF(profileUtil, preferences).determine_basal(
            glucose_status = GlucoseStatusSMB(glucose = bg, delta = delta, shortAvgDelta = delta, longAvgDelta = delta, date = at),
            currenttemp = temp, iob_data_array = iobArray, profile = profile(),
            autosens_data = AutosensResult(ratio = 1.0),
            meal_data = MealData(lastBolusTime = lastBolus, lastCarbTime = at - 6 * 3600_000L, slopeFromMinDeviation = 0.0),
            microBolusAllowed = true, currentTime = at, flatBGsDetected = false, autoIsfMode = true, loop_wanted_smb = "AAPS",
            profile_percentage = 100, smb_ratio = 0.5, smb_max_range_extension = 1.0, iob_threshold_percent = 100,
            activity_consoleLog = "", auto_isf_consoleError = mutableListOf(), auto_isf_consoleLog = mutableListOf()
        )
    }

    private fun temp(rate: Double, minutesLeft: Int) = CurrentTemp(minutesLeft, rate, null)

    @Test
    fun `gate closed - no SMB, and a running temp below the required rate is raised, to max safe basal at most`() {
        val rows = ArrayList<List<String>>()
        for (running in listOf(0.0, 1.0, 1.5, 2.0)) {
            val closed = run(160.0, 4.0, 1.0, GATE_CLOSED, temp(running, 28))
            val open = run(160.0, 4.0, 1.0, GATE_OPEN, temp(running, 28))
            assertTrue(closed.reason.contains("to microbolus again"), "the gate refuses: ${closed.reason}")
            assertNull(closed.units, "no SMB with the gate closed")
            assertTrue((open.units ?: 0.0) > 0.0, "the same run with the gate open gives an SMB")
            // The gate decides the bolus only: the temp basal is the same with the gate open and closed
            assertEquals(open.rate, closed.rate, "running $running U/h")
            assertEquals(open.duration, closed.duration, "running $running U/h")
            assertEquals(30, closed.duration, "running $running U/h")
            val rate = closed.rate!!
            assertTrue(rate > running, "raised: $rate against $running")
            assertTrue(rate <= MAX_SAFE_BASAL, "never above max safe basal: $rate")
            // What the earlier run adds against round 2, where the running temp went on until the next reading
            val extra = (rate - running) / 60.0
            rows += listOf(num(running), num(rate), closed.duration.toString(), num(open.units ?: 0.0), ReplayReport.num(extra, 3))
        }
        // The largest step there can be on these settings: from a zero temp to max safe basal, for one minute
        assertEquals(0.05, MAX_SAFE_BASAL / 60.0, 1e-9)
        ReplayReport.write(
            "every-reading-temp-basal", "A run in which the gate refuses the SMB (last bolus 50 s ago, SMB interval 1): BG 160 +4, IOB 1.0, basal 1 U/h, max safe basal 3 U/h",
            listOf("running temp U/h (28 min left)", "temp the run sets U/h", "min", "SMB of the same run with the gate open U", "insulin of one minute at the new rate instead of the old U"),
            rows
        )
    }

    @Test
    fun `gate closed - a running temp at, above or within 20 percent below the required rate is left alone`() {
        // 2.5 U/h: required 3.0 is within 20 % of the running temp with more than 20 min left (setTempBasal)
        for (running in listOf(2.5, 3.0, 3.5)) {
            val closed = run(160.0, 4.0, 1.0, GATE_CLOSED, temp(running, 28))
            assertNull(closed.units)
            assertNull(closed.rate, "no temp basal asked for with $running U/h running: ${closed.reason}")
            assertNull(closed.duration)
        }
    }

    @Test
    fun `gate closed - with a zero temp required that zero temp is set, as in the run that gives the SMB`() {
        // DetermineBasalReplayTest "baseline": BG 160 +4, IOB 2.5 gives an SMB with a 30 min zero temp
        val closed = run(160.0, 4.0, 2.5, GATE_CLOSED, temp(1.5, 28))
        val open = run(160.0, 4.0, 2.5, GATE_OPEN, temp(1.5, 28))
        assertTrue(closed.reason.contains("to microbolus again"), closed.reason.toString())
        assertNull(closed.units)
        assertTrue((open.units ?: 0.0) > 0.0)
        assertEquals(0.0, closed.rate)
        assertEquals(30, closed.duration)
        assertEquals(open.rate, closed.rate)
        assertEquals(open.duration, closed.duration)
    }

    private fun num(v: Double) = ReplayReport.num(v, 2)

    private companion object {

        const val TAU = 70.0
        const val MAX_BASAL = 4.0

        /** min(max_basal 4, 3 x max daily basal 1, 4 x current basal 1) */
        const val MAX_SAFE_BASAL = 3.0
        const val GATE_CLOSED = 50_000L
        const val GATE_OPEN = 60 * 60_000L
    }
}
