package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.ForecastRule.Hidden
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** C02: the AAPS forecast line is hidden whenever it could draw a recovery that has not happened (12 rows, first match). */
class ForecastRuleTest {

    private fun input(
        setting: Boolean = true,
        prediction: Boolean = true,
        range: GlucoseRange? = GlucoseRange.IN_RANGE,
        old: Boolean = false,
        loopAge: Long? = 2,
        notDelivering: Boolean = false,
        bolus: Boolean = false,
        bg: Double? = 130.0,
        delta: Double? = 0.0,
        trend: TrendArrow? = TrendArrow.FLAT,
        bgAge: Long? = 1,
        mode: RM.Mode? = RM.Mode.CLOSED_LOOP,
        quality: BgQuality = BgQuality.OK
    ) = ForecastRule.Input(setting, prediction, range, old, loopAge, notDelivering, bolus, bg, delta, trend, bgAge, mode, quality)

    @Test
    fun `shown in calm with a prediction and the setting on`() {
        assertThat(ForecastRule.show(input())).isTrue()
        assertThat(ForecastRule.show(input(range = GlucoseRange.ABOVE, bg = 200.0))).isTrue()
        assertThat(ForecastRule.show(input(range = GlucoseRange.HIGH, bg = 280.0, loopAge = 5))).isTrue()
    }

    @Test
    fun `row 1 - the setting is off`() {
        assertThat(ForecastRule.hiddenBecause(input(setting = false))).isEqualTo(Hidden.SETTING_OFF)
        // the setting wins over everything else
        assertThat(ForecastRule.hiddenBecause(input(setting = false, range = GlucoseRange.URGENT_LOW))).isEqualTo(Hidden.SETTING_OFF)
    }

    @Test
    fun `rows 2 and 3 - URGENT LOW and LOW, also a stale low`() {
        assertThat(ForecastRule.hiddenBecause(input(range = GlucoseRange.URGENT_LOW, bg = 50.0))).isEqualTo(Hidden.URGENT_LOW)
        assertThat(ForecastRule.hiddenBecause(input(range = GlucoseRange.LOW, bg = 65.0))).isEqualTo(Hidden.LOW)
        assertThat(ForecastRule.hiddenBecause(input(range = GlucoseRange.LOW, bg = 65.0, old = true))).isEqualTo(Hidden.LOW)
    }

    @Test
    fun `row 4 - below 100 and falling by the delta or the arrow`() {
        assertThat(ForecastRule.hiddenBecause(input(bg = 95.0, delta = -2.0))).isEqualTo(Hidden.FALLING_NEAR_LOW)
        assertThat(ForecastRule.hiddenBecause(input(bg = 95.0, delta = 0.0, trend = TrendArrow.FORTY_FIVE_DOWN))).isEqualTo(Hidden.FALLING_NEAR_LOW)
        assertThat(ForecastRule.hiddenBecause(input(bg = 95.0, delta = -1.9))).isNull()
        assertThat(ForecastRule.hiddenBecause(input(bg = 100.0, delta = -5.0))).isNull()
    }

    @Test
    fun `row 5 - AAPS flags the readings`() {
        assertThat(ForecastRule.hiddenBecause(input(quality = BgQuality.FLAT))).isEqualTo(Hidden.BG_QUALITY)
        assertThat(ForecastRule.hiddenBecause(input(quality = BgQuality.DOUBLED))).isEqualTo(Hidden.BG_QUALITY)
    }

    @Test
    fun `row 6 - glucose 6 min old or older, or none`() {
        assertThat(ForecastRule.hiddenBecause(input(bgAge = 5))).isNull()
        assertThat(ForecastRule.hiddenBecause(input(bgAge = 6))).isEqualTo(Hidden.GLUCOSE_OLD)
        assertThat(ForecastRule.hiddenBecause(input(old = true))).isEqualTo(Hidden.GLUCOSE_OLD)
        assertThat(ForecastRule.hiddenBecause(input(range = null, bg = null, bgAge = null))).isEqualTo(Hidden.GLUCOSE_OLD)
    }

    @Test
    fun `rows 7 and 8 - no loop run, or the run 6 min old or older`() {
        assertThat(ForecastRule.hiddenBecause(input(loopAge = null))).isEqualTo(Hidden.LOOP_UNKNOWN)
        assertThat(ForecastRule.hiddenBecause(input(loopAge = 5))).isNull()
        assertThat(ForecastRule.hiddenBecause(input(loopAge = 6))).isEqualTo(Hidden.LOOP_LATE)
    }

    @Test
    fun `row 9 - a pause, a clock-change pause, a disconnected pump, a super bolus`() {
        listOf(RM.Mode.SUSPENDED_BY_USER, RM.Mode.SUSPENDED_BY_DST, RM.Mode.DISCONNECTED_PUMP, RM.Mode.SUPER_BOLUS).forEach {
            assertThat(ForecastRule.hiddenBecause(input(mode = it))).isEqualTo(Hidden.MODE)
        }
        assertThat(ForecastRule.hiddenBecause(input(mode = RM.Mode.OPEN_LOOP))).isNull()
    }

    @Test
    fun `rows 10 to 12 - not delivering, a bolus running, no prediction`() {
        assertThat(ForecastRule.hiddenBecause(input(notDelivering = true))).isEqualTo(Hidden.NOT_DELIVERING)
        assertThat(ForecastRule.hiddenBecause(input(bolus = true))).isEqualTo(Hidden.BOLUS_RUNNING)
        assertThat(ForecastRule.hiddenBecause(input(prediction = false))).isEqualTo(Hidden.NO_PREDICTION)
    }

    @Test
    fun `first match wins in the table order`() {
        assertThat(ForecastRule.hiddenBecause(input(range = GlucoseRange.LOW, bg = 65.0, quality = BgQuality.FLAT, loopAge = null))).isEqualTo(Hidden.LOW)
        assertThat(ForecastRule.hiddenBecause(input(quality = BgQuality.FLAT, bgAge = 8))).isEqualTo(Hidden.BG_QUALITY)
        assertThat(ForecastRule.hiddenBecause(input(loopAge = 9, mode = RM.Mode.SUSPENDED_BY_USER))).isEqualTo(Hidden.LOOP_LATE)
    }
}
