package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.Facts
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The bottom row (distinct designs, 29 Nov 2026, owner: "aaps full and more are the add ons"), at the old dock's place
 * ([ThumbMetrics.DOCK_HEIGHT], 48 dp: the targets fill it, the drawn 32 dp pills 12 dp under Insulin and Target and 4 dp
 * over the screen's edge): **Full AAPS** on the left and **More** on the right, the add-on pair, and between them
 * the quiet "n notes" chip and the stock pump-activity button ([pumpActivity]), 8 dp apart.
 *
 * - The pair looks the same: the same pill (32 dp drawn, 48 dp touched, radius 16), the same material (the design's
 *   [chips] slot), label 13 sp in text2, a 16 dp icon in text2 (Full AAPS a grid, More a chevron up). Clearly secondary
 *   to Insulin and Target (36 against 56 dp, 13 sp text2 against 15 sp text).
 * - Full AAPS stays one tap from the home screen in every state (§7), on the left gutter.
 * - N3: an IMPORTANT or URGENT note gives the notes chip an amber outline, amber text and a leading "!" (a shape, not
 *   colour alone); plain notes have the chips' outline and text2.
 * - Fit, measured, never cut ([BottomRowFit]): both chips as wide as the wider one (at least 104 dp); then their natural
 *   widths; then Full AAPS says "AAPS"; then both drop their icons together; then the notes text goes to 11 sp. Full
 *   AAPS, More and the notes chip never leave the row.
 * - The labels are measured with the very style they are drawn with ([chipLabelStyle]: the app theme's text style with
 *   the chip's size and weight) and the phone's own font (build 1608: the bare style left out the theme's 0,5 sp
 *   tracking, so "Full AAPS" was cut on the S24; [CalmWideFontTest]).
 */
@Composable
internal fun BottomRow(
    notesCount: Int,
    notesImportant: Boolean,
    onNotes: () -> Unit,
    pumpActivity: @Composable () -> Unit,
    onFullAaps: () -> Unit,
    modifier: Modifier = Modifier,
    onMore: (() -> Unit)? = null,
    chips: ControlStyle = CalmStyles.FAMILY.chips
) {
    val fullLong = stringResource(R.string.kusi_calm_full_aaps_short)
    val fullShort = stringResource(R.string.kusi_calm_aaps_short)
    val fullA11y = stringResource(R.string.kusi_calm_full_aaps)
    val moreText = stringResource(R.string.kusi_calm_more)
    val moreA11y = stringResource(R.string.kusi_calm_a11y_more)
    val notesText = if (notesCount > 0) pluralStringResource(R.plurals.kusi_calm_notes, notesCount, notesCount) else null
    val tm = rememberTextMeasurer()
    // what the chips draw with: measured and drawn from the same style objects
    val pairStyle = chipLabelStyle(CalmType.BODY, chips.labelWeight)
    val notesStyle = chipLabelStyle(CalmType.BODY, FontWeight.Medium)
    val notesSmallStyle = chipLabelStyle(BottomRowFit.NOTES_SMALL, FontWeight.Medium)
    SubcomposeLayout(modifier.fillMaxWidth().height(ThumbMetrics.DOCK_HEIGHT)) { constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val gap = CalmSize.PAIR_GAP.roundToPx()
        // the stock button first: it is there only while the pump is busy, its width is its own
        val pumpP = subcompose(BottomSlot.PUMP, pumpActivity).map { it.measure(Constraints(maxWidth = w, maxHeight = h)) }
        // +2 px: a measured width rounds, a laid-out text must never come out one pixel short
        fun label(text: String, style: TextStyle) = tm.measure(text, style, maxLines = 1, softWrap = false).size.width + 2
        val measured = BottomRowFit.Measured(
            fullLong = label(fullLong, pairStyle),
            fullShort = label(fullShort, pairStyle),
            more = if (onMore != null) label(moreText, pairStyle) else null,
            pads = (CalmSize.PAIR_PAD_START + CalmSize.PAIR_PAD_END).roundToPx(),
            icon = (CalmSize.PAIR_ICON + CalmSize.PAIR_ICON_GAP).roundToPx(),
            minPair = CalmSize.PAIR_MIN_WIDTH.roundToPx(),
            notes = notesText?.let { label(it, notesStyle) },
            notesSmall = notesText?.let { label(it, notesSmallStyle) },
            notesPads = (CalmSize.NOTES_PAD * 2).roundToPx() + if (notesImportant) (CalmSize.NOTES_GLYPH + CalmSize.NOTES_GLYPH_GAP).roundToPx() else 0,
            pump = pumpP.maxOfOrNull { it.width } ?: 0,
            gap = gap
        )
        val level = BottomRowFit.level(w) { measured.widths(it).total(gap) }
        val m = measured.widths(level)
        val icons = level < BottomRowFit.NO_ICONS
        // the pair's 48 dp targets
        val target = min(h, ThumbMetrics.DOCK_TARGET.roundToPx())
        val fullP = subcompose(BottomSlot.FULL) {
            PairChip(
                icon = Icons.Outlined.GridView.takeIf { icons }, label = if (level >= BottomRowFit.SHORT_FULL) fullShort else fullLong, a11y = fullA11y,
                tag = CalmTags.FULL_AAPS_PILL, style = chips, labelStyle = pairStyle, onClick = onFullAaps
            )
        }.map { it.measure(Constraints.fixed(m.full, target)) }
        val moreP = if (onMore == null) emptyList() else subcompose(BottomSlot.MORE) {
            PairChip(icon = Icons.Filled.KeyboardArrowUp.takeIf { icons }, label = moreText, a11y = moreA11y, tag = CalmTags.MORE, style = chips, labelStyle = pairStyle, onClick = onMore)
        }.map { it.measure(Constraints.fixed(m.more, target)) }
        // the centre group gets the room between the pair; at the last level the notes text shrinks before it is cut
        val pumpW = measured.pump
        val notesRoom = (w - m.full - m.more - 2 * gap - (if (pumpW > 0) pumpW + gap else 0)).coerceAtLeast(0)
        val notesP = if (notesText == null) emptyList() else subcompose(BottomSlot.NOTES) {
            NotesChip(notesText, notesImportant, small = level >= BottomRowFit.SMALL_NOTES, style = chips, onClick = onNotes)
        }.map { it.measure(Constraints(maxWidth = notesRoom, maxHeight = h)) }
        val centreLine = ThumbMetrics.DOCK_CHIP_CENTRE.toPx()
        layout(w, h) {
            // the targets at the row's bottom, every one whole inside the row; their chips draw DOCK_DROP under their
            // centre, so the drawn pills sit DOCK_CHIP_TOP under Insulin and Target (review 1609)
            fun Placeable.bottomY() = (h - height).coerceAtLeast(0)
            // the stock pump activity draws itself centred in its box: centred on the pills' line
            fun Placeable.onLineY() = (centreLine - height / 2f).roundToInt().coerceIn(0, (h - height).coerceAtLeast(0))
            fullP.forEach { it.place(0, it.bottomY()) }
            moreP.forEach { it.place(w - it.width, it.bottomY()) }
            // centred between the pair's inner edges, the notes chip first, then the pump activity
            val notesW = notesP.maxOfOrNull { it.width } ?: 0
            val centreW = notesW + pumpW + if (notesW > 0 && pumpW > 0) gap else 0
            val left = m.full + gap
            val right = w - m.more - gap
            var x = (left + ((right - left) - centreW) / 2).coerceAtLeast(left)
            notesP.forEach { it.place(x, it.bottomY()) }
            if (notesW > 0) x += notesW + gap
            pumpP.forEach { it.place(x, it.onLineY()) }
        }
    }
}

private enum class BottomSlot { PUMP, FULL, MORE, NOTES }

/**
 * The bottom row's fit (pure, unit-tested): the first level whose widths fit, in this order. [EQUAL]: both chips as
 * wide as the wider one, at least [Measured.minPair]; [NATURAL]: each its own width; [SHORT_FULL]: Full AAPS says
 * "AAPS"; [NO_ICONS]: both chips without their icons, together; [SMALL_NOTES]: the notes text at 11 sp. Nothing leaves
 * the row and nothing is cut.
 */
internal object BottomRowFit {

    const val EQUAL = 0
    const val NATURAL = 1
    const val SHORT_FULL = 2
    const val NO_ICONS = 3
    const val SMALL_NOTES = 4

    /** The notes text at the last level */
    val NOTES_SMALL: TextUnit = 11.sp

    /** The first level whose total width ([width]) fits [maxWidth]; [SMALL_NOTES] when none does */
    fun level(maxWidth: Int, width: (Int) -> Int): Int = (EQUAL until SMALL_NOTES).firstOrNull { width(it) <= maxWidth } ?: SMALL_NOTES

    /**
     * What the row measures, px: the labels ([fullLong], [fullShort], [more] null = no More), the chip's paddings
     * ([pads]) and its icon with its gap ([icon]), the pair's smallest width ([minPair]), the notes text at 13 and 11 sp
     * (null = no notes) with its paddings and glyph ([notesPads]), the pump-activity button ([pump], 0 = not shown), the
     * gap between the groups ([gap])
     */
    data class Measured(
        val fullLong: Int, val fullShort: Int, val more: Int?, val pads: Int, val icon: Int, val minPair: Int,
        val notes: Int?, val notesSmall: Int?, val notesPads: Int, val pump: Int, val gap: Int
    ) {

        fun widths(level: Int): Widths {
            val icon = if (level < NO_ICONS) icon else 0
            val full = pads + icon + if (level >= SHORT_FULL) fullShort else fullLong
            val more = more?.let { pads + icon + it } ?: 0
            val pair = if (level == EQUAL) maxOf(full, more, minPair) else 0
            val notesW = (if (level >= SMALL_NOTES) notesSmall else notes)?.let { notesPads + it } ?: 0
            val centre = notesW + pump + if (notesW > 0 && pump > 0) gap else 0
            return Widths(full = maxOf(full, pair), more = if (this.more == null) 0 else maxOf(more, pair), centre = centre)
        }
    }

    /** The widths at a level, px: the two chips and the centre group (notes chip, pump activity and the gap between) */
    data class Widths(val full: Int, val more: Int, val centre: Int) {

        /** The row's width with [gap] between the groups */
        fun total(gap: Int): Int = full + more + if (centre > 0) centre + 2 * gap else gap
    }
}

/**
 * A chip label's text style: the theme's text style (on the phone the app's Material type with its tracking, the
 * phone's font) with [size] and [weight]. The bottom row measures and draws its labels with it, so a wider font or
 * tracking widens the chip instead of cutting its label ([BottomRow]).
 */
@Composable
internal fun chipLabelStyle(size: TextUnit, weight: FontWeight): TextStyle =
    LocalTextStyle.current.merge(TextStyle(fontSize = size, fontWeight = weight))

/**
 * One chip of the add-on pair: the design's material ([style]), 32 dp drawn in its 48 dp target, the icon (null = the
 * fit dropped it) and the label centred, drawn with [labelStyle] (the style the row measured it with); TalkBack reads
 * [a11y] as a button
 */
@Composable
private fun PairChip(icon: ImageVector?, label: String, a11y: String, tag: String, style: ControlStyle, labelStyle: TextStyle, onClick: () -> Unit) {
    val c = LocalCalmColors.current
    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(style.radius))
            .clickable(onClick = onClick)
            .testTag(tag)
            .clearAndSetSemantics { role = Role.Button; contentDescription = a11y },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .offset(y = ThumbMetrics.DOCK_DROP)
                .height(CalmSize.PAIR_CHIP)
                .calmControl(style, c, fallbackEdge = c.hair2)
                .padding(start = CalmSize.PAIR_PAD_START, end = CalmSize.PAIR_PAD_END),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = c.text2, modifier = Modifier.size(CalmSize.PAIR_ICON))
                Spacer(Modifier.width(CalmSize.PAIR_ICON_GAP))
            }
            Text(label, color = c.text2, style = labelStyle, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * The "n notes" chip: 32 dp drawn in a 48 dp target. Plain notes: the chips' outline ([style], edge only) and text2.
 * N3: IMPORTANT or URGENT notes: an amber 1 dp outline, amber text and a leading "!" glyph (a shape, not colour alone).
 * [small]: the fit's last level, 11 sp.
 */
@Composable
private fun NotesChip(text: String, important: Boolean, small: Boolean, style: ControlStyle, onClick: () -> Unit) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(CalmSize.CHIP_RADIUS)
    Box(
        Modifier
            .heightIn(min = CalmSize.TOUCH)
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .testTag(CalmTags.NOTES_CHIP),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .offset(y = ThumbMetrics.DOCK_DROP)
                .heightIn(min = CalmSize.TEXT_BUTTON)
                .then(
                    if (important) Modifier.border(1.dp, c.amber, shape)
                    else Modifier.calmControl(style.copy(radius = CalmSize.CHIP_RADIUS), c, fill = false, fallbackEdge = c.hair2)
                )
                .padding(horizontal = CalmSize.NOTES_PAD),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (important) {
                Icon(Icons.Filled.PriorityHigh, contentDescription = null, tint = c.amber, modifier = Modifier.size(CalmSize.NOTES_GLYPH).testTag(CalmTags.NOTES_GLYPH))
                Spacer(Modifier.width(CalmSize.NOTES_GLYPH_GAP))
            }
            val size = if (small) BottomRowFit.NOTES_SMALL else CalmType.BODY
            FitText(text, if (important) c.amber else c.text2, size, fontWeight = FontWeight.Medium)
        }
    }
}
