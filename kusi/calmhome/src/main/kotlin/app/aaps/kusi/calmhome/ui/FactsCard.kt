package app.aaps.kusi.calmhome.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.Facts
import app.aaps.kusi.calmhome.model.FactsReveal
import kotlin.math.roundToInt

/**
 * The room rule of a facts card (FINAL_SPEC §3.4, pure): the first level whose card keeps its top at least [margin] under
 * every protected element above it (row 1, the URGENT banner, the hero, the loop line; in Orbit the number block and the
 * card's own disc) that shares its columns. Levels 0–2 are the column card (full, then fewer lines), 3–4 the wide panel
 * (two lines, then one); 5 = no room: the card does not open, its pill blinks. At levels 0–2 the card leaves the
 * curve's now-dot (with its 14 dp) free when another level of 0–2 that fits would do so; from level 3 on it may cover it.
 */
internal object FactsRoom {

    /** The pill blinks, no card */
    const val NO_ROOM = 5

    /**
     * @param heights the card's height at the levels 0–4, px; null = that level has nothing to show
     * @param bottom the card's bottom edge (the pill's bottom, or the caret's tip above a row), px
     * @param column the card's x range at the levels 0–2 (its column), [panel] at 3–4 (the 344 dp panel)
     * @param panelBottom the panel's bottom edge (above the pill row), px
     * @param protected the protected elements' boxes
     * @param nowDot the now-dot with its 14 dp, null = none
     */
    fun level(
        heights: List<Float?>,
        bottom: Float,
        column: ClosedFloatingPointRange<Float>,
        panel: ClosedFloatingPointRange<Float>,
        panelBottom: Float,
        protected: List<Rect>,
        margin: Float,
        nowDot: Rect? = null,
        top: Float = 0f
    ): Int {
        fun box(level: Int): Rect? {
            val h = heights.getOrNull(level) ?: return null
            val x = if (level <= 2) column else panel
            val b = if (level <= 2) bottom else panelBottom
            return Rect(x.start, b - h, x.endInclusive, b)
        }
        fun fits(level: Int): Boolean {
            val r = box(level) ?: return false
            if (r.top < top) return false
            return protected.none { p ->
                val sharesColumns = p.left < r.right && p.right > r.left
                sharesColumns && p.top < r.bottom && r.top < p.bottom + margin
            }
        }
        val fitting = (0..4).filter { fits(it) }
        val first = fitting.firstOrNull() ?: return NO_ROOM
        if (nowDot == null || first > 2 || !box(first)!!.overlaps(nowDot)) return first
        return fitting.firstOrNull { it <= 2 && !box(it)!!.overlaps(nowDot) } ?: first
    }
}

/** The card's look and layout constants (§3.2) */
internal object FactsCardMetrics {

    /** The column card's radius at the top (the pill's at the bottom); the floating card and the panel: all round */
    val RADIUS: Dp = 16.dp
    val PAD_TOP: Dp = 12.dp
    val PAD_SIDE: Dp = 14.dp
    val BLOCK_GAP: Dp = 8.dp

    /** The rule's margins above and under it */
    val RULE_MARGIN: Dp = 8.dp

    /** The caret of a card that floats above a row, pointing down at its pill */
    val CARET: Dp = 8.dp

    /** The wide panel (T's graft): 344 dp, two lines, 12 dp above and under them */
    val PANEL_WIDTH: Dp = 344.dp
    val PANEL_PAD_V: Dp = 12.dp

    /** The one-line panel (level 4): 8 dp above and under its line (Orbit's open loop at DE 1,3 / 745 had 41 dp) */
    val PANEL_PAD_V_ONE: Dp = 8.dp

    /** The card's top stays this far under the lowest protected element above it */
    val MARGIN: Dp = 8.dp

    /** The now-dot with this much around it is left free at the levels 0–2 */
    val NOW_DOT_CLEAR: Dp = 14.dp
}

/** Which card: the IOB card, the TT card, the modified profile's card */
internal enum class CardKind { IOB, TT, PROFILE }

internal fun cardKind(reveal: FactsReveal, facts: Facts): CardKind? = when (reveal) {
    FactsReveal.IOB    -> CardKind.IOB
    FactsReveal.TARGET -> when {
        facts.tt != null          -> CardKind.TT
        facts.profileText != null -> CardKind.PROFILE
        else                      -> null
    }
    FactsReveal.NONE   -> null
}

/**
 * The facts cards over the screen (§3): drawn in the screen's root box above everything below row 1, so nothing in the
 * layout moves. The open card grows upward from its pill (180 ms, EaseOutCubic; folds in 150 ms), or floats above the
 * context row (or the Undo strip) with a caret when one sits between its pill and the middle; in Orbit, above its own
 * lit disc when it has no room beside it. Its level comes from the room rule ([FactsRoom]) with the protected boxes of
 * [bounds]; level 5: [onNoRoom] (the pill blinks, no card).
 * A tap on the card folds it ([onCardTap]); any touch on it restarts the auto-fold ([onTouch]); its touches never reach
 * the curve under it. TalkBack does not read it (the pill's words say it all): `clearAndSetSemantics`.
 *
 * [origin]: the root box's place in the compose root (the bounds are in root coordinates). [row]: a context row or the
 * Undo strip sits between the pills and the middle.
 */
@Composable
internal fun FactsCardOverlay(
    reveal: FactsReveal,
    facts: Facts,
    now: Long,
    mmol: Boolean,
    style: FactsStyle,
    chips: ControlStyle,
    bounds: FactsBounds,
    origin: Offset,
    row: Boolean,
    protectedKeys: List<String>,
    onCardTap: () -> Unit,
    onTouch: () -> Unit,
    onNoRoom: (FactsReveal) -> Unit,
    /**
     * Orbit: the open card's own disc. Protected (review 1610, FINAL_SPEC §3.4); when the card has no room beside it, it
     * floats above the disc with its caret on it instead of covering it
     */
    softKeys: List<String> = emptyList()
) {
    for (r in listOf(FactsReveal.IOB, FactsReveal.TARGET)) key(r) {
        val visible = remember { MutableTransitionState(false) }
        val kind = cardKind(r, facts)
        visible.targetState = reveal == r && kind != null
        // keep the last kind while it folds
        var shownKind by remember { mutableStateOf(kind) }
        if (kind != null) shownKind = kind
        val k = shownKind
        if (k != null && (visible.currentState || visible.targetState)) {
            CardHost(r, k, visible, facts, now, mmol, style, chips, bounds, origin, row, protectedKeys, softKeys, onCardTap, onTouch, onNoRoom)
        }
    }
}

@Composable
private fun CardHost(
    reveal: FactsReveal,
    kind: CardKind,
    visible: MutableTransitionState<Boolean>,
    facts: Facts,
    now: Long,
    mmol: Boolean,
    style: FactsStyle,
    chips: ControlStyle,
    bounds: FactsBounds,
    origin: Offset,
    row: Boolean,
    protectedKeys: List<String>,
    softKeys: List<String>,
    onCardTap: () -> Unit,
    onTouch: () -> Unit,
    onNoRoom: (FactsReveal) -> Unit
) {
    val d = LocalDensity.current
    val motion = rememberCalmMotion()
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val key = pillKey(reveal)
    val pill = bounds[key]?.translate(-origin.x, -origin.y)
    val zone = bounds[FactsBounds.zone(key)]?.translate(-origin.x, -origin.y)
    val rowBox = bounds[FactsBounds.ROW]?.translate(-origin.x, -origin.y)
    if (pill == null || zone == null) return
    val protected = protectedKeys.mapNotNull { bounds[it]?.translate(-origin.x, -origin.y) }
    val soft = softKeys.mapNotNull { bounds[it]?.translate(-origin.x, -origin.y) }
    val dot = bounds.nowDot?.let { (it - origin) }?.let { p ->
        val r = with(d) { (CurveMetrics.DOT + FactsCardMetrics.NOW_DOT_CLEAR).toPx() }
        Rect(p.x - r, p.y - r, p.x + r, p.y + r)
    }
    var noRoom by remember { mutableStateOf(false) }
    LaunchedEffect(noRoom) { if (noRoom) onNoRoom(reveal) }
    val iobContent = if (kind == CardKind.IOB) iobPill(facts, now, style == FactsStyle.FOOT, c, f) else null
    val targetContent = if (kind != CardKind.IOB) targetPill(facts, now, mmol, style == FactsStyle.FOOT, c, f) else null
    val pillContent = iobContent ?: targetContent
    val accent = pillAccent(if (kind == CardKind.IOB) PillAccent.IOB else PillAccent.VIOLET, c)
    // the target pill sits on the end column's outer edge ([pillAlignment]); the card's own pill keeps its icon and text there
    val end = reveal == FactsReveal.TARGET
    val floating = row && rowBox != null && rowBox.bottom <= pill.top + 1f
    // the column card's title: a word wider than the column (a scene's long name at DE 1,3) would break inside it; the
    // card then takes the wide panel (§3.4: the TT source is never cut)
    val tm = rememberTextMeasurer()
    val title = when (kind) {
        CardKind.TT      -> facts.tt?.let { ttTitle(it) }
        CardKind.PROFILE -> facts.profileText?.let { f.keepUnits(it) }
        CardKind.IOB     -> null
    }
    val titleStyle = if (kind == CardKind.TT) CardType.title.copy(fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE) else CardType.title.copy(fontWeight = FontWeight.Normal)
    // review 1610 (DE 1,3): the IOB card's caption row ("LAST BOLUS" and its clock) and the amount line as the column
    // card draws them; when the caption row wraps or a part of the amount line wraps inside the column, the card takes
    // the wide panel instead of a tower of broken lines
    val bolus = facts.lastBolus?.takeIf { kind == CardKind.IOB && facts.bolusRunningTotal == null && facts.bolusUnconfirmed == null }
    val bolusCaption = stringResource(R.string.kusi_calm_strip_last_bolus).uppercase()
    val bolusClock = bolus?.let { f.time(it.at) }
    val bolusLine = bolus?.let { bolusValueLine(stringResource(R.string.kusi_calm_facts_card_bolus), f.bolus(it.amount), agoText(it.at, now), c, split = true) }
    val tag = if (kind == CardKind.IOB) CalmTags.FACTS_CARD_IOB else CalmTags.FACTS_CARD_TARGET
    SubcomposeLayout { cs ->
        val columnW = zone.width.roundToInt()
        val panelW = minOf(FactsCardMetrics.PANEL_WIDTH.roundToPx(), cs.maxWidth - (CalmSize.GUTTER * 2).roundToPx())
        val panelX = (cs.maxWidth - panelW) / 2f
        val caret = FactsCardMetrics.CARET.toPx()
        val caretPx = FactsCardMetrics.CARET.roundToPx()
        val margin = FactsCardMetrics.MARGIN.toPx()
        val bottom = if (floating) rowBox.top - caret else pill.bottom
        val panelBottom = (if (floating) rowBox.top else pill.top) - caret
        val inner = columnW - (FactsCardMetrics.PAD_SIDE * 2).roundToPx()
        val wordFits = title == null || title.split(' ', '\n').all { w ->
            w.isEmpty() || tm.measure(w, titleStyle, maxLines = 1, softWrap = false, density = this).size.width <= inner
        }
        val bolusFits = bolus == null || run {
            val caption = tm.measure(bolusCaption, CardType.caption, maxLines = 1, softWrap = false, density = this).size.width +
                tm.measure(bolusClock.orEmpty(), CardType.caption.copy(letterSpacing = 0.sp), maxLines = 1, softWrap = false, density = this).size.width
            val nl = bolusLine?.text?.indexOf('\n') ?: -1
            val parts = when {
                bolusLine == null -> emptyList()
                nl < 0            -> listOf(bolusLine)
                else              -> listOf(bolusLine.subSequence(0, nl), bolusLine.subSequence(nl + 1, bolusLine.length))
            }
            caption <= inner && parts.all { part ->
                tm.measure(part, CardType.body.copy(lineHeight = CalmType.VALUE_LINE), maxLines = 1, softWrap = false, density = this).size.width <= inner
            }
        }
        val columnFits = wordFits && bolusFits
        // the card's height at each level, px, as a column card that grows from its pill or as a floating one
        fun heightsFor(float: Boolean, slot: String) = (0..4).map { level ->
            if (!available(kind, level, facts) || (level <= 2 && !columnFits)) null
            else {
                val w = if (level <= 2) columnW else panelW
                // measured only, never placed; out of TalkBack's and the tests' tree
                subcompose("$slot$level") { Box(Modifier.clearAndSetSemantics { }) { CardContent(kind, level, facts, now, mmol, accent, pillContent, style, chips, float, end) } }
                    .first().measure(Constraints(minWidth = w, maxWidth = w)).height.toFloat()
            }
        }
        var heights = heightsFor(floating, "m")
        val all = protected + soft
        var level = FactsRoom.level(heights, bottom, zone.left..zone.right, panelX..(panelX + panelW), panelBottom, all, margin, dot)
        // Orbit (review 1610): the open card's own disc is protected (§3.4). When the card has no room beside it, it
        // floats above the disc, its caret on the lit disc; the checked box is the whole card with its caret
        val disc = soft.firstOrNull()
        var onDisc = false
        if (level == FactsRoom.NO_ROOM && disc != null) {
            val tip = disc.top - margin
            val floatHeights = if (floating) heights else heightsFor(true, "f")
            val withCaret = floatHeights.map { h -> h?.plus(caretPx) }
            level = FactsRoom.level(withCaret, tip, zone.left..zone.right, panelX..(panelX + panelW), tip, all, margin, dot)
            onDisc = level != FactsRoom.NO_ROOM
            if (onDisc) heights = floatHeights
        }
        // the last resort, only where neither fits (Orbit's compact disc row right under the number, as in a pod fault
        // under its banner at DE 1,3 / 745 dp): the card covers its own disc rather than not opening (the pill above
        // Insulin shows the same IOB; in a pod fault Insulin is locked, so the card is the only place for the last bolus)
        if (level == FactsRoom.NO_ROOM && disc != null) {
            level = FactsRoom.level(heights, bottom, zone.left..zone.right, panelX..(panelX + panelW), panelBottom, protected, margin, dot)
        }
        if (level == FactsRoom.NO_ROOM) {
            if (visible.targetState) noRoom = true
            return@SubcomposeLayout layout(cs.maxWidth, cs.maxHeight) {}
        }
        noRoom = false
        val w = if (level <= 2) columnW else panelW
        val x = if (level <= 2) zone.left else panelX
        val float = floating || level >= 3 || onDisc
        val b = when {
            onDisc     -> disc!!.top - margin
            level <= 2 -> bottom
            else       -> panelBottom
        }
        // the caret points at its pill (pill columns, 2 Dec 2026: a pill sits on its column's outer edge, not at its
        // centre, so the column's centre can miss a short pill)
        val caretAt = if (onDisc) disc!!.center.x else pill.center.x
        // review 1610 F3: the card is measured at its full size in a box of that size, and grows inside it; the box's
        // size never changes while it grows or folds, so this layout is not measured again on every frame
        val fullH = (heights[level] ?: 0f).roundToInt() + if (float) caretPx else 0
        val card = subcompose("card") {
            Box(Modifier.wrapContentHeight(Alignment.Bottom, unbounded = true), contentAlignment = Alignment.BottomStart, propagateMinConstraints = true) {
                AnimatedVisibility(
                    visibleState = visible,
                    enter = if (float) fadeIn(motion.tween(CalmMotion.GROW_MS, CalmMotion.EASE_OUT_CUBIC)) +
                        slideInVertically(motion.tween(CalmMotion.GROW_MS, CalmMotion.EASE_OUT_CUBIC)) { (8 * density).roundToInt() }
                    else expandVertically(motion.tween(CalmMotion.GROW_MS, CalmMotion.EASE_OUT_CUBIC), expandFrom = Alignment.Bottom) +
                        fadeIn(motion.tween(CalmMotion.TINT_MS, delay = CalmMotion.CONTENT_DELAY_MS)),
                    exit = if (float) fadeOut(motion.tween(CalmMotion.FOLD_MS, CalmMotion.EASE_IN_CUBIC)) +
                        slideOutVertically(motion.tween(CalmMotion.FOLD_MS, CalmMotion.EASE_IN_CUBIC)) { (8 * density).roundToInt() }
                    else shrinkVertically(motion.tween(CalmMotion.FOLD_MS, CalmMotion.EASE_IN_CUBIC), shrinkTowards = Alignment.Bottom) +
                        fadeOut(motion.tween(CalmMotion.CONTENT_OUT_MS))
                ) {
                    CardFrame(
                        accent = accent, style = style, float = float, caretX = (caretAt - x),
                        modifier = Modifier
                            .pointerInput(Unit) {
                                // its own touches: a tap folds it, any touch restarts the timer; nothing reaches the curve
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    onTouch()
                                    var moved = false
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                        ch.consume()
                                        if (!ch.pressed) {
                                            if (!moved) onCardTap()
                                            break
                                        }
                                    }
                                }
                            }
                            .onGloballyPositioned { bounds.setCard(cardKey(reveal), it.boundsInRoot()) }
                            .testTag(tag)
                            // the level and the caret's place, for the tests only (no TalkBack property)
                            .semantics {
                                factsCardLevel = level
                                if (float) factsCardCaret = caretAt - x
                            }
                            // the pill's words say it all: the card is not read twice (§7)
                            .clearAndSetSemantics { }
                    ) { CardContent(kind, level, facts, now, mmol, accent, pillContent, style, chips, floating || onDisc, end) }
                }
            }
        }.map { it.measure(Constraints(minWidth = w, maxWidth = w, minHeight = fullH, maxHeight = fullH)) }
        layout(cs.maxWidth, cs.maxHeight) {
            card.forEach { p -> p.place(IntOffset(x.roundToInt(), (b - p.height).roundToInt())) }
        }
    }
}

/** The open card's room-rule level (tests read it: the fit over all fixtures prints it) */
internal val FactsCardLevelKey = SemanticsPropertyKey<Int>("FactsCardLevel")
internal var SemanticsPropertyReceiver.factsCardLevel by FactsCardLevelKey

/** A floating card's caret: its x from the card's left edge, px, before the frame keeps it off the corners (tests only) */
internal val FactsCardCaretKey = SemanticsPropertyKey<Float>("FactsCardCaret")
internal var SemanticsPropertyReceiver.factsCardCaret by FactsCardCaretKey

/** The bounds key of the open card of [reveal] (the root's pointer watch leaves touches on it alone) */
internal fun cardKey(reveal: FactsReveal): String = "card_" + reveal.name.lowercase()

/** Whether [kind] has anything to show at [level] (the "never dropped" lines: §3.4) */
private fun available(kind: CardKind, level: Int, facts: Facts): Boolean = when {
    // line 1 only would drop the carbs trace (never dropped): no level 4 then
    kind == CardKind.IOB && level == 4 -> facts.carbsTrace == null
    else                               -> true
}

/**
 * The card's frame (§3.2): the design's card base with the lit tint as a gradient (13 → 7 %), a 55 % accent rim and a
 * 4 dp ring of the background, a soft shadow; the column card's bottom corners are the pill's, a floating card (and the
 * panel) is round all round with an [FactsCardMetrics.CARET] caret at [caretX] pointing down.
 */
@Composable
private fun CardFrame(accent: Color, style: FactsStyle, float: Boolean, caretX: Float, modifier: Modifier, content: @Composable () -> Unit) {
    val c = LocalCalmColors.current
    val d = LocalDensity.current
    val pillH = with(d) { FactsZone.pillHeight(d).toPx() }
    val base = when {
        !c.dark                     -> c.surface
        style == FactsStyle.CARD    -> Color(0xF0161A26)
        style == FactsStyle.FOOT    -> Color(0xFF0C0F18)
        else                        -> Color(0xFF12151B)
    }
    Box(
        modifier
            .padding(bottom = if (float) FactsCardMetrics.CARET else 0.dp)
            .drawBehind {
                val top = FactsCardMetrics.RADIUS.toPx()
                val bottomR = if (float) top else pillH / 2f
                val path = roundRect(Size(size.width, size.height), top, bottomR)
                val ring = 4.dp.toPx()
                // the 4 dp ring of the background and the soft shadow under it
                drawPath(path, Color.Black.copy(alpha = if (c.dark) 0.35f else 0.12f), style = Stroke(ring * 2 + 8.dp.toPx() * 0.25f))
                drawPath(path, c.bg, style = Stroke(ring * 2))
                drawPath(path, base)
                drawPath(path, Brush.verticalGradient(listOf(accent.copy(alpha = 0.13f), accent.copy(alpha = 0.07f))))
                drawPath(path, accent.copy(alpha = 0.55f), style = Stroke(1.dp.toPx()))
                if (float) {
                    val cx = caretX.coerceIn(top + 8.dp.toPx(), size.width - top - 8.dp.toPx())
                    val h = FactsCardMetrics.CARET.toPx()
                    val caret = Path().apply {
                        moveTo(cx - h, size.height - 0.5f)
                        lineTo(cx, size.height + h)
                        lineTo(cx + h, size.height - 0.5f)
                        close()
                    }
                    drawPath(caret, base)
                    drawPath(caret, accent.copy(alpha = 0.07f))
                    drawLine(accent.copy(alpha = 0.55f), Offset(cx - h, size.height), Offset(cx, size.height + h), 1.dp.toPx())
                    drawLine(accent.copy(alpha = 0.55f), Offset(cx, size.height + h), Offset(cx + h, size.height), 1.dp.toPx())
                }
            }
    ) { content() }
}

/** A rounded rect with [top] corners at the top and [bottom] at the bottom */
private fun roundRect(size: Size, top: Float, bottom: Float): Path = Path().apply {
    addRoundRect(
        androidx.compose.ui.geometry.RoundRect(
            0f, 0f, size.width, size.height,
            topLeftCornerRadius = CornerRadius(top), topRightCornerRadius = CornerRadius(top),
            bottomRightCornerRadius = CornerRadius(bottom), bottomLeftCornerRadius = CornerRadius(bottom)
        )
    )
}

/**
 * What a card says at a level (§3.3, §3.4). Levels 0–2: the column card; when it does not float its bottom row is the
 * lit pill with the fold chevron. Levels 3–4: the wide panel, two lines (3) or one (4).
 */
@Composable
private fun CardContent(
    kind: CardKind,
    level: Int,
    facts: Facts,
    now: Long,
    mmol: Boolean,
    accent: Color,
    pill: PillContent?,
    style: FactsStyle,
    chips: ControlStyle,
    floating: Boolean,
    end: Boolean
) {
    if (level >= 3) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = FactsCardMetrics.PAD_SIDE, vertical = if (level == 4) FactsCardMetrics.PANEL_PAD_V_ONE else FactsCardMetrics.PANEL_PAD_V)
        ) {
            panelLines(kind, facts, now, mmol, one = level == 4).take(if (level == 3) 2 else 1).forEach { line ->
                Text(line, style = CardType.body, color = LocalCalmColors.current.text, maxLines = 3)
            }
        }
        return
    }
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = FactsCardMetrics.PAD_SIDE, end = FactsCardMetrics.PAD_SIDE, top = FactsCardMetrics.PAD_TOP, bottom = FactsCardMetrics.BLOCK_GAP),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            when (kind) {
                CardKind.IOB     -> IobCardLines(level, facts, now)
                CardKind.TT      -> TtCardLines(level, facts, now, mmol)
                CardKind.PROFILE -> ProfileCardLines(level, facts)
            }
        }
        // [end]: the end column's pill keeps its icon and text on the column's outer edge, the chevron on the inner one
        if (!floating && pill != null) Pill(pill, style, chips, lit = true, fill = true, chevron = true, end = end)
    }
}

/** The card's type (§3.2): CAPTION 11/14 in caps, VALUE 20/24, TITLE 15/20, BODY 13/18; all of it scales with the font */
private object CardType {

    val caption = androidx.compose.ui.text.TextStyle(fontSize = CalmType.CAPTION, lineHeight = CalmType.CAPTION_LINE, fontWeight = FontWeight.Medium, letterSpacing = 0.04.em)
    val title = androidx.compose.ui.text.TextStyle(fontSize = CalmType.TITLE, lineHeight = CalmType.TITLE_LINE, fontWeight = FontWeight.SemiBold)
    val body = androidx.compose.ui.text.TextStyle(fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE)
}

@Composable
private fun Caption(text: String, end: String? = null) {
    val c = LocalCalmColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // two lines at most: "LETZTER / BOLUS" beside the clock at DE 1,3 (wraps at the word, never cut)
        Text(text.uppercase(), style = CardType.caption, color = c.text2, maxLines = 2, modifier = Modifier.weight(1f))
        if (end != null) Text(end, style = CardType.caption.copy(letterSpacing = 0.sp), color = c.text3, maxLines = 1)
    }
}

@Composable
private fun Rule() {
    val c = LocalCalmColors.current
    Spacer(Modifier.height(FactsCardMetrics.RULE_MARGIN - 2.dp))
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .drawBehind { drawRect((if (c.dark) Color.White else c.text).copy(alpha = 0.08f)) }
    )
    Spacer(Modifier.height(FactsCardMetrics.RULE_MARGIN - 2.dp))
}

@Composable
private fun Body(text: String, color: Color? = null, lines: Int = 3, bold: Boolean = false) {
    val c = LocalCalmColors.current
    Text(text, style = if (bold) CardType.body.copy(fontWeight = FontWeight.SemiBold) else CardType.body, color = color ?: c.text2, maxLines = lines)
}

/** A label left, its value right ("Bolus 0,90 U") */
@Composable
private fun Split(label: String, value: String) {
    val c = LocalCalmColors.current
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = CardType.body, color = c.text2, modifier = Modifier.weight(1f), maxLines = 1)
        Text(value, style = CardType.body.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = CalmType.TABULAR), color = c.text, maxLines = 1, textAlign = TextAlign.End)
    }
}

/** The IOB card (§3.3): LAST BOLUS · 13:50, the amount and its age, the split, active carbs, the carbs trace */
@Composable
private fun IobCardLines(level: Int, facts: Facts, now: Long) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val unitU = stringResource(R.string.kusi_calm_unit_u)
    val bolus = facts.lastBolus
    when {
        // MF5 and a running bolus: what the rows say, never the earlier bolus as if nothing had happened
        facts.bolusRunningTotal != null -> Body(
            stringResource(if (facts.bolusStarting) R.string.kusi_calm_bolus_starting_fact else R.string.kusi_calm_bolus_running, f.insulin(facts.bolusRunningTotal)), c.blue
        )
        facts.bolusUnconfirmed != null  -> Body(stringResource(R.string.kusi_calm_last_bolus_unconfirmed, f.insulin(facts.bolusUnconfirmed)), c.blue)
        bolus == null                   -> {
            if (level < 2) Caption(stringResource(R.string.kusi_calm_strip_last_bolus))
            Body(stringResource(R.string.kusi_calm_facts_card_no_bolus), c.text)
        }
        level < 2                       -> {
            Caption(stringResource(R.string.kusi_calm_strip_last_bolus), f.time(bolus.at))
            val ago = agoText(bolus.at, now)
            // "1,0 U · 42 min ago": the amount at the value size, the rest in text2 (the template unformatted)
            val t = stringResource(R.string.kusi_calm_facts_card_bolus)
            val amount = f.bolus(bolus.amount)
            FitLine(bolusValueLine(t, amount, ago, c, split = false), bolusValueLine(t, amount, ago, c, split = true), CardType.body.copy(lineHeight = CalmType.VALUE_LINE), c.text2)
        }
        else                            -> SepText(stringResource(R.string.kusi_calm_facts_card_bolus_line, f.bolus(bolus.amount), agoText(bolus.at, now), f.time(bolus.at)), CardType.body, c.text)
    }
    val split = facts.iobBolus != null && facts.iobBasal != null && level == 0
    val cob = facts.cob?.takeIf { level < 2 }
    if (split || cob != null || facts.carbsTrace != null) {
        if (level < 2) Rule() else Spacer(Modifier.height(4.dp))
    }
    if (split) {
        Split(stringResource(R.string.kusi_calm_facts_card_bolus_part), f.insulin(facts.iobBolus) + " " + unitU)
        Split(stringResource(R.string.kusi_calm_facts_card_basal_part), f.insulin(facts.iobBasal) + " " + unitU)
    }
    cob?.let { Body(stringResource(R.string.kusi_calm_facts_card_cob, f.grams(it))) }
    facts.carbsTrace?.let { carbs ->
        SepText(stringResource(R.string.kusi_calm_carbs_trace, f.grams(carbs.grams), agoText(carbs.at, now)), CardType.body, c.text2)
    }
}

/**
 * "1,0 U · 42 min ago" from the template [t] (unformatted): [amount] at the value size, the rest in text2; [split]: broken
 * at its first separator ("1,0 U" over "42 min ago")
 */
private fun bolusValueLine(t: String, amount: String, ago: String, c: CalmColors, split: Boolean): AnnotatedString = buildAnnotatedString {
    val i1 = t.indexOf("%1\$s").coerceAtLeast(0)
    val i2 = t.indexOf("%2\$s").coerceAtLeast(i1 + 4)
    withStyle(SpanStyle(color = c.text2)) { append(t.substring(0, i1)) }
    withStyle(SpanStyle(color = c.text, fontSize = CalmType.VALUE, fontWeight = FontWeight.SemiBold, fontFeatureSettings = CalmType.TABULAR)) { append(amount) }
    val mid = t.substring(i1 + 4, i2).let { if (split) it.replaceFirst(" · ", "\n") else it }
    withStyle(SpanStyle(color = c.text2)) { append(mid + ago + t.substring((i2 + 4).coerceAtMost(t.length))) }
}

/**
 * [text] broken only at its " · " separators: as many parts on a line as fit the card's width, the "·" never left
 * hanging at a line's end ("Last bolus 1,0 U · 42 min ago" over "13:50"); a part wider than the line wraps at its words
 */
@Composable
private fun SepText(text: String, style: androidx.compose.ui.text.TextStyle, color: Color) {
    val tm = rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = constraints.maxWidth
        val broken = remember(text, w, style) {
            val parts = text.split(" · ")
            val lines = mutableListOf<String>()
            for (part in parts) {
                val last = lines.lastOrNull()
                if (last != null && tm.measure("$last · $part", style, maxLines = 1, softWrap = false).size.width <= w) lines[lines.size - 1] = "$last · $part"
                else lines += part
            }
            lines.joinToString("\n")
        }
        Text(broken, style = style, color = color, maxLines = 4)
    }
}

/**
 * [one] on one line when it fits the card's width, else [two] (the same words broken at their separator: "1,0 U" over
 * "vor 42 Min.", never a "·" left hanging at a line's end)
 */
@Composable
private fun FitLine(one: AnnotatedString, two: AnnotatedString, style: androidx.compose.ui.text.TextStyle, color: Color) {
    val tm = rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = constraints.maxWidth
        val fits = remember(one, w, style) { tm.measure(one, style, maxLines = 1, softWrap = false).size.width <= w }
        Text(if (fits) one else two, style = style, color = color, maxLines = 3)
    }
}

/** The TT card (§3.3): TEMPORARY TARGET, its reason and source, until, left, then the profile target, a modified profile */
@Composable
private fun TtCardLines(level: Int, facts: Facts, now: Long, mmol: Boolean) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val tt = facts.tt ?: return
    if (level == 0) Caption(stringResource(R.string.kusi_calm_tt_sheet_title))
    Text(ttTitle(tt), style = CardType.title.copy(fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE), color = c.text, maxLines = 3)
    if (level < 2) Rule() else Spacer(Modifier.height(4.dp))
    if (tt.end != null) {
        Body(stringResource(R.string.kusi_calm_facts_card_until, f.time(tt.end)), c.text, bold = true)
        if (level < 2) Body(stringResource(R.string.kusi_calm_facts_card_left, durationText(tt.end - now)))
    } else Body(stringResource(R.string.kusi_calm_tt_no_end), c.text, bold = true)
    if (level == 0) facts.thenTarget?.let { Body(stringResource(R.string.kusi_calm_facts_card_then, it)) }
    facts.profileText?.let { SepText(stringResource(R.string.kusi_calm_profile_line, f.keepUnits(it)), CardType.body, c.purple) }
}

/** A modified profile's card (§3.3): PROFILE, AAPS's name verbatim (never cut), the target from the profile */
@Composable
private fun ProfileCardLines(level: Int, facts: Facts) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val text = facts.profileText ?: return
    if (level == 0) Caption(stringResource(R.string.kusi_calm_facts_card_profile))
    // review 1610: broken before a " · ", never "Default (130%) ·" over "1 h 20 min"
    SepText(f.keepUnits(text), CardType.title.copy(fontWeight = FontWeight.Normal), c.purple)
    facts.target.takeIf { it.isNotEmpty() }?.let { Body(stringResource(R.string.kusi_calm_facts_card_profile_target, f.stockNumbers(it))) }
}

/** The wide panel's lines (§3.4 level 3; level 4 takes the first) */
@Composable
private fun panelLines(kind: CardKind, facts: Facts, now: Long, mmol: Boolean, one: Boolean): List<String> {
    val f = LocalCalmFormat.current
    return when (kind) {
        CardKind.IOB     -> {
            val line1 = when {
                facts.bolusRunningTotal != null -> stringResource(
                    if (facts.bolusStarting) R.string.kusi_calm_bolus_starting_fact else R.string.kusi_calm_bolus_running, f.insulin(facts.bolusRunningTotal)
                )
                facts.bolusUnconfirmed != null  -> stringResource(R.string.kusi_calm_last_bolus_unconfirmed, f.insulin(facts.bolusUnconfirmed))
                // line 1 alone (level 4): the amount and the age (never dropped), the clock goes
                facts.lastBolus != null && one  -> stringResource(R.string.kusi_calm_facts_card_bolus_age_line, f.bolus(facts.lastBolus.amount), agoText(facts.lastBolus.at, now))
                facts.lastBolus != null         -> stringResource(
                    R.string.kusi_calm_facts_card_bolus_line, f.bolus(facts.lastBolus.amount), agoText(facts.lastBolus.at, now), f.time(facts.lastBolus.at)
                )
                else                            -> stringResource(R.string.kusi_calm_facts_card_no_bolus)
            }
            val line2 = facts.carbsTrace?.let { stringResource(R.string.kusi_calm_carbs_trace, f.grams(it.grams), agoText(it.at, now)) }
                ?: if (facts.iobBolus != null && facts.iobBasal != null) stringResource(R.string.kusi_calm_facts_card_split_line, f.insulin(facts.iobBolus), f.insulin(facts.iobBasal)) else null
            listOfNotNull(line1, line2)
        }
        CardKind.TT      -> {
            val tt = facts.tt ?: return emptyList()
            val title = ttTitle(tt)
            val end = tt.end
            when {
                end == null -> listOf(stringResource(R.string.kusi_calm_facts_card_tt_line, title, stringResource(R.string.kusi_calm_tt_no_end)))
                // line 1 alone (level 4) keeps the source and the end (never dropped)
                one         -> listOf(stringResource(R.string.kusi_calm_facts_card_tt_line, title, f.time(end)))
                else        -> listOf(title, stringResource(R.string.kusi_calm_facts_card_until_left, f.time(end), durationText(end - now)))
            }
        }
        CardKind.PROFILE -> listOfNotNull(
            stringResource(R.string.kusi_calm_profile_line, f.keepUnits(facts.profileText ?: "")),
            facts.target.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.kusi_calm_facts_card_profile_target, f.stockNumbers(it)) }
        )
    }
}
