package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.data.ui.ConfirmationLine
import app.aaps.core.data.ui.ConfirmationRole
import app.aaps.kusi.calmhome.model.insulin.ConfirmFrame.Kind
import app.aaps.kusi.calmhome.model.insulin.ConfirmFrame.Result
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * FINAL_SPEC S6 "Frame follows the action": the frame comes from `Prepared.recordOnly`, never from the screen; the big
 * number equals the master's BOLUS line; a record-only can never become a pump bolus.
 */
class ConfirmFrameTest {

    private fun bolus(t: String) = ConfirmationLine(ConfirmationRole.BOLUS, t)
    private val carbs = ConfirmationLine(ConfirmationRole.CARBS, "Carbs: 45 g")
    private val warn = ConfirmationLine(ConfirmationRole.WARNING, "Bolus will be recorded only (not delivered by pump)")

    @Test
    fun `line number in every locale`() {
        assertThat(ConfirmFrame.lineNumber("Bolus: 4.00 U")).isEqualTo(4.0)
        assertThat(ConfirmFrame.lineNumber("Bolus: 4,05 IE (80 %)")).isEqualTo(4.05)
        assertThat(ConfirmFrame.lineNumber("Bolus")).isNull()
    }

    @Test
    fun `lines agree only with exactly one equal BOLUS line`() {
        assertThat(ConfirmFrame.linesAgree(listOf(bolus("Bolus: 4,00 IE"), carbs), 4.0)).isTrue()
        assertThat(ConfirmFrame.linesAgree(listOf(bolus("Bolus: 4,05 IE")), 4.0)).isFalse()
        assertThat(ConfirmFrame.linesAgree(listOf(bolus("Bolus: 4,00 IE"), bolus("Bolus: 4,00 IE")), 4.0)).isFalse()
        assertThat(ConfirmFrame.linesAgree(listOf(carbs), 4.0)).isFalse()
        assertThat(ConfirmFrame.linesAgree(listOf(carbs), 0.0)).isTrue()
        assertThat(ConfirmFrame.linesAgree(listOf(bolus("Bolus: 0,00 IE")), 0.0)).isFalse()
        // an older master states no offer: nothing to compare, the BOLUS line is drawn large
        assertThat(ConfirmFrame.linesAgree(listOf(bolus("Bolus: 4,00 IE")), null)).isTrue()
    }

    @Test
    fun `the BOLUS line may differ by its two-decimal rounding only, never by a pump step`() {
        // a 0,025 step: 1,025 is written "1.03" (or "1.02"), the same dose
        assertThat(ConfirmFrame.linesAgree(listOf(bolus("Bolus: 1.03 U")), 1.025)).isTrue()
        assertThat(ConfirmFrame.linesAgree(listOf(bolus("Bolus: 1,02 IE")), 1.025)).isTrue()
        // one step of 0,025 or 0,05 off: refused
        assertThat(ConfirmFrame.linesAgree(listOf(bolus("Bolus: 1.05 U")), 1.025)).isFalse()
        assertThat(ConfirmFrame.linesAgree(listOf(bolus("Bolus: 0.45 U")), 0.5)).isFalse()
    }

    @Test
    fun `the limit card names the max bolus only for a cut to it`() {
        assertThat(ConfirmFrame.cutToMaxBolus(6.0, 6.0, 0.05)).isTrue()
        // a max bolus that is not a multiple of the step: the pump floors it
        assertThat(ConfirmFrame.cutToMaxBolus(5.95, 5.98, 0.05)).isTrue()
        // a cut below it (IOB, TDD, the hard limit): "your limits"
        assertThat(ConfirmFrame.cutToMaxBolus(5.95, 6.0, 0.05)).isFalse()
        assertThat(ConfirmFrame.cutToMaxBolus(3.0, 6.0, 0.05)).isFalse()
        assertThat(ConfirmFrame.cutToMaxBolus(null, 6.0, 0.05)).isFalse()
    }

    @Test
    fun `pump - a record only result is refused, never shown as a hold`() {
        assertThat(ConfirmFrame.check(Kind.PUMP, true, 4.0, 4.0, 0, listOf(bolus("Bolus: 4.00 U"), warn))).isEqualTo(Result.CannotDeliver)
    }

    @Test
    fun `pump - plain, limited, carbs only, older master`() {
        assertThat(ConfirmFrame.check(Kind.PUMP, false, 4.0, 4.0, 45, listOf(bolus("Bolus: 4.00 U"), carbs)))
            .isEqualTo(Result.Pump(carbsOnly = false, bigFromLine = false, limited = false))
        assertThat(ConfirmFrame.check(Kind.PUMP, false, 6.0, 6.25, 0, listOf(bolus("Bolus: 6.00 U"))))
            .isEqualTo(Result.Pump(carbsOnly = false, bigFromLine = false, limited = true))
        assertThat(ConfirmFrame.check(Kind.PUMP, false, 0.0, 0.0, 4, listOf(carbs)))
            .isEqualTo(Result.Pump(carbsOnly = true, bigFromLine = false, limited = false))
        assertThat(ConfirmFrame.check(Kind.PUMP, null, null, null, null, listOf(bolus("Bolus: 4.00 U"))))
            .isEqualTo(Result.Pump(carbsOnly = false, bigFromLine = true, limited = false))
        assertThat(ConfirmFrame.check(Kind.PUMP, false, 4.0, 4.0, 0, listOf(bolus("Bolus: 3.95 U")))).isEqualTo(Result.LinesDiffer)
    }

    @Test
    fun `pen - only a record of the typed amount`() {
        val lines = listOf(bolus("Bolus: 4.00 U"), warn)
        assertThat(ConfirmFrame.check(Kind.PEN, true, 4.0, 4.0, 0, lines, penTyped = 4.0, hardLimit = 17.0, penMax = 6.0)).isEqualTo(Result.Pen(1))
        // not record only (or an older master that does not say): mismatch, never a pump bolus from the pen screen
        assertThat(ConfirmFrame.check(Kind.PEN, false, 4.0, 4.0, 0, lines, penTyped = 4.0, hardLimit = 17.0, penMax = 6.0)).isEqualTo(Result.Mismatch)
        assertThat(ConfirmFrame.check(Kind.PEN, null, 4.0, 4.0, 0, lines, penTyped = 4.0, hardLimit = 17.0, penMax = 6.0)).isEqualTo(Result.Mismatch)
        // another amount than typed
        assertThat(ConfirmFrame.check(Kind.PEN, true, 3.0, 3.0, 0, listOf(bolus("Bolus: 3.00 U")), penTyped = 4.0, hardLimit = 17.0, penMax = 6.0))
            .isEqualTo(Result.Mismatch)
    }

    @Test
    fun `pen - above max needs two holds, above the hard limit is refused`() {
        assertThat(ConfirmFrame.check(Kind.PEN, true, 8.0, 8.0, 0, listOf(bolus("Bolus: 8.00 U")), penTyped = 8.0, hardLimit = 17.0, penMax = 6.0))
            .isEqualTo(Result.Pen(2))
        assertThat(ConfirmFrame.check(Kind.PEN, true, 18.0, 18.0, 0, listOf(bolus("Bolus: 18.00 U")), penTyped = 18.0, hardLimit = 17.0, penMax = 6.0))
            .isEqualTo(Result.PenAboveHard(17.0))
    }
}
