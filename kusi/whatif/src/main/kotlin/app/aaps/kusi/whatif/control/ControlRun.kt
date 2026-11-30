package app.aaps.kusi.whatif.control

import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.InputFlag
import app.aaps.kusi.whatif.input.LoopInputSource
import app.aaps.kusi.whatif.input.SourceItem
import app.aaps.kusi.whatif.input.TimeRange
import java.util.Locale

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

/** Agreement of one build era (DESIGN 6.4, without the race classifier of part 2). */
class EraSummary(val era: EraKind) {

    var rows = 0L
    var ok = 0L
    var differ = 0L
    var skipped = 0L
    var engineErrors = 0L
    /** Rows that needed the 3.4 legacy patch, and those whose half basal exercise target it changed (DESIGN 3.2). */
    var legacyPatched = 0L
    var halfBasalPatched = 0L
    val skipReasons = LinkedHashMap<String, Long>()
    val columns = LinkedHashMap<Column, Tally>()

    /** Gated columns of this era: the pre-step ones for CROSS_VERSION. */
    fun gated(): Map<Column, Tally> = columns.filterKeys { it.gated && (era != EraKind.CROSS_VERSION || it.preStep) }

    /**
     * PASS: no engine error, every gated column >= 99.5 %, skipped <= 0.1 %. Rows that differ are not split into
     * RACE and ENGINE yet (control gate, part 2), so a difference only counts through its column.
     */
    val pass: Boolean
        get() = engineErrors == 0L && rows > skipped && gated().values.all { it.percent >= Tolerances.COLUMN_PASS_PERCENT } &&
            skipped * 1000 <= rows

    fun format(): String = buildString {
        append(String.format(Locale.ROOT, "control: %s %,d rows: %s (OK %,d, differ %,d, skipped %,d, engine errors %,d)\n", era, rows, if (pass) "PASS" else "FAIL", ok, differ, skipped, engineErrors))
        for ((c, t) in columns) {
            val gatedHere = c.gated && (era != EraKind.CROSS_VERSION || c.preStep)
            append(String.format(Locale.ROOT, "  %-22s %8.3f %%  (%,d / %,d)%s\n", c.label, t.percent, t.equal, t.total, if (gatedHere) "" else "  info"))
        }
        if (legacyPatched > 0) append(String.format(Locale.ROOT, "  3.4 legacy patch: %,d rows (runningDynamicIsf injected), half_basal_exercise_target converted in %,d\n", legacyPatched, halfBasalPatched))
        if (skipReasons.isNotEmpty()) append("  skipped: ").append(skipReasons.entries.joinToString { "${it.key} ${it.value}" }).append('\n')
    }
}

/**
 * Replays every loop of a source with route A and compares it with the phone (control without variants).
 * Only aggregates are kept: counts per era and column; no loop value leaves this class.
 */
class ControlRun(private val engine: WhatIfEngine = WhatIfEngine()) {

    val eras = LinkedHashMap<EraKind, EraSummary>()

    /** [onRow] sees each compared row (tests, part-2 CSV); it must not print personal values. */
    fun run(source: LoopInputSource, range: TimeRange, limit: Long = Long.MAX_VALUE, onRow: (ControlRow) -> Unit = {}) {
        var n = 0L
        source.forEach(range) { item ->
            if (n >= limit) return@forEach
            n++
            val s = eras.getOrPut(item.build.kind) { EraSummary(item.build.kind) }
            s.rows++
            when (item) {
                is SourceItem.Failed -> skip(s, "DECODE")
                is SourceItem.Loop   -> {
                    val input = item.input
                    if (input.legacy) s.legacyPatched++
                    if (input.deviations.any { it.startsWith("half_basal_exercise_target") }) s.halfBasalPatched++
                    val flag = input.flags.firstOrNull { it == InputFlag.TZ_MISMATCH || it == InputFlag.NON_FINITE_INPUT || it == InputFlag.CONFLICT }
                    if (flag != null) {
                        skip(s, flag.name)
                        return@forEach
                    }
                    val result = try {
                        engine.run(input)
                    } catch (e: Exception) {
                        s.engineErrors++
                        if (s.engineErrors <= 3) System.err.println("engine error (${e::class.simpleName}): ${e.message?.take(200)}")
                        return@forEach
                    }
                    val row = Compare.row(input, result)
                    for ((c, ok) in row.columns) s.columns.getOrPut(c) { Tally() }.add(ok)
                    if (row.gatedOk) s.ok++ else s.differ++
                    onRow(row)
                }
            }
        }
    }

    private fun skip(s: EraSummary, reason: String) {
        s.skipped++
        s.skipReasons[reason] = (s.skipReasons[reason] ?: 0L) + 1
    }

    val pass: Boolean get() = eras.values.isNotEmpty() && eras.values.all { it.pass }
}
