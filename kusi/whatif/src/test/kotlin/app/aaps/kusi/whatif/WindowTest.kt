package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.variants.DayNames
import app.aaps.kusi.whatif.variants.TimeWindow
import app.aaps.kusi.whatif.variants.Window
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `when:` windows (DESIGN 5.2): local time, half-open time ranges, midnight, days, dates, temp target. */
class WindowTest {

    private fun at(text: String) = LocalDateTime.parse(text)
    private fun m(h: Int, min: Int) = h * 60 + min

    @Test
    fun timeIsHalfOpenAndMayCrossMidnight() {
        val night = TimeWindow.parse("22:00-06:00")!!
        assertTrue(night.contains(m(22, 0)))
        assertTrue(night.contains(m(23, 59)))
        assertTrue(night.contains(m(0, 0)))
        assertTrue(night.contains(m(5, 59)))
        assertFalse(night.contains(m(6, 0)))
        assertFalse(night.contains(m(21, 59)))
        assertFalse(night.contains(m(12, 0)))
        val day = TimeWindow.parse("06:00-10:00")!!
        assertTrue(day.contains(m(6, 0)))
        assertTrue(day.contains(m(9, 59)))
        assertFalse(day.contains(m(10, 0)))
        assertEquals("22:00-06:00", night.toString())
        val late = TimeWindow.parse("22:00-24:00")!!
        assertTrue(late.contains(m(23, 59)))
        assertFalse(late.contains(m(0, 0)))
    }

    @Test
    fun badTimes() {
        assertNull(TimeWindow.parse("06:00-06:00"))
        assertNull(TimeWindow.parse("25:00-06:00"))
        assertNull(TimeWindow.parse("06:60-07:00"))
        assertNull(TimeWindow.parse("6-7"))
        assertNull(TimeWindow.parse(""))
        // the whole day is no window: leave time out
        assertNull(TimeWindow.parse("00:00-24:00"))
    }

    @Test
    fun daysUseTheLoopsLocalDate() {
        val weekend = Window(time = TimeWindow.parse("22:00-06:00"), days = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
        // 2026-12-05 is a Saturday
        assertTrue(weekend.matches(at("2026-12-05T23:00"), false))
        assertTrue(weekend.matches(at("2026-12-06T01:00"), false))
        // Monday 01:00 belongs to Monday, not to the Sunday night it started in
        assertFalse(weekend.matches(at("2026-12-07T01:00"), false))
        // Friday 23:00 is not weekend
        assertFalse(weekend.matches(at("2026-12-04T23:00"), false))
        assertEquals("time 22:00-06:00, days sat sun", weekend.describe())
    }

    @Test
    fun dayRangesWrapOverTheWeekEnd() {
        assertEquals(5, DayNames.parse("mon..fri")!!.size)
        assertEquals(setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY), DayNames.parse("fri..mon"))
        assertEquals(setOf(DayOfWeek.SUNDAY), DayNames.parse("Sunday"))
        assertNull(DayNames.parse("someday"))
        assertNull(DayNames.parse("mon..fri..sun"))
    }

    @Test
    fun datesAreInclusive() {
        val r = Window.parseDates("2026-12-01..2026-12-14").getOrThrow()
        val w = Window(dates = r)
        assertTrue(w.matches(at("2026-12-01T00:00"), false))
        assertTrue(w.matches(at("2026-12-14T23:59"), false))
        assertFalse(w.matches(at("2026-11-30T23:59"), false))
        assertFalse(w.matches(at("2026-12-15T00:00"), false))
        assertEquals(LocalDate.parse("2026-12-03")..LocalDate.parse("2026-12-03"), Window.parseDates("2026-12-03").getOrThrow())
        assertTrue(Window.parseDates("2026-12-14..2026-12-01").isFailure)
        assertTrue(Window.parseDates("2026-02-30..2026-03-01").isFailure)
    }

    @Test
    fun tempTargetAndAlways() {
        assertTrue(Window(tt = true).matches(at("2026-12-01T12:00"), true))
        assertFalse(Window(tt = true).matches(at("2026-12-01T12:00"), false))
        assertTrue(Window(tt = false).matches(at("2026-12-01T12:00"), false))
        assertTrue(Window.ALWAYS.always)
        assertTrue(Window.ALWAYS.matches(at("2026-12-01T12:00"), true))
        assertEquals("always", Window.ALWAYS.describe())
        assertEquals("no temp target", Window(tt = false).describe())
    }
}
