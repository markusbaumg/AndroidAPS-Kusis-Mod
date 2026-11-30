package app.aaps.kusi.whatif.engine.fakes

import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.core.keys.interfaces.TextRef
import kotlin.math.max
import kotlin.math.min

/**
 * HardLimits for the pre-step: the four verifyHardLimits overloads clamp, as HardLimitsImpl does (which also
 * posts a notification, not needed here). Everything else is strict.
 */
open class ClampHardLimits : HardLimits by strict<HardLimits>() {

    private fun clamp(v: Double, lo: Double, hi: Double) = if (v < lo || v > hi) min(max(v, lo), hi) else v
    override fun verifyHardLimits(value: Double, valueName: TextRef, lowLimit: Double, highLimit: Double): Double = clamp(value, lowLimit, highLimit)
    override fun verifyHardLimits(value: Double, valueName: TextRef, limits: ClosedFloatingPointRange<Double>): Double = clamp(value, limits.start, limits.endInclusive)
    override fun verifyHardLimits(value: Double, valueName: Int, lowLimit: Double, highLimit: Double): Double = clamp(value, lowLimit, highLimit)
    override fun verifyHardLimits(value: Double, valueName: Int, limits: ClosedFloatingPointRange<Double>): Double = clamp(value, limits.start, limits.endInclusive)
}
