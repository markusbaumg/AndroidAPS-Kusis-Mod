package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.CurveRange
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
import java.util.Locale
import java.util.TimeZone

/**
 * Step 5 essentials (design §10 step 5): TalkBack order (URGENT first) and spoken labels, no clipped text at font
 * scale 2,0, every tap target at least 48 dp, no endless animation, and the curve does not recompose on the age tick.
 * The hero's caption, the URGENT order and the font-2 clip run in every design (review: Family only before).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class CalmA11yTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private val sent = mutableListOf<String>()
    private var frame by mutableStateOf<Pair<String, CalmSheet>>("01_in_range" to CalmSheet.NONE)
    private var design by mutableStateOf(CalmHeroDevice.DEFAULT)

    private fun show(fixture: String, sheet: CalmSheet = CalmSheet.NONE, fontScale: Float = 1f, device: HeroDevice = CalmHeroDevice.DEFAULT) {
        frame = fixture to sheet
        design = device
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                val (name, s) = frame
                val f = CalmFixtures.all(Locale.ENGLISH).first { it.name == name }
                key(name, s) {
                    CalmHome(
                        state = CalmStateMapper.map(f.input),
                        curve = f.curve,
                        colors = CalmPalette.Dark,
                        format = CalmFormat(Locale.ENGLISH) { "14:00" },
                        callbacks = CalmFixtures.allCallbacks(sent),
                        more = CalmFixtures.more(),
                        glance = CalmFixtures.GLANCE,
                        initialSheet = s,
                        device = design
                    )
                }
            }
        }
        settle()
    }

    private fun next(fixture: String, sheet: CalmSheet = CalmSheet.NONE) {
        frame = fixture to sheet
        settle()
    }

    /** The next design on the same screen (the setting changes live) */
    private fun nextDesign(device: HeroDevice) {
        design = device
        settle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 200L)
        compose.waitForIdle()
    }

    private fun SemanticsNode.allNodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.allNodes() }

    private fun unmerged(): List<SemanticsNode> = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().allNodes()

    // ---------------------------------------------------------------- TalkBack

    @Test
    fun `the URGENT banner is read first, then an urgent low, inside one traversal group, in every design`() {
        show("05_pod_fault")
        HeroDevice.entries.forEach { device ->
            nextDesign(device)
            next("05_pod_fault")
            val screen = compose.onNodeWithTag(CalmTags.SCREEN).fetchSemanticsNode()
            assertWithMessage("$device").that(screen.config.getOrNull(SemanticsProperties.IsTraversalGroup)).isTrue()
            val banner = compose.onNodeWithTag(CalmTags.BANNER, useUnmergedTree = true).fetchSemanticsNode()
            assertWithMessage("$device").that(banner.config.getOrNull(SemanticsProperties.TraversalIndex)).isEqualTo(TRAVERSAL_URGENT)
            next("03_urgent_low_night")
            val hero = compose.onNodeWithTag(CalmTags.HERO).fetchSemanticsNode()
            assertWithMessage("$device").that(hero.config.getOrNull(SemanticsProperties.TraversalIndex)).isEqualTo(TRAVERSAL_URGENT_LOW)
            // the urgent low is spoken in words, whatever shape the design gives it
            assertWithMessage("$device").that(hero.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()).contains("URGENT LOW")
            assertThat(TRAVERSAL_URGENT).isLessThan(TRAVERSAL_URGENT_LOW)
            // in range, the hero keeps the normal order
            next("01_in_range")
            assertWithMessage("$device").that(compose.onNodeWithTag(CalmTags.HERO).fetchSemanticsNode().config.getOrNull(SemanticsProperties.TraversalIndex)).isNull()
        }
    }

    @Test
    fun `the hero speaks the same caption in every design, the words inside a frame are not read twice`() {
        show("01_in_range")
        HeroDevice.entries.forEach { device ->
            nextDesign(device)
            compose.onNodeWithContentDescription("7,1 millimoles per litre, In range, steady, 1 minute ago").assertIsDisplayed()
        }
        next("04_no_glucose_20min")
        val captions = HeroDevice.entries.map { device ->
            nextDesign(device)
            compose.onNodeWithTag(CalmTags.HERO).fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
        }
        assertWithMessage("no data, per design").that(captions.distinct()).hasSize(1)
    }

    @Test
    fun `the capsule, the hero and the curve speak in words`() {
        show("01_in_range")
        compose.onNodeWithContentDescription("Loop, 1 minute").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pod, 1 day 4 hours left").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sensor, 9 days left").assertIsDisplayed()
        compose.onNodeWithContentDescription("7,1 millimoles per litre, In range, steady, 1 minute ago").assertIsDisplayed()
        compose.onNodeWithContentDescription("Glucose, last 3 hours", substring = true).assertIsDisplayed()
        // redesign: no range chip; a double tap on the curve (TalkBack: its click) cycles the range, More is the tap path
        val plot = compose.onNodeWithTag(CurveTags.PLOT).fetchSemanticsNode()
        assertThat(plot.config[SemanticsActions.OnClick].label).isEqualTo("show 3, 12 or 24 hours")
        compose.onNodeWithContentDescription("More: loop and pump, actions, devices, last 24 hours").assertIsDisplayed()
    }

    @Test
    fun `Glass - the curve glass keeps the cycle action, the range chip and the hour labels are not nodes`() {
        show("01_in_range", device = HeroDevice.B_CARD)
        compose.onNodeWithContentDescription("Glucose, last 3 hours", substring = true).assertIsDisplayed()
        val plot = compose.onNodeWithTag(CurveTags.PLOT).fetchSemanticsNode()
        assertThat(plot.config[SemanticsActions.OnClick].label).isEqualTo("show 3, 12 or 24 hours")
        // the chip is on the screen but cleared from semantics, as TalkBack sees the tree (settled: hidden, no text, no
        // child); the hour labels are drawn
        val chip = compose.onNodeWithTag(CurveTags.RANGE_CHIP).fetchSemanticsNode()
        assertThat(chip.config.getOrNull(SemanticsProperties.ContentDescription)).isNull()
        assertThat(chip.config.getOrNull(SemanticsProperties.Text)).isNull()
        assertThat(chip.config.contains(SemanticsProperties.HideFromAccessibility)).isTrue()
        assertThat(chip.children).isEmpty()
        compose.onAllNodesWithText("3 h").assertCountEquals(0)
    }

    @Test
    fun `a locked button announces its reason, a hold has its own label`() {
        show("05_pod_fault")
        compose.onNodeWithContentDescription("Insulin, locked", substring = true).assertIsDisplayed()
        // code review F6 (build 1615): the locked button's hold explains the lock, as its tap does
        val locked = compose.onNodeWithTag(CalmTags.BTN_INSULIN).fetchSemanticsNode()
        assertThat(locked.config.getOrNull(SemanticsActions.OnLongClick)?.label).isEqualTo("show why it is locked")
        // owner, 30 Nov 2026: in a low Insulin is not locked and says only "Insulin"
        next("03_urgent_low_night")
        compose.onNodeWithContentDescription("Insulin, locked", substring = true).assertDoesNotExist()
        val low = compose.onNodeWithTag(CalmTags.BTN_INSULIN).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        assertThat(low).startsWith("Insulin")
        assertThat(low).doesNotContain("ocked")
        next("01_in_range")
        val insulin = compose.onNodeWithTag(CalmTags.BTN_INSULIN).fetchSemanticsNode()
        assertThat(insulin.config.getOrNull(SemanticsActions.OnLongClick)?.label).isEqualTo("open the calculator")
        val target = compose.onNodeWithTag(CalmTags.BTN_TARGET).fetchSemanticsNode()
        assertThat(target.config.getOrNull(SemanticsActions.OnLongClick)?.label).isEqualTo("open the temp-target screen")
    }

    // ---------------------------------------------------------------- size

    /** Every node that acts on a tap has a 48 × 48 dp touch target */
    private fun assertTouchTargets(where: String) {
        val min = 48f * compose.activity.resources.displayMetrics.density - 1f
        val small = compose.onRoot().fetchSemanticsNode().allNodes()
            .filter { hasClickAction().matches(it) }
            // scrolled out of a sheet: not on the screen now, checked when scrolled in (zero area)
            .filter { it.touchBoundsInRoot.width > 0f && it.touchBoundsInRoot.height > 0f }
            .filter { it.touchBoundsInRoot.width < min || it.touchBoundsInRoot.height < min }
            .map { (it.config.getOrNull(SemanticsProperties.TestTag) ?: it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text) + " " + it.touchBoundsInRoot }
        assertWithMessage("$where: tap targets under 48 dp").that(small).isEmpty()
    }

    @Test
    fun `every tap target is at least 48 dp, on the screen and on the sheets`() {
        show("01_in_range")
        assertTouchTargets("01")
        listOf("05_pod_fault", "05b_loop_paused", "06c_bolus_running", "04_no_glucose_20min", "03_urgent_low_night").forEach {
            next(it); assertTouchTargets(it)
        }
        listOf(CalmSheet.MORE, CalmSheet.GLANCE, CalmSheet.INSULIN, CalmSheet.TARGET).forEach {
            next("01_in_range", it); assertTouchTargets("01 + $it")
        }
    }

    /** Text nodes whose layout was cut (ellipsis or lines past the box) */
    private fun clipped(): List<String> = unmerged().mapNotNull { node ->
        // the URGENT banner's AAPS text may give way with "…" under its title on a full screen (CalmFit); the notes have it all
        if (node.config.getOrNull(SemanticsProperties.TestTag) == CalmTags.BANNER_TEXT) return@mapNotNull null
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult) ?: return@mapNotNull null
        val results = mutableListOf<TextLayoutResult>()
        action.action?.invoke(results)
        // cut = more lines than allowed (ellipsis). (didOverflowWidth compares with the constraint here, not usable.)
        results.filter { it.multiParagraph.didExceedMaxLines }.map { it.layoutInput.text.text }.firstOrNull()
    }

    @Test
    fun `nothing is clipped at font scale 2`() {
        show("01_in_range", fontScale = 2f)
        val found = mutableMapOf<String, List<String>>()
        fun check(name: String) = clipped().takeIf { it.isNotEmpty() }?.let { found[name] = it }
        check("01")
        listOf("02_high_rising", "03_urgent_low_night", "04_no_glucose_20min", "05_pod_fault", "05b_loop_paused", "05c_loop_not_running", "06c_bolus_running").forEach {
            next(it); check(it)
        }
        listOf(CalmSheet.MORE, CalmSheet.GLANCE, CalmSheet.INSULIN, CalmSheet.TARGET).forEach {
            next("01_in_range", it); check("01 + $it")
        }
        assertWithMessage("clipped text at font scale 2").that(found).isEmpty()
    }

    @Test
    fun `nothing is clipped at font scale 2 in Halo, Glass and Orbit, words inside their frames included`() {
        val found = mutableMapOf<String, List<String>>()
        val designs = HeroDevice.entries.filter { it != CalmHeroDevice.DEFAULT }
        // one content per test (the rule allows one setContent): the design changes live, as the setting does
        show("01_in_range", fontScale = 2f, device = designs.first())
        designs.forEach { device ->
            nextDesign(device)
            next("01_in_range")
            fun check(name: String) = clipped().takeIf { it.isNotEmpty() }?.let { found["$device $name"] = it }
            check("01")
            listOf("02_high_rising", "03_urgent_low_night", "04_no_glucose_20min", "05_pod_fault", "05b_loop_paused", "05c_loop_not_running", "06c_bolus_running").forEach {
                next(it); check(it)
            }
        }
        assertWithMessage("clipped text at font scale 2").that(found).isEmpty()
    }

    /**
     * Review of steps 1–5: at 832 dp this passed while the real S24 squeezed More and the notes chip to 0,5 dp. Now at
     * the real phone's smallest height (745 dp: 832 minus the status bar and the three-button bar), the fullest screen,
     * font 2,0: every control keeps its size. CalmFitTest checks every screen at 776 and 745 dp, 1,0 to 1,3, EN and DE.
     */
    @Test
    @Config(qualifiers = "w384dp-h745dp-xhdpi")
    fun `at font scale 2 the thumb zone stays on the screen and keeps its size`() {
        show("05_pod_fault", fontScale = 2f)
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val dp = compose.density.density
        listOf(CalmTags.BTN_INSULIN, CalmTags.BTN_TARGET, CalmTags.MORE, CalmTags.NOTES_CHIP, CalmTags.FULL_AAPS_PILL).forEach { tag ->
            val b = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertWithMessage(tag).that(b.bottom).isAtMost(root.bottom + 0.5f)
            assertWithMessage(tag).that(b.top).isAtLeast(root.top)
            assertWithMessage("$tag height in dp").that(b.height / dp).isAtLeast(47.5f)
            assertWithMessage("$tag width in dp").that(b.width / dp).isAtLeast(47.5f)
        }
        // the bottom row keeps its three parts apart at font 2,0 (measured, never cut, never overlapping)
        val full = compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).fetchSemanticsNode().boundsInRoot
        val notes = compose.onNodeWithTag(CalmTags.NOTES_CHIP).fetchSemanticsNode().boundsInRoot
        val more = compose.onNodeWithTag(CalmTags.MORE).fetchSemanticsNode().boundsInRoot
        assertThat(full.right).isAtMost(notes.left)
        assertThat(notes.right).isAtMost(more.left)
        listOf(CalmTags.BTN_INSULIN, CalmTags.BTN_TARGET).forEach { tag ->
            assertWithMessage("$tag height in dp").that(compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.height / dp).isAtLeast(55.5f)
        }
    }

    // ---------------------------------------------------------------- battery

    @Test
    fun `no endless animation - every screen and sheet becomes idle`() {
        compose.mainClock.autoAdvance = true
        show("01_in_range")
        listOf("03_urgent_low_night", "05_pod_fault", "06c_bolus_running").forEach { next(it) }
        listOf(CalmSheet.MORE, CalmSheet.GLANCE, CalmSheet.INSULIN).forEach { next("01_in_range", it) }
        // waitForIdle returns only when no frame is pending: an endless animation would never get there
        compose.waitForIdle()
    }

    @Test
    fun `the curve does not recompose on the 30 s age tick, only on new data`() {
        val f = CalmFixtures.all(Locale.ENGLISH).first { it.name == "01_in_range" }
        val state = CalmStateMapper.map(f.input)
        var data by mutableStateOf(f.curve)
        compose.setContent {
            CompositionLocalProvider(LocalCalmColors provides CalmPalette.Dark, LocalCalmFormat provides CalmFormat(Locale.ENGLISH) { "14:00" }) {
                CalmCurve(data, state.hero, showForecast = true, mmol = true, range = CurveRange.H3, onRangeCycle = {})
            }
        }
        compose.waitForIdle()
        val start = CurveProbe.plotCompositions
        // 14:32 → 14:32:30 → 14:33 → 14:34: the age ticks, no new data
        listOf(30_000L, 60_000L, 120_000L).forEach { dt ->
            data = f.curve.copy(now = f.curve.now + dt)
            compose.waitForIdle()
        }
        assertThat(CurveProbe.plotCompositions).isEqualTo(start)
        // a new reading: the plot is drawn again, once
        data = data.copy(readings = data.readings + CurvePoint(data.now, data.readings.last().mgdl + 3.0))
        compose.waitForIdle()
        assertThat(CurveProbe.plotCompositions).isEqualTo(start + 1)
        // the right edge moves in 5 min steps: past 14:35 the plot moves once
        data = data.copy(now = f.curve.now + 4 * 60_000L)
        compose.waitForIdle()
        assertThat(CurveProbe.plotCompositions).isEqualTo(start + 2)
    }
}
