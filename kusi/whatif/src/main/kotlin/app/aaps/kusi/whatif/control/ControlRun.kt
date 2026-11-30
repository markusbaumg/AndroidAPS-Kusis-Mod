package app.aaps.kusi.whatif.control

import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.LoopInputSource
import app.aaps.kusi.whatif.input.TimeRange
import app.aaps.kusi.whatif.input.db.DbExportSource
import app.aaps.kusi.whatif.pipeline.Pipeline
import app.aaps.kusi.whatif.pipeline.PipelineResult
import java.time.ZoneId

/**
 * The control replay without variants (DESIGN 6): every loop replayed unchanged, compared with the phone,
 * classified and gated. A thin front of [Pipeline] for `whatif control`, `selftest` and tests.
 */
class ControlRun(private val zone: ZoneId = ZoneId.systemDefault(), private val threads: Int = 1) {

    var result: PipelineResult? = null
        private set

    val eras: Map<EraKind, EraGate> get() = result?.gate?.eras ?: emptyMap()

    fun run(source: LoopInputSource, range: TimeRange = TimeRange(), limit: Long = Long.MAX_VALUE): PipelineResult {
        val tt = (source as? DbExportSource)?.tempTargetBoundaries(range) ?: TtBoundaries.NONE
        return Pipeline(zone, null, threads, tt, limit).run(source, range).also { result = it }
    }

    val verdict: Verdict get() = result?.gate?.verdict ?: Verdict.FAIL
    val pass: Boolean get() = verdict != Verdict.FAIL
}
