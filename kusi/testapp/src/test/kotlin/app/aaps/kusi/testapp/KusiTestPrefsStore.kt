package app.aaps.kusi.testapp

import app.aaps.core.interfaces.configuration.Config
import app.aaps.implementation.maintenance.migration.FileKeyValueStore
import app.aaps.implementation.sharedPreferences.PreferencesImpl
import org.mockito.kotlin.mock

/**
 * The real PreferencesImpl over an in-memory store, so a test sees what get() answers after the test app's writes
 * (simple mode included), and the stock code reads what the decorators wrote.
 */
class KusiTestPrefsStore(values: Map<String, Any?> = emptyMap()) {

    val store = FileKeyValueStore(values)
    val preferences = PreferencesImpl(
        sp = store,
        profileUtil = { mock() },
        profileFunction = { mock() },
        hardLimits = { mock() },
        persistenceLayer = mock(),
        config = mock<Config>(),
        dateUtil = mock()
    )
}
