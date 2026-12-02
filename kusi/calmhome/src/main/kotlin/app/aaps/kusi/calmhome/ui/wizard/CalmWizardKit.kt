package app.aaps.kusi.calmhome.ui.wizard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowModel
import app.aaps.kusi.calmhome.model.wizard.BarEvent
import app.aaps.kusi.calmhome.model.wizard.MagnitudePips
import app.aaps.kusi.calmhome.model.wizard.ValueBar
import app.aaps.kusi.calmhome.model.wizard.ValueBarRules
import app.aaps.kusi.calmhome.model.wizard.Wall
import app.aaps.kusi.calmhome.model.wizard.WizardChips
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.model.wizard.WizardScale
import app.aaps.kusi.calmhome.ui.FitText
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.TrendArrowView
import app.aaps.kusi.calmhome.ui.agoText
import app.aaps.kusi.calmhome.ui.insulin.FlowColors
import app.aaps.kusi.calmhome.ui.insulin.LimitChip
import app.aaps.kusi.calmhome.ui.insulin.chipText
import app.aaps.kusi.calmhome.ui.insulin.dashedBorder
import app.aaps.kusi.calmhome.ui.insulin.keepFlowUnits
import app.aaps.kusi.calmhome.ui.insulin.quickOffText
import app.aaps.kusi.calmhome.ui.insulin.signed
import app.aaps.kusi.calmhome.ui.insulin.unitWord
import app.aaps.kusi.calmhome.ui.insulin.units
import app.aaps.kusi.calmhome.ui.insulin.unitsNumber
import app.aaps.kusi.calmhome.ui.spokenTrend
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/*
 * KUSI: calm wizard, RENDER-ONLY PROTOTYPE (CALM_WIZARD_SPEC.md §6 to §13). The parts of the two steps: the insulin
 * hero, the grams, the value bar, the chip row, the quiet lines and the Details peek. Drawn only by the render test;
 * nothing in the live flow calls them.
 */

internal object WizardTags {

    const val S0 = "calm_wiz_s0"
    const val TILE_CARBS = "calm_wiz_tile_carbs"
    const val TILE_INSULIN = "calm_wiz_tile_insulin"
    const val NOW_LINE = "calm_wiz_now"
    const val CORRECTION = "calm_wiz_correction"
    const val HERO = "calm_wiz_hero"
    const val HERO_NUMBER = "calm_wiz_hero_number"
    const val GRAMS = "calm_wiz_grams"
    const val BAR = "calm_wiz_bar"
    const val TAPE = "calm_wiz_tape"
    const val MINUS = "calm_wiz_minus"
    const val PLUS = "calm_wiz_plus"
    const val STATUS = "calm_wiz_status"
    const val WALL = "calm_wiz_wall"
    const val CHIP_PREFIX = "calm_wiz_chip_"
    const val CHIPS_OFF = "calm_wiz_chips_off"
    const val PIPS = "calm_wiz_pips"
    const val EXACT = "calm_wiz_exact"
    const val CARBS_ONLY = "calm_wiz_carbs_only"
    const val DETAILS = "calm_wiz_details"
    const val LINKS = "calm_wiz_links"
    const val DETAILS_PANEL = "calm_wiz_details_panel"
    const val FULL_CALC = "calm_wiz_full_calculator"
    const val PEN = "calm_wiz_pen"
    const val FACTS = "calm_wiz_facts"
    const val HINTS = "calm_wiz_hints"
    const val PRIMARY = "calm_wiz_primary"
    const val BACK = "calm_wiz_back"
    const val TAB_CARBS = "calm_wiz_tab_carbs"
    const val TAB_INSULIN = "calm_wiz_tab_insulin"
    const val KEYPAD_FIELD = "calm_wiz_keypad_field"

    // B calm (§23): the five elements of the calm state (the audit counts them) and the parts of the sheet
    const val EL_HEADER = "calm_wiz_el_header"
    const val EL_NUMBER = "calm_wiz_el_number"
    const val EL_CONTROL = "calm_wiz_el_control"
    const val EL_MORE = "calm_wiz_el_more"
    const val EL_PRIMARY = "calm_wiz_el_primary"
    const val B_SHEET = "calm_wiz_b_sheet"
    const val CLOSE = "calm_wiz_close"
    const val PAGE_TITLE = "calm_wiz_page_title"
    const val TAB_LABEL_CARBS = "calm_wiz_tab_label_carbs"
    const val TAB_LABEL_INSULIN = "calm_wiz_tab_label_insulin"
    const val CUE = "calm_wiz_cue"
    const val OLD_GLUCOSE = "calm_wiz_old_glucose"
    const val NUMBER_LINE = "calm_wiz_number_line"
    const val IE_SLOT = "calm_wiz_ie_slot"
    const val QUIET = "calm_wiz_quiet"
    const val GAUGE = "calm_wiz_gauge"
    const val HELPER = "calm_wiz_helper"

    /** KUSI: calm wizard (build 1615): the helper line's start words ("Kein Startwert: …") and its provenance line */
    const val START_OFF = "calm_wiz_start_off"
    const val START_SHOWN = "calm_wiz_start_shown"
    const val WORD_PREFIX = "calm_wiz_word_"
    const val MEHR_ROW_PREFIX = "calm_wiz_mehr_"

    /** KUSI: calm wizard (wired, R10-3): the words under a Mehr calculator row that is off */
    const val MEHR_ROW_GATE = "calm_wiz_mehrgate"

    /** KUSI: calm wizard (wired, UX review M3): Mehr's red line in a low */
    const val MEHR_LOW = "calm_wiz_mehrlow"
    const val PRIMARY_TEXT = "calm_wiz_primary_text"
    const val DETAILS_FACTS = "calm_wiz_details_facts"

    /** KUSI: calm wizard, wired: one of the flow's own lines in the cue zone (a notice, "AAPS dialogs only", the pod) */
    const val FLOW_LINE = "calm_wiz_flow_line"

    /** the semantics key of every drawn box (a fill, a border or a card): the B audit counts them */
    const val SHAPE_PREFIX = "calm_wiz_shape_"
}

/** §6: the fixed measures of both steps */
internal object WizardMetrics {

    /** the hero's number (insulin, always the biggest on the sheet), capped at font 1,15 as the flow's numerals */
    const val HERO_SP = 56f

    /** the grams: neutral ink, never hero size */
    const val GRAMS_SP = 30f

    val BAR_HEIGHT = 64.dp
    val END_SIZE = 56.dp
    val CHIP_HEIGHT = 56.dp
    val TILE_HEIGHT = 148.dp

    /** ≥ 24 dp between the control (chips, bar, links) and the primary (Band graft) */
    val CONTROL_TO_PRIMARY = 24.dp
}

/** B calm: what kind of drawn box this is (a fill, a border or a card), for the box count of §23.2; no visual effect */
internal val WizShapeKey = androidx.compose.ui.semantics.SemanticsPropertyKey<String>("CalmWizShape")

internal fun Modifier.wizShape(kind: String): Modifier = semantics { set(WizShapeKey, kind) }

/**
 * A numeral size that grows with the font only up to 1,15 (the flow's own rule), so 1,3 never pushes the bar off screen.
 *
 * KUSI: calm wizard (build 1614, §23.30 item 11). It aims at a dp size, [base] × min(font scale, 1,15), and lets the
 * density's own converter turn that into sp. Android 14's font scaling is non-linear for large text
 * (FontScaleConverter): the old `base × min(f, 1,15) / f` sp was drawn smaller at 1,3 than at 1,0. Through the
 * converter the digits are never smaller at a larger font, and never above 1,15 × [base] dp.
 *
 * [maxScale]: a screen with less room grows less (UX review F1: build 1613's S1 cells keep their 1,0 size above it, so
 * its fold at 745 dp / font 1,3 stays as reviewed; never smaller than at 1,0).
 */
@Composable
internal fun cappedSp(base: Float, maxScale: Float = CAPPED_FONT_SCALE): TextUnit {
    val d = LocalDensity.current
    val target = base * d.fontScale.coerceAtMost(maxScale)
    return with(d) { target.dp.toSp() }
}

/** The font scale [cappedSp] grows the numerals with at most */
internal const val CAPPED_FONT_SCALE = 1.15f

/**
 * The rule before build 1614, kept only for the render-only prototypes A ("Zwei Schritte") and C (Band): their step 2
 * was reviewed with it, and with the fixed rule A's 745 dp / font 1,3 low frame no longer shows its links row without
 * scrolling. Neither is wired; the shipped calm sheet B uses [cappedSp].
 */
@Composable
internal fun cappedSpLinear(base: Float): TextUnit {
    val f = LocalDensity.current.fontScale
    return (base * f.coerceAtMost(CAPPED_FONT_SCALE) / f).sp
}

/** "45 g", "1,00 IE": the value of [index] on [scale] with its unit */
@Composable
internal fun valueText(scale: WizardScale, index: Int): String = when (scale.mode) {
    WizardMode.CARBS   -> "${scale.value(index).roundToInt()}\u00A0" + stringResource(R.string.kusi_calm_unit_g)
    WizardMode.INSULIN -> units(scale.value(index))
}

// ---------------------------------------------------------------- the quiet lines

/** X11: the anti-stacking facts stay on the main screen: glucose and trend, active insulin, the last bolus */
@Composable
internal fun FactsLine(state: CalmHomeState) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val hero = state.hero
    val fresh = hero.kind != HeroKind.STALE && hero.kind != HeroKind.NO_DATA
    val last = state.facts.lastBolus
    val rest = keepFlowUnits(
        if (last != null) stringResource(R.string.kusi_wiz_facts, units(state.facts.iob), units(last.amount), agoText(last.at, state.now))
        else stringResource(R.string.kusi_wiz_facts_none, units(state.facts.iob))
    )
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).semantics(mergeDescendants = true) { }.testTag(WizardTags.FACTS), verticalAlignment = Alignment.Top) {
        hero.glucoseMgdl?.let { g ->
            Text(f.glucose(g, hero.mmol), color = if (fresh) c.text else c.text3, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
            val arrow = hero.arrow
            if (fresh && arrow != null && arrow != TrendArrow.NONE) {
                val spoken = spokenTrend(arrow)
                Box(Modifier.padding(start = 2.dp, top = 2.dp).semantics { spoken?.let { contentDescription = it } }) { TrendArrowView(arrow, if (hero.arrowGrey) c.text3 else c.text2, 14.dp) }
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(rest, color = c.text2, fontSize = 14.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}

/** §10.4: every input that changes the dose against its neutral value, in one amber line (never a toggle here) */
@Composable
internal fun HintsLine(wiz: WizardDialogUiState) {
    val c = LocalCalmColors.current
    val chips = InsulinFlowModel.chips(wiz).filter { it !is InsulinFlowModel.Chip.CobCounted || wiz.currentCOB >= 1.0 }
    if (chips.isEmpty()) return
    Text(
        chips.map { chipText(it) }.joinToString("  ·  "), color = c.amber, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
        lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp).testTag(WizardTags.HINTS)
    )
}

// ---------------------------------------------------------------- the hero (§10)

/**
 * Carbs mode: AAPS's live answer is the hero, blue with the drop and the unit word, at most two reasons under it.
 * [settled] false: the value is still moving, the number dims and says "calculating …" (I5).
 */
@Composable
internal fun CarbsHero(wiz: WizardDialogUiState, carbs: Int, maxCarbs: Int, settled: Boolean, onWhy: (() -> Unit)?) {
    val c = LocalCalmColors.current
    val answer = InsulinFlowModel.answer(wiz)
    // nothing chosen yet: the hero waits in quiet ink ("–"), no reasons
    val current = carbs > 0 && settled && wiz.initialized && wiz.carbs == carbs
    val label = when {
        carbs > 0 && !current -> stringResource(R.string.kusi_wiz_calculating)
        else                  -> stringResource(R.string.kusi_wiz_suggests)
    }
    val number = if (answer.insulin < 0.005) "0" else unitsNumber(answer.insulin)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.testTag(WizardTags.HERO)) {
        FitText(label, c.text2, 14.sp, minSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.InvertColors, contentDescription = null, tint = if (current) c.blue else c.text3, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(6.dp))
            HeroNumber(if (carbs > 0) number else "–", if (current) c.blue else c.text3)
            Spacer(Modifier.width(6.dp))
            Text(unitWord(), color = if (current) c.blue else c.text3, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            if (current && answer.limited) {
                Spacer(Modifier.width(10.dp))
                LimitChip(stringResource(R.string.kusi_ins_limit_chip, units(wiz.maxBolus)))
            }
        }
        val reasons = buildList {
            // the grams stand under the hero; only the wall is said here too (X6: "for 48 g, the maximum", never covered)
            val atMax = carbs > 0 && maxCarbs in 1..carbs
            if (atMax) add(stringResource(R.string.kusi_wiz_for_max, carbs))
            if (current && answer.limited) add(stringResource(R.string.kusi_wiz_capped, units(answer.uncapped)))
            else if (current) InsulinFlowModel.parts(wiz).take(REASONS_SHOWN - if (atMax) 1 else 0).forEach { p ->
                add(stringResource(R.string.kusi_ins_part, signed(p.insulin), partWord(p.kind)))
            }
            if (current && answer.insulin < 0.005 && carbs > 0) add(stringResource(R.string.kusi_wiz_none_needed))
        }
        ReasonsLine(reasons, onWhy.takeIf { carbs > 0 })
    }
}

/** Insulin mode: your own amount is the hero; the calculator's answer stays one quiet line under it */
@Composable
internal fun InsulinHero(amount: Double, maxBolus: Double, wizNow: WizardDialogUiState, onWhy: (() -> Unit)?) {
    val c = LocalCalmColors.current
    val near = MagnitudePips.nearMax(amount, maxBolus)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.testTag(WizardTags.HERO)) {
        FitText(stringResource(R.string.kusi_wiz_own_label), c.text2, 14.sp, minSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            // nothing chosen yet: "–" in quiet ink, never a big blue "0,00"
            val ink = if (amount > 0.0) c.blue else c.text3
            Icon(Icons.Filled.InvertColors, contentDescription = null, tint = ink, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(6.dp))
            HeroNumber(if (amount > 0.0) unitsNumber(amount) else "–", ink)
            Spacer(Modifier.width(6.dp))
            Text(unitWord(), color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Pips(amount, maxBolus, near)
        val now = InsulinFlowModel.answer(wizNow)
        val calc = if (!wizNow.initialized) stringResource(R.string.kusi_wiz_calculating)
        else if (now.insulin < 0.005) stringResource(R.string.kusi_wiz_calc_now_none)
        else stringResource(R.string.kusi_wiz_calc_now, units(now.insulin))
        ReasonsLine(listOf(calc), onWhy)
    }
}

/** the hero's reasons: the calculator's two largest parts (§10.2) */
private const val REASONS_SHOWN = 2

@Composable
private fun HeroNumber(text: String, color: Color) {
    val size = cappedSpLinear(WizardMetrics.HERO_SP)
    Text(
        text, color = color, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.testTag(WizardTags.HERO_NUMBER),
        style = TextStyle(
            fontSize = size, lineHeight = size,
            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
            )
        )
    )
}

/** The reasons in one quiet line, the numbers semibold, "Why ›" in blue at its end (Drehrad graft) */
@Composable
private fun ReasonsLine(reasons: List<String>, onWhy: (() -> Unit)?) {
    val c = LocalCalmColors.current
    val why = stringResource(R.string.kusi_wiz_why)
    Text(
        buildAnnotatedString {
            append(app.aaps.kusi.calmhome.ui.insulin.numbersStrong(keepFlowUnits(reasons.joinToString(" · "))))
            if (onWhy != null) {
                if (reasons.isNotEmpty()) append("   ")
                withStyle(SpanStyle(color = c.blue, fontWeight = FontWeight.SemiBold)) { append(why) }
            }
        },
        color = c.text2, fontSize = 14.sp, lineHeight = 19.sp,
        modifier = Modifier.padding(top = 2.dp).then(if (onWhy != null) Modifier.clickable(onClick = onWhy) else Modifier)
    )
}

@Composable
internal fun partWord(k: InsulinFlowModel.PartKind): String = stringResource(
    when (k) {
        InsulinFlowModel.PartKind.CARBS      -> R.string.kusi_ins_part_carbs
        InsulinFlowModel.PartKind.GLUCOSE    -> R.string.kusi_ins_part_glucose
        InsulinFlowModel.PartKind.TREND      -> R.string.kusi_ins_part_trend
        InsulinFlowModel.PartKind.COB        -> R.string.kusi_ins_part_cob
        InsulinFlowModel.PartKind.ACTIVE     -> R.string.kusi_ins_part_active
        InsulinFlowModel.PartKind.CORRECTION -> R.string.kusi_ins_part_correction
    }
)

/** §10.3: one slot per whole unit up to the max bolus, so 0,50 and 5,00 never look alike; amber near the max */
@Composable
internal fun Pips(amount: Double, maxBolus: Double, near: Boolean) {
    val c = LocalCalmColors.current
    val fills = MagnitudePips.fills(amount, maxBolus)
    val ink = if (near) c.amber else c.blue
    Row(Modifier.padding(top = 6.dp, bottom = 2.dp).clearAndSetSemantics { }.testTag(WizardTags.PIPS), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width((fills.size * 26).dp).height(8.dp)) {
            val w = 22.dp.toPx()
            val gap = 4.dp.toPx()
            val r = CornerRadius(4.dp.toPx())
            fills.forEachIndexed { i, f ->
                val x = i * (w + gap)
                drawRoundRect(c.hair2, topLeft = Offset(x, 0f), size = Size(w, size.height), cornerRadius = r)
                if (f > 0f) drawRoundRect(ink, topLeft = Offset(x, 0f), size = Size(w * f, size.height), cornerRadius = r)
            }
        }
        if (near) {
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.kusi_wiz_near_max), color = c.amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ---------------------------------------------------------------- the grams (carbs mode)

/** The grams in neutral ink with the fork, never hero size; the range on the right */
@Composable
internal fun GramsRow(grams: Int, max: Int, editing: Boolean) {
    val c = LocalCalmColors.current
    Row(Modifier.fillMaxWidth().testTag(WizardTags.GRAMS), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Restaurant, contentDescription = null, tint = c.text2, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.kusi_wiz_you_eat), color = c.text2, fontSize = 15.sp)
        Spacer(Modifier.width(10.dp))
        val size = cappedSpLinear(WizardMetrics.GRAMS_SP)
        Text("$grams", color = c.text, fontSize = size, lineHeight = size, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.kusi_calm_unit_g), color = c.text2, fontSize = 18.sp)
    }
}

// ---------------------------------------------------------------- the value bar (§8)

/**
 * The relative value bar: − end, track, + end. Fixed gearing ([ValueBarRules.PITCH_DP]; the faint ticks keep the 1 Dec
 * prototype's drawing, [ValueBarRules.DRAWN_PITCH_A_C_DP]), no momentum, no tap-to-jump, a wall with words ([StatusLine]). The thin line at the bottom of the track is a gauge of
 * where the value sits between 0 and the limit (amber from NEAR_MAX for insulin), never a target to tap.
 *
 * [bar] null: a picture of [index] (the renders); else the gestures drive [bar] and [onChange] redraws.
 */
@Composable
internal fun ValueBarControl(
    scale: WizardScale,
    index: Int,
    editing: Boolean,
    onNudge: (Int) -> Unit,
    bar: ValueBar? = null,
    haptic: HapticFeedback? = null,
    onChange: () -> Unit = {},
    nowMs: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    val c = LocalCalmColors.current
    val wall = when {
        scale.maxIndex > 0 && index >= scale.maxIndex -> Wall.MAX
        index <= 0                                    -> Wall.MIN
        else                                          -> null
    }
    val stepText = if (scale.mode == WizardMode.CARBS) "1\u00A0" + stringResource(R.string.kusi_calm_unit_g) else units(scale.step)
    val accent = if (scale.mode == WizardMode.INSULIN) c.blue else c.text
    Row(Modifier.fillMaxWidth().height(WizardMetrics.BAR_HEIGHT), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BarEnd("−", enabled = wall != Wall.MIN, tag = WizardTags.MINUS, a11y = stringResource(R.string.kusi_wiz_minus_a11y, stepText)) { onNudge(-1) }
        val a11yName = stringResource(if (scale.mode == WizardMode.CARBS) R.string.kusi_wiz_bar_carbs_a11y else R.string.kusi_wiz_bar_insulin_a11y)
        val range = if (scale.mode == WizardMode.CARBS) stringResource(R.string.kusi_wiz_range_carbs, scale.maxIndex) else stringResource(R.string.kusi_wiz_range_insulin, units(scale.maxValue))
        val now = if (scale.mode == WizardMode.CARBS) stringResource(R.string.kusi_wiz_grams_a11y, index) else units(scale.value(index))
        val state = stringResource(R.string.kusi_wiz_bar_state_a11y, now, range)
        val shape = RoundedCornerShape(20.dp)
        val near = scale.mode == WizardMode.INSULIN && MagnitudePips.nearMax(scale.value(index), scale.maxValue)
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(shape)
                .background(c.surface2)
                .border(if (editing) 2.dp else 1.dp, if (editing) accent else c.hair2, shape)
                .semantics(mergeDescendants = true) {
                    contentDescription = a11yName
                    stateDescription = state
                    progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..scale.maxIndex.toFloat().coerceAtLeast(1f), steps = (scale.maxIndex - 1).coerceAtLeast(0))
                    // one TalkBack adjust = one step, never a jump (X8)
                    setProgress { target ->
                        val d = sign(target - index).toInt()
                        if (d != 0) onNudge(d)
                        true
                    }
                }
                .then(if (bar != null) Modifier.barGestures(bar, haptic, onChange) else Modifier)
                .testTag(WizardTags.BAR),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                // the grip: three short lines in the middle, the detents as faint ticks either side (sparse: every 3rd)
                val cy = size.height / 2f
                val grip = 6.dp.toPx()
                val gh = 18.dp.toPx()
                for (k in -1..1) drawLine(if (editing) accent else c.text3, Offset(size.width / 2f + k * grip, cy - gh / 2), Offset(size.width / 2f + k * grip, cy + gh / 2), strokeWidth = 2.dp.toPx())
                val pitch = ValueBarRules.DRAWN_PITCH_A_C_DP.dp.toPx() * 3
                var x = size.width / 2f - pitch
                while (x > 14.dp.toPx()) {
                    drawLine(c.hair2, Offset(x, cy - 5.dp.toPx()), Offset(x, cy + 5.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                    x -= pitch
                }
                x = size.width / 2f + pitch
                while (x < size.width - 14.dp.toPx()) {
                    drawLine(c.hair2, Offset(x, cy - 5.dp.toPx()), Offset(x, cy + 5.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                    x += pitch
                }
                // the gauge: where the value sits from 0 to the limit
                val inset = 16.dp.toPx()
                val gy = size.height - 9.dp.toPx()
                val share = if (scale.maxIndex > 0) index.toFloat() / scale.maxIndex else 0f
                drawLine(c.hair2, Offset(inset, gy), Offset(size.width - inset, gy), strokeWidth = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                if (share > 0f) drawLine(
                    if (near || wall == Wall.MAX) c.amber else accent, Offset(inset, gy), Offset(inset + (size.width - 2 * inset) * share, gy),
                    strokeWidth = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                // the wall: a solid end cap where the value cannot go further
                if (wall == Wall.MAX) drawRoundRect(c.amber, topLeft = Offset(size.width - 6.dp.toPx(), 8.dp.toPx()), size = Size(4.dp.toPx(), size.height - 16.dp.toPx()), cornerRadius = CornerRadius(2.dp.toPx()))
            }
        }
        BarEnd("+", enabled = wall != Wall.MAX, tag = WizardTags.PLUS, a11y = stringResource(R.string.kusi_wiz_plus_a11y, stepText)) { onNudge(+1) }
    }
}

/** The bar's gestures (§8.3): sideways only (X9), the drag in dp, ticks and the wall's bump (X12: never the only cue) */
internal fun Modifier.barGestures(bar: ValueBar, haptic: HapticFeedback?, onChange: () -> Unit): Modifier = pointerInput(bar) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var decided: Boolean? = null
        var tx = 0f
        var ty = 0f
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (decided == true) {
                    bar.up(change.uptimeMillis)
                    onChange()
                }
                break
            }
            val d = change.positionChange()
            if (decided == null) {
                tx += d.x
                ty += d.y
                if (abs(tx) > viewConfiguration.touchSlop || abs(ty) > viewConfiguration.touchSlop) {
                    decided = ValueBarRules.isBarDrag(tx, ty)
                    if (decided != true) break
                    bar.down(change.uptimeMillis)
                    feedback(bar.drag(tx.toDp().value, change.uptimeMillis), haptic)
                    change.consume()
                    onChange()
                }
            } else {
                feedback(bar.drag(d.x.toDp().value, change.uptimeMillis), haptic)
                change.consume()
                onChange()
            }
        }
    }
}

private fun feedback(events: List<BarEvent>, haptic: HapticFeedback?) {
    events.forEach { e ->
        when (e) {
            is BarEvent.Step -> haptic?.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            is BarEvent.Bump -> haptic?.performHapticFeedback(HapticFeedbackType.Reject)
        }
    }
}

@Composable
private fun BarEnd(label: String, enabled: Boolean, tag: String, a11y: String, onClick: () -> Unit) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .size(WizardMetrics.END_SIZE)
            .clip(shape)
            .background(if (enabled) c.surface2 else c.surface)
            .then(if (enabled) Modifier.border(1.dp, c.hair2, shape) else Modifier.dashedBorder(c.hair2, 18.dp))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics {
                role = Role.Button
                contentDescription = a11y
                if (!enabled) disabled()
            }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (enabled) c.text else c.text3, fontSize = 28.sp, fontWeight = FontWeight.Medium) }
}

/**
 * Under the control, a slot of fixed height: the range in quiet words, or at a wall the words in amber (X6: the carbs
 * wall says "at most 48 g", never that more is covered). The slot never changes height, so nothing below it moves.
 */
@Composable
internal fun StatusLine(scale: WizardScale, index: Int) {
    val c = LocalCalmColors.current
    val atMax = scale.maxIndex > 0 && index >= scale.maxIndex
    val text = when {
        atMax && scale.mode == WizardMode.CARBS -> stringResource(R.string.kusi_wiz_wall_carbs, scale.maxIndex)
        atMax                                   -> stringResource(R.string.kusi_wiz_wall_insulin, units(scale.maxValue))
        scale.mode == WizardMode.CARBS          -> stringResource(R.string.kusi_wiz_range_carbs, scale.maxIndex)
        else                                    -> stringResource(R.string.kusi_wiz_range_insulin, units(scale.maxValue))
    }
    // one line that shrinks before it wraps: the slot is as tall at the wall as between the walls
    Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), contentAlignment = Alignment.TopStart) {
        FitText(
            keepFlowUnits(text), if (atMax) c.amber else c.text2, 13.sp, minSize = 9.sp, fontWeight = if (atMax) FontWeight.SemiBold else null,
            modifier = Modifier.testTag(if (atMax) WizardTags.WALL else WizardTags.STATUS).then(if (atMax) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
        )
    }
}

// ---------------------------------------------------------------- the chip row (§9)

@Composable
internal fun ChipRow(mode: WizardMode, chips: List<WizardChips.Chip>, selectedIndex: Int?, onChip: (WizardChips.Chip) -> Unit) {
    val c = LocalCalmColors.current
    if (chips.isEmpty()) return
    val off = chips.firstNotNullOfOrNull { it.off }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { chip ->
            val label = when (mode) {
                WizardMode.CARBS   -> "${chip.amount.roundToInt()}\u00A0" + stringResource(R.string.kusi_calm_unit_g)
                WizardMode.INSULIN -> units(chip.amount)
            }
            WizardChip(
                label = label, sub = if (chip.aboveMax) stringResource(R.string.kusi_wiz_above_max) else null,
                insulin = mode == WizardMode.INSULIN, selected = selectedIndex != null && chip.enabled && chip.index == selectedIndex,
                enabled = chip.enabled, tag = WizardTags.CHIP_PREFIX + label.replace("\u00A0", "_")
            ) { onChip(chip) }
        }
    }
    if (off != null) Text(
        stringResource(R.string.kusi_wiz_chips_off, quickOffText(off)), color = c.amber, fontSize = 13.sp, lineHeight = 17.sp,
        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp).testTag(WizardTags.CHIPS_OFF)
    )
}

@Composable
private fun RowScope.WizardChip(label: String, sub: String?, insulin: Boolean, selected: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(18.dp)
    val ring = if (insulin) c.blue else c.text
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = WizardMetrics.CHIP_HEIGHT)
            .clip(shape)
            .background(if (selected && insulin) c.blueSoft else if (selected) c.surface2 else c.surface)
            .then(
                when {
                    !enabled -> Modifier.dashedBorder(c.hair2, 18.dp)
                    selected -> Modifier.border(2.dp, ring, shape)
                    else     -> Modifier.border(1.dp, c.hair2, shape)
                }
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.selected = selected
                if (!enabled) disabled()
            }
            .testTag(tag)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (insulin && !selected) {
                Icon(Icons.Filled.InvertColors, contentDescription = null, tint = if (enabled) c.blue else c.text3, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
            }
            FitText((if (selected) "✓ " else "") + label, if (enabled) c.text else c.text3, 17.sp, minSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
        sub?.let { FitText(it, c.text3, 12.sp, minSize = 9.sp, textAlign = TextAlign.Center) }
    }
}

// ---------------------------------------------------------------- links

/** One quiet link of the links row: an icon, a word, never blue (the primary is the only blue button) */
@Composable
internal fun RowScope.QuietPill(text: String, icon: ImageVector?, tag: String, chevron: Boolean = false, onClick: () -> Unit) {
    val c = LocalCalmColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(shape)
            .border(1.dp, c.hair2, shape)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .testTag(tag)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = c.text2, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        FitText(text, c.text, 15.sp, minSize = 10.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2)
        if (chevron) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.text2, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun LinksRow(mode: WizardMode, onExact: () -> Unit, onCarbsOnly: () -> Unit, onDetails: () -> Unit) {
    Row(Modifier.fillMaxWidth().testTag(WizardTags.LINKS), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuietPill(stringResource(R.string.kusi_wiz_exact), Icons.Filled.Edit, WizardTags.EXACT, onClick = onExact)
        if (mode == WizardMode.CARBS) QuietPill(stringResource(R.string.kusi_wiz_carbs_only), Icons.Filled.Restaurant, WizardTags.CARBS_ONLY, onClick = onCarbsOnly)
        QuietPill(stringResource(R.string.kusi_wiz_details), null, WizardTags.DETAILS, chevron = true, onClick = onDetails)
    }
}

// ---------------------------------------------------------------- Details (§10.5)

/**
 * The one Details peek: what the stock wizard shows as rows and toggles, here as words (BolusWizard's own parts and
 * inputs, nothing computed), and the way to the full stock calculator. Nothing here is changed: Adjust stays in the
 * full calculator (X10).
 */
@Composable
internal fun DetailsPeek(state: CalmHomeState, wiz: WizardDialogUiState, onFullCalculator: () -> Unit, onClose: () -> Unit) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface2).border(1.dp, c.hair, RoundedCornerShape(18.dp)).padding(14.dp).testTag(WizardTags.DETAILS_PANEL)) {
        Text(stringResource(R.string.kusi_wiz_details_title), color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        @Composable
        fun DRow(label: String, value: String, amber: Boolean = false) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                Text(label, color = c.text2, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(keepFlowUnits(value), color = if (amber) c.amber else c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
        val counted = stringResource(R.string.kusi_wiz_d_counted)
        val notCounted = stringResource(R.string.kusi_wiz_d_not_counted)
        val unitG = stringResource(R.string.kusi_calm_unit_g)
        val hero = state.hero
        hero.glucoseMgdl?.let { g ->
            val age = state.meta.ageMinutes?.let { stringResource(R.string.kusi_calm_ago_minutes, it.toInt()) } ?: "–"
            val unit = stringResource(if (hero.mmol) R.string.kusi_ins_unit_mmol else R.string.kusi_ins_unit_mgdl)
            DRow(stringResource(R.string.kusi_wiz_d_glucose), stringResource(R.string.kusi_wiz_d_glucose_value, f.glucose(g, hero.mmol) + "\u00A0" + unit, age))
        }
        DRow(stringResource(R.string.kusi_wiz_d_trend), (spokenTrend(hero.arrow) ?: "–") + " · " + if (wiz.useTrend) counted else notCounted, amber = wiz.useTrend)
        DRow(stringResource(R.string.kusi_wiz_d_iob), units(state.facts.iob) + " · " + if (wiz.useIOB) counted else notCounted, amber = !wiz.useIOB)
        DRow(stringResource(R.string.kusi_wiz_d_cob), "${wiz.currentCOB.roundToInt()}\u00A0$unitG · " + if (wiz.useCOB) counted else notCounted, amber = wiz.useCOB && wiz.currentCOB >= 1.0)
        DRow(stringResource(R.string.kusi_wiz_d_tt), if (!wiz.hasTempTarget) stringResource(R.string.kusi_wiz_d_none) else if (wiz.useTT) counted else notCounted, amber = wiz.hasTempTarget && wiz.useTT)
        DRow(stringResource(R.string.kusi_wiz_d_percent), "${wiz.percentage}\u00A0%", amber = wiz.percentage != 100)
        DRow(stringResource(R.string.kusi_wiz_d_correction), if (abs(wiz.directCorrection) < 0.005) stringResource(R.string.kusi_wiz_d_none) else signed(wiz.directCorrection), amber = abs(wiz.directCorrection) >= 0.005)
        DRow(stringResource(R.string.kusi_wiz_d_carb_time), if (wiz.carbTime == 0) stringResource(R.string.kusi_wiz_d_now) else stringResource(R.string.kusi_wiz_d_in, wiz.carbTime), amber = wiz.carbTime != 0)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.kusi_wiz_d_parts, units(wiz.insulinAfterConstraints)), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        InsulinFlowModel.parts(wiz).forEach { p -> DRow(partWord(p.kind), signed(p.insulin)) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietPill(stringResource(R.string.kusi_ins_full_calculator), null, WizardTags.FULL_CALC, onClick = onFullCalculator)
            QuietPill(stringResource(R.string.kusi_wiz_d_close), null, "calm_wiz_details_close", onClick = onClose)
        }
    }
}

// ---------------------------------------------------------------- variant C: the tape (§21.2)

/**
 * Variant C "Band": a tape under a fixed needle, a tick per step (12 dp, R2), a long tick every 5 steps (5 g, 0,25
 * units) and a number every 10 (10 g, 0,5 units), the area past a wall hatched. The tape follows the finger (drag left =
 * more), the physical direction panel 1 found unnatural at first; the − and + ends say it without a drag. No momentum
 * (R1). In this prototype the tape draws a value; its drag would be [ValueBar] with the sign turned.
 */
@Composable
internal fun TapeControl(scale: WizardScale, index: Int, editing: Boolean, onNudge: (Int) -> Unit) {
    val c = LocalCalmColors.current
    val measurer = rememberTextMeasurer()
    val accent = if (scale.mode == WizardMode.INSULIN) c.blue else c.text
    val wall = when {
        scale.maxIndex > 0 && index >= scale.maxIndex -> Wall.MAX
        index <= 0                                    -> Wall.MIN
        else                                          -> null
    }
    val stepText = if (scale.mode == WizardMode.CARBS) "1\u00A0" + stringResource(R.string.kusi_calm_unit_g) else units(scale.step)
    val labelStyle = TextStyle(color = c.text2, fontSize = 12.sp)
    Row(Modifier.fillMaxWidth().height(80.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BarEnd("−", enabled = wall != Wall.MIN, tag = WizardTags.MINUS, a11y = stringResource(R.string.kusi_wiz_minus_a11y, stepText)) { onNudge(-1) }
        val shape = RoundedCornerShape(16.dp)
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(shape)
                .background(c.surface2)
                .border(if (editing) 2.dp else 1.dp, if (editing) accent else c.hair2, shape)
                .semantics {
                    contentDescription = if (scale.mode == WizardMode.CARBS) "${index} g" else WidgetLogic.decimal(scale.value(index), 2)
                    progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..scale.maxIndex.toFloat().coerceAtLeast(1f), steps = (scale.maxIndex - 1).coerceAtLeast(0))
                    // as the bar: one TalkBack adjust = one step (X8)
                    setProgress { target ->
                        val d = sign(target - index).toInt()
                        if (d != 0) onNudge(d)
                        true
                    }
                }
                .testTag(WizardTags.TAPE)
        ) {
            Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                val pitch = ValueBarRules.DRAWN_PITCH_A_C_DP.dp.toPx()
                val cx = size.width / 2f
                val base = size.height - 30.dp.toPx()
                // in steps, the same for both modes: 5 g / 0,25 units, numbers every 10 g / 0,5 units
                val major = 5
                val labelEvery = 10
                val reach = (cx / pitch).toInt() + 1
                for (k in -reach..reach) {
                    val i = index + k
                    val x = cx + k * pitch
                    if (i < 0 || i > scale.maxIndex) {
                        // past the wall: hatched
                        drawLine(c.hair, Offset(x - pitch / 2, base), Offset(x + pitch / 2, 10.dp.toPx()), strokeWidth = 2.dp.toPx())
                        continue
                    }
                    val long = i % major == 0
                    val h = if (long) 22.dp.toPx() else 10.dp.toPx()
                    drawLine(if (long) c.text2 else c.hair2, Offset(x, base), Offset(x, base - h), strokeWidth = if (long) 2.dp.toPx() else 1.5.dp.toPx())
                    if (i % labelEvery == 0) {
                        val label = if (scale.mode == WizardMode.CARBS) "$i" else WidgetLogic.decimal(scale.value(i), 1)
                        val m = measurer.measure(label, labelStyle)
                        drawText(m, topLeft = Offset(x - m.size.width / 2f, base + 4.dp.toPx()))
                    }
                }
                // the fixed needle
                drawLine(accent, Offset(cx, 6.dp.toPx()), Offset(cx, base + 2.dp.toPx()), strokeWidth = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
        BarEnd("+", enabled = wall != Wall.MAX, tag = WizardTags.PLUS, a11y = stringResource(R.string.kusi_wiz_plus_a11y, stepText)) { onNudge(+1) }
    }
}
