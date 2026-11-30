package app.aaps.kusi.calmhome.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * How Calm home fits a real phone (review of steps 1–5, ship round C11). The app draws edge to edge, so the status bar
 * and the navigation bar come off the S24's height (content about 776 dp with gestures, 745 dp with three buttons), and
 * the text grows up to 1,3.
 *
 * - **Row 1 and the thumb zone** (context row, facts, Insulin and Target, dock) are measured first, at their full
 *   size. They never shrink and never move ([CalmHomeScreen]: a Column whose only weighted child is the middle).
 * - **The middle** (URGENT banner, scene banner, hero with its meta line, loop line, curve) takes what is left and gives
 *   way in this order ([MiddleRules.split]): the banner and the hero at their minimum (hero at [HERO_MIN_SCALE]) with
 *   room kept for the curve's summary line; the banner to its full text; the hero to [HERO_COMFORT_SCALE]; the full curve (a value area of at least
 *   [CurveMetrics.VALUE_MIN], 88 dp) if it fits, also by taking the hero back to its minimum; the hero to full size;
 *   the rest to the curve, up to [CurveMetrics.fullMax] (redesign), and beyond that air ([AIR_ABOVE_SHARE] above the
 *   number, the rest under the curve: D/SPEC R2.2 #5, the number sits close above the curve as one read group, the
 *   free height is the air above it and the gap to the touch group; SCALE_REVIEW §5.3). Without room for the full curve, one summary line in words replaces it (C11, C36) and the
 *   hero grows; what is left then is shared out over the gaps, so no empty band is taller than [MAX_EMPTY_BAND].
 *   The words never give way: the banner's title, the state word, the age, the loop line.
 * - When even the minimum does not fit, the hero number goes on to [HERO_FLOOR_SCALE]: first so the hero and its meta
 *   line stay inside the middle, then, if that is enough, so the curve's summary line fits too.
 * - Only if even that does not fit (a much larger display zoom), the middle scrolls; row 1 and the thumb zone still
 *   stay where they are.
 */
object CalmFit {

    /**
     * The hero number shrinks to this share of its size at most (redesign: 64 dp → the 48 dp fit floor of
     * SCALE_REVIEW §5.2, 56 → 42)
     */
    const val HERO_MIN_SCALE = 0.75f

    /**
     * Fixer round (beta MF2 / safety m1): only when even every part at its minimum does not fit, the number goes
     * further, to this share (64 dp → 40 dp), before anything scrolls; it stays the largest text on the screen
     */
    const val HERO_FLOOR_SCALE = 0.625f

    /** The hero grows past this share only after the curve has its full form */
    const val HERO_COMFORT_SCALE = 0.875f

    /**
     * Redesign: the curve grows up to [CurveMetrics.fullMax]; height beyond that is air (never bigger chrome, BRIEF §4),
     * this share above the number and the rest under the curve, between the read group (number and curve) and the touch
     * group (D/SPEC R2.2 #5: 74 % / 26 %; the number and the curve read as one group)
     */
    const val AIR_ABOVE_SHARE = 0.74f

    /** Space between the number and the curve (D: the number sits 12 dp above the plot) */
    val CURVE_GAP: Dp = 12.dp

    /** C11: no empty band taller than this */
    val MAX_EMPTY_BAND: Dp = 24.dp
}

// ---------------------------------------------------------------- the hero with its meta line

/**
 * The hero number above its meta line. The meta line (state word, delta, age) is measured first and keeps its size;
 * the number takes the rest and, when that is less than its own height, is drawn smaller as a whole (number, arrow,
 * LOW tile or URGENT LOW block), down to [CalmFit.HERO_MIN_SCALE]. One measure, no recomposition.
 *
 * An adaptive number (A's ring, [HaloHero]: its min intrinsic height is below its max) fits itself: it gets the room as
 * its max height and is not scaled here (its ring shrinks, packs, is drawn smaller as a whole or gives way to the bare
 * number, [HaloGeometry]). D's number has min = max and is measured and scaled exactly as before.
 *
 * Intrinsic heights: max = number + gap + meta; min = the number's min, at most number × [CalmFit.HERO_MIN_SCALE],
 * + gap + meta.
 */
@Composable
fun HeroGroup(number: @Composable () -> Unit, meta: @Composable () -> Unit, gap: Dp, modifier: Modifier = Modifier) {
    val policy = remember(gap) { HeroGroupPolicy(gap) }
    Layout(contents = listOf(number, meta), modifier = modifier, measurePolicy = policy)
}

private class HeroGroupPolicy(private val gap: Dp) : MultiContentMeasurePolicy {

    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (numberM, metaM) = measurables
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth else (numberM + metaM).maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
        val loose = Constraints(maxWidth = w)
        val gapPx = gap.roundToPx()
        val metaP = metaM.map { it.measure(loose) }
        val metaH = metaP.sumOf { it.height }
        val room = if (constraints.hasBoundedHeight) constraints.maxHeight - metaH - gapPx else Int.MAX_VALUE
        val adaptive = constraints.hasBoundedHeight && numberM.size == 1 && numberM[0].minIntrinsicHeight(w) < numberM[0].maxIntrinsicHeight(w)
        val numberP = if (adaptive) numberM.map { it.measure(Constraints(maxWidth = w, maxHeight = room.coerceAtLeast(0))) } else numberM.map { it.measure(loose) }
        val numberNat = numberP.sumOf { it.height }
        val scale = if (adaptive || numberNat <= 0 || room >= numberNat) 1f else (room.toFloat() / numberNat).coerceIn(CalmFit.HERO_FLOOR_SCALE, 1f)
        val numberH = (numberNat * scale).roundToInt()
        val h = (numberH + gapPx + metaH).coerceIn(constraints.minHeight, if (constraints.hasBoundedHeight) max(constraints.maxHeight, constraints.minHeight) else Int.MAX_VALUE)
        return layout(w, h) {
            var y = 0
            numberP.forEach { p ->
                // scaled around its top centre: the number stays centred and starts at the top
                p.placeWithLayer((w - p.width) / 2, y) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
            }
            y += numberH + gapPx
            metaP.forEach { p ->
                p.place((w - p.width) / 2, y)
                y += p.height
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int {
        val (numberM, metaM) = measurables
        val scaled = (numberM.sumOf { it.maxIntrinsicHeight(width) } * CalmFit.HERO_MIN_SCALE).roundToInt()
        return min(numberM.sumOf { it.minIntrinsicHeight(width) }, scaled) + gap.roundToPx() + metaM.sumOf { it.maxIntrinsicHeight(width) }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int {
        val (numberM, metaM) = measurables
        return numberM.sumOf { it.maxIntrinsicHeight(width) } + gap.roundToPx() + metaM.sumOf { it.maxIntrinsicHeight(width) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        measurables.flatten().maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        measurables.flatten().maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
}

// ---------------------------------------------------------------- the middle of the screen

/**
 * Everything between row 1 and the thumb zone, fitted into [viewport] px (the height the screen's Column leaves after
 * row 1 and the thumb zone). See [CalmFit] for the order in which the parts give way. The curve is always measured
 * (at zero height when there is no room, where it draws nothing), so no part is composed without being placed.
 *
 * When even the smallest form does not fit, the content is taller than [viewport] and the caller's scroll takes it.
 */
@Composable
internal fun CalmMiddle(
    viewport: Int,
    banner: (@Composable () -> Unit)?,
    scene: @Composable () -> Unit,
    hero: @Composable () -> Unit,
    line: (@Composable () -> Unit)?,
    curve: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** C11: the height of the curve's one-line summary at this width, px (the curve draws it below its full height) */
    summaryHeight: Int = 0,
    /**
     * The hero is a calm frame that yields to the banner's AAPS text ([HeroFrame.yieldsToBanner]): it is handed its share
     * less what the text still lacks, so it shrinks or gives way first. false = the split as it is (Family)
     */
    heroYields: Boolean = false,
    /** The design's read group ([CalmStyle.readGroup]): how the number and the curve hold together */
    readGroup: ReadGroup = CalmStyles.FAMILY.readGroup,
    /** The design's largest value area ([CurveFrame.valueMax]); beyond it, air */
    curveValueMax: Dp = CurveMetrics.VALUE_MAX,
    /** [ReadGroup.Card]: the card drawn behind the number, the loop line and the curve, sized to them ([GlassReadCard]) */
    card: (@Composable () -> Unit)? = null
) {
    val hasBanner = banner != null
    val hasLine = line != null
    val policy = remember(viewport, hasBanner, hasLine, summaryHeight, heroYields, readGroup, curveValueMax) {
        MiddlePolicy(viewport, hasBanner, hasLine, summaryHeight, heroYields, readGroup, curveValueMax)
    }
    val cardContent: @Composable () -> Unit = if (readGroup is ReadGroup.Card) (card ?: {}) else ({})
    Layout(contents = listOf(cardContent, banner ?: {}, scene, hero, line ?: {}, curve), modifier = modifier, measurePolicy = policy)
}

/**
 * The heights the middle gives each part, in px (pure, unit-tested). [summary]: the curve is too low for its full form
 * and draws its one-line summary; [extraGap]: px added to each of the middle's gaps (only with the summary).
 */
internal data class MiddleSplit(
    val banner: Int, val hero: Int, val curve: Int, val total: Int, val summary: Boolean = false, val extraGap: Int = 0,
    /** redesign: air above the hero and under the curve, once the curve has its largest form */
    val airTop: Int = 0, val airBelow: Int = 0
)

internal object MiddleRules {

    /**
     * Shares [viewport] out (see [CalmFit]). [fixed] = gaps (without the curve's) + scene banner + loop line, which never
     * give way. [curveFull] = the full curve's smallest height ([CurveMetrics.fullMin]); [summaryH] = the summary line's
     * height; [gaps] = how many gaps share out what is left beside a summary line. [curveMax] = the curve's largest
     * height ([CurveMetrics.fullMax]); what is left beyond it becomes air around the number ([CalmFit.AIR_ABOVE_SHARE]).
     */
    fun split(
        viewport: Int, fixed: Int, bannerMin: Int, bannerNat: Int, heroMin: Int, heroNat: Int,
        curveGap: Int, curveFull: Int, summaryH: Int, gaps: Int = 3, curveMax: Int = Int.MAX_VALUE,
        airAbove: Float = CalmFit.AIR_ABOVE_SHARE
    ): MiddleSplit {
        // the hero group's number part is (heroNat - heroMin) / (1 - MIN) tall
        val numberNat = (heroNat - heroMin) / (1f - CalmFit.HERO_MIN_SCALE)
        val over = fixed + bannerMin + heroMin + curveGap + summaryH - viewport
        if (over > 0) {
            // even the minimum does not fit with the summary line: the number goes on towards its floor, first so the
            // hero stays inside the middle, then so the summary fits as well; no curve and no summary otherwise
            val floorGive = (numberNat * (CalmFit.HERO_MIN_SCALE - CalmFit.HERO_FLOOR_SCALE)).roundToInt()
            val forHero = (over - summaryH).coerceIn(0, floorGive)
            val withSummary = over <= floorGive
            val hero = heroMin - if (withSummary) over else forHero
            val curve = if (withSummary) summaryH else 0
            return MiddleSplit(bannerMin, hero, curve, max(viewport, fixed + bannerMin + hero + curveGap + curve), summary = true)
        }
        var free = viewport - fixed - heroMin - bannerMin
        // C11 (fixer round): the curve's smallest form, its summary line, is reserved before the banner's AAPS text or
        // the hero grow, so the screen never ends with neither curve nor summary in view
        val reserve = curveGap + summaryH
        val bannerExtra = (free - reserve).coerceIn(0, max(0, bannerNat - bannerMin))
        free -= bannerExtra
        // the hero group's height at the comfort scale
        val heroComfortExtra = (numberNat * (CalmFit.HERO_COMFORT_SCALE - CalmFit.HERO_MIN_SCALE)).roundToInt()
        var heroExtra = (free - reserve).coerceIn(0, max(0, heroComfortExtra))
        free -= heroExtra
        val banner = bannerMin + bannerExtra
        val fullNeed = curveGap + curveFull
        if (free + heroExtra >= fullNeed) {
            // the full curve fits, if need be with the hero back at its minimum
            if (free < fullNeed) {
                heroExtra -= fullNeed - free
                free = fullNeed
            }
            free -= fullNeed
            val heroMore = free.coerceIn(0, max(0, heroNat - heroMin - heroExtra))
            heroExtra += heroMore
            free -= heroMore
            val curveRoom = curveFull + max(0, free)
            val curve = min(curveRoom, max(curveFull, curveMax))
            val air = curveRoom - curve
            val airTop = (air * airAbove).roundToInt()
            val hero = heroMin + heroExtra
            return MiddleSplit(
                banner, hero, curve, max(viewport, fixed + banner + hero + curveGap + curve + air),
                airTop = airTop, airBelow = air - airTop
            )
        }
        // C11: the summary line in place of the curve; the hero grows; the rest goes to the gaps
        free -= curveGap + summaryH
        val heroMore = free.coerceIn(0, max(0, heroNat - heroMin - heroExtra))
        heroExtra += heroMore
        free -= heroMore
        val extra = if (free > 0) free / (gaps + 1).coerceAtLeast(1) else 0
        val hero = heroMin + heroExtra
        val used = fixed + banner + hero + curveGap + summaryH + extra * gaps
        return MiddleSplit(banner, hero, summaryH, max(viewport, used), summary = true, extraGap = extra)
    }
}

/** [ReadGroup.Card]'s geometry, px: the card's air above it at most, the plot's and the loop line's insets, the pad under the curve */
internal object CardRules {

    /** The loop line inside the card: 16 dp from its sides */
    val LINE_INSET: Dp = 16.dp

    /** Number zone → the curve inside the card (the zone has its own padding under the number) */
    val CURVE_GAP: Dp = 4.dp

    /** The card's bottom pad under the curve's summary line (the plot keeps [ReadGroup.Card.padBottom]) */
    val SUMMARY_PAD: Dp = 4.dp

    /**
     * The air above the card: [share] of the free height, at most [max] (X3: the card is top-anchored, it never sits
     * low); the rest goes under it
     */
    fun airTop(air: Int, max: Int, share: Float): Int = min(max, (air * share).roundToInt()).coerceAtLeast(0)
}

private class MiddlePolicy(
    private val viewport: Int,
    private val hasBanner: Boolean,
    private val hasLine: Boolean,
    private val summaryHeight: Int,
    private val heroYields: Boolean = false,
    private val readGroup: ReadGroup = CalmStyles.FAMILY.readGroup,
    private val curveValueMax: Dp = CurveMetrics.VALUE_MAX
) : MultiContentMeasurePolicy {

    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (cardM, bannerM, sceneM, heroM, lineM) = measurables
        val curveM = measurables[5]
        val w = constraints.maxWidth
        val loose = Constraints(maxWidth = w)
        val card = readGroup as? ReadGroup.Card
        // Orbit with satellites: the ring owns the curve, the middle has none of its own (no curve, no summary, no gap)
        val ring = readGroup as? ReadGroup.Ring
        val airAbove = when (readGroup) {
            is ReadGroup.Stacked -> readGroup.airAbove
            is ReadGroup.Card    -> readGroup.airShare
            is ReadGroup.Ring    -> 0.5f
        }
        val gapBanner = if (hasBanner) 8.dp.roundToPx() else 0
        val gapHero = if (hasBanner) 4.dp.roundToPx() else 12.dp.roundToPx()
        val gapLine = if (hasLine) (if (card != null) 0.dp else 8.dp).roundToPx() else 0
        val curveGap = (if (card != null) CardRules.CURVE_GAP else if (ring != null) 0.dp else CalmFit.CURVE_GAP).roundToPx()
        // inside the card: the loop line and the plot keep off its edges; the card ends under the curve
        val lineInset = if (card != null) CardRules.LINE_INSET.roundToPx() else 0
        val plotStart = card?.insetStart?.roundToPx() ?: 0
        val plotW = (w - plotStart - (card?.insetEnd?.roundToPx() ?: 0)).coerceAtLeast(0)
        // the card ends padBottom under the plot, CardRules.SUMMARY_PAD under its summary line: the plot's extra pad is
        // counted as part of the full curve, so the summary line fits first (spec: the curve becomes the summary before
        // the number zone compacts)
        val padBottom = (if (card != null) minOf(card.padBottom, CardRules.SUMMARY_PAD) else 0.dp).roundToPx()
        val plotPad = (card?.padBottom?.roundToPx() ?: 0) - padBottom

        val sceneP = sceneM.map { it.measure(loose) }
        val lineP = lineM.map { it.measure(Constraints(maxWidth = (w - 2 * lineInset).coerceAtLeast(0))) }
        val fixed = gapBanner + gapHero + gapLine + sceneP.sumOf { it.height } + lineP.sumOf { it.height } + padBottom
        val gaps = 1 + (if (hasBanner) 1 else 0) + (if (hasLine) 1 else 0) + 1
        // the hero's natural height, asked before it is measured (an intrinsic asked after a child's measure in the same
        // pass makes Compose measure this layout again, and again)
        val heroNat = heroM.sumOf { it.maxIntrinsicHeight(w) }
        val bannerNat = bannerM.sumOf { it.maxIntrinsicHeight(w) }
        val bannerMin = bannerM.sumOf { it.minIntrinsicHeight(w) }
        val heroMin = heroM.sumOf { it.minIntrinsicHeight(w) }
        val split = MiddleRules.split(
            viewport = viewport,
            fixed = fixed,
            bannerMin = bannerMin,
            bannerNat = bannerNat,
            heroMin = heroMin,
            heroNat = heroNat,
            curveGap = curveGap,
            curveFull = if (ring != null) 0 else CurveMetrics.fullMinPx(this) + plotPad,
            summaryH = summaryHeight,
            gaps = gaps,
            curveMax = if (ring != null) 0 else CurveMetrics.fullMax(this, curveValueMax).roundToPx() + plotPad,
            airAbove = airAbove
        )
        // The hero is measured before the banner: an adaptive hero (A's ring, C's orbit, HeroGroup) may take less than
        // its share, its ring gave way to the bare number. What it left goes first to the banner's AAPS text, the text
        // that gives way last (review fix: C's S10 lost "Okklusion um 14:27." while the space stayed empty), then to the
        // full curve, up to its largest height; the rest is air, shared like the split's air. D's hero always takes its
        // share (within a pixel), so nothing moves for D. A calm frame that yields ([heroYields]: A's calm ring, B's calm
        // or grey card, C's dark orbit) is handed its share less what the banner's text still lacks: it shrinks or gives
        // way first, the text stays.
        val bannerShort = if (hasBanner && heroYields) max(0, bannerNat - split.banner) else 0
        val heroP = heroM.map { it.measure(Constraints(minWidth = w, maxWidth = w, maxHeight = (split.hero - bannerShort).coerceAtLeast(0))) }
        val unused = split.hero - heroP.sumOf { it.height }
        val freedAll = if (unused >= 1.dp.roundToPx()) unused else 0
        // C11: what an adaptive hero left goes first to the summary line the split had no room for
        val summaryTaken = if (split.summary && split.curve == 0 && freedAll >= summaryHeight) summaryHeight else 0
        val freed = freedAll - summaryTaken
        val bannerRoom = split.banner + if (hasBanner) min(freed, max(0, bannerNat - split.banner)) else 0
        val bannerP = bannerM.map { it.measure(Constraints(maxWidth = w, maxHeight = bannerRoom)) }
        val bannerGrew = (bannerP.sumOf { it.height } - split.banner).coerceIn(0, freed)
        val curveMaxPx = if (ring != null) 0 else CurveMetrics.fullMax(this, curveValueMax).roundToPx() + plotPad
        val curveFullPx = if (ring != null) 0 else CurveMetrics.fullMinPx(this) + plotPad
        // what the hero and the banner left over
        val rest = max(0, freed - bannerGrew)
        // Build 1608 (never a blank band): with the summary line, what was left (and the split's extra gaps) brings the
        // full curve back when it holds the curve's smallest form; else it is air around the number, not a band
        val summaryRoom = split.curve + summaryTaken
        val gapsExtra = if (split.summary) split.extraGap * gaps else 0
        val fullAgain = split.summary && summaryRoom + rest + gapsExtra >= curveFullPx
        val summary = split.summary && !fullAgain
        val extra = if (fullAgain) 0 else split.extraGap
        val curveRoom = when {
            !split.summary -> split.curve + rest
            fullAgain      -> summaryRoom + rest + gapsExtra
            else           -> summaryRoom
        }
        val curveH = if (summary) summaryRoom else min(curveRoom, max(if (fullAgain) curveFullPx else split.curve, curveMaxPx))
        val air = (if (summary) rest else curveRoom - curveH).coerceAtLeast(0)
        // the card is top-anchored: at most its air share and its cap above it, the rest under it (X3)
        val airTop = when {
            card != null -> CardRules.airTop(split.airTop + split.airBelow + air, card.airAboveMax.roundToPx(), card.airShare)
            // the ring: the air split so the drawn discs sit as far under the status row as over the foot line (F3)
            ring != null -> ring.airTop(split.airTop + split.airBelow + air, ring.belowExtra.roundToPx())
            else         -> split.airTop + (air * airAbove).roundToInt()
        }
        // the full plot is measured without the card's extra pad under it (the card draws it)
        val curveP = curveM.map { it.measure(Constraints.fixed(plotW, if (summary) curveH else (curveH - plotPad).coerceAtLeast(0))) }
        // the card behind the hero, the loop line and the curve (measured last, placed first: drawn under them)
        val heroH = heroP.sumOf { it.height }
        val heroTop = gapBanner + (if (hasBanner) bannerP.sumOf { it.height } + extra else 0) + sceneP.sumOf { it.height } + gapHero + extra + airTop
        val cardBase = heroH + (if (hasLine) gapLine + extra + lineP.sumOf { it.height } else 0) + curveGap + extra + curveH + padBottom
        // review 1610 (Glass): the air left under the card goes inside it, between the number zone and the curve. The card
        // stays top-anchored (X3) and ends at the middle's foot (12 dp above the pill row, 16 above a row): never a void
        // under it once the curve has its largest form
        val inside = if (card != null) max(0, split.total - heroTop - cardBase) else 0
        val cardH = cardBase + inside
        val cardP = if (card != null) cardM.map { it.measure(Constraints.fixed(w, cardH)) } else emptyList()
        return layout(w, split.total) {
            cardP.forEach { it.place(0, heroTop) }
            var y = 0
            if (hasBanner) {
                y += gapBanner
                bannerP.forEach { it.place(0, y); y += it.height }
                y += extra
            }
            sceneP.forEach { it.place(0, y); y += it.height }
            y += gapHero + extra + airTop
            heroP.forEach { it.place(0, y); y += it.height }
            if (hasLine) {
                y += gapLine + extra
                lineP.forEach { it.place(lineInset + (w - 2 * lineInset - it.width).coerceAtLeast(0) / 2, y); y += it.height }
            }
            y += curveGap + extra + inside
            // the rest of the air stays empty under the curve (not in Glass: inside its card, above): the gap to the touch group
            curveP.forEach { it.place(plotStart, y) }
        }
    }
}
