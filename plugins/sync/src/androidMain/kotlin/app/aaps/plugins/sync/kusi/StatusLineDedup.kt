package app.aaps.plugins.sync.kusi

/**
 * Kusi: the xDrip+ status line is broadcast only when its text changed, or when [heartbeatMs] passed
 * since the last broadcast.
 *
 * Every status line broadcast starts xDrip+'s ExternalStatusService as a foreground service. 4.x already
 * sends one line per burst of triggers (XdripPlugin, 2 s debounce, #5248), so about one per BG; this skips
 * the ones whose text is the same as the last one sent. xDrip+ stamps a status line with the time it
 * arrives, exports that time and hides a line once it is old, so an unchanged line is still sent again
 * every [heartbeatMs].
 *
 * The first line of a process is always sent (nothing was sent yet), and [reset] forgets the last line,
 * so switching "send status line" off and on again sends at once.
 *
 * Port of the dedup part of the kusi 3.4.2.6 StatusLineThrottle (47f29fcf2d), with the same heartbeat.
 * The 3.4 coalescing part is not ported: 4.x has its own debounce.
 */
class StatusLineDedup(private val heartbeatMs: Long = HEARTBEAT_MS) {

    private var lastSent: String? = null
    private var lastSentAt = 0L

    /** True when [status] has to be broadcast at [now]; then it counts as sent. */
    @Synchronized
    fun shouldSend(status: String, now: Long): Boolean {
        val send = status != lastSent || now - lastSentAt >= heartbeatMs || now < lastSentAt
        if (send) {
            lastSent = status
            lastSentAt = now
        }
        return send
    }

    /** Forgets the last line, so the next one is sent whatever it says. */
    @Synchronized
    fun reset() {
        lastSent = null
        lastSentAt = 0L
    }

    companion object {

        const val HEARTBEAT_MS = 5 * 60_000L
    }
}
