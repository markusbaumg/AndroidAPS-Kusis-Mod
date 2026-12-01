package app.aaps.kusi.calmhome.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.model.CurveMark
import app.aaps.kusi.calmhome.model.CurveModel
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.CurveRange
import app.aaps.kusi.calmhome.model.CurveTt
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.model.LineBand
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import java.util.TimeZone
import java.util.Calendar
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState

object CurveTags {

    const val PLOT = "calm_curve_plot"

    /** C11: the one-line summary that replaces the curve when even its smallest form does not fit */
    const val SUMMARY = "calm_curve_summary"

    /** Redesign: the short label after a double tap ("12 h", 1,5 s in the plot's headroom); in Glass only in its tight form (no scale row) */
    const val RANGE_LABEL = "calm_curve_range_label"

    /** Redesign: the settled range under the plot at the left, where a time would sit, while the range is not 3 h; in Glass only in its tight form */
    const val RANGE_CAPTION = "calm_curve_range_caption"

    /** Glass's two glasses: the range chip at the scale row's left ("3 h", "12 h", "24 h"; lit for a moment after a change) */
    const val RANGE_CHIP = "calm_curve_range_chip"
}

/** Test hook: how often the plot layer was composed (design §10 step 5: the curve redraws only on new data) */
internal object CurveProbe {

    @Volatile var plotCompositions = 0
}

/**
 * The curve's fixed sizes (C11, C13): the value area never gets less than [VALUE_MIN]. Redesign: no header (no range
 * chip, no forecast legend), no hour labels and no axis gutter; the value area grows to [VALUE_MAX] at most, the height
 * beyond it is air around the number (SCALE_REVIEW §5.3, §5.5).
 */
object CurveMetrics {

    /** C11: the smallest value area (plot top to plot floor, without the lane) */
    val VALUE_MIN: Dp = 88.dp

    /** Redesign: the largest value area (SCALE_REVIEW §5.5: 200–260 dp; D/SPEC R2.4: 220) */
    val VALUE_MAX: Dp = 220.dp
    val PLOT_TOP: Dp = 4.dp

    /** C13: the marks lane hangs directly under the plot floor */
    val LANE_GAP: Dp = 2.dp
    val LANE_MIN: Dp = 16.dp

    /** Room right of the newest reading for the now-dot's halo */
    val RIGHT_INSET: Dp = 8.dp

    // ---- the look (redesign, D/SPEC R2.1 #3 and §9: the Glass sparkline); one place for every stroke and alpha

    /** The trace: 2 dp, round caps and joins */
    val TRACE: Dp = 2.dp

    /** The in-range trace fades in from the left (D: about 10 % → 47 % → 86 %); amber and red stay whole (C14) */
    val TRACE_FADE_STOPS = floatArrayOf(0f, 0.55f, 1f)
    val TRACE_FADE_ALPHAS = floatArrayOf(0.10f, 0.47f, 0.86f)

    /**
     * The 10 line, the calm 3,9 dots and the floor fade out towards both ends: transparent at the edges, full from
     * [LINE_FADE] to 1 − [LINE_FADE] of the width (so the 10 line keeps C15's 3 : 1 over the middle 60 %)
     */
    const val LINE_FADE = 0.20f

    /** The calm 3,9 line: dots of 2 dp every 5 dp in text3 at this alpha (D: about white 17 %) */
    const val LOW_DOTS_ALPHA = 0.35f
    val LOW_DOT: Dp = 2.dp
    val LOW_DOT_GAP: Dp = 3.dp

    /** In a low, the 3,9 line is the visible vermilion dashed line (D/SPEC R2.2 #10): 80 %, 1,3 dp, dashes 5 / 3 */
    const val LOW_LINE_ALPHA = 0.8f
    val LOW_LINE: Dp = 1.3.dp
    val LOW_LINE_DASH: Dp = 5.dp
    val LOW_LINE_GAP: Dp = 3.dp

    /** In a low, the 3,0 line: dotted and fainter, 50 % */
    const val URGENT_LINE_ALPHA = 0.5f
    val URGENT_LINE_GAP: Dp = 3.dp

    /** The now-dot (radius), the ring of the background that parts it from the trace, and its halo while lit (16 %) */
    val DOT: Dp = 4.dp
    val DOT_RING: Dp = 5.6.dp
    val DOT_HALO: Dp = 8.5.dp
    const val DOT_HALO_ALPHA = 0.16f

    // ---- the designs' curve frames ([CurveFrame]); the safety marks above are the same in all

    /** Halo's knob as now-dot: a white disc r 5,5, a 2 dp ring of the background, the value's colour r 2,6 */
    val KNOB: Dp = 5.5.dp
    val KNOB_RING: Dp = 2.dp
    val KNOB_DOT: Dp = 2.6.dp

    /**
     * Halo's band lane: radius 8, fading in over the first 12 %; its tone's alpha lit, unlit and in the light palette
     * (DISTINCT SPEC §5: 42 %, 30 %, 55 %; review F2: the ring alone carries Halo, the lane stays a quiet strip)
     */
    val LANE_RADIUS: Dp = 8.dp
    const val LANE_FADE = 0.12f
    const val LANE_ALPHA_LIT = 0.42f
    const val LANE_ALPHA = 0.30f
    const val LANE_ALPHA_LIGHT = 0.55f

    /**
     * Glass's band: the tint (mint 6 % while lit, ink 4 % unlit; two glasses, 1 Dec 2026: 8 → 6 %, the number stays the
     * hero), the dashed 10 edge 27 %, the solid 3,9 edge 45 %; fill and edges fade in over the first [LANE_FADE]
     */
    const val TINT_LIT = 0.06f
    const val TINT_UNLIT = 0.04f
    const val TINT_HIGH_EDGE = 0.27f
    const val TINT_LOW_EDGE = 0.45f

    /** Orbit's lines edge to edge (10: 16 %, 3,9: 10 %), the area under the trace (14 % → 0), the orbit ring r 9 at 35 % */
    const val BLEED_HIGH = 0.16f
    const val BLEED_LOW = 0.10f
    const val AREA_ALPHA = 0.14f
    val ORBIT_RING: Dp = 9.dp
    const val ORBIT_RING_ALPHA = 0.35f

    /** SMB ticks: 1,5 × 5 dp at 55 %; ticks closer than 3 dp merge into a run, drawn as a 1,5 dp line at 50 % */
    val SMB_TICK_W: Dp = 1.5.dp
    val SMB_TICK_H: Dp = 5.dp
    const val SMB_TICK_ALPHA = 0.55f
    const val SMB_RUN_ALPHA = 0.50f
    val SMB_MERGE: Dp = 3.dp

    /** The hatched gap while glucose is old (C12): 1,5 dp lines every 9 dp in text3 at 60 % */
    val HATCH: Dp = 1.5.dp
    val HATCH_STEP: Dp = 9.dp
    const val HATCH_ALPHA = 0.6f

    /** The short range label after a double tap: a glass chip, radius 12, over the background at 92 % */
    val RANGE_LABEL_RADIUS: Dp = 12.dp
    const val RANGE_LABEL_BG_ALPHA = 0.92f

    /** The lane: [LANE_MIN], or the settled range caption's line height at a large font */
    fun lane(density: Density): Dp = with(density) { maxOf(LANE_MIN, CalmType.CAPTION_LINE.toDp()) }

    /** The plot box's chrome under and over the value area */
    fun plotChrome(density: Density): Dp = PLOT_TOP + LANE_GAP + lane(density)

    // ---- Glass's scale row ([CurveScale.CHIP_HOURS], two glasses, 1 Dec 2026): under the lane, [SCALE_GAP] below it

    val SCALE_GAP: Dp = 4.dp

    /** The range chip: the row's full height, radius half of it, 8 dp left and right of its text */
    val CHIP_PAD_H: Dp = 8.dp

    /** An hour label is left out when it comes within [LABEL_CLEAR] of the chip or another label, or [NOW_CLEAR] of now */
    val LABEL_CLEAR: Dp = 8.dp
    val NOW_CLEAR: Dp = 16.dp

    /** The range chip lit after a change of the range: its fill × this, fading back over [CHIP_FADE_MS] */
    const val CHIP_LIT_FILL = 2f
    const val CHIP_FADE_MS = 300

    /** The scale row's height: the caption line + 4 (18 dp at font 1,0, 22,2 at 1,3) */
    fun scaleRow(density: Density): Dp = with(density) { CalmType.CAPTION_LINE.toDp() } + 4.dp

    /** What [frame]'s scale row adds under the lane (0 without one) */
    internal fun scale(density: Density, frame: CurveFrame): Dp = if (frame.scale == CurveScale.CHIP_HOURS) SCALE_GAP + scaleRow(density) else 0.dp

    /** [frame]'s chrome: [plotChrome] and its scale row (Family, Halo, Orbit: [plotChrome] as it is) */
    internal fun plotChrome(density: Density, frame: CurveFrame): Dp = if (frame.scale == CurveScale.NONE) plotChrome(density) else plotChrome(density) + scale(density, frame)

    /** The full curve's smallest height: value area and lane (C11) */
    fun fullMin(density: Density, valueMin: Dp = VALUE_MIN): Dp = valueMin + plotChrome(density)

    /**
     * [fullMin] in whole px, rounded once: the middle reserves exactly this for the full curve ([CalmMiddle]) and the
     * curve tests its height against it ([CalmCurve]). Build 1608 on the S24 (2,8125 px/dp): the middle reserved 309 px
     * for 110 dp, the curve compared in dp, found 109,87 dp too low and drew its summary line in the full curve's box,
     * an empty band of 92 dp under it.
     */
    fun fullMinPx(density: Density, valueMin: Dp = VALUE_MIN): Int = with(density) { fullMin(density, valueMin).roundToPx() }

    /** The full curve's largest height (redesign); [valueMax] = the design's curve slot ([CurveFrame.valueMax]) */
    fun fullMax(density: Density, valueMax: Dp = VALUE_MAX): Dp = valueMax + plotChrome(density)

    /** [fullMinPx] for [frame]: its smallest value area and its chrome, the scale row included (as before without one) */
    internal fun fullMinPx(density: Density, frame: CurveFrame): Int =
        if (frame.scale == CurveScale.NONE) fullMinPx(density, frame.valueMin) else with(density) { (frame.valueMin + plotChrome(density, frame)).roundToPx() }

    /** The box of [frame]'s curve at a value area of [value], its chrome included */
    internal fun box(density: Density, frame: CurveFrame, value: Dp): Dp = value + plotChrome(density, frame)
}

/** The transient range label shows this long after a change of the range (then the settled caption) */
internal const val RANGE_LABEL_MS = 1_500L

/**
 * The curve (design §4.1, ship round, redesign 29 Nov 2026): 3 h on the home screen; a double tap cycles 3 h → 12 h →
 * 24 h → 3 h (C34; the tap path is More → Curve), with a short label "12 h" for [RANGE_LABEL_MS] and then a settled
 * caption under the plot at the left while the range is not 3 h. Press and hold shows the nearest real reading and the
 * amounts of the marks there (information only). A single tap does nothing.
 *
 * What it draws: the axis from the readings only (C09), a hairline 10 line (C15) and a dotted 3,9 line, the floor
 * hairline, all three fading out towards both ends; in a low the low tint, the 3,9 line in vermilion (whole), the dotted
 * 3,0 line and both labels in grey (C10); the line coloured by range (C14), smoothed, at 12 h / 24 h from 10-min buckets
 * that keep a short low or high ([CurveModel.trace]); the AAPS forecast from its first point (C03, only when
 * [showForecast]); the marks lane under the floor without amounts (C13: drops, SMB ticks and thin runs, carbs as a hollow
 * diamond); a hatched gap while glucose is old (C12); the running temp target as a purple line (C16; its value is in the
 * facts). No hour labels, no axis labels, no grid, no legend ("What the marks mean" is in More). Display only.
 *
 * When the value area cannot get [CurveMetrics.VALUE_MIN], the curve gives way to a one-line summary (C11), never a
 * blank band.
 *
 * Battery (step 5): the plot is its own layer and its own composable over an immutable [Plot] whose right edge moves
 * in [CurveModel.ANCHOR_STEP_MS] steps, so the 30 s age tick redraws only the thin now-line layer above it.
 *
 * Redesign (D "Family", the Glass face's sparkline): the band is two hairlines (no fill), the in-range line fades in
 * from the left (10 → 86 %), the now-dot is parted from the line by a ring of the background; its mint and its soft halo
 * only while the number is lit ([lit], [app.aaps.kusi.calmhome.model.CalmLight]), else an in-range dot is neutral without
 * a halo. Every stroke and alpha is a [CurveMetrics] token.
 *
 * @param onRangeCycle the double tap: the next range (null = not a control, e.g. in a still render)
 * @param lit the number is lit (CalmLight): the in-range now-dot is mint with its halo
 * @param frame the design's curve slot ([CurveFrame]): the band, the area, the inset, the now-dot and the trace. The
 *   safety marks (low tint, the vermilion 3,9 line in a low, the 3,0 line, the range colours, the hatch, the TT line,
 *   the forecast, the marks lane) are the same in every frame
 */
@Composable
internal fun CalmCurve(
    data: CurveData,
    hero: Hero,
    showForecast: Boolean,
    mmol: Boolean,
    modifier: Modifier = Modifier,
    range: CurveRange = CurveRange.H3,
    onRangeCycle: (() -> Unit)? = null,
    lit: Boolean = false,
    frame: CurveFrame = CalmStyles.FAMILY.curve,
    /** facts compact: where the now-dot is, in the compose root's coordinates (null = not drawn), for the card's room rule */
    onNowDot: ((Offset?) -> Unit)? = null,
    /**
     * Glass's scale row steps back while a facts card is open over the curve's foot (review fix: the hour labels and the
     * chip showed through the translucent card, text on text); it comes back after the card has folded. Nothing else
     * changes; without a scale row (Family, Halo, Orbit) this does nothing
     */
    scaleHidden: Boolean = false
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val anchor = CurveModel.anchor(data.now, data.readings.maxOfOrNull { it.t })
    val window = CurveModel.window(anchor, data.forecastSetting, range)
    val from = window.first
    val to = window.last
    val readings = remember(data.readings, from, anchor) { data.readings.filter { it.t in from..anchor }.sortedBy { it.t } }
    // C03: from the line's first point; C34: never at 12 / 24 h
    val forecast = remember(data.forecast, from, to, showForecast, range) {
        if (!showForecast || range.long) emptyList() else data.forecast.filter { it.t in from..to }.sortedBy { it.t }
    }
    val old = hero.kind == HeroKind.STALE || hero.kind == HeroKind.NO_DATA
    val dot = when {
        hero.arrowGrey || old -> c.text3
        else                  -> when (hero.range) {
            GlucoseRange.IN_RANGE                     -> if (lit) c.mint else c.text2
            GlucoseRange.ABOVE, GlucoseRange.HIGH     -> c.amber
            GlucoseRange.LOW, GlucoseRange.URGENT_LOW -> c.red
            null                                      -> c.text3
        }
    }
    // the transient label after a change of the range while composed (none on the first composition), then the caption
    var labelShown by remember { mutableStateOf(false) }
    var lastRange by remember { mutableStateOf(range) }
    LaunchedEffect(range) {
        if (range != lastRange) {
            lastRange = range
            labelShown = true
            delay(RANGE_LABEL_MS)
            labelShown = false
        }
    }
    val rangeText = stringResource(R.string.kusi_calm_curve_range_hours, range.hours)
    // Glass's scale row has the range chip in place of the label and the caption (whether it is drawn: by the height)
    val chipFrame = frame.scale == CurveScale.CHIP_HOURS
    val boluses = data.boluses.inWindow(from, anchor)
    // C17: while a manual bolus runs, its record (the newest drop of the last minutes with the planned amount) is hollow
    val running = if (data.bolusRunning) boluses
        .filter { it.t >= data.now - RUNNING_BOLUS_MS && (data.runningPlanned == null || kotlin.math.abs(it.amount - data.runningPlanned) < 0.005) }
        .maxByOrNull { it.t } else null
    // the drawn line: 10-min buckets at 12 / 24 h, smoothed; hold, the axis and the dot keep the real readings
    val trace = remember(readings, range) { CurveModel.trace(readings, range) }
    val full = Plot(
        from = from, to = to, anchor = anchor, range = range,
        axisTop = CurveModel.axisTop(readings),
        readings = readings, trace = trace, forecast = forecast,
        boluses = boluses, runningBolus = running,
        smbs = if (range.long) emptyList() else data.smbs.inWindow(from, anchor),
        carbs = data.carbs.inWindow(from, anchor),
        tt = data.tt, dot = dot, dotHollow = old, dotHalo = lit && frame.nowDot == NowDot.DOT, mmol = mmol, colors = c,
        low = hero.range == GlucoseRange.LOW || hero.range == GlucoseRange.URGENT_LOW,
        frame = frame,
        lit = lit,
        quiet = old || hero.frozen
    )
    val shortSummary = curveSummaryShort(range, readings, mmol, f, stale = old, frozen = hero.frozen)
    val summary = curveSummary(range, readings, mmol, f, hero, forecast.isNotEmpty())
    val density = LocalDensity.current
    val motion = LocalCalmMotion.current ?: CalmMotion()
    BoxWithConstraints(modifier) {
        // Glass (review fix, two glasses): below its full form the curve first drops its scale row (the chip and the
        // hours), and only then gives way to the summary line, so a LOW under an URGENT banner keeps its falling line.
        // This tight form is the other designs' curve: Family's short label after a double tap, then its settled caption
        val scaleRow = chipFrame && constraints.maxHeight >= CurveMetrics.fullMinPx(density, frame)
        val drawn = if (chipFrame && !scaleRow) frame.copy(scale = CurveScale.NONE) else frame
        // C11: too little height for the value area: one line in words instead, never a blank band. In whole px, the
        // middle's own measure (CurveMetrics.fullMinPx): a dp test would disagree with it by a rounding
        // Orbit's curve inside the ring has its own, smaller value area ([CurveFrame.valueMin]), so it stays a curve
        if (constraints.maxHeight < CurveMetrics.fullMinPx(density, drawn)) {
            if (maxHeight > 0.dp) Text(
                shortSummary, color = c.text2, style = SUMMARY_STYLE, maxLines = 2,
                modifier = Modifier.fillMaxWidth().testTag(CurveTags.SUMMARY).calmSheetAnchor(CalmSheetAnchorSink.Kind.SUMMARY).semantics { contentDescription = summary }
            )
            return@BoxWithConstraints
        }
        val caption = rangeText.takeIf { range != CurveRange.H3 && !labelShown && !scaleRow }
        val plot = full.copy(frame = drawn, caption = caption)
        val cycleLabel = stringResource(R.string.kusi_calm_a11y_curve_cycle)
        var heldX by remember { mutableStateOf<Float?>(null) }
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (onNowDot == null) Modifier
                    else Modifier.onGloballyPositioned { co ->
                        // the same geometry the plot draws with: the newest reading's point
                        val last = plot.readings.lastOrNull()?.takeIf { it.mgdl <= plot.axisTop }
                        onNowDot(last?.let {
                            val g = Geo(co.size.width.toFloat(), co.size.height.toFloat(), density, plot)
                            co.positionInRoot() + Offset(g.x(it.t), g.y(it.mgdl))
                        })
                    }
                )
                .testTag(CurveTags.PLOT)
                .calmSheetAnchor(CalmSheetAnchorSink.Kind.PLOT) // KUSI: calm wizard (W3)
                .then(
                    if (onRangeCycle == null) Modifier
                    else Modifier.pointerInput(onRangeCycle) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            // a double tap: the next range; a hold: the nearest reading under the finger. Never both; a
                            // single tap does nothing
                            var released = false
                            var cancelled = false
                            val beforeLong = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                val up = waitForUpOrCancellation()
                                if (up == null) cancelled = true else { released = true; up.consume() }
                            }
                            if (released) {
                                val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown(requireUnconsumed = false) }
                                if (second != null) {
                                    val up = waitForUpOrCancellation()
                                    if (up != null) {
                                        up.consume()
                                        onRangeCycle()
                                    }
                                }
                                return@awaitEachGesture
                            }
                            if (cancelled || beforeLong != null) return@awaitEachGesture
                            heldX = down.position.x
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                heldX = ch.position.x
                                ch.consume()
                            }
                            heldX = null
                        }
                    }
                )
                .semantics {
                    contentDescription = summary
                    // TalkBack: a double tap on the curve is its click, the same cycle
                    if (onRangeCycle != null) onClick(label = cycleLabel) { onRangeCycle(); true }
                }
        ) {
            CurvePlot(plot, Modifier.fillMaxSize())
            CurveOverlay(plot, now = data.now, old = old, heldX = heldX, modifier = Modifier.fillMaxSize())
            // Glass: the scale row under the lane, the range chip and the full clock hours (no label, no caption). It
            // steps back while a facts card is open (out as the card grows, back once it has folded)
            if (scaleRow) AnimatedVisibility(
                visible = !scaleHidden,
                enter = fadeIn(motion.tween(CalmMotion.GROW_MS, delay = CalmMotion.FOLD_MS)),
                exit = fadeOut(motion.tween(CalmMotion.CONTENT_OUT_MS)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(CurveMetrics.scaleRow(density))
            ) {
                CurveScaleRow(plot, now = data.now, rangeText = rangeText, lit = labelShown, modifier = Modifier.fillMaxSize())
            }
            // the settled caption under the floor at the left, where a time would sit (never on the 10 line)
            if (caption != null) Text(
                caption, style = CalmType.caption, color = c.text3, maxLines = 1, softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .height(CurveMetrics.lane(density))
                    .wrapContentHeight(Alignment.CenterVertically)
                    .testTag(CurveTags.RANGE_CAPTION)
            )
            if (!scaleRow) AnimatedVisibility(
                visible = labelShown,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(300)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = CurveMetrics.PLOT_TOP + 8.dp)
            ) {
                Text(
                    rangeText, color = c.text, fontSize = CalmType.TITLE, lineHeight = CalmType.TITLE_LINE, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(CurveMetrics.RANGE_LABEL_RADIUS))
                        // redesign: a small glass chip over the plot's empty headroom (D/SPEC §8); the bg under the
                        // glass keeps the line behind it from showing through
                        .background(c.bg.copy(alpha = CurveMetrics.RANGE_LABEL_BG_ALPHA))
                        .calmGlass(
                            c, CurveMetrics.RANGE_LABEL_RADIUS,
                            fallbackFill = c.surface2.copy(alpha = CurveMetrics.RANGE_LABEL_BG_ALPHA), fallbackEdge = c.hair2
                        )
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag(CurveTags.RANGE_LABEL)
                )
            }
        }
    }
}

/**
 * Glass's scale row (two glasses, 1 Dec 2026, [CurveScale.CHIP_HOURS]): the range chip at the left ("3 h", "12 h",
 * "24 h", at 3 h too), lit for [RANGE_LABEL_MS] after a change of the range ([lit]: its fill × [CurveMetrics.CHIP_LIT_FILL],
 * its text `text`), then fading back over [CurveMetrics.CHIP_FADE_MS] (at once under reduced motion); right of it the
 * full clock hours ([hourTicks], into the forecast window), each left out where it comes within
 * [CurveMetrics.LABEL_CLEAR] of the chip or another label or within [CurveMetrics.NOW_CLEAR] of now ([keepLabels]).
 * TalkBack: the labels are drawn (no nodes); the chip is hidden, but says its new range politely while lit (the curve's
 * own node keeps the summary and the cycle action).
 *
 * Battery (review fix): the chip's fade is read only where it is drawn (its fill and its text colour), so the 300 ms
 * fade redraws the chip and never recomposes the row; the hour labels are measured once per size, window and now
 * ([drawWithCache]), not on every frame.
 */
@Composable
private fun CurveScaleRow(plot: Plot, now: Long, rangeText: String, lit: Boolean, modifier: Modifier) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val reduced = LocalCalmMotion.current?.reduced == true
    val tm = rememberTextMeasurer()
    val fade = animateFloatAsState(
        if (lit) 1f else 0f, animationSpec = if (lit || reduced) snap() else tween(CurveMetrics.CHIP_FADE_MS), label = "range chip"
    )
    val chipStyle = remember { TextStyle(fontSize = CalmType.CAPTION, lineHeight = CalmType.CAPTION_LINE, fontWeight = FontWeight.SemiBold) }
    val labelStyle = remember(c.text2) { TextStyle(color = c.text2, fontSize = CalmType.CAPTION, lineHeight = CalmType.CAPTION_LINE, fontWeight = FontWeight.Medium) }
    val ticks = remember(plot.from, plot.to, plot.range) { hourTicks(plot.from, plot.to, plot.range) }
    Box(modifier) {
        Spacer(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val kept = if (size.width < MIN_PLOT_WIDTH.toPx() || plot.to <= plot.from) emptyList()
                    else {
                        val chipRight = tm.measure(rangeText, chipStyle).size.width + 2 * CurveMetrics.CHIP_PAD_H.toPx()
                        val right = size.width - CurveMetrics.RIGHT_INSET.toPx()
                        fun x(at: Long): Float = right * ((at - plot.from).toFloat() / (plot.to - plot.from).toFloat())
                        val labels = ticks.map { at -> tm.measure(f.time(at), labelStyle) to x(at) }
                        val keep = keepLabels(
                            labels.map { (l, cx) -> cx - l.size.width / 2f to cx + l.size.width / 2f },
                            chipRight = chipRight, nowX = x(now).coerceAtMost(right), width = size.width,
                            clear = CurveMetrics.LABEL_CLEAR.toPx(), nowClear = CurveMetrics.NOW_CLEAR.toPx()
                        )
                        labels.filterIndexed { k, _ -> keep[k] }
                    }
                    onDrawBehind {
                        kept.forEach { (l, cx) -> drawText(l, topLeft = Offset(cx - l.size.width / 2f, (size.height - l.size.height) / 2f)) }
                    }
                }
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .drawBehind { drawRangeChip(c, fade.value) }
                .padding(horizontal = CurveMetrics.CHIP_PAD_H)
                .testTag(CurveTags.RANGE_CHIP)
                // cleared from semantics (the curve's own node says the range); after a change it announces its text politely
                .clearAndSetSemantics {
                    if (lit) {
                        contentDescription = rangeText
                        liveRegion = LiveRegionMode.Polite
                    } else hideFromAccessibility()
                },
            contentAlignment = Alignment.Center
        ) {
            BasicText(rangeText, style = chipStyle, maxLines = 1, softWrap = false, color = { lerp(c.text2, c.text, fade.value) })
        }
    }
}

/** The range chip's pill: Glass's quieter glass ([CalmColors.glass]), its fill × up to 2 while lit; light: the surface at 92 % */
private fun DrawScope.drawRangeChip(c: CalmColors, t: Float) {
    val radius = (size.height / 2f).toDp()
    val g = c.glass
    if (g == null) {
        drawCalmGlass(c, radius, fill = true, insetV = 0.dp, fallbackFill = c.surface2.copy(alpha = CurveMetrics.RANGE_LABEL_BG_ALPHA), fallbackEdge = c.hair2)
        return
    }
    val k = 1f + (CurveMetrics.CHIP_LIT_FILL - 1f) * t
    val glass = g.copy(top = g.top.copy(alpha = (g.top.alpha * k).coerceAtMost(1f)), bottom = g.bottom.copy(alpha = (g.bottom.alpha * k).coerceAtMost(1f)))
    drawCalmGlass(c.copy(glass = glass), radius, fill = true, insetV = 0.dp, fallbackFill = null, fallbackEdge = null)
}

/**
 * The full clock hours in [from]..[to] for Glass's scale row, in [zone] (the phone's): every hour at 3 h, every 3 h at
 * 12 h, every 6 h at 24 h (hours of the day divisible by the step). The labels come from [CalmFormat.time], the app's
 * DateUtil.timeString, which formats in the same default zone; the render tests fix both (TimeZone.setDefault)
 */
internal fun hourTicks(from: Long, to: Long, range: CurveRange, zone: TimeZone = TimeZone.getDefault()): List<Long> {
    val step = when (range) {
        CurveRange.H3  -> 1
        CurveRange.H12 -> 3
        CurveRange.H24 -> 6
    }
    val cal = Calendar.getInstance(zone).apply {
        timeInMillis = from
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (timeInMillis < from) add(Calendar.HOUR_OF_DAY, 1)
    }
    val out = mutableListOf<Long>()
    while (cal.timeInMillis <= to) {
        if (cal.get(Calendar.HOUR_OF_DAY) % step == 0) out += cal.timeInMillis
        cal.add(Calendar.HOUR_OF_DAY, 1)
    }
    return out
}

/**
 * Which hour labels stay, left to right ([boxes]: each label's left and right, px): inside the row ([width]), at least
 * [clear] right of the chip ([chipRight]) and of the last label kept, and never within [nowClear] of [nowX]
 */
internal fun keepLabels(boxes: List<Pair<Float, Float>>, chipRight: Float, nowX: Float?, width: Float, clear: Float, nowClear: Float): List<Boolean> {
    var lastRight = chipRight
    return boxes.map { (l, r) ->
        val nearNow = nowX != null && nowX >= l - nowClear && nowX <= r + nowClear
        val ok = l >= lastRight + clear && l >= 0f && r <= width && !nearNow
        if (ok) lastRight = r
        ok
    }
}

/** A running bolus's record is at most this old when it is drawn hollow (C17) */
private const val RUNNING_BOLUS_MS = 10 * 60_000L

/**
 * C36: "Glucose, last 3 hours: lowest 5,8 at 12:10, highest 8,4 at 13:05, now 7,1 steady, all within 3,9 to 10" (and
 * "AAPS forecast shown" when the line is drawn): the curve's content description.
 */
@Composable
internal fun curveSummary(range: CurveRange, readings: List<CurvePoint>, mmol: Boolean, f: CalmFormat, hero: Hero, forecast: Boolean): String {
    val s = CurveModel.summary(readings) ?: return stringResource(R.string.kusi_calm_a11y_curve_empty, range.hours)
    // MF1 / M3: an old value is never "now": "last reading 7,1 at 14:12", and no trend
    val stale = hero.kind == HeroKind.STALE || hero.kind == HeroKind.NO_DATA
    val parts = mutableListOf(
        if (stale) stringResource(
            R.string.kusi_calm_a11y_curve_long_stale, range.hours,
            f.glucose(s.lowest.mgdl, mmol), f.time(s.lowest.t), f.glucose(s.highest.mgdl, mmol), f.time(s.highest.t),
            f.glucose(s.newest.mgdl, mmol), f.time(s.newest.t)
        )
        // re-panel 1603: a frozen value is "last value 6,2, looks frozen", never "now"
        else if (hero.frozen) stringResource(
            R.string.kusi_calm_a11y_curve_long_frozen, range.hours,
            f.glucose(s.lowest.mgdl, mmol), f.time(s.lowest.t), f.glucose(s.highest.mgdl, mmol), f.time(s.highest.t),
            f.glucose(s.newest.mgdl, mmol)
        )
        else stringResource(
            R.string.kusi_calm_a11y_curve_long, range.hours,
            f.glucose(s.lowest.mgdl, mmol), f.time(s.lowest.t), f.glucose(s.highest.mgdl, mmol), f.time(s.highest.t),
            f.glucose(s.newest.mgdl, mmol)
        )
    )
    if (!hero.arrowGrey && !stale) spokenTrend(hero.arrow)?.let { parts[0] = parts[0] + " " + it }
    if (s.allInRange) parts += stringResource(R.string.kusi_calm_a11y_curve_all_in_range, f.axis(CurveModel.BAND_LOW_MGDL, mmol), f.axis(CurveModel.BAND_HIGH_MGDL, mmol))
    if (forecast) parts += stringResource(R.string.kusi_calm_a11y_curve_forecast)
    return parts.joinToString(", ")
}

/** The summary line's style (body, on the five-size scale); [CalmHomeScreen] measures it with the same style (C11) */
val SUMMARY_STYLE = TextStyle(fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE)

/** C11: the summary line for [data] as [CalmCurve] would show it (the same window, readings, [stale] and [frozen] wording) */
@Composable
fun curveSummaryShortFor(data: CurveData, range: CurveRange, mmol: Boolean, stale: Boolean = false, frozen: Boolean = false): String {
    val anchor = CurveModel.anchor(data.now, data.readings.maxOfOrNull { it.t })
    val from = CurveModel.window(anchor, data.forecastSetting, range).first
    val readings = remember(data.readings, from, anchor) { data.readings.filter { it.t in from..anchor }.sortedBy { it.t } }
    return curveSummaryShort(range, readings, mmol, LocalCalmFormat.current, stale, frozen)
}

/**
 * C11 / C36 short form: "Last 3 h: 5,8 to 8,4 · now 7,1". MF1: with old glucose ([stale], 12 min or older) never
 * "now": "Last 3 h: 7,0 to 8,1 · last reading 7,1 at 14:12". Re-panel 1603: readings that look frozen ([frozen]) are
 * never "now" either: "Last 3 h: 6,1 to 7,0 · last value 6,2 (looks frozen)".
 */
@Composable
internal fun curveSummaryShort(range: CurveRange, readings: List<CurvePoint>, mmol: Boolean, f: CalmFormat, stale: Boolean = false, frozen: Boolean = false): String {
    val s = CurveModel.summary(readings) ?: return stringResource(R.string.kusi_calm_curve_summary_empty, range.hours)
    return when {
        stale  -> stringResource(
            R.string.kusi_calm_curve_summary_stale, range.hours, f.glucose(s.lowest.mgdl, mmol), f.glucose(s.highest.mgdl, mmol),
            f.glucose(s.newest.mgdl, mmol), f.time(s.newest.t)
        )
        frozen -> stringResource(R.string.kusi_calm_curve_summary_frozen, range.hours, f.glucose(s.lowest.mgdl, mmol), f.glucose(s.highest.mgdl, mmol), f.glucose(s.newest.mgdl, mmol))
        else   -> stringResource(R.string.kusi_calm_curve_summary, range.hours, f.glucose(s.lowest.mgdl, mmol), f.glucose(s.highest.mgdl, mmol), f.glucose(s.newest.mgdl, mmol))
    }
}

private fun List<CurveMark>.inWindow(from: Long, to: Long) = filter { it.t in from..to }

/** Everything the plot layer draws; equal plots skip both recomposition and redraw */
@Immutable
internal data class Plot(
    val from: Long,
    val to: Long,
    val anchor: Long,
    val range: CurveRange,
    val axisTop: Double,
    /** the real readings (hold, the now-dot, the gap, the axis) */
    val readings: List<CurvePoint>,
    /** the drawn line per piece ([CurveModel.trace]) */
    val trace: List<List<CurvePoint>>,
    val forecast: List<CurvePoint>,
    val boluses: List<CurveMark>,
    /** C17: the running bolus's record, drawn hollow */
    val runningBolus: CurveMark?,
    val smbs: List<CurveMark>,
    val carbs: List<CurveMark>,
    val tt: CurveTt?,
    val dot: Color,
    val dotHollow: Boolean,
    /** the soft halo around the now-dot: only while the number is lit */
    val dotHalo: Boolean,
    val mmol: Boolean,
    val colors: CalmColors,
    /** C10: the hero is LOW or URGENT LOW: the low tint, the 3,0 line and the grey 3,9 / 3,0 labels */
    val low: Boolean,
    /** the settled range caption at the lane's left ("12 h"); no mark is drawn under it */
    val caption: String? = null,
    /** the design's curve slot */
    val frame: CurveFrame = CalmStyles.FAMILY.curve,
    /** the number is lit (CalmLight): Halo's lane and Glass's band take their lit tone */
    val lit: Boolean = false,
    /** the reading is old or frozen: Halo's lane goes track grey (no moss under an old value) */
    val quiet: Boolean = false
)

/** Where [mgdl] lies in the value area, 0 = its top, 1 = its floor ([Geo.y]) */
internal fun Plot.axisShare(mgdl: Double): Float = ((axisTop - mgdl) / (axisTop - CurveModel.AXIS_LOW_MGDL)).toFloat()

/** The plot's coordinates in a box of [width] × [height] px; the plot and the now-line layer share them */
private class Geo(width: Float, height: Float, density: Density, private val p: Plot) {

    val left = 0f
    val right = width - with(density) { CurveMetrics.RIGHT_INSET.toPx() }

    /** Where the range lines run: the plot */
    val lineLeft = left
    val lineRight = right
    val top = with(density) { CurveMetrics.PLOT_TOP.toPx() }
    /** Glass: the scale row under the lane ([CurveMetrics.scale]; 0 in the other frames) */
    private val scale = if (p.frame.scale == CurveScale.NONE) 0f else with(density) { CurveMetrics.scale(density, p.frame).toPx() }
    val bottom = (height - with(density) { (CurveMetrics.LANE_GAP + CurveMetrics.lane(density)).toPx() } - scale).coerceAtLeast(top + 1f)
    val laneTop = bottom + with(density) { CurveMetrics.LANE_GAP.toPx() }
    val laneBottom = laneTop + with(density) { CurveMetrics.lane(density).toPx() }
    fun x(t: Long): Float = left + (right - left) * ((t - p.from).toFloat() / (p.to - p.from).toFloat())
    fun t(x: Float): Long = p.from + ((x - left) / (right - left) * (p.to - p.from)).toLong()

    /** C09: no silent clamp; a value above the top is clipped by the caller (and pinned with its label) */
    fun y(v: Double): Float = top + (bottom - top) * ((p.axisTop - v) / (p.axisTop - CurveModel.AXIS_LOW_MGDL)).toFloat()
}

@Composable
private fun CurvePlot(plot: Plot, modifier: Modifier) {
    SideEffect { CurveProbe.plotCompositions++ }
    val tm = rememberTextMeasurer()
    val f = LocalCalmFormat.current
    // its own layer: redrawn only when the plot changes, never by the now line or the age tick above it
    Canvas(modifier.graphicsLayer()) { drawPlot(tm, plot, f) }
}

/**
 * The thin layer that moves with time: the now line (only while the forecast or the gap needs it), the hatched gap
 * while glucose is old, the held value with the amounts of the marks there (the lane has no amounts)
 */
@Composable
private fun CurveOverlay(plot: Plot, now: Long, old: Boolean, heldX: Float?, modifier: Modifier) {
    val tm = rememberTextMeasurer()
    val f = LocalCalmFormat.current
    val c = plot.colors
    val unitU = stringResource(R.string.kusi_calm_unit_u)
    val unitG = stringResource(R.string.kusi_calm_unit_g)
    Canvas(modifier) {
        if (size.width < MIN_PLOT_WIDTH.toPx()) return@Canvas
        val g = Geo(size.width, size.height, this, plot)
        val hair = 1.dp.toPx()
        val xNow = g.x(now).coerceAtMost(g.right)
        if (plot.forecast.isNotEmpty() || old)
            drawLine(c.text3, Offset(xNow, g.top), Offset(xNow, g.bottom), hair, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
        // C12: the gap up to now while glucose is old, hatched in 1,5 dp text3 at 60 %
        if (old) {
            val gapFrom = plot.readings.lastOrNull()?.let { g.x(it.t) } ?: g.left
            if (xNow > gapFrom) clipRect(gapFrom, g.top, xNow, g.bottom) {
                val step = CurveMetrics.HATCH_STEP.toPx()
                var s = gapFrom - (g.bottom - g.top)
                while (s < xNow) {
                    drawLine(c.text3.copy(alpha = CurveMetrics.HATCH_ALPHA), Offset(s, g.bottom), Offset(s + (g.bottom - g.top), g.top), CurveMetrics.HATCH.toPx())
                    s += step
                }
            }
        }
        // C34: the nearest real reading, never an interpolated value, never after now; the amounts of the marks there
        heldX?.let { hx ->
            val t = g.t(hx.coerceIn(g.left, g.right)).coerceAtMost(now)
            val r = CurveModel.nearestReading(plot.readings, t, now)
            val xx = g.x(r?.t ?: t)
            drawLine(c.text2, Offset(xx, g.top), Offset(xx, g.bottom), hair)
            val near = 12.dp.toPx()
            val marks = listOfNotNull(
                plot.boluses.filter { kotlin.math.abs(g.x(it.t) - xx) <= near }.minByOrNull { kotlin.math.abs(g.x(it.t) - xx) }
                    ?.let { f.bolus(it.amount) + "\u00A0" + unitU },
                plot.carbs.filter { kotlin.math.abs(g.x(it.t) - xx) <= near }.minByOrNull { kotlin.math.abs(g.x(it.t) - xx) }
                    ?.let { f.grams(it.amount) + "\u00A0" + unitG }
            )
            val text = (listOf(if (r != null) "${f.time(r.t)} · ${f.glucose(r.mgdl, plot.mmol)}" else f.time(t)) + marks).joinToString(" · ")
            r?.let { drawCircle(c.text, 4.dp.toPx(), Offset(xx, g.y(it.mgdl).coerceIn(g.top, g.bottom))) }
            val label = tm.measure(text, TextStyle(color = c.text, fontSize = CalmType.BODY, fontWeight = FontWeight.SemiBold))
            // inside the plot
            val lx = (xx - label.size.width / 2f).clampTo(g.left + 6.dp.toPx(), g.right + CurveMetrics.RIGHT_INSET.toPx() - label.size.width - 6.dp.toPx())
            drawRect(c.surface, Offset(lx - 6.dp.toPx(), g.top), Size(label.size.width + 12.dp.toPx(), label.size.height + 4.dp.toPx()))
            drawText(label, topLeft = Offset(lx, g.top + 2.dp.toPx()))
        }
    }
}

private fun DrawScope.drawPlot(tm: TextMeasurer, p: Plot, f: CalmFormat) {
    if (size.width < MIN_PLOT_WIDTH.toPx()) return
    val c = p.colors
    val g = Geo(size.width, size.height, this, p)
    val labelStyle = TextStyle(color = c.text2, fontSize = CalmType.CAPTION, fontWeight = FontWeight.Medium)
    val hair = 1.dp.toPx()

    // the 10 line (C15) and the 3,9 line; no hour lines, no tier lines. The design's band ([CurveBand]): Family's fading
    // hairlines, Halo's lane, Glass's tinted band, Orbit's lines edge to edge. The low marks are the same in all four.
    val yHigh = g.y(CurveModel.BAND_HIGH_MGDL)
    val yLow = g.y(CurveModel.BAND_LOW_MGDL)
    fun faded(color: Color, from: Float = g.lineLeft, to: Float = g.lineRight) = Brush.horizontalGradient(
        0f to Color.Transparent, CurveMetrics.LINE_FADE to color, 1f - CurveMetrics.LINE_FADE to color, 1f to Color.Transparent,
        startX = from, endX = to
    )
    // C10: in a low the low zone is tinted from 3,9 down to the floor (decorative), and nothing in calm
    if (p.low) drawRect(c.lowTint, Offset(g.left, yLow), Size(g.right - g.left, g.bottom - yLow))
    drawBand(p, g, yHigh, yLow, ::faded)
    // D R2.2 #10: in a low the 3,9 line is the visible vermilion dashed line, whole (a safety line, never faded), in every design
    if (p.low) drawLine(
        c.red.copy(alpha = CurveMetrics.LOW_LINE_ALPHA), Offset(g.lineLeft, yLow), Offset(g.lineRight, yLow), CurveMetrics.LOW_LINE.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(CurveMetrics.LOW_LINE_DASH.toPx(), CurveMetrics.LOW_LINE_GAP.toPx()))
    )
    // C10: in a low the 3,0 line (dotted, fainter) and both labels at the left, in grey (text2), never red (C15)
    if (p.low) {
        val y30 = g.y(CurveModel.URGENT_LOW_LINE_MGDL)
        drawLine(
            c.red.copy(alpha = CurveMetrics.URGENT_LINE_ALPHA), Offset(g.left, y30), Offset(g.right, y30), hair, cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.5f, CurveMetrics.URGENT_LINE_GAP.toPx()))
        )
        val l39 = tm.measure(f.axis(CurveModel.BAND_LOW_MGDL, p.mmol), labelStyle)
        val c39 = (yLow - l39.size.height / 2f - 1.dp.toPx()).coerceAtLeast(g.top + l39.size.height / 2f)
        drawText(l39, topLeft = Offset(g.left, c39 - l39.size.height / 2f))
        // "3,0" with its decimal (C10), not the axis format that drops a ",0"; left out where it would touch the 3,9 label
        val l30 = tm.measure(f.glucose(CurveModel.URGENT_LOW_LINE_MGDL, p.mmol), labelStyle)
        CurveModel.gutterPlace(listOf(c39), y30 - l30.size.height / 2f - 1.dp.toPx(), l30.size.height.toFloat(), g.top, g.bottom - l30.size.height / 2f)?.let { cy ->
            drawText(l30, topLeft = Offset(g.left, cy - l30.size.height / 2f))
        }
    }

    // running temp target: a purple line from its start (or the left edge) to its end (or the right edge), a soft band
    // behind it for a range (C16; its value is in the facts). Display only, the TT AAPS has active.
    p.tt?.let { tt ->
        val x0 = g.x(maxOf(tt.start, p.from)).coerceIn(g.left, g.right)
        val x1 = g.x(minOf(tt.end ?: p.to, p.to)).coerceIn(g.left, g.right)
        if (x1 > x0) {
            val yTop = g.y(maxOf(tt.lowMgdl, tt.highMgdl))
            val yBottom = g.y(minOf(tt.lowMgdl, tt.highMgdl))
            if (yBottom - yTop > hair) drawRect(c.purple.copy(alpha = 0.16f), Offset(x0, yTop), Size(x1 - x0, yBottom - yTop))
            val yMid = g.y((tt.lowMgdl + tt.highMgdl) / 2.0)
            drawLine(c.purple, Offset(x0, yMid), Offset(x1, yMid), 1.5.dp.toPx(), cap = StrokeCap.Round)
        }
    }

    // readings, coloured by range (C14): red below 3,9, amber above 10, else the line colour; clipped at the top (C09)
    val last = p.readings.lastOrNull()
    val lineStroke = Stroke(width = p.frame.trace.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    // Orbit: a soft area under the trace, neutral (never a range hue, so a low is told by its red line and marks only)
    if (p.frame.area) drawArea(p, g)
    // redesign (the Glass sparkline): the in-range line fades in from the left, so the history sinks away; amber and red
    // stay whole (C14: an earlier low or high is never faded away)
    val inBrush = Brush.horizontalGradient(
        *Array(CurveMetrics.TRACE_FADE_STOPS.size) { k -> CurveMetrics.TRACE_FADE_STOPS[k] to c.line.copy(alpha = CurveMetrics.TRACE_FADE_ALPHAS[k]) },
        startX = g.left, endX = g.right
    )
    fun bandColor(b: LineBand) = when (b) {
        LineBand.LOW  -> c.red
        LineBand.HIGH -> c.amber
        LineBand.IN   -> c.line
    }
    fun bandBrush(b: LineBand): Brush = if (b == LineBand.IN) inBrush else SolidColor(bandColor(b))
    clipRect(g.left, g.top, g.right + CurveMetrics.RIGHT_INSET.toPx(), g.bottom + 4.dp.toPx()) {
        // the smoothed trace (CurveModel.trace), split at its own crossings of 3,9 and 10 (C14)
        p.trace.forEach { seg ->
            if (seg.size == 1) drawCircle(bandColor(CurveModel.band(seg[0].mgdl)), 1.6.dp.toPx(), Offset(g.x(seg[0].t), g.y(seg[0].mgdl)))
            else CurveModel.splitByBand(seg).forEach { (band, pts) ->
                drawPath(Path().apply {
                    moveTo(g.x(pts[0].t), g.y(pts[0].mgdl))
                    pts.drop(1).forEach { lineTo(g.x(it.t), g.y(it.mgdl)) }
                }, bandBrush(band), style = lineStroke)
            }
        }
        // C03: the AAPS forecast from its first point (the loop run's glucose), dotted, never in range colours
        if (p.forecast.size >= 2) {
            drawPath(Path().apply {
                moveTo(g.x(p.forecast[0].t), g.y(p.forecast[0].mgdl))
                p.forecast.drop(1).forEach { lineTo(g.x(it.t), g.y(it.mgdl)) }
            }, c.text2, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 5.dp.toPx()))))
        }
    }
    // C09: a reading above the top (none from a Libre at 2–28) is pinned to the top edge with its value
    p.readings.filter { it.mgdl > p.axisTop }.maxByOrNull { it.mgdl }?.let { r ->
        val l = tm.measure("▲ " + f.glucose(r.mgdl, p.mmol), labelStyle.copy(color = c.amber, fontWeight = FontWeight.SemiBold))
        drawText(l, topLeft = Offset((g.x(r.t) - l.size.width / 2f).clampTo(g.left, g.right - l.size.width), g.top))
    }

    // C13: the marks lane under the floor, without amounts (press and hold shows them). The ticks hang from the lane
    // top (5 dp); drops and diamonds are centred in the rest of the lane. Nothing is drawn under the settled caption.
    val captionEnd = p.caption?.let { g.left + tm.measure(it, TextStyle(fontSize = CalmType.CAPTION, fontWeight = FontWeight.Medium)).size.width + 8.dp.toPx() } ?: 0f
    val tickH = CurveMetrics.SMB_TICK_H.toPx()
    val laneMid = (g.laneTop + tickH + g.laneBottom) / 2f
    // SMB: discrete 1,5 × 5 dp ticks at 55 %; ticks closer than 3 dp merge into a run, drawn as a thin 1,5 dp line at
    // 50 % through the ticks' middle (review fix: after a meal 32 SMBs read as a quiet line, never a solid blue slab);
    // never labelled
    val tickW = CurveMetrics.SMB_TICK_W.toPx()
    CurveModel.mergeTicks(p.smbs.map { g.x(it.t) }.filter { it >= captionEnd }, CurveMetrics.SMB_MERGE.toPx()).forEach { (a, b) ->
        if (b - a < tickW) drawRect(c.blue.copy(alpha = CurveMetrics.SMB_TICK_ALPHA), Offset(a - tickW / 2f, g.laneTop), Size(tickW, tickH))
        else drawLine(
            c.blue.copy(alpha = CurveMetrics.SMB_RUN_ALPHA), Offset(a, g.laneTop + tickH / 2f), Offset(b, g.laneTop + tickH / 2f), tickW, cap = StrokeCap.Round
        )
    }
    val dropW = 7.dp.toPx()
    val diamond = 3.5.dp.toPx()
    // every glyph at its own time (C13: no shift); the diamond is hollow, so a drop under it stays visible
    val glyphX = CurveModel.laneLayout(
        p.boluses.map { CurveModel.LaneItem(x = g.x(it.t), half = dropW / 2f) } +
            p.carbs.map { CurveModel.LaneItem(x = g.x(it.t), half = diamond + 0.75.dp.toPx()) },
        width = g.right + CurveMetrics.RIGHT_INSET.toPx()
    )
    p.boluses.forEachIndexed { k, m ->
        val x = glyphX[k]
        if (x >= captionEnd) drawDrop(Offset(x, laneMid), dropW, c.blue, hollow = m == p.runningBolus)
    }
    p.carbs.forEachIndexed { k, _ ->
        val x = glyphX[p.boluses.size + k]
        if (x >= captionEnd) drawDiamond(Offset(x, laneMid), diamond, c.text2)
    }

    // now-dot on the newest reading: mint (lit) or neutral in range / amber / red, grey while no insulin flows or the
    // readings look flat, hollow when old. Redesign: parted from the line by a ring of the background; the soft halo
    // only while the number is lit
    if (last != null && last.mgdl <= p.axisTop) {
        val pt = Offset(g.x(last.t), g.y(last.mgdl))
        if (p.dotHollow) drawCircle(p.dot, CurveMetrics.DOT.toPx(), pt, style = Stroke(2.dp.toPx()))
        else when (p.frame.nowDot) {
            NowDot.DOT   -> {
                if (p.dotHalo) drawCircle(p.dot.copy(alpha = CurveMetrics.DOT_HALO_ALPHA), CurveMetrics.DOT_HALO.toPx(), pt)
                drawCircle(c.bg, CurveMetrics.DOT_RING.toPx(), pt)
                drawCircle(p.dot, CurveMetrics.DOT.toPx(), pt)
            }

            // Halo: the ring's knob (a white disc parted from the line, the value's colour at its centre)
            NowDot.KNOB  -> {
                drawCircle(c.bg, (CurveMetrics.KNOB + CurveMetrics.KNOB_RING).toPx(), pt)
                drawCircle(HaloInk.knob(c), CurveMetrics.KNOB.toPx(), pt)
                if (!c.dark) drawCircle(c.text.copy(alpha = 0.25f), CurveMetrics.KNOB.toPx() - 0.5.dp.toPx(), pt, style = Stroke(1.dp.toPx()))
                drawCircle(p.dot, CurveMetrics.KNOB_DOT.toPx(), pt)
            }

            // Orbit: the dot with a thin orbit ring around it
            NowDot.ORBIT -> {
                drawCircle(p.dot.copy(alpha = CurveMetrics.ORBIT_RING_ALPHA), CurveMetrics.ORBIT_RING.toPx(), pt, style = Stroke(1.dp.toPx()))
                drawCircle(c.bg, CurveMetrics.DOT_RING.toPx(), pt)
                drawCircle(p.dot, CurveMetrics.DOT.toPx(), pt)
            }
        }
    }
}

/**
 * The range 3,9–10 in the design's form ([CurveBand]); in a low only the vermilion 3,9 line sits at 3,9 (drawn by the
 * caller), so no band draws its own 3,9 edge then
 */
private fun DrawScope.drawBand(p: Plot, g: Geo, yHigh: Float, yLow: Float, faded: (Color, Float, Float) -> Brush) {
    val c = p.colors
    val hair = 1.dp.toPx()
    when (p.frame.band) {
        CurveBand.HAIRLINE    -> {
            drawLine(faded(c.bandEdge, g.lineLeft, g.lineRight), Offset(g.left, yHigh), Offset(g.right, yHigh), hair)
            // in calm a quiet dotted hairline
            if (!p.low) drawLine(
                faded(c.text3.copy(alpha = CurveMetrics.LOW_DOTS_ALPHA), g.lineLeft, g.lineRight), Offset(g.left, yLow), Offset(g.right, yLow), hair,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(CurveMetrics.LOW_DOT.toPx(), CurveMetrics.LOW_DOT_GAP.toPx()))
            )
            // the floor hairline: the time axis the marks hang from
            drawLine(faded(c.hair, g.lineLeft, g.lineRight), Offset(g.left, g.bottom), Offset(g.right, g.bottom), hair)
        }

        // Halo: the watch's band arc as a lane (moss while fresh and not low, track grey otherwise), fading in from the left
        CurveBand.LANE        -> {
            val tone = HaloInk.lane(c, quiet = p.low || p.quiet)
            val alpha = if (!c.dark) CurveMetrics.LANE_ALPHA_LIGHT else if (p.lit) CurveMetrics.LANE_ALPHA_LIT else CurveMetrics.LANE_ALPHA
            val full = tone.copy(alpha = alpha)
            val w = g.right - g.left
            if (w > 0f && yLow > yHigh) drawRoundRect(
                Brush.horizontalGradient(0f to full.copy(alpha = 0f), CurveMetrics.LANE_FADE to full, 1f to full, startX = g.left, endX = g.right),
                Offset(g.left, yHigh), Size(w, yLow - yHigh), androidx.compose.ui.geometry.CornerRadius(CurveMetrics.LANE_RADIUS.toPx())
            )
        }

        // Glass: the watch's sparkline band: a tint (mint while lit), a dashed 10 edge, a solid 3,9 edge
        // two glasses (1 Dec 2026): fill and edges fade in over the first 12 % (no hard wall at the left, the right end crisp)
        CurveBand.TINT        -> {
            val ink = if (c.dark) Color.White else c.text
            val fill = if (p.lit && !p.low) c.mint.copy(alpha = CurveMetrics.TINT_LIT) else ink.copy(alpha = CurveMetrics.TINT_UNLIT)
            fun fadeIn(col: Color) = Brush.horizontalGradient(0f to col.copy(alpha = 0f), CurveMetrics.LANE_FADE to col, 1f to col, startX = g.left, endX = g.right)
            if (yLow > yHigh && g.right > g.left) drawRect(fadeIn(fill), Offset(g.left, yHigh), Size(g.right - g.left, yLow - yHigh))
            drawLine(
                fadeIn(ink.copy(alpha = CurveMetrics.TINT_HIGH_EDGE)), Offset(g.left, yHigh), Offset(g.right, yHigh), hair,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            )
            if (!p.low) drawLine(fadeIn(ink.copy(alpha = CurveMetrics.TINT_LOW_EDGE)), Offset(g.left, yLow), Offset(g.right, yLow), hair)
        }

        // Orbit: the 10 and 3,9 lines edge to edge, fading at the screen's edges
        CurveBand.BLEED_LINES -> {
            val ink = if (c.dark) Color.White else c.text
            drawLine(faded(ink.copy(alpha = CurveMetrics.BLEED_HIGH), g.lineLeft, g.lineRight), Offset(g.lineLeft, yHigh), Offset(g.lineRight, yHigh), hair)
            if (!p.low) drawLine(faded(ink.copy(alpha = CurveMetrics.BLEED_LOW), g.lineLeft, g.lineRight), Offset(g.lineLeft, yLow), Offset(g.lineRight, yLow), hair)
        }
    }
}

/** Orbit: the area under the trace, the line's ink from [CurveMetrics.AREA_ALPHA] to 0 at the floor, reaching the screen's left edge */
private fun DrawScope.drawArea(p: Plot, g: Geo) {
    val pts = p.trace.flatten()
    if (pts.size < 2) return
    val ink = if (p.colors.dark) p.colors.line else p.colors.text
    val top = pts.minOf { g.y(it.mgdl) }.coerceAtLeast(g.top)
    val path = Path().apply {
        moveTo(g.lineLeft, g.bottom)
        lineTo(g.lineLeft, g.y(pts[0].mgdl).coerceAtLeast(g.top))
        pts.forEach { lineTo(g.x(it.t), g.y(it.mgdl).coerceAtLeast(g.top)) }
        lineTo(g.x(pts.last().t), g.bottom)
        close()
    }
    drawPath(path, Brush.verticalGradient(0f to ink.copy(alpha = CurveMetrics.AREA_ALPHA), 1f to ink.copy(alpha = 0f), startY = top, endY = g.bottom))
}

/** The carbs mark: a hollow diamond (redesign; a circle beside a drop read as the Target icon) */
internal fun DrawScope.drawDiamond(center: Offset, r: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        lineTo(center.x + r, center.y)
        lineTo(center.x, center.y + r)
        lineTo(center.x - r, center.y)
        close()
    }
    drawPath(path, color, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))
}

private fun DrawScope.drawDrop(center: Offset, w: Float, color: Color, hollow: Boolean = false) {
    val r = w / 2f
    val path = Path().apply {
        moveTo(center.x, center.y - r * 1.5f)
        lineTo(center.x + r * 0.95f, center.y + r * 0.1f)
        lineTo(center.x - r * 0.95f, center.y + r * 0.1f)
        close()
    }
    if (hollow) {
        val stroke = Stroke(1.5.dp.toPx())
        drawCircle(color, r, Offset(center.x, center.y + r * 0.35f), style = stroke)
        drawPath(path, color, style = stroke)
    } else {
        drawCircle(color, r, Offset(center.x, center.y + r * 0.35f))
        drawPath(path, color)
    }
}

private val MIN_PLOT_WIDTH = 120.dp

/** coerceIn that never throws: an empty range gives [lo] */
private fun Float.clampTo(lo: Float, hi: Float): Float = if (hi < lo) lo else coerceIn(lo, hi)
