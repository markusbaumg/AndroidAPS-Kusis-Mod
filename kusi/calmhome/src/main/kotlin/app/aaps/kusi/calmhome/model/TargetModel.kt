package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TTPreset
import kotlin.math.abs

/**
 * The temporary target as Calm home shows it (design §4.1, step 3). Display and routing only: a preset is set through
 * the stock quick-launch path (one stock confirm), everything else opens the stock temp-target screen. Nothing here
 * writes a target.
 */

/** The temp target AAPS has active now, as read from the database (TT, mg/dL) */
data class TtNow(
    val id: Long,
    val start: Long,
    /** ms; 0 or ≥ 30 days = no end */
    val duration: Long,
    val lowMgdl: Double,
    val highMgdl: Double,
    val reason: TT.Reason,
    /** the active scene's name when the scene set this TT (its scoped record), else null */
    val sceneName: String? = null
)

/** Who set the running target: the words after the reason ("Activity · set by you") */
enum class TtSource { YOU, AUTOMATION, WATCH, SCENE }

data class RunningTt(
    val lowMgdl: Double,
    val highMgdl: Double,
    val reason: TT.Reason,
    val source: TtSource,
    val sceneName: String?,
    val start: Long,
    /** null = no end set */
    val end: Long?
) {

    val targetMgdl: Double get() = (lowMgdl + highMgdl) / 2.0
    val isRange: Boolean get() = abs(highMgdl - lowMgdl) >= 0.5
}

/**
 * Why Target is locked: only a pod fault or a suspended pod (a target changes nothing while no insulin flows) and the
 * phone's role
 */
enum class TargetLock { POD_FAULT, POD_SUSPENDED, NOT_ALLOWED }

/** What the Target button may open */
sealed class TargetAvailability {

    /** The Target sheet: the owner's presets and "Custom target…" */
    data object Normal : TargetAvailability()

    /** A TT runs: "Change or end" → the stock temp-target screen */
    data object Running : TargetAvailability()

    data class Locked(val reason: TargetLock) : TargetAvailability()

    /** A client without a paired master: no Target */
    data object ViewingOnly : TargetAvailability()
}

/** How a preset's sub line describes it, compared with the profile target */
enum class PresetKind { LOWER, HIGHER, AFTER_LOW, SAME }

/** One row of the Target sheet: one of the owner's AAPS TT presets, in the stored order */
data class TtPresetRow(
    val id: String,
    /** the owner's name, or the translated name of a fixed preset; null = the sheet names it by its reason */
    val name: String?,
    val reason: TT.Reason,
    val targetMgdl: Double,
    val durationMs: Long,
    val kind: PresetKind,
    /**
     * C07: a preset that lowers the target, while glucose is LOW or URGENT LOW (also a stale low): grey with a padlock,
     * a tap explains and sends nothing (a lower target makes the loop dose more once glucose rises)
     */
    val locked: Boolean = false
)

data class TargetState(
    val availability: TargetAvailability = TargetAvailability.Normal,
    val running: RunningTt? = null,
    val presets: List<TtPresetRow> = emptyList(),
    /** the profile target now ("Target now 5,5 · profile" in the sheet), null = unknown */
    val profileTargetMgdl: Double? = null
)

object TargetRules {

    /** A TT this long or longer counts as "no end" (as the stock chip does: permanent, or a scene's indefinite TT) */
    const val NO_END_MS = 30L * 24 * 60 * 60 * 1000

    /**
     * Who set it. A scene first (its scoped record is this TT), then the reason AAPS stored: AUTOMATION (an automation
     * action), WEAR (the watch), anything else (the TT dialog, a quick-launch preset, the carbs dialog's Hypo) by you.
     */
    fun source(reason: TT.Reason, sceneManaged: Boolean): TtSource = when {
        sceneManaged                     -> TtSource.SCENE
        reason == TT.Reason.AUTOMATION   -> TtSource.AUTOMATION
        reason == TT.Reason.WEAR         -> TtSource.WATCH
        else                             -> TtSource.YOU
    }

    /** The TT that is active at [now], or null (none, not yet started, already ended) */
    fun running(tt: TtNow?, now: Long): RunningTt? {
        tt ?: return null
        val endless = tt.duration <= 0 || tt.duration >= NO_END_MS
        val end = if (endless) null else tt.start + tt.duration
        if (tt.start > now + FUTURE_TOLERANCE_MS) return null
        if (end != null && now >= end) return null
        return RunningTt(tt.lowMgdl, tt.highMgdl, tt.reason, source(tt.reason, tt.sceneName != null), tt.sceneName, tt.start, end)
    }

    /** First match wins: viewing only, the role, the pod-fault and pod-suspended locks, a running TT, else the sheet */
    fun availability(viewingOnly: Boolean, allowed: Boolean, podFault: Boolean, running: RunningTt?, podSuspended: Boolean = false): TargetAvailability = when {
        viewingOnly     -> TargetAvailability.ViewingOnly
        !allowed        -> TargetAvailability.Locked(TargetLock.NOT_ALLOWED)
        podFault        -> TargetAvailability.Locked(TargetLock.POD_FAULT)
        podSuspended    -> TargetAvailability.Locked(TargetLock.POD_SUSPENDED)
        running != null -> TargetAvailability.Running
        else            -> TargetAvailability.Normal
    }

    /**
     * The owner's presets in the stored order, each described against the profile target (display only). While [low]
     * (LOW or URGENT LOW, also a stale low) the presets that lower the target are locked (C07); Hypo, higher and same
     * stay open, the order never changes.
     */
    fun presets(presets: List<TTPreset>, profileTargetMgdl: Double?, low: Boolean = false): List<TtPresetRow> =
        presets.filter { it.targetValue > 0 && it.duration > 0 }.map { p ->
            val kind = kind(p.reason, p.targetValue, profileTargetMgdl)
            TtPresetRow(
                id = p.id,
                name = p.name?.takeIf { it.isNotBlank() } ?: p.displayName,
                reason = p.reason,
                targetMgdl = p.targetValue,
                durationMs = p.duration,
                kind = kind,
                // safety review m7: without a known profile target no preset can be shown not to lower it, so in a
                // low every preset but Hypo is locked (stricter only)
                locked = low && (kind == PresetKind.LOWER || (profileTargetMgdl == null && kind != PresetKind.AFTER_LOW))
            )
        }

    fun kind(reason: TT.Reason, targetMgdl: Double, profileTargetMgdl: Double?): PresetKind = when {
        reason == TT.Reason.HYPOGLYCEMIA                              -> PresetKind.AFTER_LOW
        profileTargetMgdl == null                                     -> PresetKind.SAME
        targetMgdl < profileTargetMgdl - SAME_MGDL                    -> PresetKind.LOWER
        targetMgdl > profileTargetMgdl + SAME_MGDL                    -> PresetKind.HIGHER
        else                                                          -> PresetKind.SAME
    }

    /** Within this of the profile target a preset is "Target", neither lower nor higher */
    private const val SAME_MGDL = 1.0
    private const val FUTURE_TOLERANCE_MS = 60_000L
}
