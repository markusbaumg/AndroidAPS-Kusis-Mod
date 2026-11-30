package app.aaps.kusi.whatif.control

import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.report.LoopRecord
import java.util.EnumMap
import java.util.Locale

/**
 * The status of one row (DESIGN 6.3). Every row gets exactly one.
 *
 * For CROSS_VERSION rows (the 3.4 fork) only the pre-step columns are gated: a row whose pre-step agrees is
 * NOT_COMPARABLE (its decision columns cannot be compared with 4.0 code), and it counts as gated OK.
 */
enum class RowStatus(val text: String) {
    OK("all gated columns equal"),
    NOT_COMPARABLE("3.4 row: pre-step equal, decision columns not comparable"),
    RACE_GS("pre-step differs; race evidence, and a replay with the next glucose status reproduces the phone"),
    RACE_TT("pre-step differs; race evidence, and a replay with another temp target state reproduces the phone"),
    ENGINE("differs with no confirmed race: a real failure"),
    SKIPPED("not compared: decode error, non-finite input, time zone mismatch or conflicting exports");

    /** Enters the variant statistics (DESIGN 6.3). */
    val gatedOk: Boolean get() = this == OK || this == NOT_COMPARABLE
    val race: Boolean get() = this == RACE_GS || this == RACE_TT
}

enum class Verdict { PASS, WARN, FAIL }

/** Equal / compared counts of one column. */
class Tally {

    var equal = 0L
    var total = 0L

    fun add(ok: Boolean) {
        total++
        if (ok) equal++
    }

    val percent: Double get() = if (total == 0L) 100.0 else 100.0 * equal / total
}

/** The gate of one build era (DESIGN 6.4). */
class EraGate(val era: EraKind) {

    var rows = 0L
    val statuses: MutableMap<RowStatus, Long> = EnumMap(RowStatus::class.java)
    /** Agreement per column over every compared row (shown). */
    val columns: MutableMap<Column, Tally> = EnumMap(Column::class.java)
    /** The same without the RACE rows, which have their own limit (used by the verdict). */
    val verdictColumns: MutableMap<Column, Tally> = EnumMap(Column::class.java)
    var legacyPatched = 0L
    var halfBasalPatched = 0L
    /** 3.4 rows whose pre-step passed although a printed factor differs (info column, not gated: 3.4 code may print it differently). */
    var printedFactorsOnly = 0L
    /** Rows where the engine threw (status ENGINE). */
    var engineErrors = 0L
    val skipReasons = LinkedHashMap<String, Long>()

    fun count(s: RowStatus): Long = statuses[s] ?: 0L
    val skipped: Long get() = count(RowStatus.SKIPPED)
    val engine: Long get() = count(RowStatus.ENGINE)
    val race: Long get() = count(RowStatus.RACE_GS) + count(RowStatus.RACE_TT)
    val gatedOk: Long get() = count(RowStatus.OK) + count(RowStatus.NOT_COMPARABLE)
    val crossVersion: Boolean get() = era == EraKind.CROSS_VERSION

    fun add(r: LoopRecord) {
        rows++
        statuses[r.status] = count(r.status) + 1
        if ("LEGACY_PATCHED" in r.flags) legacyPatched++
        if ("HALF_BASAL_PATCHED" in r.flags) halfBasalPatched++
        if (r.status.gatedOk && r.columns[Column.PRINTED_FACTORS] == false) printedFactorsOnly++
        if (r.status == RowStatus.ENGINE && r.firstDiff == ENGINE_EXCEPTION) engineErrors++
        if (r.status == RowStatus.SKIPPED) r.flags.firstOrNull { it in SKIP_FLAGS }?.let { skipReasons[it] = (skipReasons[it] ?: 0L) + 1 }
        for ((c, ok) in r.columns) {
            columns.getOrPut(c) { Tally() }.add(ok)
            if (!r.status.race) verdictColumns.getOrPut(c) { Tally() }.add(ok)
        }
    }

    /** Whether a column decides this era's verdict: all gated ones, the pre-step ones for CROSS_VERSION. */
    fun isGated(c: Column): Boolean = c.gated && (!crossVersion || c.preStep)

    fun gated(): Map<Column, Tally> = columns.filterKeys { isGated(it) }

    /**
     * PASS: ENGINE = 0, every gated column >= 99.5 %, RACE <= 0.5 % of rows, SKIPPED <= 0.1 %.
     * WARN: the same, but 0 < ENGINE <= 0.1 % or RACE in 0.5..1 %. FAIL: anything worse, or no gateable row.
     * The column agreement of the verdict leaves the RACE rows out: they have their own limit, and counting
     * them twice would turn every RACE share above 0.5 % into a FAIL, so the WARN band could never apply.
     */
    val verdict: Verdict
        get() {
            val gateable = rows - skipped
            if (gateable <= 0L || gated().isEmpty()) return Verdict.FAIL
            val columnsOk = verdictColumns.filterKeys { isGated(it) }.values.all { it.percent >= Tolerances.COLUMN_PASS_PERCENT }
            val skipOk = skipped * 1000 <= rows
            if (!columnsOk || !skipOk) return Verdict.FAIL
            if (engine == 0L && race * 1000 <= rows * 5) return Verdict.PASS
            if (engine * 1000 <= rows && race * 100 <= rows) return Verdict.WARN
            return Verdict.FAIL
        }

    val pass: Boolean get() = verdict != Verdict.FAIL

    fun headline(): String = buildString {
        val f = { n: Long -> String.format(Locale.ROOT, "%,d", n) }
        append("control: ").append(era).append(' ').append(f(rows)).append(" rows")
        if (crossVersion) append(", pre-step gate")
        append(": ").append(verdict).append(" (")
        if (crossVersion) append("pre-step OK ").append(f(count(RowStatus.NOT_COMPARABLE))).append(" [decisions NOT_COMPARABLE]")
        else append("OK ").append(f(count(RowStatus.OK)))
        append(", RACE_GS ").append(f(count(RowStatus.RACE_GS))).append(", RACE_TT ").append(f(count(RowStatus.RACE_TT)))
        append(", ENGINE ").append(f(engine)).append(", SKIPPED ").append(f(skipped)).append(')')
    }

    fun format(): String = buildString {
        append(headline()).append('\n')
        if (era == EraKind.UNKNOWN_BUILD) append("  banner: rows from a phone build not verified yet; run :kusi:whatif:checkDosingEquivalence and add it to dosing-equivalent-builds.txt\n")
        for ((c, t) in columns) {
            append(String.format(Locale.ROOT, "  %-22s %8.3f %%  (%,d / %,d)%s\n", c.label, t.percent, t.equal, t.total, if (isGated(c)) "" else if (crossVersion && c.gated) "  NOT_COMPARABLE" else "  info"))
        }
        if (race > 0) append(String.format(Locale.ROOT, "  agreement counts every row; the verdict leaves the %,d RACE rows out (own limit 0.5 %%)\n", race))
        if (legacyPatched > 0) append(String.format(Locale.ROOT, "  3.4 legacy patch: %,d rows (runningDynamicIsf injected), half_basal_exercise_target converted in %,d\n", legacyPatched, halfBasalPatched))
        if (printedFactorsOnly > 0) append(String.format(Locale.ROOT, "  %s: %,d pre-step OK rows differ only there (info, not gated)\n", Column.PRINTED_FACTORS.label, printedFactorsOnly))
        if (engineErrors > 0) append(String.format(Locale.ROOT, "  engine exceptions: %,d (status ENGINE)\n", engineErrors))
        if (skipReasons.isNotEmpty()) append("  skipped: ").append(skipReasons.entries.joinToString { "${it.key} ${it.value}" }).append('\n')
    }

    companion object {

        const val ENGINE_EXCEPTION = "exception"
        val SKIP_FLAGS = listOf("DECODE", "TZ_MISMATCH", "NON_FINITE_INPUT", "CONFLICT")
    }
}

/** The gate over all eras of a run. The overall verdict is the worst era verdict. */
class GateSummary {

    val eras: MutableMap<EraKind, EraGate> = EnumMap(EraKind::class.java)

    fun add(r: LoopRecord) {
        eras.getOrPut(r.era.kind) { EraGate(r.era.kind) }.add(r)
    }

    val rows: Long get() = eras.values.sumOf { it.rows }

    val verdict: Verdict get() = if (eras.isEmpty()) Verdict.FAIL else eras.values.maxOf { it.verdict }

    fun format(): String = eras.values.joinToString("") { it.format() }

    companion object {

        fun of(records: List<LoopRecord>): GateSummary = GateSummary().also { g -> records.forEach { g.add(it) } }
    }
}
