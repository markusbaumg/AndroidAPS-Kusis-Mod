package app.aaps.kusi.calmhome.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.RowDismiss
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Swipe a warning away (CHANGE 3, DISMISS_SPEC §5, §6, FINAL_SPEC §14.4): the gesture on the context row, the reveal
 * behind it, and the Undo strip that holds the slot afterwards. Display only ([RowDismiss]).
 *
 * The drag is the row's own: both directions, anchors −W, 0 and +W. It counts as horizontal only when |dx| ≥ 2·|dy| at
 * the touch slop (a vertical drag lets go and the row never moves). Released at [COMMIT_FRACTION] of the row's width, or
 * flung at [FLING_DP_S] or more after [FLING_MIN_DP], it commits (the row slides out in [SLIDE_OUT_MS]); otherwise it
 * springs back in [SPRING_BACK_MS]. A drag past the slop consumes the pointer, so a verb's click under it is cancelled
 * (a swipe started on "Carbs eaten" never records carbs). A row that cannot be dismissed never moves; one Reject haptic
 * per gesture. Built on the pointer (not `anchoredDraggable`): its drag has no 2:1 direction lock.
 */
object RowSwipe {

    /** The share of the row's width a release must reach to commit (about 138 dp of 344) */
    const val COMMIT_FRACTION = 0.4f

    /** A fling commits from this speed (dp/s) ... */
    const val FLING_DP_S = 1000f

    /** ... after at least this far (dp) */
    const val FLING_MIN_DP = 56f

    const val SPRING_BACK_MS = 200
    const val SLIDE_OUT_MS = 180

    /** The slot becomes the strip */
    const val STRIP_IN_MS = 220

    /** The Undo strip holds the slot this long, or the phone's "Time to take action" when longer */
    const val STRIP_MS = 6_000L

    /** The reveal's tone past the threshold */
    const val TONE_ALPHA = 0.24f

    /** A drag of ([dx], [dy]) past the slop is horizontal */
    fun horizontal(dx: Float, dy: Float): Boolean = abs(dx) >= 2f * abs(dy)

    /** A release at [offset] of [width] (px) with [velocity] (px/s) at [density] commits */
    fun commits(offset: Float, width: Float, velocity: Float, density: Float): Boolean {
        if (width <= 0f || offset == 0f) return false
        val far = abs(offset) >= width * COMMIT_FRACTION
        val fling = abs(velocity) >= FLING_DP_S * density && sign(velocity) == sign(offset) && abs(offset) >= FLING_MIN_DP * density
        return far || fling
    }

    /** The reveal is past the threshold (its tone, the haptic) */
    fun past(offset: Float, width: Float): Boolean = width > 0f && abs(offset) >= width * COMMIT_FRACTION
}

/**
 * The context row with its swipe. [identity]: the row's name ([RowDismiss.nameOf]); when it changes during a drag (LOW
 * becomes URGENT LOW, which cannot be dismissed; a bolus starts) the drag is cancelled and nothing is recorded. [onCommit]: record the dismissal
 * (the snapshot is taken then), false = refused (the row springs back). [tone]: the row's tone for the reveal.
 *
 * Review 1610 F3: the row's place is one float state, written by the drag directly and by the settle animation; it is
 * read in the layout phase (the offset) and through derived states (moved, side, past) only, so a drag or a settle
 * recomposes the row only when the reveal appears, changes side or passes the threshold, never per frame.
 */
@Composable
internal fun SwipeRow(
    identity: Any?,
    swipeable: Boolean,
    tone: Color,
    onCommit: () -> Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val c = LocalCalmColors.current
    val motion = rememberCalmMotion()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    // the row's place, px (0 at rest)
    var pos by remember { mutableFloatStateOf(0f) }
    val settle = remember { arrayOfNulls<Job>(1) }
    var widthPx by remember { mutableIntStateOf(0) }
    val currentIdentity by rememberUpdatedState(identity)
    val commit by rememberUpdatedState(onCommit)
    val currentMotion by rememberUpdatedState(motion)
    /** [block] as the one settle animation (a new one, or a new drag, cancels it) */
    fun settleWith(block: suspend () -> Unit) {
        settle[0]?.cancel()
        settle[0] = scope.launch { block() }
    }
    suspend fun animateTo(target: Float, spec: androidx.compose.animation.core.AnimationSpec<Float>) {
        animate(pos, target, animationSpec = spec) { v, _ -> pos = v }
        pos = target
    }
    // the row changed under the finger: back to rest, nothing recorded
    LaunchedEffect(identity) { if (pos != 0f) settleWith { animateTo(0f, currentMotion.tween(RowSwipe.SPRING_BACK_MS)) } }
    val drag = Modifier.pointerInput(swipeable) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = currentIdentity
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var total = Offset.Zero
            var locked = false
            var wasPast = false
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                val w = widthPx.toFloat()
                if (!ch.pressed) {
                    if (locked) {
                        if (ch.positionChangeIgnoreConsumed() != Offset.Zero) ch.consume()
                        tracker.addPosition(ch.uptimeMillis, ch.position)
                        val v = tracker.calculateVelocity().x
                        val x = pos
                        val m = currentMotion
                        settleWith {
                            if (currentIdentity == start && RowSwipe.commits(x, w, v, density)) {
                                if (!m.reduced) animateTo(sign(x) * w, m.tween(RowSwipe.SLIDE_OUT_MS, CalmMotion.EASE_IN_CUBIC))
                                if (currentIdentity == start && commit()) pos = 0f
                                else animateTo(0f, m.tween(RowSwipe.SPRING_BACK_MS, CalmMotion.EASE_OUT_CUBIC))
                            } else animateTo(0f, m.tween(RowSwipe.SPRING_BACK_MS, CalmMotion.EASE_OUT_CUBIC))
                        }
                    }
                    break
                }
                val delta = ch.positionChangeIgnoreConsumed()
                if (!locked) {
                    total += delta
                    if (total.getDistance() <= slop) continue
                    // the direction lock: a vertical drag lets go, the row never moves
                    if (!RowSwipe.horizontal(total.x, total.y)) break
                    if (!swipeable) {
                        haptic.performHapticFeedback(HapticFeedbackType.Reject)
                        break
                    }
                    locked = true
                    // the finger takes the row where it is (a settle still running stops here)
                    settle[0]?.cancel()
                }
                if (currentIdentity != start) {
                    // an identity change mid-drag cancels it: back to rest, the rest of the gesture is ignored
                    settleWith { animateTo(0f, currentMotion.tween(RowSwipe.SPRING_BACK_MS)) }
                    ch.consume()
                    break
                }
                ch.consume()
                tracker.addPosition(ch.uptimeMillis, ch.position)
                val next = (pos + delta.x).coerceIn(-w, w)
                pos = next
                val isPast = RowSwipe.past(next, w)
                if (isPast && !wasPast) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                wasPast = isPast
            }
        }
    }
    val moved by remember { derivedStateOf { pos != 0f } }
    val toLeft by remember { derivedStateOf { pos < 0f } }
    val past by remember { derivedStateOf { RowSwipe.past(pos, widthPx.toFloat()) } }
    Box(
        modifier
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width }
            .testTag(CalmTags.ROW_SWIPE)
            // on the box that stays put: positions and the velocity in its own frame, not in the moving row's
            .then(drag)
    ) {
        if (moved) Reveal(toLeft = toLeft, past = past, tone = tone, c = c, modifier = Modifier.matchParentSize())
        Box(Modifier.offset { IntOffset(pos.roundToInt(), 0) }) { content() }
    }
}

/**
 * Behind the row, on the side it leaves: eye-off and "Hide". Quiet under the threshold (the surface, a hair border);
 * past it the row's tone at 24 % with a 1,5 dp tone border. The row itself stays opaque.
 */
@Composable
private fun Reveal(toLeft: Boolean, past: Boolean, tone: Color, c: CalmColors, modifier: Modifier) {
    val shape = RoundedCornerShape(CalmSize.ROW_RADIUS)
    Row(
        modifier
            .clip(shape)
            .background(if (past) tone.copy(alpha = RowSwipe.TONE_ALPHA) else c.surface)
            .border(if (past) 1.5.dp else 1.dp, if (past) tone else c.hair, shape)
            .padding(horizontal = 20.dp)
            .testTag(CalmTags.ROW_REVEAL),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (toLeft) Arrangement.End else Arrangement.Start
    ) {
        Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = if (past) c.text else c.text2, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.kusi_calm_dismiss_reveal), color = if (past) c.text else c.text2, fontSize = CalmType.BODY, fontWeight = FontWeight.SemiBold)
    }
}

/** The name of a dismissed row, as the strip and More say it */
@Composable
internal fun dismissName(n: RowDismiss.Name): String = stringResource(
    when (n) {
        RowDismiss.Name.CARBS_NEEDED -> R.string.kusi_calm_dismiss_name_carbs
        RowDismiss.Name.LOW          -> R.string.kusi_calm_dismiss_name_low
        RowDismiss.Name.LAST_LOW     -> R.string.kusi_calm_dismiss_name_last_low
        RowDismiss.Name.NO_GLUCOSE   -> R.string.kusi_calm_dismiss_name_no_glucose
        RowDismiss.Name.FROZEN       -> R.string.kusi_calm_dismiss_name_frozen
        RowDismiss.Name.DOUBLED      -> R.string.kusi_calm_dismiss_name_doubled
        RowDismiss.Name.EAT_REMINDER -> R.string.kusi_calm_dismiss_name_eat
        RowDismiss.Name.PAUSE        -> R.string.kusi_calm_dismiss_name_pause
        RowDismiss.Name.SUPER_BOLUS  -> R.string.kusi_calm_dismiss_name_super_bolus
        RowDismiss.Name.DISCONNECTED -> R.string.kusi_calm_dismiss_name_disconnected
        RowDismiss.Name.IN_RANGE     -> R.string.kusi_calm_dismiss_name_in_range
    }
)

private val STRIP_STYLE = TextStyle(fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE)
private val STRIP_ICON = 18.dp
private val STRIP_PAD_H = 14.dp
private val UNDO_MIN_W = 64.dp

/**
 * The Undo strip in the row's slot (min 48 dp): eye-off, "{Name} hidden · back by {time}" when it fits on one line
 * beside Undo, else "Hidden · back by {time}" beside Undo in up to two lines, else Undo under the text. The time is the
 * time limit ([RowDismiss.backBy]), never a promise it breaks. A polite live region; [focusUndo] (after TalkBack's Hide)
 * moves the focus to Undo. [outline]: Orbit's outlined material, else the design's surface.
 */
@Composable
internal fun UndoStrip(d: RowDismiss.Dismissal, onUndo: () -> Unit, outline: Boolean, focusUndo: Boolean, modifier: Modifier = Modifier) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val name = dismissName(d.name)
    val time = f.time(RowDismiss.backBy(d))
    val named = stringResource(if (RowDismiss.snooze(d)) R.string.kusi_calm_dismiss_snoozed_named else R.string.kusi_calm_dismiss_strip_named, name, time)
    val short = stringResource(R.string.kusi_calm_dismiss_strip, time)
    val spoken = stringResource(R.string.kusi_calm_dismiss_strip_a11y, name, time)
    val undo = stringResource(R.string.kusi_calm_dismiss_undo)
    val shape = RoundedCornerShape(CalmSize.ROW_RADIUS)
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    val focus = remember { FocusRequester() }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .heightIn(min = CalmSize.TOUCH)
            .clip(shape)
            .then(if (outline) Modifier else Modifier.background(c.surface))
            .border(1.dp, c.hair, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag(CalmTags.UNDO_STRIP)
    ) {
        val undoW = with(density) { (maxOf(tm.measure(undo, VERB_TEXT, maxLines = 1, softWrap = false).size.width.toDp() + 32.dp, UNDO_MIN_W)) }
        val textW = maxWidth - STRIP_PAD_H * 2 - STRIP_ICON - 10.dp - 8.dp - undoW
        val textPx = with(density) { textW.roundToPx().coerceAtLeast(1) }
        val namedFits = tm.measure(named, STRIP_STYLE, maxLines = 1, softWrap = false).size.width <= textPx
        val shortLines = tm.measure(short, STRIP_STYLE, constraints = Constraints(maxWidth = textPx)).lineCount
        val text = if (namedFits) named else short
        val beside = namedFits || shortLines <= 2
        val undoVerb = @Composable {
            UndoVerb(undo, onUndo, CalmTags.UNDO, Modifier.focusRequester(focus))
        }
        val words = @Composable { m: Modifier ->
            Row(m, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = c.text2, modifier = Modifier.size(STRIP_ICON))
                Spacer(Modifier.width(10.dp))
                Text(
                    text, style = STRIP_STYLE, color = c.text, maxLines = 3,
                    modifier = Modifier
                        .semantics { contentDescription = spoken }
                        .testTag(CalmTags.UNDO_TEXT)
                )
            }
        }
        if (beside) {
            Row(Modifier.fillMaxWidth().padding(start = STRIP_PAD_H, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                words(Modifier.weight(1f).padding(vertical = 8.dp))
                Spacer(Modifier.width(8.dp))
                undoVerb()
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(start = STRIP_PAD_H, end = 6.dp, top = 8.dp), horizontalAlignment = Alignment.End) {
                words(Modifier.fillMaxWidth().padding(end = STRIP_PAD_H - 6.dp))
                undoVerb()
            }
        }
    }
    if (focusUndo) LaunchedEffect(d) { runCatching { focus.requestFocus() } }
}

private val VERB_TEXT = TextStyle(fontSize = CalmType.BODY, fontWeight = FontWeight.SemiBold)

/** Undo: the quiet verb, at least 64 dp drawn in a 48 dp target */
@Composable
private fun UndoVerb(text: String, onClick: () -> Unit, tag: String, modifier: Modifier = Modifier) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(CalmSize.VERB_RADIUS)
    Box(
        modifier
            .heightIn(min = CalmSize.TOUCH)
            .widthIn(min = UNDO_MIN_W)
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .heightIn(min = 36.dp)
                .widthIn(min = UNDO_MIN_W)
                .border(1.dp, c.text.copy(alpha = 0.35f), shape)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) { Text(text, style = VERB_TEXT, color = c.text, maxLines = 1) }
    }
}

/**
 * More: one line per dismissal that holds, "Hidden on home: Low · back by 14:47" with Show (the row is back at once)
 */
@Composable
internal fun HiddenOnHome(hidden: List<RowDismiss.Dismissal>, onShow: (RowDismiss.Kind) -> Unit) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val show = stringResource(R.string.kusi_calm_hidden_show)
    Column(Modifier.fillMaxWidth().testTag(CalmTags.HIDDEN_ON_HOME)) {
        hidden.forEach { d ->
            Row(Modifier.fillMaxWidth().heightIn(min = CalmSize.TOUCH), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = c.text2, modifier = Modifier.size(STRIP_ICON))
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.kusi_calm_hidden_line, dismissName(d.name), f.time(RowDismiss.backBy(d))),
                    style = STRIP_STYLE, color = c.text, modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                UndoVerb(show, { onShow(d.kind) }, CalmTags.hiddenShow(d.kind))
            }
        }
    }
}
