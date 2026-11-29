package app.aaps.kusi.calmhome.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CarbsAck

/**
 * The OK on "Carbs needed" ([CarbsAck]): the owner's ack, kept in memory only (one per app process, held by the plugin,
 * so it survives Full AAPS and back and a recreated activity; after a restart the row is back), and the one side effect
 * the OK has besides the screen: AAPS's own in-app CARBS_REQUIRED notification is dismissed through the stock
 * [NotificationManager], exactly what a dismiss of it in AAPS's notification list does. The loop posts it again on its
 * next run while carbs are still required (LoopPlugin), as after a dismiss in AAPS. Nothing is logged, stored or sent;
 * no loop input, setting or suggestion changes ("carbs suggestions suspended", the announcement, the watch are
 * untouched).
 */
class CarbsAckStore {

    /** The OK given, null = none. Compose state, so the screen redraws when it is given or dropped. */
    var ack: CarbsAck.Ack? by mutableStateOf(null)
        private set

    /** The ack as the screen uses it for [input]: the stored one while it holds ([CarbsAck.keep]). A read only. */
    fun shown(input: CalmInput): CarbsAck.Ack? = CarbsAck.keep(ack, CarbsAck.of(input))

    /**
     * Drops an ack that ended at [input] (a low, a carbs entry, more carbs, AAPS no longer asking, 30 min): it never comes
     * back. A low that came and went while Calm home was not on the screen ends it too, from the readings ([CarbsAck.lastLowAt])
     */
    fun settle(input: CalmInput) {
        val held = ack ?: return
        if (CarbsAck.keep(held, CarbsAck.of(input)) == null) ack = null
    }

    /**
     * The tap on OK, for the state the screen showed ([input]): the ack for AAPS's carbsReq then, and AAPS's in-app
     * CARBS_REQUIRED notification dismissed once. Nothing happens while AAPS asks for no carbs.
     */
    fun ok(input: CalmInput, notificationManager: NotificationManager) {
        val given = CarbsAck.ack(CarbsAck.of(input)) ?: return
        ack = given
        notificationManager.dismiss(NotificationId.CARBS_REQUIRED)
    }
}

/**
 * [input] with the ack that holds now ([CarbsAckStore.shown]); after the frame an ack that ended is dropped
 * ([CarbsAckStore.settle]), so a low or a carbs entry ends it for good. The host's and the tests' one path.
 */
@Composable
internal fun CarbsAckStore.applied(input: CalmInput): CalmInput {
    SideEffect { settle(input) }
    return input.copy(carbsAck = shown(input))
}
