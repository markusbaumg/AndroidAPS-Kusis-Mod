package app.aaps.kusi.calmhome.ui.wizard

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.ui.AppTextTheme
import app.aaps.kusi.calmhome.ui.CalmColors
import app.aaps.kusi.calmhome.ui.CalmFixtures
import app.aaps.kusi.calmhome.ui.CalmFormat
import app.aaps.kusi.calmhome.ui.CalmHome
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.ClipAudit
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.insulin.FlowTags
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The calm wizard's renders (docs/kusi/insulin-flow/calm-wizard/renders, CALM_WIZARD_SPEC.md §19): the RENDER-ONLY
 * prototype of the winner (A "Zwei Schritte") and the two alternatives (B one sheet with tabs, C the tape), drawn over
 * the real Calm home, against the same synthetic AAPS as the insulin flow's renders ([RenderInsulinBackend], profile
 * "Generic ABC": IC 10, ISF 2,5, target 5,5, max bolus 6,00, max carbs 48 g, pod step 0,05), German, at the S24's 384 ×
 * 776 dp (gesture navigation) and 745 dp (three buttons, the tightest case). Sets: A dark, light and night at font 1,0,
 * A dark at font 1,3 (the owner's setting) on 776 and 745 dp; B and C dark at 1,0 and 1,3.
 *
 * Every frame is a clip audit ([ClipAudit]). In every step-2 frame the hero, the bar, the chips and the primary are on
 * screen without scrolling. With `-Pkusi.calmhome.renderDir=<dir>` each frame is written as
 * `<dir>/calm_wizard/<set>_<nn>_<state>.png` plus one `index_<set>.txt` line per frame. Synthetic data only, no device;
 * nothing here doses and nothing here is wired into the live flow.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "de-rDE-w384dp-h776dp-xhdpi")
class CalmWizardRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it, "calm_wizard").apply { mkdirs() } }

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    // ------------------------------------------------------------------------------------------------ the story

    private val calm = CalmWizardFixtures.calm
    private val correction = CalmWizardFixtures.correction
    private val limit = CalmWizardFixtures.limit
    private val low = CalmWizardFixtures.low
    private val fallingFast = CalmWizardFixtures.fallingFast

    // ------------------------------------------------------------------------------------------------ the sets

    private enum class Theme { DARK, LIGHT, NIGHT }

    private data class Set(val name: String, val theme: Theme, val font: Float) {

        val colors: CalmColors
            get() = when (theme) {
                Theme.DARK  -> CalmPalette.Dark
                Theme.LIGHT -> CalmPalette.Light
                Theme.NIGHT -> CalmPalette.pick(appDark = false, darkAtNight = true, hourOfDay = 3)
            }
        val now: Long get() = if (theme == Theme.NIGHT) CalmFixtures.at(3, 12) else CalmFixtures.at(14, 32)
    }

    private data class Frame(val story: CalmWizardFixtures.Story, val carbsForCalculator: Int, val view: CalmWizardView)

    private var set by mutableStateOf(Set("", Theme.DARK, 1f))
    private var frameState by mutableStateOf<Frame?>(null)

    private fun format() = CalmFormat(Locale.GERMANY) { t -> SimpleDateFormat("HH:mm", Locale.GERMANY).apply { timeZone = CalmFixtures.ZONE }.format(Date(t)) }

    private fun setUp() {
        compose.setContent {
            val f = frameState ?: return@setContent
            val d = LocalDensity.current
            val now = set.now
            val homeInput = CalmWizardFixtures.input(f.story, now)
            val state = CalmStateMapper.map(homeInput)
            AppTextTheme {
                CompositionLocalProvider(LocalDensity provides Density(d.density, set.font)) {
                    Box(Modifier.fillMaxSize()) {
                        // the real Calm home behind the sheet (dimmed by the sheet's scrim)
                        CalmHome(state = state, curve = CalmWizardFixtures.curve(f.story, now), colors = set.colors, format = format(), callbacks = CalmFixtures.allCallbacks(mutableListOf()))
                        CompositionLocalProvider(LocalCalmColors provides set.colors, LocalCalmFormat provides format()) {
                            CalmWizardSheet(state = state, wiz = CalmWizardFixtures.wizard(compose.activity, f.story, f.carbsForCalculator, now), view = f.view, quick = CalmWizardFixtures.quick(f.story))
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ frames and checks

    private val bad = mutableListOf<String>()
    private val index = StringBuilder()
    private var frameNo = 0

    private fun exists(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun fullyVisible(tag: String): Boolean {
        val n = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return false
        val shown = n.boundsInWindow
        return n.size.height > 0 && shown.height >= n.size.height - 1f && shown.width >= n.size.width - 1f && clearOfChevron(n.boundsInWindow.bottom)
    }

    private fun onScreen(tag: String): Boolean {
        val n = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return false
        return n.size.height > 0 && n.boundsInWindow.height >= n.size.height - 1f
    }

    private fun clearOfChevron(bottom: Float): Boolean {
        val chevron = compose.onAllNodesWithTag(FlowTags.MORE_BELOW, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return true
        return bottom <= chevron.boundsInWindow.top + 1f
    }

    private fun enabled(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.Disabled) == null

    private fun height(tag: String): Float = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.size?.height?.toFloat() ?: 0f

    private var opened = false

    private fun show(story: CalmWizardFixtures.Story, carbsForCalculator: Int, view: CalmWizardView) {
        frameState = Frame(story, carbsForCalculator, view)
        compose.waitForIdle()
        if (!opened) {
            compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
            compose.waitForIdle()
            opened = true
        }
    }

    private fun frame(name: String, what: String) {
        compose.waitForIdle()
        val file = "${set.name}_%02d_$name".format(++frameNo)
        ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).forEach { bad += "$file: $it" }
        val view = frameState!!.view
        val stepTwo = view.mode != null || view.variant == CalmWizardVariant.ONE_SHEET
        // nothing in step 2 is a keypad unless "Genau" opened it
        if (view.exactText == null && exists(FlowTags.KEY_PREFIX + "1")) bad += "$file: a keypad without Genau"
        if (stepTwo && !view.details && view.exactText == null) {
            // the answer, the control, the chips and the links (Nur KH is the way to carbs without insulin in a low, T3)
            listOf(WizardTags.HERO, if (view.variant == CalmWizardVariant.BAND) WizardTags.TAPE else WizardTags.BAR, WizardTags.LINKS).forEach {
                if (!fullyVisible(it)) bad += "$file: $it is not on screen without scrolling"
            }
            // the primary sits in the fixed dock, under the scrolling middle
            if (!onScreen(WizardTags.PRIMARY)) bad += "$file: the primary is not on screen"
            val chip = SemanticsMatcher("a chip") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(WizardTags.CHIP_PREFIX) == true }
            compose.onAllNodes(chip, useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
                val b = n.boundsInWindow
                if (b.height < n.size.height - 1f || !clearOfChevron(b.bottom)) bad += "$file: a chip is not on screen without scrolling"
            }
            // the biggest number on the sheet is always insulin: the hero's numeral is taller than the grams
            if (exists(WizardTags.GRAMS) && height(WizardTags.HERO_NUMBER) <= height(WizardTags.GRAMS) * 0.9f) bad += "$file: the grams outrank the insulin hero"
        }
        renderDir?.let { dir ->
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            FileOutputStream(File(dir, "$file.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            index.append("$file.png\t$what\n")
        }
    }

    private fun begin(s: Set) {
        set = s
        setUp()
    }

    private fun finish() {
        renderDir?.let { File(it, "index_${set.name}.txt").writeText(index.toString()) }
        assertWithMessage("calm wizard renders, ${set.name}").that(bad).isEmpty()
    }

    private val carbs = WizardMode.CARBS
    private val insulin = WizardMode.INSULIN

    // ------------------------------------------------------------------------------------------------ A, the winner

    private fun runA(s: Set, all: Boolean = true) {
        begin(s)
        val a = CalmWizardVariant.STEPS
        show(calm, 0, CalmWizardView(a))
        frame("s0_open", "S0 on open at 7,4 ↗ with 1,25 active: one question, two equal tiles (Kohlenhydrate in Gramm, Insulin in IE), no pre-selection; \"AAPS jetzt, ohne KH: kein Insulin nötig\"; the facts line (glucose, active insulin, last bolus); Pen-Dosis and the full AAPS calculator one tap away")
        if (exists(WizardTags.PRIMARY)) bad += "${s.name} s0: a primary on S0 (choosing a tile is the step)"
        show(correction, 0, CalmWizardView(a))
        frame("s0_correction_11_8", "S0 at 11,8: the line is the one-tap way to \"Korrektur 1,25 IE prüfen\" (the calculator with 0 g, never a fixed amount, X2)")
        if (!exists(WizardTags.CORRECTION)) bad += "${s.name} s0_correction: no correction row"

        show(calm, 0, CalmWizardView(a, carbs, 0))
        frame("carbs_open_0g", "Carbs step on open (the long press opens it directly, §16): no keypad, the chip row and the value bar; the hero waits (\"–\"), \"Menge wählen\" is off")
        show(calm, 45, CalmWizardView(a, carbs, 45))
        frame("carbs_45g_chip", "45 g by one tap on the chip: AAPS's answer 4,00 IE is the hero (blue, the drop, IE), two reasons (+4,50 KH · −1,25 aktiv) and \"Warum ›\"; the grams in neutral ink; \"4,00 IE prüfen\"")
        if (!enabled(WizardTags.PRIMARY)) bad += "${s.name} carbs_45g: the primary is off"
        show(calm, 45, CalmWizardView(a, carbs, 42, editing = true, settled = false))
        frame("carbs_editing_42g", "Dragging the bar 45 → 42 g (finger on: the track edge and grip light up in the mode ink, white for carbs, blue for insulin): the hero dims to \"rechnet …\" until the value settles (I5), the primary says \"Loslassen, dann prüfen\" and is off (X5)")
        if (enabled(WizardTags.PRIMARY)) bad += "${s.name} carbs_editing: the primary is on while the finger is on the bar"
        show(calm, 42, CalmWizardView(a, carbs, 42))
        frame("carbs_settled_42g", "42 g settled: AAPS's answer 3,70 IE, \"3,70 IE prüfen\" on; no chip selected (the bar moved off 45)")
        show(calm, 48, CalmWizardView(a, carbs, 48))
        frame("carbs_at_max_48g", "At max carbs 48 g: the wall's amber end cap and words \"Stopp: AAPS nimmt höchstens 48 g auf einmal\" (X6: never reads as covered), \"für 48 g, das Maximum\", + off, the 60 g chip off \"über Max.\"")
        if (!exists(WizardTags.WALL)) bad += "${s.name} carbs_at_max: no wall words"
        if (all) {
            show(limit, 48, CalmWizardView(a, carbs, 48))
            frame("carbs_limit_cut_48g", "48 g at 9,6: AAPS cut 6,25 to the max bolus 6,00: the GRENZE chip and \"gekappt von 6,25 IE\" on the hero")
        }

        show(calm, 0, CalmWizardView(a, insulin, 0))
        frame("insulin_open_0", "Insulin step on open: the chips are today's quick amounts 0,50 / 1,00 IE (X1), the bar for any other amount; \"Rechner jetzt: kein Insulin\" stays under the hero")
        show(calm, 0, CalmWizardView(a, insulin, 20))
        frame("insulin_1_00_chip", "1,00 IE by the chip: the hero is your own amount, blue with the drop, two decimals; one slot of six filled (the magnitude cue: 0,50 and 5,00 never look alike); \"1,00 IE prüfen\" (Quick semantics)")
        show(calm, 0, CalmWizardView(a, insulin, 27, editing = true, settled = false))
        frame("insulin_editing_1_35", "Dragging to 1,35 IE: the hero follows the bar (it is your number), the primary waits for the lift (\"Loslassen, dann prüfen\")")
        if (all) {
            show(calm, 0, CalmWizardView(a, insulin, 100))
            frame("insulin_near_max_5_00", "5,00 IE: five slots of six filled, amber from 80 % of the max bolus with \"nahe deinem Max-Bolus\" (the watch's NEAR MAX), the gauge line amber")
        }
        show(calm, 0, CalmWizardView(a, insulin, 120))
        frame("insulin_at_max_6_00", "At the max bolus 6,00 IE: the wall \"Stopp: dein Max-Bolus ist 6,00 IE.\", + off, all slots amber")
        if (!exists(WizardTags.WALL)) bad += "${s.name} insulin_at_max: no wall words"
        if (all) {
            show(fallingFast, 0, CalmWizardView(a, insulin, 0))
            frame("insulin_chips_off_falling_fast", "Glucose falling fast: the quick chips are off with today's words (\"Schnellmengen aus: Glukose fällt schnell\"), never hidden; the bar still sets an own amount")
            if (!exists(WizardTags.CHIPS_OFF)) bad += "${s.name} chips_off: no reason"
        }

        show(low, 0, CalmWizardView(a))
        frame("s0_low", "S0 at 3,6 ↘: the red line on top (a warning, never a lock); both tiles open")
        show(low, 15, CalmWizardView(a, carbs, 15))
        frame("carbs_low_15g", "15 g in a low: the red line \"Der Rechner berücksichtigt es\", AAPS's answer 0,45 IE, \"0,45 IE prüfen\" stays on (no lock); \"Nur KH\" records the 15 g without insulin (T3)")
        if (!exists(FlowTags.LOW_WARNING)) bad += "${s.name} carbs_low: no low warning"
        if (!enabled(WizardTags.PRIMARY)) bad += "${s.name} carbs_low: a low locked the primary"
        show(low, 0, CalmWizardView(a, insulin, 10))
        frame("insulin_low_0_50", "0,50 IE in a low: the red line \"Diese Menge berücksichtigt es nicht\", the calculator's answer still under the hero; nothing locked")
        if (!exists(FlowTags.LOW_WARNING)) bad += "${s.name} insulin_low: no low warning"

        if (all) {
            show(calm, 45, CalmWizardView(a, carbs, 45, details = true))
            frame("carbs_details_45g", "Details (from \"Warum ›\" or Details): what AAPS counts in words (glucose, trend, active insulin and carbs, TT, percentage, correction, eating time) and the calculator's own parts; \"Ganzer AAPS-Rechner ›\" is the stock calculator, unchanged")
            show(calm, 42, CalmWizardView(a, carbs, 42, exactText = "42"))
            frame("carbs_exact_42g", "\"Genau\": the existing Calm keypad for an exact value, in place of the bar; \"Zurück zur Leiste\"")
        }
        finish()
    }

    // ------------------------------------------------------------------------------------------------ B and C

    private fun runBC(s: Set) {
        begin(s)
        val b = CalmWizardVariant.ONE_SHEET
        show(calm, 0, CalmWizardView(b, carbs, 0))
        frame("B_carbs_open_0g", "B \"Ein Blatt\": one sheet with two tabs, opens on carbs (setting \"Öffnen mit\"), the AAPS line above the hero while 0 g; no S0")
        show(calm, 45, CalmWizardView(b, carbs, 45))
        frame("B_carbs_45g", "B with 45 g: the same hero, bar and chips as A; the tabs stay on top")
        show(calm, 0, CalmWizardView(b, insulin, 20))
        frame("B_insulin_1_00", "B on the Insulin tab with the 1,00 chip: a tab switch reset the value (I6)")
        show(low, 15, CalmWizardView(b, carbs, 15))
        frame("B_carbs_low_15g", "B in a low with 15 g: the red line, nothing locked")

        val c = CalmWizardVariant.BAND
        show(calm, 45, CalmWizardView(c, carbs, 45))
        frame("C_carbs_45g", "C \"Band\": A's two steps with the tape under a fixed needle (12 dp a step, a long tick every 5 g, numbers every 10 g)")
        show(calm, 45, CalmWizardView(c, carbs, 42, editing = true, settled = false))
        frame("C_carbs_editing_42g", "C while dragging: the tape follows the finger (left = more); the hero dims as in A")
        show(calm, 0, CalmWizardView(c, insulin, 10))
        frame("C_insulin_0_50", "C in insulin with 0,50 IE: the tape in 0,05 steps, a long tick every 0,25, half a slot filled (R3)")
        show(calm, 0, CalmWizardView(c, insulin, 120))
        frame("C_insulin_at_max_6_00", "C at the max bolus: the tape hatched past the wall, the wall words, all slots amber")
        finish()
    }

    @Test
    fun `A 776 dp German dark font 1,0`() = runA(Set("A_776_de_dark_f100", Theme.DARK, 1f))

    @Test
    fun `A 776 dp German light font 1,0`() = runA(Set("A_776_de_light_f100", Theme.LIGHT, 1f))

    @Test
    fun `A 776 dp German dark font 1,3`() = runA(Set("A_776_de_dark_f130", Theme.DARK, 1.3f))

    @Test
    @Config(qualifiers = "de-rDE-w384dp-h745dp-xhdpi")
    fun `A 745 dp German dark font 1,3`() = runA(Set("A_745_de_dark_f130", Theme.DARK, 1.3f))

    @Test
    fun `A 776 dp German night font 1,0`() = runA(Set("A_776_de_night_f100", Theme.NIGHT, 1f), all = false)

    @Test
    fun `B and C 776 dp German dark font 1,0`() = runBC(Set("BC_776_de_dark_f100", Theme.DARK, 1f))

    @Test
    fun `B and C 776 dp German dark font 1,3`() = runBC(Set("BC_776_de_dark_f130", Theme.DARK, 1.3f))
}
