package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * Facts compact (FINAL_SPEC §4.2, §11): which card is open, and every event that folds it. Pure: the card shows only
 * what the screen knows, it never changes a loop input.
 */
class FactsRevealTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    @Test
    fun `a tap opens, a second tap folds, the other pill switches`() {
        assertThat(FactsReveal.NONE.on(FactsReveal.Event.TAP_IOB)).isEqualTo(FactsReveal.IOB)
        assertThat(FactsReveal.IOB.on(FactsReveal.Event.TAP_IOB)).isEqualTo(FactsReveal.NONE)
        assertThat(FactsReveal.NONE.on(FactsReveal.Event.TAP_TARGET)).isEqualTo(FactsReveal.TARGET)
        assertThat(FactsReveal.TARGET.on(FactsReveal.Event.TAP_TARGET)).isEqualTo(FactsReveal.NONE)
        // at most one card: the other pill switches
        assertThat(FactsReveal.IOB.on(FactsReveal.Event.TAP_TARGET)).isEqualTo(FactsReveal.TARGET)
        assertThat(FactsReveal.TARGET.on(FactsReveal.Event.TAP_IOB)).isEqualTo(FactsReveal.IOB)
    }

    @Test
    fun `every fold event of section 4_2 folds an open card`() {
        val folds = listOf(
            FactsReveal.Event.TAP_CARD, FactsReveal.Event.BACK, FactsReveal.Event.ESCAPE, FactsReveal.Event.TIMEOUT,
            FactsReveal.Event.POINTER_ELSEWHERE, FactsReveal.Event.SHEET, FactsReveal.Event.SCROLL, FactsReveal.Event.PAUSE,
            FactsReveal.Event.SLOT_CHANGED, FactsReveal.Event.SAFETY
        )
        for (open in listOf(FactsReveal.IOB, FactsReveal.TARGET)) for (e in folds) {
            assertThat(open.on(e)).isEqualTo(FactsReveal.NONE)
        }
        // a closed card stays closed on all of them
        for (e in folds) assertThat(FactsReveal.NONE.on(e)).isEqualTo(FactsReveal.NONE)
    }

    @Test
    fun `new data and a touch inside keep the card`() {
        for (open in FactsReveal.entries) {
            assertThat(open.on(FactsReveal.Event.NEW_DATA)).isEqualTo(open)
            assertThat(open.on(FactsReveal.Event.TOUCH_INSIDE)).isEqualTo(open)
        }
    }

    @Test
    fun `the auto-fold is 8 s or the phone's recommended time, none with TalkBack`() {
        assertThat(FactsReveal.timeoutMs(null, touchExploration = false)).isEqualTo(8_000L)
        assertThat(FactsReveal.timeoutMs(8_000L, touchExploration = false)).isEqualTo(8_000L)
        assertThat(FactsReveal.timeoutMs(20_000L, touchExploration = false)).isEqualTo(20_000L)
        // never shorter than the 8 s
        assertThat(FactsReveal.timeoutMs(3_000L, touchExploration = false)).isEqualTo(8_000L)
        assertThat(FactsReveal.timeoutMs(20_000L, touchExploration = true)).isNull()
        assertThat(FactsReveal.timeoutMs(null, touchExploration = true)).isNull()
    }

    // ---------------------------------------------------------------- the safety folds (raw state)

    private fun input(
        bg: Double? = 128.0,
        bgAge: Long = 1,
        bolus: RunningBolus? = null,
        notes: List<Note> = emptyList(),
        carbsReq: Int = 0
    ) = CalmInput(
        now = now, aps = true, bgMgdl = bg, bgTimestamp = bg?.let { now - bgAge * min }, trend = TrendArrow.FLAT,
        mode = RM.Mode.CLOSED_LOOP, lastLoopRun = now - min, bolus = bolus, notes = notes, carbsReq = carbsReq
    )

    private fun safety(i: CalmInput) = CalmStateMapper.map(i).let { FactsReveal.Safety.of(it) }

    @Test
    fun `calm to calm starts nothing`() {
        assertThat(safety(input()).started(safety(input()))).isFalse()
        assertThat(safety(input(bg = 140.0)).started(safety(input()))).isFalse()
    }

    @Test
    fun `LOW, URGENT LOW, stale, no data, a bolus, the banner and a raw row of priority 1 to 4 start a fold`() {
        val calm = safety(input())
        assertThat(safety(input(bg = 65.0)).started(calm)).isTrue()
        // LOW to URGENT LOW is worse: it folds again
        assertThat(safety(input(bg = 50.0)).started(safety(input(bg = 65.0)))).isTrue()
        assertThat(safety(input(bgAge = 13)).started(calm)).isTrue()
        assertThat(safety(input(bg = null)).started(calm)).isTrue()
        assertThat(safety(input(bolus = RunningBolus(2.0, 0.2, 10, smb = false))).started(calm)).isTrue()
        val fault = Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, "Occlusion", now)
        assertThat(safety(input(notes = listOf(fault))).started(calm)).isTrue()
        // a raw row of priority 1 to 4: carbs needed
        assertThat(safety(input(carbsReq = 15)).started(calm)).isTrue()
    }

    @Test
    fun `a state that was there when the card opened does not fold it, getting better does not either`() {
        val low = safety(input(bg = 65.0))
        assertThat(low.started(low)).isFalse()
        assertThat(safety(input(bg = 65.0)).started(safety(input(bg = 50.0)))).isFalse()
        assertThat(safety(input()).started(low)).isFalse()
    }

    @Test
    fun `the safety picture reads the raw row, a hidden row still counts`() {
        val s = CalmStateMapper.map(input(carbsReq = 15))
        // the row as the slot shows it (hidden: none) and as it is raw
        assertThat(FactsReveal.Safety.of(s.copy(context = null), rawContext = s.context).row).isNotNull()
        assertThat(FactsReveal.Safety.of(s.copy(context = null), rawContext = null).row).isNull()
    }

    @Test
    fun `the slot identity changes with the row's kind and with the Undo strip`() {
        val low = CalmStateMapper.map(input(bg = 65.0)).context
        val carbs = CalmStateMapper.map(input(carbsReq = 15)).context
        assertThat(FactsReveal.slot(low)).isNotEqualTo(FactsReveal.slot(null))
        assertThat(FactsReveal.slot(low)).isNotEqualTo(FactsReveal.slot(carbs))
        assertThat(FactsReveal.slot(low)).isEqualTo(FactsReveal.slot(CalmStateMapper.map(input(bg = 60.0)).context))
        assertThat(FactsReveal.slot(low, strip = "LOW")).isNotEqualTo(FactsReveal.slot(low))
    }
}
