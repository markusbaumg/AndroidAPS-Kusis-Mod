package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.cli.Cli
import app.aaps.kusi.whatif.cli.Commands
import app.aaps.kusi.whatif.golden.SyntheticExport
import app.aaps.kusi.whatif.golden.SyntheticLoops
import app.aaps.kusi.whatif.input.ListSource
import app.aaps.kusi.whatif.input.SourceItem
import app.aaps.kusi.whatif.input.TimeRange
import app.aaps.kusi.whatif.input.WireInput
import app.aaps.kusi.whatif.input.db.ExportStore
import app.aaps.kusi.whatif.input.db.RawRow
import app.aaps.kusi.whatif.pipeline.Pipeline
import app.aaps.kusi.whatif.pipeline.PipelineResult
import app.aaps.kusi.whatif.report.CsvWriter
import app.aaps.kusi.whatif.report.HtmlReport
import app.aaps.kusi.whatif.report.ReportContext
import app.aaps.kusi.whatif.report.VariantSummary
import app.aaps.kusi.whatif.variants.VariantFile
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.net.InetAddress
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.time.ZoneId
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readBytes
import kotlin.io.path.readLines
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The outputs (DESIGN 7.1-7.4): the CSV columns, byte-identical CSV files for any input order and thread count,
 * the self-contained report without paths or names, private files, the JSON form of a loop and the CLI.
 */
class ReportOutputTest {

    private val zone = ZoneId.of("Europe/Zurich")
    private val dir: Path = Files.createTempDirectory("whatif-out")
    private val sample by lazy { VariantFile.parse(Commands.sampleVariants(), "sample-variants.yaml") }
    private val items: List<SourceItem> by lazy { Fixtures.replayInputs.map { SourceItem.Loop(it) } }

    @AfterTest
    fun cleanup() {
        dir.toFile().deleteRecursively()
    }

    private fun run(items: List<SourceItem>, threads: Int): PipelineResult = Pipeline(zone, sample, threads).run(ListSource(items), TimeRange())

    private fun writeAll(r: PipelineResult, out: Path): Path {
        Files.createDirectories(out)
        val summaries = VariantSummary.of(r.records, sample.variants, zone, r.checks!!.warnings())
        val csv = CsvWriter(',', zone)
        csv.control(r.records, out.resolve(CsvWriter.CONTROL))
        csv.runs(r.records, summaries, out.resolve(CsvWriter.RUNS))
        csv.summary(summaries, out.resolve(CsvWriter.SUMMARY))
        csv.daily(summaries, out.resolve(CsvWriter.DAILY))
        out.resolve(Commands.REPORT).writeText(HtmlReport.render(context(r, summaries)))
        return out
    }

    private fun context(r: PipelineResult, summaries: List<VariantSummary>) = ReportContext(
        "run", Commands.sanitizedCommandLine(listOf("run", dir.resolve("sample-variants.yaml").toString(), "--home", dir.toString())), zone, r.records, r.gate,
        summaries, sample, true, false, r.checks!!.warnings().values.flatten(),
        listOf(CsvWriter.CONTROL, CsvWriter.RUNS, CsvWriter.SUMMARY, CsvWriter.DAILY, Commands.REPORT), listOf("fixture")
    )

    @Test
    fun csvHeadersAreExactlyTheDesignColumns() {
        val out = writeAll(run(items, 1), dir.resolve("a"))
        fun header(f: String) = out.resolve(f).readLines().first()
        assertEquals(
            "ts_utc,ts_local,export_id,row_id,era,build,status,first_diff,input_flags,bg,tt," +
                "phone_smb,replay_smb,phone_rate,replay_rate,phone_dur,replay_dur,phone_insreq,replay_insreq," +
                "phone_evbg,replay_evbg,phone_vsens,replay_vsens,phone_sensratio,replay_sensratio," +
                "phone_acce,replay_acce,phone_bgf,replay_bgf,phone_pp,replay_pp,phone_dura,replay_dura,phone_final,replay_final," +
                "phone_smbon,replay_smbon,phone_loop,replay_loop,phone_smbratio,replay_smbratio,reason_equal,console_equal,evidence",
            header(CsvWriter.CONTROL)
        )
        assertEquals(
            "variant,ts_utc,ts_local,control_status,in_window,rules,approx,clamps,bg,delta,iob,cob,tt," +
                "base_smb,var_smb,d_smb,base_rate,var_rate,base_dur,var_dur," +
                "base_tbr_net30,var_tbr_net30,d_tbr_net30," +
                "base_insreq,var_insreq,d_insreq,base_evbg,var_evbg," +
                "base_vsens,var_vsens,d_vsens,base_sensratio,var_sensratio," +
                "base_acce,var_acce,base_bgf,var_bgf,base_pp,var_pp,base_dura,var_dura,base_final,var_final," +
                "base_loop,var_loop,base_smbratio,var_smbratio,base_smbon,var_smbon,var_smboff_reason," +
                "changed",
            header(CsvWriter.RUNS)
        )
        val metrics = "loops_total,loops_in_window,loops_gated_ok,smb_changed,tbr_changed,insreq_changed,isf_changed," +
            "loop_level_changed,base_smb_u,var_smb_u,d_smb_u,d_smb_pct,base_tbr_net30_u,var_tbr_net30_u,d_tbr_net30_u," +
            "mean_base_vsens,mean_var_vsens,mean_base_final,mean_var_final"
        assertEquals("variant,note,$metrics,approx,warnings", header(CsvWriter.SUMMARY))
        assertEquals("variant,date,$metrics", header(CsvWriter.DAILY))
        // one line per loop, per loop x variant, per variant; every line as many cells as the header
        val n = items.size
        assertEquals(n + 1, out.resolve(CsvWriter.CONTROL).readLines().size)
        assertEquals(n * sample.variants.size + 1, out.resolve(CsvWriter.RUNS).readLines().size)
        assertEquals(sample.variants.size + 1, out.resolve(CsvWriter.SUMMARY).readLines().size)
        for (f in listOf(CsvWriter.CONTROL, CsvWriter.RUNS, CsvWriter.DAILY)) {
            val lines = out.resolve(f).readLines()
            val cols = lines.first().split(',').size
            assertTrue(lines.all { it.split(',').size == cols }, f)
        }
        // the sample variants change something on the fixtures
        assertTrue(out.resolve(CsvWriter.RUNS).readLines().drop(1).any { it.substringAfterLast(',').isNotEmpty() })
    }

    @Test
    fun csvFilesAreByteIdenticalForAnyInputOrderAndThreadCount() {
        val a = writeAll(run(items, 1), dir.resolve("a"))
        val b = writeAll(run(items.shuffled(Random(11)), 4), dir.resolve("b"))
        val c = writeAll(run(items.reversed(), 1), dir.resolve("c"))
        for (f in listOf(CsvWriter.CONTROL, CsvWriter.RUNS, CsvWriter.SUMMARY, CsvWriter.DAILY, Commands.REPORT)) {
            assertContentEquals(a.resolve(f).readBytes(), b.resolve(f).readBytes(), f)
            assertContentEquals(a.resolve(f).readBytes(), c.resolve(f).readBytes(), f)
        }
        // ';' for Excel with Swiss settings, '.' decimals stay
        val semi = dir.resolve("semi.csv")
        CsvWriter(';', zone).control(run(items, 1).records, semi)
        assertTrue(semi.readLines().first().startsWith("ts_utc;ts_local;"))
        assertFalse(semi.readText().contains(Regex("""\d,\d""")))
    }

    @Test
    fun theReportIsSelfContainedAndNamesNoPathUserOrHost() {
        val html = writeAll(run(items, 1), dir.resolve("a")).resolve(Commands.REPORT).readText()
        assertTrue(html.length < Commands.MAX_REPORT_BYTES)
        for (d in Commands.SELF_CONTAINED_DENY + listOf("<iframe", "<img", "@font-face")) assertFalse(html.contains(d, ignoreCase = true), d)
        val forbidden = listOfNotNull(
            System.getProperty("user.name"), System.getProperty("user.home"), System.getProperty("java.io.tmpdir").trimEnd('/'), dir.toString(),
            runCatching { InetAddress.getLocalHost().hostName }.getOrNull()
        ).filter { it.length >= 3 }
        for (f in forbidden) assertFalse(html.contains(f), "report holds a local name or path")
        assertTrue(html.contains("<code>whatif run sample-variants.yaml --home &lt;home&gt;</code>"))
        assertTrue(html.startsWith("<!doctype html>"))
        assertEquals(1, Regex("<script>").findAll(html).count())
    }

    @Test
    fun commandLinesKeepNoPath() {
        assertEquals(
            "whatif run v.yaml --home <home> --out=<out> --from 2026-12-01 --threads 4",
            Commands.sanitizedCommandLine(listOf("run", "/somewhere/deep/v.yaml", "--home", "/a/b", "--out=/c/d", "--from", "2026-12-01", "--threads", "4"))
        )
        assertEquals("whatif import export.tar", Commands.sanitizedCommandLine(listOf("import", "C:\\data\\export.tar".replace('\\', '/'))))
    }

    @Test
    fun aLoopSurvivesTheJsonForm() {
        for (i in Fixtures.replayInputs.take(6)) {
            val text = WireInput.encode(i)
            val back = WireInput.decode(text)
            assertEquals(text, WireInput.encode(back))
            assertEquals(i.key, back.key)
            assertEquals(i.rowId, back.rowId)
            assertEquals(i.profile, back.profile)
            assertEquals(i.glucoseStatus, back.glucoseStatus)
        }
    }

    // ---- CLI: check, run, show and the private output folder ----

    private val home: Path get() = dir.resolve("home")

    private fun cli(vararg a: String): Pair<Int, String> {
        val buf = ByteArrayOutputStream()
        val code = Cli.run(arrayOf(*a, "--home", home.toString()), PrintStream(buf), PrintStream(ByteArrayOutputStream()))
        return code to buf.toString()
    }

    private fun importSynthetic() {
        val db = dir.resolve("cli.db")
        SyntheticExport.write(db, 36, SyntheticExport.rows(SyntheticLoops.generate(24, seed = 36L)))
        assertEquals(0, cli("import", db.toString()).first)
    }

    private fun perms(p: Path) = PosixFilePermissions.toString(Files.getPosixFilePermissions(p))

    @Test
    fun cliCheckRunShow() {
        val sampleFile = dir.resolve("sample-variants.yaml").also { it.writeText(Commands.sampleVariants()) }
        // without exports: the file only
        val (c0, t0) = cli("check", sampleFile.toString())
        assertEquals(0, c0, t0)
        assertTrue(t0.contains("8 variants"), t0)
        // a file with errors: exit 2, every error with its place
        val bad = dir.resolve("bad.yaml").also { it.writeText("version: 1\nvariants:\n  a:\n    set: { autoIsf_max: 1.5 }\n") }
        val (c1, t1) = cli("check", bad.toString())
        assertEquals(2, c1)
        assertTrue(t1.contains("E01 bad.yaml:4:12 unknown knob 'autoIsf_max'"), t1)
        assertEquals(2, cli("run", bad.toString(), "--allow-dirty").first)

        importSynthetic()
        val (c2, t2) = cli("check", sampleFile.toString())
        assertEquals(0, c2, t2)
        assertTrue(t2.contains("24 loops"), t2)

        val (c3, t3) = cli("run", sampleFile.toString(), "--allow-dirty", "--threads", "2")
        assertEquals(0, c3, t3)
        assertTrue(t3.contains("SAME_CODE 24 rows: PASS"), t3)
        assertTrue(t3.contains("run: 24 loops x 8 variants"), t3)
        // <home>/reports/<time>-run/ with 700, files 600
        val reports = home.resolve("reports")
        val out = reports.listDirectoryEntries().single()
        assertTrue(out.name.endsWith("-run"), out.name)
        assertEquals("rwx------", perms(reports))
        assertEquals("rwx------", perms(out))
        assertEquals(setOf("control.csv", "runs.csv", "summary.csv", "daily.csv", "report.html"), out.listDirectoryEntries().map { it.name }.toSet())
        out.listDirectoryEntries().forEach { assertEquals("rw-------", perms(it), it.name) }
        assertFalse(out.resolve("report.html").readText().contains(dir.toString()))

        // --out, control only
        val (c4, t4) = cli("control", "--allow-dirty", "--out", dir.resolve("ctl").toString(), "--csv-sep", ";")
        assertEquals(0, c4, t4)
        assertEquals(setOf("control.csv", "report.html"), dir.resolve("ctl").listDirectoryEntries().map { it.name }.toSet())

        // E12: phone values that do not reproduce the loops stop the run, nothing new is written
        val e12 = dir.resolve("e12.yaml").also { it.writeText("version: 1\nphone: { patient_type: adult, max_iob_setting: 0.5 }\nvariants:\n  a:\n    set: { max_iob: 1 }\n") }
        val (c5, t5) = cli("run", e12.toString(), "--allow-dirty")
        assertEquals(2, c5, t5)
        assertTrue(t5.contains("E12 e12.yaml phone.max_iob_setting 0.5 does not reproduce the stored max_iob in 24 loops"), t5)
        assertEquals(1, reports.listDirectoryEntries().size)

        // show: the loop nearest a local time, and its JSON form
        val first = SyntheticLoops.START
        val at = java.time.Instant.ofEpochMilli(first).atZone(zone).toLocalDateTime().withSecond(0).withNano(0).plusMinutes(1).toString()
        val (c6, t6) = cli("show", at, "--variants", sampleFile.toString())
        assertEquals(0, c6, t6)
        assertTrue(t6.contains("status OK"), t6)
        assertTrue(t6.contains("night-max-x0.8"), t6)
        val (c7, t7) = cli("show", at, "--json")
        assertEquals(0, c7, t7)
        assertEquals(first, WireInput.decode(t7).timestamp)
        assertEquals(4, cli("show", "1999-01-01T00:00").first)
        assertEquals(2, cli("show", "yesterday").first)
    }

    @Test
    fun aFailedGateComputesNoVariantUnlessForced() {
        // the phone's insulinReq changed in every row: the replay differs without a confirmed race (ENGINE)
        val rows = SyntheticExport.rows(SyntheticLoops.generate(24, seed = 36L)).map { r ->
            RawRow(r.id, r.timestamp, r.utcOffset, r.algorithm, r.glucoseStatusJson, r.currentTempJson, r.iobDataJson, r.profileJson, r.autosensDataJson, r.mealDataJson,
                r.resultJson.replace("\"insulinReq\":", "\"insulinReq\":123,\"x_insulinReq\":"))
        }
        val db = dir.resolve("bad.db").also { SyntheticExport.write(it, 36, rows) }
        assertEquals(0, cli("import", db.toString()).first)
        val sampleFile = dir.resolve("sample-variants.yaml").also { it.writeText(Commands.sampleVariants()) }
        val (c1, t1) = cli("run", sampleFile.toString(), "--allow-dirty", "--out", dir.resolve("o1").toString())
        assertEquals(3, c1, t1)
        assertTrue(t1.contains("SAME_CODE 24 rows: FAIL"), t1)
        assertTrue(t1.contains("no variant results written"), t1)
        assertEquals(setOf("control.csv", "report.html"), dir.resolve("o1").listDirectoryEntries().map { it.name }.toSet())
        val statuses = dir.resolve("o1/control.csv").readLines().drop(1).map { it.split(',')[6] }.groupingBy { it }.eachCount()
        // (a loop whose result has no insulinReq stays OK)
        assertTrue(statuses.getValue("ENGINE") >= 20, statuses.toString())
        val (c2, t2) = cli("run", sampleFile.toString(), "--allow-dirty", "--force", "--out", dir.resolve("o2").toString())
        assertEquals(3, c2, t2)
        assertEquals(5, dir.resolve("o2").listDirectoryEntries().size)
        val html = dir.resolve("o2/report.html").readText()
        assertTrue(html.contains("shown anyway (--force)"), html.substringAfter("<section id=\"gate\">").take(600))
    }

    @Test
    fun helpAnywherePrintsTheUsageAndRunsNothing() {
        for (argv in listOf(arrayOf("run", "missing.yaml", "--help"), arrayOf("import", "missing.tar", "--help"), arrayOf("--help"))) {
            val (code, text) = cli(*argv)
            assertEquals(0, code, argv.joinToString(" "))
            assertTrue(text.contains("whatif import <export.tar"), text)
        }
        assertFalse(home.resolve("exports").exists())
    }

    @Test
    fun selftestKeepsItsFilesPrivate() {
        val (code, text) = cli("selftest")
        assertEquals(0, code, text)
        assertEquals("rwx------", perms(home.resolve("selftest-sources")))
        val report = home.resolve("selftest-report")
        assertEquals("rwx------", perms(report))
        report.listDirectoryEntries().forEach { assertEquals("rw-------", perms(it), it.name) }
    }

    @Test
    fun theGitignoreBlocksOutputsInTheTree() {
        val ignore = Path.of(System.getProperty("user.dir")).resolve(".gitignore")
        if (!Files.exists(ignore)) return
        val lines = ignore.readLines().map { it.trim() }
        for (p in listOf("/data/", "/out/", "/reports/", "*.db", "*.tar", "*.csv", "report*.html")) assertTrue(p in lines, p)
        assertTrue(ExportStore.defaultHome().toString().isNotEmpty())
    }
}
