package app.aaps.kusi.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.BitSet
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * KUSI: phone widgets, test helper. Finds every text of a laid-out widget view tree that cannot be read in full.
 *
 * Works on the views the framework measured and laid out (RemoteViews.apply + measure + layout), at the real size:
 *  - lines: a line wider than its box, more lines than maxLines (the rest is not drawn), an ellipsis, a word broken
 *    across two lines, a view lower than its visible lines, a paragraph whose last line is one short word ("PM")
 *  - glyphs: each text is drawn alone (no shadow) and its ink is compared with what is really visible of it: its own
 *    bounds (the parent clips every child to them), every ancestor's bounds and padding box, the widget bounds
 *  - overlap: no two texts share a visible ink pixel, no text is drawn over a shape (chip, pill, meter bar, icon) that
 *    is not its own, and a text keeps its distance to the texts and shapes beside it on its line: [WORD_GAP_FACTOR]
 *    word spaces and at least a " · " of either to another text (else "12,35 U120 g" reads as one run), one word
 *    space to a shape
 *  - a text over its own pill keeps [PILL_INSET_DP] from the pill's rounded ends
 *  - fixed sizes: a view with a dp size in the layout (pills, arrow, history column) gets that size and lies inside
 *    every ancestor
 * Decor layers that are larger than the card on purpose (glass, scrim, bloom) are not checked.
 */
internal object HomeWidgetClipCheck {

    /** One problem; [rect] in root coordinates (to mark it in a render) */
    data class Finding(val view: String, val text: String, val problem: String, val rect: Rect) {

        override fun toString() = if (text.isEmpty()) "'$view': $problem" else "'$view' (\"$text\"): $problem"
    }

    /** Alpha from which a pixel counts as ink (all widget texts are opaque; leaves out the anti-aliased fringe) */
    private const val INK_ALPHA = 128

    /** Pixels of rounding tolerated at an edge */
    private const val TOLERANCE_PX = 1

    /** Share of its declared width a weighted view (layout_weight in a LinearLayout) may shrink to before it counts as squeezed */
    private const val MIN_WEIGHTED_SHARE = 0.75f

    /** Layers drawn larger than the card on purpose */
    private val DECOR = setOf("glass_tint", "glass_film", "bg_scrim", "bloom")

    /**
     * [wordSpace]: the widest space advance inside the text as laid out (spans included, 0 without a space);
     * [separator]: the widest separator run inside it (" · " between two phrases), 0 without one;
     * [space]: a space of the view's own text size
     */
    private class Ink(
        val view: TextView, val name: String, val text: String, val bounds: Rect, val pixels: BitSet,
        val wordSpace: Float, val separator: Float, val space: Float
    )

    /** Glyphs that separate two phrases inside one text ("gesperrt · Daten alt") */
    private val SEPARATORS = setOf('·', '•', '|')

    fun check(root: ViewGroup): List<Finding> {
        val findings = mutableListOf<Finding>()
        val inks = mutableListOf<Ink>()
        val boxes = mutableListOf<View>()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is TextView && v.text.isNotEmpty()) checkText(root, v, findings)?.let { inks += it }
            else if (v !== root && v.id != View.NO_ID && entryName(v) !in DECOR) {
                checkFixed(root, v, findings)
                // drawn shapes a text must not touch: chips (background), pills, meter bars, icons
                if (v.background != null || (v is ImageView && v.drawable != null)) boxes += v
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        val density = root.resources.displayMetrics.density
        val minGap = MIN_GAP_DP * density
        // a word space of the largest body text: the most a shape gap asks for (the BG digits keep their designed 8 dp to the arrow)
        val bodySpace = android.text.TextPaint().apply {
            textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, BODY_TEXT_SP, root.resources.displayMetrics)
        }.measureText(" ")
        for (i in inks.indices) for (j in i + 1 until inks.size) {
            val a = inks[i]
            val b = inks[j]
            val both = Rect(a.bounds).apply { union(b.bounds) }
            if (Rect.intersects(a.bounds, b.bounds)) {
                val common = (a.pixels.clone() as BitSet).apply { and(b.pixels) }.cardinality()
                if (common > 0) {
                    findings += Finding(a.name, a.text, "overlaps '${b.name}' (\"${b.text}\") in $common px", both)
                    continue
                }
            }
            // Side by side on one line: the gap between the glyphs must be clearly wider than a word space inside either
            // text, else the two read as one run ("12,35 U120 g": 5.7 dp between them, 5.0 dp between "12,35" and "U"),
            // and at least as wide as a " · " inside either ("34,2 U gesperrt · Daten alt": 9 dp before "gesperrt", 13 dp
            // around the dot, so "34,2 U gesperrt" read as one phrase)
            val gap = gapOnOneLine(a.bounds, b.bounds)
            val need = maxOf(minGap, WORD_GAP_FACTOR * max(a.wordSpace, b.wordSpace), max(a.separator, b.separator))
            if (gap != null && gap < need)
                findings += Finding(a.name, a.text, "only ${"%.1f".format(gap / density)} dp from '${b.name}' (\"${b.text}\"), needs ${"%.1f".format(need / density)}", both)
        }
        for (ink in inks) for (box in boxes) {
            // the chip around its own text
            if (isAncestor(box, ink.view)) continue
            val shape = Rect(bounds(root, box)).apply { cut(visible(clips(root, box))) }
            if (shape.isEmpty) continue
            val both = Rect(ink.bounds).apply { union(shape) }
            // the pill under its own text (a sibling laid over it): the text stays clear of the rounded ends
            if (box.parent === ink.view.parent && Rect.intersects(bounds(root, box), bounds(root, ink.view))) {
                val inset = PILL_INSET_DP * density
                val side = min(ink.bounds.left - shape.left, shape.right - ink.bounds.right)
                if (side < inset - TOLERANCE_PX)
                    findings += Finding(ink.name, ink.text, "only ${"%.1f".format(side / density)} dp inside the end of its '${name(box)}', needs ${"%.0f".format(PILL_INSET_DP)}", both)
                if (ink.bounds.top < shape.top - TOLERANCE_PX || ink.bounds.bottom > shape.bottom + TOLERANCE_PX)
                    findings += Finding(ink.name, ink.text, "reaches past the top or bottom of its '${name(box)}'", both)
                continue
            }
            val need = max(MIN_SHAPE_GAP_DP * density, min(ink.space, bodySpace))
            if (Rect.intersects(ink.bounds, shape)) findings += Finding(ink.name, ink.text, "drawn over '${name(box)}'", both)
            else gapOnOneLine(ink.bounds, shape)?.takeIf { it < need }?.let {
                findings += Finding(ink.name, ink.text, "only ${"%.1f".format(it / density)} dp from '${name(box)}', needs ${"%.1f".format(need / density)}", both)
            }
        }
        return findings
    }

    /** Smallest gap between two texts on one line (less reads as one word) */
    private const val MIN_GAP_DP = 3f

    /** Two texts on one line keep this many word spaces (of the wider space of the two) between them */
    private const val WORD_GAP_FACTOR = 2f

    /**
     * Smallest gap between a text and a shape beside it (chip, pill, bar, icon); at least a word space of the text, at
     * most one of [BODY_TEXT_SP] (a word space of the 60 dp BG digits is 15 dp, not a measure for the arrow beside them)
     */
    private const val MIN_SHAPE_GAP_DP = 2f

    /** The largest body text of the widget (IOB / KH values) */
    private const val BODY_TEXT_SP = 16f

    /** A text over its own pill keeps this much room to the pill's left and right end (the rounded part) */
    private const val PILL_INSET_DP = 6f

    /** The last line of a wrapped paragraph that is one word and narrower than this share of the line above is an orphan */
    private const val ORPHAN_SHARE = 0.4f

    /** Horizontal gap of [a] and [b] when they share more than half the height of the lower one; null when not on one line */
    private fun gapOnOneLine(a: Rect, b: Rect): Int? {
        val rowOverlap = min(a.bottom, b.bottom) - max(a.top, b.top)
        if (rowOverlap <= min(a.height(), b.height()) / 2) return null
        return max(b.left - a.right, a.left - b.right)
    }

    private fun isAncestor(a: View, v: View): Boolean = generateSequence(v.parent) { it.parent }.any { it === a }

    private fun bounds(root: ViewGroup, v: View): Rect = inRoot(root, v, Rect(0, 0, v.width, v.height))

    private fun entryName(v: View): String = if (v.id == View.NO_ID) "" else try {
        v.resources.getResourceEntryName(v.id)
    } catch (e: Exception) {
        "#" + Integer.toHexString(v.id)
    }

    private fun name(v: View): String = entryName(v).ifEmpty { if (v is TextView) "label" else "(no id)" }

    private fun inRoot(root: ViewGroup, v: View, r: Rect): Rect = Rect(r).also { if (v !== root) root.offsetDescendantRectToMyCoords(v, it) }

    /** this ∩ [other], empty when they do not meet (Rect.intersect leaves the rect unchanged then) */
    private fun Rect.cut(other: Rect) {
        if (!intersect(other)) setEmpty()
    }

    /** A clip that applies to [v] and who sets it, in root coordinates, innermost first */
    private class Clip(val by: String, val rect: Rect)

    /**
     * Everything that clips the drawing of [v]: its own bounds (ViewGroup.clipChildren, the default), each ancestor's
     * bounds and its padding box (clipToPadding, the default, when it has padding), and the widget bounds (the host).
     */
    private fun clips(root: ViewGroup, v: View): List<Clip> {
        val out = mutableListOf<Clip>()
        var cur: View = v
        while (true) {
            val parent = cur.parent as? ViewGroup
            if (cur === root || parent == null || parent.clipChildren)
                out += Clip(if (cur === v) "its own bounds" else "${name(cur)} ${cur.javaClass.simpleName}", inRoot(root, cur, Rect(0, 0, cur.width, cur.height)))
            if (cur !== v && cur is ViewGroup && cur.clipToPadding && (cur.paddingLeft or cur.paddingTop or cur.paddingRight or cur.paddingBottom) != 0)
                out += Clip(
                    "padding of ${name(cur)} ${cur.javaClass.simpleName}",
                    inRoot(root, cur, Rect(cur.scrollX + cur.paddingLeft, cur.scrollY + cur.paddingTop, cur.scrollX + cur.width - cur.paddingRight, cur.scrollY + cur.height - cur.paddingBottom))
                )
            if (cur === root || parent == null) break
            cur = parent
        }
        return out
    }

    private fun visible(clips: List<Clip>): Rect = Rect(clips.first().rect).also { r -> clips.drop(1).forEach { r.cut(it.rect) } }

    private fun checkFixed(root: ViewGroup, v: View, findings: MutableList<Finding>) {
        val lp = v.layoutParams ?: return
        val own = inRoot(root, v, Rect(0, 0, v.width, v.height))
        // A weighted view in a LinearLayout is meant to give way when the row is full (quick-bolus pills, lock box), but by a quarter at most;
        // whether its text still fits is checked on the text itself
        val minWidth = if ((lp as? LinearLayout.LayoutParams)?.weight?.let { it > 0f } == true) lp.width * MIN_WEIGHTED_SHARE else lp.width.toFloat()
        if (lp.width > 0 && v.width < minWidth - TOLERANCE_PX) findings += Finding(name(v), "", "squeezed to ${v.width} px of its ${lp.width} px width", own)
        if (lp.height > 0 && v.height < lp.height - TOLERANCE_PX) findings += Finding(name(v), "", "squeezed to ${v.height} px of its ${lp.height} px height", own)
        for (c in clips(root, v).drop(1)) {
            val inside = Rect(own).apply { cut(c.rect) }
            if (own.width() - inside.width() > TOLERANCE_PX || own.height() - inside.height() > TOLERANCE_PX)
                findings += Finding(name(v), "", "cut by ${c.by}: ${own.toShortString()} outside ${c.rect.toShortString()}", own)
        }
    }

    private fun checkText(root: ViewGroup, tv: TextView, findings: MutableList<Finding>): Ink? {
        val layout = tv.layout ?: return null
        val text = tv.text.toString()
        val shownText = text.replace("\n", "⏎")
        val nm = name(tv)
        val own = inRoot(root, tv, Rect(0, 0, tv.width, tv.height))
        fun add(problem: String, rect: Rect = own) {
            findings += Finding(nm, shownText, problem, rect)
        }

        // Lines
        val box = tv.width - tv.compoundPaddingLeft - tv.compoundPaddingRight
        val maxLines = tv.maxLines.takeIf { it > 0 } ?: Int.MAX_VALUE
        val lines = layout.lineCount
        for (i in 0 until lines) {
            // getLineMax: without trailing whitespace and line breaks (getLineWidth counts the "\n" as a glyph)
            val w = ceil(layout.getLineMax(i)).toInt()
            if (w > box + TOLERANCE_PX) add("line ${i + 1} is $w px wide, its box $box px")
            if (layout.getEllipsisCount(i) > 0) {
                val start = layout.getLineStart(i) + layout.getEllipsisStart(i)
                add("ellipsized, \"${text.substring(start, min(text.length, start + layout.getEllipsisCount(i)))}\" not shown")
            }
            if (i < lines - 1) {
                val end = layout.getLineEnd(i)
                if (end in 1..text.length && !text[end - 1].isWhitespace() && end < text.length && !text[end].isWhitespace())
                    add("wrapped inside a word: \"${text.substring(layout.getLineStart(i), end)}\" | \"${text.substring(end, layout.getLineEnd(i + 1)).trimEnd()}\"")
            }
        }
        if (lines > maxLines) add("$lines lines, maxLines $maxLines: \"${text.substring(layout.getLineStart(maxLines)).replace("\n", "⏎")}\" not shown")
        val shownLines = min(lines, maxLines)
        // Orphan: a paragraph wrapped so that its last line is one short word ("No data since 11/17, 3:06" | "PM")
        for (i in 1 until shownLines) {
            if (text.getOrNull(layout.getLineEnd(i - 1) - 1) == '\n') continue // first line of a paragraph
            val end = layout.getLineEnd(i)
            if (end < text.length && text[end - 1] != '\n') continue // not the last line of its paragraph
            val word = text.substring(layout.getLineStart(i), end).trim()
            if (word.isNotEmpty() && word.none { it.isWhitespace() } && layout.getLineMax(i) < ORPHAN_SHARE * layout.getLineMax(i - 1))
                add("orphan: \"$word\" alone on line ${i + 1} under \"${text.substring(layout.getLineStart(i - 1), layout.getLineEnd(i - 1)).trim()}\"")
        }
        // widest space between two words as laid out (a space in a smaller unit span is narrower than the view's own)
        var wordSpace = 0f
        for (k in 0 until text.length - 1) {
            if (text[k] != ' ' || layout.getLineForOffset(k) != layout.getLineForOffset(k + 1)) continue
            wordSpace = max(wordSpace, kotlin.math.abs(layout.getPrimaryHorizontal(k + 1) - layout.getPrimaryHorizontal(k)))
        }
        // widest separator run (" · ") between two words on one line, from the end of one word to the start of the next
        var separator = 0f
        var k = 0
        while (k < text.length) {
            if (text[k] != ' ' && text[k] !in SEPARATORS) { k++; continue }
            var e = k
            while (e < text.length && (text[e] == ' ' || text[e] in SEPARATORS)) e++
            if (k > 0 && e < text.length && (k until e).any { text[it] in SEPARATORS } && layout.getLineForOffset(k) == layout.getLineForOffset(e))
                separator = max(separator, kotlin.math.abs(layout.getPrimaryHorizontal(e) - layout.getPrimaryHorizontal(k)))
            k = e
        }
        val need = layout.getLineBottom(shownLines - 1) + tv.compoundPaddingTop + tv.compoundPaddingBottom
        if (tv.height < need - TOLERANCE_PX) add("${tv.height} px high, its lines need $need px")

        // Glyphs: the text alone, without its shadow, against everything that clips it
        val margin = (tv.textSize * 2).toInt() + 8
        val contentW = max(tv.width, tv.totalPaddingLeft + layout.width + tv.totalPaddingRight)
        val contentH = max(tv.height, tv.totalPaddingTop + layout.height + tv.totalPaddingBottom)
        val bmp = Bitmap.createBitmap(contentW + 2 * margin, contentH + 2 * margin, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.translate((margin + tv.totalPaddingLeft - tv.scrollX).toFloat(), (margin + tv.totalPaddingTop - tv.scrollY).toFloat())
        val paint = tv.paint
        val radius = tv.shadowRadius
        paint.clearShadowLayer()
        try {
            layout.draw(canvas)
        } finally {
            if (radius > 0f) paint.setShadowLayer(radius, tv.shadowDx, tv.shadowDy, tv.shadowColor)
        }
        val origin = inRoot(root, tv, Rect(-margin, -margin, -margin, -margin))
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        bmp.recycle()
        val clips = clips(root, tv)
        val vis = visible(clips)
        val ink = Rect()
        val pixels = BitSet()
        var any = false
        for (y in 0 until contentH + 2 * margin) for (x in 0 until contentW + 2 * margin) {
            if ((px[y * (contentW + 2 * margin) + x] ushr 24) < INK_ALPHA) continue
            val rx = origin.left + x
            val ry = origin.top + y
            if (!any) ink.set(rx, ry, rx + 1, ry + 1) else ink.union(rx, ry, rx + 1, ry + 1)
            any = true
            if (vis.contains(rx, ry)) pixels.set(ry * root.width + rx)
        }
        if (!any) return null
        // innermost clip that cuts the ink, with the cut per side
        for (c in clips) {
            val r = c.rect
            val cuts = listOfNotNull(
                (r.left - ink.left).takeIf { it > TOLERANCE_PX }?.let { "$it px left" },
                (ink.right - r.right).takeIf { it > TOLERANCE_PX }?.let { "$it px right" },
                (r.top - ink.top).takeIf { it > TOLERANCE_PX }?.let { "$it px at the top" },
                (ink.bottom - r.bottom).takeIf { it > TOLERANCE_PX }?.let { "$it px at the bottom" }
            )
            if (cuts.isNotEmpty()) {
                add("glyphs cut by ${c.by}: ${cuts.joinToString()}", Rect(ink))
                break
            }
        }
        return Ink(tv, nm, shownText, Rect(ink).apply { cut(vis) }, pixels, wordSpace, separator, tv.paint.measureText(" "))
    }
}
