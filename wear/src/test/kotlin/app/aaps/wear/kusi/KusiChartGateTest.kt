package app.aaps.wear.kusi

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.wear.data.ComplicationData
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** KUSI: wear battery. When the stock faces rebuild their chart. */
class KusiChartGateTest {

    private var now = 1_000_000L
    private val gate = KusiChartGate { now }

    private fun bg(sgv: Double, timeStamp: Long) = EventData.SingleBg(dataset = 0, timeStamp = timeStamp, sgv = sgv, high = 180.0, low = 70.0)
    private fun graph(vararg sgv: Double) = EventData.GraphData(ArrayList(sgv.mapIndexed { i, v -> bg(v, 1_000L + i) }))
    private fun treatments(vararg p: Double) =
        EventData.TreatmentData(arrayListOf(), arrayListOf(), arrayListOf(), ArrayList(p.mapIndexed { i, v -> bg(v, 9_000L + i) }))

    private fun data(graph: EventData.GraphData = graph(100.0), treatments: EventData.TreatmentData = treatments(), iob: String = "1") =
        ComplicationData(graphData = graph, treatmentData = treatments, statusData = ComplicationData().statusData.copy(iobSum = iob))

    @Test
    fun `the first data builds, a status or BG update does not`() {
        assertThat(gate.shouldRebuild(data(), lowResMode = false, simpleUi = false)).isTrue()
        now += 60_000L
        // a new status and new (equal) graph and treatment instances: the chart stays
        assertThat(gate.shouldRebuild(data(iob = "2"), lowResMode = false, simpleUi = false)).isFalse()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0), treatments = treatments()), lowResMode = false, simpleUi = false)).isFalse()
    }

    @Test
    fun `a new graph point, a new prediction or a resolution change rebuilds`() {
        gate.shouldRebuild(data(), false, false)
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0)), false, false)).isTrue()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0)), false, false)).isFalse()
        // the predictions moved without moving their times (SingleBg.equals sees only time and colour)
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0), treatments = treatments(150.0)), false, false)).isTrue()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0), treatments = treatments(151.0)), false, false)).isTrue()
        // ambient low-bit mode has other chart colours
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0), treatments = treatments(151.0)), true, false)).isTrue()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0), treatments = treatments(151.0)), true, false)).isFalse()
    }

    @Test
    fun `an unchanged chart is still rebuilt every five minutes, so its time window moves`() {
        gate.shouldRebuild(data(), false, false)
        now += KusiChartGate.MAX_AGE_MS - 1
        assertThat(gate.shouldRebuild(data(), false, false)).isFalse()
        now += 1
        assertThat(gate.shouldRebuild(data(), false, false)).isTrue()
        assertThat(gate.shouldRebuild(data(), false, false)).isFalse()
        // clock set back
        now -= 10 * 60_000L
        assertThat(gate.shouldRebuild(data(), false, false)).isTrue()
    }

    @Test
    fun `nothing is built under the simple UI, the change waits for the return`() {
        gate.shouldRebuild(data(), false, false)
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0)), false, simpleUi = true)).isFalse()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0)), false, simpleUi = true)).isFalse()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0)), false, simpleUi = false)).isTrue()
    }
}
