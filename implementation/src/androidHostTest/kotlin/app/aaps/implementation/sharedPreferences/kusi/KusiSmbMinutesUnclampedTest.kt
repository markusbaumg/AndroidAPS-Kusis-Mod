package app.aaps.implementation.sharedPreferences.kusi

import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.interfaces.AppPlatform
import app.aaps.implementation.maintenance.migration.FileKeyValueStore
import app.aaps.implementation.sharedPreferences.PreferencesImpl
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * KUSI: how the port reads the SMB minutes of the installed kusi build (`smbmaxminutes`, `uamsmbmaxminutes`).
 *
 * The kusi 3.4 build widened both keys to a maximum of 600 minutes; AAPS 4.0.0 has 120. Round 1 left the
 * limit of the port at 120 and pinned here that a stored value above it is read unclamped. Round 3 raised the
 * limit to 600 as in the 3.4 build (commit "DOSING: SMB minutes ...", DOSING_REVIEW_R3.md section 1), so the
 * owner's 240 is now an ordinary value inside the limits, also for the settings screen.
 *
 * What these tests pin down: [PreferencesImpl] gives the stored value to `maxSMBBasalMinutes` /
 * `maxUAMSMBBasalMinutes` of `determine_basal` as it is (`maxBolus = basal x minutes / 60`), and it still does
 * not clamp an `IntKey` to its `min`/`max` on reading: a value above 600 (only possible by editing an export)
 * would be read as it is too. Only simple mode gives the default 30.
 */
class KusiSmbMinutesUnclampedTest {

    private fun preferences(values: Map<String, Any?>): PreferencesImpl {
        val config = mock<Config>()
        whenever(config.APS).thenReturn(true)
        whenever(config.AAPSCLIENT).thenReturn(false)
        whenever(config.platform).thenReturn(AppPlatform.Android)
        return PreferencesImpl(FileKeyValueStore(values), { mock() }, { mock() }, { mock() }, mock(), config, mock())
    }

    @Test
    fun `the limit of the port is 600 minutes, as in the kusi 3_4 build`() {
        assertThat(IntKey.ApsMaxMinutesOfBasalToLimitSmb.key).isEqualTo("smbmaxminutes")
        assertThat(IntKey.ApsMaxMinutesOfBasalToLimitSmb.max).isEqualTo(600)
        assertThat(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb.key).isEqualTo("uamsmbmaxminutes")
        assertThat(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb.max).isEqualTo(600)
    }

    @Test
    fun `the owner's stored 240 minutes are read as 240`() {
        val typed = preferences(mapOf("simple_mode" to false, "smbmaxminutes" to 240, "uamsmbmaxminutes" to 240))
        assertThat(typed.get(IntKey.ApsMaxMinutesOfBasalToLimitSmb)).isEqualTo(240)
        assertThat(typed.get(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)).isEqualTo(240)
        // the text form of a settings export of the 3.4 build
        val text = preferences(mapOf("simple_mode" to "false", "smbmaxminutes" to "240", "uamsmbmaxminutes" to "240"))
        assertThat(text.get(IntKey.ApsMaxMinutesOfBasalToLimitSmb)).isEqualTo(240)
        assertThat(text.get(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)).isEqualTo(240)
    }

    @Test
    fun `stored values up to the limit and above it are read unclamped`() {
        val prefs = preferences(mapOf("simple_mode" to false, "smbmaxminutes" to 300, "uamsmbmaxminutes" to 600))
        assertThat(prefs.get(IntKey.ApsMaxMinutesOfBasalToLimitSmb)).isEqualTo(300)
        assertThat(prefs.get(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)).isEqualTo(600)
        val above = preferences(mapOf("simple_mode" to false, "smbmaxminutes" to 601, "uamsmbmaxminutes" to 900))
        assertThat(above.get(IntKey.ApsMaxMinutesOfBasalToLimitSmb)).isEqualTo(601)
        assertThat(above.get(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)).isEqualTo(900)
    }

    @Test
    fun `the same holds for the text form of a settings import`() {
        val prefs = preferences(mapOf("simple_mode" to "false", "smbmaxminutes" to "300", "uamsmbmaxminutes" to "600"))
        assertThat(prefs.get(IntKey.ApsMaxMinutesOfBasalToLimitSmb)).isEqualTo(300)
        assertThat(prefs.get(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)).isEqualTo(600)
    }

    @Test
    fun `values inside the limit are read as they are too`() {
        val prefs = preferences(mapOf("simple_mode" to false, "smbmaxminutes" to 120, "uamsmbmaxminutes" to 15))
        assertThat(prefs.get(IntKey.ApsMaxMinutesOfBasalToLimitSmb)).isEqualTo(120)
        assertThat(prefs.get(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)).isEqualTo(15)
    }

    @Test
    fun `simple mode gives the default 30, unchanged`() {
        val prefs = preferences(mapOf("simple_mode" to true, "smbmaxminutes" to 240, "uamsmbmaxminutes" to 240))
        assertThat(prefs.get(IntKey.ApsMaxMinutesOfBasalToLimitSmb)).isEqualTo(30)
        assertThat(prefs.get(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)).isEqualTo(30)
    }
}
