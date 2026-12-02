package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.BgQuality
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.widget.WidgetLogic

/**
 * KUSI: insulin flow. What the Calm home insulin flow needs from the home snapshot besides [app.aaps.kusi.calmhome.model.CalmHomeState]'s
 * own fields: the reading with its time and 5-minute delta, and the pen record's availability ([PenLocks]). Built by
 * [app.aaps.kusi.calmhome.model.CalmStateMapper] next to `insulin`. Display and refusals only: nothing here is a dose.
 */
data class InsulinFlowFacts(
    /** the newest reading, mg/dL, null = none */
    val bgMgdl: Double? = null,
    val bgTimestamp: Long? = null,
    /** AAPS's 5-minute delta of this very reading, mg/dL, null = unknown */
    val deltaMgdl: Double? = null,
    val mmol: Boolean = true,
    val bgQuality: BgQuality = BgQuality.OK,
    /** what a pen record may do: [InsulinAvailability] without the five "the pump cannot deliver" locks ([PenLocks]) */
    val penAvailability: InsulinAvailability = InsulinAvailability.Normal,
    // ---- KUSI: calm wizard (build 1615, dosing review R11-8). Read from what the mapper already has; only ever used to
    // withhold a start value of the calm sheet ([app.aaps.kusi.calmhome.model.wizard.StartValueRules]), never to allow one
    /** the newest valid carbs entry (grams > 0, not more than 1 min in the future), null = none */
    val lastCarbsAt: Long? = null,
    /** a valid carbs entry more than 1 min in the future (pending eCarbs parts) */
    val carbsPending: Boolean = false,
    /** the newest reading below LOW in the host's 3 h of readings, null = none */
    val lastLowAt: Long? = null,
    /** a zero temp runs: a temp basal below 0,05 U/h while the profile basal is at least that */
    val zeroTemp: Boolean = false,
    /** a temp target above the profile target runs (Activity, Hypo, or any higher one; an unknown profile target counts) */
    val ttAboveProfile: Boolean = false,
    /** AAPS's flag marks the profile modified (Calm home shows its name then) */
    val profileModified: Boolean = false
)

/** The flow's glucose rule (FINAL_SPEC S1-F): a fingerstick first from 9 min, stricter than Calm home's 12 min */
object FlowGlucose {

    /** From this age the calculator needs a fingerstick: the stock wizard's own threshold (stricter than the home's 12 min) */
    const val FRESH_MS = 9 * 60_000L

    /** The reading is too old, missing, in the future, or AAPS flags it (frozen, doubled): the old value is never used */
    fun needsFingerstick(f: InsulinFlowFacts, availability: InsulinAvailability, now: Long): Boolean {
        val reason = (availability as? InsulinAvailability.DialogsOnly)?.reason
        if (reason == DialogsOnlyReason.GLUCOSE_OLD || reason == DialogsOnlyReason.BG_FROZEN || reason == DialogsOnlyReason.BG_QUALITY) return true
        return !fresh(f.bgMgdl, f.bgTimestamp, now)
    }

    /** A reading younger than [FRESH_MS] (and not from the future) */
    fun fresh(bgMgdl: Double?, bgTimestamp: Long?, now: Long): Boolean = bgMgdl != null && freshAt(bgTimestamp, now)

    /** A reading time younger than [FRESH_MS] (and not from the future) */
    fun freshAt(bgTimestamp: Long?, now: Long): Boolean =
        bgTimestamp != null && now - bgTimestamp < FRESH_MS && bgTimestamp - now <= WidgetLogic.FUTURE_TOLERANCE_MS

    /** Whole minutes since the reading, null without one */
    fun ageMin(bgTimestamp: Long?, now: Long): Long? = bgTimestamp?.let { ((now - it) / 60_000L).coerceAtLeast(0L) }
}
