package app.aaps.kusi.dbexport.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.documentfile.provider.DocumentFile
import app.aaps.core.interfaces.logging.UserEntryLogger
import app.aaps.core.interfaces.maintenance.FileListProvider
import app.aaps.core.interfaces.protection.ProtectionCheck
import app.aaps.core.interfaces.protection.ProtectionResult
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.database.di.DatabaseConfig
import app.aaps.kusi.dbexport.DbExporter
import app.aaps.kusi.dbexport.ExportState
import app.aaps.shared.tests.AAPSLoggerTest
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * KUSI: db-export. The plugin's screen with the real [DbExporter]: after the yes in the question, an export or a
 * delete runs only when the Maintenance protection (PREFERENCES) is granted. Refused, nothing runs and nothing is
 * deleted.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class DbExportContentTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val tmp = TemporaryFolder()

    private val commandQueue: CommandQueue = mock()
    private val fileListProvider: FileListProvider = mock()
    private val copy = "androidaps-2026-11-18_200000.db"

    @Test
    fun `export and delete run only when the protection is granted`() {
        val exportsDir = File(tmp.root, "AAPS/exports").apply { mkdirs() }
        File(exportsDir, copy).writeText("x")
        whenever(fileListProvider.ensureExportDirExists()).thenReturn(DocumentFile.fromFile(exportsDir))
        val exporter = DbExporter(
            RuntimeEnvironment.getApplication(), AAPSLoggerTest(), mock<Preferences>(), commandQueue, fileListProvider, mock<UserEntryLogger>(),
            DatabaseConfig(inMemory = false, fileName = "kusi-db-export-test-none.db")
        )
        var answer = ProtectionResult.DENIED
        val protection = mock<ProtectionCheck> {
            on { requestProtection(eq(ProtectionCheck.Protection.PREFERENCES), any()) } doAnswer {
                it.getArgument<(ProtectionResult) -> Unit>(1)(answer)
            }
        }
        compose.setContent { DbExportContent(exporter, protection).Render(setToolbarConfig = {}, onNavigateBack = {}, onSettings = null) }
        compose.waitUntil(10_000) { exporter.copiesRead.value }

        // refused: the question is answered with yes, the protection says no
        compose.onNodeWithTag(DbExportTags.EXPORT).performClick()
        compose.onNodeWithTag(DbExportTags.CONFIRM).performClick()
        compose.onNodeWithTag(DbExportTags.DELETE).performScrollTo().performClick()
        compose.onNodeWithTag(DbExportTags.CONFIRM).performClick()
        compose.waitForIdle()
        Thread.sleep(300)
        verify(protection, times(2)).requestProtection(eq(ProtectionCheck.Protection.PREFERENCES), any())
        verify(commandQueue, never()).bolusInQueue()
        assertThat(exporter.state.value).isEqualTo(ExportState.Idle)
        assertThat(File(exportsDir, copy).exists()).isTrue()

        // granted: the export runs (and stops at the missing database file, before anything is written)
        answer = ProtectionResult.GRANTED
        compose.onNodeWithTag(DbExportTags.EXPORT).performScrollTo().performClick()
        compose.onNodeWithTag(DbExportTags.CONFIRM).performClick()
        compose.waitUntil(10_000) { exporter.state.value is ExportState.Failed }
        assertThat((exporter.state.value as ExportState.Failed).reason).isEqualTo(ExportState.Reason.NO_DATABASE)
        verify(commandQueue).bolusInQueue()
        assertThat(File(exportsDir, copy).exists()).isTrue()
    }
}
