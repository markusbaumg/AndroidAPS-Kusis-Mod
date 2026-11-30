package app.aaps.kusi.calmhome.model.insulin

/**
 * KUSI: insulin flow, owner decision Q3 (ENGINEERING_PLAN §7.4). A pen dose is recorded as typed (the master records
 * record-only uncapped, as the stock insulin dialog does). Above the max bolus it is allowed with an amber line and a
 * second hold; above AAPS's hard limit for one bolus ([app.aaps.core.interfaces.utils.HardLimits.maxBolus], the value
 * SafetyPlugin caps every delivered bolus with) it is refused in words. Kusi side only: no new number, no core change.
 */
object PenAmountRule {

    sealed interface Result {
        data object Empty : Result
        data object Invalid : Result
        data object Ok : Result
        /** above the max bolus, at most the hard limit: amber line, two holds */
        data class AboveMax(val max: Double) : Result
        /** above the hard limit: refused, Review off */
        data class AboveHardLimit(val hard: Double) : Result
    }

    private const val EPS = 0.0005

    /** The max bolus the pen check uses: the constraint's value, or the hard limit when that is not positive (stock fallback) */
    fun effectiveMax(maxBolus: Double, hardLimit: Double): Double = if (maxBolus > 0.0) maxBolus else hardLimit

    fun check(amount: Double?, maxBolus: Double, hardLimit: Double): Result {
        if (amount == null) return Result.Empty
        if (amount.isNaN() || amount <= 0.0) return Result.Invalid
        val max = effectiveMax(maxBolus, hardLimit)
        return when {
            amount > hardLimit + EPS -> Result.AboveHardLimit(hardLimit)
            amount > max + EPS       -> Result.AboveMax(max)
            else                     -> Result.Ok
        }
    }

    /** Holds the pen confirm needs: two above the max bolus, else one */
    fun requiredHolds(r: Result): Int = if (r is Result.AboveMax) 2 else 1
}
