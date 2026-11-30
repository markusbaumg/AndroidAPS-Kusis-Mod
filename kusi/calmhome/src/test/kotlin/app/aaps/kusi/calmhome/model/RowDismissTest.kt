package app.aaps.kusi.calmhome.model

import app.aaps.kusi.calmhome.model.RowDismiss.Back
import app.aaps.kusi.calmhome.model.RowDismiss.Kind
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The return rules of a dismissal (CHANGE 3, DISMISS_SPEC §3, FINAL_SPEC §14.3): one case per rule and edge. Pure,
 * synthetic numbers.
 */
class RowDismissTest {

    private val t0 = 1_700_000_000_000L
    private val min = 60_000L

    /** A fresh reading of [mgdl] at [at] (default: now), seen at [now] */
    private fun now(
        now: Long = t0, mgdl: Double? = 65.0, at: Long? = now, range: GlucoseRange? = GlucoseRange.LOW, carbsReq: Int = 0,
        readings: List<CurvePoint> = emptyList(), quality: BgQuality = BgQuality.OK, eat: Boolean = false, eatStart: Long? = null,
        eatEnd: Long? = null, mode: ContextRow.ModeRow? = null, tirSetting: Boolean = false, tir: Int? = null
    ): RowDismiss.Now {
        val age = at?.let { (now - it) / min }
        val fresh = mgdl != null && age != null && age < 12
        return RowDismiss.Now(
            now = now, bgMgdl = mgdl, bgAt = at, fresh = fresh, noData = mgdl == null || age == null || age >= 30, ageMin = if (mgdl == null) null else age,
            range = range, carbsReq = carbsReq, readings = readings, quality = quality, eatReminder = eat, eatStartedAt = eatStart, eatEndsAt = eatEnd,
            modeRow = mode, tirSetting = tirSetting, tir = tir,
            carbs = CarbsAck.Now(now, carbsReq, low = range == GlucoseRange.LOW || range == GlucoseRange.URGENT_LOW, carbs = emptySet())
        )
    }

    private fun low(stale: Boolean = false, carbsReq: Int = 0, mgdl: Double = 65.0, at: Long = t0 - (if (stale) 13 * min else 0)): RowDismiss.Dismissal =
        RowDismiss.dismiss(
            ContextRow.Low(urgent = false, carbsReq = carbsReq, stale = stale),
            now(mgdl = mgdl, at = at, range = GlucoseRange.LOW, carbsReq = carbsReq)
        )!!

    // ---------------------------------------------------------------- LOW

    @Test
    fun `LOW - the snapshot is taken at the commit, with the reading, stale and AAPS's carbs`() {
        val d = low(carbsReq = 15)
        assertThat(d.kind).isEqualTo(Kind.LOW)
        assertThat(d.at).isEqualTo(t0)
        assertThat(d.snapshot).isEqualTo(RowDismiss.Snapshot.Low(65.0, stale = false, noData = false, carbsReq = 15))
        assertThat(d.name).isEqualTo(RowDismiss.Name.LOW)
        assertThat(RowDismiss.backBy(d)).isEqualTo(t0 + 15 * min)
        assertThat(RowDismiss.back(d, now(now = t0 + min, at = t0 + min, mgdl = 64.0))).isNull()
    }

    @Test
    fun `LOW - turns URGENT LOW after a non-urgent dismissal - back, WORSE`() {
        val d = low()
        assertThat(RowDismiss.back(d, now(now = t0 + 5 * min, at = t0 + 5 * min, mgdl = 60.0, range = GlucoseRange.URGENT_LOW))).isEqualTo(Back.WORSE)
    }

    @Test
    fun `owner 30 Nov - URGENT LOW cannot be dismissed, fresh or stale - no kind, no name, no snapshot`() {
        listOf(
            ContextRow.Low(urgent = true, carbsReq = 20, stale = false),
            ContextRow.Low(urgent = true, carbsReq = 0, stale = true),
            ContextRow.Low(urgent = true, carbsReq = 0, stale = false, recorded = CarbsRecord(15.0, t0 - min))
        ).forEach { r ->
            assertThat(RowDismiss.kindOf(r)).isNull()
            assertThat(RowDismiss.nameOf(r)).isNull()
            assertThat(RowDismiss.dismiss(r, now(mgdl = 52.0, range = GlucoseRange.URGENT_LOW, carbsReq = 20))).isNull()
        }
        // LOW keeps its swipe: fresh and "Last reading was low"
        assertThat(RowDismiss.kindOf(ContextRow.Low(urgent = false, carbsReq = 15, stale = false))).isEqualTo(Kind.LOW)
        assertThat(RowDismiss.nameOf(ContextRow.Low(urgent = false, carbsReq = 15, stale = false))).isEqualTo(RowDismiss.Name.LOW)
        assertThat(RowDismiss.nameOf(ContextRow.Low(urgent = false, carbsReq = 0, stale = true))).isEqualTo(RowDismiss.Name.LAST_LOW)
    }

    @Test
    fun `dosing review R9-2 - an old reading under 54 cannot be dismissed either, and it ends a held stale LOW`() {
        // "Last reading was low" from a reading under 54 mg/dL: no kind, no name, no snapshot (like URGENT LOW)
        val r = ContextRow.Low(urgent = false, carbsReq = 0, stale = true, lastUrgent = true)
        assertThat(RowDismiss.kindOf(r)).isNull()
        assertThat(RowDismiss.nameOf(r)).isNull()
        assertThat(RowDismiss.dismiss(r, now(mgdl = 50.0, at = t0 - 13 * min, range = GlucoseRange.LOW))).isNull()
        // a stale LOW at 60 held; a reading of 50 then arrives already old (a late upload, 14 min old): back, WORSE
        val d = low(stale = true, mgdl = 60.0)
        val late = now(now = t0 + 2 * min, mgdl = 50.0, at = t0 - 12 * min, range = GlucoseRange.LOW)
        assertThat(late.fresh).isFalse()
        assertThat(late.lastUrgent).isTrue()
        assertThat(RowDismiss.back(d, late)).isEqualTo(Back.WORSE)
        // the same late reading at 55: the stale LOW still holds (the 15 min, the other rules)
        assertThat(RowDismiss.back(d, now(now = t0 + 2 * min, mgdl = 55.0, at = t0 - 12 * min, range = GlucoseRange.LOW))).isNull()
    }

    @Test
    fun `owner 30 Nov - a LOW dismissal never holds through an URGENT LOW - back, WORSE, at every point of the hold`() {
        // fresh LOW, stale LOW, with carbs entered, AAPS asking for less, the reading only 1 mg per dL lower
        val cases = listOf(low(), low(carbsReq = 15), low(stale = true, mgdl = 60.0))
        cases.forEach { d ->
            for (m in listOf(1L, 5L, 14L)) {
                val at = t0 + m * min
                val urgent = now(now = at, at = at, mgdl = d.let { (it.snapshot as RowDismiss.Snapshot.Low).mgdl } - 1.0, range = GlucoseRange.URGENT_LOW)
                assertThat(RowDismiss.back(d, urgent)).isEqualTo(Back.WORSE)
                val treated = urgent.copy(carbs = urgent.carbs.copy(carbs = setOf(at - 30_000L)))
                assertThat(RowDismiss.back(d, treated)).isEqualTo(Back.WORSE)
                assertThat(RowDismiss.hides(d, treated)).isFalse()
            }
        }
    }

    @Test
    fun `LOW - a fall of exactly 9 mg per dL since the dismissal brings it back, 8 does not`() {
        val d = low(mgdl = 65.0)
        val at = t0 + 5 * min
        assertThat(RowDismiss.back(d, now(now = at, at = at, mgdl = 56.0, range = GlucoseRange.LOW))).isEqualTo(Back.WORSE)
        assertThat(RowDismiss.back(d, now(now = at, at = at, mgdl = 57.0, range = GlucoseRange.LOW))).isNull()
        // the lowest of the readings since the dismissal counts, also when the newest is higher again
        assertThat(RowDismiss.back(d, now(now = at, at = at, mgdl = 63.0, readings = listOf(CurvePoint(t0 + 2 * min, 55.0))))).isEqualTo(Back.WORSE)
        // a reading before the dismissal does not
        assertThat(RowDismiss.back(d, now(now = at, at = at, mgdl = 63.0, readings = listOf(CurvePoint(t0 - 2 * min, 50.0))))).isNull()
    }

    @Test
    fun `LOW - fresh to stale at 12 min, and stale to no data at 30 min - back, DATA_LOST`() {
        val d = low()
        assertThat(RowDismiss.back(d, now(now = t0 + 11 * min, at = t0))).isNull()
        assertThat(RowDismiss.back(d, now(now = t0 + 12 * min, at = t0))).isEqualTo(Back.DATA_LOST)
        // a stale low dismissed: back when it becomes no data
        val s = low(stale = true)
        assertThat(RowDismiss.back(s, now(now = t0 + 10 * min, at = t0 - 13 * min))).isNull()
        assertThat(RowDismiss.back(s, now(now = t0 + 17 * min, at = t0 - 13 * min))).isEqualTo(Back.DATA_LOST)
    }

    @Test
    fun `LOW - AAPS asks for 5 g more - back, MORE_CARBS - 4 g more does not`() {
        val d = low(carbsReq = 15)
        assertThat(RowDismiss.back(d, now(now = t0 + min, at = t0 + min, carbsReq = 20))).isEqualTo(Back.MORE_CARBS)
        assertThat(RowDismiss.back(d, now(now = t0 + min, at = t0 + min, carbsReq = 19))).isNull()
    }

    @Test
    fun `LOW - 15 min brings it back, 14 59 does not`() {
        val d = low()
        assertThat(RowDismiss.back(d, now(now = t0 + 15 * min - 1_000L, at = t0 + 10 * min))).isNull()
        assertThat(RowDismiss.back(d, now(now = t0 + 15 * min, at = t0 + 10 * min))).isEqualTo(Back.TIME)
    }

    @Test
    fun `LOW - a fresh reading of 76 ends it, 75 does not - ended, a new low shows its row`() {
        val d = low()
        assertThat(RowDismiss.back(d, now(now = t0 + 5 * min, at = t0 + 5 * min, mgdl = 76.0, range = GlucoseRange.IN_RANGE))).isEqualTo(Back.ENDED)
        assertThat(RowDismiss.back(d, now(now = t0 + 5 * min, at = t0 + 5 * min, mgdl = 75.0, range = GlucoseRange.IN_RANGE))).isNull()
        // dropped for good: the next low is a new episode (keep is null, nothing hides it)
        assertThat(RowDismiss.keep(d, now(now = t0 + 5 * min, at = t0 + 5 * min, mgdl = 80.0, range = GlucoseRange.IN_RANGE))).isNull()
    }

    @Test
    fun `LOW - carbs entered keep it hidden (the person is treating it)`() {
        val d = low(carbsReq = 15)
        val n = now(now = t0 + 3 * min, at = t0 + 3 * min, carbsReq = 15).let { it.copy(carbs = it.carbs.copy(carbs = setOf(t0 + 2 * min))) }
        assertThat(RowDismiss.back(d, n)).isNull()
    }

    @Test
    fun `LOW - review 1610 - any reading since the dismissal at 76 or above ends it, also when the newest is low again`() {
        val d = low(mgdl = 65.0)
        // 80 at +5 min (Calm home not drawn, nothing settled), 66 at +10 min: a new low, not the dismissed one
        val n = now(now = t0 + 10 * min, at = t0 + 10 * min, mgdl = 66.0, readings = listOf(CurvePoint(t0 + 5 * min, 80.0), CurvePoint(t0 + 10 * min, 66.0)))
        assertThat(RowDismiss.back(d, n)).isEqualTo(Back.ENDED)
        // 75 since then does not end it
        val n75 = now(now = t0 + 10 * min, at = t0 + 10 * min, mgdl = 66.0, readings = listOf(CurvePoint(t0 + 5 * min, 75.0), CurvePoint(t0 + 10 * min, 66.0)))
        assertThat(RowDismiss.back(d, n75)).isNull()
        // a reading of 80 before the dismissal does not either
        val before = now(now = t0 + 10 * min, at = t0 + 10 * min, mgdl = 66.0, readings = listOf(CurvePoint(t0 - 5 * min, 80.0), CurvePoint(t0 + 10 * min, 66.0)))
        assertThat(RowDismiss.back(d, before)).isNull()
    }

    @Test
    fun `LOW - review 1610 - a stale low dismissed, fresh data back and still low - back, CHANGED`() {
        val s = low(stale = true, mgdl = 66.0)
        // still stale: it holds
        assertThat(RowDismiss.back(s, now(now = t0 + 5 * min, at = t0 - 13 * min, mgdl = 66.0))).isNull()
        // a fresh reading, still low (and not 9 lower): the row is "Glucose is low" with Carbs eaten now
        assertThat(RowDismiss.back(s, now(now = t0 + 5 * min, at = t0 + 4 * min, mgdl = 64.0))).isEqualTo(Back.CHANGED)
        // a fresh reading out of the low ends it
        assertThat(RowDismiss.back(s, now(now = t0 + 5 * min, at = t0 + 4 * min, mgdl = 90.0, range = GlucoseRange.IN_RANGE))).isEqualTo(Back.ENDED)
    }

    // ---------------------------------------------------------------- CARBS (CarbsAck, unchanged)

    @Test
    fun `CARBS - delegates to CarbsAck - low, carbs entered, more carbs, request ended, 30 min`() {
        val d = RowDismiss.dismiss(ContextRow.CarbsRequired(7), now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, carbsReq = 7))!!
        assertThat(d.kind).isEqualTo(Kind.CARBS)
        assertThat((d.snapshot as RowDismiss.Snapshot.Carbs).ack.grams).isEqualTo(7)
        fun n(t: Long, req: Int = 7, range: GlucoseRange = GlucoseRange.IN_RANGE) = now(now = t, at = t, mgdl = 100.0, range = range, carbsReq = req)
        assertThat(RowDismiss.back(d, n(t0 + min))).isNull()
        assertThat(RowDismiss.back(d, n(t0 + min, range = GlucoseRange.LOW))).isEqualTo(Back.WORSE)
        assertThat(RowDismiss.back(d, n(t0 + min).let { it.copy(carbs = it.carbs.copy(carbs = setOf(t0))) })).isEqualTo(Back.CARBS_ENTERED)
        assertThat(RowDismiss.back(d, n(t0 + min, req = 12))).isEqualTo(Back.MORE_CARBS)
        assertThat(RowDismiss.back(d, n(t0 + min, req = 0))).isEqualTo(Back.ENDED)
        assertThat(RowDismiss.back(d, n(t0 + 30 * min))).isEqualTo(Back.TIME)
        // nothing to hide while AAPS asks for nothing
        assertThat(RowDismiss.dismiss(ContextRow.CarbsRequired(7), now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, carbsReq = 0))).isNull()
    }

    // ---------------------------------------------------------------- NO_GLUCOSE

    @Test
    fun `NO_GLUCOSE - back when the age crosses 30 min, ended by a fresh reading, 30 min at most`() {
        val d = RowDismiss.dismiss(ContextRow.NoGlucose(20), now(mgdl = 100.0, at = t0 - 20 * min, range = GlucoseRange.IN_RANGE))!!
        assertThat(d.snapshot).isEqualTo(RowDismiss.Snapshot.NoGlucose(20, bgAt = t0 - 20 * min))
        assertThat(RowDismiss.back(d, now(now = t0 + 9 * min, mgdl = 100.0, at = t0 - 20 * min, range = GlucoseRange.IN_RANGE))).isNull()
        assertThat(RowDismiss.back(d, now(now = t0 + 10 * min, mgdl = 100.0, at = t0 - 20 * min, range = GlucoseRange.IN_RANGE))).isEqualTo(Back.DATA_LOST)
        assertThat(RowDismiss.back(d, now(now = t0 + 5 * min, mgdl = 100.0, at = t0 + 5 * min, range = GlucoseRange.IN_RANGE))).isEqualTo(Back.ENDED)
        // dismissed at 35 min (already no data): only the time limit
        val late = RowDismiss.dismiss(ContextRow.NoGlucose(35), now(mgdl = 100.0, at = t0 - 35 * min, range = GlucoseRange.IN_RANGE))!!
        assertThat(RowDismiss.back(late, now(now = t0 + 29 * min, mgdl = 100.0, at = t0 - 35 * min, range = GlucoseRange.IN_RANGE))).isNull()
        assertThat(RowDismiss.back(late, now(now = t0 + 30 * min, mgdl = 100.0, at = t0 - 35 * min, range = GlucoseRange.IN_RANGE))).isEqualTo(Back.TIME)
    }

    @Test
    fun `NO_GLUCOSE - review 1610 - a reading newer than the dismissal's ends it, also when it is old again by now`() {
        val d = RowDismiss.dismiss(ContextRow.NoGlucose(20), now(mgdl = 100.0, at = t0 - 20 * min, range = GlucoseRange.IN_RANGE))!!
        // data came back at +5 min (while Calm home was not drawn) and is lost again: the new gap shows at once
        assertThat(RowDismiss.back(d, now(now = t0 + 20 * min, mgdl = 110.0, at = t0 + 5 * min, range = GlucoseRange.IN_RANGE))).isEqualTo(Back.ENDED)
        // the same reading as at the dismissal: it holds
        assertThat(RowDismiss.back(d, now(now = t0 + 5 * min, mgdl = 100.0, at = t0 - 20 * min, range = GlucoseRange.IN_RANGE))).isNull()
        // dismissed with no reading at all: any reading ends it
        val none = RowDismiss.dismiss(ContextRow.NoGlucose(null), now(mgdl = null, at = null, range = null))!!
        assertThat(none.snapshot).isEqualTo(RowDismiss.Snapshot.NoGlucose(null, bgAt = null))
        assertThat(RowDismiss.back(none, now(now = t0 + 25 * min, mgdl = 100.0, at = t0 + 5 * min, range = GlucoseRange.IN_RANGE))).isEqualTo(Back.ENDED)
        assertThat(RowDismiss.back(none, now(now = t0 + 25 * min, mgdl = null, at = null, range = null))).isNull()
    }

    // ---------------------------------------------------------------- BG_QUALITY

    @Test
    fun `BG_QUALITY - back on FLAT to DOUBLED, ended by OK on a fresh reading, 30 min`() {
        val d = RowDismiss.dismiss(ContextRow.BgQualityRow(BgQuality.FLAT), now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, quality = BgQuality.FLAT))!!
        assertThat(d.name).isEqualTo(RowDismiss.Name.FROZEN)
        fun n(t: Long, q: BgQuality) = now(now = t, at = t, mgdl = 100.0, range = GlucoseRange.IN_RANGE, quality = q)
        assertThat(RowDismiss.back(d, n(t0 + min, BgQuality.FLAT))).isNull()
        assertThat(RowDismiss.back(d, n(t0 + min, BgQuality.DOUBLED))).isEqualTo(Back.CHANGED)
        assertThat(RowDismiss.back(d, n(t0 + min, BgQuality.OK))).isEqualTo(Back.ENDED)
        assertThat(RowDismiss.back(d, n(t0 + 30 * min, BgQuality.FLAT))).isEqualTo(Back.TIME)
    }

    // ---------------------------------------------------------------- EAT_REMINDER

    @Test
    fun `EAT_REMINDER - back when it rings, on +5 min or a new reminder - ended when stopped - 30 min`() {
        val start = t0 - 5 * min
        val end = t0 + 10 * min
        val d = RowDismiss.dismiss(ContextRow.EatReminder, now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, eat = true, eatStart = start, eatEnd = end))!!
        fun n(t: Long, s: Long? = start, e: Long? = end, eat: Boolean = true) = now(now = t, at = t, mgdl = 100.0, range = GlucoseRange.IN_RANGE, eat = eat, eatStart = s, eatEnd = e)
        assertThat(RowDismiss.back(d, n(t0 + 9 * min))).isNull()
        assertThat(RowDismiss.back(d, n(t0 + 10 * min))).isEqualTo(Back.WORSE)
        assertThat(RowDismiss.back(d, n(t0 + min, e = end + 5 * min))).isEqualTo(Back.CHANGED)
        assertThat(RowDismiss.back(d, n(t0 + min, s = t0, e = t0 + 20 * min))).isEqualTo(Back.CHANGED)
        assertThat(RowDismiss.back(d, n(t0 + min, eat = false, s = null, e = null))).isEqualTo(Back.ENDED)
        // dismissed after it rang: only stop, a change or the time limit
        val rung = RowDismiss.dismiss(ContextRow.EatReminder, n(t0 + 11 * min))!!
        assertThat(RowDismiss.back(rung, n(t0 + 20 * min))).isNull()
        assertThat(RowDismiss.back(rung, n(t0 + 41 * min))).isEqualTo(Back.TIME)
    }

    // ---------------------------------------------------------------- MODE

    @Test
    fun `MODE - back on another mode or a new end, ended when the mode ends, 60 min`() {
        val paused = ContextRow.Paused(until = t0 + 90 * min)
        val d = RowDismiss.dismiss(paused, now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, mode = paused))!!
        assertThat(d.name).isEqualTo(RowDismiss.Name.PAUSE)
        fun n(t: Long, m: ContextRow.ModeRow?) = now(now = t, at = t, mgdl = 100.0, range = GlucoseRange.IN_RANGE, mode = m)
        assertThat(RowDismiss.back(d, n(t0 + min, paused))).isNull()
        assertThat(RowDismiss.back(d, n(t0 + min, ContextRow.Paused(until = t0 + 120 * min)))).isEqualTo(Back.CHANGED)
        assertThat(RowDismiss.back(d, n(t0 + min, ContextRow.SuperBolus(until = t0 + 30 * min)))).isEqualTo(Back.CHANGED)
        assertThat(RowDismiss.back(d, n(t0 + min, null))).isEqualTo(Back.ENDED)
        assertThat(RowDismiss.back(d, n(t0 + 60 * min - 1_000L, paused))).isNull()
        assertThat(RowDismiss.back(d, n(t0 + 60 * min, paused))).isEqualTo(Back.TIME)
    }

    @Test
    fun `MODE - Disconnected is a 15 min snooze - back at 15 min, not at 14 59`() {
        val off = ContextRow.Disconnected(until = t0 + 60 * min)
        val d = RowDismiss.dismiss(off, now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, mode = off))!!
        assertThat(RowDismiss.snooze(d)).isTrue()
        assertThat(d.name).isEqualTo(RowDismiss.Name.DISCONNECTED)
        assertThat(RowDismiss.backBy(d)).isEqualTo(t0 + 15 * min)
        fun n(t: Long) = now(now = t, at = t, mgdl = 100.0, range = GlucoseRange.IN_RANGE, mode = off)
        assertThat(RowDismiss.back(d, n(t0 + 15 * min - 1_000L))).isNull()
        assertThat(RowDismiss.back(d, n(t0 + 15 * min))).isEqualTo(Back.TIME)
    }

    // ---------------------------------------------------------------- IN_RANGE

    @Test
    fun `IN_RANGE - back at 5 points below, not at 4 - ended when the setting is off - 6 h`() {
        val d = RowDismiss.dismiss(ContextRow.InRange24h(87), now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, tirSetting = true, tir = 87))!!
        fun n(t: Long, tir: Int?, setting: Boolean = true) = now(now = t, at = t, mgdl = 100.0, range = GlucoseRange.IN_RANGE, tirSetting = setting, tir = tir)
        assertThat(RowDismiss.back(d, n(t0 + min, 83))).isNull()
        assertThat(RowDismiss.back(d, n(t0 + min, 82))).isEqualTo(Back.WORSE)
        assertThat(RowDismiss.back(d, n(t0 + min, 90, setting = false))).isEqualTo(Back.ENDED)
        assertThat(RowDismiss.back(d, n(t0 + 6 * 60 * min - 1_000L, 87))).isNull()
        assertThat(RowDismiss.back(d, n(t0 + 6 * 60 * min, 87))).isEqualTo(Back.TIME)
    }

    // ---------------------------------------------------------------- every kind

    @Test
    fun `the clock going back by more than 1 min ends every kind - CLOCK - 60 s does not`() {
        val ds = listOf(
            low(),
            RowDismiss.dismiss(ContextRow.NoGlucose(20), now(mgdl = 100.0, at = t0 - 20 * min, range = GlucoseRange.IN_RANGE))!!,
            RowDismiss.dismiss(ContextRow.BgQualityRow(BgQuality.DOUBLED), now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, quality = BgQuality.DOUBLED))!!,
            RowDismiss.dismiss(ContextRow.EatReminder, now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, eat = true, eatStart = t0, eatEnd = t0 + 30 * min))!!,
            RowDismiss.dismiss(ContextRow.Paused(null), now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, mode = ContextRow.Paused(null)))!!,
            RowDismiss.dismiss(ContextRow.InRange24h(80), now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, tirSetting = true, tir = 80))!!
        )
        assertThat(ds.map { it.kind }.toSet()).isEqualTo(Kind.entries.toSet() - Kind.CARBS)
        ds.forEach { d -> assertThat(RowDismiss.back(d, now(now = t0 - 61_000L, mgdl = null, at = null, range = null))).isEqualTo(Back.CLOCK) }
        val stillLow = now(now = t0 - 60_000L, mgdl = 65.0, at = t0 - 60_000L)
        assertThat(RowDismiss.back(ds[0], stillLow)).isNull()
        // CARBS: CarbsAck's own rule (TIME on a clock that goes back)
        val carbs = RowDismiss.dismiss(ContextRow.CarbsRequired(7), now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, carbsReq = 7))!!
        assertThat(RowDismiss.back(carbs, now(now = t0 - 61_000L, mgdl = 100.0, at = t0 - 61_000L, range = GlucoseRange.IN_RANGE, carbsReq = 7))).isEqualTo(Back.CLOCK)
    }

    @Test
    fun `rows that need action can never be dismissed - no kind, no snapshot`() {
        val rows = listOf(
            ContextRow.BolusRunning(0.4, 1.0, 40), ContextRow.BolusDone(1.0, 1.0, false), ContextRow.PodFault, ContextRow.PodSuspended,
            ContextRow.LoopNotRunning(null, 16), ContextRow.PumpNotReached(t0, PumpRuns(null)),
            ContextRow.Low(urgent = true, carbsReq = 20, stale = false), ContextRow.Low(urgent = true, carbsReq = 0, stale = true)
        )
        rows.forEach { r ->
            assertThat(RowDismiss.kindOf(r)).isNull()
            assertThat(RowDismiss.dismiss(r, now())).isNull()
        }
    }

    @Test
    fun `hidden - the kinds whose dismissal holds now`() {
        val d = low()
        val n = RowDismiss.dismiss(ContextRow.InRange24h(87), now(mgdl = 100.0, range = GlucoseRange.IN_RANGE, tirSetting = true, tir = 87))!!
        assertThat(RowDismiss.hidden(listOf(d, n), now(now = t0 + min, at = t0 + min, tirSetting = true, tir = 87))).containsExactly(Kind.LOW, Kind.IN_RANGE)
        assertThat(RowDismiss.hidden(listOf(d, n), now(now = t0 + 16 * min, at = t0 + 16 * min, tirSetting = true, tir = 87))).containsExactly(Kind.IN_RANGE)
    }
}
