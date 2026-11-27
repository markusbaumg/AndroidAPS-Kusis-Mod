package app.aaps.wear.kusi

import android.os.SystemClock
import app.aaps.core.interfaces.rx.weardata.EventData

/**
 * KUSI: wear battery. One resend request to the phone per [WINDOW_MS] (port of 3.4.2.6 kusi 4aab6ee178).
 *
 * Several faces, tiles and services ask the phone for a full resend while they start (after an install the watch
 * sent three within 100 ms); the phone answers each with its whole data set (BG, status, ~120 KB graph, treatments,
 * preferences, quick wizard, ...). One request per window gets the same data. Only [EventData.ActionResendData] is
 * debounced; every other message to the phone passes unchanged.
 */
class KusiResendDebounce(private val clock: () -> Long = SystemClock::elapsedRealtime) {

    @Volatile private var lastSentAt: Long? = null

    /** True when [payload] is a resend request within [WINDOW_MS] of the last one that was let through. */
    @Synchronized
    fun skip(payload: EventData): Boolean {
        if (payload !is EventData.ActionResendData) return false
        val now = clock()
        val last = lastSentAt
        if (last != null && now - last in 0 until WINDOW_MS) return true
        lastSentAt = now
        return false
    }

    companion object {

        const val WINDOW_MS = 3_000L
    }
}
