package app.aaps.kusi.whatif.variants

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException

/** Local time of day, half-open [start, end) in minutes; crosses midnight when end <= start (DESIGN 5.2). */
data class TimeWindow(val startMinute: Int, val endMinute: Int) {

    init {
        require(startMinute in 0 until MINUTES_PER_DAY && endMinute in 0..MINUTES_PER_DAY && startMinute != endMinute % MINUTES_PER_DAY)
    }

    fun contains(minuteOfDay: Int): Boolean =
        if (startMinute < endMinute) minuteOfDay in startMinute until endMinute
        else minuteOfDay >= startMinute || minuteOfDay < endMinute

    override fun toString(): String = "${hhmm(startMinute)}-${hhmm(endMinute)}"

    companion object {

        const val MINUTES_PER_DAY = 24 * 60
        private val PATTERN = Regex("""^(\d{2}):(\d{2})-(\d{2}):(\d{2})$""")

        private fun hhmm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

        /** "HH:MM-HH:MM"; the end may be 24:00. Null when the text is not that form or the window is empty. */
        fun parse(text: String): TimeWindow? {
            val m = PATTERN.matchEntire(text.trim()) ?: return null
            val (h1, m1, h2, m2) = m.destructured.toList().map { it.toInt() }
            if (h1 > 23 || m1 > 59 || m2 > 59 || h2 > 24 || (h2 == 24 && m2 != 0)) return null
            val start = h1 * 60 + m1
            val end = h2 * 60 + m2
            if (start == end % MINUTES_PER_DAY) return null
            return TimeWindow(start, end)
        }
    }
}

/**
 * `when` of a rule (DESIGN 5.2): which loops a rule applies to. Every given condition must hold; a missing
 * `when` (all fields null) means every loop. Times and dates are the loop's local time in the tool's zone.
 */
data class Window(
    val time: TimeWindow? = null,
    /** Local date of the loop. */
    val days: Set<DayOfWeek>? = null,
    /** Inclusive. */
    val dates: ClosedRange<LocalDate>? = null,
    /** true: only loops with a temp target; false: only loops without. */
    val tt: Boolean? = null
) {

    val always: Boolean get() = time == null && days == null && dates == null && tt == null

    fun matches(local: LocalDateTime, hasTempTarget: Boolean): Boolean =
        (time == null || time.contains(local.hour * 60 + local.minute)) &&
            (days == null || local.dayOfWeek in days) &&
            (dates == null || local.toLocalDate() in dates) &&
            (tt == null || tt == hasTempTarget)

    /** e.g. "time 22:00-06:00, days sat sun, dates 2026-12-01..2026-12-14, no temp target"; "always" when empty. */
    fun describe(): String = if (always) "always" else listOfNotNull(
        time?.let { "time $it" },
        days?.let { d -> "days " + DayNames.ordered(d).joinToString(" ") },
        dates?.let { "dates ${it.start}..${it.endInclusive}" },
        tt?.let { if (it) "temp target" else "no temp target" }
    ).joinToString(", ")

    companion object {

        val ALWAYS = Window()

        /** "YYYY-MM-DD..YYYY-MM-DD" (inclusive) or one date. Result or the reason it is not valid. */
        fun parseDates(text: String): Result<ClosedRange<LocalDate>> {
            val parts = text.trim().split("..")
            if (parts.size > 2) return Result.failure(IllegalArgumentException("use \"YYYY-MM-DD..YYYY-MM-DD\", for example \"2026-12-01..2026-12-14\""))
            val dates = try {
                parts.map { LocalDate.parse(it.trim()) }
            } catch (_: DateTimeParseException) {
                return Result.failure(IllegalArgumentException("use \"YYYY-MM-DD..YYYY-MM-DD\", for example \"2026-12-01..2026-12-14\""))
            }
            val start = dates.first()
            val end = dates.last()
            if (start > end) return Result.failure(IllegalArgumentException("start is after end"))
            return Result.success(start..end)
        }
    }
}

/** Day names of `days:` - three letters or the full English name, and ranges like "mon..fri". */
object DayNames {

    private val SHORT = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

    fun ordered(days: Set<DayOfWeek>): List<String> = DayOfWeek.entries.filter { it in days }.map { SHORT[it.ordinal] }

    fun day(text: String): DayOfWeek? {
        val t = text.trim().lowercase()
        SHORT.indexOf(t).takeIf { it >= 0 }?.let { return DayOfWeek.entries[it] }
        return DayOfWeek.entries.firstOrNull { it.name.lowercase() == t }
    }

    /** One day or a range "fri..mon" (wraps over the week end). Null when not a day. */
    fun parse(text: String): Set<DayOfWeek>? {
        val parts = text.split("..")
        if (parts.size == 1) return day(text)?.let { setOf(it) }
        if (parts.size != 2) return null
        val a = day(parts[0]) ?: return null
        val b = day(parts[1]) ?: return null
        val out = LinkedHashSet<DayOfWeek>()
        var d = a
        while (true) {
            out += d
            if (d == b) break
            d = d.plus(1)
        }
        return out
    }
}
