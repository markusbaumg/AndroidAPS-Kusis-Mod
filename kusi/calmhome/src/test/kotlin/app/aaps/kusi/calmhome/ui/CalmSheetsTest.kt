package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.aaps.kusi.calmhome.ui.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import app.aaps.kusi.calmhome.ui.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.lifecycle.Lifecycle
import app.aaps.core.data.model.RM
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.CarbsRecord
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.model.RunningBolus
import app.aaps.kusi.calmhome.nav.CalmActions
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Step 2 (design §4.1, §4.6, §10): the Insulin button opens only the stock dialogs, through the menu or directly; the
 * in-window sheet ignores touches until 400 ms after it settled, shows only text where the home buttons are, leaves row 1
 * live, closes on Back / Cancel / the dimmed screen / a bolus start / a new URGENT. A double tap opens a screen once.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class CalmSheetsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sent = mutableListOf<String>()
    private var input by mutableStateOf<CalmInput?>(null)

    private fun fixture(name: String) = CalmFixtures.all(Locale.ENGLISH).first { it.name == name }

    private fun callbacks(opens: CalmActions.InsulinOpens = CalmActions.InsulinOpens.MENU, calculator: Boolean = true) = CalmCallbacks(
        onFullAaps = { sent += "full" },
        onOpenPod = { sent += "pod" },
        onStopBolus = { sent += "stop" },
        onCalculator = if (calculator) ({ sent += "calculator" }) else null,
        onAnyAmount = { sent += "any" },
        onCarbs = { sent += "carbs" },
        onTtManagement = { sent += "tt" },
        insulinOpens = opens
    )

    private fun home(
        name: String,
        cb: CalmCallbacks = callbacks(),
        initialSheet: CalmSheet = CalmSheet.NONE,
        transform: (CalmInput) -> CalmInput = { it }
    ) {
        val f = fixture(name)
        input = transform(f.input)
        compose.setContent {
            CalmHome(
                state = CalmStateMapper.map(input!!),
                curve = f.curve,
                colors = CalmPalette.Dark,
                format = CalmFormat(Locale.ENGLISH) { "14:00" },
                callbacks = cb,
                initialSheet = initialSheet
            )
        }
    }

    /** Lets the sheet settle and its lockout pass */
    private fun settle() {
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
    }

    private fun center(tag: String): Offset = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.center

    // ---------------------------------------------------------------- Insulin button

    @Test
    fun `Insulin opens the menu with Calculator and Any amount, nothing is given by the menu itself`() {
        home("01_in_range")
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        compose.onNodeWithTag(SheetTags.INSULIN).assertIsDisplayed()
        compose.onNodeWithText("Nothing is given yet").assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.CALCULATOR).assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.ANY_AMOUNT).assertIsDisplayed()
        assertThat(sent).isEmpty()
    }

    @Test
    fun `Calculator opens the stock wizard once and closes the sheet`() {
        home("01_in_range")
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        settle()
        compose.onNodeWithTag(SheetTags.CALCULATOR).performClick()
        assertThat(sent).containsExactly("calculator")
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()
    }

    @Test
    fun `Any amount opens the stock insulin dialog`() {
        home("01_in_range")
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        settle()
        compose.onNodeWithTag(SheetTags.ANY_AMOUNT).performClick()
        assertThat(sent).containsExactly("any")
    }

    @Test
    fun `Insulin opens - calculator goes there directly`() {
        home("01_in_range", callbacks(CalmActions.InsulinOpens.CALCULATOR))
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        assertThat(sent).containsExactly("calculator")
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()
    }

    @Test
    fun `Insulin opens - AAPS dialog goes there directly`() {
        home("01_in_range", callbacks(CalmActions.InsulinOpens.INSULIN_DIALOG))
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        assertThat(sent).containsExactly("any")
    }

    @Test
    fun `a locked Insulin opens the reason, whatever Insulin opens says`() {
        home("05_pod_fault", callbacks(CalmActions.InsulinOpens.CALCULATOR))
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        compose.onNodeWithTag(SheetTags.INSULIN_LOCK).assertIsDisplayed()
        assertThat(sent).isEmpty()
    }

    // ---------------------------------------------------------------- owner, 30 Nov 2026: no lock in a low

    @Test
    fun `in an URGENT LOW Insulin keeps its label, opens the menu with the warning, Calculator and Any amount`() {
        home("03_urgent_low_night")
        compose.onNodeWithText("Locked", substring = true).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).assertIsEnabled().performClick()
        compose.onNodeWithTag(SheetTags.INSULIN).assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.INSULIN_LOCK).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.INSULIN_LOW_WARNING)
            .assert(hasText("Glucose is very low", substring = true))
            .assert(hasText("The calculator counts it. Any amount does not."))
        compose.onNodeWithTag(SheetTags.INSULIN_LOW_WARNING).assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        settle()
        compose.onNodeWithTag(SheetTags.CALCULATOR).assertIsDisplayed().performClick()
        assertThat(sent).containsExactly("calculator")
    }

    @Test
    fun `in a LOW the warning names the value and its trend, Any amount opens the stock dialog`() {
        home("03b_low_carbs_required")
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        compose.onNodeWithTag(SheetTags.INSULIN_LOW_WARNING).assert(hasText("Glucose is low: ", substring = true))
        settle()
        compose.onNodeWithTag(SheetTags.ANY_AMOUNT).assertIsDisplayed().performClick()
        assertThat(sent).containsExactly("any")
    }

    @Test
    fun `in a LOW Insulin opens says calculator - it goes there directly, and a hold opens the calculator`() {
        home("03b_low_carbs_required", callbacks(CalmActions.InsulinOpens.CALCULATOR))
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        assertThat(sent).containsExactly("calculator")
        compose.mainClock.advanceTimeBy(NAV_LATCH_MS + 100L)
        sent.clear()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performTouchInput { longClick() }
        assertThat(sent).containsExactly("calculator")
    }

    @Test
    fun `review 1610 - in a LOW Insulin opens says insulin dialog - the menu with the warning opens first`() {
        home("03b_low_carbs_required", callbacks(CalmActions.InsulinOpens.INSULIN_DIALOG))
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        assertThat(sent).isEmpty()
        compose.onNodeWithTag(SheetTags.INSULIN).assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.INSULIN_LOW_WARNING).assert(hasText("Glucose is low: ", substring = true))
        settle()
        compose.onNodeWithTag(SheetTags.ANY_AMOUNT).assertIsDisplayed().performClick()
        assertThat(sent).containsExactly("any")
    }

    @Test
    fun `a stale low opens the menu as AAPS dialogs only, the warning says the last reading was low`() {
        home("03b_low_carbs_required") { it.copy(bgTimestamp = it.now - 20 * 60_000L) }
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        compose.onNodeWithTag(SheetTags.INSULIN).assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.INSULIN_LOW_WARNING).assert(hasText("Last reading was low", substring = true))
        compose.onNodeWithText("The calculator counts it", substring = true).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.INSULIN_REASON).assertIsDisplayed()
    }

    @Test
    fun `in range the Insulin menu has no low warning`() {
        home("01_in_range")
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        compose.onNodeWithTag(SheetTags.INSULIN).assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.INSULIN_LOW_WARNING).assertDoesNotExist()
    }

    @Test
    fun `a low that starts closes the menu (a safety state), the next tap opens it with the warning`() {
        home("01_in_range", initialSheet = CalmSheet.INSULIN)
        settle()
        input = input!!.copy(bgMgdl = 65.0)
        compose.waitForIdle()
        // a LOW that starts is a safety state: the sheet closes so the screen shows it (SheetGuard, unchanged)
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        compose.onNodeWithTag(SheetTags.INSULIN_LOW_WARNING).assertExists()
    }

    @Test
    fun `a double tap on a direct Insulin opens the dialog once`() {
        home("01_in_range", callbacks(CalmActions.InsulinOpens.CALCULATOR))
        compose.mainClock.autoAdvance = false
        val c = center(CalmTags.BTN_INSULIN)
        compose.onRoot().performTouchInput { click(c) }
        compose.mainClock.advanceTimeBy(150)
        compose.onRoot().performTouchInput { click(c) }
        compose.mainClock.advanceTimeBy(150)
        assertThat(sent).containsExactly("calculator")
        // after the latch, a new tap opens it again
        compose.mainClock.advanceTimeBy(1_100)
        compose.onRoot().performTouchInput { click(c) }
        compose.mainClock.advanceTimeBy(50)
        assertThat(sent).containsExactly("calculator", "calculator")
    }

    @Test
    fun `a double tap on Insulin opens the menu once, the second tap hits nothing`() {
        home("01_in_range")
        compose.mainClock.autoAdvance = false
        val c = center(CalmTags.BTN_INSULIN)
        compose.onRoot().performTouchInput { click(c) }
        compose.mainClock.advanceTimeBy(120)
        compose.onRoot().performTouchInput { click(c) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithTag(SheetTags.INSULIN).assertExists()
        assertThat(sent).isEmpty()
        // after the lockout the same spot is text only: still nothing
        compose.onRoot().performTouchInput { click(c) }
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithTag(SheetTags.INSULIN).assertExists()
        assertThat(sent).isEmpty()
        // the spot under the buttons holds the reassurance text, and nothing that acts
        val spot = compose.onNodeWithTag(SheetTags.BUTTON_SPOT).fetchSemanticsNode().boundsInRoot
        assertThat(spot.contains(c)).isTrue()
    }

    @Test
    fun `touches in the first 400 ms after the sheet settled are ignored`() {
        home("01_in_range")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithTag(SheetTags.CALCULATOR).performClick()
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS - 200L)
        compose.onNodeWithTag(SheetTags.CALCULATOR).performClick()
        compose.onNodeWithTag(SheetTags.CANCEL).performClick()
        compose.mainClock.advanceTimeBy(50)
        assertThat(sent).isEmpty()
        compose.onNodeWithTag(SheetTags.INSULIN).assertExists()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag(SheetTags.CALCULATOR).performClick()
        compose.mainClock.advanceTimeBy(50)
        assertThat(sent).containsExactly("calculator")
    }

    @Test
    fun `row 1 stays live while a sheet is open, also during the lockout`() {
        home("01_in_range", callbacks().copy(onPod = { sent += "capsule_pod" }), initialSheet = CalmSheet.INSULIN)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Pod, 1 day 4 hours left").performClick()
        compose.mainClock.advanceTimeBy(50)
        assertThat(sent).containsExactly("capsule_pod")
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()
    }

    /**
     * Distinct designs (29 Nov 2026): Full AAPS moved to the bottom row, which an open sheet covers (its Cancel sits
     * there). A tap on its spot never opens the stock screen under a sheet; with the sheet closed it is one tap
     */
    @Test
    fun `an open sheet covers Full AAPS, closed it is one tap`() {
        home("01_in_range", initialSheet = CalmSheet.INSULIN)
        settle()
        val spot = compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { click(spot) }
        compose.waitForIdle()
        assertThat(sent).doesNotContain("full")
        if (compose.onAllNodesWithTag(SheetTags.INSULIN).fetchSemanticsNodes().isNotEmpty()) compose.onNodeWithTag(SheetTags.CANCEL).performClick()
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()
        compose.mainClock.advanceTimeBy(NAV_LATCH_MS + 100L)
        compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).performClick()
        assertThat(sent).containsExactly("full")
    }

    @Test
    fun `Cancel, the dimmed screen and Back close without opening anything`() {
        home("01_in_range", initialSheet = CalmSheet.INSULIN)
        settle()
        compose.onNodeWithTag(SheetTags.CANCEL).performClick()
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()

        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        settle()
        compose.onNodeWithTag(SheetTags.OVERLAY).performTouchInput { click(Offset(width / 2f, 20f)) }
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()

        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        settle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()
        assertThat(compose.activity.isFinishing).isFalse()
        assertThat(sent).isEmpty()
    }

    @Test
    fun `the sheet closes when a bolus starts`() {
        home("01_in_range", initialSheet = CalmSheet.INSULIN)
        compose.onNodeWithTag(SheetTags.INSULIN).assertExists()
        input = input!!.copy(bolus = RunningBolus(1.0, 0.1, 10, smb = false))
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()
    }

    @Test
    fun `the sheet closes on a new URGENT, not on the one it opened over`() {
        home("01_in_range", initialSheet = CalmSheet.INSULIN) {
            it.copy(notes = listOf(Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "first", it.now - 60_000)))
        }
        compose.onNodeWithTag(SheetTags.INSULIN).assertExists()
        input = input!!.copy(iob = 1.3)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.INSULIN).assertExists()
        input = input!!.copy(notes = input!!.notes + Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, "second", input!!.now))
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()
    }

    // ---------------------------------------------------------------- review of steps 1–5: never over a safety state

    /**
     * More (no close rule of its own) is open over a calm screen; [change] makes one safety state start: the sheet
     * closes, the screen with the state is visible.
     */
    private fun closesOn(sheet: CalmSheet = CalmSheet.MORE, fixture: String = "01_in_range", change: (CalmInput) -> CalmInput) {
        home(fixture, initialSheet = sheet)
        val tag = if (sheet == CalmSheet.GLANCE) SheetTags.GLANCE else SheetTags.MORE
        compose.onNodeWithTag(tag).assertExists()
        // a change that is no safety state keeps it open
        input = input!!.copy(iob = input!!.iob + 0.3)
        compose.waitForIdle()
        compose.onNodeWithTag(tag).assertExists()
        input = change(input!!)
        compose.waitForIdle()
        compose.onNodeWithTag(tag).assertDoesNotExist()
    }

    private val min = 60_000L

    @Test
    fun `a sheet closes when a LOW starts`() = closesOn { it.copy(bgMgdl = 65.0) }

    @Test
    fun `a sheet closes when an URGENT LOW starts`() = closesOn { it.copy(bgMgdl = 50.0) }

    @Test
    fun `a sheet closes when a LOW turns URGENT LOW`() = closesOn(fixture = "03b_low_carbs_required") { it.copy(bgMgdl = 48.0) }

    @Test
    fun `a sheet closes when the glucose turns old`() = closesOn { it.copy(bgTimestamp = it.now - 13 * min) }

    @Test
    fun `a sheet closes when there is no glucose`() = closesOn(CalmSheet.GLANCE) { it.copy(bgMgdl = null, bgTimestamp = null) }

    @Test
    fun `a sheet closes when the loop turns red`() = closesOn { it.copy(lastLoopRun = it.now - 16 * min) }

    @Test
    fun `a sheet closes when the pump is disconnected`() = closesOn { it.copy(mode = RM.Mode.DISCONNECTED_PUMP) }

    @Test
    fun `a sheet closes on a pod fault, also without an URGENT banner`() =
        closesOn { it.copy(notes = listOf(Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.NORMAL, "fault", it.now))) }

    @Test
    fun `a sheet closes when the pod is suspended`() =
        closesOn(CalmSheet.GLANCE) { it.copy(pumpSuspended = true, mode = RM.Mode.SUSPENDED_BY_PUMP) }

    @Test
    fun `a sheet closes when the pump is not reached`() =
        closesOn { it.copy(notes = listOf(Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.NORMAL, "unreachable", it.now))) }

    @Test
    fun `a sheet closes when AAPS asks for carbs`() = closesOn { it.copy(carbsReq = 15) }

    @Test
    fun `a sheet stays open over a state that was there when it was opened`() {
        home("03b_low_carbs_required", initialSheet = CalmSheet.MORE)
        input = input!!.copy(iob = 0.4, bgMgdl = 66.0)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.MORE).assertExists()
    }

    @Test
    fun `a sheet stays open over a high`() {
        home("01_in_range", initialSheet = CalmSheet.MORE)
        input = input!!.copy(bgMgdl = 260.0)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.MORE).assertExists()
    }

    @Test
    fun `a sheet closes when the app goes to the background (ON_STOP)`() {
        home("01_in_range")
        compose.onNodeWithTag(CalmTags.MORE).performClick()
        compose.onNodeWithTag(SheetTags.MORE).assertExists()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.MORE).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.HERO).assertIsDisplayed()
    }

    @Test
    fun `a sheet is not restored after a restart`() {
        val f = fixture("01_in_range")
        val restore = StateRestorationTester(compose)
        restore.setContent {
            CalmHome(
                state = CalmStateMapper.map(f.input), curve = f.curve, colors = CalmPalette.Dark,
                format = CalmFormat(Locale.ENGLISH) { "14:00" }, callbacks = callbacks()
            )
        }
        compose.onNodeWithTag(CalmTags.MORE).performClick()
        compose.onNodeWithTag(SheetTags.MORE).assertExists()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag(SheetTags.MORE).assertDoesNotExist()
    }

    @Test
    fun `the menu closes when Insulin becomes locked`() {
        home("01_in_range", initialSheet = CalmSheet.INSULIN)
        // a bolus given elsewhere (the watch) 10 s ago: Locked(JUST_GIVEN)
        input = input!!.copy(lastBolus = LastBolus(1.0, input!!.now - 10_000L))
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.INSULIN).assertDoesNotExist()
    }

    @Test
    fun `the lock sheet closes when the lock ends`() {
        home("01_in_range", initialSheet = CalmSheet.INSULIN_LOCK) { it.copy(lastBolus = LastBolus(1.0, it.now - 10_000L)) }
        compose.onNodeWithTag(SheetTags.INSULIN_LOCK).assertExists()
        input = input!!.copy(lastBolus = LastBolus(1.0, input!!.now - 10 * 60_000L))
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.INSULIN_LOCK).assertDoesNotExist()
    }

    @Test
    fun `a locked Insulin explains the reason and offers no dose`() {
        home("05_pod_fault")
        compose.onAllNodesWithText("Pod fault")[0].assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        compose.onNodeWithTag(SheetTags.INSULIN_LOCK).assertIsDisplayed()
        compose.onNodeWithText("Insulin is locked").assertIsDisplayed()
        compose.onAllNodesWithText("Change the pod first", substring = true)[0].assertExists()
        compose.onNodeWithTag(SheetTags.CALCULATOR).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.ANY_AMOUNT).assertDoesNotExist()
        assertThat(sent).isEmpty()
    }

    @Test
    fun `AAPS dialogs only names the reason in the menu, the calculator asks for a fingerstick on old glucose`() {
        home("04_no_glucose_20min")
        // C22: the button keeps its sub-line for the last bolus only; the reason is said once, in the menu
        compose.onNodeWithText("AAPS dialogs only", substring = true).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        compose.onNodeWithTag(SheetTags.INSULIN_REASON).assert(hasText("No fresh glucose · the calculator takes a fingerstick"))
        compose.onNodeWithText("Meal with carbs · enter a fingerstick value").assertIsDisplayed()
    }

    @Test
    fun `just bolused shows the amount and age on the button for 15 min`() {
        home("01_in_range") { it.copy(lastBolus = LastBolus(1.0, it.now - 2 * 60_000)) }
        // C22: the sub-line is the stored amount (the widgets' amount text, decimal comma)
        compose.onNodeWithText("1,0 U · 2 min ago").assertIsDisplayed()
    }

    @Test
    fun `a control the role does not allow is not in the menu`() {
        home("01_in_range", callbacks(calculator = false))
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        compose.onNodeWithTag(SheetTags.CALCULATOR).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.ANY_AMOUNT).assertIsDisplayed()
    }

    @Test
    fun `viewing only has no Insulin and no Target`() {
        home("01b_viewing_only")
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.BTN_TARGET).assertDoesNotExist()
        compose.onNodeWithText("Viewing only").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- context rows

    @Test
    fun `a low offers Carbs eaten, the stock carbs dialog, and shows what was recorded`() {
        home("03b_low_carbs_required") { it.copy(recordedCarbs = CarbsRecord(20.0, it.now - 5 * 60_000)) }
        compose.onNodeWithText("20 g recorded 14:00").assertIsDisplayed()
        compose.onNodeWithText("Carbs eaten").performClick()
        assertThat(sent).containsExactly("carbs")
    }

    @Test
    fun `a pod fault offers Record pen dose next to Open pod`() {
        home("05_pod_fault")
        compose.onNodeWithText("Used a pen meanwhile? Record it.").assertIsDisplayed()
        compose.onNodeWithText("Record pen dose").performClick()
        assertThat(sent).containsExactly("any")
        compose.mainClock.advanceTimeBy(NAV_LATCH_MS + 100)
        compose.onNodeWithText("Open pod").performClick()
        assertThat(sent).containsExactly("any", "pod").inOrder()
    }

    @Test
    fun `Stop is never latched`() {
        home("06c_bolus_running")
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("Stop").performClick()
        assertThat(sent).containsExactly("stop", "stop")
    }
}
