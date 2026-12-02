package app.aaps.kusi.calmhome.model

import app.aaps.kusi.confirmcore.KusiAgeBands
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI HW11: Calm home follows the one glucose-age / loop-age table of every surface ([KusiAgeBands]). The loop ages
 * keep their own constants because RED_MIN also turns the Insulin button to "AAPS dialogs only" (a lock); they are
 * pinned equal to the table, so a display change can never move that lock as a side effect.
 */
class KusiAgeBandsCalmTest {

    @Test fun `loop ages are the table's, pinned not shared`() {
        assertThat(LoopWords.AMBER_MIN).isEqualTo(KusiAgeBands.LOOP_WARN_MIN)
        assertThat(LoopWords.RED_MIN).isEqualTo(KusiAgeBands.LOOP_ALERT_MIN)
    }

    @Test fun `the age under the number shows from the table's amber minute`() {
        assertThat(CalmQuiet.AGE_SHOWN_FROM_MIN).isEqualTo(KusiAgeBands.GLUCOSE_WARN_MIN)
    }

    @Test fun `the fresh reading's age is amber from 6 to 11 min, text2 before`() {
        assertThat(CalmQuiet.ageAmber(null)).isFalse()
        (0L..5L).forEach { assertThat(CalmQuiet.ageAmber(it)).isFalse() }
        (6L..11L).forEach { assertThat(CalmQuiet.ageAmber(it)).isTrue() }
        // old glucose is drawn as "last reading 14:12" with the red strike and the red row, never as an amber age
        assertThat(CalmQuiet.ageAmber(12L)).isFalse()
    }

    @Test fun `loop tones follow the table`() {
        for (m in 0L..40L) {
            val expected = when (KusiAgeBands.loopLevel(m)) {
                KusiAgeBands.Level.NORMAL -> Tone.OK
                KusiAgeBands.Level.WARN   -> Tone.AMBER
                KusiAgeBands.Level.ALERT  -> Tone.RED
                null                      -> Tone.GREY
            }
            assertThat(LoopWords.ageTone(m)).isEqualTo(expected)
        }
        assertThat(LoopWords.ageTone(null)).isEqualTo(Tone.GREY)
    }

    /** Old (12) and no data (30) come from the widget's minutes (CalmStateMapper.freshness) and the row's own: the table's */
    @Test fun `old and no data are the table's minutes, pinned not shared`() {
        assertThat(app.aaps.kusi.widget.WidgetLogic.STALE_MS).isEqualTo(KusiAgeBands.GLUCOSE_OLD_MIN * 60_000L)
        assertThat(app.aaps.kusi.widget.WidgetLogic.NO_DATA_MS).isEqualTo(KusiAgeBands.GLUCOSE_NONE_MIN * 60_000L)
        assertThat(RowDismiss.NO_DATA_MIN).isEqualTo(KusiAgeBands.GLUCOSE_NONE_MIN)
    }
}
