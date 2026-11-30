package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.aaps.kusi.calmhome.ui.onAllNodesWithText
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.onNodeWithTag
import app.aaps.kusi.calmhome.ui.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import app.aaps.core.data.model.TT
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.TtNow
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/**
 * Step 3 (design 07, 07b, §4.7): the Target sheet lists the owner's presets; a preset tap emits exactly one request,
 * the stock quick-launch preset id, and nothing else (the one confirm is the stock master OkCancel, rendered by the app
 * root, never by kusi code). Cancel emits none. A running TT: "Change or end" opens the stock temp-target screen. A pod
 * fault locks Target with its reason.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class TargetSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sent = mutableListOf<String>()
    private var input by mutableStateOf<CalmInput?>(null)
    private val now = CalmFixtures.at(14, 32)

    private fun callbacks(presets: Boolean = true) = CalmCallbacks(
        onFullAaps = { sent += "full" },
        onCalculator = { sent += "calculator" },
        onAnyAmount = { sent += "any" },
        onTtManagement = { sent += "tt_management" },
        onTtPreset = if (presets) ({ id -> sent += "preset:$id" }) else null
    )

    private fun home(name: String, cb: CalmCallbacks = callbacks(), transform: (CalmInput) -> CalmInput = { it }) {
        val f = CalmFixtures.all(Locale.ENGLISH).first { it.name == name }
        input = transform(f.input)
        compose.setContent {
            CalmHome(
                state = CalmStateMapper.map(input!!),
                curve = f.curve,
                colors = CalmPalette.Dark,
                format = CalmFormat(Locale.ENGLISH) { "15:44" },
                callbacks = cb
            )
        }
    }

    private fun openSheet() {
        compose.onNodeWithTag(CalmTags.BTN_TARGET).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private val running = TtNow(id = 42, start = now - 18 * 60_000L, duration = 90 * 60_000L, lowMgdl = 140.5, highMgdl = 140.5, reason = TT.Reason.ACTIVITY)

    @Test
    fun `Target opens the sheet with the owner's presets in the stored order`() {
        home("01_in_range")
        openSheet()
        compose.onNodeWithTag(SheetTags.TARGET).assertIsDisplayed()
        compose.onNodeWithText("Temporary target").assertIsDisplayed()
        compose.onNodeWithText("Eating soon").assertIsDisplayed()
        compose.onNodeWithText("Lower target 5,0 · 45 min").assertIsDisplayed()
        compose.onNodeWithText("Higher target 7,8 · 1 h 30 min").assertIsDisplayed()
        compose.onNodeWithText("Higher target after a low 8,9 · 1 h").assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.TT_CUSTOM).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Tap a target. AAPS asks you to confirm it. Nothing changes before that.").assertIsDisplayed()
        val top = { tag: String -> compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top }
        assertThat(top(SheetTags.ttPreset("eating_soon"))).isLessThan(top(SheetTags.ttPreset("activity")))
        assertThat(top(SheetTags.ttPreset("activity"))).isLessThan(top(SheetTags.ttPreset("hypo")))
        assertThat(sent).isEmpty()
    }

    @Test
    fun `a preset tap emits exactly one request with its id, and kusi code shows no dialog`() {
        home("01_in_range")
        openSheet()
        compose.onNodeWithTag(SheetTags.ttPreset("activity")).performClick()
        compose.waitForIdle()
        assertThat(sent).containsExactly("preset:activity")
        // the sheet is closed; no confirm of Calm home's own: the one confirm is the stock root OkCancel
        compose.onNodeWithTag(SheetTags.TARGET).assertDoesNotExist()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
    }

    @Test
    fun `a double tap on a preset emits one request`() {
        home("01_in_range")
        openSheet()
        compose.mainClock.autoAdvance = false
        val c = compose.onNodeWithTag(SheetTags.ttPreset("eating_soon")).fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { click(c) }
        compose.mainClock.advanceTimeBy(120)
        compose.onRoot().performTouchInput { click(c) }
        compose.mainClock.advanceTimeBy(200)
        assertThat(sent).containsExactly("preset:eating_soon")
    }

    @Test
    fun `Cancel and Back emit nothing`() {
        home("01_in_range")
        openSheet()
        compose.onNodeWithTag(SheetTags.CANCEL).performClick()
        compose.onNodeWithTag(SheetTags.TARGET).assertDoesNotExist()
        openSheet()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag(SheetTags.TARGET).assertDoesNotExist()
        assertThat(sent).isEmpty()
    }

    @Test
    fun `Custom target opens the stock temp-target screen`() {
        home("01_in_range")
        openSheet()
        compose.onNodeWithTag(SheetTags.TT_CUSTOM).performScrollTo().performClick()
        assertThat(sent).containsExactly("tt_management")
    }

    @Test
    fun `a running TT shows on the button, in the facts, and Change or end goes straight to the stock screen`() {
        home("01_in_range") { it.copy(tt = running) }
        compose.onNodeWithText("Change or end").assertIsDisplayed()
        // facts compact: the violet TT pill at rest, its source and end in the card and the pill's words
        compose.onNodeWithTag(CalmTags.FACTS_TARGET).assertContentDescriptionContains("Activity · set by you, until 15:44, 1 hour 12 minutes left", substring = true)
        compose.onNodeWithTag(CalmTags.BTN_TARGET).performClick()
        assertThat(sent).containsExactly("tt_management")
        compose.onNodeWithTag(SheetTags.TARGET).assertDoesNotExist()
    }

    @Test
    fun `an automation TT and a scene TT name their source`() {
        home("01_in_range") { it.copy(tt = running.copy(reason = TT.Reason.AUTOMATION)) }
        compose.onNodeWithTag(CalmTags.FACTS_TARGET).assertContentDescriptionContains("Temp target · by automation", substring = true)
        input = input!!.copy(tt = running.copy(sceneName = "Sport"))
        compose.waitForIdle()
        compose.onNodeWithTag(CalmTags.FACTS_TARGET).assertContentDescriptionContains("Activity · scene Sport", substring = true)
    }

    @Test
    fun `the sheet closes when a TT starts meanwhile`() {
        home("01_in_range")
        openSheet()
        input = input!!.copy(tt = running)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.TARGET).assertDoesNotExist()
    }

    @Test
    fun `a pod fault locks Target with its reason, also while a TT runs`() {
        home("05_pod_fault") { it.copy(tt = running) }
        compose.onAllNodesWithText("Pod fault")[0].assertExists()
        compose.onNodeWithTag(CalmTags.BTN_TARGET).performClick()
        compose.onNodeWithTag(SheetTags.TARGET_LOCK).assertIsDisplayed()
        compose.onNodeWithText("Target is locked").assertIsDisplayed()
        assertThat(sent).isEmpty()
    }

    @Test
    fun `a role without temp targets shows no presets and no Target sheet`() {
        home("01_in_range", CalmCallbacks(onTtManagement = null, onTtPreset = null)) { it.copy(ttAllowed = false) }
        compose.onNodeWithTag(CalmTags.BTN_TARGET).performClick()
        compose.onNodeWithTag(SheetTags.TARGET).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.TARGET_LOCK).assertIsDisplayed()
        compose.onNodeWithText("Targets are set on the main phone.").assertIsDisplayed()
    }

    @Test
    fun `no confirm of its own in the target path - kusi code only hands the preset id to the stock path`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "kusi/calmhome").isDirectory || it.name == "calmhome" }
        val main = if (root.name == "calmhome") File(root, "src/main/kotlin") else File(root, "kusi/calmhome/src/main/kotlin")
        val pkg = File(main, "app/aaps/kusi/calmhome")
        // code only: the doc comments name the stock path on purpose
        fun code(path: String) = File(pkg, path).readText()
            .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//.*"), "")
        listOf("ui/sheets/TargetSheets.kt", "ui/CalmHome.kt", "nav/CalmActions.kt").forEach { path ->
            val text = code(path)
            listOf("AlertDialog", "OkDialog", "Dialog(", "EventShowDialog", "requestTempTargetPresetConfirmation", "BatchAction", "batchExecutor", "persistenceLayer")
                .forEach { forbidden -> assertThat(text).doesNotContain(forbidden) }
        }
        assertThat(code("nav/CalmActions.kt")).contains("QuickLaunchAction.TempTargetPreset(presetId)")
    }
}
