package app.aaps.kusi.calmhome.ui

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.Density
import app.aaps.kusi.calmhome.model.CalmStateMapper
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.TimeZone

/**
 * Review of steps 1–5: Calm home on the real phone. The app draws edge to edge, so the S24's 832 dp lose the status
 * bar (39 dp) and the navigation bar: gestures 17 dp → **776 dp**, three buttons 48 dp → **745 dp**. Every step-1 to
 * step-3 screen (and a suspended pod) at font 1,0 / 1,15 / 1,3 (2,0 is capped at 1,3), in English and German:
 *
 * - Insulin and Target are 56 dp (redesign, SCALE_REVIEW §5.4) and on the screen; More, the notes chip and Full AAPS are at least 48 dp;
 *   Full AAPS (left) and More (right) are one row under the buttons, whole on the screen, the notes chip between them;
 * - the middle (banner, hero, meta line, loop line) fits above the thumb zone without scrolling;
 * - no text is cut, drawn outside its box or broken inside a word ([ClipAudit]), except the URGENT banner's AAPS text,
 *   which gives way with "…" (or goes) under Calm home's consequence sentence (CalmFit); the loop line stays inside
 *   the middle (safety review m1);
 * - the full curve or its summary line in view on every screen; at font 1,0 the full curve, except on the fullest
 *   one: a pod fault with its URGENT banner and the two verbs of its row. There the banner's consequence and the hero
 *   keep their room and the summary line replaces the curve (CalmFit).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class CalmFitTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private data class Frame(val fixture: CalmFixtures.Fixture, val font: Float)

    private var frame by mutableStateOf<Frame?>(null)

    private val fonts = listOf(1f, 1.15f, 1.3f)

    /** -Pkusi.calmhome.renderDir=<dir>: the screens of [rendered] as PNGs */
    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it).apply { mkdirs() } }

    /** English: every screen at font 1,3; German: the fullest ones; the suspended pod at 1,0 and 1,3 */
    private fun rendered(locale: Locale, fr: Frame): Boolean = when {
        fr.fixture.name == "05d_pod_suspended" -> fr.font != 1.15f
        fr.font != 1.3f                        -> false
        locale.language == "de"                -> fr.fixture.name in setOf("03_urgent_low_night", "04_no_glucose_20min", "05_pod_fault")
        else                                   -> true
    }

    private fun save(name: String) {
        val dir = renderDir ?: return
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun dp(px: Float) = px / compose.density.density

    private fun SemanticsNode.allNodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.allNodes() }

    private fun node(tag: String): SemanticsNode? = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()

    /** top and bottom in dp, not clipped by a parent (so content scrolled out of the middle shows) */
    private fun SemanticsNode.top() = dp(positionInRoot.y)
    private fun SemanticsNode.bottom() = dp(positionInRoot.y + size.height)
    private fun SemanticsNode.height() = dp(size.height.toFloat())

    private fun clipped(): List<String> = ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())

    /** What is wrong on the frame shown now; the measures go to the log as one line */
    private fun check(where: String): List<String> {
        val bad = mutableListOf<String>()
        val root = dp(compose.onRoot().fetchSemanticsNode().size.height.toFloat())
        fun need(ok: Boolean, what: String) { if (!ok) bad += "$where: $what" }
        listOf(CalmTags.BTN_INSULIN, CalmTags.BTN_TARGET).forEach { tag ->
            node(tag)?.let {
                need(it.height() in 55f..57f, "$tag is ${it.height()} dp")
                need(it.bottom() <= root + 0.5f, "$tag ends at ${it.bottom()} of $root")
            }
        }
        val more = node(CalmTags.MORE)
        need(more != null && more.height() >= 47.5f && more.bottom() <= root + 0.5f, "More ${more?.height()} dp at ${more?.bottom()}")
        node(CalmTags.NOTES_CHIP)?.let { need(it.height() >= 47.5f && it.bottom() <= root + 0.5f, "notes chip ${it.height()} dp at ${it.bottom()}") }
        // distinct designs (29 Nov 2026): Full AAPS left and More right in the bottom row, under the buttons, whole on the
        // screen, the same height; the notes chip between them, nothing overlapping
        val full = node(CalmTags.FULL_AAPS_PILL)
        need(full != null && full.height() >= 47.5f && dp(full.size.width.toFloat()) >= 47.5f && full.top() >= 0f && full.bottom() <= root + 0.5f, "Full AAPS ${full?.height()} dp at ${full?.top()}..${full?.bottom()}")
        if (full != null && more != null) {
            need(kotlin.math.abs(full.top() - more.top()) < 0.5f && kotlin.math.abs(full.height() - more.height()) < 0.5f, "Full AAPS and More are not one row (${full.top()}/${more.top()})")
            need(full.boundsInRoot.right <= more.boundsInRoot.left, "Full AAPS overlaps More")
            node(CalmTags.BTN_TARGET)?.let { need(full.top() >= it.bottom() - 0.5f, "Full AAPS is not under the buttons") }
            node(CalmTags.NOTES_CHIP)?.let { n -> need(n.boundsInRoot.left >= full.boundsInRoot.right && n.boundsInRoot.right <= more.boundsInRoot.left, "the notes chip overlaps the pair") }
        }
        val middle = node(CalmTags.MIDDLE)!!
        val hero = node(CalmTags.HERO)!!
        need(hero.bottom() <= middle.bottom() + 0.5f, "the hero ends at ${hero.bottom()}, below the middle (${middle.bottom()}): it scrolls")
        node(CalmTags.BANNER)?.let { need(it.top() >= middle.top() - 0.5f && it.bottom() <= middle.bottom() + 0.5f, "the banner leaves the middle") }
        // safety review m1: the loop line (and the pump-now line) never scrolls out of the middle
        node(CalmTags.LOOP_LINE)?.let { need(it.bottom() <= middle.bottom() + 0.5f, "the loop line ends at ${it.bottom()}, below the middle (${middle.bottom()})") }
        node(CalmTags.FACTS_IOB)?.let { need(it.top() >= middle.bottom() - 0.5f, "the facts overlap the middle") }
        clipped().forEach { bad += "$where: $it" }
        val curve = node(CurveTags.PLOT)?.height() ?: 0f
        println(
            "CalmFit $where: screen ${"%.0f".format(root)} middle ${"%.0f".format(middle.height())} hero ${"%.0f".format(hero.height())}" +
                " banner ${node(CalmTags.BANNER)?.height()?.let { "%.0f".format(it) } ?: "-"} curve ${"%.0f".format(curve)}" +
                " more ${"%.0f".format(more?.height() ?: 0f)}"
        )
        return bad
    }

    private fun run(locale: Locale, label: String): Map<String, Float> {
        val fixtures = CalmFixtures.all(locale) + CalmFixtures.podSuspended(locale)
        val frames = fixtures.flatMap { f -> fonts.map { Frame(f, it) } }
        frame = frames.first()
        compose.setContent {
            val fr = frame!!
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fr.font)) {
                key(fr.fixture.name, fr.font) {
                    CalmHome(
                        state = CalmStateMapper.map(fr.fixture.input),
                        curve = fr.fixture.curve,
                        colors = CalmPalette.Dark,
                        format = CalmFormat(locale) { "14:00" },
                        callbacks = CalmFixtures.allCallbacks(mutableListOf()),
                        more = CalmFixtures.more(),
                        glance = CalmFixtures.GLANCE
                    )
                }
            }
        }
        val bad = mutableListOf<String>()
        val curves = mutableMapOf<String, Float>()
        frames.forEach { fr ->
            frame = fr
            compose.waitForIdle()
            val where = "$label ${fr.fixture.name} font ${fr.font}"
            bad += check(where)
            // C11: a full curve (value area at least 88 dp) or the one-line summary, never a squeezed band
            val plot = node(CurveTags.PLOT)?.height()
            val chrome = CurveMetrics.plotChrome(compose.density).value
            // C11 (fixer round): the summary counts only when it is in view inside the middle, not scrolled out of it
            val middle = node(CalmTags.MIDDLE)!!
            val summaryInView = node(CurveTags.SUMMARY)?.let { it.top() >= middle.top() - 0.5f && it.bottom() <= middle.bottom() + 0.5f } == true
            curves[where] = when {
                plot != null && plot - chrome >= CurveMetrics.VALUE_MIN.value - 0.5f -> plot
                summaryInView                                                          -> -1f
                else                                                                   -> 0f
            }
            if (rendered(locale, fr)) save("${label.replace(" ", "")}_${fr.fixture.name}_font${(fr.font * 100).toInt()}")
        }
        assertWithMessage("Calm home at $label").that(bad).isEmpty()
        return curves
    }

    /**
     * C11: every screen of [curves] shows the full curve (value area 88 dp or more) or its summary line (-1), never a
     * squeezed band. At font 1,0 the full curve is required, except on the screens of [except]; from 1,15 the summary
     * may replace it.
     */
    private fun assertCurves(curves: Map<String, Float>, except: (String) -> Boolean = { false }) {
        val missing = curves.filter { (where, h) -> (h == 0f && !noRoom(where)) || (h < 0f && where.endsWith("font 1.0") && !except(where)) }.keys
        assertWithMessage("screens without the full curve (or, from font 1,15, the summary)").that(missing).isEmpty()
    }

    /**
     * Deviation from C11's accept line (DESIGN_AND_PLAN §11.5, §11.6): the pod fault with its URGENT banner (title,
     * consequence, AAPS text) and the two-verb row leaves the middle short of the full curve even at font 1,0. There
     * the summary line replaces the curve; it must be in view (fixer round: "summary present", never "anything goes"),
     * and the banner, the row and the hero keep their room.
     */
    private val fullest: (String) -> Boolean = { "05_pod_fault" in it }

    /**
     * The one frame without curve and summary (DESIGN_AND_PLAN §11.6, for the owner): the pod fault at 745 dp and
     * font 1,3. Row 1, the banner's title and consequence, the hero (at its floor) and the row with "Change the pod",
     * the pen line and both verbs fill the screen; the summary line would need about 40 dp more.
     */
    private fun noRoom(where: String) = "05_pod_fault" in where && "745 dp" in where && where.endsWith("font 1.3")

    @Test
    fun `gesture navigation 776 dp - everything fits, the curve is there`() {
        assertCurves(run(Locale.ENGLISH, "776 dp"), fullest)
    }

    @Test
    @Config(qualifiers = "de-w384dp-h776dp-xhdpi")
    fun `gesture navigation 776 dp in German`() {
        assertCurves(run(Locale.GERMAN, "776 dp de"), fullest)
    }

    @Test
    @Config(qualifiers = "w384dp-h745dp-xhdpi")
    fun `three-button navigation 745 dp - everything fits, the curve is there`() {
        assertCurves(run(Locale.ENGLISH, "745 dp"), fullest)
    }

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `three-button navigation 745 dp in German`() {
        assertCurves(run(Locale.GERMAN, "745 dp de"), fullest)
    }

    // C20 (compliance, fixer round): a narrower phone, as a larger display size makes the S24
    @Test
    @Config(qualifiers = "w360dp-h776dp-xhdpi")
    fun `a narrower phone 360 dp - everything fits, nothing cut`() {
        assertCurves(run(Locale.ENGLISH, "360 dp"), fullest)
    }

    @Test
    @Config(qualifiers = "de-w360dp-h776dp-xhdpi")
    fun `a narrower phone 360 dp in German`() {
        assertCurves(run(Locale.GERMAN, "360 dp de"), fullest)
    }
}
