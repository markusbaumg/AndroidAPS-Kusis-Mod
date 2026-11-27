package app.aaps.kusi.testapp

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.maintenance.ExportConfig
import app.aaps.core.interfaces.maintenance.ExportPreparation
import app.aaps.core.interfaces.maintenance.ExportResult
import app.aaps.core.interfaces.maintenance.ImportDecryptResult
import app.aaps.core.interfaces.maintenance.ImportExportPrefs
import app.aaps.core.interfaces.maintenance.Prefs
import app.aaps.core.interfaces.maintenance.PrefsFile
import app.aaps.core.keys.BooleanNonKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.implementation.maintenance.ImportExportPrefsImpl
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/**
 * KUSI: test app. Settings import and export of the test build: the stock ones, with these changes.
 *
 * - An imported file is filtered by [KusiTestRules.filterImport] before the preview and before it is applied: pump
 *   selection and pump driver keys (the pod pairing keys of a 3.4 export), Nightscout URL, secret and token, SMS numbers,
 *   Tidepool, Open Humans and Google Drive logins, the real app's AAPS directory and the switches of the forbidden
 *   plugins never reach the test app. Nightscout upload, client control, Firebase and every cloud export are written off.
 * - Nothing goes to the cloud and nothing is read from it: the Google Drive folders are the real app's too. The stock
 *   export reads its destinations from the preferences itself (not through [getExportConfig]), so the cloud switches are
 *   written off before every export, and after every destination change (the stock "at least one destination" rule
 *   turns the cloud on when local is turned off). [KusiTestCloudDirectoryManager] refuses the Google Drive sign-in, so
 *   the cloud storage type stays "local" and the cloud paths of the stock code are never taken.
 *
 * Where the files go is [KusiTestFileListProvider]'s rule: only into a folder with "test" in its name.
 */
@ContributesBinding(AppScope::class, replaces = [ImportExportPrefsImpl::class])
@SingleIn(AppScope::class)
@Inject
class KusiTestImportExportPrefs(
    private val delegate: ImportExportPrefsImpl,
    private val preferences: Preferences,
    private val aapsLogger: AAPSLogger
) : ImportExportPrefs by delegate {

    override fun decryptImportFile(file: PrefsFile, password: String): ImportDecryptResult =
        when (val result = delegate.decryptImportFile(file, password)) {
            is ImportDecryptResult.Success -> result.copy(prefs = filtered(result.prefs))
            else                           -> result
        }

    override fun previewImport(prefs: Prefs, keepPumpSettings: Boolean): ImportExportPrefs.ImportOutcome =
        delegate.previewImport(filtered(prefs), keepPumpSettings)

    override suspend fun executeImport(prefs: Prefs, keepPumpSettings: Boolean): ImportExportPrefs.ImportOutcome =
        delegate.executeImport(filtered(prefs), keepPumpSettings)

    // ---- No cloud ----

    override fun getExportConfig(): ExportConfig =
        delegate.getExportConfig().copy(isCloudActive = false, isCloudError = false, settingsLocal = true, settingsCloud = false, logCloud = false, csvCloud = false)

    override fun prepareExport(): ExportPreparation? {
        noCloud()
        return delegate.prepareExport()
    }

    override suspend fun executeExport(password: String): ExportResult {
        noCloud()
        return delegate.executeExport(password)
    }

    override fun exportSharedPreferencesNonInteractive(password: String): Boolean {
        noCloud()
        return delegate.exportSharedPreferencesNonInteractive(password)
    }

    override fun exportUserEntriesCsv() {
        noCloud()
        delegate.exportUserEntriesCsv()
    }

    override suspend fun executeCsvExport(): ExportResult {
        noCloud()
        return delegate.executeCsvExport()
    }

    override fun setSettingsLocalEnabled(enabled: Boolean) {
        delegate.setSettingsLocalEnabled(enabled)
        noCloud()
    }

    override fun setSettingsCloudEnabled(enabled: Boolean) {
        delegate.setSettingsCloudEnabled(false)
        noCloud()
    }

    override fun setLogEmailEnabled(enabled: Boolean) {
        delegate.setLogEmailEnabled(enabled)
        noCloud()
    }

    override fun setLogCloudEnabled(enabled: Boolean) {
        delegate.setLogCloudEnabled(false)
        noCloud()
    }

    override fun setCsvLocalEnabled(enabled: Boolean) {
        delegate.setCsvLocalEnabled(enabled)
        noCloud()
    }

    override fun setCsvCloudEnabled(enabled: Boolean) {
        delegate.setCsvCloudEnabled(false)
        noCloud()
    }

    override suspend fun getCloudImportFiles(pageToken: String?): Pair<List<PrefsFile>, String?> = Pair(emptyList(), null)

    override suspend fun getCloudImportFileCount(): Int = 0

    /** Cloud destinations off; settings, CSV and logs go the local way (the stock code falls back to it anyway). */
    private fun noCloud() {
        preferences.put(BooleanNonKey.ExportSettingsCloudEnabled, false)
        preferences.put(BooleanNonKey.ExportLogCloudEnabled, false)
        preferences.put(BooleanNonKey.ExportCsvCloudEnabled, false)
        preferences.put(BooleanNonKey.ExportAllCloudEnabled, false)
        preferences.put(BooleanNonKey.ExportSettingsLocalEnabled, true)
        preferences.put(BooleanNonKey.ExportCsvLocalEnabled, true)
        preferences.put(BooleanNonKey.ExportLogEmailEnabled, true)
    }

    private fun filtered(prefs: Prefs): Prefs {
        val result = KusiTestRules.filterImport(prefs.values)
        if (result.removed.isNotEmpty()) aapsLogger.info(LTag.CORE, "KUSI test app: import without ${result.removed.size} keys: ${result.removed}")
        return prefs.copy(values = result.values)
    }
}
