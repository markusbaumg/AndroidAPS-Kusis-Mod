package app.aaps.kusi.whatif

import app.aaps.core.interfaces.aps.AutoIsfFactors
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.kusi.whatif.engine.AapsInternals
import app.aaps.kusi.whatif.engine.PluginHost
import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every reflection point of AapsInternals (DESIGN 4.4) still exists with the type route A relies on. */
class ReflectionPointsTest {

    @Test
    fun privateFieldsOfThePlugin() {
        assertTrue(List::class.java.isAssignableFrom(AapsInternals.consoleErrorField.type), "consoleError type ${AapsInternals.consoleErrorField.type}")
        assertTrue(List::class.java.isAssignableFrom(AapsInternals.consoleLogField.type), "consoleLog type ${AapsInternals.consoleLogField.type}")
        assertEquals(AutoIsfFactors::class.java, AapsInternals.autoIsfFactorsField.type)
        val host = PluginHost()
        AapsInternals.consoleError(host.plugin).add("x")
        AapsInternals.reset(host.plugin)
        assertTrue(AapsInternals.consoleError(host.plugin).isEmpty())
        assertTrue(AapsInternals.consoleLog(host.plugin).isEmpty())
        assertEquals(AutoIsfFactors(1.0, 1.0, 1.0, 1.0, 1.0), AapsInternals.factors(host.plugin))
    }

    @Test
    fun activitySensitivityRatioIsAStaticFunctionReturningDouble() {
        val m = AapsInternals.activitySensitivityRatioMethod
        assertTrue(Modifier.isStatic(m.modifiers))
        assertEquals(Double::class.javaPrimitiveType, m.returnType)
        // neutral activity keeps the autosens ratio inside the limits
        val r = AapsInternals.activitySensitivityRatio(1.0, 0.7, true, 1.2)
        assertTrue(r.isFinite())
    }

    @Test
    fun pluginStateCanBeEnabled() {
        val f = AapsInternals.pluginStateField
        assertEquals(PluginBase::class.java, f.declaringClass)
        assertTrue(f.type.isEnum && f.type.enumConstants.any { (it as Enum<*>).name == "ENABLED" })
        val host = PluginHost()
        AapsInternals.enable(host.plugin)
        assertEquals("ENABLED", (f.get(host.plugin) as Enum<*>).name)
    }
}
