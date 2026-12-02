package app.aaps.kusi.calmhome.ui.wizard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel
import app.aaps.kusi.calmhome.model.insulin.KeypadRules
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.calmhome.model.wizard.SheetBEntry
import app.aaps.kusi.calmhome.model.wizard.SheetBPage
import app.aaps.kusi.calmhome.model.wizard.ValueBar
import app.aaps.kusi.calmhome.model.wizard.WizardChips
import app.aaps.kusi.calmhome.model.wizard.WizardHandOff
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.model.wizard.WizardScale
import app.aaps.kusi.calmhome.ui.FitText
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.insulin.CalmKeypad
import app.aaps.kusi.calmhome.ui.insulin.DockRow
import app.aaps.kusi.calmhome.ui.insulin.FieldCell
import app.aaps.kusi.calmhome.ui.insulin.FlowBody
import app.aaps.kusi.calmhome.ui.insulin.FlowButton
import app.aaps.kusi.calmhome.ui.insulin.FlowButtonStyle
import app.aaps.kusi.calmhome.ui.insulin.FlowEdge
import app.aaps.kusi.calmhome.ui.insulin.FlowFrame
import app.aaps.kusi.calmhome.ui.insulin.FlowHeader
import app.aaps.kusi.calmhome.ui.insulin.FlowLowBody
import app.aaps.kusi.calmhome.ui.insulin.FlowLowWarning
import app.aaps.kusi.calmhome.ui.insulin.unitWord
import app.aaps.kusi.calmhome.ui.insulin.units
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState

/*
 * KUSI: calm wizard, RENDER-ONLY PROTOTYPE (docs/kusi/insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md).
 *
 * The calm entry front for the Calm home Insulin sheet: the user enters either carbs or insulin with chips and a value
 * bar instead of a keypad; everything else the stock wizard shows is a quiet line or the Details peek. Only the render
 * test draws it. Nothing in the live flow (InsulinFlow, the controller, the backend) calls it, so build 1611 behaves
 * exactly as before. When it is built for real (§17) it hands every value to today's paths unchanged
 * ([WizardHandOff]): the calculator for carbs, the quick or own amount for insulin, then the same prepare, S6 confirm,
 * lockout and hold.
 */

/** The three designs the owner chooses from (§0, §21) */
internal enum class CalmWizardVariant {
    /** A, the winner: "Zwei Schritte, eine Reihe": S0 asks carbs or insulin, step 2 has the chips and the value bar */
    STEPS,

    /** B calm (§23): one sheet with two underline tabs (no S0), one number, the bare value bar, one button; tap opens carbs */
    ONE_SHEET,

    /** C: A's two steps with the tape ("Band", the modern ruler) in place of the bar */
    BAND
}

/** What one frame shows (the renders set it; a real build would derive it from the controller) */
internal data class CalmWizardView(
    val variant: CalmWizardVariant = CalmWizardVariant.STEPS,
    /** null = S0 (A and C); B always shows a mode, carbs when null */
    val mode: WizardMode? = null,
    /** the value on the mode's scale (grams, or bolus steps) */
    val index: Int = 0,
    /** a finger is on the bar */
    val editing: Boolean = false,
    /** the value has been still [app.aaps.kusi.calmhome.model.wizard.ValueBarRules.SETTLE_MS] with the finger up */
    val settled: Boolean = true,
    /** the Details peek is open in place of the control */
    val details: Boolean = false,
    /** "Genau ✎": the Calm keypad is open in place of the control, with this text */
    val exactText: String? = null,
    /** B calm (§23): the page of the sheet (Mehr, So rechnet AAPS and Genau are full-height pages) */
    val page: SheetBPage = SheetBPage.MAIN,
    /** B calm: how the sheet was opened (tap = carbs, long press = insulin) */
    val entry: SheetBEntry = SheetBEntry.TAP,
    /** B calm: where Calm home's hero ends and the capsule ends, in dp from the top (the render measures them) */
    val heroBottom: Float? = null,
    val capsuleBottom: Float? = null,
    /** B calm: where Calm home's next block under the hero starts (the curve), in dp; the sheet never leaves a sliver of it */
    val belowHeroTop: Float? = null,
    /**
     * B calm: where Calm home's first block under the capsule starts (normally the hero), in dp. A sheet at content height
     * puts its top in the empty band above it and covers the hero whole (§23.29 F6); null = no band, full height
     */
    val heroTop: Float? = null,
    /**
     * B calm: one open sheet (a host gives every open a new one and keeps it while the user works). The sheet's height is
     * kept per session (grow only, §23.5), never per view, so a tab switch, a word or a step never resets it (§23.29 F3)
     */
    val session: Int = 0,
    /** B calm: "Ohne Glukose rechnen" was chosen for an old or missing glucose */
    val withoutGlucose: Boolean = false,
    /**
     * B calm: the time of the glucose the calculator's result used; older than the shown one = pending. null = the
     * reading on screen, in the render prototype only: the wired host must pass the view model's followed reading
     * (§23.29 W2), since the rules treat an unknown reading as pending
     */
    val resultGlucoseAt: Long? = null,
    /**
     * KUSI: calm wizard (build 1615, R11-5): bumped when the code (not the user) set the value (a start value applied or
     * taken back): the dock's and Mehr's role lock then counts the change as not the user's
     */
    val autoSeq: Int = 0,
    /** KUSI: calm wizard (build 1615): the value is the untouched start value from the settings (TalkBack says so) */
    val startShown: Boolean = false
)

/** What a tap would do. The prototype only reports it; nothing is wired */
internal sealed interface WizardAction {
    data class Choose(val mode: WizardMode) : WizardAction
    data object Correction : WizardAction
    data class Chip(val chip: WizardChips.Chip) : WizardAction
    data class Nudge(val direction: Int) : WizardAction
    data object Exact : WizardAction
    data class Key(val key: KeypadRules.Key) : WizardAction
    data object ExactDone : WizardAction
    data object CarbsOnly : WizardAction
    data object Details : WizardAction
    data object CloseDetails : WizardAction
    data object FullCalculator : WizardAction
    data object Pen : WizardAction
    data class Review(val handOff: WizardHandOff) : WizardAction
    data object Back : WizardAction
    data object Cancel : WizardAction

    // B calm (§23)
    /** ✕ (or Back on the main page, or the dimmed home): closes, nothing is given */
    data object Close : WizardAction
    data object OpenMehr : WizardAction
    /** "⌄ Zurück" or Back on a page: to the main page */
    data object BackPage : WizardAction
    /**
     * a start word: sets the value only (choosing never gives). KUSI: calm wizard (code review F2): an insulin word carries
     * its quick nominal, and the wired host takes it only while that word is offered at [index]
     */
    data class QuickWord(val index: Int, val nominal: Double? = null) : WizardAction
    data object Adjust : WizardAction
    data object WithoutGlucose : WizardAction
    data object Fingerstick : WizardAction

    /** KUSI: calm wizard (wired): the bar was dragged to [index]; [touching] = the finger is still on it */
    data class Bar(val index: Int, val touching: Boolean) : WizardAction
}

/**
 * The calm wizard in the flow's own sheet ([FlowFrame]: the slide, the 0,8 s touch lockout, the dimmed home = Back).
 *
 * @param wiz the stock calculator's state for what is on screen: the carbs in carbs mode, 0 g on S0 and in insulin
 *   mode (its answer is then "Rechner jetzt")
 * @param quick today's quick-amount state: the insulin chips are exactly those (X1)
 * @param bar a live bar for the gesture test; null draws [view] as it is
 */
@Composable
internal fun CalmWizardSheet(
    state: CalmHomeState,
    wiz: WizardDialogUiState,
    view: CalmWizardView,
    quick: QuickAmountRules.State,
    onAction: (WizardAction) -> Unit = {},
    bar: ValueBar? = null
) {
    // B calm (§23) has its own frame: the sheet sits under Calm home's hero, not at the flow's fixed top
    if (view.variant == CalmWizardVariant.ONE_SHEET) {
        CalmSheetBFrame(state, wiz, view, quick, onAction, bar)
        return
    }
    FlowFrame(onBack = { onAction(if (view.mode != null) WizardAction.Back else WizardAction.Cancel) }, edge = FlowEdge.NONE) {
        if (view.mode == null) S0Screen(state, wiz, onAction)
        else StepTwo(state, wiz, view, view.mode, quick, onAction, bar)
    }
}

// ---------------------------------------------------------------- S0: one question

@Composable
private fun ColumnScope.S0Screen(state: CalmHomeState, wiz: WizardDialogUiState, onAction: (WizardAction) -> Unit) {
    val c = LocalCalmColors.current
    val compact = LocalDensity.current.fontScale >= 1.15f
    FlowBody(
        header = { FlowHeader(stringResource(R.string.kusi_ins_title), stringResource(R.string.kusi_calm_sheet_nothing_given)) },
        footer = {
            DockRow { FlowButton(stringResource(R.string.kusi_calm_sheet_cancel), FlowButtonStyle.QUIET, { onAction(WizardAction.Cancel) }, Modifier.weight(1f), tag = WizardTags.BACK) }
        }
    ) {
        FlowLowWarning(state, null, FlowLowBody.SHEET)
        NowLine(wiz) { onAction(WizardAction.Correction) }
        Spacer(Modifier.height(if (compact) 10.dp else 14.dp))
        Text(stringResource(R.string.kusi_wiz_question), color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().testTag(WizardTags.S0), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ModeTile(
                Icons.Filled.Restaurant, c.text2, stringResource(R.string.kusi_wiz_tile_carbs), stringResource(R.string.kusi_wiz_tile_carbs_unit),
                stringResource(R.string.kusi_wiz_tile_carbs_sub), c.text, WizardTags.TILE_CARBS
            ) { onAction(WizardAction.Choose(WizardMode.CARBS)) }
            ModeTile(
                Icons.Filled.InvertColors, c.blue, stringResource(R.string.kusi_wiz_tile_insulin), stringResource(R.string.kusi_wiz_tile_insulin_unit, unitWord()),
                stringResource(R.string.kusi_wiz_tile_insulin_sub), c.blue, WizardTags.TILE_INSULIN
            ) { onAction(WizardAction.Choose(WizardMode.INSULIN)) }
        }
        Spacer(Modifier.height(12.dp))
        FactsLine(state)
        HintsLine(wiz)
        Spacer(Modifier.height(12.dp))
        // X10: today's other ways stay one tap away
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietPill(stringResource(R.string.kusi_wiz_pen), Icons.Filled.Edit, WizardTags.PEN, chevron = true) { onAction(WizardAction.Pen) }
            QuietPill(stringResource(R.string.kusi_ins_full_calculator), null, WizardTags.FULL_CALC) { onAction(WizardAction.FullCalculator) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * "AAPS jetzt, ohne KH": the calculator's answer with no carbs, one quiet line. When it is a correction the line is the
 * one-tap way to "Korrektur 1,25 IE prüfen": the calculator with 0 g, never a fixed amount (X2)
 */
@Composable
internal fun NowLine(wiz: WizardDialogUiState, onCorrection: () -> Unit) {
    val c = LocalCalmColors.current
    val answer = InsulinFlowModel.answer(wiz)
    val shape = RoundedCornerShape(16.dp)
    if (wiz.initialized && answer.kind == InsulinFlowModel.AnswerKind.CORRECTION) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(shape)
                .background(c.surface2)
                .border(1.dp, c.hair2, shape)
                .clickable(onClick = onCorrection)
                .semantics(mergeDescendants = true) { role = Role.Button }
                .testTag(WizardTags.CORRECTION)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.kusi_wiz_now_correction, units(answer.insulin)), color = c.text2, fontSize = 14.sp, lineHeight = 18.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.InvertColors, contentDescription = null, tint = c.blue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.kusi_wiz_now_correction_action, units(answer.insulin)), color = c.blue, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.blue, modifier = Modifier.size(22.dp))
        }
    } else {
        Text(
            if (wiz.initialized) stringResource(R.string.kusi_wiz_now_none) else stringResource(R.string.kusi_wiz_wait),
            color = c.text2, fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.fillMaxWidth().testTag(WizardTags.NOW_LINE)
        )
    }
}

/** One of S0's two equal tiles: the icon, the word, the unit, what it does; no pre-selection */
@Composable
private fun RowScope.ModeTile(icon: ImageVector, tint: Color, title: String, unit: String, sub: String, unitColor: Color, tag: String, onClick: () -> Unit) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = WizardMetrics.TILE_HEIGHT)
            .clip(shape)
            .background(c.surface2)
            .border(1.dp, c.hair2, shape)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .testTag(tag)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(8.dp))
        FitText(title, c.text, 20.sp, minSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        FitText(unit, unitColor, 16.sp, minSize = 11.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        FitText(sub, c.text2, 13.sp, minSize = 10.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}

// ---------------------------------------------------------------- step 2: chips and the value bar

@Composable
private fun ColumnScope.StepTwo(
    state: CalmHomeState,
    wiz: WizardDialogUiState,
    view: CalmWizardView,
    mode: WizardMode,
    quick: QuickAmountRules.State,
    onAction: (WizardAction) -> Unit,
    bar: ValueBar?
) {
    val c = LocalCalmColors.current
    val compact = LocalDensity.current.fontScale >= 1.15f
    val scale = if (mode == WizardMode.CARBS) WizardScale.carbs(wiz.maxCarbs) else WizardScale.insulin(wiz.maxBolus, wiz.bolusStep)
    // a live bar (the gesture test) redraws on every step; a picture reads [view]
    var liveIndex by remember(bar) { mutableIntStateOf(bar?.index ?: 0) }
    var liveTouching by remember(bar) { mutableStateOf(false) }
    val index = if (bar != null) liveIndex else view.index
    val editing = if (bar != null) liveTouching else view.editing
    val settled = !editing && view.settled
    val chips = if (mode == WizardMode.CARBS) WizardChips.carbs(scale) else WizardChips.insulin(quick, scale)
    val selected = WizardChips.selected(chips, index)
    val handOff = WizardHandOff.of(mode, ValueBar(scale, index), selected)
    val onWhy = { onAction(WizardAction.Details) }
    FlowBody(
        header = {
            if (mode == WizardMode.CARBS) {
                FlowHeader(stringResource(R.string.kusi_wiz_title_carbs), stringResource(R.string.kusi_calm_sheet_nothing_given), Icons.Filled.Restaurant, c.text2)
            } else {
                FlowHeader(stringResource(R.string.kusi_wiz_title_insulin), stringResource(R.string.kusi_calm_sheet_nothing_given), Icons.Filled.InvertColors, c.blue)
            }
        },
        footer = {
            DockRow {
                FlowButton(
                    stringResource(R.string.kusi_ins_back), FlowButtonStyle.QUIET,
                    { onAction(WizardAction.Back) }, Modifier.widthIn(min = 112.dp), tag = WizardTags.BACK
                )
                WizardPrimary(mode, scale, index, editing, settled, wiz, handOff, Modifier.weight(1f)) { onAction(WizardAction.Review(handOff)) }
            }
        }
    ) {
        // owner, 30 Nov 2026: a low warns, it never locks; carbs ask the calculator (it counts the low), an amount does not
        FlowLowWarning(state, null, if (mode == WizardMode.CARBS) FlowLowBody.SHEET else FlowLowBody.FIXED)
        // the answer always above the control
        if (mode == WizardMode.CARBS) CarbsHero(wiz, index, scale.maxIndex, settled, onWhy)
        else InsulinHero(scale.value(index), scale.maxValue, wiz, onWhy)
        Spacer(Modifier.height(6.dp))
        FactsLine(state)
        HintsLine(wiz)
        Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
        when {
            view.details           -> DetailsPeek(state, wiz, onFullCalculator = { onAction(WizardAction.FullCalculator) }, onClose = { onAction(WizardAction.CloseDetails) })
            view.exactText != null -> ExactPanel(mode, view.exactText, scale, onAction)
            else                   -> {
                if (mode == WizardMode.CARBS) {
                    GramsRow(index, scale.maxIndex, editing)
                    Spacer(Modifier.height(6.dp))
                }
                val nudge: (Int) -> Unit = { onAction(WizardAction.Nudge(it)) }
                if (view.variant == CalmWizardVariant.BAND) TapeControl(scale, index, editing, nudge)
                else ValueBarControl(scale, index, editing, nudge, bar = bar, haptic = LocalHapticFeedback.current, onChange = {
                    bar?.let {
                        liveIndex = it.index
                        liveTouching = it.touching
                    }
                })
                StatusLine(scale, index)
                ChipRow(mode, chips, index) { onAction(WizardAction.Chip(it)) }
                Spacer(Modifier.height(10.dp))
                LinksRow(mode, onExact = { onAction(WizardAction.Exact) }, onCarbsOnly = { onAction(WizardAction.CarbsOnly) }, onDetails = onWhy)
            }
        }
        Spacer(Modifier.height(WizardMetrics.CONTROL_TO_PRIMARY))
    }
}

/**
 * The one blue button: "… prüfen" only on a settled value (X5) whose answer is AAPS's for exactly the value on screen;
 * it opens today's prepare and the S6 confirm (nothing is given here). Its words say why it is off.
 */
@Composable
private fun WizardPrimary(
    mode: WizardMode, scale: WizardScale, index: Int, editing: Boolean, settled: Boolean, wiz: WizardDialogUiState, handOff: WizardHandOff,
    modifier: Modifier, onReview: () -> Unit
) {
    val answer = InsulinFlowModel.answer(wiz)
    val (text, enabled) = when {
        index <= 0 || handOff == WizardHandOff.Nothing                        -> stringResource(R.string.kusi_wiz_choose) to false
        editing                                                              -> stringResource(R.string.kusi_wiz_let_go) to false
        mode == WizardMode.CARBS && (!settled || !wiz.initialized || wiz.carbs != index) -> stringResource(R.string.kusi_wiz_wait) to false
        mode == WizardMode.CARBS && answer.insulin > 0.0005                  -> stringResource(R.string.kusi_ins_review, units(answer.insulin)) to true
        mode == WizardMode.CARBS                                             -> stringResource(R.string.kusi_ins_review_carbs_only, index) to true
        else                                                                 -> stringResource(R.string.kusi_ins_review, units(scale.value(index))) to settled
    }
    FlowButton(
        text, if (enabled) FlowButtonStyle.PRIMARY else FlowButtonStyle.DISABLED, if (enabled) onReview else null, modifier, tag = WizardTags.PRIMARY,
        a11y = if (enabled) stringResource(R.string.kusi_ins_review_a11y, text) else null
    )
}

/** "Genau ✎": the existing Calm keypad for an exact value, in place of the bar; the value shows in a field above it */
@Composable
private fun ExactPanel(mode: WizardMode, text: String, scale: WizardScale, onAction: (WizardAction) -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        FieldCell(
            label = stringResource(if (mode == WizardMode.CARBS) R.string.kusi_wiz_you_eat else R.string.kusi_ins_own_field),
            value = text.ifEmpty { "0" }, placeholder = text.isEmpty(),
            unit = if (mode == WizardMode.CARBS) stringResource(R.string.kusi_calm_unit_g) else unitWord(),
            sub = if (mode == WizardMode.CARBS) stringResource(R.string.kusi_ins_carbs_max, scale.maxIndex) else stringResource(R.string.kusi_ins_own_cap, units(scale.maxValue)),
            focused = true, tag = WizardTags.KEYPAD_FIELD, onClick = null, numeralsBefore1614 = true
        )
    }
    CalmKeypad(separator = mode == WizardMode.INSULIN, onKey = { onAction(WizardAction.Key(it)) })
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) { QuietPill(stringResource(R.string.kusi_wiz_exact_done), null, "calm_wiz_exact_done", chevron = false) { onAction(WizardAction.ExactDone) } }
}
