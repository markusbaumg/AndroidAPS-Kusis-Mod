package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.confirmcore.KusiConfirmWarning
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** FINAL_SPEC S6: the confirm's warning chips are the watch's own (one source for codes and thresholds), display only */
class ConfirmChipsTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun codes(
        offered: Double = 2.0,
        requested: Double? = 2.0,
        bg: Double? = 140.0,
        bgAgeMin: Long = 2,
        delta: Double? = 1.0,
        lastBolusMin: Long? = 40,
        max: Double = 6.0,
        intent: FlowIntent = FlowIntent.Quick(offered)
    ): List<String> {
        val p = ActionProgress.Prepared(id = 3, offeredInsulin = offered, requestedInsulin = requested, offeredCarbs = 0)
        val i = ConfirmChips.inputs(
            p, intent, bg, bg?.let { now - bgAgeMin * min }, delta, mmol = true, iob = 1.0,
            lastBolus = lastBolusMin?.let { LastBolus(1.5, now - it * min) }, maxBolus = max, now = now
        )
        return ConfirmChips.warnings(i).map { it.code }
    }

    @Test
    fun `a calm case shows no chip`() {
        assertThat(codes()).isEmpty()
    }

    @Test
    fun `low, falling, recent bolus, near max, limited - the watch's codes`() {
        assertThat(codes(bg = 65.0)).contains(KusiConfirmWarning.W_BG_LOW)
        assertThat(codes(delta = -6.0)).contains(KusiConfirmWarning.W_BG_FALLING)
        assertThat(codes(lastBolusMin = 10)).contains(KusiConfirmWarning.W_RECENT_BOLUS)
        assertThat(codes(offered = 5.0, requested = 5.0)).contains(KusiConfirmWarning.W_NEAR_MAX_BOLUS)
        assertThat(codes(offered = 6.0, requested = 7.2)).contains(KusiConfirmWarning.W_CONSTRAINT)
    }

    @Test
    fun `without glucose - the no glucose chip, never a stale value`() {
        assertThat(codes(bg = null, intent = FlowIntent.Wizard(GlucoseSource.NONE, 2.0, 20))).containsExactly(KusiConfirmWarning.W_NO_BG)
    }

    @Test
    fun `danger first`() {
        assertThat(codes(bg = 65.0, lastBolusMin = 5).first()).isEqualTo(KusiConfirmWarning.W_BG_LOW)
    }

    @Test
    fun `carbs only - no insulin, no insulin chips`() {
        assertThat(codes(offered = 0.0, requested = 0.0, bg = 65.0, lastBolusMin = 5)).isEmpty()
    }
}
