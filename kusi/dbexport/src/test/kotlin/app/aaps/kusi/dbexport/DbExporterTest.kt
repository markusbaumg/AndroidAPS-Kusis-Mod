package app.aaps.kusi.dbexport

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import app.aaps.core.interfaces.logging.UserEntryLogger
import app.aaps.core.interfaces.maintenance.FileListProvider
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.keys.BooleanNonKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.database.di.DatabaseConfig
import app.aaps.kusi.dbexport.ExportState.Reason
import app.aaps.shared.tests.AAPSLoggerTest
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * KUSI: db-export. [DbExporter], the app-scoped runner, with the app's own [SafExportFolder] over a plain folder
 * (`DocumentFile.fromFile`): the folder writes through a synced descriptor ("wt") and reads back; opening the screen
 * deletes the part files a stop of AAPS left; that clean-up waits for a running export and never deletes its part
 * file; a second export or a delete is refused while one runs; an Error thrown inside a job is caught (the screen says
 * so, the next export may start) instead of ending the loop's process.
 *
 * No database file exists here, so an export that gets that far ends with NO_DATABASE: these tests are about the
 * runner, [DbExportJobTest] and [DbSnapshotTest] about the copy itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DbExporterTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val preferences: Preferences = mock()
    private val commandQueue: CommandQueue = mock()
    private val fileListProvider: FileListProvider = mock()
    private val uel: UserEntryLogger = mock()

    private val exportsDir: File by lazy { File(tmp.root, "AAPS/exports").apply { mkdirs() } }
    private val part = "androidaps-2026-11-30_141500.db.part"
    private val copy = "androidaps-2026-11-18_200000.db"
    private val other = "2026-12-01_120000_Full.json"

    private fun exporter(): DbExporter {
        whenever(fileListProvider.ensureExportDirExists()).thenReturn(DocumentFile.fromFile(exportsDir))
        return DbExporter(context, AAPSLoggerTest(), preferences, commandQueue, fileListProvider, uel, DatabaseConfig(inMemory = false, fileName = "kusi-db-export-test-none.db"))
    }

    private fun names() = exportsDir.list()!!.sorted()

    private fun waitFor(what: String, condition: () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000
        while (!condition()) {
            check(System.currentTimeMillis() < until) { "timed out waiting for $what" }
            Thread.sleep(10)
        }
    }

    @Test
    fun `opening the screen deletes the part files a stop of AAPS left`() {
        listOf(part, copy, other).forEach { File(exportsDir, it).writeText("x") }
        val exporter = exporter()
        // before the first look the screen must not say "No AAPS folder chosen"
        assertThat(exporter.copiesRead.value).isFalse()

        exporter.refreshCopies()
        waitFor("the list") { exporter.copiesRead.value }

        assertThat(names()).containsExactly(other, copy).inOrder()
        assertThat(exporter.copies.value!!.map { it.name }).containsExactly(copy)
    }

    @Test
    fun `the app's folder writes through a synced descriptor, reads back, renames and deletes`() {
        val folder = SafExportFolder(context, DocumentFile.fromFile(exportsDir))
        File(exportsDir, part).writeText("an older, longer content that must be cut off")
        val bytes = ByteArray(200_000) { (it % 251).toByte() }

        // "wt": written from the start, the old content cut off
        folder.output(part).use { it.write(bytes) }
        assertThat(folder.input(part).use { it.readBytes() }).isEqualTo(bytes)
        assertThat(folder.rename(part, copy)).isTrue()
        assertThat(folder.list().map { it.name to it.bytes }).containsExactly(copy to 200_000L)
        // (create is not checked here: this plain-file DocumentFile adds ".bin" for octet-stream, the phone's
        // external storage provider keeps the name as given)
        assertThat(folder.delete(copy)).isTrue()
        assertThat(names()).isEmpty()
    }

    @Test
    fun `the clean-up waits for a running export and never deletes its part file`() {
        val inJob = CountDownLatch(1)
        val release = CountDownLatch(1)
        whenever(commandQueue.bolusInQueue()).thenAnswer {
            inJob.countDown()
            release.await(10, TimeUnit.SECONDS)
            false
        }
        val exporter = exporter()
        assertThat(exporter.export()).isTrue()
        assertThat(inJob.await(10, TimeUnit.SECONDS)).isTrue()
        // the running export's own part file
        File(exportsDir, part).writeText("being written")

        exporter.refreshCopies()
        Thread.sleep(300)
        assertThat(File(exportsDir, part).exists()).isTrue()
        // a second export and a delete are refused meanwhile
        assertThat(exporter.export()).isFalse()
        assertThat(exporter.deleteCopies()).isFalse()

        release.countDown()
        // the export ends (no database file here), then the clean-up runs
        waitFor("the clean-up") { !File(exportsDir, part).exists() }
        assertThat((exporter.state.value as ExportState.Failed).reason).isEqualTo(Reason.NO_DATABASE)
        verify(commandQueue).bolusInQueue()
        verifyNoInteractions(uel)
    }

    @Test
    fun `an Error inside a job is caught and the next export may start`() {
        whenever(preferences.get(BooleanNonKey.VacuumInProgress)).thenThrow(LinkageError("a linkage error"))
        val exporter = exporter()
        // a staged copy that must not survive the failure
        File(exporter.stagingDir.apply { mkdirs() }, "androidaps-2026-12-02_013012.db").writeText("health data")

        assertThat(exporter.export()).isTrue()
        waitFor("the failed state") { exporter.state.value is ExportState.Failed }
        val failed = exporter.state.value as ExportState.Failed
        assertThat(failed.reason).isEqualTo(Reason.COPY)
        assertThat(failed.detail).isEqualTo("a linkage error")
        waitFor("the staged copy gone") { exporter.stagingDir.listFiles().isNullOrEmpty() }
        // the exporter is free again: the next export starts (and fails the same way)
        waitFor("the exporter to be free") { exporter.export() }
        verify(commandQueue, never()).bolusInQueue()
        verifyNoInteractions(uel)

        // the same for a delete and for the list
        whenever(fileListProvider.ensureExportDirExists()).thenThrow(LinkageError("no folder code"))
        waitFor("the exporter to be free for a delete") { exporter.deleteCopies() }
        waitFor("the delete to fail") { (exporter.state.value as? ExportState.Failed)?.reason == Reason.WRITE }
        exporter.refreshCopies()
        waitFor("the list to give up") { exporter.copiesRead.value }
    }
}
