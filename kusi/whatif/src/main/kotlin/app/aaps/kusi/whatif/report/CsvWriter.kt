package app.aaps.kusi.whatif.report

import app.aaps.kusi.whatif.input.db.ExportStore
import java.io.Writer
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * The four CSV files of DESIGN 7.2: UTF-8, a header row, '.' decimals with a fixed number of places
 * ([Locale.ROOT]), ISO times, NaN printed as is, empty for a missing value. [sep] is ',' or ';' (Excel with
 * Swiss settings). The output depends only on the records, so two runs give identical bytes (DeterminismTest).
 */
class CsvWriter(private val sep: Char = ',', private val zone: ZoneId) {

    init {
        require(sep == ',' || sep == ';') { "--csv-sep is ',' or ';'" }
    }

    fun control(records: List<LoopRecord>, file: Path) = write(file, CONTROL_COLUMNS) { w ->
        for (r in records) {
            val p = r.phone
            val q = r.replay
            row(
                w, tsUtc(r.timestamp), tsLocal(r.timestamp), r.sourceId, r.rowId.toString(), r.era.kind.name, r.era.label, r.status.name, r.firstDiff ?: "",
                r.flags.joinToString("|"), d(r.bg, 1), d(r.tt, 1),
                d(p?.units, 4), d(q?.units, 4), d(p?.rate, 4), d(q?.rate, 4), i(p?.duration), i(q?.duration), d(p?.insulinReq, 4), d(q?.insulinReq, 4),
                d(p?.eventualBG, 2), d(q?.eventualBG, 2), d(p?.variableSens, 3), d(q?.variableSens, 3), d(p?.sensitivityRatio, 4), d(q?.sensitivityRatio, 4),
                d(p?.acce, 6), d(q?.acce, 6), d(p?.bgf, 6), d(q?.bgf, 6), d(p?.pp, 6), d(q?.pp, 6), d(p?.dura, 6), d(q?.dura, 6), d(p?.final, 6), d(q?.final, 6),
                b(p?.smbOn), b(q?.smbOn), p?.loop ?: "", q?.loop ?: "", d(p?.smbRatio, 4), d(q?.smbRatio, 4), b(r.reasonEqual), b(r.consoleEqual),
                r.evidence ?: ""
            )
        }
    }

    /** One line per variant x loop, variant order of the file, then timestamp (DESIGN 4.6). */
    fun runs(records: List<LoopRecord>, summaries: List<VariantSummary>, file: Path) = write(file, RUNS_COLUMNS) { w ->
        summaries.forEachIndexed { vi, s ->
            for (r in records) {
                val v = r.variants.getOrNull(vi) ?: continue
                val base = r.replay
                val vd = v.decision
                val bt = base?.tbrNet30(r.currentBasal)
                val vt = vd?.tbrNet30(r.currentBasal)
                row(
                    w, s.variant.name, tsUtc(r.timestamp), tsLocal(r.timestamp), r.status.name, b(v.inWindow), v.rules.joinToString("|"), b(v.approx),
                    v.clamps.joinToString("|"), d(r.bg, 1), d(r.delta, 2), d(r.iob, 3), d(r.cob, 1), d(r.tt, 1),
                    d(base?.smb, 4), d(vd?.smb, 4), diff(base?.smb, vd?.smb, 4),
                    d(base?.rate, 4), d(vd?.rate, 4), i(base?.duration), i(vd?.duration),
                    d(bt, 4), d(vt, 4), diff(bt, vt, 4),
                    d(base?.insulinReq, 4), d(vd?.insulinReq, 4), diff(base?.insulinReq, vd?.insulinReq, 4), d(base?.eventualBG, 2), d(vd?.eventualBG, 2),
                    d(base?.variableSens, 3), d(vd?.variableSens, 3), diff(base?.variableSens, vd?.variableSens, 3), d(base?.sensitivityRatio, 4), d(vd?.sensitivityRatio, 4),
                    d(base?.acce, 6), d(vd?.acce, 6), d(base?.bgf, 6), d(vd?.bgf, 6), d(base?.pp, 6), d(vd?.pp, 6), d(base?.dura, 6), d(vd?.dura, 6),
                    d(base?.final, 6), d(vd?.final, 6), base?.loop ?: "", vd?.loop ?: "", d(base?.smbRatio, 4), d(vd?.smbRatio, 4),
                    b(base?.smbOn), b(vd?.smbOn), vd?.smbOffReason ?: "", if (base != null && vd != null) Changes.text(base, vd) else ""
                )
            }
        }
    }

    fun summary(summaries: List<VariantSummary>, file: Path) = write(file, SUMMARY_COLUMNS) { w ->
        for (s in summaries) {
            val m = s.total
            row(w, *(listOf(s.variant.name, s.variant.note ?: "") + metrics(m) + listOf(b(s.approx), s.warnings.map { it.code }.distinct().joinToString("|"))).toTypedArray())
        }
    }

    fun daily(summaries: List<VariantSummary>, file: Path) = write(file, DAILY_COLUMNS) { w ->
        for (s in summaries) for ((day, m) in s.days) row(w, *(listOf(s.variant.name, day.toString()) + metrics(m)).toTypedArray())
    }

    private fun metrics(m: Metrics): List<String> = listOf(
        m.loopsTotal.toString(), m.loopsInWindow.toString(), m.loopsGatedOk.toString(), m.smbChanged.toString(), m.tbrChanged.toString(),
        m.insreqChanged.toString(), m.isfChanged.toString(), m.loopLevelChanged.toString(),
        d(m.baseSmb, 4), d(m.varSmb, 4), d(m.dSmb, 4), d(m.dSmbPct, 2), d(m.baseTbr, 4), d(m.varTbr, 4), d(m.dTbr, 4),
        d(m.meanBaseVsens, 3), d(m.meanVarVsens, 3), d(m.meanBaseFinal, 4), d(m.meanVarFinal, 4)
    )

    private fun write(file: Path, header: List<String>, body: (Writer) -> Unit) {
        Files.newBufferedWriter(file, Charsets.UTF_8).use { w ->
            row(w, *header.toTypedArray())
            body(w)
        }
        ExportStore.privateFile(file)
    }

    private fun row(w: Writer, vararg cells: String) {
        cells.forEachIndexed { k, c ->
            if (k > 0) w.write(sep.code)
            w.write(escape(c))
        }
        w.write("\n")
    }

    private fun escape(c: String): String =
        if (c.any { it == sep || it == '"' || it == '\n' || it == '\r' }) "\"" + c.replace("\"", "\"\"") + "\"" else c

    private fun tsUtc(ms: Long) = Instant.ofEpochMilli(ms).truncatedTo(ChronoUnit.SECONDS).toString()
    private fun tsLocal(ms: Long) = Instant.ofEpochMilli(ms).truncatedTo(ChronoUnit.SECONDS).atZone(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    companion object {

        /** Fixed places, Locale.ROOT; NaN / Infinity as is; never "-0.00". */
        fun d(v: Double?, places: Int): String = when {
            v == null       -> ""
            v.isNaN()       -> "NaN"
            v.isInfinite()  -> if (v > 0) "Infinity" else "-Infinity"
            else            -> String.format(Locale.ROOT, "%.${places}f", v).let { t -> if (t.startsWith("-") && t.all { it == '-' || it == '0' || it == '.' }) t.substring(1) else t }
        }

        fun diff(a: Double?, b: Double?, places: Int): String = if (a == null || b == null) "" else d(b - a, places)
        fun i(v: Int?): String = v?.toString() ?: ""
        fun b(v: Boolean?): String = when (v) {
            null  -> ""
            true  -> "1"
            false -> "0"
        }

        const val CONTROL = "control.csv"
        const val RUNS = "runs.csv"
        const val SUMMARY = "summary.csv"
        const val DAILY = "daily.csv"

        /** DESIGN 7.2, control.csv: one line per loop. */
        val CONTROL_COLUMNS = listOf(
            "ts_utc", "ts_local", "export_id", "row_id", "era", "build", "status", "first_diff", "input_flags", "bg", "tt",
            "phone_smb", "replay_smb", "phone_rate", "replay_rate", "phone_dur", "replay_dur", "phone_insreq", "replay_insreq",
            "phone_evbg", "replay_evbg", "phone_vsens", "replay_vsens", "phone_sensratio", "replay_sensratio",
            "phone_acce", "replay_acce", "phone_bgf", "replay_bgf", "phone_pp", "replay_pp", "phone_dura", "replay_dura", "phone_final", "replay_final",
            "phone_smbon", "replay_smbon", "phone_loop", "replay_loop", "phone_smbratio", "replay_smbratio", "reason_equal", "console_equal",
            "evidence"
        )

        /** DESIGN 7.2, runs.csv: one line per loop x variant (baseline columns repeated). */
        val RUNS_COLUMNS = listOf(
            "variant", "ts_utc", "ts_local", "control_status", "in_window", "rules", "approx", "clamps", "bg", "delta", "iob", "cob", "tt",
            "base_smb", "var_smb", "d_smb", "base_rate", "var_rate", "base_dur", "var_dur",
            "base_tbr_net30", "var_tbr_net30", "d_tbr_net30",
            "base_insreq", "var_insreq", "d_insreq", "base_evbg", "var_evbg",
            "base_vsens", "var_vsens", "d_vsens", "base_sensratio", "var_sensratio",
            "base_acce", "var_acce", "base_bgf", "var_bgf", "base_pp", "var_pp", "base_dura", "var_dura", "base_final", "var_final",
            "base_loop", "var_loop", "base_smbratio", "var_smbratio", "base_smbon", "var_smbon", "var_smboff_reason",
            "changed"
        )

        private val METRIC_COLUMNS = listOf(
            "loops_total", "loops_in_window", "loops_gated_ok", "smb_changed", "tbr_changed", "insreq_changed", "isf_changed",
            "loop_level_changed", "base_smb_u", "var_smb_u", "d_smb_u", "d_smb_pct", "base_tbr_net30_u", "var_tbr_net30_u", "d_tbr_net30_u",
            "mean_base_vsens", "mean_var_vsens", "mean_base_final", "mean_var_final"
        )

        /** DESIGN 7.2, summary.csv: one line per variant. */
        val SUMMARY_COLUMNS = listOf("variant", "note") + METRIC_COLUMNS + listOf("approx", "warnings")

        /** DESIGN 7.2, daily.csv: one line per variant x local date, with the summary's metrics per day. */
        val DAILY_COLUMNS = listOf("variant", "date") + METRIC_COLUMNS

        fun localDate(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    }
}
