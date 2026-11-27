package app.aaps.shared.impl.sharedPreferences.kusi

import app.aaps.shared.impl.sharedPreferences.EncryptedKeyValueStore
import app.aaps.shared.impl.sharedPreferences.StoreBackend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Kusi: how many saves the 4.x encrypted store makes for a run of writes to one key, the way the
 * Nightscout sync walk writes its pointer (`DataSyncSelectorV3.confirmLast*IdIfGreater`: one put per
 * record, uploaded or skipped). The answer decides whether the kusi 3.4 pointer throttle (4ae724fb56)
 * is ported (KUSI_PATCHES.md, track phone-battery, `ns-pointer-writes`).
 *
 * What the store does (EncryptedKeyValueStore): a put changes the memory and sends a request into a
 * CONFLATED channel; one saver takes requests one at a time and writes the whole map. So:
 * - puts that come while a save runs leave one request, and give exactly one more save, with the
 *   last value;
 * - puts that come while no save runs each give their own save: there is no time debounce.
 * A walk that writes faster than a save takes is therefore cut to about (walk time / save time)
 * saves; a walk slower than a save (an upload per record, each a network call) gets a save per write.
 */
class StoreWriteCoalescingTest {

    /** The disk, in memory, with a save that takes [saveMs] of (virtual) time or waits for [gate]. */
    private class SlowBackend(private val saveMs: Long = 0) : StoreBackend {

        var saved: Map<String, Any> = emptyMap()
        var writes = 0
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun read(): Map<String, Any> = saved

        override suspend fun write(values: Map<String, Any>) {
            writes++
            gate?.await()
            if (saveMs > 0) delay(saveMs)
            saved = values
        }
    }

    private fun TestScope.store(backend: SlowBackend) = EncryptedKeyValueStore.open(backend, backgroundScope) { throw it }

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    @Test
    fun `puts made while a save runs give exactly one more save, with the last value`() = runTest {
        val backend = SlowBackend()
        val store = store(backend)
        val gate = CompletableDeferred<Unit>()
        backend.gate = gate

        store.putLong("ns_glucosevalue_last_synced_id", 1)
        runCurrent() // the saver has taken the request and waits in the write
        assertEquals(1, backend.writes)

        for (id in 2L..1_000L) store.putLong("ns_glucosevalue_last_synced_id", id)
        gate.complete(Unit)
        settle()

        assertEquals(2, backend.writes)
        assertEquals(1_000L, backend.saved["ns_glucosevalue_last_synced_id"])
    }

    @Test
    fun `puts made while no save runs each give their own save, there is no time debounce`() = runTest {
        val backend = SlowBackend()
        val store = store(backend)

        for (id in 1L..50L) {
            store.putLong("ns_glucosevalue_last_synced_id", id)
            settle()
        }

        assertEquals(50, backend.writes)
        assertEquals(50L, backend.saved["ns_glucosevalue_last_synced_id"])
    }

    @Test
    fun `a walk that writes every 1 ms against a 5 ms save is cut to about a fifth of the saves`() = runTest {
        val backend = SlowBackend(saveMs = 5)
        val store = store(backend)
        val records = 1_000

        for (id in 1..records) {
            store.putLong("ns_glucosevalue_last_synced_id", id.toLong())
            advanceTimeBy(1)
            runCurrent()
        }
        settle()

        // one save per 5 ms of walk, plus the last one
        assertTrue(backend.writes in records / 5 - 2..records / 5 + 2, "writes ${backend.writes}")
        assertEquals(records.toLong(), backend.saved["ns_glucosevalue_last_synced_id"])
    }

    @Test
    fun `a walk slower than a save, like one upload per record, saves once per record`() = runTest {
        val backend = SlowBackend(saveMs = 5)
        val store = store(backend)

        for (id in 1..100) {
            store.putLong("ns_glucosevalue_last_synced_id", id.toLong())
            advanceTimeBy(200) // a REST call
            runCurrent()
        }
        settle()

        assertEquals(100, backend.writes)
    }
}
