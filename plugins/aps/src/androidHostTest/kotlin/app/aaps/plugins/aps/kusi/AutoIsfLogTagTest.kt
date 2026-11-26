package app.aaps.plugins.aps.kusi

import app.aaps.core.interfaces.logging.LTag
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Kusi: the AUTOISF log tag (ported from the kusi 3.4.2.6 build). The full IOB array of every AutoISF
 * run (about 20 KB, every minute on a 1-minute loop) goes to the log only when the tag is on. Log
 * statements only: the test reads the source, because the lines change nothing a run computes, and a
 * merge of a new port version could take them back without a conflict anyone notices.
 */
class AutoIsfLogTagTest {

    private val pluginSource
        get() = File("src/commonMain/kotlin/app/aaps/plugins/aps/openAPSAutoISF/OpenAPSAutoISFPlugin.kt").readText()

    @Test
    fun `the AUTOISF tag exists and is off by default`() {
        assertThat(LTag.AUTOISF.tag).isEqualTo("AUTOISF")
        assertThat(LTag.AUTOISF.defaultValue).isFalse()
        assertThat(LTag.AUTOISF.requiresRestart).isFalse()
    }

    @Test
    fun `the APS line gives the size and the first point only`() {
        val apsLine = pluginSource.lineSequence().single { it.contains("\"IOB data: ") }

        assertThat(apsLine).contains("LTag.APS")
        assertThat(apsLine).contains("iobArray.size")
        assertThat(apsLine).doesNotContain("joinToString")
    }

    @Test
    fun `the full array is logged lazily under AUTOISF`() {
        val fullLine = pluginSource.lineSequence().single { it.contains("IOB data (full)") }

        // the accessor form: the text is built only when the tag is on
        assertThat(fullLine).contains("aapsLogger.debug(LTag.AUTOISF) {")
        assertThat(fullLine).contains("iobArray.joinToString()")
    }
}
