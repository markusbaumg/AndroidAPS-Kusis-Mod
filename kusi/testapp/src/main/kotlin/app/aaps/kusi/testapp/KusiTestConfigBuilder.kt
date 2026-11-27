package app.aaps.kusi.testapp

import app.aaps.core.interfaces.configuration.ConfigBuilder
import app.aaps.plugins.configuration.configBuilder.ConfigBuilderImpl
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Job

/**
 * KUSI: test app. ConfigBuilder of the test build: the stock one, with [KusiTestInterlock] run in front of the two calls
 * that start plugins from the stored configuration. Only in the test build (this module is only there).
 *
 * MainApp sets the plugin list and calls [initialize] right after it, so the interlock sees every plugin before any of
 * them starts. After a settings import ImportExportPrefsImpl calls [applyConfiguration]; the interlock runs again first,
 * so an imported switch cannot start a forbidden plugin either.
 */
@ContributesBinding(AppScope::class, replaces = [ConfigBuilderImpl::class])
@SingleIn(AppScope::class)
@Inject
class KusiTestConfigBuilder(
    private val delegate: ConfigBuilderImpl,
    private val interlock: KusiTestInterlock,
    private val banner: KusiTestBanner
) : ConfigBuilder by delegate {

    override fun initialize(): List<Job> {
        interlock.apply()
        banner.start()
        return delegate.initialize()
    }

    override suspend fun applyConfiguration() {
        interlock.apply()
        delegate.applyConfiguration()
    }
}
