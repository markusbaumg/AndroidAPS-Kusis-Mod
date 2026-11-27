package app.aaps.database.kusi

import app.aaps.database.daos.EffectiveProfileSwitchDao
import app.aaps.database.daos.ProfileSwitchDao
import app.aaps.database.daos.RunningModeDao
import app.aaps.database.daos.TemporaryTargetDao
import app.aaps.database.entities.EffectiveProfileSwitch
import app.aaps.database.entities.ProfileSwitch
import app.aaps.database.entities.RunningMode
import app.aaps.database.entities.TemporaryTarget
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * KUSI: the rule of [KusiCleanupProtection] alone, with the queries mocked. The same rule against a real
 * database file, through `AppRepository.cleanupDatabase`: `KusiCleanupProtectionDbTest` (jvmTest).
 */
class KusiCleanupProtectionTest {

    private val day = 24 * 3600 * 1000L
    private val now = 1_800_000_000_000L
    private val than = now - 14 * day

    private fun ps(timestamp: Long) = mock<ProfileSwitch>().also { whenever(it.timestamp).thenReturn(timestamp) }
    private fun eps(timestamp: Long) = mock<EffectiveProfileSwitch>().also { whenever(it.timestamp).thenReturn(timestamp) }
    private fun rm(timestamp: Long) = mock<RunningMode>().also { whenever(it.timestamp).thenReturn(timestamp) }
    private fun tt(timestamp: Long) = mock<TemporaryTarget>().also { whenever(it.timestamp).thenReturn(timestamp) }

    /** The value first, then the stubbing: a mock must not be built inside `thenReturn(...)` of another one. */
    private suspend fun <T> given(value: T, call: suspend () -> T?) {
        whenever(call()).thenReturn(value)
    }

    @Test
    fun `with nothing in force before the cutoff the cutoff stays`() = runTest {
        val psDao = mock<ProfileSwitchDao>()
        whenever(psDao.getPermanentProfileSwitchActiveAt(any())).thenReturn(null)
        whenever(psDao.getTemporaryProfileSwitchActiveAt(any())).thenReturn(null)
        val rmDao = mock<RunningModeDao>()
        whenever(rmDao.getPermanentRunningModeActiveAt(any())).thenReturn(null)
        whenever(rmDao.getTemporaryRunningModeActiveAt(any())).thenReturn(null)
        val epsDao = mock<EffectiveProfileSwitchDao>()
        whenever(epsDao.getEffectiveProfileSwitchActiveAt(any())).thenReturn(null)
        val ttDao = mock<TemporaryTargetDao>()
        whenever(ttDao.getTemporaryTargetsActiveAt(any())).thenReturn(emptyList())

        assertThat(KusiCleanupProtection.profileSwitchCutoff(psDao, than, now)).isEqualTo(than)
        assertThat(KusiCleanupProtection.runningModeCutoff(rmDao, than, now)).isEqualTo(than)
        assertThat(KusiCleanupProtection.effectiveProfileSwitchCutoff(epsDao, than)).isEqualTo(than)
        assertThat(KusiCleanupProtection.temporaryTargetCutoff(ttDao, than, now)).isEqualTo(than)
    }

    @Test
    fun `a record in force that started after the cutoff never moves the cutoff later`() = runTest {
        val psDao = mock<ProfileSwitchDao>()
        given(ps(now - 2 * day)) { psDao.getPermanentProfileSwitchActiveAt(now) }
        given(ps(now - day)) { psDao.getTemporaryProfileSwitchActiveAt(now) }
        whenever(psDao.getPermanentProfileSwitchActiveAt(than)).thenReturn(null)
        whenever(psDao.getTemporaryProfileSwitchActiveAt(than)).thenReturn(null)
        val ttDao = mock<TemporaryTargetDao>()
        given(listOf(tt(now - day))) { ttDao.getTemporaryTargetsActiveAt(now) }

        assertThat(KusiCleanupProtection.profileSwitchCutoff(psDao, than, now)).isEqualTo(than)
        assertThat(KusiCleanupProtection.temporaryTargetCutoff(ttDao, than, now)).isEqualTo(than)
    }

    @Test
    fun `the profile switch in force now, permanent or temporary, moves the cutoff back to its start`() = runTest {
        val permanent = mock<ProfileSwitchDao>()
        given(ps(now - 40 * day)) { permanent.getPermanentProfileSwitchActiveAt(now) }
        whenever(permanent.getTemporaryProfileSwitchActiveAt(any())).thenReturn(null)
        given(ps(now - 40 * day)) { permanent.getPermanentProfileSwitchActiveAt(than) }
        assertThat(KusiCleanupProtection.profileSwitchCutoff(permanent, than, now)).isEqualTo(now - 40 * day)

        val temporary = mock<ProfileSwitchDao>()
        given(ps(now - 3 * day)) { temporary.getPermanentProfileSwitchActiveAt(any()) }
        given(ps(now - 20 * day)) { temporary.getTemporaryProfileSwitchActiveAt(now) }
        // at the cutoff another, later started one was the last started: both are kept, the earlier start wins
        given(ps(now - 15 * day)) { temporary.getTemporaryProfileSwitchActiveAt(than) }
        assertThat(KusiCleanupProtection.profileSwitchCutoff(temporary, than, now)).isEqualTo(now - 20 * day)
    }

    @Test
    fun `the running modes running now, permanent and open-ended temporary, move the cutoff back`() = runTest {
        val dao = mock<RunningModeDao>()
        given(rm(now - 3 * day)) { dao.getPermanentRunningModeActiveAt(now) }
        given(rm(now - 20 * day)) { dao.getTemporaryRunningModeActiveAt(now) }
        given(rm(now - 40 * day)) { dao.getPermanentRunningModeActiveAt(than) }
        given(rm(now - 20 * day)) { dao.getTemporaryRunningModeActiveAt(than) }
        // the permanent mode under the open-ended temporary one at the cutoff is kept too
        assertThat(KusiCleanupProtection.runningModeCutoff(dao, than, now)).isEqualTo(now - 40 * day)
    }

    @Test
    fun `the effective profile switch in force at the cutoff moves the cutoff back to its start`() = runTest {
        val dao = mock<EffectiveProfileSwitchDao>()
        given(eps(now - 40 * day)) { dao.getEffectiveProfileSwitchActiveAt(than) }
        assertThat(KusiCleanupProtection.effectiveProfileSwitchCutoff(dao, than)).isEqualTo(now - 40 * day)
    }

    @Test
    fun `the oldest temporary target still running moves the cutoff back to its start`() = runTest {
        val dao = mock<TemporaryTargetDao>()
        given(listOf(tt(now - 30 * day), tt(now - 20 * day), tt(now - day))) { dao.getTemporaryTargetsActiveAt(now) }
        assertThat(KusiCleanupProtection.temporaryTargetCutoff(dao, than, now)).isEqualTo(now - 30 * day)
    }
}
