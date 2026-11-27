package app.aaps.workflow.kusi

import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.BS
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.nsclient.ProcessedDeviceStatusData
import app.aaps.core.interfaces.overview.OverviewData
import app.aaps.core.interfaces.overview.graph.OverviewDataCache
import app.aaps.core.interfaces.scenes.SceneExpiryCheck
import app.aaps.core.interfaces.widget.WidgetUpdater
import app.aaps.core.interfaces.workflow.CalculationSignalsEmitter
import app.aaps.core.keys.IntKey
import app.aaps.core.objects.constraints.ConstraintObject
import app.aaps.shared.tests.TestBaseWithProfile
import app.aaps.workflow.PostCalculationData
import app.aaps.workflow.PostCalculationRunner
import app.aaps.workflow.WorkflowChainData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * KUSI: every-reading (round 3). The loop trigger (`PostCalculationRunner.isLoopRunDue`, the real class with
 * mocked collaborators) at loop interval 1 against loop interval 2 to 10.
 *
 * - Loop interval 1: every new reading that is at least 30 s newer than the last looped one runs the loop,
 *   whatever the last bolus is. Before the round 3 `DOSING:` commit the readings at offsets 7 to 35 s were left
 *   out (the round 2 SMB rule), so the first test fails on `integration/kusi-4.0.0-r2`.
 * - Loop interval 2 to 10: every decision is the one of `integration/kusi-4.0.0-r2`. The round 2 trigger is written
 *   out again in [round2Trigger], in plain arithmetic and without the production rule object, and the real runner
 *   must agree with it for every whole second of the offset. This test passes before and after the commit.
 *
 * One decision, as in [LoopTriggerSmbGateAgreementTest]: the last loop run was for a reading `sinceLastRun` before
 * the newest one, the trigger is asked 20 s after the newest reading (`now`), and the last bolus is `offset`
 * seconds short of the full SMB interval at `now` (bolus age = SMB interval - offset).
 */
class EveryReadingTriggerTest : TestBaseWithProfile() {

    @Mock lateinit var workflowChainData: WorkflowChainData
    @Mock lateinit var loop: Loop
    @Mock lateinit var widgetUpdater: WidgetUpdater
    @Mock lateinit var processedDeviceStatusData: ProcessedDeviceStatusData
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var ads: AutosensDataStore
    @Mock lateinit var sceneExpiryCheck: SceneExpiryCheck

    private val lastRunReading = 36_000_000L
    private val smbIntervals = listOf(1, 2, 3)

    /** Every second from 0 to 70 s, and both sides of the end of the skip window of loop interval 2, 3 and 4 (90, 150, 210 s + 6 s). */
    private val offsets = (0..70).toList() + listOf(95, 96, 155, 156, 215, 216)

    // State of the one decision that is asked; the mocks read it
    private var lastRun = lastRunReading
    private var loopIntervalMin = 1
    private var smbIntervalMin = 1
    private var smbEnabled = true
    private var triggerTime = 0L
    private var lastBolusTime: Long? = null
    private var newestReading = 0L
    private var loopInvoked = 0

    @BeforeEach
    fun setUpRunner() {
        whenever(config.APS).thenReturn(false)
        whenever(iobCobCalculator.ads).thenReturn(ads)
        val cache = mock<OverviewDataCache>()
        whenever(cache.timeRangeFlow).thenReturn(MutableStateFlow(null))
        val data = PostCalculationData(overviewData = mock<OverviewData>(), cache = cache, signals = mock<CalculationSignalsEmitter>(), runLoopAndWidgetPhase = true)
        whenever(workflowChainData.postFor(anyOrNull(), any())).thenReturn(data)
        whenever(loop.lastBgTriggeredRun).thenAnswer { lastRun }
        doAnswer { lastRun = it.getArgument(0); null }.whenever(loop).lastBgTriggeredRun = any()
        whenever(preferences.get(IntKey.ApsLoopInterval)).thenAnswer { loopIntervalMin }
        whenever(preferences.get(IntKey.ApsMaxSmbFrequency)).thenAnswer { smbIntervalMin }
        whenever(dateUtil.now()).thenAnswer { triggerTime }
        whenever(ads.actualStatusBg()).thenAnswer { InMemoryGlucoseValue(newestReading, 120.0) }
        val bolus = mock<BS>()
        whenever(bolus.timestamp).thenAnswer { lastBolusTime }
        runBlocking {
            whenever(constraintsChecker.isSMBModeEnabled()).thenAnswer { ConstraintObject(smbEnabled, aapsLogger) }
            whenever(persistenceLayer.getNewestBolus()).thenAnswer { if (lastBolusTime == null) null else bolus }
            whenever(loop.invoke(any(), any(), any())).thenAnswer { loopInvoked++; Unit }
        }
    }

    private val runner by lazy {
        PostCalculationRunner(
            aapsLogger, workflowChainData, iobCobCalculator, loop, widgetUpdater, config, processedDeviceStatusData, profileUtil, preferences,
            persistenceLayer, constraintsChecker, dateUtil, sceneExpiryCheck, mock()
        )
    }

    /** One trigger decision through the real runner. True when it ran the loop for the newest reading. */
    private fun triggerRuns(loopInterval: Int, smbInterval: Int, sinceLastRun: Long, offsetSec: Int?, smb: Boolean = true): Boolean {
        lastRun = lastRunReading
        loopIntervalMin = loopInterval
        smbIntervalMin = smbInterval
        smbEnabled = smb
        newestReading = lastRunReading + sinceLastRun
        triggerTime = newestReading + 20_000L
        lastBolusTime = offsetSec?.let { triggerTime - smbInterval * 60_000L + it * 1000L }
        val invokedBefore = loopInvoked
        runBlocking { runner.run(job = "main", generation = 1L, isStopped = { false }) }
        val ran = lastRun != lastRunReading
        assertEquals(ran, loopInvoked == invokedBefore + 1, "the reading is marked as used exactly when the loop was invoked")
        if (ran) assertEquals(newestReading, lastRun)
        return ran
    }

    /**
     * The trigger of `integration/kusi-4.0.0-r2` (`isLoopRunDue` with `LoopTriggerSmbRule.waitForNextRun` and
     * `SmbIntervalGate.tooSoon` written out): frozen here, not to be "kept in step" with production.
     */
    private fun round2Trigger(loopInterval: Int, smbInterval: Int, sinceLastRun: Long, lastBolus: Long?, now: Long, smb: Boolean): Boolean {
        val loopIntervalMs = loopInterval * 60_000L
        if (sinceLastRun <= 0) return false
        if (sinceLastRun < loopIntervalMs - 30_000L) return false
        if (sinceLastRun >= 5 * 60_000L - 30_000L) return true
        if (!smb) return true
        // The gate opens at lastBolus + SMB interval - 6 s; no bolus counts as a bolus at time 0
        val gateOpensAt = (lastBolus ?: 0L) + smbInterval * 60_000L - 6_000L
        val refusedNow = gateOpensAt > now
        val nextRunIn = loopIntervalMs - 30_000L
        val opensBeforeTheNextRun = gateOpensAt <= now + nextRunIn - 1
        return !(refusedNow && opensBeforeTheNextRun)
    }

    @Test
    fun `loop interval 1 - every reading at least 30 s after the last looped one runs, whatever the last bolus`() {
        val problems = ArrayList<String>()
        val sinceLastRun = listOf(30_000L, 45_000L, 56_200L, 59_800L, 60_000L, 70_000L, 120_000L, 269_999L, 300_000L, 720_000L)
        for (smbInterval in smbIntervals) for (since in sinceLastRun) {
            for (offset in offsets) for (smb in listOf(true, false))
                if (!triggerRuns(1, smbInterval, since, offset, smb))
                    problems += "SMB interval $smbInterval (SMB ${if (smb) "on" else "off"}), reading ${since / 1000.0} s after the last looped one, offset $offset s: no run"
            if (!triggerRuns(1, smbInterval, since, null)) problems += "SMB interval $smbInterval, reading ${since / 1000.0} s after the last looped one, no bolus: no run"
        }
        if (problems.isNotEmpty()) fail("${problems.size} readings left out:\n" + problems.take(40).joinToString("\n"))
    }

    /** The reading rule stays: a reading less than 30 s after a looped one, the same reading again and an older one never run. */
    @Test
    fun `loop interval 1 - a reading less than 30 s after the last looped one does not run`() {
        for (smbInterval in smbIntervals) for (since in listOf(-60_000L, 0L, 1L, 1_000L, 8_000L, 29_000L, 29_999L)) for (offset in listOf(0, 6, 7, 35, 36, 70))
            assertFalse(triggerRuns(1, smbInterval, since, offset), "SMB interval $smbInterval, reading $since ms after the last looped one, offset $offset s")
    }

    /** At loop interval 1 the decision cannot depend on the bolus or on the SMB setting: the trigger does not read them. */
    @Test
    fun `loop interval 1 - the trigger asks neither for the last bolus nor for the SMB setting`() {
        for (offset in offsets) assertTrue(triggerRuns(1, 1, 60_000L, offset))
        runBlocking {
            verify(persistenceLayer, never()).getNewestBolus()
            verify(constraintsChecker, never()).isSMBModeEnabled()
        }
    }

    @Test
    fun `loop interval 2 to 10 - every decision is the one of round 2`() {
        val problems = ArrayList<String>()
        var decisions = 0
        var leftOutBySmbRule = 0
        for (loopInterval in 2..10) {
            val loopIntervalMs = loopInterval * 60_000L
            val sinceLastRun = sortedSetOf(
                60_000L, 120_000L, 180_000L, 240_000L, 269_999L, 270_000L, 300_000L,
                loopIntervalMs - 60_000L, loopIntervalMs - 30_001L, loopIntervalMs - 30_000L, loopIntervalMs, loopIntervalMs + 60_000L
            )
            for (smbInterval in smbIntervals) for (since in sinceLastRun) {
                for (offset in offsets) for (smb in listOf(true, false)) {
                    val runs = triggerRuns(loopInterval, smbInterval, since, offset, smb)
                    val expected = round2Trigger(loopInterval, smbInterval, since, lastBolusTime, triggerTime, smb)
                    decisions++
                    if (!expected && since >= loopIntervalMs - 30_000L) leftOutBySmbRule++
                    if (runs != expected)
                        problems += "loop $loopInterval, SMB $smbInterval (${if (smb) "on" else "off"}), reading ${since / 1000.0} s after the last run, offset $offset s: " +
                            "${if (runs) "runs" else "no run"}, round 2 ${if (expected) "runs" else "no run"}"
                }
                val runs = triggerRuns(loopInterval, smbInterval, since, null)
                if (runs != round2Trigger(loopInterval, smbInterval, since, null, triggerTime, true))
                    problems += "loop $loopInterval, SMB $smbInterval, reading ${since / 1000.0} s after the last run, no bolus: ${if (runs) "runs" else "no run"}"
            }
        }
        if (problems.isNotEmpty()) fail("${problems.size} of $decisions decisions differ from round 2:\n" + problems.take(40).joinToString("\n"))
        // The sweep reaches the SMB rule, it is not only the loop interval that decides
        assertTrue(leftOutBySmbRule > 1000, "decisions left out by the SMB rule: $leftOutBySmbRule")
    }

    /**
     * The same as numbers a reader can check, for the reading one loop interval after the last run: the offsets
     * (seconds short of the SMB interval) at which the round 2 SMB rule leaves the run out. The gate allows up to
     * 6 s (run); from 7 s on it refuses, and the run is left out while the gate opens before the next normal run
     * could come (loop interval - 30 s), that is up to 95 s (loop interval 2), 155 s (3), 215 s (4). From loop
     * interval 5 on the rule is not reached.
     */
    @Test
    fun `loop interval 2 to 10 - the offsets the SMB rule leaves out`() {
        val expectedLeftOut = mapOf(
            2 to (7..70).toList() + listOf(95),
            3 to (7..70).toList() + listOf(95, 96, 155),
            4 to (7..70).toList() + listOf(95, 96, 155, 156, 215)
        )
        for (loopInterval in 2..10) for (smbInterval in smbIntervals) {
            val leftOut = offsets.filter { !triggerRuns(loopInterval, smbInterval, loopInterval * 60_000L, it) }
            assertEquals(expectedLeftOut[loopInterval] ?: emptyList(), leftOut, "loop interval $loopInterval, SMB interval $smbInterval")
        }
    }

    @Test
    fun `the rule object - every reading only at loop interval 1`() {
        assertTrue(LoopTriggerSmbRule.runsOnEveryReading(60_000L))
        for (minutes in 2..10) assertFalse(LoopTriggerSmbRule.runsOnEveryReading(minutes * 60_000L), "loop interval $minutes")
        assertFalse(LoopTriggerSmbRule.runsOnEveryReading(60_001L))
    }
}
