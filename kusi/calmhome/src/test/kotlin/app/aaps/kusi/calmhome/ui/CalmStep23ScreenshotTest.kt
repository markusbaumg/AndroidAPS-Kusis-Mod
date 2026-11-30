package app.aaps.kusi.calmhome.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
import com.google.common.truth.Truth.assertThat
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
 * Renders of steps 2 and 3 (design §10: 06a, 06d, the lock sheet, 05 with Record pen dose, 07, 07b), dark and light,
 * a few in German and at font scale 2,0, from synthetic states ([CalmFixtures.step23]) through the real mapper and
 * [CalmHome] with its in-window sheets, on an S24-sized window. With `-Pkusi.calmhome.renderDir=<dir>` each one is
 * written as a PNG (docs/kusi/calm-home/renders/step2-3/). No device and no emulator.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class CalmStep23ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it).apply { mkdirs() } }

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private class Frame(val name: String, val sheet: CalmFixtures.SheetFixture, val colors: CalmColors, val fontScale: Float = 1f)

    private fun format(locale: Locale) = CalmFormat(locale) { t ->
        SimpleDateFormat("HH:mm", locale).apply { timeZone = CalmFixtures.ZONE }.format(Date(t))
    }

    /** Every control present, as on the owner's master phone */
    private val callbacks = CalmCallbacks(
        onOpenCgm = {}, cgmAppName = "Juggluco", onLoop = {}, onPod = {}, onSensor = {},
        onCalculator = {}, onAnyAmount = {}, onCarbs = {}, onTtManagement = {}, onTtPreset = {}
    )

    @Composable
    private fun Render(frame: Frame, locale: Locale) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, frame.fontScale)) {
            // a new CalmHome per frame, so each starts with its own sheet
            key(frame.name) {
                CalmHome(
                    state = CalmStateMapper.map(frame.sheet.fixture.input),
                    curve = frame.sheet.fixture.curve,
                    colors = frame.colors,
                    format = format(locale),
                    callbacks = callbacks,
                    initialSheet = frame.sheet.sheet
                )
            }
        }
    }

    private fun save(name: String) {
        val dir = renderDir ?: return
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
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

    private fun run(frames: List<Frame>, locale: Locale) {
        var current by mutableStateOf(frames.first())
        compose.setContent { Render(current, locale) }
        frames.forEach { frame ->
            current = frame
            // let the sheet slide in and settle
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).assertExists()
            val viewingOnly = frame.sheet.fixture.input.viewingOnly
            if (!viewingOnly) compose.onNodeWithTag(CalmTags.BTN_INSULIN).assertExists()
            sheetTag(frame.sheet.sheet)?.let { compose.onNodeWithTag(it).assertExists() }
            save(frame.name)
        }
    }

    @Test
    fun `step 2 and 3 screens and sheets in dark and light`() {
        val frames = CalmFixtures.step23(Locale.ENGLISH).flatMap { s ->
            listOf(
                Frame("${s.fixture.name}_dark", s, CalmPalette.Dark),
                Frame("${s.fixture.name}_light", s, CalmPalette.pick(appDark = false, darkAtNight = true, hourOfDay = if (s.fixture.night) 3 else 14))
            )
        }
        run(frames, Locale.ENGLISH)
        assertThat(frames.size).isEqualTo(20)
    }

    @Test
    fun `font scale 2 keeps the buttons and the sheets on the screen`() {
        val pick = setOf("02s_home_buttons", "06a_insulin_menu", "07_target_sheet", "07b_target_running")
        val frames = CalmFixtures.step23(Locale.ENGLISH).filter { it.fixture.name in pick }
            .map { Frame("${it.fixture.name}_dark_font200", it, CalmPalette.Dark, fontScale = 2f) }
        run(frames, Locale.ENGLISH)
    }

    @Test
    @Config(qualifiers = "de-w384dp-h832dp-xhdpi")
    fun `German words`() {
        val de = Locale.GERMAN
        val pick = setOf("06a_insulin_menu", "06e_insulin_menu_low", "05_pod_fault_pen", "07_target_sheet", "07b_target_running")
        val frames = CalmFixtures.step23(de).filter { it.fixture.name in pick }.map { Frame("${it.fixture.name}_dark_de", it, CalmPalette.Dark) }
        run(frames, de)
    }
}
