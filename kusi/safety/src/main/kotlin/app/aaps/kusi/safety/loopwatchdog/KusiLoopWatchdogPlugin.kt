package app.aaps.kusi.safety.loopwatchdog

import app.aaps.core.data.model.GV
import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.plugin.PluginBase
import app.aaps.core.interfaces.plugin.PluginBaseWithPreferences
import app.aaps.core.interfaces.plugin.PluginDescription
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.interfaces.rx.collectResilient
import app.aaps.core.keys.interfaces.PreferenceItem
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.ui.compose.preference.PreferenceSubScreenDef
import app.aaps.kusi.safety.R
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes
import dev.zacsweers.metro.IntKey as MetroIntKey

/**
 * Kusi: runs the [LoopWatchdog].
 *
 * Always on in an APS build (the alarm itself has a switch in the plugin's settings, on by
 * default, as on the kusi 3.4.2.6 build), always off in every other build: no loop runs there,
 * [onStart] does nothing and both settings are hidden on a client and in pump control, so an
 * enabled plugin would only put an empty card into Settings. Stored or imported state cannot turn
 * it on there. Registers itself in the plugin map, so no core file
 * names it. @IntKey 254 is the next free number of the fork-only block (252-253 are taken by the
 * AutoISF port).
 *
 * Two triggers, both only read:
 * - every change of the glucose values. This is the case the alarm is for: BG arrives, the phone
 *   is awake for it, and the check sees at once since when the loop has had BG without deciding on
 *   it. The check runs before the loop has decided on this BG; [LoopWatchdog] allows for that. On a
 *   1-minute CGM that is one check per minute.
 * - a ticker every [TICK], for the time between readings. A delay does not advance while the phone
 *   sleeps, so the ticker alone would be late; the first trigger does not depend on it.
 */
@ContributesIntoMap(AppScope::class, binding = binding<PluginBase>())
@MetroIntKey(254)
@SingleIn(AppScope::class)
class KusiLoopWatchdogPlugin @Inject constructor(
    aapsLogger: AAPSLogger,
    rh: ResourceHelper,
    preferences: Preferences,
    notificationManager: NotificationManager,
    private val config: Config,
    private val persistenceLayer: PersistenceLayer,
    private val loopWatchdog: LoopWatchdog
) : PluginBaseWithPreferences(
    PluginDescription()
        .mainType(PluginType.GENERAL)
        .pluginName(TextRef.AndroidRes(R.string.kusi_loop_watchdog))
        .description(TextRef.AndroidRes(R.string.kusi_loop_watchdog_description))
        .enforceEnabledOnlyWhen { config.APS },
    ownPreferences = LoopWatchdogBooleanKey.entries + LoopWatchdogIntKey.entries + LoopWatchdogLongKey.entries,
    aapsLogger, rh, preferences, notificationManager
) {

    private var scope: CoroutineScope? = null

    /** Makes the scope the triggers run in. Tests replace it to drive the ticker in virtual time. */
    internal var scopeFactory: () -> CoroutineScope = { CoroutineScope(SupervisorJob() + Dispatchers.Default) }

    override suspend fun onStart() {
        super.onStart()
        if (!config.APS) return
        loopWatchdog.onStart()
        // Own scope, cancelled in onStop, so a stop (settings import) leaves nothing running
        val newScope = scopeFactory()
        scope?.cancel()
        scope = newScope
        persistenceLayer.observeChanges(GV::class)
            .collectResilient(newScope, aapsLogger, LTag.CORE) { loopWatchdog.check() }
        newScope.launch {
            while (isActive) {
                delay(TICK)
                try {
                    loopWatchdog.check()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // One failed pass must not end the watchdog
                    aapsLogger.error(LTag.CORE, "Loop watchdog check failed", e)
                }
            }
        }
    }

    override suspend fun onStop() {
        scope?.cancel()
        scope = null
        super.onStop()
    }

    override fun getPreferenceScreenContent(): PreferenceItem = PreferenceSubScreenDef(
        key = "kusi_loop_watchdog_settings",
        title = TextRef.AndroidRes(R.string.kusi_loop_watchdog),
        items = listOf(
            LoopWatchdogBooleanKey.AlertLoopNotRunning,
            LoopWatchdogIntKey.AlertsLoopNotRunningThreshold
        )
    )

    companion object {

        val TICK = 1.minutes
    }
}
