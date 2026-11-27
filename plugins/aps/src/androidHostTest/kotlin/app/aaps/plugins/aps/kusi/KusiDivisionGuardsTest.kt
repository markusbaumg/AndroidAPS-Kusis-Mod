package app.aaps.plugins.aps.kusi

import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusAutoIsf
import app.aaps.core.interfaces.aps.GlucoseStatusSMB
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import app.aaps.core.interfaces.bgQualityCheck.BgQualityCheck
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.DoubleKey
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.plugins.aps.openAPSAutoISF.GlucoseStatusCalculatorAutoIsf
import app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * KUSI, documentation only: the division-by-zero fallbacks of the kusi 3.4 `determine_basal` were not ported,
 * because their divisors cannot reach zero in a run of the port (see DOSING_REVIEW.md, item (f)). These tests pin
 * what can be run directly:
 *
 * - `roundSMBTo = 1 / bolus_increment`: the kusi build used 10.0 (0.1 U steps) for a step of 0. Every pump of the
 *   port has a step of at least 0.01 U, so 0 cannot come in. If it did, the port gives no SMB at all (a NaN
 *   bolus fails `microBolus > 0`), and nothing non-finite reaches the result.
 * - `blendPct = (minZTGuardBG - threshold) / (target_bg - threshold)`: the branch needs
 *   `threshold <= minZTGuardBG < target_bg`, so `target_bg - threshold` is above 0 whenever it runs; that follows
 *   from the condition, no test is needed for it. The one test here only shows that the lowest target, where
 *   target and threshold are equal and that branch cannot run at all, gives a finite result.
 * - `csf` and `remainingCATime` could go to 0 or below only with a sensitivity ratio of 0 or below, which only a
 *   stored activity scale factor outside its limits (0 to 1.5) can give. The AutoISF plugin always runs in AutoISF
 *   mode, and then such a ratio makes the variable ISF 0, negative or infinite, which the plugin's input check
 *   rejects before `determine_basal` is called.
 */
class KusiDivisionGuardsTest : TestBaseWithProfile() {

    @Mock lateinit var constraintChecker: ConstraintsChecker
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var glucoseStatusProvider: GlucoseStatusProvider
    @Mock lateinit var bgQualityCheck: BgQualityCheck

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
    fun `a target of 40 mg per dL, where target and threshold are equal, gives a finite result`() {
        // threshold = min_bg - 0.5 * (min_bg - 40) equals min_bg only at 40 mg/dL. The blend branch needs
        // threshold <= minZTGuardBG < target_bg, which is empty then: it does not run, nor its division.
        for (glucose in listOf(39.0, 40.0, 45.0, 150.0, 200.0)) {
            val rT = run(profile().copy(min_bg = 40.0, max_bg = 40.0, target_bg = 40.0), glucose = glucose)
            rT.assertFinite()
        }
    }

    // ----- why csf and remainingCATime cannot reach 0 in a run: the plugin never calls determine_basal then -----

    private fun plugin(calculator: GlucoseStatusCalculatorAutoIsf) = OpenAPSAutoISFPlugin(
        aapsLogger, rxBus, constraintChecker, rh, profileFunction, profileUtil, config, activePlugin,
        iobCobCalculator, hardLimits, preferences, dateUtil, processedTbrEbData, persistenceLayer, glucoseStatusProvider,
        bgQualityCheck, notificationManager, sut, calculator, { apsResultProvider() }, ch
    )

    /** What `invalidInputs` of `OpenAPSAutoISFPlugin.invoke` checks for the variable ISF in AutoISF mode. */
    private fun rejectedByTheInputCheck(variableSens: Double) = !variableSens.isFinite() || variableSens <= 0.0

    @Test
    fun `the AutoISF plugin always runs in AutoISF mode, so its input check covers the variable ISF`() {
        // invoke() passes autoIsfMode = usingDynamicIsf() to determine_basal and to the input check
        assertThat(plugin(mock()).usingDynamicIsf()).isTrue()
    }

    @Test
    fun `an activity ratio of 0 or below gives a variable ISF the input check rejects`() = runTest {
        // A stored activity_scale_factor of 4.0 (only by editing an export) gives 1 - 0.3 * 4.0 = -0.2.
        val negative = ActivityState(ratio = 1 - 0.3 * 4.0, activityDetected = true)
        val zero = ActivityState(ratio = 1 - 0.3 * (1 / 0.3), activityDetected = true)
        assertThat(zero.ratio).isEqualTo(0.0)

        // AutoISF weights off: sens / ratio
        whenever(preferences.get(BooleanKey.ApsUseAutoIsfWeights)).thenReturn(false)
        val weightsOff = mock<GlucoseStatusCalculatorAutoIsf>()
        whenever(weightsOff.getGlucoseStatusData(false)).thenReturn(GlucoseStatusAutoIsf(glucose = 90.0))
        assertThat(rejectedByTheInputCheck(plugin(weightsOff).autoISF(effectiveProfile, 1.0, negative))).isTrue()
        assertThat(rejectedByTheInputCheck(plugin(weightsOff).autoISF(effectiveProfile, 1.0, zero))).isTrue()

        // AutoISF weights on: sens / (autoISF factor * ratio)
        whenever(preferences.get(BooleanKey.ApsUseAutoIsfWeights)).thenReturn(true)
        whenever(preferences.get(DoubleKey.ApsAutoIsfMin)).thenReturn(0.7)
        whenever(preferences.get(DoubleKey.ApsAutoIsfMax)).thenReturn(1.5)
        whenever(preferences.get(DoubleKey.ApsAutoIsfBgAccelWeight)).thenReturn(2.0)
        whenever(preferences.get(DoubleKey.ApsAutoIsfBgBrakeWeight)).thenReturn(4.0)
        whenever(iobCobCalculator.ads).thenReturn(mock())
        val weightsOn = mock<GlucoseStatusCalculatorAutoIsf>()
        whenever(weightsOn.getGlucoseStatusData(false)).thenReturn(
            GlucoseStatusAutoIsf(glucose = 90.0, bgAcceleration = 6.0, a0 = 90.3, a1 = 2.0, a2 = 3.0, corrSqu = 0.95)
        )
        assertThat(rejectedByTheInputCheck(plugin(weightsOn).autoISF(effectiveProfile, 1.0, negative))).isTrue()

        // control: the same with an activity ratio in range is accepted
        assertThat(rejectedByTheInputCheck(plugin(weightsOn).autoISF(effectiveProfile, 1.0, ActivityState(ratio = 0.7, activityDetected = true)))).isFalse()
    }
}
