package app.aaps.kusi.safety.loopwatchdog

import app.aaps.core.data.model.GV
import app.aaps.core.data.model.SourceSensor
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.plugin.EnforcedState
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.shared.tests.AAPSLoggerTest
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.timeout
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** The triggers of the watchdog: every new BG and a 1-minute ticker run a check, and a stop ends them. */
class KusiLoopWatchdogPluginTest {

    private val preferences: Preferences = mock()
    private val config: Config = mock()
    private val persistenceLayer: PersistenceLayer = mock()
    private val loopWatchdog: LoopWatchdog = mock()
    private val rh: ResourceHelper = mock()
    private val notificationManager: NotificationManager = mock()
    private val glucoseChanges = MutableSharedFlow<List<GV>>()

    private fun plugin() = KusiLoopWatchdogPlugin(AAPSLoggerTest(), rh, preferences, notificationManager, config, persistenceLayer, loopWatchdog)

    private val gv = GV(timestamp = 1_000L, raw = null, value = 100.0, trendArrow = TrendArrow.FLAT, noise = null, sourceSensor = SourceSensor.LIBRE_3)

    @Test
    fun `a new BG runs a check`(): Unit = runBlocking {
        whenever(config.APS).thenReturn(true)
        whenever(persistenceLayer.observeChanges(GV::class)).thenReturn(glucoseChanges)
        val sut = plugin()

        sut.onStart()
        verify(loopWatchdog).onStart()
        withTimeout(5_000) { glucoseChanges.subscriptionCount.first { it > 0 } }
        glucoseChanges.emit(listOf(gv))

        verify(loopWatchdog, timeout(5_000)).check()
        sut.onStop()
    }

    @Test
    // Unit spelled out: the block ends in an Int, and JUnit skips a test method that returns a value
    fun `stop ends the BG trigger`(): Unit = runBlocking {
        whenever(config.APS).thenReturn(true)
        whenever(persistenceLayer.observeChanges(GV::class)).thenReturn(glucoseChanges)
        val sut = plugin()
        sut.onStart()
        withTimeout(5_000) { glucoseChanges.subscriptionCount.first { it > 0 } }

        sut.onStop()

        withTimeout(5_000) { glucoseChanges.subscriptionCount.first { it == 0 } }
    }

    @Test
    fun `nothing runs without APS`(): Unit = runBlocking {
        whenever(config.APS).thenReturn(false)

        plugin().onStart()

        verifyNoInteractions(loopWatchdog, persistenceLayer)
    }

    @Test
    fun `on in an APS build, off and not listed in any other, whatever is stored`() {
        whenever(config.APS).thenReturn(true)
        val aps = plugin()
        assertThat(aps.enforcedState()).isEqualTo(EnforcedState.Enabled)
        assertThat(aps.isEnabled()).isTrue()
        assertThat(aps.showInList()).isTrue()

        // client or pump control: the settings are hidden there, so an enabled plugin would only show an empty card
        whenever(config.APS).thenReturn(false)
        val other = plugin()
        assertThat(other.enforcedState()).isEqualTo(EnforcedState.Disabled)
        assertThat(other.isEnabled()).isFalse()
        assertThat(other.showInList()).isFalse()
        assertThat(LoopWatchdogBooleanKey.AlertLoopNotRunning.showInNsClientMode).isFalse()
        assertThat(LoopWatchdogBooleanKey.AlertLoopNotRunning.showInPumpControlMode).isFalse()
        assertThat(LoopWatchdogIntKey.AlertsLoopNotRunningThreshold.showInNsClientMode).isFalse()
        assertThat(LoopWatchdogIntKey.AlertsLoopNotRunningThreshold.showInPumpControlMode).isFalse()
    }

    @Test
    fun `the ticker runs every minute, for a 1-minute loop`() {
        assertThat(KusiLoopWatchdogPlugin.TICK).isEqualTo(1.minutes)
    }

    /** The plugin with its triggers on the test scheduler, so the ticker runs in virtual time. */
    private fun TestScope.pluginOnTestTime(): KusiLoopWatchdogPlugin =
        plugin().also { it.scopeFactory = { CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)) } }

    @Test
    fun `the ticker checks once a minute between readings`() = runTest {
        whenever(config.APS).thenReturn(true)
        whenever(persistenceLayer.observeChanges(GV::class)).thenReturn(glucoseChanges)
        var checks = 0
        whenever(loopWatchdog.check()).doSuspendableAnswer { checks++; Unit }
        val sut = pluginOnTestTime()

        sut.onStart()
        advanceTimeBy(1.minutes - 1.milliseconds)
        runCurrent()
        assertThat(checks).isEqualTo(0)

        advanceTimeBy(1.milliseconds)
        runCurrent()
        assertThat(checks).isEqualTo(1)

        advanceTimeBy(9.minutes)
        runCurrent()
        assertThat(checks).isEqualTo(10)

        // stopped: no more ticks
        sut.onStop()
        advanceTimeBy(10.minutes)
        runCurrent()
        assertThat(checks).isEqualTo(10)
    }

    @Test
    fun `a check that throws does not stop the ticker`() = runTest {
        whenever(config.APS).thenReturn(true)
        whenever(persistenceLayer.observeChanges(GV::class)).thenReturn(glucoseChanges)
        var checks = 0
        whenever(loopWatchdog.check()).doSuspendableAnswer {
            checks++
            if (checks == 2) throw IllegalStateException("one failed pass")
        }
        val sut = pluginOnTestTime()

        sut.onStart()
        advanceTimeBy(5.minutes)
        runCurrent()

        assertThat(checks).isEqualTo(5)
        sut.onStop()
    }

    @Test
    fun `a check that throws does not stop the BG trigger`() = runTest {
        whenever(config.APS).thenReturn(true)
        whenever(persistenceLayer.observeChanges(GV::class)).thenReturn(glucoseChanges)
        var checks = 0
        whenever(loopWatchdog.check()).doSuspendableAnswer {
            checks++
            if (checks == 1) throw IllegalStateException("one failed pass")
        }
        val sut = pluginOnTestTime()

        sut.onStart()
        runCurrent()
        glucoseChanges.emit(listOf(gv))
        runCurrent()
        glucoseChanges.emit(listOf(gv))
        runCurrent()

        assertThat(checks).isEqualTo(2)
        sut.onStop()
    }
}
