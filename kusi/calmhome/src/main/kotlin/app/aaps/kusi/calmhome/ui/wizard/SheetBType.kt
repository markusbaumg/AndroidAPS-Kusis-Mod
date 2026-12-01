package app.aaps.kusi.calmhome.ui.wizard

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * KUSI: B calm's number type (CALM_WIZARD_SPEC.md §23.30), RENDER-ONLY PROTOTYPE like the sheet itself.
 *
 * The sizes, weights and the gap of B calm's number element: the number line (grams, arrow, the IE number and its unit)
 * and the quiet text under it. Only typography: what the element says, which amount it shows and every safety cue
 * (two decimals and "IE", the blue drop, the segments, the walls, the low card) stay as they are.
 */

/**
 * One type for the number element. The number line ([numberLine], at least; the IE number's own text box when it is
 * taller), [gap], the quiet text and [barGap] down to the value bar fill the same band as before the polish (§23.4,
 * §23.30): the number element's top, the bar and the dock stay where they were, so the sheet's tops and its air never
 * move with the type (the render test measures it in every compare frame). Numerals grow with the font only up to
 * 1,15 (`cappedSp`); with Compose's non-linear font scaling they end up smaller at 1,3 than at 1,0 (§23.30, open point
 * §23.26 item 11).
 *
 * [unitAlpha], [amountsQuiet], [amountWeight] and [quietLineSp] differ only between the typography compare's options
 * (`SheetBTypeOptions` in the tests), and [LocalSheetBType] exists only so the render test can swap the type for that
 * compare. The sheet itself draws [CALM] alone. Before B is wired, reduce this to T3's constants, or keep it together
 * with the compare.
 */
internal data class SheetBType(
    /** the IE number: always the biggest on the sheet */
    val heroSp: Float,
    val heroWeight: FontWeight,
    /** "IE" after the number, in the number's blue at [unitAlpha] */
    val unitSp: Float,
    val unitWeight: FontWeight,
    val unitGap: Dp,
    val unitAlpha: Float = 1f,
    /** the drop before the number and the fork before the grams */
    val dropDp: Dp,
    val forkDp: Dp,
    val gramsSp: Float,
    val gramsWeight: FontWeight,
    /** "g" after the grams */
    val gramsUnitSp: Float,
    val arrowSp: Float,
    /** the IE slot's "…" */
    val pendingSp: Float,
    /** from the number line's bottom to the quiet text */
    val gap: Dp,
    /** from the quiet text's reserved lines to the value bar */
    val barGap: Dp,
    /** on Mehr, from the quiet text to the first row (so the rows stay where they were) */
    val mehrGap: Dp,
    val numberLine: Dp,
    val numberLineLarge: Dp,
    val quietSp: Float,
    val quietLineSp: Float,
    /** the amounts in the summing line: in the quiet text2 (only their weight marks them) or in the text ink */
    val amountsQuiet: Boolean,
    val amountWeight: FontWeight
) {

    companion object {

        /**
         * §23.30, the owner's "too close, a bit bulky, a bit too big" (1 Dec): T3 of the compare sheet. The number 50 sp
         * Medium (−11 %, one weight lighter), "IE" 20 sp Medium 6 dp after it, the grams 26 sp Medium, 14 dp from the
         * number line to the quiet text (before 4), whose amounts are text2 Medium (one quiet colour, the weight marks the
         * numbers); the 10 dp it takes come from the number line (57 / 63 dp, before 64 / 70) and the gap to the bar (17,
         * before 20; on Mehr 9 to the first row, before 12).
         */
        val CALM = SheetBType(
            heroSp = 50f, heroWeight = FontWeight.Medium, unitSp = 20f, unitWeight = FontWeight.Medium, unitGap = 6.dp,
            dropDp = 26.dp, forkDp = 20.dp, gramsSp = 26f, gramsWeight = FontWeight.Medium, gramsUnitSp = 16f, arrowSp = 20f, pendingSp = 36f,
            gap = 14.dp, barGap = 17.dp, mehrGap = 9.dp, numberLine = 57.dp, numberLineLarge = 63.dp, quietSp = 14f, quietLineSp = 19f, amountsQuiet = true, amountWeight = FontWeight.Medium
        )
    }
}

/** The type B calm draws with; the render test swaps it only for its typography compare sheet */
internal val LocalSheetBType = staticCompositionLocalOf { SheetBType.CALM }
