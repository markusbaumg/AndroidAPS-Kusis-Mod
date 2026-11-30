package app.aaps.kusi.whatif.control

import app.aaps.kusi.whatif.engine.EngineResult
import app.aaps.kusi.whatif.engine.PrestepView
import app.aaps.kusi.whatif.engine.WhatIfEngine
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
    fun firstIn(from: Long, to: Long): Pair<Long, Boolean>? = allIn(from, to).firstOrNull()

    /** Every boundary in [from, to] (inclusive), in time order, as (time, true for a start). */
    fun allIn(from: Long, to: Long): List<Pair<Long, Boolean>> {
        var lo = 0
        var hi = times.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (times[mid] < from) lo = mid + 1 else hi = mid
        }
        val out = ArrayList<Pair<Long, Boolean>>(2)
        while (lo < times.size && times[lo] <= to) {
            out += times[lo] to isStart[lo]
            lo++
        }
        return out
    }

    companion object {

        val NONE = TtBoundaries(emptyList(), emptyList())
    }
}

/** Why a differing row is a race and not an engine failure (DESIGN 6.3). */
class RaceEvidence(val status: RowStatus, val text: String)

/**
 * What the race confirmation knows around a loop: the next loop of the source, and the profile target (mg/dL) of the
 * last earlier loop without a temp target, for a temp target that ended while the next loop already has a new one.
 */
class Neighbours(val next: LoopInput?, val profileTarget: Double?) {

    companion object {

        val NONE = Neighbours(null, null)
    }
}

/**
 * The race classifier (DESIGN 6.3). autoISF() re-reads the glucose-status calculator and the active temp target
 * after invoke() captured the inputs that were stored, so a new reading or a temp target change in between makes
 * the phone's pre-step differ from a replay of the stored inputs. A differing row is a race only when the pre-step
 * itself differs ([preStepDiffers]), the phone's own record shows a race ([classify], the evidence) and a replay
 * with the state autoISF() most likely saw reproduces the phone ([confirm]); otherwise it is ENGINE, a real failure.
 *
 * Evidence:
 * - a temp target starts or ends between glucoseStatus.date - 60 s and the loop + 10 s, or autoISF() printed a
 *   target other than the stored profile.target_bg;
 * - the lines autoISF() printed that only echo the glucose status (parabola fit, extrapolation, low correlation,
 *   dura inputs) differ from the replay's lines for the stored status; on 3.4 rows (which did not print the
 *   parabola fit) also the printed acce_ISF line, the only factor tied to the parabola fit alone. A printed
 *   bg/pp/dura factor that differs on a 3.4 row is no race evidence: 3.4 and 4.0 code can compute them differently
 *   from the same inputs (review 2, item 9).
 *
 * Confirmation: the loop is replayed with the states autoISF() may have read instead ([alternatives]: another temp
 * target state, the next loop's glucose status, both). The first that passes every gated column decides the class:
 * RACE_TT when a temp target state was needed, else RACE_GS. When none does, the row is ENGINE. The last loop of the
 * data has no next loop: unless another state confirms it, it keeps its evidence class, marked "not confirmed".
 */
object RaceClassifier {

    const val BEFORE_GS_MS = 60_000L
    const val AFTER_LOOP_MS = 10_000L
    const val NO_EVIDENCE = "no race evidence"
    const val PRE_STEP_EQUAL = "pre-step equal: a race cannot explain a decision difference"
    const val NOT_CONFIRMED = "not confirmed: no later loop"
    const val NOT_REPRODUCED = "no other temp target state or glucose status reproduces the phone"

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

        tt.allIn(input.glucoseStatus.date - BEFORE_GS_MS, input.timestamp + AFTER_LOOP_MS).takeIf { it.isNotEmpty() }?.let { all ->
            return RaceEvidence(RowStatus.RACE_TT, "temp target " + all.joinToString(", ") { (at, start) -> "${if (start) "start" else "end"} ${seconds(at - input.timestamp)}" } + " from the loop")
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
            val p = EchoParser.printedFactors(phoneLines).acce
            val r = EchoParser.printedFactors(replay.prestepLines).acce
            if (p != r) return RaceEvidence(RowStatus.RACE_GS, "printed acce_ISF ${p?.let { n(it) } ?: "-"}, stored status gives ${r?.let { n(it) } ?: "-"}")
        }
        return null
    }

    /**
     * Replays the loop with the states autoISF() may have read instead ([alternatives]) and returns the race class of
     * the first one that passes every gated column. None does: ENGINE, or, for the last loop of the data (no next
     * loop), the evidence class marked [NOT_CONFIRMED].
     */
    fun confirm(input: LoopInput, replay: EngineResult, evidence: RaceEvidence, around: Neighbours, engine: WhatIfEngine): RaceEvidence {
        for (alt in alternatives(input, replay, around)) {
            val r = engine.run(input, replay.settings, alt.view)
            if (Compare.row(input, r).gatedOk) return RaceEvidence(alt.status, "${alt.text}: replay with that state reproduces the phone (evidence: ${evidence.text})")
        }
        return if (around.next == null) RaceEvidence(evidence.status, "${evidence.text}; $NOT_CONFIRMED")
        else RaceEvidence(RowStatus.ENGINE, "${evidence.text}, but $NOT_REPRODUCED")
    }

    /** One state autoISF() may have read: the view for the engine, the class it confirms and its text. */
    class Alternative(val view: PrestepView, val status: RowStatus, val text: String)

    /** A temp target state for autoISF(): the target (null: none), the profile target it reads without one, and its name. */
    private class TtState(val tempTarget: Double?, val profileTarget: Double, val text: String) {

        val key: Pair<Double?, Double?> get() = tempTarget to (if (tempTarget == null) profileTarget else null)
    }

    /**
     * The states autoISF() may have read, each differing from the stored one:
     * - temp target: the next loop's state; when the stored loop has one, none at all (it ended and a following one,
     *   if any, was not written yet), at the profile target of the next or the last earlier loop without a temp target;
     *   the target autoISF() printed, with and without a temp target;
     * - glucose status: the next loop's.
     * In this order: each temp target state alone (RACE_TT), the glucose status alone (RACE_GS), then both (RACE_TT).
     */
    fun alternatives(input: LoopInput, replay: EngineResult, around: Neighbours): List<Alternative> {
        val next = around.next
        val stored = input.tempTarget?.let { input.profile.target_bg }
        val target = replay.settings.targetMgdl
        val printed = EchoParser.printedTargets(input.phone?.consoleError ?: emptyList()).filter { abs(it - input.profile.target_bg) > 1e-6 }.distinct()
        val states = ArrayList<TtState>()
        if (next != null) {
            val nextTt = next.tempTarget?.let { next.profile.target_bg }
            if (nextTt != stored) states += TtState(nextTt, if (nextTt == null) next.profile.target_bg else target, ttText(stored, nextTt))
        }
        if (stored != null) {
            val profileTargets = listOfNotNull(next?.takeIf { it.tempTarget == null }?.profile?.target_bg, around.profileTarget) + printed
            profileTargets.forEach { states += TtState(null, it, ttText(stored, null)) }
            printed.forEach { states += TtState(it, target, ttText(stored, it)) }
        } else printed.forEach { states += TtState(it, target, ttText(null, it)) }
        val tt = states.distinctBy { it.key }.filter { it.key != (stored to (if (stored == null) target else null)) }
        val gs = next?.glucoseStatus?.takeIf { it != input.glucoseStatus }

        val out = ArrayList<Alternative>()
        tt.forEach { out += Alternative(PrestepView(input.glucoseStatus, it.tempTarget, it.profileTarget), RowStatus.RACE_TT, it.text) }
        if (gs != null) {
            out += Alternative(PrestepView(gs, stored, target), RowStatus.RACE_GS, "new glucose reading")
            tt.forEach { out += Alternative(PrestepView(gs, it.tempTarget, it.profileTarget), RowStatus.RACE_TT, "${it.text} and new glucose reading") }
        }
        return out
    }

    private fun ttText(stored: Double?, seen: Double?): String = when {
        seen == null   -> "temp target ended"
        stored == null -> "temp target started"
        else           -> "temp target changed"
    }

    private fun seconds(ms: Long): String = String.format(Locale.ROOT, "%+d s", Math.round(ms / 1000.0))
    private fun n(v: Double): String = if (v == Math.rint(v)) String.format(Locale.ROOT, "%.0f", v) else v.toString()
}
