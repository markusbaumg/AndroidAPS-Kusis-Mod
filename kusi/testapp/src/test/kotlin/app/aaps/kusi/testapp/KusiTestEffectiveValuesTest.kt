package app.aaps.kusi.testapp

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.BooleanNonKey
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * What the app reads after the interlock, through the real PreferencesImpl: the interlock only writes, and simple mode
 * makes get() answer defaults for some keys whatever is stored.
 */
class KusiTestEffectiveValuesTest {

    private fun applyInterlock(store: KusiTestPrefsStore) {
        val activePlugin = mock<ActivePlugin>()
        whenever(activePlugin.getPluginsList()).thenReturn(arrayListOf(VirtualPumpPlugin(), NSClientV3Plugin()))
        KusiTestInterlock(activePlugin, store.preferences, mock<AAPSLogger>()).apply()
    }

    @Test
    fun `outside simple mode upload and client control read off`() {
        val prefs = KusiTestPrefsStore(mapOf(BooleanKey.GeneralSimpleMode.key to false, BooleanKey.NsClientUploadData.key to true))
        applyInterlock(prefs)

        assertThat(prefs.preferences.get(BooleanKey.NsClientUploadData)).isFalse()
        assertThat(prefs.preferences.get(BooleanKey.HardenedMode)).isFalse()
        assertThat(prefs.preferences.get(BooleanNonKey.ExportSettingsCloudEnabled)).isFalse()
    }

    /**
     * The known limit, pinned so the README stays true: in simple mode client control and with it upload read ON
     * although both are stored off. Nothing is uploaded because NSClientV3 never starts and has no URL or token.
     */
    @Test
    fun `in simple mode upload and client control still read on, only the stored values are off`() {
        val prefs = KusiTestPrefsStore()
        assertThat(prefs.preferences.simpleMode).isTrue()
        applyInterlock(prefs)

        assertThat(prefs.store.getBoolean(BooleanKey.NsClientUploadData.key, true)).isFalse()
        assertThat(prefs.store.getBoolean(BooleanKey.HardenedMode.key, true)).isFalse()
        assertThat(prefs.preferences.get(BooleanKey.HardenedMode)).isTrue()
        assertThat(prefs.preferences.get(BooleanKey.NsClientUploadData)).isTrue()
    }

    /** FabricPrivacyImpl.fabricEnabled reads the raw store, not Preferences.get, so the stored off holds in simple mode. */
    @Test
    fun `Firebase is off in the store FabricPrivacy reads, also in simple mode`() {
        val prefs = KusiTestPrefsStore()
        applyInterlock(prefs)

        assertThat(prefs.store.getBoolean(BooleanKey.MaintenanceEnableFabric.key, BooleanKey.MaintenanceEnableFabric.defaultValue)).isFalse()
    }

    @Test
    fun `the forbidden plugins' stored switches read off, so ConfigBuilder never starts them`() {
        val prefs = KusiTestPrefsStore(mapOf("ConfigBuilder_Enabled_SYNC_NSClientV3Plugin" to true))
        applyInterlock(prefs)

        assertThat(prefs.store.getBoolean("ConfigBuilder_Enabled_SYNC_NSClientV3Plugin", true)).isFalse()
    }
}
