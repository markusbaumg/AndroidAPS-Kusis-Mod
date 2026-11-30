package app.aaps.kusi.calmhome.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The ship round's renders (CHANGES_FOR_BUILD F2) at the real S24 content heights: **776 dp** (gesture navigation) and
 * **745 dp** (three buttons), English and German, font 1,0 / 1,15 / 1,3, dark and light for the main states, night for
 * the 03:00 screens; every §7 state, the sheets (Insulin menu, Target, More, Glance, the Loop status sheet, the range
 * menu and the legend) and the 12 h / 24 h curve. The time labels come from each fixture's own clock (24 h), not a stub.
 *
 * Every frame is also a clip audit (C20, [ClipAudit]): no text cut, drawn outside its box or broken inside a word or
 * between a number and its unit, except the URGENT banner's verbatim AAPS text, which gives way by design (CalmFit).
 * Every home frame also keeps the hero and the loop line inside the middle and shows the curve or its summary line
 * there (C11, safety review m1). The light theme's 03:00 screens are drawn as the phone draws them with "Dark at
 * night" on (the default): with the night palette, named `lightnight` (beta MF7). With `-Pkusi.calmhome.renderDir=<dir>` each frame is written as
 * `<height>_<lang>_<theme>_f<font>_<screen>.png` plus one `index_<set>.txt` line per PNG (docs/kusi/calm-home/renders/ship/).
 * Synthetic data only, no device and no emulator.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class CalmShipRenderTest {

    @get:Rule
    val compose = createComposeRule()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it).apply { mkdirs() } }

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private enum class Theme { DARK, LIGHT }

    private class Frame(val file: String, val s: ShipFixtures.Screen, val colors: CalmColors, val fontScale: Float)

    /** The app's clock format for the fixture's zone: 24 h, as the owner's phone shows it */
    private fun format(locale: Locale) = CalmFormat(locale) { t ->
        SimpleDateFormat("HH:mm", locale).apply { timeZone = CalmFixtures.ZONE }.format(Date(t))
    }

    private val night = CalmPalette.pick(appDark = false, darkAtNight = true, hourOfDay = 3)

    @Composable
    private fun Render(frame: Frame, locale: Locale) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, frame.fontScale)) {
            key(frame.file) {
                CalmHome(
                    state = CalmStateMapper.map(frame.s.input),
                    curve = frame.s.curve,
                    colors = frame.colors,
                    format = format(locale),
                    callbacks = CalmFixtures.allCallbacks(mutableListOf()),
                    initialSheet = frame.s.sheet,
                    more = frame.s.more,
                    glance = frame.s.glance,
                    initialRange = frame.s.range
                )
            }
        }
    }

    private fun clipped(): List<String> = ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())

    private fun node(tag: String): SemanticsNode? = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
    private fun dp(px: Float) = px / compose.density.density
    private fun SemanticsNode.bottom() = dp(positionInRoot.y + size.height)
    private fun SemanticsNode.top() = dp(positionInRoot.y)

    private var currentFile = ""

    /** C11 and m1 on a home frame: the hero and the loop line inside the middle, the curve or its summary in view */
    private fun fit(): List<String> {
        val middle = node(CalmTags.MIDDLE) ?: return listOf("no middle")
        val bad = mutableListOf<String>()
        node(CalmTags.HERO)?.let { if (it.bottom() > middle.bottom() + 0.5f) bad += "the hero ends below the middle" }
        node(CalmTags.LOOP_LINE)?.let { if (it.bottom() > middle.bottom() + 0.5f) bad += "the loop line ends below the middle" }
        node(CalmTags.BANNER_CONSEQUENCE)?.let { if (it.bottom() > middle.bottom() + 0.5f) bad += "the banner's consequence ends below the middle" }
        val plot = node(CurveTags.PLOT)?.takeIf { it.size.height > 0 && it.bottom() <= middle.bottom() + 0.5f }
        val summary = node(CurveTags.SUMMARY)?.takeIf { it.bottom() <= middle.bottom() + 0.5f && it.top() >= middle.top() - 0.5f }
        // the one documented exception (CalmFitTest.noRoom, DESIGN_AND_PLAN §11.6): the pod fault at 745 dp, font 1,3
        val noRoom = "05_pod_fault" in currentFile && currentFile.startsWith("745_") && "_f130_" in currentFile
        if (plot == null && summary == null && !noRoom) bad += "neither the curve nor its summary in view"
        return bad
    }

    private fun sheetTag(sheet: CalmSheet): String? = when (sheet) {
        CalmSheet.NONE         -> null
        CalmSheet.INSULIN      -> SheetTags.INSULIN
        CalmSheet.INSULIN_LOCK -> SheetTags.INSULIN_LOCK
        CalmSheet.TARGET       -> SheetTags.TARGET
        CalmSheet.TARGET_LOCK  -> SheetTags.TARGET_LOCK
        CalmSheet.MORE         -> SheetTags.MORE
        CalmSheet.GLANCE       -> SheetTags.GLANCE
        CalmSheet.LOOP         -> SheetTags.LOOP
        CalmSheet.LEGEND       -> SheetTags.LEGEND
        CalmSheet.INSULIN_FLOW -> app.aaps.kusi.calmhome.ui.insulin.FlowTags.SHEET
    }

    private fun run(set: String, height: Int, locale: Locale, theme: Theme, font: Float, screens: List<ShipFixtures.Screen>) {
        val lang = locale.language
        val frames = screens.map { s ->
            val (colors, label) = when {
                // MF7: a light phone at 03:12 with "Dark at night" on (the default) shows the night palette
                theme == Theme.LIGHT && s.night -> night to "lightnight"
                theme == Theme.LIGHT            -> CalmPalette.Light to "light"
                s.night                         -> night to "night"
                else                            -> CalmPalette.Dark to "dark"
            }
            Frame("${height}_${lang}_${label}_f${(font * 100).toInt()}_${s.name}", s, colors, font)
        }
        var current by mutableStateOf(frames.first())
        compose.setContent { Render(current, locale) }
        val bad = mutableListOf<String>()
        val index = StringBuilder()
        frames.forEach { frame ->
            current = frame
            compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 400L)
            compose.waitForIdle()
            compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).assertExists()
            sheetTag(frame.s.sheet)?.let { compose.onNodeWithTag(it).assertExists() }
            clipped().forEach { bad += "${frame.file}: $it" }
            currentFile = frame.file
            if (frame.s.sheet == CalmSheet.NONE) fit().forEach { bad += "${frame.file}: $it" }
            renderDir?.let { dir ->
                val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
                FileOutputStream(File(dir, "${frame.file}.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                index.append("${frame.file}.png\t${ShipFixtures.WHAT[frame.s.name] ?: frame.s.name}\n")
            }
        }
        renderDir?.let { File(it, "index_$set.txt").writeText(index.toString()) }
        assertWithMessage("cut text in the ship renders ($set)").that(bad).isEmpty()
    }

    private val en = Locale.ENGLISH
    private val de = Locale.GERMAN
    private fun all(l: Locale) = ShipFixtures.screens(l)
    private fun home(l: Locale) = ShipFixtures.homeScreens(l)
    private fun main(l: Locale) = all(l).filter { it.main }

    // ---- 776 dp: gesture navigation (the owner's phone)

    @Test
    fun `776 dp English dark font 1,0 - every screen`() = run("a_776_en_dark_100", 776, en, Theme.DARK, 1f, all(en))

    @Test
    fun `776 dp English light font 1,0 - the main states`() = run("b_776_en_light_100", 776, en, Theme.LIGHT, 1f, main(en))

    @Test
    fun `776 dp English dark font 1,15 - the main states`() = run("c_776_en_dark_115", 776, en, Theme.DARK, 1.15f, main(en))

    @Test
    fun `776 dp English dark font 1,3 - every home screen`() = run("d_776_en_dark_130", 776, en, Theme.DARK, 1.3f, home(en))

    @Test
    @Config(qualifiers = "de-w384dp-h776dp-xhdpi")
    fun `776 dp German dark font 1,0 - every screen`() = run("e_776_de_dark_100", 776, de, Theme.DARK, 1f, all(de))

    // ---- 745 dp: three-button navigation

    @Test
    @Config(qualifiers = "w384dp-h745dp-xhdpi")
    fun `745 dp English dark font 1,0 - every home screen`() = run("f_745_en_dark_100", 745, en, Theme.DARK, 1f, home(en))

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `745 dp German dark font 1,3 - every screen (the tightest case)`() = run("g_745_de_dark_130", 745, de, Theme.DARK, 1.3f, all(de))

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `745 dp German light font 1,0 - the main states`() = run("h_745_de_light_100", 745, de, Theme.LIGHT, 1f, main(de))
}
