package app.aaps.plugins.constraints.signatureVerifier.kusi

import android.content.Context
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.plugins.constraints.signatureVerifier.SignatureVerifierPlugin
import app.aaps.shared.tests.TestBase
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Mock
import java.io.File

/**
 * KUSI: tests for the revoked certs parser of upstream 0782bf4d0e (ported in track upstream-fixes), which came
 * without one.
 *
 * Before that fix one bad line in a downloaded `revoked_certs.txt` threw out of a plain HandlerThread at every start,
 * a crash loop. The parser is private, and giving it a seam would change upstream code, so this test reaches it by
 * reflection. A rename upstream makes it fail with NoSuchMethodException, not pass silently.
 *
 * Not covered here: that a download with no usable line is not saved (`downloadAndSaveRevokedCerts`), which needs the
 * network. This test only shows that such a page parses to the empty list that the check looks for.
 */
class KusiRevokedCertsParserTest : TestBase() {

    @Mock lateinit var rh: ResourceHelper
    @Mock lateinit var preferences: Preferences
    @Mock lateinit var context: Context
    @Mock lateinit var notificationManager: NotificationManager

    private fun parse(text: String?): List<ByteArray> {
        val plugin = SignatureVerifierPlugin(aapsLogger, rh, preferences, context, notificationManager)
        val parser = SignatureVerifierPlugin::class.java.getDeclaredMethod("parseRevokedCertsFile", String::class.java)
        parser.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        return parser.invoke(plugin, text) as List<ByteArray>
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun `a hash written with colons or spaces is read`() {
        val parsed = parse("51:6D:12:67\nAB CD EF\n")

        assertThat(parsed).hasSize(2)
        assertThat(parsed[0]).isEqualTo(bytes(0x51, 0x6D, 0x12, 0x67))
        assertThat(parsed[1]).isEqualTo(bytes(0xAB, 0xCD, 0xEF))
    }

    @Test
    fun `comments, empty lines and lines of spaces are skipped`() {
        val parsed = parse("#Leaked\n\n   \n# àqΣnΖ\nAB:CD\n")

        assertThat(parsed).hasSize(1)
        assertThat(parsed[0]).isEqualTo(bytes(0xAB, 0xCD))
    }

    @Test
    fun `a Windows line ending does not damage the line`() {
        val parsed = parse("#Leaked\r\nAB:CD\r\nEF:01\r\n")

        assertThat(parsed).hasSize(2)
        assertThat(parsed[0]).isEqualTo(bytes(0xAB, 0xCD))
        assertThat(parsed[1]).isEqualTo(bytes(0xEF, 0x01))
    }

    @Test
    fun `a damaged line is skipped and the lines around it are kept`() {
        val parsed = parse("AB:CD\nZZ:YY\nABC\nAB:C\nEF:01\n")

        assertThat(parsed).hasSize(2)
        assertThat(parsed[0]).isEqualTo(bytes(0xAB, 0xCD))
        assertThat(parsed[1]).isEqualTo(bytes(0xEF, 0x01))
    }

    @Test
    fun `a captive portal page holds no hash`() {
        val page = """
            <!DOCTYPE html>
            <html>
            <head><title>Wi-Fi login</title></head>
            <body>Please sign in to use the Wi-Fi</body>
            </html>
        """.trimIndent()

        assertThat(parse(page)).isEmpty()
    }

    @Test
    fun `no text holds no hash`() {
        assertThat(parse(null)).isEmpty()
        assertThat(parse("")).isEmpty()
    }

    @Test
    fun `every hash in the list the app ships is read`() {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null && !File(dir, ASSET).exists()) dir = dir.parentFile
        checkNotNull(dir) { "$ASSET not found above ${System.getProperty("user.dir")}" }
        val text = File(dir, ASSET).readText()
        val hashLines = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

        val parsed = parse(text)

        assertThat(hashLines).isNotEmpty()
        assertThat(parsed).hasSize(hashLines.size)
        parsed.forEach { assertThat(it.size).isEqualTo(32) }
    }

    private companion object {

        const val ASSET = "app/src/main/assets/revoked_certs.txt"
    }
}
