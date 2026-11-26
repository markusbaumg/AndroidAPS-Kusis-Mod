package app.aaps.kusi.safety.loopwatchdog

import app.aaps.core.data.model.TE
import app.aaps.core.data.ue.Action
import app.aaps.core.data.ue.Sources
import app.aaps.core.data.ue.ValueWithUnit
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.insulin.ConcentrationHelper
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.notifications.AlarmSound
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.objects.extensions.asAnnouncement
import app.aaps.kusi.safety.R
import app.aaps.kusi.safety.loopwatchdog.LoopWatchdogLogic.LoopAlertAction
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.min

/**
 * Loop-not-running alarm: the loop is supposed to run and BG is arriving, but no loop decision is
 * made. Port of the kusi 3.4.2.6 alarm (KeepAliveWorker.checkLoopRunning +
 * LocalAlertUtilsImpl.checkLoopNotRunningAlert).
 *
 * Reads only. It never invokes the loop, never touches the pump or the queue and changes no loop
 * input; all it writes is its own snooze time and, like the other local alarms, an announcement
 * for Nightscout when that option is on.
 *
 * [check] is driven by [KusiLoopWatchdogPlugin].
 */
@SingleIn(AppScope::class)
@Inject
class LoopWatchdog(
    private val aapsLogger: AAPSLogger,
    private val preferences: Preferences,
    private val config: Config,
    private val loop: Loop,
    private val activePlugin: ActivePlugin,
    private val profileFunction: ProfileFunction,
    private val persistenceLayer: PersistenceLayer,
    private val ch: ConcentrationHelper,
    private val dateUtil: DateUtil,
    private val rh: ResourceHelper,
    private val notificationManager: NotificationManager
) {

    // The time to measure "no decision" from is never earlier than app start or the last check that
    // saw the loop deliberately not running (suspended, disconnected, pump not ready, ...)
    @Volatile private var appStartTime = 0L
    @Volatile private var lastLoopInactiveSeen = 0L

    // Since when the checks have seen BG the loop could act on, without a break (see LoopWatchdogLogic.nextPendingBg)
    @Volatile private var pendingBg: LoopWatchdogLogic.PendingBg? = null

    /**
     * Call once when the watchdog starts: starts the grace period and, like
     * LocalAlertUtils.preSnoozeAlarms, holds the alarm back for 5 minutes if no snooze is pending.
     */
    fun onStart() {
        val now = dateUtil.now()
        appStartTime = now
        pendingBg = null
        if (preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm) < now)
            preferences.put(LoopWatchdogLongKey.NextLoopNotRunningAlarm, now + LoopWatchdogLogic.STARTUP_SNOOZE)
    }

    private fun threshold(): Long = LoopWatchdogLogic.effectiveThreshold(
        thresholdMinutes = preferences.get(LoopWatchdogIntKey.AlertsLoopNotRunningThreshold),
        loopIntervalMinutes = preferences.get(IntKey.ApsLoopInterval)
    )

    /**
     * The loop is expected to make decisions. Mirrors the early returns of LoopPlugin.invoke():
     * plugin enabled, running mode open/closed/LGS, a profile, and a pump that is initialized and
     * has a basal rate. Without the pump (Dash pod change, driver not ready after a restart) the
     * loop returns without a decision on purpose; pump problems have their own alarm, and the grace
     * period restarts once the pump is back.
     */
    private suspend fun isLoopActive(): Boolean {
        if (!loop.isEnabled()) return false
        if (!loop.runningMode().isLoopRunning()) return false
        if (profileFunction.getProfile() == null) return false
        val pump = activePlugin.activePump
        return pump.isInitialized() && ch.fromPump(pump.baseBasalRate) >= 0.01
    }

    /**
     * One pass at a time. The plugin calls [check] from two triggers (a new BG and its ticker) on a
     * multi-threaded dispatcher; two passes that both read the snooze before either wrote it would
     * both raise the alarm and write two announcements.
     */
    private val checkMutex = Mutex()

    /** One pass. Cheap and safe to call at any interval; decides for itself whether an alarm is due. */
    suspend fun check() = checkMutex.withLock { checkLocked() }

    private suspend fun checkLocked() {
        if (!config.APS) return
        val now = dateUtil.now()
        val threshold = threshold()

        // The snooze never reaches further than one threshold ahead (setting lowered, clock set back)
        val storedNextAlarm = preferences.get(LoopWatchdogLongKey.NextLoopNotRunningAlarm)
        val nextAlarm = min(now + threshold, storedNextAlarm)
        if (nextAlarm != storedNextAlarm) preferences.put(LoopWatchdogLongKey.NextLoopNotRunningAlarm, nextAlarm)

        val isLoopActive = isLoopActive()
        if (!isLoopActive) lastLoopInactiveSeen = now
        val lastLoopDecision = loop.lastRun?.lastAPSRun ?: 0L
        val lastBgTimestamp = persistenceLayer.getLastGlucoseValue()?.timestamp ?: 0L
        val pending = LoopWatchdogLogic.nextPendingBg(pendingBg, now, lastLoopDecision, lastBgTimestamp)
        pendingBg = pending
        // "No decision" since the last decision, app start or the loop last seen inactive, as on 3.4 (the alarm text) ...
        val noDecisionSince = maxOf(lastLoopDecision, appStartTime, lastLoopInactiveSeen)
        // ... but the loop gets the whole threshold from the moment it had BG to act on: this check runs on
        // a new BG, before the loop has decided on it, and after a CGM gap the last decision is old.
        // Without pending BG evaluateLoopNotRunning raises nothing anyway.
        val referenceTime = maxOf(noDecisionSince, pending?.since ?: now)

        val action = LoopWatchdogLogic.evaluateLoopNotRunning(
            now = now,
            alertEnabled = preferences.get(LoopWatchdogBooleanKey.AlertLoopNotRunning),
            isLoopActive = isLoopActive,
            lastLoopDecision = lastLoopDecision,
            referenceTime = referenceTime,
            lastBgTimestamp = lastBgTimestamp,
            threshold = threshold,
            nextAlarm = nextAlarm
        )
        when (action) {
            LoopAlertAction.RAISE   -> {
                val minutes = ((now - noDecisionSince) / 60_000L).toInt()
                val text = rh.gs(R.string.kusi_loop_not_running_alert, minutes)
                aapsLogger.debug(
                    LTag.CORE, "Generating loop not running alarm. lastLoopDecision: " + dateUtil.dateAndTimeString(lastLoopDecision) +
                        " lastBg: " + dateUtil.dateAndTimeString(lastBgTimestamp)
                )
                preferences.put(LoopWatchdogLongKey.NextLoopNotRunningAlarm, now + threshold)
                notificationManager.post(NotificationId.LOOP_NOT_RUNNING, text, sound = AlarmSound.ALARM)
                if (preferences.get(BooleanKey.NsClientCreateAnnouncementsFromErrors))
                    persistenceLayer.insertPumpTherapyEventIfNewByTimestamp(
                        therapyEvent = TE.asAnnouncement(text),
                        timestamp = now,
                        action = Action.CAREPORTAL,
                        source = Sources.Aaps,
                        note = text,
                        listValues = listOf(ValueWithUnit.TEType(TE.Type.ANNOUNCEMENT))
                    )
            }

            LoopAlertAction.DISMISS -> notificationManager.dismiss(NotificationId.LOOP_NOT_RUNNING)
            LoopAlertAction.NONE    -> Unit
        }
    }
}
