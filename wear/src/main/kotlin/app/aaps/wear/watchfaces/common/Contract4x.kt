package app.aaps.wear.watchfaces.common

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.LoopStatusData

/**
 * KUSI: watch faces. Where the Halo, Glass and Orbit faces meet the stock AAPS 4.x phone-watch contract.
 *
 * The 3.4.2.6 kusi build had extended the contract (`Status.lastLoopRunAt`) and derived the loop mode from the
 * `LoopStatesList`. 4.x rewrote the contract; the kusi port adds `Status.lastLoopRunAt` back (at the end of Status,
 * 0 from a phone without it, see [LoopRunTime]) and bridges the loop mode here, so the faces stay as they were.
 */
object Contract4x {

    /**
     * The loop mode for the faces from [EventData.Status.loopMode], which the 4.x phone sends with every status.
     * Only the three running modes are told apart (as in 3.4, where the mode came from the LoopStatesList); a
     * disabled, suspended or disconnected loop is UNKNOWN here and is shown as "off" through
     * [FaceState.loopRun] (the phone's status text), exactly as before.
     */
    fun loopMode(mode: LoopStatusData.LoopMode): FaceState.LoopMode = when (mode) {
        LoopStatusData.LoopMode.CLOSED -> FaceState.LoopMode.CLOSED
        LoopStatusData.LoopMode.OPEN   -> FaceState.LoopMode.OPEN
        LoopStatusData.LoopMode.LGS    -> FaceState.LoopMode.LGS
        else                           -> FaceState.LoopMode.UNKNOWN
    }
}
