package app.aaps.core.keys.kusi

import app.aaps.core.keys.IntKey
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI: how often the loop runs when the setting was never saved.
 *
 * The kusi 3.4 build runs the loop on every reading (measured: 9614 of 9618 one-minute readings in a week)
 * and has no loop interval key. AAPS 4.0.0 adds the key with default 5, so an in-place update would
 * silently drop four of five loop runs. With default 1 the update keeps today's rhythm; with a 5-minute
 * CGM the value makes no difference, because readings are then 5 minutes apart anyway.
 */
class KusiLoopIntervalDefaultTest {

    @Test
    fun `the loop interval default keeps the rhythm of the kusi 3_4 build`() {
        assertThat(IntKey.ApsLoopInterval.defaultValue).isEqualTo(1)
    }

    @Test
    fun `key name, limits and simple mode behaviour are untouched`() {
        assertThat(IntKey.ApsLoopInterval.key).isEqualTo("loop_interval")
        assertThat(IntKey.ApsLoopInterval.min).isEqualTo(1)
        assertThat(IntKey.ApsLoopInterval.max).isEqualTo(10)
        // Not defaulted by simple mode: a stored value is always used.
        assertThat(IntKey.ApsLoopInterval.defaultedBySM).isFalse()
    }
}
