package app.aaps.kusi.calmhome.model.wizard

import app.aaps.core.interfaces.bolus.MasterActionExecutor
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel.enabled
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import app.aaps.ui.compose.wizardDialog.waitsForSmb

/*
 * KUSI: calm wizard B "Ein Blatt", wired (build 1614, docs/kusi/insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md §24).
 *
 * The pure rules that join the calm sheet to the live insulin flow: when the stock calculator's result belongs to what
 * the sheet shows, and what keeps the sheet's primary off. Nothing here computes a dose: the numbers stay the stock
 * calculator's (`insulinAfterConstraints`) or the user's own amount, and every hand-off ends in the flow's unchanged
 * prepare, S6 confirm and hold.
 */
object SheetBLive {

    /**
     * The calculator's result is for exactly the inputs on screen and the newest reading (§23.29 W2, W4; hook H9):
     * - the view model has a result, tagged with the inputs it was calculated from ([WizardDialogUiState.resultInputs]),
     *   and they equal [inputsNow], the inputs a prepare would send now (H8 `wizardInputs`);
     * - when the sensor counts (glucose on, not a typed fingerstick), the result started from the reading the field
     *   follows now, and Calm home shows no newer one ([homeBgAt]) that the view model has not followed yet.
     *
     * Not current = "…" and no primary: a value computed for an older reading or other grams is never offered.
     */
    fun resultCurrent(s: WizardDialogUiState, inputsNow: MasterActionExecutor.WizardInputs, homeBgAt: Long?): Boolean {
        if (!s.initialized || !s.hasResult) return false
        val tag = s.resultInputs ?: return false
        if (tag != inputsNow) return false
        // dosing review R10-5: the state's eCarbs are the last result's; a gram that leaves the carbs eaten now equal
        // (Pizza 45 → 46 g) must not count the old result for the new grams' later carbs. The tag must also hold the
        // eCarbs, delay and duration the grams and type on screen give (as the stock calculation writes them)
        if (tag != withOwnECarbs(s, inputsNow)) return false
        if (s.useBg && !s.bgEdited) {
            val at = s.readingAt ?: return false
            if (s.resultReadingAt != at) return false
            if (homeBgAt != null && homeBgAt > at) return false
        }
        return true
    }

    /**
     * [inputs] with the later carbs that [s]'s own grams and carbs type give: what the stock calculation writes into the
     * state with its result (`carbsType.eCarbs(carbs)`, the type's delay plus the eating time, the type's duration)
     */
    fun withOwnECarbs(s: WizardDialogUiState, inputs: MasterActionExecutor.WizardInputs): MasterActionExecutor.WizardInputs {
        val t = s.carbsType
        return inputs.copy(eCarbsGrams = t.eCarbs(s.carbs), eCarbsDelayMinutes = t.eCarbsDelayMinutes + s.carbTime, eCarbsDurationHours = t.eCarbsDurationHours)
    }

    /**
     * Dosing review R10-3: what keeps Mehr's calculator rows ("Insulin … prüfen" in a low, "Korrektur … prüfen") off.
     * They go through today's review, so 1613's primary decides, with its words: [Gate.Open] = the row can be tapped;
     * a gate = the row is drawn off with the gate's words; null = the row is not offered (a fingerstick first, nothing
     * to give, the calculator not yet at the typed grams).
     */
    fun calcRowGate(p: InsulinFlowModel.Primary, busy: Boolean): Gate? {
        if (busy) return Gate.Checking
        if (p.enabled) return Gate.Open
        return when (p) {
            InsulinFlowModel.Primary.NotReady      -> Gate.NotReady
            InsulinFlowModel.Primary.Checking      -> Gate.Checking
            InsulinFlowModel.Primary.WaitingSmb    -> Gate.WaitingSmb
            InsulinFlowModel.Primary.PodCannotGive -> Gate.PodCannotGive
            is InsulinFlowModel.Primary.CarbsAboveMax -> Gate.CarbsAboveMax(p.typed, p.max)
            else                                   -> null
        }
    }

    /** Calm home shows a newer reading than the one the calculator follows: "Rechner wartet auf den neuen Wert" */
    fun waitsForReading(s: WizardDialogUiState, homeBgAt: Long?): Boolean =
        s.initialized && s.useBg && !s.bgEdited && homeBgAt != null && (s.readingAt == null || homeBgAt > s.readingAt!!)

    /** What keeps the primary off, in the flow's own words (1613's S1 / S4 rules); [Open] = the sheet's own rules decide */
    sealed interface Gate {

        data object Open : Gate

        /** the view model has not finished its init: "Wird vorbereitet …" */
        data object NotReady : Gate

        /** a prepare runs: "AAPS prüft …" */
        data object Checking : Gate

        /** an SMB is being delivered: the stock OK waits (carbs tab) */
        data object WaitingSmb : Gate

        /** the master can only record (pod cannot give) */
        data object PodCannotGive : Gate

        /** typed carbs (Genau) above the max carbs: kept visible, never clamped (MC5, dosing review R10, R4) */
        data class CarbsAboveMax(val typed: Int, val max: Int) : Gate

        /**
         * the insulin value came from a start word, and the quick amounts are off now (falling fast, no fresh glucose, …):
         * the same value is never handed on as an own amount instead (R3). The bar or Genau makes it an own amount
         */
        data class QuickOff(val off: QuickAmountRules.Off?) : Gate

        /** this phone's role has no own amount (the stock insulin dialog element) */
        data object OwnOff : Gate

        val open: Boolean get() = this == Open
    }

    /**
     * The gate of [mode]'s primary. Mirrors 1613's [app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel.primary] order
     * (init, prepare, record only, max carbs, then the fingerstick before the SMB wait) and S4's own-amount rules.
     *
     * @param typedCarbs the carbs field (the one source of the grams, R5)
     * @param glucoseMissing the calculator needs a fingerstick first (the sheet offers "Fingerstich eingeben")
     * @param fromWord the insulin value is a start word's, not moved since
     * @param quick today's quick amounts now
     * @param wordOffered the word's pill is offered now (not above the max)
     */
    fun gate(
        mode: WizardMode, s: WizardDialogUiState, busy: Boolean, typedCarbs: Int?, glucoseMissing: Boolean, fromWord: Boolean,
        quick: QuickAmountRules.State, wordOffered: Boolean, anyAmountAllowed: Boolean
    ): Gate {
        if (!s.initialized) return Gate.NotReady
        if (busy) return Gate.Checking
        if (s.forcedRecordOnly) return Gate.PodCannotGive
        return when (mode) {
            WizardMode.CARBS   -> {
                val carbs = typedCarbs ?: 0
                when {
                    s.maxCarbs > 0 && carbs > s.maxCarbs -> Gate.CarbsAboveMax(carbs, s.maxCarbs)
                    glucoseMissing                       -> Gate.Open
                    s.waitsForSmb                        -> Gate.WaitingSmb
                    else                                 -> Gate.Open
                }
            }

            WizardMode.INSULIN -> when {
                fromWord && !wordOffered -> Gate.QuickOff((quick as? QuickAmountRules.State.Disabled)?.off)
                !fromWord && !anyAmountAllowed -> Gate.OwnOff
                else                     -> Gate.Open
            }
        }
    }

    /**
     * N7: the insulin scale ends at AAPS's hard limit, not the own max bolus, so the wall words name the hard limit.
     * [maxBolus] is `getMaxBolusAllowed` (already the lower of the two; ≤ 0 means the callers use [hardLimit]).
     */
    fun wallIsHardLimit(maxBolus: Double, hardLimit: Double): Boolean = maxBolus <= 0.0 || kotlin.math.abs(hardLimit - maxBolus) < 0.0005
}
