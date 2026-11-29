package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.aaps.kusi.calmhome.ui.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import app.aaps.kusi.calmhome.ui.onNodeWithText
import androidx.compose.ui.test.performClick
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import androidx.compose.ui.semantics.getOrNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone

/**
 * Review of steps 1–5: a suspended pod (a "Suspend delivery" in the pod screen, no fault notification) is not shown as
 * a pod fault. The row says "Pod suspended · No insulin until delivery is resumed" with **Open pod**, the capsule's pod
 * says Stopped (like the loop: "Suspended" does not fit the capsule at font 1,3), Insulin and Target are locked with the
 * suspension as the reason. Never "Change the pod" or "Pod fault".
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class CalmPodSuspendedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sent = mutableListOf<String>()

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private fun show(locale: Locale) {
        val f = CalmFixtures.podSuspended(locale)
        compose.setContent {
            CalmHome(
                state = CalmStateMapper.map(f.input),
                curve = f.curve,
                colors = CalmPalette.Dark,
                format = CalmFormat(locale) { "14:00" },
                callbacks = CalmFixtures.allCallbacks(sent)
            )
        }
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
    }

    private fun gone(vararg texts: String) = texts.forEach { compose.onAllNodesWithText(it, substring = true).assertCountEquals(0) }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals(n: Int) {
        val nodes = fetchSemanticsNodes()
        com.google.common.truth.Truth.assertWithMessage(nodes.joinToString(" | ") { nd ->
            var p = nd.parent; val chain = mutableListOf<String>()
            while (p != null) { p.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.let { chain += it }; p.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.let { chain += it.joinToString() }; p = p.parent }
            nd.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).toString() + " in " + chain.take(3)
        }).that(nodes.size).isEqualTo(n)
    }

    @Test
    fun `English - Pod suspended, not Change the pod`() {
        show(Locale.ENGLISH)
        compose.onNodeWithText("Pod suspended").assertIsDisplayed()
        compose.onNodeWithText("No insulin until delivery is resumed").assertIsDisplayed()
        // the capsule: Loop "Stopped" and Pod "Suspended" (Loop adoption 1: the pod segment names its problem)
        compose.onAllNodesWithText("Stopped", useUnmergedTree = true).assertCountEquals(1)
        // the capsule's pod segment and the two locked buttons say "Suspended"
        compose.onAllNodesWithText("Suspended", useUnmergedTree = true).assertCountEquals(3)
        compose.onNodeWithContentDescription("Pod, Suspended").assertIsDisplayed()
        gone("Change the pod", "Pod fault")
        compose.onNodeWithText("Open pod").performClick()
        assertThat(sent).containsExactly("open_pod")
        compose.mainClock.advanceTimeBy(NAV_LATCH_MS + 100)
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performClick()
        settle()
        compose.onNodeWithTag(SheetTags.INSULIN_LOCK).assertIsDisplayed()
        compose.onAllNodesWithText("This is not a pod fault", substring = true)[0].assertExists()
    }

    @Test
    @Config(qualifiers = "de-w384dp-h776dp-xhdpi")
    fun `German - Pod angehalten, nicht Pod wechseln`() {
        show(Locale.GERMAN)
        // the row's title and, since the fixer round's German copy, the two locks say "Pod angehalten"; the capsule's
        // pod value says "Angehalten"
        compose.onAllNodesWithText("Pod angehalten", useUnmergedTree = true).assertCountEquals(3)
        compose.onAllNodesWithText("Pod angehalten")[0].assertIsDisplayed()
        compose.onNodeWithText("Kein Insulin, bis die Abgabe fortgesetzt wird").assertIsDisplayed()
        compose.onAllNodesWithText("Gestoppt", useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithText("Angehalten", useUnmergedTree = true).assertCountEquals(1)
        gone("Pod wechseln", "Pod-Fehler")
        compose.onNodeWithText("Pod öffnen").performClick()
        assertThat(sent).containsExactly("open_pod")
        compose.mainClock.advanceTimeBy(NAV_LATCH_MS + 100)
        compose.onNodeWithTag(CalmTags.BTN_TARGET).performClick()
        settle()
        compose.onNodeWithTag(SheetTags.TARGET_LOCK).assertIsDisplayed()
        compose.onAllNodesWithText("Die Insulinabgabe ist unterbrochen", substring = true)[0].assertExists()
    }
}
