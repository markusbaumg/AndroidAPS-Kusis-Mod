package app.aaps.wear.kusi

import android.app.Application
import android.content.Context
import androidx.preference.PreferenceManager
import app.aaps.core.interfaces.rx.bus.RxBus
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.sharedPreferences.SP
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.shared.impl.sharedPreferences.SPImpl
import app.aaps.wear.AAPSLoggerTest
import app.aaps.wear.R
import app.aaps.wear.data.ComplicationData
import app.aaps.wear.data.ComplicationDataRepository
import app.aaps.wear.watchfaces.CustomWatchface
import app.aaps.wear.watchfaces.DigitalStyleWatchface
import app.aaps.wear.watchfaces.utils.BaseWatchFace
import app.aaps.wear.watchfaces.utils.SimpleUi
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.flowOf
import lecho.lib.hellocharts.model.LineChartData
import lecho.lib.hellocharts.view.LineChartView
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.RETURNS_MOCKS
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * KUSI: wear battery. The stock faces (DigitalStyle, Custom) rebuild their chart only for a change, through the real
 * face code: setDataFields() ends with setColor() -> setColorDark(), which called setupCharts() unconditionally.
 * A build is seen as a new [LineChartData] instance on the chart view (setupCharts assigns a new one each time).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w225dp-h225dp-round-xhdpi")
class KusiChartGateFaceTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val sp: SP = SPImpl(PreferenceManager.getDefaultSharedPreferences(context).also { it.edit().clear().commit() }, context)
    private var now = 1_699_999_981_000L // 1 s into a minute

    private fun bg(sgv: Double, timeStamp: Long) = EventData.SingleBg(
        dataset = 0, timeStamp = timeStamp, sgvString = sgv.toString(), glucoseUnits = "mg/dl", slopeArrow = "", delta = "", deltaDetailed = "",
        avgDelta = "", avgDeltaDetailed = "", sgvLevel = 0L, sgv = sgv, high = 180.0, low = 70.0, color = 0
    )

    private fun data(vararg sgv: Double) = ComplicationData(
        bgData = bg(sgv.last(), System.currentTimeMillis()),
        graphData = EventData.GraphData(ArrayList(sgv.mapIndexed { i, v -> bg(v, System.currentTimeMillis() - (sgv.size - i) * 5 * 60_000L) }))
    )

    private fun <F : BaseWatchFace> face(cls: Class<F>, data: ComplicationData): F = Robolectric.buildService(cls).get().also {
        it.sp = sp
        it.aapsLogger = AAPSLoggerTest()
        it.rxBus = mock<RxBus>()
        it.dateUtil = mock<DateUtil>(defaultAnswer = RETURNS_MOCKS)
        it.simpleUi = SimpleUi(context, sp, mock<DateUtil>())
        it.complicationDataRepository = mock<ComplicationDataRepository> { on { complicationData } doReturn flowOf(data) }
        (it as? CustomWatchface)?.context = context
        // the gate on a test clock
        BaseWatchFace::class.java.getDeclaredField("kusiChartGate").apply { isAccessible = true }.set(it, KusiChartGate { now })
        setData(it, data)
        it.renderToBitmap(450, 450)
    }

    private fun setData(face: BaseWatchFace, data: ComplicationData) =
        BaseWatchFace::class.java.getDeclaredField("complicationData").apply { isAccessible = true }.set(face, data)

    private fun chart(face: BaseWatchFace): LineChartData = face.layoutView!!.findViewById<LineChartView>(R.id.chart).lineChartData

    private fun `rebuilds only for a change`(face: BaseWatchFace) {
        val built = chart(face)
        // what every emission, minute tick and mode change does: the chart stays
        repeat(3) { face.setDataFields() }
        assertThat(chart(face)).isSameInstanceAs(built)

        // a new graph point
        setData(face, data(100.0, 105.0, 110.0))
        face.setDataFields()
        val withPoint = chart(face)
        assertThat(withPoint).isNotSameInstanceAs(built)
        face.setDataFields()
        assertThat(chart(face)).isSameInstanceAs(withPoint)

        // a chart preference
        sp.putBoolean(R.string.key_show_graph_grid, false)
        face.setDataFields()
        val withoutGrid = chart(face)
        assertThat(withoutGrid).isNotSameInstanceAs(withPoint)

        // the next minute: the "now" label and the window move on
        now += 60_000L
        face.setDataFields()
        assertThat(chart(face)).isNotSameInstanceAs(withoutGrid)
        val minute = chart(face)
        now += 58_000L // 59 s into that minute
        face.setDataFields()
        assertThat(chart(face)).isSameInstanceAs(minute)
    }

    @Test
    fun `the digital style face rebuilds its chart only for a change`() {
        `rebuilds only for a change`(face(DigitalStyleWatchface::class.java, data(100.0, 105.0)))
    }

    @Test
    fun `the custom watch face rebuilds its chart only for a change`() {
        `rebuilds only for a change`(face(CustomWatchface::class.java, data(100.0, 105.0)))
    }
}
