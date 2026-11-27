package app.aaps.kusi.testapp

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.maintenance.CloudDirectoryManager
import app.aaps.implementation.maintenance.cloud.CloudDirectoryManagerImpl
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/**
 * KUSI: test app. Cloud settings of the test build: the stock ones, but the Google Drive sign-in and setup are refused.
 *
 * The Google Drive folders (AAPS/settings, logs, user entries) are the owner's account, the same ones the real app
 * exports to and imports from. A test export there would be offered to the real app's cloud import. The cloud storage
 * type only turns to Google Drive in [completeAuth] and [setupCloudStorage]; with both refused it stays "local" (the
 * interlock writes it so at every start, an import cannot bring it in), and every cloud path of the stock code
 * (settings, CSV, log upload) is skipped because CloudStorageManager.isCloudStorageActive() is false.
 *
 * Clearing the cloud settings and going back to local stay as they are.
 */
@ContributesBinding(AppScope::class, replaces = [CloudDirectoryManagerImpl::class])
@SingleIn(AppScope::class)
@Inject
class KusiTestCloudDirectoryManager(
    private val delegate: CloudDirectoryManagerImpl,
    private val aapsLogger: AAPSLogger
) : CloudDirectoryManager by delegate {

    override fun enableAllCloudExport() {
        refused("enableAllCloudExport")
        delegate.resetExportToLocal()
    }

    override suspend fun testConnection(): Boolean = refused("testConnection").let { false }

    override suspend fun startAuth(): String? = refused("startAuth").let { null }

    override suspend fun waitForAuthCode(timeoutMs: Long): String? = refused("waitForAuthCode").let { null }

    override suspend fun completeAuth(authCode: String): Boolean = refused("completeAuth").let { false }

    override suspend fun setupCloudStorage(): Boolean = refused("setupCloudStorage").let { false }

    private fun refused(what: String) {
        aapsLogger.warn(LTag.CORE, "KUSI test app: cloud $what refused, no cloud in the test build")
    }
}
