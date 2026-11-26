package app.aaps.plugins.sync.kusi

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Kusi: the hooks of [NsSocketWakeLock] in NSClientV3Service. The service needs a running Android
 * service to test; this reads its source, so a merge that brings back the permanent lock or drops a
 * socket wrap fails here and not only in the battery statistics.
 */
class NsWakeLockHookTest {

    private val source
        get() = File("src/androidMain/kotlin/app/aaps/plugins/sync/nsclientV3/services/NSClientV3Service.kt").readText()

    @Test
    fun `the service no longer takes an untimed lock itself`() {
        val code = source.lineSequence().map { it.substringBefore("//") }.joinToString("\n")

        assertThat(code).doesNotContain("wakeLock?.acquire()")
        assertThat(code).doesNotContain("wakeLock!!.acquire()")
        assertThat(code).contains("NsSocketWakeLock(wakeLock, permanent = config.AAPSCLIENT).also { it.start() }")
    }

    @Test
    fun `both sockets are wrapped`() {
        assertThat(source).contains("nsSocketFactory.create(urlStorage)?.let { kusiWakeLock.wakeful(it) }")
        assertThat(source).contains("nsSocketFactory.create(urlAlarm)?.let { kusiWakeLock.wakeful(it) }")
        assertThat(Regex("""nsSocketFactory\.create\(""").findAll(source).count()).isEqualTo(2)
    }

    @Test
    fun `the lock is still released when the service ends`() {
        assertThat(source).contains("if (wakeLock?.isHeld == true) wakeLock?.release()")
    }
}
