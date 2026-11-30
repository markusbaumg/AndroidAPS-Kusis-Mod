package app.aaps.kusi.calmhome.ui

import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.BgQuality
import app.aaps.kusi.calmhome.model.BolusEnd
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CarbsRecord
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.model.CurveMark
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.CurveRange
import app.aaps.kusi.calmhome.model.CurveTt
import app.aaps.kusi.calmhome.model.FlatLoop
import app.aaps.kusi.calmhome.model.Glance
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.calmhome.model.LowTemp
import app.aaps.kusi.calmhome.model.MoreData
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.model.Reservoir
import app.aaps.kusi.calmhome.model.RunningBolus
import app.aaps.kusi.calmhome.model.TempBasalNow
import app.aaps.kusi.widget.WidgetLogic.BasalState
import java.util.Locale
import kotlin.math.exp
import kotlin.math.pow

/**
 * The ship round's render set (CHANGES_FOR_BUILD F1, F2): realistic synthetic states, no real data. Unlike the step
 * fixtures' sine curves, the readings here are 1-min Libre-like values (smoothed, with a seeded jitter) along a
 * plausible path: a calm day, an SMB-dense rise after a meal, a compression low at night, a stale high, BG flat. Every
 * mark agrees with the facts (the last bolus's drop sits at its time). Built on [CalmFixtures]' base states.
 */
object ShipFixtures {

    private const val MIN = 60_000L
    private const val H = 60 * MIN

    private fun mmol(v: Double) = v * Constants.MMOLL_TO_MGDL

    /** One screen of the set: the state, the sheet it is shown with, the curve range, More and Glance data */
    data class Screen(
        val name: String,
        val input: CalmInput,
        val curve: CurveData,
        val sheet: CalmSheet = CalmSheet.NONE,
        val range: CurveRange = CurveRange.H3,
        val more: MoreData = CalmFixtures.more(),
        val glance: Glance? = CalmFixtures.GLANCE,
        val night: Boolean = false,
        /** one of the main states, also rendered light and at font 1,15 */
        val main: Boolean = false
    ) {

        val fixture: CalmFixtures.Fixture get() = CalmFixtures.Fixture(name, input, curve, night)
    }

    /**
     * 1-min readings ending [endAgeMin] min before [now] at exactly [end] (the hero's value, C08), [minutes] long, along
     * [path] (mmol/L at m minutes before now, shifted so it ends at [end]), with a seeded jitter of about ±0,15 smoothed
     * over 3 readings (what the bucketed data of a 1-min source holds).
     */
    fun oneMin(now: Long, minutes: Int, seed: Long, end: Double, endAgeMin: Int = 1, path: (Double) -> Double): List<CurvePoint> {
        var s = seed
        fun noise(): Double {
            s = (s * 6364136223846793005L + 1442695040888963407L)
            return ((s ushr 33).toDouble() / (1L shl 31).toDouble()) - 1.0
        }
        val shift = end - path(endAgeMin.toDouble())
        val raw = (minutes downTo endAgeMin).map { m -> m to path(m.toDouble()) + shift + 0.15 * noise() }
        return raw.mapIndexed { k, (m, _) ->
            val from = (k - 1).coerceAtLeast(0)
            val to = (k + 1).coerceAtMost(raw.size - 1)
            val v = (from..to).map { raw[it].second }.average()
            CurvePoint(now - m * MIN, mmol(v))
        }.let { pts -> pts.dropLast(1) + pts.last().copy(mgdl = mmol(end)) }
    }

    private fun bump(m: Double, at: Double, width: Double) = exp(-((m - at) / width).pow(2))

    /** The last loop run's prediction: from the run's glucose (1 min ago), 5-min steps, 30 min ahead */
    private fun prediction(now: Long, from: Double, slopePer5: Double) =
        (0..7).map { k -> CurvePoint(now - MIN + k * 5 * MIN, mmol(from + slopePer5 * k)) }

    fun screens(locale: Locale): List<Screen> {
        val byName = CalmFixtures.all(locale).associateBy { it.name }
        val step23 = CalmFixtures.step23(locale).associateBy { it.fixture.name }
        val now = CalmFixtures.at(14, 32)

        // ---- a calm afternoon: a small lunch bump, back to 7,1, flat now
        val calm = oneMin(now, 180, seed = 11, end = 7.1) { m -> 7.1 + 1.3 * bump(m, 125.0, 30.0) - 0.4 * bump(m, 60.0, 25.0) }
        val calmBoluses = listOf(CurveMark(now - 152 * MIN, 4.2), CurveMark(now - 42 * MIN, 1.0))
        val calmSmbs = listOf(CurveMark(now - 118 * MIN, 0.3), CurveMark(now - 110 * MIN, 0.4), CurveMark(now - 25 * MIN, 0.2))
        val calmCarbs = listOf(CurveMark(now - 155 * MIN, 50.0))
        val calmCurve = CurveData(now, calm, prediction(now, 7.1, -0.04), calmBoluses, calmSmbs, calmCarbs)
        val base01 = byName.getValue("01_in_range").input
        val s01 = Screen("01_in_range", base01, calmCurve, main = true)

        // ---- after a meal: 60 g and 4,2 U 50 min ago, then an SMB-dense rise (32 SMBs) to 14,0 rising
        val meal = 50.0
        val rise = oneMin(now, 180, seed = 23, end = 14.0) { m -> if (m > meal) 6.6 + 0.3 * bump(m, 140.0, 30.0) else 6.6 + 7.4 * (1.0 - m / meal).pow(1.25) }
        val smbs = (1..32).map { k -> CurveMark(now - (46 - k * 1.4).times(MIN).toLong(), listOf(0.1, 0.2, 0.3, 0.4)[k % 4]) }
        val f02 = byName.getValue("02_high_rising")
        val s02 = Screen(
            "02_high_rising",
            f02.input.copy(lastBolus = LastBolus(4.2, now - 50 * MIN), lastCarbs = CarbsRecord(60.0, now - 52 * MIN)),
            CurveData(now, rise, prediction(now, 14.0, 0.15), listOf(CurveMark(now - 50 * MIN, 4.2)), smbs, listOf(CurveMark(now - 52 * MIN, 60.0))),
            main = true
        )
        // ---- a very high value: the 2–28 axis with the 20 line (C09)
        val veryHigh = oneMin(now, 180, seed = 31, end = 17.5) { m -> 9.0 + 8.5 * (1.0 - m / 180.0).pow(1.6) }
        val s02b = Screen(
            "02b_very_high",
            // MF8 (rule F1): the 32 g of active carbs have their mark, 50 g with the 3,0 U bolus
            f02.input.copy(bgMgdl = mmol(17.5), deltaMgdl = mmol(0.3), trend = TrendArrow.FORTY_FIVE_UP, lastBolus = LastBolus(3.0, now - 70 * MIN), lastCarbs = CarbsRecord(50.0, now - 72 * MIN)),
            CurveData(now, veryHigh, emptyList(), listOf(CurveMark(now - 70 * MIN, 3.0)), smbs.takeLast(12), listOf(CurveMark(now - 72 * MIN, 50.0)))
        )

        // ---- 03:12, an urgent low, falling (night palette)
        val night = CalmFixtures.at(3, 12)
        val f03 = byName.getValue("03_urgent_low_night")
        val falling = oneMin(night, 180, seed = 41, end = 2.9) { m -> 2.9 + 4.4 * (m / 180.0).pow(0.8) }
        val s03 = Screen("03_urgent_low_night", f03.input, CurveData(night, falling, emptyList()), night = true, main = true)
        // ---- a compression low at night: a V to 3,3 forty minutes ago, back to 6,2 now (C14: the red piece)
        val vShape = oneMin(night, 180, seed = 43, end = 6.2) { m -> 6.4 - 3.1 * bump(m, 40.0, 9.0) - 0.2 * (m / 180.0) }
        val s03c = Screen(
            "03c_compression_low_night",
            f03.input.copy(bgMgdl = mmol(6.2), deltaMgdl = mmol(0.1), trend = TrendArrow.FLAT, carbsReq = 0, basal = BasalState.None, tempBasal = null, iob = 0.3),
            CurveData(night, vShape, emptyList()),
            night = true
        )
        val f03b = byName.getValue("03b_low_carbs_required")
        val lowFalling = oneMin(now, 180, seed = 47, end = 3.6) { m -> 3.6 + 3.0 * (m / 180.0) + 0.6 * bump(m, 120.0, 30.0) }
        val curve03b = CurveData(now, lowFalling, emptyList(), calmBoluses, calmSmbs, calmCarbs)
        val s03b = Screen("03b_low_carbs_required", f03b.input, curve03b, main = true)
        // C07: in a low, a preset that lowers the target is locked
        val s03d = Screen("03d_target_sheet_low_locked", f03b.input, curve03b, sheet = CalmSheet.TARGET)

        // ---- old and missing glucose
        val f04 = byName.getValue("04_no_glucose_20min")
        val gap = oneMin(now, 180, seed = 53, end = 7.1, endAgeMin = 20) { m -> 7.1 + 1.0 * bump(m, 120.0, 30.0) }
        val s04 = Screen("04_no_glucose_20min", f04.input, CurveData(now, gap, emptyList(), calmBoluses, calmSmbs, calmCarbs), main = true)
        // C26: a stale high says "last HIGH"
        val highGap = oneMin(now, 180, seed = 59, end = 15.2, endAgeMin = 20) { m -> 15.2 - 6.0 * ((m - 20.0) / 160.0).coerceIn(0.0, 1.0) }
        val s04b = Screen(
            "04b_stale_high",
            // MF8 (rule F1): the last bolus is the drop on the curve, 3,0 U 80 min ago
            f04.input.copy(bgMgdl = mmol(15.2), trend = TrendArrow.SINGLE_UP, lastLoopRun = now - 2 * MIN, tempBasal = null, lastBolus = LastBolus(3.0, now - 80 * MIN)),
            CurveData(now, highGap, emptyList(), listOf(CurveMark(now - 80 * MIN, 3.0)), smbs.take(8).map { it.copy(t = it.t - 30 * MIN) }, emptyList())
        )

        // ---- C05: BG quality: the last 40 min flat at 6,2 (FLAT), or readings twice (DOUBLED)
        val flat = oneMin(now, 180, seed = 61, end = 6.2) { m -> if (m < 40) 6.2 else 6.2 + 0.8 * bump(m, 110.0, 35.0) }.map { if (it.t > now - 40 * MIN) it.copy(mgdl = mmol(6.2)) else it }
        // re-panel 1603: the owner's AutoISF holds extra insulin on flat readings (FlatLoop.HOLDS, from the APS type)
        val s01q = Screen(
            "01q_bg_flat", base01.copy(bgMgdl = mmol(6.2), deltaMgdl = 0.0, bgQuality = BgQuality.FLAT, flatLoop = FlatLoop.HOLDS),
            CurveData(now, flat, emptyList(), calmBoluses, calmSmbs, calmCarbs), main = true
        )
        val s01r = Screen("01r_bg_doubled", base01.copy(bgQuality = BgQuality.DOUBLED), calmCurve)

        // ---- C06: an active profile switch (AAPS's own name for it, synthetic)
        val s01p = Screen("01p_profile_130", base01.copy(profileText = "Default (130%) · 1 h 20 min"), calmCurve, main = true)
        // ---- C01: the forecast when the owner turns it on, from the run's glucose
        val s01f = Screen("01f_forecast_on", base01.copy(forecastSetting = true), calmCurve.copy(forecastSetting = true))
        // ---- Loop adoption 7: open loop and LGS draw a ring open at the top
        val s01c = Screen("01c_open_loop", base01.copy(mode = RM.Mode.OPEN_LOOP), calmCurve)
        val s01d = Screen("01d_lgs", base01.copy(mode = RM.Mode.CLOSED_LOOP_LGS), calmCurve)
        // ---- Loop adoption 1: the pod segment names a low reservoir
        val s01e = Screen("01e_pod_reservoir_low", base01.copy(reservoir = Reservoir(18.0, atLeast = false)), calmCurve)
        val s01e2 = Screen("01e2_pod_reservoir_critical", base01.copy(reservoir = Reservoir(4.0, atLeast = false)), calmCurve)
        // ---- Loop adoption 6: the stored carbs for 15 min
        val s01g = Screen(
            "01g_carbs_trace", base01.copy(lastCarbs = CarbsRecord(45.0, now - 3 * MIN), cob = 43.0),
            calmCurve.copy(carbs = calmCarbs + CurveMark(now - 3 * MIN, 45.0))
        )
        // ---- C37 / Loop adoption 10: "In range 24 h" in the empty slot
        val s01h = Screen("01h_in_range_24h", base01.copy(tirSetting = true, tir24h = 87), calmCurve)

        // ---- pod, pump and loop states
        val f05 = byName.getValue("05_pod_fault")
        val podCurve = CurveData(now, oneMin(now, 180, seed = 71, end = 8.4) { m -> 8.4 - 0.9 * (m / 180.0) }, emptyList(), listOf(CurveMark(now - 42 * MIN, 1.0)))
        val s05 = Screen("05_pod_fault", f05.input, podCurve, main = true)
        val s05v = Screen("05v_pod_fault_viewing_only", f05.input.copy(viewingOnly = true), podCurve)
        val f05b = byName.getValue("05b_loop_paused")
        val pausedCurve = calmCurve.copy(readings = oneMin(now, 180, seed = 13, end = 7.4) { m -> 7.4 + 1.3 * bump(m, 125.0, 30.0) - 0.3 * bump(m, 60.0, 25.0) }, smbs = emptyList())
        val s05b = Screen("05b_loop_paused", f05b.input, pausedCurve, main = true)
        val f05c = byName.getValue("05c_loop_not_running")
        val s05c = Screen(
            "05c_loop_not_running", f05c.input,
            CurveData(now, oneMin(now, 180, seed = 73, end = 9.2) { m -> 9.2 - 2.0 * (m / 180.0) }, emptyList(), calmBoluses, calmSmbs.dropLast(1), calmCarbs),
            main = true
        )
        val f05d = CalmFixtures.podSuspended(locale)
        val s05d = Screen("05d_pod_suspended", f05d.input, podCurve)
        // re-panel 1603 (SF2): the high temp the loop set at 14:16 runs on in the pod until 14:46 (the host's basal state
        // for it is High; the banner says it, so no "Loop is adding insulin" line repeats it)
        val s05e = Screen(
            "05e_pump_not_reached",
            base01.copy(
                notes = listOf(Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "Pump unreachable", now - 4 * MIN)),
                tempBasal = TempBasalNow(1.4, now + 14 * MIN), basal = BasalState.High(1.4, 165)
            ),
            calmCurve
        )

        // ---- a bolus, phase by phase (Loop adoption 3, C17, C25)
        val f06c = byName.getValue("06c_bolus_running")
        val bolusPath = oneMin(now, 180, seed = 79, end = 9.8) { m -> 9.8 - 2.4 * (m / 180.0) }
        val runningCurve = CurveData(now, bolusPath, emptyList(), calmBoluses + CurveMark(now - MIN / 2, 1.0), calmSmbs, calmCarbs, bolusRunning = true, runningPlanned = 1.0)
        val s06c = Screen("06c_bolus_running", f06c.input, runningCurve, main = true)
        val s06g = Screen("06g_bolus_starting", f06c.input.copy(bolus = RunningBolus(1.0, 0.0, 0, smb = false)), runningCurve.copy(boluses = calmBoluses))
        val s06h = Screen("06h_bolus_stopping", f06c.input.copy(bolus = RunningBolus(1.0, 0.45, 45, smb = false, stopping = true)), runningCurve)
        val doneCurve = runningCurve.copy(bolusRunning = false)
        val s06i = Screen(
            "06i_bolus_delivered",
            f06c.input.copy(bolus = null, lastBolus = LastBolus(1.0, now - MIN), bolusEnd = BolusEnd(1.0, stopped = false, startedAt = now - MIN, endedAt = now - 20_000L)),
            doneCurve
        )
        val s06j = Screen(
            "06j_bolus_stopped_result",
            f06c.input.copy(bolus = null, lastBolus = LastBolus(0.45, now - MIN), bolusEnd = BolusEnd(1.0, stopped = true, startedAt = now - MIN, endedAt = now - 20_000L)),
            doneCurve.copy(boluses = calmBoluses + CurveMark(now - MIN, 0.45))
        )
        val s06k = Screen(
            "06k_bolus_waiting_for_pod",
            f06c.input.copy(bolus = null, bolusEnd = BolusEnd(1.0, stopped = false, startedAt = now - 30_000L, endedAt = now - 10_000L)),
            doneCurve.copy(boluses = calmBoluses)
        )
        val s06d = Screen("06d_just_bolused", step23.getValue("06d_just_bolused").fixture.input, calmCurve.copy(boluses = calmBoluses.dropLast(1) + CurveMark(now - 2 * MIN, 1.0)))

        // ---- target
        val f07b = step23.getValue("07b_target_running").fixture
        val tt = f07b.input.tt!!
        val ttCurve = calmCurve.copy(tt = CurveTt(tt.start, tt.start + tt.duration, tt.lowMgdl, tt.highMgdl))
        val s07b = Screen("07b_target_running", f07b.input, ttCurve, main = true)
        // safety review m1: the fullest facts (a running TT with its source and end, a profile switch) next to a stalled
        // loop with its row: the loop's state stays in view
        val s07c = Screen(
            "07c_target_profile_loop_stalled",
            // the basal state read from the same temp basal (1,40 on the 0,85 profile: 165 %, WidgetLogic.basalState)
            f07b.input.copy(
                profileText = "Default (130%) · 1 h 20 min", lastLoopRun = now - 16 * MIN, tempBasal = TempBasalNow(1.4, now + 14 * MIN),
                basal = BasalState.High(1.4, 165)
            ),
            ttCurve
        )

        // ---- SF16: a client phone ("Viewing only") in a low and on old glucose
        val s03v = Screen("03v_urgent_low_viewing_only", f03.input.copy(viewingOnly = true), s03.curve, night = true)
        val s03bv = Screen("03bv_low_carbs_viewing_only", f03b.input.copy(viewingOnly = true), curve03b)
        val s04v = Screen("04v_no_glucose_viewing_only", f04.input.copy(viewingOnly = true), s04.curve)

        // ---- sheets
        val s06a = Screen("06a_insulin_menu", base01, calmCurve, sheet = CalmSheet.INSULIN, main = true)
        val s06f = Screen("06f_insulin_menu_dialogs_only", f04.input, s04.curve, sheet = CalmSheet.INSULIN)
        val s07 = Screen("07_target_sheet", base01, calmCurve, sheet = CalmSheet.TARGET, main = true)
        val s08 = Screen("08_more", base01, calmCurve, sheet = CalmSheet.MORE, main = true)
        val s08b = Screen(
            "08b_more_paused", f05b.input, pausedCurve, sheet = CalmSheet.MORE,
            more = CalmFixtures.more(CalmFixtures.pausedOffer(if (locale.language == "de") "Loop pausiert" else "Loop suspended"))
        )
        val zeroTemp = base01.copy(tempBasal = TempBasalNow(0.0, now + 20 * MIN), basal = BasalState.Zero(14))
        val s08d = Screen("08d_more_low_temp", zeroTemp, calmCurve, sheet = CalmSheet.MORE, more = CalmFixtures.more(lowTemp = LowTemp(0.0, 0.85)))
        val s09 = Screen("09_glance", base01, calmCurve, sheet = CalmSheet.GLANCE, more = CalmFixtures.more(), main = true)
        val g = CalmFixtures.GLANCE.copy(profileIsfMgdl = mmol(2.1))
        val s09c = Screen("09c_glance_outdated", base01.copy(lastLoopRun = now - 7 * MIN), calmCurve, sheet = CalmSheet.GLANCE, glance = g.copy(runAt = now - 7 * MIN))
        val s09d = Screen("09d_glance_loop_not_running", f05c.input, s05c.curve, sheet = CalmSheet.GLANCE, glance = g.copy(runAt = now - 16 * MIN))
        // SF9 (rule F1): the pump runs what the last decision asked for (0,85 U/h for 30 min from the run at 14:31)
        val s11 = Screen("11_loop_sheet", base01.copy(tempBasal = TempBasalNow(0.85, CalmFixtures.GLANCE.runAt + 30 * MIN)), calmCurve, sheet = CalmSheet.LOOP, main = true)
        val s11b = Screen("11b_loop_sheet_paused", f05b.input, pausedCurve, sheet = CalmSheet.LOOP, glance = null)
        val s11c = Screen("11c_loop_sheet_not_running", f05c.input, s05c.curve, sheet = CalmSheet.LOOP, glance = g.copy(runAt = now - 16 * MIN))
        val s11d = Screen("11d_loop_sheet_no_glucose", f04.input, s04.curve, sheet = CalmSheet.LOOP, glance = g.copy(runAt = now - 20 * MIN))
        // redesign: no range menu; More carries the curve choice (the double tap's tap path) and the legend row
        val s12 = Screen("12_more_curve", base01, calmCurve, sheet = CalmSheet.MORE, range = CurveRange.H12)
        val s12b = Screen("12b_legend", base01, calmCurve, sheet = CalmSheet.LEGEND)
        val s12c = Screen("12c_legend_forecast_on", base01.copy(forecastSetting = true), calmCurve.copy(forecastSetting = true), sheet = CalmSheet.LEGEND)

        // ---- the long views: a 12 h night (07:30, dinner, a quiet night, a compression low, the dawn) and 24 h
        val morning = CalmFixtures.at(7, 30)
        val nightView = oneMin(morning, 12 * 60, seed = 83, end = 7.4) { m ->
            // MF4 / M6a: a V to about 3,3 at 02:50, about 10 min below 3,9 (a compression low): its red piece stays in the 12 h view
            6.0 + 4.2 * bump(m, 600.0, 70.0) - 3.3 * bump(m, 280.0, 12.0) + 1.4 * bump(m, 30.0, 40.0)
        }
        val s10 = Screen(
            "10_curve_12h_night",
            base01.copy(now = morning, bgTimestamp = morning - MIN, lastLoopRun = morning - MIN, bgMgdl = nightView.last().mgdl, lastBolus = LastBolus(4.0, morning - 660 * MIN)),
            CurveData(morning, nightView, emptyList(), listOf(CurveMark(morning - 660 * MIN, 4.0)), (1..10).map { CurveMark(morning - (640 - it * 6).times(MIN).toLong(), 0.3) }, listOf(CurveMark(morning - 662 * MIN, 70.0))),
            range = CurveRange.H12
        )
        val day = oneMin(now, 24 * 60, seed = 89, end = 7.1) { m ->
            // MF4 / M6a: a night dip to about 3,3 (14 h back), about 15 min below 3,9: red in the 24 h view too
            6.4 + 2.8 * bump(m, 130.0, 35.0) + 3.6 * bump(m, 1180.0, 60.0) + 2.0 * bump(m, 1380.0, 50.0) - 3.8 * bump(m, 860.0, 20.0) + 1.0 * bump(m, 440.0, 50.0)
        }
        val s10b = Screen(
            "10b_curve_24h", base01, CurveData(now, day, emptyList(), calmBoluses + CurveMark(now - 1182 * MIN, 5.0), calmSmbs, calmCarbs + CurveMark(now - 1185 * MIN, 70.0)),
            range = CurveRange.H24
        )

        return listOf(
            s01, s01f, s01p, s01q, s01r, s01c, s01d, s01e, s01e2, s01g, s01h,
            s02, s02b, s03, s03b, s03c, s04, s04b,
            s05, s05v, s05b, s05c, s05d, s05e,
            s06c, s06g, s06h, s06i, s06j, s06k, s06d, s07b, s07c, s03v, s03bv, s04v,
            s06a, s06f, s07, s03d, s08, s08b, s08d, s09, s09c, s09d, s11, s11b, s11c, s11d, s12, s12b, s12c, s10, s10b
        )
    }

    /** What each screen shows, one line for renders/ship/INDEX.md */
    val WHAT: Map<String, String> = mapOf(
        "01_in_range" to "Calm, in range 7,1 steady; forecast off (the default, C01): no dotted line, no legend; 1-min curve with lane marks",
        "01f_forecast_on" to "Forecast setting on: AAPS's dotted line from the loop run's glucose (C03), window to now + 30 min (C04), legend",
        "01p_profile_130" to "Active profile switch: purple \"Profile Default (130%) · 1 h 20 min\" under the target (C06)",
        "01q_bg_flat" to "BG quality FLAT: grey smaller number without arrow or delta, pill \"FROZEN?\" (DE \"FRAGLICH\"), the summary line (when the curve is folded) and TalkBack say \"last value 6,2 (looks frozen)\", never \"now\"; red row \"Sensor readings look frozen\" with \"Do a fingerstick before you dose · the loop gives no SMB or high temp meanwhile\" + Open Juggluco; Insulin \"Fingerstick first\" in amber (re-panel 1603 SF1, C05)",
        "01r_bg_doubled" to "BG quality DOUBLED: red row \"Glucose readings come twice\"; the capsule shows the amber LGS ring AAPS falls back to (C05, SF2)",
        "01c_open_loop" to "Open loop: amber ring open at the top + \"Open\" (Loop adoption 7); from 6 min \"Open 7 min\", from 15 min red with Check loop (safety M1)",
        "01d_lgs" to "Low glucose suspend only: amber ring open at the top + \"LGS\" (Loop adoption 7)",
        "01e_pod_reservoir_low" to "Pod segment \"18 U left\" in amber at the stock warning level (Loop adoption 1, SF15); sensor quiet in text2",
        "01e2_pod_reservoir_critical" to "Pod segment \"4 U left\" in red at the stock critical level (Loop adoption 1, SF15)",
        "01g_carbs_trace" to "\"Carbs 45 g · 3 min ago\" under the last bolus for 15 min (Loop adoption 6); hollow carb diamond in the lane",
        "01h_in_range_24h" to "Optional \"In range 24 h · 87 %\" as the quiet lowest-priority context row (C37, Loop adoption 10)",
        "02_high_rising" to "After a meal: 14,0 rising, amber line above 10 (C14), 2–18 axis (C09), 32 SMB ticks merged into thin run lines (redesign review M3), bolus label wins over carbs (C13)",
        "02b_very_high" to "17,5: the 2–28 axis, nothing pinned (C09); the redesign dropped the 15 and 20 lines (code review m4); the 32 g of active carbs have their mark (F1)",
        "03_urgent_low_night" to "03:12 URGENT LOW 2,9 falling, night palette: dot below the dashed 3,0 line inside the low tint (C10), red line below 3,9 (C14)",
        "03b_low_carbs_required" to "LOW 3,6 with AAPS asking for 15 g: Carbs eaten row, compact hero (C11)",
        "03c_compression_low_night" to "Night: a compression-low V to 3,3 forty minutes ago (red piece of the line), now 6,2 in range",
        "04_no_glucose_20min" to "No glucose for 20 min: struck-through value, one age, hatched gap to now (C12), No-glucose row; where the summary replaces the curve it says \"last reading 7,1 at 14:12\", never \"now\" (MF1)",
        "04b_stale_high" to "Stale 15,2: grey \"last HIGH · last reading\" pill, value struck through (C26); amber dashed loop ring and amber \"Pump: normal basal · the loop waits for glucose\" (SF3, S13); last bolus 3,0 U = the drop (F1)",
        "05_pod_fault" to "Pod fault: URGENT banner with Calm home's consequence first (never cut) and the AAPS text below it, which gives way (M4); row \"Change the pod\" + Open pod + Record pen dose, drop 42 min back (F1)",
        "05v_pod_fault_viewing_only" to "Pod fault on a client phone: no sub-line, no verbs (C23)",
        "05b_loop_paused" to "Loop paused by you until 15:32, Resume without \"…\" (C24)",
        "05c_loop_not_running" to "Loop not run for 16 min: red broken ring, row \"Loop not running · 16 min\" with \"Pump: temp basal 1,40 U/h until 14:46, then normal basal · no new SMB\" + Check loop (MF3)",
        "05d_pod_suspended" to "Pod suspended without a fault: Pod segment \"Suspended\", whole, never cut or broken (MF2); row Open pod",
        "05e_pump_not_reached" to "AAPS's pump-unreachable notification on a Dash: banner \"Pod not reached\" says what the pod delivers, \"Pod: temp basal 1,40 U/h until 14:46, then normal basal. The loop cannot change it.\" (re-panel 1603 SF2, §7; the AAPS title is not repeated, no \"Loop is adding insulin\" line repeats the temp basal), Pod segment \"Not reached\" (Open pod), no row (said once, QA of 1605: the banner says it); Insulin \"Check pod first\" in amber, AAPS dialogs only (§4.6)",
        "06c_bolus_running" to "Bolus running 0,45 of 1,00 U: filled red Stop with a square glyph (C25), hollow unlabelled drop at now (C17)",
        "06g_bolus_starting" to "Bolus queued: \"Starting bolus 1,00 U\" with Stop, facts \"Bolus starting · 1,00 U\" (Loop adoption 3, S18)",
        "06h_bolus_stopping" to "Stop pressed: \"Stopping · 0,45 of 1,00 U\" with a spinner on a full track instead of the button (Loop adoption 3, SF12)",
        "06i_bolus_delivered" to "For 60 s after the end: \"1,00 U delivered\" from the stored record (Loop adoption 3)",
        "06j_bolus_stopped_result" to "After a Stop: \"Stopped · 0,45 of 1,00 U delivered\" from the stored record (Loop adoption 3)",
        "06k_bolus_waiting_for_pod" to "Bolus ended, no record yet: hourglass \"1,00 U sent · waiting for the pod to confirm\", facts \"Bolus 1,00 U · not confirmed yet\", Insulin locked \"Waiting for pod\" (MF5)",
        "06d_just_bolused" to "Just bolused: Insulin button \"1,0 U · 2 min ago\" (C22)",
        "07b_target_running" to "Temp target Activity 7,8 running: purple solid line with \"7,8\" in the gutter (C16), source and end in the facts",
        "06a_insulin_menu" to "Insulin menu: Calculator and Any amount only, no quick amounts (F2)",
        "06f_insulin_menu_dialogs_only" to "Insulin menu on old glucose: reason line \"No fresh glucose · the calculator takes a fingerstick\" in amber (C22)",
        "07_target_sheet" to "Target sheet: the owner's presets in the stored order and Custom target",
        "03d_target_sheet_low_locked" to "Target sheet in a LOW: Eating soon locked with a padlock \"Locked · low\", Hypo and Activity open (C07)",
        "08_more" to "More: loop and pump with Modes, Pause loop 1 h, Disconnect pump, the actions (devices and \"Last 24 h\" with the widgets' TIR and TDD further down, C31)",
        "08b_more_paused" to "More while paused: \"Now: Paused by you until 15:32\" (SF8), Resume with \"Paused until 15:32\", no second Pause 1 h (finding b)",
        "08d_more_low_temp" to "More during a zero temp: Pause 1 h says \"Ends the loop's 0,00 U/h · normal basal 0,85 U/h restarts\" (C32)",
        "09_glance" to "Glance: \"From the loop run at 14:31 · 1 min ago\", AAPS eventual BG (estimate), ISF 1,9 with AutoISF ×1,12 and profile ISF 2,1 (MF9, as reported by the run), target neutral without a TT (SF10)",
        "09c_glance_outdated" to "Glance from a run 7 min old: amber header, grey values, \"may be outdated\" (C33)",
        "09d_glance_loop_not_running" to "Glance from a run 16 min old: red header, \"Loop not running\", no eventual BG, no request (C33, SF11)",
        "11_loop_sheet" to "Loop status sheet from the Loop segment: \"Closed loop · running\", last run, pump temp basal 0,85 until 15:01, \"Last decision: …\" (SF9), Modes, Close (S18)",
        "11b_loop_sheet_paused" to "Loop status sheet while paused: \"Paused by you until 15:32\", normal basal continues",
        "11c_loop_sheet_not_running" to "Loop status sheet: \"Loop has not run for 16 min\", the temp basal until its end, decision hidden",
        "11d_loop_sheet_no_glucose" to "Loop status sheet with a known cause: \"No glucose since 14:12\" + Open Juggluco",
        "12_more_curve" to "More with the curve's range 3 h / 12 h / 24 h (12 h picked, the double tap's tap path) and \"What the marks mean\" (C34, Loop adoption 8)",
        "12b_legend" to "Legend of every curve mark: drop, hollow drop, SMB tick and run line, carbs circle, TT line, the solid 10 and dotted 3,9 lines (redesign: no band), dashed 3,0 line, colours, hatching, the old last reading's ring (SF1); Close (S18)",
        "12c_legend_forecast_on" to "Legend with the dotted forecast row (setting on)",
        "10_curve_12h_night" to "12 h night view at 07:30: dinner rise, quiet night, a compression low to about 3,3 drawn red below 3,9 (MF4; 10-min buckets keep the low, redesign review M2), dawn; drops and carbs without labels, no SMB ticks (C34)",
        "07c_target_profile_loop_stalled" to "Fullest facts (TT with source and end, profile switch) next to a stalled loop: the row \"Loop not running · 16 min\" and the hero stay in view (safety m1)",
        "03v_urgent_low_viewing_only" to "URGENT LOW on a client phone (Viewing only): the low and its row, no verbs (SF16)",
        "03bv_low_carbs_viewing_only" to "LOW with carbs required on a client phone: no Carbs eaten verb (SF16)",
        "04v_no_glucose_viewing_only" to "No glucose for 20 min on a client phone (SF16)",
        "10b_curve_24h" to "24 h view: labels every 6 h, the weekday at midnight (C34); a short night dip to about 3,3 stays red (MF4; 10-min buckets keep the low, redesign review M2)"
    )

    /** The screens without a sheet (the fit and clip audit runs these) */
    fun homeScreens(locale: Locale): List<Screen> = screens(locale).filter { it.sheet == CalmSheet.NONE && it.range == CurveRange.H3 }
}
