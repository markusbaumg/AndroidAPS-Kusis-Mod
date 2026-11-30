package app.aaps.kusi.calmhome.host

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.AapsNotification
import app.aaps.core.interfaces.notifications.AlarmSound
import app.aaps.core.interfaces.notifications.NotificationAction
import app.aaps.core.interfaces.notifications.NotificationHandle
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.CarbsRecord
import app.aaps.kusi.calmhome.ui.CalmFixtures
import app.aaps.kusi.calmhome.ui.CalmFormat
import app.aaps.kusi.calmhome.ui.CalmHome
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.CalmTags
import app.aaps.kusi.calmhome.ui.ShipFixtures
import app.aaps.kusi.calmhome.ui.onNodeWithText
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
 * The OK on "Carbs needed" on the screen, through the host's path ([RowDismissStore.applied], [RowDismissStore.dismiss]):
 * a tap hides the row and opens nothing; the Undo strip holds the slot for 6 s, and only once it ended without Undo is AAPS's
 * in-app CARBS_REQUIRED notification dismissed, once, through the stock NotificationManager (CHANGE 3); the row comes back
 * when AAPS asks for 5 g more; LOW rows carry their own OK (CHANGE 3), never the carbs OK. Synthetic data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class CarbsOkTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val en = Locale.ENGLISH
    private val sent = mutableListOf<String>()
    private val notes = RecordingNotifications()
    private val store = RowDismissStore()
    private var input by mutableStateOf<CalmInput?>(null)

    /** Records the calls Calm home makes; everything else fails the test */
    private class RecordingNotifications : NotificationManager {

        val dismissed = mutableListOf<NotificationId>()
        override val notifications: StateFlow<List<AapsNotification>> = MutableStateFlow(emptyList())
        override fun cleanUp() = error("not expected")
        override fun post(
            id: NotificationId, text: String, level: NotificationLevel, validMinutes: Int, sound: AlarmSound?, actions: List<NotificationAction>, validityCheck: (() -> Boolean)?
        ): NotificationHandle = error("Calm home never posts")

        override fun post(
            id: NotificationId, text: String, level: NotificationLevel, date: Long, validTo: Long, sound: AlarmSound?, actions: List<NotificationAction>, validityCheck: (() -> Boolean)?
        ): NotificationHandle = error("Calm home never posts")

        override fun post(
            id: NotificationId, textRef: TextRef, level: NotificationLevel, validMinutes: Int, date: Long, validTo: Long, sound: AlarmSound?, actions: List<NotificationAction>,
            validityCheck: (() -> Boolean)?
        ): NotificationHandle = error("Calm home never posts")

        override fun dismiss(id: NotificationId) {
            dismissed += id
        }

        override fun dismiss(handle: NotificationHandle) = error("not expected")
        override fun muteAllAlarms() = error("not expected")
    }

    private fun screen(name: String) = ShipFixtures.screens(en).first { it.name == name }

    /** In range 5,0 falling (↘), fresh, AAPS asks for 7 g (the render frame S19) */
    private fun asking(): CalmInput = screen("01_in_range").input.copy(
        bgMgdl = 5.0 * Constants.MMOLL_TO_MGDL, deltaMgdl = -0.3 * Constants.MMOLL_TO_MGDL, trend = TrendArrow.FORTY_FIVE_DOWN, carbsReq = 7
    )

    private fun home(start: CalmInput, curveOf: String = "01_in_range") {
        input = start
        val s = screen(curveOf)
        compose.setContent {
            // the host's one path: the ack that holds now, then the mapper; OK = the store with the stock manager
            val shown = store.applied(input!!)
            CalmHome(
                state = CalmStateMapper.map(shown), curve = s.curve, colors = CalmPalette.Dark,
                format = CalmFormat(en) { t -> SimpleDateFormat("HH:mm", en).apply { timeZone = CalmFixtures.ZONE }.format(Date(t)) },
                callbacks = CalmFixtures.allCallbacks(sent).copy(
                    onDismissRow = { row -> store.dismiss(row, shown) },
                    onUndoDismiss = { store.undo(it) },
                    onStripEnd = { store.stripEnded(it, notes) },
                    onShowHidden = { store.undo(it) }
                )
            )
        }
        settle()
    }

    /** The OK, then the Undo strip's 6 s: it ends without Undo */
    private fun okAndStripEnds() {
        compose.onNodeWithTag(CalmTags.CARBS_OK).performClick()
        settle()
        compose.mainClock.advanceTimeBy(app.aaps.kusi.calmhome.ui.RowSwipe.STRIP_MS + 100L)
        compose.waitForIdle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
    }

    @Test
    fun `a tap on OK hides the row, dismisses AAPS's CARBS_REQUIRED once and opens nothing`() {
        home(asking())
        compose.onNodeWithText("Carbs needed").assertIsDisplayed()
        compose.onNodeWithText("Carbs eaten").assertIsDisplayed()
        // TalkBack says what the OK does
        compose.onNodeWithTag(CalmTags.CARBS_OK).assertIsDisplayed()
            .assertContentDescriptionEquals("OK, hide Carbs needed. It comes back after 30 minutes, when AAPS asks for 5 g more, when glucose goes low or when carbs are entered.")
        compose.onNodeWithTag(CalmTags.CARBS_OK).performClick()
        settle()
        compose.onNodeWithTag(CalmTags.CONTEXT_ROW).assertDoesNotExist()
        compose.onNodeWithText("Carbs needed").assertDoesNotExist()
        // CHANGE 3: the Undo strip holds the slot; AAPS's note is not touched until it ends without Undo
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertIsDisplayed()
        assertThat(notes.dismissed).isEmpty()
        compose.mainClock.advanceTimeBy(app.aaps.kusi.calmhome.ui.RowSwipe.STRIP_MS + 100L)
        compose.waitForIdle()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
        assertThat(notes.dismissed).containsExactly(NotificationId.CARBS_REQUIRED)
        assertThat(sent).isEmpty()
        assertThat(store.carbs.ack?.grams).isEqualTo(7)
        // the light stays out while AAPS still asks for carbs
        assertThat(CalmLight.out(CalmStateMapper.map(store.shown(input!!)))).isEqualTo(CalmLight.Out.CARBS)
    }

    @Test
    fun `the row comes back when AAPS asks for 5 g more, with its OK, and nothing is dismissed again by itself`() {
        home(asking())
        okAndStripEnds()
        compose.onNodeWithTag(CalmTags.CONTEXT_ROW).assertDoesNotExist()
        input = input!!.copy(carbsReq = 11)
        settle()
        compose.onNodeWithTag(CalmTags.CONTEXT_ROW).assertDoesNotExist()
        input = input!!.copy(carbsReq = 15)
        settle()
        compose.onNodeWithText("AAPS: 15 g carbs needed").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.CARBS_OK).assertIsDisplayed()
        // the ack ended for good: back at 11 g the row stays
        input = input!!.copy(carbsReq = 11)
        settle()
        compose.onNodeWithText("AAPS: 11 g carbs needed").assertIsDisplayed()
        assertThat(store.carbs.ack).isNull()
        assertThat(notes.dismissed).containsExactly(NotificationId.CARBS_REQUIRED)
    }

    @Test
    fun `carbs entered after the OK - the row is back as soon as AAPS asks again`() {
        home(asking())
        compose.onNodeWithTag(CalmTags.CARBS_OK).performClick()
        settle()
        val now = input!!.now
        input = input!!.copy(lastCarbs = CarbsRecord(10.0, now), recordedCarbs = CarbsRecord(10.0, now))
        settle()
        compose.onNodeWithText("Carbs needed").assertIsDisplayed()
        compose.onNodeWithText("10 g recorded", substring = true).assertIsDisplayed()
    }

    @Test
    fun `Carbs eaten still opens the stock carbs dialog`() {
        home(asking())
        compose.onNodeWithText("Carbs eaten").performClick()
        assertThat(sent).containsExactly("carbs")
        assertThat(notes.dismissed).isEmpty()
    }

    @Test
    fun `a LOW row has its own OK (CHANGE 3), never the carbs OK, and keeps Carbs eaten`() {
        home(screen("03b_low_carbs_required").input, curveOf = "03b_low_carbs_required")
        compose.onNodeWithText("Glucose is low").assertIsDisplayed()
        compose.onNodeWithText("Carbs eaten").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.CARBS_OK).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.LOW_OK).assertIsDisplayed()
        assertThat(notes.dismissed).isEmpty()
    }

    @Test
    fun `an URGENT LOW row has no OK at all (owner 30 Nov, it cannot be dismissed), never the carbs OK`() {
        home(screen("03_urgent_low_night").input.copy(carbsReq = 20), curveOf = "03_urgent_low_night")
        compose.onNodeWithText("Carbs eaten").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.CARBS_OK).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.LOW_OK).assertDoesNotExist()
        assertThat(notes.dismissed).isEmpty()
    }

    @Test
    fun `glucose going LOW after the OK ends it - after the low the carbs row is back`() {
        home(asking())
        compose.onNodeWithTag(CalmTags.CARBS_OK).performClick()
        settle()
        input = input!!.copy(bgMgdl = 65.0)
        settle()
        compose.onNodeWithText("Glucose is low").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.CARBS_OK).assertDoesNotExist()
        input = input!!.copy(bgMgdl = 90.0)
        settle()
        compose.onNodeWithText("Carbs needed").assertIsDisplayed()
        assertThat(store.carbs.ack).isNull()
    }

    @Test
    fun `a low while Calm home was away ends the OK - back on the screen the row is there (review M1)`() {
        home(asking())
        compose.onNodeWithTag(CalmTags.CARBS_OK).performClick()
        settle()
        compose.onNodeWithTag(CalmTags.CONTEXT_ROW).assertDoesNotExist()
        // the screen was off: 3,7 for 10 min came and went, the readings keep it; glucose is in range again, AAPS asks 10 g
        val now = input!!.now
        input = input!!.copy(now = now + 20 * 60_000L, bgTimestamp = now + 19 * 60_000L, lastLoopRun = now + 19 * 60_000L, carbsReq = 10, lastLowAt = now + 12 * 60_000L)
        settle()
        compose.onNodeWithText("AAPS: 10 g carbs needed").assertIsDisplayed()
        assertThat(store.carbs.ack).isNull()
    }

    @Test
    fun `while the OK holds the loop's re-posted CARBS_REQUIRED does not bring the notes chip back (review F1)`() {
        val start = asking()
        fun note(at: Long) = app.aaps.kusi.calmhome.model.Note(NotificationId.CARBS_REQUIRED, NotificationLevel.NORMAL, "Carbs required: 7 g", at)
        home(start.copy(notes = listOf(note(start.now - 60_000L))))
        compose.onNodeWithText("1 note").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.CARBS_OK).performClick()
        settle()
        // the loop posts it again on its next run (AAPS's list has it again)
        input = input!!.copy(notes = listOf(note(start.now + 60_000L)))
        settle()
        compose.onNodeWithText("1 note").assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.CONTEXT_ROW).assertDoesNotExist()
    }
}
