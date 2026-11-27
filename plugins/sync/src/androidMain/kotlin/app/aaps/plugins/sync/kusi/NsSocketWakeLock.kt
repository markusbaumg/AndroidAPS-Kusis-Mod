package app.aaps.plugins.sync.kusi

import android.os.PowerManager
import android.os.SystemClock
import app.aaps.plugins.sync.nsclientV3.ws.NsSocket

/**
 * Kusi: when the NSClient service keeps the CPU awake.
 *
 * Stock AAPS holds the service's wake lock for the whole life of the service, which with websockets
 * on is all the time: the CPU never suspends (on the kusi 3.4.2.6 phone: hours of kernel suspend
 * blocker, several % battery per hour). AAPS is woken anyway for every BG and loop run, and an
 * incoming packet on the socket wakes the device, so the lock is only held for a while around
 * socket work:
 * - [WAKE_LOCK_TIMEOUT] around connection work: connecting, the subscribe answer, disconnects
 *   (socket.io then reconnects by itself, and a new connection loads what was missed via REST);
 * - [WAKE_LOCK_TIMEOUT] for a `settings` document as well: on a master that is how a paired
 *   AAPSClient sends its commands, and the master handles them on the app scope after the frame
 *   (signature check, the command, a REST answer), which takes longer than a document store;
 * - [DATA_WAKE_LOCK_TIMEOUT] for every other incoming document or alarm.
 *
 * A hold is never shortened: a short acquire that ends before the running hold is skipped. (The lock
 * is not reference counted, so every acquire replaces the timeout; on 3.4 a document arriving after a
 * connect cut the 30 s connect hold down to 5 s.)
 *
 * AAPSClient, whose whole job is following over the socket, keeps it for the life of the service
 * as before ([permanent]).
 *
 * The service hands its sockets through [wakeful]; nothing else in the service changes. The lock is
 * released in the service's onDestroy as before.
 *
 * What the stock permanent lock also covered, and this one does not: work that waits with `delay` on
 * the app scope after the hold has ended. A coroutine delay counts time the CPU is awake only, so such
 * work runs late, when something else wakes the device. The list, with bounds, is in
 * DOSING_REVIEW_R2.md ("NSClient wake lock"). The 3.4 kusi build had the same with its Handler and
 * ScheduledExecutor delays.
 *
 * @param wakeLock the service's lock; null leaves everything a no-op (unit tests of the service)
 * @param now a clock that keeps running while the device sleeps
 */
class NsSocketWakeLock(
    private val wakeLock: PowerManager.WakeLock?,
    private val permanent: Boolean,
    private val now: () -> Long = { SystemClock.elapsedRealtime() }
) {

    /** When the running timed hold ends, by [now]. */
    private var heldUntil = 0L

    /** Call once, in place of the stock untimed acquire. */
    fun start() {
        // Not counted: every acquire(timeout) restarts the timeout, one release ends it
        wakeLock?.setReferenceCounted(false)
        if (permanent) wakeLock?.acquire()
    }

    /**
     * Keeps the CPU awake for [timeout] from now, unless the running hold already lasts longer.
     */
    @Synchronized
    fun stayAwake(timeout: Long = WAKE_LOCK_TIMEOUT) {
        // A permanent lock is held without timeout; an acquire with timeout would turn it into a timed one
        if (permanent) return
        val lock = wakeLock ?: return
        val until = now() + timeout
        if (lock.isHeld && until <= heldUntil) return
        lock.acquire(timeout)
        heldUntil = until
    }

    /** [socket], with the CPU kept awake around its connection work and every incoming event. */
    fun wakeful(socket: NsSocket): NsSocket = WakefulNsSocket(socket, ::stayAwake)

    companion object {

        /** Connection work: long enough for a reconnect (socket.io backs off up to 5 s) and the subscribe. */
        const val WAKE_LOCK_TIMEOUT = 30_000L

        /**
         * An incoming document or alarm. On 3.4 it was parsed and stored within milliseconds (p90
         * under 5 ms, max 0.1 s in two days of logs); what follows (the load and upload side) runs
         * under WorkManager's own wake lock or with the next wake-up. Nightscout echoes every AAPS
         * upload back, 2-3 documents a minute, and each echo re-armed a 30 s hold: the lock was held
         * 63-73 % of the screen-off time, the largest partial wake lock on the phone. With 5 s it
         * was 10-24 %. (Measured on the kusi 3.4.2.6 build; not re-measured on 4.x.)
         */
        const val DATA_WAKE_LOCK_TIMEOUT = 5_000L

        /** The two events that carry documents; a `settings` document comes in one of them. */
        private val DOCUMENT_EVENTS = setOf("create", "update")

        /**
         * `"colName":"settings"` at any depth, with or without blanks. A nested match only lengthens a
         * hold, which is harmless; the text inside an escaped string does not match (the quote after
         * the name is escaped there).
         */
        private val SETTINGS_COLLECTION = Regex("\"colName\"\\s*:\\s*\"settings\"")

        /** How long [event] with [payload] keeps the CPU awake. */
        fun timeoutFor(event: String, payload: String): Long = when {
            event == NsSocket.EVENT_CONNECT || event == NsSocket.EVENT_DISCONNECT -> WAKE_LOCK_TIMEOUT
            event in DOCUMENT_EVENTS && isSettingsFrame(payload)                  -> WAKE_LOCK_TIMEOUT
            else                                                                  -> DATA_WAKE_LOCK_TIMEOUT
        }

        /** True for a frame of the `settings` collection. The cheap check first: most frames are not. */
        fun isSettingsFrame(payload: String): Boolean =
            payload.contains("\"settings\"") && SETTINGS_COLLECTION.containsMatchIn(payload)
    }
}

/**
 * An [NsSocket] that calls [stayAwake] before connecting, before every listener it was given, and
 * before the answer to an emit. Everything else goes straight to [delegate].
 */
internal class WakefulNsSocket(
    private val delegate: NsSocket,
    private val stayAwake: (timeout: Long) -> Unit
) : NsSocket {

    override val id: String? get() = delegate.id

    override fun on(event: String, listener: (payload: String) -> Unit) {
        delegate.on(event) { payload ->
            stayAwake(NsSocketWakeLock.timeoutFor(event, payload))
            listener(payload)
        }
    }

    override fun connect() {
        stayAwake(NsSocketWakeLock.WAKE_LOCK_TIMEOUT)
        delegate.connect()
    }

    override fun close() = delegate.close()

    override fun emitWithAck(event: String, payload: String, ack: (response: String) -> Unit) =
        delegate.emitWithAck(event, payload) { response ->
            // the only emit with an answer is the subscribe after a connect
            stayAwake(NsSocketWakeLock.WAKE_LOCK_TIMEOUT)
            ack(response)
        }

    override fun emitAlarmAck(level: Int, group: String, silenceForMillis: Long) =
        delegate.emitAlarmAck(level, group, silenceForMillis)
}
