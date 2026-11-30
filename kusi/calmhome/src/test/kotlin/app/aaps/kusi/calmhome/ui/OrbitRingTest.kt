package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * C "Orbit" with satellites (SPEC orbit-watch, 30 Nov 2026): the ring at its full size, the discs' words for TalkBack and
 * their order, the tap guard (spec check M11), the row under the digits (M2), the air under the ring (M10) and the
 * forms of LOW and URGENT LOW (M1). Display only: no disc doses, changes a target or holds a long press.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class OrbitRingTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private val sent = mutableListOf<String>()
    private var frame by mutableStateOf(Frame("01_in_range"))

    private data class Frame(val fixture: String, val fontScale: Float = 1f, val locale: Locale = Locale.ENGLISH, val edit: (CalmInput) -> CalmInput = { it })

    private var shown = false

    /** [f] on the screen; a frame that differs from the one shown starts a fresh screen (sheets closed) */
    private fun show(f: Frame) {
        frame = f
        if (!shown) {
            shown = true
            compose.setContent {
                val now = frame
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, now.fontScale)) {
                    val (input, curve) = fixture(now.locale, now.fixture)
                    key(now) {
                        CalmHome(
                            state = CalmStateMapper.map(now.edit(input)),
                            curve = curve,
                            colors = CalmPalette.Dark,
                            format = CalmFormat(now.locale) { "14:00" },
                            callbacks = CalmFixtures.allCallbacks(sent),
                            more = CalmFixtures.more(),
                            glance = CalmFixtures.GLANCE,
                            device = HeroDevice.C_ORBIT
                        )
                    }
                }
            }
        }
        settle()
    }

    /** A Calm fixture, else a ship screen (07b and the others the renders use) */
    private fun fixture(l: Locale, name: String): Pair<CalmInput, CurveData> =
        CalmFixtures.all(l).firstOrNull { it.name == name }?.let { it.input to it.curve }
            ?: ShipFixtures.screens(l).first { it.name == name }.let { it.input to it.curve }

    private fun settle() {
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 200L)
        compose.waitForIdle()
    }

    private fun node(tag: String, unmerged: Boolean = true): SemanticsNode? =
        compose.onAllNodesWithTag(tag, useUnmergedTree = unmerged).fetchSemanticsNodes().firstOrNull()

    private fun disc(s: DiscStation): SemanticsNode = checkNotNull(node(discTag(s), unmerged = false)) { "no disc $s" }
    private fun label(s: DiscStation): String = disc(s).config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
    private fun dp(px: Float) = px / compose.density.density
    /** The node's own box in the root, not cut to its parents' bounds (the ring's rim reaches past its layout) */
    private val SemanticsNode.box: Rect get() = Rect(positionInRoot, size.toSize())

    /** Drawn now: measured and placed (the compact form leaves the rim unmeasured) */
    private fun drawn(tag: String): SemanticsNode? =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { it.size.height > 0 && it.layoutInfo.isPlaced }

    private val Rect.cx get() = (left + right) / 2f
    private val Rect.cy get() = (top + bottom) / 2f

    // ---------------------------------------------------------------- the ring

    @Test
    fun `S1 - the ring at R 172 at the gutters, IOB over Insulin, TARGET over Target, COB and BASAL over the number`() {
        show(Frame("01_in_range"))
        val rim = checkNotNull(drawn(orbitTag(OrbitRim.OPEN))) { "no open ring" }.box
        val r = dp(rim.width) / 2f - Orbit.CUT.value
        assertThat(r).isWithin(0.6f).of(OrbitRing.R_MAX.value)
        assertThat(dp(rim.cx)).isWithin(1f).of(192f)
        val insulin = checkNotNull(node(CalmTags.BTN_INSULIN)).box
        val target = checkNotNull(node(CalmTags.BTN_TARGET)).box
        val iob = disc(DiscStation.IOB).box
        val tgt = disc(DiscStation.TARGET).box
        assertWithMessage("IOB over Insulin").that(dp(abs(iob.cx - insulin.cx))).isAtMost(8f)
        assertWithMessage("TARGET over Target").that(dp(abs(tgt.cx - target.cx))).isAtMost(8f)
        // the lower discs below the upper ones, the upper ones above the digits
        val cob = disc(DiscStation.COB).box
        val basal = disc(DiscStation.BASAL).box
        assertThat(cob.cy).isLessThan(iob.cy)
        assertThat(basal.cy).isLessThan(tgt.cy)
        assertThat(abs(cob.cy - basal.cy)).isLessThan(2f)
        // the disc is at least 26 dp in radius, 48 dp to touch
        listOf(cob, basal, iob, tgt).forEach { assertThat(dp(it.width)).isAtLeast(2 * (26f + DISC_TOUCH.value) - 0.5f) }
    }

    @Test
    fun `M10 and review 1609 F3 - the drawn discs sit as far under the status row as over the foot line`() {
        // the split: half the air each side, the middle's 4 dp more under the ring given to the top
        assertThat(ReadGroup.Ring().airTop(400, 8)).isEqualTo(204)
        assertThat(ReadGroup.Ring().airTop(100, 8)).isEqualTo(54)
        assertThat(ReadGroup.Ring().airTop(0, 8)).isEqualTo(0)
        assertThat(ReadGroup.Ring().airTop(4, 8)).isEqualTo(4)
        listOf("01_in_range", "07b_target_running").forEach { name ->
            show(Frame(name))
            val row = checkNotNull(node(CalmTags.ROW1)).box
            // facts compact: the pill row took the foot line's place; the pill sits 12 dp under the zone's top
            val zone = checkNotNull(node(CalmTags.FACTS_IOB)).box
            val pillTop = zone.top + FactsZone.GAP_ABOVE.value * compose.density.density
            // the drawn discs: their touch box less DISC_TOUCH
            val top = listOf(DiscStation.COB, DiscStation.BASAL).minOf { disc(it).box.top } + DISC_TOUCH.value * compose.density.density
            val bottom = listOf(DiscStation.IOB, DiscStation.TARGET).maxOf { disc(it).box.bottom } - DISC_TOUCH.value * compose.density.density
            val above = dp(top - row.bottom)
            val below = dp(pillTop - bottom)
            assertWithMessage("$name: above $above dp, below $below dp").that(above).isWithin(3f).of(below)
            // never a void: the build put 123 dp under the status row on the S24
            assertWithMessage("$name: above $above dp").that(above).isAtLeast(16f)
        }
    }

    /** M2: the delta · age row starts at least 10 dp below the digits' lowest ink (the comma), at font 1,0 and 1,3 */
    @Test
    fun `M2 - the row under the number keeps 10 dp under the comma, font 1,0 and 1,3`() {
        val gaps = mutableListOf<String>()
        listOf(1f, 1.3f).forEach { font ->
            listOf("01_in_range", "02_high_rising").forEach { fixture ->
                show(Frame(fixture, fontScale = font))
                val meta = checkNotNull(drawn(CalmTags.META)) { "no row" }.box
                val hero = checkNotNull(drawn(CalmTags.HERO)).box
                val img = compose.onRoot().captureToImage().toPixelMap()
                val k = compose.density.density
                // the digits' columns only: the arrow stands beside them, the discs and the rim outside
                val x0 = (hero.cx - 40f * k).toInt()
                val x1 = (hero.cx + 40f * k).toInt()
                var lowest = -1
                for (y in hero.top.toInt() until meta.top.toInt()) {
                    if ((x0..x1).any { x -> img[x, y].let { c -> (c.red + c.green + c.blue) / 3f > 0.45f } }) lowest = y
                }
                val gap = if (lowest < 0) -1f else dp(meta.top - lowest - 1)
                gaps += "$fixture font $font: hero ${dp(hero.top)}..${dp(hero.bottom)}, meta top ${dp(meta.top)}, lowest ink ${dp(lowest.toFloat())}, gap $gap dp"
                assertWithMessage(gaps.joinToString("\n")).that(gap).isAtLeast(OrbitRing.ROW_CLEAR.value - 0.75f)
            }
        }
        println(gaps.joinToString("\n"))
    }

    // ---------------------------------------------------------------- TalkBack

    @Test
    fun `the discs speak their values in words, in TalkBack's order after the number`() {
        show(Frame("01_in_range"))
        assertThat(label(DiscStation.COB)).isEqualTo("Carbs on board, 0 grams")
        assertThat(label(DiscStation.BASAL)).isEqualTo("Basal now, 0,85 units per hour")
        assertThat(label(DiscStation.IOB)).isEqualTo("Active insulin, 1,25 units")
        assertThat(label(DiscStation.TARGET)).isEqualTo("Target, 5,5")
        // the number first (no index), then COB, BASAL, the curve (3), IOB, TARGET: the ring is one traversal group
        val idx = DiscStation.entries.associateWith { disc(it).config.getOrNull(SemanticsProperties.TraversalIndex) }
        assertThat(idx).containsExactly(DiscStation.COB, 1f, DiscStation.BASAL, 2f, DiscStation.IOB, 4f, DiscStation.TARGET, 5f)
        assertThat(node(CalmTags.HERO, unmerged = false)?.config?.getOrNull(SemanticsProperties.TraversalIndex)).isNull()
        assertThat(node(CalmTags.ORBIT_RING)?.config?.getOrNull(SemanticsProperties.IsTraversalGroup)).isTrue()
        // the caption is not read on its own: one node per disc, its words only
        DiscStation.entries.forEach { s -> assertThat(compose.onAllNodesWithTag(discTag(s)).fetchSemanticsNodes()).hasSize(1) }
    }

    @Test
    fun `a TT and the values AAPS does not know yet are spoken as such`() {
        show(Frame("07b_target_running"))
        assertThat(label(DiscStation.TARGET)).startsWith("Temp target ")
        assertThat(label(DiscStation.TARGET)).contains("14:00")
        show(Frame("01_in_range") { it.copy(iobKnown = false, cobKnown = false) })
        assertThat(label(DiscStation.IOB)).isEqualTo("Active insulin, not known yet")
        assertThat(label(DiscStation.COB)).isEqualTo("Carbs on board, not known yet")
    }

    @Test
    @Config(qualifiers = "de-w384dp-h832dp-xhdpi")
    fun `German - the discs speak German`() {
        show(Frame("01_in_range", locale = Locale.GERMAN))
        assertThat(label(DiscStation.COB)).isEqualTo("Kohlenhydrate aktiv, 0 Gramm")
        assertThat(label(DiscStation.BASAL)).isEqualTo("Basal jetzt, 0,85 Einheiten pro Stunde")
        assertThat(label(DiscStation.IOB)).isEqualTo("Aktives Insulin, 1,25 Einheiten")
        assertThat(label(DiscStation.TARGET)).isEqualTo("Ziel, 5,5")
    }

    // ---------------------------------------------------------------- the tap guard (M11)

    @Test
    fun `M11 - a single tap only, on existing paths - IOB its card, BASAL the Loop sheet, TARGET the Target action, COB none`() {
        show(Frame("01_in_range"))
        // the semantics: a click on IOB, BASAL and TARGET, nothing on COB; never a long click on any disc
        DiscStation.entries.forEach { s ->
            val c = disc(s).config
            assertWithMessage("$s long click").that(c.getOrNull(SemanticsActions.OnLongClick)).isNull()
            assertWithMessage("$s click").that(c.getOrNull(SemanticsActions.OnClick) != null).isEqualTo(s != DiscStation.COB)
        }
        // facts compact: the IOB disc toggles the IOB card (display only, nothing sent)
        compose.onNodeWithTag(discTag(DiscStation.IOB)).performClick()
        settle()
        assertThat(sent).isEmpty()
        assertThat(node(CalmTags.FACTS_CARD_IOB)).isNotNull()
        assertThat(disc(DiscStation.IOB).config.getOrNull(SemanticsProperties.StateDescription)).isEqualTo("Details shown")
        compose.onNodeWithTag(discTag(DiscStation.BASAL)).performClick()
        settle()
        assertThat(node(SheetTags.LOOP)).isNotNull()
        assertThat(node(SheetTags.INSULIN)).isNull()
        // the tap elsewhere folded the card (and still did its job)
        assertThat(node(CalmTags.FACTS_CARD_IOB)).isNull()
        assertThat(sent).isEmpty()
        // a fresh screen (another frame: the sheet closed): TARGET opens the Target action as the Target button does
        show(Frame("01_in_range") { it.copy(now = it.now) })
        compose.onNodeWithTag(discTag(DiscStation.TARGET)).performClick()
        settle()
        assertThat(node(SheetTags.TARGET)).isNotNull()
        assertThat(node(SheetTags.INSULIN)).isNull()
        // never a dose, the calculator, any amount, carbs or a TT preset
        assertThat(sent.filter { it in setOf("calculator", "any", "carbs", "carbs_ok", "tt") || it.startsWith("preset:") || it.startsWith("rm:") }).isEmpty()
    }

    @Test
    fun `M11 - viewing only - TARGET is no control, IOB and BASAL stay`() {
        show(Frame("01b_viewing_only"))
        assertThat(disc(DiscStation.TARGET).config.getOrNull(SemanticsActions.OnClick)).isNull()
        assertThat(disc(DiscStation.IOB).config.getOrNull(SemanticsActions.OnClick)).isNotNull()
        assertThat(disc(DiscStation.COB).config.getOrNull(SemanticsActions.OnClick)).isNull()
    }

    // ---------------------------------------------------------------- LOW and URGENT LOW (M1, M5)

    @Test
    fun `LOW - the closed red ring stays, every disc a well, URGENT LOW - the shared block, then the disc row, then the curve`() {
        show(Frame("03b_low_carbs_required"))
        assertThat(drawn(orbitTag(OrbitRim.CLOSED))).isNotNull()
        DiscStation.entries.forEach { assertThat(node(discTag(it))).isNotNull() }

        show(Frame("03_urgent_low_night"))
        assertWithMessage("no ring in URGENT LOW").that(OrbitRim.entries.mapNotNull { drawn(orbitTag(it)) }).isEmpty()
        val shared = checkNotNull(node(CalmTags.SHARED_ALARM)) { "no shared URGENT LOW block" }.box
        val discs = DiscStation.entries.map { disc(it).box }
        val plot = checkNotNull(node(CurveTags.PLOT) ?: node(CurveTags.SUMMARY)).box
        // one row, under the block, over the curve; the block at full width
        assertThat(discs.map { it.cy }.distinct().size).isEqualTo(1)
        assertThat(discs.minOf { it.top } + DISC_TOUCH.value * compose.density.density).isAtLeast(shared.bottom)
        assertThat(plot.top).isAtLeast(discs.maxOf { it.bottom } - DISC_TOUCH.value * compose.density.density)
        assertThat(shared.width).isAtLeast(checkNotNull(drawn(CalmTags.MIDDLE)).box.width - 1f)
        // left to right: COB, IOB, TARGET, BASAL (IOB and TARGET over their buttons' sides)
        val order = DiscStation.entries.sortedBy { disc(it).box.cx }
        assertThat(order).containsExactly(DiscStation.COB, DiscStation.IOB, DiscStation.TARGET, DiscStation.BASAL).inOrder()
        // read first, in words
        val hero = checkNotNull(node(CalmTags.HERO, unmerged = false))
        assertThat(hero.config.getOrNull(SemanticsProperties.TraversalIndex)).isEqualTo(TRAVERSAL_URGENT_LOW)
        assertThat(hero.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()).contains("URGENT LOW")
    }

    /**
     * Review 1609 (§7, safety F2): active insulin and the last bolus directly above Insulin in every state. The IOB disc
     * sits above the context row; the foot line repeats the IOB value under the row, directly above Insulin (one line
     * with the last bolus where both fit)
     */
    @Test
    fun `section 7 - active insulin and the last bolus directly above Insulin, in a LOW, URGENT LOW and calm`() {
        listOf("03b_low_carbs_required", "03_urgent_low_night", "01_in_range", "07b_target_running").forEach { name ->
            show(Frame(name))
            // facts compact: the IOB pill ("IOB 1,25 U") took the foot line's place, directly above Insulin
            val iob = checkNotNull(node(CalmTags.FACTS_IOB)) { "$name: no IOB pill" }
            val insulin = checkNotNull(node(CalmTags.BTN_INSULIN)).box
            val text = iob.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
            assertWithMessage("$name: $text").that(text).startsWith("Active insulin")
            // under the context row (when there is one), above Insulin, on its side of the screen
            node(CalmTags.CONTEXT_ROW)?.takeIf { it.size.height > 0 }?.let { row ->
                assertWithMessage("$name: under the row").that(iob.box.top).isAtLeast(row.box.bottom - 0.5f)
            }
            assertWithMessage("$name: above Insulin").that(iob.box.bottom).isAtMost(insulin.top + 0.5f)
            assertWithMessage("$name: over Insulin's side").that(iob.box.left).isWithin(1f).of(insulin.left)
        }
    }
}
