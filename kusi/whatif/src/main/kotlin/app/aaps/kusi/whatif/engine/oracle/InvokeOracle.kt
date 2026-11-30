package app.aaps.kusi.whatif.engine.oracle

import app.aaps.core.data.plugin.PluginType
import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusAutoIsf
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.DoubleKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.LongNonKey
import app.aaps.core.keys.UnitDoubleKey
import app.aaps.kusi.whatif.engine.AapsInternals
import app.aaps.kusi.whatif.engine.Settings
import app.aaps.kusi.whatif.engine.fakes.GlucoseStatusStub
import app.aaps.kusi.whatif.engine.fakes.MapPreferences
import app.aaps.kusi.whatif.engine.fakes.RunDateUtil
import app.aaps.kusi.whatif.engine.fakes.TextProfileUtil
import app.aaps.kusi.whatif.engine.fakes.quietLogger
import app.aaps.kusi.whatif.engine.fakes.strict
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin
import kotlinx.coroutines.runBlocking

/** The state of one oracle call, read by the fakes. */
internal class OracleRun(val input: LoopInput, val wallNow: Long) {

    var captured: RT? = null
    val stored = HashMap<String, Any?>()
}

/** What invoke() handed to determine_basal and stored: the columns APSResult.toDb() writes. */
class OracleResult(
    val glucoseStatus: GlucoseStatusAutoIsf,
    val currentTemp: CurrentTemp,
    val iob: Array<IobTotal>,
    val profile: OapsProfileAutoIsf,
    val autosens: AutosensResult,
    val meal: MealData,
    val rt: RT
)

/**
 * Route B (DESIGN 4.4): the plugin's real invoke(), end to end, with fakes for all 21 constructor dependencies
 * and automationStateService. It is the test oracle for the ~25 lines of glue route A copies (GlueParityTest,
 * `whatif selfcheck --oracle`), never the what-if engine: it reads the wall clock (TB.plannedRemainingMinutes,
 * compensated in the TB fake) and knows only what the stored row knows.
 *
 * Inputs: the stored glucose status, temp, IOB array, autosens, meal and profile settings. Steps come from the
 * watch source (persistenceLayer.getStepsCountFromTimeToTime with the profile's recent_steps fields), because
 * the JVM actuals of StepService and PhoneMovementDetector answer 0 and false.
 */
class InvokeOracle {

    private val logger = quietLogger()
    private val prefs = MapPreferences()
    private val clock = RunDateUtil()
    private val gs = GlucoseStatusStub()
    private val textUtil = TextProfileUtil()
    private var current: OracleRun? = null
    private val fakes = OracleFakes(logger) { current ?: error("what-if oracle: no run") }

    val plugin = OpenAPSAutoISFPlugin(
        aapsLogger = logger,
        rxBus = fakes.rxBus,
        constraintsChecker = fakes.constraints,
        rh = strict(),
        profileFunction = fakes.profileFunction,
        profileUtil = textUtil,
        config = strict(),
        activePlugin = fakes.activePlugin,
        iobCobCalculator = fakes.iobCob,
        hardLimits = fakes.hardLimits,
        preferences = prefs,
        dateUtil = clock,
        processedTbrEbData = fakes.tbr,
        persistenceLayer = fakes.persistence,
        glucoseStatusProvider = fakes.glucoseStatusProvider,
        bgQualityCheck = fakes.bgQuality,
        notificationManager = strict(),
        determineBasalAutoISF = DetermineBasalAutoISF(textUtil, prefs),
        glucoseStatusCalculatorAutoIsf = gs.calculator,
        apsResultProvider = { fakes.apsResult() },
        ch = fakes.concentration
    ).also { pl ->
        pl.automationStateService = fakes.automation
        AapsInternals.enable(pl)
        check(pl.isEnabled(PluginType.APS)) { "what-if oracle: plugin not enabled" }
    }

    fun invoke(input: LoopInput): OracleResult {
        val run = OracleRun(input, System.currentTimeMillis())
        current = run
        val p = input.profile
        clock.nowMillis = input.currentTime
        gs.value = input.glucoseStatus
        textUtil.setUnits(p.out_units)
        prefs.clear()
        // the preferences invoke() reads, from the stored profile
        Settings.mirror(prefs, p)
        prefs.put(BooleanKey.ApsUseSmb, true)
        prefs.put(BooleanKey.ApsUseSmbWithCob, p.enableSMB_with_COB)
        prefs.put(BooleanKey.ApsUseSmbWithLowTt, p.enableSMB_with_temptarget)
        prefs.put(BooleanKey.ApsUseSmbWithHighTt, p.allowSMB_with_high_temptarget)
        prefs.put(BooleanKey.ApsUseSmbAlways, p.enableSMB_always)
        prefs.put(BooleanKey.ApsUseSmbAfterCarbs, p.enableSMB_after_carbs)
        prefs.put(DoubleKey.ApsMaxDailyMultiplier, p.max_daily_safety_multiplier)
        prefs.put(DoubleKey.ApsMaxCurrentBasalMultiplier, p.current_basal_safety_multiplier)
        prefs.put(UnitDoubleKey.ApsLgsThreshold, (p.lgsThreshold ?: 65).toDouble())
        prefs.put(BooleanKey.ApsSensitivityRaisesTarget, p.sensitivity_raises_target)
        prefs.put(BooleanKey.ApsResistanceLowersTarget, p.resistance_lowers_target)
        prefs.put(BooleanKey.ActivityMonitorDetection, p.activity_detection ?: false)
        prefs.put(IntKey.ActivityMonitorStepSource, 1)        // watch, see class comment
        prefs.put(BooleanKey.ActivityMonitorShowStepsFromSmartphone, false)
        prefs.put(LongNonKey.AppStart, 0L)
        prefs.put(IntKey.ApsMaxSmbFrequency, p.SMBInterval)
        prefs.put(IntKey.ApsMaxMinutesOfBasalToLimitSmb, p.maxSMBBasalMinutes)
        prefs.put(IntKey.ApsUamMaxMinutesOfBasalToLimitSmb, p.maxUAMSMBBasalMinutes)
        prefs.put(IntKey.ApsCarbsRequestThreshold, p.carbsReqThreshold)
        try {
            runBlocking { plugin.invoke("what-if oracle", false) }
            val rt = run.captured ?: error("what-if oracle: invoke() produced no result")
            @Suppress("UNCHECKED_CAST")
            return OracleResult(
                run.stored["GlucoseStatus"] as GlucoseStatusAutoIsf, run.stored["CurrentTemp"] as CurrentTemp, run.stored["IobData"] as Array<IobTotal>,
                run.stored["OapsProfileAutoIsf"] as OapsProfileAutoIsf, run.stored["AutosensResult"] as AutosensResult, run.stored["MealData"] as MealData, rt
            )
        } finally {
            current = null
        }
    }
}
