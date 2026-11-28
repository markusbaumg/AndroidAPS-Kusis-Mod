package app.aaps.wear.kusi

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import app.aaps.wear.R
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * KUSI: language / clipping (r8 review). The Loop Status header names the running mode in capitals at the top of the
 * round screen. Every mode name, German and English, laid out as Loop Status lays it out (Wear Material 3 theme,
 * 16 sp bold, centred, 20 dp from the top and the sides) on a 454 px round watch: each line inside the circle, no
 * word broken. Names that fit as stock keep 16 sp and the stock width.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "de-rCH-w227dp-h227dp-round-xhdpi")
class KusiRoundHeaderTest {

    private val modes = listOf(
        R.string.loop_status_closed, R.string.loop_status_open, R.string.loop_status_lgs, R.string.loop_status_disabled,
        R.string.loop_status_suspended, R.string.loop_status_pump_suspended, R.string.loop_status_dst_suspended,
        R.string.loop_status_disconnected, R.string.loop_status_superbolus, R.string.loop_status_unknown,
    )

    private class Shown(val fontSizeSp: Float, val lines: List<Pair<Float, Float>>, val tops: List<Pair<Float, Float>>, val broken: Boolean)

    /** The header as Loop Status shows it; the lines' ink (left, right) and (top, bottom) in screen px. */
    private fun show(text: String): Shown {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Box(Modifier.fillMaxWidth().padding(10.dp)) {
                        KusiRoundHeaderText(text = text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        repeat(5) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
        val composeView = activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as android.view.ViewGroup
        val root = (composeView.getChildAt(0) as androidx.compose.ui.node.RootForTest)
            .semanticsOwner.unmergedRootSemanticsNode
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        val node = all(root).first { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { t -> t.text } == text }
        val layouts = ArrayList<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        val r = layouts.first()
        val p = node.positionInRoot
        return Shown(
            r.layoutInput.style.fontSize.value,
            (0 until r.lineCount).map { (p.x + r.getLineLeft(it)) to (p.x + r.getLineRight(it)) },
            (0 until r.lineCount).map { (p.y + r.getLineTop(it)) to (p.y + r.getLineBottom(it)) },
            breaksAWord(r, text)
        )
    }

    private fun assertInside(label: String) {
        val s = show(label)
        assertWithMessage("\"$label\" breaks a word").that(s.broken).isFalse()
        s.lines.indices.forEach { i ->
            val (l, r) = s.lines[i]
            val (t, b) = s.tops[i]
            assertWithMessage("\"$label\" line $i ($l..$r, $t..$b) at ${s.fontSizeSp} sp").that(roundCutPx(l, t, r - l, b - t, 454f, 454f, 0f)).isEqualTo(0f)
        }
    }

    @Test
    fun `every German mode name fits the round top edge`() {
        modes.forEach { assertInside(RuntimeEnvironment.getApplication().getString(it).uppercase()) }
        // the case of the review: the phone's term, at the top edge
        val lgs = show("UNTERBRECHUNG BEI NIEDRIGEM BZ (LGS)")
        assertThat(lgs.lines.size).isAtLeast(2)
    }

    @Test
    @Config(qualifiers = "en-w227dp-h227dp-round-xhdpi")
    fun `every English mode name fits the round top edge`() {
        modes.forEach { assertInside(RuntimeEnvironment.getApplication().getString(it).uppercase()) }
    }

    @Test
    fun `Loop Status uses the round header and the round rows, marked`() {
        val src = java.io.File("src/main/kotlin/app/aaps/wear/interaction/activities/LoopStatusActivity.kt").readText()
        assertThat(src).contains("app.aaps.wear.kusi.KusiRoundHeaderText( // KUSI: language / clipping")
        assertThat(src).contains("Row(modifier = Modifier.fillMaxWidth().then(app.aaps.wear.kusi.kusiRoundRowInset()), verticalAlignment = Alignment.CenterVertically) { // KUSI: clipping")
    }

    @Test
    fun `a short name keeps the stock size`() {
        assertThat(show("CLOSED LOOP").fontSizeSp).isEqualTo(16f)
        assertThat(show("LOOP PAUSIERT").fontSizeSp).isEqualTo(16f)
    }
}
