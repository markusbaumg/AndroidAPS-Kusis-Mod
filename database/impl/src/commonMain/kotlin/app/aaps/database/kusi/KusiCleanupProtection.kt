package app.aaps.database.kusi

import app.aaps.database.daos.EffectiveProfileSwitchDao
import app.aaps.database.daos.ProfileSwitchDao
import app.aaps.database.daos.RunningModeDao
import app.aaps.database.daos.TemporaryTargetDao

/**
 * KUSI: records the history cleanup must not delete although they are older than its cutoff, because they are
 * still in force. Port of the rule of the kusi 3.4 build (`AppRepository.cleanupDatabase` there), extended to
 * the forms AAPS 4 added.
 *
 * `AppRepository.cleanupDatabase` deletes every row with `timestamp < than`. For the four record types that
 * stay in force after their start that is wrong for the row that is still in force. Stock AAPS 4 only keeps
 * all rows of a type as long as no permanent one (duration 0) starts inside the kept window. That leaves these
 * holes, harmless as long as six months are kept, real with a short history (`KusiHistoryKeep`):
 *
 * - **Effective profile switch.** As soon as a permanent one starts inside the window, the older ones go,
 *   also the one that was in force from the cutoff until that newer one. `ProfileFunction.getProfile(time)` is
 *   then null for that stretch, and the IOB of every temporary basal that started in it is left out
 *   (`IobCobCalculatorPlugin`: `getProfile(t.timestamp) ?: continue`), the TDD of those days too. The one in
 *   force at the cutoff is kept, so every time inside the window has its profile.
 * - **Profile switch.** A permanent one dated in the future lets the one in force now be deleted.
 * - **Running mode.** "Loop disabled" is stored with a very long duration, not with 0. As soon as a permanent
 *   mode starts inside the window, a "disabled" older than the cutoff goes, and the loop would run again.
 * - **Temporary target.** No protection at all in stock; a scene without an end stores one without an end.
 *
 * Each function gives the time to delete before: the cutoff, or the start of the oldest record that has to
 * stay if that is earlier. A row that starts exactly then stays (`timestamp < than` is deleted). Nothing is
 * ever deleted that stock keeps: the result is never later than the cutoff.
 */
internal object KusiCleanupProtection {

    /** Keeps the effective profile switch in force at the cutoff (and with it the one in force now). */
    suspend fun effectiveProfileSwitchCutoff(dao: EffectiveProfileSwitchDao, than: Long): Long =
        earliest(than, dao.getEffectiveProfileSwitchActiveAt(than)?.timestamp)

    /** Keeps the profile switches in force now and at the cutoff, permanent and temporary. */
    suspend fun profileSwitchCutoff(dao: ProfileSwitchDao, than: Long, now: Long): Long =
        earliest(
            than,
            dao.getPermanentProfileSwitchActiveAt(now)?.timestamp,
            dao.getTemporaryProfileSwitchActiveAt(now)?.timestamp,
            dao.getPermanentProfileSwitchActiveAt(than)?.timestamp,
            dao.getTemporaryProfileSwitchActiveAt(than)?.timestamp
        )

    /** Keeps the running modes in force now and at the cutoff, permanent and temporary ("loop disabled" is a temporary one). */
    suspend fun runningModeCutoff(dao: RunningModeDao, than: Long, now: Long): Long =
        earliest(
            than,
            dao.getPermanentRunningModeActiveAt(now)?.timestamp,
            dao.getTemporaryRunningModeActiveAt(now)?.timestamp,
            dao.getPermanentRunningModeActiveAt(than)?.timestamp,
            dao.getTemporaryRunningModeActiveAt(than)?.timestamp
        )

    /** Keeps every temporary target running now. */
    suspend fun temporaryTargetCutoff(dao: TemporaryTargetDao, than: Long, now: Long): Long =
        earliest(than, dao.getTemporaryTargetsActiveAt(now).minOfOrNull { it.timestamp })

    private fun earliest(than: Long, vararg starts: Long?): Long = (starts.filterNotNull() + than).min()
}
