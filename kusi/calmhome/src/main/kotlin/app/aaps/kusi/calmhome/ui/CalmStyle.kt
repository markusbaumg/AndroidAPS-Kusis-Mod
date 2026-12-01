package app.aaps.kusi.calmhome.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.math.max
import kotlin.math.min

/**
 * One design's look as the slots of the one shared screen (distinct designs, 29 Nov 2026: "the different designs all
 * look the same?!"). [CalmHomeScreen] is one skeleton for every design; the design picks a [CalmStyle] ([CalmStyles.of])
 * and the shared composables take its slots as parameters. Not four copies of the screen.
 *
 * ```
 * status bar
 * TOP_GAP 8
 * StatusRow (full width, centred)           slot: capsule
 * Middle (weighted, gives way first)
 *    [URGENT banner]  [scene banner]        shared, identical
 *    hero + [loop line] + curve             slots: readGroup, hero, curve
 * [context row]                             shared, identical
 * 16 · Facts                                slot: facts
 * 16 · Insulin | Target 56 dp               slot: control (same y in every design)
 * BottomRow 48: [Full AAPS] [notes · pump] [More]   slot: chips
 * ```
 *
 * The slots: [background] (field always, light only while lit), [hero] (the number's type), [readGroup] (how the
 * number and the curve hold together), [curve] (its frame), [facts] (their container), [control] (Insulin and Target),
 * [chips] (Full AAPS, More, the notes chip's outline), [capsule] (the status row's material), [palette] (material
 * colours only).
 *
 * **Not slots, identical in every design by construction:** the status row's words, glyphs, colours and fit; the URGENT
 * banner, the context row, the loop line; the state pills; [app.aaps.kusi.calmhome.model.CalmLight], the mapper, every
 * sheet, TalkBack; the thumb geometry ([ThumbMetrics]: Insulin and Target at the same y in every design, measured from
 * the bottom); the curve's safety marks. [colorsFor] keeps every safety tone of the shared palette whatever [palette]
 * returns ([SAFETY_TONES], `CalmStyleTest`).
 *
 * Each slot type holds the forms the four designs draw (Halo's solid pills, Glass's two glasses, Orbit's ring, …); the exhaustive `when` at the slot's one use shows where each form is drawn.
 */
@Immutable
internal data class CalmStyle(
    val device: HeroDevice,
    /** 1: behind the whole screen, centred on the digits */
    val background: Backdrop,
    /** 2: the number's sizes and weights (the hero's form per state stays [HeroFrame.of]) */
    val hero: HeroType,
    /** 3: the number and the curve as one read group */
    val readGroup: ReadGroup,
    /** 4: the 3 h curve's frame (its safety marks are shared) */
    val curve: CurveFrame,
    /** 5: the facts' container (their content and order are shared) */
    val facts: FactsStyle,
    /** 6: Insulin and Target */
    val control: ControlStyle,
    /** 7: Full AAPS and More (one look for the pair) and the notes chip's outline */
    val chips: ControlStyle,
    /** 8: the status row's capsule (its content is shared) */
    val capsule: ControlStyle,
    /** 9: material colours only (bg, glass, the design's own tokens); never a safety tone ([colorsFor]) */
    val palette: PaletteSlot
) {

    /** The screen's palette: [palette] over [c], every safety tone kept from [c] (by construction, not by care) */
    fun colorsFor(c: CalmColors): CalmColors = palette.apply(c).keepSafety(c)
}

/** The palette slot: material colours only */
internal fun interface PaletteSlot {

    fun apply(c: CalmColors): CalmColors

    companion object {

        val SAME = PaletteSlot { it }
    }
}

/**
 * The tones that mean something (state, safety, the row's fill) and the ink: identical in every design. A design's
 * palette may change the field and its materials, never these.
 */
internal val SAFETY_TONES: List<Pair<String, (CalmColors) -> Any?>> = listOf(
    "red" to { it.red }, "amber" to { it.amber }, "urgent" to { it.urgent }, "urgentInk" to { it.urgentInk },
    "text" to { it.text }, "text2" to { it.text2 }, "text3" to { it.text3 }, "mint" to { it.mint }, "blue" to { it.blue },
    "purple" to { it.purple }, "redSoft" to { it.redSoft }, "amberSoft" to { it.amberSoft }, "blueSoft" to { it.blueSoft },
    "rowBase" to { it.rowBase }
)

private fun CalmColors.keepSafety(shared: CalmColors): CalmColors = copy(
    red = shared.red, amber = shared.amber, urgent = shared.urgent, urgentInk = shared.urgentInk, text = shared.text,
    text2 = shared.text2, text3 = shared.text3, mint = shared.mint, blue = shared.blue, purple = shared.purple,
    redSoft = shared.redSoft, amberSoft = shared.amberSoft, blueSoft = shared.blueSoft, rowBase = shared.rowBase
)

// ---------------------------------------------------------------- 1 background

/**
 * Slot 1: what the design draws behind the whole screen. [field] is material: drawn always, so the design is itself
 * also unlit. [light] is drawn only while the number is lit ([app.aaps.kusi.calmhome.model.CalmLight]): the skeleton
 * decides that, not the layer.
 */
@Immutable
internal data class Backdrop(val field: BackdropLayer, val light: BackdropLayer)

/** One layer of the backdrop: soft ellipses, built once per look and size in [scope] ([heroBackdrop]) */
internal fun interface BackdropLayer {

    fun paints(scope: CacheDrawScope, look: BackdropLook): List<Ellipse>
}

// ---------------------------------------------------------------- 2 hero

/**
 * Slot 2: the number's type. [size] calm, [compact] under an URGENT banner (also stale and frozen), [urgent] the URGENT
 * LOW number; [weight] calm digits, [alarmWeight] LOW and URGENT LOW digits (at least 500: alarm digits are never thin);
 * [tracking] the letter spacing. The number's size: [heroSize].
 */
@Immutable
internal data class HeroType(
    val size: Dp,
    val compact: Dp,
    val urgent: Dp,
    val weight: FontWeight,
    val alarmWeight: FontWeight,
    val tracking: TextUnit,
    /** an old, missing or frozen value's grey number (Family: the compact size) */
    val stale: Dp = compact
) {

    companion object {

        /** Family's (and, until a design sets its own, every design's): 64 / 56 / 72 dp, 500, −1,5 % */
        val FAMILY = HeroType(
            size = CalmType.HERO, compact = CalmType.HERO_COMPACT, urgent = CalmType.HERO_URGENT,
            weight = CalmType.HERO_WEIGHT, alarmWeight = CalmType.HERO_WEIGHT, tracking = CalmType.HERO_TRACKING
        )
    }
}

// ---------------------------------------------------------------- 3 read group

/** Slot 3: how the number and the curve hold together in the middle ([CalmMiddle]) */
internal sealed interface ReadGroup {

    /**
     * The number above the curve, free. Once the curve has its largest height, the rest of the middle is air: [airAbove]
     * of it above the number, the rest under the curve (Family: 0,74, the number sits close above the curve)
     */
    data class Stacked(val airAbove: Float) : ReadGroup

    /**
     * Glass, two glasses (owner, 1 Dec 2026: "the glass does not look right yet, let's make 2 glasses, one for the glucose
     * one for the curve"): G1, the glucose glass ([GlassNumberGlass]: the number, its words and the loop line), hugs its
     * content; G2, the curve glass ([GlassCurveGlass]), takes the rest of the middle and ends at its foot. Both gutter to
     * gutter, radius [GlassCard.RADIUS], [gap] apart ([gapBanner] under an URGENT banner; the aurora shows in the gap).
     * Once G2's value area has [valueComfort], what is left goes, in this order ([GlassRules]): G1 grows by up to
     * [growMax] (its content centred), up to [airMax] of air above G1 (none under a banner), the value area to the curve
     * slot's [CurveFrame.valueMax], the rest inside G2 above the plot. The plot sits [insetStart] / [insetEnd] from G2's
     * sides, [padTop] / [padBottom] from its top and bottom; the summary line [summaryPad] from both. Too little room for
     * that (review fix): the pads go to [padTight] above and under the plot, then the plot drops its scale row, and only
     * then G2 becomes the summary glass.
     */
    data class Glasses(
        val gap: Dp = GlassCard.GAP,
        val gapBanner: Dp = GlassCard.GAP_BANNER,
        val airMax: Dp = GlassCard.AIR_MAX,
        val growMax: Dp = GlassCard.GROW_MAX,
        val valueComfort: Dp = GlassCard.VALUE_COMFORT,
        val insetStart: Dp = GlassCard.PLOT_INSET_START,
        val insetEnd: Dp = GlassCard.PLOT_INSET_END,
        val padTop: Dp = GlassCard.CURVE_PAD_TOP,
        val padBottom: Dp = GlassCard.CURVE_PAD_BOTTOM,
        val summaryPad: Dp = GlassCard.SUMMARY_PAD,
        val padTight: Dp = GlassCard.CURVE_PAD_TIGHT
    ) : ReadGroup

    /**
     * Orbit with satellites (30 Nov 2026, the watch's Orbit face): the hero is the ring and owns the curve inside it
     * ([OrbitRing]); the middle hands it all the room and has no curve of its own. What the ring leaves is air, split so
     * the drawn discs keep the same distance to the status row above as to the foot line (or the context row) below
     * (review 1609 F3: the build put all but 48 dp above, a 123 dp void under the status row on the S24). [belowExtra]:
     * how much more the middle's own gaps leave under the ring than above it, so the air above gets that much more.
     * Facts compact (30 Nov 2026): 0, the pill row keeps 12 dp over its pills as the ring has 12 dp over it (with a
     * context row the 16 dp gap leaves 2 dp more under the discs)
     */
    data class Ring(val belowExtra: Dp = 0.dp) : ReadGroup {

        /** The air above the ring of [air] px in all ([belowExtraPx]: [belowExtra] in px); the rest goes under it */
        fun airTop(air: Int, belowExtraPx: Int): Int = ((air + belowExtraPx) / 2).coerceIn(0, max(0, air))
    }
}

// ---------------------------------------------------------------- 4 curve

/**
 * Slot 4: the curve's frame. [valueMax]: the value area grows to this at most (the rest is air); [band]: how the range
 * 3,9–10 is drawn; [area]: a soft fill under the trace; [inset]: where the plot sits (its box, or inside the read
 * card); [nowDot]: how the newest reading is marked; [trace]: the line's width. The curve's safety marks (low
 * tint, the vermilion 3,9 line in a low, the 3,0 line, the range colours, the stale hatch and hollow dot, the TT line,
 * the forecast, the marks lane) are not part of the slot.
 */
@Immutable
internal data class CurveFrame(
    val valueMax: Dp,
    val nowDot: NowDot,
    val band: CurveBand = CurveBand.HAIRLINE,
    val area: Boolean = false,
    val inset: CurveInset = CurveInset.GUTTER,
    val trace: Dp = CurveMetrics.TRACE,
    /** the smallest value area drawn as a curve; below it the summary line (Orbit's curve in its ring: smaller) */
    val valueMin: Dp = CurveMetrics.VALUE_MIN,
    /** the row under the lane: none (Family, Halo, Orbit), or Glass's range chip with the hour labels */
    val scale: CurveScale = CurveScale.NONE
)

/**
 * The now-dot: [DOT] a dot parted from the line by a ring of the background, its soft halo only while lit (Family,
 * Glass); [KNOB] the Halo ring's knob (a white disc with a coloured centre); [ORBIT] a dot with a thin orbit ring (Orbit)
 */
internal enum class NowDot { DOT, KNOB, ORBIT }

/**
 * The range 3,9–10 on the curve: [HAIRLINE] the fading 10 line and the dotted 3,9 line (Family); [LANE] a soft moss
 * strip, no lines (Halo, the watch's band arc as a lane); [TINT] a tinted rect, dashed 10 edge, solid 3,9 edge (Glass,
 * the watch's sparkline band); [BLEED_LINES] the 10 and 3,9 lines across the whole curve box, fading at its ends
 * (Orbit, inside its ring)
 */
internal enum class CurveBand { HAIRLINE, LANE, TINT, BLEED_LINES }

/** Where the plot sits: in its box (the screen's gutter, Orbit's ring), or inside Glass's curve glass */
internal enum class CurveInset { GUTTER, CARD }

/**
 * The row under the marks lane: [NONE] (Family keeps its transient range label and the settled caption); [CHIP_HOURS]
 * Glass's scale row: the range chip ("3 h", lit for a moment after a change) and the full clock hours right of it
 * ([CurveMetrics.scaleRow])
 */
internal enum class CurveScale { NONE, CHIP_HOURS }

// ---------------------------------------------------------------- 5 facts

/**
 * Slot 5: the facts pills' material and alignment (facts compact, 30 Nov 2026: content, order, taps, the cards and
 * TalkBack are shared, [FactsPills], [FactsCardOverlay]): [PLAIN] Family's dark glass, start-aligned over the button;
 * [COMPLICATIONS] Halo's solid graphite, centred; [CARD] Glass's frost, start-aligned (no facts card any more);
 * [FOOT] Orbit's hairline outline with the disc hues' balls, centred ("IOB 1,25 U"; no quiet target label, its TARGET
 * disc shows the target).
 */
internal enum class FactsStyle { PLAIN, COMPLICATIONS, CARD, FOOT }

// ---------------------------------------------------------------- 6–8 controls, chips, capsule

/**
 * Slots 6–8: the shape and material of a touch object. [radius] its corners; [material] what it is made of; [filled]
 * false = edge only (an outline chip; a locked button is always edge only); [labelWeight] the label's weight; [role]
 * where it sits (a material's strength differs between the buttons, the capsule and the chips); [iconWell] the icon's
 * well (Orbit's sphere).
 */
@Immutable
internal data class ControlStyle(
    val radius: Dp,
    val material: ControlMaterial,
    val filled: Boolean = true,
    val labelWeight: FontWeight = FontWeight.SemiBold,
    val role: ControlRole = ControlRole.BUTTON,
    val iconWell: IconWell = IconWell.NONE
)

/** Where a touch object sits: Insulin and Target, the status row's capsule, the bottom pair and the notes chip */
internal enum class ControlRole { BUTTON, CAPSULE, CHIP }

/** Orbit's buttons carry their icon in the watch's sphere well ([drawSphereWell]); the rest a bare icon */
internal enum class IconWell { NONE, SPHERE }

/**
 * What a touch object is made of. [GLASS]: the Glass face's material from the palette ([CalmColors.glass]: fill, 1 dp
 * edge, the faded top highlight); without glass in the palette (light), the plain surface with a hairline edge (Family).
 * [SOLID]: an opaque graphite fill, no edge, no glass anywhere (Halo, the watch's solid controls). [FROST]: the read
 * card's frost (smoke and white, edge, highlight) on the aurora (Glass). [OUTLINE]: a hairline, no fill (Orbit).
 */
internal enum class ControlMaterial { GLASS, SOLID, FROST, OUTLINE }

/**
 * Draws [s]'s material behind a touch object. [fill] false = edge only (a locked button, an outline chip); [insetV]:
 * drawn shorter than the touch target (the 44 dp capsule in its 48 dp row). [fallbackFill], [fallbackEdge]: GLASS in the
 * light palette (no glass there): the plain surface.
 */
internal fun DrawScope.drawControl(s: ControlStyle, c: CalmColors, fill: Boolean = s.filled, insetV: Dp = 0.dp, fallbackFill: Color? = null, fallbackEdge: Color? = null) =
    when (s.material) {
        ControlMaterial.GLASS   -> drawCalmGlass(c, s.radius, fill, insetV, fallbackFill, fallbackEdge)
        ControlMaterial.SOLID   -> drawSolid(c, s, fill, insetV)
        ControlMaterial.FROST   -> drawFrost(c, Frost.of(c, s.role, fill), s.radius, insetV)
        ControlMaterial.OUTLINE -> drawOutline(c, s, fill, insetV)
    }

/** [drawControl] as a modifier */
internal fun Modifier.calmControl(s: ControlStyle, c: CalmColors, fill: Boolean = s.filled, fallbackFill: Color? = null, fallbackEdge: Color? = null): Modifier =
    drawBehind { drawControl(s, c, fill, 0.dp, fallbackFill, fallbackEdge) }

/** The box a control is drawn in: [insetV] off the top and the bottom; null = nothing to draw */
private fun DrawScope.controlBox(radius: Dp, insetV: Dp): Triple<Offset, Size, Float>? {
    val top = insetV.toPx().coerceIn(0f, size.height / 2f)
    val h = size.height - 2 * top
    if (h <= 0f || size.width <= 0f) return null
    return Triple(Offset(0f, top), Size(size.width, h), min(radius.toPx(), min(h, size.width) / 2f))
}

/** Halo: the watch's solid graphite, quieter on the chips than on the buttons; locked = a 1,5 dp outline in hair2 */
private fun DrawScope.drawSolid(c: CalmColors, s: ControlStyle, fill: Boolean, insetV: Dp) {
    val (at, box, r) = controlBox(s.radius, insetV) ?: return
    if (fill) drawRoundRect(HaloInk.solid(c, s.role), at, box, CornerRadius(r))
    else {
        val w = 1.5.dp.toPx()
        drawRoundRect(c.hair2, Offset(at.x + w / 2f, at.y + w / 2f), Size(box.width - w, box.height - w), CornerRadius((r - w / 2f).coerceAtLeast(0f)), style = Stroke(w))
    }
}

/** Orbit: a hairline, no fill; quieter on the chips and on a locked button */
private fun DrawScope.drawOutline(c: CalmColors, s: ControlStyle, fill: Boolean, insetV: Dp) {
    val (at, box, r) = controlBox(s.radius, insetV) ?: return
    val w = 1.dp.toPx()
    drawRoundRect(OrbitInk.outline(c, s.role, locked = !fill && s.role == ControlRole.BUTTON), Offset(at.x + w / 2f, at.y + w / 2f), Size(box.width - w, box.height - w), CornerRadius((r - w / 2f).coerceAtLeast(0f)), style = Stroke(w))
}

/**
 * Glass's frost on a box: the smoke fill, the white frost over it, the 1 dp edge, the top highlight fading at both ends
 * and the sheen (the two glasses: [Frost.pane]; the tiles, the capsule, the chips: [Frost.of])
 */
internal fun DrawScope.drawFrost(c: CalmColors, f: Frost, radius: Dp, insetV: Dp = 0.dp) {
    val (at, box, r) = controlBox(radius, insetV) ?: return
    val corner = CornerRadius(r)
    if (f.smokeTop.alpha > 0f || f.smokeBottom.alpha > 0f)
        drawRoundRect(Brush.verticalGradient(listOf(f.smokeTop, f.smokeBottom), startY = at.y, endY = at.y + box.height), at, box, corner)
    if (f.frostTop.alpha > 0f || f.frostBottom.alpha > 0f)
        drawRoundRect(Brush.verticalGradient(listOf(f.frostTop, f.frostBottom), startY = at.y, endY = at.y + box.height), at, box, corner)
    if (f.sheen.alpha > 0f) drawRoundRect(
        Brush.radialGradient(listOf(f.sheen, f.sheen.copy(alpha = 0f)), center = Offset(at.x + box.width * 0.15f, at.y), radius = box.width * 0.8f),
        at, box, corner
    )
    val hair = 1.dp.toPx()
    if (f.edge.alpha > 0f) drawRoundRect(f.edge, Offset(at.x + hair / 2f, at.y + hair / 2f), Size(box.width - hair, box.height - hair), CornerRadius((r - hair / 2f).coerceAtLeast(0f)), style = Stroke(hair))
    val x0 = at.x + r
    val x1 = at.x + box.width - r
    if (f.highlight.alpha > 0f && x1 - x0 > hair) {
        val clear = f.highlight.copy(alpha = 0f)
        drawLine(
            Brush.horizontalGradient(0f to clear, 0.3f to f.highlight, 0.7f to f.highlight, 1f to clear, startX = x0, endX = x1),
            Offset(x0, at.y + hair / 2f), Offset(x1, at.y + hair / 2f), hair
        )
    }
}

/**
 * Orbit's sphere well under a button's icon (the watch's lit disc as material, not light): a [size] disc, radial
 * light top-left to dark, a 1 dp rim
 */
internal fun DrawScope.drawSphereWell(c: CalmColors, centre: Offset, size: Dp) {
    val r = size.toPx() / 2f
    val stops = OrbitInk.sphere(c)
    drawCircle(Brush.radialGradient(0f to stops[0], 0.45f to stops[1], 1f to stops[2], center = Offset(centre.x - r * 0.3f, centre.y - r * 0.35f), radius = r * 1.35f), r, centre)
    drawCircle(OrbitInk.sphereRim(c), r - 0.5.dp.toPx(), centre, style = Stroke(1.dp.toPx()))
}

// ---------------------------------------------------------------- the four designs

/**
 * The style of each design (DISTINCT SPEC §4–7). Family is the baseline; Halo, Glass and Orbit each fill every slot
 * with their own form, so the four are told apart at arm's length and in a 120 px thumbnail, lit and unlit, in dark,
 * night and light. The light rule, the safety tones and the shared rows stay identical ([colorsFor], [SAFETY_TONES]).
 */
internal object CalmStyles {

    /** The chips' pill: 32 dp drawn, radius 16 */
    val CHIP_RADIUS: Dp = CalmSize.PAIR_CHIP_RADIUS

    private val glassControl = ControlStyle(radius = CalmSize.BUTTON_RADIUS, material = ControlMaterial.GLASS)
    private val glassChips = ControlStyle(radius = CHIP_RADIUS, material = ControlMaterial.GLASS, filled = false, labelWeight = FontWeight.Medium, role = ControlRole.CHIP)
    private val glassCapsule = ControlStyle(radius = CalmSize.CAPSULE_RADIUS, material = ControlMaterial.GLASS, role = ControlRole.CAPSULE)

    /** D "Family" (the default): the lit number on black; the glass controls; the bloom while lit */
    val FAMILY = CalmStyle(
        device = HeroDevice.D_LIT,
        background = Backdrop(field = Backdrops.VIGNETTE, light = Backdrops.bloom()),
        hero = HeroType.FAMILY,
        readGroup = ReadGroup.Stacked(airAbove = CalmFit.AIR_ABOVE_SHARE),
        // facts compact (30 Nov 2026): the freed height goes to the curve, up to 260 dp (CurveMetrics.VALUE_MAX stays 220)
        curve = CurveFrame(valueMax = 260.dp, nowDot = NowDot.DOT),
        facts = FactsStyle.PLAIN,
        control = glassControl,
        chips = glassChips,
        capsule = glassCapsule,
        palette = PaletteSlot.SAME
    )

    /**
     * A "Halo": the watch ring as the hero ([HaloHero]: a 10 dp ring, R 108, the value arc and the knob), pure black, the
     * band lane with the knob as now-dot, two centred complications, solid graphite pills; no glass anywhere
     */
    val HALO = CalmStyle(
        device = HeroDevice.A_HALO,
        // the only glow is the watch's backdrop behind the ring, drawn by the ring while lit
        background = Backdrop(field = Backdrops.NONE, light = Backdrops.NONE),
        hero = HeroType(size = 76.dp, compact = 60.dp, urgent = 76.dp, weight = FontWeight.Medium, alarmWeight = FontWeight.SemiBold, tracking = (-0.02).em, stale = 56.dp),
        readGroup = ReadGroup.Stacked(airAbove = 0.60f),
        // facts compact: 140 → 180 dp (the ring keeps its size in this step)
        curve = CurveFrame(valueMax = 180.dp, nowDot = NowDot.KNOB, band = CurveBand.LANE, trace = 2.5.dp),
        facts = FactsStyle.COMPLICATIONS,
        control = ControlStyle(radius = 28.dp, material = ControlMaterial.SOLID),
        chips = ControlStyle(radius = CHIP_RADIUS, material = ControlMaterial.SOLID, labelWeight = FontWeight.Medium, role = ControlRole.CHIP),
        capsule = ControlStyle(radius = CalmSize.CAPSULE_RADIUS, material = ControlMaterial.SOLID, role = ControlRole.CAPSULE),
        palette = PaletteSlot { HaloInk.palette(it) }
    )

    /**
     * B "Glass": the home widget's look. The aurora always behind; two glasses (1 Dec 2026): the number with its words and
     * the loop line in the glucose glass, the curve with its range chip and hour labels in the curve glass
     * ([ReadGroup.Glasses], [GlassHero], the bloom inside G1 while lit); the facts as frosted pills; frosted tiles
     */
    val GLASS = CalmStyle(
        device = HeroDevice.B_CARD,
        background = Backdrop(field = Backdrops.AURORA, light = Backdrops.NONE),
        hero = HeroType(size = 72.dp, compact = 56.dp, urgent = 72.dp, weight = FontWeight.SemiBold, alarmWeight = FontWeight.SemiBold, tracking = (-0.02).em),
        readGroup = ReadGroup.Glasses(),
        // two glasses: the value area grows to 260 dp (GlassCard.VALUE_COMFORT), then G1 and the air above it, then to
        // 330 dp, the rest inside G2 above the plot (GlassRules), never a void under G2
        curve = CurveFrame(valueMax = 330.dp, nowDot = NowDot.DOT, band = CurveBand.TINT, inset = CurveInset.CARD, trace = 2.5.dp, scale = CurveScale.CHIP_HOURS),
        facts = FactsStyle.CARD,
        control = ControlStyle(radius = 20.dp, material = ControlMaterial.FROST),
        chips = ControlStyle(radius = CHIP_RADIUS, material = ControlMaterial.FROST, labelWeight = FontWeight.Medium, role = ControlRole.CHIP),
        capsule = ControlStyle(radius = CalmSize.CAPSULE_RADIUS, material = ControlMaterial.FROST, role = ControlRole.CAPSULE),
        palette = PaletteSlot { GlassCard.screenColors(it) }
    )

    /**
     * C "Orbit" with satellites (30 Nov 2026, the owner: "closer to the watch, with the IOB etc. in the satellites, and the
     * temp target"): the watch's Orbit face at phone size ([OrbitRing]). One big open ring, the number with its arrow
     * beside it and the delta row, the 3 h curve inside the ring, the values as discs on it (COB, BASAL, IOB, TARGET or
     * TT); the facts row keeps only its foot line; outline pills with the sphere wells
     */
    val ORBIT = CalmStyle(
        device = HeroDevice.C_ORBIT,
        background = Backdrop(field = Backdrops.SPACE, light = Backdrops.bloom(w = Orbit.CORONA_W, h = Orbit.CORONA_H)),
        // review 1609 F4 (the watch's tf600 digits, about a quarter of the ring's height): SemiBold, composed at the ring's
        // largest number (100 dp at R 172, OrbitRing.numberSize) and drawn at the size the ring gives; the old value at
        // 0,72 of it as before; alarm digits never lighter than calm ones
        hero = HeroType(size = 100.dp, compact = 64.dp, urgent = 100.dp, weight = FontWeight.SemiBold, alarmWeight = FontWeight.SemiBold, tracking = (-0.02).em, stale = 72.dp),
        readGroup = ReadGroup.Ring(),
        curve = CurveFrame(valueMax = 180.dp, nowDot = NowDot.ORBIT, band = CurveBand.BLEED_LINES, area = true, valueMin = OrbitRing.CURVE_VALUE_MIN),
        facts = FactsStyle.FOOT,
        control = ControlStyle(radius = 28.dp, material = ControlMaterial.OUTLINE, labelWeight = FontWeight.Medium, iconWell = IconWell.SPHERE),
        chips = ControlStyle(radius = CHIP_RADIUS, material = ControlMaterial.OUTLINE, labelWeight = FontWeight.Medium, role = ControlRole.CHIP),
        capsule = ControlStyle(radius = CalmSize.CAPSULE_RADIUS, material = ControlMaterial.OUTLINE, role = ControlRole.CAPSULE),
        palette = PaletteSlot { OrbitInk.palette(it) }
    )

    /** The style of [device] (the drawn one: an unbuilt design draws Family) */
    fun of(device: HeroDevice): CalmStyle = when (CalmHeroDevice.drawn(device)) {
        HeroDevice.D_LIT   -> FAMILY
        HeroDevice.A_HALO  -> HALO
        HeroDevice.B_CARD  -> GLASS
        HeroDevice.C_ORBIT -> ORBIT
    }
}
