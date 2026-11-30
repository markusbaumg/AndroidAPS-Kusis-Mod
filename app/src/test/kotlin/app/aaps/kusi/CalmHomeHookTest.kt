package app.aaps.kusi

import app.aaps.kusi.calmhome.CalmHomeBooleanKey
import app.aaps.kusi.calmhome.CalmHomePlugin
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * KUSI: calm home. The one hook of KUSI_PATCHES.md (track calm-home) is in place (8 marked lines since step 3), and the
 * module reaches the real app graph. A port update that drops the hook leaves the app on the stock overview without any other failure, so it is
 * caught here. Compared with collapsed whitespace, so a reformat does not break it.
 *
 * Independent of the test fork it lands in and of the tests before it (ship round, review finding e): every test builds
 * what it needs itself (its own graph, its own file reads), the sources are found from this class's own location
 * rather than the fork's working directory, and the plugin is matched by its class name, not by class identity. The
 * graph is a [KusiTestGraph] (its own settings store and application scope, closed after the lookup): built with
 * `testRoot()` it shared the store mock of the first graph in the JVM, dead once a TestBase test had cleared the mocks.
 */
class CalmHomeHookTest {

    @Test
    fun `the calm home plugin is contributed under 255`() {
        val plugin = KusiTestGraph().use { it.root.contributedPlugins[255] }
        assertThat(plugin).isNotNull()
        assertThat(plugin!!.javaClass.name).isEqualTo(CalmHomePlugin::class.java.name)
    }

    @Test
    fun `calm home is off by default`() {
        assertThat(CalmHomeBooleanKey.Enabled.key).isEqualTo("kusi_calm_home")
        assertThat(CalmHomeBooleanKey.Enabled.defaultValue).isFalse()
    }

    @Test
    fun `the overview slot hook wraps the unchanged stock overview`() {
        val raw = findSource("app/src/main/kotlin/app/aaps/ComposeMainActivity.kt").readText()
        val source = normalized(raw)
        val slot = source.indexOf("overview = {")
        val hook = source.indexOf("app.aaps.kusi.calmhome.host.CalmHomeHook(")
        val stock = source.indexOf("OverviewScreen( mainViewModel = mainViewModel,")
        assertThat(slot).isAtLeast(0)
        assertThat(hook).isGreaterThan(slot)
        assertThat(stock).isGreaterThan(hook)
        // the stock call is the hook's content lambda, with its own arguments untouched
        assertThat(source.substring(hook, stock + "OverviewScreen(".length)).endsWith(") { // KUSI: calm home OverviewScreen(")
        assertThat(source).contains("onAutoShowConsumed = { _autoShowNotifications.value = false } ) } // KUSI: calm home },")
        // step 3: the hook passes the activity's stock quick-launch handler (Target presets), inside the hook call
        val hookArgs = source.substring(hook, stock)
        assertThat(hookArgs).contains("onQuickLaunchActionClick = { action -> handleQuickLaunchAction(action, navController) }, // KUSI: calm home")
        // every hook line is marked, so the next port finds all of them
        val hookLines = raw.lines().filter { "CalmHomeHook" in it || "pumpCommunicationStatus, stringResource" in it }
        assertThat(hookLines).isNotEmpty()
        hookLines.forEach { assertThat(it).contains("// KUSI: calm home") }
        assertThat(raw.lines().count { it.trimEnd().endsWith("// KUSI: calm home") || it.contains("// KUSI: calm home (") }).isEqualTo(8)
    }

    @Test
    fun `the module is wired in by one include and one dependency`() {
        assertThat(findSource("settings.gradle").readText()).contains("include ':kusi:calmhome' // KUSI: calm home")
        assertThat(findSource("app/build.gradle.kts").readText()).contains("implementation(project(\":kusi:calmhome\")) // KUSI: calm home")
    }

    private fun normalized(text: String) = text.replace(Regex("\\s+"), " ")

    /**
     * Walks up from this test class's own location (its build output inside the repository), then from the working
     * directory, to find the repository file: neither the fork nor the IDE decides where it is found.
     */
    private fun findSource(path: String): File {
        val starts = listOfNotNull(
            runCatching { File(CalmHomeHookTest::class.java.protectionDomain.codeSource.location.toURI()) }.getOrNull(),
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
