package app.aaps.plugins.aps.kusi

import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusSMB
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * KUSI, documentation only: the division-by-zero fallbacks of the kusi 3.4 `determine_basal` were not ported,
 * because their divisors cannot reach zero in the port (see DOSING_REVIEW.md, item (f)). These tests pin the two
 * cases that can be run directly in `determine_basal`:
 *
 * - `roundSMBTo = 1 / bolus_increment`: the kusi build used 10.0 (0.1 U steps) for a step of 0. Every pump of the
 *   port has a step of at least 0.01 U, so 0 cannot come in. If it did, the port gives no SMB at all (a NaN
 *   bolus fails `microBolus > 0`), and nothing non-finite reaches the result.
 * - `blendPct = (minZTGuardBG - threshold) / (target_bg - threshold)`: the branch needs
 *   `threshold <= minZTGuardBG < target_bg`, so `target_bg - threshold` is above 0 whenever it runs. A target at
 *   the lowest possible value (where target and threshold are equal) gives a finite result.
 */
class KusiDivisionGuardsTest : TestBaseWithProfile() {

    private lateinit var sut: DetermineBasalAutoISF
    private val currentTime = 1656358822000L

    @BeforeEach
    fun setup() {
        sut = DetermineBasalAutoISF(profileUtil, preferences)
    }

    private fun profile() = OapsProfileAutoIsf(
        dia = 0.0, min_5m_carbimpact = 0.0, max_iob = 7.0, max_daily_basal = 1.0, max_basal = 4.0,
        min_bg = 100.0, max_bg = 100.0, target_bg = 100.0, carb_ratio = 10.0, sens = 50.0,
        autosens_adjust_targets = false, max_daily_safety_multiplier = 3.0, current_basal_safety_multiplier = 4.0,
        high_temptarget_raises_sensitivity = false, low_temptarget_lowers_sensitivity = false,
        sensitivity_raises_target = false, resistance_lowers_target = false, adv_target_adjustments = false,
        exercise_mode = false, half_basal_exercise_target = 160, maxCOB = 120, skip_neutral_temps = false,
        remainingCarbsCap = 90, enableUAM = true, A52_risk_enable = false, SMBInterval = 3,
        enableSMB_with_COB = false, enableSMB_with_temptarget = false, allowSMB_with_high_temptarget = false,
        enableSMB_always = true, enableSMB_after_carbs = false, maxSMBBasalMinutes = 30, maxUAMSMBBasalMinutes = 30,
        bolus_increment = 0.1, carbsReqThreshold = 1, current_basal = 1.0, temptargetSet = false, autosens_max = 1.2,
        out_units = "mg/dl", lgsThreshold = null, variable_sens = 50.0, autoISF_version = "3.0", enable_autoISF = false,
        autoISF_max = 1.0, autoISF_min = 1.0, bgAccel_ISF_weight = 0.0, bgBrake_ISF_weight = 0.0, pp_ISF_weight = 0.0,
        lower_ISFrange_weight = 0.0, higher_ISFrange_weight = 0.0, dura_ISF_weight = 0.0,
        smb_delivery_ratio = 0.5, smb_delivery_ratio_min = 0.5, smb_delivery_ratio_max = 0.5,
        smb_delivery_ratio_bg_range = 0.0, smb_max_range_extension = 1.0, enableSMB_EvenOn_OddOff_always = false,
        iob_threshold_percent = 100, profile_percentage = 100
    )

    /** BG 200 mg/dL, rising 10 per 5 minutes, no insulin on board: an SMB is wanted. */
    private fun run(profile: OapsProfileAutoIsf, autoIsfMode: Boolean = false, glucose: Double = 200.0): RT {
        val iobs = Array(48) { i ->
            val time = currentTime + i * 5 * 60000L
            IobTotal(time = time, iob = 0.0, activity = 0.0, lastBolusTime = currentTime - 3600000L,
                     iobWithZeroTemp = IobTotal(time = time, iob = 0.0, activity = 0.0))
        }
        return sut.determine_basal(
            glucose_status = GlucoseStatusSMB(glucose = glucose, noise = 0.0, delta = 10.0, shortAvgDelta = 10.0, longAvgDelta = 10.0, date = currentTime),
            currenttemp = CurrentTemp(0, 0.0, null),
            iob_data_array = iobs,
            profile = profile,
            autosens_data = AutosensResult(ratio = 1.0),
            meal_data = MealData(carbs = 0.0, mealCOB = 0.0, slopeFromMaxDeviation = 0.0, slopeFromMinDeviation = 0.0,
                                 lastBolusTime = currentTime - 3600000L, lastCarbTime = currentTime - 4 * 3600000L),
            microBolusAllowed = true,
            currentTime = currentTime,
            flatBGsDetected = false,
            autoIsfMode = autoIsfMode,
            loop_wanted_smb = "AAPS",
            profile_percentage = 100,
            smb_ratio = 0.5,
            smb_max_range_extension = 1.0,
            iob_threshold_percent = 100,
            activity_consoleLog = "",
            auto_isf_consoleError = mutableListOf(),
            auto_isf_consoleLog = mutableListOf()
        )
    }

    private fun RT.assertFinite() {
        units?.let { assertThat(it.isFinite()).isTrue() }
        rate?.let { assertThat(it.isFinite()).isTrue() }
        insulinReq?.let { assertThat(it.isFinite()).isTrue() }
        eventualBG?.let { assertThat(it.isFinite()).isTrue() }
    }

    @Test
    fun `the scenario gives an SMB with a normal bolus step`() {
        val rT = run(profile())
        assertWithMessage(rT.reason.toString()).that(rT.units).isNotNull()
        assertThat(rT.units!!).isGreaterThan(0.0)
        rT.assertFinite()
    }

    @Test
    fun `a bolus step of 0 gives no SMB and nothing non-finite`() {
        for (autoIsfMode in listOf(false, true)) {
            val rT = run(profile().copy(bolus_increment = 0.0), autoIsfMode)
            assertWithMessage(rT.reason.toString()).that(rT.units).isNull()
            rT.assertFinite()
        }
    }

    @Test
    fun `a target where target and threshold are equal gives a finite result`() {
        // threshold = min_bg - 0.5 * (min_bg - 40) equals min_bg only at 40 mg/dL
        for (glucose in listOf(39.0, 40.0, 45.0, 150.0, 200.0)) {
            val rT = run(profile().copy(min_bg = 40.0, max_bg = 40.0, target_bg = 40.0), glucose = glucose)
            rT.assertFinite()
        }
    }
}
