package app.aaps.kusi.safety.loopwatchdog

import app.aaps.core.data.model.GV
import app.aaps.core.data.model.SourceSensor
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.shared.tests.AAPSLoggerTest
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.timeout
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import kotlin.time.Duration.Companion.minutes

/** The triggers of the watchdog: every new BG runs a check, and a stop ends them. */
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
    fun `the ticker runs every minute, for a 1-minute loop`() {
        assertThat(KusiLoopWatchdogPlugin.TICK).isEqualTo(1.minutes)
    }
}
