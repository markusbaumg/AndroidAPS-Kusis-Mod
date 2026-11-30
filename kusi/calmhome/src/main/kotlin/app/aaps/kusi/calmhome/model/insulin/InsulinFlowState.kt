package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.clientcontrol.FailureReason
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.widget.WidgetLogic

/**
 * KUSI: insulin flow (ENGINEERING_PLAN §4.2). The screens of the Calm insulin flow and what a Review asks for. Display
 * state only: the amounts come from the stock calculator view model and the master's prepared result.
 */

/** Where the confirm's glucose came from (FINAL_SPEC §3.2) */
enum class GlucoseSource { SENSOR, FINGERSTICK, NONE }

/** What a Review (or a quick pill) asks the master to prepare */
sealed interface FlowIntent {

    /**
     * the calculator (S1): a meal, a correction at 0 g, or carbs without insulin; the master recomputes. [bgMgdl] = the
     * glucose in the calculator's inputs at the Review (what the prepare sends), null without glucose: display only, it
     * lets the confirm's low line say whether the parked amount counted a low (build panel M2, re-check N1)
     */
    data class Wizard(val glucose: GlucoseSource, val previewInsulin: Double, val carbs: Int, val bgMgdl: Double? = null) : FlowIntent

    /** Own amount (S4): a FIXED pump bolus, optionally with the stock eating-soon TT */
    data class Own(val amount: Double, val eatingSoon: CalmBatchActions.EatingSoon?) : FlowIntent

    /** a quick pill on S1: a FIXED pump bolus, never on a tap */
    data class Quick(val amount: Double) : FlowIntent

    /** Pen dose (S5): recorded only, by construction */
    data class Pen(val amount: Double, val timestamp: Long, val insulinLabel: String?, val offsetMin: Int) : FlowIntent

    val isPen: Boolean get() = this is Pen

    val holdKind: HoldEndCheck.Kind
        get() = when (this) {
            is Wizard -> when (glucose) {
                GlucoseSource.SENSOR      -> HoldEndCheck.Kind.WIZARD_SENSOR
                GlucoseSource.FINGERSTICK -> HoldEndCheck.Kind.WIZARD_FINGERSTICK
                GlucoseSource.NONE        -> HoldEndCheck.Kind.WIZARD_NO_BG
            }

            is Own    -> HoldEndCheck.Kind.OWN
            is Quick  -> HoldEndCheck.Kind.QUICK
            is Pen    -> HoldEndCheck.Kind.PEN
        }
}

/** Words the flow shows after it took something back (all of them: nothing was given) */
sealed interface FlowNotice {
    data object Expired : FlowNotice
    data object ExpiredPen : FlowNotice

    /** the master refused the prepare (or the commit): its own words, else the reason's stock text */
    data class Refused(val detail: String?, val reason: FailureReason? = null) : FlowNotice

    /** a pump request the master can only record (C4) */
    data object CannotDeliver : FlowNotice

    /** a pen request that came back as a pump bolus or with another amount */
    data object Mismatch : FlowNotice
    data object LinesDiffer : FlowNotice
    data class PenAboveHard(val amount: Double, val hard: Double) : FlowNotice

    /** a pen dose AAPS could not record: no insulin configuration (nothing was prepared) */
    data object PenNoInsulin : FlowNotice

    /** a lock at the end of the hold or while open */
    data class NotGiven(val lock: InsulinLock) : FlowNotice
    data object BolusStarted : FlowNotice
    data object BolusMeanwhile : FlowNotice
    data class Changed(val reason: DialogsOnlyReason) : FlowNotice
    data class QuickOff(val off: QuickAmountRules.Off) : FlowNotice
    data class GlucoseOldNow(val minutes: Long?) : FlowNotice
    data class Blocked(val block: WidgetLogic.Block) : FlowNotice

    /** the loop turned late / the pod was not reached while the confirm was open */
    data object LoopChanged : FlowNotice
}

/** The screens (FINAL_SPEC S1–S9) */
sealed interface FlowScreen {

    /** S1 (with S1-F), [sub] = the Why panel (S2) or Adjust (S3) */
    data class Entry(val sub: Sub = Sub.CALC, val notice: FlowNotice? = null) : FlowScreen {

        enum class Sub { CALC, WHY, ADJUST }
    }

    /** S4 */
    data class Own(val notice: FlowNotice? = null) : FlowScreen

    /** S5 */
    data class Pen(val notice: FlowNotice? = null) : FlowScreen

    /**
     * waiting for the master's prepared result ("Checking with AAPS …"); [dialogsAtTap] = the "AAPS dialogs only" reason
     * the screen showed when the user tapped (a different one when the result arrives refuses it)
     */
    data class Preparing(val intent: FlowIntent, val from: FlowScreen, val dialogsAtTap: DialogsOnlyReason? = null) : FlowScreen

    /** S6 / S7 */
    data class Confirm(
        val intent: FlowIntent,
        val prepared: ActionProgress.Prepared,
        val frame: ConfirmFrame.Result,
        val from: FlowScreen,
        val dialogsAtOpen: DialogsOnlyReason?,
        val shownNewestBolus: Pair<Long, Long>?,
        /** the advisor's choice: null = not picked yet (only when `prepared.advisorApplies`) */
        val asAdvisor: Boolean? = null
    ) : FlowScreen {

        val holdsRequired: Int get() = (frame as? ConfirmFrame.Result.Pen)?.holds ?: 1
        val advisorPending: Boolean get() = prepared.advisorApplies && asAdvisor == null
    }

    /** the hold is done: the end check and the commit run ("Sending …", never re-arms) */
    data class Committing(val intent: FlowIntent, val prepared: ActionProgress.Prepared, val asAdvisor: Boolean) : FlowScreen

    /** S8; [asAdvisor] = "Give now, eat later": the carbs are not recorded yet */
    data class Outcome(val intent: FlowIntent, val prepared: ActionProgress.Prepared, val result: ActionProgress, val at: Long, val asAdvisor: Boolean = false) : FlowScreen

    /**
     * S9: [lock] is the lock it opened with; the screen names the live lock and says when it has cleared. Never a low
     * (owner, 30 Nov 2026: a low warns, it does not lock)
     */
    data class LockView(val lock: InsulinLock, val typedCarbs: Int, val notice: FlowNotice? = null) : FlowScreen
}
