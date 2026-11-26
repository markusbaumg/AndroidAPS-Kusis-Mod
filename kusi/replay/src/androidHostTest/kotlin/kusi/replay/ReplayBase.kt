package kusi.replay

import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.GV
import app.aaps.core.data.model.SourceSensor
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.aps.AutoIsfFactors
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.aps.GlucoseStatusAutoIsf
import app.aaps.core.interfaces.bgQualityCheck.BgQualityCheck
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.DoubleKey
import app.aaps.core.keys.IntKey
import app.aaps.core.objects.extensions.pureProfileFromJson
import app.aaps.core.objects.profile.ProfileSealed
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.plugins.aps.openAPSAutoISF.GlucoseStatusCalculatorAutoIsf
import app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin
import app.aaps.plugins.main.iob.iobCobCalculator.data.AutosensDataStoreObject
import app.aaps.shared.tests.TestBaseWithProfile
import kotlinx.coroutines.runBlocking
import kusi.reference321.AIV
import kusi.reference321.AutoIsf321
import kusi.reference321.Bucketing321
import kusi.reference321.DeltaCalculator321
import kusi.reference321.Env321
import kusi.reference321.GlucoseStatusCalculatorAutoIsf321
import org.junit.jupiter.api.BeforeEach
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kusi.reference321.BooleanKey as RefBooleanKey
import kusi.reference321.DoubleKey as RefDoubleKey
import kusi.reference321.IntKey as RefIntKey
import kusi.reference321.Profile as RefProfile

/**
 * The AutoISF settings of a comparison. The same values go to the port (mocked preferences) and to the
 * 3.2.1 reference (shim preferences). They are example values to make every factor do something; they are
 * NOT the owner's settings.
 */
data class AutoIsfSettings(
    val weightsOn: Boolean = true,
    val autoIsfMin: Double = 0.5,
    val autoIsfMax: Double = 2.0,
    val bgAccelWeight: Double = 0.1,
    val bgBrakeWeight: Double = 0.1,
    val ppWeight: Double = 0.02,
    val lowBgWeight: Double = 0.3,
    val highBgWeight: Double = 0.3,
    val duraWeight: Double = 0.5,
    val autosensMax: Double = 1.2,
    val highTtRaisesSens: Boolean = false,
    val lowTtLowersSens: Boolean = false,
    /** mg/dL. The port stores mg/dL (Int); 3.4 stores user units. */
    val halfBasalExerciseTargetMgdl: Int = 160,
    /** Port only (new setting): shortest parabola on 1 minute data. 10 is what 3.2.1 has fixed. */
    val parabolaMinMinutes: Int = 10,
    /** Port only (new setting): fit the parabola on UKF-smoothed readings. Off is what 3.2.1 does. */
    val parabolaSmoothed: Boolean = false
)

/** What one side (port or reference) made of the same readings. */
data class Side(
    val gs: GlucoseStatusAutoIsf?,
    val acceIsf: Double,
    val bgIsf: Double,
    val ppIsf: Double,
    val duraIsf: Double,
    val variableSens: Double
)

class Step(val time: Long, val port: Side, val ref: Side)

/** A value that is compared between port and reference, with its name in the tables. */
class Field(val name: String, val of: (Side) -> Double)

val GLUCOSE_FIELDS = listOf(
    Field("glucose") { it.gs!!.glucose },
    Field("delta") { it.gs!!.delta },
    Field("shortAvgDelta") { it.gs!!.shortAvgDelta },
    Field("longAvgDelta") { it.gs!!.longAvgDelta }
)
val PARABOLA_FIELDS = listOf(
    Field("parabolaMinutes") { it.gs!!.parabolaMinutes },
    Field("a0") { it.gs!!.a0 },
    Field("a1") { it.gs!!.a1 },
    Field("a2") { it.gs!!.a2 },
    Field("bgAcceleration") { it.gs!!.bgAcceleration },
    Field("corrSqu") { it.gs!!.corrSqu }
)
val DURA_FIELDS = listOf(
    Field("duraISFminutes") { it.gs!!.duraISFminutes },
    Field("duraISFaverage") { it.gs!!.duraISFaverage }
)
val FACTOR_FIELDS = listOf(
    Field("acce_ISF") { it.acceIsf },
    Field("bg_ISF") { it.bgIsf },
    Field("pp_ISF") { it.ppIsf },
    Field("dura_ISF") { it.duraIsf },
    Field("variable_sens") { it.variableSens }
)
val ALL_FIELDS = GLUCOSE_FIELDS + PARABOLA_FIELDS + DURA_FIELDS + FACTOR_FIELDS

/**
 * Runs the same CGM readings through the port and through the 3.2.1 reference copies.
 *
 * Port side, all real production classes: `AutosensDataStoreObject.createBucketedData` (bucketed data and
 * statusData) -> `GlucoseStatusCalculatorAutoIsf` -> `OpenAPSAutoISFPlugin.autoISF()`. The store lives as
 * long as the test, like in the app, where the 5 minute grid anchor survives every calculation.
 *
 * Reference side: [Bucketing321] (a new one per reading: 3.4 re-anchors the grid on every reading) ->
 * [GlucoseStatusCalculatorAutoIsf321] -> [AutoIsf321].autoISF().
 *
 * Not covered: smoothing. Both sides run without a smoothing plugin, so `recalculated` is the sensor value.
 * The UKF of 3.4 and of the port are different filters and are not compared here.
 */
abstract class ReplayBase : TestBaseWithProfile() {

    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var glucoseStatusProvider: GlucoseStatusProvider
    @Mock lateinit var bgQualityCheck: BgQualityCheck
    @Mock lateinit var constraintChecker: ConstraintsChecker

    /** The test logger prints every line; the bucketing writes one per bucket. */
    val quietLogger: AAPSLogger = mock()

    var sensor = SourceSensor.LIBRE_3
    var settings = AutoIsfSettings()

    // port
    lateinit var portStore: AutosensDataStoreObject
    lateinit var portCalculator: GlucoseStatusCalculatorAutoIsf
    lateinit var portDetermineBasal: DetermineBasalAutoISF
    lateinit var portPlugin: OpenAPSAutoISFPlugin
    lateinit var portProfile: ProfileSealed.Pure

    // reference 3.2.1
    lateinit var refEnv: Env321
    lateinit var refCalculator: GlucoseStatusCalculatorAutoIsf321
    lateinit var refAutoIsf: AutoIsf321
    private val refIobCobCalculator: IobCobCalculator = mock()
    private val refAds: AutosensDataStore = mock()
    private var refBucketed: MutableList<InMemoryGlucoseValue>? = null
    private var refReadings: List<GV> = emptyList()
    private var portNow = 0L

    private val factorsField = OpenAPSAutoISFPlugin::class.java.getDeclaredField("autoIsfFactors").apply { isAccessible = true }

    /** Profile in mg/dL so that no unit conversion takes part: ISF 50, target 100, basal 1.0, IC 10. */
    open val profileJson =
        "{\"carbratio\":[{\"time\":\"00:00\",\"value\":\"10\"}],\"carbs_hr\":\"20\",\"delay\":\"20\"," +
            "\"sens\":[{\"time\":\"00:00\",\"value\":\"50\"}],\"timezone\":\"UTC\",\"basal\":[{\"time\":\"00:00\",\"value\":\"1\"}]," +
            "\"target_low\":[{\"time\":\"00:00\",\"value\":\"100\"}],\"target_high\":[{\"time\":\"00:00\",\"value\":\"100\"}]," +
            "\"startDate\":\"1970-01-01T00:00:00.000Z\",\"units\":\"mg/dl\"}"

    @BeforeEach
    fun setUpHarness() {
        whenever(dateUtil.now()).thenAnswer { portNow }
        portNow = SeriesGenerator.END
        portProfile = ProfileSealed.Pure(pureProfileFromJson(profileJson, dateUtil)!!, activePlugin)

        portStore = AutosensDataStoreObject()
        whenever(iobCobCalculator.ads).thenAnswer { portStore }
        portCalculator = GlucoseStatusCalculatorAutoIsf(quietLogger, iobCobCalculator, dateUtil, deltaCalculator, preferences)
        portDetermineBasal = DetermineBasalAutoISF(profileUtil, preferences)
        portPlugin = OpenAPSAutoISFPlugin(
            quietLogger, rxBus, constraintChecker, rh, profileFunction, profileUtil, config, activePlugin,
            iobCobCalculator, hardLimits, preferences, dateUtil, processedTbrEbData, persistenceLayer, glucoseStatusProvider,
            bgQualityCheck, notificationManager, portDetermineBasal, portCalculator, { apsResultProvider() }, ch
        )

        refEnv = Env321()
        whenever(refIobCobCalculator.ads).thenReturn(refAds)
        whenever(refAds.getBucketedDataTableCopy()).thenAnswer { refBucketed?.toMutableList() }
        whenever(refAds.getBgReadingsDataTableCopy()).thenAnswer { refReadings.toMutableList() }
        val refDateUtil = mock<app.aaps.core.interfaces.utils.DateUtil>()
        whenever(refDateUtil.now()).thenAnswer { refEnv.nowMillis }
        refCalculator = GlucoseStatusCalculatorAutoIsf321(quietLogger, refIobCobCalculator, refDateUtil, DeltaCalculator321(quietLogger))
        refCalculator.preferences = refEnv.preferences
        refAutoIsf = AutoIsf321(refEnv)

        applySettings(settings)
        setTempTarget(null)
    }

    /** The same settings for both sides. */
    fun applySettings(s: AutoIsfSettings) {
        settings = s
        whenever(preferences.get(BooleanKey.ApsUseAutoIsfWeights)).thenReturn(s.weightsOn)
        whenever(preferences.get(DoubleKey.ApsAutoIsfMin)).thenReturn(s.autoIsfMin)
        whenever(preferences.get(DoubleKey.ApsAutoIsfMax)).thenReturn(s.autoIsfMax)
        whenever(preferences.get(DoubleKey.ApsAutoIsfBgAccelWeight)).thenReturn(s.bgAccelWeight)
        whenever(preferences.get(DoubleKey.ApsAutoIsfBgBrakeWeight)).thenReturn(s.bgBrakeWeight)
        whenever(preferences.get(DoubleKey.ApsAutoIsfPpWeight)).thenReturn(s.ppWeight)
        whenever(preferences.get(DoubleKey.ApsAutoIsfLowBgWeight)).thenReturn(s.lowBgWeight)
        whenever(preferences.get(DoubleKey.ApsAutoIsfHighBgWeight)).thenReturn(s.highBgWeight)
        whenever(preferences.get(DoubleKey.ApsAutoIsfDuraWeight)).thenReturn(s.duraWeight)
        whenever(preferences.get(DoubleKey.AutosensMax)).thenReturn(s.autosensMax)
        whenever(preferences.get(BooleanKey.ApsAutoIsfHighTtRaisesSens)).thenReturn(s.highTtRaisesSens)
        whenever(preferences.get(BooleanKey.ApsAutoIsfLowTtLowersSens)).thenReturn(s.lowTtLowersSens)
        whenever(preferences.get(IntKey.ApsAutoIsfHalfBasalExerciseTarget)).thenReturn(s.halfBasalExerciseTargetMgdl)
        whenever(preferences.get(IntKey.ApsAutoIsfParabolaMinMinutes)).thenReturn(s.parabolaMinMinutes)
        whenever(preferences.get(BooleanKey.ApsAutoIsfParabolaSmoothed)).thenReturn(s.parabolaSmoothed)

        val p = refEnv.preferences
        p.put(RefBooleanKey.ApsUseAutoIsfWeights, s.weightsOn)
        p.put(RefDoubleKey.ApsAutoIsfMin, s.autoIsfMin)
        p.put(RefDoubleKey.ApsAutoIsfMax, s.autoIsfMax)
        p.put(RefDoubleKey.ApsAutoIsfBgAccelWeight, s.bgAccelWeight)
        p.put(RefDoubleKey.ApsAutoIsfBgBrakeWeight, s.bgBrakeWeight)
        p.put(RefDoubleKey.ApsAutoIsfPpWeight, s.ppWeight)
        p.put(RefDoubleKey.ApsAutoIsfLowBgWeight, s.lowBgWeight)
        p.put(RefDoubleKey.ApsAutoIsfHighBgWeight, s.highBgWeight)
        p.put(RefDoubleKey.ApsAutoIsfDuraWeight, s.duraWeight)
        p.put(RefDoubleKey.AutosensMax, s.autosensMax)
        p.put(RefBooleanKey.ApsAutoIsfHighTtRaisesSens, s.highTtRaisesSens)
        p.put(RefBooleanKey.ApsAutoIsfLowTtLowersSens, s.lowTtLowersSens)
        p.put(RefIntKey.ApsAutoIsfIobThPercent, 100)
        // no activity detected, as stored by a 3.2.1 run without steps
        p.put(RefDoubleKey.ActivityMonitorRatio, 1.0)
        p.put(RefBooleanKey.ActivityMonitorStepsActive, false)
        p.put(RefBooleanKey.ActivityMonitorStepsInactive, false)
        refEnv.halfBasalExerciseTargetUserUnits = s.halfBasalExerciseTargetMgdl.toDouble()
    }

    /** A running temp target in mg/dL for both sides, or none. */
    fun setTempTarget(targetMgdl: Double?) {
        refEnv.tempTargetMgdl = targetMgdl
        val tt = targetMgdl?.let { TT(timestamp = 0L, reason = TT.Reason.CUSTOM, highTarget = it, lowTarget = it, duration = Long.MAX_VALUE / 2) }
        runBlocking { whenever(persistenceLayer.getTemporaryTargetActiveAt(any())).thenReturn(tt) }
    }

    fun gv(reading: Reading) =
        GV(timestamp = reading.timestamp, value = reading.value, raw = 0.0, noise = 0.0, trendArrow = TrendArrow.FLAT, sourceSensor = sensor)

    /** Glucose status of the port for these readings (newest first). The loop runs 20 s after the newest one. */
    fun portGlucoseStatus(readings: List<GV>): GlucoseStatusAutoIsf? {
        portNow = readings[0].timestamp + 20_000L
        portStore.bgReadings = readings
        portStore.createBucketedData(quietLogger, dateUtil)
        return portCalculator.getGlucoseStatusData(false)
    }

    /** Glucose status of 3.2.1 for these readings (newest first). */
    fun referenceGlucoseStatus(readings: List<GV>): GlucoseStatusAutoIsf? {
        refEnv.nowMillis = readings[0].timestamp + 20_000L
        val bucketing = Bucketing321()
        bucketing.bgReadings = readings
        bucketing.createBucketedData(quietLogger, dateUtil)
        refBucketed = bucketing.bucketedData
        refReadings = readings
        return if (refBucketed == null) null else refCalculator.getGlucoseStatusData(false)
    }

    /**
     * autoISF() of the port on the glucose status its own calculator makes from the store.
     * The factors are private in the plugin; they are read by reflection and reset first, as invoke() does.
     */
    fun portAutoIsf(gs: GlucoseStatusAutoIsf?, autosensRatio: Double = 1.0, activity: ActivityState = ActivityState()): Side {
        factorsField.set(portPlugin, AutoIsfFactors(acceIsf = 1.0, bgIsf = 1.0, ppIsf = 1.0, duraIsf = 1.0, finalIsf = 1.0))
        val sens = runBlocking { portPlugin.autoISF(portProfile, autosensRatio, activity) }
        val f = factorsField.get(portPlugin) as AutoIsfFactors
        return Side(gs, f.acceIsf!!, f.bgIsf!!, f.ppIsf!!, f.duraIsf!!, sens)
    }

    /** autoISF() of 3.2.1 on [gs], with the profile values of the port profile (mg/dL, so no conversion). */
    fun referenceAutoIsf(gs: GlucoseStatusAutoIsf?, autosensRatio: Double = 1.0, profile: RefProfile = referenceProfile()): Side {
        refEnv.glucoseStatusData = gs
        refEnv.autosensRatio = autosensRatio
        refAutoIsf.autoIsfValues = AIV()
        refAutoIsf.consoleError = mutableListOf()
        val sens = refAutoIsf.autoISF(profile)
        val v = refAutoIsf.autoIsfValues
        return Side(gs, v.acceIsf, v.bgIsf, v.ppIsf, v.duraIsf, sens)
    }

    fun referenceProfile(): RefProfile = object : RefProfile {
        override fun getProfileIsfMgdl(): Double = portProfile.getProfileIsfMgdl()
        override fun getTargetMgdl(): Double = portProfile.getTargetMgdl()
    }

    /** Feeds the scenario reading by reading to both sides and returns one [Step] per replayed reading. */
    fun replay(scenario: Scenario): List<Step> {
        val steps = ArrayList<Step>()
        val all = scenario.readings.map { gv(it) }
        for (i in all.indices) {
            if (all[i].timestamp < scenario.replayFrom) continue
            val readings = all.subList(0, i + 1).sortedByDescending { it.timestamp }
            val portGs = portGlucoseStatus(readings)
            val refGs = referenceGlucoseStatus(readings)
            steps += Step(readings[0].timestamp, portAutoIsf(portGs), referenceAutoIsf(refGs))
        }
        return steps
    }
}
