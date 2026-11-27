package app.aaps.kusi.testapp

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.maintenance.ExportConfig
import app.aaps.core.interfaces.maintenance.ImportDecryptResult
import app.aaps.core.interfaces.maintenance.ImportExportPrefs
import app.aaps.core.interfaces.maintenance.PrefMetadataMap
import app.aaps.core.interfaces.maintenance.Prefs
import app.aaps.core.interfaces.maintenance.PrefsFile
import app.aaps.implementation.maintenance.ImportExportPrefsImpl
import app.aaps.plugins.configuration.configBuilder.ConfigBuilderImpl
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class KusiTestDecoratorsTest {

    private val logger = mock<AAPSLogger>()

    private val imported = mapOf(
        "ConfigBuilder_Enabled_PUMP_OmnipodDashPumpPlugin" to "true",
        "AAPS.OmnipodDash.pod_state" to "{}",
        "nsclient_token" to "aaps-0123456789abcdef",
        "ns_upload" to "true",
        "aps_mode" to "CLOSED"
    )
    private val metadata: PrefMetadataMap = emptyMap()
    private val prefs = Prefs(imported, metadata)

    private fun assertFiltered(values: Map<String, String>) {
        assertThat(values).doesNotContainKey("ConfigBuilder_Enabled_PUMP_OmnipodDashPumpPlugin")
        assertThat(values).doesNotContainKey("AAPS.OmnipodDash.pod_state")
        assertThat(values).doesNotContainKey("nsclient_token")
        assertThat(values).containsEntry("ns_upload", "false")
        assertThat(values).containsEntry("aps_mode", "CLOSED")
    }

    @Test
    fun `the import applies the filtered settings only`() = runBlocking {
        val stock = mock<ImportExportPrefsImpl>()
        whenever(stock.executeImport(any(), any())).thenReturn(ImportExportPrefs.ImportOutcome(changed = 1))
        val outcome = KusiTestImportExportPrefs(stock, logger).executeImport(prefs, keepPumpSettings = false)

        val captor = argumentCaptor<Prefs>()
        verify(stock).executeImport(captor.capture(), eq(false))
        assertFiltered(captor.firstValue.values)
        assertThat(captor.firstValue.metadata).isSameInstanceAs(metadata)
        assertThat(outcome.changed).isEqualTo(1)
    }

    @Test
    fun `the preview and the decrypted file show the filtered settings`() {
        val stock = mock<ImportExportPrefsImpl>()
        whenever(stock.previewImport(any(), any())).thenReturn(ImportExportPrefs.ImportOutcome())
        val file = mock<PrefsFile>()
        whenever(stock.decryptImportFile(file, "pw")).thenReturn(ImportDecryptResult.Success(prefs, importOk = true, importPossible = true))
        val decorator = KusiTestImportExportPrefs(stock, logger)

        decorator.previewImport(prefs, keepPumpSettings = true)
        val captor = argumentCaptor<Prefs>()
        verify(stock).previewImport(captor.capture(), eq(true))
        assertFiltered(captor.firstValue.values)

        val decrypted = decorator.decryptImportFile(file, "pw") as ImportDecryptResult.Success
        assertFiltered(decrypted.prefs.values)
    }

    @Test
    fun `a wrong password is passed through unchanged`() {
        val stock = mock<ImportExportPrefsImpl>()
        val file = mock<PrefsFile>()
        whenever(stock.decryptImportFile(file, "bad")).thenReturn(ImportDecryptResult.WrongPassword)

        assertThat(KusiTestImportExportPrefs(stock, logger).decryptImportFile(file, "bad")).isEqualTo(ImportDecryptResult.WrongPassword)
    }

    @Test
    fun `the settings export never goes to the cloud`() {
        val stock = mock<ImportExportPrefsImpl>()
        whenever(stock.getExportConfig()).thenReturn(
            ExportConfig(
                isCloudActive = true, isCloudError = false, hasCloudCredentials = true, settingsLocal = true, settingsCloud = true,
                logEmail = false, logCloud = false, csvLocal = true, csvCloud = false, cloudDisplayName = "Drive"
            )
        )
        val decorator = KusiTestImportExportPrefs(stock, logger)

        decorator.setSettingsCloudEnabled(true)
        verify(stock).setSettingsCloudEnabled(false)
        assertThat(decorator.getExportConfig().settingsCloud).isFalse()
        assertThat(decorator.getExportConfig().settingsLocal).isTrue()
    }

    @Test
    fun `switching on a forbidden plugin or a real pump is refused before the stock ConfigBuilder`() {
        val stock = mock<ConfigBuilderImpl>()
        val builder = KusiTestConfigBuilder(stock, mock(), mock(), logger)
        val nsClient = NSClientV3Plugin()
        val dash = OmnipodDashPumpPlugin()

        builder.performPluginSwitch(nsClient, true, PluginType.SYNC)
        assertThat(builder.requestPluginSwitch(nsClient, true, PluginType.SYNC)).isEqualTo(KusiTestConfigBuilder.REFUSED)
        builder.confirmPumpPluginSwitch(dash, true, PluginType.PUMP)
        assertThat(builder.requestPluginSwitch(dash, true, PluginType.PUMP)).isEqualTo(KusiTestConfigBuilder.REFUSED)

        verifyNoInteractions(stock)
    }

    @Test
    fun `switching off, and switching the loop plugins and the virtual pump, goes to the stock ConfigBuilder`() {
        val stock = mock<ConfigBuilderImpl>()
        val builder = KusiTestConfigBuilder(stock, mock(), mock(), logger)
        val nsClient = NSClientV3Plugin()
        val virtual = VirtualPumpPlugin()
        val bg = XdripSourcePlugin()

        builder.performPluginSwitch(nsClient, false, PluginType.SYNC)
        builder.requestPluginSwitch(virtual, true, PluginType.PUMP)
        builder.performPluginSwitch(bg, true, PluginType.BGSOURCE)

        verify(stock).performPluginSwitch(nsClient, false, PluginType.SYNC)
        verify(stock).requestPluginSwitch(virtual, true, PluginType.PUMP)
        verify(stock).performPluginSwitch(bg, true, PluginType.BGSOURCE)
    }

    @Test
    fun `the interlock runs before ConfigBuilder starts the plugins`() {
        val stock = mock<ConfigBuilderImpl>()
        val jobs = listOf(Job())
        whenever(stock.initialize()).thenReturn(jobs)
        val interlock = mock<KusiTestInterlock>()
        val banner = mock<KusiTestBanner>()

        val result = KusiTestConfigBuilder(stock, interlock, banner, logger).initialize()

        assertThat(result).isSameInstanceAs(jobs)
        inOrder(interlock, banner, stock) {
            verify(interlock).apply()
            verify(banner).start()
            verify(stock).initialize()
        }
    }

    @Test
    fun `the interlock runs again before an import is applied`() = runBlocking {
        val stock = mock<ConfigBuilderImpl>()
        val interlock = mock<KusiTestInterlock>()

        KusiTestConfigBuilder(stock, interlock, mock(), logger).applyConfiguration()

        inOrder(interlock, stock) {
            verify(interlock).apply()
            verify(stock).applyConfiguration()
        }
    }

    @Test
    fun `a failing interlock stops the start`() {
        val stock = mock<ConfigBuilderImpl>()
        val interlock = mock<KusiTestInterlock>()
        whenever(interlock.apply()).thenThrow(IllegalStateException("real pump"))

        val thrown = runCatching { KusiTestConfigBuilder(stock, interlock, mock(), logger).initialize() }.exceptionOrNull()

        assertThat(thrown).isInstanceOf(IllegalStateException::class.java)
        verifyNoInteractions(stock)
    }
}
