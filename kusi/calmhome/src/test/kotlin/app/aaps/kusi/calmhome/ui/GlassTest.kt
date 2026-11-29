package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.ContextRow
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * B "Glass" (DISTINCT SPEC §6): the number zone's forms (never colour alone, §7), the read card that stays in every state
 * (Glass stays itself), the card's top anchor, the frost (the card, the tiles, the more solid capsule, the chips), the
 * aurora (always, dimmed at night, never a state hue), the status row's contrast over the aurora (spec check 2), and on
 * every ship fixture: a lit number is always the calm zone, the alarm shapes always show.
 */
class GlassTest {

    private fun hero(kind: HeroKind, mgdl: Double? = 120.0, range: GlucoseRange? = GlucoseRange.IN_RANGE, frozen: Boolean = false, arrow: TrendArrow? = TrendArrow.FLAT) =
        Hero(kind, mgdl, mmol = true, range = range, arrow = arrow, arrowGrey = false, frozen = frozen)

    private val calm = hero(HeroKind.NUMBER)
    private val high = hero(HeroKind.NUMBER, 250.0, GlucoseRange.HIGH)
    private val low = hero(HeroKind.LOW_TILE, 65.0, GlucoseRange.LOW)
    private val urgent = hero(HeroKind.URGENT_BLOCK, 52.0, GlucoseRange.URGENT_LOW)
    private val stale = hero(HeroKind.STALE)
    private val noData = hero(HeroKind.NO_DATA, null, null)
    private val frozen = hero(HeroKind.NUMBER, frozen = true)

    @Test
    fun `the zone's forms - calm in range and above, LOW tile, URGENT LOW block, grey when stale, no data or frozen`() {
        assertThat(GlassCard.pane(calm)).isEqualTo(GlassPane.CALM)
        assertThat(GlassCard.pane(high)).isEqualTo(GlassPane.CALM)
        assertThat(GlassCard.pane(low)).isEqualTo(GlassPane.LOW)
        assertThat(GlassCard.pane(urgent)).isEqualTo(GlassPane.URGENT)
        assertThat(GlassCard.pane(stale)).isEqualTo(GlassPane.STALE)
        assertThat(GlassCard.pane(noData)).isEqualTo(GlassPane.STALE)
        // re-panel 1603: a frozen value never looks fresh
        assertThat(GlassCard.pane(frozen)).isEqualTo(GlassPane.STALE)
        assertThat(GlassPane.entries.map { glassTag(it) }).containsNoDuplicates()
        assertThat(glassTag(GlassPane.LOW)).isEqualTo("calm_home_glass_low")
    }

    @Test
    fun `the card stays under a banner and a red row - the calm and grey zone yield to the banner's text, the alarms never`() {
        listOf(null, ContextRow.LoopNotRunning(null, 16), ContextRow.PodSuspended, ContextRow.Disconnected(null)).forEach { row ->
            listOf(false, true).forEach { banner ->
                val f = HeroFrame.of(HeroDevice.B_CARD, calm, banner)
                assertWithMessage("$row $banner").that(f.pane).isEqualTo(GlassPane.CALM)
                assertWithMessage("$row $banner").that(f.ownsWords).isTrue()
            }
        }
        assertThat(HeroFrame.of(HeroDevice.B_CARD, calm, banner = true).yieldsToBanner).isTrue()
        assertThat(HeroFrame.of(HeroDevice.B_CARD, stale, banner = true).yieldsToBanner).isTrue()
        assertThat(HeroFrame.of(HeroDevice.B_CARD, low, banner = true).yieldsToBanner).isFalse()
        assertThat(HeroFrame.of(HeroDevice.B_CARD, urgent, banner = true).yieldsToBanner).isFalse()
    }

    @Test
    fun `the read card - number, loop line and curve in one card, top-anchored, the plot inside it`() {
        val g = CalmStyles.GLASS.readGroup
        assertThat(g).isInstanceOf(ReadGroup.Card::class.java)
        g as ReadGroup.Card
        // X3: at most 24 dp above the card, the rest of the air under it
        assertThat(CardRules.airTop(air = 400, max = 24, share = g.airShare)).isEqualTo(24)
        assertThat(CardRules.airTop(air = 40, max = 24, share = g.airShare)).isEqualTo(12)
        assertThat(CardRules.airTop(air = 0, max = 24, share = g.airShare)).isEqualTo(0)
        // the plot sits inside the card's frost; the curve slot says so
        assertThat(CalmStyles.GLASS.curve.inset).isEqualTo(CurveInset.CARD)
        assertThat(g.insetStart.value).isAtLeast(12f)
        assertThat(g.padBottom.value).isAtLeast(8f)
        assertThat(GlassCard.RADIUS.value).isEqualTo(28f)
        // the zone: 26 / 14 dp around the number, 16 / 8 compact
        assertThat(GlassCard.ZONE_TOP.value).isGreaterThan(GlassCard.ZONE_TOP_COMPACT.value)
    }

    @Test
    fun `spec check 6 - the trend chip shows only with a trend, never on an old or missing value`() {
        assertThat(heroTrend(calm)).isNotNull()
        assertThat(heroTrend(stale)).isNull()
        assertThat(heroTrend(noData)).isNull()
        assertThat(heroTrend(hero(HeroKind.NUMBER, arrow = null))).isNull()
        assertThat(heroTrend(hero(HeroKind.NUMBER, arrow = TrendArrow.NONE))).isNull()
    }

    @Test
    fun `the frost - the card full, the chips at 60 percent, the capsule more solid, night halved, light white`() {
        val card = Frost.card(CalmPalette.Dark)
        val chip = Frost.of(CalmPalette.Dark, ControlRole.CHIP)
        val capsule = Frost.of(CalmPalette.Dark, ControlRole.CAPSULE)
        assertThat(chip.edge.alpha).isWithin(0.005f).of(card.edge.alpha * 0.6f)
        assertThat(capsule.smokeTop.alpha).isGreaterThan(card.smokeTop.alpha)
        assertThat(Frost.card(CalmPalette.Night).edge.alpha).isWithin(0.005f).of(card.edge.alpha * 0.5f)
        assertThat(Frost.card(CalmPalette.Light).frostTop).isEqualTo(Color.White.copy(alpha = 0.78f))
        // a locked tile: edge and highlight only
        assertThat(Frost.of(CalmPalette.Dark, ControlRole.BUTTON, fill = false).smokeTop.alpha).isEqualTo(0f)
        assertThat(Frost.of(CalmPalette.Dark, ControlRole.BUTTON, fill = false).edge).isEqualTo(card.edge)
        // the screen's field under the aurora; the safety tones are the shared ones (CalmStyle.colorsFor)
        assertThat(GlassCard.screenColors(CalmPalette.Dark).bg).isEqualTo(Color(0xFF090B12))
        assertThat(GlassCard.screenColors(CalmPalette.Night).bg).isEqualTo(Color.Black)
        assertThat(GlassCard.screenColors(CalmPalette.Light).bg).isEqualTo(Color(0xFFEEF1F6))
    }

    @Test
    fun `the aurora - always drawn (material), dimmed to a fifth at night, its own light tones, never a state hue`() {
        val day = BackdropLook.of(CalmPalette.Dark, CalmLight.Light.UNLIT)
        val night = BackdropLook.of(CalmPalette.Night, CalmLight.Light.UNLIT)
        val light = BackdropLook.of(CalmPalette.Light, CalmLight.Light.UNLIT)
        assertThat(GlassCard.AURORA_LAYERS).hasSize(3)
        GlassCard.AURORA_LAYERS.forEach { a ->
            val (dc, da) = a.tone(day)
            val (_, na) = a.tone(night)
            val (lc, la) = a.tone(light)
            assertThat(da).isGreaterThan(0f)
            assertThat(na).isWithin(0.001f).of(da * GlassCard.AURORA_NIGHT)
            assertThat(la).isGreaterThan(0f)
            assertThat(lc).isNotEqualTo(dc)
            // never red or amber: the aurora is no state
            assertThat(dc).isNotEqualTo(CalmPalette.Dark.red)
            assertThat(dc).isNotEqualTo(CalmPalette.Dark.amber)
        }
        assertThat(GlassCard.AURORA_NIGHT).isEqualTo(0.2f)
        // lit or not: the aurora is the field
        assertThat(CalmStyles.GLASS.background.field).isEqualTo(Backdrops.AURORA)
    }

    private fun over(top: Color, under: Color): Color {
        val a = top.alpha
        return Color(top.red * a + under.red * (1 - a), top.green * a + under.green * (1 - a), top.blue * a + under.blue * (1 - a), 1f)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** The brightest the aurora gets under the status row: its teal at full strength over the field (the row sits in its centre) */
    private fun brightestUnderRow(c: CalmColors): Color {
        val look = BackdropLook.of(c, CalmLight.Light.UNLIT)
        val (tone, alpha) = GlassCard.AURORA_LAYERS.first().tone(look)
        return over(tone.copy(alpha = alpha), GlassCard.screenColors(c).bg)
    }

    @Test
    fun `spec check 2 - the status row's red, amber, text2 and labels keep 4,5 to 1 over the aurora's brightest pixel`() {
        listOf("dark" to CalmPalette.Dark, "night" to CalmPalette.Night, "light" to CalmPalette.Light).forEach { (name, c) ->
            val f = Frost.of(c, ControlRole.CAPSULE)
            var under = brightestUnderRow(c)
            // the capsule's darkest and its brightest point: the top of each gradient (smoke + frost)
            under = over(f.smokeTop, under)
            under = over(f.frostTop, under)
            val sc = CalmStyles.GLASS.colorsFor(c)
            listOf("red" to sc.red, "amber" to sc.amber, "text2" to sc.text2, "text" to sc.text).forEach { (tone, col) ->
                assertWithMessage("$name $tone").that(contrast(col, under)).isAtLeast(4.5)
            }
        }
    }

    @Test
    fun `every ship fixture - a lit number is the calm zone, the alarm shapes always show`() {
        listOf(Locale.ENGLISH, Locale.GERMAN).forEach { l ->
            ShipFixtures.screens(l).forEach { s ->
                val state = CalmStateMapper.map(s.input)
                val pane = HeroFrame.of(HeroDevice.B_CARD, state.hero, banner = state.banner != null).pane
                val lit = CalmLight.lit(state)
                val name = "${l.language} ${s.name}: pane $pane, light ${CalmLight.of(state)}"
                assertWithMessage(name).that(pane).isNotNull()
                if (lit) assertWithMessage(name).that(pane).isEqualTo(GlassPane.CALM)
                when (state.hero.kind) {
                    HeroKind.LOW_TILE                -> assertWithMessage(name).that(pane).isEqualTo(GlassPane.LOW)
                    HeroKind.URGENT_BLOCK            -> assertWithMessage(name).that(pane).isEqualTo(GlassPane.URGENT)
                    // §7: stale, no data and frozen never look fresh
                    HeroKind.STALE, HeroKind.NO_DATA -> assertWithMessage(name).that(pane).isEqualTo(GlassPane.STALE)
                    HeroKind.NUMBER                  -> if (state.hero.frozen) assertWithMessage(name).that(pane).isEqualTo(GlassPane.STALE)
                }
            }
        }
    }
}
