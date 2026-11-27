package app.aaps.kusi.testapp

import app.aaps.core.data.pump.defs.PumpType
import java.io.File

/**
 * KUSI: test app. The fixed rules of the "AAPS 4 Test" build, as plain data and pure functions so each is proven by a
 * unit test (KusiTestRulesTest).
 *
 * The test build runs on the loop phone next to the real AAPS. It must never reach the pod, never send anything to
 * Nightscout, SMS numbers, the watch, the cloud or other apps, and never take over the real app's files or names.
 */
object KusiTestRules {

    const val APPLICATION_ID = "info.nightscout.androidaps.kusi4test"

    /** The only pump plugin the test build may contain. The drivers are left out by the init script. */
    val ALLOWED_PUMP_PLUGINS = setOf("VirtualPumpPlugin")

    /**
     * Plugins forced off, by class simple name (the name ConfigBuilder stores them under). Every one of them talks to the
     * world outside this app: Nightscout (upload, remote control), SMS (commands, alerts), Tidepool, Open Humans, the
     * xDrip and Tizen broadcasts, Garmin (local HTTP server on a fixed port) and the watch.
     */
    val FORBIDDEN_PLUGINS = setOf(
        "NSClientV3Plugin",
        "SmsCommunicatorPlugin",
        "TidepoolPlugin",
        "OpenHumansUploaderPlugin",
        "XdripPlugin",
        "TizenPlugin",
        "GarminPlugin",
        "WearPlugin"
    )

    /** Keys removed from an imported settings file because they carry a secret, a contact or the real app's folder. */
    val STRIPPED_KEYS = setOf(
        // Nightscout connection (a 3.4 export holds the URL, the API secret and the token)
        "nsclientinternal_url",
        "nsclientinternal_api_secret",
        "nsclient_token",
        "ns_wifi_ssids",
        // SMS communicator: phone numbers and the authenticator secret
        "smscommunicator_allowednumbers",
        "smscommunicator_otp_password",
        "smscommunicator_otp_secret",
        "smscommunicator_remotecommandsallowed",
        // The real app's AAPS directory (a content URI of its own folder, Documents/AAPS)
        "aaps_directory"
    )

    /**
     * Key prefixes removed from an import: Tidepool and Open Humans logins, NS remote-control pairing, the pump-sync
     * queue of unconfirmed pod events ("pump_sync_storage_bolus" in 3.4, "pump_sync_storage_bolus_json" in 4.x) and the
     * Google Drive login and folder of the real app.
     */
    val STRIPPED_PREFIXES = listOf("tidepool_", "openhumans_", "nsclient_control_", "pump_sync_storage_", "google_drive_")

    /**
     * Words that mark a pump driver key (case ignored): the pod state with its pairing keys ("AAPS.OmnipodDash.pod_state"),
     * pod and pump options of every driver. The 4.x import would already drop most of them because the driver modules are
     * not in this build, so their keys cannot be resolved; this is the second line.
     */
    val PUMP_DRIVER_WORDS = listOf(
        "omnipod", "pod_state", "rileylink", "medtronic", "medtrum", "danar", "danars", "dana_", "insight", "combo",
        "diaconn", "eopatch", "equil", "carelevo"
    )

    /** ConfigBuilder stores the plugin selection as ConfigBuilder_Enabled_<TYPE>_<ClassName>. */
    const val CONFIG_BUILDER_PREFIX = "ConfigBuilder_Enabled_"

    const val VIRTUAL_PUMP_TYPE_KEY = "virtualpump_type"

    /**
     * The virtual pump type that behaves like the real pump an export selects (bolus and TBR steps, limits), so the test
     * app rounds SMBs and TBRs as the real loop does. Only the pump of the loop phone.
     */
    val VIRTUAL_PUMP_TYPE_FOR = mapOf("OmnipodDashPumpPlugin" to PumpType.OMNIPOD_DASH.description)

    /**
     * Written over whatever the import says, and again at every start (see KusiTestInterlock). Never stripped: they are
     * overwritten anyway. No cloud anywhere: the Google Drive folders are the real app's too.
     */
    val FORCED_VALUES = mapOf(
        "ns_upload" to "false",
        "ns_allow_client_control" to "false",
        "enable_fabric2" to "false",
        "export_settings_cloud_enabled" to "false",
        "export_all_cloud_enabled" to "false",
        "export_log_cloud_enabled" to "false",
        "export_csv_cloud_enabled" to "false",
        "google_drive_storage_type" to "local"
    )

    class ImportFilterResult(val values: Map<String, String>, val removed: List<String>)

    /**
     * The imported values without pump selection, pump driver keys, secrets, the real app's folder and the forbidden
     * plugins' switches; with the forced values, and with the virtual pump type that matches the export's real pump.
     */
    fun filterImport(values: Map<String, String>): ImportFilterResult {
        val removed = values.keys.filter { isStrippedOnImport(it) }.sorted()
        val removedSet = removed.toSet()
        val pumpType = selectedPumpPlugin(values)?.let { VIRTUAL_PUMP_TYPE_FOR[it] }
        val kept = values.filterKeys { it !in removedSet } + FORCED_VALUES +
            (if (pumpType != null) mapOf(VIRTUAL_PUMP_TYPE_KEY to pumpType) else emptyMap())
        return ImportFilterResult(kept, removed)
    }

    /** The class name of the pump the export selects, if any. */
    fun selectedPumpPlugin(values: Map<String, String>): String? =
        values.entries.firstOrNull { it.key.startsWith(CONFIG_BUILDER_PREFIX + "PUMP_") && it.value.equals("true", ignoreCase = true) }
            ?.key?.removePrefix(CONFIG_BUILDER_PREFIX + "PUMP_")

    fun isStrippedOnImport(key: String): Boolean {
        if (key in FORCED_VALUES) return false
        if (key in STRIPPED_KEYS) return true
        if (STRIPPED_PREFIXES.any { key.startsWith(it) }) return true
        if (key.startsWith(CONFIG_BUILDER_PREFIX)) {
            val typeAndClass = key.removePrefix(CONFIG_BUILDER_PREFIX)
            // every pump selection, the virtual pump's too: the virtual pump is selected because it is the only one
            if (typeAndClass.startsWith("PUMP_")) return true
            if (FORBIDDEN_PLUGINS.any { typeAndClass.endsWith("_$it") }) return true
            return false
        }
        val lower = key.lowercase()
        return PUMP_DRIVER_WORDS.any { lower.contains(it) }
    }

    /** The pump plugins that must not be in this build. Empty is the only safe answer. */
    fun unexpectedPumps(pumpPluginClassNames: Collection<String>): List<String> =
        pumpPluginClassNames.filter { it !in ALLOWED_PUMP_PLUGINS }.sorted()

    /**
     * Whether ConfigBuilder must refuse to switch a plugin on: a forbidden plugin, or any pump but the virtual one. The
     * enforcement on a forbidden plugin only makes it report itself off; switching it on would still run its onStart.
     */
    fun isSwitchOnRefused(className: String, type: String): Boolean =
        className in FORBIDDEN_PLUGINS || (type == "PUMP" && className !in ALLOWED_PUMP_PLUGINS)

    /** The ConfigBuilder key of a plugin, as ConfigBuilderImpl.composedKeyFor builds it. */
    fun configBuilderKey(type: String, className: String): String = "${type}_$className"

    // ---- Files ----

    /** The word the test app's AAPS directory must have in its name before the test app writes anything there. */
    const val TEST_FOLDER_WORD = "test"

    /** The folder the README tells the owner to pick (any folder with "test" in its name is accepted). */
    const val SUGGESTED_TEST_FOLDER = "Documents/AAPS4Test"

    /** The end of every settings export file name of the test app ("2026-11-27_140501_full_kusi4test.json"). */
    const val EXPORT_FILE_SUFFIX = "_kusi4test"

    /**
     * Whether the AAPS directory of the test app (as FileListProvider.directoryPath shows it: "Documents/AAPS4Test",
     * "1234-5678:AAPS_test", or a raw URI) is a test folder: its last part has "test" in it, case ignored. The real app's
     * "Documents/AAPS" is not, so the test app never writes there, even when the owner points it there to import.
     */
    fun isTestFolder(directoryPath: String?): Boolean {
        if (directoryPath.isNullOrBlank()) return false
        val last = directoryPath.trimEnd('/', ':').split('/', ':').lastOrNull().orEmpty()
        return last.contains(TEST_FOLDER_WORD, ignoreCase = true)
    }

    /** The settings export name without extension, as FileListProviderImpl builds it, with [EXPORT_FILE_SUFFIX]. */
    fun exportFileName(timestamp: String, flavor: String): String = "${timestamp}_$flavor$EXPORT_FILE_SUFFIX"

    /** The engineering-mode APS result folder: Documents/AAPS_kusi4test/results instead of the fixed Documents/AAPS/results. */
    fun testResultPath(realResultPath: File): File = File(realResultPath.parentFile?.parentFile, "AAPS$EXPORT_FILE_SUFFIX/results")
}
