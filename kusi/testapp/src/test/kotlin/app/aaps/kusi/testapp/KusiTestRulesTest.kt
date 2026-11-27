package app.aaps.kusi.testapp

import app.aaps.core.data.pump.defs.PumpType
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.BooleanNonKey
import app.aaps.core.keys.DoubleKey
import app.aaps.core.keys.DoubleNonKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.IntNonKey
import app.aaps.core.keys.LongNonKey
import app.aaps.core.keys.StringKey
import app.aaps.core.keys.StringNonKey
import app.aaps.core.keys.UnitDoubleKey
import app.aaps.implementation.maintenance.cloud.StorageTypes
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

class KusiTestRulesTest {

    /** Key names as a 3.4.2.6 kusi export of the loop phone has them (Dash, Nightscout, SMS). Values are made up. */
    private val export34 = mapOf(
        "ConfigBuilder_Enabled_PUMP_OmnipodDashPumpPlugin" to "true",
        "ConfigBuilder_Enabled_PUMP_VirtualPumpPlugin" to "false",
        "ConfigBuilder_Enabled_APS_OpenAPSAutoISFPlugin" to "true",
        "ConfigBuilder_Enabled_SENSITIVITY_SensitivityOref1Plugin" to "true",
        "ConfigBuilder_Enabled_BGSOURCE_XdripSourcePlugin" to "true",
        "ConfigBuilder_Enabled_SYNC_NSClientV3Plugin" to "true",
        "ConfigBuilder_Enabled_GENERAL_SmsCommunicatorPlugin" to "true",
        "ConfigBuilder_Enabled_SYNC_WearPlugin" to "true",
        "ConfigBuilder_Enabled_SYNC_XdripPlugin" to "true",
        "AAPS.OmnipodDash.pod_state" to "{\"ltk\":\"00ff\",\"address\":\"AA:BB\"}",
        "OmnipodDashPodActivated" to "123",
        "AAPS.Omnipod.Dash.use_bonding" to "true",
        "AAPS.Omnipod.bolus_beeps_enabled" to "false",
        "AAPS.Omnipod.low_reservoir_alert_units" to "20",
        "pump_sync_storage_bolus" to "[]",
        "pump_sync_storage_tbr" to "[]",
        "nsclientinternal_url" to "https://ns.example.invalid",
        "nsclientinternal_api_secret" to "secretsecretsecret",
        "nsclient_token" to "aaps-0123456789abcdef",
        "ns_upload" to "true",
        "ns_allow_client_control" to "true",
        "enable_fabric2" to "true",
        "smscommunicator_allowednumbers" to "+41790000000;+41790000001",
        "smscommunicator_remotecommandsallowed" to "true",
        "smscommunicator_otp_password" to "1234",
        "tidepool_username" to "someone",
        "openhumans_access_token" to "token",
        "aps_mode" to "CLOSED",
        "openapsma_max_iob" to "6.0",
        "virtualpump_type" to "Generic AAPS",
        "aaps_directory" to "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FAAPS",
        "google_drive_storage_type" to "google_drive",
        "google_drive_refresh_token" to "1//refresh",
        "google_drive_folder_id" to "folder",
        "xdripstatus_detailediob" to "true",
        "master_password" to "hash"
    )

    @Test
    fun `a 3_4 export loses pump selection, pod state, secrets and the forbidden plugins`() {
        val result = KusiTestRules.filterImport(export34)

        assertThat(result.removed).containsExactly(
            "AAPS.Omnipod.Dash.use_bonding",
            "AAPS.Omnipod.bolus_beeps_enabled",
            "AAPS.Omnipod.low_reservoir_alert_units",
            "AAPS.OmnipodDash.pod_state",
            "ConfigBuilder_Enabled_GENERAL_SmsCommunicatorPlugin",
            "ConfigBuilder_Enabled_PUMP_OmnipodDashPumpPlugin",
            "ConfigBuilder_Enabled_PUMP_VirtualPumpPlugin",
            "ConfigBuilder_Enabled_SYNC_NSClientV3Plugin",
            "ConfigBuilder_Enabled_SYNC_WearPlugin",
            "ConfigBuilder_Enabled_SYNC_XdripPlugin",
            "OmnipodDashPodActivated",
            "aaps_directory",
            "google_drive_folder_id",
            "google_drive_refresh_token",
            "nsclient_token",
            "nsclientinternal_api_secret",
            "nsclientinternal_url",
            "openhumans_access_token",
            "pump_sync_storage_bolus",
            "pump_sync_storage_tbr",
            "smscommunicator_allowednumbers",
            "smscommunicator_otp_password",
            "smscommunicator_remotecommandsallowed",
            "tidepool_username"
        ).inOrder()
        result.removed.forEach { assertThat(result.values).doesNotContainKey(it) }
    }

    @Test
    fun `the loop settings of the export are kept`() {
        val values = KusiTestRules.filterImport(export34).values
        assertThat(values).containsEntry("ConfigBuilder_Enabled_APS_OpenAPSAutoISFPlugin", "true")
        assertThat(values).containsEntry("ConfigBuilder_Enabled_SENSITIVITY_SensitivityOref1Plugin", "true")
        assertThat(values).containsEntry("ConfigBuilder_Enabled_BGSOURCE_XdripSourcePlugin", "true")
        assertThat(values).containsEntry("aps_mode", "CLOSED")
        assertThat(values).containsEntry("openapsma_max_iob", "6.0")
        assertThat(values).containsEntry("xdripstatus_detailediob", "true")
        assertThat(values).containsEntry("master_password", "hash")
    }

    @Test
    fun `upload, client control, Firebase and every cloud export are written off even when the file has no such key`() {
        for (input in listOf(export34, emptyMap())) {
            val values = KusiTestRules.filterImport(input).values
            assertThat(values).containsEntry("ns_upload", "false")
            assertThat(values).containsEntry("ns_allow_client_control", "false")
            assertThat(values).containsEntry("enable_fabric2", "false")
            assertThat(values).containsEntry("export_settings_cloud_enabled", "false")
            assertThat(values).containsEntry("export_all_cloud_enabled", "false")
            assertThat(values).containsEntry("export_log_cloud_enabled", "false")
            assertThat(values).containsEntry("export_csv_cloud_enabled", "false")
            assertThat(values).containsEntry("google_drive_storage_type", "local")
        }
    }

    @Test
    fun `a Dash export gives the virtual pump the Dash type, so SMB and TBR steps match the real loop`() {
        assertThat(KusiTestRules.filterImport(export34).values).containsEntry("virtualpump_type", PumpType.OMNIPOD_DASH.description)
        assertThat(PumpType.getByDescription(KusiTestRules.VIRTUAL_PUMP_TYPE_FOR.getValue("OmnipodDashPumpPlugin"))).isEqualTo(PumpType.OMNIPOD_DASH)
    }

    @Test
    fun `without a Dash selection the virtual pump type of the file is kept`() {
        val virtualOnly = mapOf("ConfigBuilder_Enabled_PUMP_VirtualPumpPlugin" to "true", "virtualpump_type" to "Accu-Chek Combo")
        assertThat(KusiTestRules.filterImport(virtualOnly).values).containsEntry("virtualpump_type", "Accu-Chek Combo")
        val dashOff = mapOf("ConfigBuilder_Enabled_PUMP_OmnipodDashPumpPlugin" to "false", "virtualpump_type" to "Generic AAPS")
        assertThat(KusiTestRules.filterImport(dashOff).values).containsEntry("virtualpump_type", "Generic AAPS")
        assertThat(KusiTestRules.filterImport(emptyMap()).values).doesNotContainKey("virtualpump_type")
    }

    @Suppress("DEPRECATION") // GoogleDriveStorageType
    @Test
    fun `the forced values use the real key names`() {
        assertThat(KusiTestRules.FORCED_VALUES.keys).containsExactly(
            BooleanKey.NsClientUploadData.key,
            BooleanKey.HardenedMode.key,
            BooleanKey.MaintenanceEnableFabric.key,
            BooleanNonKey.ExportSettingsCloudEnabled.key,
            BooleanNonKey.ExportAllCloudEnabled.key,
            BooleanNonKey.ExportLogCloudEnabled.key,
            BooleanNonKey.ExportCsvCloudEnabled.key,
            StringNonKey.GoogleDriveStorageType.key
        )
        assertThat(KusiTestRules.FORCED_VALUES).containsEntry(StringNonKey.GoogleDriveStorageType.key, StorageTypes.LOCAL)
        assertThat(KusiTestRules.STRIPPED_KEYS).containsAtLeast(
            StringKey.NsClientUrl.key, StringKey.NsClientApiSecret.key, StringKey.NsClientAccessToken.key,
            StringKey.SmsAllowedNumbers.key, StringKey.SmsOtpPassword.key, StringNonKey.SmsOtpSecret.key,
            BooleanKey.SmsAllowRemoteCommands.key, StringKey.AapsDirectoryUri.key
        )
        assertThat(KusiTestRules.VIRTUAL_PUMP_TYPE_KEY).isEqualTo(StringKey.VirtualPumpType.key)
    }

    /** Over-stripping would silently lose settings: of all core keys only secrets, SMS, pairing and the pump queue go. */
    @Test
    fun `of the core keys only the intended ones are stripped`() {
        val coreKeys = BooleanKey.entries.map { it.key } + BooleanNonKey.entries.map { it.key } + IntKey.entries.map { it.key } +
            IntNonKey.entries.map { it.key } + LongNonKey.entries.map { it.key } + DoubleKey.entries.map { it.key } +
            DoubleNonKey.entries.map { it.key } + StringKey.entries.map { it.key } + StringNonKey.entries.map { it.key } +
            UnitDoubleKey.entries.map { it.key }
        val stripped = coreKeys.filter { KusiTestRules.isStrippedOnImport(it) }
        val unexpected = stripped.filterNot {
            it in KusiTestRules.STRIPPED_KEYS || it.startsWith("nsclient_control_") || it.startsWith("pump_sync_storage_") ||
                it.startsWith("google_drive_")
        }
        assertThat(unexpected).isEmpty()
        assertThat(stripped).contains(StringKey.NsClientAccessToken.key)
        assertThat(stripped).contains(StringNonKey.NsClientControlMasterSecretEnc.key)
    }

    @Test
    fun `filtering twice gives the same result`() {
        val once = KusiTestRules.filterImport(export34).values
        val twice = KusiTestRules.filterImport(once)
        assertThat(twice.values).isEqualTo(once)
        assertThat(twice.removed).isEmpty()
    }

    @Test
    fun `only the virtual pump is an expected pump`() {
        assertThat(KusiTestRules.unexpectedPumps(listOf("VirtualPumpPlugin"))).isEmpty()
        assertThat(KusiTestRules.unexpectedPumps(listOf("VirtualPumpPlugin", "OmnipodDashPumpPlugin", "DanaRSPlugin")))
            .containsExactly("DanaRSPlugin", "OmnipodDashPumpPlugin").inOrder()
    }

    @Test
    fun `the ConfigBuilder key is built like ConfigBuilderImpl does`() {
        assertThat(KusiTestRules.configBuilderKey("SYNC", "NSClientV3Plugin")).isEqualTo("SYNC_NSClientV3Plugin")
    }

    @Test
    fun `switching on a forbidden plugin or a real pump is refused, the loop plugins are not`() {
        for (name in KusiTestRules.FORBIDDEN_PLUGINS) assertThat(KusiTestRules.isSwitchOnRefused(name, "SYNC")).isTrue()
        assertThat(KusiTestRules.isSwitchOnRefused("SmsCommunicatorPlugin", "GENERAL")).isTrue()
        assertThat(KusiTestRules.isSwitchOnRefused("OmnipodDashPumpPlugin", "PUMP")).isTrue()
        assertThat(KusiTestRules.isSwitchOnRefused("VirtualPumpPlugin", "PUMP")).isFalse()
        assertThat(KusiTestRules.isSwitchOnRefused("OpenAPSAutoISFPlugin", "APS")).isFalse()
        assertThat(KusiTestRules.isSwitchOnRefused("XdripSourcePlugin", "BGSOURCE")).isFalse()
    }

    @Test
    fun `only a folder with test in its name is a test folder`() {
        for (path in listOf("Documents/AAPS4Test", "Documents/aaps_test", "Documents/AAPS/test", "1234-5678:AAPS-TEST", "Documents/AAPS4Test/"))
            assertThat(KusiTestRules.isTestFolder(path)).isTrue()
        // the real app's folder, its parents, nothing chosen, and a test folder ABOVE a real one
        for (path in listOf("Documents/AAPS", "Documents", "/", "", null, "1234-5678:AAPS", "Documents/test/AAPS"))
            assertThat(KusiTestRules.isTestFolder(path)).isFalse()
    }

    @Test
    fun `a test export is named so that any import list shows it as a test file`() {
        assertThat(KusiTestRules.exportFileName("2026-11-27_140501", "full")).isEqualTo("2026-11-27_140501_full_kusi4test")
    }

    @Test
    fun `the APS results go to a test folder next to the real one`() {
        val real = File("/storage/emulated/0/Documents/AAPS", File.separator + "results")
        assertThat(KusiTestRules.testResultPath(real).path).isEqualTo("/storage/emulated/0/Documents/AAPS_kusi4test/results")
    }
}
