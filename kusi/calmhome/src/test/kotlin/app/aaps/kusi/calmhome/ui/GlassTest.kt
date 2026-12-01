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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * B "Glass" (DISTINCT SPEC §6; two glasses, 1 Dec 2026): the glucose glass's forms (never colour alone, §7), the two
 * glasses that stay in every state (Glass stays itself), their geometry and the room order ([GlassRules]), the frost (the
 * glasses, the tiles, the more solid capsule, the chips), the words' contrast over the aurora's brightest pixel, the
 * bloom inside G1, the aurora (always, dimmed at night, never a state hue), the status row's contrast over the aurora
 * (spec check 2), and on every ship fixture: a lit number is always the calm form, the alarm shapes always show.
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
    fun `two glasses - gutter to gutter, radius 24, 12 dp apart (8 under a banner), the plot inside G2`() {
        val g = CalmStyles.GLASS.readGroup
        assertThat(g).isInstanceOf(ReadGroup.Glasses::class.java)
        g as ReadGroup.Glasses
        assertThat(GlassCard.RADIUS.value).isEqualTo(24f)
        assertThat(g.gap.value).isEqualTo(12f)
        assertThat(g.gapBanner.value).isEqualTo(8f)
        assertThat(g.airMax.value).isEqualTo(12f)
        assertThat(g.growMax.value).isEqualTo(32f)
        assertThat(g.valueComfort.value).isEqualTo(260f)
        assertThat(CalmStyles.GLASS.curve.valueMax.value).isEqualTo(330f)
        // the plot inside G2: 16 / 8 dp from its sides; with the plot's own 8 dp right inset the band ends 16 dp from G2's
        // right edge, as it starts 16 dp from its left
        assertThat(g.insetStart.value).isEqualTo(16f)
        assertThat(g.insetEnd.value + CurveMetrics.RIGHT_INSET.value).isEqualTo(g.insetStart.value)
        assertThat(g.padTop.value).isEqualTo(12f)
        assertThat(g.padBottom.value).isEqualTo(10f)
        assertThat(g.summaryPad.value).isEqualTo(10f)
        // review fix: the tight form's pads, tried before the summary glass
        assertThat(g.padTight.value).isEqualTo(6f)
        assertThat(CalmStyles.GLASS.curve.inset).isEqualTo(CurveInset.CARD)
        assertThat(CalmStyles.GLASS.curve.scale).isEqualTo(CurveScale.CHIP_HOURS)
        // G1's pads: 20 / 18 calm, 14 / 12 compact, 18 / 16 alarm; the words 8 dp under the number; with the loop line 8
        assertThat(GlassZonePads.of(alarm = false, compact = false)).isEqualTo(GlassZonePads(20.dp, 18.dp, 8.dp, 6.dp, 18.dp))
        assertThat(GlassZonePads.of(alarm = false, compact = true)).isEqualTo(GlassZonePads(14.dp, 12.dp, 6.dp, 4.dp, 18.dp))
        assertThat(GlassZonePads.of(alarm = true, compact = true)).isEqualTo(GlassZonePads(18.dp, 16.dp, 8.dp, 8.dp, 18.dp))
        assertThat(GlassZonePads.of(alarm = false, compact = false, line = true).bottom.value).isEqualTo(8f)
        assertThat(GlassCard.WORDS_GAP.value).isEqualTo(8f)
        // the heights: 20 + 72 + 8 + 18 (the words at font 1,0) + 18 = 136 dp; compact without words 14 + 56 + 12 = 82
        assertThat(GlassCard.ZONE_TOP.value + 72f + GlassCard.WORDS_GAP.value + 18f + GlassCard.ZONE_BOTTOM.value).isEqualTo(136f)
        assertThat(GlassCard.ZONE_TOP_COMPACT.value + 56f + GlassCard.ZONE_BOTTOM_COMPACT.value).isEqualTo(82f)
    }

    @Test
    fun `G2's chrome - 66 dp at font 1,0 and about 73 at 1,3, the full minimum 154 and about 161 dp`() {
        val g = CalmStyles.GLASS.readGroup as ReadGroup.Glasses
        val frame = CalmStyles.GLASS.curve
        // font 1,0: 4 + 2 + 16 (lane) + 4 + 18 (scale row) + 12 + 10; at 1,3 the lane and the row follow the caption's
        // line (Android's non-linear font scale: 14 sp at 1,3 is 18,8 dp, so 73,6 rather than the linear 72,4)
        listOf(1f, 1.3f).forEach { font ->
            val d = Density(1f, font)
            val line = with(d) { CalmType.CAPTION_LINE.toDp().value }
            val chrome = 4f + 2f + maxOf(16f, line) + 4f + (line + 4f) + 12f + 10f
            if (font == 1f) assertThat(chrome).isWithin(0.05f).of(66f)
            else assertThat(chrome).isIn(com.google.common.collect.Range.closed(72.3f, 73.7f))
            val all = CurveMetrics.plotChrome(d, frame).value + g.padTop.value + g.padBottom.value
            assertWithMessage("font $font").that(all).isWithin(0.05f).of(chrome)
            assertWithMessage("font $font").that(CurveMetrics.box(d, frame, CurveMetrics.VALUE_MIN).value + g.padTop.value + g.padBottom.value).isWithin(0.05f).of(chrome + 88f)
        }
        // the scale row: 18 dp at 1,0; Family, Halo and Orbit have none (their chrome as before)
        assertThat(CurveMetrics.scaleRow(Density(1f, 1f)).value).isWithin(0.01f).of(18f)
        listOf(CalmStyles.FAMILY, CalmStyles.HALO, CalmStyles.ORBIT).forEach { st ->
            assertThat(st.curve.scale).isEqualTo(CurveScale.NONE)
            assertThat(CurveMetrics.plotChrome(Density(2.8125f, 1f), st.curve)).isEqualTo(CurveMetrics.plotChrome(Density(2.8125f, 1f)))
            assertThat(CurveMetrics.fullMinPx(Density(2.8125f, 1.3f), st.curve)).isEqualTo(CurveMetrics.fullMinPx(Density(2.8125f, 1.3f), st.curve.valueMin))
        }
    }

    @Test
    fun `the room order - G1 grows 32 dp, then 12 dp of air above it, then the value area to 330, the rest inside G2`() {
        // px = dp here; G2's pads 22, the chrome 44 at font 1,0 (66 with the pads): the comfort box 304, the cap 374
        val pads = 22
        val comfortBox = 260 + 44
        val maxBox = 330 + 44
        // below the comfort size: G2 takes it all, nothing above G1
        assertThat(GlassRules.room(300, pads, comfortBox, maxBox, airMax = 12)).isEqualTo(GlassRoom(airTop = 0, glass = 300, box = 278, inside = 0))
        // the S24 (spec §2): 53 dp beyond the comfort G2, G1 took 32 of it; 21 left: 12 above G1, 9 to the value area (269)
        assertThat(GlassRules.grow(53, 32, banner = false)).isEqualTo(32)
        assertThat(GlassRules.room(326 + 21, pads, comfortBox, maxBox, airMax = 12)).isEqualTo(GlassRoom(airTop = 12, glass = 335, box = 269 + 44, inside = 0))
        // a tall screen: the value area to 330, the rest inside G2 above the plot (never a void under it)
        assertThat(GlassRules.room(326 + 12 + 70 + 40, pads, comfortBox, maxBox, airMax = 12)).isEqualTo(GlassRoom(airTop = 12, glass = 326 + 70 + 40, box = maxBox, inside = 40))
        // under a banner: G1 does not grow, no air above it
        assertThat(GlassRules.grow(53, 32, banner = true)).isEqualTo(0)
        assertThat(GlassRules.room(400, pads, comfortBox, maxBox, airMax = 0).airTop).isEqualTo(0)
        assertThat(GlassRules.grow(20, 32, banner = false)).isEqualTo(20)
    }

    @Test
    fun `the bloom stays inside G1 - 240 x 112 dp on the digits, 14 percent by day, never a cut edge at G1's top`() {
        assertThat(GlassCard.BLOOM_W.value).isEqualTo(240f)
        assertThat(GlassCard.BLOOM_H.value).isEqualTo(112f)
        assertThat(GlassCard.bloomAlpha(CalmPalette.Dark)).isEqualTo(0.14f)
        assertThat(GlassCard.bloomAlpha(CalmPalette.Night)).isEqualTo(0.06f)
        assertThat(GlassCard.bloomAlpha(CalmPalette.Light)).isEqualTo(0.08f)
        // the digits' centre 20 + 36 dp under G1's top: the ellipse's top edge (ry 56) is G1's top, its bottom inside G1
        val centre = GlassCard.ZONE_TOP.value + 72f / 2f
        assertThat(centre - GlassCard.BLOOM_H.value / 2f).isAtLeast(0f)
        assertThat(centre + GlassCard.BLOOM_H.value / 2f).isAtMost(136f)
        assertThat(GlassCard.BLOOM_W.value).isAtMost(344f)
    }

    @Test
    fun `the scale row - full clock hours every 1, 3 and 6 h, a label left out near the chip, another label or now`() {
        val zone = java.util.TimeZone.getTimeZone("Europe/Zurich")
        val cal = java.util.Calendar.getInstance(zone).apply { clear(); set(2026, java.util.Calendar.DECEMBER, 1, 14, 32, 0) }
        val now = cal.timeInMillis
        val h = 3_600_000L
        val ticks3 = hourTicks(now - 3 * h, now + 5 * 60_000L, app.aaps.kusi.calmhome.model.CurveRange.H3, zone)
        assertThat(ticks3.map { java.util.Calendar.getInstance(zone).apply { timeInMillis = it }.get(java.util.Calendar.HOUR_OF_DAY) }).containsExactly(12, 13, 14).inOrder()
        val ticks12 = hourTicks(now - 12 * h, now, app.aaps.kusi.calmhome.model.CurveRange.H12, zone)
        assertThat(ticks12.map { java.util.Calendar.getInstance(zone).apply { timeInMillis = it }.get(java.util.Calendar.HOUR_OF_DAY) }).containsExactly(3, 6, 9, 12).inOrder()
        val ticks24 = hourTicks(now - 24 * h, now, app.aaps.kusi.calmhome.model.CurveRange.H24, zone)
        assertThat(ticks24.map { java.util.Calendar.getInstance(zone).apply { timeInMillis = it }.get(java.util.Calendar.HOUR_OF_DAY) }).containsExactly(18, 0, 6, 12).inOrder()
        // the drop rule: 8 px from the chip and from the last label kept, 16 px from now, inside the row
        val keep = keepLabels(
            listOf(30f to 60f, 50f to 80f, 100f to 130f, 140f to 170f, 280f to 310f, 300f to 330f),
            chipRight = 36f, nowX = 180f, width = 320f, clear = 8f, nowClear = 16f
        )
        assertThat(keep).containsExactly(false, true, true, false, true, false).inOrder()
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
    fun `the glasses' frost - smoke 66 to 72, frost 6 to 2, edge 18, highlight 40, sheen 3 percent, night and light`() {
        val day = Frost.pane(CalmPalette.Dark)
        assertThat(day.smokeTop).isEqualTo(Color(36, 42, 60).copy(alpha = 0.66f))
        assertThat(day.smokeBottom).isEqualTo(Color(16, 19, 30).copy(alpha = 0.72f))
        assertThat(day.frostTop).isEqualTo(Color.White.copy(alpha = 0.06f))
        assertThat(day.frostBottom).isEqualTo(Color.White.copy(alpha = 0.02f))
        assertThat(day.edge).isEqualTo(Color.White.copy(alpha = 0.18f))
        assertThat(day.highlight).isEqualTo(Color.White.copy(alpha = 0.40f))
        assertThat(day.sheen).isEqualTo(Color.White.copy(alpha = 0.03f))
        val night = Frost.pane(CalmPalette.Night)
        assertThat(night.smokeTop.alpha).isWithin(0.005f).of(0.33f)
        assertThat(night.frostTop.alpha).isWithin(0.005f).of(0.03f)
        assertThat(night.edge.alpha).isWithin(0.005f).of(0.12f)
        assertThat(night.highlight.alpha).isWithin(0.005f).of(0.22f)
        assertThat(night.sheen.alpha).isWithin(0.002f).of(0.015f)
        val light = Frost.pane(CalmPalette.Light)
        assertThat(light.smokeTop.alpha).isEqualTo(0f)
        assertThat(light.frostTop).isEqualTo(Color.White.copy(alpha = 0.78f))
        assertThat(light.edge.alpha).isWithin(0.005f).of(0.10f)
        assertThat(light.highlight.alpha).isEqualTo(0f)
        // the tiles keep their frost (Insulin and Target unchanged)
        assertThat(Frost.of(CalmPalette.Dark, ControlRole.BUTTON)).isEqualTo(Frost.card(CalmPalette.Dark))
        assertThat(Frost.card(CalmPalette.Dark)).isNotEqualTo(day)
    }

    /** The glass's colour at its top (the gradients' start) and [share] of the way down (smoke, then frost) over [under] */
    private fun glassAt(f: Frost, under: Color, share: Float): Color {
        fun mix(a: Color, b: Color) = Color(
            a.red + (b.red - a.red) * share, a.green + (b.green - a.green) * share, a.blue + (b.blue - a.blue) * share, a.alpha + (b.alpha - a.alpha) * share
        )
        return over(mix(f.frostTop, f.frostBottom), over(mix(f.smokeTop, f.smokeBottom), under))
    }

    /** The brightest the aurora gets under G1: its teal at full strength over the field */
    private fun brightest(c: CalmColors): Color = brightestUnderRow(c)

    @Test
    fun `the words keep their contrast over the aurora's brightest pixel - text2 4,5, the grey old digits 3, red on LOW`() {
        listOf("dark" to CalmPalette.Dark, "night" to CalmPalette.Night, "light" to CalmPalette.Light).forEach { (name, c) ->
            val sc = CalmStyles.GLASS.colorsFor(c)
            val f = Frost.pane(c)
            // G1's top (its brightest point, the sheen included) and the words' line, about 100 of its 136 dp down
            val top = over(f.sheen, glassAt(f, brightest(c), 0f))
            val words = glassAt(f, brightest(c), 100f / 136f)
            assertWithMessage("$name text2 at G1's top").that(contrast(sc.text2, top)).isAtLeast(4.5)
            assertWithMessage("$name text2 at the words").that(contrast(sc.text2, words)).isAtLeast(4.5)
            assertWithMessage("$name red at the digits").that(contrast(sc.red, words)).isAtLeast(4.5)
            // the grey old digits (56 dp, large text) on the old form (no sheen, no highlight): at least 3 : 1
            val old = glassAt(f, brightest(c), 0f)
            assertWithMessage("$name text3 digits").that(contrast(sc.text3, old)).isAtLeast(3.0)
            // on LOW's darker glass: red and text2
            val low = over(if (c.dark) Color.Black.copy(alpha = GlassCard.LOW_FILL_ALPHA) else c.text.copy(alpha = 0.04f), glassAt(f.copy(sheen = Color.Transparent), brightest(c), 0f))
            assertWithMessage("$name red on LOW").that(contrast(sc.red, low)).isAtLeast(4.5)
            assertWithMessage("$name text2 on LOW").that(contrast(sc.text2, low)).isAtLeast(4.5)
            // URGENT LOW: white on the opaque fill
            assertWithMessage("$name urgent ink").that(contrast(sc.urgentInk, sc.urgent)).isAtLeast(4.5)
        }
    }

    /**
     * Review fix: the stale form's dashed edge is a shape cue (§7, WCAG 1.4.11): at least 3 : 1 to the aurora outside G1
     * (the field and every layer at full strength) and to the frost inside it, in every palette. In the frost's own edge
     * colour it was about 1,1 : 1 in the light palette
     */
    @Test
    fun `the stale form's dashed edge keeps 3 to 1 to the aurora and to the frost in every palette`() {
        listOf("dark" to CalmPalette.Dark, "night" to CalmPalette.Night, "light" to CalmPalette.Light).forEach { (name, c) ->
            val sc = GlassCard.screenColors(CalmStyles.GLASS.colorsFor(c))
            val f = Frost.pane(c)
            val look = BackdropLook.of(c, CalmLight.Light.UNLIT)
            val field = GlassCard.screenColors(c).bg
            val outside = listOf(field) + GlassCard.AURORA_LAYERS.map { a -> a.tone(look).let { (tone, alpha) -> over(tone.copy(alpha = alpha), field) } }
            val edge = GlassCard.oldEdge(sc)
            outside.forEach { under ->
                // the stroke lies on G1's edge, over its frost (no highlight, no sheen in the old form)
                val inside = glassAt(f, under, 0f)
                val stroke = over(edge, inside)
                assertWithMessage("$name edge to the aurora").that(contrast(stroke, under)).isAtLeast(3.0)
                assertWithMessage("$name edge to the frost").that(contrast(stroke, inside)).isAtLeast(3.0)
            }
            // the frost's own edge was too faint for that in the light palette
            if (!c.dark) assertThat(contrast(over(f.edge, glassAt(f, field, 0f)), field)).isLessThan(3.0)
        }
    }

    @Test
    fun `the frost - the tiles full, the chips at 60 percent, the capsule more solid, night halved, light white`() {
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
    fun `every ship fixture - a lit number is the calm form, the alarm shapes always show`() {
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
