package app.aaps.kusi.calmhome.host

import app.aaps.core.interfaces.overview.graph.BgDataPoint
import app.aaps.core.interfaces.overview.graph.BgRange
import app.aaps.core.interfaces.overview.graph.BgType
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** C03: the one AAPS prediction the curve draws - UAM if the run has one, else COB from 5 g, else IOB. Never computed here. */
class ForecastLineTest {

    private fun line(type: BgType, vararg ts: Long) = ts.map { BgDataPoint(it, 7.0, BgRange.IN_RANGE, type) }
    private val iob = line(BgType.IOB_PREDICTION, 3, 1, 2)
    private val cob = line(BgType.COB_PREDICTION, 1, 2)
    private val uam = line(BgType.UAM_PREDICTION, 2, 1)
    private val zt = line(BgType.ZT_PREDICTION, 1)

    @Test
    fun `UAM wins whenever the run has one`() {
        assertThat((iob + cob + uam + zt).forecastLine(cobGrams = 30.0)).isEqualTo(uam.sortedBy { it.timestamp })
    }

    @Test
    fun `COB from 5 g, below that IOB`() {
        assertThat((iob + cob + zt).forecastLine(cobGrams = 6.0).map { it.type }.distinct()).containsExactly(BgType.COB_PREDICTION)
        assertThat((iob + cob + zt).forecastLine(cobGrams = 5.0).map { it.type }.distinct()).containsExactly(BgType.COB_PREDICTION)
        assertThat((iob + cob + zt).forecastLine(cobGrams = 3.0).map { it.type }.distinct()).containsExactly(BgType.IOB_PREDICTION)
        assertThat((iob + cob).forecastLine(cobGrams = null).map { it.type }.distinct()).containsExactly(BgType.IOB_PREDICTION)
    }

    @Test
    fun `sorted by time, empty without a prediction, never the zero-temp line`() {
        assertThat(iob.forecastLine(null).map { it.timestamp }).containsExactly(1L, 2L, 3L).inOrder()
        assertThat(zt.forecastLine(null)).isEmpty()
        assertThat(emptyList<BgDataPoint>().forecastLine(10.0)).isEmpty()
    }
}
