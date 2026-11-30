package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TrendArrow
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * Facts compact (FINAL_SPEC §11 mapper): the IOB split and the profile target after a TT are display only, mapped as
 * the host reads them (null leaves their lines out); the COB token from 5 g; the carbs trace stays in the facts (the
 * card shows it); none of it changes a loop input or the lock.
 */
class FactsMapperTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private val calm = CalmInput(
        now = now, aps = true, bgMgdl = 128.0, bgTimestamp = now - min, trend = TrendArrow.FLAT, mode = RM.Mode.CLOSED_LOOP,
        lastLoopRun = now - min, iob = 1.25, mmol = true, profileTargetMgdl = 99.0
    )

    private fun facts(i: CalmInput) = CalmStateMapper.map(i).facts

    @Test
    fun `the IOB split is mapped as the host reads it, null leaves it out`() {
        val f = facts(calm.copy(iobBolus = 0.9, iobBasal = 0.35))
        assertThat(f.iobBolus).isEqualTo(0.9)
        assertThat(f.iobBasal).isEqualTo(0.35)
        assertThat(facts(calm).iobBolus).isNull()
        assertThat(facts(calm).iobBasal).isNull()
    }

    @Test
    fun `the COB token from 5 g`() {
        assertThat(facts(calm.copy(cob = 4.9)).cob).isNull()
        assertThat(facts(calm.copy(cob = 5.0)).cob).isEqualTo(5.0)
        assertThat(facts(calm.copy(cob = 38.0)).cob).isEqualTo(38.0)
    }

    @Test
    fun `then the profile target only while a TT runs`() {
        assertThat(facts(calm).thenTarget).isNull()
        val tt = TtNow(1, now - 10 * min, 60 * min, 140.0, 140.0, TT.Reason.ACTIVITY)
        assertThat(facts(calm.copy(tt = tt, targetActive = true)).thenTarget).isAnyOf("5,5", "5.5")
        // no profile target known: no line
        assertThat(facts(calm.copy(tt = tt, targetActive = true, profileTargetMgdl = null)).thenTarget).isNull()
    }

    @Test
    fun `the carbs trace stays in the facts for the card, 15 min`() {
        val carbs = CarbsRecord(45.0, now - 3 * min)
        assertThat(facts(calm.copy(lastCarbs = carbs)).carbsTrace).isNotNull()
        assertThat(facts(calm.copy(lastCarbs = carbs.copy(at = now - 16 * min))).carbsTrace).isNull()
    }

    @Test
    fun `the split changes neither the lock nor the light`() {
        val a = CalmStateMapper.map(calm)
        val b = CalmStateMapper.map(calm.copy(iobBolus = 0.9, iobBasal = 0.35))
        assertThat(b.insulin).isEqualTo(a.insulin)
        assertThat(CalmLight.of(b)).isEqualTo(CalmLight.of(a))
        assertThat(b.copy(facts = a.facts)).isEqualTo(a)
    }
}
