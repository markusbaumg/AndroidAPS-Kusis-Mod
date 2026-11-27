package app.aaps.implementation.maintenance.kusi

import app.aaps.core.data.time.T
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.keys.kusi.KusiHistoryIntKey
import app.aaps.core.keys.kusi.KusiHistoryIntNonKey

/**
 * KUSI: the number of history days `PeriodicMaintenance` keeps, from the setting [KusiHistoryIntKey.KeepDays]
 * instead of the fixed `KEEP_DAYS`.
 *
 * `PeriodicMaintenance` calls this at three places marked `// KUSI: history-days`; everything else there is
 * stock, in particular the clock-jump limit (the cutoff moves forward by at most `MAX_CUTOFF_STEP` per pass).
 */
object KusiHistoryKeep {

    /**
     * The days to keep. Never below [KusiHistoryIntKey.MIN_DAYS] and never above [KusiHistoryIntKey.MAX_DAYS],
     * whatever is stored: `Preferences` does not clamp on reading, and a small number here would delete history
     * the loop needs. A stored value below 1 is not a number of days any build could have saved: stock is used.
     */
    fun keepDays(preferences: Preferences): Long {
        val stored = preferences.get(KusiHistoryIntKey.KeepDays)
        if (stored < 1) return KusiHistoryIntKey.DEFAULT_DAYS.toLong()
        return stored.coerceIn(KusiHistoryIntKey.MIN_DAYS, KusiHistoryIntKey.MAX_DAYS).toLong()
    }

    /**
     * How far the cutoff may move forward in this pass on top of the stock step, in milliseconds, because the
     * setting was lowered since the last pass.
     *
     * The stock limit assumes a fixed number of days: the cutoff of a pass is about one day after the cutoff of
     * the pass before, and a bigger step means the clock jumped. Lowering the setting from 186 to 16 days moves
     * the wanted cutoff 170 days forward at once; without this the limit would let it advance two days per
     * daily pass, and the new setting would be reached only after about 170 days. The allowance is exactly the
     * number of days the setting went down, so a clock jump on top of it is still held back as in stock. It is
     * used once: [passDone] stores the new number.
     *
     * 0 when the setting was not lowered, and when no pass has stored its days yet (first pass after the
     * update from 3.4: `PeriodicMaintenance` then starts from `lastRun - keepDays`, as stock does).
     */
    fun loweredByMs(preferences: Preferences, keepDays: Long): Long {
        val last = preferences.get(KusiHistoryIntNonKey.LastKeepDays).coerceAtMost(KusiHistoryIntKey.MAX_DAYS).toLong()
        return if (last > keepDays) T.days(last - keepDays).msecs() else 0L
    }

    /** Called after a cleanup pass that ran with [keepDays]. */
    fun passDone(preferences: Preferences, keepDays: Long) {
        if (preferences.get(KusiHistoryIntNonKey.LastKeepDays).toLong() != keepDays)
            preferences.put(KusiHistoryIntNonKey.LastKeepDays, keepDays.toInt())
    }
}
