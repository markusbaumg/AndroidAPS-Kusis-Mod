package app.aaps.kusi.calmhome.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.BasalNow
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.Facts
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.RunningTt
import kotlin.math.sqrt

// ---------------------------------------------------------------- C "Orbit" with satellites: the discs (30 Nov 2026)

/**
 * The four stations on Orbit's ring (ORBIT-WATCH SPEC §3), at their clock angle (degrees from 12, clockwise): COB at 11,
 * BASAL at 1, IOB at 7 (over Insulin), TARGET or the running TT at 5 (over Target). The watch's LOOP disc is not drawn
 * (the loop's state and age stay in the status capsule, §7). The order is TalkBack's: KH, BASAL, then the curve, IOB,
 * TARGET.
 */
internal enum class DiscStation(val clock: Float) { COB(330f), BASAL(30f), IOB(210f), TARGET(150f) }

/**
 * A disc's look (SPEC §3.1): [LIT] while the number is lit ([CalmLight], the same flag), [UNLIT] when the light is out,
 * [QUIET] for a value that is only background (the profile target, COB under 5 g), [WELL] in LOW and URGENT LOW (no hue,
 * no light: nothing competes with the alarm), [UNKNOWN] while AAPS has no value ("–", never "0"). No look is ever a
 * safety tone: red, amber and mint stay with the number, the ring and the rows.
 */
internal enum class DiscLook { LIT, UNLIT, QUIET, WELL, UNKNOWN }

/** A disc's family hue (the watch's Orbit colours, `OrbitWatchface`): its rim and its body */
internal enum class DiscHue(val rim: Color, val body: Color) {
    IOB(Color(0xFF5BB8E8), Color(0xFF3A9CE0)),
    COB(Color(0xFFE2CBAE), Color(0xFF9A8A76)),
    BASAL(Color(0xFFC9D3E6), Color(0xFF6A80B0)),
    TT(Color(0xFFD08CF0), Color(0xFFA050D8)),
    SLATE(Color(0xFF8A93A8), Color(0xFF5A6478))
}

/** The value's ink: [VALUE] the watch's value white (the palette's text by night and in the light palette) */
internal enum class DiscInk { VALUE, TEXT, TEXT2, TEXT3, PURPLE }

/**
 * One disc's content, display only (pure, [OrbitDiscs.of]). [value] as drawn ("1,25", "0", "–", "7,8–8,3"); [range]:
 * a range TT's two ends, drawn on two lines when one line does not fit ([OrbitDiscFit]); [tt]: the running TT (the
 * caption "TT" and its spoken source and end).
 */
internal data class DiscContent(
    val station: DiscStation,
    val value: String,
    val look: DiscLook,
    val hue: DiscHue,
    val ink: DiscInk,
    val tt: RunningTt? = null,
    val range: Pair<String, String>? = null
) {

    val known: Boolean get() = look != DiscLook.UNKNOWN
}

/** What the four discs show, from the state the mapper built (never recomputed, nothing new from AAPS) */
internal object OrbitDiscs {

    /** The unknown value: never "0" (spec check M6) */
    const val UNKNOWN = "–"

    /**
     * The discs in TalkBack's order (COB, BASAL, IOB, TARGET). [hero] and [banner] give the ring's form ([Orbit.rim]):
     * LOW and URGENT LOW turn every disc into a well; [light] is the number's light (a disc is lit only with it).
     */
    fun of(facts: Facts, basal: BasalNow, hero: Hero, light: CalmLight.Light, banner: Boolean, mmol: Boolean, f: CalmFormat): List<DiscContent> {
        val form = Orbit.rim(hero, banner).form
        val alarm = form == HeroForm.LOW || form == HeroForm.URGENT
        val lit = light == CalmLight.Light.LIT && form == HeroForm.CALM
        fun look(quiet: Boolean = false) = when {
            alarm -> DiscLook.WELL
            quiet -> DiscLook.QUIET
            lit   -> DiscLook.LIT
            else  -> DiscLook.UNLIT
        }
        fun ink(look: DiscLook) = when (look) {
            DiscLook.LIT, DiscLook.UNLIT -> DiscInk.VALUE
            DiscLook.QUIET               -> DiscInk.TEXT2
            DiscLook.WELL                -> DiscInk.TEXT
            DiscLook.UNKNOWN             -> DiscInk.TEXT3
        }
        fun unknown(s: DiscStation, hue: DiscHue) = DiscContent(s, UNKNOWN, DiscLook.UNKNOWN, hue, DiscInk.TEXT3)

        val cob = facts.cobAll?.takeIf { facts.cobKnown }?.let { g ->
            val l = look(quiet = g < CalmStateMapper.COB_MIN_G)
            DiscContent(DiscStation.COB, f.grams(g), l, DiscHue.COB, ink(l))
        } ?: unknown(DiscStation.COB, DiscHue.COB)

        val basalDisc = BasalNow.rate(basal)?.let { rate ->
            val l = look()
            // spec check M3: a stopped or disconnected pump's "0" is drawn in text, never dimmed
            val valueInk = if (basal == BasalNow.Stopped) DiscInk.TEXT else ink(l)
            DiscContent(DiscStation.BASAL, if (rate == 0.0) "0" else f.insulin(rate), l, DiscHue.BASAL, valueInk)
        } ?: unknown(DiscStation.BASAL, DiscHue.BASAL)

        val iob = if (facts.iobKnown) look().let { l -> DiscContent(DiscStation.IOB, f.insulin(facts.iob), l, DiscHue.IOB, ink(l)) }
        else unknown(DiscStation.IOB, DiscHue.IOB)

        val tt = facts.tt
        val target = when {
            // a running TT: violet, its value kept in purple in a well (the TT stays recognisable in a low)
            tt != null                 -> look().let { l ->
                DiscContent(
                    DiscStation.TARGET, f.ttValue(tt, mmol), l, DiscHue.TT, if (l == DiscLook.WELL) DiscInk.PURPLE else ink(l), tt = tt,
                    range = if (tt.isRange) f.glucose(tt.lowMgdl, mmol) to f.glucose(tt.highMgdl, mmol) else null
                )
            }
            // the profile target: quiet (a running non-TT target keeps the facts row's purple)
            facts.target.isNotEmpty() -> look(quiet = true).let { l ->
                DiscContent(DiscStation.TARGET, f.stockNumbers(facts.target), l, DiscHue.SLATE, if (facts.targetActive) DiscInk.PURPLE else ink(l))
            }
            else                       -> unknown(DiscStation.TARGET, DiscHue.SLATE)
        }
        return listOf(cob, basalDisc, iob, target)
    }
}

/** The disc's test tag, one per station */
internal fun discTag(s: DiscStation): String = "${CalmTags.ORBIT}_disc_${s.name.lowercase()}"

/** The disc's caption, in caps: "IOB", "COB" / "KH", "BASAL", "TARGET" / "ZIEL", "TT" */
@Composable
@ReadOnlyComposable
internal fun discCaption(d: DiscContent): String = stringResource(
    when (d.station) {
        DiscStation.COB    -> R.string.kusi_calm_disc_cob
        DiscStation.BASAL  -> R.string.kusi_calm_disc_basal
        DiscStation.IOB    -> R.string.kusi_calm_disc_iob
        DiscStation.TARGET -> if (d.tt != null) R.string.kusi_calm_disc_tt else R.string.kusi_calm_disc_target
    }
)

/**
 * What TalkBack says for a disc (SPEC §3.1): "Active insulin, 1,25 units", "Carbs on board, 0 grams", "Basal now, 0,85
 * units per hour", "Target, 5,5", "Temp target 7,9, by automation, until 13:01, 4 minutes left"; unknown: "Active
 * insulin, not known yet". The caption is not read on its own.
 */
@Composable
internal fun discLabel(d: DiscContent, now: Long): String {
    val f = LocalCalmFormat.current
    if (!d.known) {
        val name = stringResource(
            when (d.station) {
                DiscStation.COB    -> R.string.kusi_calm_a11y_disc_cob_name
                DiscStation.BASAL  -> R.string.kusi_calm_a11y_disc_basal_name
                DiscStation.IOB    -> R.string.kusi_calm_a11y_disc_iob_name
                DiscStation.TARGET -> R.string.kusi_calm_target
            }
        )
        return stringResource(R.string.kusi_calm_a11y_disc_unknown, name)
    }
    val tt = d.tt
    return when (d.station) {
        DiscStation.COB    -> stringResource(R.string.kusi_calm_a11y_disc_cob, d.value)
        DiscStation.BASAL  -> stringResource(R.string.kusi_calm_a11y_disc_basal, d.value)
        DiscStation.IOB    -> stringResource(R.string.kusi_calm_a11y_disc_iob, d.value)
        DiscStation.TARGET -> if (tt == null) stringResource(R.string.kusi_calm_a11y_disc_target, d.value)
        else stringResource(
            R.string.kusi_calm_a11y_disc_tt, d.value, ttSourceText(tt.source, tt.sceneName),
            tt.end?.let { end ->
                stringResource(R.string.kusi_calm_a11y_disc_tt_until, f.time(end), stringResource(R.string.kusi_calm_a11y_span_left, spokenSpan(end - now)))
            } ?: stringResource(R.string.kusi_calm_tt_no_end)
        )
    }
}

// ---------------------------------------------------------------- the measured text fit

/**
 * The disc's text, measured (SPEC §3.1, spec check M7): the value 18 sp / 600, tabular, fits the chord 0,30 r above the
 * centre less 8 dp, shrinking to 12 sp; the caption 10 sp / 500 caps, +6 % tracking over the theme's, fits the chord
 * 0,55 r below the centre less 6 dp: the tracking goes first, then the size, to 9 sp. A range TT that does not fit on one
 * line at 14 sp takes two lines at 14 sp (down to 12) without its caption. Nothing is cut or ellipsized: where the
 * floors do not fit, [Fit.fits] is false and the ring draws its discs larger ([minRadius]).
 */
internal object OrbitDiscFit {

    val VALUE: TextUnit = 18.sp
    val VALUE_MIN: TextUnit = 12.sp
    val RANGE: TextUnit = 14.sp
    val CAPTION: TextUnit = 10.sp
    val CAPTION_MIN: TextUnit = 9.sp
    const val CAPTION_TRACKING = 0.06f
    val VALUE_PAD: Dp = 8.dp
    val CAPTION_PAD: Dp = 6.dp

    /** Value → caption */
    val LINE_GAP: Dp = 2.dp
    private const val STEP = 0.5f
    private const val TRACK_STEP = 0.02f

    /** The value's chord (0,30 r above the centre) and the caption's (0,55 r below), less their pads, px */
    fun valueWidth(r: Float, d: Density): Float = 2f * r * sqrt(1f - 0.30f * 0.30f) - with(d) { VALUE_PAD.toPx() }
    fun captionWidth(r: Float, d: Density): Float = 2f * r * sqrt(1f - 0.55f * 0.55f) - with(d) { CAPTION_PAD.toPx() }

    class Fit(val value: List<TextLayoutResult>, val caption: TextLayoutResult?, val fits: Boolean) {

        val height: Int get() = value.sumOf { it.size.height } + (caption?.size?.height ?: 0)
    }

    private fun trimmed(base: TextStyle, size: TextUnit, weight: FontWeight, tracking: TextUnit? = null) = base.merge(
        TextStyle(
            fontSize = size, lineHeight = size, fontWeight = weight, fontFeatureSettings = CalmType.TABULAR,
            letterSpacing = tracking ?: base.letterSpacing,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
        )
    )

    private fun TextMeasurer.line(text: String, style: TextStyle, d: Density) =
        measure(text, style, overflow = TextOverflow.Visible, softWrap = false, maxLines = 1, density = d)

    /** The base's tracking in em (the phone's font may add some, as the Samsung font does: [AppTextTheme]), else 0 */
    private fun baseTracking(base: TextStyle): Float = base.letterSpacing.takeIf { it.isEm }?.value ?: 0f

    /** Sizes from [max] down to [min] in 0,5 sp steps */
    private fun sizes(max: TextUnit, min: TextUnit): List<TextUnit> {
        val out = mutableListOf<TextUnit>()
        var s = max.value
        while (s >= min.value - 0.001f) {
            out += s.sp
            s -= STEP
        }
        return out
    }

    /** The texts of [value] / [range] and [caption] in a disc of radius [r] px */
    fun fit(tm: TextMeasurer, d: Density, base: TextStyle, value: String, range: Pair<String, String>?, caption: String, r: Float): Fit {
        val vw = valueWidth(r, d)
        val cw = captionWidth(r, d)
        val gap = with(d) { LINE_GAP.toPx() }
        val block = 2f * r - with(d) { VALUE_PAD.toPx() }
        val cap = fitCaption(tm, d, base, caption, cw)
        // one line: down to 12 sp (a range down to 14 sp, then two lines)
        val oneMin = if (range != null) RANGE else VALUE_MIN
        for (s in sizes(VALUE, oneMin)) {
            val v = tm.line(value, trimmed(base, s, FontWeight.SemiBold), d)
            if (v.size.width <= vw && v.size.height + gap + cap.first.size.height <= block) return Fit(listOf(v), cap.first, cap.second)
        }
        if (range != null) for (s in sizes(RANGE, VALUE_MIN)) {
            val lines = listOf("${range.first}–", range.second).map { tm.line(it, trimmed(base, s, FontWeight.SemiBold), d) }
            if (lines.all { it.size.width <= vw } && lines.sumOf { it.size.height } + gap <= block) return Fit(lines, null, true)
        }
        // nothing fits at the floor: drawn at the floor, never cut; the ring raises the disc ([minRadius])
        return Fit(listOf(tm.line(value, trimmed(base, VALUE_MIN, FontWeight.SemiBold), d)), cap.first, false)
    }

    /** The caption: the tracking first (from +6 % down to the theme's), then the size to 9 sp; second = it fits */
    private fun fitCaption(tm: TextMeasurer, d: Density, base: TextStyle, caption: String, width: Float): Pair<TextLayoutResult, Boolean> {
        val t0 = baseTracking(base)
        var t = t0 + CAPTION_TRACKING
        while (t >= t0 - 0.0001f) {
            val l = tm.line(caption, trimmed(base, CAPTION, FontWeight.Medium, t.em), d)
            if (l.size.width <= width) return l to true
            t -= TRACK_STEP
        }
        for (s in sizes(CAPTION, CAPTION_MIN)) {
            val l = tm.line(caption, trimmed(base, s, FontWeight.Medium, t0.em), d)
            if (l.size.width <= width) return l to true
        }
        return tm.line(caption, trimmed(base, CAPTION_MIN, FontWeight.Medium, t0.em), d) to false
    }

    /**
     * The smallest disc radius, px, at which every disc's text fits at its floors (spec check M7: EN "TARGET" at font 1,3
     * with a wide font does not fit a 56 dp disc): at least [from], at most [until], in 1 dp steps; [until] where even
     * that is short. A larger disc never fits less (its chords are wider), so the steps are searched by halves (review
     * 1609: about 5 fits of the four discs instead of up to 22).
     */
    fun minRadius(tm: TextMeasurer, d: Density, base: TextStyle, texts: List<Triple<String, Pair<String, String>?, String>>, from: Float, until: Float): Float {
        val step = with(d) { 1.dp.toPx() }
        fun fitsAt(k: Int) = texts.all { (v, range, cap) -> fit(tm, d, base, v, range, cap, from + k * step).fits }
        // the steps from, from + 1 dp, … below until; the first that fits, else until
        val n = kotlin.math.ceil((until - from) / step).toInt()
        if (n <= 0) return until
        var lo = 0
        var hi = n
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (fitsAt(mid)) hi = mid else lo = mid + 1
        }
        return if (lo < n) from + lo * step else until
    }
}

// ---------------------------------------------------------------- the drawing

/** The watch's disc material (`OrbitWatchface.drawBall`): the base it mixes toward the hue, and the body's stops */
internal object DiscInkSet {

    val BASE = Color(0xFF07090E)
    val VALUE = Color(0xFFEEF2F7)
    val LABEL = Color(0xFFB8C0D0)
    val NEUTRAL_RIM = Color(0xFF3A4250)
    val UNKNOWN_RIM = Color(0xFF2C323D)

    /** The body's radial stops: centre lit, mid, dark, edge (DISC_LIT / MID / DARK / EDGE) */
    val STOPS = floatArrayOf(0.48f, 0.32f, 0.18f, 0.12f)

    /** The light from the upper left: the body's centre and radius in shares of r */
    const val LIGHT_X = -0.34f
    const val LIGHT_Y = -0.42f
    const val LIGHT_R = 1.42f

    /** The specular: white at 68 / 255, at (−0,36 r, −0,5 r), radius 0,42 r; the lit BASAL body is a step darker (review) */
    const val SPECULAR = 68f / 255f
    const val BASAL_BODY = 0.8f
    const val NIGHT = 0.7f

    /** The rim per look: lit 85 %, unlit 55 % (the family's), 1,5 dp */
    const val RIM_LIT = 0.85f
    const val RIM_UNLIT = 0.55f
    val RIM: Dp = 1.5.dp

    /** The cut of the field around the disc (the ring's track stops at it) */
    val CUT: Dp = 3.dp

    /** The light palette: the hue at 10 % on the paper, the rim at 70 % lit, the text3 at 40 % else */
    const val PAPER_BODY = 0.10f
    const val PAPER_RIM_LIT = 0.70f
    const val PAPER_RIM = 0.40f

    /** The value's colour */
    fun value(ink: DiscInk, c: CalmColors): Color = when (ink) {
        DiscInk.VALUE  -> if (c.dark && !c.night) VALUE else c.text
        DiscInk.TEXT   -> c.text
        DiscInk.TEXT2  -> c.text2
        DiscInk.TEXT3  -> c.text3
        DiscInk.PURPLE -> c.purple
    }

    /** The caption's colour */
    fun caption(look: DiscLook, c: CalmColors): Color = when (look) {
        DiscLook.LIT, DiscLook.UNLIT -> if (c.dark && !c.night) LABEL else c.text2
        DiscLook.WELL                -> c.text2
        DiscLook.QUIET, DiscLook.UNKNOWN -> c.text3
    }

    /** The body's hue and its strength per look (dark field) */
    fun body(look: DiscLook, hue: DiscHue): Pair<Color, Float> = when (look) {
        DiscLook.LIT     -> hue.body to (if (hue == DiscHue.BASAL) BASAL_BODY else 1f)
        DiscLook.UNLIT   -> DiscHue.SLATE.body to 1f
        DiscLook.QUIET   -> DiscHue.SLATE.body to 0.55f
        DiscLook.WELL    -> DiscHue.SLATE.body to 0.50f
        DiscLook.UNKNOWN -> DiscHue.SLATE.body to 0.50f
    }

    /** The rim's colour per look and palette */
    fun rim(look: DiscLook, hue: DiscHue, c: CalmColors): Color {
        val k = if (c.night) NIGHT else 1f
        if (!c.dark) return when (look) {
            DiscLook.LIT -> hue.rim.copy(alpha = PAPER_RIM_LIT)
            else         -> c.text3.copy(alpha = PAPER_RIM)
        }
        return when (look) {
            DiscLook.LIT     -> hue.rim.copy(alpha = RIM_LIT * k)
            DiscLook.UNLIT   -> hue.rim.copy(alpha = RIM_UNLIT * k)
            DiscLook.QUIET, DiscLook.WELL -> NEUTRAL_RIM.copy(alpha = k)
            DiscLook.UNKNOWN -> UNKNOWN_RIM.copy(alpha = k)
        }
    }
}

/** The disc's body, rim and light at [centre], radius [r] px (the watch's recipe, gradients only, no blur) */
internal fun DrawScope.drawDisc(look: DiscLook, hue: DiscHue, c: CalmColors, centre: Offset, r: Float) {
    // the cut: the field around the disc, so the ring's track stops at it (the watch's dark contact ring)
    drawCircle(c.bg, r + DiscInkSet.CUT.toPx(), centre)
    val rimStroke = DiscInkSet.RIM.toPx()
    if (!c.dark) {
        // the light palette: a paper well, no specular
        val (h, _) = DiscInkSet.body(look, hue)
        val tint = if (look == DiscLook.LIT || look == DiscLook.UNLIT) DiscInkSet.PAPER_BODY else DiscInkSet.PAPER_BODY * 0.6f
        drawCircle(lerp(c.bg, if (look == DiscLook.LIT || look == DiscLook.UNLIT) hue.body else h, tint), r, centre)
        drawRim(look, DiscInkSet.rim(look, hue, c), centre, r, rimStroke)
        return
    }
    val k = if (c.night) DiscInkSet.NIGHT else 1f
    val (h, strength) = DiscInkSet.body(look, hue)
    val s = DiscInkSet.STOPS
    val body = Brush.radialGradient(
        0f to lerp(DiscInkSet.BASE, h, s[0] * strength * k), 0.45f to lerp(DiscInkSet.BASE, h, s[1] * strength * k),
        0.85f to lerp(DiscInkSet.BASE, h, s[2] * strength * k), 1f to lerp(DiscInkSet.BASE, h, s[3] * strength * k),
        center = Offset(centre.x + DiscInkSet.LIGHT_X * r, centre.y + DiscInkSet.LIGHT_Y * r), radius = r * DiscInkSet.LIGHT_R
    )
    drawCircle(body, r, centre)
    val topLeft = Offset(centre.x - r, centre.y - r)
    val box = Size(2f * r, 2f * r)
    if (look == DiscLook.LIT || look == DiscLook.UNLIT) {
        // the specular (unlit at half), the lower-right inner shade and the upper-left rim light
        val spec = DiscInkSet.SPECULAR * k * (if (look == DiscLook.LIT) 1f else 0.5f)
        val sc = Offset(centre.x - 0.36f * r, centre.y - 0.5f * r)
        drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = spec), 1f to Color.Transparent, center = sc, radius = 0.42f * r), 0.42f * r, sc)
        val inset = 1.5.dp.toPx()
        drawArc(Color.Black.copy(alpha = 100f / 255f), 0f, 150f, false, Offset(topLeft.x + inset, topLeft.y + inset), Size(box.width - 2 * inset, box.height - 2 * inset), style = Stroke(1.2.dp.toPx()))
        drawArc(Color.White.copy(alpha = 105f / 255f * k * (if (look == DiscLook.LIT) 1f else 0.6f)), 190f, 90f, false, Offset(topLeft.x + inset, topLeft.y + inset), Size(box.width - 2 * inset, box.height - 2 * inset), style = Stroke(1.dp.toPx()))
    }
    drawRim(look, DiscInkSet.rim(look, hue, c), centre, r, rimStroke)
}

private fun DrawScope.drawRim(look: DiscLook, color: Color, centre: Offset, r: Float, stroke: Float) {
    val effect = if (look == DiscLook.UNKNOWN) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())) else null
    drawCircle(color, r - stroke / 2f, centre, style = Stroke(stroke, pathEffect = effect))
}

/** The space around the drawn disc that still answers a tap (SPEC §3.1: the disc + 4 dp, at least 48 dp) */
internal val DISC_TOUCH: Dp = 4.dp

/**
 * One disc ([d]) in its box: the disc is drawn at the box's half less [DISC_TOUCH]; the value and the caption fitted
 * to it ([OrbitDiscFit]). A single tap only ([onClick], an existing path: the IOB split, the Target action, the Loop
 * sheet; null = not a control, as COB); never a hold or a double tap, never a dose or a target change (spec check M11).
 * One TalkBack node with its words ([discLabel]).
 */
@Composable
internal fun OrbitDisc(
    d: DiscContent,
    now: Long,
    onClick: (() -> Unit)?,
    clickLabel: String?,
    modifier: Modifier = Modifier,
    /** facts compact: the disc's card is open, its rim and a 12 dp glow at 14 % in this accent; null = not lit */
    lit: Color? = null,
    /** facts compact: "Details shown" / "Details hidden" on a disc that toggles a card, null = none */
    state: String? = null
) {
    val c = LocalCalmColors.current
    val tm = rememberTextMeasurer()
    val base = LocalTextStyle.current
    val caption = discCaption(d)
    val label = discLabel(d, now)
    val draw = remember(d, c, caption, base, tm, lit) {
        Modifier.drawWithCache {
            val r = size.minDimension / 2f - DISC_TOUCH.toPx()
            val centre = Offset(size.width / 2f, size.height / 2f)
            val fit = if (r > 0f) OrbitDiscFit.fit(tm, this, base, d.value, d.range, caption, r) else null
            val valueColor = DiscInkSet.value(d.ink, c)
            val captionColor = DiscInkSet.caption(d.look, c)
            onDrawBehind {
                if (r <= 0f || fit == null) return@onDrawBehind
                drawDisc(d.look, d.hue, c, centre, r)
                if (lit != null) drawCircle(lit.copy(alpha = 0.60f), r - 0.75.dp.toPx(), centre, style = Stroke(1.5.dp.toPx()))
                val gap = OrbitDiscFit.LINE_GAP.toPx()
                val block = fit.height + if (fit.caption != null) gap else 0f
                var y = centre.y - block / 2f
                fit.value.forEach { l ->
                    drawText(l, valueColor, Offset(centre.x - l.size.width / 2f, y))
                    y += l.size.height
                }
                fit.caption?.let { l -> drawText(l, captionColor, Offset(centre.x - l.size.width / 2f, y + gap)) }
            }
        }
    }
    // review 1610: the lit glow, a 12 dp ring at 14 % fading out from the disc's edge, drawn before the clip (inside it,
    // only 4 dp of it showed)
    val glow = if (lit == null) Modifier else Modifier.drawBehind {
        val r = size.minDimension / 2f - DISC_TOUCH.toPx()
        if (r <= 0f) return@drawBehind
        val outer = r + 12.dp.toPx()
        drawCircle(
            Brush.radialGradient(0f to lit.copy(alpha = 0.14f), r / outer to lit.copy(alpha = 0.14f), 1f to lit.copy(alpha = 0f), center = center, radius = outer),
            outer, center
        )
    }
    Spacer(
        modifier
            .then(glow)
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                if (state != null) stateDescription = state
            }
            .testTag(discTag(d.station))
            .then(draw)
    )
}
