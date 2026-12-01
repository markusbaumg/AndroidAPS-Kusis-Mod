package app.aaps.kusi.calmhome.model.wizard

import app.aaps.kusi.widget.WidgetLogic
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import kotlin.math.abs

/**
 * B calm's summing line (CALM_WIZARD_SPEC.md §23.9, X-A, V1): the reasons under the number sum to it, with units, the
 * way AAPS 4's BolusWizard computes it ([BolusWizardReference], a test-only mirror of BolusWizard.kt 208–298). Display
 * only: the number on screen is always `insulinAfterConstraints`; nothing here doses.
 */
class WizardReasonsTest {

    /** The German words of `values-de/strings_calm_wizard.xml` (kusi_wizb_term_*, _rounded, _percent, _capped) */
    private val de = object : WizardReasons.Words {
        override fun amount(x: Double): String = WidgetLogic.decimal(x, 2) + WizardReasons.NBSP + "IE"
        override fun term(t: WizardReasons.Term, amount: String): String = when (t) {
            WizardReasons.Term.CARBS      -> "$amount Essen"
            WizardReasons.Term.GLUCOSE    -> "$amount Glukose"
            WizardReasons.Term.TREND      -> "$amount Trend"
            WizardReasons.Term.COB        -> "$amount KH aktiv"
            WizardReasons.Term.MORE       -> "$amount Trend und KH aktiv"
            WizardReasons.Term.CORRECTION -> "$amount Korrektur"
            WizardReasons.Term.ACTIVE     -> "$amount aktiv"
            WizardReasons.Term.ROUNDING   -> amount
        }

        override fun activeNegative(amount: String, iob: String): String = "$amount (aktiv $iob)"
        override val rounded: String = "gerundet"
        override fun percent(p: Int): String = "× $p %"
        override fun capped(amount: String): String = "gekappt auf $amount (Max-Bolus)"
    }

    private fun plain(s: String) = s.replace(WizardReasons.NBSP, " ").replace("⁠", "")

    private val base = WizardDialogUiState(initialized = true, maxCarbs = 48, maxBolus = 6.0, bolusStep = 0.05, isf = 2.5, ic = 10.0, targetBGLow = 5.5, targetBGHigh = 5.5)

    private fun input(bg: Double, carbs: Int, bolusIob: Double, basalIob: Double, p: Int = 100, iob: Boolean = true, correction: Double = 0.0, positiveOnly: Boolean = false, cob: Double = 0.0, useCob: Boolean = false) =
        BolusWizardReference.Input(bg = bg, carbs = carbs, bolusIob = bolusIob, basalIob = basalIob, percentage = p, includeIob = iob, correction = correction, positiveIobOnly = positiveOnly, cob = cob, useCob = useCob)

    private fun state(i: BolusWizardReference.Input) = BolusWizardReference.state(base, i)

    private fun text(i: BolusWizardReference.Input): String = plain(WizardReasons.text(WizardReasons.of(state(i), i.bolusIob + i.basalIob, i.positiveIobOnly), de))

    // ---- the worked examples of §23.9, golden strings

    @Test
    fun `every row of the 23,9 table reads as the spec says`() {
        val calm = 0.90 to 0.35
        val rows = listOf(
            input(7.4, 0, calm.first, calm.second) to "0,76 IE Glukose − 1,25 IE aktiv = −0,49 IE",
            input(7.4, 45, calm.first, calm.second) to "4,50 IE Essen + 0,76 IE Glukose − 1,25 IE aktiv, gerundet",
            input(7.4, 42, calm.first, calm.second) to "4,20 IE Essen + 0,76 IE Glukose − 1,25 IE aktiv, gerundet",
            input(7.4, 48, calm.first, calm.second) to "4,80 IE Essen + 0,76 IE Glukose − 1,25 IE aktiv, gerundet",
            input(9.6, 48, 0.20, 0.0) to "4,80 IE Essen + 1,64 IE Glukose − 0,20 IE aktiv = 6,24 IE, gekappt auf 6,00 IE (Max-Bolus)",
            input(11.8, 0, calm.first, calm.second) to "2,52 IE Glukose − 1,25 IE aktiv, gerundet",
            input(7.4, 30, calm.first, calm.second, p = 80) to "(3,00 IE Essen + 0,76 IE Glukose) × 80 % − 1,25 IE aktiv, gerundet",
            input(7.4, 45, calm.first, calm.second, iob = false) to "4,50 IE Essen + 0,76 IE Glukose, gerundet",
            input(7.4, 30, -0.40, 0.0) to "3,00 IE Essen + 0,76 IE Glukose + 0,40 IE (aktiv −0,40 IE), gerundet",
            input(3.6, 15, 0.30, 0.0) to "1,50 IE Essen − 0,76 IE Glukose − 0,30 IE aktiv, gerundet",
            input(4.4, 45, calm.first, calm.second) to "4,50 IE Essen − 0,44 IE Glukose − 1,25 IE aktiv, gerundet",
            input(3.8, 45, calm.first, calm.second) to "4,50 IE Essen − 0,68 IE Glukose − 1,25 IE aktiv, gerundet",
            input(6.8, 45, calm.first, calm.second) to "4,50 IE Essen + 0,52 IE Glukose − 1,25 IE aktiv, gerundet"
        )
        rows.forEach { (i, expected) -> assertWithMessage("bg ${i.bg}, ${i.carbs} g, p ${i.percentage}").that(text(i)).isEqualTo(expected) }
    }

    @Test
    fun `the numbers behind the worked examples are BolusWizard's`() {
        val expected = listOf(
            input(7.4, 0, 0.90, 0.35) to 0.0,
            input(7.4, 45, 0.90, 0.35) to 4.00,
            input(7.4, 42, 0.90, 0.35) to 3.70,
            input(7.4, 48, 0.90, 0.35) to 4.30,
            input(9.6, 48, 0.20, 0.0) to 6.00,
            input(11.8, 0, 0.90, 0.35) to 1.25,
            input(7.4, 30, 0.90, 0.35, p = 80) to 1.75,
            input(7.4, 45, 0.90, 0.35, iob = false) to 5.25,
            input(7.4, 30, -0.40, 0.0) to 4.15,
            input(3.6, 15, 0.30, 0.0) to 0.45,
            input(4.4, 45, 0.90, 0.35) to 2.80,
            input(3.8, 45, 0.90, 0.35) to 2.55,
            input(6.8, 45, 0.90, 0.35) to 3.75
        )
        expected.forEach { (i, after) -> assertWithMessage("bg ${i.bg}, ${i.carbs} g").that(BolusWizardReference.compute(i).insulinAfterConstraints).isWithin(1e-9).of(after) }
        // the capped one: 6,24 → 6,25 → 6,00
        assertThat(BolusWizardReference.compute(input(9.6, 48, 0.20, 0.0)).total).isWithin(1e-9).of(6.25)
        // raw < 0: 0 with the carbs it covers
        assertThat(BolusWizardReference.compute(input(7.4, 0, 0.90, 0.35)).carbsEquivalent).isWithin(1e-9).of(4.9)
    }

    @Test
    fun `the phone's sign convention, positive IOB fields read as minus active`() {
        // AAPS 4: insulinFromBolusIOB and insulinFromBasalIOB hold the active insulin as positive numbers (BolusWizard.kt 244–248)
        val s = state(input(7.4, 45, 0.90, 0.35))
        assertThat(s.insulinFromBolusIOB).isWithin(1e-9).of(0.90)
        assertThat(s.insulinFromBasalIOB).isWithin(1e-9).of(0.35)
        val line = WizardReasons.of(s, 1.25)
        assertThat(plain(WizardReasons.text(line, de))).contains("− 1,25 IE aktiv")
        assertThat((line.active as WizardReasons.Active.Counted).exact).isWithin(1e-9).of(-1.25)
    }

    // ---- the X-A grid: the line sums to the hero

    private data class Case(val p: Int, val iob: Double, val useIob: Boolean, val correction: Double, val carbs: Int, val bg: Double, val positiveOnly: Boolean = false)

    private fun grid(): List<Case> = buildList {
        for (p in listOf(70, 100, 120)) for (iob in listOf(-0.40, 0.0, 1.25)) for (useIob in listOf(true, false)) for (corr in listOf(0.0, 0.50)) {
            add(Case(p, iob, useIob, corr, 45, 7.4))
        }
        // the cap, raw < 0 and positive-IOB-only
        add(Case(100, 0.20, true, 0.0, 48, 9.6))
        add(Case(120, 0.0, true, 0.50, 48, 11.8))
        add(Case(100, 1.25, true, 0.0, 0, 7.4))
        add(Case(70, 1.25, true, 0.0, 10, 5.0))
        add(Case(100, -0.40, true, 0.0, 30, 7.4, positiveOnly = true))
        add(Case(100, 1.25, true, 0.0, 30, 7.4, positiveOnly = true))
    }

    @Test
    fun `the X-A grid sums to the number on screen, with units`() {
        grid().forEach { c ->
            val i = input(c.bg, c.carbs, c.iob, 0.0, p = c.p, iob = c.useIob, correction = c.correction, positiveOnly = c.positiveOnly)
            val ref = BolusWizardReference.compute(i)
            val s = state(i)
            val line = WizardReasons.of(s, c.iob, c.positiveOnly)
            val what = "case $c"
            // (a) the exact terms sum to BolusWizard's raw total
            assertWithMessage("$what raw").that(line.raw).isWithin(1e-9).of(ref.raw)
            val exactShown = line.scaled.sumOf { it.exact } * c.p / 100.0 + ((line.active as? WizardReasons.Active.Counted)?.exact ?: 0.0) + (line.correction?.exact ?: 0.0)
            assertWithMessage("$what exact terms").that(exactShown).isWithin(0.005 * 4).of(ref.raw)
            // (b) Σ shown + rounding = totalInsulin, and the rounding is a rounding (a dropped term would break it)
            if (ref.raw >= 0.0) {
                assertWithMessage("$what shown + rounding").that(line.shownSum + line.rounding).isWithin(1e-9).of(s.totalInsulin)
                val terms = line.scaled.size + (if (line.correction != null) 1 else 0) + (if (line.activeShown != null) 1 else 0)
                assertWithMessage("$what rounding size").that(abs(line.rounding)).isAtMost(s.bolusStep / 2 + 0.005 * terms + 1e-9)
            }
            // (c) the number on screen is AAPS's insulinAfterConstraints
            val slot = IeSlot.of(c.carbs, touching = false, settled = true, resultCarbs = s.carbs, insulin = s.insulinAfterConstraints, sensorMissing = false, withoutGlucose = false,
                resultGlucoseAt = 61_000L, shownGlucoseAt = 61_000L)
            val shown = when (slot) {
                is IeSlot.Number     -> slot.insulin
                is IeSlot.Correction -> slot.insulin
                else                 -> 0.0
            }
            assertWithMessage("$what number").that(shown).isWithin(1e-9).of(ref.insulinAfterConstraints)
            // (d) "gekappt" exactly when the cap changed the total
            val t = plain(WizardReasons.text(line, de))
            assertWithMessage("$what capped: $t").that(t.contains("gekappt")).isEqualTo(abs(ref.insulinAfterConstraints - ref.total) >= 0.005)
            if (t.contains("gekappt")) assertWithMessage("$what capped amount").that(t).contains("gekappt auf ${WidgetLogic.decimal(ref.insulinAfterConstraints, 2)} IE")
            // (e) raw < 0: "= raw" and the carbs the active insulin covers
            if (ref.raw < 0.0) {
                assertWithMessage("$what negative: $t").that(t).endsWith("= −" + WidgetLogic.decimal(WizardReasons.round2(abs(line.shownSum)), 2) + " IE")
                assertWithMessage("$what carbs equivalent").that(line.carbsEquivalent).isWithin(1e-9).of(-ref.raw * 10.0)
            }
            // the active insulin is in the line exactly when it is counted, and never as a 0
            val counted = c.useIob && !(c.positiveOnly && c.iob < 0.0) && abs(c.iob) >= 0.005
            assertWithMessage("$what active in line: $t").that(t.contains("aktiv")).isEqualTo(counted)
            // every amount has two decimals and the unit
            Regex("(\\d+(?:,\\d+)?) IE").findAll(t).forEach { m -> assertWithMessage("$what format ${m.value}").that(m.groupValues[1]).matches("\\d+,\\d\\d") }
            // None ending: the shown terms are the number
            if (line.ending == WizardReasons.Ending.None && !line.isEmpty) assertWithMessage("$what plain sum").that(line.shownSum).isWithin(0.005).of(ref.insulinAfterConstraints)
        }
    }

    @Test
    fun `positive IOB only with a negative IOB is not counted, said as such`() {
        val line = WizardReasons.of(state(input(7.4, 30, -0.40, 0.0, positiveOnly = true)), -0.40, positiveIobOnly = true)
        assertThat(line.active).isInstanceOf(WizardReasons.Active.NotCounted::class.java)
        assertThat(line.iobInLine).isFalse()
        val q = QuietText.carbs(IeSlot.Number(3.75), line, hasLastBolus = true, coversHero = false)
        assertThat(q.facts).contains(QuietText.Fact.IOB_NOT_COUNTED)
        assertThat(q.iobMentions).isEqualTo(1)
    }

    @Test
    fun `trend and active carbs merge into one term only when both are there`() {
        val both = BolusWizardReference.state(base, input(7.4, 45, 0.90, 0.35, cob = 30.0, useCob = true).copy(insulinFromTrend = 0.24))
        assertThat(plain(WizardReasons.text(WizardReasons.of(both, 1.25), de))).contains("+ 3,24 IE Trend und KH aktiv")
        val cobOnly = BolusWizardReference.state(base, input(7.4, 45, 0.90, 0.35, cob = 30.0, useCob = true))
        assertThat(plain(WizardReasons.text(WizardReasons.of(cobOnly, 1.25), de))).contains("+ 3,00 IE KH aktiv")
        // Details keeps them apart and its rows sum to the result
        val rows = WizardReasons.details(WizardReasons.of(both, 1.25), both)
        assertThat(rows.map { it.term }).containsAtLeast(WizardReasons.Term.TREND, WizardReasons.Term.COB)
        assertThat(rows.sumOf { it.value }).isWithin(1e-9).of(both.totalInsulin)
    }

    @Test
    fun `Details rows sum to the result for every grid case`() {
        grid().forEach { c ->
            val i = input(c.bg, c.carbs, c.iob, 0.0, p = c.p, iob = c.useIob, correction = c.correction, positiveOnly = c.positiveOnly)
            val s = state(i)
            val line = WizardReasons.of(s, c.iob, c.positiveOnly)
            if (line.raw < 0.0) return@forEach
            val rows = WizardReasons.details(line, s)
            val scaled = rows.filter { it.term in setOf(WizardReasons.Term.CARBS, WizardReasons.Term.GLUCOSE, WizardReasons.Term.TREND, WizardReasons.Term.COB) }.sumOf { it.value }
            val rest = rows.filter { it.term !in setOf(WizardReasons.Term.CARBS, WizardReasons.Term.GLUCOSE, WizardReasons.Term.TREND, WizardReasons.Term.COB) }.sumOf { it.value }
            // with a percentage the rows sum against the subtotal as shown, two decimals (§23.29 N2)
            val subtotal = line.percent?.let { WizardReasons.detailsSubtotal(scaled, it) } ?: scaled
            assertWithMessage("case $c").that(subtotal + rest).isWithin(1e-9).of(s.totalInsulin)
            // every number on the page has two decimals, so the sum can be read
            rows.forEach { r -> assertWithMessage("case $c ${r.term}").that(r.value * 100).isWithin(1e-6).of(Math.round(r.value * 100).toDouble()) }
        }
    }

    @Test
    fun `the hero has two decimals and the unit, and 0,50 is never 5,00`() {
        listOf(0.5 to "0,50", 5.0 to "5,00", 0.45 to "0,45", 6.0 to "6,00", 4.0 to "4,00", 0.05 to "0,05").forEach { (x, s) ->
            assertThat(WidgetLogic.decimal(x, 2)).isEqualTo(s)
            assertThat(plain(de.amount(x))).isEqualTo("$s IE")
        }
        // the magnitude cue: the gauge's segments differ, not only the digits
        assertThat(MagnitudePips.fills(0.5, 6.0).sum()).isWithin(1e-6f).of(0.5f)
        assertThat(MagnitudePips.fills(5.0, 6.0).sum()).isWithin(1e-6f).of(5.0f)
        assertThat(MagnitudePips.nearMax(5.0, 6.0)).isTrue()
        assertThat(MagnitudePips.nearMax(0.5, 6.0)).isFalse()
    }
}
