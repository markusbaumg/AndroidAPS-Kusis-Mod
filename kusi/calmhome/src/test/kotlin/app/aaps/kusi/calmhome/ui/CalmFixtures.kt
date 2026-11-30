package app.aaps.kusi.calmhome.ui

import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TTPreset
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.AutoIsfParts
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CarbsRecord
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.model.CurveMark
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.CurveRange
import app.aaps.kusi.calmhome.model.Glance
import app.aaps.kusi.calmhome.model.MoreData
import app.aaps.kusi.calmhome.model.Reservoir
import app.aaps.kusi.calmhome.model.Last24h
import app.aaps.kusi.calmhome.model.LowTemp
import app.aaps.kusi.calmhome.model.CurveTt
import app.aaps.kusi.calmhome.model.DeviceLife
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.model.RunningBolus
import app.aaps.kusi.calmhome.model.TempBasalNow
import app.aaps.kusi.calmhome.model.TtNow
import app.aaps.kusi.calmhome.nav.LoopPump
import app.aaps.kusi.calmhome.nav.LoopPumpOffer
import app.aaps.kusi.widget.WidgetLogic.BasalState
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.sin

/**
 * Synthetic states of the design's step-1 screens (01 … 06c), built through the real [app.aaps.kusi.calmhome.model.CalmStateMapper]
 * input. No real data, no device: the renders are the visual check of step 1.
 */
object CalmFixtures {

    val ZONE: TimeZone = TimeZone.getTimeZone("Europe/Zurich")
    private const val MIN = 60_000L
    private const val H = 60 * MIN

    fun at(hour: Int, minute: Int): Long = Calendar.getInstance(ZONE).apply {
        clear(); set(2026, Calendar.NOVEMBER, 28, hour, minute, 0)
    }.timeInMillis

    private fun mmol(v: Double) = v * Constants.MMOLL_TO_MGDL

    data class Fixture(val name: String, val input: CalmInput, val curve: CurveData, val night: Boolean = false)

    /** Readings every 5 min for 3 h, ending at [end] [endAgeMin] minutes ago, shaped by [shape] (mmol/L offsets) */
    private fun readings(now: Long, end: Double, endAgeMin: Long = 1, shape: (Double) -> Double): List<CurvePoint> =
        (0 until 36).map { k ->
            val t = now - endAgeMin * MIN - k * 5 * MIN
            val x = k / 35.0
            CurvePoint(t, mmol(end + shape(x) - shape(0.0)))
        }.reversed()

    private fun forecast(now: Long, from: Double, slopePer5: Double) =
        (1..7).map { k -> CurvePoint(now + k * 5 * MIN - 1 * MIN, mmol(from + slopePer5 * k)) }

    private val calmShape: (Double) -> Double = { x -> 0.9 * sin(x * 9.0) - 0.6 * sin(x * 3.1) }

    private fun pod(now: Long) = DeviceLife.of(now - 44 * H, now, 48, 72)
    private fun sensor(now: Long) = DeviceLife.of(now - 6 * 24 * H, now, 216, 240, ownLifeHours = 360)

    /** The three stock presets as AAPS stores them (mg/dL, ms) plus one of the owner's own */
    val PRESETS = presets(Locale.ENGLISH)

    /** Panel B S14: AAPS fills [TTPreset.displayName] translated when it reads the list (`withDisplayName`) */
    fun presets(locale: Locale): List<TTPreset> {
        val de = locale.language == "de"
        return listOf(
            TTPreset(id = "eating_soon", displayName = if (de) "Bald essen" else "Eating soon", reason = TT.Reason.EATING_SOON, targetValue = mmol(5.0), duration = 45 * MIN, isDeletable = false),
            TTPreset(id = "activity", displayName = if (de) "Aktivität" else "Activity", reason = TT.Reason.ACTIVITY, targetValue = mmol(7.8), duration = 90 * MIN, isDeletable = false),
            TTPreset(id = "hypo", displayName = if (de) "Hypo" else "Hypo", reason = TT.Reason.HYPOGLYCEMIA, targetValue = mmol(8.9), duration = 60 * MIN, isDeletable = false)
        )
    }

    private fun base(now: Long, locale: Locale, bgMmol: Double, trend: TrendArrow?, delta: Double = 0.1) = CalmInput(
        now = now,
        aps = true,
        mmol = true,
        bgMgdl = mmol(bgMmol),
        bgTimestamp = now - MIN,
        trend = trend,
        deltaMgdl = mmol(delta),
        mode = RM.Mode.CLOSED_LOOP,
        lastLoopRun = now - MIN,
        iob = 1.25,
        // Orbit's discs: AAPS's COB (0 g, under COB_MIN_G: no facts change) and the profile basal (BasalNow)
        cob = 0.0,
        profileBasal = 0.85,
        lastBolus = LastBolus(1.0, now - 42 * MIN),
        patchPump = true,
        pod = pod(now),
        sensor = sensor(now),
        target = String.format(locale, "%.1f", 5.5),
        hasPrediction = true,
        ttPresets = presets(locale),
        profileTargetMgdl = mmol(5.5)
    )

    private fun marks(now: Long) = Triple(
        listOf(CurveMark(now - 152 * MIN, 4.2), CurveMark(now - 42 * MIN, 1.0)),
        listOf(CurveMark(now - 95 * MIN, 0.3), CurveMark(now - 70 * MIN, 0.4), CurveMark(now - 25 * MIN, 0.2)),
        listOf(CurveMark(now - 152 * MIN, 50.0))
    )

    fun all(locale: Locale): List<Fixture> {
        val now = at(14, 32)
        val (boluses, smbs, carbs) = marks(now)
        val calmReadings = readings(now, 7.1, shape = calmShape)

        val f01 = Fixture(
            "01_in_range", base(now, locale, 7.1, TrendArrow.FLAT),
            CurveData(now, calmReadings, forecast(now, 7.1, -0.05), boluses, smbs, carbs)
        )
        val f01b = f01.copy(name = "01b_viewing_only", input = f01.input.copy(viewingOnly = true))

        val highReadings = readings(now, 14.0) { x -> -6.0 * x + 0.4 * sin(x * 7) }
        val f02 = Fixture(
            "02_high_rising",
            base(now, locale, 14.0, TrendArrow.SINGLE_UP, 0.4).copy(
                basal = BasalState.High(2.10, 175), iob = 3.4, cob = 32.0, lastBolus = LastBolus(4.2, now - 47 * MIN),
                // the temp basal the High state is read from (one source, as on the phone: BasalNow, the BASAL disc)
                tempBasal = TempBasalNow(2.10, now + 20 * MIN)
            ),
            CurveData(now, highReadings, forecast(now, 14.0, 0.12), listOf(CurveMark(now - 47 * MIN, 4.2)), smbs, listOf(CurveMark(now - 47 * MIN, 60.0)))
        )

        val night = at(3, 12)
        val lowReadings = readings(night, 2.9) { x -> 3.2 * x - 0.3 * sin(x * 6) }
        val f03 = Fixture(
            "03_urgent_low_night",
            base(night, locale, 2.9, TrendArrow.SINGLE_DOWN, -0.3).copy(
                carbsReq = 20, basal = BasalState.Zero(34), tempBasal = TempBasalNow(0.0, night + 20 * MIN), iob = 0.42, lastBolus = LastBolus(3.5, night - 6 * H),
                pod = pod(night), sensor = sensor(night)
            ),
            CurveData(night, lowReadings, forecast(night, 2.9, 0.1)),
            night = true
        )

        val f03b = Fixture(
            "03b_low_carbs_required",
            base(now, locale, 3.6, TrendArrow.FORTY_FIVE_DOWN, -0.2).copy(carbsReq = 15, basal = BasalState.Zero(18), tempBasal = TempBasalNow(0.0, now + 20 * MIN), iob = 0.6),
            CurveData(now, readings(now, 3.6) { x -> 2.6 * x }, emptyList(), boluses, smbs, carbs)
        )

        val f04 = Fixture(
            "04_no_glucose_20min",
            base(now, locale, 7.1, TrendArrow.FLAT).copy(
                bgTimestamp = now - 20 * MIN, lastLoopRun = now - 20 * MIN, tempBasal = TempBasalNow(0.6, now + 10 * MIN)
            ),
            CurveData(now, readings(now, 7.1, endAgeMin = 20, shape = calmShape), emptyList(), boluses, smbs, carbs)
        )

        val f05 = Fixture(
            "05_pod_fault",
            base(now, locale, 8.4, TrendArrow.FLAT).copy(
                pumpSuspended = true, mode = RM.Mode.SUSPENDED_BY_PUMP, iob = 0.95,
                // build panel N1: the AAPS text in the app's language (the brief's "Okklusion um 14:27.")
                notes = listOf(Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, if (locale.language == "de") "Okklusion um 14:27." else "Occlusion at 14:27.", now - 5 * MIN))
            ),
            CurveData(now, readings(now, 8.4) { x -> -0.9 * x }, emptyList(), listOf(CurveMark(now - 42 * MIN, 1.0)))
        )

        val f05b = Fixture(
            "05b_loop_paused",
            base(now, locale, 7.4, TrendArrow.FLAT).copy(mode = RM.Mode.SUSPENDED_BY_USER, modeEndsAt = now + 60 * MIN),
            CurveData(now, readings(now, 7.4, shape = calmShape), emptyList(), boluses, emptyList(), carbs)
        )

        val f05c = Fixture(
            "05c_loop_not_running",
            base(now, locale, 9.2, TrendArrow.FORTY_FIVE_UP, 0.2).copy(lastLoopRun = now - 16 * MIN, tempBasal = TempBasalNow(1.4, now + 14 * MIN), iob = 1.8),
            CurveData(now, readings(now, 9.2) { x -> -2.0 * x + 0.3 * sin(x * 8) }, emptyList(), boluses, smbs, carbs)
        )

        val f06c = Fixture(
            "06c_bolus_running",
            base(now, locale, 9.8, TrendArrow.FORTY_FIVE_UP, 0.2).copy(
                bolus = RunningBolus(total = 1.0, delivered = 0.45, percent = 45, smb = false), iob = 1.7,
                notes = listOf(Note(NotificationId.LOOP_NOT_RUNNING, NotificationLevel.NORMAL, "info", now - 30 * MIN))
            ),
            CurveData(now, readings(now, 9.8) { x -> -2.4 * x }, emptyList(), boluses, smbs, carbs)
        )
        return listOf(f01, f01b, f02, f03, f03b, f04, f05, f05b, f05c, f06c)
    }

    /**
     * Review fixes: a pod whose delivery is suspended without a fault (a "Suspend delivery" in the pod screen, or a
     * resume that failed after a time change). The Dash driver reports `isSuspended`, the running mode follows with
     * SUSPENDED_BY_PUMP, and there is no OMNIPOD_POD_FAULT notification.
     */
    fun podSuspended(locale: Locale): Fixture {
        val now = at(14, 32)
        return Fixture(
            "05d_pod_suspended",
            base(now, locale, 8.4, TrendArrow.FLAT).copy(pumpSuspended = true, mode = RM.Mode.SUSPENDED_BY_PUMP, iob = 0.95),
            CurveData(now, readings(now, 8.4) { x -> -0.9 * x }, emptyList(), listOf(CurveMark(now - 42 * MIN, 1.0)))
        )
    }

    /**
     * Step 2 and 3 states (design 06a, 06d, the lock sheet, 07, 07b). The sheet they are shown with is chosen by the
     * render ([sheet]); the state is the real mapper's.
     */
    data class SheetFixture(val fixture: Fixture, val sheet: CalmSheet = CalmSheet.NONE)

    fun step23(locale: Locale): List<SheetFixture> {
        val now = at(14, 32)
        val byName = all(locale).associateBy { it.name }
        val f01 = byName.getValue("01_in_range")
        val f06d = f01.copy(name = "06d_just_bolused", input = f01.input.copy(lastBolus = LastBolus(1.0, now - 2 * MIN), iob = 2.2))
        val tt = TtNow(id = 42, start = now - 18 * MIN, duration = 90 * MIN, lowMgdl = mmol(7.8), highMgdl = mmol(7.8), reason = TT.Reason.ACTIVITY)
        val f07b = Fixture(
            "07b_target_running",
            f01.input.copy(tt = tt, basal = BasalState.Zero(12), tempBasal = TempBasalNow(0.0, now + 20 * MIN), targetActive = true, target = String.format(locale, "%.1f", 7.8)),
            f01.curve.copy(tt = CurveTt(tt.start, tt.start + tt.duration, tt.lowMgdl, tt.highMgdl))
        )
        val f05 = byName.getValue("05_pod_fault")
        val f05p = f05.copy(name = "05_pod_fault_pen", input = f05.input)
        val f03b = byName.getValue("03b_low_carbs_required")
        val f03bc = f03b.copy(name = "03b_carbs_recorded", input = f03b.input.copy(recordedCarbs = CarbsRecord(20.0, now - 4 * MIN)))
        return listOf(
            SheetFixture(f01.copy(name = "02s_home_buttons")),
            SheetFixture(f01.copy(name = "06a_insulin_menu"), CalmSheet.INSULIN),
            SheetFixture(f06d),
            // owner, 30 Nov 2026: Insulin is not locked in a low; its menu warns
            SheetFixture(byName.getValue("03_urgent_low_night").copy(name = "06e_insulin_menu_low"), CalmSheet.INSULIN),
            SheetFixture(byName.getValue("04_no_glucose_20min").copy(name = "06f_insulin_menu_dialogs_only"), CalmSheet.INSULIN),
            SheetFixture(f05p),
            SheetFixture(f05.copy(name = "05_target_lock_sheet"), CalmSheet.TARGET_LOCK),
            SheetFixture(f03bc),
            SheetFixture(f01.copy(name = "07_target_sheet"), CalmSheet.TARGET),
            SheetFixture(f07b)
        )
    }

    // ---------------------------------------------------------------- step 4 and 5

    /**
     * The last loop run as the Glance sheet shows it (AutoISF on, bg factor 1,12, SMB on, a temp basal asked).
     * MF9 (rule F1): one consistent AutoISF result: profile ISF 2,1 / 1,12 = 1,875, shown "1,9" (stronger), autosens
     * neutral. The sheet shows the run's variable_sens as reported (GlanceReader), never a value computed here.
     */
    val GLANCE = Glance(
        runAt = at(14, 31),
        eventualMgdl = mmol(6.8),
        targetMgdl = mmol(5.5),
        isfMgdl = mmol(2.1 / 1.12),
        profileIsfMgdl = mmol(2.1),
        autoIsf = AutoIsfParts(finalFactor = 1.12, acce = 1.0, bg = 1.12, pp = 1.0, dura = 1.0, smbOn = true, smbOffReason = null),
        autosensRatio = 1.0,
        iobU = 1.25,
        tbrRate = 0.85,
        tbrMinutes = 30,
        smbU = 0.2
    )

    /** The stock running-mode state in a closed loop (Dash: 30 min steps allowed, 15 min not) */
    val CLOSED_LOOP_OFFER = LoopPump.offer(
        RM.Mode.CLOSED_LOOP, "Closed Loop",
        listOf(RM.Mode.SUSPENDED_BY_USER, RM.Mode.DISCONNECTED_PUMP, RM.Mode.OPEN_LOOP, RM.Mode.CLOSED_LOOP_LGS, RM.Mode.DISABLED_LOOP),
        step15mAllowed = false, step30mAllowed = true, loading = false
    )
    /** [currentModeText] is the stock Translator's word (InterfacesStrings.loopsuspended / pump_disconnected) */
    val PAUSED_OFFER = pausedOffer("Loop suspended")
    fun pausedOffer(word: String) = LoopPump.offer(RM.Mode.SUSPENDED_BY_USER, word, listOf(RM.Mode.RESUME, RM.Mode.SUSPENDED_BY_USER, RM.Mode.DISCONNECTED_PUMP), false, true, false)
    val DISCONNECTED_OFFER = LoopPump.offer(RM.Mode.DISCONNECTED_PUMP, "Pump disconnected", listOf(RM.Mode.RESUME), false, true, false)

    /** C31: the widgets' numbers (synthetic) */
    val LAST24H = Last24h(tirPct = 86, tddU = 38.4, meanMgdl = mmol(7.4), meanDays = 14)

    /** C33: the newest SMBs (synthetic), newest first */
    val RECENT_SMBS = listOf(CurveMark(at(14, 7), 0.2), CurveMark(at(13, 22), 0.4), CurveMark(at(12, 57), 0.3))

    fun more(offer: LoopPumpOffer? = CLOSED_LOOP_OFFER, lowTemp: LowTemp? = null) =
        MoreData(loopPump = offer, reservoir = Reservoir(50.0, atLeast = true), last24h = LAST24H, lowTemp = lowTemp, recentSmbs = RECENT_SMBS)

    /** Every control present, as on the owner's master phone; each one records its name in [sent] */
    fun allCallbacks(sent: MutableList<String>) = CalmCallbacks(
        onFullAaps = { sent += "full" },
        onLoop = { sent += "loop" },
        onPod = { sent += "pod" },
        onSensor = { sent += "sensor" },
        onOpenPod = { sent += "open_pod" },
        onCheckLoop = { sent += "check_loop" },
        onResume = { sent += "resume_row" },
        onOpenCgm = { sent += "cgm" },
        cgmAppName = "Juggluco",
        onStopBolus = { sent += "stop" },
        onOpenNotes = { sent += "notes" },
        onCalculator = { sent += "calculator" },
        onAnyAmount = { sent += "any" },
        onCarbs = { sent += "carbs" },
        onCarbsOk = { sent += "carbs_ok" },
        onTtManagement = { sent += "tt" },
        onTtPreset = { sent += "preset:$it" },
        onModes = { sent += "modes" },
        onRunningMode = { sent += "rm:${it.mode}/${it.action}/${it.minutes}" },
        onBgCheck = { sent += "bg_check" },
        onNote = { sent += "note" },
        onSensorInsert = { sent += "sensor_insert" },
        onScenes = { sent += "scenes" },
        onProfile = { sent += "profile" },
        onCalmSettings = { sent += "settings" }
    )

    /** Step 4 and 5 renders: the sheet, the curve range, the More data */
    data class Step45(val fixture: Fixture, val sheet: CalmSheet = CalmSheet.NONE, val range: CurveRange = CurveRange.H3, val more: MoreData = more(), val glance: Glance? = GLANCE)

    fun step45(locale: Locale): List<Step45> {
        val byName = all(locale).associateBy { it.name }
        val f01 = byName.getValue("01_in_range")
        // 24 h of readings for the 12 h and 24 h curves: a calm day with a meal rise and a quiet night
        val day = (0 until 288).map { k ->
            val t = f01.input.now - 60_000L - k * 5 * MIN
            val x = k / 287.0
            CurvePoint(t, mmol(6.6 + 1.4 * sin(x * 19.0) + 2.2 * sin(x * 5.3) * (if (x in 0.25..0.45) 1.0 else 0.25)))
        }.reversed()
        val f01day = f01.copy(curve = f01.curve.copy(readings = day))
        val f05b = byName.getValue("05b_loop_paused")
        return listOf(
            Step45(f01.copy(name = "08_more"), CalmSheet.MORE),
            Step45(f05b.copy(name = "08b_more_paused"), CalmSheet.MORE, more = more(pausedOffer(if (locale.language == "de") "Loop pausiert" else "Loop suspended"))),
            Step45(f01.copy(name = "08c_more_loading"), CalmSheet.MORE, more = MoreData(loopPump = LoopPumpOffer(loading = true), last24h = null)),
            Step45(f01.copy(name = "09_glance"), CalmSheet.GLANCE),
            Step45(f01.copy(name = "09b_glance_no_run"), CalmSheet.GLANCE, glance = null),
            Step45(f01day.copy(name = "10_curve_12h"), range = CurveRange.H12),
            Step45(f01day.copy(name = "10b_curve_24h"), range = CurveRange.H24)
        )
    }
}
