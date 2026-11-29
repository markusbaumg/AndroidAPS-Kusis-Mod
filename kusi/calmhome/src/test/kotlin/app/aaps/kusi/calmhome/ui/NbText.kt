package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider

/**
 * The ship round keeps numbers and units together with a no-break space ("20 min", "1,00 U"). The tests name
 * the words with a plain space; these matchers treat a no-break space (and a narrow one) as a space and drop the
 * word joiner that keeps "U/h" together (SF4), nothing else.
 * Same names and parameters as the stock `onNodeWithText` / `onAllNodesWithText` / `hasText`.
 */
internal fun String.nb(): String = replace('\u00A0', ' ').replace('\u202F', ' ').replace("\u2060", "")

internal fun hasText(text: String, substring: Boolean = false, ignoreCase: Boolean = false): SemanticsMatcher =
    SemanticsMatcher("Text (no-break space as space) ${if (substring) "contains" else "is"} '$text'") { node ->
        val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            listOfNotNull(node.config.getOrNull(SemanticsProperties.EditableText)?.text) +
            listOfNotNull(node.config.getOrNull(SemanticsProperties.InputText)?.text)
        val want = text.nb()
        texts.any { t -> if (substring) t.nb().contains(want, ignoreCase) else t.nb().equals(want, ignoreCase) }
    }

internal fun SemanticsNodeInteractionsProvider.onNodeWithText(
    text: String, substring: Boolean = false, ignoreCase: Boolean = false, useUnmergedTree: Boolean = false
): SemanticsNodeInteraction = onNode(hasText(text, substring, ignoreCase), useUnmergedTree)

internal fun SemanticsNodeInteractionsProvider.onAllNodesWithText(
    text: String, substring: Boolean = false, ignoreCase: Boolean = false, useUnmergedTree: Boolean = false
): SemanticsNodeInteractionCollection = onAllNodes(hasText(text, substring, ignoreCase), useUnmergedTree)
