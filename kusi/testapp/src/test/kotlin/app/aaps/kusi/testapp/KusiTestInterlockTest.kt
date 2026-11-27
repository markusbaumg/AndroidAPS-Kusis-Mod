package app.aaps.kusi.testapp

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.plugin.EnforcedState
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.interfaces.plugin.PluginDescription
import app.aaps.core.interfaces.resources.TextResolver
import app.aaps.core.keys.BooleanComposedKey
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.BooleanNonKey
import app.aaps.core.keys.StringKey
import app.aaps.core.keys.StringNonKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.implementation.maintenance.cloud.StorageTypes
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/** Plugins named like the real ones: the interlock matches the class simple name, as ConfigBuilder stores them. */
private val logger = mock<AAPSLogger>()
private val rh = mock<TextResolver>()
private val notifications = mock<NotificationManager>()

private fun description(type: PluginType) = PluginDescription().mainType(type)

class NSClientV3Plugin : PluginBase(description(PluginType.SYNC), logger, rh, notifications)
class SmsCommunicatorPlugin : PluginBase(description(PluginType.SYNC), logger, rh, notifications)
class TidepoolPlugin : PluginBase(description(PluginType.SYNC), logger, rh, notifications)
class OpenHumansUploaderPlugin : PluginBase(description(PluginType.SYNC), logger, rh, notifications)
class XdripPlugin : PluginBase(description(PluginType.SYNC), logger, rh, notifications)
class TizenPlugin : PluginBase(description(PluginType.SYNC), logger, rh, notifications)
class GarminPlugin : PluginBase(description(PluginType.SYNC), logger, rh, notifications)
class WearPlugin : PluginBase(description(PluginType.SYNC), logger, rh, notifications)
class VirtualPumpPlugin : PluginBase(description(PluginType.PUMP), logger, rh, notifications)
class OmnipodDashPumpPlugin : PluginBase(description(PluginType.PUMP), logger, rh, notifications)
class OpenAPSAutoISFPlugin : PluginBase(description(PluginType.APS), logger, rh, notifications)
class XdripSourcePlugin : PluginBase(description(PluginType.BGSOURCE), logger, rh, notifications)

object Counting {

    /** Simple name "TidepoolPlugin", like the forbidden plugin (the interlock matches the simple name); counts its starts. */
    class TidepoolPlugin : PluginBase(description(PluginType.SYNC), logger, rh, notifications) {

        var starts = 0
        override suspend fun onStart() {
            starts++
        }
    }
}

class KusiTestInterlockTest {

    private val preferences = mock<Preferences>()
    private val activePlugin = mock<ActivePlugin>()

    private val forbidden = listOf(
        NSClientV3Plugin(), SmsCommunicatorPlugin(), TidepoolPlugin(), OpenHumansUploaderPlugin(), XdripPlugin(), TizenPlugin(),
        GarminPlugin(), WearPlugin()
    )
    private val virtualPump = VirtualPumpPlugin()
    private val aps = OpenAPSAutoISFPlugin()
    private val bgSource = XdripSourcePlugin()

    private fun interlock(vararg plugins: PluginBase): KusiTestInterlock {
        whenever(activePlugin.getPluginsList()).thenReturn(ArrayList(plugins.toList()))
        return KusiTestInterlock(activePlugin, preferences, logger)
    }

    private fun allPlugins() = (forbidden + listOf(virtualPump, aps, bgSource)).toTypedArray()

    @Test
    fun `the plugins that talk to the outside are forced off and hidden`() {
        interlock(*allPlugins()).apply()

        for (plugin in forbidden) {
            assertThat(plugin.enforcedState()).isEqualTo(EnforcedState.Disabled)
            assertThat(plugin.isEnabled()).isFalse()
            assertThat(plugin.showInList()).isFalse()
        }
        assertThat(forbidden.map { it::class.simpleName }).containsExactlyElementsIn(KusiTestRules.FORBIDDEN_PLUGINS)
    }

    @Test
    fun `a forbidden plugin reports itself off even after it was switched on`() {
        interlock(*allPlugins()).apply()
        val nsClient = forbidden.first()
        nsClient.setPluginEnabledBlocking(PluginType.SYNC, true)

        assertThat(nsClient.isEnabled()).isFalse()
        assertThat(nsClient.isEnabled(PluginType.SYNC)).isFalse()
    }

    /**
     * The enforcement is not what keeps a forbidden plugin from starting: PluginBase.setPluginEnabled still runs onStart.
     * That is why the interlock writes the stored switch off (ConfigBuilder then never switches it on, see the next test)
     * and why KusiTestConfigBuilder refuses switching it on. If this ever fails, core started honouring the enforcement.
     */
    @Test
    fun `the enforcement alone does not stop onStart, so the stored switch and the switch refusal carry the lock`() {
        val plugin = Counting.TidepoolPlugin()
        interlock(plugin, virtualPump).apply()
        assertThat(plugin.enforcedState()).isEqualTo(EnforcedState.Disabled)

        plugin.setPluginEnabledBlocking(PluginType.SYNC, true)

        assertThat(plugin.starts).isEqualTo(1)
    }

    @Test
    fun `their stored switches are written off, so ConfigBuilder never starts them`() {
        interlock(*allPlugins()).apply()

        for (name in KusiTestRules.FORBIDDEN_PLUGINS)
            verify(preferences).put(BooleanComposedKey.ConfigBuilderEnabled, "SYNC_$name", value = false)
        verify(preferences, never()).put(BooleanComposedKey.ConfigBuilderEnabled, "PUMP_VirtualPumpPlugin", value = false)
        verify(preferences, never()).put(BooleanComposedKey.ConfigBuilderEnabled, "APS_OpenAPSAutoISFPlugin", value = false)
    }

    @Test
    fun `the loop plugins and the virtual pump are left alone`() {
        interlock(*allPlugins()).apply()

        for (plugin in listOf(virtualPump, aps, bgSource)) {
            assertThat(plugin.enforcedState()).isNull()
            assertThat(plugin.pluginDescription.enforcements).isEmpty()
        }
    }

    @Suppress("DEPRECATION") // GoogleDriveStorageType
    @Test
    fun `upload, client control, SMS, Firebase and every cloud export are written off`() {
        interlock(*allPlugins()).apply()

        verify(preferences).put(BooleanKey.NsClientUploadData, false)
        verify(preferences).put(BooleanKey.HardenedMode, false)
        verify(preferences).put(BooleanKey.SmsAllowRemoteCommands, false)
        verify(preferences).put(StringKey.SmsAllowedNumbers, "")
        verify(preferences).put(BooleanKey.MaintenanceEnableFabric, false)
        verify(preferences).put(BooleanNonKey.ExportSettingsCloudEnabled, false)
        verify(preferences).put(BooleanNonKey.ExportAllCloudEnabled, false)
        verify(preferences).put(BooleanNonKey.ExportLogCloudEnabled, false)
        verify(preferences).put(BooleanNonKey.ExportCsvCloudEnabled, false)
        verify(preferences).put(StringNonKey.GoogleDriveStorageType, StorageTypes.LOCAL)
    }

    @Test
    fun `running it again does not stack enforcements`() {
        val interlock = interlock(*allPlugins())
        interlock.apply()
        interlock.apply()

        for (plugin in forbidden) assertThat(plugin.pluginDescription.enforcements).hasSize(1)
        assertThat(interlock.forcedOff).containsExactlyElementsIn(KusiTestRules.FORBIDDEN_PLUGINS)
    }

    @Test
    fun `a real pump driver in the build stops the start`() {
        val dash = OmnipodDashPumpPlugin()
        val error = assertThrows<IllegalStateException> { interlock(virtualPump, dash, aps).apply() }

        assertThat(error).hasMessageThat().contains("OmnipodDashPumpPlugin")
        // nothing was written: the start fails before the interlock touches any setting
        verify(preferences, never()).put(BooleanKey.NsClientUploadData, false)
    }

    @Test
    fun `a build without the virtual pump stops the start`() {
        assertThrows<IllegalStateException> { interlock(aps, bgSource).apply() }
    }
}
