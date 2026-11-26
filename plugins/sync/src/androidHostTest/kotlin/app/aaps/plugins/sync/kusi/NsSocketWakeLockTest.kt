package app.aaps.plugins.sync.kusi

import android.os.PowerManager
import app.aaps.plugins.sync.nsclientV3.ws.NsSocket
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions

/**
 * The wake lock policy of the NSClient service. Ported from the wake lock tests of
 * NSClientV3ServiceTest in the kusi 3.4.2.6 build, on the 4.x socket interface.
 */
class NsSocketWakeLockTest {

    /** Remembers the listeners, so a test can fire an event the way the transport would. */
    private class FakeSocket : NsSocket {

        val listeners = mutableMapOf<String, (String) -> Unit>()
        var ack: ((String) -> Unit)? = null
        var connected = false
        var closed = false
        var alarmAck: Triple<Int, String, Long>? = null

        override val id: String? = "socket-id"
        override fun on(event: String, listener: (payload: String) -> Unit) {
            listeners[event] = listener
        }

        override fun connect() {
            connected = true
        }

        override fun close() {
            closed = true
        }

        override fun emitWithAck(event: String, payload: String, ack: (response: String) -> Unit) {
            this.ack = ack
        }

        override fun emitAlarmAck(level: Int, group: String, silenceForMillis: Long) {
            alarmAck = Triple(level, group, silenceForMillis)
        }
    }

    private val wakeLock: PowerManager.WakeLock = mock()

    @Test
    fun `the lock is not held permanently on an APS build`() {
        NsSocketWakeLock(wakeLock, permanent = false).start()

        verify(wakeLock).setReferenceCounted(false)
        verify(wakeLock, never()).acquire()
        verify(wakeLock, never()).acquire(any())
    }

    @Test
    fun `AAPSClient holds the lock for the life of the service and never turns it into a timed one`() {
        val sut = NsSocketWakeLock(wakeLock, permanent = true)
        sut.start()
        verify(wakeLock).setReferenceCounted(false)
        verify(wakeLock).acquire()

        val fake = FakeSocket()
        val socket = sut.wakeful(fake)
        socket.on("create") {}
        socket.connect()
        fake.listeners.getValue("create")("{}")
        sut.stayAwake()

        verify(wakeLock, never()).acquire(any())
    }

    @Test
    fun `connecting holds the lock for 30 s, before the socket connects`() {
        val fake = FakeSocket()
        val socket = NsSocketWakeLock(wakeLock, permanent = false).wakeful(fake)

        socket.connect()

        verify(wakeLock).acquire(30_000L)
        assertThat(fake.connected).isTrue()
    }

    @Test
    fun `connect and disconnect events hold the lock for 30 s`() {
        val fake = FakeSocket()
        val socket = NsSocketWakeLock(wakeLock, permanent = false).wakeful(fake)
        val seen = mutableListOf<String>()
        socket.on(NsSocket.EVENT_CONNECT) { seen += "connect" }
        socket.on(NsSocket.EVENT_DISCONNECT) { seen += "disconnect:$it" }

        fake.listeners.getValue(NsSocket.EVENT_CONNECT)("")
        fake.listeners.getValue(NsSocket.EVENT_DISCONNECT)("transport close")

        verify(wakeLock, org.mockito.kotlin.times(2)).acquire(30_000L)
        assertThat(seen).containsExactly("connect", "disconnect:transport close").inOrder()
    }

    @Test
    fun `an incoming document or alarm holds the lock for 5 s only`() {
        val fake = FakeSocket()
        val socket = NsSocketWakeLock(wakeLock, permanent = false).wakeful(fake)
        val seen = mutableListOf<String>()
        val dataEvents = listOf("create", "update", "delete", "announcement", "alarm", "urgent_alarm", "clear_alarm")
        dataEvents.forEach { event -> socket.on(event) { seen += "$event:$it" } }

        dataEvents.forEach { fake.listeners.getValue(it)("payload") }

        verify(wakeLock, org.mockito.kotlin.times(dataEvents.size)).acquire(5_000L)
        verify(wakeLock, never()).acquire(30_000L)
        assertThat(seen).containsExactlyElementsIn(dataEvents.map { "$it:payload" }).inOrder()
    }

    @Test
    fun `the lock is taken before the listener runs`() {
        val fake = FakeSocket()
        val socket = NsSocketWakeLock(wakeLock, permanent = false).wakeful(fake)
        val listener: (String) -> Unit = mock()
        socket.on("create", listener)

        fake.listeners.getValue("create")("doc")

        inOrder(wakeLock, listener) {
            verify(wakeLock).acquire(5_000L)
            verify(listener).invoke("doc")
        }
    }

    @Test
    fun `the subscribe answer holds the lock for 30 s and reaches the caller`() {
        val fake = FakeSocket()
        val socket = NsSocketWakeLock(wakeLock, permanent = false).wakeful(fake)
        var answer: String? = null

        socket.emitWithAck("subscribe", "{}") { answer = it }
        verify(wakeLock, never()).acquire(any())
        fake.ack!!("""{"success":true}""")

        verify(wakeLock).acquire(30_000L)
        assertThat(answer).isEqualTo("""{"success":true}""")
    }

    @Test
    fun `everything else passes straight through`() {
        val fake = FakeSocket()
        val socket = NsSocketWakeLock(wakeLock, permanent = false).wakeful(fake)

        assertThat(socket.id).isEqualTo("socket-id")
        socket.emitAlarmAck(2, "default", 1_800_000L)
        socket.close()

        assertThat(fake.alarmAck).isEqualTo(Triple(2, "default", 1_800_000L))
        assertThat(fake.closed).isTrue()
        verifyNoMoreInteractions(wakeLock)
    }

    @Test
    fun `without a lock nothing happens and the socket still works`() {
        val fake = FakeSocket()
        val sut = NsSocketWakeLock(null, permanent = false)
        sut.start()
        val socket = sut.wakeful(fake)
        var got = ""
        socket.on("create") { got = it }

        socket.connect()
        fake.listeners.getValue("create")("doc")

        assertThat(fake.connected).isTrue()
        assertThat(got).isEqualTo("doc")
    }

    @Test
    fun `timeouts are those of the kusi 3_4 build`() {
        assertThat(NsSocketWakeLock.WAKE_LOCK_TIMEOUT).isEqualTo(30_000L)
        assertThat(NsSocketWakeLock.DATA_WAKE_LOCK_TIMEOUT).isEqualTo(5_000L)
    }
}
