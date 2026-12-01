package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Facts compact (owner, 30 Nov 2026; FINAL_SPEC §11): the quiet pills at rest and the card a tap opens. What a tap, a
 * drag, the clock, a low, Back and the keyboard do; TalkBack's words; the pill directly above its button in every ship
 * fixture and design, and every card opening at a level of the room rule (never "no room") in all of them, at the
 * S24's 776 dp in English and its 745 dp in German at font 1,3. Display only: nothing here doses or sets a target.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class FactsCompactTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private val sent = mutableListOf<String>()

    private data class Shown(
        val input: CalmInput, val curve: CurveData, val locale: Locale = Locale.ENGLISH, val font: Float = 1f,
        val design: HeroDevice = HeroDevice.D_LIT, val motion: CalmMotion = CalmMotion()
    )

    private var shown by mutableStateOf<Shown?>(null)
    private var generation by mutableIntStateOf(0)
    private var started = false

    /** [s] on the screen; [fresh]: a new screen (the card closed), else the same screen with new data */
    private fun show(s: Shown, fresh: Boolean = true) {
        shown = s
        if (fresh) generation++
        if (!started) {
            started = true
            compose.setContent {
                val now = shown!!
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, now.font), LocalCalmMotion provides now.motion) {
                    key(generation) {
                        CalmHome(
                            state = CalmStateMapper.map(now.input),
                            curve = now.curve,
                            colors = CalmPalette.Dark,
                            format = CalmFormat(now.locale) { t -> SimpleDateFormat("HH:mm", now.locale).apply { timeZone = CalmFixtures.ZONE }.format(Date(t)) },
                            callbacks = CalmFixtures.allCallbacks(sent),
                            device = now.design
                        )
                    }
                }
            }
        }
        settle()
    }

    private fun settle(ms: Long = InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 200L) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun screen(name: String, l: Locale = Locale.ENGLISH) = ShipFixtures.screens(l).first { it.name == name }
    private fun show(name: String, design: HeroDevice = HeroDevice.D_LIT, motion: CalmMotion = CalmMotion(), edit: (CalmInput) -> CalmInput = { it }) =
        screen(name).let { show(Shown(edit(it.input), it.curve, design = design, motion = motion)) }

    private fun node(tag: String, merged: Boolean = false): SemanticsNode? =
        compose.onAllNodesWithTag(tag, useUnmergedTree = !merged).fetchSemanticsNodes().firstOrNull { it.layoutInfo.isPlaced }

    private fun dp(px: Float) = px / compose.density.density
    private fun SemanticsNode.top() = dp(boundsInRoot.top)
    private fun SemanticsNode.bottom() = dp(boundsInRoot.bottom)
    private fun SemanticsNode.left() = dp(boundsInRoot.left)

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        settle(400L)
    }

    private fun card(tag: String = CalmTags.FACTS_CARD_IOB) = node(tag)
    private fun level(tag: String) = node(tag)?.config?.getOrNull(FactsCardLevelKey)

    // ---------------------------------------------------------------- taps

    @Test
    fun `a tap on the IOB pill opens its card, a second tap folds it`() {
        show("01g_carbs_trace")
        assertThat(card()).isNull()
        tap(CalmTags.FACTS_IOB)
        assertThat(card()).isNotNull()
        assertThat(level(CalmTags.FACTS_CARD_IOB)).isAtMost(2)
        tap(CalmTags.FACTS_IOB)
        assertThat(card()).isNull()
        assertThat(sent).isEmpty()
    }

    @Test
    fun `the other pill switches - one card at a time`() {
        show("07b_target_running")
        tap(CalmTags.FACTS_IOB)
        tap(CalmTags.FACTS_TARGET)
        assertThat(card()).isNull()
        assertThat(card(CalmTags.FACTS_CARD_TARGET)).isNotNull()
    }

    @Test
    fun `a tap on the card folds it`() {
        show("01g_carbs_trace")
        tap(CalmTags.FACTS_IOB)
        tap(CalmTags.FACTS_CARD_IOB)
        assertThat(card()).isNull()
    }

    @Test
    fun `with the card open a tap on Insulin folds it and opens the Insulin menu, in one tap`() {
        show("01g_carbs_trace")
        tap(CalmTags.FACTS_IOB)
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        settle()
        assertThat(card()).isNull()
        assertThat(node(SheetTags.INSULIN)).isNotNull()
    }

    @Test
    fun `with the card open a double tap on the curve folds it and still changes the range`() {
        show("01_in_range")
        tap(CalmTags.FACTS_IOB)
        val before = node(CurveTags.PLOT, merged = true)?.config?.getOrNull(SemanticsProperties.ContentDescription)
        // the plot's top right, clear of the card
        compose.onNodeWithTag(CurveTags.PLOT).performTouchInput { doubleClick(Offset(width * 0.92f, height * 0.08f)) }
        settle(1_000L)
        assertThat(card()).isNull()
        assertThat(node(CurveTags.PLOT, merged = true)?.config?.getOrNull(SemanticsProperties.ContentDescription)).isNotEqualTo(before)
    }

    @Test
    fun `a horizontal drag on a pill opens nothing`() {
        show("01g_carbs_trace")
        compose.onNodeWithTag(CalmTags.FACTS_IOB).performTouchInput { swipeLeft() }
        settle(400L)
        assertThat(card()).isNull()
    }

    @Test
    fun `the quiet Target label does what the Target button does`() {
        show("01_in_range")
        tap(CalmTags.FACTS_TARGET)
        settle()
        assertThat(node(SheetTags.TARGET)).isNotNull()
        assertThat(card(CalmTags.FACTS_CARD_TARGET)).isNull()
    }

    @Test
    fun `Orbit - the IOB disc and a running TT's disc open their cards`() {
        show("07b_target_running", design = HeroDevice.C_ORBIT)
        tap(discTag(DiscStation.IOB))
        assertThat(card()).isNotNull()
        tap(discTag(DiscStation.TARGET))
        assertThat(card()).isNull()
        assertThat(card(CalmTags.FACTS_CARD_TARGET)).isNotNull()
        // never the stock screen while a card toggles
        assertThat(sent).isEmpty()
    }

    @Test
    fun `Orbit - a second tap on the lit disc folds its card (review 1610 F1)`() {
        show("07b_target_running", design = HeroDevice.C_ORBIT)
        tap(discTag(DiscStation.IOB))
        assertThat(card()).isNotNull()
        tap(discTag(DiscStation.IOB))
        assertThat(card()).isNull()
        tap(discTag(DiscStation.TARGET))
        assertThat(card(CalmTags.FACTS_CARD_TARGET)).isNotNull()
        tap(discTag(DiscStation.TARGET))
        assertThat(card(CalmTags.FACTS_CARD_TARGET)).isNull()
        assertThat(sent).isEmpty()
    }

    // ---------------------------------------------------------------- folds

    @Test
    fun `the card folds 8 s after the last touch`() {
        show("01g_carbs_trace")
        tap(CalmTags.FACTS_IOB)
        assertThat(card()).isNotNull()
        compose.mainClock.advanceTimeBy(7_000L)
        compose.waitForIdle()
        assertThat(card()).isNotNull()
        compose.mainClock.advanceTimeBy(1_600L)
        compose.waitForIdle()
        assertThat(card()).isNull()
    }

    @Test
    fun `no auto-fold with TalkBack on`() {
        show("01g_carbs_trace", motion = CalmMotion(touchExploration = true))
        tap(CalmTags.FACTS_IOB)
        assertThat(card()).isNotNull()
        compose.mainClock.advanceTimeBy(30_000L)
        compose.waitForIdle()
        assertThat(card()).isNotNull()
    }

    @Test
    fun `the phone's recommended time for reading stretches the auto-fold`() {
        show("01g_carbs_trace", motion = CalmMotion(recommendedMs = { 20_000L }))
        tap(CalmTags.FACTS_IOB)
        compose.mainClock.advanceTimeBy(12_000L)
        compose.waitForIdle()
        assertThat(card()).isNotNull()
        compose.mainClock.advanceTimeBy(9_000L)
        compose.waitForIdle()
        assertThat(card()).isNull()
    }

    @Test
    fun `when a low starts the card folds, new data alone keeps it`() {
        val s = screen("01_in_range")
        show(Shown(s.input, s.curve))
        tap(CalmTags.FACTS_IOB)
        // a new reading, still in range: the card stays and updates
        show(Shown(s.input.copy(bgMgdl = 130.0), s.curve), fresh = false)
        settle(400L)
        assertThat(card()).isNotNull()
        show(Shown(s.input.copy(bgMgdl = 65.0), s.curve), fresh = false)
        settle(400L)
        assertThat(card()).isNull()
    }

    @Test
    fun `Back folds the card and stays in Calm home`() {
        show("01g_carbs_trace")
        tap(CalmTags.FACTS_IOB)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle(400L)
        assertThat(card()).isNull()
        assertThat(compose.activity.isFinishing).isFalse()
        assertThat(node(CalmTags.BTN_INSULIN)).isNotNull()
    }

    @Test
    fun `Enter on the focused pill toggles its card`() {
        show("01g_carbs_trace")
        compose.onNodeWithTag(CalmTags.FACTS_IOB).requestFocus()
        compose.onNodeWithTag(CalmTags.FACTS_IOB).performKeyInput { pressKey(Key.Enter) }
        settle(400L)
        assertThat(card()).isNotNull()
        compose.onNodeWithTag(CalmTags.FACTS_IOB).performKeyInput { pressKey(Key.Escape) }
        settle(400L)
        assertThat(card()).isNull()
    }

    // ---------------------------------------------------------------- the room rule on the screen

    @Test
    fun `with a LOW row the card floats above the row, the row and the hero are never covered`() {
        HeroDevice.entries.forEach { design ->
            show("03b_low_carbs_required", design = design)
            tap(CalmTags.FACTS_IOB)
            val c = checkNotNull(card()) { "$design: no card" }
            val row = checkNotNull(node(CalmTags.CONTEXT_ROW))
            val hero = checkNotNull(node(CalmTags.HERO))
            assertWithMessage("$design: card over the row").that(c.bottom()).isAtMost(row.top() + 0.5f)
            assertWithMessage("$design: card under the hero").that(c.top()).isAtLeast(hero.bottom() + FactsCardMetrics.MARGIN.value - 0.5f)
            // the row's verb still works with the card open (non-modal)
            assertThat(node(CalmTags.ROW1)!!.bottom()).isAtMost(c.top())
        }
    }

    // ---------------------------------------------------------------- TalkBack

    @Test
    fun `semantics - a button with all the card's words, details shown or hidden, the card not read twice`() {
        show("01g_carbs_trace")
        val iob = compose.onNodeWithTag(CalmTags.FACTS_IOB).fetchSemanticsNode().config
        assertThat(iob.getOrNull(SemanticsProperties.Role)).isEqualTo(Role.Button)
        val words = iob.getOrNull(SemanticsProperties.ContentDescription)!!.joinToString()
        assertThat(words).startsWith("Active insulin 1,25 units.")
        assertThat(words).contains("Active carbs 43 grams.")
        assertThat(words).contains("Last bolus 1,0 units at 13:50, 42 minutes ago.")
        assertThat(words).contains("Carbs 45 grams entered 3 minutes ago.")
        assertThat(iob.getOrNull(SemanticsProperties.StateDescription)).isEqualTo("Details hidden")
        assertThat(iob.getOrNull(SemanticsActions.OnClick)?.label).isEqualTo("Show details")
        tap(CalmTags.FACTS_IOB)
        val open = compose.onNodeWithTag(CalmTags.FACTS_IOB).fetchSemanticsNode().config
        assertThat(open.getOrNull(SemanticsProperties.StateDescription)).isEqualTo("Details shown")
        assertThat(open.getOrNull(SemanticsActions.OnClick)?.label).isEqualTo("Hide details")
        // the card: no words of its own in TalkBack's (merged) tree
        val cardNode = compose.onNodeWithTag(CalmTags.FACTS_CARD_IOB).fetchSemanticsNode()
        assertThat(cardNode.config.getOrNull(SemanticsProperties.ContentDescription)).isNull()
        assertThat(cardNode.config.getOrNull(SemanticsProperties.Text)).isNull()
        assertThat(cardNode.children).isEmpty()
    }

    @Test
    fun `semantics - the TT pill says source and end, its custom action changes or ends the target`() {
        show("07b_target_running")
        val tt = compose.onNodeWithTag(CalmTags.FACTS_TARGET).fetchSemanticsNode().config
        val words = tt.getOrNull(SemanticsProperties.ContentDescription)!!.joinToString()
        assertThat(words).startsWith("Temporary target 7,8, Activity · set by you, until 15:44, 1 hour 12 minutes left.")
        assertThat(words).contains("Then the profile target 5,5.")
        val action = tt.getOrNull(SemanticsActions.CustomActions)!!.single()
        assertThat(action.label).isEqualTo("Change or end target")
        compose.runOnUiThread { action.action() }
        settle()
        // the Target button's own way: a running TT goes straight to the stock screen
        assertThat(sent).containsExactly("tt")
    }

    @Test
    @Config(qualifiers = "de-w384dp-h776dp-xhdpi")
    fun `semantics in German`() {
        val s = screen("07b_target_running", Locale.GERMAN)
        show(Shown(s.input, s.curve, Locale.GERMAN))
        val iob = compose.onNodeWithTag(CalmTags.FACTS_IOB).fetchSemanticsNode().config
        assertThat(iob.getOrNull(SemanticsProperties.ContentDescription)!!.joinToString()).startsWith("Aktives Insulin 1,25 Einheiten.")
        assertThat(iob.getOrNull(SemanticsProperties.StateDescription)).isEqualTo("Details verborgen")
        val tt = compose.onNodeWithTag(CalmTags.FACTS_TARGET).fetchSemanticsNode().config
        assertThat(tt.getOrNull(SemanticsProperties.ContentDescription)!!.joinToString()).startsWith("Temporäres Ziel 7,8")
        assertThat(tt.getOrNull(SemanticsActions.CustomActions)!!.single().label).isEqualTo("Ziel ändern oder beenden")
    }

    // ---------------------------------------------------------------- every fixture, every design

    /**
     * Never hide (§11): the IOB pill at rest, directly above Insulin; a running TT's pill on Target's side with its
     * value and "TT". Fit: the IOB and the TT card open at a level of 0 to 4 (never level 5, no room) in every fixture.
     */
    private fun everyFixture(l: Locale, font: Float) {
        val bad = mutableListOf<String>()
        val levels = mutableListOf<String>()
        var discChecks = 0
        ShipFixtures.screens(l).filter { it.sheet == CalmSheet.NONE }.forEach { s ->
            HeroDevice.entries.forEach { design ->
                show(Shown(s.input, s.curve, l, font, design))
                val where = "${s.name} $design"
                val state = CalmStateMapper.map(s.input)
                val iob = node(CalmTags.FACTS_IOB)
                val insulin = node(CalmTags.BTN_INSULIN)
                when {
                    iob == null                              -> bad += "$where: no IOB pill"
                    // viewing only: no Insulin button, the pill stays
                    insulin == null                          -> Unit
                    iob.bottom() > insulin.top() + 0.5f      -> bad += "$where: the IOB pill is not above Insulin"
                    iob.top() < insulin.top() - 60f          -> bad += "$where: the IOB pill is not directly above Insulin (${insulin.top() - iob.top()} dp)"
                    kotlin.math.abs(iob.left() - insulin.left()) > 1f -> bad += "$where: the IOB pill is not on Insulin's side"
                }
                if (state.facts.tt != null) {
                    val tt = node(CalmTags.FACTS_TARGET, merged = true)
                    val target = node(CalmTags.BTN_TARGET)
                    val words = tt?.config?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
                    val drawn = node(CalmTags.FACTS_TARGET)?.let { n -> texts(n) }.orEmpty()
                    if (tt == null || target == null || kotlin.math.abs(tt.left() - target.left()) > 1f) bad += "$where: no TT pill on Target's side"
                    else if (!drawn.contains("TT")) bad += "$where: the TT pill does not say TT ($drawn / $words)"
                }
                // review 1610: in Orbit an open card never covers its own (lit) disc while the ring is drawn; only in the
                // compact disc row (no ring), where nothing else fits, it may (the last resort, so a card opens)
                val ringDrawn = design == HeroDevice.C_ORBIT && run {
                    // on the ring COB sits at the top and IOB at the bottom; in the compact row they share a line
                    val cob = node(discTag(DiscStation.COB))
                    val iob = node(discTag(DiscStation.IOB))
                    cob != null && iob != null && kotlin.math.abs(dp(cob.boundsInRoot.center.y - iob.boundsInRoot.center.y)) > 10f
                }
                fun ownDisc(station: DiscStation): (SemanticsNode) -> Unit = { open ->
                    if (ringDrawn) node(discTag(station))?.let { disc ->
                        discChecks++
                        if (open.boundsInRoot.overlaps(disc.boundsInRoot)) bad += "$where: the open card covers its own $station disc"
                    }
                }
                val iobLevel = reveal(CalmTags.FACTS_IOB, CalmTags.FACTS_CARD_IOB, ownDisc(DiscStation.IOB))
                if (iobLevel == null) {
                    bad += "$where: the IOB card did not open (no room)"
                    System.getProperty("kusi.calmhome.renderDir")?.let { dir ->
                        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
                        java.io.File(dir).mkdirs()
                        java.io.FileOutputStream(java.io.File(dir, "noroom_${s.name}_$design.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
                val ttLevel = if (state.facts.tt != null || state.facts.profileText != null) reveal(CalmTags.FACTS_TARGET, CalmTags.FACTS_CARD_TARGET, ownDisc(DiscStation.TARGET)).also {
                    if (it == null) bad += "$where: the TT card did not open (no room)"
                } else null
                levels += "$where: IOB $iobLevel, TT ${ttLevel ?: "-"}"
            }
        }
        println("FactsCompact levels ($l, font $font):\n" + levels.joinToString("\n"))
        assertWithMessage("facts compact").that(bad).isEmpty()
        assertWithMessage("Orbit cards checked against their disc").that(discChecks).isGreaterThan(20)
    }

    /** The drawn words under [n] (the pill's Text, unmerged) */
    private fun texts(n: SemanticsNode): String =
        (n.config.getOrNull(SemanticsProperties.Text)?.joinToString().orEmpty()) + n.children.joinToString("") { texts(it) }

    /** Opens the card of [pill], reads its level, checks it ([onOpen]), folds it again; null = it did not open */
    private fun reveal(pill: String, cardTag: String, onOpen: (SemanticsNode) -> Unit = {}): Int? {
        if (node(pill) == null) return null
        tap(pill)
        val l = level(cardTag)
        node(cardTag)?.let(onOpen)
        if (node(cardTag) != null) tap(pill)
        return l
    }

    @Test
    fun `every fixture and design - the pills above their buttons, the cards open, 776 dp English font 1,0`() = everyFixture(Locale.ENGLISH, 1f)

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `every fixture and design - the pills above their buttons, the cards open, 745 dp German font 1,3`() = everyFixture(Locale.GERMAN, 1.3f)

    // ---------------------------------------------------------------- the freed height (§6 acceptance)

    /**
     * §6: in S1, S8bf, LOW, stale and at DE 1,3, at 745 and 776 dp, no empty band over 24 dp under the curve while the
     * curve is below its cap (once it has its largest form the rest is the calm air the layout shares out; Glass: inside
     * its card, so never a band under it, review 1610; Orbit: never more air under the ring than over it). Prints the
     * curve's value area and the hero's height per design.
     */
    private fun acceptance(l: Locale, font: Float) {
        val bad = mutableListOf<String>()
        val forecast = screen("07b_target_running", l).let { s ->
            s.copy(name = "S8bf", input = s.input.copy(forecastSetting = true, hasPrediction = s.curve.forecast.isNotEmpty()), curve = s.curve.copy(forecastSetting = true))
        }
        val shots = listOf(screen("01_in_range", l), forecast, screen("03b_low_carbs_required", l), screen("04_no_glucose_20min", l))
        shots.forEach { s ->
            HeroDevice.entries.forEach { design ->
                show(Shown(s.input, s.curve, l, font, design))
                val where = "${s.name} $design"
                val middle = node(CalmTags.MIDDLE) ?: return@forEach run { bad += "$where: no middle" }
                val ring = node(CalmTags.ORBIT_RING)?.takeIf { it.size.height > 0 }
                if (ring != null) {
                    val below = middle.bottom() - ring.bottom()
                    val above = ring.top() - middle.top()
                    if (below > above + 1f) bad += "$where: $below dp under the ring, $above over it"
                    println("FactsCompact band $where: ring ${dp(ring.size.height.toFloat())} dp, air $above / $below dp")
                    return@forEach
                }
                val plot = node(CurveTags.PLOT)?.takeIf { it.size.height > 0 }
                if (plot == null) {
                    println("FactsCompact band $where: the summary line")
                    return@forEach
                }
                val d = Density(compose.density.density, font)
                val value = dp(plot.size.height.toFloat()) - CurveMetrics.plotChrome(d, CalmStyles.of(design).curve).value
                val cap = CalmStyles.of(design).curve.valueMax.value
                val band = middle.bottom() - plot.bottom()
                val glassPad = if (design == HeroDevice.B_CARD) GlassCard.CURVE_PAD_BOTTOM.value else 0f
                // two glasses: G2 takes what is left beyond the cap inside it, so no band under it even at the cap
                val capped = value >= cap - 1f && design != HeroDevice.B_CARD
                if (band - glassPad > CalmFit.MAX_EMPTY_BAND.value + 0.5f && !capped) bad += "$where: a band of $band dp under a curve of $value dp (cap $cap)"
                println("FactsCompact band $where: curve value area $value dp (cap $cap), band $band dp, hero ${node(CalmTags.HERO)?.let { dp(it.size.height.toFloat()) }} dp")
            }
        }
        assertWithMessage("bands").that(bad).isEmpty()
    }

    @Test
    fun `section 6 acceptance - no band over 24 dp under a curve below its cap, 776 dp English`() = acceptance(Locale.ENGLISH, 1f)

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `section 6 acceptance - no band over 24 dp under a curve below its cap, 745 dp German font 1,3`() = acceptance(Locale.GERMAN, 1.3f)
}
