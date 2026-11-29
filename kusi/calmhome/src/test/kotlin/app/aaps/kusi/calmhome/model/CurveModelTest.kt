package app.aaps.kusi.calmhome.model

import app.aaps.core.data.configuration.Constants
import app.aaps.core.interfaces.overview.graph.BgDataPoint
import app.aaps.core.interfaces.overview.graph.BgRange
import app.aaps.core.interfaces.overview.graph.BgType
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The curve's pure rules of the ship round: the window (C04, C34), the axis tiers (C09), the data source (C08), the gap
 * rule (C12), the band colours (C14), the scrub (C34), the events lane (C13), the gutter (C16), the drawn trace
 * (redesign: 10-min buckets at 12 / 24 h, smoothing that never lifts a low out of the red) and the summary (C36).
 */
class CurveModelTest {

    private val min = 60_000L
    private val now = 1_800_000_000_000L
    private fun mmol(v: Double) = v * Constants.MMOLL_TO_MGDL
    private fun p(ageMin: Long, mmol: Double) = CurvePoint(now - ageMin * min, mmol(mmol))

    // ---------------------------------------------------------------- C04, C34: the window

    @Test
    fun `C04 - the window runs to now + 30 min with the forecast setting on, now + 5 min with it off`() {
        assertThat(CurveModel.window(now, forecastSetting = true)).isEqualTo((now - 3 * 60 * min)..(now + 30 * min))
        assertThat(CurveModel.window(now, forecastSetting = false)).isEqualTo((now - 3 * 60 * min)..(now + 5 * min))
    }

    @Test
    fun `C34 - 12 h and 24 h end at now, whatever the setting`() {
        listOf(true, false).forEach { setting ->
            assertThat(CurveModel.window(now, setting, CurveRange.H12)).isEqualTo((now - 12 * 60 * min)..now)
            assertThat(CurveModel.window(now, setting, CurveRange.H24)).isEqualTo((now - 24 * 60 * min)..now)
        }
        assertThat(CurveRange.H3.long).isFalse()
        assertThat(CurveRange.H12.long).isTrue()
    }

    // ---------------------------------------------------------------- C09: axis tiers

    @Test
    fun `C09 - the axis top from the readings only - 13 up to 12,0, 18 above, 28 above 17,0`() {
        assertThat(CurveModel.axisTop(emptyList())).isEqualTo(CurveModel.AXIS_TOP_MGDL)
        assertThat(CurveModel.axisTop(listOf(CurvePoint(now, 216.0)))).isEqualTo(CurveModel.AXIS_TOP_MGDL)
        assertThat(CurveModel.axisTop(listOf(CurvePoint(now, 217.0)))).isEqualTo(CurveModel.AXIS_TOP_EXTENDED_MGDL)
        assertThat(CurveModel.axisTop(listOf(CurvePoint(now, 306.0)))).isEqualTo(CurveModel.AXIS_TOP_EXTENDED_MGDL)
        assertThat(CurveModel.axisTop(listOf(CurvePoint(now, 307.0)))).isEqualTo(CurveModel.AXIS_TOP_HIGH_MGDL)
    }

    // ---------------------------------------------------------------- C08: data source

    @Test
    fun `C08 - readings come from the bucketed data, filled gaps dropped, mmol converted, oldest first`() {
        fun bg(t: Long, v: Double, gap: Boolean = false) = BgDataPoint(t, v, BgRange.IN_RANGE, BgType.BUCKETED, filledGap = gap)
        val out = CurveModel.readingsFrom(listOf(bg(now, 7.1), bg(now - 2 * min, 6.9, gap = true), bg(now - 4 * min, 6.8), bg(now - 3 * min, Double.NaN)), mmol = true)
        assertThat(out.map { it.t }).containsExactly(now - 4 * min, now).inOrder()
        assertThat(out.last().mgdl).isWithin(1e-9).of(7.1 * Constants.MMOLL_TO_MGDL)
        assertThat(CurveModel.readingsFrom(listOf(bg(now, 128.0)), mmol = false).single().mgdl).isEqualTo(128.0)
    }

    @Test
    fun `C03 - the forecast is kept from its first point, never cut at the newest reading`() {
        val forecast = (0..7).map { CurvePoint(now - min + it * 5 * min, 130.0) }
        val d = CurveData(now, listOf(p(1, 7.1)), forecast)
        assertThat(CurveModel.visibleForecast(d).first()).isEqualTo(forecast.first())
        // nothing beyond now + 30 min
        assertThat(CurveModel.visibleForecast(d).last().t).isAtMost(now + 30 * min)
    }

    // ---------------------------------------------------------------- C12: gaps

    @Test
    fun `C12 - a gap of 11 min is bridged, 13 min breaks the line (the stale rule, not Loop adoption 4's 7 min)`() {
        assertThat(CurveModel.GAP_MS).isEqualTo(12 * min)
        assertThat(CurveModel.segments(listOf(p(30, 7.0), p(19, 7.1)))).hasSize(1)
        assertThat(CurveModel.segments(listOf(p(30, 7.0), p(17, 7.1)))).hasSize(2)
        assertThat(CurveModel.segments(listOf(p(30, 7.0), p(25, 7.0), p(12, 7.1), p(10, 7.1))).map { it.size }).containsExactly(2, 2).inOrder()
        assertThat(CurveModel.segments(emptyList())).isEmpty()
    }

    // ---------------------------------------------------------------- C14: band colours

    @Test
    fun `C14 - the band edges are the widget thresholds 3,9 and 10 (edge values in range)`() {
        assertThat(CurveModel.band(CurveModel.BAND_LOW_MGDL)).isEqualTo(LineBand.IN)
        assertThat(CurveModel.band(CurveModel.BAND_HIGH_MGDL)).isEqualTo(LineBand.IN)
        assertThat(CurveModel.band(CurveModel.BAND_LOW_MGDL - 0.1)).isEqualTo(LineBand.LOW)
        assertThat(CurveModel.band(CurveModel.BAND_HIGH_MGDL + 0.1)).isEqualTo(LineBand.HIGH)
    }

    @Test
    fun `C14 - a rise through 10 is split exactly on the edge, both parts share the crossing`() {
        val parts = CurveModel.splitByBand(listOf(CurvePoint(0, 160.0), CurvePoint(10 * min, 200.0)))
        assertThat(parts.map { it.first }).containsExactly(LineBand.IN, LineBand.HIGH).inOrder()
        val edge = parts[0].second.last()
        assertThat(edge.mgdl).isEqualTo(CurveModel.BAND_HIGH_MGDL)
        assertThat(parts[1].second.first()).isEqualTo(edge)
        // the crossing at the linear time
        val f = (CurveModel.BAND_HIGH_MGDL - 160.0) / 40.0
        assertThat(edge.t).isEqualTo((10 * min * f).toLong())
    }

    @Test
    fun `C14 - a fall from high to low in one step crosses both edges in order`() {
        val parts = CurveModel.splitByBand(listOf(CurvePoint(0, 220.0), CurvePoint(10 * min, 50.0)))
        assertThat(parts.map { it.first }).containsExactly(LineBand.HIGH, LineBand.IN, LineBand.LOW).inOrder()
        assertThat(parts[1].second.first().mgdl).isEqualTo(CurveModel.BAND_HIGH_MGDL)
        assertThat(parts[1].second.last().mgdl).isEqualTo(CurveModel.BAND_LOW_MGDL)
    }

    @Test
    fun `C14 - a line that stays in range is one part, a single reading too`() {
        val calm = listOf(p(20, 6.5), p(10, 7.0), p(1, 7.1))
        assertThat(CurveModel.splitByBand(calm)).containsExactly(LineBand.IN to calm)
        assertThat(CurveModel.splitByBand(listOf(p(1, 3.0))).single().first).isEqualTo(LineBand.LOW)
        assertThat(CurveModel.splitByBand(emptyList())).isEmpty()
    }

    // ---------------------------------------------------------------- C34: the scrub

    @Test
    fun `C34 - hold snaps to the nearest real reading, never interpolates, never past now`() {
        val pts = listOf(p(20, 6.0), p(10, 8.0), p(1, 7.1))
        // halfway between two readings: one of them, not the 7,0 in between
        val half = CurveModel.nearestReading(pts, now - 15 * min, now)!!
        assertThat(half).isAnyOf(pts[0], pts[1])
        assertThat(CurveModel.nearestReading(pts, now - 11 * min, now)).isEqualTo(pts[1])
        // in the forecast area ahead of now: the newest reading at or before now
        assertThat(CurveModel.nearestReading(pts + CurvePoint(now + 5 * min, 200.0), now + 5 * min, now)).isEqualTo(pts[2])
        // far from every reading (more than the gap rule): nothing
        assertThat(CurveModel.nearestReading(pts, now - 60 * min, now)).isNull()
        assertThat(CurveModel.nearestReading(emptyList(), now, now)).isNull()
    }

    // ---------------------------------------------------------------- C13: the events lane

    @Test
    fun `C13 - every lane glyph stays at its own time (no shift where two overlap), clamped only at the lane's ends`() {
        // six 0,5 U boluses within a few minutes and a carbs diamond on a drop: each at its time
        val items = (0 until 6).map { k -> CurveModel.LaneItem(100f + k * 7f, half = 5f) } + CurveModel.LaneItem(103f, half = 4f)
        assertThat(CurveModel.laneLayout(items, width = 400f)).containsExactly(100f, 107f, 114f, 121f, 128f, 135f, 103f).inOrder()
        // at the ends the glyph is pulled in just enough not to be cut
        assertThat(CurveModel.laneLayout(listOf(CurveModel.LaneItem(1f, 5f), CurveModel.LaneItem(399f, 5f)), width = 400f))
            .containsExactly(5f, 395f).inOrder()
        assertThat(CurveModel.laneLayout(emptyList(), width = 400f)).isEmpty()
    }

    @Test
    fun `C13 - SMB ticks closer than the gap merge into runs, left to right`() {
        assertThat(CurveModel.mergeTicks(listOf(10f, 12f, 13f, 40f, 41f, 90f), minGap = 3f))
            .containsExactly(10f to 13f, 40f to 41f, 90f to 90f).inOrder()
        assertThat(CurveModel.mergeTicks(listOf(30f, 10f), minGap = 3f)).containsExactly(10f to 10f, 30f to 30f).inOrder()
        assertThat(CurveModel.mergeTicks(emptyList(), minGap = 3f)).isEmpty()
    }

    // ---------------------------------------------------------------- C16: the gutter

    @Test
    fun `C16 - a gutter label goes where wanted, moves away from a neighbour on its own side, or is left out`() {
        assertThat(CurveModel.gutterPlace(listOf(50f, 120f), wanted = 90f, minGap = 14f, top = 0f, bottom = 200f)).isEqualTo(90f)
        // 7,8 TT just under the 10 label: moves down to 14 px below it
        assertThat(CurveModel.gutterPlace(listOf(50f, 120f), wanted = 55f, minGap = 14f, top = 0f, bottom = 200f)).isEqualTo(64f)
        assertThat(CurveModel.gutterPlace(listOf(50f, 120f), wanted = 45f, minGap = 14f, top = 0f, bottom = 200f)).isEqualTo(36f)
        // squeezed between two labels: left out
        assertThat(CurveModel.gutterPlace(listOf(50f, 70f), wanted = 60f, minGap = 14f, top = 0f, bottom = 200f)).isNull()
        // outside the plot: left out
        assertThat(CurveModel.gutterPlace(listOf(5f), wanted = 2f, minGap = 14f, top = 0f, bottom = 200f)).isNull()
    }

    // ---------------------------------------------------------------- the drawn trace (redesign)

    @Test
    fun `trace - 12 h and 24 h are drawn from 10-min buckets, a short low or high is kept as its extreme`() {
        // 60 one-minute readings at 7,0 with a 2-min dip to 3,4 and a 1-min spike to 10,8
        val pts = (59 downTo 0).map { a ->
            val v = when (a.toLong()) {
                41L, 40L -> 3.4
                12L      -> 10.8
                else     -> 7.0 + (a % 3) * 0.1
            }
            p(a.toLong(), v)
        }
        val b = CurveModel.bucket(pts, CurveModel.LONG_BUCKET_MS)
        // at most one point per 10 min (+ the newest reading kept as the end)
        assertThat(b.size).isAtMost(60 / 10 + 2)
        assertThat(b.zipWithNext().all { (x, y) -> y.t > x.t }).isTrue()
        // the low and the high survive with their own value and time
        assertThat(b.map { it.mgdl }).contains(mmol(3.4))
        assertThat(b.map { it.mgdl }).contains(mmol(10.8))
        assertThat(b.first { it.mgdl == mmol(10.8) }.t).isEqualTo(now - 12 * min)
        // in range a bucket is its mean, the newest reading is the end
        assertThat(b.last()).isEqualTo(pts.last())
        assertThat(b.filter { CurveModel.band(it.mgdl) == LineBand.IN }.all { it.mgdl in mmol(6.99)..mmol(7.21) }).isTrue()
        // through trace(): bucketed only for the long ranges
        assertThat(CurveModel.trace(pts, CurveRange.H12).single().size).isLessThan(CurveModel.trace(pts, CurveRange.H3).single().size)
    }

    @Test
    fun `trace - the smoothing keeps both ends, passes through every reading out of range and stays in range otherwise`() {
        val pts = listOf(p(30, 6.0), p(25, 7.4), p(20, 6.2), p(15, 3.7), p(10, 6.5), p(5, 10.6), p(1, 8.0))
        val s = CurveModel.smooth(pts)
        assertThat(s.first()).isEqualTo(pts.first())
        assertThat(s.last()).isEqualTo(pts.last())
        // out of range: drawn exactly, so the red and the amber pieces stay (C14)
        assertThat(s).contains(pts[3])
        assertThat(s).contains(pts[5])
        assertThat(CurveModel.splitByBand(s).map { it.first }).containsAtLeast(LineBand.LOW, LineBand.HIGH)
        // time only moves forward, and the in-range readings are smoothed inside their neighbours' hull
        assertThat(s.zipWithNext().all { (x, y) -> y.t >= x.t }).isTrue()
        assertThat(s.filter { it.t in pts[0].t..pts[2].t }.all { it.mgdl in mmol(6.0)..mmol(7.4) }).isTrue()
        assertThat(s.none { it.mgdl == pts[1].mgdl }).isTrue()
        // nothing to smooth with fewer than three readings
        assertThat(CurveModel.smooth(pts.take(2))).isEqualTo(pts.take(2))
        // a gap still breaks the trace (C12)
        assertThat(CurveModel.trace(listOf(p(60, 7.0), p(55, 7.1), p(30, 7.2), p(25, 7.0)), CurveRange.H3)).hasSize(2)
    }

    // ---------------------------------------------------------------- C36: the summary

    @Test
    fun `C36 - the summary names lowest, highest and newest, and whether all lie in range`() {
        val pts = listOf(p(120, 9.4), p(60, 5.2), p(1, 7.1))
        val s = CurveModel.summary(pts)!!
        assertThat(s.lowest).isEqualTo(pts[1])
        assertThat(s.highest).isEqualTo(pts[0])
        assertThat(s.newest).isEqualTo(pts[2])
        assertThat(s.allInRange).isTrue()
        assertThat(CurveModel.summary(pts + p(200, 11.0))!!.allInRange).isFalse()
        assertThat(CurveModel.summary(emptyList())).isNull()
    }

    @Test
    fun `C10 - the dashed urgent-low line is 54 mg per dL (3,0)`() {
        assertThat(CurveModel.URGENT_LOW_LINE_MGDL).isEqualTo(54.0)
    }
}
