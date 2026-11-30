package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.data.ui.ConfirmationLine
import app.aaps.core.data.ui.ConfirmationRole
import kotlin.math.abs

/**
 * KUSI: insulin flow (FINAL_SPEC S6 "Frame follows the action", ENGINEERING_PLAN §7.6). The confirm's frame comes from
 * the master's prepared result, never from the screen the user came from, and the big number is the master's offer
 * (`Prepared.offeredInsulin`), which must equal the number in its BOLUS line. Every refusal discards the id.
 */
object ConfirmFrame {

    const val EPS = 0.0005

    /**
     * The BOLUS line writes the amount with two decimals (`format_insulin_units`): it may differ from the offer by the
     * display rounding only (a 0,025 step pump's 1,025 reads "1.03" or "1.02"), never by a step of the owner's pump
     */
    const val LINE_TOLERANCE = 0.005 + EPS

    enum class Kind { PUMP, PEN }

    sealed interface Result {
        /** the pump frame; [carbsOnly] = insulin 0 with carbs; [bigFromLine] = no offered field (older master): draw the BOLUS line large */
        data class Pump(val carbsOnly: Boolean, val bigFromLine: Boolean, val limited: Boolean) : Result

        /** the pen frame; [holds] = 2 above the max bolus */
        data class Pen(val holds: Int) : Result

        /** a pump request the master can only record: never shown as a hold to record (C4) */
        data object CannotDeliver : Result

        /** a pen request that is not record-only, or not the typed amount */
        data object Mismatch : Result

        /** the big number and the BOLUS line differ, or the line set is not what the offer says */
        data object LinesDiffer : Result

        /** a pen offer above AAPS's hard limit for one bolus */
        data class PenAboveHard(val hard: Double) : Result
    }

    private val NUMBER = Regex("""-?\d+([.,]\d+)?""")

    /** The first number of a BOLUS line ("Bolus: 4.00 U", "Bolus: 4,00 IE (80 %)"), null without one */
    fun lineNumber(text: String): Double? = NUMBER.find(text)?.value?.replace(',', '.')?.toDoubleOrNull()

    /**
     * The line set agrees with the offer: offered > 0 → exactly one BOLUS line with that number; offered == 0 → no BOLUS
     * line; offered == null (older master) → no check.
     */
    fun linesAgree(lines: List<ConfirmationLine>, offered: Double?): Boolean {
        if (offered == null) return true
        val bolus = lines.filter { it.role == ConfirmationRole.BOLUS }
        if (offered <= EPS) return bolus.isEmpty()
        if (bolus.size != 1) return false
        val n = lineNumber(bolus[0].text) ?: return false
        return abs(n - offered) <= LINE_TOLERANCE
    }

    /** The limit card: the master cut the request */
    fun limited(requested: Double?, offered: Double?): Boolean =
        requested != null && offered != null && requested > offered + EPS

    /**
     * The limit card may name the max bolus only when the offer is the max bolus floored to the pump step (SafetyPlugin
     * caps, then the pump rounds down); any other cut (IOB, TDD, the hard limit, a step below it) says "your limits"
     */
    fun cutToMaxBolus(offered: Double?, maxBolus: Double, step: Double): Boolean {
        if (offered == null || maxBolus <= 0.0) return false
        val s = if (step > 0.0) step else 0.05
        return offered <= maxBolus + EPS && maxBolus - offered < s - EPS
    }

    /**
     * @param recordOnly `Prepared.recordOnly` (null = an older master that does not say)
     * @param penTyped the typed pen amount (PEN only)
     * @param hardLimit `HardLimits.maxBolus()`
     * @param penMax the pen check's max bolus (PEN only)
     */
    fun check(
        kind: Kind,
        recordOnly: Boolean?,
        offered: Double?,
        requested: Double?,
        offeredCarbs: Int?,
        lines: List<ConfirmationLine>,
        penTyped: Double? = null,
        hardLimit: Double = Double.MAX_VALUE,
        penMax: Double = Double.MAX_VALUE
    ): Result = when (kind) {
        Kind.PUMP -> when {
            recordOnly == true          -> Result.CannotDeliver
            !linesAgree(lines, offered) -> Result.LinesDiffer
            else                        -> Result.Pump(
                carbsOnly = offered != null && offered <= EPS && (offeredCarbs ?: 0) > 0,
                bigFromLine = offered == null,
                limited = limited(requested, offered)
            )
        }

        Kind.PEN  -> when {
            recordOnly != true                                              -> Result.Mismatch
            offered == null || penTyped == null || abs(offered - penTyped) > EPS -> Result.Mismatch
            offered > hardLimit + EPS                                       -> Result.PenAboveHard(hardLimit)
            !linesAgree(lines, offered)                                     -> Result.LinesDiffer
            else                                                            -> Result.Pen(holds = PenAmountRule.requiredHolds(PenAmountRule.check(offered, penMax, hardLimit)))
        }
    }
}
