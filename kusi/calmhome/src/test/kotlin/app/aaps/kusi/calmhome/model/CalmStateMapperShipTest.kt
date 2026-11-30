package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TTPreset
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.aps.APSResult
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.widget.WidgetLogic.BasalState
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The mapper's ship-round rules: BG quality (C05), the profile line (C06), locked presets in a low (C07), the stale
 * high (C26), the carbs trace (Loop adoption 6), the Loop status sheet (Loop adoption 2), "working" (Loop adoption 9)
 * and "In range 24 h" (C37). Display only.
 */
class CalmStateMapperShipTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private val calm = CalmInput(
        now = now, aps = true, bgMgdl = 128.0, bgTimestamp = now - min, trend = TrendArrow.FLAT, deltaMgdl = 1.0,
        mode = RM.Mode.CLOSED_LOOP, lastLoopRun = now - min, target = "5,5"
    )

    // ---------------------------------------------------------------- C05

    @Test
    fun `C05 - a FLAT or DOUBLED reading is never In range, its arrow is grey, the row names it`() {
        listOf(BgQuality.FLAT, BgQuality.DOUBLED).forEach { q ->
            val s = CalmStateMapper.map(calm.copy(bgQuality = q))
            assertThat(s.meta.word).isNotEqualTo(StateWord.IN_RANGE)
            assertThat(s.hero.arrowGrey).isTrue()
            assertThat(s.context).isEqualTo(ContextRow.BgQualityRow(q))
            assertThat(s.context!!.tone).isEqualTo(Tone.RED)
        }
        // DOUBLED keeps its look of the ship round: no word, the value as it is
        val doubled = CalmStateMapper.map(calm.copy(bgQuality = BgQuality.DOUBLED))
        assertThat(doubled.meta.word).isNull()
        assertThat(doubled.hero.frozen).isFalse()
    }

    @Test
    fun `re-panel 1603 SF1 - a frozen value never looks fresh - grey number, FROZEN word, no arrow, no delta`() {
        listOf(128.0, 200.0, 270.0).forEach { bg ->
            val s = CalmStateMapper.map(calm.copy(bgMgdl = bg, bgQuality = BgQuality.FLAT, flatLoop = FlatLoop.HOLDS))
            assertThat(s.hero.frozen).isTrue()
            assertThat(s.hero.kind).isEqualTo(HeroKind.NUMBER)
            assertThat(s.hero.arrow).isNull()
            assertThat(s.hero.arrowGrey).isTrue()
            assertThat(s.meta.word).isEqualTo(StateWord.FROZEN)
            assertThat(s.meta.deltaMgdl).isNull()
            // the reading did arrive a minute ago: the age stays, one age only
            assertThat(s.meta.ageMinutes).isEqualTo(1L)
            assertThat(s.context).isEqualTo(ContextRow.BgQualityRow(BgQuality.FLAT, FlatLoop.HOLDS))
            assertThat(s.insulin).isEqualTo(InsulinAvailability.DialogsOnly(DialogsOnlyReason.BG_FROZEN))
            assertThat(s.showForecast).isFalse()
        }
    }

    @Test
    fun `re-panel 1603 SF1 - what the loop does on flat readings comes from the APS type only`() {
        assertThat(FlatLoop.of(aps = true, APSResult.Algorithm.AUTO_ISF)).isEqualTo(FlatLoop.HOLDS)
        assertThat(FlatLoop.of(aps = true, APSResult.Algorithm.SMB)).isEqualTo(FlatLoop.HOLDS)
        assertThat(FlatLoop.of(aps = true, APSResult.Algorithm.AMA)).isEqualTo(FlatLoop.ACTS)
        assertThat(FlatLoop.of(aps = true, APSResult.Algorithm.UNKNOWN)).isNull()
        assertThat(FlatLoop.of(aps = true, null)).isNull()
        // a client phone: the loop runs on the main phone, so nothing is said about it
        assertThat(FlatLoop.of(aps = false, APSResult.Algorithm.AUTO_ISF)).isNull()
    }

    @Test
    fun `re-panel 1603 SF1 - a frozen low keeps its LOW tile and word, an old value is stale, not frozen`() {
        val low = CalmStateMapper.map(calm.copy(bgMgdl = 65.0, bgQuality = BgQuality.FLAT))
        assertThat(low.hero.frozen).isFalse()
        assertThat(low.hero.kind).isEqualTo(HeroKind.LOW_TILE)
        val old = CalmStateMapper.map(calm.copy(bgTimestamp = now - 20 * min, bgQuality = BgQuality.FLAT))
        assertThat(old.hero.frozen).isFalse()
        assertThat(old.hero.kind).isEqualTo(HeroKind.STALE)
    }

    @Test
    fun `re-panel 1603 SF2 - pump not reached - the banner says what the pod runs, no row and no loop line repeat it`() {
        val note = Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "Pump unreachable", now - 4 * min)
        val tb = TempBasalNow(1.4, now + 14 * min)
        val s = CalmStateMapper.map(calm.copy(notes = listOf(note), tempBasal = tb, basal = BasalState.High(1.4, 165)))
        assertThat(s.banner!!.kind).isEqualTo(BannerKind.PUMP_UNREACHABLE)
        assertThat(s.banner!!.pumpRuns).isEqualTo(PumpRuns(tb))
        // said once (QA of 1605): no "Pod not reached since 14:28" row under the banner; Open pod = the red Pod segment
        assertThat(s.context).isNull()
        assertThat(s.capsule.pod!!.problem).isEqualTo(PodProblem.NOT_REACHED)
        assertThat(s.rowStates).contains(SafetyState.ROW_PUMP_NOT_REACHED)
        // "Loop is adding insulin" would read as if the loop could still change it
        assertThat(s.loopLine).isNull()
        assertThat(s.insulin).isEqualTo(InsulinAvailability.DialogsOnly(DialogsOnlyReason.PUMP_NOT_REACHED))
        // no temp basal: "Pod: normal basal", said, never left out
        assertThat(CalmStateMapper.map(calm.copy(notes = listOf(note))).banner!!.pumpRuns).isEqualTo(PumpRuns(null))
    }

    @Test
    fun `re-panel 1603 SF2 - a newer URGENT note takes the banner - the row says what the pod runs and the loop line goes`() {
        val unreachable = Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "Pump unreachable", now - 4 * min)
        val newer = Note(NotificationId.BG_READINGS_MISSED, NotificationLevel.URGENT, "Missed readings", now - min)
        val tb = TempBasalNow(1.4, now + 14 * min)
        val s = CalmStateMapper.map(calm.copy(notes = listOf(unreachable, newer), tempBasal = tb, basal = BasalState.High(1.4, 165)))
        assertThat(s.banner!!.kind).isEqualTo(BannerKind.NO_READINGS)
        assertThat(s.banner!!.pumpRuns).isNull()
        assertThat(s.context).isEqualTo(ContextRow.PumpNotReached(now - 4 * min, PumpRuns(tb)))
        assertThat(s.loopLine).isNull()
        // without the pump note the basal line is back, unchanged
        assertThat(CalmStateMapper.map(calm.copy(tempBasal = tb, basal = BasalState.High(1.4, 165))).loopLine)
            .isInstanceOf(LoopLine.AddingInsulin::class.java)
    }

    // ---------------------------------------------------------------- said once (QA of pair 1605)

    private fun urgent(id: NotificationId, agoMin: Long) = Note(id, NotificationLevel.URGENT, id.name, now - agoMin * min)

    @Test
    fun `said once - S14 - LOW under the Pod not reached banner keeps its row with the carbs AAPS asks for`() {
        val tb = TempBasalNow(0.0, now + 14 * min)
        val s = CalmStateMapper.map(
            calm.copy(bgMgdl = 65.0, carbsReq = 15, notes = listOf(urgent(NotificationId.PUMP_UNREACHABLE, 4)), tempBasal = tb, basal = BasalState.Zero(14, false))
        )
        assertThat(s.banner!!.kind).isEqualTo(BannerKind.PUMP_UNREACHABLE)
        assertThat(s.banner!!.pumpRuns).isEqualTo(PumpRuns(tb))
        assertThat(s.context).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 15))
        // the zero temp is said once, in the banner: no "Loop holds basal at 0 U/h" line
        assertThat(s.loopLine).isNull()
        assertThat(s.capsule.pod!!.problem).isEqualTo(PodProblem.NOT_REACHED)
        assertThat(s.rowStates).containsAtLeast(SafetyState.ROW_PUMP_NOT_REACHED, SafetyState.ROW_LOW, SafetyState.ROW_CARBS)
        // owner, 30 Nov 2026: no LOW lock; the pod not reached keeps "AAPS dialogs only"
        assertThat(s.insulin).isEqualTo(InsulinAvailability.DialogsOnly(DialogsOnlyReason.PUMP_NOT_REACHED))
    }

    @Test
    fun `said once - under the Loop not running banner the loop row gives way, what the pump delivers stays as the loop line`() {
        val tb = TempBasalNow(1.4, now + 14 * min)
        val stalled = calm.copy(lastLoopRun = now - 16 * min, tempBasal = tb, notes = listOf(urgent(NotificationId.LOOP_NOT_RUNNING, 1)))
        // with a LOW the LOW row gets the slot, the pump line is its foot (§7)
        CalmStateMapper.map(stalled.copy(bgMgdl = 65.0, carbsReq = 15)).let {
            assertThat(it.banner!!.kind).isEqualTo(BannerKind.LOOP_NOT_RUNNING)
            assertThat(it.context).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 15))
            assertThat(it.loopLine).isEqualTo(LoopLine.PumpNow(tb))
            assertThat(CalmQuiet.linePlace(it)).isEqualTo(CalmQuiet.LinePlace.IN_ROW)
            assertThat(it.rowStates).contains(SafetyState.ROW_LOOP_NOT_RUNNING)
        }
        // nothing else: no row, the pump line under the number
        CalmStateMapper.map(stalled).let {
            assertThat(it.context).isNull()
            assertThat(it.loopLine).isEqualTo(LoopLine.PumpNow(tb))
            assertThat(CalmQuiet.linePlace(it)).isEqualTo(CalmQuiet.LinePlace.UNDER_HERO)
        }
        // an older Pod not reached takes the slot and says what the pod runs: the pump line does not repeat it
        CalmStateMapper.map(stalled.copy(notes = stalled.notes + urgent(NotificationId.PUMP_UNREACHABLE, 6))).let {
            assertThat(it.context).isEqualTo(ContextRow.PumpNotReached(now - 6 * min, PumpRuns(tb)))
            assertThat(it.loopLine).isNull()
        }
        // without the banner (an IMPORTANT note, or none) the row is back
        assertThat(CalmStateMapper.map(stalled.copy(notes = emptyList())).context).isEqualTo(ContextRow.LoopNotRunning(tb, 16))
    }

    @Test
    fun `said once - under the Pod not reached banner a stalled loop keeps its row without what the pod runs`() {
        val tb = TempBasalNow(1.4, now + 14 * min)
        val s = CalmStateMapper.map(
            calm.copy(lastLoopRun = now - 16 * min, tempBasal = tb, notes = listOf(urgent(NotificationId.LOOP_NOT_RUNNING, 6), urgent(NotificationId.PUMP_UNREACHABLE, 1)))
        )
        assertThat(s.banner!!.kind).isEqualTo(BannerKind.PUMP_UNREACHABLE)
        assertThat(s.context).isEqualTo(ContextRow.LoopNotRunning(tb, 16, pumpInBanner = true))
        assertThat(s.loopLine).isNull()
    }

    @Test
    fun `said once - under the missed-readings banner No glucose keeps its age and verb, the pump line stays`() {
        val tb = TempBasalNow(0.6, now + 10 * min)
        val s = CalmStateMapper.map(calm.copy(bgTimestamp = now - 20 * min, tempBasal = tb, notes = listOf(urgent(NotificationId.BG_READINGS_MISSED, 2))))
        assertThat(s.banner!!.kind).isEqualTo(BannerKind.NO_READINGS)
        assertThat(s.context).isEqualTo(ContextRow.NoGlucose(20, loopInBanner = true))
        assertThat(s.loopLine).isEqualTo(LoopLine.PumpNow(tb, waitsForGlucose = true))
        assertThat(CalmQuiet.linePlace(s)).isEqualTo(CalmQuiet.LinePlace.IN_ROW)
    }

    @Test
    fun `said once - pod and sensor both lost - what the pod runs is said once, whichever alarm holds the banner`() {
        val tb = TempBasalNow(1.4, now + 14 * min)
        val lost = calm.copy(bgTimestamp = now - 20 * min, tempBasal = tb)
        // the pod alarm is newer: the banner says what the pod runs, the row says no glucose and that the loop waits
        CalmStateMapper.map(lost.copy(notes = listOf(urgent(NotificationId.BG_READINGS_MISSED, 6), urgent(NotificationId.PUMP_UNREACHABLE, 1)))).let {
            assertThat(it.banner!!.kind).isEqualTo(BannerKind.PUMP_UNREACHABLE)
            assertThat(it.context).isEqualTo(ContextRow.NoGlucose(20, loopInBanner = false))
            assertThat(it.loopLine).isNull()
        }
        // the sensor alarm is newer: the banner says the loop does not act on old data, the row what the pod runs
        CalmStateMapper.map(lost.copy(notes = listOf(urgent(NotificationId.PUMP_UNREACHABLE, 6), urgent(NotificationId.BG_READINGS_MISSED, 1)))).let {
            assertThat(it.banner!!.kind).isEqualTo(BannerKind.NO_READINGS)
            assertThat(it.context).isEqualTo(ContextRow.PumpNotReached(now - 6 * min, PumpRuns(tb)))
            assertThat(it.loopLine).isNull()
        }
        // a stale low keeps its row and the pump line (the only place that says the loop waits)
        CalmStateMapper.map(lost.copy(bgMgdl = 65.0, notes = listOf(urgent(NotificationId.PUMP_UNREACHABLE, 1)))).let {
            assertThat(it.context).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 0, stale = true))
            assertThat(it.loopLine).isEqualTo(LoopLine.PumpNow(tb, waitsForGlucose = true))
        }
    }

    @Test
    fun `said once - the pod fault banner keeps its pod row (the next step, C23)`() {
        val s = CalmStateMapper.map(calm.copy(notes = listOf(urgent(NotificationId.OMNIPOD_POD_FAULT, 1))))
        assertThat(s.banner!!.kind).isEqualTo(BannerKind.POD_FAULT)
        assertThat(s.context).isEqualTo(ContextRow.PodFault)
    }

    @Test
    fun `C05 - LOW wins over the quality row, the LOW word stays`() {
        val s = CalmStateMapper.map(calm.copy(bgMgdl = 65.0, bgQuality = BgQuality.FLAT))
        assertThat(s.meta.word).isEqualTo(StateWord.LOW)
        assertThat(s.context).isInstanceOf(ContextRow.Low::class.java)
    }

    @Test
    fun `C05 - an old reading shows No glucose, the quality flag only counts for a fresh value`() {
        val s = CalmStateMapper.map(calm.copy(bgTimestamp = now - 20 * min, bgQuality = BgQuality.DOUBLED))
        assertThat(s.context).isInstanceOf(ContextRow.NoGlucose::class.java)
        assertThat(s.meta.word).isEqualTo(StateWord.NO_DATA)
    }

    @Test
    fun `C05 - with the readings OK the calm screen keeps In range and a coloured arrow`() {
        val s = CalmStateMapper.map(calm)
        assertThat(s.meta.word).isEqualTo(StateWord.IN_RANGE)
        assertThat(s.hero.arrowGrey).isFalse()
        assertThat(s.context).isNull()
    }

    // ---------------------------------------------------------------- C06

    @Test
    fun `C06 - the profile line is AAPS's own name while the profile is modified, blank is none`() {
        assertThat(CalmStateMapper.map(calm.copy(profileText = "Default (130%) · 1 h 20 min")).facts.profileText).isEqualTo("Default (130%) · 1 h 20 min")
        assertThat(CalmStateMapper.map(calm.copy(profileText = " ")).facts.profileText).isNull()
        assertThat(CalmStateMapper.map(calm).facts.profileText).isNull()
    }

    // ---------------------------------------------------------------- C07

    private val presets = listOf(
        TTPreset(id = "eat", name = "Eating soon", reason = TT.Reason.EATING_SOON, targetValue = 90.0, duration = 45 * min),
        TTPreset(id = "act", name = "Activity", reason = TT.Reason.ACTIVITY, targetValue = 140.0, duration = 90 * min),
        TTPreset(id = "hypo", name = "Hypo", reason = TT.Reason.HYPOGLYCEMIA, targetValue = 120.0, duration = 60 * min)
    )

    @Test
    fun `C07 - in a LOW a preset that lowers the target is locked, the others stay open`() {
        val low = CalmStateMapper.map(calm.copy(bgMgdl = 65.0, ttPresets = presets, profileTargetMgdl = 100.0)).target.presets
        assertThat(low.single { it.id == "eat" }.locked).isTrue()
        assertThat(low.single { it.id == "act" }.locked).isFalse()
        assertThat(low.single { it.id == "hypo" }.locked).isFalse()
        // in range nothing is locked
        assertThat(CalmStateMapper.map(calm.copy(ttPresets = presets, profileTargetMgdl = 100.0)).target.presets.none { it.locked }).isTrue()
        // a stale low keeps the lock (last LOW)
        val staleLow = CalmStateMapper.map(calm.copy(bgMgdl = 65.0, bgTimestamp = now - 20 * min, ttPresets = presets, profileTargetMgdl = 100.0))
        assertThat(staleLow.target.presets.single { it.id == "eat" }.locked).isTrue()
    }

    // ---------------------------------------------------------------- C26

    @Test
    fun `C26 - a stale reading of 250 or more says last HIGH, a stale low last LOW, else no data`() {
        assertThat(CalmStateMapper.map(calm.copy(bgMgdl = 274.0, bgTimestamp = now - 20 * min)).meta.word).isEqualTo(StateWord.LAST_HIGH)
        assertThat(CalmStateMapper.map(calm.copy(bgMgdl = 250.0, bgTimestamp = now - 20 * min)).meta.word).isEqualTo(StateWord.LAST_HIGH)
        assertThat(CalmStateMapper.map(calm.copy(bgMgdl = 249.0, bgTimestamp = now - 20 * min)).meta.word).isEqualTo(StateWord.NO_DATA)
        assertThat(CalmStateMapper.map(calm.copy(bgMgdl = 60.0, bgTimestamp = now - 20 * min)).meta.word).isEqualTo(StateWord.LAST_LOW)
        val stale = CalmStateMapper.map(calm.copy(bgMgdl = 274.0, bgTimestamp = now - 20 * min))
        assertThat(stale.hero.kind).isEqualTo(HeroKind.STALE)
        assertThat(stale.meta.lastReadingAt).isEqualTo(now - 20 * min)
    }

    // ---------------------------------------------------------------- Loop adoption 6

    @Test
    fun `Loop adoption 6 - the stored carbs show for 15 min, not after, not in the future`() {
        assertThat(CalmStateMapper.map(calm.copy(lastCarbs = CarbsRecord(45.0, now - 3 * min))).facts.carbsTrace).isEqualTo(CarbsRecord(45.0, now - 3 * min))
        assertThat(CalmStateMapper.map(calm.copy(lastCarbs = CarbsRecord(45.0, now - 15 * min))).facts.carbsTrace).isNull()
        assertThat(CalmStateMapper.map(calm.copy(lastCarbs = CarbsRecord(45.0, now + 5 * min))).facts.carbsTrace).isNull()
        assertThat(CalmStateMapper.map(calm.copy(lastCarbs = CarbsRecord(0.0, now - min))).facts.carbsTrace).isNull()
    }

    // ---------------------------------------------------------------- Loop adoption 2

    @Test
    fun `Loop adoption 2 - the status title follows the same loop result as row 1`() {
        fun title(i: CalmInput) = CalmStateMapper.map(i).loopStatus!!.title
        assertThat(title(calm)).isEqualTo(LoopStatusTitle.RUNNING)
        assertThat(title(calm.copy(lastLoopRun = now - 7 * min))).isEqualTo(LoopStatusTitle.LATE)
        assertThat(title(calm.copy(lastLoopRun = now - 16 * min))).isEqualTo(LoopStatusTitle.NOT_RUN)
        assertThat(title(calm.copy(lastLoopRun = null))).isEqualTo(LoopStatusTitle.WAITING)
        assertThat(title(calm.copy(mode = RM.Mode.SUSPENDED_BY_USER, modeEndsAt = now + 60 * min))).isEqualTo(LoopStatusTitle.PAUSED)
        assertThat(title(calm.copy(mode = RM.Mode.OPEN_LOOP))).isEqualTo(LoopStatusTitle.OPEN)
        assertThat(title(calm.copy(mode = RM.Mode.CLOSED_LOOP_LGS))).isEqualTo(LoopStatusTitle.LGS)
        assertThat(title(calm.copy(mode = RM.Mode.DISCONNECTED_PUMP, modeEndsAt = now + 30 * min))).isEqualTo(LoopStatusTitle.DISCONNECTED)
        assertThat(title(calm.copy(aps = false))).isEqualTo(LoopStatusTitle.NO_APS)
        val fault = calm.copy(notes = listOf(Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, "fault", now - min)))
        assertThat(title(fault)).isEqualTo(LoopStatusTitle.STOPPED)
    }

    @Test
    fun `Loop adoption 2 - a known cause - no glucose since its time, or the pump not reached`() {
        val noBg = CalmStateMapper.map(calm.copy(bgTimestamp = now - 20 * min, lastLoopRun = now - 16 * min)).loopStatus!!
        assertThat(noBg.cause).isEqualTo(LoopCause.NoGlucose(now - 20 * min))
        val unreachable = calm.copy(notes = listOf(Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "x", now - min)))
        assertThat(CalmStateMapper.map(unreachable).loopStatus!!.cause).isInstanceOf(LoopCause.PumpNotReached::class.java)
        assertThat(CalmStateMapper.map(calm).loopStatus!!.cause).isNull()
        // the end of the pause only while the mode is a row
        val paused = CalmStateMapper.map(calm.copy(mode = RM.Mode.SUSPENDED_BY_USER, modeEndsAt = now + 60 * min)).loopStatus!!
        assertThat(paused.until).isEqualTo(now + 60 * min)
        assertThat(paused.lastRun).isEqualTo(now - min)
    }

    // ---------------------------------------------------------------- Loop adoption 9, 7

    @Test
    fun `Loop adoption 9 - the capsule works only while the queue runs a pump command on a master`() {
        assertThat(CalmStateMapper.map(calm.copy(queueWorking = true)).capsule.working).isTrue()
        assertThat(CalmStateMapper.map(calm).capsule.working).isFalse()
        assertThat(CalmStateMapper.map(calm.copy(queueWorking = true, aps = false)).capsule.working).isFalse()
    }

    @Test
    fun `Loop adoption 7 - open loop and LGS draw the ring open at the top`() {
        assertThat(CalmStateMapper.map(calm.copy(mode = RM.Mode.OPEN_LOOP)).capsule.loop.glyph).isEqualTo(LoopGlyph.OPEN_RING)
        assertThat(CalmStateMapper.map(calm.copy(mode = RM.Mode.CLOSED_LOOP_LGS)).capsule.loop.glyph).isEqualTo(LoopGlyph.OPEN_RING)
        assertThat(CalmStateMapper.map(calm).capsule.loop.glyph).isEqualTo(LoopGlyph.RING)
    }

    // ---------------------------------------------------------------- C37

    @Test
    fun `C37 - In range 24 h only with the setting on and a known figure, and only in an otherwise empty slot`() {
        assertThat(CalmStateMapper.map(calm.copy(tirSetting = true, tir24h = 87)).context).isEqualTo(ContextRow.InRange24h(87))
        assertThat(CalmStateMapper.map(calm.copy(tirSetting = false, tir24h = 87)).context).isNull()
        assertThat(CalmStateMapper.map(calm.copy(tirSetting = true, tir24h = null)).context).isNull()
        assertThat(CalmStateMapper.map(calm.copy(tirSetting = true, tir24h = 87, eatReminder = true)).context).isEqualTo(ContextRow.EatReminder)
    }

    // ---------------------------------------------------------------- C19

    @Test
    fun `C19 - the delta is AAPS's number, fresh only`() {
        assertThat(CalmStateMapper.map(calm.copy(deltaMgdl = -3.6)).meta.deltaMgdl).isEqualTo(-3.6)
        assertThat(CalmStateMapper.map(calm.copy(deltaMgdl = -3.6, bgTimestamp = now - 20 * min)).meta.deltaMgdl).isNull()
    }
}
