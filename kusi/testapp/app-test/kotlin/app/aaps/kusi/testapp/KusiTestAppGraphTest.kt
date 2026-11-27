package app.aaps.kusi.testapp

import app.aaps.core.data.plugin.PluginType
import app.aaps.di.metro.testRoot
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI: test app. The app graph of the "AAPS 4 Test" build. Compiled into :app's full debug unit tests only by
 * kusi4test.init.gradle, so it runs with the test build's classpath:
 *
 *   gradle-locked.sh -I kusi/testapp/kusi4test.init.gradle :app:testFullDebugUnitTest --tests 'app.aaps.kusi.testapp.*'
 */
class KusiTestAppGraphTest {

    private val root = testRoot()

    private fun allPlugins() =
        root.contributedPlugins.values + root.contributedApsPlugins.values + root.contributedNotNsClientPlugins.values +
            root.contributedPumpDriverPlugins.values + root.openHumansMetroBridge.notNsClientPlugins.values

    @Test
    fun `no pump driver is in the test build`() {
        assertThat(root.contributedPumpDriverPlugins).isEmpty()
    }

    @Test
    fun `the virtual pump is the only pump plugin`() {
        val pumps = allPlugins().filter { it.getType() == PluginType.PUMP }.map { it::class.simpleName }
        assertThat(pumps).containsExactly("VirtualPumpPlugin")
    }

    @Test
    fun `every plugin the interlock forces off is in the build under that name`() {
        // A rename upstream would make the interlock miss it silently
        val names = allPlugins().map { it::class.simpleName }
        assertThat(names).containsAtLeastElementsIn(KusiTestRules.FORBIDDEN_PLUGINS)
    }

    @Test
    fun `ConfigBuilder and the settings import are the test build's`() {
        assertThat(root.configBuilder).isInstanceOf(KusiTestConfigBuilder::class.java)
        assertThat(root.importExportPrefs).isInstanceOf(KusiTestImportExportPrefs::class.java)
    }
}
