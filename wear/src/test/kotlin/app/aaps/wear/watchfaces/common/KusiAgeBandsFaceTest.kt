package app.aaps.wear.watchfaces.common

import app.aaps.kusi.confirmcore.KusiAgeBands
import app.aaps.wear.watchfaces.common.FaceState.BgAge
import app.aaps.wear.watchfaces.common.FaceState.Level
import app.aaps.wear.watchfaces.common.FaceState.LoopHealth
import app.aaps.wear.watchfaces.common.FaceState.LoopMode
import app.aaps.wear.watchfaces.common.FaceState.LoopRun
import app.aaps.wear.watchfaces.glass.GlassFaceLogic
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI HW11: Halo, Glass and Orbit read the one glucose-age / loop-age table of every kusi surface ([KusiAgeBands], in
 * :kusi:confirmcore, the module phone and watch share). The bolus ball's freshness lock keeps its own constant (a
 * display change must never move a lock); it is pinned equal to the table.
 */
class KusiAgeBandsFaceTest {

    @Test fun `FaceState reads the table`() {
        assertThat(FaceState.AGING_MIN).isEqualTo(KusiAgeBands.GLUCOSE_WARN_MIN)
        assertThat(FaceState.STALE_MIN).isEqualTo(KusiAgeBands.GLUCOSE_OLD_MIN)
        assertThat(FaceState.VERY_STALE_MIN).isEqualTo(KusiAgeBands.GLUCOSE_NONE_MIN)
        assertThat(FaceState.LOOP_WARN_MIN).isEqualTo(KusiAgeBands.LOOP_WARN_MIN)
        assertThat(FaceState.LOOP_BAD_MIN).isEqualTo(KusiAgeBands.LOOP_ALERT_MIN)
        assertThat(FaceState.DATA_FRESH_MS).isEqualTo(KusiAgeBands.GLUCOSE_OLD_MIN * FaceState.MINUTE_MS)
    }

    @Test fun `the bolus ball's freshness lock is the table's old minute, pinned not shared`() {
        assertThat(BolusRequestGuard.DATA_FRESH_MS).isEqualTo(KusiAgeBands.GLUCOSE_OLD_MIN * FaceState.MINUTE_MS)
    }

    @Test fun `age label level per minute is the table's level`() {
        for (m in 0L..90L) {
            val expected = when (KusiAgeBands.glucoseLevel(m)) {
                KusiAgeBands.Level.NORMAL -> Level.NORMAL
                KusiAgeBands.Level.WARN   -> Level.WARN
                KusiAgeBands.Level.ALERT  -> Level.ALERT
            }
            assertThat(FaceState.ageLevel(FaceState.bgAge(m))).isEqualTo(expected)
            assertThat(GlassFaceLogic.ageLevel(m)).isEqualTo(expected)
        }
        assertThat(FaceState.ageLevel(BgAge.NONE)).isEqualTo(Level.ALERT)
    }

    @Test fun `loop health per minute is the table's level (real loop run time)`() {
        for (m in 0L..60L) {
            val expected = when (KusiAgeBands.loopLevel(m)) {
                KusiAgeBands.Level.NORMAL -> LoopHealth.OK
                KusiAgeBands.Level.WARN   -> LoopHealth.WARN
                KusiAgeBands.Level.ALERT  -> LoopHealth.BAD
                null                      -> LoopHealth.NEVER
            }
            assertThat(FaceState.loopHealth(m, LoopRun.RUNNING, LoopMode.CLOSED, realRun = true)).isEqualTo(expected)
        }
        assertThat(FaceState.loopHealth(null, LoopRun.RUNNING, LoopMode.CLOSED)).isEqualTo(LoopHealth.NEVER)
    }
}
