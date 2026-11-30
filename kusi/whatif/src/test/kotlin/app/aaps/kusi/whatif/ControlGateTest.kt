package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.control.Column
import app.aaps.kusi.whatif.control.Compare
import app.aaps.kusi.whatif.control.EraGate
import app.aaps.kusi.whatif.control.GateSummary
import app.aaps.kusi.whatif.control.Neighbours
import app.aaps.kusi.whatif.control.RaceClassifier
import app.aaps.kusi.whatif.control.RowStatus
import app.aaps.kusi.whatif.control.TtBoundaries
import app.aaps.kusi.whatif.control.Verdict
import app.aaps.kusi.whatif.engine.PrestepView
import app.aaps.kusi.whatif.engine.Settings
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.input.BuildEra
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.ListSource
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.kusi.whatif.input.SourceItem
import app.aaps.kusi.whatif.input.TimeRange
import app.aaps.kusi.whatif.pipeline.Pipeline
import app.aaps.kusi.whatif.report.LoopRecord
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The control gate (DESIGN 6.3, 6.4): row statuses, the race classifier and the verdict thresholds. */
class ControlGateTest {

    private val zone = ZoneId.of("Europe/Zurich")

    private fun rec(status: RowStatus, era: EraKind = EraKind.SAME_CODE, columns: Map<Column, Boolean>? = null) = LoopRecord(
        0L, "t", 0L, 0L, BuildEra(era, null, null, null), status, if (status == RowStatus.ENGINE) "units" else null, emptyList(), null,
        null, null, null, null, null, null, null, null, null, null,
        columns ?: if (status == RowStatus.SKIPPED) emptyMap() else mapOf(Column.UNITS to status.gatedOk, Column.VARIABLE_SENS to status.gatedOk),
        emptyList()
    )

    private fun gate(vararg parts: Pair<RowStatus, Int>): EraGate = EraGate(EraKind.SAME_CODE).also { g -> parts.forEach { (s, n) -> repeat(n) { g.add(rec(s)) } } }

    @Test
    fun verdictThresholds() {
        assertEquals(Verdict.PASS, gate(RowStatus.OK to 1000).verdict)
        // RACE: <= 0.5 % PASS, <= 1 % WARN, more FAIL
        assertEquals(Verdict.PASS, gate(RowStatus.OK to 995, RowStatus.RACE_GS to 5).verdict)
        assertEquals(Verdict.WARN, gate(RowStatus.OK to 994, RowStatus.RACE_TT to 6).verdict)
        assertEquals(Verdict.WARN, gate(RowStatus.OK to 990, RowStatus.RACE_GS to 5, RowStatus.RACE_TT to 5).verdict)
        assertEquals(Verdict.FAIL, gate(RowStatus.OK to 989, RowStatus.RACE_GS to 11).verdict)
        // ENGINE: 0 PASS, <= 0.1 % WARN, more FAIL
        assertEquals(Verdict.WARN, gate(RowStatus.OK to 999, RowStatus.ENGINE to 1).verdict)
        assertEquals(Verdict.FAIL, gate(RowStatus.OK to 998, RowStatus.ENGINE to 2).verdict)
        // SKIPPED <= 0.1 %
        assertEquals(Verdict.PASS, gate(RowStatus.OK to 999, RowStatus.SKIPPED to 1).verdict)
        assertEquals(Verdict.FAIL, gate(RowStatus.OK to 998, RowStatus.SKIPPED to 2).verdict)
        // nothing gateable
        assertEquals(Verdict.FAIL, gate(RowStatus.SKIPPED to 3).verdict)
        assertEquals(Verdict.FAIL, EraGate(EraKind.SAME_CODE).verdict)
    }

    @Test
    fun agreementIsShownOverAllRowsButTheVerdictLeavesRacesOut() {
        val g = gate(RowStatus.OK to 994, RowStatus.RACE_GS to 6)
        assertEquals(99.4, g.columns.getValue(Column.UNITS).percent, 1e-9)
        assertEquals(100.0, g.verdictColumns.getValue(Column.UNITS).percent, 1e-9)
        assertTrue(g.format().contains("leaves the 6 RACE rows out"), g.format())
    }

    @Test
    fun crossVersionRowsAreGatedOnThePreStepOnly() {
        val g = EraGate(EraKind.CROSS_VERSION)
        // decision columns differ (4.0 code vs 3.4 decisions), the pre-step agrees
        repeat(100) { g.add(rec(RowStatus.NOT_COMPARABLE, EraKind.CROSS_VERSION, mapOf(Column.UNITS to false, Column.VARIABLE_SENS to true, Column.LOOP_LEVEL to true))) }
        assertEquals(Verdict.PASS, g.verdict)
        assertEquals(setOf(Column.VARIABLE_SENS, Column.LOOP_LEVEL), g.gated().keys)
        assertEquals(100L, g.gatedOk)
        assertTrue(g.headline().contains("pre-step gate: PASS"), g.headline())
        // a printed factor alone is info: the row stays pre-step OK, and the count shows
        repeat(3) { g.add(rec(RowStatus.NOT_COMPARABLE, EraKind.CROSS_VERSION, mapOf(Column.VARIABLE_SENS to true, Column.LOOP_LEVEL to true, Column.PRINTED_FACTORS to false))) }
        assertEquals(Verdict.PASS, g.verdict)
        assertEquals(3L, g.printedFactorsOnly)
        assertTrue(g.format().contains("printed factors (3.4): 3 pre-step OK rows differ only there (info, not gated)"), g.format())
    }

    @Test
    fun theOverallVerdictIsTheWorstEra() {
        val records = List(100) { rec(RowStatus.OK) } + List(100) { rec(RowStatus.ENGINE, EraKind.CROSS_VERSION, mapOf(Column.VARIABLE_SENS to false)) }
        val s = GateSummary.of(records)
        assertEquals(Verdict.PASS, s.eras.getValue(EraKind.SAME_CODE).verdict)
        assertEquals(Verdict.FAIL, s.eras.getValue(EraKind.CROSS_VERSION).verdict)
        assertEquals(Verdict.FAIL, s.verdict)
        assertEquals(Verdict.FAIL, GateSummary().verdict)
    }

    @Test
    fun tempTargetBoundariesAreInclusive() {
        val tt = TtBoundaries(listOf(1_000L, 5_000L), listOf(3_000L))
        assertEquals(1_000L to true, tt.firstIn(1_000L, 1_000L))
        assertEquals(3_000L to false, tt.firstIn(1_001L, 4_000L))
        assertNull(tt.firstIn(3_001L, 4_999L))
        assertNull(TtBoundaries.NONE.firstIn(Long.MIN_VALUE, Long.MAX_VALUE))
        assertEquals(3, tt.size)
    }

    // ---- the classifier on real replays of synthetic loops ----

    private val input: LoopInput by lazy { Fixtures.replayInputs.first { it.phone?.consoleError?.any { l -> l.startsWith("Parabola fit results") } == true } }

    private fun withLines(i: LoopInput, lines: List<String>) = i.copy(phone = i.phone!!.copy(consoleError = lines.toMutableList()))

    @Test
    fun anUnchangedLoopIsOkAndHasNoRaceEvidence() {
        val d = Pipeline(zone).detail(input, WhatIfEngine())
        assertEquals(RowStatus.OK, d.record.status)
        assertNull(RaceClassifier.classify(input, d.replay!!, TtBoundaries.NONE))
    }

    /** The phone's autoISF() result (stored variable_sens) differs from the replay's: what a race can cause. */
    private fun preStepChanged(i: LoopInput) = i.copy(profile = i.profile.copy(variable_sens = i.profile.variable_sens + 5.0))

    @Test
    fun aDifferenceWithoutEvidenceIsEngine() {
        val r = Pipeline(zone).detail(preStepChanged(input), WhatIfEngine()).record
        assertEquals(RowStatus.ENGINE, r.status)
        assertEquals("variable_sens", r.firstDiff)
        assertEquals(RaceClassifier.NO_EVIDENCE, r.evidence)
    }

    @Test
    fun aTempTargetBoundaryAtTheLoopIsRaceTt() {
        val changed = preStepChanged(input)
        val inside = TtBoundaries(listOf(input.timestamp + RaceClassifier.AFTER_LOOP_MS), emptyList())
        val r = Pipeline(zone, tt = inside).detail(changed, WhatIfEngine()).record
        // the last loop of the data: no next loop to confirm it, so it keeps the evidence class, marked
        assertEquals(RowStatus.RACE_TT, r.status)
        assertEquals("temp target start +10 s from the loop; ${RaceClassifier.NOT_CONFIRMED}", r.evidence)
        // just outside the window: no evidence
        val outside = TtBoundaries(emptyList(), listOf(input.glucoseStatus.date - RaceClassifier.BEFORE_GS_MS - 1))
        assertEquals(RowStatus.ENGINE, Pipeline(zone, tt = outside).detail(changed, WhatIfEngine()).record.status)
    }

    /** A race only changes what autoISF() computed; a decision that differs with an equal pre-step is ENGINE, even at a TT boundary. */
    @Test
    fun aDecisionDifferenceWithAnEqualPreStepIsEngineEvenAtATtBoundary() {
        val phone = input.phone!!.copy(units = (input.phone!!.units ?: 0.0) + 0.5)
        val inside = TtBoundaries(listOf(input.timestamp + RaceClassifier.AFTER_LOOP_MS), emptyList())
        val r = Pipeline(zone, tt = inside).detail(input.copy(phone = phone), WhatIfEngine()).record
        assertEquals(RowStatus.ENGINE, r.status)
        assertEquals("units", r.firstDiff)
        assertEquals(RaceClassifier.PRE_STEP_EQUAL, r.evidence)
    }

    // ---- race confirmation: a replay with the next loop's state must reproduce the phone ----

    private val ttLoop: LoopInput by lazy { Fixtures.replayInputs.first { it.tempTarget != null && it.profile.high_temptarget_raises_sensitivity && it.profile.target_bg > 100.0 } }

    /** The loop as the phone stored it when autoISF() read [view] instead of the stored state. */
    private fun raced(i: LoopInput, view: PrestepView): LoopInput {
        val r = WhatIfEngine().run(i, Settings.baseline(i), view)
        return i.copy(phone = r.rt, profile = i.profile.copy(variable_sens = r.variableSens))
    }

    private fun later(i: LoopInput) = i.copy(key = i.key.copy(timestamp = i.timestamp + 300_000L), timestamp = i.timestamp + 300_000L, currentTime = i.currentTime + 300_000L)

    /**
     * The temp target ended between invoke() and autoISF(): the stored loop still has it, the phone's pre-step did not
     * see it, and the next loop (decided on its own stored state) has none, at the profile target.
     */
    private fun ttEnded(): Triple<LoopInput, LoopInput, TtBoundaries> {
        val profileTarget = 100.0
        val stored = ttLoop
        val after = later(stored).copy(tempTarget = null, profile = stored.profile.copy(temptargetSet = false, target_bg = profileTarget, min_bg = profileTarget, max_bg = profileTarget))
        val next = raced(after, PrestepView(after.glucoseStatus, null, profileTarget))
        return Triple(raced(stored, PrestepView(stored.glucoseStatus, null, profileTarget)), next, TtBoundaries(emptyList(), listOf(stored.timestamp - 10_000L)))
    }

    @Test
    fun aRaceIsConfirmedByTheNextLoopsTempTarget() {
        val (row, next, tt) = ttEnded()
        assertTrue(RaceClassifier.preStepDiffers(Compare.row(row, WhatIfEngine().run(row))), "the race must change the pre-step")
        val r = Pipeline(zone, tt = tt).detail(row, WhatIfEngine(), Neighbours(next, null)).record
        assertEquals(RowStatus.RACE_TT, r.status)
        assertEquals("temp target ended: replay with that state reproduces the phone (evidence: temp target end -10 s from the loop)", r.evidence)
        // the same through run(): the next loop comes from the source, with one thread and with four
        for (threads in listOf(1, 4)) {
            val records = Pipeline(zone, threads = threads, tt = tt).run(ListSource(listOf(SourceItem.Loop(row), SourceItem.Loop(next))), TimeRange()).records
            assertEquals(listOf(RowStatus.RACE_TT, RowStatus.OK), records.map { it.status }, "threads $threads")
        }
        // --to before the next loop: the lookahead still reads it
        val to = Pipeline(zone, tt = tt).run(ListSource(listOf(SourceItem.Loop(row), SourceItem.Loop(next))), TimeRange(to = row.timestamp)).records
        assertEquals(listOf(RowStatus.RACE_TT), to.map { it.status })
        assertTrue(to.single().evidence!!.startsWith("temp target ended"), to.single().evidence)
    }

    @Test
    fun aRaceIsConfirmedByTheNextLoopsGlucoseStatus() {
        val other = Fixtures.replayInputs.first { it !== input && it.tempTarget == null && it.glucoseStatus.bgAcceleration != input.glucoseStatus.bgAcceleration }
        val gs = other.glucoseStatus.copy(date = input.glucoseStatus.date + 60_000L)
        val row = raced(input, PrestepView(gs, null, input.profile.target_bg))
        val next = later(input).copy(glucoseStatus = gs)
        val r = Pipeline(zone).detail(row, WhatIfEngine(), Neighbours(next, null)).record
        assertEquals(RowStatus.RACE_GS, r.status, r.evidence)
        assertTrue(r.evidence!!.startsWith("new glucose reading: replay with that state reproduces the phone (evidence: printed '"), r.evidence)
    }

    /**
     * An automation chains temp targets: the stored one ends at the loop and the next one is written a second later, so
     * autoISF() saw none, though the loops before and after both have one. The profile target comes from the last
     * earlier loop without a temp target.
     */
    @Test
    fun aTempTargetGapIsConfirmedWithTheLastProfileTarget() {
        val (row, after, tt) = ttEnded()
        val next = later(ttLoop)
        val before = after.copy(key = after.key.copy(timestamp = row.timestamp - 3_600_000L), timestamp = row.timestamp - 3_600_000L, currentTime = row.currentTime - 3_600_000L)
        val r = Pipeline(zone, tt = tt).detail(row, WhatIfEngine(), Neighbours(next, after.profile.target_bg)).record
        assertEquals(RowStatus.RACE_TT, r.status)
        assertTrue(r.evidence!!.startsWith("temp target ended: replay"), r.evidence)
        // through run(): the earlier loop is read before --from as context only
        val items = listOf(before, row, next).map { SourceItem.Loop(it) }
        val records = Pipeline(zone, tt = tt).run(ListSource(items), TimeRange(from = row.timestamp)).records
        assertEquals(listOf(RowStatus.RACE_TT, RowStatus.OK), records.map { it.status })
    }

    /** Evidence alone is not enough: when no other state reproduces the phone, the row is ENGINE. */
    @Test
    fun raceEvidenceThatNoOtherStateReproducesIsEngine() {
        val (row, next, tt) = ttEnded()
        val wrong = row.copy(profile = row.profile.copy(variable_sens = row.profile.variable_sens + 5.0))
        val r = Pipeline(zone, tt = tt).detail(wrong, WhatIfEngine(), Neighbours(next, null)).record
        assertEquals(RowStatus.ENGINE, r.status)
        assertEquals("temp target end -10 s from the loop, but ${RaceClassifier.NOT_REPRODUCED}", r.evidence)
        // a loop without a temp target or printed target, whose next loop is in the same state, has no alternative at all
        assertTrue(RaceClassifier.alternatives(input, WhatIfEngine().run(input), Neighbours(later(input), null)).isEmpty())
        val changed = preStepChanged(input)
        val inside = TtBoundaries(listOf(input.timestamp), emptyList())
        assertEquals(RowStatus.ENGINE, Pipeline(zone, tt = inside).detail(changed, WhatIfEngine(), Neighbours(later(input), null)).record.status)
    }

    @Test
    fun alternativesAreTheOtherTempTargetStatesTheNextGlucoseStatusAndBoth() {
        val (row, next, _) = ttEnded()
        val base = WhatIfEngine().run(row)
        val gs = next.glucoseStatus.copy(date = next.glucoseStatus.date + 300_000L)
        val alts = RaceClassifier.alternatives(row, base, Neighbours(next.copy(glucoseStatus = gs), 100.0))
        assertEquals(listOf("temp target ended", "new glucose reading", "temp target ended and new glucose reading"), alts.map { it.text })
        assertEquals(listOf(RowStatus.RACE_TT, RowStatus.RACE_GS, RowStatus.RACE_TT), alts.map { it.status })
        // ended: autoISF() reads no temp target and the next loop's profile target
        assertEquals(null, alts[0].view.tempTargetMgdl)
        assertEquals(100.0, alts[0].view.profileTargetMgdl, 0.0)
        // the glucose status alone keeps the stored temp target
        assertEquals(row.profile.target_bg, alts[1].view.tempTargetMgdl!!, 0.0)
        // started: the other way round
        val started = RaceClassifier.alternatives(next, WhatIfEngine().run(next), Neighbours(later(row), null)).single()
        assertEquals("temp target started", started.text)
        assertEquals(row.profile.target_bg, started.view.tempTargetMgdl!!, 0.0)
    }

    @Test
    fun allBoundariesInTheWindowAreNamed() {
        val tt = TtBoundaries(listOf(2_000L), listOf(2_000L, 1_000L))
        assertEquals(listOf(1_000L to false, 2_000L to true, 2_000L to false), tt.allIn(0L, 5_000L))
        assertEquals(listOf(2_000L to true, 2_000L to false), tt.allIn(2_000L, 2_000L))
        assertTrue(tt.allIn(2_001L, 9_000L).isEmpty())
    }

    @Test
    fun aPrintedTargetOtherThanTheStoredOneIsRaceTt() {
        val replay = WhatIfEngine().run(input)
        val t = input.profile.target_bg + 20
        val lines = input.phone!!.consoleError!! + "dura_ISF by-passed; avg. glucose 90 below target ${t.toInt()}"
        val e = RaceClassifier.classify(withLines(input, lines), replay, TtBoundaries.NONE)!!
        assertEquals(RowStatus.RACE_TT, e.status)
        assertTrue(e.text.contains("printed target ${t.toInt()}"), e.text)
    }

    @Test
    fun aDifferentPrintedGlucoseStatusIsRaceGs() {
        val replay = WhatIfEngine().run(input)
        val lines = input.phone!!.consoleError!!.map { if (it.startsWith("Parabola fit results")) it.replace("correlation:", "correlation:0.5") else it }
        val e = RaceClassifier.classify(withLines(input, lines), replay, TtBoundaries.NONE)!!
        assertEquals(RowStatus.RACE_GS, e.status)
        assertTrue(e.text.startsWith("printed 'Parabola fit results"), e.text)
    }

    /**
     * On a 3.4 row only a printed acce_ISF difference is race evidence (the only factor tied to the glucose status
     * alone); a bg/pp/dura factor can differ between 3.4 and 4.0 code on the same inputs, so it stays ENGINE (review 2, item 9).
     */
    @Test
    fun onA34RowOnlyAPrintedAcceIsfDifferenceIsRaceGs() {
        val l = Fixtures.replayInputs.first { i ->
            i.phone?.consoleError?.let { c -> c.any { it.startsWith(ACCE) } && c.any { it.startsWith(BG) } } == true
        }
        val cross = l.copy(build = BuildEra(EraKind.CROSS_VERSION, "3.4", null, null))
        val replay = WhatIfEngine().run(cross)
        fun changed(prefix: String) = withLines(cross, cross.phone!!.consoleError!!.map { if (it.startsWith(prefix)) "${prefix}9.99" else it })
        assertNull(RaceClassifier.classify(cross, replay, TtBoundaries.NONE))
        assertNull(RaceClassifier.classify(changed(BG), replay, TtBoundaries.NONE))
        val e = RaceClassifier.classify(changed(ACCE), replay, TtBoundaries.NONE)!!
        assertEquals(RowStatus.RACE_GS, e.status)
        assertTrue(e.text.startsWith("printed acce_ISF 9.99"), e.text)
        // on a 4.0 row the factors are compared in RT.autoIsf, not here: the same printed bg_ISF change is no evidence either
        assertNull(RaceClassifier.classify(withLines(l, changed(BG).phone!!.consoleError!!), WhatIfEngine().run(l), TtBoundaries.NONE))
    }

    private companion object {

        const val ACCE = "acce_ISF adaptation is "
        const val BG = "bg_ISF adaptation is "
    }
}
