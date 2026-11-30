package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Calm home's scale in one place (redesign 29 Nov 2026, SCALE_REVIEW §5, BRIEF §4). Build 1602 sat one accessibility
 * step up (its sizes were a normal scale × 1,3, the number 128 dp); this is the normal scale. Users who need larger text
 * get it from the phone's font size (sp grows up to [MAX_FONT_SCALE]); the number is in dp and does not grow.
 *
 * Five text sizes and nothing else on the home screen: [HERO] (dp), [VALUE], [TITLE], [BODY], [CAPTION]. Weights: 600
 * only for numbers and button or verb labels, 700 only for the state pills and the URGENT banner title, the number 500.
 * Display only.
 */
object CalmType {

    /** The glucose number only: fixed dp, never sp (decision B), weight 500, tracking −1,5 %, tabular figures */
    val HERO: Dp = 64.dp

    /** The number with an URGENT banner, stale, or frozen */
    val HERO_COMPACT: Dp = 56.dp

    /** Only the URGENT LOW block's number goes to 72 dp (BRIEF §3 #3, D/SPEC R2.2 #9): block, number and pill are one object */
    val HERO_URGENT: Dp = 72.dp

    val HERO_WEIGHT = FontWeight.Medium
    val HERO_TRACKING: TextUnit = (-0.015).em
    const val TABULAR = "tnum"

    /** The trend arrow's box: 0,42 × the number */
    const val ARROW_SHARE = 0.42f

    /** The arrow's stroke: this share of its box, about the digits' stem at weight 500 (D: 2,9 dp at 64 dp), round caps */
    const val ARROW_STROKE_SHARE = 0.11f

    /** Fact values (active insulin, target, TT value) */
    val VALUE: TextUnit = 20.sp
    val VALUE_LINE: TextUnit = 24.sp

    /** Button labels, capsule values, row and banner titles, verbs, the transient range label */
    val TITLE: TextUnit = 15.sp
    val TITLE_LINE: TextUnit = 20.sp

    /** Fact labels, last bolus, row sub-lines, the loop line, Full AAPS, More, notes, the state word, "8 min ago" */
    val BODY: TextUnit = 13.sp
    val BODY_LINE: TextUnit = 18.sp

    /** Capsule labels, "left", units of 15 sp values, button sub-lines, curve labels, the settled range caption */
    val CAPTION: TextUnit = 11.sp
    val CAPTION_LINE: TextUnit = 14.sp

    /** A unit after a [VALUE] ("0,85 U"): one step down, [BODY] */
    val UNIT_OF_VALUE = (13f / 20f).em

    /** "left" after a 15 sp capsule value: [CAPTION] */
    val SUFFIX_OF_TITLE = (11f / 15f).em

    /** State pills (LOW, URGENT LOW, NO DATA, …): body size, caps, 700, +6 % tracking */
    val PILL_TRACKING: TextUnit = 0.06.em

    val caption = TextStyle(fontSize = CAPTION, lineHeight = CAPTION_LINE, fontWeight = FontWeight.Medium)
}

/**
 * Sizes of the components, on the 4 dp base and 8 dp rhythm (4 · 8 · 12 · 16 · 24 · 32 · 48). Touch targets stay at
 * least [TOUCH] as hit area; the drawn size may be smaller (SCALE_REVIEW §4.3).
 */
object CalmSize {

    /** Every control's hit area */
    val TOUCH: Dp = 48.dp

    /** The screen gutter */
    val GUTTER: Dp = 20.dp

    /** Above row 1 */
    val TOP_GAP: Dp = 8.dp

    /** Between the zones (row 1 → number zone → curve → context → facts) */
    val ZONE_GAP: Dp = 24.dp

    /** Inside a zone (facts → buttons) */
    val IN_ZONE_GAP: Dp = 16.dp

    // ---- row 1
    /** The capsule is drawn 44 dp tall inside a 48 dp row (each segment is a 48 dp target) */
    val CAPSULE: Dp = 44.dp
    val CAPSULE_RADIUS: Dp = 22.dp
    val CAPSULE_DIVIDER: Dp = 24.dp
    val LOOP_GLYPH: Dp = 12.dp
    val SEGMENT_PAD: Dp = 10.dp

    /** A segment with an action in red (R1): a 12 dp chevron after its value, 2 dp from it, in the value's colour */
    val SEGMENT_CHEVRON: Dp = 12.dp
    val SEGMENT_CHEVRON_GAP: Dp = 2.dp

    /** The capsule's ends: room between its round ends and the first and last segment */
    val CAPSULE_END: Dp = 8.dp

    /** Quiet chips (the notes chip, More's curve choice): radius 16 */
    val CHIP_RADIUS: Dp = 16.dp
    val CHEVRON: Dp = 16.dp

    // ---- the bottom row: Full AAPS and More, the add-on pair (distinct designs, 29 Nov 2026)
    /**
     * Full AAPS and More: the same pill, 32 dp drawn in the 48 dp row (the notes chip's height), radius 16, icon 16 dp,
     * 6 dp to the label. Review 1609: the 36 dp pill ended flush on the navigation bar; 32 dp keeps 12 dp under Insulin
     * and Target and 4 dp over the screen's edge without taking a dp from the middle (the tightest frames need it)
     */
    val PAIR_CHIP: Dp = 32.dp
    val PAIR_CHIP_RADIUS: Dp = 16.dp
    val PAIR_ICON: Dp = 16.dp
    val PAIR_ICON_GAP: Dp = 6.dp
    val PAIR_PAD_START: Dp = 12.dp
    val PAIR_PAD_END: Dp = 14.dp

    /** Both chips take the wider one's width, at least this (fit level 0) */
    val PAIR_MIN_WIDTH: Dp = 104.dp

    /** Between the pair and the centre group (notes chip, pump activity), and inside the centre group */
    val PAIR_GAP: Dp = 8.dp

    /** The IMPORTANT notes chip's leading "!" (N3: a shape, not colour alone), 4 dp to its text */
    val NOTES_GLYPH: Dp = 14.dp
    val NOTES_GLYPH_GAP: Dp = 4.dp
    val NOTES_PAD: Dp = 12.dp

    // ---- thumb zone
    /** Insulin and Target */
    val BUTTON: Dp = 56.dp
    val BUTTON_RADIUS: Dp = 16.dp
    val BUTTON_ICON: Dp = 20.dp
    val BUTTON_GAP: Dp = 12.dp

    /** The notes chip: drawn 32 dp, touched 48 dp */
    val TEXT_BUTTON: Dp = 32.dp

    /** The bottom row under the buttons (Full AAPS, the notes chip, pump activity, More): its 48 dp targets */
    val DOCK: Dp = 48.dp

    /** Between the segments of a segmented choice (More → Curve 3 h / 12 h / 24 h) */
    val SEGMENT_GAP: Dp = 8.dp

    // ---- context row and URGENT banner (abnormal states stay loud by shape and words, not by size)
    val ROW_MIN: Dp = 56.dp
    val ROW_RADIUS: Dp = 16.dp
    val ROW_PAD: Dp = 12.dp
    val ROW_TILE: Dp = 32.dp
    val ROW_TILE_RADIUS: Dp = 10.dp
    val ROW_ICON: Dp = 20.dp

    /** Row verbs: 40 dp drawn, 48 dp touched */
    val VERB: Dp = 40.dp
    val VERB_RADIUS: Dp = 12.dp

    /** Stop stays 48 dp drawn, filled (a safety verb) */
    val STOP: Dp = 48.dp

    /** State pills */
    val PILL_RADIUS: Dp = 8.dp

    // ---- the number zone
    /** LOW tile: 2 dp vermilion edge, radius 16, padding 16 / 4 */
    val LOW_TILE_RADIUS: Dp = 16.dp
    val LOW_TILE_PAD_H: Dp = 16.dp
    val LOW_TILE_PAD_V: Dp = 4.dp

    /** URGENT LOW block: filled, 2 dp edge, radius 16, padding 20 / 6 */
    val URGENT_BLOCK_PAD_H: Dp = 20.dp
    val URGENT_BLOCK_PAD_V: Dp = 6.dp

    /** The gap between the number and its arrow's box (the glyph sits about 11 dp from the digits, as in D) */
    val ARROW_GAP: Dp = 5.dp

    /** The URGENT LOW pill inside its block, under the number */
    val URGENT_PILL_GAP: Dp = 4.dp

    /** State pills: padding inside the outline or fill */
    val PILL_PAD_H: Dp = 8.dp
    val PILL_PAD_V: Dp = 2.dp

    /** The struck number's strike */
    val STRIKE: Dp = 3.dp
}
