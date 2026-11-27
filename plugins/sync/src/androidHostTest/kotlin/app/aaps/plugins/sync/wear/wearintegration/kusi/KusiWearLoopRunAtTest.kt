package app.aaps.plugins.sync.wear.wearintegration.kusi

import app.aaps.core.interfaces.aps.Loop
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/** Port of the 3.4.2.6 kusi WearLastLoopRunAtTest, plus a guard of the one hook in DataHandlerMobile.sendStatus. */
class KusiWearLoopRunAtTest {

    private fun noClientTime(): Long = error("a master must not read the device status")

    @Test
    fun apsUsesLastApsRunEvenWithoutTempBasalEnact() {
        val run = Loop.LastRun().apply {
            lastAPSRun = 1_000_000L
            lastTBREnact = 0L // "no change needed": the stock openApsStatus would be -1
        }
        assertThat(KusiWearLoopRunAt.of(isAps = true, lastRun = run, clientOpenApsTimestamp = ::noClientTime)).isEqualTo(1_000_000L)
    }

    @Test
    fun apsUsesLastApsRunNotTheOlderEnact() {
        val run = Loop.LastRun().apply {
            lastAPSRun = 2_000_000L
            lastTBREnact = 1_500_000L
        }
        assertThat(KusiWearLoopRunAt.of(isAps = true, lastRun = run, clientOpenApsTimestamp = ::noClientTime)).isEqualTo(2_000_000L)
    }

    @Test
    fun apsWithoutRunSinceStartIsZero() {
        assertThat(KusiWearLoopRunAt.of(isAps = true, lastRun = null) { 5L }).isEqualTo(0L)
        assertThat(KusiWearLoopRunAt.of(isAps = true, lastRun = Loop.LastRun().apply { lastAPSRun = 0L }) { 5L }).isEqualTo(0L)
    }

    @Test
    fun clientUsesDeviceStatusSuggestedTime() {
        assertThat(KusiWearLoopRunAt.of(isAps = false, lastRun = null) { 3_000_000L }).isEqualTo(3_000_000L)
        // ProcessedDeviceStatusData.openApsTimestamp is -1 without a suggestion
        assertThat(KusiWearLoopRunAt.of(isAps = false, lastRun = null) { -1L }).isEqualTo(0L)
    }

    @Test
    fun clientIgnoresItsOwnLastRun() {
        // a client never runs the loop itself; a LastRun object there must not replace the master's time
        val run = Loop.LastRun().apply { lastAPSRun = 9_000_000L }
        assertThat(KusiWearLoopRunAt.of(isAps = false, lastRun = run) { 3_000_000L }).isEqualTo(3_000_000L)
    }

    @Test
    fun `the status builder fills lastLoopRunAt through the kusi helper`() {
        // source scan (the test runs with the module directory as working directory): the one marked hook is there
        val source = File("src/androidMain/kotlin/app/aaps/plugins/sync/wear/wearintegration/DataHandlerMobile.kt").readText()
        assertThat(source).contains(
            "lastLoopRunAt = KusiWearLoopRunAt.of(config.APS, loop.lastRun) { processedDeviceStatusData.openApsTimestamp } // KUSI: wear loop run time"
        )
    }
}
