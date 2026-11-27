package app.aaps.core.keys.kusi

import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI: the upper limit of "max minutes of basal to limit SMB to" (`smbmaxminutes`, and `uamsmbmaxminutes`
 * for UAM) is 600 minutes, as in the kusi 3.4 build. AAPS 4.0.0 and the port have 120.
 *
 * The owner's stored value is 240 for both. With a limit of 120 the port read 240 unclamped, but the settings
 * screen showed 120 and wrote 120 at the first touch of the slider (`PreferenceIntState` clamps to the limits
 * of the key), which halves the cap of every SMB. See DOSING_REVIEW_R3.md section 1.
 */
class KusiSmbMinutesLimitTest {

    private val keys = listOf(IntKey.ApsMaxMinutesOfBasalToLimitSmb, IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)

    @Test
    fun `the upper limit of both keys is 600 minutes, as in the kusi 3_4 build`() {
        keys.forEach { assertThat(it.max).isEqualTo(600) }
    }

    @Test
    fun `the owner's 240 minutes are inside the limits, 601 is not`() {
        keys.forEach {
            assertThat(240 in it.min..it.max).isTrue()
            assertThat(600 in it.min..it.max).isTrue()
            assertThat(601 in it.min..it.max).isFalse()
        }
    }

    @Test
    fun `key names, lower limit, default and simple mode rule are untouched`() {
        assertThat(IntKey.ApsMaxMinutesOfBasalToLimitSmb.key).isEqualTo("smbmaxminutes")
        assertThat(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb.key).isEqualTo("uamsmbmaxminutes")
        keys.forEach {
            assertThat(it.min).isEqualTo(15)
            assertThat(it.defaultValue).isEqualTo(30)
            // simple mode gives the default 30 whatever is stored
            assertThat(it.defaultedBySM).isTrue()
            assertThat(it.dependency).isEqualTo(BooleanKey.ApsUseSmb)
        }
    }
}
