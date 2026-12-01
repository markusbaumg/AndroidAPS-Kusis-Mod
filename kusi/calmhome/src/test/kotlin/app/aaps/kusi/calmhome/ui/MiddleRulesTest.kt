package app.aaps.kusi.calmhome.ui

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The middle's share-out (CalmFit, C11), in px at density 1: the summary line is kept before the banner's AAPS text and
 * the hero grow (fixer round, C11), and only when even every minimum does not fit, the hero number goes on to its
 * floor (HERO_FLOOR_SCALE) before anything scrolls (beta MF2, safety review m1).
 */
class MiddleRulesTest {

    // redesign: hero group number 64 + meta 40 → min 48 + 40 = 88, nat 104 (floor 64 × 0,625 = 40, so the number may
    // give 64 × 0,125 = 8 px past its minimum); banner min 100 (title and consequence), nat 160
    private fun split(viewport: Int, curveMax: Int = Int.MAX_VALUE) = MiddleRules.split(
        viewport = viewport, fixed = 20, bannerMin = 100, bannerNat = 160, heroMin = 88, heroNat = 104,
        curveGap = 10, curveFull = 150, summaryH = 20, curveMax = curveMax
    )

    @Test
    fun `room for everything - the full curve, the banner and the hero at full size`() {
        val s = split(700)
        assertThat(s.summary).isFalse()
        assertThat(s.banner).isEqualTo(160)
        assertThat(s.hero).isEqualTo(104)
        assertThat(s.curve).isEqualTo(406)
        assertThat(s.total).isEqualTo(700)
    }

    @Test
    fun `redesign - the curve stops at its largest height, the rest is air, most of it above the number`() {
        val s = split(700, curveMax = 250)
        assertThat(s.curve).isEqualTo(250)
        assertThat(s.hero).isEqualTo(104)
        // 156 px of air: 74 % above the number, the rest under the curve (D: number and curve are one read group)
        assertThat(s.airTop).isEqualTo(115)
        assertThat(s.airBelow).isEqualTo(41)
        assertThat(s.total).isEqualTo(700)
    }

    @Test
    fun `redesign - a tight frame gets no air, the curve keeps its smallest full form`() {
        val s = split(20 + 160 + 104 + 10 + 150, curveMax = 250)
        assertThat(s.curve).isEqualTo(150)
        assertThat(s.airTop + s.airBelow).isEqualTo(0)
    }

    @Test
    fun `the summary line is kept before the banner's AAPS text grows`() {
        // 20 + 100 + 88 + 10 + 20 = 238: at 254 the banner may grow by 16, never into the summary's room
        val s = split(254)
        assertThat(s.summary).isTrue()
        assertThat(s.curve).isEqualTo(20)
        assertThat(s.banner).isEqualTo(116)
        assertThat(s.hero).isEqualTo(88)
        assertThat(s.total).isEqualTo(254)
    }

    @Test
    fun `below the minimum the hero shrinks to its floor so the summary still fits`() {
        // 5 px short: the number gives 5 px (its floor allows 64 × 0,125 = 8)
        val s = split(233)
        assertThat(s.curve).isEqualTo(20)
        assertThat(s.hero).isEqualTo(83)
        assertThat(s.total).isEqualTo(233)
    }

    @Test
    fun `far below the minimum the hero keeps inside the middle and the summary is left out`() {
        // 25 px short with the summary, 5 without: the hero gives 5, no summary, nothing scrolls
        val s = split(213)
        assertThat(s.curve).isEqualTo(0)
        assertThat(s.hero).isEqualTo(83)
        assertThat(s.total).isEqualTo(213)
    }

    @Test
    fun `only past the hero's floor does the middle scroll`() {
        val s = split(180)
        assertThat(s.curve).isEqualTo(0)
        assertThat(s.hero).isEqualTo(88 - 8)
        assertThat(s.total).isGreaterThan(180)
    }

    // ---------------------------------------------------------------- Glass, two glasses (1 Dec 2026): GlassRules

    @Test
    fun `Glass - below the comfort size G2 takes all the room, nothing above G1`() {
        assertThat(GlassRules.room(200, pads = 22, comfortBox = 304, maxBox = 374, airMax = 12)).isEqualTo(GlassRoom(airTop = 0, glass = 200, box = 178, inside = 0))
        assertThat(GlassRules.room(326, pads = 22, comfortBox = 304, maxBox = 374, airMax = 12)).isEqualTo(GlassRoom(airTop = 0, glass = 326, box = 304, inside = 0))
    }

    @Test
    fun `Glass - beyond the comfort size - the air above G1 first, then the value area, the rest inside G2`() {
        // 5 beyond: all air above G1
        assertThat(GlassRules.room(331, pads = 22, comfortBox = 304, maxBox = 374, airMax = 12)).isEqualTo(GlassRoom(airTop = 5, glass = 326, box = 304, inside = 0))
        // 12 of air, then 50 to the value area
        assertThat(GlassRules.room(388, pads = 22, comfortBox = 304, maxBox = 374, airMax = 12)).isEqualTo(GlassRoom(airTop = 12, glass = 376, box = 354, inside = 0))
        // the value area at its cap: the rest inside G2 above the plot; G2 always ends at the room's end
        val r = GlassRules.room(500, pads = 22, comfortBox = 304, maxBox = 374, airMax = 12)
        assertThat(r).isEqualTo(GlassRoom(airTop = 12, glass = 488, box = 374, inside = 92))
        assertThat(r.airTop + r.glass).isEqualTo(500)
        assertThat(r.glass).isEqualTo(r.box + 22 + r.inside)
    }

    @Test
    fun `Glass - G1 grows by 32 at most and never under a banner`() {
        assertThat(GlassRules.grow(0, 32, banner = false)).isEqualTo(0)
        assertThat(GlassRules.grow(20, 32, banner = false)).isEqualTo(20)
        assertThat(GlassRules.grow(90, 32, banner = false)).isEqualTo(32)
        assertThat(GlassRules.grow(90, 32, banner = true)).isEqualTo(0)
        assertThat(GlassRules.grow(-4, 32, banner = false)).isEqualTo(0)
        // under a banner, no air above G1 either
        assertThat(GlassRules.room(500, pads = 22, comfortBox = 304, maxBox = 374, airMax = 0).airTop).isEqualTo(0)
    }
}
