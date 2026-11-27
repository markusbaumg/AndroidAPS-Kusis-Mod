package app.aaps.implementation.maintenance.kusi

import app.aaps.core.data.time.T
import app.aaps.core.interfaces.alerts.LocalAlertUtils
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.maintenance.Maintenance
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.LongNonKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.keys.kusi.KusiHistoryIntKey
import app.aaps.core.keys.kusi.KusiHistoryIntNonKey
import app.aaps.implementation.maintenance.PeriodicMaintenance
import app.aaps.shared.tests.TestBase
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * KUSI: the daily cleanup of [PeriodicMaintenance] keeps the days of the setting
 * [KusiHistoryIntKey.KeepDays] ([KusiHistoryKeep]). With the setting never touched it is the stock pass:
 * `PeriodicMaintenanceTest` (stock, unchanged) runs with a `Preferences` mock that has no value for the
 * setting and still expects 186 days everywhere.
 */
class KusiHistoryKeepTest : TestBase() {

    @Mock lateinit var localAlertUtils: LocalAlertUtils
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var maintenance: Maintenance
    @Mock lateinit var preferences: Preferences
    @Mock lateinit var dateUtil: DateUtil

    private lateinit var sut: PeriodicMaintenance
    private val step = PeriodicMaintenance.MAX_CUTOFF_STEP.inWholeMilliseconds
    private fun days(n: Long) = T.days(n).msecs()

    @BeforeEach
    fun init() {
        sut = PeriodicMaintenance(aapsLogger, localAlertUtils, persistenceLayer, maintenance, preferences, dateUtil)
    }

    private fun stored(days: Int) = whenever(preferences.get(KusiHistoryIntKey.KeepDays)).thenReturn(days)
    private fun lastKeepDays(days: Int) = whenever(preferences.get(KusiHistoryIntNonKey.LastKeepDays)).thenReturn(days)

    // ----- the number of days -----

    @Test
    fun `the default of the setting is the fixed number of stock`() {
        assertThat(KusiHistoryIntKey.DEFAULT_DAYS.toLong()).isEqualTo(PeriodicMaintenance.KEEP_DAYS)
        assertThat(KusiHistoryIntKey.MAX_DAYS.toLong()).isEqualTo(PeriodicMaintenance.KEEP_DAYS)
    }

    @Test
    fun `the days are the stored value inside 16 to 186`() {
        for ((value, expected) in listOf(186 to 186L, 93 to 93L, 30 to 30L, 16 to 16L)) {
            stored(value)
            assertThat(KusiHistoryKeep.keepDays(preferences)).isEqualTo(expected)
        }
    }

    @Test
    fun `a stored value below the floor never deletes more than 16 days allow`() {
        // 14 is the owner's 3.4 value, 7 the lowest the 3.4 screen allowed; Preferences does not clamp on reading
        for (value in listOf(15, 14, 10, 7, 1)) {
            stored(value)
            assertThat(KusiHistoryKeep.keepDays(preferences)).isEqualTo(16L)
        }
    }

    @Test
    fun `a stored value that is no number of days gives stock, and nothing gives more than stock`() {
        for (value in listOf(0, -1, Int.MIN_VALUE)) {
            stored(value)
            assertThat(KusiHistoryKeep.keepDays(preferences)).isEqualTo(186L)
        }
        for (value in listOf(187, 365, Int.MAX_VALUE)) {
            stored(value)
            assertThat(KusiHistoryKeep.keepDays(preferences)).isEqualTo(186L)
        }
    }

    // ----- the daily pass -----

    @Test
    fun `with 16 days set the pass deletes what is older than 16 days`() = runTest {
        val now = days(400)
        stored(16)
        lastKeepDays(16)
        whenever(dateUtil.now()).thenReturn(now)
        whenever(preferences.get(LongNonKey.LastCleanupRun)).thenReturn(now - days(1) - 1)
        whenever(preferences.get(LongNonKey.LastCleanupCutoff)).thenReturn(now - days(16) - days(1))

        sut.runOnce()

        verify(persistenceLayer).cleanupDatabase(eq(now - days(16)), eq(false))
        verify(preferences).put(LongNonKey.LastCleanupCutoff, now - days(16))
        // tracked changes are never deleted by the daily pass, whatever the days
        verify(persistenceLayer, never()).cleanupDatabase(any(), eq(true))
    }

    /**
     * The owner's update in place: 3.4 left `last_cleanup_run`, the migration made 16 days of the stored 14,
     * and AAPS 4 has never stored a cutoff or the days of a pass.
     */
    @Test
    fun `the first pass after the update from 3_4 keeps 16 days`() = runTest {
        val now = days(400)
        stored(16)
        whenever(dateUtil.now()).thenReturn(now)
        whenever(preferences.get(LongNonKey.LastCleanupRun)).thenReturn(now - days(1) - T.hours(3).msecs())

        sut.runOnce()

        verify(persistenceLayer).cleanupDatabase(eq(now - days(16)), eq(false))
        verify(preferences).put(KusiHistoryIntNonKey.LastKeepDays, 16)
    }

    @Test
    fun `a stored 14 keeps 16 days`() = runTest {
        val now = days(400)
        stored(14)
        whenever(dateUtil.now()).thenReturn(now)
        whenever(preferences.get(LongNonKey.LastCleanupRun)).thenReturn(now - days(2))

        sut.runOnce()

        verify(persistenceLayer).cleanupDatabase(eq(now - days(16)), eq(false))
    }

    /** Lowering the setting is not a clock jump: the new number holds from the next pass on. */
    @Test
    fun `lowering the setting from 186 to 16 takes effect in one pass`() = runTest {
        val now = days(400)
        stored(16)
        lastKeepDays(186)
        whenever(dateUtil.now()).thenReturn(now)
        whenever(preferences.get(LongNonKey.LastCleanupRun)).thenReturn(now - days(1) - 1)
        whenever(preferences.get(LongNonKey.LastCleanupCutoff)).thenReturn(now - days(1) - 1 - days(186))

        sut.runOnce()

        verify(persistenceLayer).cleanupDatabase(eq(now - days(16)), eq(false))
        verify(preferences).put(KusiHistoryIntNonKey.LastKeepDays, 16)
    }

    @Test
    fun `the allowance for a lowered setting is the number of days it went down, and only until a pass ran`() {
        lastKeepDays(186)
        assertThat(KusiHistoryKeep.loweredByMs(preferences, 16)).isEqualTo(days(170))
        assertThat(KusiHistoryKeep.loweredByMs(preferences, 186)).isEqualTo(0)
        lastKeepDays(16)
        assertThat(KusiHistoryKeep.loweredByMs(preferences, 16)).isEqualTo(0)
        // raised: nothing to allow
        assertThat(KusiHistoryKeep.loweredByMs(preferences, 60)).isEqualTo(0)
        // no pass has stored its days yet
        lastKeepDays(0)
        assertThat(KusiHistoryKeep.loweredByMs(preferences, 16)).isEqualTo(0)
        // a stored number above the limit cannot make the allowance bigger than 186 - 16 days
        lastKeepDays(100_000)
        assertThat(KusiHistoryKeep.loweredByMs(preferences, 16)).isEqualTo(days(170))
    }

    @Test
    fun `raising the setting moves the cutoff back`() = runTest {
        val now = days(400)
        stored(60)
        lastKeepDays(16)
        whenever(dateUtil.now()).thenReturn(now)
        whenever(preferences.get(LongNonKey.LastCleanupRun)).thenReturn(now - days(1) - 1)
        whenever(preferences.get(LongNonKey.LastCleanupCutoff)).thenReturn(now - days(1) - 1 - days(16))

        sut.runOnce()

        verify(persistenceLayer).cleanupDatabase(eq(now - days(60)), eq(false))
        verify(preferences).put(KusiHistoryIntNonKey.LastKeepDays, 60)
    }

    // ----- the clock-jump limit of stock still holds with a short history (#5210) -----

    @Test
    fun `a forward clock jump cannot delete the 16 days of history`() = runTest {
        val realNow = days(400)
        val jumpedNow = realNow + days(200)
        val lastCutoff = realNow - days(16)
        stored(16)
        lastKeepDays(16)
        whenever(dateUtil.now()).thenReturn(jumpedNow)
        whenever(preferences.get(LongNonKey.LastCleanupRun)).thenReturn(realNow)
        whenever(preferences.get(LongNonKey.LastCleanupCutoff)).thenReturn(lastCutoff)

        sut.runOnce()

        // without the limit: jumpedNow - 16 days, which is after every real record
        verify(persistenceLayer).cleanupDatabase(eq(lastCutoff + step), eq(false))
        verify(preferences).put(LongNonKey.LastCleanupCutoff, lastCutoff + step)
    }

    @Test
    fun `a clock jump on the first pass after the update from 3_4 is limited from the last run`() = runTest {
        val realNow = days(400)
        val jumpedNow = realNow + days(200)
        stored(16)
        whenever(dateUtil.now()).thenReturn(jumpedNow)
        whenever(preferences.get(LongNonKey.LastCleanupRun)).thenReturn(realNow)

        sut.runOnce()

        verify(persistenceLayer).cleanupDatabase(eq(realNow - days(16) + step), eq(false))
    }

    @Test
    fun `a clock jump together with a lowered setting is limited to what the setting allows`() = runTest {
        val realNow = days(400)
        val jumpedNow = realNow + days(200)
        val lastCutoff = realNow - days(186)
        stored(16)
        lastKeepDays(186)
        whenever(dateUtil.now()).thenReturn(jumpedNow)
        whenever(preferences.get(LongNonKey.LastCleanupRun)).thenReturn(realNow)
        whenever(preferences.get(LongNonKey.LastCleanupCutoff)).thenReturn(lastCutoff)

        sut.runOnce()

        // 16 days before the real time, plus the stock step: the 170 days the setting gave up, nothing of the jump
        verify(persistenceLayer).cleanupDatabase(eq(realNow - days(16) + step), eq(false))
    }

    @Test
    fun `the days of a pass are stored only when they changed`() {
        lastKeepDays(16)
        KusiHistoryKeep.passDone(preferences, 16)
        verify(preferences, never()).put(eq(KusiHistoryIntNonKey.LastKeepDays), any<Int>())
        KusiHistoryKeep.passDone(preferences, 30)
        verify(preferences).put(KusiHistoryIntNonKey.LastKeepDays, 30)
    }
}
