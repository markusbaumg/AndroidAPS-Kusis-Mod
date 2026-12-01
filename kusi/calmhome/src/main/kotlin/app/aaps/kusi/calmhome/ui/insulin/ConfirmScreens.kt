package app.aaps.kusi.calmhome.ui.insulin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.core.data.ui.ConfirmationLine
import app.aaps.core.data.ui.ConfirmationRole
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.clientcontrol.FailureReason
import app.aaps.core.ui.clientcontrol.failText
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.insulin.ConfirmChips
import app.aaps.kusi.calmhome.model.insulin.ConfirmFrame
import app.aaps.kusi.calmhome.model.insulin.FlowIntent
import app.aaps.kusi.calmhome.model.insulin.FingerstickRules
import app.aaps.kusi.calmhome.model.insulin.FlowScreen
import app.aaps.kusi.calmhome.model.insulin.GlucoseSource
import app.aaps.kusi.calmhome.model.insulin.HoldGesture
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.lockShortText
import app.aaps.kusi.calmhome.ui.sheets.ContextStrip
import app.aaps.kusi.calmhome.ui.sheets.StripCells
import app.aaps.kusi.calmhome.ui.sheets.dialogsOnlyText
import app.aaps.kusi.confirmcore.KusiConfirmBuilder
import app.aaps.kusi.confirmcore.KusiConfirmWarning
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import app.aaps.core.ui.compose.stringResource as textRef

/** The confirm closes itself this long after an Applied outcome (S8) */
internal const val OUTCOME_CLOSE_MS = 3_000L

// ---------------------------------------------------------------- S6 / S7

/**
 * S6 (pump) and S7 (pen): only the frame is Calm's; the content is the master's prepared result. The big number is
 * `Prepared.offeredInsulin` (equal to its BOLUS line, [ConfirmFrame]); the lines are drawn verbatim and in order. The hold
 * ([HoldToConfirm]) is gated until the advisor is picked and the last master line has been on screen.
 */
@Composable
internal fun ColumnScope.ConfirmScreen(state: CalmHomeState, controller: InsulinFlowController, s: FlowScreen.Confirm, wiz: WizardDialogUiState) {
    val c = LocalCalmColors.current
    val pen = s.intent.isPen
    val frame = s.frame
    val carbsOnly = (frame as? ConfirmFrame.Result.Pump)?.carbsOnly == true
    val offered = s.prepared.offeredInsulin
    val lines = if (s.asAdvisor == true) s.prepared.advisorLines else s.prepared.lines
    val warnings = remember(s.prepared.id, state.flow.bgTimestamp, state.facts.lastBolus) { confirmWarnings(state, controller, s, wiz) }
    // owner, 30 Nov 2026: a low warns on the pump confirm (never a lock); a pen record and carbs only give nothing. The
    // fingerstick is the one in the prepared inputs (M2)
    val wizIntent = s.intent as? FlowIntent.Wizard
    val lowFingerstick = if (wizIntent?.glucose == GlucoseSource.FINGERSTICK) wizIntent.bgMgdl ?: FingerstickRules.toMgdl(wiz.bg, state.flow.mmol) else null
    val lowSource = if (pen || carbsOnly) null else app.aaps.kusi.calmhome.model.insulin.FlowLowWarning.source(state.hero.range, lowFingerstick)

    // ---- the hold: one gesture state per prepared id; a content change (a warning that came up too) restarts the lockout
    var hold by remember(s.prepared.id) { mutableStateOf(HoldGesture.initial(s.holdsRequired)) }
    val contentKey = listOf(s.asAdvisor, warnings.map { it.code }, (state.insulin as? InsulinAvailability.DialogsOnly)?.reason, lowSource)
    var lastKey by remember(s.prepared.id) { mutableStateOf(contentKey) }
    LaunchedEffect(contentKey) {
        if (contentKey != lastKey) {
            lastKey = contentKey
            hold = HoldGesture.reduce(hold, HoldGesture.Event.ContentChanged)
        }
    }
    LaunchedEffect(hold.phase) { if (hold.phase == HoldGesture.Phase.DONE) controller.holdDone(hold.holdsDone) }
    // the last master line must have been fully on screen (lines overflow at DE 1,3)
    var lastLineSeen by remember(s.prepared.id, s.asAdvisor) { mutableStateOf(false) }
    // ---- the 2-minute expiry (the master's SMB pause); a record pauses no SMB, so the pen shows no countdown
    var remaining by remember(s.prepared.id) { mutableLongStateOf(controller.remainingMs()) }
    LaunchedEffect(s.prepared.id) {
        while (true) {
            remaining = controller.remainingMs()
            if (remaining <= 0L) {
                hold = HoldGesture.reduce(hold, HoldGesture.Event.Expired)
                controller.expire()
                break
            }
            delay(remaining.coerceAtMost(1_000L))
        }
    }
    val gated = s.advisorPending || !lastLineSeen
    val amountText = offered?.let { units(it) } ?: ""
    val holdLabel = when {
        s.advisorPending -> stringResource(R.string.kusi_ins_pick_first)
        !lastLineSeen    -> stringResource(R.string.kusi_ins_read_lines)
        carbsOnly        -> stringResource(R.string.kusi_ins_hold_record_carbs, s.prepared.offeredCarbs ?: 0)
        pen && hold.between -> stringResource(R.string.kusi_ins_pen_hold_again, amountText)
        pen              -> stringResource(R.string.kusi_ins_pen_hold, amountText)
        else             -> stringResource(R.string.kusi_ins_hold_give, amountText)
    }
    val a11yAmount = offered?.let { LocalCalmFormat.current.insulin(it) } ?: ""
    val a11yAction = when {
        carbsOnly           -> stringResource(R.string.kusi_ins_a11y_carbs, s.prepared.offeredCarbs ?: 0)
        pen && hold.between -> stringResource(R.string.kusi_ins_a11y_pen_again, a11yAmount)
        pen                 -> stringResource(R.string.kusi_ins_a11y_pen, a11yAmount)
        else                -> stringResource(R.string.kusi_ins_a11y_give, a11yAmount)
    }
    FlowBody(
        header = {
            FlowHeader(
                when {
                    carbsOnly -> stringResource(R.string.kusi_ins_carbs_confirm_title)
                    pen       -> stringResource(R.string.kusi_ins_pen_confirm_title)
                    else      -> stringResource(R.string.kusi_ins_confirm_title)
                },
                trailing = stringResource(if (pen || carbsOnly) R.string.kusi_ins_nothing_recorded else R.string.kusi_calm_sheet_nothing_given),
                leading = if (pen) Icons.Filled.Edit else if (carbsOnly) Icons.Filled.Restaurant else null,
                leadingTint = c.text, titleSize = 24.sp
            )
        },
        footer = {
            HoldHint(hold, pen)
            if (pen && s.holdsRequired > 1) Text(
                stringResource(R.string.kusi_ins_pen_hold_again_hint), color = c.amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            HoldToConfirm(
                label = holdLabel, a11yAction = a11yAction, pen = pen, state = hold, gated = gated,
                onEvent = { e -> hold = HoldGesture.reduce(hold, e) },
                waitText = stringResource(R.string.kusi_ins_hold_wait), sendingText = stringResource(R.string.kusi_ins_sending),
                neutral = carbsOnly
            )
            Spacer(Modifier.height(8.dp))
            DockRow {
                FlowButton(
                    stringResource(if (pen || carbsOnly) R.string.kusi_ins_pen_cancel else R.string.kusi_ins_cancel_give), FlowButtonStyle.QUIET,
                    { controller.cancelConfirm() }, Modifier.weight(1f), tag = FlowTags.CANCEL, height = 48.dp
                )
            }
        }
    ) {
        if (pen) PenBand(short = true)
        // M2/N1: "counted" only when the glucose that went into the prepare was itself low
        if (lowSource != null) when (app.aaps.kusi.calmhome.model.insulin.FlowLowWarning.confirmBody(s.intent, s.asAdvisor)) {
            app.aaps.kusi.calmhome.model.insulin.FlowLowWarning.ConfirmBody.COUNTED     -> FlowLowWarning(state, lowFingerstick, FlowLowBody.COUNTED)
            app.aaps.kusi.calmhome.model.insulin.FlowLowWarning.ConfirmBody.BEFORE      -> FlowLowWarning(state, lowFingerstick, FlowLowBody.BEFORE, wizIntent?.bgMgdl)
            app.aaps.kusi.calmhome.model.insulin.FlowLowWarning.ConfirmBody.NOT_COUNTED -> FlowLowWarning(state, lowFingerstick, FlowLowBody.FIXED)
        }
        // a dialogs-only reason that turned up while open: an amber card above the lines
        (state.insulin as? InsulinAvailability.DialogsOnly)?.reason?.takeIf { it.amberOnConfirm() }?.let {
            NoticeCard(dialogsOnlyText(it, state.loopAgeMin, state.capsule.pod?.patchPump ?: true), amber = true)
        }
        if (s.prepared.advisorApplies) AdvisorBlock(state, s, controller)
        AmountTile(s, pen, carbsOnly, lines)
        // the pen confirm has no purpose line: its band and the title say "recorded only" already
        if (!pen) Purpose(s)
        // build panel §15: a fixed amount while the calculator answers 0 U says so, neutral (no warning colour, no lock; the
        // amount and the hold are as they were)
        if (InsulinFlowModel.calculatorSaysZero(s.intent, wiz)) Text(
            stringResource(R.string.kusi_ins_quick_calc_zero), color = c.text2, fontSize = 14.sp, lineHeight = 18.sp,
            modifier = Modifier.padding(top = 2.dp).testTag(FlowTags.QUICK_CALC_ZERO)
        )
        if (!pen && s.intent is FlowIntent.Wizard) {
            InsulinFlowModel.recalculated(s.intent, offered, controller.bolusStep(offered ?: 0.0))?.let { r ->
                Text(
                    stringResource(R.string.kusi_ins_recalc, units(r.offered), units(r.preview)), color = if (r.higher) c.amber else c.text2,
                    fontSize = 14.sp, fontWeight = if (r.higher) FontWeight.SemiBold else null, modifier = Modifier.padding(top = 2.dp)
                )
            }
            val chips = InsulinFlowModel.chips(wiz).filter { it != InsulinFlowModel.Chip.Fingerstick && it != InsulinFlowModel.Chip.WithoutGlucose }
            if (chips.isNotEmpty()) Text(
                stringResource(R.string.kusi_ins_also_counted, chips.map { chipText(it) }.joinToString(" · ")), color = c.text2, fontSize = 14.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        val limited = (frame as? ConfirmFrame.Result.Pump)?.limited == true
        // a pen dose above max bolus says so in its own amber card below: "near max" next to it would understate it; the
        // limit card says what LIMITED and NEAR MAX would, and the low line says what LOW would
        val shownWarnings = warnings.filter { w ->
            !(pen && s.holdsRequired > 1 && w.code == KusiConfirmWarning.W_NEAR_MAX_BOLUS) &&
                !(limited && (w.code == KusiConfirmWarning.W_CONSTRAINT || w.code == KusiConfirmWarning.W_NEAR_MAX_BOLUS)) &&
                !(lowSource != null && w.code == KusiConfirmWarning.W_BG_LOW)
        }
        if (shownWarnings.isNotEmpty()) WarningChips(shownWarnings, state)
        if (limited) {
            val requested = s.prepared.requestedInsulin ?: 0.0
            // "your max bolus" only when the cut is exactly to it; any other limit (TDD, IOB, the hard limit…) is "your limits"
            val toMax = ConfirmFrame.cutToMaxBolus(offered, controller.backendMaxBolus(), controller.bolusStep(offered ?: 0.0))
            NoticeCard(
                stringResource(if (toMax) R.string.kusi_ins_limit else R.string.kusi_ins_limit_other, units(requested), units(offered ?: 0.0)), amber = true,
                tag = FlowTags.CONFIRM_LIMIT
            )
        }
        (s.intent as? FlowIntent.Wizard)?.let { w ->
            when (w.glucose) {
                GlucoseSource.FINGERSTICK -> NoticeCard(stringResource(R.string.kusi_ins_fs_source, fingerstickShown(state, wiz)), amber = true)
                GlucoseSource.NONE        -> NoticeCard(stringResource(R.string.kusi_ins_no_bg_source), amber = true)
                GlucoseSource.SENSOR      -> Unit
            }
        }
        if (pen && s.holdsRequired > 1) NoticeCard(
            stringResource(R.string.kusi_ins_pen_above_max, units(controller.backendMaxBolus())), amber = true, tag = FlowTags.PEN_ABOVE_MAX
        )
        LinesCard(lines, pen) { seen -> if (seen) lastLineSeen = true }
        Spacer(Modifier.height(8.dp))
        FlowStrip(state, four = false)
        if (!pen && !carbsOnly) Expiry(remaining)
        Spacer(Modifier.height(6.dp))
    }
}

private fun DialogsOnlyReason.amberOnConfirm(): Boolean = this == DialogsOnlyReason.LOOP_LATE || this == DialogsOnlyReason.PUMP_NOT_REACHED

/** The fingerstick the calculator used, in the user's unit */
@Composable
private fun fingerstickShown(state: CalmHomeState, wiz: WizardDialogUiState): String {
    val f = LocalCalmFormat.current
    return f.glucose(FingerstickRules.toMgdl(wiz.bg, state.flow.mmol), state.flow.mmol) + NBSP +
        stringResource(if (state.flow.mmol) R.string.kusi_ins_unit_mmol else R.string.kusi_ins_unit_mgdl)
}

private fun confirmWarnings(state: CalmHomeState, controller: InsulinFlowController, s: FlowScreen.Confirm, wiz: WizardDialogUiState): List<KusiConfirmWarning> {
    val (glucose, at) = when ((s.intent as? FlowIntent.Wizard)?.glucose) {
        GlucoseSource.NONE        -> null to null
        GlucoseSource.FINGERSTICK -> FingerstickRules.toMgdl(wiz.bg, state.flow.mmol) to state.now
        else                      -> state.flow.bgMgdl to state.flow.bgTimestamp
    }
    return runCatching {
        ConfirmChips.warnings(
            ConfirmChips.inputs(
                s.prepared, s.intent, glucose, at, state.flow.deltaMgdl, state.flow.mmol, state.facts.iob.takeIf { state.facts.iobKnown },
                state.facts.lastBolus, controller.maxBolusEffective(), state.now
            )
        )
    }.getOrDefault(emptyList())
}

@Composable
private fun HoldHint(hold: HoldGesture.State, pen: Boolean) {
    val c = LocalCalmColors.current
    val (text, strong) = when {
        hold.phase == HoldGesture.Phase.HOLDING -> stringResource(if (pen) R.string.kusi_ins_hold_keep_pen else R.string.kusi_ins_hold_keep) to true
        hold.lastCancel != null && hold.phase == HoldGesture.Phase.READY -> stringResource(R.string.kusi_ins_hold_short) to true
        else -> stringResource(R.string.kusi_ins_hold_hint) to false
    }
    Text(
        text, color = if (strong) c.text else c.text2, fontSize = 14.sp, fontWeight = if (strong) FontWeight.SemiBold else null, lineHeight = 18.sp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag(FlowTags.HOLD_HINT)
    )
}

/** The amount: the master's offer; without the field (older master) the BOLUS line is drawn large instead */
@Composable
private fun AmountTile(s: FlowScreen.Confirm, pen: Boolean, carbsOnly: Boolean, lines: List<ConfirmationLine>) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val offered = s.prepared.offeredInsulin
    val bigFromLine = (s.frame as? ConfirmFrame.Result.Pump)?.bigFromLine == true
    // KUSI: calm wizard (build 1614, UX review F1): the calm sheet's numeral rule, so the number is never smaller at font
    // 1,3 than at 1,0 at the hand-off (the old `56 × min(f, 1,15) / f` sp shrank under Android's non-linear font scaling)
    val big = app.aaps.kusi.calmhome.ui.wizard.cappedSp(56f)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}.testTag(FlowTags.CONFIRM_AMOUNT), verticalAlignment = Alignment.CenterVertically) {
        val tileShape = RoundedCornerShape(16.dp)
        Box(
            Modifier
                .size(56.dp)
                .clip(tileShape)
                .then(
                    if (pen) Modifier.dashedBorder(FlowColors.penEdge(c), 16.dp)
                    else Modifier.background(if (carbsOnly) c.surface2 else c.blue.copy(alpha = 0.16f))
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                when {
                    pen       -> Icons.Filled.Edit
                    carbsOnly -> Icons.Filled.Restaurant
                    else      -> Icons.Filled.InvertColors
                }, contentDescription = null, tint = if (pen) c.text else if (carbsOnly) FlowColors.carbs(c) else c.blue, modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            when {
                carbsOnly                    -> Row(verticalAlignment = Alignment.Bottom) {
                    Text(f.grams((s.prepared.offeredCarbs ?: 0).toDouble()), color = c.text, fontSize = big, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.kusi_calm_unit_g), color = c.text2, fontSize = 24.sp, modifier = Modifier.padding(bottom = 8.dp))
                }

                bigFromLine || offered == null -> {
                    val line = lines.firstOrNull { it.role == ConfirmationRole.BOLUS }?.text ?: lines.firstOrNull()?.text.orEmpty()
                    Text(line, color = c.text, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp)
                }

                else                         -> Row(verticalAlignment = Alignment.Bottom) {
                    Text(unitsNumber(offered), color = c.text, fontSize = big, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (pen) stringResource(R.string.kusi_ins_unit_by_pen, unitWord()) else unitWord(), color = c.text2, fontSize = 24.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
            }
            (s.intent as? FlowIntent.Pen)?.let { p ->
                val at = f.time(p.timestamp)
                Text(
                    listOfNotNull(
                        p.insulinLabel,
                        if (p.offsetMin == 0) stringResource(R.string.kusi_ins_pen_injected_now, at) else stringResource(R.string.kusi_ins_pen_injected_ago, p.offsetMin, at)
                    ).joinToString(" · "),
                    color = c.text2, fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun Purpose(s: FlowScreen.Confirm) {
    val c = LocalCalmColors.current
    val text = when (val p = InsulinFlowModel.purpose(s.intent, s.prepared, s.asAdvisor)) {
        is InsulinFlowModel.Purpose.Meal      ->
            if (p.eCarbs > 0) stringResource(R.string.kusi_ins_purpose_ecarbs, p.carbs, p.eCarbs, p.eCarbsHours) else stringResource(R.string.kusi_ins_purpose_meal, p.carbs)

        InsulinFlowModel.Purpose.Correction   -> stringResource(R.string.kusi_ins_purpose_corr)
        is InsulinFlowModel.Purpose.CarbsOnly -> stringResource(R.string.kusi_ins_purpose_carbs_only)
        InsulinFlowModel.Purpose.Own          -> stringResource(R.string.kusi_ins_purpose_own)
        InsulinFlowModel.Purpose.Quick        -> stringResource(R.string.kusi_ins_purpose_quick)
        InsulinFlowModel.Purpose.Pen          -> stringResource(R.string.kusi_ins_purpose_pen)
        is InsulinFlowModel.Purpose.Advisor   -> stringResource(R.string.kusi_ins_purpose_advisor, p.carbs)
    }
    Text(text, color = c.text2, fontSize = 17.sp, lineHeight = 22.sp)
}

/** The bolus advisor folded into the confirm: one sentence and two cards, nothing preselected */
@Composable
private fun AdvisorBlock(state: CalmHomeState, s: FlowScreen.Confirm, controller: InsulinFlowController) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val carbs = s.prepared.offeredCarbs ?: (s.intent as? FlowIntent.Wizard)?.carbs ?: 0
    val amount = units(s.prepared.offeredInsulin ?: 0.0)
    val glucose = state.flow.bgMgdl?.let { f.glucose(it, state.flow.mmol) } ?: "–"
    Text(
        stringResource(R.string.kusi_ins_advisor_question, glucose), color = c.text, fontSize = 15.sp, lineHeight = 20.sp,
        modifier = Modifier.padding(bottom = 6.dp)
    )
    // the two cards as tall as the taller one (DE 1,3 wraps one of them to more lines)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AdvisorCard(
            stringResource(R.string.kusi_ins_advisor_now), stringResource(R.string.kusi_ins_advisor_now_sub, amount, carbs),
            s.asAdvisor == false, FlowTags.ADVISOR_NOW, Modifier.weight(1f).fillMaxHeight()
        ) { controller.pickAdvisor(false) }
        AdvisorCard(
            stringResource(R.string.kusi_ins_advisor_later), stringResource(R.string.kusi_ins_advisor_later_sub, amount),
            s.asAdvisor == true, FlowTags.ADVISOR_LATER, Modifier.weight(1f).fillMaxHeight()
        ) { controller.pickAdvisor(true) }
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun AdvisorCard(title: String, sub: String, picked: Boolean, tag: String, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(if (picked) c.blue.copy(alpha = 0.16f) else c.surface2)
            .border(if (picked) 2.dp else 1.dp, if (picked) c.blue else c.hair, shape)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                selected = picked
            }
            .testTag(tag)
            .padding(10.dp)
    ) {
        Text((if (picked) "✓ " else "") + title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(sub, color = c.text2, fontSize = 13.sp, lineHeight = 17.sp)
    }
}

/** The watch's warning chips (display only): word + 1,5 dp border, danger first */
@Composable
private fun WarningChips(warnings: List<KusiConfirmWarning>, state: CalmHomeState) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    // side by side where they fit: a chip and its detail stay together, a new chip wraps to the next line
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 6.dp).testTag(FlowTags.CONFIRM_CHIPS),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        warnings.sortedByDescending { it.level }.forEach { w ->
            val danger = w.level >= KusiConfirmWarning.LEVEL_DANGER
            val color = if (danger) c.red else c.amber
            val (word, detail) = when (w.code) {
                KusiConfirmWarning.W_BG_LOW         -> stringResource(R.string.kusi_ins_w_low) to w.value?.let { f.glucose(it, state.flow.mmol) }
                KusiConfirmWarning.W_BG_FALLING     ->
                    stringResource(if ((w.value ?: 0.0) <= KusiConfirmBuilder.FALLING_FAST_MGDL) R.string.kusi_ins_w_falling_fast else R.string.kusi_ins_w_falling) to
                        w.value?.let { f.delta(it, state.flow.mmol) }

                KusiConfirmWarning.W_BG_STALE       -> stringResource(R.string.kusi_ins_w_stale) to w.value?.let { stringResource(R.string.kusi_ins_w_stale_detail, it.roundToInt()) }
                KusiConfirmWarning.W_NO_BG          -> stringResource(R.string.kusi_ins_w_no_bg) to null
                KusiConfirmWarning.W_RECENT_BOLUS   -> stringResource(R.string.kusi_ins_w_recent_bolus) to
                    w.value2?.let { amt -> stringResource(R.string.kusi_ins_w_recent_bolus_detail, units(amt), (w.value ?: 0.0).roundToInt()) }

                KusiConfirmWarning.W_NEAR_MAX_BOLUS -> stringResource(R.string.kusi_ins_w_near_max) to w.value?.let { stringResource(R.string.kusi_ins_w_near_max_detail, units(it)) }
                KusiConfirmWarning.W_CONSTRAINT     -> stringResource(R.string.kusi_ins_w_limited) to w.value?.let { stringResource(R.string.kusi_ins_w_limited_detail, units(it)) }
                else                                -> stringResource(R.string.kusi_ins_w_other) to null
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    word, color = color, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).border(1.5.dp, color, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp)
                )
                detail?.let {
                    Spacer(Modifier.width(6.dp))
                    Text(f.keepUnits(it), color = c.text2, fontSize = 13.sp)
                }
            }
        }
    }
}

/**
 * "What AAPS sends · its own lines": the master's lines verbatim and in order, a role glyph each. [onLastSeen] reports
 * whether the last line is fully inside the visible area (the hold stays gated until it has been).
 */
@Composable
private fun LinesCard(lines: List<ConfirmationLine>, pen: Boolean, onLastSeen: (Boolean) -> Unit) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(shape)
            .background(c.surface2)
            .border(1.dp, c.hair, shape)
            .testTag(FlowTags.CONFIRM_LINES)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            stringResource(if (pen) R.string.kusi_ins_lines_title_pen else R.string.kusi_ins_lines_title), color = c.text2, fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold, lineHeight = 17.sp, modifier = Modifier.semantics { heading() }.padding(bottom = 4.dp)
        )
        if (lines.isEmpty()) LaunchedEffect(Unit) { onLastSeen(true) }
        lines.forEachIndexed { i, line ->
            val last = i == lines.lastIndex
            val (icon, tint) = lineGlyph(line.role, pen)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .then(
                        if (last) Modifier
                            .testTag(FlowTags.CONFIRM_LAST_LINE)
                            .onGloballyPositioned { co ->
                                val visible = co.boundsInWindow().height
                                onLastSeen(co.size.height > 0 && visible >= co.size.height - 1f)
                            }
                        else Modifier
                    ),
                verticalAlignment = Alignment.Top
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    keepFlowUnits(line.text), color = if (line.role == ConfirmationRole.WARNING) c.amber else c.text, fontSize = 15.sp, lineHeight = 20.sp,
                    fontWeight = if (line.role == ConfirmationRole.WARNING || line.role == ConfirmationRole.BOLUS) FontWeight.SemiBold else null
                )
            }
        }
    }
}

@Composable
private fun lineGlyph(role: ConfirmationRole, pen: Boolean): Pair<ImageVector, Color> {
    val c = LocalCalmColors.current
    return when (role) {
        ConfirmationRole.BOLUS       -> if (pen) Icons.Filled.Edit to c.text else Icons.Filled.InvertColors to c.blue
        ConfirmationRole.CARBS,
        ConfirmationRole.COB         -> Icons.Filled.Restaurant to FlowColors.carbs(c)
        ConfirmationRole.WARNING     -> Icons.Filled.Warning to c.amber
        ConfirmationRole.TEMP_TARGET -> Icons.Filled.Schedule to c.text2
        else                         -> Icons.Filled.Info to c.text2
    }
}

/** "⏱ AAPS keeps this check ready 1:54 · SMBs wait until you decide" + a track that empties */
@Composable
private fun Expiry(remainingMs: Long) {
    val c = LocalCalmColors.current
    val total = app.aaps.core.interfaces.queue.SmbPause.MAX_DURATION.inWholeMilliseconds.toFloat()
    val sec = ((remainingMs + 999) / 1000).toInt()
    val text = "%d:%02d".format(sec / 60, sec % 60)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).testTag(FlowTags.CONFIRM_EXPIRY)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Schedule, contentDescription = null, tint = c.text2, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.kusi_ins_expiry, text), color = c.text2, fontSize = 13.sp, lineHeight = 17.sp)
        }
        Spacer(Modifier.height(4.dp))
        Track(remainingMs / total, c.blue)
    }
}

// ---------------------------------------------------------------- after the hold

/** The end check and the commit run: "Sending …", nothing re-arms, Cancel is gone */
@Composable
internal fun ColumnScope.CommittingScreen(state: CalmHomeState, s: FlowScreen.Committing) {
    val c = LocalCalmColors.current
    val pen = s.intent.isPen
    FlowBody(
        header = { FlowHeader(stringResource(if (pen) R.string.kusi_ins_pen_confirm_title else R.string.kusi_ins_confirm_title), null, titleSize = 24.sp) },
        footer = {
            HoldToConfirm(
                label = stringResource(R.string.kusi_ins_sending), a11yAction = "", pen = pen, state = HoldGesture.State(phase = HoldGesture.Phase.DONE),
                gated = true, onEvent = {}, waitText = "", sendingText = stringResource(R.string.kusi_ins_sending)
            )
            Spacer(Modifier.height(8.dp))
        }
    ) {
        val offered = s.prepared.offeredInsulin
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(vertical = 6.dp).testTag(FlowTags.CONFIRM_AMOUNT)) {
            offered?.let {
                Text(unitsNumber(it), color = c.text, fontSize = 44.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(4.dp))
                Text(unitWord(), color = c.text2, fontSize = 20.sp, modifier = Modifier.padding(bottom = 6.dp))
            }
        }
        FlowStrip(state, four = false)
    }
}

/** S8: what the commit returned, in words. Display only */
@Composable
internal fun ColumnScope.OutcomeScreen(state: CalmHomeState, s: FlowScreen.Outcome, onClose: () -> Unit) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val pen = s.intent.isPen
    val applied = s.result is ActionProgress.Applied
    if (applied) LaunchedEffect(s.at) {
        delay(OUTCOME_CLOSE_MS)
        onClose()
    }
    val offered = s.prepared.offeredInsulin ?: 0.0
    val carbs = s.prepared.offeredCarbs ?: 0
    val (title, body) = when (val r = s.result) {
        ActionProgress.Applied -> when {
            pen           -> stringResource(R.string.kusi_ins_recorded_title) to stringResource(
                R.string.kusi_ins_recorded, units(offered), (s.intent as FlowIntent.Pen).insulinLabel ?: "", f.time(s.intent.timestamp)
            )

            offered <= 0.0 -> stringResource(R.string.kusi_ins_recorded_title) to stringResource(R.string.kusi_ins_sent_carbs_only, carbs)
            // "Give now, carbs later": the master stores no carbs, so S8 never says they are recorded
            else           -> stringResource(R.string.kusi_ins_sent_title, f.time(s.at)) to listOfNotNull(
                stringResource(R.string.kusi_ins_sent, units(offered)),
                when {
                    s.asAdvisor -> stringResource(R.string.kusi_ins_sent_advisor)
                    carbs > 0   -> stringResource(R.string.kusi_ins_sent_carbs, carbs)
                    else        -> null
                }
            ).joinToString(" ")
        }

        is ActionProgress.Rejected    -> stringResource(R.string.kusi_ins_not_given_title) to
            if (r.reason == FailureReason.NoPendingBolus) stringResource(R.string.kusi_ins_replaced)
            else stringResource(R.string.kusi_ins_rejected, r.detail ?: textRef(r.reason.failText()))

        is ActionProgress.Unconfirmed -> stringResource(R.string.kusi_ins_unconfirmed_title) to stringResource(R.string.kusi_ins_unconfirmed)
        else                          -> stringResource(R.string.kusi_ins_unconfirmed_title) to stringResource(R.string.kusi_ins_unconfirmed)
    }
    FlowBody(
        header = {},
        footer = {
            DockRow { FlowButton(stringResource(R.string.kusi_ins_close), FlowButtonStyle.QUIET, onClose, Modifier.weight(1f), tag = FlowTags.CANCEL) }
        }
    ) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.testTag(FlowTags.SENT)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when {
                        !applied -> Icons.Filled.Warning
                        pen      -> Icons.Filled.Edit
                        else     -> Icons.Filled.CheckCircle
                    }, contentDescription = null, tint = if (!applied) c.amber else if (pen) c.text else c.mint, modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(title, color = c.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(body, color = c.text, fontSize = 17.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 10.dp))
            if (applied) Text(stringResource(R.string.kusi_ins_sent_close), color = c.text2, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
        }
        // no facts strip: its IOB and last bolus do not have this delivery yet (Calm home shows it until the pod confirms)
        Spacer(Modifier.height(6.dp))
    }
}

// ---------------------------------------------------------------- S9

/**
 * S9: a lock that came up while the flow was open, in words; Carbs eaten and (pump-only locks) Record pen dose. It is
 * live (F8): it names [live], the lock Calm home has now, and when that has cleared it says so and leads back to the
 * calculator. Never a low (owner, 30 Nov 2026: a low warns on the sheet and the confirm, it does not lock).
 */
@Composable
internal fun ColumnScope.LockViewScreen(
    state: CalmHomeState, s: FlowScreen.LockView, live: InsulinLock?, onClose: () -> Unit, onCarbs: (() -> Unit)?, onPen: (() -> Unit)?,
    onBackToCalc: () -> Unit
) {
    val c = LocalCalmColors.current
    val cleared = live == null
    FlowBody(
        header = {
            FlowHeader(
                stringResource(if (cleared) R.string.kusi_ins_title else R.string.kusi_calm_lock_title_insulin), null,
                if (cleared) null else Icons.Filled.Lock, c.text2
            )
        },
        footer = {
            DockRow {
                FlowButton(stringResource(R.string.kusi_ins_close), FlowButtonStyle.QUIET, onClose, Modifier.weight(1f), tag = FlowTags.CANCEL)
            }
        }
    ) {
        Column(Modifier.fillMaxWidth().testTag(FlowTags.LOCK_VIEW)) {
            if (live == null) {
                Text(
                    stringResource(R.string.kusi_ins_lock_cleared), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                Spacer(Modifier.height(12.dp))
                FlowButton(stringResource(R.string.kusi_ins_back_to_calc), FlowButtonStyle.PRIMARY, onBackToCalc, Modifier.fillMaxWidth(), tag = FlowTags.LOCK_BACK, height = 52.dp)
                Spacer(Modifier.height(12.dp))
            } else {
                s.notice?.let { NoticeCard(noticeText(it), amber = true) }
                Text(
                    lockShortText(live), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                Text(
                    flowLockLongText(live), color = c.text2, fontSize = 16.sp, lineHeight = 22.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp)
                )
            }
            ContextStrip(listOf(StripCells.glucose(state), StripCells.insulin(state).withUnit(unitWord()), StripCells.carbs(state), flowLastBolus(state)))
            Spacer(Modifier.height(10.dp))
            if (!cleared) onCarbs?.let {
                FlowButton(stringResource(R.string.kusi_ins_carbs_eaten), FlowButtonStyle.QUIET, it, Modifier.fillMaxWidth(), tag = FlowTags.LOCK_CARBS, height = 52.dp)
                Text(stringResource(R.string.kusi_ins_carbs_eaten_note), color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            }
            onPen?.let { QuietLink(stringResource(R.string.kusi_ins_record_pen_link), FlowTags.LOCK_PEN, onClick = it) }
        }
    }
}

/**
 * The lock's long words, as the Insulin menu has them (Calm home's own copy there is private since 1610). No low: it is
 * not a lock any more
 */
@Composable
private fun flowLockLongText(reason: InsulinLock): String = when (reason) {
    InsulinLock.STARTING        -> stringResource(R.string.kusi_calm_lock_long_starting)
    InsulinLock.BOLUS_RUNNING   -> stringResource(R.string.kusi_calm_lock_long_bolus_running)
    InsulinLock.WAITING_FOR_POD -> stringResource(R.string.kusi_calm_lock_long_waiting_for_pod)
    InsulinLock.POD_FAULT       -> stringResource(R.string.kusi_calm_lock_long_pod_fault)
    InsulinLock.POD_SUSPENDED   -> stringResource(R.string.kusi_calm_lock_long_pod_suspended)
    InsulinLock.NO_POD          -> stringResource(R.string.kusi_calm_lock_long_no_pod)
    InsulinLock.PUMP_NOT_READY  -> stringResource(R.string.kusi_calm_lock_long_pump_not_ready)
    InsulinLock.DISCONNECTED    -> stringResource(R.string.kusi_calm_lock_long_disconnected)
    InsulinLock.SUPER_BOLUS     -> stringResource(R.string.kusi_calm_lock_long_super_bolus)
    InsulinLock.CLOCK_CHANGE    -> stringResource(R.string.kusi_calm_lock_long_clock_change)
    InsulinLock.JUST_GIVEN      -> stringResource(R.string.kusi_calm_lock_long_just_given)
    InsulinLock.NOT_ALLOWED     -> stringResource(R.string.kusi_calm_lock_long_not_allowed)
    InsulinLock.OTHER           -> stringResource(R.string.kusi_calm_lock_long_other)
}
