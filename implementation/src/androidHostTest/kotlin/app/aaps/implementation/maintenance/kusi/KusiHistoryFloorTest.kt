package app.aaps.implementation.maintenance.kusi

import app.aaps.core.keys.kusi.KusiHistoryIntKey
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * KUSI: why the floor of the history is 16 days and not the 14 the owner had set in the 3.4 build.
 *
 * The statistics screen and the kusi widget show mean glucose, HbA1c and "days with data" over 14 whole
 * calendar days: `DexcomTirCalculatorImpl.calculate` reads the glucose values from
 * `MidnightTime.calcDaysBack(14)` (local midnight 14 days back) to the last midnight, at whatever time of today
 * it is asked. The cleanup deletes everything before `time of the pass - history days`, once a day at any time.
 * The figures are complete only when the cleanup never reaches into the first of those 14 days.
 *
 * Checked here with the calendar of the owner's time zone, for every hour of a day, for normal days and for the
 * weeks around both clock changes of 2026 (29 March, 25 October).
 */
class KusiHistoryFloorTest {

    private val zone = ZoneId.of("Europe/Zurich")

    /** Local midnight [days] days back, as `MidnightTime.calcDaysBack` gives it. */
    private fun midnightDaysBack(now: ZonedDateTime, days: Long) = now.toLocalDate().minusDays(days).atStartOfDay(zone)

    /** The worst case of one moment: a cleanup pass runs right then. Is the first of the 14 days still whole? */
    private fun covers(keepDays: Long, now: ZonedDateTime): Boolean {
        val cutoff = now.toInstant().minus(Duration.ofDays(keepDays)) // T.days: 24 hours each
        return !cutoff.isAfter(midnightDaysBack(now, 14).toInstant())
    }

    private fun moments(): List<ZonedDateTime> {
        val days = listOf(LocalDate.of(2026, 7, 1)) +
            (0L..20L).map { LocalDate.of(2026, 3, 22).plusDays(it) } +
            (0L..20L).map { LocalDate.of(2026, 10, 18).plusDays(it) }
        return days.flatMap { day ->
            (0..23).flatMap { hour -> listOf(0, 59).map { minute -> ZonedDateTime.of(day, LocalTime.of(hour, minute, 59), zone) } }
        }
    }

    @Test
    fun `16 days cover the 14 whole days at every time of day, also around the clock changes`() {
        assertThat(KusiHistoryIntKey.MIN_DAYS).isEqualTo(16)
        moments().forEach { assertWithMessage("$it").that(covers(KusiHistoryIntKey.MIN_DAYS.toLong(), it)).isTrue() }
    }

    @Test
    fun `14 days do not - the first of the 14 days is cut whenever the cleanup has run today`() {
        // already one second after midnight the cutoff is inside the first day
        val justAfterMidnight = ZonedDateTime.of(LocalDate.of(2026, 7, 1), LocalTime.of(0, 0, 1), zone)
        assertThat(covers(14, justAfterMidnight)).isFalse()
        // on a day without a clock change inside the 14 days: at no time of the day
        assertThat(moments().filter { it.toLocalDate() == LocalDate.of(2026, 7, 1) }.none { covers(14, it) }).isTrue()
        // the only exception in the whole list: the first hour of a day while the 23 hour day of 29 March is inside the 14 days
        moments().filter { covers(14, it) }.forEach {
            assertWithMessage("$it").that(it.hour).isEqualTo(0)
            assertWithMessage("$it").that(it.toLocalDate()).isAtLeast(LocalDate.of(2026, 3, 30))
            assertWithMessage("$it").that(it.toLocalDate()).isAtMost(LocalDate.of(2026, 4, 12))
        }
    }

    @Test
    fun `15 days cover them except in the two weeks after the clocks go back`() {
        val failing = moments().filterNot { covers(15, it) }
        assertThat(failing).isNotEmpty()
        // only late in the evening (after 23:00), and only while the 25 hour day of 25 October is inside the 14 days
        failing.forEach {
            assertWithMessage("$it").that(it.hour).isEqualTo(23)
            assertWithMessage("$it").that(it.toLocalDate()).isAtLeast(LocalDate.of(2026, 10, 25))
            assertWithMessage("$it").that(it.toLocalDate()).isAtMost(LocalDate.of(2026, 11, 7))
        }
    }

    /** The age of a sensor is the time since its "sensor change" record: a 15 day sensor needs that record for 15 days. */
    @Test
    fun `16 days are more than the 15 days of a Libre 3 Plus sensor`() {
        assertThat(KusiHistoryIntKey.MIN_DAYS).isGreaterThan(15)
    }
}
