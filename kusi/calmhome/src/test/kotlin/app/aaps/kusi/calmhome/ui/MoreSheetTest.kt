package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import app.aaps.kusi.calmhome.ui.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.aaps.kusi.calmhome.ui.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.MoreData
import app.aaps.kusi.calmhome.nav.LoopPumpOffer
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
import app.aaps.kusi.calmhome.ui.sheets.StripCells
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The More sheet (design §10 step 4): Loop and pump first, each running-mode button hands exactly the stock command
 * to the stock view model path once (LoopPumpTest drives that path through the real view model and its confirm), the
 * actions open one stock element each, devices, today, Open full AAPS and the gear. A control the role does not allow
 * is not shown.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class MoreSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sent = mutableListOf<String>()

    private fun more(
        fixture: String = "01_in_range",
        data: MoreData = CalmFixtures.more(),
        cb: CalmCallbacks = CalmFixtures.allCallbacks(sent),
        transform: (CalmInput) -> CalmInput = { it }
    ) {
        val f = CalmFixtures.all(Locale.ENGLISH).first { it.name == fixture }
        compose.setContent {
            CalmHome(
                state = CalmStateMapper.map(transform(f.input)),
                curve = f.curve,
                colors = CalmPalette.Dark,
                format = CalmFormat(Locale.ENGLISH) { "14:00" },
                callbacks = cb,
                more = data,
                glance = CalmFixtures.GLANCE
            )
        }
        compose.onNodeWithTag(CalmTags.MORE).performClick()
        settle()
        compose.onNodeWithTag(SheetTags.MORE).assertIsDisplayed()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
    }

    /** the unclipped position: the sheet scrolls, so lower rows are outside the visible part */
    private fun top(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.y

    @Test
    fun `the header shows the glucose with its state word (review of steps 1–5)`() {
        more("03_urgent_low_night")
        compose.onNodeWithTag(StripCells.GLUCOSE_TAG, useUnmergedTree = true).assertIsDisplayed()
            .assert(hasAnyDescendant(hasText("URGENT LOW", substring = true)))
    }

    @Test
    fun `the header says when old glucose was read`() {
        more("04_no_glucose_20min")
        compose.onNodeWithTag(StripCells.GLUCOSE_TAG, useUnmergedTree = true).assertIsDisplayed()
            .assert(hasAnyDescendant(hasText("14:00", substring = true)))
    }

    @Test
    fun `Loop and pump comes first, above the actions, devices and today`() {
        more()
        compose.onNodeWithText("Loop and pump").assertIsDisplayed()
        compose.onNodeWithText("Now: Closed Loop").assertIsDisplayed()
        compose.onNodeWithText("Last loop run 1 min ago").assertIsDisplayed()
        assertThat(top(SheetTags.MORE_PAUSE)).isLessThan(top(SheetTags.MORE_CALCULATOR))
        assertThat(top(SheetTags.MORE_CALCULATOR)).isLessThan(top(SheetTags.MORE_POD))
        assertThat(top(SheetTags.MORE_POD)).isLessThan(top(SheetTags.MORE_TODAY))
        assertThat(sent).isEmpty()
    }

    @Test
    fun `Pause loop 1 h hands exactly the stock command once and closes the sheet`() {
        more()
        tap(SheetTags.MORE_PAUSE)
        assertThat(sent).containsExactly("rm:SUSPENDED_BY_USER/SUSPEND/60")
        compose.onNodeWithTag(SheetTags.MORE).assertDoesNotExist()
    }

    @Test
    fun `Disconnect pump opens the stock durations, a duration hands the stock command`() {
        more()
        compose.onNodeWithTag(SheetTags.moreDisconnectFor(60)).assertDoesNotExist()
        tap(SheetTags.MORE_DISCONNECT)
        assertThat(sent).isEmpty()
        // Dash: 30 min allowed, 15 min not (the pump's own steps, as the stock screen offers them)
        compose.onNodeWithTag(SheetTags.moreDisconnectFor(15)).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.moreDisconnectFor(30)).assertExists()
        compose.onNodeWithTag(SheetTags.moreDisconnectFor(180)).assertExists()
        tap(SheetTags.moreDisconnectFor(120))
        assertThat(sent).containsExactly("rm:DISCONNECTED_PUMP/DISCONNECT/120")
    }

    @Test
    fun `paused - Resume, disconnected - Reconnect`() {
        more("05b_loop_paused", data = CalmFixtures.more(CalmFixtures.PAUSED_OFFER))
        tap(SheetTags.MORE_RESUME)
        assertThat(sent).containsExactly("rm:RESUME/RESUME/0")
    }

    @Test
    fun `disconnected offers Reconnect only`() {
        more(data = CalmFixtures.more(CalmFixtures.DISCONNECTED_OFFER))
        compose.onNodeWithTag(SheetTags.MORE_PAUSE).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.MORE_DISCONNECT).assertDoesNotExist()
        tap(SheetTags.MORE_RECONNECT)
        assertThat(sent).containsExactly("rm:RESUME/RECONNECT/0")
    }

    @Test
    fun `while the stock state loads, nothing is offered`() {
        more(data = MoreData(loopPump = LoopPumpOffer(loading = true)))
        compose.onNodeWithText("Reading the loop state…").assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.MORE_PAUSE).assertDoesNotExist()
    }

    @Test
    fun `Modes opens the stock running-mode screen`() {
        more()
        tap(SheetTags.MORE_MODES)
        assertThat(sent).containsExactly("modes")
    }

    @Test
    fun `each action opens its one stock element, once`() {
        val tiles = listOf(
            SheetTags.MORE_CALCULATOR to "calculator", SheetTags.MORE_CARBS to "carbs", SheetTags.MORE_ANY_AMOUNT to "any",
            SheetTags.MORE_BG_CHECK to "bg_check", SheetTags.MORE_NOTE to "note", SheetTags.MORE_SENSOR_INSERT to "sensor_insert",
            SheetTags.MORE_SCENES to "scenes", SheetTags.MORE_PROFILE to "profile", SheetTags.MORE_NOTIFICATIONS to "notes"
        )
        more()
        tap(SheetTags.MORE_CALCULATOR)
        assertThat(sent).containsExactly("calculator")
        tiles.drop(1).forEach { (tag, event) ->
            sent.clear()
            compose.mainClock.advanceTimeBy(NAV_LATCH_MS + 100)
            compose.onNodeWithTag(CalmTags.MORE).performClick()
            settle()
            tap(tag)
            assertThat(sent).containsExactly(event)
        }
    }

    @Test
    fun `a control the role does not allow is not on the sheet`() {
        more(cb = CalmFixtures.allCallbacks(sent).copy(onRunningMode = null, onModes = null, onScenes = null, onProfile = null, onCalmSettings = null))
        compose.onNodeWithText("Loop and pump").assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.MORE_PAUSE).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.MORE_SCENES).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.MORE_PROFILE).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.MORE_SETTINGS).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.MORE_FULL_AAPS).assertExists()
    }

    @Test
    fun `devices show the reservoir and the lives, a tap opens the pump screen or the CGM app`() {
        more()
        compose.onNodeWithText("50+ U in the reservoir").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("1d 20h old · 1d 4h left").assertExists()
        compose.onNodeWithText("Open Juggluco").assertExists()
        tap(SheetTags.MORE_POD)
        assertThat(sent).containsExactly("pod")
    }

    @Test
    fun `the sensor card opens the CGM app`() {
        more()
        tap(SheetTags.MORE_SENSOR)
        assertThat(sent).containsExactly("sensor")
    }

    @Test
    fun `C31 - Last 24 h shows the widgets' time in range, TDD and the long-term mean`() {
        more()
        compose.onNodeWithTag(SheetTags.MORE_TODAY).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Last 24 h · range 3,9–10").assertExists()
        compose.onNodeWithTag(SheetTags.MORE_TODAY).assert(hasAnyDescendant(hasText("In range 24 h")))
        compose.onNodeWithTag(SheetTags.MORE_TODAY).assert(hasAnyDescendant(hasText("86")))
        compose.onNodeWithTag(SheetTags.MORE_TODAY).assert(hasAnyDescendant(hasText("38,4")))
        compose.onNodeWithTag(SheetTags.MORE_TODAY).assert(hasAnyDescendant(hasText("Mean 14 days")))
        compose.onNodeWithTag(SheetTags.MORE_TODAY).assert(hasAnyDescendant(hasText("7,4")))
        compose.onNodeWithText("Today since 00:00").assertDoesNotExist()
    }

    @Test
    fun `C31 - without enough days there is no mean, without numbers a dash`() {
        more(data = CalmFixtures.more().copy(last24h = app.aaps.kusi.calmhome.model.Last24h(tirPct = null, tddU = null)))
        compose.onNodeWithTag(SheetTags.MORE_TODAY).performScrollTo()
        compose.onNodeWithTag(SheetTags.MORE_TODAY).assert(hasAnyDescendant(hasText("–")))
        compose.onNodeWithText("Mean", substring = true).assertDoesNotExist()
    }

    @Test
    fun `C32 - Pause loop 1 h says what it ends while the loop runs a low temp`() {
        more(data = CalmFixtures.more(lowTemp = app.aaps.kusi.calmhome.model.LowTemp(rate = 0.0, profileBasal = 0.85)))
        compose.onNodeWithTag(SheetTags.MORE_PAUSE).assert(hasText("Ends the loop's 0,00 U/h · normal basal 0,85 U/h restarts. AAPS asks first.", substring = true))
        tap(SheetTags.MORE_PAUSE)
        // the stock command, unchanged
        assertThat(sent).containsExactly("rm:SUSPENDED_BY_USER/SUSPEND/60")
    }

    @Test
    fun `finding b - while paused, Resume with the end of the pause and no second Pause 1 h`() {
        more("05b_loop_paused", data = CalmFixtures.more(CalmFixtures.PAUSED_OFFER))
        compose.onNodeWithTag(SheetTags.MORE_PAUSE).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.MORE_RESUME).assert(hasText("Paused until 14:00 · AAPS asks first.", substring = true))
    }

    @Test
    fun `Open full AAPS and the gear`() {
        more()
        tap(SheetTags.MORE_SETTINGS)
        assertThat(sent).containsExactly("settings")
        compose.mainClock.advanceTimeBy(NAV_LATCH_MS + 100)
        compose.onNodeWithTag(CalmTags.MORE).performClick()
        settle()
        tap(SheetTags.MORE_FULL_AAPS)
        assertThat(sent).containsExactly("settings", "full").inOrder()
        compose.onNodeWithTag(SheetTags.MORE).assertDoesNotExist()
    }

    @Test
    fun `db-export - Database copy sits above Open full AAPS, opens its screen once and closes the sheet`() {
        more(cb = CalmFixtures.allCallbacks(sent).copy(onDbCopy = { sent += "dbcopy" }))
        compose.onNodeWithTag(SheetTags.MORE_DB_COPY).performScrollTo()
            .assert(hasText("Database copy", substring = true))
            .assert(hasText("For What-If · holds your health data", substring = true))
        assertThat(top(SheetTags.MORE_DB_COPY)).isLessThan(top(SheetTags.MORE_FULL_AAPS))
        tap(SheetTags.MORE_DB_COPY)
        assertThat(sent).containsExactly("dbcopy")
        compose.onNodeWithTag(SheetTags.MORE).assertDoesNotExist()
    }

    @Test
    fun `db-export - no row without the callback (role without Maintenance, or the stock fixture)`() {
        more()
        compose.onNodeWithTag(SheetTags.MORE_FULL_AAPS).performScrollTo()
        compose.onNodeWithTag(SheetTags.MORE_DB_COPY).assertDoesNotExist()
    }

    @Test
    fun `Pause again within the latch hands the command once`() {
        more()
        tap(SheetTags.MORE_PAUSE)
        // reopen at once and tap Pause again, still inside the 1 s latch
        compose.onNodeWithTag(CalmTags.MORE).performClick()
        settle()
        tap(SheetTags.MORE_PAUSE)
        assertThat(sent).containsExactly("rm:SUSPENDED_BY_USER/SUSPEND/60")
    }
}
