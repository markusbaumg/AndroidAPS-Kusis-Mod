package app.aaps.wear.watchfaces.common

import app.aaps.core.interfaces.sharedPreferences.SP
import kotlin.math.max

/**
 * KUSI: watch faces. The loop time of the Halo, Glass and Orbit faces across status updates and face recreation.
 *
 * Why a memory is needed: the faces get the loop time from [LoopRunTime]. The kusi phone sends the real run time
 * (`Status.lastLoopRunAt`), but a phone app without that field, or one that has not run the loop since it started, sends
 * 0 there, and then only `Status.openApsStatus` is left. The phone fills that from
 * `loop.lastRun.lastTBREnact` and sends -1 when that is 0. `LoopPlugin.invoke` resets `lastTBREnact` to 0 at the
 * start of EVERY loop run and sets it again only when the run asks for a change (temp basal or SMB) and the temp
 * basal step of it succeeds. So in a normal closed loop every run that changes nothing sends -1, and after the phone app
 * starts it is -1 until the first such change. Reading -1 as "no loop run" would show a grey "--" while the loop runs,
 * and, worse, would KEEP showing grey when the loop then stops (the age never grows, nothing turns red).
 *
 * The memory keeps the last valid time instead: -1 (or 0) keeps it, a valid time (> 0) always replaces it (also an
 * older one: the phone is the source of truth). A stalled loop then ages to WARN / BAD. The price, with the enact
 * time as the only source: during a long run of loop runs that change nothing the age grows too, which is why the
 * faces use the wider legacy limits (13′ / 20′, [FaceState.LEGACY_LOOP_WARN_MIN]) for it.
 *
 * Persisted ([load] / [store]) so a face recreated by the system, a watch reboot or a switch between the kusi faces
 * starts from the last valid time and not from "never". Only valid times are stored.
 */
class LoopTimeMemory(load: () -> Long, private val store: (Long) -> Unit) {

    /** The loop time to show: the last valid time received, 0 when none was ever received. */
    @Volatile var time: Long = max(load(), 0L)
        private set

    /** Applies a received loop time (`LoopRunTime.of(status)`); true when the remembered time changed. */
    fun onReceived(loopTime: Long): Boolean {
        val kept = remembered(loopTime, time)
        if (kept == time) return false
        time = kept
        store(kept)
        return true
    }

    companion object {

        /**
         * Preference key of the persisted time, shared by the three kusi faces (the time is a fact about the phone,
         * not about a face). The name is the one Halo used in 3.4.2.6, so the value survives the in-place update.
         */
        const val KEY = "halo_last_loop_enact"

        /** The received time when it is valid (> 0), otherwise the remembered one (never below 0). */
        fun remembered(received: Long, remembered: Long): Long = if (received > 0L) received else max(remembered, 0L)

        /** The memory persisted in the watch preferences under [KEY]. */
        fun inPrefs(sp: SP): LoopTimeMemory = LoopTimeMemory({ sp.getLong(KEY, 0L) }, { sp.putLong(KEY, it) })
    }
}
