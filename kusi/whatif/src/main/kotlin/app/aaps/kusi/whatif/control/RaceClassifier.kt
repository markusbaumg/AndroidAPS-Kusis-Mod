package app.aaps.kusi.whatif.control

import app.aaps.kusi.whatif.engine.EngineResult
import app.aaps.kusi.whatif.input.EchoParser
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.LoopInput
import java.util.Locale
import kotlin.math.abs

/**
 * Starts and ends of the temporary targets of all imported exports (table `temporaryTargets`), sorted, for
 * the RACE_TT rule: a target that starts or ends right at a loop.
 */
class TtBoundaries(starts: List<Long>, ends: List<Long>) {

    private val times: LongArray
    private val isStart: BooleanArray

    init {
        val all = (starts.map { it to true } + ends.map { it to false }).sortedWith(compareBy({ it.first }, { !it.second }))
        times = LongArray(all.size) { all[it].first }
        isStart = BooleanArray(all.size) { all[it].second }
    }

    val size: Int get() = times.size

    /** The first boundary in [from, to] (inclusive), as (time, true for a start), or null. */
    fun firstIn(from: Long, to: Long): Pair<Long, Boolean>? {
        var lo = 0
        var hi = times.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (times[mid] < from) lo = mid + 1 else hi = mid
        }
        return if (lo < times.size && times[lo] <= to) times[lo] to isStart[lo] else null
    }

    companion object {

        val NONE = TtBoundaries(emptyList(), emptyList())
    }
}

/** Why a differing row is a race and not an engine failure (DESIGN 6.3). */
class RaceEvidence(val status: RowStatus, val text: String)

/**
 * The race classifier (DESIGN 6.3). autoISF() re-reads the glucose-status calculator and the active temp target
 * after invoke() captured the inputs that were stored, so a new reading or a temp target change in between makes
 * the phone's pre-step differ from a replay of the stored inputs. A differing row is a race only when the phone's
 * own record shows it, and only when the pre-step itself differs ([preStepDiffers]); otherwise it is ENGINE, a real
 * failure.
 *
 * - RACE_TT: a temp target starts or ends between glucoseStatus.date - 60 s and the loop + 10 s, or autoISF()
 *   printed a target other than the stored profile.target_bg.
 * - RACE_GS: the lines autoISF() printed that only echo the glucose status (parabola fit, extrapolation, low
 *   correlation, dura inputs) differ from the replay's lines for the stored status; on 3.4 rows (which did not
 *   print the parabola fit) also the printed acce/bg/pp/dura factor lines.
 */
object RaceClassifier {

    const val BEFORE_GS_MS = 60_000L
    const val AFTER_LOOP_MS = 10_000L
    const val NO_EVIDENCE = "no race evidence"
    const val PRE_STEP_EQUAL = "pre-step equal: a race cannot explain a decision difference"

    /**
     * Whether the row differs in what autoISF() computed: variable_sens, the RT.autoIsf factors (4.0 rows) or the printed
     * factors (3.4 rows). Only such a row can be a race; a difference in the other columns alone is ENGINE.
     */
    fun preStepDiffers(row: ControlRow): Boolean =
        row.columns[Column.VARIABLE_SENS] == false || row.columns[Column.AUTOISF_FACTORS] == false ||
            (row.crossVersion && row.columns[Column.PRINTED_FACTORS] == false)

    fun classify(input: LoopInput, replay: EngineResult, tt: TtBoundaries): RaceEvidence? {
        val phoneLines = input.phone?.consoleError ?: emptyList()
        val cross = input.build.kind == EraKind.CROSS_VERSION

        tt.firstIn(input.glucoseStatus.date - BEFORE_GS_MS, input.timestamp + AFTER_LOOP_MS)?.let { (at, start) ->
            return RaceEvidence(RowStatus.RACE_TT, "temp target ${if (start) "starts" else "ends"} ${seconds(at - input.timestamp)} from the loop")
        }
        EchoParser.printedTargets(phoneLines).firstOrNull { abs(it - input.profile.target_bg) > 1e-6 }?.let { printed ->
            return RaceEvidence(RowStatus.RACE_TT, "autoISF() printed target ${n(printed)}, stored profile target ${n(input.profile.target_bg)}")
        }

        val phoneEcho = EchoParser.glucoseEcho(phoneLines, withParabolaFit = !cross)
        val replayEcho = EchoParser.glucoseEcho(replay.prestepLines, withParabolaFit = !cross)
        if (phoneEcho != replayEcho) {
            val i = (0 until maxOf(phoneEcho.size, replayEcho.size)).first { phoneEcho.getOrNull(it) != replayEcho.getOrNull(it) }
            return RaceEvidence(RowStatus.RACE_GS, "printed '${phoneEcho.getOrNull(i) ?: "-"}', stored status gives '${replayEcho.getOrNull(i) ?: "-"}'")
        }
        if (cross) {
            val p = EchoParser.printedFactors(phoneLines)
            val r = EchoParser.printedFactors(replay.prestepLines)
            val diffs = listOf("acce_ISF" to (p.acce to r.acce), "bg_ISF" to (p.bg to r.bg), "pp_ISF" to (p.pp to r.pp), "dura_ISF" to (p.dura to r.dura))
                .filter { (_, v) -> v.first != v.second }
            if (diffs.isNotEmpty()) {
                val (name, v) = diffs.first()
                return RaceEvidence(RowStatus.RACE_GS, "printed $name ${v.first?.let { n(it) } ?: "-"}, stored status gives ${v.second?.let { n(it) } ?: "-"}")
            }
        }
        return null
    }

    private fun seconds(ms: Long): String = String.format(Locale.ROOT, "%+d s", Math.round(ms / 1000.0))
    private fun n(v: Double): String = if (v == Math.rint(v)) String.format(Locale.ROOT, "%.0f", v) else v.toString()
}
