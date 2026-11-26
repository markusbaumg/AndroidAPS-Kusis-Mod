package app.aaps.implementation.maintenance.migration.kusi

import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.IntKey
import app.aaps.implementation.maintenance.migration.FileKeyValueStore
import app.aaps.implementation.maintenance.migration.PreferenceMigrations
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * KUSI: `half_basal_exercise_target` of AutoISF 3.2.1 on AAPS 3.4 (a unit-aware double) becomes the whole
 * mg/dL number AAPS 4 reads. See [KusiHalfBasalTargetMigration].
 */
class KusiHalfBasalTargetMigrationTest {

    private val key = KusiHalfBasalTargetMigration.KEY
    private val logger = mock<AAPSLogger>()

    private fun storeOf(value: Any?) = FileKeyValueStore(mapOf(key to value))
    private fun migrated(value: Any?): FileKeyValueStore = storeOf(value).also { KusiHalfBasalTargetMigration.migrate(it, logger) }

    @Test fun `the key and limits are the ones of the 4_x key`() {
        assertThat(KusiHalfBasalTargetMigration.KEY).isEqualTo(IntKey.ApsAutoIsfHalfBasalExerciseTarget.key)
        assertThat(KusiHalfBasalTargetMigration.MIN_MGDL).isEqualTo(IntKey.ApsAutoIsfHalfBasalExerciseTarget.min)
        assertThat(KusiHalfBasalTargetMigration.MAX_MGDL).isEqualTo(IntKey.ApsAutoIsfHalfBasalExerciseTarget.max)
        assertThat(KusiHalfBasalTargetMigration.DEFAULT_MGDL).isEqualTo(IntKey.ApsAutoIsfHalfBasalExerciseTarget.defaultValue)
    }

    // ----- mmol/L forms -----

    @Test fun `a mmol value stored as text becomes mg per dL`() {
        val store = migrated("9")
        assertThat(store.getAll()[key]).isEqualTo(162)
    }

    @Test fun `a mmol value stored as a number becomes mg per dL`() {
        assertThat(migrated(9.0).getAll()[key]).isEqualTo(162)
        assertThat(migrated(9.0f).getAll()[key]).isEqualTo(162)
        assertThat(migrated(9).getAll()[key]).isEqualTo(162)
        assertThat(migrated(9L).getAll()[key]).isEqualTo(162)
    }

    @Test fun `mmol values are converted with the factor 18_0 of AAPS 3_4 and rounded`() {
        assertThat(migrated("8.9").getAll()[key]).isEqualTo(160)   // 160.2
        assertThat(migrated("6.7").getAll()[key]).isEqualTo(121)   // 120.6
        assertThat(migrated("11.1").getAll()[key]).isEqualTo(200)  // 199.8
        assertThat(migrated("10").getAll()[key]).isEqualTo(180)
    }

    @Test fun `a decimal comma is read`() {
        assertThat(migrated("8,9").getAll()[key]).isEqualTo(160)
    }

    // ----- mg/dL forms: what the 3.4 settings screen wrote -----

    @Test fun `a mg per dL float of the 3_4 settings screen becomes a whole number`() {
        assertThat(migrated(162.0f).getAll()[key]).isEqualTo(162)
        assertThat(migrated(160.2).getAll()[key]).isEqualTo(160)
        assertThat(migrated("162.0").getAll()[key]).isEqualTo(162)
    }

    @Test fun `a whole mg per dL number inside the limits is not touched and nothing is logged`() {
        val store = migrated(140)
        assertThat(store.getAll()[key]).isEqualTo(140)
        verify(logger, never()).info(any<LTag>(), any<String>())
        verify(logger, never()).warn(any<LTag>(), any<String>())
    }

    @Test fun `the limits themselves are kept`() {
        assertThat(migrated(120).getAll()[key]).isEqualTo(120)
        assertThat(migrated(200).getAll()[key]).isEqualTo(200)
        assertThat(migrated("120").getAll()[key]).isEqualTo(120)
        assertThat(migrated("200").getAll()[key]).isEqualTo(200)
    }

    // ----- out of range -----

    @Test fun `a value outside the limits in either unit is removed so the default applies`() {
        listOf<Any>(250, "250", 119, 201, 50.0, 36, 35.9, 2.0, 0, -9, "12", 6.5, Double.NaN, Double.POSITIVE_INFINITY, 1e300).forEach { value ->
            val store = migrated(value)
            assertThat(store.contains(key)).isFalse()
            assertThat(store.getInt(key, IntKey.ApsAutoIsfHalfBasalExerciseTarget.defaultValue)).isEqualTo(160)
        }
    }

    @Test fun `removing an out of range value is logged`() {
        migrated(250)
        verify(logger).warn(eq(LTag.CORE), any<String>())
    }

    @Test fun `a value that is not a number is left in place and logged`() {
        val store = migrated("abc")
        assertThat(store.getAll()[key]).isEqualTo("abc")
        verify(logger).warn(eq(LTag.CORE), any<String>())
        assertThat(migrated(true).getAll()[key]).isEqualTo(true)
    }

    // ----- one time -----

    @Test fun `nothing happens without the key`() {
        val store = FileKeyValueStore(mapOf("other" to 9))
        KusiHalfBasalTargetMigration.migrate(store, logger)
        assertThat(store.getAll()).containsExactly("other", 9)
    }

    @Test fun `a second run changes nothing`() {
        val store = migrated("9")
        KusiHalfBasalTargetMigration.migrate(store, logger)
        KusiHalfBasalTargetMigration.migrate(store, logger)
        assertThat(store.getAll()[key]).isEqualTo(162)
        verify(logger).info(eq(LTag.CORE), any<String>()) // once, by the first run
    }

    @Test fun `the migrated value survives the text form of an import file`() {
        val store = migrated("9")
        assertThat(store.asTextMap()[key]).isEqualTo("162")
        // the import reads the text back as an Int, and the migration leaves it alone
        assertThat(migrated("162").getAll()[key]).isEqualTo(162)
    }

    // ----- the hook: start-up and import both run PreferenceMigrations.migrate -----

    private fun preferenceMigrations(): PreferenceMigrations {
        val config = mock<Config>()
        whenever(config.APS).thenReturn(true)
        val dateUtil = mock<DateUtil>()
        whenever(dateUtil.now()).thenReturn(1_700_000_000_000L)
        return PreferenceMigrations(logger, config, mock<PersistenceLayer>(), dateUtil, mock<ProfileUtil>())
    }

    @Test fun `the preference migrations convert a 3_4 mmol value`() = runTest {
        val store = storeOf("9")
        preferenceMigrations().migrate(store)
        assertThat(store.getInt(key, 160)).isEqualTo(162)
    }

    @Test fun `the preference migrations convert the float the 3_4 settings screen wrote`() = runTest {
        val store = storeOf(162.0)
        preferenceMigrations().migrate(store)
        assertThat(store.getAll()[key]).isEqualTo(162)
    }
}
