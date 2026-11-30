package app.aaps.kusi.whatif.report

import app.aaps.kusi.whatif.control.Column
import app.aaps.kusi.whatif.control.RowStatus
import app.aaps.kusi.whatif.engine.EngineResult
import app.aaps.kusi.whatif.input.BuildEra
import app.aaps.kusi.whatif.input.EchoParser
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.LoopInput
import kotlin.math.min

/**
 * The compared values of one decision: the phone's, the replay's or a variant's (the columns of DESIGN 7.2).
 * Only these numbers are kept per loop, so a run over weeks of loops stays small in memory.
 */
class Decision(
    val units: Double?,
    val rate: Double?,
    val duration: Int?,
    val insulinReq: Double?,
    val eventualBG: Double?,
    val variableSens: Double?,
    val sensitivityRatio: Double?,
    val acce: Double?,
    val bgf: Double?,
    val pp: Double?,
    val dura: Double?,
    val final: Double?,
    val smbOn: Boolean?,
    val smbOffReason: String?,
    val loop: String?,
    val smbRatio: Double?,
    /** First part of RT.reason (up to the first ';'), for the report's top lists. */
    val reasonHead: String?
) {

    /** SMB units requested, 0 when none. */
    val smb: Double get() = units?.takeIf { it.isFinite() } ?: 0.0

    /**
     * Net insulin of a new temp basal over its first 30 min: (rate - current basal) x min(duration, 30) / 60;
     * 0 when the decision sets no new temp basal (DESIGN 7.2).
     */
    fun tbrNet30(currentBasal: Double?): Double {
        val r = rate ?: return 0.0
        val d = duration ?: return 0.0
        val cb = currentBasal ?: return 0.0
        if (!r.isFinite()) return 0.0
        return (r - cb) * min(d, 30) / 60.0
    }

    companion object {

        private fun head(reason: String): String? = reason.substringBefore(';').trim().take(160).ifEmpty { null }

        fun replay(r: EngineResult): Decision {
            val rt = r.rt
            val f = r.factors
            return Decision(
                rt.units, rt.rate, rt.duration, rt.insulinReq, rt.eventualBG, r.variableSens, rt.sensitivityRatio,
                f.acceIsf, f.bgIsf, f.ppIsf, f.duraIsf, f.finalIsf, f.smbOn, f.smbOffReason, r.loopWantedSmb, r.smbRatio, head(rt.reason.toString())
            )
        }

        /** The phone's decision; 3.4 rows have their factors only as printed text (2 decimals). */
        fun phone(input: LoopInput): Decision? {
            val rt = input.phone ?: return null
            val ce = rt.consoleError ?: emptyList()
            val f = rt.autoIsf
            val printed = if (f == null) EchoParser.printedFactors(ce) else null
            return Decision(
                rt.units, rt.rate, rt.duration, rt.insulinReq, rt.eventualBG, input.profile.variable_sens, rt.sensitivityRatio,
                f?.acceIsf ?: printed?.acce, f?.bgIsf ?: printed?.bg, f?.ppIsf ?: printed?.pp, f?.duraIsf ?: printed?.dura, f?.finalIsf ?: printed?.final,
                f?.smbOn, f?.smbOffReason, EchoParser.expectedLoopLevel(ce, input.microBolusAllowed), EchoParser.smbRatio2(ce), head(rt.reason.toString())
            )
        }
    }
}

/** A loop the phone values of the `phone:` block do not reproduce (error E12). */
class PhoneMismatch(val field: String, val stored: Double, val computed: Double)

/** One variant on one loop (runs.csv). [decision] is null when the loop was skipped or the variant could not run. */
class VariantRun(
    val inWindow: Boolean,
    /** 1-based indexes of the rules whose window matched. */
    val rules: List<Int>,
    /** Why the what-if is approximate in this loop (LoopSettings.approxReasons); empty when exact or out of the window. */
    val approxReasons: List<String>,
    val clamps: List<String>,
    val decision: Decision?,
    /** Knobs that applied and whose effective value differs from the phone's (for W02). */
    val changedKnobs: Set<String> = emptySet(),
    /** Knobs that applied to the loop. */
    val appliedKnobs: Set<String> = emptySet(),
    val scaleClamped: Boolean = false,
    val overlap: Boolean = false,
    /** SMB switches set to true where the row does not show that the phone would allow them, with why (W06). */
    val unverifiedSwitches: List<String> = emptyList(),
    /** The variant could not run in this loop: its settings were refused or the engine failed (W07); see [error]. */
    val engineError: Boolean = false,
    val error: String? = null
) {

    /** runs.csv `approx`. */
    val approx: Boolean get() = approxReasons.isNotEmpty()
}

/**
 * Everything kept of one loop after the control replay and the variants: identity, control status and
 * evidence, a few inputs for the reports, and the phone, replay and variant decisions.
 */
class LoopRecord(
    val timestamp: Long,
    val sourceId: String,
    val rowId: Long,
    val utcOffsetMs: Long,
    val era: BuildEra,
    val status: RowStatus,
    /** First gated column that differs (or "exception"). */
    val firstDiff: String?,
    val flags: List<String>,
    /** Race evidence (RACE_*), or what failed (ENGINE). */
    val evidence: String?,
    val bg: Double?,
    val delta: Double?,
    val iob: Double?,
    val cob: Double?,
    /** Temp target in mg/dL when one was active. */
    val tt: Double?,
    val currentBasal: Double?,
    val phone: Decision?,
    val replay: Decision?,
    val reasonEqual: Boolean?,
    val consoleEqual: Boolean?,
    /** Per compared column: equal or not (DESIGN 6.2); empty for skipped rows. */
    val columns: Map<Column, Boolean>,
    val variants: List<VariantRun>,
    val phoneMismatches: List<PhoneMismatch> = emptyList()
) {

    val crossVersion: Boolean get() = era.kind == EraKind.CROSS_VERSION

    companion object {

        val ORDER: Comparator<LoopRecord> = compareBy<LoopRecord>({ it.timestamp }, { it.sourceId }, { it.rowId })
    }
}
