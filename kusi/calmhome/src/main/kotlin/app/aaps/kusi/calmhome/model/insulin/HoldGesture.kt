package app.aaps.kusi.calmhome.model.insulin

/**
 * KUSI: insulin flow (owner decision Q4, FINAL_SPEC S6 "The hold", ENGINEERING_PLAN §6). The hold-to-confirm gesture as
 * a pure reducer, so every rule is a unit test:
 *
 * - [LOCKOUT_MS] after the confirm is shown (and again after any content change and before a second hold) the button
 *   ignores touches. A finger that was down during the lockout never counts, until every finger is up ([State.staleDown]).
 * - Only a fresh press with one pointer inside the button starts a hold; it must stay for [HOLD_MS].
 * - Letting go early, sliding out, a second pointer, an obscured window, the expiry or a content change cancel, with
 *   nothing given; any cancel resets the holds done to 0.
 * - [Phase.DONE] never re-arms: no event leaves it. A tap does nothing.
 * - The accessibility action counts as one hold, and only in [Phase.READY].
 *
 * Timers are tokens: the UI schedules [Event.LockoutElapsed] / [Event.HoldElapsed] with the current [State.epoch]; a
 * stale token (an older epoch) does nothing.
 */
object HoldGesture {

    const val LOCKOUT_MS = 800L
    const val HOLD_MS = 1000L

    enum class Phase { LOCKED_OUT, READY, HOLDING, DONE }

    enum class Cancel { RELEASED_EARLY, SLID_OUT, SECOND_POINTER, OBSCURED, EXPIRED, CONTENT_CHANGED }

    data class State(
        val phase: Phase = Phase.LOCKED_OUT,
        val holdsDone: Int = 0,
        val requiredHolds: Int = 1,
        val epoch: Int = 0,
        /** a pointer is down that did not start a valid press: ignored until all pointers are up */
        val staleDown: Boolean = false,
        val lastCancel: Cancel? = null,
        /** the confirm expired: nothing re-arms */
        val expired: Boolean = false
    ) {

        /** a second hold is still needed after the first */
        val between: Boolean get() = holdsDone in 1 until requiredHolds
    }

    sealed interface Event {
        data object ContentChanged : Event
        data class LockoutElapsed(val epoch: Int) : Event

        /** a pointer went down; [pointers] = pointers down now; [inside] = within the button */
        data class Down(val pointers: Int, val inside: Boolean, val obscured: Boolean = false) : Event

        /** a pointer moved; [inside] = still within the button bounds plus touch slop */
        data class Move(val pointers: Int, val inside: Boolean) : Event

        /** every pointer is up */
        data object Up : Event
        data class HoldElapsed(val epoch: Int) : Event
        data object Obscured : Event
        data object Expired : Event
        data object A11yAction : Event
    }

    fun initial(requiredHolds: Int = 1): State = State(requiredHolds = requiredHolds.coerceAtLeast(1))

    /** The accessibility action is offered only now */
    fun a11yAvailable(s: State): Boolean = s.phase == Phase.READY && !s.expired

    fun reduce(s: State, e: Event): State {
        if (s.phase == Phase.DONE) return s
        return when (e) {
            Event.ContentChanged    -> s.copy(
                phase = Phase.LOCKED_OUT, holdsDone = 0, epoch = s.epoch + 1,
                staleDown = s.staleDown || s.phase == Phase.HOLDING,
                lastCancel = if (s.phase == Phase.HOLDING) Cancel.CONTENT_CHANGED else s.lastCancel
            )

            is Event.LockoutElapsed ->
                if (s.phase == Phase.LOCKED_OUT && e.epoch == s.epoch && !s.expired) s.copy(phase = Phase.READY) else s

            is Event.Down           -> when (s.phase) {
                Phase.LOCKED_OUT -> s.copy(staleDown = true)
                Phase.READY      ->
                    if (!s.staleDown && e.pointers == 1 && e.inside && !e.obscured) s.copy(phase = Phase.HOLDING, epoch = s.epoch + 1, lastCancel = null)
                    else s.copy(staleDown = true)

                Phase.HOLDING    ->
                    if (e.pointers > 1) cancel(s, Cancel.SECOND_POINTER) else if (e.obscured) cancel(s, Cancel.OBSCURED) else s

                Phase.DONE       -> s
            }

            is Event.Move           ->
                if (s.phase != Phase.HOLDING) s
                else if (e.pointers > 1) cancel(s, Cancel.SECOND_POINTER)
                else if (!e.inside) cancel(s, Cancel.SLID_OUT)
                else s

            Event.Up                ->
                if (s.phase == Phase.HOLDING) cancel(s, Cancel.RELEASED_EARLY).copy(staleDown = false) else s.copy(staleDown = false)

            is Event.HoldElapsed    ->
                if (s.phase != Phase.HOLDING || e.epoch != s.epoch) s
                else completeOne(s).let { if (it.phase == Phase.LOCKED_OUT) it.copy(staleDown = true) else it }

            Event.Obscured          -> if (s.phase == Phase.HOLDING) cancel(s, Cancel.OBSCURED) else s
            Event.Expired           -> s.copy(
                phase = Phase.LOCKED_OUT, holdsDone = 0, epoch = s.epoch + 1, expired = true,
                lastCancel = if (s.phase == Phase.HOLDING) Cancel.EXPIRED else s.lastCancel
            )

            Event.A11yAction        -> if (a11yAvailable(s)) completeOne(s) else s
        }
    }

    private fun completeOne(s: State): State {
        val done = s.holdsDone + 1
        return if (done >= s.requiredHolds) s.copy(phase = Phase.DONE, holdsDone = done)
        // a second hold: a new lockout first, then a fresh press
        else s.copy(phase = Phase.LOCKED_OUT, holdsDone = done, epoch = s.epoch + 1)
    }

    /** Nothing given; back to Ready with 0 holds. The pointer that is still down (if any) must lift first */
    private fun cancel(s: State, why: Cancel): State =
        s.copy(phase = Phase.READY, holdsDone = 0, epoch = s.epoch + 1, staleDown = true, lastCancel = why)
}
