package kusi.replay

import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Golden comparison of the dosing inputs: the same Libre 3 readings through the port and through the
 * AutoISF 3.2.1 reference copies, reading by reading (see [ReplayBase]).
 *
 * Every value of every scenario is either equal on both sides (within [SAME]) or listed in [KNOWN] with
 * the difference that was measured and its cause. A new difference, a vanished one or a changed size
 * fails the test. The numbers go to `build/replay-results/glucose-status.md` and REPLAY_RESULTS.md.
 */
class GlucoseStatusReplayTest : ReplayBase() {

    /** A measured difference of one value in one scenario. */
    class Known(val field: String, val differing: Int, val maxAbsDiff: Double, val portLast: Double, val refLast: Double, val cause: String)

    companion object {

        const val DURA_BAND = "dura on raw 1 min readings (port) vs 5 min buckets (3.2.1): the 5 % band average moves with every reading, so the port's plateau runs longer"
        const val DURA_GRID = "dura on raw 1 min readings (port) vs 5 min buckets (3.2.1): 3.2.1 ends at the oldest whole bucket, minutes in steps of 5"
        const val DURA_NOISE = "dura on raw 1 min readings (port) vs 5 min buckets (3.2.1): 5x more readings, one noisy reading outside the 5 % band ends the port's plateau earlier"
        const val DURA_GAP = "dura gap rule (> 13 min): the port measures the 12 min hole between real readings and goes on, 3.2.1 skips 2 gap-filled buckets (15 min) and stops"
        const val DURA_FOLLOWS = "follows from duraISFminutes / duraISFaverage"
        const val FIT_SWITCH = "raw-fit switch after the gap: 3.2.1 fits raw readings only when the 3 newest span < 3 min, the port when they span < 8 min; for the 2 readings after the gap 3.2.1 fits the buckets, the port the raw readings"
        const val FIT_FOLLOWS = "follows from the parabola"

        /** Measured on the generated series (see [SeriesGenerator.all]) with [AutoIsfSettings] defaults. */
        val KNOWN: Map<String, List<Known>> = mapOf(
            "flat-1min" to listOf(
                Known("duraISFminutes", 30, 5.0, 240.0, 235.0, DURA_GRID),
                Known("dura_ISF", 30, 0.004166666666666652, 1.2, 1.1958333333333333, DURA_FOLLOWS),
                Known("variable_sens", 26, 0.2, 41.7, 41.8, DURA_FOLLOWS),
            ),
            "steady-rise-1min" to listOf(
                Known("duraISFminutes", 31, 8.0, 15.0, 10.0, DURA_BAND),
                Known("duraISFaverage", 31, 4.0, 162.5, 165.0, DURA_BAND),
                Known("dura_ISF", 31, 0.049291666666666734, 1.078125, 1.0541666666666667, DURA_FOLLOWS),
            ),
            "steady-fall-1min" to listOf(
                Known("duraISFminutes", 31, 9.0, 13.0, 5.0, DURA_BAND),
                Known("duraISFaverage", 31, 4.5, 146.5, 142.5, DURA_BAND),
                Known("dura_ISF", 31, 0.06299999999999994, 1.050375, 1.0, DURA_FOLLOWS),
            ),
            "meal-rise-1min" to listOf(
                Known("duraISFminutes", 31, 212.0, 4.0, 0.0, DURA_BAND),
                Known("duraISFaverage", 31, 11.66197183098592, 174.0, 181.0, DURA_BAND),
                Known("dura_ISF", 3, 0.006263888888888847, 1.0, 1.0, DURA_FOLLOWS),
            ),
            "plateau-high-1min" to listOf(
                Known("duraISFminutes", 24, 4.0, 240.0, 240.0, DURA_GRID),
                Known("duraISFaverage", 31, 0.08454683764398396, 180.0331950207469, 179.9795918367347, DURA_GRID),
                Known("dura_ISF", 31, 0.02569861111111038, 2.600663900414938, 2.599591836734694, DURA_FOLLOWS),
            ),
            "noisy-1min" to listOf(
                Known("duraISFminutes", 31, 90.0, 40.0, 80.0, DURA_NOISE),
                Known("duraISFaverage", 31, 8.285714285714278, 162.1219512195122, 160.0, DURA_NOISE),
                Known("dura_ISF", 31, 0.444078947368421, 1.2070731707317073, 1.4, DURA_FOLLOWS),
                Known("variable_sens", 31, 8.4, 41.4, 35.7, DURA_FOLLOWS),
            ),
            "steady-rise-exact-1min" to listOf(
                Known("duraISFminutes", 31, 8.0, 15.0, 10.0, DURA_BAND),
                Known("duraISFaverage", 31, 4.0, 162.5, 165.0, DURA_BAND),
                Known("dura_ISF", 31, 0.049291666666666734, 1.078125, 1.0541666666666667, DURA_FOLLOWS),
            ),
            "meal-rise-gap6-1min" to listOf(
                Known("parabolaMinutes", 2, 2.916666666666668, 46.06666666666667, 46.06666666666667, FIT_SWITCH),
                Known("a0", 2, 0.1457791064370042, 181.17068216711627, 181.17068216711627, FIT_SWITCH),
                Known("a1", 2, 0.1083298187170989, 18.00012122877093, 18.00012122877093, FIT_SWITCH),
                Known("a2", 2, 0.019115007041561993, 0.997438005667661, 0.997438005667661, FIT_SWITCH),
                Known("bgAcceleration", 2, 0.038230014083123987, 1.994876011335322, 1.994876011335322, FIT_SWITCH),
                Known("corrSqu", 2, 2.1000906268064945E-4, 0.9999074969022566, 0.9999074969022566, FIT_SWITCH),
                Known("duraISFminutes", 25, 212.0, 4.0, 0.0, DURA_BAND),
                Known("duraISFaverage", 25, 11.66197183098592, 174.0, 181.0, DURA_BAND),
                Known("acce_ISF", 2, 0.004131734582123681, 1.1993030689228696, 1.1993030689228696, FIT_FOLLOWS),
                Known("dura_ISF", 3, 0.006263888888888847, 1.0, 1.0, DURA_FOLLOWS),
            ),
            "meal-rise-gap12-1min" to listOf(
                Known("duraISFminutes", 18, 212.0, 4.0, 0.0, DURA_BAND),
                Known("duraISFaverage", 18, 11.66197183098592, 174.0, 181.0, DURA_BAND),
                Known("dura_ISF", 3, 0.006263888888888847, 1.0, 1.0, DURA_FOLLOWS),
            ),
            "plateau-high-gap12-1min" to listOf(
                Known("duraISFminutes", 16, 232.0, 240.0, 10.0, DURA_GAP),
                Known("duraISFaverage", 18, 1.5941704035874409, 179.9217391304348, 180.66666666666666, DURA_GAP),
                Known("dura_ISF", 18, 1.5784339207048461, 2.5984347826086958, 1.0672222222222223, DURA_FOLLOWS),
                Known("variable_sens", 11, 17.0, 25.0, 42.0, DURA_FOLLOWS),
            ),
            "meal-rise-duplicates-1min" to listOf(
                Known("duraISFminutes", 35, 212.0, 4.0, 0.0, DURA_BAND),
                Known("duraISFaverage", 35, 11.539094650205755, 173.66666666666666, 181.0, DURA_BAND),
                Known("dura_ISF", 3, 0.008142661179698418, 1.0, 1.0, DURA_FOLLOWS),
            ),
        )

        private fun close(actual: Double, expected: Double) = abs(actual - expected) <= 1e-6 * max(1.0, abs(expected))
    }

    @Test
    fun `port and 3_2_1 agree on every value except the measured differences`() {
        val rows = ArrayList<List<String>>()
        val equal = ArrayList<List<String>>()
        val problems = ArrayList<String>()
        val scenarios = SeriesGenerator.all()
        for (scenario in scenarios) {
            setUpHarness()
            val steps = replay(scenario)
            ReplayReport.writeSteps(scenario.name, steps, ALL_FIELDS)
            val known = KNOWN[scenario.name].orEmpty().associateBy { it.field }
            val equalFields = ArrayList<String>()
            for (field in ALL_FIELDS) {
                val s = stats(field, steps)
                val k = known[field.name]
                if (k == null) {
                    if (s.differing != 0) problems += "${scenario.name} ${field.name}: new difference, ${s.differing} readings, max ${s.maxAbsDiff} at ${s.maxAtMinute} min, port ${s.portAtMax} ref ${s.refAtMax}"
                    else equalFields += field.name
                } else {
                    rows += s.row(scenario.name, k.cause)
                    if (s.differing != k.differing || !close(s.maxAbsDiff, k.maxAbsDiff) || !close(s.portLast, k.portLast) || !close(s.refLast, k.refLast))
                        problems += "${scenario.name} ${field.name}: expected ${k.differing} / ${k.maxAbsDiff} / ${k.portLast} / ${k.refLast}, " +
                            "measured ${s.differing} / ${s.maxAbsDiff} / ${s.portLast} / ${s.refLast}"
                }
            }
            equal += listOf(scenario.name, scenario.description, steps.size.toString(), if (equalFields.size == ALL_FIELDS.size) "all ${ALL_FIELDS.size}" else equalFields.joinToString(", "))
        }
        ReplayReport.write(
            "glucose-status-differences", "Glucose status and AutoISF factors: measured differences, port minus 3.2.1", STATS_HEADER, rows,
            "Libre 3, no smoothing, AutoISF example settings (not the owner's). One loop run per reading over the last 30 minutes of each series."
        )
        ReplayReport.write("glucose-status-equal", "Glucose status and AutoISF factors: values equal on both sides (|diff| <= 1e-9)", listOf("scenario", "series", "readings", "equal values"), equal)
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
        for (name in KNOWN.keys) assertTrue(scenarios.any { it.name == name }, "scenario $name of KNOWN is not generated any more")
    }

    /** At 5 minute cadence both sides take the 5 minute path for everything: no difference at all. */
    @Test
    fun `five minute series are equal on every value`() {
        for (scenario in SeriesGenerator.all().filter { it.name.endsWith("-5min") }) {
            setUpHarness()
            val steps = replay(scenario)
            for (field in ALL_FIELDS) assertEquals(0, stats(field, steps).differing, "${scenario.name} ${field.name}")
        }
    }

    /** Glucose and the three deltas never differ: both run the same DeltaCalculator on buckets started at the newest reading. */
    @Test
    fun `glucose and deltas are equal in every scenario`() {
        for (scenario in SeriesGenerator.all()) {
            setUpHarness()
            val steps = replay(scenario)
            for (field in GLUCOSE_FIELDS) assertEquals(0, stats(field, steps).differing, "${scenario.name} ${field.name}")
        }
    }
}
