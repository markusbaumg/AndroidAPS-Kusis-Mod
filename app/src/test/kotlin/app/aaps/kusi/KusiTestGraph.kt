package app.aaps.kusi

import android.content.Context
import app.aaps.core.interfaces.di.MetroMemberInjector
import app.aaps.core.objects.di.CoreObjectsGraph
import app.aaps.database.di.DatabaseConfig
import app.aaps.di.ExternalOptionsOverride
import app.aaps.di.metro.AppRootGraph
import app.aaps.settingsstore.AndroidStorage
import dev.zacsweers.metro.createGraphFactory
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.mockito.Answers
import org.mockito.kotlin.mock
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * KUSI: graph-test isolation. The app graph for a kusi test, built and closed so that the test neither depends on the
 * test classes that ran before it in the same test JVM nor disturbs the ones after it. Which classes share a JVM, and
 * in which order, depends on the fork count and the order the file system lists the class files in, so such a leak
 * shows on one machine and not on another (Kusi CI run 46414534392, 2 forks: 9 failures; each class passed alone).
 *
 * Built like `app.aaps.di.metro.testRoot()` (same factory arguments), with two differences:
 *
 * - **A settings store of its own.** The graph's store is `AndroidStorage`'s, a static that `useForTests` fills only
 *   while it is empty, so every graph in a JVM gets the store mock of the first one. `TestBase` clears all inline
 *   mocks after each of its tests (`Mockito.framework().clearInlineMocks()`); from then on that mock throws
 *   `DisabledMockException`, here from `InsulinImpl.<init>`, which writes the bootstrapped insulin while the plugins are
 *   built. So this graph gets a fresh store mock, and [close] puts the previous one back: the tests after it find the
 *   static as they would without this test.
 * - **An application scope that keeps what the graph's background work throws.** Building the plugins starts work in
 *   the application scope (`ProfileFunctionImpl` reads the running insulin from the in-memory database), and in a
 *   plain JVM test the database cannot open (no native SQLite). Without a handler those exceptions go to the global
 *   handlers, and once a `runTest` has run in the JVM, kotlinx-coroutines-test keeps them and fails the next `runTest`
 *   with `UncaughtExceptionsBeforeTest` (PersistentNotificationPluginTest in that CI run). Here the scope's handler keeps
 *   them in [backgroundFailures], and [close] cancels the scope, so nothing of this graph runs on after the test.
 */
internal class KusiTestGraph : AutoCloseable {

    /** What the graph's background work threw. Not asserted: the database cannot open in a plain JVM test. */
    val backgroundFailures = ConcurrentLinkedQueue<Throwable>()

    private val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob() + CoroutineExceptionHandler { _, e -> backgroundFailures += e })

    private val previousStore: Any? = storeField.get(null)

    val root: AppRootGraph

    init {
        storeField.set(null, null)
        // The store type is inferred from useForTests, as in KusiTestAppGraphTest
        AndroidStorage.useForTests(mock(defaultAnswer = Answers.RETURNS_MOCKS))
        root = try {
            createGraphFactory<AppRootGraph.Factory>().create(
                scope,
                mock<Context>(defaultAnswer = Answers.RETURNS_MOCKS),
                mock<MetroMemberInjector>(defaultAnswer = Answers.RETURNS_MOCKS),
                DatabaseConfig.IN_MEMORY,
                ExternalOptionsOverride.NONE,
                CoreObjectsGraph
            )
        } catch (e: Throwable) {
            close()
            throw e
        }
    }

    override fun close() {
        scope.cancel()
        storeField.set(null, previousStore)
    }

    private companion object {

        /** `AndroidStorage.opened`: private, and the only way back to an empty store between graphs. */
        val storeField = AndroidStorage::class.java.getDeclaredField("opened").apply { isAccessible = true }
    }
}
