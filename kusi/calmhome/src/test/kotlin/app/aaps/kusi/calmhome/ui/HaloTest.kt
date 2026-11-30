package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import kotlin.math.hypot

/**
 * A "Halo" (A/SPEC round 2): the watch's ring geometry, the shape ladder of the alarms (never colour alone, §7), and the
 * fit order (R2.5): the ring shrinks, then the open ring gives way to the bare number; a safety ring stays, packs and is
 * drawn smaller as a whole (only the dashed one gives way, as the last step); everything sits inside its ring, and the
 * middle's model of the hero meets A's real smallest form.
 */
class HaloTest {

    private fun hero(kind: HeroKind, mgdl: Double? = 120.0, range: GlucoseRange? = GlucoseRange.IN_RANGE, frozen: Boolean = false) =
        Hero(kind, mgdl, mmol = true, range = range, arrow = TrendArrow.FLAT, arrowGrey = false, frozen = frozen)

    @Test
    fun `the watch's ring - 270 degrees from 7,30, 40 to 300 mg per dL, clamped`() {
        assertThat(Halo.START).isEqualTo(135f)
        assertThat(Halo.SWEEP).isEqualTo(270f)
        assertThat(Halo.angle(40.0)).isEqualTo(135f)
        assertThat(Halo.angle(300.0)).isEqualTo(405f)
        assertThat(Halo.angle(170.0)).isWithin(0.01f).of(270f)
        assertThat(Halo.angle(10.0)).isEqualTo(135f)
        assertThat(Halo.angle(500.0)).isEqualTo(405f)
        // the brighter arc is 3,9-10 (the curve's band): from about 8:30 to 12:20, as on the watch
        assertThat(Halo.TARGET_FROM).isWithin(0.5f).of(166.9f)
        assertThat(Halo.TARGET_FROM + Halo.TARGET_SWEEP).isWithin(0.5f).of(280.3f)
    }

    @Test
    fun `the shape ladder - open in calm, LOW closes, URGENT LOW fills, stale no data and frozen dash`() {
        assertThat(Halo.ring(hero(HeroKind.NUMBER), banner = false)).isEqualTo(HaloRing.OPEN)
        assertThat(Halo.ring(hero(HeroKind.NUMBER, 250.0, GlucoseRange.HIGH), banner = false)).isEqualTo(HaloRing.OPEN)
        assertThat(Halo.ring(hero(HeroKind.LOW_TILE, 65.0, GlucoseRange.LOW), banner = false)).isEqualTo(HaloRing.CLOSED)
        assertThat(Halo.ring(hero(HeroKind.URGENT_BLOCK, 52.0, GlucoseRange.URGENT_LOW), banner = false)).isEqualTo(HaloRing.FILLED)
        assertThat(Halo.ring(hero(HeroKind.STALE), banner = false)).isEqualTo(HaloRing.DASHED)
        assertThat(Halo.ring(hero(HeroKind.NO_DATA, null, null), banner = false)).isEqualTo(HaloRing.DASHED)
        // re-panel 1603: a frozen value never sits on a live dial
        assertThat(Halo.ring(hero(HeroKind.NUMBER, frozen = true), banner = false)).isEqualTo(HaloRing.DASHED)
    }

    @Test
    fun `with an URGENT banner the calm ring stays compact, R 72 at the least, the safety shapes stay`() {
        assertThat(Halo.ring(hero(HeroKind.NUMBER), banner = true)).isEqualTo(HaloRing.OPEN)
        // the compact ring (R 84 around the 60 dp number) shrinks to R 72 at the most before it gives way
        assertThat(Halo.metrics(HaloRing.OPEN, compact = true).shrink * 84f).isWithin(0.01f).of(72f)
        assertThat(Halo.metrics(HaloRing.CLOSED, compact = true).shrink).isEqualTo(Halo.SHRINK)
        assertThat(Halo.ring(hero(HeroKind.LOW_TILE, 65.0, GlucoseRange.LOW), banner = true)).isEqualTo(HaloRing.CLOSED)
        assertThat(Halo.ring(hero(HeroKind.URGENT_BLOCK, 52.0, GlucoseRange.URGENT_LOW), banner = true)).isEqualTo(HaloRing.FILLED)
        assertThat(Halo.ring(hero(HeroKind.STALE), banner = true)).isEqualTo(HaloRing.DASHED)
        assertThat(Halo.ring(hero(HeroKind.NUMBER, frozen = true), banner = true)).isEqualTo(HaloRing.DASHED)
    }

    @Test
    fun `the four shapes differ - every alarm state has its own shape`() {
        val shapes = listOf(
            Halo.ring(hero(HeroKind.NUMBER), false),
            Halo.ring(hero(HeroKind.LOW_TILE, 65.0, GlucoseRange.LOW), false),
            Halo.ring(hero(HeroKind.URGENT_BLOCK, 52.0, GlucoseRange.URGENT_LOW), false),
            Halo.ring(hero(HeroKind.STALE), false)
        )
        assertThat(shapes).containsNoDuplicates()
        assertThat(haloTag(HaloRing.CLOSED)).isEqualTo("calm_home_halo_closed")
    }

    // ---- geometry, in dp-like px at density 1: Halo's 76 dp number, its arrow, words of one or two lines

    private fun boxes(ring: HaloRing, wordsW: Float = 0f, wordsH: Float = 0f, arrow: Boolean = true, digitsW: Float = 104f, size: Float = 76f) = HaloBoxes(
        ring = ring,
        digitsW = digitsW, digitsH = size,
        arrowW = if (arrow) size * CalmType.ARROW_SHARE else 0f, arrowH = if (arrow) size * CalmType.ARROW_SHARE else 0f,
        wordsW = wordsW, wordsH = wordsH,
        rNom = size * (if (ring == HaloRing.FILLED) Halo.DISC_SHARE else Halo.R_SHARE),
        maxR = 344f / 2f - 8f - 6f,
        inset = 6f, pad = 8f, stroke = Halo.metrics(ring).stroke.value, knobCut = Halo.KNOB_CUT.value, gapArrow = Halo.GAP_ARROW.value, gapWords = 6f, gapBare = 4f, arrowGap = 5f
    )

    @Test
    fun `S1 - the full ring is R 108 around a 76 dp number, its digits above the centre, the arrow under them`() {
        val b = boxes(HaloRing.OPEN)
        val f = HaloGeometry.full(b)
        assertThat(f.ringed).isTrue()
        assertThat(f.scale).isEqualTo(1f)
        assertThat(f.r).isWithin(0.5f).of(108f)
        assertThat(f.digitsCy).isLessThan(f.cy)
        assertThat(f.arrowCy).isGreaterThan(f.digitsCy + 38f)
        assertThat(HaloGeometry.fits(b, f)).isTrue()
        // the ring zone: 8 dp pad, the knob's cut, open tips: about 220 dp tall (DISTINCT SPEC §5: a 236 dp drawing box)
        assertThat(f.height).isWithin(10f).of(220f)
        // the watch's ring: a 10 dp track, the knob's cut outside it
        assertThat(Halo.TRACK.value).isEqualTo(10f)
        assertThat(Halo.KNOB_CUT.value).isAtLeast(Halo.KNOB_R.value + Halo.KNOB_RING.value)
    }

    /**
     * The renders' real boxes (xhdpi, in dp): the digits' text line box is the font's ascent and descent, 1,17 × the size
     * (75 dp at 64), the URGENT LOW line "2,9 ↓" 131,5 dp wide at 72 dp; the URGENT LOW pill 104 × 19 (English), 106,5 × 24
     * (German at font 1,3)
     */
    private fun real(ring: HaloRing, digitsW: Float, em: Float, wordsW: Float = 0f, wordsH: Float = 0f, arrow: Boolean = true) =
        boxes(ring, wordsW = wordsW, wordsH = wordsH, arrow = arrow, digitsW = digitsW, size = em).copy(
            digitsH = em * 75f / 64f, digitsEm = em,
            stroke = Halo.metrics(ring).stroke.value
        )

    @Test
    fun `S4 - the URGENT LOW disc sits in the closed track at R 108 around 2,9 and its pill, not grown by the line box's empty corners`() {
        // review M1: the line box's corners grew the disc (more red at 03:00); the fit tests the ink. "2,9 ↓" at 76 dp.
        // Review F3: the disc inside the closed 10 dp track (R 108, the dial's), a 4 dp gap between: the disc is R 99
        listOf(real(HaloRing.FILLED, 139f, 76f, 104f, 19f, arrow = false), real(HaloRing.FILLED, 139f, 76f, 106.5f, 24f, arrow = false)).forEach { b ->
            val f = HaloGeometry.full(b)
            assertWithMessage("${b.wordsW}").that(f.r).isAtMost(108.5f)
            assertWithMessage("${b.wordsW}").that(HaloGeometry.fits(b, f)).isTrue()
        }
        assertThat(Halo.metrics(HaloRing.FILLED).stroke).isEqualTo(Halo.URGENT_RING + Halo.URGENT_GAP * 2)
        assertThat(Halo.metrics(HaloRing.CLOSED).stroke).isEqualTo(Halo.TRACK)
        // the ink is tested, and still kept inside: a number too wide for the disc grows it
        val wide = real(HaloRing.FILLED, 200f, 76f, 104f, 19f, arrow = false)
        assertThat(HaloGeometry.full(wide).r).isGreaterThan(108.5f)
    }

    @Test
    fun `S1 - the arrow sits 0,445 R under the centre (build 1608, more air under the digits), the digits' line box trimmed to the size`() {
        val b = real(HaloRing.OPEN, 102f, 76f)
        val f = HaloGeometry.full(b)
        assertThat(f.r).isWithin(0.5f).of(108f)
        assertThat(f.arrowCy - f.cy).isWithin(0.5f).of(Halo.ARROW_AT * 108f)
        assertThat(f.digitsCy - f.cy).isWithin(0.5f).of(Halo.DIGITS_AT * 108f)
    }

    @Test
    fun `spec check 14 - the band lane goes track grey in a low, an urgent low, stale and frozen, moss only while fresh`() {
        val c = CalmPalette.Dark
        assertThat(HaloInk.lane(c, quiet = false)).isEqualTo(HaloInk.band(c))
        assertThat(HaloInk.lane(c, quiet = true)).isEqualTo(HaloInk.track(c))
        // the ring's dial is material: drawn in every palette, quieter at night
        assertThat(HaloInk.track(CalmPalette.Night).luminance()).isLessThan(HaloInk.track(c).luminance())
        assertThat(HaloInk.palette(c).bg).isEqualTo(Color.Black)
        // the value arc: lit gradient, grey unlit, amber HIGH; above range keeps the grey arc with an amber knob dot
        val above = hero(HeroKind.NUMBER, 200.0, GlucoseRange.ABOVE)
        assertThat(Halo.arc(hero(HeroKind.NUMBER), lit = true)).isEqualTo(Halo.Arc.LIT)
        assertThat(Halo.arc(hero(HeroKind.NUMBER), lit = false)).isEqualTo(Halo.Arc.GREY)
        assertThat(Halo.arc(above, lit = false)).isEqualTo(Halo.Arc.GREY)
        assertThat(Halo.knobDot(c, above, lit = false)).isEqualTo(c.amber)
        assertThat(Halo.arc(hero(HeroKind.NUMBER, 260.0, GlucoseRange.HIGH), lit = false)).isEqualTo(Halo.Arc.AMBER)
        assertThat(Halo.knobDot(c, hero(HeroKind.NUMBER), lit = true)).isEqualTo(c.mint)
        assertThat(Halo.knobDot(c, hero(HeroKind.NUMBER), lit = false)).isNotEqualTo(c.mint)
    }

    @Test
    fun `the arc's sweep gradient runs from 7,30 to the knob, also past 3 o'clock`() {
        // the scale passes 360 above about 207 mg/dL: the stops stay in order
        val b = haloSweep(Color.Blue, Color.Green, Halo.START, Halo.angle(280.0), androidx.compose.ui.geometry.Offset.Zero)
        assertThat(b).isNotNull()
        assertThat(Halo.angle(280.0)).isGreaterThan(360f)
    }

    @Test
    fun `words that need room make the ring grow, never get cut`() {
        val wide = boxes(HaloRing.DASHED, wordsW = 170f, wordsH = 46f, arrow = false, digitsW = 80f, size = 56f)
        val f = HaloGeometry.full(wide)
        assertThat(f.r).isGreaterThan(56f * Halo.R_SHARE)
        assertThat(HaloGeometry.fits(wide, f)).isTrue()
    }

    @Test
    fun `fit - the open ring shrinks first, then gives way to the bare number, whose words keep their size`() {
        val b = boxes(HaloRing.OPEN, wordsW = 60f, wordsH = 18f)
        val full = HaloGeometry.full(b)
        // a little less room: still the ring, smaller, the number at full size
        val shrunk = HaloGeometry.choose(b, full.height - 10f)
        assertThat(shrunk.ringed).isTrue()
        assertThat(shrunk.scale).isEqualTo(1f)
        assertThat(shrunk.r).isLessThan(full.r)
        assertThat(shrunk.r).isAtLeast(full.r * Halo.SHRINK - 1f)
        assertThat(shrunk.height).isAtMost(full.height - 10f)
        assertThat(HaloGeometry.fits(b, shrunk)).isTrue()
        // far less: the bare number (number and arrow on one line), at full size while it fits
        val bare = HaloGeometry.choose(b, 100f)
        assertThat(bare.ringed).isFalse()
        assertThat(bare.scale).isEqualTo(1f)
        assertThat(bare.height).isAtMost(100f)
        assertThat(bare.arrowDx).isGreaterThan(45f)
        // tighter still: the number goes down to the fit floor, the words do not shrink (they are not scaled)
        val floor = HaloGeometry.choose(b, 40f)
        assertThat(floor.ringed).isFalse()
        assertThat(floor.scale).isEqualTo(CalmFit.HERO_FLOOR_SCALE)
        assertThat(floor.height - floor.wordsTop).isEqualTo(18f)
    }

    @Test
    fun `fit - a safety ring never gives way, it packs and is then drawn smaller as a whole, as Family's LOW tile`() {
        listOf(HaloRing.CLOSED, HaloRing.FILLED, HaloRing.DASHED).forEach { ring ->
            val b = boxes(ring, wordsW = 50f, wordsH = 22f, arrow = ring != HaloRing.FILLED && ring != HaloRing.DASHED)
            val full = HaloGeometry.full(b)
            val tight = HaloGeometry.choose(b, full.height * 0.8f)
            assertWithMessage("$ring").that(tight.ringed).isTrue()
            assertWithMessage("$ring").that(tight.drawnHeight).isAtMost(full.height * 0.8f)
            assertWithMessage("$ring").that(HaloGeometry.fits(b, tight)).isTrue()
            // the number never shrinks inside its ring on its own (the words would outgrow it): the whole ring does
            assertWithMessage("$ring").that(tight.scale).isEqualTo(1f)
            assertWithMessage("$ring").that(HaloGeometry.choose(b, full.height * CalmFit.HERO_FLOOR_SCALE).whole).isLessThan(1f)
            // every height Family's fit may hand a hero (down to the floor share of the full one) is met
            listOf(CalmFit.HERO_COMFORT_SCALE, CalmFit.HERO_MIN_SCALE, CalmFit.HERO_FLOOR_SCALE).forEach { share ->
                val f = HaloGeometry.choose(b, full.height * share)
                assertWithMessage("$ring at $share").that(f.ringed).isTrue()
                assertWithMessage("$ring at $share").that(f.drawnHeight).isAtMost(full.height * share + 0.5f)
            }
            val none = HaloGeometry.choose(b, 10f)
            if (ring == HaloRing.DASHED) {
                // below its floor ring the dashed one gives way (next test); LOW and URGENT LOW never do
                assertWithMessage("$ring at no room").that(none.ringed).isFalse()
            } else {
                assertWithMessage("$ring at no room").that(none.ringed).isTrue()
                assertWithMessage("$ring at no room").that(none.whole).isEqualTo(CalmFit.HERO_FLOOR_SCALE)
            }
        }
    }

    @Test
    fun `fit - wide words in a safety ring pack into one centred stack before anything is drawn smaller`() {
        // German at font 1,3: "letzter Wert 14:12" over KEINE DATEN, no arrow, the 56 dp number
        val b = boxes(HaloRing.DASHED, wordsW = 135f, wordsH = 50f, arrow = false, digitsW = 80f, size = 56f)
        val full = HaloGeometry.full(b)
        val f = HaloGeometry.choose(b, full.height * 0.93f)
        assertThat(f.ringed).isTrue()
        assertThat(f.whole).isEqualTo(1f)
        assertThat(f.scale).isEqualTo(1f)
        assertThat(f.drawnHeight).isAtMost(full.height * 0.93f)
        assertThat(HaloGeometry.fits(b, f)).isTrue()
    }

    @Test
    fun `fit - a dashed ring that does not fit even at the floor gives way to the bare number, LOW and URGENT LOW never`() {
        // the stale words on one line under the bare number (as Family's meta line), stacked inside the ring
        val dashed = boxes(HaloRing.DASHED, wordsW = 135f, wordsH = 50f, arrow = false, digitsW = 80f, size = 56f).copy(bareWordsH = 26f)
        assertThat(HaloGeometry.floor(dashed).ringed).isFalse()
        val bare = HaloGeometry.choose(dashed, 90f)
        assertThat(bare.ringed).isFalse()
        assertThat(bare.drawnHeight).isAtMost(90f)
        assertThat(bare.height - bare.wordsTop).isEqualTo(26f)
        // with room for the ring at the floor it stays
        val tightRing = HaloGeometry.choose(dashed, HaloGeometry.full(dashed).height * 0.7f)
        assertThat(tightRing.ringed).isTrue()
        listOf(HaloRing.CLOSED, HaloRing.FILLED).forEach { ring ->
            val b = boxes(ring, wordsW = 135f, wordsH = 50f, arrow = false, size = 56f).copy(bareWordsH = 26f)
            assertWithMessage("$ring").that(HaloGeometry.choose(b, 40f).ringed).isTrue()
            assertWithMessage("$ring").that(HaloGeometry.floor(b).ringed).isTrue()
        }
    }

    @Test
    fun `the middle's model - min and max put its inferred floor on the smallest form A can draw`() {
        listOf(
            boxes(HaloRing.OPEN, wordsW = 60f, wordsH = 18f),
            boxes(HaloRing.CLOSED, wordsW = 40f, wordsH = 22f),
            boxes(HaloRing.FILLED, wordsW = 60f, wordsH = 40f, arrow = false),
            boxes(HaloRing.DASHED, wordsW = 135f, wordsH = 50f, arrow = false, digitsW = 80f, size = 56f).copy(bareWordsH = 26f)
        ).forEach { b ->
            val max = HaloGeometry.full(b).height
            val min = HaloGeometry.reportedMin(b)
            // MiddleRules.split: number = (max − min) / (1 − MIN), floor = min − number · (MIN − FLOOR)
            val inferred = min - (max - min) / (1f - CalmFit.HERO_MIN_SCALE) * (CalmFit.HERO_MIN_SCALE - CalmFit.HERO_FLOOR_SCALE)
            val floor = HaloGeometry.floor(b)
            assertWithMessage("${b.ring}").that(min).isLessThan(max)
            // the middle never hands A less than it can draw
            assertWithMessage("${b.ring}").that(inferred).isAtLeast(floor.drawnHeight - 0.5f)
            if (b.ring == HaloRing.DASHED) {
                // parked at its min (for the full curve) the dashed ring stays a ring
                assertWithMessage("dashed at its min").that(HaloGeometry.choose(b, min).ringed).isTrue()
            } else {
                assertWithMessage("${b.ring}").that(inferred).isWithin(0.5f).of(floor.drawnHeight)
            }
            // and A draws every height from that floor up within it
            listOf(floor.drawnHeight, (floor.drawnHeight + max) / 2f, min).forEach { h ->
                assertWithMessage("${b.ring} at $h").that(HaloGeometry.choose(b, h).drawnHeight).isAtMost(h + 0.5f)
            }
        }
        assertThat(HaloGeometry.floor(boxes(HaloRing.OPEN)).scale).isEqualTo(CalmFit.HERO_FLOOR_SCALE)
        assertThat(HaloGeometry.floor(boxes(HaloRing.CLOSED, wordsW = 40f, wordsH = 22f)).whole).isEqualTo(CalmFit.HERO_FLOOR_SCALE)
    }

    @Test
    fun `a closed ring holds every corner inside its stroke, an open one may let the words out through its open bottom`() {
        val closed = boxes(HaloRing.CLOSED, wordsW = 44f, wordsH = 22f)
        val f = HaloGeometry.full(closed)
        val limit = f.r - closed.stroke / 2f - closed.inset
        val wordsBottom = f.wordsTop + closed.wordsH - f.cy
        assertThat(hypot(closed.wordsW / 2f, wordsBottom)).isAtMost(limit)
        // the open ring: words below the tips, inside the 90 degree gap, fit without growing the ring
        val open = boxes(HaloRing.OPEN, wordsW = 70f, wordsH = 18f)
        val o = HaloGeometry.full(open)
        assertThat(o.r).isWithin(0.5f).of(open.rNom)
        assertThat(HaloGeometry.fits(open, o)).isTrue()
    }
}
