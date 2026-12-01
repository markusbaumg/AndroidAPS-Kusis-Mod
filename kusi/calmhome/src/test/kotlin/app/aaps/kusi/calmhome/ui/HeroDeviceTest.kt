package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.ContextRow
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test

/**
 * The redesign's hero device seam and the light's tokens (29 Nov 2026): the setting "Design" picks the device (D by
 * default), all four directions are built (the owner: "all, selectable"), the night palette keeps every contrast rule,
 * the open owner points are one constant each.
 */
class HeroDeviceTest {

    @Test
    fun `the hero device - D by default, all four built and drawn as themselves`() {
        assertThat(CalmHeroDevice.DEFAULT).isEqualTo(HeroDevice.D_LIT)
        assertThat(HeroDevice.D_LIT.built).isTrue()
        assertThat(CalmHeroDevice.drawn(HeroDevice.D_LIT)).isEqualTo(HeroDevice.D_LIT)
        assertThat(HeroDevice.A_HALO.built).isTrue()
        assertThat(CalmHeroDevice.drawn(HeroDevice.A_HALO)).isEqualTo(HeroDevice.A_HALO)
        assertThat(HeroDevice.B_CARD.built).isTrue()
        assertThat(CalmHeroDevice.drawn(HeroDevice.B_CARD)).isEqualTo(HeroDevice.B_CARD)
        assertThat(HeroDevice.C_ORBIT.built).isTrue()
        assertThat(CalmHeroDevice.drawn(HeroDevice.C_ORBIT)).isEqualTo(HeroDevice.C_ORBIT)
        assertThat(HeroDevice.entries.all { it.built }).isTrue()
    }

    @Test
    fun `each stored design maps to its device, an unknown value to Family`() {
        assertThat(HeroDevice.of("family")).isEqualTo(HeroDevice.D_LIT)
        assertThat(HeroDevice.of("halo")).isEqualTo(HeroDevice.A_HALO)
        assertThat(HeroDevice.of("glass")).isEqualTo(HeroDevice.B_CARD)
        assertThat(HeroDevice.of("orbit")).isEqualTo(HeroDevice.C_ORBIT)
        assertThat(HeroDevice.of("")).isEqualTo(HeroDevice.D_LIT)
        assertThat(HeroDevice.of("aurora")).isEqualTo(HeroDevice.D_LIT)
        assertThat(HeroDevice.of(null)).isEqualTo(HeroDevice.D_LIT)
        assertThat(HeroDevice.entries.map { it.value }).containsNoDuplicates()
    }

    private fun hero(kind: HeroKind, mgdl: Double? = 120.0, range: GlucoseRange? = GlucoseRange.IN_RANGE) =
        Hero(kind, mgdl, mmol = true, range = range, arrow = TrendArrow.FLAT, arrowGrey = false)

    @Test
    fun `one frame per state - the design's form, its words inside and the palette in one place`() {
        val calm = hero(HeroKind.NUMBER)
        val low = hero(HeroKind.LOW_TILE, 65.0, GlucoseRange.LOW)
        // Family: no frame of its own, the meta line under the number, the backdrop centred on the hero group
        HeroFrame.of(HeroDevice.D_LIT, calm, banner = false).let { f ->
            assertThat(listOf(f.ring, f.pane, f.orbit)).containsExactly(null, null, null)
            assertThat(f.ownsWords).isFalse()
            assertThat(f.reportsDigits).isFalse()
        }
        // the slots (CalmStyle): Family's now-dot keeps its halo while lit, its palette is the shared one
        assertThat(CalmStyles.of(HeroDevice.D_LIT).curve.nowDot).isEqualTo(NowDot.DOT)
        assertThat(CalmStyles.of(HeroDevice.D_LIT).colorsFor(CalmPalette.Dark)).isEqualTo(CalmPalette.Dark)
        // Halo: the ring with the words inside, its digits reported; no now-dot halo (A/SPEC R2.1)
        HeroFrame.of(HeroDevice.A_HALO, calm, banner = false).let { f ->
            assertThat(f.ring).isEqualTo(HaloRing.OPEN)
            assertThat(f.ownsWords).isTrue()
            assertThat(f.reportsDigits).isTrue()
        }
        // Halo's now-dot is the ring's knob
        assertThat(CalmStyles.of(HeroDevice.A_HALO).curve.nowDot).isEqualTo(NowDot.KNOB)
        // under an URGENT banner the calm ring stays compact (the fit lets it give way first, and it yields to the banner's
        // text); LOW stays closed
        HeroFrame.of(HeroDevice.A_HALO, calm, banner = true).let { f ->
            assertThat(f.ring).isEqualTo(HaloRing.OPEN)
            assertThat(f.yieldsToBanner).isTrue()
        }
        assertThat(HeroFrame.of(HeroDevice.A_HALO, low, banner = true).ring).isEqualTo(HaloRing.CLOSED)
        // Glass: the glucose glass in every state (distinct designs; two glasses, 1 Dec 2026: it stays under a red row and a
        // banner, so Glass stays itself); the palette's field is the aurora's ink
        HeroFrame.of(HeroDevice.B_CARD, calm, banner = false).let { f ->
            assertThat(f.pane).isEqualTo(GlassPane.CALM)
            assertThat(f.reportsDigits).isFalse()
        }
        assertThat(CalmStyles.of(HeroDevice.B_CARD).colorsFor(CalmPalette.Dark)).isEqualTo(GlassCard.screenColors(CalmPalette.Dark))
        HeroFrame.of(HeroDevice.B_CARD, calm, banner = false).let { f ->
            assertThat(f.pane).isEqualTo(GlassPane.CALM)
            assertThat(f.ownsWords).isTrue()
        }
        assertThat(HeroFrame.of(HeroDevice.B_CARD, low, banner = false).pane).isEqualTo(GlassPane.LOW)
        // Orbit: an orbit in every state, dark under a banner
        assertThat(HeroFrame.of(HeroDevice.C_ORBIT, calm, banner = true).orbit).isEqualTo(OrbitRim.DARK)
        assertThat(HeroFrame.of(HeroDevice.C_ORBIT, calm, banner = false).reportsDigits).isTrue()
        // a calm frame yields to the banner's AAPS text (A's compact ring, B's card, C's dark orbit); Halo's and Orbit's LOW
        // too, through the shared alarm form (review fix: the banner as whole as in Family); Glass's LOW tile and Family never
        assertThat(HeroFrame.of(HeroDevice.C_ORBIT, calm, banner = true).yieldsToBanner).isTrue()
        assertThat(HeroFrame.of(HeroDevice.C_ORBIT, low, banner = true).yieldsToBanner).isTrue()
        assertThat(HeroFrame.of(HeroDevice.C_ORBIT, low, banner = true).sharedAlarm).isTrue()
        assertThat(HeroFrame.of(HeroDevice.A_HALO, low, banner = true).yieldsToBanner).isTrue()
        assertThat(HeroFrame.of(HeroDevice.A_HALO, low, banner = false).sharedAlarm).isTrue()
        assertThat(HeroFrame.of(HeroDevice.A_HALO, calm, banner = true).sharedAlarm).isFalse()
        assertThat(HeroFrame.of(HeroDevice.B_CARD, low, banner = true).sharedAlarm).isFalse()
        assertThat(HeroFrame.of(HeroDevice.D_LIT, low, banner = true).sharedAlarm).isFalse()
        assertThat(HeroFrame.of(HeroDevice.A_HALO, calm, banner = true).yieldsToBanner).isTrue()
        assertThat(HeroFrame.of(HeroDevice.D_LIT, calm, banner = true).yieldsToBanner).isFalse()
        // Glass's calm and grey glucose glass stay under a banner and yield to its text (spec check 11); its LOW form never yields
        assertThat(HeroFrame.of(HeroDevice.B_CARD, calm, banner = true).yieldsToBanner).isTrue()
        assertThat(HeroFrame.of(HeroDevice.B_CARD, hero(HeroKind.STALE, 128.0), banner = true).yieldsToBanner).isTrue()
        assertThat(HeroFrame.of(HeroDevice.B_CARD, low, banner = true).yieldsToBanner).isFalse()
    }

    @Test
    fun `no data says dash dash in every design, never the old value, stale keeps its value struck`() {
        val f = CalmFormat(java.util.Locale.GERMAN) { "14:12" }
        // the mapper builds NO_DATA (30 min or older) with the old value (CalmStateMapper): it is never shown
        assertThat(heroNumberText(hero(HeroKind.NO_DATA, 128.0), f)).isEqualTo(NO_VALUE)
        assertThat(heroNumberText(hero(HeroKind.NO_DATA, null, null), f)).isEqualTo(NO_VALUE)
        assertThat(heroNumberText(hero(HeroKind.STALE, 128.0), f)).isEqualTo(f.glucose(128.0, mmol = true))
        assertThat(heroNumberText(hero(HeroKind.STALE, 128.0), f)).isNotEqualTo(NO_VALUE)
        assertThat(heroStrike(CalmPalette.Dark, hero(HeroKind.STALE, 128.0))).isEqualTo(CalmPalette.Dark.red)
        assertThat(heroStrike(CalmPalette.Dark, hero(HeroKind.NO_DATA, 128.0))).isNull()
        assertThat(heroTrend(hero(HeroKind.NO_DATA, 128.0))).isNull()
        assertThat(heroTrend(hero(HeroKind.STALE, 128.0))).isNull()
        assertThat(heroTrend(hero(HeroKind.NUMBER))).isEqualTo(TrendArrow.FLAT)
        // every design's old rung is grey (the strike is on top)
        listOf(HaloRing.DASHED.form, GlassPane.STALE.form, OrbitRim.DASHED.form).forEach { form ->
            assertThat(formDigitColor(CalmPalette.Dark, form, hero(HeroKind.NO_DATA, 128.0), CalmLight.Light.UNLIT)).isEqualTo(CalmPalette.Dark.text3)
        }
    }

    @Test
    fun `lit digits are the pale mint by day and at night, neutral when unlit, and never in the light palette`() {
        assertThat(HeroLight.PALE_MINT_DIGITS).isTrue()
        assertThat(CalmPalette.Dark.litDigits).isEqualTo(HeroLight.PALE_MINT)
        assertThat(CalmPalette.Night.litDigits).isEqualTo(HeroLight.PALE_MINT_NIGHT)
        assertThat(heroDigitColor(CalmPalette.Dark, CalmLight.Light.LIT)).isEqualTo(HeroLight.PALE_MINT)
        assertThat(heroDigitColor(CalmPalette.Dark, CalmLight.Light.UNLIT)).isEqualTo(CalmPalette.Dark.text)
        // the light palette has no light: neutral digits, no glow, no bloom, no glass (D drew dark and night only)
        assertThat(CalmPalette.Light.litDigits).isEqualTo(CalmPalette.Light.text)
        assertThat(CalmPalette.Light.glowAlpha).isEqualTo(0f)
        assertThat(CalmPalette.Light.bloomAlpha).isEqualTo(0f)
        assertThat(CalmPalette.Light.glass).isNull()
    }

    @Test
    fun `the bloom is 11 percent by day (8 percent is the fallback), 5 at night, the glow 30 and 16`() {
        assertThat(CalmPalette.Dark.bloomAlpha).isEqualTo(0.11f)
        assertThat(CalmPalette.Night.bloomAlpha).isEqualTo(0.05f)
        assertThat(CalmPalette.Dark.glowAlpha).isEqualTo(0.30f)
        assertThat(CalmPalette.Night.glowAlpha).isEqualTo(0.16f)
        assertThat(HeroLight.BLOOM_STOPS.size).isEqualTo(HeroLight.BLOOM_SHARES.size)
        assertThat(HeroLight.BLOOM_SHARES.last()).isEqualTo(0f)
        // the field is a day thing: none at night (AOD black)
        assertThat(CalmPalette.Dark.fieldCentre).isNotNull()
        assertThat(CalmPalette.Night.fieldCentre).isNull()
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun `the night palette keeps the contrast rules - text, text2 and text3 at 4,5, the 10 line at 3, the Stop ink at 4,5`() {
        val n = CalmPalette.Night
        listOf("text" to n.text, "text2" to n.text2, "text3" to n.text3, "litDigits" to n.litDigits, "red" to n.red, "amber" to n.amber)
            .forEach { (name, col) -> assertWithMessage(name).that(contrast(col, n.bg)).isAtLeast(4.5) }
        assertThat(contrast(n.bandEdge, n.bg)).isAtLeast(3.0)
        assertThat(contrast(n.bg, n.red)).isAtLeast(4.5)
        assertThat(contrast(CalmPalette.Dark.litDigits, CalmPalette.Dark.bg)).isAtLeast(4.5)
        // URGENT LOW keeps its deep fill at night
        assertThat(n.urgent).isEqualTo(CalmPalette.Dark.urgent)
    }
}
