package app.aaps.kusi.calmhome.model.wizard

import app.aaps.core.interfaces.utils.Round
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.confirmcore.KusiConfirmBuilder
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max

/*
 * KUSI: calm wizard, start values (build 1615, owner 2 Dec 2026: "I usually don't start at zero. Start somewhere about
 * 20 carb grams and 2 units, and from there I go up and down"; docs/kusi/insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md
 * §25.3, dosing review R11).
 *
 * The pure rules for the two settings "Startwert Kohlenhydrate (g)" and "Startwert Insulin (IE)": when the calm sheet may
 * open its tab at the stored value, and when it opens at 0 instead, with the reason. Nothing here computes a dose: the
 * value is the owner's own setting, read by an exact match, and these rules can only withhold it. A start value never
 * gives or records anything by itself; the only way on stays "… prüfen" → today's prepare → S6 confirm → hold.
 *
 * The facts the rules read ([Home]) are only ever used to withhold a start value, never to allow one or to compute an
 * amount (dosing review R11-8).
 */

/** The two start values the setting holds (0 = off), read once when the sheet opens */
data class SheetBStart(val carbsG: Int = 0, val insulinU: Double = 0.0) {

    /** the start value of the tab [mode] (grams or IE), 0 = none */
    fun of(mode: WizardMode): Double = if (mode == WizardMode.CARBS) carbsG.toDouble() else insulinU
}

object StartValueRules {

    // ---- the settings (R11-6)

    /** The insulin setting's "off" (the default) */
    const val INSULIN_OFF = "0"

    /**
     * The insulin setting's only values: 0,50 steps up to 3,00 IE, the widget's quick-bolus maximum
     * ([app.aaps.kusi.widget.WidgetLogic.MAX_AMOUNT]). Multiples of 0,50 lie on every pump step (0,025 / 0,05 / 0,1 / 0,5).
     */
    val INSULIN_CHOICES: List<String> = listOf(INSULIN_OFF, "0.50", "1.00", "1.50", "2.00", "2.50", "3.00")

    /** The carbs setting's top, grams (the bar's 1 g steps from 0) */
    const val CARBS_MAX_G = 60

    /**
     * The stored insulin value, by an exact match against [INSULIN_CHOICES] only: anything else ("20", "2,00", "2.0", text,
     * an imported value of another build) is 0. Never a parse of an arbitrary value: the key is exported and imported.
     */
    fun insulinStart(stored: String?): Double = if (stored != null && stored in INSULIN_CHOICES) stored.toDouble() else 0.0

    /** The stored carbs value: 0 to [CARBS_MAX_G] g, anything outside is 0 (never clamped) */
    fun carbsStart(stored: Int?): Int = if (stored != null && stored in 0..CARBS_MAX_G) stored else 0

    // ---- the thresholds (R11-1, R11-2; precedents named)

    /** A bolus, carbs or a low reading this recent withholds a start value (|now − at| < 2 h; a future time counts) */
    const val RECENT_MS = 120 * 60_000L

    /** Anti-stacking: this much active insulin (the larger of total and bolus IOB) withholds an insulin start value */
    const val IOB_MAX_U = 1.0

    /** Below this an insulin start value is withheld (5,0 mmol/L) */
    const val BELOW_MGDL = 90.0

    /** Falling ([KusiConfirmBuilder.FALLING_MGDL], the confirm's amber line) */
    const val FALLING_MGDL = KusiConfirmBuilder.FALLING_MGDL

    /** Near low and falling a little ([app.aaps.kusi.calmhome.model.ForecastRule]'s 100 mg/dL and −2) */
    const val NEAR_LOW_MGDL = 100.0
    const val NEAR_LOW_FALLING_MGDL = -2.0

    /** Falling fast ([KusiConfirmBuilder.FALLING_FAST_MGDL]): withholds a carbs start value */
    const val FALLING_FAST_MGDL = KusiConfirmBuilder.FALLING_FAST_MGDL

    /** Night: 23:00 to 05:59 local time (sleepy taps, a meal default used as a night correction) */
    const val NIGHT_FROM_H = 23
    const val NIGHT_UNTIL_H = 6

    /** An insulin start value at or above this share of the max bolus is withheld (never the amber near-max zone) */
    const val NEAR_MAX_FRACTION = KusiConfirmBuilder.NEAR_MAX_FRACTION

    // ---- when it is applied (R11-3, R11-5)

    /** The start value is applied on the first open frame within this long of the open, or not at all for this open */
    const val APPLY_WINDOW_MS = 2_000L

    /**
     * While the start value is untouched, "… prüfen" takes no tap before this long after the open: FlowFrame's 620 ms
     * lockout plus the dock's [SheetBDock.ROLE_LOCK_MS] (no "tap Insulin, tap again in the same place")
     */
    const val TAP_AFTER_OPEN_MS = 1_420L

    /** ... nor before this long after the start value was set (the dock's role lock) */
    const val TAP_AFTER_SHOWN_MS = SheetBDock.ROLE_LOCK_MS

    private const val EPS = 1e-9

    /** Why a start value is not there (0 instead). Never a lock: the bar, the words, ±, Genau, the tabs and Mehr work */
    sealed interface Why {

        /** false: the sheet's own cue or line already says it (the red card, the amber card, the quick-off words) */
        val ownWords: Boolean get() = true

        /** Calm home's low rule (the red card) */
        data object Low : Why {
            override val ownWords: Boolean get() = false
        }

        /** old, missing, frozen or flagged glucose (the amber card, "Fingerstich eingeben") */
        data object GlucoseNotFresh : Why {
            override val ownWords: Boolean get() = false
        }

        /** insulin: the quick amounts are not offered now ([QuickAmountRules]: their words), null = hidden */
        data class Quick(val off: QuickAmountRules.Off?) : Why {
            override val ownWords: Boolean get() = false
        }

        /** carbs: "AAPS dialogs only" (its line on the sheet) */
        data object Dialogs : Why {
            override val ownWords: Boolean get() = false
        }

        /** carbs: falling fast (the carbs tab's hint line) */
        data object FallingFast : Why {
            override val ownWords: Boolean get() = false
        }

        data class LowBefore(val minutes: Long) : Why
        data object Below : Why
        data object Falling : Why
        data object IobUnknown : Why
        data class Active(val iob: Double) : Why
        data object BolusOpen : Why
        data class RecentBolus(val minutes: Long) : Why
        data class RecentCarbs(val minutes: Long) : Why
        data object CarbsActive : Why
        data object ZeroTemp : Why
        data object Target : Why
        data object Profile : Why
        data object Night : Why
        data class NearMax(val max: Double, val hard: Boolean) : Why
        data class NotOnStep(val amount: Double) : Why
        data class AboveMaxCarbs(val max: Int) : Why

        /** not applied within [APPLY_WINDOW_MS] of the open (the calculator was not ready) */
        data object Late : Why
    }

    sealed interface Result {
        /** no start value set (0) */
        data object None : Result

        /** open the tab at this value (grams or IE) */
        data class Apply(val value: Double) : Result

        /** a start value is set but withheld: 0 with [why] */
        data class Withheld(val why: Why) : Result
    }

    /**
     * Calm home's facts the rules read, each frame. Built by [home] from the state Calm home already has; only ever used to
     * withhold a start value.
     */
    data class Home(
        val now: Long,
        /** local hour of [now], 0..23 */
        val hourOfDay: Int,
        /** Calm home's low rule, or a typed fingerstick below LOW (the red card) */
        val low: Boolean,
        /** the insulin availability is Normal (not "AAPS dialogs only", not locked) */
        val availabilityNormal: Boolean,
        val bgMgdl: Double?,
        val deltaMgdl: Double?,
        /** the newest reading below LOW in the host's 3 h of readings */
        val lastLowAt: Long?,
        val iobKnown: Boolean,
        /** total active insulin (bolus + basal), U */
        val iob: Double,
        /** bolus IOB (SMBs included), U; null = unknown */
        val iobBolus: Double?,
        /** the newest valid manual (NORMAL) bolus, pen records too */
        val lastBolusAt: Long?,
        /** a manual bolus runs, or one ended and its record has not arrived */
        val bolusOpen: Boolean,
        /** the newest valid carbs entry (not more than 1 min in the future) */
        val lastCarbsAt: Long?,
        /** a carbs entry more than 1 min in the future (pending eCarbs parts) */
        val carbsPending: Boolean,
        /** active carbs of 5 g or more */
        val cobActive: Boolean,
        /** a zero temp runs (rate < 0,05 U/h while the profile basal is ≥ 0,05) */
        val zeroTemp: Boolean,
        /** a temp target above the profile target runs (activity, hypo or any higher one) */
        val ttAboveProfile: Boolean,
        /** AAPS's flag: the profile is modified (percentage, time shift, a profile switch with a duration) */
        val profileModified: Boolean
    )

    /** What the rules read: Calm home's facts and the flow's live values */
    data class Facts(
        val home: Home,
        /** old, missing or flagged glucose for the flow (Calm home's 9-min rule or the calculator's own) */
        val glucoseNotFresh: Boolean,
        /** today's quick amounts ([QuickAmountRules.state]) */
        val quick: QuickAmountRules.State,
        /** the flow's effective max bolus (min with the hard limit) */
        val maxBolus: Double,
        /** the hard limit is the lower of the two (its own words) */
        val hardLimitTop: Boolean,
        /** the pump's step at the insulin start value */
        val step: Double,
        /** AAPS's max carbs */
        val maxCarbs: Int
    )

    /** 23:00 to 05:59 */
    fun night(hourOfDay: Int): Boolean = hourOfDay >= NIGHT_FROM_H || hourOfDay < NIGHT_UNTIL_H

    /** The local hour of [now] */
    fun hourOf(now: Long, zone: TimeZone = TimeZone.getDefault()): Int = Calendar.getInstance(zone).apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)

    /** [at] is less than [RECENT_MS] before [now], or in the future */
    private fun recent(at: Long?, now: Long): Boolean = at != null && now - at < RECENT_MS

    private fun minutes(at: Long, now: Long): Long = ((now - at) / 60_000L).coerceAtLeast(0L)

    /** Glucose falls: −5 per 5 min, or below 100 mg/dL and −2 */
    fun falling(bgMgdl: Double?, deltaMgdl: Double?): Boolean {
        val d = deltaMgdl ?: return false
        return d <= FALLING_MGDL + EPS || (bgMgdl != null && bgMgdl < NEAR_LOW_MGDL && d <= NEAR_LOW_FALLING_MGDL + EPS)
    }

    /** The active insulin the anti-stacking rule counts: the larger of total and bolus IOB (a negative basal IOB never hides a bolus) */
    fun activeForStacking(iob: Double, iobBolus: Double?): Double = max(iob, iobBolus ?: iob)

    /**
     * R11-1: the insulin start value [start] (IE) for the Insulin tab, first match wins. It is a fixed amount without the
     * calculator, so it gets the quick amounts' reviewed gate and more.
     */
    fun insulin(start: Double, f: Facts): Result {
        if (start <= EPS) return Result.None
        val h = f.home
        val why: Why? = when {
            h.low                                                       -> Why.Low
            f.glucoseNotFresh                                           -> Why.GlucoseNotFresh
            f.quick !is QuickAmountRules.State.Offered                  -> Why.Quick((f.quick as? QuickAmountRules.State.Disabled)?.off)
            recent(h.lastLowAt, h.now)                                  -> Why.LowBefore(minutes(h.lastLowAt!!, h.now))
            h.bgMgdl == null || h.bgMgdl < BELOW_MGDL                    -> Why.Below
            falling(h.bgMgdl, h.deltaMgdl)                              -> Why.Falling
            !h.iobKnown                                                 -> Why.IobUnknown
            activeForStacking(h.iob, h.iobBolus) >= IOB_MAX_U - EPS     -> Why.Active(activeForStacking(h.iob, h.iobBolus))
            h.bolusOpen                                                 -> Why.BolusOpen
            recent(h.lastBolusAt, h.now)                                -> Why.RecentBolus(minutes(h.lastBolusAt!!, h.now))
            recent(h.lastCarbsAt, h.now)                                -> Why.RecentCarbs(minutes(h.lastCarbsAt!!, h.now))
            h.carbsPending || h.cobActive                               -> Why.CarbsActive
            h.zeroTemp                                                  -> Why.ZeroTemp
            h.ttAboveProfile                                            -> Why.Target
            h.profileModified                                           -> Why.Profile
            night(h.hourOfDay)                                          -> Why.Night
            start >= NEAR_MAX_FRACTION * f.maxBolus - EPS               -> Why.NearMax(f.maxBolus, f.hardLimitTop)
            abs(Round.floorTo(start, f.step) - start) >= 0.0005         -> Why.NotOnStep(start)
            else                                                        -> null
        }
        return why?.let { Result.Withheld(it) } ?: Result.Apply(start)
    }

    /**
     * R11-2: the carbs start value [start] (g) for the Kohlenhydrate tab, first match wins. It goes through the calculator
     * (which counts the glucose, the active insulin and the target; the trend only when "Trend" is ticked,
     * `wizard_include_trend_bg`, off by default: dosing review R11-F3), so it needs fewer rules; falling fast withholds
     * it (rule 5), and a slower fall is S6's amber falling line. It never records carbs.
     */
    fun carbs(start: Int, f: Facts): Result {
        if (start <= 0) return Result.None
        val h = f.home
        val why: Why? = when {
            h.low                                                  -> Why.Low
            f.glucoseNotFresh                                      -> Why.GlucoseNotFresh
            !h.availabilityNormal                                  -> Why.Dialogs
            h.deltaMgdl != null && h.deltaMgdl <= FALLING_FAST_MGDL + EPS -> Why.FallingFast
            h.bolusOpen                                            -> Why.BolusOpen
            recent(h.lastBolusAt, h.now)                           -> Why.RecentBolus(minutes(h.lastBolusAt!!, h.now))
            recent(h.lastCarbsAt, h.now)                           -> Why.RecentCarbs(minutes(h.lastCarbsAt!!, h.now))
            h.carbsPending                                         -> Why.CarbsActive
            night(h.hourOfDay)                                     -> Why.Night
            f.maxCarbs <= 0 || start > f.maxCarbs                  -> Why.AboveMaxCarbs(f.maxCarbs)
            else                                                   -> null
        }
        return why?.let { Result.Withheld(it) } ?: Result.Apply(start.toDouble())
    }

    /** The rule of [mode] for its start value in [start] */
    fun of(mode: WizardMode, start: SheetBStart, f: Facts): Result = when (mode) {
        WizardMode.CARBS   -> carbs(start.carbsG, f)
        WizardMode.INSULIN -> insulin(start.insulinU, f)
    }

    /**
     * Calm home's facts from its state. [low] is the sheet's own low rule (with a typed fingerstick); the rest is read from
     * what the mapper built ([CalmHomeState.facts], [CalmHomeState.flow]).
     */
    fun home(state: CalmHomeState, low: Boolean, hourOfDay: Int): Home = Home(
        now = state.now,
        hourOfDay = hourOfDay,
        low = low,
        availabilityNormal = state.insulin == InsulinAvailability.Normal,
        bgMgdl = state.flow.bgMgdl,
        deltaMgdl = state.flow.deltaMgdl,
        lastLowAt = state.flow.lastLowAt,
        iobKnown = state.facts.iobKnown,
        iob = state.facts.iob,
        iobBolus = state.facts.iobBolus,
        lastBolusAt = state.facts.lastBolus?.at,
        bolusOpen = state.facts.bolusUnconfirmed != null || state.facts.bolusRunningTotal != null,
        lastCarbsAt = state.flow.lastCarbsAt,
        carbsPending = state.flow.carbsPending,
        cobActive = state.facts.cob != null,
        zeroTemp = state.flow.zeroTemp,
        ttAboveProfile = state.flow.ttAboveProfile,
        profileModified = state.flow.profileModified
    )
}
