package app.aaps.implementation.maintenance.migration.kusi

import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.interfaces.AppPlatform
import app.aaps.core.keys.kusi.KusiHistoryIntKey
import app.aaps.core.keys.kusi.KusiHistoryIntNonKey
import app.aaps.implementation.maintenance.kusi.KusiHistoryKeep
import app.aaps.implementation.maintenance.migration.FileKeyValueStore
import app.aaps.implementation.maintenance.migration.PreferenceMigrations
import app.aaps.implementation.sharedPreferences.PreferencesImpl
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * KUSI: the history days of the kusi 3.4 build (`maintenance_cleanup_days`) are carried over to
 * `kusi_history_keep_days` on the update in place and on a settings import. See [KusiHistoryDaysMigration].
 */
class KusiHistoryDaysMigrationTest {

    private val old = KusiHistoryDaysMigration.OLD_KEY
    private val new = KusiHistoryDaysMigration.NEW_KEY
    private val logger = mock<AAPSLogger>()

    private fun migrated(vararg values: Pair<String, Any?>): FileKeyValueStore =
        FileKeyValueStore(mapOf(*values)).also { KusiHistoryDaysMigration.migrate(it, logger) }

    private fun preferences(store: FileKeyValueStore): PreferencesImpl {
        val config = mock<Config>()
        whenever(config.APS).thenReturn(true)
        whenever(config.AAPSCLIENT).thenReturn(false)
        whenever(config.platform).thenReturn(AppPlatform.Android)
        return PreferencesImpl(store, { mock() }, { mock() }, { mock() }, mock(), config, mock())
    }

    private fun preferenceMigrations(): PreferenceMigrations {
        val config = mock<Config>()
        whenever(config.APS).thenReturn(true)
        val dateUtil = mock<DateUtil>()
        whenever(dateUtil.now()).thenReturn(1_700_000_000_000L)
        return PreferenceMigrations(logger, config, mock<PersistenceLayer>(), dateUtil, mock<ProfileUtil>())
    }

    @Test fun `the names are the 3_4 key and the kusi key of the port`() {
        // IntKey.MaintenanceCleanupDays("maintenance_cleanup_days", 93, 7, 93, defaultedBySM = true) of feature/kusi/3.4.2.6
        assertThat(old).isEqualTo("maintenance_cleanup_days")
        assertThat(new).isEqualTo("kusi_history_keep_days")
        assertThat(new).isEqualTo(KusiHistoryIntKey.KeepDays.key)
    }

    // ----- the owner's value -----

    @Test fun `the owner's 14 days become 16, the floor of the port, in every stored form`() {
        for (stored in listOf<Any>(14, 14L, "14", " 14 ", 14.0f, 14.0, "14.0")) {
            val store = migrated(old to stored)
            assertThat(store.getAll()[new]).isEqualTo(16)
            assertThat(store.contains(old)).isFalse()
        }
    }

    @Test fun `the whole way on an update in place - stored 14, migrations at the start, then the days the cleanup keeps`() = runTest {
        val store = FileKeyValueStore(mapOf("simple_mode" to false, old to 14, "smbmaxminutes" to 240))
        preferenceMigrations().migrate(store)
        val prefs = preferences(store)
        assertThat(prefs.get(KusiHistoryIntKey.KeepDays)).isEqualTo(16)
        assertThat(KusiHistoryKeep.keepDays(prefs)).isEqualTo(16L)
        assertThat(store.contains(old)).isFalse()
        // other settings are not touched
        assertThat(store.getAll()["smbmaxminutes"]).isEqualTo(240)
    }

    @Test fun `the whole way on an import of a 3_4 export file, where every value is text`() = runTest {
        val store = FileKeyValueStore(mapOf("simple_mode" to "false", old to "14"))
        preferenceMigrations().migrate(store)
        assertThat(store.asTextMap()[new]).isEqualTo("16")
        assertThat(store.asTextMap().containsKey(old)).isFalse()
        assertThat(KusiHistoryKeep.keepDays(preferences(store))).isEqualTo(16L)
    }

    // ----- other values -----

    @Test fun `a value inside the limits is carried over as it is`() {
        assertThat(migrated(old to 16).getAll()[new]).isEqualTo(16)
        assertThat(migrated(old to 30).getAll()[new]).isEqualTo(30)
        assertThat(migrated(old to "93").getAll()[new]).isEqualTo(93)
    }

    @Test fun `a value below the floor becomes 16, above the limit 186`() {
        assertThat(migrated(old to 7).getAll()[new]).isEqualTo(16)
        assertThat(migrated(old to 10).getAll()[new]).isEqualTo(16)
        assertThat(migrated(old to 15).getAll()[new]).isEqualTo(16)
        assertThat(migrated(old to 1).getAll()[new]).isEqualTo(16)
        assertThat(migrated(old to 400).getAll()[new]).isEqualTo(186)
        assertThat(migrated(old to Long.MAX_VALUE).getAll()[new]).isEqualTo(186)
    }

    @Test fun `zero or a negative value is no number of days - removed, the default 186 applies`() {
        for (stored in listOf<Any>(0, -5, "0", "-14")) {
            val store = migrated(old to stored)
            assertThat(store.contains(new)).isFalse()
            assertThat(store.contains(old)).isFalse()
            assertThat(KusiHistoryKeep.keepDays(preferences(store))).isEqualTo(186L)
        }
    }

    @Test fun `a value that is no whole number is left in place, the default 186 applies`() {
        for (stored in listOf<Any?>("abc", "", "14.5", 14.5, true, null, Double.NaN)) {
            val store = migrated(old to stored)
            assertThat(store.contains(new)).isFalse()
            assertThat(store.contains(old)).isTrue()
            assertThat(KusiHistoryKeep.keepDays(preferences(store))).isEqualTo(186L)
        }
    }

    // ----- once -----

    @Test fun `without the 3_4 key nothing happens`() {
        assertThat(migrated().getAll()).isEmpty()
        val store = migrated(new to 30)
        assertThat(store.getAll()).containsExactly(new, 30)
    }

    @Test fun `a value set in the port wins over the 3_4 value`() {
        val store = migrated(old to 14, new to 60)
        assertThat(store.getAll()[new]).isEqualTo(60)
        assertThat(store.contains(old)).isFalse()
    }

    @Test fun `it runs once - a later change in the port is not overwritten on the next start`() {
        val store = migrated(old to 14)
        store.putInt(new, 45)
        KusiHistoryDaysMigration.migrate(store, logger)
        assertThat(store.getAll()[new]).isEqualTo(45)
    }

    @Test fun `a user who never set it in 3_4 gets the stock 186 days`() = runTest {
        val store = FileKeyValueStore(mapOf("simple_mode" to false))
        preferenceMigrations().migrate(store)
        assertThat(store.contains(new)).isFalse()
        assertThat(KusiHistoryKeep.keepDays(preferences(store))).isEqualTo(186L)
    }

    // ----- exported with the settings -----

    @Test fun `the setting is exported, the old name and the phone's state are not`() {
        val prefs = preferences(FileKeyValueStore(mapOf(new to 16)))
        assertThat(prefs.isExportableKey(new)).isTrue()
        assertThat(prefs.isExportableKey(old)).isFalse()
        assertThat(prefs.isExportableKey(KusiHistoryIntNonKey.LastKeepDays.key)).isFalse()
    }

    @Test fun `simple mode gives the stock days whatever is stored`() {
        val prefs = preferences(FileKeyValueStore(mapOf("simple_mode" to true, new to 16)))
        assertThat(KusiHistoryKeep.keepDays(prefs)).isEqualTo(186L)
    }
}
