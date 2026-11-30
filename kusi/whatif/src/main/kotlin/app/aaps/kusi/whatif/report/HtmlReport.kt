package app.aaps.kusi.whatif.report

import app.aaps.kusi.whatif.BuildInfo
import app.aaps.kusi.whatif.control.EraGate
import app.aaps.kusi.whatif.control.GateSummary
import app.aaps.kusi.whatif.control.RowStatus
import app.aaps.kusi.whatif.control.Tolerances
import app.aaps.kusi.whatif.control.Verdict
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.variants.Diagnostic
import app.aaps.kusi.whatif.variants.VariantFile
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** HTML escaping. */
object Html {

    fun esc(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (c in s) when (c) {
            '&'  -> sb.append("&amp;")
            '<'  -> sb.append("&lt;")
            '>'  -> sb.append("&gt;")
            '"'  -> sb.append("&quot;")
            '\'' -> sb.append("&#39;")
            else -> sb.append(c)
        }
        return sb.toString()
    }
}

/** What the report shows. [commandLine] must already have every path replaced (see Commands.sanitizedCommandLine). */
class ReportContext(
    val command: String,
    val commandLine: String,
    val zone: ZoneId,
    val records: List<LoopRecord>,
    val gate: GateSummary,
    val summaries: List<VariantSummary>,
    val variants: VariantFile?,
    /** False when the gate failed and `--force` was not given: no variant result is written or shown. */
    val variantsComputed: Boolean,
    val forced: Boolean,
    /** Static and data warnings of the variants file (codes W..). */
    val warnings: List<Diagnostic>,
    val csvFiles: List<String>,
    val exportIds: List<String>
)

/**
 * The one self-contained report page (DESIGN 7.3): inline CSS and SVG, no font, no CDN, no external `src`/`href`;
 * a script under 2 KB only sorts tables, and the page reads fine without it. Light and dark mode, prints well.
 * Per-loop data stays in the CSV files: the page holds aggregates and the top lists, and no path, host or user
 * name (HtmlSelfContainedTest, PrivacyTest).
 */
object HtmlReport {

    private val LOCAL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)

    fun render(c: ReportContext): String {
        val sb = StringBuilder(64 * 1024)
        val title = "What-If AutoISF " + c.command + " report"
        sb.append("<!doctype html>\n<html lang=\"en\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        sb.append("<meta name=\"color-scheme\" content=\"light dark\"><title>").append(e(title)).append("</title><style>").append(CSS).append("</style></head><body><main>")
        header(sb, c, title)
        sb.append("<div class=\"notice\"><b>Open-loop replay.</b> ").append(e(NOTICE)).append("</div>")
        gate(sb, c)
        if (c.variants != null) variants(sb, c)
        caveats(sb, c)
        footer(sb, c)
        sb.append("</main><script>").append(SCRIPT).append("</script></body></html>\n")
        return sb.toString()
    }

    const val NOTICE = "Each loop is recomputed on the inputs the phone recorded. It shows how that decision would change, not how BG would have " +
        "developed; later loops still see the phone's real IOB. Totals are sums of per-loop differences. SMB and TBR are the algorithm's " +
        "requests before pump and safety limits."

    private fun e(s: String) = Html.esc(s)
    private fun n(v: Long) = String.format(Locale.ROOT, "%,d", v)
    private fun pct(v: Double) = String.format(Locale.ROOT, "%.3f %%", v)
    private fun pct2(v: Double?) = v?.let { String.format(Locale.ROOT, "%+.1f %%", it) } ?: "-"
    private fun u(v: Double) = String.format(Locale.ROOT, "%.2f", v)
    private fun su(v: Double) = String.format(Locale.ROOT, "%+.2f", v)
    private fun x(v: Double?, places: Int) = v?.let { String.format(Locale.ROOT, "%.${places}f", it) } ?: "-"
    private fun local(ms: Long, z: ZoneId) = LOCAL.format(Instant.ofEpochMilli(ms).atZone(z))

    private fun badge(v: Verdict) = "<span class=\"badge ${v.name.lowercase()}\">${v.name}</span>"

    private fun header(sb: StringBuilder, c: ReportContext, title: String) {
        val first = c.records.firstOrNull()?.timestamp
        val last = c.records.lastOrNull()?.timestamp
        val period = if (first == null || last == null) "no loops" else "${CsvWriter.localDate(first, c.zone)} .. ${CsvWriter.localDate(last, c.zone)}"
        sb.append("<header><h1>").append(e(title)).append("</h1><p class=\"sub\">").append(e(period)).append(" &middot; time zone ").append(e(c.zone.id))
        sb.append(" &middot; ").append(n(c.records.size.toLong())).append(" loops &middot; control ").append(badge(c.gate.verdict)).append("</p><dl class=\"meta\">")
        sb.append("<dt>Exports</dt><dd>").append(e(c.exportIds.joinToString(", ").ifEmpty { "-" })).append("</dd>")
        sb.append("<dt>Engine</dt><dd>").append(e(engineLine())).append("</dd>")
        val builds = c.records.groupBy { it.era.kind to it.era.label }.entries.sortedBy { it.value.first().timestamp }
        sb.append("<dt>Phone builds</dt><dd>")
        sb.append(builds.joinToString("<br>") { (k, v) -> e("${k.second} (${k.first}): ${n(v.size.toLong())} loops") }.ifEmpty { "-" })
        sb.append("</dd></dl></header>")
        if (c.gate.eras.containsKey(EraKind.UNKNOWN_BUILD))
            sb.append("<div class=\"banner warn\">Some loops come from a phone build not verified yet (UNKNOWN_BUILD). Run <code>:kusi:whatif:checkDosingEquivalence</code> and add the build to <code>dosing-equivalent-builds.txt</code>.</div>")
        if (BuildInfo.DOSING_DIRTY) sb.append("<div class=\"banner fail\">This tool was built from a dosing tree with uncommitted changes (--allow-dirty).</div>")
    }

    fun engineLine(): String = "engine ${BuildInfo.ENGINE_COMMIT}, dosing fingerprint ${BuildInfo.DOSING_FINGERPRINT} over ${BuildInfo.DOSING_FILES} files" +
        if (BuildInfo.DOSING_DIRTY) ", DOSING TREE DIRTY" else ""

    // ---- control gate ----
    private fun gate(sb: StringBuilder, c: ReportContext) {
        sb.append("<section id=\"gate\"><h2>Control gate</h2>")
        sb.append("<p class=\"muted\">Every loop is first replayed unchanged and compared with what the phone decided. Only loops that pass enter the variant statistics. ")
        sb.append("3.4 rows (CROSS_VERSION) are gated on the AutoISF pre-step only; their decision columns are not comparable with 4.0 code.</p>")
        val v = c.gate.verdict
        if (v == Verdict.FAIL) sb.append("<div class=\"banner fail\">Control gate FAIL: the replay does not reproduce the phone well enough.")
            .append(
                when {
                    c.variants == null -> ""
                    c.forced           -> " The variant results are shown anyway (--force): read them with care."
                    else               -> " No variant result is shown (use --force to show them anyway)."
                }
            ).append("</div>")
        if (v == Verdict.WARN) sb.append("<div class=\"banner warn\">Control gate WARN: a few rows differ without a confirmed race (ENGINE) or the race rate is high. ENGINE rows are listed first.</div>")
        for (g in c.gate.eras.values) eraBlock(sb, g)
        val engineRows = c.records.filter { it.status == RowStatus.ENGINE }
        if (engineRows.isNotEmpty()) {
            sb.append("<h3>ENGINE rows (first ").append(minOf(25, engineRows.size)).append(" of ").append(n(engineRows.size.toLong())).append(")</h3>")
            rowTable(sb, engineRows.take(25), c.zone)
        }
        val race = c.records.filter { it.status.race }
        if (race.isNotEmpty()) {
            sb.append("<h3>RACE examples (").append(minOf(10, race.size)).append(" of ").append(n(race.size.toLong())).append(")</h3>")
            rowTable(sb, race.take(10), c.zone)
        }
        sb.append("</section>")
    }

    private fun eraBlock(sb: StringBuilder, g: EraGate) {
        val what = when (g.era) {
            EraKind.SAME_CODE     -> "4.0 rows from builds with the engine's dosing code"
            EraKind.UNKNOWN_BUILD -> "rows from a build not verified yet (gated like SAME_CODE)"
            EraKind.CROSS_VERSION -> "3.4 fork rows: pre-step verdict"
        }
        sb.append("<div class=\"card\"><h3>").append(badge(g.verdict)).append(' ').append(g.era.name).append(" <span class=\"muted\">").append(e(what)).append("</span></h3>")
        sb.append("<p>").append(n(g.rows)).append(" rows &middot; ").append(e(g.headline().substringAfter("(").removeSuffix(")"))).append("</p>")
        sb.append("<div class=\"grid2\"><div class=\"scroll\"><table class=\"sort\"><thead><tr><th>Column</th><th class=\"r\">Compared</th><th class=\"r\">Agreed</th><th class=\"r\">%</th><th>Role</th></tr></thead><tbody>")
        for ((col, t) in g.columns) {
            val role = when {
                g.isGated(col)                -> "gated &ge; " + Tolerances.COLUMN_PASS_PERCENT + " %"
                g.crossVersion && col.gated   -> "NOT_COMPARABLE"
                else                          -> "info"
            }
            val low = g.isGated(col) && t.percent < Tolerances.COLUMN_PASS_PERCENT
            sb.append("<tr").append(if (low) " class=\"bad\"" else "").append("><td>").append(e(col.label)).append("</td><td class=\"r\">").append(n(t.total))
                .append("</td><td class=\"r\">").append(n(t.equal)).append("</td><td class=\"r\" data-v=\"").append(t.percent).append("\">").append(pct(t.percent))
                .append("</td><td class=\"nm\">").append(role).append("</td></tr>")
        }
        sb.append("</tbody></table></div><div class=\"scroll\"><table><thead><tr><th>Status</th><th class=\"r\">Rows</th><th>Meaning</th></tr></thead><tbody>")
        for (s in RowStatus.entries) {
            val k = g.count(s)
            if (k == 0L && (s == RowStatus.NOT_COMPARABLE && !g.crossVersion || s == RowStatus.OK && g.crossVersion)) continue
            sb.append("<tr><td>").append(s.name).append("</td><td class=\"r\">").append(n(k)).append("</td><td>").append(e(s.text)).append("</td></tr>")
        }
        sb.append("</tbody></table></div></div>")
        if (g.race > 0) sb.append("<p class=\"muted\">Agreement counts every row; the verdict leaves the ").append(n(g.race)).append(" RACE rows out (they have their own limit of 0.5 %).</p>")
        if (g.printedFactorsOnly > 0) sb.append("<p class=\"muted\">").append(n(g.printedFactorsOnly))
            .append(" pre-step OK rows differ only in a printed factor (info, not gated: 3.4 code may print a factor differently while variable_sens agrees).</p>")
        if (g.legacyPatched > 0) sb.append("<p class=\"muted\">").append(n(g.legacyPatched)).append(" rows needed the 3.4 legacy patch (runningDynamicIsf injected); half_basal_exercise_target converted in ").append(n(g.halfBasalPatched)).append(".</p>")
        sb.append("</div>")
    }

    private fun rowTable(sb: StringBuilder, rows: List<LoopRecord>, z: ZoneId) {
        sb.append("<div class=\"scroll\"><table class=\"sort\"><thead><tr><th>Local time</th><th>Export / row</th><th>Era</th><th>Status</th><th>First difference</th><th>Evidence</th></tr></thead><tbody>")
        for (r in rows) sb.append("<tr><td class=\"nm\">").append(local(r.timestamp, z)).append("</td><td>").append(e(r.sourceId)).append(" / ").append(r.rowId).append("</td><td>")
            .append(r.era.kind.name).append("</td><td>").append(r.status.name).append("</td><td>").append(e(r.firstDiff ?: "-")).append("</td><td>").append(e(r.evidence ?: "-")).append("</td></tr>")
        sb.append("</tbody></table></div>")
    }

    // ---- variants ----
    private fun variants(sb: StringBuilder, c: ReportContext) {
        sb.append("<section id=\"variants\"><h2>Variants</h2>")
        if (!c.variantsComputed) {
            sb.append("<p class=\"banner fail\">No variant results: the control gate failed. Fix the gate first, or run with --force.</p></section>")
            return
        }
        sb.append("<p class=\"muted\">Each variant is compared with the baseline: the engine on the same loop with no change. Counts and totals cover loops in the variant's window whose control status passed (gated OK).</p>")
        sb.append("<div class=\"scroll\"><table class=\"sort\"><thead><tr><th>Variant</th><th>Change</th><th class=\"r\">In window</th><th class=\"r\">Gated OK</th>")
        sb.append("<th class=\"r\">SMB chg</th><th class=\"r\">TBR chg</th><th class=\"r\">insReq chg</th><th class=\"r\">ISF chg</th><th class=\"r\">Loop chg</th>")
        sb.append("<th class=\"r\">SMB base &rarr; var (U)</th><th class=\"r\">&Delta; SMB</th><th class=\"r\">&Delta; TBR 30 min (U)</th><th class=\"r\">variable_sens base &rarr; var</th><th class=\"r\">final factor base &rarr; var</th><th>Flags</th></tr></thead><tbody>")
        for (s in c.summaries) {
            val m = s.total
            sb.append("<tr><td class=\"nm\"><a href=\"#v-").append(e(s.variant.name)).append("\">").append(e(s.variant.name)).append("</a></td><td>").append(e(s.variant.describe())).append("</td>")
            for (k in listOf(m.loopsInWindow, m.loopsGatedOk, m.smbChanged, m.tbrChanged, m.insreqChanged, m.isfChanged, m.loopLevelChanged)) sb.append("<td class=\"r\">").append(n(k)).append("</td>")
            sb.append("<td class=\"r\">").append(u(m.baseSmb)).append(" &rarr; ").append(u(m.varSmb)).append("</td>")
            sb.append("<td class=\"r\" data-v=\"").append(m.dSmbPct ?: 0.0).append("\">").append(su(m.dSmb)).append(" (").append(pct2(m.dSmbPct)).append(")</td>")
            sb.append("<td class=\"r\">").append(su(m.dTbr)).append("</td>")
            sb.append("<td class=\"r\">").append(x(m.meanBaseVsens, 1)).append(" &rarr; ").append(x(m.meanVarVsens, 1)).append("</td>")
            sb.append("<td class=\"r\">").append(x(m.meanBaseFinal, 3)).append(" &rarr; ").append(x(m.meanVarFinal, 3)).append("</td><td>").append(flags(s)).append("</td></tr>")
        }
        sb.append("</tbody></table></div></section>")
        for (s in c.summaries) variantSection(sb, s, c.zone)
    }

    private fun flags(s: VariantSummary): String {
        val out = ArrayList<String>()
        if (s.approx) out += "<span class=\"badge warn\">APPROX</span>"
        s.warnings.map { it.code }.distinct().forEach { out += "<span class=\"badge muted\">${e(it)}</span>" }
        return out.joinToString(" ")
    }

    private fun variantSection(sb: StringBuilder, s: VariantSummary, z: ZoneId) {
        val v = s.variant
        val m = s.total
        sb.append("<section class=\"variant\" id=\"v-").append(e(v.name)).append("\"><h2>").append(e(v.name)).append(' ').append(flags(s)).append("</h2>")
        v.note?.let { sb.append("<p>").append(e(it)).append("</p>") }
        sb.append("<p><b>Change:</b> ").append(e(v.describe())).append("</p>")
        sb.append("<p class=\"muted\">").append(n(m.loopsTotal)).append(" loops, ").append(n(m.loopsInWindow)).append(" in the window, ").append(n(m.loopsGatedOk))
            .append(" gated OK. SMB in the window ").append(u(m.baseSmb)).append(" &rarr; ").append(u(m.varSmb)).append(" U (").append(pct2(m.dSmbPct))
            .append("); baseline SMB over all gated-OK loops ").append(u(m.allGatedOkBaseSmb)).append(" U.</p>")
        if (s.approx) {
            val what = "approximate in " + n(s.approxLoops) + " of " + n(m.loopsInWindow) + " loops in the window: " +
                s.approxReasons.entries.joinToString("; ") { it.key + " in " + n(it.value) }
            sb.append("<p class=\"banner warn\">APPROX: ").append(e(what))
                .append(". The code runs exactly, but some stored inputs were computed with the phone's value.</p>")
        }
        for (w in s.warnings) sb.append("<p class=\"warnline\">").append(e(w.code + " " + w.message)).append("</p>")

        sb.append("<div class=\"charts\"><figure>")
        val hours = (0 until 24).map { String.format(Locale.ROOT, "%02d", it) }
        sb.append(Svg.signedBars("SMB delta by hour of day (U, variant minus baseline)", s.dSmbByHour, hours, 3, "U"))
        sb.append("<figcaption>SMB delta by local hour of day (U, sum over the gated-OK loops in the window)</figcaption></figure><figure>")
        val binLabels = (0 until VariantSummary.FINAL_BINS).map { String.format(Locale.ROOT, "%.1f", VariantSummary.FINAL_MIN + it * VariantSummary.FINAL_STEP) }
        sb.append(Svg.pairedBars("Final ISF factor histogram, baseline vs variant", s.finalBase.map { it.toDouble() }, s.finalVar.map { it.toDouble() }, binLabels, 5, "loops"))
        sb.append("<figcaption>Final ISF factor: <span class=\"key s-base-k\"></span> baseline, <span class=\"key s-var-k\"></span> variant (loops per bin of 0.1; the ends collect the rest)</figcaption></figure><figure>")
        val days = s.days.entries.toList()
        val every = maxOf(1, days.size / 8)
        sb.append(Svg.pairedBars("SMB per day, baseline vs variant", days.map { it.value.baseSmb }, days.map { it.value.varSmb }, days.map { it.key.toString().substring(5) }, every, "U"))
        sb.append("<figcaption>SMB per day (U): <span class=\"key s-base-k\"></span> baseline, <span class=\"key s-var-k\"></span> variant</figcaption></figure></div>")

        sb.append("<h3>Per day</h3><div class=\"scroll\"><table class=\"sort\"><thead><tr><th>Date</th><th class=\"r\">Loops</th><th class=\"r\">In window</th><th class=\"r\">Gated OK</th><th class=\"r\">SMB chg</th>")
        sb.append("<th class=\"r\">SMB base</th><th class=\"r\">SMB var</th><th class=\"r\">&Delta; SMB</th><th class=\"r\">&Delta; %</th><th class=\"r\">&Delta; TBR 30 min</th><th class=\"r\">final base &rarr; var</th></tr></thead><tbody>")
        for ((day, d) in s.days) {
            sb.append("<tr><td class=\"nm\">").append(day).append("</td><td class=\"r\">").append(n(d.loopsTotal)).append("</td><td class=\"r\">").append(n(d.loopsInWindow)).append("</td><td class=\"r\">").append(n(d.loopsGatedOk))
                .append("</td><td class=\"r\">").append(n(d.smbChanged)).append("</td><td class=\"r\">").append(u(d.baseSmb)).append("</td><td class=\"r\">").append(u(d.varSmb))
                .append("</td><td class=\"r\">").append(su(d.dSmb)).append("</td><td class=\"r\" data-v=\"").append(d.dSmbPct ?: 0.0).append("\">").append(pct2(d.dSmbPct))
                .append("</td><td class=\"r\">").append(su(d.dTbr)).append("</td><td class=\"r\">").append(x(d.meanBaseFinal, 3)).append(" &rarr; ").append(x(d.meanVarFinal, 3)).append("</td></tr>")
        }
        sb.append("</tbody></table></div>")

        if (s.top.isNotEmpty()) {
            sb.append("<h3>Top ").append(s.top.size).append(" loops by |&Delta; SMB|</h3><div class=\"scroll\"><table class=\"sort\"><thead><tr><th>Local time</th><th class=\"r\">BG</th><th class=\"r\">&Delta; SMB</th><th class=\"r\">IOB</th>")
            sb.append("<th class=\"r\">SMB base &rarr; var</th><th class=\"r\">Rate base &rarr; var</th><th class=\"r\">ISF base &rarr; var</th><th class=\"r\">final</th><th class=\"r\">acce / bg / pp / dura (var)</th><th>Variant reason</th></tr></thead><tbody>")
            for (t in s.top) {
                val b = t.record.replay!!
                val d = t.run.decision!!
                sb.append("<tr><td class=\"nm\">").append(local(t.record.timestamp, z)).append("</td><td class=\"r\">").append(x(t.record.bg, 0)).append("</td><td class=\"r\" data-v=\"").append(t.dSmb).append("\">").append(su(t.dSmb))
                    .append("</td><td class=\"r\">").append(x(t.record.iob, 2)).append("</td><td class=\"r\">").append(u(b.smb)).append(" &rarr; ").append(u(d.smb))
                    .append("</td><td class=\"r\">").append(x(b.rate, 2)).append(" &rarr; ").append(x(d.rate, 2)).append("</td><td class=\"r\">").append(x(b.variableSens, 1)).append(" &rarr; ").append(x(d.variableSens, 1))
                    .append("</td><td class=\"r\">").append(x(b.final, 2)).append(" &rarr; ").append(x(d.final, 2)).append("</td><td class=\"r\">")
                    .append(listOf(d.acce, d.bgf, d.pp, d.dura).joinToString(" / ") { x(it, 2) }).append("</td><td class=\"small\">").append(e(d.reasonHead ?: "")).append("</td></tr>")
            }
            sb.append("</tbody></table></div>")
        }
        sb.append("</section>")
    }

    // ---- caveats and footer ----
    private fun caveats(sb: StringBuilder, c: ReportContext) {
        sb.append("<section id=\"caveats\"><h2>Inputs and caveats</h2><ul>")
        val legacy = c.gate.eras.values.sumOf { it.legacyPatched }
        val halfBasal = c.gate.eras.values.sumOf { it.halfBasalPatched }
        sb.append("<li>3.4 legacy patches: ").append(n(legacy)).append(" rows (runningDynamicIsf injected), half_basal_exercise_target converted in ").append(n(halfBasal)).append(".</li>")
        val skips = LinkedHashMap<String, Long>()
        c.gate.eras.values.forEach { g -> g.skipReasons.forEach { (k, v) -> skips[k] = (skips[k] ?: 0L) + v } }
        sb.append("<li>Skipped rows: ").append(if (skips.isEmpty()) "none" else e(skips.entries.joinToString { "${it.key} ${n(it.value)}" })).append(" (time-zone mismatches, conflicting exports, decode errors, non-finite inputs).</li>")
        val approx = c.summaries.filter { it.approx }.map { it.variant.name }
        sb.append("<li>Approximate loops (APPROX: class D knobs where they meet a stored input, autosens_max with autosens on, a target that turns ")
            .append("inactivity detection on, max_basal without phone.temp_basal_step): ").append(if (approx.isEmpty()) "none" else "in " + e(approx.joinToString())).append(".</li>")
        val phone = c.variants?.phone
        val phoneText = when {
            phone == null || (phone.patientType == null && phone.maxBasalSetting == null && phone.maxIobSetting == null && phone.tempBasalStep == null) -> "no phone: values given (no knob needed them)"
            else -> "phone: values given (" + listOfNotNull(
                phone.patientType?.let { "patient_type" }, phone.maxBasalSetting?.let { "max_basal_setting" }, phone.maxIobSetting?.let { "max_iob_setting" },
                phone.tempBasalStep?.let { "temp_basal_step" }
            ).joinToString() +
                ") and checked against every loop: E12 passed"
        }
        sb.append("<li>").append(e(phoneText)).append(".</li>")
        if (c.warnings.isNotEmpty()) {
            sb.append("<li>Warnings:<ul>")
            c.warnings.forEach { w -> sb.append("<li>").append(e(w.code + " " + w.message)).append("</li>") }
            sb.append("</ul></li>")
        }
        sb.append("</ul></section>")
    }

    private fun footer(sb: StringBuilder, c: ReportContext) {
        sb.append("<footer><p><b>Files:</b> ").append(e(c.csvFiles.joinToString(", "))).append(" (next to this page).</p>")
        sb.append("<p><b>Command:</b> <code>").append(e(c.commandLine)).append("</code></p>")
        sb.append("<p>What-If AutoISF (kusi/whatif, AGPL-3.0) &middot; ").append(e(engineLine())).append("</p></footer>")
    }

    private const val CSS = ":root{--bg:#fbfbfa;--fg:#1d1f21;--muted:#5f6368;--card:#ffffff;--line:#d9dcdf;--pass:#1e7d3a;--warn:#9a6700;--fail:#b3261e;" +
        "--base:#7a8ca3;--var:#d9822b;--pos:#d9822b;--neg:#3b82c4;--rowbad:#fdecea}" +
        "@media (prefers-color-scheme:dark){:root{--bg:#151719;--fg:#e6e6e3;--muted:#a0a4a8;--card:#1e2124;--line:#363a3f;--pass:#5cc27a;--warn:#e0b347;--fail:#ef7f75;" +
        "--base:#8fa3bd;--var:#f0a35c;--pos:#f0a35c;--neg:#6fa8dc;--rowbad:#3a2422}}" +
        "*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--fg);font:14px/1.45 -apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif}" +
        "main{max-width:1180px;margin:0 auto;padding:16px}h1{font-size:22px;margin:8px 0 2px}h2{font-size:18px;margin:28px 0 8px;border-bottom:1px solid var(--line);padding-bottom:4px}" +
        "h3{font-size:15px;margin:16px 0 6px}.sub,.muted{color:var(--muted)}.small{font-size:12px}code{font-size:12px;overflow-wrap:anywhere}p,li{overflow-wrap:anywhere}" +
        ".meta{display:grid;grid-template-columns:max-content minmax(0,1fr);gap:2px 12px;margin:10px 0}.meta dt{color:var(--muted)}.meta dd{margin:0;overflow-wrap:anywhere}" +
        ".notice{border-left:4px solid var(--base);background:var(--card);padding:8px 12px;margin:12px 0}" +
        ".banner{padding:8px 12px;border-radius:6px;margin:10px 0;border:1px solid var(--line)}.banner.fail{border-color:var(--fail);color:var(--fail)}.banner.warn{border-color:var(--warn);color:var(--warn)}" +
        ".card{background:var(--card);border:1px solid var(--line);border-radius:8px;padding:10px 12px;margin:10px 0}" +
        ".badge{display:inline-block;font-size:11px;font-weight:600;padding:1px 6px;border-radius:9px;border:1px solid currentColor;vertical-align:middle}" +
        ".badge.pass{color:var(--pass)}.badge.warn{color:var(--warn)}.badge.fail{color:var(--fail)}.badge.muted{color:var(--muted)}" +
        "table{border-collapse:collapse;width:100%;margin:6px 0;font-variant-numeric:tabular-nums}th,td{border-bottom:1px solid var(--line);padding:3px 6px;text-align:left;vertical-align:top}" +
        "th{font-weight:600;color:var(--muted);cursor:pointer;white-space:nowrap}td.r,th.r{text-align:right;white-space:nowrap}tr.bad td{background:var(--rowbad)}" +
        ".grid2{display:grid;grid-template-columns:minmax(0,3fr) minmax(0,2fr);gap:12px;align-items:start}td.nm{white-space:nowrap}.scroll{overflow-x:auto}.warnline{color:var(--warn);margin:2px 0}" +
        ".charts{display:grid;grid-template-columns:1fr;gap:8px}figure{margin:6px 0}figcaption{color:var(--muted);font-size:12px}" +
        ".chart{width:100%;height:auto;max-height:220px}.s-base{fill:var(--base)}.s-var{fill:var(--var)}.s-pos{fill:var(--pos)}.s-neg{fill:var(--neg)}" +
        ".s-axis{stroke:var(--line);stroke-width:1}.s-text{fill:var(--muted);font-size:10px}" +
        ".key{display:inline-block;width:10px;height:10px;border-radius:2px;vertical-align:middle}.s-base-k{background:var(--base)}.s-var-k{background:var(--var)}" +
        "footer{margin-top:28px;border-top:1px solid var(--line);padding-top:8px;color:var(--muted);font-size:12px}a{color:inherit}" +
        "@media (max-width:760px){.grid2{grid-template-columns:minmax(0,1fr)}main{padding:16px}}" +
        "@media print{body{background:#fff;color:#000}.card,.notice{background:#fff}th{cursor:auto}section{break-inside:avoid-page}.scroll{overflow:visible}}"

    /** Sorts a table by the clicked column (numbers by data-v or the text). Under 2 KB. */
    const val SCRIPT = "document.querySelectorAll('table.sort th').forEach(function(th){th.addEventListener('click',function(){" +
        "var t=th.closest('table'),b=t.tBodies[0],i=th.cellIndex,d=th.dataset.d=th.dataset.d==='a'?'d':'a';" +
        "var r=[].slice.call(b.rows);function v(c){return c.dataset.v!==undefined?c.dataset.v:c.textContent}" +
        "r.sort(function(x,y){var a=v(x.cells[i]),c=v(y.cells[i]),p=parseFloat(a),q=parseFloat(c);" +
        "var k=(!isNaN(p)&&!isNaN(q))?p-q:a.localeCompare(c);return d==='a'?k:-k});r.forEach(function(e){b.appendChild(e)})})})"
}
