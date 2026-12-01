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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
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
 * The glucose glass's forms in B "Glass": an alarm changes the form, never its colour alone (DESIGN_AND_PLAN §7). Two
 * glasses (1 Dec 2026): the form is the whole glucose glass G1 ([GlassNumberGlass]), never a tile inside it; the curve
 * glass G2 stays calm frost in every state. The state's words sit inside G1.
 */
enum class GlassPane(internal val form: HeroForm) {

    /** Calm (in range or above, the age from 6 min, a row or a banner): the calm frost; the bloom only while lit */
    CALM(HeroForm.CALM),

    /** LOW: G1 darker (black 40 % over the frost), a 2 dp vermilion edge, red digits, the LOW pill */
    LOW(HeroForm.LOW),

    /** URGENT LOW: G1 filled deep red, a 2 dp vermilion edge (dark), white digits with the arrow beside them, the inverted pill */
    URGENT(HeroForm.URGENT),

    /** Stale, no data or frozen: the frost with a dashed grey edge, no highlight, no bloom, no trend chip, the grey number (struck when old) */
    STALE(HeroForm.OLD)
}

/**
 * B "Glass" (DISTINCT SPEC §6, the home widget and the Glass watch face on the phone): a soft, low-saturation aurora
 * behind everything (teal top left, indigo right, blue bottom left; material, it never takes a state hue), and **two
 * glasses** in one column (owner, 1 Dec 2026: "let's make 2 glasses, one for the glucose, one for the curve";
 * [ReadGroup.Glasses]): the glucose glass G1 ([GlassNumberGlass]: the number, 72 dp 600, with the watch's round trend
 * chip beside it, the delta and age line, the loop line) and the curve glass G2 ([GlassCurveGlass]: the 3 h curve on the
 * watch's band, [CurveBand.TINT], with the range chip and the hour labels under it). Both gutter to gutter, radius 24,
 * 12 dp apart (8 under an URGENT banner); G1 hugs its content, G2 takes the rest of the middle and ends at its foot. The
 * facts are frosted pills, the controls frosted tiles ([ControlMaterial.FROST]).
 *
 * Material and light ([CalmLight]): the aurora, both glasses, the tiles and the chip's disc are drawn always. Only while
 * lit: a soft mint bloom inside G1 behind the digits, the band's mint, the pale-mint digits and their glow, the mint chip
 * arrow, the now-dot's halo.
 *
 * G1's form follows the state ([GlassPane], [pane]): LOW darkens it and gives it the red edge, URGENT LOW fills it,
 * stale, no data and frozen dash its edge. G2 stays calm frost. Both stay under a banner and a red row (G1 compact under
 * a banner, unlit); G1 yields to the banner's text first: it shrinks, then G2 becomes the summary glass.
 *
 * Display only: the glasses are not controls of their own (a tap on the number is the hero's tap: Glance; the curve's
 * double tap cycles its range), nothing is sent.
 */
object GlassCard {

    // ---- the two glasses (1 Dec 2026)

    /** Both glasses: gutter to gutter, radius 24 (the capsule 22, the tiles 20) */
    val RADIUS: Dp = 24.dp

    /** Between the glasses (the aurora shows in it, no touch target): 12 dp, 8 under an URGENT banner */
    val GAP: Dp = 12.dp
    val GAP_BANNER: Dp = 8.dp

    /** Air above G1 at most (none under a banner), and G1's growth at most (half above, half under its content) */
    val AIR_MAX: Dp = 12.dp
    val GROW_MAX: Dp = 32.dp

    /** G2's value area before G1 grows (the slot's [CurveFrame.valueMax] after) */
    val VALUE_COMFORT: Dp = 260.dp

    /** The plot inside G2: 16 dp from its left edge, 8 from its right (the plot's own 8 dp right inset makes the band end 16 dp from it), 12 above, 10 under */
    val PLOT_INSET_START: Dp = 16.dp
    val PLOT_INSET_END: Dp = 8.dp
    val CURVE_PAD_TOP: Dp = 12.dp
    val CURVE_PAD_BOTTOM: Dp = 10.dp

    /** G2 as the summary glass: 10 dp above and under the summary line */
    val SUMMARY_PAD: Dp = 10.dp

    /**
     * G2's tight form (review fix, a LOW under an URGENT banner at font 1,3 lost its falling line): 6 dp above and under
     * the plot, tried before the summary glass; with still less room the plot drops its scale row ([CalmCurve])
     */
    val CURVE_PAD_TIGHT: Dp = 6.dp

    // ---- the glucose glass G1

    /** Padding above and under its content: 20 / 18 dp (at least 8 / 6), compact (under a banner) 14 / 12 (6 / 4), LOW and URGENT LOW 18 / 16 (8 / 8) */
    val ZONE_TOP: Dp = 20.dp
    val ZONE_BOTTOM: Dp = 18.dp
    val ZONE_TOP_MIN: Dp = 8.dp
    val ZONE_BOTTOM_MIN: Dp = 6.dp
    val ZONE_TOP_COMPACT: Dp = 14.dp
    val ZONE_BOTTOM_COMPACT: Dp = 12.dp
    val ZONE_TOP_COMPACT_MIN: Dp = 6.dp
    val ZONE_BOTTOM_COMPACT_MIN: Dp = 4.dp
    val ALARM_TOP: Dp = 18.dp
    val ALARM_BOTTOM: Dp = 16.dp
    val ALARM_MIN: Dp = 8.dp

    /** The words are measured 18 dp in from G1's sides */
    val ZONE_SIDE: Dp = 18.dp

    /** With the loop line in G1: the zone's pad under the words 8 dp (at least 4), the line 16 dp from G1's sides, 14 dp (at least 8) from its bottom */
    val ZONE_BOTTOM_LINE: Dp = 8.dp
    val ZONE_BOTTOM_LINE_MIN: Dp = 4.dp
    val LINE_INSET: Dp = 16.dp
    val LINE_BOTTOM: Dp = 14.dp
    val LINE_BOTTOM_MIN: Dp = 8.dp

    /** LOW and URGENT LOW: a 2 dp vermilion edge in place of the 1 dp one */
    val ALARM_EDGE: Dp = 2.dp

    /** LOW's darker glass (the watch's contrast fix): black at this alpha over the frost (light: the ink at 4 %) */
    const val LOW_FILL_ALPHA = 0.40f

    /** Stale, no data, frozen: the 1 dp edge dashed 6 on, 4 off (a shape cue, like Orbit's dashed ring) */
    val OLD_DASH: Dp = 6.dp
    val OLD_GAP: Dp = 4.dp

    /**
     * The dashed edge's colour: the old digits' grey ([CalmColors.text3], opaque). Review fix: in the frost's own edge
     * colour (the ink at 10 %) it was about 1,1 : 1 to the light aurora, the shape cue gone; text3 keeps at least 3 : 1
     * to the aurora outside and to the frost inside in every palette (WCAG 1.4.11; dark 3,1, light 3,4)
     */
    fun oldEdge(c: CalmColors): Color = c.text3

    /** Number line → words */
    val WORDS_GAP: Dp = 8.dp

    /** the words' gap when the room is short */
    val WORDS_GAP_MIN: Dp = 2.dp

    // ---- the trend chip (the Glass watch face's): a 36 dp disc, the arrow 22 dp inside with a 2,4 dp stroke, 14 dp from the digits

    val CHIP: Dp = 36.dp
    val CHIP_GAP: Dp = 14.dp
    val CHIP_ARROW: Dp = 22.dp
    const val CHIP_ARROW_STROKE = 2.4f / 22f

    // ---- the bloom inside G1, only while lit: 240 × 112 dp on the digits, 14 % (night 6 %, light 8 %), clipped to G1's
    // rounded rectangle; with the 20 dp pad and the 72 dp number its ellipse ends at G1's top edge, never a cut edge

    val BLOOM_W: Dp = 240.dp
    val BLOOM_H: Dp = 112.dp
    fun bloomAlpha(c: CalmColors): Float = if (!c.dark) 0.08f else if (c.night) 0.06f else 0.14f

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

    // ---- the glass of the range chip under the curve (quieter than the glasses)

    val CONTROLS_DAY = CalmGlass(top = Color(0x13FFFFFF), bottom = Color(0x09FFFFFF), edge = Color(0x12FFFFFF), highlight = Color(0x1FFFFFFF))
    val CONTROLS_NIGHT = CalmGlass(top = Color(0x0AFFFFFF), bottom = Color(0x05FFFFFF), edge = Color(0x0BFFFFFF), highlight = Color(0x0EFFFFFF))

    /** G1's form for [hero]: both glasses stay in every state, G1's form follows the alarm */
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
 * ([drawFrost]). The two glasses [pane] (darker at the top than the old card, so the words over the aurora keep their
 * contrast); the tiles [card]; the capsule more solid (spec check 2: the status row's red, amber and text2 keep at least
 * 4,5 : 1 over the aurora's brightest pixel); the chips at 60 % of [card].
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

        /** The tiles (once the read card): smoke 62 → 70 %, frost white 10 → 3 %, edge 24 %, highlight 34 %, sheen 6 % */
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

        /**
         * The two glasses (1 Dec 2026): smoke 66 → 72 %, frost white 6 → 2 %, sheen 3 %, edge 18 %, highlight 40 %: the
         * top no longer milky, the aurora shows at the edges. Night: smoke and frost halved, sheen 1,5 %, edge 12 %,
         * highlight 22 %. Light: white 78 → 60 %, the ink's edge at 10 %, no highlight
         */
        private val PANE_DARK = Frost(
            smokeTop = Color(36, 42, 60).copy(alpha = 0.66f), smokeBottom = Color(16, 19, 30).copy(alpha = 0.72f),
            frostTop = Color.White.copy(alpha = 0.06f), frostBottom = Color.White.copy(alpha = 0.02f),
            edge = Color.White.copy(alpha = 0.18f), highlight = Color.White.copy(alpha = 0.40f), sheen = Color.White.copy(alpha = 0.03f)
        )
        private val PANE_NIGHT = PANE_DARK.times(0.5f).copy(
            edge = Color.White.copy(alpha = 0.12f), highlight = Color.White.copy(alpha = 0.22f), sheen = Color.White.copy(alpha = 0.015f)
        )
        private val PANE_LIGHT = Frost(
            smokeTop = Color.Transparent, smokeBottom = Color.Transparent,
            frostTop = Color.White.copy(alpha = 0.78f), frostBottom = Color.White.copy(alpha = 0.60f),
            edge = INK.copy(alpha = 0.10f), highlight = Color.Transparent, sheen = Color.Transparent
        )

        /** The glasses' frost for the palette */
        fun pane(c: CalmColors): Frost = if (!c.dark) PANE_LIGHT else if (c.night) PANE_NIGHT else PANE_DARK

        /** The tiles' frost for the palette (night: every alpha halved) */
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

/**
 * G1, the glucose glass behind the number, its words and the loop line ([ReadGroup.Glasses]): drawn by the middle, sized
 * to them, in [pane]'s form ([drawNumberGlass])
 */
@Composable
internal fun GlassNumberGlass(pane: GlassPane, modifier: Modifier = Modifier) {
    val c = LocalCalmColors.current
    Spacer(modifier.drawBehind { drawNumberGlass(c, pane) }.testTag(CalmTags.GLASS_NUMBER))
}

/** G2, the curve glass behind the plot (or the summary line): the calm frost in every state */
@Composable
internal fun GlassCurveGlass(modifier: Modifier = Modifier) {
    val c = LocalCalmColors.current
    Spacer(modifier.drawBehind { drawFrost(c, Frost.pane(c), GlassCard.RADIUS) }.testTag(CalmTags.GLASS_CURVE))
}

/**
 * G1's forms: CALM the frost ([Frost.pane]); LOW the frost without highlight and sheen, black 40 % over it (light: the
 * ink at 4 %) and a 2 dp vermilion edge (centred 1 dp inside, radius 23) in place of the 1 dp one; URGENT LOW an opaque
 * [CalmColors.urgent] fill with the 2 dp vermilion edge in dark only; STALE the frost without highlight, its 1 dp edge
 * dashed 6 / 4 in the old digits' grey ([GlassCard.oldEdge])
 */
internal fun DrawScope.drawNumberGlass(c: CalmColors, pane: GlassPane) {
    if (size.width <= 0f || size.height <= 0f) return
    val f = Frost.pane(c)
    val r = min(GlassCard.RADIUS.toPx(), min(size.width, size.height) / 2f)
    val edge = GlassCard.ALARM_EDGE.toPx()
    fun redEdge() = drawRoundRect(
        c.red, Offset(edge / 2f, edge / 2f), Size(size.width - edge, size.height - edge), CornerRadius((r - edge / 2f).coerceAtLeast(0f)), style = Stroke(edge)
    )
    when (pane) {
        GlassPane.CALM   -> drawFrost(c, f, GlassCard.RADIUS)
        GlassPane.LOW    -> {
            drawFrost(c, f.copy(edge = Color.Transparent, highlight = Color.Transparent, sheen = Color.Transparent), GlassCard.RADIUS)
            drawRoundRect(if (c.dark) Color.Black.copy(alpha = GlassCard.LOW_FILL_ALPHA) else c.text.copy(alpha = 0.04f), Offset.Zero, size, CornerRadius(r))
            redEdge()
        }
        GlassPane.URGENT -> {
            drawRoundRect(c.urgent, Offset.Zero, size, CornerRadius(r))
            // the vermilion edge on the dark field (the light palette's urgent is the red itself, as Family's block)
            if (c.dark) redEdge()
        }
        GlassPane.STALE  -> {
            // no highlight and no sheen: the grey old digits keep 3 : 1 over the aurora's brightest pixel (W3)
            drawFrost(c, f.copy(edge = Color.Transparent, highlight = Color.Transparent, sheen = Color.Transparent), GlassCard.RADIUS)
            val hair = 1.dp.toPx()
            drawRoundRect(
                GlassCard.oldEdge(c), Offset(hair / 2f, hair / 2f), Size(size.width - hair, size.height - hair), CornerRadius((r - hair / 2f).coerceAtLeast(0f)),
                style = Stroke(hair, pathEffect = PathEffect.dashPathEffect(floatArrayOf(GlassCard.OLD_DASH.toPx(), GlassCard.OLD_GAP.toPx())))
            )
        }
    }
}

/**
 * B's hero: the content of the glucose glass G1 ([pane], from [GlassCard.pane]): the number with the round trend chip
 * beside it (only when there is a trend: spec check 6), the words under it ([DeltaAgeWords] with the unit, "+0,1 mmol/L
 * · 1 min", "[NO DATA] last reading 14:12"; under an URGENT banner ([compact], the number at 56 dp) the shared quiet line,
 * [MetaLine]). [line]: the loop line sits in G1 under the zone (the zone's bottom pad 8 dp). The bloom behind the digits
 * only while lit, clipped to the zone's rounded rectangle. G1's form itself is drawn behind by the middle
 * ([GlassNumberGlass]); the zone grows with its content centred when the middle gives it more height ([GlassZonePolicy]).
 */
@Composable
internal fun GlassHero(
    hero: Hero, meta: Meta, pane: GlassPane, compact: Boolean, light: CalmLight.Light, modifier: Modifier = Modifier,
    /** the design's hero slot ([CalmStyle.hero]) */
    type: HeroType = HeroType.FAMILY,
    /** the loop line sits in G1 under the zone */
    line: Boolean = false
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
    val alarm = pane == GlassPane.LOW || pane == GlassPane.URGENT
    val pads = GlassZonePads.of(alarm, compact, line)
    // where the digits are, for the bloom (set by the layout, read when drawn)
    val digits = remember { DigitsAt() }
    val policy = remember(pads) { GlassZonePolicy(pads, digits) }
    // the delta and age line (D1: always on, like the Glass watch face and Orbit); under an URGENT banner the shared quiet
    // line (word, age from 6 min, last reading, no delta), so G1 yields to the banner's text
    val words: @Composable () -> Unit = { if (compact) MetaLine(meta, hero = hero) else DeltaAgeWords(meta, hero, unit = true) }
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
                // on the deep-red fill the words are white (text2 would not reach 4,5 : 1 there)
                if (pane == GlassPane.URGENT) CompositionLocalProvider(LocalCalmColors provides c.copy(text2 = c.urgentInk, text3 = c.urgentInk)) { words() }
                else words()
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
 * short (an URGENT banner over G1); [side] left and right (the words are measured inside it)
 */
internal data class GlassZonePads(val top: Dp, val bottom: Dp, val minTop: Dp, val minBottom: Dp, val side: Dp) {

    companion object {

        /** [line]: the loop line follows in G1, so the zone's own bottom pad is 8 dp (at least 4) */
        fun of(alarm: Boolean, compact: Boolean, line: Boolean = false): GlassZonePads {
            val p = when {
                // LOW and URGENT LOW: 18 / 16 dp, at least 8 / 8
                alarm   -> GlassZonePads(GlassCard.ALARM_TOP, GlassCard.ALARM_BOTTOM, GlassCard.ALARM_MIN, GlassCard.ALARM_MIN, GlassCard.ZONE_SIDE)
                compact -> GlassZonePads(GlassCard.ZONE_TOP_COMPACT, GlassCard.ZONE_BOTTOM_COMPACT, GlassCard.ZONE_TOP_COMPACT_MIN, GlassCard.ZONE_BOTTOM_COMPACT_MIN, GlassCard.ZONE_SIDE)
                else    -> GlassZonePads(GlassCard.ZONE_TOP, GlassCard.ZONE_BOTTOM, GlassCard.ZONE_TOP_MIN, GlassCard.ZONE_BOTTOM_MIN, GlassCard.ZONE_SIDE)
            }
            return if (line) p.copy(bottom = GlassCard.ZONE_BOTTOM_LINE, minBottom = GlassCard.ZONE_BOTTOM_LINE_MIN) else p
        }
    }
}

/**
 * The zone's fit (spec check 11: G1 yields to the banner's text first): measured, never a per-state flag. At full size
 * the pads, the number line, the URGENT LOW pill and the words; with less room the pads and the words' gap shrink to
 * their minimum, then the number line is drawn smaller down to [CalmFit.HERO_FLOOR_SCALE]; the words never shrink (as
 * Family's meta line). Given a larger minimum height (G1 grows, [GlassRules]), the content is centred in it. An
 * adaptive hero ([HeroGroup]): min intrinsic height < max, with the min put so the middle's model infers the real floor
 * ([MiddleRules.split], as [HaloGeometry.reportedMin]).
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
        val content = p.padTop + numberDrawn + parts.pill + (if (parts.words > 0) p.wordsGap + parts.words else 0) + p.padBottom
        val h = content.coerceAtLeast(constraints.minHeight)
        // G1 grown by the middle: the content centred, the growth split equally above and under it
        val shift = (h - content) / 2
        digits.y = shift + p.padTop + numberDrawn / 2f
        return layout(w, h) {
            var y = shift + p.padTop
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
 * The zone behind its content: only the bloom behind the lit digits ([digits], from the zone's top), clipped to the
 * zone's rounded rectangle (all four corners, [GlassCard.RADIUS]): G1's forms are G1's own ([drawNumberGlass]). Dithered
 * against OLED banding. No blur.
 */
private fun Modifier.glassZone(c: CalmColors, pane: GlassPane, lit: Boolean, digits: DigitsAt): Modifier = drawWithCache {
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
        bloom?.let { p ->
            val rx = GlassCard.BLOOM_W.toPx() / 2f
            val ry = GlassCard.BLOOM_H.toPx() / 2f
            // clipped to G1's rounded rectangle: the bloom never spills over its edge, never a cut band
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                nc.save()
                val corner = GlassCard.RADIUS.toPx()
                nc.clipPath(android.graphics.Path().apply { addRoundRect(0f, 0f, size.width, size.height, corner, corner, android.graphics.Path.Direction.CW) })
                nc.translate(size.width / 2f, digits.y)
                nc.scale(1f, ry / rx)
                nc.drawCircle(0f, 0f, rx, p)
                nc.restore()
            }
        }
    }
}
