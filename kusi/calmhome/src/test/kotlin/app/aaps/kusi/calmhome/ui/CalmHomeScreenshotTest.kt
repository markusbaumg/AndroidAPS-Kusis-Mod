package app.aaps.kusi.calmhome.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.host.CalmHomeSwitch
import app.aaps.kusi.calmhome.model.CalmStateMapper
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
 * Renders of the step-1 screens (design §10: 01, 01b, 02, 03, 03b, 04, 05, 05b, 05c, 06c, 09), dark and light, a few at
 * font scale 2,0 and in German, from synthetic states ([CalmFixtures]) through the real mapper and composables, on an
 * S24-sized window (384 × 832 dp). With `-Pkusi.calmhome.renderDir=<dir>` each one is written as a PNG; without it
 * the screens are still composed and checked for the safety elements. No device and no emulator.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class CalmHomeScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it).apply { mkdirs() } }

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private class Frame(val fixture: CalmFixtures.Fixture, val colors: CalmColors, val fontScale: Float = 1f)

    private fun format(locale: Locale) = CalmFormat(locale) { t ->
        SimpleDateFormat("HH:mm", locale).apply { timeZone = CalmFixtures.ZONE }.format(Date(t))
    }

    @Composable
    private fun Render(frame: Frame, locale: Locale) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, frame.fontScale)) {
            val input = frame.fixture.input
            CalmHomeScreen(
                state = CalmStateMapper.map(input),
                curve = frame.fixture.curve,
                colors = frame.colors,
                format = format(locale),
                callbacks = CalmCallbacks(onOpenCgm = {}, cgmAppName = "Juggluco", onLoop = {}, onPod = {}, onSensor = {})
            )
        }
    }

    private fun save(name: String) {
        val dir = renderDir ?: return
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun frames(locale: Locale): List<Pair<String, Frame>> {
        val out = mutableListOf<Pair<String, Frame>>()
        CalmFixtures.all(locale).forEach { f ->
            out += "${f.name}_dark" to Frame(f, CalmPalette.Dark)
            // light theme; at night "Dark at night" (on by default) keeps it dark
            out += "${f.name}_light" to Frame(f, CalmPalette.pick(appDark = false, darkAtNight = true, hourOfDay = if (f.night) 3 else 14))
        }
        return out
    }

    @Test
    fun `step 1 screens in dark and light`() {
        val all = frames(Locale.ENGLISH)
        var current by mutableStateOf(all.first().second)
        compose.setContent { Render(current, Locale.ENGLISH) }
        all.forEach { (name, frame) ->
            current = frame
            compose.waitForIdle()
            compose.onNodeWithTag(CalmTags.SCREEN).assertExists()
            compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).assertExists()
            save(name)
        }
        assertThat(all.size).isEqualTo(20)
    }

    @Test
    fun `font scale 2 keeps the thumb zone`() {
        val pick = setOf("01_in_range", "03_urgent_low_night", "04_no_glucose_20min", "05_pod_fault")
        val all = CalmFixtures.all(Locale.ENGLISH).filter { it.name in pick }.map { "${it.name}_dark_font200" to Frame(it, CalmPalette.Dark, fontScale = 2f) }
        var current by mutableStateOf(all.first().second)
        compose.setContent { Render(current, Locale.ENGLISH) }
        all.forEach { (name, frame) ->
            current = frame
            compose.waitForIdle()
            compose.onNodeWithTag(CalmTags.FULL_AAPS_PILL).assertExists()
            save(name)
        }
    }

    @Test
    @Config(qualifiers = "de-w384dp-h832dp-xhdpi")
    fun `German words`() {
        val de = Locale.GERMAN
        val pick = setOf("01_in_range", "03_urgent_low_night", "05_pod_fault", "05b_loop_paused")
        val all = CalmFixtures.all(de).filter { it.name in pick }.map { "${it.name}_dark_de" to Frame(it, CalmPalette.Dark) }
        var current by mutableStateOf(all.first().second)
        compose.setContent { Render(current, de) }
        all.forEach { (name, frame) ->
            current = frame
            compose.waitForIdle()
            save(name)
        }
    }

    @Test
    fun `09 Full AAPS with the way back`() {
        compose.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CalmHomeSwitch(enabled = true, startFull = true, onShowFullChanged = {}, calm = {}) {
                    // stand-in for the stock overview, which needs the whole app graph
                    Box(Modifier.fillMaxSize().background(Color(0xFF101318)), contentAlignment = Alignment.Center) {
                        Text("Stock AAPS overview (unchanged)", color = Color(0xFFA9B0BD), fontSize = 18.sp)
                    }
                }
            }
        }
        compose.onNodeWithTag(CalmTags.BACK_TO_CALM).assertExists()
        save("09_full_aaps_dark")
    }
}
