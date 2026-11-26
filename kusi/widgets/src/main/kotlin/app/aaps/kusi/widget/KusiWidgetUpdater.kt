package app.aaps.kusi.widget

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import androidx.annotation.VisibleForTesting
import app.aaps.core.interfaces.widget.WidgetUpdater
import app.aaps.ui.widget.LockWidget
import app.aaps.ui.widget.WidgetUpdaterImpl
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * KUSI: phone widgets. The app's [WidgetUpdater]: hands every update to the stock updater unchanged, then to the kusi
 * widgets. It replaces the stock binding in the DI graph (`replaces`), so no stock file is edited: every caller of
 * WidgetUpdater.update (new BG / loop result, the 60 s tick, language change, widget settings) reaches both.
 *
 * The kusi part runs on its own single thread, never on the caller's (the loop's post-calculation workflow calls
 * update), and never throws into the caller. It only sends broadcasts and does not suspend, so the single thread runs
 * the fan-outs one after the other in call order; the renders themselves are serialized by [SerialRenderer]. The home
 * widget is, like the stock widgets, held back while no display is on. The lock-screen widget is not: it may be shown
 * on the always-on display (doze), it was updated on every tick in 3.4, and it skips unchanged states itself.
 *
 * Guarded by KusiWidgetUpdaterTest: the stock update is called exactly once with the same argument, before the kusi
 * part, and a failing or blocking kusi part never reaches the caller.
 */
@ContributesBinding(AppScope::class, replaces = [WidgetUpdaterImpl::class])
@SingleIn(AppScope::class)
@Inject
class KusiWidgetUpdater(
    private val stock: WidgetUpdaterImpl,
    private val context: Context
) : WidgetUpdater {

    private val gate = KusiScreenGate()
    private val displayManager: DisplayManager? =
        try {
            context.getSystemService(DisplayManager::class.java)
        } catch (e: Throwable) {
            Log.e(TAG, "no display manager", e)
            null
        }

    /** One fan-out at a time, in call order, off the caller's thread */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    /** The kusi part of one update. A var only so the test can make it fail or block; the app never replaces it. */
    @VisibleForTesting
    internal var kusiUpdate: (String) -> Unit = { from ->
        LockWidget.updateWidget(context, from)
        if (gate.request(isAnyDisplayOn())) KusiWidget.updateWidget(context, from)
    }

    init {
        try {
            displayManager?.registerDisplayListener(
                object : DisplayManager.DisplayListener {
                    override fun onDisplayChanged(displayId: Int) {
                        if (isAnyDisplayOn() && gate.displayTurnedOn()) launchGuarded { KusiWidget.updateWidget(context, "DisplayOn") }
                    }

                    override fun onDisplayAdded(displayId: Int) {}
                    override fun onDisplayRemoved(displayId: Int) {}
                },
                Handler(Looper.getMainLooper())
            )
        } catch (e: Throwable) {
            Log.e(TAG, "display listener failed", e)
        }
    }

    override fun update(from: String) {
        // the stock widgets first and unchanged: as without the kusi module (its exceptions reach the caller as before)
        stock.update(from)
        val kusi = kusiUpdate
        launchGuarded { kusi(from) }
    }

    private fun launchGuarded(block: () -> Unit) {
        try {
            scope.launch {
                try {
                    block()
                } catch (e: Throwable) {
                    Log.e(TAG, "kusi widget update failed", e)
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "kusi widget update not started", e)
        }
    }

    /** Without a display manager: assume on. Doze is the always-on display, which shows no widgets. */
    private fun isAnyDisplayOn(): Boolean = displayManager?.displays?.any { it.state !in NOT_SHOWING_WIDGETS } ?: true

    private companion object {

        const val TAG = "KusiWidgetUpdater"
        val NOT_SHOWING_WIDGETS = setOf(Display.STATE_OFF, Display.STATE_DOZE, Display.STATE_DOZE_SUSPEND)
    }
}
