package app.aaps.wear.kusi

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * KUSI: clipping (r8 review). The calculation card of the wizard confirm page and the cards of Loop Status are
 * scrolling lists of rows that span the screen ("● BZ   +0,40 U", "Letzte Abgabe   02:09"). On a round screen the
 * circle cut both ends of a row near the top or the bottom of the screen: the "I" of "IC: 13,0" with the wizard's
 * card just opened, "·OB … +0,4" for "IOB +0,40 U" further down.
 *
 * This modifier moves a row's content in from both sides by what the circle cuts off at the row's current height (plus
 * [ROUND_ROW_AIR]), so label and value stay on the screen wherever the row rests or scrolls. The row keeps its place,
 * width and height, its text its size. The inset is capped so the content still fits on one line with [ROUND_ROW_GAP]
 * between label and value: no new line break, so no row gets taller and nothing below it moves. Only a row so close to the top or bottom edge that even the cap is
 * not enough (the outermost ~25 dp) is still cut, as any list on a round watch. Display only; square screens: no change.
 */
fun kusiRoundRowInset(): Modifier = Modifier.composed {
    if (!LocalConfiguration.current.isScreenRound) return@composed Modifier
    val air = with(LocalDensity.current) { ROUND_ROW_AIR.toPx() }
    val gap = with(LocalDensity.current) { ROUND_ROW_GAP.roundToPx() }
    var cut by remember { mutableIntStateOf(0) }
    Modifier
        .onGloballyPositioned { c ->
            // c is the row as laid out below (full width, unchanged by the inset), in window = screen coordinates
            val screen = c.findRootCoordinates().size
            val p = c.positionInRoot()
            val px = ceil(roundCutPx(p.x, p.y, c.size.width.toFloat(), c.size.height.toFloat(), screen.width.toFloat(), screen.height.toFloat(), air)).toInt()
            if (px != cut) cut = px
        }
        .layout { measurable, constraints ->
            if (!constraints.hasBoundedWidth) {
                val p = measurable.measure(constraints)
                return@layout layout(p.width, p.height) { p.place(0, 0) }
            }
            val width = constraints.maxWidth
            // one line, plus a gap so a row's label and value never touch ("KH (30 g)+2,31 U")
            val oneLine = measurable.maxIntrinsicWidth(constraints.maxHeight) + gap
            val inset = roundRowInset(cut, width, oneLine)
            val placeable = measurable.measure(constraints.copy(minWidth = min(constraints.minWidth, width - 2 * inset), maxWidth = width - 2 * inset))
            layout(width, placeable.height) { placeable.place(inset, 0) }
        }
}

/** Air between the row's text and the edge of the screen. */
internal val ROUND_ROW_AIR = 3.dp

/** Least space kept between a row's label and its value when the inset reaches its cap. */
internal val ROUND_ROW_GAP = 8.dp

/**
 * Px the round screen (circle of the smaller side, centred) cuts off a row at [left], [top] of size [width] x [height],
 * plus [air], on the side where it cuts more; 0 when the row is inside with [air] to spare. The row's top or bottom
 * edge, whichever is farther from the centre, is where the circle is narrowest.
 */
internal fun roundCutPx(left: Float, top: Float, width: Float, height: Float, screenWidth: Float, screenHeight: Float, air: Float): Float {
    val r = min(screenWidth, screenHeight) / 2f
    val cx = screenWidth / 2f
    val cy = screenHeight / 2f
    val dy = max(abs(top - cy), abs(top + height - cy))
    val half = if (dy >= r) 0f else sqrt(r * r - dy * dy)
    val leftCut = (cx - half + air) - left
    val rightCut = (left + width) - (cx + half - air)
    return max(0f, max(leftCut, rightCut))
}

/** The inset each side: [cut], but never so much that content [oneLine] px wide no longer fits in [width] on one line. */
internal fun roundRowInset(cut: Int, width: Int, oneLine: Int): Int = min(max(cut, 0), max((width - oneLine) / 2, 0))
