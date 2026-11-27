package app.aaps.plugins.aps.kusi

import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusSMB
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import app.aaps.core.keys.IntKey
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.math.round

/**
 * KUSI: the cap of one SMB for the owner's numbers, basal 0.15 U/h and 240 minutes (DOSING_REVIEW_R3.md
 * section 1).
 *
 * `determine_basal` of AutoISF 3.2.1 computes, in the kusi 3.4 build and in the port alike,
 * `maxBolus = round(smb_max_range_extension x current_basal x minutes / 60, 1)`, with `maxUAMSMBBasalMinutes`
 * when IOB is above what the carbs on board need (and above 0), with `maxSMBBasalMinutes` otherwise:
 *
 * - 240 minutes: 0.15 x 240 / 60 = 0.6 U (3.4 build: `round(1.0 * 0.15 * 240 / 60, 1)` = 0.6 U, the same)
 * - 120 minutes: 0.15 x 120 / 60 = 0.3 U (what a save on the settings screen made of it with the stock limit)
 *
 * The run below wants far more insulin than that (BG 300 mg/dL and rising), so the SMB it gives is the cap.
 */
class KusiSmbMinutesMaxBolusTest : TestBaseWithProfile() {

    private lateinit var sut: DetermineBasalAutoISF
    private val currentTime = 1656358822000L

    @BeforeEach
    fun setup() {
        sut = DetermineBasalAutoISF(profileUtil, preferences)
    }

    /** The owner's basal 0.15 U/h, Dash bolus step 0.05 U, max IOB 7 U. */
    private fun profile(smbMinutes: Int, uamMinutes: Int) = OapsProfileAutoIsf(
        dia = 0.0, min_5m_carbimpact = 0.0, max_iob = 7.0, max_daily_basal = 0.15, max_basal = 4.0,
        min_bg = 100.0, max_bg = 100.0, target_bg = 100.0, carb_ratio = 10.0, sens = 50.0,
        autosens_adjust_targets = false, max_daily_safety_multiplier = 3.0, current_basal_safety_multiplier = 4.0,
        high_temptarget_raises_sensitivity = false, low_temptarget_lowers_sensitivity = false,
        sensitivity_raises_target = false, resistance_lowers_target = false, adv_target_adjustments = false,
        exercise_mode = false, half_basal_exercise_target = 160, maxCOB = 120, skip_neutral_temps = false,
        remainingCarbsCap = 90, enableUAM = true, A52_risk_enable = false, SMBInterval = 1,
        enableSMB_with_COB = false, enableSMB_with_temptarget = false, allowSMB_with_high_temptarget = false,
        enableSMB_always = true, enableSMB_after_carbs = false, maxSMBBasalMinutes = smbMinutes, maxUAMSMBBasalMinutes = uamMinutes,
        bolus_increment = 0.05, carbsReqThreshold = 1, current_basal = 0.15, temptargetSet = false, autosens_max = 1.2,
        out_units = "mg/dl", lgsThreshold = null, variable_sens = 50.0, autoISF_version = "3.0", enable_autoISF = false,
        autoISF_max = 1.0, autoISF_min = 1.0, bgAccel_ISF_weight = 0.0, bgBrake_ISF_weight = 0.0, pp_ISF_weight = 0.0,
        lower_ISFrange_weight = 0.0, higher_ISFrange_weight = 0.0, dura_ISF_weight = 0.0,
        smb_delivery_ratio = 0.2, smb_delivery_ratio_min = 0.5, smb_delivery_ratio_max = 0.5,
        smb_delivery_ratio_bg_range = 0.0, smb_max_range_extension = 1.0, enableSMB_EvenOn_OddOff_always = false,
        iob_threshold_percent = 100, profile_percentage = 100
    )

    /** BG 300 mg/dL, rising 10 per 5 minutes, SMB delivery ratio 0.2 (the owner's), AutoISF mode as the plugin runs it. */
    private fun run(profile: OapsProfileAutoIsf, iob: Double): RT {
        val iobs = Array(48) { i ->
            val time = currentTime + i * 5 * 60000L
            IobTotal(time = time, iob = iob, activity = 0.0, lastBolusTime = currentTime - 3600000L,
                     iobWithZeroTemp = IobTotal(time = time, iob = iob, activity = 0.0))
        }
        return sut.determine_basal(
            glucose_status = GlucoseStatusSMB(glucose = 300.0, noise = 0.0, delta = 10.0, shortAvgDelta = 10.0, longAvgDelta = 10.0, date = currentTime),
            currenttemp = CurrentTemp(0, 0.0, null),
            iob_data_array = iobs,
            profile = profile,
            autosens_data = AutosensResult(ratio = 1.0),
            meal_data = MealData(carbs = 0.0, mealCOB = 0.0, slopeFromMaxDeviation = 0.0, slopeFromMinDeviation = 0.0,
                                 lastBolusTime = currentTime - 3600000L, lastCarbTime = currentTime - 4 * 3600000L),
            microBolusAllowed = true,
            currentTime = currentTime,
            flatBGsDetected = false,
            autoIsfMode = true,
            loop_wanted_smb = "AAPS",
            profile_percentage = 100,
            smb_ratio = 0.2,
            smb_max_range_extension = 1.0,
            iob_threshold_percent = 100,
            activity_consoleLog = "",
            auto_isf_consoleError = mutableListOf(),
            auto_isf_consoleLog = mutableListOf()
        )
    }

    /** The formula of the kusi 3.4 build (DetermineBasalAutoISF.kt of feature/kusi/3.4.2.6, `maxBolus`), `round(x, 1)` written out. */
    private fun maxBolusOf34(basal: Double, minutes: Int, smbMaxRangeExtension: Double = 1.0): Double =
        round(smbMaxRangeExtension * basal * minutes / 60 * 10) / 10

    private fun RT.wantsMoreThan(cap: Double) =
        assertWithMessage("the run must want more than the cap, insulinReq x 0.2").that((insulinReq ?: 0.0) * 0.2).isGreaterThan(cap)

    @Test
    fun `the formula of the 3_4 build gives 0_6 U for basal 0_15 and 240 minutes, 0_3 U for 120`() {
        assertThat(maxBolusOf34(0.15, 240)).isEqualTo(0.6)
        assertThat(maxBolusOf34(0.15, 120)).isEqualTo(0.3)
        assertThat(maxBolusOf34(0.15, 600)).isEqualTo(1.5)
        assertThat(maxBolusOf34(0.15, 30)).isEqualTo(0.1)
    }

    @Test
    fun `240 minutes are a value the settings allow`() {
        assertThat(240).isAtMost(IntKey.ApsMaxMinutesOfBasalToLimitSmb.max)
        assertThat(240).isAtMost(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb.max)
    }

    @Test
    fun `without IOB the SMB is capped by the SMB minutes - 0_6 U at 240, the number of the 3_4 build`() {
        // the UAM minutes are set to another value to show which of the two is used
        val rT = run(profile(smbMinutes = 240, uamMinutes = 15), iob = 0.0)
        rT.wantsMoreThan(0.6)
        assertWithMessage(rT.reason.toString()).that(rT.units).isEqualTo(0.6)
        assertThat(rT.units).isEqualTo(maxBolusOf34(0.15, 240))
    }

    @Test
    fun `with IOB and no carbs the SMB is capped by the UAM minutes - 0_6 U at 240`() {
        val rT = run(profile(smbMinutes = 15, uamMinutes = 240), iob = 0.5)
        rT.wantsMoreThan(0.6)
        assertWithMessage(rT.reason.toString()).that(rT.units).isEqualTo(0.6)
        assertThat(rT.units).isEqualTo(maxBolusOf34(0.15, 240))
    }

    @Test
    fun `at the stock limit of 120 minutes the same run gives half - 0_3 U`() {
        val smb = run(profile(smbMinutes = 120, uamMinutes = 15), iob = 0.0)
        assertWithMessage(smb.reason.toString()).that(smb.units).isEqualTo(0.3)
        val uam = run(profile(smbMinutes = 15, uamMinutes = 120), iob = 0.5)
        assertWithMessage(uam.reason.toString()).that(uam.units).isEqualTo(0.3)
    }

    @Test
    fun `at the new upper limit of 600 minutes the cap is 1_5 U`() {
        val rT = run(profile(smbMinutes = 600, uamMinutes = 600), iob = 0.0)
        assertWithMessage(rT.reason.toString()).that(rT.insulinReq!! * 0.2).isGreaterThan(0.6)
        // insulinReq x 0.2 or the cap of 1.5 U, whichever is smaller; never above the cap
        assertThat(rT.units!!).isAtMost(maxBolusOf34(0.15, 600))
        assertThat(rT.units!!).isGreaterThan(0.6)
    }
}
