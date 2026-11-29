package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.widget.WidgetLogic
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The ship round's small pure rules: the pod segment's order (Loop adoption 1), the exact-moment timers (Loop adoption
 * 5) and the bolus lifecycle (Loop adoption 3).
 */
class PodTimersBolusTest {

    private val min = 60_000L
    private val now = 1_800_000_000_000L

    // ---------------------------------------------------------------- PodRules

    private fun pod(
        fault: Boolean = false,
        initialized: Boolean = true,
        appInitialized: Boolean = true,
        notReached: Boolean = false,
        suspended: Boolean = false,
        reservoir: Reservoir? = Reservoir(120.0, atLeast = false),
        patchPump: Boolean = true
    ) = PodRules.problem(PodRules.Input(patchPump, fault, initialized, appInitialized, notReached, suspended, reservoir, resWarningU = 80, resCriticalU = 10))

    @Test
    fun `Loop adoption 1 - first match wins - fault, none, not reached, suspended, empty, critical, low`() {
        assertThat(pod(fault = true, initialized = false, notReached = true, suspended = true, reservoir = Reservoir(0.0, false))).isEqualTo(PodProblem.FAULT)
        assertThat(pod(initialized = false, notReached = true, suspended = true)).isEqualTo(PodProblem.NONE)
        assertThat(pod(notReached = true, suspended = true, reservoir = Reservoir(0.0, false))).isEqualTo(PodProblem.NOT_REACHED)
        assertThat(pod(suspended = true, reservoir = Reservoir(0.0, false))).isEqualTo(PodProblem.SUSPENDED)
        assertThat(pod(reservoir = Reservoir(0.0, false))).isEqualTo(PodProblem.EMPTY)
        assertThat(pod(reservoir = Reservoir(10.0, false))).isEqualTo(PodProblem.RESERVOIR_CRITICAL)
        assertThat(pod(reservoir = Reservoir(10.5, false))).isEqualTo(PodProblem.RESERVOIR_LOW)
        assertThat(pod(reservoir = Reservoir(80.0, false))).isEqualTo(PodProblem.RESERVOIR_LOW)
        assertThat(pod(reservoir = Reservoir(80.5, false))).isNull()
        assertThat(pod(reservoir = null)).isNull()
    }

    @Test
    fun `Loop adoption 1 - a 50+ pod is never low, a fault still beats the reservoir`() {
        assertThat(pod(reservoir = Reservoir(50.0, atLeast = true))).isNull()
        assertThat(pod(fault = true, reservoir = Reservoir(4.0, false))).isEqualTo(PodProblem.FAULT)
    }

    @Test
    fun `Loop adoption 1 - no active pod is only said once AAPS has started, and only for a patch pump`() {
        assertThat(pod(initialized = false, appInitialized = false)).isNull()
        assertThat(pod(initialized = false, patchPump = false)).isNull()
    }

    @Test
    fun `the mapper puts the reservoir and its word in the pod segment`() {
        val base = CalmInput(now = now, aps = true, bgMgdl = 128.0, bgTimestamp = now - min, trend = TrendArrow.FLAT, mode = RM.Mode.CLOSED_LOOP, lastLoopRun = now - min)
        val low = CalmStateMapper.map(base.copy(reservoir = Reservoir(18.0, false))).capsule.pod!!
        assertThat(low.problem).isEqualTo(PodProblem.RESERVOIR_LOW)
        assertThat(low.reservoirU).isEqualTo(18.0)
        assertThat(PodProblem.RESERVOIR_LOW.tone).isEqualTo(Tone.AMBER)
        assertThat(PodProblem.RESERVOIR_CRITICAL.tone).isEqualTo(Tone.RED)
        // a 50+ pod hides its units
        assertThat(CalmStateMapper.map(base.copy(reservoir = Reservoir(50.0, true))).capsule.pod).isNull()
        // C35: the driver's end time only for an overdue pod and only while it lies ahead
        val overdue = DeviceLife.Life(ageMs = 74 * 60 * min, lifeMs = 72 * 60 * min, leftMs = 0, level = DeviceLife.Level.values().last(), overdue = true)
        assertThat(CalmStateMapper.map(base.copy(pod = overdue, podStopsAt = now + 3 * 60 * min)).capsule.pod!!.stopsAt).isEqualTo(now + 3 * 60 * min)
        assertThat(CalmStateMapper.map(base.copy(pod = overdue, podStopsAt = now - min)).capsule.pod!!.stopsAt).isNull()
        assertThat(CalmStateMapper.map(base.copy(pod = overdue)).capsule.pod!!.stopsAt).isNull()
    }

    // ---------------------------------------------------------------- CalmTimers

    private val calm = CalmInput(now = now, aps = true, bgMgdl = 128.0, bgTimestamp = now - min, trend = TrendArrow.FLAT, mode = RM.Mode.CLOSED_LOOP, lastLoopRun = now - 2 * min)

    @Test
    fun `Loop adoption 5 - the next threshold is the reading's 6 min mark, then the loop's 6 min`() {
        // reading at -1 min: +6 = now + 5 min; loop at -2 min: +6 = now + 4 min
        assertThat(CalmTimers.next(calm, now)).isEqualTo(now + 4 * min)
        val ts = CalmTimers.thresholds(calm)
        assertThat(ts).containsAtLeast(now + 5 * min, now - min + WidgetLogic.STALE_MS, now - min + WidgetLogic.NO_DATA_MS, now + 4 * min, now + 13 * min)
    }

    @Test
    fun `Loop adoption 5 - a mode end, a TT end, the bolus result and the carbs trace are thresholds`() {
        val i = calm.copy(
            bgTimestamp = null, lastLoopRun = null,
            modeEndsAt = now + 20 * min,
            bolusEnd = BolusEnd(1.0, false, now - 30_000L, now - 10_000L),
            lastCarbs = CarbsRecord(45.0, now - 3 * min)
        )
        val ts = CalmTimers.thresholds(i, ttEnd = now + 40 * min)
        assertThat(ts).containsExactly(now + 20 * min, now + 40 * min, now + 50_000L, now + 12 * min)
        assertThat(CalmTimers.next(i, now, ttEnd = now + 40 * min)).isEqualTo(now + 50_000L)
    }

    @Test
    fun `Loop adoption 5 - nothing past, nothing beyond an hour, nothing without data`() {
        assertThat(CalmTimers.next(calm.copy(bgTimestamp = now - 40 * min, lastLoopRun = now - 20 * min), now)).isNull()
        assertThat(CalmTimers.next(calm.copy(bgTimestamp = null, lastLoopRun = null, modeEndsAt = now + 2 * 60 * min), now)).isNull()
        assertThat(CalmTimers.next(calm.copy(bgTimestamp = null, lastLoopRun = null), now)).isNull()
    }

    // ---------------------------------------------------------------- BolusLifecycle

    @Test
    fun `Loop adoption 3 - a bolus is followed from its first sight to its end with the planned amount`() {
        var t = BolusLifecycle.Tracking()
        t = BolusLifecycle.step(t, RunningBolus(1.0, 0.0, 0, smb = false), now)
        assertThat(t.startedAt).isEqualTo(now)
        t = BolusLifecycle.step(t, RunningBolus(1.0, 0.5, 50, smb = false), now + 10_000L)
        assertThat(t.startedAt).isEqualTo(now)
        assertThat(t.running!!.delivered).isEqualTo(0.5)
        t = BolusLifecycle.step(t, null, now + 25_000L)
        assertThat(t.running).isNull()
        assertThat(t.end).isEqualTo(BolusEnd(planned = 1.0, stopped = false, startedAt = now, endedAt = now + 25_000L))
        // nothing more happens without a new bolus
        assertThat(BolusLifecycle.step(t, null, now + 60_000L)).isEqualTo(t)
    }

    @Test
    fun `Loop adoption 3 - 100 % ends it, Stop is carried into the end`() {
        var t = BolusLifecycle.step(BolusLifecycle.Tracking(), RunningBolus(2.0, 0.4, 20, smb = false), now)
        t = BolusLifecycle.step(t, RunningBolus(2.0, 0.45, 22, smb = false, stopping = true), now + 5_000L)
        t = BolusLifecycle.step(t, null, now + 8_000L)
        assertThat(t.end!!.stopped).isTrue()
        val full = BolusLifecycle.step(BolusLifecycle.step(BolusLifecycle.Tracking(), RunningBolus(1.0, 0.9, 90, false), now), RunningBolus(1.0, 1.0, 100, false), now + 3_000L)
        assertThat(full.end!!.endedAt).isEqualTo(now + 3_000L)
        assertThat(full.end!!.stopped).isFalse()
    }

    @Test
    fun `Loop adoption 3 - the phase - Starting before any progress, Stopping after Stop, else Delivering`() {
        assertThat(CalmStateMapper.bolusPhase(RunningBolus(1.0, 0.0, 0, false))).isEqualTo(BolusPhase.STARTING)
        assertThat(CalmStateMapper.bolusPhase(RunningBolus(1.0, 0.05, 5, false))).isEqualTo(BolusPhase.DELIVERING)
        assertThat(CalmStateMapper.bolusPhase(RunningBolus(1.0, 0.0, 0, false, stopping = true))).isEqualTo(BolusPhase.STOPPING)
    }

    @Test
    fun `Loop adoption 3 - the result for 60 s - the stored amount, or waiting for the record`() {
        val end = BolusEnd(1.0, stopped = true, startedAt = now - 60_000L, endedAt = now - 20_000L)
        val stored = CalmStateMapper.bolusDone(calm.copy(bolusEnd = end, lastBolus = LastBolus(0.45, now - 55_000L)))
        assertThat(stored).isEqualTo(ContextRow.BolusDone(delivered = 0.45, planned = 1.0, stopped = true))
        // an older bolus record is not this bolus: waiting
        val waiting = CalmStateMapper.bolusDone(calm.copy(bolusEnd = end, lastBolus = LastBolus(4.2, now - 50 * min)))
        assertThat(waiting).isEqualTo(ContextRow.BolusDone(delivered = null, planned = 1.0, stopped = true))
        // after 60 s, nothing
        assertThat(CalmStateMapper.bolusDone(calm.copy(bolusEnd = end.copy(endedAt = now - 60_000L)))).isNull()
        // the row while no bolus runs, never over a running one
        assertThat(CalmStateMapper.map(calm.copy(bolusEnd = end)).context).isInstanceOf(ContextRow.BolusDone::class.java)
        assertThat(CalmStateMapper.map(calm.copy(bolusEnd = end, bolus = RunningBolus(2.0, 0.2, 10, false))).context).isInstanceOf(ContextRow.BolusRunning::class.java)
    }
}
