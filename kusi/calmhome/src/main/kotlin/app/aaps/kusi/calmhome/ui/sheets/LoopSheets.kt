package app.aaps.kusi.calmhome.ui.sheets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.BasalNow
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.CurveRange
import app.aaps.kusi.calmhome.model.Glance
import app.aaps.kusi.calmhome.model.LoopCause
import app.aaps.kusi.calmhome.model.LoopStatus
import app.aaps.kusi.calmhome.model.LoopStatusTitle
import app.aaps.kusi.calmhome.model.LoopWords
import app.aaps.kusi.calmhome.model.Tone
import app.aaps.kusi.calmhome.ui.CalmCallbacks
import app.aaps.kusi.calmhome.ui.CalmFormat
import app.aaps.kusi.calmhome.ui.FitText
import app.aaps.kusi.calmhome.ui.drawDiamond
import app.aaps.kusi.calmhome.ui.CurveMetrics
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.LoopGlyphView
import app.aaps.kusi.calmhome.ui.ageText

/**
 * The Loop status sheet (Loop adoption 2): a tap on the Loop segment, or "Check loop" in the context row, answers "is
 * it OK?" before it offers a control. From the same state as row 1, never recomputed; the sheet never changes a mode.
 *
 * 1. The state in words ("Closed loop · running", "Loop is late", "Loop has not run for 16 min", "Paused by you until
 *    15:32", "Open loop · AAPS suggests, you accept", "Low glucose suspend only", "Waiting for the first loop run").
 * 2. The last run in time tiers (just now, 4 min ago, 23 min ago · at 14:12, the date from 4 h).
 * 3. What the pump does now (the §4.4 lines).
 * 4. A cause, only when AAPS knows it: no glucose since 14:12 (Open the CGM app), the pump not reached (Open pod).
 * 5. The last decision in words, from the last loop run (the Glance sheet's source): grey from 6 min, hidden from 15.
 * 6. **Modes** (the stock running-mode screen, behind its protection) and Close.
 */
@Composable
fun LoopSheet(state: CalmHomeState, glance: Glance?, cb: CalmCallbacks, onDismiss: () -> Unit) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val status = state.loopStatus ?: LoopStatus(LoopStatusTitle.WAITING)
    InWindowSheet(tag = SheetTags.LOOP, infoOnly = true, spotText = stringResource(R.string.kusi_calm_loop_spot), onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.kusi_calm_capsule_loop))
        // 1. the state in our words, with the capsule's glyph and tone
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val tone = c.tone(state.capsule.loop.tone)
            LoopGlyphView(state.capsule.loop.glyph, tone, Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                loopTitle(status, f), color = if (state.capsule.loop.tone == Tone.OK) c.text else tone,
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag(SheetTags.LOOP_TITLE)
            )
        }
        // 2. the last run
        Text(
            status.lastRun?.let { stringResource(R.string.kusi_calm_loop_last_run, ageText(it, state.now, f)) }
                ?: stringResource(R.string.kusi_calm_more_last_run_none),
            color = c.text2, fontSize = 16.sp, modifier = Modifier.padding(bottom = 4.dp).testTag(SheetTags.LOOP_LAST_RUN)
        )
        // 3. what the pump does now
        pumpNowText(status, f)?.let {
            Text(it, color = c.text2, fontSize = 16.sp, modifier = Modifier.padding(bottom = 8.dp).testTag(SheetTags.LOOP_PUMP_NOW))
        }
        // 4. a cause AAPS knows, with the one verb that helps
        status.cause?.let { cause ->
            val (text, verb, onVerb) = when (cause) {
                is LoopCause.NoGlucose    -> Triple(
                    cause.since?.let { stringResource(R.string.kusi_calm_loop_cause_no_glucose_since, f.time(it)) }
                        ?: stringResource(R.string.kusi_calm_row_no_glucose_never),
                    cb.cgmAppName?.let { stringResource(R.string.kusi_calm_row_open_app, it) },
                    cb.onOpenCgm
                )
                // Loop adoption 2: "Pod not reached since 14:05", from the time of AAPS's notification
                is LoopCause.PumpNotReached -> {
                    val patch = state.capsule.pod?.patchPump ?: true
                    Triple(
                        cause.since?.let { stringResource(if (patch) R.string.kusi_calm_row_pod_not_reached_since else R.string.kusi_calm_row_pump_not_reached_since, f.time(it)) }
                            ?: stringResource(if (patch) R.string.kusi_calm_row_pod_not_reached else R.string.kusi_calm_row_pump_not_reached),
                        stringResource(if (patch) R.string.kusi_calm_row_open_pod else R.string.kusi_calm_row_open_pump), cb.onOpenPod
                    )
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.redSoft)
                    .border(1.dp, c.red.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .testTag(SheetTags.LOOP_CAUSE)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (verb != null && onVerb != null) {
                    Spacer(Modifier.width(8.dp))
                    SmallButton(verb, onVerb)
                }
            }
        }
        // 5. the last decision, from the last loop run: grey from 6 min, hidden from 15
        decisionText(glance, state.now, f)?.let { (text, grey) ->
            Text(
                text, color = if (grey) c.text3 else c.text2, fontSize = 15.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp).testTag(SheetTags.LOOP_DECISION)
            )
        }
        Spacer(Modifier.height(8.dp))
        // 6. Modes: the stock screen with its protection; the sheet itself never changes a mode
        cb.onModes?.let {
            SheetRow(
                Icons.Filled.Tune, c.text2, stringResource(R.string.kusi_calm_more_modes), stringResource(R.string.kusi_calm_loop_modes_sub),
                SheetTags.LOOP_MODES, it
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SmallButton(text: String, onClick: () -> Unit) {
    val c = LocalCalmColors.current
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(c.surface2)
            .border(1.dp, c.hair, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) { FitText(text, c.text, 15.sp, fontWeight = FontWeight.SemiBold) }
}

/** The state in words (Loop adoption 2) */
@Composable
internal fun loopTitle(s: LoopStatus, f: CalmFormat): String = when (s.title) {
    LoopStatusTitle.RUNNING      -> stringResource(R.string.kusi_calm_loop_title_running)
    LoopStatusTitle.LATE         -> stringResource(R.string.kusi_calm_loop_title_late)
    LoopStatusTitle.NOT_RUN      -> stringResource(R.string.kusi_calm_loop_title_not_run, (s.ageMin ?: LoopWords.RED_MIN).toInt())
    LoopStatusTitle.PAUSED       -> s.until?.let { stringResource(R.string.kusi_calm_loop_title_paused_until, f.time(it)) } ?: stringResource(R.string.kusi_calm_loop_title_paused)
    LoopStatusTitle.CLOCK_CHANGE -> s.until?.let { stringResource(R.string.kusi_calm_row_clock_change_until, f.time(it)) } ?: stringResource(R.string.kusi_calm_row_clock_change)
    LoopStatusTitle.SUPER_BOLUS  -> s.until?.let { stringResource(R.string.kusi_calm_row_super_bolus_until, f.time(it)) } ?: stringResource(R.string.kusi_calm_row_super_bolus)
    LoopStatusTitle.DISCONNECTED -> s.until?.let { stringResource(R.string.kusi_calm_row_disconnected_until, f.time(it)) } ?: stringResource(R.string.kusi_calm_row_disconnected)
    LoopStatusTitle.OPEN         -> stringResource(R.string.kusi_calm_line_open)
    LoopStatusTitle.LGS          -> stringResource(R.string.kusi_calm_line_lgs)
    LoopStatusTitle.DISABLED     -> stringResource(R.string.kusi_calm_loop_title_disabled)
    LoopStatusTitle.WAITING      -> stringResource(R.string.kusi_calm_loop_title_waiting)
    LoopStatusTitle.STOPPED      -> stringResource(R.string.kusi_calm_loop_title_stopped)
    LoopStatusTitle.NO_APS       -> stringResource(R.string.kusi_calm_loop_title_no_aps)
}

/** What the pump does now, in the §4.4 words; null without a loop on this phone */
@Composable
private fun pumpNowText(s: LoopStatus, f: CalmFormat): String? {
    if (s.title == LoopStatusTitle.NO_APS) return null
    val tb = s.tempBasal
    // Orbit's BASAL disc reads the same model in the same order (BasalNow, spec check M3): stopped, then a temp basal
    return when (val b = BasalNow.of(s.title, tb, profileBasal = null, pumpInitialized = true)) {
        BasalNow.Stopped                     -> stringResource(R.string.kusi_calm_loop_pump_nothing)
        is BasalNow.Temp                     -> tb?.endsAt?.let { stringResource(R.string.kusi_calm_loop_pump_tbr_until, f.insulin(b.rate), f.time(it)) }
            ?: stringResource(R.string.kusi_calm_line_pump_tbr, f.insulin(b.rate))
        BasalNow.Unknown, is BasalNow.Profile ->
            if (s.title == LoopStatusTitle.PAUSED || s.title == LoopStatusTitle.CLOCK_CHANGE || s.title == LoopStatusTitle.DISABLED || s.title == LoopStatusTitle.NOT_RUN)
                stringResource(R.string.kusi_calm_row_paused_sub)
            else stringResource(R.string.kusi_calm_line_pump_normal)
    }
}

/** "Last run: temp basal 2,10 U/h · SMB 0,40 U", grey from 6 min, null from 15 min or without a run */
@Composable
private fun decisionText(glance: Glance?, now: Long, f: CalmFormat): Pair<String, Boolean>? {
    val g = glance ?: return null
    val age = ((now - g.runAt).coerceAtLeast(0L)) / 60_000L
    if (age >= LoopWords.RED_MIN) return null
    val parts = buildList {
        if (g.tbrRate != null && g.tbrMinutes != null) add(stringResource(R.string.kusi_calm_loop_decision_tbr, f.insulin(g.tbrRate)))
        if (g.tbrPercent != null && g.tbrMinutes != null) add(stringResource(R.string.kusi_calm_loop_decision_tbr_percent, g.tbrPercent))
        g.smbU?.let { add(stringResource(R.string.kusi_calm_glance_smb_amount, f.insulin(it))) }
    }
    val what = parts.joinToString(" · ").ifEmpty { stringResource(R.string.kusi_calm_glance_no_change) }
    return stringResource(R.string.kusi_calm_loop_decision, what) to (age >= LoopWords.AMBER_MIN)
}

// ---------------------------------------------------------------- the range menu and the legend (C34, adoption 8)

/** "What the marks mean" (Loop adoption 8): every mark of the curve with its meaning; the forecast only when it is on */
@Composable
fun LegendSheet(forecastSetting: Boolean, onDismiss: () -> Unit) {
    val c = LocalCalmColors.current
    InWindowSheet(tag = SheetTags.LEGEND, infoOnly = true, spotText = stringResource(R.string.kusi_calm_legend_spot), onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.kusi_calm_legend_title))
        val rows = buildList {
            add(LegendRow({ drawLegendDrop(c.blue) }, stringResource(R.string.kusi_calm_legend_bolus)))
            // SF1 / S7 / S12: every mark the curve draws
            add(LegendRow({ drawLegendDrop(c.blue, hollow = true) }, stringResource(R.string.kusi_calm_legend_bolus_running)))
            // as the lane draws them: a tick, and a run of close SMBs as a thin line
            add(LegendRow({
                val w = CurveMetrics.SMB_TICK_W.toPx()
                val h = CurveMetrics.SMB_TICK_H.toPx()
                val top = center.y - h / 2f
                drawRect(c.blue.copy(alpha = CurveMetrics.SMB_TICK_ALPHA), Offset(size.width * 0.15f, top), Size(w, h))
                drawLine(c.blue.copy(alpha = CurveMetrics.SMB_RUN_ALPHA), Offset(size.width * 0.45f, center.y), Offset(size.width * 0.9f, center.y), w, StrokeCap.Round)
            }, stringResource(R.string.kusi_calm_legend_smb)))
            // redesign: carbs as a hollow diamond, as the curve draws them
            add(LegendRow({ drawDiamond(center, size.minDimension * 0.22f, c.text2) }, stringResource(R.string.kusi_calm_legend_carbs)))
            add(LegendRow({ drawLine(c.purple, Offset(0f, center.y), Offset(size.width, center.y), 1.5.dp.toPx(), StrokeCap.Round) }, stringResource(R.string.kusi_calm_legend_tt)))
            // the range as the curve draws it: the 10 line solid, the 3,9 line dotted (no band fill since the redesign)
            add(LegendRow({
                drawLine(c.bandEdge, Offset(0f, size.height * 0.25f), Offset(size.width, size.height * 0.25f), 1.dp.toPx())
                drawLine(
                    c.text3, Offset(0f, size.height * 0.75f), Offset(size.width, size.height * 0.75f), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(CurveMetrics.LOW_DOT.toPx(), CurveMetrics.LOW_DOT_GAP.toPx()))
                )
            }, stringResource(R.string.kusi_calm_legend_band)))
            add(LegendRow({
                // as the curve draws it (C10): a fainter dotted line, only while the hero is LOW or URGENT LOW
                drawLine(c.red.copy(alpha = 0.5f), Offset(0f, center.y), Offset(size.width, center.y), 1.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.5f, 3.dp.toPx())))
            }, stringResource(R.string.kusi_calm_legend_urgent_line)))
            add(LegendRow({
                drawLine(c.red, Offset(0f, size.height * 0.7f), Offset(size.width / 2f, size.height * 0.7f), 2.dp.toPx(), StrokeCap.Round)
                drawLine(c.amber, Offset(size.width / 2f, size.height * 0.3f), Offset(size.width, size.height * 0.3f), 2.dp.toPx(), StrokeCap.Round)
            }, stringResource(R.string.kusi_calm_legend_colours)))
            if (forecastSetting) add(LegendRow({
                drawLine(c.text2, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(1f, 5.dp.toPx())))
            }, stringResource(R.string.kusi_calm_legend_forecast)))
            add(LegendRow({
                clipRect {
                    var x = -size.height
                    while (x < size.width) {
                        drawLine(c.text3.copy(alpha = 0.6f), Offset(x, size.height), Offset(x + size.height, 0f), 1.5.dp.toPx())
                        x += 9.dp.toPx()
                    }
                }
            }, stringResource(R.string.kusi_calm_legend_hatch)))
            add(LegendRow({
                // as the curve draws an old last reading: a hollow dot at the line's end
                val r = 5.dp.toPx().coerceAtMost(size.minDimension * 0.3f)
                drawLine(c.text3, Offset(0f, center.y), Offset(size.width - 2 * r, center.y), 2.dp.toPx(), StrokeCap.Round)
                drawCircle(c.text3, r, Offset(size.width - r - 1.dp.toPx(), center.y), style = Stroke(2.dp.toPx()))
            }, stringResource(R.string.kusi_calm_legend_last_reading)))
        }
        rows.forEach { (draw, text) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Canvas(Modifier.size(width = 40.dp, height = 24.dp)) { draw() }
                Text(text, color = c.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private data class LegendRow(val draw: DrawScope.() -> Unit, val text: String)

private fun DrawScope.drawLegendDrop(color: Color, hollow: Boolean = false) {
    val r = size.height * 0.22f
    val cx = size.width * 0.3f
    val cy = center.y + r * 0.3f
    if (hollow) {
        // the running bolus's record: the drop's outline, unlabelled (C17)
        val outline = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx, cy - r * 1.9f)
            lineTo(cx + r * 0.95f, cy - r * 0.25f)
            arcTo(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r), -15f, 210f, false)
            close()
        }
        drawPath(outline, color, style = Stroke(1.5.dp.toPx()))
        return
    }
    drawCircle(color, r, Offset(cx, cy))
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(cx, cy - r * 1.9f)
        lineTo(cx + r * 0.95f, cy - r * 0.25f)
        lineTo(cx - r * 0.95f, cy - r * 0.25f)
        close()
    }
    drawPath(p, color)
}
