package kusi.replay

import kotlin.math.abs

/** Two values count as equal when they are this close: both sides do the same double arithmetic. */
const val SAME = 1e-9

/** How one compared value of a scenario behaved over all replayed readings. */
class FieldStats(
    val field: String,
    val steps: Int,
    /** Readings where port and reference differ by more than [SAME]. */
    val differing: Int,
    val maxAbsDiff: Double,
    /** Minutes before the end of the series of the reading with the largest difference. */
    val maxAtMinute: Double,
    val portAtMax: Double,
    val refAtMax: Double,
    val portLast: Double,
    val refLast: Double
)

fun stats(field: Field, steps: List<Step>): FieldStats {
    var maxDiff = 0.0
    var maxIndex = 0
    var differing = 0
    steps.forEachIndexed { i, step ->
        val d = abs(field.of(step.port) - field.of(step.ref))
        if (d > SAME) differing++
        if (d > maxDiff) {
            maxDiff = d
            maxIndex = i
        }
    }
    val atMax = steps[maxIndex]
    val last = steps.last()
    return FieldStats(
        field = field.name,
        steps = steps.size,
        differing = differing,
        maxAbsDiff = maxDiff,
        maxAtMinute = (SeriesGenerator.END - atMax.time) / 60_000.0,
        portAtMax = field.of(atMax.port),
        refAtMax = field.of(atMax.ref),
        portLast = field.of(last.port),
        refLast = field.of(last.ref)
    )
}

fun FieldStats.row(scenario: String, cause: String): List<String> = listOf(
    scenario, field, "$differing / $steps", ReplayReport.num(maxAbsDiff), ReplayReport.num(maxAtMinute, 1),
    ReplayReport.num(portAtMax), ReplayReport.num(refAtMax), ReplayReport.num(portLast), ReplayReport.num(refLast), cause
)

val STATS_HEADER = listOf(
    "scenario", "value", "differing readings", "max abs diff", "at min before end", "port there", "3.2.1 there", "port last", "3.2.1 last", "cause"
)
