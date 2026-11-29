package app.aaps.ui.kusi

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.interfaces.plugin.PluginDescription
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.interfaces.PreferenceItem
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.ui.compose.preference.PreferenceSubScreenDef
import app.aaps.ui.search.BuiltInSearchables
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import java.io.File

/**
 * KUSI: settings-list. The Settings screen lists the settings of the GENERAL kusi plugins (Calm home, loop watchdog)
 * after its SYNC block, through its own gate, and nothing twice (see [KusiSettingsList]).
 *
 * The selection is tested on [KusiSettingsList.extraScreens] with plugins of every kind that matters; the hook is read
 * as source, like KusiObjectivesBadgeTest does, because AllPreferencesScreen is a composable with a dozen locals. The
 * real plugins (CalmHomePlugin in the real graph, the search finding "Show Calm home" once) are checked in :app,
 * `app.aaps.kusi.KusiSettingsListGraphTest`.
 */
class KusiSettingsListTest {

    private fun screen(key: String) = PreferenceSubScreenDef(key = key, title = TextRef.Literal(key), items = listOf(BooleanKey.GeneralSimpleMode))

    private fun plugin(type: PluginType, content: PreferenceItem?, name: String = content?.let { (it as? PreferenceSubScreenDef)?.key } ?: "none"): PluginBase =
        object : PluginBase(PluginDescription().mainType(type).pluginName(TextRef.Literal(name)), mock(), mock(), mock()) {
            override fun getPreferenceScreenContent(): PreferenceItem? = content
            override fun toString(): String = name
        }

    /** An ActivePlugin that answers getSpecificPluginsList by the plugins' own type, as PluginStore does. */
    private fun activePlugin(vararg plugins: PluginBase): ActivePlugin = mock {
        on { getPluginsList() } doAnswer { arrayListOf(*plugins) }
        on { getSpecificPluginsList(any()) } doAnswer { inv -> ArrayList(plugins.filter { it.getType() == inv.getArgument<PluginType>(0) }) }
    }

    /** The Settings screen's gate when every plugin is enabled and visible: its own screen. */
    private val allShown: (PluginBase) -> Any? = { it.getPreferenceScreenContent() }

    private val calmHome = plugin(PluginType.GENERAL, screen("kusi_calm_home_settings"))
    private val loopWatchdog = plugin(PluginType.GENERAL, screen("kusi_loop_watchdog_settings"))
    private val autotune = plugin(PluginType.GENERAL, screen("autotune_settings"))
    private val generalWithoutScreen = plugin(PluginType.GENERAL, null, "persistent notification")
    private val wear = plugin(PluginType.SYNC, screen("wear_settings"))
    private val loop = plugin(PluginType.LOOP, screen("loop_settings"))

    @Test
    fun `the GENERAL kusi plugins with their own screen are picked, in plugin order`() {
        val picked = KusiSettingsList.extraScreens(activePlugin(loop, loopWatchdog, wear, calmHome, autotune, generalWithoutScreen), emptyList(), allShown)
        assertThat(picked.map { it.key }).containsExactly("kusi_loop_watchdog_settings", "kusi_calm_home_settings").inOrder()
    }

    @Test
    fun `autotune, a plugin without a screen and the typed plugins are left to their own blocks`() {
        val picked = KusiSettingsList.extraScreens(activePlugin(autotune, generalWithoutScreen, wear, loop), emptyList(), allShown)
        assertThat(picked).isEmpty()
    }

    @Test
    fun `a kusi screen of another type is not picked - its type block lists it with that block's gates`() {
        val kusiSync = plugin(PluginType.SYNC, screen("kusi_sync_settings"))
        val kusiPump = plugin(PluginType.PUMP, screen("kusi_pump_settings"))
        assertThat(KusiSettingsList.extraScreens(activePlugin(kusiSync, kusiPump, calmHome), emptyList(), allShown).map { it.key })
            .containsExactly("kusi_calm_home_settings")
    }

    @Test
    fun `the Settings screen's gate decides - disabled or hidden in simple mode is not listed`() {
        val gate: (PluginBase) -> Any? = { if (it === calmHome) null else it.getPreferenceScreenContent() }
        assertThat(KusiSettingsList.extraScreens(activePlugin(calmHome, loopWatchdog), emptyList(), gate).map { it.key })
            .containsExactly("kusi_loop_watchdog_settings")
        // the gate is asked for the kusi plugins only
        val asked = mutableListOf<PluginBase>()
        KusiSettingsList.extraScreens(activePlugin(calmHome, autotune, generalWithoutScreen, wear), emptyList()) { asked += it; it.getPreferenceScreenContent() }
        assertThat(asked).containsExactly(calmHome)
        // only a settings screen is listed, as by the stock blocks
        assertThat(KusiSettingsList.extraScreens(activePlugin(calmHome), emptyList()) { "not a screen" }).isEmpty()
    }

    @Test
    fun `nothing is listed twice - a key already in the list, or on two plugins, appears once`() {
        val already = listOf<Any>(screen("safety_settings"), screen("kusi_calm_home_settings"), "something else")
        assertThat(KusiSettingsList.extraScreens(activePlugin(calmHome, loopWatchdog), already, allShown).map { it.key })
            .containsExactly("kusi_loop_watchdog_settings")
        val twin = plugin(PluginType.GENERAL, screen("kusi_calm_home_settings"), "twin")
        assertThat(KusiSettingsList.extraScreens(activePlugin(calmHome, twin), emptyList(), allShown).map { it.key })
            .containsExactly("kusi_calm_home_settings")
    }

    @Test
    fun `no built-in screen of the Settings list or the search has a kusi key`() {
        val builtIn = BuiltInSearchables(mock(), mock(), mock(), mock())
        val keys = (listOf(builtIn.general, builtIn.appearance, builtIn.protection, builtIn.pump, builtIn.alerts, builtIn.maintenance, builtIn.automation) +
            builtIn.getSearchableItems().mapNotNull { (it as? app.aaps.core.ui.search.SearchableItem.Category)?.screenDef })
            .flatMap { allScreenKeys(it) }
        assertThat(keys).isNotEmpty()
        keys.forEach { assertThat(it).doesNotMatch("${KusiSettingsList.KEY_PREFIX}.*") }
    }

    private fun allScreenKeys(screen: PreferenceSubScreenDef): List<String> =
        listOf(screen.key) + screen.items.filterIsInstance<PreferenceSubScreenDef>().flatMap { allScreenKeys(it) }

    // --- the hook in AllPreferencesScreen ---

    private val source: String
        get() = File("src/commonMain/kotlin/app/aaps/ui/compose/preferences/AllPreferencesScreen.kt").readText()

    @Test
    fun `the hook adds the kusi screens after the SYNC block, through the screen's own gate`() {
        val text = source
        val sync = text.indexOf("activePlugin.getSpecificPluginsList(PluginType.SYNC).forEach")
        val hook = text.indexOf("addAll(app.aaps.ui.kusi.KusiSettingsList.extraScreens(activePlugin, this) { getPreferenceContentIfEnabled(it) }) // KUSI: settings-list")
        val automation = text.indexOf("if (config.APS) add(builtInSearchables.automation)")
        val listStart = text.indexOf("val pluginContents = buildList {")
        val listEnd = text.indexOf("val snackbarHostState")
        assertThat(sync).isGreaterThan(listStart)
        assertThat(hook).isGreaterThan(sync)
        assertThat(automation).isGreaterThan(hook)
        assertThat(listEnd).isGreaterThan(automation)
        // the gate is the stock helper with its default enabled condition (simple mode, enabled state)
        assertThat(text).contains("fun getPreferenceContentIfEnabled(plugin: PluginBase?, enabledCondition: Boolean = true): Any?")
        // and the list feeds the LazyColumn unchanged
        assertThat(text).contains("pluginContents.forEach { content ->")
    }

    @Test
    fun `the hook is two marked lines and the only kusi touch of the file`() {
        val lines = source.lines()
        val marked = lines.filter { "KUSI" in it }
        assertThat(marked).hasSize(2)
        marked.forEach { assertThat(it).contains("// KUSI: settings-list") }
        assertThat(lines.count { "kusi" in it.lowercase() }).isEqualTo(2)
    }
}
