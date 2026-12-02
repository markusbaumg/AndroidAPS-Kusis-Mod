package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TTPreset
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowFacts
import app.aaps.kusi.calmhome.model.insulin.PenLocks
import app.aaps.kusi.widget.LockWidgetLogic
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.kusi.widget.WidgetLogic.BasalState
import app.aaps.kusi.widget.WidgetLogic.Freshness

/**
 * Read-only snapshot Calm home is drawn from. Glucose in mg/dL (from the database, like the kusi widgets), so every
 * threshold is compared in mg/dL whatever unit the user reads. Built by the host from existing AAPS state; nothing
 * here is computed for the loop.
 */
data class CalmInput(
    val now: Long,
    val aps: Boolean,
    /** client phone without a paired master */
    val viewingOnly: Boolean = false,
    // glucose
    val mmol: Boolean = true,
    val bgMgdl: Double?,
    val bgTimestamp: Long?,
    val trend: TrendArrow?,
    /** C19: the 5-minute delta in mg/dL (AAPS's BgInfoData.delta, converted), null = unknown */
    val deltaMgdl: Double? = null,
    /** C05: AAPS's BgQualityCheck (FLAT, DOUBLED; anything else is OK) */
    val bgQuality: BgQuality = BgQuality.OK,
    /** re-panel 1603: what the active APS does on FLAT readings (from its type), null = unknown */
    val flatLoop: FlatLoop? = null,
    // loop and pump
    val mode: RM.Mode?,
    val modeEndsAt: Long? = null,
    val pumpSuspended: Boolean = false,
    val lastLoopRun: Long?,
    /** AAPS has finished starting (Config.appInitialized) */
    val appInitialized: Boolean = true,
    /** the pump is initialized (a patch pump: a pod is active) */
    val pumpInitialized: Boolean = true,
    /** a bolus waits in or runs from the command queue */
    val bolusInQueue: Boolean = false,
    val basal: BasalState = BasalState.None,
    val tempBasal: TempBasalNow? = null,
    /** the profile basal now, U/h, null = no profile (Orbit's BASAL disc, [BasalNow]) */
    val profileBasal: Double? = null,
    // insulin and carbs
    val iob: Double = 0.0,
    /** AAPS has computed the active insulin (the overview's chip has its first value); false = unknown, "–" (spec check M6) */
    val iobKnown: Boolean = true,
    val cob: Double? = null,
    /** AAPS has computed the active carbs; false = unknown, "–" (spec check M6) */
    val cobKnown: Boolean = true,
    val carbsReq: Int = 0,
    val lastBolus: LastBolus? = null,
    /** a bolus being delivered: amount, delivered so far, SMB or not */
    val bolus: RunningBolus? = null,
    /** Loop adoption 3: the last manual bolus that ended (planned amount, Stop pressed, start and end), null = none */
    val bolusEnd: BolusEnd? = null,
    /** Loop adoption 6: the newest valid carbs entry (any source), null = none */
    val lastCarbs: CarbsRecord? = null,
    /** carbs entered recently ("20 g recorded 03:13"), see ContextSlot.recordedCarbs */
    val recordedCarbs: CarbsRecord? = null,
    /** this phone's role allows the AAPS insulin dialogs (calculator or insulin dialog); always true on a master */
    val insulinAllowed: Boolean = true,
    // devices
    val patchPump: Boolean = true,
    val pod: DeviceLife.Life? = null,
    val sensor: DeviceLife.Life? = null,
    /** Loop adoption 1: the reservoir as the pump reports it, and the stock status-light levels (U) */
    val reservoir: Reservoir? = null,
    val resWarningU: Int = 80,
    val resCriticalU: Int = 10,
    /** C35: a Dash past its critical age, the driver's own end time; null = not known (then "3d old") */
    val podStopsAt: Long? = null,
    /** Loop adoption 9: AAPS's command queue is executing a pump command now */
    val queueWorking: Boolean = false,
    // AAPS notifications (the in-app list)
    val notes: List<Note> = emptyList(),
    val eatReminder: Boolean = false,
    // target
    val target: String = "",
    val targetActive: Boolean = false,
    /** the temp target active now (database), null = none */
    val tt: TtNow? = null,
    /** this phone's role allows the AAPS temp-target screen and presets (ElementType.TEMP_TARGET_MANAGEMENT) */
    val ttAllowed: Boolean = true,
    /** the owner's AAPS TT presets, in the stored order */
    val ttPresets: List<TTPreset> = emptyList(),
    /** the profile target now, mg/dL, null = unknown */
    val profileTargetMgdl: Double? = null,
    /** C06: AAPS's profile name ("Default (130%) · 1 h 20 min") while the stock flag marks the profile modified, else null */
    val profileText: String? = null,
    // forecast (C01: off by default)
    val forecastSetting: Boolean = false,
    val hasPrediction: Boolean = false,
    // C37: "In range 24 h" (the setting, and the widgets' number)
    val tirSetting: Boolean = false,
    val tir24h: Int? = null,
    /** the owner's OK on "Carbs needed" (in memory, the host's CarbsAckStore), null = none; [CarbsAck] decides if it holds */
    val carbsAck: CarbsAck.Ack? = null,
    /**
     * For the OK ([CarbsAck]): the times of the valid carbs entries the host has (the graph's range, extended carbs as
     * their parts, future ones too), null = only [lastCarbs] is known
     */
    val carbsEntries: Set<Long>? = null,
    /** For the OK ([CarbsAck.lastLowAt]): the newest reading below LOW in the host's 3 h of readings, null = none */
    val lastLowAt: Long? = null,
    /**
     * Facts compact (30 Nov 2026): the IOB card's split, U, read with the stock IOB dialog's two calls
     * (`calculateIobFromBolus().round().iob`, `calculateIobFromTempBasalsIncludingConvertedExtended().round().basaliob`);
     * null = unknown (the card leaves the split out). Display only.
     */
    val iobBolus: Double? = null,
    val iobBasal: Double? = null,
    /**
     * Swipe to dismiss (CHANGE 3, [RowDismiss]): the owner's dismissals (in memory, the host's RowDismissStore; the
     * CARBS kind is [carbsAck]), whether each still holds is [RowDismiss]'s rule
     */
    val dismissals: Map<RowDismiss.Kind, RowDismiss.Dismissal> = emptyMap(),
    /** The stock eat reminder's start and end (EatReminderState), for its dismissal's return rules; null = none */
    val eatReminderStartedAt: Long? = null,
    val eatReminderEndsAt: Long? = null,
    /** The host's readings of the last [RECENT_READINGS_MS] (time, mg/dL): a LOW dismissal's "lowest since" */
    val recentReadings: List<CurvePoint> = emptyList()
)

/**
 * A bolus being delivered. [stopping]: Stop was pressed (BolusProgressState.stopPressed); [delivered] 0 with
 * [percent] 0 is the Starting phase (Loop adoption 3).
 */
data class RunningBolus(val total: Double, val delivered: Double, val percent: Int, val smb: Boolean, val stopping: Boolean = false)

/** The end of a manual bolus as the host saw it (Loop adoption 3): planned amount, Stop pressed, when it ran */
data class BolusEnd(val planned: Double, val stopped: Boolean, val startedAt: Long, val endedAt: Long)

data class Note(val id: NotificationId, val level: NotificationLevel, val text: String, val date: Long)

/**
 * Maps a [CalmInput] to what Calm home shows. Pure: same input, same state. Display only.
 *
 * Thresholds come from the kusi widgets ([WidgetLogic], [LockWidgetLogic]) so the phone widget, the lock-screen
 * widget, the watch and Calm home never disagree: LOW below 3,9 mmol/L, above range over 10,0, URGENT LOW below
 * 54 mg/dL or below LOW while falling fast, stale from 12 min, no data from 30 min. HIGH starts at [HIGH_MGDL]
 * (250 mg/dL, the statistics' "very high" 13,9 mmol/L). Loop age: [LoopWords].
 */
object CalmStateMapper {

    /** HIGH pill from 250 mg/dL (13,9 mmol/L, Constants.STATS_RANGE_VERY_HIGH_MMOL), literal like LockWidgetLogic's 54 */
    const val HIGH_MGDL = 250.0

    /** Active carbs are shown from this many grams (the lock widget's rule) */
    const val COB_MIN_G = LockWidgetLogic.COB_MIN_G

    /** Notifications that mean the pod or pump delivers nothing */
    private val POD_FAULT_IDS = setOf(NotificationId.OMNIPOD_POD_FAULT)

    /** Loop adoption 3: the result line stays this long after a manual bolus ended */
    const val BOLUS_DONE_MS = 60_000L

    /** Loop adoption 6: the carbs trace under "Last bolus" stays this long */
    const val CARBS_TRACE_MS = 15 * 60_000L

    /** KUSI: calm wizard (build 1615): a temp target more than this above the profile target counts as raised (the Target sheet's 1 mg/dL) */
    const val TT_ABOVE_MGDL = 1.0

    fun freshness(i: CalmInput): Freshness =
        if (i.bgMgdl == null) Freshness.NO_DATA else WidgetLogic.freshness(i.bgTimestamp, i.now)

    /** Range of a fresh value, compared in mg/dL */
    fun range(bgMgdl: Double, trend: TrendArrow?): GlucoseRange = when {
        bgMgdl < WidgetLogic.LOW_MGDL && LockWidgetLogic.urgent(bgMgdl, trend) -> GlucoseRange.URGENT_LOW
        bgMgdl < WidgetLogic.LOW_MGDL                                          -> GlucoseRange.LOW
        bgMgdl >= HIGH_MGDL                                                    -> GlucoseRange.HIGH
        bgMgdl > WidgetLogic.TIR_HIGH_MGDL                                     -> GlucoseRange.ABOVE
        else                                                                   -> GlucoseRange.IN_RANGE
    }

    /** Range of an old value: a stale low keeps "last LOW" (never urgent: its trend is old), else as fresh */
    fun lastRange(bgMgdl: Double): GlucoseRange = when (WidgetLogic.lastRange(bgMgdl)) {
        WidgetLogic.BgRange.LOW  -> GlucoseRange.LOW
        WidgetLogic.BgRange.HIGH -> if (bgMgdl >= HIGH_MGDL) GlucoseRange.HIGH else GlucoseRange.ABOVE
        else                     -> GlucoseRange.IN_RANGE
    }

    /**
     * An old reading (12 min or older) under 54 mg/dL (3,0 mmol/L): its range stays LOW ([lastRange], its trend is old),
     * but its row cannot be swiped away, like URGENT LOW (owner, 30 Nov 2026; dosing review R9-2). Display only
     */
    fun lastUrgent(bgMgdl: Double?, fresh: Boolean): Boolean = !fresh && bgMgdl != null && bgMgdl < LockWidgetLogic.URGENT_LOW_MGDL

    /** A pod fault the driver posted (OMNIPOD_POD_FAULT): the pod delivers nothing until a new pod is active */
    fun podFault(i: CalmInput): Boolean = i.notes.any { it.id in POD_FAULT_IDS }

    /**
     * The pump or pod reports suspended without a fault: a "Suspend delivery" by the user, or a resume that failed after
     * a time change (Dash `isSuspended`). No insulin until delivery is resumed, the pod itself is fine: never worded as
     * a fault ("Change the pod" would invite discarding a working pod).
     */
    fun podSuspended(i: CalmInput): Boolean = !podFault(i) && (i.pumpSuspended || i.mode == RM.Mode.SUSPENDED_BY_PUMP)

    /** The host keeps this much of its readings in [CalmInput.recentReadings] (a LOW dismissal holds 15 min at most) */
    const val RECENT_READINGS_MS = 20 * 60_000L

    /** The loop's words for [i] (one place, the mapper and [RowDismiss.Now] read the same mode row) */
    private fun loopWords(i: CalmInput, freshness: Freshness = freshness(i), loopAge: Long? = LoopWords.loopAgeMinutes(i.aps, i.lastLoopRun, i.now)) =
        LoopWords.describe(
            LoopWords.Input(
                now = i.now,
                aps = i.aps,
                mode = i.mode,
                modeEndsAt = i.modeEndsAt,
                pumpSuspended = i.pumpSuspended,
                loopAgeMin = loopAge,
                freshness = freshness,
                basal = i.basal,
                tempBasal = i.tempBasal
            )
        )

    /** The mode row of [i] (paused, disconnected, clock-change pause, super bolus), null = none */
    fun modeRow(i: CalmInput): ContextRow.ModeRow? = loopWords(i).modeRow

    fun map(i: CalmInput): CalmHomeState {
        val freshness = freshness(i)
        val fresh = freshness == Freshness.FRESH
        val bg = i.bgMgdl
        val range: GlucoseRange? = when {
            bg == null -> null
            fresh      -> range(bg, i.trend)
            else       -> lastRange(bg)
        }
        val podFault = podFault(i)
        val podSuspended = podSuspended(i)
        val pumpUnreachable = i.notes.any { it.id == NotificationId.PUMP_UNREACHABLE }
        // C05: a flat or doubled reading is never "In range" and its arrow is grey (only for a fresh value: stale wins)
        val quality = if (fresh) i.bgQuality else BgQuality.OK
        val runningTt = TargetRules.running(i.tt, i.now)
        val loopAge = LoopWords.loopAgeMinutes(i.aps, i.lastLoopRun, i.now)
        val loop = loopWords(i, freshness, loopAge)
        // A pod fault posted by the driver stops the loop segment too, even before the running mode follows
        // SF2 / S16: doubled readings make AAPS limit the loop to low glucose suspend; the capsule shows that ring
        val doubled = quality == BgQuality.DOUBLED && loop.segment.glyph == LoopGlyph.RING
        val segment = when {
            podFault && !loop.notDelivering -> LoopSegment(LoopGlyph.STOP, null, LoopWord.STOPPED, Tone.RED)
            doubled                         -> LoopSegment(LoopGlyph.OPEN_RING, loop.segment.minutes?.takeIf { it >= LoopWords.AMBER_MIN }, LoopWord.LGS, Tone.AMBER)
            else                            -> loop.segment
        }
        val notDelivering = loop.notDelivering || podFault
        // Re-panel 1603 (SF1): frozen readings never look fresh; a low keeps its tile and its word (§7)
        val frozen = quality == BgQuality.FLAT && range != GlucoseRange.LOW && range != GlucoseRange.URGENT_LOW

        val hero = hero(freshness, range, i, notDelivering || quality != BgQuality.OK, frozen)
        val meta = meta(freshness, range, i, notDelivering || quality != BgQuality.OK, frozen)

        val urgent = i.notes.filter { it.level == NotificationLevel.URGENT }.sortedByDescending { it.date }
        val banner = urgent.firstOrNull()?.let {
            val kind = bannerKind(it.id)
            UrgentBanner(
                kind, it.id, it.text, it.date, urgent.size - 1, patchPump = i.patchPump,
                // re-panel 1603 (SF2, §7): what the pod runs meanwhile, never only "keeps its last setting"
                pumpRuns = PumpRuns(i.tempBasal).takeIf { kind == BannerKind.PUMP_UNREACHABLE }
            )
        }

        val manualBolus = i.bolus?.takeIf { !it.smb }
        val glucoseAge = i.bgTimestamp?.let { WidgetLogic.ageMinutes(it, i.now) }
        // the OK on "Carbs needed": that row only, while the rule holds (a LOW row is never hidden)
        val carbsAcked = CarbsAck.hides(i.carbsAck, CarbsAck.of(i))
        // review F1: while the OK holds, the loop's re-posted CARBS_REQUIRED (each run while carbs are required) does not
        // bring the notes chip back; AAPS's list and More → Notifications keep it (display only)
        val chipNotes = if (carbsAcked) i.notes.filter { it.id != NotificationId.CARBS_REQUIRED } else i.notes
        // CHANGE 3: the dismissals that hold now; the raw row (before any of them) is what the light, the locks, the facts
        // and the folds read; only the slot, the loop line's place and More read the shown one (RowDismiss)
        val dismissNow = if (i.dismissals.isEmpty()) null else RowDismiss.Now.of(i, loop.modeRow)
        val held = dismissNow?.let { n -> i.dismissals.values.filter { RowDismiss.hides(it, n) } }.orEmpty()
        val hidden = held.mapTo(mutableSetOf()) { it.kind }
        val slotInput = (
            ContextSlot.Input(
                bolus = manualBolus?.let { ContextRow.BolusRunning(it.delivered, it.total, it.percent, bolusPhase(it)) },
                bolusDone = if (manualBolus == null) bolusDone(i) else null,
                podFault = podFault,
                podSuspended = podSuspended,
                loopNotRunning = loop.notRunning,
                tempBasal = i.tempBasal,
                pumpUnreachable = pumpUnreachable,
                range = range,
                glucoseOld = !fresh,
                lastUrgent = lastUrgent(bg, fresh),
                glucoseAgeMin = if (bg == null) null else glucoseAge,
                carbsReq = i.carbsReq,
                eatReminder = i.eatReminder,
                modeRow = loop.modeRow,
                recordedCarbs = i.recordedCarbs,
                bgQuality = quality,
                inRange24h = i.tir24h?.takeIf { i.tirSetting },
                loopAgeMin = loopAge,
                pumpUnreachableSince = i.notes.filter { it.id == NotificationId.PUMP_UNREACHABLE }.minOfOrNull { it.date },
                flatLoop = i.flatLoop,
                banner = banner?.kind,
                carbsAcked = carbsAcked
            )
            )
        val rawContext = ContextSlot.pick(slotInput)
        val context = if (hidden.isEmpty()) rawContext else ContextSlot.pick(slotInput, hidden)
        // De-duplicated: the row states the mode, so no loop line. A mode row that lost the slot to a higher row
        // becomes the loop line, and so does a stalled loop: the loop state is never hidden (§7).
        // Re-panel 1603: while the pod is not reached and the banner or the row says what it runs, the basal line ("Loop is
        // adding insulin · Temp basal 1,40 U/h") does not repeat it: it would read as if the loop could still change it.
        // Said once (QA of 1605): "Pump: temp basal … · then normal basal" ([LoopLine.PumpNow], the same stored temp basal)
        // does not repeat it either, but only where the screen also says the loop part of that line in words: a stalled
        // loop under the "Loop not running" banner (its row gave the slot to "Pod not reached since …"), a loop that
        // waits for glucose under the row "No glucose · The loop is not acting on old data" or the missed-readings banner.
        // CHANGE 3: said once reads the raw row (a dismissal never changes what the loop line says), except a hidden mode
        // row: its line moves under the number ("Loop paused by you until 15:32"), it never vanishes
        val pumpRunsShown = banner?.pumpRuns != null || rawContext is ContextRow.PumpNotReached
        val loopStallSaid = banner?.kind == BannerKind.LOOP_NOT_RUNNING
        val loopWaitSaid = rawContext is ContextRow.NoGlucose || banner?.kind == BannerKind.NO_READINGS
        val line: LoopLine? = when {
            loop.modeRow != null && context != loop.modeRow -> LoopLine.Mode(loop.modeRow)
            loop.notRunning && rawContext !is ContextRow.LoopNotRunning -> LoopLine.PumpNow(i.tempBasal).takeUnless { pumpRunsShown && loopStallSaid }
            pumpRunsShown && (loop.line is LoopLine.AddingInsulin || loop.line is LoopLine.StoppedBasal || loop.line is LoopLine.LoweredBasal) -> null
            pumpRunsShown && loop.line is LoopLine.PumpNow && loopWaitSaid -> null
            else -> loop.line
        }

        val showForecast = ForecastRule.show(
            ForecastRule.Input(
                setting = i.forecastSetting,
                hasPrediction = i.hasPrediction,
                range = range,
                glucoseOld = !fresh,
                loopAgeMin = loopAge,
                notDelivering = notDelivering,
                bolusRunning = i.bolus != null,
                bgMgdl = bg,
                deltaMgdl = i.deltaMgdl,
                trend = i.trend,
                glucoseAgeMin = if (bg == null) null else glucoseAge,
                mode = i.mode,
                bgQuality = i.bgQuality
            )
        )

        val status = loopStatus(i, loop, podFault, fresh, pumpUnreachable)
        return CalmHomeState(
            now = i.now,
            capsule = Capsule(
                loop = segment,
                pod = podSegment(i, podFault, podSuspended, pumpUnreachable),
                sensor = i.sensor,
                working = i.queueWorking && i.aps
            ),
            banner = banner,
            hero = hero,
            meta = meta,
            loopLine = line,
            context = context,
            rawContext = rawContext,
            hidden = held + listOfNotNull(
                i.carbsAck?.takeIf { carbsAcked }?.let { RowDismiss.Dismissal(RowDismiss.Kind.CARBS, it.at, RowDismiss.Snapshot.Carbs(it), RowDismiss.Name.CARBS_NEEDED) }
            ),
            facts = Facts(
                iob = i.iob,
                iobKnown = i.iobKnown,
                cobKnown = i.cobKnown && i.cob != null,
                cob = i.cob?.takeIf { it >= COB_MIN_G },
                cobAll = i.cob,
                lastBolus = i.lastBolus,
                bolusRunningTotal = manualBolus?.total,
                bolusStarting = manualBolus?.let { bolusPhase(it) == BolusPhase.STARTING } == true,
                bolusUnconfirmed = (rawContext as? ContextRow.BolusDone)?.takeIf { it.delivered == null }?.planned,
                target = i.target,
                targetActive = i.targetActive,
                tt = runningTt,
                profileText = i.profileText?.takeIf { it.isNotBlank() },
                carbsTrace = i.lastCarbs?.takeIf { it.grams > 0 && it.at <= i.now + 60_000L && i.now - it.at < CARBS_TRACE_MS },
                iobBolus = i.iobBolus,
                iobBasal = i.iobBasal,
                thenTarget = i.profileTargetMgdl?.takeIf { runningTt != null }?.let { WidgetLogic.glucose(it, i.mmol) }
            ),
            showForecast = showForecast,
            viewingOnly = i.viewingOnly,
            noInsulinFlowing = notDelivering,
            notesCount = chipNotes.size,
            notesImportant = chipNotes.any { it.level == NotificationLevel.IMPORTANT || it.level == NotificationLevel.URGENT },
            insulin = InsulinRules.availability(i, range, podFault, loopAge, podSuspended),
            justBolused = InsulinRules.justBolused(i),
            // KUSI: insulin flow. The reading and the pen record's locks (PenLocks: without the five "pump cannot deliver" locks)
            flow = InsulinFlowFacts(
                bgMgdl = i.bgMgdl,
                bgTimestamp = i.bgTimestamp,
                deltaMgdl = i.deltaMgdl,
                mmol = i.mmol,
                bgQuality = i.bgQuality,
                penAvailability = PenLocks.availability(i, range, loopAge),
                // KUSI: calm wizard (build 1615, R11-8): facts that only ever withhold a start value of the calm sheet
                lastCarbsAt = i.lastCarbs?.takeIf { it.grams > 0 && it.at <= i.now + WidgetLogic.FUTURE_TOLERANCE_MS }?.at,
                carbsPending = i.carbsEntries?.any { it > i.now + WidgetLogic.FUTURE_TOLERANCE_MS } == true,
                lastLowAt = i.lastLowAt,
                zeroTemp = i.tempBasal != null && i.tempBasal.rate < WidgetLogic.ZERO_RATE && (i.profileBasal ?: 0.0) >= WidgetLogic.ZERO_RATE,
                ttAboveProfile = runningTt != null && (
                    runningTt.reason == TT.Reason.HYPOGLYCEMIA || runningTt.reason == TT.Reason.ACTIVITY ||
                        i.profileTargetMgdl == null || runningTt.targetMgdl > i.profileTargetMgdl + TT_ABOVE_MGDL
                    ),
                profileModified = !i.profileText.isNullOrBlank()
            ),
            loopAgeMin = loopAge,
            target = TargetState(
                availability = TargetRules.availability(i.viewingOnly, i.ttAllowed, podFault, runningTt, podSuspended),
                running = runningTt,
                presets = TargetRules.presets(i.ttPresets, i.profileTargetMgdl, low = range == GlucoseRange.LOW || range == GlucoseRange.URGENT_LOW),
                profileTargetMgdl = i.profileTargetMgdl
            ),
            loopStatus = status,
            basalNow = BasalNow.of(status.title, i.tempBasal, i.profileBasal, i.pumpInitialized),
            rowStates = buildSet {
                if (manualBolus != null) add(SafetyState.ROW_BOLUS)
                if (podFault) add(SafetyState.ROW_POD_FAULT)
                if (podSuspended) add(SafetyState.ROW_POD_SUSPENDED)
                if (loop.notRunning) add(SafetyState.ROW_LOOP_NOT_RUNNING)
                if (pumpUnreachable) add(SafetyState.ROW_PUMP_NOT_REACHED)
                if (range == GlucoseRange.LOW || range == GlucoseRange.URGENT_LOW) add(SafetyState.ROW_LOW)
                if (i.carbsReq > 0 && fresh) add(SafetyState.ROW_CARBS)
                if (!fresh) add(SafetyState.ROW_NO_GLUCOSE)
                if (quality != BgQuality.OK) add(SafetyState.ROW_BG_QUALITY)
            }
        )
    }

    /** Loop adoption 3: Starting before any progress, Stopping after Stop, else Delivering */
    fun bolusPhase(b: RunningBolus): BolusPhase = when {
        b.stopping                             -> BolusPhase.STOPPING
        b.percent <= 0 && b.delivered <= 0.0   -> BolusPhase.STARTING
        else                                   -> BolusPhase.DELIVERING
    }

    /**
     * Loop adoption 3: for [BOLUS_DONE_MS] after a manual bolus ended, the stored amount of its treatment record (the
     * newest manual bolus at or after its start), never the progress estimate; no record yet = "Waiting for the pod".
     */
    fun bolusDone(i: CalmInput): ContextRow.BolusDone? {
        val end = i.bolusEnd ?: return null
        if (i.now - end.endedAt !in 0 until BOLUS_DONE_MS) return null
        val stored = i.lastBolus?.takeIf { it.at >= end.startedAt - 60_000L }
        return ContextRow.BolusDone(delivered = stored?.amount, planned = end.planned, stopped = end.stopped)
    }

    /** Loop adoption 1: the pod segment with its problem word; null without anything to show */
    private fun podSegment(i: CalmInput, podFault: Boolean, podSuspended: Boolean, pumpUnreachable: Boolean): PodSegment? {
        val problem = PodRules.problem(
            PodRules.Input(
                patchPump = i.patchPump, fault = podFault, pumpInitialized = i.pumpInitialized, appInitialized = i.appInitialized,
                notReached = pumpUnreachable, suspended = podSuspended, reservoir = i.reservoir,
                resWarningU = i.resWarningU, resCriticalU = i.resCriticalU
            )
        )
        val segment = PodSegment(
            patchPump = i.patchPump, life = i.pod, fault = podFault, suspended = podSuspended, problem = problem,
            reservoirU = i.reservoir?.takeIf { !it.atLeast }?.units,
            stopsAt = i.podStopsAt?.takeIf { i.pod?.overdue == true && it > i.now }
        )
        return segment.takeIf { it.life != null || it.problem != null }
    }

    /** Loop adoption 2: the Loop status sheet's words, from the same loop result as row 1 (never recomputed) */
    private fun loopStatus(i: CalmInput, loop: LoopWords.Result, podFault: Boolean, fresh: Boolean, pumpUnreachable: Boolean): LoopStatus {
        val age = LoopWords.loopAgeMinutes(i.aps, i.lastLoopRun, i.now)
        val title = when {
            !i.aps                                                    -> LoopStatusTitle.NO_APS
            podFault || loop.notDelivering                            -> LoopStatusTitle.STOPPED
            i.mode == RM.Mode.DISCONNECTED_PUMP                       -> LoopStatusTitle.DISCONNECTED
            i.mode == RM.Mode.SUSPENDED_BY_USER                       -> LoopStatusTitle.PAUSED
            i.mode == RM.Mode.SUSPENDED_BY_DST                        -> LoopStatusTitle.CLOCK_CHANGE
            i.mode == RM.Mode.SUPER_BOLUS                             -> LoopStatusTitle.SUPER_BOLUS
            i.mode == RM.Mode.DISABLED_LOOP                           -> LoopStatusTitle.DISABLED
            // open loop and LGS keep the age rule (safety review M1): a stall beats the mode word
            loop.notRunning                                           -> LoopStatusTitle.NOT_RUN
            i.mode == RM.Mode.OPEN_LOOP                               -> LoopStatusTitle.OPEN
            i.mode == RM.Mode.CLOSED_LOOP_LGS                         -> LoopStatusTitle.LGS
            age == null                                               -> LoopStatusTitle.WAITING
            age >= LoopWords.RED_MIN                                  -> LoopStatusTitle.NOT_RUN
            age >= LoopWords.AMBER_MIN                                -> LoopStatusTitle.LATE
            else                                                      -> LoopStatusTitle.RUNNING
        }
        val cause = when {
            !i.aps                -> null
            !fresh                -> LoopCause.NoGlucose(i.bgTimestamp)
            pumpUnreachable       -> LoopCause.PumpNotReached(i.notes.filter { it.id == NotificationId.PUMP_UNREACHABLE }.minOfOrNull { it.date })
            else                  -> null
        }
        return LoopStatus(
            title, until = i.modeEndsAt.takeIf { loop.modeRow != null }, cause = cause,
            lastRun = i.lastLoopRun.takeIf { i.aps }, tempBasal = i.tempBasal, ageMin = age
        )
    }

    private fun hero(freshness: Freshness, range: GlucoseRange?, i: CalmInput, notDelivering: Boolean, frozen: Boolean): Hero = when (freshness) {
        Freshness.FRESH   -> Hero(
            kind = when (range) {
                GlucoseRange.URGENT_LOW -> HeroKind.URGENT_BLOCK
                GlucoseRange.LOW        -> HeroKind.LOW_TILE
                else                    -> HeroKind.NUMBER
            },
            glucoseMgdl = i.bgMgdl,
            mmol = i.mmol,
            range = range,
            // a frozen value has no trend to show: its "→" would read as "steady"
            arrow = if (frozen) null else WidgetLogic.trendArrow(i.trend, null),
            arrowGrey = notDelivering,
            frozen = frozen
        )

        Freshness.STALE   -> Hero(HeroKind.STALE, i.bgMgdl, i.mmol, range, null, arrowGrey = true)
        Freshness.NO_DATA -> Hero(HeroKind.NO_DATA, i.bgMgdl, i.mmol, range, null, arrowGrey = true)
    }

    private fun meta(freshness: Freshness, range: GlucoseRange?, i: CalmInput, notDelivering: Boolean, frozen: Boolean): Meta = when (freshness) {
        Freshness.FRESH   -> Meta(
            word = if (frozen) StateWord.FROZEN else when (range) {
                GlucoseRange.IN_RANGE   -> if (notDelivering) null else StateWord.IN_RANGE
                GlucoseRange.ABOVE      -> StateWord.ABOVE_RANGE
                GlucoseRange.HIGH       -> StateWord.HIGH
                GlucoseRange.LOW        -> StateWord.LOW
                GlucoseRange.URGENT_LOW -> StateWord.URGENT_LOW
                null                    -> null
            },
            // frozen: "±0,0 in 5 min" would read as a steady, trusted value
            deltaMgdl = if (frozen) null else i.deltaMgdl,
            ageMinutes = i.bgTimestamp?.let { WidgetLogic.ageMinutes(it, i.now) },
            lastReadingAt = null
        )

        Freshness.STALE,
        Freshness.NO_DATA -> Meta(
            word = when {
                range == GlucoseRange.LOW || range == GlucoseRange.URGENT_LOW -> StateWord.LAST_LOW
                // C26: a stale value of 250 mg/dL or more must not look like a calm "no data"
                i.bgMgdl != null && i.bgMgdl >= HIGH_MGDL                     -> StateWord.LAST_HIGH
                else                                                          -> StateWord.NO_DATA
            },
            deltaMgdl = null,
            ageMinutes = null,
            lastReadingAt = i.bgTimestamp
        )
    }

    fun bannerKind(id: NotificationId): BannerKind = when (id) {
        NotificationId.OMNIPOD_POD_FAULT     -> BannerKind.POD_FAULT
        NotificationId.OMNIPOD_POD_ALERTS    -> BannerKind.POD_ALERT
        NotificationId.PUMP_UNREACHABLE      -> BannerKind.PUMP_UNREACHABLE
        NotificationId.BOLUS_DELIVERY_FAILED -> BannerKind.BOLUS_FAILED
        NotificationId.BG_READINGS_MISSED    -> BannerKind.NO_READINGS
        NotificationId.LOOP_NOT_RUNNING      -> BannerKind.LOOP_NOT_RUNNING
        else                                 -> BannerKind.OTHER
    }
}
