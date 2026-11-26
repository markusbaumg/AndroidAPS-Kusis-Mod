package app.aaps.kusi.widget

import android.content.Context
import app.aaps.ui.widget.LockWidget

/**
 * KUSI: phone widgets. Entry points of the kusi widget family (home widget [KusiWidget], lock-screen widget [LockWidget]).
 * Nothing here feeds the loop.
 */
object KusiWidgets {

    /**
     * Quick-bolus pills of the home widget (two amounts, confirmed in [WidgetBolusActivity]).
     *
     * The confirmation uses the 4.x bolus path of the insulin dialog: ProtectionCheck (APPLICATION, then BOLUS),
     * BatchExecutor.prepare (constraints, SMB pause, the master's confirmation lines) and BatchExecutor.commit.
     * OFF until that flow has been tested on the owner's phone: it compiles and its decisions are unit tested, but a
     * widget that doses is only switched on after a supervised test. With false the pills and the lock text are not
     * shown and WidgetBolusActivity refuses every bolus request (the lock explanation still works).
     */
    const val QUICK_BOLUS_ENABLED = false

    /** Renders every placed kusi widget again (new BG, loop run, 60 s tick, settings). Cheap when none is placed. */
    fun update(context: Context, from: String) {
        LockWidget.updateWidget(context, from)
        KusiWidget.updateWidget(context, from)
    }
}
