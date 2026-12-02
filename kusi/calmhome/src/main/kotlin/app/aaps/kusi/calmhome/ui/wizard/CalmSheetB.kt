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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dialpad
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import app.aaps.kusi.calmhome.model.wizard.SheetBCues
import app.aaps.kusi.calmhome.model.wizard.SheetBDock
import app.aaps.kusi.calmhome.model.wizard.SheetBEntry
import app.aaps.kusi.calmhome.model.wizard.SheetBGeometry
import app.aaps.kusi.calmhome.model.wizard.SheetBHelper
import app.aaps.kusi.calmhome.model.wizard.SheetBLive
import app.aaps.kusi.calmhome.model.wizard.SheetBMehr
import app.aaps.kusi.calmhome.model.wizard.SheetBOpening
import app.aaps.kusi.calmhome.model.wizard.SheetBPage
import app.aaps.kusi.calmhome.model.wizard.StartValueRules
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

    private var sessions = 0

    /** a new open sheet: a new session (the sheet's height starts calm and grows only while this session lasts) */
    fun open(entry: SheetBEntry): CalmWizardView = CalmWizardView(CalmWizardVariant.ONE_SHEET, SheetBOpening.tab(entry), 0, entry = entry, session = ++sessions)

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

/** §23.4; the number element's sizes are [SheetBType] (§23.30) */
private object SheetBMetrics {

    val HEADER = 48.dp
    val HEADER_LARGE = 56.dp
    val BAR = 64.dp
    val END = 56.dp
    val HELPER = 20.dp
    val HELPER_LARGE = 24.dp
    val PRIMARY = 56.dp
    val ROW = 56.dp
    val ROW_LARGE = 60.dp
}

// ---------------------------------------------------------------- the frame: where the sheet sits (§23.5)

/**
 * Places the sheet (§23.5) and draws its page. The sheet's top is the calm top (the whole hero of Calm home stays
 * visible) until a state needs more room; then it takes the content's height, its top in the home's empty band above
 * the hero, or full height, 8 dp under the capsule. The placement belongs to the open sheet ([CalmWizardView.session]):
 * it grows only, a tab switch, a word or a step never resets it, and leaving a page is the one way back (§23.29 F3).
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
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // what each page of this open sheet needs (dp): grow only, for as long as the sheet is open (a pass before Calm
        // home is measured does not count: its placement is a guess)
        val needs = remember(view.session, view.heroBottom != null) { mutableStateMapOf<SheetBPage, Float>() }
        val placement = sheetBPlacement(maxHeight.value, view, needs)
        val top by animateDpAsState(placement.top.dp, tween(200), label = "calm_wiz_b_top")
        FlowFrame(
            onBack = { onAction(if (view.page != SheetBPage.MAIN) WizardAction.BackPage else WizardAction.Close) },
            edge = FlowEdge.NONE, sheetTop = top, scrim = SheetBColors.scrim(c)
        ) {
            CalmSheetBBody(state, wiz, view, quick, onAction, bar, placement, needs)
        }
    }
}

/**
 * Where the sheet sits for this open sheet ([CalmWizardView.session]) on a screen [screenH] dp high (§23.5): the calm
 * top until a page needs more ([needs]), grow only, leaving a page the one way back. The home's measured anchors are in
 * [view] (the wired host takes them from Calm home's screen, the render test measures them).
 */
@Composable
internal fun sheetBPlacement(
    screenH: Float, view: CalmWizardView, needs: Map<SheetBPage, Float>,
    /** KUSI: calm wizard (build 1615, §25.2 decision 5): the wired sheet passes [SheetBGeometry.AIR_MAX_WIRED] */
    airMax: Float = SheetBGeometry.AIR_MAX
): SheetBGeometry.Placement {
    val bands = SheetBGeometry.bands(LocalDensity.current.fontScale)
    // the home behind it is an input: when its hero moves (a low arrives), the sheet is placed anew with the same needs
    val home = listOf(screenH, bands, view.heroBottom, view.capsuleBottom, view.belowHeroTop, view.heroTop)
    var placed by remember(view.session, home) { mutableStateOf<SheetBGeometry.Placement?>(null) }
    var lastPage by remember(view.session) { mutableStateOf(view.page) }
    val wanted = SheetBGeometry.place(
        screenH, view.heroBottom, view.capsuleBottom, bands, needed = needs[view.page] ?: 0f, page = view.page, belowHeroTop = view.belowHeroTop, heroTop = view.heroTop,
        airMax = airMax
    )
    val leaving = lastPage != view.page && view.page == SheetBPage.MAIN
    val placement = placed?.let { SheetBGeometry.next(it, wanted, leavingPage = leaving) } ?: wanted
    SideEffect {
        placed = placement
        lastPage = view.page
    }
    return placement
}

/** The sheet's content inside a [FlowFrame] whose top is [placement]'s; reports each page's need into [needs] (grow only) */
@Composable
internal fun ColumnScope.CalmSheetBBody(
    state: CalmHomeState,
    wiz: WizardDialogUiState,
    view: CalmWizardView,
    quick: QuickAmountRules.State,
    onAction: (WizardAction) -> Unit,
    bar: ValueBar?,
    placement: SheetBGeometry.Placement,
    needs: MutableMap<SheetBPage, Float>,
    wired: SheetBWired? = null,
    /** wired: today's S3 panel for the Anpassen page */
    adjust: (@Composable () -> Unit)? = null
) {
    val density = LocalDensity.current
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp().value }
    Box(Modifier.fillMaxWidth().weight(1f).testTag(WizardTags.B_SHEET)) {
        CalmSheetB(state, wiz, view, quick, onAction, bar, placement = placement.kind, chrome = SheetBGeometry.CHROME + navBottom, wired = wired, adjust = adjust) { page, need ->
            if (need > (needs[page] ?: 0f) + 0.5f) needs[page] = need
        }
    }
}

/**
 * KUSI: calm wizard (wired, build 1614). What the live host gives the sheet in place of the prototype's stand-ins
 * (wiring plan §2): every value is the flow's own (controller, stock view model, Calm home), none is recomputed.
 */
@Immutable
internal data class SheetBWired(
    /** the insulin scale's top: `maxBolusEffective()` = min(max bolus, hard limit), the source Own and Quick use */
    val maxBolus: Double,
    /** the pump step the own amount is floored with */
    val bolusStep: Double,
    /** N7: AAPS's hard limit is the lower of the two, so the wall words name it (not "dein Max-Bolus") */
    val hardLimit: Boolean = false,
    /** the calculator's result is for the grams, inputs and reading on screen ([SheetBLive.resultCurrent]) */
    val resultCurrent: Boolean,
    /** the calculator needs a fingerstick first (`needsFingerstickNow()`) */
    val glucoseMissing: Boolean,
    /** Calm home's low rule: the red card (a warning, never a lock) */
    val low: Boolean,
    /** in a low the carbs tab's primary is the carbs-only route (the stock carbs dialog is there) */
    val lowCarbsOnly: Boolean,
    /** what keeps the primary off ([SheetBLive.gate]) */
    val gate: SheetBLive.Gate,
    /** the start word the insulin value came from, while it is offered at that value (R3); null = none */
    val word: QuickWords.Word?,
    /** the flow's own lines for the cue zone: (text, amber): a refusal or expiry notice, "AAPS dialogs only", the pod */
    val lines: List<Pair<String, Boolean>>,
    /** the rows whose route this phone has */
    val carbsOnly: Boolean,
    val fullCalculator: Boolean,
    val pen: Boolean,
    /** bar, words, tabs and keys count (R5: not before the init, not while preparing, not after close) */
    val open: Boolean,
    /**
     * dosing review R10-3: what keeps Mehr's calculator rows ("Insulin … prüfen", "Korrektur … prüfen") off, from 1613's
     * primary ([SheetBLive.calcRowGate]); a gate draws them off with its words, null leaves them out
     */
    val calcRows: SheetBLive.Gate? = SheetBLive.Gate.Open,
    /** KUSI: calm wizard (build 1615, R11-7): a withheld start value's reason, while the value is the untouched 0 */
    val startWhy: StartValueRules.Why? = null,
    /** the value is the untouched start value ("Startwert aus den Einstellungen", the hand-off [WizardHandOff.Start]) */
    val startShown: Boolean = false
)

// ---------------------------------------------------------------- the sheet

@Composable
private fun CalmSheetB(
    state: CalmHomeState,
    wiz: WizardDialogUiState,
    view: CalmWizardView,
    quick: QuickAmountRules.State,
    onAction: (WizardAction) -> Unit,
    bar: ValueBar?,
    placement: SheetBGeometry.Kind,
    chrome: Float,
    wired: SheetBWired? = null,
    adjust: (@Composable () -> Unit)? = null,
    onNeed: (SheetBPage, Float) -> Unit
) {
    val coversHero = placement != SheetBGeometry.Kind.CALM
    val mode = view.mode ?: WizardMode.CARBS
    // wired: the insulin scale's top is the flow's effective max bolus (min with the hard limit, N7), not the view model's
    val scale = if (mode == WizardMode.CARBS) WizardScale.carbs(wiz.maxCarbs)
    else WizardScale.insulin(wired?.maxBolus ?: wiz.maxBolus, wired?.bolusStep ?: wiz.bolusStep)
    var liveIndex by remember(bar) { mutableIntStateOf(bar?.index ?: 0) }
    var liveTouching by remember(bar) { mutableStateOf(false) }
    // wired: the value is the host's (the carbs field, the session's amount: one source, R5); Genau never clamps (R4)
    val exactIndex = if (wired == null) view.exactText?.let { exactIndex(it, scale) } else null
    val index = when {
        wired != null -> if (bar != null && liveTouching) liveIndex else view.index
        else          -> exactIndex ?: if (bar != null) liveIndex else view.index
    }
    val touching = if (bar != null) liveTouching else view.editing
    val settled = !touching && view.settled
    val low = wired?.low ?: (app.aaps.kusi.calmhome.model.insulin.FlowLowWarning.source(state.hero.range, null) != null)
    val lowDock = wired?.lowCarbsOnly ?: low
    // wired: the flow's own rule (old, missing or flagged glucose, a typed BG not in the field); "Ohne Glukose" is the
    // view model's glucose switch itself (R5), never a flag of the sheet's
    val withoutGlucose = if (wired != null) !wiz.useBg else view.withoutGlucose
    val sensorMissing = wired?.glucoseMissing ?: InsulinFlowModel.sensorMissing(wiz)
    val glucoseMissing = wired?.glucoseMissing ?: (sensorMissing && !view.withoutGlucose)
    // the prototype's host: the fixture's result is for the reading on screen unless the frame says otherwise. Wired: the
    // reading and the grams are checked by [SheetBLive.resultCurrent] (§23.29 W2, W4, hook H9); a result that is not
    // current has no grams, so it is "…"
    val shownGlucoseAt = if (wired != null) 0L else state.meta.ageMinutes?.let { state.now - it * 60_000L }
    val resultGlucoseAt = if (wired != null) 0L else view.resultGlucoseAt ?: shownGlucoseAt
    val resultCarbs = if (wired != null) wiz.carbs.takeIf { wired.resultCurrent } else wiz.carbs.takeIf { wiz.initialized && wiz.hasResult }
    val slot = if (mode == WizardMode.CARBS) IeSlot.of(
        grams = index, touching = touching, settled = settled, resultCarbs = resultCarbs, insulin = wiz.insulinAfterConstraints,
        sensorMissing = sensorMissing, withoutGlucose = withoutGlucose, resultGlucoseAt = resultGlucoseAt, shownGlucoseAt = shownGlucoseAt
    ) else null
    // §23.29 F4: "Rechner jetzt" only for the 0-g answer of the newest reading, never the carbs tab's 45-g answer
    val calcNow = if (mode == WizardMode.INSULIN) QuietText.calcNow(
        wiz.initialized, wiz.hasResult, resultCarbs, wiz.insulinAfterConstraints, sensorMissing, withoutGlucose, resultGlucoseAt, shownGlucoseAt
    ) else null
    val words = if (mode == WizardMode.CARBS) QuickWords.carbs(scale) else QuickWords.insulin(quick, scale)
    // wired: the word the session recorded (R3), only while it is offered at this value; else none (an own amount)
    val word = if (wired != null && mode == WizardMode.INSULIN) wired.word?.takeIf { it.index == index } else QuickWords.chosen(words, index)
    // wired (build 1615): §25.2 decision 2 ("Nur KH eintragen" leads in a low, also at 0 g); R11-4 (the untouched start
    // value hands off as Start, never as an own amount); UX review F1 ("Fingerstich eingeben" with old glucose, also at 0 g)
    val dock = SheetBDock.of(
        mode, scale, index, touching, settled, slot, lowDock, glucoseMissing, word, wired?.gate ?: SheetBLive.Gate.Open,
        lowAtZero = wired != null, start = wired?.startShown == true && mode == WizardMode.INSULIN && !touching,
        fingerstickAtZero = wired != null
    )
    val line = WizardReasons.of(wiz, state.facts.iob)
    val quiet = if (mode == WizardMode.CARBS) QuietText.carbs(slot ?: IeSlot.Pending, line, state.facts.lastBolus != null, coversHero)
    else QuietText.insulin(calcNow ?: QuietText.CalcNow.Pending, state.facts.lastBolus != null, coversHero, start = wired?.startShown == true && !touching)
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
        onAction(WizardAction.QuickWord(w.index, w.nominal))
        bar?.let {
            it.set(w.index, nowMs())
            liveIndex = it.index
        }
    }
    val hasResult = SheetBMehr.hasResult(mode, slot, calcNow) && !glucoseMissing
    // wired (R10-3): the calculator rows follow 1613's primary: off with its words, or left out (null)
    val calcGate = if (wired != null) wired.calcRows else SheetBLive.Gate.Open
    val mehrRows = SheetBMehr.rows(
        mode, if (mode == WizardMode.CARBS) index else 0, slot, lowDock, glucoseMissing && mode == WizardMode.CARBS,
        hasResult = hasResult, correction0g = SheetBMehr.correction0g(mode, slot, calcNow),
        carbsOnly = wired?.carbsOnly ?: true, fullCalculator = wired?.fullCalculator ?: true, pen = wired?.pen ?: true
    ).filter { calcGate != null || !it.isCalculator() }
    // R2: the rows' amounts get the dock's lockout too: a row whose amount changed without the user (a new reading, the
    // IOB) ignores taps for SheetBDock.ROLE_LOCK_MS
    val rowLock = remember { SheetBDock.RoleLock() }
    val userKey = Triple(mode, index, view.page)
    var lastRowKey by remember { mutableStateOf(userKey) }
    // R11-5: a value the code set (a start value applied or taken back) is never the user's change
    var lastRowAuto by remember { mutableIntStateOf(view.autoSeq) }
    SideEffect {
        rowLock.update(mehrRows, userCaused = userKey != lastRowKey && view.autoSeq == lastRowAuto, now = nowMs())
        lastRowKey = userKey
        lastRowAuto = view.autoSeq
    }
    val onRow: (WizardAction) -> Unit = { a -> if (a !is WizardAction.Review || rowLock.accepts(nowMs())) onAction(a) }
    val plain = wired != null
    val number: @Composable () -> Unit = {
        NumberElement(mode, scale, index, slot, quiet, state, exact = view.page == SheetBPage.EXACT, exactText = view.exactText, touching = touching, low = low)
    }
    val dockRow: @Composable () -> Unit = {
        SheetDock(view.page, mode, index, dock, mehrRows, onAction, plain, autoSeq = view.autoSeq)
    }
    val large = LocalDensity.current.fontScale >= 1.15f
    // wired (build 1615, §25.2 decision 10): at font 1,15 and up falling fast is said in the helper line only (amber, one
    // line, no extra height), not as a cue on the insulin tab
    val fallingFast = SheetBCues.insulinFallingFast(state.meta.deltaMgdl, low)
    val fallingLarge = wired != null && large && fallingFast
    val d = LocalDensity.current
    val type = LocalSheetBType.current
    var headerH by remember { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        SheetHeader(mode, view.page, onAction, Modifier.onSizeChanged { headerH = it.height })
        when (view.page) {
            SheetBPage.MAIN, SheetBPage.EXACT -> {
                // the air: the cue zone sits in it, 8 dp under the header and 12 dp above the number (§23.12).
                // UX review M1: the sizes are this page's own (Genau and the main page share this branch): a keypad's
                // height measured on Genau never counts as the main page's need, so the sheet comes back to its main top
                var cueH by remember(view.page) { mutableIntStateOf(0) }
                var otherH by remember(view.page) { mutableIntStateOf(0) }
                var lowerH by remember(view.page) { mutableIntStateOf(0) }
                val fallingCue = mode == WizardMode.INSULIN && fallingFast && !fallingLarge
                val cues = cueList(state, wiz, mode, slot, low, glucoseMissing, view.page, fallingCue, wired?.lines.orEmpty()) { onAction(WizardAction.Choose(WizardMode.CARBS)) }
                // §23.29 F3: the other tab's cues, measured only (never drawn, never read): both tabs size the air for
                // the larger stack, so a tab switch in a low never changes the sheet's height
                val other = if (mode == WizardMode.CARBS) WizardMode.INSULIN else WizardMode.CARBS
                val otherCues = if (view.page == SheetBPage.MAIN) cueList(
                    state, wiz, other, if (other == WizardMode.CARBS) IeSlot.NoneNeeded else null, low, glucoseMissing, SheetBPage.MAIN,
                    other == WizardMode.INSULIN && fallingFast && !fallingLarge, wired?.lines.orEmpty(), onLowCarbs = null
                ) else emptyList()
                // calm: the cues sit on the number; when the sheet covers the hero and has room to spare (its top cannot
                // go into the hero), they stand in the middle of the air, not under a band of empty sheet (§23.29 F6)
                // wired (build 1615, §25.2 decision 9): the warning card right under the tabs, in every state (one
                // predictable place; TalkBack reads the warnings before the number)
                val cueAlign = when {
                    wired != null -> Alignment.TopCenter
                    coversHero    -> Alignment.Center
                    else          -> Alignment.BottomCenter
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    if (otherCues.isNotEmpty()) CueStack(otherCues, Modifier.align(cueAlign).alpha(0f).clearAndSetSemantics { }) { otherH = it }
                    if (cues.isNotEmpty()) CueStack(cues, Modifier.align(cueAlign).testTag(WizardTags.CUE)) { cueH = it }
                }
                // measured at its natural height, also while the sheet is still too small for it
                Column(Modifier.fillMaxWidth().wrapContentHeight(align = Alignment.Bottom, unbounded = true).onSizeChanged { lowerH = it.height }) {
                    number()
                    Spacer(Modifier.height(type.barGap))
                    if (view.page == SheetBPage.EXACT) {
                        CalmKeypad(separator = mode == WizardMode.INSULIN, onKey = { onAction(WizardAction.Key(it)) }, modifier = Modifier.wizShape("keypad").testTag(WizardTags.EL_CONTROL))
                    } else {
                        BareValueBar(scale, index, touching, words, word, onStep, onWord, bar, haptic, hardLimit = wired?.hardLimit == true, startShown = view.startShown && !touching) {
                            bar?.let {
                                liveIndex = it.index
                                liveTouching = it.touching
                                // wired: the host takes the value (and may refuse it: the bar then goes back, R5)
                                if (wired != null) onAction(WizardAction.Bar(it.index, it.touching))
                            }
                        }
                    }
                    HelperSlot(
                        SheetBHelper.of(
                            scale, index, quick, view.page, carbsAnswer = (slot as? IeSlot.Number)?.insulin, maxBolus = wired?.maxBolus ?: wiz.maxBolus, fallingCue = fallingCue,
                            fallingLarge = fallingLarge, startWhy = wired?.startWhy?.takeIf { !touching }, startShown = wired?.startShown == true && !touching
                        ),
                        scale, large, hardLimit = wired?.hardLimit == true, mmol = state.hero.mmol
                    )
                    Spacer(Modifier.height(16.dp))
                    dockRow()
                    Spacer(Modifier.height(12.dp))
                }
                val hasCue = cues.isNotEmpty()
                val hasOther = otherCues.isNotEmpty()
                // what this page needs, read in composition (a measured size recomposes), reported after every
                // composition (also for a new open sheet or a new home); the frame keeps the largest, so it never loops
                val px = { v: Int -> with(d) { v.toDp().value } }
                val needNow = if (headerH > 0 && lowerH > 0) {
                    SheetBGeometry.need(px(headerH), px(lowerH), listOfNotNull(if (hasCue) px(cueH) else null, if (hasOther) px(otherH) else null), chrome)
                } else null
                val page = view.page
                SideEffect { needNow?.let { onNeed(page, it) } }
            }

            SheetBPage.MEHR, SheetBPage.DETAILS, SheetBPage.ADJUST -> {
                ScrollMiddle(Modifier.weight(1f)) {
                    when (view.page) {
                        SheetBPage.MEHR   -> {
                            // wired (UX review M3): in a low the page keeps one red line; the main page's card is not here
                            if (wired != null && low) MehrLowLine(state)
                            Spacer(Modifier.height(4.dp))
                            number()
                            Spacer(Modifier.height(type.mehrGap))
                            mehrRows.forEach { r ->
                                MehrRow(r, if (mode == WizardMode.CARBS) index else 0, onRow, large, plain, gate = if (r.isCalculator()) calcGate ?: SheetBLive.Gate.Open else SheetBLive.Gate.Open)
                            }
                        }

                        // today's S3 (EntryScreens.AdjustPanel), inert while the sheet is not open (R10-1); its "Fertig"
                        // is the page's way back
                        SheetBPage.ADJUST -> adjust?.invoke()
                        else              -> SumFirstDetails(state, wiz, line, mode, index, large, current = hasResult, onAction = onAction)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                // wired (UX review F2, dosing review R10-1): Anpassen has no "… prüfen". Its inputs change the dose, so the
                // way on is "Fertig" back to the main page, where the number and its summing reasons are on screen
                if (view.page != SheetBPage.ADJUST || adjust == null) dockRow()
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** The cue zone's stack, aligned to the air's bottom, never clipped by it (the sheet grows instead); [onHeight] gets its natural height with the margins */
@Composable
private fun CueStack(cues: List<Cue>, modifier: Modifier, onHeight: (Int) -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .wrapContentHeight(align = Alignment.Bottom, unbounded = true)
            .onSizeChanged { onHeight(it.height) }
            .padding(top = 8.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { cues.forEach { it() } }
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
private fun SheetHeader(mode: WizardMode, page: SheetBPage, onAction: (WizardAction) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalCalmColors.current
    val large = LocalDensity.current.fontScale >= 1.15f
    Row(
        modifier.fillMaxWidth().height(if (large) SheetBMetrics.HEADER_LARGE else SheetBMetrics.HEADER).testTag(WizardTags.EL_HEADER),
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
                SheetBPage.ADJUST  -> stringResource(R.string.kusi_wizb_adjust)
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

/** One underline tab: the icon and the label, ≥ 12 dp from the tab's edges; the selected one has the 3 dp line under exactly the icon and the label (§23.29 F10) */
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
            Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp).onSizeChanged { groupW = it.width },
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
                .padding(start = 12.dp)
                .width(with(d) { groupW.toDp() })
                .height(3.dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(ink)
                .wizShape("tab_underline")
        )
    }
}

// ---------------------------------------------------------------- cue zone (§23.12)

private typealias Cue = @Composable () -> Unit

/**
 * The cue zone's items for [mode] (§23.12). [onLowCarbs]: the insulin tab's red card carries "Kohlenhydrate eintragen ›"
 * (the whole card is the target, §23.29 F8); null = the card without the action (the measured copy of the other tab).
 * [fallingCue]: the insulin tab's amber "Glukose fällt schnell" (§23.29 F7).
 */
@Composable
private fun cueList(
    state: CalmHomeState, wiz: WizardDialogUiState, mode: WizardMode, slot: IeSlot?, low: Boolean, glucoseMissing: Boolean, page: SheetBPage, fallingCue: Boolean,
    lines: List<Pair<String, Boolean>>,
    onLowCarbs: (() -> Unit)?
): List<Cue> {
    val list = mutableListOf<Cue>()
    // wired: the flow's own words first (a refused or expired confirm, "AAPS dialogs only", the pod), as 1613 shows them
    lines.forEach { (text, amber) -> list += { FlowLine(text, amber) } }
    if (low) list += {
        Box(Modifier.wizShape("low_card")) {
            if (mode == WizardMode.INSULIN) {
                FlowLowWarning(
                    state, null, FlowLowBody.FIXED, action = stringResource(R.string.kusi_wizb_low_to_carbs), onAction = onLowCarbs
                )
            } else FlowLowWarning(state, null, if (wiz.useBg) FlowLowBody.SHEET else FlowLowBody.SHEET_NO_GLUCOSE)
        }
    }
    if (glucoseMissing) list += { OldGlucoseCard(state, body = mode == WizardMode.CARBS) }
    if (mode == WizardMode.CARBS && page == SheetBPage.MAIN) {
        val hints = hintTexts(state, wiz)
        if (hints.isNotEmpty() && slot !is IeSlot.Pending) list += { HintsLineB(hints) }
    }
    if (fallingCue) list += { HintsLineB(listOf(stringResource(R.string.kusi_wizb_falling_fast))) }
    return list
}

/** §23.12: today's chips (KH aktiv only from 1 g, IOB not counted goes to the quiet text) plus "Glukose fällt schnell" */
@Composable
private fun hintTexts(state: CalmHomeState, wiz: WizardDialogUiState): List<String> {
    val chips = InsulinFlowModel.chips(wiz).filter { it !is InsulinFlowModel.Chip.IobNotCounted && (it !is InsulinFlowModel.Chip.CobCounted || wiz.currentCOB >= 1.0) }
    // "80 %" alone says nothing: "Rechner auf 80 %" (§23.29 F9)
    val texts = chips.map { if (it is InsulinFlowModel.Chip.Percentage) stringResource(R.string.kusi_wizb_hint_percent, it.percent) else chipText(it) }.toMutableList()
    val delta = state.meta.deltaMgdl
    if (!wiz.useTrend && delta != null && delta <= KusiConfirmBuilder.FALLING_FAST_MGDL) texts += stringResource(R.string.kusi_wizb_falling_fast_hint)
    return texts
}

/** wired: one of the flow's own lines in the cue zone (1613's notice and reason words) */
@Composable
private fun FlowLine(text: String, amber: Boolean) {
    val c = LocalCalmColors.current
    Text(
        text, color = if (amber) c.amber else c.text2, fontSize = 14.sp, fontWeight = if (amber) FontWeight.SemiBold else null, lineHeight = 18.sp,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag(WizardTags.FLOW_LINE)
    )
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
    mode: WizardMode, scale: WizardScale, index: Int, slot: IeSlot?, quiet: QuietText.Model, state: CalmHomeState, exact: Boolean, exactText: String?, touching: Boolean,
    low: Boolean
) {
    val pending = slot == IeSlot.Pending
    val type = LocalSheetBType.current
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { if (!pending && !touching) liveRegion = LiveRegionMode.Polite }
            .testTag(WizardTags.EL_NUMBER),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (mode == WizardMode.CARBS) CarbsNumberLine(index, slot ?: IeSlot.Pending, exact, exactText, low)
        else InsulinNumberLine(scale.value(index), exact, exactText)
        // §23.30: air between the number and its reasons (the number line and the gap to the bar give the dp back: the band keeps its height)
        Spacer(Modifier.height(type.gap))
        QuietTextView(quiet, state)
    }
}

/**
 * "🍴 45 g → 💧 4,00 IE": the arrow at 34 % of the width, the grams right-aligned before it, the insulin slot after it.
 * In a low (§23.29 F1) the calculator's answer is said in quiet words ("💧 Rechner: 0,45 IE"), so the grams and the
 * strong "Nur 15 g KH eintragen" outrank it; the sum stays under it and the insulin path is Mehr's first row.
 */
@Composable
private fun CarbsNumberLine(grams: Int, slot: IeSlot, exact: Boolean, exactText: String?, low: Boolean) {
    val c = LocalCalmColors.current
    val type = LocalSheetBType.current
    val large = LocalDensity.current.fontScale >= 1.15f
    val gramsInk = if (grams > 0 || exact) c.text else c.text3
    Layout(
        modifier = Modifier.fillMaxWidth().heightIn(min = if (large) type.numberLineLarge else type.numberLine).testTag(WizardTags.NUMBER_LINE),
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Restaurant, contentDescription = null, tint = c.text2, modifier = Modifier.size(type.forkDp).alignBottomToBaseline())
                Spacer(Modifier.width(4.dp))
                val size = cappedSp(type.gramsSp)
                Text(
                    if (exact) (exactText ?: "").ifEmpty { "0" } else "$grams", color = gramsInk, fontSize = size, lineHeight = size, fontWeight = type.gramsWeight,
                    style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1,
                    modifier = Modifier.alignByBaseline().then(if (exact) Modifier.fieldMarks(c.text) else Modifier).testTag(WizardTags.GRAMS)
                )
                // Genau: the caret stands 3 dp after the digits, so the unit keeps 8 dp (§23.29 F11)
                Spacer(Modifier.width(if (exact) 8.dp else 2.dp))
                val gram = stringResource(R.string.kusi_wizb_gram_spoken)
                Text(stringResource(R.string.kusi_calm_unit_g), color = c.text2, fontSize = type.gramsUnitSp.sp, modifier = Modifier.alignByBaseline().semantics { contentDescription = gram })
            }
            // the arrow is a pause for TalkBack, not a word
            Text("→", color = c.text3, fontSize = type.arrowSp.sp, modifier = Modifier.semantics { contentDescription = "," })
            IeSlotView(slot, low)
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
private fun IeSlotView(slot: IeSlot, low: Boolean) {
    val c = LocalCalmColors.current
    val pending = stringResource(R.string.kusi_wizb_pending_a11y)
    when (slot) {
        is IeSlot.Number      -> if (low) SlotWords(stringResource(R.string.kusi_wizb_low_calc, units(slot.insulin)), Icons.Filled.InvertColors)
        else Row(Modifier.testTag(WizardTags.IE_SLOT)) { IeNumber(slot.insulin, c.blue) }
        IeSlot.Pending        -> Text("…", color = c.text3, fontSize = cappedSp(LocalSheetBType.current.pendingSp), modifier = Modifier.testTag(WizardTags.IE_SLOT).semantics { contentDescription = pending })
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

/** drop · number · "IE", in [ink], sized by [SheetBType] (§23.30: 50 sp Medium, "IE" 20 sp Medium 6 dp after it); 2 decimals always */
@Composable
private fun RowScope.IeNumber(insulin: Double, ink: Color, exactText: String? = null) {
    val type = LocalSheetBType.current
    Icon(Icons.Filled.InvertColors, contentDescription = null, tint = LocalCalmColors.current.blue, modifier = Modifier.size(type.dropDp).align(Alignment.CenterVertically))
    Spacer(Modifier.width(4.dp))
    val size = cappedSp(type.heroSp)
    val text = exactText ?: unitsNumber(insulin)
    Text(
        text, color = ink, fontWeight = type.heroWeight, maxLines = 1,
        style = TextStyle(fontSize = size, lineHeight = size, fontFeatureSettings = "tnum"),
        modifier = Modifier.alignByBaseline().then(if (exactText != null) Modifier.fieldMarks(ink) else Modifier).testTag(WizardTags.HERO_NUMBER)
    )
    Spacer(Modifier.width(if (exactText != null) 8.dp else type.unitGap))
    val spoken = stringResource(R.string.kusi_wizb_unit_spoken)
    Text(
        unitWord(), color = ink.copy(alpha = ink.alpha * type.unitAlpha), fontSize = type.unitSp.sp, fontWeight = type.unitWeight,
        modifier = Modifier.alignByBaseline().semantics { contentDescription = spoken }
    )
}

/** The insulin tab: one big number, centred, blue (text3 at 0,00) */
@Composable
private fun InsulinNumberLine(amount: Double, exact: Boolean, exactText: String?) {
    val c = LocalCalmColors.current
    val type = LocalSheetBType.current
    val large = LocalDensity.current.fontScale >= 1.15f
    Row(
        Modifier.heightIn(min = if (large) type.numberLineLarge else type.numberLine).testTag(WizardTags.NUMBER_LINE),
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

/** A fact or a label of the quiet text stays whole: its words are glued (NBSP); lines break only between parts (§23.29 F5) */
private fun glued(s: String): String = s.replace(" ", WizardReasons.NBSP)

/** A helper or a sub-line: words glued, a break only after ": ", ", " and " · " or before " + " (never inside a term) */
private fun wholeTerms(s: String): String = glued(s).replace(" · ", " · ").replace(", ", ", ").replace(" + ", " + ")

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
 * One quiet text: the reasons, then the facts (§23.8). When all of it fits on one line it is one line; else the reasons
 * keep their own lines and the facts follow on new lines, packed: as many whole facts as fit on a line, joined by
 * " · " (§23.29 F5: no line ends or starts with "·"). It wraps over 3 reserved lines and is never cut (V4).
 */
@Composable
private fun QuietTextView(model: QuietText.Model, state: CalmHomeState) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val type = LocalSheetBType.current
    // §23.30: the amounts of the sum in one quiet colour, marked by their weight (before: text ink)
    val amountStyle = SpanStyle(color = if (type.amountsQuiet) c.text2 else c.text, fontWeight = type.amountWeight)
    val words = reasonWords()
    val iob = units(state.facts.iob)
    val last = state.facts.lastBolus
    val sep = AnnotatedString(" · ", SpanStyle(color = c.text2))
    // the reasons: the summing line (one paragraph that breaks only before an operator) or the insulin tab's two parts
    val reasonParts: List<AnnotatedString> = when (val r = model.reasons) {
        QuietText.Reasons.None   -> emptyList()
        is QuietText.Reasons.Sum -> listOf(buildAnnotatedString {
            WizardReasons.pieces(r.line, words).forEach { p ->
                when (p.kind) {
                    WizardReasons.PieceKind.TERM   -> {
                        val a = p.amount?.replace(" ", WizardReasons.NBSP)
                        val at = a?.let { p.text.indexOf(it) } ?: -1
                        if (a == null || at < 0) withStyle(SpanStyle(color = c.text2)) { append(p.text) }
                        else {
                            withStyle(SpanStyle(color = c.text2)) { append(p.text.substring(0, at)) }
                            withStyle(amountStyle) { append(a) }
                            withStyle(SpanStyle(color = c.text2)) { append(p.text.substring(at + a.length)) }
                        }
                    }

                    WizardReasons.PieceKind.CAPPED -> withStyle(SpanStyle(color = c.amber, fontWeight = FontWeight.SemiBold)) { append(p.text) }
                    else                           -> withStyle(SpanStyle(color = c.text2)) { append(p.text) }
                }
            }
        })

        is QuietText.Reasons.Own -> {
            val calc = when (val n = r.calcNow) {
                QuietText.CalcNow.NoInsulin   -> stringResource(R.string.kusi_wiz_calc_now_none)
                is QuietText.CalcNow.Amount   -> stringResource(R.string.kusi_wiz_calc_now, units(n.insulin))
                QuietText.CalcNow.NeedGlucose -> stringResource(R.string.kusi_wizb_calc_now_no_bg)
                QuietText.CalcNow.Pending     -> stringResource(R.string.kusi_wizb_calc_now_wait)
            }
            // UX review F4 (build 1615): the untouched start value says where it comes from, the amount stays as drawn
            listOf(AnnotatedString(glued(stringResource(if (r.start) R.string.kusi_wizb_start_label else R.string.kusi_wizb_own_label))), AnnotatedString(glued(calc)))
        }
    }
    val sumLine = model.reasons is QuietText.Reasons.Sum
    // the facts, worded the same on both tabs (§23.29 F12: "Letzter Bolus")
    val factParts: List<AnnotatedString> = model.facts.map { fact ->
        val (t, ink) = when (fact) {
            QuietText.Fact.GLUCOSE         -> (state.hero.glucoseMgdl?.let { g ->
                (f.glucose(g, state.hero.mmol) + if (state.hero.kind != HeroKind.STALE && !state.hero.arrowGrey) " " + trendGlyph(state.hero.arrow) else "").trim()
            } ?: "–") to c.text

            QuietText.Fact.IOB             -> stringResource(R.string.kusi_wizb_iob, iob) to c.text2
            QuietText.Fact.IOB_NOT_COUNTED -> stringResource(R.string.kusi_wizb_not_counted, iob) to c.amber
            QuietText.Fact.LAST_BOLUS      -> stringResource(R.string.kusi_wizb_last_bolus, units(last!!.amount), agoText(last.at, state.now)) to c.text2
            QuietText.Fact.NO_BOLUS        -> stringResource(R.string.kusi_wizb_no_bolus) to c.text2
        }
        AnnotatedString(glued(t), SpanStyle(color = ink))
    }
    val style = TextStyle(fontSize = type.quietSp.sp, lineHeight = type.quietLineSp.sp, textAlign = TextAlign.Center, color = c.text2)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxW = constraints.maxWidth
        fun fits(t: AnnotatedString): Boolean = measurer.measure(t, style, softWrap = false, maxLines = 1).size.width <= maxW
        fun join(parts: List<AnnotatedString>): AnnotatedString = parts.reduce { a, b -> a + sep + b }
        val all = reasonParts + factParts
        val lines: List<AnnotatedString> = when {
            all.isEmpty()                    -> emptyList()
            fits(join(all))                  -> listOf(join(all))
            // the summing line wraps by itself (only before an operator); the insulin tab's parts are packed
            sumLine                          -> reasonParts + QuietText.packLines(factParts, ::join, ::fits)
            else                             -> QuietText.packLines(reasonParts, ::join, ::fits) + QuietText.packLines(factParts, ::join, ::fits)
        }
        val text = if (lines.isEmpty()) AnnotatedString("") else lines.reduce { a, b -> a + AnnotatedString("\n") + b }
        Text(text, style = style, minLines = 3, modifier = Modifier.fillMaxWidth().testTag(WizardTags.QUIET))
    }
}

// ---------------------------------------------------------------- the bare value bar (§23.10)

/** §23.29 F2: the bar's rows: the gauge line on top, the start words (or the grip while touched) under it */
private object BarRows {
    val GAUGE_Y = 12.dp
    val WORDS_TOP = 16.dp
    val WORDS = 48.dp
    val INSET = 8.dp
}

/**
 * No box: the − and + end zones (tap or hold only, never a drag), the gauge (a line, segmented for insulin, amber from
 * 0,8 × max) and under it the start words whenever the finger is up (§23.29 F2): the carbs words centred at their values
 * (they read as the scale they are), the insulin words as one centred row "0,50 IE · 1,00 IE" (0,50 and 1,00 are 19 dp
 * apart on six segments, so they never pose as ticks). While the finger is on, the grip shows in their place. The track
 * zone is the only drag surface; the digits never are (V3).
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
    hardLimit: Boolean = false,
    /** KUSI: calm wizard (build 1615): the value is the untouched start value (TalkBack: ", Startwert") */
    startShown: Boolean = false,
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
    val showWords = QuickWords.visible(words, touching)
    val stepText = if (scale.mode == WizardMode.CARBS) "1 " + stringResource(R.string.kusi_calm_unit_g) else units(scale.step)
    Row(Modifier.fillMaxWidth().height(SheetBMetrics.BAR).testTag(WizardTags.EL_CONTROL), verticalAlignment = Alignment.CenterVertically) {
        EndZone("−", wall != Wall.MIN, WizardTags.MINUS, stringResource(R.string.kusi_wiz_minus_a11y, stepText)) { onStep(-1) }
        val a11yName = stringResource(if (insulin) R.string.kusi_wiz_bar_insulin_a11y else R.string.kusi_wiz_bar_carbs_a11y)
        val range = if (insulin) stringResource(if (hardLimit) R.string.kusi_wizb_range_hard else R.string.kusi_wiz_range_insulin, units(scale.maxValue))
        else stringResource(R.string.kusi_wiz_range_carbs, scale.maxIndex)
        val now = if (insulin) units(scale.value(index)) else stringResource(R.string.kusi_wiz_grams_a11y, index)
        val stateText = stringResource(R.string.kusi_wiz_bar_state_a11y, now, range) +
            (if (startShown) ", " + stringResource(R.string.kusi_wizb_start_a11y) else "")
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(if (bar != null) Modifier.barGestures(bar, haptic, onChange) else Modifier)
                .testTag(WizardTags.BAR)
        ) {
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
                val inset = BarRows.INSET.toPx()
                val gh = (if (touching) 8.dp else 6.dp).toPx()
                val gy = BarRows.GAUGE_Y.toPx() - gh / 2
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
                // the grip: three strokes in the middle, where the words are, only while the finger is on
                if (!showWords && touching) for (k in -1..1) {
                    val x = size.width / 2f + k * 6.dp.toPx()
                    val y0 = (BarRows.WORDS_TOP + 16.dp).toPx()
                    drawLine(gripInk, Offset(x, y0), Offset(x, y0 + 16.dp.toPx()), strokeWidth = 2.dp.toPx())
                }
            }
            if (showWords) {
                val wordsModifier = Modifier.fillMaxWidth().padding(top = BarRows.WORDS_TOP).height(BarRows.WORDS)
                if (insulin) Row(wordsModifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    words.forEachIndexed { i, w ->
                        if (i > 0) Text("·", color = c.text3, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 4.dp).clearAndSetSemantics { })
                        StartWord(units(w.amount), chosen?.index == w.index, ink, 72.dp) { onWord(w) }
                    }
                } else ValueWords(wordsModifier, words.map { QuickWords.share(it, scale) }) {
                    words.forEach { w ->
                        StartWord("${w.amount.roundToInt()}\u00A0" + stringResource(R.string.kusi_calm_unit_g), chosen?.index == w.index, ink, 48.dp) { onWord(w) }
                    }
                }
            }
        }
        EndZone("+", wall != Wall.MAX, WizardTags.PLUS, stringResource(R.string.kusi_wiz_plus_a11y, stepText)) { onStep(+1) }
    }
}

/**
 * The carbs words, each centred where its value sits on the gauge (the gauge's inset on both sides), its touch box
 * kept inside the track
 */
@Composable
private fun ValueWords(modifier: Modifier, shares: List<Float>, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val width = constraints.maxWidth
        val inset = BarRows.INSET.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val height = constraints.maxHeight.takeIf { it != androidx.compose.ui.unit.Constraints.Infinity } ?: placeables.maxOfOrNull { it.height } ?: 0
        layout(width, height) {
            placeables.forEachIndexed { i, p ->
                val centre = inset + ((width - 2 * inset) * shares.getOrElse(i) { 0f }).roundToInt()
                p.place((centre - p.width / 2).coerceIn(0, (width - p.width).coerceAtLeast(0)), (height - p.height) / 2)
            }
        }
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

/**
 * KUSI: calm wizard (build 1615, R11-7): a withheld start value's words, one line ("Kein Startwert: Bolus vor 12 Min.").
 * Only reasons with their own words come here; a low, old glucose and the quick-off reasons are said by the sheet's own
 * cue or line (one message, never two).
 */
@Composable
private fun startWhyText(why: StartValueRules.Why, mmol: Boolean): String {
    val f = LocalCalmFormat.current
    val part: String = when (why) {
        StartValueRules.Why.Night            -> return stringResource(R.string.kusi_wizb_start_off_night)
        is StartValueRules.Why.LowBefore     -> stringResource(R.string.kusi_wizb_start_low_before, why.minutes.toInt())
        StartValueRules.Why.Below            -> stringResource(R.string.kusi_wizb_start_below, f.glucose(StartValueRules.BELOW_MGDL, mmol))
        StartValueRules.Why.Falling          -> stringResource(R.string.kusi_wizb_start_falling)
        StartValueRules.Why.IobUnknown       -> stringResource(R.string.kusi_wizb_start_iob_unknown)
        is StartValueRules.Why.Active        -> stringResource(R.string.kusi_wizb_start_iob, units(why.iob))
        StartValueRules.Why.BolusOpen        -> stringResource(R.string.kusi_wizb_start_bolus_open)
        is StartValueRules.Why.RecentBolus   -> if (why.minutes < 1) stringResource(R.string.kusi_wizb_start_bolus_now) else stringResource(R.string.kusi_wizb_start_bolus, why.minutes.toInt())
        is StartValueRules.Why.RecentCarbs   -> if (why.minutes < 1) stringResource(R.string.kusi_wizb_start_carbs_now) else stringResource(R.string.kusi_wizb_start_carbs, why.minutes.toInt())
        StartValueRules.Why.CarbsActive      -> stringResource(R.string.kusi_wizb_start_carbs_active)
        StartValueRules.Why.ZeroTemp         -> stringResource(R.string.kusi_wizb_start_zero_temp)
        StartValueRules.Why.Target           -> stringResource(R.string.kusi_wizb_start_target)
        StartValueRules.Why.Profile          -> stringResource(R.string.kusi_wizb_start_profile)
        is StartValueRules.Why.NearMax       -> stringResource(if (why.hard) R.string.kusi_wizb_start_near_hard else R.string.kusi_wizb_start_near_max)
        is StartValueRules.Why.NotOnStep     -> stringResource(R.string.kusi_wizb_start_step)
        is StartValueRules.Why.AboveMaxCarbs -> stringResource(R.string.kusi_wizb_start_carbs_max, why.max)
        StartValueRules.Why.Late             -> stringResource(R.string.kusi_wizb_start_late)
        // said by the sheet's own cue or line (ownWords = false): never shown here
        StartValueRules.Why.Low, StartValueRules.Why.GlucoseNotFresh, is StartValueRules.Why.Quick, StartValueRules.Why.Dialogs,
        StartValueRules.Why.FallingFast      -> return ""
    }
    return stringResource(R.string.kusi_wizb_start_off, part)
}

@Composable
private fun HelperSlot(helper: SheetBHelper?, scale: WizardScale, large: Boolean, hardLimit: Boolean = false, mmol: Boolean = true) {
    val c = LocalCalmColors.current
    val (text, amber) = when (helper) {
        null                     -> "" to false
        // KUSI: calm wizard (build 1615, R11-7): one line each (they shrink a little before they would wrap: no extra height)
        is SheetBHelper.StartOff -> startWhyText(helper.why, mmol) to false
        SheetBHelper.StartShown  -> stringResource(R.string.kusi_wizb_start_shown) to false
        is SheetBHelper.Wall     -> (if (helper.mode == WizardMode.CARBS) stringResource(R.string.kusi_wiz_wall_carbs, scale.maxIndex)
        else stringResource(if (hardLimit) R.string.kusi_wizb_wall_hard else R.string.kusi_wiz_wall_insulin, units(scale.maxValue))) to true
        is SheetBHelper.NearMax  -> stringResource(if (hardLimit) R.string.kusi_wizb_near_hard else R.string.kusi_wizb_near_max, units(helper.maxBolus)) to true
        // UX review F2 (build 1615): a set start value that is withheld says so, in the same one line
        is SheetBHelper.QuickOff -> when {
            helper.amber && helper.noStart -> stringResource(R.string.kusi_wizb_falling_fast_no_start) to true
            helper.amber                   -> stringResource(R.string.kusi_wizb_falling_fast_quick_off) to true
            helper.short && helper.noStart -> stringResource(R.string.kusi_wizb_quick_off_short_start) to false
            helper.short                   -> stringResource(R.string.kusi_wizb_quick_off_short) to false
            helper.noStart                 -> stringResource(R.string.kusi_wizb_quick_off_start, quickOffText(helper.off)) to false
            else                           -> stringResource(R.string.kusi_wiz_chips_off, quickOffText(helper.off)) to false
        }
        is SheetBHelper.Range    -> (if (helper.mode == WizardMode.CARBS) stringResource(R.string.kusi_wiz_range_carbs, scale.maxIndex)
        else stringResource(if (hardLimit) R.string.kusi_wizb_range_hard else R.string.kusi_wiz_range_insulin, units(scale.maxValue))) to false
    }
    val oneLine = helper is SheetBHelper.StartOff || helper is SheetBHelper.StartShown ||
        (helper as? SheetBHelper.QuickOff)?.let { it.amber || (it.short && it.noStart) } == true
    val tag = when (helper) {
        is SheetBHelper.Wall     -> WizardTags.WALL
        is SheetBHelper.StartOff -> WizardTags.START_OFF
        SheetBHelper.StartShown  -> WizardTags.START_SHOWN
        else                     -> WizardTags.HELPER
    }
    Box(Modifier.fillMaxWidth().heightIn(min = if (large) SheetBMetrics.HELPER_LARGE else SheetBMetrics.HELPER), contentAlignment = Alignment.Center) {
        if (text.isNotEmpty() && oneLine) FitText(
            wholeTerms(text).replace(": ", ": "), if (amber) c.amber else c.text2, 13.sp, minSize = 10.sp, fontWeight = if (amber) FontWeight.SemiBold else null,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag(tag)
        ) else if (text.isNotEmpty()) Text(
            wholeTerms(text).replace(": ", ": "), color = if (amber) c.amber else c.text2, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = if (amber) FontWeight.SemiBold else null,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag(if (helper is SheetBHelper.Wall) WizardTags.WALL else WizardTags.HELPER)
        )
    }
}

// ---------------------------------------------------------------- dock (§23.13)

@Composable
private fun SheetDock(
    page: SheetBPage, mode: WizardMode, index: Int, dock: SheetBDock.Dock, rows: List<SheetBMehr.Row>, onAction: (WizardAction) -> Unit, plain: Boolean = false,
    /** KUSI: calm wizard (build 1615, R11-5): a changed value with a new [autoSeq] was set by the code, not the user */
    autoSeq: Int = 0
) {
    val c = LocalCalmColors.current
    val lock = remember { SheetBDock.RoleLock() }
    val userKey = Triple(mode, index, page)
    var lastUserKey by remember { mutableStateOf(userKey) }
    var lastAuto by remember { mutableIntStateOf(autoSeq) }
    val userCaused = userKey != lastUserKey && autoSeq == lastAuto
    SideEffect {
        lock.update(dock, userCaused, nowMs())
        lastUserKey = userKey
        lastAuto = autoSeq
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val sub = page != SheetBPage.MAIN
        val mehrA11y = stringResource(R.string.kusi_wizb_mehr_a11y, rows.map { mehrLabel(it, plain) }.joinToString(", "))
        // §23.29 F4: at font 1,15 and up the chevron stands over the word, so the primary keeps its words on one line
        val large = LocalDensity.current.fontScale >= 1.15f
        val mehrModifier = Modifier
            .widthIn(min = if (large) 56.dp else 96.dp)
            .heightIn(min = SheetBMetrics.PRIMARY)
            .clickable { onAction(if (sub) WizardAction.BackPage else WizardAction.OpenMehr) }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (!sub) contentDescription = mehrA11y
            }
            .testTag(WizardTags.EL_MORE)
        val mehrIcon = if (sub) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp
        val mehrWord = stringResource(if (sub) R.string.kusi_wizb_back else R.string.kusi_calm_more)
        if (large) Column(mehrModifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(mehrIcon, contentDescription = null, tint = c.text2, modifier = Modifier.size(20.dp))
            Text(mehrWord, color = c.text2, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        } else Row(mehrModifier, verticalAlignment = Alignment.CenterVertically) {
            Icon(mehrIcon, contentDescription = null, tint = c.text2, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(mehrWord, color = c.text2, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        val text = dockText(dock.label, plain)
        val onClick: (() -> Unit)? = if (dock.enabled) ({
            if (lock.accepts(nowMs())) onAction(if (dock.fingerstick) WizardAction.Fingerstick else WizardAction.Review(dock.handOff))
        }) else null
        SheetBButton(text, dock.style, onClick, Modifier.weight(1f), data = !userCaused && dock.label is SheetBDock.Label.LowCarbsOnly, large = large)
    }
}

/** [plain]: the wired build's carbs-only words carry no grams (§23.26-3: the stock carbs dialog opens empty) */
@Composable
private fun dockText(l: SheetBDock.Label, plain: Boolean = false): String = when (l) {
    SheetBDock.Label.Choose          -> stringResource(R.string.kusi_wiz_choose)
    SheetBDock.Label.LetGo           -> stringResource(R.string.kusi_wiz_let_go)
    SheetBDock.Label.Wait            -> stringResource(R.string.kusi_wiz_wait)
    is SheetBDock.Label.Review       -> stringResource(R.string.kusi_ins_review, units(l.insulin))
    is SheetBDock.Label.CarbsEnter   -> stringResource(R.string.kusi_wizb_carbs_enter, l.grams)
    is SheetBDock.Label.LowCarbsOnly -> if (plain) stringResource(R.string.kusi_wizb_carbs_only_plain) else stringResource(R.string.kusi_wizb_low_carbs_only, l.grams)
    SheetBDock.Label.Fingerstick     -> stringResource(R.string.kusi_wizb_fs_enter)
    is SheetBDock.Label.Gated        -> gateText(l.gate)
}

/** The flow's own words for what keeps the primary off (1613's S1 words where it has them) */
@Composable
private fun gateText(g: SheetBLive.Gate): String = when (g) {
    SheetBLive.Gate.Open                -> stringResource(R.string.kusi_wiz_choose)
    SheetBLive.Gate.NotReady            -> stringResource(R.string.kusi_ins_getting_ready)
    SheetBLive.Gate.Checking            -> stringResource(R.string.kusi_ins_checking)
    SheetBLive.Gate.WaitingSmb          -> stringResource(R.string.kusi_ins_waiting_smb)
    SheetBLive.Gate.PodCannotGive       -> stringResource(R.string.kusi_wizb_gate_pod)
    is SheetBLive.Gate.CarbsAboveMax    -> stringResource(R.string.kusi_wizb_gate_carbs_max, g.max)
    is SheetBLive.Gate.QuickOff         -> stringResource(R.string.kusi_ins_quick_off_cell)
    SheetBLive.Gate.OwnOff              -> stringResource(R.string.kusi_wizb_gate_own_off)
}

/** B's own button (FlowKit's FlowButton stays untouched): PRIMARY blue, NEUTRAL text fill, DISABLED dashed, words always */
@Composable
private fun SheetBButton(text: String, style: SheetBDock.Style, onClick: (() -> Unit)?, modifier: Modifier, data: Boolean, large: Boolean) {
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
            .padding(horizontal = if (large) 14.dp else 20.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        // one line, always (§23.29 F4): it shrinks a little before it would wrap; the render audit asserts one line
        FitText(text, ink, 17.sp, minSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.testTag(WizardTags.PRIMARY_TEXT))
    }
}

// ---------------------------------------------------------------- Mehr (§23.14)

@Composable
private fun mehrLabel(r: SheetBMehr.Row, plain: Boolean = false): String = when (r) {
    is SheetBMehr.Row.LowInsulin  -> stringResource(R.string.kusi_wizb_low_insulin_row, units(r.insulin))
    SheetBMehr.Row.WithoutGlucose -> stringResource(R.string.kusi_ins_no_meter)
    SheetBMehr.Row.How            -> stringResource(R.string.kusi_wizb_how)
    SheetBMehr.Row.Exact          -> stringResource(R.string.kusi_wizb_exact)
    is SheetBMehr.Row.CarbsOnly   -> if (plain) stringResource(R.string.kusi_wizb_carbs_only_plain) else stringResource(R.string.kusi_wizb_carbs_only_row, r.grams)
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
    // R2: the row carries the amount it shows; the flow refuses it when the live result differs
    is SheetBMehr.Row.LowInsulin  -> WizardAction.Review(WizardHandOff.Calculator(grams, r.insulin))
    SheetBMehr.Row.WithoutGlucose -> WizardAction.WithoutGlucose
    SheetBMehr.Row.How            -> WizardAction.Details
    SheetBMehr.Row.Exact          -> WizardAction.Exact
    is SheetBMehr.Row.CarbsOnly   -> WizardAction.Review(WizardHandOff.CarbsOnly(r.grams))
    is SheetBMehr.Row.Correction  -> WizardAction.Review(WizardHandOff.Calculator(0, r.insulin))
    SheetBMehr.Row.Adjust         -> WizardAction.Adjust
    SheetBMehr.Row.Pen            -> WizardAction.Pen
    SheetBMehr.Row.FullCalculator -> WizardAction.FullCalculator
}

/** The rows that hand the calculator's answer to today's review (R10-3: they follow its primary) */
private fun SheetBMehr.Row.isCalculator(): Boolean = this is SheetBMehr.Row.LowInsulin || this is SheetBMehr.Row.Correction

/**
 * A text row: icon 20 dp, 16 dp, the label 16 sp, a chevron; no box and no divider. Wired (R10-3): a calculator row
 * whose [gate] is not open is drawn off, with the gate's words under its label and no chevron; a tap does nothing.
 */
@Composable
private fun MehrRow(r: SheetBMehr.Row, grams: Int, onAction: (WizardAction) -> Unit, large: Boolean, plain: Boolean = false, gate: SheetBLive.Gate = SheetBLive.Gate.Open) {
    val c = LocalCalmColors.current
    val off = !gate.open
    val blue = r.isCalculator() && !off
    val icon = when (r) {
        is SheetBMehr.Row.LowInsulin, is SheetBMehr.Row.Correction -> Icons.Filled.InvertColors
        SheetBMehr.Row.WithoutGlucose -> Icons.Filled.SensorsOff
        SheetBMehr.Row.How            -> Icons.Filled.Calculate
        SheetBMehr.Row.Exact          -> Icons.Filled.Dialpad
        is SheetBMehr.Row.CarbsOnly   -> Icons.Filled.Restaurant
        SheetBMehr.Row.Adjust         -> Icons.Filled.Tune
        SheetBMehr.Row.Pen            -> Icons.Filled.Edit
        SheetBMehr.Row.FullCalculator -> Icons.Outlined.GridView
    }
    val label = mehrLabel(r, plain)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (large) SheetBMetrics.ROW_LARGE else SheetBMetrics.ROW)
            .then(if (off) Modifier else Modifier.clickable { onAction(mehrAction(r, grams)) })
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (off) disabled()
            }
            .testTag(mehrTag(r)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (blue) c.blue else if (off) c.text3 else c.text2, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label.replace(" · ", " · "), color = if (blue) c.blue else if (off) c.text2 else c.text, fontSize = 16.sp,
                fontWeight = if (blue) FontWeight.SemiBold else null
            )
            if (off) Text(gateText(gate), color = c.text2, fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.testTag(WizardTags.MEHR_ROW_GATE))
        }
        if (!off) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.text3, modifier = Modifier.size(20.dp))
    }
}

/** UX review M3: in a low, Mehr's one red line ("Glukose tief: 3,6."), the main page's card title in short */
@Composable
private fun MehrLowLine(state: CalmHomeState) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val hero = state.hero
    val value = hero.glucoseMgdl?.let { f.glucose(it, hero.mmol) } ?: "–"
    val urgent = hero.range == app.aaps.kusi.calmhome.model.GlucoseRange.URGENT_LOW
    val text = stringResource(if (urgent) R.string.kusi_calm_insulin_very_low_title else R.string.kusi_calm_insulin_low_title, value)
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp).semantics(mergeDescendants = true) {}.testTag(WizardTags.MEHR_LOW),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = c.red, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(f.keepUnits(text), color = c.red, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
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

/**
 * So rechnet AAPS: the result first, then every term with its sub-line, the sum, the anti-stacking facts (the active
 * insulin is a row or "nicht gezählt", the last bolus a line: §23.29 F1), and what AAPS counts. [current] false (a new
 * reading, a new value) shows "AAPS rechnet …" and no stale sum.
 */
@Composable
private fun SumFirstDetails(
    state: CalmHomeState, wiz: WizardDialogUiState, line: WizardReasons.Line, mode: WizardMode, grams: Int, large: Boolean, current: Boolean, onAction: (WizardAction) -> Unit
) {
    val c = LocalCalmColors.current
    val unit = unitWord()
    val carbsShown = if (mode == WizardMode.CARBS) grams else 0
    val result = units(wiz.insulinAfterConstraints)
    Column(Modifier.fillMaxWidth().testTag(WizardTags.DETAILS_PANEL)) {
        Spacer(Modifier.height(8.dp))
        if (!current) {
            Text(stringResource(R.string.kusi_wiz_wait), color = c.text2, fontSize = 18.sp, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(12.dp))
            DetailsFacts(state)
            Spacer(Modifier.height(6.dp))
            MehrRow(SheetBMehr.Row.FullCalculator, grams, onAction, large)
            return@Column
        }
        Text(
            if (carbsShown > 0) stringResource(R.string.kusi_wizb_sum_for, result, carbsShown) else stringResource(R.string.kusi_wizb_sum_now, result),
            color = c.blue, fontSize = cappedSp(28f), fontWeight = FontWeight.SemiBold, lineHeight = cappedSp(32f), modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(10.dp))
        val rows = WizardReasons.details(line, wiz)
        val bg = if (wiz.isMgdl) "${wiz.bg.roundToInt()}" else WidgetLogic.decimal(wiz.bg, 1)
        // §23.29 W1: the view model leaves targetBGLow/High at 0 (WizardDialogViewModel.kt:526-527); the target the
        // calculator used is bg − insulinFromBG × ISF (exact whenever the glucose term is there, the only time it shows)
        val targetValue = wiz.bg - wiz.insulinFromBG * wiz.isf
        val target = if (wiz.isMgdl) "${targetValue.roundToInt()}" else WidgetLogic.decimal(targetValue, 1)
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
                // the grams the calculator counts now: with Kuchen or Pizza part of them comes later (AAPS's eCarbs, not
                // in this sum), so "45 g ÷ 10" next to 4,00 IE would not add up (found with dosing review R10-4's renders)
                WizardReasons.Term.CARBS    -> {
                    val now = wiz.carbsType.carbsNow(wiz.carbs)
                    val later = wiz.carbsType.eCarbs(wiz.carbs)
                    val sub = stringResource(R.string.kusi_wizb_d_carbs_sub, now, WidgetLogic.decimal(wiz.ic, if (wiz.ic % 1.0 == 0.0) 0 else 1), unit)
                    if (later > 0) sub + " · " + stringResource(R.string.kusi_wizb_d_carbs_later, later) else sub
                }
                WizardReasons.Term.GLUCOSE  -> stringResource(if (wiz.insulinFromBG >= 0) R.string.kusi_wizb_d_glucose_above else R.string.kusi_wizb_d_glucose_below, bg, target, isf)
                // every amount with its unit (§23.29 F1): "Bolus 0,90 IE + Basal 0,35 IE"
                WizardReasons.Term.ACTIVE   -> stringResource(R.string.kusi_wizb_d_active_sub, units(wiz.insulinFromBolusIOB), units(wiz.insulinFromBasalIOB))
                WizardReasons.Term.ROUNDING -> stringResource(R.string.kusi_wizb_d_rounding_sub, unitsNumber(wiz.bolusStep) + "-" + unit)
                else                        -> null
            }
            EquationRow(if (first && r.value >= 0) "" else if (r.value < 0) "−" else "+", abs(r.value), detailWord(r.term), sub)
            first = false
        }
        if (percent != null && !subtotalShown && rows.isNotEmpty()) SubtotalRow(rows.filter { it.term in scaledTerms }.sumOf { it.value }, percent)
        // the anti-stacking facts on this page too: the last bolus (the active insulin is the "aktiv" row or "nicht gezählt" below)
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
        Spacer(Modifier.height(6.dp))
        DetailsFacts(state)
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
        if (counted.isNotEmpty()) CountedRow(stringResource(R.string.kusi_wiz_d_counted), counted.joinToString(", "), c.text, large)
        if (notCounted.isNotEmpty()) CountedRow(stringResource(R.string.kusi_wiz_d_not_counted), notCounted.joinToString(", "), c.text, large)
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
    // the subtotal as shown (two decimals): the rounding row is taken against it, so the rows sum by reading (§23.29 N2)
    EquationRow("=", WizardReasons.detailsSubtotal(scaledSum, percent), stringResource(R.string.kusi_wizb_d_subtotal, percent), null)
}

/** Details' anti-stacking line: "Letzter Bolus 1,00 IE vor 42 Min." / "Heute noch kein Bolus" */
@Composable
private fun DetailsFacts(state: CalmHomeState) {
    val c = LocalCalmColors.current
    val last = state.facts.lastBolus
    val text = if (last != null) stringResource(R.string.kusi_wizb_last_bolus, units(last.amount), agoText(last.at, state.now)) else stringResource(R.string.kusi_wizb_no_bolus)
    Text(wholeTerms(text), color = c.text2, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(start = 28.dp).testTag(WizardTags.DETAILS_FACTS))
}

@Composable
private fun CountedRow(label: String, value: String, ink: Color, large: Boolean) {
    val c = LocalCalmColors.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
        // at font 1,3 "nicht gezählt" keeps one line (§23.29 F12)
        Text(label, color = c.text2, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.width(if (large) 128.dp else 112.dp))
        Text(value, color = ink, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
    }
}
