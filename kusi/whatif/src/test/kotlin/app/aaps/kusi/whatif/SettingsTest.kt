package app.aaps.kusi.whatif

import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.kusi.whatif.engine.ActivityRecalc
import app.aaps.kusi.whatif.engine.ConstraintClamp
import app.aaps.kusi.whatif.engine.KnobChange
import app.aaps.kusi.whatif.engine.Op
import app.aaps.kusi.whatif.engine.PatientType
import app.aaps.kusi.whatif.engine.PhoneSettings
import app.aaps.kusi.whatif.engine.Settings
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.golden.SyntheticLoops
import app.aaps.kusi.whatif.input.ActivityCategory
import app.aaps.kusi.whatif.input.EchoParser
import app.aaps.kusi.whatif.variants.Knobs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Settings, clamps and activity recalculation (DESIGN 4.3). */
class SettingsTest {

    private val input get() = Fixtures.replayInputs.first { it.tempTarget == null }

    @Test
    fun anUnchangedVariantIsTheBaseline() {
        val e = WhatIfEngine()
        val base = e.run(input)
        val same = e.run(input, Settings.build(input, emptyList(), null))
        assertEquals(base.rt.units, same.rt.units)
        assertEquals(base.variableSens, same.variableSens)
        assertEquals(input.profile.variable_sens, base.variableSens)
    }

    @Test
    fun setScaleAndTheAapsRange() {
        val s = Settings.build(input, listOf(KnobChange(Knobs.autoIsfMax, Op.SCALE, 0.8)), null)
        assertEquals(input.profile.autoISF_max * 0.8, s.profile.autoISF_max, 1e-12)
        val clamped = Settings.build(input, listOf(KnobChange(Knobs.autoIsfMax, Op.SET, 99.0)), null)
        assertEquals(Knobs.autoIsfMax.max, clamped.profile.autoISF_max)
        assertTrue(clamped.clamps.single().contains("AAPS range"))
        val i = Settings.build(input, listOf(KnobChange(Knobs.iobThresholdPercent, Op.SCALE, 0.777)), null)
        assertEquals(Math.round(input.profile.iob_threshold_percent * 0.777).toInt(), i.profile.iob_threshold_percent)
        assertFailsWith<IllegalArgumentException> { KnobChange(Knobs.enableUam, Op.SCALE, 2.0) }
    }

    @Test
    fun aPreStepKnobChangesThePreStep() {
        val e = WhatIfEngine()
        val base = e.run(input)
        val low = e.run(input, Settings.build(input, listOf(KnobChange(Knobs.enableAutoIsf, Op.SET, !input.profile.enable_autoISF)), null))
        assertNotEquals(base.rt.consoleError, low.rt.consoleError)
    }

    @Test
    fun useSmbFalseTurnsOffAllFiveSwitches() {
        val s = Settings.build(input, listOf(KnobChange(Knobs.useSmb, Op.SET, false)), null)
        for (k in Knobs.smbSwitches) assertEquals(false, k.read!!(s.profile), k.name)
        assertEquals(false, s.microBolusAllowed)
        assertEquals(null, Settings.baseline(input).microBolusAllowed)
        assertFailsWith<IllegalArgumentException> { Settings.build(input, listOf(KnobChange(Knobs.useSmb, Op.SET, true)), null) }
    }

    /**
     * use_smb off makes isSMBModeEnabled() false on the phone, so microBolusAllowed is false and loop_smb returns "AAPS".
     * Without that, an even target with enableSMB_EvenOn_OddOff_always still says "enforced" and SMB stays on.
     */
    @Test
    fun useSmbFalseStopsSmbAlsoWithAnEvenTargetAndEvenOnOddOff() {
        val e = WhatIfEngine()
        // EVEN_TARGET with target 100 (the second round of scenarios): even target, enableSMB_EvenOn_OddOff_always
        val at = SyntheticLoops.START + SyntheticLoops.STEP_MS * SyntheticLoops.Scenario.entries.size
        val loop = (0L until 400L).asSequence().map { SyntheticLoops.loop(SyntheticLoops.Scenario.EVEN_TARGET, at, Random(it)) }
            .first { l -> e.run(l).let { it.loopWantedSmb == "enforced" && (it.rt.units ?: 0.0) > 0.0 } }
        assertTrue(loop.profile.enableSMB_EvenOn_OddOff_always && loop.profile.target_bg == 100.0 && loop.microBolusAllowed)
        val off = e.run(loop, Settings.build(loop, listOf(KnobChange(Knobs.useSmb, Op.SET, false)), null))
        assertEquals("AAPS", off.loopWantedSmb)
        assertEquals(null, off.rt.units)
    }

    @Test
    fun autosensMaxIsApproximateOnlyWithAutosensOn() {
        val change = listOf(KnobChange(Knobs.autosensMax, Op.SET, 1.5))
        val off = input.copy(autosens = input.autosens.copy(ratio = 1.0, sensResult = Settings.AUTOSENS_DISABLED))
        assertFalse(Settings.build(off, change, null).approx)
        val on = input.copy(autosens = input.autosens.copy(ratio = 1.1, sensResult = "synthetic"))
        assertTrue(Settings.build(on, change, null).approx)
        assertFalse(Settings.build(on, listOf(KnobChange(Knobs.autoIsfMax, Op.SET, 1.5)), null).approx)
    }

    @Test
    fun maxIobAndMaxBasalNeedThePhoneBlockAndAreClamped() {
        assertFailsWith<IllegalStateException> { Settings.build(input, listOf(KnobChange(Knobs.maxIob, Op.SET, 8.0)), null) }
        val adult = PhoneSettings(PatientType.ADULT, maxBasalSetting = 3.0, maxIobSetting = input.profile.max_iob)
        val s = Settings.build(input, listOf(KnobChange(Knobs.maxIob, Op.SET, 30.0)), adult)
        assertEquals(minOf(Knobs.maxIob.max!!, HardLimits.MAX_IOB_SMB.getValue(HardLimits.AgeType.ADULT)), s.profile.max_iob)
        val b = Settings.build(input, listOf(KnobChange(Knobs.currentBasalMultiplier, Op.SET, 2.0)), adult)
        assertEquals(ConstraintClamp.maxBasal(3.0, PatientType.ADULT, input.profile.max_daily_basal, input.profile.current_basal, input.profile.max_daily_safety_multiplier, 2.0), b.profile.max_basal)
    }

    @Test
    fun constraintChainAsAaps() {
        // setting 5, max daily basal 1.2, current 1.0: min(hard limit, 5, floor(4 * 1.0 * 100) / 100, floor(1.2 * 3 * 100) / 100);
        // 1.2 * 3 * 100 is 359.99999999999994 in doubles, so AAPS (and the clamp) give 3.59, not 3.6
        assertEquals(3.59, ConstraintClamp.maxBasal(5.0, PatientType.ADULT, 1.2, 1.0, 3.0, 4.0), 1e-12)
        // a setting below max daily basal is raised to it
        assertEquals(1.2, ConstraintClamp.maxBasal(0.5, PatientType.ADULT, 1.2, 1.0, 3.0, 4.0), 1e-12)
        assertEquals(HardLimits.MAX_IOB_SMB.getValue(HardLimits.AgeType.CHILD), ConstraintClamp.maxIob(99.0, PatientType.CHILD))
        assertTrue(ConstraintClamp.sameMaxBasal(3.55, 3.6))
        assertTrue(!ConstraintClamp.sameMaxBasal(3.6, 3.55))
    }

    @Test
    fun targetKnobsOnlyOutsideTempTargets() {
        val noTt = Settings.build(input, listOf(KnobChange(Knobs.targetLow, Op.SET, 110.0), KnobChange(Knobs.targetHigh, Op.SET, 120.0)), null)
        assertEquals(110.0, noTt.profile.min_bg)
        assertEquals(115.0, noTt.profile.target_bg)
        val tt = Fixtures.replayInputs.first { it.tempTarget != null }
        val s = Settings.build(tt, listOf(KnobChange(Knobs.targetLow, Op.SET, 110.0)), null)
        assertEquals(tt.profile.min_bg, s.profile.min_bg)
        assertTrue(s.notApplied.isNotEmpty())
    }

    @Test
    fun activityRatioIsRecomputedFromTheCategory() {
        val withActivity = Fixtures.replayInputs.map { it.activity }.filter { it.category != ActivityCategory.NEUTRAL_OR_DISABLED }
        assertTrue(withActivity.isNotEmpty())
        for (a in withActivity) {
            // the default scale factors (1.0) give back exactly what the phone printed
            assertEquals(a, ActivityRecalc.apply(a, 1.0, 1.0))
            val half = ActivityRecalc.apply(a, 0.5, 0.5)
            assertEquals(a.category, EchoParser.activity(listOf(half.line)).category)
            assertEquals(half.state.ratio, EchoParser.activity(listOf(half.line)).state.ratio)
        }
        val act = withActivity.first { it.category == ActivityCategory.ACTIVITY }
        assertEquals(1 - 0.3 * 0.5, ActivityRecalc.apply(act, 0.5, null).state.ratio)
    }
}
