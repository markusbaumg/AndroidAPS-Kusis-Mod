package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.control.Compare
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.input.ActivityCategory
import app.aaps.kusi.whatif.input.EchoParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * One test per 4.0 string EchoParser reads (DESIGN 3.2). The literal strings are copied from
 * OpenAPSAutoISFPlugin / DetermineBasalAutoISF; [parsersReadWhatTheRealCodePrints] checks them against what the
 * real code prints, so a changed text upstream fails here.
 */
class EchoParserTest {

    @Test
    fun activityLines() {
        val a = EchoParser.activity(listOf("Activity monitor detected activity (watch steps), sensitivity ratio: 0.7"))
        assertEquals(ActivityCategory.ACTIVITY, a.category)
        assertEquals("watch", a.source)
        assertEquals(0.7, a.state.ratio)
        assertTrue(a.state.activityDetected)
        assertEquals(ActivityCategory.PARTIAL_ACTIVITY, EchoParser.activity(listOf("Activity monitor detected partial activity (phone steps), sensitivity ratio: 0.85")).category)
        val i = EchoParser.activity(listOf("Activity monitor detected inactivity (watch steps), sensitivity ratio: 1.2"))
        assertEquals(ActivityCategory.INACTIVITY, i.category)
        assertTrue(i.state.inactivityDetected)
        assertEquals(ActivityCategory.PARTIAL_INACTIVITY, EchoParser.activity(listOf("Activity monitor detected partial inactivity (watch steps), sensitivity ratio: 1.1")).category)
        val n = EchoParser.activity(listOf("Activity monitor detected neutral state"))
        assertEquals(ActivityCategory.NEUTRAL_OR_DISABLED, n.category)
        assertEquals(1.0, n.state.ratio)
        assertEquals("Activity monitor detected neutral state", n.line)
        assertEquals(ActivityCategory.NEUTRAL_OR_DISABLED, EchoParser.activity(emptyList()).category)
    }

    @Test
    fun microBolusAndFlat() {
        assertFalse(EchoParser.microBolusAllowed(listOf("x", "SMB disabled (!microBolusAllowed)")))
        assertTrue(EchoParser.microBolusAllowed(listOf("SMB disabled (!microBolusAllowed) later")))
    }

    @Test
    fun loopLevels() {
        assertEquals("fullLoop", EchoParser.loopLevel(listOf("Loop allows maximum power")))
        assertEquals("enforced", EchoParser.loopLevel(listOf("Loop allows medium power")))
        assertEquals("iobTH", EchoParser.loopLevel(listOf("Loop power level temporarily capped")))
        assertEquals("blocked", EchoParser.loopLevel(listOf("Loop allows minimal power")))
        assertEquals("blocked", EchoParser.loopLevel(listOf("SMB disabled because of max_iob=0")))
        assertEquals("AAPS", EchoParser.loopLevel(listOf("Loop allows AAPS power level")))
        assertNull(EchoParser.loopLevel(listOf("something else")))
        assertEquals("AAPS", EchoParser.expectedLoopLevel(emptyList(), microBolusAllowed = false))
        assertNull(EchoParser.expectedLoopLevel(emptyList(), microBolusAllowed = true))
    }

    @Test
    fun smbRatioLines() {
        assertEquals(0.75, EchoParser.smbRatio2(listOf("SMB delivery ratio set to 0.75 as max of fixed and interpolated values")))
        assertEquals(0.5, EchoParser.smbRatio2(listOf("SMB delivery ratio set to fixed value 0.5")))
        assertEquals(0.6, EchoParser.smbRatio2(listOf("SMB delivery ratio limited by minimum value 0.6")))
        assertEquals(0.9, EchoParser.smbRatio2(listOf("SMB delivery ratio limited by maximum value 0.9")))
        assertEquals(0.66, EchoParser.smbRatio2(listOf("SMB delivery ratio set to interpolated value 0.66")))
    }

    @Test
    fun parabolaAndFactorLines() {
        val f = assertNotNull(EchoParser.parabolaFit(listOf("Parabola fit results were acceleration:-0.12, correlation:0.97, duration:25.0m")))
        assertEquals(-0.12, f.acceleration)
        assertEquals(0.97, f.correlation)
        assertEquals(25.0, f.durationMinutes)
        val e = assertNotNull(EchoParser.parabolaEcho(listOf("Parabola uses UKF-smoothed values, shortest parabola 10m")))
        assertTrue(e.smoothed)
        assertEquals(10, e.shortestMinutes)
        assertFalse(EchoParser.parabolaEcho(listOf(EchoParser.PARABOLA_RAW_FALLBACK))!!.smoothed)
        val p = EchoParser.printedFactors(
            listOf("acce_ISF adaptation is 1.05", "bg_ISF adaptation is 0.9", "pp_ISF adaptation is 1.0", "dura_ISF adaptation is 1.2 because ISF 60.0 did not do it for 30.0m", "final ISF factor is 1.1 ")
        )
        assertEquals(listOf(1.05, 0.9, 1.0, 1.2, 1.1), listOf(p.acce, p.bg, p.pp, p.dura, p.final))
    }

    /** The parsers on what the real code printed for the synthetic loops: what they read equals what the code returned. */
    @Test
    fun parsersReadWhatTheRealCodePrints() {
        val engine = WhatIfEngine()
        var levels = 0
        var ratios = 0
        var fits = 0
        for (input in Fixtures.replayInputs) {
            val r = engine.run(input)
            val lines = r.rt.consoleError ?: emptyList()
            EchoParser.expectedLoopLevel(lines, input.microBolusAllowed)?.let { assertEquals(r.loopWantedSmb, it); levels++ }
            EchoParser.smbRatio2(lines)?.let { assertEquals(Compare.r2(r.smbRatio), it); ratios++ }
            EchoParser.parabolaFit(lines)?.let { fits++ }
            assertEquals(input.activity.line, lines.first())
            assertEquals(!input.microBolusAllowed, lines.contains(EchoParser.NO_MICRO_BOLUS))
        }
        assertTrue(levels > 0 && ratios > 0 && fits > 0, "levels $levels, ratios $ratios, fits $fits")
    }
}
