package app.aaps.core.ui.compose.preference.kusi

import androidx.compose.runtime.mutableStateMapOf
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.interfaces.IntPreferenceKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.ui.compose.preference.PreferenceIntState
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * KUSI: what the settings screen does with the SMB minutes (`smbmaxminutes`, `uamsmbmaxminutes`).
 *
 * `AdaptiveIntPreferenceItem` shows both keys as a slider with a value dialog. Every value the user sets there
 * goes through [PreferenceIntState], which clamps it to the limits of the key before it is stored. That is the
 * validation of the screen. With the stock limit of 120 the owner's 240 was stored as 120 at the first touch;
 * with the kusi limit of 600 it is stored as it is, and 601 is still refused (stored as 600).
 */
class KusiSmbMinutesSettingsScreenTest {

    private val keys: List<IntPreferenceKey> = listOf(IntKey.ApsMaxMinutesOfBasalToLimitSmb, IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)

    private fun stateOf(key: IntPreferenceKey, stored: Int, preferences: Preferences): PreferenceIntState {
        whenever(preferences.get(key)).thenReturn(stored)
        return PreferenceIntState(preferences, key, mutableStateMapOf())
    }

    @Test
    fun `240 is accepted and stored as 240`() {
        keys.forEach { key ->
            val preferences = mock<Preferences>()
            val state = stateOf(key, stored = 30, preferences)
            state.value = 240
            verify(preferences).put(key, 240)
            assertThat(state.value).isEqualTo(240)
        }
    }

    @Test
    fun `600 is accepted, 601 is refused and stored as 600`() {
        keys.forEach { key ->
            val preferences = mock<Preferences>()
            val state = stateOf(key, stored = 30, preferences)
            state.value = 600
            verify(preferences).put(key, 600)
            state.value = 601
            verify(preferences, never()).put(key, 601)
            assertThat(state.value).isEqualTo(600)
        }
    }

    @Test
    fun `below the lower limit of 15 is still refused`() {
        keys.forEach { key ->
            val preferences = mock<Preferences>()
            val state = stateOf(key, stored = 30, preferences)
            state.value = 14
            verify(preferences).put(key, 15)
            verify(preferences, never()).put(key, 14)
        }
    }

    @Test
    fun `the stored 240 is shown as 240 and opening the screen writes nothing`() {
        keys.forEach { key ->
            val preferences = mock<Preferences>()
            val state = stateOf(key, stored = 240, preferences)
            assertThat(state.value).isEqualTo(240)
            // the slider of the screen shows value.coerceIn(min, max): 240 only when the limit allows it
            assertThat(state.value.coerceIn(key.min, key.max)).isEqualTo(240)
            verify(preferences, never()).put(org.mockito.kotlin.eq(key), org.mockito.kotlin.any<Int>())
        }
    }
}
