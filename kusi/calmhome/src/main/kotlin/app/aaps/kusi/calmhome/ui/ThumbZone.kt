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
 * Facts above the thumb zone (§4.1, §7): Active insulin (and carbs from 5 g) with the last bolus on the left, the
 * target on the right. Read-only.
 *
 * Ship round: a "›" after every tappable fact (Loop adoption 8); for 15 min after a carbs entry "Carbs 45 g · 3 min
 * ago" under the last bolus (adoption 6); a modified profile on its own purple line under the target (C06, AAPS's
 * profile name verbatim, wrapped, never cut).
 *
 * Redesign 29 Nov 2026 (SCALE_REVIEW §5.1, D mockups): labels 13 sp text2, values 20 sp / 600 with the unit at 13 sp,
 * the last bolus 13 sp; no "›" after the facts (they stay tappable, TalkBack names the action); the plain target in
 * text2, a running TT at 13 / 20 purple / 13.
 *
 * Distinct designs ([FactsStyle], [CalmStyle.facts]): the content, its order, the taps and TalkBack are the same in all
 * four; only the container and the type differ. PLAIN two columns (Family); COMPLICATIONS two centred watch
 * complications, the value first and its caption in caps under it (Halo); CARD the plain columns in a frosted card with
 * a divider (Glass); FOOT only the foot line (Orbit, whose values are discs on its ring: [FootLine]). A caption
 * wraps, it is never cut.
 *
 * @param onTarget a tap on the target fact: the same as the Target button (null = not tappable)
 */
@Composable
internal fun FactsRow(
    facts: Facts,
    now: Long,
    modifier: Modifier = Modifier,
    mmol: Boolean = true,
    onIobInfo: (() -> Unit)? = null,
    onTarget: (() -> Unit)? = null,
    style: FactsStyle = FactsStyle.PLAIN
) {
    // Orbit with satellites: the values are discs on the ring, the row keeps its foot line only
    if (style == FactsStyle.FOOT) {
        FootLine(facts, now, modifier, onIobInfo, onTarget)
        return
    }
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val container = when (style) {
        FactsStyle.PLAIN, FactsStyle.COMPLICATIONS, FactsStyle.FOOT -> Modifier
        // Glass: the frosted card with a divider between the columns
        FactsStyle.CARD                            -> Modifier
            .drawBehind {
                drawFrost(c, Frost.card(c), GlassCard.FACTS_RADIUS)
                val x = size.width / 2f
                val inset = GlassCard.FACTS_PAD_V.toPx()
                drawLine((if (c.dark) Color.White else c.text).copy(alpha = 0.12f), Offset(x, inset), Offset(x, size.height - inset), 1.dp.toPx())
            }
            .padding(horizontal = GlassCard.FACTS_PAD_H, vertical = GlassCard.FACTS_PAD_V)
    }
    // review fix: two equal columns with the buttons' gap, so "Target" starts where the Target button starts and the
    // last bolus never runs into a temp target's value (ThumbButtons uses the same split)
    val gap = if (style == FactsStyle.CARD) GlassCard.FACTS_PAD_H * 2 else CalmSize.BUTTON_GAP
    Row(modifier.fillMaxWidth().then(container), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(gap)) {
        // a tap on Active insulin: the stock IOB split (design §6 row 15)
        val iobInfo = stringResource(R.string.kusi_calm_a11y_iob_info)
        val unitU = stringResource(R.string.kusi_calm_unit_u)
        val unitG = stringResource(R.string.kusi_calm_unit_g)
        FactColumn(
            style = style,
            caption = stringResource(if (facts.cob != null) R.string.kusi_calm_active_insulin_carbs else R.string.kusi_calm_active_insulin),
            value = { unit ->
                buildAnnotatedString {
                    withStyle(SpanStyle(color = c.text)) { append(f.insulin(facts.iob)) }
                    // the units and the dot in the regular weight, the numbers in the value's
                    withStyle(SpanStyle(color = c.text2, fontSize = unit, fontWeight = FontWeight.Normal)) { append("\u00A0" + unitU) }
                    facts.cob?.let { cob ->
                        withStyle(SpanStyle(color = c.text3, fontSize = unit, fontWeight = FontWeight.Normal)) { append("  ·  ") }
                        withStyle(SpanStyle(color = c.text)) { append(f.grams(cob)) }
                        withStyle(SpanStyle(color = c.text2, fontSize = unit, fontWeight = FontWeight.Normal)) { append("\u00A0" + unitG) }
                    }
                }
            },
            // Family: only the insulin line shrinks to fit (13 sp at the least)
            valueFit = true,
            modifier = Modifier
                .weight(1f)
                .then(
                    // no rounded clip here: it would cut the corner glyphs ("Last bolus")
                    if (onIobInfo != null) Modifier.clickable(onClickLabel = iobInfo, onClick = onIobInfo).testTag(CalmTags.FACTS_IOB)
                    else Modifier
                )
        ) {
            val align = factAlign(style)
            when {
                facts.bolusRunningTotal != null -> FitText(
                    stringResource(if (facts.bolusStarting) R.string.kusi_calm_bolus_starting_fact else R.string.kusi_calm_bolus_running, f.insulin(facts.bolusRunningTotal)),
                    c.blue, CalmType.BODY, minSize = 10.sp, textAlign = align
                )
                // MF5: the sent bolus, unconfirmed, never the earlier one as if nothing had happened
                // two lines at most in the equal-width column (font 1,3); the amount, the dot and the next word stay together
                facts.bolusUnconfirmed != null  -> FitText(
                    stringResource(R.string.kusi_calm_last_bolus_unconfirmed, f.insulin(facts.bolusUnconfirmed)), c.blue, CalmType.BODY, minSize = 10.sp, maxLines = 2, textAlign = align
                )
                // two lines at most: in a narrow column (German, font 1,3) it wraps after "Last bolus"; the amount, the
                // dot and the age are held together, so a dot never ends a line
                facts.lastBolus != null         -> FitText(
                    stringResource(R.string.kusi_calm_last_bolus, f.bolus(facts.lastBolus.amount), agoText(facts.lastBolus.at, now)),
                    c.text2, CalmType.BODY, minSize = 10.sp, maxLines = 2, textAlign = align
                )
            }
            // Loop adoption 6: the stored carbs, so a second entry is not made by mistake
            facts.carbsTrace?.let { carbs ->
                FitText(
                    stringResource(R.string.kusi_calm_carbs_trace, f.grams(carbs.grams), agoText(carbs.at, now)),
                    c.text2, CalmType.BODY, minSize = 10.sp, modifier = Modifier.testTag(CalmTags.CARBS_TRACE), textAlign = align
                )
            }
        }
        val tt = facts.tt
        val targetClick = onTarget?.let { Modifier.clickable(onClick = it) } ?: Modifier
        // A running temp target: its reason and source, the value in purple, the end (design 07b)
        if (tt != null) FactColumn(
            style = style,
            caption = ttTitle(tt),
            // a TT's reason may take two lines; the labels one
            captionLines = 2,
            value = { _ -> buildAnnotatedString { withStyle(SpanStyle(color = c.purple)) { append(f.ttValue(tt, mmol)) } } },
            modifier = Modifier.weight(1f).then(targetClick).semantics(mergeDescendants = true) { }
        ) {
            FitText(ttEndText(tt, now, f), c.text2, CalmType.BODY, maxLines = 2, minSize = 10.sp, textAlign = factAlign(style))
            ProfileLine(facts.profileText, factAlign(style))
        }
        else if (facts.target.isNotEmpty() || facts.profileText != null) FactColumn(
            style = style,
            caption = if (facts.target.isNotEmpty()) stringResource(R.string.kusi_calm_target) else null,
            value = if (facts.target.isNotEmpty()) { _ ->
                buildAnnotatedString { withStyle(SpanStyle(color = if (facts.targetActive) c.purple else c.text2)) { append(f.stockNumbers(facts.target)) } }
            } else null,
            // Family: a running target's value is the smaller title size (it wraps to two lines)
            valueSmall = facts.targetActive,
            valueLines = 2,
            modifier = Modifier.weight(1f).then(targetClick)
        ) {
            ProfileLine(facts.profileText, factAlign(style))
        }
    }
}

/**
 * Orbit with satellites ([FactsStyle.FOOT], ORBIT-WATCH SPEC §6): the facts' values are discs on the ring ([OrbitRing]:
 * active insulin over Insulin, the target or TT over Target), so the row keeps: on the left, directly above Insulin,
 * **active insulin** ("IOB 1,25 U", the disc's caption; "–" until AAPS has a value; a tap: the IOB split, as the facts
 * row) and the last bolus (or a running, starting or unconfirmed bolus, and the carbs trace), exactly as the facts row
 * says it, on one line where both fit at full size ("IOB 1,25 U · Last bolus 1,0 U · 42 min"), else on two;
 * on the right, directly above Target, the running TT's source and its end (a tap: the same as the Target button) and a
 * modified profile. Without a TT and a profile the left takes the full width. 13 sp, shrinking before it is cut.
 *
 * Review 1609 (§7 "Active insulin and the last bolus directly above Insulin", the same order in every design): the IOB
 * disc sits at 7 o'clock, above a context row, so in a LOW the order was IOB disc, LOW row, last bolus, Insulin. The
 * foot line repeats active insulin, so it stands directly above Insulin in every state, as in Family.
 */
@Composable
private fun FootLine(facts: Facts, now: Long, modifier: Modifier, onIobInfo: (() -> Unit)?, onTarget: (() -> Unit)?) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val tt = facts.tt
    val right = tt != null || facts.profileText != null
    val iobInfo = stringResource(R.string.kusi_calm_a11y_iob_info)
    // the disc's own caption ("IOB"): the line stays short enough to share one line with the last bolus
    val iobCaption = stringResource(R.string.kusi_calm_disc_iob)
    val unitU = stringResource(R.string.kusi_calm_unit_u)
    Row(modifier.fillMaxWidth().testTag(CalmTags.FOOT_LINE), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(CalmSize.BUTTON_GAP)) {
        Column(
            Modifier
                .weight(1f)
                // a tap on active insulin: the stock IOB split, as the facts row's column (no rounded clip: it would cut glyphs)
                .then(if (onIobInfo != null) Modifier.clickable(onClickLabel = iobInfo, onClick = onIobInfo).testTag(CalmTags.FACTS_IOB) else Modifier)
        ) {
            // §7: active insulin directly above Insulin, then the bolus line; one line where both fit at full size (the
            // usual full-width foot line: no height taken from the middle), else two
            val iobText = buildAnnotatedString {
                withStyle(SpanStyle(color = c.text2)) { append(iobCaption + "\u00A0") }
                withStyle(SpanStyle(color = c.text, fontWeight = FontWeight.SemiBold)) { append(if (facts.iobKnown) f.insulin(facts.iob) else OrbitDiscs.UNKNOWN) }
                if (facts.iobKnown) withStyle(SpanStyle(color = c.text2)) { append("\u00A0" + unitU) }
            }
            val bolus: Triple<String, Color, Int>? = when {
                facts.bolusRunningTotal != null -> Triple(
                    stringResource(if (facts.bolusStarting) R.string.kusi_calm_bolus_starting_fact else R.string.kusi_calm_bolus_running, f.insulin(facts.bolusRunningTotal)),
                    c.blue, 1
                )
                facts.bolusUnconfirmed != null  -> Triple(stringResource(R.string.kusi_calm_last_bolus_unconfirmed, f.insulin(facts.bolusUnconfirmed)), c.blue, 2)
                facts.lastBolus != null         -> Triple(stringResource(R.string.kusi_calm_last_bolus, f.bolus(facts.lastBolus.amount), agoText(facts.lastBolus.at, now)), c.text2, 2)
                else                            -> null
            }
            val joined = bolus?.let { (text, color, _) ->
                buildAnnotatedString {
                    append(iobText)
                    withStyle(SpanStyle(color = c.text2)) { append("\u00A0· ") }
                    withStyle(SpanStyle(color = color)) { append(text) }
                }
            }
            val tm = rememberTextMeasurer()
            val style = LocalTextStyle.current.merge(TextStyle(fontSize = CalmType.BODY, lineHeight = (CalmType.BODY.value * 1.15f).sp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val oneLine = joined != null && constraints.hasBoundedWidth &&
                    tm.measure(joined, style, maxLines = 1, softWrap = false).size.width <= constraints.maxWidth
                if (oneLine) {
                    Text(
                        joined, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = CalmType.BODY, stepSize = 0.5.sp),
                        modifier = Modifier.testTag(CalmTags.FOOT_IOB)
                    )
                } else Column {
                    Text(
                        iobText, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = CalmType.BODY, stepSize = 0.5.sp),
                        modifier = Modifier.testTag(CalmTags.FOOT_IOB)
                    )
                    bolus?.let { (text, color, lines) -> FitText(text, color, CalmType.BODY, minSize = 10.sp, maxLines = lines) }
                }
            }
            facts.carbsTrace?.let { carbs ->
                FitText(
                    stringResource(R.string.kusi_calm_carbs_trace, f.grams(carbs.grams), agoText(carbs.at, now)),
                    c.text2, CalmType.BODY, minSize = 10.sp, modifier = Modifier.testTag(CalmTags.CARBS_TRACE)
                )
            }
        }
        if (right) Column(
            Modifier
                .weight(1f)
                .then(if (tt != null && onTarget != null) Modifier.clickable(onClick = onTarget) else Modifier)
                .semantics(mergeDescendants = true) { }
        ) {
            if (tt != null) {
                FitText(ttTitle(tt), c.text2, CalmType.BODY, minSize = 10.sp, maxLines = 2)
                FitText(ttEndText(tt, now, f), c.text2, CalmType.BODY, minSize = 10.sp, maxLines = 2)
            }
            ProfileLine(facts.profileText)
        }
    }
}

/** How a fact's lines align: centred in Halo's complications, else at the start */
private fun factAlign(style: FactsStyle): TextAlign? = if (style == FactsStyle.COMPLICATIONS) TextAlign.Center else null

/** The facts' type per container ([FactsStyle]) */
private object FactType {

    /** Halo: the complication's value 22 sp / 500, its unit 14 sp; the caption 11 sp / 500 in caps, +4 % */
    val COMPLICATION_VALUE = 22.sp
    val COMPLICATION_UNIT = 14.sp
    val CAPS_CAPTION = 11.sp
    val COMPLICATION_TRACKING = 0.04.em
}

/**
 * One fact's column in the design's container: [caption] (the label: "Active insulin", "Target", the TT's reason) and
 * [value] (its value, the unit at the size it is given), then [lines] (the last bolus, the TT's end, the profile).
 * [valueSmall]: Family's running target value at the title size.
 */
@Composable
private fun FactColumn(
    style: FactsStyle,
    caption: String?,
    value: ((TextUnit) -> AnnotatedString)?,
    modifier: Modifier,
    valueSmall: Boolean = false,
    /** the plain caption's lines (Family: a TT's reason 2, the labels 1, as before the slots) */
    captionLines: Int = 1,
    /** the plain value shrinks to fit its line ([valueLines] = 1), else it is drawn at the value size in [valueLines] */
    valueFit: Boolean = false,
    valueLines: Int = 1,
    lines: @Composable () -> Unit
) {
    val c = LocalCalmColors.current
    when (style) {
        // (FOOT draws its foot line instead of the columns: [FootLine])
        FactsStyle.PLAIN, FactsStyle.CARD, FactsStyle.FOOT -> Column(modifier) {
            caption?.let {
                // Glass's card is narrower: a TT's reason may take a third line and shrinks so a long scene name is never
                // cut or split
                if (style == FactsStyle.CARD) Text(
                    it, color = c.text2, maxLines = if (captionLines > 1) 3 else 1, overflow = TextOverflow.Ellipsis,
                    lineHeight = (CalmType.BODY.value * 1.15f).sp, autoSize = WholeWords(8.sp, CalmType.BODY)
                )
                // Family, as before the slots: the labels at FitText's own floor, a TT's reason down to 10 sp
                else if (captionLines > 1) FitText(it, c.text2, CalmType.BODY, maxLines = captionLines, minSize = 10.sp)
                else FitText(it, c.text2, CalmType.BODY)
            }
            value?.let { v ->
                // sizes relative to the line (em), so the whole line shrinks together at a large font size
                if (valueSmall) Text(v(CalmType.UNIT_OF_VALUE), fontSize = CalmType.TITLE, lineHeight = CalmType.TITLE_LINE, fontWeight = FontWeight.SemiBold, maxLines = 2)
                else if (valueFit) Text(
                    v(CalmType.UNIT_OF_VALUE), maxLines = 1, lineHeight = CalmType.VALUE_LINE, fontWeight = FontWeight.SemiBold,
                    autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = CalmType.VALUE, stepSize = 0.5.sp)
                )
                else Text(v(CalmType.UNIT_OF_VALUE), fontSize = CalmType.VALUE, lineHeight = CalmType.VALUE_LINE, fontWeight = FontWeight.SemiBold, maxLines = valueLines)
            }
            lines()
        }

        // Halo: the watch's complication: the value first, its caps caption under it, centred
        FactsStyle.COMPLICATIONS          -> Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            value?.let { v ->
                Text(
                    v(FactType.COMPLICATION_UNIT), maxLines = 2, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium, lineHeight = 26.sp,
                    autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = FactType.COMPLICATION_VALUE, stepSize = 0.5.sp)
                )
            }
            caption?.let { CapsText(it, c.text2, FactType.CAPS_CAPTION, FactType.COMPLICATION_TRACKING, TextAlign.Center) }
            lines()
        }
    }
}

/**
 * A caption in tracked caps (Halo's complications): drawn upper case, read by TalkBack as written ("Active
 * insulin", not spelled out); it wraps to three lines at word ends and shrinks (down to 8 sp) before a long word (a
 * scene's name) would be split or cut
 */
@Composable
internal fun CapsText(text: String, color: Color, size: TextUnit, tracking: TextUnit, align: TextAlign?, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), color = color, lineHeight = (size.value * 1.3f).sp, fontWeight = FontWeight.Medium, letterSpacing = tracking,
        textAlign = align, maxLines = 3, autoSize = WholeWords(8.sp, size), modifier = modifier.semantics { contentDescription = text }
    )
}

/**
 * The largest size from [max] down to [min] (in [step]s) at which the text neither overflows nor breaks a line inside a
 * word; [min] when none does
 */
internal data class WholeWords(val min: TextUnit, val max: TextUnit, val step: TextUnit = 0.5.sp) : TextAutoSize {

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var size = max.value
        while (size > min.value) {
            val r = performLayout(constraints, text, size.sp)
            if (!r.hasVisualOverflow && breaksAtWords(r, text.text)) return size.sp
            size -= step.value
        }
        return min
    }

    companion object {

        /** Every line but the last ends at a space or after a separator ("·", "-", "/"), never inside a word */
        fun breaksAtWords(r: TextLayoutResult, t: String): Boolean = (0 until r.lineCount - 1).all { l ->
            val end = r.getLineEnd(l)
            end <= 0 || end >= t.length || t[end - 1].isWhitespace() || t[end].isWhitespace() || t[end - 1] in "·-/–"
        }
    }
}

/** C06: "Profile Default (130%) · 1 h 20 min", purple, 13 sp, wraps to two lines, never cut; no source */
@Composable
private fun ProfileLine(text: String?, align: TextAlign? = null) {
    if (text == null) return
    val c = LocalCalmColors.current
    // ship round: shrinks before it is cut (the 776 dp render at font 1,3 needed a third line at 14 sp)
    FitText(
        stringResource(R.string.kusi_calm_profile_line, LocalCalmFormat.current.keepUnits(text)), c.purple, CalmType.BODY, minSize = 10.sp, maxLines = 2,
        modifier = Modifier.testTag(CalmTags.PROFILE_LINE), textAlign = align
    )
}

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
