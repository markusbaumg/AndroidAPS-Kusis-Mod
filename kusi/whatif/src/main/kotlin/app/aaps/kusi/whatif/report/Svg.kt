package app.aaps.kusi.whatif.report

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Small inline SVG charts for the report (DESIGN 7.3): no library, no external reference. Colours come from the
 * page's CSS classes (`.s-base`, `.s-var`, `.s-pos`, `.s-neg`, `.s-axis`, `.s-text`), so light and dark mode and
 * printing follow the page.
 */
object Svg {

    private const val W = 680.0
    private const val H = 200.0
    private const val LEFT = 48.0
    private const val RIGHT = 8.0
    private const val TOP = 12.0
    private const val BOTTOM = 26.0

    private fun f(v: Double) = String.format(Locale.ROOT, "%.1f", v)
    private fun esc(s: String) = Html.esc(s)

    private fun open(title: String) =
        "<svg class=\"chart\" viewBox=\"0 0 ${f(W)} ${f(H)}\" role=\"img\" aria-label=\"${esc(title)}\"><title>${esc(title)}</title>"

    private fun label(x: Double, y: Double, text: String, anchor: String = "middle") =
        "<text class=\"s-text\" x=\"${f(x)}\" y=\"${f(y)}\" text-anchor=\"$anchor\">${esc(text)}</text>"

    /** Signed bars around a zero line, e.g. the SMB delta per hour of day. */
    fun signedBars(title: String, values: DoubleArray, labels: List<String>, labelEvery: Int, unit: String): String {
        val maxAbs = values.maxOfOrNull { abs(it) }?.takeIf { it > 0 } ?: 1.0
        val plotH = H - TOP - BOTTOM
        val zero = TOP + plotH / 2
        val slot = (W - LEFT - RIGHT) / values.size
        val sb = StringBuilder(open(title))
        sb.append("<line class=\"s-axis\" x1=\"${f(LEFT)}\" x2=\"${f(W - RIGHT)}\" y1=\"${f(zero)}\" y2=\"${f(zero)}\"/>")
        sb.append(label(LEFT - 4, TOP + 8, "+" + num(maxAbs) + " " + unit, "end"))
        sb.append(label(LEFT - 4, H - BOTTOM, "-" + num(maxAbs), "end"))
        values.forEachIndexed { i, v ->
            val h = abs(v) / maxAbs * (plotH / 2)
            val x = LEFT + i * slot + slot * 0.15
            val y = if (v >= 0) zero - h else zero
            sb.append("<rect class=\"${if (v >= 0) "s-pos" else "s-neg"}\" x=\"${f(x)}\" y=\"${f(y)}\" width=\"${f(slot * 0.7)}\" height=\"${f(max(h, 0.0))}\"><title>${esc(labels[i])}: ${num(v)} $unit</title></rect>")
            if (i % labelEvery == 0) sb.append(label(LEFT + i * slot + slot / 2, H - 8, labels[i]))
        }
        return sb.append("</svg>").toString()
    }

    /** Two series side by side per category (baseline vs variant). */
    fun pairedBars(title: String, base: List<Double>, variant: List<Double>, labels: List<String>, labelEvery: Int, unit: String): String {
        val n = labels.size
        val maxV = (base + variant).maxOrNull()?.takeIf { it > 0 } ?: 1.0
        val plotH = H - TOP - BOTTOM
        val floor = TOP + plotH
        val slot = (W - LEFT - RIGHT) / max(n, 1)
        val bw = slot * 0.38
        val sb = StringBuilder(open(title))
        sb.append("<line class=\"s-axis\" x1=\"${f(LEFT)}\" x2=\"${f(W - RIGHT)}\" y1=\"${f(floor)}\" y2=\"${f(floor)}\"/>")
        sb.append(label(LEFT - 4, TOP + 8, num(maxV) + " " + unit, "end"))
        sb.append(label(LEFT - 4, floor, "0", "end"))
        for (i in 0 until n) {
            val x0 = LEFT + i * slot + slot * 0.1
            for ((k, v) in listOf(base[i], variant[i]).withIndex()) {
                val h = max(v, 0.0) / maxV * plotH
                sb.append("<rect class=\"${if (k == 0) "s-base" else "s-var"}\" x=\"${f(x0 + k * bw)}\" y=\"${f(floor - h)}\" width=\"${f(bw)}\" height=\"${f(h)}\">")
                sb.append("<title>${esc(labels[i])} ${if (k == 0) "baseline" else "variant"}: ${num(v)} $unit</title></rect>")
            }
            if (i % labelEvery == 0) sb.append(label(LEFT + i * slot + slot / 2, H - 8, labels[i]))
        }
        return sb.append("</svg>").toString()
    }

    fun num(v: Double): String = when {
        abs(v) >= 100 -> String.format(Locale.ROOT, "%.0f", v)
        abs(v) >= 10  -> String.format(Locale.ROOT, "%.1f", v)
        else          -> String.format(Locale.ROOT, "%.2f", v)
    }
}
