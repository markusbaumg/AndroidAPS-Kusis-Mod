package app.aaps.core.keys.kusi

import app.aaps.core.keys.DoubleKey
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI: the share of the insulin requirement that one SMB delivers when nothing was ever saved, and in
 * simple mode (`defaultedBySM`).
 *
 * AutoISF 3.2.1 and the kusi 3.4 build have 0.2. AAPS 4.0.0 and the port have 0.5, which makes every SMB
 * two and a half times as large for a user who never touched the setting.
 */
class KusiSmbDeliveryRatioDefaultTest {

    @Test
    fun `the SMB delivery ratio default is the one of AutoISF 3_2_1`() {
        assertThat(DoubleKey.ApsAutoIsfSmbDeliveryRatio.defaultValue).isEqualTo(0.2)
    }

    @Test
    fun `key name and limits are untouched`() {
        assertThat(DoubleKey.ApsAutoIsfSmbDeliveryRatio.key).isEqualTo("openapsama_smb_delivery_ratio")
        assertThat(DoubleKey.ApsAutoIsfSmbDeliveryRatio.min).isEqualTo(0.1)
        assertThat(DoubleKey.ApsAutoIsfSmbDeliveryRatio.max).isEqualTo(1.0)
        assertThat(DoubleKey.ApsAutoIsfSmbDeliveryRatio.defaultedBySM).isTrue()
    }

    /** The two ends of the BG dependent ratio are 0.5 in AutoISF 3.2.1 as well, so they stay. */
    @Test
    fun `the ends of the BG dependent ratio keep their 3_2_1 defaults`() {
        assertThat(DoubleKey.ApsAutoIsfSmbDeliveryRatioMin.defaultValue).isEqualTo(0.5)
        assertThat(DoubleKey.ApsAutoIsfSmbDeliveryRatioMax.defaultValue).isEqualTo(0.5)
        assertThat(DoubleKey.ApsAutoIsfSmbDeliveryRatioBgRange.defaultValue).isEqualTo(0.0)
    }
}
