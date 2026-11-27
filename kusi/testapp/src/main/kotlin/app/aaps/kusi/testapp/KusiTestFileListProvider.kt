package app.aaps.kusi.testapp

import androidx.documentfile.provider.DocumentFile
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.maintenance.FileListProvider
import app.aaps.core.interfaces.maintenance.PrefsFileInfo
import app.aaps.core.interfaces.rx.bus.RxBus
import app.aaps.core.interfaces.rx.events.EventShowSnackbar
import app.aaps.core.interfaces.rx.weardata.CwfFile
import app.aaps.implementation.maintenance.FileListProviderImpl
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * KUSI: test app. The AAPS directory of the test build: the stock one, but the test app writes only into a folder with
 * "test" in its name ([KusiTestRules.isTestFolder], e.g. Documents/AAPS4Test).
 *
 * Both apps pick their AAPS directory with the system folder dialog, so the owner can point the test app at the real
 * app's Documents/AAPS (the README's import step did). From there a test export would land in the real app's
 * preferences folder and be offered by its import, newest first: with the virtual pump selected and Nightscout, SMS
 * and the watch switched off. The test app's log export and log clean-up would also write and empty the real app's
 * AAPS/temp, and its start would consume the real app's AAPS/extra/PasswordReset file. So in a folder that is not a
 * test folder:
 *
 * - every write is refused: settings, CSV and watch face exports, the temp folder (log export, cloud staging, the clean
 *   up of PeriodicMaintenance) and the extra folder (engineering mode, password reset markers) answer null;
 * - reading the settings exports for an import still works, so the owner may import from the real folder. The stock
 *   listing creates an empty "preferences" folder when there is none; no file is written.
 *
 * Settings exports of the test app end in "_kusi4test" ([KusiTestRules.exportFileName]), so a test export is told apart
 * in any import list. The APS result dumps (engineering mode) go to Documents/AAPS_kusi4test/results instead of the
 * fixed Documents/AAPS/results.
 */
@ContributesBinding(AppScope::class, replaces = [FileListProviderImpl::class])
@ContributesBinding(AppScope::class, binding = binding<PrefsFileInfo>(), replaces = [FileListProviderImpl::class])
@SingleIn(AppScope::class)
@Inject
class KusiTestFileListProvider(
    private val delegate: FileListProviderImpl,
    private val config: Config,
    private val rxBus: RxBus,
    private val aapsLogger: AAPSLogger
) : FileListProvider by delegate {

    /** Whether the current AAPS directory is a test folder, so the test app may write there. */
    fun writable(): Boolean = KusiTestRules.isTestFolder(delegate.directoryPath())

    override fun newPreferenceFile(): DocumentFile? {
        if (!writable()) return refused("settings export", tellUser = true)
        val name = KusiTestRules.exportFileName(LocalDateTime.now().format(TIMESTAMP), config.FLAVOR)
        return delegate.ensurePreferenceDirExists()?.createFile("application/json", name)
    }

    override fun newExportCsvFile(): DocumentFile? =
        if (writable()) delegate.newExportCsvFile() else refused("CSV export", tellUser = true)

    override fun newCwfFile(filename: String, withDate: Boolean): DocumentFile? =
        if (writable()) delegate.newCwfFile(filename, withDate) else refused("watch face export", tellUser = true)

    override fun ensureExportDirExists(): DocumentFile? =
        if (writable()) delegate.ensureExportDirExists() else refused("exports folder")

    override fun ensureTempDirExists(): DocumentFile? =
        if (writable()) delegate.ensureTempDirExists() else refused("temp folder")

    override fun ensureExtraDirExists(): DocumentFile? =
        if (writable()) delegate.ensureExtraDirExists() else refused("extra folder")

    override fun listCustomWatchfaceFiles(): MutableList<CwfFile> =
        if (writable()) delegate.listCustomWatchfaceFiles() else mutableListOf()

    override val resultPath: File get() = KusiTestRules.testResultPath(delegate.resultPath)

    override fun ensureResultDirExists(): File = resultPath.also { if (!it.exists()) it.mkdirs() }

    override fun newResultFile(): File = File(resultPath, LocalDateTime.now().format(TIMESTAMP) + ".json")

    private fun refused(what: String, tellUser: Boolean = false): DocumentFile? {
        aapsLogger.warn(LTag.CORE, "KUSI test app: $what refused, the AAPS directory '${delegate.directoryPath()}' is not a test folder")
        if (tellUser) rxBus.send(EventShowSnackbar(FOLDER_REFUSED, EventShowSnackbar.Type.Error))
        return null
    }

    companion object {

        private val TIMESTAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss")

        const val FOLDER_REFUSED =
            "AAPS 4 Test writes only into a folder with \"test\" in its name. Choose ${KusiTestRules.SUGGESTED_TEST_FOLDER} as AAPS directory (Maintenance)."
    }
}
