package app.aaps.wear.watchfaces.common

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.LoopStatusData

/**
 * KUSI: watch faces. Where the Halo, Glass and Orbit faces meet the stock AAPS 4.x phone-watch contract.
 *
 * The 3.4.2.6 kusi build had extended the contract (`Status.lastLoopRunAt`) and derived the loop mode from the
 * `LoopStatesList`. 4.x rewrote the contract and the kusi port adds nothing to it; the differences are bridged here
 * so the faces themselves stay as they were.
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

/**
 * The stock 4.x [EventData.Status] has no time of the last loop run (the kusi 3.4 field). Always 0 = unknown, so
 * [LoopRunTime] and the faces use their documented fallback: [EventData.Status.openApsStatus] (the last enact) with the
 * wider "legacy" age limits (13′ / 20′ instead of 6′ / 15′). The 4.x phone sends -1 there after EVERY loop run that
 * changes nothing (`LoopPlugin` resets `lastTBREnact` to 0 at the start of each run and sets it only when the run asks
 * for a temp basal or SMB), so all three faces keep the last valid time in [LoopTimeMemory] instead of reading -1 as
 * "never looped".
 *
 * An extension, so a real member of that name (should the contract ever get one, at the end of Status) takes over
 * without a change in the faces.
 */
@Suppress("UnusedReceiverParameter")
val EventData.Status.lastLoopRunAt: Long get() = 0L
