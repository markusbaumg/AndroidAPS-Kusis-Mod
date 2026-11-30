package app.aaps.kusi.calmhome.model

/**
 * The safety states an open sheet must never cover (design §7). An in-window sheet covers everything below row 1: the
 * hero with LOW / URGENT LOW, the stale strike, the loop line and the context row. So Calm home closes the sheet as soon
 * as one of these states **starts** while it is open ([startedSince]); a state that was already there when the sheet
 * was opened keeps it open (the owner opened it on purpose, e.g. More during a low).
 *
 * Pure, display only.
 */
enum class SafetyState {

    LOW, URGENT_LOW,

    /** the reading is 12 min old or older ([HeroKind.STALE]) */
    GLUCOSE_STALE,

    /** no reading from 30 min, or none at all ([HeroKind.NO_DATA]) */
    GLUCOSE_NONE,

    /** the loop segment turned red: late from 15 min, stopped, off, disconnected */
    LOOP_RED,

    /** the loop should run but has not (context row "Check loop" or the loop line "Pump: …") */
    LOOP_NOT_RUNNING,

    /** no insulin flows (pod fault, pod or pump suspended) */
    NO_INSULIN,
    POD_FAULT,
    POD_SUSPENDED,

    // the context rows of priority 1 to 4 (§4.5)
    ROW_BOLUS,
    ROW_POD_FAULT,
    ROW_POD_SUSPENDED,
    ROW_LOOP_NOT_RUNNING,
    ROW_PUMP_NOT_REACHED,
    ROW_LOW,
    ROW_CARBS,
    ROW_NO_GLUCOSE,

    /** C05: AAPS flags the readings flat or doubled */
    ROW_BG_QUALITY
}

object SheetGuard {

    fun states(s: CalmHomeState): Set<SafetyState> = buildSet {
        when (s.hero.range) {
            GlucoseRange.LOW        -> add(SafetyState.LOW)
            GlucoseRange.URGENT_LOW -> add(SafetyState.URGENT_LOW)
            else                    -> Unit
        }
        when (s.hero.kind) {
            HeroKind.STALE   -> add(SafetyState.GLUCOSE_STALE)
            HeroKind.NO_DATA -> add(SafetyState.GLUCOSE_NONE)
            else             -> Unit
        }
        if (s.capsule.loop.tone == Tone.RED) add(SafetyState.LOOP_RED)
        // CHANGE 3: the raw row, so a dismissal never changes which safety states are there
        if (s.rawRow is ContextRow.LoopNotRunning || s.loopLine is LoopLine.PumpNow) add(SafetyState.LOOP_NOT_RUNNING)
        if (s.noInsulinFlowing) add(SafetyState.NO_INSULIN)
        if (s.capsule.pod?.fault == true) add(SafetyState.POD_FAULT)
        if (s.capsule.pod?.suspended == true) add(SafetyState.POD_SUSPENDED)
        rowState(s.rawRow)?.let { add(it) }
        // m5: also the row states behind a higher row, from the inputs
        addAll(s.rowStates)
    }

    /** A context row of priority 1 to 4 (§4.5), null for the eat reminder, a mode row or none */
    fun rowState(row: ContextRow?): SafetyState? = when (row) {
        is ContextRow.BolusRunning   -> SafetyState.ROW_BOLUS
        ContextRow.PodFault          -> SafetyState.ROW_POD_FAULT
        ContextRow.PodSuspended      -> SafetyState.ROW_POD_SUSPENDED
        is ContextRow.LoopNotRunning -> SafetyState.ROW_LOOP_NOT_RUNNING
        is ContextRow.PumpNotReached -> SafetyState.ROW_PUMP_NOT_REACHED
        is ContextRow.Low            -> SafetyState.ROW_LOW
        is ContextRow.CarbsRequired  -> SafetyState.ROW_CARBS
        is ContextRow.NoGlucose      -> SafetyState.ROW_NO_GLUCOSE
        is ContextRow.BgQualityRow   -> SafetyState.ROW_BG_QUALITY
        is ContextRow.BolusDone, is ContextRow.InRange24h,
        ContextRow.EatReminder, is ContextRow.ModeRow, null -> null
    }

    /** True when a safety state is there now that was not there [before]: an open sheet closes */
    fun startedSince(now: Set<SafetyState>, before: Set<SafetyState>): Boolean = (now - before).isNotEmpty()
}
