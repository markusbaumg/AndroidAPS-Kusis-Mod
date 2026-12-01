package app.aaps.kusi.calmhome.ui.wizard

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import app.aaps.kusi.calmhome.model.wizard.SheetBGeometry
import app.aaps.kusi.calmhome.model.wizard.SheetBPage
import app.aaps.kusi.calmhome.ui.CalmTags
import app.aaps.kusi.calmhome.ui.CurveTags
import app.aaps.kusi.calmhome.ui.insulin.FlowTags

/**
 * B calm's render audit (CALM_WIZARD_SPEC.md §23.2, §23.5, §23.23), run on every B frame next to [app.aaps.kusi.calmhome.ui.ClipAudit]:
 * - the calm state has at most the five elements (every text in the sheet is inside one of the `calm_wiz_el_*`) and
 *   exactly one box, the primary (a box is a drawn shape whose sides are both ≥ 12 dp, tagged by `wizShape`);
 * - the sheet's top is the calm top (≥ the hero's bottom + 12 dp), a content top that covers the hero whole (in the
 *   home's empty band, §23.29 F6) or exactly the full-height top; Mehr and Details are full height;
 * - nothing of Calm home is half-sliced behind the sheet: no text of the home straddles the sheet's top;
 * - the insulin slot says "…" whenever its answer is pending, and no stale amount shows anywhere;
 * - the active insulin is said exactly once, the last bolus always (anti-stacking), on the main page, Mehr and Details;
 * - in a low on the carbs tab the primary is "Nur … KH eintragen", neutral and on, Mehr's first row is insulin, and the
 *   calculator's answer is words, never the big number (§23.29 F1); on the insulin tab the red card leads to carbs (F8);
 * - every wall has its words; every insulin amount has two decimals and "IE", and every two-decimal number is an
 *   insulin amount with its "IE" (§23.29 F1); no text is cut to "…";
 * - the primary's words stay on one line (§23.29 F4); no line of any text ends or starts with "·" (F5);
 * - the tab labels keep 12 dp from the tab's edges; the grams never outrank the insulin number.
 * Synthetic data only; nothing here doses.
 */
internal object SheetBAudit {

    data class Expect(
        /** the calm state of §23.2: finger up, no cue, main page, away from the walls */
        val calm: Boolean = false,
        /** the insulin slot must be "…" */
        val pending: Boolean = false,
        /** the carbs tab in a low */
        val lowCarbs: Boolean = false,
        /** a wall: its words must show */
        val wall: Boolean = false,
        /** the answer is near the max bolus: the amber words must show, on either tab (§23.29 F2) */
        val nearMax: Boolean = false,
        /** the insulin tab in a low: the red card leads to carbs (§23.29 F8) */
        val lowInsulin: Boolean = false
    )

    data class Measure(val sheetTop: Float, val kind: SheetBGeometry.Kind, val calmTop: Float, val elements: Int, val boxes: Int) {
        val full: Boolean get() = kind == SheetBGeometry.Kind.FULL
    }

    class Result(val findings: List<String>, val measure: Measure?)

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
    private fun SemanticsNode.tag(): String? = config.getOrNull(SemanticsProperties.TestTag)
    private fun SemanticsNode.text(): String = (config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "") +
        (config.getOrNull(SemanticsProperties.EditableText)?.text ?: "")

    private fun SemanticsNode.ancestors(): Sequence<SemanticsNode> = generateSequence(parent) { it.parent }
    private fun SemanticsNode.under(pred: (String) -> Boolean): Boolean = (tag()?.let(pred) == true) || ancestors().any { it.tag()?.let(pred) == true }

    /** Calm home's blocks that must be whole or covered: the hero, its meta line, the capsule, the curve and its summary */
    val BLOCKS = setOf(CalmTags.HERO, CalmTags.META, CalmTags.ROW1, CurveTags.PLOT, CurveTags.SUMMARY, CalmTags.LOOP_LINE)

    private val elements = listOf(WizardTags.EL_HEADER, WizardTags.EL_NUMBER, WizardTags.EL_CONTROL, WizardTags.EL_MORE, WizardTags.EL_PRIMARY)
    private val amount = Regex("(\\d+(?:,\\d+)?)[\\s\\u00A0]*IE\\b")

    /** a two-decimal number that is not followed by "IE" (glucose and the ISF have one decimal) */
    private val bareTwoDecimals = Regex("(?<![\\d,])\\d+,\\d\\d(?!\\d)(?![\\s\\u00A0\\u2060-]*IE)")

    private fun SemanticsNode.layout(): TextLayoutResult? {
        val out = mutableListOf<TextLayoutResult>()
        return if (config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out) == true) out.firstOrNull() else null
    }

    private fun TextLayoutResult.lines(): List<String> = (0 until lineCount).map { i ->
        layoutInput.text.text.substring(getLineStart(i), getLineEnd(i, visibleEnd = true)).trim()
    }
    private val iobPhrase = Regex("IE[\\s\\u00A0]aktiv|\\(aktiv[\\s\\u00A0]")

    /**
     * @param heroBottom, capsuleBottom Calm home's measured hero and capsule bottoms in dp
     * @param pxPerDp the screen's density
     */
    fun audit(
        root: SemanticsNode, view: CalmWizardView, expect: Expect, heroBottom: Float, capsuleBottom: Float, belowHeroTop: Float?, pxPerDp: Float, screenH: Float, fontScale: Float,
        heroTop: Float? = null
    ): Result {
        val bad = mutableListOf<String>()
        val nodes = root.all()
        fun dp(px: Float) = px / pxPerDp
        val sheet = nodes.firstOrNull { it.tag() == FlowTags.SHEET } ?: return Result(listOf("no sheet"), null)
        val b = nodes.firstOrNull { it.tag() == WizardTags.B_SHEET } ?: return Result(listOf("no B sheet"), null)
        val inSheet = b.all()
        val sheetTop = dp(sheet.positionInWindow.y)

        // ---- where the sheet sits (§23.5)
        val bands = SheetBGeometry.bands(fontScale)
        val calmTop = SheetBGeometry.calmTop(screenH, heroBottom, bands, belowHeroTop)
        val fullTop = SheetBGeometry.fullTop(capsuleBottom)
        val kind = when {
            kotlin.math.abs(sheetTop - fullTop) < 1f -> SheetBGeometry.Kind.FULL
            kotlin.math.abs(sheetTop - calmTop) < 1f -> SheetBGeometry.Kind.CALM
            else                                     -> SheetBGeometry.Kind.CONTENT
        }
        // a content top covers the hero whole: in the band between the capsule and the hero's top, never in the hero
        if (kind == SheetBGeometry.Kind.CONTENT && (heroTop == null || sheetTop > heroTop + 0.5f || sheetTop < fullTop - 0.5f))
            bad += "sheet top $sheetTop is neither the calm top $calmTop, a content top in the band $fullTop..$heroTop nor the full top $fullTop"
        // the whole hero stays visible (the 12 dp under it shrink only to cover the next block whole, SheetBGeometry.calmTop)
        if (kind == SheetBGeometry.Kind.CALM && sheetTop < heroBottom - 0.5f) bad += "sheet top $sheetTop cuts the hero (bottom $heroBottom)"
        if (kind == SheetBGeometry.Kind.CALM && sheetTop < heroBottom + 12f - 0.5f && (belowHeroTop == null || sheetTop > belowHeroTop + 0.5f))
            bad += "sheet top $sheetTop is closer than 12 dp to the hero ($heroBottom) without a reason"
        if ((view.page == SheetBPage.MEHR || view.page == SheetBPage.DETAILS) && kind != SheetBGeometry.Kind.FULL) bad += "Mehr or Details is not full height"

        // ---- the backdrop: nothing half-sliced behind the sheet
        val home = nodes.firstOrNull { it.tag() == CalmTags.SCREEN }
        home?.all()?.filter { n -> n.text().isNotBlank() || n.tag() in BLOCKS }?.forEach { n ->
            val top = dp(n.positionInWindow.y)
            val bottom = top + dp(n.size.height.toFloat())
            if (n.size.height > 0 && top < sheetTop - 0.5f && bottom > sheetTop + 0.5f) bad += "the sheet slices \"${n.text().ifBlank { n.tag() }}\" of the home ($top..$bottom at $sheetTop)"
        }

        // ---- texts in the sheet
        val texts = inSheet.filter { it.text().isNotBlank() && it.size.height > 0 && it.size.width > 0 }
        texts.forEach { n ->
            val t = n.text()
            amount.findAll(t).forEach { m -> if (!Regex("\\d+,\\d\\d").matches(m.groupValues[1])) bad += "an insulin amount without two decimals: \"${m.value}\" in \"$t\"" }
            // the big number's unit is its own text next to it; the keypad field is what is typed
            val number = n.tag() == WizardTags.HERO_NUMBER || n.under { it == WizardTags.KEYPAD_FIELD }
            if (!number) bareTwoDecimals.findAll(t).forEach { m -> bad += "a two-decimal number without \"IE\": \"${m.value}\" in \"$t\"" }
            val ok = n.tag() == WizardTags.IE_SLOT || t == "AAPS rechnet …"
            if (t.trimEnd().endsWith("…") && !ok) bad += "an ellipsis: \"$t\""
            // §23.29 F5: a dot only between two parts of one line
            n.layout()?.lines()?.forEach { l -> if (l.endsWith("·") || l.startsWith("·")) bad += "a line ends or starts with \"·\": \"$l\" in \"${t.replace("\n", " / ")}\"" }
        }
        nodes.firstOrNull { it.tag() == WizardTags.HERO_NUMBER }?.let { n ->
            if (!Regex("\\d+,\\d\\d").matches(n.text()) && view.page != app.aaps.kusi.calmhome.model.wizard.SheetBPage.EXACT) bad += "the IE number is not two decimals: \"${n.text()}\""
        }
        // the biggest number is insulin: the grams never outrank it
        val gramsH = nodes.firstOrNull { it.tag() == WizardTags.GRAMS }?.size?.height ?: 0
        val heroH = nodes.firstOrNull { it.tag() == WizardTags.HERO_NUMBER }?.size?.height ?: 0
        if (gramsH > 0 && heroH > 0 && heroH <= gramsH) bad += "the grams outrank the IE number"

        // ---- the five elements and the one box (§23.2)
        val presentElements = elements.count { tag -> inSheet.any { it.tag() == tag } }
        val outside = texts.filter { n -> !n.under { it in elements } }
        val boxes = inSheet.filter { n ->
            n.config.getOrNull(WizShapeKey) != null && dp(n.size.width.toFloat()) >= 12f && dp(n.size.height.toFloat()) >= 12f
        }
        val cueItems = nodes.firstOrNull { it.tag() == WizardTags.CUE }?.children?.count { c -> c.all().any { it.text().isNotBlank() } } ?: 0
        val helper = inSheet.any { (it.tag() == WizardTags.HELPER || it.tag() == WizardTags.WALL) && it.text().isNotBlank() }
        val elementCount = if (view.page == app.aaps.kusi.calmhome.model.wizard.SheetBPage.MAIN) presentElements + cueItems + (if (helper) 1 else 0) else presentElements
        if (expect.calm) {
            if (presentElements > 5) bad += "more than five elements"
            outside.forEach { bad += "a text outside the five elements in the calm state: \"${it.text()}\"" }
            if (boxes.size != 1 || boxes.single().config.getOrNull(WizShapeKey)?.startsWith("primary") != true)
                bad += "the calm state must have exactly one box, the primary: ${boxes.map { it.config.getOrNull(WizShapeKey) }}"
        }

        // ---- pending: "…" and no stale amount
        val slot = nodes.firstOrNull { it.tag() == WizardTags.IE_SLOT }
        val primaryText = nodes.firstOrNull { it.tag() == WizardTags.EL_PRIMARY }?.all()?.joinToString(" ") { it.text() }?.trim().orEmpty()
        val quiet = nodes.firstOrNull { it.tag() == WizardTags.QUIET }?.text().orEmpty()
        if (expect.pending) {
            if (slot?.text() != "…") bad += "pending, but the IE slot says \"${slot?.text()}\""
            if (amount.containsMatchIn(primaryText)) bad += "pending, but the primary offers an amount: \"$primaryText\""
            if (quiet.contains("gerundet") || quiet.contains("Essen")) bad += "pending, but the quiet text sums: \"$quiet\""
        }

        // ---- the primary's words on one line (§23.29 F4)
        nodes.firstOrNull { it.tag() == WizardTags.PRIMARY_TEXT }?.let { pt ->
            val l = (pt.all().firstNotNullOfOrNull { it.layout() })
            if (l == null) bad += "the primary's words have no text layout"
            else if (l.lineCount != 1 || l.hasVisualOverflow) bad += "the primary's words take ${l.lineCount} lines${if (l.hasVisualOverflow) ", cut" else ""}: \"${pt.all().joinToString("") { it.text() }}\""
        }

        // ---- anti-stacking: the active insulin once, the last bolus always
        if (view.page == SheetBPage.MAIN || view.page == SheetBPage.MEHR || view.page == SheetBPage.EXACT) {
            val n = iobPhrase.findAll(quiet).count()
            if (n != 1) bad += "the active insulin is said $n times in \"$quiet\""
            if (!quiet.contains("Bolus")) bad += "no last bolus in \"$quiet\""
        }
        if (view.page == SheetBPage.DETAILS) {
            val panel = nodes.firstOrNull { it.tag() == WizardTags.DETAILS_PANEL }?.all().orEmpty()
            val facts = nodes.firstOrNull { it.tag() == WizardTags.DETAILS_FACTS }?.text().orEmpty()
            if (!facts.contains("Bolus")) bad += "Details: no last bolus (\"$facts\")"
            // the active insulin: the "aktiv" row of the sum, or "Aktives Insulin … IE" under "nicht gezählt", or the counted list
            val iob = panel.count { it.text() == "aktiv" } + panel.count { it.text().contains("Aktives Insulin") }
            val pendingPage = panel.any { it.text() == "AAPS rechnet …" }
            if (iob < 1 && !pendingPage) bad += "Details: the active insulin is not there"
        }

        // ---- the low on the carbs tab: Nur KH is the strong, enabled button; insulin is Mehr's first row
        if (expect.lowCarbs) {
            val p = nodes.firstOrNull { it.tag() == WizardTags.EL_PRIMARY }
            if (!primaryText.startsWith("Nur ") || !primaryText.contains("KH eintragen")) bad += "low: the primary is \"$primaryText\", not Nur KH"
            if (p?.config?.getOrNull(SemanticsProperties.Disabled) != null) bad += "low: the primary is off (a lock)"
            if (p?.config?.getOrNull(WizShapeKey) != "primary_neutral") bad += "low: the primary is ${p?.config?.getOrNull(WizShapeKey)}, not neutral"
            val more = nodes.firstOrNull { it.tag() == WizardTags.EL_MORE }?.config?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
            // the insulin row carries AAPS's answer; while it is pending there is none to offer (never a stale one)
            if (!expect.pending && !more.startsWith("Mehr: Insulin ")) bad += "low: Mehr does not start with the insulin row: \"$more\""
            if (expect.pending && Regex("\\d+,\\d\\d").containsMatchIn(more)) bad += "low and pending: Mehr offers an amount: \"$more\""
            if (nodes.none { it.tag() == FlowTags.LOW_WARNING }) bad += "low: no red card"
            // §23.29 F1: the calculator's answer is quiet words; the grams and Nur KH outrank it
            if (inSheet.any { it.tag() == WizardTags.HERO_NUMBER }) bad += "low: the calculator's answer is the big number"
        }
        if (expect.lowInsulin) {
            val card = inSheet.firstOrNull { it.tag() == FlowTags.LOW_WARNING && it.config.getOrNull(SemanticsProperties.Role) != null }
            val words = card?.all()?.joinToString(" ") { it.text() }.orEmpty()
            if (card == null || !words.contains("Kohlenhydrate eintragen")) bad += "low on the insulin tab: the red card does not lead to carbs"
            else if (card.config.getOrNull(SemanticsActions.OnClick) == null) bad += "low on the insulin tab: the red card's carbs action is not a target"
            else if (dp(card.size.height.toFloat()) < 48f - 0.5f) bad += "low on the insulin tab: the red card is under 48 dp"
        }
        if (expect.nearMax) {
            val h = nodes.firstOrNull { it.tag() == WizardTags.HELPER }?.text().orEmpty().replace('\u00A0', ' ')
            if (!h.startsWith("Nahe deinem Max-Bolus")) bad += "near the max bolus, but the helper says \"$h\""
        }

        // ---- walls come with words
        if (expect.wall) {
            val w = nodes.firstOrNull { it.tag() == WizardTags.WALL }?.text().orEmpty()
            if (!w.startsWith("Stopp:")) bad += "a wall without words"
        }

        // ---- tab labels ≥ 12 dp from the tab's edges
        listOf(WizardTags.TAB_CARBS to WizardTags.TAB_LABEL_CARBS, WizardTags.TAB_INSULIN to WizardTags.TAB_LABEL_INSULIN).forEach { (tabTag, labelTag) ->
            val tab = nodes.firstOrNull { it.tag() == tabTag } ?: return@forEach
            val label = nodes.firstOrNull { it.tag() == labelTag } ?: return@forEach
            val l = dp(label.positionInWindow.x - tab.positionInWindow.x)
            val r = dp(tab.positionInWindow.x + tab.size.width - label.positionInWindow.x - label.size.width)
            if (l < 12f - 0.5f || r < 12f - 0.5f) bad += "tab label $labelTag only ${"%.1f".format(l)} / ${"%.1f".format(r)} dp from the tab's edges"
        }
        return Result(bad, Measure(sheetTop, kind, calmTop, elementCount, boxes.size))
    }
}
