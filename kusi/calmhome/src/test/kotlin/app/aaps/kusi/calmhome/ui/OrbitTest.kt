package app.aaps.kusi.calmhome.ui

import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test

/**
 * C "Orbit" (C/SPEC round 2): the shape ladder of the alarms (calm open, LOW closed, URGENT LOW filled, old glucose
 * dashed; never colour alone, §7), the light (the highlight where light catches the rim at 10:30, only while lit, and
 * the base rim dying out toward the lower right) and the digits' weights. The ring's geometry with its satellites:
 * [OrbitRingTest], [OrbitRingGeometryTest].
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
        // a quarter of the circle is open, the light falls off evenly over 135 degrees on each side
        assertThat(Orbit.GAP_TO - Orbit.GAP_FROM).isEqualTo(90f)
        assertThat(Orbit.baseShare(Orbit.LIGHT_AT + 67.5f)).isWithin(1e-4f).of(0.5f)
        assertThat(Orbit.baseShare(Orbit.LIGHT_AT - 67.5f)).isWithin(1e-4f).of(0.5f)
        // the forms differ by shape: open, closed, filled, dashed (the dark rim is the calm one unlit)
        assertThat(OrbitRim.entries.map { it.form }.toSet()).containsExactly(HeroForm.CALM, HeroForm.LOW, HeroForm.URGENT, HeroForm.OLD)
        // and LOW is heavier as well (3 against 1,5 dp), but that is the second cue, not the first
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
        // never mint: the rim is grey-white (the light is the highlight, not a colour)
        listOf(Orbit.RIM, Orbit.HIGHLIGHT).forEach { col -> assertThat(col.green - col.red).isLessThan(0.1f) }
    }

    @Test
    fun `spec check 9 and review 1609 F4 - calm digits SemiBold like the watch, HIGH and above range open and unlit, alarms never lighter`() {
        val t = CalmStyles.ORBIT.hero
        val high = hero(HeroKind.NUMBER, 260.0, GlucoseRange.HIGH)
        val above = hero(HeroKind.NUMBER, 200.0, GlucoseRange.ABOVE)
        assertThat(Orbit.rim(high, banner = false)).isEqualTo(OrbitRim.OPEN)
        assertThat(Orbit.rim(above, banner = false)).isEqualTo(OrbitRim.OPEN)
        assertThat(Orbit.weight(OrbitRim.OPEN, high, t).weight).isAtLeast(500)
        assertThat(Orbit.weight(OrbitRim.OPEN, above, t).weight).isAtLeast(400)
        // the watch's active digits are tf600 (OrbitWatchface): SemiBold, no longer Light 300
        val calm = Orbit.weight(OrbitRim.OPEN, hero(HeroKind.NUMBER), t)
        assertThat(calm).isEqualTo(androidx.compose.ui.text.font.FontWeight.SemiBold)
        // a LOW or URGENT LOW number is never lighter than the calm one
        assertThat(Orbit.weight(OrbitRim.CLOSED, hero(HeroKind.LOW_TILE, 65.0, GlucoseRange.LOW), t).weight).isAtLeast(calm.weight)
        assertThat(Orbit.weight(OrbitRim.FILLED, hero(HeroKind.URGENT_BLOCK, 52.0, GlucoseRange.URGENT_LOW), t).weight).isAtLeast(calm.weight)
        assertThat(Orbit.weight(OrbitRim.DASHED, hero(HeroKind.STALE), t).weight).isAtLeast(400)
    }
}
