package app.aaps.kusi.calmhome.model

/**
 * Loop adoption 3: follows a manual bolus from the stock progress state (BolusProgressData), so its end can be shown
 * for 60 s with the stored amount. Pure: the host feeds every progress update ([step]) and keeps the result. Reads
 * only; the Stop path is unchanged.
 *
 * - A manual bolus (not an SMB, not priming) below 100 % is running; its start is the first time it was seen.
 * - It has ended when the progress reaches 100 % or the state is cleared; then [Tracking.end] holds the planned amount,
 *   whether Stop was pressed and when it started and ended.
 */
object BolusLifecycle {

    data class Tracking(val running: RunningBolus? = null, val startedAt: Long? = null, val end: BolusEnd? = null)

    /** [current]: the manual bolus in the stock progress state now (null = none, or an SMB / priming) */
    fun step(prev: Tracking, current: RunningBolus?, now: Long): Tracking = when {
        current != null && current.percent < 100 -> prev.copy(running = current, startedAt = prev.startedAt ?: now)
        prev.running != null                      -> Tracking(
            end = BolusEnd(
                planned = prev.running.total,
                stopped = prev.running.stopping || (current?.stopping == true),
                startedAt = prev.startedAt ?: now,
                endedAt = now
            )
        )
        else                                      -> prev
    }
}
