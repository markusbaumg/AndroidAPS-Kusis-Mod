package app.aaps.kusi.whatif.golden

import app.aaps.core.data.configuration.Constants
import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusAutoIsf
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.kusi.whatif.input.ActivityInput
import app.aaps.kusi.whatif.input.BuildEra
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.kusi.whatif.input.LoopKey
import app.aaps.kusi.whatif.input.TempTargetAtRun
import java.util.TimeZone
import kotlin.math.exp
import kotlin.random.Random

/**
 * Fabricated loops (no personal data) for the oracle: GlueParityTest, `whatif selftest` and the synthetic
 * exports. Every glue branch of invoke() is reached: no TT, exercise TT, resistance TT (the ratio formula, the
 * `c * (c + target - 100) <= 0` floor and the 1.5 cap), autosens above and below 1, activity, partial activity,
 * inactivity, partial inactivity (also with autosens 0.85 and 1.15), iob_threshold_percent 100 and 70,
 * profile_percentage 80, microBolusAllowed false, flat BGs, mmol/L, even/odd target SMB switch. Steps reach the
 * real activity monitor through the oracle's watch records (profile recent_steps fields).
 *
 * The glue's sensitivityRatio reaches the result only through iobTHvirtual, and only when iob_threshold_percent is
 * not 100, so every scenario that sets that ratio runs at 70 (GlueParityTest checks that it shows in iobThEffective).
 */
object SyntheticLoops {

    /** 2026-01-01 13:00 Europe/Zurich: daytime, outside the default sleeping hours. */
    const val START = 1_767_268_800_000L
    const val STEP_MS = 5 * 60_000L
    private const val TAU = 70.0

    enum class Scenario {
        PLAIN, EXERCISE_TT, RESISTANCE_TT, AUTOSENS_HIGH, AUTOSENS_LOW, ACTIVITY, PARTIAL_ACTIVITY, INACTIVITY, PARTIAL_INACTIVITY,
        IOB_TH_70, NO_MICRO_BOLUS, FLAT, MMOL, EVEN_TARGET, IOB_TH_ACTIVITY_AUTOSENS, LOW_TT_SMB,
        RESISTANCE_TT_FLOOR, RESISTANCE_TT_CAP, INACTIVITY_AUTOSENS_LOW, INACTIVITY_AUTOSENS_HIGH
    }

    /** The scenarios in which the glue sets a sensitivityRatio other than 1 (GlueParityTest). */
    val GLUE_BRANCHES = listOf(
        Scenario.EXERCISE_TT, Scenario.RESISTANCE_TT, Scenario.RESISTANCE_TT_FLOOR, Scenario.RESISTANCE_TT_CAP, Scenario.ACTIVITY,
        Scenario.PARTIAL_ACTIVITY, Scenario.INACTIVITY, Scenario.PARTIAL_INACTIVITY, Scenario.INACTIVITY_AUTOSENS_LOW,
        Scenario.INACTIVITY_AUTOSENS_HIGH, Scenario.IOB_TH_ACTIVITY_AUTOSENS
    )

    val SYNTHETIC_ERA = BuildEra(EraKind.SAME_CODE, "synthetic", 0, null)

    fun generate(n: Int, seed: Long = 42L, start: Long = START, sourceId: String = "synthetic"): List<LoopInput> {
        val rnd = Random(seed)
        val scenarios = Scenario.entries
        return (0 until n).map { i -> loop(scenarios[i % scenarios.size], start + i * STEP_MS, rnd, sourceId) }
    }

    fun loop(s: Scenario, at: Long, rnd: Random, sourceId: String = "synthetic"): LoopInput {
        val bg = when (s) {
            Scenario.INACTIVITY, Scenario.PARTIAL_INACTIVITY, Scenario.INACTIVITY_AUTOSENS_LOW, Scenario.INACTIVITY_AUTOSENS_HIGH -> 130.0 + rnd.nextInt(0, 90)
            else                                             -> 75.0 + rnd.nextInt(0, 180)
        }
        val delta = rnd.nextInt(-8, 11).toDouble()
        val iobNow = rnd.nextDouble(-0.3, 5.0)
        val gs = GlucoseStatusAutoIsf(
            glucose = bg, noise = 0.0, delta = if (s == Scenario.FLAT) 0.0 else delta,
            shortAvgDelta = if (s == Scenario.FLAT) 0.0 else delta * 0.9, longAvgDelta = if (s == Scenario.FLAT) 0.0 else delta * 0.7, date = at - 30_000L,
            duraISFminutes = rnd.nextInt(0, 60).toDouble(), duraISFaverage = bg - rnd.nextInt(0, 10), parabolaMinutes = 15.0 + rnd.nextInt(0, 30),
            deltaPl = delta * 0.95, deltaPn = delta * 1.05, bgAcceleration = rnd.nextDouble(-1.5, 1.5),
            a0 = bg, a1 = delta, a2 = rnd.nextDouble(-0.6, 0.6), corrSqu = if (rnd.nextBoolean()) 0.95 + rnd.nextDouble(0.0, 0.05) else 0.8
        )
        var p = baseProfile()
        var autosens = AutosensResult(ratio = 1.0, sensResult = "autosens disabled")
        var mba = true
        var flat = false
        when (s) {
            Scenario.PLAIN                    -> {}
            Scenario.EXERCISE_TT              -> p = p.copy(temptargetSet = true, min_bg = 140.0, max_bg = 140.0, target_bg = 140.0, high_temptarget_raises_sensitivity = true, iob_threshold_percent = 70)
            Scenario.RESISTANCE_TT            -> p = p.copy(temptargetSet = true, min_bg = 80.0, max_bg = 80.0, target_bg = 80.0, low_temptarget_lowers_sensitivity = true, iob_threshold_percent = 70)
            // c = 120 - 100 = 20, c + 75 - 100 = -5: c * (c + target - 100) <= 0, so the ratio is resistanceMax
            Scenario.RESISTANCE_TT_FLOOR      -> p = p.copy(
                temptargetSet = true, min_bg = 75.0, max_bg = 75.0, target_bg = 75.0, low_temptarget_lowers_sensitivity = true, half_basal_exercise_target = 120,
                iob_threshold_percent = 70
            )
            // 60 / (60 - 25) = 1.71, above min(1.5, autosens_max 2.0): the 1.5 cap
            Scenario.RESISTANCE_TT_CAP        -> p = p.copy(
                temptargetSet = true, min_bg = 75.0, max_bg = 75.0, target_bg = 75.0, low_temptarget_lowers_sensitivity = true, autosens_max = 2.0,
                iob_threshold_percent = 70
            )
            Scenario.AUTOSENS_HIGH            -> autosens = AutosensResult(ratio = 1.15, sensResult = "synthetic")
            Scenario.AUTOSENS_LOW             -> autosens = AutosensResult(ratio = 0.85, sensResult = "synthetic")
            Scenario.ACTIVITY                 -> p = p.copy(activity_detection = true, recent_steps_5_minutes = 420, recent_steps_10_minutes = 380, recent_steps_15_minutes = 350, iob_threshold_percent = 70)
            Scenario.PARTIAL_ACTIVITY         -> p = p.copy(activity_detection = true, recent_steps_5_minutes = 250, recent_steps_10_minutes = 0, recent_steps_15_minutes = 0, iob_threshold_percent = 70)
            Scenario.INACTIVITY               -> p = p.copy(activity_detection = true, recent_steps_5_minutes = 10, iob_threshold_percent = 70)
            Scenario.PARTIAL_INACTIVITY       -> p = p.copy(activity_detection = true, recent_steps_5_minutes = 10, recent_steps_60_minutes = 150, iob_threshold_percent = 70)
            // inactivity with autosens on either side of 1: activitySensitivityRatio(autosens, activity, ...) is not symmetric in them
            Scenario.INACTIVITY_AUTOSENS_LOW  -> {
                p = p.copy(activity_detection = true, recent_steps_5_minutes = 10, iob_threshold_percent = 70)
                autosens = AutosensResult(ratio = 0.85, sensResult = "synthetic")
            }

            Scenario.INACTIVITY_AUTOSENS_HIGH -> {
                // max(1.15, inactivity ratio) is above autosens_max 1.18, so the autosens_max argument decides
                p = p.copy(activity_detection = true, recent_steps_5_minutes = 10, iob_threshold_percent = 70, autosens_max = 1.18)
                autosens = AutosensResult(ratio = 1.15, sensResult = "synthetic")
            }

            // profile_percentage 80 (a profile switch to 80 %) enters iobTH_reduction_ratio
            Scenario.IOB_TH_70                -> p = p.copy(iob_threshold_percent = 70, enableSMB_EvenOn_OddOff_always = true, profile_percentage = 80)
            Scenario.NO_MICRO_BOLUS           -> mba = false
            Scenario.FLAT                     -> flat = true
            Scenario.MMOL                     -> p = p.copy(out_units = "mmol/L", sens = 2.8 * Constants.MMOLL_TO_MGDL, min_bg = 99.0, max_bg = 99.0, target_bg = 99.0)
            Scenario.EVEN_TARGET              -> {
                // even target below 100: fullLoop; even: enforced; odd: blocked; max_iob 0: blocked
                val variant = ((at - START) / (STEP_MS * Scenario.entries.size)).mod(4)
                val target = listOf(98.0, 100.0, 101.0, 100.0)[variant]
                p = p.copy(enableSMB_EvenOn_OddOff_always = true, min_bg = target, max_bg = target, target_bg = target, max_iob = if (variant == 3) 0.0 else p.max_iob)
            }
            Scenario.IOB_TH_ACTIVITY_AUTOSENS -> {
                p = p.copy(iob_threshold_percent = 70, enableSMB_EvenOn_OddOff_always = true, activity_detection = true, recent_steps_5_minutes = 420)
                autosens = AutosensResult(ratio = 0.85, sensResult = "synthetic")
            }

            Scenario.LOW_TT_SMB               -> p = p.copy(temptargetSet = true, min_bg = 90.0, max_bg = 90.0, target_bg = 90.0, enableSMB_with_temptarget = true)
        }
        val iob = Array(48) { k ->
            val time = at + k * STEP_MS
            val v = iobNow * exp(-k * 5 / TAU)
            IobTotal(time = time, iob = v, activity = v / TAU, basaliob = v * 0.3, bolussnooze = 0.0, lastBolusTime = at - rnd.nextLong(3, 240) * 60_000L,
                iobWithZeroTemp = IobTotal(time = time, iob = v * 0.95, activity = v / TAU * 0.95))
        }
        val running = rnd.nextInt(0, 30)
        val ct = if (rnd.nextBoolean()) CurrentTemp(duration = 30 - running, rate = rnd.nextInt(0, 30) / 10.0, minutesrunning = running) else CurrentTemp(0, 0.0, null)
        val meal = MealData(
            carbs = if (rnd.nextInt(4) == 0) 30.0 else 0.0, mealCOB = if (rnd.nextInt(4) == 0) rnd.nextInt(0, 40).toDouble() else 0.0,
            slopeFromMaxDeviation = rnd.nextDouble(0.0, 3.0), slopeFromMinDeviation = rnd.nextDouble(-2.0, 0.5), lastBolusTime = iob[0].lastBolusTime,
            lastCarbTime = at - rnd.nextLong(30, 600) * 60_000L
        )
        return LoopInput(
            key = LoopKey(sourceId, at), timestamp = at, utcOffsetMs = TimeZone.getDefault().getOffset(at).toLong(), build = SYNTHETIC_ERA, currentTime = at,
            glucoseStatus = gs, currentTemp = ct, iob = iob, profile = p, autosens = autosens, meal = meal, microBolusAllowed = mba, flatBGsDetected = flat,
            activity = ActivityInput.NEUTRAL, tempTarget = if (p.temptargetSet) TempTargetAtRun(p.min_bg, p.max_bg) else null, phone = null,
            provenance = emptyMap(), deviations = emptyList()
        )
    }

    /** Settings with all AutoISF weights in use (synthetic, not anyone's settings). */
    fun baseProfile() = OapsProfileAutoIsf(
        dia = 0.0, min_5m_carbimpact = 0.0, max_iob = 6.0, max_daily_basal = 1.2, max_basal = 3.0,
        min_bg = 100.0, max_bg = 100.0, target_bg = 100.0, carb_ratio = 10.0, sens = 60.0,
        autosens_adjust_targets = false, max_daily_safety_multiplier = 3.0, current_basal_safety_multiplier = 4.0,
        high_temptarget_raises_sensitivity = false, low_temptarget_lowers_sensitivity = false,
        sensitivity_raises_target = true, resistance_lowers_target = false, adv_target_adjustments = false, exercise_mode = false,
        half_basal_exercise_target = 160, maxCOB = 120, skip_neutral_temps = false, remainingCarbsCap = 90, enableUAM = true,
        A52_risk_enable = false, SMBInterval = 3, enableSMB_with_COB = true, enableSMB_with_temptarget = false,
        allowSMB_with_high_temptarget = false, enableSMB_always = true, enableSMB_after_carbs = false,
        maxSMBBasalMinutes = 30, maxUAMSMBBasalMinutes = 30, bolus_increment = 0.05, carbsReqThreshold = 1, current_basal = 1.0,
        temptargetSet = false, autosens_max = 1.2, out_units = "mg/dl", lgsThreshold = 65,
        variable_sens = 60.0, autoISF_version = "3.2.1", enable_autoISF = true, autoISF_max = 2.0, autoISF_min = 0.7,
        bgAccel_ISF_weight = 0.1, bgBrake_ISF_weight = 0.2, pp_ISF_weight = 0.01, lower_ISFrange_weight = 0.5, higher_ISFrange_weight = 0.4,
        dura_ISF_weight = 0.3, smb_delivery_ratio = 0.5, smb_delivery_ratio_min = 0.6, smb_delivery_ratio_max = 0.9,
        smb_delivery_ratio_bg_range = 40.0, smb_max_range_extension = 1.5, enableSMB_EvenOn_OddOff_always = false,
        iob_threshold_percent = 100, profile_percentage = 100
    )
}
