package app.aaps.kusi.whatif.engine

import app.aaps.core.data.model.TT
import app.aaps.core.interfaces.aps.AutoIsfFactors
import app.aaps.core.interfaces.aps.RT
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import app.aaps.kusi.whatif.engine.fakes.RunProfile
import app.aaps.kusi.whatif.input.LoopInput
import kotlinx.coroutines.runBlocking

/** Everything route A produced for one loop. */
class EngineResult(
    val rt: RT,
    val variableSens: Double,
    /** The AutoISF factors as invoke() stores them in RT.autoIsf (finite only, smbOn/smbOffReason set). */
    val factors: AutoIsfFactors,
    val loopWantedSmb: String,
    val smbRatio: Double,
    /** The glue's sensitivityRatio (exercise/resistance mode or activity), not RT.sensitivityRatio. */
    val glueSensitivityRatio: Double,
    val iobThEffective: Double,
    /** The pre-step console lines (plugin consoleLog then consoleError) that determine_basal printed. */
    val prestepLines: List<String>,
    val settings: LoopSettings
)

/**
 * Route A (DESIGN 4.1): the phone's own pre-step and determine_basal on one stored loop. Real AAPS code runs
 * at every step except the ~25 copied lines of invoke() glue ([InvokeGlue]), which GlueParityTest guards.
 *
 * Not thread safe: one engine (one [PluginHost]) per thread. State is reset before every run, so the order of
 * the loops never changes a result (DeterminismTest).
 *
 * Open only as a test seam: VariantFileTest overrides [run] to make the engine fail on a variant (W07).
 */
open class WhatIfEngine(val host: PluginHost = PluginHost()) {

    private val plugin get() = host.plugin
    private val determineBasal get() = host.determineBasal

    open fun run(input: LoopInput, settings: LoopSettings = Settings.baseline(input)): EngineResult {
        val p = settings.profile
        // PluginHost: clock, glucose status of the calculator, temp target, units of the texts, preferences
        host.clock.nowMillis = input.currentTime
        host.glucoseStatus.value = input.glucoseStatus
        // invoke() put the hard-limited TT target into profile.target_bg; autoISF() reads TT.target() = (low + high) / 2,
        // so low = high = target_bg gives it exactly that value (DESIGN 4.1 step 2)
        host.tempTarget.tt = input.tempTarget?.let {
            TT(timestamp = input.currentTime - 60_000L, utcOffset = input.utcOffsetMs, reason = TT.Reason.CUSTOM, highTarget = p.target_bg, lowTarget = p.target_bg, duration = 3_600_000L)
        }
        host.profileUtil.setUnits(p.out_units)
        host.preferences.clear()
        Settings.mirror(host.preferences, p)
        // text only: the line the parabola-smoothing setting adds to consoleError, as the phone printed it
        val echo = input.parabolaEcho
        host.preferences.put(BooleanKey.ApsAutoIsfParabolaSmoothed, echo != null)
        echo?.shortestMinutes?.let { host.preferences.put(IntKey.ApsAutoIsfParabolaMinMinutes, it) }
        host.smoothedReadingsPresent = echo?.smoothed == true
        AapsInternals.reset(plugin)

        // 1. AutoISF pre-step: OpenAPSAutoISFPlugin.kt:652
        val activity = settings.activity
        val variableSens = runBlocking { plugin.autoISF(RunProfile(settings.isfMgdl, settings.targetMgdl), input.autosens.ratio, activity.state) }
        val oapsProfile = p.copy(variable_sens = variableSens)
        // 2. invoke() glue, copied from OpenAPSAutoISFPlugin.kt:379-406
        val g = InvokeGlue.compute(plugin, host.preferences, oapsProfile, isTempTarget = input.tempTarget != null, autosensRatio = input.autosens.ratio, activity = activity.state)
        // 3. OpenAPSAutoISFPlugin.kt:948 and :1018, with the arguments invoke() passes at :407 and :409
        val microBolusAllowed = settings.microBolusAllowed ?: input.microBolusAllowed
        val loopWantedSmb = plugin.loop_smb(microBolusAllowed, oapsProfile, input.iob[0].iob, g.useIobTh, g.iobThEffective)
        val smbRatio = plugin.determine_varSMBratio(input.glucoseStatus.glucose.toInt(), g.targetBg, loopWantedSmb)
        val consoleError = AapsInternals.consoleError(plugin)
        val consoleLog = AapsInternals.consoleLog(plugin)
        val prestepLines = consoleLog.toList() + consoleError.toList()

        // 4. DetermineBasalAutoISF.kt:219, with the arguments invoke() passes at :426
        val rt = determineBasal.determine_basal(
            glucose_status = input.glucoseStatus,
            currenttemp = input.currentTemp.copy(),
            iob_data_array = input.iobCopy(),
            profile = oapsProfile,
            autosens_data = input.autosens.copy(),
            meal_data = input.meal.copy(),
            microBolusAllowed = microBolusAllowed,
            currentTime = input.currentTime,
            flatBGsDetected = input.flatBGsDetected,
            autoIsfMode = plugin.usingDynamicIsf(),
            loop_wanted_smb = loopWantedSmb,
            profile_percentage = oapsProfile.profile_percentage,
            smb_ratio = smbRatio,
            smb_max_range_extension = plugin.smbMaxRangeExtension,
            iob_threshold_percent = plugin.iobThresholdPercent,
            activity_consoleLog = activity.line,
            auto_isf_consoleError = consoleError,
            auto_isf_consoleLog = consoleLog,
            activity = activity.state
        )
        // 5. as invoke() does after the call (OpenAPSAutoISFPlugin.kt:447-449)
        val factors = AapsInternals.factors(plugin)
        factors.smbOn = determineBasal.lastSmbOn
        factors.smbOffReason = determineBasal.lastSmbOffReason
        rt.autoIsf = factors.finiteOnly()
        return EngineResult(rt, variableSens, rt.autoIsf!!, loopWantedSmb, smbRatio, g.sensitivityRatio, g.iobThEffective, prestepLines, settings)
    }
}
