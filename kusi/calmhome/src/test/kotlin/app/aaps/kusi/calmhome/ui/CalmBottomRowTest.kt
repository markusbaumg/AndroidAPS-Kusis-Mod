package app.aaps.kusi.calmhome.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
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
 * Distinct designs (29 Nov 2026), the layout change: the status row is the full-width top element; **Full AAPS** (left)
 * and **More** (right) are the bottom row's matching add-on pair, the notes chip and the stock pump activity between
 * them. The pair reads as two buttons, has the same size and sits at the same place in every design (the thumb
 * geometry is shared); the fit keeps every part whole at font 1,3 in English and German, with notes and a pump
 * activity; N3 marks an IMPORTANT note with a shape; R1 puts a chevron after a red capsule segment that has an action.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h745dp-xhdpi")
class CalmBottomRowTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private val sent = mutableListOf<String>()
    private var design by mutableStateOf(CalmHeroDevice.DEFAULT)

    /** What is shown; the content is set once (a test rule takes one setContent) and follows this */
    private data class Shown(val fixture: String, val locale: Locale, val fontScale: Float, val pump: Boolean, val transform: (CalmInput) -> CalmInput)

    private var shown by mutableStateOf<Shown?>(null)

    private fun show(
        fixture: String, locale: Locale = Locale.ENGLISH, fontScale: Float = 1f, pump: Boolean = false,
        transform: (CalmInput) -> CalmInput = { it }
    ) {
        val first = shown == null
        shown = Shown(fixture, locale, fontScale, pump, transform)
        if (first) compose.setContent {
            val s = shown!!
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, s.fontScale)) {
                val f = CalmFixtures.all(s.locale).first { it.name == s.fixture }
                key(design, s) {
                    CalmHome(
                        state = CalmStateMapper.map(s.transform(f.input)),
                        curve = f.curve,
                        colors = CalmPalette.Dark,
                        format = CalmFormat(s.locale) { "14:00" },
                        callbacks = CalmFixtures.allCallbacks(sent),
                        more = CalmFixtures.more(),
                        glance = CalmFixtures.GLANCE,
                        // the stock pump-activity button (SmallFloatingActionButton, 40 dp in a 48 dp target): a stand-in
                        pumpActivity = { if (s.pump) Box(Modifier.size(48.dp).testTag(PUMP)) },
                        device = design
                    )
                }
            }
        }
        settle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 200L)
        compose.waitForIdle()
    }

    private fun bounds(tag: String): Rect = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    private fun has(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun dp(px: Float) = px / compose.density.density

    private fun notes(level: NotificationLevel, n: Int = 2): (CalmInput) -> CalmInput = { i ->
        i.copy(notes = (1..n).map { Note(NotificationId.LOOP_NOT_RUNNING, level, "info $it", i.now - it * 60_000L) })
    }

    @Test
    fun `Full AAPS and More read as two buttons, the same size, at the same place in every design`() {
        show("01_in_range")
        val geometry = HeroDevice.entries.map { d ->
            design = d
            settle()
            val full = compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).fetchSemanticsNode()
            val more = compose.onNodeWithTag(CalmTags.MORE).fetchSemanticsNode()
            assertWithMessage("$d Full AAPS").that(full.config[SemanticsProperties.Role]).isEqualTo(Role.Button)
            assertWithMessage("$d Full AAPS").that(full.config[SemanticsProperties.ContentDescription]).containsExactly("Full AAPS")
            assertWithMessage("$d More").that(more.config[SemanticsProperties.Role]).isEqualTo(Role.Button)
            assertWithMessage("$d More").that(more.config[SemanticsProperties.ContentDescription]).containsExactly("More: loop and pump, actions, devices, last 24 hours")
            // the same chip: equal widths when they fit (no notes here), the same height, one row
            assertWithMessage("$d pair size").that(full.size).isEqualTo(more.size)
            assertWithMessage("$d pair row").that(full.boundsInRoot.top).isEqualTo(more.boundsInRoot.top)
            // on the gutters: Full AAPS at the left one, More at the right one (20 dp each)
            val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
            assertWithMessage("$d Full AAPS left").that(dp(full.boundsInRoot.left - root.left)).isWithin(0.5f).of(CalmSize.GUTTER.value)
            assertWithMessage("$d More right").that(dp(root.right - more.boundsInRoot.right)).isWithin(0.5f).of(CalmSize.GUTTER.value)
            // clearly secondary: under Insulin and Target, a 32 dp pill against their 56 dp
            assertWithMessage("$d under the buttons").that(full.boundsInRoot.top).isAtLeast(bounds(CalmTags.BTN_INSULIN).bottom)
            listOf(bounds(CalmTags.BTN_INSULIN), bounds(CalmTags.BTN_TARGET), full.boundsInRoot, more.boundsInRoot)
        }
        // the thumb geometry is shared: Insulin, Target, Full AAPS and More are where they are in all four designs
        assertThat(geometry.distinct()).hasSize(1)
        assertThat(CalmSize.PAIR_CHIP.value).isLessThan(ThumbMetrics.BUTTON_HEIGHT.value)
    }

    /**
     * Review 1609: the drawn pills (36 dp in their 48 dp targets) ended flush on the navigation bar. Now 32 dp, 12 dp
     * under Insulin and Target and at least 4 dp over the screen's bottom edge, in every design, the targets whole
     */
    @Test
    fun `the drawn pair keeps 12 dp under Insulin and Target and 4 dp over the bottom edge, in every design`() {
        show("01_in_range", transform = notes(NotificationLevel.NORMAL, n = 2))
        HeroDevice.entries.forEach { d ->
            design = d
            settle()
            val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
            val buttons = maxOf(bounds(CalmTags.BTN_INSULIN).bottom, bounds(CalmTags.BTN_TARGET).bottom)
            listOf(CalmTags.FULL_AAPS_PILL, CalmTags.MORE).forEach { tag ->
                val target = bounds(tag)
                // the drawn pill: centred in its target, DOCK_DROP lower (PairChip)
                val top = dp(target.top) + (dp(target.height) - CalmSize.PAIR_CHIP.value) / 2f + ThumbMetrics.DOCK_DROP.value
                val bottom = top + CalmSize.PAIR_CHIP.value
                assertWithMessage("$d $tag over the buttons").that(top - dp(buttons)).isAtLeast(11.5f)
                assertWithMessage("$d $tag over the bottom edge").that(dp(root.bottom) - bottom).isAtLeast(3.5f)
                assertWithMessage("$d $tag target whole").that(target.bottom).isAtMost(root.bottom + 0.5f)
                assertWithMessage("$d $tag target").that(dp(target.height)).isAtLeast(47.5f)
            }
            // the notes chip (32 dp) on the pair's centre line
            val notes = bounds(CalmTags.NOTES_CHIP)
            val notesCentre = dp(notes.top + notes.bottom) / 2f + ThumbMetrics.DOCK_DROP.value
            val pair = bounds(CalmTags.MORE)
            val pairCentre = dp(pair.top + pair.bottom) / 2f + ThumbMetrics.DOCK_DROP.value
            assertWithMessage("$d notes on the pair's line").that(notesCentre).isWithin(0.75f).of(pairCentre)
        }
        assertThat(ThumbMetrics.DOCK_DROP.value).isWithin(0.01f).of(4f)
    }

    @Test
    fun `the bottom row keeps every part whole at font 1,3 with notes and the pump activity, in English and German`() {
        listOf(Locale.ENGLISH, Locale.GERMAN).forEach { locale ->
            listOf(NotificationLevel.NORMAL, NotificationLevel.IMPORTANT).forEach { level ->
                show("05_pod_fault", locale, fontScale = 1.3f, pump = true, transform = notes(level, n = 12))
                val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
                val full = bounds(CalmTags.FULL_AAPS_PILL)
                val notes = bounds(CalmTags.NOTES_CHIP)
                val pump = bounds(PUMP)
                val more = bounds(CalmTags.MORE)
                val where = "$locale $level"
                // left to right, none overlapping, 8 dp apart at least, all inside the screen
                listOf(full, notes, pump, more).zipWithNext().forEach { (a, b) -> assertWithMessage("$where order").that(dp(b.left - a.right)).isAtLeast(7.5f) }
                assertWithMessage("$where left").that(full.left).isAtLeast(root.left)
                assertWithMessage("$where right").that(more.right).isAtMost(root.right)
                listOf(full, notes, pump, more).forEach { assertWithMessage("$where touch").that(dp(it.height)).isAtLeast(47.5f) }
                assertWithMessage("$where Full AAPS width").that(dp(full.width)).isAtLeast(47.5f)
                // never cut: the clip audit finds nothing in the whole screen
                assertWithMessage(where).that(ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())).isEmpty()
                // N3: the IMPORTANT note carries its "!" (a shape, not colour alone), a plain one does not
                assertWithMessage("$where glyph").that(has(CalmTags.NOTES_GLYPH)).isEqualTo(level == NotificationLevel.IMPORTANT)
            }
        }
    }

    @Test
    fun `the pair keeps its equal widths with a note while they fit, at least 104 dp`() {
        show("01_in_range", transform = notes(NotificationLevel.NORMAL, n = 1))
        assertThat(bounds(CalmTags.FULL_AAPS_PILL).width).isEqualTo(bounds(CalmTags.MORE).width)
        assertThat(dp(bounds(CalmTags.MORE).width)).isAtLeast(CalmSize.PAIR_MIN_WIDTH.value - 0.5f)
    }

    @Test
    fun `R1 - a red capsule segment with an action carries a chevron, calm has none`() {
        show("01_in_range")
        assertThat(has(CapsuleTags.CHEVRON)).isFalse()
        show("05_pod_fault")
        // a pod fault: Pod "Fault" and the Loop in red, both tappable, both with a chevron, inside the status row, which
        // spans the screen between the gutters
        val chevrons = compose.onAllNodesWithTag(CapsuleTags.CHEVRON, useUnmergedTree = true).fetchSemanticsNodes()
        assertThat(chevrons).hasSize(2)
        val row = bounds(CalmTags.ROW1)
        chevrons.forEach { assertThat(row.contains(it.boundsInRoot.center)).isTrue() }
        assertThat(dp(chevrons.first().size.width.toFloat())).isWithin(0.5f).of(CalmSize.SEGMENT_CHEVRON.value)
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertThat(dp(row.width)).isWithin(1f).of(dp(root.width) - 2 * CalmSize.GUTTER.value)
    }

    private companion object {

        const val PUMP = "test_pump_activity"
    }
}
