package app.aaps.kusi.widget

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import java.util.Collections

/**
 * The kusi widgets render one whole render after the other, in start order, although every render suspends on the
 * database: an older render can never finish after a newer one and put the previous BG back on the widget.
 */
class SerialRendererTest {

    /** What a render does between reading the BG and updateAppWidget: Room queries on another dispatcher */
    private suspend fun databaseQuery(ms: Long) = withContext(Dispatchers.IO) { Thread.sleep(ms) }

    @Test
    fun `a render that waits for the database is not overtaken`() = runBlocking {
        val log = Collections.synchronizedList(mutableListOf<String>())
        val renderer = SerialRenderer()
        val older = renderer.launch {
            log.add("tick: read BG")
            databaseQuery(100)
            log.add("tick: updateAppWidget")
        }
        val newer = renderer.launch {
            log.add("new BG: read BG")
            databaseQuery(1)
            log.add("new BG: updateAppWidget")
        }
        withTimeout(10_000) { joinAll(older, newer) }
        assertThat(log).containsExactly("tick: read BG", "tick: updateAppWidget", "new BG: read BG", "new BG: updateAppWidget").inOrder()
    }

    /** Why the mutex: the first port used only this dispatcher, and the same two renders interleave on it */
    @Test
    fun `a single-thread dispatcher alone lets the newer render finish first`() = runBlocking {
        val log = Collections.synchronizedList(mutableListOf<String>())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        val older = scope.launch {
            log.add("tick: read BG")
            databaseQuery(300)
            log.add("tick: updateAppWidget")
        }
        val newer = scope.launch {
            log.add("new BG: read BG")
            databaseQuery(1)
            log.add("new BG: updateAppWidget")
        }
        withTimeout(10_000) { joinAll(older, newer) }
        assertThat(log).containsExactly("tick: read BG", "new BG: read BG", "new BG: updateAppWidget", "tick: updateAppWidget").inOrder()
    }

    @Test
    fun `renders finish in the order they were started`() = runBlocking {
        val done = Collections.synchronizedList(mutableListOf<Int>())
        val renderer = SerialRenderer()
        val jobs = (0 until 20).map { i ->
            renderer.launch {
                // the earlier renders wait longest
                databaseQuery((20 - i).toLong())
                done.add(i)
            }
        }
        withTimeout(10_000) { jobs.joinAll() }
        assertThat(done).containsExactlyElementsIn(0 until 20).inOrder()
    }

    @Test
    fun `a failing render does not stop the next ones`() = runBlocking {
        val renderer = SerialRenderer()
        val failing = renderer.launch { error("render failed") }
        var ran = false
        val next = renderer.launch { ran = true }
        withTimeout(10_000) { joinAll(failing, next) }
        assertThat(ran).isTrue()
    }
}
