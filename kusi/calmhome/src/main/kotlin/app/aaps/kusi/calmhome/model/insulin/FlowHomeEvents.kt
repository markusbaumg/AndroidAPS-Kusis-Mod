package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.SafetyState

/**
 * KUSI: insulin flow (ENGINEERING_PLAN §4.4). What a Calm home event does to an open insulin flow. CalmHome's own sheet
 * auto-close skips the flow; the flow asks this table instead. LOCK_VIEW, BACK_TO_ENTRY, TO_FINGERSTICK and CLOSE all
 * discard the prepared id first.
 */
object FlowHomeEvents {

    /** Where the flow is: the entry screens (S1–S5), the confirm (S6/S7), or sending / sent (its own commit) */
    enum class Step { ENTRY, CONFIRM, COMMITTED }

    enum class Action { KEEP, LOCK_VIEW, TO_FINGERSTICK, BACK_TO_ENTRY, CLOSE }

    sealed interface Event {
        data object UrgentBanner : Event
        data object Stopped : Event

        /** the availability that applies (pen: `penAvailability`) turned Locked */
        data object Locked : Event

        /** a bolus started elsewhere (context BolusRunning / BOLUS_RUNNING) */
        data object BolusStarted : Event

        /** a SheetGuard state started while the flow is open */
        data class Guard(val state: SafetyState) : Event
    }

    /** Owner, 30 Nov 2026: a low never locks the flow; the sheet and the confirm show the red warning live instead */
    private val LOW_GLUCOSE = setOf(SafetyState.LOW, SafetyState.URGENT_LOW, SafetyState.ROW_LOW)

    /** The pod cannot deliver: the lock view (a pen record stays, [PenLocks]) */
    private val POD_GROUP = setOf(
        SafetyState.POD_FAULT, SafetyState.POD_SUSPENDED, SafetyState.NO_INSULIN, SafetyState.ROW_POD_FAULT, SafetyState.ROW_POD_SUSPENDED
    )
    private val GLUCOSE_GROUP = setOf(SafetyState.GLUCOSE_STALE, SafetyState.GLUCOSE_NONE, SafetyState.ROW_NO_GLUCOSE, SafetyState.ROW_BG_QUALITY)
    private val LOOP_GROUP = setOf(SafetyState.LOOP_RED, SafetyState.LOOP_NOT_RUNNING, SafetyState.ROW_LOOP_NOT_RUNNING, SafetyState.ROW_PUMP_NOT_REACHED)

    /**
     * @param pen the flow is on the pen path (S5 / S7)
     * @param penLocked the pen availability is Locked now (a pod fault alone does not lock a pen record)
     * @param calculatorEntry the entry screen is the calculator (S1), where old glucose turns into S1-F
     * @param sensorBased the confirm was calculated with sensor glucose (wizard) or is a quick amount
     */
    fun decide(step: Step, event: Event, pen: Boolean, penLocked: Boolean, calculatorEntry: Boolean, sensorBased: Boolean): Action = when (event) {
        Event.UrgentBanner, Event.Stopped -> Action.CLOSE
        Event.Locked, Event.BolusStarted -> if (step == Step.COMMITTED) Action.KEEP else Action.LOCK_VIEW
        is Event.Guard                    -> guard(step, event.state, pen, penLocked, calculatorEntry, sensorBased)
    }

    private fun guard(step: Step, s: SafetyState, pen: Boolean, penLocked: Boolean, calculatorEntry: Boolean, sensorBased: Boolean): Action = when {
        s in LOW_GLUCOSE   -> Action.KEEP
        s in POD_GROUP     -> when (step) {
            Step.ENTRY, Step.CONFIRM -> if (pen && !penLocked) Action.KEEP else Action.LOCK_VIEW
            Step.COMMITTED           -> Action.CLOSE
        }

        s in GLUCOSE_GROUP -> when (step) {
            Step.ENTRY     -> if (calculatorEntry && !pen) Action.TO_FINGERSTICK else Action.KEEP
            Step.CONFIRM   -> if (sensorBased && !pen) Action.TO_FINGERSTICK else Action.KEEP
            Step.COMMITTED -> Action.KEEP
        }

        s in LOOP_GROUP    -> when (step) {
            Step.ENTRY, Step.COMMITTED -> Action.KEEP
            Step.CONFIRM               -> Action.BACK_TO_ENTRY
        }

        // a bolus row: the same as a bolus starting elsewhere (its own commit keeps its Sent sheet)
        s == SafetyState.ROW_BOLUS -> if (step == Step.COMMITTED) Action.KEEP else Action.LOCK_VIEW
        else               -> Action.CLOSE
    }
}
