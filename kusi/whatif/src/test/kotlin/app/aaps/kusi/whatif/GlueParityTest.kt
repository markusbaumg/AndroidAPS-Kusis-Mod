package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.engine.InvokeGlue
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.engine.oracle.InvokeOracle
import app.aaps.kusi.whatif.engine.oracle.OracleParity
import app.aaps.kusi.whatif.golden.SyntheticLoops
import app.aaps.kusi.whatif.input.ActivityCategory
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Route A (copied invoke() glue) against route B (the real invoke()) on synthetic loops that reach every glue
 * branch (DESIGN 4.4), each one visible in the result (iob_threshold_percent 70, profile_percentage 80). Any
 * upstream change to OpenAPSAutoISFPlugin.invoke() lines 379-406 that the copy in InvokeGlue does not follow makes
 * this fail.
 */
class GlueParityTest {

    @Test
    fun routeAEqualsTheRealInvokeOnEveryField() {
        val parity = OracleParity(InvokeOracle(), WhatIfEngine())
        val outcomes = Fixtures.loops.map { parity.check(it) }
        val differ = outcomes.withIndex().filter { !it.value.identical }.map { "loop ${it.index}: first difference ${it.value.firstDiff}" }
        assertTrue(differ.isEmpty(), differ.joinToString("\n"))

        // the branches were really reached
        val inputs = outcomes.map { it.replayInput }
        val replays = outcomes.map { it.replay }
        val categories = inputs.map { it.activity.category }.toSet()
        for (c in listOf(ActivityCategory.ACTIVITY, ActivityCategory.PARTIAL_ACTIVITY, ActivityCategory.INACTIVITY, ActivityCategory.PARTIAL_INACTIVITY))
            assertTrue(c in categories, "no loop with $c: $categories")
        assertTrue(inputs.any { it.tempTarget != null && it.profile.target_bg > 100 } && replays.any { it.glueSensitivityRatio < 1.0 && it.settings.profile.temptargetSet }, "exercise mode not reached")
        assertTrue(replays.any { it.glueSensitivityRatio > 1.0 && it.settings.profile.temptargetSet }, "resistance mode not reached")
        assertTrue(inputs.any { it.autosens.ratio > 1.0 } && inputs.any { it.autosens.ratio < 1.0 }, "autosens above and below 1")
        assertTrue(inputs.any { it.profile.iob_threshold_percent == 70 } && inputs.any { it.profile.iob_threshold_percent == 100 }, "iob_threshold_percent 70 and 100")
        assertTrue(inputs.any { !it.microBolusAllowed }, "microBolusAllowed false")
        assertTrue(inputs.any { it.flatBGsDetected }, "flat BGs")
        assertTrue(inputs.any { it.profile.out_units == "mmol/L" }, "mmol/L")
        val levels = replays.map { it.loopWantedSmb }.toSet()
        assertTrue(levels.containsAll(listOf("AAPS", "blocked")) && (levels.contains("fullLoop") || levels.contains("enforced")), "loop levels $levels")
        assertTrue(replays.any { it.iobThEffective != replays.first().iobThEffective }, "iobTH varies")
    }

    /**
     * The glue's sensitivityRatio reaches RT only through iobTHvirtual (iob_threshold_percent below 100), so parity on RT
     * alone proves the copied branches only when the ratio really shows there. For every branch: route A equals the real
     * invoke(), and the real invoke()'s iobThEffective differs from what a ratio of 1 would give.
     */
    @Test
    fun everyGlueBranchShowsInIobThEffective() {
        val parity = OracleParity(InvokeOracle(), WhatIfEngine())
        for (scenario in SyntheticLoops.GLUE_BRANCHES) {
            val outcomes = (0 until 4).map { j -> parity.check(SyntheticLoops.loop(scenario, SyntheticLoops.START + j * SyntheticLoops.STEP_MS, Random(100L + j))) }
            outcomes.forEach { assertTrue(it.identical, "$scenario: first difference ${it.firstDiff}") }
            val shown = outcomes.count { o ->
                val p = o.replayInput.profile
                assertTrue(p.iob_threshold_percent != 100, "$scenario runs at iob_threshold_percent 100")
                val ratio1 = iobThEffective(p.iob_threshold_percent, p.max_iob, p.profile_percentage / 100.0 * 1.0)
                abs(o.oracle.autoIsf!!.iobThEffective!! - ratio1) > 1e-9
            }
            assertTrue(shown > 0, "$scenario: the glue ratio never reached iobThEffective")
        }
    }

    /** profile_percentage comes from the real ProfileSealed.EPS (originalPercentage) and enters iobTH_reduction_ratio. */
    @Test
    fun profilePercentageReachesTheGlue() {
        val parity = OracleParity(InvokeOracle(), WhatIfEngine())
        val o = parity.check(SyntheticLoops.loop(SyntheticLoops.Scenario.IOB_TH_70, SyntheticLoops.START, Random(7L)))
        assertTrue(o.identical, "first difference ${o.firstDiff}")
        val p = o.replayInput.profile
        assertEquals(80, p.profile_percentage, "invoke() did not take profile_percentage from the EPS")
        assertEquals(iobThEffective(p.iob_threshold_percent, p.max_iob, 0.8), o.oracle.autoIsf!!.iobThEffective!!, 1e-12)
        assertTrue(abs(o.oracle.autoIsf!!.iobThEffective!! - iobThEffective(p.iob_threshold_percent, p.max_iob, 1.0)) > 1e-6)
    }

    /** iobTHvirtual / iobTHtolerance * 100, as invoke() computes it for loop_smb. */
    private fun iobThEffective(percent: Int, maxIob: Double, reductionRatio: Double): Double =
        percent * InvokeGlue.IOB_TH_TOLERANCE / 10000.0 * maxIob * reductionRatio / InvokeGlue.IOB_TH_TOLERANCE * 100.0

    @Test
    fun theOracleIsDeterministic() {
        val a = InvokeOracle().invoke(Fixtures.loops[5]).rt
        val b = InvokeOracle().invoke(Fixtures.loops[5]).rt
        val sb = StringBuilder() // StringBuilder compares by identity
        assertEquals(a.copy(reason = sb), b.copy(reason = sb))
        assertEquals(a.reason.toString(), b.reason.toString())
    }
}
