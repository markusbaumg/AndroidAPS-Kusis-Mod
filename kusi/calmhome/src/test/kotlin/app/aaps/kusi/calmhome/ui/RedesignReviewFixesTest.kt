package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.unit.dp
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.CalmLight
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The pure pieces of the redesign's review fixes (29 Nov 2026): the title break at the separator (design review M6), the
 * hero's axis spacer (m1), the backdrop's look (m7) and the night 10 line (M1). (The device seam's 30-min tail of code
 * review m3 is gone: A round 2 dropped its trend tail, and the designs review found it unused.) Display only.
 */
class RedesignReviewFixesTest {

    /** One "pixel" per character: a monospaced stand-in for the text measurer */
    private val chars: (String) -> Int = { it.length }

    @Test
    fun `a title breaks at its separator only when it would wrap, and the dot goes`() {
        val t = "Stopping · 0,45 of 1,00 U"
        assertThat(separatorBreak(t, width = 40, measure = chars)).isEqualTo(t)
        assertThat(separatorBreak(t, width = t.length, measure = chars)).isEqualTo(t)
        assertThat(separatorBreak(t, width = 12, measure = chars)).isEqualTo("Stopping\n0,45 of 1,00 U")
        // no separator: the text wraps as it would
        assertThat(separatorBreak("Glucose is low", width = 4, measure = chars)).isEqualTo("Glucose is low")
        // a middle dot that is not the separator (no spaces) stays
        assertThat(separatorBreak("a·b", width = 1, measure = chars)).isEqualTo("a·b")
    }

    @Test
    fun `the axis spacer is as wide as the arrow group, so the digits sit on the axis`() {
        val s = 40.dp
        assertThat(trendArrowWidth(TrendArrow.FLAT, s)).isEqualTo(s)
        assertThat(trendArrowWidth(TrendArrow.DOUBLE_UP, s)).isEqualTo(s * 2 - s * 0.45f)
        assertThat(trendArrowWidth(TrendArrow.TRIPLE_DOWN, s)).isEqualTo(s * 3 - s * 0.45f * 2)
        assertThat(trendArrowWidth(TrendArrow.DOUBLE_UP, s).value).isLessThan(trendArrowWidth(TrendArrow.TRIPLE_UP, s).value)
    }

    @Test
    fun `the backdrop's look is a value, so the screen's remember keeps its draw cache while nothing changes`() {
        val a = BackdropLook.of(CalmPalette.Dark, CalmLight.Light.LIT)
        assertThat(BackdropLook.of(CalmPalette.Dark, CalmLight.Light.LIT)).isEqualTo(a)
        assertThat(BackdropLook.of(CalmPalette.Dark, CalmLight.Light.UNLIT)).isNotEqualTo(a)
        assertThat(BackdropLook.of(CalmPalette.Night, CalmLight.Light.LIT)).isNotEqualTo(a)
    }

    @Test
    fun `the night 10 line keeps at least 3 to 1 on black (C15) and is dimmer than by day`() {
        val night = CalmPalette.Night
        assertThat(contrast(night.bandEdge.luminance(), night.bg.luminance())).isAtLeast(3.0)
        assertThat(night.bandEdge.luminance()).isLessThan(CalmPalette.Dark.bandEdge.luminance())
        assertThat(contrast(CalmPalette.Dark.bandEdge.luminance(), CalmPalette.Dark.bg.luminance())).isAtLeast(3.0)
    }

    private fun androidx.compose.ui.graphics.Color.luminance(): Double {
        fun ch(c: Float): Double = if (c <= 0.03928f) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        return 0.2126 * ch(red) + 0.7152 * ch(green) + 0.0722 * ch(blue)
    }

    private fun contrast(a: Double, b: Double): Double = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
}
