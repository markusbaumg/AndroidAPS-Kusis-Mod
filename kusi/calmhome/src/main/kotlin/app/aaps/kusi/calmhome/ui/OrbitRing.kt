package app.aaps.kusi.calmhome.ui

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.CalmQuiet
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.model.Meta
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * C "Orbit" with satellites (30 Nov 2026; the owner: "closer to the watch, with the IOB etc. in the satellites, and the
 * temp target"; ORBIT-WATCH SPEC V1 "watch-true" with the spec check's must-changes): the watch's Orbit face at phone
 * size. One big ring (the open, closed or dashed rim of [Orbit.rim], the lens inside it, no moon: the discs are the
 * orbit's bodies now), the number with its arrow beside it and the delta · age row under it, the 3 h curve inside the
 * ring, and four discs on the ring ([OrbitDisc]): COB at 11, BASAL at 1, IOB at 7 over Insulin, TARGET or the running TT
 * at 5 over Target.
 *
 * Geometry ([ring], all in dp of the ring radius R, decided in px): R is the largest even R ≤ 172 (and ≤ half the width)
 * whose ring with its discs fits the height; the discs r = clamp(30 R / 160, 26, 32) + 2 from font 1,15, larger where
 * their text needs it (spec check M7); the number SemiBold, clamp(0,58 R, 64, 100) dp (review 1609 F4: the watch's
 * tf600 digits, about a quarter of the ring's height), its cap height centred 0,44 R above the centre, smaller where its
 * cap would come closer than 2 dp to the upper discs or its widest value with the arrow would reach the rim; the digits'
 * ink on the axis and the arrow's ink 0,15 × the size right of it (F2: the gap no longer depends on the digits' side
 * bearings); the row at least 10 dp under the digits' lowest ink (the comma, real font metrics, M2); the curve 0,68 R
 * either side, from the centre (or under the row) to 0,66 R, never closer than 2 dp to the lower discs. Under R 120, under an
 * URGENT banner and in URGENT LOW the ring gives way to the compact form (SPEC §8, M1, M5): line 1 (the number with its
 * arrow and row, or the shared alarm form for LOW, URGENT LOW, stale and no data), a row of four small discs (KH, IOB,
 * TARGET, BASAL), the curve full width under it.
 *
 * Display only: the ring and the curve are not controls (the number's tap opens Glance, the curve keeps its double tap
 * and hold); the discs answer a single tap on existing paths only ([OrbitDisc]).
 */
internal object OrbitRing {

    /** The largest ring: the gutter (the ring touches x 20 and 364 on a 384 dp screen) */
    val R_MAX: Dp = 172.dp

    /** Below this the ring gives way to the compact form */
    val R_MIN: Dp = 120.dp

    /** Above and under the ring with its discs */
    val PAD: Dp = 8.dp

    /** The curve's smallest value area inside the ring and in the compact form (with its lane about 56 dp) */
    val CURVE_VALUE_MIN: Dp = 34.dp

    const val COS30 = 0.8660254f

    /** The number's cap centre above the ring's centre, the curve's half width and its depth, shares of R */
    const val NUMBER_AT = 0.44f
    const val CURVE_HALF = 0.68f
    const val CURVE_DEPTH = 0.66f

    /** The row's centre under the cap centre, a share of the number's size (0,29 R at the spec's sizes) */
    const val ROW_AT = 0.58f

    /** The row under the digits' lowest ink (spec check M2), the curve under the row, the lower discs under the curve */
    val ROW_CLEAR: Dp = 10.dp
    val CURVE_CLEAR: Dp = 4.dp
    val DISC_CLEAR: Dp = 2.dp

    /** The arrow beside the digits: its box, its stroke and its gap (the digits' ink to the arrow's box), shares of the number's size */
    const val ARROW_SHARE = 0.36f
    /** the stroke as Family's (0,11 of the box): matched to the SemiBold digits, no longer to Light ones */
    const val ARROW_STROKE_SHARE = CalmType.ARROW_STROKE_SHARE
    const val ARROW_GAP = 0.15f

    /**
     * Where the arrow's ink starts in its box, a share of the box ([TrendArrowView]: the shaft from 0,17 with a round cap
     * of half its 0,11 stroke). The gap is ink to ink (review 1609 F2: the spec's 13 dp at 84 were measured as 35 dp
     * after a tabular "1"), so the box sits ARROW_GAP less this right of the digits' ink
     */
    const val ARROW_INK_IN = 0.12f

    /** The arrow box's left edge right of the digits' ink, a share of the number's size */
    const val ARROW_BOX_GAP = ARROW_GAP - ARROW_INK_IN * ARROW_SHARE

    /** The number: 0,58 R, at least 64 and at most 100 dp (review 1609 F4) */
    const val NUMBER_SHARE = 0.58f
    const val NUMBER_MIN = 64f
    const val NUMBER_MAX = 100f

    /** The number group (digits and arrow) keeps this far inside the rim */
    val NUMBER_INSET: Dp = 8.dp

    /** The compact form: discs r 22 (48 dp touch), centres 84 dp apart, 6 dp between line 1, the discs and the curve */
    val COMPACT_R: Dp = 22.dp
    val COMPACT_STEP: Dp = 84.dp
    val COMPACT_GAP: Dp = 6.dp

    /** The discs' radius at ring radius [rDp] (dp) and the phone's [fontScale], dp */
    fun discR(rDp: Float, fontScale: Float): Float = (rDp * 30f / 160f).roundToInt().coerceIn(26, 32).toFloat() + if (fontScale >= 1.15f) 2f else 0f

    /** The number's size at ring radius [rDp], dp (before the clearances of [geometry]) */
    fun numberSize(rDp: Float): Float = (rDp * NUMBER_SHARE).coerceIn(NUMBER_MIN, NUMBER_MAX)

    /** Half the ring's height with its discs: the ring or the upper discs, whichever reaches further */
    fun half(r: Float, disc: Float): Float = max(r, r * COS30 + disc)

    /**
     * The ring for [w] × [h] px ([h] = Int.MAX_VALUE: the largest), null = the compact form. [discFit]: the discs' radius
     * their text needs, px; [m]: the digits' metrics; [rowH]: the row's height, px; [curveMin]: the curve's smallest full
     * height ([CurveMetrics.fullMinPx]). [stale]: the old number's share of its size. [reach]: how far the number group
     * reaches right of the axis, a share of its size (the widest value's half ink, the gap and the arrow: [reach]).
     */
    fun ring(w: Int, h: Int, d: Density, discFit: Float, m: NumberMetrics, rowH: Int, curveMin: Int, stale: Float = 1f, reach: Float = 0f): RingGeometry? = with(d) {
        val top = floor(min(R_MAX.toPx(), w / 2f) / (2.dp.toPx())).toInt()
        for (k in top downTo 0) {
            val rDp = k * 2f
            if (rDp < R_MIN.value) return null
            val g = geometry(rDp, d, discFit, m, rowH, stale, reach)
            if (g.height > h) continue
            // the upper discs keep 2 dp over the digits' cap; the curve keeps its full form
            if (g.upperDiscBottom + DISC_CLEAR.toPx() > g.capTop) continue
            if (g.curveBottom - g.curveTop < curveMin) continue
            return g
        }
        null
    }

    /**
     * How far the number group reaches right of the axis, a share of its size: the widest value's half ink ([wide], "88,8"
     * or "888"), the gap and the arrow's box ([arrowShare]: its width, one box when there is none). The same for every
     * value of a unit, so the number does not change its size with the value (review M1, M2: never a gauge that swells).
     */
    fun reach(wide: NumberMetrics, arrowShare: Float): Float = wide.inkHalf + ARROW_BOX_GAP + arrowShare

    /** The ring's geometry at radius [rDp], px (see [ring]) */
    fun geometry(rDp: Float, d: Density, discFit: Float, m: NumberMetrics, rowH: Int, stale: Float = 1f, reach: Float = 0f): RingGeometry = with(d) {
        val r = rDp.dp.toPx()
        val disc = max(discR(rDp, fontScale).dp.toPx(), discFit)
        val half = half(r, disc)
        val pad = PAD.toPx()
        val cy = pad + half
        val capC = cy - NUMBER_AT * r
        val upperDiscBottom = cy - COS30 * r + disc
        // the number: its spec size, smaller where its cap would come closer than 2 dp to the upper discs or the group
        // (the widest value with its arrow, at the arrow box's top) would reach the rim; never under the floor (then the
        // cap check below fails and the ring gets smaller)
        val nominal = numberSize(rDp).dp.toPx()
        val byCap = if (m.capHeight > 0f) 2f * (capC - upperDiscBottom - DISC_CLEAR.toPx()) / m.capHeight else nominal
        val byRim = if (reach > 0f) {
            val y = NUMBER_AT * r + ARROW_SHARE / 2f * nominal
            (kotlin.math.sqrt(max(0f, r * r - y * y)) - NUMBER_INSET.toPx()) / reach
        } else nominal
        val size = max(NUMBER_MIN.dp.toPx(), min(nominal, min(byCap, byRim))) * stale
        val groupBottom = capC + m.rowBottomBelowCap(size, rowH.toFloat(), ROW_CLEAR.toPx())
        RingGeometry(
            r = r, disc = disc, cy = cy, height = (2f * half + 2f * pad).roundToInt(), numberSize = size, capCentre = capC,
            capTop = capC - size * m.capHeight / 2f,
            upperDiscBottom = upperDiscBottom,
            curveTop = max(cy, groupBottom + CURVE_CLEAR.toPx()),
            curveBottom = min(cy + CURVE_DEPTH * r, cy + COS30 * r - disc - DISC_CLEAR.toPx()),
            curveHalf = CURVE_HALF * r
        )
    }
}

/** The ring's geometry, px, in the ring's own box (its top = 0, its centre x = half the width) */
internal data class RingGeometry(
    val r: Float, val disc: Float, val cy: Float, val height: Int, val numberSize: Float, val capCentre: Float, val capTop: Float,
    val upperDiscBottom: Float, val curveTop: Float, val curveBottom: Float, val curveHalf: Float
)

/**
 * The digits' real font metrics as shares of the size (android Paint, the number's weight): the font's [ascent] and
 * [descent], the cap's top over the baseline ([capTop], from "8") and the text's lowest ink under it ([inkBottom], the
 * comma's descender). [HeroDigits] sets its line height to the size with Trim.Both: a single line keeps the font's own
 * ascent at its top, so the baseline sits at [baseline] = −ascent (measured on the renders: the centred formula put the
 * digits 0,086 em too high and the row 6 dp too close to the comma). [OrbitNumberPolicy] reads the real baseline of the
 * laid-out digits ([FirstBaseline]) and corrects by the difference, so the row keeps its clearance whatever the text does.
 */
internal data class NumberMetrics(
    val ascent: Float, val descent: Float, val capTop: Float, val inkBottom: Float,
    /** The text's ink from its start, and its advance (the laid-out width), shares of the size (review 1609 F2) */
    val inkLeft: Float = 0f, val inkRight: Float = 0f, val advance: Float = 0f
) {

    val baseline: Float get() = -ascent
    val capHeight: Float get() = -capTop
    val capCentre: Float get() = baseline + capTop / 2f
    val inkBottomY: Float get() = baseline + inkBottom

    /** Half the ink's width, a share of the size */
    val inkHalf: Float get() = (inkRight - inkLeft) / 2f

    /**
     * The ink's centre in a laid-out text [width] px wide (its advance at the drawn size): the text's box centre when the
     * metrics have no ink (an empty text)
     */
    fun inkCentreIn(width: Float): Float = if (advance > 0f && inkRight > inkLeft) width * (inkLeft + inkRight) / 2f / advance else width / 2f

    /** The ink's right end in a laid-out text [width] px wide */
    fun inkRightIn(width: Float): Float = if (advance > 0f && inkRight > inkLeft) width * inkRight / advance else width

    /** The row's top under the cap centre for a number of [size] px: its spec place, at least [clear] under the ink */
    fun rowTopBelowCap(size: Float, rowH: Float, clear: Float): Float =
        max(OrbitRing.ROW_AT * size - rowH / 2f, (inkBottomY - capCentre) * size + clear)

    /** The number group's bottom under the cap centre */
    fun rowBottomBelowCap(size: Float, rowH: Float, clear: Float): Float =
        if (rowH <= 0f) (max(1f, inkBottomY) - capCentre) * size else max((1f - capCentre) * size, rowTopBelowCap(size, rowH, clear) + rowH)

    companion object {

        private const val REF = 1000f

        /**
         * [text]'s metrics in the number's font: [weight], the tracking [tracking] (em) and tabular figures, as [HeroDigits]
         * lays it out (the same paint settings, so the ink lines up with the drawn digits)
         */
        fun of(text: String, weight: FontWeight, tracking: Float = 0f): NumberMetrics {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(Typeface.DEFAULT, weight.weight, false)
                textSize = REF
                letterSpacing = tracking
                fontFeatureSettings = CalmType.TABULAR
            }
            val fm = p.fontMetrics
            val cap = Rect().also { p.getTextBounds("8", 0, 1, it) }
            val ink = Rect().also { if (text.isNotEmpty()) p.getTextBounds(text, 0, text.length, it) }
            val advance = if (text.isNotEmpty()) p.measureText(text) else 0f
            return NumberMetrics(
                fm.ascent / REF, fm.descent / REF, cap.top / REF, max(cap.bottom, ink.bottom) / REF,
                inkLeft = ink.left / REF, inkRight = ink.right / REF, advance = advance / REF
            )
        }

        /** The widest value of the unit, in [f]'s format: "88,8" (mmol/l, 22,2 with eights) or "888" (mg/dl) */
        fun widest(mmol: Boolean, f: CalmFormat): String = f.glucose(400.0, mmol).map { if (it.isDigit()) '8' else it }.joinToString("")
    }
}

/** The number group's cap centre, for the ring to place it */
internal val OrbitCapCentre = HorizontalAlignmentLine(::min)

/**
 * The ring with its discs ([OrbitRing]), or its compact form. [discs]: [OrbitDiscs.of], in TalkBack's order. [curve]:
 * the screen's curve ([CalmCurve] with the design's frame). [caption]: the number's TalkBack words; [onGlance]: a tap on
 * the number. The discs' taps: [onIobInfo] (IOB), [onTarget] (TARGET / TT, null while viewing only), [onBasal] (BASAL);
 * COB is no control. [summaryHeight]: the curve's summary line, px (the compact form's smallest curve).
 */
@Composable
internal fun OrbitRingHero(
    hero: Hero,
    meta: Meta,
    discs: List<DiscContent>,
    now: Long,
    light: CalmLight.Light,
    banner: Boolean,
    type: HeroType,
    caption: String,
    onGlance: (() -> Unit)?,
    urgentLow: Boolean,
    onIobDisc: (() -> Unit)?,
    onTarget: (() -> Unit)?,
    onBasal: (() -> Unit)?,
    summaryHeight: Int,
    curveValueMax: Dp,
    curve: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onDigitsPlaced: ((LayoutCoordinates) -> Unit)? = null,
    /** facts compact (§3.1): a running TT's disc toggles the TT card; null = the Target action, as without a TT */
    onTtDisc: (() -> Unit)? = null,
    /** facts compact: the disc whose card is open: its rim and a 12 dp glow light in the card's accent */
    litDisc: DiscStation? = null,
    /** facts compact: the number block and the lower discs are protected from the cards ([FactsBounds]) */
    bounds: FactsBounds? = null
) {
    val f = LocalCalmFormat.current
    val density = LocalDensity.current
    val tm = rememberTextMeasurer()
    val base = LocalTextStyle.current
    // the ring's form: the calm rim open, LOW closed, old dashed; URGENT LOW and an URGENT banner: the compact form (M1)
    val rim = Orbit.rim(hero, banner = false)
    val compactOnly = banner || rim == OrbitRim.FILLED
    val lit = light == CalmLight.Light.LIT && rim == OrbitRim.OPEN
    val number = heroNumberText(hero, f)
    val weight = Orbit.weight(rim, hero, type)
    val tracking = type.tracking.takeIf { it.isEm }?.value ?: 0f
    val metrics = remember(number, weight, tracking) { NumberMetrics.of(number, weight, tracking) }
    // the number group's reach right of the axis: the unit's widest value with the arrow (one box when none), so the
    // number keeps its size whatever the value (F2, F4)
    val wide = remember(hero.mmol, f, weight, tracking) { NumberMetrics.of(NumberMetrics.widest(hero.mmol, f), weight, tracking) }
    val arrowShare = heroTrend(hero)?.let { trendArrowWidth(it, OrbitRing.ARROW_SHARE.dp).value } ?: OrbitRing.ARROW_SHARE
    val reach = OrbitRing.reach(wide, arrowShare)
    // the old number is drawn smaller, as in every design ([heroSize]: stale and frozen)
    val stale = if (hero.kind == HeroKind.STALE || hero.frozen) type.stale / type.size else 1f
    val captions = discs.map { discCaption(it) }
    // the discs' radius their text needs at the floors (spec check M7), px; keyed on the texts only, so a change of the
    // light or a disc's look does not measure again (review 1609: the fit is a handful of text layouts, not hundreds)
    val texts = discs.mapIndexed { k, d -> Triple(d.value, d.range, captions[k]) }
    val discFit = remember(texts, density, base) {
        OrbitDiscFit.minRadius(tm, density, base, texts, from = with(density) { OrbitRing.COMPACT_R.toPx() }, until = with(density) { 44.dp.toPx() })
    }
    // the row's height for the ring's choice (its own measure places it): the body line, or a state pill
    val word = CalmQuiet.word(meta, hero)
    val rowH = remember(word, density, base) {
        val line = tm.measure("Ag", base.merge(TextStyle(fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE)), density = density).size.height
        val pill = if (word != null) tm.measure("Ag", base.merge(TextStyle(fontSize = CalmType.BODY, fontWeight = FontWeight.Bold)), density = density).size.height +
            with(density) { (CalmSize.PILL_PAD_V * 2).roundToPx() } else 0
        max(line, pill)
    }
    val ttRunning = discs.any { it.station == DiscStation.TARGET && it.tt != null }
    val showDetails = stringResource(R.string.kusi_calm_a11y_show_details)
    val hideDetails = stringResource(R.string.kusi_calm_a11y_hide_details)
    val labels = mapOf(
        DiscStation.IOB to if (litDisc == DiscStation.IOB) hideDetails else showDetails,
        DiscStation.TARGET to if (ttRunning && onTtDisc != null) (if (litDisc == DiscStation.TARGET) hideDetails else showDetails) else stringResource(R.string.kusi_calm_a11y_disc_target_tap),
        DiscStation.BASAL to stringResource(R.string.kusi_calm_a11y_disc_basal_tap)
    )
    val detailsShown = stringResource(R.string.kusi_calm_a11y_details_shown)
    val detailsHidden = stringResource(R.string.kusi_calm_a11y_details_hidden)
    val c = LocalCalmColors.current
    val glanceLabel = stringResource(R.string.kusi_calm_a11y_glance)
    // a single tap, existing paths only (spec check M11): COB none, BASAL the Loop sheet, IOB its card (facts compact),
    // TARGET the Target action, or the TT card while a TT runs
    fun tap(s: DiscStation): (() -> Unit)? = when (s) {
        DiscStation.COB    -> null
        DiscStation.BASAL  -> onBasal
        DiscStation.IOB    -> onIobDisc
        DiscStation.TARGET -> if (ttRunning && onTtDisc != null) onTtDisc else onTarget
    }
    // line 1: the number group in the ring (and as the calm compact line), the shared alarm form as the compact line of
    // LOW, URGENT LOW, stale and no data (M1, M5). One node for TalkBack and the Glance tap, whichever is drawn
    val line1: @Composable () -> Unit = {
        Layout(
            contents = listOf(
                {
                    OrbitNumber(
                        hero, meta, rim = if (compactOnly) OrbitRim.DARK else rim, lit = lit, type = type, metrics = metrics,
                        defaultSize = type.compact, onDigitsPlaced = onDigitsPlaced, modifier = Modifier
                    )
                },
                { SharedAlarmHero(hero, meta, compact = banner, light = light) }
            ),
            modifier = Modifier
                .then(if (onGlance != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = glanceLabel, role = Role.Button, onClick = onGlance) else Modifier)
                .semantics(mergeDescendants = true) {
                    contentDescription = caption
                    if (urgentLow) traversalIndex = TRAVERSAL_URGENT_LOW
                }
                .testTag(CalmTags.HERO)
                .then(if (bounds != null) Modifier.onGloballyPositioned { bounds.set(FactsBounds.HERO, it.boundsInRoot()) } else Modifier),
            measurePolicy = Line1Policy
        )
    }
    val calmLine = rim == OrbitRim.OPEN || rim == OrbitRim.DARK
    val policy = remember(metrics, discFit, rowH, compactOnly, calmLine, summaryHeight, curveValueMax, stale, type, reach) {
        OrbitRingPolicy(metrics, discFit, rowH, compactOnly, calmLine, summaryHeight, curveValueMax, stale, type.compact, reach)
    }
    Layout(
        contents = listOf(
            { OrbitRimCanvas(rim, lit, Modifier.testTag(orbitTag(rim))) },
            line1,
            { Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true; traversalIndex = 3f }) { curve() } },
            {
                discs.forEachIndexed { k, d ->
                    val index = when (d.station) {
                        DiscStation.COB    -> 1f
                        DiscStation.BASAL  -> 2f
                        DiscStation.IOB    -> 4f
                        DiscStation.TARGET -> 5f
                    }
                    val toggles = d.station == DiscStation.IOB || (d.station == DiscStation.TARGET && ttRunning && onTtDisc != null)
                    OrbitDisc(
                        d, now, tap(d.station), labels[d.station],
                        Modifier
                            .semantics { traversalIndex = index }
                            .then(
                                if (bounds == null) Modifier
                                else Modifier.onGloballyPositioned {
                                    when (d.station) {
                                        DiscStation.IOB    -> bounds.set(FactsBounds.DISC_IOB, it.boundsInRoot())
                                        DiscStation.TARGET -> bounds.set(FactsBounds.DISC_TARGET, it.boundsInRoot())
                                        else               -> Unit
                                    }
                                }
                            ),
                        lit = if (litDisc == d.station) pillAccent(if (d.station == DiscStation.IOB) PillAccent.IOB else PillAccent.VIOLET, c) else null,
                        state = if (toggles) (if (litDisc == d.station) detailsShown else detailsHidden) else null
                    )
                }
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true }
            .testTag(CalmTags.ORBIT_RING),
        measurePolicy = policy
    )
}

/**
 * The ring's measure ([OrbitRing]): children 0 the rim, 1 line 1 ([Line1Policy]), 2 the curve, 3 the four discs. An adaptive hero (min < max intrinsic height): the middle hands it its room as its max height.
 */
private class OrbitRingPolicy(
    private val m: NumberMetrics,
    private val discFit: Float,
    private val rowH: Int,
    private val compactOnly: Boolean,
    private val calmLine: Boolean,
    private val summaryHeight: Int,
    private val curveValueMax: Dp,
    private val stale: Float,
    private val compactSize: Dp,
    private val reach: Float
) : MultiContentMeasurePolicy {

    private fun Density.curveMin() = CurveMetrics.fullMinPx(this, OrbitRing.CURVE_VALUE_MIN)
    private fun Density.curveMax() = CurveMetrics.fullMax(this, curveValueMax).roundToPx()
    private fun Density.compactDisc() = max(OrbitRing.COMPACT_R.toPx(), discFit)
    private fun Density.discBox(r: Float) = (2f * (r + DISC_TOUCH.toPx())).roundToInt()

    private fun Density.ring(w: Int, h: Int): RingGeometry? =
        if (compactOnly) null else OrbitRing.ring(w, h, this, discFit, m, rowH, curveMin(), stale, reach)

    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (rimM, line1M, curveM, discM) = measurables
        val w = constraints.maxWidth
        val h = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE
        val g = ring(w, h)
        if (g != null) {
            val rimSize = (2f * (g.r + Orbit.CUT.toPx())).roundToInt()
            val rimP = rimM.map { it.measure(Constraints.fixed(rimSize, rimSize)) }
            val numberP = line1M.map { it.measure(Constraints(minWidth = w, maxWidth = w, minHeight = g.numberSize.roundToInt())) }
            val capLine = numberP.firstOrNull()?.get(OrbitCapCentre)?.takeIf { it != AlignmentLine.Unspecified } ?: 0
            val numberY = (g.capCentre - capLine).roundToInt()
            val numberBottom = numberY + numberP.sumOf { it.height }
            val curveTop = max(g.curveTop, numberBottom + OrbitRing.CURVE_CLEAR.toPx()).roundToInt()
            val curveW = (2f * g.curveHalf).roundToInt()
            val curveP = curveM.map { it.measure(Constraints.fixed(curveW, max(0, g.curveBottom.roundToInt() - curveTop))) }
            val box = discBox(g.disc)
            val discP = discM.map { it.measure(Constraints.fixed(box, box)) }
            val cx = w / 2f
            return layout(w, g.height.coerceAtLeast(constraints.minHeight)) {
                rimP.forEach { it.place((cx - rimSize / 2f).roundToInt(), (g.cy - rimSize / 2f).roundToInt()) }
                curveP.forEach { it.place((cx - curveW / 2f).roundToInt(), curveTop) }
                numberP.forEach { it.place(0, numberY) }
                discP.forEachIndexed { k, p ->
                    val s = DiscStation.entries.getOrNull(k) ?: return@forEachIndexed
                    val a = Math.toRadians(s.clock.toDouble())
                    val x = cx + g.r * kotlin.math.sin(a).toFloat()
                    val y = g.cy - g.r * kotlin.math.cos(a).toFloat()
                    p.place((x - box / 2f).roundToInt(), (y - box / 2f).roundToInt())
                }
            }
        }
        // the compact form (SPEC §8): line 1, the disc row, the curve full width under it. The discs' touch margin
        // overhangs into the gaps (the row is as tall as the drawn discs); where the room is short (an URGENT banner at
        // font 1,3) the calm number goes down to the fit floor (0,625) first and the curve to its summary line, so the
        // banner keeps its text (the middle gives it the room first)
        val gap = OrbitRing.COMPACT_GAP.roundToPx()
        val disc = compactDisc()
        val box = discBox(disc)
        val rowH = (2f * disc).roundToInt()
        val line1Room = if (h == Int.MAX_VALUE) Int.MAX_VALUE else (h - 2 * gap - rowH - summaryHeight).coerceAtLeast(0)
        val line1P = if (calmLine) {
            val size = compactNumber(line1Room)
            line1M.map { it.measure(Constraints(minWidth = w, maxWidth = w, minHeight = size)) }
        } else line1M.map { it.measure(Constraints(minWidth = w, maxWidth = w, maxHeight = line1Room)) }
        val line1H = line1P.sumOf { it.height }
        val rest = if (h == Int.MAX_VALUE) Int.MAX_VALUE else h - line1H - 2 * gap - rowH
        val curveH = when {
            rest >= curveMin() -> min(rest, curveMax())
            else               -> min(summaryHeight, max(0, rest))
        }
        val curveP = curveM.map { it.measure(Constraints.fixed(w, curveH)) }
        val discP = discM.map { it.measure(Constraints.fixed(box, box)) }
        val total = (line1H + 2 * gap + rowH + curveH).coerceAtLeast(constraints.minHeight)
        // KH · IOB · TARGET · BASAL: IOB in the left half (over Insulin), TARGET in the right (over Target)
        val step = min(OrbitRing.COMPACT_STEP.toPx(), (w - box) / 3f)
        val slot = mapOf(DiscStation.COB to -1.5f, DiscStation.IOB to -0.5f, DiscStation.TARGET to 0.5f, DiscStation.BASAL to 1.5f)
        return layout(w, total) {
            line1P.forEach { it.place(0, 0) }
            val rowY = line1H + gap
            discP.forEachIndexed { k, p ->
                val s = DiscStation.entries.getOrNull(k) ?: return@forEachIndexed
                p.place((w / 2f + slot.getValue(s) * step - box / 2f).roundToInt(), rowY - (box - rowH) / 2)
            }
            curveP.forEach { it.place(0, rowY + rowH + gap) }
        }
    }

    /** The calm number group's height at a number of [size] px */
    private fun Density.numberHeight(size: Float): Int = (m.capCentre * size + m.rowBottomBelowCap(size, rowH.toFloat(), OrbitRing.ROW_CLEAR.toPx())).roundToInt()

    /** The compact calm number's size, px: the full compact size, else as large as [room] allows, down to the fit floor */
    private fun Density.compactNumber(room: Int): Int {
        val full = compactSize.toPx()
        var size = full
        val floor = full * CalmFit.HERO_FLOOR_SCALE
        while (size > floor && numberHeight(size) > room) size -= 1.dp.toPx()
        return size.coerceAtLeast(floor).roundToInt()
    }

    private fun IntrinsicMeasureScope.compactHeight(line1M: List<IntrinsicMeasurable>, width: Int, min: Boolean): Int {
        // line 1's intrinsics: the shared alarm form's ([Line1Policy]); the calm number's from its metrics
        val line1 = if (calmLine) numberHeight(compactSize.toPx() * (if (min) CalmFit.HERO_FLOOR_SCALE else 1f))
        else line1M.sumOf { if (min) it.minIntrinsicHeight(width) else it.maxIntrinsicHeight(width) }
        return line1 + 2 * OrbitRing.COMPACT_GAP.roundToPx() + (2f * compactDisc()).roundToInt() + if (min) summaryHeight else curveMax()
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int =
        compactHeight(measurables[1], width, min = true)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int =
        ring(width, Int.MAX_VALUE)?.height ?: compactHeight(measurables[1], width, min = false)

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int = 0
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int = 0
}

/**
 * Line 1 of the ring hero: a min height (the number's size) asks for the number group, none for the shared alarm form
 * (the compact line of LOW, URGENT LOW, stale and no data). Its intrinsics are the shared form's.
 */
private object Line1Policy : MultiContentMeasurePolicy {

    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (numberM, sharedM) = measurables
        val w = constraints.maxWidth
        if (constraints.minHeight > 0) {
            val p = numberM.map { it.measure(constraints) }
            val cap = p.firstOrNull()?.get(OrbitCapCentre)?.takeIf { it != AlignmentLine.Unspecified } ?: 0
            return layout(w, p.maxOfOrNull { it.height } ?: constraints.minHeight, mapOf(OrbitCapCentre to cap)) { p.forEach { it.place(0, 0) } }
        }
        val p = sharedM.map { it.measure(constraints) }
        return layout(w, constraints.constrainHeight(p.sumOf { it.height })) { p.forEach { it.place(0, 0) } }
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int = measurables[1].sumOf { it.minIntrinsicHeight(width) }
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int = measurables[1].sumOf { it.maxIntrinsicHeight(width) }
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int = 0
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int = 0
}

/**
 * The number group (SPEC §4, the fix for the owner's finding 1): the digits' ink on the axis with the arrow beside them
 * (centred on the cap height, its ink 0,15 × the size right of the digits' ink), the row under them ([OrbitWords]). The digits and the arrow
 * are composed at [HeroType.size] and drawn at the size the ring gives as its min height ([defaultSize] without one).
 * Reports the cap centre ([OrbitCapCentre]).
 */
@Composable
private fun OrbitNumber(
    hero: Hero,
    meta: Meta,
    rim: OrbitRim,
    lit: Boolean,
    type: HeroType,
    metrics: NumberMetrics,
    defaultSize: Dp,
    onDigitsPlaced: ((LayoutCoordinates) -> Unit)?,
    modifier: Modifier
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val number = heroNumberText(hero, f)
    val weight = Orbit.weight(rim, hero, type)
    val digitsColor = formDigitColor(c, rim.form, hero, if (lit) CalmLight.Light.LIT else CalmLight.Light.UNLIT)
    val glow = if (lit && c.glowAlpha > 0f) c.mint.copy(alpha = c.glowAlpha * Orbit.GLOW_SHARE) else null
    val arrow = heroTrend(hero)
    val arrowColor = heroArrowColor(c, hero, lit)
    val digitsModifier = if (onDigitsPlaced != null) Modifier.onGloballyPositioned(onDigitsPlaced) else Modifier
    val policy = remember(metrics, type.size, defaultSize) { OrbitNumberPolicy(metrics, type.size, defaultSize) }
    Layout(
        contents = listOf(
            { HeroDigits(number, digitsColor, type.size, heroStrike(c, hero), glow, digitsModifier, type = type, weight = weight) },
            { if (arrow != null) TrendArrowView(arrow, arrowColor, type.size * OrbitRing.ARROW_SHARE, strokeShare = OrbitRing.ARROW_STROKE_SHARE) },
            { OrbitWords(meta, hero) }
        ),
        modifier = modifier,
        measurePolicy = policy
    )
}

private class OrbitNumberPolicy(private val m: NumberMetrics, private val composed: Dp, private val defaultSize: Dp) : MultiContentMeasurePolicy {

    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (digitsM, arrowM, rowM) = measurables
        val size = if (constraints.minHeight > 0) constraints.minHeight.toFloat() else defaultSize.toPx()
        val s = size / composed.toPx()
        // the digits get the width they are drawn in (scaled back to their composed size), never an unbounded one
        val digitsNat = digitsM.sumOf { it.maxIntrinsicWidth(Constraints.Infinity) }
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth else (digitsNat * s).roundToInt()
        val digitsP = digitsM.map { it.measure(Constraints(maxWidth = min(digitsNat, (w / s).roundToInt()))) }
        val arrowP = arrowM.map { it.measure(Constraints()) }
        val rowP = rowM.map { it.measure(Constraints(maxWidth = w)) }
        val rowH = rowP.sumOf { it.height }
        // the digits' real baseline (scaled), else the metrics' one: the cap centre and the row follow the drawn digits
        val baseline = digitsP.firstOrNull()?.get(FirstBaseline)?.takeIf { it != AlignmentLine.Unspecified }?.let { it * s } ?: (m.baseline * size)
        val capC = m.capCentre * size + (baseline - m.baseline * size)
        val rowTop = capC + m.rowTopBelowCap(size, rowH.toFloat(), OrbitRing.ROW_CLEAR.toPx())
        val bottom = capC + m.rowBottomBelowCap(size, rowH.toFloat(), OrbitRing.ROW_CLEAR.toPx())
        val h = max(bottom.roundToInt(), constraints.minHeight)
        // (the group's height is its row's bottom: the digits' box may reach below it, they are drawn whole)
        val digitsW = digitsP.sumOf { it.width } * s
        // review 1609 F2: the digits' ink, not their box, on the axis (a tabular "1" has a wide side bearing), and the
        // arrow 0,15 × the size right of the ink, whatever the digits
        val digitsX = w / 2f - m.inkCentreIn(digitsW)
        return layout(w, h, mapOf(OrbitCapCentre to capC.roundToInt())) {
            // scaled from their top left: the digits stay on the axis, the arrow hangs to the right
            digitsP.forEach { p -> p.placeWithLayer(digitsX.roundToInt(), 0) { scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, 0f) } }
            arrowP.forEach { p ->
                val x = digitsX + m.inkRightIn(digitsW) + OrbitRing.ARROW_BOX_GAP * size
                p.placeWithLayer(x.roundToInt(), (capC - p.height * s / 2f).roundToInt()) { scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, 0f) }
            }
            rowP.forEach { it.place((w - it.width) / 2, rowTop.roundToInt()) }
        }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int {
        val size = defaultSize.toPx()
        val rowH = measurables[2].sumOf { it.maxIntrinsicHeight(width) }
        return (m.capCentre * size + m.rowBottomBelowCap(size, rowH.toFloat(), OrbitRing.ROW_CLEAR.toPx())).roundToInt()
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int = maxIntrinsicHeight(measurables, width)
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int = 0
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int = 0
}

/**
 * The row under the number (SPEC §4): the state word or pill first (LOW, HIGH, NO DATA, FROZEN), then the delta and the
 * age ("+0,0 · 1 min"); for old or missing glucose "last reading 14:12" in place of the delta and the age (one age only,
 * §9.1). 13 sp, 500, text2.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrbitWords(meta: Meta, hero: Hero) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val word = CalmQuiet.word(meta, hero)
    val stale = metaIsStale(meta)
    val delta = meta.deltaMgdl?.takeIf { !stale && !hero.frozen }?.let { f.delta(it, hero.mmol) }
    val age = if (stale) meta.lastReadingAt?.let { stringResource(R.string.kusi_calm_last_reading, f.time(it)) } ?: stringResource(R.string.kusi_calm_no_reading)
    else meta.ageMinutes?.let { stringResource(R.string.kusi_calm_ago_minutes, it.toInt()) }
    val words = listOfNotNull(delta, age).joinToString(" · ")
    if (word == null && words.isEmpty()) return
    FlowRow(
        Modifier.testTag(CalmTags.META),
        horizontalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        word?.let { StateWordView(it) }
        if (word != null && words.isNotEmpty()) Spacer(Modifier.width(8.dp))
        if (words.isNotEmpty()) Text(words, color = c.text2, fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
