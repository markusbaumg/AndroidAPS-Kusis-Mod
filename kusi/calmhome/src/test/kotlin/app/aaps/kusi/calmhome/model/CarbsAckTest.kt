package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.CalmLight.Out
import app.aaps.kusi.calmhome.model.CarbsAck.Back
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test

/**
 * The OK on "Carbs needed" (owner, 29 Nov 2026): one pure rule. The row stays hidden while the OK holds and comes back
 * on any of its conditions: 30 min passed, AAPS asks for 5 g more, AAPS stopped asking, glucose goes (or went, while
 * the screen was off) LOW or URGENT LOW, carbs entered (then shown as soon as AAPS asks again). A LOW row is never hidden; the light stays out while AAPS asks for carbs.
 */
class CarbsAckTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    /** In range 5,0 falling, fresh, the loop fine, AAPS asks for 7 g; one carbs entry 3 h ago */
    private val asking = CalmInput(
        now = now, aps = true, bgMgdl = 90.0, bgTimestamp = now - min, trend = TrendArrow.FORTY_FIVE_DOWN, deltaMgdl = -5.0,
        mode = RM.Mode.CLOSED_LOOP, lastLoopRun = now - min, target = "5,5", iob = 0.4, carbsReq = 7,
        lastCarbs = CarbsRecord(30.0, now - 180 * min)
    )

    /** The OK given at [now] for [asking] */
    private val ok = CarbsAck.ack(CarbsAck.of(asking))!!

    /** [i] [minutes] after the OK, with the OK in the input (as the host passes it) */
    private fun later(minutes: Long, i: CalmInput = asking) = i.copy(now = now + minutes * min, bgTimestamp = now + minutes * min - min, lastLoopRun = now + minutes * min - min, carbsAck = ok)

    private fun back(i: CalmInput) = CarbsAck.back(ok, CarbsAck.of(i))
    private fun row(i: CalmInput) = CalmStateMapper.map(i).context

    @Test
    fun `the OK is given for AAPS's amount and the carbs entries known then, never while AAPS asks for nothing`() {
        assertThat(ok).isEqualTo(CarbsAck.Ack(at = now, grams = 7, carbs = setOf(now - 180 * min)))
        // the host's full list of entries (extended carbs as their parts, future ones too) wins over the newest entry
        val parts = setOf(now - 180 * min, now - 10 * min, now + 20 * min, now + 50 * min)
        assertThat(CarbsAck.ack(CarbsAck.of(asking.copy(carbsEntries = parts)))?.carbs).isEqualTo(parts)
        assertThat(CarbsAck.ack(CarbsAck.of(asking.copy(carbsReq = 0)))).isNull()
    }

    @Test
    fun `while the OK holds the carbs row is gone, the screen is calm and the light stays out`() {
        assertThat(row(asking)).isEqualTo(ContextRow.CarbsRequired(7))
        val s = CalmStateMapper.map(later(2))
        assertThat(back(later(2))).isNull()
        assertThat(s.context).isNull()
        assertThat(CalmQuiet.calm(s)).isTrue()
        assertThat(CalmQuiet.linePlace(s)).isEqualTo(CalmQuiet.LinePlace.NONE)
        // AAPS still asks: the number stays unlit, the row state stays (an open sheet is not closed by the OK)
        assertThat(CalmLight.out(s)).isEqualTo(Out.CARBS)
        assertThat(s.rowStates).contains(SafetyState.ROW_CARBS)
        // without the OK the same screen is unlit by its row
        assertThat(CalmLight.out(CalmStateMapper.map(later(2).copy(carbsAck = null)))).isEqualTo(Out.ROW)
    }

    @Test
    fun `return 1 - 30 min after the OK the row is back`() {
        assertThat(back(later(29))).isNull()
        assertThat(row(later(29))).isNull()
        assertThat(back(later(30))).isEqualTo(Back.TIME)
        assertThat(row(later(30))).isEqualTo(ContextRow.CarbsRequired(7))
        // a clock set back never stretches the 30 min
        assertThat(back(later(-2))).isEqualTo(Back.TIME)
        assertThat(back(asking.copy(now = now - 30_000L, carbsAck = ok))).isNull()
    }

    @Test
    fun `return 2 - AAPS asks for 5 g more than at the OK`() {
        assertThat(back(later(5, asking.copy(carbsReq = 11)))).isNull()
        assertThat(row(later(5, asking.copy(carbsReq = 11)))).isNull()
        assertThat(back(later(5, asking.copy(carbsReq = 12)))).isEqualTo(Back.MORE_CARBS)
        assertThat(row(later(5, asking.copy(carbsReq = 15)))).isEqualTo(ContextRow.CarbsRequired(15))
        // less than at the OK stays hidden
        assertThat(row(later(5, asking.copy(carbsReq = 4)))).isNull()
    }

    @Test
    fun `return 2b - AAPS stopped asking - its next request is a new one and shows the row (review hardening)`() {
        val stopped = later(5, asking.copy(carbsReq = 0))
        assertThat(back(stopped)).isEqualTo(Back.REQUEST_ENDED)
        assertThat(CarbsAck.keep(ok, CarbsAck.of(stopped))).isNull()
        // the store drops the ended ack, so AAPS asking for 4 g after the pause shows the row (below the 5 g rise)
        assertThat(row(later(8, asking.copy(carbsReq = 4)).copy(carbsAck = null))).isEqualTo(ContextRow.CarbsRequired(4))
    }

    @Test
    fun `return 3 - LOW or URGENT LOW - the LOW row is never hidden and has its own verb`() {
        val low = later(5, asking.copy(bgMgdl = 65.0))
        assertThat(back(low)).isEqualTo(Back.LOW)
        assertThat(row(low)).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 7))
        val urgent = later(5, asking.copy(bgMgdl = 50.0, trend = TrendArrow.SINGLE_DOWN))
        assertThat(back(urgent)).isEqualTo(Back.LOW)
        assertThat(row(urgent)).isEqualTo(ContextRow.Low(urgent = true, carbsReq = 7))
        // a stale low ("last LOW") counts as low too
        val staleLow = later(5, asking.copy(bgMgdl = 65.0)).let { it.copy(bgTimestamp = it.now - 20 * min) }
        assertThat(back(staleLow)).isEqualTo(Back.LOW)
        // an OK given at any amount never hides a LOW row
        val big = CarbsAck.Ack(now, 50, setOf(now - 180 * min))
        assertThat(row(low.copy(carbsAck = big))).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 7))
    }

    @Test
    fun `return 3b - a low that came and went while the screen was off ends the OK (review M1)`() {
        // OK at 7 g; phone in the pocket; 3,7 for 10 min from +8 min; it recovers; AAPS asks for 10 g at +20 min
        val readings = (0..20).map { m -> CurvePoint(now + m * min, if (m in 8..17) 67.0 else 95.0) }
        val lastLow = CarbsAck.lastLowAt(readings)
        assertThat(lastLow).isEqualTo(now + 17 * min)
        val back = later(20, asking.copy(bgMgdl = 95.0, carbsReq = 10, lastLowAt = lastLow))
        assertThat(CarbsAck.of(back).low).isFalse()
        assertThat(back(back)).isEqualTo(Back.LOW)
        assertThat(row(back)).isEqualTo(ContextRow.CarbsRequired(10))
        // a low before the OK does not end it; no low in the readings neither; URGENT LOW lies below LOW
        assertThat(back(later(20, asking.copy(lastLowAt = now - 40 * min)))).isNull()
        assertThat(CarbsAck.lastLowAt(readings.map { it.copy(mgdl = 95.0) })).isNull()
        assertThat(CarbsAck.lastLowAt(listOf(CurvePoint(now, 50.0), CurvePoint(now + min, 71.0)))).isEqualTo(now)
    }

    @Test
    fun `return 4 - carbs entered after the OK, and AAPS asks again - the row is back`() {
        val entered = later(10, asking.copy(lastCarbs = CarbsRecord(15.0, now + 8 * min)))
        assertThat(back(entered)).isEqualTo(Back.CARBS_ENTERED)
        assertThat(row(entered)).isEqualTo(ContextRow.CarbsRequired(7))
        // a back-dated entry, the first one ever: an entry that was not there at the OK
        assertThat(back(later(10, asking.copy(lastCarbs = CarbsRecord(15.0, now - 20 * min))))).isEqualTo(Back.CARBS_ENTERED)
        val none = asking.copy(lastCarbs = null)
        val okNone = CarbsAck.ack(CarbsAck.of(none))!!
        assertThat(CarbsAck.back(okNone, CarbsAck.of(none.copy(now = now + min, lastCarbs = CarbsRecord(10.0, now))))).isEqualTo(Back.CARBS_ENTERED)
    }

    @Test
    fun `review M2 - an extended-carbs part falling due or an entry leaving the time range is no new entry`() {
        // extended carbs: parts every 30 min, the graph has them all (future ones too) at the OK
        val parts = setOf(now - 180 * min, now - 20 * min, now + 10 * min, now + 40 * min, now + 70 * min)
        val ext = asking.copy(carbsEntries = parts, lastCarbs = CarbsRecord(5.0, now - 20 * min))
        val okExt = CarbsAck.ack(CarbsAck.of(ext))!!
        // 15 min later the +10 part fell due (the newest entry up to now changed): the OK holds
        val due = ext.copy(now = now + 15 * min, bgTimestamp = now + 14 * min, lastLoopRun = now + 14 * min, lastCarbs = CarbsRecord(5.0, now + 10 * min))
        assertThat(CarbsAck.back(okExt, CarbsAck.of(due))).isNull()
        // the oldest entry left the graph's range: the OK holds
        assertThat(CarbsAck.back(okExt, CarbsAck.of(due.copy(carbsEntries = parts - (now - 180 * min))))).isNull()
        // a deleted entry does not end it either (only a new one does)
        assertThat(back(later(10, asking.copy(lastCarbs = null)))).isNull()
        // a new entry while the extended carbs run (older than their last part): the row is back
        assertThat(CarbsAck.back(okExt, CarbsAck.of(due.copy(carbsEntries = parts + (now + 12 * min))))).isEqualTo(Back.CARBS_ENTERED)
    }

    @Test
    fun `an ended OK is dropped for good - after the low or the carbs it never hides the row again`() {
        val low = later(5, asking.copy(bgMgdl = 65.0))
        assertThat(CarbsAck.keep(ok, CarbsAck.of(low))).isNull()
        assertThat(CarbsAck.keep(ok, CarbsAck.of(later(5)))).isEqualTo(ok)
        assertThat(CarbsAck.keep(null, CarbsAck.of(later(5)))).isNull()
    }

    @Test
    fun `hides only while AAPS still asks - the first match order is low, carbs, more, time`() {
        assertThat(CarbsAck.hides(ok, CarbsAck.of(later(5)))).isTrue()
        assertThat(CarbsAck.hides(ok, CarbsAck.of(later(5, asking.copy(carbsReq = 0))))).isFalse()
        assertThat(CarbsAck.hides(null, CarbsAck.of(later(5)))).isFalse()
        val all = later(40, asking.copy(bgMgdl = 65.0, carbsReq = 30, lastCarbs = CarbsRecord(15.0, now + 8 * min)))
        assertThat(back(all)).isEqualTo(Back.LOW)
        assertThat(back(all.copy(bgMgdl = 90.0))).isEqualTo(Back.CARBS_ENTERED)
        assertThat(back(all.copy(bgMgdl = 90.0, lastCarbs = asking.lastCarbs))).isEqualTo(Back.MORE_CARBS)
        assertThat(back(all.copy(bgMgdl = 90.0, lastCarbs = asking.lastCarbs, carbsReq = 0))).isEqualTo(Back.REQUEST_ENDED)
        assertThat(back(all.copy(bgMgdl = 90.0, lastCarbs = asking.lastCarbs, carbsReq = 7))).isEqualTo(Back.TIME)
    }

    @Test
    fun `the OK touches nothing else - the same state as without the carbs request but the row and the light`() {
        val with = CalmStateMapper.map(later(5))
        val without = CalmStateMapper.map(later(5).copy(carbsAck = null))
        assertWithMessage("only the row differs").that(with.copy(context = without.context, rawContext = without.rawContext, hidden = without.hidden)).isEqualTo(without)
        assertThat(CalmTimers.thresholds(later(5))).contains(now + CarbsAck.HOLD_MS)
    }

    @Test
    fun `review F1 - the re-posted CARBS_REQUIRED note does not bring the notes chip back while the OK holds`() {
        val note = Note(NotificationId.CARBS_REQUIRED, NotificationLevel.NORMAL, "Carbs required: 7 g", now + 3 * min)
        val other = Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.IMPORTANT, "Pump unreachable", now + 2 * min)
        // before the OK the note counts (the row and the chip say it)
        assertThat(CalmStateMapper.map(asking.copy(notes = listOf(note))).notesCount).isEqualTo(1)
        // the loop posts it again a minute after the OK: no chip while the OK holds
        val held = CalmStateMapper.map(later(4, asking.copy(notes = listOf(note))))
        assertThat(held.context).isNull()
        assertThat(held.notesCount).isEqualTo(0)
        assertThat(held.notesImportant).isFalse()
        // other notes still count
        val both = CalmStateMapper.map(later(4, asking.copy(notes = listOf(note, other))))
        assertThat(both.notesCount).isEqualTo(1)
        assertThat(both.notesImportant).isTrue()
        // once the OK ended (30 min), the note counts again
        assertThat(CalmStateMapper.map(later(30, asking.copy(notes = listOf(note)))).notesCount).isEqualTo(1)
    }
}
