package app.aaps.plugins.smoothing.kusi

import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.keys.interfaces.DoubleNonPreferenceKey
import app.aaps.core.keys.interfaces.IntNonPreferenceKey
import app.aaps.core.keys.interfaces.LongNonPreferenceKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.plugins.smoothing.UnscentedKalmanFilterPlugin
import app.aaps.plugins.smoothing.keys.UkfDoubleNonKey
import app.aaps.plugins.smoothing.keys.UkfLongNonKey
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Kusi: the UKF writes its learned state every 50 new readings instead of after every pass, and what
 * that does to the smoothed values after a restart (DOSING_REVIEW_R2.md section 2). Port of the 3.4
 * UkfSaveThrottleTest, plus tests through the plugin.
 */
internal class UkfSaveThrottleTest {

    // ---------------------------------------------------------------- the rule (as on 3.4)

    @Test
    fun `saves on every reading at the start of a session`() {
        for (count in 0L..UkfSaveThrottle.SAVE_ALWAYS_BELOW_SESSION_COUNT)
            assertThat(UkfSaveThrottle.shouldSave(1, count)).isTrue()
    }

    @Test
    fun `in a running session saves only every 50 readings`() {
        val session = 1000L
        for (since in 1 until UkfSaveThrottle.SAVE_EVERY_MEASUREMENTS)
            assertThat(UkfSaveThrottle.shouldSave(since, session)).isFalse()
        assertThat(UkfSaveThrottle.shouldSave(UkfSaveThrottle.SAVE_EVERY_MEASUREMENTS, session)).isTrue()
        assertThat(UkfSaveThrottle.shouldSave(UkfSaveThrottle.SAVE_EVERY_MEASUREMENTS + 7, session)).isTrue()
    }

    @Test
    fun `the counter adds the readings of each pass and starts again after a save`() {
        val sut = UkfSaveThrottle()
        assertThat(sut.unsaved).isFalse()
        repeat(49) { assertThat(sut.afterPass(1, 1000L)).isFalse() }
        assertThat(sut.unsaved).isTrue()
        assertThat(sut.afterPass(1, 1000L)).isTrue()
        sut.saved()
        assertThat(sut.sinceSave).isEqualTo(0)
        assertThat(sut.unsaved).isFalse()
        // a pass with many new readings (after a gap) saves at once
        assertThat(sut.afterPass(60, 1000L)).isTrue()
    }

    // ---------------------------------------------------------------- through the plugin

    /** The five UKF keys in memory, and how often the learned R was written. */
    private class Store {

        val longs = mutableMapOf<String, Long>()
        val doubles = mutableMapOf<String, Double>()
        val ints = mutableMapOf<String, Int>()
        var learnedRWrites = 0

        fun copy() = Store().also {
            it.longs += longs
            it.doubles += doubles
            it.ints += ints
        }

        val preferences: Preferences = mock {
            on { get(any<LongNonPreferenceKey>()) } doAnswer { val k = it.getArgument<LongNonPreferenceKey>(0); longs[k.key] ?: k.defaultValue }
            on { get(any<DoubleNonPreferenceKey>()) } doAnswer { val k = it.getArgument<DoubleNonPreferenceKey>(0); doubles[k.key] ?: k.defaultValue }
            on { get(any<IntNonPreferenceKey>()) } doAnswer { val k = it.getArgument<IntNonPreferenceKey>(0); ints[k.key] ?: k.defaultValue }
            on { put(any<LongNonPreferenceKey>(), any<Long>()) } doAnswer { longs[it.getArgument<LongNonPreferenceKey>(0).key] = it.getArgument(1); Unit }
            on { put(any<DoubleNonPreferenceKey>(), any<Double>()) } doAnswer {
                val k = it.getArgument<DoubleNonPreferenceKey>(0)
                doubles[k.key] = it.getArgument(1)
                if (k.key == UkfDoubleNonKey.LearnedR.key) learnedRWrites++
                Unit
            }
            on { put(any<IntNonPreferenceKey>(), any<Int>()) } doAnswer { ints[it.getArgument<IntNonPreferenceKey>(0).key] = it.getArgument(1); Unit }
        }
    }

    private fun plugin(store: Store) =
        UnscentedKalmanFilterPlugin(mock<AAPSLogger>(), mock<ResourceHelper>(), store.preferences, mock<PersistenceLayer>(), mock())

    /**
     * How the calculation hands readings to the smoother: the 5-minute grid for most sources, the
     * one-minute readings themselves for the sources in `RAW_OBSERVATION_SOURCES` (Libre 3 through
     * Juggluco among them). Both with a 24 h window; the calculation hands 34 h, so a shorter window is
     * the harder case here.
     */
    private class Cadence(val stepMin: Int, val windowSize: Int, val name: String) {

        val stepMs get() = stepMin * 60_000L

        /** Readings in one hour, the part of the data the glucose status is computed from. */
        val hour get() = 60 / stepMin
    }

    private val grid5 = Cadence(5, 288, "5-min grid")
    private val oneMinute = Cadence(1, 1440, "1-min readings")
    private val windowSize = grid5.windowSize
    private val oldest = 1_764_000_000_000L

    /**
     * A day of BG plus [extra] readings, oldest first: a slow wave, meals, a deterministic noise of
     * about 8 mg/dL (sd) on every reading and a sensor spike every 485 min, so that the learned R has
     * something to learn.
     */
    private fun readings(extra: Int, cadence: Cadence = grid5): List<Pair<Long, Double>> {
        var seed = 12345L
        fun uniform(): Double {
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            return ((seed ushr 11).toDouble() / (1L shl 53).toDouble()).coerceIn(1e-12, 1.0)
        }

        fun gaussian(): Double = sqrt(-2.0 * ln(uniform())) * cos(2.0 * PI * uniform())
        return (0 until cadence.windowSize + extra).map { i ->
            val minute = i * cadence.stepMin
            val t = minute / 60.0 // hours
            val meal = listOf(7.0, 12.5, 19.0).sumOf { m -> if (t > m) 70.0 * (t - m) * kotlin.math.exp(-(t - m) / 1.2) else 0.0 }
            val spike = if (minute % 485 == 205) 45.0 else 0.0
            val value = 115.0 + 25.0 * sin(2.0 * PI * t / 9.0) + meal + 8.0 * gaussian() + spike
            (oldest + i * cadence.stepMs) to max(value, 40.0)
        }
    }

    /** The pass after [k] new readings: the newest 24 h, newest first, as the calculation hands it over. */
    private fun window(all: List<Pair<Long, Double>>, k: Int, cadence: Cadence = grid5): MutableList<InMemoryGlucoseValue> =
        all.subList(k, k + cadence.windowSize).reversed().map { InMemoryGlucoseValue(timestamp = it.first, value = it.second) }.toMutableList()

    @Test
    fun `a pass with one new reading writes the learned state every 50 readings, not every time`() {
        val all = readings(extra = 120)
        val store = Store()
        val sut = plugin(store)

        // first pass: the first-start reset writes once, the pass (288 new readings) writes once
        sut.smooth(window(all, 0))
        assertThat(store.learnedRWrites).isEqualTo(2)

        // 120 passes with one new reading each; stock 4.x: 120 more writes
        for (k in 1..120) sut.smooth(window(all, k))
        assertThat(store.learnedRWrites).isEqualTo(2 + 120 / UkfSaveThrottle.SAVE_EVERY_MEASUREMENTS)
        assertThat(store.longs[UkfLongNonKey.LastProcessedTimestamp.key]).isEqualTo(all[100 + windowSize - 1].first)
    }

    @Test
    fun `a pass without a new reading writes nothing, and stopping writes what is unsaved`() {
        val all = readings(extra = 10)
        val store = Store()
        val sut = plugin(store)
        sut.smooth(window(all, 0))
        val writes = store.learnedRWrites

        sut.smooth(window(all, 0)) // same readings again
        sut.smoothWithoutLearning(window(all, 0))
        assertThat(store.learnedRWrites).isEqualTo(writes)

        sut.smooth(window(all, 1))
        assertThat(store.learnedRWrites).isEqualTo(writes) // 1 of 50
        runBlocking { sut.onStop() }
        assertThat(store.learnedRWrites).isEqualTo(writes + 1)
        assertThat(store.longs[UkfLongNonKey.LastProcessedTimestamp.key]).isEqualTo(all[1 + windowSize - 1].first)

        runBlocking { sut.onStop() } // nothing new
        assertThat(store.learnedRWrites).isEqualTo(writes + 1)
    }

    @Test
    fun `while the process runs the smoothed values do not depend on the writes`() {
        val all = readings(extra = 60)
        val throttled = plugin(Store())
        // a second plugin that is stopped (and so writes) after every pass, like stock 4.x
        val everyPass = plugin(Store())
        for (k in 0..60) {
            val a = throttled.smooth(window(all, k)).map { it.smoothed }
            val b = everyPass.smooth(window(all, k)).map { it.smoothed }
            runBlocking { everyPass.onStop() }
            assertThat(a).isEqualTo(b)
        }
    }

    /**
     * [readings] with a sensor gap of 90 min (over the 60 min at which the filter starts a new segment)
     * placed so that the window of the pass at k = 100 has [newestSegment] readings after the gap. The
     * newest segment is filtered first and starts from the learned R, so a short one is where a stale R
     * matters most.
     */
    private fun readingsWithGap(newestSegment: Int, cadence: Cadence): List<Pair<Long, Double>> {
        val gap = 90 / cadence.stepMin
        val all = readings(extra = 120 + gap, cadence)
        val newestIndex = 100 + cadence.windowSize - 1
        val firstRemoved = newestIndex - newestSegment + 1
        return all.subList(0, firstRemoved) + all.subList(firstRemoved + gap, all.size)
    }

    /** Largest change of a smoothed value, and of a 5-minute delta, among the newest readings. */
    private class Change(val value: Double, val delta: Double) {

        override fun toString() = "%.4f (delta %.4f)".format(value, delta)
    }

    private class RestoreEffect(val rAtSave: Double, val rNow: Double, val throttle: Change, val restart: Change, val extremes: Map<Double, Change>)

    /**
     * The worst case of the throttle: the process ends one reading before the next write, so the next
     * process starts from the state of 49 readings ago (stock 4.x: of the last reading). Measured on the
     * newest [newest] readings of the first pass after the restart, which are what the loop's glucose
     * status (BG, delta, short and long average delta) is made of. Also: the stock restart itself (the
     * innovation history is not stored, with or without the throttle), and a restore with R forced to the
     * smallest and largest value the filter allows and to its first-start value (any stale R lies in that
     * range; a reset, e.g. when a stale last-processed time makes a downtime of just under 24 h look
     * longer than 24 h, gives the first-start value).
     */
    private fun restoreEffect(all: List<Pair<Long, Double>>, newest: Int, cadence: Cadence): RestoreEffect {
        fun window(all: List<Pair<Long, Double>>, k: Int) = window(all, k, cadence)
        val lag = 5 / cadence.stepMin // a 5-minute delta
        val store = Store()
        val sut = plugin(store)
        for (k in 0..50) sut.smooth(window(all, k)) // the pass at k = 50 writes (50 new readings)
        val throttledState = store.copy()
        val writesAtSave = store.learnedRWrites
        for (k in 51..99) sut.smooth(window(all, k)) // 49 readings, no write
        assertThat(store.learnedRWrites).isEqualTo(writesAtSave)
        runBlocking { sut.onStop() } // what stock 4.x would have on the disk now
        val stockState = store.copy()
        assertThat(store.learnedRWrites).isEqualTo(writesAtSave + 1)

        // each restored plugin gets its own copy: its first pass writes again
        val afterRestartThrottled = plugin(throttledState.copy()).smooth(window(all, 100))
        val afterRestartStock = plugin(stockState.copy()).smooth(window(all, 100))
        val uninterrupted = sut.smooth(window(all, 100))

        fun change(a: List<InMemoryGlucoseValue>, b: List<InMemoryGlucoseValue>) = Change(
            value = (0 until newest).maxOf { abs(a[it].smoothed!! - b[it].smoothed!!) },
            delta = (0 until newest).maxOf { abs((a[it].smoothed!! - a[it + lag].smoothed!!) - (b[it].smoothed!! - b[it + lag].smoothed!!)) }
        )
        val extremes = listOf(16.0, 25.0, 225.0).associateWith { r ->
            val state = stockState.copy().also { it.doubles[UkfDoubleNonKey.LearnedR.key] = r }
            change(plugin(state).smooth(window(all, 100)), afterRestartStock)
        }
        return RestoreEffect(
            rAtSave = throttledState.doubles.getValue(UkfDoubleNonKey.LearnedR.key),
            rNow = stockState.doubles.getValue(UkfDoubleNonKey.LearnedR.key),
            throttle = change(afterRestartThrottled, afterRestartStock),
            restart = change(afterRestartStock, uninterrupted),
            extremes = extremes
        )
    }

    private fun RestoreEffect.print(name: String) = println(
        "UKF restore [$name]: R written 49 readings ago %.3f, at the last reading %.3f; max change of the newest values in mg/dL: throttle %s, stock restart %s, R forced to 16: %s, 25: %s, 225: %s"
            .format(rAtSave, rNow, throttle, restart, extremes.getValue(16.0), extremes.getValue(25.0), extremes.getValue(225.0))
    )

    @Test
    fun `without a gap a state 49 readings old changes the newest smoothed values by less than 0_01 mg per dL`() {
        for (cadence in listOf(grid5, oneMinute)) {
            val effect = restoreEffect(readings(extra = 120, cadence), newest = cadence.hour, cadence)
            effect.print("${cadence.name}, no gap")
            assertThat(effect.rAtSave).isNotEqualTo(effect.rNow)
            assertThat(effect.throttle.value).isLessThan(0.01)
            effect.extremes.values.forEach { assertThat(it.value).isLessThan(0.01) }
        }
    }

    /**
     * The numbers of this test are in DOSING_REVIEW_R2.md section 2. Synthetic data: a guard against a
     * change that makes the throttle matter more, not a statement about every sensor.
     */
    @Test
    fun `after a sensor gap a state 49 readings old changes the newest smoothed values by less than 0_6 mg per dL`() {
        for (cadence in listOf(grid5, oneMinute)) for (segment in listOf(3, 4, 6, 12, 24, 48)) {
            val effect = restoreEffect(readingsWithGap(segment, cadence), newest = minOf(segment, cadence.hour), cadence)
            effect.print("${cadence.name}, 90 min gap, newest segment $segment readings")
            assertThat(effect.throttle.value).isLessThan(0.6)
            assertThat(effect.throttle.delta).isLessThan(0.3)
        }
    }
}
