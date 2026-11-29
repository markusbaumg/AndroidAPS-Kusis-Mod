package app.aaps.kusi.calmhome.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * The Glass face's material at phone strength (redesign, D/SPEC R2.1 and §11): a vertical fill [top] → [bottom], a 1 dp
 * [edge], and a 1 dp top [highlight] inset by the corner radius that fades out at both ends ("light on a curved glass
 * edge"). No blur (`RenderEffect`): on a black field a blur shows nothing, so the no-blur form is the design.
 */
@Immutable
data class CalmGlass(val top: Color, val bottom: Color, val edge: Color, val highlight: Color)

/**
 * Glass behind the content (the capsule, Insulin, Target, the Full AAPS and notes chips, the range chip). [fill] false =
 * edge and highlight only (an outline chip, a locked button). [insetV] draws it shorter than the touch target (the 44 dp
 * capsule in its 48 dp row). Without glass in the palette (light), [fallbackFill] and [fallbackEdge] are drawn instead.
 */
fun Modifier.calmGlass(
    colors: CalmColors,
    radius: Dp,
    fill: Boolean = true,
    insetV: Dp = 0.dp,
    fallbackFill: Color? = null,
    fallbackEdge: Color? = null
): Modifier = drawBehind { drawCalmGlass(colors, radius, fill, insetV, fallbackFill, fallbackEdge) }

internal fun DrawScope.drawCalmGlass(colors: CalmColors, radius: Dp, fill: Boolean, insetV: Dp, fallbackFill: Color?, fallbackEdge: Color?) {
    val top = insetV.toPx().coerceIn(0f, size.height / 2f)
    val h = size.height - 2 * top
    val w = size.width
    if (h <= 0f || w <= 0f) return
    val r = min(radius.toPx(), min(h, w) / 2f)
    val hair = 1.dp.toPx()
    val g = colors.glass
    if (g == null) {
        fallbackFill?.let { drawRoundRect(it, Offset(0f, top), Size(w, h), CornerRadius(r)) }
        fallbackEdge?.let { drawRoundRect(it, Offset(hair / 2f, top + hair / 2f), Size(w - hair, h - hair), CornerRadius(r - hair / 2f), style = Stroke(hair)) }
        return
    }
    if (fill) drawRoundRect(Brush.verticalGradient(listOf(g.top, g.bottom), startY = top, endY = top + h), Offset(0f, top), Size(w, h), CornerRadius(r))
    drawRoundRect(g.edge, Offset(hair / 2f, top + hair / 2f), Size(w - hair, h - hair), CornerRadius((r - hair / 2f).coerceAtLeast(0f)), style = Stroke(hair))
    // the top highlight: inset by the radius, full from 30 % to 70 % of its length, fading out at both ends
    val x0 = r
    val x1 = w - r
    if (x1 - x0 > hair) {
        val clear = g.highlight.copy(alpha = 0f)
        drawLine(
            Brush.horizontalGradient(0f to clear, 0.3f to g.highlight, 0.7f to g.highlight, 1f to clear, startX = x0, endX = x1),
            Offset(x0, top + hair / 2f), Offset(x1, top + hair / 2f), hair
        )
    }
}
