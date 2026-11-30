package app.aaps.kusi.whatif.engine

import app.aaps.core.interfaces.aps.AutoIsfFactors
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * The only class that uses reflection on AAPS code (DESIGN 4.4). Each point is named here once, so an AAPS
 * upgrade that renames or retypes one breaks loudly in ReflectionPointsTest instead of quietly diverging:
 *
 * - the private fields `consoleError`, `consoleLog` and `autoIsfFactors` of OpenAPSAutoISFPlugin, which
 *   invoke() resets at the start of every run (route A resets them the same way);
 * - the `internal` top-level function `activitySensitivityRatio(Double, Double, Boolean, Double)` in
 *   ActivitySensitivity.kt, which the copied invoke() glue calls;
 * - `PluginBase.state` (oracle only: the real invoke() returns early unless the plugin is enabled).
 */
object AapsInternals {

    const val PLUGIN_CLASS = "app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin"
    const val ACTIVITY_SENSITIVITY_CLASS = "app.aaps.plugins.aps.openAPSAutoISF.ActivitySensitivityKt"

    private fun pluginField(name: String): Field = OpenAPSAutoISFPlugin::class.java.getDeclaredField(name).apply { isAccessible = true }

    val consoleErrorField: Field by lazy { pluginField("consoleError") }
    val consoleLogField: Field by lazy { pluginField("consoleLog") }
    val autoIsfFactorsField: Field by lazy { pluginField("autoIsfFactors") }

    val activitySensitivityRatioMethod: Method by lazy {
        Class.forName(ACTIVITY_SENSITIVITY_CLASS)
            .getDeclaredMethod("activitySensitivityRatio", Double::class.javaPrimitiveType, Double::class.javaPrimitiveType, Boolean::class.javaPrimitiveType, Double::class.javaPrimitiveType)
            .apply { isAccessible = true }
    }

    val pluginStateField: Field by lazy { PluginBase::class.java.getDeclaredField("state").apply { isAccessible = true } }

    /** What invoke() does at the start of a run: empty console lists, all factors neutral. */
    fun reset(plugin: OpenAPSAutoISFPlugin) {
        consoleErrorField.set(plugin, mutableListOf<String>())
        consoleLogField.set(plugin, mutableListOf<String>())
        autoIsfFactorsField.set(plugin, AutoIsfFactors(acceIsf = 1.0, bgIsf = 1.0, ppIsf = 1.0, duraIsf = 1.0, finalIsf = 1.0))
    }

    @Suppress("UNCHECKED_CAST")
    fun consoleError(plugin: OpenAPSAutoISFPlugin): MutableList<String> = consoleErrorField.get(plugin) as MutableList<String>

    @Suppress("UNCHECKED_CAST")
    fun consoleLog(plugin: OpenAPSAutoISFPlugin): MutableList<String> = consoleLogField.get(plugin) as MutableList<String>

    fun factors(plugin: OpenAPSAutoISFPlugin): AutoIsfFactors = autoIsfFactorsField.get(plugin) as AutoIsfFactors

    fun activitySensitivityRatio(autosensRatio: Double, activityRatio: Double, activityDetected: Boolean, autosensMax: Double): Double =
        activitySensitivityRatioMethod.invoke(null, autosensRatio, activityRatio, activityDetected, autosensMax) as Double

    /** PluginBase.state = ENABLED without onStart() (setPluginEnabledBlocking would read the plugin name text). */
    fun enable(plugin: PluginBase) {
        pluginStateField.set(plugin, pluginStateField.type.enumConstants.first { (it as Enum<*>).name == "ENABLED" })
    }
}
