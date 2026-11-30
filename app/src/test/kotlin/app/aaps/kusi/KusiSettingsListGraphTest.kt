package app.aaps.kusi

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.plugin.EnforcedState
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.interfaces.resources.TextResolver
import app.aaps.core.keys.interfaces.PreferenceKey
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.keys.interfaces.VisibilityContext
import app.aaps.core.ui.compose.preference.PreferenceSubScreenDef
import app.aaps.core.ui.search.SearchableItem
import app.aaps.implementation.plugin.PluginStore
import app.aaps.kusi.calmhome.CalmHomeBooleanKey
import app.aaps.kusi.calmhome.CalmHomePlugin
import app.aaps.kusi.calmhome.CalmHomeStringKey
import app.aaps.ui.kusi.KusiSettingsList
import app.aaps.ui.search.SearchCategory
import app.aaps.ui.search.SearchIndexBuilder
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.io.File

/**
 * KUSI: settings-list. With the real plugins of the app graph, the Settings screen (gear) lists Calm home and the loop
 * watchdog once each, no other plugin gets in that way, and the search still finds "Show Calm home" exactly once.
 *
 * The selection rule and the hook itself are tested in `:ui` (`app.aaps.ui.kusi.KusiSettingsListTest`); this test
 * feeds that rule every plugin this app registers, so a new plugin with a `kusi_` screen, or a stock screen that takes
 * one of the kusi keys, shows up here.
 *
 * The graph is a [KusiTestGraph], built on first use inside the test and closed after it, so this class neither depends
 * on nor disturbs the other tests of its test JVM.
 */
class KusiSettingsListGraphTest {

    private val graph = lazy { KusiTestGraph() }
    private val root get() = graph.value.root

    @AfterEach
    fun closeGraph() {
        if (graph.isInitialized()) graph.value.close()
    }

    /**
     * Every plugin of a full APS build, in plugin order, as `MetroGraphs.allPlugins` merges them into PluginStore. Put
     * into the real PluginStore as soon as they are built: some plugins build their screens from the store's list.
     */
    private val plugins: List<PluginBase> by lazy {
        listOf(root.contributedPlugins, root.contributedApsPlugins, root.contributedPumpDriverPlugins, root.contributedNotNsClientPlugins)
            .flatMap { it.entries }
            .sortedBy { it.key }
            .map { it.value }
            .also { root.pluginStore.plugins = it }
    }

    /** The real PluginStore holding them, so getSpecificPluginsList is the app's own. */
    private val activePlugin: PluginStore by lazy { root.pluginStore.also { it.plugins = plugins } }

    private fun screenOf(plugin: PluginBase): PreferenceSubScreenDef? = plugin.getPreferenceScreenContent() as? PreferenceSubScreenDef

    private fun screenTree(screen: PreferenceSubScreenDef): List<PreferenceSubScreenDef> =
        listOf(screen) + screen.items.filterIsInstance<PreferenceSubScreenDef>().flatMap { screenTree(it) }

    private val builtInScreens: List<PreferenceSubScreenDef>
        get() = root.builtInSearchables.getSearchableItems().filterIsInstance<SearchableItem.Category>().map { it.screenDef }

    /**
     * What the Settings screen's gate returns when every plugin is enabled and visible. The gate itself is a local
     * function of the composable; `the real plugins pass the Settings screen's gate` checks the facts it reads.
     */
    private fun extraScreens() = KusiSettingsList.extraScreens(activePlugin, emptyList()) { screenOf(it) }

    /**
     * The conditions of `getPreferenceContentIfEnabled` in `AllPreferencesScreen` with its default enabled condition,
     * in its strictest case: simple mode on, not a dev build.
     */
    private fun stockGateInSimpleMode(plugin: PluginBase): PreferenceSubScreenDef? =
        if (!plugin.pluginDescription.preferencesVisibleInSimpleMode || !plugin.isEnabled()) null else screenOf(plugin)

    @Test
    fun `the real plugins pass the Settings screen's gate, also in simple mode`() {
        assertThat(root.config.APS).isTrue()
        val kusiPlugins = activePlugin.getSpecificPluginsList(PluginType.GENERAL).filter { KusiSettingsList.isKusiScreen(it.getPreferenceScreenContent()) }
        assertThat(kusiPlugins.map { it.javaClass.simpleName }).containsExactly("KusiLoopWatchdogPlugin", CalmHomePlugin::class.java.simpleName).inOrder()
        kusiPlugins.forEach { plugin ->
            val name = plugin.javaClass.simpleName
            // forced on in a full APS build, so neither a stored nor an imported state can drop the card
            assertWithMessage(name).that(plugin.enforcedState()).isEqualTo(EnforcedState.Enabled)
            assertWithMessage(name).that(plugin.isEnabled()).isTrue()
            assertWithMessage(name).that(plugin.pluginDescription.preferencesVisibleInSimpleMode).isTrue()
        }
        assertThat(KusiSettingsList.extraScreens(activePlugin, emptyList()) { stockGateInSimpleMode(it) }.map { it.key })
            .containsExactly("kusi_loop_watchdog_settings", "kusi_calm_home_settings").inOrder()
    }

    @Test
    fun `the Settings list gets Calm home and the loop watchdog, in plugin order`() {
        assertThat(plugins.map { it.javaClass.name }).contains(CalmHomePlugin::class.java.name)
        val picked = extraScreens()
        assertThat(picked.map { it.key }).containsExactly("kusi_loop_watchdog_settings", "kusi_calm_home_settings").inOrder()
        // the Calm home card holds the switch the owner had to search for
        assertThat(picked.last().items).contains(CalmHomeBooleanKey.Enabled)
    }

    @Test
    fun `every kusi screen of the app is a GENERAL plugin's, so no type block lists it too`() {
        val kusiScreens = plugins.mapNotNull { plugin -> screenOf(plugin)?.takeIf { KusiSettingsList.isKusiScreen(it) }?.let { plugin to it } }
        assertThat(kusiScreens.map { it.second.key }).containsExactlyElementsIn(extraScreens().map { it.key })
        kusiScreens.forEach { (plugin, screen) -> assertWithMessage(screen.key).that(plugin.getType()).isEqualTo(PluginType.GENERAL) }
        // autotune is the one GENERAL plugin the stock list shows (by its interface); it is not picked
        assertThat(plugins.filter { it.getType() == PluginType.GENERAL }.mapNotNull { screenOf(it)?.key }.filterNot { it.startsWith(KusiSettingsList.KEY_PREFIX) })
            .containsExactly("autotune_settings")
    }

    @Test
    fun `no other screen of the app has a kusi card's key or one of its settings`() {
        val kusi = extraScreens()
        val kusiKeys = kusi.flatMap { screenTree(it) }.map { it.key }
        val otherScreens = plugins.mapNotNull { screenOf(it) }.filterNot { KusiSettingsList.isKusiScreen(it) }.flatMap { screenTree(it) } +
            builtInScreens.flatMap { screenTree(it) }
        assertThat(otherScreens).isNotEmpty()
        assertThat(otherScreens.map { it.key }).containsNoneIn(kusiKeys)
        // no setting shown twice in the list either
        val kusiPrefs = kusi.flatMap { screenTree(it) }.flatMap { it.items.filterIsInstance<PreferenceKey>() }.map { it.key }
        assertThat(kusiPrefs).containsNoDuplicates()
        assertThat(otherScreens.flatMap { it.items.filterIsInstance<PreferenceKey>() }.map { it.key }).containsNoneIn(kusiPrefs)
    }

    @Test
    fun `the search finds Show Calm home exactly once`() {
        val search = SearchIndexBuilder(activePlugin, setOf(root.builtInSearchables), root.preferences, root.config, kusiTexts, tubePumpVisibility)
        val hits = search.search("Show Calm home")
        assertThat(hits.map { it.item.key }).containsExactly(CalmHomeBooleanKey.Enabled.key)
        assertThat(hits.single().category).isEqualTo(SearchCategory.PREFERENCE)
        // and the Calm home card itself, once
        assertThat(search.getIndex().count { it.item.key == "kusi_calm_home_settings" }).isEqualTo(1)
        assertThat(search.getIndex().count { it.item.key == CalmHomeBooleanKey.Enabled.key }).isEqualTo(1)
    }

    @Test
    fun `the search finds the Design setting under Calm home exactly once`() {
        val search = SearchIndexBuilder(activePlugin, setOf(root.builtInSearchables), root.preferences, root.config, kusiTexts, tubePumpVisibility)
        val hits = search.search("Design").filter { it.item.key == CalmHomeStringKey.Design.key }
        assertThat(hits).hasSize(1)
        assertThat(hits.single().category).isEqualTo(SearchCategory.PREFERENCE)
        assertThat((hits.single().item as SearchableItem.Preference).parentScreenKey).isEqualTo("kusi_calm_home_settings")
        assertThat(search.getIndex().count { it.item.key == CalmHomeStringKey.Design.key }).isEqualTo(1)
    }

    /**
     * The graph's VisibilityContext, with the answers that need the active pump or APS fixed to a paired tube pump: no
     * pump or APS is elected in a plain graph, so the real ones would throw.
     */
    private val tubePumpVisibility: VisibilityContext by lazy { tubePump(root.visibilityContext) }

    private fun tubePump(graphVisibility: VisibilityContext): VisibilityContext = object : VisibilityContext by graphVisibility {
        override val isPatchPump = false
        override val isBatteryReplaceable = true
        override val isBatteryChangeLoggingEnabled = false
        override val isRefillingCapable = true
        override val isPumpPaired = true
        override val isPumpInitialized = true
        override val isConcentrationEnabled = false
        override val apsOffersDynamicSensitivity = false
    }

    /**
     * The English texts of the two kusi modules, read from their `values/` string files and matched to the ids of their
     * R classes. A plain JVM test has no Android resources, and these are the only texts the query can match; every
     * other text resolves to "".
     */
    private val kusiTexts: TextResolver = object : TextResolver {
        private val byId: Map<Int, String> =
            texts("app.aaps.kusi.calmhome.R\$string", "kusi/calmhome/src/main/res/values/strings_calm_home.xml") +
                texts("app.aaps.kusi.safety.R\$string", "kusi/safety/src/main/res/values/strings.xml")

        private fun resolve(ref: TextRef): String = when (ref) {
            is TextRef.AndroidRes -> byId[ref.id] ?: ""
            is TextRef.Literal    -> ref.text
            else                  -> ""
        }

        override fun gs(ref: TextRef): String = resolve(ref)
        override fun gs(ref: TextRef, vararg args: Any?): String = resolve(ref)
        override fun gsNotLocalised(ref: TextRef): String = resolve(ref)
    }

    private fun texts(rClass: String, stringsFile: String): Map<Int, String> {
        val byName = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(findSource(stringsFile).readText())
            .associate { it.groupValues[1] to it.groupValues[2] }
        assertWithMessage(stringsFile).that(byName).isNotEmpty()
        return Class.forName(rClass).declaredFields
            .filter { it.type == Int::class.javaPrimitiveType && it.name in byName }
            .associate { it.getInt(null) to byName.getValue(it.name) }
    }

    /** Walks up from this class's build output, then from the working directory, to the repository file. */
    private fun findSource(path: String): File {
        val starts = listOfNotNull(
            runCatching { File(KusiSettingsListGraphTest::class.java.protectionDomain.codeSource.location.toURI()) }.getOrNull(),
            File("").absoluteFile
        )
        for (start in starts) {
            var dir: File? = start
            while (dir != null) {
                val f = File(dir, path)
                if (f.isFile) return f
                dir = dir.parentFile
            }
        }
        error("Cannot locate $path from ${starts.joinToString { it.path }}")
    }
}
