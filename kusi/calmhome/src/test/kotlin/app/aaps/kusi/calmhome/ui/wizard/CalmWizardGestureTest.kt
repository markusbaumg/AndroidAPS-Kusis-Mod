package app.aaps.kusi.calmhome.ui.wizard

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.wizard.ValueBar
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.model.wizard.WizardScale
import app.aaps.kusi.calmhome.ui.AppTextTheme
import app.aaps.kusi.calmhome.ui.CalmFixtures
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

/**
 * The value bar's gestures on the real composable (CALM_WIZARD_SPEC.md §8.3, §13): a sideways drag moves the value by
 * fixed steps of finger travel, a tap does nothing (no tap-to-jump), an up-and-down drag is the sheet's (X9), nothing
 * moves after the lift (no momentum), the primary waits while the finger is on (X5), and one TalkBack adjust is one
 * step. Render-only prototype: the live bar here is the test's own; nothing is wired into the flow and nothing doses.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w384dp-h776dp-xhdpi")
class CalmWizardGestureTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val actions = mutableListOf<WizardAction>()

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private fun show(bar: ValueBar) {
        val now = CalmFixtures.at(14, 32)
        val s = CalmWizardFixtures.calm
        val state = CalmStateMapper.map(CalmWizardFixtures.input(s, now))
        compose.setContent {
            AppTextTheme {
                CompositionLocalProvider(LocalCalmColors provides CalmPalette.Dark) {
                    CalmWizardSheet(
                        state = state, wiz = CalmWizardFixtures.wizard(compose.activity, s, bar.index, now),
                        view = CalmWizardView(CalmWizardVariant.STEPS, WizardMode.CARBS, bar.index), quick = CalmWizardFixtures.quick(s),
                        onAction = { actions += it }, bar = bar
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
    }

    private fun primaryEnabled(): Boolean = compose.onNodeWithTag(WizardTags.PRIMARY, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Disabled) == null

    @Test
    fun `a sideways drag of 40 dp to the left takes 45 g to 42 g and the lift keeps it`() {
        val bar = ValueBar(WizardScale.carbs(48), 45)
        show(bar)
        compose.onNodeWithTag(WizardTags.BAR).performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(-10.dp.toPx(), 0f)) }
        }
        compose.waitForIdle()
        assertThat(bar.index).isEqualTo(42)
        assertThat(bar.touching).isTrue()
        // X5: the primary waits while the finger is on
        assertThat(primaryEnabled()).isFalse()
        compose.onNodeWithTag(WizardTags.BAR).performTouchInput {
            advanceEventTime(300)
            up()
        }
        compose.waitForIdle()
        assertThat(bar.index).isEqualTo(42)
        // no momentum: nothing moves after the lift
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        assertThat(bar.index).isEqualTo(42)
    }

    @Test
    fun `a tap on the bar does nothing, no tap-to-jump`() {
        val bar = ValueBar(WizardScale.carbs(48), 30)
        show(bar)
        compose.onNodeWithTag(WizardTags.BAR).performTouchInput { click(centerRight) }
        compose.onNodeWithTag(WizardTags.BAR).performTouchInput { click(centerLeft) }
        compose.waitForIdle()
        assertThat(bar.index).isEqualTo(30)
    }

    @Test
    fun `an up-and-down drag is the sheet's, not the bar's`() {
        val bar = ValueBar(WizardScale.carbs(48), 30)
        show(bar)
        compose.onNodeWithTag(WizardTags.BAR).performTouchInput {
            down(center)
            repeat(6) { moveBy(Offset(-3.dp.toPx(), 10.dp.toPx())) }
            advanceEventTime(300)
            up()
        }
        compose.waitForIdle()
        assertThat(bar.index).isEqualTo(30)
    }

    @Test
    fun `the ends and TalkBack's adjust ask for one step, never a jump`() {
        val bar = ValueBar(WizardScale.carbs(48), 30)
        show(bar)
        compose.onNodeWithTag(WizardTags.PLUS).performClick()
        compose.onNodeWithTag(WizardTags.MINUS).performClick()
        compose.onNodeWithTag(WizardTags.BAR).performSemanticsAction(SemanticsActions.SetProgress) { it(48f) }
        compose.waitForIdle()
        assertThat(actions).containsExactly(WizardAction.Nudge(+1), WizardAction.Nudge(-1), WizardAction.Nudge(+1)).inOrder()
    }
}
