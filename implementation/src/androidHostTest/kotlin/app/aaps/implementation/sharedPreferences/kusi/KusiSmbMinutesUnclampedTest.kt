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
 * KUSI, documentation only: the SMB minutes of the installed kusi build can be above the limit of the port,
 * and the port reads them as they are.
 *
 * The kusi 3.4 build widened `smbmaxminutes` and `uamsmbmaxminutes` to a maximum of 600 minutes. The port
 * (like AAPS 4.0.0) keeps 120. This track does NOT change the limit. What these tests pin down is what the
 * port does with a stored value above 120 after the update: [PreferencesImpl] does not clamp an `IntKey` to
 * its `min`/`max` on reading, so the stored value goes into `maxSMBBasalMinutes` / `maxUAMSMBBasalMinutes`
 * of `determine_basal` unchanged, and SMBs stay as large as they were on 3.4 (`maxBolus = basal x minutes
 * / 60`). Only simple mode gives the default 30.
 *
 * If one of these tests fails, the port started to clamp or to reject the stored value: then SMBs become
 * smaller after the update for a user above 120, and the owner has to decide again (plan 7.5).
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
    fun `the limit of the port is still 120 minutes`() {
        assertThat(IntKey.ApsMaxMinutesOfBasalToLimitSmb.key).isEqualTo("smbmaxminutes")
        assertThat(IntKey.ApsMaxMinutesOfBasalToLimitSmb.max).isEqualTo(120)
        assertThat(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb.key).isEqualTo("uamsmbmaxminutes")
        assertThat(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb.max).isEqualTo(120)
    }

    @Test
    fun `a stored value above the limit is read unclamped`() {
        val prefs = preferences(mapOf("simple_mode" to false, "smbmaxminutes" to 300, "uamsmbmaxminutes" to 600))
        assertThat(prefs.get(IntKey.ApsMaxMinutesOfBasalToLimitSmb)).isEqualTo(300)
        assertThat(prefs.get(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)).isEqualTo(600)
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
    fun `only simple mode gives the default`() {
        val prefs = preferences(mapOf("simple_mode" to true, "smbmaxminutes" to 300, "uamsmbmaxminutes" to 600))
        assertThat(prefs.get(IntKey.ApsMaxMinutesOfBasalToLimitSmb)).isEqualTo(30)
        assertThat(prefs.get(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)).isEqualTo(30)
    }
}
