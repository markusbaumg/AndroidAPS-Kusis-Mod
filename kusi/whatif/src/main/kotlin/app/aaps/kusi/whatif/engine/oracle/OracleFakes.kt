package app.aaps.kusi.whatif.engine.oracle

import app.aaps.core.data.model.EPS
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.ICfg
import app.aaps.core.data.model.SC
import app.aaps.core.data.model.TB
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.data.Block
import app.aaps.core.data.model.data.TargetBlock
import app.aaps.core.data.pump.defs.PumpDescription
import app.aaps.core.interfaces.aps.APS
import app.aaps.core.interfaces.aps.APSResult
import app.aaps.core.interfaces.aps.AutosensData
import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.RT
import app.aaps.core.interfaces.automation.AutomationStateInterface
import app.aaps.core.interfaces.bgQualityCheck.BgQualityCheck
import app.aaps.core.interfaces.constraints.Constraint
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.db.ProcessedTbrEbData
import app.aaps.core.interfaces.insulin.ConcentrationHelper
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.EffectiveProfile
import app.aaps.core.interfaces.profile.Profile
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.pump.PumpRate
import app.aaps.core.interfaces.pump.PumpWithConcentration
import app.aaps.core.interfaces.rx.bus.RxBus
import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.objects.constraints.ConstraintObject
import app.aaps.core.objects.profile.ProfileSealed
import app.aaps.kusi.whatif.engine.fakes.ClampHardLimits
import app.aaps.kusi.whatif.engine.fakes.strict
import java.lang.reflect.Proxy

/**
 * The fakes of route B (DESIGN 4.4): every dependency the real invoke() touches, answered from one
 * [OracleRun]. Test oracle only; route A never uses these.
 */
internal class OracleFakes(private val logger: AAPSLogger, private val run: () -> OracleRun) {

    private fun <T : Comparable<T>> c(v: T): Constraint<T> = ConstraintObject(v, logger)

    /** checkHardLimits passes: the stored values were accepted on the phone. */
    val hardLimits: HardLimits = object : HardLimits by ClampHardLimits() {
        override fun checkHardLimits(value: Double, valueName: Int, lowLimit: Double, highLimit: Double) = true
        override fun checkHardLimits(value: Double, valueName: TextRef, lowLimit: Double, highLimit: Double) = true
        override fun checkHardLimits(value: Double, valueName: TextRef, limits: ClosedFloatingPointRange<Double>) = true
        override fun checkHardLimits(value: Double, valueName: Int, limits: ClosedFloatingPointRange<Double>) = true
        override fun diaRange() = 5.0..9.0
        override fun icRange() = 2.0..100.0
        override fun maxBasal() = 10.0
    }

    /** The active APS as ProfileSealed sees it: no dynamic ISF or IC, so ISF and IC come from the blocks (= the stored values). */
    private val aps: APS = object : APS by strict<APS>() {
        override fun usingDynamicIsf() = false
        override fun supportsDynamicIc() = false
    }

    /**
     * A real ProfileSealed.EPS, as on the phone: invoke() takes profile_percentage from it (originalPercentage, else
     * 100), so the stored profile_percentage reaches the glue (iobTH_reduction_ratio). One 24 h block per value, in
     * mg/dL: ISF = stored sens, IC = stored carb_ratio, basal = stored max_daily_basal; the target block is placed so
     * that invoke() reads back exactly the stored min_bg, max_bg (rounded to 0.1) and target_bg.
     */
    private fun profileOf(r: OracleRun): EffectiveProfile {
        val p = r.input.profile
        val day = 24 * 3_600_000L
        val mid = (p.min_bg + p.max_bg) / 2
        val eps = EPS(
            timestamp = r.input.timestamp, basalBlocks = listOf(Block(day, p.max_daily_basal)), isfBlocks = listOf(Block(day, p.sens)),
            icBlocks = listOf(Block(day, p.carb_ratio)), targetBlocks = listOf(TargetBlock(day, p.target_bg + (p.min_bg - mid), p.target_bg + (p.max_bg - mid))),
            glucoseUnit = GlucoseUnit.MGDL, originalProfileName = "oracle", originalCustomizedName = "oracle", originalTimeshift = 0L,
            originalPercentage = p.profile_percentage, originalDuration = 0L, originalEnd = 0L, iCfg = ICfg("oracle", 6 * 3_600_000L, 45 * 60_000L)
        )
        return ProfileSealed.EPS(eps, activePlugin)
    }

    val profileFunction: ProfileFunction = object : ProfileFunction by strict<ProfileFunction>() {
        override suspend fun getProfile(): EffectiveProfile = profileOf(run())
        override fun getUnits() = if (run().input.profile.out_units == "mmol/L") GlucoseUnit.MMOL else GlucoseUnit.MGDL
    }

    private val pump = object : PumpWithConcentration by strict<PumpWithConcentration>() {
        override val baseBasalRate: PumpRate get() = PumpRate(run().input.profile.current_basal)
        override fun setNeutralTempAtFullHour() = run().input.profile.skip_neutral_temps
        override val pumpDescription: PumpDescription get() = PumpDescription().also { it.bolusStep = run().input.profile.bolus_increment }
    }

    val activePlugin: ActivePlugin = object : ActivePlugin by strict<ActivePlugin>() {
        override val activePump: PumpWithConcentration get() = pump
        override val activeAPS: APS get() = aps
    }

    /** U100. */
    val concentration: ConcentrationHelper = object : ConcentrationHelper by strict<ConcentrationHelper>() {
        override fun fromPump(rate: PumpRate): Double = rate.cU
    }

    val constraints: ConstraintsChecker = object : ConstraintsChecker by strict<ConstraintsChecker>() {
        override suspend fun isAdvancedFilteringEnabled() = c(true)
        override fun isAutosensModeEnabled() = c(run().input.autosens.sensResult != "autosens disabled")
        override suspend fun getMaxIOBAllowed() = c(run().input.profile.max_iob)
        override fun getMaxBasalAllowed(profile: Profile) = c(run().input.profile.max_basal)
        override suspend fun isSMBModeEnabled(value: Constraint<Boolean>): Constraint<Boolean> = value.also { if (!run().input.microBolusAllowed) it.set(false) }
        override fun isUAMEnabled() = c(run().input.profile.enableUAM)
    }

    /** plannedRemainingMinutes reads the wall clock, getPassedDurationToTimeInMinutes the run time: both are set up so the stored temp comes back. */
    val tbr: ProcessedTbrEbData = object : ProcessedTbrEbData by strict<ProcessedTbrEbData>() {
        override suspend fun getTempBasalIncludingConvertedExtended(timestamp: Long): TB? {
            val r = run()
            val ct = r.input.currentTemp
            val running = ct.minutesrunning ?: return null
            val start = timestamp - running * 60_000L
            return TB(timestamp = start, type = TB.Type.NORMAL, isAbsolute = true, rate = ct.rate, duration = r.wallNow + ct.duration * 60_000L - start)
        }
    }

    val persistence: PersistenceLayer = object : PersistenceLayer by strict<PersistenceLayer>() {
        override suspend fun getTemporaryTargetActiveAt(timestamp: Long): TT? {
            val p = run().input.profile
            return if (p.temptargetSet) TT(timestamp = timestamp - 60_000L, reason = TT.Reason.CUSTOM, highTarget = p.max_bg, lowTarget = p.min_bg, duration = 3_600_000L) else null
        }

        /** A watch that has sent the profile's step counts every 5 minutes for 75 minutes. */
        override suspend fun getStepsCountFromTimeToTime(startTime: Long, endTime: Long): List<SC> {
            val p = run().input.profile
            val s5 = p.recent_steps_5_minutes ?: 0
            val s10 = s5 + (p.recent_steps_10_minutes ?: 0)
            val s15 = s10 + (p.recent_steps_15_minutes ?: 0)
            val s30 = maxOf(s15, p.recent_steps_30_minutes ?: 0)
            val s60 = maxOf(s30, p.recent_steps_60_minutes ?: 0)
            return (0..15).map { k ->
                SC(
                    duration = 300_000L, timestamp = endTime - 60_000L - k * 300_000L, steps5min = s5, steps10min = s10, steps15min = s15,
                    steps30min = s30, steps60min = s60, steps180min = s60, device = "oracle-watch"
                )
            }.filter { it.timestamp >= startTime }
        }
    }

    val iobCob: IobCobCalculator = object : IobCobCalculator by strict<IobCobCalculator>() {
        override suspend fun calculateIobArrayForSMB(lastAutosensResult: AutosensResult, exerciseMode: Boolean, halfBasalExerciseTarget: Int, isTempTarget: Boolean) =
            run().input.iobCopy()

        override suspend fun getMealDataWithWaitingForCalculationFinish() = run().input.meal.copy()
        override suspend fun getLastAutosensDataWithWaitForCalculationFinish(reason: String): AutosensData =
            object : AutosensData by strict<AutosensData>() {
                override var autosensResult: AutosensResult = run().input.autosens.copy()
            }
    }

    val bgQuality: BgQualityCheck = object : BgQualityCheck by strict<BgQualityCheck>() {
        override var state: BgQualityCheck.State
            get() = if (run().input.flatBGsDetected) BgQualityCheck.State.FLAT else BgQualityCheck.State.FIVE_MIN_DATA
            set(_) {}
    }

    val glucoseStatusProvider: GlucoseStatusProvider = object : GlucoseStatusProvider by strict<GlucoseStatusProvider>() {
        override val glucoseStatusData get() = run().input.glucoseStatus
    }

    val rxBus: RxBus = RxBus::class.java.cast(Proxy.newProxyInstance(RxBus::class.java.classLoader, arrayOf(RxBus::class.java)) { _, m, _ ->
        if (m.name == "send") null else throw UnsupportedOperationException("what-if oracle: RxBus.${m.name}")
    })

    /** No automation states (no sleep state). */
    val automation: AutomationStateInterface = object : AutomationStateInterface by strict<AutomationStateInterface>() {
        override fun hasStateValues(stateName: String) = false
        override fun inState(stateName: String, state: String) = false
        override fun getState(stateName: String) = ""
    }

    /** apsResultProvider(): an APSResult that keeps what invoke() puts into it. */
    fun apsResult(): APSResult = APSResult::class.java.cast(Proxy.newProxyInstance(APSResult::class.java.classLoader, arrayOf(APSResult::class.java)) { proxy, m, args ->
        val r = run()
        when {
            m.name == "with"                             -> { r.captured = args!![0] as RT; proxy }
            m.name.startsWith("set") && args?.size == 1 -> { r.stored[m.name.removePrefix("set")] = args[0]; null }
            m.name == "hashCode"                         -> 0
            m.name == "equals"                           -> proxy === args?.getOrNull(0)
            m.name == "toString"                         -> "what-if oracle APSResult"
            else                                         -> throw UnsupportedOperationException("what-if oracle: APSResult.${m.name}")
        }
    })
}
