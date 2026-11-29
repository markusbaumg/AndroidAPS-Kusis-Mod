package app.aaps.kusi.calmhome.ui

import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.model.Meta
import app.aaps.kusi.calmhome.model.StateWord
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The number zone's forms in B "Glass": an alarm changes the form, never its colour alone (DESIGN_AND_PLAN §7). The read
 * card ([GlassReadCard]) stays in every form, so Glass stays itself; the state's words sit inside the zone.
 */
enum class GlassPane(internal val form: HeroForm) {

    /** Calm (in range or above, the age from 6 min, a row or a banner): the digits in the card; the bloom only while lit */
    CALM(HeroForm.CALM),

    /** LOW: the zone becomes the LOW tile inset in the card: darker, a 2 dp vermilion edge, red digits, the LOW pill */
    LOW(HeroForm.LOW),

    /** URGENT LOW: the zone fills: deep red, a 2 dp vermilion edge, white digits with the arrow beside them, the inverted pill */
    URGENT(HeroForm.URGENT),

    /** Stale, no data or frozen: the grey card, no bloom, no trend chip, the grey number (struck when old) and its words */
    STALE(HeroForm.OLD)
}

/**
 * B "Glass" (DISTINCT SPEC §6, the home widget and the Glass watch face on the phone): a soft, low-saturation aurora
 * behind everything (teal top left, indigo right, blue bottom left; material, it never takes a state hue), and one large
 * frosted card that holds **the number and the 3 h curve together** ([ReadGroup.Card], [GlassReadCard]): the number
 * (72 dp, 600) with the watch's round trend chip beside it, the loop line, the curve on the watch's band ([CurveBand.TINT]).
 * The facts sit in a second frosted card, the controls are frosted tiles ([ControlMaterial.FROST]).
 *
 * Material and light ([CalmLight]): the aurora, both cards, the tiles and the chip's disc are drawn always. Only while
 * lit: a soft mint bloom inside the card behind the digits, the band's mint, the pale-mint digits and their glow, the
 * mint chip arrow, the now-dot's halo. The card is top-anchored under the status row (X3: it never sits low).
 *
 * The number zone's form follows the state ([GlassPane], [pane]): LOW makes it the LOW tile, URGENT LOW the filled
 * block, stale, no data and frozen the grey card. The card stays under a banner and a red row (compact under a banner,
 * unlit); it yields to the banner's text first: it shrinks, then its curve becomes the summary line, then it gives way
 * to the bare number ([MiddleSplit.floor]).
 *
 * Display only: the card is not a control of its own (a tap on the number is the hero's tap: Glance), nothing is sent.
 */
object GlassCard {

    // ---- the read card

    /** Gutter to gutter, radius 28 */
    val RADIUS: Dp = 28.dp

    /** Top-anchored: at most 24 dp (and 30 % of the free height) above it, the rest of the air under it (X3) */
    val CARD_AIR_MAX: Dp = 24.dp
    const val CARD_AIR_SHARE = 0.3f

    /** The plot inside the card: 16 dp from its left edge, 20 from its right, 10 above its bottom edge */
    val PLOT_INSET_START: Dp = 16.dp
    val PLOT_INSET_END: Dp = 20.dp
    val CARD_PAD_BOTTOM: Dp = 10.dp

    // ---- the number zone

    /** Padding above and under the number line: 26 / 14 dp, compact (under a banner) 16 / 8 */
    val ZONE_TOP: Dp = 26.dp
    val ZONE_BOTTOM: Dp = 14.dp
    val ZONE_TOP_COMPACT: Dp = 16.dp
    val ZONE_BOTTOM_COMPACT: Dp = 8.dp

    /** The LOW tile and the URGENT LOW block: inset 8 dp in the card, radius 20, 10 dp inside, a 2 dp vermilion edge */
    val ALARM_INSET: Dp = 8.dp
    val ALARM_RADIUS: Dp = 20.dp
    val ALARM_PAD: Dp = 10.dp
    val ALARM_EDGE: Dp = 2.dp

    /** The LOW tile's darker zone (the watch's contrast fix): black at this alpha */
    const val LOW_FILL_ALPHA = 0.40f

    /** Number line → words */
    val WORDS_GAP: Dp = 6.dp

    /** The facts card's gap to the row above and the buttons below (its padding and edge part it: 16 dp elsewhere) */
    val FACTS_GAP: Dp = 10.dp
    /** the words' gap when the room is short */
    val WORDS_GAP_MIN: Dp = 2.dp

    // ---- the trend chip (the Glass watch face's): a 36 dp disc, the arrow 22 dp inside with a 2,4 dp stroke, 14 dp from the digits

    val CHIP: Dp = 36.dp
    val CHIP_GAP: Dp = 14.dp
    val CHIP_ARROW: Dp = 22.dp
    const val CHIP_ARROW_STROKE = 2.4f / 22f

    // ---- the bloom inside the card, only while lit: 300 × 150 dp on the digits, 16 % (night 6 %, light 8 %)

    val BLOOM_W: Dp = 300.dp
    val BLOOM_H: Dp = 150.dp
    fun bloomAlpha(c: CalmColors): Float = if (!c.dark) 0.08f else if (c.night) 0.06f else 0.16f

    // ---- the facts card

    val FACTS_RADIUS: Dp = 20.dp
    val FACTS_PAD_V: Dp = 12.dp
    val FACTS_PAD_H: Dp = 16.dp

    // ---- the aurora (the owner's wallpaper teal and indigo; never a state hue)

    /** One soft ellipse of the aurora: centre and radii in shares of the screen, its tone per palette */
    internal class AuroraLayer(val cx: Float, val cy: Float, val rx: Float, val ry: Float, private val dark: Color, private val darkAlpha: Float, private val light: Color, private val lightAlpha: Float) {

        fun tone(look: BackdropLook): Pair<Color, Float> = when {
            !look.dark -> light to lightAlpha
            look.night -> dark to darkAlpha * AURORA_NIGHT
            else       -> dark to darkAlpha
        }
    }

    internal val AURORA_LAYERS = listOf(
        AuroraLayer(0.06f, 0.03f, 0.75f, 0.34f, Color(0xFF1D5C52), 0.55f, Color(0xFFADD8D0), 0.85f),
        AuroraLayer(1.04f, 0.66f, 0.72f, 0.32f, Color(0xFF3A2E86), 0.50f, Color(0xFFCDC6F0), 0.85f),
        AuroraLayer(-0.04f, 1.00f, 0.60f, 0.22f, Color(0xFF1B3B6B), 0.38f, Color(0xFFBED4F0), 0.60f)
    )

    /** The aurora at night: this share (spec check: 0,2 rather than 0,35; one constant, 0 = off) */
    const val AURORA_NIGHT = 0.2f

    /** The field under the aurora: a deep ink by day, black at night, a cool paper in the light palette */
    private fun base(c: CalmColors): Color = Color(if (!c.dark) 0xFFEEF1F6 else if (c.night) 0xFF000000 else 0xFF090B12)

    // ---- the glass of the range label chip (quieter than the card)

    val CONTROLS_DAY = CalmGlass(top = Color(0x13FFFFFF), bottom = Color(0x09FFFFFF), edge = Color(0x12FFFFFF), highlight = Color(0x1FFFFFFF))
    val CONTROLS_NIGHT = CalmGlass(top = Color(0x0AFFFFFF), bottom = Color(0x05FFFFFF), edge = Color(0x0BFFFFFF), highlight = Color(0x0EFFFFFF))

    /** The number zone for [hero]: the card stays in every state, the zone's form follows the alarm */
    fun pane(hero: Hero): GlassPane = when (hero.kind) {
        HeroKind.URGENT_BLOCK            -> GlassPane.URGENT
        HeroKind.LOW_TILE                -> GlassPane.LOW
        HeroKind.STALE, HeroKind.NO_DATA -> GlassPane.STALE
        // re-panel 1603: a frozen value never looks fresh; no value = nothing to hold
        HeroKind.NUMBER                  -> if (hero.frozen || hero.glucoseMgdl == null) GlassPane.STALE else GlassPane.CALM
    }

    /** The screen's palette in Glass: the aurora's base field and the quieter glass of the range chip */
    fun screenColors(c: CalmColors): CalmColors = c.copy(bg = base(c), glass = c.glass?.let { if (c.night) CONTROLS_NIGHT else CONTROLS_DAY })
}

/**
 * Glass's frost on one surface: a smoke fill, the white frost over it, the 1 dp edge, the top highlight and the sheen
 * ([drawFrost]). The read card at full strength; the tiles the same; the capsule more solid (spec check 2: the status
 * row's red, amber and text2 keep at least 4,5 : 1 over the aurora's brightest pixel); the chips at 60 %.
 */
@Immutable
internal data class Frost(
    val smokeTop: Color, val smokeBottom: Color, val frostTop: Color, val frostBottom: Color,
    val edge: Color, val highlight: Color, val sheen: Color
) {

    /** Every alpha × [k] */
    fun times(k: Float) = Frost(
        smokeTop.copy(alpha = smokeTop.alpha * k), smokeBottom.copy(alpha = smokeBottom.alpha * k), frostTop.copy(alpha = frostTop.alpha * k),
        frostBottom.copy(alpha = frostBottom.alpha * k), edge.copy(alpha = edge.alpha * k), highlight.copy(alpha = highlight.alpha * k), sheen.copy(alpha = sheen.alpha * k)
    )

    /** Edge and highlight only (a locked tile) */
    fun edgeOnly() = copy(smokeTop = Color.Transparent, smokeBottom = Color.Transparent, frostTop = Color.Transparent, frostBottom = Color.Transparent, sheen = Color.Transparent)

    companion object {

        private val INK = Color(0xFF0E1116)

        /** The read card (and the facts card): smoke 62 → 70 %, frost white 10 → 3 %, edge 24 %, highlight 34 %, sheen 6 % */
        private val CARD_DARK = Frost(
            smokeTop = Color(36, 42, 60).copy(alpha = 0.62f), smokeBottom = Color(16, 19, 30).copy(alpha = 0.70f),
            frostTop = Color.White.copy(alpha = 0.10f), frostBottom = Color.White.copy(alpha = 0.03f),
            edge = Color.White.copy(alpha = 0.24f), highlight = Color.White.copy(alpha = 0.34f), sheen = Color.White.copy(alpha = 0.06f)
        )
        private val CARD_LIGHT = Frost(
            smokeTop = Color.Transparent, smokeBottom = Color.Transparent,
            frostTop = Color.White.copy(alpha = 0.78f), frostBottom = Color.White.copy(alpha = 0.60f),
            edge = INK.copy(alpha = 0.08f), highlight = Color.Transparent, sheen = Color.Transparent
        )

        /** The status row: the smoke nearly solid, so the aurora never lowers its contrast */
        private val CAPSULE_DARK = Frost(
            smokeTop = Color(16, 19, 30).copy(alpha = 0.88f), smokeBottom = Color(12, 14, 22).copy(alpha = 0.90f),
            frostTop = Color.White.copy(alpha = 0.06f), frostBottom = Color.White.copy(alpha = 0.02f),
            edge = Color.White.copy(alpha = 0.18f), highlight = Color.White.copy(alpha = 0.26f), sheen = Color.Transparent
        )
        private val CAPSULE_LIGHT = Frost(
            smokeTop = Color.Transparent, smokeBottom = Color.Transparent,
            frostTop = Color.White.copy(alpha = 0.90f), frostBottom = Color.White.copy(alpha = 0.84f),
            edge = INK.copy(alpha = 0.08f), highlight = Color.Transparent, sheen = Color.Transparent
        )

        /** The read card's frost for the palette (night: every alpha halved) */
        fun card(c: CalmColors): Frost = if (!c.dark) CARD_LIGHT else if (c.night) CARD_DARK.times(0.5f) else CARD_DARK

        /** The frost of a control in [role]; [fill] false = edge and highlight only */
        fun of(c: CalmColors, role: ControlRole, fill: Boolean = true): Frost {
            val f = when (role) {
                ControlRole.BUTTON  -> card(c)
                ControlRole.CAPSULE -> if (!c.dark) CAPSULE_LIGHT else if (c.night) CAPSULE_DARK.copy(edge = CAPSULE_DARK.edge.copy(alpha = 0.09f), highlight = CAPSULE_DARK.highlight.copy(alpha = 0.13f)) else CAPSULE_DARK
                ControlRole.CHIP    -> card(c).times(0.6f)
            }
            return if (fill) f else f.edgeOnly()
        }
    }
}

/** The number zone's test tag, one per form */
internal fun glassTag(pane: GlassPane): String = "${CalmTags.GLASS}_${pane.name.lowercase()}"

/** The read card behind the number, the loop line and the curve ([ReadGroup.Card]): drawn by the middle, sized to them */
@Composable
internal fun GlassReadCard(modifier: Modifier = Modifier) {
    val c = LocalCalmColors.current
    Spacer(modifier.drawBehind { drawFrost(c, Frost.card(c), GlassCard.RADIUS) }.testTag(CalmTags.GLASS_CARD))
}

/**
 * B's hero: the number zone of the read card ([pane], from [GlassCard.pane]): the number with the round trend chip beside
 * it (only when there is a trend: spec check 6), the words (state word or pill, the reading's age, "last reading 14:12")
 * under it. [compact]: an URGENT banner shows (the number at 56 dp). LOW and URGENT LOW draw their tile and block inset
 * in the card; the bloom behind the digits only while lit.
 */
@Composable
internal fun GlassHero(
    hero: Hero, meta: Meta, pane: GlassPane, compact: Boolean, light: CalmLight.Light, modifier: Modifier = Modifier,
    /** the design's hero slot ([CalmStyle.hero]) */
    type: HeroType = HeroType.FAMILY
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    // the light rule: only the calm zone is ever lit (lit = fresh, in range, nothing abnormal)
    val lit = light == CalmLight.Light.LIT && pane == GlassPane.CALM
    val number = heroNumberText(hero, f)
    val size = heroSize(hero, compact, type)
    val weight = if (pane.form == HeroForm.LOW || pane.form == HeroForm.URGENT) type.alarmWeight else type.weight
    val arrowColor = heroArrowColor(c, hero, lit)
    // an old or missing value has no trend (as Family): no chip then, never a live-looking disc (spec check 6)
    val arrow = heroTrend(hero)
    val digitsColor = formDigitColor(c, pane.form, hero, light)
    // the tiny glow: only behind lit digits (never amber, red or grey)
    val glow = if (lit && c.glowAlpha > 0f) c.mint.copy(alpha = c.glowAlpha) else null
    val strike = heroStrike(c, hero)
    val words = metaShown(meta, hero)
    val alarm = pane == GlassPane.LOW || pane == GlassPane.URGENT
    val pads = GlassZonePads.of(alarm, compact)
    // where the digits are, for the bloom (set by the layout, read when drawn)
    val digits = remember { DigitsAt() }
    val policy = remember(pads) { GlassZonePolicy(pads, digits) }
    Layout(
        contents = listOf<@Composable () -> Unit>(
            {
                Box(Modifier.lineTrimmedTo(size)) {
                    // URGENT LOW: the arrow beside the white digits (no chip); else the digits on the axis with the chip beside them
                    if (pane == GlassPane.URGENT) HeroLine(number, digitsColor, size, arrow, arrowColor, type = type, weight = weight)
                    else Row(verticalAlignment = Alignment.CenterVertically) {
                        if (arrow != null) Spacer(Modifier.width(GlassCard.CHIP + GlassCard.CHIP_GAP))
                        HeroDigits(number, digitsColor, size, strike, glow, type = type, weight = weight)
                        if (arrow != null) {
                            Spacer(Modifier.width(GlassCard.CHIP_GAP))
                            TrendChip(arrow, arrowColor)
                        }
                    }
                }
            },
            // D/SPEC R2.2 #9: the URGENT LOW pill inverted inside the filled shape
            { if (pane == GlassPane.URGENT) Pill(stateWordText(StateWord.URGENT_LOW), c.urgentInk, filled = true, ink = c.urgent) },
            {
                if (words) {
                    // on the deep-red fill the words are white (text2 would not reach 4,5 : 1 there)
                    if (pane == GlassPane.URGENT) CompositionLocalProvider(LocalCalmColors provides c.copy(text2 = c.urgentInk, text3 = c.urgentInk)) {
                        MetaLine(meta, hero = hero)
                    }
                    else MetaLine(meta, hero = hero)
                }
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            // remembered: a state tick (the 30 s age) keeps the zone's paints (review fix)
            .then(remember(c, pane, lit) { Modifier.glassZone(c, pane, lit, digits) })
            .testTag(glassTag(pane)),
        measurePolicy = policy
    )
}

/** Where the digits' centre is in the zone, px from its top (the layout sets it, the bloom reads it when drawn) */
internal class DigitsAt(var y: Float = 0f)

/**
 * The zone's padding around its content, dp: [top] and [bottom] at full size, [minTop] and [minBottom] when the room is
 * short (an URGENT banner over the card); [side] left and right (the alarm tile's inset and padding)
 */
internal data class GlassZonePads(val top: Dp, val bottom: Dp, val minTop: Dp, val minBottom: Dp, val side: Dp) {

    companion object {

        fun of(alarm: Boolean, compact: Boolean): GlassZonePads = when {
            // the LOW tile and the URGENT LOW block: inset 8 dp in the card, 10 dp inside (4 when short)
            alarm   -> GlassZonePads(
                GlassCard.ALARM_INSET + GlassCard.ALARM_PAD, GlassCard.ALARM_INSET + GlassCard.ALARM_PAD,
                GlassCard.ALARM_INSET + 4.dp, GlassCard.ALARM_INSET + 4.dp, GlassCard.ALARM_INSET + GlassCard.ALARM_PAD
            )
            compact -> GlassZonePads(GlassCard.ZONE_TOP_COMPACT, GlassCard.ZONE_BOTTOM_COMPACT, 4.dp, 2.dp, GlassCard.ALARM_INSET + GlassCard.ALARM_PAD)
            else    -> GlassZonePads(GlassCard.ZONE_TOP, GlassCard.ZONE_BOTTOM, 8.dp, 4.dp, GlassCard.ALARM_INSET + GlassCard.ALARM_PAD)
        }
    }
}

/**
 * The number zone's fit (spec check 11: the card yields to the banner's text first): measured, never a per-state flag.
 * At full size the pads, the number line, the URGENT LOW pill and the words; with less room the pads and the words' gap
 * shrink to their minimum, then the number line is drawn smaller down to [CalmFit.HERO_FLOOR_SCALE]; the words never
 * shrink (as Family's meta line). An adaptive hero ([HeroGroup]): min intrinsic height < max, with the min put so the
 * middle's model infers the real floor ([MiddleRules.split], as [HaloGeometry.reportedMin]).
 */
private class GlassZonePolicy(private val pads: GlassZonePads, private val digits: DigitsAt) : MultiContentMeasurePolicy {

    /** The pads, the words' gap and the number's scale */
    private class Plan(val padTop: Int, val padBottom: Int, val wordsGap: Int, val scale: Float)

    /** The parts' heights: the number line, the pill with its gap, the words (0 = none) */
    private class Parts(val number: Int, val pill: Int, val words: Int)

    private fun Density.gaps(p: Parts): Pair<Int, Int> =
        if (p.words > 0) GlassCard.WORDS_GAP.roundToPx() to GlassCard.WORDS_GAP_MIN.roundToPx() else 0 to 0

    /** At full size */
    private fun Density.natural(p: Parts): Int = pads.top.roundToPx() + p.number + p.pill + gaps(p).first + p.words + pads.bottom.roundToPx()

    /** The smallest form: minimum pads and gap, the number at the floor */
    private fun Density.floor(p: Parts): Float =
        pads.minTop.roundToPx() + p.number * CalmFit.HERO_FLOOR_SCALE + p.pill + gaps(p).second + p.words + pads.minBottom.roundToPx()

    private fun Density.plan(p: Parts, room: Int): Plan {
        val top = pads.top.roundToPx()
        val bottom = pads.bottom.roundToPx()
        val (gap, minGap) = gaps(p)
        val minTop = pads.minTop.roundToPx()
        val minBottom = pads.minBottom.roundToPx()
        val natural = natural(p)
        if (room >= natural) return Plan(top, bottom, gap, 1f)
        val slack = (top - minTop) + (bottom - minBottom) + (gap - minGap)
        val short = natural - room
        if (short <= slack) {
            val k = 1f - short.toFloat() / max(1, slack)
            val t = minTop + ((top - minTop) * k).roundToInt()
            val g = minGap + ((gap - minGap) * k).roundToInt()
            return Plan(t, (room - t - p.number - p.pill - g - p.words).coerceAtLeast(minBottom), g, 1f)
        }
        val s = if (p.number <= 0) 1f
        else ((room - minTop - minBottom - minGap - p.pill - p.words).toFloat() / p.number).coerceIn(CalmFit.HERO_FLOOR_SCALE, 1f)
        return Plan(minTop, minBottom, minGap, s)
    }

    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (numberM, pillM, wordsM) = measurables
        val w = constraints.maxWidth
        val side = pads.side.roundToPx()
        val inner = Constraints(maxWidth = (w - 2 * side).coerceAtLeast(0))
        val numberP = numberM.map { it.measure(inner) }
        val pillP = pillM.map { it.measure(inner) }
        val wordsP = wordsM.map { it.measure(inner) }
        val pillH = pillP.sumOf { it.height }
        val pillGap = if (pillH > 0) CalmSize.URGENT_PILL_GAP.roundToPx() else 0
        val parts = Parts(numberP.sumOf { it.height }, pillGap + pillH, wordsP.sumOf { it.height })
        val room = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE
        val p = plan(parts, room)
        val numberDrawn = (parts.number * p.scale).roundToInt()
        val h = (p.padTop + numberDrawn + parts.pill + (if (parts.words > 0) p.wordsGap + parts.words else 0) + p.padBottom).coerceAtLeast(constraints.minHeight)
        digits.y = p.padTop + numberDrawn / 2f
        return layout(w, h) {
            var y = p.padTop
            numberP.forEach { n ->
                n.placeWithLayer((w - n.width) / 2, y) {
                    scaleX = p.scale
                    scaleY = p.scale
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
            }
            y += numberDrawn + pillGap
            pillP.forEach { it.place((w - it.width) / 2, y); y += it.height }
            y += p.wordsGap
            wordsP.forEach { it.place((w - it.width) / 2, y); y += it.height }
        }
    }

    private fun IntrinsicMeasureScope.parts(measurables: List<List<IntrinsicMeasurable>>, width: Int): Parts {
        val (numberM, pillM, wordsM) = measurables
        val inner = (width - 2 * pads.side.roundToPx()).coerceAtLeast(0)
        val pillH = pillM.sumOf { it.maxIntrinsicHeight(inner) }
        return Parts(
            numberM.sumOf { it.maxIntrinsicHeight(inner) },
            if (pillH > 0) CalmSize.URGENT_PILL_GAP.roundToPx() + pillH else 0,
            wordsM.sumOf { it.maxIntrinsicHeight(inner) }
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int =
        natural(parts(measurables, width))

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int {
        val p = parts(measurables, width)
        val top = natural(p)
        // the middle infers the floor as min − (max − min) · (MIN − FLOOR) / (1 − MIN): put min where that is the real floor
        val q = (CalmFit.HERO_MIN_SCALE - CalmFit.HERO_FLOOR_SCALE) / (1f - CalmFit.HERO_MIN_SCALE)
        return min(top, ceil((floor(p) + q * top) / (1f + q)).toInt())
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        (measurables.flatten().maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0) + 2 * pads.side.roundToPx()

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        (measurables.flatten().maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0) + 2 * pads.side.roundToPx()
}

/** The Glass watch face's round trend chip: a 36 dp disc (material), the arrow inside in the hero's arrow colour */
@Composable
private fun TrendChip(arrow: TrendArrow, color: Color) {
    val c = LocalCalmColors.current
    Box(
        Modifier
            .size(GlassCard.CHIP)
            .drawBehind {
                val r = size.minDimension / 2f
                drawCircle(if (c.dark) Color.Black.copy(alpha = 0.45f) else c.text.copy(alpha = 0.06f), r)
                drawCircle(if (c.dark) Color.White.copy(alpha = 0.18f) else c.text.copy(alpha = 0.12f), r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
            },
        contentAlignment = Alignment.Center
    ) { TrendArrowView(arrow, color, GlassCard.CHIP_ARROW, strokeShare = GlassCard.CHIP_ARROW_STROKE) }
}

/**
 * The number zone behind its content: the bloom behind the lit digits ([digits], from the zone's top), the darker LOW
 * tile with its vermilion edge, or the filled URGENT LOW block, inset in the card. Dithered against OLED banding. No blur.
 */
private fun Modifier.glassZone(c: CalmColors, pane: GlassPane, lit: Boolean, digits: DigitsAt): Modifier = drawWithCache {
    val inset = GlassCard.ALARM_INSET.toPx()
    val r = GlassCard.ALARM_RADIUS.toPx()
    val edge = GlassCard.ALARM_EDGE.toPx()
    val tileAt = Offset(inset, inset)
    val tile = Size((size.width - 2 * inset).coerceAtLeast(0f), (size.height - 2 * inset).coerceAtLeast(0f))
    val bloomAlpha = GlassCard.bloomAlpha(c)
    val bloom = if (pane == GlassPane.CALM && lit && bloomAlpha > 0f) {
        val rx = GlassCard.BLOOM_W.toPx() / 2f
        val colors = IntArray(HeroLight.BLOOM_SHARES.size) { k -> c.mint.copy(alpha = bloomAlpha * HeroLight.BLOOM_SHARES[k]).toArgb() }
        Paint().apply {
            isAntiAlias = true
            isDither = true
            shader = RadialGradient(0f, 0f, rx, colors, HeroLight.BLOOM_STOPS, Shader.TileMode.CLAMP)
        }
    } else null
    onDrawBehind {
        when (pane) {
            GlassPane.CALM, GlassPane.STALE -> bloom?.let { p ->
                val rx = GlassCard.BLOOM_W.toPx() / 2f
                val ry = GlassCard.BLOOM_H.toPx() / 2f
                // clipped to the card's top corners: the bloom never spills over the card's edge
                drawIntoCanvas { canvas ->
                    val nc = canvas.nativeCanvas
                    nc.save()
                    val corner = GlassCard.RADIUS.toPx()
                    nc.clipPath(android.graphics.Path().apply {
                        addRoundRect(0f, 0f, size.width, size.height, floatArrayOf(corner, corner, corner, corner, 0f, 0f, 0f, 0f), android.graphics.Path.Direction.CW)
                    })
                    nc.translate(size.width / 2f, digits.y)
                    nc.scale(1f, ry / rx)
                    nc.drawCircle(0f, 0f, rx, p)
                    nc.restore()
                }
            }

            GlassPane.LOW                   -> {
                drawRoundRect(if (c.dark) Color.Black.copy(alpha = GlassCard.LOW_FILL_ALPHA) else c.text.copy(alpha = 0.04f), tileAt, tile, CornerRadius(r))
                drawRoundRect(c.red, tileAt + Offset(edge / 2f, edge / 2f), Size(tile.width - edge, tile.height - edge), CornerRadius((r - edge / 2f).coerceAtLeast(0f)), style = Stroke(edge))
            }

            GlassPane.URGENT                -> {
                drawRoundRect(c.urgent, tileAt, tile, CornerRadius(r))
                // the vermilion edge on the dark field (the light palette's urgent is the red itself, as Family's block)
                if (c.dark) drawRoundRect(c.red, tileAt + Offset(edge / 2f, edge / 2f), Size(tile.width - edge, tile.height - edge), CornerRadius((r - edge / 2f).coerceAtLeast(0f)), style = Stroke(edge))
            }
        }
    }
}
