package app.aaps.plugins.sync.kusi

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Kusi: the xDrip+ status line is broadcast only when it changed, or after the 5 min heartbeat. Ported
 * from the `shouldSend` and `reset` tests of the kusi 3.4 StatusLineThrottleTest, plus the hooks in
 * XdripPlugin.
 */
class StatusLineDedupTest {

    private val t0 = 1_764_000_000_000L

    @Test
    fun `the first line is always sent`() {
        assertThat(StatusLineDedup().shouldSend("0.52U 12g", t0)).isTrue()
        assertThat(StatusLineDedup().shouldSend("", t0)).isTrue()
    }

    @Test
    fun `an unchanged line is skipped, a changed one is sent at once`() {
        val sut = StatusLineDedup()
        assertThat(sut.shouldSend("0.52U 12g", t0)).isTrue()
        assertThat(sut.shouldSend("0.52U 12g", t0 + 60_000)).isFalse()
        assertThat(sut.shouldSend("0.51U 12g", t0 + 61_000)).isTrue()
        assertThat(sut.shouldSend("0.51U 12g", t0 + 62_000)).isFalse()
    }

    @Test
    fun `an unchanged line is sent again after 5 minutes`() {
        val sut = StatusLineDedup()
        assertThat(sut.shouldSend("0.00U 0g", t0)).isTrue()
        assertThat(sut.shouldSend("0.00U 0g", t0 + StatusLineDedup.HEARTBEAT_MS - 1)).isFalse()
        assertThat(sut.shouldSend("0.00U 0g", t0 + StatusLineDedup.HEARTBEAT_MS)).isTrue()
        // the heartbeat counts from the last broadcast
        assertThat(sut.shouldSend("0.00U 0g", t0 + StatusLineDedup.HEARTBEAT_MS + 60_000)).isFalse()
    }

    @Test
    fun `a clock set back sends at once`() {
        val sut = StatusLineDedup()
        assertThat(sut.shouldSend("x", t0)).isTrue()
        assertThat(sut.shouldSend("x", t0 - 1)).isTrue()
    }

    @Test
    fun `after a reset the same line is sent again`() {
        val sut = StatusLineDedup()
        assertThat(sut.shouldSend("x", t0)).isTrue()
        sut.reset()
        assertThat(sut.shouldSend("x", t0 + 1_000)).isTrue()
    }

    @Test
    fun `XdripPlugin asks before every status line broadcast and forgets the last line when sending is off`() {
        val source = File("src/androidMain/kotlin/app/aaps/plugins/sync/xdrip/XdripPlugin.kt").readText()
        val send = source.substringAfter("private fun sendStatusLine() {").substringBefore("private fun executeLoop")

        assertThat(send).contains("if (!kusiStatusLineDedup.shouldSend(status, dateUtil.now())) return // KUSI: xdrip-status-dedup")
        assertThat(send.indexOf("kusiStatusLineDedup.shouldSend")).isLessThan(send.indexOf("ACTION_NEW_EXTERNAL_STATUSLINE"))
        assertThat(send).contains("} else kusiStatusLineDedup.reset() // KUSI: xdrip-status-dedup")
        // the only status line broadcast of the plugin is the one behind the check
        assertThat(Regex("ACTION_NEW_EXTERNAL_STATUSLINE").findAll(source).count()).isEqualTo(1)
        assertThat(source.substringAfter("override suspend fun onStop()").substringBefore("private fun addLog")).contains("kusiStatusLineDedup.reset()")
    }
}
