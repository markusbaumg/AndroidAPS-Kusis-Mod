package app.aaps.kusi.calmhome.ui.insulin

import android.view.MotionEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.model.insulin.HoldGesture
import app.aaps.kusi.calmhome.ui.FitText
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * KUSI: insulin flow (owner decision Q4, ENGINEERING_PLAN §6). The hold button over the pure [HoldGesture] reducer:
 * the 800 ms lockout, a fresh press with one finger inside, 1 s of holding while the fill runs, every cancel, and
 * DONE that never re-arms. A tap does nothing; there is no click action. TalkBack gets one custom action, only when
 * the gesture is READY, and each use counts as one hold.
 *
 * @param gated the hold is inactive for a reason shown in words around it (advisor not picked, lines not all seen)
 * @param onEvent feeds the reducer; the owner keeps the state and reacts to [HoldGesture.Phase.DONE]
 * @param neutral the carbs-only confirm: a neutral filled button, since blue means pump insulin in this flow
 */
@Composable
internal fun HoldToConfirm(
    label: String,
    a11yAction: String,
    pen: Boolean,
    state: HoldGesture.State,
    gated: Boolean,
    onEvent: (HoldGesture.Event) -> Unit,
    waitText: String,
    sendingText: String,
    modifier: Modifier = Modifier,
    neutral: Boolean = false
) {
    val c = LocalCalmColors.current
    val haptic = LocalHapticFeedback.current
    // the "done" vibration belongs to the hold that reached DONE, not to a button drawn already done ("Sending …")
    val startedDone = remember { state.phase == HoldGesture.Phase.DONE }
    val event by rememberUpdatedState(onEvent)
    val blocked by rememberUpdatedState(gated)
    val progress = remember { Animatable(0f) }
    // the timers are tokens: a stale epoch does nothing (HoldGesture)
    LaunchedEffect(state.phase, state.epoch) {
        when (state.phase) {
            HoldGesture.Phase.LOCKED_OUT -> {
                progress.snapTo(0f)
                if (!state.expired) {
                    delay(HoldGesture.LOCKOUT_MS)
                    event(HoldGesture.Event.LockoutElapsed(state.epoch))
                }
            }

            HoldGesture.Phase.HOLDING    -> {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                progress.snapTo(0f)
                // "Remove animations" steps the fill; the time is the same (the delay below decides, not the animation)
                coroutineScope {
                    launch { progress.animateTo(1f, tween(HoldGesture.HOLD_MS.toInt(), easing = LinearEasing)) }
                    delay(HoldGesture.HOLD_MS)
                }
                event(HoldGesture.Event.HoldElapsed(state.epoch))
            }

            HoldGesture.Phase.READY      -> progress.snapTo(0f)
            HoldGesture.Phase.DONE       -> {
                progress.snapTo(1f)
                if (!startedDone) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }
    val shape = RoundedCornerShape(30.dp)
    val bg = when {
        pen     -> c.surface
        neutral -> c.surface2
        else    -> c.blue
    }
    val ink = if (pen || neutral) c.text else FlowColors.onBlue(c)
    val fill = if (pen || neutral) c.text.copy(alpha = 0.22f) else FlowColors.holdFill(c)
    val bar = if (pen || neutral) c.text else FlowColors.onBlue(c)
    val shownText = when {
        state.phase == HoldGesture.Phase.DONE                        -> sendingText
        state.phase == HoldGesture.Phase.LOCKED_OUT && !state.expired -> waitText
        else                                                         -> label
    }
    val a11yAvailable = HoldGesture.a11yAvailable(state) && !gated
    Box(
        modifier
            .fillMaxWidth()
            .height(60.dp)
            .alpha(if (state.phase == HoldGesture.Phase.LOCKED_OUT || gated) 0.4f else 1f)
            .clip(shape)
            .background(bg)
            .then(if (pen) Modifier.border(2.dp, c.text, shape) else if (neutral) Modifier.border(1.dp, c.hair2, shape) else Modifier)
            .drawBehind {
                val w = size.width * progress.value
                if (w > 0f) {
                    // two cues, not two close blues: the darker sweep and a 6 dp bar along the bottom
                    drawRect(fill, size = Size(w, size.height))
                    drawRect(bar, topLeft = Offset(0f, size.height - 6.dp.toPx()), size = Size(w, 6.dp.toPx()))
                }
            }
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val obscured = currentEvent.motionEvent?.let { obscuredFlags(it) } == true
                    if (blocked) {
                        // a gated button counts nothing; the finger is ignored until it lifts
                        event(HoldGesture.Event.Down(pointers = 2, inside = false))
                    } else event(HoldGesture.Event.Down(pointers = 1, inside = true, obscured = obscured))
                    down.consume()
                    while (true) {
                        val e = awaitPointerEvent()
                        val pressed = e.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            event(HoldGesture.Event.Up)
                            break
                        }
                        if (e.motionEvent?.let { obscuredFlags(it) } == true) event(HoldGesture.Event.Obscured)
                        if (e.type == PointerEventType.Press && pressed.size > 1) event(HoldGesture.Event.Down(pressed.size, inside = true))
                        val inside = pressed.all { p ->
                            p.position.x >= -slop && p.position.y >= -slop && p.position.x <= size.width + slop && p.position.y <= size.height + slop
                        }
                        event(HoldGesture.Event.Move(pressed.size, inside))
                        e.changes.forEach { it.consume() }
                    }
                }
            }
            // the tag before clearAndSetSemantics: one after it would be cleared with the rest
            .testTag(FlowTags.HOLD)
            .clearAndSetSemantics {
                // the words once: a state description equal to them made TalkBack read them twice
                contentDescription = shownText
                liveRegion = LiveRegionMode.Polite
                // no click action: a double tap does nothing; the custom action only after the lockout (READY)
                customActions = if (a11yAvailable) listOf(CustomAccessibilityAction(a11yAction) {
                    event(HoldGesture.Event.A11yAction)
                    true
                }) else emptyList()
            },
        contentAlignment = Alignment.Center
    ) {
        Row(Modifier.padding(horizontal = 16.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            if (state.phase != HoldGesture.Phase.DONE) {
                Icon(Icons.Filled.PanTool, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
            }
            FitText(shownText, ink, 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, minSize = 11.sp, maxLines = 2)
        }
    }
}

/** `filterTouchesWhenObscured`: a touch through another window (an overlay) never counts */
private fun obscuredFlags(e: MotionEvent): Boolean =
    (e.flags and MotionEvent.FLAG_WINDOW_IS_OBSCURED) != 0 || (e.flags and MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED) != 0
