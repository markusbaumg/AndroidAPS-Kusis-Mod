package app.aaps.plugins.sync.kusi

import android.os.PowerManager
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
 * - [DATA_WAKE_LOCK_TIMEOUT] for an incoming document or alarm.
 *
 * AAPSClient, whose whole job is following over the socket, keeps it for the life of the service
 * as before ([permanent]).
 *
 * The service hands its sockets through [wakeful]; nothing else in the service changes. The lock is
 * released in the service's onDestroy as before.
 *
 * What the stock permanent lock also covered, and this one does not: coroutines on the app scope
 * that wait with `delay` (StoreDataForDbImpl's 10 s nsId update, LoopPlugin.scheduleSmbFallback's
 * 1 s). A delay does not run on while the CPU sleeps, so they can fire late, at the next wake. The
 * 3.4 build had the same with its ScheduledExecutor. In 4.x the frame handler hands the DB store
 * to such app scope consumers (conflated channels); they start within the [DATA_WAKE_LOCK_TIMEOUT]
 * hold. Not re-measured on 4.x.
 *
 * @param wakeLock the service's lock; null leaves everything a no-op (unit tests of the service)
 */
class NsSocketWakeLock(
    private val wakeLock: PowerManager.WakeLock?,
    private val permanent: Boolean
) {

    /** Call once, in place of the stock untimed acquire. */
    fun start() {
        // Not counted: every acquire(timeout) restarts the timeout, one release ends it
        wakeLock?.setReferenceCounted(false)
        if (permanent) wakeLock?.acquire()
    }

    /**
     * Keeps the CPU awake for [timeout] from now. The lock is not reference counted, so the latest
     * acquire sets the end.
     */
    fun stayAwake(timeout: Long = WAKE_LOCK_TIMEOUT) {
        // A permanent lock is held without timeout; an acquire with timeout would turn it into a timed one
        if (!permanent) wakeLock?.acquire(timeout)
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

        fun timeoutFor(event: String): Long = when (event) {
            NsSocket.EVENT_CONNECT, NsSocket.EVENT_DISCONNECT -> WAKE_LOCK_TIMEOUT
            else                                              -> DATA_WAKE_LOCK_TIMEOUT
        }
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
        val timeout = NsSocketWakeLock.timeoutFor(event)
        delegate.on(event) { payload ->
            stayAwake(timeout)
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
