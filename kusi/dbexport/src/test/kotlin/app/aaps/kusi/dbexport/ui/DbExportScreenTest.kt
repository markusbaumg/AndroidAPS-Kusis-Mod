package app.aaps.kusi.dbexport.ui

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import app.aaps.kusi.dbexport.ExportCopy
import app.aaps.kusi.dbexport.ExportState
import app.aaps.kusi.dbexport.ExportState.Reason
import app.aaps.kusi.dbexport.ExportState.Step
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/**
 * KUSI: db-export. The screen on an S24-sized window: the warning comes first and stays above the button; Export
 * asks before anything runs and runs once on yes; no button acts while an export runs; Delete copies asks the same
 * way. With `-Pkusi.dbexport.renderDir=<dir>` every state is written as a PNG (EN and DE, dark and light, font 1,3).
 * Synthetic file names and sizes only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class DbExportScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val renderDir: File? = System.getProperty("kusi.dbexport.renderDir")?.let { File(it).apply { mkdirs() } }

    private val zone = ZoneId.of("Europe/Zurich")
    private fun at(month: Int, day: Int, h: Int, m: Int) = LocalDateTime.of(2026, month, day, h, m, 12).atZone(zone).toInstant().toEpochMilli()
    private val now = at(12, 2, 1, 31)
    private val mb = 1024L * 1024

    private val twoCopies = listOf(
        ExportCopy("androidaps-2026-12-02_013012.db", 612 * mb, at(12, 2, 1, 31)),
        ExportCopy("androidaps-2026-11-18_200000.db", 571 * mb, at(11, 18, 20, 1))
    )

    private class Frame(val state: ExportState, val copies: List<ExportCopy>?, val dialog: DbExportDialog? = null, val dark: Boolean = true, val fontScale: Float = 1f)

    private val exported = mutableListOf<String>()

    @Composable
    private fun Render(frame: Frame, locale: Locale, onDialog: (DbExportDialog?) -> Unit = {}) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, frame.fontScale)) {
            // the colours AapsTheme gives the stock screens
            MaterialTheme(colorScheme = if (frame.dark) darkColorScheme(secondaryContainer = Color(0xFF635F6A)) else lightColorScheme()) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    DbExportScreen(
                        state = frame.state, copies = frame.copies, now = now, dialog = frame.dialog, onDialog = onDialog,
                        onExport = { exported += "export" }, onDelete = { exported += "delete" }, locale = locale, zone = zone
                    )
                }
            }
        }
    }

    private fun save(name: String, dialog: Boolean = false) {
        val dir = renderDir ?: return
        val node = if (dialog) compose.onNode(isDialog()) else compose.onRoot()
        val bmp = node.captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun frames(): List<Pair<String, Frame>> = listOf(
        "01_idle" to Frame(ExportState.Idle, twoCopies),
        "02_copying" to Frame(ExportState.Running(Step.COPYING, now - 12_000), twoCopies),
        "03_saving" to Frame(ExportState.Running(Step.SAVING, now - 31_000, 64), twoCopies),
        "04_done" to Frame(ExportState.Done("androidaps-2026-12-02_013012.db", 612 * mb, "3f2a9c81b0d4", 48, 1), twoCopies),
        "05_failed_bolus" to Frame(ExportState.Failed(Reason.BOLUS), twoCopies),
        "06_failed_space" to Frame(ExportState.Failed(Reason.LOW_SPACE, needBytes = 1748 * mb, freeBytes = 903 * mb), twoCopies),
        "07_no_folder" to Frame(ExportState.Failed(Reason.NO_FOLDER), null),
        "08_first_time" to Frame(ExportState.Idle, emptyList())
    )

    private fun renderAll(locale: Locale, suffix: String) {
        val all = frames().flatMap { (n, f) ->
            listOf(
                "${n}_dark$suffix" to f,
                "${n}_light$suffix" to Frame(f.state, f.copies, dark = false)
            )
        } + ("01_idle_dark_font130$suffix" to Frame(ExportState.Idle, twoCopies, fontScale = 1.3f))
        var current by mutableStateOf(all.first().second)
        compose.setContent { Render(current, locale) }
        all.forEach { (name, frame) ->
            current = frame
            compose.waitForIdle()
            compose.onNodeWithTag(DbExportTags.WARNING).assertExists()
            compose.onNodeWithTag(DbExportTags.EXPORT).assertExists()
            save(name)
        }
    }

    @Test
    fun `every state in English`() = renderAll(Locale.ENGLISH, "")

    @Test
    @Config(qualifiers = "de-w384dp-h832dp-xhdpi")
    fun `every state in German`() = renderAll(Locale.GERMAN, "_de")

    private fun questions(locale: Locale, suffix: String) {
        var current by mutableStateOf(Frame(ExportState.Idle, twoCopies, DbExportDialog.EXPORT))
        compose.setContent { Render(current, locale) }
        compose.waitForIdle()
        compose.onNode(isDialog()).assertExists()
        save("09_confirm_export$suffix", dialog = true)
        current = Frame(ExportState.Idle, twoCopies, DbExportDialog.DELETE)
        compose.waitForIdle()
        compose.onNode(isDialog()).assertExists()
        save("10_confirm_delete$suffix", dialog = true)
    }

    @Test
    fun `the questions in English`() = questions(Locale.ENGLISH, "")

    @Test
    @Config(qualifiers = "de-w384dp-h832dp-xhdpi")
    fun `the questions in German`() = questions(Locale.GERMAN, "_de")

    @Test
    fun `the warning is above the button and says what the copy holds`() {
        compose.setContent { Render(Frame(ExportState.Idle, twoCopies), Locale.ENGLISH) }
        val warning = compose.onNodeWithTag(DbExportTags.WARNING).fetchSemanticsNode().positionInRoot.y
        val button = compose.onNodeWithTag(DbExportTags.EXPORT).fetchSemanticsNode().positionInRoot.y
        assertThat(warning).isLessThan(button)
        compose.onNode(hasText("This copy holds your health data")).assertExists()
        compose.onNode(hasText("No passwords", substring = true)).assertExists()
        compose.onNode(hasText("it is not encrypted", substring = true)).assertExists()
        compose.onNode(hasText("sync or backup apps that watch this folder", substring = true)).assertExists()
        compose.onNode(hasText("AAPS never uploads or shares it", substring = true)).assertExists()
        compose.onNode(hasText("newest 2 copies", substring = true)).assertExists()
    }

    @Test
    fun `Export asks first and runs once on yes`() {
        var dialog by mutableStateOf<DbExportDialog?>(null)
        compose.setContent { Render(Frame(ExportState.Idle, twoCopies, dialog), Locale.ENGLISH) { dialog = it } }
        compose.onNodeWithTag(DbExportTags.EXPORT).performClick()
        compose.waitForIdle()
        assertThat(dialog).isEqualTo(DbExportDialog.EXPORT)
        assertThat(exported).isEmpty()
        // Cancel: nothing runs
        compose.onNodeWithTag(DbExportTags.DISMISS).performClick()
        compose.waitForIdle()
        assertThat(dialog).isNull()
        assertThat(exported).isEmpty()
        // again, and yes
        compose.onNodeWithTag(DbExportTags.EXPORT).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(DbExportTags.CONFIRM).performClick()
        compose.waitForIdle()
        assertThat(dialog).isNull()
        assertThat(exported).containsExactly("export")
    }

    @Test
    fun `Delete copies asks first`() {
        var dialog by mutableStateOf<DbExportDialog?>(null)
        compose.setContent { Render(Frame(ExportState.Idle, twoCopies, dialog), Locale.ENGLISH) { dialog = it } }
        compose.onNodeWithTag(DbExportTags.DELETE).performScrollTo().performClick()
        compose.waitForIdle()
        assertThat(dialog).isEqualTo(DbExportDialog.DELETE)
        compose.onNode(hasText("(2)", substring = true)).assertExists()
        compose.onNodeWithTag(DbExportTags.CONFIRM).performClick()
        compose.waitForIdle()
        assertThat(exported).containsExactly("delete")
    }

    @Test
    fun `nothing acts while an export runs`() {
        compose.setContent { Render(Frame(ExportState.Running(Step.SAVING, now - 5_000, 40), twoCopies), Locale.ENGLISH) }
        compose.onNodeWithTag(DbExportTags.EXPORT).assertIsNotEnabled()
        compose.onNodeWithTag(DbExportTags.DELETE).performScrollTo().assertIsNotEnabled()
        compose.onNode(hasText("Saving to AAPS/exports… 40 %")).assertExists()
    }

    @Test
    fun `the result line names the file, its size and the What-If id`() {
        compose.setContent { Render(Frame(ExportState.Done("androidaps-2026-12-02_013012.db", 612 * mb, "3f2a9c81b0d4", 48, 1), twoCopies), Locale.ENGLISH) }
        compose.onNodeWithTag(DbExportTags.EXPORT).assertIsEnabled()
        compose.onNode(hasText("Saved androidaps-2026-12-02_013012.db · 612 MB · 48 s")).assertExists()
        compose.onNode(hasText("What-If id 3f2a9c81b0d4")).assertExists()
        compose.onNode(hasText("1 older removed")).assertExists()
    }

    @Test
    fun `before the folder was looked at it does not say that no folder is chosen`() {
        var read by mutableStateOf(false)
        compose.setContent {
            DbExportScreen(
                state = ExportState.Idle, copies = null, now = now, dialog = null, onDialog = {}, onExport = {}, onDelete = {},
                copiesRead = read, locale = Locale.ENGLISH, zone = zone
            )
        }
        compose.onNode(hasText("Looking in the folder…")).assertExists()
        compose.onNode(hasText("No AAPS folder chosen.")).assertDoesNotExist()
        read = true
        compose.waitForIdle()
        compose.onNode(hasText("No AAPS folder chosen.")).assertExists()
    }

    @Test
    fun `sizes use the phone's decimal separator`() {
        assertThat(sizeNumber(12 * mb + mb / 4, Locale.GERMAN)).isEqualTo("12,3")
        assertThat(sizeNumber(12 * mb + mb / 4, Locale.ENGLISH)).isEqualTo("12.3")
        assertThat(sizeNumber(612 * mb, Locale.GERMAN)).isEqualTo("612")
    }
}
