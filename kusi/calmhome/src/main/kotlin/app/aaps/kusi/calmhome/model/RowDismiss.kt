package app.aaps.kusi.calmhome.model

import app.aaps.kusi.widget.WidgetLogic
import app.aaps.kusi.widget.WidgetLogic.Freshness

/**
 * Swipe a warning away (owner, 30 Nov 2026: "I want to be able to swipe the carbs eaten or glucose low warnings,
 * etc., away, like dismiss. I can dismiss them like we did for the carbs required, or swipe them away if I'm okay about
 * it."; DISMISS_SPEC, FINAL_SPEC §14). One pure rule: whether a dismissal the owner gave still hides its context row.
 *
 * Display only. A dismissal changes which row the slot shows ([ContextSlot.pick] with the hidden kinds), and nothing
 * else: the hero, the light ([CalmLight]), the safety locks ([SheetGuard]), the facts, Insulin, the widgets and the watch
 * read the raw state ([CalmHomeState.rawContext]); no AAPS alarm, sound, loop input, dialog or limit changes. Only the
 * CARBS kind dismisses AAPS's CARBS_REQUIRED note, as the OK did before (once the Undo strip ended without Undo). It
 * lives in memory only: a restart shows every row again.
 *
 * Every return rule brings a row back only when things get worse or change; nothing extends a hold. Checked first for
 * every kind: the clock went back by more than [CLOCK_SLACK_MS] ([Back.CLOCK]). "Fresh" is a reading under 12 min old.
 *
 * | kind | back (the row returns) | ended (dropped) | time limit |
 * |---|---|---|---|
 * | [Kind.LOW] | URGENT LOW, also an old reading under 54 mg/dL ([Back.WORSE]); a reading since the dismissal [LOW_FALL_MGDL] or more below the snapshot ([Back.WORSE]); fresh → stale or stale → no data ([Back.DATA_LOST]); stale → fresh and still low ([Back.CHANGED]); AAPS's carbsReq ≥ snapshot + [CARBS_RISE_G] g ([Back.MORE_CARBS]) | a fresh reading ≥ [LOW_END_MGDL], or any reading since the dismissal ≥ [LOW_END_MGDL] | [LOW_HOLD_MS] |
 * | [Kind.CARBS] | [CarbsAck] unchanged: LOW ([Back.WORSE]), carbs entered, +5 g | AAPS stopped asking | [CarbsAck.HOLD_MS] |
 * | [Kind.NO_GLUCOSE] | the reading's age crosses [NO_DATA_MIN] ([Back.DATA_LOST]) | a fresh reading, or any reading newer than the dismissal's | [HOLD_MS] |
 * | [Kind.BG_QUALITY] | FLAT ↔ DOUBLED ([Back.CHANGED]) | quality OK on a fresh reading | [HOLD_MS] |
 * | [Kind.EAT_REMINDER] | it rings ([Back.WORSE]); +5 min or a new reminder ([Back.CHANGED]) | stopped | [HOLD_MS] |
 * | [Kind.MODE] | another mode or a new end time ([Back.CHANGED]) | the mode ends | [MODE_HOLD_MS]; Disconnected [SNOOZE_MS] |
 * | [Kind.IN_RANGE] | [TIR_DROP] points or more below the snapshot ([Back.WORSE]) | the setting is off | [IN_RANGE_HOLD_MS] |
 *
 * Further rules: carbs entered does not bring LOW back (the person is treating it). [ContextSlot.pick] adds the family
 * rules: a hidden LOW also hides "Carbs needed" while glucose is low, and a hidden stale low also hides "No glucose"
 * (until the data-lost rule brings the LOW back); it never hides an URGENT LOW row, whatever is held.
 *
 * Not swipeable ([kindOf] null): a running or finished bolus, a pod fault, a suspended pod, the loop not running, the
 * pump not reached (they need action or say what the pump delivers now, DESIGN_AND_PLAN §7), and URGENT LOW, also as
 * "Last reading was low" (the owner, 30 Nov 2026: "swipe-to-dismiss for everything except Loop not running / Pump-Pod
 * not reached and URGENT LOW"; LOW keeps its swipe and its OK).
 */
object RowDismiss {

    /** What a dismissal hides: one per kind at most */
    enum class Kind { LOW, CARBS, NO_GLUCOSE, BG_QUALITY, EAT_REMINDER, MODE, IN_RANGE }

    /** Why a dismissal no longer holds. [ENDED]: the condition is over (when it starts again it is a new episode) */
    enum class Back { WORSE, CHANGED, MORE_CARBS, CARBS_ENTERED, DATA_LOST, TIME, CLOCK, ENDED }

    /** The row's name in the Undo strip and in More ("Low hidden · back by 14:47") */
    enum class Name { CARBS_NEEDED, LOW, LAST_LOW, NO_GLUCOSE, FROZEN, DOUBLED, EAT_REMINDER, PAUSE, SUPER_BOLUS, DISCONNECTED, IN_RANGE }

    private const val MIN = 60_000L

    /** A clock that is this much behind the dismissal (a time change) ends it: a hold must never stretch */
    const val CLOCK_SLACK_MS = 60_000L

    /** LOW: the "rule of 15" */
    const val LOW_HOLD_MS = 15 * MIN

    /** No glucose, BG quality, eat reminder */
    const val HOLD_MS = 30 * MIN

    /** Paused, clock-change pause, super bolus */
    const val MODE_HOLD_MS = 60 * MIN

    /** Pump disconnected: a short snooze only (insulin is off; the capsule and the red loop line keep saying it) */
    const val SNOOZE_MS = 15 * MIN

    /** In range 24 h */
    const val IN_RANGE_HOLD_MS = 6 * 60 * MIN

    /** A reading this much below the dismissal's brings LOW back: 9 mg/dL (0,5 mmol/L) */
    const val LOW_FALL_MGDL = 9.0

    /** A fresh reading at or above this ends a LOW dismissal: 76 mg/dL (4,2 mmol/L, 0,3 above LOW: a flicker is one episode) */
    const val LOW_END_MGDL = 76.0

    /** AAPS asking for this many grams more than at the dismissal brings LOW back */
    const val CARBS_RISE_G = 5

    /** "In range 24 h" this many points below the dismissal's brings it back */
    const val TIR_DROP = 5

    /** No data from this age (minutes) */
    const val NO_DATA_MIN = 30L

    /** What the row showed when it was dismissed (at the commit of the swipe, never at its start) */
    sealed interface Snapshot {

        /** LOW (never URGENT LOW, [kindOf]): the reading (fresh or last), stale (12 min), no data (30 min), AAPS's carbsReq */
        data class Low(val mgdl: Double, val stale: Boolean, val noData: Boolean, val carbsReq: Int) : Snapshot

        /** CARBS: today's [CarbsAck] */
        data class Carbs(val ack: CarbsAck.Ack) : Snapshot

        /** NO_GLUCOSE: the reading's age in minutes and its time, null = no reading */
        data class NoGlucose(val ageMin: Long?, val bgAt: Long? = null) : Snapshot

        data class Quality(val quality: BgQuality) : Snapshot

        /** EAT_REMINDER: the stock timer's start and end, and whether it had rung */
        data class Eat(val startedAt: Long?, val endsAt: Long?, val rung: Boolean) : Snapshot

        /** MODE: the row as it was (its mode and its end) */
        data class Mode(val row: ContextRow.ModeRow) : Snapshot

        data class InRange(val percent: Int) : Snapshot
    }

    /** The owner's dismissal of a row of [kind] at [at] (the state's time), what it showed then, and its name */
    data class Dismissal(val kind: Kind, val at: Long, val snapshot: Snapshot, val name: Name)

    /** What the rule reads now, from the same input the screen is drawn from ([of]) */
    data class Now(
        val now: Long,
        val bgMgdl: Double?,
        val bgAt: Long?,
        /** the reading is under 12 min old */
        val fresh: Boolean,
        /** no reading, or 30 min or older */
        val noData: Boolean,
        /** whole minutes since the reading, null = none */
        val ageMin: Long?,
        /** the hero's range (a stale low counts as low, also under 54 mg/dL: see [lastUrgent]) */
        val range: GlucoseRange?,
        val carbsReq: Int,
        /** the host's recent readings, for the lowest since a dismissal */
        val readings: List<CurvePoint> = emptyList(),
        /** AAPS's BG quality of a fresh reading (OK when stale) */
        val quality: BgQuality = BgQuality.OK,
        val eatReminder: Boolean = false,
        val eatStartedAt: Long? = null,
        val eatEndsAt: Long? = null,
        val modeRow: ContextRow.ModeRow? = null,
        val tirSetting: Boolean = false,
        val tir: Int? = null,
        /** the CARBS kind's own view ([CarbsAck.of]) */
        val carbs: CarbsAck.Now = CarbsAck.Now(now, carbsReq, low = false, carbs = emptySet())
    ) {

        /** an old reading under 54 mg/dL ([CalmStateMapper.lastUrgent]): its row cannot be dismissed, like URGENT LOW */
        val lastUrgent: Boolean get() = CalmStateMapper.lastUrgent(bgMgdl, fresh)

        companion object {

            /** The rule's view of [i]; [modeRow] as the mapper computes it ([CalmStateMapper.modeRow]) */
            fun of(i: CalmInput, modeRow: ContextRow.ModeRow? = CalmStateMapper.modeRow(i)): Now {
                val freshness = CalmStateMapper.freshness(i)
                val fresh = freshness == Freshness.FRESH
                val bg = i.bgMgdl
                val range = when {
                    bg == null -> null
                    fresh      -> CalmStateMapper.range(bg, i.trend)
                    else       -> CalmStateMapper.lastRange(bg)
                }
                val age = i.bgTimestamp?.let { WidgetLogic.ageMinutes(it, i.now) }
                return Now(
                    now = i.now,
                    bgMgdl = bg,
                    bgAt = i.bgTimestamp,
                    fresh = fresh && bg != null,
                    noData = bg == null || age == null || age >= NO_DATA_MIN,
                    ageMin = if (bg == null) null else age,
                    range = range,
                    carbsReq = i.carbsReq,
                    readings = i.recentReadings,
                    quality = if (fresh) i.bgQuality else BgQuality.OK,
                    eatReminder = i.eatReminder,
                    eatStartedAt = i.eatReminderStartedAt,
                    eatEndsAt = i.eatReminderEndsAt,
                    modeRow = modeRow,
                    tirSetting = i.tirSetting,
                    tir = i.tir24h,
                    carbs = CarbsAck.of(i)
                )
            }
        }
    }

    /**
     * The kind a swipe on [row] dismisses; null = not swipeable (it never moves, and has no OK or Hide action). URGENT LOW
     * is not swipeable (owner, 30 Nov 2026), also when it is stale: an old reading under 54 mg/dL, which the row shows as
     * "Last reading was low" ([ContextRow.Low.lastUrgent], dosing review R9-2)
     */
    fun kindOf(row: ContextRow?): Kind? = when (row) {
        is ContextRow.Low            -> if (row.urgent || row.lastUrgent) null else Kind.LOW
        is ContextRow.CarbsRequired  -> Kind.CARBS
        is ContextRow.NoGlucose      -> Kind.NO_GLUCOSE
        is ContextRow.BgQualityRow   -> Kind.BG_QUALITY
        ContextRow.EatReminder       -> Kind.EAT_REMINDER
        is ContextRow.ModeRow        -> Kind.MODE
        is ContextRow.InRange24h     -> Kind.IN_RANGE
        is ContextRow.BolusRunning, is ContextRow.BolusDone, ContextRow.PodFault, ContextRow.PodSuspended,
        is ContextRow.LoopNotRunning, is ContextRow.PumpNotReached, null -> null
    }

    /** The row's name; null for a row that cannot be dismissed. Also its identity: a change during a drag cancels it */
    fun nameOf(row: ContextRow?): Name? = when (row) {
        is ContextRow.Low              -> when {
            row.urgent || row.lastUrgent -> null
            row.stale                    -> Name.LAST_LOW
            else                         -> Name.LOW
        }

        is ContextRow.CarbsRequired    -> Name.CARBS_NEEDED
        is ContextRow.NoGlucose        -> Name.NO_GLUCOSE
        is ContextRow.BgQualityRow     -> if (row.quality == BgQuality.DOUBLED) Name.DOUBLED else Name.FROZEN
        ContextRow.EatReminder         -> Name.EAT_REMINDER
        is ContextRow.Paused,
        is ContextRow.ClockChangePause -> Name.PAUSE
        is ContextRow.SuperBolus       -> Name.SUPER_BOLUS
        is ContextRow.Disconnected     -> Name.DISCONNECTED
        is ContextRow.InRange24h       -> Name.IN_RANGE
        else                           -> null
    }

    /** A short snooze ("hidden · back by"), not a hide: Pump disconnected */
    fun snooze(d: Dismissal): Boolean = (d.snapshot as? Snapshot.Mode)?.row is ContextRow.Disconnected

    /**
     * The dismissal of [row] now, from [n]: the snapshot at the commit; null = not swipeable or nothing to hide (a
     * "Carbs needed" row while AAPS no longer asks)
     */
    fun dismiss(row: ContextRow, n: Now): Dismissal? {
        val kind = kindOf(row) ?: return null
        val name = nameOf(row) ?: return null
        val snapshot: Snapshot = when (kind) {
            Kind.LOW          -> Snapshot.Low(
                mgdl = n.bgMgdl ?: return null, stale = !n.fresh, noData = n.noData, carbsReq = n.carbsReq.coerceAtLeast(0)
            )

            Kind.CARBS        -> Snapshot.Carbs(CarbsAck.ack(n.carbs) ?: return null)
            Kind.NO_GLUCOSE   -> Snapshot.NoGlucose(n.ageMin, n.bgAt.takeIf { n.bgMgdl != null })
            Kind.BG_QUALITY   -> Snapshot.Quality((row as ContextRow.BgQualityRow).quality)
            Kind.EAT_REMINDER -> Snapshot.Eat(n.eatStartedAt, n.eatEndsAt, rung = n.eatEndsAt != null && n.now >= n.eatEndsAt)
            Kind.MODE         -> Snapshot.Mode(row as ContextRow.ModeRow)
            Kind.IN_RANGE     -> Snapshot.InRange((row as ContextRow.InRange24h).percent)
        }
        val at = (snapshot as? Snapshot.Carbs)?.ack?.at ?: n.now
        return Dismissal(kind, at, snapshot, name)
    }

    /** How long [d] holds at most */
    fun holdMs(d: Dismissal): Long = when (d.kind) {
        Kind.LOW          -> LOW_HOLD_MS
        Kind.CARBS        -> CarbsAck.HOLD_MS
        Kind.NO_GLUCOSE,
        Kind.BG_QUALITY,
        Kind.EAT_REMINDER -> HOLD_MS
        Kind.MODE         -> if (snooze(d)) SNOOZE_MS else MODE_HOLD_MS
        Kind.IN_RANGE     -> IN_RANGE_HOLD_MS
    }

    /** "back by": the time limit, so the strip never promises a time it breaks (the row can come earlier) */
    fun backBy(d: Dismissal): Long = d.at + holdMs(d)

    /** Why [d] no longer holds, null = it still does. CLOCK first, then the kind's rules (the table above) */
    fun back(d: Dismissal, n: Now): Back? {
        val elapsed = n.now - d.at
        if (elapsed < -CLOCK_SLACK_MS) return Back.CLOCK
        val byKind: Back? = when (val s = d.snapshot) {
            is Snapshot.Low       -> {
                val lowest = (n.readings.filter { it.t > d.at }.map { it.mgdl } + listOfNotNull(n.bgMgdl?.takeIf { n.fresh && (n.bgAt ?: 0L) > d.at })).minOrNull()
                // review 1610 M1: a reading since the dismissal at or above the end also ends it, so a new low that
                // started while Calm home was not drawn (screen off, Full AAPS: no settle) is never hidden by the old one
                val endedSince = n.readings.any { it.t > d.at && it.mgdl >= LOW_END_MGDL }
                when {
                    n.fresh && (n.bgMgdl ?: 0.0) >= LOW_END_MGDL || endedSince        -> Back.ENDED
                    // owner, 30 Nov 2026: a LOW dismissal never hides an URGENT LOW (that row cannot be dismissed), nor an
                    // old reading under 54 mg/dL (one that arrives already old, R9-2)
                    n.range == GlucoseRange.URGENT_LOW || n.lastUrgent                -> Back.WORSE
                    lowest != null && lowest <= s.mgdl - LOW_FALL_MGDL + 1e-9         -> Back.WORSE
                    (!s.stale && !n.fresh) || (!s.noData && n.noData)                 -> Back.DATA_LOST
                    // review 1610 L3: a stale low dismissed, fresh data back and still low: the row is new ("Glucose is low"
                    // with Carbs eaten, not "Last reading low")
                    s.stale && n.fresh                                                -> Back.CHANGED
                    n.carbsReq >= s.carbsReq + CARBS_RISE_G                           -> Back.MORE_CARBS
                    else                                                              -> null
                }
            }

            is Snapshot.Carbs     -> when (CarbsAck.back(s.ack, n.carbs)) {
                CarbsAck.Back.LOW           -> Back.WORSE
                CarbsAck.Back.CARBS_ENTERED -> Back.CARBS_ENTERED
                CarbsAck.Back.MORE_CARBS    -> Back.MORE_CARBS
                CarbsAck.Back.REQUEST_ENDED -> Back.ENDED
                CarbsAck.Back.TIME          -> Back.TIME
                null                        -> null
            }

            is Snapshot.NoGlucose -> when {
                n.fresh                                                                          -> Back.ENDED
                // review 1610 L4: a reading newer than the dismissal's means data came back in between (maybe while Calm
                // home was not drawn): the gap the owner dismissed is over, a new one shows again
                n.bgAt != null && (s.bgAt == null || n.bgAt > s.bgAt)                             -> Back.ENDED
                s.ageMin != null && s.ageMin < NO_DATA_MIN && (n.ageMin ?: 0L) >= NO_DATA_MIN    -> Back.DATA_LOST
                else                                                                             -> null
            }

            is Snapshot.Quality   -> when {
                n.fresh && n.quality == BgQuality.OK                       -> Back.ENDED
                n.quality != BgQuality.OK && n.quality != s.quality         -> Back.CHANGED
                else                                                        -> null
            }

            is Snapshot.Eat       -> when {
                !n.eatReminder                                              -> Back.ENDED
                n.eatStartedAt != s.startedAt || n.eatEndsAt != s.endsAt    -> Back.CHANGED
                !s.rung && n.eatEndsAt != null && n.now >= n.eatEndsAt      -> Back.WORSE
                else                                                        -> null
            }

            is Snapshot.Mode      -> when {
                n.modeRow == null                                           -> Back.ENDED
                n.modeRow != s.row                                          -> Back.CHANGED
                else                                                        -> null
            }

            is Snapshot.InRange   -> when {
                !n.tirSetting                                               -> Back.ENDED
                n.tir != null && n.tir <= s.percent - TIR_DROP              -> Back.WORSE
                else                                                        -> null
            }
        }
        return byKind ?: Back.TIME.takeIf { elapsed >= holdMs(d) }
    }

    /** [d] while it holds, else null: an ended dismissal is dropped for good */
    fun keep(d: Dismissal?, n: Now): Dismissal? = d?.takeIf { back(it, n) == null }

    /** [d] hides its row now */
    fun hides(d: Dismissal?, n: Now): Boolean = keep(d, n) != null

    /** The kinds the dismissals in [ds] hide now */
    fun hidden(ds: Collection<Dismissal>, n: Now): Set<Kind> = ds.filter { hides(it, n) }.mapTo(mutableSetOf()) { it.kind }
}
