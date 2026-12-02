package app.aaps.kusi.calmhome.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.ContextRow
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.model.CurveRange
import app.aaps.kusi.calmhome.model.Glance
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.MoreData
import app.aaps.kusi.calmhome.model.SheetGuard
import app.aaps.kusi.calmhome.model.TargetAvailability
import app.aaps.kusi.calmhome.model.TargetLock
import app.aaps.kusi.calmhome.nav.CalmActions
import app.aaps.kusi.calmhome.model.wizard.SheetBEntry
import app.aaps.kusi.calmhome.model.wizard.SheetBOpening
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.nav.RunningModeCommand
import app.aaps.kusi.calmhome.ui.insulin.InsulinFlow
import app.aaps.kusi.calmhome.ui.sheets.GlanceSheet
import app.aaps.kusi.calmhome.ui.sheets.InsulinLockSheet
import app.aaps.kusi.calmhome.ui.sheets.InsulinMenuSheet
import app.aaps.kusi.calmhome.ui.sheets.LegendSheet
import app.aaps.kusi.calmhome.ui.sheets.LoopSheet
import app.aaps.kusi.calmhome.ui.sheets.MoreSheet
import app.aaps.kusi.calmhome.ui.sheets.TargetLockSheet
import app.aaps.kusi.calmhome.ui.sheets.TargetSheet
import app.aaps.kusi.calmhome.ui.sheets.lowWarningShown
import kotlinx.coroutines.delay

/** The one in-window sheet Calm home shows at a time (design §4.1: one sheet at a time) */
enum class CalmSheet { NONE, INSULIN, INSULIN_LOCK, TARGET, TARGET_LOCK, MORE, GLANCE, LOOP, LEGEND,

    /** KUSI: insulin flow. Calm home's insulin sheet; it handles bolus starts, locks and safety states itself (FlowHomeEvents) */
    INSULIN_FLOW
}

/**
 * Calm home with its sheets: [CalmHomeScreen] plus the sheet state and the rules around it. No action code: every
 * control ends in a [CalmCallbacks] navigation to an existing AAPS screen or dialog (or the stock Stop).
 *
 * - **Insulin**: locked → the reason sheet; else the setting "Insulin opens" (menu, calculator or AAPS dialog),
 *   [CalmActions.insulinTap].
 * - **Target**: the sheet with the owner's presets and "Custom target…"; while a TT runs "Change or end" opens the
 *   stock temp-target screen directly; locked (pod fault, role) → the reason sheet. [CalmActions.targetTap].
 * - A sheet closes before every navigation, on Back / Cancel / the dimmed screen, when a bolus starts, when a new
 *   URGENT notification arrives, when the Insulin menu's availability turns locked, and when the lock it explains ends.
 * - A sheet covers everything below row 1, so it never stays over a safety state (design §7): it closes when the app
 *   goes to the background (ON_STOP: the screen turns off, another app opens) and when a safety state starts while it
 *   is open ([SheetGuard]: LOW, URGENT LOW, old or no glucose, the loop red or not running, no insulin flowing, a pod
 *   fault or a suspended pod, a context row of priority 1 to 4). It is never restored after a restart.
 * - After a navigation, further navigations are ignored for [NAV_LATCH_MS], so a double tap opens a screen once.
 *   The bolus Stop is never latched.
 * - Step 4: **More** (dock) and **Glance** (a tap on the number or the meta line); **hold Insulin** = Insulin →
 *   Calculator, **hold Target** = Target → Custom target… (each a shortcut of a visible tap path, design §6). A
 *   running-mode change from More goes through the same latch and closes the sheet first.
 * - Ship round: the Loop segment and "Check loop" open the **Loop status** sheet (Loop adoption 2; Modes is a button in
 *   it). Redesign 29 Nov 2026: the curve's range 3 / 12 / 24 h by a **double tap on the curve** (C34), with More →
 *   Curve as its tap path; "What the marks mean" (adoption 8) is in More. The range falls back to 3 h on ON_STOP and
 *   after [RANGE_IDLE_MS] without a touch.
 * - C28: the palette that "Dark at night" picks at 22:00 / 07:00 is applied only while no sheet is open (else on the
 *   first frame after it closes) and cross-fades over [PALETTE_FADE_MS] (instant with "Remove animations").
 *
 * @param more what the More sheet shows beyond [state] (the stock running-mode state, the reservoir, today)
 * @param glance the last loop run for the Glance sheet, null = none since AAPS started
 * @param onSheetChanged the host reads what an open sheet needs (More: the running-mode state and today)
 * @param initialSheet the sheet to start with (renders); normally none
 */
@Composable
fun CalmHome(
    state: CalmHomeState,
    curve: CurveData,
    colors: CalmColors,
    format: CalmFormat,
    callbacks: CalmCallbacks,
    modifier: Modifier = Modifier,
    eatReminder: @Composable () -> Unit = {},
    sceneBanner: @Composable () -> Unit = {},
    pumpActivity: @Composable () -> Unit = {},
    initialSheet: CalmSheet = CalmSheet.NONE,
    more: MoreData = MoreData(),
    glance: Glance? = null,
    onSheetChanged: (CalmSheet) -> Unit = {},
    initialRange: CurveRange = CurveRange.H3,
    /** the setting "Design" (read live by the host): the hero device, D "Family" by default */
    device: HeroDevice = CalmHeroDevice.DEFAULT
) {
    // remember, not rememberSaveable: after a restart (or a recreate) Calm home always shows the screen, never a sheet
    var sheet by remember { mutableStateOf(initialSheet) }
    // KUSI: calm wizard: how the insulin sheet was opened (a tap: the setting's first tab; the hold: the other one)
    var openOn by remember { mutableStateOf(SheetBEntry.TAP) }
    // C34: 3 h again after the app was away, and after 2 min without a touch
    var range by remember { mutableStateOf(initialRange) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(range, touches) {
        if (range != CurveRange.H3) {
            delay(RANGE_IDLE_MS)
            range = CurveRange.H3
        }
    }
    // C28: no palette flip under an open sheet; the swap cross-fades
    val held = remember { arrayOf(colors) }
    if (sheet == CalmSheet.NONE) held[0] = colors
    val shownColors = animatedCalmColors(held[0])
    LaunchedEffect(sheet) { onSheetChanged(sheet) }
    var latched by remember { mutableStateOf(false) }
    LaunchedEffect(latched) {
        if (latched) {
            delay(NAV_LATCH_MS)
            latched = false
        }
    }
    val close = { sheet = CalmSheet.NONE }
    /** A navigation: once per [NAV_LATCH_MS], the open sheet closes first */
    fun once(a: () -> Unit) {
        if (!latched) {
            latched = true
            close()
            a()
        }
    }
    fun nav(action: (() -> Unit)?): (() -> Unit)? = action?.let { a -> { once(a) } }

    // ---- auto-close: a bolus starts, a new URGENT arrives, the menu's availability turns locked, viewing only
    val bolusRunning = state.rawRow is ContextRow.BolusRunning ||
        (state.insulin as? InsulinAvailability.Locked)?.reason == InsulinLock.BOLUS_RUNNING
    var lastBolusRunning by remember { mutableStateOf(bolusRunning) }
    LaunchedEffect(bolusRunning) {
        // KUSI: insulin flow. The flow decides itself (its own bolus shows "Sent"; another one turns it into the lock view)
        if (bolusRunning && !lastBolusRunning && sheet != CalmSheet.INSULIN_FLOW) close()
        lastBolusRunning = bolusRunning
    }
    val urgentKey = state.banner?.let { it.id to it.at }
    var lastUrgentKey by remember { mutableStateOf(urgentKey) }
    LaunchedEffect(urgentKey) {
        if (urgentKey != null && urgentKey != lastUrgentKey) close()
        lastUrgentKey = urgentKey
    }
    LaunchedEffect(state.insulin, state.viewingOnly) {
        val locked = state.insulin is InsulinAvailability.Locked
        val menuGone = locked || state.insulin == InsulinAvailability.ViewingOnly
        if (state.viewingOnly || (sheet == CalmSheet.INSULIN && menuGone) || (sheet == CalmSheet.INSULIN_LOCK && !locked)) close()
    }
    // ---- §7: a sheet never stays over a safety state. ON_STOP (screen off, another app) closes it, and so does any
    // safety state that starts while it is open
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        close()
        range = CurveRange.H3
    }
    val safety = SheetGuard.states(state)
    var lastSafety by remember { mutableStateOf(safety) }
    LaunchedEffect(safety) {
        // KUSI: insulin flow. The flow maps each new safety state to an exit itself (FlowHomeEvents: close, lock view, fingerstick)
        if (SheetGuard.startedSince(safety, lastSafety) && sheet != CalmSheet.INSULIN_FLOW) close()
        lastSafety = safety
    }
    // the Target sheet only while Target is normal (a TT started meanwhile: the button says "Change or end")
    LaunchedEffect(state.target.availability) {
        val a = state.target.availability
        if ((sheet == CalmSheet.TARGET && a != TargetAvailability.Normal) || (sheet == CalmSheet.TARGET_LOCK && a !is TargetAvailability.Locked)) close()
    }

    val cb = callbacks.copy(
        onFullAaps = { close(); callbacks.onFullAaps() },
        // Loop adoption 2: the Loop segment and "Check loop" answer first; Modes is a button in the sheet
        onLoop = { sheet = CalmSheet.LOOP },
        onPod = nav(callbacks.onPod),
        onSensor = nav(callbacks.onSensor),
        onOpenPod = nav(callbacks.onOpenPod),
        onCheckLoop = { sheet = CalmSheet.LOOP },
        onResume = nav(callbacks.onResume),
        onOpenCgm = nav(callbacks.onOpenCgm),
        onOpenNotes = { close(); callbacks.onOpenNotes() },
        onCalculator = nav(callbacks.onCalculator),
        onAnyAmount = nav(callbacks.onAnyAmount),
        onCarbs = nav(callbacks.onCarbs),
        onTtManagement = nav(callbacks.onTtManagement),
        onTtPreset = callbacks.onTtPreset?.let { preset -> { id: String -> once { preset(id) } } },
        onModes = nav(callbacks.onModes),
        onRunningMode = callbacks.onRunningMode?.let { run -> { cmd: RunningModeCommand -> once { run(cmd) } } },
        onBgCheck = nav(callbacks.onBgCheck),
        onNote = nav(callbacks.onNote),
        onSensorInsert = nav(callbacks.onSensorInsert),
        onScenes = nav(callbacks.onScenes),
        onProfile = nav(callbacks.onProfile),
        onCalmSettings = nav(callbacks.onCalmSettings),
        onDbCopy = nav(callbacks.onDbCopy) // KUSI: db-export
        // onStopBolus stays as it is: Stop acts at once, always
    )

    val onInsulin: () -> Unit = {
        when (CalmActions.insulinTap(state.insulin, cb.insulinOpens, cb.onCalculator != null, cb.onAnyAmount != null, cb.insulinFlow != null, low = lowWarningShown(state.hero))) {
            // KUSI: insulin flow. The stock BOLUS_WIZARD protection runs first, as for the stock calculator
            CalmActions.InsulinTap.SHEET      -> if (sheet != CalmSheet.INSULIN_FLOW) cb.insulinFlow?.gate?.invoke {
                openOn = SheetBEntry.TAP
                sheet = CalmSheet.INSULIN_FLOW
            }
            CalmActions.InsulinTap.MENU       -> sheet = CalmSheet.INSULIN
            CalmActions.InsulinTap.LOCK_SHEET -> sheet = CalmSheet.INSULIN_LOCK
            CalmActions.InsulinTap.CALCULATOR -> cb.onCalculator?.invoke()
            CalmActions.InsulinTap.ANY_AMOUNT -> cb.onAnyAmount?.invoke()
            CalmActions.InsulinTap.NONE       -> Unit
        }
    }
    val onTarget: () -> Unit = {
        when (CalmActions.targetTap(state.target.availability, cb.onTtManagement != null)) {
            CalmActions.TargetTap.SHEET         -> sheet = CalmSheet.TARGET
            CalmActions.TargetTap.LOCK_SHEET    -> sheet = CalmSheet.TARGET_LOCK
            CalmActions.TargetTap.CHANGE_OR_END -> cb.onTtManagement?.invoke()
            CalmActions.TargetTap.NONE          -> Unit
        }
    }

    // Hold Insulin: the shortcut of Insulin → Calculator. Locked explains first, as a tap does.
    // KUSI: calm wizard (owner, 1 Dec 2026): with the calm sheet as the first screen the hold opens it on its Insulin tab
    // (your own amount), behind the same BOLUS protection gate as the tap
    val hold = CalmActions.insulinHold(
        state.insulin, cb.insulinOpens, cb.onCalculator != null, cb.onAnyAmount != null, cb.insulinFlow != null, cb.insulinEntry, low = lowWarningShown(state.hero)
    )
    // KUSI: calm wizard (build 1615): the tab the hold opens, from the same pure rule the sheet uses at its open, so
    // TalkBack's label always says what the hold does (the other tab than a tap's; Kohlenhydrate in a low or with old glucose)
    val firstTab = if (cb.insulinFirstTab == CalmActions.InsulinFirstTab.INSULIN) WizardMode.INSULIN else WizardMode.CARBS
    val holdTab = if (hold == CalmActions.InsulinHold.SHEET) {
        SheetBOpening.tab(SheetBEntry.LONG_PRESS, firstTab, SheetBOpening.carbsFirst(state.hero.range, state.flow, state.insulin, state.now))
    } else null
    val onInsulinHold: (() -> Unit)? = when {
        state.viewingOnly || state.insulin == InsulinAvailability.ViewingOnly -> null
        hold == CalmActions.InsulinHold.LOCK_SHEET                            -> ({ sheet = CalmSheet.INSULIN_LOCK })
        hold == CalmActions.InsulinHold.SHEET                                 -> ({
            if (sheet != CalmSheet.INSULIN_FLOW) cb.insulinFlow?.gate?.invoke {
                openOn = SheetBEntry.LONG_PRESS
                sheet = CalmSheet.INSULIN_FLOW
            }
        })
        hold == CalmActions.InsulinHold.CALCULATOR                            -> cb.onCalculator
        else                                                                  -> null
    }
    // Hold Target: the shortcut of Target → Custom target… (the stock temp-target screen). Locked explains first.
    val onTargetHold: (() -> Unit)? = when (state.target.availability) {
        TargetAvailability.ViewingOnly -> null
        is TargetAvailability.Locked   -> ({ sheet = CalmSheet.TARGET_LOCK })
        else                           -> cb.onTtManagement
    }

    CalmHomeScreen(
        state = state,
        curve = curve,
        colors = shownColors,
        format = format,
        callbacks = cb,
        modifier = modifier.pointerInput(Unit) {
            // every touch restarts the range's 2-min idle time; observed only, never consumed
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touches++
            }
        },
        eatReminder = eatReminder,
        sceneBanner = sceneBanner,
        pumpActivity = pumpActivity,
        onInsulin = onInsulin,
        onTarget = onTarget,
        onInsulinHold = onInsulinHold,
        insulinHoldTab = holdTab,
        onTargetHold = onTargetHold,
        onMore = { sheet = CalmSheet.MORE },
        onGlance = { sheet = CalmSheet.GLANCE },
        range = range,
        // redesign: a double tap on the curve cycles 3 h → 12 h → 24 h; More → Curve is the tap path
        onRangeCycle = { range = range.next() },
        device = device,
        overlayOverRow1 = sheet == CalmSheet.INSULIN_FLOW,
        overlay = when (sheet) {
            CalmSheet.NONE         -> null
            CalmSheet.INSULIN      -> ({ InsulinMenuSheet(state, cb.onCalculator, cb.onAnyAmount, onDismiss = close) })
            CalmSheet.INSULIN_LOCK -> ({
                val reason = (state.insulin as? InsulinAvailability.Locked)?.reason ?: InsulinLock.OTHER
                InsulinLockSheet(state, reason, onDismiss = close)
            })
            CalmSheet.TARGET       -> ({ TargetSheet(state, cb.onTtPreset, cb.onTtManagement, onDismiss = close) })
            CalmSheet.TARGET_LOCK  -> ({
                val reason = (state.target.availability as? TargetAvailability.Locked)?.reason ?: TargetLock.NOT_ALLOWED
                TargetLockSheet(state, reason, onDismiss = close)
            })
            CalmSheet.MORE         -> ({
                MoreSheet(state, more, cb, onDismiss = close, range = range, onRange = { range = it; close() }, onLegend = { sheet = CalmSheet.LEGEND })
            })
            CalmSheet.GLANCE       -> ({ GlanceSheet(state, glance, onDismiss = close, recentSmbs = more.recentSmbs) })
            CalmSheet.LOOP         -> ({ LoopSheet(state, glance, cb, onDismiss = close) })
            CalmSheet.LEGEND       -> ({ LegendSheet(curve.forecastSetting, onDismiss = close) })
            CalmSheet.INSULIN_FLOW -> cb.insulinFlow?.let { hooks ->
                {
                    // KUSI: insulin flow. Carbs only / Carbs eaten and "Full AAPS calculator" are latched navigations
                    InsulinFlow(
                        state, hooks, onClose = close, onCarbs = callbacks.onCarbs?.let { go -> { once(go) } }, onCalculator = callbacks.onCalculator?.let { go -> { once(go) } },
                        anyAmountAllowed = cb.onAnyAmount != null,
                        // KUSI: calm wizard: the first screen (read once by the sheet) and the tab it opens on
                        front = cb.insulinEntry, openOn = openOn,
                        // build 1615: the first tab and the start values (read once by the sheet when it opens)
                        firstTab = firstTab, start = cb.insulinStart
                    )
                }
            }
        }
    )
}

/** After a navigation from Calm home, further navigations are ignored this long (double tap) */
const val NAV_LATCH_MS = 1_000L

/** C34: the curve falls back to 3 h after this long without a touch */
const val RANGE_IDLE_MS = 2 * 60_000L
