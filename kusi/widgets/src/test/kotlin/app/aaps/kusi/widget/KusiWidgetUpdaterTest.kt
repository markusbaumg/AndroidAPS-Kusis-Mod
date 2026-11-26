package app.aaps.kusi.widget

import android.content.Context
import app.aaps.ui.widget.WidgetUpdaterImpl
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * KusiWidgetUpdater replaces the WidgetUpdater binding (Metro `replaces`), so every caller of WidgetUpdater.update
 * (MainApp minute tick and language change, PostCalculationRunner on the loop's workflow, the stock widget settings)
 * goes through it. It must hand the stock updater exactly what it got, once, and the kusi part must never throw into
 * or block the caller.
 */
class KusiWidgetUpdaterTest {

    private val stock: WidgetUpdaterImpl = mock()

    /** A mocked Context has no DisplayManager: the updater then assumes a display is on and registers no listener */
    private val context: Context = mock()

    private fun sut() = KusiWidgetUpdater(stock, context)

    @Test
    fun `every caller reaches the stock updater exactly once with the same argument`() {
        val sut = sut()
        val ran = CountDownLatch(3)
        sut.kusiUpdate = { ran.countDown() }

        sut.update("WorkFlow")
        sut.update("MainApp tick")
        sut.update("WorkFlow")

        assertThat(ran.await(10, TimeUnit.SECONDS)).isTrue()
        verify(stock, times(2)).update("WorkFlow")
        verify(stock, times(1)).update("MainApp tick")
        verifyNoMoreInteractions(stock)
    }

    @Test
    fun `the stock update runs on the caller's thread before update returns, the kusi part after it on another thread`() {
        val sut = sut()
        val caller = Thread.currentThread()
        var stockThread: Thread? = null
        var kusiThread: Thread? = null
        var kusiFrom: String? = null
        var stockDoneBeforeKusi = false
        doAnswer { stockThread = Thread.currentThread(); null }.whenever(stock).update("WorkFlow")
        val ran = CountDownLatch(1)
        sut.kusiUpdate = { from ->
            kusiFrom = from
            stockDoneBeforeKusi = stockThread != null
            kusiThread = Thread.currentThread()
            ran.countDown()
        }

        sut.update("WorkFlow")
        // the stock part is done when update returns, as without the kusi module
        assertThat(stockThread).isSameInstanceAs(caller)

        assertThat(ran.await(10, TimeUnit.SECONDS)).isTrue()
        assertThat(kusiFrom).isEqualTo("WorkFlow")
        assertThat(stockDoneBeforeKusi).isTrue()
        assertThat(kusiThread).isNotNull()
        assertThat(kusiThread).isNotSameInstanceAs(caller)
    }

    @Test
    fun `a failing kusi part never reaches the caller and does not stop later updates`() {
        val sut = sut()
        val failed = CountDownLatch(1)
        sut.kusiUpdate = { failed.countDown(); throw IllegalStateException("kusi widget failed") }

        sut.update("WorkFlow") // no exception here
        assertThat(failed.await(10, TimeUnit.SECONDS)).isTrue()

        val ran = CountDownLatch(1)
        sut.kusiUpdate = { ran.countDown() }
        sut.update("WorkFlow")
        assertThat(ran.await(10, TimeUnit.SECONDS)).isTrue()
        verify(stock, times(2)).update("WorkFlow")
    }

    @Test
    fun `a blocked kusi part never blocks the caller`() {
        val sut = sut()
        val release = CountDownLatch(1)
        val entered = CountDownLatch(1)
        sut.kusiUpdate = { entered.countDown(); release.await(10, TimeUnit.SECONDS) }
        try {
            val start = System.nanoTime()
            sut.update("WorkFlow")
            assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue()
            // the kusi part still hangs; the caller (the loop's post-calculation step) already went on
            sut.update("WorkFlow")
            assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)).isLessThan(5_000L)
            verify(stock, times(2)).update("WorkFlow")
        } finally {
            release.countDown()
        }
    }

    @Test
    fun `the real kusi part is quiet when no widget is placed`() {
        // unit-test Android: no AppWidgetManager, so both widgets return at once (the same path as "none placed")
        val sut = sut()
        val real = sut.kusiUpdate
        val done = CountDownLatch(1)
        var error: Throwable? = null
        sut.kusiUpdate = { from ->
            try {
                real(from)
            } catch (e: Throwable) {
                error = e
            } finally {
                done.countDown()
            }
        }
        sut.update("WorkFlow")
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue()
        assertThat(error).isNull()
        verify(stock).update("WorkFlow")
    }
}
