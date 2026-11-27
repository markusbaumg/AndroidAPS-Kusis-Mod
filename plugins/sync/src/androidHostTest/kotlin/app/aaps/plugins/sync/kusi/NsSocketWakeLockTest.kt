package app.aaps.plugins.sync.kusi

import android.os.PowerManager
import app.aaps.plugins.sync.nsclientV3.ws.NsSocket
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever

/**
 * The wake lock policy of the NSClient service. Ported from the wake lock tests of
 * NSClientV3ServiceTest in the kusi 3.4.2.6 build, on the 4.x socket interface, plus the `settings`
 * frames of client control (new in 4.x) and the rule that a hold is never shortened.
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

    /** A frame the way SocketIoNsSocket hands it over: JSONObject.toString(), no blanks. */
    private val settingsFrame =
        """{"colName":"settings","doc":{"identifier":"aaps-cc-1234","srvModified":1764240000000,"signed":"{\"a\":1}"}}"""
    private val deviceStatusFrame =
        """{"colName":"devicestatus","doc":{"identifier":"ds-1","srvModified":1764240000000,"device":"openaps://samsung"}}"""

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
        fake.listeners.getValue("create")(settingsFrame)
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

        verify(wakeLock, times(2)).acquire(30_000L)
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

        verify(wakeLock, times(dataEvents.size)).acquire(5_000L)
        verify(wakeLock, never()).acquire(30_000L)
        assertThat(seen).containsExactlyElementsIn(dataEvents.map { "$it:payload" }).inOrder()
    }

    @Test
    fun `a device status echo, the most frequent frame, holds the lock for 5 s`() {
        val fake = FakeSocket()
        val socket = NsSocketWakeLock(wakeLock, permanent = false).wakeful(fake)
        socket.on("create") {}
        socket.on("update") {}

        fake.listeners.getValue("create")(deviceStatusFrame)
        fake.listeners.getValue("update")(deviceStatusFrame)

        verify(wakeLock, times(2)).acquire(5_000L)
        verify(wakeLock, never()).acquire(30_000L)
    }

    @Test
    fun `a settings frame, the way a client command reaches the master, holds the lock for 30 s`() {
        val fake = FakeSocket()
        val socket = NsSocketWakeLock(wakeLock, permanent = false).wakeful(fake)
        val seen = mutableListOf<String>()
        socket.on("create") { seen += "create" }
        socket.on("update") { seen += "update" }

        fake.listeners.getValue("create")(settingsFrame)
        fake.listeners.getValue("update")(settingsFrame)

        verify(wakeLock, times(2)).acquire(30_000L)
        verify(wakeLock, never()).acquire(5_000L)
        assertThat(seen).containsExactly("create", "update").inOrder()
    }

    @Test
    fun `which frames count as settings frames`() {
        assertThat(NsSocketWakeLock.isSettingsFrame(settingsFrame)).isTrue()
        // another JSON writer may put blanks around the colon
        assertThat(NsSocketWakeLock.isSettingsFrame("""{ "colName" : "settings", "doc": {} }""")).isTrue()
        assertThat(NsSocketWakeLock.isSettingsFrame(deviceStatusFrame)).isFalse()
        // the word in a note, even as escaped JSON text, is not the collection
        assertThat(NsSocketWakeLock.isSettingsFrame("""{"colName":"treatments","doc":{"notes":"changed settings"}}""")).isFalse()
        assertThat(NsSocketWakeLock.isSettingsFrame("""{"colName":"treatments","doc":{"notes":"{\"colName\":\"settings\"}"}}""")).isFalse()
        assertThat(NsSocketWakeLock.isSettingsFrame("")).isFalse()

        // only the document events: a delete carries no command
        assertThat(NsSocketWakeLock.timeoutFor("create", settingsFrame)).isEqualTo(30_000L)
        assertThat(NsSocketWakeLock.timeoutFor("update", settingsFrame)).isEqualTo(30_000L)
        assertThat(NsSocketWakeLock.timeoutFor("delete", settingsFrame)).isEqualTo(5_000L)
        assertThat(NsSocketWakeLock.timeoutFor("alarm", settingsFrame)).isEqualTo(5_000L)
    }

    @Test
    fun `a short hold never cuts a longer one that is still running`() {
        var now = 1_000_000L
        whenever(wakeLock.isHeld).thenReturn(true)
        val fake = FakeSocket()
        val socket = NsSocketWakeLock(wakeLock, permanent = false) { now }.wakeful(fake)
        socket.on("create") {}

        // a client command: 30 s, until 1_030_000
        fake.listeners.getValue("create")(settingsFrame)
        verify(wakeLock).acquire(30_000L)

        // the device status echo 1 s later would end the hold at 1_006_000: skipped
        now += 1_000
        fake.listeners.getValue("create")(deviceStatusFrame)
        verify(wakeLock, never()).acquire(5_000L)

        // 26 s after the command a 5 s hold reaches beyond the running one: taken
        now += 25_000
        fake.listeners.getValue("create")(deviceStatusFrame)
        verify(wakeLock).acquire(5_000L)
    }

    @Test
    fun `a hold that has ended is taken again even when the clock says it should still run`() {
        var now = 0L
        val fake = FakeSocket()
        val socket = NsSocketWakeLock(wakeLock, permanent = false) { now }.wakeful(fake)
        socket.on("create") {}
        whenever(wakeLock.isHeld).thenReturn(true)
        socket.connect()
        clearInvocations(wakeLock)

        // released early (the service's onDestroy, or the system): isHeld says so
        whenever(wakeLock.isHeld).thenReturn(false)
        now += 1_000
        fake.listeners.getValue("create")(deviceStatusFrame)

        verify(wakeLock).acquire(5_000L)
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
