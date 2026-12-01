package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.model.Tone
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import kotlin.math.abs

/**
 * Distinct designs (29 Nov 2026): one screen skeleton, per-design style slots ([CalmStyle]). Every design maps to one
 * style; a design's palette never touches a safety tone; the context row's fill is opaque and the same in every design
 * (review veto: Glass's see-through row took the aurora's colour, red and amber rows read alike); the banner, the row,
 * the loop line and the capsule's content take no style; the bottom pair's fit drops in its order.
 */
class CalmStyleTest {

    private val palettes = listOf("dark" to CalmPalette.Dark, "night" to CalmPalette.Night, "light" to CalmPalette.Light)

    @Test
    fun `every design maps to one style of its own, Family by default`() {
        HeroDevice.entries.forEach { d -> assertThat(CalmStyles.of(d).device).isEqualTo(d) }
        assertThat(HeroDevice.entries.map { CalmStyles.of(it) }).containsNoDuplicates()
        assertThat(CalmStyles.of(CalmHeroDevice.DEFAULT)).isSameInstanceAs(CalmStyles.FAMILY)
        // the same object every time: the screen remembers its backdrop per style (no rebuild on a state tick)
        assertThat(CalmStyles.of(HeroDevice.B_CARD)).isSameInstanceAs(CalmStyles.of(HeroDevice.B_CARD))
    }

    @Test
    fun `Family's slots are today's look - glass controls, plain facts, the curve to 260 dp, the 64 dp number`() {
        val f = CalmStyles.FAMILY
        assertThat(f.control).isEqualTo(ControlStyle(radius = CalmSize.BUTTON_RADIUS, material = ControlMaterial.GLASS))
        assertThat(f.capsule.radius).isEqualTo(CalmSize.CAPSULE_RADIUS)
        assertThat(f.capsule.filled).isTrue()
        // the chips: one step quieter than the buttons (edge and highlight, no fill), a 32 dp pill (review 1609: 36 ended
        // flush on the navigation bar)
        assertThat(f.chips.filled).isFalse()
        assertThat(f.chips.radius).isEqualTo(16.dp)
        assertThat(CalmSize.PAIR_CHIP).isEqualTo(32.dp)
        assertThat(f.facts).isEqualTo(FactsStyle.PLAIN)
        // facts compact (30 Nov 2026): the freed height goes to the curve; the shared constant stays 220
        assertThat(f.curve.valueMax).isEqualTo(260.dp)
        assertThat(CurveMetrics.VALUE_MAX).isEqualTo(220.dp)
        assertThat(CalmStyles.HALO.curve.valueMax).isEqualTo(180.dp)
        assertThat(CalmStyles.GLASS.curve.valueMax).isEqualTo(330.dp)
        assertThat(CalmStyles.ORBIT.curve.valueMax).isEqualTo(180.dp)
        assertThat(f.readGroup).isEqualTo(ReadGroup.Stacked(CalmFit.AIR_ABOVE_SHARE))
        assertThat(f.hero.size).isEqualTo(64.dp)
        assertThat(f.hero.compact).isEqualTo(56.dp)
        assertThat(f.hero.urgent).isEqualTo(72.dp)
        // alarm digits are never thin (at least 500) in any design
        HeroDevice.entries.forEach { d -> assertThat(CalmStyles.of(d).hero.alarmWeight.weight).isAtLeast(500) }
        // the URGENT LOW number is at least as large as the design's calm number
        HeroDevice.entries.forEach { d -> CalmStyles.of(d).hero.let { assertThat(it.urgent.value).isAtLeast(it.size.value) } }
    }

    @Test
    fun `distinct designs - Halo, Glass and Orbit each fill every slot with their own form`() {
        val all = listOf(CalmStyles.FAMILY, CalmStyles.HALO, CalmStyles.GLASS, CalmStyles.ORBIT)
        // the forms that tell the designs apart at arm's length: none shared between two designs
        assertThat(all.map { it.control.material }.drop(1)).containsExactly(ControlMaterial.SOLID, ControlMaterial.FROST, ControlMaterial.OUTLINE).inOrder()
        // Orbit with satellites (30 Nov 2026): the values are discs on the ring, the facts row keeps its foot line only
        assertThat(all.map { it.facts }).containsExactly(FactsStyle.PLAIN, FactsStyle.COMPLICATIONS, FactsStyle.CARD, FactsStyle.FOOT).inOrder()
        assertThat(all.map { it.curve.band }).containsExactly(CurveBand.HAIRLINE, CurveBand.LANE, CurveBand.TINT, CurveBand.BLEED_LINES).inOrder()
        // Orbit's curve sits inside its ring (no bleed into the gutter), with its own smaller value area
        assertThat(all.map { it.curve.inset }).containsExactly(CurveInset.GUTTER, CurveInset.GUTTER, CurveInset.CARD, CurveInset.GUTTER).inOrder()
        assertThat(CalmStyles.ORBIT.readGroup).isInstanceOf(ReadGroup.Ring::class.java)
        assertThat(CalmStyles.ORBIT.curve.valueMin).isEqualTo(OrbitRing.CURVE_VALUE_MIN)
        assertThat(all.dropLast(1).map { it.curve.valueMin }.toSet()).containsExactly(CurveMetrics.VALUE_MIN)
        assertThat(all.map { it.hero.size.value }).containsExactly(64f, 76f, 72f, 100f).inOrder()
        assertThat(all.map { it.background.field }).containsNoDuplicates()
        assertThat(CalmStyles.GLASS.readGroup).isInstanceOf(ReadGroup.Glasses::class.java)
        assertThat(CalmStyles.ORBIT.control.iconWell).isEqualTo(IconWell.SPHERE)
        assertThat(CalmStyles.ORBIT.curve.area).isTrue()
        // the fields: Halo pure black, Glass the aurora's ink, Orbit deep space (black at night), each its own paper by day
        palettes.forEach { (name, p) ->
            assertWithMessage("$name fields").that(all.drop(1).map { it.colorsFor(p).bg }.toSet().size).isEqualTo(if (p.night) 1 else 3)
        }
        assertThat(CalmStyles.HALO.colorsFor(CalmPalette.Dark).bg).isEqualTo(Color.Black)
        // Orbit's calm digits are SemiBold like the watch's (review 1609 F4), its alarm digits never lighter
        assertThat(CalmStyles.ORBIT.hero.weight).isEqualTo(androidx.compose.ui.text.font.FontWeight.SemiBold)
        assertThat(CalmStyles.ORBIT.hero.alarmWeight.weight).isAtLeast(CalmStyles.ORBIT.hero.weight.weight)
    }

    @Test
    fun `spec check 8 - LOW digits are never smaller than the calm ones, in every design`() {
        HeroDevice.entries.forEach { d ->
            val t = CalmStyles.of(d).hero
            val calm = app.aaps.kusi.calmhome.model.Hero(app.aaps.kusi.calmhome.model.HeroKind.NUMBER, 120.0, mmol = true, range = app.aaps.kusi.calmhome.model.GlucoseRange.IN_RANGE, arrow = null, arrowGrey = false)
            val low = calm.copy(kind = app.aaps.kusi.calmhome.model.HeroKind.LOW_TILE, glucoseMgdl = 65.0, range = app.aaps.kusi.calmhome.model.GlucoseRange.LOW)
            assertWithMessage("$d").that(heroSize(low, compact = false, type = t).value).isAtLeast(heroSize(calm, compact = false, type = t).value)
            assertWithMessage("$d").that(t.alarmWeight.weight).isAtLeast(t.weight.weight)
        }
    }

    @Test
    fun `a design's palette never changes a safety tone, in dark, night and light`() {
        HeroDevice.entries.forEach { d ->
            val style = CalmStyles.of(d)
            palettes.forEach { (name, p) ->
                val raw = style.palette.apply(p)
                val shown = style.colorsFor(p)
                SAFETY_TONES.forEach { (tone, get) ->
                    // the palette itself keeps it (a design never tries) ...
                    assertWithMessage("$d $name $tone (palette)").that(get(raw)).isEqualTo(get(p))
                    // ... and the screen's palette keeps it by construction
                    assertWithMessage("$d $name $tone (screen)").that(get(shown)).isEqualTo(get(p))
                }
            }
        }
    }

    @Test
    fun `colorsFor keeps the safety tones even from a palette that tries to change them`() {
        val rogue = CalmStyles.FAMILY.copy(palette = PaletteSlot { it.copy(red = Color.Magenta, amberSoft = Color.Cyan, rowBase = Color.Blue, bg = Color.DarkGray) })
        val shown = rogue.colorsFor(CalmPalette.Dark)
        assertThat(shown.red).isEqualTo(CalmPalette.Dark.red)
        assertThat(shown.amberSoft).isEqualTo(CalmPalette.Dark.amberSoft)
        assertThat(shown.rowBase).isEqualTo(CalmPalette.Dark.rowBase)
        // a material colour (the field) is the design's to change
        assertThat(shown.bg).isEqualTo(Color.DarkGray)
    }

    @Test
    fun `the row fill is opaque and the same in every design, red and amber rows stay apart`() {
        palettes.forEach { (name, p) ->
            listOf(Tone.RED, Tone.AMBER, Tone.BLUE, Tone.URGENT).forEach { tone ->
                val shared = p.soft(tone)
                assertWithMessage("$name $tone opaque").that(shared.alpha).isEqualTo(1f)
                HeroDevice.entries.forEach { d ->
                    assertWithMessage("$d $name $tone").that(CalmStyles.of(d).colorsFor(p).soft(tone)).isEqualTo(shared)
                }
            }
            // the base is the shared field: black at night, the dark field by day, the light field in light
            assertThat(p.rowBase).isEqualTo(p.bg)
            // red and amber rows differ clearly (Glass measured #3A2345 against #382B43 when the aurora showed through)
            val red = p.soft(Tone.RED)
            val amber = p.soft(Tone.AMBER)
            val d = abs(red.red - amber.red) + abs(red.green - amber.green) + abs(red.blue - amber.blue)
            assertWithMessage("$name red vs amber row").that(d).isGreaterThan(0.03f)
        }
        // over the plain field: the same colour as the see-through fill was
        assertThat(CalmPalette.Dark.soft(Tone.RED)).isEqualTo(CalmPalette.Dark.redSoft.compositeOverBg(CalmPalette.Dark.bg))
    }

    private fun Color.compositeOverBg(bg: Color): Color = androidx.compose.ui.graphics.Color(
        red = red * alpha + bg.red * (1 - alpha), green = green * alpha + bg.green * (1 - alpha), blue = blue * alpha + bg.blue * (1 - alpha), alpha = 1f
    )

    /**
     * The slots are the only per-design parameters: the URGENT banner, the context row, the loop line and the state pills
     * take no style (identical in every design by construction)
     */
    @Test
    fun `the banner, the row, the loop line and the pills take no style`() {
        val styleTypes = setOf(CalmStyle::class.java, ControlStyle::class.java, HeroType::class.java, CurveFrame::class.java, ReadGroup::class.java, Backdrop::class.java, FactsStyle::class.java)
        val shared = mapOf(
            "app.aaps.kusi.calmhome.ui.ContextRowKt" to listOf("UrgentBannerView", "ContextRowView", "LoopLineView"),
            "app.aaps.kusi.calmhome.ui.HeroKt" to listOf("Pill", "MetaLine")
        )
        shared.forEach { (cls, names) ->
            // a Dp parameter mangles the JVM name ("UrgentBannerView-3IgeMak")
            val methods = Class.forName(cls).declaredMethods.filter { it.name.substringBefore('-') in names }
            assertWithMessage("$cls has $names").that(methods.map { it.name.substringBefore('-') }.toSet()).containsExactlyElementsIn(names)
            methods.forEach { m -> assertWithMessage("${m.name} takes a style").that(m.parameterTypes.toList().intersect(styleTypes)).isEmpty() }
        }
    }

    // ---------------------------------------------------------------- the bottom row's fit

    private fun measured(
        fullLong: Int = 70, fullShort: Int = 36, more: Int? = 32, notes: Int? = 40, notesSmall: Int? = 34, notesPads: Int = 24, pump: Int = 0
    ) = BottomRowFit.Measured(
        fullLong = fullLong, fullShort = fullShort, more = more, pads = 26, icon = 22, minPair = 104,
        notes = notes, notesSmall = notesSmall, notesPads = notesPads, pump = pump, gap = 8
    )

    private fun level(m: BottomRowFit.Measured, width: Int) = BottomRowFit.level(width) { m.widths(it).total(8) }

    @Test
    fun `the bottom pair - equal widths at 104 at least, then natural, then AAPS, then no icons, then small notes`() {
        val m = measured()
        // equal: both chips as wide as the wider one, at least 104
        m.widths(BottomRowFit.EQUAL).let { assertThat(it.full).isEqualTo(it.more); assertThat(it.full).isEqualTo(maxOf(26 + 22 + 70, 104)) }
        // natural: each its own width
        m.widths(BottomRowFit.NATURAL).let { assertThat(it.full).isEqualTo(26 + 22 + 70); assertThat(it.more).isEqualTo(26 + 22 + 32) }
        assertThat(m.widths(BottomRowFit.SHORT_FULL).full).isEqualTo(26 + 22 + 36)
        // the icons go together
        m.widths(BottomRowFit.NO_ICONS).let { assertThat(it.full).isEqualTo(26 + 36); assertThat(it.more).isEqualTo(26 + 32) }
        assertThat(m.widths(BottomRowFit.SMALL_NOTES).centre).isEqualTo(24 + 34)
        // each level is narrower than the one before, and the first that fits is taken
        val totals = (BottomRowFit.EQUAL..BottomRowFit.SMALL_NOTES).map { m.widths(it).total(8) }
        assertThat(totals).isInStrictOrder(Comparator.reverseOrder<Int>())
        totals.forEachIndexed { k, w -> assertThat(level(m, w)).isEqualTo(k) }
        assertThat(level(m, 2000)).isEqualTo(BottomRowFit.EQUAL)
        // nothing fits: the last level (the notes text then shrinks before it is cut, never leaves)
        assertThat(level(m, 10)).isEqualTo(BottomRowFit.SMALL_NOTES)
    }

    @Test
    fun `the bottom pair - the centre group is the notes chip and the pump activity, 8 dp apart`() {
        assertThat(measured(pump = 48).widths(BottomRowFit.EQUAL).centre).isEqualTo(24 + 40 + 8 + 48)
        assertThat(measured(notes = null, notesSmall = null, pump = 48).widths(BottomRowFit.EQUAL).centre).isEqualTo(48)
        assertThat(measured(notes = null, notesSmall = null).widths(BottomRowFit.EQUAL).let { it.centre }).isEqualTo(0)
        // without a centre group the pair keeps one gap between them
        measured(notes = null, notesSmall = null).widths(BottomRowFit.EQUAL).let { assertThat(it.total(8)).isEqualTo(it.full + it.more + 8) }
        // without More (a still render), Full AAPS alone
        measured(more = null).widths(BottomRowFit.EQUAL).let { assertThat(it.more).isEqualTo(0); assertThat(it.full).isEqualTo(118) }
    }
}
