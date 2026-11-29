package app.aaps.kusi.calmhome.model

/**
 * Time left of the pod (cannula) and the sensor, for the capsule ("Pod 1d 4h left", "Sensor 9d left"). Pure, display
 * only (design §4.3).
 *
 * Time left = life − age, where the life is the stock status-light CRITICAL age (`statuslights_cage_critical`,
 * `statuslights_sage_critical`), so Calm home's "left" and Full AAPS's age always add up to that life (72 h for a pod
 * at the stock default). Amber and red follow the stock WARNING and CRITICAL levels, compared in whole hours as the
 * stock StatusViewModel does. For the sensor, Calm home may count down to its own display-only life
 * (`kusi_calm_home_sensor_life_h`, e.g. 360 h for a 15-day sensor) without changing the AAPS setting: then amber starts
 * the same number of hours before the end as the stock levels have between WARNING and CRITICAL.
 */
object DeviceLife {

    const val HOUR_MS = 60 * 60 * 1000L

    /** An own life below this many hours means "use the stock critical age" (the setting's 0) */
    const val MIN_OWN_LIFE_HOURS = 24

    enum class Level { NORMAL, WARNING, CRITICAL }

    data class Life(
        /** time since the last change */
        val ageMs: Long,
        /** the life counted down to */
        val lifeMs: Long,
        /** life − age, never negative */
        val leftMs: Long,
        val level: Level,
        /** age reached the life: the capsule then shows the age ("11d old") instead of a time left */
        val overdue: Boolean
    )

    /**
     * @param changedAt time of the last pod / cannula or sensor change (therapy event), null = unknown (no segment)
     * @param warnHours stock WARNING age in hours
     * @param criticalHours stock CRITICAL age in hours
     * @param ownLifeHours Calm home's own life in hours, below [MIN_OWN_LIFE_HOURS] = use [criticalHours]
     */
    fun of(changedAt: Long?, now: Long, warnHours: Int, criticalHours: Int, ownLifeHours: Int = 0): Life? {
        if (changedAt == null || criticalHours <= 0) return null
        val ageMs = (now - changedAt).coerceAtLeast(0L)
        val ageHours = ageMs / HOUR_MS
        val own = ownLifeHours >= MIN_OWN_LIFE_HOURS
        val lifeHours = if (own) ownLifeHours else criticalHours
        val warnAtHours = if (own) lifeHours - (criticalHours - warnHours).coerceAtLeast(0) else warnHours
        val lifeMs = lifeHours * HOUR_MS
        val level = when {
            ageHours >= lifeHours   -> Level.CRITICAL
            ageHours >= warnAtHours -> Level.WARNING
            else                    -> Level.NORMAL
        }
        return Life(ageMs = ageMs, lifeMs = lifeMs, leftMs = (lifeMs - ageMs).coerceAtLeast(0L), level = level, overdue = ageMs >= lifeMs)
    }

    /** A span split for display: whole days, hours and minutes, floored */
    data class Span(val days: Long, val hours: Long, val minutes: Long)

    fun span(ms: Long): Span {
        val m = ms.coerceAtLeast(0L) / 60_000L
        return Span(days = m / (24 * 60), hours = (m / 60) % 24, minutes = m % 60)
    }

    /** How a span is shown: "9d" from 2 days, "1d 4h" from 1 day, "4h" from 1 hour, else "35 min" */
    enum class SpanFormat { DAYS, DAYS_HOURS, HOURS, MINUTES }

    fun format(ms: Long): SpanFormat {
        val s = span(ms)
        return when {
            s.days >= 2  -> SpanFormat.DAYS
            s.days >= 1  -> SpanFormat.DAYS_HOURS
            s.hours >= 1 -> SpanFormat.HOURS
            else         -> SpanFormat.MINUTES
        }
    }
}
