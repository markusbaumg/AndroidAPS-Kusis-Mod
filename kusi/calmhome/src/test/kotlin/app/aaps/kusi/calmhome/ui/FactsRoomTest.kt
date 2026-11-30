package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.geometry.Rect
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * Facts compact (FINAL_SPEC §3.4, §11): the room rule. The card takes the first level whose box keeps [margin] under
 * every protected element that shares its columns; level 5 is no card (the pill blinks). The now-dot is left free at
 * the levels 0–2 when another level of 0–2 that fits does so. Units: px at density 1 (1 px = 1 dp).
 */
class FactsRoomTest {

    // the screen: 412 wide; the left column 16..200, the right 212..396; the panel 34..378
    private val left = 16f..200f
    private val right = 212f..396f
    private val panel = 34f..378f
    private val margin = 8f

    // the card's bottom (the pill's bottom) at 700; the panel sits above the pill (its top 672) less the caret
    private val bottom = 700f
    private val panelBottom = 664f

    // the column card 160 / 130 / 100 tall at the levels 0 / 1 / 2, the panel 64 / 42 at 3 / 4
    private val heights = listOf(160f, 130f, 100f, 64f, 42f)

    private fun level(protected: List<Rect>, h: List<Float?> = heights, column: ClosedFloatingPointRange<Float> = left, dot: Rect? = null) =
        FactsRoom.level(h, bottom, column, panel, panelBottom, protected, margin, dot)

    /** a protected element over the whole width whose bottom is at [y] */
    private fun above(y: Float, l: Float = 0f, r: Float = 412f) = Rect(l, y - 40f, r, y)

    @Test
    fun `room for the full card - level 0`() {
        // the card's top at 540, the element's bottom 8 above it: just fits
        assertThat(level(listOf(above(532f)))).isEqualTo(0)
        assertThat(level(emptyList())).isEqualTo(0)
    }

    @Test
    fun `each level at its boundary, in the drop order of section 3_4`() {
        // 1 px less than level 0 needs: level 1
        assertThat(level(listOf(above(532.5f)))).isEqualTo(1)
        // level 1's top 570: its boundary 562
        assertThat(level(listOf(above(562f)))).isEqualTo(1)
        assertThat(level(listOf(above(562.5f)))).isEqualTo(2)
        // level 2's top 600: 592
        assertThat(level(listOf(above(592f)))).isEqualTo(2)
        // then the wide panel: its top 664 - 64 = 600, boundary 592 too; with less room: 4 (top 622, boundary 614)
        assertThat(level(listOf(above(592.5f)))).isEqualTo(4)
        assertThat(level(listOf(above(614f)))).isEqualTo(4)
        // no room for anything: no card, the pill blinks
        assertThat(level(listOf(above(614.5f)))).isEqualTo(FactsRoom.NO_ROOM)
    }

    @Test
    fun `level 3 when the panel fits but no column card does`() {
        // the column card needs the full height under an element over the left column only
        val leftOnly = Rect(0f, 560f, 200f, 640f)
        // the panel (34..378) shares the columns with it too: no panel either
        assertThat(level(listOf(leftOnly))).isEqualTo(FactsRoom.NO_ROOM)
        // a level 2 of 100 under an element ending at 593: panel 3 (top 600) fits under 592? no; 4 (622) does
        assertThat(level(listOf(above(593f)))).isEqualTo(4)
        // a taller level 2 card (140, top 560) with the element at 570: the panel at 3 (top 600, boundary 592) fits
        assertThat(level(listOf(above(570f)), h = listOf(200f, 170f, 140f, 64f, 42f))).isEqualTo(3)
    }

    @Test
    fun `an element over the other column only does not limit the card`() {
        val rightOnly = Rect(212f, 0f, 396f, 690f)
        assertThat(level(listOf(rightOnly), column = left)).isEqualTo(0)
        assertThat(level(listOf(rightOnly), column = right)).isEqualTo(FactsRoom.NO_ROOM)
    }

    @Test
    fun `a level with nothing to show is skipped - the IOB card with a carbs trace has no level 4`() {
        val h = listOf(160f, 130f, 100f, 64f, null)
        assertThat(level(listOf(above(600f)), h = h)).isEqualTo(FactsRoom.NO_ROOM)
        assertThat(level(listOf(above(600f)))).isEqualTo(4)
    }

    @Test
    fun `the card never intersects a protected element, at every level it takes`() {
        for (y in 300..700 step 3) {
            val p = above(y.toFloat())
            val l = level(listOf(p))
            if (l == FactsRoom.NO_ROOM) continue
            val top = if (l <= 2) bottom - heights[l] else panelBottom - heights[l]
            assertThat(top).isAtLeast(p.bottom + margin)
        }
    }

    @Test
    fun `the now-dot - a lower level of 0 to 2 that leaves it free wins, from level 3 on it may be covered`() {
        val dot = Rect(100f, 530f, 128f, 558f)
        // level 0 (top 540) covers the dot, level 1 (570) does not: 1
        assertThat(level(emptyList(), dot = dot)).isEqualTo(1)
        // a dot that every column level covers: the first fitting level
        val low = Rect(100f, 640f, 128f, 668f)
        assertThat(level(emptyList(), dot = low)).isEqualTo(0)
        // at level 3 the dot does not count
        assertThat(level(listOf(above(592.5f)), dot = Rect(100f, 620f, 128f, 648f))).isEqualTo(4)
        // a dot in the other column: no effect
        assertThat(level(emptyList(), dot = Rect(300f, 530f, 328f, 558f))).isEqualTo(0)
    }

    @Test
    fun `Orbit - the open card's own disc is protected like the hero`() {
        // the IOB disc low left, its bottom at 570: the column card stops 8 under it
        val disc = Rect(40f, 490f, 140f, 570f)
        assertThat(level(listOf(disc))).isEqualTo(2)
    }

    @Test
    fun `the card stays under the screen's top`() {
        assertThat(FactsRoom.level(heights, bottom, left, panel, panelBottom, emptyList(), margin, top = 600f)).isEqualTo(2)
    }
}
