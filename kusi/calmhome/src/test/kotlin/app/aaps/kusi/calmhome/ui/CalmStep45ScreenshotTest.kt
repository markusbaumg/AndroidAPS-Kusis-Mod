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
 * Renders of steps 4 and 5 (design §10: 08 More, the Glance sheet, the 12 h / 24 h curve; font scale 1,0 / 1,3 / 2,0
 * for 01, 03, 04, 05, 06a and More), in dark, light and night, a few in German, from synthetic states through the real
 * mapper and [CalmHome]. With `-Pkusi.calmhome.renderDir=<dir>` each one is written as a PNG
 * (docs/kusi/calm-home/renders/step4-5/). No device and no emulator.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class CalmStep45ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it).apply { mkdirs() } }

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private class Frame(val name: String, val s: CalmFixtures.Step45, val colors: CalmColors, val fontScale: Float = 1f)

    private fun format(locale: Locale) = CalmFormat(locale) { t ->
        SimpleDateFormat("HH:mm", locale).apply { timeZone = CalmFixtures.ZONE }.format(Date(t))
    }

    private val callbacks = CalmFixtures.allCallbacks(mutableListOf())

    private val night = CalmPalette.pick(appDark = false, darkAtNight = true, hourOfDay = 3)

    @Composable
    private fun Render(frame: Frame, locale: Locale) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, frame.fontScale)) {
            key(frame.name) {
                CalmHome(
                    state = CalmStateMapper.map(frame.s.fixture.input),
                    curve = frame.s.fixture.curve,
                    colors = frame.colors,
                    format = format(locale),
                    callbacks = callbacks,
                    initialSheet = frame.s.sheet,
                    more = frame.s.more,
                    glance = frame.s.glance,
                    initialRange = frame.s.range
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
        CalmSheet.MORE    -> SheetTags.MORE
        CalmSheet.GLANCE  -> SheetTags.GLANCE
        CalmSheet.INSULIN -> SheetTags.INSULIN
        else              -> null
    }

    private fun run(frames: List<Frame>, locale: Locale) {
        var current by mutableStateOf(frames.first())
        compose.setContent { Render(current, locale) }
        frames.forEach { frame ->
            current = frame
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).assertExists()
            sheetTag(frame.s.sheet)?.let { compose.onNodeWithTag(it).assertExists() }
            save(frame.name)
        }
    }

    @Test
    fun `More, Glance and the 12 h and 24 h curve in dark, light and night`() {
        val frames = CalmFixtures.step45(Locale.ENGLISH).flatMap { s ->
            listOf(
                Frame("${s.fixture.name}_dark", s, CalmPalette.Dark),
                Frame("${s.fixture.name}_light", s, CalmPalette.Light),
                Frame("${s.fixture.name}_night", s, night)
            )
        }
        run(frames, Locale.ENGLISH)
        assertThat(frames.size).isEqualTo(21)
    }

    @Test
    fun `font scale 1, 1_3 and 2 for 01, 03, 04, 05, 06a and More`() {
        val all = CalmFixtures.all(Locale.ENGLISH).associateBy { it.name }
        val more = CalmFixtures.step45(Locale.ENGLISH).first { it.fixture.name == "08_more" }
        val picks = listOf(
            CalmFixtures.Step45(all.getValue("01_in_range")),
            CalmFixtures.Step45(all.getValue("03_urgent_low_night")),
            CalmFixtures.Step45(all.getValue("04_no_glucose_20min")),
            CalmFixtures.Step45(all.getValue("05_pod_fault")),
            CalmFixtures.Step45(all.getValue("01_in_range").copy(name = "06a_insulin_menu"), CalmSheet.INSULIN),
            more
        )
        val frames = picks.flatMap { s ->
            listOf(1f to "100", 1.3f to "130", 2f to "200").map { (scale, label) ->
                Frame("${s.fixture.name}_font$label", s, if (s.fixture.night) night else CalmPalette.Dark, fontScale = scale)
            }
        }
        run(frames, Locale.ENGLISH)
        assertThat(frames.size).isEqualTo(18)
    }

    @Test
    @Config(qualifiers = "de-w384dp-h832dp-xhdpi")
    fun `German words`() {
        val de = Locale.GERMAN
        val frames = CalmFixtures.step45(de).filter { it.fixture.name in setOf("08_more", "08b_more_paused", "09_glance") }
            .map { Frame("${it.fixture.name}_dark_de", it, CalmPalette.Dark) }
        run(frames, de)
    }
}
