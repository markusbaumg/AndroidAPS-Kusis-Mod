package app.aaps.database

import app.aaps.database.di.JvmAppDatabaseBuilder
import app.aaps.database.entities.EffectiveProfileSwitch
import app.aaps.database.entities.ProfileSwitch
import app.aaps.database.entities.RunningMode
import app.aaps.database.entities.TemporaryTarget
import app.aaps.database.entities.data.Block
import app.aaps.database.entities.data.GlucoseUnit
import app.aaps.database.entities.data.TargetBlock
import app.aaps.database.entities.embedments.InsulinConfiguration
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * KUSI: what [AppRepository.cleanupDatabase] leaves in place with a short history (14 days here), against a
 * real database file. The records still in force must survive whatever their age; see
 * `KusiCleanupProtection` and DOSING_REVIEW_R3.md section 2.
 *
 * Tests marked "stock" pass without the kusi protection too (the rule of AAPS 4: all rows of a type stay as
 * long as no permanent one starts inside the window). The others fail without it.
 */
class KusiCleanupProtectionDbTest {

    private val directory = createTempDirectory("aaps-kusi-cleanup-test")
    private val database = JvmAppDatabaseBuilder().provideAppDatabase("$directory/aaps.db")
    private val repository = AppRepository { database }

    private val now = Clock.System.now().toEpochMilliseconds()
    private val cutoff = now - 14.days.inWholeMilliseconds

    @AfterTest
    fun tearDown() {
        repository.close()
        database.close()
        directory.toFile().deleteRecursively()
    }

    private fun daysAgo(days: Int) = now - days.days.inWholeMilliseconds
    private suspend fun cleanup() = repository.cleanupDatabase(than = cutoff, deleteTrackedChanges = false)

    // ----- profile switch -----

    @Test
    fun `stock - an in-force profile switch older than 14 days survives when nothing newer exists`() = runTest {
        val inForce = database.profileSwitchDao.insert(profileSwitch(daysAgo(40), "in force"))

        cleanup()

        assertThat(database.profileSwitchDao.findById(inForce)).isNotNull()
        assertThat(database.profileSwitchDao.getPermanentProfileSwitchActiveAt(now)?.profileName).isEqualTo("in force")
    }

    @Test
    fun `an in-force profile switch older than 14 days survives a profile switch dated in the future`() = runTest {
        val inForce = database.profileSwitchDao.insert(profileSwitch(daysAgo(40), "in force"))
        database.profileSwitchDao.insert(profileSwitch(now + 2.hours.inWholeMilliseconds, "planned"))

        cleanup()

        assertThat(database.profileSwitchDao.findById(inForce)).isNotNull()
        assertThat(database.profileSwitchDao.getPermanentProfileSwitchActiveAt(now)?.profileName).isEqualTo("in force")
    }

    @Test
    fun `an in-force temporary profile switch older than 14 days survives, replaced ones before it go`() = runTest {
        val replaced = database.profileSwitchDao.insert(profileSwitch(daysAgo(60), "replaced"))
        val base = database.profileSwitchDao.insert(profileSwitch(daysAgo(40), "base"))
        val temporary = database.profileSwitchDao.insert(profileSwitch(daysAgo(20), "temporary", duration = 30.days.inWholeMilliseconds))
        database.profileSwitchDao.insert(profileSwitch(daysAgo(50), "expired temporary", duration = 1.hours.inWholeMilliseconds))
        // a permanent one inside the window makes stock delete everything before the cutoff
        database.profileSwitchDao.insert(profileSwitch(daysAgo(3), "new base"))

        cleanup()

        assertThat(database.profileSwitchDao.findById(temporary)).isNotNull()
        assertThat(database.profileSwitchDao.getTemporaryProfileSwitchActiveAt(now)?.profileName).isEqualTo("temporary")
        assertThat(database.profileSwitchDao.getPermanentProfileSwitchActiveAt(now)?.profileName).isEqualTo("new base")
        // "base" was the permanent one in force at the cutoff: kept. What came before it is deleted.
        assertThat(database.profileSwitchDao.findById(base)).isNotNull()
        assertThat(database.profileSwitchDao.findById(replaced)).isNull()
    }

    // ----- effective profile switch -----

    @Test
    fun `stock - the in-force effective profile switch older than 14 days survives when nothing newer exists`() = runTest {
        val inForce = database.effectiveProfileSwitchDao.insert(effectiveProfileSwitch(daysAgo(40), "in force"))

        cleanup()

        assertThat(database.effectiveProfileSwitchDao.findById(inForce)).isNotNull()
        assertThat(database.effectiveProfileSwitchDao.getEffectiveProfileSwitchActiveAt(now)?.originalProfileName).isEqualTo("in force")
    }

    @Test
    fun `every time inside the 14 days keeps its profile after a newer profile switch`() = runTest {
        val replaced = database.effectiveProfileSwitchDao.insert(effectiveProfileSwitch(daysAgo(60), "replaced"))
        val before = database.effectiveProfileSwitchDao.insert(effectiveProfileSwitch(daysAgo(40), "before"))
        database.effectiveProfileSwitchDao.insert(effectiveProfileSwitch(now - 2.hours.inWholeMilliseconds, "since 2 hours"))

        cleanup()

        // a temporary basal that started 3 hours ago is inside DIA: IOB needs the profile of that time
        assertThat(database.effectiveProfileSwitchDao.getEffectiveProfileSwitchActiveAt(now - 3.hours.inWholeMilliseconds)?.originalProfileName).isEqualTo("before")
        // TDD of the last 7 days and the first moment after the cutoff
        assertThat(database.effectiveProfileSwitchDao.getEffectiveProfileSwitchActiveAt(daysAgo(8))?.originalProfileName).isEqualTo("before")
        assertThat(database.effectiveProfileSwitchDao.getEffectiveProfileSwitchActiveAt(cutoff)?.originalProfileName).isEqualTo("before")
        assertThat(database.effectiveProfileSwitchDao.getEffectiveProfileSwitchActiveAt(now)?.originalProfileName).isEqualTo("since 2 hours")
        assertThat(database.effectiveProfileSwitchDao.findById(before)).isNotNull()
        // what was replaced before the cutoff is still cleaned up
        assertThat(database.effectiveProfileSwitchDao.findById(replaced)).isNull()
    }

    // ----- running mode -----

    @Test
    fun `stock - the in-force permanent running mode older than 14 days survives when nothing newer exists`() = runTest {
        val inForce = database.runningModeDao.insert(RunningMode(timestamp = daysAgo(40), mode = RunningMode.Mode.CLOSED_LOOP, duration = 0))

        cleanup()

        assertThat(database.runningModeDao.findById(inForce)).isNotNull()
        assertThat(database.runningModeDao.getPermanentRunningModeActiveAt(now)?.mode).isEqualTo(RunningMode.Mode.CLOSED_LOOP)
    }

    @Test
    fun `a loop disabled more than 14 days ago stays disabled`() = runTest {
        val replaced = database.runningModeDao.insert(RunningMode(timestamp = daysAgo(60), mode = RunningMode.Mode.OPEN_LOOP, duration = 0))
        database.runningModeDao.insert(RunningMode(timestamp = daysAgo(40), mode = RunningMode.Mode.CLOSED_LOOP, duration = 0))
        // "loop disabled" has no end: stored with Int.MAX_VALUE minutes, not with duration 0
        val disabled = database.runningModeDao.insert(
            RunningMode(timestamp = daysAgo(20), mode = RunningMode.Mode.DISABLED_LOOP, duration = Int.MAX_VALUE.minutes.inWholeMilliseconds)
        )
        // a permanent mode inside the window makes stock delete everything before the cutoff
        database.runningModeDao.insert(RunningMode(timestamp = daysAgo(3), mode = RunningMode.Mode.CLOSED_LOOP_LGS, duration = 0))

        cleanup()

        assertThat(database.runningModeDao.findById(disabled)).isNotNull()
        assertThat(database.runningModeDao.getTemporaryRunningModeActiveAt(now)?.mode).isEqualTo(RunningMode.Mode.DISABLED_LOOP)
        assertThat(database.runningModeDao.findById(replaced)).isNull()
    }

    // ----- temporary target -----

    @Test
    fun `a temporary target without an end set more than 14 days ago survives, expired ones go`() = runTest {
        // a scene without a duration stores its temporary target with Long.MAX_VALUE
        val noEnd = database.temporaryTargetDao.insert(temporaryTarget(daysAgo(30), Long.MAX_VALUE))
        val long = database.temporaryTargetDao.insert(temporaryTarget(daysAgo(20), 25.days.inWholeMilliseconds))
        val expired = database.temporaryTargetDao.insert(temporaryTarget(daysAgo(25), 1.hours.inWholeMilliseconds))
        val recent = database.temporaryTargetDao.insert(temporaryTarget(daysAgo(2), 1.hours.inWholeMilliseconds))

        cleanup()

        assertThat(database.temporaryTargetDao.findById(noEnd)).isNotNull()
        assertThat(database.temporaryTargetDao.findById(long)).isNotNull()
        assertThat(database.temporaryTargetDao.getTemporaryTargetActiveAt(now)?.id).isEqualTo(long)
        assertThat(database.temporaryTargetDao.findById(recent)).isNotNull()
        // expired and started after the oldest running one: stays until that one ends. Never more than stock keeps.
        assertThat(database.temporaryTargetDao.findById(expired)).isNotNull()
    }

    @Test
    fun `expired temporary targets older than 14 days are deleted when none is running`() = runTest {
        val expired = database.temporaryTargetDao.insert(temporaryTarget(daysAgo(25), 1.hours.inWholeMilliseconds))
        val recent = database.temporaryTargetDao.insert(temporaryTarget(daysAgo(2), 1.hours.inWholeMilliseconds))

        cleanup()

        assertThat(database.temporaryTargetDao.findById(expired)).isNull()
        assertThat(database.temporaryTargetDao.findById(recent)).isNotNull()
    }

    // ----- builders -----

    private val wholeDay = 1.days.inWholeMilliseconds
    private val insulin = InsulinConfiguration("test", insulinEndTime = 6.hours.inWholeMilliseconds, insulinPeakTime = 75.minutes.inWholeMilliseconds, concentration = 1.0)

    private fun profileSwitch(timestamp: Long, name: String, duration: Long = 0) = ProfileSwitch(
        timestamp = timestamp,
        basalBlocks = listOf(Block(wholeDay, 0.15)),
        isfBlocks = listOf(Block(wholeDay, 50.0)),
        icBlocks = listOf(Block(wholeDay, 10.0)),
        targetBlocks = listOf(TargetBlock(wholeDay, 100.0, 100.0)),
        glucoseUnit = GlucoseUnit.MMOL,
        profileName = name,
        timeshift = 0,
        percentage = 100,
        duration = duration,
        insulinConfiguration = insulin
    )

    private fun effectiveProfileSwitch(timestamp: Long, name: String) = EffectiveProfileSwitch(
        timestamp = timestamp,
        basalBlocks = listOf(Block(wholeDay, 0.15)),
        isfBlocks = listOf(Block(wholeDay, 50.0)),
        icBlocks = listOf(Block(wholeDay, 10.0)),
        targetBlocks = listOf(TargetBlock(wholeDay, 100.0, 100.0)),
        glucoseUnit = GlucoseUnit.MMOL,
        originalProfileName = name,
        originalCustomizedName = name,
        originalTimeshift = 0,
        originalPercentage = 100,
        originalDuration = 0,
        originalEnd = 0,
        insulinConfiguration = insulin
    )

    private fun temporaryTarget(timestamp: Long, duration: Long) = TemporaryTarget(
        timestamp = timestamp, reason = TemporaryTarget.Reason.CUSTOM, highTarget = 120.0, lowTarget = 120.0, duration = duration
    )
}
