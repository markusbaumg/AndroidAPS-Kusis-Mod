package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
import app.aaps.kusi.widget.WidgetLogic.BasalState
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Redesign 29 Nov 2026 on the screen ("The calm mode needs to be calm"): in normal operation no "In range · delta ·
 * age" line and no loop line; the age from 6 min; every abnormal state keeps its words, the pump line as the context
 * row's foot line; the curve's range by a double tap, with a short label and then a settled caption. Synthetic data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class CalmQuietUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sent = mutableListOf<String>()
    private val en = Locale.ENGLISH
    private var input by mutableStateOf<CalmInput?>(null)

    private fun format() = CalmFormat(en) { t -> SimpleDateFormat("HH:mm", en).apply { timeZone = CalmFixtures.ZONE }.format(Date(t)) }

    private fun home(name: String, device: HeroDevice = CalmHeroDevice.DEFAULT, transform: (CalmInput) -> CalmInput = { it }) {
        val s = ShipFixtures.screens(en).first { it.name == name }
        input = transform(s.input)
        compose.setContent {
            CalmHome(
                state = CalmStateMapper.map(input!!), curve = s.curve, colors = CalmPalette.Dark, format = format(),
                callbacks = CalmFixtures.allCallbacks(sent), initialSheet = s.sheet, more = s.more, glance = s.glance,
                initialRange = s.range, device = device
            )
        }
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
    }

    // ---------------------------------------------------------------- the quiet normal state

    @Test
    fun `in range - no state word, no delta, no age and no loop line under the number`() {
        // the loop adds insulin: the mapper still has its line, the home screen does not draw it
        home("01_in_range") { it.copy(basal = BasalState.High(1.4, 140)) }
        assertThat(CalmStateMapper.map(input!!).loopLine).isNotNull()
        compose.onNodeWithText("In range").assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.META, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.LOOP_LINE).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.ROW_FOOT, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Loop is adding insulin", substring = true).assertDoesNotExist()
        // TalkBack still hears the whole state
        compose.onNodeWithContentDescription("In range", substring = true).assertExists()
    }

    @Test
    fun `the reading's age appears under the number from 6 min`() {
        home("01_in_range") { it.copy(bgTimestamp = it.now - 5 * 60_000L) }
        compose.onNodeWithText("5 min ago", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.META, useUnmergedTree = true).assertDoesNotExist()
        // the same screen, the reading 3 min older
        input = input!!.copy(bgTimestamp = input!!.now - 8 * 60_000L)
        compose.waitForIdle()
        compose.onNodeWithText("8 min ago", useUnmergedTree = true).assertIsDisplayed()
        // still no state word in range
        compose.onNodeWithText("In range", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `code review major 1 - the delta left the line under the number, a tap on the number shows it in Glance`() {
        home("01_in_range")
        compose.onNodeWithText("in 5 min", substring = true, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.HERO).performClick()
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.GLANCE_DELTA).assertIsDisplayed().assert(hasText("+0,1 in 5 min", substring = true))
    }

    // ---------------------------------------------------------------- abnormal states keep their words (§7)

    @Test
    fun `URGENT LOW - the inverted pill is inside the filled block, by word and shape, not under it (design review M5)`() {
        home("03_urgent_low_night")
        compose.onNodeWithTag(CalmTags.HERO).assert(hasText("URGENT LOW", substring = true))
        compose.onNodeWithTag(CalmTags.META, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("URGENT LOW", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `a low keeps its word and says what the pump delivers now, as the row's foot line`() {
        home("03b_low_carbs_required")
        compose.onNodeWithText("LOW", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Glucose is low").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.ROW_FOOT, useUnmergedTree = true).assertIsDisplayed()
            .assert(hasText("Loop holds basal at 0 U/h", substring = true))
        compose.onNodeWithTag(CalmTags.LOOP_LINE).assertDoesNotExist()
    }

    @Test
    fun `old glucose keeps its word with the time of the last reading and the pump line in its row`() {
        home("04_no_glucose_20min")
        compose.onNodeWithText("NO DATA", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("last reading", substring = true, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.ROW_FOOT, useUnmergedTree = true).assertIsDisplayed()
            .assert(hasText("temp basal", substring = true))
    }

    @Test
    fun `open loop keeps its line under the number`() {
        home("01c_open_loop")
        compose.onNodeWithTag(CalmTags.LOOP_LINE).assertIsDisplayed()
        compose.onNodeWithText("Open loop", substring = true).assertIsDisplayed()
    }

    // ---------------------------------------------------------------- the curve's range by a double tap

    @Test
    fun `a double tap cycles 3, 12 and 24 h with a short label, then a settled caption under the plot`() {
        home("01_in_range")
        compose.onNodeWithTag(CurveTags.RANGE_CAPTION, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(CurveTags.RANGE_LABEL, useUnmergedTree = true).assertDoesNotExist()

        compose.onNodeWithTag(CurveTags.PLOT).performTouchInput { doubleClick() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Glucose, last 12 hours", substring = true).assertExists()
        // the short label while the caption waits (the same message, never both)
        compose.onNodeWithTag(CurveTags.RANGE_LABEL, useUnmergedTree = true).assertIsDisplayed().assert(hasText("12 h"))
        compose.onNodeWithTag(CurveTags.RANGE_CAPTION, useUnmergedTree = true).assertDoesNotExist()
        compose.mainClock.advanceTimeBy(RANGE_LABEL_MS + 500L)
        compose.waitForIdle()
        compose.onNodeWithTag(CurveTags.RANGE_LABEL, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(CurveTags.RANGE_CAPTION, useUnmergedTree = true).assertIsDisplayed().assert(hasText("12 h"))

        compose.onNodeWithTag(CurveTags.PLOT).performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(RANGE_LABEL_MS + 500L)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Glucose, last 24 hours", substring = true).assertExists()
        compose.onNodeWithTag(CurveTags.RANGE_CAPTION, useUnmergedTree = true).assert(hasText("24 h"))

        compose.onNodeWithTag(CurveTags.PLOT).performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(RANGE_LABEL_MS + 500L)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Glucose, last 3 hours", substring = true).assertExists()
        // back at 3 h: no caption
        compose.onNodeWithTag(CurveTags.RANGE_CAPTION, useUnmergedTree = true).assertDoesNotExist()
        assertThat(sent).isEmpty()
    }

    @Test
    fun `Glass - a double tap lights the range chip in the scale row, never Family's label or caption`() {
        home("01_in_range", device = HeroDevice.B_CARD)
        val said = { compose.onNodeWithTag(CurveTags.RANGE_CHIP, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()?.replace('\u00A0', ' ') }
        // at 3 h too: the chip is there, settled (hidden from TalkBack, the curve's node says the range)
        assertThat(said()).isNull()
        compose.onNodeWithTag(CurveTags.RANGE_LABEL, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(CurveTags.RANGE_CAPTION, useUnmergedTree = true).assertDoesNotExist()

        compose.onNodeWithTag(CurveTags.PLOT).performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(500L)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Glucose, last 12 hours", substring = true).assertExists()
        // lit: it announces "12 h" politely; no floating label
        assertThat(said()).isEqualTo("12 h")
        compose.onNodeWithTag(CurveTags.RANGE_LABEL, useUnmergedTree = true).assertDoesNotExist()
        compose.mainClock.advanceTimeBy(RANGE_LABEL_MS + 500L)
        compose.waitForIdle()
        // settled: still "12 h" in the row, quiet for TalkBack, no caption under the plot
        assertThat(said()).isNull()
        compose.onNodeWithTag(CurveTags.RANGE_CAPTION, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(CurveTags.RANGE_CHIP, useUnmergedTree = true).assertIsDisplayed()
        assertThat(sent).isEmpty()
    }

    @Test
    fun `a single tap on the curve does nothing`() {
        home("01_in_range")
        compose.onNodeWithTag(CurveTags.PLOT).performTouchInput { click() }
        compose.mainClock.advanceTimeBy(1_000L)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Glucose, last 3 hours", substring = true).assertExists()
        compose.onNodeWithTag(CurveTags.RANGE_LABEL, useUnmergedTree = true).assertDoesNotExist()
        assertThat(sent).isEmpty()
    }

    @Test
    fun `a screen that starts at 12 h shows the settled caption at once, no label`() {
        home("10_curve_12h_night")
        compose.onNodeWithTag(CurveTags.RANGE_LABEL, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(CurveTags.RANGE_CAPTION, useUnmergedTree = true).assertIsDisplayed().assert(hasText("12 h"))
    }
}
