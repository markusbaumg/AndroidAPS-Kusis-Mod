package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.data.model.TT
import app.aaps.core.interfaces.bolus.BatchAction
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** ENGINEERING_PLAN §7.8: the same batch the stock insulin dialog builds; a pump bolus is never record-only, a pen record always */
class CalmBatchActionsTest {

    private val now = 1_800_000_000_000L

    @Test
    fun `pump - floored to the step, record only false, no insulin choice`() {
        val a = CalmBatchActions.pump(1.27, 0.05, null, now)
        assertThat(a).hasSize(1)
        val b = a[0] as BatchAction.Bolus
        assertThat(b.insulin).isWithin(1e-9).of(1.25)
        assertThat(b.recordOnly).isFalse()
        assertThat(b.carbs).isEqualTo(0)
        assertThat(b.timestamp).isEqualTo(now)
        assertThat(b.iCfg).isNull()
    }

    @Test
    fun `pump - the eating soon target only when picked, first`() {
        val a = CalmBatchActions.pump(1.0, 0.05, CalmBatchActions.EatingSoon(90.0, 45), now)
        assertThat(a).hasSize(2)
        val tt = a[0] as BatchAction.TempTarget
        assertThat(tt.reason).isEqualTo(TT.Reason.EATING_SOON.text)
        assertThat(a[1]).isInstanceOf(BatchAction.Bolus::class.java)
    }

    @Test
    fun `pump - nothing when the floored amount is 0`() {
        assertThat(CalmBatchActions.pump(0.04, 0.05, null, now)).isEmpty()
        assertThat(CalmBatchActions.pump(0.04, 0.05, CalmBatchActions.EatingSoon(90.0, 45), now)).isEmpty()
    }

    @Test
    fun `pen - record only, as typed, at the chosen time`() {
        val a = CalmBatchActions.pen(4.27, now - 30 * 60_000L, null)
        val b = a.single() as BatchAction.Bolus
        assertThat(b.recordOnly).isTrue()
        assertThat(b.insulin).isEqualTo(4.27)
        assertThat(b.timestamp).isEqualTo(now - 30 * 60_000L)
        assertThat(CalmBatchActions.pen(0.0, now, null)).isEmpty()
    }
}
