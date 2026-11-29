package app.aaps.kusi.calmhome.ui

import app.aaps.core.data.configuration.Constants
import app.aaps.kusi.calmhome.model.CurveModel
import app.aaps.kusi.calmhome.model.CurveRange
import app.aaps.kusi.calmhome.model.LineBand
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * Rule F1 of the ship renders (beta MF8, panel C S4 / SF9): a screen never contradicts itself. The facts' last bolus is
 * the newest drop on the curve, the stored carbs are the newest circle, and the 12 h / 24 h night lows stay red
 * (beta MF4: no downsampling hides a short dip below 3,9).
 */
class ShipFixturesConsistencyTest {

    private val minute = 60_000L

    @Test
    fun `F1 - the last bolus in the facts is the newest drop on the curve`() {
        listOf(Locale.ENGLISH, Locale.GERMAN).forEach { l ->
            ShipFixtures.screens(l).filter { it.range == CurveRange.H3 && !it.curve.bolusRunning }.forEach { s ->
                val last = s.input.lastBolus ?: return@forEach
                if (s.input.now - last.at > 3 * 60 * minute) return@forEach
                val newest = s.curve.boluses.filter { it.t <= s.curve.now }.maxByOrNull { it.t }
                assertWithMessage("${s.name}: last bolus ${last.amount} U at ${(s.input.now - last.at) / minute} min, newest drop $newest")
                    .that(newest != null && kotlin.math.abs(newest.t - last.at) <= minute && kotlin.math.abs(newest.amount - last.amount) < 0.005)
                    .isTrue()
            }
        }
    }

    @Test
    fun `F1 - the stored carbs are the newest circle on the curve`() {
        ShipFixtures.screens(Locale.ENGLISH).filter { it.range == CurveRange.H3 }.forEach { s ->
            val carbs = s.input.lastCarbs ?: return@forEach
            if (s.input.now - carbs.at > 3 * 60 * minute) return@forEach
            val newest = s.curve.carbs.filter { it.t <= s.curve.now + minute }.maxByOrNull { it.t }
            assertWithMessage("${s.name}: stored carbs ${carbs.grams} g, newest circle $newest")
                .that(newest != null && kotlin.math.abs(newest.t - carbs.at) <= minute && kotlin.math.abs(newest.amount - carbs.grams) < 0.5)
                .isTrue()
        }
    }

    @Test
    fun `F1 - active carbs on the screen come with a carbs circle on the curve`() {
        ShipFixtures.screens(Locale.ENGLISH).filter { it.range == CurveRange.H3 && it.sheet == CalmSheet.NONE }.forEach { s ->
            val cob = s.input.cob ?: return@forEach
            if (cob < 1.0) return@forEach
            assertWithMessage("${s.name}: ${cob} g active carbs without a carbs circle").that(s.curve.carbs).isNotEmpty()
        }
    }

    @Test
    fun `MF4 - the 12 h and 24 h night lows keep a red piece`() {
        listOf("10_curve_12h_night" to CurveRange.H12, "10b_curve_24h" to CurveRange.H24).forEach { (name, range) ->
            val s = ShipFixtures.screens(Locale.ENGLISH).first { it.name == name }
            assertThat(s.range).isEqualTo(range)
            val anchor = CurveModel.anchor(s.curve.now, s.curve.readings.maxOfOrNull { it.t })
            val from = CurveModel.window(anchor, s.curve.forecastSetting, range).first
            val inWindow = s.curve.readings.filter { it.t in from..anchor }
            val lowest = inWindow.minOf { it.mgdl } / Constants.MMOLL_TO_MGDL
            assertWithMessage("$name: lowest reading $lowest mmol/L").that(lowest).isLessThan(3.6)
            val lowPieces = CurveModel.segments(inWindow).flatMap { CurveModel.splitByBand(it) }.filter { it.first == LineBand.LOW }
            assertWithMessage("$name: a red piece below 3,9").that(lowPieces).isNotEmpty()
            // a short dip: at least 8 min below 3,9, so the red piece is wide enough to see on the long view
            val minutesLow = inWindow.count { it.mgdl < CurveModel.BAND_LOW_MGDL }
            assertWithMessage("$name: $minutesLow min below 3,9").that(minutesLow).isAtLeast(8)
        }
    }
}
