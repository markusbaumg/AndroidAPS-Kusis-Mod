package app.aaps.kusi.calmhome.ui.wizard

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * KUSI: calm wizard (build 1614, CALM_WIZARD_SPEC.md §23.30 item 11, open point §23.26-11). The sheet's numerals grow
 * with the font up to 1,15 and never shrink at a larger font. Drawn with the real `cappedSp` under the density Compose
 * gives the app (Android 14's non-linear font scaling): the digits' line box at font 1,3 is at least the one at 1,0,
 * and never above 1,15 × the size. `CalmWizardWiredRenderTest` measures the real IE number on the wired sheet too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class CappedSpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var font by mutableFloatStateOf(1f)

    /** the digits' line box in dp at [f], for every size the sheet draws with cappedSp */
    private fun heights(bases: List<Float>, maxScale: Float = CAPPED_FONT_SCALE): Map<Pair<Float, Float>, Float> {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, font)) {
                androidx.compose.foundation.layout.Column {
                    bases.forEach { b ->
                        val size = cappedSp(b, maxScale)
                        Text("4,00", style = TextStyle(fontSize = size, lineHeight = size), maxLines = 1, modifier = Modifier.testTag("n_$b"))
                    }
                }
            }
        }
        val out = mutableMapOf<Pair<Float, Float>, Float>()
        for (f in FONTS) {
            font = f
            compose.waitForIdle()
            bases.forEach { b ->
                out[b to f] = compose.onNodeWithTag("n_$b").fetchSemanticsNode().size.height / compose.density.density
            }
        }
        return out
    }

    @Test
    fun `the numerals are never smaller at a larger font and stop growing at 1,15`() {
        // the sizes the calm sheet B draws with cappedSp (the IE number, the grams, "…", Details' result) and two larger ones
        val bases = listOf(SheetBType.CALM.heroSp, SheetBType.CALM.gramsSp, SheetBType.CALM.pendingSp, 28f, WizardMetrics.HERO_SP, WizardMetrics.GRAMS_SP)
        val h = heights(bases)
        bases.forEach { b ->
            // the one-line box is the font's own height (Roboto: 1,17 × the size), so it scales with the drawn size
            val at10 = h.getValue(b to 1f)
            assertWithMessage("$b sp at 1,0").that(at10).isWithin(b * 0.05f).of(b * ROBOTO_BOX)
            var before = 0f
            for (f in FONTS) {
                val now = h.getValue(b to f)
                assertWithMessage("$b sp: at font $f not smaller than at the font before").that(now).isAtLeast(before - 0.5f)
                assertWithMessage("$b sp: at font $f at most 1,15 × the 1,0 size").that(now).isAtMost(at10 * CAPPED_FONT_SCALE + 1f)
                before = now
            }
            // the owner's font 1,3: at least the 1,0 size (it was 21 % smaller before the fix)
            assertWithMessage("$b sp: at font 1,3 at least the 1,0 size").that(h.getValue(b to 1.3f)).isAtLeast(at10)
        }
    }

    /** UX review F1: the flow's cells after the calm sheet (S1-F, S4, S5) hold their 1,0 size: never smaller, never larger */
    @Test
    fun `held at 1,0 the cells' numerals are the 1,0 size from font 1,0 up`() {
        val h = heights(listOf(44f), maxScale = 1f)
        val at10 = h.getValue(44f to 1f)
        for (f in FONTS.filter { it >= 1f }) {
            assertWithMessage("44 sp held: at font $f the 1,0 size").that(h.getValue(44f to f)).isWithin(0.5f).of(at10)
        }
        assertWithMessage("below 1,0 it follows the font").that(h.getValue(44f to 0.85f)).isLessThan(at10)
    }

    @Test
    fun `why - under the app's density the old rule shrank the number at 1,3`() {
        // the rule before build 1614: base × min(f, 1,15) / f sp, as if sp grew linearly; Compose's font 1,3 grows large
        // sizes less, so 50 sp came out smaller than at 1,0
        val base = SheetBType.CALM.heroSp
        val d13 = Density(2.75f, 1.3f)
        val old = with(d13) { (base * 1.15f / 1.3f).sp.toDp().value }
        val new = with(d13) { (base * CAPPED_FONT_SCALE).let { androidx.compose.ui.unit.Dp(it) }.toSp().toDp().value }
        assertThat(old).isLessThan(base)
        assertThat(new).isWithin(0.5f).of(base * CAPPED_FONT_SCALE)
    }

    private companion object {

        val FONTS = listOf(0.85f, 1f, 1.1f, 1.15f, 1.3f, 1.5f, 1.8f, 2f)

        /** Roboto's ascent + descent per sp: the height of a one-line text box */
        const val ROBOTO_BOX = 1.171875f
    }
}
