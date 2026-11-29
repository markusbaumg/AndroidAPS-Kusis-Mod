package app.aaps.ui.kusi

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.ui.compose.preference.PreferenceSubScreenDef

/**
 * KUSI: settings-list. Display only.
 *
 * The Settings screen (gear, `AllPreferencesScreen`) lists plugin settings by plugin type: safety, BG source, LOOP,
 * APS, sensitivity, pump, SYNC, then autotune (found by its interface). A GENERAL plugin has no block there. The kusi
 * plugins are GENERAL and register themselves (no core file names them), so their settings were missing from the
 * list: "Show Calm home" (Calm home) and "Alarm when the loop is not running" (loop watchdog) were reachable only
 * through the search, Configuration (the plugin's gear) or, for Calm home, its own More sheet.
 *
 * The hook in `AllPreferencesScreen` adds, after the SYNC block, the screens [extraScreens] picks: GENERAL plugins whose
 * own settings screen has a key starting with [KEY_PREFIX], each through that screen's own
 * `getPreferenceContentIfEnabled` (simple mode, enabled state), so they follow the same rules as the stock blocks.
 *
 * Why this rule lists nothing twice:
 * - a plugin has one type, and the stock blocks list no GENERAL plugin except autotune, whose key is
 *   `autotune_settings`;
 * - no stock or built-in screen key starts with [KEY_PREFIX];
 * - a screen whose key the list already has is dropped anyway: the list's `LazyColumn` keys its cards by screen key,
 *   and a second card with the same key would crash the screen.
 * A kusi plugin of another type (SYNC, ...) is listed by its type's block, with that block's gates, not here.
 *
 * Search is not involved: `SearchIndexBuilder` reads every plugin's screen on its own.
 */
object KusiSettingsList {

    /** Every kusi plugin's settings screen key starts with this; no stock screen key does. */
    const val KEY_PREFIX = "kusi_"

    /**
     * The kusi settings screens to add to the Settings list, in plugin order.
     *
     * @param listed what the list holds so far; a screen with one of its keys is not added again
     * @param shownScreen the Settings screen's own gate for one plugin (null: not shown, e.g. disabled or hidden in
     * simple mode)
     */
    fun extraScreens(activePlugin: ActivePlugin, listed: List<Any>, shownScreen: (PluginBase) -> Any?): List<PreferenceSubScreenDef> {
        val keys = listed.mapNotNullTo(mutableSetOf()) { (it as? PreferenceSubScreenDef)?.key }
        return activePlugin.getSpecificPluginsList(PluginType.GENERAL)
            .filter { isKusiScreen(it.getPreferenceScreenContent()) }
            .mapNotNull { shownScreen(it) as? PreferenceSubScreenDef }
            .filter { keys.add(it.key) }
    }

    /** True for a kusi plugin's own settings screen. */
    fun isKusiScreen(content: Any?): Boolean = content is PreferenceSubScreenDef && content.key.startsWith(KEY_PREFIX)
}
