package kusi.replay

import java.io.File
import java.util.Locale

/**
 * Writes the measured numbers of a test as a Markdown table to `build/replay-results/`. The tables in
 * REPLAY_RESULTS.md at the worktree root are copies of these files.
 */
object ReplayReport {

    val dir = File("build/replay-results")

    fun write(name: String, title: String, header: List<String>, rows: List<List<String>>, note: String = "") {
        dir.mkdirs()
        val sb = StringBuilder()
        sb.append("### ").append(title).append("\n\n")
        if (note.isNotEmpty()) sb.append(note).append("\n\n")
        sb.append(header.joinToString(" | ", "| ", " |")).append("\n")
        sb.append(header.joinToString(" | ", "| ", " |") { "---" }).append("\n")
        rows.forEach { sb.append(it.joinToString(" | ", "| ", " |")).append("\n") }
        File(dir, "$name.md").writeText(sb.toString())
    }

    /** One line per replayed reading, port and reference side by side, for looking into a difference. */
    fun writeSteps(scenario: String, steps: List<Step>, fields: List<Field>) {
        val stepDir = File(dir, "steps").apply { mkdirs() }
        val sb = StringBuilder()
        sb.append("minutesBeforeEnd")
        fields.forEach { sb.append(";port ").append(it.name).append(";ref ").append(it.name) }
        sb.append("\n")
        steps.forEach { step ->
            sb.append(num((SeriesGenerator.END - step.time) / 60_000.0, 2))
            fields.forEach { sb.append(";").append(num(it.of(step.port), 6)).append(";").append(num(it.of(step.ref), 6)) }
            sb.append("\n")
        }
        File(stepDir, "$scenario.csv").writeText(sb.toString())
    }

    fun num(value: Double, decimals: Int = 4): String =
        if (value.isNaN()) "NaN" else String.format(Locale.US, "%.${decimals}f", value).let { if (it.startsWith("-0.") && it.trim('-', '0', '.').isEmpty()) it.substring(1) else it }
}
