package app.aaps.kusi.confirmcore

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI: insulin flow. The watch and the phone's Calm home insulin flow show the same warnings because they share
 * [KusiConfirmBuilder]. These are the thresholds the watch had before the move to :kusi:confirmcore; a change here
 * changes both surfaces at once and is a decision, not a side effect.
 */
class KusiConfirmThresholdsTest {

    @Test fun `thresholds are the ones the watch had`() {
        assertThat(KusiConfirmBuilder.RECENT_BOLUS_MIN).isEqualTo(15)
        assertThat(KusiConfirmBuilder.STALE_MIN).isEqualTo(12)
        assertThat(KusiConfirmBuilder.FALLING_MGDL).isEqualTo(-5.0)
        assertThat(KusiConfirmBuilder.FALLING_FAST_MGDL).isEqualTo(-10.0)
        assertThat(KusiConfirmBuilder.NEAR_MAX_FRACTION).isEqualTo(0.8)
        assertThat(KusiConfirmBuilder.LAST_BOLUS_SHOWN_MIN).isEqualTo(720)
        assertThat(KusiConfirmBuilder.EPS).isEqualTo(1e-6)
    }

    @Test fun `warning ids and levels are the wire and UI keys the watch uses`() {
        assertThat(KusiConfirmWarning.LEVEL_CAUTION).isEqualTo(1)
        assertThat(KusiConfirmWarning.LEVEL_DANGER).isEqualTo(2)
        assertThat(
            listOf(
                KusiConfirmWarning.W_BG_LOW, KusiConfirmWarning.W_BG_FALLING, KusiConfirmWarning.W_BG_STALE, KusiConfirmWarning.W_NO_BG,
                KusiConfirmWarning.W_RECENT_BOLUS, KusiConfirmWarning.W_NEAR_MAX_BOLUS, KusiConfirmWarning.W_CONSTRAINT, KusiConfirmWarning.W_LOW_FALLING
            )
        ).containsExactly("bg_low", "bg_falling", "bg_stale", "no_bg", "recent_bolus", "near_max_bolus", "constraint", "bg_low_falling").inOrder()
    }
}
