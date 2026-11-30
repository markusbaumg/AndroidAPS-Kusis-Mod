package app.aaps.wear.kusi.confirm

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import app.aaps.kusi.confirmcore.KusiConfirmDetails
import app.aaps.kusi.confirmcore.KusiConfirmWarning
import app.aaps.wear.R

/**
 * KUSI: watch confirm screen. The confirm screen's extra sections under the master's lines (port of the 3.4.2.6 kusi
 * confirm design: warning chips, the "Effect" and "Timing" cards with the estimate's source). Display only: nothing
 * here can be tapped, and the confirm button works exactly as without it.
 */
object KusiConfirmColors {

    val Ok = Color(0xFF3DDC97)
    val Caution = Color(0xFFFFB547)
    val CautionTint = Color(0x24FFB547)
    val Danger = Color(0xFFFF5A6E)
    val DangerTint = Color(0x2BFF5A6E)
    val Muted = Color(0xFF8A93A8)
    val Card = Color(0xFF171B24)
    val Hairline = Color(0x1FFFFFFF)
    val Text = Color(0xFFF2F4F8)
    val TextDim = Color(0xFFC3C9D5)

    fun level(level: Int): Color = if (level >= KusiConfirmWarning.LEVEL_DANGER) Danger else Caution
    fun tint(level: Int): Color = if (level >= KusiConfirmWarning.LEVEL_DANGER) DangerTint else CautionTint
}

/** The top warning of the confirm page: its word and colour, or null without warnings. */
data class KusiConfirmTop(val word: String, val color: Color)

/**
 * KUSI: watch confirm screen. Space kept free under the content of the first page (the master's lines, or the
 * wizard's calculation) so the page dots never sit on a line: the page ends above the dots and scrolls instead. The
 * dots are 12 dp high with 4 dp under them; 22 dp leaves 6 dp air. The confirm page (page 1) keeps its full height:
 * its button and total are centred well above the dots. No dots on an error page, so no space there either.
 */
fun kusiPageDotsClearance(page: Int, isError: Boolean): Dp = if (page == 0 && !isError) PAGE_DOTS_CLEARANCE else 0.dp

internal val PAGE_DOTS_CLEARANCE = 22.dp

/**
 * KUSI: watch confirm screen. The lines page has the phone's curved title (in the AAPS app language, "Treatment" with
 * AAPS in English) at the top edge, drawn under the scrolling lines: scrolled, "Bolus: 0.50 U" ran over it. With a title the scrolling area starts below it
 * ([kusiCurvedTitleClearance]: the title's ink ends ~19 dp from the top, 3 dp air) and the lines lose their own
 * 16 dp top padding ([kusiLinesTopPadding]), so the first line moves only 6 dp down. Without a title: stock.
 */
fun kusiCurvedTitleClearance(hasCurvedTitle: Boolean): Dp = if (hasCurvedTitle) CURVED_TITLE_CLEARANCE else 0.dp

fun kusiLinesTopPadding(hasCurvedTitle: Boolean): Dp = if (hasCurvedTitle) 0.dp else LINES_TOP_PADDING

internal val CURVED_TITLE_CLEARANCE = 22.dp
private val LINES_TOP_PADDING = 16.dp

@Composable
fun kusiConfirmTop(d: KusiConfirmDetails?): KusiConfirmTop? {
    d ?: return null
    val context = LocalContext.current
    val text = remember(context) { KusiConfirmText(context) }
    return text.shownWarnings(d).firstOrNull()?.let { KusiConfirmTop(text.warningWord(it), KusiConfirmColors.level(it.level)) }
}

@Composable
fun KusiConfirmSections(d: KusiConfirmDetails, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val text = remember(context) { KusiConfirmText(context) }
    val shown = text.shownWarnings(d)
    val carbsLines = listOfNotNull(text.carbsTiming(d)) + (text.eCarbsLines(d)?.let { (line, timing) -> listOfNotNull(line, timing) } ?: emptyList())
    val effect = text.effectRows(d)
    val timing = text.timingRows(d)
    if (shown.isEmpty() && carbsLines.isEmpty() && effect.isEmpty() && timing.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        carbsLines.forEach { Text(it, color = KusiConfirmColors.TextDim, fontSize = 13.sp, textAlign = TextAlign.Center) }
        text.warningsHeader(shown)?.let {
            Text(it, color = KusiConfirmColors.level(shown.maxOf { w -> w.level }), fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        }
        shown.forEach { WarningChip(text.warningWord(it), text.warningDetail(d, it), it.level) }
        if (effect.isNotEmpty()) Card(stringResource(R.string.kusi_confirm_section_effect), effect, text.sourceLine(d))
        if (timing.isNotEmpty()) Card(stringResource(R.string.kusi_confirm_section_timing), timing, null)
    }
}

@Composable
private fun WarningChip(word: String, detail: String?, level: Int) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(KusiConfirmColors.tint(level), shape)
            .border(1.dp, KusiConfirmColors.level(level), shape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(word, color = KusiConfirmColors.level(level), fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        detail?.let { Text(it, color = KusiConfirmColors.Text, fontSize = 14.sp, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun Card(header: String, rows: List<KusiConfirmText.Row>, source: String?) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(KusiConfirmColors.Card, shape)
            .border(1.dp, KusiConfirmColors.Hairline, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(header.uppercase(), color = KusiConfirmColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        rows.forEach { r ->
            Spacer(Modifier.height(4.dp))
            Text(r.label, color = KusiConfirmColors.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
            Text(
                r.value,
                color = if (r.quiet) KusiConfirmColors.TextDim else KusiConfirmColors.Text,
                fontSize = when (r.emphasis) {
                    KusiConfirmText.Emphasis.PRIMARY -> 17.sp
                    KusiConfirmText.Emphasis.QUIET   -> 13.sp
                    else                             -> 15.sp
                },
                fontWeight = if (r.emphasis == KusiConfirmText.Emphasis.PRIMARY) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            )
        }
        source?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, color = KusiConfirmColors.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}
