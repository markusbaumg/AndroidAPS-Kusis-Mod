package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.confirmcore.KusiConfirmBuilder
import app.aaps.kusi.widget.WidgetLogic

/**
 * KUSI: insulin flow (ENGINEERING_PLAN §7.7). The re-check at the end of the hold, on fresh data, as the kusi widget's
 * `WidgetBolusActivity.onOk` does. It can only refuse: every refusal discards the id and shows its words, nothing is
 * retried by itself. Never looser than Calm home's availability or the widget's [WidgetLogic.bolusBlocks], except the
 * widget's LOW block (owner, 30 Nov 2026: nothing is locked in a low; the confirm warns instead, [FlowLowWarning]), as
 * Calm home's availability leaves it out (`InsulinRules.bolusInputLowBlind`).
 */
object HoldEndCheck {

    /** What the confirm is for: [sensorBased] = it needs fresh sensor glucose (the calculator on the sensor, a quick amount) */
    enum class Kind(val sensorBased: Boolean, val pen: Boolean) {
        WIZARD_SENSOR(true, false),
        WIZARD_FINGERSTICK(false, false),
        WIZARD_NO_BG(false, false),
        OWN(false, false),
        QUICK(true, false),
        PEN(false, true)
    }

    sealed interface Refusal {
        data class Locked(val lock: InsulinLock) : Refusal

        /** quick amounts are off in every dialogs-only state */
        data class QuickOff(val reason: DialogsOnlyReason) : Refusal

        /** sensor glucose is old, missing or flagged: back to the fingerstick screen */
        data object GlucoseOld : Refusal

        /** a dialogs-only reason that was not there when the confirm opened */
        data class Changed(val reason: DialogsOnlyReason) : Refusal

        /** a widget block that applies to this path */
        data class Block(val block: WidgetLogic.Block) : Refusal

        /** a bolus was given or recorded meanwhile */
        data object BolusMeanwhile : Refusal
        data object FallingFast : Refusal
        data object TrendUnknown : Refusal
    }

    /**
     * Blocks that never apply here: the screen is open (not locked), the amount is the master's, not typed here, and LOW
     * (owner, 30 Nov 2026: a low warns, it never locks; a stale low still refuses a sensor-based dose as old glucose)
     */
    private val ALWAYS_IGNORED = setOf(
        WidgetLogic.Block.NOT_SUPPORTED, WidgetLogic.Block.SCREEN_LOCKED, WidgetLogic.Block.INVALID_AMOUNT, WidgetLogic.Block.CONSTRAINED_TO_ZERO,
        WidgetLogic.Block.LOW
    )
    private val GLUCOSE_BLOCKS = setOf(WidgetLogic.Block.NO_BG, WidgetLogic.Block.STALE)
    private val PUMP_BLOCKS = setOf(WidgetLogic.Block.PUMP_NOT_READY, WidgetLogic.Block.SUSPENDED)
    private val GLUCOSE_REASONS = setOf(DialogsOnlyReason.GLUCOSE_OLD, DialogsOnlyReason.BG_FROZEN, DialogsOnlyReason.BG_QUALITY)

    /**
     * @param availability the newest Calm availability (pen: `flow.penAvailability`)
     * @param dialogsAtOpen the dialogs-only reason when the confirm opened, null when none
     * @param snapshot the master's widget input on fresh data (null on a client: the master checks again in confirm)
     * @param newestBolus / [shownNewestBolus] the newest bolus (id, time) now and when the confirm opened (master only)
     * @param lastBgTimestamp the newest reading's time (`LastBgData.lastBg()`), null without one
     * @param deltaMgdl the newest 5-minute delta
     */
    fun check(
        kind: Kind,
        availability: InsulinAvailability,
        dialogsAtOpen: DialogsOnlyReason?,
        snapshot: WidgetLogic.BolusInput?,
        newestBolus: Pair<Long, Long>?,
        shownNewestBolus: Pair<Long, Long>?,
        lastBgTimestamp: Long?,
        deltaMgdl: Double?,
        now: Long
    ): Refusal? {
        // 1. Calm availability
        when (availability) {
            InsulinAvailability.ViewingOnly    -> return Refusal.Locked(InsulinLock.NOT_ALLOWED)
            is InsulinAvailability.Locked      -> return Refusal.Locked(availability.reason)
            is InsulinAvailability.DialogsOnly -> {
                val r = availability.reason
                if (kind == Kind.QUICK) return Refusal.QuickOff(r)
                if (kind.sensorBased && r in GLUCOSE_REASONS) return Refusal.GlucoseOld
                if (r != dialogsAtOpen) return Refusal.Changed(r)
            }

            InsulinAvailability.Normal         -> Unit
        }
        // 2. the widget's blocks on the master's fresh snapshot, minus the ones that do not apply to this path
        if (snapshot != null) {
            val blocks = WidgetLogic.bolusBlocks(snapshot.copy(screenLocked = false, amount = null, amountAfterConstraints = null))
                .filterNot { it in ALWAYS_IGNORED }
                .filterNot { !kind.sensorBased && it in GLUCOSE_BLOCKS }
                .filterNot { kind.pen && it in PUMP_BLOCKS }
            blocks.firstOrNull()?.let { b ->
                return if (b in GLUCOSE_BLOCKS) Refusal.GlucoseOld else Refusal.Block(b)
            }
            // 3. a bolus given or recorded meanwhile (watch, widget, client, another screen)
            if (newestBolus != shownNewestBolus) return Refusal.BolusMeanwhile
        }
        // 4. sensor-based: the reading must still be fresh (9 min)
        if (kind.sensorBased && !FlowGlucose.freshAt(lastBgTimestamp, now)) return Refusal.GlucoseOld
        // 5. quick: not falling fast, trend known
        if (kind == Kind.QUICK) {
            if (deltaMgdl == null || deltaMgdl.isNaN()) return Refusal.TrendUnknown
            if (deltaMgdl <= KusiConfirmBuilder.FALLING_FAST_MGDL) return Refusal.FallingFast
        }
        return null
    }
}
