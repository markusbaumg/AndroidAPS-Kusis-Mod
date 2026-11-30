package app.aaps.kusi.calmhome.model

import app.aaps.kusi.widget.WidgetLogic

/**
 * State changes at the exact moment (Loop adoption 5). Besides the stock 30 s tick, Calm home re-reads its state once at
 * the next threshold, so a stale strike or a late loop never waits up to 30 s. Pure: the host waits for
 * [next] with one `delay` while Calm home is in the foreground; no polling.
 *
 * Thresholds: reading + 6 min (forecast hidden), + 12 min (stale), + 30 min (no data); loop run + 6 and + 15 min; the
 * end of a pause, a disconnect or a TT; just bolused + 60 s and + 15 min; the bolus result's 60 s; the carbs trace's
 * 15 min; the end of the OK on "Carbs needed" ([CarbsAck.HOLD_MS]); the time limit of every dismissal ([RowDismiss.backBy]).
 */
object CalmTimers {

    private const val MIN = 60_000L

    /** Every threshold of [i] as a time, unsorted */
    fun thresholds(i: CalmInput, ttEnd: Long? = null): List<Long> = buildList {
        i.bgTimestamp?.let { t ->
            add(t + ForecastRule.OLD_MIN * MIN)
            add(t + WidgetLogic.STALE_MS)
            add(t + WidgetLogic.NO_DATA_MS)
        }
        i.lastLoopRun?.let { t ->
            add(t + LoopWords.AMBER_MIN * MIN)
            add(t + LoopWords.RED_MIN * MIN)
        }
        i.modeEndsAt?.let { add(it) }
        ttEnd?.let { add(it) }
        i.lastBolus?.let { b ->
            add(b.at + WidgetLogic.RECENT_BOLUS_MS)
            add(b.at + InsulinRules.JUST_BOLUSED_MS)
        }
        i.bolusEnd?.let { add(it.endedAt + CalmStateMapper.BOLUS_DONE_MS) }
        i.lastCarbs?.let { add(it.at + CalmStateMapper.CARBS_TRACE_MS) }
        i.carbsAck?.let { add(it.at + CarbsAck.HOLD_MS) }
        // CHANGE 3: each dismissal's time limit, and the eat reminder's ring while its row is hidden
        i.dismissals.values.forEach { d ->
            add(RowDismiss.backBy(d))
            if (d.kind == RowDismiss.Kind.EAT_REMINDER) i.eatReminderEndsAt?.let { add(it) }
        }
    }

    /** The next threshold after [now] (at most [maxAheadMs] ahead), null = none */
    fun next(i: CalmInput, now: Long, ttEnd: Long? = null, maxAheadMs: Long = 60 * MIN): Long? =
        thresholds(i, ttEnd).filter { it > now && it - now <= maxAheadMs }.minOrNull()
}
