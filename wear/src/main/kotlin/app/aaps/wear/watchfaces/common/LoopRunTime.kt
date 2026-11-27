package app.aaps.wear.watchfaces.common

import app.aaps.core.interfaces.rx.weardata.EventData

/**
 * Loop time for the Halo, Glass and Orbit loop pill / ball age.
 *
 * The kusi phone sends the real loop run time in [EventData.Status.lastLoopRunAt] (`loop.lastRun.lastAPSRun`, set by
 * every run; the faces then use the 6′ / 15′ limits). When it is 0 (a phone app without the field, or no loop run since
 * the phone app started) the faces fall back to [EventData.Status.openApsStatus], the last enact (-1 when the last loop
 * run changed nothing), with the wider legacy limits (13′ / 20′). This is the value of ONE status; the faces show the
 * last valid one, kept by [LoopTimeMemory].
 */
object LoopRunTime {

    fun of(lastLoopRunAt: Long, openApsStatus: Long): Long = if (lastLoopRunAt > 0L) lastLoopRunAt else openApsStatus

    fun of(status: EventData.Status): Long = of(status.lastLoopRunAt, status.openApsStatus)
}
