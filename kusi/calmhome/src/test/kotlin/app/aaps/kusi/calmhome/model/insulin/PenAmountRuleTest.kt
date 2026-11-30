package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.insulin.PenAmountRule.Result
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** Owner decision Q3: a pen dose above max bolus is allowed with an amber line and a second hold; above the hard limit it is refused */
class PenAmountRuleTest {

    @Test
    fun `empty and invalid`() {
        assertThat(PenAmountRule.check(null, 6.0, 17.0)).isEqualTo(Result.Empty)
        assertThat(PenAmountRule.check(0.0, 6.0, 17.0)).isEqualTo(Result.Invalid)
        assertThat(PenAmountRule.check(Double.NaN, 6.0, 17.0)).isEqualTo(Result.Invalid)
    }

    @Test
    fun `up to max bolus is plain, above needs two holds, above the hard limit is refused`() {
        assertThat(PenAmountRule.check(6.0, 6.0, 17.0)).isEqualTo(Result.Ok)
        assertThat(PenAmountRule.check(6.05, 6.0, 17.0)).isEqualTo(Result.AboveMax(6.0))
        assertThat(PenAmountRule.check(17.0, 6.0, 17.0)).isEqualTo(Result.AboveMax(6.0))
        assertThat(PenAmountRule.check(17.05, 6.0, 17.0)).isEqualTo(Result.AboveHardLimit(17.0))
        assertThat(PenAmountRule.requiredHolds(Result.Ok)).isEqualTo(1)
        assertThat(PenAmountRule.requiredHolds(Result.AboveMax(6.0))).isEqualTo(2)
    }

    @Test
    fun `without a max bolus the hard limit is the max`() {
        assertThat(PenAmountRule.effectiveMax(0.0, 17.0)).isEqualTo(17.0)
        assertThat(PenAmountRule.check(10.0, 0.0, 17.0)).isEqualTo(Result.Ok)
    }
}
