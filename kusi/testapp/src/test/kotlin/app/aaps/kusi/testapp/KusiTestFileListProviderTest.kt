package app.aaps.kusi.testapp

import androidx.documentfile.provider.DocumentFile
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.maintenance.PrefsFile
import app.aaps.core.interfaces.rx.bus.RxBus
import app.aaps.core.interfaces.rx.events.EventShowSnackbar
import app.aaps.implementation.maintenance.FileListProviderImpl
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.io.File

class KusiTestFileListProviderTest {

    private val stock = mock<FileListProviderImpl>()
    private val config = mock<Config>()
    private val rxBus = mock<RxBus>()
    private val provider = KusiTestFileListProvider(stock, config, rxBus, mock<AAPSLogger>())

    init {
        whenever(config.FLAVOR).thenReturn("full")
    }

    private fun folder(path: String?) = whenever(stock.directoryPath()).thenReturn(path)

    @Test
    fun `in the real app's folder nothing is written`() {
        for (path in listOf("Documents/AAPS", null)) {
            folder(path)

            assertThat(provider.newPreferenceFile()).isNull()
            assertThat(provider.newExportCsvFile()).isNull()
            assertThat(provider.newCwfFile("face", withDate = true)).isNull()
            assertThat(provider.ensureExportDirExists()).isNull()
            assertThat(provider.ensureTempDirExists()).isNull()
            assertThat(provider.ensureExtraDirExists()).isNull()
            assertThat(provider.listCustomWatchfaceFiles()).isEmpty()
        }
        verify(stock, never()).ensurePreferenceDirExists()
        verify(stock, never()).newPreferenceFile()
        verify(stock, never()).newExportCsvFile()
        verify(stock, never()).newCwfFile(any(), any())
        verify(stock, never()).ensureExportDirExists()
        verify(stock, never()).ensureTempDirExists()
        verify(stock, never()).ensureExtraDirExists()
        verify(stock, never()).listCustomWatchfaceFiles()
    }

    @Test
    fun `a refused export tells the user which folder to choose`() {
        folder("Documents/AAPS")

        provider.newPreferenceFile()

        val event = argumentCaptor<EventShowSnackbar>()
        verify(rxBus).send(event.capture())
        assertThat(event.firstValue.type).isEqualTo(EventShowSnackbar.Type.Error)
        assertThat(event.firstValue.message).contains(KusiTestRules.SUGGESTED_TEST_FOLDER)
    }

    @Test
    fun `the settings exports of the real app can still be read for an import`() {
        folder("Documents/AAPS")
        val files = mutableListOf(PrefsFile("2026-11-26_080000_full.json", "{}", emptyMap()))
        whenever(stock.listPreferenceFiles()).thenReturn(files)

        assertThat(provider.listPreferenceFiles()).isSameInstanceAs(files)
    }

    @Test
    fun `in a test folder the files are written, and a settings export is named as a test file`() {
        folder("Documents/AAPS4Test")
        val dir = mock<DocumentFile>()
        val file = mock<DocumentFile>()
        whenever(stock.ensurePreferenceDirExists()).thenReturn(dir)
        whenever(dir.createFile(eq("application/json"), any())).thenReturn(file)
        val temp = mock<DocumentFile>()
        whenever(stock.ensureTempDirExists()).thenReturn(temp)

        assertThat(provider.newPreferenceFile()).isSameInstanceAs(file)
        assertThat(provider.ensureTempDirExists()).isSameInstanceAs(temp)

        val name = argumentCaptor<String>()
        verify(dir).createFile(eq("application/json"), name.capture())
        assertThat(name.firstValue).matches("""\d{4}-\d{2}-\d{2}_\d{6}_full_kusi4test""")
        verify(stock, never()).newPreferenceFile()
        verify(rxBus, never()).send(any())
    }

    @Test
    fun `the APS result dumps do not go to the real app's folder`() {
        whenever(stock.resultPath).thenReturn(File("/storage/emulated/0/Documents/AAPS", File.separator + "results"))

        assertThat(provider.resultPath.path).isEqualTo("/storage/emulated/0/Documents/AAPS_kusi4test/results")
        assertThat(provider.newResultFile().parentFile).isEqualTo(provider.resultPath)
        verify(stock, never()).newResultFile()
    }
}
