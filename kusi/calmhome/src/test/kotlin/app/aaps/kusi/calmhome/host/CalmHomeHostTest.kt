package app.aaps.kusi.calmhome.host

import androidx.activity.ComponentActivity
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import app.aaps.kusi.calmhome.ui.onNodeWithText
import androidx.compose.ui.test.performClick
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.model.RunningBolus
import app.aaps.kusi.calmhome.ui.CalmCallbacks
import app.aaps.kusi.calmhome.ui.CalmFixtures
import app.aaps.kusi.calmhome.ui.CalmFormat
import app.aaps.kusi.calmhome.ui.CalmHomeScreen
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.CalmTags
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The host (design §10 step 1): off → stock only; on → calm; one screen composed at a time; Full AAPS and back (pill
 * and Back); failed protection → finish; the URGENT auto-sheet is consumed; the never-hidden elements of §7 and the
 * step-1 verbs.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp")
class CalmHomeHostTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun switch(enabled: Boolean, startFull: Boolean = false, changes: MutableList<Boolean> = mutableListOf()) {
        compose.setContent {
            CalmHomeSwitch(
                enabled = enabled,
                startFull = startFull,
                onShowFullChanged = { changes += it },
                calm = { onFull -> Button(onClick = onFull) { Text("CALM") } },
                stock = { Text("STOCK") }
            )
        }
    }

    @Test
    fun `off shows the stock overview only`() {
        switch(enabled = false)
        compose.onNodeWithText("STOCK").assertIsDisplayed()
        compose.onNodeWithText("CALM").assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.BACK_TO_CALM).assertDoesNotExist()
    }

    @Test
    fun `on shows calm only, never both`() {
        switch(enabled = true)
        compose.onNodeWithText("CALM").assertIsDisplayed()
        compose.onNodeWithText("STOCK").assertDoesNotExist()
    }

    @Test
    fun `Full AAPS and the pill back`() {
        val changes = mutableListOf<Boolean>()
        switch(enabled = true, changes = changes)
        compose.onNodeWithText("CALM").performClick()
        compose.onNodeWithText("STOCK").assertIsDisplayed()
        compose.onNodeWithText("CALM").assertDoesNotExist()
        // the pill is under the double-tap guard too: it takes a tap once the guard has passed
        compose.mainClock.advanceTimeBy(SwitchRules.FULL_LOCKOUT_MS + 100L)
        compose.onNodeWithTag(CalmTags.BACK_TO_CALM).performClick()
        compose.onNodeWithText("CALM").assertIsDisplayed()
        compose.onNodeWithText("STOCK").assertDoesNotExist()
        assertThat(changes).containsExactly(true, false).inOrder()
    }

    /**
     * Distinct designs (29 Nov 2026): Full AAPS sits bottom left on Calm home, the stock bottom bar's leftmost item is
     * Treatments: a touch in the first 400 ms after the switch never reaches the stock screen, nor the pill back
     */
    @Test
    fun `a second tap on Full AAPS never lands on the stock screen`() {
        var stockTaps = 0
        var changes = 0
        compose.setContent {
            CalmHomeSwitch(
                enabled = true,
                startFull = false,
                onShowFullChanged = { changes++ },
                calm = { onFull -> Button(onClick = onFull) { Text("CALM") } },
                stock = { Button(onClick = { stockTaps++ }) { Text("STOCK") } }
            )
        }
        assertThat(SwitchRules.FULL_LOCKOUT_MS).isEqualTo(400L)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("CALM").performClick()
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("STOCK").performClick()
        compose.onNodeWithTag(CalmTags.BACK_TO_CALM).performClick()
        compose.mainClock.advanceTimeBy(SwitchRules.FULL_LOCKOUT_MS - 200L)
        compose.onNodeWithText("STOCK").performClick()
        compose.mainClock.advanceTimeBy(50)
        assertThat(stockTaps).isEqualTo(0)
        // the pill did not take Calm home back either
        compose.onNodeWithText("STOCK").assertExists()
        assertThat(changes).isEqualTo(1)
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("STOCK").performClick()
        compose.mainClock.advanceTimeBy(50)
        assertThat(stockTaps).isEqualTo(1)
    }

    @Test
    fun `a restored Full AAPS takes taps at once (no switch, no guard)`() {
        var stockTaps = 0
        compose.setContent {
            CalmHomeSwitch(enabled = true, startFull = true, onShowFullChanged = {}, calm = { Text("CALM") }, stock = { Button(onClick = { stockTaps++ }) { Text("STOCK") } })
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("STOCK").performClick()
        compose.mainClock.advanceTimeBy(50)
        assertThat(stockTaps).isEqualTo(1)
    }

    @Test
    fun `Back from Full AAPS returns to calm`() {
        switch(enabled = true)
        compose.onNodeWithText("CALM").performClick()
        compose.onNodeWithText("STOCK").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("CALM").assertIsDisplayed()
        compose.onNodeWithText("STOCK").assertDoesNotExist()
        assertThat(compose.activity.isFinishing).isFalse()
    }

    @Test
    fun `remember Full AAPS starts on the stock overview`() {
        switch(enabled = true, startFull = true)
        compose.onNodeWithText("STOCK").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.BACK_TO_CALM).assertIsDisplayed()
    }

    @Test
    fun `turning the setting off returns to the stock overview at once`() {
        var enabled by mutableStateOf(true)
        compose.setContent {
            CalmHomeSwitch(enabled, false, {}, calm = { Text("CALM") }, stock = { Text("STOCK") })
        }
        compose.onNodeWithText("CALM").assertIsDisplayed()
        enabled = false
        compose.onNodeWithText("STOCK").assertIsDisplayed()
        compose.onNodeWithText("CALM").assertDoesNotExist()
    }

    @Test
    fun `failed protection closes the dialog and finishes`() {
        var dismissed = 0
        compose.setContent { ReHost.AuthFailed(show = true, message = "Authorization failed") { dismissed++ } }
        compose.onNodeWithText("Authorization failed").assertIsDisplayed()
        compose.onNodeWithText("OK", ignoreCase = true).performClick()
        assertThat(dismissed).isEqualTo(1)
    }

    @Test
    fun `the URGENT auto-sheet request is shown and consumed once`() {
        var shown = 0
        var consumed = 0
        var request by mutableStateOf(true)
        compose.setContent { ReHost.NotificationAutoShow(request, onShow = { shown++ }, onConsumed = { consumed++; request = false }) }
        compose.waitForIdle()
        assertThat(shown).isEqualTo(1)
        assertThat(consumed).isEqualTo(1)
    }

    // ---------------------------------------------------------------- the screen: never hidden (§7) and step-1 verbs

    private fun screen(fixture: String, callbacks: CalmCallbacks, transform: (app.aaps.kusi.calmhome.model.CalmInput) -> app.aaps.kusi.calmhome.model.CalmInput = { it }) {
        val f = CalmFixtures.all(Locale.ENGLISH).first { it.name == fixture }
        compose.setContent {
            CalmHomeScreen(
                state = CalmStateMapper.map(transform(f.input)),
                curve = f.curve,
                colors = CalmPalette.Dark,
                format = CalmFormat(Locale.ENGLISH) { "14:00" },
                callbacks = callbacks
            )
        }
    }

    @Test
    fun `a pod fault shows the banner, Stopped, Fault and Open pod`() {
        var openPod = 0
        var notes = 0
        screen("05_pod_fault", CalmCallbacks(onOpenPod = { openPod++ }, onOpenNotes = { notes++ }))
        compose.onNodeWithText("Pod fault · insulin stopped").assertIsDisplayed()
        compose.onNodeWithContentDescription("Loop, Stopped").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pod, Fault").assertIsDisplayed()
        compose.onNodeWithText("Change the pod").assertIsDisplayed()
        compose.onNodeWithText("Open pod").performClick()
        assertThat(openPod).isEqualTo(1)
        compose.onNodeWithText("Pod fault · insulin stopped").performClick()
        assertThat(notes).isEqualTo(1)
    }

    @Test
    fun `a running bolus has Stop, acting at once`() {
        var stops = 0
        screen("06c_bolus_running", CalmCallbacks(onStopBolus = { stops++ }))
        compose.onNodeWithText("Delivering 0,45 of 1,00 U").assertIsDisplayed()
        compose.onNodeWithText("Stop").performClick()
        assertThat(stops).isEqualTo(1)
    }

    @Test
    fun `old glucose opens the CGM app`() {
        var cgm = 0
        screen("04_no_glucose_20min", CalmCallbacks(onOpenCgm = { cgm++ }, cgmAppName = "Juggluco"))
        compose.onNodeWithText("No glucose for 20 min").assertIsDisplayed()
        compose.onNodeWithText("NO DATA").assertIsDisplayed()
        compose.onNodeWithText("Open Juggluco").performClick()
        assertThat(cgm).isEqualTo(1)
    }

    @Test
    fun `a user pause says normal basal continues and offers Resume`() {
        var resume = 0
        screen("05b_loop_paused", CalmCallbacks(onResume = { resume++ }))
        compose.onNodeWithContentDescription("Loop, Paused").assertIsDisplayed()
        compose.onNodeWithText("Normal basal continues · no SMB or temp basal").assertIsDisplayed()
        // C24: a verb without "…"
        compose.onNodeWithText("Resume").performClick()
        assertThat(resume).isEqualTo(1)
    }

    @Test
    fun `a stalled loop offers Check loop`() {
        var check = 0
        screen("05c_loop_not_running", CalmCallbacks(onCheckLoop = { check++ }))
        compose.onNodeWithText("Check loop").performClick()
        assertThat(check).isEqualTo(1)
    }

    @Test
    fun `viewing only replaces the button and drops the control verbs, Full AAPS stays`() {
        var full = 0
        screen("05_pod_fault", CalmCallbacks(onFullAaps = { full++ })) { it.copy(viewingOnly = true) }
        compose.onNodeWithText("Viewing only").assertIsDisplayed()
        compose.onNodeWithText("Open pod").assertDoesNotExist()
        compose.onNodeWithText("Pod fault · insulin stopped").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).performClick()
        assertThat(full).isEqualTo(1)
    }

    @Test
    fun `URGENT LOW is a word and a shape, with no forecast legend`() {
        screen("03_urgent_low_night", CalmCallbacks())
        compose.onNodeWithText("URGENT LOW").assertIsDisplayed()
        compose.onNodeWithText("Glucose is very low").assertIsDisplayed()
        compose.onNodeWithText("AAPS: 20 g carbs needed").assertIsDisplayed()
        compose.onNodeWithText("AAPS forecast").assertDoesNotExist()
    }

    @Test
    fun `calm in range - no state word, the forecast (setting on) without a legend on screen, the notes chip only with notes`() {
        screen("01_in_range", CalmCallbacks()) { it.copy(forecastSetting = true) }
        // redesign: in range = no word; the legend lives in More ("What the marks mean"); TalkBack still names the line
        compose.onNodeWithText("In range").assertDoesNotExist()
        compose.onNodeWithText("AAPS forecast").assertDoesNotExist()
        compose.onNodeWithContentDescription("AAPS forecast shown", substring = true).assertExists()
        compose.onNodeWithText("1 note").assertDoesNotExist()
    }

    @Test
    fun `notes chip counts the AAPS notifications`() {
        var opened by mutableIntStateOf(0)
        screen("01_in_range", CalmCallbacks(onOpenNotes = { opened++ })) {
            it.copy(notes = listOf(Note(NotificationId.LOOP_NOT_RUNNING, NotificationLevel.NORMAL, "x", it.now), Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.NORMAL, "y", it.now)))
        }
        compose.onNodeWithText("2 notes").performClick()
        assertThat(opened).isEqualTo(1)
    }

    @Test
    fun `an SMB does not take the context row`() {
        screen("01_in_range", CalmCallbacks()) { it.copy(bolus = RunningBolus(0.3, 0.1, 30, smb = true)) }
        compose.onNodeWithText("Stop").assertDoesNotExist()
    }

    @Test
    fun `C01 - with the default settings there is no forecast line or legend`() {
        screen("01_in_range", CalmCallbacks())
        compose.onNodeWithText("In range").assertDoesNotExist()
        compose.onNodeWithText("AAPS forecast").assertDoesNotExist()
        compose.onNodeWithContentDescription("AAPS forecast shown", substring = true).assertDoesNotExist()
    }
}
