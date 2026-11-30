package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.aaps.core.data.model.RM
import app.aaps.kusi.calmhome.host.RowDismissStore
import app.aaps.kusi.calmhome.host.applied
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CarbsRecord
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.ContextRow
import app.aaps.kusi.calmhome.model.RowDismiss
import app.aaps.kusi.calmhome.model.RunningBolus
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
 * Swipe a warning away on the screen (CHANGE 3, DISMISS_SPEC §5, §6, §9; FINAL_SPEC §14.4, §14.6), through the host's
 * one path ([RowDismissStore.applied]): the swipe against the row's verbs and the curve, the direction lock, the
 * threshold and the fling, rows that never move, TalkBack's Hide, the Undo strip (Undo, its time, a higher row), the
 * identity change mid-drag, the facts card's folds, the CHANGE 2 warning with the LOW row hidden, and More → Show.
 * Synthetic data (the ship fixtures), 384 × 776 dp at xhdpi (2 px per dp).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class RowDismissUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sent = mutableListOf<String>()
    private val store = RowDismissStore()
    private var input by mutableStateOf<CalmInput?>(null)
    private var motion by mutableStateOf(CalmMotion())

    private fun screen(name: String, l: Locale = Locale.ENGLISH) = ShipFixtures.screens(l).first { it.name == name }

    private val stripEnds = mutableListOf<RowDismiss.Kind>()

    /** The haptics the screen asked for (a Reject on a row that cannot be dismissed) */
    private val haptics = mutableListOf<HapticFeedbackType>()
    private val hapticRecorder = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            haptics += hapticFeedbackType
        }
    }
    private var curveName by mutableStateOf("01_in_range")
    private var eatShown by mutableStateOf(false)
    private var started = false

    /** Sets the content once (a rule allows one setContent per test); later calls change the input, the curve, the eat reminder */
    private fun home(start: CalmInput, curveOf: String = "01_in_range", l: Locale = Locale.ENGLISH, eat: Boolean = false) {
        input = start
        curveName = curveOf
        eatShown = eat
        if (!started) {
            started = true
            val curves = ShipFixtures.screens(l).associate { it.name to it.curve }
            compose.setContent {
                CompositionLocalProvider(LocalCalmMotion provides motion, LocalHapticFeedback provides hapticRecorder) {
                    val shown = store.applied(input!!)
                    CalmHome(
                        state = CalmStateMapper.map(shown), curve = curves.getValue(curveName), colors = CalmPalette.Dark,
                        format = CalmFormat(l) { t -> SimpleDateFormat("HH:mm", l).apply { timeZone = CalmFixtures.ZONE }.format(Date(t)) },
                        callbacks = CalmFixtures.allCallbacks(sent).copy(
                            onDismissRow = { row -> store.dismiss(row, shown) },
                            onUndoDismiss = { store.undo(it) },
                            onStripEnd = { stripEnds += it },
                            onShowHidden = { store.undo(it) }
                        ),
                        eatReminder = { if (eatShown) Text("Time to eat", modifier = Modifier.testTag("eat")) }
                    )
                }
            }
        }
        settle()
    }

    private val settleMs = InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L

    private fun settle() {
        compose.mainClock.advanceTimeBy(settleMs)
        compose.waitForIdle()
    }

    /** A horizontal drag of [dx] px from the middle of [node] in [steps] moves over [ms] */
    private fun swipe(node: androidx.compose.ui.test.SemanticsNodeInteraction, dx: Float, ms: Long = 400L, steps: Int = 10, dy: Float = 0f) {
        node.performTouchInput {
            down(center)
            repeat(steps) { moveBy(Offset(dx / steps, dy / steps), delayMillis = ms / steps) }
            up()
        }
        settle()
    }

    private fun row() = compose.onNodeWithTag(CalmTags.CONTEXT_ROW)

    /** The row's drag offset, px (0 at rest): the moving row's left against the swipe box that stays put */
    private fun offset(): Float {
        val box = compose.onAllNodesWithTag(CalmTags.ROW_SWIPE, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return 0f
        val row = compose.onAllNodesWithTag(CalmTags.CONTEXT_ROW, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return 0f
        return row.boundsInRoot.left - box.boundsInRoot.left
    }

    /** The nodes that carry TalkBack's "Hide" */
    private fun hideNodes(): List<SemanticsNode> = compose.onAllNodes(SemanticsMatcher("has Hide") { n ->
        n.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == "Hide" } == true
    }, useUnmergedTree = true).fetchSemanticsNodes()

    private fun hide() {
        val node = hideNodes().first()
        compose.runOnUiThread { node.config[SemanticsActions.CustomActions].first { it.label == "Hide" }.action() }
        settle()
    }

    private val asking get() = screen("01_in_range").input.copy(carbsReq = 7)

    // ---------------------------------------------------------------- the swipe

    @Test
    fun `a swipe past 40 percent hides the row, the Undo strip holds the slot, Undo brings it back`() {
        home(asking)
        swipe(row(), 360f)
        row().assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertIsDisplayed()
        compose.onNodeWithText("Carbs needed hidden · back by 15:02").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.UNDO).performClick()
        settle()
        row().assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
        assertThat(store.carbs.ack).isNull()
        assertThat(sent).isEmpty()
        // the other way round works as well
        swipe(row(), -360f)
        row().assertDoesNotExist()
        assertThat(store.carbs.ack?.grams).isEqualTo(7)
    }

    @Test
    fun `under 40 percent the row springs back, nothing is recorded`() {
        home(asking)
        swipe(row(), 200f, ms = 800L)
        row().assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
        assertThat(offset()).isEqualTo(0f)
        assertThat(store.carbs.ack).isNull()
    }

    @Test
    fun `a fling of 1000 dp per s after 56 dp commits - a fast flick under 56 dp does not`() {
        home(asking)
        swipe(row(), 90f, ms = 40L, steps = 3)
        row().assertIsDisplayed()
        assertThat(store.carbs.ack).isNull()
        swipe(row(), 150f, ms = 50L, steps = 5)
        row().assertDoesNotExist()
        assertThat(store.carbs.ack).isNotNull()
    }

    @Test
    fun `a vertical drag never moves the row, nothing is recorded`() {
        home(asking)
        row().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(12f, 30f), delayMillis = 40L) }
        }
        compose.waitForIdle()
        assertThat(offset()).isEqualTo(0f)
        row().performTouchInput { up() }
        settle()
        row().assertIsDisplayed()
        assertThat(store.carbs.ack).isNull()
    }

    @Test
    fun `a swipe started on Carbs eaten never opens the dialog, a tap on it never dismisses`() {
        home(asking)
        compose.onNodeWithText("Carbs eaten").performClick()
        settle()
        assertThat(sent).containsExactly("carbs")
        row().assertIsDisplayed()
        sent.clear()
        swipe(compose.onNodeWithText("Carbs eaten"), -360f)
        assertThat(sent).isEmpty()
        row().assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertIsDisplayed()
    }

    @Test
    fun `a pod fault, a running bolus and the loop not running never move, have no Hide and no OK - one Reject per gesture`() {
        listOf("05_pod_fault", "06c_bolus_running", "05c_loop_not_running").forEach { name ->
            home(screen(name).input, curveOf = name)
            row().assertIsDisplayed()
            assertThat(hideNodes()).isEmpty()
            haptics.clear()
            row().performTouchInput {
                down(center)
                repeat(10) { moveBy(Offset(-40f, 0f), delayMillis = 30L) }
            }
            compose.waitForIdle()
            assertThat(offset()).isEqualTo(0f)
            compose.onAllNodesWithTag(CalmTags.ROW_REVEAL, useUnmergedTree = true).fetchSemanticsNodes().let { assertThat(it).isEmpty() }
            row().performTouchInput { up() }
            settle()
            row().assertIsDisplayed()
            compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
            compose.onNodeWithTag(CalmTags.LOW_OK).assertDoesNotExist()
            assertThat(store.dismissals).isEmpty()
            assertThat(haptics).containsExactly(HapticFeedbackType.Reject)
        }
        // a swipe never stopped the bolus either
        assertThat(sent.filter { it == "stop" }).isEmpty()
    }

    @Test
    fun `a swipe on the curve never touches the row, a swipe on the row never reaches the curve`() {
        home(asking)
        swipe(compose.onNodeWithTag(CurveTags.PLOT, useUnmergedTree = true), 360f)
        row().assertIsDisplayed()
        assertThat(store.carbs.ack).isNull()
        swipe(row(), 360f)
        row().assertDoesNotExist()
        assertThat(store.carbs.ack).isNotNull()
    }

    @Test
    fun `a swipe that starts on a pill neither opens a card nor dismisses the row`() {
        home(asking)
        swipe(compose.onNodeWithTag(CalmTags.FACTS_IOB), 360f)
        compose.onNodeWithTag(CalmTags.FACTS_CARD_IOB).assertDoesNotExist()
        row().assertIsDisplayed()
        assertThat(store.carbs.ack).isNull()
    }

    @Test
    fun `an identity change mid-drag cancels it - LOW turns URGENT LOW under the finger, nothing is recorded`() {
        val low = screen("03b_low_carbs_required").input
        home(low, curveOf = "03b_low_carbs_required")
        row().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(36f, 0f), delayMillis = 30L) }
        }
        compose.waitForIdle()
        assertThat(offset()).isGreaterThan(200f)
        // the reading drops to 2,9 while the finger is down: URGENT LOW, another row
        input = low.copy(bgMgdl = 52.0)
        compose.waitForIdle()
        row().performTouchInput { up() }
        settle()
        assertThat(store.dismissals).isEmpty()
        compose.onNodeWithText("Glucose is very low").assertIsDisplayed()
        assertThat(offset()).isEqualTo(0f)
    }

    // ---------------------------------------------------------------- OK, Hide, the rows

    @Test
    fun `LOW shows OK left of Carbs eaten - its label says when the row comes back`() {
        home(screen("03b_low_carbs_required").input, curveOf = "03b_low_carbs_required")
        val ok = compose.onNodeWithTag(CalmTags.LOW_OK).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val eaten = compose.onNodeWithText("Carbs eaten").fetchSemanticsNode().boundsInRoot
        assertThat(ok.right).isAtMost(eaten.left)
        assertThat(ok.center.y).isWithin(2f).of(eaten.center.y)
        compose.onNodeWithTag(CalmTags.LOW_OK).assertContentDescriptionEquals(
            "OK, hide Low. It comes back after 15 minutes, or sooner when glucose falls 0.5 mmol/L further, is very low or AAPS asks for 5 g more."
        )
        compose.onNodeWithTag(CalmTags.LOW_OK).performClick()
        settle()
        row().assertDoesNotExist()
        compose.onNodeWithText("Low hidden · back by", substring = true).assertIsDisplayed()
        assertThat(store.dismissals.keys).containsExactly(RowDismiss.Kind.LOW)
        assertThat(sent).isEmpty()
    }

    @Test
    fun `owner 30 Nov - URGENT LOW never moves, has no OK and no Hide, a swipe gives one Reject - Carbs eaten stays`() {
        home(screen("03_urgent_low_night").input.copy(carbsReq = 20), curveOf = "03_urgent_low_night")
        compose.onNodeWithText("Glucose is very low").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.LOW_OK).assertDoesNotExist()
        assertThat(hideNodes()).isEmpty()
        // a slow drag: the row stays put, no reveal, one Reject
        haptics.clear()
        row().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-40f, 0f), delayMillis = 30L) }
        }
        compose.waitForIdle()
        assertThat(offset()).isEqualTo(0f)
        assertThat(compose.onAllNodesWithTag(CalmTags.ROW_REVEAL, useUnmergedTree = true).fetchSemanticsNodes()).isEmpty()
        row().performTouchInput { up() }
        settle()
        assertThat(haptics).containsExactly(HapticFeedbackType.Reject)
        // a full swipe each way: nothing is recorded, the row stays, no strip, one Reject each
        swipe(row(), 360f)
        swipe(row(), -360f)
        row().assertIsDisplayed()
        compose.onNodeWithText("Glucose is very low").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
        assertThat(store.dismissals).isEmpty()
        assertThat(haptics).containsExactly(HapticFeedbackType.Reject, HapticFeedbackType.Reject, HapticFeedbackType.Reject)
        // the stock dialog is still one tap away
        sent.clear()
        compose.onNodeWithText("Carbs eaten").performClick()
        settle()
        assertThat(sent).containsExactly("carbs")
    }

    @Test
    fun `owner 30 Nov - a LOW dismissal never hides a later URGENT LOW - during the strip and after it, also with carbs entered`() {
        val low = screen("03b_low_carbs_required").input
        val min = 60_000L
        home(low, curveOf = "03b_low_carbs_required")
        // during the strip: URGENT LOW ends the strip at once and its row shows
        compose.onNodeWithTag(CalmTags.LOW_OK).performClick()
        settle()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertIsDisplayed()
        input = low.copy(now = low.now + min, bgMgdl = 52.0, bgTimestamp = low.now + min)
        settle()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
        compose.onNodeWithText("Glucose is very low").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.LOW_OK).assertDoesNotExist()
        assertThat(store.dismissals).isEmpty()
        // after the strip, with carbs entered: the LOW stays hidden (the person is treating it) until URGENT LOW
        // (20 min later, the loop ran then: a loop run 20 min old would give the slot to "Loop not running")
        val t = low.now + 20 * min
        val lowAgain = low.copy(now = t, bgMgdl = 64.0, bgTimestamp = t, lastLoopRun = t)
        input = lowAgain
        settle()
        compose.onNodeWithTag(CalmTags.LOW_OK).performClick()
        settle()
        compose.mainClock.advanceTimeBy(RowSwipe.STRIP_MS)
        compose.waitForIdle()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
        row().assertDoesNotExist()
        input = lowAgain.copy(now = t + min, lastCarbs = CarbsRecord(15.0, t + min), carbsEntries = setOf(t + min))
        settle()
        row().assertDoesNotExist()
        assertThat(store.dismissals.keys).containsExactly(RowDismiss.Kind.LOW)
        input = lowAgain.copy(now = t + 4 * min, bgMgdl = 52.0, bgTimestamp = t + 4 * min, lastCarbs = CarbsRecord(15.0, t + min), carbsEntries = setOf(t + min))
        settle()
        compose.onNodeWithText("Glucose is very low").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.LOW_OK).assertDoesNotExist()
        assertThat(store.dismissals).isEmpty()
    }

    @Test
    @Config(qualifiers = "de-w384dp-h776dp-xhdpi")
    fun `LOW in German - OK, its label, the strip`() {
        val de = Locale.GERMAN
        home(screen("03b_low_carbs_required", de).input, curveOf = "03b_low_carbs_required", l = de)
        compose.onNodeWithTag(CalmTags.LOW_OK).assertContentDescriptionEquals(
            "OK, Tief ausblenden. Kommt nach 15 Minuten wieder, früher wenn die Glukose um 0,5 mmol/L weiter fällt, sehr tief ist oder AAPS 5 g mehr verlangt."
        )
        compose.onNodeWithTag(CalmTags.LOW_OK).performClick()
        settle()
        compose.onNodeWithText("spätestens 14:47 zurück", substring = true).assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.UNDO_TEXT).assertContentDescriptionEquals("Tief ausgeblendet. Spätestens um 14:47 wieder da.")
        compose.onNodeWithText("Rückgängig").assertIsDisplayed()
    }

    @Test
    fun `no glucose, BG quality, the mode rows, the eat reminder and In range have no OK - TalkBack's Hide hides them`() {
        val base = screen("01_in_range").input
        val cases = listOf(
            "04_no_glucose_20min" to screen("04_no_glucose_20min").input,
            "01q_bg_flat" to screen("01q_bg_flat").input,
            "01r_bg_doubled" to screen("01r_bg_doubled").input,
            "05b_loop_paused" to screen("05b_loop_paused").input,
            "disconnected" to base.copy(mode = RM.Mode.DISCONNECTED_PUMP, modeEndsAt = base.now + 30 * 60_000L),
            "01h_in_range_24h" to screen("01h_in_range_24h").input,
            "eat" to base.copy(eatReminder = true, eatReminderStartedAt = base.now - 60_000L, eatReminderEndsAt = base.now + 10 * 60_000L)
        )
        cases.forEach { (name, i) ->
            store.dismissals.keys.forEach { store.undo(it) }
            home(i, eat = name == "eat")
            compose.onNodeWithTag(CalmTags.LOW_OK).assertDoesNotExist()
            compose.onNodeWithTag(CalmTags.CARBS_OK).assertDoesNotExist()
            assertThat(hideNodes()).isNotEmpty()
            hide()
            compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertIsDisplayed()
            compose.onNodeWithTag(CalmTags.UNDO).assertIsDisplayed()
            assertThat(store.dismissals).isNotEmpty()
        }
        // Disconnected: a 15 min snooze
        assertThat(RowDismiss.SNOOZE_MS).isEqualTo(15 * 60_000L)
    }

    // ---------------------------------------------------------------- the strip

    /** TalkBack's Hide, then only the frames it takes: the strip's clock starts with its first frame (advanceTimeBy jumps) */
    private fun hideNow() {
        val node = hideNodes().first()
        compose.runOnUiThread { node.config[SemanticsActions.CustomActions].first { it.label == "Hide" }.action() }
        compose.waitForIdle()
    }

    @Test
    fun `the strip ends after 6 s`() {
        home(screen("01h_in_range_24h").input)
        hideNow()
        compose.mainClock.advanceTimeBy(RowSwipe.STRIP_MS - 500L)
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertIsDisplayed()
        compose.mainClock.advanceTimeBy(1_000L)
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
        assertThat(stripEnds).containsExactly(RowDismiss.Kind.IN_RANGE)
        assertThat(store.dismissals.keys).containsExactly(RowDismiss.Kind.IN_RANGE)
        row().assertDoesNotExist()
    }

    @Test
    fun `the strip ends after the phone's recommended time (Time to take action, 20 s)`() {
        motion = CalmMotion(recommendedMs = { 20_000L })
        home(screen("01h_in_range_24h").input)
        hideNow()
        compose.mainClock.advanceTimeBy(19_500L)
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertIsDisplayed()
        compose.mainClock.advanceTimeBy(1_000L)
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
    }

    @Test
    fun `a higher row replaces the strip at once - the dismissal stays`() {
        val start = screen("01h_in_range_24h").input
        home(start)
        hide()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertIsDisplayed()
        input = start.copy(bolus = RunningBolus(total = 1.0, delivered = 0.2, percent = 20, smb = false))
        settle()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.STOP).assertIsDisplayed()
        assertThat(store.dismissals.keys).containsExactly(RowDismiss.Kind.IN_RANGE)
        // the bolus ends: In range stays hidden
        input = start
        settle()
        row().assertDoesNotExist()
    }

    @Test
    fun `the dismissed row returns during the strip - the strip ends and the row shows`() {
        val low = screen("03b_low_carbs_required").input
        home(low, curveOf = "03b_low_carbs_required")
        compose.onNodeWithTag(CalmTags.LOW_OK).performClick()
        settle()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertIsDisplayed()
        // 9 mg/dL lower: back
        input = low.copy(bgMgdl = low.bgMgdl!! - 10.0, bgTimestamp = low.now + 60_000L, now = low.now + 60_000L)
        settle()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
        row().assertIsDisplayed()
    }

    // ---------------------------------------------------------------- with the facts card

    @Test
    fun `a pointer down on the row folds an open card - a dismissal and the strip's end each fold it`() {
        home(asking)
        compose.onNodeWithTag(CalmTags.FACTS_IOB).performClick()
        settle()
        compose.onNodeWithTag(CalmTags.FACTS_CARD_IOB).assertExists()
        row().performTouchInput { down(Offset(width * 0.3f, height * 0.3f)); up() }
        settle()
        compose.onNodeWithTag(CalmTags.FACTS_CARD_IOB).assertDoesNotExist()
        // a dismissal (TalkBack's Hide, no pointer) folds it
        compose.onNodeWithTag(CalmTags.FACTS_IOB).performClick()
        settle()
        compose.onNodeWithTag(CalmTags.FACTS_CARD_IOB).assertExists()
        hide()
        compose.onNodeWithTag(CalmTags.FACTS_CARD_IOB).assertDoesNotExist()
        // the strip's end folds it
        compose.onNodeWithTag(CalmTags.FACTS_IOB).performClick()
        settle()
        compose.onNodeWithTag(CalmTags.FACTS_CARD_IOB).assertExists()
        compose.mainClock.advanceTimeBy(RowSwipe.STRIP_MS)
        compose.waitForIdle()
        compose.onNodeWithTag(CalmTags.UNDO_STRIP).assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.FACTS_CARD_IOB).assertDoesNotExist()
    }

    // ---------------------------------------------------------------- CHANGE 2, More

    @Test
    fun `the Insulin menu's low warning shows with the LOW row hidden`() {
        home(screen("03b_low_carbs_required").input, curveOf = "03b_low_carbs_required")
        compose.onNodeWithTag(CalmTags.LOW_OK).performClick()
        settle()
        row().assertDoesNotExist()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        settle()
        compose.onNodeWithTag(SheetTags.INSULIN_LOW_WARNING, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `More lists what is hidden on home, Show brings the row back`() {
        home(screen("03b_low_carbs_required").input, curveOf = "03b_low_carbs_required")
        compose.onNodeWithTag(CalmTags.LOW_OK).performClick()
        settle()
        compose.mainClock.advanceTimeBy(RowSwipe.STRIP_MS)
        compose.waitForIdle()
        compose.onNodeWithTag(CalmTags.MORE).performClick()
        settle()
        compose.onNodeWithTag(CalmTags.HIDDEN_ON_HOME, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Hidden on home: Low · back by", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithTag(CalmTags.hiddenShow(RowDismiss.Kind.LOW), useUnmergedTree = true).performClick()
        settle()
        assertThat(store.dismissals).isEmpty()
        assertThat(CalmStateMapper.map(store.shown(input!!)).context).isInstanceOf(ContextRow.Low::class.java)
    }
}
