package app.aaps.plugins.sync.wear.wearintegration.kusi

import app.aaps.core.interfaces.aps.Loop

/**
 * KUSI: wear loop run time. The value of `EventData.Status.lastLoopRunAt` (port of 3.4.2.6 kusi `wearLastLoopRunAt`).
 *
 * The stock `openApsStatus` is `lastRun.lastTBREnact`, which `LoopPlugin` resets to 0 at the start of every run and
 * sets only when the run enacts a temp basal: a loop that runs every 5 minutes but changes nothing looks stale by it.
 * This is the time of the run itself (`lastRun.lastAPSRun`, set by every run that got an APS result, also when nothing
 * is enacted). On AAPSClient it is the master's last suggestion time from the device status.
 *
 * Display only: the watch faces age the loop by it. It is never read by the loop.
 *
 * @return epoch ms, or 0 when unknown (no run since the app started, or no device status on a client)
 */
object KusiWearLoopRunAt {

    fun of(isAps: Boolean, lastRun: Loop.LastRun?, clientOpenApsTimestamp: () -> Long): Long =
        if (isAps) lastRun?.lastAPSRun?.takeIf { it > 0L } ?: 0L
        else clientOpenApsTimestamp().coerceAtLeast(0L)
}
