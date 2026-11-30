package app.aaps.kusi.calmhome.model

import app.aaps.kusi.widget.WidgetLogic
import app.aaps.kusi.widget.WidgetLogic.Freshness

/**
 * The one-tap **OK** on the "Carbs needed" row (owner, 29 Nov 2026: "right now it shows me carbs needed i want an easy
 * way of acking that"). One pure rule: whether an OK the owner gave still hides the row.
 *
 * Display only. The ack hides [ContextRow.CarbsRequired] (AAPS's carbsReq while glucose is not low) and nothing else:
 * the light stays out while AAPS asks for carbs ([CalmLight.Out.CARBS]), Glance keeps "Carbs 7 g" from the loop run,
 * and AAPS's own carbs suggestion is untouched (the host also dismisses AAPS's in-app CARBS_REQUIRED notification, as a
 * dismiss in AAPS's notification list does; the loop posts it again on its next run while carbs are still required, and
 * the notes chip does not count that re-posted note while the ack holds, [CalmStateMapper]). Nothing here is read by
 * the loop, a dialog or a constraint. The ack lives in memory only: after a restart the row is back.
 *
 * The row comes back ([back], first match) when
 *
 * | # | condition                                                              | [Back]            |
 * |---|------------------------------------------------------------------------|-------------------|
 * | 1 | glucose is LOW or URGENT LOW (fresh, or the last reading was low), or a reading the screen has was below LOW since the OK (also a low that came and went while Calm home was not on the screen) | [Back.LOW] |
 * | 2 | a carbs entry appears that was not there at the OK (entered, synced, back-dated) | [Back.CARBS_ENTERED] |
 * | 3 | AAPS asks for [RISE_G] g or more above the amount the OK was given for  | [Back.MORE_CARBS] |
 * | 4 | AAPS stopped asking (carbsReq 0): its next request is a new one         | [Back.REQUEST_ENDED] |
 * | 5 | [HOLD_MS] (30 min) have passed since the OK (or the clock went back by more than [CLOCK_SLACK_MS]) | [Back.TIME] |
 *
 * LOW and URGENT LOW rows ([ContextRow.Low]) never carry this OK (they have their own, a separate dismissal with its own
 * return rules: [RowDismiss], CHANGE 3) and win the slot over the carbs row anyway; once glucose
 * was low, the ack is gone for good ([keep]), so a carbs request after the low shows its row again. After a carbs entry
 * the row shows again as soon as AAPS asks for carbs again.
 */
object CarbsAck {

    /** The OK hides the row this long at most */
    const val HOLD_MS = 30 * 60_000L

    /** AAPS asking for this many grams more than at the OK brings the row back */
    const val RISE_G = 5

    /** A clock that is this much behind the OK (a time change) ends it: the 30 min must never stretch */
    const val CLOCK_SLACK_MS = 60_000L

    /**
     * The owner's OK: given at [at] (the state's time) for [grams] (AAPS's carbsReq then), while [carbs] were the carbs
     * entries the screen knew (their times)
     */
    data class Ack(val at: Long, val grams: Int, val carbs: Set<Long>)

    /** What the rule reads now, from the same input the screen is drawn from ([of]) */
    data class Now(
        val now: Long,
        /** AAPS's carbsReq now, 0 = none */
        val carbsReq: Int,
        /** glucose is LOW or URGENT LOW (fresh), or the last reading was low (stale or no data) */
        val low: Boolean,
        /** the times of the valid carbs entries the screen knows now */
        val carbs: Set<Long>,
        /** the time of the newest reading below LOW the screen has (its 3 h of readings), null = none */
        val lastLowAt: Long? = null
    )

    /** Why the row is back */
    enum class Back { LOW, CARBS_ENTERED, MORE_CARBS, REQUEST_ENDED, TIME }

    /** The rule's view of [i]: the same range the mapper gives the hero (a stale low counts as low) */
    fun of(i: CalmInput): Now {
        val bg = i.bgMgdl
        val range = when {
            bg == null                                                -> null
            CalmStateMapper.freshness(i) == Freshness.FRESH           -> CalmStateMapper.range(bg, i.trend)
            else                                                      -> CalmStateMapper.lastRange(bg)
        }
        return Now(
            now = i.now,
            carbsReq = i.carbsReq,
            low = range == GlucoseRange.LOW || range == GlucoseRange.URGENT_LOW,
            carbs = i.carbsEntries?.toSet() ?: setOfNotNull(i.lastCarbs?.at),
            lastLowAt = i.lastLowAt
        )
    }

    /**
     * The newest reading below LOW (3,9 mmol/L, the mapper's LOW; URGENT LOW lies below it) in [readings] (time, mg/dL),
     * null = none. The host passes its 3 h of readings: a low that came and went while Calm home was not on the screen
     * (screen off, app in the background, Full AAPS) is still in them when Calm home comes back (review M1).
     */
    fun lastLowAt(readings: List<CurvePoint>): Long? = readings.filter { it.mgdl < WidgetLogic.LOW_MGDL }.maxOfOrNull { it.t }

    /** The OK given now, null while AAPS asks for nothing (the row is not there, there is nothing to acknowledge) */
    fun ack(n: Now): Ack? = if (n.carbsReq > 0) Ack(at = n.now, grams = n.carbsReq, carbs = n.carbs) else null

    /** Why [ack] no longer holds, null = it still does. First match of the table above. */
    fun back(ack: Ack, n: Now): Back? {
        val elapsed = n.now - ack.at
        return when {
            n.low || (n.lastLowAt != null && n.lastLowAt >= ack.at) -> Back.LOW
            // only an entry that was not there at the OK: an extended-carbs part falling due or an old entry leaving the
            // screen's time range is no new entry (review M2); a deleted entry does not end the OK
            !ack.carbs.containsAll(n.carbs)                          -> Back.CARBS_ENTERED
            n.carbsReq >= ack.grams + RISE_G                         -> Back.MORE_CARBS
            n.carbsReq <= 0                                          -> Back.REQUEST_ENDED
            elapsed >= HOLD_MS || elapsed < -CLOCK_SLACK_MS          -> Back.TIME
            else                                                     -> null
        }
    }

    /** [ack] while it holds, else null: an ended ack is dropped for good (a low or a new carbs entry is never undone) */
    fun keep(ack: Ack?, n: Now): Ack? = ack?.takeIf { back(it, n) == null }

    /** The "Carbs needed" row is hidden now: an ack holds and AAPS still asks for carbs */
    fun hides(ack: Ack?, n: Now): Boolean = n.carbsReq > 0 && keep(ack, n) != null
}
