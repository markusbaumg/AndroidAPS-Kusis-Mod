package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.aps.APSResult
import app.aaps.core.interfaces.notifications.NotificationId

/**
 * What Calm home shows, as plain values: no Android, no text. The composables turn the enums into the app's string
 * resources (English and German) and format the numbers in the app's locale. Built by [CalmStateMapper] only.
 *
 * Display only: nothing here is read by the loop, a dialog or a constraint.
 */
data class CalmHomeState(
    /** the time the state was built for (ages, "2 min ago") */
    val now: Long,
    val capsule: Capsule,
    /** Newest AAPS URGENT notification, as a filled banner that cannot be dismissed here (§7) */
    val banner: UrgentBanner?,
    val hero: Hero,
    val meta: Meta,
    /** What the loop or pump is doing, in words, only while it says something (§4.4) */
    val loopLine: LoopLine?,
    /** At most one row, first match of the priority ladder (§4.5) */
    /** the row the slot shows: [rawContext] without the rows the owner dismissed (CHANGE 3, [RowDismiss]) */
    val context: ContextRow?,
    /**
     * The row before any dismissal (CHANGE 3): what [CalmLight], [SheetGuard], the facts and the facts card's safety folds
     * read, so a hidden row never changes the light, a lock or a fold. The CARBS ack keeps today's behaviour (its OK hid
     * the row before CHANGE 3). Defaults to [context] (no dismissal).
     */
    val rawContext: ContextRow? = context,
    /** The dismissals that hold now, the CARBS ack too (More: "Hidden on home: Low · back by 14:47 [Show]") */
    val hidden: List<RowDismiss.Dismissal> = emptyList(),
    val facts: Facts,
    /** Draw the AAPS forecast line ([ForecastRule]) */
    val showForecast: Boolean,
    /** Client phone without a paired master: actions replaced by "Viewing only" */
    val viewingOnly: Boolean,
    /** Pod fault / pump stopped: arrow and now-dot grey, no "In range" word */
    val noInsulinFlowing: Boolean,
    /** AAPS notifications on the list (the quiet "n notes" chip) and whether one of them is IMPORTANT */
    val notesCount: Int,
    val notesImportant: Boolean,
    /** What the Insulin button may open (§4.6); every path ends in a stock AAPS dialog */
    val insulin: InsulinAvailability = InsulinAvailability.Normal,
    /** 60 s to 15 min after a manual bolus: "1,00 U · 2 min ago" on the Insulin button */
    val justBolused: LastBolus? = null,
    /** KUSI: insulin flow. The reading, its delta and the pen record's availability for the Calm insulin flow */
    val flow: app.aaps.kusi.calmhome.model.insulin.InsulinFlowFacts = app.aaps.kusi.calmhome.model.insulin.InsulinFlowFacts(),
    /** What the Target button may open, the running TT and the owner's presets (step 3) */
    val target: TargetState = TargetState(),
    /** Whole minutes since the last loop run, also while the capsule shows a word (Paused): the More sheet (step 4) */
    val loopAgeMin: Long? = null,
    /** The Loop status sheet (Loop adoption 2): the state in words, what the pump does, a known cause */
    val loopStatus: LoopStatus? = null,
    /**
     * Safety review m5: the row states of priority 1 to 4 that hold now, from the inputs, whether or not their row won
     * the context slot ([SheetGuard]); a state that starts behind a higher row still closes an open sheet
     */
    val rowStates: Set<SafetyState> = emptySet(),
    /** What the pump delivers as basal now (Orbit's BASAL disc), the Loop sheet's pump line in one value ([BasalNow]) */
    val basalNow: BasalNow = BasalNow.Unknown
) {

    /**
     * The raw row ([rawContext]); a state built by hand with only [context] (a test's copy) falls back to it: a raw row
     * of null with a shown row cannot come from the mapper (the shown row is the raw one or a lower one)
     */
    val rawRow: ContextRow? get() = rawContext ?: context
}

/** Tone of a text or shape. Never colour alone: every tone comes with a word or a shape (§4.2). */
enum class Tone { NEUTRAL, OK, AMBER, RED, URGENT, GREY, BLUE, PURPLE }

// ---------------------------------------------------------------- capsule

/**
 * Row 1. [working]: AAPS's command queue is executing a pump command right now (Loop adoption 9: the ring breathes,
 * no text, no colour change).
 */
data class Capsule(val loop: LoopSegment, val pod: PodSegment?, val sensor: DeviceLife.Life?, val working: Boolean = false)

/**
 * The loop glyph: shape plus word, never colour alone. [OPEN_RING] (a ring open at the top, Loop adoption 7) is open
 * loop and LGS; [BROKEN_RING] (gap on the right with an arrow head) is the watchdog's "not running".
 */
enum class LoopGlyph { RING, OPEN_RING, DASHED_RING, BROKEN_RING, PAUSE, STOP, PLUG, CROSS }

/** The loop's word when the capsule shows no minutes. UNKNOWN is drawn as "–" (a restart, never a fake OK). */
enum class LoopWord { PAUSED, STOPPED, OFF, OPEN, LGS, UNKNOWN }

/** Either [minutes] since the last loop run or a [word] */
data class LoopSegment(val glyph: LoopGlyph, val minutes: Long?, val word: LoopWord?, val tone: Tone)

/**
 * Pod / cannula (Loop adoption 1): the most important pod fact, first match of [PodRules.problem] wins; without a
 * problem the time left ([life]), quiet until the stock warning level. [fault] and [suspended] stay for the a11y words.
 */
data class PodSegment(
    val patchPump: Boolean,
    val life: DeviceLife.Life?,
    val fault: Boolean,
    val suspended: Boolean = false,
    /** a problem word in place of the time left, null = none */
    val problem: PodProblem? = null,
    /** units left, shown as "Pod 18 U" with [PodProblem.RESERVOIR_LOW] / [PodProblem.RESERVOIR_CRITICAL] */
    val reservoirU: Double? = null,
    /** C35: a Dash past its critical age: the driver's own end time ("stops 02:40"), null = unknown */
    val stopsAt: Long? = null
)

/** Pod words in place of the time left, in priority order (Loop adoption 1) */
enum class PodProblem(val tone: Tone) {
    FAULT(Tone.RED),
    NONE(Tone.RED),
    NOT_REACHED(Tone.RED),
    SUSPENDED(Tone.RED),
    EMPTY(Tone.RED),
    RESERVOIR_CRITICAL(Tone.RED),
    RESERVOIR_LOW(Tone.AMBER)
}

// ---------------------------------------------------------------- banner

enum class BannerKind { POD_FAULT, POD_ALERT, PUMP_UNREACHABLE, BOLUS_FAILED, NO_READINGS, LOOP_NOT_RUNNING, OTHER }

data class UrgentBanner(
    val kind: BannerKind,
    val id: NotificationId,
    /** The AAPS notification text, verbatim */
    val text: String,
    val at: Long,
    /** Further URGENT notifications behind this one */
    val more: Int,
    /** a patch pump (Dash): "Pod not reached", one word for the device on the whole screen (panel C S5) */
    val patchPump: Boolean = false,
    /**
     * Re-panel 1603 (SF2, §7): [BannerKind.PUMP_UNREACHABLE] only, what the pod or pump runs meanwhile, said in the
     * consequence ("Pod: temp basal 1,40 U/h until 14:46, then normal basal. The loop cannot change it."); null = not said
     */
    val pumpRuns: PumpRuns? = null
)

/**
 * What the pod or pump runs now, as AAPS last stored it: a temp basal ([tempBasal], with its end), or null = the normal
 * (profile) basal. The same record the loop line and the "Loop not running" row read; display only.
 */
data class PumpRuns(val tempBasal: TempBasalNow?)

// ---------------------------------------------------------------- hero and meta line

enum class HeroKind {
    /** neutral number in range, amber above range and HIGH */
    NUMBER,

    /** LOW: outlined tile */
    LOW_TILE,

    /** URGENT LOW: filled block */
    URGENT_BLOCK,

    /** 12 to 30 min old: smaller, grey, red strike */
    STALE,

    /** from 30 min or never: "– –" */
    NO_DATA
}

/** Range of the shown (or, when stale, the last) value. Compared in mg/dL. */
enum class GlucoseRange { IN_RANGE, ABOVE, HIGH, LOW, URGENT_LOW }

data class Hero(
    val kind: HeroKind,
    /** the (last) reading in mg/dL, null = none; shown in the user's unit ([mmol]) */
    val glucoseMgdl: Double?,
    val mmol: Boolean,
    /** null only without any reading */
    val range: GlucoseRange?,
    /** null = no arrow (stale, no data, unknown trend) */
    val arrow: TrendArrow?,
    /** grey arrow and now-dot while no insulin flows, and while the readings look flat or doubled (C05) */
    val arrowGrey: Boolean,
    /**
     * Re-panel 1603 (SF1): AAPS flags the readings flat (BgQualityCheck FLAT) on a fresh value that is not low. The
     * number is grey and smaller with no arrow, the meta line says [StateWord.FROZEN] and the words say "last value
     * 6,2 (looks frozen)", never "now": a frozen value never looks fresh. A low keeps its tile and word (§7).
     */
    val frozen: Boolean = false
)

/**
 * C26: a stale or missing value of 250 mg/dL or more says "last HIGH" (grey), a stale low "last LOW" (red).
 * [FROZEN]: re-panel 1603, the readings look frozen (grey outlined, "FROZEN?").
 */
enum class StateWord { IN_RANGE, ABOVE_RANGE, HIGH, LOW, URGENT_LOW, NO_DATA, LAST_LOW, LAST_HIGH, FROZEN }

data class Meta(
    val word: StateWord?,
    /** C19: the 5-minute delta in mg/dL (AAPS's own number), fresh only; null = not shown */
    val deltaMgdl: Double?,
    /** whole minutes since the reading (fresh only) */
    val ageMinutes: Long?,
    /** clock time of the last reading (stale and no data) */
    val lastReadingAt: Long?
)

// ---------------------------------------------------------------- loop line

/** What the pump runs now: a temp basal (rate, end), or null = the normal (profile) basal */
data class TempBasalNow(val rate: Double, val endsAt: Long?)

sealed class LoopLine(val tone: Tone) {

    /** high temp and / or an SMB in the last minutes */
    data class AddingInsulin(val rate: Double?, val smbAmount: Double?, val smbMinutesAgo: Long?) : LoopLine(Tone.NEUTRAL)

    /** zero temp, [since] = start of the zero streak: "Loop holds basal at 0 U/h" (C21: never "stopped") */
    data class StoppedBasal(val since: Long?, val capped: Boolean) : LoopLine(Tone.NEUTRAL)

    data class LoweredBasal(val rate: Double) : LoopLine(Tone.NEUTRAL)

    /**
     * old glucose or a stalled loop: what the pump delivers now, then normal basal. [waitsForGlucose]: the glucose is old
     * and the loop waits for it (S13: amber, with that reason), else the loop has stalled (red)
     */
    data class PumpNow(val tempBasal: TempBasalNow?, val waitsForGlucose: Boolean = false) : LoopLine(if (waitsForGlucose) Tone.AMBER else Tone.RED)

    data object OpenLoop : LoopLine(Tone.AMBER)
    data object Lgs : LoopLine(Tone.AMBER)
    data object Disabled : LoopLine(Tone.RED)

    /** A mode whose own row lost the context slot to a higher row: the line says it instead (§4.4, never hidden) */
    data class Mode(val row: ContextRow.ModeRow) : LoopLine(row.tone)
}

// ---------------------------------------------------------------- context slot

sealed class ContextRow(val tone: Tone) {

    /**
     * 1. A manual bolus is running; Stop acts at once (Loop adoption 3: [phase] Starting, Delivering, Stopping).
     * [stopPressed] keeps the row's words honest after a tap on Stop.
     */
    data class BolusRunning(val delivered: Double, val total: Double, val percent: Int, val phase: BolusPhase = BolusPhase.DELIVERING) : ContextRow(Tone.BLUE)

    /**
     * 1. For 60 s after a manual bolus ended (Loop adoption 3): the stored amount from the treatment record, never the
     * progress estimate. [delivered] null = no record yet ("Waiting for the pod to confirm").
     */
    data class BolusDone(val delivered: Double?, val planned: Double, val stopped: Boolean) : ContextRow(Tone.BLUE)

    /** 2. Pod fault: change the pod */
    data object PodFault : ContextRow(Tone.RED)

    /** 2. Pod or pump suspended without a fault: no insulin until delivery is resumed (in the pod screen) */
    data object PodSuspended : ContextRow(Tone.RED)

    /**
     * 2. Loop not running while glucose is fresh: "Loop not running · 16 min" ([ageMin], null = unknown), then what the
     * pump delivers now. [pumpInBanner]: the URGENT banner above is "Pod not reached" and already says what the pod
     * runs, so the row keeps its title and Check loop only (said once). Under a "Loop not running" banner there is no
     * such row ([ContextSlot]).
     */
    data class LoopNotRunning(val tempBasal: TempBasalNow?, val ageMin: Long? = null, val pumpInBanner: Boolean = false) : ContextRow(Tone.RED)

    /**
     * 2. Pump not reached (AAPS URGENT notification) since [since] (the notification's time, null = unknown), with
     * [pumpRuns], what the pod runs meanwhile. Only while a newer URGENT notification holds the banner: when the banner
     * is "Pod not reached" itself, it says all of this and there is no such row (said once, [ContextSlot]).
     */
    data class PumpNotReached(val since: Long?, val pumpRuns: PumpRuns) : ContextRow(Tone.RED)

    /**
     * 3. LOW / URGENT LOW, with the carbs AAPS posted (0 = none posted); [stale] = the last reading was low.
     * [recorded] = carbs entered in the last [ContextSlot.CARBS_RECORDED_MS], so a second log is visible.
     * [lastUrgent] = that old reading is under 54 mg/dL ([CalmStateMapper.lastUrgent]): shown as LOW, but like URGENT LOW
     * it cannot be swiped away ([RowDismiss.kindOf]).
     */
    data class Low(
        val urgent: Boolean, val carbsReq: Int, val stale: Boolean = false, val recorded: CarbsRecord? = null, val lastUrgent: Boolean = false
    ) : ContextRow(if (urgent) Tone.URGENT else Tone.RED)

    /** 3. AAPS posted a carbs amount while glucose is not low */
    data class CarbsRequired(val carbsReq: Int, val recorded: CarbsRecord? = null) : ContextRow(Tone.AMBER)

    /**
     * 4. No glucose from 12 min; [minutes] since the last reading, null = never. [loopInBanner]: the URGENT banner
     * above is AAPS's missed-readings alarm, whose consequence already says the loop does not act on old data; the row
     * keeps its age and Open CGM app, not that sentence (said once).
     */
    data class NoGlucose(val minutes: Long?, val loopInBanner: Boolean = false) : ContextRow(Tone.RED)

    /**
     * 4b. C05: the readings look flat (FLAT) or come twice (DOUBLED), AAPS's BgQualityCheck; verb Open the CGM app.
     * Re-panel 1603: FLAT says what to do (a fingerstick before dosing) and, where known ([flatLoop]), what the loop does.
     */
    data class BgQualityRow(val quality: BgQuality, val flatLoop: FlatLoop? = null) : ContextRow(Tone.RED)

    /** 5. The stock eat reminder runs (its own banner with Stop / +5 min is shown in the slot) */
    data object EatReminder : ContextRow(Tone.AMBER)

    /** 6. A mode the user (or the clock) set, with its end; null = no end */
    sealed class ModeRow(tone: Tone, open val until: Long?) : ContextRow(tone)
    data class Paused(override val until: Long?) : ModeRow(Tone.AMBER, until)
    data class ClockChangePause(override val until: Long?) : ModeRow(Tone.AMBER, until)
    data class SuperBolus(override val until: Long?) : ModeRow(Tone.AMBER, until)
    data class Disconnected(override val until: Long?) : ModeRow(Tone.RED, until)

    /** 7. C37 / Loop adoption 10: "In range 24 h · 87 %", only while nothing else needs the slot; quiet, no verb */
    data class InRange24h(val percent: Int) : ContextRow(Tone.NEUTRAL)
}

/** Loop adoption 3: the phases of a manual bolus row */
enum class BolusPhase { STARTING, DELIVERING, STOPPING }

/** C05: what AAPS's BgQualityCheck reports, as far as Calm home flags it (RECALCULATED, the 1-min normal, is [OK]) */
enum class BgQuality { OK, FLAT, DOUBLED }

/**
 * Re-panel 1603: what the active APS algorithm does while AAPS flags the readings FLAT, read from its type only.
 * [HOLDS]: SMB and AutoISF (DetermineBasalSMB / DetermineBasalAutoISF, "CGM data is unchanged for the past ~45m" above
 * 60 mg/dL): no SMB, a high temp is replaced by the normal basal. [ACTS]: AMA has no such check and keeps acting on the
 * readings. Unknown (a client phone, no APS) is null, and the row then says nothing about the loop.
 */
enum class FlatLoop {
    HOLDS, ACTS;

    companion object {

        /**
         * From the active APS's type only (a read, nothing is computed for the loop). A client phone ([aps] false: the
         * loop runs on the main phone) or an unknown algorithm is null.
         */
        fun of(aps: Boolean, algorithm: APSResult.Algorithm?): FlatLoop? = if (!aps) null else when (algorithm) {
            APSResult.Algorithm.SMB, APSResult.Algorithm.AUTO_ISF -> HOLDS
            APSResult.Algorithm.AMA                               -> ACTS
            APSResult.Algorithm.UNKNOWN, null                     -> null
        }
    }
}

// ---------------------------------------------------------------- facts above the thumb zone

data class LastBolus(val amount: Double, val at: Long)

/** Carbs entered in AAPS: "20 g recorded 03:13" */
data class CarbsRecord(val grams: Double, val at: Long)

data class Facts(
    /** active insulin (bolus + basal IOB), U */
    val iob: Double,
    /** [iob] is AAPS's computed value; false = not computed yet (app start), drawn "–", never "0" (Orbit's discs) */
    val iobKnown: Boolean = true,
    /** the active carbs are known ([cobAll]); false = drawn "–", never "0" (Orbit's discs) */
    val cobKnown: Boolean = true,
    /** active carbs, only from [CalmStateMapper.COB_MIN_G] g */
    val cob: Double?,
    /** active carbs as AAPS reports them (the sheets' context strip shows "0 g" too), null = unknown */
    val cobAll: Double? = null,
    val lastBolus: LastBolus?,
    /** a manual bolus running: its amount ("Bolus running · 1,00 U") */
    val bolusRunningTotal: Double?,
    /** S18 (panel C): the running bolus has not started to deliver yet ("Bolus starting · 1,00 U") */
    val bolusStarting: Boolean = false,
    /** MF5: a manual bolus ended, its record has not arrived yet: "Bolus 1,00 U · not confirmed yet" in place of the last bolus */
    val bolusUnconfirmed: Double? = null,
    /** the target text AAPS shows (profile target, or the running temp target) */
    val target: String,
    val targetActive: Boolean,
    /** the running temp target with its source and end, shown instead of the quiet target */
    val tt: RunningTt? = null,
    /** C06: "Profile Default (130%) · 1 h 20 min", AAPS's profile name verbatim while the stock flag marks it modified */
    val profileText: String? = null,
    /** Loop adoption 6: the newest carbs entry of the last 15 min ("Carbs 45 g · 3 min ago"), null = none */
    val carbsTrace: CarbsRecord? = null,
    /**
     * Facts compact (30 Nov 2026): the IOB card's split, bolus and basal IOB as the stock IOB dialog reads them
     * (ChipsViewModel.showIobInfo), U; null = the host has no value (the split lines are left out)
     */
    val iobBolus: Double? = null,
    val iobBasal: Double? = null,
    /** Facts compact: the profile target a running TT gives way to ("Then the profile target 5,5"), null = none or no TT */
    val thenTarget: String? = null
)

/**
 * The Loop status sheet (Loop adoption 2), from the same state as row 1: never recomputed, never a mode change.
 * [title] the state in words, [pumpNow] what the pump runs now, [cause] only when AAPS knows it.
 */
data class LoopStatus(
    val title: LoopStatusTitle,
    val until: Long? = null,
    val cause: LoopCause? = null,
    /** the last loop run, null = none since AAPS started */
    val lastRun: Long? = null,
    /** what the pump runs now: a temp basal, or null = the normal basal */
    val tempBasal: TempBasalNow? = null,
    /** whole minutes since the last run (the title's number), null = none */
    val ageMin: Long? = null
)

enum class LoopStatusTitle { RUNNING, LATE, NOT_RUN, PAUSED, CLOCK_CHANGE, SUPER_BOLUS, DISCONNECTED, OPEN, LGS, DISABLED, WAITING, STOPPED, NO_APS }

/**
 * A cause AAPS knows: no glucose since [since] (verb Open the CGM app), the pump not reached since [PumpNotReached.since]
 * (the time of AAPS's notification; verb Open pod)
 */
sealed class LoopCause {
    data class NoGlucose(val since: Long?) : LoopCause()
    data class PumpNotReached(val since: Long?) : LoopCause()
}
