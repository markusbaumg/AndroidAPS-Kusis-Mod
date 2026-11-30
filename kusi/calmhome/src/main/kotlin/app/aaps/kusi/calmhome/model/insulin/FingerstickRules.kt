package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.data.configuration.Constants
import kotlin.math.abs

/**
 * KUSI: insulin flow (FINAL_SPEC §3.2, ENGINEERING_PLAN §7.2). The fingerstick field of S1-F. Empty on open, never
 * pre-filled; a value far from the last sensor value needs a deliberate "Yes". A low value is the user's measured glucose
 * and goes into the calculator like any other (owner, 30 Nov 2026: nothing is locked in a low; the sheet and the confirm
 * warn, [FlowLowWarning]).
 */
object FingerstickRules {

    /** The stock `updateBg` range: 0–30 mmol/L, 0–500 mg/dL */
    const val MAX_MMOL = 30.0
    const val MAX_MGDL = 500.0

    /** "Is the comma right?" when the value is this far from the last sensor value (5,0 mmol/L) or above [FAR_ABOVE_MGDL] */
    const val FAR_MGDL = 90.0
    const val FAR_ABOVE_MGDL = 360.0

    sealed interface Result {
        data object Empty : Result

        /** outside the stock range: refused in words, Review off */
        data class OutOfRange(val max: Double) : Result

        /** far from the sensor or very high: Review off until "Yes, … is right" */
        data object Far : Result

        /** a value the calculator may use (below the LOW line too: the flow then warns, [FlowLowWarning]) */
        data class Ok(val mgdl: Double) : Result
    }

    fun toMgdl(value: Double, mmol: Boolean): Double = if (mmol) value * Constants.MMOLL_TO_MGDL else value

    /**
     * @param value the typed value in the profile's units, null when empty
     * @param sensorMgdl the last sensor value (only to compare, never used for a dose)
     * @param farConfirmed the user tapped "Yes, … is right" for this very value
     */
    fun check(value: Double?, mmol: Boolean, sensorMgdl: Double?, farConfirmed: Boolean): Result {
        if (value == null) return Result.Empty
        val max = if (mmol) MAX_MMOL else MAX_MGDL
        if (value.isNaN() || value <= 0.0 || value > max) return Result.OutOfRange(max)
        val mgdl = toMgdl(value, mmol)
        val far = mgdl > FAR_ABOVE_MGDL || (sensorMgdl != null && abs(mgdl - sensorMgdl) > FAR_MGDL)
        if (far && !farConfirmed) return Result.Far
        return Result.Ok(mgdl)
    }
}
