package app.aaps.kusi.calmhome

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.plugin.EnforcedState
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.interfaces.plugin.PluginBaseWithPreferences
import app.aaps.core.interfaces.plugin.PluginDescription
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.keys.interfaces.PreferenceItem
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.ui.compose.preference.PreferenceSubScreenDef
import app.aaps.kusi.calmhome.host.CalmHomeSource
import app.aaps.kusi.calmhome.host.CarbsAckStore
import app.aaps.kusi.calmhome.host.InsulinFlowDeps
import app.aaps.kusi.calmhome.host.RowDismissStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import dev.zacsweers.metro.IntKey as MetroIntKey

/**
 * Kusi: Calm home, the optional simple start screen.
 *
 * Holds the screen's settings (exported with the others) and hands the main activity's overview hook the read-only
 * [CalmHomeSource]. Registers itself in the plugin map, so no core file names it; the hook finds it through
 * [ActivePlugin] ([find]). @IntKey 255 is the next free number of the fork-only block (252 AutoISF automation states,
 * 254 the kusi loop watchdog).
 *
 * Always enabled: the switch that matters is [CalmHomeBooleanKey.Enabled] (`kusi_calm_home`, off by default). With it
 * off the overview slot composes the stock overview only, exactly as without this module. The plugin runs nothing in
 * the background, computes nothing for the loop and never writes a stock setting.
 */
@ContributesIntoMap(AppScope::class, binding = binding<PluginBase>())
@MetroIntKey(255)
@SingleIn(AppScope::class)
class CalmHomePlugin @Inject constructor(
    aapsLogger: AAPSLogger,
    rh: ResourceHelper,
    preferences: Preferences,
    notificationManager: NotificationManager,
    val source: CalmHomeSource,
    /** KUSI: insulin flow. The AAPS paths of Calm home's insulin sheet (the stock calculator view model, BatchExecutor) */
    val insulinFlow: InsulinFlowDeps
) : PluginBaseWithPreferences(
    PluginDescription()
        .mainType(PluginType.GENERAL)
        .pluginName(TextRef.AndroidRes(R.string.kusi_calm_home))
        .description(TextRef.AndroidRes(R.string.kusi_calm_home_description))
        .enforce(EnforcedState.Enabled),
    ownPreferences = CalmHomeBooleanKey.entries + CalmHomeIntKey.entries + CalmHomeStringKey.entries,
    aapsLogger, rh, preferences, notificationManager
) {

    /** The OK on "Carbs needed", in memory for the app's life (a restart shows the row again), display only */
    val carbsAck = CarbsAckStore()

    /** Swipe to dismiss (CHANGE 3): the owner's dismissals, in memory for the app's life, display only; wraps [carbsAck] */
    val rowDismiss = RowDismissStore(carbsAck)

    override fun getPreferenceScreenContent(): PreferenceItem = PreferenceSubScreenDef(
        key = "kusi_calm_home_settings",
        title = TextRef.AndroidRes(R.string.kusi_calm_home),
        items = SCREEN_ITEMS
    )

    companion object {

        /** Calm home's settings screen, in order (also reached from Calm home: More → gear) */
        val SCREEN_ITEMS: List<PreferenceItem> = listOf(
            CalmHomeBooleanKey.Enabled,
            // the owner's choice of design (29 Nov 2026: "all, selectable")
            CalmHomeStringKey.Design,
            CalmHomeBooleanKey.RememberFull,
            CalmHomeStringKey.InsulinOpens,
            CalmHomeStringKey.InsulinEntry,
            // KUSI: calm wizard (build 1615): the first tab and the two start values, right under the first screen
            CalmHomeStringKey.InsulinFirstTab,
            CalmHomeIntKey.StartCarbs,
            CalmHomeStringKey.StartInsulin,
            CalmHomeBooleanKey.DarkAtNight,
            CalmHomeBooleanKey.Forecast,
            CalmHomeBooleanKey.TodayInRange,
            CalmHomeIntKey.SensorLifeHours
        )

        /** The Calm home plugin of this app, null when the module is not built in (then the hook shows the stock overview) */
        fun find(activePlugin: ActivePlugin): CalmHomePlugin? =
            try {
                activePlugin.getPluginsList().firstNotNullOfOrNull { it as? CalmHomePlugin }
            } catch (_: Exception) {
                null
            }
    }
}
