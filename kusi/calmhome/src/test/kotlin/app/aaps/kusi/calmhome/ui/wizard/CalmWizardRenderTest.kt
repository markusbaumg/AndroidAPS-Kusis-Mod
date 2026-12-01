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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.wizard.WizardMode
import app.aaps.kusi.calmhome.ui.AppTextTheme
import app.aaps.kusi.calmhome.ui.CalmColors
import app.aaps.kusi.calmhome.ui.CalmFixtures
import app.aaps.kusi.calmhome.ui.CalmFormat
import app.aaps.kusi.calmhome.ui.CalmHome
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.CalmTags
import app.aaps.kusi.calmhome.ui.CurveTags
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

    /** [b] B calm: the calculator in the phone's convention ([CalmWizardFixtures.wizardB]); [resultStory] the story its result is from */
    private data class Frame(
        val story: CalmWizardFixtures.Story,
        val carbsForCalculator: Int,
        val view: CalmWizardView,
        val b: Boolean = false,
        val resultStory: CalmWizardFixtures.Story? = null
    )

    private var set by mutableStateOf(Set("", Theme.DARK, 1f))
    private var frameState by mutableStateOf<Frame?>(null)

    /** B calm's number type: the sheet's own, or one option of the typography compare (§23.30) */
    private var type by mutableStateOf(SheetBType.CALM)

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
                        CompositionLocalProvider(LocalCalmColors provides set.colors, LocalCalmFormat provides format(), LocalSheetBType provides type) {
                            val wiz = if (f.b) CalmWizardFixtures.wizardB(compose.activity, f.resultStory ?: f.story, f.carbsForCalculator, now)
                            else CalmWizardFixtures.wizard(compose.activity, f.story, f.carbsForCalculator, now)
                            CalmWizardSheet(state = state, wiz = wiz, view = f.view, quick = CalmWizardFixtures.quick(f.story))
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

    private fun show(story: CalmWizardFixtures.Story, carbsForCalculator: Int, view: CalmWizardView, b: Boolean = false, resultStory: CalmWizardFixtures.Story? = null) {
        frameState = Frame(story, carbsForCalculator, view, b, resultStory)
        compose.waitForIdle()
        if (!opened) {
            compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
            compose.waitForIdle()
            opened = true
        }
    }

    private fun frame(name: String, what: String, number: String? = null) {
        compose.waitForIdle()
        val file = if (number != null) "${set.name}_${number}_$name" else "${set.name}_%02d_$name".format(++frameNo)
        ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).forEach { bad += "$file: $it" }
        val view = frameState!!.view
        val stepTwo = view.mode != null && view.variant != CalmWizardVariant.ONE_SHEET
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
        bAudit?.let { e ->
            val r = SheetBAudit.audit(
                compose.onRoot(useUnmergedTree = true).fetchSemanticsNode(), view, e, heroBottom, capsuleBottom, belowHeroTop, compose.density.density,
                screenHeightDp(), set.font, heroTop
            )
            r.findings.forEach { bad += "$file: $it" }
            r.measure?.let { m ->
                measures.append(
                    "$file\ttop ${m.sheetTop} (${m.kind}, calm ${m.calmTop})\telements ${m.elements}\tboxes ${m.boxes}\thero $heroTop..$heroBottom capsule $capsuleBottom below $belowHeroTop" +
                        "\tnumber ${spanDp(WizardTags.EL_NUMBER)}${if (e.calm) "\tcalm" else ""}\n"
                )
                typeMeasures?.append(typeLine(file))
                if (view.page == app.aaps.kusi.calmhome.model.wizard.SheetBPage.MAIN && m.kind == app.aaps.kusi.calmhome.model.wizard.SheetBGeometry.Kind.CALM)
                    mainTops.getOrPut(Triple(heroBottom, capsuleBottom, belowHeroTop)) { mutableListOf() } += m.sheetTop
            }
            bAudit = null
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
        if (measures.isNotEmpty()) renderDir?.let { File(it, "measures_${set.name}.txt").writeText(measures.toString()) }
        // §23.5: one calm top for the whole set (the sheet never changes height between states that fit)
        // (one home, one top: Calm home's hero differs between a calm value, a high, a low and an old value, the sheet's content never moves it)
        mainTops.forEach { (home, tops) -> if (tops.max() - tops.min() >= 1f) bad += "${set.name}: the calm sheet top changes between frames over the same home $home: ${tops.distinct()}" }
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

    // ------------------------------------------------------------------------------------------------ B calm (§23.15)

    private val measures = StringBuilder()
    private val mainTops = linkedMapOf<Triple<Float, Float, Float?>, MutableList<Float>>()
    private var bAudit: SheetBAudit.Expect? = null
    private var heroBottom = 0f
    private var capsuleBottom = 0f
    private var belowHeroTop: Float? = null
    private var heroTop: Float? = null
    private var session = 0

    private fun screenHeightDp(): Float = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().size.height / compose.density.density

    private fun bottomDp(tag: String): Float? = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let {
        (it.positionInWindow.y + it.size.height) / compose.density.density
    }

    private fun homeBlocksBelow(heroBottom: Float): Float? = listOf(CurveTags.PLOT, CurveTags.SUMMARY, CalmTags.LOOP_LINE).mapNotNull { tag ->
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.positionInWindow?.y?.div(compose.density.density)
    }.filter { it >= heroBottom - 0.5f }.minOrNull()

    /** One B frame: Calm home behind it is measured (§23.5: the hero's and the capsule's bottoms), then the sheet is placed */
    private fun showB(story: CalmWizardFixtures.Story, carbsForCalculator: Int, view: CalmWizardView, expect: SheetBAudit.Expect, resultStory: CalmWizardFixtures.Story? = null) {
        // every frame is its own open sheet (its placement grows only while it is open, §23.29 F3)
        val v = view.copy(session = ++session)
        show(story, carbsForCalculator, v, b = true, resultStory = resultStory)
        val hero = maxOf(bottomDp(CalmTags.HERO) ?: 0f, bottomDp(CalmTags.META) ?: 0f)
        val capsule = bottomDp(CalmTags.ROW1) ?: 0f
        // the hero's top: a content-height sheet may start in the empty band above it, never in it (§23.29 F6)
        val top = topDp(CalmTags.HERO)
        // the first of Calm home's blocks under the hero (the curve, its summary, the loop line)
        val below = homeBlocksBelow(hero)
        heroBottom = hero
        capsuleBottom = capsule
        belowHeroTop = below
        heroTop = top
        if (v.heroBottom != hero || v.capsuleBottom != capsule || v.belowHeroTop != below || v.heroTop != top) {
            frameState = Frame(story, carbsForCalculator, v.copy(heroBottom = hero, capsuleBottom = capsule, belowHeroTop = below, heroTop = top), b = true, resultStory = resultStory)
            compose.waitForIdle()
        }
        bAudit = expect
    }

    private fun topDp(tag: String): Float? = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let {
        it.positionInWindow.y / compose.density.density
    }

    /** "top..bottom" of [tag] in dp, or "-" */
    private fun spanDp(tag: String): String = topDp(tag)?.let { t -> "%.1f..%.1f".format(Locale.ROOT, t, bottomDp(tag)) } ?: "-"

    /** the first line's baseline of the text tagged [tag], in dp from the window's top */
    private fun baselineDp(tag: String): String {
        val n = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return "-"
        val out = mutableListOf<TextLayoutResult>()
        if (n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out) != true || out.isEmpty()) return "-"
        return "%.1f".format(Locale.ROOT, (n.positionInWindow.y + out.first().firstBaseline) / compose.density.density)
    }

    /** §23.30: where the number element's parts sit (dp), for the compare sheets' crops and their measured air */
    private var typeMeasures: StringBuilder? = null

    private fun typeLine(file: String): String =
        "$file\tsheet ${topDp(FlowTags.SHEET)?.let { "%.1f".format(Locale.ROOT, it) } ?: "-"}\tline ${spanDp(WizardTags.NUMBER_LINE)}" +
            "\thero ${spanDp(WizardTags.HERO_NUMBER)} base ${baselineDp(WizardTags.HERO_NUMBER)}\tgrams ${spanDp(WizardTags.GRAMS)} base ${baselineDp(WizardTags.GRAMS)}" +
            "\tquiet ${spanDp(WizardTags.QUIET)} base ${baselineDp(WizardTags.QUIET)}\tnumber ${spanDp(WizardTags.EL_NUMBER)}" +
            "\tcontrol ${spanDp(WizardTags.EL_CONTROL)}\tprimary ${spanDp(WizardTags.EL_PRIMARY)}\tcue ${spanDp(WizardTags.CUE)}\n"

    private fun bView(mode: app.aaps.kusi.calmhome.model.wizard.WizardMode, index: Int, editing: Boolean = false, settled: Boolean = true,
                      page: app.aaps.kusi.calmhome.model.wizard.SheetBPage = app.aaps.kusi.calmhome.model.wizard.SheetBPage.MAIN, exact: String? = null,
                      resultAt: Long? = null) = CalmWizardView(
        CalmWizardVariant.ONE_SHEET, mode, index, editing = editing, settled = settled, exactText = exact, page = page,
        entry = if (mode == insulin) app.aaps.kusi.calmhome.model.wizard.SheetBEntry.LONG_PRESS else app.aaps.kusi.calmhome.model.wizard.SheetBEntry.TAP,
        resultGlucoseAt = resultAt
    )

    private data class BFrame(
        val no: String, val name: String, val story: CalmWizardFixtures.Story, val carbs: Int, val view: CalmWizardView, val expect: SheetBAudit.Expect, val what: String,
        val resultStory: CalmWizardFixtures.Story? = null
    )

    private fun bFrames(now: Long): List<BFrame> {
        val main = app.aaps.kusi.calmhome.model.wizard.SheetBPage.MAIN
        val mehr = app.aaps.kusi.calmhome.model.wizard.SheetBPage.MEHR
        val details = app.aaps.kusi.calmhome.model.wizard.SheetBPage.DETAILS
        val exact = app.aaps.kusi.calmhome.model.wizard.SheetBPage.EXACT
        val calmE = SheetBAudit.Expect(calm = true)
        val none = SheetBAudit.Expect()
        return listOf(
            BFrame("01", "carbs_open_0g", calm, 0, bView(carbs, 0), calmE, "Tap on Insulin: the Kohlenhydrate tab, the calm state: five elements and one box (the primary). The sheet sits under the whole hero of Calm home; \"0 g → kein Insulin nötig\" and one quiet text that sums with units (0,76 IE Glukose − 1,25 IE aktiv = −0,49 IE) and keeps the last bolus; the bare bar: the gauge line, under it the start words 15 · 30 · 45 g, each at its value; \"Menge wählen\" off"),
            BFrame("02", "carbs_45g_word", calm, 45, bView(carbs, 45), calmE, "45 g by the start word: \"45 g → 💧 4,00 IE\", the sum \"4,50 IE Essen + 0,76 IE Glukose − 1,25 IE aktiv, gerundet\", the last bolus; \"4,00 IE prüfen\" (to today's confirm screen and the hold, nothing is given here)"),
            BFrame("03", "carbs_dragging_42g", calm, 45, bView(carbs, 42, editing = true, settled = false), SheetBAudit.Expect(pending = true), "Dragging 45 → 42 g: the IE slot is \"…\" (never the old 4,00), the quiet text keeps only the facts (whole, no dot at a line's end), the grip in the words' place and the 8 dp gauge in the mode ink, \"Loslassen, dann prüfen\" off on one line"),
            BFrame("04", "carbs_settled_42g", calm, 42, bView(carbs, 42), calmE, "42 g settled: AAPS's answer for exactly 42 g, 3,70 IE, with its sum; the start words back under the gauge (none chosen: the bar moved off 45)"),
            BFrame("05", "carbs_wall_48g", calm, 48, bView(carbs, 48), SheetBAudit.Expect(wall = true), "At max carbs 48 g: the amber end cap and the words \"Stopp: AAPS nimmt höchstens 48 g auf einmal.\"; + off; 4,30 IE"),
            BFrame("06", "carbs_capped_48g", limit, 48, bView(carbs, 48), SheetBAudit.Expect(wall = true), "48 g at 9,6: the sum \"… = 6,24 IE, gekappt auf 6,00 IE (Max-Bolus)\" in amber; the number is AAPS's 6,00 IE; the carbs wall words"),
            BFrame("07", "carbs_0g_correction", correction, 0, bView(carbs, 0), calmE, "0 g at 11,8: \"💧 Korrektur 1,25 IE\" in words (the primary stays \"Menge wählen\"; the correction is one row in Mehr, the calculator with 0 g)"),
            BFrame("08", "carbs_percent80_30g", CalmWizardFixtures.percent80, 30, bView(carbs, 30), none, "30 g at 80 %: \"(3,00 IE Essen + 0,76 IE Glukose) × 80 % − 1,25 IE aktiv, gerundet\" (the percentage on the scaled part only, as AAPS 4's BolusWizard), the amber hints line \"Rechner auf 80 %\""),
            BFrame("09", "carbs_iob_off_45g", CalmWizardFixtures.iobOff, 45, bView(carbs, 45), SheetBAudit.Expect(nearMax = true), "45 g with the IOB box off: 5,25 IE, near the 6,00 IE max bolus, so the amber \"Nahe deinem Max-Bolus (6,00 IE).\" shows on the carbs tab too (0,45 and 5,25 differ by more than their digits); the facts say \"1,25 IE aktiv, nicht gezählt\" in amber"),
            BFrame("10", "carbs_negative_iob_30g", CalmWizardFixtures.negativeIob, 30, bView(carbs, 30), calmE, "30 g with −0,40 IE active: \"+ 0,40 IE (aktiv −0,40 IE)\" in the sum, 4,15 IE"),
            BFrame("11", "insulin_open_0", calm, 0, bView(insulin, 0), calmE, "Long press on Insulin: the Insulin tab, \"💧 0,00 IE\" in quiet ink; \"Feste Menge, ohne Rechner · Rechner jetzt: kein Insulin\" and the facts (\"Letzter Bolus …\", as on the carbs tab) in one quiet text; six empty segments, under them today's quick amounts as one row \"0,50 IE · 1,00 IE\""),
            BFrame("12", "insulin_word_1_00", calm, 0, bView(insulin, 20), calmE, "1,00 IE by the start word: blue, two decimals, one segment of six filled (0,50 and 5,00 never look alike), the chosen word underlined in the row under the gauge (never over a segment); \"1,00 IE prüfen\" (Quick semantics)"),
            BFrame("13", "insulin_dragging_1_35", calm, 0, bView(insulin, 27, editing = true, settled = false), none, "Dragging to 1,35 IE: the number follows (it is your number), the grip, 1,35 segments, \"Loslassen, dann prüfen\" off"),
            BFrame("14", "insulin_near_max_5_00", calm, 0, bView(insulin, 100), none, "5,00 IE: five amber segments and \"Nahe deinem Max-Bolus (6,00 IE).\""),
            BFrame("15", "insulin_wall_6_00", calm, 0, bView(insulin, 120), SheetBAudit.Expect(wall = true), "At the max bolus: six amber segments, the end cap and \"Stopp: dein Max-Bolus ist 6,00 IE.\"; + off"),
            BFrame("16", "insulin_quick_off_falling_fast", fallingFast, 0, bView(insulin, 0), none, "6,8 ⇊: the amber cue \"Glukose fällt schnell\" as on the carbs tab; no start words and the helper \"Schnellmengen aus.\"; the bar still sets an own amount"),
            BFrame("17", "carbs_low_15g", low, 15, bView(carbs, 15), SheetBAudit.Expect(lowCarbs = true), "15 g at 3,6 ↘: the red card (a warning, never a lock); the grams and the strong \"Nur 15 g KH eintragen\" lead, the calculator's answer is quiet words \"Rechner: 0,45 IE\" with its sum; insulin is the first row of Mehr, two taps; where the card does not fit the calm air the sheet takes the content's height above the hero, the same on both tabs"),
            BFrame("18", "insulin_low_0_50", low, 0, bView(insulin, 10), SheetBAudit.Expect(lowInsulin = true), "0,50 IE at 3,6: the red card \"Diese Menge berücksichtigt es nicht\" with \"Kohlenhydrate eintragen ›\" (the whole card switches to the carbs tab, nothing is given); \"0,50 IE prüfen\" stays blue and on (no lock); the sheet's top is the carbs tab's"),
            BFrame("19", "carbs_low_while_open_before", CalmWizardFixtures.lowWhileOpenBefore, 45, bView(carbs, 45), calmE, "A low arrives while open, before: 45 g at 4,4: 2,80 IE, \"2,80 IE prüfen\""),
            BFrame("20p", "carbs_low_while_open_pending", CalmWizardFixtures.lowWhileOpenAfter, 45, bView(carbs, 45, resultAt = now - 6 * CalmWizardFixtures.MIN), SheetBAudit.Expect(pending = true, lowCarbs = true), "The new reading 3,8 is in, AAPS has not answered for it yet: the IE slot is \"…\" (never the 2,80 of 4,4); the red card; the button became \"Nur 45 g KH eintragen\" (800 ms lockout against a tap that meant the old button)", resultStory = CalmWizardFixtures.lowWhileOpenBefore),
            BFrame("20", "carbs_low_while_open_after", CalmWizardFixtures.lowWhileOpenAfter, 45, bView(carbs, 45), SheetBAudit.Expect(lowCarbs = true), "After: AAPS's answer for 3,8, 2,55 IE; \"Nur 45 g KH eintragen\" stays the strong button, insulin is Mehr's first row"),
            BFrame("21", "carbs_old_glucose_45g", CalmWizardFixtures.oldGlucose, 45, bView(carbs, 45), none, "Glucose 23 min old: the amber card \"Glukose 23 Min. alt: 7,4 um …\" (the reading's time) and \"Der Rechner braucht einen frischen Wert.\"; \"45 g → erst Glukose\" (no number); \"Fingerstich eingeben\"; Mehr starts with \"Kein Messgerät? Ohne Glukose rechnen\""),
            BFrame("22", "insulin_old_glucose", CalmWizardFixtures.oldGlucose, 0, bView(insulin, 0), none, "The Insulin tab with an old glucose: the amber title, \"Rechner jetzt: erst Glukose\"; your own amount needs no calculator"),
            BFrame("23", "mehr_carbs_45g", calm, 45, bView(carbs, 45, page = mehr), none, "⌃ Mehr at 45 g: full height under the capsule, the number element on top, then quiet text rows: So rechnet AAPS, Genau eingeben, Nur KH eintragen · 45 g, Anpassen, Pen-Dosis erfassen, Ganzer AAPS-Rechner; \"⌄ Zurück\""),
            BFrame("24", "details_carbs_45g", calm, 45, bView(carbs, 45, page = details), none, "So rechnet AAPS: the sum first (\"4,00 IE für 45 g\"), every term apart with its sub-line (\"Bolus 0,90 IE + Basal 0,35 IE\", every amount with IE), the exact rounding, the last bolus, what is counted and not; Anpassen and the full AAPS calculator"),
            BFrame("25", "genau_carbs_42g", calm, 42, bView(carbs, 42, page = exact, exact = "42"), none, "Genau eingeben: the grams are the field (caret, 8 dp before the g, underline), AAPS's 3,70 IE for 42 g next to it, the Calm keypad in place of the bar, \"0 bis 48 g\"; the sheet takes the keypad's height, its top above the hero (no empty band under the tabs)"),
            BFrame("26", "genau_insulin_1_35", calm, 0, bView(insulin, 27, page = exact, exact = "1,35"), none, "Genau on the Insulin tab: \"1,35 IE\" as the field, the keypad with the comma, \"0 bis 6,00 IE (dein Max-Bolus)\"; content height"),
            BFrame("27", "mehr_insulin", calm, 0, bView(insulin, 0, page = mehr), none, "⌃ Mehr on the Insulin tab: So rechnet AAPS, Genau eingeben (the keypad icon), Pen-Dosis erfassen (the pen), Ganzer AAPS-Rechner"),
            BFrame("28", "carbs_falling_fast_45g", fallingFast, 45, bView(carbs, 45), none, "45 g at 6,8 ⇊: 3,75 IE; the amber hints line \"Glukose fällt schnell, Trend nicht gezählt\"")
        )
    }

    private fun runB(s: Set, only: List<String>? = null) {
        begin(s)
        typeMeasures = StringBuilder()
        bFrames(s.now).filter { only == null || it.no in only }.forEach { f ->
            showB(f.story, f.carbs, f.view, f.expect, f.resultStory)
            frame(f.name, f.what, number = f.no)
        }
        renderDir?.let { File(it, "type_${s.name}.txt").writeText(typeMeasures.toString()) }
        finish()
    }

    /** the top of Mehr's first row (dp), or null when no Mehr row is shown */
    private fun mehrRowTopDp(): Float? {
        val row = SemanticsMatcher("a Mehr row") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(WizardTags.MEHR_ROW_PREFIX) == true }
        return compose.onAllNodes(row, useUnmergedTree = true).fetchSemanticsNodes().minOfOrNull { it.positionInWindow.y / compose.density.density }
    }

    /**
     * §23.30, the typography compare (renders/compare_B2_typography.webp shows frames 02, 12, 17 and 09): frames 02, 12,
     * 17, 09 and 23 (Mehr) in the options of [SheetBTypeOptions] ("heute" first), as `B2T_<option>_<set>_<nn>_<screen>.png`.
     * Without a render folder only "heute" and the chosen type run (the check, no pictures). Every frame gets the full B
     * audit, and with the chosen type the sheet's top, the number element's top and the bar's top (on Mehr: the first
     * row's top) are exactly those of "heute": the type never moves the sheet, its air, the bar or Mehr's rows (for the
     * other options a move is written to the measures as a finding).
     */
    private fun runTypeCompare(s: Set) {
        begin(s)
        typeMeasures = StringBuilder()
        val frames = bFrames(s.now).filter { it.no in listOf("02", "12", "17", "09", "23") }
        val options = if (renderDir != null) SheetBTypeOptions.ALL else SheetBTypeOptions.ALL.filter { it.first == "heute" || it.first == SheetBTypeOptions.CHOSEN }
        // every frame's reference is the first option's: it must be "heute"
        require(options.first().first == "heute") { "the typography compare needs \"heute\" first, not ${options.first().first}" }
        val bands = mutableMapOf<String, Triple<Float, Float, Float>>()
        options.forEach { (name, t) ->
            type = t
            set = s.copy(name = "B2T_${name}_${s.name.removePrefix("B2_")}")
            frames.forEach { f ->
                showB(f.story, f.carbs, f.view, f.expect, f.resultStory)
                frame(f.name, "${name}: ${f.what}", number = f.no)
                // the bar's top, or on Mehr the first row's top (§23.30: mehrGap keeps the rows where they were)
                val lower = topDp(WizardTags.EL_CONTROL) ?: mehrRowTopDp()
                if (lower == null) bad += "${set.name}_${f.no}: neither the bar nor a Mehr row to measure"
                val now = Triple(topDp(FlowTags.SHEET) ?: -1f, topDp(WizardTags.EL_NUMBER) ?: -1f, lower ?: -1f)
                val heute = bands.getOrPut(f.no) { now }
                if (kotlin.math.abs(now.first - heute.first) > 0.5f || kotlin.math.abs(now.second - heute.second) > 0.5f || kotlin.math.abs(now.third - heute.third) > 0.5f) {
                    val moved = "${set.name}_${f.no}: the type moved the sheet (sheet, number, bar or first Mehr row tops $now, heute $heute)"
                    // the chosen type must hold it; for the other options it is a finding of the compare (T2's taller lines)
                    if (name == SheetBTypeOptions.CHOSEN) bad += moved else typeMeasures?.append("# $moved\n")
                }
            }
        }
        type = SheetBType.CALM
        set = s.copy(name = "B2T_${s.name.removePrefix("B2_")}")
        renderDir?.let { File(it, "type_${set.name}.txt").writeText(typeMeasures.toString()) }
        finish()
    }

    // ------------------------------------------------------------------------------------------------ C (the tape)

    private fun runC(s: Set) {
        begin(s)
        val c = CalmWizardVariant.BAND
        show(calm, 45, CalmWizardView(c, carbs, 45))
        frame("carbs_45g", "C \"Band\": A's two steps with the tape under a fixed needle (12 dp a step, a long tick every 5 g, numbers every 10 g)")
        show(calm, 45, CalmWizardView(c, carbs, 42, editing = true, settled = false))
        frame("carbs_editing_42g", "C while dragging: the tape follows the finger (left = more); the hero dims as in A")
        show(calm, 0, CalmWizardView(c, insulin, 10))
        frame("insulin_0_50", "C in insulin with 0,50 IE: the tape in 0,05 steps, a long tick every 0,25, half a slot filled (R3)")
        show(calm, 0, CalmWizardView(c, insulin, 120))
        frame("insulin_at_max_6_00", "C at the max bolus: the tape hatched past the wall, the wall words, all slots amber")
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
    fun `B calm 776 dp German dark font 1,0`() = runB(Set("B2_776_de_dark_f100", Theme.DARK, 1f))

    @Test
    fun `B calm 776 dp German dark font 1,3`() = runB(Set("B2_776_de_dark_f130", Theme.DARK, 1.3f))

    @Test
    @Config(qualifiers = "de-rDE-w384dp-h745dp-xhdpi")
    fun `B calm 745 dp German dark font 1,3`() = runB(Set("B2_745_de_dark_f130", Theme.DARK, 1.3f))

    @Test
    @Config(qualifiers = "de-rDE-w412dp-h836dp-xhdpi")
    fun `B calm 412 dp German dark font 1,0`() = runB(Set("B2_412_de_dark_f100", Theme.DARK, 1f), listOf("01", "02", "03", "11", "12", "14", "17", "20", "21", "23"))

    @Test
    fun `B calm 776 dp German light font 1,0`() = runB(Set("B2_776_de_light_f100", Theme.LIGHT, 1f), listOf("01", "02", "12", "15", "17", "21"))

    @Test
    fun `B calm 776 dp German night font 1,0`() = runB(Set("B2_776_de_night_f100", Theme.NIGHT, 1f), listOf("01", "02", "12", "15", "17", "21"))

    @Test
    fun `B calm typography compare 776 dp German dark font 1,0`() = runTypeCompare(Set("B2_776_de_dark_f100", Theme.DARK, 1f))

    @Test
    fun `B calm typography compare 776 dp German dark font 1,3`() = runTypeCompare(Set("B2_776_de_dark_f130", Theme.DARK, 1.3f))

    @Test
    fun `C 776 dp German dark font 1,0`() = runC(Set("C_776_de_dark_f100", Theme.DARK, 1f))

    @Test
    fun `C 776 dp German dark font 1,3`() = runC(Set("C_776_de_dark_f130", Theme.DARK, 1.3f))
}
