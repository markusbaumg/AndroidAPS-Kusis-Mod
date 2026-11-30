package app.aaps.kusi.calmhome.ui

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * Facts compact (FINAL_SPEC §2.3, pure): a pill's fit steps (icon off, 0,5 sp steps down to 11 sp, then the short form;
 * never ellipsized, never wrapped) and the button labels that shrink together (title and sub-line, to 0,7 at least).
 */
class FactsFitTest {

    /** a text [perSp] px wide a sp (the short form [shortPerSp]) */
    private fun width(perSp: Float, shortPerSp: Float) = { short: Boolean, sp: Float -> sp * if (short) shortPerSp else perSp }

    @Test
    fun `step 0 - the icon and the text at 13 sp when they fit`() {
        assertThat(PillFit.fit(150f, 20f, width(10f, 5f))).isEqualTo(PillFit.Result(icon = true, sizeSp = 13f, short = false))
        // no icon (the quiet label): the text at 13 sp
        assertThat(PillFit.fit(130f, null, width(10f, 5f))).isEqualTo(PillFit.Result(icon = false, sizeSp = 13f, short = false))
    }

    @Test
    fun `step 1 - the icon goes first`() {
        assertThat(PillFit.fit(140f, 20f, width(10f, 5f))).isEqualTo(PillFit.Result(icon = false, sizeSp = 13f, short = false))
    }

    @Test
    fun `step 2 - then the text shrinks in 0,5 sp steps, to 11 sp at the least`() {
        assertThat(PillFit.fit(125f, 20f, width(10f, 5f))).isEqualTo(PillFit.Result(icon = false, sizeSp = 12.5f, short = false))
        assertThat(PillFit.fit(110f, 20f, width(10f, 5f))).isEqualTo(PillFit.Result(icon = false, sizeSp = 11f, short = false))
    }

    @Test
    fun `step 3 - the short form, the same way, never smaller than 11 sp`() {
        assertThat(PillFit.fit(109f, 20f, width(10f, 5f))).isEqualTo(PillFit.Result(icon = false, sizeSp = 13f, short = true))
        assertThat(PillFit.fit(60f, 20f, width(10f, 5f))).isEqualTo(PillFit.Result(icon = false, sizeSp = 12f, short = true))
        // nothing fits: the short form at 11 sp (the pill never cuts, the zone clips nothing: the tests below never get here)
        assertThat(PillFit.fit(10f, 20f, width(10f, 5f))).isEqualTo(PillFit.Result(icon = false, sizeSp = 11f, short = true))
    }

    @Test
    fun `the zone - 12 above, the pill, 8 below - 48 dp at font 1,0 and 53,4 at 1,3`() {
        val d10 = androidx.compose.ui.unit.Density(2f, 1f)
        val d13 = androidx.compose.ui.unit.Density(2f, 1.3f)
        assertThat(FactsZone.height(d10).value).isWithin(0.01f).of(48f)
        // at 1,3 the line height scales as the phone scales it (non-linear above 1,0): 51,6 dp, the spec's linear 53,4 at most
        assertThat(FactsZone.height(d13).value).isWithin(0.01f).of(12f + with(d13) { CalmType.BODY_LINE.toDp().value } + 10f + 8f)
        assertThat(FactsZone.height(d13).value).isIn(com.google.common.collect.Range.closed(51f, 53.4f))
        assertThat(FactsZone.pillHeight(d10).value).isWithin(0.01f).of(28f)
        // the icon grows with the font, to 1,3 at most
        assertThat(FactsZone.icon(d13).value).isWithin(0.01f).of(18.2f)
        assertThat(FactsZone.icon(androidx.compose.ui.unit.Density(2f, 2f)).value).isWithin(0.01f).of(18.2f)
    }

    @Test
    fun `button labels - title and sub-line shrink together by one factor, to 0,7 at the least`() {
        // the wider line is 120 px at 1,0 and the room 100: 0,825 (steps of 0,025)
        assertThat(ButtonLabelFit.scale(100) { k -> (120 * k).toInt() }).isWithin(0.001f).of(0.825f)
        assertThat(ButtonLabelFit.scale(200) { k -> (120 * k).toInt() }).isEqualTo(1f)
        assertThat(ButtonLabelFit.scale(10) { k -> (120 * k).toInt() }).isWithin(0.001f).of(ButtonLabelFit.MIN_SCALE)
    }

    @Test
    fun `the TT pill's words - TT and its value in violet and bold, the time left in text2 at the normal weight (review 1610)`() {
        val c = CalmPalette.Dark
        val violet = pillAccent(PillAccent.VIOLET, c)
        val t = ttStyled("TT %1\$s · %2\$s", listOf("7,8", "1 h 12"), c)
        assertThat(t.text).isEqualTo("TT 7,8 · 1 h 12")
        fun styleAt(i: Int) = t.spanStyles.last { i >= it.start && i < it.end }.item
        // "TT " and "7,8": violet, the value bold
        assertThat(styleAt(0).color).isEqualTo(violet)
        assertThat(styleAt(3).color).isEqualTo(violet)
        assertThat(styleAt(3).fontWeight).isEqualTo(androidx.compose.ui.text.font.FontWeight.SemiBold)
        // " · " and "1 h 12": text2, the time at the normal weight
        assertThat(styleAt(7).color).isEqualTo(c.text2)
        assertThat(styleAt(t.text.indexOf("1 h")).color).isEqualTo(c.text2)
        assertThat(styleAt(t.text.indexOf("1 h")).fontWeight).isEqualTo(androidx.compose.ui.text.font.FontWeight.Normal)
        // an open-ended TT: "TT 7,8" all violet
        val open = ttStyled("TT %1\$s", listOf("7,8"), c)
        assertThat(open.spanStyles.map { it.item.color }.distinct()).containsExactly(violet)
    }
}
