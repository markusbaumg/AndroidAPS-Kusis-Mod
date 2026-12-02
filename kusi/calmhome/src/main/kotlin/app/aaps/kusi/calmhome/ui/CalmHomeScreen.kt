package app.aaps.kusi.calmhome.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.aaps.kusi.calmhome.model.FactsReveal
import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableLongStateOf
import app.aaps.kusi.calmhome.model.ContextRow
import app.aaps.kusi.calmhome.model.ContextSlot
import app.aaps.kusi.calmhome.model.RowDismiss
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.CalmQuiet
import app.aaps.kusi.calmhome.model.CurveRange
import app.aaps.kusi.calmhome.model.TargetAvailability
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.nav.RunningModeCommand
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.nav.CalmActions

/**
 * What the controls of Calm home call: navigation to existing AAPS screens and dialogs, and the stock Stop. A null
 * callback = the control is not shown (viewing only, or this phone's role does not allow its AAPS element).
 */
@Immutable
data class CalmCallbacks(
    val onFullAaps: () -> Unit = {},
    /** loop segment: [CalmHome] opens the Loop status sheet (Loop adoption 2); null = not clickable */
    val onLoop: (() -> Unit)? = null,
    /** pod segment: the pump screen; null = this phone's role does not show it (finding a: Router.allowed) */
    val onPod: (() -> Unit)? = null,
    /** sensor segment: the CGM app */
    val onSensor: (() -> Unit)? = null,
    /** "Open pod" in a row: the pump screen; null = not allowed on this phone (the verb is not shown) */
    val onOpenPod: (() -> Unit)? = null,
    /** "Check loop": [CalmHome] opens the Loop status sheet */
    val onCheckLoop: (() -> Unit)? = null,
    /** Resume / Reconnect: the AAPS running-mode screen; null = not allowed on this phone */
    val onResume: (() -> Unit)? = null,
    /** the CGM app's launch intent, null = none installed */
    val onOpenCgm: (() -> Unit)? = null,
    val cgmAppName: String? = null,
    /** the stock Stop (BolusProgressOverlay / OverviewScreen onStopBolus) */
    val onStopBolus: () -> Unit = {},
    val stopEnabled: Boolean = true,
    val onOpenNotes: () -> Unit = {},
    // ---- step 2: Insulin through the stock dialogs
    /** Insulin → Calculator: the stock bolus wizard */
    val onCalculator: (() -> Unit)? = null,
    /** Insulin → Any amount, "Record pen dose": the stock insulin dialog */
    val onAnyAmount: (() -> Unit)? = null,
    /** "Carbs eaten": the stock carbs dialog */
    val onCarbs: (() -> Unit)? = null,
    /**
     * OK on "Carbs needed" (CarbsAck) when [onDismissRow] is not wired (the host wires [onDismissRow], CHANGE 3): hides
     * that row; no dialog, no command. Null = no such OK. Never on a LOW or URGENT LOW row.
     */
    val onCarbsOk: (() -> Unit)? = null,
    /**
     * CHANGE 3 (swipe to dismiss, [app.aaps.kusi.calmhome.model.RowDismiss]): hide this row (a swipe, the OK on Carbs
     * needed or LOW, TalkBack's Hide); the dismissal, null = refused. Null = no swipe and no OK on a LOW row (the OK on
     * Carbs needed then is [onCarbsOk]). Display only.
     */
    val onDismissRow: ((ContextRow) -> app.aaps.kusi.calmhome.model.RowDismiss.Dismissal?)? = null,
    /** CHANGE 3: Undo in the strip: the row is back at once */
    val onUndoDismiss: ((app.aaps.kusi.calmhome.model.RowDismiss.Kind) -> Unit)? = null,
    /** CHANGE 3: the strip ended without Undo (its time, a higher row, the app's pause): CARBS dismisses AAPS's note now */
    val onStripEnd: ((app.aaps.kusi.calmhome.model.RowDismiss.Kind) -> Unit)? = null,
    /** CHANGE 3: More → "Hidden on home" → Show */
    val onShowHidden: ((app.aaps.kusi.calmhome.model.RowDismiss.Kind) -> Unit)? = null,
    /** the setting "Insulin opens" */
    val insulinOpens: CalmActions.InsulinOpens = CalmActions.InsulinOpens.MENU,
    /**
     * KUSI: calm wizard. The setting "Insulin: first screen" (the calm sheet or 1613's keypad). The host always passes the
     * stored setting (its default is the calm sheet); this default keeps every caller without it on build 1613's screens.
     */
    val insulinEntry: CalmActions.InsulinEntry = CalmActions.InsulinEntry.KEYPAD,
    /**
     * KUSI: calm wizard (build 1615). The setting "Insulin-Blatt öffnet mit": the tab a tap opens the calm sheet on (the
     * hold opens the other one; Kohlenhydrate in a low or with old glucose). Read once by the sheet when it opens.
     */
    val insulinFirstTab: CalmActions.InsulinFirstTab = CalmActions.InsulinFirstTab.CARBS,
    /** KUSI: calm wizard (build 1615). The settings "Startwert Kohlenhydrate (g)" and "Startwert Insulin (IE)", 0 = off */
    val insulinStart: app.aaps.kusi.calmhome.model.wizard.SheetBStart = app.aaps.kusi.calmhome.model.wizard.SheetBStart(),
    /**
     * KUSI: insulin flow. Calm home's insulin sheet: its AAPS paths and the BOLUS protection gate (the host); null = not
     * wired, the Insulin button then opens the menu for the setting "sheet"
     */
    val insulinFlow: app.aaps.kusi.calmhome.ui.insulin.InsulinFlowHooks? = null,
    // ---- Target through the stock temp-target screen
    /** Target → Custom target…, Change or end: the stock temp-target screen */
    val onTtManagement: (() -> Unit)? = null,
    /** Target → a preset: the stock quick-launch preset path with its one master confirm */
    val onTtPreset: ((presetId: String) -> Unit)? = null,
    // ---- step 4: More and Glance
    /** More → Modes: the stock running-mode screen */
    val onModes: (() -> Unit)? = null,
    /** More → Pause / Resume / Disconnect / Reconnect: the stock running-mode view model behind the stock protection */
    val onRunningMode: ((RunningModeCommand) -> Unit)? = null,
    val onBgCheck: (() -> Unit)? = null,
    val onNote: (() -> Unit)? = null,
    val onSensorInsert: (() -> Unit)? = null,
    /** More → Scenes: the stock scene screen */
    val onScenes: (() -> Unit)? = null,
    /** More → Profile %: the stock profile screen */
    val onProfile: (() -> Unit)? = null,
    /** More → gear: this plugin's preferences */
    val onCalmSettings: (() -> Unit)? = null,
    /** KUSI: db-export. More → Database copy: the Database copy screen (null = no row) */
    val onDbCopy: (() -> Unit)? = null
)

/** TalkBack order inside the screen (step 5): the URGENT banner first, then an urgent low, then row 1 and the rest */
const val TRAVERSAL_URGENT = -2f
const val TRAVERSAL_URGENT_LOW = -1f

/** An open in-window sheet is read before the screen under it (safety review m6) */
const val TRAVERSAL_SHEET = -3f

/** Calm home's text stops growing here (the lock widget's secondary cap, LockWidgetLogic.SECONDARY_MAX_FONT_SCALE) */
const val MAX_FONT_SCALE = 1.3f

object CalmTags {

    const val SCREEN = "calm_home_screen"
    const val ROW1 = "calm_home_row1"
    const val FULL_AAPS_PILL = "calm_home_full_aaps_pill"
    const val BACK_TO_CALM = "calm_home_back_pill"
    const val BTN_INSULIN = "calm_home_btn_insulin"
    const val BTN_TARGET = "calm_home_btn_target"
    const val HERO = "calm_home_hero"

    /** Halo's or Orbit's LOW / URGENT LOW drawn in the shared alarm form (Family's tile or block), [SharedAlarmHero] */
    const val SHARED_ALARM = "calm_home_shared_alarm"
    const val BANNER = "calm_home_banner"
    /** the AAPS text in the banner: the one text that may give way with "…" (one tap away in the notes) */
    const val BANNER_TEXT = "calm_home_banner_text"

    /** Calm home's consequence sentence in the banner: never cut */
    const val BANNER_CONSEQUENCE = "calm_home_banner_consequence"

    /** the loop line under the hero (safety review m1: it must stay inside the middle) */
    const val LOOP_LINE = "calm_home_loop_line"

    /** redesign: the loop line as the context row's foot line ("what the pump delivers now", §7) */
    const val ROW_FOOT = "calm_home_row_foot"

    /** the line under the number: state word, the age from 6 min, "last reading" (empty while all is well) */
    const val META = "calm_home_meta"
    const val MIDDLE = "calm_home_middle"

    /** Facts compact (30 Nov 2026): the IOB pill's column (the whole zone height is its touch target) */
    const val FACTS_IOB = "calm_home_facts_iob"

    /** Facts compact: the right column: the TT pill, the modified profile's pill or the quiet "Target 5,5" */
    const val FACTS_TARGET = "calm_home_facts_target"

    /** Facts compact: the open IOB card and the open TT / profile card ([FactsCardOverlay]) */
    const val FACTS_CARD_IOB = "calm_home_facts_card_iob"
    const val FACTS_CARD_TARGET = "calm_home_facts_card_target"
    const val NOTES_CHIP = "calm_home_notes_chip"

    /** N3: the IMPORTANT notes chip's leading "!" (a shape, not colour alone) */
    const val NOTES_GLYPH = "calm_home_notes_glyph"
    const val MORE = "calm_home_more"
    const val LOADING = "calm_home_loading"
    const val CONTEXT_ROW = "calm_home_context_row"
    const val STOP = "calm_home_stop"

    /** the quiet OK on the "Carbs needed" row (CarbsAck) */
    const val CARBS_OK = "calm_home_carbs_ok"

    /** CHANGE 3: the OK on a LOW or URGENT LOW row ([app.aaps.kusi.calmhome.model.RowDismiss], left of Carbs eaten) */
    const val LOW_OK = "calm_home_low_ok"

    /** CHANGE 3: eye-off + "Hide" behind a row while it is dragged */
    const val ROW_REVEAL = "calm_home_row_reveal"

    /** CHANGE 3: the swipe's box that stays put (the row moves inside it; tests read the row's place against it) */
    const val ROW_SWIPE = "calm_home_row_swipe"

    /** CHANGE 3: the Undo strip in the slot, its text and its Undo */
    const val UNDO_STRIP = "calm_home_undo_strip"
    const val UNDO_TEXT = "calm_home_undo_text"
    const val UNDO = "calm_home_undo"

    /** CHANGE 3: More's "Hidden on home" lines, and each line's Show ([hiddenShow]) */
    const val HIDDEN_ON_HOME = "calm_home_hidden_on_home"
    fun hiddenShow(kind: app.aaps.kusi.calmhome.model.RowDismiss.Kind): String = "calm_home_hidden_show_" + kind.name.lowercase()

    /** A "Halo": the ring, one tag per shape ([haloTag]: `calm_home_halo_open`, `_closed`, `_filled`, `_dashed`) */
    const val HALO = "calm_home_halo"

    /** B "Glass": the pane, one tag per form ([glassTag]: `calm_home_glass_calm`, `_low`, `_urgent`, `_stale`) */
    const val GLASS = "calm_home_glass"

    /** C "Orbit": the orbit, one tag per form ([orbitTag]: `calm_home_orbit_open`, `_closed`, `_filled`, `_dashed`, `_dark`) */
    const val ORBIT = "calm_home_orbit"

    /** C "Orbit" with satellites: the ring with its number, curve and discs ([OrbitRingHero]) */
    const val ORBIT_RING = "calm_home_orbit_ring"

    /** B "Glass", two glasses (1 Dec 2026): G1, the glucose glass behind the number and the loop line ([GlassNumberGlass]) */
    const val GLASS_NUMBER = "calm_home_glass_number"

    /** B "Glass": G2, the curve glass behind the curve or its summary line ([GlassCurveGlass]) */
    const val GLASS_CURVE = "calm_home_glass_curve"
}

/**
 * Calm home (design §4.1): row 1 the capsule (full width), the URGENT banner, the hero, the meta line, the loop line,
 * the curve, then the fixed thumb zone (context row, facts, **Insulin** and **Target**, the bottom row with **Full
 * AAPS** and **More**). Stateless: the taps on Insulin and Target are reported ([onInsulin], [onTarget]); [CalmHome]
 * decides what they open.
 *
 * Distinct designs (29 Nov 2026): one skeleton for every design. The setting "Design" ([device]) picks a [CalmStyle]
 * ([CalmStyles.of]) and the shared composables take its slots: the backdrop, the hero's type, the read group, the
 * curve's frame, the facts' container, the material of the controls, the chips and the capsule, the palette's
 * materials. The status row's content, the banner, the context row, the loop line, the light rule, the sheets and the
 * thumb geometry are shared and identical. The status row is the full-width top element; Full AAPS left and More right
 * are the add-on pair of the bottom row ([BottomRow]).
 *
 * Redesign 29 Nov 2026 ("The calm mode needs to be calm"): the scale of [CalmType] and [CalmSize]; while all is well no
 * "In range · delta · age" line and no loop line ([CalmQuiet]); the age from 6 min; in an abnormal state the loop line
 * is the context row's foot line; no range chip and no forecast legend (a double tap on the curve cycles 3 / 12 / 24 h,
 * [onRangeCycle]; More has the same choice and "What the marks mean").
 *
 * Redesign (D "Family", 29 Nov 2026): the number is lit only while [CalmLight] says so (pale-mint digits, the tiny glow,
 * the bloom behind it, mint arrow and now-dot halo); the hero [device] (the setting "Design", D by default) draws the
 * backdrop behind the whole screen, centred on the digits; the capsule, the buttons and the chips are glass
 * ([calmGlass]). A "Halo" draws its own hero ([HaloHero], words inside the ring) wherever [Halo.ring] gives a ring; B
 * "Glass" its two glasses in every state ([ReadGroup.Glasses]: the number and the loop line in the glucose glass,
 * [GlassHero] in [GlassNumberGlass]; the curve in the curve glass, [GlassCurveGlass]; on the aurora). C "Orbit" its ring with the satellites in every state ([OrbitRingHero],
 * [ReadGroup.Ring], [Orbit.rim]). Distinct designs (DISTINCT SPEC): each design fills every slot with its own form ([CalmStyles]).
 *
 * Fit ([CalmFit], C11): inside the system bars (the app is edge to edge), row 1 and the thumb zone keep their full size;
 * the middle ([CalmMiddle]) gives way: the hero number down to 0,75 of its size (compact with a banner),
 * the banner's AAPS text to fewer lines, and the curve, which is either full (a value area of at least 88 dp) or one
 * summary line, never a blank band.
 *
 * [eatReminder], [sceneBanner] and [pumpActivity] are the stock composables, re-hosted by the host (§7). [overlay] is
 * drawn over everything below row 1 (the in-window sheets), with row 1's bottom as its top.
 */
@Composable
fun CalmHomeScreen(
    state: CalmHomeState,
    curve: CurveData,
    colors: CalmColors,
    format: CalmFormat,
    callbacks: CalmCallbacks,
    modifier: Modifier = Modifier,
    eatReminder: @Composable () -> Unit = {},
    sceneBanner: @Composable () -> Unit = {},
    pumpActivity: @Composable () -> Unit = {},
    onInsulin: () -> Unit = {},
    onTarget: () -> Unit = {},
    overlay: (@Composable () -> Unit)? = null,
    // ---- step 4
    onInsulinHold: (() -> Unit)? = null,
    /**
     * KUSI: calm wizard: the tab the hold opens the calm sheet on (TalkBack's hold label names it; build 1615: the other
     * tab than a tap's, Kohlenhydrate in a low or with old glucose); null = the hold opens the calculator
     */
    insulinHoldTab: app.aaps.kusi.calmhome.model.wizard.WizardMode? = null,
    onTargetHold: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    onGlance: (() -> Unit)? = null,
    range: CurveRange = CurveRange.H3,
    /** a double tap on the curve: the next range (3 h → 12 h → 24 h → 3 h); null = not a control (still renders) */
    onRangeCycle: (() -> Unit)? = null,
    /** the setting "Design": the hero device (D "Family" by default); a change shows on the next frame */
    device: HeroDevice = CalmHeroDevice.DEFAULT,
    /**
     * KUSI: insulin flow (FINAL_SPEC §2, mocks f01/f11): the [overlay] may grow over row 1 up to the status bar when its
     * content needs the room (the calculator sheet with its keypad); its height still comes from the content, so a
     * short sheet starts where it did. Every other sheet starts below row 1 (§4.1).
     */
    overlayOverRow1: Boolean = false
) {
    // Text grows with the phone's font size up to MAX_FONT_SCALE, then stops: the hero is in dp already, and the thumb
    // zone must stay on the screen. Full AAPS (the bottom row) shows everything at the full font size. Step 5: one-line texts
    // shrink to fit (FitText, autoSize) instead of being cut, so the phone's 200 % font is never clipped (CalmA11yTest).
    val density = LocalDensity.current
    val capped = Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE))
    // Row 1's bottom inside the screen: the sheets start below it, so the capsule stays live (§4.1). A sheet covers the
    // bottom row, Full AAPS with it (its Cancel sits there); Full AAPS is one tap from the home screen (§7)
    var row1BottomPx by remember { mutableFloatStateOf(0f) }
    var screenTopPx by remember { mutableFloatStateOf(0f) }
    var screenLeftPx by remember { mutableFloatStateOf(0f) }
    // Redesign: the light rule (one pure function) and the hero device's backdrop, centred on the digits. The centre
    // is read in the draw phase only, so a move of the number redraws the backdrop without a recomposition; the
    // modifier is remembered per device and look, so a state tick does not rebuild its paints (review fix).
    val light = CalmLight.of(state)
    // the design's slots (one skeleton, CalmStyle) and its frame for this state, chosen in one place (HeroFrame): which
    // hero it draws, whether its words are inside it, the pane-on-curve overlap
    val style = CalmStyles.of(device)
    val frame = HeroFrame.of(device, state.hero, banner = state.banner != null)
    val screenColors = style.colorsFor(colors)
    val heroCentre = remember { mutableStateOf(Offset.Unspecified) }
    val look = BackdropLook.of(colors, light)
    val backdrop = remember(style.background, look) { Modifier.heroBackdrop(style.background, look, heroCentre) }
    val linePlace = CalmQuiet.linePlace(state)
    // ---- CHANGE 3: swipe a warning away ([RowDismiss], display only). The row before any dismissal is what the folds
    // read; the Undo strip holds the slot for 6 s (or the phone's "Time to take action"), then the slot collapses
    val rawContext = state.rawRow
    // review 1610 F4: the motion settings, read once for the screen and provided to all of it (LocalCalmMotion below)
    val motion = rememberCalmMotion()
    val stripMotion = motion
    var strip by remember { mutableStateOf<UndoSlot?>(null) }
    var stripSeq by remember { mutableLongStateOf(0L) }
    val endStrip: (UndoSlot) -> Unit = { s ->
        if (strip == s) strip = null
        callbacks.onStripEnd?.invoke(s.d.kind)
    }
    // a swipe, the OK or TalkBack's Hide on [row]: the dismissal (its snapshot now), then the strip; false = refused
    val dismissRow: (ContextRow, Boolean) -> Boolean = { row, a11y ->
        val d = callbacks.onDismissRow?.invoke(row)
        if (d != null) {
            strip?.let { callbacks.onStripEnd?.invoke(it.d.kind) }
            strip = UndoSlot(d, ContextSlot.rank(row), a11y, ++stripSeq)
        }
        d != null
    }
    val stripMs = stripMotion.recommended(RowSwipe.STRIP_MS).coerceAtLeast(RowSwipe.STRIP_MS)
    LaunchedEffect(strip) {
        val s = strip ?: return@LaunchedEffect
        delay(stripMs)
        endStrip(s)
    }
    // the dismissal no longer holds (its row is back) or a higher row came: the strip ends at once, without Undo
    LaunchedEffect(strip, state.context, state.hidden) {
        val s = strip ?: return@LaunchedEffect
        val shown = state.context
        if (state.hidden.none { it.kind == s.d.kind } || (shown != null && ContextSlot.rank(shown) < s.rank)) endStrip(s)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { strip?.let(endStrip) }
    val currentStrip by rememberUpdatedState(strip)
    val currentStripEnd by rememberUpdatedState(callbacks.onStripEnd)
    DisposableEffect(Unit) { onDispose { currentStrip?.let { currentStripEnd?.invoke(it.d.kind) } } }
    val slotStrip: Any? = strip?.d?.kind
    // ---- facts compact (owner, 30 Nov 2026; FINAL_SPEC §3, §4): the open card ([FactsReveal], in remember, never
    // saved), folded on every event of §4.2; the places of the pills and of what a card must never cover ([FactsBounds])
    val haptic = LocalHapticFeedback.current
    val factsBounds = remember { FactsBounds() }
    var reveal by remember { mutableStateOf(FactsReveal.NONE) }
    var blink by remember { mutableStateOf(FactsReveal.NONE) }
    var touched by remember { mutableIntStateOf(0) }
    val onFacts: (FactsReveal.Event) -> Unit = { e ->
        val next = reveal.on(e)
        // a haptic tick on open, nothing on fold (§4.3)
        if (next != FactsReveal.NONE && next != reveal) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        if (e == FactsReveal.Event.TOUCH_INSIDE || e == FactsReveal.Event.TAP_IOB || e == FactsReveal.Event.TAP_TARGET) touched++
        reveal = next
    }
    val foldAfter = FactsReveal.timeoutMs(motion.recommended(FactsReveal.TIMEOUT_MS), motion.touchExploration)
    LaunchedEffect(reveal, touched, foldAfter) {
        if (reveal != FactsReveal.NONE && foldAfter != null) {
            delay(foldAfter)
            onFacts(FactsReveal.Event.TIMEOUT)
        }
    }
    LaunchedEffect(blink) {
        if (blink != FactsReveal.NONE) {
            delay(FactsReveal.BLINK_MS)
            blink = FactsReveal.NONE
        }
    }
    // a safety state that starts in the raw state, a change of the slot, a sheet, the app's pause: the card folds
    val factsSafety = FactsReveal.Safety.of(state, rawContext)
    var lastFactsSafety by remember { mutableStateOf(factsSafety) }
    LaunchedEffect(factsSafety) {
        if (factsSafety.started(lastFactsSafety)) onFacts(FactsReveal.Event.SAFETY)
        lastFactsSafety = factsSafety
    }
    val slot = FactsReveal.slot(state.context, slotStrip)
    var lastSlot by remember { mutableStateOf(slot) }
    LaunchedEffect(slot) {
        if (slot != lastSlot) onFacts(FactsReveal.Event.SLOT_CHANGED)
        lastSlot = slot
    }
    LaunchedEffect(overlay != null) { if (overlay != null) onFacts(FactsReveal.Event.SHEET) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { onFacts(FactsReveal.Event.PAUSE) }
    // Back folds an open card (it takes the first Back press) and stays in Calm home
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = reveal != FactsReveal.NONE,
        onBackCompleted = { onFacts(FactsReveal.Event.BACK) }
    )
    // KUSI: calm wizard (W3): where the hero, the capsule and the blocks under the hero are, for the calm sheet's top
    val anchorSink = remember { CalmSheetAnchorSink() }
    CompositionLocalProvider(
        LocalCalmColors provides screenColors, LocalCalmFormat provides format, LocalDensity provides capped, LocalCalmMotion provides motion,
        LocalCalmSheetAnchors provides anchorSink
    ) {
        Box(
            modifier
                .fillMaxSize()
                // the design's field (Halo pure black, Glass the aurora's ink, Orbit deep space; Family the palette's)
                .background(screenColors.bg)
                .then(backdrop)
                .onGloballyPositioned { screenTopPx = it.positionInRoot().y; screenLeftPx = it.positionInRoot().x }
                // facts compact (§4.2): a pointer down anywhere but on the open card, its pill and (Orbit) its lit disc
                // folds the card; the touch still does its own job (observed only, never consumed), so Insulin still works
                // in one tap. The pill and the disc toggle the card themselves on up (review 1610 F1: a down on the lit
                // disc folded it, and its click then opened it again)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val open = reveal
                        if (open != FactsReveal.NONE) {
                            val p = down.position + Offset(screenLeftPx, screenTopPx)
                            val onCard = factsBounds.card(cardKey(open))?.contains(p) == true
                            val onPill = factsBounds[FactsBounds.zone(pillKey(open))]?.contains(p) == true
                            val onDisc = factsBounds[discKey(open)]?.contains(p) == true
                            if (!onCard && !onPill && !onDisc) onFacts(FactsReveal.Event.POINTER_ELSEWHERE)
                        }
                    }
                }
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = CalmSize.GUTTER)
                    // TalkBack (step 5): one group, so the URGENT banner and an urgent low are read before row 1
                    .semantics { isTraversalGroup = true }
                    .testTag(CalmTags.SCREEN)
            ) {
                Spacer(Modifier.height(CalmSize.TOP_GAP))
                StatusRow(
                    capsule = state.capsule,
                    onLoop = callbacks.onLoop,
                    onPod = callbacks.onPod,
                    onSensor = callbacks.onSensor,
                    modifier = Modifier
                        .testTag(CalmTags.ROW1)
                        .calmSheetAnchor(CalmSheetAnchorSink.Kind.ROW1) // KUSI: calm wizard (W3)
                        .onGloballyPositioned {
                            row1BottomPx = it.positionInRoot().y + it.size.height
                            factsBounds.set(FactsBounds.ROW1, it.boundsInRoot())
                        },
                    style = style.capsule
                )
                // a tap on the target fact (or Orbit's TARGET disc): the Target button's action, never while viewing only
                val onTargetFact = onTarget.takeIf { state.target.availability != TargetAvailability.ViewingOnly && !state.viewingOnly }
                // The middle: the only weighted child, so row 1 and the thumb zone below are measured first and keep
                // their full size (CalmFit). It gives way in its own order and scrolls only if even its smallest form
                // does not fit. With an URGENT banner or an urgent low it is read first by TalkBack (step 5).
                val urgentLow = state.hero.range == GlucoseRange.URGENT_LOW || state.hero.kind == HeroKind.URGENT_BLOCK
                val middleIndex = when {
                    state.banner != null -> TRAVERSAL_URGENT
                    urgentLow            -> TRAVERSAL_URGENT_LOW
                    else                 -> null
                }
                BoxWithConstraints(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .semantics {
                            isTraversalGroup = true
                            middleIndex?.let { traversalIndex = it }
                        }
                        .testTag(CalmTags.MIDDLE)
                ) {
                    val viewport = constraints.maxHeight
                    val scroll = rememberScrollState()
                    LaunchedEffect(scroll.isScrollInProgress) { if (scroll.isScrollInProgress) onFacts(FactsReveal.Event.SCROLL) }
                    // C11: the summary line's height at this width, so the middle can give the curve exactly that
                    val tm = rememberTextMeasurer()
                    val summaryText = curveSummaryShortFor(
                        curve, range, state.hero.mmol, stale = state.hero.kind == HeroKind.STALE || state.hero.kind == HeroKind.NO_DATA, frozen = state.hero.frozen
                    )
                    // inside Glass's curve glass the summary has the plot's width
                    val glasses = style.readGroup as? ReadGroup.Glasses
                    val widthPx = constraints.maxWidth - (glasses?.let { with(capped) { (it.insetStart + it.insetEnd).roundToPx() } } ?: 0)
                    val summaryHeight = remember(summaryText, widthPx, capped.fontScale) {
                        tm.measure(summaryText, SUMMARY_STYLE, maxLines = 2, constraints = Constraints(maxWidth = widthPx)).size.height
                    }
                    // The number and the meta line: one caption for TalkBack, a tap opens Glance (design §6 row 14)
                    val caption = heroCaption(state.hero, state.meta, format)
                    // C "Orbit" with satellites: the ring owns the number, the curve and the discs (OrbitRingHero)
                    val ring = style.readGroup is ReadGroup.Ring
                    // m6: while an in-window sheet covers the middle, TalkBack does not reach what is under it; the
                    // banner (and row 1, the context row with Stop and the dock) stay reachable
                    val covered = if (overlay != null) Modifier.semantics { hideFromAccessibility() } else Modifier
                    val glanceLabel = stringResource(R.string.kusi_calm_a11y_glance)
                    CalmMiddle(
                        viewport = viewport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scroll, enabled = scroll.maxValue > 0),
                        summaryHeight = if (ring) 0 else summaryHeight,
                        heroYields = frame.yieldsToBanner && !ring,
                        readGroup = style.readGroup,
                        curveValueMax = style.curve.valueMax,
                        numberGlass = { GlassNumberGlass(frame.pane ?: GlassPane.CALM) },
                        curveGlass = { GlassCurveGlass() },
                        curveFrame = style.curve,
                        banner = state.banner?.let { b ->
                            {
                                UrgentBannerView(
                                    b, onClick = callbacks.onOpenNotes, width = maxWidth,
                                    modifier = Modifier
                                        .semantics { traversalIndex = TRAVERSAL_URGENT }
                                        .testTag(CalmTags.BANNER)
                                        .onGloballyPositioned { factsBounds.set(FactsBounds.BANNER, it.boundsInRoot()) }
                                )
                            }
                        },
                        scene = sceneBanner,
                        hero = {
                            if (ring) OrbitRingHero(
                                hero = state.hero,
                                meta = state.meta,
                                discs = OrbitDiscs.of(state.facts, state.basalNow, state.hero, light, banner = state.banner != null, mmol = state.hero.mmol, f = format),
                                now = state.now,
                                light = light,
                                banner = state.banner != null,
                                type = style.hero,
                                caption = caption,
                                onGlance = onGlance,
                                urgentLow = urgentLow,
                                // facts compact: the IOB disc and a running TT's disc toggle their cards (§3.1)
                                onIobDisc = { onFacts(FactsReveal.Event.TAP_IOB) },
                                onTarget = onTargetFact,
                                onBasal = callbacks.onLoop,
                                onTtDisc = { onFacts(FactsReveal.Event.TAP_TARGET) },
                                litDisc = when (if (reveal != FactsReveal.NONE) reveal else blink) {
                                    FactsReveal.IOB    -> DiscStation.IOB
                                    FactsReveal.TARGET -> DiscStation.TARGET
                                    FactsReveal.NONE   -> null
                                },
                                bounds = factsBounds,
                                summaryHeight = summaryHeight,
                                curveValueMax = style.curve.valueMax,
                                curve = {
                                    CalmCurve(
                                        data = curve, hero = state.hero, showForecast = state.showForecast, mmol = state.hero.mmol,
                                        modifier = Modifier.fillMaxSize(), range = range, onRangeCycle = onRangeCycle,
                                        lit = light == CalmLight.Light.LIT, frame = style.curve,
                                        onNowDot = { factsBounds.nowDot = it }
                                    )
                                },
                                modifier = covered,
                                onDigitsPlaced = { c ->
                                    val b = c.boundsInRoot()
                                    heroCentre.value = Offset(b.center.x - screenLeftPx, b.center.y - screenTopPx)
                                }
                            ) else HeroGroup(
                                // 64 dp, 56 with an URGENT banner (SCALE_REVIEW §5.2); the fit may take it to its floor (C11)
                                number = {
                                    DeviceHero(
                                        frame, state.hero, state.meta, compact = state.banner != null, light = light,
                                        // A's and C's digits sit above their frame's centre: the backdrop is centred on them
                                        onDigitsPlaced = { c ->
                                            val b = c.boundsInRoot()
                                            heroCentre.value = Offset(b.center.x - screenLeftPx, b.center.y - screenTopPx)
                                        },
                                        type = style.hero,
                                        // Glass: the loop line sits in the glucose glass under the number's words
                                        line = glasses != null && state.loopLine != null && linePlace == CalmQuiet.LinePlace.UNDER_HERO
                                    )
                                },
                                // A's words are inside its ring, B's inside its pane, C's inside its orbit
                                meta = { if (!frame.ownsWords) MetaLine(state.meta, hero = state.hero) },
                                gap = if (!frame.ownsWords && metaShown(state.meta, state.hero)) 4.dp else 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(covered)
                                    .then(
                                        // SF13: a small corner, so the touch outline never cuts the left end of a wide state pill;
                                        // Glass: the glucose glass's corner (the zone is as wide as the glass)
                                        if (onGlance != null) Modifier.clip(RoundedCornerShape(if (glasses != null) GlassCard.RADIUS else 12.dp)).clickable(onClickLabel = glanceLabel, role = Role.Button, onClick = onGlance)
                                        else Modifier
                                    )
                                    // merged: TalkBack reads the caption, the words stay on screen as they are
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = caption
                                        if (urgentLow) traversalIndex = TRAVERSAL_URGENT_LOW
                                    }
                                    .testTag(CalmTags.HERO)
                                    .calmSheetAnchor(CalmSheetAnchorSink.Kind.HERO) // KUSI: calm wizard (W3)
                                    .onGloballyPositioned {
                                        factsBounds.set(FactsBounds.HERO, it.boundsInRoot())
                                        // the hero group is as wide as the screen's text column and the digits sit on its
                                        // axis (HeroView), so its centre is the digits' centre (A and C report their digits
                                        // themselves; B's pane is centred in it, so its centre is the pane's)
                                        if (!frame.reportsDigits) {
                                            val p = it.positionInRoot()
                                            heroCentre.value = Offset(p.x - screenLeftPx + it.size.width / 2f, p.y - screenTopPx + it.size.height / 2f)
                                        }
                                    }
                            )
                        },
                        // redesign: only in an abnormal state, and only where no context row carries it (CalmQuiet)
                        line = state.loopLine?.takeIf { linePlace == CalmQuiet.LinePlace.UNDER_HERO }?.let { l ->
                            {
                                LoopLineView(
                                    l,
                                    Modifier
                                        .then(covered)
                                        .testTag(CalmTags.LOOP_LINE)
                                        .calmSheetAnchor(CalmSheetAnchorSink.Kind.LOOP_LINE) // KUSI: calm wizard (W3)
                                        .onGloballyPositioned { factsBounds.set(FactsBounds.LINE, it.boundsInRoot()) }
                                )
                            }
                        },
                        curve = {
                            if (!ring) CalmCurve(
                                data = curve,
                                hero = state.hero,
                                showForecast = state.showForecast,
                                mmol = state.hero.mmol,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(covered),
                                range = range,
                                onRangeCycle = onRangeCycle,
                                lit = light == CalmLight.Light.LIT,
                                frame = style.curve,
                                onNowDot = { factsBounds.nowDot = it },
                                // Glass: the scale row steps back under an open facts card (no text over text)
                                scaleHidden = reveal != FactsReveal.NONE
                            )
                        }
                    )
                }
                // ---- the thumb zone: measured before the middle, never shrinks, never moves
                // [middle] 16 [row] 12 [pill row] 8 [buttons]; without a row [middle] 12 [pill row] 8 [buttons] (FINAL_SPEC §2.1)
                val shownStrip = strip
                if (shownStrip != null) {
                    // CHANGE 3: the Undo strip in the row's slot (a higher row replaced it above, its dismissal stays)
                    Spacer(Modifier.height(CalmSize.IN_ZONE_GAP))
                    val appear = remember(shownStrip.id) { MutableTransitionState(stripMotion.reduced).apply { targetState = true } }
                    AnimatedVisibility(visibleState = appear, enter = fadeIn(stripMotion.tween(RowSwipe.STRIP_IN_MS))) {
                        UndoStrip(
                            shownStrip.d,
                            onUndo = {
                                if (strip == shownStrip) strip = null
                                callbacks.onUndoDismiss?.invoke(shownStrip.d.kind)
                            },
                            outline = style.readGroup is ReadGroup.Ring,
                            focusUndo = shownStrip.a11y,
                            modifier = Modifier.onGloballyPositioned { factsBounds.set(FactsBounds.ROW, it.boundsInRoot()) }
                        )
                    }
                } else state.context?.let { row ->
                    Spacer(Modifier.height(CalmSize.IN_ZONE_GAP))
                    val kind = RowDismiss.kindOf(row)
                    // CHANGE 3: a row moves only when it can be dismissed (never a bolus, a pod, the loop, the pump or URGENT LOW);
                    // "Carbs needed" not on a viewing-only phone (its OK dismisses AAPS's note, as before)
                    val swipeable = callbacks.onDismissRow != null && kind != null && !(kind == RowDismiss.Kind.CARBS && state.viewingOnly)
                    val ok: () -> Unit = { dismissRow(row, false) }
                    val hide: () -> Unit = { dismissRow(row, true) }
                    key(row::class) {
                        SwipeRow(
                            identity = RowDismiss.nameOf(row),
                            swipeable = swipeable,
                            tone = screenColors.tone(row.tone),
                            onCommit = { dismissRow(row, false) },
                            modifier = Modifier.onGloballyPositioned { factsBounds.set(FactsBounds.ROW, it.boundsInRoot()) }
                        ) {
                            ContextRowView(
                                row, state.capsule.pod?.patchPump ?: true, state.viewingOnly, callbacks, eatReminder,
                                // §7: what the pump delivers now, as the row's foot line (CalmQuiet)
                                foot = state.loopLine?.takeIf { linePlace == CalmQuiet.LinePlace.IN_ROW },
                                onOk = ok.takeIf { swipeable && (row is ContextRow.Low || row is ContextRow.CarbsRequired) },
                                hide = hide.takeIf { swipeable },
                                mmol = state.hero.mmol
                            )
                        }
                    }
                }
                val coveredZone = if (overlay != null) Modifier.semantics { hideFromAccessibility() } else Modifier
                // facts compact: the quiet pills, directly above their buttons; a tap lights a pill and opens its card
                FactsPills(
                    facts = state.facts, now = state.now, mmol = state.hero.mmol, style = style.facts, chips = style.chips,
                    reveal = reveal, blink = blink,
                    onPill = { r -> onFacts(if (r == FactsReveal.TARGET) FactsReveal.Event.TAP_TARGET else FactsReveal.Event.TAP_IOB) },
                    onEscape = { onFacts(FactsReveal.Event.ESCAPE) },
                    onTarget = onTargetFact, bounds = factsBounds, modifier = coveredZone
                )
                ThumbButtons(
                    viewingOnly = state.viewingOnly,
                    insulin = state.insulin,
                    justBolused = state.justBolused,
                    now = state.now,
                    onInsulin = onInsulin,
                    target = state.target.availability,
                    onTarget = onTarget,
                    onInsulinHold = onInsulinHold,
                    insulinHoldTab = insulinHoldTab,
                    onTargetHold = onTargetHold,
                    modifier = coveredZone,
                    patchPump = state.capsule.pod?.patchPump ?: true,
                    style = style.control
                )
                // Full AAPS left, More right: the add-on pair (§7: Full AAPS one tap from the home screen in every state)
                BottomRow(
                    state.notesCount, state.notesImportant, callbacks.onOpenNotes, pumpActivity,
                    onFullAaps = callbacks.onFullAaps, onMore = onMore, chips = style.chips
                )
            }
            // facts compact: the open card over the screen, anchored on its pill (nothing in the layout moves)
            FactsCardOverlay(
                reveal = reveal, facts = state.facts, now = state.now, mmol = state.hero.mmol, style = style.facts, chips = style.chips,
                bounds = factsBounds, origin = Offset(screenLeftPx, screenTopPx), row = state.context != null || strip != null,
                protectedKeys = listOfNotNull(
                    FactsBounds.ROW1,
                    FactsBounds.BANNER.takeIf { state.banner != null },
                    FactsBounds.HERO,
                    FactsBounds.LINE.takeIf { state.loopLine != null && linePlace == CalmQuiet.LinePlace.UNDER_HERO }
                ),
                // Orbit: the disc of the open card, never covered (the card floats above it when it has no room beside it)
                softKeys = listOfNotNull(
                    when (reveal) {
                        FactsReveal.IOB    -> FactsBounds.DISC_IOB
                        FactsReveal.TARGET -> FactsBounds.DISC_TARGET
                        FactsReveal.NONE   -> null
                    }?.takeIf { style.readGroup is ReadGroup.Ring }
                ),
                onCardTap = { onFacts(FactsReveal.Event.TAP_CARD) },
                onTouch = { onFacts(FactsReveal.Event.TOUCH_INSIDE) },
                onNoRoom = { r ->
                    // level 5: no card; the pill blinks lit, the details stay in TalkBack, the menu's strip, the sheets
                    if (reveal == r) reveal = FactsReveal.NONE
                    blink = r
                }
            )
            if (overlay != null) {
                val top = if (overlayOverRow1) 0.dp else with(capped) { (row1BottomPx - screenTopPx).coerceAtLeast(0f).toDp() }
                // m6: an open sheet is read first by TalkBack (its own traversal group before the screen's)
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(top = top + 6.dp)
                        // KUSI: calm wizard (W3): the calm sheet's anchors are measured from here
                        .calmSheetAnchor(CalmSheetAnchorSink.Kind.OVERLAY)
                        .semantics { isTraversalGroup = true; traversalIndex = TRAVERSAL_SHEET }
                ) { overlay() }
            }
        }
    }
}

/** CHANGE 3: the Undo strip in the slot: the dismissal, the dismissed row's place in the pick order, after TalkBack's Hide */
internal data class UndoSlot(val d: RowDismiss.Dismissal, val rank: Int, val a11y: Boolean, val id: Long)
