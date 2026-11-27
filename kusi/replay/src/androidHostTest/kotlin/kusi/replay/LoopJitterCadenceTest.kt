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
import app.aaps.workflow.kusi.LoopTriggerSmbRule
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
import java.io.File
import java.util.PriorityQueue
import kotlin.math.max
import kotlin.random.Random
import kotlin.test.fail

/**
 * KUSI: loop-timing (round 2), every-reading (round 3). Loop runs at reading jitter, loop interval 1: the port's
 * real trigger (`PostCalculationRunner`; since round 3 without an SMB rule at loop interval 1, so every reading at
 * least 30 s after the last looped one runs) against the trigger of the installed 3.4.2.6 kusi build
 * (`InvokeLoopWorker`: a calculation caused by a new BG runs the loop when the newest reading is newer than the
 * last BG-triggered run and less than 9 min old). Analysis only: nothing in production code is changed by this
 * test, it measures where the two differ.
 *
 * What both builds share, and is modelled once: how a database change becomes a calculation. Both have the same
 * `HistoryChangeScheduler` (3.4 kusi backported it from upstream, 2b5951228f; only the "new BG" flag is carried
 * as a timestamp there): a change starts a 5 s debounce; changes in that time, and while the fired change waits
 * for a running calculation to end, are merged into it (a change older than the waiting one restarts the
 * debounce); then the calculation starts with the readings that are in the database at that moment. Here a
 * calculation reaches the loop trigger [PREPARE_MS] after its start and ends [POST_MS] after the trigger (the
 * same in both builds: the 3.4 kusi build loops right after IOB/COB, the port after its graph preparation; that
 * difference is a few hundred ms on a phone and is not measured here). Changes: each reading (arrives at
 * [Reading.arrival]) and each SMB record (an SMB is recorded `bolus +n s` after the trigger of the run that
 * decided it, and is a database change too), and in two scenarios a database change that is not a reading (a
 * temp basal record, a treatment or profile from Nightscout) at a fixed time after each reading. Not modelled:
 * the temp basal records of the runs themselves, a calculation stopped from outside (profile switch, settings),
 * the loop's own wait for an empty queue, and that the 3.4 build gives a cancelled run's reading no second run.
 *
 * SMB policy: an SMB in every run in which the build's SMB interval rule allows one (port `SmbIntervalGate`,
 * 3.4 the 3.2.1 rule `age > interval - 6 s`). That is the case that stresses the trigger most. A run whose trigger
 * comes while the SMB of an earlier run is decided but not recorded yet allows no SMB in either build (the loop
 * waits for the queue, and then sees the new bolus). Bolus delays are whole seconds plus 0.5 s, so no bolus age
 * is exactly SMB interval - 6 s (the `>=` / `>` tie between the two rules, 1 ms wide in real time, is covered by
 * `LoopCadenceTableTest`) and no record falls on the same millisecond as a trigger.
 *
 * Counted per scenario: loop runs, runs in which an SMB is allowed (S), x = calculations in which the port left
 * out an unused reading although `SmbIntervalGate` allowed an SMB, port runs from a calculation that no new
 * reading started (3.4 never runs the loop there), readings that only one build looped, and the longest time
 * between two loop runs.
 */
class LoopJitterCadenceTest : TestBaseWithProfile() {

    @Mock lateinit var workflowChainData: WorkflowChainData
    @Mock lateinit var loop: Loop
    @Mock lateinit var widgetUpdater: WidgetUpdater
    @Mock lateinit var processedDeviceStatusData: ProcessedDeviceStatusData
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var ads: AutosensDataStore
    @Mock lateinit var sceneExpiryCheck: SceneExpiryCheck

    /** One CGM reading: its timestamp, and when it reaches the database. */
    data class Reading(val ts: Long, val arrival: Long = ts)

    class Scenario(
        val name: String, val text: String, val readings: List<Reading>, val otherChanges: List<Long> = emptyList(),
        val prepareMs: Long = PREPARE_MS, val postMs: Long = POST_MS
    )

    /** [bolusDelayMs]: from the trigger of a run to the record of its SMB. Half seconds, so that no age is exactly a whole second. */
    data class Cfg(val smbInterval: Int, val bolusDelayMs: Long, val smb: Boolean = true) {

        val text: String get() = if (!smb) "SMB off" else "SMB $smbInterval min, bolus +${bolusDelayMs / 1000.0} s"
    }

    enum class Version { PORT, V34 }

    /**
     * Which SMB rule the port's trigger uses. [REAL] is the production `PostCalculationRunner`: since the round 3
     * `DOSING:` commit of track every-reading it has no SMB rule at loop interval 1 (owner option (b) of
     * `DOSING_REVIEW_R2.md` (1), chosen by the owner). The others run a copy of `isLoopRunDue` in this test
     * ([copyOfTrigger]) that differs only in the SMB rule: [COPY_CURRENT] the production rule (no SMB rule; it must
     * give exactly what [REAL] gives, which checks the copy of the rest), [BEFORE_FIX] the rule before the round 2
     * `DOSING:` commit 0431e0736c (full SMB interval, no tolerance), [ROUND_2] the rule of round 2
     * (`LoopTriggerSmbRule.waitForNextRun`, still the rule of loop interval 2 and above), [OPTION_A] owner option (a):
     * left out only while the gate refuses an SMB now and the full interval ends within the window (the old upper
     * edge). Only [REAL] is in production.
     */
    enum class PortRule(val label: String) { REAL("round 3"), COPY_CURRENT("round 3 (copy)"), BEFORE_FIX("before"), ROUND_2("round 2"), OPTION_A("(a)") }

    data class Run(val gate: Long, val reading: Long, val smbPossible: Boolean, val byNewBg: Boolean)

    class Outcome(val runs: List<Run>, val lost: Int, val log: List<String>)

    private class Pending(val fireAt: Long, val oldest: Long, var newBg: Boolean)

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

    private fun newestBolus(boluses: List<Long>, now: Long): Long? = boluses.filter { it <= now }.maxOrNull()

    private fun clock(t: Long): String {
        val s = (t - T0) / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    private class Running(val start: Long, val gate: Long, val newest: Long?, val newBg: Boolean)

    /**
     * `PostCalculationRunner.invokeLoop` / `isLoopRunDue` at loop interval 1, with the SMB rule of [rule]. True when the
     * loop runs for [newest]. Kept line by line with the production code; [COPY_CURRENT][PortRule.COPY_CURRENT] is
     * compared with the real runner in every scenario (`the copy of the trigger gives what the real trigger gives`).
     */
    private fun copyOfTrigger(rule: PortRule, newest: Long?, lastRun: Long, lastBolus: Long?, now: Long, c: Cfg): Boolean {
        newest ?: return false
        val sinceLastRun = newest - lastRun
        if (sinceLastRun <= 0) return false
        val loopInterval = T.mins(1).msecs()
        if (sinceLastRun < loopInterval - READING_JITTER_MS) return false
        if (rule == PortRule.COPY_CURRENT) return LoopTriggerSmbRule.runsOnEveryReading(loopInterval)
        if (sinceLastRun >= T.mins(5).msecs() - READING_JITTER_MS) return true
        if (!c.smb) return true
        val lastBolusTime = lastBolus ?: 0L
        val window = loopInterval - READING_JITTER_MS
        val fullInterval = T.mins(c.smbInterval.toLong()).msecs()
        return when (rule) {
            PortRule.REAL         -> error("REAL runs the production runner")
            PortRule.COPY_CURRENT -> error("decided above")
            PortRule.ROUND_2      -> !LoopTriggerSmbRule.waitForNextRun(lastBolusTime, c.smbInterval, now, window)
            // 0431e0736c^: the four lines the DOSING commit replaced
            PortRule.BEFORE_FIX   -> {
                val smbFreeAt = lastBolusTime + fullInterval
                if (smbFreeAt <= now) true else smbFreeAt >= now + window
            }

            PortRule.OPTION_A     -> !(SmbIntervalGate.tooSoon(lastBolusTime, c.smbInterval, now) && lastBolusTime + fullInterval < now + window)
        }
    }

    private fun simulate(s: Scenario, c: Cfg, v: Version, rule: PortRule = PortRule.REAL): Outcome {
        val arrivals = ArrayDeque(s.readings.sortedWith(compareBy({ it.arrival }, { it.ts })))
        val others = ArrayDeque(s.otherChanges.sorted())
        val bolusRecords = PriorityQueue<Long>()
        val boluses = ArrayList<Long>()
        val inDatabase = ArrayList<Long>()
        var pending: Pending? = null
        var running: Running? = null
        var busyUntil = Long.MIN_VALUE
        var last34 = 0L
        var portLast = 0L
        var wallClock = 0L
        var newestForRunner: Long? = null
        val runs = ArrayList<Run>()
        val log = ArrayList<String>()
        var lost = 0

        whenever(loop.lastBgTriggeredRun).thenAnswer { portLast }
        doAnswer { portLast = it.getArgument(0); null }.whenever(loop).lastBgTriggeredRun = any()
        val bolus = mock<BS>()
        whenever(bolus.timestamp).thenAnswer { newestBolus(boluses, wallClock) }
        runBlocking {
            whenever(constraintsChecker.isSMBModeEnabled()).thenReturn(ConstraintObject(c.smb, aapsLogger))
            whenever(persistenceLayer.getNewestBolus()).thenAnswer { if (newestBolus(boluses, wallClock) == null) null else bolus }
        }
        whenever(dateUtil.now()).thenAnswer { wallClock }
        whenever(preferences.get(IntKey.ApsMaxSmbFrequency)).thenReturn(c.smbInterval)
        whenever(preferences.get(IntKey.ApsLoopInterval)).thenReturn(1)
        whenever(ads.actualStatusBg()).thenAnswer { newestForRunner?.let { InMemoryGlucoseValue(it, 120.0) } }

        // HistoryChangeScheduler.schedule: nothing waiting, or an older change -> (re)start the debounce; else merge
        fun schedule(t: Long, oldest: Long, newBg: Boolean) {
            val current = pending
            if (current == null || oldest < current.oldest) pending = Pending(t + DEBOUNCE_MS, oldest, newBg || current?.newBg == true)
            else current.newBg = current.newBg || newBg
        }

        // Events in time order; at the same millisecond: bolus record (a trigger at that moment sees it), trigger,
        // calculation start, reading, other change
        while (true) {
            val gateAt = running?.gate
            val startAt = if (running == null) pending?.let { max(it.fireAt, busyUntil) } else null
            val candidates = listOfNotNull(bolusRecords.peek(), gateAt, startAt, arrivals.firstOrNull()?.arrival, others.firstOrNull())
            val now = candidates.minOrNull() ?: break
            when (now) {
                bolusRecords.peek() -> {
                    val b = bolusRecords.poll()
                    boluses += b
                    schedule(b, b, false)
                }

                gateAt -> {
                    val chain = running!!
                    running = null
                    val gate = chain.gate
                    wallClock = gate
                    val newest = chain.newest?.takeIf { gate - it < BG_MAX_AGE_MS }
                    val lastBolus = newestBolus(boluses, gate)
                    // An SMB decided by an earlier run and not recorded yet is still in the queue: both builds' loop
                    // waits for an empty queue and then sees it (age about 0), so no second SMB comes from this run
                    val inFlight = bolusRecords.isNotEmpty()
                    val ran: Boolean
                    val smbPossible: Boolean
                    when (v) {
                        Version.PORT -> {
                            smbPossible = c.smb && !inFlight && (lastBolus == null || !SmbIntervalGate.tooSoon(lastBolus, c.smbInterval, gate))
                            val unused = newest != null && newest > portLast
                            if (rule == PortRule.REAL) {
                                newestForRunner = newest
                                val before = portLast
                                runBlocking { runner().run(job = "main", generation = 1L, isStopped = { false }) }
                                ran = portLast != before
                            } else {
                                ran = copyOfTrigger(rule, newest, portLast, lastBolus, gate, c)
                                if (ran) portLast = newest!!
                            }
                            if (!ran && unused && smbPossible) lost++
                        }

                        Version.V34 -> {
                            ran = chain.newBg && newest != null && newest > last34
                            if (ran) last34 = newest
                            smbPossible = c.smb && !inFlight && (lastBolus == null || (gate - lastBolus) / 1000.0 > c.smbInterval * 60.0 - 6.0)
                        }
                    }
                    log += "${clock(chain.start)} calculation (${if (chain.newBg) "new BG" else "other change"}), trigger ${clock(gate)}, newest reading " +
                        "${newest?.let { clock(it) } ?: "none"}: ${if (!ran) "no run" else if (smbPossible) "run, SMB allowed" else "run, no SMB allowed"}"
                    if (ran) {
                        runs += Run(gate, newest!!, smbPossible, chain.newBg)
                        if (smbPossible) bolusRecords.add(gate + c.bolusDelayMs)
                    }
                }

                startAt -> {
                    // The calculation loads the readings that are in the database when it starts
                    val chain = pending!!
                    pending = null
                    running = Running(now, now + s.prepareMs, inDatabase.maxOrNull(), chain.newBg)
                    busyUntil = now + s.prepareMs + s.postMs
                }

                arrivals.firstOrNull()?.arrival -> {
                    val r = arrivals.removeFirst()
                    inDatabase += r.ts
                    schedule(now, r.ts, true)
                }

                else -> {
                    others.removeFirst()
                    schedule(now, now, false)
                }
            }
        }
        return Outcome(runs, lost, log)
    }

    // ---------- scenarios ----------

    private fun regular(minutes: Int = MINUTES) = (0..minutes).map { Reading(T0 + it * 60_000L) }

    private fun byIntervals(intervalsSec: List<Long>): List<Reading> {
        var t = T0
        return listOf(Reading(t)) + intervalsSec.map { t += it * 1000; Reading(t) }
    }

    private val scenarios: List<Scenario> by lazy {
        val random = Random(20261127)
        val randomIntervals = List(MINUTES) { random.nextLong(50, 71) }
        val arrivalLag = Random(42)
        listOf(
            Scenario("every-60s", "a reading every 60 s (control)", regular()),
            Scenario("alternating-50-70s", "readings 50 s and 70 s apart, alternating", byIntervals(List(MINUTES) { if (it % 2 == 0) 50L else 70L })),
            Scenario("random-50-70s", "readings 50 to 70 s apart, random (seed 20261127)", byIntervals(randomIntervals)),
            Scenario("arrival-lag-0-20s", "timestamps every 60 s, each arrives 0 to 20 s late, random (seed 42)",
                     regular().map { Reading(it.ts, it.ts + arrivalLag.nextLong(0, 20_001)) }),
            Scenario("pair-8s", "every 60 s, every 7th reading followed by a second one 8 s later",
                     (regular() + regular().filterIndexed { i, _ -> i % 7 == 3 }.map { Reading(it.ts + 8_000L) }).sortedBy { it.ts }),
            Scenario("pair-3s", "every 60 s, every 7th reading followed by a second one 3 s later",
                     (regular() + regular().filterIndexed { i, _ -> i % 7 == 3 }.map { Reading(it.ts + 3_000L) }).sortedBy { it.ts }),
            Scenario("early-extra-10s", "every 60 s, after every 7th reading an extra one 50 s later (10 s before the next)",
                     (regular() + regular().filterIndexed { i, _ -> i % 7 == 3 }.map { Reading(it.ts + 50_000L) }).sortedBy { it.ts }),
            Scenario("gap-6min", "every 60 s, no readings from minute 21 to 25 (6 min gap)", regular().filterIndexed { i, _ -> i !in 21..25 }),
            Scenario("gap-12min", "every 60 s, no readings from minute 21 to 31 (12 min gap)", regular().filterIndexed { i, _ -> i !in 21..31 }),
            Scenario("gap-12min-backfill", "12 min gap; the 11 missed readings arrive 1 s apart after the live one at minute 32",
                     regular().mapIndexed { i, r -> if (i in 21..31) Reading(r.ts, T0 + 32 * 60_000L + (i - 20) * 1000L) else r }),
            Scenario("long-calculation", "every 60 s, a calculation takes 65 s (trigger 50 s after start, end 15 s later)", regular(), prepareMs = 50_000L, postMs = 15_000L),
            Scenario("other-change-25s", "every 60 s, a database change that is not a reading 25 s after every reading (5 s after its trigger)",
                     regular(), otherChanges = regular().map { it.ts + 25_000L }),
            Scenario("other-change-40s", "every 60 s, a database change that is not a reading 40 s after every reading",
                     regular(), otherChanges = regular().map { it.ts + 40_000L }),
        )
    }

    private val cfgs = listOf(Cfg(1, 3_500), Cfg(1, 10_500), Cfg(1, 20_500), Cfg(1, 30_500), Cfg(3, 3_500), Cfg(3, 20_500), Cfg(1, 0, smb = false))

    private fun longestGapSec(runs: List<Run>): Long = runs.zipWithNext { a, b -> (b.gate - a.gate) / 1000 }.maxOrNull() ?: 0

    /**
     * Expected numbers per scenario and setting:
     * runs port / 3.4, S port / 3.4, x port, port runs from a calculation no new reading started,
     * readings looped by 3.4 only, readings looped by the port only, longest time between runs (s) port / 3.4.
     */
    private val expected: Map<String, String> = linkedMapOf(
        "every-60s | SMB 1 min, bolus +3.5 s" to "61 / 61 | 61 / 61 | 0 | 0 | 0 | 0 | 60 / 60",
        "every-60s | SMB 1 min, bolus +10.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 60 / 60",
        "every-60s | SMB 1 min, bolus +20.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 60 / 60",
        "every-60s | SMB 1 min, bolus +30.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 70 / 70",
        "every-60s | SMB 3 min, bolus +3.5 s" to "61 / 61 | 21 / 21 | 0 | 0 | 0 | 0 | 60 / 60",
        "every-60s | SMB 3 min, bolus +20.5 s" to "61 / 61 | 16 / 16 | 0 | 0 | 0 | 0 | 60 / 60",
        "every-60s | SMB off" to "61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 60 / 60",
        "alternating-50-70s | SMB 1 min, bolus +3.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 70 / 70",
        "alternating-50-70s | SMB 1 min, bolus +10.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 69 / 69",
        "alternating-50-70s | SMB 1 min, bolus +20.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 60 / 60",
        "alternating-50-70s | SMB 1 min, bolus +30.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 70 / 70",
        "alternating-50-70s | SMB 3 min, bolus +3.5 s" to "61 / 61 | 16 / 16 | 0 | 0 | 0 | 0 | 70 / 70",
        "alternating-50-70s | SMB 3 min, bolus +20.5 s" to "61 / 61 | 16 / 16 | 0 | 0 | 0 | 0 | 70 / 70",
        "alternating-50-70s | SMB off" to "61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 70 / 70",
        "random-50-70s | SMB 1 min, bolus +3.5 s" to "61 / 61 | 44 / 44 | 0 | 0 | 0 | 0 | 70 / 70",
        "random-50-70s | SMB 1 min, bolus +10.5 s" to "61 / 61 | 35 / 35 | 0 | 0 | 0 | 0 | 70 / 70",
        "random-50-70s | SMB 1 min, bolus +20.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 70 / 70",
        "random-50-70s | SMB 1 min, bolus +30.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 70 / 70",
        "random-50-70s | SMB 3 min, bolus +3.5 s" to "61 / 61 | 17 / 17 | 0 | 0 | 0 | 0 | 70 / 70",
        "random-50-70s | SMB 3 min, bolus +20.5 s" to "61 / 61 | 16 / 16 | 0 | 0 | 0 | 0 | 70 / 70",
        "random-50-70s | SMB off" to "61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 70 / 70",
        "arrival-lag-0-20s | SMB 1 min, bolus +3.5 s" to "61 / 61 | 42 / 42 | 0 | 0 | 0 | 0 | 77 / 77",
        "arrival-lag-0-20s | SMB 1 min, bolus +10.5 s" to "61 / 61 | 34 / 34 | 0 | 0 | 0 | 0 | 72 / 72",
        "arrival-lag-0-20s | SMB 1 min, bolus +20.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 78 / 78",
        "arrival-lag-0-20s | SMB 1 min, bolus +30.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 78 / 78",
        "arrival-lag-0-20s | SMB 3 min, bolus +3.5 s" to "61 / 61 | 18 / 18 | 0 | 0 | 0 | 0 | 78 / 78",
        "arrival-lag-0-20s | SMB 3 min, bolus +20.5 s" to "61 / 61 | 16 / 16 | 0 | 0 | 0 | 0 | 78 / 78",
        "arrival-lag-0-20s | SMB off" to "61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 78 / 78",
        "pair-8s | SMB 1 min, bolus +3.5 s" to "61 / 70 | 61 / 61 | 0 | 0 | 9 | 0 | 60 / 60",
        "pair-8s | SMB 1 min, bolus +10.5 s" to "61 / 70 | 31 / 35 | 5 | 0 | 9 | 0 | 60 / 60",
        "pair-8s | SMB 1 min, bolus +20.5 s" to "61 / 70 | 31 / 35 | 5 | 0 | 9 | 0 | 60 / 60",
        "pair-8s | SMB 1 min, bolus +30.5 s" to "61 / 65 | 31 / 31 | 0 | 0 | 4 | 0 | 70 / 70",
        "pair-8s | SMB 3 min, bolus +3.5 s" to "61 / 70 | 21 / 21 | 0 | 0 | 9 | 0 | 60 / 60",
        "pair-8s | SMB 3 min, bolus +20.5 s" to "61 / 70 | 16 / 18 | 3 | 0 | 9 | 0 | 60 / 60",
        "pair-8s | SMB off" to "61 / 70 | 0 / 0 | 0 | 0 | 9 | 0 | 60 / 60",
        "pair-3s | SMB 1 min, bolus +3.5 s" to "61 / 61 | 61 / 61 | 0 | 0 | 0 | 0 | 60 / 60",
        "pair-3s | SMB 1 min, bolus +10.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 60 / 60",
        "pair-3s | SMB 1 min, bolus +20.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 60 / 60",
        "pair-3s | SMB 1 min, bolus +30.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 70 / 70",
        "pair-3s | SMB 3 min, bolus +3.5 s" to "61 / 61 | 21 / 21 | 0 | 0 | 0 | 0 | 60 / 60",
        "pair-3s | SMB 3 min, bolus +20.5 s" to "61 / 61 | 16 / 16 | 0 | 0 | 0 | 0 | 60 / 60",
        "pair-3s | SMB off" to "61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 60 / 60",
        "early-extra-10s | SMB 1 min, bolus +3.5 s" to "61 / 70 | 52 / 53 | 9 | 0 | 9 | 0 | 70 / 60",
        "early-extra-10s | SMB 1 min, bolus +10.5 s" to "61 / 70 | 35 / 35 | 0 | 0 | 9 | 0 | 70 / 60",
        "early-extra-10s | SMB 1 min, bolus +20.5 s" to "61 / 66 | 31 / 31 | 0 | 0 | 5 | 0 | 70 / 60",
        "early-extra-10s | SMB 1 min, bolus +30.5 s" to "61 / 70 | 31 / 31 | 0 | 0 | 9 | 0 | 70 / 70",
        "early-extra-10s | SMB 3 min, bolus +3.5 s" to "61 / 70 | 18 / 19 | 7 | 0 | 9 | 0 | 70 / 60",
        "early-extra-10s | SMB 3 min, bolus +20.5 s" to "61 / 68 | 16 / 16 | 0 | 0 | 7 | 0 | 70 / 60",
        "early-extra-10s | SMB off" to "61 / 70 | 0 / 0 | 0 | 0 | 9 | 0 | 70 / 60",
        "gap-6min | SMB 1 min, bolus +3.5 s" to "56 / 56 | 56 / 56 | 0 | 0 | 0 | 0 | 360 / 360",
        "gap-6min | SMB 1 min, bolus +10.5 s" to "56 / 56 | 29 / 29 | 0 | 0 | 0 | 0 | 360 / 360",
        "gap-6min | SMB 1 min, bolus +20.5 s" to "56 / 56 | 29 / 29 | 0 | 0 | 0 | 0 | 360 / 360",
        "gap-6min | SMB 1 min, bolus +30.5 s" to "56 / 56 | 29 / 29 | 0 | 0 | 0 | 0 | 360 / 360",
        "gap-6min | SMB 3 min, bolus +3.5 s" to "56 / 56 | 19 / 19 | 0 | 0 | 0 | 0 | 360 / 360",
        "gap-6min | SMB 3 min, bolus +20.5 s" to "56 / 56 | 15 / 15 | 0 | 0 | 0 | 0 | 360 / 360",
        "gap-6min | SMB off" to "56 / 56 | 0 / 0 | 0 | 0 | 0 | 0 | 360 / 360",
        "gap-12min | SMB 1 min, bolus +3.5 s" to "50 / 50 | 50 / 50 | 0 | 0 | 0 | 0 | 720 / 720",
        "gap-12min | SMB 1 min, bolus +10.5 s" to "50 / 50 | 26 / 26 | 0 | 0 | 0 | 0 | 720 / 720",
        "gap-12min | SMB 1 min, bolus +20.5 s" to "50 / 50 | 26 / 26 | 0 | 0 | 0 | 0 | 720 / 720",
        "gap-12min | SMB 1 min, bolus +30.5 s" to "50 / 50 | 26 / 26 | 0 | 0 | 0 | 0 | 720 / 720",
        "gap-12min | SMB 3 min, bolus +3.5 s" to "50 / 50 | 17 / 17 | 0 | 0 | 0 | 0 | 720 / 720",
        "gap-12min | SMB 3 min, bolus +20.5 s" to "50 / 50 | 14 / 14 | 0 | 0 | 0 | 0 | 720 / 720",
        "gap-12min | SMB off" to "50 / 50 | 0 / 0 | 0 | 0 | 0 | 0 | 720 / 720",
        "gap-12min-backfill | SMB 1 min, bolus +3.5 s" to "50 / 50 | 50 / 50 | 0 | 0 | 0 | 0 | 721 / 721",
        "gap-12min-backfill | SMB 1 min, bolus +10.5 s" to "50 / 50 | 26 / 26 | 0 | 0 | 0 | 0 | 721 / 721",
        "gap-12min-backfill | SMB 1 min, bolus +20.5 s" to "50 / 50 | 26 / 26 | 0 | 0 | 0 | 0 | 721 / 721",
        "gap-12min-backfill | SMB 1 min, bolus +30.5 s" to "50 / 50 | 26 / 26 | 0 | 0 | 0 | 0 | 721 / 721",
        "gap-12min-backfill | SMB 3 min, bolus +3.5 s" to "50 / 50 | 17 / 17 | 0 | 0 | 0 | 0 | 721 / 721",
        "gap-12min-backfill | SMB 3 min, bolus +20.5 s" to "50 / 50 | 14 / 14 | 0 | 0 | 0 | 0 | 721 / 721",
        "gap-12min-backfill | SMB off" to "50 / 50 | 0 / 0 | 0 | 0 | 0 | 0 | 721 / 721",
        "long-calculation | SMB 1 min, bolus +3.5 s" to "57 / 57 | 57 / 57 | 0 | 0 | 0 | 0 | 65 / 65",
        "long-calculation | SMB 1 min, bolus +10.5 s" to "57 / 57 | 57 / 57 | 0 | 0 | 0 | 0 | 65 / 65",
        "long-calculation | SMB 1 min, bolus +20.5 s" to "57 / 57 | 29 / 29 | 0 | 0 | 0 | 0 | 65 / 65",
        "long-calculation | SMB 1 min, bolus +30.5 s" to "57 / 57 | 29 / 29 | 0 | 0 | 0 | 0 | 65 / 65",
        "long-calculation | SMB 3 min, bolus +3.5 s" to "57 / 57 | 19 / 19 | 0 | 0 | 0 | 0 | 65 / 65",
        "long-calculation | SMB 3 min, bolus +20.5 s" to "57 / 57 | 19 / 19 | 0 | 0 | 0 | 0 | 65 / 65",
        "long-calculation | SMB off" to "57 / 57 | 0 / 0 | 0 | 0 | 0 | 0 | 65 / 65",
        "other-change-25s | SMB 1 min, bolus +3.5 s" to "61 / 61 | 61 / 61 | 0 | 0 | 0 | 0 | 60 / 60",
        "other-change-25s | SMB 1 min, bolus +10.5 s" to "61 / 61 | 41 / 41 | 0 | 0 | 0 | 0 | 65 / 65",
        "other-change-25s | SMB 1 min, bolus +20.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 65 / 65",
        "other-change-25s | SMB 1 min, bolus +30.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 70 / 70",
        "other-change-25s | SMB 3 min, bolus +3.5 s" to "61 / 61 | 21 / 21 | 0 | 0 | 0 | 0 | 60 / 60",
        "other-change-25s | SMB 3 min, bolus +20.5 s" to "61 / 61 | 16 / 16 | 0 | 0 | 0 | 0 | 65 / 65",
        "other-change-25s | SMB off" to "61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 60 / 60",
        "other-change-40s | SMB 1 min, bolus +3.5 s" to "61 / 61 | 51 / 51 | 0 | 0 | 0 | 0 | 63 / 63",
        "other-change-40s | SMB 1 min, bolus +10.5 s" to "61 / 61 | 41 / 41 | 0 | 0 | 0 | 0 | 70 / 70",
        "other-change-40s | SMB 1 min, bolus +20.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 60 / 60",
        "other-change-40s | SMB 1 min, bolus +30.5 s" to "61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 60 / 60",
        "other-change-40s | SMB 3 min, bolus +3.5 s" to "61 / 61 | 21 / 21 | 0 | 0 | 0 | 0 | 63 / 63",
        "other-change-40s | SMB 3 min, bolus +20.5 s" to "61 / 61 | 16 / 16 | 0 | 0 | 0 | 0 | 60 / 60",
        "other-change-40s | SMB off" to "61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 60 / 60"
    )

    @Test
    fun `loop runs at reading jitter, port against 3_4`() {
        val rows = ArrayList<List<String>>()
        val measured = LinkedHashMap<String, String>()
        val stepDir = File(ReplayReport.dir, "steps/loop-jitter").apply { mkdirs() }
        for (s in scenarios) for (c in cfgs) {
            val port = simulate(s, c, Version.PORT)
            val v34 = simulate(s, c, Version.V34)
            val portReadings = port.runs.map { it.reading }.toSet()
            val v34Readings = v34.runs.map { it.reading }.toSet()
            val cells = listOf(
                "${port.runs.size} / ${v34.runs.size}",
                "${port.runs.count { it.smbPossible }} / ${v34.runs.count { it.smbPossible }}",
                port.lost.toString(),
                port.runs.count { !it.byNewBg }.toString(),
                (v34Readings - portReadings).size.toString(),
                (portReadings - v34Readings).size.toString(),
                "${longestGapSec(port.runs)} / ${longestGapSec(v34.runs)}"
            )
            rows += listOf(s.text, c.text, s.readings.size.toString()) + cells
            measured["${s.name} | ${c.text}"] = cells.joinToString(" | ")
            File(stepDir, "${s.name}_${c.text.replace(" ", "").replace(",", "_").replace("+", "").replace(".", "_")}.txt")
                .writeText("port\n" + port.log.joinToString("\n") + "\n\n3.4.2.6\n" + v34.log.joinToString("\n") + "\n")
        }
        ReplayReport.write(
            "loop-jitter", "Loop interval 1 at reading jitter, 60 min: port (round 3, a run on every reading) against 3.4.2.6 kusi",
            listOf(
                "readings", "setting", "n", "runs port / 3.4", "S port / 3.4", "x port", "port runs not started by a reading",
                "readings looped by 3.4 only", "by the port only", "longest gap between runs (s) port / 3.4"
            ),
            rows,
            "Calculation: 5 s debounce, waits for a running one, trigger 15 s after its start, ends 5 s after the trigger (both builds). " +
                "SMB in every run that allows one, recorded `bolus +n s` after the trigger. Per calculation logs: build/replay-results/steps/loop-jitter/."
        )
        val problems = ArrayList<String>()
        if (measured.keys != expected.keys) problems += "cases differ: expected ${expected.keys}, measured ${measured.keys}"
        for ((k, m) in measured) if (expected[k] != m) problems += "$k: expected '${expected[k]}', measured '$m'"
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    /** The copy used for the rule variants must be the production trigger apart from the SMB rule: same runs in every case. */
    @Test
    fun `the copy of the trigger gives what the real trigger gives`() {
        val problems = ArrayList<String>()
        for (s in scenarios) for (c in cfgs) {
            val real = simulate(s, c, Version.PORT, PortRule.REAL)
            val copy = simulate(s, c, Version.PORT, PortRule.COPY_CURRENT)
            if (real.runs != copy.runs || real.lost != copy.lost)
                problems += "${s.name} | ${c.text}: real ${real.runs.size} runs, x ${real.lost}; copy ${copy.runs.size} runs, x ${copy.lost}"
        }
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    private val variantRules = listOf(PortRule.BEFORE_FIX, PortRule.ROUND_2, PortRule.OPTION_A, PortRule.REAL)

    /** Oldest reading (s at its trigger) that an SMB-capable run used: 20 s when every such run comes with its own reading. */
    private fun oldestSmbReadingSec(runs: List<Run>): Long = runs.filter { it.smbPossible }.maxOfOrNull { (it.gate - it.reading) / 1000 } ?: 0

    /** runs, S, x, runs not started by a reading, longest gap (s), oldest reading of an S run (s); x is "-" for 3.4. */
    private fun summary(o: Outcome, withX: Boolean = true): String =
        listOf(o.runs.size, o.runs.count { it.smbPossible }, if (withX) o.lost else "-", o.runs.count { !it.byNewBg }, longestGapSec(o.runs), oldestSmbReadingSec(o.runs))
            .joinToString(" ")

    /**
     * Expected per scenario and setting, for the trigger before the round 2 fix, of round 2, owner option (a),
     * round 3 (production; owner option (b) in round 2), and 3.4.2.6: "runs S x n gap age" (see [summary]). The
     * "round 3" numbers are the ones round 2 measured for option (b) with a copy of the trigger; here they are
     * measured with the production runner.
     */
    private val expectedRules: Map<String, String> = linkedMapOf(
        "every-60s | SMB 1 min, bolus +3.5 s" to "before: 31 31 30 0 120 20 | round 2: 61 61 0 0 60 20 | (a): 61 61 0 0 60 20 | round 3: 61 61 0 0 60 20 | 3.4: 61 61 - 0 60 20",
        "every-60s | SMB 1 min, bolus +10.5 s" to "before: 31 31 0 0 120 20 | round 2: 31 31 0 0 120 20 | (a): 31 31 0 0 120 20 | round 3: 61 31 0 0 60 20 | 3.4: 61 31 - 0 60 20",
        "every-60s | SMB 1 min, bolus +20.5 s" to "before: 31 31 0 0 120 20 | round 2: 31 31 0 0 120 20 | (a): 31 31 0 0 120 20 | round 3: 61 31 0 0 60 20 | 3.4: 61 31 - 0 60 20",
        "every-60s | SMB 1 min, bolus +30.5 s" to "before: 31 31 0 0 120 20 | round 2: 31 31 0 0 120 20 | (a): 31 31 0 0 120 20 | round 3: 61 31 0 0 70 20 | 3.4: 61 31 - 0 70 20",
        "every-60s | SMB 3 min, bolus +3.5 s" to "before: 46 16 15 0 120 20 | round 2: 61 21 0 0 60 20 | (a): 61 21 0 0 60 20 | round 3: 61 21 0 0 60 20 | 3.4: 61 21 - 0 60 20",
        "every-60s | SMB 3 min, bolus +20.5 s" to "before: 46 16 0 0 120 20 | round 2: 46 16 0 0 120 20 | (a): 46 16 0 0 120 20 | round 3: 61 16 0 0 60 20 | 3.4: 61 16 - 0 60 20",
        "every-60s | SMB off" to "before: 61 0 0 0 60 0 | round 2: 61 0 0 0 60 0 | (a): 61 0 0 0 60 0 | round 3: 61 0 0 0 60 0 | 3.4: 61 0 - 0 60 0",
        "alternating-50-70s | SMB 1 min, bolus +3.5 s" to "before: 31 31 0 0 120 20 | round 2: 31 31 0 0 120 20 | (a): 31 31 0 0 120 20 | round 3: 61 31 0 0 70 20 | 3.4: 61 31 - 0 70 20",
        "alternating-50-70s | SMB 1 min, bolus +10.5 s" to "before: 31 31 0 0 120 20 | round 2: 31 31 0 0 120 20 | (a): 31 31 0 0 120 20 | round 3: 61 31 0 0 69 20 | 3.4: 61 31 - 0 69 20",
        "alternating-50-70s | SMB 1 min, bolus +20.5 s" to "before: 31 31 0 0 120 20 | round 2: 31 31 0 0 120 20 | (a): 31 31 0 0 120 20 | round 3: 61 31 0 0 60 20 | 3.4: 61 31 - 0 60 20",
        "alternating-50-70s | SMB 1 min, bolus +30.5 s" to "before: 61 31 0 0 70 20 | round 2: 61 31 0 0 70 20 | (a): 61 31 0 0 70 20 | round 3: 61 31 0 0 70 20 | 3.4: 61 31 - 0 70 20",
        "alternating-50-70s | SMB 3 min, bolus +3.5 s" to "before: 46 16 0 0 120 20 | round 2: 46 16 0 0 120 20 | (a): 46 16 0 0 120 20 | round 3: 61 16 0 0 70 20 | 3.4: 61 16 - 0 70 20",
        "alternating-50-70s | SMB 3 min, bolus +20.5 s" to "before: 61 16 0 0 70 20 | round 2: 46 16 0 0 120 20 | (a): 61 16 0 0 70 20 | round 3: 61 16 0 0 70 20 | 3.4: 61 16 - 0 70 20",
        "alternating-50-70s | SMB off" to "before: 61 0 0 0 70 0 | round 2: 61 0 0 0 70 0 | (a): 61 0 0 0 70 0 | round 3: 61 0 0 0 70 0 | 3.4: 61 0 - 0 70 0",
        "random-50-70s | SMB 1 min, bolus +3.5 s" to "before: 35 35 12 0 133 20 | round 2: 44 44 0 0 122 20 | (a): 44 44 0 0 122 20 | round 3: 61 44 0 0 70 20 | 3.4: 61 44 - 0 70 20",
        "random-50-70s | SMB 1 min, bolus +10.5 s" to "before: 31 31 10 0 140 20 | round 2: 35 35 0 0 133 20 | (a): 35 35 0 0 133 20 | round 3: 61 35 0 0 70 20 | 3.4: 61 35 - 0 70 20",
        "random-50-70s | SMB 1 min, bolus +20.5 s" to "before: 31 31 0 0 140 20 | round 2: 31 31 0 0 140 20 | (a): 31 31 0 0 140 20 | round 3: 61 31 0 0 70 20 | 3.4: 61 31 - 0 70 20",
        "random-50-70s | SMB 1 min, bolus +30.5 s" to "before: 37 31 0 0 140 20 | round 2: 37 31 0 0 140 20 | (a): 37 31 0 0 140 20 | round 3: 61 31 0 0 70 20 | 3.4: 61 31 - 0 70 20",
        "random-50-70s | SMB 3 min, bolus +3.5 s" to "before: 50 17 4 0 129 20 | round 2: 51 17 0 0 124 20 | (a): 51 17 0 0 124 20 | round 3: 61 17 0 0 70 20 | 3.4: 61 17 - 0 70 20",
        "random-50-70s | SMB 3 min, bolus +20.5 s" to "before: 49 16 0 0 140 20 | round 2: 46 16 0 0 140 20 | (a): 49 16 0 0 140 20 | round 3: 61 16 0 0 70 20 | 3.4: 61 16 - 0 70 20",
        "random-50-70s | SMB off" to "before: 61 0 0 0 70 0 | round 2: 61 0 0 0 70 0 | (a): 61 0 0 0 70 0 | round 3: 61 0 0 0 70 0 | 3.4: 61 0 - 0 70 0",
        "arrival-lag-0-20s | SMB 1 min, bolus +3.5 s" to "before: 35 35 11 0 130 39 | round 2: 42 42 0 0 128 39 | (a): 42 42 0 0 128 39 | round 3: 61 42 0 0 77 39 | 3.4: 61 42 - 0 77 39",
        "arrival-lag-0-20s | SMB 1 min, bolus +10.5 s" to "before: 32 32 3 0 132 39 | round 2: 34 34 0 0 132 39 | (a): 34 34 0 0 132 39 | round 3: 61 34 0 0 72 39 | 3.4: 61 34 - 0 72 39",
        "arrival-lag-0-20s | SMB 1 min, bolus +20.5 s" to "before: 32 31 1 0 136 38 | round 2: 31 31 0 0 133 39 | (a): 31 31 0 0 133 39 | round 3: 61 31 0 0 78 39 | 3.4: 61 31 - 0 78 39",
        "arrival-lag-0-20s | SMB 1 min, bolus +30.5 s" to "before: 41 31 0 0 136 38 | round 2: 40 31 0 0 136 38 | (a): 41 31 0 0 136 38 | round 3: 61 31 0 0 78 38 | 3.4: 61 31 - 0 78 38",
        "arrival-lag-0-20s | SMB 3 min, bolus +3.5 s" to "before: 51 17 2 0 131 38 | round 2: 54 18 0 0 134 39 | (a): 54 18 0 0 134 39 | round 3: 61 18 0 0 78 39 | 3.4: 61 18 - 0 78 39",
        "arrival-lag-0-20s | SMB 3 min, bolus +20.5 s" to "before: 48 16 0 0 134 38 | round 2: 47 16 0 0 134 38 | (a): 48 16 0 0 134 38 | round 3: 61 16 0 0 78 38 | 3.4: 61 16 - 0 78 38",
        "arrival-lag-0-20s | SMB off" to "before: 61 0 0 0 78 0 | round 2: 61 0 0 0 78 0 | (a): 61 0 0 0 78 0 | round 3: 61 0 0 0 78 0 | 3.4: 61 0 - 0 78 0",
        "pair-8s | SMB 1 min, bolus +3.5 s" to "before: 35 35 26 0 120 32 | round 2: 61 61 0 0 60 20 | (a): 61 61 0 0 60 20 | round 3: 61 61 0 0 60 20 | 3.4: 70 61 - 0 60 20",
        "pair-8s | SMB 1 min, bolus +10.5 s" to "before: 35 35 0 0 120 32 | round 2: 35 35 0 0 120 32 | (a): 35 35 0 0 120 32 | round 3: 61 31 5 0 60 20 | 3.4: 70 35 - 0 60 32",
        "pair-8s | SMB 1 min, bolus +20.5 s" to "before: 44 35 0 0 120 32 | round 2: 44 35 0 0 120 32 | (a): 44 35 0 0 120 32 | round 3: 61 31 5 0 60 20 | 3.4: 70 35 - 0 60 32",
        "pair-8s | SMB 1 min, bolus +30.5 s" to "before: 31 31 0 0 120 20 | round 2: 31 31 0 0 120 20 | (a): 31 31 0 0 120 20 | round 3: 61 31 0 0 70 20 | 3.4: 65 31 - 0 70 20",
        "pair-8s | SMB 3 min, bolus +3.5 s" to "before: 53 18 9 0 120 32 | round 2: 61 21 0 0 60 20 | (a): 61 21 0 0 60 20 | round 3: 61 21 0 0 60 20 | 3.4: 70 21 - 0 60 20",
        "pair-8s | SMB 3 min, bolus +20.5 s" to "before: 46 16 3 0 120 20 | round 2: 61 18 0 0 80 32 | (a): 61 18 0 0 80 32 | round 3: 61 16 3 0 60 20 | 3.4: 70 18 - 0 60 32",
        "pair-8s | SMB off" to "before: 61 0 0 0 60 0 | round 2: 61 0 0 0 60 0 | (a): 61 0 0 0 60 0 | round 3: 61 0 0 0 60 0 | 3.4: 70 0 - 0 60 0",
        "pair-3s | SMB 1 min, bolus +3.5 s" to "before: 31 31 30 0 120 20 | round 2: 61 61 0 0 60 20 | (a): 61 61 0 0 60 20 | round 3: 61 61 0 0 60 20 | 3.4: 61 61 - 0 60 20",
        "pair-3s | SMB 1 min, bolus +10.5 s" to "before: 31 31 0 0 120 20 | round 2: 31 31 0 0 120 20 | (a): 31 31 0 0 120 20 | round 3: 61 31 0 0 60 20 | 3.4: 61 31 - 0 60 20",
        "pair-3s | SMB 1 min, bolus +20.5 s" to "before: 31 31 0 0 120 20 | round 2: 31 31 0 0 120 20 | (a): 31 31 0 0 120 20 | round 3: 61 31 0 0 60 20 | 3.4: 61 31 - 0 60 20",
        "pair-3s | SMB 1 min, bolus +30.5 s" to "before: 31 31 0 0 120 20 | round 2: 31 31 0 0 120 20 | (a): 31 31 0 0 120 20 | round 3: 61 31 0 0 70 20 | 3.4: 61 31 - 0 70 20",
        "pair-3s | SMB 3 min, bolus +3.5 s" to "before: 46 16 15 0 120 20 | round 2: 61 21 0 0 60 20 | (a): 61 21 0 0 60 20 | round 3: 61 21 0 0 60 20 | 3.4: 61 21 - 0 60 20",
        "pair-3s | SMB 3 min, bolus +20.5 s" to "before: 46 16 0 0 120 20 | round 2: 46 16 0 0 120 20 | (a): 46 16 0 0 120 20 | round 3: 61 16 0 0 60 20 | 3.4: 61 16 - 0 60 20",
        "pair-3s | SMB off" to "before: 61 0 0 0 60 0 | round 2: 61 0 0 0 60 0 | (a): 61 0 0 0 60 0 | round 3: 61 0 0 0 60 0 | 3.4: 61 0 - 0 60 0",
        "early-extra-10s | SMB 1 min, bolus +3.5 s" to "before: 35 35 26 0 120 20 | round 2: 53 53 0 0 110 30 | (a): 53 53 0 0 110 30 | round 3: 61 52 9 0 70 20 | 3.4: 70 53 - 0 60 30",
        "early-extra-10s | SMB 1 min, bolus +10.5 s" to "before: 35 35 1 0 130 30 | round 2: 35 35 0 0 120 20 | (a): 35 35 0 0 120 20 | round 3: 61 35 0 0 70 20 | 3.4: 70 35 - 0 60 20",
        "early-extra-10s | SMB 1 min, bolus +20.5 s" to "before: 31 31 0 0 130 20 | round 2: 31 31 0 0 130 20 | (a): 31 31 0 0 130 20 | round 3: 61 31 0 0 70 20 | 3.4: 66 31 - 0 60 20",
        "early-extra-10s | SMB 1 min, bolus +30.5 s" to "before: 35 31 0 0 130 20 | round 2: 35 31 0 0 130 20 | (a): 35 31 0 0 130 20 | round 3: 61 31 0 0 70 20 | 3.4: 70 31 - 0 70 20",
        "early-extra-10s | SMB 3 min, bolus +3.5 s" to "before: 52 18 9 0 110 20 | round 2: 55 19 0 0 120 30 | (a): 55 19 0 0 120 30 | round 3: 61 18 7 0 70 20 | 3.4: 70 19 - 0 60 30",
        "early-extra-10s | SMB 3 min, bolus +20.5 s" to "before: 48 16 0 0 130 20 | round 2: 46 16 0 0 130 20 | (a): 48 16 0 0 130 20 | round 3: 61 16 0 0 70 20 | 3.4: 68 16 - 0 60 20",
        "early-extra-10s | SMB off" to "before: 61 0 0 0 70 0 | round 2: 61 0 0 0 70 0 | (a): 61 0 0 0 70 0 | round 3: 61 0 0 0 70 0 | 3.4: 70 0 - 0 60 0",
        "gap-6min | SMB 1 min, bolus +3.5 s" to "before: 29 29 27 0 360 20 | round 2: 56 56 0 0 360 20 | (a): 56 56 0 0 360 20 | round 3: 56 56 0 0 360 20 | 3.4: 56 56 - 0 360 20",
        "gap-6min | SMB 1 min, bolus +10.5 s" to "before: 29 29 0 0 360 20 | round 2: 29 29 0 0 360 20 | (a): 29 29 0 0 360 20 | round 3: 56 29 0 0 360 20 | 3.4: 56 29 - 0 360 20",
        "gap-6min | SMB 1 min, bolus +20.5 s" to "before: 29 29 0 0 360 20 | round 2: 29 29 0 0 360 20 | (a): 29 29 0 0 360 20 | round 3: 56 29 0 0 360 20 | 3.4: 56 29 - 0 360 20",
        "gap-6min | SMB 1 min, bolus +30.5 s" to "before: 29 29 0 0 360 20 | round 2: 29 29 0 0 360 20 | (a): 29 29 0 0 360 20 | round 3: 56 29 0 0 360 20 | 3.4: 56 29 - 0 360 20",
        "gap-6min | SMB 3 min, bolus +3.5 s" to "before: 43 15 13 0 360 20 | round 2: 56 19 0 0 360 20 | (a): 56 19 0 0 360 20 | round 3: 56 19 0 0 360 20 | 3.4: 56 19 - 0 360 20",
        "gap-6min | SMB 3 min, bolus +20.5 s" to "before: 43 15 0 0 360 20 | round 2: 43 15 0 0 360 20 | (a): 43 15 0 0 360 20 | round 3: 56 15 0 0 360 20 | 3.4: 56 15 - 0 360 20",
        "gap-6min | SMB off" to "before: 56 0 0 0 360 0 | round 2: 56 0 0 0 360 0 | (a): 56 0 0 0 360 0 | round 3: 56 0 0 0 360 0 | 3.4: 56 0 - 0 360 0",
        "gap-12min | SMB 1 min, bolus +3.5 s" to "before: 26 26 24 0 720 20 | round 2: 50 50 0 0 720 20 | (a): 50 50 0 0 720 20 | round 3: 50 50 0 0 720 20 | 3.4: 50 50 - 0 720 20",
        "gap-12min | SMB 1 min, bolus +10.5 s" to "before: 26 26 0 0 720 20 | round 2: 26 26 0 0 720 20 | (a): 26 26 0 0 720 20 | round 3: 50 26 0 0 720 20 | 3.4: 50 26 - 0 720 20",
        "gap-12min | SMB 1 min, bolus +20.5 s" to "before: 26 26 0 0 720 20 | round 2: 26 26 0 0 720 20 | (a): 26 26 0 0 720 20 | round 3: 50 26 0 0 720 20 | 3.4: 50 26 - 0 720 20",
        "gap-12min | SMB 1 min, bolus +30.5 s" to "before: 26 26 0 0 720 20 | round 2: 26 26 0 0 720 20 | (a): 26 26 0 0 720 20 | round 3: 50 26 0 0 720 20 | 3.4: 50 26 - 0 720 20",
        "gap-12min | SMB 3 min, bolus +3.5 s" to "before: 38 14 12 0 720 20 | round 2: 50 17 0 0 720 20 | (a): 50 17 0 0 720 20 | round 3: 50 17 0 0 720 20 | 3.4: 50 17 - 0 720 20",
        "gap-12min | SMB 3 min, bolus +20.5 s" to "before: 38 14 0 0 720 20 | round 2: 38 14 0 0 720 20 | (a): 38 14 0 0 720 20 | round 3: 50 14 0 0 720 20 | 3.4: 50 14 - 0 720 20",
        "gap-12min | SMB off" to "before: 50 0 0 0 720 0 | round 2: 50 0 0 0 720 0 | (a): 50 0 0 0 720 0 | round 3: 50 0 0 0 720 0 | 3.4: 50 0 - 0 720 0",
        "gap-12min-backfill | SMB 1 min, bolus +3.5 s" to "before: 26 26 24 0 721 21 | round 2: 50 50 0 0 721 21 | (a): 50 50 0 0 721 21 | round 3: 50 50 0 0 721 21 | 3.4: 50 50 - 0 721 21",
        "gap-12min-backfill | SMB 1 min, bolus +10.5 s" to "before: 26 26 0 0 721 21 | round 2: 26 26 0 0 721 21 | (a): 26 26 0 0 721 21 | round 3: 50 26 0 0 721 21 | 3.4: 50 26 - 0 721 21",
        "gap-12min-backfill | SMB 1 min, bolus +20.5 s" to "before: 26 26 0 0 721 21 | round 2: 26 26 0 0 721 21 | (a): 26 26 0 0 721 21 | round 3: 50 26 0 0 721 21 | 3.4: 50 26 - 0 721 21",
        "gap-12min-backfill | SMB 1 min, bolus +30.5 s" to "before: 26 26 0 0 721 21 | round 2: 26 26 0 0 721 21 | (a): 26 26 0 0 721 21 | round 3: 50 26 0 0 721 21 | 3.4: 50 26 - 0 721 21",
        "gap-12min-backfill | SMB 3 min, bolus +3.5 s" to "before: 38 14 12 0 721 21 | round 2: 50 17 0 0 721 21 | (a): 50 17 0 0 721 21 | round 3: 50 17 0 0 721 21 | 3.4: 50 17 - 0 721 21",
        "gap-12min-backfill | SMB 3 min, bolus +20.5 s" to "before: 38 14 0 0 721 21 | round 2: 38 14 0 0 721 21 | (a): 38 14 0 0 721 21 | round 3: 50 14 0 0 721 21 | 3.4: 50 14 - 0 721 21",
        "gap-12min-backfill | SMB off" to "before: 50 0 0 0 721 0 | round 2: 50 0 0 0 721 0 | (a): 50 0 0 0 721 0 | round 3: 50 0 0 0 721 0 | 3.4: 50 0 - 0 721 0",
        "long-calculation | SMB 1 min, bolus +3.5 s" to "before: 57 57 0 0 65 110 | round 2: 57 57 0 0 65 110 | (a): 57 57 0 0 65 110 | round 3: 57 57 0 0 65 110 | 3.4: 57 57 - 0 65 110",
        "long-calculation | SMB 1 min, bolus +10.5 s" to "before: 29 29 28 0 130 105 | round 2: 57 57 0 0 65 110 | (a): 57 57 0 0 65 110 | round 3: 57 57 0 0 65 110 | 3.4: 57 57 - 0 65 110",
        "long-calculation | SMB 1 min, bolus +20.5 s" to "before: 29 29 0 0 130 105 | round 2: 29 29 0 0 130 105 | (a): 29 29 0 0 130 105 | round 3: 57 29 0 0 65 105 | 3.4: 57 29 - 0 65 105",
        "long-calculation | SMB 1 min, bolus +30.5 s" to "before: 29 29 0 0 130 105 | round 2: 29 29 0 0 130 105 | (a): 29 29 0 0 130 105 | round 3: 57 29 0 0 65 105 | 3.4: 57 29 - 0 65 105",
        "long-calculation | SMB 3 min, bolus +3.5 s" to "before: 57 19 0 0 65 100 | round 2: 57 19 0 0 65 100 | (a): 57 19 0 0 65 100 | round 3: 57 19 0 0 65 100 | 3.4: 57 19 - 0 65 100",
        "long-calculation | SMB 3 min, bolus +20.5 s" to "before: 43 15 14 0 130 95 | round 2: 57 19 0 0 65 100 | (a): 57 19 0 0 65 100 | round 3: 57 19 0 0 65 100 | 3.4: 57 19 - 0 65 100",
        "long-calculation | SMB off" to "before: 57 0 0 0 65 0 | round 2: 57 0 0 0 65 0 | (a): 57 0 0 0 65 0 | round 3: 57 0 0 0 65 0 | 3.4: 57 0 - 0 65 0",
        "other-change-25s | SMB 1 min, bolus +3.5 s" to "before: 61 49 12 36 85 52 | round 2: 61 61 0 0 60 20 | (a): 61 61 0 0 60 20 | round 3: 61 61 0 0 60 20 | 3.4: 61 61 - 0 60 20",
        "other-change-25s | SMB 1 min, bolus +10.5 s" to "before: 61 41 20 20 85 45 | round 2: 61 46 0 15 80 45 | (a): 61 46 0 15 80 45 | round 3: 61 41 0 0 65 25 | 3.4: 61 41 - 0 65 25",
        "other-change-25s | SMB 1 min, bolus +20.5 s" to "before: 61 41 0 20 85 45 | round 2: 61 41 0 20 85 45 | (a): 61 41 0 20 85 45 | round 3: 61 31 0 0 65 20 | 3.4: 61 31 - 0 65 20",
        "other-change-25s | SMB 1 min, bolus +30.5 s" to "before: 61 37 12 24 90 50 | round 2: 61 41 0 20 90 50 | (a): 61 41 0 20 90 50 | round 3: 61 31 0 0 70 20 | 3.4: 61 31 - 0 70 20",
        "other-change-25s | SMB 3 min, bolus +3.5 s" to "before: 53 18 17 9 120 45 | round 2: 61 21 0 0 60 20 | (a): 61 21 0 0 60 20 | round 3: 61 21 0 0 60 20 | 3.4: 61 21 - 0 60 20",
        "other-change-25s | SMB 3 min, bolus +20.5 s" to "before: 61 18 0 9 85 45 | round 2: 61 18 0 9 85 45 | (a): 61 18 0 9 85 45 | round 3: 61 16 0 0 65 20 | 3.4: 61 16 - 0 65 20",
        "other-change-25s | SMB off" to "before: 61 0 0 0 60 0 | round 2: 61 0 0 0 60 0 | (a): 61 0 0 0 60 0 | round 3: 61 0 0 0 60 0 | 3.4: 61 0 - 0 60 0",
        "other-change-40s | SMB 1 min, bolus +3.5 s" to "before: 61 53 0 8 86 60 | round 2: 61 53 0 8 86 60 | (a): 61 53 0 8 86 60 | round 3: 61 51 0 0 63 34 | 3.4: 61 51 - 0 63 34",
        "other-change-40s | SMB 1 min, bolus +10.5 s" to "before: 61 46 0 15 89 60 | round 2: 61 46 0 15 89 60 | (a): 61 46 0 15 89 60 | round 3: 61 41 0 0 70 30 | 3.4: 61 41 - 0 70 30",
        "other-change-40s | SMB 1 min, bolus +20.5 s" to "before: 61 41 0 20 100 60 | round 2: 61 41 0 20 100 60 | (a): 61 41 0 20 100 60 | round 3: 61 31 0 0 60 20 | 3.4: 61 31 - 0 60 20",
        "other-change-40s | SMB 1 min, bolus +30.5 s" to "before: 61 31 0 0 60 20 | round 2: 61 37 0 12 100 60 | (a): 61 31 0 0 60 20 | round 3: 61 31 0 0 60 20 | 3.4: 61 31 - 0 60 20",
        "other-change-40s | SMB 3 min, bolus +3.5 s" to "before: 61 18 9 9 100 60 | round 2: 61 21 0 0 63 20 | (a): 61 21 0 0 63 20 | round 3: 61 21 0 0 63 20 | 3.4: 61 21 - 0 63 20",
        "other-change-40s | SMB 3 min, bolus +20.5 s" to "before: 61 16 14 15 100 60 | round 2: 61 18 0 9 100 60 | (a): 61 18 0 9 100 60 | round 3: 61 16 0 0 60 20 | 3.4: 61 16 - 0 60 20",
        "other-change-40s | SMB off" to "before: 61 0 0 0 60 0 | round 2: 61 0 0 0 60 0 | (a): 61 0 0 0 60 0 | round 3: 61 0 0 0 60 0 | 3.4: 61 0 - 0 60 0"
    )

    /**
     * The same scenarios with the trigger's SMB rule before the round 2 fix (0431e0736c^), of round 2, owner option
     * (a) and round 3 (production: no SMB rule at loop interval 1), against 3.4. Analysis only.
     */
    @Test
    fun `loop runs at reading jitter, trigger before and after the fix and the owner options`() {
        val rows = ArrayList<List<String>>()
        val measured = LinkedHashMap<String, String>()
        for (s in scenarios) for (c in cfgs) {
            val port = variantRules.map { simulate(s, c, Version.PORT, it) }
            val v34 = simulate(s, c, Version.V34)
            val all = port + v34
            fun cell(f: (Outcome) -> Any) = all.joinToString(" / ") { f(it).toString() }
            fun portCell(f: (Outcome) -> Any) = port.joinToString(" / ") { f(it).toString() }
            rows += listOf(
                s.name, c.text,
                cell { it.runs.size }, cell { o -> o.runs.count { it.smbPossible } }, portCell { it.lost }, portCell { o -> o.runs.count { !it.byNewBg } },
                cell { longestGapSec(it.runs) }, cell { oldestSmbReadingSec(it.runs) }
            )
            measured["${s.name} | ${c.text}"] =
                variantRules.zip(port).joinToString(" | ") { (r, o) -> "${r.label}: ${summary(o)}" } + " | 3.4: ${summary(v34, withX = false)}"
        }
        ReplayReport.write(
            "loop-jitter-rules", "Loop interval 1 at reading jitter, 60 min: trigger before the round 2 fix / round 2 / option (a) / round 3 (production) / 3.4.2.6",
            listOf(
                "readings", "setting", "runs before / r2 / (a) / r3 / 3.4", "S before / r2 / (a) / r3 / 3.4", "x before / r2 / (a) / r3",
                "runs not started by a reading before / r2 / (a) / r3", "longest gap (s) before / r2 / (a) / r3 / 3.4",
                "oldest reading of an S run (s) before / r2 / (a) / r3 / 3.4"
            ),
            rows,
            "Same model as `loop-jitter`. before = rule of 0431e0736c^ (full SMB interval), r2 = round 2 (`LoopTriggerSmbRule.waitForNextRun`), " +
                "(a) = gate now, full interval for the window end, r3 = production: no SMB rule at loop interval 1. Scenario names: see `loop-jitter`."
        )
        File(ReplayReport.dir, "loop-jitter-rules-measured.txt").writeText(measured.entries.joinToString(",\n") { "        \"${it.key}\" to \"${it.value}\"" } + "\n")
        val problems = ArrayList<String>()
        if (measured.keys != expectedRules.keys) problems += "cases differ: expected ${expectedRules.keys.size}, measured ${measured.keys.size}"
        for ((k, m) in measured) if (expectedRules[k] != m) problems += "$k: expected '${expectedRules[k]}', measured '$m'"
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    companion object {

        private val T0 = T.hours(10).msecs()
        private const val MINUTES = 60
        private const val DEBOUNCE_MS = 5_000L
        private const val PREPARE_MS = 15_000L
        private const val POST_MS = 5_000L
        private val BG_MAX_AGE_MS = T.mins(9).msecs()

        /** `PostCalculationRunner.READING_JITTER` (private there). */
        private val READING_JITTER_MS = T.secs(30).msecs()
    }
}
