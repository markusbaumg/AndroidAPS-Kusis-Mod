package app.aaps.kusi.calmhome.model

import androidx.compose.runtime.Immutable
import app.aaps.kusi.calmhome.nav.LoopPumpOffer
import app.aaps.kusi.widget.WidgetLogic

/**
 * What the More and Glance sheets show (design §6 rows 11–14, step 4). Display only: read from AAPS, never computed
 * into a dosing value, never written back.
 */

/**
 * The Glance sheet: values **from the last loop run only** (`Loop.lastRun`, its request's raw result and the result
 * after the constraints), never recomputed here. All glucose values in mg/dL; null = this run did not report it.
 */
@Immutable
data class Glance(
    /** when the run happened (LastRun.lastAPSRun) */
    val runAt: Long,
    val eventualMgdl: Double? = null,
    val targetMgdl: Double? = null,
    /** the ISF the run used (RT.variable_sens), mg/dL per U */
    val isfMgdl: Double? = null,
    /** AutoISF: the final factor and its parts (RT.autoIsf), null without AutoISF */
    val autoIsf: AutoIsfParts? = null,
    /** autosens ratio (RT.sensitivityRatio) */
    val autosensRatio: Double? = null,
    /** IOB at the run (the result's iob) */
    val iobU: Double? = null,
    /** the temp basal the run asked for after the constraints, U/h and minutes; null = none */
    val tbrRate: Double? = null,
    /** ... or as a percentage, for a pump that takes percent */
    val tbrPercent: Int? = null,
    val tbrMinutes: Int? = null,
    /** the SMB the run asked for after the constraints, null = none */
    val smbU: Double? = null,
    val carbsReq: Int? = null,
    /** C33: the profile ISF now (Profile.getProfileIsfMgdl, the plain profile value, mg/dL per U), on its own line; never multiplied here */
    val profileIsfMgdl: Double? = null
)

@Immutable
data class AutoIsfParts(
    val finalFactor: Double?,
    val acce: Double?,
    val bg: Double?,
    val pp: Double?,
    val dura: Double?,
    /** AutoISF says whether SMB was on this run, and why not */
    val smbOn: Boolean?,
    val smbOffReason: String?
)

/** The reservoir as the pump reports it; [atLeast] = a patch pump above its highest reading ("50+ U") */
@Immutable
data class Reservoir(val units: Double, val atLeast: Boolean)

/**
 * More → Last 24 h (C31): the kusi widgets' own numbers (WidgetStatsCache), so More, the home widget and the lock widget
 * never disagree. [tirPct] time in range 3,9–10 over the last 24 h, [tddU] insulin over the last 24 h, [meanMgdl] the
 * widget's 14-day mean (shown only with its own period, as the widget does), null = not computed yet.
 */
@Immutable
data class Last24h(val tirPct: Int?, val tddU: Double?, val meanMgdl: Double? = null, val meanDays: Int = 0)

/** C32: a temp basal below the profile basal runs: what a pause ends ([rate]) and what restarts ([profileBasal]) */
@Immutable
data class LowTemp(val rate: Double, val profileBasal: Double)

/** The data the More sheet needs beyond [CalmHomeState] */
@Immutable
data class MoreData(
    /** Loop and pump from the stock running-mode view model; null = not on this phone (role) */
    val loopPump: LoopPumpOffer? = null,
    val reservoir: Reservoir? = null,
    /** null = still reading */
    val last24h: Last24h? = null,
    /** C32: the loop's low temp a pause would end, null = none */
    val lowTemp: LowTemp? = null,
    /** C33: the newest SMBs (time, U), newest first, for the Glance sheet */
    val recentSmbs: List<CurveMark> = emptyList()
)

object Last24hRules {

    /** The widget meter's colour rule (WidgetLogic.meterLevel): 90 % or more green, 70–89 amber, below 70 red */
    fun tone(pct: Int?): Tone = when (WidgetLogic.meterLevel(pct)) {
        WidgetLogic.MeterLevel.GREEN  -> Tone.OK
        WidgetLogic.MeterLevel.ORANGE -> Tone.AMBER
        WidgetLogic.MeterLevel.RED    -> Tone.RED
        WidgetLogic.MeterLevel.NONE   -> Tone.GREY
    }

    /** C32: a temp basal below the profile basal (also 0 U/h), null when the basal is normal or higher */
    fun lowTemp(tempBasal: TempBasalNow?, profileBasal: Double?): LowTemp? {
        val tb = tempBasal ?: return null
        val pb = profileBasal ?: return null
        return if (tb.rate < pb - 0.005) LowTemp(tb.rate, pb) else null
    }

    /** C33: the newest [n] SMBs, newest first */
    fun recentSmbs(smbs: List<CurveMark>, now: Long, n: Int = 3): List<CurveMark> =
        smbs.filter { it.t <= now + 60_000L && it.amount > 0.0 }.sortedByDescending { it.t }.take(n)
}
