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
        // Glass's G1 grown by the middle (GlassRules): the number part gets that height as its minimum (0 otherwise, as before)
        val numberMin = (constraints.minHeight - metaH - gapPx).coerceIn(0, room.coerceAtLeast(0))
        val numberP = if (adaptive) numberM.map { it.measure(Constraints(maxWidth = w, minHeight = numberMin, maxHeight = room.coerceAtLeast(0))) } else numberM.map { it.measure(loose) }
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
    /** [ReadGroup.Glasses]: G1, the glass behind the number and the loop line ([GlassNumberGlass]), sized to them */
    numberGlass: (@Composable () -> Unit)? = null,
    /** [ReadGroup.Glasses]: G2, the glass behind the curve or its summary line ([GlassCurveGlass]), sized to it */
    curveGlass: (@Composable () -> Unit)? = null,
    /** [ReadGroup.Glasses]: the design's curve slot, for its chrome (the scale row) and its largest value area */
    curveFrame: CurveFrame = CalmStyles.FAMILY.curve
) {
    val hasBanner = banner != null
    val hasLine = line != null
    val policy = remember(viewport, hasBanner, hasLine, summaryHeight, heroYields, readGroup, curveValueMax, curveFrame) {
        MiddlePolicy(viewport, hasBanner, hasLine, summaryHeight, heroYields, readGroup, curveValueMax, curveFrame)
    }
    val glasses = readGroup is ReadGroup.Glasses
    val g1: @Composable () -> Unit = if (glasses) (numberGlass ?: {}) else ({})
    val g2: @Composable () -> Unit = if (glasses) (curveGlass ?: {}) else ({})
    Layout(contents = listOf(g1, g2, banner ?: {}, scene, hero, line ?: {}, curve), modifier = modifier, measurePolicy = policy)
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

/**
 * [ReadGroup.Glasses]: where the room goes once the split is done (two glasses, 1 Dec 2026; pure, unit-tested), px. G2
 * takes the rest of the middle; once its value area has its comfort size, the room beyond goes in this order: G1 grows
 * ([grow], at most [ReadGroup.Glasses.growMax]), the air above G1 ([room], at most [ReadGroup.Glasses.airMax], none under
 * a banner), the value area to its cap, and what is left inside G2 above the plot. Never a void under G2.
 */
internal object GlassRules {

    /** How much G1 grows from [air], the room the split left beyond the curve's comfort size: at most [max], none under a banner */
    fun grow(air: Int, max: Int, banner: Boolean): Int = if (banner) 0 else air.coerceIn(0, max(0, max))

    /**
     * G2 and the air above G1 from [room], the height G2 and that air have together: G2's [pads] around the curve's box,
     * the box up to [comfortBox], then up to [airMax] of air above G1, the box up to [maxBox], the rest [inside] G2
     */
    fun room(room: Int, pads: Int, comfortBox: Int, maxBox: Int, airMax: Int): GlassRoom {
        val comfort = comfortBox + pads
        if (room <= comfort) return GlassRoom(airTop = 0, glass = room, box = (room - pads).coerceAtLeast(0), inside = 0)
        var spare = room - comfort
        val air = min(spare, max(0, airMax))
        spare -= air
        val more = min(spare, max(0, maxBox - comfortBox))
        spare -= more
        return GlassRoom(airTop = air, glass = comfort + more + spare, box = comfortBox + more, inside = spare)
    }
}

/** [GlassRules.room]: the air above G1, G2's height, the curve's box inside it and the room inside G2 above the plot, px */
internal data class GlassRoom(val airTop: Int, val glass: Int, val box: Int, val inside: Int)

private class MiddlePolicy(
    private val viewport: Int,
    private val hasBanner: Boolean,
    private val hasLine: Boolean,
    private val summaryHeight: Int,
    private val heroYields: Boolean = false,
    private val readGroup: ReadGroup = CalmStyles.FAMILY.readGroup,
    private val curveValueMax: Dp = CurveMetrics.VALUE_MAX,
    private val curveFrame: CurveFrame = CalmStyles.FAMILY.curve
) : MultiContentMeasurePolicy {

    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        if (readGroup is ReadGroup.Glasses) return measureGlasses(readGroup, measurables, constraints)
        val (_, _, bannerM, sceneM, heroM) = measurables
        val lineM = measurables[5]
        val curveM = measurables[6]
        val w = constraints.maxWidth
        val loose = Constraints(maxWidth = w)
        // Orbit with satellites: the ring owns the curve, the middle has none of its own (no curve, no summary, no gap)
        val ring = readGroup as? ReadGroup.Ring
        val airAbove = when (readGroup) {
            is ReadGroup.Stacked -> readGroup.airAbove
            is ReadGroup.Ring    -> 0.5f
            is ReadGroup.Glasses -> 0f
        }
        val gapBanner = if (hasBanner) 8.dp.roundToPx() else 0
        val gapHero = if (hasBanner) 4.dp.roundToPx() else 12.dp.roundToPx()
        val gapLine = if (hasLine) 8.dp.roundToPx() else 0
        val curveGap = (if (ring != null) 0.dp else CalmFit.CURVE_GAP).roundToPx()

        val sceneP = sceneM.map { it.measure(loose) }
        val lineP = lineM.map { it.measure(Constraints(maxWidth = w)) }
        val fixed = gapBanner + gapHero + gapLine + sceneP.sumOf { it.height } + lineP.sumOf { it.height }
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
            curveFull = if (ring != null) 0 else CurveMetrics.fullMinPx(this),
            summaryH = summaryHeight,
            gaps = gaps,
            curveMax = if (ring != null) 0 else CurveMetrics.fullMax(this, curveValueMax).roundToPx(),
            airAbove = airAbove
        )
        // The hero is measured before the banner: an adaptive hero (A's ring, C's orbit, HeroGroup) may take less than
        // its share, its ring gave way to the bare number. What it left goes first to the banner's AAPS text, the text
        // that gives way last (review fix: C's S10 lost "Okklusion um 14:27." while the space stayed empty), then to the
        // full curve, up to its largest height; the rest is air, shared like the split's air. D's hero always takes its
        // share (within a pixel), so nothing moves for D. A calm frame that yields ([heroYields]: A's calm ring, B's calm
        // or grey glass, C's dark orbit) is handed its share less what the banner's text still lacks: it shrinks or gives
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
        val curveMaxPx = if (ring != null) 0 else CurveMetrics.fullMax(this, curveValueMax).roundToPx()
        val curveFullPx = if (ring != null) 0 else CurveMetrics.fullMinPx(this)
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
        val airTop = when {
            // the ring: the air split so the drawn discs sit as far under the status row as over the foot line (F3)
            ring != null -> ring.airTop(split.airTop + split.airBelow + air, ring.belowExtra.roundToPx())
            else         -> split.airTop + (air * airAbove).roundToInt()
        }
        val curveP = curveM.map { it.measure(Constraints.fixed(w, curveH.coerceAtLeast(0))) }
        return layout(w, split.total) {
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
                lineP.forEach { it.place((w - it.width).coerceAtLeast(0) / 2, y); y += it.height }
            }
            y += curveGap + extra
            // the rest of the air stays empty under the curve: the gap to the touch group
            curveP.forEach { it.place(0, y) }
        }
    }

    /**
     * Glass, two glasses (1 Dec 2026, [ReadGroup.Glasses]): G1 (the number, its words and the loop line) hugs its content,
     * the fixed gap, G2 (the curve with its chrome and pads, or the summary glass) takes the rest of the middle and ends
     * at its foot. The split is the shared one ([MiddleRules.split]) with G1 as the hero, the gap as the curve's gap and
     * G2 (pads and chrome included) as the curve; what it leaves beyond the comfort size goes as [GlassRules] says.
     *
     * Review fix (a LOW under an URGENT banner at font 1,3 / 745 dp lost its falling line to the summary): when the split
     * has no room for G2's full form, G2's tight form is tried before the summary glass: the pads [ReadGroup.Glasses.padTight]
     * and the plot without its scale row ([CalmCurve] drops it below its full height). The split is the same rule with
     * that smaller curve, so G1 may go back to its minimum for it, as every design's hero does for the full curve.
     */
    private fun MeasureScope.measureGlasses(g: ReadGroup.Glasses, measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (g1M, g2M, bannerM, sceneM, heroM) = measurables
        val lineM = measurables[5]
        val curveM = measurables[6]
        val w = constraints.maxWidth
        val loose = Constraints(maxWidth = w)
        val gapBanner = if (hasBanner) 8.dp.roundToPx() else 0
        val gapHero = if (hasBanner) 4.dp.roundToPx() else 12.dp.roundToPx()
        val gap = (if (hasBanner) g.gapBanner else g.gap).roundToPx()
        val lineInset = GlassCard.LINE_INSET.roundToPx()
        val plotStart = g.insetStart.roundToPx()
        val plotW = (w - plotStart - g.insetEnd.roundToPx()).coerceAtLeast(0)
        val padTop = g.padTop.roundToPx()
        val pads = padTop + g.padBottom.roundToPx()
        val summaryPad = g.summaryPad.roundToPx()
        // G2 at the full curve's smallest form, at the comfort size and at the slot's largest value area (pads included)
        val fullBox = CurveMetrics.fullMinPx(this, curveFrame)
        // the tight form: the plot without its scale row, 6 dp above and under it (only a frame with a scale row has one)
        val tightPad = g.padTight.roundToPx()
        val tightGlass = CurveMetrics.fullMinPx(this, curveFrame.copy(scale = CurveScale.NONE)) + 2 * tightPad
        val canTight = curveFrame.scale != CurveScale.NONE && tightGlass < fullBox + pads
        val comfortBox = CurveMetrics.box(this, curveFrame, g.valueComfort).roundToPx()
        val maxBox = max(comfortBox, CurveMetrics.box(this, curveFrame, curveFrame.valueMax).roundToPx())
        val summaryGlass = summaryHeight + 2 * summaryPad

        val sceneP = sceneM.map { it.measure(loose) }
        // the loop line inside G1, 16 dp from its sides, 14 dp (at least 8) above G1's bottom
        val lineP = lineM.map { it.measure(Constraints(maxWidth = (w - 2 * lineInset).coerceAtLeast(0))) }
        val lineH = lineP.sumOf { it.height }
        val heroNat = heroM.sumOf { it.maxIntrinsicHeight(w) }
        val bannerNat = bannerM.sumOf { it.maxIntrinsicHeight(w) }
        val bannerMin = bannerM.sumOf { it.minIntrinsicHeight(w) }
        val heroMin = heroM.sumOf { it.minIntrinsicHeight(w) }
        val base = gapBanner + gapHero + sceneP.sumOf { it.height } + lineH
        val linePadFull = if (hasLine) GlassCard.LINE_BOTTOM.roundToPx() else 0
        val linePad = if (hasLine && base + linePadFull + bannerMin + heroMin + gap + summaryGlass > viewport) GlassCard.LINE_BOTTOM_MIN.roundToPx() else linePadFull
        val fixed = base + linePad
        // the gaps that share what is left beside the summary glass: above G1, after the banner, between the glasses
        val gaps = 2 + (if (hasBanner) 1 else 0)
        fun split(curveFull: Int) = MiddleRules.split(
            viewport = viewport,
            fixed = fixed,
            bannerMin = bannerMin,
            bannerNat = bannerNat,
            heroMin = heroMin,
            heroNat = heroNat,
            curveGap = gap,
            curveFull = curveFull,
            summaryH = summaryGlass,
            gaps = gaps,
            curveMax = comfortBox + pads,
            airAbove = 0f
        )
        // the full form first; without room for it the tight form, and only then the summary glass
        val split = split(fullBox + pads).let { full -> if (full.summary && canTight) split(tightGlass).takeIf { !it.summary } ?: full else full }
        val bannerShort = if (hasBanner && heroYields) max(0, bannerNat - split.banner) else 0
        // G1 grows first once G2 has its comfort size; decided before the hero is measured (it is measured once)
        val splitAir = if (split.summary) 0 else split.airTop + split.airBelow
        val grow = GlassRules.grow(splitAir, g.growMax.roundToPx(), hasBanner)
        val heroP = heroM.map {
            it.measure(
                if (grow > 0) Constraints(minWidth = w, maxWidth = w, minHeight = split.hero + grow, maxHeight = split.hero + grow)
                else Constraints(minWidth = w, maxWidth = w, maxHeight = (split.hero - bannerShort).coerceAtLeast(0))
            )
        }
        val heroH = heroP.sumOf { it.height }
        val unused = split.hero + grow - heroH
        val freedAll = if (unused >= 1.dp.roundToPx()) unused else 0
        val summaryTaken = if (split.summary && split.curve == 0 && freedAll >= summaryGlass) summaryGlass else 0
        val freed = freedAll - summaryTaken
        val bannerRoom = split.banner + if (hasBanner) min(freed, max(0, bannerNat - split.banner)) else 0
        val bannerP = bannerM.map { it.measure(Constraints(maxWidth = w, maxHeight = bannerRoom)) }
        val bannerGrew = (bannerP.sumOf { it.height } - split.banner).coerceIn(0, freed)
        val rest = max(0, freed - bannerGrew)
        // Build 1608: a summary glass with room for the curve's smallest form (the tight one, if it has one) becomes the plot again
        val summaryRoom = split.curve + summaryTaken
        val gapsExtra = if (split.summary) split.extraGap * gaps else 0
        val fullAgain = split.summary && summaryRoom + rest + gapsExtra >= (if (canTight) tightGlass else fullBox + pads)
        val summary = split.summary && !fullAgain
        // G2 and the air above G1 together; under a banner no air above G1. Beside a summary glass the room the split
        // shares over the gaps stays in G2 (it ends at the middle's foot; never air between the banner and G1, W6)
        val room = when {
            !split.summary -> split.curve + rest + splitAir - grow
            fullAgain      -> summaryRoom + rest + gapsExtra
            else           -> summaryRoom
        }
        // the tight form: below the full form's room, all of it to the plot between the 6 dp pads (no air above G1)
        val tight = !summary && canTight && room < fullBox + pads
        val r = when {
            summary -> GlassRoom(airTop = 0, glass = summaryRoom, box = (summaryRoom - 2 * summaryPad).coerceAtLeast(0), inside = 0)
            tight   -> GlassRoom(airTop = 0, glass = room, box = (room - 2 * tightPad).coerceAtLeast(0), inside = 0)
            else    -> GlassRules.room(room, pads, comfortBox, maxBox, if (hasBanner) 0 else g.airMax.roundToPx())
        }
        val plotTop = if (tight) tightPad else padTop
        val curveP = curveM.map { it.measure(Constraints.fixed(plotW, if (r.glass > 0) r.box else 0)) }
        val bannerH = bannerP.sumOf { it.height }
        val g1Top = gapBanner + bannerH + sceneP.sumOf { it.height } + gapHero + r.airTop
        val g1H = heroH + (if (hasLine) lineH + linePad else 0)
        val g2Top = g1Top + g1H + gap
        // G2 always ends at the middle's foot (what rounding or a summary glass leaves goes inside it)
        val g2H = if (r.glass > 0) max(r.glass, split.total - g2Top) else 0
        val inG2 = g2H - r.glass
        val g1P = g1M.map { it.measure(Constraints.fixed(w, g1H)) }
        val g2P = g2M.map { it.measure(Constraints.fixed(w, g2H)) }
        return layout(w, split.total) {
            // the glasses first: drawn under what they hold
            g1P.forEach { it.place(0, g1Top) }
            g2P.forEach { it.place(0, g2Top) }
            var y = gapBanner
            bannerP.forEach { it.place(0, y); y += it.height }
            sceneP.forEach { it.place(0, y); y += it.height }
            y = g1Top
            heroP.forEach { it.place(0, y); y += it.height }
            if (hasLine) lineP.forEach { it.place(lineInset + (w - 2 * lineInset - it.width).coerceAtLeast(0) / 2, y); y += it.height }
            // the plot inside G2: what is left beyond the cap sits above it, inside G2; the summary line centred in its glass
            curveP.forEach { it.place(plotStart, g2Top + (if (summary) summaryPad + inG2 / 2 else plotTop + r.inside + inG2)) }
        }
    }
}
