package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.widget.LockWidgetLogic
import app.aaps.kusi.widget.WidgetLogic
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The mapping from AAPS state to what Calm home shows. Thresholds only from WidgetLogic / LockWidgetLogic, compared in
 * mg/dL; stale 12 / no data 30 min; loop 6 / 15 min; the safety states of §7 are never hidden.
 */
class CalmStateMapperTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun input(
        bg: Double? = 128.0,
        bgAge: Long = 1,
        trend: TrendArrow? = TrendArrow.FLAT,
        mode: RM.Mode? = RM.Mode.CLOSED_LOOP,
        loopAge: Long? = 1,
        notes: List<Note> = emptyList(),
        bolus: RunningBolus? = null,
        carbsReq: Int = 0,
        cob: Double? = null,
        pumpSuspended: Boolean = false,
        mmol: Boolean = true,
        prediction: Boolean = true,
        eat: Boolean = false
    ) = CalmInput(
        now = now,
        aps = true,
        mmol = mmol,
        bgMgdl = bg,
        bgTimestamp = bg?.let { now - bgAge * min },
        trend = trend,
        deltaMgdl = 1.8,
        mode = mode,
        pumpSuspended = pumpSuspended,
        lastLoopRun = loopAge?.let { now - it * min },
        carbsReq = carbsReq,
        cob = cob,
        bolus = bolus,
        notes = notes,
        eatReminder = eat,
        target = "5.5",
        hasPrediction = prediction,
        forecastSetting = true
    )

    @Test
    fun `calm in range`() {
        val s = CalmStateMapper.map(input())
        assertThat(s.hero.kind).isEqualTo(HeroKind.NUMBER)
        assertThat(s.hero.range).isEqualTo(GlucoseRange.IN_RANGE)
        assertThat(s.hero.arrow).isEqualTo(TrendArrow.FLAT)
        assertThat(s.hero.arrowGrey).isFalse()
        assertThat(s.meta.word).isEqualTo(StateWord.IN_RANGE)
        assertThat(s.meta.deltaMgdl).isEqualTo(1.8)
        assertThat(s.meta.ageMinutes).isEqualTo(1)
        assertThat(s.capsule.loop).isEqualTo(LoopSegment(LoopGlyph.RING, 1, null, Tone.OK))
        assertThat(s.context).isNull()
        assertThat(s.loopLine).isNull()
        assertThat(s.banner).isNull()
        assertThat(s.showForecast).isTrue()
        assertThat(s.noInsulinFlowing).isFalse()
    }

    @Test
    fun `range thresholds are the widget thresholds in mg per dL`() {
        assertThat(CalmStateMapper.range(WidgetLogic.LOW_MGDL - 0.01, TrendArrow.FLAT)).isEqualTo(GlucoseRange.LOW)
        assertThat(CalmStateMapper.range(WidgetLogic.LOW_MGDL, TrendArrow.FLAT)).isEqualTo(GlucoseRange.IN_RANGE)
        assertThat(CalmStateMapper.range(WidgetLogic.TIR_HIGH_MGDL, TrendArrow.FLAT)).isEqualTo(GlucoseRange.IN_RANGE)
        assertThat(CalmStateMapper.range(WidgetLogic.TIR_HIGH_MGDL + 0.01, TrendArrow.FLAT)).isEqualTo(GlucoseRange.ABOVE)
        assertThat(CalmStateMapper.range(249.9, TrendArrow.FLAT)).isEqualTo(GlucoseRange.ABOVE)
        assertThat(CalmStateMapper.range(CalmStateMapper.HIGH_MGDL, TrendArrow.FLAT)).isEqualTo(GlucoseRange.HIGH)
        // URGENT LOW: below 54, or below LOW while falling fast (LockWidgetLogic.urgent)
        assertThat(CalmStateMapper.range(53.9, TrendArrow.FLAT)).isEqualTo(GlucoseRange.URGENT_LOW)
        assertThat(CalmStateMapper.range(60.0, TrendArrow.DOUBLE_DOWN)).isEqualTo(GlucoseRange.URGENT_LOW)
        assertThat(CalmStateMapper.range(60.0, TrendArrow.SINGLE_DOWN)).isEqualTo(GlucoseRange.LOW)
        assertThat(LockWidgetLogic.urgent(60.0, TrendArrow.DOUBLE_DOWN)).isTrue()
    }

    @Test
    fun `the unit only changes the display, never the range`() {
        listOf(true, false).forEach { mmol ->
            assertThat(CalmStateMapper.map(input(bg = 65.0, mmol = mmol)).hero.range).isEqualTo(GlucoseRange.LOW)
            assertThat(CalmStateMapper.map(input(bg = 200.0, mmol = mmol)).hero.range).isEqualTo(GlucoseRange.ABOVE)
        }
    }

    @Test
    fun `above range and HIGH words`() {
        assertThat(CalmStateMapper.map(input(bg = 200.0)).meta.word).isEqualTo(StateWord.ABOVE_RANGE)
        assertThat(CalmStateMapper.map(input(bg = 280.0)).meta.word).isEqualTo(StateWord.HIGH)
    }

    @Test
    fun `LOW is a tile, URGENT LOW a block, both with their row and no forecast`() {
        CalmStateMapper.map(input(bg = 65.0, carbsReq = 15)).let {
            assertThat(it.hero.kind).isEqualTo(HeroKind.LOW_TILE)
            assertThat(it.meta.word).isEqualTo(StateWord.LOW)
            assertThat(it.context).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 15))
            assertThat(it.showForecast).isFalse()
        }
        CalmStateMapper.map(input(bg = 50.0, trend = TrendArrow.SINGLE_DOWN)).let {
            assertThat(it.hero.kind).isEqualTo(HeroKind.URGENT_BLOCK)
            assertThat(it.meta.word).isEqualTo(StateWord.URGENT_LOW)
            assertThat(it.context).isEqualTo(ContextRow.Low(urgent = true, carbsReq = 0))
            assertThat(it.context!!.tone).isEqualTo(Tone.URGENT)
            assertThat(it.showForecast).isFalse()
        }
    }

    @Test
    fun `glucose is stale from 12 minutes and no data from 30`() {
        assertThat(CalmStateMapper.map(input(bgAge = 11)).hero.kind).isEqualTo(HeroKind.NUMBER)
        CalmStateMapper.map(input(bgAge = 12)).let {
            assertThat(it.hero.kind).isEqualTo(HeroKind.STALE)
            assertThat(it.hero.arrow).isNull()
            assertThat(it.meta.word).isEqualTo(StateWord.NO_DATA)
            assertThat(it.meta.deltaMgdl).isNull()
            assertThat(it.meta.lastReadingAt).isEqualTo(now - 12 * min)
            assertThat(it.context).isEqualTo(ContextRow.NoGlucose(12))
            assertThat(it.showForecast).isFalse()
            // one age: the capsule shows the loop age, the row the glucose age; the loop line says what the pump does
            assertThat(it.capsule.loop.glyph).isEqualTo(LoopGlyph.DASHED_RING)
            assertThat(it.loopLine).isInstanceOf(LoopLine.PumpNow::class.java)
        }
        assertThat(CalmStateMapper.map(input(bgAge = 30)).hero.kind).isEqualTo(HeroKind.NO_DATA)
        assertThat(CalmStateMapper.map(input(bg = null)).hero.kind).isEqualTo(HeroKind.NO_DATA)
        assertThat(CalmStateMapper.map(input(bg = null)).context).isEqualTo(ContextRow.NoGlucose(null))
    }

    @Test
    fun `a stale low keeps last LOW`() {
        CalmStateMapper.map(input(bg = 60.0, bgAge = 20)).let {
            assertThat(it.hero.kind).isEqualTo(HeroKind.STALE)
            assertThat(it.meta.word).isEqualTo(StateWord.LAST_LOW)
            assertThat(it.context).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 0, stale = true))
            assertThat(it.showForecast).isFalse()
        }
    }

    @Test
    fun `dosing review R9-2 - a stale reading under 54 stays last LOW, and its row cannot be swiped away`() {
        CalmStateMapper.map(input(bg = 50.0, bgAge = 20)).let {
            // the hero and the row word stay as before: last LOW (its trend is old), never the urgent block
            assertThat(it.hero.kind).isEqualTo(HeroKind.STALE)
            assertThat(it.meta.word).isEqualTo(StateWord.LAST_LOW)
            assertThat(it.context).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 0, stale = true, lastUrgent = true))
            assertThat(it.context!!.tone).isEqualTo(Tone.RED)
            assertThat(RowDismiss.kindOf(it.context)).isNull()
        }
        // 54 itself is LOW: a stale 54 keeps its swipe; a fresh 50 is URGENT LOW by its range
        assertThat(CalmStateMapper.map(input(bg = 54.0, bgAge = 20)).context).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 0, stale = true))
        assertThat(CalmStateMapper.lastUrgent(53.9, fresh = false)).isTrue()
        assertThat(CalmStateMapper.lastUrgent(54.0, fresh = false)).isFalse()
        assertThat(CalmStateMapper.lastUrgent(50.0, fresh = true)).isFalse()
        assertThat(CalmStateMapper.lastUrgent(null, fresh = false)).isFalse()
    }

    @Test
    fun `loop age 6 and 15 minutes, and the not-running row`() {
        assertThat(CalmStateMapper.map(input(loopAge = 5)).capsule.loop.tone).isEqualTo(Tone.OK)
        assertThat(CalmStateMapper.map(input(loopAge = 6)).capsule.loop.tone).isEqualTo(Tone.AMBER)
        CalmStateMapper.map(input(loopAge = 16)).let {
            assertThat(it.capsule.loop.tone).isEqualTo(Tone.RED)
            assertThat(it.capsule.loop.glyph).isEqualTo(LoopGlyph.BROKEN_RING)
            assertThat(it.context).isInstanceOf(ContextRow.LoopNotRunning::class.java)
            assertThat(it.loopLine).isNull() // de-duplicated: the row says it
            assertThat(it.showForecast).isFalse()
        }
        // after a restart: unknown, no forecast
        CalmStateMapper.map(input(loopAge = null)).let {
            assertThat(it.capsule.loop.word).isEqualTo(LoopWord.UNKNOWN)
            assertThat(it.showForecast).isFalse()
        }
    }

    @Test
    fun `a stalled loop that lost the row to a bolus is still stated in the loop line`() {
        val s = CalmStateMapper.map(input(loopAge = 16, bolus = RunningBolus(1.0, 0.3, 30, smb = false)))
        assertThat(s.context).isInstanceOf(ContextRow.BolusRunning::class.java)
        assertThat(s.loopLine).isInstanceOf(LoopLine.PumpNow::class.java)
    }

    @Test
    fun `a user pause is the row, or the loop line when a higher row takes the slot`() {
        CalmStateMapper.map(input(mode = RM.Mode.SUSPENDED_BY_USER)).let {
            assertThat(it.context).isInstanceOf(ContextRow.Paused::class.java)
            assertThat(it.loopLine).isNull()
            assertThat(it.capsule.loop.word).isEqualTo(LoopWord.PAUSED)
            assertThat(it.noInsulinFlowing).isFalse()
        }
        CalmStateMapper.map(input(mode = RM.Mode.SUSPENDED_BY_USER, bg = 65.0)).let {
            assertThat(it.context).isInstanceOf(ContextRow.Low::class.java)
            assertThat(it.loopLine).isInstanceOf(LoopLine.Mode::class.java)
        }
    }

    @Test
    fun `a pod fault stops the loop segment, greys the arrow and drops the In range word`() {
        val fault = Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, "Occlusion at 14:27.", now - 5 * min)
        val s = CalmStateMapper.map(input(notes = listOf(fault)))
        assertThat(s.capsule.loop).isEqualTo(LoopSegment(LoopGlyph.STOP, null, LoopWord.STOPPED, Tone.RED))
        assertThat(s.capsule.pod?.fault).isTrue()
        assertThat(s.banner?.kind).isEqualTo(BannerKind.POD_FAULT)
        assertThat(s.banner?.text).isEqualTo("Occlusion at 14:27.")
        assertThat(s.context).isEqualTo(ContextRow.PodFault)
        assertThat(s.noInsulinFlowing).isTrue()
        assertThat(s.hero.arrowGrey).isTrue()
        assertThat(s.meta.word).isNull()
        assertThat(s.showForecast).isFalse()
    }

    @Test
    fun `a suspended pod is not a pod fault - Pod suspended, nothing flows`() {
        // review of steps 1–5: a "Suspend delivery" (Dash isSuspended, mode SUSPENDED_BY_PUMP) is not "Change the pod"
        listOf(input(pumpSuspended = true), input(mode = RM.Mode.SUSPENDED_BY_PUMP), input(pumpSuspended = true, mode = RM.Mode.SUSPENDED_BY_PUMP)).forEach { i ->
            assertThat(CalmStateMapper.podFault(i)).isFalse()
            assertThat(CalmStateMapper.podSuspended(i)).isTrue()
            val s = CalmStateMapper.map(i)
            assertThat(s.capsule.loop.word).isEqualTo(LoopWord.STOPPED)
            assertThat(s.capsule.pod?.fault).isFalse()
            assertThat(s.capsule.pod?.suspended).isTrue()
            assertThat(s.context).isEqualTo(ContextRow.PodSuspended)
            assertThat(s.banner).isNull()
            assertThat(s.noInsulinFlowing).isTrue()
            assertThat(s.insulin).isEqualTo(InsulinAvailability.Locked(InsulinLock.POD_SUSPENDED))
            assertThat(s.target.availability).isEqualTo(TargetAvailability.Locked(TargetLock.POD_SUSPENDED))
        }
    }

    @Test
    fun `a pod fault note wins over a suspension - the pod must be changed`() {
        val fault = Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, "Occlusion at 14:27.", now - 5 * min)
        val i = input(notes = listOf(fault), pumpSuspended = true, mode = RM.Mode.SUSPENDED_BY_PUMP)
        assertThat(CalmStateMapper.podFault(i)).isTrue()
        assertThat(CalmStateMapper.podSuspended(i)).isFalse()
        val s = CalmStateMapper.map(i)
        assertThat(s.capsule.pod?.fault).isTrue()
        assertThat(s.capsule.pod?.suspended).isFalse()
        assertThat(s.context).isEqualTo(ContextRow.PodFault)
        assertThat(s.insulin).isEqualTo(InsulinAvailability.Locked(InsulinLock.POD_FAULT))
        assertThat(s.target.availability).isEqualTo(TargetAvailability.Locked(TargetLock.POD_FAULT))
    }

    @Test
    fun `the banner is the newest URGENT notification with the count of the others`() {
        val notes = listOf(
            Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "Pump unreachable", now - 10 * min),
            Note(NotificationId.BG_READINGS_MISSED, NotificationLevel.URGENT, "Missed BG readings", now - 2 * min),
            Note(NotificationId.LOOP_NOT_RUNNING, NotificationLevel.NORMAL, "info", now)
        )
        val s = CalmStateMapper.map(input(notes = notes))
        assertThat(s.banner?.kind).isEqualTo(BannerKind.NO_READINGS)
        assertThat(s.banner?.more).isEqualTo(1)
        assertThat(s.notesCount).isEqualTo(3)
        assertThat(s.notesImportant).isTrue()
        // pump not reached takes the row (rank 2)
        assertThat(s.context).isInstanceOf(ContextRow.PumpNotReached::class.java)
    }

    @Test
    fun `normal notifications are only the quiet chip`() {
        val s = CalmStateMapper.map(input(notes = listOf(Note(NotificationId.LOOP_NOT_RUNNING, NotificationLevel.NORMAL, "x", now))))
        assertThat(s.banner).isNull()
        assertThat(s.notesCount).isEqualTo(1)
        assertThat(s.notesImportant).isFalse()
    }

    @Test
    fun `an SMB does not take the row but hides the forecast, a manual bolus takes the row`() {
        CalmStateMapper.map(input(bolus = RunningBolus(0.4, 0.1, 25, smb = true))).let {
            assertThat(it.context).isNull()
            assertThat(it.showForecast).isFalse()
            assertThat(it.facts.bolusRunningTotal).isNull()
        }
        CalmStateMapper.map(input(bolus = RunningBolus(1.0, 0.45, 45, smb = false))).let {
            assertThat(it.context).isEqualTo(ContextRow.BolusRunning(0.45, 1.0, 45))
            assertThat(it.facts.bolusRunningTotal).isEqualTo(1.0)
        }
    }

    @Test
    fun `active carbs are shown from 5 g`() {
        assertThat(CalmStateMapper.map(input(cob = 4.9)).facts.cob).isNull()
        assertThat(CalmStateMapper.map(input(cob = 5.0)).facts.cob).isEqualTo(5.0)
    }

    @Test
    fun `carbs required, eat reminder and the forecast setting`() {
        assertThat(CalmStateMapper.map(input(carbsReq = 20)).context).isEqualTo(ContextRow.CarbsRequired(20))
        assertThat(CalmStateMapper.map(input(eat = true)).context).isEqualTo(ContextRow.EatReminder)
        assertThat(CalmStateMapper.map(input(prediction = false)).showForecast).isFalse()
        assertThat(CalmStateMapper.map(input().copy(forecastSetting = false)).showForecast).isFalse()
    }

    @Test
    fun `viewing only is passed through`() {
        assertThat(CalmStateMapper.map(input().copy(viewingOnly = true)).viewingOnly).isTrue()
    }

    /**
     * KUSI: calm wizard (build 1615, dosing review R11-8): the facts that only ever withhold a start value of the calm
     * sheet, read from what the mapper already has (synthetic values)
     */
    @Test
    fun `build 1615 - the start values' withhold-only facts`() {
        val quiet = CalmStateMapper.map(input()).flow
        assertThat(quiet.lastCarbsAt).isNull()
        assertThat(quiet.carbsPending).isFalse()
        assertThat(quiet.lastLowAt).isNull()
        assertThat(quiet.zeroTemp).isFalse()
        assertThat(quiet.ttAboveProfile).isFalse()
        assertThat(quiet.profileModified).isFalse()

        // carbs: the newest valid entry; one more than 1 min in the future is pending, not "last"
        val carbs = CalmStateMapper.map(input().copy(lastCarbs = CarbsRecord(20.0, now - 30 * min), carbsEntries = setOf(now - 30 * min, now + 45 * min))).flow
        assertThat(carbs.lastCarbsAt).isEqualTo(now - 30 * min)
        assertThat(carbs.carbsPending).isTrue()
        assertThat(CalmStateMapper.map(input().copy(lastCarbs = CarbsRecord(0.0, now - 30 * min))).flow.lastCarbsAt).isNull()
        assertThat(CalmStateMapper.map(input().copy(carbsEntries = setOf(now + 30_000L))).flow.carbsPending).isFalse()

        // a low reading in the host's 3 h
        assertThat(CalmStateMapper.map(input().copy(lastLowAt = now - 50 * min)).flow.lastLowAt).isEqualTo(now - 50 * min)

        // a zero temp: below 0,05 U/h while the profile gives at least that
        assertThat(CalmStateMapper.map(input().copy(tempBasal = TempBasalNow(0.0, now + 20 * min), profileBasal = 0.8)).flow.zeroTemp).isTrue()
        assertThat(CalmStateMapper.map(input().copy(tempBasal = TempBasalNow(0.05, now + 20 * min), profileBasal = 0.8)).flow.zeroTemp).isFalse()
        assertThat(CalmStateMapper.map(input().copy(tempBasal = TempBasalNow(0.0, now + 20 * min), profileBasal = 0.0)).flow.zeroTemp).isFalse()

        // a temp target above the profile target: Activity, Hypo or any higher one; an unknown profile target counts
        fun tt(low: Double, reason: TT.Reason, profile: Double? = 100.0) =
            CalmStateMapper.map(input().copy(tt = TtNow(1, now - 10 * min, 60 * min, low, low, reason), profileTargetMgdl = profile)).flow.ttAboveProfile
        assertThat(tt(140.0, TT.Reason.ACTIVITY)).isTrue()
        assertThat(tt(120.0, TT.Reason.HYPOGLYCEMIA)).isTrue()
        assertThat(tt(110.0, TT.Reason.CUSTOM)).isTrue()
        assertThat(tt(101.0, TT.Reason.CUSTOM)).isFalse()
        assertThat(tt(80.0, TT.Reason.EATING_SOON)).isFalse()
        assertThat(tt(80.0, TT.Reason.CUSTOM, profile = null)).isTrue()

        // AAPS's "profile modified" flag (Calm home shows the profile's name only then)
        assertThat(CalmStateMapper.map(input().copy(profileText = "Default (130%)")).flow.profileModified).isTrue()
        assertThat(CalmStateMapper.map(input().copy(profileText = " ")).flow.profileModified).isFalse()
    }
}
