package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.interfaces.utils.Round
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.confirmcore.KusiConfirmBuilder

/**
 * KUSI: insulin flow, owner decision Q2 (ENGINEERING_PLAN §7.3). The two quick pills on the Insulin sheet, 0,5 and 1,0
 * units. A pill never gives on a tap: it prepares the same FIXED batch as the stock insulin dialog (floored to the step,
 * capped by the master) and opens the confirm with its hold. First match wins; every "off" has words. A low is no reason
 * to hide them (owner, 30 Nov 2026: nothing is locked in a low; the sheet and the confirm warn), falling fast still is.
 */
object QuickAmountRules {

    val NOMINALS: List<Double> = listOf(0.5, 1.0)

    sealed interface Off {
        data class Dialogs(val reason: DialogsOnlyReason) : Off
        data object NoFreshGlucose : Off
        data object TrendUnknown : Off
        data object FallingFast : Off
        data object PodCannotGive : Off
        data object CarbsTyped : Off
        data object NotReady : Off
        data object SmbDelivering : Off
        data object Busy : Off
    }

    data class Pill(val nominal: Double, val amount: Double, val aboveMax: Boolean)

    sealed interface State {
        /** the role forbids the insulin dialog, viewing only, or locked (the lock view shows instead) */
        data object Hidden : State
        data class Disabled(val off: Off) : State
        data class Offered(val pills: List<Pill>) : State
    }

    /**
     * @param needsFingerstick S1-F (glucose 9 min or older, none, frozen, flagged)
     * @param deltaMgdl the newest reading's 5-minute delta, null = unknown
     * @param maxBolus the max bolus (constraint value, or the hard limit when that is not positive)
     * @param step the pump step for an amount (`ConcentrationHelper.bolusStep`)
     */
    fun state(
        availability: InsulinAvailability,
        needsFingerstick: Boolean,
        deltaMgdl: Double?,
        carbsTyped: Boolean,
        vmInitialized: Boolean,
        forcedRecordOnly: Boolean,
        smbBeingDelivered: Boolean,
        busy: Boolean,
        anyAmountAllowed: Boolean,
        maxBolus: Double,
        step: (Double) -> Double
    ): State = when {
        !anyAmountAllowed || availability !is InsulinAvailability.Normal && availability !is InsulinAvailability.DialogsOnly -> State.Hidden
        availability is InsulinAvailability.DialogsOnly          -> State.Disabled(Off.Dialogs(availability.reason))
        needsFingerstick                                         -> State.Disabled(Off.NoFreshGlucose)
        deltaMgdl == null || deltaMgdl.isNaN()                   -> State.Disabled(Off.TrendUnknown)
        deltaMgdl <= KusiConfirmBuilder.FALLING_FAST_MGDL        -> State.Disabled(Off.FallingFast)
        forcedRecordOnly                                         -> State.Disabled(Off.PodCannotGive)
        carbsTyped                                               -> State.Disabled(Off.CarbsTyped)
        !vmInitialized                                           -> State.Disabled(Off.NotReady)
        smbBeingDelivered                                        -> State.Disabled(Off.SmbDelivering)
        busy                                                     -> State.Disabled(Off.Busy)
        else                                                     -> State.Offered(
            NOMINALS.mapNotNull { nominal ->
                val amount = Round.floorTo(nominal, step(nominal))
                if (amount <= 0.0) null else Pill(nominal, amount, aboveMax = maxBolus > 0.0 && amount > maxBolus + 0.0005)
            }
        )
    }
}
