package app.aaps.kusi.calmhome.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** Pod and sensor "left": life − age, so Calm home's "left" and Full AAPS's age always add up to the life (§4.3). */
class DeviceLifeTest {

    private val now = 1_800_000_000_000L
    private val h = DeviceLife.HOUR_MS

    @Test
    fun `a 72 h pod changed 1 d 20 h ago has 1 d 4 h left`() {
        val l = DeviceLife.of(now - 44 * h, now, warnHours = 48, criticalHours = 72)!!
        assertThat(l.ageMs + l.leftMs).isEqualTo(72 * h)
        assertThat(DeviceLife.span(l.leftMs)).isEqualTo(DeviceLife.Span(1, 4, 0))
        assertThat(DeviceLife.format(l.leftMs)).isEqualTo(DeviceLife.SpanFormat.DAYS_HOURS)
        assertThat(l.level).isEqualTo(DeviceLife.Level.NORMAL)
        assertThat(l.overdue).isFalse()
    }

    @Test
    fun `age plus left is the critical age at any moment of the life`() {
        for (ageH in 0L until 72L step 5) {
            val l = DeviceLife.of(now - ageH * h - 17 * 60_000L, now, 48, 72)!!
            assertThat(l.ageMs + l.leftMs).isEqualTo(72 * h)
        }
    }

    @Test
    fun `levels follow the stock warning and critical ages in whole hours`() {
        assertThat(DeviceLife.of(now - 47 * h - 59 * 60_000L, now, 48, 72)!!.level).isEqualTo(DeviceLife.Level.NORMAL)
        assertThat(DeviceLife.of(now - 48 * h, now, 48, 72)!!.level).isEqualTo(DeviceLife.Level.WARNING)
        assertThat(DeviceLife.of(now - 72 * h, now, 48, 72)!!.level).isEqualTo(DeviceLife.Level.CRITICAL)
    }

    @Test
    fun `overdue shows the age, never a negative left`() {
        val l = DeviceLife.of(now - 80 * h, now, 48, 72)!!
        assertThat(l.overdue).isTrue()
        assertThat(l.leftMs).isEqualTo(0L)
        assertThat(l.ageMs).isEqualTo(80 * h)
    }

    @Test
    fun `the sensor may count down to its own display-only life`() {
        // stock 216/240 h (10-day sensor), Calm home 360 h (15-day Libre 3 Plus): 6 days old = 9 days left
        val l = DeviceLife.of(now - 6 * 24 * h, now, 216, 240, ownLifeHours = 360)!!
        assertThat(l.lifeMs).isEqualTo(360 * h)
        assertThat(DeviceLife.span(l.leftMs).days).isEqualTo(9)
        assertThat(DeviceLife.format(l.leftMs)).isEqualTo(DeviceLife.SpanFormat.DAYS)
        assertThat(l.level).isEqualTo(DeviceLife.Level.NORMAL)
        // amber the same 24 h before the end as the stock levels have between warning and critical
        assertThat(DeviceLife.of(now - 335 * h, now, 216, 240, 360)!!.level).isEqualTo(DeviceLife.Level.NORMAL)
        assertThat(DeviceLife.of(now - 336 * h, now, 216, 240, 360)!!.level).isEqualTo(DeviceLife.Level.WARNING)
        assertThat(DeviceLife.of(now - 360 * h, now, 216, 240, 360)!!.level).isEqualTo(DeviceLife.Level.CRITICAL)
    }

    @Test
    fun `an own life of 0 follows the stock critical age`() {
        assertThat(DeviceLife.of(now - h, now, 216, 240, ownLifeHours = 0)!!.lifeMs).isEqualTo(240 * h)
        assertThat(DeviceLife.of(now - h, now, 216, 240, ownLifeHours = 12)!!.lifeMs).isEqualTo(240 * h)
    }

    @Test
    fun `unknown change or no critical age gives no segment`() {
        assertThat(DeviceLife.of(null, now, 48, 72)).isNull()
        assertThat(DeviceLife.of(now - h, now, 0, 0)).isNull()
    }

    @Test
    fun `span formats`() {
        assertThat(DeviceLife.format(9 * 24 * h)).isEqualTo(DeviceLife.SpanFormat.DAYS)
        assertThat(DeviceLife.format(30 * h)).isEqualTo(DeviceLife.SpanFormat.DAYS_HOURS)
        assertThat(DeviceLife.format(4 * h + 5 * 60_000L)).isEqualTo(DeviceLife.SpanFormat.HOURS)
        assertThat(DeviceLife.format(35 * 60_000L)).isEqualTo(DeviceLife.SpanFormat.MINUTES)
        assertThat(DeviceLife.span(-5)).isEqualTo(DeviceLife.Span(0, 0, 0))
    }
}
