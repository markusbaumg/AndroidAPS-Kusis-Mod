package app.aaps.kusi.widget

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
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
 * update), and never throws into the caller. The home widget is, like the stock widgets, held back while no display
 * is on. The lock-screen widget is not: it may be shown on the always-on display (doze), it was updated on every
 * tick in 3.4, and it skips unchanged states itself.
 */
@ContributesBinding(AppScope::class, replaces = [WidgetUpdaterImpl::class])
@SingleIn(AppScope::class)
@Inject
class KusiWidgetUpdater(
    private val stock: WidgetUpdaterImpl,
    private val context: Context
) : WidgetUpdater {

    private val gate = KusiScreenGate()
    private val displayManager: DisplayManager? = context.getSystemService(DisplayManager::class.java)

    /** One fan-out at a time, in call order, off the caller's thread */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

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
        stock.update(from)
        launchGuarded {
            LockWidget.updateWidget(context, from)
            if (gate.request(isAnyDisplayOn())) KusiWidget.updateWidget(context, from)
        }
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
