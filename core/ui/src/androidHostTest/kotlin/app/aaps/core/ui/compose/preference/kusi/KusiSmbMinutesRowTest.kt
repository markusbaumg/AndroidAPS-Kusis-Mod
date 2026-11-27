package app.aaps.core.ui.compose.preference.kusi

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.aaps.core.data.format.NumberFormat
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.interfaces.IntPreferenceKey
import app.aaps.core.ui.R
import app.aaps.core.ui.compose.preference.PreferenceSliderWithButtons
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * KUSI: the settings row of the SMB minutes, drawn with the limits of the real keys the way
 * `AdaptiveIntPreferenceItem` draws it (`PreferenceSliderWithButtons`, range `min..max`, step 1).
 *
 * With the kusi limit of 600 the range has 585 steps, more than the 200 a slider is drawn for: the row shows
 * the value and opens the value dialog on a tap. The dialog is the validation the user meets: a value outside
 * `15..600` is not accepted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class KusiSmbMinutesRowTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var okLabel: String
    private val keys: List<IntPreferenceKey> = listOf(IntKey.ApsMaxMinutesOfBasalToLimitSmb, IntKey.ApsUamMaxMinutesOfBasalToLimitSmb)

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        okLabel = context.getString(R.string.ok)
    }

    private fun show(key: IntPreferenceKey, stored: Int, saved: MutableList<Int>) {
        compose.setContent {
            MaterialTheme {
                var value by remember { mutableStateOf(stored) }
                PreferenceSliderWithButtons(
                    value = value.toDouble(),
                    onValueChange = { saved.add(it.toInt()); value = it.toInt() },
                    valueRange = key.min.toDouble()..key.max.toDouble(),
                    step = 1.0,
                    showValue = true,
                    formatAsInt = true,
                    valueFormat = NumberFormat.INTEGER,
                    dialogLabel = "SMB minutes"
                )
            }
        }
    }

    private fun typeAndConfirm(text: String) {
        compose.onNodeWithContentDescription("SMB minutes", substring = true).performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement(text)
        compose.onNodeWithText(okLabel).performClick()
        compose.waitForIdle()
    }

    @Test
    fun theStored240IsShownAs240AndThereIsNoSliderToClampIt() {
        val saved = mutableListOf<Int>()
        show(keys[0], stored = 240, saved)
        compose.onNodeWithText("240", substring = true).assertExists()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).fetchSemanticsNodes().let {
            assertThat(it).isEmpty()
        }
        assertThat(saved).isEmpty()
    }

    @Test
    fun typing240IsAccepted_smbMinutes() {
        val saved = mutableListOf<Int>()
        show(keys[0], stored = 30, saved)
        typeAndConfirm("240")
        assertThat(saved).containsExactly(240)
    }

    @Test
    fun typing240IsAccepted_uamMinutes() {
        val saved = mutableListOf<Int>()
        show(keys[1], stored = 30, saved)
        typeAndConfirm("240")
        assertThat(saved).containsExactly(240)
    }

    @Test
    fun typing600IsAccepted() {
        val saved = mutableListOf<Int>()
        show(keys[0], stored = 240, saved)
        typeAndConfirm("600")
        assertThat(saved).containsExactly(600)
    }

    @Test
    fun typing601IsRejected_smbMinutes() {
        val saved = mutableListOf<Int>()
        show(keys[0], stored = 240, saved)
        typeAndConfirm("601")
        assertThat(saved).isEmpty()
    }

    @Test
    fun typing601IsRejected_uamMinutes() {
        val saved = mutableListOf<Int>()
        show(keys[1], stored = 240, saved)
        typeAndConfirm("601")
        assertThat(saved).isEmpty()
    }

    @Test
    fun typing14IsRejected() {
        val saved = mutableListOf<Int>()
        show(keys[0], stored = 240, saved)
        typeAndConfirm("14")
        assertThat(saved).isEmpty()
    }
}
