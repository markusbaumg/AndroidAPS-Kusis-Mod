package app.aaps.kusi.whatif.cli

import app.aaps.kusi.whatif.BuildInfo
import app.aaps.kusi.whatif.control.ControlRun
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.engine.oracle.InvokeOracle
import app.aaps.kusi.whatif.engine.oracle.OracleParity
import app.aaps.kusi.whatif.golden.GoldenCases
import app.aaps.kusi.whatif.golden.SyntheticExport
import app.aaps.kusi.whatif.golden.SyntheticLoops
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.SourceItem
import app.aaps.kusi.whatif.input.TimeRange
import app.aaps.kusi.whatif.input.db.DbExportSource
import app.aaps.kusi.whatif.input.db.ExportImporter
import app.aaps.kusi.whatif.input.db.ExportStore
import app.aaps.kusi.whatif.input.db.ImportException
import app.aaps.kusi.whatif.input.db.Manifest
import app.aaps.kusi.whatif.variants.Knobs
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.io.path.createDirectories

/** The commands of DESIGN 7.1 that part 1 provides. Output holds aggregates only, never a loop's values. */
class Commands(private val args: Args, private val out: PrintStream, private val zone: ZoneId) {

    private val home: Path get() = args.option("home")?.let { Path.of(it) } ?: ExportStore.defaultHome()
    private val store: ExportStore get() = ExportStore(home)

    private fun range() = TimeRange(args.dayStart("from", zone) ?: Long.MIN_VALUE, args.dayEnd("to", zone) ?: Long.MAX_VALUE)
    private fun limit(): Long = args.int("limit")?.toLong() ?: Long.MAX_VALUE

    fun buildLine(): String =
        "engine ${BuildInfo.ENGINE_COMMIT}, dosing fingerprint ${BuildInfo.DOSING_FINGERPRINT} over ${BuildInfo.DOSING_FILES} files" +
            if (BuildInfo.DOSING_DIRTY) ", DOSING TREE DIRTY" else ""

    private fun requireCleanDosing() {
        if (BuildInfo.DOSING_DIRTY && !args.flag("allow-dirty"))
            throw CliExit(ExitCode.INPUT, "the dosing code had uncommitted changes when this tool was built; rebuild, or pass --allow-dirty while developing")
    }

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
        out.println("classes: " + app.aaps.kusi.whatif.variants.KnobClass.entries.joinToString("; ") { "${it.code} = ${it.title}" })
        out.println()
        out.println("not supported in v1 (E02):")
        Knobs.unsupported.forEach { (k, why) -> out.println(String.format(Locale.ROOT, "  %-32s %s", k, why)) }
        return ExitCode.OK
    }

    private fun num(v: Double) = if (v == Math.rint(v)) v.toLong().toString() else v.toString()

    /** Control without variants (console only in part 1; control.csv and report.html come with the control gate). */
    fun control(): ExitCode {
        requireCleanDosing()
        val source = DbExportSource(store)
        if (source.manifests.isEmpty()) throw CliExit(ExitCode.INPUT, "no exports imported (whatif import <export.tar>)")
        out.println(buildLine())
        val run = ControlRun()
        val t0 = System.nanoTime()
        run.run(source, range(), limit())
        if (run.eras.isEmpty()) throw CliExit(ExitCode.INPUT, "no loops in the selected range")
        run.eras.values.forEach { out.print(it.format()) }
        out.println(String.format(Locale.ROOT, "control: %,d rows in %.1f s", run.eras.values.sumOf { it.rows }, (System.nanoTime() - t0) / 1e9))
        return if (run.pass) ExitCode.OK else ExitCode.GATE_FAIL
    }

    /** `selfcheck --oracle`: route A against the real invoke() on imported rows (after every AAPS upgrade). */
    fun selfcheck(): ExitCode {
        if (!args.flag("oracle")) throw CliExit(ExitCode.USAGE, "usage: whatif selfcheck --oracle [--limit N] [--from D] [--to D]")
        requireCleanDosing()
        val source = DbExportSource(store)
        if (source.manifests.isEmpty()) throw CliExit(ExitCode.INPUT, "no exports imported (whatif import <export.tar>)")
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
     * `selftest` (CI): fabricated loops -> real invoke() -> v36 and v32 databases -> import -> control. Every gated
     * column must agree in 100 % of the rows. Runs in --home (default: a new temporary folder, deleted after).
     */
    fun selftest(): ExitCode {
        var ok = golden() == ExitCode.OK
        val given = args.option("home")?.let { Path.of(it) }
        val dir = given ?: Files.createTempDirectory("whatif-selftest")
        try {
            ExportStore.privateDir(dir)
            val src = dir.resolve("selftest-sources").createDirectories()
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
            val run = ControlRun(WhatIfEngine())
            run.run(DbExportSource(selfStore), TimeRange())
            run.eras.values.forEach { out.print(it.format()) }
            for (s in run.eras.values) {
                val gated = s.gated()
                val perfect = s.engineErrors == 0L && s.skipped == 0L && gated.isNotEmpty() && gated.values.all { it.equal == it.total }
                if (!perfect) ok = false
            }
            if (EraKind.SAME_CODE !in run.eras || EraKind.CROSS_VERSION !in run.eras) ok = false
        } finally {
            if (given == null) dir.toFile().deleteRecursively()
        }
        out.println("selftest: " + if (ok) "PASS" else "FAIL")
        return if (ok) ExitCode.OK else ExitCode.GATE_FAIL
    }

    fun notYet(name: String): ExitCode = throw CliExit(ExitCode.USAGE, "'$name' is not in this build yet (What-If AutoISF part 2: variants, control gate, reports)")

    companion object {

        const val SELFTEST_LOOPS = 64
    }
}
