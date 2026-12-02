package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import app.aaps.core.data.configuration.Constants
import app.aaps.kusi.calmhome.host.SwitchRules
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Pure ship-round rules outside the model: numbers (C19), the switch (C29, C30), the palette's contrast (C15,
 * C25) and the wording (C21, C24, T3, "IE" in German since KUSI IF05).
 */
class CalmShipRulesTest {

    // ---------------------------------------------------------------- C19

    @Test
    fun `C19 - the decimal comma in every language`() {
        listOf(Locale.US, Locale.forLanguageTag("de-CH"), Locale.GERMANY, Locale.ENGLISH).forEach { l ->
            val f = CalmFormat(l) { "" }
            assertThat(f.glucose(7.1 * Constants.MMOLL_TO_MGDL, mmol = true)).isEqualTo("7,1")
            assertThat(f.insulin(1.25)).isEqualTo("1,25")
            assertThat(f.number(38.4, 1)).isEqualTo("38,4")
            assertThat(f.axis(10.0 * Constants.MMOLL_TO_MGDL, mmol = true)).isEqualTo("10")
            assertThat(f.axis(3.9 * Constants.MMOLL_TO_MGDL, mmol = true)).isEqualTo("3,9")
        }
    }

    @Test
    fun `C19 - the delta - plus, a real minus, never minus zero`() {
        val f = CalmFormat(Locale.GERMANY) { "" }
        assertThat(f.delta(0.1 * Constants.MMOLL_TO_MGDL, mmol = true)).isEqualTo("+0,1")
        assertThat(f.delta(-0.3 * Constants.MMOLL_TO_MGDL, mmol = true)).isEqualTo("−0,3")
        assertThat(f.delta(-0.4, mmol = true)).isEqualTo("±0,0")
        assertThat(f.delta(0.4, mmol = true)).isEqualTo("±0,0")
        assertThat(f.delta(-12.0, mmol = false)).isEqualTo("−12")
        assertThat(f.delta(5.0, mmol = false)).isEqualTo("+5")
        assertThat(f.delta(-0.3, mmol = false)).isEqualTo("±0")
        listOf(-0.04, -0.4, -0.49).forEach { assertThat(f.delta(it, mmol = true)).doesNotContain("−0,0") }
    }

    @Test
    fun `bolus amounts - one decimal where exact, else two`() {
        val f = CalmFormat(Locale.ENGLISH) { "" }
        assertThat(f.bolus(1.0)).isEqualTo("1,0")
        assertThat(f.bolus(4.2)).isEqualTo("4,2")
        assertThat(f.bolus(0.45)).isEqualTo("0,45")
    }

    // ---------------------------------------------------------------- C29, C30

    @Test
    fun `C29 - 9 min away stays Full AAPS, 10 and 11 min go back to Calm home, never with Remember Full AAPS`() {
        val stop = 1_000_000L
        val m = 60_000L
        assertThat(SwitchRules.backToCalm(rememberFull = false, stoppedAt = stop, now = stop + 9 * m)).isFalse()
        assertThat(SwitchRules.backToCalm(rememberFull = false, stoppedAt = stop, now = stop + 10 * m)).isTrue()
        assertThat(SwitchRules.backToCalm(rememberFull = false, stoppedAt = stop, now = stop + 11 * m)).isTrue()
        assertThat(SwitchRules.backToCalm(rememberFull = true, stoppedAt = stop, now = stop + 60 * m)).isFalse()
        assertThat(SwitchRules.backToCalm(rememberFull = false, stoppedAt = null, now = stop + 60 * m)).isFalse()
    }

    @Test
    fun `C30 - the pill sits above the stock navigation bar and the quick-launch toolbar with a margin`() {
        assertThat(SwitchRules.PILL_BOTTOM).isAtLeast(80.dp + 8.dp + 48.dp + 16.dp)
    }

    // ---------------------------------------------------------------- C15, C25: contrast

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun `C15 - the 10 line is at least 3 to 1 on the background, dark and light`() {
        listOf(CalmPalette.Dark, CalmPalette.Light).forEach { c ->
            assertWithMessage("bandEdge on bg, dark=${c.dark}").that(contrast(c.bandEdge, c.bg)).isAtLeast(3.0)
        }
    }

    @Test
    fun `C25 - the Stop text is at least 4,5 to 1 on its red, dark and light`() {
        listOf(CalmPalette.Dark, CalmPalette.Light).forEach { c ->
            val ink = if (c.dark) c.bg else Color.White
            assertWithMessage("Stop ink on red, dark=${c.dark}").that(contrast(ink, c.red)).isAtLeast(4.5)
        }
    }

    @Test
    fun `C10 - the low tint is decorative, the 3,9 line and the text stay readable over it`() {
        listOf(CalmPalette.Dark, CalmPalette.Light).forEach { c ->
            val tinted = c.lowTint.compositeOver(c.bg)
            assertThat(contrast(c.text, tinted)).isAtLeast(4.5)
            assertThat(contrast(c.red, tinted)).isAtLeast(3.0)
        }
    }

    // ---------------------------------------------------------------- wording

    private fun strings(dir: String): Map<String, String> {
        val f = listOf(File("src/main/res/$dir/strings_calm_home.xml"), File("kusi/calmhome/src/main/res/$dir/strings_calm_home.xml")).first { it.isFile }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f)
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).associate { k -> (nodes.item(k) as Element).let { it.getAttribute("name") to it.textContent } }
    }

    private val en by lazy { strings("values") }
    private val de by lazy { strings("values-de") }

    @Test
    fun `every English string has its German one`() {
        assertThat(de.keys).containsAtLeastElementsIn(en.keys)
    }

    @Test
    fun `C21 - the loop line never says stop for a held basal`() {
        val loopLine = listOf(en, de).flatMap { m -> m.filterKeys { it.startsWith("kusi_calm_line_") }.values }
        assertThat(loopLine).isNotEmpty()
        loopLine.forEach { s ->
            assertThat(s.lowercase()).doesNotContain("stop")
            assertThat(s.lowercase()).doesNotContain("gestopp")
        }
    }

    @Test
    fun `C24 - no verb ends in an ellipsis, only the two loading texts do`() {
        listOf(en, de).forEach { m ->
            val dotted = m.filterValues { it.trimEnd().endsWith("…") || it.trimEnd().endsWith("...") }.keys
            assertThat(dotted).containsExactly("kusi_calm_loading", "kusi_calm_more_loading")
        }
        assertThat(en.getValue("kusi_calm_row_resume")).isEqualTo("Resume")
    }

    @Test
    fun `T3 - no quick amount, no hold-to-deliver anywhere in the copy`() {
        (en.values + de.values).forEach { s ->
            val l = s.lowercase()
            assertWithMessage(s).that(l).doesNotContain("hold to deliver")
            assertWithMessage(s).that(l).doesNotContain("halten zum abgeben")
            assertWithMessage(s).that(l).doesNotContain("quick bolus")
            assertWithMessage(s).that(l).doesNotContain("schnellbolus")
        }
    }

    /**
     * KUSI IF05 (owner decision, replaces C19's "U" in German): the insulin unit is AAPS's German "IE" / "IE/h", as in
     * the insulin flow, the widgets and on the watch; never a bare "U" after a number in German.
     */
    @Test
    fun `the insulin unit is IE in German, never U`() {
        // a "U" on its own (after a number, a no-break space or "pro"), not inside a word
        de.values.forEach { assertWithMessage(it).that(it).doesNotContainMatch("(?<![A-Za-zÄÖÜäöü])U(?![A-Za-zÄÖÜäöü])") }
        assertThat(de.values.count { Regex("(?<![A-Za-z])IE(?![A-Za-z])").containsMatchIn(it) }).isAtLeast(10)
        assertThat(de.getValue("kusi_calm_unit_u")).isEqualTo("IE")
        assertThat(en.getValue("kusi_calm_unit_u")).isEqualTo("U")
    }

    @Test
    fun `numbers and units are joined by a no-break space in the unit strings`() {
        listOf(en, de).forEach { m ->
            m.filterValues { Regex("%\\d\\\$s (U|IE)\\b").containsMatchIn(it) }.forEach { (k, v) ->
                assertWithMessage("$k = $v").fail()
            }
        }
    }

    // ---------------------------------------------------------------- fixer round: stock text and units

    @Test
    fun `fixer C19 - stock texts shown verbatim get the decimal comma, never a dot between digits`() {
        val f = CalmFormat(Locale.ENGLISH) { "" }
        assertThat(f.stockNumbers("Eating soon 4.4 mmol/L until 15:20")).isEqualTo("Eating soon 4,4 mmol/L until 15:20")
        assertThat(f.stockNumbers("Default (130%) · 1.5 h")).isEqualTo("Default (130%) · 1,5 h")
        // a dot that is not between digits stays
        assertThat(f.stockNumbers("Profile v2. Night")).isEqualTo("Profile v2. Night")
    }

    @Test
    fun `fixer MF2 - a number never breaks from its unit, nor hours from minutes`() {
        val f = CalmFormat(Locale.ENGLISH) { "" }
        assertThat(f.keepUnits("Default (130%) · 1 h 20 min")).isEqualTo("Default (130%) · 1\u00A0h\u00A020\u00A0min")
        assertThat(f.keepUnits("4 U left · 3 d")).isEqualTo("4\u00A0U left · 3\u00A0d")
        assertThat(f.keepUnits("2 hours")).isEqualTo("2 hours")
        // the rate unit carries word joiners, so "U/h" never breaks at its slash
        listOf(en, de).forEach { m ->
            m.filterValues { it.contains("U/h") }.forEach { (k, v) -> assertWithMessage("$k = $v").fail() }
        }
    }
}
