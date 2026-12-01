package app.aaps.kusi.calmhome.ui.insulin

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.stringResource
import app.aaps.kusi.calmhome.model.Tone
import app.aaps.kusi.calmhome.ui.CalmColors
import app.aaps.kusi.calmhome.ui.FitText
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.ThumbMetrics
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.StripCell
import app.aaps.kusi.calmhome.ui.sheets.ignoreTouchesWhile
import app.aaps.kusi.widget.WidgetLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * KUSI: insulin flow. What the host hands Calm home for its insulin sheet: the AAPS paths ([backend]), the app scope
 * prepare and commit run in, and the stock BOLUS protection gate, run at the same moment as the stock calculator
 * (`navigateProtected`): before the sheet opens ([gate]) and before the lock view's "Record pen dose" ([penGate]).
 */
class InsulinFlowHooks(
    val backend: InsulinFlowBackend,
    val scope: CoroutineScope,
    val gate: (open: () -> Unit) -> Unit,
    val penGate: (open: () -> Unit) -> Unit = gate,
    /** this phone's role may set a temp target (the eating-soon switch on Own amount) */
    val ttAllowed: Boolean = true,
    /** the monotonic clock of the 2-minute confirm expiry (tests pass the Compose test clock) */
    val monoMs: () -> Long = { System.nanoTime() / 1_000_000L }
)

/** The flow's extra colours (FINAL_SPEC §6), derived from the Calm palette */
internal object FlowColors {

    fun onBlue(c: CalmColors): Color = if (c.dark) Color(0xFF04213F) else Color.White
    fun holdFill(c: CalmColors): Color = if (c.dark) Color(0xFF3F8FDB) else Color(0xFF0F4E9C)
    fun onRed(c: CalmColors): Color = if (c.dark) Color(0xFF2A0A05) else Color.White
    fun carbs(c: CalmColors): Color = if (c.dark) Color(0xFFFFE0B2) else Color(0xFF8A5A00)
    fun penHatch(c: CalmColors): Color = if (c.dark) Color(0x12FFFFFF) else Color(0x0F0E1116)
    fun penDash(c: CalmColors): Color = if (c.dark) Color(0x57FFFFFF) else Color(0x660E1116)
    fun penEdge(c: CalmColors): Color = if (c.dark) Color(0x94FFFFFF) else Color(0x8C0E1116)
    fun scrim(c: CalmColors): Color = if (c.dark) Color(0x9E000000) else Color(0x570E1116)
}

/** The sheet's top edge: none, the pump's solid blue, or the pen's dashed ink */
internal enum class FlowEdge { NONE, PUMP, PEN }

internal object FlowTags {

    const val SHEET = "calm_ins_sheet"
    const val SCRIM = "calm_ins_scrim"
    const val MORE_BELOW = "calm_ins_more_below"
    const val PRIMARY = "calm_ins_primary"
    const val CANCEL = "calm_ins_cancel"
    const val CARBS_FIELD = "calm_ins_carbs_field"
    const val FS_FIELD = "calm_ins_fs_field"
    const val FS_YES = "calm_ins_fs_yes"
    const val NO_METER = "calm_ins_no_meter"
    const val ANSWER = "calm_ins_answer"
    const val COUNTED = "calm_ins_counted"
    const val WHY = "calm_ins_why"
    const val ADJUST = "calm_ins_adjust"
    const val FULL_CALC = "calm_ins_full_calculator"
    const val QUICK_PREFIX = "calm_ins_quick_"
    const val QUICK_OFF = "calm_ins_quick_off"
    const val OWN = "calm_ins_own"
    const val PEN = "calm_ins_pen"
    const val CARBS_ONLY = "calm_ins_carbs_only"
    const val NOTICE = "calm_ins_notice"
    const val REASON = "calm_ins_reason"
    const val KEY_PREFIX = "calm_ins_key_"
    const val OWN_FIELD = "calm_ins_own_field"
    const val OWN_TT = "calm_ins_own_tt"
    const val PEN_FIELD = "calm_ins_pen_field"
    const val PEN_WHICH = "calm_ins_pen_which"
    const val PEN_WHEN_PREFIX = "calm_ins_pen_when_"
    const val PEN_ABOVE_MAX = "calm_ins_pen_above_max"
    const val PEN_ABOVE_HARD = "calm_ins_pen_above_hard"
    const val PEN_DELETE = "calm_ins_pen_delete"
    const val QUICK_ROW = "calm_ins_quick_row"
    const val QUICK_ABOVE_MAX = "calm_ins_quick_above_max"
    const val QUICK_CALC_ZERO = "calm_ins_quick_calc_zero"
    const val CONFIRM = "calm_ins_confirm"
    const val CONFIRM_AMOUNT = "calm_ins_confirm_amount"
    const val CONFIRM_LINES = "calm_ins_confirm_lines"
    const val CONFIRM_LAST_LINE = "calm_ins_confirm_last_line"
    const val CONFIRM_LIMIT = "calm_ins_confirm_limit"
    const val CONFIRM_CHIPS = "calm_ins_confirm_chips"
    const val CONFIRM_EXPIRY = "calm_ins_confirm_expiry"
    const val ADVISOR_NOW = "calm_ins_advisor_now"
    const val ADVISOR_LATER = "calm_ins_advisor_later"
    const val HOLD = "calm_ins_hold"
    const val HOLD_HINT = "calm_ins_hold_hint"
    const val SENT = "calm_ins_sent"
    const val LOCK_VIEW = "calm_ins_lock_view"
    const val LOCK_CARBS = "calm_ins_lock_carbs"
    const val LOCK_PEN = "calm_ins_lock_pen"
    const val CHECKING = "calm_ins_checking"
    const val LOW_WARNING = "calm_ins_low_warning"
    const val FS_USE = "calm_ins_fs_use"
    const val LOCK_BACK = "calm_ins_lock_back"
}

// ---------------------------------------------------------------- amounts (owner decision Q1: AAPS's own unit word)

/**
 * "4,00 U" / "4,00 IE": the amount with two decimals and the decimal comma of every Calm home number (design decision
 * #9, whatever the language), AAPS's own unit word (Q1), never broken between number and unit. The number is the one
 * of AAPS's `format_insulin_units` (two decimals); only the separator can differ from AAPS's own lines, which are drawn
 * verbatim ([ConfirmFrame] reads both separators).
 */
@Composable
internal fun units(u: Double): String = unitsNumber(u) + NBSP + unitWord()

/** "U" / "IE": AAPS's own `insulin_unit_shortname` */
@Composable
internal fun unitWord(): String = stringResource(CoreUiStrings.insulin_unit_shortname)

/** The number of [units] without the unit word: two decimals, the decimal comma ("4,00") */
internal fun unitsNumber(u: Double): String = WidgetLogic.decimal(u, 2)

/** A pill amount: "0,5 IE" / "1,0 U": one decimal where that is exact (the nominal amount; the confirm shows two) */
@Composable
internal fun pillUnits(u: Double): String {
    val oneDecimal = abs(u * 10 - Math.round(u * 10)) < 1e-9
    return WidgetLogic.decimal(u, if (oneDecimal) 1 else 2) + NBSP + unitWord()
}

internal const val NBSP = "\u00A0"

private val FLOW_NUMBER_UNIT = Regex("(\\d) (?=(U|IE|g|h|min|Min\\.|%)(\\W|$))")

/** An AAPS line as it is (verbatim), only never broken between a number and its unit ("4,00 IE", "30 g") */
internal fun keepFlowUnits(text: String): String = FLOW_NUMBER_UNIT.replace(text, "$1$NBSP")

// ---------------------------------------------------------------- the frame

/** The dimmed home above the tallest sheet (a tap there is Back) */
internal val SHEET_TOP_GAP = 24.dp

/**
 * The one sheet of the flow: slides in once, ignores every touch until it has settled plus the existing
 * [InWindowSheetDefaults.LOCKOUT_MS], dims the screen behind it (a tap there = [onBack]), and takes Back. The screens
 * switch inside it, so the slide and the lockout happen once per open.
 *
 * KUSI calm wizard B (render-only, CALM_WIZARD_SPEC.md §23.5), additive: [sheetTop] puts the sheet's top at that height
 * from the top of the frame and makes it reach the bottom (a fixed height that never slices Calm home's number);
 * [scrim] replaces the dimming colour. Both null = exactly today's sheet (the 1611 renders are unchanged).
 */
@Composable
internal fun FlowFrame(onBack: () -> Unit, edge: FlowEdge, sheetTop: Dp? = null, scrim: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalCalmColors.current
    val slide = remember { Animatable(1f) }
    var accepting by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        slide.animateTo(0f, tween(InWindowSheetDefaults.SETTLE_MS))
        delay(InWindowSheetDefaults.LOCKOUT_MS)
        accepting = true
    }
    NavigationBackHandler(state = rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true, onBackCompleted = onBack)
    // every text without its own line height: 1,3 × its size, not the theme's fixed 24 sp (that took 31 dp a line at font 1,3)
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
        Box(Modifier.fillMaxSize().ignoreTouchesWhile { !accepting }) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - slide.value }
                    .background(scrim ?: FlowColors.scrim(c))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onBack)
                    .testTag(FlowTags.SCRIM)
                    .clearAndSetSemantics { }
            )
            val edgeColor = when (edge) {
                FlowEdge.NONE -> null
                FlowEdge.PUMP -> c.blue
                FlowEdge.PEN  -> FlowColors.penEdge(c)
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // FINAL_SPEC §2: the sheet never covers the status bar; a strip of the dimmed home stays to tap (= Back)
                    .then(if (sheetTop == null) Modifier.statusBarsPadding().padding(top = SHEET_TOP_GAP) else Modifier.padding(top = sheetTop).fillMaxHeight())
                    .graphicsLayer { translationY = slide.value * size.height }
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(c.surface)
                    .drawBehind {
                        // the top edge: 3 dp solid blue (pump confirm) or dashed ink (pen), never colour alone (icon, title, verb)
                        if (edgeColor != null) {
                            val w = 3.dp.toPx()
                            val effect = if (edge == FlowEdge.PEN) PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx())) else null
                            drawRoundRect(
                                edgeColor, topLeft = Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height + 40.dp.toPx()),
                                cornerRadius = CornerRadius(28.dp.toPx()), style = Stroke(width = w, pathEffect = effect)
                            )
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures { } }
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .testTag(FlowTags.SHEET)
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(c.text3.copy(alpha = 0.5f)))
                }
                content()
            }
        }
    }
}

/** A screen of the flow: a fixed [header], a middle that scrolls under the "more below" chevron, a fixed [footer] */
@Composable
internal fun ColumnScope.FlowBody(
    header: @Composable ColumnScope.() -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalCalmColors.current
    header()
    val scroll = rememberScrollState()
    Box(Modifier.weight(1f, fill = false)) {
        Column(Modifier.verticalScroll(scroll), content = content)
        if (scroll.canScrollForward) Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(36.dp)
                .background(Brush.verticalGradient(listOf(c.surface.copy(alpha = 0f), c.surface)))
                .testTag(FlowTags.MORE_BELOW)
                .clearAndSetSemantics { },
            contentAlignment = Alignment.BottomCenter
        ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = c.text2, modifier = Modifier.size(24.dp)) }
    }
    footer()
}

/**
 * "Insulin" + "Nothing is given yet" (FINAL_SPEC S1 #1): the trailing words sit at the end of the title row when both
 * fit, as drawn; otherwise (a long title, German, a large font) they go under the title. The title never shrinks.
 */
@Composable
internal fun FlowHeader(title: String, trailing: String?, leading: ImageVector? = null, leadingTint: Color = Color.Unspecified, titleSize: TextUnit = 26.sp) {
    val c = LocalCalmColors.current
    Layout(
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) {
                    Icon(leading, contentDescription = null, tint = leadingTint, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Text(title, color = c.text, fontSize = titleSize, fontWeight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.semantics { heading() })
            }
            if (trailing != null) Text(trailing, color = c.text2, fontSize = 15.sp)
        },
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp)
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val titleP = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val trailingM = measurables.getOrNull(1) ?: return@Layout layout(width, titleP.height) { titleP.place(0, 0) }
        val gap = 12.dp.roundToPx()
        val room = width - titleP.width - gap
        if (room > 0 && trailingM.maxIntrinsicWidth(constraints.maxHeight) <= room) {
            // one row: the trailing words end-aligned, their baseline near the title's
            val trailingP = trailingM.measure(constraints.copy(minWidth = 0, maxWidth = room, minHeight = 0))
            layout(width, titleP.height) {
                titleP.place(0, 0)
                trailingP.place(width - trailingP.width, (titleP.height - trailingP.height - 3.dp.roundToPx()).coerceAtLeast(0))
            }
        } else {
            val trailingP = trailingM.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val top = titleP.height + 2.dp.roundToPx()
            layout(width, top + trailingP.height) {
                titleP.place(0, 0)
                trailingP.place(0, top)
            }
        }
    }
}

/**
 * A card with words: amber for "check first" (⚠ with the word, never colour alone; the numbers semibold, the words
 * regular), neutral otherwise (AAPS's refusal: "AAPS says: … Nothing was sent.")
 */
@Composable
internal fun NoticeCard(text: String, amber: Boolean, modifier: Modifier = Modifier, tag: String = FlowTags.NOTICE, action: (@Composable () -> Unit)? = null) {
    val c = LocalCalmColors.current
    Column(
        modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (amber) c.amberSoft else c.surface2)
            .border(1.dp, if (amber) c.amber.copy(alpha = 0.6f) else c.hair, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(tag)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            if (amber) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = c.amber, modifier = Modifier.size(20.dp).padding(top = 2.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(if (amber) numbersStrong(text) else AnnotatedString(text), color = c.text, fontSize = 15.sp, lineHeight = 20.sp)
        }
        action?.let {
            Spacer(Modifier.height(6.dp))
            it()
        }
    }
}

/** A footer button: filled (blue), outlined (pen ink), or quiet (surface2); disabled = dashed border and words */
internal enum class FlowButtonStyle { PRIMARY, PEN, QUIET, DISABLED, RED }

@Composable
internal fun FlowButton(
    text: String,
    style: FlowButtonStyle,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tag: String,
    height: Dp = 56.dp,
    a11y: String? = null,
    maxLines: Int = 2
) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(height / 2)
    val enabled = onClick != null && style != FlowButtonStyle.DISABLED
    val (bg, ink) = when (style) {
        FlowButtonStyle.PRIMARY  -> c.blue to FlowColors.onBlue(c)
        FlowButtonStyle.PEN      -> c.surface to c.text
        FlowButtonStyle.QUIET    -> c.surface2 to c.text
        FlowButtonStyle.DISABLED -> c.surface to c.text2
        FlowButtonStyle.RED      -> c.red to FlowColors.onRed(c)
    }
    Box(
        modifier
            .heightIn(min = height)
            .clip(shape)
            .background(bg)
            .then(
                when (style) {
                    FlowButtonStyle.PEN      -> Modifier.border(2.dp, c.text, shape)
                    FlowButtonStyle.QUIET    -> Modifier.border(1.dp, c.hair, shape)
                    FlowButtonStyle.DISABLED -> Modifier.dashedBorder(c.hair2, height / 2)
                    FlowButtonStyle.PRIMARY,
                    FlowButtonStyle.RED      -> Modifier
                }
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics {
                role = Role.Button
                if (!enabled) disabled()
                a11y?.let { contentDescription = it }
            }
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        FitText(text, ink, 17.sp, fontWeight = FontWeight.SemiBold, maxLines = maxLines, textAlign = TextAlign.Center, minSize = 11.sp)
    }
}

/** A dashed rounded border (disabled buttons, the pen's card and cell); the dash is built once per size, not per draw */
internal fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.5.dp): Modifier = drawWithCache {
    val w = width.toPx()
    val stroke = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
    val corner = CornerRadius(radius.toPx())
    val box = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
    onDrawBehind { drawRoundRect(color, topLeft = Offset(w / 2, w / 2), size = box, cornerRadius = corner, style = stroke) }
}

/**
 * Owner, 30 Nov 2026: in a low the flow warns, it never locks. The red line of the Insulin sheet, Own amount and the
 * pump confirm: [title] ("Glucose is low: 3,6 and falling.") and [body] ("Treat the low first. …"), red border and
 * soft red fill with the ⚠ (never colour alone), one TalkBack node read once (polite live region).
 */
@Composable
internal fun LowWarningCard(
    title: String, body: String,
    // KUSI calm wizard B (render-only, CALM_WIZARD_SPEC.md §23.29 F8), additive: with [onAction] the whole card is the
    // target (≥ 48 dp) and [action] its last line; both null = exactly today's card
    action: String? = null, onAction: (() -> Unit)? = null
) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(shape)
            .background(c.soft(Tone.RED))
            .border(1.5.dp, c.red, shape)
            .then(if (onAction != null) Modifier.clickable(onClick = onAction) else Modifier)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                if (onAction != null) role = Role.Button
            }
            .testTag(FlowTags.LOW_WARNING)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = c.red, modifier = Modifier.size(20.dp).padding(top = 1.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
            Text(body, color = c.text, fontSize = 14.sp, lineHeight = 18.sp)
            if (action != null) Text(action, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** The pen's hatched band background (7 dp stripes at 135°) */
internal fun Modifier.hatched(color: Color): Modifier = drawBehind {
    val step = 7.dp.toPx() * 2
    clipRect {
        var x = -size.height
        while (x < size.width + size.height) {
            drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 7.dp.toPx() / 1.414f)
            x += step
        }
    }
}

/**
 * One quiet cell (Own amount, Pen dose, Carbs only, a quick pill): icon above a label, ≥ 54 dp, the label on up to
 * [lines] lines; [compact] puts the icon before the label in a 48 dp cell
 */
@Composable
internal fun RowScope.QuietCell(
    label: String,
    icon: ImageVector?,
    iconTint: Color,
    onClick: (() -> Unit)?,
    tag: String,
    dashed: Boolean = false,
    a11y: String? = null,
    strong: Boolean = false,
    compact: Boolean = false,
    lines: Int = 1,
    modifier: Modifier = Modifier,
    small: Boolean = false
) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(16.dp)
    val enabled = onClick != null
    if (compact) {
        Row(
            modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(shape)
                .background(if (strong && enabled) c.blueSoft else c.surface)
                .then(if (dashed) Modifier.dashedBorder(FlowColors.penDash(c), 16.dp) else Modifier.border(BorderStroke(1.dp, if (enabled) c.hair2 else c.hair), shape))
                .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    if (!enabled) disabled()
                    a11y?.let { contentDescription = it }
                }
                .testTag(tag)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (enabled) iconTint else c.text3, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            FitText(label, if (enabled) c.text else c.text3, 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, minSize = 10.sp, maxLines = 2)
        }
        return
    }
    Column(
        modifier
            .weight(1f)
            .heightIn(min = 54.dp)
            .clip(shape)
            .background(if (strong && enabled) c.blueSoft else c.surface)
            .then(if (dashed) Modifier.dashedBorder(FlowColors.penDash(c), 16.dp) else Modifier.border(BorderStroke(1.dp, if (enabled) c.hair2 else c.hair), shape))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
                a11y?.let { contentDescription = it }
            }
            .testTag(tag)
            .padding(horizontal = 4.dp, vertical = if (small) 4.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = if (enabled) iconTint else c.text3, modifier = Modifier.size(if (small) 16.dp else 20.dp))
        // "Pen-Dosis" may break after its hyphen (a zero-width space marks it), never inside "Dosis"
        FitText(label.replace("-", "-\u200B"), if (enabled) c.text else c.text3, 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, minSize = 10.sp, maxLines = lines)
    }
}

/** A strip cell with the flow's unit word (AAPS's own, Q1) in place of Calm home's */
internal fun StripCell.withUnit(unit: String?): StripCell = StripCell(
    label = label, value = value, valueColor = valueColor, unit = unit, sub = sub, extra = extra, valueEdge = valueEdge,
    valueFill = valueFill, strike = strike, subColor = subColor, subStrong = subStrong, tag = tag, subLines = subLines
)

/** A small progress track (the confirm's expiry) */
@Composable
internal fun Track(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val c = LocalCalmColors.current
    Canvas(modifier.fillMaxWidth().height(4.dp).clearAndSetSemantics { }) {
        drawRoundRect(c.hair2, cornerRadius = CornerRadius(2.dp.toPx()))
        drawRoundRect(color, size = androidx.compose.ui.geometry.Size(size.width * fraction.coerceIn(0f, 1f), size.height), cornerRadius = CornerRadius(2.dp.toPx()))
    }
}

/** The dock: the 56 dp action row at the bottom, where the home buttons are */
@Composable
internal fun DockRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = ThumbMetrics.DOCK_HEIGHT).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}
