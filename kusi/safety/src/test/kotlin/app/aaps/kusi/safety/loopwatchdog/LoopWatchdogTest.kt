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
 * (LocalAlertUtilsImplTest.checkLoopNotRunningAlert*, KeepAliveWorkerTest.checkLoopRunning*).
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

    private val now = 100_000_000L
    private fun mins(m: Int) = m * 60_000L
    private val threshold = mins(15)

    private lateinit var sut: LoopWatchdog

    @BeforeEach
    fun setUp() = runTest {
        whenever(dateUtil.now()).thenReturn(now)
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

    private fun verifyRaised() =
        verify(notificationManager).post(eq(NotificationId.LOOP_NOT_RUNNING), eq("Loop not running"), any<NotificationLevel>(), any<Int>(), eq(AlarmSound.ALARM), any(), anyOrNull())

    private fun verifyNotRaised() =
        verify(notificationManager, never()).post(any(), any<String>(), any<NotificationLevel>(), any<Int>(), anyOrNull(), any(), anyOrNull())

    @Test
    fun `raises the alarm and snoozes for the threshold`() = runTest {
        lastDecision(now - mins(20))
        lastBg(now - mins(1))

        sut.check()

        verifyRaised()
        verify(preferences).put(LoopWatchdogLongKey.NextLoopNotRunningAlarm, now + threshold)
        verify(notificationManager, never()).dismiss(NotificationId.LOOP_NOT_RUNNING)
    }

    @Test
    fun `the alarm text names the minutes without a decision`() = runTest {
        lastDecision(now - mins(20))
        lastBg(now - mins(1))

        sut.check()

        verify(rh).gs(R.string.kusi_loop_not_running_alert, 20)
    }

    @Test
    fun `dismisses when the loop runs`() = runTest {
        lastDecision(now - mins(1))
        lastBg(now)

        sut.check()

        verifyNotRaised()
        verify(notificationManager).dismiss(NotificationId.LOOP_NOT_RUNNING)
        verify(preferences, never()).put(eq(LoopWatchdogLongKey.NextLoopNotRunningAlarm), any())
    }

    @Test
    fun `stays silent while snoozed`() = runTest {
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenReturn(now + mins(5))
        lastDecision(now - mins(20))
        lastBg(now - mins(1))

        sut.check()

        verifyNotRaised()
    }

    @Test
    fun `a snooze further away than one threshold is shortened`() = runTest {
        // the threshold was lowered, or the clock was set back
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenReturn(now + mins(120))
        lastDecision(now - mins(1))
        lastBg(now)

        sut.check()

        verify(preferences).put(LoopWatchdogLongKey.NextLoopNotRunningAlarm, now + threshold)
    }

    @Test
    fun `no alarm when the alert is switched off`() = runTest {
        whenever(preferences.get(LoopWatchdogBooleanKey.AlertLoopNotRunning)).thenReturn(false)
        lastDecision(now - mins(20))
        lastBg(now - mins(1))

        sut.check()

        verifyNotRaised()
        verify(notificationManager).dismiss(NotificationId.LOOP_NOT_RUNNING)
    }

    @Test
    fun `does nothing without APS`() = runTest {
        whenever(config.APS).thenReturn(false)

        sut.check()

        verifyNoInteractions(notificationManager, loop, persistenceLayer)
    }

    @Test
    fun `no alarm without fresh BG - that is the missed readings alarm`() = runTest {
        lastDecision(now - mins(20))
        lastBg(now - mins(10))
        sut.check()
        lastBg(null)
        sut.check()

        verifyNotRaised()
        verify(notificationManager, never()).dismiss(NotificationId.LOOP_NOT_RUNNING)
    }

    @Test
    fun `no alarm while the loop is suspended, disconnected or disabled`() = runTest {
        lastDecision(now - mins(120))
        lastBg(now - mins(1))

        for (mode in listOf(RM.Mode.SUSPENDED_BY_USER, RM.Mode.DISCONNECTED_PUMP, RM.Mode.DISABLED_LOOP, RM.Mode.SUSPENDED_BY_PUMP, RM.Mode.SUPER_BOLUS)) {
            whenever(loop.runningMode()).thenReturn(mode)
            sut.check()
        }

        verifyNotRaised()
    }

    @Test
    fun `open loop and LGS count as running`() = runTest {
        lastDecision(now - mins(20))
        lastBg(now - mins(1))
        whenever(loop.runningMode()).thenReturn(RM.Mode.OPEN_LOOP)

        sut.check()

        verifyRaised()
    }

    @Test
    fun `no alarm when the pump is not initialized or has no basal rate`() = runTest {
        lastDecision(now - mins(120))
        lastBg(now - mins(1))

        // Pump driver not ready (e.g. after a restart)
        whenever(pump.isInitialized()).thenReturn(false)
        sut.check()
        // Dash pod change: no active pod -> no basal program -> baseBasalRate 0.0
        whenever(pump.isInitialized()).thenReturn(true)
        val zero = PumpRate(0.0)
        whenever(pump.baseBasalRate).thenReturn(zero)
        whenever(ch.fromPump(zero)).thenReturn(0.0)
        sut.check()

        verifyNotRaised()
    }

    @Test
    fun `no alarm without a profile or with the loop plugin disabled`() = runTest {
        lastDecision(now - mins(120))
        lastBg(now - mins(1))

        whenever(profileFunction.getProfile()).thenReturn(null)
        sut.check()
        whenever(profileFunction.getProfile()).thenReturn(profile)
        whenever(loop.isEnabled()).thenReturn(false)
        sut.check()

        verifyNotRaised()
    }

    @Test
    fun `does not fire right after resume from suspend`() = runTest {
        lastDecision(now - mins(120))
        lastBg(now - mins(1))

        // suspended: seen inactive now
        whenever(loop.runningMode()).thenReturn(RM.Mode.SUSPENDED_BY_USER)
        sut.check()
        // resumed 14 minutes later, still no decision: inside the grace period
        whenever(loop.runningMode()).thenReturn(RM.Mode.CLOSED_LOOP)
        whenever(dateUtil.now()).thenReturn(now + mins(14))
        lastBg(now + mins(14))
        sut.check()
        verifyNotRaised()

        // one more minute without a decision: now it is an alarm
        whenever(dateUtil.now()).thenReturn(now + mins(15))
        lastBg(now + mins(15))
        sut.check()
        verifyRaised()
    }

    @Test
    fun `does not fire within the startup grace, fires after it`() = runTest {
        sut.onStart()
        // onStart pre-snoozes for 5 minutes when no snooze is pending
        verify(preferences).put(LoopWatchdogLongKey.NextLoopNotRunningAlarm, now + mins(5))
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenReturn(now + mins(5))
        lastDecision(null)

        whenever(dateUtil.now()).thenReturn(now + mins(14))
        lastBg(now + mins(14))
        sut.check()
        verifyNotRaised()

        whenever(dateUtil.now()).thenReturn(now + mins(15))
        lastBg(now + mins(15))
        sut.check()
        verifyRaised()
    }

    @Test
    fun `onStart keeps a pending snooze`() {
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenReturn(now + mins(10))

        sut.onStart()

        verify(preferences, never()).put(eq(LoopWatchdogLongKey.NextLoopNotRunningAlarm), any())
    }

    @Test
    fun `a loop interval of 10 minutes lifts a threshold of 10 to 15`() = runTest {
        whenever(preferences.get(LoopWatchdogIntKey.AlertsLoopNotRunningThreshold)).thenReturn(10)
        whenever(preferences.get(IntKey.ApsLoopInterval)).thenReturn(10)
        lastBg(now)

        lastDecision(now - mins(11))
        sut.check()
        verifyNotRaised()

        lastDecision(now - mins(15))
        sut.check()
        verifyRaised()
    }

    @Test
    fun `writes a Nightscout announcement only when that option is on`() = runTest {
        lastDecision(now - mins(20))
        lastBg(now - mins(1))

        sut.check()
        verify(persistenceLayer, never()).insertPumpTherapyEventIfNewByTimestamp(any(), any(), any(), any(), anyOrNull(), any())

        whenever(preferences.get(BooleanKey.NsClientCreateAnnouncementsFromErrors)).thenReturn(true)
        sut.check()
        verify(persistenceLayer).insertPumpTherapyEventIfNewByTimestamp(any(), eq(now), any(), any(), eq("Loop not running"), any())
    }

    @Test
    fun `two checks at the same moment raise the alarm once`() = runTest {
        // The snooze as a real value, so a pass sees what an earlier pass wrote
        var snooze = 0L
        whenever(preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)).thenAnswer { snooze }
        doAnswer { snooze = it.getArgument(1); Unit }.whenever(preferences).put(eq(LoopWatchdogLongKey.NextLoopNotRunningAlarm), any<Long>())
        lastDecision(now - mins(20))
        // The first pass waits at the BG read until the second one has been started (new BG and ticker together)
        val gate = CompletableDeferred<Unit>()
        val gv = GV(timestamp = now - mins(1), raw = null, value = 100.0, trendArrow = TrendArrow.FLAT, noise = null, sourceSensor = SourceSensor.LIBRE_3)
        whenever(persistenceLayer.getLastGlucoseValue()).doSuspendableAnswer { gate.await(); gv }

        val first = launch { sut.check() }
        val second = launch { sut.check() }
        runCurrent()
        gate.complete(Unit)
        first.join()
        second.join()

        verify(notificationManager, times(1)).post(eq(NotificationId.LOOP_NOT_RUNNING), any<String>(), any<NotificationLevel>(), any<Int>(), anyOrNull(), any(), anyOrNull())
        assertThat(snooze).isEqualTo(now + threshold)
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
