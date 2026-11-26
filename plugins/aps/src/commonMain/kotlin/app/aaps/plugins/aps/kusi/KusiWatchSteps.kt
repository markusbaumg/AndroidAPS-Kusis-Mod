package app.aaps.plugins.aps.kusi

import app.aaps.core.data.model.SC
import app.aaps.plugins.aps.openAPSAutoISF.MonitorSteps
import app.aaps.plugins.aps.openAPSAutoISF.PHONE_STEPS_DEVICE
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_AUTOMATIC
import app.aaps.plugins.aps.openAPSAutoISF.WATCH_STEPS_MAX_AGE_MS
import app.aaps.plugins.aps.openAPSAutoISF.chooseSteps

/**
 * KUSI: the two guards AutoISF 3.2.1 has for the steps of the phone, applied to the steps of a watch too.
 *
 * AutoISF 3.2.1 (and the installed kusi build on AAPS 3.4) took the steps from the phone only, and did not
 * trust them in two cases:
 *
 * - **Not carried**: the phone did not move for 15 minutes. The activity monitor is switched off for the run.
 * - **Start-up**: the app started less than 60 minutes ago and the last hour has at most 200 steps. The
 *   counter has not seen a whole hour yet, so inactivity detection is switched off.
 *
 * The port reads the steps of a watch as well (step source watch or automatic) and exempts them from both
 * guards. But a watch that is not worn, or that has just been restarted, sends zeros, and zeros read as
 * inactivity: up to +20 % insulin (sensitivity ratio 1.2 with the inactivity scale factor 1.0).
 *
 * Here:
 *
 * - **Not worn** ([notWorn]): a watch that counted no step in the last 15 minutes is treated like a phone
 *   that was not carried: the activity monitor is switched off for the run. A watch reports no movement of
 *   its own, so "no step in 15 minutes" is the only sign there is. It also catches the zeros of a watch
 *   that has just been restarted.
 * - **Start-up** ([startUpLog]): a watch that has not been sending steps without a break for 60 minutes
 *   has a 60 minute window that does not cover the whole hour. With at most 200 steps in that window,
 *   inactivity detection is switched off, as for the phone. "Without a break" means no gap longer than
 *   [MAX_GAP_MS] between two records (the age up to which the port uses watch steps at all).
 * - **Automatic** ([choose]): the watch is used only when it is fresh and worn; otherwise the phone, with
 *   the phone's own guards. Zero steps of a watch therefore never replace non-zero steps of the phone.
 *
 * Nothing changes for the steps of the phone, nor for a worn watch that has been sending for an hour.
 * Activity detection (less insulin) is never switched off by the start-up guard: with at most 200 steps
 * in the hour none of its thresholds can be reached anyway.
 */
internal object KusiWatchSteps {

    /** Length of the start-up guard, as for the phone. */
    const val START_UP_MINUTES = 60L

    /** At or below this many steps in the last hour the start-up guard applies, as for the phone. */
    const val START_UP_MAX_STEPS = 200

    /** The longest break between two watch records that still counts as sending without a break. */
    const val MAX_GAP_MS = WATCH_STEPS_MAX_AGE_MS

    /** How far back the records are read: the start-up length plus one gap, plus some slack. */
    const val HISTORY_MS = (START_UP_MINUTES + 15) * 60_000L

    const val NOT_WORN_LOG = "Activity monitor disabled: watch seems not to be worn for the last 15m (no steps)"

    fun initialisingLog(watchMinutes: Long) =
        "Activity monitor initialising for ${START_UP_MINUTES - watchMinutes} more minutes (watch steps): inactivity detection disabled"

    /** True for steps of a watch that counted no step in the last 15 minutes. Never true for the phone. */
    fun notWorn(steps: MonitorSteps): Boolean = steps.fromWatch && steps.last15Sum <= 0

    /**
     * The steps of this run. Phone and watch as in the port; automatic takes the watch only when it is fresh
     * ([watch] not null) and worn, otherwise the phone.
     */
    fun choose(source: Int, phone: MonitorSteps, watch: MonitorSteps?): MonitorSteps? =
        if (source == STEP_SOURCE_AUTOMATIC) watch?.takeUnless { notWorn(it) } ?: phone
        else chooseSteps(source, phone, watch)

    /**
     * For how many minutes the watch has been sending steps without a break longer than [MAX_GAP_MS], as far
     * as [records] reach back. 0 when the newest watch record is older than [MAX_GAP_MS] or there is none.
     * Records of the phone are not counted.
     */
    fun minutesSending(records: List<SC>, now: Long): Long {
        val times = records.asSequence()
            .filter { it.device != PHONE_STEPS_DEVICE && it.timestamp <= now }
            .map { it.timestamp }
            .distinct()
            .sortedDescending()
            .toList()
        val newest = times.firstOrNull() ?: return 0
        if (now - newest > MAX_GAP_MS) return 0
        var earliest = newest
        for (time in times.drop(1)) {
            if (earliest - time > MAX_GAP_MS) break
            earliest = time
        }
        return (now - earliest) / 60_000L
    }

    /**
     * The log line when the start-up guard applies to [steps], null when it does not. It applies to steps of
     * a watch with at most [START_UP_MAX_STEPS] in the hour, when the watch has been sending for less than
     * [START_UP_MINUTES] ([minutesSending] over the records [load] gives for the last [HISTORY_MS]). The
     * records are read only in that case, never for the steps of the phone.
     */
    suspend fun startUpLog(steps: MonitorSteps, now: Long, load: suspend (from: Long, to: Long) -> List<SC>): String? {
        if (!steps.fromWatch || steps.last60 > START_UP_MAX_STEPS) return null
        val minutes = minutesSending(load(now - HISTORY_MS, now), now)
        return if (minutes < START_UP_MINUTES) initialisingLog(minutes) else null
    }
}
