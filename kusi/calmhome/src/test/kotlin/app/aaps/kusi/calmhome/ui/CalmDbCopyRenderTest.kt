package app.aaps.kusi.calmhome.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * KUSI: db-export. The More sheet scrolled to its Database copy row (above Open full AAPS), dark, English and German.
 * With `-Pkusi.calmhome.renderDir=<dir>` each one is written as a PNG; without it the row is still composed and found.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class CalmDbCopyRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it).apply { mkdirs() } }

    private fun render(locale: Locale, name: String) {
        val sent = mutableListOf<String>()
        val f = CalmFixtures.all(locale).first { it.name == "01_in_range" }
        compose.setContent {
            CalmHome(
                state = CalmStateMapper.map(f.input),
                curve = f.curve,
                colors = CalmPalette.Dark,
                format = CalmFormat(locale) { "14:00" },
                callbacks = CalmFixtures.allCallbacks(sent).copy(onDbCopy = { sent += "dbcopy" }),
                more = CalmFixtures.more(),
                glance = CalmFixtures.GLANCE
            )
        }
        compose.onNodeWithTag(CalmTags.MORE).performClick()
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.MORE_FULL_AAPS).performScrollTo()
        compose.onNodeWithTag(SheetTags.MORE_DB_COPY).assertExists()
        compose.waitForIdle()
        val dir = renderDir ?: return
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `More with the Database copy row`() = render(Locale.ENGLISH, "db_copy_more_row_dark")

    @Test
    @Config(qualifiers = "de-w384dp-h832dp-xhdpi")
    fun `Mehr mit der Zeile Datenbank-Kopie`() = render(Locale.GERMAN, "db_copy_more_row_dark_de")
}
