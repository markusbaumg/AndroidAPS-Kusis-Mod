package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.CalmLight.Light
import app.aaps.kusi.calmhome.model.CalmLight.Out
import app.aaps.kusi.calmhome.ui.ShipFixtures
import app.aaps.kusi.widget.WidgetLogic.BasalState
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * The redesign's light rule (D "Family" + the graft from B, QA finding on D's S8): the number is lit only while it is
 * fresh (under 6 min), in range and nothing abnormal is shown. Pure: [CalmLight] reads the mapped state only.
 */
class CalmLightTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L
    private val h = 60 * min

    /** S1: 7,1 steady, 1 min old, loop 1 min, pod and sensor at their normal level */
    private val calm = CalmInput(
        now = now, aps = true, bgMgdl = 128.0, bgTimestamp = now - min, trend = TrendArrow.FLAT, deltaMgdl = 1.0,
        mode = RM.Mode.CLOSED_LOOP, lastLoopRun = now - min, target = "5,5", iob = 0.85,
        lastBolus = LastBolus(1.0, now - 42 * min),
        pod = DeviceLife.of(now - 44 * h, now, 48, 72), sensor = DeviceLife.of(now - 6 * 24 * h, now, 216, 240, ownLifeHours = 360)
    )

    private fun state(i: CalmInput) = CalmStateMapper.map(i)
    private fun light(i: CalmInput) = CalmLight.of(state(i))
    private fun out(i: CalmInput) = CalmLight.out(state(i))
    private fun urgent(id: NotificationId, text: String = "AAPS") = Note(id, NotificationLevel.URGENT, text, now - 5 * min)

    @Test
    fun `S1 - fresh, in range, all well - lit`() {
        assertThat(light(calm)).isEqualTo(Light.LIT)
        assertThat(out(calm)).isNull()
        assertThat(CalmLight.lit(state(calm))).isTrue()
    }

    @Test
    fun `the graft from B - the light goes out when the age appears (6 min), and stays out when stale or missing`() {
        (0L..5L).forEach { m -> assertWithMessage("$m min").that(light(calm.copy(bgTimestamp = now - m * min))).isEqualTo(Light.LIT) }
        listOf(6L, 8L, 11L).forEach { m -> assertWithMessage("$m min").that(out(calm.copy(bgTimestamp = now - m * min))).isEqualTo(Out.READING_AGE) }
        // the same threshold as the age line under the number: lit ⇔ no age shown
        (0L..11L).forEach { m ->
            val s = state(calm.copy(bgTimestamp = now - m * min))
            assertWithMessage("$m min").that(CalmLight.lit(s)).isEqualTo(CalmQuiet.age(s.meta) == null)
        }
        assertThat(out(calm.copy(bgTimestamp = now - 20 * min))).isEqualTo(Out.STALE)
        assertThat(out(calm.copy(bgTimestamp = now - 45 * min))).isEqualTo(Out.NO_DATA)
        assertThat(out(calm.copy(bgMgdl = null, bgTimestamp = null))).isEqualTo(Out.NO_DATA)
    }

    @Test
    fun `glucose states - frozen, low, urgent low, above range and high are unlit`() {
        assertThat(out(calm.copy(bgQuality = BgQuality.FLAT, deltaMgdl = 0.0))).isEqualTo(Out.FROZEN)
        assertThat(out(calm.copy(bgMgdl = 65.0, trend = TrendArrow.FORTY_FIVE_DOWN))).isEqualTo(Out.LOW)
        assertThat(out(calm.copy(bgMgdl = 50.0, trend = TrendArrow.SINGLE_DOWN))).isEqualTo(Out.URGENT_LOW)
        assertThat(out(calm.copy(bgMgdl = 200.0, trend = TrendArrow.SINGLE_UP))).isEqualTo(Out.NOT_IN_RANGE)
        assertThat(out(calm.copy(bgMgdl = 260.0, trend = TrendArrow.SINGLE_UP))).isEqualTo(Out.NOT_IN_RANGE)
        // doubled readings: the arrow is grey (C05), the row says it
        assertThat(light(calm.copy(bgQuality = BgQuality.DOUBLED))).isEqualTo(Light.UNLIT)
    }

    @Test
    fun `QA finding on D's S8 - loop not running 16 min with a temp target and fresh in-range glucose is unlit`() {
        val tt = TtNow(id = 1, start = now - 32 * min, duration = 3 * h, lowMgdl = 126.0, highMgdl = 126.0, reason = TT.Reason.ACTIVITY)
        val s8 = calm.copy(lastLoopRun = now - 16 * min, tempBasal = TempBasalNow(1.4, now + 14 * min), tt = tt)
        assertThat(state(s8).context).isInstanceOf(ContextRow.LoopNotRunning::class.java)
        assertThat(light(s8)).isEqualTo(Light.UNLIT)
        assertThat(out(s8)).isEqualTo(Out.ROW)
        // the temp target alone is not abnormal: lit
        assertThat(light(calm.copy(tt = tt))).isEqualTo(Light.LIT)
    }

    @Test
    fun `loop states - late, paused, disabled, open loop, LGS and unknown are unlit`() {
        assertThat(out(calm.copy(lastLoopRun = now - 7 * min))).isEqualTo(Out.LOOP)
        assertThat(light(calm.copy(mode = RM.Mode.SUSPENDED_BY_USER, modeEndsAt = now + h))).isEqualTo(Light.UNLIT)
        assertThat(light(calm.copy(mode = RM.Mode.DISABLED_LOOP))).isEqualTo(Light.UNLIT)
        assertThat(light(calm.copy(mode = RM.Mode.OPEN_LOOP))).isEqualTo(Light.UNLIT)
        assertThat(light(calm.copy(mode = RM.Mode.CLOSED_LOOP_LGS))).isEqualTo(Light.UNLIT)
        assertThat(light(calm.copy(mode = RM.Mode.DISCONNECTED_PUMP, modeEndsAt = now + h))).isEqualTo(Light.UNLIT)
        // AAPS just started, no loop run yet: never a fake "all well"
        assertThat(out(calm.copy(lastLoopRun = null))).isEqualTo(Out.LOOP)
        // a client phone: the loop is the main phone's; the light follows the glucose
        assertThat(light(calm.copy(aps = false))).isEqualTo(Light.LIT)
    }

    @Test
    fun `pod and pump - fault, not reached, suspended, no pod, critical reservoir and the Dash's end are unlit`() {
        assertThat(light(calm.copy(notes = listOf(urgent(NotificationId.OMNIPOD_POD_FAULT))))).isEqualTo(Light.UNLIT)
        assertThat(out(calm.copy(notes = listOf(urgent(NotificationId.PUMP_UNREACHABLE))))).isEqualTo(Out.BANNER)
        assertThat(light(calm.copy(pumpSuspended = true))).isEqualTo(Light.UNLIT)
        assertThat(light(calm.copy(pumpInitialized = false))).isEqualTo(Light.UNLIT)
        // safety review nit 6: a tube pump that is not initialized has no row-1 word; its Insulin lock puts the light out
        assertThat(out(calm.copy(patchPump = false, pumpInitialized = false))).isEqualTo(Out.PUMP)
        assertThat(out(calm.copy(reservoir = Reservoir(4.0, atLeast = false)))).isEqualTo(Out.ROW1_RED)
        val overdue = DeviceLife.of(now - 74 * h, now, 48, 72)
        assertThat(out(calm.copy(pod = overdue, podStopsAt = now + 6 * h))).isEqualTo(Out.ROW1_RED)
        assertThat(out(calm.copy(pod = overdue))).isEqualTo(Out.ROW1_RED)
        // an amber reminder keeps the light: 18 U left, a pod near its warning age
        assertThat(light(calm.copy(reservoir = Reservoir(18.0, atLeast = false)))).isEqualTo(Light.LIT)
        assertThat(light(calm.copy(pod = DeviceLife.of(now - 50 * h, now, 48, 72)))).isEqualTo(Light.LIT)
    }

    @Test
    fun `notifications - any URGENT is unlit, unread notes that are not urgent keep the light`() {
        assertThat(out(calm.copy(notes = listOf(urgent(NotificationId.BG_READINGS_MISSED))))).isEqualTo(Out.BANNER)
        assertThat(light(calm.copy(notes = listOf(Note(NotificationId.BG_READINGS_MISSED, NotificationLevel.IMPORTANT, "x", now))))).isEqualTo(Light.LIT)
    }

    @Test
    fun `bolus (D-SPEC R2-1 - a row is the focal point) - a running manual bolus is unlit, an SMB and the done line after 60 s are not`() {
        assertThat(out(calm.copy(bolus = RunningBolus(1.0, 0.45, 45, smb = false)))).isEqualTo(Out.ROW)
        assertThat(out(calm.copy(bolus = RunningBolus(1.0, 0.0, 0, smb = false)))).isEqualTo(Out.ROW)
        assertThat(out(calm.copy(bolusEnd = BolusEnd(1.0, stopped = false, startedAt = now - min, endedAt = now - 20_000L)))).isEqualTo(Out.ROW)
        assertThat(light(calm.copy(bolus = RunningBolus(0.3, 0.1, 30, smb = true)))).isEqualTo(Light.LIT)
        assertThat(light(calm.copy(lastBolus = LastBolus(1.0, now - 2 * min), bolusEnd = BolusEnd(1.0, false, now - 3 * min, now - 2 * min)))).isEqualTo(Light.LIT)
    }

    @Test
    fun `other rows - carbs required and the eat reminder are unlit, the quiet In range 24 h row is not`() {
        assertThat(out(calm.copy(carbsReq = 15))).isEqualTo(Out.ROW)
        assertThat(out(calm.copy(eatReminder = true))).isEqualTo(Out.ROW)
        assertThat(light(calm.copy(tirSetting = true, tir24h = 87))).isEqualTo(Light.LIT)
    }

    @Test
    fun `the loop's normal work keeps the light (it is not on the home screen)`() {
        listOf(BasalState.High(1.4, 140), BasalState.Zero(18), BasalState.Smb(0.3, 2), BasalState.Quiet(0.5, 60, lower = true)).forEach { b ->
            assertWithMessage("$b").that(light(calm.copy(basal = b, tempBasal = TempBasalNow(1.4, now + 20 * min)))).isEqualTo(Light.LIT)
        }
    }

    @Test
    fun `the ship fixtures - exactly the calm states are lit`() {
        val lit = setOf(
            "01_in_range", "01f_forecast_on", "01p_profile_130", "01e_pod_reservoir_low", "01g_carbs_trace", "01h_in_range_24h",
            "03c_compression_low_night", "06d_just_bolused", "07b_target_running"
        )
        ShipFixtures.homeScreens(Locale.ENGLISH).forEach { s ->
            val st = state(s.input)
            assertWithMessage("${s.name}: ${CalmLight.out(st)}").that(CalmLight.lit(st)).isEqualTo(s.name in lit)
        }
    }
}
