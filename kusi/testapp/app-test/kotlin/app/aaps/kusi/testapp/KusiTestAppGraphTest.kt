package app.aaps.kusi.testapp

import app.aaps.core.data.plugin.PluginType
import app.aaps.di.metro.AppRootGraph
import app.aaps.di.metro.testRoot
import app.aaps.settingsstore.AndroidStorage
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Answers
import org.mockito.kotlin.mock

/**
 * KUSI: test app. The app graph of the "AAPS 4 Test" build. Compiled into :app's full debug unit tests only by
 * kusi4test.init.gradle, so it runs with the test build's classpath:
 *
 *   gradle-locked.sh -I kusi/testapp/kusi4test.init.gradle :app:testFullDebugUnitTest
 *
 * Building the plugin maps constructs every plugin, and some of them write to the settings store while they are built
 * (InsulinImpl.bootstrap). testRoot() hands the graph the store mock of the FIRST test in the JVM that called it
 * (AndroidStorage.useForTests keeps the first one), and TestBase clears all inline mocks after each of its tests, so in
 * a full run that store is a dead mock by the time this class runs. [freshRoot] gives this graph a store of its own.
 */
class KusiTestAppGraphTest {

    private val root = freshRoot()

    private fun freshRoot(): AppRootGraph {
        AndroidStorage::class.java.getDeclaredField("opened").apply { isAccessible = true }.set(null, null)
        // The store type is inferred: RawPreferenceStoreScanTest reads this directory as production code (it is not under
        // src/test) and would flag a named KeyValueStore
        AndroidStorage.useForTests(mock(defaultAnswer = Answers.RETURNS_MOCKS))
        return testRoot()
    }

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
    fun `the test build's bindings replace the stock ones`() {
        assertThat(root.configBuilder).isInstanceOf(KusiTestConfigBuilder::class.java)
        assertThat(root.importExportPrefs).isInstanceOf(KusiTestImportExportPrefs::class.java)
        assertThat(root.fileListProvider).isInstanceOf(KusiTestFileListProvider::class.java)
        assertThat(root.cloudDirectoryManager).isInstanceOf(KusiTestCloudDirectoryManager::class.java)
    }
}
