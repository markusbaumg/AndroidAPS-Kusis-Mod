package app.aaps.kusi

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.plugin.EnforcedState
import app.aaps.kusi.dbexport.KusiDbExportPlugin
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * KUSI: db-export. The Database copy plugin reaches the real app graph under 256 with its screen, always on, with no
 * settings screen (so the kusi part of the Settings list stays as it is); the module is wired in by one include and
 * one dependency (KUSI_PATCHES.md, track db-export). Built like [CalmHomeHookTest]: its own [KusiTestGraph], sources
 * found from this class's own location, the plugin matched by class name.
 */
class KusiDbExportGraphTest {

    @Test
    fun `the Database copy plugin is contributed under 256 with a screen and no settings`() {
        KusiTestGraph().use { graph ->
            val plugin = graph.root.contributedPlugins[256]
            assertThat(plugin).isNotNull()
            assertThat(plugin!!.javaClass.name).isEqualTo(KusiDbExportPlugin::class.java.name)
            assertThat(plugin.getType()).isEqualTo(PluginType.GENERAL)
            assertThat(plugin.enforcedState()).isEqualTo(EnforcedState.Enabled)
            assertThat(plugin.hasComposeContent()).isTrue()
            assertThat(plugin.getPreferenceScreenContent()).isNull()
            // the stock router opens a plugin screen by `plugin::class.simpleName`, which Calm home's More row sends
            assertThat(plugin::class.simpleName).isEqualTo("KusiDbExportPlugin")
            // and no other plugin answers to that name
            assertThat(graph.root.contributedPlugins.values.count { it::class.simpleName == "KusiDbExportPlugin" }).isEqualTo(1)
        }
    }

    @Test
    fun `the module is wired in by one include and one dependency`() {
        assertThat(findSource("settings.gradle").readText()).contains("include ':kusi:dbexport' // KUSI: db-export")
        assertThat(findSource("app/build.gradle.kts").readText()).contains("implementation(project(\":kusi:dbexport\")) // KUSI: db-export")
    }

    /** as in [CalmHomeHookTest]: from this class's location, then from the working directory, up to the file */
    private fun findSource(path: String): File {
        val starts = listOfNotNull(
            runCatching { File(KusiDbExportGraphTest::class.java.protectionDomain.codeSource.location.toURI()) }.getOrNull(),
            File("").absoluteFile
        )
        for (start in starts) {
            var dir: File? = start
            while (dir != null) {
                val f = File(dir, path)
                if (f.isFile) return f
                val inModule = File(dir, path.removePrefix("app/"))
                if (dir.name == "app" && inModule.isFile) return inModule
                dir = dir.parentFile
            }
        }
        error("Cannot locate $path from ${starts.joinToString { it.path }}")
    }
}
