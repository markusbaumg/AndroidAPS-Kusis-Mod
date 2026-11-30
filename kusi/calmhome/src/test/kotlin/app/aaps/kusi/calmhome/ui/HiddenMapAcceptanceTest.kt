package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import app.aaps.kusi.calmhome.ui.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Design §6, the acceptance checklist of what is hidden: each of the 19 rows is reached by **taps only** (a hold is
 * only ever a shortcut of a tap path), **at most two levels deep** (home → a sheet → the stock screen). Every row
 * starts from a fresh Calm home.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class HiddenMapAcceptanceTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sent = mutableListOf<String>()
    private var round by mutableIntStateOf(0)
    private var fixtureName by mutableStateOf("01_in_range")

    /** One step: a tap on [tag]; [opensSheet] = this tap opens a sheet (a level), whose content may scroll */
    private data class Step(val tag: String, val opensSheet: Boolean = false, val inSheet: Boolean = false)

    private fun home(fixture: String = "01_in_range") {
        fixtureName = fixture
        if (round == 0) {
            compose.setContent {
                val f = CalmFixtures.all(Locale.ENGLISH).first { it.name == fixtureName }
                val input = f.input.copy(
                    notes = listOf(Note(NotificationId.LOOP_NOT_RUNNING, NotificationLevel.NORMAL, "info", f.input.now - 60_000L))
                )
                key(round, fixtureName) {
                    CalmHome(
                        state = CalmStateMapper.map(input),
                        curve = f.curve,
                        colors = CalmPalette.Dark,
                        format = CalmFormat(Locale.ENGLISH) { "14:00" },
                        callbacks = CalmFixtures.allCallbacks(sent),
                        more = CalmFixtures.more(),
                        glance = CalmFixtures.GLANCE
                    )
                }
            }
        }
        round++
        sent.clear()
        compose.mainClock.advanceTimeBy(NAV_LATCH_MS + 100)
        compose.waitForIdle()
    }

    /** Runs a tap path from a fresh home and returns what it sent; fails above two levels */
    private fun path(vararg steps: Step, fixture: String = "01_in_range"): List<String> {
        home(fixture)
        assertThat(steps.count { it.opensSheet }).isAtMost(1)
        assertThat(steps.size).isAtMost(3)
        steps.forEach { s ->
            val node = compose.onNodeWithTag(s.tag)
            if (s.inSheet) node.performScrollTo()
            node.performClick()
            if (s.opensSheet) {
                compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
                compose.waitForIdle()
            }
        }
        return sent.toList()
    }

    private val more = Step(CalmTags.MORE, opensSheet = true)
    private fun inMore(tag: String) = Step(tag, inSheet = true)

    @Test
    fun `the 19 rows of the hidden map are reached by taps, at most two levels deep`() {
        // 1 Pause loop 1 h: More → Pause loop 1 h (then the stock confirm) · Loop segment → AAPS loop screen
        assertThat(path(more, inMore(SheetTags.MORE_PAUSE))).containsExactly("rm:SUSPENDED_BY_USER/SUSPEND/60")
        home()
        // Loop adoption 2: the Loop segment opens the Loop status sheet; its Modes row is the stock running-mode screen
        compose.onNodeWithContentDescription("Loop, 1 minute").performClick()
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.LOOP).assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.LOOP_MODES).performScrollTo().performClick()
        assertThat(sent).containsExactly("modes")
        // 2 Disconnect, durations, modes, Resume: More → Disconnect pump… → a duration · More → Modes · row "Resume"
        assertThat(path(more, inMore(SheetTags.MORE_DISCONNECT), inMore(SheetTags.moreDisconnectFor(60)))).containsExactly("rm:DISCONNECTED_PUMP/DISCONNECT/60")
        assertThat(path(more, inMore(SheetTags.MORE_MODES))).containsExactly("modes")
        home("05b_loop_paused")
        compose.onNodeWithText("Resume").performClick()
        assertThat(sent).containsExactly("resume_row")
        // 3 Calculator: Insulin → Calculator · More → Calculator · shortcut: hold Insulin
        assertThat(path(Step(CalmTags.BTN_INSULIN, opensSheet = true), Step(SheetTags.CALCULATOR))).containsExactly("calculator")
        assertThat(path(more, inMore(SheetTags.MORE_CALCULATOR))).containsExactly("calculator")
        home()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performTouchInput { longClick() }
        assertThat(sent).containsExactly("calculator")
        // 4 Any amount: Insulin → Any amount · More → Any amount
        assertThat(path(Step(CalmTags.BTN_INSULIN, opensSheet = true), Step(SheetTags.ANY_AMOUNT))).containsExactly("any")
        assertThat(path(more, inMore(SheetTags.MORE_ANY_AMOUNT))).containsExactly("any")
        // 5 Carbs: More → Carbs
        assertThat(path(more, inMore(SheetTags.MORE_CARBS))).containsExactly("carbs")
        // 6 Custom target: Target → Custom target… · shortcut: hold Target
        assertThat(path(Step(CalmTags.BTN_TARGET, opensSheet = true), Step(SheetTags.TT_CUSTOM, inSheet = true))).containsExactly("tt")
        home()
        compose.onNodeWithTag(CalmTags.BTN_TARGET).performTouchInput { longClick() }
        assertThat(sent).containsExactly("tt")
        // 7 Scenes, 8 Profile %, 9 BG check / Note / sensor change
        assertThat(path(more, inMore(SheetTags.MORE_SCENES))).containsExactly("scenes")
        assertThat(path(more, inMore(SheetTags.MORE_PROFILE))).containsExactly("profile")
        assertThat(path(more, inMore(SheetTags.MORE_BG_CHECK))).containsExactly("bg_check")
        assertThat(path(more, inMore(SheetTags.MORE_NOTE))).containsExactly("note")
        assertThat(path(more, inMore(SheetTags.MORE_SENSOR_INSERT))).containsExactly("sensor_insert")
        // 10 Notifications: the notes chip (bottom row) · More → Notifications
        assertThat(path(Step(CalmTags.NOTES_CHIP))).containsExactly("notes")
        assertThat(path(more, inMore(SheetTags.MORE_NOTIFICATIONS))).containsExactly("notes")
        // 11 Pod detail: More → Devices (reservoir, change due) → the pump screen
        assertThat(path(more, inMore(SheetTags.MORE_POD))).containsExactly("pod")
        home()
        compose.onNodeWithTag(CalmTags.MORE).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("50+ U in the reservoir").performScrollTo().assertIsDisplayed()
        // 12 Sensor detail, CGM app: More → Devices → the CGM app
        assertThat(path(more, inMore(SheetTags.MORE_SENSOR))).containsExactly("sensor")
        // 13 Today: More → Today (information)
        path(more)
        compose.onNodeWithTag(SheetTags.MORE_TODAY).performScrollTo().assertIsDisplayed()
        // 14 Glance: tap the number or the meta line
        assertThat(path(Step(CalmTags.HERO, opensSheet = true))).isEmpty()
        compose.onNodeWithTag(SheetTags.GLANCE).assertIsDisplayed()
        // 15 Active insulin split: tap the IOB pill (facts compact: the inline card, no dialog)
        assertThat(path(Step(CalmTags.FACTS_IOB))).isEmpty()
        compose.onNodeWithTag(CalmTags.FACTS_CARD_IOB).assertExists()
        compose.onNodeWithTag(CalmTags.FACTS_IOB).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        // 16 12 h and 24 h (C34, redesign): More → Curve 12 h · shortcut: a double tap on the curve → 24 h
        assertThat(path(more, inMore(SheetTags.range(12)))).isEmpty()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Glucose, last 12 hours", substring = true).assertIsDisplayed()
        compose.onNodeWithTag(CurveTags.PLOT).performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Glucose, last 24 hours", substring = true).assertIsDisplayed()
        // the legend "What the marks mean" is in More (Loop adoption 8)
        assertThat(path(more, inMore(SheetTags.MORE_LEGEND))).isEmpty()
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.LEGEND).assertIsDisplayed()
        // 17 Value at a past time: press and hold the curve, information only (nothing sent, the range stays)
        home()
        compose.onNodeWithTag(CurveTags.PLOT).performTouchInput { longClick() }
        assertThat(sent).isEmpty()
        compose.onNodeWithContentDescription("Glucose, last 3 hours", substring = true).assertIsDisplayed()
        // 18 Calm home settings: More → gear
        assertThat(path(more, inMore(SheetTags.MORE_SETTINGS))).containsExactly("settings")
        // 19 Everything else: Full AAPS (the bottom row's left chip, distinct designs) · More → Open full AAPS
        assertThat(path(Step(CalmTags.FULL_AAPS_PILL))).containsExactly("full")
        assertThat(path(more, inMore(SheetTags.MORE_FULL_AAPS))).containsExactly("full")
    }

    /**
     * §7 (distinct designs, 29 Nov 2026): Full AAPS is one tap from the home screen in every safety state, now from the
     * bottom row's left chip (an open sheet covers it; Back, Cancel or a tap above closes the sheet first)
     */
    @Test
    fun `Full AAPS is one tap from the home screen in every safety state`() {
        listOf(
            "01_in_range", "03_urgent_low_night", "03b_low_carbs_required", "04_no_glucose_20min", "05_pod_fault",
            "05b_loop_paused", "05c_loop_not_running", "06c_bolus_running", "01b_viewing_only"
        ).forEach { fixture ->
            assertWithMessage(fixture).that(path(Step(CalmTags.FULL_AAPS_PILL), fixture = fixture)).containsExactly("full")
        }
    }
}
