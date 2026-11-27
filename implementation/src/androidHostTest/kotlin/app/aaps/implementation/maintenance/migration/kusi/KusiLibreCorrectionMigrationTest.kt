package app.aaps.implementation.maintenance.migration.kusi

import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.sharedPreferences.KeyValueStore
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.DoubleKey
import app.aaps.implementation.maintenance.migration.FileKeyValueStore
import app.aaps.implementation.maintenance.migration.PreferenceMigrations
import app.aaps.implementation.maintenance.migration.kusi.KusiLibreCorrectionMigration.NEW_OFFSET
import app.aaps.implementation.maintenance.migration.kusi.KusiLibreCorrectionMigration.NEW_SLOPE
import app.aaps.implementation.maintenance.migration.kusi.KusiLibreCorrectionMigration.OLD_KEYS
import app.aaps.implementation.maintenance.migration.kusi.KusiLibreCorrectionMigration.OLD_LAST_TIME
import app.aaps.implementation.maintenance.migration.kusi.KusiLibreCorrectionMigration.OLD_OFFSET
import app.aaps.implementation.maintenance.migration.kusi.KusiLibreCorrectionMigration.OLD_SLOPE
import app.aaps.implementation.maintenance.migration.kusi.KusiLibreCorrectionMigration.OLD_SMOOTHING
import app.aaps.implementation.maintenance.migration.kusi.KusiLibreCorrectionMigration.RECENT_MS
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * KUSI: the fixed CGM correction of AutoISF 3.2.1 (`fslCal_Slope`, `fslCal_Offset`) moves to the correction keys
 * of the port, once, and only when 3.4 really applied it to the sensor in use. See [KusiLibreCorrectionMigration].
 */
class KusiLibreCorrectionMigrationTest {

    private val logger = mock<AAPSLogger>()

    /** The time of the start (or import) that runs the migration. */
    private val now = 1_700_000_000_000L
    private val minute = 60_000L

    /**
     * The store of the phone at start-up. Not a [FileKeyValueStore], which is what an import hands the
     * migrations; the values are kept in one only because it is a plain map store.
     */
    private class DeviceStore(values: Map<String, Any?>) : KeyValueStore by FileKeyValueStore(values)

    /**
     * What the store of a 3.4 user who used the correction holds right after an update in place: not in simple
     * mode, and the last value went through the correction 5 minutes ago.
     */
    private fun applied34(units: String = "mg/dl", vararg values: Pair<String, Any?>) = mapOf<String, Any?>(
        "units" to units, "simple_mode" to false, OLD_LAST_TIME to now - 5 * minute,
        "fsl_last_raw" to 132.0, "fsl_last_smooth" to 131.5
    ) + values

    /** Migrated at start-up. */
    private fun migrated(values: Map<String, Any?>): KeyValueStore =
        DeviceStore(values).also { KusiLibreCorrectionMigration.migrate(it, logger, now) }

    private fun KeyValueStore.oldKeysLeft() = OLD_KEYS.filter { it in getAll() }

    private fun warned(text: String) = verify(logger).warn(eq(LTag.CORE), argThat<String> { contains(text) })

    @Test fun `the new keys are the correction keys of the port, with the same limits`() {
        assertThat(NEW_SLOPE).isEqualTo(DoubleKey.BgSourceCorrectionSlope.key)
        assertThat(NEW_OFFSET).isEqualTo(DoubleKey.BgSourceCorrectionOffset.key)
        assertThat(KusiLibreCorrectionMigration.SLOPE_MIN).isEqualTo(DoubleKey.BgSourceCorrectionSlope.min)
        assertThat(KusiLibreCorrectionMigration.SLOPE_MAX).isEqualTo(DoubleKey.BgSourceCorrectionSlope.max)
        assertThat(KusiLibreCorrectionMigration.OFFSET_MIN_MGDL).isEqualTo(DoubleKey.BgSourceCorrectionOffset.min)
        assertThat(KusiLibreCorrectionMigration.OFFSET_MAX_MGDL).isEqualTo(DoubleKey.BgSourceCorrectionOffset.max)
        assertThat(DoubleKey.BgSourceCorrectionSlope.defaultValue).isEqualTo(1.0)
        assertThat(DoubleKey.BgSourceCorrectionOffset.defaultValue).isEqualTo(0.0)
    }

    // ----- migrated -----

    @Test fun `a mg per dL correction is copied as it is`() {
        val store = migrated(applied34("mg/dl", OLD_SLOPE to "1.1", OLD_OFFSET to "20"))
        assertThat(store.getAll()[NEW_SLOPE]).isEqualTo(1.1)
        assertThat(store.getAll()[NEW_OFFSET]).isEqualTo(20.0)
        assertThat(store.oldKeysLeft()).isEmpty()
    }

    @Test fun `a mmol offset becomes mg per dL with the factor 18_0 of AAPS 3_4`() {
        val store = migrated(applied34("mmol", OLD_SLOPE to "1.0", OLD_OFFSET to "1.5"))
        assertThat(store.getAll()[NEW_OFFSET]).isEqualTo(27.0)
        // slope 1.0 is the default of the port, nothing to write
        assertThat(store.getAll()).doesNotContainKey(NEW_SLOPE)
        assertThat(migrated(applied34("mmol", OLD_OFFSET to "-0.1")).getAll()[NEW_OFFSET]).isEqualTo(-1.8)
    }

    @Test fun `every units text other than mg per dl is mmol, as in AAPS 3_4`() {
        assertThat(migrated(applied34("mmol/l", OLD_OFFSET to "1")).getAll()[NEW_OFFSET]).isEqualTo(18.0)
        assertThat(migrated(applied34("mg/dl", OLD_OFFSET to "1")).getAll()[NEW_OFFSET]).isEqualTo(1.0)
        // no units stored: the 3.4 default mg/dl
        assertThat(migrated(applied34("mg/dl", OLD_OFFSET to "1") - "units").getAll()[NEW_OFFSET]).isEqualTo(1.0)
    }

    @Test fun `values outside the limits of the port are clamped, with a warning`() {
        val store = migrated(applied34("mmol", OLD_SLOPE to "2.0", OLD_OFFSET to "3"))
        assertThat(store.getAll()[NEW_SLOPE]).isEqualTo(1.5)
        assertThat(store.getAll()[NEW_OFFSET]).isEqualTo(50.0)
        warned("slope 2.0 is outside")
        warned("offset 54.0 mg/dL is outside")
    }

    @Test fun `the typed forms of the device store are read exactly`() {
        val store = migrated(applied34("mg/dl", OLD_SLOPE to 1.05f, OLD_OFFSET to 12))
        assertThat(store.getAll()[NEW_SLOPE]).isEqualTo(1.05)
        assertThat(store.getAll()[NEW_OFFSET]).isEqualTo(12.0)
    }

    @Test fun `a correction that went through 3_4 just inside the 3 hours is copied`() {
        val store = migrated(applied34("mg/dl", OLD_OFFSET to "20", OLD_LAST_TIME to now - RECENT_MS))
        assertThat(store.getAll()[NEW_OFFSET]).isEqualTo(20.0)
        assertThat(RECENT_MS).isEqualTo(3 * 60 * minute)
    }

    @Test fun `a slope alone is copied without an offset`() {
        val store = migrated(applied34("mg/dl", OLD_SLOPE to "0.9"))
        assertThat(store.getAll()[NEW_SLOPE]).isEqualTo(0.9)
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
    }

    // ----- not migrated -----

    @Test fun `a neutral correction is not copied`() {
        val store = migrated(applied34("mg/dl", OLD_SLOPE to "1.0", OLD_OFFSET to "0"))
        assertThat(store.getAll()).doesNotContainKey(NEW_SLOPE)
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
        assertThat(store.oldKeysLeft()).isEmpty()
    }

    @Test fun `nothing is copied when 3_4 was in simple mode, where it ignored the values`() {
        val store = migrated(applied34("mg/dl", OLD_SLOPE to "1.2", OLD_OFFSET to "30", "simple_mode" to true))
        assertThat(store.getAll()).doesNotContainKey(NEW_SLOPE)
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
        assertThat(store.oldKeysLeft()).isEmpty()
        warned("simple mode is on")
        // simple mode not stored: the default of 3.4 is on
        val noMode = migrated(applied34("mg/dl", OLD_OFFSET to "30") - "simple_mode")
        assertThat(noMode.getAll()).doesNotContainKey(NEW_OFFSET)
    }

    @Test fun `nothing is copied when 3_4 never applied the correction`() {
        val store = migrated(applied34("mg/dl", OLD_OFFSET to "30") - OLD_LAST_TIME)
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
        assertThat(store.oldKeysLeft()).isEmpty()
        warned("3.4 never applied it")
        assertThat(migrated(applied34("mg/dl", OLD_OFFSET to "30", OLD_LAST_TIME to -1L)).getAll()).doesNotContainKey(NEW_OFFSET)
    }

    @Test fun `nothing is copied when the last corrected value is older than 3 hours, the values are logged to set by hand`() {
        // 3.4 wrote fsl_last_time_raw for every value without raw of Libre 2/3 or G7 and never cleared it: a stale
        // one only shows that some value went through the correction once. The source may have changed since.
        val store = migrated(applied34("mmol", OLD_SLOPE to "1.1", OLD_OFFSET to "1.5", OLD_LAST_TIME to now - RECENT_MS - minute))
        assertThat(store.getAll()).doesNotContainKey(NEW_SLOPE)
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
        assertThat(store.oldKeysLeft()).isEmpty()
        warned("181 minutes before this start, not within the 180 minutes")
        warned("set slope 1.1 and offset 27.0 mg/dL in the BG source settings by hand")
        // days old
        assertThat(migrated(applied34("mg/dl", OLD_OFFSET to "30", OLD_LAST_TIME to now - 3 * 24 * 60 * minute)).getAll()).doesNotContainKey(NEW_OFFSET)
    }

    @Test fun `nothing is copied when the last corrected value is in the future`() {
        assertThat(migrated(applied34("mg/dl", OLD_OFFSET to "30", OLD_LAST_TIME to now + 5 * minute)).getAll()[NEW_OFFSET]).isEqualTo(30.0)
        val store = migrated(applied34("mg/dl", OLD_OFFSET to "30", OLD_LAST_TIME to now + 11 * minute))
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
        warned("11 minutes after this start")
    }

    @Test fun `nothing is copied from an import file, the values are logged to set by hand, text and decimal comma read`() {
        // The file cannot show whether the sensor of this phone goes through the correction.
        val store = FileKeyValueStore(mapOf("units" to "mg/dl", "simple_mode" to "false", OLD_LAST_TIME to (now - minute).toString(),
                                            OLD_SLOPE to "1,1", OLD_OFFSET to " -10,5 "))
        KusiLibreCorrectionMigration.migrate(store, logger, now)
        assertThat(store.getAll()).doesNotContainKey(NEW_SLOPE)
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
        assertThat(store.oldKeysLeft()).isEmpty()
        warned("slope 1.1, offset -10.5 (mg/dL) not migrated from an import file")
        warned("set slope 1.1 and offset -10.5 mg/dL in the BG source settings by hand")
    }

    @Test fun `a correction set in the port is never overwritten`() {
        val store = migrated(applied34("mg/dl", OLD_OFFSET to "30", NEW_OFFSET to 10.0))
        assertThat(store.getAll()[NEW_OFFSET]).isEqualTo(10.0)
        assertThat(store.getAll()).doesNotContainKey(NEW_SLOPE)
        assertThat(store.oldKeysLeft()).isEmpty()
        val slopeOnly = migrated(applied34("mg/dl", OLD_OFFSET to "30", NEW_SLOPE to 1.0))
        assertThat(slopeOnly.getAll()).doesNotContainKey(NEW_OFFSET)
    }

    @Test fun `a value that is not a number is left in place and nothing is copied`() {
        val store = migrated(applied34("mg/dl", OLD_SLOPE to "abc", OLD_OFFSET to "30"))
        assertThat(store.getAll()).doesNotContainKey(NEW_SLOPE)
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
        assertThat(store.getAll()[OLD_SLOPE]).isEqualTo("abc")
        assertThat(store.getAll()[OLD_OFFSET]).isEqualTo("30")
        warned("not a number")
        assertThat(migrated(applied34("mg/dl", OLD_OFFSET to "NaN")).getAll()[OLD_OFFSET]).isEqualTo("NaN")
    }

    @Test fun `the smoothing factor is not migrated and is reported when it smoothed`() {
        val store = migrated(applied34("mg/dl", OLD_SMOOTHING to "0.5"))
        assertThat(store.getAll()).doesNotContainKey(NEW_SLOPE)
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
        assertThat(store.oldKeysLeft()).isEmpty()
        warned("'fsl_exp1_factor' = 0.5")
    }

    @Test fun `the calibration window and the stored values of 3_4 are removed`() {
        val store = migrated(mapOf("fsl_cal_start_time" to 1L, "calibration_stops_SMB" to true, "calibration_end" to false,
                                   "Calibration_Duration" to 20, "fsl_last_raw" to 120.0, "other" to "kept"))
        assertThat(store.oldKeysLeft()).isEmpty()
        assertThat(store.getAll()["other"]).isEqualTo("kept")
        verify(logger, never()).warn(any(), any<String>())
    }

    @Test fun `a store without the old keys is not touched`() {
        val values = mapOf<String, Any?>("units" to "mmol", NEW_OFFSET to 5.0)
        val store = migrated(values)
        assertThat(store.getAll()).isEqualTo(values)
        verify(logger, never()).warn(any(), any<String>())
    }

    @Test fun `it runs once`() {
        val store = migrated(applied34("mg/dl", OLD_OFFSET to "20"))
        store.putDouble(NEW_OFFSET, 5.0) // the user changes it in the port afterwards
        KusiLibreCorrectionMigration.migrate(store, logger, now)
        assertThat(store.getAll()[NEW_OFFSET]).isEqualTo(5.0)
    }

    // ----- the hook: start-up and import both run PreferenceMigrations.migrate -----

    private fun preferenceMigrations(): PreferenceMigrations {
        val config = mock<Config>()
        whenever(config.APS).thenReturn(true)
        val dateUtil = mock<DateUtil>()
        whenever(dateUtil.now()).thenReturn(now)
        return PreferenceMigrations(logger, config, mock<PersistenceLayer>(), dateUtil, mock<ProfileUtil>())
    }

    @Test fun `the preference migrations move a 3_4 mmol correction at start-up`() = runTest {
        val store = DeviceStore(applied34("mmol", OLD_SLOPE to 1.1, OLD_OFFSET to 1.5))
        preferenceMigrations().migrate(store)
        assertThat(store.getDouble(NEW_SLOPE, 1.0)).isEqualTo(1.1)
        assertThat(store.getDouble(NEW_OFFSET, 0.0)).isEqualTo(27.0)
        assertThat(store.oldKeysLeft()).isEmpty()
    }

    @Test fun `the preference migrations leave a simple mode store without a correction`() = runTest {
        val store = DeviceStore(applied34("mg/dl", OLD_OFFSET to 30.0, "simple_mode" to true))
        preferenceMigrations().migrate(store)
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
        assertThat(store.oldKeysLeft()).isEmpty()
    }

    @Test fun `the preference migrations copy nothing from an import file`() = runTest {
        val store = FileKeyValueStore(applied34("mmol", OLD_SLOPE to "1.1", OLD_OFFSET to "1.5"))
        preferenceMigrations().migrate(store)
        assertThat(store.getAll()).doesNotContainKey(NEW_SLOPE)
        assertThat(store.getAll()).doesNotContainKey(NEW_OFFSET)
        assertThat(store.oldKeysLeft()).isEmpty()
    }
}
