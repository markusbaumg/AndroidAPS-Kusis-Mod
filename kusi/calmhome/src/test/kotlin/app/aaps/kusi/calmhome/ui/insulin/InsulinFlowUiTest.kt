package app.aaps.kusi.calmhome.ui.insulin

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.insulin.HoldGesture
import app.aaps.kusi.calmhome.nav.CalmActions
import app.aaps.kusi.calmhome.ui.AppTextTheme
import app.aaps.kusi.calmhome.ui.CalmCallbacks
import app.aaps.kusi.calmhome.ui.CalmColors
import app.aaps.kusi.calmhome.ui.CalmFixtures
import app.aaps.kusi.calmhome.ui.CalmFormat
import app.aaps.kusi.calmhome.ui.CalmHome
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.CalmTags
import app.aaps.kusi.calmhome.ui.ClipAudit
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.TimeZone

/**
 * The insulin flow in Calm home (FINAL_SPEC S1–S9, owner decisions Q1–Q4) against a synthetic AAPS ([FakeInsulinFlowBackend],
 * profile "Generic ABC"): the Insulin button opens the sheet through the protection gate, a long press still opens the stock
 * calculator; quick amount → confirm → hold commits the shown id once; a tap does nothing; Cancel, Back, the scrim, a live
 * lock and viewing-only each discard the shown id; the pen dose above max bolus needs a second hold; the units are AAPS's
 * own word ("IE" under German, "U" under English); German at font 1,3 cuts no text at 384 dp in the light, dark and night
 * palettes. With `-Pkusi.calmhome.renderDir=<dir>` each screen is also written as a PNG (the docs' renders).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class InsulinFlowUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it, "insulin_flow").apply { mkdirs() } }
    private val fixture = CalmFixtures.all(Locale.ENGLISH).first { it.name == "01_in_range" }
    private val backend = FakeInsulinFlowBackend(fixture.input.now)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sent = mutableListOf<String>()
    private var input by mutableStateOf<CalmInput>(fixture.input)
    private var palette by mutableStateOf<CalmColors>(CalmPalette.Dark)

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    @After
    fun stop() {
        scope.cancel()
    }

    private fun hooks(gate: (open: () -> Unit) -> Unit = { sent += "gate"; it() }, aaps: InsulinFlowBackend = backend) = InsulinFlowHooks(
        backend = aaps, scope = scope, gate = gate, penGate = { sent += "pen_gate"; it() }, ttAllowed = true,
        monoMs = { compose.mainClock.currentTime }
    )

    private fun callbacks(hooks: InsulinFlowHooks? = hooks()) = CalmCallbacks(
        onFullAaps = { sent += "full" },
        onStopBolus = { sent += "stop" },
        onCalculator = { sent += "calculator" },
        onAnyAmount = { sent += "any" },
        onCarbs = { sent += "carbs" },
        onTtManagement = { sent += "tt" },
        insulinOpens = CalmActions.InsulinOpens.SHEET,
        insulinFlow = hooks
    )

    private fun home(cb: CalmCallbacks = callbacks(), locale: Locale = Locale.ENGLISH, fontScale: Float = 1f) {
        compose.setContent {
            val d = LocalDensity.current
            AppTextTheme {
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                    CalmHome(
                        state = CalmStateMapper.map(input),
                        curve = fixture.curve,
                        colors = palette,
                        format = CalmFormat(locale) { "14:32" },
                        callbacks = cb
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /** The slide and the sheet's own touch lockout */
    private fun settle() {
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
    }

    private fun openFlow() {
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        settle()
        compose.onNodeWithTag(FlowTags.SHEET).assertIsDisplayed()
    }

    private fun exists(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** For a failure message: the flow's tags on screen and their words */
    private fun debug(): String {
        fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
        return compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().all()
            .mapNotNull { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.takeIf { it.startsWith("calm_ins") } }
            .distinct().joinToString("\n") { "$it: ${text(it).take(160)}" } +
            "\nprepared=${backend.prepared} discarded=${backend.discardedBatch} committed=${backend.committedBatch} clock=${compose.mainClock.currentTime}"
    }

    /** Every text and description under the nodes with [tag], in order */
    private fun text(tag: String): String {
        fun SemanticsNode.words(): List<String> =
            (config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()) +
                (config.getOrNull(SemanticsProperties.ContentDescription) ?: emptyList()) +
                children.flatMap { it.words() }
        return compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().flatMap { it.words() }.joinToString(" | ")
    }

    private fun save(name: String) {
        val dir = renderDir ?: return
        compose.waitForIdle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The clock: the lockout's and the hold's timers only move when the test advances it (or an event's time does) */
    private fun advance(ms: Long) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun quickToConfirm(nominal: Double = 0.5): Long {
        compose.onNodeWithTag(FlowTags.QUICK_PREFIX + nominal).performClick()
        compose.waitForIdle()
        assertThat(exists(FlowTags.CONFIRM_LINES)).isTrue()
        return backend.nextId - 1
    }

    /**
     * One finger on the hold button for [ms] of the test clock. The press reaches the gesture state first (idle); the
     * fill's animation then runs the clock, the timers with it.
     */
    private fun hold(ms: Long = HoldGesture.HOLD_MS + 100L) {
        compose.onNodeWithTag(FlowTags.HOLD).performTouchInput { down(center) }
        compose.waitForIdle()
        advance(ms)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    /** A press shorter than a hold: down and up within one gesture [ms] apart */
    private fun press(ms: Long) {
        compose.onNodeWithTag(FlowTags.HOLD).performTouchInput {
            down(center)
            advanceEventTime(ms)
            up()
        }
        compose.waitForIdle()
    }

    // ---------------------------------------------------------------- open, routing

    @Test
    fun `Insulin opens the sheet through the protection gate, a long press still opens the stock calculator`() {
        home()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performTouchInput { longClick() }
        compose.waitForIdle()
        assertThat(sent).containsExactly("calculator")
        assertThat(exists(FlowTags.SHEET)).isFalse()
        sent.clear()
        openFlow()
        assertThat(sent).containsExactly("gate")
        // a fresh calculator at 0 g, nothing pre-filled, nothing prepared
        assertThat(backend.wizards.single().state.value.carbs).isEqualTo(0)
        assertThat(backend.prepared).isEmpty()
        save("s1_entry_en_dark")
    }

    @Test
    fun `a refused protection opens nothing`() {
        home(callbacks(hooks(gate = { sent += "refused" })))
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        settle()
        assertThat(sent).containsExactly("refused")
        assertThat(exists(FlowTags.SHEET)).isFalse()
        assertThat(backend.wizards).isEmpty()
    }

    @Test
    fun `S1 - two quick amounts, own amount, pen dose and carbs only`() {
        home()
        openFlow()
        listOf(FlowTags.QUICK_PREFIX + 0.5, FlowTags.QUICK_PREFIX + 1.0, FlowTags.OWN, FlowTags.PEN, FlowTags.CARBS_ONLY, FlowTags.PRIMARY, FlowTags.CANCEL)
            .forEach { assertWithMessage(it).that(exists(it)).isTrue() }
        // Calm home's decimal comma (design decision #9), AAPS's unit word, never broken between them
        assertThat(text(FlowTags.QUICK_PREFIX + 0.5)).contains("0,5\u00A0U")
        assertThat(text(FlowTags.QUICK_PREFIX + 1.0)).contains("1,0\u00A0U")
    }

    @Test
    fun `typed carbs turn the quick amounts off, with words in the pills' place - the row keeps its height`() {
        home()
        openFlow()
        val rowBefore = bounds(FlowTags.QUICK_ROW)
        compose.onNodeWithTag(FlowTags.KEY_PREFIX + "4").performClick()
        compose.onNodeWithTag(FlowTags.KEY_PREFIX + "5").performClick()
        compose.waitForIdle()
        assertThat(backend.wizards.single().state.value.carbs).isEqualTo(45)
        // build panel §15: the reason sits where the pills were (no line under the row), nothing to tap there; the cell
        // shows it short, TalkBack reads the whole sentence
        val off = compose.onNodeWithTag(FlowTags.QUICK_OFF).fetchSemanticsNode().config
        assertWithMessage(debug()).that(off.getOrNull(SemanticsProperties.ContentDescription)).containsExactly("Quick amounts off: carbs are typed, Review counts them")
        assertThat(text(FlowTags.QUICK_OFF)).contains("Quick amounts off | carbs typed")
        assertThat(exists(FlowTags.QUICK_PREFIX + 0.5)).isFalse()
        assertThat(exists(FlowTags.QUICK_PREFIX + 1.0)).isFalse()
        assertThat(compose.onNodeWithTag(FlowTags.QUICK_OFF).fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick)).isNull()
        assertThat(bounds(FlowTags.QUICK_ROW).height).isWithin(0.5f).of(rowBefore.height)
        assertThat(backend.prepared).isEmpty()
        save("s1_carbs_typed_en_dark")
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun `in a low the quick row comes before the keypad, and neither a new reading nor typing carbs moves it`() {
        // not in a low: under the keypad, as drawn
        home()
        openFlow()
        assertThat(bounds(FlowTags.QUICK_ROW).top).isAtLeast(bounds(FlowTags.KEY_PREFIX + "0").bottom)
        // a low that comes while the sheet is open: the red line appears, the quick row keeps its place under the keypad
        // (fixed when the sheet opened, dosing review R9-3: a reading crossing the LOW line never swaps the row and the keys)
        low()
        assertWithMessage(debug()).that(exists(FlowTags.LOW_WARNING)).isTrue()
        assertThat(bounds(FlowTags.QUICK_ROW).top).isAtLeast(bounds(FlowTags.KEY_PREFIX + "0").bottom)
        // the sheet opened in a low: before the keypad, the pills offered (only falling fast turns them off), the warning first
        compose.onNodeWithTag(FlowTags.CANCEL).performClick()
        settle()
        openFlow()
        assertWithMessage(debug()).that(exists(FlowTags.LOW_WARNING)).isTrue()
        val row = bounds(FlowTags.QUICK_ROW)
        assertThat(row.top).isAtLeast(bounds(FlowTags.LOW_WARNING).bottom)
        assertThat(row.bottom).isAtMost(bounds(FlowTags.KEY_PREFIX + "1").top)
        assertThat(exists(FlowTags.QUICK_PREFIX + 0.5)).isTrue()
        // the pills go off with the first digit: the row keeps its height, so no key moves under the finger
        val key5 = bounds(FlowTags.KEY_PREFIX + "5")
        compose.onNodeWithTag(FlowTags.KEY_PREFIX + "4").performClick()
        compose.waitForIdle()
        assertThat(exists(FlowTags.QUICK_OFF)).isTrue()
        assertThat(bounds(FlowTags.QUICK_ROW).height).isWithin(0.5f).of(row.height)
        assertThat(bounds(FlowTags.KEY_PREFIX + "5").top).isWithin(0.5f).of(key5.top)
        compose.onNodeWithTag(FlowTags.KEY_PREFIX + "5").performClick()
        compose.waitForIdle()
        assertThat(backend.wizards.last().state.value.carbs).isEqualTo(45)
        save("s1_low_row_first_en_dark")
        // back above the LOW line while the sheet is open: the red line goes, the row stays before the keypad (R9-3)
        input = input.copy(bgMgdl = 110.0)
        compose.waitForIdle()
        assertWithMessage(debug()).that(exists(FlowTags.LOW_WARNING)).isFalse()
        assertThat(bounds(FlowTags.QUICK_ROW).bottom).isAtMost(bounds(FlowTags.KEY_PREFIX + "1").top)
    }

    @Test
    fun `the quick confirm says so, neutral, when the calculator answers 0 U - never when it answers more`() {
        // 7,4: the calculator answers 0,76 U, no line
        home()
        openFlow()
        quickToConfirm(0.5)
        assertThat(exists(FlowTags.QUICK_CALC_ZERO)).isFalse()
        compose.onNodeWithTag(FlowTags.CANCEL).performClick()
        compose.waitForIdle()
        // in a low it answers 0 U: the line, next to the red one; the amount is the pill's
        low()
        compose.onNodeWithTag(FlowTags.QUICK_PREFIX + 0.5).performClick()
        compose.waitForIdle()
        assertWithMessage(debug()).that(text(FlowTags.QUICK_CALC_ZERO)).isEqualTo("The calculator says no insulin now.")
        assertThat(exists(FlowTags.LOW_WARNING)).isTrue()
        assertThat((backend.prepared.last().single() as BatchAction.Bolus).insulin).isEqualTo(0.5)
    }

    @Test
    fun `Carbs only opens the stock carbs dialog and closes the sheet`() {
        home()
        openFlow()
        compose.onNodeWithTag(FlowTags.CARBS_ONLY).performClick()
        compose.waitForIdle()
        assertThat(sent).contains("carbs")
        assertThat(exists(FlowTags.SHEET)).isFalse()
    }

    // ---------------------------------------------------------------- confirm and hold (Q4)

    @Test
    fun `quick amount - confirm, a tap does nothing, a hold of 1 s after the lockout commits the shown id once`() {
        home()
        openFlow()
        val id = quickToConfirm(0.5)
        val bolus = backend.prepared.single().single() as BatchAction.Bolus
        assertThat(bolus.insulin).isEqualTo(0.5)
        assertThat(bolus.recordOnly).isFalse()
        save("s6_confirm_quick_en_dark")
        // during the lockout a press counts nothing, even held past its end
        hold(HoldGesture.LOCKOUT_MS + HoldGesture.HOLD_MS + 200L)
        assertThat(backend.committedBatch).isEmpty()
        advance(HoldGesture.LOCKOUT_MS)
        // a tap does nothing
        compose.onNodeWithTag(FlowTags.HOLD).performTouchInput { click() }
        advance(HoldGesture.HOLD_MS + 200L)
        assertThat(backend.committedBatch).isEmpty()
        // released early: nothing
        press(HoldGesture.HOLD_MS / 2)
        assertThat(backend.committedBatch).isEmpty()
        // the hold
        hold()
        assertWithMessage(debug()).that(backend.committedBatch).containsExactly(id)
        assertThat(backend.discardedBatch).isEmpty()
        assertThat(exists(FlowTags.SENT)).isTrue()
        save("s8_sent_en_dark")
        // nothing re-arms; the Sent sheet closes itself, and closing discards nothing
        advance(OUTCOME_CLOSE_MS + 500L)
        assertThat(exists(FlowTags.SHEET)).isFalse()
        assertThat(backend.committedBatch).containsExactly(id)
        assertThat(backend.discardedBatch).isEmpty()
    }

    @Test
    fun `TalkBack - one custom action after the lockout, no click action`() {
        home()
        openFlow()
        val id = quickToConfirm(1.0)
        val node = compose.onNodeWithTag(FlowTags.HOLD, useUnmergedTree = true).fetchSemanticsNode()
        assertThat(node.config.getOrNull(SemanticsActions.OnClick)).isNull()
        assertThat(node.config.getOrNull(SemanticsActions.CustomActions).orEmpty()).isEmpty()
        advance(HoldGesture.LOCKOUT_MS + 100L)
        val actions = compose.onNodeWithTag(FlowTags.HOLD, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()
        assertThat(actions).hasSize(1)
        compose.runOnUiThread { actions.single().action() }
        advance(32)
        assertWithMessage(debug()).that(backend.committedBatch).containsExactly(id)
    }

    // ---------------------------------------------------------------- every exit discards

    @Test
    fun `Cancel on the confirm discards and goes back to S1`() {
        home()
        openFlow()
        val id = quickToConfirm()
        compose.onNodeWithTag(FlowTags.CANCEL).performClick()
        compose.waitForIdle()
        assertThat(backend.discardedBatch).containsExactly(id)
        assertThat(exists(FlowTags.QUICK_PREFIX + 0.5)).isTrue()
        assertThat(backend.committedBatch).isEmpty()
    }

    @Test
    fun `Back on the confirm discards, Back on S1 closes`() {
        home()
        openFlow()
        val id = quickToConfirm()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertThat(backend.discardedBatch).containsExactly(id)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertThat(exists(FlowTags.SHEET)).isFalse()
        assertThat(backend.wizards.single().closed).isTrue()
        assertThat(backend.discardedBatch).containsExactly(id)
    }

    @Test
    fun `a tap on the dimmed home discards`() {
        home()
        openFlow()
        val id = quickToConfirm()
        // above the sheet: the dimmed home
        compose.onNodeWithTag(FlowTags.SCRIM, useUnmergedTree = true).performTouchInput { click(Offset(centerX, 12f)) }
        compose.waitForIdle()
        assertWithMessage(debug()).that(backend.discardedBatch).containsExactly(id)
        assertThat(backend.committedBatch).isEmpty()
    }

    @Test
    fun `viewing only closes the sheet and discards`() {
        home()
        openFlow()
        val id = quickToConfirm()
        input = input.copy(viewingOnly = true)
        compose.waitForIdle()
        assertThat(exists(FlowTags.SHEET)).isFalse()
        assertThat(backend.discardedBatch).containsExactly(id)
    }

    // ---------------------------------------------------------------- a low warns, it never locks (owner, 30 Nov 2026)

    /**
     * Calm home and the master's fresh data both low. [calculator]: the open calculator follows the new reading as the
     * stock view model does (`followNewReading`: the stock `withNewReading`, unless the glucose was edited), and a
     * calculator opened later starts with it (build panel M1: no picture of a calculator that ignores the low)
     */
    private fun low(mgdl: Double = 60.0, calculator: Boolean = true) {
        input = input.copy(bgMgdl = mgdl)
        if (calculator) {
            val mmol = mgdl / app.aaps.core.data.configuration.Constants.MMOLL_TO_MGDL
            backend.initial = backend.initial.copy(bg = mmol)
            backend.wizards.forEach { it.newReading(mmol) }
        }
        backend.snapshot = InsulinFlowBackend.HoldSnapshot(
            app.aaps.kusi.widget.WidgetLogic.BolusInput(
                aps = true, appInitialized = true, pumpInitialized = true, suspended = false, bolusInQueue = false, bgMgdl = mgdl,
                bgTimestamp = backend.lastBg, now = backend.clock, lastBolusAt = backend.newestBolus?.second
            ),
            backend.newestBolus
        )
        compose.waitForIdle()
    }

    @Test
    fun `in a low the flow opens, warns on the sheet and on the confirm, and a quick amount gives through the hold`() {
        low()
        home()
        openFlow()
        assertWithMessage(debug()).that(exists(FlowTags.LOW_WARNING)).isTrue()
        assertThat(text(FlowTags.LOW_WARNING)).contains("Treat the low first")
        assertThat(exists(FlowTags.LOCK_VIEW)).isFalse()
        save("s1_low_warning_en_dark")
        val id = quickToConfirm(0.5)
        // a tap never gives, the confirm warns too
        assertThat(backend.committedBatch).isEmpty()
        assertThat(exists(FlowTags.LOW_WARNING)).isTrue()
        save("s6_low_quick_en_dark")
        advance(HoldGesture.LOCKOUT_MS + 100L)
        hold()
        assertWithMessage(debug()).that(backend.committedBatch).containsExactly(id)
    }

    @Test
    fun `a low while the confirm is open keeps it, warns, restarts the lockout, and the hold still gives`() {
        home()
        openFlow()
        val id = quickToConfirm()
        advance(HoldGesture.LOCKOUT_MS + 100L)
        low()
        assertThat(backend.discardedBatch).isEmpty()
        assertThat(exists(FlowTags.LOCK_VIEW)).isFalse()
        assertThat(exists(FlowTags.LOW_WARNING)).isTrue()
        save("s6_low_while_open_en_dark")
        // the new red line restarted the lockout: a hold right now gives nothing
        hold()
        assertThat(backend.committedBatch).isEmpty()
        advance(HoldGesture.LOCKOUT_MS + 100L)
        hold()
        assertWithMessage(debug()).that(backend.committedBatch).containsExactly(id)
    }

    @Test
    fun `M2 - a low after the prepare - the confirm says the amount used the glucose from before, the hold still gives`() {
        home()
        openFlow()
        "45".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        compose.onNodeWithTag(FlowTags.PRIMARY).performClick()
        compose.waitForIdle()
        val w = backend.wizards.single()
        advance(HoldGesture.LOCKOUT_MS + 100L)
        low()
        assertWithMessage(debug()).that(text(FlowTags.LOW_WARNING)).contains("from before this low")
        assertThat(text(FlowTags.LOW_WARNING)).doesNotContain("counted it")
        save("s6_low_after_prepare_en_dark")
        advance(HoldGesture.LOCKOUT_MS + 100L)
        hold()
        assertWithMessage(debug()).that(w.committed.map { it.first }).containsExactly(backend.nextId - 1)
    }

    @Test
    fun `M2 - a calculator whose own glucose is low says it counted it`() {
        low()
        home()
        openFlow()
        "40".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        assertThat(text(FlowTags.LOW_WARNING)).contains("The calculator counts it")
        compose.onNodeWithTag(FlowTags.PRIMARY).performClick()
        compose.waitForIdle()
        assertWithMessage(debug()).that(text(FlowTags.LOW_WARNING)).contains("The calculator counted it")
    }

    @Test
    fun `N1 - without glucose in a low neither the sheet nor the confirm says the low is counted`() {
        // F2: the calculator has no glucose of its own, Calm home is low: S1-F, then "No meter?"
        backend.initial = backend.initial.copy(hasBgData = false, bg = 0.0)
        low(calculator = false)
        home()
        openFlow()
        compose.onNodeWithTag(FlowTags.NO_METER).performClick()
        compose.waitForIdle()
        assertWithMessage(debug()).that(text(FlowTags.LOW_WARNING)).contains("runs without glucose")
        assertThat(text(FlowTags.LOW_WARNING)).doesNotContain("counts it,")
        "20".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        compose.onNodeWithTag(FlowTags.PRIMARY).performClick()
        compose.waitForIdle()
        assertWithMessage(debug()).that(text(FlowTags.LOW_WARNING)).contains("does not count it")
        assertThat(text(FlowTags.LOW_WARNING)).doesNotContain("counted it")
        save("s6_low_no_glucose_en_dark")
    }

    @Test
    fun `M3 - below the target the zero answer says so, never a glucose part of 0 next to a carbs figure`() {
        low()
        home()
        openFlow()
        val counted = text(FlowTags.COUNTED)
        assertWithMessage(debug()).that(counted).contains("is below your target: no insulin now")
        assertThat(counted).contains("bring you back to target")
        assertThat(counted).doesNotContain("asks for")
        assertThat(counted).doesNotContain("covers")
    }

    @Test
    fun `a bolus starting elsewhere while the confirm is open - the lock view, discarded, nothing given`() {
        home()
        openFlow()
        val id = quickToConfirm()
        input = input.copy(bolusInQueue = true)
        compose.waitForIdle()
        assertWithMessage(debug()).that(exists(FlowTags.LOCK_VIEW)).isTrue()
        assertThat(backend.discardedBatch).containsExactly(id)
        assertThat(backend.committedBatch).isEmpty()
        assertThat(exists(FlowTags.LOCK_PEN)).isFalse()
        save("s9_lock_bolus_running_en_dark")
        compose.onNodeWithTag(FlowTags.LOCK_CARBS).performClick()
        compose.waitForIdle()
        assertThat(sent).contains("carbs")
        assertThat(exists(FlowTags.SHEET)).isFalse()
    }

    @Test
    fun `the lock view says when its lock has ended and leads back to the calculator`() {
        home()
        openFlow()
        input = input.copy(pumpSuspended = true)
        compose.waitForIdle()
        assertThat(exists(FlowTags.LOCK_VIEW)).isTrue()
        input = fixture.input
        compose.waitForIdle()
        assertThat(exists(FlowTags.LOCK_BACK)).isTrue()
        save("s9_lock_cleared_en_dark")
        compose.onNodeWithTag(FlowTags.LOCK_BACK).performClick()
        compose.waitForIdle()
        assertThat(exists(FlowTags.QUICK_PREFIX + 0.5)).isTrue()
    }

    @Test
    fun `a pump-only lock offers the pen record, after the protection`() {
        home()
        openFlow()
        input = input.copy(pumpSuspended = true)
        compose.waitForIdle()
        assertThat(exists(FlowTags.LOCK_VIEW)).isTrue()
        compose.onNodeWithTag(FlowTags.LOCK_PEN).performClick()
        compose.waitForIdle()
        assertThat(sent).contains("pen_gate")
        assertThat(exists(FlowTags.PEN_FIELD)).isTrue()
    }

    // ---------------------------------------------------------------- pen dose (Q3)

    private fun penToConfirm(digits: String): Long {
        compose.onNodeWithTag(FlowTags.PEN).performClick()
        compose.waitForIdle()
        digits.forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        compose.onNodeWithTag(FlowTags.PRIMARY).performClick()
        compose.waitForIdle()
        assertThat(exists(FlowTags.CONFIRM_LINES)).isTrue()
        return backend.nextId - 1
    }

    @Test
    fun `a pen dose is recorded only, as typed`() {
        home()
        openFlow()
        compose.onNodeWithTag(FlowTags.PEN).performClick()
        compose.waitForIdle()
        save("s5_pen_empty_en_dark")
        compose.onNodeWithTag(FlowTags.CANCEL).performClick()
        compose.waitForIdle()
        val id = penToConfirm("4")
        val b = backend.prepared.single().single() as BatchAction.Bolus
        assertThat(b.recordOnly).isTrue()
        assertThat(b.insulin).isEqualTo(4.0)
        save("s7_pen_confirm_en_dark")
        advance(HoldGesture.LOCKOUT_MS + 100L)
        hold()
        assertThat(backend.committedBatch).containsExactly(id)
    }

    @Test
    fun `a pen dose above max bolus - amber line, a second hold, the first hold commits nothing`() {
        home()
        openFlow()
        compose.onNodeWithTag(FlowTags.PEN).performClick()
        compose.waitForIdle()
        "8".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        assertThat(exists(FlowTags.PEN_ABOVE_MAX)).isTrue()
        save("s5_pen_above_max_en_dark")
        // build panel §15: the card carries the ⌫ (the keypad's is under the fold there): it deletes the last digit, as the key
        assertThat(text(FlowTags.PEN_DELETE)).contains("Delete the last digit")
        compose.onNodeWithTag(FlowTags.PEN_DELETE).performClick()
        compose.waitForIdle()
        assertWithMessage(debug()).that(text(FlowTags.PEN_FIELD)).contains("| 0 |")
        assertThat(exists(FlowTags.PEN_ABOVE_MAX)).isFalse()
        assertThat(exists(FlowTags.PEN_DELETE)).isFalse()
        "8".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        assertThat(exists(FlowTags.PEN_ABOVE_MAX)).isTrue()
        compose.onNodeWithTag(FlowTags.PRIMARY).performClick()
        compose.waitForIdle()
        val id = backend.nextId - 1
        assertThat(exists(FlowTags.PEN_ABOVE_MAX)).isTrue()
        save("s7_pen_above_max_en_dark")
        advance(HoldGesture.LOCKOUT_MS + 100L)
        hold()
        assertThat(backend.committedBatch).isEmpty()
        // a new lockout, then the second hold says so
        advance(HoldGesture.LOCKOUT_MS + 100L)
        assertThat(text(FlowTags.HOLD)).contains("again")
        hold()
        assertThat(backend.committedBatch).containsExactly(id)
    }

    @Test
    fun `a pen dose above the hard limit cannot be reviewed`() {
        home()
        openFlow()
        compose.onNodeWithTag(FlowTags.PEN).performClick()
        compose.waitForIdle()
        "18".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        assertThat(exists(FlowTags.PEN_ABOVE_HARD)).isTrue()
        compose.onNodeWithTag(FlowTags.PRIMARY).performClick()
        compose.waitForIdle()
        assertThat(backend.prepared).isEmpty()
    }

    // ---------------------------------------------------------------- own amount

    @Test
    fun `own amount - the eating soon target only when picked`() {
        home()
        openFlow()
        compose.onNodeWithTag(FlowTags.OWN).performClick()
        compose.waitForIdle()
        "1".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        save("s4_own_en_dark")
        compose.onNodeWithTag(FlowTags.PRIMARY).performClick()
        compose.waitForIdle()
        assertThat(backend.prepared.single().map { it::class }).containsExactly(BatchAction.Bolus::class)
    }

    // ---------------------------------------------------------------- the calculator path

    @Test
    fun `a meal through the stock calculator - review, confirm, hold`() {
        home()
        openFlow()
        "45".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        save("s1_meal_en_dark")
        compose.onNodeWithTag(FlowTags.PRIMARY).performClick()
        compose.waitForIdle()
        val w = backend.wizards.single()
        assertThat(w.prepares).isEqualTo(1)
        save("s6_confirm_meal_en_dark")
        advance(HoldGesture.LOCKOUT_MS + 100L)
        hold()
        assertThat(w.committed.map { it.first }).containsExactly(backend.nextId - 1)
    }

    // ---------------------------------------------------------------- active insulin with the calculator's sign (build 1613)

    /**
     * F-1: AAPS 4's BolusWizard keeps `insulinFromBolusIOB` / `insulinFromBasalIOB` positive and subtracts them
     * (BolusWizard.kt:244-248); [RenderInsulinBackend] counts the same way. Line A must say "−1,25 aktiv" and the Why row
     * must name AAPS's active insulin with the same minus as its amount (builds 1611 and 1612 showed "+1,25 aktiv").
     */
    @Test
    @Config(qualifiers = "de-rCH-w384dp-h832dp-xhdpi")
    fun `active insulin shows with the calculator's sign, line A and Why`() {
        val aaps = RenderInsulinBackend(
            context = compose.activity, clock = fixture.input.now, bgMmol = 7.4, bolusIob = 0.90, basalIob = 0.35, cob = 0.0,
            lastBgAt = fixture.input.bgTimestamp, newestBolus = null
        )
        home(callbacks(hooks(aaps = aaps)), locale = Locale.forLanguageTag("de-CH"))
        openFlow()
        "45".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        val lineA = text(FlowTags.COUNTED)
        assertWithMessage(debug()).that(lineA).contains("−1,25 aktiv")
        assertWithMessage(debug()).that(lineA).doesNotContain("+1,25")
        // the number given is the calculator's own: 4,50 + 0,76 − 1,25 = 4,01, on the pod's step 4,00
        assertWithMessage(debug()).that(aaps.wizardAnswer()).isWithin(1e-9).of(4.0)
        compose.onNodeWithTag(FlowTags.COUNTED).performClick()
        compose.waitForIdle()
        assertWithMessage(debug()).that(text(FlowTags.SHEET)).contains("Aktives Insulin (Bolus 0,90\u00A0IE, Basal 0,35\u00A0IE) | −1,25")
    }

    /** A low temp: the basal IOB is negative, the calculator adds it back; the Why label writes it with the real minus */
    @Test
    @Config(qualifiers = "de-rCH-w384dp-h832dp-xhdpi")
    fun `a negative basal IOB adds, and Why names it with the real minus`() {
        val aaps = RenderInsulinBackend(
            context = compose.activity, clock = fixture.input.now, bgMmol = 7.4, bolusIob = 0.20, basalIob = -0.45, cob = 0.0,
            lastBgAt = fixture.input.bgTimestamp, newestBolus = null
        )
        home(callbacks(hooks(aaps = aaps)), locale = Locale.forLanguageTag("de-CH"))
        openFlow()
        "45".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
        compose.waitForIdle()
        assertWithMessage(debug()).that(text(FlowTags.COUNTED)).contains("+0,25 aktiv")
        // the number given is the calculator's own: 4,50 + 0,76 + 0,25 = 5,51, on the pod's step 5,50
        assertWithMessage(debug()).that(aaps.wizardAnswer()).isWithin(1e-9).of(5.5)
        compose.onNodeWithTag(FlowTags.COUNTED).performClick()
        compose.waitForIdle()
        val sheet = text(FlowTags.SHEET)
        assertWithMessage(debug()).that(sheet).contains("Aktives Insulin (Bolus 0,20\u00A0IE, Basal −0,45\u00A0IE) | +0,25")
        assertWithMessage(debug()).that(sheet).doesNotContain("-0,45")
    }

    // ---------------------------------------------------------------- units (Q1)

    @Test
    @Config(qualifiers = "de-rCH-w384dp-h832dp-xhdpi")
    fun `Swiss German shows IE`() = unitWord(Locale.forLanguageTag("de-CH"), "IE")

    @Test
    @Config(qualifiers = "de-rDE-w384dp-h832dp-xhdpi")
    fun `German shows IE`() = unitWord(Locale.GERMANY, "IE")

    @Test
    fun `English shows U`() = unitWord(Locale.ENGLISH, "U")

    private fun unitWord(locale: Locale, word: String) {
        home(locale = locale)
        openFlow()
        // the decimal comma is Calm home's in every language (design decision #9), the word is AAPS's
        assertThat(text(FlowTags.QUICK_PREFIX + 0.5)).containsMatch("(^|\\| )0,5[ \u00A0]$word( |$)")
        quickToConfirm(0.5)
        // the big number and its unit word, exactly as the master's line would write it
        assertThat(text(FlowTags.CONFIRM_AMOUNT).split(" | ").map { it.trim() }).contains(word)
    }

    // ---------------------------------------------------------------- German at font 1,3, three palettes

    @Test
    @Config(qualifiers = "de-rCH-w384dp-h832dp-xhdpi")
    fun `German at font 1,3 cuts no text at 384 dp, light, dark and night`() {
        val night = CalmPalette.pick(appDark = false, darkAtNight = true, hourOfDay = 3)
        val bad = mutableListOf<String>()
        home(locale = Locale.forLanguageTag("de-CH"), fontScale = 1.3f)
        val start = backend.initial
        for ((label, colors) in listOf("light" to CalmPalette.Light, "dark" to CalmPalette.Dark, "night" to night)) {
            palette = colors
            // in range again: Calm home, a new calculator and the master's snapshot (the previous palette ended low)
            input = fixture.input
            backend.initial = start
            backend.snapshot = null
            compose.waitForIdle()
            openFlow()
            fun audit(where: String) {
                compose.waitForIdle()
                ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).forEach { bad += "$label $where: $it" }
                save("de_f130_${label}_$where")
            }
            audit("s1")
            "45".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
            audit("s1_meal")
            compose.onNodeWithTag(FlowTags.PRIMARY).performClick()
            audit("s6_meal")
            compose.onNodeWithTag(FlowTags.CANCEL).performClick()
            compose.waitForIdle()
            compose.onNodeWithTag(FlowTags.KEY_PREFIX + "clear").performClick()
            compose.onNodeWithTag(FlowTags.OWN).performClick()
            "2".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
            audit("s4")
            compose.onNodeWithTag(FlowTags.CANCEL).performClick()
            compose.waitForIdle()
            compose.onNodeWithTag(FlowTags.PEN).performClick()
            "8".forEach { compose.onNodeWithTag(FlowTags.KEY_PREFIX + it).performClick() }
            audit("s5")
            compose.onNodeWithTag(FlowTags.PRIMARY).performClick()
            audit("s7")
            compose.onNodeWithTag(FlowTags.CANCEL).performClick()
            compose.waitForIdle()
            // back from the pen screen to the calculator; then a low (a warning, never a lock) and a pump lock
            compose.onNodeWithTag(FlowTags.CANCEL).performClick()
            compose.waitForIdle()
            low()
            audit("s1_low")
            // below the red line and the zero answer the quick row sits under the chevron at font 1,3: scrolled into view
            compose.onNodeWithTag(FlowTags.QUICK_PREFIX + 0.5).performScrollTo().performClick()
            compose.waitForIdle()
            assertWithMessage("$label: the quick confirm in a low").that(exists(FlowTags.CONFIRM_LINES)).isTrue()
            audit("s6_low")
            compose.onNodeWithTag(FlowTags.CANCEL).performClick()
            compose.waitForIdle()
            input = fixture.input.copy(pumpSuspended = true)
            compose.waitForIdle()
            assertWithMessage("$label: the lock view").that(exists(FlowTags.LOCK_VIEW)).isTrue()
            audit("s9")
            input = fixture.input
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
        }
        assertWithMessage(bad.joinToString("\n")).that(bad).isEmpty()
    }
}
