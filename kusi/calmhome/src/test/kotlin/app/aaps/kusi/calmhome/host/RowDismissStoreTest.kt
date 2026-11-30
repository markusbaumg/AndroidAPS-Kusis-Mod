package app.aaps.kusi.calmhome.host

import app.aaps.core.interfaces.notifications.AapsNotification
import app.aaps.core.interfaces.notifications.AlarmSound
import app.aaps.core.interfaces.notifications.NotificationAction
import app.aaps.core.interfaces.notifications.NotificationHandle
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.ContextRow
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.PumpRuns
import app.aaps.kusi.calmhome.model.RowDismiss
import app.aaps.kusi.calmhome.ui.ShipFixtures
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * The host's dismissals (CHANGE 3, [RowDismissStore]): memory only, one per kind, it refuses rows that need action, it
 * wraps the carbs OK ([CarbsAckStore]) and dismisses AAPS's CARBS_REQUIRED note only when the Undo strip ended without
 * Undo. Synthetic data.
 */
class RowDismissStoreTest {

    private val screens = ShipFixtures.screens(Locale.ENGLISH).associateBy { it.name }

    private class Notes : NotificationManager {

        val dismissed = mutableListOf<NotificationId>()
        override val notifications: StateFlow<List<AapsNotification>> = MutableStateFlow(emptyList())
        override fun cleanUp() = error("not expected")
        override fun post(
            id: NotificationId, text: String, level: NotificationLevel, validMinutes: Int, sound: AlarmSound?, actions: List<NotificationAction>, validityCheck: (() -> Boolean)?
        ): NotificationHandle = error("never posts")

        override fun post(
            id: NotificationId, text: String, level: NotificationLevel, date: Long, validTo: Long, sound: AlarmSound?, actions: List<NotificationAction>, validityCheck: (() -> Boolean)?
        ): NotificationHandle = error("never posts")

        override fun post(
            id: NotificationId, textRef: TextRef, level: NotificationLevel, validMinutes: Int, date: Long, validTo: Long, sound: AlarmSound?, actions: List<NotificationAction>,
            validityCheck: (() -> Boolean)?
        ): NotificationHandle = error("never posts")

        override fun dismiss(id: NotificationId) {
            dismissed += id
        }

        override fun dismiss(handle: NotificationHandle) = error("not expected")
        override fun muteAllAlarms() = error("not expected")
    }

    @Test
    fun `rows that need action are refused - a bolus, a pod fault, a suspended pod, the loop not running, the pump not reached, URGENT LOW`() {
        val store = RowDismissStore()
        val input = screens.getValue("01_in_range").input
        listOf(
            ContextRow.BolusRunning(0.4, 1.0, 40), ContextRow.BolusDone(1.0, 1.0, false), ContextRow.PodFault, ContextRow.PodSuspended,
            ContextRow.LoopNotRunning(null, 16), ContextRow.PumpNotReached(null, PumpRuns(null))
        ).forEach { row -> assertThat(store.dismiss(row, input)).isNull() }
        // owner, 30 Nov 2026: URGENT LOW (the ship fixture at 2,9) is refused as well, its row stays
        val urgent = screens.getValue("03_urgent_low_night").input
        val row = CalmStateMapper.map(urgent).context!!
        assertThat((row as ContextRow.Low).urgent).isTrue()
        assertThat(store.dismiss(row, urgent)).isNull()
        assertThat(CalmStateMapper.map(store.shown(urgent)).context).isEqualTo(row)
        assertThat(store.dismissals).isEmpty()
        assertThat(store.carbs.ack).isNull()
    }

    @Test
    fun `a LOW dismissal hides the row, Undo brings it back, an ended one is dropped for good`() {
        val store = RowDismissStore()
        val low = screens.getValue("03b_low_carbs_required").input
        val row = CalmStateMapper.map(low).context!!
        val d = store.dismiss(row, low)!!
        assertThat(d.kind).isEqualTo(RowDismiss.Kind.LOW)
        assertThat(CalmStateMapper.map(store.shown(low)).context).isNull()
        store.undo(RowDismiss.Kind.LOW)
        assertThat(CalmStateMapper.map(store.shown(low)).context).isEqualTo(row)
        // again, then glucose back to 4,3 (ended): settle drops it; the next low shows its row
        store.dismiss(row, low)
        val up = low.copy(now = low.now + 5 * 60_000L, bgMgdl = 78.0, bgTimestamp = low.now + 5 * 60_000L)
        store.settle(up)
        assertThat(store.dismissals).isEmpty()
        val again = up.copy(now = up.now + 5 * 60_000L, bgMgdl = 65.0, bgTimestamp = up.now + 5 * 60_000L)
        assertThat(CalmStateMapper.map(store.shown(again)).context).isInstanceOf(ContextRow.Low::class.java)
    }

    @Test
    fun `review 1610 - a new low that started while Calm home was not drawn shows its row without a settle`() {
        val store = RowDismissStore()
        val low = screens.getValue("03b_low_carbs_required").input
        val row = CalmStateMapper.map(low).context!!
        store.dismiss(row, low)!!
        // screen off or Full AAPS: no settle ran. Glucose went to 4,3 and back down to 3,7 within 10 min
        val t = low.now
        val again = low.copy(
            now = t + 10 * 60_000L, bgMgdl = 66.0, bgTimestamp = t + 10 * 60_000L,
            recentReadings = low.recentReadings + CurvePoint(t + 5 * 60_000L, 78.0) + CurvePoint(t + 10 * 60_000L, 66.0)
        )
        assertThat(CalmStateMapper.map(store.shown(again)).context).isInstanceOf(ContextRow.Low::class.java)
    }

    @Test
    fun `CARBS is the carbs OK - AAPS's note is dismissed only when the strip ended without Undo, once`() {
        val store = RowDismissStore()
        val notes = Notes()
        val asking = screens.getValue("01_in_range").input.copy(carbsReq = 7)
        val row = CalmStateMapper.map(asking).context!!
        assertThat(row).isInstanceOf(ContextRow.CarbsRequired::class.java)
        val d = store.dismiss(row, asking)!!
        assertThat(d.kind).isEqualTo(RowDismiss.Kind.CARBS)
        assertThat(store.carbs.ack?.grams).isEqualTo(7)
        assertThat(store.dismissals).isEmpty()
        assertThat(notes.dismissed).isEmpty()
        // Undo: nothing in AAPS has changed
        store.undo(RowDismiss.Kind.CARBS)
        assertThat(store.carbs.ack).isNull()
        store.stripEnded(RowDismiss.Kind.CARBS, notes)
        assertThat(notes.dismissed).isEmpty()
        // again, and the strip ends without Undo: the note goes, once
        store.dismiss(row, asking)
        store.stripEnded(RowDismiss.Kind.CARBS, notes)
        assertThat(notes.dismissed).containsExactly(NotificationId.CARBS_REQUIRED)
        // other kinds never touch AAPS's notifications
        val low = screens.getValue("03b_low_carbs_required").input
        store.dismiss(CalmStateMapper.map(low).context!!, low)
        store.stripEnded(RowDismiss.Kind.LOW, notes)
        assertThat(notes.dismissed).containsExactly(NotificationId.CARBS_REQUIRED)
    }

    @Test
    fun `one dismissal per kind - a second replaces the first`() {
        val store = RowDismissStore()
        val base = screens.getValue("01h_in_range_24h").input
        store.dismiss(ContextRow.InRange24h(87), base)
        store.dismiss(ContextRow.InRange24h(87), base.copy(now = base.now + 60_000L))
        assertThat(store.dismissals.keys).containsExactly(RowDismiss.Kind.IN_RANGE)
        assertThat(store.dismissals.getValue(RowDismiss.Kind.IN_RANGE).at).isEqualTo(base.now + 60_000L)
    }
}
