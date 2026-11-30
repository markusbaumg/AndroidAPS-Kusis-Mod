package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.SafetyState
import app.aaps.kusi.calmhome.model.insulin.FlowHomeEvents.Action
import app.aaps.kusi.calmhome.model.insulin.FlowHomeEvents.Event
import app.aaps.kusi.calmhome.model.insulin.FlowHomeEvents.Step
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** ENGINEERING_PLAN §4.4: what a Calm home event does to an open flow (CalmHome's own auto-close skips the flow) */
class FlowHomeEventsTest {

    private fun d(step: Step, e: Event, pen: Boolean = false, penLocked: Boolean = false, calc: Boolean = true, sensor: Boolean = true) =
        FlowHomeEvents.decide(step, e, pen, penLocked, calc, sensor)

    @Test
    fun `an urgent alarm and the screen going off close it at every step`() {
        Step.entries.forEach {
            assertThat(d(it, Event.UrgentBanner)).isEqualTo(Action.CLOSE)
            assertThat(d(it, Event.Stopped)).isEqualTo(Action.CLOSE)
        }
    }

    @Test
    fun `a lock or a bolus elsewhere shows the lock view, but keeps its own Sent`() {
        listOf(Event.Locked, Event.BolusStarted, Event.Guard(SafetyState.ROW_BOLUS)).forEach {
            assertThat(d(Step.ENTRY, it)).isEqualTo(Action.LOCK_VIEW)
            assertThat(d(Step.CONFIRM, it)).isEqualTo(Action.LOCK_VIEW)
            assertThat(d(Step.COMMITTED, it)).isEqualTo(Action.KEEP)
        }
    }

    @Test
    fun `low - never the lock view, the flow stays open and warns (owner, 30 Nov 2026)`() {
        listOf(SafetyState.LOW, SafetyState.URGENT_LOW, SafetyState.ROW_LOW).forEach { low ->
            Step.entries.forEach { step ->
                assertThat(d(step, Event.Guard(low))).isEqualTo(Action.KEEP)
                assertThat(d(step, Event.Guard(low), pen = true, penLocked = true)).isEqualTo(Action.KEEP)
                assertThat(d(step, Event.Guard(low), calc = false, sensor = false)).isEqualTo(Action.KEEP)
            }
        }
    }

    @Test
    fun `pod - the lock view, a pen record stays while the pen is not locked`() {
        listOf(SafetyState.POD_FAULT, SafetyState.POD_SUSPENDED, SafetyState.NO_INSULIN, SafetyState.ROW_POD_FAULT, SafetyState.ROW_POD_SUSPENDED).forEach {
            assertThat(d(Step.ENTRY, Event.Guard(it))).isEqualTo(Action.LOCK_VIEW)
            assertThat(d(Step.CONFIRM, Event.Guard(it))).isEqualTo(Action.LOCK_VIEW)
            assertThat(d(Step.CONFIRM, Event.Guard(it), pen = true)).isEqualTo(Action.KEEP)
            assertThat(d(Step.CONFIRM, Event.Guard(it), pen = true, penLocked = true)).isEqualTo(Action.LOCK_VIEW)
            assertThat(d(Step.COMMITTED, Event.Guard(it))).isEqualTo(Action.CLOSE)
        }
    }

    @Test
    fun `old glucose - back to the fingerstick for the calculator and sensor confirms, else kept`() {
        val old = Event.Guard(SafetyState.GLUCOSE_STALE)
        assertThat(d(Step.ENTRY, old)).isEqualTo(Action.TO_FINGERSTICK)
        assertThat(d(Step.ENTRY, old, calc = false)).isEqualTo(Action.KEEP)
        assertThat(d(Step.CONFIRM, old)).isEqualTo(Action.TO_FINGERSTICK)
        assertThat(d(Step.CONFIRM, old, sensor = false)).isEqualTo(Action.KEEP)
        assertThat(d(Step.CONFIRM, old, pen = true)).isEqualTo(Action.KEEP)
        assertThat(d(Step.COMMITTED, old)).isEqualTo(Action.KEEP)
    }

    @Test
    fun `loop late while a confirm is open - back to the entry`() {
        assertThat(d(Step.CONFIRM, Event.Guard(SafetyState.LOOP_RED))).isEqualTo(Action.BACK_TO_ENTRY)
        assertThat(d(Step.ENTRY, Event.Guard(SafetyState.LOOP_RED))).isEqualTo(Action.KEEP)
    }

    @Test
    fun `every other safety state closes it`() {
        val handled = setOf(
            SafetyState.LOW, SafetyState.URGENT_LOW, SafetyState.POD_FAULT, SafetyState.POD_SUSPENDED, SafetyState.NO_INSULIN, SafetyState.ROW_LOW,
            SafetyState.ROW_POD_FAULT, SafetyState.ROW_POD_SUSPENDED, SafetyState.GLUCOSE_STALE, SafetyState.GLUCOSE_NONE, SafetyState.ROW_NO_GLUCOSE,
            SafetyState.ROW_BG_QUALITY, SafetyState.LOOP_RED, SafetyState.LOOP_NOT_RUNNING, SafetyState.ROW_LOOP_NOT_RUNNING,
            SafetyState.ROW_PUMP_NOT_REACHED, SafetyState.ROW_BOLUS
        )
        SafetyState.entries.filter { it !in handled }.forEach { assertThat(d(Step.ENTRY, Event.Guard(it))).isEqualTo(Action.CLOSE) }
    }
}
