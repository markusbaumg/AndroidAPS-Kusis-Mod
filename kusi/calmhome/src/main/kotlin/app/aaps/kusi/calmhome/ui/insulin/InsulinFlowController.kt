package app.aaps.kusi.calmhome.ui.insulin

import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.clientcontrol.FailureReason
import app.aaps.core.interfaces.queue.SmbPause
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.insulin.CalmBatchActions
import app.aaps.kusi.calmhome.model.insulin.ConfirmFrame
import app.aaps.kusi.calmhome.model.insulin.FingerstickRules
import app.aaps.kusi.calmhome.model.insulin.FlowHomeEvents
import app.aaps.kusi.calmhome.model.insulin.FlowIntent
import app.aaps.kusi.calmhome.model.insulin.FlowNotice
import app.aaps.kusi.calmhome.model.insulin.FlowScreen
import app.aaps.kusi.calmhome.model.insulin.GlucoseSource
import app.aaps.kusi.calmhome.model.insulin.HoldEndCheck
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel.enabled
import app.aaps.kusi.calmhome.model.insulin.KeypadRules
import app.aaps.kusi.calmhome.model.insulin.PenAmountRule
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.widget.WidgetLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs

/**
 * KUSI: insulin flow (ENGINEERING_PLAN §4.2). The state machine of one open Calm insulin flow. It owns the **one**
 * prepared id (calculator or batch), and every way out discards it: Cancel, Back, the expiry, a home event (lock,
 * urgent alarm, screen off), a refusal at the end of the hold, and [close]. A prepare result that arrives after an exit
 * is discarded at once, so the stock SMB pause never outlives the screen that asked for it. A commit is consume-once
 * and runs in the app scope ([scope]), so leaving the screen never cancels a commit half way (D9).
 *
 * Nothing here computes a dose: amounts are the stock calculator view model's ([WizardPort]) or the master's prepared
 * offer; the batches are [CalmBatchActions], built as the stock insulin dialog builds them.
 *
 * Threading: the controller's state is touched on [ui] only (the main thread; a test dispatcher in tests). Prepare and
 * commit run in [scope] (the app scope) and post their results back to [ui].
 */
class InsulinFlowController(
    private val backend: InsulinFlowBackend,
    private val scope: CoroutineScope,
    private val ui: CoroutineContext,
    /** monotonic milliseconds, for the confirm's 2-minute expiry */
    private val monoMs: () -> Long = { System.nanoTime() / 1_000_000L }
) {

    /** The home facts the flow checks live and at the end of the hold; set by the host on every tick */
    data class Home(
        val insulin: InsulinAvailability = InsulinAvailability.Normal,
        val penAvailability: InsulinAvailability = InsulinAvailability.Normal,
        val deltaMgdl: Double? = null,
        val bgMgdl: Double? = null,
        val bgTimestamp: Long? = null,
        val mmol: Boolean = true,
        val needsFingerstick: Boolean = false,
        val anyAmountAllowed: Boolean = true
    )

    val wizard: WizardPort = backend.newWizard()

    private val _screen = MutableStateFlow<FlowScreen>(FlowScreen.Entry())
    val screen: StateFlow<FlowScreen> = _screen.asStateFlow()

    // ---- the typed fields (what the field shows is what goes in) ----
    val carbsText = MutableStateFlow("")
    val fingerstickText = MutableStateFlow("")

    /** the fingerstick text the user confirmed with "Yes, … is right" */
    val farConfirmedFor = MutableStateFlow<String?>(null)

    /** S1-F: the keys go to the fingerstick field (true) or to Carbs */
    val fingerstickFocused = MutableStateFlow(true)

    /**
     * The typed fingerstick has been handed to the calculator ("Use …" or a tap on Carbs, F1): only then may a Review use
     * it. Any key on the fingerstick field takes it back, so the calculator never holds a value the field does not show.
     */
    val fingerstickUsed = MutableStateFlow(false)
    val ownText = MutableStateFlow("")
    val ownEatingSoon = MutableStateFlow(false)
    val penText = MutableStateFlow("")

    /** minutes ago: 0 = now (the default, never remembered) */
    val penOffsetMin = MutableStateFlow(0)
    val penOther = MutableStateFlow(false)
    val penInsulins = MutableStateFlow<Pair<List<PenInsulin>, Int>?>(null)
    val penInsulinIndex = MutableStateFlow<Int?>(null)

    var home: Home = Home()

    private data class Pending(val id: Long, val batch: Boolean)

    private var pending: Pending? = null
    private var generation = 0
    private var closeAtMs: Long = 0L
    var closed = false
        private set

    /** For tests and the review: every id this flow discarded, in order */
    val discarded = mutableListOf<Long>()

    /** For tests and the review: every id this flow handed to a commit */
    val committed = mutableListOf<Long>()

    // ---- reads ----

    val busy: Boolean get() = _screen.value is FlowScreen.Preparing || _screen.value is FlowScreen.Committing

    fun typedCarbs(): Int? = KeypadRules.parseInt(carbsText.value)

    fun maxBolusEffective(): Double = PenAmountRule.effectiveMax(backend.maxBolus(), backend.hardLimit())

    fun fingerstickResult(): FingerstickRules.Result? {
        val text = fingerstickText.value
        if (text.isEmpty()) return null
        return FingerstickRules.check(KeypadRules.parse(text), home.mmol, home.bgMgdl, farConfirmedFor.value == text)
    }

    /**
     * The fingerstick is in the calculator and it is what the field shows: handed over ([fingerstickUsed]), still passing
     * its checks, and the view model's glucose equal to the typed value (F1). A value equal to the old sensor value
     * counts too (the stock `updateBg` does not mark an unchanged value as edited).
     */
    fun fingerstickInCalculator(): Boolean {
        if (!fingerstickUsed.value) return false
        val s = wizard.state.value
        val typed = KeypadRules.parse(fingerstickText.value) ?: return false
        return s.useBg && fingerstickResult() is FingerstickRules.Result.Ok && abs(s.bg - typed) < 1e-9
    }

    /** The calculator's glucose source; a view model glucose that is not the field's is never "fingerstick" */
    fun glucoseSource(): GlucoseSource {
        val s = wizard.state.value
        return when {
            !s.useBg                   -> GlucoseSource.NONE
            fingerstickInCalculator() -> GlucoseSource.FINGERSTICK
            else                       -> GlucoseSource.SENSOR
        }
    }

    /**
     * S1-F applies (the field, its focus and the "," key stay, F1): the calculator uses glucose and has no fingerstick
     * from the field, while the sensor reading is old, missing or flagged ([home]'s 9-min rule), the view model has no
     * glucose of its own (F2: `doCalc` would leave the glucose out), or it holds a value the field does not show.
     */
    fun needsFingerstickNow(): Boolean {
        val s = wizard.state.value
        if (!s.initialized || !s.useBg || fingerstickInCalculator()) return false
        return home.needsFingerstick || InsulinFlowModel.sensorMissing(s) || s.bgEdited
    }

    fun primary(): InsulinFlowModel.Primary = InsulinFlowModel.primary(
        s = wizard.state.value,
        typedCarbs = typedCarbs(),
        fingerstickStep = needsFingerstickNow(),
        fingerstick = fingerstickResult(),
        busy = busy,
        hasAction = wizard.hasAction()
    )

    fun quickState(): QuickAmountRules.State {
        val s = wizard.state.value
        return QuickAmountRules.state(
            availability = home.insulin,
            needsFingerstick = home.needsFingerstick,
            deltaMgdl = home.deltaMgdl,
            carbsTyped = (typedCarbs() ?: 0) > 0,
            vmInitialized = s.initialized,
            forcedRecordOnly = s.forcedRecordOnly,
            smbBeingDelivered = s.smbBeingDelivered,
            busy = busy,
            anyAmountAllowed = home.anyAmountAllowed,
            maxBolus = maxBolusEffective(),
            step = backend::bolusStep
        )
    }

    fun ownAmount(): Double? = KeypadRules.parse(ownText.value)

    /** The own amount as it is sent: floored to the pump step (stock `buildActions`) */
    fun ownFloored(): Double? = ownAmount()?.takeIf { it > 0.0 }?.let { app.aaps.core.interfaces.utils.Round.floorTo(it, backend.bolusStep(it)) }

    fun ownAboveMax(): Boolean = (ownAmount() ?: 0.0) > maxBolusEffective() + 0.0005

    fun ownReviewEnabled(): Boolean {
        val f = ownFloored() ?: return false
        return f > 0.0 && !ownAboveMax() && wizard.state.value.initialized && !wizard.state.value.forcedRecordOnly && !busy
    }

    fun penCheck(): PenAmountRule.Result = PenAmountRule.check(KeypadRules.parse(penText.value), backend.maxBolus(), backend.hardLimit())

    fun penReviewEnabled(): Boolean {
        val r = penCheck()
        return (r is PenAmountRule.Result.Ok || r is PenAmountRule.Result.AboveMax) && wizard.state.value.initialized && !busy
    }

    fun remainingMs(): Long = (closeAtMs - monoMs()).coerceAtLeast(0L)

    /** The stock eating-soon preset for S4's switch (read only) */
    fun eatingSoonPreset(): CalmBatchActions.EatingSoon? = backend.eatingSoon()

    fun backendMaxBolus(): Double = backend.maxBolus()

    fun backendHardLimit(): Double = backend.hardLimit()

    fun bolusStep(amount: Double): Double = backend.bolusStep(amount)

    /** KUSI: calm wizard (build 1615, R11): a log line (start values applied, withheld, taken back); log only */
    fun log(message: String) = runCatching { backend.log(message) }.let { }

    // ---- keys ----

    /**
     * Keys count only while the calculator is ready and nothing is being prepared: before its init the view model would
     * drop (or reset) what was typed, and during "Checking with AAPS …" the master may or may not see it
     */
    private val keysOpen: Boolean get() = wizard.state.value.initialized && !busy && !closed

    fun keyCarbs(key: KeypadRules.Key) {
        if (!keysOpen) return
        val edit = KeypadRules.apply(KeypadRules.Field.CARBS, carbsText.value, key)
        if (!edit.accepted) return
        carbsText.value = edit.text
        val g = KeypadRules.parseInt(edit.text) ?: 0
        val max = wizard.state.value.maxCarbs
        // only an accepted value reaches the view model: its clamp never acts silently (MC5)
        if (max <= 0 || g <= max) wizard.updateCarbs(g)
        clearEntryNotice()
    }

    /**
     * A key on the fingerstick field. It only edits the field: the calculator gets the value when the user hands it over
     * ([useFingerstick]), never digit by digit (F1: "12" of "12,4" is a valid glucose, the "," must stay on this field).
     */
    fun keyFingerstick(key: KeypadRules.Key) {
        if (!keysOpen) return
        val field = if (home.mmol) KeypadRules.Field.FINGERSTICK_MMOL else KeypadRules.Field.FINGERSTICK_MGDL
        val edit = KeypadRules.apply(field, fingerstickText.value, key)
        if (!edit.accepted) return
        fingerstickText.value = edit.text
        fingerstickUsed.value = false
        clearEntryNotice()
    }

    /** "Yes, … is right" for the typed far value (it is handed over with "Use …" or a tap on Carbs, as any other) */
    fun confirmFar() {
        if (!keysOpen) return
        farConfirmedFor.value = fingerstickText.value
    }

    /**
     * "Use 8,4" on S1-F, or a tap on Carbs: the field is left. A value that passes its checks goes to the calculator
     * (the stock `updateBg`, its own clamp to the stock range) and S1-F lifts; any other value stays in the field, unused.
     */
    fun useFingerstick() {
        if (!keysOpen) return
        fingerstickFocused.value = false
        val typed = KeypadRules.parse(fingerstickText.value)
        if (fingerstickResult() is FingerstickRules.Result.Ok && typed != null) {
            wizard.updateBg(typed)
            fingerstickUsed.value = true
        }
        clearEntryNotice()
    }

    /** A tap on the fingerstick field: the keys go there again */
    fun focusFingerstick() {
        if (!keysOpen) return
        fingerstickFocused.value = true
        showCalc()
    }

    /** A tap on the Carbs field: on S1-F this leaves the fingerstick field ([useFingerstick]) */
    fun focusCarbs() {
        if (!keysOpen) return
        if (needsFingerstickNow()) useFingerstick() else fingerstickFocused.value = false
        showCalc()
    }

    /** "No meter? Calculate without glucose" (stock toggle: also turns the TT off, which the chips then show) */
    fun withoutGlucose() {
        if (!keysOpen) return
        wizard.toggleBg(false)
        clearEntryNotice()
    }

    fun keyOwn(key: KeypadRules.Key) {
        if (busy || closed) return
        val step = backend.bolusStep(KeypadRules.parse(ownText.value) ?: 1.0)
        val edit = KeypadRules.apply(KeypadRules.Field.INSULIN, ownText.value, key, KeypadRules.decimalsFor(step))
        if (edit.accepted) ownText.value = edit.text
    }

    fun keyPen(key: KeypadRules.Key) {
        if (busy || closed) return
        val edit = KeypadRules.apply(KeypadRules.Field.PEN, penText.value, key)
        if (edit.accepted) penText.value = edit.text
    }

    /** Own amount's eating-soon switch (off on every open); not while a prepare runs */
    fun setOwnEatingSoon(on: Boolean) {
        if (!busy && !closed) ownEatingSoon.value = on
    }

    /** Pen dose's "When": minutes ago (0 = now) and whether "Other" is open; not while a prepare runs */
    fun setPenWhen(minutesAgo: Int, other: Boolean) {
        if (busy || closed) return
        penOther.value = other
        penOffsetMin.value = minutesAgo.coerceIn(0, PEN_MAX_AGO_MIN)
    }

    /** Pen dose's "Which insulin": the next one of AAPS's list; not while a prepare runs */
    fun nextPenInsulin() {
        if (busy || closed) return
        val list = penInsulins.value?.first.orEmpty()
        if (list.isEmpty()) return
        val k = list.indexOfFirst { it.index == penInsulinIndex.value }
        penInsulinIndex.value = list[(k + 1).mod(list.size)].index
    }

    private fun clearEntryNotice() {
        (_screen.value as? FlowScreen.Entry)?.let { if (it.notice != null) _screen.value = it.copy(notice = null) }
    }

    /**
     * KUSI: calm wizard (build 1614, code review N6). A new value on the calm sheet's Insulin tab clears a refused or
     * expired confirm's words, as a key on S1 and a carbs value on the sheet do (display only)
     */
    fun clearNotice() = clearEntryNotice()

    // ---- navigation inside the flow ----

    fun showWhy() = (_screen.value as? FlowScreen.Entry)?.let { _screen.value = it.copy(sub = FlowScreen.Entry.Sub.WHY) }
    fun showAdjust() = (_screen.value as? FlowScreen.Entry)?.let { _screen.value = it.copy(sub = FlowScreen.Entry.Sub.ADJUST) }
    fun showCalc() = (_screen.value as? FlowScreen.Entry)?.let { _screen.value = it.copy(sub = FlowScreen.Entry.Sub.CALC) }

    fun openOwn() {
        if (busy) return
        // nothing prepared survives a screen change (stricter only; the UI offers this from S1 only)
        discardPending()
        ownText.value = ""
        ownEatingSoon.value = false
        _screen.value = FlowScreen.Own()
    }

    /** Pen dose: the field is empty on open (the calculator's answer is never put into it) */
    fun openPen() {
        if (busy) return
        discardPending()
        penText.value = ""
        penOffsetMin.value = 0
        penOther.value = false
        _screen.value = FlowScreen.Pen()
        scope.launch {
            val list = runCatching { backend.penInsulins() }.getOrNull()
            withContext(ui) {
                penInsulins.value = list
                if (penInsulinIndex.value == null) penInsulinIndex.value = list?.second
            }
        }
    }

    /** Back on S2–S5 (and the lock view's "back" when it came from a fingerstick): to the calculator */
    fun backToEntry() {
        discardPending()
        _screen.value = FlowScreen.Entry()
    }

    // ---- prepare ----

    fun review() {
        val p = primary()
        if (!p.enabled || busy) return
        val s = wizard.state.value
        val source = glucoseSource()
        // F1/F2: a sensor source needs the view model's own glucose, a fingerstick source the field's value in it
        if (source == GlucoseSource.SENSOR && (InsulinFlowModel.sensorMissing(s) || s.bgEdited)) return
        // the glucose the prepare takes from the same state (display only: the confirm's low line, M2/N1)
        val bgMgdl = if (source != GlucoseSource.NONE && s.bg > 0.0) FingerstickRules.toMgdl(s.bg, home.mmol) else null
        val intent = FlowIntent.Wizard(source, s.insulinAfterConstraints, s.carbs, bgMgdl)
        startPrepare(intent, _screen.value.entryOrSelf()) { wizard.prepare() }
    }

    fun quick(pill: QuickAmountRules.Pill) {
        if (busy) return
        val q = quickState() as? QuickAmountRules.State.Offered ?: return
        val p = q.pills.firstOrNull { it.nominal == pill.nominal && !it.aboveMax } ?: return
        val actions = CalmBatchActions.pump(p.amount, backend.bolusStep(p.amount), null, backend.now())
        if (actions.isEmpty()) return
        startPrepare(FlowIntent.Quick(p.amount), FlowScreen.Entry()) { backend.prepareBatch(actions) }
    }

    fun reviewOwn() {
        if (!ownReviewEnabled()) return
        val amount = ownFloored() ?: return
        val tt = if (ownEatingSoon.value) backend.eatingSoon() else null
        prepareOwn(amount, tt, FlowScreen.Own())
    }

    /** S4's prepare, also the calm sheet's own amount (KUSI: calm wizard): the same batch and the same [startPrepare] */
    private fun prepareOwn(amount: Double, tt: CalmBatchActions.EatingSoon?, from: FlowScreen) {
        val actions = CalmBatchActions.pump(amount, backend.bolusStep(amount), tt, backend.now())
        if (actions.isEmpty()) return
        startPrepare(FlowIntent.Own(amount, tt), from) { backend.prepareBatch(actions) }
    }

    // ---- KUSI: calm wizard (build 1614). The calm sheet's entry points: each checks that what the sheet drew is what
    // goes in, then calls today's review / quick / own path unchanged; nothing here computes a dose ----

    /**
     * The calm sheet's bar, words, tabs and keys count: the keypad's rule ([keysOpen]) and the entry screen on top
     * (build 1615, dosing review R10's optional hardening): while the confirm, the hold or an outcome shows, or in the one
     * frame between the switch to the confirm and the sheet leaving the screen, no tap on the sheet changes anything
     */
    val sheetOpen: Boolean get() = keysOpen && _screen.value is FlowScreen.Entry

    /**
     * KUSI: calm wizard (build 1615, code review F1). The flow is on its entry screen and free (not preparing or
     * committing, not closed). Unlike [sheetOpen] it does not wait for the calculator: the sheet's Pen-Dosis opens S5,
     * which never needed the calculator (spec §23.14 "Pen-Dosis always")
     */
    val onEntry: Boolean get() = !busy && !closed && _screen.value is FlowScreen.Entry

    /**
     * The calm sheet's carbs value (bar, start word, tab switch to 0 g): the same field and the same view model call as a
     * key on S1 ([keyCarbs]). Refused (false, nothing changes) while the keys are closed or above the max carbs: the
     * bar then goes back to the field's value.
     */
    fun setCarbs(g: Int): Boolean {
        if (!sheetOpen || g < 0) return false
        val max = wizard.state.value.maxCarbs
        if (max > 0 && g > max) return false
        carbsText.value = if (g == 0) "" else g.toString()
        wizard.updateCarbs(g)
        clearEntryNotice()
        return true
    }

    /** The calculator's result belongs to the inputs on screen and to the newest reading ([app.aaps.kusi.calmhome.model.wizard.SheetBLive.resultCurrent]) */
    fun resultCurrent(s: app.aaps.ui.compose.wizardDialog.WizardDialogUiState = wizard.state.value): Boolean =
        app.aaps.kusi.calmhome.model.wizard.SheetBLive.resultCurrent(s, wizard.inputsOf(s), home.bgTimestamp)

    /**
     * "… IE prüfen" on the calm sheet's carbs tab (dosing review R10, R2): only when the field, the view model and the
     * current result are exactly what the sheet drew ([shownCarbs] g, [shownInsulin] IE). Then today's [review].
     */
    fun reviewCalculator(shownInsulin: Double, shownCarbs: Int): Boolean {
        val s = wizard.state.value
        if ((typedCarbs() ?: 0) != shownCarbs || s.carbs != shownCarbs || !resultCurrent(s)) return false
        if (abs(s.insulinAfterConstraints - shownInsulin) >= SHEET_EPS) return false
        if (!primary().enabled || busy) return false
        review()
        return true
    }

    /** The calm sheet's own amount may be reviewed: on the pump grid, at most the max bolus, the calculator ready (S4's rules) */
    fun sheetAmountEnabled(x: Double): Boolean {
        val s = wizard.state.value
        if (x <= 0.0 || closed || busy || !s.initialized || s.forcedRecordOnly || !home.anyAmountAllowed) return false
        val f = app.aaps.core.interfaces.utils.Round.floorTo(x, backend.bolusStep(x))
        return f > 0.0 && abs(f - x) < SHEET_EPS && f <= maxBolusEffective() + SHEET_EPS
    }

    /** "… IE prüfen" on the insulin tab: today's own-amount prepare, no eating soon, back to the sheet (R2: never floored silently) */
    fun reviewSheetAmount(x: Double): Boolean {
        if (!sheetAmountEnabled(x)) return false
        prepareOwn(app.aaps.core.interfaces.utils.Round.floorTo(x, backend.bolusStep(x)), null, FlowScreen.Entry())
        return true
    }

    /**
     * KUSI: calm wizard (build 1615, spec §25.3). "… IE prüfen" on an untouched insulin start value: a fixed amount the
     * user did not pick on this screen, so it goes the quick amounts' way, never the own amount's: only while the quick
     * amounts are offered now (fresh sensor glucose, a known trend, not falling fast, no AAPS-dialogs-only state, no SMB
     * running, the calculator ready), on the pump step and at most the max bolus ([sheetAmountEnabled], never floored),
     * on the entry screen. Then the identical batch [quick] and [prepareOwn] build, as [FlowIntent.Quick]: S6 says
     * "feste Menge, ohne Rechner" (and "Der Rechner sagt: jetzt kein Insulin." when it does), and the end of the hold
     * runs the quick checks again ([app.aaps.kusi.calmhome.model.insulin.HoldEndCheck.Kind.QUICK]). Nothing is given here
     */
    fun reviewStartAmount(x: Double): Boolean {
        if (!sheetOpen || !sheetAmountEnabled(x)) return false
        if (quickState() !is QuickAmountRules.State.Offered) return false
        val actions = CalmBatchActions.pump(x, backend.bolusStep(x), null, backend.now())
        if (actions.isEmpty()) return false
        val before = generation
        startPrepare(FlowIntent.Quick(x), FlowScreen.Entry()) { backend.prepareBatch(actions) }
        // a prepare started (a lock at the tap shows the lock view instead and prepares nothing)
        return generation != before
    }

    /** A start word's value: today's [quick] for the pill of that nominal, only while it is offered and gives [drawn] (R2, R3) */
    fun quickNominal(nominal: Double, drawn: Double): Boolean {
        if (busy || closed) return false
        val q = quickState() as? QuickAmountRules.State.Offered ?: return false
        val p = q.pills.firstOrNull { abs(it.nominal - nominal) < SHEET_EPS && !it.aboveMax } ?: return false
        if (abs(p.amount - drawn) >= SHEET_EPS) return false
        quick(p)
        return true
    }

    fun reviewPen() {
        if (!penReviewEnabled()) return
        val amount = KeypadRules.parse(penText.value) ?: return
        val offset = penOffsetMin.value
        val timestamp = backend.now() - offset * 60_000L
        val index = penInsulinIndex.value
        val label = penInsulins.value?.first?.firstOrNull { it.index == index }?.label
        startPrepare(FlowIntent.Pen(amount, timestamp, label, offset), FlowScreen.Pen()) {
            val actions = backend.penActions(amount, timestamp, index)
            if (actions.isEmpty()) ActionProgress.Rejected(FailureReason.NoAction) else backend.prepareBatch(actions)
        }
    }

    private fun FlowScreen.entryOrSelf(): FlowScreen = when (this) {
        is FlowScreen.Entry -> FlowScreen.Entry()
        else                -> this
    }

    private fun startPrepare(intent: FlowIntent, from: FlowScreen, block: suspend () -> ActionProgress) {
        if (closed || busy || pending != null) return
        // F7: the availability at the tap itself (the lock view may not have been drawn yet): a lock prepares nothing
        val availability = availabilityFor(intent)
        when (availability) {
            InsulinAvailability.ViewingOnly -> return
            is InsulinAvailability.Locked   -> {
                _screen.value = FlowScreen.LockView(availability.reason, typedCarbs() ?: 0)
                return
            }

            else                            -> Unit
        }
        // F4: the "AAPS dialogs only" reason the screen showed at the tap; another one when the result arrives refuses it
        val dialogsAtTap = (availability as? InsulinAvailability.DialogsOnly)?.reason
        val gen = ++generation
        // counted from before the prepare, as stock: the confirm closes before the master's pause ends
        closeAtMs = monoMs() + SmbPause.MAX_DURATION.inWholeMilliseconds
        _screen.value = FlowScreen.Preparing(intent, from, dialogsAtTap)
        scope.launch {
            // F3: the newest bolus before the master reads its IOB, so a bolus that lands meanwhile is "new" at the end
            // of the hold (null when it cannot be read: then every bolus at the end counts as new, stricter only)
            val shown = if (!backend.isClient) runCatching { backend.holdEndSnapshot()?.newestBolus }.getOrNull() else null
            val result = try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                ActionProgress.Rejected(FailureReason.Internal, e.message)
            }
            withContext(ui) { onPrepared(gen, intent, from, result, shown) }
        }
    }

    private fun onPrepared(gen: Int, intent: FlowIntent, from: FlowScreen, r: ActionProgress, shownNewestBolus: Pair<Long, Long>?) {
        val batch = intent !is FlowIntent.Wizard
        if (r is ActionProgress.Prepared) {
            val preparing = _screen.value as? FlowScreen.Preparing
            if (closed || gen != generation || preparing == null) {
                // the screen is gone or moved on: the id is dropped at once, the SMB pause ends
                discardId(r.id, batch)
                return
            }
            pending = Pending(r.id, batch)
            // F4/F7: a lock or another "dialogs only" reason that came up during "Checking …" refuses the result
            when (val now = availabilityFor(intent)) {
                InsulinAvailability.ViewingOnly -> {
                    discardPending()
                    _screen.value = from.withNotice(null)
                    return
                }

                is InsulinAvailability.Locked   -> {
                    discardPending()
                    _screen.value = FlowScreen.LockView(now.reason, typedCarbs() ?: 0, FlowNotice.NotGiven(now.reason))
                    return
                }

                is InsulinAvailability.DialogsOnly -> if (now.reason != preparing.dialogsAtTap) {
                    refuse(from, FlowNotice.Changed(now.reason))
                    return
                }

                InsulinAvailability.Normal      -> Unit
            }
            val frame = ConfirmFrame.check(
                kind = if (intent is FlowIntent.Pen) ConfirmFrame.Kind.PEN else ConfirmFrame.Kind.PUMP,
                recordOnly = r.recordOnly,
                offered = r.offeredInsulin,
                requested = r.requestedInsulin,
                offeredCarbs = r.offeredCarbs,
                lines = r.lines,
                penTyped = (intent as? FlowIntent.Pen)?.amount,
                hardLimit = backend.hardLimit(),
                penMax = backend.maxBolus()
            )
            when (frame) {
                ConfirmFrame.Result.CannotDeliver   -> refuse(from, FlowNotice.CannotDeliver)
                ConfirmFrame.Result.Mismatch        -> refuse(FlowScreen.Pen(), FlowNotice.Mismatch)
                ConfirmFrame.Result.LinesDiffer     -> refuse(from, FlowNotice.LinesDiffer)
                is ConfirmFrame.Result.PenAboveHard -> refuse(FlowScreen.Pen(), FlowNotice.PenAboveHard(r.offeredInsulin ?: 0.0, frame.hard))
                else                                -> _screen.value = FlowScreen.Confirm(
                    intent = intent, prepared = r, frame = frame, from = from,
                    dialogsAtOpen = preparing.dialogsAtTap,
                    shownNewestBolus = shownNewestBolus
                )
            }
            return
        }
        if (closed || gen != generation || _screen.value !is FlowScreen.Preparing) return
        val notice = when {
            // the pen batch could not be built: AAPS has no insulin configuration to record it with (F9)
            intent is FlowIntent.Pen && r is ActionProgress.Rejected && r.reason == FailureReason.NoAction && r.detail == null -> FlowNotice.PenNoInsulin
            else -> refusedNotice(r)
        }
        _screen.value = from.withNotice(notice)
    }

    private fun refusedNotice(r: ActionProgress): FlowNotice = when (r) {
        is ActionProgress.Rejected    -> FlowNotice.Refused(r.detail, r.reason)
        is ActionProgress.Unconfirmed -> FlowNotice.Refused(r.detail, r.reason)
        else                          -> FlowNotice.Refused(null, FailureReason.Unknown)
    }

    private fun availabilityFor(intent: FlowIntent): InsulinAvailability = if (intent.isPen) home.penAvailability else home.insulin

    private fun refuse(to: FlowScreen, notice: FlowNotice) {
        discardPending()
        _screen.value = to.withNotice(notice)
    }

    private fun FlowScreen.withNotice(n: FlowNotice?): FlowScreen = when (this) {
        is FlowScreen.Entry -> FlowScreen.Entry(notice = n)
        is FlowScreen.Own   -> FlowScreen.Own(notice = n)
        is FlowScreen.Pen   -> FlowScreen.Pen(notice = n)
        else                -> FlowScreen.Entry(notice = n)
    }

    // ---- confirm ----

    /** The advisor's two options, nothing preselected; the chosen line set must agree with the offer too */
    fun pickAdvisor(asAdvisor: Boolean) {
        val c = _screen.value as? FlowScreen.Confirm ?: return
        if (!c.prepared.advisorApplies) return
        val lines = if (asAdvisor) c.prepared.advisorLines else c.prepared.lines
        if (!ConfirmFrame.linesAgree(lines, c.prepared.offeredInsulin)) {
            refuse(c.from, FlowNotice.LinesDiffer)
            return
        }
        _screen.value = c.copy(asAdvisor = asAdvisor)
    }

    /** Cancel / Back / a tap on the dimmed home on the confirm: discard, back where the request came from (Calm's sheets have no swipe) */
    fun cancelConfirm() {
        val c = _screen.value as? FlowScreen.Confirm ?: return
        discardPending()
        _screen.value = c.from.withNotice(null)
    }

    /** The 2-minute expiry (the master's SMB pause has run out): discard, words on the entry */
    fun expire() {
        val c = _screen.value as? FlowScreen.Confirm ?: return
        discardPending()
        _screen.value = c.from.withNotice(if (c.intent.isPen) FlowNotice.ExpiredPen else FlowNotice.Expired)
    }

    /** Back while "Checking with AAPS …": to the screen the request came from; the late result is discarded (generation) */
    fun cancelPreparing() {
        val p = _screen.value as? FlowScreen.Preparing ?: return
        generation++
        discardPending()
        _screen.value = p.from.withNotice(null)
    }

    /**
     * The hold is complete. [holdsDone] is the gesture's own count: it must reach the confirm's holds (two for a pen dose
     * above max bolus), the screen is not trusted for that. The end check runs on fresh data ([HoldEndCheck]); it can
     * only refuse. Then the id is consumed once and committed in the app scope.
     */
    fun holdDone(holdsDone: Int) {
        val c = _screen.value as? FlowScreen.Confirm ?: return
        val p = pending ?: return
        if (p.id != c.prepared.id || c.advisorPending || holdsDone < c.holdsRequired) return
        val asAdvisor = c.asAdvisor == true
        _screen.value = FlowScreen.Committing(c.intent, c.prepared, asAdvisor)
        val gen = generation
        scope.launch {
            val snap = if (backend.isClient) null else runCatching { backend.holdEndSnapshot() }.getOrNull()
            withContext(ui) { afterCheck(gen, c, p, asAdvisor, snap) }
        }
    }

    private fun afterCheck(gen: Int, c: FlowScreen.Confirm, p: Pending, asAdvisor: Boolean, snap: InsulinFlowBackend.HoldSnapshot?) {
        // an exit during the check already discarded the id
        if (closed || gen != generation || pending != p || _screen.value !is FlowScreen.Committing) return
        if (!backend.isClient && snap == null) {
            refuse(c.from, FlowNotice.Refused(null, FailureReason.Internal))
            return
        }
        val refusal = HoldEndCheck.check(
            kind = c.intent.holdKind,
            availability = availabilityFor(c.intent),
            dialogsAtOpen = c.dialogsAtOpen,
            snapshot = snap?.input,
            newestBolus = snap?.newestBolus,
            shownNewestBolus = c.shownNewestBolus,
            lastBgTimestamp = backend.lastBgTimestamp(),
            deltaMgdl = home.deltaMgdl,
            now = backend.now()
        )
        if (refusal != null) {
            routeRefusal(c, refusal)
            return
        }
        // consume once: from here no exit discards this id, and nothing re-arms
        pending = null
        committed += p.id
        val intent = c.intent
        val prepared = c.prepared
        scope.launch {
            val result = try {
                if (p.batch) backend.commitBatch(p.id) else wizard.commit(prepared, asAdvisor)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                ActionProgress.Rejected(FailureReason.Internal, e.message)
            }
            // the stock insulin dialog's reminder cleanup (the calculator path cleans inside commitManualWizard)
            if (p.batch && result is ActionProgress.Applied && (intent !is FlowIntent.Pen || intent.offsetMin == 0)) runCatching { backend.removeBolusReminder() }
            withContext(ui) { if (!closed) _screen.value = FlowScreen.Outcome(intent, prepared, result, backend.now(), asAdvisor) }
        }
    }

    private fun routeRefusal(c: FlowScreen.Confirm, r: HoldEndCheck.Refusal) {
        val carbs = typedCarbs() ?: 0
        discardPending()
        _screen.value = when (r) {
            is HoldEndCheck.Refusal.Locked    -> FlowScreen.LockView(r.lock, carbs, FlowNotice.NotGiven(r.lock))
            is HoldEndCheck.Refusal.QuickOff  -> FlowScreen.Entry(notice = FlowNotice.QuickOff(QuickAmountRules.Off.Dialogs(r.reason)))
            HoldEndCheck.Refusal.GlucoseOld   -> FlowScreen.Entry(notice = FlowNotice.GlucoseOldNow(home.bgTimestamp?.let { (backend.now() - it) / 60_000L }))
            is HoldEndCheck.Refusal.Changed   -> c.from.withNotice(FlowNotice.Changed(r.reason))
            is HoldEndCheck.Refusal.Block     -> when (r.block) {
                // (no LOW: HoldEndCheck ignores the widget's LOW block, owner 30 Nov 2026)
                WidgetLogic.Block.BOLUS_RUNNING   -> FlowScreen.LockView(InsulinLock.BOLUS_RUNNING, carbs, FlowNotice.BolusStarted)
                WidgetLogic.Block.NOT_INITIALIZED -> FlowScreen.LockView(InsulinLock.STARTING, carbs, FlowNotice.NotGiven(InsulinLock.STARTING))
                WidgetLogic.Block.PUMP_NOT_READY  -> FlowScreen.LockView(InsulinLock.PUMP_NOT_READY, carbs, FlowNotice.NotGiven(InsulinLock.PUMP_NOT_READY))
                WidgetLogic.Block.SUSPENDED       -> FlowScreen.LockView(InsulinLock.POD_SUSPENDED, carbs, FlowNotice.NotGiven(InsulinLock.POD_SUSPENDED))
                WidgetLogic.Block.RECENT_BOLUS    -> c.from.withNotice(FlowNotice.BolusMeanwhile)
                else                              -> c.from.withNotice(FlowNotice.Blocked(r.block))
            }

            HoldEndCheck.Refusal.BolusMeanwhile -> c.from.withNotice(FlowNotice.BolusMeanwhile)
            HoldEndCheck.Refusal.FallingFast    -> FlowScreen.Entry(notice = FlowNotice.QuickOff(QuickAmountRules.Off.FallingFast))
            HoldEndCheck.Refusal.TrendUnknown   -> FlowScreen.Entry(notice = FlowNotice.QuickOff(QuickAmountRules.Off.TrendUnknown))
        }
    }

    // ---- home events (FlowHomeEvents) ----

    fun step(): FlowHomeEvents.Step = when (_screen.value) {
        is FlowScreen.Confirm, is FlowScreen.Preparing -> FlowHomeEvents.Step.CONFIRM
        is FlowScreen.Committing, is FlowScreen.Outcome -> FlowHomeEvents.Step.COMMITTED
        else                                            -> FlowHomeEvents.Step.ENTRY
    }

    fun onPenPath(): Boolean = when (val s = _screen.value) {
        is FlowScreen.Pen        -> true
        is FlowScreen.Confirm    -> s.intent.isPen
        is FlowScreen.Preparing  -> s.intent.isPen
        is FlowScreen.Committing -> s.intent.isPen
        else                     -> false
    }

    fun sensorBased(): Boolean = when (val s = _screen.value) {
        is FlowScreen.Confirm   -> s.intent.holdKind.sensorBased
        is FlowScreen.Preparing -> s.intent.holdKind.sensorBased
        else                    -> false
    }

    fun calculatorEntry(): Boolean = _screen.value is FlowScreen.Entry

    /**
     * Apply what a home event decided. Returns true when the flow must close (the caller closes the sheet; [close]
     * discards). [lock] is the lock to show in the lock view.
     */
    fun apply(action: FlowHomeEvents.Action, lock: InsulinLock?, bolusStarted: Boolean = false): Boolean {
        val wasConfirm = _screen.value is FlowScreen.Confirm || _screen.value is FlowScreen.Preparing
        when (action) {
            FlowHomeEvents.Action.KEEP           -> Unit
            FlowHomeEvents.Action.CLOSE          -> return true
            FlowHomeEvents.Action.LOCK_VIEW      -> {
                // already showing: it names the newest lock (F8), its words stay
                (_screen.value as? FlowScreen.LockView)?.let { v ->
                    if (lock != null && lock != v.lock) _screen.value = v.copy(lock = lock)
                    return false
                }
                if (lock == null) return false
                discardPending()
                _screen.value = FlowScreen.LockView(
                    lock, typedCarbs() ?: 0,
                    when {
                        bolusStarted && wasConfirm -> FlowNotice.BolusStarted
                        wasConfirm                 -> FlowNotice.NotGiven(lock)
                        else                       -> null
                    }
                )
            }

            FlowHomeEvents.Action.TO_FINGERSTICK -> {
                discardPending()
                // S1-F opens on its field, as on a fresh open
                fingerstickFocused.value = true
                _screen.value = FlowScreen.Entry(notice = if (wasConfirm) FlowNotice.GlucoseOldNow(home.bgTimestamp?.let { (backend.now() - it) / 60_000L }) else null)
            }

            FlowHomeEvents.Action.BACK_TO_ENTRY  -> {
                val from = (_screen.value as? FlowScreen.Confirm)?.from ?: (_screen.value as? FlowScreen.Preparing)?.from ?: FlowScreen.Entry()
                discardPending()
                _screen.value = from.withNotice(FlowNotice.LoopChanged)
            }
        }
        return false
    }

    /** The lock view's "Record pen dose ›" (after the BOLUS protection) and the forced-record-only card's: S5, empty */
    fun penFromLock() = openPen()

    /** The lock view after its lock cleared: back to the calculator, nothing kept from before */
    fun lockCleared() {
        if (_screen.value is FlowScreen.LockView) backToEntry()
    }

    // ---- exits ----

    private fun discardId(id: Long, batch: Boolean) {
        discarded += id
        if (batch) backend.discardBatch(id) else wizard.discard(id)
    }

    /** The one discard: drops the prepared id (SMBs resume at once) and forgets it */
    fun discardPending() {
        val p = pending ?: return
        pending = null
        // a prepare in flight is dropped too when its result arrives (generation)
        generation++
        discardId(p.id, p.batch)
    }

    /** The flow is gone (Cancel on the entry, Back, a tap on the dimmed home, screen off, urgent alarm, viewing only, dispose). Idempotent */
    fun close() {
        if (closed) return
        // a prepare still in flight: its result is discarded when it arrives
        generation++
        discardPending()
        closed = true
        wizard.close()
    }

    /** For tests: the prepared id this flow holds now */
    val pendingId: Long? get() = pending?.id

    companion object {

        /** Pen dose "Other": up to 12 h ago (the stock insulin dialog's time offset range ends there too) */
        const val PEN_MAX_AGO_MIN = 12 * 60

        /** KUSI: calm wizard. Two amounts are the same when they differ by less than this (IE; the pump steps are ≥ 0,01) */
        const val SHEET_EPS = 0.0005
    }
}
