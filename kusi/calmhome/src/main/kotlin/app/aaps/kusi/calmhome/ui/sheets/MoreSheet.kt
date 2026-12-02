package app.aaps.kusi.calmhome.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.LoopStatusTitle
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.DeviceLife
import app.aaps.kusi.calmhome.model.MoreData
import app.aaps.kusi.calmhome.model.ContextRow
import app.aaps.kusi.calmhome.model.CurveModel
import app.aaps.kusi.calmhome.model.CurveRange
import app.aaps.kusi.calmhome.model.Last24h
import app.aaps.kusi.calmhome.model.Last24hRules
import app.aaps.kusi.calmhome.model.LoopLine
import app.aaps.kusi.calmhome.nav.LoopPumpOffer
import app.aaps.kusi.calmhome.nav.RunningModeCommand
import app.aaps.kusi.calmhome.ui.CalmCallbacks
import app.aaps.kusi.calmhome.ui.CalmFormat
import app.aaps.kusi.calmhome.ui.FitText
import app.aaps.kusi.calmhome.ui.HiddenOnHome
import app.aaps.kusi.calmhome.ui.CalmSize
import app.aaps.kusi.calmhome.ui.CalmType
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.durationText
import app.aaps.kusi.calmhome.ui.loopWordText
import app.aaps.kusi.calmhome.ui.spanText
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/**
 * More (design §6, step 4): everything one level below the home screen, in the order of the design, under the same
 * context strip as every sheet (glucose with its state word, insulin, carbs, last bolus).
 *
 * 1. **Loop and pump** first: the mode now and the last run, Pause loop 1 h / Resume, Disconnect pump… (the stock
 *    durations) / Reconnect, and Modes › (the stock running-mode screen). Pause, Resume, Disconnect and Reconnect are
 *    the stock RunningModeScreen buttons ([RunningModeCommand] → `RunningModeManagementViewModel.executeAction`, the
 *    stock master confirm); nothing changes before that confirm.
 * 1b. **Curve** (redesign 29 Nov 2026): 3 h | 12 h | 24 h, the tap path of the double tap on the curve (a pick closes More
 *    and changes only the curve; back to 3 h after 2 min or when the app stops, C34), and "What the marks mean" (the
 *    legend that left the home screen).
 * 2. **Actions**: each tile opens one stock AAPS screen or dialog.
 * 3. **Devices**: pod (reservoir, age, change due, left) and sensor; a tap opens the pump screen or the CGM app.
 * 4. **Last 24 h** (C31): the kusi widgets' numbers (time in range 3,9–10, TDD), so More and the widgets agree.
 * 5. **Open full AAPS** and the gear (Calm home settings).
 *
 * A control this phone's role does not allow is not shown (its callback is null).
 */
@Composable
fun MoreSheet(
    state: CalmHomeState,
    more: MoreData,
    cb: CalmCallbacks,
    onDismiss: () -> Unit,
    range: CurveRange = CurveRange.H3,
    /** a pick of the curve's range (null = no Curve section) */
    onRange: ((CurveRange) -> Unit)? = null,
    /** "What the marks mean" */
    onLegend: (() -> Unit)? = null
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    InWindowSheet(tag = SheetTags.MORE, spotText = stringResource(R.string.kusi_calm_more_spot), onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.kusi_calm_more))
        // the same context strip as every sheet: the glucose with its state word stays in view (§7)
        ContextStrip(listOf(StripCells.glucose(state), StripCells.insulin(state), StripCells.carbs(state), StripCells.lastBolus(state)))
        Spacer(Modifier.height(16.dp))

        // ---- 0. CHANGE 3: the rows hidden on home, each with Show (the row is back at once)
        if (state.hidden.isNotEmpty() && cb.onShowHidden != null) {
            SectionTitle(stringResource(R.string.kusi_calm_hidden_title))
            HiddenOnHome(state.hidden, cb.onShowHidden)
            Spacer(Modifier.height(18.dp))
        }

        // ---- 1. Loop and pump
        if (cb.onModes != null || cb.onRunningMode != null) {
            SectionTitle(stringResource(R.string.kusi_calm_more_loop_pump))
            LoopPumpSection(state, more, cb)
            Spacer(Modifier.height(18.dp))
        }

        // ---- 1b. Curve: the visible tap path of the double tap on the curve, and the legend
        if (onRange != null) {
            SectionTitle(stringResource(R.string.kusi_calm_range_title))
            CurveRangeChoice(range, onRange)
            Spacer(Modifier.height(6.dp))
            FitText(stringResource(R.string.kusi_calm_range_spot), c.text2, 13.sp, maxLines = 3, minSize = 10.sp)
            onLegend?.let {
                Spacer(Modifier.height(10.dp))
                SheetRow(Icons.Filled.Info, c.text2, stringResource(R.string.kusi_calm_legend_title), null, SheetTags.MORE_LEGEND, it)
            }
            Spacer(Modifier.height(18.dp))
        }

        // ---- 2. Actions
        val actions = listOfNotNull(
            cb.onCalculator?.let { Action(SheetTags.MORE_CALCULATOR, Icons.Filled.Calculate, c.blue, stringResource(R.string.kusi_calm_sheet_calculator), it) },
            cb.onCarbs?.let { Action(SheetTags.MORE_CARBS, Icons.Filled.Restaurant, c.text2, stringResource(R.string.kusi_calm_more_carbs), it) },
            cb.onAnyAmount?.let { Action(SheetTags.MORE_ANY_AMOUNT, Icons.Filled.Edit, c.text2, stringResource(R.string.kusi_calm_sheet_any_amount), it) },
            cb.onBgCheck?.let { Action(SheetTags.MORE_BG_CHECK, Icons.Filled.Bloodtype, c.red, stringResource(R.string.kusi_calm_more_bg_check), it) },
            cb.onNote?.let { Action(SheetTags.MORE_NOTE, Icons.Filled.EditNote, c.text2, stringResource(R.string.kusi_calm_more_note), it) },
            cb.onSensorInsert?.let { Action(SheetTags.MORE_SENSOR_INSERT, Icons.Filled.Sensors, c.text2, stringResource(R.string.kusi_calm_more_sensor_insert), it) },
            cb.onScenes?.let { Action(SheetTags.MORE_SCENES, Icons.Filled.AutoAwesome, c.purple, stringResource(R.string.kusi_calm_more_scenes), it) },
            cb.onProfile?.let { Action(SheetTags.MORE_PROFILE, Icons.Filled.Percent, c.text2, stringResource(R.string.kusi_calm_more_profile), it) },
            Action(SheetTags.MORE_NOTIFICATIONS, Icons.Filled.Notifications, if (state.notesImportant) c.amber else c.text2, stringResource(R.string.kusi_calm_more_notifications), cb.onOpenNotes)
        )
        SectionTitle(stringResource(R.string.kusi_calm_more_actions))
        actions.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { a -> ActionTile(a, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))

        // ---- 3. Devices
        SectionTitle(stringResource(R.string.kusi_calm_more_devices))
        DevicesSection(state, more, cb)
        Spacer(Modifier.height(18.dp))

        // ---- 4. Last 24 h (C31): the widgets' numbers
        SectionTitle(stringResource(R.string.kusi_calm_more_last24h, f.axis(CurveModel.BAND_LOW_MGDL, state.hero.mmol), f.axis(CurveModel.BAND_HIGH_MGDL, state.hero.mmol)))
        Last24hStrip(more.last24h, state.hero.mmol)
        Spacer(Modifier.height(18.dp))

        // ---- 4b. KUSI: db-export. Database copy for What-If: one quiet row; its screen warns before it exports
        cb.onDbCopy?.let { open ->
            SheetRow(
                Icons.Filled.Storage, c.text2, stringResource(R.string.kusi_calm_more_db_copy), stringResource(R.string.kusi_calm_more_db_copy_sub),
                SheetTags.MORE_DB_COPY, open
            )
            Spacer(Modifier.height(18.dp))
        }

        // ---- 5. Open full AAPS and the gear
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(c.surface2)
                    .border(1.dp, c.hair, RoundedCornerShape(28.dp))
                    .clickable(onClick = cb.onFullAaps)
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .testTag(SheetTags.MORE_FULL_AAPS)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.OpenInFull, contentDescription = null, tint = c.text2, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                FitText(stringResource(R.string.kusi_calm_more_open_full), c.text, 17.sp, fontWeight = FontWeight.SemiBold)
            }
            cb.onCalmSettings?.let { settings ->
                val label = stringResource(R.string.kusi_calm_more_settings)
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(c.surface2)
                        .border(1.dp, c.hair, RoundedCornerShape(28.dp))
                        .clickable(onClick = settings)
                        .semantics { role = Role.Button; contentDescription = label }
                        .testTag(SheetTags.MORE_SETTINGS),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Settings, contentDescription = null, tint = c.text2, modifier = Modifier.size(24.dp)) }
            }
        }
    }
}

private class Action(val tag: String, val icon: ImageVector, val tint: Color, val label: String, val onClick: () -> Unit)

/** 3 h | 12 h | 24 h, the current range selected; each segment a 48 dp target */
@Composable
private fun CurveRangeChoice(range: CurveRange, onRange: (CurveRange) -> Unit) {
    val c = LocalCalmColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CalmSize.SEGMENT_GAP)) {
        CurveRange.entries.forEach { r ->
            val selected = r == range
            val shape = RoundedCornerShape(CalmSize.CHIP_RADIUS)
            val a11y = stringResource(R.string.kusi_calm_a11y_curve_range, r.hours)
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = CalmSize.TOUCH)
                    .clip(shape)
                    .background(if (selected) c.surface2 else Color.Transparent)
                    .border(if (selected) 1.5.dp else 1.dp, if (selected) c.text2 else c.hair, shape)
                    .clickable { onRange(r) }
                    .semantics { role = Role.RadioButton; this.selected = selected; contentDescription = a11y }
                    .testTag(SheetTags.range(r.hours)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(R.string.kusi_calm_curve_range_hours, r.hours), color = if (selected) c.text else c.text2,
                    fontSize = CalmType.TITLE, fontWeight = FontWeight.SemiBold, maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    val c = LocalCalmColors.current
    FitText(text, c.text2, 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp).semantics { heading() })
}

@Composable
private fun LoopPumpSection(state: CalmHomeState, more: MoreData, cb: CalmCallbacks) {
    val offer = more.loopPump
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val loop = state.capsule.loop
    // the mode in the stock words when the stock view model has them, else the capsule's word. SF8: a pause by the user
    // in Calm home's words ("Paused by you until 15:32"); the stock "Loop suspended" clashes with "Pod suspended"
    val status = state.loopStatus
    val modeText = if (status?.title == LoopStatusTitle.PAUSED) loopTitle(status, f)
    else offer?.currentModeText?.takeIf { it.isNotBlank() } ?: loop.word?.let { loopWordText(it) }
    // the real age of the last run, also while the capsule shows a word (Paused, Stopped)
    val lastRun = state.loopAgeMin?.let { stringResource(R.string.kusi_calm_more_last_run, durationText(it * 60_000L)) }
        ?: stringResource(R.string.kusi_calm_more_last_run_none)
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            modeText?.let { FitText(stringResource(R.string.kusi_calm_more_mode_now, it), c.text, 17.sp, fontWeight = FontWeight.SemiBold) }
            FitText(lastRun, c.text2, 14.sp, maxLines = 2)
        }
        cb.onModes?.let { modes ->
            Spacer(Modifier.width(10.dp))
            Row(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.surface2)
                    .border(1.dp, c.hair, RoundedCornerShape(24.dp))
                    .clickable(onClick = modes)
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .testTag(SheetTags.MORE_MODES)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = c.text2, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.kusi_calm_more_modes), color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
    val run = cb.onRunningMode ?: return
    if (offer == null || offer.loading) {
        Text(stringResource(R.string.kusi_calm_more_loading), color = c.text3, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
        return
    }
    offer.resume?.let { cmd ->
        // finding (b): while paused, Resume with the running pause's end, never a second "Pause 1 h" that replaces it
        val until = (state.rawRow as? ContextRow.Paused)?.until ?: (state.loopLine as? LoopLine.Mode)?.row?.until
        val sub = until?.let { stringResource(R.string.kusi_calm_more_paused_until, f.time(it)) } ?: stringResource(R.string.kusi_calm_more_confirm_sub)
        SheetRow(Icons.Filled.PlayCircle, c.mint, stringResource(R.string.kusi_calm_more_resume), sub, SheetTags.MORE_RESUME, { run(cmd) })
        Spacer(Modifier.height(10.dp))
    }
    offer.pause1h?.let { cmd ->
        // C32: what a pause ends while the loop runs a low temp (0 U/h too): the stock action and its confirm unchanged
        val sub = more.lowTemp?.let { stringResource(R.string.kusi_calm_more_pause_ends_low_temp, f.insulin(it.rate), f.insulin(it.profileBasal)) }
            ?: stringResource(R.string.kusi_calm_more_pause_1h_sub)
        SheetRow(Icons.Filled.PauseCircle, c.amber, stringResource(R.string.kusi_calm_more_pause_1h), sub, SheetTags.MORE_PAUSE, { run(cmd) })
        Spacer(Modifier.height(10.dp))
    }
    offer.reconnect?.let { cmd ->
        SheetRow(Icons.Filled.Link, c.mint, stringResource(R.string.kusi_calm_more_reconnect), stringResource(R.string.kusi_calm_more_confirm_sub), SheetTags.MORE_RECONNECT, { run(cmd) })
        Spacer(Modifier.height(10.dp))
    }
    if (offer.disconnect.isNotEmpty()) {
        // "Disconnect pump…" opens the stock durations in place: one more tap, then the stock confirm
        var open by remember { mutableStateOf(false) }
        SheetRow(Icons.Filled.LinkOff, c.red, stringResource(R.string.kusi_calm_more_disconnect), stringResource(R.string.kusi_calm_more_disconnect_sub), SheetTags.MORE_DISCONNECT, { open = !open })
        if (open) DisconnectChoices(offer.disconnect, run)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun DisconnectChoices(choices: List<RunningModeCommand>, run: (RunningModeCommand) -> Unit) {
    val c = LocalCalmColors.current
    FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { cmd ->
            val span = durationText(cmd.minutes * 60_000L)
            val label = stringResource(R.string.kusi_calm_more_disconnect_for, span)
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.5.dp, c.red, RoundedCornerShape(24.dp))
                    .clickable { run(cmd) }
                    .semantics { role = Role.Button; contentDescription = label }
                    .testTag(SheetTags.moreDisconnectFor(cmd.minutes))
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) { Text(span, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
    }
}

@Composable
private fun ActionTile(a: Action, modifier: Modifier) {
    val c = LocalCalmColors.current
    Row(
        modifier
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(c.surface2)
            .border(1.dp, c.hair, RoundedCornerShape(18.dp))
            .clickable(onClick = a.onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .testTag(a.tag)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(a.tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(a.icon, contentDescription = null, tint = a.tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        // one word stays on one line and shrinks ("Kohlenhydrate"), never broken inside the word; two words may wrap
        FitText(a.label, c.text, 16.sp, fontWeight = FontWeight.SemiBold, maxLines = if (a.label.trim().contains(' ')) 2 else 1, minSize = 11.sp)
    }
}

@Composable
private fun DevicesSection(state: CalmHomeState, more: MoreData, cb: CalmCallbacks) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val now = state.now
    state.capsule.pod?.let { pod ->
        val title = stringResource(if (pod.patchPump) R.string.kusi_calm_capsule_pod else R.string.kusi_calm_capsule_cannula)
        val lines = buildList {
            more.reservoir?.let { r ->
                val v = f.grams(r.units) + if (r.atLeast) "+" else ""
                add(stringResource(R.string.kusi_calm_more_reservoir, v, stringResource(R.string.kusi_calm_unit_u)))
            }
            pod.stopsAt?.let { add(stringResource(R.string.kusi_calm_pod_stops, f.time(it))) }
            if (pod.fault) add(stringResource(R.string.kusi_calm_pod_fault))
            else if (pod.suspended) add(stringResource(R.string.kusi_calm_more_delivery_suspended))
            val life = pod.life
            if (life != null) addAll(lifeLines(life, now, f))
            else if (!pod.fault && !pod.suspended) add(stringResource(R.string.kusi_calm_more_no_change_recorded))
        }
        DeviceCard(Icons.Filled.WaterDrop, c.blue, title, lines, pod.fault || pod.suspended || pod.life?.level == DeviceLife.Level.CRITICAL, SheetTags.MORE_POD, cb.onPod)
        Spacer(Modifier.height(10.dp))
    }
    val sensorLines = state.capsule.sensor?.let { lifeLines(it, now, f) } ?: listOf(stringResource(R.string.kusi_calm_more_no_change_recorded))
    val sensorTap = cb.onSensor
    val withApp = if (sensorTap != null && cb.cgmAppName != null) sensorLines + stringResource(R.string.kusi_calm_row_open_app, cb.cgmAppName) else sensorLines
    DeviceCard(
        Icons.Filled.Sensors, c.mint, stringResource(R.string.kusi_calm_capsule_sensor), withApp,
        state.capsule.sensor?.level == DeviceLife.Level.CRITICAL, SheetTags.MORE_SENSOR, sensorTap
    )
}

/** "1d 20h old · 1d 4h left", "change due Sat 18:32" (or "change overdue") */
@Composable
private fun lifeLines(life: DeviceLife.Life, now: Long, f: CalmFormat): List<String> {
    val age = stringResource(R.string.kusi_calm_more_age, spanText(life.ageMs))
    if (life.overdue) return listOf(age, stringResource(R.string.kusi_calm_more_overdue))
    val due = now - life.ageMs + life.lifeMs
    return listOf(
        "$age · " + stringResource(R.string.kusi_calm_more_left, spanText(life.leftMs)),
        stringResource(R.string.kusi_calm_more_due, dayTime(due, now, f))
    )
}

/** "18:32" today, else "Sat 18:32" */
private fun dayTime(t: Long, now: Long, f: CalmFormat): String {
    val a = Calendar.getInstance().apply { timeInMillis = t }
    val b = Calendar.getInstance().apply { timeInMillis = now }
    val sameDay = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    return if (sameDay) f.time(t) else SimpleDateFormat("EEE", f.locale).format(Date(t)) + " " + f.time(t)
}

@Composable
private fun DeviceCard(icon: ImageVector, tint: Color, title: String, lines: List<String>, alert: Boolean, tag: String, onClick: (() -> Unit)?) {
    val c = LocalCalmColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(c.surface2)
            .border(if (alert) 1.5.dp else 1.dp, if (alert) c.red else c.hair, RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { if (onClick != null) role = Role.Button }
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            FitText(title, c.text, 18.sp, fontWeight = FontWeight.SemiBold)
            lines.forEach { FitText(it, c.text2, 14.sp, maxLines = 2, minSize = 10.sp) }
        }
    }
}

/**
 * C31: "In range 24 h 93 %" (the widget meter's colour, the number always printed), "TDD 24 h 38,4 U", and the mean
 * only with the widget's own period and label. No "since 00:00", no "so far".
 */
@Composable
private fun Last24hStrip(last: Last24h?, mmol: Boolean) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val dash = "–"
    Box(Modifier.testTag(SheetTags.MORE_TODAY)) {
        ContextStrip(
            listOfNotNull(
                StripCell(
                    label = stringResource(R.string.kusi_calm_more_tir_24h),
                    value = last?.tirPct?.toString() ?: dash, unit = last?.tirPct?.let { "%" },
                    valueColor = last?.tirPct?.let { c.tone(Last24hRules.tone(it)) }
                ),
                StripCell(
                    label = stringResource(R.string.kusi_calm_more_tdd_24h),
                    value = last?.tddU?.let { f.number(it, 1) } ?: dash, unit = last?.tddU?.let { stringResource(R.string.kusi_calm_unit_u) }
                ),
                last?.meanMgdl?.takeIf { last.meanDays > 0 }?.let { mean ->
                    StripCell(
                        label = stringResource(R.string.kusi_calm_more_mean_days, last.meanDays),
                        value = f.glucose(mean, mmol)
                    )
                }
            )
        )
    }
}
