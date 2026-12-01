package app.aaps.kusi.calmhome.ui.wizard

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.aaps.kusi.calmhome.ui.CalmTags
import app.aaps.kusi.calmhome.ui.CurveTags
import app.aaps.kusi.calmhome.ui.insulin.FlowTags

/**
 * B calm's render audit (CALM_WIZARD_SPEC.md §23.2, §23.5, §23.23), run on every B frame next to [app.aaps.kusi.calmhome.ui.ClipAudit]:
 * - the calm state has at most the five elements (every text in the sheet is inside one of the `calm_wiz_el_*`) and
 *   exactly one box, the primary (a box is a drawn shape whose sides are both ≥ 12 dp, tagged by `wizShape`);
 * - the sheet's top is the calm top (≥ the hero's bottom + 12 dp) or exactly the full-height top;
 * - nothing of Calm home is half-sliced behind the sheet: no text of the home straddles the sheet's top;
 * - the insulin slot says "…" whenever its answer is pending, and no stale amount shows anywhere;
 * - the active insulin is said exactly once, the last bolus always (anti-stacking);
 * - in a low on the carbs tab the primary is "Nur … KH eintragen", neutral and on, and Mehr's first row is insulin;
 * - every wall has its words; every insulin amount has two decimals and "IE"; no text is cut to "…";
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
        val wall: Boolean = false
    )

    data class Measure(val sheetTop: Float, val full: Boolean, val calmTop: Float, val elements: Int, val boxes: Int)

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
    private val iobPhrase = Regex("IE[\\s\\u00A0]aktiv|\\(aktiv[\\s\\u00A0]")

    /**
     * @param heroBottom, capsuleBottom Calm home's measured hero and capsule bottoms in dp
     * @param pxPerDp the screen's density
     */
    fun audit(
        root: SemanticsNode, view: CalmWizardView, expect: Expect, heroBottom: Float, capsuleBottom: Float, belowHeroTop: Float?, pxPerDp: Float, screenH: Float, fontScale: Float
    ): Result {
        val bad = mutableListOf<String>()
        val nodes = root.all()
        fun dp(px: Float) = px / pxPerDp
        val sheet = nodes.firstOrNull { it.tag() == FlowTags.SHEET } ?: return Result(listOf("no sheet"), null)
        val b = nodes.firstOrNull { it.tag() == WizardTags.B_SHEET } ?: return Result(listOf("no B sheet"), null)
        val inSheet = b.all()
        val sheetTop = dp(sheet.positionInWindow.y)

        // ---- where the sheet sits (§23.5)
        val bands = app.aaps.kusi.calmhome.model.wizard.SheetBGeometry.bands(fontScale)
        val calmTop = app.aaps.kusi.calmhome.model.wizard.SheetBGeometry.calmTop(screenH, heroBottom, bands, belowHeroTop)
        val fullTop = app.aaps.kusi.calmhome.model.wizard.SheetBGeometry.fullTop(capsuleBottom)
        val full = kotlin.math.abs(sheetTop - fullTop) < 1f
        if (!full && kotlin.math.abs(sheetTop - calmTop) >= 1f) bad += "sheet top $sheetTop is neither the calm top $calmTop nor the full top $fullTop"
        // the whole hero stays visible (the 12 dp under it shrink only to cover the next block whole, SheetBGeometry.calmTop)
        if (!full && sheetTop < heroBottom - 0.5f) bad += "sheet top $sheetTop cuts the hero (bottom $heroBottom)"
        if (!full && sheetTop < heroBottom + 12f - 0.5f && (belowHeroTop == null || sheetTop > belowHeroTop + 0.5f)) bad += "sheet top $sheetTop is closer than 12 dp to the hero ($heroBottom) without a reason"
        if (view.page != app.aaps.kusi.calmhome.model.wizard.SheetBPage.MAIN && !full) bad += "a page that is not full height"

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
            val ok = n.tag() == WizardTags.IE_SLOT || t == "AAPS rechnet …"
            if (t.trimEnd().endsWith("…") && !ok) bad += "an ellipsis: \"$t\""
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

        // ---- anti-stacking: the active insulin once, the last bolus always
        if (view.page == app.aaps.kusi.calmhome.model.wizard.SheetBPage.MAIN || view.page == app.aaps.kusi.calmhome.model.wizard.SheetBPage.MEHR) {
            val n = iobPhrase.findAll(quiet).count()
            if (n != 1) bad += "the active insulin is said $n times in \"$quiet\""
            if (!quiet.contains("Bolus")) bad += "no last bolus in \"$quiet\""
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
        return Result(bad, Measure(sheetTop, full, calmTop, elementCount, boxes.size))
    }
}
