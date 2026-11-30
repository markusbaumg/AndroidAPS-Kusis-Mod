package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.kusi.widget.WidgetLogic
import kotlin.math.abs

/**
 * What the Insulin button may open (design §4.6). Display and routing only, Calm home computes no dose: the menu ends
 * in a stock AAPS dialog (calculator or insulin dialog) with that dialog's own constraints, protection and confirm; the
 * insulin sheet (build 1611, `ui/insulin`) prepares and commits through the same stock path (AAPS's own prepare and
 * lines, one confirm, a hold). Calm home is never looser than the kusi widget's quick-bolus lock
 * ([WidgetLogic.bolusBlock]), **except LOW and URGENT LOW** (owner, 30 Nov 2026: "do not lock the insulin button when
 * you're low. I don't want this restraint"). A low is a warning, not a lock, on every screen: the Insulin button, the
 * Insulin menu, the insulin sheet with its quick amounts, Own amount and the pump confirm open as in the normal state
 * and show a non-blocking red warning; a dose still takes the confirm (and on the sheet the hold), and the stock dialogs
 * keep all their own checks. The home widget's calculator pill and the watch's quick-bolus picker follow the same rule
 * (kusi/4.0.0-nolowlock, build 1611). Only the widget's own quick-bolus pills keep [WidgetLogic.bolusBlock]'s LOW block,
 * and they are not built (`kusi.widget.quickBolus` off; owner, 30 Nov 2026: it stays off). The lock widget has no
 * bolus control.
 */
sealed class InsulinAvailability {

    /** Everything fine: the Insulin menu */
    data object Normal : InsulinAvailability()

    /** No padlock: the menu or the sheet opens with the AAPS dialogs and the calculator; the sheet's quick amounts are off, with the reason */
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

    // (no LOW: owner, 30 Nov 2026, Insulin is not locked in a low; the Insulin menu warns instead)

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
     * The widget's input with its LOW rule left out (owner, 30 Nov 2026): a reading below LOW is raised to LOW, so
     * [WidgetLogic.bolusBlock] goes on to its next rules (RECENT_BOLUS comes after LOW in its order). Every other block
     * still applies. Only for [availability]'s safety net; the widget itself is untouched.
     */
    fun bolusInputLowBlind(i: CalmInput): WidgetLogic.BolusInput = bolusInput(i).let { b ->
        val bg = b.bgMgdl
        if (bg != null && bg < WidgetLogic.LOW_MGDL) b.copy(bgMgdl = WidgetLogic.LOW_MGDL) else b
    }

    /**
     * First match wins: viewing only, then the locks, then "AAPS dialogs only", else normal. Whatever the widget's
     * lock blocks is locked or "AAPS dialogs only" here ([OTHER] catches a block no rule names), except its LOW block
     * ([bolusInputLowBlind]): a fresh LOW or URGENT LOW is [InsulinAvailability.Normal], a stale low "AAPS dialogs only"
     * ([DialogsOnlyReason.GLUCOSE_OLD]) as any old reading.
     *
     * @param range range of the shown (or, when stale, the last) reading; null without one
     * @param podFault the pod delivers nothing until it is changed (CalmStateMapper.podFault)
     * @param loopAgeMin whole minutes since the last loop run, null = none since AAPS started
     * @param podSuspended the pod or pump is suspended without a fault (CalmStateMapper.podSuspended)
     */
    fun availability(i: CalmInput, range: GlucoseRange?, podFault: Boolean, loopAgeMin: Long?, podSuspended: Boolean = false): InsulinAvailability {
        if (i.viewingOnly) return InsulinAvailability.ViewingOnly
        lock(i, podFault, podSuspended)?.let { return InsulinAvailability.Locked(it) }
        dialogsOnly(i, range, loopAgeMin)?.let { return InsulinAvailability.DialogsOnly(it) }
        // Safety net: a widget lock that no rule above names stays locked; the widget's LOW block alone does not lock
        // Calm home (owner, 30 Nov 2026)
        if (WidgetLogic.bolusBlock(bolusInputLowBlind(i)) != null) return InsulinAvailability.Locked(InsulinLock.OTHER)
        return InsulinAvailability.Normal
    }

    private fun lock(i: CalmInput, podFault: Boolean, podSuspended: Boolean): InsulinLock? = when {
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
        // no LOW lock (owner, 30 Nov 2026): a low opens the Insulin menu with its warning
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
