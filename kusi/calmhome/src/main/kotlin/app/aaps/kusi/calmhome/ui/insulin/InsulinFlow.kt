package app.aaps.kusi.calmhome.ui.insulin

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.SafetyState
import app.aaps.kusi.calmhome.model.SheetGuard
import app.aaps.kusi.calmhome.model.insulin.FlowGlucose
import app.aaps.kusi.calmhome.model.insulin.FlowHomeEvents
import app.aaps.kusi.calmhome.model.insulin.FlowLowWarning
import app.aaps.kusi.calmhome.model.insulin.FlowScreen
import app.aaps.kusi.calmhome.model.insulin.PenLocks
import app.aaps.kusi.calmhome.model.wizard.SheetBEntry
import app.aaps.kusi.calmhome.model.wizard.SheetBGeometry
import app.aaps.kusi.calmhome.model.wizard.SheetBOpening
import app.aaps.kusi.calmhome.model.wizard.SheetBPage
import app.aaps.kusi.calmhome.model.wizard.SheetBStart
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.nav.CalmActions
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmSheetAnchors
import app.aaps.kusi.calmhome.ui.wizard.CalmSheetBBody
import app.aaps.kusi.calmhome.ui.wizard.CalmWizardHost
import app.aaps.kusi.calmhome.ui.wizard.CalmWizardSession
import app.aaps.kusi.calmhome.ui.wizard.SheetBColors
import app.aaps.kusi.calmhome.ui.wizard.SyncBar
import app.aaps.kusi.calmhome.ui.wizard.WizardAction
import app.aaps.kusi.calmhome.ui.wizard.sheetBPlacement
import app.aaps.kusi.calmhome.ui.wizard.view
import app.aaps.kusi.calmhome.ui.wizard.wired
import kotlinx.coroutines.Dispatchers

/**
 * KUSI: insulin flow (FINAL_SPEC S1–S9). Calm home's insulin sheet: the stock calculator first, quick amounts, own
 * amount, pen dose and carbs only, then one confirm with a hold. Every amount goes through the stock paths
 * ([InsulinFlowController], [InsulinFlowBackend]); this composable shows the screens and turns home events into exits
 * ([FlowHomeEvents]). Leaving it in any way discards the prepared id ([InsulinFlowController.close] on dispose).
 *
 * @param onClose closes the sheet (CalmHome); the controller discards on dispose
 * @param onCarbs the stock carbs dialog (Carbs only, Carbs eaten): navigates and closes
 * @param onCalculator the stock calculator ("Full AAPS calculator ›")
 * @param front KUSI: calm wizard (build 1614). The first screen: the calm sheet B "Ein Blatt" or 1613's keypad (the
 *   setting "Insulin: first screen", read once when the sheet opens). Every other screen (own amount, pen, confirm, hold,
 *   outcome, lock view) is the same in both
 * @param openOn KUSI: calm wizard. How the calm sheet was opened: a tap opens it on [firstTab], the hold on the other tab
 * @param firstTab KUSI: calm wizard (build 1615). The setting "Insulin-Blatt öffnet mit" (Kohlenhydrate by default); in a
 *   low or with old or missing glucose the sheet opens on Kohlenhydrate whatever it says ([SheetBOpening.carbsFirst]).
 *   Decided once when the sheet opens
 * @param start KUSI: calm wizard (build 1615). The two start values (settings "Startwert …"), read once when the sheet
 *   opens; the calm sheet applies the opening tab's one only while its rules allow it (dosing review R11). 1613's keypad
 *   uses neither
 */
@Composable
fun InsulinFlow(
    state: CalmHomeState,
    hooks: InsulinFlowHooks,
    onClose: () -> Unit,
    onCarbs: (() -> Unit)?,
    onCalculator: (() -> Unit)?,
    anyAmountAllowed: Boolean = true,
    front: CalmActions.InsulinEntry = CalmActions.InsulinEntry.KEYPAD,
    openOn: SheetBEntry = SheetBEntry.TAP,
    firstTab: WizardMode = WizardMode.CARBS,
    start: SheetBStart = SheetBStart()
) {
    val controller = remember { InsulinFlowController(hooks.backend, hooks.scope, Dispatchers.Main.immediate, hooks.monoMs) }
    // KUSI: calm wizard: the first screen is fixed for the open sheet (a changed setting never swaps an open screen)
    val calmFront = remember { front == CalmActions.InsulinEntry.CALM }
    DisposableEffect(controller) { onDispose { controller.close() } }
    // build panel §15: in Calm home's low the quick row comes before the keypad. Its place is fixed when the sheet opens
    // (dosing review R9-3): a reading that crosses the LOW line while the sheet is open moves no key and no pill; the red
    // line still follows every reading. Display only
    val quickRowFirst = remember { FlowLowWarning.source(state.hero.range, null) != null }
    val screen by controller.screen.collectAsState()
    val wiz by controller.wizard.state.collectAsState()
    // the typed fields: read here so every key recomposes the screens
    val carbsText by controller.carbsText.collectAsState()
    val fsText by controller.fingerstickText.collectAsState()
    // read so a confirmed far fingerstick, the fingerstick focus and its hand-over recompose (the controller reads them)
    controller.farConfirmedFor.collectAsState().value
    controller.fingerstickFocused.collectAsState().value
    controller.fingerstickUsed.collectAsState().value
    val ownText by controller.ownText.collectAsState()
    val ownTt by controller.ownEatingSoon.collectAsState()
    val penText by controller.penText.collectAsState()
    val penOffset by controller.penOffsetMin.collectAsState()
    val penOther by controller.penOther.collectAsState()
    val penList by controller.penInsulins.collectAsState()
    val penIndex by controller.penInsulinIndex.collectAsState()

    // the home facts, every tick (live locks and the 9-min glucose rule)
    val now = hooks.backend.now()
    controller.home = InsulinFlowController.Home(
        insulin = state.insulin,
        penAvailability = state.flow.penAvailability,
        deltaMgdl = state.flow.deltaMgdl,
        bgMgdl = state.flow.bgMgdl,
        bgTimestamp = state.flow.bgTimestamp,
        mmol = state.flow.mmol,
        needsFingerstick = FlowGlucose.needsFingerstick(state.flow, state.insulin, now),
        anyAmountAllowed = anyAmountAllowed
    )

    // ---- home events → exits (ENGINEERING_PLAN §4.4); CalmHome closes every sheet on a new URGENT and on ON_STOP
    val pen = controller.onPenPath()
    val availability = if (pen) state.flow.penAvailability else state.insulin
    val lock = (availability as? InsulinAvailability.Locked)?.reason
    LaunchedEffect(lock) {
        if (lock != null) {
            val action = FlowHomeEvents.decide(controller.step(), FlowHomeEvents.Event.Locked, pen, true, controller.calculatorEntry(), controller.sensorBased())
            if (controller.apply(action, lock, bolusStarted = lock == InsulinLock.BOLUS_RUNNING)) onClose()
        }
    }
    val guards = SheetGuard.states(state)
    var lastGuards by remember { mutableStateOf(guards) }
    LaunchedEffect(guards) {
        val started = guards - lastGuards
        lastGuards = guards
        for (s in started) {
            val penNow = controller.onPenPath()
            val penLocked = state.flow.penAvailability is InsulinAvailability.Locked
            val action = FlowHomeEvents.decide(controller.step(), FlowHomeEvents.Event.Guard(s), penNow, penLocked, controller.calculatorEntry(), controller.sensorBased())
            val shownLock = ((if (penNow) state.flow.penAvailability else state.insulin) as? InsulinAvailability.Locked)?.reason ?: lockFor(s)
            if (controller.apply(action, shownLock, bolusStarted = s == SafetyState.ROW_BOLUS)) {
                onClose()
                break
            }
        }
    }

    val carbsNav: (() -> Unit)? = onCarbs?.let { go -> { onClose(); go() } }
    val calcNav: (() -> Unit)? = onCalculator?.let { go -> { onClose(); go() } }
    // ---- KUSI: calm wizard B, wired: one session per open sheet; its host maps the sheet's actions to this controller
    // build 1615: the tab it opens on and the start values are decided once, at the open (a changed setting or reading
    // never moves an open sheet to another tab)
    val session = remember {
        CalmWizardSession(
            openOn, nextCalmSession(),
            initialMode = SheetBOpening.tab(openOn, firstTab, SheetBOpening.carbsFirst(state.hero.range, state.flow, state.insulin, now)),
            start = if (calmFront) start else SheetBStart(),
            openedAt = hooks.monoMs()
        )
    }
    val host = remember(controller, session) { CalmWizardHost(controller, session, onClose, carbsNav, calcNav, hooks.monoMs) }
    // code review F5: the host keeps this composition's newest callbacks (the wired rows use the same ones)
    SideEffect { host.update(onClose, carbsNav, calcNav) }
    val fingerstickNow = controller.needsFingerstickNow()
    LaunchedEffect(fingerstickNow) { if (!fingerstickNow) session.fingerstick = false }
    // the calm sheet on the calculator screen and while its prepare runs; 1613's S1-F while a fingerstick is typed there
    val onCalmSheet = calmFront && !(session.fingerstick && fingerstickNow) && when (val s = screen) {
        is FlowScreen.Entry     -> true
        is FlowScreen.Preparing -> s.from is FlowScreen.Entry
        else                    -> false
    }

    val back: () -> Unit = {
        val s = screen
        when {
            // KUSI: calm wizard: Back on a page of the sheet is that page's way back; on the main page it closes
            s is FlowScreen.Entry && onCalmSheet                        -> host.act(if (session.page != SheetBPage.MAIN) WizardAction.BackPage else WizardAction.Close)
            // and on 1613's fingerstick field it returns to the sheet
            s is FlowScreen.Entry && calmFront && session.fingerstick -> session.fingerstick = false
            else                                                         -> when (s) {
                is FlowScreen.Entry   -> if (s.sub != FlowScreen.Entry.Sub.CALC) controller.showCalc() else onClose()
                is FlowScreen.Own, is FlowScreen.Pen -> controller.backToEntry()
                is FlowScreen.Confirm -> controller.cancelConfirm()
                // back where the request came from; the late result is discarded when it arrives
                is FlowScreen.Preparing -> controller.cancelPreparing()
                else                  -> onClose()
            }
        }
    }
    val edge = when (val s = screen) {
        is FlowScreen.Pen        -> FlowEdge.PEN
        is FlowScreen.Confirm    -> if (s.intent.isPen) FlowEdge.PEN else if (s.prepared.offeredInsulin == 0.0) FlowEdge.NONE else FlowEdge.PUMP
        is FlowScreen.Committing -> if (s.intent.isPen) FlowEdge.PEN else FlowEdge.PUMP
        else                     -> FlowEdge.NONE
    }
    val penFromLock: () -> Unit = { hooks.penGate { controller.penFromLock() } }
    val screens: @Composable ColumnScope.() -> Unit = {
        when (val s = screen) {
            is FlowScreen.Entry      -> EntryScreen(state, controller, s, wiz, carbsText, fsText, onClose, carbsNav, calcNav, anyAmountAllowed, quickRowFirst)
            is FlowScreen.Own        -> OwnScreen(state, controller, s, wiz, ownText, ownTt, hooks.ttAllowed, back)
            is FlowScreen.Pen        -> PenScreen(state, controller, s, penText, penOffset, penOther, penList, penIndex, back)
            is FlowScreen.Preparing  -> when (val from = s.from) {
                is FlowScreen.Own -> OwnScreen(state, controller, from, wiz, ownText, ownTt, hooks.ttAllowed, back)
                is FlowScreen.Pen -> PenScreen(state, controller, from, penText, penOffset, penOther, penList, penIndex, back)
                else              -> EntryScreen(state, controller, FlowScreen.Entry(), wiz, carbsText, fsText, onClose, carbsNav, calcNav, anyAmountAllowed, quickRowFirst)
            }

            is FlowScreen.Confirm    -> ConfirmScreen(state, controller, s, wiz)
            is FlowScreen.Committing -> CommittingScreen(state, s)
            is FlowScreen.Outcome    -> OutcomeScreen(state, s, onClose)
            is FlowScreen.LockView   -> {
                // F8: the live lock (it may change or clear while the view is open); the pen record only for a pump-only one
                val live = (state.insulin as? InsulinAvailability.Locked)?.reason
                LockViewScreen(
                    state, s, live, onClose, carbsNav,
                    onPen = penFromLock.takeIf { live in PenLocks.PUMP_ONLY && anyAmountAllowed },
                    onBackToCalc = { controller.lockCleared() }
                )
            }
        }
    }
    if (!calmFront) {
        FlowFrame(onBack = back, edge = edge, content = screens)
        return
    }
    // KUSI: calm wizard: the same one frame (one slide, one lockout per open); on the calm sheet its top sits under Calm
    // home's hero (§23.5), every other screen is today's sheet
    val c = LocalCalmColors.current
    val density = LocalDensity.current
    val anchors = LocalCalmSheetAnchors.current?.anchors(density.density)
    val view = host.view(anchors, hooks.monoMs(), carbsText)
    val quick = controller.quickState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val needs = remember(session.id, anchors != null) { mutableStateMapOf<SheetBPage, Float>() }
        val placement = sheetBPlacement(maxHeight.value, view, needs, airMax = SheetBGeometry.AIR_MAX_WIRED)
        val top by animateDpAsState(placement.top.dp, tween(200), label = "calm_wiz_b_live_top")
        FlowFrame(onBack = back, edge = edge, sheetTop = if (onCalmSheet) top else null, scrim = if (onCalmSheet) SheetBColors.scrim(c) else null) {
            if (onCalmSheet) {
                // build 1615 (R11-3): the start value's rules on every frame of the calm sheet (applied once, taken back on a "no")
                val startFs = flowFingerstickMgdl(state, controller, wiz, controller.fingerstickResult())
                SideEffect { host.startTick(host.startHome(state, startFs)) }
                val wired = host.wired(state, screen, wiz, anyAmountAllowed, hasCarbs = carbsNav != null, hasCalculator = calcNav != null)
                val scale = if (session.mode == WizardMode.CARBS) host.carbsScale(wiz) else host.insulinScale()
                val bar = if (wired.open) session.bar(scale) else null
                SyncBar(session, bar, view.index, hooks.monoMs)
                // dosing review R10-1 (a): Anpassen's inputs count only while the sheet is open (not while AAPS checks)
                val adjustEnabled = wired.open
                CalmSheetBBody(
                    state, wiz, view, quick, host::act, bar, placement, needs, wired = wired,
                    adjust = { AdjustPanel(controller, wiz, onDone = { host.act(WizardAction.BackPage) }, enabled = adjustEnabled) }
                )
            } else screens()
        }
    }
}

/** KUSI: calm wizard: a new id for every open calm sheet (its placement grows only while it is open) */
private var calmSessions = 0

private fun nextCalmSession(): Int = ++calmSessions

/** The lock a guard state stands for, when the availability does not name one yet (never a low: it warns, owner 30 Nov 2026) */
private fun lockFor(s: SafetyState): InsulinLock = when (s) {
    SafetyState.POD_FAULT, SafetyState.ROW_POD_FAULT              -> InsulinLock.POD_FAULT
    SafetyState.POD_SUSPENDED, SafetyState.ROW_POD_SUSPENDED      -> InsulinLock.POD_SUSPENDED
    SafetyState.ROW_BOLUS                                         -> InsulinLock.BOLUS_RUNNING
    else                                                          -> InsulinLock.OTHER
}
