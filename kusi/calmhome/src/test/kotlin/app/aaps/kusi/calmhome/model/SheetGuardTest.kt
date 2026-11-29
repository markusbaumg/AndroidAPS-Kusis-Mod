package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * Review of steps 1–5: the safety states an open in-window sheet must not cover. Each one that **starts** while a
 * sheet is open closes it; one that was there when the sheet was opened keeps it open.
 */
class SheetGuardTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun state(
        bg: Double? = 128.0,
        bgAge: Long = 1,
        mode: RM.Mode = RM.Mode.CLOSED_LOOP,
        loopAge: Long? = 1,
        suspended: Boolean = false,
        notes: List<Note> = emptyList(),
        bolus: RunningBolus? = null,
        carbsReq: Int = 0
    ) = CalmStateMapper.map(
        CalmInput(
            now = now, aps = true, bgMgdl = bg, bgTimestamp = bg?.let { now - bgAge * min }, trend = TrendArrow.FLAT,
            mode = mode, pumpSuspended = suspended, lastLoopRun = loopAge?.let { now - it * min }, notes = notes,
            bolus = bolus, carbsReq = carbsReq
        )
    )

    private fun states(s: CalmHomeState) = SheetGuard.states(s)

    @Test
    fun `calm has no safety state`() {
        assertThat(states(state())).isEmpty()
    }

    @Test
    fun `each trigger of the review is a safety state`() {
        assertThat(states(state(bg = 65.0))).containsAtLeast(SafetyState.LOW, SafetyState.ROW_LOW)
        assertThat(states(state(bg = 50.0))).containsAtLeast(SafetyState.URGENT_LOW, SafetyState.ROW_LOW)
        assertThat(states(state(bgAge = 13))).contains(SafetyState.GLUCOSE_STALE)
        assertThat(states(state(bgAge = 31))).containsAtLeast(SafetyState.GLUCOSE_NONE, SafetyState.ROW_NO_GLUCOSE)
        assertThat(states(state(bg = null))).contains(SafetyState.GLUCOSE_NONE)
        assertThat(states(state(loopAge = 16))).containsAtLeast(SafetyState.LOOP_RED, SafetyState.LOOP_NOT_RUNNING)
        assertThat(states(state(mode = RM.Mode.DISCONNECTED_PUMP))).contains(SafetyState.LOOP_RED)
        val fault = Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, "Occlusion", now)
        assertThat(states(state(notes = listOf(fault)))).containsAtLeast(SafetyState.POD_FAULT, SafetyState.ROW_POD_FAULT, SafetyState.NO_INSULIN)
        assertThat(states(state(suspended = true, mode = RM.Mode.SUSPENDED_BY_PUMP)))
            .containsAtLeast(SafetyState.POD_SUSPENDED, SafetyState.ROW_POD_SUSPENDED, SafetyState.NO_INSULIN)
        assertThat(states(state(bolus = RunningBolus(1.0, 0.2, 20, smb = false)))).contains(SafetyState.ROW_BOLUS)
        val unreachable = Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "Pump unreachable", now)
        assertThat(states(state(notes = listOf(unreachable)))).contains(SafetyState.ROW_PUMP_NOT_REACHED)
        assertThat(states(state(carbsReq = 15))).contains(SafetyState.ROW_CARBS)
    }

    @Test
    fun `a high, a pause or the eat reminder do not close a sheet`() {
        assertThat(states(state(bg = 250.0))).isEmpty()
        assertThat(states(state(mode = RM.Mode.SUSPENDED_BY_USER))).isEmpty()
        assertThat(SheetGuard.rowState(ContextRow.EatReminder)).isNull()
        assertThat(SheetGuard.rowState(ContextRow.Paused(123L))).isNull()
        assertThat(SheetGuard.rowState(null)).isNull()
    }

    @Test
    fun `only a state that starts closes - one that was there or ends does not`() {
        val calm = states(state())
        val low = states(state(bg = 65.0))
        val urgentLow = states(state(bg = 50.0))
        assertThat(SheetGuard.startedSince(low, calm)).isTrue()
        assertThat(SheetGuard.startedSince(low, low)).isFalse()
        assertThat(SheetGuard.startedSince(calm, low)).isFalse()
        // a low that becomes an urgent low is a new state
        assertThat(SheetGuard.startedSince(urgentLow, low)).isTrue()
    }

    /** Safety review M1: a stalled open loop or LGS is a safety state like a stalled closed loop */
    @Test
    fun `a stalled open loop or LGS closes a sheet`() {
        listOf(RM.Mode.OPEN_LOOP, RM.Mode.CLOSED_LOOP_LGS).forEach { mode ->
            assertThat(states(state(mode = mode, loopAge = 3))).isEmpty()
            val late = states(state(mode = mode, loopAge = 7))
            assertThat(late).doesNotContain(SafetyState.LOOP_NOT_RUNNING)
            val stalled = states(state(mode = mode, loopAge = 16))
            assertThat(stalled).containsAtLeast(SafetyState.LOOP_RED, SafetyState.LOOP_NOT_RUNNING, SafetyState.ROW_LOOP_NOT_RUNNING)
            assertThat(SheetGuard.startedSince(stalled, late)).isTrue()
            assertThat(state(mode = mode, loopAge = 16).context).isEqualTo(ContextRow.LoopNotRunning(null, 16))
        }
    }

    /** Safety review m5: a state counts while a higher row holds the slot, so it closes a sheet when it starts */
    @Test
    fun `a row state behind a higher row still counts`() {
        val bolus = RunningBolus(1.0, 0.2, 20, smb = false)
        val unreachable = Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "Pump unreachable", now)
        val before = state(bolus = bolus)
        val after = state(bolus = bolus, notes = listOf(unreachable), carbsReq = 15)
        assertThat(after.context).isInstanceOf(ContextRow.BolusRunning::class.java)
        assertThat(states(after)).containsAtLeast(SafetyState.ROW_PUMP_NOT_REACHED, SafetyState.ROW_CARBS)
        assertThat(SheetGuard.startedSince(states(after), states(before))).isTrue()
    }
}
