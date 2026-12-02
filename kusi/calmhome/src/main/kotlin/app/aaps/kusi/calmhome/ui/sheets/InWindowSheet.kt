package app.aaps.kusi.calmhome.ui.sheets

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.ui.FitText
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.ThumbMetrics
import kotlinx.coroutines.delay

/**
 * Calm home's sheets are in-window (design §4.1), not the M3 ModalBottomSheet: the caller places this below row 1, so
 * the capsule stays visible and tappable, and the root bolus overlay stays on top. Since Full AAPS moved to the bottom
 * row (distinct designs, 29 Nov 2026) an open sheet covers it: Cancel keeps that spot, out of the Insulin and Target
 * spot (Back, Cancel or a tap above close the sheet; More keeps "Open full AAPS").
 *
 * Against the impatient double tap (beta: Joni, Gertrud):
 * - every touch that starts before the sheet has settled, or within [LOCKOUT_MS] after, is ignored, and the whole
 *   gesture with it ([ignoreTouchesWhile]);
 * - under the spot of the home Insulin and Target buttons the sheet shows only [spotText], so a second tap there hits
 *   nothing; Cancel sits where the bottom row is.
 *
 * Back, Cancel and a tap on the dimmed screen above close it.
 */
object InWindowSheetDefaults {

    /** The slide-in until the sheet has settled */
    const val SETTLE_MS = 220

    /** ... and touches stay ignored this long after it settled */
    const val LOCKOUT_MS = 400L
}

@Composable
fun InWindowSheet(
    tag: String,
    spotText: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** S18: a sheet that only explains ends in "Close"; a sheet that leads to a dose or a target in "Cancel" */
    infoOnly: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalCalmColors.current
    val slide = remember { Animatable(1f) }
    var accepting by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        slide.animateTo(0f, tween(InWindowSheetDefaults.SETTLE_MS))
        delay(InWindowSheetDefaults.LOCKOUT_MS)
        accepting = true
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = true,
        onBackCompleted = onDismiss
    )
    Box(
        modifier
            .fillMaxSize()
            .ignoreTouchesWhile { !accepting }
            .testTag(SheetTags.OVERLAY)
    ) {
        // the dimmed screen between row 1 and the sheet: a tap closes (Cancel and Back do the same for TalkBack)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 1f - slide.value }
                .background(if (c.dark) Color(0x99000000) else Color(0x66000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
                .clearAndSetSemantics { }
                .testTag(SheetTags.SCRIM)
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer { translationY = slide.value * size.height }
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(c.surface)
                // the sheet is a hit target itself: a tap on its empty parts must not reach the scrim and close it
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .testTag(tag)
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(c.text3.copy(alpha = 0.5f)))
            }
            // SF14 / S15: while more lies below, a fade with a chevron says so (display only, not read by TalkBack,
            // which scrolls the list itself)
            val scroll = rememberScrollState()
            Box(Modifier.weight(1f, fill = false)) {
                Column(Modifier.verticalScroll(scroll), content = content)
                if (scroll.canScrollForward) Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(40.dp)
                        .background(Brush.verticalGradient(listOf(c.surface.copy(alpha = 0f), c.surface)))
                        .clearAndSetSemantics { }
                        .testTag(SheetTags.MORE_BELOW),
                    contentAlignment = Alignment.BottomCenter
                ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = c.text2, modifier = Modifier.size(24.dp)) }
            }
            // Text only where the home buttons are: the gap above them, the buttons themselves
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(ThumbMetrics.GAP_ABOVE_BUTTONS + ThumbMetrics.BUTTON_HEIGHT)
                    .testTag(SheetTags.BUTTON_SPOT),
                contentAlignment = Alignment.Center
            ) {
                // redesign: the spot follows the 56 dp buttons (SCALE_REVIEW §7), so its text is 13 sp and shrinks before
                // it is cut (German at font 1,3)
                Text(
                    spotText, color = c.text2, textAlign = TextAlign.Center, lineHeight = 1.3.em,
                    maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp),
                    autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.sp, stepSize = 0.5.sp)
                )
            }
            // Cancel where the dock is
            Box(Modifier.fillMaxWidth().height(ThumbMetrics.DOCK_HEIGHT), contentAlignment = Alignment.Center) {
                val cancel = stringResource(if (infoOnly) R.string.kusi_calm_sheet_close else R.string.kusi_calm_sheet_cancel)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(c.surface2)
                        .border(1.dp, c.hair, RoundedCornerShape(24.dp))
                        .clickable(onClick = onDismiss)
                        .semantics { role = Role.Button }
                        .testTag(SheetTags.CANCEL),
                    contentAlignment = Alignment.Center
                ) { Text(cancel, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

object SheetTags {

    const val OVERLAY = "calm_sheet_overlay"
    const val SCRIM = "calm_sheet_scrim"
    const val BUTTON_SPOT = "calm_sheet_button_spot"
    const val CANCEL = "calm_sheet_cancel"

    /** the fade and chevron at the bottom of a sheet's list while more lies below (SF14) */
    const val MORE_BELOW = "calm_sheet_more_below"
    const val INSULIN = "calm_sheet_insulin"
    const val INSULIN_LOCK = "calm_sheet_insulin_lock"
    const val TARGET = "calm_sheet_target"
    const val TARGET_LOCK = "calm_sheet_target_lock"
    const val CALCULATOR = "calm_sheet_calculator"
    const val ANY_AMOUNT = "calm_sheet_any_amount"
    const val TT_CUSTOM = "calm_sheet_tt_custom"
    const val TT_LOCKED_REASON = "calm_sheet_tt_locked_reason"
    const val INSULIN_REASON = "calm_sheet_insulin_reason"

    /** Owner, 30 Nov 2026: the Insulin menu's non-blocking low warning (Insulin is not locked in a low) */
    const val INSULIN_LOW_WARNING = "calm_sheet_insulin_low_warning"

    // ship round: Loop status, legend
    const val LOOP = "calm_sheet_loop"
    const val LOOP_TITLE = "calm_loop_title"
    const val LOOP_LAST_RUN = "calm_loop_last_run"
    const val LOOP_PUMP_NOW = "calm_loop_pump_now"
    const val LOOP_CAUSE = "calm_loop_cause"
    const val LOOP_DECISION = "calm_loop_decision"
    const val LOOP_MODES = "calm_loop_modes"
    /** More's curve choice 3 h | 12 h | 24 h (redesign: the range menu behind "3 h ⌄" is gone) */
    fun range(hours: Int) = "calm_range_$hours"

    /** More's "What the marks mean" */
    const val MORE_LEGEND = "calm_more_legend"
    const val LEGEND = "calm_sheet_legend"
    const val MORE_PAUSE_SUB = "calm_more_pause_sub"
    const val MORE_PAUSE_RUNNING = "calm_more_pause_running"
    const val GLANCE_HEADER = "calm_glance_header"
    const val GLANCE_EVENTUAL = "calm_glance_eventual"

    /** redesign review fix: the 5-minute delta, behind the tap on the number ("+0,1 in 5 min") */
    const val GLANCE_DELTA = "calm_glance_delta"
    const val GLANCE_ISF = "calm_glance_isf"
    const val GLANCE_PROFILE_ISF = "calm_glance_profile_isf"
    const val GLANCE_SMBS = "calm_glance_smbs"
    const val GLANCE_OUTDATED = "calm_glance_outdated"
    fun ttPreset(id: String) = "calm_sheet_tt_preset_$id"

    // step 4: More
    const val MORE = "calm_sheet_more"
    const val MORE_MODES = "calm_more_modes"
    const val MORE_PAUSE = "calm_more_pause_1h"
    const val MORE_RESUME = "calm_more_resume"
    const val MORE_DISCONNECT = "calm_more_disconnect"
    const val MORE_RECONNECT = "calm_more_reconnect"
    fun moreDisconnectFor(minutes: Int) = "calm_more_disconnect_$minutes"
    const val MORE_CALCULATOR = "calm_more_calculator"
    const val MORE_CARBS = "calm_more_carbs"
    const val MORE_ANY_AMOUNT = "calm_more_any_amount"
    const val MORE_BG_CHECK = "calm_more_bg_check"
    const val MORE_NOTE = "calm_more_note"
    const val MORE_SENSOR_INSERT = "calm_more_sensor_insert"
    const val MORE_SCENES = "calm_more_scenes"
    const val MORE_PROFILE = "calm_more_profile"
    const val MORE_NOTIFICATIONS = "calm_more_notifications"
    const val MORE_POD = "calm_more_pod"
    const val MORE_SENSOR = "calm_more_sensor"
    const val MORE_TODAY = "calm_more_today"
    const val MORE_FULL_AAPS = "calm_more_full_aaps"
    const val MORE_SETTINGS = "calm_more_settings"

    /** KUSI: db-export. More → Database copy */
    const val MORE_DB_COPY = "calm_more_db_copy"

    // step 4: Glance
    const val GLANCE = "calm_sheet_glance"
    const val GLANCE_NONE = "calm_glance_none"
    const val GLANCE_STRIP = "calm_glance_strip"
    const val GLANCE_AUTOISF = "calm_glance_autoisf"
    const val GLANCE_AUTOSENS = "calm_glance_autosens"
    const val GLANCE_IOB = "calm_glance_iob"
    const val GLANCE_SMB_ON = "calm_glance_smb_on"
    const val GLANCE_ASKED = "calm_glance_asked"
}

/**
 * Ignores every touch gesture whose first finger comes down while [blocked] is true: the down and all later events of
 * that gesture are consumed before the children see them (Initial pass), also when [blocked] turns false meanwhile.
 * Semantic actions (TalkBack) are deliberate and not affected.
 */
fun Modifier.ignoreTouchesWhile(blocked: () -> Boolean): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!blocked()) return@awaitEachGesture
        down.consume()
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { it.consume() }
            if (event.changes.none { it.pressed }) break
        }
    }
}

// ---------------------------------------------------------------- shared sheet parts

/** "Insulin" + a quiet note on the right ("Nothing is given yet") */
@Composable
fun SheetHeader(title: String, trailing: String? = null, leading: ImageVector? = null, leadingTint: Color = Color.Unspecified) {
    val c = LocalCalmColors.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) {
            Icon(leading, contentDescription = null, tint = leadingTint, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
        }
        FitText(title, c.text, 26.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
        if (trailing != null) FitText(trailing, c.text2, 15.sp, modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false), textAlign = TextAlign.End)
    }
}

/**
 * One cell of the context strip: label, value (+ unit, + extra like an arrow), sub line. [valueEdge] / [valueFill] draw
 * the value in the hero's shape (outlined for LOW, filled for URGENT LOW), [strike] the stale strike, and [subColor] /
 * [subStrong] the state word in the sub line, so a sheet never shows a low by colour alone (§4.2, §7).
 */
class StripCell(
    val label: String,
    val value: String,
    val valueColor: Color? = null,
    val unit: String? = null,
    val sub: String? = null,
    val extra: (@Composable () -> Unit)? = null,
    val valueEdge: Color? = null,
    val valueFill: Color? = null,
    val strike: Color? = null,
    val subColor: Color? = null,
    val subStrong: Boolean = false,
    val tag: String? = null,
    /** ship round: the glucose cell puts its word and its time on lines of their own (a quarter-width cell, German) */
    val subLines: Int = 1
)

/** The same context strip on every sheet (design §3, calm-number graft): glucose, insulin, carbs and one more */
@Composable
fun ContextStrip(cells: List<StripCell>, modifier: Modifier = Modifier) {
    val c = LocalCalmColors.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.surface2)
            .border(1.dp, c.hair, RoundedCornerShape(18.dp))
            .semantics(mergeDescendants = true) { }
    ) {
        cells.forEachIndexed { k, cell ->
            if (k > 0) Box(Modifier.width(1.dp).heightIn(min = 72.dp).background(c.hair))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp).then(cell.tag?.let { Modifier.testTag(it) } ?: Modifier)) {
                // every line shrinks before it is cut at a large font size (step 5)
                FitText(cell.label, c.text2, 13.sp, minSize = 9.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val shape = RoundedCornerShape(8.dp)
                    val decorated = cell.valueEdge != null || cell.valueFill != null
                    FitText(
                        cell.value, cell.valueColor ?: c.text, 20.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .then(if (cell.valueFill != null) Modifier.clip(shape).background(cell.valueFill) else Modifier)
                            .then(if (cell.valueEdge != null) Modifier.border(1.5.dp, cell.valueEdge, shape) else Modifier)
                            .then(if (decorated) Modifier.padding(horizontal = 6.dp) else Modifier)
                            .then(
                                if (cell.strike != null) Modifier.drawWithContent {
                                    drawContent()
                                    val y = size.height * 0.52f
                                    drawLine(cell.strike, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
                                } else Modifier
                            )
                    )
                    cell.unit?.let {
                        Spacer(Modifier.width(3.dp))
                        Text(it, color = c.text2, fontSize = 13.sp, maxLines = 1)
                    }
                    cell.extra?.let {
                        Spacer(Modifier.width(4.dp))
                        it()
                    }
                }
                cell.sub?.let { FitText(it, cell.subColor ?: c.text2, 13.sp, minSize = 9.sp, fontWeight = if (cell.subStrong) FontWeight.Bold else null, maxLines = cell.subLines) }
            }
        }
    }
}

/** A large row that opens an AAPS screen: icon tile, title, sub line, chevron */
@Composable
fun SheetRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    sub: String?,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    /** a locked row (C07): grey title, no chevron */
    dimmed: Boolean = false
) {
    val c = LocalCalmColors.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (large) 76.dp else 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(c.surface2)
            .border(1.dp, c.hair, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier.size(if (large) 48.dp else 40.dp).clip(RoundedCornerShape(14.dp)).background(iconTint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp)) }
        Column(Modifier.weight(1f)) {
            FitText(title, if (dimmed) c.text3 else c.text, if (large) 20.sp else 18.sp, fontWeight = FontWeight.SemiBold)
            sub?.let { FitText(it, c.text2, 14.sp, maxLines = 3, minSize = 10.sp) }
        }
        if (!dimmed) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.text3, modifier = Modifier.size(24.dp))
    }
}
