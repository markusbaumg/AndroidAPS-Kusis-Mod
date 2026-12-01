package app.aaps.kusi.calmhome.ui.insulin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.InvertColorsOff
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonSkippableComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.core.data.model.CarbsType
import app.aaps.core.interfaces.clientcontrol.FailureReason
import app.aaps.core.ui.clientcontrol.failText
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.insulin.FingerstickRules
import app.aaps.kusi.calmhome.model.insulin.FlowNotice
import app.aaps.kusi.calmhome.model.insulin.FlowScreen
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel
import app.aaps.kusi.calmhome.model.insulin.KeypadRules
import app.aaps.kusi.calmhome.model.insulin.PenAmountRule
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.calmhome.ui.FitText
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.agoText
import app.aaps.kusi.calmhome.ui.lockShortText
import app.aaps.kusi.calmhome.ui.sheets.ContextStrip
import app.aaps.kusi.calmhome.ui.sheets.StripCell
import app.aaps.kusi.calmhome.ui.sheets.StripCells
import app.aaps.kusi.calmhome.ui.sheets.dialogsOnlyText
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import kotlin.math.abs
import app.aaps.core.ui.compose.stringResource as textRef

// ---------------------------------------------------------------- shared

/**
 * The facts strip with AAPS's own unit word (Q1). [glucoseOld] (S1-F): the glucose cell says how old the reading is,
 * in amber ("17 min old"), as the reason line does
 */
@Composable
internal fun FlowStrip(state: CalmHomeState, four: Boolean = true, glucoseOld: Boolean = false) {
    val u = unitWord()
    val c = LocalCalmColors.current
    val home = StripCells.glucose(state)
    // large fonts: the reading's age as the bolus cell writes it ("1 Min."), so a quarter cell keeps it on one line
    val ageMin = state.meta.ageMinutes?.takeIf { it >= 1 }?.toInt()
    val longAge = ageMin?.let { stringResource(R.string.kusi_calm_age_minutes, it) }
    val shortAge = ageMin?.let { stringResource(R.string.kusi_ins_strip_age, it) }
    val glucose = if (LocalDensity.current.fontScale >= 1.15f && longAge != null && shortAge != null && home.sub?.contains(longAge) == true) StripCell(
        label = home.label, value = home.value, valueColor = home.valueColor, unit = home.unit, sub = home.sub.replace(longAge, shortAge),
        extra = home.extra, valueEdge = home.valueEdge, valueFill = home.valueFill, strike = home.strike, subColor = home.subColor,
        subStrong = home.subStrong, tag = home.tag, subLines = home.subLines
    ) else home
    val age = state.flow.bgTimestamp?.let { ((state.now - it) / 60_000L).coerceAtLeast(0L) }
    val glucoseCell = if (glucoseOld && age != null) StripCell(
        label = glucose.label, value = glucose.value, valueColor = glucose.valueColor, unit = glucose.unit,
        sub = stringResource(R.string.kusi_ins_fs_old, age.toInt()), extra = glucose.extra, valueEdge = glucose.valueEdge,
        valueFill = glucose.valueFill, strike = glucose.strike, subColor = c.amber, subStrong = true, tag = glucose.tag, subLines = glucose.subLines
    ) else glucose
    val cells = buildList {
        add(glucoseCell)
        add(StripCells.insulin(state).withUnit(u))
        if (four) add(StripCells.carbs(state))
        add(flowLastBolus(state))
    }
    ContextStrip(cells)
}

/**
 * The last bolus cell with AAPS's unit word and a label that fits a quarter strip at DE 1,3 ("Bolus").
 * KUSI: calm wizard (build 1614, UX review N1): the amount with two decimals ("1,00"), as the calm sheet and every
 * insulin amount of the flow write it, so the same fact keeps its format at the hand-off. Display only.
 */
@Composable
internal fun flowLastBolus(state: CalmHomeState): StripCell = StripCells.lastBolus(state).let { cell ->
    val label = stringResource(R.string.kusi_ins_strip_last_bolus)
    val last = state.facts.lastBolus
    val unit = if (last != null) unitWord() else cell.unit
    StripCell(
        label = label, value = last?.let { unitsNumber(it.amount) } ?: cell.value, valueColor = cell.valueColor, unit = unit, sub = cell.sub, extra = cell.extra, valueEdge = cell.valueEdge,
        valueFill = cell.valueFill, strike = cell.strike, subColor = cell.subColor, subStrong = cell.subStrong, tag = cell.tag, subLines = cell.subLines
    )
}

/** A signed amount with the decimal comma of every Calm home number ("+4,50", "−1,25"); one that rounds to 0 is "+0,00", never "−0,00" */
internal fun signed(u: Double): String = (if (isMinus(u)) "−" else "+") + WidgetLogic.decimal(abs(u), 2)

/**
 * A label's amount that can be negative, with the same real minus as [signed] ("−0,45", never the hyphen of
 * `String.format`); a positive one and one that rounds to 0 have no sign ("0,90", "0,00"). Display only (build 1613).
 */
internal fun minusNumber(u: Double): String = (if (isMinus(u)) "−" else "") + WidgetLogic.decimal(abs(u), 2)

/** [minusNumber] with AAPS's unit word: "−0,45 IE" (the Why row's active insulin label) */
@Composable
internal fun minusUnits(u: Double): String = minusNumber(u) + NBSP + unitWord()

/** Negative and still not 0 with two decimals */
private fun isMinus(u: Double): Boolean = u < 0.0 && WidgetLogic.decimal(abs(u), 2).any { it in '1'..'9' }

@Composable
internal fun noticeText(n: FlowNotice): String = when (n) {
    FlowNotice.Expired              -> stringResource(R.string.kusi_ins_expired)
    FlowNotice.ExpiredPen           -> stringResource(R.string.kusi_ins_expired_pen)
    is FlowNotice.Refused           -> stringResource(
        R.string.kusi_ins_refused,
        n.detail ?: n.reason?.takeIf { it != FailureReason.Unknown }?.let { textRef(it.failText()) } ?: stringResource(R.string.kusi_ins_refused_unknown)
    )
    FlowNotice.CannotDeliver        -> stringResource(R.string.kusi_ins_cannot_deliver)
    FlowNotice.Mismatch             -> stringResource(R.string.kusi_ins_mismatch)
    FlowNotice.LinesDiffer          -> stringResource(R.string.kusi_ins_lines_differ)
    is FlowNotice.PenAboveHard      -> stringResource(R.string.kusi_ins_pen_above_hard, units(n.amount), units(n.hard))
    FlowNotice.PenNoInsulin         -> stringResource(R.string.kusi_ins_pen_no_insulin)
    is FlowNotice.NotGiven          -> stringResource(R.string.kusi_ins_not_given, lockShortText(n.lock))
    FlowNotice.BolusStarted         -> stringResource(R.string.kusi_ins_not_given, stringResource(R.string.kusi_ins_bolus_started))
    FlowNotice.BolusMeanwhile       -> stringResource(R.string.kusi_ins_not_given, stringResource(R.string.kusi_ins_changed_bolus))
    is FlowNotice.Changed           -> stringResource(R.string.kusi_ins_changed_reason, dialogsOnlyText(n.reason, null))
    is FlowNotice.QuickOff          -> stringResource(R.string.kusi_ins_not_given, quickOffText(n.off))
    is FlowNotice.GlucoseOldNow     -> n.minutes?.let { stringResource(R.string.kusi_ins_glucose_old_now, it.toInt()) } ?: stringResource(R.string.kusi_ins_fs_first)
    is FlowNotice.Blocked           -> stringResource(R.string.kusi_ins_not_given, stringResource(R.string.kusi_ins_blocked_other))
    FlowNotice.LoopChanged          -> stringResource(R.string.kusi_ins_loop_changed)
}

@Composable
internal fun quickOffText(off: QuickAmountRules.Off): String = when (off) {
    is QuickAmountRules.Off.Dialogs      -> dialogsOnlyText(off.reason, null)
    QuickAmountRules.Off.NoFreshGlucose  -> stringResource(R.string.kusi_ins_quick_off_no_bg)
    QuickAmountRules.Off.TrendUnknown    -> stringResource(R.string.kusi_ins_quick_off_trend)
    QuickAmountRules.Off.FallingFast     -> stringResource(R.string.kusi_ins_quick_off_falling)
    QuickAmountRules.Off.PodCannotGive   -> stringResource(R.string.kusi_ins_quick_off_pod)
    QuickAmountRules.Off.CarbsTyped      -> stringResource(R.string.kusi_ins_quick_carbs)
    QuickAmountRules.Off.NotReady        -> stringResource(R.string.kusi_ins_getting_ready)
    QuickAmountRules.Off.SmbDelivering   -> stringResource(R.string.kusi_ins_waiting_smb)
    QuickAmountRules.Off.Busy            -> stringResource(R.string.kusi_ins_busy)
}

/** The same reason in two or three words, for the cell in the pills' place (build panel §15) */
@Composable
internal fun quickOffShort(off: QuickAmountRules.Off, patchPump: Boolean): String = stringResource(
    when (off) {
        is QuickAmountRules.Off.Dialogs      -> when (off.reason) {
            DialogsOnlyReason.CLIENT           -> R.string.kusi_ins_quick_short_client
            DialogsOnlyReason.PAUSED           -> R.string.kusi_ins_quick_short_paused
            DialogsOnlyReason.GLUCOSE_OLD      -> R.string.kusi_ins_quick_off_no_bg
            DialogsOnlyReason.LOOP_LATE        -> R.string.kusi_ins_quick_short_loop_late
            DialogsOnlyReason.PUMP_NOT_REACHED -> if (patchPump) R.string.kusi_ins_quick_short_pod_not_reached else R.string.kusi_ins_quick_short_pump_not_reached
            DialogsOnlyReason.BG_QUALITY       -> R.string.kusi_ins_quick_short_bg_quality
            DialogsOnlyReason.BG_FROZEN        -> R.string.kusi_ins_quick_short_bg_frozen
        }

        QuickAmountRules.Off.NoFreshGlucose  -> R.string.kusi_ins_quick_off_no_bg
        QuickAmountRules.Off.TrendUnknown    -> R.string.kusi_ins_quick_short_trend
        QuickAmountRules.Off.FallingFast     -> R.string.kusi_ins_quick_short_falling
        QuickAmountRules.Off.PodCannotGive   -> R.string.kusi_ins_quick_short_pod
        QuickAmountRules.Off.CarbsTyped      -> R.string.kusi_ins_quick_short_carbs
        QuickAmountRules.Off.NotReady        -> R.string.kusi_ins_quick_short_ready
        QuickAmountRules.Off.SmbDelivering   -> R.string.kusi_ins_quick_short_smb
        QuickAmountRules.Off.Busy            -> R.string.kusi_ins_quick_short_busy
    }
)

/** A field cell: label, value (+ unit), sub; a 2 dp ring when focused (blue for pump, ink for pen) */
@Composable
internal fun RowScope.FieldCell(
    label: String,
    value: String,
    placeholder: Boolean,
    unit: String?,
    sub: String?,
    focused: Boolean,
    tag: String,
    onClick: (() -> Unit)?,
    subAmber: Boolean = false,
    struck: Boolean = false,
    pen: Boolean = false,
    a11y: String? = null,
    numeralsBefore1614: Boolean = false
) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(18.dp)
    val ring = if (pen) c.text else c.blue
    // large fonts: a little less air around the numeral (S1's five cells stay above the fold)
    val large = LocalDensity.current.fontScale >= 1.15f
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 96.dp)
            .clip(shape)
            .background(c.surface2)
            .then(if (focused) Modifier.border(2.dp, ring, shape) else Modifier.border(1.dp, c.hair, shape))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { a11y?.let { contentDescription = it } }
            .testTag(tag)
            .padding(horizontal = 12.dp, vertical = if (large) 6.dp else 8.dp)
    ) {
        FitText(label, c.text2, 14.sp, minSize = 10.sp)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(vertical = if (large) 2.dp else 4.dp)) {
            // KUSI: calm wizard (build 1614, UX review F1): on the screens the calm sheet hands on to (S1-F, S4, S5) the digits
            // are never smaller at font 1,3 than at 1,0 (`cappedSp`, held at the 1,0 size). [numeralsBefore1614] keeps the
            // old rule for build 1613's S1 (the Tastenfeld setting: its five cells and the falling-fast reason stay above
            // the fold at 745 dp / 1,3 only with it, clip audit) and the render-only prototype A
            val big = if (numeralsBefore1614) (44f * LocalDensity.current.fontScale.coerceAtMost(1.15f) / LocalDensity.current.fontScale).sp
            else app.aaps.kusi.calmhome.ui.wizard.cappedSp(44f, maxScale = 1f)
            Text(
                value, color = when {
                    placeholder -> c.text3
                    subAmber    -> c.amber
                    else        -> c.text
                }, fontWeight = FontWeight.SemiBold, maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(
                    fontSize = big, lineHeight = big, textDecoration = if (struck) TextDecoration.LineThrough else null,
                    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                        androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
                    )
                )
            )
            unit?.let {
                Spacer(Modifier.width(4.dp))
                Text(it, color = c.text2, fontSize = 20.sp, lineHeight = 20.sp)
            }
        }
        sub?.let { FitText(it, if (subAmber) c.amber else c.text2, 13.sp, minSize = 10.sp, maxLines = 3, fontWeight = if (subAmber) FontWeight.SemiBold else null) }
    }
}

// ---------------------------------------------------------------- S1 / S1-F / S2 / S3

// they read the controller's live checks (quick pills, primary, busy): never skipped while the flow recomposes
@NonSkippableComposable
@Composable
internal fun ColumnScope.EntryScreen(
    state: CalmHomeState,
    controller: InsulinFlowController,
    screen: FlowScreen.Entry,
    wiz: WizardDialogUiState,
    carbsText: String,
    fsText: String,
    onClose: () -> Unit,
    onCarbs: (() -> Unit)?,
    onCalculator: (() -> Unit)?,
    anyAmountAllowed: Boolean,
    rowFirst: Boolean
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val dialogs = (state.insulin as? InsulinAvailability.DialogsOnly)?.reason
    val s1f = controller.needsFingerstickNow()
    val fsResult = controller.fingerstickResult()
    // F1: the field, its focus and the "," key stay until the fingerstick is handed to the calculator
    val onFs = s1f && controller.fingerstickFocused.value
    val primary = controller.primary()
    val answer = InsulinFlowModel.answer(wiz)
    val busy = primary == InsulinFlowModel.Primary.Checking && controller.busy
    // large fonts (1,15 and up, as the keypad): the counted card keeps its first line and "Why", tighter gaps, so all five
    // ways to give or record stay above the fold at the S24's 776 dp (the details are one tap away in Why)
    val compact = LocalDensity.current.fontScale >= 1.15f
    // and on a short screen (three-button navigation, 745 dp) the three text cells drop their icon (the pills keep the
    // drop, the pen cell its dashed edge): one more line of room
    val tight = compact && LocalConfiguration.current.screenHeightDp < 760
    // build panel §15: [rowFirst] = Calm home was in a low (the red line on the sheet) when the sheet opened: the quick row
    // comes before the keypad, so the pills, Own amount, Pen dose and Carbs only are on screen without scrolling (also
    // DE 1,3 on 745 dp); the warning stays first. Display only. Fixed for the open sheet (InsulinFlow, dosing review
    // R9-3), never from a typed fingerstick, so no key moves on a new reading or while a key is pressed
    FlowBody(
        header = {
            FlowHeader(
                stringResource(R.string.kusi_ins_title),
                trailing = if (dialogs == null && !s1f) stringResource(R.string.kusi_calm_sheet_nothing_given) else null
            )
            if (s1f) ReasonLine(stringResource(R.string.kusi_ins_fs_first), amber = true)
            else if (dialogs != null) ReasonLine(dialogsOnlyText(dialogs, state.loopAgeMin, state.capsule.pod?.patchPump ?: true), amber = dialogs.checkFirst())
        },
        footer = {
            DockRow {
                FlowButton(
                    stringResource(R.string.kusi_calm_sheet_cancel), FlowButtonStyle.QUIET, onClose,
                    Modifier.widthIn(min = 112.dp).then(if (primary == InsulinFlowModel.Primary.PodCannotGive) Modifier.weight(1f) else Modifier),
                    tag = FlowTags.CANCEL
                )
                if (primary != InsulinFlowModel.Primary.PodCannotGive) PrimaryButton(primary, controller, Modifier.weight(1f))
            }
        }
    ) {
        // owner, 30 Nov 2026: a low warns, it never locks (the calculator's fingerstick, or Calm home's low); a calculator
        // without glucose does not count it (re-check N1)
        FlowLowWarning(state, flowFingerstickMgdl(state, controller, wiz, fsResult), if (wiz.useBg) FlowLowBody.SHEET else FlowLowBody.SHEET_NO_GLUCOSE)
        screen.notice?.let { n ->
            NoticeCard(noticeText(n), amber = n !is FlowNotice.Refused, action = if (n == FlowNotice.CannotDeliver && anyAmountAllowed) ({
                QuietLink(stringResource(R.string.kusi_ins_record_pen_link), FlowTags.PEN) { controller.openPen() }
            }) else null)
        }
        if (wiz.forcedRecordOnly && screen.notice != FlowNotice.CannotDeliver) NoticeCard(stringResource(R.string.kusi_ins_cannot_deliver), amber = true, action = if (anyAmountAllowed) ({
            QuietLink(stringResource(R.string.kusi_ins_record_pen_link), FlowTags.PEN) { controller.openPen() }
        }) else null)
        FlowStrip(state, glucoseOld = s1f && controller.home.needsFingerstick)
        Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
        // ---- the question and the answer
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (s1f) {
                val fsUnit = stringResource(if (state.flow.mmol) R.string.kusi_ins_unit_mmol else R.string.kusi_ins_unit_mgdl)
                FieldCell(
                    label = stringResource(R.string.kusi_ins_fs_field), value = fsText.ifEmpty { "–" }, placeholder = fsText.isEmpty(),
                    unit = null, sub = stringResource(R.string.kusi_ins_fs_unit, fsUnit), focused = onFs, tag = FlowTags.FS_FIELD,
                    onClick = { controller.focusFingerstick() },
                    subAmber = fsResult is FingerstickRules.Result.Far || fsResult is FingerstickRules.Result.OutOfRange
                )
            }
            val maxCarbs = wiz.maxCarbs
            val typed = controller.typedCarbs()
            val above = typed != null && maxCarbs > 0 && typed > maxCarbs
            FieldCell(
                label = stringResource(if (s1f) R.string.kusi_ins_carbs_q_numbered else R.string.kusi_ins_carbs_q),
                value = carbsText.ifEmpty { "0" }, placeholder = carbsText.isEmpty(), unit = stringResource(R.string.kusi_calm_unit_g),
                sub = if (above) stringResource(R.string.kusi_ins_above_max_carbs, typed, maxCarbs) else if (maxCarbs > 0) stringResource(R.string.kusi_ins_carbs_max, maxCarbs) else null,
                focused = !onFs, tag = FlowTags.CARBS_FIELD, onClick = { controller.focusCarbs() }, subAmber = above, struck = above,
                numeralsBefore1614 = !s1f
            )
            if (!s1f) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = c.text3, modifier = Modifier.size(20.dp))
                AnswerCell(answer, wiz, busy)
            }
        }
        if (s1f) {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.kusi_ins_needs_glucose), color = c.text2, fontSize = 14.sp, modifier = Modifier.testTag(FlowTags.ANSWER))
            when (fsResult) {
                is FingerstickRules.Result.Far        -> {
                    val sensor = state.flow.bgMgdl?.let { f.glucose(it, state.flow.mmol) } ?: "–"
                    val age = state.flow.bgTimestamp?.let { agoText(it, state.now) } ?: "–"
                    NoticeCard(stringResource(R.string.kusi_ins_fs_far, fsText, sensor, age), amber = true, action = {
                        QuietLink(stringResource(R.string.kusi_ins_fs_yes, fsText), FlowTags.FS_YES) { controller.confirmFar() }
                    })
                }

                is FingerstickRules.Result.OutOfRange ->
                    NoticeCard(stringResource(R.string.kusi_ins_fs_out_of_range, fsText, f.number(fsResult.max, if (state.flow.mmol) 1 else 0)), amber = true)

                else                                  -> Unit
            }
            // the quiet way out: no meter, calculate without glucose (the stock toggle also turns the TT off; the chips say so)
            QuietLink(stringResource(R.string.kusi_ins_no_meter), FlowTags.NO_METER, sub = stringResource(R.string.kusi_ins_no_meter_sub)) { controller.withoutGlucose() }
        }
        Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
        if (!s1f) CountedCard(state, wiz, answer, controller.glucoseSource() == app.aaps.kusi.calmhome.model.insulin.GlucoseSource.FINGERSTICK, compact) {
            if (screen.sub == FlowScreen.Entry.Sub.WHY) controller.showCalc() else controller.showWhy()
        }
        when (screen.sub) {
            FlowScreen.Entry.Sub.WHY    -> WhyPanel(wiz, onAdjust = { controller.showAdjust() }, onCalculator = onCalculator, onKeypad = { controller.showCalc() })
            FlowScreen.Entry.Sub.ADJUST -> AdjustPanel(controller, wiz, onDone = { controller.showCalc() })
            FlowScreen.Entry.Sub.CALC   -> {
                // the row's height never changes with its state (offered or off), so in a low nothing above the keypad moves
                // while carbs are typed or an SMB starts; the above-max line (it can come and go) stays under the keypad
                if (rowFirst) {
                    QuickRow(controller, onCarbs, anyAmountAllowed, compact, tight, state.capsule.pod?.patchPump ?: true)
                    Spacer(Modifier.height(if (compact) 4.dp else 6.dp))
                }
                CalmKeypad(
                    separator = onFs && state.flow.mmol,
                    onKey = { k -> if (onFs) controller.keyFingerstick(k) else controller.keyCarbs(k) }
                )
                if (!rowFirst) {
                    Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
                    QuickRow(controller, onCarbs, anyAmountAllowed, compact, tight, state.capsule.pod?.patchPump ?: true)
                }
                QuickAboveMaxLine(controller)
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

internal fun DialogsOnlyReason.checkFirst(): Boolean =
    this == DialogsOnlyReason.LOOP_LATE || this == DialogsOnlyReason.GLUCOSE_OLD || this == DialogsOnlyReason.PUMP_NOT_REACHED ||
        this == DialogsOnlyReason.BG_QUALITY || this == DialogsOnlyReason.BG_FROZEN

@Composable
internal fun ReasonLine(text: String, amber: Boolean) {
    val c = LocalCalmColors.current
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag(FlowTags.REASON), verticalAlignment = Alignment.CenterVertically) {
        if (amber) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = c.amber, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = if (amber) c.amber else c.text2, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * A quiet text row with a chevron (never blue: "Record pen dose ›", "No meter? …", "Yes, … is right"); [icon] in place
 * of the chevron when the tap does not navigate ("Which insulin?" swaps), [clickLabel] says what the tap does
 */
@Composable
internal fun QuietLink(
    text: String, tag: String, sub: String? = null, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
    clickLabel: String? = null, onClick: () -> Unit
) {
    val c = LocalCalmColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, c.hair2, RoundedCornerShape(14.dp))
            .clickable(onClickLabel = clickLabel, onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .testTag(tag)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            sub?.let { Text(it, color = c.text2, fontSize = 13.sp) }
        }
        Icon(icon, contentDescription = null, tint = c.text2, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun RowScope.AnswerCell(answer: InsulinFlowModel.Answer, wiz: WizardDialogUiState, busy: Boolean) {
    val c = LocalCalmColors.current
    val label = when (answer.kind) {
        InsulinFlowModel.AnswerKind.ZERO_NO_CARBS, InsulinFlowModel.AnswerKind.CORRECTION -> stringResource(R.string.kusi_ins_without_carbs)
        else                                                                              -> stringResource(R.string.kusi_ins_suggests)
    }
    val sub = when (answer.kind) {
        InsulinFlowModel.AnswerKind.ZERO_NO_CARBS    -> stringResource(R.string.kusi_ins_no_insulin_now)
        InsulinFlowModel.AnswerKind.CORRECTION       -> stringResource(R.string.kusi_ins_correction)
        InsulinFlowModel.AnswerKind.MEAL,
        InsulinFlowModel.AnswerKind.CARBS_NO_INSULIN -> stringResource(R.string.kusi_ins_for, answer.carbs)
    }
    // a zero answer is "0" (FINAL_SPEC S1 table, f01), every other number is AAPS's own two decimals
    val number = if (answer.insulin < 0.005) "0" else unitsNumber(answer.insulin)
    val u = unitWord()
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .testTag(FlowTags.ANSWER)
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.Center
    ) {
        FitText(label, c.text2, 14.sp, minSize = 10.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            val big = (44f * LocalDensity.current.fontScale.coerceAtMost(1.15f) / LocalDensity.current.fontScale).sp
            BigNumeral(if (wiz.initialized) number else "–", if (busy) c.text3 else c.text, big, Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(4.dp))
            Text(u, color = c.text2, fontSize = 20.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        FitText(sub, c.text2, 13.sp, minSize = 10.sp, maxLines = 2)
        if (answer.limited) LimitChip(stringResource(R.string.kusi_ins_limit_chip, units(wiz.maxBolus)))
    }
}

/** The big numeral of a field or the answer, its line trimmed to the glyphs (no empty band above and below at font 1,3) */
@Composable
internal fun BigNumeral(text: String, color: androidx.compose.ui.graphics.Color, size: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) {
    Text(
        text, color = color, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = modifier,
        style = androidx.compose.ui.text.TextStyle(
            fontSize = size, lineHeight = size,
            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
            )
        ),
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = (size.value * 0.62f).sp, maxFontSize = size, stepSize = 0.5.sp)
    )
}

@Composable
internal fun LimitChip(text: String) {
    val c = LocalCalmColors.current
    Text(
        text, color = c.amber, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).border(1.5.dp, c.amber, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

/** The glucose the calculator used, for the zero lines: the fingerstick when it is the source, else the sensor reading */
@Composable
private fun zeroLineGlucose(state: CalmHomeState, wiz: WizardDialogUiState, fingerstick: Boolean): String =
    LocalCalmFormat.current.glucose(if (fingerstick) FingerstickRules.toMgdl(wiz.bg, state.flow.mmol) else state.flow.bgMgdl ?: 0.0, state.flow.mmol)

/** Line A (the calculator's own parts) and line B (chips, source, percentage, not counted, Why): the whole card is the Why button */
@Composable
private fun CountedCard(state: CalmHomeState, wiz: WizardDialogUiState, answer: InsulinFlowModel.Answer, fingerstick: Boolean, compact: Boolean, onWhy: () -> Unit) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val shape = RoundedCornerShape(16.dp)
    val parts = InsulinFlowModel.parts(wiz)
    val lineA = when {
        !wiz.initialized                                                        -> stringResource(R.string.kusi_ins_getting_ready)
        // below the target (BolusWizard's own glucose part is negative): the low sentence, never "glucose asks for 0,00 U"
        // next to a carbs figure that counts that negative part (build panel M3). Both numbers are AAPS's own
        answer.kind == InsulinFlowModel.AnswerKind.ZERO_NO_CARBS && answer.carbsEquivalent > 0 && wiz.useBg && wiz.insulinFromBG < 0.0 ->
            stringResource(R.string.kusi_ins_zero_low_line, zeroLineGlucose(state, wiz, fingerstick), answer.carbsEquivalent)

        // these two sentences name the active insulin itself, so they keep the home's IOB (positive, the stock IOB chip's two
        // reads), never the calculator's part with its minus (build 1613, F-1 checked)
        answer.kind == InsulinFlowModel.AnswerKind.ZERO_NO_CARBS && answer.carbsEquivalent > 0 && wiz.useBg ->
            stringResource(
                R.string.kusi_ins_zero_line, units(state.facts.iob), zeroLineGlucose(state, wiz, fingerstick),
                units(wiz.insulinFromBG.coerceAtLeast(0.0)), answer.carbsEquivalent
            )

        answer.kind == InsulinFlowModel.AnswerKind.CARBS_NO_INSULIN             -> stringResource(R.string.kusi_ins_carbs_covered, answer.carbs, units(state.facts.iob))
        parts.isEmpty()                                                         -> stringResource(R.string.kusi_ins_nothing_counted)
        else                                                                    -> {
            val shown = parts.take(InsulinFlowModel.PARTS_SHOWN).map { p -> stringResource(R.string.kusi_ins_part, signed(p.insulin), partWord(p.kind)) }
            val more = parts.size - InsulinFlowModel.PARTS_SHOWN
            (shown + if (more > 0) listOf(stringResource(R.string.kusi_ins_more, more)) else emptyList()).joinToString(" · ")
        }
    }
    val chips = InsulinFlowModel.chips(wiz).map { chipText(it) }
    val notCounted = InsulinFlowModel.notCounted(wiz).map { notCountedWord(it, wiz) }
    val isf = if (state.flow.mmol) f.number(wiz.isf, 1) else f.number(wiz.isf, 0)
    val lineB = buildList {
        add(stringResource(R.string.kusi_ins_source, f.number(wiz.ic, if (wiz.ic % 1.0 == 0.0) 0 else 1), isf))
        add(stringResource(R.string.kusi_ins_percent, wiz.percentage))
        if (notCounted.isNotEmpty()) add(stringResource(R.string.kusi_ins_not_counted, notCounted.joinToString(", ")))
    }.joinToString(" · ")
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(c.surface2)
            .border(1.dp, c.hair, shape)
            .clickable(onClick = onWhy)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .testTag(FlowTags.COUNTED)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        val why = stringResource(R.string.kusi_ins_why)
        Text(
            buildAnnotatedString {
                append(numbersStrong(lineA))
                // large fonts: "Why" ends line A; the sources and what is not counted are in Why, one tap away
                if (compact) {
                    append(" · ")
                    withStyle(SpanStyle(color = c.blue, fontWeight = FontWeight.SemiBold)) { append(why) }
                }
            },
            color = c.text, fontSize = 14.sp, lineHeight = 19.sp, modifier = if (compact) Modifier.testTag(FlowTags.WHY) else Modifier
        )
        if (chips.isNotEmpty()) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // the chips wrap as text: every input that changes the dose, measured against neutral values
            Text(chips.joinToString("  ·  "), color = c.amber, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag(FlowTags.CONFIRM_CHIPS))
        }
        if (!compact) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    append(lineB)
                    append(" · ")
                    withStyle(SpanStyle(color = c.blue, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)) { append(why) }
                },
                color = c.text2, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f).testTag(FlowTags.WHY)
            )
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = c.blue, modifier = Modifier.size(20.dp))
        }
    }
}

private val NUMBER_IN_TEXT = Regex("[−+-]?\\d+([.,]\\d+)?")

/** Line A as the spec draws it: the numbers semibold, the words regular (it also keeps the line short) */
internal fun numbersStrong(text: String) = buildAnnotatedString {
    var at = 0
    NUMBER_IN_TEXT.findAll(text).forEach { m ->
        append(text.substring(at, m.range.first))
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(m.value) }
        at = m.range.last + 1
    }
    append(text.substring(at))
}

@Composable
private fun partWord(k: InsulinFlowModel.PartKind): String = stringResource(
    when (k) {
        InsulinFlowModel.PartKind.CARBS      -> R.string.kusi_ins_part_carbs
        InsulinFlowModel.PartKind.GLUCOSE    -> R.string.kusi_ins_part_glucose
        InsulinFlowModel.PartKind.TREND      -> R.string.kusi_ins_part_trend
        InsulinFlowModel.PartKind.COB        -> R.string.kusi_ins_part_cob
        InsulinFlowModel.PartKind.ACTIVE     -> R.string.kusi_ins_part_active
        InsulinFlowModel.PartKind.CORRECTION -> R.string.kusi_ins_part_correction
    }
)

@Composable
internal fun chipText(chip: InsulinFlowModel.Chip): String = when (chip) {
    is InsulinFlowModel.Chip.Percentage -> stringResource(R.string.kusi_ins_chip_percent, chip.percent)
    InsulinFlowModel.Chip.TempTarget    -> stringResource(R.string.kusi_ins_chip_tt)
    InsulinFlowModel.Chip.Fingerstick   -> stringResource(R.string.kusi_ins_chip_fingerstick)
    InsulinFlowModel.Chip.WithoutGlucose -> stringResource(R.string.kusi_ins_chip_no_bg)
    InsulinFlowModel.Chip.CobCounted    -> stringResource(R.string.kusi_ins_chip_cob)
    InsulinFlowModel.Chip.TrendCounted  -> stringResource(R.string.kusi_ins_chip_trend)
    InsulinFlowModel.Chip.IobNotCounted -> stringResource(R.string.kusi_ins_chip_no_iob)
    is InsulinFlowModel.Chip.Correction -> stringResource(R.string.kusi_ins_chip_correction, signed(chip.insulin))
    is InsulinFlowModel.Chip.CarbTime   -> stringResource(R.string.kusi_ins_chip_carb_time, chip.minutes)
    is InsulinFlowModel.Chip.CarbType   -> stringResource(if (chip.type == CarbsType.CAKE) R.string.kusi_ins_carb_type_slow else R.string.kusi_ins_carb_type_very_slow)
    InsulinFlowModel.Chip.OtherProfile  -> stringResource(R.string.kusi_ins_chip_profile)
}

@Composable
private fun notCountedWord(n: InsulinFlowModel.NotCounted, wiz: WizardDialogUiState): String = when (n) {
    InsulinFlowModel.NotCounted.TREND -> stringResource(R.string.kusi_ins_nc_trend)
    InsulinFlowModel.NotCounted.COB   -> stringResource(R.string.kusi_ins_nc_cob, wiz.currentCOB.toInt())
    InsulinFlowModel.NotCounted.TT    -> stringResource(R.string.kusi_ins_nc_tt)
}

@Composable
private fun PrimaryButton(p: InsulinFlowModel.Primary, controller: InsulinFlowController, modifier: Modifier) {
    val text = when (p) {
        InsulinFlowModel.Primary.NotReady         -> stringResource(R.string.kusi_ins_getting_ready)
        InsulinFlowModel.Primary.Checking         -> stringResource(R.string.kusi_ins_checking)
        InsulinFlowModel.Primary.WaitingSmb       -> stringResource(R.string.kusi_ins_waiting_smb)
        InsulinFlowModel.Primary.PodCannotGive    -> ""
        InsulinFlowModel.Primary.FingerstickFirst -> stringResource(R.string.kusi_ins_fs_button)
        is InsulinFlowModel.Primary.FingerstickRefused -> stringResource(R.string.kusi_ins_fs_button)
        is InsulinFlowModel.Primary.UseFingerstick -> stringResource(R.string.kusi_ins_fs_use, fingerstickWithUnit(controller.fingerstickText.value, controller.home.mmol))
        is InsulinFlowModel.Primary.CarbsAboveMax -> stringResource(R.string.kusi_ins_above_max_carbs, p.typed, p.max)
        // two lines as in the spec ("No insulin needed now" / "without carbs"), not a dot at a line end
        InsulinFlowModel.Primary.NoneNeeded       -> stringResource(R.string.kusi_ins_none_needed).replace(" · ", "\n")
        is InsulinFlowModel.Primary.ReviewCorrection -> stringResource(R.string.kusi_ins_review_correction, units(p.insulin))
        is InsulinFlowModel.Primary.Review        -> stringResource(R.string.kusi_ins_review, units(p.insulin))
        is InsulinFlowModel.Primary.ReviewCarbsOnly -> stringResource(R.string.kusi_ins_review_carbs_only, p.carbs)
    }
    if (p is InsulinFlowModel.Primary.UseFingerstick) {
        // F1: hands the field's value to the calculator (a tap on Carbs does the same); Review comes after
        FlowButton(
            text, FlowButtonStyle.PRIMARY, { controller.useFingerstick() }, modifier, tag = FlowTags.FS_USE,
            a11y = stringResource(R.string.kusi_ins_fs_use_a11y, fingerstickWithUnit(controller.fingerstickText.value, controller.home.mmol))
        )
        return
    }
    val enabled = with(InsulinFlowModel) { p.enabled }
    FlowButton(
        text, if (enabled) FlowButtonStyle.PRIMARY else FlowButtonStyle.DISABLED, if (enabled) ({ controller.review() }) else null, modifier,
        tag = if (p == InsulinFlowModel.Primary.Checking) FlowTags.CHECKING else FlowTags.PRIMARY,
        a11y = if (enabled) stringResource(R.string.kusi_ins_review_a11y, text) else null
    )
}

/** "8,4 mmol/L": the typed fingerstick as the field shows it, with its unit */
@Composable
private fun fingerstickWithUnit(text: String, mmol: Boolean): String =
    text + NBSP + stringResource(if (mmol) R.string.kusi_ins_unit_mmol else R.string.kusi_ins_unit_mgdl)

/** The fingerstick the low warning names: the one in the calculator, else a typed one that passed its checks (S1-F) */
@Composable
internal fun flowFingerstickMgdl(state: CalmHomeState, controller: InsulinFlowController, wiz: WizardDialogUiState, fs: FingerstickRules.Result?): Double? = when {
    controller.glucoseSource() == app.aaps.kusi.calmhome.model.insulin.GlucoseSource.FINGERSTICK ->
        FingerstickRules.toMgdl(wiz.bg, state.flow.mmol)
    controller.needsFingerstickNow() && fs is FingerstickRules.Result.Ok -> fs.mgdl
    else                                                                   -> null
}

/**
 * Which second line the low warning has: SHEET (the calculator counts it), SHEET_NO_GLUCOSE (the calculator runs without
 * glucose: nothing counts it, N1), FIXED (this amount does not count it), COUNTED (the prepared glucose was low), BEFORE
 * (the prepared glucose was from before the low, M2)
 */
internal enum class FlowLowBody { SHEET, SHEET_NO_GLUCOSE, FIXED, COUNTED, BEFORE }

/**
 * Owner, 30 Nov 2026: the red low line (never a lock). The Insulin menu's rule and words (Calm home 1610: LOW, URGENT LOW,
 * fresh or the last reading) or the fingerstick's, then what to do and whether the amount counts the low
 */
@Composable
internal fun FlowLowWarning(
    state: CalmHomeState, fingerstickMgdl: Double?, body: FlowLowBody, beforeMgdl: Double? = null,
    // KUSI calm wizard B (render-only, CALM_WIZARD_SPEC.md §23.29 F8), additive: a last line that names what a tap on the card does; null = today's card
    action: String? = null, onAction: (() -> Unit)? = null
) {
    val source = app.aaps.kusi.calmhome.model.insulin.FlowLowWarning.source(state.hero.range, fingerstickMgdl) ?: return
    val f = LocalCalmFormat.current
    val title = when (source) {
        app.aaps.kusi.calmhome.model.insulin.FlowLowWarning.Source.FINGERSTICK ->
            stringResource(R.string.kusi_ins_low_fs_title, f.glucose(fingerstickMgdl ?: 0.0, state.flow.mmol))

        app.aaps.kusi.calmhome.model.insulin.FlowLowWarning.Source.SENSOR      -> {
            val hero = state.hero
            val value = hero.glucoseMgdl?.let { f.glucose(it, hero.mmol) } ?: "–"
            val fresh = hero.kind != app.aaps.kusi.calmhome.model.HeroKind.STALE && hero.kind != app.aaps.kusi.calmhome.model.HeroKind.NO_DATA
            val trend = if (fresh && !hero.arrowGrey) app.aaps.kusi.calmhome.ui.spokenTrend(hero.arrow) else null
            val urgent = hero.range == app.aaps.kusi.calmhome.model.GlucoseRange.URGENT_LOW
            when {
                !fresh                  -> state.meta.lastReadingAt?.let { stringResource(R.string.kusi_calm_insulin_last_low_title, value, f.time(it)) }
                    ?: stringResource(R.string.kusi_calm_insulin_low_title, value)
                urgent && trend != null -> stringResource(R.string.kusi_calm_insulin_very_low_title_trend, value, trend)
                urgent                  -> stringResource(R.string.kusi_calm_insulin_very_low_title, value)
                trend != null           -> stringResource(R.string.kusi_calm_insulin_low_title_trend, value, trend)
                else                    -> stringResource(R.string.kusi_calm_insulin_low_title, value)
            }
        }
    }
    LowWarningCard(
        f.keepUnits(title),
        when (body) {
            FlowLowBody.SHEET            -> stringResource(R.string.kusi_ins_low_sheet_body)
            FlowLowBody.SHEET_NO_GLUCOSE -> stringResource(R.string.kusi_ins_low_sheet_no_bg_body)
            FlowLowBody.FIXED            -> stringResource(R.string.kusi_ins_low_fixed_body)
            FlowLowBody.COUNTED          -> stringResource(R.string.kusi_ins_low_counted_body)
            FlowLowBody.BEFORE           -> f.keepUnits(stringResource(R.string.kusi_ins_low_before_body, beforeMgdl?.let { f.glucose(it, state.flow.mmol) } ?: "–"))
        },
        action = action, onAction = onAction
    )
}

/**
 * One row of five cells, icon above label as the mocks draw it: [0,5][1,0][Own amount][Pen dose (dashed)][Carbs only]
 * (owner decision Q2, plan D5). One row instead of two keeps Pen dose and Carbs only above the fold at the S24's heights.
 *
 * Build panel §15: while the pills are off, their two cells are one cell that says why ("Quick amounts off: glucose is
 * falling fast"), so the reason is never a line under the row that fades under the "more below" chevron (DE 1,3 on
 * 745 dp). That cell takes the row's height from the other cells and fits its words into it: offered or off, the row is
 * as tall, so nothing next to it moves when the state changes.
 */
// they read the controller's live checks (quick pills, primary, busy): never skipped while the flow recomposes
@NonSkippableComposable
@Composable
private fun QuickRow(controller: InsulinFlowController, onCarbs: (() -> Unit)?, anyAmountAllowed: Boolean, compact: Boolean, tight: Boolean, patchPump: Boolean) {
    val c = LocalCalmColors.current
    val q = controller.quickState()
    // the other cells set the row's height; without them the off cell sets its own
    val others = anyAmountAllowed || onCarbs != null
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).testTag(FlowTags.QUICK_ROW), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val cell = Modifier.fillMaxHeight()
        when (q) {
            is QuickAmountRules.State.Offered  -> q.pills.forEach { p ->
                QuietCell(
                    pillUnits(p.amount), Icons.Filled.InvertColors, c.blue,
                    onClick = if (p.aboveMax) null else ({ controller.quick(p) }),
                    tag = FlowTags.QUICK_PREFIX + p.nominal, strong = true,
                    a11y = stringResource(R.string.kusi_ins_quick_a11y, units(p.amount)), modifier = cell, small = compact
                )
            }

            is QuickAmountRules.State.Disabled -> QuickOffCell(
                quickOffShort(q.off, patchPump), stringResource(R.string.kusi_ins_quick_off, quickOffText(q.off)), others
            )

            QuickAmountRules.State.Hidden      -> Unit
        }
        if (anyAmountAllowed) {
            QuietCell(stringResource(R.string.kusi_ins_own), Icons.Filled.InvertColors.takeUnless { tight }, c.blue, onClick = { controller.openOwn() }, tag = FlowTags.OWN, lines = 2, modifier = cell, small = compact)
            QuietCell(stringResource(R.string.kusi_ins_pen), Icons.Filled.Edit.takeUnless { tight }, c.text, onClick = { controller.openPen() }, tag = FlowTags.PEN, dashed = true, lines = 2, modifier = cell, small = compact)
        }
        onCarbs?.let { QuietCell(stringResource(R.string.kusi_ins_carbs_only), Icons.Filled.Restaurant.takeUnless { tight }, c.text2, onClick = it, tag = FlowTags.CARBS_ONLY, lines = 2, modifier = cell, small = compact) }
    }
    // no hint while they are on: the confirm says "fixed amount, no calculator" before anything is given, TalkBack reads it
    // on the pill
}

/**
 * The two pills' place while they are off: "Quick amounts off" and the reason in two or three words ([short]); TalkBack
 * reads the whole sentence ([full], the line that used to sit under the row). [others]: the other cells set the row's
 * height and this cell reports none, so it never makes the row taller; its words shrink to fit
 */
@Composable
private fun RowScope.QuickOffCell(short: String, full: String, others: Boolean) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(16.dp)
    val center = TextAlign.Center
    Column(
        Modifier
            .weight(2f)
            .then(if (others) Modifier.noIntrinsicHeight().fillMaxHeight() else Modifier.heightIn(min = 48.dp))
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.hair, shape)
            .semantics(mergeDescendants = true) { contentDescription = full }
            .testTag(FlowTags.QUICK_OFF)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FitText(stringResource(R.string.kusi_ins_quick_off_cell), c.text2, 12.sp, minSize = 7.sp, fontWeight = FontWeight.Medium, textAlign = center)
        FitText(short, c.text, 14.sp, minSize = 8.sp, maxLines = 2, textAlign = center)
    }
}

/** A cell that takes the height it is given and asks for none (the row's other cells decide it) */
private fun Modifier.noIntrinsicHeight(): Modifier = this.then(NoIntrinsicHeight)

private object NoIntrinsicHeight : LayoutModifier {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val p = measurable.measure(constraints)
        return layout(p.width, p.height) { p.place(0, 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int = 0
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int = 0
}

/** A pill above the max bolus says so in amber (under the keypad, where it was: it can come and go) */
@Composable
private fun QuickAboveMaxLine(controller: InsulinFlowController) {
    val c = LocalCalmColors.current
    val q = controller.quickState()
    (q as? QuickAmountRules.State.Offered)?.pills?.firstOrNull { it.aboveMax }?.let {
        Text(
            stringResource(R.string.kusi_ins_above_max_bolus, units(it.amount), units(controller.maxBolusEffective())), color = c.amber, fontSize = 13.sp,
            lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp).testTag(FlowTags.QUICK_ABOVE_MAX)
        )
    }
}

/** S2: only BolusWizard's own fields, in words */
@Composable
private fun WhyPanel(wiz: WizardDialogUiState, onAdjust: () -> Unit, onCalculator: (() -> Unit)?, onKeypad: () -> Unit) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(stringResource(R.string.kusi_ins_why_title, units(wiz.insulinAfterConstraints)), color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(6.dp))
        @Composable
        fun WhyRow(label: String, amount: Double?) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(label, color = c.text2, fontSize = 15.sp, modifier = Modifier.weight(1f))
                amount?.let { Text(signed(it), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        if (wiz.carbs > 0) WhyRow(stringResource(R.string.kusi_ins_why_carbs, wiz.carbs, f.number(wiz.ic, if (wiz.ic % 1.0 == 0.0) 0 else 1)), wiz.insulinFromCarbs)
        if (wiz.useBg) WhyRow(stringResource(R.string.kusi_ins_why_glucose, f.number(wiz.isf, 1)), wiz.insulinFromBG)
        if (wiz.useTrend) WhyRow(stringResource(R.string.kusi_ins_why_trend), wiz.insulinFromTrend)
        if (wiz.useCOB) WhyRow(stringResource(R.string.kusi_ins_why_cob, wiz.currentCOB.toInt()), wiz.insulinFromCOB)
        // AAPS's active insulin in the label, what the calculator does with it (−) as the amount (build 1613, F-1)
        // (a negative basal IOB, a low temp, with the real minus of every amount: "Basal −0,45 IE")
        InsulinFlowModel.whyActive(wiz)?.let { a -> WhyRow(stringResource(R.string.kusi_ins_why_active, minusUnits(a.bolus), minusUnits(a.basal)), a.part) }
        if (abs(wiz.insulinFromCorrection) >= 0.005) WhyRow(stringResource(R.string.kusi_ins_why_correction), wiz.insulinFromCorrection)
        if (wiz.percentage != 100) WhyRow(stringResource(R.string.kusi_ins_why_percent, wiz.percentage), null)
        WhyRow(stringResource(R.string.kusi_ins_why_total, units(wiz.totalInsulin), units(wiz.insulinAfterConstraints)), null)
        Text(stringResource(R.string.kusi_ins_why_isf), color = c.text2, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowButton(stringResource(R.string.kusi_ins_adjust), FlowButtonStyle.QUIET, onAdjust, Modifier.weight(1f), tag = FlowTags.ADJUST, height = 48.dp)
            onCalculator?.let { FlowButton(stringResource(R.string.kusi_ins_full_calculator), FlowButtonStyle.QUIET, it, Modifier.weight(1f), tag = FlowTags.FULL_CALC, height = 48.dp) }
        }
        Spacer(Modifier.height(6.dp))
        QuietLink(stringResource(R.string.kusi_ins_back_to_keypad), "calm_ins_back_keypad", onClick = onKeypad)
    }
}

/**
 * S3: the rare inputs, one sheet away; ± only here; the stock defaults stay (nothing new is chosen for the owner).
 *
 * KUSI: calm wizard (build 1614, dosing review R10-1), additive: [enabled] false draws every input disabled and makes its
 * handler do nothing (the calm sheet passes `sheetOpen`: inert before the calculator's init, while AAPS checks a prepare
 * and after close, as the bar and the tabs). "Fertig" stays a way back. 1613's S3 keeps the default (unchanged).
 */
@Composable
internal fun AdjustPanel(controller: InsulinFlowController, wiz: WizardDialogUiState, onDone: () -> Unit, enabled: Boolean = true) {
    val c = LocalCalmColors.current
    // the inputs act only while enabled (a disabled control also ignores a tap that was already on its way)
    val on: (() -> Unit) -> (() -> Unit)? = { f -> if (enabled) f else null }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(stringResource(R.string.kusi_ins_adjust_title), color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        SwitchRow(stringResource(R.string.kusi_ins_adjust_trend), wiz.useTrend, enabled) { controller.wizard.toggleTrend(it) }
        SwitchRow(stringResource(R.string.kusi_ins_adjust_cob, wiz.currentCOB.toInt()), wiz.useCOB, enabled) { controller.wizard.toggleCOB(it) }
        if (wiz.hasTempTarget) SwitchRow(stringResource(R.string.kusi_ins_adjust_tt), wiz.useTT, enabled) { controller.wizard.toggleTT(it) }
        StepRow(
            stringResource(R.string.kusi_ins_adjust_percent, wiz.percentage),
            onMinus = on { controller.wizard.updatePercentage((wiz.percentage - 10).coerceAtLeast(10)) },
            onPlus = on { controller.wizard.updatePercentage((wiz.percentage + 10).coerceAtMost(200)) }
        )
        StepRow(
            stringResource(R.string.kusi_ins_adjust_correction, signed(wiz.directCorrection)),
            onMinus = on { controller.wizard.updateDirectCorrection(wiz.directCorrection - wiz.bolusStep.coerceAtLeast(0.05)) },
            onPlus = on { controller.wizard.updateDirectCorrection(wiz.directCorrection + wiz.bolusStep.coerceAtLeast(0.05)) }
        )
        StepRow(
            if (wiz.carbTime == 0) stringResource(R.string.kusi_ins_adjust_eat_now) else stringResource(R.string.kusi_ins_adjust_eat_in, wiz.carbTime),
            onMinus = on { controller.wizard.updateCarbTime(wiz.carbTime - 5) }, onPlus = on { controller.wizard.updateCarbTime(wiz.carbTime + 5) }
        )
        if (wiz.carbTime > 0) SwitchRow(stringResource(R.string.kusi_ins_adjust_alarm), wiz.alarmChecked, enabled) { controller.wizard.toggleAlarm(it) }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(CarbsType.BREAD to R.string.kusi_ins_carb_type_normal, CarbsType.CAKE to R.string.kusi_ins_carb_type_slow, CarbsType.PIZZA to R.string.kusi_ins_carb_type_very_slow).forEach { (t, label) ->
                val sel = wiz.carbsType == t
                QuietCell(
                    (if (sel) "✓ " else "") + stringResource(label), null, c.text, onClick = on { controller.wizard.updateCarbsType(t) }, tag = "calm_ins_carb_type_${t.name}", strong = sel
                )
            }
        }
        Text(stringResource(R.string.kusi_ins_carb_type_note), color = c.text2, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        FlowButton(stringResource(R.string.kusi_ins_adjust_done), FlowButtonStyle.QUIET, onDone, Modifier.fillMaxWidth(), tag = "calm_ins_adjust_done", height = 48.dp)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = LocalCalmColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (enabled) c.text else c.text3, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(stringResource(if (checked) R.string.kusi_ins_on else R.string.kusi_ins_off), color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
        FlowSwitch(checked, enabled) { if (enabled) onChange(it) }
    }
}

/** A switch in Calm's palette: Off reads as off in every theme (a quiet track), On is blue (Material's pale Off track read as On) */
@Composable
internal fun FlowSwitch(checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = LocalCalmColors.current
    Switch(
        checked = checked, onCheckedChange = onChange, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = c.blue, checkedThumbColor = FlowColors.onBlue(c), checkedBorderColor = c.blue,
            uncheckedTrackColor = c.surface2, uncheckedThumbColor = c.text3, uncheckedBorderColor = c.hair2
        )
    )
}

/** KUSI: calm wizard (R10-1): a null handler draws the step disabled (dashed, no tap) */
@Composable
private fun StepRow(label: String, onMinus: (() -> Unit)?, onPlus: (() -> Unit)?) {
    val c = LocalCalmColors.current
    val style = { f: (() -> Unit)? -> if (f != null) FlowButtonStyle.QUIET else FlowButtonStyle.DISABLED }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (onMinus != null || onPlus != null) c.text else c.text3, fontSize = 15.sp, modifier = Modifier.weight(1f))
        FlowButton("−", style(onMinus), onMinus, Modifier.width(56.dp), tag = "calm_ins_minus", height = 44.dp, a11y = stringResource(R.string.kusi_ins_minus, label))
        Spacer(Modifier.width(8.dp))
        FlowButton("+", style(onPlus), onPlus, Modifier.width(56.dp), tag = "calm_ins_plus", height = 44.dp, a11y = stringResource(R.string.kusi_ins_plus, label))
    }
}

// ---------------------------------------------------------------- S4 Own amount

// they read the controller's live checks (quick pills, primary, busy): never skipped while the flow recomposes
@NonSkippableComposable
@Composable
internal fun ColumnScope.OwnScreen(
    state: CalmHomeState,
    controller: InsulinFlowController,
    screen: FlowScreen.Own,
    wiz: WizardDialogUiState,
    ownText: String,
    eatingSoon: Boolean,
    ttAllowed: Boolean,
    onBack: () -> Unit
) {
    val c = LocalCalmColors.current
    val max = controller.maxBolusEffective()
    val above = controller.ownAboveMax()
    val floored = controller.ownFloored()
    val enabled = controller.ownReviewEnabled()
    FlowBody(
        header = { FlowHeader(stringResource(R.string.kusi_ins_own), stringResource(R.string.kusi_calm_sheet_nothing_given), Icons.Filled.InvertColors, c.blue) },
        footer = {
            DockRow {
                FlowButton(stringResource(R.string.kusi_ins_back), FlowButtonStyle.QUIET, onBack, Modifier.widthIn(min = 112.dp), tag = FlowTags.CANCEL)
                val label = when {
                    controller.busy -> stringResource(R.string.kusi_ins_checking)
                    floored != null && floored > 0.0 && !above -> stringResource(R.string.kusi_ins_review, units(floored))
                    above -> stringResource(R.string.kusi_ins_above_max_bolus, units(controller.ownAmount() ?: 0.0), units(max))
                    !wiz.initialized -> stringResource(R.string.kusi_ins_getting_ready)
                    else -> stringResource(R.string.kusi_ins_review_empty)
                }
                FlowButton(label, if (enabled) FlowButtonStyle.PRIMARY else FlowButtonStyle.DISABLED, if (enabled) ({ controller.reviewOwn() }) else null, Modifier.weight(1f), tag = if (controller.busy) FlowTags.CHECKING else FlowTags.PRIMARY)
            }
        }
    ) {
        FlowLowWarning(state, null, FlowLowBody.FIXED)
        screen.notice?.let { NoticeCard(noticeText(it), amber = it !is FlowNotice.Refused) }
        FlowStrip(state)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            FieldCell(
                label = stringResource(R.string.kusi_ins_own_field), value = ownText.ifEmpty { "0" }, placeholder = ownText.isEmpty(), unit = unitWord(),
                sub = when {
                    above                                                         -> stringResource(R.string.kusi_ins_above_max_bolus, units(controller.ownAmount() ?: 0.0), units(max))
                    floored != null && abs(floored - (controller.ownAmount() ?: 0.0)) > 0.0005 -> stringResource(R.string.kusi_ins_own_floored, units(floored))
                    else                                                          -> stringResource(R.string.kusi_ins_own_cap, units(max))
                },
                focused = true, tag = FlowTags.OWN_FIELD, onClick = null, subAmber = above, struck = above
            )
        }
        Text(stringResource(R.string.kusi_ins_own_note), color = c.text2, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 8.dp))
        if (ttAllowed) {
            val tt = remember { runCatching { controller.eatingSoonPreset() }.getOrNull() }
            tt?.let { p ->
                val f = LocalCalmFormat.current
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, c.hair2, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp)
                        .testTag(FlowTags.OWN_TT),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.kusi_ins_own_tt, f.glucose(p.targetMgdl, state.flow.mmol), stringResource(if (state.flow.mmol) R.string.kusi_ins_unit_mmol else R.string.kusi_ins_unit_mgdl), p.durationMinutes),
                        color = c.text, fontSize = 14.sp, modifier = Modifier.weight(1f)
                    )
                    Text(stringResource(if (eatingSoon) R.string.kusi_ins_on else R.string.kusi_ins_off), color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
                    FlowSwitch(eatingSoon) { controller.setOwnEatingSoon(it) }
                }
            }
        }
        CalmKeypad(separator = true, onKey = controller::keyOwn)
        Spacer(Modifier.height(6.dp))
    }
}

// ---------------------------------------------------------------- S5 Pen dose

// they read the controller's live checks (quick pills, primary, busy): never skipped while the flow recomposes
@NonSkippableComposable
@Composable
internal fun ColumnScope.PenScreen(
    state: CalmHomeState,
    controller: InsulinFlowController,
    screen: FlowScreen.Pen,
    penText: String,
    offset: Int,
    other: Boolean,
    insulins: Pair<List<PenInsulin>, Int>?,
    index: Int?,
    onBack: () -> Unit
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val check = controller.penCheck()
    val enabled = controller.penReviewEnabled()
    val amount = KeypadRules.parse(penText)
    FlowBody(
        header = {
            FlowHeader(stringResource(R.string.kusi_ins_pen_title), stringResource(R.string.kusi_ins_nothing_recorded), Icons.Filled.Edit, c.text)
        },
        footer = {
            DockRow {
                FlowButton(stringResource(R.string.kusi_ins_back), FlowButtonStyle.QUIET, onBack, Modifier.widthIn(min = 112.dp), tag = FlowTags.CANCEL)
                val label = when {
                    controller.busy                          -> stringResource(R.string.kusi_ins_checking)
                    check is PenAmountRule.Result.AboveHardLimit -> stringResource(R.string.kusi_ins_pen_refused_short)
                    amount != null && amount > 0.0           -> stringResource(R.string.kusi_ins_pen_review, units(amount))
                    else                                     -> stringResource(R.string.kusi_ins_review_empty)
                }
                FlowButton(label, if (enabled) FlowButtonStyle.PEN else FlowButtonStyle.DISABLED, if (enabled) ({ controller.reviewPen() }) else null, Modifier.weight(1f), tag = if (controller.busy) FlowTags.CHECKING else FlowTags.PRIMARY)
            }
        }
    ) {
        PenBand()
        screen.notice?.let { NoticeCard(noticeText(it), amber = it !is FlowNotice.Refused) }
        Row(Modifier.fillMaxWidth()) {
            FieldCell(
                label = stringResource(R.string.kusi_ins_pen_how_much), value = penText.ifEmpty { "0" }, placeholder = penText.isEmpty(), unit = unitWord(),
                sub = stringResource(R.string.kusi_ins_pen_cap, units(PenAmountRule.effectiveMax(controller.backendMaxBolus(), controller.backendHardLimit())), units(controller.backendHardLimit())),
                focused = true, tag = FlowTags.PEN_FIELD, onClick = null, pen = true,
                subAmber = check is PenAmountRule.Result.AboveHardLimit, struck = check is PenAmountRule.Result.AboveHardLimit
            )
        }
        when (check) {
            // build panel §15: the keypad's ⌫ is under the fold here (the card pushes the keypad down; at DE 1,3 on 745 dp
            // the whole keypad), so the card carries it: one tap deletes the last digit, exactly the ⌫ key
            is PenAmountRule.Result.AboveMax       -> NoticeCard(stringResource(R.string.kusi_ins_pen_above_max, units(check.max)), amber = true, tag = FlowTags.PEN_ABOVE_MAX, action = {
                QuietLink(
                    stringResource(R.string.kusi_ins_pen_delete_digit), FlowTags.PEN_DELETE, icon = Icons.AutoMirrored.Filled.Backspace,
                    clickLabel = stringResource(R.string.kusi_ins_key_back)
                ) { controller.keyPen(KeypadRules.Key.Back) }
            })
            is PenAmountRule.Result.AboveHardLimit -> NoticeCard(stringResource(R.string.kusi_ins_pen_above_hard, units(amount ?: 0.0), units(check.hard)), amber = true, tag = FlowTags.PEN_ABOVE_HARD)
            else                                   -> Unit
        }
        Spacer(Modifier.height(8.dp))
        // Which insulin? (the stock list; default the running one)
        val list = insulins?.first.orEmpty()
        val current = list.firstOrNull { it.index == index }?.label ?: list.firstOrNull()?.label ?: "–"
        // a tap takes the next insulin of AAPS's list (a swap icon and a click label say so, not a navigation chevron)
        QuietLink(
            stringResource(R.string.kusi_ins_pen_which, current), FlowTags.PEN_WHICH, icon = Icons.Filled.SwapHoriz,
            clickLabel = stringResource(R.string.kusi_ins_pen_which_next)
        ) { controller.nextPenInsulin() }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.kusi_ins_pen_when), color = c.text2, fontSize = 14.sp)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to R.string.kusi_ins_pen_now, 15 to R.string.kusi_ins_pen_15, 30 to R.string.kusi_ins_pen_30).forEach { (m, label) ->
                val sel = !other && offset == m
                QuietCell((if (sel) "✓ " else "") + stringResource(label), null, c.text, onClick = { controller.setPenWhen(m, other = false) }, tag = FlowTags.PEN_WHEN_PREFIX + m, strong = sel)
            }
            QuietCell((if (other) "✓ " else "") + stringResource(R.string.kusi_ins_pen_other), null, c.text, onClick = { controller.setPenWhen(offset, other = true) }, tag = FlowTags.PEN_WHEN_PREFIX + "other", strong = other)
        }
        if (other) StepRow(
            stringResource(R.string.kusi_ins_pen_ago, offset),
            onMinus = { controller.setPenWhen(offset - 5, other = true) },
            onPlus = { controller.setPenWhen(offset + 5, other = true) }
        )
        // so the same dose is not recorded twice
        val last = state.facts.lastBolus
        Text(
            if (last != null) stringResource(R.string.kusi_ins_pen_facts, units(state.facts.iob), units(last.amount), agoText(last.at, state.now))
            else stringResource(R.string.kusi_ins_pen_facts_none, units(state.facts.iob)),
            color = c.text2, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp)
        )
        CalmKeypad(separator = true, onKey = controller::keyPen)
        Spacer(Modifier.height(6.dp))
    }
}

/** The pen's band: hatched, dashed border, crossed drop: "The pod gives nothing." (never colour alone) */
@Composable
internal fun PenBand(short: Boolean = false) {
    val c = LocalCalmColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .hatched(FlowColors.penHatch(c))
            .dashedBorder(FlowColors.penDash(c), 14.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.InvertColorsOff, contentDescription = null, tint = c.text2, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = c.text)) { append(stringResource(R.string.kusi_ins_pen_band_strong)) }
                append(" ")
                // the pen confirm: the short line (the band's full sentence was on S5, the purpose line said it again)
                append(stringResource(if (short) R.string.kusi_ins_pen_band_short else R.string.kusi_ins_pen_band))
            },
            color = c.text2, fontSize = 13.5.sp, lineHeight = 18.sp
        )
    }
}
