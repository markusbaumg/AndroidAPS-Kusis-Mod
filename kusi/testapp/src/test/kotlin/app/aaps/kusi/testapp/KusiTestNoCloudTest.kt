package app.aaps.kusi.testapp

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.maintenance.CloudStorageProvider
import app.aaps.core.interfaces.maintenance.FileListProvider
import app.aaps.core.interfaces.maintenance.ImportExportPrefs
import app.aaps.core.interfaces.protection.ExportPasswordDataStore
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.keys.BooleanNonKey
import app.aaps.implementation.maintenance.ImportExportPrefsImpl
import app.aaps.implementation.maintenance.cloud.CloudDirectoryManagerImpl
import app.aaps.implementation.maintenance.cloud.CloudStorageManager
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * The settings export of the test build never reaches the cloud, proven through the STOCK export code: a real
 * ImportExportPrefsImpl over a real PreferencesImpl, with a cloud that reports itself active and signed in. The stock
 * code reads its destinations from the preferences itself, so a decorator that only answered getExportConfig would
 * not be enough (the controls show the stock code does go to the cloud in the same state).
 */
class KusiTestNoCloudTest {

    private val logger = mock<AAPSLogger>()
    private val prefs = KusiTestPrefsStore()
    private val provider = mock<CloudStorageProvider>()
    private val cloud = mock<CloudStorageManager>()
    private val files = mock<FileListProvider>()
    private val rh = mock<ResourceHelper>()
    private val passwords = mock<ExportPasswordDataStore>()

    /** The stock unattended export uploads in appScope.launch(Dispatchers.IO); the tests wait for what it launched. */
    private val appJob = SupervisorJob()
    private suspend fun launchedWorkDone() = appJob.children.toList().forEach { it.join() }

    private val stock: ImportExportPrefsImpl

    init {
        whenever(cloud.isCloudStorageActive()).thenReturn(true)
        whenever(cloud.getActiveProvider()).thenReturn(provider)
        whenever(cloud.hasAnyCloudCredentials()).thenReturn(true)
        whenever(provider.hasValidCredentials()).thenReturn(true)
        whenever(provider.displayName).thenReturn("Google Drive")
        whenever(rh.gs(any<Int>())).thenReturn("text")
        whenever(passwords.getPasswordFromDataStore()).thenReturn(Triple("", false, false))
        stock = ImportExportPrefsImpl(
            aapsLogger = logger, rh = rh, sp = prefs.store, preferences = prefs.preferences, config = mock(), persistenceLayer = mock(),
            rxBus = mock(), exportPasswordDataStore = passwords, encryptedPrefsFormat = mock(), prefFileList = files, dateUtil = mock(),
            uiInteraction = mock(), context = mock(), dataInbox = mock(), activePlugin = mock(),
            appScope = CoroutineScope(Dispatchers.Unconfined + appJob), cloudStorageManager = cloud,
            userEntryPresentationHelper = mock(), storage = mock(), cryptoUtil = mock(), applier = mock()
        )
    }

    private val decorator = KusiTestImportExportPrefs(stock, prefs.preferences, logger)

    /** The owner unticks "Local": the stock rule "at least one destination" turns the cloud on. */
    private fun untickLocal(target: ImportExportPrefs) = target.setSettingsLocalEnabled(false)

    private fun assertCloudNotUsed() = runBlocking {
        verify(provider, never()).testConnection()
        verify(provider, never()).uploadFileToPath(any(), any(), any(), any())
        verify(provider, never()).uploadFile(any(), any(), any())
    }

    @Test
    fun `control - the stock export goes to the cloud once Local is unticked`(): Unit = runBlocking {
        untickLocal(stock)
        assertThat(prefs.preferences.get(BooleanNonKey.ExportSettingsCloudEnabled)).isTrue()

        stock.prepareExport()
        val result = stock.executeExport("password")

        verify(provider).testConnection()
        assertThat(result.cloudSuccess).isNotNull()
    }

    @Test
    fun `the test build's manual export stays local even after Local was unticked`(): Unit = runBlocking {
        untickLocal(decorator)
        assertThat(prefs.preferences.get(BooleanNonKey.ExportSettingsCloudEnabled)).isFalse()

        decorator.prepareExport()
        val result = decorator.executeExport("password")

        assertCloudNotUsed()
        assertThat(result.cloudSuccess).isNull()
        verify(files).newPreferenceFile()
    }

    @Test
    fun `the test build's manual export stays local when the cloud switch was stored on some other way`(): Unit = runBlocking {
        // CloudDirectoryManagerImpl.enableAllCloudExport writes it so, the stock decorator surface does not see it
        prefs.preferences.put(BooleanNonKey.ExportSettingsCloudEnabled, true)
        prefs.preferences.put(BooleanNonKey.ExportSettingsLocalEnabled, false)

        decorator.prepareExport()
        val result = decorator.executeExport("password")

        assertCloudNotUsed()
        assertThat(result.cloudSuccess).isNull()
    }

    @Test
    fun `control - the stock unattended export (automation) goes to the cloud`(): Unit = runBlocking {
        prefs.preferences.put(BooleanNonKey.ExportSettingsCloudEnabled, true)

        stock.exportSharedPreferencesNonInteractive("password")
        launchedWorkDone()

        verify(provider).testConnection()
    }

    @Test
    fun `the test build's unattended export (automation) stays local`(): Unit = runBlocking {
        prefs.preferences.put(BooleanNonKey.ExportSettingsCloudEnabled, true)

        decorator.exportSharedPreferencesNonInteractive("password")
        launchedWorkDone()

        assertCloudNotUsed()
        verify(files).newPreferenceFile()
    }

    @Test
    fun `unticking the local CSV export does not turn the cloud on`() {
        decorator.setCsvLocalEnabled(false)

        assertThat(prefs.preferences.get(BooleanNonKey.ExportCsvCloudEnabled)).isFalse()
        assertThat(prefs.preferences.get(BooleanNonKey.ExportCsvLocalEnabled)).isTrue()
    }

    @Test
    fun `the Google Drive sign-in and setup are refused, so the storage type never turns to the cloud`(): Unit = runBlocking {
        val stockCloud = mock<CloudDirectoryManagerImpl>()
        val manager = KusiTestCloudDirectoryManager(stockCloud, logger)

        assertThat(manager.startAuth()).isNull()
        assertThat(manager.waitForAuthCode(1000)).isNull()
        assertThat(manager.completeAuth("code")).isFalse()
        assertThat(manager.setupCloudStorage()).isFalse()
        assertThat(manager.testConnection()).isFalse()
        manager.enableAllCloudExport()

        verify(stockCloud).resetExportToLocal()
        verify(stockCloud, never()).enableAllCloudExport()
        verify(stockCloud, never()).completeAuth(any())
        verify(stockCloud, never()).setupCloudStorage()
        verify(stockCloud, never()).startAuth()
    }

    @Test
    fun `clearing the cloud settings still works`() {
        val stockCloud = mock<CloudDirectoryManagerImpl>()
        KusiTestCloudDirectoryManager(stockCloud, logger).clearCloudSettings()
        verify(stockCloud).clearCloudSettings()
    }
}
