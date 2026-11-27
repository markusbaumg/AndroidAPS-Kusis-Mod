package app.aaps.kusi.testapp

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.configuration.ConfigBuilder
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.plugins.configuration.configBuilder.ConfigBuilderImpl
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Job

/**
 * KUSI: test app. ConfigBuilder of the test build: the stock one, with [KusiTestInterlock] run in front of the two calls
 * that start plugins from the stored configuration, and with switching on a forbidden plugin or a real pump refused.
 * Only in the test build (this module is only there).
 *
 * MainApp sets the plugin list and calls [initialize] right after it, so the interlock sees every plugin before any of
 * them starts. After a settings import ImportExportPrefsImpl calls [applyConfiguration]; the interlock runs again first,
 * so an imported switch cannot start a forbidden plugin either.
 *
 * The refusal is needed because the enforcement of the interlock only changes what isEnabled() answers:
 * PluginBase.setPluginEnabled(type, true) would still mark a forced-off plugin enabled and run its onStart. The UI does
 * not offer them (hidden, no toggle), but the setup wizard, the client-control QR scan and automations reach
 * performPluginSwitch / requestPluginSwitch through this binding.
 */
@ContributesBinding(AppScope::class, replaces = [ConfigBuilderImpl::class])
@SingleIn(AppScope::class)
@Inject
class KusiTestConfigBuilder(
    private val delegate: ConfigBuilderImpl,
    private val interlock: KusiTestInterlock,
    private val banner: KusiTestBanner,
    private val aapsLogger: AAPSLogger
) : ConfigBuilder by delegate {

    override fun initialize(): List<Job> {
        interlock.apply()
        banner.start()
        return delegate.initialize()
    }

    override suspend fun applyConfiguration() {
        interlock.apply()
        delegate.applyConfiguration()
    }

    override fun performPluginSwitch(changedPlugin: PluginBase, enabled: Boolean, type: PluginType) {
        if (refused(changedPlugin, enabled, type)) return
        delegate.performPluginSwitch(changedPlugin, enabled, type)
    }

    override fun requestPluginSwitch(plugin: PluginBase, enabled: Boolean, type: PluginType): String? {
        if (refused(plugin, enabled, type)) return REFUSED
        return delegate.requestPluginSwitch(plugin, enabled, type)
    }

    override fun confirmPumpPluginSwitch(plugin: PluginBase, enabled: Boolean, type: PluginType) {
        if (refused(plugin, enabled, type)) return
        delegate.confirmPumpPluginSwitch(plugin, enabled, type)
    }

    private fun refused(plugin: PluginBase, enabled: Boolean, type: PluginType): Boolean {
        if (!enabled) return false
        val className = plugin::class.simpleName ?: return true
        val refused = KusiTestRules.isSwitchOnRefused(className, type.name) || KusiTestRules.isSwitchOnRefused(className, plugin.getType().name)
        if (refused) aapsLogger.warn(LTag.CONFIGBUILDER, "KUSI test app: switching on $className ($type) refused")
        return refused
    }

    companion object {

        const val REFUSED = "AAPS 4 Test: this plugin cannot be switched on in the test build (only the virtual pump; no Nightscout, SMS, watch or other apps)."
    }
}
