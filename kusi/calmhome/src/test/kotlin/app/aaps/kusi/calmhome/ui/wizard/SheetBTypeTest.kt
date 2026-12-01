package app.aaps.kusi.calmhome.ui.wizard

import androidx.compose.ui.text.font.FontWeight
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * B calm's number type (CALM_WIZARD_SPEC.md §23.30): lighter and with more air, but the same sheet. Pure sizes, no
 * Compose runtime; `CalmWizardRenderTest` draws them, measures that the number element's top, the bar and the sheet's
 * tops do not move, and runs the B audits on every frame.
 */
class SheetBTypeTest {

    /** Roboto's ascent + descent: the height of a one-line number's text box per dp of its size */
    private val box = 1.171875f

    @Test
    fun `the sheet draws the chosen option`() {
        assertThat(SheetBTypeOptions.ALL.toMap()[SheetBTypeOptions.CHOSEN]).isEqualTo(SheetBType.CALM)
    }

    @Test
    fun `every option fills the band of before - number line, gap and the gap to the bar or Mehr's rows at font 1,0`() {
        val before = SheetBTypeOptions.HEUTE
        // with the number (its box is taller than the line) and without it (words, "…": the line's own height)
        fun withNumber(t: SheetBType) = maxOf(t.numberLine.value, t.heroSp * box) + t.gap.value + t.barGap.value + 2 * t.quietLineSp
        fun withWords(t: SheetBType) = t.numberLine.value + t.gap.value + t.barGap.value + 2 * t.quietLineSp
        // Mehr: the number element and the gap to the first row
        fun mehr(t: SheetBType) = maxOf(t.numberLine.value, t.heroSp * box) + t.gap.value + t.mehrGap.value + 2 * t.quietLineSp
        SheetBTypeOptions.ALL.forEach { (name, t) ->
            assertWithMessage("$name with the number").that(withNumber(t)).isWithin(0.25f).of(withNumber(before))
            assertWithMessage("$name with words").that(withWords(t)).isWithin(0.25f).of(withWords(before))
            assertWithMessage("$name on Mehr").that(mehr(t)).isWithin(0.25f).of(mehr(before))
        }
    }

    @Test
    fun `lighter and a bit smaller, never a footnote`() {
        val before = SheetBTypeOptions.HEUTE
        val now = SheetBType.CALM
        // the owner's "a bit too big, bulky": smaller by a little and one weight lighter
        assertThat(now.heroSp).isLessThan(before.heroSp)
        assertThat(now.heroSp).isAtLeast(before.heroSp * 0.85f)
        assertThat(now.heroWeight).isLessThan(before.heroWeight)
        assertThat(now.heroWeight).isAtLeast(FontWeight.Medium)
        // "the text is a bit close": at least 8 dp more from the number line to the quiet text, which keeps its 14 sp
        assertThat(now.gap.value).isAtLeast(before.gap.value + 8f)
        assertThat(now.quietSp).isAtLeast(14f)
        // the biggest thing on the sheet is still the insulin number: the grams, the "−"/"+" (28 sp), Details' result
        // (28 sp), the start words and the primary (17 sp) all stay well under it
        assertThat(now.heroSp).isAtLeast(now.gramsSp * 1.5f)
        assertThat(now.heroSp).isGreaterThan(28f * 1.5f)
        // "IE" stays firm next to the number: the same blue, at least 20 sp, never lighter than Medium
        assertThat(now.unitSp).isAtLeast(20f)
        assertThat(now.unitAlpha).isEqualTo(1f)
        assertThat(now.unitWeight).isAtLeast(FontWeight.Medium)
    }
}
