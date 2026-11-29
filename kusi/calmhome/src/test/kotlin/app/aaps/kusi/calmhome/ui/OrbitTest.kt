package app.aaps.kusi.calmhome.ui

import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import kotlin.math.hypot

/**
 * C "Orbit" (C/SPEC round 2): the shape ladder of the alarms (calm open, LOW closed, URGENT LOW filled, old glucose
 * dashed; never colour alone, §7), the light (the highlight where light catches the rim at 10:30, only while lit, and
 * the base rim dying out toward the lower right), and the fit on A's measured geometry with the orbit's metrics (a
 * closed rim, the stack centred): the calm orbit gives way early, LOW and URGENT LOW never, the dashed orbit last.
 */
class OrbitTest {

    private fun hero(kind: HeroKind, mgdl: Double? = 120.0, range: GlucoseRange? = GlucoseRange.IN_RANGE, frozen: Boolean = false) =
        Hero(kind, mgdl, mmol = true, range = range, arrow = TrendArrow.FLAT, arrowGrey = false, frozen = frozen)

    private val low = hero(HeroKind.LOW_TILE, 65.0, GlucoseRange.LOW)
    private val urgent = hero(HeroKind.URGENT_BLOCK, 52.0, GlucoseRange.URGENT_LOW)

    @Test
    fun `the shape ladder - calm open, LOW closes, URGENT LOW fills, stale no data and frozen dash`() {
        assertThat(Orbit.rim(hero(HeroKind.NUMBER), banner = false)).isEqualTo(OrbitRim.OPEN)
        assertThat(Orbit.rim(hero(HeroKind.NUMBER, 250.0, GlucoseRange.HIGH), banner = false)).isEqualTo(OrbitRim.OPEN)
        assertThat(Orbit.rim(low, banner = false)).isEqualTo(OrbitRim.CLOSED)
        assertThat(Orbit.rim(urgent, banner = false)).isEqualTo(OrbitRim.FILLED)
        assertThat(Orbit.rim(hero(HeroKind.STALE), banner = false)).isEqualTo(OrbitRim.DASHED)
        assertThat(Orbit.rim(hero(HeroKind.NO_DATA, null, null), banner = false)).isEqualTo(OrbitRim.DASHED)
        // re-panel 1603: a frozen value never looks fresh
        assertThat(Orbit.rim(hero(HeroKind.NUMBER, frozen = true), banner = false)).isEqualTo(OrbitRim.DASHED)
        assertThat(orbitTag(OrbitRim.CLOSED)).isEqualTo("calm_home_orbit_closed")
    }

    @Test
    fun `with an URGENT banner the calm orbit goes dark, the safety shapes stay`() {
        assertThat(Orbit.rim(hero(HeroKind.NUMBER), banner = true)).isEqualTo(OrbitRim.DARK)
        assertThat(Orbit.rim(low, banner = true)).isEqualTo(OrbitRim.CLOSED)
        assertThat(Orbit.rim(urgent, banner = true)).isEqualTo(OrbitRim.FILLED)
        assertThat(Orbit.rim(hero(HeroKind.STALE), banner = true)).isEqualTo(OrbitRim.DASHED)
        assertThat(Orbit.rim(hero(HeroKind.NUMBER, frozen = true), banner = true)).isEqualTo(OrbitRim.DASHED)
    }

    @Test
    fun `LOW differs from calm by shape, not weight - the calm rim is open at the lower right, the LOW ring closed`() {
        // the round-1 safety finding: calm and LOW were the same closed circle. Now the calm (and the dark) rim has no
        // rim at all on its open side, the lower right, while it is brightest at 10:30
        assertThat(Orbit.baseShare(Orbit.LIGHT_AT)).isEqualTo(1f)
        listOf(10f, 45f, 80f).forEach { deg ->
            assertWithMessage("$deg").that(Orbit.baseShare(deg)).isEqualTo(0f)
            assertWithMessage("$deg").that(Orbit.onOpenSide(deg)).isTrue()
        }
        assertThat(Orbit.onOpenSide(Orbit.LIGHT_AT)).isFalse()
        assertThat(Orbit.onOpenSide(270f)).isFalse()
        // the dark lens (an URGENT banner: the light off) is the calm lens unlit: the same open side, the socket, no moon
        assertThat(Orbit.policy(OrbitRim.DARK)).isEqualTo(Orbit.policy(OrbitRim.OPEN))
        // a quarter of the circle is open, the light falls off evenly over 135 degrees on each side
        assertThat(Orbit.GAP_TO - Orbit.GAP_FROM).isEqualTo(90f)
        assertThat(Orbit.baseShare(Orbit.LIGHT_AT + 67.5f)).isWithin(1e-4f).of(0.5f)
        assertThat(Orbit.baseShare(Orbit.LIGHT_AT - 67.5f)).isWithin(1e-4f).of(0.5f)
        // the forms differ: five shapes, the calm one alone gives way early (the fit), LOW and URGENT LOW never
        assertThat(OrbitRim.entries.map { Orbit.policy(it) }.toSet()).containsExactly(HaloRing.OPEN, HaloRing.CLOSED, HaloRing.FILLED, HaloRing.DASHED)
        assertThat(Orbit.policy(OrbitRim.CLOSED)).isEqualTo(HaloRing.CLOSED)
        assertThat(Orbit.policy(OrbitRim.FILLED)).isEqualTo(HaloRing.FILLED)
        // and LOW is heavier as well (3 against 1,5 dp), but that is the second cue, not the first
        assertThat(Orbit.metrics(OrbitRim.CLOSED).stroke).isEqualTo(Orbit.LOW_STROKE)
        assertThat(Orbit.LOW_STROKE.value).isAtLeast(2 * Orbit.STROKE.value)
    }

    @Test
    fun `the light - the highlight peaks at 10,30 and fades to 0 at both ends, only on the dark field`() {
        assertThat(Orbit.highlightShare(Orbit.LIGHT_AT)).isEqualTo(1f)
        assertThat(Orbit.highlightShare(Orbit.HIGHLIGHT_FROM)).isEqualTo(0f)
        assertThat(Orbit.highlightShare(Orbit.HIGHLIGHT_FROM + Orbit.HIGHLIGHT_SWEEP)).isEqualTo(0f)
        assertThat(Orbit.highlightShare(45f)).isEqualTo(0f)
        // 255 → 15 degrees clockwise from 12 (C/SPEC §11) = Compose 165 → 285, centred on 225 (10:30)
        assertThat(Orbit.HIGHLIGHT_FROM + Orbit.HIGHLIGHT_SWEEP / 2f).isEqualTo(Orbit.LIGHT_AT)
        // DISTINCT SPEC §7: the highlight 62 % (night 30 %; the light palette its ink at 62 %), the base 34 % (night 20 %)
        assertThat(Orbit.highlightAlpha(CalmPalette.Dark)).isEqualTo(0.62f)
        assertThat(Orbit.highlightAlpha(CalmPalette.Night)).isEqualTo(0.30f)
        assertThat(Orbit.highlightAlpha(CalmPalette.Light)).isEqualTo(0.62f)
        assertThat(Orbit.baseAlpha(CalmPalette.Dark)).isEqualTo(0.34f)
        assertThat(Orbit.baseAlpha(CalmPalette.Night)).isEqualTo(0.20f)
        // the sweep's stops: the peak at 10:30, nothing on the open side
        val stops = Orbit.sweepStops(Orbit.RIM, Orbit.BASE_ALPHA, Orbit::baseShare)
        assertThat(stops.first().first).isEqualTo(0f)
        assertThat(stops.last().first).isEqualTo(1f)
        assertThat(stops.first { it.first == Orbit.LIGHT_AT / 360f }.second.alpha).isWithin(0.01f).of(Orbit.BASE_ALPHA)
        assertThat(stops.first { it.first == 45f / 360f }.second.alpha).isEqualTo(0f)
        // never mint: the rim is grey-white (the light is the highlight, not a colour); the moon alone is mint, only while lit
        listOf(Orbit.RIM, Orbit.HIGHLIGHT).forEach { col -> assertThat(col.green - col.red).isLessThan(0.1f) }
        assertThat(OrbitInk.socketFill(CalmPalette.Dark).let { it.green - it.red }).isLessThan(0.1f)
    }

    @Test
    fun `spec check 9 - HIGH and above range keep the open unlit lens, amber digits at 500 and 400, alarms never thin`() {
        val t = CalmStyles.ORBIT.hero
        val high = hero(HeroKind.NUMBER, 260.0, GlucoseRange.HIGH)
        val above = hero(HeroKind.NUMBER, 200.0, GlucoseRange.ABOVE)
        assertThat(Orbit.rim(high, banner = false)).isEqualTo(OrbitRim.OPEN)
        assertThat(Orbit.rim(above, banner = false)).isEqualTo(OrbitRim.OPEN)
        assertThat(Orbit.weight(OrbitRim.OPEN, high, t).weight).isAtLeast(500)
        assertThat(Orbit.weight(OrbitRim.OPEN, above, t).weight).isAtLeast(400)
        assertThat(Orbit.weight(OrbitRim.OPEN, hero(HeroKind.NUMBER), t)).isEqualTo(androidx.compose.ui.text.font.FontWeight.Light)
        assertThat(Orbit.weight(OrbitRim.CLOSED, hero(HeroKind.LOW_TILE, 65.0, GlucoseRange.LOW), t).weight).isAtLeast(500)
        assertThat(Orbit.weight(OrbitRim.FILLED, hero(HeroKind.URGENT_BLOCK, 52.0, GlucoseRange.URGENT_LOW), t).weight).isAtLeast(500)
        assertThat(Orbit.weight(OrbitRim.DASHED, hero(HeroKind.STALE), t).weight).isAtLeast(400)
    }

    // ---- geometry, in dp-like px at density 1: Orbit's 84 dp number, its 30 dp arrow, words of one or two lines

    private fun boxes(rim: OrbitRim, wordsW: Float = 0f, wordsH: Float = 0f, arrow: Boolean = true, digitsW: Float = 110f, size: Float = 84f, base: Float = 84f): HaloBoxes {
        val m = Orbit.metrics(rim)
        return HaloBoxes(
            ring = Orbit.policy(rim),
            digitsW = digitsW, digitsH = size,
            arrowW = if (arrow) size * Orbit.ARROW_SHARE else 0f, arrowH = if (arrow) size * Orbit.ARROW_SHARE else 0f,
            wordsW = wordsW, wordsH = wordsH,
            rNom = base * Orbit.share(rim),
            maxR = 344f / 2f - m.pad.value - m.cut.value,
            inset = m.inset.value, pad = m.pad.value, stroke = m.stroke.value, knobCut = m.cut.value,
            gapArrow = m.gapArrow.value, gapWords = m.gapWords.value, gapBare = m.gapBare.value, arrowGap = 5f,
            openBottom = m.openBottom, centred = m.centred
        )
    }

    @Test
    fun `every orbit is a closed rim around one centred stack`() {
        OrbitRim.entries.forEach { rim ->
            val m = Orbit.metrics(rim)
            assertWithMessage("$rim").that(m.openBottom).isFalse()
            assertWithMessage("$rim").that(m.centred).isTrue()
        }
    }

    @Test
    fun `S1 - the full lens is R 106 around an 84 dp number, number and arrow one stack centred in it`() {
        val b = boxes(OrbitRim.OPEN)
        val f = HaloGeometry.full(b)
        assertThat(f.ringed).isTrue()
        assertThat(f.scale).isEqualTo(1f)
        assertThat(f.r).isWithin(0.5f).of(106f)
        assertThat(f.digitsCy).isLessThan(f.cy)
        assertThat(f.arrowCy).isGreaterThan(f.cy)
        // the stack (number, 6 dp, arrow) is centred on the lens's centre
        val top = f.digitsCy - 42f
        val bottom = f.arrowCy + b.arrowH / 2f
        assertThat((top + bottom) / 2f).isWithin(0.5f).of(f.cy)
        assertThat(HaloGeometry.fits(b, f)).isTrue()
        // the lens zone: 8 dp pad, the moon's cut, the lens, 8 dp pad
        assertThat(f.height).isWithin(2f).of(8f + Orbit.CUT.value + 212f + Orbit.HIGHLIGHT_STROKE.value / 2f + 8f)
    }

    /**
     * The renders' real boxes (xhdpi, in dp): the digits' text line box is 1,17 × the size (75 dp at 64), "7,1" 86 dp
     * wide, "14,0" 121,5, the URGENT LOW line "2,9 ↓" 118; HIGH 50 × 19, LOW 45,5 × 19, URGENT LOW 104 × 19 (106,5 × 24
     * in German at font 1,3)
     */
    private fun real(rim: OrbitRim, digitsW: Float, wordsW: Float = 0f, wordsH: Float = 0f, arrow: Boolean = true) =
        boxes(rim, wordsW = wordsW, wordsH = wordsH, arrow = arrow, digitsW = digitsW).copy(digitsH = 84f * 75f / 64f, digitsEm = 84f)

    @Test
    fun `the lens is the same at 7,1 and at 14,0 with its HIGH pill - R 106, never a gauge that swells`() {
        // review M2: the line box's corners grew the orbit to R 97,5 at 14,0; the fit tests the digits' ink, and a centred
        // stack slides a little lower so a wide number clears the rim
        listOf(
            "S1 7,1" to real(OrbitRim.OPEN, 113f),
            "S1a 7,1 + 8 min ago" to real(OrbitRim.OPEN, 113f, 70f, 18f),
            "S2 14,0 + HIGH" to real(OrbitRim.OPEN, 159.5f, 50f, 19f),
            "S3 3,6 + LOW" to real(OrbitRim.CLOSED, 113f, 45.5f, 19f)
        ).forEach { (name, b) ->
            val f = HaloGeometry.full(b)
            assertWithMessage(name).that(f.r).isWithin(0.5f).of(106f)
            assertWithMessage(name).that(HaloGeometry.fits(b, f)).isTrue()
        }
        // S2's stack sits a little lower than centred, its HIGH pill still inside the rim
        val s2 = real(OrbitRim.OPEN, 159.5f, 50f, 19f)
        val f = HaloGeometry.full(s2)
        val limit = f.r - s2.stroke / 2f - s2.inset
        assertThat(hypot(25f, f.wordsTop + 19f - f.cy)).isAtMost(limit)
    }

    @Test
    fun `URGENT LOW - the disc hugs the number and its pill at R 104`() {
        listOf(real(OrbitRim.FILLED, 155f, 104f, 19f, arrow = false), real(OrbitRim.FILLED, 155f, 106.5f, 24f, arrow = false)).forEach { b ->
            val f = HaloGeometry.full(b)
            assertWithMessage("${b.wordsW}").that(f.r).isAtMost(104.5f)
            assertWithMessage("${b.wordsW}").that(HaloGeometry.fits(b, f)).isTrue()
        }
    }

    @Test
    fun `URGENT LOW - the disc is R 104 around the 84 dp number, its words inside`() {
        val b = boxes(OrbitRim.FILLED, wordsW = 120f, wordsH = 30f, arrow = false, digitsW = 160f)
        val f = HaloGeometry.full(b)
        assertThat(f.r).isAtLeast(104f - 0.5f)
        assertThat(HaloGeometry.fits(b, f)).isTrue()
    }

    @Test
    fun `a closed rim holds every corner inside its stroke - words never leave through the open side`() {
        val b = boxes(OrbitRim.OPEN, wordsW = 110f, wordsH = 18f)
        val f = HaloGeometry.full(b)
        val limit = f.r - b.stroke / 2f - b.inset
        val wordsBottom = f.wordsTop + b.wordsH - f.cy
        assertThat(hypot(b.wordsW / 2f, wordsBottom)).isAtMost(limit)
        // words that need room make the orbit grow, never get cut
        val wide = boxes(OrbitRim.DASHED, wordsW = 205f, wordsH = 46f, arrow = false, digitsW = 80f, size = 64f)
        val w = HaloGeometry.full(wide)
        assertThat(w.r).isGreaterThan(84f * Orbit.R_SHARE)
        assertThat(HaloGeometry.fits(wide, w)).isTrue()
    }

    @Test
    fun `fit - the calm and the dark orbit shrink, then give way to the compact number (C fit step 3)`() {
        // the calm orbit around 6,4 has room to shrink before it gives way
        val open = boxes(OrbitRim.OPEN)
        val full = HaloGeometry.full(open)
        val shrunk = HaloGeometry.choose(open, full.height - 10f)
        assertThat(shrunk.ringed).isTrue()
        assertThat(shrunk.r).isLessThan(full.r)
        assertThat(shrunk.height).isAtMost(full.height - 10f)
        assertThat(HaloGeometry.fits(open, shrunk)).isTrue()
        // the dark lens (R 82 around the 64 dp number) hugs it already
        listOf(open, boxes(OrbitRim.DARK, digitsW = 80f, size = 64f, base = 64f), boxes(OrbitRim.OPEN, wordsW = 60f, wordsH = 18f)).forEach { b ->
            val rim = b.ring
            assertWithMessage("$rim").that(HaloGeometry.fits(b, HaloGeometry.full(b))).isTrue()
            val compact = HaloGeometry.choose(b, 100f)
            assertWithMessage("$rim").that(compact.ringed).isFalse()
            assertWithMessage("$rim").that(compact.drawnHeight).isAtMost(100f)
            // the number and the arrow on one line
            assertWithMessage("$rim").that(compact.arrowDx).isGreaterThan(40f)
            assertWithMessage("$rim").that(HaloGeometry.choose(b, 30f).scale).isEqualTo(CalmFit.HERO_FLOOR_SCALE)
        }
    }

    @Test
    fun `fit - LOW and URGENT LOW never give way, the dashed orbit only as the last step`() {
        listOf(OrbitRim.CLOSED, OrbitRim.FILLED).forEach { rim ->
            val b = boxes(rim, wordsW = 60f, wordsH = 22f, arrow = rim == OrbitRim.CLOSED)
            val full = HaloGeometry.full(b)
            listOf(CalmFit.HERO_COMFORT_SCALE, CalmFit.HERO_MIN_SCALE, CalmFit.HERO_FLOOR_SCALE).forEach { share ->
                val f = HaloGeometry.choose(b, full.height * share)
                assertWithMessage("$rim at $share").that(f.ringed).isTrue()
                assertWithMessage("$rim at $share").that(f.drawnHeight).isAtMost(full.height * share + 0.5f)
            }
            assertWithMessage("$rim at no room").that(HaloGeometry.choose(b, 10f).ringed).isTrue()
            assertWithMessage("$rim floor").that(HaloGeometry.floor(b).ringed).isTrue()
        }
        val dashed = boxes(OrbitRim.DASHED, wordsW = 135f, wordsH = 50f, arrow = false, digitsW = 80f, size = 56f).copy(bareWordsH = 26f)
        assertThat(HaloGeometry.choose(dashed, HaloGeometry.full(dashed).height * 0.7f).ringed).isTrue()
        assertThat(HaloGeometry.choose(dashed, 90f).ringed).isFalse()
    }

    @Test
    fun `the middle's model - min and max never hand the orbit less than it can draw`() {
        listOf(
            boxes(OrbitRim.OPEN, wordsW = 60f, wordsH = 18f),
            boxes(OrbitRim.DARK, size = 64f, base = 64f),
            boxes(OrbitRim.CLOSED, wordsW = 40f, wordsH = 22f),
            boxes(OrbitRim.FILLED, wordsW = 120f, wordsH = 40f, arrow = false, digitsW = 160f),
            boxes(OrbitRim.DASHED, wordsW = 135f, wordsH = 50f, arrow = false, digitsW = 80f, size = 56f).copy(bareWordsH = 26f)
        ).forEach { b ->
            val max = HaloGeometry.full(b).height
            val min = HaloGeometry.reportedMin(b)
            val inferred = min - (max - min) / (1f - CalmFit.HERO_MIN_SCALE) * (CalmFit.HERO_MIN_SCALE - CalmFit.HERO_FLOOR_SCALE)
            val floor = HaloGeometry.floor(b)
            assertWithMessage("${b.ring}").that(min).isLessThan(max)
            assertWithMessage("${b.ring}").that(inferred).isAtLeast(floor.drawnHeight - 0.5f)
            listOf(floor.drawnHeight, (floor.drawnHeight + max) / 2f, min).forEach { h ->
                assertWithMessage("${b.ring} at $h").that(HaloGeometry.choose(b, h).drawnHeight).isAtMost(h + 0.5f)
            }
        }
    }
}
