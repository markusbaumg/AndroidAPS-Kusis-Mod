package app.aaps.kusi.calmhome.ui.wizard

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The typography compare of B calm's number element (CALM_WIZARD_SPEC.md §23.30, renders/compare_B2_typography.webp):
 * "heute" (commit 7a03ec492c) and the three options the owner's "the text is a bit close to the bolus unit, a bit
 * bulky, blocky, a bit too big" was answered with. [SheetBType.CALM] is the one chosen (T3). Every option fills the same
 * band as "heute" (number line, gap, quiet text and the gap to the bar), so the number element's top, the bar and the
 * sheet's tops stay where they were (the render test checks it frame by frame). The number's text box is 1,17 × its
 * size (Roboto's ascent + descent), so a number line under that box is the box: [SheetBType.numberLine] is set 1,5 dp
 * under it, as before (64 under 65,5). Synthetic renders only.
 */
internal object SheetBTypeOptions {

    /** before the polish: 56 sp SemiBold, "IE" 22 sp SemiBold 4 dp after it, grams 30 sp SemiBold, 4 dp to the quiet text (20 to the bar), its amounts in text ink */
    val HEUTE = SheetBType(
        heroSp = 56f, heroWeight = FontWeight.SemiBold, unitSp = 22f, unitWeight = FontWeight.SemiBold, unitGap = 4.dp,
        dropDp = 30.dp, forkDp = 22.dp, gramsSp = 30f, gramsWeight = FontWeight.SemiBold, gramsUnitSp = 18f, arrowSp = 22f, pendingSp = 40f,
        gap = 4.dp, barGap = 20.dp, mehrGap = 12.dp, numberLine = 64.dp, numberLineLarge = 70.dp, quietSp = 14f, quietLineSp = 19f, amountsQuiet = false, amountWeight = FontWeight.Normal
    )

    /** T1 "leichter": 48 sp Medium, "IE" 20 sp Normal 6 dp after it, grams 26 sp Medium, 12 dp to the quiet text, one colour (text2) with Medium amounts */
    val T1 = SheetBType(
        heroSp = 48f, heroWeight = FontWeight.Medium, unitSp = 20f, unitWeight = FontWeight.Normal, unitGap = 6.dp,
        dropDp = 26.dp, forkDp = 20.dp, gramsSp = 26f, gramsWeight = FontWeight.Medium, gramsUnitSp = 16f, arrowSp = 20f, pendingSp = 36f,
        gap = 12.dp, barGap = 21.25.dp, mehrGap = 13.25.dp, numberLine = 54.75.dp, numberLineLarge = 60.75.dp, quietSp = 14f, quietLineSp = 19f, amountsQuiet = true, amountWeight = FontWeight.Medium
    )

    /** T2 "luftig": 44 sp Normal, "IE" 18 sp Normal in a softer blue (75 %), grams 24 sp Normal, 16 dp to the quiet text, 14 / 20 sp all text2 */
    val T2 = SheetBType(
        heroSp = 44f, heroWeight = FontWeight.Normal, unitSp = 18f, unitWeight = FontWeight.Normal, unitGap = 6.dp, unitAlpha = 0.75f,
        dropDp = 24.dp, forkDp = 20.dp, gramsSp = 24f, gramsWeight = FontWeight.Normal, gramsUnitSp = 16f, arrowSp = 20f, pendingSp = 34f,
        gap = 16.dp, barGap = 20.dp, mehrGap = 12.dp, numberLine = 50.dp, numberLineLarge = 56.dp, quietSp = 14f, quietLineSp = 20f, amountsQuiet = true, amountWeight = FontWeight.Normal
    )

    /** T3 "ruhig": 50 sp Medium, "IE" 20 sp Medium 6 dp after it, grams 26 sp Medium, 14 dp to the quiet text (17 to the bar), one colour (text2) with Medium amounts */
    val T3 = SheetBType(
        heroSp = 50f, heroWeight = FontWeight.Medium, unitSp = 20f, unitWeight = FontWeight.Medium, unitGap = 6.dp,
        dropDp = 26.dp, forkDp = 20.dp, gramsSp = 26f, gramsWeight = FontWeight.Medium, gramsUnitSp = 16f, arrowSp = 20f, pendingSp = 36f,
        gap = 14.dp, barGap = 17.dp, mehrGap = 9.dp, numberLine = 57.dp, numberLineLarge = 63.dp, quietSp = 14f, quietLineSp = 19f, amountsQuiet = true, amountWeight = FontWeight.Medium
    )

    /** the panels of the compare sheet, in order */
    val ALL = listOf("heute" to HEUTE, "T1" to T1, "T2" to T2, "T3" to T3)

    /** the chosen option, the one the sheet draws with */
    const val CHOSEN = "T3"
}
