package kusi.replay

import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.GV
import app.aaps.core.data.model.SourceSensor
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.data.time.T
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.aps.GlucoseStatusAutoIsf
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import app.aaps.plugins.aps.openAPSAutoISF.GlucoseStatusCalculatorAutoIsf
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import kusi.reference321.DeltaCalculator321
import kusi.reference321.GlucoseStatusCalculatorAutoIsf321
import kusi.reference321.Preferences as RefPreferences
import kusi.reference321.BooleanKey as RefBooleanKey
import kusi.reference321.IntKey as RefIntKey
import kusi.reference321.LongKey as RefLongKey
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.whenever

/**
 * The upstream AutoISF 3.2.1 golden-value tests of `GlucoseStatusTestAutoIsf` that the port dropped:
 * `calculateValidLibreGlucoseStatusAutoIsf`, `calculateValidGlucoseStatusWith10mGap`,
 * `early15mGapShouldReturnNoFit` and `recentCalibrationShouldReturnNoFit`, with the upstream data and
 * expected values unchanged (upstream/3.4.2.6+aisf3.2.1, implementation/src/test/.../GlucoseStatusTestAutoIsf.kt).
 *
 * Each runs twice: on the 3.2.1 reference copy, where every upstream expectation must hold (this proves the
 * copy), and on the port. Where the port gives a different number, the test asserts the measured port number
 * and says why.
 */
class LibreGoldenTest : TestBaseWithProfile() {

    @Mock lateinit var autosensDataStore: AutosensDataStore

    private val newest = 1514766900000L
    private lateinit var refPreferences: RefPreferences

    @BeforeEach
    fun prepare() {
        whenever(dateUtil.now()).thenReturn(newest + T.mins(1).msecs())
        whenever(iobCobCalculator.ads).thenReturn(autosensDataStore)
        // AutoISF fork settings at their defaults: the original AutoISF
        whenever(preferences.get(IntKey.ApsAutoIsfParabolaMinMinutes)).thenReturn(10)
        whenever(preferences.get(BooleanKey.ApsAutoIsfParabolaSmoothed)).thenReturn(false)
        // upstream: calibration started 30 minutes ago and lasting 20 minutes, so it is over
        refPreferences = RefPreferences().apply {
            put(RefIntKey.FslCalibrationDuration, 20)
            put(RefLongKey.FslCalibrationStart, newest - T.mins(30).msecs())
            put(RefBooleanKey.FslCalibrationEnd, false)
        }
    }

    /** The 5 minute data goes to the source each side reads: bucketed data in 3.2.1, status data in the port. */
    private fun feed(bucketed: List<InMemoryGlucoseValue>, raw: List<GV>) {
        whenever(autosensDataStore.getBucketedDataTableCopy()).thenReturn(bucketed.toMutableList())
        whenever(autosensDataStore.getStatusDataCopy()).thenReturn(bucketed.toMutableList())
        whenever(autosensDataStore.getBgReadingsDataTableCopy()).thenReturn(raw)
    }

    private fun reference(): GlucoseStatusAutoIsf =
        GlucoseStatusCalculatorAutoIsf321(aapsLogger, iobCobCalculator, dateUtil, DeltaCalculator321(aapsLogger))
            .also { it.preferences = refPreferences }
            .getGlucoseStatusData(false)!!

    private fun port(): GlucoseStatusAutoIsf =
        GlucoseStatusCalculatorAutoIsf(aapsLogger, iobCobCalculator, dateUtil, deltaCalculator, preferences).getGlucoseStatusData(false)!!

    // ---- calculateValidLibreGlucoseStatusAutoIsf ----

    /** Upstream expectations, all but the two dura values. */
    private fun assertLibreParabolaAndDeltas(gs: GlucoseStatusAutoIsf) {
        assertThat(gs.glucose).isWithin(0.001).of(214.0)
        assertThat(gs.delta).isWithin(0.001).of(-2.0)
        assertThat(gs.shortAvgDelta).isWithin(0.001).of(-2.5) // -2 -2.5 -3 deltas are relative to current value
        assertThat(gs.longAvgDelta).isWithin(0.001).of(-2.0) // -2 -2 -2 -2
        assertThat(gs.date).isEqualTo(1514766900000L) // latest date
        assertThat(gs.parabolaMinutes).isWithin(0.1).of(14.0) // parabola size records in minutes
        assertThat(gs.deltaPl).isWithin(0.0001).of(-1.7157) // last delta
        assertThat(gs.deltaPn).isWithin(0.0001).of(0.4255) // next delta
        assertThat(gs.bgAcceleration).isWithin(0.0001).of(2.1413) // glucose acceleration
        assertThat(gs.a0).isWithin(0.1).of(113.7) //
        assertThat(gs.a1).isWithin(0.0001).of(-0.6451) //
        assertThat(gs.a2).isWithin(0.0001).of(1.0706) //
        assertThat(gs.corrSqu).isWithin(0.0006).of(0.9430) // parabola fit quality
    }

    @Test
    fun `calculateValidLibreGlucoseStatusAutoIsf on the 3_2_1 reference`() {
        feed(generateDummyBgData(), generateValidLibreData())
        val gs = reference()
        assertLibreParabolaAndDeltas(gs)
        assertThat(gs.duraISFminutes).isEqualTo(35.0) // plateau size records in minutes
        assertThat(gs.duraISFaverage).isWithin(0.1).of(221.5) // average during above time window
    }

    /**
     * Same glucose, deltas and parabola. dura_ISF differs: 3.2.1 measures the plateau on the 5 minute data
     * (214..228, 35 minutes), the port on the raw 1 minute readings whenever it fits on them (useRawFit:
     * Libre 2 is a trusted source and the readings are 1 minute apart). On the raw readings 114 .. 120 stay
     * within 5 % of their running average for 11 minutes, then 123 leaves the band.
     *
     * The upstream fixture's raw readings (113 .. 124) are not the series its buckets were made from
     * (214 .. 228), so the size of this difference says nothing about real data; it shows which data each
     * version measures dura on. [GlucoseStatusReplayTest] measures it on consistent series.
     */
    @Test
    fun `calculateValidLibreGlucoseStatusAutoIsf on the port`() {
        feed(generateDummyBgData(), generateValidLibreData())
        val gs = port()
        assertLibreParabolaAndDeltas(gs)
        assertThat(gs.duraISFminutes).isEqualTo(11.0) // 3.2.1: 35.0
        assertThat(gs.duraISFaverage).isWithin(0.0001).of(1394.0 / 12) // 116.1667; 3.2.1: 221.5
    }

    // ---- calculateValidGlucoseStatusWith10mGap ----

    private fun assert10mGap(gs: GlucoseStatusAutoIsf) {
        assertThat(gs.duraISFminutes).isEqualTo(35.0) // plateau size records in minutes
        assertThat(gs.duraISFaverage).isWithin(0.1).of(221.9) // average during above time window
        assertThat(gs.parabolaMinutes).isWithin(0.1).of(35.0) // parabola size records in minutes
        assertThat(gs.deltaPl).isWithin(0.1).of(-2.56) // last delta
        assertThat(gs.deltaPn).isWithin(0.1).of(-2.77) // next delta
        assertThat(gs.bgAcceleration).isWithin(0.01).of(-0.21) // glucose acceleration
        assertThat(gs.a0).isWithin(0.1).of(214.0) //
        assertThat(gs.a1).isWithin(0.0001).of(-2.6703) //
        assertThat(gs.a2).isWithin(0.0001).of(-0.1055) //
        assertThat(gs.corrSqu).isWithin(0.0001).of(0.9627) // parabola fit quality
    }

    @Test
    fun `calculateValidGlucoseStatusWith10mGap on the 3_2_1 reference`() {
        feed(generateValidBgDataWith10mGap(), generateDummyLibreData())
        assert10mGap(reference())
    }

    /** One raw reading only, so the port stays on the 5 minute data like 3.2.1: every upstream value holds. */
    @Test
    fun `calculateValidGlucoseStatusWith10mGap on the port`() {
        feed(generateValidBgDataWith10mGap(), generateDummyLibreData())
        assert10mGap(port())
    }

    // ---- early15mGapShouldReturnNoFit ----

    @Test
    fun `early15mGapShouldReturnNoFit on the 3_2_1 reference`() {
        feed(generateValidBgDataWith15mGap(), generateDummyLibreData())
        assertThat(reference().corrSqu).isWithin(0.001).of(0.0)
    }

    @Test
    fun `early15mGapShouldReturnNoFit on the port`() {
        feed(generateValidBgDataWith15mGap(), generateDummyLibreData())
        assertThat(port().corrSqu).isWithin(0.001).of(0.0)
    }

    // ---- recentCalibrationShouldReturnNoFit ----

    @Test
    fun `recentCalibrationShouldReturnNoFit on the 3_2_1 reference`() {
        refPreferences.put(RefLongKey.FslCalibrationStart, newest - T.mins(10).msecs())
        feed(generateDummyBgData(), generateValidLibreData())
        assertThat(reference().corrSqu).isWithin(0.001).of(0.0) // parabola fit quality
    }

    /**
     * Does not apply to the port: it removed the Libre calibration feature (commit e1969ebecf), so there is
     * no calibration that could stop the fit. The port fits as without calibration.
     */
    @Test
    fun `recentCalibrationShouldReturnNoFit does not apply to the port, it always fits`() {
        feed(generateDummyBgData(), generateValidLibreData())
        assertThat(port().corrSqu).isWithin(0.0006).of(0.9430)
    }

    // ---- upstream data, unchanged ----

    private fun generateValidBgDataWith10mGap(): MutableList<InMemoryGlucoseValue> {
        val list: MutableList<InMemoryGlucoseValue> = ArrayList()
        list.add(InMemoryGlucoseValue(value = 214.0, timestamp = 1514766900000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 216.0, timestamp = 1514766600000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        //st.add(InMemoryGlucoseValue(value = 219.0, timestamp = 1514766300000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 223.0, timestamp = 1514766000000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 222.0, timestamp = 1514765700000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 224.0, timestamp = 1514765400000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 226.0, timestamp = 1514765100000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 228.0, timestamp = 1514764800000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        return list
    }

    private fun generateValidBgDataWith15mGap(): MutableList<InMemoryGlucoseValue> {
        val list: MutableList<InMemoryGlucoseValue> = ArrayList()
        list.add(InMemoryGlucoseValue(value = 214.0, timestamp = 1514766900000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 216.0, timestamp = 1514766600000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        //st.add(InMemoryGlucoseValue(value = 219.0, timestamp = 1514766300000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        //st.add(InMemoryGlucoseValue(value = 223.0, timestamp = 1514766000000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 222.0, timestamp = 1514765700000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 224.0, timestamp = 1514765400000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 226.0, timestamp = 1514765100000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        list.add(InMemoryGlucoseValue(value = 228.0, timestamp = 1514764800000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        return list
    }

    private fun generateDummyBgData(): MutableList<InMemoryGlucoseValue> {
        val list: MutableList<InMemoryGlucoseValue> = ArrayList()
        list.add(InMemoryGlucoseValue(value = 214.0, timestamp = 1514766900000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        list.add(InMemoryGlucoseValue(value = 216.0, timestamp = 1514766600000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        list.add(InMemoryGlucoseValue(value = 219.0, timestamp = 1514766300000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        list.add(InMemoryGlucoseValue(value = 223.0, timestamp = 1514766000000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        list.add(InMemoryGlucoseValue(value = 222.0, timestamp = 1514765700000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        list.add(InMemoryGlucoseValue(value = 224.0, timestamp = 1514765400000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        list.add(InMemoryGlucoseValue(value = 226.0, timestamp = 1514765100000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        list.add(InMemoryGlucoseValue(value = 228.0, timestamp = 1514764800000, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        return list
    }

    private fun generateValidLibreData(): MutableList<GV> {
        val origData: MutableList<GV> = ArrayList()
        origData.add(GV(value = 114.0, timestamp = 1514766900000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 113.0, timestamp = 1514766840000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 114.0, timestamp = 1514766780000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 116.0, timestamp = 1514766720000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 114.0, timestamp = 1514766660000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 116.0, timestamp = 1514766600000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 116.0, timestamp = 1514766540000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 117.0, timestamp = 1514766480000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 118.0, timestamp = 1514766420000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 117.0, timestamp = 1514766360000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 119.0, timestamp = 1514766300000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 120.0, timestamp = 1514766240000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 123.0, timestamp = 1514766180000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 122.0, timestamp = 1514766120000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 124.0, timestamp = 1514766060000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        origData.add(GV(value = 123.0, timestamp = 1514766000000, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.LIBRE_2))
        return origData
    }

    private fun generateDummyLibreData(): MutableList<GV> {
        val origData: MutableList<GV> = ArrayList()
        origData.add(GV(timestamp = 1514766900000, value = 214.0, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = SourceSensor.UNKNOWN))
        return origData
    }
}
