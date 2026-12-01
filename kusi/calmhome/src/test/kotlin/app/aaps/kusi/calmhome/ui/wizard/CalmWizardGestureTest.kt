package app.aaps.kusi.calmhome.ui.wizard

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.wizard.SheetBEntry
import app.aaps.kusi.calmhome.model.wizard.ValueBar
import app.aaps.kusi.calmhome.model.wizard.WizardHandOff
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

    // ------------------------------------------------------------------------------------------------ B calm (§23.10, §23.16)

    private var bView by mutableStateOf(SheetBHost.open(SheetBEntry.TAP))

    /** B on a live bar, with the prototype's host ([SheetBHost]): what the user does changes the view; nothing doses */
    private fun showB(bar: ValueBar?, view: CalmWizardView) {
        val now = CalmFixtures.at(14, 32)
        val s = CalmWizardFixtures.calm
        val state = CalmStateMapper.map(CalmWizardFixtures.input(s, now))
        bView = view
        compose.setContent {
            AppTextTheme {
                CompositionLocalProvider(LocalCalmColors provides CalmPalette.Dark) {
                    val v = bView
                    CalmWizardSheet(
                        state = state, wiz = CalmWizardFixtures.wizardB(compose.activity, s, if (v.mode == WizardMode.CARBS) (bar?.index ?: v.index) else 0, now),
                        view = v, quick = CalmWizardFixtures.quick(s),
                        onAction = {
                            actions += it
                            bView = SheetBHost.reduce(bView, it)
                        },
                        bar = bar
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
    }

    private fun bCarbs(index: Int) = SheetBHost.open(SheetBEntry.TAP).copy(index = index)

    @Test
    fun `B, a sideways drag of 40 dp on the track takes 45 g to 42 g`() {
        val bar = ValueBar(WizardScale.carbs(48), 45)
        showB(bar, bCarbs(45))
        compose.onNodeWithTag(WizardTags.BAR, useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(-10.dp.toPx(), 0f)) }
            advanceEventTime(300)
            up()
        }
        compose.waitForIdle()
        assertThat(bar.index).isEqualTo(42)
        assertThat(actions.filterIsInstance<WizardAction.Review>()).isEmpty()
    }

    @Test
    fun `B, a touch that starts in an end zone is one step and never a drag`() {
        val bar = ValueBar(WizardScale.carbs(48), 45)
        showB(bar, bCarbs(45))
        compose.onNodeWithTag(WizardTags.MINUS, useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(10.dp.toPx(), 0f)) }
            advanceEventTime(100)
            up()
        }
        compose.waitForIdle()
        assertThat(bar.index).isEqualTo(44)
        assertThat(actions).containsExactly(WizardAction.Nudge(-1))
    }

    @Test
    fun `B, a drag that starts on a start word drags and does not pick the word`() {
        val bar = ValueBar(WizardScale.carbs(48), 0)
        showB(bar, bCarbs(0))
        compose.onNodeWithTag(WizardTags.WORD_PREFIX + "30_g", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(4) { moveBy(Offset(10.dp.toPx(), 0f)) }
            advanceEventTime(300)
            up()
        }
        compose.waitForIdle()
        assertThat(bar.index).isEqualTo(3)
        assertThat(actions.filterIsInstance<WizardAction.QuickWord>()).isEmpty()
    }

    @Test
    fun `B, a tap on a start word sets the value and gives nothing`() {
        val bar = ValueBar(WizardScale.carbs(48), 0)
        showB(bar, bCarbs(0))
        compose.onNodeWithTag(WizardTags.WORD_PREFIX + "30_g", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertThat(bar.index).isEqualTo(30)
        assertThat(actions).containsExactly(WizardAction.QuickWord(30))
        assertThat(SheetBHost.handOff(actions.single())).isEqualTo(WizardHandOff.Nothing)
    }

    @Test
    fun `B, a tap elsewhere does nothing, no tap-to-jump`() {
        val bar = ValueBar(WizardScale.carbs(48), 30)
        showB(bar, bCarbs(30))
        compose.onNodeWithTag(WizardTags.BAR, useUnmergedTree = true).performTouchInput { click(bottomCenter - Offset(0f, 4.dp.toPx())) }
        compose.onNodeWithTag(WizardTags.BAR, useUnmergedTree = true).performTouchInput { click(bottomRight - Offset(8.dp.toPx(), 4.dp.toPx())) }
        compose.onNodeWithTag(WizardTags.QUIET, useUnmergedTree = true).performTouchInput { click(center) }
        compose.onNodeWithTag(WizardTags.EL_NUMBER, useUnmergedTree = true).performTouchInput { click(center) }
        compose.waitForIdle()
        assertThat(bar.index).isEqualTo(30)
        assertThat(actions).isEmpty()
    }

    @Test
    fun `B, one TalkBack adjust is one step`() {
        val bar = ValueBar(WizardScale.carbs(48), 30)
        showB(bar, bCarbs(30))
        compose.onNodeWithTag(WizardTags.GAUGE, useUnmergedTree = true).performSemanticsAction(SemanticsActions.SetProgress) { it(48f) }
        compose.waitForIdle()
        assertThat(actions).containsExactly(WizardAction.Nudge(+1))
        assertThat(bar.index).isEqualTo(31)
    }

    @Test
    fun `B, the close glyph closes and hands nothing on`() {
        showB(null, bCarbs(45))
        compose.onNodeWithTag(WizardTags.CLOSE, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertThat(actions).containsExactly(WizardAction.Close)
        assertThat(SheetBHost.handOff(WizardAction.Close)).isEqualTo(WizardHandOff.Nothing)
    }

    @Test
    fun `B, a tab switch clears the value of the tab you leave`() {
        showB(null, bCarbs(45))
        compose.onNodeWithTag(WizardTags.TAB_INSULIN, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertThat(actions).containsExactly(WizardAction.Choose(WizardMode.INSULIN))
        assertThat(bView.mode).isEqualTo(WizardMode.INSULIN)
        assertThat(bView.index).isEqualTo(0)
        // the insulin number starts at 0,00 (never the 45 of the carbs tab as an amount)
        val n = compose.onAllNodesWithTag(WizardTags.HERO_NUMBER, useUnmergedTree = true).fetchSemanticsNodes().single()
        assertThat(n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }).isEqualTo("0,00")
        compose.onNodeWithTag(WizardTags.TAB_CARBS, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertThat(bView.index).isEqualTo(0)
    }

    @Test
    fun `B, nothing hands a value on but the primary, and the primary only to the review`() {
        showB(null, bCarbs(0))
        compose.onNodeWithTag(WizardTags.WORD_PREFIX + "45_g", useUnmergedTree = true).performClick()
        compose.onNodeWithTag(WizardTags.PLUS, useUnmergedTree = true).performClick()
        compose.onNodeWithTag(WizardTags.MINUS, useUnmergedTree = true).performClick()
        compose.onNodeWithTag(WizardTags.EL_MORE, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(WizardTags.EL_MORE, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertThat(actions.map { SheetBHost.handOff(it) }.distinct()).containsExactly(WizardHandOff.Nothing)
        assertThat(bView.index).isEqualTo(45)
        // the primary is the one way on: to today's prepare and the S6 confirm, with the calculator for 45 g
        compose.onNodeWithTag(WizardTags.EL_PRIMARY, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val reviews = actions.filterIsInstance<WizardAction.Review>()
        assertThat(reviews).containsExactly(WizardAction.Review(WizardHandOff.Calculator(45)))
    }
}
