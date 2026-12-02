package app.aaps.wear.kusi.confirm

import android.app.Application
import android.content.Intent
import android.os.Looper
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.aaps.wear.R
import app.aaps.wear.comm.DataLayerListenerServiceWear
import app.aaps.wear.interaction.actions.AcceptActivity
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * KUSI: watch confirm screen. The confirm screen opens and composes its first page with the values (bolus with
 * warnings, wizard), and without them as stock; which texts are composed is read from the semantics tree. The look,
 * the fit on the round screen and the tap need the watch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "de-rDE-w225dp-h225dp-round-xhdpi")
class KusiAcceptActivitySmokeTest {

    private val now = System.currentTimeMillis()

    private fun intent(actionKey: EventData, lines: List<Pair<String, String>>, inputs: KusiConfirmInputs?, wizardDetail: EventData.WizardDetail? = null) =
        Intent(RuntimeEnvironment.getApplication(), AcceptActivity::class.java).apply {
            putExtra(DataLayerListenerServiceWear.KEY_TITLE, "Behandlung")
            putExtra(DataLayerListenerServiceWear.KEY_MESSAGE, "")
            putExtra(DataLayerListenerServiceWear.KEY_ACTION_DATA, actionKey.serialize())
            putExtra(DataLayerListenerServiceWear.KEY_LINE_ROLES, lines.map { it.first }.toTypedArray())
            putExtra(DataLayerListenerServiceWear.KEY_LINE_TEXTS, lines.map { it.second }.toTypedArray())
            wizardDetail?.let { putExtra(DataLayerListenerServiceWear.KEY_WIZARD_DETAIL, Json.encodeToString(EventData.WizardDetail.serializer(), it)) }
            inputs?.let { putExtra(KusiConfirm.KEY_INPUTS, KusiConfirm.encode(it)) }
        }

    private fun open(intent: Intent): AcceptActivity {
        val activity = Robolectric.buildActivity(AcceptActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        // the Compose content is in place (a composition error would have thrown above)
        assertThat(activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)).isInstanceOf(androidx.compose.ui.platform.ComposeView::class.java)
        return activity
    }

    /** Every text the composed screen holds (the semantics tree; no Compose test library in :wear). */
    private fun texts(activity: AcceptActivity): List<String> {
        val composeView = activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as androidx.compose.ui.platform.ComposeView
        val root = composeView.getChildAt(0) as androidx.compose.ui.node.RootForTest
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
            n.children.forEach(::walk)
        }
        walk(root.semanticsOwner.unmergedRootSemanticsNode)
        return out
    }

    /** The first page's scrolling column (top, bottom) and the screen height, in px. */
    private fun scrollArea(activity: AcceptActivity): Triple<Float, Float, Int> {
        val composeView = activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as androidx.compose.ui.platform.ComposeView
        val root = composeView.getChildAt(0) as androidx.compose.ui.node.RootForTest
        var area: androidx.compose.ui.geometry.Rect? = null
        fun walk(n: SemanticsNode) {
            if (area == null && n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null) area = n.boundsInRoot
            n.children.forEach(::walk)
        }
        walk(root.semanticsOwner.unmergedRootSemanticsNode)
        return Triple(area?.top ?: -1f, area?.bottom ?: -1f, composeView.height)
    }

    @Test
    fun `the page dots never sit on a line of the first page`() {
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val bolus = open(intent(EventData.ActionBolusConfirmed(42L), listOf("BOLUS" to "Bolus: 4,50 U", "CARBS" to "KH: 20 g"), worried))
        val (top, bottom, height) = scrollArea(bolus)
        assertThat(bottom).isGreaterThan(0f)
        // the content ends (and scrolls) above the 12 dp dots with their 4 dp margin
        assertThat(bottom).isAtMost(height - 16 * density)
        // and starts (and scrolls) below the curved title "Behandlung"
        assertThat(top).isAtLeast(22 * density - 0.5f)
        assertThat(kusiCurvedTitleClearance(false).value).isEqualTo(0f)
        assertThat(kusiLinesTopPadding(false).value).isEqualTo(16f)
        assertThat(kusiPageDotsClearance(0, isError = false).value).isEqualTo(22f)
        assertThat(kusiPageDotsClearance(1, isError = false).value).isEqualTo(0f)
        assertThat(kusiPageDotsClearance(0, isError = true).value).isEqualTo(0f)
    }

    private fun string(id: Int) = RuntimeEnvironment.getApplication().getString(id)
    private val effectHeader get() = string(R.string.kusi_confirm_section_effect).uppercase()

    private val worried = KusiConfirmInputs(
        bolusId = 42L, kind = KusiConfirmInputs.KIND_BOLUS, insulin = 4.5, carbs = 20, requestedInsulin = 6.0, requestedCarbs = 20, unitsMgdl = false,
        now = now, bgMgdl = 65.0, bgTimestamp = now - 120_000L, deltaMgdl = -12.0, arrow = "↓", lowMarkMgdl = 70.0, isfMgdl = 45.0, ic = 13.0,
        iobNow = 1.2, cobNow = 12.0, secondsPerUnit = 40.0, insulinPeakMin = 55, lastBolusAt = now - 6 * 60_000L, lastBolusAmount = 1.0, maxBolus = 5.0
    )

    @Test
    fun `a bolus with warnings shows the master's lines, then warnings and effect`() {
        val activity = open(intent(EventData.ActionBolusConfirmed(42L), listOf("BOLUS" to "Bolus: 4,50 U", "CARBS" to "KH: 20 g"), worried))
        assertThat(activity.isFinishing).isFalse()
        val shown = texts(activity)
        // the master's lines first (unchanged), then the warning chip (low and falling: "TIEF · FÄLLT"), then the effect card
        val lines = shown.indexOf("KH: 20 g")
        val chip = shown.indexOfFirst { it.startsWith(string(R.string.kusi_confirm_w_low)) }
        val effect = shown.indexOf(effectHeader)
        assertThat(shown.indexOf("Bolus: 4,50 IE")).isAtLeast(0) // KUSI IF05: the phone's "U" reads "IE" on a German watch
        assertThat(listOf(shown.indexOf("Bolus: 4,50 IE"), lines, chip, effect)).isInStrictOrder()
    }

    @Test
    fun `values of another confirm are not shown, the stock lines are`() {
        val activity = open(intent(EventData.ActionBolusConfirmed(43L), listOf("BOLUS" to "Bolus: 4,50 U"), worried))
        assertThat(activity.isFinishing).isFalse()
        val shown = texts(activity)
        assertThat(shown).contains("Bolus: 4,50 IE") // KUSI IF05
        assertThat(shown.filter { it.startsWith(string(R.string.kusi_confirm_w_low)) }).isEmpty()
        assertThat(shown).containsNoneOf(effectHeader, string(R.string.kusi_confirm_section_timing).uppercase())
    }

    @Test
    fun `without values the screen is stock`() {
        val shown = texts(open(intent(EventData.ActionBolusConfirmed(42L), listOf("BOLUS" to "Bolus: 4,50 U"), null)))
        assertThat(shown).contains("Bolus: 4,50 IE") // KUSI IF05
        assertThat(shown).doesNotContain(effectHeader)
    }

    @Test
    fun `a wizard opens with its values`() {
        val wd = EventData.WizardDetail(
            totalInsulin = 2.0, unclampedInsulin = 2.0, carbs = 30, insulinFromBG = 0.0, insulinFromTrend = 0.0, insulinFromCOB = 0.0,
            insulinFromCarbs = 2.0, insulinFromBolusIOB = 0.0, insulinFromBasalIOB = 0.0, includeBolusIOB = true, includeBasalIOB = true,
            percentageCorrection = 100, cob = 0.0, tempTargetLabel = null, ic = 15.0, sens = 2.5, maxBolus = 10.0, bolusStep = 0.1
        )
        val inputs = worried.copy(bolusId = 77L, kind = KusiConfirmInputs.KIND_WIZARD, insulin = 2.0, carbs = 30, requestedInsulin = null, requestedCarbs = null, maxBolus = 10.0)
        val activity = open(intent(EventData.ActionWizardConfirmed(77L), listOf("BOLUS" to "Bolus: 2,00 U"), inputs, wd))
        assertThat(activity.isFinishing).isFalse()
        // the calculation page carries the effect card
        assertThat(texts(activity)).contains(effectHeader)
    }
}
