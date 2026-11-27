package app.aaps.core.keys.kusi

import app.aaps.core.keys.IntKey
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI: where the activity monitor takes its steps from when nothing was saved, and in simple mode
 * (`defaultedBySM`).
 *
 * AutoISF 3.2.1 and the kusi 3.4 build only know the steps of the phone. The port added a watch and made
 * "automatic" (2) the default, so a watch that is not worn could turn into inactivity for a user who never
 * chose it. The default is the phone (0) again; watch and automatic stay selectable.
 */
class KusiStepSourceDefaultTest {

    @Test
    fun `the default step source is the phone`() {
        assertThat(IntKey.ActivityMonitorStepSource.defaultValue).isEqualTo(0)
    }

    @Test
    fun `key name, range and simple mode behaviour are untouched`() {
        assertThat(IntKey.ActivityMonitorStepSource.key).isEqualTo("activity_monitor_step_source")
        assertThat(IntKey.ActivityMonitorStepSource.min).isEqualTo(0)
        assertThat(IntKey.ActivityMonitorStepSource.max).isEqualTo(2)
        assertThat(IntKey.ActivityMonitorStepSource.defaultedBySM).isTrue()
    }
}
