package app.aaps.kusi.widget

import android.content.Context
import androidx.collection.LongSparseArray
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.stats.DexcomTirCalculator
import app.aaps.core.interfaces.stats.TIR
import app.aaps.core.interfaces.stats.TddCalculator
import app.aaps.core.interfaces.stats.TirCalculator
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.MidnightTime
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Time in range, TDD, 14 day mean glucose and HbA1c for the kusi widgets, computed off the main thread and cached.
 * Read only: uses TirCalculator.calculate, DexcomTirCalculator.calculate (statistics screen numbers, no writes)
 * and TddCalculator.calculateDaily (calculateInterval, no writes; never TddCalculator.calculate, which stores days).
 * Nothing here feeds the loop.
 */
@SingleIn(AppScope::class)
@Inject
class WidgetStatsCache(
    private val context: Context,
    private val persistenceLayer: PersistenceLayer,
    private val tirCalculator: TirCalculator,
    private val dexcomTirCalculator: DexcomTirCalculator,
    private val tddCalculator: TddCalculator,
    private val dateUtil: DateUtil,
    private val aapsLogger: AAPSLogger,
    // the app-wide scope (unqualified, as WidgetUpdaterImpl takes it)
    private val scope: CoroutineScope
) {

    data class Stats(
        val tir24h: Int? = null,
        val tir7d: Int? = null,
        val tir30d: Int? = null,
        val tdd24h: Double? = null,
        /** whole days from the first day with readings to the last midnight, null without data (meter labels "15 T") */
        val spanDays: Int? = null,
        /** statistics screen HbA1c window: 14 whole days excluding today */
        val meanMgdl: Double? = null,
        val hbA1c: Double? = null,
        /** days with readings within those 14 days */
        val longTermDays: Int = 0
    )

    companion object {

        const val RECOMPUTE_MS = 15 * 60 * 1000L
    }

    @Volatile var stats = Stats()
        private set

    @Volatile private var computedAt = 0L
    @Volatile private var daysComputedFor = 0L
    private val running = AtomicBoolean(false)

    /** Called on every widget refresh. Cheap when nothing is due; recomputes every 15 min and right after midnight. */
    fun refreshIfNeeded() {
        val now = dateUtil.now()
        val today = MidnightTime.calc(now)
        if (!WidgetLogic.statsDue(now, computedAt, today, daysComputedFor, RECOMPUTE_MS)) return
        if (!running.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                compute(now, today)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                aapsLogger.error(LTag.WIDGET, "Widget stats failed", e)
                // keep the last values, try again at the next 15 min cadence (not at every widget update)
                computedAt = now
                daysComputedFor = today
            } finally {
                running.set(false)
            }
        }
    }

    internal suspend fun compute(now: Long, today: Long) {
        val readings = persistenceLayer.getBgReadingsDataFromTimeToTime(WidgetLogic.rolling24hStart(now), now, true)
        val tir24 = WidgetLogic.countTir(readings.map { it.value }).displayPct()
        val tdd24 = tddCalculator.calculateDaily(-24, 0)?.totalAmount
        // 7 / 30 days are recomputed every cycle too, so backfilled or invalidated past readings show up like on the statistics screen.
        // One 30 day query; the 7 day meter uses its last 7 days (same days TirCalculator.calculate(7) returns).
        val perDay = tirCalculator.calculate(30, WidgetLogic.TIR_LOW_MGDL, WidgetLogic.TIR_HIGH_MGDL)
        val tir7 = pooled(perDay, MidnightTime.calcDaysBack(7))
        val tir30 = pooled(perDay, MidnightTime.calcDaysBack(30))
        val firstDay = (0 until perDay.size()).minOfOrNull { perDay.keyAt(it) }
        val spanDays = WidgetLogic.dataSpanDays(firstDay, today)
        // Mean glucose and HbA1c from the statistics screen's calculator (DexcomTirCalculator, 14 whole days)
        val dex = dexcomTirCalculator.calculate()
        val mean = WidgetLogic.meanMgdl(dex.count(), dex.mean())
        val longTermStart = MidnightTime.calcDaysBack(14)
        val longTermDays = (0 until perDay.size()).count { perDay.keyAt(it) >= longTermStart }
        val new = Stats(tir24, tir7, tir30, tdd24, spanDays, mean, WidgetLogic.hbA1cPercent(mean), longTermDays)
        val changed = new != stats
        stats = new
        computedAt = now
        daysComputedFor = today
        aapsLogger.debug(LTag.WIDGET, "Widget stats $new")
        if (changed) KusiWidgets.update(context, "WidgetStatsCache")
    }

    /** Same numbers as the statistics screen: whole calendar days excluding today, readings pooled */
    private fun pooled(perDay: LongSparseArray<TIR>, fromMidnight: Long): Int? {
        var total = WidgetLogic.TirCounts()
        for (i in 0 until perDay.size()) {
            if (perDay.keyAt(i) < fromMidnight) continue
            val t = perDay.valueAt(i)
            total += WidgetLogic.TirCounts(t.below, t.inRange, t.above)
        }
        return total.displayPct()
    }
}
