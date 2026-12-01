package app.aaps.kusi.calmhome.model.wizard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.calmhome.ui.CalmColors
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.wizard.SheetBColors
import app.aaps.kusi.calmhome.ui.wizard.SheetBHost
import app.aaps.kusi.calmhome.ui.wizard.WizardAction
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import kotlin.math.max
import kotlin.math.min

/**
 * B calm's rules (CALM_WIZARD_SPEC.md §23): the opening tab, where the sheet sits (§23.5), the start words, the IE slot
 * ("no stale value while settling"), the one quiet text (the active insulin exactly once), the helper's priority (walls
 * with words), the dock matrix ("Nur KH" strong in a low, never a lock), the role-change lockout and the Mehr rows.
 * Render-only prototype: nothing here doses; the only path to insulin stays "… prüfen" → S6 confirm → hold.
 */
class SheetBRulesTest {

    private val carbs = WizardScale.carbs(48)
    private val insulin = WizardScale.insulin(maxBolus = 6.0, bolusStep = 0.05)
    private val offered = QuickAmountRules.State.Offered(listOf(QuickAmountRules.Pill(0.5, 0.5, false), QuickAmountRules.Pill(1.0, 1.0, false)))

    // ---- opening (owner, 1 Dec)

    @Test
    fun `a tap opens Kohlenhydrate, the long press opens Insulin`() {
        assertThat(SheetBOpening.tab(SheetBEntry.TAP)).isEqualTo(WizardMode.CARBS)
        assertThat(SheetBOpening.tab(SheetBEntry.LONG_PRESS)).isEqualTo(WizardMode.INSULIN)
    }

    // ---- geometry (§23.5)

    private data class Row(val h: Float, val font: Float, val heroBottom: Float, val top: Float, val height: Float, val air: Float)

    @Test
    fun `the sheet sits under the whole hero, the table of 23,5`() {
        listOf(
            Row(776f, 1.0f, 251f, 264f, 512f, 119f),
            Row(745f, 1.0f, 251f, 264f, 481f, 88f),
            Row(776f, 1.3f, 275f, 288f, 488f, 60f),
            Row(745f, 1.3f, 274.5f, 288f, 457f, 29f),
            Row(836f, 1.0f, 251f, 307f, 529f, 136f)
        ).forEach { r ->
            val b = SheetBGeometry.bands(r.font)
            val p = SheetBGeometry.place(r.h, r.heroBottom, 51f, b, needed = 0f)
            assertWithMessage("$r top").that(p.top).isEqualTo(r.top)
            assertWithMessage("$r full").that(p.full).isFalse()
            assertWithMessage("$r height").that(r.h - p.top).isEqualTo(r.height)
            assertWithMessage("$r air").that(SheetBGeometry.air(r.h, p.top, b)).isEqualTo(r.air)
            // never cuts the number: the top is at least 12 dp under the hero
            assertWithMessage("$r gap").that(p.top).isAtLeast(r.heroBottom + SheetBGeometry.HERO_GAP)
            // the calm top is on the 4 dp grid (the air cap's top, H − bands − AIR_MAX, is not: 307 at 412 × 836)
            assertWithMessage("$r grid").that(SheetBGeometry.snap(r.heroBottom + SheetBGeometry.HERO_GAP) % SheetBGeometry.GRID).isEqualTo(0f)
        }
    }

    @Test
    fun `nothing of the home is half-sliced, the sheet covers the block under the hero whole`() {
        val b = SheetBGeometry.bands(1f)
        // the curve starts 9,5 dp under the hero: the sheet starts at its top on the grid, still under the whole hero
        assertThat(SheetBGeometry.calmTop(776f, 284f, b, belowHeroTop = 293.5f)).isEqualTo(292f)
        // a compact hero (an old value): the air cap would leave 70 dp of the curve showing; the sheet covers it
        assertThat(SheetBGeometry.calmTop(776f, 166f, b)).isEqualTo(247f)
        assertThat(SheetBGeometry.calmTop(776f, 166f, b, belowHeroTop = 177.5f)).isEqualTo(176f)
        // a block that starts under the calm top is covered anyway: no change
        assertThat(SheetBGeometry.calmTop(776f, 251f, b, belowHeroTop = 300f)).isEqualTo(264f)
        // the hero always wins: a block inside the hero's 4 dp does not push the sheet over the number
        assertThat(SheetBGeometry.calmTop(776f, 284f, b, belowHeroTop = 283f)).isEqualTo(284f)
    }

    @Test
    fun `a state that needs more room goes full height, 8 dp under the capsule`() {
        val b = SheetBGeometry.bands(1f)
        val calm = SheetBGeometry.place(776f, 251f, 51f, b, needed = 0f)
        val full = SheetBGeometry.place(776f, 251f, 51f, b, needed = 776f - 264f + 40f)
        assertThat(full).isEqualTo(SheetBGeometry.Placement(59f, true))
        assertThat(SheetBGeometry.place(776f, 275f, 75f, SheetBGeometry.bands(1.3f), needed = 9999f).top).isEqualTo(83f)
        // every user page is full height
        SheetBPage.entries.filter { it != SheetBPage.MAIN }.forEach { assertThat(SheetBGeometry.place(776f, 251f, 51f, b, 0f, it).full).isTrue() }
        // grow only: a smaller wish does not shrink it; leaving a page is the one way back
        assertThat(SheetBGeometry.next(full, calm, leavingPage = false)).isEqualTo(full)
        assertThat(SheetBGeometry.next(calm, full, leavingPage = false)).isEqualTo(full)
        assertThat(SheetBGeometry.next(full, calm, leavingPage = true)).isEqualTo(calm)
        // which cue fits the calm air (99 dp at 776/1,0, 9 dp at 745/1,3)
        assertThat(SheetBGeometry.cueFits(85f, 119f)).isTrue()
        assertThat(SheetBGeometry.cueFits(85f, 29f)).isFalse()
        assertThat(SheetBGeometry.cueFits(0f, 29f)).isTrue()
    }

    /**
     * V2: the capsule's values (its main ink, `text`) keep at least 4,5 : 1 under the 37 % scrim. Its quiet words
     * (`text2`, the suffixes) drop to 3,3 … 4,75 : 1 under it (they are ≥ 6,8 : 1 without it); they are asserted at
     * ≥ 3 : 1, and the scrim's strength is an open point for the owner (CALM_WIZARD_SPEC.md §23.28).
     */
    @Test
    fun `the scrim keeps the capsule readable, at least 4,5 to 1, in dark, light and night`() {
        fun contrast(a: Color, b: Color): Double {
            val la = a.luminance() + 0.05
            val lb = b.luminance() + 0.05
            return (max(la, lb) / min(la, lb)).toDouble()
        }
        val palettes: List<Pair<String, CalmColors>> = listOf("dark" to CalmPalette.Dark, "light" to CalmPalette.Light, "night" to CalmPalette.pick(appDark = false, darkAtNight = true, hourOfDay = 3))
        palettes.forEach { (name, c) ->
            val scrim = SheetBColors.scrim(c)
            assertWithMessage("$name scrim alpha").that(scrim.alpha).isWithin(0.005f).of(SheetBColors.SCRIM_ALPHA)
            listOf(c.bg, c.surface, c.surface2).forEach { back ->
                val behind = scrim.compositeOver(back)
                assertWithMessage("$name text on $back").that(contrast(scrim.compositeOver(c.text), behind)).isAtLeast(4.5)
                assertWithMessage("$name text2 on $back").that(contrast(scrim.compositeOver(c.text2), behind)).isAtLeast(3.0)
            }
        }
    }

    // ---- start words (§23.10)

    @Test
    fun `start words, no dead word, insulin exactly today's quick amounts`() {
        assertThat(QuickWords.carbs(carbs).map { it.index }).containsExactly(15, 30, 45).inOrder()
        // a 40 g max carbs drops the 45 g word (no dead word)
        assertThat(QuickWords.carbs(WizardScale.carbs(40)).map { it.index }).containsExactly(15, 30).inOrder()
        assertThat(QuickWords.insulin(offered, insulin).map { it.amount }).containsExactly(0.5, 1.0).inOrder()
        assertThat(QuickWords.insulin(offered, insulin).map { it.index }).containsExactly(10, 20).inOrder()
        // a quick amount above the max bolus is not a word
        assertThat(QuickWords.insulin(offered, WizardScale.insulin(0.8, 0.05)).map { it.amount }).containsExactly(0.5)
        // quick off: no words, the helper says why
        val off = QuickAmountRules.State.Disabled(QuickAmountRules.Off.FallingFast)
        assertThat(QuickWords.insulin(off, insulin)).isEmpty()
        assertThat(QuickWords.insulinOff(off)).isEqualTo(QuickAmountRules.Off.FallingFast)
        assertThat(SheetBHelper.of(insulin, 0, off, SheetBPage.MAIN)).isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.FallingFast))
        // the words show only with the finger up, at 0 or at a word's value
        val w = QuickWords.carbs(carbs)
        assertThat(QuickWords.visible(w, 0, touching = false)).isTrue()
        assertThat(QuickWords.visible(w, 45, touching = false)).isTrue()
        assertThat(QuickWords.visible(w, 42, touching = false)).isFalse()
        assertThat(QuickWords.visible(w, 45, touching = true)).isFalse()
        assertThat(QuickWords.chosen(w, 45)?.index).isEqualTo(45)
        assertThat(QuickWords.chosen(w, 0)).isNull()
    }

    // ---- the IE slot: no stale value while settling (§23.8)

    @Test
    fun `the IE slot never shows a number for other grams, a moving value or an older glucose`() {
        fun slot(grams: Int, touching: Boolean = false, settled: Boolean = true, resultCarbs: Int? = grams, insulin: Double = 4.0, missing: Boolean = false, without: Boolean = false, at: Long? = null, shown: Long? = null) =
            IeSlot.of(grams, touching, settled, resultCarbs, insulin, missing, without, at, shown)
        assertThat(slot(45)).isEqualTo(IeSlot.Number(4.0))
        // the finger is on, or the value has not settled: "…"
        assertThat(slot(42, touching = true, resultCarbs = 45)).isEqualTo(IeSlot.Pending)
        assertThat(slot(42, settled = false, resultCarbs = 45)).isEqualTo(IeSlot.Pending)
        // the result is for other grams (the old number is never shown)
        assertThat(slot(42, resultCarbs = 45)).isEqualTo(IeSlot.Pending)
        assertThat(slot(42, resultCarbs = null)).isEqualTo(IeSlot.Pending)
        // a new glucose arrived while open: the result for the old one is pending
        assertThat(slot(45, at = 1_000L, shown = 61_000L)).isEqualTo(IeSlot.Pending)
        assertThat(slot(45, at = 61_000L, shown = 61_000L)).isEqualTo(IeSlot.Number(4.0))
        // old or missing glucose: words, never a number
        assertThat(slot(45, missing = true)).isEqualTo(IeSlot.NeedGlucose)
        assertThat(slot(45, missing = true, without = true)).isEqualTo(IeSlot.Number(4.0))
        // 0 g: a correction in words, or nothing needed
        assertThat(slot(0, insulin = 1.25)).isEqualTo(IeSlot.Correction(1.25))
        assertThat(slot(0, insulin = 0.0)).isEqualTo(IeSlot.NoneNeeded)
        assertThat(slot(45, insulin = 0.0)).isEqualTo(IeSlot.NoneNeeded)
    }

    @Test
    fun `while settling the dock never offers a stale amount`() {
        val pending = SheetBDock.of(WizardMode.CARBS, carbs, 42, touching = false, settled = true, slot = IeSlot.Pending, low = false, glucoseMissing = false)
        assertThat(pending.label).isEqualTo(SheetBDock.Label.Wait)
        assertThat(pending.enabled).isFalse()
        assertThat(pending.handOff).isEqualTo(WizardHandOff.Nothing)
        val touching = SheetBDock.of(WizardMode.CARBS, carbs, 42, touching = true, settled = false, slot = IeSlot.Pending, low = false, glucoseMissing = false)
        assertThat(touching.label).isEqualTo(SheetBDock.Label.LetGo)
        assertThat(touching.enabled).isFalse()
        val insulinMoving = SheetBDock.of(WizardMode.INSULIN, insulin, 27, touching = false, settled = false, slot = null, low = false, glucoseMissing = false)
        assertThat(insulinMoving.enabled).isFalse()
        assertThat(insulinMoving.handOff).isEqualTo(WizardHandOff.Nothing)
    }

    // ---- the quiet text: the active insulin exactly once (§23.8)

    @Test
    fun `the active insulin is said exactly once in every state, the last bolus always`() {
        val counted = WizardReasons.Line(
            scaled = listOf(WizardReasons.Shown(WizardReasons.Term.CARBS, 4.5)), percent = null, scaledResult = null, correction = null,
            active = WizardReasons.Active.Counted(-1.25, 0.9, 0.35), raw = 3.25, total = 3.25, after = 3.25, carbsEquivalent = 0.0, ic = 10.0, bolusStep = 0.05
        )
        val notCounted = counted.copy(active = WizardReasons.Active.NotCounted(1.25), raw = 4.5, total = 4.5, after = 4.5)
        val slots = listOf(IeSlot.Pending, IeSlot.Number(3.25), IeSlot.NoneNeeded, IeSlot.Correction(1.25), IeSlot.NeedGlucose)
        for (slot in slots) for (line in listOf(counted, notCounted, null)) for (last in listOf(true, false)) for (covers in listOf(true, false)) {
            val q = QuietText.carbs(slot, line, last, covers)
            assertWithMessage("$slot $line").that(q.iobMentions).isEqualTo(1)
            assertWithMessage("$slot last bolus").that(q.facts.count { it == QuietText.Fact.LAST_BOLUS || it == QuietText.Fact.NO_BOLUS }).isEqualTo(1)
            assertWithMessage("$slot glucose").that(q.facts.contains(QuietText.Fact.GLUCOSE)).isEqualTo(covers)
            // the sum only for the calculator's answer for exactly these grams
            if (slot == IeSlot.Pending || slot == IeSlot.NeedGlucose) assertWithMessage("$slot sum").that(q.reasons).isEqualTo(QuietText.Reasons.None)
        }
        for (calc in listOf(QuietText.CalcNow.NoInsulin, QuietText.CalcNow.Amount(1.25), QuietText.CalcNow.NeedGlucose, QuietText.CalcNow.Pending)) {
            assertThat(QuietText.insulin(calc, hasLastBolus = true, coversHero = false).iobMentions).isEqualTo(1)
        }
    }

    // ---- the helper: walls come with words (§23.11)

    @Test
    fun `the helper, a wall always has words, then near max, then the range in Genau, then quick off`() {
        val off = QuickAmountRules.State.Disabled(QuickAmountRules.Off.FallingFast)
        assertThat(SheetBHelper.of(carbs, 48, offered, SheetBPage.MAIN)).isEqualTo(SheetBHelper.Wall(WizardMode.CARBS))
        assertThat(SheetBHelper.of(insulin, 120, off, SheetBPage.MAIN)).isEqualTo(SheetBHelper.Wall(WizardMode.INSULIN))
        assertThat(SheetBHelper.of(insulin, 120, offered, SheetBPage.EXACT)).isEqualTo(SheetBHelper.Wall(WizardMode.INSULIN))
        assertThat(SheetBHelper.of(insulin, 100, off, SheetBPage.MAIN)).isEqualTo(SheetBHelper.NearMax)
        assertThat(SheetBHelper.of(carbs, 42, offered, SheetBPage.EXACT)).isEqualTo(SheetBHelper.Range(WizardMode.CARBS))
        assertThat(SheetBHelper.of(insulin, 20, off, SheetBPage.MAIN)).isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.FallingFast))
        // the calm state: nothing
        assertThat(SheetBHelper.of(carbs, 45, offered, SheetBPage.MAIN)).isNull()
        assertThat(SheetBHelper.of(insulin, 20, offered, SheetBPage.MAIN)).isNull()
    }

    @Test
    fun `a hard wall at max bolus and max carbs, no step past it`() {
        val c = ValueBar(carbs, 48)
        assertThat(c.nudge(+1, 1L)).isEqualTo(BarEvent.Bump(Wall.MAX))
        assertThat(c.index).isEqualTo(48)
        val i = ValueBar(insulin, 120)
        assertThat(i.nudge(+1, 1L)).isEqualTo(BarEvent.Bump(Wall.MAX))
        assertThat(i.value).isWithin(1e-9).of(6.0)
        // a word above the max stops at the wall
        i.set(999, 2L)
        assertThat(i.value).isWithin(1e-9).of(6.0)
    }

    // ---- the dock (§23.13)

    @Test
    fun `the dock matrix`() {
        fun dock(mode: WizardMode, index: Int, slot: IeSlot?, low: Boolean = false, missing: Boolean = false, word: QuickWords.Word? = null, settled: Boolean = true) =
            SheetBDock.of(mode, if (mode == WizardMode.CARBS) carbs else insulin, index, touching = false, settled = settled, slot = slot, low = low, glucoseMissing = missing, word = word)
        assertThat(dock(WizardMode.CARBS, 0, IeSlot.NoneNeeded)).isEqualTo(SheetBDock.Dock(SheetBDock.Label.Choose, SheetBDock.Style.DISABLED, WizardHandOff.Nothing))
        assertThat(dock(WizardMode.CARBS, 45, IeSlot.Number(4.0))).isEqualTo(SheetBDock.Dock(SheetBDock.Label.Review(4.0), SheetBDock.Style.PRIMARY, WizardHandOff.Calculator(45)))
        assertThat(dock(WizardMode.CARBS, 10, IeSlot.NoneNeeded)).isEqualTo(SheetBDock.Dock(SheetBDock.Label.CarbsEnter(10), SheetBDock.Style.NEUTRAL, WizardHandOff.Calculator(10)))
        val fs = dock(WizardMode.CARBS, 45, IeSlot.NeedGlucose, missing = true)
        assertThat(fs.label).isEqualTo(SheetBDock.Label.Fingerstick)
        assertThat(fs.fingerstick).isTrue()
        assertThat(fs.handOff).isEqualTo(WizardHandOff.Nothing)
        // insulin: a word keeps Quick semantics, the bar's own value is Own
        val word = QuickWords.insulin(offered, insulin).last()
        assertThat(dock(WizardMode.INSULIN, 20, null, word = word).handOff).isEqualTo(WizardHandOff.Quick(1.0))
        assertThat(dock(WizardMode.INSULIN, 27, null).handOff).isEqualTo(WizardHandOff.Own(1.35))
        assertThat(dock(WizardMode.INSULIN, 27, null).style).isEqualTo(SheetBDock.Style.PRIMARY)
    }

    @Test
    fun `in a low Nur KH is the strong button, never a lock, and insulin stays two taps away`() {
        val low = SheetBDock.of(WizardMode.CARBS, carbs, 15, touching = false, settled = true, slot = IeSlot.Number(0.45), low = true, glucoseMissing = false)
        assertThat(low.label).isEqualTo(SheetBDock.Label.LowCarbsOnly(15))
        assertThat(low.style).isEqualTo(SheetBDock.Style.NEUTRAL)
        assertThat(low.enabled).isTrue()
        assertThat(low.handOff).isEqualTo(WizardHandOff.CarbsOnly(15))
        // the safe action does not wait for the calculator
        assertThat(SheetBDock.of(WizardMode.CARBS, carbs, 45, false, true, IeSlot.Pending, low = true, glucoseMissing = false).enabled).isTrue()
        // the insulin path: the first row of Mehr, in a low only
        val rows = SheetBMehr.rows(WizardMode.CARBS, 15, IeSlot.Number(0.45), low = true, glucoseMissing = false, hasResult = true, correction0g = 0.0)
        assertThat(rows.first()).isEqualTo(SheetBMehr.Row.LowInsulin(0.45))
        assertThat(rows).doesNotContain(SheetBMehr.Row.CarbsOnly(15))
        // on the insulin tab the amount stays the primary; the red card warns
        val insulinLow = SheetBDock.of(WizardMode.INSULIN, insulin, 10, touching = false, settled = true, slot = null, low = true, glucoseMissing = false)
        assertThat(insulinLow.style).isEqualTo(SheetBDock.Style.PRIMARY)
        assertThat(insulinLow.enabled).isTrue()
    }

    @Test
    fun `a role change the user did not cause locks the button for 800 ms`() {
        val lock = SheetBDock.RoleLock()
        val review = SheetBDock.Dock(SheetBDock.Label.Review(2.8), SheetBDock.Style.PRIMARY, WizardHandOff.Calculator(45))
        val carbsOnly = SheetBDock.Dock(SheetBDock.Label.LowCarbsOnly(45), SheetBDock.Style.NEUTRAL, WizardHandOff.CarbsOnly(45))
        lock.update(review, userCaused = false, now = 0L)
        assertThat(lock.accepts(0L)).isTrue()
        // a new amount on the same kind of button is not a new role
        lock.update(review.copy(label = SheetBDock.Label.Review(2.55)), userCaused = false, now = 100L)
        assertThat(lock.accepts(100L)).isTrue()
        // the low arrives: the button changes role under the thumb
        lock.update(carbsOnly, userCaused = false, now = 1_000L)
        assertThat(lock.accepts(1_000L)).isFalse()
        assertThat(lock.accepts(1_000L + SheetBDock.ROLE_LOCK_MS - 1)).isFalse()
        assertThat(lock.accepts(1_000L + SheetBDock.ROLE_LOCK_MS)).isTrue()
        // the user's own change (a drag, a word, a tab) is not locked out
        lock.update(review, userCaused = true, now = 5_000L)
        assertThat(lock.accepts(5_000L)).isTrue()
    }

    // ---- Mehr (§23.14)

    @Test
    fun `Mehr has Pen and the full calculator always, and the right rows per state`() {
        val states = listOf(
            SheetBMehr.rows(WizardMode.CARBS, 0, IeSlot.NoneNeeded, false, false, true, 0.0),
            SheetBMehr.rows(WizardMode.CARBS, 0, IeSlot.Correction(1.25), false, false, true, 1.25),
            SheetBMehr.rows(WizardMode.CARBS, 45, IeSlot.Number(4.0), false, false, true, 0.0),
            SheetBMehr.rows(WizardMode.CARBS, 45, IeSlot.NeedGlucose, false, true, false, 0.0),
            SheetBMehr.rows(WizardMode.CARBS, 15, IeSlot.Number(0.45), true, false, true, 0.0),
            SheetBMehr.rows(WizardMode.INSULIN, 0, null, false, false, true, 0.0),
            SheetBMehr.rows(WizardMode.INSULIN, 0, null, false, false, true, 1.25)
        )
        states.forEach {
            assertThat(it).contains(SheetBMehr.Row.Pen)
            assertThat(it).contains(SheetBMehr.Row.FullCalculator)
            assertThat(it).contains(SheetBMehr.Row.Exact)
        }
        assertThat(states[1]).contains(SheetBMehr.Row.Correction(1.25))
        assertThat(states[2]).contains(SheetBMehr.Row.CarbsOnly(45))
        assertThat(states[2]).contains(SheetBMehr.Row.How)
        assertThat(states[3].first()).isEqualTo(SheetBMehr.Row.WithoutGlucose)
        assertThat(states[3]).doesNotContain(SheetBMehr.Row.How)
        assertThat(states[6]).contains(SheetBMehr.Row.Correction(1.25))
        // the adjust row only on the carbs tab
        assertThat(states[5]).doesNotContain(SheetBMehr.Row.Adjust)
    }

    @Test
    fun `choosing never hands anything on, only the primary does`() {
        listOf(WizardAction.QuickWord(45), WizardAction.Nudge(+1), WizardAction.Choose(WizardMode.INSULIN), WizardAction.OpenMehr, WizardAction.BackPage, WizardAction.Close, WizardAction.Exact).forEach {
            assertThat(SheetBHost.handOff(it)).isEqualTo(WizardHandOff.Nothing)
        }
        assertThat(SheetBHost.handOff(WizardAction.Review(WizardHandOff.Calculator(45)))).isEqualTo(WizardHandOff.Calculator(45))
        // a tab switch clears the value of the tab you leave
        val v = SheetBHost.open(SheetBEntry.TAP).copy(index = 45)
        val switched = SheetBHost.reduce(v, WizardAction.Choose(WizardMode.INSULIN))
        assertThat(switched.mode).isEqualTo(WizardMode.INSULIN)
        assertThat(switched.index).isEqualTo(0)
        assertThat(SheetBHost.open(SheetBEntry.LONG_PRESS).mode).isEqualTo(WizardMode.INSULIN)
    }
}
