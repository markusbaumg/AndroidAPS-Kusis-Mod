package app.aaps.kusi.calmhome.ui.wizard

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SensorsOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.calmhome.model.wizard.BarEvent
import app.aaps.kusi.calmhome.model.wizard.IeSlot
import app.aaps.kusi.calmhome.model.wizard.MagnitudePips
import app.aaps.kusi.calmhome.model.wizard.QuickWords
import app.aaps.kusi.calmhome.model.wizard.QuietText
import app.aaps.kusi.calmhome.model.wizard.SheetBDock
import app.aaps.kusi.calmhome.model.wizard.SheetBEntry
import app.aaps.kusi.calmhome.model.wizard.SheetBGeometry
import app.aaps.kusi.calmhome.model.wizard.SheetBHelper
import app.aaps.kusi.calmhome.model.wizard.SheetBMehr
import app.aaps.kusi.calmhome.model.wizard.SheetBOpening
import app.aaps.kusi.calmhome.model.wizard.SheetBPage
import app.aaps.kusi.calmhome.model.wizard.ValueBar
import app.aaps.kusi.calmhome.model.wizard.ValueBarRules
import app.aaps.kusi.calmhome.model.wizard.Wall
import app.aaps.kusi.calmhome.model.wizard.WizardHandOff
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.model.wizard.WizardReasons
import app.aaps.kusi.calmhome.model.wizard.WizardScale
import app.aaps.kusi.calmhome.ui.CalmColors
import app.aaps.kusi.calmhome.ui.FitText
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.agoText
import app.aaps.kusi.calmhome.ui.insulin.CalmKeypad
import app.aaps.kusi.calmhome.ui.insulin.FlowColors
import app.aaps.kusi.calmhome.ui.insulin.FlowEdge
import app.aaps.kusi.calmhome.ui.insulin.FlowFrame
import app.aaps.kusi.calmhome.ui.insulin.FlowLowBody
import app.aaps.kusi.calmhome.ui.insulin.FlowLowWarning
import app.aaps.kusi.calmhome.ui.insulin.FlowTags
import app.aaps.kusi.calmhome.ui.insulin.chipText
import app.aaps.kusi.calmhome.ui.insulin.dashedBorder
import app.aaps.kusi.calmhome.ui.insulin.quickOffText
import app.aaps.kusi.calmhome.ui.insulin.unitWord
import app.aaps.kusi.calmhome.ui.insulin.units
import app.aaps.kusi.calmhome.ui.insulin.unitsNumber
import app.aaps.kusi.confirmcore.KusiConfirmBuilder
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import app.aaps.ui.compose.wizardDialog.isMgdl
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/*
 * KUSI: calm wizard B calm "Ein Blatt", RENDER-ONLY PROTOTYPE (docs/kusi/insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md §23).
 *
 * The calm state of a tab reads like one quiet card: one big number, one way to change it, one button. Five elements
 * and one box: the header (underline tabs, a bare ✕), the number element (the number line and one quiet text that sums
 * with units and carries the anti-stacking facts), the bare value bar (no box: − and + ends, start words, a gauge), the
 * words "⌃ Mehr", and the primary, the only box. Everything else (the low card, old glucose, hints, the wall words) shows
 * only in its state, and Pen-Dosis, Ganzer AAPS-Rechner, Genau and So rechnet AAPS are quiet text rows in Mehr.
 *
 * Only the render and gesture tests draw it. Nothing in the live flow calls it, so build 1611 behaves exactly as
 * before. It computes no dose: the number is the calculator's `insulinAfterConstraints` or the user's own amount, and
 * choosing a value never gives anything. Only the primary hands a value on ([WizardHandOff]), to today's prepare, S6
 * confirm and hold.
 */

/** §23.6: B calm's own colours on top of the Calm palette */
internal object SheetBColors {

    /** the home behind the sheet: the flow's scrim at 37 % (not 62 %), so the capsule stays readable (V2) */
    const val SCRIM_ALPHA = 0.37f

    fun scrim(c: CalmColors): Color = FlowColors.scrim(c).copy(alpha = SCRIM_ALPHA)
}

/**
 * The prototype's host for B: what each action does to the view. The wired build's host (§17 P2) takes this over.
 * Choosing never hands anything on; only [handOff] of a Review does.
 */
internal object SheetBHost {

    fun open(entry: SheetBEntry): CalmWizardView = CalmWizardView(CalmWizardVariant.ONE_SHEET, SheetBOpening.tab(entry), 0, entry = entry)

    fun reduce(v: CalmWizardView, a: WizardAction): CalmWizardView = when (a) {
        // a tab switch clears the value of the tab you leave: what you see is what you set (I6)
        is WizardAction.Choose    -> if (a.mode == v.mode) v else v.copy(mode = a.mode, index = 0, page = SheetBPage.MAIN, exactText = null, editing = false, settled = true)
        is WizardAction.QuickWord -> v.copy(index = a.index, editing = false, settled = true)
        WizardAction.OpenMehr     -> v.copy(page = SheetBPage.MEHR)
        WizardAction.Details      -> v.copy(page = SheetBPage.DETAILS)
        WizardAction.Exact        -> v.copy(page = SheetBPage.EXACT, exactText = "")
        WizardAction.BackPage     -> v.copy(page = SheetBPage.MAIN, exactText = null)
        WizardAction.WithoutGlucose -> v.copy(withoutGlucose = true, page = SheetBPage.MAIN)
        else                      -> v
    }

    /** What leaves the sheet: a Review's hand-off; ✕, Back, the scrim and every choice hand on nothing */
    fun handOff(a: WizardAction): WizardHandOff = (a as? WizardAction.Review)?.handOff ?: WizardHandOff.Nothing
}

/** §23.4 */
private object SheetBMetrics {

    val NUMBER_LINE = 64.dp
    val NUMBER_LINE_LARGE = 70.dp
    val HEADER = 48.dp
    val HEADER_LARGE = 56.dp
    val BAR = 64.dp
    val END = 56.dp
    val HELPER = 20.dp
    val HELPER_LARGE = 24.dp
    val PRIMARY = 56.dp
    val ROW = 56.dp
    val ROW_LARGE = 60.dp
    const val QUIET_SP = 14f
    const val QUIET_LINE_SP = 19f
}

// ---------------------------------------------------------------- the frame: where the sheet sits (§23.5)

/**
 * Places the sheet (§23.5) and draws its page. The sheet's top is the calm top (the whole hero of Calm home stays
 * visible) until a state needs more room; then it goes full height, 8 dp under the capsule. It grows only on purpose.
 */
@Composable
internal fun CalmSheetBFrame(
    state: CalmHomeState,
    wiz: WizardDialogUiState,
    view: CalmWizardView,
    quick: QuickAmountRules.State,
    onAction: (WizardAction) -> Unit,
    bar: ValueBar?
) {
    val c = LocalCalmColors.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight.value
        val bands = SheetBGeometry.bands(density.fontScale)
        // grow only: a frame (a new view) starts calm; a state that needs room grows it and it stays grown while open
        var grown by remember(view) { mutableStateOf(false) }
        val placement = SheetBGeometry.place(
            h, view.heroBottom, view.capsuleBottom, bands, needed = if (grown) Float.MAX_VALUE else 0f, page = view.page, belowHeroTop = view.belowHeroTop
        )
        val top by animateDpAsState(placement.top.dp, tween(200), label = "calm_wiz_b_top")
        FlowFrame(
            onBack = { onAction(if (view.page != SheetBPage.MAIN) WizardAction.BackPage else WizardAction.Close) },
            edge = FlowEdge.NONE, sheetTop = top, scrim = SheetBColors.scrim(c)
        ) {
            Box(Modifier.fillMaxWidth().weight(1f).testTag(WizardTags.B_SHEET)) {
                CalmSheetB(state, wiz, view, quick, onAction, bar, coversHero = placement.full) { grown = true }
            }
        }
    }
}

// ---------------------------------------------------------------- the sheet

@Composable
private fun CalmSheetB(
    state: CalmHomeState,
    wiz: WizardDialogUiState,
    view: CalmWizardView,
    quick: QuickAmountRules.State,
    onAction: (WizardAction) -> Unit,
    bar: ValueBar?,
    coversHero: Boolean,
    onNeedMore: () -> Unit
) {
    val mode = view.mode ?: WizardMode.CARBS
    val scale = if (mode == WizardMode.CARBS) WizardScale.carbs(wiz.maxCarbs) else WizardScale.insulin(wiz.maxBolus, wiz.bolusStep)
    var liveIndex by remember(bar) { mutableIntStateOf(bar?.index ?: 0) }
    var liveTouching by remember(bar) { mutableStateOf(false) }
    val exactIndex = view.exactText?.let { exactIndex(it, scale) }
    val index = exactIndex ?: if (bar != null) liveIndex else view.index
    val touching = if (bar != null) liveTouching else view.editing
    val settled = !touching && view.settled
    val low = app.aaps.kusi.calmhome.model.insulin.FlowLowWarning.source(state.hero.range, null) != null
    val sensorMissing = InsulinFlowModel.sensorMissing(wiz)
    val glucoseMissing = sensorMissing && !view.withoutGlucose
    val shownGlucoseAt = state.meta.ageMinutes?.let { state.now - it * 60_000L }
    val slot = if (mode == WizardMode.CARBS) IeSlot.of(
        grams = index, touching = touching, settled = settled, resultCarbs = wiz.carbs.takeIf { wiz.initialized && wiz.hasResult }, insulin = wiz.insulinAfterConstraints,
        sensorMissing = sensorMissing, withoutGlucose = view.withoutGlucose, resultGlucoseAt = view.resultGlucoseAt, shownGlucoseAt = shownGlucoseAt
    ) else null
    val words = if (mode == WizardMode.CARBS) QuickWords.carbs(scale) else QuickWords.insulin(quick, scale)
    val word = QuickWords.chosen(words, index)
    val dock = SheetBDock.of(mode, scale, index, touching, settled, slot, low, glucoseMissing, word)
    val line = WizardReasons.of(wiz, state.facts.iob)
    val calcNow = when {
        sensorMissing && !view.withoutGlucose -> QuietText.CalcNow.NeedGlucose
        !wiz.initialized || !wiz.hasResult     -> QuietText.CalcNow.Pending
        wiz.insulinAfterConstraints > 0.0005   -> QuietText.CalcNow.Amount(wiz.insulinAfterConstraints)
        else                                   -> QuietText.CalcNow.NoInsulin
    }
    val quiet = if (mode == WizardMode.CARBS) QuietText.carbs(slot ?: IeSlot.Pending, line, state.facts.lastBolus != null, coversHero)
    else QuietText.insulin(calcNow, state.facts.lastBolus != null, coversHero)
    val haptic = LocalHapticFeedback.current
    val onStep: (Int) -> Unit = { d ->
        onAction(WizardAction.Nudge(d))
        bar?.let {
            feedbackB(listOf(it.nudge(d, nowMs())), haptic)
            liveIndex = it.index
        }
    }
    val onWord: (QuickWords.Word) -> Unit = { w ->
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        onAction(WizardAction.QuickWord(w.index))
        bar?.let {
            it.set(w.index, nowMs())
            liveIndex = it.index
        }
    }
    val mehrRows = SheetBMehr.rows(
        mode, if (mode == WizardMode.CARBS) index else 0, slot, low, glucoseMissing && mode == WizardMode.CARBS,
        hasResult = wiz.initialized && wiz.hasResult && !glucoseMissing && (mode == WizardMode.INSULIN || slot !is IeSlot.Pending),
        correction0g = if (mode == WizardMode.INSULIN || index == 0) wiz.insulinAfterConstraints.takeIf { !sensorMissing } ?: 0.0 else 0.0
    )
    val number: @Composable () -> Unit = {
        NumberElement(mode, scale, index, slot, quiet, line, state, wiz, exact = view.page == SheetBPage.EXACT, exactText = view.exactText, touching = touching)
    }
    val dockRow: @Composable () -> Unit = {
        SheetDock(view.page, mode, index, dock, mehrRows, onAction)
    }
    val large = LocalDensity.current.fontScale >= 1.15f

    Column(Modifier.fillMaxSize()) {
        SheetHeader(mode, view.page, onAction)
        when (view.page) {
            SheetBPage.MAIN, SheetBPage.EXACT -> {
                // the air: the cue zone sits in it, 8 dp under the header and 12 dp above the number (§23.12)
                val d = LocalDensity.current
                var airH by remember { mutableIntStateOf(-1) }
                var cueH by remember { mutableIntStateOf(0) }
                val cues = cueList(state, wiz, mode, index, slot, low, glucoseMissing, view.page)
                Box(Modifier.fillMaxWidth().weight(1f).onSizeChanged { airH = it.height }) {
                    if (cues.isNotEmpty()) Column(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .wrapContentHeight(align = Alignment.Bottom, unbounded = true)
                            .onSizeChanged { cueH = it.height }
                            .padding(top = 8.dp, bottom = 12.dp)
                            .testTag(WizardTags.CUE),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) { cues.forEach { it() } }
                }
                val hasCue = cues.isNotEmpty()
                LaunchedEffect(airH, cueH, hasCue) {
                    if (airH < 0) return@LaunchedEffect
                    val need = with(d) { if (hasCue) cueH else SheetBGeometry.AIR_MIN.dp.roundToPx() }
                    if (airH + 1 < need) onNeedMore()
                }
                number()
                Spacer(Modifier.height(20.dp))
                if (view.page == SheetBPage.EXACT) {
                    CalmKeypad(separator = mode == WizardMode.INSULIN, onKey = { onAction(WizardAction.Key(it)) }, modifier = Modifier.wizShape("keypad").testTag(WizardTags.EL_CONTROL))
                } else {
                    BareValueBar(scale, index, touching, words, word, onStep, onWord, bar, haptic) {
                        bar?.let {
                            liveIndex = it.index
                            liveTouching = it.touching
                        }
                    }
                }
                HelperSlot(SheetBHelper.of(scale, index, quick, view.page), scale, large)
                Spacer(Modifier.height(16.dp))
                dockRow()
                Spacer(Modifier.height(12.dp))
            }

            SheetBPage.MEHR, SheetBPage.DETAILS -> {
                ScrollMiddle(Modifier.weight(1f)) {
                    if (view.page == SheetBPage.MEHR) {
                        Spacer(Modifier.height(4.dp))
                        number()
                        Spacer(Modifier.height(12.dp))
                        mehrRows.forEach { MehrRow(it, if (mode == WizardMode.CARBS) index else 0, onAction, large) }
                    } else {
                        SumFirstDetails(state, wiz, line, mode, index, large, onAction)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                dockRow()
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** The grams or the amount the keypad's text means, on the scale (clamped: the wall words say it) */
private fun exactIndex(text: String, scale: WizardScale): Int? {
    if (text.isEmpty()) return 0
    val v = text.replace(',', '.').toDoubleOrNull() ?: return null
    return scale.indexOf(v).coerceIn(0, scale.maxIndex)
}

private fun nowMs(): Long = System.nanoTime() / 1_000_000L

private fun feedbackB(events: List<BarEvent>, haptic: HapticFeedback?) {
    events.forEach { e ->
        when (e) {
            is BarEvent.Step -> haptic?.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            is BarEvent.Bump -> haptic?.performHapticFeedback(HapticFeedbackType.Reject)
        }
    }
}

// ---------------------------------------------------------------- header (§23.7)

@Composable
private fun SheetHeader(mode: WizardMode, page: SheetBPage, onAction: (WizardAction) -> Unit) {
    val c = LocalCalmColors.current
    val large = LocalDensity.current.fontScale >= 1.15f
    Row(
        Modifier.fillMaxWidth().height(if (large) SheetBMetrics.HEADER_LARGE else SheetBMetrics.HEADER).testTag(WizardTags.EL_HEADER),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (page == SheetBPage.MAIN) {
            Row(Modifier.weight(1f).fillMaxHeight().selectableGroup()) {
                UnderlineTab(WizardMode.CARBS, mode == WizardMode.CARBS, 0.58f, onAction)
                UnderlineTab(WizardMode.INSULIN, mode == WizardMode.INSULIN, 0.42f, onAction)
            }
        } else {
            val title = when (page) {
                SheetBPage.MEHR    -> stringResource(R.string.kusi_calm_more)
                SheetBPage.DETAILS -> stringResource(R.string.kusi_wizb_how)
                else               -> stringResource(R.string.kusi_wizb_exact)
            }
            // the mode stays clear on a sub-page: its icon before the title (and the number line's unit and colour)
            Icon(
                if (mode == WizardMode.INSULIN) Icons.Filled.InvertColors else Icons.Filled.Restaurant, contentDescription = null,
                tint = if (mode == WizardMode.INSULIN) c.blue else c.text2, modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            FitText(title, c.text, 16.sp, minSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() }.testTag(WizardTags.PAGE_TITLE))
        }
        Box(
            Modifier
                .size(48.dp)
                .clickable { onAction(WizardAction.Close) }
                .semantics(mergeDescendants = true) { role = Role.Button }
                .testTag(WizardTags.CLOSE),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.kusi_wizb_close_a11y), tint = c.text2, modifier = Modifier.size(24.dp)) }
    }
}

/** One underline tab: the icon and the label, ≥ 12 dp from the tab's edges; the selected one has the 3 dp line */
@Composable
private fun RowScope.UnderlineTab(m: WizardMode, selected: Boolean, weight: Float, onAction: (WizardAction) -> Unit) {
    val c = LocalCalmColors.current
    val ink = if (m == WizardMode.INSULIN) c.blue else c.text
    var groupW by remember { mutableIntStateOf(0) }
    val d = LocalDensity.current
    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .clickable { onAction(WizardAction.Choose(m)) }
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
            }
            .testTag(if (m == WizardMode.CARBS) WizardTags.TAB_CARBS else WizardTags.TAB_INSULIN)
    ) {
        Row(
            Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp).onSizeChanged { groupW = it.width - with(d) { 24.dp.roundToPx() } },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(if (m == WizardMode.INSULIN) Icons.Filled.InvertColors else Icons.Filled.Restaurant, contentDescription = null, tint = if (m == WizardMode.INSULIN) c.blue else c.text2, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            FitText(
                stringResource(if (m == WizardMode.CARBS) R.string.kusi_wiz_tab_carbs else R.string.kusi_wiz_tab_insulin), if (selected) c.text else c.text2, 16.sp,
                minSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.testTag(if (m == WizardMode.CARBS) WizardTags.TAB_LABEL_CARBS else WizardTags.TAB_LABEL_INSULIN)
            )
        }
        if (selected && groupW > 0) Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp)
                .width(with(d) { groupW.toDp() } + 8.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(ink)
                .wizShape("tab_underline")
        )
    }
}

// ---------------------------------------------------------------- cue zone (§23.12)

private typealias Cue = @Composable () -> Unit

@Composable
private fun cueList(state: CalmHomeState, wiz: WizardDialogUiState, mode: WizardMode, grams: Int, slot: IeSlot?, low: Boolean, glucoseMissing: Boolean, page: SheetBPage): List<Cue> {
    val list = mutableListOf<Cue>()
    if (low) list += {
        Box(Modifier.wizShape("low_card")) {
            FlowLowWarning(state, null, if (mode == WizardMode.INSULIN) FlowLowBody.FIXED else if (wiz.useBg) FlowLowBody.SHEET else FlowLowBody.SHEET_NO_GLUCOSE)
        }
    }
    if (glucoseMissing) list += { OldGlucoseCard(state, body = mode == WizardMode.CARBS) }
    if (mode == WizardMode.CARBS && page == SheetBPage.MAIN) {
        val hints = hintTexts(state, wiz)
        if (hints.isNotEmpty() && slot !is IeSlot.Pending) list += { HintsLineB(hints) }
    }
    return list
}

/** §23.12: today's chips (KH aktiv only from 1 g, IOB not counted goes to the quiet text) plus "Glukose fällt schnell" */
@Composable
private fun hintTexts(state: CalmHomeState, wiz: WizardDialogUiState): List<String> {
    val chips = InsulinFlowModel.chips(wiz).filter { it !is InsulinFlowModel.Chip.IobNotCounted && (it !is InsulinFlowModel.Chip.CobCounted || wiz.currentCOB >= 1.0) }
    val texts = chips.map { chipText(it) }.toMutableList()
    val delta = state.meta.deltaMgdl
    if (!wiz.useTrend && delta != null && delta <= KusiConfirmBuilder.FALLING_FAST_MGDL) texts += stringResource(R.string.kusi_wizb_falling_fast_hint)
    return texts
}

@Composable
private fun HintsLineB(hints: List<String>) {
    val c = LocalCalmColors.current
    Text(
        hints.joinToString("  ·  ") { it.replace(" ", " ") }, color = c.amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag(WizardTags.HINTS)
    )
}

/** §23.12: the glucose is old or missing (the calculator needs a fresh value): amber, like the low card */
@Composable
private fun OldGlucoseCard(state: CalmHomeState, body: Boolean) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val shape = RoundedCornerShape(14.dp)
    val at = state.meta.lastReadingAt
    val g = state.hero.glucoseMgdl
    val title = if (at != null && g != null) stringResource(R.string.kusi_wizb_old_title, ((state.now - at) / 60_000L).toInt(), f.glucose(g, state.hero.mmol), f.time(at))
    else stringResource(R.string.kusi_wizb_no_glucose_title)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.amberSoft)
            .border(1.5.dp, c.amber, shape)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .wizShape("old_glucose_card")
            .testTag(WizardTags.OLD_GLUCOSE)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = c.amber, modifier = Modifier.size(20.dp).padding(top = 1.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            // "7,4 um 14:09" stays together: the value and its time are one fact
            Text(f.keepUnits(title).replace(" um ", " um\u00A0"), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
            if (body) Text(stringResource(R.string.kusi_wizb_old_body), color = c.text, fontSize = 14.sp, lineHeight = 18.sp)
        }
    }
}

// ---------------------------------------------------------------- number element (§23.8)

@Composable
private fun NumberElement(
    mode: WizardMode, scale: WizardScale, index: Int, slot: IeSlot?, quiet: QuietText.Model, line: WizardReasons.Line, state: CalmHomeState,
    wiz: WizardDialogUiState, exact: Boolean, exactText: String?, touching: Boolean
) {
    val pending = slot == IeSlot.Pending
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { if (!pending && !touching) liveRegion = LiveRegionMode.Polite }
            .testTag(WizardTags.EL_NUMBER),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (mode == WizardMode.CARBS) CarbsNumberLine(index, slot ?: IeSlot.Pending, exact, exactText)
        else InsulinNumberLine(scale.value(index), exact, exactText)
        Spacer(Modifier.height(4.dp))
        QuietTextView(quiet, state)
    }
}

/** "🍴 45 g → 💧 4,00 IE": the arrow at 34 % of the width, the grams right-aligned before it, the insulin slot after it */
@Composable
private fun CarbsNumberLine(grams: Int, slot: IeSlot, exact: Boolean, exactText: String?) {
    val c = LocalCalmColors.current
    val large = LocalDensity.current.fontScale >= 1.15f
    val gramsInk = if (grams > 0 || exact) c.text else c.text3
    Layout(
        modifier = Modifier.fillMaxWidth().heightIn(min = if (large) SheetBMetrics.NUMBER_LINE_LARGE else SheetBMetrics.NUMBER_LINE).testTag(WizardTags.NUMBER_LINE),
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Restaurant, contentDescription = null, tint = c.text2, modifier = Modifier.size(22.dp).alignBottomToBaseline())
                Spacer(Modifier.width(4.dp))
                val size = cappedSp(30f)
                Text(
                    if (exact) (exactText ?: "").ifEmpty { "0" } else "$grams", color = gramsInk, fontSize = size, lineHeight = size, fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1,
                    modifier = Modifier.alignByBaseline().then(if (exact) Modifier.fieldMarks(c.text) else Modifier).testTag(WizardTags.GRAMS)
                )
                Spacer(Modifier.width(2.dp))
                Text(stringResource(R.string.kusi_calm_unit_g), color = c.text2, fontSize = 18.sp, modifier = Modifier.alignByBaseline().semantics { contentDescription = "Gramm" })
            }
            Text("→", color = c.text3, fontSize = 22.sp, modifier = Modifier.semantics { contentDescription = "," })
            IeSlotView(slot)
        }
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val gap = 12.dp.roundToPx()
        val arrow = measurables[1].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val arrowLeft = (w * 0.34f).roundToInt() - arrow.width / 2
        val gramsP = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = (arrowLeft - gap).coerceAtLeast(0)))
        val ieLeft = arrowLeft + arrow.width + gap
        val ieP = measurables[2].measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = (w - ieLeft).coerceAtLeast(0)))
        val parts = listOf(gramsP, arrow, ieP)
        val base = parts.map { p -> p[FirstBaseline].takeIf { it != androidx.compose.ui.layout.AlignmentLine.Unspecified } ?: (p.height * 0.8f).roundToInt() }
        val ascent = base.max()
        val descent = parts.indices.maxOf { parts[it].height - base[it] }
        val h = maxOf(constraints.minHeight, ascent + descent)
        val top = (h - ascent - descent) / 2
        layout(w, h) {
            gramsP.place(arrowLeft - gap - gramsP.width, top + ascent - base[0])
            arrow.place(arrowLeft, top + ascent - base[1])
            ieP.place(ieLeft, top + ascent - base[2])
        }
    }
}

/** an icon sits on the text's baseline: its bottom is the line */
private fun Modifier.alignBottomToBaseline(): Modifier = this

/** Genau: the number is the field: a caret after it and a 2 dp underline in the mode ink */
private fun Modifier.fieldMarks(ink: Color): Modifier = drawBehind {
    val y = size.height + 2.dp.toPx()
    drawLine(ink, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
    drawLine(ink, Offset(size.width + 3.dp.toPx(), size.height * 0.12f), Offset(size.width + 3.dp.toPx(), size.height * 0.88f), strokeWidth = 2.dp.toPx())
}

@Composable
private fun IeSlotView(slot: IeSlot) {
    val c = LocalCalmColors.current
    when (slot) {
        is IeSlot.Number      -> Row(Modifier.testTag(WizardTags.IE_SLOT)) { IeNumber(slot.insulin, c.blue) }
        IeSlot.Pending        -> Text("…", color = c.text3, fontSize = cappedSp(40f), modifier = Modifier.testTag(WizardTags.IE_SLOT).semantics { contentDescription = "…" })
        IeSlot.NoneNeeded     -> SlotWords(stringResource(R.string.kusi_wiz_none_needed), null)
        IeSlot.NeedGlucose    -> SlotWords(stringResource(R.string.kusi_wizb_need_glucose), null)
        is IeSlot.Correction  -> SlotWords(stringResource(R.string.kusi_wizb_correction_words, units(slot.insulin)), Icons.Filled.InvertColors)
    }
}

@Composable
private fun SlotWords(text: String, icon: ImageVector?) {
    val c = LocalCalmColors.current
    Row(Modifier.testTag(WizardTags.IE_SLOT), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = c.blue, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(4.dp))
        }
        FitText(text.replace(" ", " "), c.text2, 20.sp, minSize = 14.sp, modifier = Modifier.alignByBaseline())
    }
}

/** drop · number 56 sp (FitText to 44 sp) · "IE", in [ink]; 2 decimals always */
@Composable
private fun RowScope.IeNumber(insulin: Double, ink: Color, exactText: String? = null) {
    Icon(Icons.Filled.InvertColors, contentDescription = null, tint = LocalCalmColors.current.blue, modifier = Modifier.size(30.dp).align(Alignment.CenterVertically))
    Spacer(Modifier.width(4.dp))
    val size = cappedSp(WizardMetrics.HERO_SP)
    val text = exactText ?: unitsNumber(insulin)
    Text(
        text, color = ink, fontWeight = FontWeight.SemiBold, maxLines = 1,
        style = TextStyle(fontSize = size, lineHeight = size, fontFeatureSettings = "tnum"),
        modifier = Modifier.alignByBaseline().then(if (exactText != null) Modifier.fieldMarks(ink) else Modifier).testTag(WizardTags.HERO_NUMBER)
    )
    Spacer(Modifier.width(if (exactText != null) 8.dp else 4.dp))
    Text(unitWord(), color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.alignByBaseline().semantics { contentDescription = "Einheiten" })
}

/** The insulin tab: one big number, centred, blue (text3 at 0,00) */
@Composable
private fun InsulinNumberLine(amount: Double, exact: Boolean, exactText: String?) {
    val c = LocalCalmColors.current
    val large = LocalDensity.current.fontScale >= 1.15f
    Row(
        Modifier.heightIn(min = if (large) SheetBMetrics.NUMBER_LINE_LARGE else SheetBMetrics.NUMBER_LINE).testTag(WizardTags.NUMBER_LINE),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        Row { IeNumber(amount, if (amount > 0.0 || exact) c.blue else c.text3, exactText = if (exact) (exactText ?: "").ifEmpty { "0" } else null) }
    }
}

// ---------------------------------------------------------------- the quiet text (§23.8, §23.9)

/** The words of the summing line from the app's strings */
@Composable
private fun reasonWords(): WizardReasons.Words {
    val unit = unitWord()
    val terms = mapOf(
        WizardReasons.Term.CARBS to stringResource(R.string.kusi_wizb_term_carbs),
        WizardReasons.Term.GLUCOSE to stringResource(R.string.kusi_wizb_term_glucose),
        WizardReasons.Term.TREND to stringResource(R.string.kusi_wizb_term_trend),
        WizardReasons.Term.COB to stringResource(R.string.kusi_wizb_term_cob),
        WizardReasons.Term.MORE to stringResource(R.string.kusi_wizb_term_more),
        WizardReasons.Term.CORRECTION to stringResource(R.string.kusi_wizb_term_correction),
        WizardReasons.Term.ACTIVE to stringResource(R.string.kusi_wizb_term_active)
    )
    val negative = stringResource(R.string.kusi_wizb_term_active_negative)
    val rounded = stringResource(R.string.kusi_wizb_rounded)
    val percent = stringResource(R.string.kusi_wizb_percent)
    val capped = stringResource(R.string.kusi_wizb_capped)
    return remember(unit, terms, negative, rounded, percent, capped) {
        object : WizardReasons.Words {
            override fun amount(x: Double): String = unitsNumber(x) + WizardReasons.NBSP + unit
            override fun term(t: WizardReasons.Term, amount: String): String = (terms[t] ?: "%1\$s").format(amount)
            override fun activeNegative(amount: String, iob: String): String = negative.format(amount, iob)
            override val rounded: String = rounded
            override fun percent(p: Int): String = percent.format(p)
            override fun capped(amount: String): String = capped.format(amount)
        }
    }
}

/** "Deine Menge" and "fest, ohne Rechner" stay whole: breaks only at " · " and ", " */
private fun wholeTerms(s: String): String = s.replace(" ", " ").replace(" · ", " · ").replace(", ", ", ")

private fun trendGlyph(a: TrendArrow?): String = when (a) {
    TrendArrow.DOUBLE_UP, TrendArrow.TRIPLE_UP     -> "↑↑"
    TrendArrow.SINGLE_UP                           -> "↑"
    TrendArrow.FORTY_FIVE_UP                       -> "↗"
    TrendArrow.FLAT                                -> "→"
    TrendArrow.FORTY_FIVE_DOWN                     -> "↘"
    TrendArrow.SINGLE_DOWN                         -> "↓"
    TrendArrow.DOUBLE_DOWN, TrendArrow.TRIPLE_DOWN -> "↓↓"
    else                                           -> ""
}

/**
 * One quiet text: the reasons, then the facts. The facts start a new line whenever both do not fit on one; the text
 * wraps by whole terms over 3 reserved lines and is never cut (V4).
 */
@Composable
private fun QuietTextView(model: QuietText.Model, state: CalmHomeState) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val words = reasonWords()
    val iob = units(state.facts.iob)
    val last = state.facts.lastBolus
    val reasons: AnnotatedString = when (val r = model.reasons) {
        QuietText.Reasons.None   -> AnnotatedString("")
        is QuietText.Reasons.Sum -> buildAnnotatedString {
            WizardReasons.pieces(r.line, words).forEach { p ->
                when (p.kind) {
                    WizardReasons.PieceKind.TERM   -> {
                        val a = p.amount?.replace(" ", WizardReasons.NBSP)
                        val at = a?.let { p.text.indexOf(it) } ?: -1
                        if (a == null || at < 0) withStyle(SpanStyle(color = c.text2)) { append(p.text) }
                        else {
                            withStyle(SpanStyle(color = c.text2)) { append(p.text.substring(0, at)) }
                            withStyle(SpanStyle(color = c.text)) { append(a) }
                            withStyle(SpanStyle(color = c.text2)) { append(p.text.substring(at + a.length)) }
                        }
                    }

                    WizardReasons.PieceKind.CAPPED -> withStyle(SpanStyle(color = c.amber, fontWeight = FontWeight.SemiBold)) { append(p.text) }
                    else                           -> withStyle(SpanStyle(color = c.text2)) { append(p.text) }
                }
            }
        }

        is QuietText.Reasons.Own -> {
            val calc = when (val n = r.calcNow) {
                QuietText.CalcNow.NoInsulin   -> stringResource(R.string.kusi_wiz_calc_now_none)
                is QuietText.CalcNow.Amount   -> stringResource(R.string.kusi_wiz_calc_now, units(n.insulin))
                QuietText.CalcNow.NeedGlucose -> stringResource(R.string.kusi_wizb_calc_now_no_bg)
                QuietText.CalcNow.Pending     -> stringResource(R.string.kusi_wizb_calc_now_wait)
            }
            AnnotatedString(wholeTerms(stringResource(R.string.kusi_wiz_own_label)) + "\u0000" + wholeTerms(calc))
        }
    }
    val insulinTab = model.reasons is QuietText.Reasons.Own
    val factParts: List<Pair<String, Color>> = model.facts.map { fact ->
        when (fact) {
            QuietText.Fact.GLUCOSE         -> (state.hero.glucoseMgdl?.let { g ->
                (f.glucose(g, state.hero.mmol) + if (state.hero.kind != HeroKind.STALE && !state.hero.arrowGrey) " " + trendGlyph(state.hero.arrow) else "").trim()
            } ?: "–") to c.text

            QuietText.Fact.IOB             -> (if (insulinTab) "" else stringResource(R.string.kusi_wizb_iob, iob)) to c.text2
            QuietText.Fact.IOB_NOT_COUNTED -> stringResource(R.string.kusi_wizb_not_counted, iob) to c.amber
            QuietText.Fact.LAST_BOLUS      -> (if (insulinTab) stringResource(R.string.kusi_wiz_facts, iob, units(last!!.amount), agoText(last.at, state.now))
            else stringResource(R.string.kusi_wizb_last_bolus, units(last!!.amount), agoText(last.at, state.now))) to c.text2

            QuietText.Fact.NO_BOLUS        -> (if (insulinTab) stringResource(R.string.kusi_wiz_facts_none, iob) else stringResource(R.string.kusi_wizb_no_bolus)) to c.text2
        }
    }.filter { it.first.isNotEmpty() }
    val facts = buildAnnotatedString {
        factParts.forEachIndexed { i, (t, ink) ->
            if (i > 0) withStyle(SpanStyle(color = c.text2)) { append(" · ") }
            withStyle(SpanStyle(color = ink)) { append(wholeTerms(t)) }
        }
    }
    val style = TextStyle(fontSize = SheetBMetrics.QUIET_SP.sp, lineHeight = SheetBMetrics.QUIET_LINE_SP.sp, textAlign = TextAlign.Center, color = c.text2)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxW = constraints.maxWidth
        fun fits(t: AnnotatedString): Boolean = measurer.measure(t, style, softWrap = false, maxLines = 1).size.width <= maxW
        // the insulin tab's two label parts: one line when they fit, else one each
        val r = if (insulinTab) {
            val parts = reasons.text.split("\u0000")
            val one = AnnotatedString(parts[0] + " · " + parts[1])
            if (fits(one)) one else AnnotatedString(parts[0] + "\n" + parts[1])
        } else reasons
        val joined = when {
            r.isEmpty()                -> facts
            facts.isEmpty()            -> r
            !r.text.contains('\n') && fits(r + AnnotatedString(" · ") + facts) -> r + AnnotatedString(" · ") + facts
            else                       -> r + AnnotatedString("\n") + facts
        }
        Text(joined, style = style, minLines = 3, modifier = Modifier.fillMaxWidth().testTag(WizardTags.QUIET))
    }
}

// ---------------------------------------------------------------- the bare value bar (§23.10)

/**
 * No box: the − and + end zones (tap or hold only, never a drag), the start words inside the track at value 0 or a
 * word's value, the gauge (a line, segmented for insulin, amber from 0,8 × max) and the grip while touched or at any
 * other value. The track zone is the only drag surface; the digits never are (V3).
 */
@Composable
private fun BareValueBar(
    scale: WizardScale,
    index: Int,
    touching: Boolean,
    words: List<QuickWords.Word>,
    chosen: QuickWords.Word?,
    onStep: (Int) -> Unit,
    onWord: (QuickWords.Word) -> Unit,
    bar: ValueBar?,
    haptic: HapticFeedback,
    onChange: () -> Unit
) {
    val c = LocalCalmColors.current
    val insulin = scale.mode == WizardMode.INSULIN
    val ink = if (insulin) c.blue else c.text
    val wall = when {
        scale.maxIndex > 0 && index >= scale.maxIndex -> Wall.MAX
        index <= 0                                    -> Wall.MIN
        else                                          -> null
    }
    val near = insulin && MagnitudePips.nearMax(scale.value(index), scale.maxValue)
    val showWords = QuickWords.visible(words, index, touching)
    val stepText = if (scale.mode == WizardMode.CARBS) "1 " + stringResource(R.string.kusi_calm_unit_g) else units(scale.step)
    Row(Modifier.fillMaxWidth().height(SheetBMetrics.BAR).testTag(WizardTags.EL_CONTROL), verticalAlignment = Alignment.CenterVertically) {
        EndZone("−", wall != Wall.MIN, WizardTags.MINUS, stringResource(R.string.kusi_wiz_minus_a11y, stepText)) { onStep(-1) }
        val a11yName = stringResource(if (insulin) R.string.kusi_wiz_bar_insulin_a11y else R.string.kusi_wiz_bar_carbs_a11y)
        val range = if (insulin) stringResource(R.string.kusi_wiz_range_insulin, units(scale.maxValue)) else stringResource(R.string.kusi_wiz_range_carbs, scale.maxIndex)
        val now = if (insulin) units(scale.value(index)) else stringResource(R.string.kusi_wiz_grams_a11y, index)
        val stateText = stringResource(R.string.kusi_wiz_bar_state_a11y, now, range)
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(if (bar != null) Modifier.barGestures(bar, haptic, onChange) else Modifier)
                .testTag(WizardTags.BAR)
        ) {
            if (showWords) Row(Modifier.fillMaxWidth().height(48.dp).align(Alignment.TopCenter), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                words.forEach { w ->
                    val label = if (insulin) units(w.amount) else "${w.amount.roundToInt()} " + stringResource(R.string.kusi_calm_unit_g)
                    StartWord(label, chosen?.index == w.index, ink, if (insulin) 96.dp else 72.dp) { onWord(w) }
                }
            }
            val gripInk = if (touching) ink else c.text3
            val fills = if (insulin) MagnitudePips.fills(scale.value(index), scale.maxValue) else emptyList()
            Canvas(
                Modifier
                    .fillMaxSize()
                    .semantics {
                        contentDescription = a11yName
                        stateDescription = stateText
                        progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..scale.maxIndex.toFloat().coerceAtLeast(1f), steps = (scale.maxIndex - 1).coerceAtLeast(0))
                        // one TalkBack adjust = one step, never a jump (R10-8)
                        setProgress { target ->
                            val d = sign(target - index).toInt()
                            if (d != 0) onStep(d)
                            true
                        }
                    }
                    .testTag(WizardTags.GAUGE)
            ) {
                val inset = 8.dp.toPx()
                val gh = (if (touching) 8.dp else 6.dp).toPx()
                val gy = 49.dp.toPx() - gh / 2
                val w = size.width - 2 * inset
                val r = CornerRadius(gh / 2)
                val amber = c.amber
                if (insulin) {
                    val gap = 4.dp.toPx()
                    val n = fills.size.coerceAtLeast(1)
                    val segW = (w - (n - 1) * gap) / n
                    fills.forEachIndexed { i, fl ->
                        val x = inset + i * (segW + gap)
                        drawRoundRect(c.hair2, topLeft = Offset(x, gy), size = Size(segW, gh), cornerRadius = r)
                        if (fl > 0f) drawRoundRect(if (near || wall == Wall.MAX) amber else ink, topLeft = Offset(x, gy), size = Size(segW * fl, gh), cornerRadius = r)
                    }
                } else {
                    val share = if (scale.maxIndex > 0) index.toFloat() / scale.maxIndex else 0f
                    drawRoundRect(c.hair2, topLeft = Offset(inset, gy), size = Size(w, gh), cornerRadius = r)
                    if (share > 0f) drawRoundRect(if (wall == Wall.MAX) amber else ink, topLeft = Offset(inset, gy), size = Size(w * share, gh), cornerRadius = r)
                }
                // the wall: an amber end cap where the value cannot go further
                if (wall == Wall.MAX) drawRoundRect(amber, topLeft = Offset(size.width - inset - 1.5.dp.toPx(), gy + gh / 2 - 7.dp.toPx()), size = Size(3.dp.toPx(), 14.dp.toPx()), cornerRadius = CornerRadius(1.5.dp.toPx()))
                // the grip: three strokes in the middle, where the words were
                if (!showWords) for (k in -1..1) {
                    val x = size.width / 2f + k * 6.dp.toPx()
                    drawLine(gripInk, Offset(x, 16.dp.toPx()), Offset(x, 32.dp.toPx()), strokeWidth = 2.dp.toPx())
                }
            }
        }
        EndZone("+", wall != Wall.MAX, WizardTags.PLUS, stringResource(R.string.kusi_wiz_plus_a11y, stepText)) { onStep(+1) }
    }
}

/** A start word: a button with no box; chosen = the mode ink and a 2 dp underline 4 dp under the baseline */
@Composable
private fun StartWord(label: String, chosen: Boolean, ink: Color, minWidth: Dp, onClick: () -> Unit) {
    val c = LocalCalmColors.current
    val a11y = stringResource(R.string.kusi_wizb_word_a11y, label)
    var baseline by remember { mutableStateOf(0f) }
    Box(
        Modifier
            .widthIn(min = minWidth)
            .height(48.dp)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = a11y
                this.selected = chosen
            }
            .testTag(WizardTags.WORD_PREFIX + label.replace(" ", "_")),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = if (chosen) ink else c.text2, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            onTextLayout = { baseline = it.firstBaseline },
            modifier = if (chosen) Modifier.drawBehind {
                val y = baseline + 4.dp.toPx() + 1.dp.toPx()
                drawLine(ink, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
            } else Modifier
        )
    }
}

/** An end zone: 56 × 64, no box; a touch here is a tap (one step) or a hold (repeat), never a drag */
@Composable
private fun EndZone(label: String, enabled: Boolean, tag: String, a11y: String, onStep: () -> Unit) {
    val c = LocalCalmColors.current
    Box(
        Modifier
            .size(width = SheetBMetrics.END, height = SheetBMetrics.BAR)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    // X4: one step at once, then after 500 ms one every 200 ms; a moving finger is still a press, never a drag
                    onStep()
                    var steps = 1
                    while (true) {
                        val wait = if (steps == 1) ValueBarRules.REPEAT_DELAY_MS else ValueBarRules.REPEAT_MS
                        val lifted = withTimeoutOrNull(wait) {
                            while (true) {
                                val e = awaitPointerEvent()
                                e.changes.forEach { if (it.positionChanged()) it.consume() }
                                if (e.changes.none { it.id == down.id && it.pressed }) break
                            }
                            true
                        }
                        if (lifted == true) break
                        onStep()
                        steps++
                    }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = a11y
                if (!enabled) disabled()
                else onClick {
                    onStep()
                    true
                }
            }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (enabled) c.text2 else c.text3, fontSize = 28.sp, fontWeight = FontWeight.Medium) }
}

// ---------------------------------------------------------------- helper slot (§23.11)

@Composable
private fun HelperSlot(helper: SheetBHelper?, scale: WizardScale, large: Boolean) {
    val c = LocalCalmColors.current
    val (text, amber) = when (helper) {
        null                     -> "" to false
        is SheetBHelper.Wall     -> (if (helper.mode == WizardMode.CARBS) stringResource(R.string.kusi_wiz_wall_carbs, scale.maxIndex) else stringResource(R.string.kusi_wiz_wall_insulin, units(scale.maxValue))) to true
        SheetBHelper.NearMax     -> stringResource(R.string.kusi_wizb_near_max, units(scale.maxValue)) to true
        is SheetBHelper.QuickOff -> stringResource(R.string.kusi_wiz_chips_off, quickOffText(helper.off)) to false
        is SheetBHelper.Range    -> (if (helper.mode == WizardMode.CARBS) stringResource(R.string.kusi_wiz_range_carbs, scale.maxIndex) else stringResource(R.string.kusi_wiz_range_insulin, units(scale.maxValue))) to false
    }
    Box(Modifier.fillMaxWidth().heightIn(min = if (large) SheetBMetrics.HELPER_LARGE else SheetBMetrics.HELPER), contentAlignment = Alignment.Center) {
        if (text.isNotEmpty()) Text(
            wholeTerms(text).replace(": ", ": "), color = if (amber) c.amber else c.text2, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = if (amber) FontWeight.SemiBold else null,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag(if (helper is SheetBHelper.Wall) WizardTags.WALL else WizardTags.HELPER)
        )
    }
}

// ---------------------------------------------------------------- dock (§23.13)

@Composable
private fun SheetDock(page: SheetBPage, mode: WizardMode, index: Int, dock: SheetBDock.Dock, rows: List<SheetBMehr.Row>, onAction: (WizardAction) -> Unit) {
    val c = LocalCalmColors.current
    val lock = remember { SheetBDock.RoleLock() }
    val userKey = Triple(mode, index, page)
    var lastUserKey by remember { mutableStateOf(userKey) }
    val userCaused = userKey != lastUserKey
    SideEffect {
        lock.update(dock, userCaused, nowMs())
        lastUserKey = userKey
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val sub = page != SheetBPage.MAIN
        val mehrA11y = stringResource(R.string.kusi_wizb_mehr_a11y, rows.map { mehrLabel(it) }.joinToString(", "))
        Row(
            Modifier
                .widthIn(min = 96.dp)
                .heightIn(min = SheetBMetrics.PRIMARY)
                .clickable { onAction(if (sub) WizardAction.BackPage else WizardAction.OpenMehr) }
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    if (!sub) contentDescription = mehrA11y
                }
                .testTag(WizardTags.EL_MORE),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(if (sub) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp, contentDescription = null, tint = c.text2, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(if (sub) R.string.kusi_wizb_back else R.string.kusi_calm_more), color = c.text2, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        val text = dockText(dock.label)
        val onClick: (() -> Unit)? = if (dock.enabled) ({
            if (lock.accepts(nowMs())) onAction(if (dock.fingerstick) WizardAction.Fingerstick else WizardAction.Review(dock.handOff))
        }) else null
        SheetBButton(text, dock.style, onClick, Modifier.weight(1f), data = !userCaused && dock.label is SheetBDock.Label.LowCarbsOnly)
    }
}

@Composable
private fun dockText(l: SheetBDock.Label): String = when (l) {
    SheetBDock.Label.Choose          -> stringResource(R.string.kusi_wiz_choose)
    SheetBDock.Label.LetGo           -> stringResource(R.string.kusi_wiz_let_go)
    SheetBDock.Label.Wait            -> stringResource(R.string.kusi_wiz_wait)
    is SheetBDock.Label.Review       -> stringResource(R.string.kusi_ins_review, units(l.insulin))
    is SheetBDock.Label.CarbsEnter   -> stringResource(R.string.kusi_wizb_carbs_enter, l.grams)
    is SheetBDock.Label.LowCarbsOnly -> stringResource(R.string.kusi_wizb_low_carbs_only, l.grams)
    SheetBDock.Label.Fingerstick     -> stringResource(R.string.kusi_wizb_fs_enter)
}

/** B's own button (FlowKit's FlowButton stays untouched): PRIMARY blue, NEUTRAL text fill, DISABLED dashed, words always */
@Composable
private fun SheetBButton(text: String, style: SheetBDock.Style, onClick: (() -> Unit)?, modifier: Modifier, data: Boolean) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(28.dp)
    val (bg, ink) = when (style) {
        SheetBDock.Style.PRIMARY  -> c.blue to FlowColors.onBlue(c)
        SheetBDock.Style.NEUTRAL  -> c.text to c.surface
        SheetBDock.Style.DISABLED -> c.surface to c.text2
    }
    val enabled = onClick != null && style != SheetBDock.Style.DISABLED
    val review = stringResource(R.string.kusi_ins_review_a11y, text)
    val off = stringResource(R.string.kusi_wizb_disabled_a11y, text)
    val roleChanged = stringResource(R.string.kusi_wizb_role_changed_a11y, text)
    Box(
        modifier
            .heightIn(min = SheetBMetrics.PRIMARY)
            .clip(shape)
            .background(bg)
            .then(if (style == SheetBDock.Style.DISABLED) Modifier.dashedBorder(c.hair2, 28.dp) else Modifier)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics {
                role = Role.Button
                contentDescription = when {
                    !enabled                          -> off
                    style == SheetBDock.Style.PRIMARY -> review
                    data                              -> roleChanged
                    else                              -> text
                }
                if (data) liveRegion = LiveRegionMode.Polite
                if (!enabled) disabled()
            }
            .wizShape("primary_" + style.name.lowercase())
            .testTag(WizardTags.EL_PRIMARY)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) { FitText(text, ink, 17.sp, minSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = TextAlign.Center) }
}

// ---------------------------------------------------------------- Mehr (§23.14)

@Composable
private fun mehrLabel(r: SheetBMehr.Row): String = when (r) {
    is SheetBMehr.Row.LowInsulin  -> stringResource(R.string.kusi_wizb_low_insulin_row, units(r.insulin))
    SheetBMehr.Row.WithoutGlucose -> stringResource(R.string.kusi_ins_no_meter)
    SheetBMehr.Row.How            -> stringResource(R.string.kusi_wizb_how)
    SheetBMehr.Row.Exact          -> stringResource(R.string.kusi_wizb_exact)
    is SheetBMehr.Row.CarbsOnly   -> stringResource(R.string.kusi_wizb_carbs_only_row, r.grams)
    is SheetBMehr.Row.Correction  -> stringResource(R.string.kusi_wizb_correction_row, units(r.insulin))
    SheetBMehr.Row.Adjust         -> stringResource(R.string.kusi_wizb_adjust)
    SheetBMehr.Row.Pen            -> stringResource(R.string.kusi_wiz_pen)
    SheetBMehr.Row.FullCalculator -> stringResource(R.string.kusi_wizb_full_calc)
}

private fun mehrTag(r: SheetBMehr.Row): String = WizardTags.MEHR_ROW_PREFIX + when (r) {
    is SheetBMehr.Row.LowInsulin  -> "low_insulin"
    SheetBMehr.Row.WithoutGlucose -> "without_glucose"
    SheetBMehr.Row.How            -> "how"
    SheetBMehr.Row.Exact          -> "exact"
    is SheetBMehr.Row.CarbsOnly   -> "carbs_only"
    is SheetBMehr.Row.Correction  -> "correction"
    SheetBMehr.Row.Adjust         -> "adjust"
    SheetBMehr.Row.Pen            -> "pen"
    SheetBMehr.Row.FullCalculator -> "full_calculator"
}

private fun mehrAction(r: SheetBMehr.Row, grams: Int): WizardAction = when (r) {
    is SheetBMehr.Row.LowInsulin  -> WizardAction.Review(WizardHandOff.Calculator(grams))
    SheetBMehr.Row.WithoutGlucose -> WizardAction.WithoutGlucose
    SheetBMehr.Row.How            -> WizardAction.Details
    SheetBMehr.Row.Exact          -> WizardAction.Exact
    is SheetBMehr.Row.CarbsOnly   -> WizardAction.Review(WizardHandOff.CarbsOnly(r.grams))
    is SheetBMehr.Row.Correction  -> WizardAction.Review(WizardHandOff.correction())
    SheetBMehr.Row.Adjust         -> WizardAction.Adjust
    SheetBMehr.Row.Pen            -> WizardAction.Pen
    SheetBMehr.Row.FullCalculator -> WizardAction.FullCalculator
}

/** A text row: icon 20 dp, 16 dp, the label 16 sp, a chevron; no box and no divider */
@Composable
private fun MehrRow(r: SheetBMehr.Row, grams: Int, onAction: (WizardAction) -> Unit, large: Boolean) {
    val c = LocalCalmColors.current
    val blue = r is SheetBMehr.Row.LowInsulin || r is SheetBMehr.Row.Correction
    val icon = when (r) {
        is SheetBMehr.Row.LowInsulin, is SheetBMehr.Row.Correction -> Icons.Filled.InvertColors
        SheetBMehr.Row.WithoutGlucose -> Icons.Filled.SensorsOff
        SheetBMehr.Row.How            -> Icons.Filled.Calculate
        SheetBMehr.Row.Exact          -> Icons.Filled.Edit
        is SheetBMehr.Row.CarbsOnly   -> Icons.Filled.Restaurant
        SheetBMehr.Row.Adjust         -> Icons.Filled.Tune
        SheetBMehr.Row.Pen            -> Icons.Filled.Edit
        SheetBMehr.Row.FullCalculator -> Icons.Outlined.GridView
    }
    val label = mehrLabel(r)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (large) SheetBMetrics.ROW_LARGE else SheetBMetrics.ROW)
            .clickable { onAction(mehrAction(r, grams)) }
            .semantics(mergeDescendants = true) { role = Role.Button }
            .testTag(mehrTag(r)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (blue) c.blue else c.text2, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Text(label.replace(" · ", " · "), color = if (blue) c.blue else c.text, fontSize = 16.sp, fontWeight = if (blue) FontWeight.SemiBold else null, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.text3, modifier = Modifier.size(20.dp))
    }
}

/** A scrolling middle with the flow's "more below" chevron */
@Composable
private fun ScrollMiddle(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalCalmColors.current
    val scroll = rememberScrollState()
    Box(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll), content = content)
        if (scroll.canScrollForward) Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(36.dp)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c.surface.copy(alpha = 0f), c.surface)))
                .testTag(FlowTags.MORE_BELOW),
            contentAlignment = Alignment.BottomCenter
        ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = c.text2, modifier = Modifier.size(24.dp)) }
    }
}

// ---------------------------------------------------------------- So rechnet AAPS: sum first (§23.14)

@Composable
private fun SumFirstDetails(state: CalmHomeState, wiz: WizardDialogUiState, line: WizardReasons.Line, mode: WizardMode, grams: Int, large: Boolean, onAction: (WizardAction) -> Unit) {
    val c = LocalCalmColors.current
    val unit = unitWord()
    val carbsShown = if (mode == WizardMode.CARBS) grams else 0
    val result = units(wiz.insulinAfterConstraints)
    Column(Modifier.fillMaxWidth().testTag(WizardTags.DETAILS_PANEL)) {
        Spacer(Modifier.height(8.dp))
        Text(
            if (carbsShown > 0) stringResource(R.string.kusi_wizb_sum_for, result, carbsShown) else stringResource(R.string.kusi_wizb_sum_now, result),
            color = c.blue, fontSize = cappedSp(28f), fontWeight = FontWeight.SemiBold, lineHeight = cappedSp(32f), modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(10.dp))
        val rows = WizardReasons.details(line, wiz)
        val bg = if (wiz.isMgdl) "${wiz.bg.roundToInt()}" else WidgetLogic.decimal(wiz.bg, 1)
        val target = if (wiz.isMgdl) "${wiz.targetBGHigh.roundToInt()}" else WidgetLogic.decimal(wiz.targetBGHigh, 1)
        val isf = if (wiz.isMgdl) "${wiz.isf.roundToInt()}" else WidgetLogic.decimal(wiz.isf, 1)
        var first = true
        val percent = line.percent
        val scaledTerms = setOf(WizardReasons.Term.CARBS, WizardReasons.Term.GLUCOSE, WizardReasons.Term.TREND, WizardReasons.Term.COB)
        var subtotalShown = false
        rows.forEach { r ->
            if (percent != null && !subtotalShown && r.term !in scaledTerms) {
                SubtotalRow(rows.filter { it.term in scaledTerms }.sumOf { it.value }, percent)
                subtotalShown = true
            }
            val sub = when (r.term) {
                WizardReasons.Term.CARBS    -> stringResource(R.string.kusi_wizb_d_carbs_sub, wiz.carbs, WidgetLogic.decimal(wiz.ic, if (wiz.ic % 1.0 == 0.0) 0 else 1), unit)
                WizardReasons.Term.GLUCOSE  -> stringResource(if (wiz.insulinFromBG >= 0) R.string.kusi_wizb_d_glucose_above else R.string.kusi_wizb_d_glucose_below, bg, target, isf)
                WizardReasons.Term.ACTIVE   -> stringResource(R.string.kusi_wizb_d_active_sub, unitsNumber(wiz.insulinFromBolusIOB), unitsNumber(wiz.insulinFromBasalIOB))
                WizardReasons.Term.ROUNDING -> stringResource(R.string.kusi_wizb_d_rounding_sub, unitsNumber(wiz.bolusStep) + "-" + unit)
                else                        -> null
            }
            EquationRow(if (first && r.value >= 0) "" else if (r.value < 0) "−" else "+", abs(r.value), detailWord(r.term), sub)
            first = false
        }
        if (percent != null && !subtotalShown && rows.isNotEmpty()) SubtotalRow(rows.filter { it.term in scaledTerms }.sumOf { it.value }, percent)
        if (line.raw < 0.0) {
            EquationRow("=", line.shownSum, "→ " + units(0.0), null, negative = true)
            Text(
                stringResource(R.string.kusi_wizb_d_carbs_eq, WidgetLogic.decimal(line.carbsEquivalent, 1)), color = c.text2, fontSize = 14.sp, lineHeight = 19.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        } else {
            EquationRow("=", line.total, "", null, strong = true)
            line.capped?.let { Text(stringResource(R.string.kusi_wizb_d_capped, units(it)), color = c.amber, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp)) }
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.kusi_wiz_details_title), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        val counted = buildList {
            if (wiz.useBg) add(stringResource(R.string.kusi_wiz_d_glucose))
            if (wiz.useIOB) add(stringResource(R.string.kusi_wiz_d_iob))
            if (wiz.useTrend) add(stringResource(R.string.kusi_wiz_d_trend))
            if (wiz.useCOB) add(stringResource(R.string.kusi_wiz_d_cob))
            if (wiz.hasTempTarget && wiz.useTT) add(stringResource(R.string.kusi_wiz_d_tt))
        }
        val notCounted = buildList {
            if (!wiz.useBg) add(stringResource(R.string.kusi_wiz_d_glucose))
            if (!wiz.useIOB) add(stringResource(R.string.kusi_wiz_d_iob) + " " + units(state.facts.iob))
            if (!wiz.useTrend) add(stringResource(R.string.kusi_wiz_d_trend) + (state.hero.arrow?.let { a -> trendGlyph(a).takeIf { it.isNotEmpty() }?.let { " $it" } } ?: ""))
            if (!wiz.useCOB && wiz.currentCOB >= 1.0) add(stringResource(R.string.kusi_wiz_d_cob) + " ${wiz.currentCOB.roundToInt()} " + stringResource(R.string.kusi_calm_unit_g))
            if (wiz.hasTempTarget && !wiz.useTT) add(stringResource(R.string.kusi_wiz_d_tt))
        }
        if (counted.isNotEmpty()) CountedRow(stringResource(R.string.kusi_wiz_d_counted), counted.joinToString(", "), c.text)
        if (notCounted.isNotEmpty()) CountedRow(stringResource(R.string.kusi_wiz_d_not_counted), notCounted.joinToString(", "), c.text)
        Spacer(Modifier.height(6.dp))
        if (mode == WizardMode.CARBS) MehrRow(SheetBMehr.Row.Adjust, grams, onAction, large)
        MehrRow(SheetBMehr.Row.FullCalculator, grams, onAction, large)
    }
}

@Composable
private fun detailWord(t: WizardReasons.Term): String = stringResource(
    when (t) {
        WizardReasons.Term.CARBS      -> R.string.kusi_wizb_w_carbs
        WizardReasons.Term.GLUCOSE    -> R.string.kusi_wizb_w_glucose
        WizardReasons.Term.TREND      -> R.string.kusi_wizb_w_trend
        WizardReasons.Term.COB        -> R.string.kusi_wizb_w_cob
        WizardReasons.Term.MORE       -> R.string.kusi_wizb_w_trend
        WizardReasons.Term.CORRECTION -> R.string.kusi_wizb_w_correction
        WizardReasons.Term.ACTIVE     -> R.string.kusi_wizb_w_active
        WizardReasons.Term.ROUNDING   -> R.string.kusi_wizb_d_rounding
    }
)

/** One row of the sum: the sign in 16 dp, the amount right-aligned in 88 dp, the word and its sub-line */
@Composable
private fun EquationRow(sign: String, amount: Double, word: String, sub: String?, strong: Boolean = false, negative: Boolean = false) {
    val c = LocalCalmColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(sign, color = c.text2, fontSize = 16.sp, modifier = Modifier.width(16.dp))
        Text(
            (if (negative && amount < 0) "−" else "") + units(abs(amount)), color = if (strong) c.blue else c.text, fontSize = 16.sp,
            fontWeight = if (strong) FontWeight.SemiBold else null, style = TextStyle(fontFeatureSettings = "tnum"), textAlign = TextAlign.End, maxLines = 1,
            modifier = Modifier.widthIn(min = 88.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (word.isNotEmpty()) Text(word, color = c.text, fontSize = 16.sp)
            sub?.let { Text(wholeTerms(it), color = c.text2, fontSize = 13.sp, lineHeight = 17.sp) }
        }
    }
}

@Composable
private fun SubtotalRow(scaledSum: Double, percent: Int) {
    EquationRow("=", scaledSum * percent / 100.0, stringResource(R.string.kusi_wizb_d_subtotal, percent), null)
}

@Composable
private fun CountedRow(label: String, value: String, ink: Color) {
    val c = LocalCalmColors.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = c.text2, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.width(112.dp))
        Text(value, color = ink, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
    }
}
