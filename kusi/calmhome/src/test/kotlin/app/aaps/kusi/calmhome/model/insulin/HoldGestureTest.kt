package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.insulin.HoldGesture.Cancel
import app.aaps.kusi.calmhome.model.insulin.HoldGesture.Event
import app.aaps.kusi.calmhome.model.insulin.HoldGesture.Phase
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** Owner decision Q4: 0,8 s lockout, then about 1 s of holding; a tap does nothing, DONE never re-arms, every cancel resets */
class HoldGestureTest {

    private fun HoldGesture.State.on(vararg e: Event): HoldGesture.State = e.fold(this) { s, ev -> HoldGesture.reduce(s, ev) }
    private fun ready(holds: Int = 1) = HoldGesture.initial(holds).let { it.on(Event.LockoutElapsed(it.epoch)) }
    private val down = Event.Down(1, inside = true)

    @Test
    fun `starts locked out, a stale lockout token does nothing`() {
        val s = HoldGesture.initial()
        assertThat(s.phase).isEqualTo(Phase.LOCKED_OUT)
        assertThat(s.on(Event.LockoutElapsed(s.epoch + 1)).phase).isEqualTo(Phase.LOCKED_OUT)
        assertThat(s.on(Event.LockoutElapsed(s.epoch)).phase).isEqualTo(Phase.READY)
    }

    @Test
    fun `a full hold completes once and never re-arms`() {
        val holding = ready().on(down)
        assertThat(holding.phase).isEqualTo(Phase.HOLDING)
        val done = holding.on(Event.HoldElapsed(holding.epoch))
        assertThat(done.phase).isEqualTo(Phase.DONE)
        // nothing leaves DONE
        listOf(Event.Up, Event.ContentChanged, Event.Expired, down, Event.A11yAction, Event.Obscured).forEach {
            assertThat(HoldGesture.reduce(done, it)).isEqualTo(done)
        }
    }

    @Test
    fun `a tap does nothing - letting go early cancels`() {
        val holding = ready().on(down)
        val tap = holding.on(Event.Up)
        assertThat(tap.phase).isEqualTo(Phase.READY)
        assertThat(tap.lastCancel).isEqualTo(Cancel.RELEASED_EARLY)
        // the hold timer of the cancelled press is stale
        assertThat(tap.on(Event.HoldElapsed(holding.epoch)).phase).isEqualTo(Phase.READY)
    }

    @Test
    fun `a finger down during the lockout never counts until it lifts`() {
        val s0 = HoldGesture.initial()
        val s = s0.on(down, Event.LockoutElapsed(s0.epoch))
        assertThat(s.phase).isEqualTo(Phase.READY)
        assertThat(s.staleDown).isTrue()
        // a new down while the stale finger is still there: ignored
        assertThat(s.on(down).phase).isEqualTo(Phase.READY)
        // all up, then a fresh press counts
        assertThat(s.on(Event.Up, down).phase).isEqualTo(Phase.HOLDING)
    }

    @Test
    fun `sliding out, a second pointer, an obscured window cancel`() {
        assertThat(ready().on(down, Event.Move(1, inside = false)).lastCancel).isEqualTo(Cancel.SLID_OUT)
        assertThat(ready().on(down, Event.Move(2, inside = true)).lastCancel).isEqualTo(Cancel.SECOND_POINTER)
        assertThat(ready().on(down, Event.Down(2, inside = true)).lastCancel).isEqualTo(Cancel.SECOND_POINTER)
        assertThat(ready().on(down, Event.Obscured).lastCancel).isEqualTo(Cancel.OBSCURED)
        // a press that starts obscured, with two fingers or outside never starts
        assertThat(ready().on(Event.Down(1, inside = true, obscured = true)).phase).isEqualTo(Phase.READY)
        assertThat(ready().on(Event.Down(2, inside = true)).phase).isEqualTo(Phase.READY)
        assertThat(ready().on(Event.Down(1, inside = false)).phase).isEqualTo(Phase.READY)
        // moving inside (touch slop) keeps holding
        assertThat(ready().on(down, Event.Move(1, inside = true)).phase).isEqualTo(Phase.HOLDING)
    }

    @Test
    fun `a content change restarts the lockout and cancels a hold`() {
        val s = ready().on(down, Event.ContentChanged)
        assertThat(s.phase).isEqualTo(Phase.LOCKED_OUT)
        assertThat(s.lastCancel).isEqualTo(Cancel.CONTENT_CHANGED)
        assertThat(s.staleDown).isTrue()
    }

    @Test
    fun `the expiry locks for good`() {
        val s = ready().on(down, Event.Expired)
        assertThat(s.phase).isEqualTo(Phase.LOCKED_OUT)
        assertThat(s.expired).isTrue()
        assertThat(s.on(Event.LockoutElapsed(s.epoch)).phase).isEqualTo(Phase.LOCKED_OUT)
        assertThat(HoldGesture.a11yAvailable(s)).isFalse()
    }

    @Test
    fun `two holds - a new lockout and a fresh press between them, any cancel resets both`() {
        val first = ready(2).on(down)
        val between = first.on(Event.HoldElapsed(first.epoch))
        assertThat(between.phase).isEqualTo(Phase.LOCKED_OUT)
        assertThat(between.holdsDone).isEqualTo(1)
        assertThat(between.between).isTrue()
        // the first finger is still down: it must lift first
        val r = between.on(Event.LockoutElapsed(between.epoch))
        assertThat(r.on(down).phase).isEqualTo(Phase.READY)
        val second = r.on(Event.Up, down)
        assertThat(second.on(Event.HoldElapsed(second.epoch)).phase).isEqualTo(Phase.DONE)
        // a cancel on the second hold resets the count
        assertThat(second.on(Event.Up).holdsDone).isEqualTo(0)
    }

    @Test
    fun `the accessibility action counts as one hold, only when ready`() {
        assertThat(HoldGesture.a11yAvailable(HoldGesture.initial())).isFalse()
        assertThat(HoldGesture.initial().on(Event.A11yAction).phase).isEqualTo(Phase.LOCKED_OUT)
        assertThat(ready().on(Event.A11yAction).phase).isEqualTo(Phase.DONE)
        val two = ready(2).on(Event.A11yAction)
        assertThat(two.phase).isEqualTo(Phase.LOCKED_OUT)
        assertThat(two.on(Event.A11yAction).phase).isEqualTo(Phase.LOCKED_OUT)
    }
}
