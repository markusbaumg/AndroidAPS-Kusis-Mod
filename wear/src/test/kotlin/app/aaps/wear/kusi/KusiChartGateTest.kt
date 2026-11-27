package app.aaps.wear.kusi

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.sharedPreferences.SP
import app.aaps.wear.R
import app.aaps.wear.data.ComplicationData
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock

/** KUSI: wear battery. When the stock faces rebuild their chart. */
class KusiChartGateTest {

    private var now = 1_699_999_985_000L // 5 s into a minute
    private val gate = KusiChartGate { now }
    private val style = listOf<Any>(1, 2, "3")

    private fun bg(sgv: Double, timeStamp: Long) = EventData.SingleBg(dataset = 0, timeStamp = timeStamp, sgv = sgv, high = 180.0, low = 70.0)
    private fun graph(vararg sgv: Double) = EventData.GraphData(ArrayList(sgv.mapIndexed { i, v -> bg(v, 1_000L + i) }))
    private fun treatments(vararg p: Double) =
        EventData.TreatmentData(arrayListOf(), arrayListOf(), arrayListOf(), ArrayList(p.mapIndexed { i, v -> bg(v, 9_000L + i) }))

    private fun data(graph: EventData.GraphData = graph(100.0), treatments: EventData.TreatmentData = treatments(), iob: String = "1") =
        ComplicationData(graphData = graph, treatmentData = treatments, statusData = ComplicationData().statusData.copy(iobSum = iob))

    @Test
    fun `the first data builds, a status or BG update in the same minute does not`() {
        assertThat(gate.shouldRebuild(data(), lowResMode = false, simpleUi = false, style)).isTrue()
        now += 30_000L
        // a new status and new (equal) graph and treatment instances: the chart stays
        assertThat(gate.shouldRebuild(data(iob = "2"), lowResMode = false, simpleUi = false, style)).isFalse()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0), treatments = treatments()), lowResMode = false, simpleUi = false, style.toList())).isFalse()
    }

    @Test
    fun `a new graph point, a new prediction, a resolution or a style change rebuilds`() {
        gate.shouldRebuild(data(), false, false, style)
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0)), false, false, style)).isTrue()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0)), false, false, style)).isFalse()
        // the predictions moved without moving their times (SingleBg.equals sees only time and colour)
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0), treatments = treatments(150.0)), false, false, style)).isTrue()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0), treatments = treatments(151.0)), false, false, style)).isTrue()
        // ambient low-bit mode has other chart colours
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0), treatments = treatments(151.0)), true, false, style)).isTrue()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0), treatments = treatments(151.0)), true, false, style)).isFalse()
        // a new colour (custom watch face definition) or a chart preference
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0), treatments = treatments(151.0)), true, false, listOf<Any>(9, 2, "3"))).isTrue()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0), treatments = treatments(151.0)), true, false, listOf<Any>(9, 2, "3"))).isFalse()
    }

    @Test
    fun `an unchanged chart is rebuilt with the next minute, so its now label and window stay current`() {
        now = 1_700_000_020_000L // 40 s into a minute (1_699_999_980_000 is a minute start)
        gate.shouldRebuild(data(), false, false, style)
        now += 19_999L
        assertThat(gate.shouldRebuild(data(), false, false, style)).isFalse()
        now += 1L // the next minute
        assertThat(gate.shouldRebuild(data(), false, false, style)).isTrue()
        now += 59_999L
        assertThat(gate.shouldRebuild(data(), false, false, style)).isFalse()
        // clock set back
        now -= 10 * 60_000L
        assertThat(gate.shouldRebuild(data(), false, false, style)).isTrue()
    }

    @Test
    fun `nothing is built under the simple UI, the change waits for the return`() {
        gate.shouldRebuild(data(), false, false, style)
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0)), false, simpleUi = true, style)).isFalse()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0)), false, simpleUi = true, style)).isFalse()
        assertThat(gate.shouldRebuild(data(graph = graph(100.0, 105.0)), false, simpleUi = false, style)).isTrue()
    }

    @Test
    fun `the style holds the colours, the time frame and the chart preferences`() {
        val read = ArrayList<Int>()
        val sp: SP = mock {
            on { getString(any<Int>(), any<String>()) } doAnswer { read += it.getArgument<Int>(0); it.getArgument<String>(1) }
            on { getBoolean(any<Int>(), any<Boolean>()) } doAnswer { read += it.getArgument<Int>(0); it.getArgument<Boolean>(1) }
        }
        assertThat(KusiChartGate.style(sp, 1, 2, 3).take(3)).containsExactly(1, 2, 3).inOrder()
        assertThat(KusiChartGate.style(sp, 1, 2, 3)).isNotEqualTo(KusiChartGate.style(sp, 1, 2, 4))
        assertThat(read).containsAtLeast(
            R.string.key_chart_time_frame, R.string.key_prediction_lines, R.string.key_show_graph_grid, R.string.key_highlight_basals,
            R.string.key_show_graph_temp_basal, R.string.key_show_graph_basal, R.string.key_show_graph_carbs, R.string.key_show_graph_bolus
        )
    }

    @Test
    fun `every preference the chart build reads is in the style`() {
        // source scan: a preference added to BgGraphBuilder or setupCharts must go into the style too, or its change waits a minute
        val sources = listOf("watchfaces/utils/BgGraphBuilder.kt", "watchfaces/utils/BaseWatchFace.kt").map { java.io.File("src/main/kotlin/app/aaps/wear/$it").readText() }
        val builder = sources[0]
        val setupCharts = sources[1].substringAfter("fun setupCharts() {").substringBefore("\n    }\n")
        val gate = java.io.File("src/main/kotlin/app/aaps/wear/kusi/KusiChartGate.kt").readText()
        val keys = (Regex("sp\\.get\\w+\\(R\\.string\\.(\\w+)").findAll(builder) + Regex("sp\\.get\\w+\\(R\\.string\\.(\\w+)").findAll(setupCharts)).map { it.groupValues[1] }.toSet()
        assertThat(keys).contains("key_chart_time_frame")
        assertThat(keys).contains("key_show_graph_grid")
        keys.forEach { assertThat(gate).contains("R.string.$it,") }
    }
}
