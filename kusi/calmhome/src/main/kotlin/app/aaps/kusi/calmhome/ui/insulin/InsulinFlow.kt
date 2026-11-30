package app.aaps.kusi.calmhome.ui.insulin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
 */
@Composable
fun InsulinFlow(
    state: CalmHomeState,
    hooks: InsulinFlowHooks,
    onClose: () -> Unit,
    onCarbs: (() -> Unit)?,
    onCalculator: (() -> Unit)?,
    anyAmountAllowed: Boolean = true
) {
    val controller = remember { InsulinFlowController(hooks.backend, hooks.scope, Dispatchers.Main.immediate, hooks.monoMs) }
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

    val back: () -> Unit = {
        when (val s = screen) {
            is FlowScreen.Entry   -> if (s.sub != FlowScreen.Entry.Sub.CALC) controller.showCalc() else onClose()
            is FlowScreen.Own, is FlowScreen.Pen -> controller.backToEntry()
            is FlowScreen.Confirm -> controller.cancelConfirm()
            // back where the request came from; the late result is discarded when it arrives
            is FlowScreen.Preparing -> controller.cancelPreparing()
            else                  -> onClose()
        }
    }
    val edge = when (val s = screen) {
        is FlowScreen.Pen        -> FlowEdge.PEN
        is FlowScreen.Confirm    -> if (s.intent.isPen) FlowEdge.PEN else if (s.prepared.offeredInsulin == 0.0) FlowEdge.NONE else FlowEdge.PUMP
        is FlowScreen.Committing -> if (s.intent.isPen) FlowEdge.PEN else FlowEdge.PUMP
        else                     -> FlowEdge.NONE
    }
    val carbsNav: (() -> Unit)? = onCarbs?.let { go -> { onClose(); go() } }
    val calcNav: (() -> Unit)? = onCalculator?.let { go -> { onClose(); go() } }
    val penFromLock: () -> Unit = { hooks.penGate { controller.penFromLock() } }
    FlowFrame(onBack = back, edge = edge) {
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
}

/** The lock a guard state stands for, when the availability does not name one yet (never a low: it warns, owner 30 Nov 2026) */
private fun lockFor(s: SafetyState): InsulinLock = when (s) {
    SafetyState.POD_FAULT, SafetyState.ROW_POD_FAULT              -> InsulinLock.POD_FAULT
    SafetyState.POD_SUSPENDED, SafetyState.ROW_POD_SUSPENDED      -> InsulinLock.POD_SUSPENDED
    SafetyState.ROW_BOLUS                                         -> InsulinLock.BOLUS_RUNNING
    else                                                          -> InsulinLock.OTHER
}
