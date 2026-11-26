package app.aaps.ui.kusi

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.aaps.core.interfaces.overview.graph.TbrState
import app.aaps.ui.compose.overview.chips.TbrChip
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Kusi: the temp basal chip must show the rate of a zero temp, see [OverviewDisplayRules.tbrChipShowsRate]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TbrChipZeroTempTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun zeroTemp_showsRateAndPercent() {
        compose.setContent {
            MaterialTheme { TbrChip(state = TbrState.LOW, onClick = {}, rate = 0.0, percent = 0) }
        }

        compose.onNodeWithText("0.00", substring = true, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("0%", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun runningTemp_showsRate() {
        compose.setContent {
            MaterialTheme { TbrChip(state = TbrState.HIGH, onClick = {}, rate = 1.85, percent = 231) }
        }

        compose.onNodeWithText("1.85", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun noTempAndNoProfile_showsNoNumber() {
        compose.setContent {
            MaterialTheme { TbrChip(state = TbrState.NONE, onClick = {}, rate = 0.0) }
        }

        compose.onAllNodesWithText("0.00", substring = true, useUnmergedTree = true).assertCountEquals(0)
    }
}
