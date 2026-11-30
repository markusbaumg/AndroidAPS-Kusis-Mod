package app.aaps.kusi.whatif.input

import app.aaps.core.interfaces.aps.RT
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState

/** The parabola fit the phone's autoISF() printed (4.0 rows): what it really used. */
data class ParabolaFit(val acceleration: Double, val correlation: Double, val durationMinutes: Double)

/** AutoISF factors as printed in consoleError (2 decimals); null when the line was not printed. */
data class PrintedFactors(val acce: Double?, val bg: Double?, val pp: Double?, val dura: Double?, val final: Double?) {

    val any: Boolean get() = acce != null || bg != null || pp != null || dura != null || final != null
}

/**
 * Inputs that are not columns of apsResults, read back from the phone's own result (RT.consoleError and
 * RT.reason), and the values that only check the replay (DESIGN 3.2, derived inputs). All regular
 * expressions sit here, with one test per 4.0 string (EchoParserTest), so they break loudly when the
 * AAPS text changes.
 */
object EchoParser {

    /** OpenAPSAutoISFPlugin.activityMonitor: "Activity monitor detected (partial )(in)activity (watch steps), sensitivity ratio: X". */
    val ACTIVITY_LINE = Regex("""^Activity monitor detected (partial )?(in)?activity(?: \((\S+) steps\))?, sensitivity ratio: (\S+)$""")

    /** DetermineBasalAutoISF.enable_smb with microBolusAllowed = false. */
    const val NO_MICRO_BOLUS = "SMB disabled (!microBolusAllowed)"

    /** DetermineBasalAutoISF with flatBGsDetected = true (and bg > 60). */
    const val FLAT_BGS = "CGM data is unchanged"

    val PARABOLA_FIT = Regex("""^Parabola fit results were acceleration:(\S+), correlation:(\S+), duration:(\S+)m$""")
    const val PARABOLA_SMOOTHED_PREFIX = "Parabola uses UKF-smoothed values, shortest parabola "
    const val PARABOLA_RAW_FALLBACK = "Parabola: smoothed values are switched on, but there are no UKF 1 minute values, so raw values are used"

    private const val SMB_RATIO_PREFIX = "SMB delivery ratio "
    private val NUMBER = Regex("""-?\d+(?:\.\d+)?""")
    private val ACCE = Regex("""^acce_ISF adaptation is (\S+)$""")
    private val BG = Regex("""^bg_ISF adaptation is (\S+)$""")
    private val PP = Regex("""^pp_ISF adaptation is (\S+)$""")
    private val DURA = Regex("""^dura_ISF adaptation is (\S+) because""")
    private val FINAL = Regex("""^final ISF factor is (\S+)""")

    fun currentTime(rt: RT, rowTimestamp: Long): Long = rt.timestamp ?: rowTimestamp

    fun microBolusAllowed(consoleError: List<String>): Boolean = consoleError.none { it == NO_MICRO_BOLUS }

    fun flatBGsDetected(rt: RT): Boolean = rt.reason.contains(FLAT_BGS)

    /** consoleError[0] is the activity monitor line (determine_basal writes activity_consoleLog first). */
    fun activity(consoleError: List<String>): ActivityInput {
        val line = consoleError.firstOrNull() ?: return ActivityInput.NEUTRAL
        val m = ACTIVITY_LINE.matchEntire(line) ?: return ActivityInput(ActivityCategory.NEUTRAL_OR_DISABLED, null, ActivityState(), line)
        val partial = m.groupValues[1].isNotEmpty()
        val inactivity = m.groupValues[2].isNotEmpty()
        val ratio = m.groupValues[4].toDoubleOrNull() ?: return ActivityInput(ActivityCategory.NEUTRAL_OR_DISABLED, null, ActivityState(), line)
        val category = when {
            inactivity && partial -> ActivityCategory.PARTIAL_INACTIVITY
            inactivity            -> ActivityCategory.INACTIVITY
            partial               -> ActivityCategory.PARTIAL_ACTIVITY
            else                  -> ActivityCategory.ACTIVITY
        }
        // as invoke(): activityDetected = ratio < 1, inactivityDetected = ratio > 1
        return ActivityInput(category, m.groupValues[3].ifEmpty { null }, ActivityState(ratio = ratio, activityDetected = ratio < 1, inactivityDetected = ratio > 1), line)
    }

    /** The loop power level loop_smb() returned, from the line it printed; null when it printed none. */
    fun loopLevel(consoleError: List<String>): String? = when {
        consoleError.any { it == "Loop allows maximum power" }                                         -> "fullLoop"
        consoleError.any { it == "Loop allows medium power" }                                          -> "enforced"
        consoleError.any { it == "Loop power level temporarily capped" }                               -> "iobTH"
        consoleError.any { it == "Loop allows minimal power" || it == "SMB disabled because of max_iob=0" } -> "blocked"
        consoleError.any { it == "Loop allows AAPS power level" }                                      -> "AAPS"
        else                                                                                           -> null
    }

    /**
     * What loop_smb() returned when it printed no power line: "AAPS" without micro boluses (it returns before
     * printing). Null when the row cannot tell.
     */
    fun expectedLoopLevel(consoleError: List<String>, microBolusAllowed: Boolean): String? =
        loopLevel(consoleError) ?: if (!microBolusAllowed) "AAPS" else null

    /** determine_varSMBratio() result as printed, 2 decimals. */
    fun smbRatio2(consoleError: List<String>): Double? =
        consoleError.firstOrNull { it.startsWith(SMB_RATIO_PREFIX) }?.let { line ->
            // "set to X as max of fixed and interpolated values", "set to fixed value X", "limited by minimum value X", ...
            NUMBER.findAll(line.removePrefix(SMB_RATIO_PREFIX)).firstOrNull()?.value?.toDoubleOrNull()
        }

    /** Test seam: only EchoParserTest reads the fit as numbers; the race classifier compares the printed line ([glucoseEcho]). */
    fun parabolaFit(consoleError: List<String>): ParabolaFit? =
        consoleError.firstNotNullOfOrNull { line ->
            PARABOLA_FIT.matchEntire(line)?.let { m ->
                val a = m.groupValues[1].toDoubleOrNull()
                val c = m.groupValues[2].toDoubleOrNull()
                val d = m.groupValues[3].toDoubleOrNull()
                if (a != null && c != null && d != null) ParabolaFit(a, c, d) else null
            }
        }

    fun parabolaEcho(consoleError: List<String>): ParabolaEcho? {
        consoleError.firstOrNull { it.startsWith(PARABOLA_SMOOTHED_PREFIX) }?.let { line ->
            return ParabolaEcho(smoothed = true, shortestMinutes = line.removePrefix(PARABOLA_SMOOTHED_PREFIX).removeSuffix("m").toIntOrNull())
        }
        if (consoleError.any { it == PARABOLA_RAW_FALLBACK }) return ParabolaEcho(smoothed = false, shortestMinutes = null)
        return null
    }

    // Lines autoISF() prints that only echo the glucose status it read (race evidence, DESIGN 6.3).
    private val EXTRAPOLATION = Regex("""^Parabolic fit extrapolates a (maximum|minimum) of .+ in about \S+ minutes$""")
    private val LOW_CORRELATION = Regex("""^acce_ISF adaptation by-passed as correlation \S+ is too low$""")
    private val DURA_SHORT = Regex("""^dura_ISF by-passed; bg is only \S+ m at level \S+$""")
    private val DURA_AVG = Regex("""^dura_ISF by-passed; avg\. glucose (\S+) below target (\S+)$""")
    private val DURA_MINUTES = Regex("""^dura_ISF adaptation is \S+ because ISF \S+ did not do it for (\S+)m$""")
    private val DELTA_BYPASS = Regex("""^\w+_ISF adaptation by-passed as average glucose < (\S+)\+10$""")

    /**
     * The glucose status as autoISF() printed it: the parabola fit line (4.0), the extrapolation (maximum or minimum), the low
     * correlation by-pass and the dura inputs. They depend on the glucose status only, so when the phone's
     * lines differ from the replay's (which come from the stored status), the phone's autoISF() read a
     * different glucose status than the one stored (RACE_GS). [withParabolaFit] false for 3.4 rows (3.4 did not print it).
     */
    fun glucoseEcho(lines: List<String>, withParabolaFit: Boolean = true): List<String> = lines.mapNotNull { line ->
        when {
            PARABOLA_FIT.matches(line)     -> line.takeIf { withParabolaFit }
            // kind only: on real 3.4 rows the printed value or minutes also differ (mostly in the last digit) in
            // rows whose decisions are identical, so the numbers are no race evidence
            EXTRAPOLATION.matches(line)    -> "Parabolic fit extrapolates a " + EXTRAPOLATION.matchEntire(line)!!.groupValues[1]
            LOW_CORRELATION.matches(line)  -> line
            DURA_SHORT.matches(line)       -> line
            else                           -> DURA_AVG.matchEntire(line)?.let { "dura avg. glucose " + it.groupValues[1] }
                ?: DURA_MINUTES.matchEntire(line)?.let { "dura for " + it.groupValues[1] + "m" }
        }
    }

    /** The BG targets autoISF() printed (its own target, which re-reads the temp target), mg/dL. */
    fun printedTargets(lines: List<String>): List<Double> = lines.mapNotNull { line ->
        (DELTA_BYPASS.matchEntire(line)?.groupValues?.get(1) ?: DURA_AVG.matchEntire(line)?.groupValues?.get(2))?.toDoubleOrNull()
    }

    /** The factor lines autoISF() printed (the only record of the factors in 3.4 rows). */
    fun printedFactors(lines: List<String>): PrintedFactors {
        fun find(r: Regex) = lines.firstNotNullOfOrNull { r.find(it)?.groupValues?.get(1)?.toDoubleOrNull() }
        return PrintedFactors(find(ACCE), find(BG), find(PP), find(DURA), find(FINAL))
    }
}
