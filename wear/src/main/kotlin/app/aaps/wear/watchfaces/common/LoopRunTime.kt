package app.aaps.wear.watchfaces.common

import app.aaps.core.interfaces.rx.weardata.EventData

/**
 * Loop time for the Halo, Glass and Orbit loop pill / ball age.
 *
 * The 3.4.2.6 kusi phone sent the real loop run time in [EventData.Status.lastLoopRunAt]. When it is 0 (always with the
 * stock 4.x phone, see [Contract4x]) the faces fall back to [EventData.Status.openApsStatus], the last enact (-1 when
 * the last loop run changed nothing). This is the value of ONE status; the faces show the last valid one, kept by
 * [LoopTimeMemory].
 */
object LoopRunTime {

    fun of(lastLoopRunAt: Long, openApsStatus: Long): Long = if (lastLoopRunAt > 0L) lastLoopRunAt else openApsStatus

    fun of(status: EventData.Status): Long = of(status.lastLoopRunAt, status.openApsStatus)
}
