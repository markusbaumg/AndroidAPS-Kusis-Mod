package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult

/**
 * C20, fixer round (beta MF2, panel C M1, compliance C20): the clip audit of every rendered frame. A text is bad when
 * - it exceeds its lines (`didExceedMaxLines`: cut or "…"),
 * - a line is wider than its box (a one-line value clipped at its end, as "Suspende" was; `hasVisualOverflow` is not
 *   used: it also counts the font's own ascent above a trimmed line height, which every text here has), or
 * - a line breaks inside a word ("Suspen/ded") or between a number and its unit ("1,40 U/ / h", "1 / h 20 min").
 *
 * Only the URGENT banner's verbatim AAPS text ([CalmTags.BANNER_TEXT]) may give way: it is one tap away in the notes,
 * and Calm home's consequence sentence above it ([CalmTags.BANNER_CONSEQUENCE]) is audited like every other text.
 */
internal object ClipAudit {

    private val UNIT_AFTER = Regex("^(U|IE|g|h|min|Min\\.|d|T|%|mmol|mg)(\\b|$)")

    private fun SemanticsNode.allNodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.allNodes() }

    /** What is wrong with the texts under [root], one line per text */
    fun findings(root: SemanticsNode): List<String> = root.allNodes()
        .filter { it.config.getOrNull(SemanticsProperties.TestTag) != CalmTags.BANNER_TEXT }
        .flatMap { n ->
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult) ?: return@flatMap emptyList()
            val results = mutableListOf<TextLayoutResult>()
            action.action?.invoke(results)
            results.mapNotNull { problem(it) }
        }
        .distinct()

    /** The first problem of one laid-out text, null when it is fine */
    fun problem(r: TextLayoutResult): String? {
        val text = r.layoutInput.text.text
        if (r.multiParagraph.didExceedMaxLines) return "cut text \"$text\""
        val box = r.size.width + 1f
        for (line in 0 until r.lineCount) {
            if (r.getLineRight(line) - r.getLineLeft(line) > box) return "text wider than its box \"$text\" (${r.getLineRight(line) - r.getLineLeft(line)} px in ${r.size.width} px)"
        }
        for (line in 0 until r.lineCount - 1) {
            val end = r.getLineEnd(line, visibleEnd = false)
            if (end <= 0 || end >= text.length) continue
            // an explicit line break is a choice (the capsule's "left" on its own line), never a cut
            if (text[end - 1] == '\n') continue
            val prev = text[end - 1]
            val next = text[end]
            if (prev.isLetterOrDigit() && next.isLetterOrDigit()) return "broken inside a word \"${text.substring(0, end)}|${text.substring(end)}\""
            val lastVisible = text.substring(0, end).trimEnd().lastOrNull()
            if (lastVisible != null && lastVisible.isDigit() && UNIT_AFTER.containsMatchIn(text.substring(end))) return "number and unit split \"${text.substring(0, end)}|${text.substring(end)}\""
        }
        return null
    }
}
