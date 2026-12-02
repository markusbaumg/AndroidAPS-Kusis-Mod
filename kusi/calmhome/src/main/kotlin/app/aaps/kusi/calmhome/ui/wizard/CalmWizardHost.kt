package app.aaps.kusi.calmhome.ui.wizard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.insulin.FlowLowWarning
import app.aaps.kusi.calmhome.model.insulin.FlowNotice
import app.aaps.kusi.calmhome.model.insulin.FlowScreen
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.calmhome.model.wizard.QuickWords
import app.aaps.kusi.calmhome.model.wizard.SheetBEntry
import app.aaps.kusi.calmhome.model.wizard.SheetBLive
import app.aaps.kusi.calmhome.model.wizard.SheetBOpening
import app.aaps.kusi.calmhome.model.wizard.SheetBPage
import app.aaps.kusi.calmhome.model.wizard.SheetBStart
import app.aaps.kusi.calmhome.model.wizard.StartValueRules
import app.aaps.kusi.calmhome.model.wizard.ValueBar
import app.aaps.kusi.calmhome.model.wizard.ValueBarRules
import app.aaps.kusi.calmhome.model.wizard.WizardHandOff
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.model.wizard.WizardScale
import app.aaps.kusi.calmhome.ui.CalmSheetAnchors
import app.aaps.kusi.calmhome.ui.insulin.InsulinFlowController
import app.aaps.kusi.calmhome.ui.insulin.checkFirst
import app.aaps.kusi.calmhome.ui.insulin.flowFingerstickMgdl
import app.aaps.kusi.calmhome.ui.insulin.noticeText
import app.aaps.kusi.calmhome.ui.sheets.dialogsOnlyText
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import kotlinx.coroutines.delay

/*
 * KUSI: calm wizard B "Ein Blatt", wired (build 1614, docs/kusi/insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md §24).
 *
 * The live host of the calm sheet: it turns the sheet's actions into the insulin flow's own calls
 * ([InsulinFlowController]) and gives the sheet the flow's live values in place of the prototype's stand-ins
 * ([SheetBWired]). Choosing a value never gives anything; the only ways out to insulin are today's [review], [quick]
 * and own-amount prepare, each behind a check that the live value is the drawn one (dosing review R10, R2), and each
 * ends in the unchanged S6 confirm and hold.
 */

/**
 * KUSI: calm wizard (build 1615, dosing review R11-3). Where the start value of one open sheet stands. It is applied at
 * most once per open, on the tab the sheet opens on, and it only ever goes down to 0.
 */
internal sealed interface StartState {

    /** set in the settings, not applied yet: it may still be applied on the first open frame (within 2 s, before any action) */
    data object Due : StartState

    /**
     * On screen and untouched (the provenance flag): [value] grams or IE on [mode] at [index], set at [at] (host clock).
     * The rules run on every frame; the first "no" takes it back to 0
     */
    data class Applied(val mode: WizardMode, val value: Double, val index: Int, val at: Long) : StartState

    /** withheld at the open or taken back ([withdrawn]): 0, and [why] while the value is untouched */
    data class Withheld(val why: StartValueRules.Why, val withdrawn: Boolean) : StartState

    /** no start value for this open any more: none set, or the user acted (the value is the user's own) */
    data object Spent : StartState
}

/**
 * One open calm sheet (one per open of the insulin sheet). The carbs value is not kept here: it is the flow's carbs
 * field (R5, one source); the insulin value is the sheet's own until "… IE prüfen" hands it to the own-amount path.
 *
 * KUSI: calm wizard (build 1615): [initialMode] is the tab it opens on (the setting "Insulin-Blatt öffnet mit", and
 * Kohlenhydrate in a low or with old glucose, [SheetBOpening]); [start] the two start values read at the open;
 * [openedAt] the host clock at the open (the start value's 2 s window and its 1,42 s tap lock, R11-3, R11-5).
 */
@Stable
internal class CalmWizardSession(
    val entry: SheetBEntry,
    val id: Int,
    initialMode: WizardMode = SheetBOpening.tab(entry),
    val start: SheetBStart = SheetBStart(),
    val openedAt: Long = 0L
) {

    var mode by mutableStateOf(initialMode)
    var page by mutableStateOf(SheetBPage.MAIN)

    /** the start value of the opening tab ([start]); none set = spent at once */
    var startState by mutableStateOf<StartState>(if (start.of(initialMode) > 0.0) StartState.Due else StartState.Spent)

    /**
     * Bumped whenever the code (not the user) changes the value: a start value applied or taken back. The dock and the
     * rows of Mehr then start their role lock ([app.aaps.kusi.calmhome.model.wizard.SheetBDock.RoleLock], R11-5)
     */
    var autoSeq by mutableIntStateOf(0)

    /** the insulin tab's value on its scale (bolus steps) */
    var insulinIndex by mutableIntStateOf(0)

    /** the start word the insulin value came from (its quick nominal); null = an own amount (R3) */
    var wordNominal by mutableStateOf<Double?>(null)

    /** the finger is on the bar */
    var touching by mutableStateOf(false)

    /** the host clock's time of the last value change (settle, §23.13 I5); MIN = never (a value at open is settled) */
    var changedAt by mutableLongStateOf(Long.MIN_VALUE)

    /** bumped once the settle time has passed, so the screen reads [settled] again */
    var settleTick by mutableIntStateOf(0)

    /** "Fingerstich eingeben": 1613's S1-F field shows while the calculator still needs it (Back returns to the sheet) */
    var fingerstick by mutableStateOf(false)

    private val bars = HashMap<WizardScale, ValueBar>()

    /** the bar of [scale] (one per mode and scale; a new max makes a new bar) */
    fun bar(scale: WizardScale): ValueBar = bars.getOrPut(scale) { ValueBar(scale) }

    fun settled(now: Long): Boolean {
        settleTick // read: the settle timer recomposes the reader
        return !touching && (changedAt == Long.MIN_VALUE || now - changedAt >= ValueBarRules.SETTLE_MS)
    }
}

/**
 * The sheet's actions → the flow. Pure of Compose so the tests drive it with a fake AAPS.
 *
 * @param onClose closes the insulin sheet (nothing given)
 * @param onCarbs the stock carbs dialog ("Nur KH eintragen"); null = not on this phone
 * @param onCalculator the stock calculator ("Ganzer AAPS-Rechner"); null = not on this phone
 */
internal class CalmWizardHost(
    val controller: InsulinFlowController,
    val session: CalmWizardSession,
    onClose: () -> Unit,
    onCarbs: (() -> Unit)?,
    onCalculator: (() -> Unit)?,
    private val clock: () -> Long
) {

    // code review F5: the host lives as long as the open sheet; the flow hands it its newest callbacks ([update])
    private var onClose: () -> Unit = onClose
    private var onCarbs: (() -> Unit)? = onCarbs
    private var onCalculator: (() -> Unit)? = onCalculator

    /** The newest callbacks of the composition that shows the sheet (the same routes the wired rows use) */
    fun update(onClose: () -> Unit, onCarbs: (() -> Unit)?, onCalculator: (() -> Unit)?) {
        this.onClose = onClose
        this.onCarbs = onCarbs
        this.onCalculator = onCalculator
    }

    fun carbsScale(s: WizardDialogUiState = controller.wizard.state.value): WizardScale = WizardScale.carbs(s.maxCarbs)

    /** The insulin tab's scale: up to the flow's effective max bolus (min with the hard limit), on the pump's step */
    fun insulinScale(): WizardScale {
        val max = controller.maxBolusEffective()
        return WizardScale.insulin(max, controller.bolusStep(max))
    }

    /** The sheet's value on its tab: the carbs field (never clamped, R4) or the session's insulin steps */
    fun index(): Int = if (session.mode == WizardMode.CARBS) controller.typedCarbs() ?: 0 else session.insulinIndex

    /** The start word the insulin value came from while it is still offered at that value (R3); null = none */
    fun word(quick: QuickAmountRules.State = controller.quickState()): QuickWords.Word? {
        val n = session.wordNominal ?: return null
        return QuickWords.insulin(quick, insulinScale()).firstOrNull { it.nominal == n && it.index == session.insulinIndex }
    }

    fun act(a: WizardAction) {
        // R11-3: a start value not applied yet is applied only before any action of this open (Mehr and the pages too)
        if (session.startState == StartState.Due) session.startState = StartState.Spent
        when (a) {
            WizardAction.Close, WizardAction.Cancel  -> onClose()
            WizardAction.BackPage, WizardAction.Back -> session.page = SheetBPage.MAIN
            WizardAction.OpenMehr                    -> session.page = SheetBPage.MEHR
            WizardAction.Details                     -> session.page = SheetBPage.DETAILS
            WizardAction.Adjust                      -> session.page = SheetBPage.ADJUST
            is WizardAction.Choose                   -> choose(a.mode)
            is WizardAction.Bar                      -> when {
                // code review F3: the lift always counts for the finger (never a sheet stuck on "touching"); its value
                // goes to the flow only while the sheet is open (the bar's lift grace has run: one input, not one per step)
                !a.touching          -> {
                    session.touching = false
                    // dosing review R11-F1: only a lift on another value makes it the user's own. A touch that ends on
                    // the untouched start value (a move under the first step, a flick the lift undid) keeps its flag, its
                    // time and its rules (no autoSeq bump: the code changed nothing)
                    if (controller.sheetOpen && set(a.index, word = null, settle = true)) userActed()
                }

                // R11-3, R11-F1: the touch itself changes no value (the rules pause under the finger, the dock says "Loslassen")
                controller.sheetOpen -> session.touching = true

                else                 -> Unit
            }

            // R11-F1: a step that changes the value makes it the user's own (a step against a wall changes nothing)
            is WizardAction.Nudge                    -> if (controller.sheetOpen && set(index() + a.direction.coerceIn(-1, 1), word = null, settle = false)) userActed()

            is WizardAction.QuickWord                -> if (controller.sheetOpen) {
                userActed()
                quickWord(a)
            }

            WizardAction.Exact                       -> if (controller.sheetOpen) {
                // R4: carbs on the sheet's keys (the flow's own carbs field); insulin is today's own amount screen (S4).
                // Dosing review R11-F1: opening Genau changes no value, so an untouched start value keeps its flag and its
                // rules: on the carbs tab the first key makes it the user's own; S4 starts empty and is its own path, and
                // Back returns to the untouched start value under its rules
                if (session.mode == WizardMode.CARBS) session.page = SheetBPage.EXACT else controller.openOwn()
            }

            // build 1615 (dosing review R10's hardening): keys, "Ohne Glukose" and Pen-Dosis count only on the entry screen
            is WizardAction.Key                      -> if (controller.sheetOpen && session.mode == WizardMode.CARBS && session.page == SheetBPage.EXACT) {
                userActed()
                controller.keyCarbs(a.key)
            }

            WizardAction.WithoutGlucose              -> if (controller.sheetOpen) {
                controller.withoutGlucose()
                session.page = SheetBPage.MAIN
            }

            WizardAction.Fingerstick                 -> if (controller.sheetOpen) session.fingerstick = true
            // code review F1 (1615): Pen-Dosis is S5's own path and never waited for the calculator (§23.14 "always"):
            // only the entry screen and a free flow, as in 1614 plus the hardening's entry screen
            WizardAction.Pen                         -> if (controller.onEntry) controller.openPen()
            WizardAction.FullCalculator              -> onCalculator?.invoke()
            WizardAction.CarbsOnly                   -> onCarbs?.invoke()
            is WizardAction.Review                   -> review(a.handOff)
            else                                     -> Unit
        }
    }

    /**
     * The one way from the sheet to insulin: today's paths, each refusing when the live value is not the drawn one.
     * @return whether a prepare started (or the carbs dialog opened)
     */
    fun review(h: WizardHandOff): Boolean {
        if (session.startState == StartState.Due) session.startState = StartState.Spent
        // code review F8 (build 1615, stricter only): every insulin hand-off counts only while the sheet is open on the
        // entry screen, as the start value's already does; "Nur KH eintragen" (no insulin) never waits
        if (h !is WizardHandOff.CarbsOnly && !controller.sheetOpen) return false
        val applied = session.startState as? StartState.Applied
        val started = when (h) {
            is WizardHandOff.CarbsOnly  -> return onCarbs?.let { it(); true } ?: false
            is WizardHandOff.Calculator -> when {
                h.insulin == null                                                -> false
                // R11-4: an untouched carbs start value: exactly its grams, the tap lock (R11-5) and its rules again at the tap,
                // then today's review with all its checks (H9 tag, current result, the drawn grams and IE, the role)
                applied != null && applied.mode == WizardMode.CARBS ->
                    session.mode == WizardMode.CARBS && h.carbs == applied.index && startTapOpen(applied) && startAllows(applied) &&
                        controller.reviewCalculator(h.insulin, h.carbs)
                else                                                             -> controller.reviewCalculator(h.insulin, h.carbs)
            }

            is WizardHandOff.Quick      -> applied == null && h.amount?.let { controller.quickNominal(h.nominal, it) } ?: false
            // R11-4: an untouched insulin start value never goes the own amount's way
            is WizardHandOff.Own        -> applied == null && controller.reviewSheetAmount(h.amount)
            is WizardHandOff.Start      -> reviewStart(h.amount)
            WizardHandOff.Nothing       -> false
        }
        // dosing review R10-1 (b): while AAPS checks, the sheet is on its main page (the number and its reasons, nothing
        // that changes the calculator's inputs is on screen); Cancel and every refusal come back to it
        if (started) session.page = SheetBPage.MAIN
        return started
    }

    /**
     * A start word (code review F2): on the Insulin tab only the word that is offered now at that value, with the
     * nominal the tap carried; when it is gone (an SMB started, the quick amounts went off between the frame and the
     * tap) the tap does nothing, so a word is never recorded as an own amount (R3). Carbs words are grams only.
     */
    private fun quickWord(a: WizardAction.QuickWord) {
        if (session.mode == WizardMode.CARBS) {
            set(a.index, word = null, settle = false)
            return
        }
        val w = QuickWords.insulin(controller.quickState(), insulinScale()).firstOrNull { it.index == a.index && (a.nominal == null || it.nominal == a.nominal) }
            ?: return
        set(a.index, word = w, settle = false)
    }

    /**
     * R11-4: "… IE prüfen" on the untouched insulin start value. Refused (nothing prepared) unless the value on the sheet
     * is exactly the applied start value, the tap lock has passed (R11-5), its rules still allow exactly this amount now,
     * and the flow's own checks hold ([InsulinFlowController.reviewStartAmount]: the quick amounts offered now, the pump
     * step, the max bolus, the entry screen)
     */
    private fun reviewStart(amount: Double): Boolean {
        val s = session.startState as? StartState.Applied ?: return false
        if (s.mode != WizardMode.INSULIN || session.mode != WizardMode.INSULIN || session.insulinIndex != s.index) return false
        if (kotlin.math.abs(s.value - amount) >= InsulinFlowController.SHEET_EPS || kotlin.math.abs(insulinScale().value(s.index) - amount) >= InsulinFlowController.SHEET_EPS) return false
        if (!startTapOpen(s) || !startAllows(s)) return false
        return controller.reviewStartAmount(amount)
    }

    /** R11-5: no tap on an untouched start value before 1 420 ms after the open nor 800 ms after it was set */
    private fun startTapOpen(s: StartState.Applied): Boolean {
        val now = clock()
        return now - session.openedAt >= StartValueRules.TAP_AFTER_OPEN_MS && now - s.at >= StartValueRules.TAP_AFTER_SHOWN_MS
    }

    /** The start value's rules allow exactly [s] now (the newest frame's home facts, the flow's live values) */
    private fun startAllows(s: StartState.Applied): Boolean {
        val home = lastHome ?: return false
        return StartValueRules.of(s.mode, session.start, startFacts(home)) == StartValueRules.Result.Apply(s.value)
    }

    // ---- KUSI: calm wizard (build 1615, dosing review R11-3): the start value

    /** the newest frame's home facts ([startTick]) */
    private var lastHome: StartValueRules.Home? = null

    /**
     * Calm home's facts for the start rules this frame: the sheet's own low rule (Calm home's low, or a typed fingerstick
     * below LOW, as the red card: [fingerstickMgdl] from [flowFingerstickMgdl]) and what the mapper built
     */
    fun startHome(state: CalmHomeState, fingerstickMgdl: Double?, hourOfDay: Int = StartValueRules.hourOf(state.now)): StartValueRules.Home {
        val low = FlowLowWarning.source(state.hero.range, fingerstickMgdl) != null
        return StartValueRules.home(state, low, hourOfDay)
    }

    /** The rules' facts: Calm home's [home] and the flow's live values (quick amounts, glucose, max bolus, step, max carbs) */
    fun startFacts(home: StartValueRules.Home): StartValueRules.Facts {
        val max = controller.maxBolusEffective()
        return StartValueRules.Facts(
            home = home,
            glucoseNotFresh = controller.home.needsFingerstick || controller.needsFingerstickNow(),
            quick = controller.quickState(),
            maxBolus = max,
            hardLimitTop = SheetBLive.wallIsHardLimit(controller.backendMaxBolus(), controller.backendHardLimit()),
            step = controller.bolusStep(session.start.insulinU.takeIf { it > 0.0 } ?: max),
            maxCarbs = controller.wizard.state.value.maxCarbs
        )
    }

    /**
     * Every frame of the calm sheet (a SideEffect of the flow; tests call it directly). Due: applied on the first frame the
     * sheet is open (the calculator ready, the entry screen, nothing preparing), within [StartValueRules.APPLY_WINDOW_MS]
     * of the open, if its rules allow it; else withheld with the reason. Applied and untouched: the rules again, and the
     * first "no" takes the value back to 0 with the reason (never while a prepare runs or the finger is on the bar).
     */
    fun startTick(home: StartValueRules.Home) {
        lastHome = home
        when (val s = session.startState) {
            StartState.Due        -> {
                if (clock() - session.openedAt > StartValueRules.APPLY_WINDOW_MS) {
                    session.startState = StartState.Withheld(StartValueRules.Why.Late, withdrawn = false)
                    logStart("withheld", StartValueRules.Why.Late)
                    return
                }
                if (!controller.sheetOpen) return
                when (val r = StartValueRules.of(session.mode, session.start, startFacts(home))) {
                    StartValueRules.Result.None        -> session.startState = StartState.Spent
                    is StartValueRules.Result.Withheld -> {
                        session.startState = StartState.Withheld(r.why, withdrawn = false)
                        logStart("withheld", r.why)
                    }

                    is StartValueRules.Result.Apply    -> applyStart(r.value)
                }
            }

            is StartState.Applied -> {
                if (!controller.sheetOpen || session.touching) return
                val r = StartValueRules.of(s.mode, session.start, startFacts(home))
                if (r != StartValueRules.Result.Apply(s.value)) withdrawStart((r as? StartValueRules.Result.Withheld)?.why ?: StartValueRules.Why.Late)
            }

            else                  -> Unit
        }
    }

    /** The start value onto the opening tab: the same field and call as the bar (carbs), the session's steps (insulin) */
    private fun applyStart(value: Double) {
        val now = clock()
        when (session.mode) {
            WizardMode.CARBS   -> {
                val g = value.toInt()
                if (!controller.setCarbs(g)) {
                    session.startState = StartState.Spent
                    return
                }
                session.startState = StartState.Applied(WizardMode.CARBS, value, g, now)
            }

            WizardMode.INSULIN -> {
                val scale = insulinScale()
                val i = scale.indexOf(value)
                // never floored silently (R2): a value off the scale's grid is withheld with words
                if (i <= 0 || kotlin.math.abs(scale.value(i) - value) >= InsulinFlowController.SHEET_EPS) {
                    session.startState = StartState.Withheld(StartValueRules.Why.NotOnStep(value), withdrawn = false)
                    logStart("withheld", StartValueRules.Why.NotOnStep(value))
                    return
                }
                session.insulinIndex = i
                session.wordNominal = null
                controller.clearNotice()
                session.startState = StartState.Applied(WizardMode.INSULIN, value, i, now)
            }
        }
        // a value at open is settled at once, drawn exactly like a chosen one
        session.changedAt = Long.MIN_VALUE
        session.autoSeq++
        logStart("applied", null)
    }

    /** The untouched start value back to 0, with [why]; it is never applied again in this open */
    private fun withdrawStart(why: StartValueRules.Why) {
        when (session.mode) {
            WizardMode.CARBS   -> controller.setCarbs(0)
            WizardMode.INSULIN -> {
                session.insulinIndex = 0
                session.wordNominal = null
            }
        }
        session.changedAt = Long.MIN_VALUE
        session.startState = StartState.Withheld(why, withdrawn = true)
        session.autoSeq++
        logStart("taken back", why)
    }

    /** dosing review R11 (recommended): one log line per start value applied, withheld or taken back, with its reason */
    private fun logStart(what: String, why: StartValueRules.Why?) {
        val unit = if (session.mode == WizardMode.CARBS) "g" else "U"
        controller.log("start value ${session.start.of(session.mode)} $unit on ${session.mode} $what" + (why?.let { ": $it" } ?: ""))
    }

    /**
     * R11-3: a changed value (a lift on another value, a ± step that moved), a start word, a key or a tab switch: the
     * value is the user's own from now on. Dosing review R11-F1: a touch that ends on the same value and Genau are not
     * changes, so they keep an untouched start value under its rules
     */
    private fun userActed() {
        if (session.startState != StartState.Spent) session.startState = StartState.Spent
    }

    /** The reason a withheld start value shows (only while the value is untouched), null = none */
    fun startWhy(): StartValueRules.Why? = (session.startState as? StartState.Withheld)?.why

    /** The value on screen is the untouched start value */
    fun startShown(): Boolean = session.startState is StartState.Applied

    /** A tab switch clears the value of the tab you leave (I6): the carbs field goes to 0 g, the insulin value to 0 */
    private fun choose(mode: WizardMode) {
        // R5: the tabs are inert like the bar while the calculator is not ready, a prepare runs or the flow is closed
        if (mode == session.mode || !controller.sheetOpen) return
        // R11-3: a tab switch starts at 0, never at that tab's start value
        userActed()
        if (session.mode == WizardMode.CARBS) {
            val s = controller.wizard.state.value
            // the calculator must not keep grams the sheet no longer shows (R5); refused while the keys are closed
            if (((controller.typedCarbs() ?: 0) != 0 || s.carbs != 0) && !controller.setCarbs(0)) return
        }
        session.insulinIndex = 0
        session.wordNominal = null
        session.mode = mode
        session.page = SheetBPage.MAIN
        session.touching = false
        session.changedAt = Long.MIN_VALUE
    }

    /**
     * Sets the tab's value. [settle]: a drag's value waits [ValueBarRules.SETTLE_MS] with the finger up before "… prüfen"
     * (I5); a start word, a step and a key are deliberate taps and count at once, as in the prototype.
     * @return whether the value changed (build 1615, dosing review R11-F1: only a changed value spends a start value)
     */
    private fun set(newIndex: Int, word: QuickWords.Word?, settle: Boolean): Boolean {
        val changed = when (session.mode) {
            WizardMode.CARBS   -> {
                val g = newIndex.coerceIn(0, carbsScale().maxIndex)
                val before = controller.typedCarbs() ?: 0
                controller.setCarbs(g) && g != before
            }

            WizardMode.INSULIN -> {
                val i = newIndex.coerceIn(0, insulinScale().maxIndex)
                val moved = i != session.insulinIndex
                session.insulinIndex = i
                session.wordNominal = word?.nominal
                // code review N6: a new amount clears the words of a refused or expired confirm, as the carbs field does
                if (moved) controller.clearNotice()
                moved
            }
        }
        if (changed) session.changedAt = if (settle) clock() else Long.MIN_VALUE
        return changed
    }
}

/** The view the sheet draws for [session], from the flow's live state */
internal fun CalmWizardHost.view(anchors: CalmSheetAnchors?, now: Long, exactText: String?): CalmWizardView = CalmWizardView(
    variant = CalmWizardVariant.ONE_SHEET,
    mode = session.mode,
    index = index(),
    editing = session.touching,
    settled = session.settled(now),
    exactText = if (session.mode == WizardMode.CARBS && session.page == SheetBPage.EXACT) exactText else null,
    page = session.page,
    entry = session.entry,
    heroBottom = anchors?.heroBottom,
    capsuleBottom = anchors?.capsuleBottom,
    belowHeroTop = anchors?.belowHeroTop,
    heroTop = anchors?.heroTop,
    session = session.id,
    autoSeq = session.autoSeq,
    startShown = startShown()
)

/**
 * The flow's live values for the sheet ([SheetBWired]). Composable for the flow's own words (notices, "AAPS dialogs
 * only", the pod) that 1613's S1 shows.
 */
@Composable
internal fun CalmWizardHost.wired(
    state: CalmHomeState,
    screen: FlowScreen,
    wiz: WizardDialogUiState,
    anyAmountAllowed: Boolean,
    hasCarbs: Boolean,
    hasCalculator: Boolean
): SheetBWired {
    val quick = controller.quickState()
    val maxBolus = controller.maxBolusEffective()
    val glucoseMissing = controller.needsFingerstickNow()
    val low = FlowLowWarning.source(state.hero.range, flowFingerstickMgdl(state, controller, wiz, controller.fingerstickResult())) != null
    val fromWord = session.mode == WizardMode.INSULIN && session.wordNominal != null
    val word = word(quick)
    val gate = SheetBLive.gate(
        session.mode, wiz, controller.busy, controller.typedCarbs(), glucoseMissing, fromWord, quick, wordOffered = word != null, anyAmountAllowed = anyAmountAllowed
    )
    val lines = mutableListOf<Pair<String, Boolean>>()
    val notice = (screen as? FlowScreen.Entry)?.notice
    notice?.let { lines += noticeText(it) to (it !is FlowNotice.Refused) }
    if (wiz.forcedRecordOnly && notice != FlowNotice.CannotDeliver) lines += stringResource(R.string.kusi_ins_cannot_deliver) to true
    (state.insulin as? InsulinAvailability.DialogsOnly)?.reason?.let { r ->
        // UX review M2: with old glucose the amber card already says it (with the age and the value): one message, not two
        if (!(glucoseMissing && r == DialogsOnlyReason.GLUCOSE_OLD)) lines += dialogsOnlyText(r, state.loopAgeMin, state.capsule.pod?.patchPump ?: true) to r.checkFirst()
    }
    // dosing review R10-2: "waits for the new reading" only while the sensor counts; with old or missing glucose the
    // card and "Fingerstich eingeben" say what is needed (the view model has no reading then: readingAt is null)
    if (session.mode == WizardMode.CARBS && !glucoseMissing && SheetBLive.waitsForReading(wiz, controller.home.bgTimestamp)) {
        lines += stringResource(R.string.kusi_wizb_waits_reading) to false
    }
    return SheetBWired(
        maxBolus = maxBolus,
        bolusStep = controller.bolusStep(maxBolus),
        hardLimit = SheetBLive.wallIsHardLimit(controller.backendMaxBolus(), controller.backendHardLimit()),
        resultCurrent = controller.resultCurrent(wiz),
        glucoseMissing = glucoseMissing,
        low = low,
        lowCarbsOnly = low && hasCarbs,
        gate = gate,
        word = word,
        lines = lines,
        carbsOnly = hasCarbs,
        fullCalculator = hasCalculator,
        pen = anyAmountAllowed,
        open = controller.sheetOpen,
        calcRows = SheetBLive.calcRowGate(controller.primary(), controller.busy),
        startWhy = startWhy(),
        startShown = startShown()
    )
}

/**
 * Keeps the bar on the host's value while the finger is up (a refused or outside value goes back), and runs the settle
 * timer. Code review F3: a drag that ends without a lift (a new bar after a max change, no bar while the sheet is not
 * open, the sheet leaves the screen) ends the touch, so "… prüfen" never waits for a finger that is gone.
 */
@Composable
internal fun SyncBar(session: CalmWizardSession, bar: ValueBar?, index: Int, clock: () -> Long) {
    SideEffect {
        if (bar != null && !bar.touching && bar.index != index.coerceIn(0, bar.scale.maxIndex)) bar.set(index, clock())
    }
    DisposableEffect(bar) { onDispose { session.touching = false } }
    LaunchedEffect(session.changedAt, session.touching) {
        if (session.changedAt != Long.MIN_VALUE && !session.touching) {
            delay(ValueBarRules.SETTLE_MS + 1)
            session.settleTick++
        }
    }
}
