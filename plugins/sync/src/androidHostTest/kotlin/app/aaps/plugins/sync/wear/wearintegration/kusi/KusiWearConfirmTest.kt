package app.aaps.plugins.sync.wear.wearintegration.kusi

import app.aaps.core.data.iob.CobInfo
import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.BS
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.ICfg
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.data.pump.defs.PumpDescription
import app.aaps.core.data.pump.defs.PumpType
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.aps.GlucoseStatus
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.constraints.Constraint
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.EffectiveProfile
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.pump.PumpWithConcentration
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.core.keys.UnitDoubleKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.objects.constraints.ConstraintObject
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.io.File

/** KUSI: watch confirm screen. The phone's display-only confirm values, and that they never change the confirm. */
class KusiWearConfirmTest {

    private val now = 1_700_000_000_000L
    private fun bolus(insulin: Double = 1.0, carbs: Int = 20, offset: Int = 0, duration: Int = 0, notes: String = "") = BatchAction.Bolus(
        insulin = insulin, carbs = carbs, carbsTimeOffsetMinutes = offset, carbsDurationHours = duration, recordOnly = false, notes = notes, timestamp = 0L, iCfg = null
    )

    // ------------------------------------------------------------------ what is confirmed

    @Test
    fun `a bolus names its capped amount, the request and the bolusId`() {
        val t = KusiWearConfirm.treatment(EventData.ActionBolusConfirmed(42L), 42L, bolus(insulin = 6.0, carbs = 20), 5.0 to 20, null, now)!!
        assertThat(t.bolusId).isEqualTo(42L)
        assertThat(t.kind).isEqualTo(KusiConfirmInputs.KIND_BOLUS)
        assertThat(t.insulin).isEqualTo(5.0)
        assertThat(t.carbs).isEqualTo(20)
        assertThat(t.requestedInsulin).isEqualTo(6.0)
        assertThat(t.requestedCarbs).isEqualTo(20)
        assertThat(t.now).isEqualTo(now)
    }

    @Test
    fun `carbs come as a bolus confirm with 0 U, a carbs quick wizard with its name and extended carbs`() {
        val qw = bolus(insulin = 0.0, carbs = 30, notes = "Apfel").copy(eCarbsGrams = 20, eCarbsDelayMinutes = 30, eCarbsDurationHours = 2)
        val t = KusiWearConfirm.treatment(EventData.ActionBolusConfirmed(7L), 7L, qw, 0.0 to 30, null, now)!!
        assertThat(t.kind).isEqualTo(KusiConfirmInputs.KIND_CARBS)
        assertThat(t.label).isEqualTo("Apfel")
        assertThat(t.eCarbs).isEqualTo(20)
        assertThat(t.eCarbsDurationH).isEqualTo(2)
        assertThat(t.eCarbsOffsetMin).isEqualTo(30)
        assertThat(KusiWearConfirm.treatment(EventData.ActionBolusConfirmed(7L), 7L, bolus(insulin = 0.0, carbs = 30), 0.0 to 30, null, now)!!.eCarbs).isNull()
    }

    @Test
    fun `extended carbs carry start and duration`() {
        val t = KusiWearConfirm.treatment(EventData.ActionECarbsConfirmed(9L), 9L, bolus(insulin = 0.0, carbs = 40, offset = 30, duration = 3), 0.0 to 40, null, now)!!
        assertThat(t.kind).isEqualTo(KusiConfirmInputs.KIND_ECARBS)
        assertThat(t.carbs).isEqualTo(40)
        assertThat(t.carbsStart).isEqualTo(now + 30 * 60_000L)
        assertThat(t.carbsDurationH).isEqualTo(3)
    }

    @Test
    fun `the wizard takes the master's result, the total the watch shows`() {
        val wd = EventData.WizardDetail(
            totalInsulin = 3.8, unclampedInsulin = 3.85, carbs = 45, insulinFromBG = 0.0, insulinFromTrend = 0.0, insulinFromCOB = 0.0,
            insulinFromCarbs = 3.85, insulinFromBolusIOB = 0.0, insulinFromBasalIOB = 0.0, includeBolusIOB = true, includeBasalIOB = true,
            percentageCorrection = 100, cob = 0.0, tempTargetLabel = null, ic = 13.0, sens = 2.5, eCarbsGrams = 20, eCarbsDelayMinutes = 30,
            eCarbsDurationHours = 2, carbTimeMinutes = 15, alarm = true, maxBolus = 10.0, bolusStep = 0.05
        )
        val t = KusiWearConfirm.treatment(EventData.ActionWizardConfirmed(5L), 5L, null, null, wd, now)!!
        assertThat(t.kind).isEqualTo(KusiConfirmInputs.KIND_WIZARD)
        assertThat(t.insulin).isEqualTo(3.85)
        assertThat(t.carbs).isEqualTo(45)
        assertThat(t.requestedInsulin).isNull()
        assertThat(t.maxBolus).isEqualTo(10.0)
        assertThat(t.carbsDelayMin).isEqualTo(15)
        assertThat(t.carbsAlarm).isTrue()
        assertThat(t.eCarbs).isEqualTo(20)
        assertThat(t.eCarbsDurationH).isEqualTo(2)
        assertThat(t.eCarbsOffsetMin).isEqualTo(30)
        // without the master's result there is nothing to estimate
        assertThat(KusiWearConfirm.treatment(EventData.ActionWizardConfirmed(5L), 5L, null, null, null, now)).isNull()
    }

    @Test
    fun `nothing for other confirms or another id`() {
        assertThat(KusiWearConfirm.treatment(EventData.ActionTempTargetConfirmed(1L), 1L, null, null, null, now)).isNull()
        assertThat(KusiWearConfirm.treatment(EventData.RunningModeConfirmed(1L), 1L, null, null, null, now)).isNull()
        assertThat(KusiWearConfirm.treatment(EventData.ActionBolusConfirmed(2L), 1L, bolus(), 1.0 to 20, null, now)).isNull()
        assertThat(KusiWearConfirm.treatment(EventData.ActionBolusConfirmed(1L), 1L, null, null, null, now)).isNull()
    }

    @Test
    fun `negative carbs are clamped like the master does`() {
        assertThat(KusiWearConfirm.clampNegativeCarbs(20, 0) { error("not read") }).isEqualTo(20)
        assertThat(KusiWearConfirm.clampNegativeCarbs(-10, 15) { 30.0 }).isEqualTo(0)
        assertThat(KusiWearConfirm.clampNegativeCarbs(-10, 0) { 30.0 }).isEqualTo(-10)
        assertThat(KusiWearConfirm.clampNegativeCarbs(-40, 0) { 12.3 }).isEqualTo(-12)
    }

    @Test
    fun `delivery speed is known for Omnipod and Medtronic only`() {
        assertThat(KusiWearConfirm.bolusSecondsPerUnit(PumpType.OMNIPOD_DASH)).isEqualTo(40.0)
        assertThat(KusiWearConfirm.bolusSecondsPerUnit(PumpType.OMNIPOD_EROS)).isEqualTo(40.0)
        assertThat(KusiWearConfirm.bolusSecondsPerUnit(PumpType.MEDTRONIC_522_722)).isEqualTo(40.0)
        assertThat(KusiWearConfirm.bolusSecondsPerUnit(PumpType.DANA_RS)).isNull()
        assertThat(KusiWearConfirm.bolusSecondsPerUnit(null)).isNull()
    }

    // ------------------------------------------------------------------ reading the values

    private val logger: AAPSLogger = mock()
    private val config: Config = mock()
    private val dateUtil: DateUtil = mock { on { now() } doReturn now }
    private val profile: EffectiveProfile = mock {
        on { getProfileIsfMgdl() } doReturn 45.0
        on { getIc() } doReturn 13.0
        on { iCfg } doReturn ICfg("Fiasp", 55, 6.0, 1.0)
    }
    private val profileFunction: ProfileFunction = mock { on { getUnits() } doReturn GlucoseUnit.MMOL }
    private val profileUtil: ProfileUtil = mock { on { convertToMgdl(3.9, GlucoseUnit.MMOL) } doReturn 70.0 }
    private val preferences: Preferences = mock { on { get(UnitDoubleKey.OverviewLowMark) } doReturn 3.9 }
    private val ads: AutosensDataStore = mock { on { lastBg() } doReturn InMemoryGlucoseValue(timestamp = now - 120_000L, value = 115.0) }
    private val iobCobCalculator: IobCobCalculator = mock { on { ads } doReturn ads }
    private val glucoseStatus: GlucoseStatus = mock {
        on { delta } doReturn -3.0
        on { date } doReturn now - 120_000L
    }
    private val glucoseStatusProvider: GlucoseStatusProvider = mock { on { glucoseStatusData } doReturn glucoseStatus }
    private val trendCalculator: TrendCalculator = mock { on { getTrendArrow(any()) } doReturn TrendArrow.FORTY_FIVE_DOWN }
    private val persistenceLayer: PersistenceLayer = mock()
    private val constraintChecker: ConstraintsChecker = mock {
        on { applyBolusConstraints(any<Constraint<Double>>()) } doReturn ConstraintObject(5.0, mock())
        on { applyCarbsConstraints(any<Constraint<Int>>()) } doReturn ConstraintObject(20, mock())
        on { getMaxBolusAllowed() } doReturn ConstraintObject(5.0, mock())
    }
    private val pump: PumpWithConcentration = mock { on { pumpDescription } doReturn PumpDescription().apply { pumpType = PumpType.OMNIPOD_DASH } }
    private val activePlugin: ActivePlugin = mock { on { activePump } doReturn pump }

    private fun sut() = KusiWearConfirm(
        logger, config, dateUtil, profileFunction, profileUtil, preferences, iobCobCalculator, glucoseStatusProvider, trendCalculator,
        persistenceLayer, constraintChecker, activePlugin
    )

    private suspend fun stubMeasurements() {
        whenever(profileFunction.getProfile()).thenReturn(profile)
        whenever(iobCobCalculator.calculateIobFromBolus()).thenReturn(IobTotal(time = now, iob = 1.0))
        whenever(iobCobCalculator.calculateIobFromTempBasalsIncludingConvertedExtended()).thenReturn(IobTotal(time = now, basaliob = 0.2))
        whenever(iobCobCalculator.getCobInfo(any())).thenReturn(CobInfo(now, 12.0, 0.0))
        whenever(persistenceLayer.getNewestBolusOfType(BS.Type.NORMAL)).thenReturn(BS(timestamp = now - 42 * 60_000L, amount = 1.5, type = BS.Type.NORMAL, iCfg = ICfg("Fiasp", 55, 6.0, 1.0)))
    }

    @Test
    fun `a master reads the current values for the confirmed treatment`() = runTest {
        stubMeasurements()
        val i = sut().inputs(ActionProgress.Prepared(42L), EventData.ActionBolusConfirmed(42L), bolus(insulin = 6.0, carbs = 20))!!
        assertThat(i.bolusId).isEqualTo(42L)
        assertThat(i.insulin).isEqualTo(5.0)
        assertThat(i.requestedInsulin).isEqualTo(6.0)
        assertThat(i.unitsMgdl).isFalse()
        assertThat(i.bgMgdl).isEqualTo(115.0)
        assertThat(i.bgTimestamp).isEqualTo(now - 120_000L)
        assertThat(i.deltaMgdl).isEqualTo(-3.0)
        assertThat(i.arrow).isEqualTo(TrendArrow.FORTY_FIVE_DOWN.symbol)
        assertThat(i.lowMarkMgdl).isEqualTo(70.0)
        assertThat(i.isfMgdl).isEqualTo(45.0)
        assertThat(i.ic).isEqualTo(13.0)
        assertThat(i.iobNow!!).isWithin(1e-9).of(1.2)
        assertThat(i.cobNow).isEqualTo(12.0)
        assertThat(i.secondsPerUnit).isEqualTo(40.0)
        assertThat(i.insulinPeakMin).isEqualTo(55)
        assertThat(i.lastBolusAt).isEqualTo(now - 42 * 60_000L)
        assertThat(i.lastBolusAmount).isEqualTo(1.5)
        assertThat(i.maxBolus).isEqualTo(5.0)
    }

    @Test
    fun `the plain profile ISF is read, never AutoISF's`() = runTest {
        stubMeasurements()
        sut().inputs(ActionProgress.Prepared(42L), EventData.ActionBolusConfirmed(42L), bolus())
        verify(profile).getProfileIsfMgdl()
        verify(profile, never()).getIsfMgdl(any())
    }

    @Test
    fun `a missing value leaves only its row out`() = runTest {
        stubMeasurements()
        whenever(profileFunction.getProfile()).thenThrow(IllegalStateException("no profile"))
        whenever(glucoseStatusProvider.glucoseStatusData).thenReturn(null)
        val i = sut().inputs(ActionProgress.Prepared(42L), EventData.ActionBolusConfirmed(42L), bolus())!!
        assertThat(i.isfMgdl).isNull()
        assertThat(i.ic).isNull()
        assertThat(i.deltaMgdl).isNull()
        assertThat(i.bgMgdl).isEqualTo(115.0)
        assertThat(i.iobNow).isNotNull()
    }

    @Test
    fun `an old delta does not belong to the newest reading`() = runTest {
        stubMeasurements()
        whenever(glucoseStatus.date).thenReturn(now - 10 * 60_000L)
        assertThat(sut().inputs(ActionProgress.Prepared(42L), EventData.ActionBolusConfirmed(42L), bolus())!!.deltaMgdl).isNull()
    }

    @Test
    fun `a client sends nothing and reads nothing`() = runTest {
        whenever(config.AAPSCLIENT).thenReturn(true)
        assertThat(sut().inputs(ActionProgress.Prepared(42L), EventData.ActionBolusConfirmed(42L), bolus())).isNull()
        verifyNoInteractions(constraintChecker, iobCobCalculator, profileFunction, persistenceLayer)
    }

    @Test
    fun `a failure gives no values instead of no confirm`() = runTest {
        whenever(constraintChecker.applyBolusConstraints(any<Constraint<Double>>())).thenThrow(IllegalStateException("boom"))
        assertThat(sut().inputs(ActionProgress.Prepared(42L), EventData.ActionBolusConfirmed(42L), bolus())).isNull()
    }

    // ------------------------------------------------------------------ the confirm always reaches the watch

    private fun confirmWith(k: KusiConfirmInputs?) = EventData.ConfirmAction(
        "Bolus", message = "", returnCommand = EventData.ActionBolusConfirmed(42L),
        lines = listOf(EventData.ConfirmActionLine("INSULIN", "Bolus 5.00 U")), kusiConfirm = k
    )

    @Test
    fun `an unfiltered NaN would cost the whole stock confirm`() {
        // why the filter exists: the phone encodes with the default Json, which refuses NaN / Infinity
        val raw = KusiConfirmInputs(bolusId = 42L, kind = KusiConfirmInputs.KIND_BOLUS, insulin = 5.0, cobNow = Double.NaN)
        assertThrows<SerializationException> { confirmWith(raw).serialize() }
    }

    @Test
    fun `non-finite values leave only their rows out and the stock confirm still round-trips`() = runTest {
        stubMeasurements()
        whenever(iobCobCalculator.getCobInfo(any())).thenReturn(CobInfo(now, Double.NaN, 0.0))
        whenever(profile.getProfileIsfMgdl()).thenReturn(Double.NaN)
        whenever(profile.getIc()).thenReturn(Double.POSITIVE_INFINITY)
        whenever(glucoseStatus.delta).thenReturn(Double.NEGATIVE_INFINITY)
        whenever(persistenceLayer.getNewestBolusOfType(BS.Type.NORMAL)).thenReturn(BS(timestamp = now - 60_000L, amount = Double.NaN, type = BS.Type.NORMAL, iCfg = ICfg("Fiasp", 55, 6.0, 1.0)))
        // a NaN IOB makes Round.roundTo throw: that value is dropped by orNull
        whenever(iobCobCalculator.calculateIobFromBolus()).thenReturn(IobTotal(time = now, iob = Double.NaN))

        val i = sut().inputs(ActionProgress.Prepared(42L), EventData.ActionBolusConfirmed(42L), bolus(insulin = 6.0, carbs = 20))!!
        assertThat(i.cobNow).isNull()
        assertThat(i.isfMgdl).isNull()
        assertThat(i.ic).isNull()
        assertThat(i.deltaMgdl).isNull()
        assertThat(i.lastBolusAmount).isNull()
        assertThat(i.iobNow).isNull()
        // the finite values stay
        assertThat(i.insulin).isEqualTo(5.0)
        assertThat(i.bgMgdl).isEqualTo(115.0)
        assertThat(i.maxBolus).isEqualTo(5.0)

        val back = EventData.deserialize(confirmWith(i).serialize()) as EventData.ConfirmAction
        assertThat(back.returnCommand).isEqualTo(EventData.ActionBolusConfirmed(42L))
        assertThat(back.lines).isEqualTo(confirmWith(null).lines)
        assertThat(back.kusiConfirm).isEqualTo(i)
    }

    @Test
    fun `finite covers every Double of the inputs`() {
        // set every Double field (also one added later) to NaN, behind the constructor's back
        val k = KusiConfirmInputs(bolusId = 42L, kind = KusiConfirmInputs.KIND_BOLUS, insulin = 1.0)
        val doubles = KusiConfirmInputs::class.java.declaredFields.filter { (it.type == Double::class.javaObjectType || it.type == Double::class.javaPrimitiveType) && it.name != "insulin" }
        assertThat(doubles.map { it.name }).containsAtLeast("iobNow", "cobNow", "deltaMgdl", "bgMgdl", "isfMgdl", "ic", "lowMarkMgdl", "lastBolusAmount", "maxBolus")
        doubles.forEach { it.isAccessible = true; it.set(k, Double.NaN) }

        val f = KusiWearConfirm.finite(k)!!
        doubles.forEach { assertThat(it.get(f)).isNull() }
        assertThat(EventData.deserialize(confirmWith(f).serialize())).isEqualTo(confirmWith(f))
        // a non-finite amount drops all values: the stock screen
        assertThat(KusiWearConfirm.finite(k.copy(insulin = Double.NaN))).isNull()
        assertThat(KusiWearConfirm.finite(k.copy(insulin = Double.POSITIVE_INFINITY))).isNull()
    }

    @Test
    fun `a non-finite offered dose sends the stock confirm without values`() = runTest {
        stubMeasurements()
        whenever(constraintChecker.applyBolusConstraints(any<Constraint<Double>>())).thenReturn(ConstraintObject(Double.NaN, mock()))
        assertThat(sut().inputs(ActionProgress.Prepared(42L), EventData.ActionBolusConfirmed(42L), bolus())).isNull()
    }

    @Test
    fun `the phone hooks keep the stock confirm and add the values`() {
        val src = File("src/androidMain/kotlin/app/aaps/plugins/sync/wear/wearintegration/DataHandlerMobile.kt").readText()
        assertThat(src).contains("kusiConfirm = kusiWearConfirm.inputs(progress, returnCommand(progress.id), kusiRequest), // KUSI: watch confirm screen")
        // the stock fields of the confirm are unchanged
        assertThat(src).contains("returnCommand = returnCommand(progress.id),\n                    lines = progress.lines.map { EventData.ConfirmActionLine(it.role.name, it.text) },")
        assertThat(src).contains("shipPrepared(batchExecutor.prepare(listOf(bolus), Sources.Wear, label), label, kusiRequest = bolus, returnCommand) // KUSI")
        // the request the watch bolus describes is the one sent to the master
        assertThat(src).contains(
            "insulin = command.insulin, carbs = command.carbs, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0,\n                        recordOnly = false, notes = \"\", timestamp = 0L, iCfg = null"
        )
        assertThat(src).contains(
            "kusiRequest = BatchAction.Bolus(insulin = command.insulin, carbs = command.carbs, carbsTimeOffsetMinutes = 0, carbsDurationHours = 0, recordOnly = false, notes = \"\", timestamp = 0L, iCfg = null) // KUSI"
        )
    }

    @Test
    fun `the confirm shows the newest reading, not the older 5-minute grid value`() = runTest {
        stubMeasurements()
        // grid value (mock above): 115 mg/dL, 2 minutes old. Newest reading: 131 mg/dL, 20 seconds old.
        whenever(ads.getStatusDataCopy()).thenReturn(
            mutableListOf(InMemoryGlucoseValue(timestamp = now - 20_000L, value = 131.0), InMemoryGlucoseValue(timestamp = now - 80_000L, value = 128.0))
        )
        val i = sut().inputs(ActionProgress.Prepared(42L), EventData.ActionBolusConfirmed(42L), bolus(insulin = 6.0, carbs = 20))!!
        assertThat(i.bgMgdl).isEqualTo(131.0)
        assertThat(i.bgTimestamp).isEqualTo(now - 20_000L)
    }

    @Test
    fun `without a newest-reading list the confirm falls back to the grid value`() = runTest {
        stubMeasurements()
        whenever(ads.getStatusDataCopy()).thenReturn(null)
        val i = sut().inputs(ActionProgress.Prepared(42L), EventData.ActionBolusConfirmed(42L), bolus(insulin = 6.0, carbs = 20))!!
        assertThat(i.bgMgdl).isEqualTo(115.0)
    }
}
