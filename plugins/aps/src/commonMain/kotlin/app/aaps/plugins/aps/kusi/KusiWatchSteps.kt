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
 * guards. But a watch that is not worn sends zeros, and a watch whose step listener was just created again
 * (watch app or service restarted, watch rebooted: the Wear OS `StepCountListener` keeps its counts in memory
 * only) sends windows that lack every step from before. Both read as inactivity: up to +20 % insulin
 * (sensitivity ratio 1.2 with the inactivity scale factor 1.0).
 *
 * Here:
 *
 * - **Not worn** ([notWorn]): a watch that counted no step in the last 15 minutes is treated like a phone
 *   that was not carried: the activity monitor is switched off for the run. A watch reports no movement of
 *   its own, so "no step in 15 minutes" is the only sign there is.
 * - **Start-up** ([startUpLog], [minutesSending]): a watch that has not been counting for 60 minutes has a
 *   60 minute window that does not cover the whole hour. With at most 200 steps in that window, inactivity
 *   detection is switched off, as for the phone. The start is the later of two signs in the stored records:
 *   a break longer than [MAX_GAP_MS] between two records (the age up to which the port uses watch steps at
 *   all), or a [counterReset], a record whose windows hold fewer steps than an older record proves they
 *   must. A Wear OS restart leaves a break of one to three minutes only, so the second sign is the one that
 *   sees it.
 * - **Automatic** ([choose]): the watch is used only when it is fresh, worn and has been counting for 60
 *   minutes; otherwise the phone, with the phone's own guards, exactly as AutoISF 3.2.1 did. Zero steps of
 *   a watch, and windows of a watch that miss the steps from before its start, therefore never replace the
 *   steps of the phone.
 *
 * Nothing changes for the steps of the phone, nor for a worn watch that has been counting for an hour.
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

    /**
     * How far back the records are read: the start-up length plus one gap, plus some slack. The step windows of
     * the port need 61 minutes; the records of the last 75 contain those, so the same query serves both.
     */
    const val HISTORY_MINUTES = START_UP_MINUTES + 15
    const val HISTORY_MS = HISTORY_MINUTES * 60_000L

    /**
     * Up to this distance between two records, the 30 minute window of the older one lies inside the 60
     * minute window of the newer one. 30 minutes would be exact; 5 minutes less leaves room for the 5 minute
     * blocks the watch counts in, and for the moment of sending.
     */
    const val WINDOW_30_IN_60_MS = 25 * 60_000L

    /** The same for the 60 minute window inside the 180 minute window (120 minutes would be exact). */
    const val WINDOW_60_IN_180_MS = 115 * 60_000L

    const val NOT_WORN_LOG = "Activity monitor disabled: watch seems not to be worn for the last 15m (no steps)"

    fun initialisingLog(watchMinutes: Long) =
        "Activity monitor initialising for ${START_UP_MINUTES - watchMinutes} more minutes (watch steps): inactivity detection disabled"

    fun automaticPhoneLog(watchMinutes: Long) =
        "KUSI: step source automatic: the watch has been counting for $watchMinutes of $START_UP_MINUTES minutes, the steps of the phone are used"

    /** True for steps of a watch that counted no step in the last 15 minutes. Never true for the phone. */
    fun notWorn(steps: MonitorSteps): Boolean = steps.fromWatch && steps.last15Sum <= 0

    /**
     * The steps of this run. Phone and watch as in the port. Automatic takes the watch only when it is fresh
     * ([watch] not null), worn, and has been counting for [START_UP_MINUTES] ([minutesSending] over
     * [records], the stored step records up to [now]); otherwise the phone. [log] gets a line when a fresh,
     * worn watch is passed over because of its start.
     *
     * In its first hour a watch's windows miss the steps from before its start, while the phone's are whole:
     * the phone may see a walk (less insulin) or an idle hour (more) that the watch cannot. Taking the phone
     * then is what AutoISF 3.2.1 did all the time.
     */
    fun choose(source: Int, phone: MonitorSteps, watch: MonitorSteps?, records: List<SC>, now: Long, log: (String) -> Unit = {}): MonitorSteps? {
        if (source != STEP_SOURCE_AUTOMATIC) return chooseSteps(source, phone, watch)
        if (watch == null || notWorn(watch)) return phone
        val minutes = minutesSending(records, now)
        if (minutes < START_UP_MINUTES) {
            log(automaticPhoneLog(minutes))
            return phone
        }
        return watch
    }

    /**
     * True when [newer] holds fewer steps than a counter that kept running since [older] must show: the step
     * listener was created again in between and lost the steps before.
     *
     * For a counter that keeps running, a window of the newer record that covers a window of the older one
     * holds at least as many steps. That is checked for the 30 minute window of [older] inside the 60 minute
     * window of [newer] (records up to [WINDOW_30_IN_60_MS] apart), and for 60 inside 180 (up to
     * [WINDOW_60_IN_180_MS]). The short windows are left out: a Wear OS watch counts them over finished
     * 5 minute blocks only. A window pair is used only when both records carry it (the longer window holds
     * at least the shorter one); a source that never fills a window cannot show a reset in it. Records of
     * different devices are never compared, nor records of a watch face that sends only its day total (they
     * have no windows).
     *
     * Only a reset that lost steps can be seen. When the older windows were empty, nothing was lost.
     */
    fun counterReset(older: SC, newer: SC): Boolean {
        val apart = newer.timestamp - older.timestamp
        if (apart <= 0 || older.device != newer.device) return false
        // a record carries a window pair when its longer window holds at least its shorter one
        fun carries(shorter: Int, longer: Int) = longer >= shorter
        if (apart <= WINDOW_30_IN_60_MS && carries(older.steps30min, older.steps60min) && carries(newer.steps30min, newer.steps60min) &&
            newer.steps60min < older.steps30min
        ) return true
        return apart <= WINDOW_60_IN_180_MS && carries(older.steps60min, older.steps180min) && carries(newer.steps60min, newer.steps180min) &&
            newer.steps180min < older.steps60min
    }

    /**
     * For how many minutes the watch has been counting, as far as [records] reach back: back to the first
     * break longer than [MAX_GAP_MS] between two records, or to the newest record that shows a
     * [counterReset] against an older record before that break, whichever is later. 0 when the newest watch
     * record is older than [MAX_GAP_MS] or there is none. Records of the phone are not counted.
     */
    fun minutesSending(records: List<SC>, now: Long): Long {
        // One record per device and time: a Wear OS watch writes one per window, and the longest one carries
        // all windows (an older watch app leaves the shorter ones partly empty), as in watchSteps.
        val newestFirst = records.asSequence()
            .filter { it.device != PHONE_STEPS_DEVICE && it.timestamp <= now }
            .groupBy { it.device to it.timestamp }.values
            .map { same -> same.maxBy { it.duration } }
            .sortedByDescending { it.timestamp }
        val newest = newestFirst.firstOrNull() ?: return 0
        if (now - newest.timestamp > MAX_GAP_MS) return 0
        val breakAt = (1 until newestFirst.size).firstOrNull { newestFirst[it - 1].timestamp - newestFirst[it].timestamp > MAX_GAP_MS } ?: newestFirst.size
        val sending = newestFirst.subList(0, breakAt)
        // The newest record from before a reset: a newer record of the run holds fewer steps than it proves.
        // Counting started with the record after it.
        val beforeReset = sending.indices.firstOrNull { older -> (0 until older).any { counterReset(sending[older], sending[it]) } }
        val start = if (beforeReset != null) sending[beforeReset - 1] else sending.last()
        return (now - start.timestamp) / 60_000L
    }

    /**
     * The log line when the start-up guard applies to [steps], null when it does not. It applies to steps of
     * a watch with at most [START_UP_MAX_STEPS] in the hour, when the watch has been counting for less than
     * [START_UP_MINUTES] ([minutesSending] over the records [load] gives for the last [HISTORY_MS]). The
     * records are read only in that case, never for the steps of the phone.
     */
    suspend fun startUpLog(steps: MonitorSteps, now: Long, load: suspend (from: Long, to: Long) -> List<SC>): String? {
        if (!steps.fromWatch || steps.last60 > START_UP_MAX_STEPS) return null
        val minutes = minutesSending(load(now - HISTORY_MS, now), now)
        return if (minutes < START_UP_MINUTES) initialisingLog(minutes) else null
    }
}
