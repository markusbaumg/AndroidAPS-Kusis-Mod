package app.aaps.kusi.whatif.report

import app.aaps.kusi.whatif.control.Compare
import app.aaps.kusi.whatif.control.Tolerances
import app.aaps.kusi.whatif.variants.Diagnostic
import app.aaps.kusi.whatif.variants.Variant
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TreeMap

/** What changed between the baseline and a variant in one loop (runs.csv `changed`). */
object Changes {

    fun smb(b: Decision, v: Decision) = !Compare.close(b.units, v.units, Tolerances.UNITS)
    fun tbr(b: Decision, v: Decision) = !Compare.close(b.rate, v.rate, Tolerances.RATE) || b.duration != v.duration
    fun insreq(b: Decision, v: Decision) = !Compare.close(b.insulinReq, v.insulinReq, Tolerances.INSULIN_REQ)
    fun isf(b: Decision, v: Decision) = !Compare.close(b.variableSens, v.variableSens, Tolerances.VARIABLE_SENS)
    fun loop(b: Decision, v: Decision) = b.loop != v.loop

    /** e.g. "smb|tbr|insreq|isf|loop"; empty when nothing changed. */
    fun text(b: Decision, v: Decision): String = listOfNotNull(
        "smb".takeIf { smb(b, v) }, "tbr".takeIf { tbr(b, v) }, "insreq".takeIf { insreq(b, v) }, "isf".takeIf { isf(b, v) }, "loop".takeIf { loop(b, v) }
    ).joinToString("|")
}

/**
 * The summary metrics of one variant over a set of loops (summary.csv, daily.csv). Only loops in the window whose
 * control status is gated OK count (DESIGN 5.2, 6.3); [allGatedOkBaseSmb] is the baseline SMB total over every
 * gated-OK loop, shown next to the window totals in the report.
 */
class Metrics {

    var loopsTotal = 0L
    var loopsInWindow = 0L
    var loopsGatedOk = 0L
    var smbChanged = 0L
    var tbrChanged = 0L
    var insreqChanged = 0L
    var isfChanged = 0L
    var loopLevelChanged = 0L
    var baseSmb = 0.0
    var varSmb = 0.0
    var baseTbr = 0.0
    var varTbr = 0.0
    private var sumBaseVsens = 0.0
    private var sumVarVsens = 0.0
    private var nVsens = 0L
    private var sumBaseFinal = 0.0
    private var sumVarFinal = 0.0
    private var nFinal = 0L
    var allGatedOkBaseSmb = 0.0

    val dSmb: Double get() = varSmb - baseSmb
    val dSmbPct: Double? get() = if (baseSmb > 0.0) 100.0 * dSmb / baseSmb else null
    val dTbr: Double get() = varTbr - baseTbr
    val meanBaseVsens: Double? get() = if (nVsens > 0) sumBaseVsens / nVsens else null
    val meanVarVsens: Double? get() = if (nVsens > 0) sumVarVsens / nVsens else null
    val meanBaseFinal: Double? get() = if (nFinal > 0) sumBaseFinal / nFinal else null
    val meanVarFinal: Double? get() = if (nFinal > 0) sumVarFinal / nFinal else null

    /** Whether this loop enters the statistics of the variant. */
    fun counts(r: LoopRecord, v: VariantRun): Boolean = v.inWindow && r.status.gatedOk && r.replay != null && v.decision != null

    fun add(r: LoopRecord, v: VariantRun) {
        loopsTotal++
        val b = r.replay
        if (r.status.gatedOk && b != null) allGatedOkBaseSmb += b.smb
        if (!v.inWindow) return
        loopsInWindow++
        val d = v.decision
        if (!counts(r, v) || b == null || d == null) return
        loopsGatedOk++
        if (Changes.smb(b, d)) smbChanged++
        if (Changes.tbr(b, d)) tbrChanged++
        if (Changes.insreq(b, d)) insreqChanged++
        if (Changes.isf(b, d)) isfChanged++
        if (Changes.loop(b, d)) loopLevelChanged++
        baseSmb += b.smb
        varSmb += d.smb
        baseTbr += b.tbrNet30(r.currentBasal)
        varTbr += d.tbrNet30(r.currentBasal)
        val bv = b.variableSens
        val vv = d.variableSens
        if (bv != null && vv != null && bv.isFinite() && vv.isFinite()) {
            sumBaseVsens += bv; sumVarVsens += vv; nVsens++
        }
        val bf = b.final
        val vf = d.final
        if (bf != null && vf != null && bf.isFinite() && vf.isFinite()) {
            sumBaseFinal += bf; sumVarFinal += vf; nFinal++
        }
    }
}

/** One of the top loops by |delta SMB| of a variant. */
class TopLoop(val record: LoopRecord, val run: VariantRun) {

    val dSmb: Double get() = (run.decision?.smb ?: 0.0) - (record.replay?.smb ?: 0.0)
}

/** Everything the reports show of one variant. */
class VariantSummary(
    val variant: Variant,
    val total: Metrics,
    val days: Map<LocalDate, Metrics>,
    /** Sum of delta SMB per local hour of day (gated-OK loops in the window). */
    val dSmbByHour: DoubleArray,
    /** Final ISF factor histograms, [FINAL_BINS] bins from [FINAL_MIN] by [FINAL_STEP]; the ends collect the rest. */
    val finalBase: LongArray,
    val finalVar: LongArray,
    val top: List<TopLoop>,
    val warnings: List<Diagnostic>,
    /** Loops in the window whose what-if is approximate (LoopSettings.approxReasons). */
    val approxLoops: Long = 0L,
    /** The same loops per reason (a loop can have several). */
    val approxReasons: Map<String, Long> = emptyMap()
) {

    /** APPROX: the variant was approximate in at least one loop of its window (per loop since review F10). */
    val approx: Boolean get() = approxLoops > 0

    companion object {

        const val FINAL_MIN = 0.5
        const val FINAL_STEP = 0.1
        const val FINAL_BINS = 20
        const val TOP = 20

        fun bin(f: Double): Int = ((f - FINAL_MIN) / FINAL_STEP).toInt().coerceIn(0, FINAL_BINS - 1)

        /** [records] in timestamp order (sums depend on the order of the additions). */
        fun of(records: List<LoopRecord>, variants: List<Variant>, zone: ZoneId, warnings: Map<String, List<Diagnostic>>): List<VariantSummary> =
            variants.mapIndexed { i, v ->
                val total = Metrics()
                val days = TreeMap<LocalDate, Metrics>()
                val byHour = DoubleArray(24)
                val fb = LongArray(FINAL_BINS)
                val fv = LongArray(FINAL_BINS)
                val tops = ArrayList<TopLoop>()
                var approxLoops = 0L
                val approxReasons = LinkedHashMap<String, Long>()
                for (r in records) {
                    val run = r.variants.getOrNull(i) ?: continue
                    total.add(r, run)
                    if (run.inWindow && run.approx) {
                        approxLoops++
                        for (a in run.approxReasons) approxReasons[a] = (approxReasons[a] ?: 0L) + 1
                    }
                    val local = Instant.ofEpochMilli(r.timestamp).atZone(zone)
                    days.getOrPut(local.toLocalDate()) { Metrics() }.add(r, run)
                    if (!total.counts(r, run)) continue
                    val b = r.replay!!
                    val d = run.decision!!
                    byHour[local.hour] += d.smb - b.smb
                    b.final?.takeIf { it.isFinite() }?.let { fb[bin(it)]++ }
                    d.final?.takeIf { it.isFinite() }?.let { fv[bin(it)]++ }
                    if (d.smb != b.smb) tops += TopLoop(r, run)
                }
                val top = tops.sortedWith(compareBy<TopLoop>({ -kotlin.math.abs(it.dSmb) }, { it.record.timestamp })).take(TOP)
                VariantSummary(v, total, days, byHour, fb, fv, top, warnings[v.name] ?: emptyList(), approxLoops, approxReasons)
            }
    }
}
