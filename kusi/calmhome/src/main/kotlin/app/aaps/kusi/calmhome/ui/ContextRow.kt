package app.aaps.kusi.calmhome.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SensorsOff
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.BannerKind
import app.aaps.kusi.calmhome.model.BgQuality
import app.aaps.kusi.calmhome.model.BolusPhase
import app.aaps.kusi.calmhome.model.ContextRow
import app.aaps.kusi.calmhome.model.FlatLoop
import app.aaps.kusi.calmhome.model.LoopLine
import app.aaps.kusi.calmhome.model.PumpRuns
import app.aaps.kusi.calmhome.model.TempBasalNow
import app.aaps.kusi.calmhome.model.Tone
import app.aaps.kusi.calmhome.model.UrgentBanner
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

// ---------------------------------------------------------------- URGENT banner (§7: never hidden, not dismissable here)

/**
 * D/SPEC R2.2 #15: a title that would wrap breaks at its separators and drops the dot ("Pod-Fehler / Insulin
 * gestoppt", "Loop not running / 16 min"), so a dot never ends a line. [width] = the title's room in px, [measure] =
 * the one-line width of a text in px. Pure.
 */
internal fun separatorBreak(text: String, width: Int, measure: (String) -> Int): String =
    if (TITLE_SEPARATOR in text && measure(text) > width) text.replace(TITLE_SEPARATOR, "\n") else text

private const val TITLE_SEPARATOR = " · "

/**
 * Panel nits X1 / R3 (said once): the AAPS text under the banner's [title], without what the title says already. A
 * leading "<title>:" goes (the loop watchdog's "Loop läuft nicht: seit 16 min keine Loop-Entscheidung, …" under "Loop
 * läuft nicht"), and the rest starts with a capital; a text that is only the title goes (null). Case and surrounding
 * spaces do not matter; anything else is kept verbatim. Pure, display only: the full text is one tap away in the notes.
 */
internal fun bannerMessage(text: String, title: String, locale: Locale): String? {
    val t = text.trim()
    val head = title.trim()
    if (t.isEmpty() || t.trimEnd('.', '!').equals(head, ignoreCase = true)) return null
    if (head.isEmpty() || !t.regionMatches(0, head, 0, head.length, ignoreCase = true)) return t
    val rest = t.substring(head.length).trimStart()
    val sep = BANNER_TITLE_SEPARATORS.firstOrNull { rest.startsWith(it) } ?: return t
    val body = rest.substring(sep.length).trim().ifEmpty { return null }
    return body.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}

/** What may follow a repeated title in AAPS's text ("Loop not running: …", "Pod fault – …") */
private val BANNER_TITLE_SEPARATORS = listOf(":", "–", "—", "·", "- ")

/** The one-line width of [text] in [style], px */
private fun TextMeasurer.oneLine(text: String, style: TextStyle): Int = measure(text, style, maxLines = 1, softWrap = false).size.width

/**
 * The URGENT banner. [width]: the banner's width (the middle's), so a title that would wrap breaks at its separator
 * ([separatorBreak]); unspecified = the title wraps as it is.
 */
@Composable
fun UrgentBannerView(b: UrgentBanner, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = Dp.Unspecified) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val title = when (b.kind) {
        BannerKind.POD_FAULT        -> stringResource(R.string.kusi_calm_banner_pod_fault)
        BannerKind.POD_ALERT        -> stringResource(R.string.kusi_calm_banner_pod_alert)
        BannerKind.PUMP_UNREACHABLE -> stringResource(if (b.patchPump) R.string.kusi_calm_banner_pod_unreachable else R.string.kusi_calm_banner_pump_unreachable)
        BannerKind.BOLUS_FAILED     -> stringResource(R.string.kusi_calm_banner_bolus_failed)
        BannerKind.NO_READINGS      -> stringResource(R.string.kusi_calm_banner_no_readings)
        BannerKind.LOOP_NOT_RUNNING -> stringResource(R.string.kusi_calm_banner_loop_not_running)
        BannerKind.OTHER            -> stringResource(R.string.kusi_calm_banner_other)
    }
    val consequence = when (b.kind) {
        BannerKind.POD_FAULT        -> stringResource(R.string.kusi_calm_banner_pod_fault_consequence)
        // re-panel 1603 (SF2, §7): what the pod runs meanwhile, then that the loop cannot change it
        BannerKind.PUMP_UNREACHABLE -> b.pumpRuns?.let { stringResource(R.string.kusi_calm_banner_unreachable_runs, pumpRunsText(it, b.patchPump)) }
            ?: stringResource(if (b.patchPump) R.string.kusi_calm_banner_pod_unreachable_consequence else R.string.kusi_calm_banner_pump_unreachable_consequence)
        BannerKind.NO_READINGS      -> stringResource(R.string.kusi_calm_banner_no_readings_consequence)
        else                        -> null
    }
    val ink = c.urgentInk
    // redesign (SCALE_REVIEW §5.4): radius 16, icon 20, title 15 / 700, consequence 15 / 600, AAPS text 13
    val messageStyle = TextStyle(color = ink.copy(alpha = 0.85f), fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE)
    val tm = rememberTextMeasurer()
    val oneLine = tm.measure("Ag", messageStyle).size.height
    val time = f.time(b.at)
    val shownTitle = if (width == Dp.Unspecified) title else with(LocalDensity.current) {
        val room = width - BANNER_PAD_H * 2 - CalmSize.ROW_ICON - BANNER_ICON_GAP - CalmSize.CHEVRON
        separatorBreak(title, room.roundToPx() - tm.oneLine(time, BANNER_TIME_STYLE)) { tm.oneLine(it, BANNER_TITLE_STYLE) }
    }
    // The AAPS text, verbatim, on its own quieter line. "Pump not reached" drops it: AAPS's "Pump unreachable" only
    // repeats the title (SF6); so does "No glucose readings" (R3: AAPS's "Missed BG readings" / "BZ-Werte fehlen" says
    // the title again, the consequence says the rest). A text that starts with the title loses that start (X1). It is
    // one tap away in the notes ("›").
    val locale = LocalConfiguration.current.locales[0]
    val aapsText = bannerMessage(b.text, title, locale)
        ?.takeIf { b.kind != BannerKind.PUMP_UNREACHABLE && b.kind != BannerKind.NO_READINGS }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CalmSize.ROW_RADIUS))
            .background(c.urgent)
            .then(if (c.dark) Modifier.border(1.5.dp, c.red, RoundedCornerShape(CalmSize.ROW_RADIUS)) else Modifier)
            .clickable(onClick = onClick)
            .semantics { liveRegion = LiveRegionMode.Assertive; role = Role.Button }
            .padding(horizontal = BANNER_PAD_H, vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = ink, modifier = Modifier.padding(top = 2.dp).size(CalmSize.ROW_ICON))
        Spacer(Modifier.width(BANNER_ICON_GAP))
        BannerTexts(
            oneLinePx = oneLine,
            modifier = Modifier.weight(1f),
            header = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(shownTitle, color = ink, style = BANNER_TITLE_STYLE, lineHeight = CalmType.TITLE_LINE, modifier = Modifier.weight(1f))
                    Text(time, color = ink.copy(alpha = 0.9f), style = BANNER_TIME_STYLE)
                    // a tap opens the notes with the full AAPS text (the text below may be cut with "…" on a full screen)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = ink.copy(alpha = 0.9f), modifier = Modifier.size(CalmSize.CHEVRON))
                }
            },
            // M4 / m4 / SF7: Calm home's consequence sentence comes first and is never cut; the AAPS text below it gives
            // way with "…" (or goes) when the screen is full. Without a consequence the AAPS text keeps at least a line.
            consequence = {
                if (consequence != null) Text(
                    consequence, color = ink, fontSize = CalmType.TITLE, lineHeight = CalmType.TITLE_LINE, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag(CalmTags.BANNER_CONSEQUENCE)
                )
            },
            message = {
                if (aapsText != null) Text(
                    aapsText, style = messageStyle, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(CalmTags.BANNER_TEXT)
                )
            },
            messageGivesWay = consequence != null,
            more = { if (b.more > 0) Text(stringResource(R.string.kusi_calm_banner_more, b.more), color = ink, fontSize = CalmType.BODY, fontWeight = FontWeight.Medium) }
        )
    }
}

private val BANNER_PAD_H = 16.dp
private val BANNER_ICON_GAP = 12.dp
private val BANNER_TITLE_STYLE = TextStyle(fontSize = CalmType.TITLE, fontWeight = FontWeight.Bold)
private val BANNER_TIME_STYLE = TextStyle(fontSize = CalmType.BODY, fontWeight = FontWeight.Medium)

/**
 * The banner's texts: the header (title, time), Calm home's consequence and the "+n more" line keep their full size;
 * the AAPS text takes the rest of the height it is given and is cut with "…" to the lines that fit. With a consequence
 * ([messageGivesWay]) it may go entirely; without one it keeps at least one line. Intrinsic heights: max = all lines,
 * min = header + consequence + (one line of AAPS text without a consequence) + more.
 */
@Composable
private fun BannerTexts(
    oneLinePx: Int,
    header: @Composable () -> Unit,
    consequence: @Composable () -> Unit,
    message: @Composable () -> Unit,
    more: @Composable () -> Unit,
    messageGivesWay: Boolean,
    modifier: Modifier = Modifier
) {
    val policy = remember(oneLinePx, messageGivesWay) { BannerTextsPolicy(oneLinePx, messageGivesWay) }
    Layout(contents = listOf(header, consequence, message, more), modifier = modifier, measurePolicy = policy)
}

private class BannerTextsPolicy(private val oneLine: Int, private val messageGivesWay: Boolean) : MultiContentMeasurePolicy {

    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (headerM, consequenceM, messageM, moreM) = measurables
        val w = constraints.maxWidth
        val loose = Constraints(maxWidth = w)
        val headerP = headerM.map { it.measure(loose) }
        val consequenceP = consequenceM.map { it.measure(loose) }
        val moreP = moreM.map { it.measure(loose) }
        val fixed = headerP.sumOf { it.height } + consequenceP.sumOf { it.height } + moreP.sumOf { it.height }
        val left = if (constraints.hasBoundedHeight) constraints.maxHeight - fixed else Constraints.Infinity
        val room = when {
            !constraints.hasBoundedHeight -> Constraints.Infinity
            messageGivesWay               -> left
            else                          -> max(oneLine, left)
        }
        // less than one line left beside a consequence: the AAPS text is not placed (it is one tap away in the notes)
        val messageP = if (room < oneLine) emptyList() else messageM.map { it.measure(Constraints(maxWidth = w, maxHeight = room)) }
        val h = fixed + messageP.sumOf { it.height }
        return layout(w, if (constraints.hasBoundedHeight) h.coerceAtMost(max(constraints.maxHeight, constraints.minHeight)) else h) {
            var y = 0
            (headerP + consequenceP + messageP + moreP).forEach { it.place(0, y); y += it.height }
        }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int =
        measurables.flatten().sumOf { it.maxIntrinsicHeight(width) }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int {
        val (headerM, consequenceM, messageM, moreM) = measurables
        val message = if (messageGivesWay) 0 else min(oneLine, messageM.sumOf { it.maxIntrinsicHeight(width) })
        return headerM.sumOf { it.maxIntrinsicHeight(width) } + consequenceM.sumOf { it.maxIntrinsicHeight(width) } + message +
            moreM.sumOf { it.maxIntrinsicHeight(width) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        measurables.flatten().maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        measurables.flatten().maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
}

// ---------------------------------------------------------------- loop line (§4.4)

/**
 * The loop line under the number (open loop, LGS, loop off, a mode behind a running bolus; see [CalmQuiet.linePlace]).
 * Redesign: 13 sp, the words in their tone at 500, the detail in text2.
 */
@Composable
fun LoopLineView(line: LoopLine, modifier: Modifier = Modifier) {
    val c = LocalCalmColors.current
    val color = if (line.tone == Tone.NEUTRAL) c.text else c.tone(line.tone)
    val (title, detail) = loopLineTexts(line)
    // one text that wraps only when it must ("Loop holds basal at 0 U/h · since 02:58"), so the curve keeps its room
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium)) { append(title) }
            if (detail != null) withStyle(SpanStyle(color = if (line.tone == Tone.NEUTRAL) c.text2 else color)) { append(" · $detail") }
        },
        fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE, textAlign = TextAlign.Center, modifier = modifier.fillMaxWidth()
    )
}

/**
 * "What the pump delivers now" as the context row's foot line (redesign, D S3/S5/S8): under a divider, 13 sp in the
 * row's ink (`text`, never text2 or text3: a safety line), left-aligned with the row's text.
 */
@Composable
private fun RowFootLine(line: LoopLine, ink: Color, divider: Color) {
    val (title, detail) = loopLineTexts(line)
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(divider))
    Spacer(Modifier.height(8.dp))
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(title) }
            if (detail != null) append(" · $detail")
        },
        color = ink, fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE,
        // aligned with the row's title, right of the icon tile
        modifier = Modifier.fillMaxWidth().padding(start = CalmSize.ROW_TILE + ROW_TILE_GAP).testTag(CalmTags.ROW_FOOT)
    )
}

/** The loop line's words: its title ("Loop holds basal at 0 U/h") and the detail after " · " ("since 14:14") */
@Composable
internal fun loopLineTexts(line: LoopLine): Pair<String, String?> {
    val f = LocalCalmFormat.current
    return when (line) {
        is LoopLine.AddingInsulin -> stringResource(R.string.kusi_calm_line_adding) to listOfNotNull(
            line.rate?.let { stringResource(R.string.kusi_calm_line_temp_basal, f.insulin(it)) },
            line.smbAmount?.let { stringResource(R.string.kusi_calm_line_smb, f.insulin(it), (line.smbMinutesAgo ?: 0L).toInt()) }
        ).joinToString(" · ").ifEmpty { null }

        // C21: "stopped" is reserved for a pod or pump that does not deliver; the loop holds or lowers the basal
        is LoopLine.StoppedBasal  -> stringResource(R.string.kusi_calm_line_holds_basal) to when {
            line.capped        -> stringResource(R.string.kusi_calm_line_zero_long)
            line.since != null -> stringResource(R.string.kusi_calm_line_zero_since, f.time(line.since))
            else               -> null
        }

        is LoopLine.LoweredBasal  -> stringResource(R.string.kusi_calm_line_lowered_basal_to, f.insulin(line.rate)) to null
        is LoopLine.PumpNow       -> pumpNowText(line.tempBasal) to listOfNotNull(
            line.tempBasal?.let { stringResource(R.string.kusi_calm_line_then_normal) },
            stringResource(R.string.kusi_calm_line_waits_for_glucose).takeIf { line.waitsForGlucose }
        ).joinToString(" · ").ifEmpty { null }
        LoopLine.OpenLoop         -> stringResource(R.string.kusi_calm_line_open) to null
        LoopLine.Lgs              -> stringResource(R.string.kusi_calm_line_lgs) to null
        LoopLine.Disabled         -> stringResource(R.string.kusi_calm_line_disabled) to null
        is LoopLine.Mode          -> modeTitle(line.row) to modeSub(line.row)
    }
}

@Composable
private fun pumpNowText(tb: TempBasalNow?): String {
    val f = LocalCalmFormat.current
    return when {
        tb == null         -> stringResource(R.string.kusi_calm_line_pump_normal)
        tb.endsAt != null  -> stringResource(R.string.kusi_calm_line_pump_tbr_until, f.insulin(tb.rate), f.time(tb.endsAt))
        else               -> stringResource(R.string.kusi_calm_line_pump_tbr, f.insulin(tb.rate))
    }
}

/**
 * Re-panel 1603 (SF2): "Pod: temp basal 1,40 U/h until 14:46, then normal basal", "Pod: temp basal 1,40 U/h" (no end
 * known) or "Pod: normal basal" ("Pump: …" on a tube pump), from the temp basal AAPS has stored
 */
@Composable
internal fun pumpRunsText(runs: PumpRuns, patchPump: Boolean): String {
    val f = LocalCalmFormat.current
    val device = stringResource(if (patchPump) R.string.kusi_calm_device_pod else R.string.kusi_calm_device_pump)
    val tb = runs.tempBasal
    return when {
        tb == null        -> stringResource(R.string.kusi_calm_runs_normal, device)
        tb.endsAt != null -> stringResource(R.string.kusi_calm_runs_tbr_until, device, f.insulin(tb.rate), f.time(tb.endsAt))
        else              -> stringResource(R.string.kusi_calm_runs_tbr, device, f.insulin(tb.rate))
    }
}

/** MF3: "Pump: temp basal 1,40 U/h until 14:46, then normal basal · no new SMB" */
@Composable
private fun loopNotRunningSub(tb: TempBasalNow?): String {
    val f = LocalCalmFormat.current
    return when {
        tb == null        -> stringResource(R.string.kusi_calm_row_loop_sub_normal)
        tb.endsAt != null -> stringResource(R.string.kusi_calm_row_loop_sub_tbr_until, f.insulin(tb.rate), f.time(tb.endsAt))
        else              -> stringResource(R.string.kusi_calm_row_loop_sub_tbr, f.insulin(tb.rate))
    }
}

@Composable
private fun modeTitle(row: ContextRow.ModeRow): String {
    val f = LocalCalmFormat.current
    val until = row.until?.let { f.time(it) }
    return when (row) {
        is ContextRow.Paused           -> until?.let { stringResource(R.string.kusi_calm_row_paused_until, it) } ?: stringResource(R.string.kusi_calm_row_paused)
        is ContextRow.ClockChangePause -> until?.let { stringResource(R.string.kusi_calm_row_clock_change_until, it) } ?: stringResource(R.string.kusi_calm_row_clock_change)
        is ContextRow.SuperBolus       -> until?.let { stringResource(R.string.kusi_calm_row_super_bolus_until, it) } ?: stringResource(R.string.kusi_calm_row_super_bolus)
        is ContextRow.Disconnected     -> until?.let { stringResource(R.string.kusi_calm_row_disconnected_until, it) } ?: stringResource(R.string.kusi_calm_row_disconnected)
    }
}

/** A pause keeps the normal basal (PumpCommandGate): never worded as "insulin stops". Only a disconnect stops all insulin. */
@Composable
private fun modeSub(row: ContextRow.ModeRow): String = when (row) {
    is ContextRow.Paused, is ContextRow.ClockChangePause -> stringResource(R.string.kusi_calm_row_paused_sub)
    is ContextRow.SuperBolus                             -> stringResource(R.string.kusi_calm_row_super_bolus_sub)
    is ContextRow.Disconnected                           -> stringResource(R.string.kusi_calm_row_disconnected_sub)
}

// ---------------------------------------------------------------- context slot (§4.5)

/**
 * The one context row. The verbs only navigate to existing AAPS screens (Open pod, Check loop, Resume…, Open the CGM
 * app; step 2: "Carbs eaten" → the stock carbs dialog, "Record pen dose" → the stock insulin dialog) or are the stock
 * Stop of a running bolus. A verb this phone's role does not allow (null callback) is not shown.
 *
 * Redesign 29 Nov 2026 (SCALE_REVIEW §5.4): radius 16, icon 20 in a 32 dp tile, title 15 / 600, sub 13; verbs 40 dp
 * drawn in a 48 dp target, radius 12, 15 / 600; Stop stays 48 dp drawn and filled. [foot] is the loop line ("what the
 * pump delivers now") as the row's foot line under a divider ([CalmQuiet.linePlace]).
 */
@Composable
fun ContextRowView(
    row: ContextRow,
    patchPump: Boolean,
    viewingOnly: Boolean,
    cb: CalmCallbacks,
    eatReminder: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    foot: LoopLine? = null,
    /**
     * CHANGE 3: the OK that hides this row ([app.aaps.kusi.calmhome.model.RowDismiss]), on "Carbs needed" and on LOW /
     * URGENT LOW (left of Carbs eaten); null = the OK on Carbs needed is [CalmCallbacks.onCarbsOk], no OK on LOW
     */
    onOk: (() -> Unit)? = null,
    /** CHANGE 3: TalkBack's "Hide" on the row's text (a swipe's twin), null = the row cannot be hidden */
    hide: (() -> Unit)? = null,
    /** the unit of the LOW OK's TalkBack label ("falls 0,5 mmol/L further") */
    mmol: Boolean = true
) {
    val hideLabel = stringResource(R.string.kusi_calm_dismiss_action)
    val hideAction = hide?.let { h -> listOf(CustomAccessibilityAction(hideLabel) { h(); true }) }
    if (row is ContextRow.EatReminder) {
        Box(modifier.fillMaxWidth().then(if (hideAction != null) Modifier.semantics { customActions = hideAction } else Modifier)) { eatReminder() }
        return
    }
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val tone = c.tone(row.tone)
    val openPodLabel = stringResource(if (patchPump) R.string.kusi_calm_row_open_pod else R.string.kusi_calm_row_open_pump)
    data class Spec(
        val icon: ImageVector, val title: String, val sub: String?, val verb: String?, val onVerb: (() -> Unit)?,
        /** a second, quieter verb left of the first (Record pen dose, the OK on "Carbs needed") */
        val verb2: String? = null, val onVerb2: (() -> Unit)? = null,
        /** the quiet verb's glyph (the pen; none for OK), its TalkBack label (null = its text) and its test tag */
        val verb2Icon: ImageVector? = Icons.Filled.Edit, val verb2Label: String? = null, val verb2Tag: String? = null,
        /** a second line under [sub] ("20 g recorded 03:13") */
        val sub2: String? = null
    )
    val carbsEaten = stringResource(R.string.kusi_calm_row_carbs_eaten)
    val onCarbs = cb.onCarbs.takeUnless { viewingOnly }
    // the OK on "Carbs needed" (CarbsAck; CHANGE 3: the same dismissal as its swipe), and on LOW / URGENT LOW (owner, 30 Nov)
    val onCarbsOk = onOk ?: cb.onCarbsOk.takeUnless { viewingOnly }
    // the 0,5 mmol/L (9 mg/dL) a LOW falls further before its row comes back, in the user's unit
    val lowStep = if (mmol) "0${java.text.DecimalFormatSymbols.getInstance(f.locale).decimalSeparator}5 mmol/L" else "9 mg/dL"
    val onPen = cb.onAnyAmount.takeUnless { viewingOnly }
    if (row is ContextRow.InRange24h) {
        // C37 / Loop adoption 10: quiet, no verb, no colour; any real state replaces it at once
        Text(
            stringResource(R.string.kusi_calm_row_in_range_24h, row.percent),
            color = c.text2, fontSize = CalmType.BODY, textAlign = TextAlign.Center,
            modifier = modifier.fillMaxWidth().testTag(CalmTags.CONTEXT_ROW).then(if (hideAction != null) Modifier.semantics { customActions = hideAction } else Modifier)
        )
        return
    }
    val spec: Spec = when (row) {
        // Loop adoption 3: Starting, Delivering, Stopping; Stop is never delayed, hidden or latched
        is ContextRow.BolusRunning   -> Spec(
            Icons.Filled.WaterDrop,
            when (row.phase) {
                BolusPhase.STARTING   -> stringResource(R.string.kusi_calm_row_bolus_starting, f.insulin(row.total))
                BolusPhase.DELIVERING -> stringResource(R.string.kusi_calm_row_delivering, f.insulin(row.delivered), f.insulin(row.total))
                BolusPhase.STOPPING   -> stringResource(R.string.kusi_calm_row_bolus_stopping, f.insulin(row.delivered), f.insulin(row.total))
            },
            null,
            stringResource(R.string.kusi_calm_row_stop), if (cb.stopEnabled && row.phase != BolusPhase.STOPPING) cb.onStopBolus else null
        )

        // MF5: an hourglass until the record arrives (Insulin is locked meanwhile), the check only once delivered
        is ContextRow.BolusDone      -> Spec(
            if (row.delivered == null) Icons.Filled.HourglassTop else Icons.Filled.CheckCircle,
            when {
                row.delivered == null -> stringResource(R.string.kusi_calm_row_bolus_sent_waiting, f.insulin(row.planned))
                row.stopped           -> stringResource(R.string.kusi_calm_row_bolus_stopped_of, f.insulin(row.delivered), f.insulin(row.planned))
                else                  -> stringResource(R.string.kusi_calm_row_bolus_delivered, f.insulin(row.delivered))
            },
            null, null, null
        )

        // C23: the row adds the next step, never the banner's sentence again: the pen line only where it is offered
        ContextRow.PodFault          -> Spec(
            Icons.Filled.Warning, stringResource(R.string.kusi_calm_row_pod_fault),
            onPen?.let { stringResource(R.string.kusi_calm_row_pod_fault_sub_pen) },
            openPodLabel, cb.onOpenPod?.takeUnless { viewingOnly },
            verb2 = onPen?.let { stringResource(R.string.kusi_calm_row_record_pen) }, onVerb2 = onPen
        )

        // not a fault: the pod is fine, delivery is suspended. The fix is "Resume delivery" in the pump screen.
        ContextRow.PodSuspended      -> Spec(
            Icons.Filled.PauseCircle,
            stringResource(if (patchPump) R.string.kusi_calm_row_pod_suspended else R.string.kusi_calm_row_pump_suspended),
            stringResource(R.string.kusi_calm_row_pod_suspended_sub),
            openPodLabel, cb.onOpenPod?.takeUnless { viewingOnly }
        )

        // MF3 / M5: the state in words first ("Loop not running · 16 min"), then what the pump does meanwhile, unless the
        // "Pod not reached" banner above says that already (said once)
        is ContextRow.LoopNotRunning -> Spec(
            Icons.Filled.SyncProblem,
            row.ageMin?.let { stringResource(R.string.kusi_calm_row_loop_not_running_min, it.toInt()) } ?: stringResource(R.string.kusi_calm_banner_loop_not_running),
            if (row.pumpInBanner) null else loopNotRunningSub(row.tempBasal),
            stringResource(R.string.kusi_calm_row_check_loop), cb.onCheckLoop?.takeUnless { viewingOnly }
        )

        // SF6 / S5: only while a newer URGENT notification holds the banner (the "Pod not reached" banner says all of it
        // itself: said once): the device in one word and since when, what the pod runs meanwhile (§7), then its verb
        is ContextRow.PumpNotReached -> Spec(
            Icons.Filled.BluetoothDisabled,
            row.since?.let { stringResource(if (patchPump) R.string.kusi_calm_row_pod_not_reached_since else R.string.kusi_calm_row_pump_not_reached_since, f.time(it)) }
                ?: stringResource(if (patchPump) R.string.kusi_calm_row_pod_not_reached else R.string.kusi_calm_row_pump_not_reached),
            pumpRunsText(row.pumpRuns, patchPump),
            openPodLabel, cb.onOpenPod?.takeUnless { viewingOnly }
        )

        is ContextRow.Low            -> Spec(
            Icons.AutoMirrored.Filled.TrendingDown,
            stringResource(
                when {
                    row.stale  -> R.string.kusi_calm_row_last_low
                    row.urgent -> R.string.kusi_calm_row_very_low
                    else       -> R.string.kusi_calm_row_low
                }
            ),
            // the amount only when AAPS posted one: the copy never invents a gram figure
            row.carbsReq.takeIf { it > 0 }?.let { stringResource(R.string.kusi_calm_row_carbs_needed, it) },
            onCarbs?.let { carbsEaten }, onCarbs,
            // CHANGE 3: OK hides the LOW row (back after 15 min or on any worsening, RowDismiss); the hero stays red. Never on
            // URGENT LOW (owner, 30 Nov 2026: not dismissible, onOk is null there)
            verb2 = onOk?.let { stringResource(R.string.kusi_calm_row_low_ok) }, onVerb2 = onOk,
            verb2Icon = null,
            verb2Label = stringResource(R.string.kusi_calm_ok_low_a11y, lowStep),
            verb2Tag = CalmTags.LOW_OK,
            sub2 = row.recorded?.let { stringResource(R.string.kusi_calm_row_carbs_recorded, f.grams(it.grams), f.time(it.at)) }
        )

        // the quiet OK (no dialog) beside Carbs eaten: hides this row until AAPS asks for 5 g more, glucose goes low, carbs
        // are entered or 30 min have passed (CarbsAck); the stock dialog stays the main verb
        is ContextRow.CarbsRequired  -> Spec(
            Icons.Filled.Restaurant, stringResource(R.string.kusi_calm_row_carbs_needed_title), stringResource(R.string.kusi_calm_row_carbs_needed, row.carbsReq),
            onCarbs?.let { carbsEaten }, onCarbs,
            verb2 = onCarbsOk?.let { stringResource(R.string.kusi_calm_row_carbs_ok) }, onVerb2 = onCarbsOk,
            verb2Icon = null, verb2Label = stringResource(R.string.kusi_calm_a11y_carbs_ok), verb2Tag = CalmTags.CARBS_OK,
            sub2 = row.recorded?.let { stringResource(R.string.kusi_calm_row_carbs_recorded, f.grams(it.grams), f.time(it.at)) }
        )

        // said once: under AAPS's missed-readings banner, whose consequence is this sentence, the row keeps its age and verb
        is ContextRow.NoGlucose      -> Spec(
            Icons.Filled.SensorsOff,
            row.minutes?.let { stringResource(R.string.kusi_calm_row_no_glucose, it.toInt()) } ?: stringResource(R.string.kusi_calm_row_no_glucose_never),
            if (row.loopInBanner) null else stringResource(R.string.kusi_calm_row_no_glucose_sub),
            cb.cgmAppName?.let { stringResource(R.string.kusi_calm_row_open_app, it) }, cb.onOpenCgm
        )

        // C05: the stock overview's BG quality badge, re-hosted as a row; RECALCULATED (1-min) is never flagged.
        // Re-panel 1603: flat says what to do (a fingerstick before dosing) and what the loop does, where that is known
        is ContextRow.BgQualityRow   -> Spec(
            Icons.Filled.SensorsOff,
            stringResource(if (row.quality == BgQuality.DOUBLED) R.string.kusi_calm_row_bg_doubled else R.string.kusi_calm_row_bg_flat),
            if (row.quality == BgQuality.DOUBLED) stringResource(R.string.kusi_calm_row_bg_doubled_sub)
            else listOfNotNull(
                stringResource(R.string.kusi_calm_row_bg_flat_sub),
                when (row.flatLoop) {
                    FlatLoop.HOLDS -> stringResource(R.string.kusi_calm_row_bg_flat_loop_holds)
                    FlatLoop.ACTS  -> stringResource(R.string.kusi_calm_row_bg_flat_loop_acts)
                    null           -> null
                }
            ).joinToString(" · "),
            cb.cgmAppName?.let { stringResource(R.string.kusi_calm_row_open_app, it) }, cb.onOpenCgm
        )

        is ContextRow.Paused         -> Spec(Icons.Filled.Pause, modeTitle(row), modeSub(row), stringResource(R.string.kusi_calm_row_resume), cb.onResume?.takeUnless { viewingOnly })
        is ContextRow.ClockChangePause -> Spec(Icons.Filled.Schedule, modeTitle(row), modeSub(row), null, null)
        is ContextRow.SuperBolus     -> Spec(Icons.Filled.Bolt, modeTitle(row), modeSub(row), null, null)
        is ContextRow.Disconnected   -> Spec(Icons.Filled.PowerSettingsNew, modeTitle(row), modeSub(row), stringResource(R.string.kusi_calm_row_reconnect), cb.onResume?.takeUnless { viewingOnly })
        ContextRow.EatReminder, is ContextRow.InRange24h -> error("handled above")
    }
    val urgentFill = row.tone == Tone.URGENT
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth().testTag(CalmTags.CONTEXT_ROW)) {
    // One verb sits right of the text when it takes at most 40 % of the row and the title still fits on one line beside
    // it (review fix: never "No glucose for / 20 min" squeezed beside the verb); two verbs, a long verb at a large font,
    // or a title that would wrap put the verb under the text, right-aligned, as D does. Never cut.
    val textW = maxWidth - CalmSize.ROW_PAD * 2 - CalmSize.ROW_TILE - ROW_TILE_GAP
    val verbW = spec.verb?.let { v ->
        with(density) {
            if (row is ContextRow.BolusRunning) tm.oneLine(v, STOP_STYLE).toDp() + STOP_PAD_H * 2 + STOP_GLYPH + STOP_GLYPH_GAP
            else tm.oneLine(v, VERB_STYLE).toDp() + VERB_PAD_H * 2
        }
    }
    val titleW = with(density) { tm.oneLine(spec.title, ROW_TITLE_STYLE).toDp() }
    val inline = row is ContextRow.BolusRunning ||
        (spec.verb != null && spec.onVerb != null && spec.verb2 == null && verbW != null && verbW <= maxWidth * 0.4f &&
            titleW <= textW - VERB_GAP - verbW)
    // D R2.2 #15: a title that still wraps breaks at its separator and drops the dot
    val titleRoom = if (inline && verbW != null) textW - VERB_GAP - verbW else textW
    val title = with(density) { separatorBreak(spec.title, titleRoom.roundToPx()) { tm.oneLine(it, ROW_TITLE_STYLE) } }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CalmSize.ROW_RADIUS))
            .background(if (urgentFill) c.urgent else c.soft(row.tone))
            .border(1.5.dp, if (urgentFill) c.red else tone.copy(alpha = 0.85f), RoundedCornerShape(CalmSize.ROW_RADIUS))
            .heightIn(min = CalmSize.ROW_MIN)
            .padding(CalmSize.ROW_PAD)
    ) {
        val ink = if (urgentFill) c.urgentInk else c.text
        val inkSub = if (urgentFill) c.urgentInk.copy(alpha = 0.9f) else c.text2
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(CalmSize.ROW_TILE)
                    .clip(RoundedCornerShape(CalmSize.ROW_TILE_RADIUS))
                    .background(if (urgentFill) c.urgentInk.copy(alpha = 0.18f) else tone),
                contentAlignment = Alignment.Center
            ) { Icon(spec.icon, contentDescription = null, tint = if (urgentFill) c.urgentInk else c.bg, modifier = Modifier.size(CalmSize.ROW_ICON)) }
            Spacer(Modifier.width(ROW_TILE_GAP))
            // CHANGE 3: the row's words are one node with TalkBack's "Hide" (the verbs stay their own buttons)
            Column(Modifier.weight(1f).then(if (hideAction != null) Modifier.semantics(mergeDescendants = true) { customActions = hideAction } else Modifier)) {
                Text(title, color = ink, style = ROW_TITLE_STYLE, lineHeight = CalmType.TITLE_LINE)
                spec.sub?.let { Text(it, color = inkSub, fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE) }
                spec.sub2?.let { Text(it, color = ink, fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE, fontWeight = FontWeight.SemiBold) }
            }
            if (row is ContextRow.BolusRunning) {
                Spacer(Modifier.width(VERB_GAP))
                when {
                    // Stopping: the word with a spinner in place of the button, so the tap visibly registered (SF12: a full
                    // track ring under the arc, so it reads as a spinner in every frame)
                    row.phase == BolusPhase.STOPPING        -> Box(Modifier.size(CalmSize.STOP), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = c.blue, trackColor = c.blue.copy(alpha = 0.25f), strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                    }
                    // C25: the most visible control while a bolus runs: filled red with a square stop glyph
                    spec.verb != null && spec.onVerb != null -> StopVerb(spec.verb, spec.onVerb)
                }
            } else if (inline && spec.verb != null && spec.onVerb != null) {
                Spacer(Modifier.width(VERB_GAP))
                Verb(spec.verb, if (urgentFill) c.urgentInk else tone, if (urgentFill) c.urgent else c.bg, spec.onVerb)
            }
        }
        if (row is ContextRow.BolusRunning) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (row.percent / 100f).coerceIn(0f, 1f) },
                color = c.blue,
                trackColor = c.blue.copy(alpha = 0.2f),
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
            )
        } else if (!inline && ((spec.verb != null && spec.onVerb != null) || (spec.verb2 != null && spec.onVerb2 != null))) {
            Spacer(Modifier.height(4.dp))
            // two verbs that do not fit side by side (large font) wrap: the main verb stays whole, never cut (step 5)
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(0.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                if (spec.verb2 != null && spec.onVerb2 != null) QuietVerb(
                    spec.verb2, if (urgentFill) c.urgentInk else c.text, spec.onVerb2, icon = spec.verb2Icon, label = spec.verb2Label,
                    modifier = spec.verb2Tag?.let { Modifier.testTag(it) } ?: Modifier
                )
                if (spec.verb != null && spec.onVerb != null) Verb(spec.verb, if (urgentFill) c.urgentInk else tone, if (urgentFill) c.urgent else c.bg, spec.onVerb)
            }
        }
        if (foot != null) RowFootLine(foot, ink, if (urgentFill) c.urgentInk.copy(alpha = 0.25f) else tone.copy(alpha = 0.3f))
    }
    }
}

private val ROW_TILE_GAP = 12.dp
private val VERB_GAP = 8.dp
private val VERB_PAD_H = 16.dp
private val STOP_PAD_H = 16.dp
private val STOP_GLYPH = 12.dp
private val STOP_GLYPH_GAP = 8.dp
private val ROW_TITLE_STYLE = TextStyle(fontSize = CalmType.TITLE, fontWeight = FontWeight.SemiBold)
private val VERB_STYLE = TextStyle(fontSize = CalmType.TITLE, fontWeight = FontWeight.SemiBold)
private val STOP_STYLE = TextStyle(fontSize = CalmType.TITLE, fontWeight = FontWeight.Bold)

/**
 * C25: Stop while a bolus runs: filled red, a square stop glyph, at least 48 dp. White ink where it reaches 4,5 : 1 on
 * the red (light palette), else the dark background colour (the dark palette's light red).
 */
@Composable
private fun StopVerb(text: String, onClick: () -> Unit) {
    val c = LocalCalmColors.current
    val ink = if (c.dark) c.bg else Color.White
    Row(
        Modifier
            .heightIn(min = CalmSize.STOP)
            .clip(RoundedCornerShape(CalmSize.VERB_RADIUS))
            .background(c.red)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .testTag(CalmTags.STOP)
            .padding(horizontal = STOP_PAD_H),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(STOP_GLYPH).background(ink, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(STOP_GLYPH_GAP))
        FitText(text, ink, CalmType.TITLE, fontWeight = FontWeight.Bold)
    }
}

/** A row verb: 40 dp drawn inside a 48 dp target (SCALE_REVIEW §4.3), radius 12, 15 / 600 */
@Composable
private fun Verb(text: String, fill: Color, ink: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(CalmSize.VERB_RADIUS)
    Box(
        Modifier
            .heightIn(min = CalmSize.TOUCH)
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .heightIn(min = CalmSize.VERB)
                .background(fill, shape)
                .padding(horizontal = VERB_PAD_H),
            contentAlignment = Alignment.Center
        ) {
            FitText(text, ink, CalmType.TITLE, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * The quieter second verb: outlined, with a pen (Record pen dose), or without a glyph and a little wider (the OK on
 * "Carbs needed", at least 64 dp drawn). [label]: what TalkBack says in place of the text (null = the text).
 */
@Composable
private fun QuietVerb(text: String, ink: Color, onClick: () -> Unit, icon: ImageVector? = Icons.Filled.Edit, label: String? = null, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(CalmSize.VERB_RADIUS)
    Box(
        modifier
            .heightIn(min = CalmSize.TOUCH)
            .widthIn(min = CalmSize.TOUCH)
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                label?.let { contentDescription = it }
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .heightIn(min = CalmSize.VERB)
                .then(if (icon == null) Modifier.widthIn(min = QUIET_VERB_MIN_W) else Modifier)
                .border(1.dp, ink.copy(alpha = 0.35f), shape)
                .padding(horizontal = if (icon == null) 16.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
            }
            FitText(text, ink, CalmType.TITLE, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The OK's drawn width at least (a short word must still read as a button) */
private val QUIET_VERB_MIN_W = 64.dp
