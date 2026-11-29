package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.kusi.widget.WidgetLogic
import kotlin.math.abs

/**
 * What the Insulin button may open (design §4.6). Display and routing only: every path ends in a stock AAPS dialog
 * (calculator or insulin dialog) with that dialog's own constraints, protection and confirm. Calm home adds no dosing
 * code; it can only be stricter than the kusi widget's quick-bolus lock ([WidgetLogic.bolusBlock]), never looser.
 */
sealed class InsulinAvailability {

    /** Everything fine: the Insulin menu */
    data object Normal : InsulinAvailability()

    /** No padlock: the menu opens, but only with the AAPS dialogs (no quick amounts, which step 6 would add) */
    data class DialogsOnly(val reason: DialogsOnlyReason) : InsulinAvailability()

    /** Padlock and reason; a tap shows the reason in a short sheet */
    data class Locked(val reason: InsulinLock) : InsulinAvailability()

    /** A client phone without a paired master: no Insulin at all */
    data object ViewingOnly : InsulinAvailability()
}

/** Why the Insulin button is locked. First match of [InsulinRules.availability] wins. */
enum class InsulinLock {

    /** this phone's client role does not allow the insulin dialogs */
    NOT_ALLOWED,

    /** AAPS is still starting (Config.appInitialized false) */
    STARTING,

    /** a bolus is being delivered or waits in the queue */
    BOLUS_RUNNING,

    /**
     * MF5: a manual bolus ended less than a minute ago and its treatment record has not arrived yet ("Waiting for the
     * pod to confirm"): locked until the record arrives, so a second bolus is not given on a guess (stricter only)
     */
    WAITING_FOR_POD,

    /** pod fault: no insulin flows until a new pod is active */
    POD_FAULT,

    /** pod or pump suspended without a fault: no insulin until delivery is resumed */
    POD_SUSPENDED,

    /** a patch pump without an active pod */
    NO_POD,

    /** the pump is not initialized */
    PUMP_NOT_READY,

    /** the user disconnected the pump: no insulin at all */
    DISCONNECTED,
    SUPER_BOLUS,

    /** the loop is paused after a clock change */
    CLOCK_CHANGE,

    /** LOW or URGENT LOW, also a stale low (the last reading was low) */
    LOW,

    /** a bolus less than [WidgetLogic.RECENT_BOLUS_MS] ago */
    JUST_GIVEN,

    /** a quick-bolus lock this list does not name yet: locked, never let through */
    OTHER
}

/** Why only the AAPS dialogs are offered */
enum class DialogsOnlyReason {

    /** a paired client: the dialogs are sent to the main phone, which checks them */
    CLIENT,

    /** the user paused the loop: normal basal continues, a manual bolus is allowed */
    PAUSED,

    /** no fresh glucose (12 min or older, or none); the calculator takes a fingerstick */
    GLUCOSE_OLD,

    /** the loop has not run for [LoopWords.RED_MIN] minutes, or not since AAPS started */
    LOOP_LATE,

    /** the pump or pod is not reached (AAPS's URGENT notification): check it before dosing */
    PUMP_NOT_REACHED,

    /** AAPS flags the readings doubled (C05): check the sensor before dosing */
    BG_QUALITY,

    /** re-panel 1603: AAPS flags the readings flat (they look frozen): a fingerstick before dosing, named on the button */
    BG_FROZEN
}

object InsulinRules {

    /** "1,00 U · 2 min ago" on the Insulin button for this long after a manual bolus */
    const val JUST_BOLUSED_MS = 15 * 60 * 1000L

    /**
     * The widget's quick-bolus input built from the same snapshot, so the "never looser" property can be checked
     * against [WidgetLogic.bolusBlock] itself. `suspended` also counts a pump that reports suspended.
     */
    fun bolusInput(i: CalmInput): WidgetLogic.BolusInput = WidgetLogic.BolusInput(
        aps = i.aps,
        appInitialized = i.appInitialized,
        pumpInitialized = i.pumpInitialized,
        suspended = i.pumpSuspended || i.mode?.pausesLoopExecution() == true,
        bolusInQueue = i.bolusInQueue || i.bolus != null,
        bgMgdl = i.bgMgdl,
        bgTimestamp = i.bgTimestamp,
        now = i.now,
        lastBolusAt = i.lastBolus?.at
    )

    /**
     * First match wins: viewing only, then the locks, then "AAPS dialogs only", else normal. Whatever the widget's
     * lock blocks is locked or "AAPS dialogs only" here ([OTHER] catches a block no rule names).
     *
     * @param range range of the shown (or, when stale, the last) reading; null without one
     * @param podFault the pod delivers nothing until it is changed (CalmStateMapper.podFault)
     * @param loopAgeMin whole minutes since the last loop run, null = none since AAPS started
     * @param podSuspended the pod or pump is suspended without a fault (CalmStateMapper.podSuspended)
     */
    fun availability(i: CalmInput, range: GlucoseRange?, podFault: Boolean, loopAgeMin: Long?, podSuspended: Boolean = false): InsulinAvailability {
        if (i.viewingOnly) return InsulinAvailability.ViewingOnly
        lock(i, range, podFault, podSuspended)?.let { return InsulinAvailability.Locked(it) }
        dialogsOnly(i, range, loopAgeMin)?.let { return InsulinAvailability.DialogsOnly(it) }
        // Safety net: a widget lock that no rule above names stays locked
        if (WidgetLogic.bolusBlock(bolusInput(i)) != null) return InsulinAvailability.Locked(InsulinLock.OTHER)
        return InsulinAvailability.Normal
    }

    private fun lock(i: CalmInput, range: GlucoseRange?, podFault: Boolean, podSuspended: Boolean): InsulinLock? = when {
        !i.insulinAllowed                                                  -> InsulinLock.NOT_ALLOWED
        !i.appInitialized                                                  -> InsulinLock.STARTING
        i.bolus != null || i.bolusInQueue                                  -> InsulinLock.BOLUS_RUNNING
        CalmStateMapper.bolusDone(i)?.let { it.delivered == null } == true -> InsulinLock.WAITING_FOR_POD
        podFault                                                           -> InsulinLock.POD_FAULT
        podSuspended                                                       -> InsulinLock.POD_SUSPENDED
        i.mode == RM.Mode.DISCONNECTED_PUMP                                -> InsulinLock.DISCONNECTED
        i.aps && !i.pumpInitialized                                        -> if (i.patchPump) InsulinLock.NO_POD else InsulinLock.PUMP_NOT_READY
        i.mode == RM.Mode.SUPER_BOLUS                                      -> InsulinLock.SUPER_BOLUS
        i.mode == RM.Mode.SUSPENDED_BY_DST                                 -> InsulinLock.CLOCK_CHANGE
        range == GlucoseRange.LOW || range == GlucoseRange.URGENT_LOW      -> InsulinLock.LOW
        i.lastBolus != null && abs(i.now - i.lastBolus.at) < WidgetLogic.RECENT_BOLUS_MS -> InsulinLock.JUST_GIVEN
        else                                                               -> null
    }

    private fun dialogsOnly(i: CalmInput, range: GlucoseRange?, loopAgeMin: Long?): DialogsOnlyReason? = when {
        !i.aps                                                             -> DialogsOnlyReason.CLIENT
        i.mode == RM.Mode.SUSPENDED_BY_USER                                -> DialogsOnlyReason.PAUSED
        i.bgMgdl == null || range == null || WidgetLogic.isStale(i.bgTimestamp, i.now) -> DialogsOnlyReason.GLUCOSE_OLD
        loopAgeMin == null || loopAgeMin >= LoopWords.RED_MIN              -> DialogsOnlyReason.LOOP_LATE
        // S9 (panel C): stricter only, a reason line in the Insulin menu
        i.notes.any { it.id == NotificationId.PUMP_UNREACHABLE }          -> DialogsOnlyReason.PUMP_NOT_REACHED
        i.bgQuality == BgQuality.FLAT                                      -> DialogsOnlyReason.BG_FROZEN
        i.bgQuality != BgQuality.OK                                        -> DialogsOnlyReason.BG_QUALITY
        else                                                               -> null
    }

    /** The newest manual bolus while it is between [WidgetLogic.RECENT_BOLUS_MS] and [JUST_BOLUSED_MS] old */
    fun justBolused(i: CalmInput): LastBolus? =
        i.lastBolus?.takeIf { i.now - it.at >= WidgetLogic.RECENT_BOLUS_MS && i.now - it.at < JUST_BOLUSED_MS }
}
