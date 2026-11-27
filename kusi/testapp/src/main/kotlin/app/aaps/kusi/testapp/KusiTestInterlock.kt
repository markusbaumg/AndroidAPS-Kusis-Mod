package app.aaps.kusi.testapp

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.plugin.EnforcedState
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.keys.BooleanComposedKey
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.BooleanNonKey
import app.aaps.core.keys.StringKey
import app.aaps.core.keys.StringNonKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.implementation.maintenance.cloud.StorageTypes
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/**
 * KUSI: test app. The interlock of the "AAPS 4 Test" build. [apply] runs before ConfigBuilder starts any plugin (at app
 * start) and again before it re-reads the configuration (after a settings import), see [KusiTestConfigBuilder]:
 *
 * - a pump plugin other than the virtual pump stops the app start (fail closed, the build is wrong);
 * - the plugins that talk to the outside world ([KusiTestRules.FORBIDDEN_PLUGINS]) are forced off and hidden, and their
 *   stored switches are set to off. The stored switch is what keeps ConfigBuilder from starting them: the enforcement
 *   alone only makes a plugin report itself off, PluginBase.setPluginEnabled would still run its onStart. Switching one
 *   on later is refused by [KusiTestConfigBuilder];
 * - Nightscout upload, client control, SMS numbers and remote commands, Firebase, every cloud export and the cloud
 *   storage type are written off. Written at every start, so a value that came in some other way does not survive a
 *   restart.
 *
 * Simple mode (the default of a fresh install, unless an import turns it off): there Preferences.get answers the
 * defaults for keys that are "defaulted by simple mode", whatever is stored. Client control (HardenedMode) then reads
 * on, and Nightscout upload with it, although both are stored off. That does not open a way out: NSClientV3 is never
 * started (stored switch off, switch refused) and has no URL or token (stripped on import). Firebase reads the raw
 * store, so its stored off holds in simple mode too (KusiTestEffectiveValuesTest shows both).
 */
@SingleIn(AppScope::class)
@Inject
class KusiTestInterlock(
    private val activePlugin: ActivePlugin,
    private val preferences: Preferences,
    private val aapsLogger: AAPSLogger
) {

    private val enforced = mutableSetOf<String>()

    /** The class names of the plugins this interlock has forced off, for the tests and the log. */
    val forcedOff: Set<String> get() = synchronized(enforced) { enforced.toSet() }

    fun apply() {
        val plugins = activePlugin.getPluginsList()
        checkPumps(plugins)
        for (plugin in plugins) {
            val className = plugin::class.simpleName ?: continue
            if (className !in KusiTestRules.FORBIDDEN_PLUGINS) continue
            val first = synchronized(enforced) { enforced.add(className) }
            if (first) plugin.pluginDescription.enforce(EnforcedState.Disabled, TextRef.Literal(REASON))
            preferences.put(BooleanComposedKey.ConfigBuilderEnabled, KusiTestRules.configBuilderKey(plugin.getType().name, className), value = false)
        }
        preferences.put(BooleanKey.NsClientUploadData, false)
        preferences.put(BooleanKey.HardenedMode, false)
        preferences.put(BooleanKey.SmsAllowRemoteCommands, false)
        preferences.put(StringKey.SmsAllowedNumbers, "")
        preferences.put(BooleanKey.MaintenanceEnableFabric, false)
        preferences.put(BooleanNonKey.ExportSettingsCloudEnabled, false)
        preferences.put(BooleanNonKey.ExportAllCloudEnabled, false)
        preferences.put(BooleanNonKey.ExportLogCloudEnabled, false)
        preferences.put(BooleanNonKey.ExportCsvCloudEnabled, false)
        @Suppress("DEPRECATION")
        preferences.put(StringNonKey.GoogleDriveStorageType, StorageTypes.LOCAL)
        aapsLogger.info(LTag.CORE, "KUSI test app: interlock applied, forced off: ${forcedOff.sorted()}")
    }

    private fun checkPumps(plugins: List<PluginBase>) {
        val pumps = plugins.filter { it.getType() == PluginType.PUMP }.mapNotNull { it::class.simpleName }
        val unexpected = KusiTestRules.unexpectedPumps(pumps)
        check(unexpected.isEmpty()) { "KUSI test app: real pump drivers in the test build: $unexpected. Build it with make build-test only." }
        check(pumps.isNotEmpty()) { "KUSI test app: no virtual pump in the test build" }
    }

    companion object {

        const val REASON = "AAPS 4 Test: off in the test build (it must not reach Nightscout, SMS, the watch or other apps)"
    }
}
