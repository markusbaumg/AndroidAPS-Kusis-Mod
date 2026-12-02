package app.aaps.kusi.widget

import app.aaps.kusi.confirmcore.KusiAgeBands
import app.aaps.kusi.widget.LockWidgetLogic.Palette
import app.aaps.kusi.widget.LockWidgetLogic.Tier
import app.aaps.kusi.widgets.R
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI HW11: the home widget and the lock widget follow the one glucose-age / loop-age table of every surface
 * ([KusiAgeBands]). The quick-bolus STALE lock and the no-data minute keep their own constants (a display change must
 * never move a lock); they are pinned equal to the table here.
 */
class KusiAgeBandsWidgetTest {

    private val min = 60_000L
    private val now = 1_795_870_980_000L

    @Test fun `the widget's stale lock and no-data minute are the table's, pinned not shared`() {
        assertThat(WidgetLogic.STALE_MS).isEqualTo(KusiAgeBands.GLUCOSE_OLD_MIN * min)
        assertThat(WidgetLogic.NO_DATA_MS).isEqualTo(KusiAgeBands.GLUCOSE_NONE_MIN * min)
    }

    @Test fun `the lock widget reads the table`() {
        assertThat(LockWidgetLogic.AGE_WARN_MIN).isEqualTo(KusiAgeBands.GLUCOSE_WARN_MIN)
        assertThat(LockWidgetLogic.LOOP_LATE_MIN).isEqualTo(KusiAgeBands.LOOP_WARN_MIN)
        assertThat(LockWidgetLogic.LOOP_STALLED_MIN).isEqualTo(KusiAgeBands.LOOP_ALERT_MIN)
    }

    @Test fun `home widget age colour - grey under 6, amber 6 to 11, red from 12`() {
        (0L..5L).forEach { assertThat(WidgetLogic.ageColour(it)).isEqualTo(R.color.kusi_widget_glass_txt2) }
        (6L..11L).forEach { assertThat(WidgetLogic.ageColour(it)).isEqualTo(R.color.kusi_widget_glass_high) }
        (12L..45L).forEach { assertThat(WidgetLogic.ageColour(it)).isEqualTo(R.color.kusi_widget_glass_low) }
    }

    /** The minute a band starts on the lock widget is the one the home widget uses (amber age 6, red old age 12). */
    @Test fun `lock widget age runs follow the same bands`() {
        val p: Palette = LockWidgetLogic.LIGHT
        fun meta(ageMin: Long) = LockWidgetLogic.build(
            LockWidgetLogic.Input(
                now = now, bgMgdl = 117.0, bgTimestamp = now - ageMin * min, arrow = null, mmol = true, iob = 0.5, cob = null, aps = true,
                lastLoopRun = now - min
            ), Tier.M, p
        ).meta!!.first().color
        assertThat(meta(5)).isEqualTo(p.txt2)
        assertThat(meta(6)).isEqualTo(p.high)
        assertThat(meta(11)).isEqualTo(p.high)
        assertThat(meta(12)).isEqualTo(p.low)
        assertThat(meta(29)).isEqualTo(p.low)
    }
}
