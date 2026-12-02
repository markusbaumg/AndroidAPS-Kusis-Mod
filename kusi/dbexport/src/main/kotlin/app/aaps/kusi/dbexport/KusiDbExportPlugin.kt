package app.aaps.kusi.dbexport

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.plugin.EnforcedState
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.interfaces.plugin.PluginBaseWithPreferences
import app.aaps.core.interfaces.plugin.PluginDescription
import app.aaps.core.interfaces.protection.ProtectionCheck
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.kusi.dbexport.ui.DbExportContent
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import dev.zacsweers.metro.IntKey as MetroIntKey

/**
 * Kusi: Database copy (DX04, What-If route B). One screen with one action, "Export database copy": a checked
 * single-file copy of the AAPS database in the AAPS folder's `exports`, for What-If on a computer ([DbExporter]).
 *
 * Its screen opens from Configuration → General → Database copy, from Calm home's More sheet, and from a Quick
 * Launch tile if the owner adds one. Registers itself in the plugin map, so no core file names it. @IntKey 256 is the
 * next free number of the fork-only block (252 AutoISF automation states, 254 loop watchdog, 255 Calm home).
 *
 * Always enabled, no settings. It runs nothing in the background: at start it only deletes a staged copy that a run
 * cut short by a stop of AAPS left in the private staging folder. It reads the database only through its own
 * read-only connection, computes nothing for the loop and never sends anything.
 */
@ContributesIntoMap(AppScope::class, binding = binding<PluginBase>())
@MetroIntKey(256)
@SingleIn(AppScope::class)
class KusiDbExportPlugin @Inject constructor(
    aapsLogger: AAPSLogger,
    rh: ResourceHelper,
    preferences: Preferences,
    notificationManager: NotificationManager,
    val exporter: DbExporter,
    val protectionCheck: ProtectionCheck
) : PluginBaseWithPreferences(
    PluginDescription()
        .mainType(PluginType.GENERAL)
        .composeContent { plugin -> (plugin as KusiDbExportPlugin).let { DbExportContent(it.exporter, it.protectionCheck) } }
        .pluginName(TextRef.AndroidRes(R.string.kusi_db_export))
        .description(TextRef.AndroidRes(R.string.kusi_db_export_description))
        .enforce(EnforcedState.Enabled),
    ownPreferences = emptyList(),
    aapsLogger, rh, preferences, notificationManager
) {

    override suspend fun onStart() {
        super.onStart()
        exporter.clearStaging()
    }
}
