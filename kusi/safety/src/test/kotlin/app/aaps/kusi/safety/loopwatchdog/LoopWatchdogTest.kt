package app.aaps.kusi.safety.loopwatchdog

import app.aaps.core.data.model.GV
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.SourceSensor
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.insulin.ConcentrationHelper
import app.aaps.core.interfaces.notifications.AlarmSound
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.EffectiveProfile
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.pump.PumpRate
import app.aaps.core.interfaces.pump.PumpWithConcentration
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.kusi.safety.R
import app.aaps.shared.tests.AAPSLoggerTest
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

/**
 * The watchdog against mocked AAPS interfaces. Ported from the kusi 3.4.2.6 tests
 * (LocalAlertUtilsImplTest.checkLoopNotRunningAlert*, KeepAliveWorkerTest.checkLoopRunning*), with
 * time running: on 4.x the check runs on every new BG, before the loop has decided on it, so a
 * single check proves little. [bgEveryMinute] lets BG arrive and checks each reading, as the
 * BG trigger of the plugin does.
 */
class LoopWatchdogTest {

    private val preferences: Preferences = mock()
    private val config: Config = mock()
    private val loop: Loop = mock()
    private val activePlugin: ActivePlugin = mock()
    private val profileFunction: ProfileFunction = mock()
    private val persistenceLayer: PersistenceLayer = mock()
    private val ch: ConcentrationHelper = mock()
    private val dateUtil: DateUtil = mock()
    private val rh: ResourceHelper = mock()
    private val notificationManager: NotificationManager = mock()
    private val pump: PumpWithConcentration = mock()
    private val profile: EffectiveProfile = mock()

    private val start = 100_000_000L
    private var clock = start
    private fun mins(m: Int) = m * 60_000L
    private fun at(m: Int) = start + mins(m)
    private val threshold = mins(15)

    private lateinit var sut: LoopWatchdog

    @BeforeEach
    fun setUp() = runTest {
        whenever(dateUtil.now()).thenAnswer { clock }
        whenever(dateUtil.dateAndTimeString(any())).thenReturn("time")
        whenever(config.APS).thenReturn(true)
        whenever(preferences.get(LoopWatchdogBooleanKey.AlertLoopNotRunning)).thenReturn(true)
        whenever(preferences.get(LoopWatchdogIntKey.AlertsLoopNotRunningThreshold)).thenReturn(15)
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenReturn(0L)
        whenever(preferences.get(IntKey.ApsLoopInterval)).thenReturn(1)
        whenever(preferences.get(BooleanKey.NsClientCreateAnnouncementsFromErrors)).thenReturn(false)
        whenever(rh.gs(eq(R.string.kusi_loop_not_running_alert), any())).thenReturn("Loop not running")
        // a loop that is expected to run
        whenever(loop.isEnabled()).thenReturn(true)
        whenever(loop.runningMode()).thenReturn(RM.Mode.CLOSED_LOOP)
        whenever(profileFunction.getProfile()).thenReturn(profile)
        whenever(activePlugin.activePump).thenReturn(pump)
        whenever(pump.isInitialized()).thenReturn(true)
        val rate = PumpRate(0.8)
        whenever(pump.baseBasalRate).thenReturn(rate)
        whenever(ch.fromPump(rate)).thenReturn(0.8)
        sut = LoopWatchdog(AAPSLoggerTest(), preferences, config, loop, activePlugin, profileFunction, persistenceLayer, ch, dateUtil, rh, notificationManager)
    }

    private fun lastDecision(at: Long?) {
        whenever(loop.lastRun).thenReturn(at?.let { time -> Loop.LastRun().also { it.lastAPSRun = time } })
    }

    private suspend fun lastBg(at: Long?) {
        val gv = at?.let { GV(timestamp = it, raw = null, value = 100.0, trendArrow = TrendArrow.FLAT, noise = null, sourceSensor = SourceSensor.LIBRE_3) }
        whenever(persistenceLayer.getLastGlucoseValue()).thenReturn(gv)
    }

    /** A new reading at minute [minute], and the check it triggers. */
    private suspend fun bgAt(minute: Int) {
        clock = at(minute)
        lastBg(clock)
        sut.check()
    }

    /** A reading every minute from [from] to [to], each with its check (1-minute CGM). */
    private suspend fun bgEveryMinute(from: Int, to: Int) {
        for (m in from..to) bgAt(m)
    }

    /** The ticker checks from [from] to [to] while no reading arrives (CGM gap, phone awake). */
    private suspend fun ticksWithoutBg(from: Int, to: Int) {
        for (m in from..to) {
            clock = at(m)
            sut.check()
        }
    }

    /** The loop decides on the reading just checked, a few seconds after it arrived. */
    private fun loopDecidesNow() = lastDecision(clock + 5_000L)

    /** A reading every minute from [from] to [to], and the loop deciding on each, after its check. */
    private suspend fun loopDecidesOnEveryReading(from: Int, to: Int) {
        for (m in from..to) {
            bgAt(m)
            loopDecidesNow()
        }
    }

    private fun verifyRaised() =
        verify(notificationManager).post(eq(NotificationId.LOOP_NOT_RUNNING), eq("Loop not running"), any<NotificationLevel>(), any<Int>(), eq(AlarmSound.ALARM), any(), anyOrNull())

    private fun verifyNotRaised() =
        verify(notificationManager, never()).post(any(), any<String>(), any<NotificationLevel>(), any<Int>(), anyOrNull(), any(), anyOrNull())

    @Test
    fun `raises when BG keeps arriving for the threshold without a decision, and snoozes`() = runTest {
        lastDecision(at(0))

        // the first reading the loop did not handle came at minute 1
        bgEveryMinute(1, 15)
        verifyNotRaised()

        bgAt(16)
        verifyRaised()
        verify(preferences).put(LoopWatchdogLongKey.NextLoopNotRunningAlarm, at(16) + threshold)
    }

    @Test
    fun `the alarm text names the minutes since the last decision`() = runTest {
        lastDecision(at(0))

        bgEveryMinute(1, 16)

        verify(rh).gs(R.string.kusi_loop_not_running_alert, 16)
    }

    @Test
    fun `a 5-minute CGM with the loop stuck raises one threshold after the first reading it did not handle`() = runTest {
        lastDecision(at(0))

        // phone asleep between readings: only the BG trigger checks
        for (m in listOf(5, 10, 15)) bgAt(m)
        verifyNotRaised()

        bgAt(20)
        verifyRaised()
    }

    @Test
    fun `dismisses when the loop runs`() = runTest {
        lastDecision(at(-1))
        lastBg(at(0))

        sut.check()

        verifyNotRaised()
        verify(notificationManager).dismiss(NotificationId.LOOP_NOT_RUNNING)
        verify(preferences, never()).put(eq(LoopWatchdogLongKey.NextLoopNotRunningAlarm), any())
    }

    @Test
    fun `a loop deciding on every reading never raises`() = runTest {
        lastDecision(at(0))

        loopDecidesOnEveryReading(1, 120)

        verifyNotRaised()
    }

    // ---- BG back after a CGM gap: the check runs on the new reading, before the loop decides on it ----

    @Test
    fun `BG back after a 20-minute gap does not raise before the loop decides`() = runTest {
        lastDecision(at(0))
        lastBg(at(0) - 10_000L)

        // phone awake: the ticker checks through the gap
        ticksWithoutBg(1, 19)
        bgAt(20)
        verifyNotRaised()

        loopDecidesNow()
        loopDecidesOnEveryReading(21, 60)
        verifyNotRaised()
    }

    @Test
    fun `BG back after a 65-minute gap does not raise before the loop decides, phone awake or asleep`() = runTest {
        // awake: the ticker checks through the gap
        lastDecision(at(0))
        lastBg(at(0) - 10_000L)
        ticksWithoutBg(1, 64)
        bgAt(65)
        verifyNotRaised()
        loopDecidesNow()

        // asleep: no check at all during the next gap
        bgAt(130)
        verifyNotRaised()
    }

    @Test
    fun `BG back after a gap but still no decision raises one threshold after BG came back`() = runTest {
        lastDecision(at(0))
        lastBg(at(0) - 10_000L)
        ticksWithoutBg(1, 19)

        bgEveryMinute(20, 34)
        verifyNotRaised()

        bgAt(35)
        verifyRaised()
        // the text counts from the last decision
        verify(rh).gs(R.string.kusi_loop_not_running_alert, 35)
    }

    @Test
    fun `loop interval 10 with a 5-minute CGM and one missed reading does not raise`() = runTest {
        whenever(preferences.get(IntKey.ApsLoopInterval)).thenReturn(10)
        // effective threshold max(15, 10 + 5) = 15
        lastDecision(at(0))

        // asleep: minute 5 is a reading the loop leaves out (interval 10), minute 10 is missed;
        // the reading at minute 15 comes 15 minutes after the decision
        bgAt(5)
        bgAt(15)
        verifyNotRaised()

        // awake: the ticker checks in between; minute 20 left out, minute 25 missed
        lastDecision(at(15))
        bgAt(20)
        ticksWithoutBg(21, 29)
        bgAt(30)
        verifyNotRaised()
    }

    @Test
    fun `a reading the loop left out on purpose and a long gap after it do not raise`() = runTest {
        whenever(preferences.get(IntKey.ApsLoopInterval)).thenReturn(10)
        lastDecision(at(0))

        // minute 5 is left out (interval 10); then no reading and no check until minute 25
        bgAt(5)
        bgAt(25)

        verifyNotRaised()
    }

    @Test
    fun `a new decision starts the count again`() = runTest {
        lastDecision(at(0))
        bgEveryMinute(1, 10)
        loopDecidesNow()

        bgEveryMinute(11, 25)
        verifyNotRaised()

        bgAt(26)
        verifyRaised()
    }

    // ---- snooze and switches ----

    @Test
    fun `stays silent while snoozed`() = runTest {
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenReturn(at(21))
        lastDecision(at(0))

        bgEveryMinute(1, 20)

        verifyNotRaised()
    }

    @Test
    fun `a snooze further away than one threshold is shortened`() = runTest {
        // the threshold was lowered, or the clock was set back
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenReturn(at(120))
        lastDecision(at(-1))
        lastBg(at(0))

        sut.check()

        verify(preferences).put(LoopWatchdogLongKey.NextLoopNotRunningAlarm, at(0) + threshold)
    }

    @Test
    fun `no alarm when the alert is switched off`() = runTest {
        whenever(preferences.get(LoopWatchdogBooleanKey.AlertLoopNotRunning)).thenReturn(false)
        lastDecision(at(0))

        bgEveryMinute(1, 30)

        verifyNotRaised()
        verify(notificationManager, times(30)).dismiss(NotificationId.LOOP_NOT_RUNNING)
    }

    @Test
    fun `does nothing without APS`() = runTest {
        whenever(config.APS).thenReturn(false)

        sut.check()

        verifyNoInteractions(notificationManager, loop, persistenceLayer)
    }

    @Test
    fun `no alarm without fresh BG - that is the missed readings alarm`() = runTest {
        lastDecision(at(0))
        lastBg(at(1))
        ticksWithoutBg(1, 60)
        lastBg(null)
        ticksWithoutBg(61, 90)

        verifyNotRaised()
    }

    @Test
    fun `no alarm while the loop is suspended, disconnected or disabled`() = runTest {
        lastDecision(at(-120))

        val modes = listOf(RM.Mode.SUSPENDED_BY_USER, RM.Mode.DISCONNECTED_PUMP, RM.Mode.DISABLED_LOOP, RM.Mode.SUSPENDED_BY_PUMP, RM.Mode.SUPER_BOLUS)
        for ((i, mode) in modes.withIndex()) {
            whenever(loop.runningMode()).thenReturn(mode)
            bgEveryMinute(i * 30 + 1, i * 30 + 30)
        }

        verifyNotRaised()
    }

    @Test
    fun `open loop and LGS count as running`() = runTest {
        lastDecision(at(0))
        whenever(loop.runningMode()).thenReturn(RM.Mode.OPEN_LOOP)
        bgEveryMinute(1, 16)
        verifyRaised()

        whenever(loop.runningMode()).thenReturn(RM.Mode.CLOSED_LOOP_LGS)
        bgEveryMinute(17, 17)
        verify(notificationManager, times(2)).post(eq(NotificationId.LOOP_NOT_RUNNING), any<String>(), any<NotificationLevel>(), any<Int>(), anyOrNull(), any(), anyOrNull())
    }

    @Test
    fun `no alarm when the pump is not initialized or has no basal rate`() = runTest {
        lastDecision(at(-120))

        // Pump driver not ready (e.g. after a restart)
        whenever(pump.isInitialized()).thenReturn(false)
        bgEveryMinute(1, 30)
        // Dash pod change: no active pod -> no basal program -> baseBasalRate 0.0
        whenever(pump.isInitialized()).thenReturn(true)
        val zero = PumpRate(0.0)
        whenever(pump.baseBasalRate).thenReturn(zero)
        whenever(ch.fromPump(zero)).thenReturn(0.0)
        bgEveryMinute(31, 60)

        verifyNotRaised()
    }

    @Test
    fun `no alarm without a profile or with the loop plugin disabled`() = runTest {
        lastDecision(at(-120))

        whenever(profileFunction.getProfile()).thenReturn(null)
        bgEveryMinute(1, 30)
        whenever(profileFunction.getProfile()).thenReturn(profile)
        whenever(loop.isEnabled()).thenReturn(false)
        bgEveryMinute(31, 60)

        verifyNotRaised()
    }

    @Test
    fun `does not fire right after resume from suspend`() = runTest {
        lastDecision(at(-120))

        // suspended up to minute 10
        whenever(loop.runningMode()).thenReturn(RM.Mode.SUSPENDED_BY_USER)
        bgEveryMinute(1, 10)
        // resumed, still no decision: 14 minutes after the last inactive check, inside the grace
        whenever(loop.runningMode()).thenReturn(RM.Mode.CLOSED_LOOP)
        bgEveryMinute(11, 24)
        verifyNotRaised()

        // one more minute without a decision: now it is an alarm
        bgAt(25)
        verifyRaised()
    }

    @Test
    fun `does not fire within the startup grace, fires after it`() = runTest {
        sut.onStart()
        // onStart pre-snoozes for 5 minutes when no snooze is pending
        verify(preferences).put(LoopWatchdogLongKey.NextLoopNotRunningAlarm, at(5))
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenReturn(at(5))
        lastDecision(null)

        bgEveryMinute(0, 14)
        verifyNotRaised()

        bgAt(15)
        verifyRaised()
    }

    @Test
    fun `onStart keeps a pending snooze`() {
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenReturn(at(10))

        sut.onStart()

        verify(preferences, never()).put(eq(LoopWatchdogLongKey.NextLoopNotRunningAlarm), any())
    }

    @Test
    fun `a loop interval of 10 minutes lifts a threshold of 10 to 15`() = runTest {
        whenever(preferences.get(LoopWatchdogIntKey.AlertsLoopNotRunningThreshold)).thenReturn(10)
        whenever(preferences.get(IntKey.ApsLoopInterval)).thenReturn(10)
        lastDecision(at(0))

        // 10 minutes of BG without a decision would be enough for the setting alone
        bgEveryMinute(1, 15)
        verifyNotRaised()

        bgAt(16)
        verifyRaised()
    }

    @Test
    fun `writes a Nightscout announcement only when that option is on`() = runTest {
        lastDecision(at(0))

        bgEveryMinute(1, 16)
        verifyRaised()
        verify(persistenceLayer, never()).insertPumpTherapyEventIfNewByTimestamp(any(), any(), any(), any(), anyOrNull(), any())

        // the snooze is not kept by the mock, so the next reading raises again
        whenever(preferences.get(BooleanKey.NsClientCreateAnnouncementsFromErrors)).thenReturn(true)
        bgAt(17)
        verify(persistenceLayer).insertPumpTherapyEventIfNewByTimestamp(any(), eq(at(17)), any(), any(), eq("Loop not running"), any())
    }

    @Test
    fun `two checks at the same moment raise the alarm once`() = runTest {
        // The snooze as a real value, so a pass sees what an earlier pass wrote
        var snooze = 0L
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenAnswer { snooze }
        doAnswer { snooze = it.getArgument(1); Unit }.whenever(preferences).put(eq(LoopWatchdogLongKey.NextLoopNotRunningAlarm), any<Long>())
        lastDecision(at(0))
        bgEveryMinute(1, 15)
        verifyNotRaised()

        // The first pass waits at the BG read until the second one has been started (new BG and ticker together)
        clock = at(16)
        val gate = CompletableDeferred<Unit>()
        val gv = GV(timestamp = at(16), raw = null, value = 100.0, trendArrow = TrendArrow.FLAT, noise = null, sourceSensor = SourceSensor.LIBRE_3)
        whenever(persistenceLayer.getLastGlucoseValue()).doSuspendableAnswer { gate.await(); gv }

        val first = launch { sut.check() }
        val second = launch { sut.check() }
        runCurrent()
        gate.complete(Unit)
        first.join()
        second.join()

        verify(notificationManager, times(1)).post(eq(NotificationId.LOOP_NOT_RUNNING), any<String>(), any<NotificationLevel>(), any<Int>(), anyOrNull(), any(), anyOrNull())
        assertThat(snooze).isEqualTo(at(16) + threshold)
    }

    @Test
    fun `the stored key names are those of the kusi 3_4 build`() {
        assertThat(LoopWatchdogBooleanKey.AlertLoopNotRunning.key).isEqualTo("enable_loop_not_running_alert")
        assertThat(LoopWatchdogBooleanKey.AlertLoopNotRunning.defaultValue).isTrue()
        assertThat(LoopWatchdogIntKey.AlertsLoopNotRunningThreshold.key).isEqualTo("loop_not_running_threshold")
        assertThat(LoopWatchdogIntKey.AlertsLoopNotRunningThreshold.defaultValue).isEqualTo(15)
        assertThat(LoopWatchdogIntKey.AlertsLoopNotRunningThreshold.min).isEqualTo(10)
        assertThat(LoopWatchdogIntKey.AlertsLoopNotRunningThreshold.max).isEqualTo(180)
        assertThat(LoopWatchdogLongKey.NextLoopNotRunningAlarm.exportable).isFalse()
    }
}
