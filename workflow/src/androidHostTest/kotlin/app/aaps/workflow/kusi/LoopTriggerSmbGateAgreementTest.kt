package app.aaps.workflow.kusi

import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.BS
import app.aaps.core.data.time.T
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.aps.SmbIntervalGate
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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * KUSI: loop-timing. The loop trigger (`PostCalculationRunner.isLoopRunDue`, the real class with mocked
 * collaborators) and the SMB interval gate ([SmbIntervalGate], used by the APS, `LoopPlugin` and
 * `CommandSMBBolus`) agree, for every whole second.
 *
 * Setup of one decision: the last loop run was for a reading `sinceLastRun` before the newest one, the
 * trigger is asked 20 s after the newest reading (`now`), SMB is on, and the last bolus is `offset`
 * seconds short of the full SMB interval at `now` (bolus age = SMB interval - offset). Offsets 0 to 70 s
 * reach past both edges of the rule for every SMB interval: the gate's 6 s tolerance and the end of
 * the skip window.
 *
 * What "agree" means:
 * - loop interval 2 (the SMB rule decides between the normal runs): a run the gate would let
 *   deliver an SMB is never left out, and a run is left out only when the gate refuses an SMB now but
 *   allows one before the next normal run could come (loop interval - 30 s);
 * - loop interval 1, since round 3 (KUSI: every-reading, `EveryReadingTriggerTest`): the SMB rule is not
 *   asked, no run is left out, and so no delay between the trigger and the APS can lose a run;
 * - loop interval 5: the SMB interval decides nothing. A reading less than 4.5 min after the last run
 *   never runs (that is the loop interval), one 5 min after it always runs, whatever the bolus.
 *
 * Before the round 2 "DOSING:" fix the trigger left out the run at offsets 1 to 6 s, where the gate allows the
 * SMB, and ran at offsets 30 to 35 s, where the gate refuses it and allows it within 30 s. Between round 2 and
 * round 3 loop interval 1 left out offsets 7 to 35 s.
 */
class LoopTriggerSmbGateAgreementTest : TestBaseWithProfile() {

    @Mock lateinit var workflowChainData: WorkflowChainData
    @Mock lateinit var loop: Loop
    @Mock lateinit var widgetUpdater: WidgetUpdater
    @Mock lateinit var processedDeviceStatusData: ProcessedDeviceStatusData
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var ads: AutosensDataStore
    @Mock lateinit var sceneExpiryCheck: SceneExpiryCheck

    private val lastRunReading = T.hours(10).msecs()
    private val offsets = 0..70
    private val smbIntervals = listOf(1, 2, 3)

    @BeforeEach
    fun setUpRunner() {
        whenever(config.APS).thenReturn(false)
        whenever(iobCobCalculator.ads).thenReturn(ads)
        val cache = mock<OverviewDataCache>()
        whenever(cache.timeRangeFlow).thenReturn(MutableStateFlow(null))
        val data = PostCalculationData(overviewData = mock<OverviewData>(), cache = cache, signals = mock<CalculationSignalsEmitter>(), runLoopAndWidgetPhase = true)
        whenever(workflowChainData.postFor(anyOrNull(), any())).thenReturn(data)
        runBlocking { whenever(constraintsChecker.isSMBModeEnabled()).thenReturn(ConstraintObject(true, aapsLogger)) }
    }

    private fun runner() = PostCalculationRunner(
        aapsLogger, workflowChainData, iobCobCalculator, loop, widgetUpdater, config, processedDeviceStatusData, profileUtil, preferences,
        persistenceLayer, constraintsChecker, dateUtil, sceneExpiryCheck, mock()
    )

    /** One trigger decision through the real runner. True when it ran the loop. */
    private fun triggerRuns(loopInterval: Int, smbInterval: Int, sinceLastRun: Long, lastBolusTime: Long, now: Long): Boolean {
        var lastRun = lastRunReading
        whenever(loop.lastBgTriggeredRun).thenAnswer { lastRun }
        doAnswer { lastRun = it.getArgument(0); null }.whenever(loop).lastBgTriggeredRun = any()
        whenever(preferences.get(IntKey.ApsLoopInterval)).thenReturn(loopInterval)
        whenever(preferences.get(IntKey.ApsMaxSmbFrequency)).thenReturn(smbInterval)
        whenever(dateUtil.now()).thenReturn(now)
        val bolus = mock<BS>()
        whenever(bolus.timestamp).thenReturn(lastBolusTime)
        runBlocking { whenever(persistenceLayer.getNewestBolus()).thenReturn(bolus) }
        whenever(ads.actualStatusBg()).thenReturn(InMemoryGlucoseValue(lastRunReading + sinceLastRun, 120.0))
        runBlocking { runner().run(job = "main", generation = 1L, isStopped = { false }) }
        return lastRun != lastRunReading
    }

    private data class Decision(val smbInterval: Int, val offset: Int, val lastBolusTime: Long, val now: Long, val runs: Boolean)

    private fun decisions(loopInterval: Int, sinceLastRun: Long): List<Decision> =
        smbIntervals.flatMap { smbInterval ->
            offsets.map { offset ->
                val now = lastRunReading + sinceLastRun + 20_000L
                val lastBolusTime = now - T.mins(smbInterval.toLong()).msecs() + offset * 1000L
                Decision(smbInterval, offset, lastBolusTime, now, triggerRuns(loopInterval, smbInterval, sinceLastRun, lastBolusTime, now))
            }
        }

    @Test
    fun `loop interval 2 - the trigger leaves out only runs in which the gate refuses an SMB`() {
        val problems = ArrayList<String>()
        for (loopInterval in listOf(2)) {
            val sinceLastRun = T.mins(loopInterval.toLong()).msecs()
            // The earliest moment the next normal run could pass the trigger: the loop interval, less the 30 s reading jitter
            val nextRunIn = T.mins(loopInterval.toLong()).msecs() - 30_000L
            for (d in decisions(loopInterval, sinceLastRun)) {
                val gateAllowsNow = !SmbIntervalGate.tooSoon(d.lastBolusTime, d.smbInterval, d.now)
                val gateAllowsBeforeNextRun = !SmbIntervalGate.tooSoon(d.lastBolusTime, d.smbInterval, d.now + nextRunIn - 1)
                val expected = gateAllowsNow || !gateAllowsBeforeNextRun
                if (gateAllowsNow && !d.runs)
                    problems += "loop $loopInterval, SMB ${d.smbInterval}, offset ${d.offset} s: run left out although the gate allows an SMB"
                if (d.runs != expected)
                    problems += "loop $loopInterval, SMB ${d.smbInterval}, offset ${d.offset} s: trigger ${if (d.runs) "runs" else "skips"}, gate rule says ${if (expected) "run" else "skip"}"
            }
        }
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    /**
     * Loop interval 1 as numbers: no offset is left out (KUSI: every-reading, round 3). In round 2 the offsets
     * 7 to 35 s were (the gate refuses the SMB from 7 s on and allows it within 30 s up to 35 s short).
     */
    @Test
    fun `loop interval 1 - which offsets run, for every SMB interval`() {
        val expectedSkipped = emptyList<Int>()
        for (smbInterval in smbIntervals) {
            val skipped = decisions(1, T.mins(1).msecs()).filter { it.smbInterval == smbInterval && !it.runs }.map { it.offset }
            assertEquals(expectedSkipped, skipped, "SMB interval $smbInterval: offsets left out")
        }
    }

    /**
     * The limit of "agree" that round 2 had and round 3 removed: the trigger asked the gate at its own moment, the APS
     * decides later (`LoopPlugin.invoke` waits for `invokeMutex`, `runningModePreCheck` and an empty queue, which it
     * polls every second for up to 2 min while a pump command runs). When the gate opened in between, the trigger had
     * left out a run in which the APS would have allowed the SMB: with the APS d s after the trigger, offsets 7 to
     * 6 + d s (before the round 2 fix 1 to 6 + d). Now no run is left out, so none is lost for any delay.
     */
    @Test
    fun `loop interval 1 - an APS that decides later than the trigger loses no SMB-capable run`() {
        for (apsDelaySec in listOf(0, 2, 5, 10, 20)) for (smbInterval in smbIntervals) {
            val lostAtAps = decisions(1, T.mins(1).msecs())
                .filter { it.smbInterval == smbInterval && !it.runs && !SmbIntervalGate.tooSoon(it.lastBolusTime, smbInterval, it.now + apsDelaySec * 1000L) }
                .map { it.offset }
            assertEquals(emptyList(), lostAtAps, "SMB interval $smbInterval, APS $apsDelaySec s after the trigger")
        }
    }

    @Test
    fun `loop interval 5 - the SMB interval decides nothing`() {
        val problems = ArrayList<String>()
        for (readingsAfter in 1..5) {
            val sinceLastRun = T.mins(readingsAfter.toLong()).msecs()
            val expected = readingsAfter == 5
            for (d in decisions(5, sinceLastRun))
                if (d.runs != expected)
                    problems += "loop 5, reading $readingsAfter min after the last run, SMB ${d.smbInterval}, offset ${d.offset} s: ${if (d.runs) "runs" else "skips"}"
        }
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    /** The rule object on its own, the same offsets: it can only wait while the gate refuses. */
    @Test
    fun `the rule waits only while the gate refuses and opens within the window`() {
        val now = 1_700_000_000_000L
        for (smbInterval in smbIntervals) for (offset in offsets) for (nextRunInSec in listOf(30L, 90L)) {
            val lastBolusTime = now - T.mins(smbInterval.toLong()).msecs() + offset * 1000L
            val waits = LoopTriggerSmbRule.waitForNextRun(lastBolusTime, smbInterval, now, nextRunInSec * 1000L)
            // The gate opens at lastBolus + interval - 6 s, that is (offset - 6) s from now
            val opensInSec = offset - 6
            assertEquals(opensInSec > 0 && opensInSec < nextRunInSec, waits, "SMB $smbInterval, offset $offset s, next run in $nextRunInSec s")
        }
    }
}
