package app.aaps.kusi.testapp

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.maintenance.ExportConfig
import app.aaps.core.interfaces.maintenance.ImportDecryptResult
import app.aaps.core.interfaces.maintenance.ImportExportPrefs
import app.aaps.core.interfaces.maintenance.PrefsFile
import app.aaps.core.interfaces.maintenance.Prefs
import app.aaps.implementation.maintenance.ImportExportPrefsImpl
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/**
 * KUSI: test app. Settings import and export of the test build: the stock ones, with two changes.
 *
 * - An imported file is filtered by [KusiTestRules.filterImport] before the preview and before it is applied: pump
 *   selection and pump driver keys (the pod pairing keys of a 3.4 export), Nightscout URL, secret and token, SMS numbers,
 *   Tidepool and Open Humans logins and the switches of the forbidden plugins never reach the test app. Nightscout upload,
 *   client control, Firebase and the cloud export are written off.
 * - The settings export never goes to the cloud: that folder would be shared with the real app.
 *
 * The real app's files are only read, never written: the test app has its own AAPS directory setting.
 */
@ContributesBinding(AppScope::class, replaces = [ImportExportPrefsImpl::class])
@SingleIn(AppScope::class)
@Inject
class KusiTestImportExportPrefs(
    private val delegate: ImportExportPrefsImpl,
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

    override fun setSettingsCloudEnabled(enabled: Boolean) = delegate.setSettingsCloudEnabled(false)

    override fun getExportConfig(): ExportConfig = delegate.getExportConfig().copy(settingsCloud = false)

    private fun filtered(prefs: Prefs): Prefs {
        val result = KusiTestRules.filterImport(prefs.values)
        if (result.removed.isNotEmpty()) aapsLogger.info(LTag.CORE, "KUSI test app: import without ${result.removed.size} keys: ${result.removed}")
        return prefs.copy(values = result.values)
    }
}
