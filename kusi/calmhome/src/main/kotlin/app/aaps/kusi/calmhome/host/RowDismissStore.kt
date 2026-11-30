package app.aaps.kusi.calmhome.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.ContextRow
import app.aaps.kusi.calmhome.model.RowDismiss

/**
 * Swipe to dismiss (CHANGE 3, [RowDismiss]): the owner's dismissals, in memory only (one per app process, held by the
 * plugin like [CarbsAckStore], which it wraps for the CARBS kind; a restart, process death or update shows every row
 * again). At most one per kind. It refuses a row that cannot be dismissed (a running or finished bolus, a pod fault, a
 * suspended pod, the loop not running, the pump not reached, URGENT LOW: [RowDismiss.kindOf] null).
 *
 * Display only: nothing is logged, stored or sent; no loop input, setting, alarm or suggestion changes. The one side
 * effect is the CARBS kind's, as before: AAPS's in-app CARBS_REQUIRED note is dismissed once the Undo strip ended
 * without Undo ([stripEnded]).
 */
class RowDismissStore(val carbs: CarbsAckStore = CarbsAckStore()) {

    /** The dismissals given (the CARBS kind lives in [carbs]). Compose state, so the screen redraws on a change */
    var dismissals: Map<RowDismiss.Kind, RowDismiss.Dismissal> by mutableStateOf(emptyMap())
        private set

    /** [input] with the dismissals that hold now and the carbs ack. A read only */
    fun shown(input: CalmInput): CalmInput {
        val withAck = input.copy(carbsAck = carbs.shown(input))
        if (dismissals.isEmpty()) return withAck
        val n = RowDismiss.Now.of(input)
        return withAck.copy(dismissals = dismissals.filterValues { RowDismiss.hides(it, n) })
    }

    /** Drops what ended at [input] (and the carbs ack): an ended dismissal never comes back */
    fun settle(input: CalmInput) {
        carbs.settle(input)
        if (dismissals.isEmpty()) return
        val n = RowDismiss.Now.of(input)
        val kept = dismissals.filterValues { RowDismiss.hides(it, n) }
        if (kept.size != dismissals.size) dismissals = kept
    }

    /**
     * A swipe, the OK or TalkBack's Hide on [row], as the screen showed it from [input] (the snapshot is taken now, at
     * the commit). Null = refused: the row cannot be dismissed, or there is nothing to hide
     */
    fun dismiss(row: ContextRow, input: CalmInput): RowDismiss.Dismissal? {
        val d = RowDismiss.dismiss(row, RowDismiss.Now.of(input)) ?: return null
        when (val s = d.snapshot) {
            is RowDismiss.Snapshot.Carbs -> carbs.give(s.ack)
            else                         -> dismissals = dismissals + (d.kind to d)
        }
        return d
    }

    /** Undo in the strip, or More → Show: the row is back at once */
    fun undo(kind: RowDismiss.Kind) {
        if (kind == RowDismiss.Kind.CARBS) carbs.drop() else dismissals = dismissals - kind
    }

    /** The Undo strip ended without Undo: for CARBS, AAPS's CARBS_REQUIRED note is dismissed now, once */
    fun stripEnded(kind: RowDismiss.Kind, notificationManager: NotificationManager) {
        if (kind == RowDismiss.Kind.CARBS) carbs.noteDismissed(notificationManager)
    }
}

/**
 * [input] with the dismissals and the carbs ack that hold now ([RowDismissStore.shown]); after the frame what ended is
 * dropped ([RowDismissStore.settle]). The host's and the tests' one path.
 */
@Composable
internal fun RowDismissStore.applied(input: CalmInput): CalmInput {
    SideEffect { settle(input) }
    return shown(input)
}
