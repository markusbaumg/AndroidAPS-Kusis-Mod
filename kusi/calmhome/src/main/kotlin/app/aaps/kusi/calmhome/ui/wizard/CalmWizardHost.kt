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
 * One open calm sheet (one per open of the insulin sheet). The carbs value is not kept here: it is the flow's carbs
 * field (R5, one source); the insulin value is the sheet's own until "… IE prüfen" hands it to the own-amount path.
 */
@Stable
internal class CalmWizardSession(val entry: SheetBEntry, val id: Int) {

    var mode by mutableStateOf(SheetBOpening.tab(entry))
    var page by mutableStateOf(SheetBPage.MAIN)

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
                    if (controller.sheetOpen) set(a.index, word = null, settle = true)
                }

                controller.sheetOpen -> session.touching = true
                else                 -> Unit
            }

            is WizardAction.Nudge                    -> if (controller.sheetOpen) set(index() + a.direction.coerceIn(-1, 1), word = null, settle = false)
            is WizardAction.QuickWord                -> if (controller.sheetOpen) quickWord(a)

            WizardAction.Exact                       -> if (controller.sheetOpen) {
                // R4: carbs on the sheet's keys (the flow's own carbs field); insulin is today's own amount screen (S4)
                if (session.mode == WizardMode.CARBS) session.page = SheetBPage.EXACT else controller.openOwn()
            }

            is WizardAction.Key                      -> if (session.mode == WizardMode.CARBS && session.page == SheetBPage.EXACT) controller.keyCarbs(a.key)

            WizardAction.WithoutGlucose              -> {
                controller.withoutGlucose()
                session.page = SheetBPage.MAIN
            }

            WizardAction.Fingerstick                 -> if (controller.sheetOpen) session.fingerstick = true
            WizardAction.Pen                         -> controller.openPen()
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
        val started = when (h) {
            is WizardHandOff.CarbsOnly  -> return onCarbs?.let { it(); true } ?: false
            is WizardHandOff.Calculator -> h.insulin?.let { controller.reviewCalculator(it, h.carbs) } ?: false
            is WizardHandOff.Quick      -> h.amount?.let { controller.quickNominal(h.nominal, it) } ?: false
            is WizardHandOff.Own        -> controller.reviewSheetAmount(h.amount)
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

    /** A tab switch clears the value of the tab you leave (I6): the carbs field goes to 0 g, the insulin value to 0 */
    private fun choose(mode: WizardMode) {
        // R5: the tabs are inert like the bar while the calculator is not ready, a prepare runs or the flow is closed
        if (mode == session.mode || !controller.sheetOpen) return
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
     * (I5); a start word, a step and a key are deliberate taps and count at once, as in the prototype
     */
    private fun set(newIndex: Int, word: QuickWords.Word?, settle: Boolean) {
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
    session = session.id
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
        calcRows = SheetBLive.calcRowGate(controller.primary(), controller.busy)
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
