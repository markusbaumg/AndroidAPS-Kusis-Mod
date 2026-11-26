package kusi.replay

import kotlin.math.roundToLong
import kotlin.math.sin

/** One CGM reading of a generated series. */
data class Reading(val timestamp: Long, val value: Double)

/**
 * A generated series and the part of it that is replayed.
 *
 * [readings] are oldest first. The replay feeds the readings one by one, starting with the first reading
 * that is not older than [REPLAY_MIN] minutes before [SeriesGenerator.END], and looks at the glucose status
 * after each of them, the way the loop sees a growing history.
 */
class Scenario(val name: String, val description: String, val readings: List<Reading>) {

    val replayFrom: Long = SeriesGenerator.END - REPLAY_MIN * 60_000L - 30_000L

    companion object {

        const val REPLAY_MIN = 30
    }
}

/**
 * Deterministic CGM series, as a Libre 3 delivers them through Juggluco: whole mg/dL, one reading a minute,
 * a few seconds of jitter on the timestamps. No random numbers: the same call gives the same series on
 * every machine, so the golden values in the tests stay valid.
 *
 * A shape is a function of `ago`, the minutes before the end of the series ([END]).
 */
object SeriesGenerator {

    /** 2026-01-01T12:00:00Z. */
    const val END = 1_767_268_800_000L

    /** Minutes of history before [END]. More than every look-back of the glucose status (dura_ISF has none). */
    const val HISTORY_MIN = 240

    /** A fixed pseudo random number in -1.0..1.0 for [index], different for each [seed]. */
    fun noise(seed: Int, index: Int): Double {
        var x = (seed * 1_000_003L + index * 7_919L + 12_345L) and 0x7fffffffL
        repeat(3) { x = (x * 1_103_515_245L + 12_345L) and 0x7fffffffL }
        return (x % 2001L - 1000L) / 1000.0
    }

    /**
     * @param cadenceMin 1 or 5: a reading every minute, or only every fifth one (the same values)
     * @param jitterSec timestamps are moved by up to this many seconds, fixed per reading
     * @param missing readings that never arrived
     * @param duplicate readings that arrived a second time 8 seconds later, 1 mg/dL higher
     */
    fun build(
        cadenceMin: Int,
        jitterSec: Int,
        seed: Int,
        missing: (Int) -> Boolean = { false },
        duplicate: (Int) -> Boolean = { false },
        shape: (Int) -> Double
    ): List<Reading> {
        val out = ArrayList<Reading>()
        for (ago in HISTORY_MIN downTo 0) {
            if (ago % cadenceMin != 0 || missing(ago)) continue
            val jitter = (noise(seed + 77, ago) * jitterSec).roundToLong() * 1000L
            val timestamp = END - ago * 60_000L + jitter
            val value = shape(ago).roundToLong().toDouble()
            out.add(Reading(timestamp, value))
            if (duplicate(ago)) out.add(Reading(timestamp + 8_000L, value + 1.0))
        }
        return out
    }

    // ---- shapes ----

    /** 110 mg/dL all the time. */
    val flat: (Int) -> Double = { 110.0 }

    /** 110 mg/dL, then rising 1 mg/dL per minute for the last 60 minutes (170 at the end). */
    val steadyRise: (Int) -> Double = { ago -> if (ago >= 60) 110.0 else 110.0 + (60 - ago) * 1.0 }

    /** 200 mg/dL, then falling 1 mg/dL per minute for the last 60 minutes (140 at the end). */
    val steadyFall: (Int) -> Double = { ago -> if (ago >= 60) 200.0 else 200.0 - (60 - ago) * 1.0 }

    /** 100 mg/dL, then a meal: rising faster and faster for the last 45 minutes, 100 + 0.04 t^2 (181 at the end). */
    val mealRise: (Int) -> Double = { ago -> if (ago >= 45) 100.0 else 100.0 + 0.04 * (45 - ago) * (45 - ago) }

    /** A high plateau: 180 mg/dL with a slow wave of 3 mg/dL. */
    val plateauHigh: (Int) -> Double = { ago -> 180.0 + 3.0 * sin(ago / 20.0) }

    /** A noisy sensor: 140 mg/dL drifting up 0.1 mg/dL per minute, with up to 6 mg/dL of noise on every reading. */
    val noisy: (Int) -> Double = { ago -> 140.0 + (HISTORY_MIN - ago) * 0.1 + 6.0 * noise(4711, ago) }

    // ---- scenarios ----

    private fun scenario(name: String, description: String, cadenceMin: Int, readings: List<Reading>) =
        Scenario("$name-${cadenceMin}min", description, readings)

    /** Every shape at 1 minute cadence, with the gap and duplicate cases, and the same shapes at 5 minute cadence. */
    fun all(): List<Scenario> {
        val out = ArrayList<Scenario>()
        for (cadence in listOf(1, 5)) {
            out += scenario("flat", "110 mg/dL flat", cadence, build(cadence, 4, 1, shape = flat))
            out += scenario("steady-rise", "+1 mg/dL/min for 60 min, 110 to 170", cadence, build(cadence, 4, 2, shape = steadyRise))
            out += scenario("steady-fall", "-1 mg/dL/min for 60 min, 200 to 140", cadence, build(cadence, 4, 3, shape = steadyFall))
            out += scenario("meal-rise", "accelerating rise for 45 min, 100 to 181", cadence, build(cadence, 4, 4, shape = mealRise))
            out += scenario("plateau-high", "180 mg/dL with a slow 3 mg/dL wave", cadence, build(cadence, 4, 5, shape = plateauHigh))
            out += scenario("noisy", "140 mg/dL drifting up, 6 mg/dL noise", cadence, build(cadence, 4, 6, shape = noisy))
        }
        out += scenario("steady-rise-exact", "steady rise, timestamps exactly 60 s apart", 1, build(1, 0, 7, shape = steadyRise))
        out += scenario("meal-rise-gap6", "meal rise, no readings between 18 and 12 minutes before the end", 1, build(1, 4, 8, missing = { it in 13..17 }, shape = mealRise))
        out += scenario("meal-rise-gap12", "meal rise, no readings between 24 and 12 minutes before the end", 1, build(1, 4, 9, missing = { it in 13..23 }, shape = mealRise))
        out += scenario("plateau-high-gap12", "high plateau, no readings between 24 and 12 minutes before the end", 1, build(1, 4, 10, missing = { it in 13..23 }, shape = plateauHigh))
        out += scenario("meal-rise-duplicates", "meal rise, every 7th reading arrives twice 8 s apart", 1, build(1, 4, 11, duplicate = { it % 7 == 3 }, shape = mealRise))
        return out
    }
}
