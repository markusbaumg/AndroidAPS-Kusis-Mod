package app.aaps.kusi.calmhome.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.CalmQuiet
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.model.Meta
import app.aaps.kusi.calmhome.model.StateWord
import kotlin.math.min

/**
 * The glucose value with its arrow: neutral number in range, amber above, an outlined tile for LOW, a filled block for
 * URGENT LOW, grey with a red strike when stale, "– –" without data. Never colour alone (§4.2). Abnormal states get
 * louder by shape, fill and words, not by size. Sizes are fixed dp ([CalmType.HERO]), so a large font scale never grows
 * the number.
 *
 * Redesign 29 Nov 2026 (D "Family"): while [light] is lit ([CalmLight]: fresh, in range, nothing abnormal) the digits
 * are the palette's pale mint with the tiny glow behind them and the arrow is mint; unlit, an in-range number is
 * neutral with a neutral arrow (mint means "fresh and fine", never anything else). The bloom is the screen's backdrop
 * ([heroBackdrop]). The calm number's digits sit on the screen's axis (the arrow hangs to the right, as in D), so the
 * bloom is centred on them. Halo, Glass and Orbit draw their own hero ([DeviceHero]); this is Family's, and theirs
 * wherever their frame steps aside (the bare number).
 *
 * Review fixes: the URGENT LOW block holds its pill (filled white with urgent-red text, D/SPEC R2.2 #9), so block,
 * 72 dp number and pill are one filled object; the arrow is a drawn stroke with round caps, about the digits' stem.
 */
@Composable
internal fun HeroView(
    hero: Hero,
    compact: Boolean,
    modifier: Modifier = Modifier,
    light: CalmLight.Light = CalmLight.Light.UNLIT,
    /** the design's hero slot ([CalmStyle.hero]) */
    type: HeroType = HeroType.FAMILY
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val number = heroNumberText(hero, f)
    val size = heroSize(hero, compact, type)
    val lit = light == CalmLight.Light.LIT
    val arrowColor = heroArrowColor(c, hero, lit)
    val tile = RoundedCornerShape(CalmSize.LOW_TILE_RADIUS)
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        when (hero.kind) {
            HeroKind.NUMBER       -> {
                val color = if (hero.frozen) c.text3 else calmDigitColor(c, hero, light)
                // the tiny glow: only behind lit digits (never under amber, red or grey digits)
                val glow = if (lit && c.glowAlpha > 0f) c.mint.copy(alpha = c.glowAlpha) else null
                HeroLine(number, color, size, hero.arrow, arrowColor, glow = glow, digitsOnAxis = true, type = type)
            }

            HeroKind.LOW_TILE     -> Box(
                Modifier
                    .border(2.dp, c.red, tile)
                    .padding(horizontal = CalmSize.LOW_TILE_PAD_H, vertical = CalmSize.LOW_TILE_PAD_V)
            ) { HeroLine(number, c.red, size, hero.arrow, arrowColor, type = type, weight = type.alarmWeight) }

            // D/SPEC R2.2 #9 (safety judge): the pill inside the block, inverted, so in greyscale the filled block with
            // its white pill can never be read as LOW's outlined tile and outlined pill
            HeroKind.URGENT_BLOCK -> Column(
                Modifier
                    .clip(tile)
                    .background(c.urgent)
                    .then(if (c.dark) Modifier.border(2.dp, c.red, tile) else Modifier)
                    .padding(horizontal = CalmSize.URGENT_BLOCK_PAD_H, vertical = CalmSize.URGENT_BLOCK_PAD_V),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HeroLine(number, c.urgentInk, size, hero.arrow, arrowColor, type = type, weight = type.alarmWeight)
                Spacer(Modifier.height(CalmSize.URGENT_PILL_GAP))
                Pill(stateWordText(StateWord.URGENT_LOW), c.urgentInk, filled = true, ink = c.urgent)
            }

            HeroKind.STALE        -> HeroLine(number, c.text3, size, null, arrowColor, strikeColor = heroStrike(c, hero), type = type)
            HeroKind.NO_DATA      -> HeroLine(number, c.text3, size, null, arrowColor, type = type)
        }
    }
}

/** The digits without a value */
internal const val NO_VALUE = "– –"

/**
 * What the digits say, in every design: the value, or "– –". No data (30 min or older, [HeroKind.NO_DATA]) never shows
 * its old value, although the mapper carries it (§7: no data never looks fresh; review fix: Halo drew the old value at
 * full size without the strike from 30 min on). Stale (12–30 min) shows its value grey and struck ([heroStrike]).
 */
internal fun heroNumberText(hero: Hero, f: CalmFormat): String =
    if (hero.kind == HeroKind.NO_DATA) NO_VALUE else hero.glucoseMgdl?.let { f.glucose(it, hero.mmol) } ?: NO_VALUE

/** The trend a design draws: none for an old or missing value (as Family), none for [TrendArrow.NONE] */
internal fun heroTrend(hero: Hero): TrendArrow? =
    if (hero.kind == HeroKind.STALE || hero.kind == HeroKind.NO_DATA) null else hero.arrow?.takeIf { it != TrendArrow.NONE }

/** The stale strike, in every design: red across an old value (12–30 min), none otherwise */
internal fun heroStrike(c: CalmColors, hero: Hero): Color? = if (hero.kind == HeroKind.STALE) c.red else null

/** A calm number's digits, in every design: amber above range, else lit pale mint or neutral ([heroDigitColor]) */
internal fun calmDigitColor(c: CalmColors, hero: Hero, light: CalmLight.Light): Color =
    if (hero.range == GlucoseRange.ABOVE || hero.range == GlucoseRange.HIGH) c.amber else heroDigitColor(c, light)

/**
 * The four rungs of every design's shape ladder (A's ring, B's pane, C's orbit; never colour alone, §7). The digits'
 * colour follows the rung ([formDigitColor]).
 */
internal enum class HeroForm { CALM, LOW, URGENT, OLD }

/** The digits' colour on a rung: white on URGENT LOW's fill, red in LOW, grey when old, else as a calm number */
internal fun formDigitColor(c: CalmColors, form: HeroForm, hero: Hero, light: CalmLight.Light): Color = when (form) {
    HeroForm.URGENT -> c.urgentInk
    HeroForm.LOW    -> c.red
    HeroForm.OLD    -> c.text3
    HeroForm.CALM   -> calmDigitColor(c, hero, light)
}

/**
 * The digits' line box trimmed to [size] (the specs' line height 1): the text's own line box is the font's ascent and
 * descent (1,17 × the size, 13,5 dp of air above the cap at 64 dp), so a frame that holds the number around its line
 * box (B's pane) reserves the size only, the box centred on it. Nothing is clipped (the ink is inside the size).
 */
internal fun Modifier.lineTrimmedTo(size: Dp): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minHeight = 0))
    val h = min(p.height, size.roundToPx()).coerceAtLeast(constraints.minHeight)
    layout(p.width, h) { p.place(0, (h - p.height) / 2) }
}

/**
 * The number's size (every device, from its hero slot [type]; Family: 64 dp, 56 with an URGENT banner ([compact]),
 * 56 ([HeroType.stale]) stale or frozen (re-panel 1603: a frozen value is drawn like an old one, without the strike: it is not old), 72 dp
 * only for URGENT LOW (64 with a banner)
 */
internal fun heroSize(hero: Hero, compact: Boolean, type: HeroType = HeroType.FAMILY): Dp = when {
    hero.kind == HeroKind.STALE        -> type.stale
    hero.frozen                        -> type.stale
    hero.kind == HeroKind.URGENT_BLOCK -> if (compact) type.size else type.urgent
    else                               -> if (compact) type.compact else type.size
}

/**
 * The arrow's colour (every device): grey while the delivery or the readings are not trusted, mint in range only while
 * lit ([CalmLight]), else the range's colour
 */
internal fun heroArrowColor(c: CalmColors, hero: Hero, lit: Boolean): Color = when {
    hero.arrowGrey -> c.text3
    else           -> when (hero.range) {
        GlucoseRange.IN_RANGE                 -> if (lit) c.mint else c.text2
        GlucoseRange.ABOVE, GlucoseRange.HIGH -> c.amber
        GlucoseRange.LOW                      -> c.red
        GlucoseRange.URGENT_LOW               -> c.urgentInk
        null                                  -> c.text3
    }
}

/**
 * The number and its arrow. [digitsOnAxis]: a leading space as wide as the arrow and its gap (D's `.sp`), so the digits,
 * not the digits with the arrow, are centred and the bloom behind them is centred on the digits.
 */
@Composable
internal fun HeroLine(
    text: String, color: Color, size: Dp, arrow: TrendArrow?, arrowColor: Color, strikeColor: Color? = null, glow: Color? = null,
    digitsOnAxis: Boolean = false, type: HeroType = HeroType.FAMILY, weight: FontWeight = type.weight
) {
    val showArrow = arrow != null && arrow != TrendArrow.NONE
    val arrowBox = size * CalmType.ARROW_SHARE
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (showArrow && digitsOnAxis) Spacer(Modifier.width(trendArrowWidth(arrow!!, arrowBox) + CalmSize.ARROW_GAP))
        HeroDigits(text, color, size, strikeColor, glow, type = type, weight = weight)
        if (showArrow) {
            Spacer(Modifier.width(CalmSize.ARROW_GAP))
            TrendArrowView(arrow!!, arrowColor, arrowBox)
        }
    }
}

/**
 * The digits alone, at [size] dp (never sp): weight 500, slightly tightened, tabular figures, the line trimmed to the
 * size; [glow] = the tiny glow behind lit digits, [strikeColor] = the stale strike. Shared by D's line and A's ring.
 */
@Composable
internal fun HeroDigits(
    text: String, color: Color, size: Dp, strikeColor: Color? = null, glow: Color? = null, modifier: Modifier = Modifier,
    type: HeroType = HeroType.FAMILY, weight: FontWeight = type.weight
) {
    val density = LocalDensity.current
    val fontSize = with(density) { size.toSp() }
    val glowPx = with(density) { HeroLight.GLOW_RADIUS.toPx() }
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        lineHeight = fontSize,
        // the size carries the number: weight 500, slightly tightened, tabular figures (SCALE_REVIEW §5.1)
        fontWeight = weight,
        letterSpacing = type.tracking,
        textAlign = TextAlign.Center,
        style = TextStyle(
            fontFeatureSettings = CalmType.TABULAR,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
            shadow = glow?.let { Shadow(it, Offset.Zero, glowPx) }
        ),
        modifier = modifier
            .semantics { heading() }
            .then(
                if (strikeColor != null) Modifier.drawWithContent {
                    drawContent()
                    val y = this.size.height * 0.52f
                    drawLine(strikeColor, Offset(0f, y), Offset(this.size.width, y), strokeWidth = CalmSize.STRIKE.toPx())
                } else Modifier
            )
    )
}

/** How many arrows a trend draws (double and triple overlap) */
private fun arrowCount(arrow: TrendArrow): Int = when (arrow) {
    TrendArrow.DOUBLE_UP, TrendArrow.DOUBLE_DOWN -> 2
    TrendArrow.TRIPLE_UP, TrendArrow.TRIPLE_DOWN -> 3
    else                                         -> 1
}

/** The overlap of a double or triple arrow: this share of one arrow's box */
private const val ARROW_OVERLAP = 0.45f

/** The width [TrendArrowView] takes for [arrow] in boxes of [size] */
internal fun trendArrowWidth(arrow: TrendArrow, size: Dp): Dp = size * arrowCount(arrow) - size * ARROW_OVERLAP * (arrowCount(arrow) - 1)

/**
 * One or two arrows (double / triple), turned to the trend. Review fix: a drawn arrow with round caps and joins, its
 * stroke [CalmType.ARROW_STROKE_SHARE] of the box (about the digits' stem), the glyph filling the box but a hair at
 * each side, so it sits close to the digits (D: about 21 dp, a 2,9 dp stroke, 11 dp from the digits).
 */
@Composable
fun TrendArrowView(arrow: TrendArrow, color: Color, size: Dp, strokeShare: Float = CalmType.ARROW_STROKE_SHARE) {
    val angle = when (arrow) {
        TrendArrow.TRIPLE_UP, TrendArrow.DOUBLE_UP, TrendArrow.SINGLE_UP       -> -90f
        TrendArrow.FORTY_FIVE_UP                                               -> -45f
        TrendArrow.FLAT, TrendArrow.NONE                                       -> 0f
        TrendArrow.FORTY_FIVE_DOWN                                             -> 45f
        TrendArrow.SINGLE_DOWN, TrendArrow.DOUBLE_DOWN, TrendArrow.TRIPLE_DOWN -> 90f
    }
    Row(horizontalArrangement = Arrangement.spacedBy(-size * ARROW_OVERLAP)) {
        repeat(arrowCount(arrow)) {
            Canvas(Modifier.size(size).rotate(angle)) { drawArrow(color, strokeShare) }
        }
    }
}

/** A right-pointing arrow in this box: shaft and head as one round-capped stroke */
private fun DrawScope.drawArrow(color: Color, strokeShare: Float = CalmType.ARROW_STROKE_SHARE) {
    val s = size.minDimension
    val w = s * strokeShare
    val y = size.height / 2f
    val left = s * 0.17f
    val tip = s * 0.83f
    val head = s * 0.27f
    val path = Path().apply {
        moveTo(left, y)
        lineTo(tip, y)
        moveTo(tip - head, y - head)
        lineTo(tip, y)
        lineTo(tip - head, y + head)
    }
    drawPath(path, color, style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * The line under the number (redesign 29 Nov 2026, [CalmQuiet]): nothing while all is well. The state word of every
 * range but in range (in the AOD placement, under the number; URGENT LOW's pill is inside its block), the reading's age
 * from 6 min ("8 min ago", FROZEN at any age), and for stale or missing glucose its pill with "last reading 14:12" (one
 * age only, §9.1). No delta: a tap on the number opens Glance, which shows it.
 *
 * C20: a FlowRow that wraps whole items; the age, or "last reading 14:12", is never dropped or cut.
 */
@Composable
fun MetaLine(meta: Meta, modifier: Modifier = Modifier, hero: Hero? = null) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val word = CalmQuiet.word(meta, hero)
    val ageMin = CalmQuiet.age(meta)
    val age = ageMin?.let { m -> stringResource(R.string.kusi_calm_age_minutes, m.toInt()) }
    val lastReading = if (metaIsStale(meta))
        meta.lastReadingAt?.let { stringResource(R.string.kusi_calm_last_reading, f.time(it)) } ?: stringResource(R.string.kusi_calm_no_reading)
    else null
    if (word == null && age == null && lastReading == null) return
    FlowRow(
        modifier.fillMaxWidth().testTag(CalmTags.META).calmSheetAnchor(CalmSheetAnchorSink.Kind.META), // KUSI: calm wizard (W3)
        horizontalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        val parts = mutableListOf<@Composable () -> Unit>()
        word?.let { w -> parts += { StateWordView(w) } }
        age?.let { a -> parts += { MetaText(a, if (CalmQuiet.ageAmber(ageMin)) c.amber else c.text2) } } // KUSI HW11: amber 6 to 11 min
        lastReading?.let { l -> parts += { MetaText(l) } }
        parts.forEachIndexed { k, part ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (k > 0) Text(SEPARATOR, color = c.text3, fontSize = CalmType.BODY)
                part()
            }
        }
    }
}

/**
 * The row under the number in Orbit and in Glass's glucose glass (Orbit SPEC §4, moved here from OrbitRing for Glass's
 * two glasses, 1 Dec 2026): the state word or pill first (LOW, HIGH, NO DATA, FROZEN), then the delta and the age
 * ("+0,0 · 1 min"); for old or missing glucose "last reading 14:12" in place of the delta and the age (one age only,
 * §9.1). 13 sp, 500, text2. [unit]: the delta with its short unit ("+0,1 mmol/L · 1 min", Glass); Orbit draws it
 * without (false, unchanged).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeltaAgeWords(meta: Meta, hero: Hero, unit: Boolean = false) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val word = CalmQuiet.word(meta, hero)
    val stale = metaIsStale(meta)
    val unitText = if (unit) stringResource(if (hero.mmol) R.string.kusi_calm_unit_mmol_short else R.string.kusi_calm_unit_mgdl_short) else null
    val delta = meta.deltaMgdl?.takeIf { !stale && !hero.frozen }?.let { f.delta(it, hero.mmol) }?.let { d -> unitText?.let { d + " " + it } ?: d }
    val age = if (stale) meta.lastReadingAt?.let { stringResource(R.string.kusi_calm_last_reading, f.time(it)) } ?: stringResource(R.string.kusi_calm_no_reading)
    else meta.ageMinutes?.let { stringResource(R.string.kusi_calm_ago_minutes, it.toInt()) }
    // KUSI HW11: the age of a fresh reading in amber from 6 min (the one table of every surface), the delta stays text2
    val ageColour = if (!stale && CalmQuiet.ageAmber(meta.ageMinutes)) c.amber else c.text2
    val words = buildAnnotatedString {
        delta?.let { append(it) }
        age?.let { a ->
            if (delta != null) append(" · ")
            withStyle(SpanStyle(color = ageColour)) { append(a) }
        }
    }
    if (word == null && words.isEmpty()) return
    FlowRow(
        Modifier.testTag(CalmTags.META).calmSheetAnchor(CalmSheetAnchorSink.Kind.META), // KUSI: calm wizard (W3)
        horizontalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        word?.let { StateWordView(it) }
        if (word != null && words.isNotEmpty()) Spacer(Modifier.width(8.dp))
        if (words.isNotEmpty()) Text(words, color = c.text2, fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Whether [MetaLine] draws anything for [meta] and [hero] (the hero group leaves out its gap otherwise) */
fun metaShown(meta: Meta, hero: Hero? = null): Boolean = CalmQuiet.word(meta, hero) != null || CalmQuiet.age(meta) != null || metaIsStale(meta)

internal fun metaIsStale(meta: Meta): Boolean =
    meta.word == StateWord.NO_DATA || meta.word == StateWord.LAST_LOW || meta.word == StateWord.LAST_HIGH

private const val SEPARATOR = "  ·  "

@Composable
private fun MetaText(text: String, color: Color = LocalCalmColors.current.text2) {
    Text(text, color = color, fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE, fontWeight = FontWeight.Medium, maxLines = 1)
}

@Composable
@ReadOnlyComposable
fun stateWordText(w: StateWord): String = when (w) {
    StateWord.IN_RANGE    -> stringResource(R.string.kusi_calm_word_in_range)
    StateWord.ABOVE_RANGE -> stringResource(R.string.kusi_calm_word_above_range)
    StateWord.HIGH        -> stringResource(R.string.kusi_calm_word_high)
    StateWord.LOW         -> stringResource(R.string.kusi_calm_word_low)
    StateWord.URGENT_LOW  -> stringResource(R.string.kusi_calm_word_urgent_low)
    StateWord.NO_DATA     -> stringResource(R.string.kusi_calm_word_no_data)
    StateWord.LAST_LOW    -> stringResource(R.string.kusi_calm_word_last_low)
    StateWord.LAST_HIGH   -> stringResource(R.string.kusi_calm_word_last_high)
    StateWord.FROZEN      -> stringResource(R.string.kusi_calm_word_frozen)
}

@Composable
fun StateWordView(w: StateWord) {
    val c = LocalCalmColors.current
    val text = stateWordText(w)
    when (w) {
        // not drawn on the home screen (in range = no word, CalmQuiet.word); neutral if ever shown: mint means "lit"
        StateWord.IN_RANGE    -> Text(text, color = c.text2, fontSize = CalmType.BODY, fontWeight = FontWeight.SemiBold, maxLines = 1)
        StateWord.ABOVE_RANGE -> Text(text, color = c.amber, fontSize = CalmType.BODY, fontWeight = FontWeight.SemiBold, maxLines = 1)
        StateWord.HIGH        -> Pill(text, c.amber, filled = false)
        StateWord.LOW         -> Pill(text, c.red, filled = false)
        StateWord.URGENT_LOW  -> Pill(text, c.urgent, filled = true, ink = c.urgentInk)
        StateWord.NO_DATA     -> Pill(text, c.text3, filled = false)
        StateWord.LAST_LOW    -> Pill(text, c.red, filled = false)
        // C26: grey outlined, the hero stays grey and struck through: an old high never looks current
        StateWord.LAST_HIGH   -> Pill(text, c.text3, filled = false)
        // re-panel 1603: grey outlined like NO DATA; the hero is grey too, so a frozen value never looks fresh
        StateWord.FROZEN      -> Pill(text, c.text3, filled = false)
    }
}

/**
 * A state pill: body size, 700, +6 % tracking, radius 8; outlined (LOW, HIGH, NO DATA) or filled (URGENT LOW: white
 * inside its block, urgent fill on a sheet's strip)
 */
@Composable
internal fun Pill(text: String, color: Color, filled: Boolean, ink: Color = color) {
    val shape = RoundedCornerShape(CalmSize.PILL_RADIUS)
    Box(
        Modifier
            .clip(shape)
            .then(if (filled) Modifier.background(color) else Modifier.border(1.5.dp, color, shape))
            .padding(horizontal = CalmSize.PILL_PAD_H, vertical = CalmSize.PILL_PAD_V)
    ) {
        Text(text, color = ink, fontSize = CalmType.BODY, fontWeight = FontWeight.Bold, letterSpacing = CalmType.PILL_TRACKING, maxLines = 1)
    }
}
