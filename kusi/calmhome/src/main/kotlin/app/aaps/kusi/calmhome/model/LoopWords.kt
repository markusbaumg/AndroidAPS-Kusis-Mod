package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.kusi.widget.WidgetLogic.BasalState
import app.aaps.kusi.widget.WidgetLogic.Freshness

/**
 * One word (and glyph) per loop state, for the capsule, the loop line and the mode row (design §4.4). Pure, display
 * only.
 *
 * The wording follows what AAPS 4 really does (PumpCommandGate, RunningModeReconcilerIntegrationTest):
 * - a pause (suspend by the user, by a clock change, for a super bolus): no SMB and no temp basal, the normal basal
 *   continues and a manual bolus is allowed. A pause is never worded as "insulin stops".
 * - a disconnect: no insulin at all.
 * - a pump or pod that does not deliver (pod fault, pump or pod suspended): "Stopped". A fault comes with the URGENT
 *   banner and "Change the pod"; a suspended pod (no fault) with "Pod suspended" and Open pod (CalmStateMapper).
 *
 * Open loop and LGS draw their own glyph, a ring open at the top (Loop adoption 7), so shape plus word tells them from
 * a running closed loop without colour.
 *
 * The loop age uses one rule on every screen: amber from [AMBER_MIN], red from [RED_MIN] minutes (the watch rule and
 * the loop watchdog's default threshold). After a restart, before the first loop run, the age is unknown: "–", never
 * a fake OK.
 */
object LoopWords {

    /** Loop age turns amber from this many minutes */
    const val AMBER_MIN = 6L

    /** ... and red from this many: the loop counts as "not running" / "late" (loop watchdog default) */
    const val RED_MIN = 15L

    data class Input(
        val now: Long = 0L,
        val aps: Boolean,
        val mode: RM.Mode?,
        /** end of a temporary mode, null = open-ended */
        val modeEndsAt: Long?,
        /** the pump reports suspended (pod fault, pump stopped) */
        val pumpSuspended: Boolean,
        /** whole minutes since the last loop run, null = no run since the app started */
        val loopAgeMin: Long?,
        val freshness: Freshness,
        /** WidgetLogic.basalState, display only */
        val basal: BasalState = BasalState.None,
        /** what the pump runs now */
        val tempBasal: TempBasalNow? = null
    )

    data class Result(
        val segment: LoopSegment,
        /** the loop line, null = nothing to say */
        val line: LoopLine?,
        /** the mode row for the context slot (row 6) */
        val modeRow: ContextRow.ModeRow?,
        /** the loop should run (closed loop, glucose fresh) but has not for [RED_MIN] minutes: row 2 */
        val notRunning: Boolean,
        /** the pump or pod delivers nothing it was not told to stop (pod fault, pump suspended) */
        val notDelivering: Boolean
    )

    fun ageTone(minutes: Long?): Tone = when {
        minutes == null      -> Tone.GREY
        minutes >= RED_MIN   -> Tone.RED
        minutes >= AMBER_MIN -> Tone.AMBER
        else                 -> Tone.OK
    }

    /** First match wins. */
    fun describe(i: Input): Result {
        if (!i.aps) return Result(LoopSegment(LoopGlyph.RING, null, LoopWord.UNKNOWN, Tone.GREY), null, null, notRunning = false, notDelivering = false)
        if (i.pumpSuspended || i.mode == RM.Mode.SUSPENDED_BY_PUMP)
            return Result(LoopSegment(LoopGlyph.STOP, null, LoopWord.STOPPED, Tone.RED), null, null, notRunning = false, notDelivering = true)
        return when (i.mode) {
            RM.Mode.DISCONNECTED_PUMP ->
                modeResult(LoopSegment(LoopGlyph.PLUG, null, LoopWord.OFF, Tone.RED), ContextRow.Disconnected(i.modeEndsAt))

            RM.Mode.SUSPENDED_BY_USER ->
                modeResult(LoopSegment(LoopGlyph.PAUSE, null, LoopWord.PAUSED, Tone.AMBER), ContextRow.Paused(i.modeEndsAt))

            RM.Mode.SUSPENDED_BY_DST  ->
                modeResult(LoopSegment(LoopGlyph.PAUSE, null, LoopWord.PAUSED, Tone.AMBER), ContextRow.ClockChangePause(i.modeEndsAt))

            RM.Mode.SUPER_BOLUS       ->
                modeResult(LoopSegment(LoopGlyph.PAUSE, null, LoopWord.PAUSED, Tone.AMBER), ContextRow.SuperBolus(i.modeEndsAt))

            RM.Mode.DISABLED_LOOP     ->
                Result(LoopSegment(LoopGlyph.CROSS, null, LoopWord.OFF, Tone.RED), LoopLine.Disabled, null, notRunning = false, notDelivering = false)

            RM.Mode.OPEN_LOOP         -> openRing(i, LoopWord.OPEN, LoopLine.OpenLoop)

            RM.Mode.CLOSED_LOOP_LGS   -> openRing(i, LoopWord.LGS, LoopLine.Lgs)

            RM.Mode.CLOSED_LOOP, RM.Mode.RESUME, null -> closedLoop(i)
        }
    }

    private fun modeResult(segment: LoopSegment, row: ContextRow.ModeRow) =
        Result(segment, null, row, notRunning = false, notDelivering = false)

    /**
     * Open loop and LGS still run the loop every few minutes (open loop proposes, LGS may lower), so they keep the age
     * rule (safety review M1): the word stays, "LGS 7 min" amber from [AMBER_MIN]; from [RED_MIN] with fresh glucose
     * the ring breaks, the age turns red and row 2 "Loop not running" comes with Check loop. Below [AMBER_MIN] the word
     * alone, amber, as before: the mode itself is the news.
     */
    private fun openRing(i: Input, word: LoopWord, line: LoopLine): Result {
        val age = i.loopAgeMin
        if (age != null && age >= RED_MIN && i.freshness == Freshness.FRESH)
            return Result(LoopSegment(LoopGlyph.BROKEN_RING, age, word, Tone.RED), null, null, notRunning = true, notDelivering = false)
        val late = age != null && age >= AMBER_MIN
        return Result(LoopSegment(LoopGlyph.OPEN_RING, if (late) age else null, word, Tone.AMBER), line, null, notRunning = false, notDelivering = false)
    }

    private fun closedLoop(i: Input): Result {
        val age = i.loopAgeMin
        val tone = ageTone(age)
        if (age == null) return Result(LoopSegment(LoopGlyph.RING, null, LoopWord.UNKNOWN, Tone.GREY), null, null, notRunning = false, notDelivering = false)
        // Old glucose: the loop does not act on it, so the line says what the pump delivers now. The dashed ring is at
        // least amber (SF3 / S7, design §4.4): the loop waits, it is never shown as calm
        if (i.freshness != Freshness.FRESH)
            return Result(LoopSegment(LoopGlyph.DASHED_RING, age, null, if (tone == Tone.OK) Tone.AMBER else tone), LoopLine.PumpNow(i.tempBasal, waitsForGlucose = true), null, notRunning = false, notDelivering = false)
        // Fresh glucose but no loop decision for RED_MIN minutes: the watchdog case, row 2 with Check loop
        if (age >= RED_MIN)
            return Result(LoopSegment(LoopGlyph.BROKEN_RING, age, null, tone), null, null, notRunning = true, notDelivering = false)
        return Result(LoopSegment(LoopGlyph.RING, age, null, tone), basalLine(i.basal, i.now), null, notRunning = false, notDelivering = false)
    }

    /** The loop line in a running closed loop, from the widget's basal state; null while the basal is normal */
    fun basalLine(b: BasalState, now: Long): LoopLine? = when (b) {
        is BasalState.High  -> LoopLine.AddingInsulin(b.rate, null, null)
        is BasalState.Smb   -> LoopLine.AddingInsulin(null, b.amount, b.minutesAgo)
        is BasalState.Zero  -> LoopLine.StoppedBasal(now - b.sinceMinutes * 60_000L, b.capped)
        is BasalState.Quiet -> if (b.lower) LoopLine.LoweredBasal(b.rate) else LoopLine.AddingInsulin(b.rate, null, null)
        BasalState.None, BasalState.PumpStopped, is BasalState.Disconnected, is BasalState.Paused -> null
    }

    /** Whole minutes since [lastLoopRun], null = no run known (no APS build, or no run since the app started) */
    fun loopAgeMinutes(aps: Boolean, lastLoopRun: Long?, now: Long): Long? =
        if (aps && lastLoopRun != null) WidgetLogic.ageMinutes(lastLoopRun, now) else null
}
