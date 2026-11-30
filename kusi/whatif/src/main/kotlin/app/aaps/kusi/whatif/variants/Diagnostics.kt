package app.aaps.kusi.whatif.variants

/** A place in the variants file, 1-based as editors show it. */
data class Pos(val line: Int, val column: Int)

/**
 * One finding of `whatif check` (DESIGN 5.6). Codes starting with E are errors (exit code 2), W are warnings
 * (printed and shown in the report). Every error names the place, the problem and a fix.
 *
 * | code | problem |
 * |---|---|
 * | E00 | not a YAML map (syntax error, empty file) |
 * | E01 | unknown knob or key (with a suggestion) |
 * | E02 | a setting v1 does not support, with the reason |
 * | E03 | wrong kind of value: number, true/false, map, list or one of a fixed set expected |
 * | E04 | value outside the AAPS range of the knob, or a scale factor outside (0, 100] |
 * | E05 | the same knob twice in one rule (set and scale, or a repeated key) |
 * | E06 | scale on a switch, on a knob the loops do not store, or on max_iob/max_basal without the phone setting |
 * | E07 | time window not "HH:MM-HH:MM" |
 * | E08 | dates not "YYYY-MM-DD..YYYY-MM-DD", or start after end |
 * | E09 | variant name: pattern, reserved name `control`, duplicate |
 * | E10 | a variant or a rule changes nothing; no variants at all |
 * | E11 | a knob needs a `phone:` field that is missing |
 * | E12 | the `phone:` values (patient type, settings, temp basal step) do not reproduce the stored loops |
 * | E13 | `version` missing or not 1 |
 * | E14 | BG unit not "mmol/L" or "mg/dL" |
 * | W01 | a rule's window matches no loop in the selected range |
 * | W02 | a knob's value equals the phone's in every matching loop (no-op) |
 * | W03 | a class D knob is used; with loops: approximate in N loops, per reason (each labelled APPROX) |
 * | W04 | a scale result was clamped to the AAPS range in N loops |
 * | W05 | rules overlap on the same knob in N loops (the later rule wins) |
 * | W06 | an SMB switch set to true in N loops where the row does not show use_smb (or advanced filtering) on |
 * | W07 | no result in N loops: settings the phone refuses (isf beyond 2..1000) or an engine failure (left out of the statistics) |
 */
data class Diagnostic(val code: String, val pos: Pos?, val message: String, val fix: String? = null) {

    val isError: Boolean get() = code.startsWith("E")

    /** `E01 variants.yaml:9:12 unknown knob 'autoIsf_max' - did you mean 'autoISF_max'?` */
    fun format(fileName: String): String = buildString {
        append(code).append(' ').append(fileName)
        pos?.let { append(':').append(it.line).append(':').append(it.column) }
        append(' ').append(message)
        fix?.let { append(" - ").append(it) }
    }
}

/** The variants file has errors; [diagnostics] holds all of them (and the warnings found so far). */
class VariantFileException(val fileName: String, val diagnostics: List<Diagnostic>) :
    Exception(diagnostics.filter { it.isError }.joinToString("\n") { it.format(fileName) })
