package app.aaps.kusi.widget

import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * KUSI: phone widgets. Runs widget renders one after the other, each to its end, in the order they were started.
 *
 * 3.4 rendered on one HandlerThread with blocking database calls, so a render always finished before the next began.
 * In 4.x a render suspends about ten times (Room queries, IOB / COB), and a single-thread dispatcher alone
 * (`limitedParallelism(1)`) lets the next render run at each suspension: two overlapping renders (the 60 s tick and the
 * update after a new BG) interleave, and the older one can finish last and put the previous BG back on the widget.
 * The [Mutex] (fair, first come first served, like the stock WidgetUpdaterImpl's renderMutex) keeps every render whole,
 * so the last render started is the last one applied.
 */
internal class SerialRenderer(dispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)) {

    // The renders catch their own errors; this is the last line, so a render can never take down the loop process
    private val scope = CoroutineScope(SupervisorJob() + dispatcher + CoroutineExceptionHandler { _, e -> Log.e(TAG, "render failed", e) })
    private val mutex = Mutex()

    /** Off the caller's thread. A failed render does not stop the next ones. */
    fun launch(block: suspend () -> Unit): Job = scope.launch { mutex.withLock { block() } }

    private companion object {

        const val TAG = "KusiWidget"
    }
}
