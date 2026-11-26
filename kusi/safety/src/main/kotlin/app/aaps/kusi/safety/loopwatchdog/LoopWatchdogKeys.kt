package app.aaps.kusi.safety.loopwatchdog

import app.aaps.core.keys.UnitType
import app.aaps.core.keys.interfaces.BooleanPreferenceKey
import app.aaps.core.keys.interfaces.IntPreferenceKey
import app.aaps.core.keys.interfaces.LongNonPreferenceKey
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.kusi.safety.R

/**
 * Settings of the loop watchdog. The stored key names are those of the kusi 3.4.2.6 build
 * (BooleanKey.AlertLoopNotRunning, IntKey.AlertsLoopNotRunningThreshold), so the values of a 3.4
 * settings export are taken over.
 */
enum class LoopWatchdogBooleanKey(
    override val key: String,
    override val defaultValue: Boolean,
    override val title: TextRef,
    override val summary: TextRef? = null,
    override val showInNsClientMode: Boolean = false,
    override val showInPumpControlMode: Boolean = false
) : BooleanPreferenceKey {

    AlertLoopNotRunning(
        key = "enable_loop_not_running_alert",
        defaultValue = true,
        title = TextRef.AndroidRes(R.string.kusi_enable_loop_not_running_alert),
        summary = TextRef.AndroidRes(R.string.kusi_enable_loop_not_running_alert_summary)
    )
}

enum class LoopWatchdogIntKey(
    override val key: String,
    override val defaultValue: Int,
    override val min: Int,
    override val max: Int,
    override val title: TextRef,
    override val dependency: BooleanPreferenceKey? = null,
    override val unitType: UnitType = UnitType.NONE,
    override val showInNsClientMode: Boolean = false,
    override val showInPumpControlMode: Boolean = false
) : IntPreferenceKey {

    /** Minutes without a loop decision, while BG is arriving, before the alarm is raised. */
    AlertsLoopNotRunningThreshold(
        key = "loop_not_running_threshold",
        defaultValue = 15,
        min = 10,
        max = 180,
        title = TextRef.AndroidRes(R.string.kusi_loop_not_running_threshold),
        dependency = LoopWatchdogBooleanKey.AlertLoopNotRunning,
        unitType = UnitType.MIN
    )
}

/**
 * When the next loop-not-running alarm may be raised on THIS phone (snooze). Device state, not a
 * setting, so not exportable - same reasoning as LocalAlertLongKey in :implementation.
 */
enum class LoopWatchdogLongKey(
    override val key: String,
    override val defaultValue: Long,
    override val exportable: Boolean = false
) : LongNonPreferenceKey {

    NextLoopNotRunningAlarm("nextLoopNotRunningAlarm", 0L)
}
