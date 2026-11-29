package app.aaps.kusi.calmhome.model

import app.aaps.core.data.configuration.Constants
import app.aaps.core.interfaces.overview.graph.BgDataPoint
import app.aaps.kusi.widget.WidgetLogic

/**
 * What the curve draws (design §4.1, ship round C03–C14, C34, redesign): 3 hours of readings (12 h and 24 h from a
 * double tap), a fixed axis in three tiers, the 3,9 and 10 lines, a low-zone tint, one events lane under the plot
 * (insulin drops, SMB ticks, carbs), the drawn trace smoothed ([trace]). All glucose in mg/dL.
 * Pure, display only; the forecast points are AAPS's own prediction of the last loop run, drawn only when
 * [ForecastRule] allows it.
 */
data class CurvePoint(val t: Long, val mgdl: Double)

data class CurveMark(val t: Long, val amount: Double)

data class CurveData(
    val now: Long,
    /** the smoothed readings the hero shows (bucketed data, C08), without filled gaps */
    val readings: List<CurvePoint> = emptyList(),
    /** AAPS prediction of the last loop run (UAM, else COB from 5 g, else IOB), from its first point (C03) */
    val forecast: List<CurvePoint> = emptyList(),
    val boluses: List<CurveMark> = emptyList(),
    val smbs: List<CurveMark> = emptyList(),
    val carbs: List<CurveMark> = emptyList(),
    /** the running temp target: a purple line (a band for a range) */
    val tt: CurveTt? = null,
    /** C04: the forecast setting decides the window (now + 30 min on, now + 5 min off), never the momentary rule */
    val forecastSetting: Boolean = false,
    /** C17: a manual bolus is being delivered: its record (if already stored) is drawn hollow, without a label */
    val bolusRunning: Boolean = false,
    /**
     * C17 (compliance): the running bolus's planned amount (BolusProgressData), so only its own record is drawn hollow;
     * null = unknown (then the newest record of the last minutes, as before)
     */
    val runningPlanned: Double? = null
)

/** A temp target on the curve, mg/dL; [end] null = to the right edge */
data class CurveTt(val start: Long, val end: Long?, val lowMgdl: Double, val highMgdl: Double)

/** How far back the curve looks (design §6 row 16): 3 h on the home screen, 12 h and 24 h from the range menu (C34) */
enum class CurveRange(val hours: Int) {
    H3(3), H12(12), H24(24);

    val backMs: Long get() = hours * 60 * 60 * 1000L

    /** The long views: now at the right edge, no forecast, no labels in the lane, no SMB ticks */
    val long: Boolean get() = this != H3

    /** 3 h → 12 h → 24 h → 3 h (TalkBack's "next range" action) */
    fun next(): CurveRange = entries[(ordinal + 1) % entries.size]
}

/** Where a piece of the line lies: below 3,9 (red), in range, above 10 (amber) (C14) */
enum class LineBand { LOW, IN, HIGH }

object CurveModel {

    const val BACK_MS = 3 * 60 * 60 * 1000L
    const val AHEAD_MS = ForecastRule.AHEAD_MS

    /** C04: the window's right edge with the forecast setting off */
    const val AHEAD_OFF_MS = 5 * 60 * 1000L

    /**
     * The curve's right edge moves in steps of this, not with every 30 s tick, so the plot is redrawn only on new data
     * (a reading, a mark, a forecast) or every 5 min; the now line moves on its own layer (design §10 step 5).
     */
    const val ANCHOR_STEP_MS = 5 * 60 * 1000L

    /** The plot's "now": [now] rounded up to the next [ANCHOR_STEP_MS], never before the newest reading */
    fun anchor(now: Long, newest: Long? = null): Long {
        val up = ((now + ANCHOR_STEP_MS - 1) / ANCHOR_STEP_MS) * ANCHOR_STEP_MS
        return maxOf(up, newest ?: up)
    }

    // ---------------------------------------------------------------- axis (C09)

    const val AXIS_LOW_MGDL = 2.0 * Constants.MMOLL_TO_MGDL
    const val AXIS_TOP_MGDL = 13.0 * Constants.MMOLL_TO_MGDL
    const val AXIS_TOP_EXTENDED_MGDL = 18.0 * Constants.MMOLL_TO_MGDL

    /** The third tier: the Libre maximum (27,8) fits, so no measured value is ever pinned */
    const val AXIS_TOP_HIGH_MGDL = 28.0 * Constants.MMOLL_TO_MGDL

    /** The highest reading that keeps the 2–13 axis (12,0 mmol/L), and the one that keeps 2–18 (17,0) */
    const val TIER_13_MAX_MGDL = 216.0
    const val TIER_18_MAX_MGDL = 306.0

    /** C10: the urgent-low line (3,0 mmol/L, LockWidgetLogic.URGENT_LOW_MGDL), drawn only in a LOW or URGENT LOW */
    const val URGENT_LOW_LINE_MGDL = 54.0

    /** The band: the TIR range of the statistics, the same as the widgets */
    const val BAND_LOW_MGDL = WidgetLogic.TIR_LOW_MGDL
    const val BAND_HIGH_MGDL = WidgetLogic.TIR_HIGH_MGDL

    /** C12: a gap longer than the stale rule (12 min) is not bridged by the line (Loop adoption 4 wanted 7 min) */
    const val GAP_MS = WidgetLogic.STALE_MS

    /** The time window: 3 h (or 12 / 24 h) back from [anchor]; ahead 30 min with the setting on, else 5 min (C04) */
    fun window(anchor: Long, forecastSetting: Boolean, range: CurveRange = CurveRange.H3): LongRange {
        val ahead = when {
            range.long      -> 0L
            forecastSetting -> AHEAD_MS
            else            -> AHEAD_OFF_MS
        }
        return (anchor - range.backMs)..(anchor + ahead)
    }

    /**
     * C09: the axis top from the visible **readings only** (the forecast never rescales it): 2–13 up to 12,0, 2–18 above,
     * 2–28 above 17,0.
     */
    fun axisTop(readings: List<CurvePoint>): Double {
        val max = readings.maxOfOrNull { it.mgdl } ?: return AXIS_TOP_MGDL
        return when {
            max > TIER_18_MAX_MGDL -> AXIS_TOP_HIGH_MGDL
            max > TIER_13_MAX_MGDL -> AXIS_TOP_EXTENDED_MGDL
            else                   -> AXIS_TOP_MGDL
        }
    }

    // ---------------------------------------------------------------- data

    /**
     * C08: the curve's readings from the stock bucketed data (the smoothed value the hero shows; for a 1-min source the
     * smoothed value of every reading), converted from the user's unit to mg/dL. Filled gaps are dropped, so the line
     * breaks there.
     */
    fun readingsFrom(points: List<BgDataPoint>, mmol: Boolean): List<CurvePoint> =
        points.filter { !it.filledGap && it.value.isFinite() }
            .map { CurvePoint(it.timestamp, if (mmol) it.value * Constants.MMOLL_TO_MGDL else it.value) }
            .sortedBy { it.t }

    /** Readings of the window, oldest first */
    fun visibleReadings(d: CurveData, backMs: Long = BACK_MS): List<CurvePoint> =
        d.readings.filter { it.t in (d.now - backMs)..d.now }.sortedBy { it.t }

    /**
     * C03: the forecast from the line's **first point** (the loop run's glucose and time) up to now + 30 min, never cut
     * at the newest reading, so it never steps up from the newest reading.
     */
    fun visibleForecast(d: CurveData, backMs: Long = BACK_MS): List<CurvePoint> =
        d.forecast.filter { it.t >= d.now - backMs && it.t <= d.now + AHEAD_MS }.sortedBy { it.t }

    /** The line's pieces: a gap longer than [GAP_MS] breaks it */
    fun segments(points: List<CurvePoint>): List<List<CurvePoint>> {
        if (points.isEmpty()) return emptyList()
        val out = mutableListOf(mutableListOf(points.first()))
        for (k in 1 until points.size) {
            if (points[k].t - points[k - 1].t > GAP_MS) out.add(mutableListOf())
            out.last().add(points[k])
        }
        return out
    }

    fun band(mgdl: Double): LineBand = when {
        mgdl < BAND_LOW_MGDL  -> LineBand.LOW
        mgdl > BAND_HIGH_MGDL -> LineBand.HIGH
        else                  -> LineBand.IN
    }

    /**
     * C14: one piece of the line split at its exact linear crossings of the band edges (3,9 and 10), so the colour
     * changes exactly on the edge. Each part is a polyline in one [LineBand]; neighbouring parts share the crossing point.
     */
    fun splitByBand(seg: List<CurvePoint>): List<Pair<LineBand, List<CurvePoint>>> {
        if (seg.isEmpty()) return emptyList()
        val out = mutableListOf<Pair<LineBand, MutableList<CurvePoint>>>()
        fun start(band: LineBand, p: CurvePoint) { out += band to mutableListOf(p) }
        start(band(seg[0].mgdl), seg[0])
        for (k in 1 until seg.size) {
            val a = seg[k - 1]
            val b = seg[k]
            for (p in crossings(a, b)) {
                out.last().second += p
                // the band just past this edge, in the direction of travel
                start(band(if (b.mgdl > a.mgdl) p.mgdl + 0.001 else p.mgdl - 0.001), p)
            }
            // a point exactly on an edge belongs to the band; leaving it starts the next band there
            if (band(b.mgdl) != out.last().first) start(band(b.mgdl), a)
            out.last().second += b
        }
        return out.map { it.first to it.second.toList() }.filter { it.second.size >= 2 || seg.size == 1 }
    }

    /** The points where the straight line a→b crosses 3,9 and 10, in the order of travel */
    private fun crossings(a: CurvePoint, b: CurvePoint): List<CurvePoint> {
        val edges = listOf(BAND_LOW_MGDL, BAND_HIGH_MGDL).filter { e -> (a.mgdl - e) * (b.mgdl - e) < 0 }
        val ordered = if (b.mgdl > a.mgdl) edges.sorted() else edges.sortedDescending()
        return ordered.map { e ->
            val f = (e - a.mgdl) / (b.mgdl - a.mgdl)
            CurvePoint(a.t + ((b.t - a.t) * f).toLong(), e)
        }
    }

    // ---------------------------------------------------------------- the drawn trace (redesign, D/SPEC §11 and R2.6)

    /** At 12 h and 24 h the trace is drawn from 10-min buckets (D: no 5-min jitter at 12 h) */
    const val LONG_BUCKET_MS = 10 * 60 * 1000L

    /** Points per quadratic piece of the smoothed trace */
    const val SMOOTH_STEPS = 4

    /**
     * What the curve draws as its line, per piece ([segments]): at 12 h and 24 h the readings in [LONG_BUCKET_MS]
     * buckets ([bucket]), then a quadratic-midpoint smoothing ([smooth]). For drawing only: the axis, the now-dot, the
     * hatched gap and press and hold use the real readings (C34: hold shows the nearest real reading). C14 colours are
     * split after the smoothing, at the trace's own crossings of 3,9 and 10.
     */
    fun trace(readings: List<CurvePoint>, range: CurveRange): List<List<CurvePoint>> =
        segments(readings).map { seg -> smooth(if (range.long) bucket(seg, LONG_BUCKET_MS) else seg) }

    /**
     * One piece of the line in [ms] buckets (oldest first): an in-range bucket is its mean (time and value), a bucket
     * with a reading below 3,9 is its lowest reading, else one above 10 its highest, at that reading's own time, so a
     * short low (or high) is never averaged away (C14, MF4). The newest reading stays the trace's end, so the now-dot
     * sits on it.
     */
    fun bucket(seg: List<CurvePoint>, ms: Long): List<CurvePoint> {
        if (seg.size < 2) return seg
        val out = seg.groupBy { it.t / ms }.values.map { pts ->
            pts.filter { band(it.mgdl) == LineBand.LOW }.minByOrNull { it.mgdl }
                ?: pts.filter { band(it.mgdl) == LineBand.HIGH }.maxByOrNull { it.mgdl }
                ?: CurvePoint(pts.sumOf { it.t } / pts.size, pts.sumOf { it.mgdl } / pts.size)
        }.toMutableList()
        val newest = seg.last()
        val end = out.last()
        when {
            end == newest                                     -> Unit
            band(end.mgdl) == LineBand.IN || end.t >= newest.t -> out[out.size - 1] = newest
            else                                              -> out += newest
        }
        return out
    }

    /**
     * Quadratic-midpoint smoothing of one piece of the line, sampled as a polyline ([SMOOTH_STEPS] points per piece):
     * from the first reading to the first midpoint, a quadratic curve through each midpoint with the reading as its
     * control, to the last reading. A reading below 3,9 or above 10 is a corner the line passes through exactly, so the
     * smoothing never lifts a low out of the red or pulls a high under 10 (C14). In range the line stays inside the
     * hull of its readings. The first and the last reading stay exact (the now-dot sits on the line's end).
     */
    fun smooth(seg: List<CurvePoint>): List<CurvePoint> {
        if (seg.size < 3) return seg
        fun mid(a: CurvePoint, b: CurvePoint) = CurvePoint((a.t + b.t) / 2, (a.mgdl + b.mgdl) / 2.0)
        val out = ArrayList<CurvePoint>(seg.size * SMOOTH_STEPS + 2)
        out += seg[0]
        var from = mid(seg[0], seg[1])
        out += from
        for (i in 1 until seg.size - 1) {
            val p = seg[i]
            val to = mid(p, seg[i + 1])
            if (band(p.mgdl) != LineBand.IN) out += p
            else for (k in 1 until SMOOTH_STEPS) {
                val u = k.toDouble() / SMOOTH_STEPS
                val a = (1 - u) * (1 - u)
                val b = 2 * (1 - u) * u
                val c = u * u
                out += CurvePoint((a * from.t + b * p.t + c * to.t).toLong(), a * from.mgdl + b * p.mgdl + c * to.mgdl)
            }
            out += to
            from = to
        }
        out += seg.last()
        return out
    }

    /**
     * C34: press and hold snaps to the nearest **real** reading at or before [now] (never an interpolated value);
     * null without readings or further than [GAP_MS] from any reading.
     */
    fun nearestReading(points: List<CurvePoint>, t: Long, now: Long): CurvePoint? =
        points.filter { it.t <= now }.minByOrNull { kotlin.math.abs(it.t - t) }?.takeIf { kotlin.math.abs(it.t - t) <= GAP_MS }

    // ---------------------------------------------------------------- the events lane (C13)

    /** One glyph of the lane: [x] px of its time, [half] the glyph's half width */
    data class LaneItem(val x: Float, val half: Float)

    /**
     * C13: every glyph sits at its own time, also where two overlap (no shift; the carbs diamond is hollow, so a drop
     * under it stays visible), clamped only so it is not cut at the lane's ends ([width] px). The lane has no labels
     * (redesign: press and hold shows the amounts), so this is the glyph clamp only. Returns each glyph's centre.
     */
    fun laneLayout(items: List<LaneItem>, width: Float): List<Float> =
        items.map { it.x.coerceIn(it.half, (width - it.half).coerceAtLeast(it.half)) }

    /**
     * C13: SMB ticks closer than [minGap] px merge into one run; returns (from, to) px of each run, left to right (a
     * single tick has from == to). Redesign: a run is drawn as a thin line, never a block.
     */
    fun mergeTicks(xs: List<Float>, minGap: Float): List<Pair<Float, Float>> {
        val sorted = xs.sorted()
        val out = mutableListOf<Pair<Float, Float>>()
        for (x in sorted) {
            val last = out.lastOrNull()
            if (last != null && x - last.second < minGap) out[out.size - 1] = last.first to x
            else out += x to x
        }
        return out
    }

    /**
     * C16: where an extra gutter label (the TT value, the 3,0 line) goes, given the centres of the labels already there
     * ([placed], px): at [wanted]; within [minGap] of another label it moves to [minGap] away from that label, on its
     * own side; if it still collides (or leaves [top]..[bottom]), null: it is left out.
     */
    fun gutterPlace(placed: List<Float>, wanted: Float, minGap: Float, top: Float, bottom: Float): Float? {
        fun free(y: Float) = y in top..bottom && placed.none { kotlin.math.abs(it - y) < minGap }
        if (free(wanted)) return wanted
        val near = placed.minByOrNull { kotlin.math.abs(it - wanted) } ?: return null
        val away = if (wanted <= near) near - minGap else near + minGap
        return away.takeIf { free(it) }
    }

    // ---------------------------------------------------------------- summary (C36)

    /** The plotted readings in words: lowest and highest with their times, the newest, and where they lie */
    data class Summary(val lowest: CurvePoint, val highest: CurvePoint, val newest: CurvePoint, val allInRange: Boolean)

    fun summary(readings: List<CurvePoint>): Summary? {
        if (readings.isEmpty()) return null
        return Summary(
            lowest = readings.minBy { it.mgdl },
            highest = readings.maxBy { it.mgdl },
            newest = readings.maxBy { it.t },
            allInRange = readings.all { band(it.mgdl) == LineBand.IN }
        )
    }
}
