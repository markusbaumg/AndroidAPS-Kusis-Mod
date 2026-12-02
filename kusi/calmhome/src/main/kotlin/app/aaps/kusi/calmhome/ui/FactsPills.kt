package app.aaps.kusi.calmhome.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.Facts
import app.aaps.kusi.calmhome.model.FactsReveal
import app.aaps.kusi.calmhome.model.RunningTt

/**
 * The facts zone at rest (facts compact, owner 30 Nov 2026; FINAL_SPEC §2, Direction P "quiet pills"): two columns of
 * the buttons' split, each a quiet pill directly above its button, on the column's outer edge ([pillAlignment]: the
 * left pill on Insulin's left edge, the right one on Target's right edge). Left, above Insulin: active insulin
 * ("1,25 U active", "1,25 U · ◇ 38 g" from 5 g of active carbs; Orbit "IOB 1,25 U"). Right, above Target: a running TT in a violet pill
 * ("TT 7,8 · 1 h 12"), a modified profile ("Target 5,5 · modified"), or the quiet label "Target 5,5" (no chrome, its tap
 * is the Target button's). Orbit has no quiet label: its TARGET disc shows the target.
 *
 * A pill's tap lights it and opens its card ([FactsCardOverlay]): no dialog, no sheet, nothing in the layout moves. The
 * whole zone (12 dp above the pill, the pill, 8 dp under it) is each column's touch target; a tap only, cancelled once
 * the pointer moves more than the touch slop, so a swipe meant for a row never opens a card. Never ellipsized, never
 * wrapped ([PillFit]): the icon goes first, then the text shrinks in 0,5 sp steps to 11 sp, then the short form.
 * TalkBack: one node per pill with everything in its words, so no tap is needed (§7).
 */
internal object FactsZone {

    /** The pill to the middle (or to the context row, the Undo strip) above it */
    val GAP_ABOVE: Dp = 12.dp

    /** The pill to Insulin and Target */
    val GAP_BELOW: Dp = 8.dp

    /** The pill: the body line + 2 × this */
    val PILL_PAD_V: Dp = 5.dp
    val PILL_PAD_H: Dp = 12.dp

    /**
     * The ends' padding before the short form (a step between 2 and 3 of the fit): a range TT or "Target 5,5 · modified"
     * at font 1,3 in a wide system font keep their whole words with 6 dp at the pill's ends
     */
    val PILL_PAD_H_TIGHT: Dp = 6.dp

    /** The pill's icon at font 1,0 (it grows with the font: 18 dp at 1,3) and its gap to the text */
    val ICON: Dp = 14.dp
    val ICON_GAP: Dp = 6.dp

    /** The text's size, its floor and the fit's step, sp */
    const val TEXT_SP = 13f
    const val MIN_SP = 11f
    const val STEP_SP = 0.5f

    /** The pill's height: the body line (it grows with the font) + 2 × [PILL_PAD_V] (28 dp at 1,0, 33,4 at 1,3) */
    fun pillHeight(d: Density): Dp = with(d) { CalmType.BODY_LINE.toDp() } + PILL_PAD_V * 2

    /** The zone: [GAP_ABOVE] + the pill + [GAP_BELOW] (48 dp at 1,0, 53,4 at 1,3) */
    fun height(d: Density): Dp = GAP_ABOVE + pillHeight(d) + GAP_BELOW

    /** The icon at this density's font scale */
    fun icon(d: Density): Dp = ICON * d.fontScale.coerceIn(1f, 1.3f)
}

/**
 * The fit rule of a pill (§2.3, pure): with the icon at [FactsZone.TEXT_SP]; without it; smaller in [FactsZone.STEP_SP]
 * steps down to [FactsZone.MIN_SP]; then the short form the same way. [widthAt] gives the text's width (short form or
 * not, at a size in sp), [avail] the room for icon and text, [icon] the icon with its gap (null = none).
 */
internal object PillFit {

    @Immutable
    data class Result(val icon: Boolean, val sizeSp: Float, val short: Boolean)

    fun fit(avail: Float, icon: Float?, widthAt: (short: Boolean, sp: Float) -> Float): Result {
        val max = FactsZone.TEXT_SP
        if (icon != null && icon + widthAt(false, max) <= avail) return Result(true, max, false)
        for (short in listOf(false, true)) {
            var s = max
            while (s >= FactsZone.MIN_SP - 0.001f) {
                if (widthAt(short, s) <= avail) return Result(false, s, short)
                s -= FactsZone.STEP_SP
            }
        }
        return Result(false, FactsZone.MIN_SP, true)
    }
}

/** The fit step a pill took (tests read it: no pill may need the short form at 384 dp) */
internal val FactsPillFitKey = androidx.compose.ui.semantics.SemanticsPropertyKey<PillFit.Result>("FactsPillFit")
internal var androidx.compose.ui.semantics.SemanticsPropertyReceiver.factsPillFit by FactsPillFitKey

/** What a pill says: the full and the short form, its icon, its TalkBack words */
@Immutable
internal data class PillContent(
    val kind: FactsReveal,
    val full: AnnotatedString,
    val short: AnnotatedString,
    val icon: PillIcon?,
    val a11y: String,
    /** a pill with chrome (IOB, TT, modified profile) opens a card; the quiet label does the Target action */
    val chrome: Boolean,
    val accent: PillAccent
)

internal enum class PillIcon { DROP, BALL, TT, TT_BALL }

internal enum class PillAccent { IOB, VIOLET, NONE }

/** The two accents of the facts: the IOB blue (rgb 120 188 255) and the TT violet (the palette's purple) */
internal fun pillAccent(a: PillAccent, c: CalmColors): Color = when (a) {
    PillAccent.IOB    -> if (c.dark) Color(0xFF78BCFF) else c.blue
    PillAccent.VIOLET -> c.purple
    PillAccent.NONE   -> c.text2
}

/** A format argument ("%1$s", "%2$d"): compiled once (review 1610 F3, it ran on every recomposition) */
private val FORMAT_ARG = Regex("%(\\d)\\$(?:0?\\d*)?[sd]")

/**
 * "%1$s U active" with its values in the value weight and the text colour, the words in text2 ([template] as the string
 * resource gives it, unformatted). [argStyles]: a style per argument instead (null = the value style); [leadWithFirst]:
 * the words before the first argument take its style ("TT 7,8" in one colour)
 */
internal fun styledFormat(
    template: String, values: List<String>, c: CalmColors, valueColor: Color = c.text, wordColor: Color = c.text2,
    argStyles: List<SpanStyle?>? = null, leadWithFirst: Boolean = false
): AnnotatedString =
    buildAnnotatedString {
        var at = 0
        FORMAT_ARG.findAll(template).forEachIndexed { index, m ->
            val k = m.groupValues[1].toInt() - 1
            val argStyle = argStyles?.getOrNull(k) ?: SpanStyle(color = valueColor, fontWeight = FontWeight.SemiBold, fontFeatureSettings = CalmType.TABULAR)
            if (m.range.first > at) withStyle(if (leadWithFirst && index == 0) argStyle else SpanStyle(color = wordColor)) { append(template.substring(at, m.range.first)) }
            withStyle(argStyle) { append(values.getOrElse(k) { "" }) }
            at = m.range.last + 1
        }
        if (at < template.length) withStyle(SpanStyle(color = wordColor)) { append(template.substring(at)) }
    }

/**
 * A running TT's pill words as the mock has them (review 1610): "TT 7,8" in the violet accent, the value bold; the time
 * left ("· 1 h 12") in text2 at the normal weight
 */
internal fun ttStyled(template: String, values: List<String>, c: CalmColors): AnnotatedString {
    val violet = pillAccent(PillAccent.VIOLET, c)
    return styledFormat(
        template, values, c,
        argStyles = listOf(
            SpanStyle(color = violet, fontWeight = FontWeight.SemiBold, fontFeatureSettings = CalmType.TABULAR),
            SpanStyle(color = c.text2, fontWeight = FontWeight.Normal, fontFeatureSettings = CalmType.TABULAR)
        ),
        leadWithFirst = true
    )
}

/** "−0,15": a negative amount with a real minus */
internal fun signed(text: String): String = if (text.startsWith("-")) "−" + text.drop(1) else text

/** The time left on a TT pill (§2.3): "<1 min", "30 min", "1 h 12", "2 h" */
@Composable
internal fun leftShort(ms: Long): String {
    val m = (ms.coerceAtLeast(0L) + 59_999L) / 60_000L
    return when {
        ms < 60_000L -> stringResource(R.string.kusi_calm_facts_left_lt1)
        m < 60       -> stringResource(R.string.kusi_calm_facts_left_min, m.toInt())
        m % 60 == 0L -> stringResource(R.string.kusi_calm_facts_left_h, (m / 60).toInt())
        else         -> stringResource(R.string.kusi_calm_facts_left_h_min, (m / 60).toInt(), (m % 60).toInt())
    }
}

/** "1 hour 12 minutes", "42 minutes": a span spoken (rounded up to the minute for a time left, down for an age) */
@Composable
internal fun spokenMinutes(ms: Long, roundUp: Boolean): String {
    val m = ((ms.coerceAtLeast(0L) + if (roundUp) 59_999L else 0L) / 60_000L).toInt()
    val h = m / 60
    val rest = m % 60
    return when {
        h == 0    -> pluralStringResource(R.plurals.kusi_calm_a11y_minutes, rest, rest)
        rest == 0 -> pluralStringResource(R.plurals.kusi_calm_a11y_hours, h, h)
        else      -> pluralStringResource(R.plurals.kusi_calm_a11y_hours, h, h) + " " + pluralStringResource(R.plurals.kusi_calm_a11y_minutes, rest, rest)
    }
}

/** The IOB pill's words (§2.3, §7) */
@Composable
internal fun iobPill(facts: Facts, now: Long, orbit: Boolean, c: CalmColors, f: CalmFormat): PillContent {
    val value = if (facts.iobKnown) signed(f.insulin(facts.iob)) else OrbitDiscs.UNKNOWN
    val cob = facts.cob.takeIf { !orbit && facts.iobKnown }
    val full = when {
        orbit       -> styledFormat(stringResource(R.string.kusi_calm_facts_iob_orbit), listOf(value), c)
        cob != null -> buildAnnotatedString {
            // "1,25 U · ◇ 38 g": the word "active" gives way to the curve's hollow carbs diamond
            val t = stringResource(R.string.kusi_calm_facts_iob_cob)
            val cut = t.indexOf("%2")
            append(styledFormat(t.substring(0, cut), listOf(value), c))
            withStyle(SpanStyle(color = c.text2)) { append("◇ ") }
            append(styledFormat(t.substring(cut), listOf(value, f.grams(cob)), c))
        }
        else        -> styledFormat(stringResource(R.string.kusi_calm_facts_iob), listOf(value), c)
    }
    val short = styledFormat(stringResource(R.string.kusi_calm_facts_iob_short), listOf(value), c)
    return PillContent(
        kind = FactsReveal.IOB, full = full, short = short, icon = if (orbit) PillIcon.BALL else PillIcon.DROP,
        a11y = iobA11y(facts, now, f), chrome = true, accent = PillAccent.IOB
    )
}

/** Everything the IOB card says, spoken (§7): only the parts that exist */
@Composable
internal fun iobA11y(facts: Facts, now: Long, f: CalmFormat): String = listOfNotNull(
    if (facts.iobKnown) stringResource(R.string.kusi_calm_a11y_facts_iob, signed(f.insulin(facts.iob))) else stringResource(R.string.kusi_calm_a11y_facts_iob_unknown),
    facts.cob?.let { stringResource(R.string.kusi_calm_a11y_facts_cob, f.grams(it)) },
    when {
        facts.bolusRunningTotal != null -> stringResource(
            if (facts.bolusStarting) R.string.kusi_calm_bolus_starting_fact else R.string.kusi_calm_bolus_running, f.insulin(facts.bolusRunningTotal)
        ) + "."
        facts.bolusUnconfirmed != null  -> stringResource(R.string.kusi_calm_last_bolus_unconfirmed, f.insulin(facts.bolusUnconfirmed)) + "."
        facts.lastBolus != null         -> stringResource(
            R.string.kusi_calm_a11y_facts_last_bolus, f.bolus(facts.lastBolus.amount), f.time(facts.lastBolus.at), spokenMinutes(now - facts.lastBolus.at, roundUp = false)
        )
        else                            -> stringResource(R.string.kusi_calm_facts_card_no_bolus) + "."
    },
    if (facts.iobBolus != null && facts.iobBasal != null) stringResource(R.string.kusi_calm_a11y_facts_split, f.insulin(facts.iobBolus), f.insulin(facts.iobBasal)) else null,
    facts.carbsTrace?.let { stringResource(R.string.kusi_calm_a11y_facts_carbs_trace, f.grams(it.grams), spokenMinutes(now - it.at, roundUp = false)) }
).joinToString(" ")

/**
 * The right pill's words (§2.3): the running TT (violet), a modified profile (violet rim), the quiet target label, or
 * null (Orbit without a TT and without a modified profile: its TARGET disc shows the target)
 */
@Composable
internal fun targetPill(facts: Facts, now: Long, mmol: Boolean, orbit: Boolean, c: CalmColors, f: CalmFormat): PillContent? {
    val tt = facts.tt
    if (tt != null) {
        val value = f.ttValue(tt, mmol)
        val full = if (tt.end != null) ttStyled(stringResource(R.string.kusi_calm_facts_tt), listOf(value, leftShort(tt.end - now)), c)
        else ttStyled(stringResource(R.string.kusi_calm_facts_tt_open), listOf(value), c)
        return PillContent(
            kind = FactsReveal.TARGET, full = full, short = ttStyled(stringResource(R.string.kusi_calm_facts_tt_open), listOf(value), c),
            icon = if (orbit) PillIcon.TT_BALL else PillIcon.TT, a11y = ttA11y(tt, facts, now, mmol, f), chrome = true, accent = PillAccent.VIOLET
        )
    }
    val target = facts.target.takeIf { it.isNotEmpty() }?.let { f.stockNumbers(it) }
    val profile = facts.profileText
    if (profile != null) {
        val v = target ?: ""
        return PillContent(
            kind = FactsReveal.TARGET,
            full = styledFormat(stringResource(R.string.kusi_calm_facts_target_modified), listOf(v), c),
            short = styledFormat(stringResource(R.string.kusi_calm_facts_target_modified_short), listOf(v), c),
            icon = if (orbit) PillIcon.TT_BALL else PillIcon.TT,
            a11y = stringResource(R.string.kusi_calm_a11y_facts_profile, f.keepUnits(profile), v),
            chrome = true, accent = PillAccent.VIOLET
        )
    }
    if (orbit || target == null) return null
    val label = styledFormat(stringResource(R.string.kusi_calm_facts_target), listOf(target), c, valueColor = c.text2)
    return PillContent(
        kind = FactsReveal.NONE, full = label, short = label, icon = null,
        a11y = stringResource(R.string.kusi_calm_facts_target, target), chrome = false, accent = PillAccent.NONE
    )
}

/** The TT card's words, spoken (§7) */
@Composable
internal fun ttA11y(tt: RunningTt, facts: Facts, now: Long, mmol: Boolean, f: CalmFormat): String = listOfNotNull(
    if (tt.end != null) stringResource(R.string.kusi_calm_a11y_facts_tt, f.ttValue(tt, mmol), ttTitle(tt), f.time(tt.end), spokenMinutes(tt.end - now, roundUp = true))
    else stringResource(R.string.kusi_calm_a11y_facts_tt_open, f.ttValue(tt, mmol), ttTitle(tt)),
    facts.thenTarget?.let { stringResource(R.string.kusi_calm_a11y_facts_then, it) },
    facts.profileText?.let { stringResource(R.string.kusi_calm_profile_line, f.keepUnits(it)) + "." }
).joinToString(" ")

/**
 * The pill row (§2.1): two columns of the buttons' split, [FactsZone.height] tall; each column is its pill's touch
 * target. [reveal]: the open card (its pill is lit); [blink]: a pill whose card had no room blinks lit. [onPill]: a tap
 * on a pill with chrome ([FactsReveal.IOB] or [FactsReveal.TARGET]); [onTarget]: the quiet label's tap (the Target
 * button's action, null = not tappable) and the TT pill's custom action "Change or end target". [bounds]: where the
 * pills and the columns are, for the card ([FactsBounds]).
 */
@Composable
internal fun FactsPills(
    facts: Facts,
    now: Long,
    mmol: Boolean,
    style: FactsStyle,
    chips: ControlStyle,
    reveal: FactsReveal,
    blink: FactsReveal,
    onPill: (FactsReveal) -> Unit,
    onEscape: () -> Unit,
    onTarget: (() -> Unit)?,
    bounds: FactsBounds?,
    modifier: Modifier = Modifier
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val d = LocalDensity.current
    val orbit = style == FactsStyle.FOOT
    val iob = iobPill(facts, now, orbit, c, f)
    val target = targetPill(facts, now, mmol, orbit, c, f)
    Row(
        modifier
            .fillMaxWidth()
            .height(FactsZone.height(d)),
        horizontalArrangement = Arrangement.spacedBy(CalmSize.BUTTON_GAP)
    ) {
        PillColumn(iob, style, chips, end = false, lit = reveal == FactsReveal.IOB || blink == FactsReveal.IOB, open = reveal == FactsReveal.IOB, onTap = { onPill(FactsReveal.IOB) }, onEscape = onEscape, onAction = null, bounds = bounds, key = FactsBounds.IOB, tag = CalmTags.FACTS_IOB)
        if (target != null) PillColumn(
            target, style, chips, end = true,
            lit = target.chrome && (reveal == FactsReveal.TARGET || blink == FactsReveal.TARGET),
            open = target.chrome && reveal == FactsReveal.TARGET,
            onTap = if (target.chrome) ({ onPill(FactsReveal.TARGET) }) else onTarget,
            onEscape = onEscape,
            onAction = onTarget.takeIf { target.chrome },
            bounds = bounds, key = FactsBounds.TARGET, tag = CalmTags.FACTS_TARGET
        ) else Spacer(Modifier.weight(1f))
    }
}

/**
 * Where a pill sits in its column (pill columns, owner 2 Dec 2026: "left full left aligned and right full right
 * aligned"): on the column's outer edge, the edge it shares with its button and with the bottom row's chip under it
 * ([BottomRow] puts Full AAPS on the left gutter and More on the right one, in every design). So the left column reads
 * as one line (the IOB pill, Insulin, Full AAPS) and the right one too (the target pill, Target, More). [end]: the right
 * column. Start and End follow the layout direction. Until build 1614 Family and Glass put both pills at their column's
 * start, Halo and Orbit centred them.
 */
internal fun pillAlignment(end: Boolean): Alignment = if (end) Alignment.TopEnd else Alignment.TopStart

/**
 * One column: the whole zone height is the pill's touch target; the pill sits [FactsZone.GAP_ABOVE] under its top, on
 * the column's outer edge ([pillAlignment]; [end] = the right column)
 */
@Composable
private fun RowScope.PillColumn(
    p: PillContent,
    style: FactsStyle,
    chips: ControlStyle,
    end: Boolean,
    lit: Boolean,
    open: Boolean,
    onTap: (() -> Unit)?,
    onEscape: () -> Unit,
    onAction: (() -> Unit)?,
    bounds: FactsBounds?,
    key: String,
    tag: String
) {
    val shown = stringResource(R.string.kusi_calm_a11y_details_shown)
    val hidden = stringResource(R.string.kusi_calm_a11y_details_hidden)
    val showLabel = stringResource(R.string.kusi_calm_a11y_show_details)
    val hideLabel = stringResource(R.string.kusi_calm_a11y_hide_details)
    val changeLabel = stringResource(if (p.chrome) R.string.kusi_calm_a11y_change_or_end_target else R.string.kusi_calm_a11y_change_target)
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .onGloballyPositioned { bounds?.set(FactsBounds.zone(key), it.boundsInRoot()) }
            .then(
                if (onTap == null) Modifier
                else Modifier
                    .pointerInput(onTap) {
                        // a tap only: cancelled once the pointer moves more than the touch slop (a sloppy swipe meant
                        // for a row never opens a card); no long press, no drag
                        awaitEachGestureTap(viewConfiguration.touchSlop, onTap)
                    }
                    .onFocusChanged { focused = it.isFocused }
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                        when (e.key) {
                            Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter -> { onTap(); true }
                            Key.Escape                                                    -> if (open) { onEscape(); true } else false
                            else                                                          -> false
                        }
                    }
                    .focusable()
            )
            // the tag before the cleared semantics (a tag after it would be cleared with the rest)
            .testTag(tag)
            .clearAndSetSemantics {
                contentDescription = p.a11y
                if (onTap != null) {
                    role = Role.Button
                    if (p.chrome) {
                        stateDescription = if (open) shown else hidden
                        onClick(label = if (open) hideLabel else showLabel) { onTap(); true }
                        if (onAction != null) customActions = listOf(CustomAccessibilityAction(changeLabel) { onAction(); true })
                    } else onClick(label = changeLabel) { onTap(); true }
                }
            }
    ) {
        Pill(
            p, style, chips, lit = lit, focused = focused,
            modifier = Modifier
                .align(pillAlignment(end))
                .padding(top = FactsZone.GAP_ABOVE)
                .onGloballyPositioned { bounds?.set(key, it.boundsInRoot()) }
        )
    }
}

/**
 * The pill itself (§2.2): [FactsZone.pillHeight] tall, radius half its height, 12 dp at its ends, the icon and the text
 * fitted ([PillFit]). Its material: the design's chip material for the IOB pill, a violet tint and rim for the TT and
 * profile pills, none for the quiet label; lit (the card is open) it takes the accent's tint and a 60 % rim (120 ms).
 * [chevron]: the card's fold chevron at its end (the card's bottom row). [end]: the pill of the end column's card
 * (pill columns, review 2 Dec 2026): mirrored, the chevron at its start (the column's inner edge) and the icon and text
 * at its end, on the column's outer edge where the resting pill shows them, so they do not jump when the card opens
 * or folds (Start and End follow the layout direction).
 */
@Composable
internal fun Pill(
    p: PillContent,
    style: FactsStyle,
    chips: ControlStyle,
    lit: Boolean,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    fill: Boolean = false,
    chevron: Boolean = false,
    end: Boolean = false
) {
    val c = LocalCalmColors.current
    val d = LocalDensity.current
    val motion = rememberCalmMotion()
    val accent = pillAccent(p.accent, c)
    val tint by animateColorAsState(if (lit) accent.copy(alpha = 0.16f) else Color.Transparent, motion.tween(CalmMotion.TINT_MS), label = "pill tint")
    val rim by animateColorAsState(if (lit) accent.copy(alpha = 0.60f) else Color.Transparent, motion.tween(CalmMotion.TINT_MS), label = "pill rim")
    val h = FactsZone.pillHeight(d)
    val tm = rememberTextMeasurer()
    val base = LocalTextStyle.current
    val iconDp = FactsZone.icon(d)
    val chevronDp = if (chevron) 16.dp + 4.dp else 0.dp
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.then(if (fill) Modifier.fillMaxWidth() else Modifier.wrapContentWidth())) {
        val avail = with(d) { (maxWidth - FactsZone.PILL_PAD_H * 2 - chevronDp).toPx() }
        val iconW = if (p.icon != null) with(d) { (iconDp + FactsZone.ICON_GAP).toPx() } else null
        val (fit, padH) = remember(p.full, p.short, avail, iconW, d, base) {
            val widthAt = { short: Boolean, sp: Float ->
                tm.measure(if (short) p.short else p.full, base.merge(TextStyle(fontSize = sp.sp)), maxLines = 1, softWrap = false, density = d).size.width.toFloat()
            }
            val wide = PillFit.fit(avail, iconW, widthAt)
            val tight = if (wide.short && p.chrome) PillFit.fit(avail + with(d) { (FactsZone.PILL_PAD_H - FactsZone.PILL_PAD_H_TIGHT).toPx() * 2 }, iconW, widthAt) else null
            if (tight != null && !tight.short) tight to FactsZone.PILL_PAD_H_TIGHT else wide to FactsZone.PILL_PAD_H
        }
        val chrome = p.chrome
        Row(
            Modifier
                // the fit step taken, for the tests only (no TalkBack property)
                .semantics { factsPillFit = fit }
                .height(h)
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                .drawBehind {
                    val r = size.height / 2f
                    if (chrome) {
                        when (p.accent) {
                            PillAccent.IOB    -> drawPillMaterial(c, style, chips)
                            PillAccent.VIOLET -> {
                                drawPillMaterial(c, style, chips)
                                val (fillA, rimA) = if (style == FactsStyle.CARD) 0.10f to 0.62f else 0.07f to 0.55f
                                drawRoundRect(accent.copy(alpha = fillA), cornerRadius = CornerRadius(r))
                                val w = 1.dp.toPx()
                                drawRoundRect(accent.copy(alpha = rimA), Offset(w / 2f, w / 2f), Size(size.width - w, size.height - w), CornerRadius(r - w / 2f), style = Stroke(w))
                            }
                            PillAccent.NONE   -> Unit
                        }
                        if (tint.alpha > 0f) drawRoundRect(tint, cornerRadius = CornerRadius(r))
                        if (rim.alpha > 0f) {
                            val w = 1.dp.toPx()
                            drawRoundRect(rim, Offset(w / 2f, w / 2f), Size(size.width - w, size.height - w), CornerRadius(r - w / 2f), style = Stroke(w))
                        }
                    }
                    // keyboard and switch access: a 2 dp ring in the pill's accent
                    if (focused) {
                        val w = 2.dp.toPx()
                        drawRoundRect(accent, Offset(-w, -w), Size(size.width + 2 * w, size.height + 2 * w), CornerRadius(r + w), style = Stroke(w))
                    }
                }
                .padding(horizontal = if (chrome) padH else 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val mirrored = chevron && end
            if (mirrored) {
                // the end column's card: the chevron on the inner edge, the free room before the icon and text
                Icon(
                    Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = c.text2,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Spacer(Modifier.weight(1f))
            }
            if (fit.icon && p.icon != null) {
                PillGlyph(p.icon, accent, iconDp)
                Spacer(Modifier.width(FactsZone.ICON_GAP))
            }
            Text(
                if (fit.short) p.short else p.full, style = base.merge(TextStyle(fontSize = fit.sizeSp.sp, lineHeight = CalmType.BODY_LINE)),
                maxLines = 1, softWrap = false,
                modifier = if (chevron && !mirrored) Modifier.weight(1f, fill = true) else Modifier
            )
            if (chevron && !mirrored) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = c.text2,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/** The pill's glyph: the drop (IOB), the TT glyph, Orbit's 10 dp balls in the disc hues */
@Composable
private fun PillGlyph(icon: PillIcon, accent: Color, size: Dp) {
    val c = LocalCalmColors.current
    when (icon) {
        PillIcon.DROP    -> Icon(Icons.Outlined.WaterDrop, contentDescription = null, tint = c.text2, modifier = Modifier.size(size))
        PillIcon.TT      -> Icon(Icons.Outlined.TrackChanges, contentDescription = null, tint = accent, modifier = Modifier.size(size))
        PillIcon.BALL, PillIcon.TT_BALL -> {
            val hue = if (icon == PillIcon.BALL) DiscHue.IOB else DiscHue.TT
            Spacer(
                Modifier
                    .size(size)
                    .drawBehind {
                        val r = 5.dp.toPx()
                        drawCircle(hue.body, r, center)
                        drawCircle(hue.rim, r, center, style = Stroke(1.dp.toPx()))
                    }
            )
        }
    }
}

/** A pill's base material per design (§2.2): the design's chip material (Family glass, Halo solid, Glass frost, Orbit hairline) */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPillMaterial(c: CalmColors, style: FactsStyle, chips: ControlStyle) {
    val r = size.height / 2f
    when (style) {
        FactsStyle.PLAIN         -> {
            // Family: dark glass, white 5,5 → 2 %, a 10 % hairline (the light palette: its surface and hairline)
            if (c.dark) drawRoundRect(
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.055f), Color.White.copy(alpha = 0.02f))),
                cornerRadius = CornerRadius(r)
            ) else drawRoundRect(c.surface, cornerRadius = CornerRadius(r))
            val w = 1.dp.toPx()
            drawRoundRect(if (c.dark) Color.White.copy(alpha = 0.10f) else c.hair, Offset(w / 2f, w / 2f), Size(size.width - w, size.height - w), CornerRadius(r - w / 2f), style = Stroke(w))
        }
        FactsStyle.COMPLICATIONS -> drawRoundRect(if (c.dark) Color(0xFF1B1E24) else c.surface, cornerRadius = CornerRadius(r))
        FactsStyle.CARD          -> drawFrost(c, Frost.of(c, ControlRole.CHIP), chips.radius.coerceAtMost(this.size.height.toDp() / 2))
        FactsStyle.FOOT          -> {
            val w = 1.dp.toPx()
            drawRoundRect((if (c.dark) Color.White else c.text).copy(alpha = 0.18f), Offset(w / 2f, w / 2f), Size(size.width - w, size.height - w), CornerRadius(r - w / 2f), style = Stroke(w))
        }
    }
}

/** A tap that the touch slop cancels: [onTap] on up, nothing once the pointer moved more than [slop] or was consumed */
internal suspend fun androidx.compose.ui.input.pointer.PointerInputScope.awaitEachGestureTap(slop: Float, onTap: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        var cancelled = false
        while (true) {
            val ev = awaitPointerEvent()
            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (ch.isConsumed && ch.pressed) cancelled = true
            if ((ch.position - down.position).getDistance() > slop) cancelled = true
            if (!ch.pressed) {
                val inside = ch.position.x in 0f..size.width.toFloat() && ch.position.y in 0f..size.height.toFloat()
                if (!cancelled && inside) {
                    ch.consume()
                    onTap()
                }
                break
            }
        }
    }
}

/** The pills' and columns' places, and what the card must never cover (in the compose root's coordinates) */
@androidx.compose.runtime.Stable
internal class FactsBounds {

    private val rects = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>()

    /**
     * The open card's own box ([cardKey]): a plain field, not state (review 1610 F3). It changes on every frame while the
     * card grows or folds, and only the root's pointer watch reads it, so a write never recomposes the card's host
     */
    private val cards = HashMap<String, androidx.compose.ui.geometry.Rect>()

    /** the curve's now-dot (its centre), null = not drawn */
    var nowDot by mutableStateOf<Offset?>(null)

    operator fun get(key: String): androidx.compose.ui.geometry.Rect? = rects[key]

    fun set(key: String, r: androidx.compose.ui.geometry.Rect?) {
        if (r == null || r.width <= 0f || r.height <= 0f) rects.remove(key)
        else if (rects[key] != r) rects[key] = r
    }

    /** The open card's box ([cardKey]), for the pointer watch; never read in composition */
    fun card(key: String): androidx.compose.ui.geometry.Rect? = cards[key]

    fun setCard(key: String, r: androidx.compose.ui.geometry.Rect?) {
        if (r == null || r.width <= 0f || r.height <= 0f) cards.remove(key) else cards[key] = r
    }

    companion object {

        const val IOB = "pill_iob"
        const val TARGET = "pill_target"
        const val ROW1 = "row1"
        const val BANNER = "banner"
        const val HERO = "hero"
        const val LINE = "line"
        const val ROW = "row"
        const val DISC_IOB = "disc_iob"
        const val DISC_TARGET = "disc_target"

        fun zone(pill: String) = "zone_$pill"
    }
}

/** The pill [key] of [reveal] */
internal fun pillKey(reveal: FactsReveal): String = if (reveal == FactsReveal.TARGET) FactsBounds.TARGET else FactsBounds.IOB

/** Orbit: the disc of [reveal] (its key in [FactsBounds]; only Orbit records it) */
internal fun discKey(reveal: FactsReveal): String = if (reveal == FactsReveal.TARGET) FactsBounds.DISC_TARGET else FactsBounds.DISC_IOB
