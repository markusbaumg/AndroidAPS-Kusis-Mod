package app.aaps.kusi.calmhome.ui

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * Panel nit X1 (and R3's family): the banner's AAPS text never starts by repeating the banner's title. Pure
 * ([bannerMessage]); R3 (the missed-readings banner drops AAPS's text) is checked on the screen by the render frames.
 */
class BannerMessageTest {

    private val de = Locale.GERMAN
    private val en = Locale.ENGLISH

    @Test
    fun `a leading title with a colon goes, the rest starts with a capital`() {
        assertThat(bannerMessage("Loop läuft nicht: seit 16 min keine Loop-Entscheidung, obwohl BZ-Werte ankommen", "Loop läuft nicht", de))
            .isEqualTo("Seit 16 min keine Loop-Entscheidung, obwohl BZ-Werte ankommen")
        assertThat(bannerMessage("Loop not running: no loop decision for 16 min although BG data is arriving", "Loop not running", en))
            .isEqualTo("No loop decision for 16 min although BG data is arriving")
        // case and spaces do not matter, other separators too
        assertThat(bannerMessage("  loop NOT running : no decision ", "Loop not running", en)).isEqualTo("No decision")
        assertThat(bannerMessage("Pod fault – occlusion at 14:27.", "Pod fault", en)).isEqualTo("Occlusion at 14:27.")
    }

    @Test
    fun `a text that is only the title goes`() {
        assertThat(bannerMessage("Loop not running", "Loop not running", en)).isNull()
        assertThat(bannerMessage("Loop not running.", "loop not running", en)).isNull()
        assertThat(bannerMessage("Loop not running:", "Loop not running", en)).isNull()
        assertThat(bannerMessage("   ", "Loop not running", en)).isNull()
    }

    @Test
    fun `anything else stays verbatim`() {
        // the title inside the text, or a longer word that starts like it
        assertThat(bannerMessage("Pod fault: occlusion", "Pod not reached", en)).isEqualTo("Pod fault: occlusion")
        assertThat(bannerMessage("Looping stopped: check", "Loop", en)).isEqualTo("Looping stopped: check")
        assertThat(bannerMessage("Occlusion at 14:27. Change the pod.", "Pod fault · insulin stopped", en)).isEqualTo("Occlusion at 14:27. Change the pod.")
        assertThat(bannerMessage("Missed BG readings", "No glucose readings", en)).isEqualTo("Missed BG readings")
    }
}
