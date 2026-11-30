package app.aaps.kusi.calmhome.model

/**
 * The one context row above the facts, in thumb reach: the highest-priority state with its fixing verb (design §4.5).
 * First match wins. Pure, display only; the verbs only navigate to existing AAPS screens (or are the stock Stop).
 *
 * | # | state                                   | row                     |
 * |---|-----------------------------------------|-------------------------|
 * | 1 | manual bolus running, or ended < 60 s ago | [ContextRow.BolusRunning] (Stop), [ContextRow.BolusDone] |
 * | 2 | pod fault / pod suspended / loop not running / pump not reached | [ContextRow.PodFault] (Open pod), [ContextRow.PodSuspended] (Open pod), [ContextRow.LoopNotRunning] (Check loop), [ContextRow.PumpNotReached] (Open pod) |
 * | 3 | LOW, URGENT LOW, carbs required          | [ContextRow.Low], [ContextRow.CarbsRequired] (Carbs eaten; the carbs row also OK, [CarbsAck]) |
 * | 4 | no glucose from 12 min                  | [ContextRow.NoGlucose] (Open CGM app) |
 * | 4b | readings flat or doubled (C05)         | [ContextRow.BgQualityRow] (Open CGM app) |
 * | 5 | eat reminder                            | [ContextRow.EatReminder] (the stock banner) |
 * | 6 | paused, disconnected, clock-change pause, super bolus | [ContextRow.ModeRow] |
 * | 7 | "In range 24 h" on, nothing else to say | [ContextRow.InRange24h] (quiet, no verb) |
 *
 * Said once (29 Nov, QA of pair 1605): the URGENT banner above ([Input.banner]) is never repeated by the row.
 *
 * | banner shows                | row                                                                                   |
 * |-----------------------------|---------------------------------------------------------------------------------------|
 * | pod / pump not reached      | no [ContextRow.PumpNotReached]: the slot goes to the next rung (a LOW keeps its row); Open pod = the red Pod segment ("Not reached"), More → Devices. [ContextRow.LoopNotRunning] drops what the pod runs (the banner says it) |
 * | loop not running            | no [ContextRow.LoopNotRunning]: the slot goes to the next rung; Check loop = the Loop segment; what the pump delivers stays as the loop line (CalmStateMapper) |
 * | no glucose readings         | [ContextRow.NoGlucose] keeps its age and Open CGM app (the Sensor segment may give its room in an alarm), not the banner's sentence |
 * | pod fault                   | [ContextRow.PodFault] as it is: "Change the pod" and Record pen dose are the next step, not the banner's words (C23) |
 * | newer URGENT (any other)    | every row as it is: "Pod not reached since 14:28" says it, with what the pod runs      |
 */
object ContextSlot {

    data class Input(
        /** a manual (not SMB) bolus is being delivered */
        val bolus: ContextRow.BolusRunning?,
        val podFault: Boolean,
        val loopNotRunning: Boolean,
        val tempBasal: TempBasalNow?,
        val pumpUnreachable: Boolean,
        /** range of the shown or, when stale, the last value; null without a reading */
        val range: GlucoseRange?,
        /** the reading is 12 min old or older, or there is none */
        val glucoseOld: Boolean,
        /** whole minutes since the last reading, null = none */
        val glucoseAgeMin: Long?,
        /** carbs AAPS posted as required, 0 = none */
        val carbsReq: Int,
        val eatReminder: Boolean,
        val modeRow: ContextRow.ModeRow?,
        /** the newest carbs entered in the last [CARBS_RECORDED_MS], null = none */
        val recordedCarbs: CarbsRecord? = null,
        /** the pod or pump is suspended without a fault (CalmStateMapper.podSuspended) */
        val podSuspended: Boolean = false,
        /** a manual bolus ended less than 60 s ago (Loop adoption 3), shown when no bolus runs */
        val bolusDone: ContextRow.BolusDone? = null,
        /** C05: AAPS flags the readings FLAT or DOUBLED */
        val bgQuality: BgQuality = BgQuality.OK,
        /** C37: the setting is on and the widgets' 24 h figure is known */
        val inRange24h: Int? = null,
        /** whole minutes since the last loop run, for "Loop not running · 16 min" (MF3) */
        val loopAgeMin: Long? = null,
        /** time of AAPS's "pump unreachable" notification, for "Pod not reached since 14:05" */
        val pumpUnreachableSince: Long? = null,
        /** re-panel 1603: what the active APS does on FLAT readings, for the quality row; null = unknown */
        val flatLoop: FlatLoop? = null,
        /**
         * The kind of the URGENT banner shown above (the newest URGENT notification), null = no banner. Said once: a row
         * never repeats what the banner shows (see the table above).
         */
        val banner: BannerKind? = null,
        /**
         * The owner's OK on "Carbs needed" still holds ([CarbsAck.hides]): [ContextRow.CarbsRequired] gives the slot to the
         * next rung. Never a LOW or URGENT LOW row: those come first and cannot be acknowledged.
         */
        val carbsAcked: Boolean = false,
        /**
         * The old reading ([glucoseOld]) is under 54 mg/dL ([CalmStateMapper.lastUrgent]): its row is LOW ("Last reading was
         * low"), and like URGENT LOW it is never hidden (owner, 30 Nov 2026; dosing review R9-2)
         */
        val lastUrgent: Boolean = false
    )

    /** "20 g recorded 03:13" stays on the low / carbs row this long after the carbs were entered */
    const val CARBS_RECORDED_MS = 30 * 60 * 1000L

    /** The newest valid carbs entry not older than [CARBS_RECORDED_MS] (and not in the future), from [carbs] (time, grams) */
    fun recordedCarbs(carbs: List<CarbsRecord>, now: Long): CarbsRecord? =
        carbs.filter { it.grams > 0 && it.at <= now + 60_000L && now - it.at < CARBS_RECORDED_MS }.maxByOrNull { it.at }

    /**
     * The row for [i], skipping the kinds in [hidden] (CHANGE 3, [RowDismiss]: first match of the rest wins). Family
     * rules: a hidden LOW also hides "Carbs needed" while glucose is low (the LOW row carried AAPS's amount), and a
     * hidden stale low ("Last glucose was low") also hides "No glucose" (the data-lost rule brings the LOW back). The
     * rows of priority 1 and 2 have no kind and are never hidden, and neither is URGENT LOW (owner, 30 Nov 2026), whatever
     * [hidden] holds: a LOW dismissal never hides it, nor an old reading under 54 mg/dL ([Input.lastUrgent], R9-2). "In
     * range 24 h" never stands in for a hidden row (review 1610 F2): it shows only where it is the row without any
     * dismissal, so a hidden LOW or "No glucose" leaves the slot empty, never a cheerful "In range 24 h · 87 %" under a
     * red number.
     */
    fun pick(i: Input, hidden: Set<RowDismiss.Kind> = emptySet()): ContextRow? {
        if (hidden.isEmpty()) return pickShown(i, hidden, lowHidden = false)
        val lowHidden = RowDismiss.Kind.LOW in hidden && i.range == GlucoseRange.LOW && !i.lastUrgent
        val shown = pickShown(i, hidden, lowHidden)
        return shown.takeUnless { it is ContextRow.InRange24h && pickShown(i, emptySet(), lowHidden = false) !is ContextRow.InRange24h }
    }

    private fun pickShown(i: Input, hidden: Set<RowDismiss.Kind>, lowHidden: Boolean): ContextRow? = when {
        i.bolus != null                                                -> i.bolus
        i.bolusDone != null                                            -> i.bolusDone
        i.podFault                                                     -> ContextRow.PodFault
        i.podSuspended                                                 -> ContextRow.PodSuspended
        // said once: a banner that shows the same alarm keeps it, and the slot goes to the next rung
        i.loopNotRunning && i.banner != BannerKind.LOOP_NOT_RUNNING    ->
            ContextRow.LoopNotRunning(i.tempBasal, i.loopAgeMin, pumpInBanner = i.banner == BannerKind.PUMP_UNREACHABLE)

        i.pumpUnreachable && i.banner != BannerKind.PUMP_UNREACHABLE   -> ContextRow.PumpNotReached(i.pumpUnreachableSince, PumpRuns(i.tempBasal))
        i.range == GlucoseRange.URGENT_LOW                             -> ContextRow.Low(urgent = true, carbsReq = i.carbsReq.coerceAtLeast(0), stale = i.glucoseOld, recorded = i.recordedCarbs)
        i.range == GlucoseRange.LOW && !lowHidden                      ->
            ContextRow.Low(urgent = false, carbsReq = i.carbsReq.coerceAtLeast(0), stale = i.glucoseOld, recorded = i.recordedCarbs, lastUrgent = i.lastUrgent)

        i.carbsReq > 0 && !i.glucoseOld && !i.carbsAcked && RowDismiss.Kind.CARBS !in hidden && !lowHidden ->
            ContextRow.CarbsRequired(i.carbsReq, i.recordedCarbs)

        i.glucoseOld && RowDismiss.Kind.NO_GLUCOSE !in hidden && !lowHidden -> ContextRow.NoGlucose(i.glucoseAgeMin, loopInBanner = i.banner == BannerKind.NO_READINGS)
        i.bgQuality != BgQuality.OK && RowDismiss.Kind.BG_QUALITY !in hidden -> ContextRow.BgQualityRow(i.bgQuality, i.flatLoop.takeIf { i.bgQuality == BgQuality.FLAT })
        i.eatReminder && RowDismiss.Kind.EAT_REMINDER !in hidden       -> ContextRow.EatReminder
        i.modeRow != null && RowDismiss.Kind.MODE !in hidden           -> i.modeRow
        i.inRange24h != null && RowDismiss.Kind.IN_RANGE !in hidden    -> ContextRow.InRange24h(i.inRange24h)
        else                                                           -> null
    }

    /**
     * The row's place in the pick order (0 first): a row higher than the Undo strip's replaces it at once, a lower one
     * waits for it (DISMISS_SPEC §6)
     */
    fun rank(row: ContextRow): Int = when (row) {
        is ContextRow.BolusRunning     -> 0
        is ContextRow.BolusDone        -> 1
        ContextRow.PodFault            -> 2
        ContextRow.PodSuspended        -> 3
        is ContextRow.LoopNotRunning   -> 4
        is ContextRow.PumpNotReached   -> 5
        is ContextRow.Low              -> 6
        is ContextRow.CarbsRequired    -> 7
        is ContextRow.NoGlucose        -> 8
        is ContextRow.BgQualityRow     -> 9
        ContextRow.EatReminder         -> 10
        is ContextRow.ModeRow          -> 11
        is ContextRow.InRange24h       -> 12
    }
}
