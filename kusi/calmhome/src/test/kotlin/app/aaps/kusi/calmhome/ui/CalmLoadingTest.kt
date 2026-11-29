package app.aaps.kusi.calmhome.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.aaps.kusi.calmhome.ui.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Review of steps 1–5: until the first read of the AAPS state comes back, Calm home is not a blank screen. Full AAPS is
 * there at once; after [CALM_LOADING_SLOW_MS] it says that AAPS has not answered yet. Never a made-up glucose value.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class CalmLoadingTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `Full AAPS at once, then the words that AAPS has not answered`() {
        var full = 0
        compose.mainClock.autoAdvance = false
        compose.setContent { CalmLoading(colors = CalmPalette.Dark, onFullAaps = { full++ }) }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag(CalmTags.LOADING).assertIsDisplayed()
        compose.onNodeWithText("Reading AAPS…").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).assertIsDisplayed().performClick()
        assertThat(full).isEqualTo(1)
        compose.mainClock.advanceTimeBy(CALM_LOADING_SLOW_MS + 100)
        compose.onNodeWithText("AAPS has not answered yet. Full AAPS shows everything.").assertIsDisplayed()
        compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).assertIsDisplayed()
    }
}
