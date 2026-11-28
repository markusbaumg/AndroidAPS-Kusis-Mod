package app.aaps.wear.kusi

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.LocalTextStyle
import androidx.wear.compose.material3.Text
import kotlin.math.floor

/**
 * KUSI: language / clipping (r8 review). The header of the Loop Status screen names the running mode in capitals at the
 * top of the screen, where the round edge is narrowest. Short names fit ("CLOSED LOOP"). The phone's German for LGS,
 * "UNTERBRECHUNG BEI NIEDRIGEM BZ (LGS)", wrapped as "UNTERBRECHUNG BEI" / "NIEDRIGEM BZ (LGS)" and the round edge cut
 * the first line on both sides, with the screen at rest.
 *
 * [KusiRoundHeaderText] is the stock header Text with one addition: before it is drawn, the text is laid out where it
 * rests ([top] and [side] from the screen's edges, the Loop Status column and card padding) and every line is checked
 * against the circle. A name that fits keeps the stock size and width. One that does not is first wrapped narrower
 * (inside the circle at its first line), then one sp smaller at a time, down to [MIN_HEADER_SP], never breaking a
 * word. Display only; square screens: stock.
 */
@Composable
fun KusiRoundHeaderText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    textAlign: TextAlign,
    modifier: Modifier,
    top: Dp = LOOP_STATUS_HEADER_TOP,
    side: Dp = LOOP_STATUS_HEADER_SIDE,
) {
    val conf = LocalConfiguration.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current
    val fit = remember(text, fontSize, fontWeight, top, side, conf.isScreenRound, conf.screenWidthDp, conf.screenHeightDp, density, style) {
        if (!conf.isScreenRound) KusiHeaderFit(fontSize, 0.dp)
        else kusiFitRoundHeader(
            measurer, text, style.merge(TextStyle(fontWeight = fontWeight, textAlign = textAlign)), fontSize, density,
            conf.screenWidthDp.dp, conf.screenHeightDp.dp, top, side
        )
    }
    Text(
        text = text,
        color = color,
        fontSize = fit.fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign,
        modifier = modifier.padding(horizontal = fit.inset),
    )
}

/** Font size and extra side inset of a header that fits the round screen. */
data class KusiHeaderFit(val fontSize: TextUnit, val inset: Dp)

/** Loop Status: column padding 10 dp + card padding 10 dp. */
internal val LOOP_STATUS_HEADER_TOP = 20.dp
internal val LOOP_STATUS_HEADER_SIDE = 20.dp
internal const val MIN_HEADER_SP = 12f
private val HEADER_AIR = 3.dp

/**
 * The largest size from [fontSize] down to [MIN_HEADER_SP] at which [text] in [style], centred in a box [side] from
 * both screen edges with its first line [top] below the screen's top edge, lies inside the round screen line by line
 * with [HEADER_AIR] to spare, and no word is broken. At each size the full width is tried, then a width narrowed to
 * the circle at the first line. If nothing fits, the smallest size, narrowed.
 */
internal fun kusiFitRoundHeader(
    measurer: TextMeasurer, text: String, style: TextStyle, fontSize: TextUnit, density: Density,
    screenWidth: Dp, screenHeight: Dp, top: Dp, side: Dp,
): KusiHeaderFit = with(density) {
    val w = screenWidth.toPx()
    val h = screenHeight.toPx()
    val topPx = top.toPx()
    val sidePx = side.toPx()
    val air = HEADER_AIR.toPx()
    val box = w - 2 * sidePx

    fun layout(sp: Float, width: Int) = measurer.measure(text, style.copy(fontSize = sp.sp), constraints = Constraints(maxWidth = width.coerceAtLeast(1)))
    fun fits(r: TextLayoutResult, left: Float): Boolean =
        !breaksAWord(r, text) && (0 until r.lineCount).all { i ->
            roundCutPx(left + r.getLineLeft(i), topPx + r.getLineTop(i), r.getLineRight(i) - r.getLineLeft(i), r.getLineBottom(i) - r.getLineTop(i), w, h, air) <= 0f
        }

    var sp = if (fontSize.isSp) fontSize.value else MIN_HEADER_SP
    var last = KusiHeaderFit(MIN_HEADER_SP.sp, 0.dp)
    while (sp >= MIN_HEADER_SP) {
        val full = layout(sp, floor(box).toInt())
        if (fits(full, sidePx)) return KusiHeaderFit(sp.sp, 0.dp)
        // narrower: what the circle leaves of the box at the first line
        val cut = roundCutPx(sidePx, topPx, box, full.getLineBottom(0), w, h, air)
        val narrow = layout(sp, floor(box - 2 * cut).toInt())
        last = KusiHeaderFit(sp.sp, cut.toDp())
        if (fits(narrow, sidePx + cut)) return last
        sp -= 1f
    }
    return last
}

/** True when a line ends inside a word (the text was too wide for one word). */
internal fun breaksAWord(r: TextLayoutResult, text: String): Boolean =
    (0 until r.lineCount - 1).any { i ->
        val end = r.getLineEnd(i)
        end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
    }
