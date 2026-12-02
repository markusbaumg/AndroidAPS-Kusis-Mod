package app.aaps.kusi.confirmcore

import app.aaps.kusi.confirmcore.KusiAgeBands.Level
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI HW11: the one glucose-age and loop-age table of every kusi surface. The minutes are a decision (the strictest
 * rule the surfaces had), so they are pinned here; each surface's own test checks that it follows this table.
 */
class KusiAgeBandsTest {

    @Test fun `the bands are 6 12 30 for glucose and 6 15 for the loop`() {
        assertThat(KusiAgeBands.GLUCOSE_WARN_MIN).isEqualTo(6L)
        assertThat(KusiAgeBands.GLUCOSE_OLD_MIN).isEqualTo(12L)
        assertThat(KusiAgeBands.GLUCOSE_NONE_MIN).isEqualTo(30L)
        assertThat(KusiAgeBands.LOOP_WARN_MIN).isEqualTo(6L)
        assertThat(KusiAgeBands.LOOP_ALERT_MIN).isEqualTo(15L)
    }

    @Test fun `glucose level per minute`() {
        val levels = (0L..40L).associateWith { KusiAgeBands.glucoseLevel(it) }
        (0L..5L).forEach { assertThat(levels[it]).isEqualTo(Level.NORMAL) }
        (6L..11L).forEach { assertThat(levels[it]).isEqualTo(Level.WARN) }
        (12L..40L).forEach { assertThat(levels[it]).isEqualTo(Level.ALERT) }
        assertThat(KusiAgeBands.glucoseLevel(null)).isEqualTo(Level.ALERT)
    }

    @Test fun `loop level per minute, unknown is no level`() {
        (0L..5L).forEach { assertThat(KusiAgeBands.loopLevel(it)).isEqualTo(Level.NORMAL) }
        (6L..14L).forEach { assertThat(KusiAgeBands.loopLevel(it)).isEqualTo(Level.WARN) }
        (15L..60L).forEach { assertThat(KusiAgeBands.loopLevel(it)).isEqualTo(Level.ALERT) }
        assertThat(KusiAgeBands.loopLevel(null)).isNull()
    }

    @Test fun `the confirm warning's stale minute is the table's (pinned, not shared)`() {
        assertThat(KusiConfirmBuilder.STALE_MIN.toLong()).isEqualTo(KusiAgeBands.GLUCOSE_OLD_MIN)
    }

    @Test fun `stricter only - old glucose is never less than amber, a late loop never green`() {
        for (m in 0L..120L) {
            if (m >= KusiAgeBands.GLUCOSE_WARN_MIN) assertThat(KusiAgeBands.glucoseLevel(m)).isNotEqualTo(Level.NORMAL)
            if (m >= KusiAgeBands.LOOP_WARN_MIN) assertThat(KusiAgeBands.loopLevel(m)).isNotEqualTo(Level.NORMAL)
        }
    }
}
