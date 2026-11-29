package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.kusi.widget.WidgetLogic.BasalState
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * Redesign 29 Nov 2026 ("The calm mode needs to be calm"): what the home screen leaves out while all is well, and that
 * every abnormal state keeps its words (DESIGN_AND_PLAN §7). Pure: the mapper's decisions are not changed, only where a
 * line is drawn.
 */
class CalmQuietTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private val calm = CalmInput(
        now = now, aps = true, bgMgdl = 128.0, bgTimestamp = now - min, trend = TrendArrow.FLAT, deltaMgdl = 1.0,
        mode = RM.Mode.CLOSED_LOOP, lastLoopRun = now - min, target = "5,5"
    )

    private fun place(i: CalmInput) = CalmQuiet.linePlace(CalmStateMapper.map(i))

    @Test
    fun `in range there is no word, every other word stays`() {
        assertThat(CalmQuiet.word(Meta(StateWord.IN_RANGE, 1.0, 1L, null))).isNull()
        StateWord.entries.filter { it != StateWord.IN_RANGE }.forEach { w ->
            assertThat(CalmQuiet.word(Meta(w, null, 1L, null))).isEqualTo(w)
        }
        // the mapper still decides IN_RANGE (TalkBack says it); only the screen leaves it out
        val s = CalmStateMapper.map(calm)
        assertThat(s.meta.word).isEqualTo(StateWord.IN_RANGE)
        assertThat(CalmQuiet.word(s.meta)).isNull()
    }

    @Test
    fun `URGENT LOW's pill is inside its block, so the line under the number leaves it out (D-SPEC R2-2 #9)`() {
        val s = CalmStateMapper.map(calm.copy(bgMgdl = 50.0, trend = TrendArrow.SINGLE_DOWN))
        assertThat(s.hero.kind).isEqualTo(HeroKind.URGENT_BLOCK)
        assertThat(s.meta.word).isEqualTo(StateWord.URGENT_LOW)
        assertThat(CalmQuiet.word(s.meta, s.hero)).isNull()
        // without the block (the word on its own, e.g. a sheet's strip) it stays
        assertThat(CalmQuiet.word(s.meta)).isEqualTo(StateWord.URGENT_LOW)
        // LOW keeps its outlined pill under its tile
        val low = CalmStateMapper.map(calm.copy(bgMgdl = 65.0, trend = TrendArrow.FORTY_FIVE_DOWN))
        assertThat(CalmQuiet.word(low.meta, low.hero)).isEqualTo(StateWord.LOW)
    }

    @Test
    fun `FROZEN keeps its one age at any age (re-panel 1603, safety review minor 2)`() {
        (0L..11L).forEach { m -> assertThat(CalmQuiet.age(Meta(StateWord.FROZEN, null, m, null))).isEqualTo(m) }
        val s = CalmStateMapper.map(calm.copy(bgQuality = BgQuality.FLAT, deltaMgdl = 0.0, bgTimestamp = now - 2 * min))
        assertThat(s.meta.word).isEqualTo(StateWord.FROZEN)
        assertThat(CalmQuiet.age(s.meta)).isEqualTo(2L)
    }

    @Test
    fun `the reading's age shows from 6 min, never before`() {
        (0L..5L).forEach { assertThat(CalmQuiet.age(Meta(null, null, it, null))).isNull() }
        listOf(6L, 8L, 11L).forEach { assertThat(CalmQuiet.age(Meta(null, null, it, null))).isEqualTo(it) }
        // stale and no data have no fresh age (they say "last reading 14:12")
        assertThat(CalmQuiet.age(Meta(StateWord.NO_DATA, null, null, now - 20 * min))).isNull()
        // through the mapper
        assertThat(CalmQuiet.age(CalmStateMapper.map(calm.copy(bgTimestamp = now - 5 * min)).meta)).isNull()
        assertThat(CalmQuiet.age(CalmStateMapper.map(calm.copy(bgTimestamp = now - 8 * min)).meta)).isEqualTo(8L)
    }

    @Test
    fun `normal operation - the loop's basal lines are not on the home screen`() {
        listOf(BasalState.High(1.4, 140), BasalState.Zero(18), BasalState.Smb(0.3, 2), BasalState.Quiet(0.5, 60, lower = true)).forEach { b ->
            val s = CalmStateMapper.map(calm.copy(basal = b))
            assertThat(CalmQuiet.isBasalLine(s.loopLine)).isTrue()
            assertThat(CalmQuiet.calm(s)).isTrue()
            assertThat(CalmQuiet.linePlace(s)).isEqualTo(CalmQuiet.LinePlace.NONE)
        }
        assertThat(place(calm)).isEqualTo(CalmQuiet.LinePlace.NONE)
        // above range is still calm (D S2: the word under the number, no loop line)
        assertThat(place(calm.copy(bgMgdl = 200.0, basal = BasalState.High(1.4, 140)))).isEqualTo(CalmQuiet.LinePlace.NONE)
    }

    @Test
    fun `a low keeps what the pump delivers now, as the context row's foot line`() {
        val s = CalmStateMapper.map(calm.copy(bgMgdl = 65.0, trend = TrendArrow.FORTY_FIVE_DOWN, carbsReq = 15, basal = BasalState.Zero(18)))
        assertThat(s.context).isInstanceOf(ContextRow.Low::class.java)
        assertThat(s.loopLine).isInstanceOf(LoopLine.StoppedBasal::class.java)
        assertThat(CalmQuiet.calm(s)).isFalse()
        assertThat(CalmQuiet.linePlace(s)).isEqualTo(CalmQuiet.LinePlace.IN_ROW)
    }

    @Test
    fun `old glucose keeps what the pump delivers now in its row`() {
        val s = CalmStateMapper.map(
            calm.copy(bgTimestamp = now - 20 * min, lastLoopRun = now - 20 * min, tempBasal = TempBasalNow(0.6, now + 10 * min))
        )
        assertThat(s.context).isNotNull()
        assertThat(CalmQuiet.rowCarriesFoot(s.context)).isTrue()
        assertThat(CalmQuiet.linePlace(s)).isAnyOf(CalmQuiet.LinePlace.IN_ROW, CalmQuiet.LinePlace.NONE)
        if (s.loopLine != null) assertThat(CalmQuiet.linePlace(s)).isEqualTo(CalmQuiet.LinePlace.IN_ROW)
    }

    @Test
    fun `open loop, LGS and loop off keep their line under the number`() {
        listOf(RM.Mode.OPEN_LOOP, RM.Mode.CLOSED_LOOP_LGS).forEach { m ->
            val s = CalmStateMapper.map(calm.copy(mode = m))
            assertThat(s.loopLine).isNotNull()
            assertThat(CalmQuiet.linePlace(s)).isEqualTo(CalmQuiet.LinePlace.UNDER_HERO)
        }
    }

    @Test
    fun `no basal line while no insulin flows, a fault row carries the other lines`() {
        val base = CalmStateMapper.map(calm)
        val fault = base.copy(context = ContextRow.PodFault, loopLine = LoopLine.AddingInsulin(1.4, null, null), noInsulinFlowing = true)
        assertThat(CalmQuiet.linePlace(fault)).isEqualTo(CalmQuiet.LinePlace.NONE)
        // the same basal line in a fault row while insulin does flow: in the row
        assertThat(CalmQuiet.linePlace(fault.copy(noInsulinFlowing = false))).isEqualTo(CalmQuiet.LinePlace.IN_ROW)
        // a banner without a row: not calm, the line under the number
        val banner = base.copy(
            loopLine = LoopLine.StoppedBasal(now - 10 * min, false),
            banner = UrgentBanner(BannerKind.OTHER, NotificationId.LOOP_NOT_RUNNING, "text", now, 0)
        )
        assertThat(CalmQuiet.linePlace(banner)).isEqualTo(CalmQuiet.LinePlace.UNDER_HERO)
    }

    @Test
    fun `safety review minor 1 - no "Pump - temp basal" foot line while no insulin flows (pod fault before the mode switch)`() {
        val base = CalmStateMapper.map(calm)
        val pumpNow = LoopLine.PumpNow(TempBasalNow(0.6, now + 10 * min), waitsForGlucose = true)
        // old glucose during the fault window: the PodFault row must not say the pump runs a temp basal
        val fault = base.copy(context = ContextRow.PodFault, loopLine = pumpNow, noInsulinFlowing = true)
        assertThat(CalmQuiet.linePlace(fault)).isEqualTo(CalmQuiet.LinePlace.NONE)
        // the same line while insulin flows (no glucose, the loop waits): the row's foot line, §7
        assertThat(CalmQuiet.linePlace(fault.copy(context = ContextRow.NoGlucose(20), noInsulinFlowing = false))).isEqualTo(CalmQuiet.LinePlace.IN_ROW)
    }

    @Test
    fun `rows that are not abnormal carry no foot line and keep the screen calm`() {
        listOf(ContextRow.BolusRunning(0.4, 1.0, 40), ContextRow.EatReminder, ContextRow.InRange24h(87)).forEach { row ->
            assertThat(CalmQuiet.rowCarriesFoot(row)).isFalse()
            val s = CalmStateMapper.map(calm).copy(context = row, loopLine = LoopLine.AddingInsulin(1.4, null, null))
            assertThat(CalmQuiet.calm(s)).isTrue()
            assertThat(CalmQuiet.linePlace(s)).isEqualTo(CalmQuiet.LinePlace.NONE)
        }
        // a mode behind a running bolus stays visible, under the number
        val paused = CalmStateMapper.map(calm).copy(context = ContextRow.BolusRunning(0.4, 1.0, 40), loopLine = LoopLine.Mode(ContextRow.Paused(now + 30 * min)))
        assertThat(CalmQuiet.linePlace(paused)).isEqualTo(CalmQuiet.LinePlace.UNDER_HERO)
        assertThat(CalmQuiet.linePlace(CalmStateMapper.map(calm).copy(loopLine = null))).isEqualTo(CalmQuiet.LinePlace.NONE)
    }
}
