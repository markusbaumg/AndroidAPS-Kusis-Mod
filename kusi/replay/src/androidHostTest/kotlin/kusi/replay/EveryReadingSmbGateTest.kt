package kusi.replay

import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.BS
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.aps.SmbIntervalGate
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.nsclient.ProcessedDeviceStatusData
import app.aaps.core.interfaces.overview.OverviewData
import app.aaps.core.interfaces.overview.graph.OverviewDataCache
import app.aaps.core.interfaces.pump.BolusProgressData
import app.aaps.core.interfaces.pump.DetailedBolusInfo
import app.aaps.core.interfaces.pump.PumpWithConcentration
import app.aaps.core.interfaces.scenes.SceneExpiryCheck
import app.aaps.core.interfaces.widget.WidgetUpdater
import app.aaps.core.interfaces.workflow.CalculationSignalsEmitter
import app.aaps.core.keys.IntKey
import app.aaps.core.objects.constraints.ConstraintObject
import app.aaps.implementation.pump.PumpEnactResultObject
import app.aaps.implementation.queue.commands.CommandSMBBolus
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
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * KUSI: every-reading (round 3). The SMB interval gate decides when an SMB goes out, not the loop trigger.
 *
 * Since round 3 the trigger (`PostCalculationRunner`, the real class) runs the loop on every reading at loop
 * interval 1, also when the last bolus is too recent for an SMB. This test takes the worst loop there could be: one
 * that asks for an SMB in every run the trigger starts, without the APS (`DetermineBasalAutoISF`) and without
 * `LoopPlugin.applySMBRequest`, which both ask `SmbIntervalGate` first (their own tests: `LoopPluginTest` "no SMB
 * and no SMB log entry when the last bolus is 7 s short of the interval", `DetermineBasalReplayTest`). What is left
 * is the last of the three checks, the real queue command `CommandSMBBolus`, in front of a mocked pump.
 *
 * Shown:
 * - for every second of the offset (how far the last bolus is short of the SMB interval when the trigger fires),
 *   and for a loop that decides 0 to 20 s after the trigger, the pump gets the SMB exactly when `SmbIntervalGate`
 *   allows it at that moment; so no SMB reaches the pump less than SMB interval - 6 s after the bolus before it;
 * - over 30 minutes of readings: with the round 2 trigger in front of the same loop the pump gets the same
 *   boluses at the same times when the loop decides at the trigger's moment. When the loop decides later, round 3
 *   delivers in runs that round 2 left out, never before the gate opens (round 2 then delivered one reading later).
 *
 * Offsets and times as in `EveryReadingTriggerTest` (:workflow), which pins the trigger itself.
 */
class EveryReadingSmbGateTest : TestBaseWithProfile() {

    @Mock lateinit var workflowChainData: WorkflowChainData
    @Mock lateinit var loop: Loop
    @Mock lateinit var widgetUpdater: WidgetUpdater
    @Mock lateinit var processedDeviceStatusData: ProcessedDeviceStatusData
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var ads: AutosensDataStore
    @Mock lateinit var sceneExpiryCheck: SceneExpiryCheck
    @Mock lateinit var bolusProgressData: BolusProgressData
    @Mock lateinit var pump: PumpWithConcentration

    private val start = 36_000_000L

    // State the mocks read
    private var lastRun = 0L
    private var smbIntervalMin = 1
    private var wallClock = 0L
    private var newestReading = 0L
    private var apsDelayMs = 0L
    private var bolusRecordDelayMs = 0L

    /** Boluses in the database; one counts only from its timestamp on. */
    private val boluses = ArrayList<Long>()

    /** When the mocked pump got an SMB. */
    private val pumpBoluses = ArrayList<Long>()
    private var loopRuns = 0

    private fun newestBolus(): Long? = boluses.filter { it <= wallClock }.maxOrNull()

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
        whenever(preferences.get(IntKey.ApsLoopInterval)).thenReturn(1)
        whenever(preferences.get(IntKey.ApsMaxSmbFrequency)).thenAnswer { smbIntervalMin }
        whenever(dateUtil.now()).thenAnswer { wallClock }
        whenever(ads.actualStatusBg()).thenAnswer { InMemoryGlucoseValue(newestReading, 120.0) }
        whenever(activePlugin.activePump).thenReturn(pump)
        val bolus = mock<BS>()
        whenever(bolus.timestamp).thenAnswer { newestBolus() }
        runBlocking {
            whenever(constraintsChecker.isSMBModeEnabled()).thenReturn(ConstraintObject(true, aapsLogger))
            whenever(persistenceLayer.getNewestBolus()).thenAnswer { if (newestBolus() == null) null else bolus }
            whenever(pump.deliverTreatment(any())).thenAnswer {
                pumpBoluses += wallClock
                boluses += wallClock + bolusRecordDelayMs
                PumpEnactResultObject(rh).success(true).enacted(true)
            }
            // The worst loop: an SMB in every run, checked by nothing but the queue command
            whenever(loop.invoke(any(), any(), any())).thenAnswer {
                loopRuns++
                val triggerTime = wallClock
                wallClock = triggerTime + apsDelayMs
                runBlocking { smbCommand().execute() }
                wallClock = triggerTime
                Unit
            }
        }
    }

    private fun smbCommand() = CommandSMBBolus(
        aapsLogger, rh, dateUtil, activePlugin, persistenceLayer, preferences, bolusProgressData, pumpEnactResultProvider::invoke,
        DetailedBolusInfo().apply {
            insulin = 0.1
            bolusType = BS.Type.SMB
            // CommandSMBBolus compares this with the real clock ("SMB request too old")
            deliverAtTheLatest = System.currentTimeMillis()
        },
        1L
    )

    private val runner by lazy {
        PostCalculationRunner(
            aapsLogger, workflowChainData, iobCobCalculator, loop, widgetUpdater, config, processedDeviceStatusData, profileUtil, preferences,
            persistenceLayer, constraintsChecker, dateUtil, sceneExpiryCheck, mock()
        )
    }

    private fun reset(smbInterval: Int, apsDelaySec: Int, bolusRecordDelaySec: Int = 0) {
        lastRun = 0L
        smbIntervalMin = smbInterval
        apsDelayMs = apsDelaySec * 1000L
        bolusRecordDelayMs = bolusRecordDelaySec * 1000L
        boluses.clear()
        pumpBoluses.clear()
        loopRuns = 0
    }

    /** The real trigger for the reading at [reading], asked [triggerDelayMs] later. */
    private fun realTrigger(reading: Long, triggerDelayMs: Long = 20_000L) {
        newestReading = reading
        wallClock = reading + triggerDelayMs
        runBlocking { runner.run(job = "main", generation = 1L, isStopped = { false }) }
    }

    @Test
    fun `every offset - the pump gets the SMB exactly when the gate allows it at the loop's moment`() {
        val problems = ArrayList<String>()
        for (smbInterval in 1..3) for (apsDelaySec in listOf(0, 2, 5, 10, 20)) for (offset in 0..70) {
            // SMB interval 1: an offset above 60 s would be a bolus after the trigger, which no trigger can see
            if (offset > smbInterval * 60) continue
            reset(smbInterval, apsDelaySec)
            lastRun = start
            val reading = start + 60_000L
            val triggerTime = reading + 20_000L
            val lastBolus = triggerTime - smbInterval * 60_000L + offset * 1000L
            boluses += lastBolus
            realTrigger(reading)
            val decisionTime = triggerTime + apsDelayMs
            val gateAllows = !SmbIntervalGate.tooSoon(lastBolus, smbInterval, decisionTime)
            val case = "SMB interval $smbInterval, loop decides $apsDelaySec s after the trigger, offset $offset s"
            if (loopRuns != 1) problems += "$case: $loopRuns loop runs"
            if (pumpBoluses.isNotEmpty() != gateAllows) problems += "$case: pump ${if (pumpBoluses.isEmpty()) "got no" else "got an"} SMB, gate ${if (gateAllows) "allows" else "refuses"}"
            // The same as numbers: allowed when the bolus is at least SMB interval - 6 s old at the loop's moment
            if (gateAllows != (offset - apsDelaySec <= 6)) problems += "$case: gate ${if (gateAllows) "allows" else "refuses"}"
            for (t in pumpBoluses) if (t - lastBolus < smbInterval * 60_000L - SmbIntervalGate.TOLERANCE_MS) problems += "$case: SMB ${(t - lastBolus) / 1000.0} s after the last bolus"
        }
        if (problems.isNotEmpty()) fail(problems.take(40).joinToString("\n"))
    }

    /** The round 2 trigger at loop interval 1 (`LoopTriggerSmbRule.waitForNextRun` with a 30 s window), written out. */
    private fun round2TriggerRuns(reading: Long, triggerTime: Long): Boolean {
        val since = reading - lastRun
        if (since <= 0 || since < 30_000L) return false
        if (since >= 270_000L) return true
        val gateOpensAt = (boluses.filter { it <= triggerTime }.maxOrNull() ?: 0L) + smbIntervalMin * 60_000L - 6_000L
        return !(gateOpensAt > triggerTime && gateOpensAt <= triggerTime + 30_000L - 1)
    }

    private class Chain(val runs: Int, val pumpBoluses: List<Long>)

    /** Readings [intervalsSec] apart for 30 readings, the worst loop behind the round 3 (real) or the round 2 trigger. */
    private fun chain(round3: Boolean, smbInterval: Int, apsDelaySec: Int, bolusRecordDelaySec: Int, intervalsSec: List<Int>): Chain {
        reset(smbInterval, apsDelaySec, bolusRecordDelaySec)
        var reading = start
        for (i in 0 until 30) {
            reading += intervalsSec[i % intervalsSec.size] * 1000L
            if (round3) realTrigger(reading)
            else {
                val triggerTime = reading + 20_000L
                if (round2TriggerRuns(reading, triggerTime)) {
                    lastRun = reading
                    loopRuns++
                    wallClock = triggerTime + apsDelayMs
                    runBlocking { smbCommand().execute() }
                }
            }
        }
        return Chain(loopRuns, pumpBoluses.toList())
    }

    @Test
    fun `30 readings - the same SMBs as with the round 2 trigger, and none before the gate opens`() {
        val problems = ArrayList<String>()
        var moreRuns = 0
        var earlierThanRound2 = 0
        val readingPatterns = listOf(listOf(60), listOf(57, 63), listOf(50, 70), listOf(56, 60, 60, 62, 59, 61))
        for (smbInterval in 1..3) for (intervals in readingPatterns) for (recordDelaySec in listOf(0, 3, 4, 7, 10, 20, 30, 40)) for (apsDelaySec in listOf(0, 1, 2, 5, 10)) {
            val r3 = chain(true, smbInterval, apsDelaySec, recordDelaySec, intervals)
            val r2 = chain(false, smbInterval, apsDelaySec, recordDelaySec, intervals)
            val case = "SMB interval $smbInterval, readings $intervals s apart, bolus recorded $recordDelaySec s after the pump got it, loop $apsDelaySec s after the trigger"
            if (r3.runs != 30) problems += "$case: ${r3.runs} runs for 30 readings"
            if (r3.runs > r2.runs) moreRuns++
            // The spacing the gate guarantees: SMB interval - 6 s between the record of a bolus and the next SMB
            for ((a, b) in r3.pumpBoluses.zipWithNext())
                if (b - (a + recordDelaySec * 1000L) < smbInterval * 60_000L - SmbIntervalGate.TOLERANCE_MS)
                    problems += "$case: SMBs at ${(a - start) / 1000} s and ${(b - start) / 1000} s"
            if (apsDelaySec == 0) {
                // Decided at the trigger's moment: round 2 only left out runs in which the gate refuses, so nothing moves
                if (r3.pumpBoluses != r2.pumpBoluses) problems += "$case: SMBs round 3 ${r3.pumpBoluses.map { (it - start) / 1000 }}, round 2 ${r2.pumpBoluses.map { (it - start) / 1000 }}"
            } else if (r3.pumpBoluses != r2.pumpBoluses) earlierThanRound2++
            if (r3.pumpBoluses.size < r2.pumpBoluses.size) problems += "$case: fewer SMBs than round 2 (${r3.pumpBoluses.size} / ${r2.pumpBoluses.size})"
        }
        if (problems.isNotEmpty()) fail(problems.take(40).joinToString("\n"))
        // The sweep is not empty-handed: round 3 does run more often, and a late loop does deliver in runs round 2 left out
        assertTrue(moreRuns > 0, "cases with more runs than round 2")
        assertTrue(earlierThanRound2 > 0, "cases in which a loop that decides after the trigger delivers in a run round 2 left out")
        ReplayReport.write(
            "every-reading-smb-gate", "Round 3 trigger against the round 2 trigger, an SMB asked for in every run, 30 readings",
            listOf("cases", "with more runs than round 2", "with other SMB times than round 2 (loop after the trigger only)"),
            listOf(listOf((3 * readingPatterns.size * 8 * 5).toString(), moreRuns.toString(), earlierThanRound2.toString()))
        )
    }

    /** The trigger gives the loop nothing about the bolus: the same call whether the gate allows an SMB or not. */
    @Test
    fun `the trigger calls the loop the same way whether or not an SMB is allowed`() {
        val calls = ArrayList<List<Any?>>()
        runBlocking { whenever(loop.invoke(any(), any(), any())).thenAnswer { calls += it.arguments.toList(); Unit } }
        for (offset in listOf(0, 30)) {
            reset(1, 0)
            lastRun = start
            boluses += start + 80_000L - 60_000L + offset * 1000L
            realTrigger(start + 60_000L)
        }
        assertEquals(2, calls.size)
        assertEquals(calls[0], calls[1])
    }
}
