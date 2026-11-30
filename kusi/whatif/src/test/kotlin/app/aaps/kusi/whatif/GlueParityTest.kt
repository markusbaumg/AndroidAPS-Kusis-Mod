package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.engine.oracle.InvokeOracle
import app.aaps.kusi.whatif.engine.oracle.OracleParity
import app.aaps.kusi.whatif.input.ActivityCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Route A (copied invoke() glue) against route B (the real invoke()) on synthetic loops that reach every glue
 * branch (DESIGN 4.4). Any upstream change to OpenAPSAutoISFPlugin.invoke() lines 379-406 that the copy in
 * InvokeGlue does not follow makes this fail.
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

    @Test
    fun theOracleIsDeterministic() {
        val a = InvokeOracle().invoke(Fixtures.loops[5]).rt
        val b = InvokeOracle().invoke(Fixtures.loops[5]).rt
        val sb = StringBuilder() // StringBuilder compares by identity
        assertEquals(a.copy(reason = sb), b.copy(reason = sb))
        assertEquals(a.reason.toString(), b.reason.toString())
    }
}
