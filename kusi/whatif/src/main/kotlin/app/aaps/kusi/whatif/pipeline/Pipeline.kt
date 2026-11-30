package app.aaps.kusi.whatif.pipeline

import app.aaps.kusi.whatif.control.Column
import app.aaps.kusi.whatif.control.Compare
import app.aaps.kusi.whatif.control.ControlRow
import app.aaps.kusi.whatif.control.EraGate
import app.aaps.kusi.whatif.control.GateSummary
import app.aaps.kusi.whatif.control.Neighbours
import app.aaps.kusi.whatif.control.RaceClassifier
import app.aaps.kusi.whatif.control.RowStatus
import app.aaps.kusi.whatif.control.TtBoundaries
import app.aaps.kusi.whatif.engine.EngineResult
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.InputFlag
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.kusi.whatif.input.LoopInputSource
import app.aaps.kusi.whatif.input.SourceItem
import app.aaps.kusi.whatif.input.TimeRange
import app.aaps.kusi.whatif.report.Decision
import app.aaps.kusi.whatif.report.LoopRecord
import app.aaps.kusi.whatif.report.VariantRun
import app.aaps.kusi.whatif.variants.VariantChecks
import app.aaps.kusi.whatif.variants.VariantCompiler
import app.aaps.kusi.whatif.variants.VariantFile
import app.aaps.kusi.whatif.variants.VariantSettings
import java.time.ZoneId
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

/** Everything one pass produced, in timestamp order. */
class PipelineResult(
    val records: List<LoopRecord>,
    val gate: GateSummary,
    val variants: VariantFile?,
    val checks: VariantChecks?,
    val seconds: Double
)

/** The full replay of one loop for `show`: inputs, the replay, its comparison and the variants (in [record]). */
class LoopDetail(val input: LoopInput, val replay: EngineResult?, val row: ControlRow?, val record: LoopRecord)

/**
 * One pass over the selected loops (DESIGN 4.6, 6): the control replay of every loop (route A, no change), its
 * comparison with the phone and the race classifier, then every variant of the file. A variant only runs the
 * engine in loops inside its window; elsewhere it equals the baseline.
 *
 * `--threads N` gives every worker thread its own engine (the plugin keeps state between calls). The records
 * are sorted by timestamp before anything is summed, so the input order and the thread count never change an
 * output (DeterminismTest).
 */
class Pipeline(
    private val zone: ZoneId,
    private val variants: VariantFile? = null,
    private val threads: Int = 1,
    private val tt: TtBoundaries = TtBoundaries.NONE,
    private val limit: Long = Long.MAX_VALUE,
    private val engineFactory: () -> WhatIfEngine = { WhatIfEngine() }
) {

    fun run(source: LoopInputSource, range: TimeRange): PipelineResult {
        val t0 = System.nanoTime()
        val records = ArrayList<LoopRecord>()
        var n = 0L
        // the race confirmation (RaceClassifier.confirm) needs the next loop and the last earlier loop without a temp
        // target, also past --from, --to and --limit: those loops are read as context only
        val read = TimeRange(
            if (range.from < Long.MIN_VALUE + LOOKBACK_MS) Long.MIN_VALUE else range.from - LOOKBACK_MS,
            if (range.to > Long.MAX_VALUE - LOOKAHEAD_MS) Long.MAX_VALUE else range.to + LOOKAHEAD_MS
        )
        fun pairs(each: (SourceItem, Neighbours) -> Unit) {
            var pending: SourceItem? = null
            var pendingTarget: Double? = null
            var profileTarget: Double? = null
            source.forEach(read) { item ->
                val input = (item as? SourceItem.Loop)?.input
                pending?.let { each(it, Neighbours(input, pendingTarget)) }
                pending = if (item.key.timestamp in range.from..range.to && n < limit) item.also { n++ } else null
                pendingTarget = profileTarget
                if (input != null && input.tempTarget == null) profileTarget = input.profile.target_bg
            }
            pending?.let { each(it, Neighbours(null, pendingTarget)) }
        }
        if (threads <= 1) {
            val engine = engineFactory()
            pairs { item, around -> records += process(item, around, engine) }
        } else {
            val pool = Executors.newFixedThreadPool(threads) { r -> Thread(r, "whatif-worker").apply { isDaemon = true } }
            val engines = ThreadLocal.withInitial(engineFactory)
            val batch = ArrayList<Pair<SourceItem, Neighbours>>(BATCH)
            fun flush() {
                val futures = batch.map { (item, around) -> pool.submit(Callable { process(item, around, engines.get()) }) }
                try {
                    futures.forEach { records += it.get() }
                } catch (e: ExecutionException) {
                    throw e.cause ?: e
                }
                batch.clear()
            }
            try {
                pairs { item, around ->
                    batch += item to around
                    if (batch.size >= BATCH) flush()
                }
                flush()
            } finally {
                pool.shutdownNow()
            }
        }
        records.sortWith(LoopRecord.ORDER)
        val gate = GateSummary.of(records)
        val checks = variants?.let { f -> VariantChecks(f, zone).also { c -> records.forEach { c.add(it) } } }
        return PipelineResult(records, gate, variants, checks, (System.nanoTime() - t0) / 1e9)
    }

    /** [around]: the loops next to this one, for the race confirmation. */
    fun process(item: SourceItem, around: Neighbours, engine: WhatIfEngine): LoopRecord = when (item) {
        is SourceItem.Failed -> LoopRecord(
            timestamp = item.key.timestamp, sourceId = item.key.sourceId, rowId = item.rowId, utcOffsetMs = 0L, era = item.build,
            status = RowStatus.SKIPPED, firstDiff = null, flags = listOf("DECODE"), evidence = item.reason.lineSequence().firstOrNull()?.take(160),
            bg = null, delta = null, iob = null, cob = null, tt = null, currentBasal = null, phone = null, replay = null, reasonEqual = null,
            consoleEqual = null, columns = emptyMap(),
            variants = variants?.variants?.map { VariantRun(false, emptyList(), emptyList(), emptyList(), null) } ?: emptyList()
        )

        is SourceItem.Loop   -> detail(item.input, engine, around).record
    }

    /** The control replay, the gate status and the variants of one loop; [around] confirms a race (RaceClassifier.confirm). */
    fun detail(input: LoopInput, engine: WhatIfEngine, around: Neighbours = Neighbours.NONE): LoopDetail {
        val flags = ArrayList<String>()
        input.flags.sortedBy { it.ordinal }.forEach { flags += it.name }
        if (input.legacy) flags += "LEGACY_PATCHED"
        if (input.deviations.any { it.startsWith("half_basal_exercise_target") }) flags += "HALF_BASAL_PATCHED"
        if (input.build.kind == EraKind.UNKNOWN_BUILD) flags += "UNKNOWN_BUILD"
        val phoneMismatches = variants?.phone?.let { VariantCompiler.phoneMismatches(it, input) } ?: emptyList()

        fun record(status: RowStatus, firstDiff: String?, evidence: String?, replay: Decision?, row: ControlRow?, runs: List<VariantRun>) = LoopRecord(
            timestamp = input.timestamp, sourceId = input.key.sourceId, rowId = input.rowId, utcOffsetMs = input.utcOffsetMs, era = input.build,
            status = status, firstDiff = firstDiff, flags = flags, evidence = evidence,
            bg = input.glucoseStatus.glucose, delta = input.glucoseStatus.delta, iob = input.iob.firstOrNull()?.iob, cob = input.meal.mealCOB,
            tt = input.tempTarget?.let { input.profile.target_bg }, currentBasal = input.profile.current_basal,
            phone = Decision.phone(input), replay = replay,
            reasonEqual = row?.columns?.get(Column.REASON), consoleEqual = row?.columns?.get(Column.CONSOLE_ERROR),
            columns = row?.columns ?: emptyMap(), variants = runs, phoneMismatches = phoneMismatches
        )

        // windows only, no engine (skipped rows and engine failures keep their in_window in runs.csv)
        fun windowsOnly(): List<VariantRun> = variantsWithoutEngine(input)

        if (input.flags.any { it in SKIP }) return LoopDetail(input, null, null, record(RowStatus.SKIPPED, null, null, null, null, windowsOnly()))

        val base = try {
            engine.run(input)
        } catch (e: Exception) {
            val why = "${e::class.simpleName}: ${e.message?.lineSequence()?.firstOrNull()?.take(160) ?: ""}"
            return LoopDetail(input, null, null, record(RowStatus.ENGINE, EraGate.ENGINE_EXCEPTION, why, null, null, windowsOnly()))
        }
        val row = Compare.row(input, base)
        val cross = input.build.kind == EraKind.CROSS_VERSION
        var evidence: String? = null
        // a race can only change what autoISF() computed (variable_sens, factors); with an equal pre-step a differing
        // decision is an engine failure, whatever happened around the loop (DESIGN 6.3). With race evidence, a replay
        // with a state autoISF() may have read must reproduce the phone, otherwise the row is ENGINE too.
        val status = when {
            row.gatedOk                         -> if (cross) RowStatus.NOT_COMPARABLE else RowStatus.OK
            !RaceClassifier.preStepDiffers(row) -> RowStatus.ENGINE.also { evidence = RaceClassifier.PRE_STEP_EQUAL }
            else                                -> RaceClassifier.classify(input, base, tt)?.let { e ->
                RaceClassifier.confirm(input, base, e, around, engine).also { evidence = it.text }.status
            } ?: RowStatus.ENGINE.also { evidence = RaceClassifier.NO_EVIDENCE }
        }
        val replay = Decision.replay(base)

        val runs = variants?.variants?.map { v ->
            val vs = VariantCompiler.settings(v, input, zone, variants.phone)
            val s = vs.settings
            when {
                vs.error != null           -> failed(vs, vs.error)
                !vs.inWindow || s == null -> VariantRun(false, vs.compiled.rules, emptyList(), s?.clamps ?: emptyList(), replay, appliedKnobs = s?.applied?.toSet() ?: emptySet())
                else                       -> {
                    val r = try {
                        engine.run(input, s)
                    } catch (e: Exception) {
                        return@map failed(vs, VariantCompiler.errorText(e))
                    }
                    VariantRun(
                        true, vs.compiled.rules, s.approxReasons, s.clamps, Decision.replay(r), vs.changedKnobs, s.applied.toSet(),
                        s.scaleClamped, vs.compiled.overlap, vs.unverifiedSwitches
                    )
                }
            }
        } ?: emptyList()
        return LoopDetail(input, base, row, record(status, row.firstDiff?.label, evidence, replay, row, runs))
    }

    /** A variant that has no result in this loop (W07): its settings were refused, or the engine failed on them. */
    private fun failed(vs: VariantSettings, error: String): VariantRun {
        val s = vs.settings
        return VariantRun(
            true, vs.compiled.rules, emptyList(), s?.clamps ?: emptyList(), null, vs.changedKnobs, s?.applied?.toSet() ?: emptySet(),
            s?.scaleClamped == true, vs.compiled.overlap, vs.unverifiedSwitches, engineError = true, error = error
        )
    }

    /** The variants of one loop up to the settings, without running the engine (`check`, skipped rows). */
    fun variantsWithoutEngine(input: LoopInput): List<VariantRun> = variants?.variants?.map { v ->
        val vs = VariantCompiler.settings(v, input, zone, variants.phone)
        val s = vs.settings
        if (vs.error != null) failed(vs, vs.error)
        else VariantRun(
            vs.inWindow, vs.compiled.rules, if (vs.inWindow) s?.approxReasons ?: emptyList() else emptyList(), s?.clamps ?: emptyList(), null, vs.changedKnobs,
            s?.applied?.toSet() ?: emptySet(), s?.scaleClamped == true, vs.compiled.overlap, vs.unverifiedSwitches
        )
    } ?: emptyList()

    /**
     * `whatif check` on the imported loops: windows, settings and the `phone:` values, no engine (DESIGN 5.6).
     * Gives the warnings W01 to W06, W07 for settings a loop refuses (the engine does not run here), and the error E12.
     */
    fun check(source: LoopInputSource, range: TimeRange): VariantChecks {
        val file = requireNotNull(variants) { "check needs a variants file" }
        val records = ArrayList<LoopRecord>()
        source.forEach(range) { item ->
            if (item !is SourceItem.Loop || item.input.flags.any { it in SKIP }) return@forEach
            val input = item.input
            records += LoopRecord(
                input.timestamp, input.key.sourceId, input.rowId, input.utcOffsetMs, input.build, RowStatus.OK, null, emptyList(), null,
                null, null, null, null, null, null, null, null, null, null, emptyMap(), variantsWithoutEngine(input),
                VariantCompiler.phoneMismatches(file.phone, input)
            )
        }
        records.sortWith(LoopRecord.ORDER)
        return VariantChecks(file, zone).also { c -> records.forEach { c.add(it) } }
    }

    companion object {

        const val BATCH = 512
        /** How far past --to the pipeline reads, for the next loop of the last one (race confirmation). */
        const val LOOKAHEAD_MS = 60 * 60_000L
        /** How far before --from it reads, for the last loop without a temp target (race confirmation). */
        const val LOOKBACK_MS = 6 * 60 * 60_000L
        val SKIP = setOf(InputFlag.TZ_MISMATCH, InputFlag.NON_FINITE_INPUT, InputFlag.CONFLICT)
    }
}
