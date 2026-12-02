package app.aaps.kusi.calmhome.model.wizard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.insulin.InsulinFlowFacts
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
        assertThat(calm.kind).isEqualTo(SheetBGeometry.Kind.CALM)
        assertThat(calm.coversHero).isFalse()
        val full = SheetBGeometry.place(776f, 251f, 51f, b, needed = 776f - 264f + 40f)
        assertThat(full).isEqualTo(SheetBGeometry.Placement(59f, SheetBGeometry.Kind.FULL))
        assertThat(full.coversHero).isTrue()
        assertThat(SheetBGeometry.place(776f, 275f, 75f, SheetBGeometry.bands(1.3f), needed = 9999f).top).isEqualTo(83f)
        // Mehr and Details (scrolling lists) are full height; Genau sits like the main page, by its need
        listOf(SheetBPage.MEHR, SheetBPage.DETAILS).forEach { assertThat(SheetBGeometry.place(776f, 251f, 51f, b, 0f, it).full).isTrue() }
        assertThat(SheetBGeometry.place(776f, 251f, 51f, b, 0f, SheetBPage.EXACT).kind).isEqualTo(SheetBGeometry.Kind.CALM)
        // grow only: a smaller wish does not shrink it; leaving a page is the one way back
        assertThat(SheetBGeometry.next(full, calm, leavingPage = false)).isEqualTo(full)
        assertThat(SheetBGeometry.next(calm, full, leavingPage = false)).isEqualTo(full)
        assertThat(SheetBGeometry.next(full, calm, leavingPage = true)).isEqualTo(calm)
        // which cue fits the calm air (99 dp at 776/1,0, 9 dp at 745/1,3)
        assertThat(SheetBGeometry.cueFits(85f, 119f)).isTrue()
        assertThat(SheetBGeometry.cueFits(85f, 29f)).isFalse()
        assertThat(SheetBGeometry.cueFits(0f, 29f)).isTrue()
    }

    @Test
    fun `content height, the top in the home's empty band, never in the hero, never above the capsule`() {
        val b = SheetBGeometry.bands(1.3f)
        // the Genau keypad at 776/1,3 needs 600 dp: the top lands at 176, under the capsule, above the hero (top 180)
        val genau = SheetBGeometry.place(776f, 275f, 75f, b, needed = 600f, page = SheetBPage.EXACT, heroTop = 180f)
        assertThat(genau).isEqualTo(SheetBGeometry.Placement(176f, SheetBGeometry.Kind.CONTENT))
        assertThat(genau.coversHero).isTrue()
        // a need that would put the top inside the hero takes the hero's top (the hero covered whole, never sliced)
        assertThat(SheetBGeometry.place(776f, 275f, 75f, b, needed = 520f, heroTop = 180.5f).top).isEqualTo(180f)
        // a need above the band is full height, 8 dp under the capsule
        assertThat(SheetBGeometry.place(776f, 275f, 75f, b, needed = 700f, heroTop = 180f)).isEqualTo(SheetBGeometry.Placement(83f, SheetBGeometry.Kind.FULL))
        // no measured hero: full height, as before
        assertThat(SheetBGeometry.place(776f, 275f, 75f, b, needed = 600f).kind).isEqualTo(SheetBGeometry.Kind.FULL)
        // a content sheet grows to full height, a calm one to content height, never back while open
        val content = SheetBGeometry.Placement(176f, SheetBGeometry.Kind.CONTENT)
        val full = SheetBGeometry.Placement(83f, SheetBGeometry.Kind.FULL)
        assertThat(SheetBGeometry.next(content, full, leavingPage = false)).isEqualTo(full)
        assertThat(SheetBGeometry.next(full, content, leavingPage = false)).isEqualTo(full)
    }

    @Test
    fun `the need is the chrome, the header, the lower stack and the larger of both tabs' cue stacks`() {
        // no cue: the air is at least AIR_MIN
        assertThat(SheetBGeometry.need(56f, 300f, emptyList())).isEqualTo(SheetBGeometry.CHROME + 56f + 300f + SheetBGeometry.AIR_MIN)
        // the carbs tab's 140 dp red card and the insulin tab's 110 dp one: both tabs need 140, so a tab switch keeps the height
        val carbsTab = SheetBGeometry.need(56f, 300f, listOf(140f, 110f))
        val insulinTab = SheetBGeometry.need(56f, 300f, listOf(110f, 140f))
        assertThat(carbsTab).isEqualTo(insulinTab)
        assertThat(carbsTab).isEqualTo(SheetBGeometry.CHROME + 56f + 300f + 140f)
        // the navigation bar is chrome
        assertThat(SheetBGeometry.need(56f, 300f, emptyList(), chrome = 20f + 24f) - SheetBGeometry.need(56f, 300f, emptyList())).isEqualTo(24f)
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
        // the words show whenever the finger is up (§23.29 F2), the grip only while it is on
        val w = QuickWords.carbs(carbs)
        assertThat(QuickWords.visible(w, touching = false)).isTrue()
        assertThat(QuickWords.visible(w, touching = true)).isFalse()
        assertThat(QuickWords.visible(emptyList(), touching = false)).isFalse()
        // the carbs words sit at their values: 15 g at 15/48 of the track, where the 15 g fill ends
        assertThat(w.map { QuickWords.share(it, carbs) }).containsExactly(15f / 48, 30f / 48, 45f / 48).inOrder()
        assertThat(QuickWords.chosen(w, 45)?.index).isEqualTo(45)
        assertThat(QuickWords.chosen(w, 0)).isNull()
    }

    // ---- the IE slot: no stale value while settling (§23.8)

    @Test
    fun `the IE slot never shows a number for other grams, a moving value or an older glucose`() {
        fun slot(grams: Int, touching: Boolean = false, settled: Boolean = true, resultCarbs: Int? = grams, insulin: Double = 4.0, missing: Boolean = false, without: Boolean = false, at: Long? = 61_000L, shown: Long? = 61_000L) =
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
        // §23.29 W2: a result whose reading is unknown is never shown as current (the host must pass it)
        assertThat(slot(45, at = null)).isEqualTo(IeSlot.Pending)
        assertThat(slot(45, at = null, shown = null)).isEqualTo(IeSlot.Pending)
        // without glucose the reading does not matter
        assertThat(slot(45, at = null, without = true)).isEqualTo(IeSlot.Number(4.0))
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

    @Test
    fun `Rechner jetzt is the 0-g answer for the newest reading, else pending, never the carbs tab's amount`() {
        fun now(initialized: Boolean = true, hasResult: Boolean = true, carbs: Int? = 0, insulin: Double = 1.25, missing: Boolean = false, without: Boolean = false, at: Long? = 61_000L, shown: Long? = 61_000L) =
            QuietText.calcNow(initialized, hasResult, carbs, insulin, missing, without, at, shown)
        assertThat(now()).isEqualTo(QuietText.CalcNow.Amount(1.25))
        assertThat(now(insulin = 0.0)).isEqualTo(QuietText.CalcNow.NoInsulin)
        // right after the tab switch the result is still for the carbs tab's 45 g: pending, not "4,00 IE"
        assertThat(now(carbs = 45, insulin = 4.0)).isEqualTo(QuietText.CalcNow.Pending)
        assertThat(now(hasResult = false)).isEqualTo(QuietText.CalcNow.Pending)
        assertThat(now(initialized = false)).isEqualTo(QuietText.CalcNow.Pending)
        // a new reading arrived: pending
        assertThat(now(at = 1_000L)).isEqualTo(QuietText.CalcNow.Pending)
        assertThat(now(at = null)).isEqualTo(QuietText.CalcNow.Pending)
        // old glucose: words
        assertThat(now(missing = true)).isEqualTo(QuietText.CalcNow.NeedGlucose)
        assertThat(now(missing = true, without = true, at = null)).isEqualTo(QuietText.CalcNow.Amount(1.25))
    }

    @Test
    fun `the facts are packed in whole lines, no line ends or starts with a dot`() {
        val parts = listOf("3,8 ↘", "1,25 IE aktiv", "Letzter Bolus 1,00 IE vor 42 Min.")
        fun join(p: List<String>) = p.joinToString(" · ")
        // everything fits: one line
        assertThat(QuietText.packLines(parts, ::join) { it.length <= 80 }).containsExactly("3,8 ↘ · 1,25 IE aktiv · Letzter Bolus 1,00 IE vor 42 Min.")
        // a narrow line: as many whole facts as fit, the dot only between them
        val narrow = QuietText.packLines(parts, ::join) { it.length <= 24 }
        assertThat(narrow).containsExactly("3,8 ↘ · 1,25 IE aktiv", "Letzter Bolus 1,00 IE vor 42 Min.").inOrder()
        narrow.forEach {
            assertThat(it.trim().endsWith("·")).isFalse()
            assertThat(it.trim().startsWith("·")).isFalse()
        }
        // a fact longer than the line still gets its own line, whole
        assertThat(QuietText.packLines(parts, ::join) { it.length <= 10 }).hasSize(3)
        assertThat(QuietText.packLines(emptyList<String>(), ::join) { true }).isEmpty()
    }

    // ---- the helper: walls come with words (§23.11)

    @Test
    fun `the helper, a wall always has words, then near max, then the range in Genau, then quick off`() {
        val off = QuickAmountRules.State.Disabled(QuickAmountRules.Off.FallingFast)
        assertThat(SheetBHelper.of(carbs, 48, offered, SheetBPage.MAIN)).isEqualTo(SheetBHelper.Wall(WizardMode.CARBS))
        assertThat(SheetBHelper.of(insulin, 120, off, SheetBPage.MAIN)).isEqualTo(SheetBHelper.Wall(WizardMode.INSULIN))
        assertThat(SheetBHelper.of(insulin, 120, offered, SheetBPage.EXACT)).isEqualTo(SheetBHelper.Wall(WizardMode.INSULIN))
        assertThat(SheetBHelper.of(insulin, 100, off, SheetBPage.MAIN)).isEqualTo(SheetBHelper.NearMax(6.0))
        assertThat(SheetBHelper.of(carbs, 42, offered, SheetBPage.EXACT)).isEqualTo(SheetBHelper.Range(WizardMode.CARBS))
        assertThat(SheetBHelper.of(insulin, 20, off, SheetBPage.MAIN)).isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.FallingFast))
        // the calm state: nothing
        assertThat(SheetBHelper.of(carbs, 45, offered, SheetBPage.MAIN)).isNull()
        assertThat(SheetBHelper.of(insulin, 20, offered, SheetBPage.MAIN)).isNull()
        // §23.29 F7: the insulin tab's cue says "Glukose fällt schnell": the helper only says quick is off
        assertThat(SheetBHelper.of(insulin, 20, off, SheetBPage.MAIN, fallingCue = true)).isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.FallingFast, short = true))
    }

    @Test
    fun `the carbs tab's answer near the max bolus is amber, not only its digits (5,25 vs 0,45 IE)`() {
        // B09: 5,25 IE of a 6,00 IE max bolus (88 %)
        assertThat(SheetBHelper.of(carbs, 45, offered, SheetBPage.MAIN, carbsAnswer = 5.25, maxBolus = 6.0)).isEqualTo(SheetBHelper.NearMax(6.0))
        assertThat(SheetBHelper.of(carbs, 45, offered, SheetBPage.MAIN, carbsAnswer = 4.8, maxBolus = 6.0)).isEqualTo(SheetBHelper.NearMax(6.0))
        assertThat(SheetBHelper.of(carbs, 45, offered, SheetBPage.MAIN, carbsAnswer = 4.75, maxBolus = 6.0)).isNull()
        assertThat(SheetBHelper.of(carbs, 15, offered, SheetBPage.MAIN, carbsAnswer = 0.45, maxBolus = 6.0)).isNull()
        // the grams' wall still wins
        assertThat(SheetBHelper.of(carbs, 48, offered, SheetBPage.MAIN, carbsAnswer = 5.25, maxBolus = 6.0)).isEqualTo(SheetBHelper.Wall(WizardMode.CARBS))
    }

    @Test
    fun `the insulin tab's falling-fast cue, not in a low`() {
        assertThat(SheetBCues.insulinFallingFast(-20.0, low = false)).isTrue()
        assertThat(SheetBCues.insulinFallingFast(-5.0, low = false)).isFalse()
        assertThat(SheetBCues.insulinFallingFast(null, low = false)).isFalse()
        // in a low the red card speaks
        assertThat(SheetBCues.insulinFallingFast(-20.0, low = true)).isFalse()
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
        // the hand-off carries the amount it drew (dosing review R10, R2): the flow refuses it when the live result differs
        assertThat(dock(WizardMode.CARBS, 45, IeSlot.Number(4.0))).isEqualTo(SheetBDock.Dock(SheetBDock.Label.Review(4.0), SheetBDock.Style.PRIMARY, WizardHandOff.Calculator(45, 4.0)))
        assertThat(dock(WizardMode.CARBS, 10, IeSlot.NoneNeeded)).isEqualTo(SheetBDock.Dock(SheetBDock.Label.CarbsEnter(10), SheetBDock.Style.NEUTRAL, WizardHandOff.Calculator(10, 0.0)))
        val fs = dock(WizardMode.CARBS, 45, IeSlot.NeedGlucose, missing = true)
        assertThat(fs.label).isEqualTo(SheetBDock.Label.Fingerstick)
        assertThat(fs.fingerstick).isTrue()
        assertThat(fs.handOff).isEqualTo(WizardHandOff.Nothing)
        // insulin: a word keeps Quick semantics, the bar's own value is Own
        val word = QuickWords.insulin(offered, insulin).last()
        assertThat(dock(WizardMode.INSULIN, 20, null, word = word).handOff).isEqualTo(WizardHandOff.Quick(1.0, 1.0))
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
        // §23.29 W2: a new reading changes the amount under the thumb (2,80 → 2,55 IE): locked too
        lock.update(review.copy(label = SheetBDock.Label.Review(2.55)), userCaused = false, now = 100L)
        assertThat(lock.accepts(100L)).isFalse()
        assertThat(lock.accepts(100L + SheetBDock.ROLE_LOCK_MS)).isTrue()
        // the same amount again is no change
        lock.update(review.copy(label = SheetBDock.Label.Review(2.55)), userCaused = false, now = 950L)
        assertThat(lock.accepts(950L)).isTrue()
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
    fun `Mehr offers a correction only as the 0-g answer on screen, never a stale amount`() {
        // 45 g → 0 g: the slot is pending while the result is still the 45-g one: no "Korrektur 4,00 IE prüfen"
        assertThat(SheetBMehr.correction0g(WizardMode.CARBS, IeSlot.Pending, null)).isEqualTo(0.0)
        assertThat(SheetBMehr.correction0g(WizardMode.CARBS, IeSlot.Number(4.0), null)).isEqualTo(0.0)
        assertThat(SheetBMehr.correction0g(WizardMode.CARBS, IeSlot.Correction(1.25), null)).isEqualTo(1.25)
        // the insulin tab: only a current "Rechner jetzt"
        assertThat(SheetBMehr.correction0g(WizardMode.INSULIN, null, QuietText.CalcNow.Pending)).isEqualTo(0.0)
        assertThat(SheetBMehr.correction0g(WizardMode.INSULIN, null, QuietText.CalcNow.Amount(1.25))).isEqualTo(1.25)
        val pendingRows = SheetBMehr.rows(
            WizardMode.CARBS, 0, IeSlot.Pending, false, false,
            hasResult = SheetBMehr.hasResult(WizardMode.CARBS, IeSlot.Pending, null), correction0g = SheetBMehr.correction0g(WizardMode.CARBS, IeSlot.Pending, null)
        )
        assertThat(pendingRows.filterIsInstance<SheetBMehr.Row.Correction>()).isEmpty()
        assertThat(pendingRows).doesNotContain(SheetBMehr.Row.How)
        // "So rechnet AAPS" only for a result on screen
        assertThat(SheetBMehr.hasResult(WizardMode.INSULIN, null, QuietText.CalcNow.Pending)).isFalse()
        assertThat(SheetBMehr.hasResult(WizardMode.INSULIN, null, QuietText.CalcNow.NoInsulin)).isTrue()
        assertThat(SheetBMehr.hasResult(WizardMode.CARBS, IeSlot.NoneNeeded, null)).isTrue()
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

    // ---- build 1615: the first tab (§25.1), "Nur KH eintragen" at 0 g in a low (§25.2-2), the air cap (§25.2-5),
    // the helper's start words and their order (R11-7), the start value's hand-off (R11-4)

    @Test
    fun `build 1615 the first tab, the hold the other one, Kohlenhydrate in a low or with old glucose`() {
        for (first in WizardMode.entries) {
            assertThat(SheetBOpening.tab(SheetBEntry.TAP, first)).isEqualTo(first)
            assertThat(SheetBOpening.tab(SheetBEntry.LONG_PRESS, first)).isEqualTo(SheetBOpening.other(first))
            assertThat(SheetBOpening.tab(SheetBEntry.TAP, first, carbsFirst = true)).isEqualTo(WizardMode.CARBS)
            assertThat(SheetBOpening.tab(SheetBEntry.LONG_PRESS, first, carbsFirst = true)).isEqualTo(WizardMode.CARBS)
        }
        val now = 1_800_000_000_000L
        val fresh = InsulinFlowFacts(bgMgdl = 126.0, bgTimestamp = now - 60_000L, deltaMgdl = 0.0)
        assertThat(SheetBOpening.carbsFirst(GlucoseRange.IN_RANGE, fresh, InsulinAvailability.Normal, now)).isFalse()
        assertThat(SheetBOpening.carbsFirst(GlucoseRange.LOW, fresh, InsulinAvailability.Normal, now)).isTrue()
        assertThat(SheetBOpening.carbsFirst(GlucoseRange.URGENT_LOW, fresh, InsulinAvailability.Normal, now)).isTrue()
        // old (9 min, the flow's rule) or missing glucose
        assertThat(SheetBOpening.carbsFirst(GlucoseRange.IN_RANGE, fresh.copy(bgTimestamp = now - 9 * 60_000L), InsulinAvailability.Normal, now)).isTrue()
        assertThat(SheetBOpening.carbsFirst(null, fresh.copy(bgMgdl = null), InsulinAvailability.Normal, now)).isTrue()
    }

    @Test
    fun `build 1615 in a low the carbs tab leads with Nur KH eintragen also at 0 g, wired only, the fingerstick first`() {
        val wired = SheetBDock.of(WizardMode.CARBS, carbs, 0, touching = false, settled = true, slot = null, low = true, glucoseMissing = false, lowAtZero = true)
        assertThat(wired.label).isEqualTo(SheetBDock.Label.LowCarbsOnly(0))
        assertThat(wired.style).isEqualTo(SheetBDock.Style.NEUTRAL)
        assertThat(wired.handOff).isEqualTo(WizardHandOff.CarbsOnly(0))
        // the prototype keeps "Wähle eine Menge" at 0 g; without a low, wired too
        assertThat(SheetBDock.of(WizardMode.CARBS, carbs, 0, touching = false, settled = true, slot = null, low = true, glucoseMissing = false).label)
            .isEqualTo(SheetBDock.Label.Choose)
        assertThat(SheetBDock.of(WizardMode.CARBS, carbs, 0, touching = false, settled = true, slot = null, low = false, glucoseMissing = false, lowAtZero = true).label)
            .isEqualTo(SheetBDock.Label.Choose)
        // old glucose comes first, the insulin tab never
        assertThat(SheetBDock.of(WizardMode.CARBS, carbs, 0, touching = false, settled = true, slot = null, low = true, glucoseMissing = true, lowAtZero = true).label)
            .isEqualTo(SheetBDock.Label.Fingerstick)
        assertThat(SheetBDock.of(WizardMode.INSULIN, insulin, 0, touching = false, settled = true, slot = null, low = true, glucoseMissing = false, lowAtZero = true).label)
            .isEqualTo(SheetBDock.Label.Choose)
    }

    @Test
    fun `build 1615 UX F1 old glucose offers Fingerstich eingeben also at 0 g, wired only, navigation only`() {
        val wired = SheetBDock.of(WizardMode.CARBS, carbs, 0, touching = false, settled = true, slot = null, low = false, glucoseMissing = true, fingerstickAtZero = true)
        assertThat(wired.label).isEqualTo(SheetBDock.Label.Fingerstick)
        assertThat(wired.style).isEqualTo(SheetBDock.Style.NEUTRAL)
        assertThat(wired.fingerstick).isTrue()
        // it gives nothing: no insulin, no carbs
        assertThat(wired.handOff).isEqualTo(WizardHandOff.Nothing)
        // the prototype keeps "Menge wählen"; fresh glucose too; the insulin tab never
        assertThat(SheetBDock.of(WizardMode.CARBS, carbs, 0, touching = false, settled = true, slot = null, low = false, glucoseMissing = true).label)
            .isEqualTo(SheetBDock.Label.Choose)
        assertThat(SheetBDock.of(WizardMode.CARBS, carbs, 0, touching = false, settled = true, slot = null, low = false, glucoseMissing = false, fingerstickAtZero = true).label)
            .isEqualTo(SheetBDock.Label.Choose)
        assertThat(SheetBDock.of(WizardMode.INSULIN, insulin, 0, touching = false, settled = true, slot = null, low = false, glucoseMissing = true, fingerstickAtZero = true).label)
            .isEqualTo(SheetBDock.Label.Choose)
        // under the finger "Loslassen", while AAPS is not ready its words
        assertThat(SheetBDock.of(WizardMode.CARBS, carbs, 0, touching = true, settled = false, slot = null, low = false, glucoseMissing = true, fingerstickAtZero = true).label)
            .isEqualTo(SheetBDock.Label.LetGo)
        assertThat(SheetBDock.of(WizardMode.CARBS, carbs, 0, touching = false, settled = true, slot = null, low = false, glucoseMissing = true, gate = SheetBLive.Gate.NotReady, fingerstickAtZero = true).label)
            .isEqualTo(SheetBDock.Label.Gated(SheetBLive.Gate.NotReady))
    }

    @Test
    fun `build 1615 UX F4 the untouched start value says Startwert next to the number, a chosen one Feste Menge`() {
        val calc = QuietText.CalcNow.Amount(0.35)
        assertThat(QuietText.insulin(calc, hasLastBolus = true, coversHero = false, start = true).reasons).isEqualTo(QuietText.Reasons.Own(calc, start = true))
        assertThat(QuietText.insulin(calc, hasLastBolus = true, coversHero = false).reasons).isEqualTo(QuietText.Reasons.Own(calc))
        // the facts are the same (active insulin once, the last bolus)
        assertThat(QuietText.insulin(calc, hasLastBolus = true, coversHero = false, start = true).facts)
            .isEqualTo(QuietText.insulin(calc, hasLastBolus = true, coversHero = false).facts)
    }

    @Test
    fun `build 1615 the wired air cap 96 dp, the prototype keeps 136`() {
        val b = SheetBGeometry.bands(1f)
        assertThat(SheetBGeometry.AIR_MAX).isEqualTo(136f)
        assertThat(SheetBGeometry.AIR_MAX_WIRED).isEqualTo(96f)
        assertThat(SheetBGeometry.calmTop(836f, 251f, b)).isEqualTo(307f)
        assertThat(SheetBGeometry.calmTop(836f, 251f, b, airMax = SheetBGeometry.AIR_MAX_WIRED)).isEqualTo(347f)
        assertThat(SheetBGeometry.air(836f, SheetBGeometry.calmTop(836f, 251f, b, airMax = SheetBGeometry.AIR_MAX_WIRED), b)).isEqualTo(96f)
        // 776 dp at font 1,0: 119 dp of air became 96 (the sheet's top 264 → 287); where the air is already under 96 dp
        // (745 dp, font 1,3) the top under the hero decides and nothing changes
        assertThat(SheetBGeometry.calmTop(776f, 251f, b)).isEqualTo(264f)
        assertThat(SheetBGeometry.calmTop(776f, 251f, b, airMax = SheetBGeometry.AIR_MAX_WIRED)).isEqualTo(287f)
        assertThat(SheetBGeometry.calmTop(745f, 251f, b, airMax = SheetBGeometry.AIR_MAX_WIRED)).isEqualTo(SheetBGeometry.calmTop(745f, 251f, b))
        val l = SheetBGeometry.bands(1.3f)
        assertThat(SheetBGeometry.calmTop(776f, 275f, l, airMax = SheetBGeometry.AIR_MAX_WIRED)).isEqualTo(SheetBGeometry.calmTop(776f, 275f, l))
        assertThat(SheetBGeometry.calmTop(745f, 274.5f, l, airMax = SheetBGeometry.AIR_MAX_WIRED)).isEqualTo(SheetBGeometry.calmTop(745f, 274.5f, l))
    }

    @Test
    fun `build 1615 the helper order, wall, falling fast large, quick off, start words, provenance`() {
        val off = QuickAmountRules.State.Disabled(QuickAmountRules.Off.FallingFast)
        val bolus = StartValueRules.Why.RecentBolus(12)
        // the wall wins
        assertThat(SheetBHelper.of(insulin, 120, off, SheetBPage.MAIN, fallingLarge = true, startWhy = bolus, startShown = true)).isEqualTo(SheetBHelper.Wall(WizardMode.INSULIN))
        // falling fast at a large font: amber, one line; with a withheld start value "Glukose fällt schnell: kein Startwert" (UX F2)
        assertThat(SheetBHelper.of(insulin, 0, off, SheetBPage.MAIN, fallingLarge = true, startWhy = bolus))
            .isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.FallingFast, amber = true, noStart = true))
        assertThat(SheetBHelper.of(insulin, 0, off, SheetBPage.MAIN, fallingLarge = true))
            .isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.FallingFast, amber = true))
        // never on the carbs tab
        assertThat(SheetBHelper.of(carbs, 0, offered, SheetBPage.MAIN, fallingLarge = true)).isNull()
        // code review F3: the live quick-off words before a start value's past words, which add "kein Startwert" (UX F2)
        assertThat(SheetBHelper.of(insulin, 0, off, SheetBPage.MAIN, startWhy = bolus)).isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.FallingFast, noStart = true))
        assertThat(SheetBHelper.of(insulin, 0, off, SheetBPage.MAIN, fallingCue = true, startWhy = bolus))
            .isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.FallingFast, short = true, noStart = true))
        val trend = QuickAmountRules.State.Disabled(QuickAmountRules.Off.TrendUnknown)
        assertThat(SheetBHelper.of(insulin, 0, trend, SheetBPage.MAIN, startWhy = bolus)).isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.TrendUnknown, noStart = true))
        // with the quick amounts offered the start value's own words
        assertThat(SheetBHelper.of(insulin, 0, offered, SheetBPage.MAIN, startWhy = bolus)).isEqualTo(SheetBHelper.StartOff(bolus))
        assertThat(SheetBHelper.of(carbs, 0, offered, SheetBPage.MAIN, startWhy = bolus)).isEqualTo(SheetBHelper.StartOff(bolus))
        // reasons the sheet already says in its own words never show twice: the quick-off words say "kein Startwert"
        for (own in listOf(StartValueRules.Why.Low, StartValueRules.Why.GlucoseNotFresh, StartValueRules.Why.FallingFast, StartValueRules.Why.Quick(QuickAmountRules.Off.FallingFast))) {
            assertThat(SheetBHelper.of(insulin, 0, off, SheetBPage.MAIN, startWhy = own)).isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.FallingFast, noStart = true))
            assertThat(SheetBHelper.of(insulin, 0, offered, SheetBPage.MAIN, startWhy = own)).isNull()
            assertThat(SheetBHelper.of(carbs, 0, offered, SheetBPage.MAIN, startWhy = own)).isNull()
        }
        // the provenance line is the lowest
        assertThat(SheetBHelper.of(insulin, 40, offered, SheetBPage.MAIN, startShown = true)).isEqualTo(SheetBHelper.StartShown)
        assertThat(SheetBHelper.of(carbs, 20, offered, SheetBPage.MAIN, startShown = true)).isEqualTo(SheetBHelper.StartShown)
        assertThat(SheetBHelper.of(insulin, 40, off, SheetBPage.MAIN, startShown = true)).isEqualTo(SheetBHelper.QuickOff(QuickAmountRules.Off.FallingFast))
        assertThat(SheetBHelper.of(insulin, 100, offered, SheetBPage.MAIN, startShown = true)).isEqualTo(SheetBHelper.NearMax(6.0))
    }

    @Test
    fun `build 1615 the untouched insulin start value hands off as Start, a word as Quick, a moved value as Own`() {
        val i = insulin.indexOf(2.0)
        val start = SheetBDock.of(WizardMode.INSULIN, insulin, i, touching = false, settled = true, slot = null, low = false, glucoseMissing = false, start = true)
        assertThat(start.label).isEqualTo(SheetBDock.Label.Review(2.0))
        assertThat(start.handOff).isEqualTo(WizardHandOff.Start(2.0))
        val own = SheetBDock.of(WizardMode.INSULIN, insulin, i, touching = false, settled = true, slot = null, low = false, glucoseMissing = false)
        assertThat(own.handOff).isEqualTo(WizardHandOff.Own(2.0))
        val word = QuickWords.Word(insulin.indexOf(1.0), 1.0, 1.0)
        val quick = SheetBDock.of(WizardMode.INSULIN, insulin, word.index, touching = false, settled = true, slot = null, low = false, glucoseMissing = false, word = word, start = true)
        assertThat(quick.handOff).isEqualTo(WizardHandOff.Quick(1.0, 1.0))
        // not settled or touching: nothing, as always
        assertThat(SheetBDock.of(WizardMode.INSULIN, insulin, i, touching = true, settled = false, slot = null, low = false, glucoseMissing = false, start = true).handOff)
            .isEqualTo(WizardHandOff.Nothing)
        // the start flag never changes the carbs tab
        assertThat(SheetBDock.of(WizardMode.CARBS, carbs, 20, touching = false, settled = true, slot = IeSlot.Number(2.0), low = false, glucoseMissing = false, start = true).handOff)
            .isEqualTo(WizardHandOff.Calculator(20, 2.0))
    }
}
