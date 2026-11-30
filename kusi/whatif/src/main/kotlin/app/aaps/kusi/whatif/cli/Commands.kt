package app.aaps.kusi.whatif.cli

import app.aaps.kusi.whatif.BuildInfo
import app.aaps.kusi.whatif.control.Column
import app.aaps.kusi.whatif.control.Compare
import app.aaps.kusi.whatif.control.Neighbours
import app.aaps.kusi.whatif.control.TtBoundaries
import app.aaps.kusi.whatif.control.Verdict
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.engine.oracle.InvokeOracle
import app.aaps.kusi.whatif.engine.oracle.OracleParity
import app.aaps.kusi.whatif.golden.GoldenCases
import app.aaps.kusi.whatif.golden.SyntheticExport
import app.aaps.kusi.whatif.golden.SyntheticLoops
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.kusi.whatif.input.SourceItem
import app.aaps.kusi.whatif.input.TimeRange
import app.aaps.kusi.whatif.input.WireInput
import app.aaps.kusi.whatif.input.db.DbExportSource
import app.aaps.kusi.whatif.input.db.ExportImporter
import app.aaps.kusi.whatif.input.db.ExportStore
import app.aaps.kusi.whatif.input.db.ImportException
import app.aaps.kusi.whatif.input.db.Manifest
import app.aaps.kusi.whatif.pipeline.Pipeline
import app.aaps.kusi.whatif.pipeline.PipelineResult
import app.aaps.kusi.whatif.report.CsvWriter
import app.aaps.kusi.whatif.report.Decision
import app.aaps.kusi.whatif.report.HtmlReport
import app.aaps.kusi.whatif.report.ReportContext
import app.aaps.kusi.whatif.report.VariantSummary
import app.aaps.kusi.whatif.variants.Diagnostic
import app.aaps.kusi.whatif.variants.KnobClass
import app.aaps.kusi.whatif.variants.Knobs
import app.aaps.kusi.whatif.variants.VariantFile
import app.aaps.kusi.whatif.variants.VariantFileException
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlin.io.path.exists
import kotlin.io.path.readText

/**
 * The commands of DESIGN 7.1. Console output holds aggregates (counts, percentages, totals), except `show`, which
 * the owner calls for one loop. Every file goes under the private home (`--out` may point elsewhere).
 */
class Commands(private val args: Args, private val out: PrintStream, private val zone: ZoneId, private val argv: List<String> = emptyList()) {

    private val home: Path get() = args.option("home")?.let { Path.of(it) } ?: ExportStore.defaultHome()
    private val store: ExportStore get() = ExportStore(home)

    private fun range() = TimeRange(args.dayStart("from", zone) ?: Long.MIN_VALUE, args.dayEnd("to", zone) ?: Long.MAX_VALUE)
    private fun limit(): Long = args.int("limit")?.toLong() ?: Long.MAX_VALUE
    private fun threads(): Int = (args.int("threads") ?: 1).also { if (it !in 1..64) throw CliExit(ExitCode.USAGE, "--threads takes 1..64") }
    private fun sep(): Char = when (val s = args.option("csv-sep") ?: ",") {
        ","  -> ','
        ";"  -> ';'
        else -> throw CliExit(ExitCode.USAGE, "--csv-sep is ',' or ';' (not '$s')")
    }

    fun buildLine(): String = HtmlReport.engineLine()

    private fun requireCleanDosing() {
        if (BuildInfo.DOSING_DIRTY && !args.flag("allow-dirty"))
            throw CliExit(ExitCode.INPUT, "the dosing code had uncommitted changes when this tool was built; rebuild, or pass --allow-dirty while developing")
    }

    private fun source(): DbExportSource {
        val source = exportSource()
        if (source.manifests.isEmpty()) throw CliExit(ExitCode.INPUT, "no exports imported (whatif import <export.tar>)")
        return source
    }

    /** All readable exports; a warning for each export folder whose manifest cannot be read (it is left out). */
    private fun exportSource(): DbExportSource {
        warnUnreadable()
        return DbExportSource(store)
    }

    private fun warnUnreadable() {
        for (id in store.unreadable()) out.println(
            if (id == ExportStore.OTHER_FOLDER) "warning: the exports folder holds a folder that is not an export; it is left out"
            else "warning: export $id has no readable manifest.json and is left out (whatif forget $id, then import the export again)"
        )
    }

    // ---- import, info, forget, knobs, golden ----
    fun import(): ExitCode {
        val src = args.positionals.singleOrNull() ?: throw CliExit(ExitCode.USAGE, "usage: whatif import <export.tar | folder | androidaps.db>")
        val result = try {
            ExportImporter(store).import(Path.of(src))
        } catch (e: ImportException) {
            throw CliExit(ExitCode.INPUT, "import failed: ${e.message}")
        }
        val m = result.manifest
        out.println((if (result.alreadyImported) "already imported: " else "imported: ") + describe(m))
        return ExitCode.OK
    }

    fun info(): ExitCode {
        out.println(buildLine())
        out.println("home: $home")
        val ms = store.manifests()
        warnUnreadable()
        if (ms.isEmpty()) out.println("no exports imported (whatif import <export.tar>)")
        ms.forEach { out.println(describe(it)) }
        return ExitCode.OK
    }

    private fun describe(m: Manifest): String = buildString {
        append(String.format(Locale.ROOT, "export %s: user_version %d, %,d loops", m.id, m.userVersion, m.rows))
        if (m.firstTimestamp != null && m.lastTimestamp != null) append(" ").append(day(m.firstTimestamp)).append(" .. ").append(day(m.lastTimestamp))
        if (m.legacyRows > 0) append(String.format(Locale.ROOT, ", %,d written by 3.4", m.legacyRows))
        if (m.eras.isNotEmpty()) append(", eras: ").append(m.eras.entries.joinToString { String.format(Locale.ROOT, "%s x %,d", it.key, it.value) })
    }

    private fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toString()

    fun forget(): ExitCode {
        val id = args.positionals.singleOrNull() ?: throw CliExit(ExitCode.USAGE, "usage: whatif forget <export-id>")
        val ok = try {
            store.forget(id)
        } catch (e: IllegalArgumentException) {
            throw CliExit(ExitCode.USAGE, e.message ?: "bad id")
        }
        out.println(if (ok) "deleted export $id" else "no export $id")
        return if (ok) ExitCode.OK else ExitCode.INPUT
    }

    fun golden(): ExitCode {
        val failed = GoldenCases.check()
        out.println("golden: ${GoldenCases.all.size - failed.size}/${GoldenCases.all.size} cases decide as the androidHostTest build")
        failed.forEach { out.println("  FAIL $it") }
        return if (failed.isEmpty()) ExitCode.OK else ExitCode.GATE_FAIL
    }

    fun knobs(): ExitCode {
        out.println(String.format(Locale.ROOT, "%-36s %-5s %-8s %-38s %-14s %s", "knob", "class", "type", "AAPS key", "range", "enters"))
        for (k in Knobs.all) {
            val range = if (k.min != null && k.max != null) "${num(k.min)}..${num(k.max)}" else ""
            out.println(String.format(Locale.ROOT, "%-36s %-5s %-8s %-38s %-14s %s", k.name, k.cls.code, k.type.name.lowercase(), k.keyName ?: "-", range, k.enters))
        }
        out.println()
        out.println("classes: " + KnobClass.entries.joinToString("; ") { "${it.code} = ${it.title}" })
        out.println("needs phone: " + Knobs.all.filter { it.needs.isNotEmpty() }.joinToString { "${it.name} (${it.needs.joinToString(" + ") { f -> f.yaml }})" })
        out.println()
        out.println("not supported in v1 (E02):")
        Knobs.unsupported.forEach { (k, why) -> out.println(String.format(Locale.ROOT, "  %-32s %s", k, why)) }
        return ExitCode.OK
    }

    private fun num(v: Double) = if (v == Math.rint(v)) v.toLong().toString() else v.toString()

    // ---- variants file ----
    private fun loadVariants(path: String): VariantFile {
        val p = Path.of(path)
        val name = p.fileName?.toString() ?: path
        val text = try {
            p.readText()
        } catch (_: NoSuchFileException) {
            throw CliExit(ExitCode.USAGE, "no such file: $path")
        }
        return try {
            VariantFile.parse(text, name)
        } catch (e: VariantFileException) {
            e.diagnostics.sortedWith(DIAG_ORDER).forEach { out.println(it.format(name)) }
            val errors = e.diagnostics.count { it.isError }
            throw CliExit(ExitCode.USAGE, "$errors error${if (errors == 1) "" else "s"} in $name (whatif knobs lists every knob; the README has the file format)")
        }
    }

    /** `check <variants.yaml>`: the file, then (when exports are imported) the windows and phone: values on the loops. */
    fun check(): ExitCode {
        val path = args.positionals.singleOrNull() ?: throw CliExit(ExitCode.USAGE, "usage: whatif check <variants.yaml> [--from D] [--to D]")
        val vf = loadVariants(path)
        out.println(String.format(Locale.ROOT, "check: %s: %d variants, %d rules, no errors", vf.fileName, vf.variants.size, vf.variants.sumOf { it.rules.size }))
        val source = exportSource()
        if (source.manifests.isEmpty()) {
            vf.warnings.sortedWith(DIAG_ORDER).forEach { out.println(it.format(vf.fileName)) }
            out.println("check: no exports imported, so the loop warnings (W01-W07) and E12 were not checked")
            return ExitCode.OK
        }
        val checks = Pipeline(zone, vf).check(source, range())
        out.println(String.format(Locale.ROOT, "check: %,d loops of %d export(s) in the selected range", checks.loops, source.manifests.size))
        val warnings = checks.warnings().values.flatten()
        val errors = checks.phoneErrors()
        (errors + warnings).sortedWith(DIAG_ORDER).forEach { out.println(it.format(vf.fileName)) }
        if (errors.isNotEmpty()) throw CliExit(ExitCode.USAGE, "${errors.size} error${if (errors.size == 1) "" else "s"} in ${vf.fileName}")
        out.println("check: OK" + if (warnings.isEmpty()) "" else " (${warnings.size} warnings)")
        return ExitCode.OK
    }

    // ---- control and run ----
    /** `control`: the control gate only -> control.csv + report.html. */
    fun control(): ExitCode {
        requireCleanDosing()
        val source = source()
        out.println(buildLine())
        val range = range()
        val result = Pipeline(zone, null, threads(), source.tempTargetBoundaries(range), limit()).run(source, range)
        if (result.records.isEmpty()) throw CliExit(ExitCode.INPUT, "no loops in the selected range")
        out.print(result.gate.format())
        val dir = outDir("control")
        CsvWriter(sep(), zone).control(result.records, dir.resolve(CsvWriter.CONTROL))
        writeReport(dir, context("control", result, null, emptyList(), true, listOf(CsvWriter.CONTROL), source))
        out.println(String.format(Locale.ROOT, "control: %,d rows in %.1f s, verdict %s", result.records.size, result.seconds, result.gate.verdict))
        out.println("report: ${dir.resolve(REPORT)}")
        return if (result.gate.verdict == Verdict.FAIL) ExitCode.GATE_FAIL else ExitCode.OK
    }

    /** `run <variants.yaml>`: gate first, then the variants -> the four CSV files + report.html. */
    fun run(): ExitCode {
        val path = args.positionals.singleOrNull() ?: throw CliExit(ExitCode.USAGE, "usage: whatif run <variants.yaml> [--from D] [--to D] [--threads N]")
        val vf = loadVariants(path)
        requireCleanDosing()
        val source = source()
        out.println(buildLine())
        val range = range()
        val result = Pipeline(zone, vf, threads(), source.tempTargetBoundaries(range), limit()).run(source, range)
        if (result.records.isEmpty()) throw CliExit(ExitCode.INPUT, "no loops in the selected range")
        out.print(result.gate.format())
        val checks = result.checks!!
        val phoneErrors = checks.phoneErrors()
        if (phoneErrors.isNotEmpty()) {
            phoneErrors.forEach { out.println(it.format(vf.fileName)) }
            throw CliExit(ExitCode.USAGE, "the phone: values do not reproduce the stored loops (E12); nothing written")
        }
        val failed = result.gate.verdict == Verdict.FAIL
        val force = args.flag("force")
        val dir = outDir("run")
        val csv = CsvWriter(sep(), zone)
        csv.control(result.records, dir.resolve(CsvWriter.CONTROL))
        if (failed && !force) {
            writeReport(dir, context("run", result, vf, emptyList(), false, listOf(CsvWriter.CONTROL), source))
            out.println("run: control gate FAIL, no variant results written (--force writes them anyway)")
            out.println("report: ${dir.resolve(REPORT)}")
            return ExitCode.GATE_FAIL
        }
        val warnings = checks.warnings()
        val summaries = VariantSummary.of(result.records, vf.variants, zone, warnings)
        csv.runs(result.records, summaries, dir.resolve(CsvWriter.RUNS))
        csv.summary(summaries, dir.resolve(CsvWriter.SUMMARY))
        csv.daily(summaries, dir.resolve(CsvWriter.DAILY))
        val files = listOf(CsvWriter.CONTROL, CsvWriter.RUNS, CsvWriter.SUMMARY, CsvWriter.DAILY)
        writeReport(dir, context("run", result, vf, summaries, true, files, source))
        warnings.values.flatten().sortedWith(DIAG_ORDER).forEach { out.println(it.format(vf.fileName)) }
        for (s in summaries) {
            val m = s.total
            out.println(
                String.format(
                    Locale.ROOT, "variant %-24s in window %,d, gated OK %,d; changed: SMB %,d, TBR %,d, insulinReq %,d, ISF %,d, loop level %,d; SMB %s%s",
                    s.variant.name, m.loopsInWindow, m.loopsGatedOk, m.smbChanged, m.tbrChanged, m.insreqChanged, m.isfChanged, m.loopLevelChanged,
                    m.dSmbPct?.let { String.format(Locale.ROOT, "%+.1f %%", it) } ?: "-", if (s.approx) " APPROX" else ""
                )
            )
        }
        out.println(String.format(Locale.ROOT, "run: %,d loops x %d variants in %.1f s", result.records.size, vf.variants.size, result.seconds))
        out.println("report: ${dir.resolve(REPORT)}")
        return if (failed) ExitCode.GATE_FAIL else ExitCode.OK
    }

    private fun context(cmd: String, r: PipelineResult, vf: VariantFile?, summaries: List<VariantSummary>, computed: Boolean, files: List<String>, source: DbExportSource) =
        ReportContext(
            command = cmd, commandLine = sanitizedCommandLine(argv), zone = zone, records = r.records, gate = r.gate, summaries = summaries, variants = vf,
            variantsComputed = computed, forced = args.flag("force"),
            warnings = r.checks?.warnings()?.values?.flatten() ?: emptyList(), csvFiles = files + REPORT, exportIds = source.manifests.map { it.id }
        )

    private fun writeReport(dir: Path, ctx: ReportContext) {
        val f = dir.resolve(REPORT)
        Files.writeString(f, HtmlReport.render(ctx))
        ExportStore.privateFile(f)
    }

    /** `--out`, else `<home>/reports/<yyyyMMdd-HHmmss>-<cmd>/` (DESIGN 7.1); folders 700. */
    private fun outDir(cmd: String): Path {
        args.option("out")?.let { return ExportStore.privateDir(Path.of(it)) }
        store.ensure()
        ExportStore.privateDir(store.reports)
        val stamp = LocalDateTime.now(zone).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT))
        var dir = store.reports.resolve("$stamp-$cmd")
        var k = 2
        while (dir.exists()) dir = store.reports.resolve("$stamp-$cmd-${k++}")
        return ExportStore.privateDir(dir)
    }

    // ---- show ----
    /** `show <YYYY-MM-DDTHH:MM> [--variants F] [--json]`: one loop in detail (the loop nearest that local time, within 5 min). */
    fun show(): ExitCode {
        val text = args.positionals.singleOrNull() ?: throw CliExit(ExitCode.USAGE, "usage: whatif show <YYYY-MM-DDTHH:MM> [--variants F] [--json]")
        val at = try {
            LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            throw CliExit(ExitCode.USAGE, "show takes a local time YYYY-MM-DDTHH:MM, for example 2026-01-01T13:05")
        }
        val vf = args.option("variants")?.let { loadVariants(it) }
        val source = source()
        val window = TimeRange(at - SHOW_WINDOW_MS, at + SHOW_WINDOW_MS)
        var best: SourceItem? = null
        source.forEach(window) { item -> if (best == null || kotlin.math.abs(item.key.timestamp - at) < kotlin.math.abs(best!!.key.timestamp - at)) best = item }
        val item = best ?: throw CliExit(ExitCode.INPUT, "no loop within 5 minutes of $text")
        if (item is SourceItem.Failed) throw CliExit(ExitCode.INPUT, "the loop at ${local(item.key.timestamp)} could not be decoded: ${item.reason.lineSequence().first()}")
        val input = (item as SourceItem.Loop).input
        if (args.flag("json")) {
            out.println(WireInput.encode(input))
            return ExitCode.OK
        }
        // the loops around it, for the race confirmation (RaceClassifier.confirm)
        var next: LoopInput? = null
        var profileTarget: Double? = null
        source.forEach(TimeRange(input.timestamp - Pipeline.LOOKBACK_MS, input.timestamp + Pipeline.LOOKAHEAD_MS)) {
            val l = (it as? SourceItem.Loop)?.input ?: return@forEach
            if (l.timestamp < input.timestamp && l.tempTarget == null) profileTarget = l.profile.target_bg
            if (l.timestamp > input.timestamp && next == null) next = l
        }
        showLoop(input, Neighbours(next, profileTarget), vf, source.tempTargetBoundaries(window))
        return ExitCode.OK
    }

    private fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    private fun showLoop(input: LoopInput, around: Neighbours, vf: VariantFile?, tt: TtBoundaries) {
        val pipeline = Pipeline(zone, vf, 1, tt)
        val d = pipeline.detail(input, WhatIfEngine(), around)
        val r = d.record
        out.println("loop ${local(input.timestamp)} ($zone), export ${input.key.sourceId} row ${input.rowId}, ${input.build.kind} ${input.build.label}")
        out.println("status ${r.status}" + (r.firstDiff?.let { ", first difference $it" } ?: "") + (r.evidence?.let { ", evidence: $it" } ?: "") +
            if (r.flags.isNotEmpty()) ", flags ${r.flags.joinToString("|")}" else "")
        out.println()
        out.println("inputs (provenance):")
        val gs = input.glucoseStatus
        val p = input.profile
        fun prov(f: app.aaps.kusi.whatif.input.InputField) = (input.provenance[f]?.name ?: "-").padEnd(15)
        out.println("  glucose status   ${prov(app.aaps.kusi.whatif.input.InputField.GLUCOSE_STATUS)} bg ${gs.glucose}, delta ${gs.delta}, short ${gs.shortAvgDelta}, long ${gs.longAvgDelta}, " +
            "read ${Math.round((input.timestamp - gs.date) / 1000.0)} s before the loop, parabola acc ${gs.bgAcceleration} corr ${gs.corrSqu} ${gs.parabolaMinutes} m, dura ${gs.duraISFminutes} m at ${gs.duraISFaverage}")
        out.println("  current temp     ${prov(app.aaps.kusi.whatif.input.InputField.CURRENT_TEMP)} rate ${input.currentTemp.rate}, duration ${input.currentTemp.duration}, running ${input.currentTemp.minutesrunning}")
        input.iob.firstOrNull()?.let { i -> out.println("  IOB              ${prov(app.aaps.kusi.whatif.input.InputField.IOB)} iob ${i.iob}, basal iob ${i.basaliob}, activity ${i.activity} (${input.iob.size} points)") }
        out.println("  profile          ${prov(app.aaps.kusi.whatif.input.InputField.PROFILE)} ISF ${p.sens}, variable_sens ${p.variable_sens}, target ${p.target_bg} (${p.min_bg}..${p.max_bg}), " +
            "autoISF ${p.enable_autoISF} ${p.autoISF_min}..${p.autoISF_max}, max_iob ${p.max_iob}, max_basal ${p.max_basal}, current basal ${p.current_basal}, iobTH ${p.iob_threshold_percent} %")
        out.println("  autosens         ${prov(app.aaps.kusi.whatif.input.InputField.AUTOSENS)} ratio ${input.autosens.ratio}")
        out.println("  meal             ${prov(app.aaps.kusi.whatif.input.InputField.MEAL)} COB ${input.meal.mealCOB}, carbs ${input.meal.carbs}, slopes ${input.meal.slopeFromMaxDeviation} / ${input.meal.slopeFromMinDeviation}")
        out.println("  derived          ${prov(app.aaps.kusi.whatif.input.InputField.MICRO_BOLUS_ALLOWED)} microBolusAllowed ${input.microBolusAllowed}, flat BGs ${input.flatBGsDetected}, " +
            "activity ${input.activity.category.label} ${input.activity.state.ratio}, temp target ${input.tempTarget?.let { "${it.low}..${it.high}" } ?: "none"}")
        input.deviations.forEach { out.println("  deviation        $it") }
        out.println()
        out.println(String.format(Locale.ROOT, "%-22s %-24s %-24s %s", "column", "phone", "replay", "equal"))
        val ph = r.phone
        val rp = r.replay
        fun line(name: String, a: Any?, b: Any?, eq: Boolean?) = out.println(String.format(Locale.ROOT, "%-22s %-24s %-24s %s", name, a ?: "-", b ?: "-", when (eq) { null -> ""; true -> "yes"; false -> "NO" }))
        val cols = r.columns
        line("units", ph?.units, rp?.units, cols[Column.UNITS])
        line("rate", ph?.rate, rp?.rate, cols[Column.RATE])
        line("duration", ph?.duration, rp?.duration, cols[Column.DURATION])
        line("insulinReq", ph?.insulinReq, rp?.insulinReq, cols[Column.INSULIN_REQ])
        line("eventualBG", ph?.eventualBG, rp?.eventualBG, cols[Column.EVENTUAL_BG])
        line("variable_sens", ph?.variableSens, rp?.variableSens, cols[Column.VARIABLE_SENS])
        line("sensitivityRatio", ph?.sensitivityRatio, rp?.sensitivityRatio, cols[Column.SENSITIVITY_RATIO])
        line("acce / bg / pp / dura", listOf(ph?.acce, ph?.bgf, ph?.pp, ph?.dura).joinToString("/"), listOf(rp?.acce, rp?.bgf, rp?.pp, rp?.dura).joinToString("/"), cols[Column.AUTOISF_FACTORS] ?: cols[Column.PRINTED_FACTORS])
        line("final factor", ph?.final, rp?.final, null)
        line("smbOn / reason", "${ph?.smbOn}/${ph?.smbOffReason}", "${rp?.smbOn}/${rp?.smbOffReason}", cols[Column.SMB_ON])
        line("loop power level", ph?.loop, rp?.loop, cols[Column.LOOP_LEVEL])
        line("SMB ratio", ph?.smbRatio, rp?.smbRatio?.let { Compare.r2(it) }, cols[Column.SMB_RATIO])
        line("carbsReq", input.phone?.carbsReq, d.replay?.rt?.carbsReq, cols[Column.CARBS_REQ])
        line("carbsReqWithin", input.phone?.carbsReqWithin, d.replay?.rt?.carbsReqWithin, cols[Column.CARBS_REQ_WITHIN])
        val phoneRt = input.phone
        val replayRt = d.replay?.rt
        if (phoneRt != null && replayRt != null) {
            out.println()
            out.println("reason " + if (cols[Column.REASON] == true) "(equal)" else "(differs)")
            out.println("  phone:  ${phoneRt.reason}")
            if (cols[Column.REASON] != true) out.println("  replay: ${replayRt.reason}")
            val a = phoneRt.consoleError ?: emptyList()
            val b = replayRt.consoleError ?: emptyList()
            out.println("consoleError " + if (a == b) "(equal, ${a.size} lines)" else "(differs: - only phone, + only replay)")
            if (a != b) {
                (a - b.toSet()).forEach { out.println("  - $it") }
                (b - a.toSet()).forEach { out.println("  + $it") }
            }
        }
        if (vf != null) {
            out.println()
            out.println(String.format(Locale.ROOT, "%-24s %-9s %-6s %-8s %-8s %-5s %-9s %-8s %-7s %-9s %s", "variant", "in window", "rules", "SMB", "rate", "dur", "insReq", "vsens", "final", "loop", "changed"))
            r.variants.forEachIndexed { i, v ->
                val x: Decision? = v.decision
                out.println(String.format(Locale.ROOT, "%-24s %-9s %-6s %-8s %-8s %-5s %-9s %-8s %-7s %-9s %s", vf.variants[i].name, if (v.inWindow) "yes" else "no",
                    v.rules.joinToString("|").ifEmpty { "-" }, x?.units ?: "-", x?.rate ?: "-", x?.duration ?: "-", x?.insulinReq ?: "-",
                    x?.variableSens?.let { String.format(Locale.ROOT, "%.1f", it) } ?: "-", x?.final?.let { String.format(Locale.ROOT, "%.3f", it) } ?: "-", x?.loop ?: "-",
                    if (rp != null && x != null) app.aaps.kusi.whatif.report.Changes.text(rp, x).ifEmpty { "-" } else "-"))
                if (v.clamps.isNotEmpty()) out.println("    clamps: ${v.clamps.joinToString("; ")}")
            }
        }
    }

    // ---- selfcheck, selftest ----
    /** `selfcheck --oracle`: route A against the real invoke() on imported rows (after every AAPS upgrade). */
    fun selfcheck(): ExitCode {
        if (!args.flag("oracle")) throw CliExit(ExitCode.USAGE, "usage: whatif selfcheck --oracle [--limit N] [--from D] [--to D]")
        requireCleanDosing()
        val source = source()
        out.println(buildLine())
        val parity = OracleParity()
        val limit = limit()
        var n = 0L
        var identical = 0L
        var errors = 0L
        val diffs = LinkedHashMap<String, Long>()
        source.forEach(range()) { item ->
            if (n >= limit || item !is SourceItem.Loop || item.input.flags.isNotEmpty()) return@forEach
            n++
            try {
                val o = parity.check(item.input)
                if (o.identical) identical++ else diffs[o.firstDiff!!] = (diffs[o.firstDiff] ?: 0L) + 1
            } catch (e: Exception) {
                if (errors++ < 3) System.err.println("oracle error (${e::class.simpleName}): ${e.message?.take(200)}")
            }
        }
        out.println(String.format(Locale.ROOT, "selfcheck --oracle: %,d rows, route A = real invoke() in %,d (%.3f %%), errors %,d", n, identical, if (n == 0L) 0.0 else 100.0 * identical / n, errors))
        diffs.forEach { (k, v) -> out.println(String.format(Locale.ROOT, "  first difference %-18s %,d", k, v)) }
        return if (n > 0 && identical == n) ExitCode.OK else ExitCode.GATE_FAIL
    }

    /**
     * `selftest` (CI): fabricated loops -> real invoke() -> v36 and v32 databases -> import -> control (every gated
     * column 100 %, verdict PASS) -> the sample variants -> the four CSV files and the report (self-contained).
     * Runs in --home (default: a new temporary folder, deleted after).
     */
    fun selftest(): ExitCode {
        var ok = golden() == ExitCode.OK
        val given = args.option("home")?.let { Path.of(it) }
        val dir = given ?: Files.createTempDirectory("whatif-selftest")
        try {
            ExportStore.privateDir(dir)
            val src = ExportStore.privateDir(dir.resolve("selftest-sources"))
            val selfStore = ExportStore(dir.resolve("home"))
            val oracle = InvokeOracle()
            for (schema in listOf(36, 32)) {
                // the 3.4 export lies a day before the 4.0 one, as on the phone
                val start = if (schema == 32) SyntheticLoops.START - 86_400_000L else SyntheticLoops.START
                val rows = SyntheticExport.rows(SyntheticLoops.generate(SELFTEST_LOOPS, seed = schema.toLong(), start = start), oracle)
                val db = src.resolve("selftest-v$schema.db")
                SyntheticExport.write(db, schema, rows)
                val m = ExportImporter(selfStore).import(db).manifest
                out.println("selftest: imported " + describe(m))
            }
            val source = DbExportSource(selfStore)
            val sample = VariantFile.parse(sampleVariants(), "sample-variants.yaml")
            val result = Pipeline(zone, sample, 1, source.tempTargetBoundaries(TimeRange())).run(source, TimeRange())
            out.print(result.gate.format())
            for (s in result.gate.eras.values) {
                val gated = s.gated()
                val perfect = s.skipped == 0L && s.engine == 0L && s.race == 0L && gated.isNotEmpty() && gated.values.all { it.equal == it.total }
                if (!perfect) ok = false
            }
            if (EraKind.SAME_CODE !in result.gate.eras || EraKind.CROSS_VERSION !in result.gate.eras || result.gate.verdict != Verdict.PASS) ok = false
            val summaries = VariantSummary.of(result.records, sample.variants, zone, result.checks!!.warnings())
            val outDir = ExportStore.privateDir(dir.resolve("selftest-report"))
            val csv = CsvWriter(',', zone)
            csv.control(result.records, outDir.resolve(CsvWriter.CONTROL))
            csv.runs(result.records, summaries, outDir.resolve(CsvWriter.RUNS))
            csv.summary(summaries, outDir.resolve(CsvWriter.SUMMARY))
            csv.daily(summaries, outDir.resolve(CsvWriter.DAILY))
            val html = HtmlReport.render(
                ReportContext("selftest", "whatif selftest", zone, result.records, result.gate, summaries, sample, true, false,
                    result.checks.warnings().values.flatten(), listOf(CsvWriter.CONTROL, CsvWriter.RUNS, CsvWriter.SUMMARY, CsvWriter.DAILY, REPORT), source.manifests.map { it.id })
            )
            ExportStore.privateFile(Files.writeString(outDir.resolve(REPORT), html))
            val lines = Files.readAllLines(outDir.resolve(CsvWriter.RUNS)).size - 1
            val selfContained = SELF_CONTAINED_DENY.none { html.contains(it, ignoreCase = true) } && html.length < MAX_REPORT_BYTES && !html.contains(dir.toString())
            val anyChange = summaries.any { it.total.smbChanged + it.total.isfChanged > 0 }
            out.println(String.format(Locale.ROOT, "selftest: %d sample variants on %,d loops: runs.csv %,d lines, report %,d bytes, self-contained %s", sample.variants.size, result.records.size, lines, html.length, selfContained))
            if (!selfContained || lines != result.records.size * sample.variants.size || !anyChange) ok = false
        } finally {
            if (given == null) dir.toFile().deleteRecursively()
        }
        out.println("selftest: " + if (ok) "PASS" else "FAIL")
        return if (ok) ExitCode.OK else ExitCode.GATE_FAIL
    }

    companion object {

        const val SELFTEST_LOOPS = 64
        const val REPORT = "report.html"
        const val MAX_REPORT_BYTES = 5_000_000
        private const val SHOW_WINDOW_MS = 5 * 60_000L

        /** What a self-contained report must not hold (DESIGN 7.3, HtmlSelfContainedTest). */
        val SELF_CONTAINED_DENY = listOf("http:", "https:", "@import", "url(", "src=", "<link", "//cdn")

        private val DIAG_ORDER = compareBy<Diagnostic>({ if (it.isError) 0 else 1 }, { it.pos?.line ?: Int.MAX_VALUE }, { it.pos?.column ?: 0 }, { it.code })

        fun sampleVariants(): String =
            (Commands::class.java.getResourceAsStream("/whatif/sample-variants.yaml") ?: error("missing sample-variants.yaml")).bufferedReader().use { it.readText() }

        /**
         * The command line for the report footer (DESIGN 7.3): `--home` and `--out` values become `<home>` / `<out>`, and every
         * other path keeps only its file name, so no path, user or host name reaches the page.
         */
        fun sanitizedCommandLine(argv: List<String>): String {
            val out = mutableListOf("whatif")
            var i = 0
            fun clean(key: String?, v: String) = when (key) {
                "home" -> "<home>"
                "out"  -> "<out>"
                else   -> if (v.contains('/') || v.contains('\\')) (Path.of(v).fileName?.toString() ?: "<path>") else v
            }
            while (i < argv.size) {
                val a = argv[i]
                when {
                    a.startsWith("--") && a.contains('=')                                -> a.substring(2).substringBefore('=').let { k -> out += "--$k=" + clean(k, a.substringAfter('=')) }
                    a.startsWith("--") && a.substring(2) in Args.OPTIONS && i + 1 < argv.size -> {
                        out += a
                        out += clean(a.substring(2), argv[++i])
                    }

                    else                                                                -> out += clean(null, a)
                }
                i++
            }
            return out.joinToString(" ")
        }
    }
}
