package app.aaps.wear.kusi

import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.toSize
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.wear.comm.DataLayerListenerServiceWear
import app.aaps.wear.interaction.actions.AcceptActivity
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * KUSI: watch confirm screen (clipping, r8 review). The rows of the wizard's calculation card stay inside the round
 * screen: the geometry of [roundCutPx] / [roundRowInset], and the real confirm page on a 454 px round watch (a
 * Galaxy Watch and the test AVD), opened, expanded and scrolled step by step. Text is measured with the native
 * graphics, so the bounds are those of the drawn text.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "de-rDE-w227dp-h227dp-round-xhdpi")
class KusiRoundRowInsetTest {

    @Test
    fun `the circle cuts nothing in the middle and the more the nearer the edge`() {
        // 454 px screen, a 394 px row from x 30 (the card's rows), 22 px high
        assertThat(roundCutPx(30f, 216f, 394f, 22f, 454f, 454f, 0f)).isEqualTo(0f)
        // the "IC: 13,0" line of the opened card (y 340..362): the circle starts at x 44.5 there
        assertThat(roundCutPx(30f, 340f, 394f, 22f, 454f, 454f, 0f)).isWithin(0.5f).of(14.5f)
        // the same row at the top edge, symmetric
        assertThat(roundCutPx(30f, 92f, 394f, 22f, 454f, 454f, 0f)).isWithin(0.5f).of(14.5f)
        // air on top
        assertThat(roundCutPx(30f, 340f, 394f, 22f, 454f, 454f, 6f)).isWithin(0.5f).of(20.5f)
        // a row off the screen: everything is cut
        assertThat(roundCutPx(30f, 460f, 394f, 22f, 454f, 454f, 0f)).isWithin(0.5f).of(197f)
    }

    @Test
    fun `the inset never breaks a line`() {
        assertThat(roundRowInset(cut = 20, width = 394, oneLine = 276)).isEqualTo(20)
        assertThat(roundRowInset(cut = 80, width = 394, oneLine = 276)).isEqualTo(59)
        assertThat(roundRowInset(cut = 80, width = 394, oneLine = 400)).isEqualTo(0)
        assertThat(roundRowInset(cut = -3, width = 394, oneLine = 100)).isEqualTo(0)
    }

    private var gapChecks = 0

    private val wizard = EventData.WizardDetail(
        totalInsulin = 2.5, unclampedInsulin = 2.5, carbs = 30, insulinFromBG = 0.4, insulinFromTrend = 0.1,
        insulinFromCOB = 0.0, insulinFromCarbs = 30 / 13.0, insulinFromBolusIOB = -0.3, insulinFromBasalIOB = -0.1,
        includeBolusIOB = true, includeBasalIOB = true, percentageCorrection = 100, cob = 12.0, tempTargetLabel = null,
        ic = 13.0, sens = 2.5, maxBolus = 10.0, bolusStep = 0.05
    )

    private fun open(): AcceptActivity {
        // no animations: the card opens at once (as with "remove animations" on the watch)
        android.provider.Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val intent = Intent(RuntimeEnvironment.getApplication(), AcceptActivity::class.java).apply {
            putExtra(DataLayerListenerServiceWear.KEY_TITLE, "Bolus wizard")
            putExtra(DataLayerListenerServiceWear.KEY_MESSAGE, "")
            putExtra(DataLayerListenerServiceWear.KEY_ACTION_DATA, EventData.ActionWizardConfirmed(77L).serialize())
            putExtra(DataLayerListenerServiceWear.KEY_LINE_ROLES, arrayOf("BOLUS", "CARBS"))
            putExtra(DataLayerListenerServiceWear.KEY_LINE_TEXTS, arrayOf("Bolus: 2.50 U", "Carbs: 30 g"))
            putExtra(DataLayerListenerServiceWear.KEY_WIZARD_DETAIL, Json.encodeToString(EventData.WizardDetail.serializer(), wizard))
        }
        val activity = Robolectric.buildActivity(AcceptActivity::class.java, intent).setup().get()
        settle(activity)
        return activity
    }

    /** Frames and a layout plus draw pass each (Robolectric runs no view traversal after the first on its own). */
    private fun settle(activity: AcceptActivity) = repeat(10) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        val v = (activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as android.view.ViewGroup).getChildAt(0)
        v.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(SCREEN.toInt(), android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(SCREEN.toInt(), android.view.View.MeasureSpec.EXACTLY)
        )
        v.layout(0, 0, SCREEN.toInt(), SCREEN.toInt())
        v.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(SCREEN.toInt(), SCREEN.toInt(), android.graphics.Bitmap.Config.ARGB_8888)))
    }

    private fun root(activity: AcceptActivity): SemanticsNode {
        val composeView = activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as androidx.compose.ui.platform.ComposeView
        return (composeView.getChildAt(0) as androidx.compose.ui.node.RootForTest).semanticsOwner.unmergedRootSemanticsNode
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
    private fun text(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }

    /**
     * Every text of the calculation card that lies fully in [band] (y, px; laid-out bounds, not clipped by the
     * scrolling area) is inside the circle. Labels that fill their row (weight 1) are checked on their left edge,
     * everything else on both edges.
     */
    private fun assertInsideTheCircle(activity: AcceptActivity, band: ClosedFloatingPointRange<Float>, where: String): Int {
        val nodes = all(root(activity))
        val card = nodes.mapNotNull { n -> text(n)?.let { Triple(it, Rect(n.positionInRoot, n.size.toSize()), n) } }
            .filter { (t, _, _) -> t in FILLING_LABELS || ROW_VALUE.matches(t) || t.startsWith("IC:") || t.startsWith("IOB danach") || t == "▲" }
        var checked = 0
        val values = ArrayList<Rect>()
        val labels = ArrayList<Triple<String, Rect, SemanticsNode>>()
        card.forEach { (t, b, n) ->
            if (b.top < band.start || b.bottom > band.endInclusive) return@forEach
            val (left, right) = chord(b)
            assertWithMessage("$where: left of \"$t\" $b vs circle $left..$right").that(b.left).isAtLeast(left - 0.5f)
            if (t !in FILLING_LABELS) assertWithMessage("$where: right of \"$t\" $b vs circle $left..$right").that(b.right).isAtMost(right + 0.5f)
            if (ROW_VALUE.matches(t)) values += b
            else if (t in FILLING_LABELS) labels += Triple(t, b, n)
            checked++
        }
        // label and value of a row never touch: at least the 8 dp gap from the label's ink to the value
        labels.forEach { (t, l, n) ->
            val v = values.firstOrNull { abs(it.center.y - l.center.y) < 2f } ?: return@forEach
            val ink = inkWidth(n)
            assertWithMessage("$where: gap \"$t\" ${l.left}+$ink .. value ${v.left}").that(v.left - (l.left + ink)).isAtLeast(8 * DENSITY - 1f)
            gapChecks++
        }
        return checked
    }

    /** The drawn width of a label's single line, from its own text layout, in px. */
    private fun inkWidth(n: SemanticsNode): Float {
        val layouts = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
        n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        return layouts.first().getLineRight(0)
    }

    /** The circle's x range at the row's narrower edge. */
    private fun chord(b: Rect): Pair<Float, Float> {
        val r = SCREEN / 2f
        val dy = max(abs(b.top - r), abs(b.bottom - r))
        val half = if (dy >= r) 0f else sqrt(r * r - dy * dy)
        return (r - half) to (r + half)
    }

    @Test
    fun `the opened calculation card stays inside the round screen while it scrolls`() {
        val activity = open()
        val nodes = all(root(activity))
        val header = nodes.first { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && all(n).any { text(it) == "Berechnung" } }
        header.config[SemanticsActions.OnClick].action!!.invoke()
        settle(activity)

        val scroller = all(root(activity)).first { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }
        val viewport = scroller.boundsInRoot
        val range = scroller.config[SemanticsProperties.VerticalScrollAxisRange]
        assertThat(range.maxValue()).isGreaterThan(0f)
        // the reviewer's case: the "IC: 13,0 | ISF: 2,5" line right after opening the card
        val ic = all(root(activity)).first { text(it)?.startsWith("IC:") == true }.let { Rect(it.positionInRoot, it.size.toSize()) }
        assertThat(ic.bottom).isAtMost(viewport.bottom)
        val (icLeft, _) = chord(ic)
        assertWithMessage("IC line $ic, circle from $icLeft").that(ic.left).isAtLeast(icLeft)

        // every row that is fully in the scrolling area and not in its outermost 28 dp at the top or 6 dp at the
        // bottom, at every 20 px of scroll. Only there the circle is too narrow for the longest row, "Zwischensumme
        // +2,81 IE", even pinched to its one-line width plus the 8 dp gap (the inset never breaks a line).
        val band = (28 * DENSITY)..(viewport.bottom - 6 * DENSITY)
        var checked = assertInsideTheCircle(activity, band, "scroll 0")
        var scrolled = 0f
        while (scrolled < range.maxValue()) {
            val s = all(root(activity)).first { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }
            s.config[SemanticsActions.ScrollBy].action!!.invoke(0f, STEP)
            settle(activity)
            scrolled += STEP
            checked += assertInsideTheCircle(activity, band, "scroll $scrolled")
        }
        assertThat(checked).isGreaterThan(40)
        assertThat(gapChecks).isGreaterThan(20)
    }

    private companion object {

        const val SCREEN = 454f
        const val DENSITY = 2f
        const val STEP = 20f
        /** The labels that fill their row up to the value (weight 1): their right edge is not ink. */
        val FILLING_LABELS = setOf("Berechnung", "BZ", "15'-Trend", "KH (30 g)", "Zwischensumme", "IOB", "Total")
        /** A row's value, "+0,40 IE" or "-0,40 IE" (KUSI IF05; "U" in English), not the centred values of the effect and timing cards. */
        val ROW_VALUE = Regex("[+\\-−]\\d+,\\d\\d (U|IE)")
    }
}
