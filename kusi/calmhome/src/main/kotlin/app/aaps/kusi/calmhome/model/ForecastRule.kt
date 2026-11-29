package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow

/**
 * When the curve may show the "AAPS forecast" line (design §4.1, §9.1, tightened by C02). Pure, display only.
 *
 * The line is AAPS's own prediction from the last loop run (UAM, else COB from 5 g, else IOB), never a cone or a fan
 * computed here. The setting is off by default (C01). When it is on, the line is hidden whenever it could draw a
 * recovery that has not happened, or rests on data the loop is not acting on. First match wins:
 *
 * | # | hidden | when |
 * |---|---|---|
 * | 1 | [Hidden.SETTING_OFF] | the setting is off |
 * | 2 | [Hidden.URGENT_LOW] | URGENT LOW |
 * | 3 | [Hidden.LOW] | LOW, also a stale low |
 * | 4 | [Hidden.FALLING_NEAR_LOW] | below 100 mg/dL and falling: delta -2 mg/dL or less, or a down arrow |
 * | 5 | [Hidden.BG_QUALITY] | AAPS flags the readings FLAT or DOUBLED |
 * | 6 | [Hidden.GLUCOSE_OLD] | the reading is [LoopWords.AMBER_MIN] (6) min old or older, or there is none |
 * | 7 | [Hidden.LOOP_UNKNOWN] | no loop run since AAPS started |
 * | 8 | [Hidden.LOOP_LATE] | the last run is [LoopWords.AMBER_MIN] (6) min old or older |
 * | 9 | [Hidden.MODE] | paused by the user, a clock-change pause, a disconnected pump, a super bolus |
 * | 10 | [Hidden.NOT_DELIVERING] | a pod fault, the pump or pod suspended |
 * | 11 | [Hidden.BOLUS_RUNNING] | a bolus (manual or SMB) is being delivered |
 * | 12 | [Hidden.NO_PREDICTION] | the last run has no prediction |
 */
object ForecastRule {

    /** How far ahead the line is drawn */
    const val AHEAD_MS = 30 * 60 * 1000L

    /** Below this (mg/dL) a falling glucose hides the line (C02 row 4) */
    const val NEAR_LOW_MGDL = 100.0

    /** A 5-minute delta of this or less (mg/dL) counts as falling */
    const val FALLING_DELTA_MGDL = -2.0

    /** Glucose and loop age from which the line is hidden (DECISIONS Q4: 6 min, the amber loop age) */
    const val OLD_MIN = LoopWords.AMBER_MIN

    enum class Hidden {
        SETTING_OFF, URGENT_LOW, LOW, FALLING_NEAR_LOW, BG_QUALITY, GLUCOSE_OLD, LOOP_UNKNOWN, LOOP_LATE, MODE,
        NOT_DELIVERING, BOLUS_RUNNING, NO_PREDICTION
    }

    private val DOWN = setOf(TrendArrow.FORTY_FIVE_DOWN, TrendArrow.SINGLE_DOWN, TrendArrow.DOUBLE_DOWN, TrendArrow.TRIPLE_DOWN)

    private val PAUSE_MODES = setOf(RM.Mode.SUSPENDED_BY_USER, RM.Mode.SUSPENDED_BY_DST, RM.Mode.DISCONNECTED_PUMP, RM.Mode.SUPER_BOLUS)

    data class Input(
        val setting: Boolean,
        val hasPrediction: Boolean,
        /** range of the shown or last value, null = none */
        val range: GlucoseRange?,
        /** the reading is stale (12 min) or missing; kept for callers that only know freshness */
        val glucoseOld: Boolean,
        /** minutes since the last loop run, null = no run known */
        val loopAgeMin: Long?,
        val notDelivering: Boolean,
        /** any bolus being delivered, manual or SMB */
        val bolusRunning: Boolean,
        /** the (last) reading in mg/dL, null = none */
        val bgMgdl: Double? = null,
        /** the numeric 5-minute delta in mg/dL, null = unknown */
        val deltaMgdl: Double? = null,
        val trend: TrendArrow? = null,
        /** whole minutes since the reading, null = none */
        val glucoseAgeMin: Long? = null,
        val mode: RM.Mode? = null,
        val bgQuality: BgQuality = BgQuality.OK
    )

    /** First match wins; null = the line may be shown */
    fun hiddenBecause(i: Input): Hidden? = when {
        !i.setting                                                     -> Hidden.SETTING_OFF
        i.range == GlucoseRange.URGENT_LOW                             -> Hidden.URGENT_LOW
        i.range == GlucoseRange.LOW                                    -> Hidden.LOW
        fallingNearLow(i)                                              -> Hidden.FALLING_NEAR_LOW
        i.bgQuality != BgQuality.OK                                    -> Hidden.BG_QUALITY
        i.glucoseOld || i.range == null || i.glucoseAgeMin == null ||
            i.glucoseAgeMin >= OLD_MIN                                 -> Hidden.GLUCOSE_OLD
        i.loopAgeMin == null                                           -> Hidden.LOOP_UNKNOWN
        i.loopAgeMin >= OLD_MIN                                        -> Hidden.LOOP_LATE
        i.mode in PAUSE_MODES                                          -> Hidden.MODE
        i.notDelivering                                                -> Hidden.NOT_DELIVERING
        i.bolusRunning                                                 -> Hidden.BOLUS_RUNNING
        !i.hasPrediction                                               -> Hidden.NO_PREDICTION
        else                                                           -> null
    }

    private fun fallingNearLow(i: Input): Boolean {
        val bg = i.bgMgdl ?: return false
        if (bg >= NEAR_LOW_MGDL) return false
        return (i.deltaMgdl != null && i.deltaMgdl <= FALLING_DELTA_MGDL) || i.trend in DOWN
    }

    fun show(i: Input): Boolean = hiddenBecause(i) == null
}
