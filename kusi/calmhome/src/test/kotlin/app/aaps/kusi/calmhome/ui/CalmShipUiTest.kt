package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.host.CalmHomeSwitch
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.CurveRange
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.model.TempBasalNow
import app.aaps.kusi.widget.WidgetLogic.BasalState
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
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
 * The ship round on the screen: the Loop status sheet (Loop adoption 2), the curve's range in More and the legend (C34,
 * Loop adoption 8; redesign: the range menu behind "3 h ⌄" is gone), the bolus phases and their result (Loop adoption 3, C25), locked presets in a low (C07), the palette
 * held under a sheet (C28), back to Calm home after 10 min away (C29), the breathing loop glyph (Loop adoption 9) and
 * the new quiet lines (C06, C37, Loop adoption 6, C05). Synthetic data, real 24 h clock.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class CalmShipUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sent = mutableListOf<String>()
    private val en = Locale.ENGLISH
    private var colors by mutableStateOf(CalmPalette.Dark)
    private var input by mutableStateOf<CalmInput?>(null)

    private fun format() = CalmFormat(en) { t -> SimpleDateFormat("HH:mm", en).apply { timeZone = CalmFixtures.ZONE }.format(Date(t)) }

    private fun screen(name: String) = ShipFixtures.screens(en).first { it.name == name }

    private fun home(name: String, sheet: CalmSheet? = null, transform: (CalmInput) -> CalmInput = { it }) {
        val s = screen(name)
        input = transform(s.input)
        compose.setContent {
            CalmHome(
                state = CalmStateMapper.map(input!!), curve = s.curve, colors = colors, format = format(),
                callbacks = CalmFixtures.allCallbacks(sent), initialSheet = sheet ?: s.sheet, more = s.more, glance = s.glance,
                initialRange = s.range
            )
        }
        settle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
    }

    // ---------------------------------------------------------------- Loop adoption 2

    @Test
    fun `the Loop status sheet says the state, the last run, the pump now and the decision, Modes opens the stock screen`() {
        home("11_loop_sheet")
        compose.onNodeWithTag(SheetTags.LOOP_TITLE).assertTextContains("Closed loop · running")
        compose.onNodeWithTag(SheetTags.LOOP_LAST_RUN).assertTextContains("Last run", substring = true)
        compose.onNodeWithTag(SheetTags.LOOP_PUMP_NOW).assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.LOOP_DECISION).assertTextContains("Last decision:", substring = true)
        compose.onNodeWithTag(SheetTags.LOOP_CAUSE).assertDoesNotExist()
        assertThat(sent).isEmpty()
        compose.onNodeWithTag(SheetTags.LOOP_MODES).performScrollTo().performClick()
        assertThat(sent).containsExactly("modes")
    }

    @Test
    fun `the Loop status sheet of a stalled loop - minutes in the title, the temp basal until its end, no decision`() {
        home("11c_loop_sheet_not_running")
        compose.onNodeWithText("Loop has not run for 16 min").assertIsDisplayed()
        compose.onNodeWithText("Temp basal 1,40 U/h until 14:46, then normal basal").assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.LOOP_DECISION).assertDoesNotExist()
    }

    @Test
    fun `the Loop status sheet names a known cause with its one verb`() {
        home("11d_loop_sheet_no_glucose")
        compose.onNode(hasText("No glucose since 14:12") and hasAnyAncestor(hasTestTag(SheetTags.LOOP_CAUSE))).assertIsDisplayed()
        compose.onNode(hasText("Open Juggluco") and hasAnyAncestor(hasTestTag(SheetTags.LOOP_CAUSE))).performClick()
        assertThat(sent).containsExactly("cgm")
    }

    @Test
    fun `the Loop status sheet of a pause names its end`() {
        home("11b_loop_sheet_paused")
        compose.onNodeWithTag(SheetTags.LOOP_TITLE).assertTextContains("Paused by you until 15:32")
    }

    // ---------------------------------------------------------------- C34, Loop adoption 8

    @Test
    fun `More offers the curve's 3, 12 and 24 h and the legend, a pick closes More and changes only the curve`() {
        home("12_more_curve")
        listOf(3, 12, 24).forEach { compose.onNodeWithTag(SheetTags.range(it)).performScrollTo().assertIsDisplayed() }
        compose.onNodeWithContentDescription("Curve, 12 hours").assertIsSelected()
        compose.onNodeWithTag(SheetTags.MORE_LEGEND).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.range(24)).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.MORE).assertDoesNotExist()
        compose.onNodeWithContentDescription("Glucose, last 24 hours", substring = true).assertIsDisplayed()
        assertThat(sent).isEmpty()
    }

    @Test
    fun `the legend leaves out the forecast while the setting is off`() {
        home("12b_legend")
        compose.onNodeWithText("Drop: a bolus (hold the curve for the amount)").assertExists()
        compose.onNodeWithText("Hollow diamond: carbs (hold the curve for the grams)").assertExists()
        compose.onNodeWithText("Dotted line: AAPS forecast").assertDoesNotExist()
    }

    @Test
    fun `the legend names the forecast with the setting on`() {
        home("12c_legend_forecast_on")
        compose.onNodeWithText("Dotted line: AAPS forecast").performScrollTo().assertIsDisplayed()
    }

    // ---------------------------------------------------------------- Loop adoption 3, C25

    @Test
    fun `Starting - the bolus with Stop, one tap is one stop`() {
        home("06g_bolus_starting")
        compose.onNodeWithText("Starting bolus 1,00 U").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.STOP).performClick()
        assertThat(sent).containsExactly("stop")
    }

    @Test
    fun `Stopping - the word with an indicator, no second Stop`() {
        home("06h_bolus_stopping")
        compose.onNodeWithText("Stopping · 0,45 of 1,00 U").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.STOP).assertDoesNotExist()
    }

    @Test
    fun `delivered - the stored amount for 60 s`() {
        home("06i_bolus_delivered")
        compose.onNodeWithText("1,00 U delivered").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.STOP).assertDoesNotExist()
    }

    @Test
    fun `stopped - what was delivered of what was planned`() {
        home("06j_bolus_stopped_result")
        compose.onNodeWithText("Stopped · 0,45 of 1,00 U delivered").assertIsDisplayed()
    }

    @Test
    fun `no record yet - waiting for the pod, the facts say not confirmed, Insulin waits for the pod (MF5)`() {
        home("06k_bolus_waiting_for_pod")
        // design review M6: the title would wrap, so it breaks at its separator and the dot goes
        compose.onNodeWithText("1,00 U sent\nwaiting for the pod to confirm").assertIsDisplayed()
        // facts compact: not on the pill (the row says it); the IOB card and the pill's words do
        compose.onNodeWithTag(CalmTags.FACTS_IOB).assertContentDescriptionContains("not confirmed yet", substring = true)
        compose.onNodeWithText("Waiting for pod", substring = true).assertExists()
        // never the bolus from before as "Last bolus"
        compose.onNodeWithText("Last bolus", substring = true).assertDoesNotExist()
    }

    @Test
    fun `Starting - the facts say the bolus is starting, not the bolus from before (S18)`() {
        home("06g_bolus_starting")
        compose.onNodeWithTag(CalmTags.FACTS_IOB).assertContentDescriptionContains("Bolus starting", substring = true)
    }

    // ---------------------------------------------------------------- C07

    @Test
    fun `in a low a lowering preset is locked - a tap explains and sends nothing, Hypo still goes through`() {
        home("03d_target_sheet_low_locked")
        compose.onNodeWithTag(SheetTags.ttPreset("eating_soon")).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.TT_LOCKED_REASON).assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.TARGET).assertExists()
        assertThat(sent).isEmpty()
        compose.onNodeWithTag(SheetTags.ttPreset("hypo")).performScrollTo().performClick()
        compose.waitForIdle()
        assertThat(sent).containsExactly("preset:hypo")
    }

    // ---------------------------------------------------------------- C28

    private fun pixel(x: Int, y: Int): Int = compose.onRoot().captureToImage().asAndroidBitmap().getPixel(x, y)

    @Test
    fun `C28 - the palette does not flip under an open sheet, it fades in after the sheet closed`() {
        home("08_more")
        val under = pixel(4, 4)
        colors = CalmPalette.Light
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertThat(pixel(4, 4)).isEqualTo(under)
        compose.onNodeWithTag(SheetTags.CANCEL).performClick()
        compose.mainClock.advanceTimeBy(PALETTE_FADE_MS + 400L)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.MORE).assertDoesNotExist()
        assertThat(pixel(4, 4)).isEqualTo(CalmPalette.Light.bg.toArgb())
    }

    @Test
    fun `C28 - without a sheet the palette follows at once (with its fade)`() {
        home("01_in_range")
        assertThat(pixel(4, 4)).isEqualTo(CalmPalette.Dark.bg.toArgb())
        colors = CalmPalette.Light
        compose.mainClock.advanceTimeBy(PALETTE_FADE_MS + 200L)
        compose.waitForIdle()
        assertThat(pixel(4, 4)).isEqualTo(CalmPalette.Light.bg.toArgb())
    }

    // ---------------------------------------------------------------- C29

    private var clock = 0L

    private fun switch(rememberFull: Boolean) {
        compose.setContent {
            CalmHomeSwitch(
                enabled = true, startFull = true, onShowFullChanged = {}, rememberFull = rememberFull, clock = { clock },
                calm = { Text("CALM") }, stock = { Text("STOCK") }
            )
        }
        compose.waitForIdle()
    }

    private fun away(minutes: Long) {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        clock += minutes * 60_000L
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    @Test
    fun `C29 - 9 min away stays on Full AAPS, 11 min away comes back to Calm home`() {
        switch(rememberFull = false)
        compose.onNodeWithText("STOCK").assertIsDisplayed()
        away(9)
        compose.onNodeWithText("STOCK").assertIsDisplayed()
        away(11)
        compose.onNodeWithText("CALM").assertIsDisplayed()
        compose.onNodeWithText("STOCK").assertDoesNotExist()
    }

    @Test
    fun `C29 - with Remember Full AAPS on, Full AAPS stays however long away`() {
        switch(rememberFull = true)
        away(60)
        compose.onNodeWithText("STOCK").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- Loop adoption 9

    @Test
    fun `Loop adoption 9 - the loop glyph breathes while the pump works, at most 60 s`() {
        compose.mainClock.autoAdvance = false
        val s = screen("01_in_range")
        input = s.input.copy(queueWorking = true)
        compose.setContent {
            CalmHome(state = CalmStateMapper.map(input!!), curve = s.curve, colors = colors, format = format(), callbacks = CalmFixtures.allCallbacks(sent))
        }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithTag(CapsuleTags.BREATHING, useUnmergedTree = true).assertExists()
        compose.mainClock.advanceTimeBy(BREATH_MAX_MS + 1_000)
        compose.onNodeWithTag(CapsuleTags.BREATHING, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `Loop adoption 9 - no breathing while the pump is idle`() {
        home("01_in_range")
        compose.onNodeWithTag(CapsuleTags.BREATHING, useUnmergedTree = true).assertDoesNotExist()
    }

    // ---------------------------------------------------------------- C06, C37, Loop adoption 6, C05

    @Test
    fun `C06 - the modified profile - its pill, its name one tap away`() {
        // facts compact: "Target 5,5 · modified" at rest, AAPS's name in the card and in the pill's words
        home("01p_profile_130")
        compose.onNodeWithTag(CalmTags.FACTS_TARGET).assertContentDescriptionContains("Default (130%)", substring = true)
        compose.onNodeWithTag(CalmTags.FACTS_TARGET).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(CalmTags.FACTS_CARD_TARGET).assertExists()
    }

    @Test
    fun `C37 - In range 24 h as the quiet row`() {
        home("01h_in_range_24h")
        compose.onNodeWithText("In range 24 h · 87 %").assertIsDisplayed()
    }

    @Test
    fun `Loop adoption 6 - the stored carbs with the last bolus, in the IOB card`() {
        // facts compact: the carbs trace lives in the IOB card (never dropped there) and in the pill's words
        home("01g_carbs_trace")
        compose.onNodeWithTag(CalmTags.FACTS_IOB).assertContentDescriptionContains("Carbs 45 grams", substring = true)
        compose.onNodeWithTag(CalmTags.FACTS_IOB).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(CalmTags.FACTS_CARD_IOB).assertExists()
    }

    @Test
    fun `C05 - a flat sensor - the red row with the CGM app, no In range`() {
        home("01q_bg_flat")
        compose.onNodeWithText("Sensor readings look frozen").assertIsDisplayed()
        compose.onNodeWithText("In range").assertDoesNotExist()
        compose.onNodeWithText("Open Juggluco").performClick()
        assertThat(sent).containsExactly("cgm")
    }

    @Test
    fun `re-panel 1603 SF1 - frozen readings - word, no fresh delta, the row says what to do and what the loop does, Insulin names it`() {
        home("01q_bg_flat")
        compose.onNodeWithText("FROZEN?").assertIsDisplayed()
        compose.onNodeWithText("in 5 min", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Do a fingerstick before you dose · the loop gives no SMB or high temp meanwhile").assertIsDisplayed()
        compose.onNodeWithText("Fingerstick first").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).assertContentDescriptionEquals("Insulin, Fingerstick first")
        // TalkBack: the hero and the curve say "last value", never "now"
        compose.onNodeWithTag(CalmTags.HERO).assertContentDescriptionContains("last value 6,2 millimoles per litre, looks frozen", substring = true)
        compose.onNodeWithContentDescription("last value 6,2, looks frozen", substring = true).assertExists()
        compose.onNodeWithContentDescription("now 6,2", substring = true).assertDoesNotExist()
    }

    @Test
    fun `re-panel 1603 SF1 - the summary line of frozen readings says last value, never now`() {
        val s = screen("01q_bg_flat")
        val f = format()
        compose.setContent {
            CompositionLocalProvider(LocalCalmFormat provides f) {
                Text(curveSummaryShortFor(s.curve, CurveRange.H3, mmol = true, frozen = CalmStateMapper.map(s.input).hero.frozen))
            }
        }
        compose.onNodeWithText("· last value 6,2 (looks frozen)", substring = true).assertExists()
        compose.onNodeWithText("now", substring = true).assertDoesNotExist()
    }

    @Test
    fun `re-panel 1603 SF1 - without a known APS the flat row says nothing about the loop`() {
        home("01q_bg_flat") { it.copy(flatLoop = null) }
        compose.onNodeWithText("Do a fingerstick before you dose").assertIsDisplayed()
        compose.onNodeWithText("the loop", substring = true).assertDoesNotExist()
    }

    // ---------------------------------------------------------------- fixer round

    @Test
    fun `fixer MF3 - a stalled loop's row names the minutes and what the pump does now`() {
        home("05c_loop_not_running")
        compose.onNodeWithText("Loop not running · 16 min").assertIsDisplayed()
        compose.onNodeWithText("Pump: temp basal 1,40 U/h until 14:46, then normal basal · no new SMB").assertIsDisplayed()
        compose.onNodeWithText("Check loop").assertIsDisplayed()
    }

    @Test
    fun `fixer MF1 - the curve's words never call an old value now`() {
        val s = screen("04_no_glucose_20min")
        val f = format()
        compose.setContent {
            CompositionLocalProvider(LocalCalmFormat provides f) {
                Text(curveSummaryShortFor(s.curve, CurveRange.H3, mmol = true, stale = true))
            }
        }
        compose.onNodeWithText("· last reading 7,1 at 14:12", substring = true).assertExists()
        compose.onNodeWithText("now", substring = true).assertDoesNotExist()
    }

    @Test
    fun `fixer MF1 - on the screen the curve's description says last reading at its time, never now`() {
        home("04_no_glucose_20min")
        compose.onNodeWithContentDescription("last reading 7,1 at 14:12", substring = true).assertExists()
    }

    @Test
    fun `fixer SF8 - More while paused says the pause in Calm home's words, never Loop suspended`() {
        home("08b_more_paused")
        compose.onNodeWithText("Now: Paused by you until 15:32").assertIsDisplayed()
        compose.onNodeWithText("Now: Loop suspended").assertDoesNotExist()
    }

    @Test
    fun `said once - pod not reached - the banner says it once, no row repeats it, the Pod segment opens the pod`() {
        home("05e_pump_not_reached")
        assertThat(compose.onAllNodesWithText("Pod not reached", substring = true, useUnmergedTree = true).fetchSemanticsNodes()).hasSize(1)
        compose.onNodeWithTag(CalmTags.BANNER).assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.CONTEXT_ROW).assertDoesNotExist()
        compose.onNodeWithText("Open pod").assertDoesNotExist()
        // SF6: the banner does not repeat AAPS's title "Pump unreachable"
        compose.onNodeWithTag(CalmTags.BANNER_TEXT, useUnmergedTree = true).assertDoesNotExist()
        // Open pod stays one tap away: the red Pod segment "Not reached" opens the pump screen
        compose.onNodeWithContentDescription("Pod, Not reached").assertIsDisplayed().performClick()
        assertThat(sent).containsExactly("pod")
    }

    @Test
    fun `said once - S14 - a LOW under the Pod not reached banner keeps its row with Carbs eaten`() {
        home("03b_low_carbs_required") {
            it.copy(
                notes = listOf(Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "Pump unreachable", it.now - 4 * 60_000L)),
                tempBasal = TempBasalNow(0.0, it.now + 14 * 60_000L)
            )
        }
        assertThat(compose.onAllNodesWithText("Pod not reached", substring = true, useUnmergedTree = true).fetchSemanticsNodes()).hasSize(1)
        compose.onNodeWithText("Pod: temp basal 0,00 U/h until 14:46, then normal basal. The loop cannot change it.", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Open pod").assertDoesNotExist()
        compose.onNodeWithText("Glucose is low").assertIsDisplayed()
        compose.onNodeWithText("AAPS: 15 g carbs needed").assertIsDisplayed()
        compose.onNodeWithText("Carbs eaten").assertIsDisplayed().performClick()
        assertThat(sent).containsExactly("carbs")
    }

    @Test
    fun `said once - the Loop not running banner - no loop row, the LOW row and the pump line instead, the Loop segment opens the loop sheet`() {
        home("03b_low_carbs_required") {
            it.copy(
                lastLoopRun = it.now - 16 * 60_000L, tempBasal = TempBasalNow(0.0, it.now + 14 * 60_000L),
                notes = listOf(Note(NotificationId.LOOP_NOT_RUNNING, NotificationLevel.URGENT, "Loop not running: no loop decision for 16 min although BG data is arriving", it.now - 60_000L))
            )
        }
        compose.onNodeWithText("Check loop").assertDoesNotExist()
        compose.onNodeWithText("Loop not running · 16 min").assertDoesNotExist()
        compose.onNodeWithText("Glucose is low").assertIsDisplayed()
        compose.onNodeWithText("Carbs eaten").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.ROW_FOOT, useUnmergedTree = true).assertTextContains("Pump: temp basal 0,00", substring = true)
        compose.onNodeWithContentDescription("Loop, 16 minutes").performClick()
        settle()
        compose.onNodeWithTag(SheetTags.LOOP_TITLE).assertIsDisplayed()
    }

    @Test
    fun `said once - the missed-readings banner - the row keeps its age and Open Juggluco, not the banner's sentence`() {
        home("04_no_glucose_20min") {
            it.copy(notes = listOf(Note(NotificationId.BG_READINGS_MISSED, NotificationLevel.URGENT, "Missed BG readings", it.now - 2 * 60_000L)))
        }
        assertThat(compose.onAllNodesWithText("The loop is not acting on old data", substring = true, useUnmergedTree = true).fetchSemanticsNodes()).hasSize(1)
        compose.onNodeWithText("No glucose for 20 min").assertIsDisplayed()
        compose.onNodeWithText("Open Juggluco").assertIsDisplayed()
    }

    @Test
    fun `re-panel 1603 SF2 - pump not reached - the banner says what the pod delivers, Insulin says check the pod first`() {
        home("05e_pump_not_reached")
        compose.onNodeWithText("Pod: temp basal 1,40 U/h until 14:46, then normal basal. The loop cannot change it.", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("keeps its last setting", substring = true, useUnmergedTree = true).assertDoesNotExist()
        // said once: neither the row nor a loop line repeats it
        compose.onNodeWithText("Pod: temp basal", substring = true, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.LOOP_LINE).assertDoesNotExist()
        compose.onNodeWithText("Check pod first").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).assertContentDescriptionEquals("Insulin, Check pod first")
    }

    @Test
    fun `re-panel 1603 SF2 - pump not reached at normal basal, and behind a newer URGENT note the row says it`() {
        home("05e_pump_not_reached") { it.copy(tempBasal = null, basal = BasalState.None) }
        compose.onNodeWithText("Pod: normal basal. The loop cannot change it.", useUnmergedTree = true).assertIsDisplayed()
        // a newer URGENT note takes the banner: the row says what the pod runs
        val newer = Note(NotificationId.BG_READINGS_MISSED, NotificationLevel.URGENT, "Missed readings", CalmFixtures.at(14, 31))
        input = screen("05e_pump_not_reached").input.let { it.copy(notes = it.notes + newer) }
        settle()
        compose.onNodeWithText("Pod: temp basal 1,40 U/h until 14:46, then normal basal", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("The loop cannot change it", substring = true, useUnmergedTree = true).assertDoesNotExist()
        // said once: only the row says pod not reached now, with its verb
        assertThat(compose.onAllNodesWithText("Pod not reached", substring = true, useUnmergedTree = true).fetchSemanticsNodes()).hasSize(1)
        compose.onNodeWithText("Pod not reached since 14:28").assertIsDisplayed()
        compose.onNodeWithText("Open pod").assertIsDisplayed()
    }

    @Test
    fun `fixer SF1 - the legend names every mark the curve draws and closes with Close`() {
        home("12b_legend")
        listOf(
            "Hollow drop: a bolus still being delivered",
            "Dotted line in a low: the urgent-low limit",
            "Hollow dot at the end: the last reading is old"
        ).forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        compose.onNodeWithText("Close").assertExists()
        compose.onNodeWithText("Cancel").assertDoesNotExist()
    }
}
