package kusi.replay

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
import kotlin.test.fail

/**
 * Which 1 minute readings start a loop run: the port's gate (`PostCalculationRunner.invokeLoop` and its
 * private `isLoopRunDue`, the real class with mocked collaborators) against 3.4.2.6.
 *
 * 3.4.2.6 (upstream and kusi, `InvokeLoopWorker`): a calculation started by a new BG runs the loop when the
 * newest bucketed value is newer than the last BG-triggered run. It has no loop interval setting, and 3.4
 * re-anchors the 5 minute grid on the newest reading every run, so on 1 minute data every reading starts a
 * run. That rule is written out in [run34].
 *
 * Timing of the simulation: reading k arrives at minute k, the calculation reaches the loop 20 s later. An SMB
 * decided by a run is recorded [Config.atSec] seconds after the run (time from the gate to the bolus record);
 * a manual bolus is given at second [Config.atSec] of minute 0. A bolus counts only from its timestamp on.
 * "SMB possible" on the port side is the port's own rule, `SmbIntervalGate` (`DetermineBasalAutoISF`,
 * `LoopPlugin` and `CommandSMBBolus` use it: allowed from SMB interval - 6 s on, at exactly - 6 s too). On the
 * 3.4 side it is the 3.2.1 determine_basal rule `lastBolusAge > SMB interval - 6 s` (kusi 3.4
 * `SmbInterval.isTooSoon` is the same).
 *
 * Gate rule, loop interval 2 and above, since the round 2 "DOSING:" commit of track loop-timing: `isLoopRunDue`
 * asks `SmbIntervalGate` itself (`LoopTriggerSmbRule.waitForNextRun`), so it leaves out only a run in which the
 * gate refuses an SMB but allows one within the next loop interval - 30 s. Before, it compared `lastBolus + SMB
 * interval` without the 6 s tolerance (tables before and after in DOSING_REVIEW_R2.md).
 *
 * Loop interval 1 since the round 3 "DOSING:" commit of track every-reading (`LoopTriggerSmbRule.runsOnEveryReading`,
 * DOSING_REVIEW_R3.md): the trigger has no SMB rule, every reading runs the loop, as in 3.4.2.6. In round 2 a
 * bolus recorded 7 to 35 s after the gate of a run left out the next run (mark "-", now "R"). The only mark that
 * still differs from 3.4 at loop interval 1 is the 1 ms tie at exactly 6 s (`>=` against `>`). See [bolusDelaySweep].
 *
 * Not modelled: a chain cancelled and replaced by a chain not started by a new BG (3.4 then skips that BG,
 * issue #5066); readings that come early or late and a calculation delay that varies from run to run (both in
 * [LoopJitterCadenceTest]); the algorithm's own SMB decision (in "SMB on every possible run" every possible run
 * delivers one, otherwise only the named bolus exists).
 */
class LoopCadenceTableTest : TestBaseWithProfile() {

    @Mock lateinit var workflowChainData: WorkflowChainData
    @Mock lateinit var loop: Loop
    @Mock lateinit var widgetUpdater: WidgetUpdater
    @Mock lateinit var processedDeviceStatusData: ProcessedDeviceStatusData
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var ads: AutosensDataStore
    @Mock lateinit var sceneExpiryCheck: SceneExpiryCheck

    enum class Event(val text: String) {
        SMB("one SMB, by the run at minute 0"),
        SMB_EVERY_RUN("SMB on every possible run"),
        MANUAL_BOLUS("one manual bolus in minute 0, no SMB")
    }

    data class Config(val loopInterval: Int, val smbInterval: Int, val event: Event, val atSec: Long = 0) {

        val bolusText: String
            get() = if (event == Event.MANUAL_BOLUS) "at 0:%02d".format(atSec) else "run + $atSec s"
    }

    /**
     * What happened at one reading: no run, no run although `SmbIntervalGate` would have allowed an SMB at
     * that moment (port only), a run, or a run that could deliver an SMB.
     */
    enum class Mark(val symbol: String) { NONE("-"), LOST("x"), RUN("R"), RUN_SMB("S") }

    private val start = T.hours(10).msecs()
    private val minutes = 12

    @BeforeEach
    fun setUpRunner() {
        whenever(config.APS).thenReturn(false)
        whenever(iobCobCalculator.ads).thenReturn(ads)
        val cache = mock<OverviewDataCache>()
        whenever(cache.timeRangeFlow).thenReturn(MutableStateFlow(null))
        val data = PostCalculationData(overviewData = mock<OverviewData>(), cache = cache, signals = mock<CalculationSignalsEmitter>(), runLoopAndWidgetPhase = true)
        whenever(workflowChainData.postFor(anyOrNull(), any())).thenReturn(data)
    }

    private fun runner() = PostCalculationRunner(
        aapsLogger, workflowChainData, iobCobCalculator, loop, widgetUpdater, config, processedDeviceStatusData, profileUtil, preferences,
        persistenceLayer, constraintsChecker, dateUtil, sceneExpiryCheck, mock()
    )

    private fun readingTime(minute: Int) = start + T.mins(minute.toLong()).msecs()
    private fun runTime(minute: Int) = readingTime(minute) + 20_000L

    /** Boluses of one simulation; one counts only from its timestamp on. */
    private class Boluses(c: Config, start: Long) {

        private val times = ArrayList<Long>().apply { if (c.event == Event.MANUAL_BOLUS) add(start + c.atSec * 1000) }
        fun newestAt(now: Long): Long? = times.filter { it <= now }.maxOrNull()
        fun add(time: Long) = times.add(time)
    }

    private fun delivers(c: Config, minute: Int, possible: Boolean) = possible && when (c.event) {
        Event.SMB -> minute == 0
        Event.SMB_EVERY_RUN -> true
        Event.MANUAL_BOLUS -> false
    }

    /** The port: one real runner pass per reading. */
    private fun runPort(c: Config): List<Mark> {
        val boluses = Boluses(c, start)
        var lastRun = 0L
        var wallClock = start
        var minute = 0
        var possibleThisRun = false
        fun smbAllowedNow() = boluses.newestAt(wallClock).let { it == null || !SmbIntervalGate.tooSoon(it, c.smbInterval, wallClock) }
        whenever(loop.lastBgTriggeredRun).thenAnswer { lastRun }
        doAnswer { lastRun = it.getArgument(0); null }.whenever(loop).lastBgTriggeredRun = any()
        val bolus = mock<BS>()
        whenever(bolus.timestamp).thenAnswer { boluses.newestAt(wallClock) }
        runBlocking {
            whenever(loop.invoke(any(), any(), any())).thenAnswer {
                possibleThisRun = smbAllowedNow()
                if (delivers(c, minute, possibleThisRun)) boluses.add(wallClock + c.atSec * 1000)
                Unit
            }
            whenever(constraintsChecker.isSMBModeEnabled()).thenReturn(ConstraintObject(true, aapsLogger))
            whenever(persistenceLayer.getNewestBolus()).thenAnswer { if (boluses.newestAt(wallClock) == null) null else bolus }
        }
        whenever(dateUtil.now()).thenAnswer { wallClock }
        whenever(preferences.get(IntKey.ApsMaxSmbFrequency)).thenReturn(c.smbInterval)
        whenever(preferences.get(IntKey.ApsLoopInterval)).thenReturn(c.loopInterval)
        val marks = ArrayList<Mark>()
        for (m in 0..minutes) {
            minute = m
            wallClock = runTime(m)
            whenever(ads.actualStatusBg()).thenReturn(InMemoryGlucoseValue(readingTime(m), 120.0))
            val before = lastRun
            possibleThisRun = false
            runBlocking { runner().run(job = "main", generation = 1L, isStopped = { false }) }
            marks += when {
                lastRun == before -> if (smbAllowedNow()) Mark.LOST else Mark.NONE
                possibleThisRun   -> Mark.RUN_SMB
                else              -> Mark.RUN
            }
        }
        return marks
    }

    /** 3.4.2.6: every new reading runs the loop; SMB possible as in 3.2.1 determine_basal. */
    private fun run34(c: Config): List<Mark> {
        val boluses = Boluses(c, start)
        var lastRun = 0L
        val marks = ArrayList<Mark>()
        for (m in 0..minutes) {
            val reading = readingTime(m)
            if (reading <= lastRun) {
                marks += Mark.NONE
                continue
            }
            lastRun = reading
            val now = runTime(m)
            // 3.2.1 DetermineBasalAutoISF: lastBolusAge > SMBInterval - 6.0 (seconds)
            val possible = boluses.newestAt(now).let { it == null || (now - it) / 1000.0 > c.smbInterval * 60.0 - 6.0 }
            if (delivers(c, m, possible)) boluses.add(now + c.atSec * 1000)
            marks += if (possible) Mark.RUN_SMB else Mark.RUN
        }
        return marks
    }

    private fun List<Mark>.text() = joinToString(" ") { it.symbol }
    private fun runs(s: String) = s.split(" ").count { it == "R" || it == "S" }
    private fun smb(s: String) = s.split(" ").count { it == "S" }
    private fun lost(s: String) = s.split(" ").count { it == "x" }

    /**
     * Expected marks for minutes 0..12, port to 3.4, derived by hand from the two gates. R = loop run,
     * S = loop run in which an SMB is possible, x = no run although the port's `SmbIntervalGate` would allow
     * an SMB at that reading, - = no run.
     */
    private val expected: Map<Config, Pair<String, String>> = linkedMapOf(
        // loop interval 1
        Config(1, 1, Event.SMB) to ("S S S S S S S S S S S S S" to "S S S S S S S S S S S S S"),
        Config(1, 2, Event.SMB) to ("S R S S S S S S S S S S S" to "S R S S S S S S S S S S S"),
        Config(1, 3, Event.SMB) to ("S R R S S S S S S S S S S" to "S R R S S S S S S S S S S"),
        Config(1, 1, Event.SMB, 3) to ("S S S S S S S S S S S S S" to "S S S S S S S S S S S S S"),
        Config(1, 2, Event.SMB, 3) to ("S R S S S S S S S S S S S" to "S R S S S S S S S S S S S"),
        Config(1, 3, Event.SMB, 3) to ("S R R S S S S S S S S S S" to "S R R S S S S S S S S S S"),
        Config(1, 1, Event.SMB, 10) to ("S R S S S S S S S S S S S" to "S R S S S S S S S S S S S"),
        Config(1, 2, Event.SMB, 10) to ("S R R S S S S S S S S S S" to "S R R S S S S S S S S S S"),
        Config(1, 3, Event.SMB, 10) to ("S R R R S S S S S S S S S" to "S R R R S S S S S S S S S"),
        Config(1, 1, Event.SMB_EVERY_RUN) to ("S S S S S S S S S S S S S" to "S S S S S S S S S S S S S"),
        Config(1, 1, Event.SMB_EVERY_RUN, 3) to ("S S S S S S S S S S S S S" to "S S S S S S S S S S S S S"),
        Config(1, 2, Event.SMB_EVERY_RUN, 3) to ("S R S R S R S R S R S R S" to "S R S R S R S R S R S R S"),
        Config(1, 3, Event.SMB_EVERY_RUN, 3) to ("S R R S R R S R R S R R S" to "S R R S R R S R R S R R S"),
        Config(1, 1, Event.SMB_EVERY_RUN, 10) to ("S R S R S R S R S R S R S" to "S R S R S R S R S R S R S"),
        Config(1, 2, Event.SMB_EVERY_RUN, 10) to ("S R R S R R S R R S R R S" to "S R R S R R S R R S R R S"),
        Config(1, 3, Event.SMB_EVERY_RUN, 10) to ("S R R R S R R R S R R R S" to "S R R R S R R R S R R R S"),
        Config(1, 1, Event.MANUAL_BOLUS, 23) to ("S S S S S S S S S S S S S" to "S S S S S S S S S S S S S"),
        Config(1, 3, Event.MANUAL_BOLUS, 23) to ("S R R S S S S S S S S S S" to "S R R S S S S S S S S S S"),
        Config(1, 1, Event.MANUAL_BOLUS, 30) to ("S R S S S S S S S S S S S" to "S R S S S S S S S S S S S"),
        Config(1, 2, Event.MANUAL_BOLUS, 30) to ("S R R S S S S S S S S S S" to "S R R S S S S S S S S S S"),
        Config(1, 3, Event.MANUAL_BOLUS, 30) to ("S R R R S S S S S S S S S" to "S R R R S S S S S S S S S"),
        // 35 s after the run at 0:20: the gate opens 29 s after the next run (round 2 left that run out)
        Config(1, 1, Event.MANUAL_BOLUS, 55) to ("S R S S S S S S S S S S S" to "S R S S S S S S S S S S S"),
        Config(1, 3, Event.MANUAL_BOLUS, 55) to ("S R R R S S S S S S S S S" to "S R R R S S S S S S S S S"),
        // 36 s after the run: the gate opens 30 s after the next run
        Config(1, 1, Event.MANUAL_BOLUS, 56) to ("S R S S S S S S S S S S S" to "S R S S S S S S S S S S S"),
        Config(1, 3, Event.MANUAL_BOLUS, 56) to ("S R R R S S S S S S S S S" to "S R R R S S S S S S S S S"),
        // loop interval 2: the x come from the loop interval itself; the SMB rule decides at the 2nd reading
        Config(2, 1, Event.SMB) to ("S x S x S x S x S x S x S" to "S S S S S S S S S S S S S"),
        Config(2, 3, Event.SMB) to ("S - - S x S x S x S x S x" to "S R R S S S S S S S S S S"),
        Config(2, 2, Event.SMB_EVERY_RUN, 3) to ("S - S - S - S - S - S - S" to "S R S R S R S R S R S R S"),
        Config(2, 3, Event.SMB_EVERY_RUN, 3) to ("S - - S - - S - - S - - S" to "S R R S R R S R R S R R S"),
        Config(2, 3, Event.SMB_EVERY_RUN, 10) to ("S - - - S - - - S - - - S" to "S R R R S R R R S R R R S"),
        Config(2, 3, Event.MANUAL_BOLUS, 55) to ("S - - - S x S x S x S x S" to "S R R R S S S S S S S S S"),
        // loop interval 5: the x come from the loop interval itself; the SMB rule is never reached
        Config(5, 1, Event.SMB) to ("S x x x x S x x x x S x x" to "S S S S S S S S S S S S S"),
        Config(5, 3, Event.SMB) to ("S - - x x S x x x x S x x" to "S R R S S S S S S S S S S"),
        Config(5, 3, Event.SMB_EVERY_RUN, 10) to ("S - - - x S - - - x S - -" to "S R R R S R R R S R R R S"),
        Config(5, 1, Event.MANUAL_BOLUS, 30) to ("S - x x x S x x x x S x x" to "S R S S S S S S S S S S S"),
        Config(5, 3, Event.MANUAL_BOLUS, 30) to ("S - - - x S x x x x S x x" to "S R R R S S S S S S S S S"),
    )

    @Test
    fun `which 1 minute readings start a loop run`() {
        val rows = ArrayList<List<String>>()
        val problems = ArrayList<String>()
        for ((c, exp) in expected) {
            val port = runPort(c).text()
            val v34 = run34(c).text()
            rows += listOf(
                c.loopInterval.toString(), c.smbInterval.toString(), c.event.text, c.bolusText, "`$port`", "`$v34`",
                "${runs(port)} / ${runs(v34)}", "${smb(port)} / ${smb(v34)}", lost(port).toString()
            )
            if (port != exp.first || v34 != exp.second) problems += "$c: expected port '${exp.first}' 3.4 '${exp.second}', measured port '$port' 3.4 '$v34'"
        }
        ReplayReport.write(
            "loop-cadence", "Loop runs on 1 minute readings, minutes 0 to 12 (R run, S run with SMB possible, x no run although an SMB was allowed, - no run)",
            listOf("loop interval", "SMB interval", "event", "bolus", "port", "3.4.2.6", "runs port / 3.4", "S port / 3.4", "x port"), rows,
            "Reading k at minute k, loop 20 s later. SMB possible: port SmbIntervalGate (last bolus at least SMB interval - 6 s ago), " +
                "3.4 3.2.1 rule (more than SMB interval - 6 s ago). 3.4.2.6 has no loop interval setting."
        )
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    /**
     * Expected marks for loop interval 1 and SMB on every possible run, port to 3.4, by SMB interval and the
     * delay from the gate of a run to the record of its SMB. Derived by hand:
     * - port: every reading runs. At the next possible run the gate (`SmbIntervalGate`) allows the SMB for a
     *   delay of up to 6 s (bolus age at least interval - 6 s): S. From 7 s on the gate refuses it: R, and the
     *   SMB is allowed in the run after it. (Round 2 left that run out for a delay of 7 to 35 s.)
     * - 3.4: every reading runs; the SMB is possible for a delay below 6 s (age more than interval - 6 s). At
     *   exactly 6 s the port allows it and 3.4 does not (the tie of `>=` against `>`).
     */
    private val sweepExpected: Map<Int, Map<String, Pair<String, String>>> = mapOf(
        1 to mapOf(
            "0" to ("S S S S S S S S S S S S S" to "S S S S S S S S S S S S S"),
            "1-5" to ("S S S S S S S S S S S S S" to "S S S S S S S S S S S S S"),
            "6" to ("S S S S S S S S S S S S S" to "S R S R S R S R S R S R S"),
            "7-35" to ("S R S R S R S R S R S R S" to "S R S R S R S R S R S R S"),
            "36" to ("S R S R S R S R S R S R S" to "S R S R S R S R S R S R S"),
        ),
        2 to mapOf(
            "0" to ("S R S R S R S R S R S R S" to "S R S R S R S R S R S R S"),
            "1-5" to ("S R S R S R S R S R S R S" to "S R S R S R S R S R S R S"),
            "6" to ("S R S R S R S R S R S R S" to "S R R S R R S R R S R R S"),
            "7-35" to ("S R R S R R S R R S R R S" to "S R R S R R S R R S R R S"),
            "36" to ("S R R S R R S R R S R R S" to "S R R S R R S R R S R R S"),
        ),
        3 to mapOf(
            "0" to ("S R R S R R S R R S R R S" to "S R R S R R S R R S R R S"),
            "1-5" to ("S R R S R R S R R S R R S" to "S R R S R R S R R S R R S"),
            "6" to ("S R R S R R S R R S R R S" to "S R R R S R R R S R R R S"),
            "7-35" to ("S R R R S R R R S R R R S" to "S R R R S R R R S R R R S"),
            "36" to ("S R R R S R R R S R R R S" to "S R R R S R R R S R R R S"),
        ),
    )

    private fun delayGroup(delay: Long) = when (delay) {
        0L -> "0"
        in 1L..5L -> "1-5"
        6L -> "6"
        in 7L..35L -> "7-35"
        else -> "36"
    }

    /**
     * Loop interval 1, SMB on every possible run, the SMB recorded 0 to 36 s after the gate of its run: every
     * reading runs for every delay (no "-" and no "x"), and the runs in which an SMB is possible are the ones of
     * 3.4.2.6 apart from the tie at exactly 6 s.
     */
    @Test
    fun bolusDelaySweep() {
        val delays = listOf(0L, 1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 10L, 20L, 29L, 30L, 35L, 36L)
        val rows = ArrayList<List<String>>()
        val problems = ArrayList<String>()
        for (smbInterval in 1..3) for (delay in delays) {
            val c = Config(1, smbInterval, Event.SMB_EVERY_RUN, delay)
            val port = runPort(c).text()
            val v34 = run34(c).text()
            rows += listOf(smbInterval.toString(), delay.toString(), "`$port`", "`$v34`", "${smb(port)} / ${smb(v34)}", lost(port).toString())
            val exp = sweepExpected.getValue(smbInterval).getValue(delayGroup(delay))
            if (port != exp.first || v34 != exp.second) problems += "$c: expected port '${exp.first}' 3.4 '${exp.second}', measured port '$port' 3.4 '$v34'"
            if (runs(port) != minutes + 1) problems += "$c: ${runs(port)} runs for ${minutes + 1} readings"
            if (delay != 6L && port != v34) problems += "$c: port '$port' differs from 3.4 '$v34'"
        }
        ReplayReport.write(
            "loop-cadence-bolus-delay", "Loop interval 1, SMB on every possible run: delay from the gate of a run to the record of its SMB, minutes 0 to 12",
            listOf("SMB interval", "SMB recorded after the run (s)", "port", "3.4.2.6", "S port / 3.4", "x port"), rows,
            "Same marks as the table above. Every reading runs (round 3). SMB possible by SmbIntervalGate (allowed from lastBolus + interval - 6 s): next run S up to 6 s, R from 7 s on."
        )
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }
}
