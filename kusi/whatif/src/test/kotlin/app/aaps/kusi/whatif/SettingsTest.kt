package app.aaps.kusi.whatif

import app.aaps.core.data.pump.defs.PumpDescription
import app.aaps.core.data.pump.defs.PumpType
import app.aaps.core.interfaces.pump.defs.fillFor
import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.kusi.whatif.engine.ActivityRecalc
import app.aaps.kusi.whatif.engine.Approx
import app.aaps.kusi.whatif.engine.ConstraintClamp
import app.aaps.kusi.whatif.engine.KnobChange
import app.aaps.kusi.whatif.engine.LoopRefused
import app.aaps.kusi.whatif.engine.Op
import app.aaps.kusi.whatif.engine.PatientType
import app.aaps.kusi.whatif.engine.PhoneSettings
import app.aaps.kusi.whatif.engine.Settings
import app.aaps.kusi.whatif.engine.StepRounding
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.engine.oracle.InvokeOracle
import app.aaps.kusi.whatif.engine.oracle.OracleParity
import app.aaps.kusi.whatif.golden.SyntheticLoops
import app.aaps.kusi.whatif.input.ActivityCategory
import app.aaps.kusi.whatif.input.BuildEra
import app.aaps.kusi.whatif.input.EchoParser
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.kusi.whatif.input.TempTargetAtRun
import app.aaps.kusi.whatif.variants.Knobs
import app.aaps.kusi.whatif.variants.VariantCompiler
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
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
        assertEquals(listOf(Approx.AUTOSENS_MAX), Settings.build(on, change, null).approxReasons)
        assertFalse(Settings.build(on, listOf(KnobChange(Knobs.autoIsfMax, Op.SET, 1.5)), null).approx)
        // the phone's own value changes nothing, so nothing is approximate
        assertFalse(Settings.build(on, listOf(KnobChange(Knobs.autosensMax, Op.SET, on.profile.autosens_max)), null).approx)
    }

    /** APPROX is per loop (review F10): a class D knob only where it changes something a stored input was computed with. */
    @Test
    fun classDIsApproximateOnlyWhereItMeetsAStoredInput() {
        assertEquals(listOf(Approx.ISF), Settings.build(input, listOf(KnobChange(Knobs.isf, Op.SCALE, 1.1)), null).approxReasons)
        assertFalse(Settings.build(input, listOf(KnobChange(Knobs.isf, Op.SCALE, 1.0)), null).approx)
        val highTt = { i: LoopInput -> !i.profile.high_temptarget_raises_sensitivity }
        // outside a temp target neither switch nor half-basal target touches an input the phone computed
        assertFalse(Settings.build(input, listOf(KnobChange(Knobs.highTtRaisesSens, Op.SET, highTt(input))), null).approx)
        assertFalse(Settings.build(input, listOf(KnobChange(Knobs.halfBasalExerciseTarget, Op.SET, 130.0)), null).approx)
        // in a high temp target both do (the stored IOB array used the phone's values)
        val exercise = Fixtures.replayInputs.first { it.tempTarget != null && it.profile.target_bg > 100 }
        assertEquals(listOf(Approx.HIGH_TT_RAISES), Settings.build(exercise, listOf(KnobChange(Knobs.highTtRaisesSens, Op.SET, highTt(exercise))), null).approxReasons)
        assertEquals(listOf(Approx.HALF_BASAL), Settings.build(exercise, listOf(KnobChange(Knobs.halfBasalExerciseTarget, Op.SET, 130.0)), null).approxReasons)
    }

    /** An isf the phone's hard limit refuses is no result, not a clamped one: invoke() would not run the loop (review F10). */
    @Test
    fun anIsfBeyondTheHardLimitIsRefused() {
        val e = assertFailsWith<LoopRefused> { Settings.build(input, listOf(KnobChange(Knobs.isf, Op.SCALE, 100.0)), null) }
        assertTrue(e.message!!.contains("the phone does not run the loop"), e.message)
        assertFailsWith<LoopRefused> { Settings.build(input, listOf(KnobChange(Knobs.isf, Op.SCALE, 0.01)), null) }
        assertTrue(Settings.build(input, listOf(KnobChange(Knobs.isf, Op.SCALE, 2.0)), null).clamps.isEmpty())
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

    /**
     * SafetyPlugin rounds max_basal to the pump's temp basal step after the hard limit (review F6): the 4.0 build floors,
     * 3.4 rounded to the nearest step. The Omnipod DASH values the README and ConstraintClamp name come from the pump code.
     */
    @Test
    fun maxBasalFollowsThePumpStep() {
        val dash = PumpDescription().fillFor(PumpType.OMNIPOD_DASH)
        assertEquals(PumpDescription.ABSOLUTE, dash.tempBasalStyle)
        assertEquals(0.05, dash.tempAbsoluteStep)
        // the pump's maximum is above every hard limit, so the clamp leaves it out
        assertTrue(HardLimits.MAX_BASAL.values.all { it <= dash.maxTempAbsolute }, "DASH max ${dash.maxTempAbsolute}")

        val step = dash.tempAbsoluteStep
        assertEquals(3.55, ConstraintClamp.maxBasal(5.0, PatientType.ADULT, 1.2, 1.0, 3.0, 4.0, step, StepRounding.FLOOR), 1e-12)
        assertEquals(3.6, ConstraintClamp.maxBasal(5.0, PatientType.ADULT, 1.2, 1.0, 3.0, 4.0, step, StepRounding.NEAREST), 1e-12)
        assertTrue(ConstraintClamp.sameMaxBasal(3.55, 3.55, stepKnown = true))
        assertFalse(ConstraintClamp.sameMaxBasal(3.5, 3.55, stepKnown = true))
        // without the step: one step below (4.0), or half a step either side (3.4)
        assertTrue(ConstraintClamp.sameMaxBasal(3.6, 3.59, rounding = StepRounding.NEAREST))
        assertFalse(ConstraintClamp.sameMaxBasal(3.6, 3.59))

        // a max_basal what-if is exact with the step and APPROX without it
        val phone = PhoneSettings(PatientType.ADULT, maxBasalSetting = 5.0, tempBasalStep = step)
        val s = Settings.build(input, listOf(KnobChange(Knobs.currentBasalMultiplier, Op.SET, 2.5)), phone)
        val p = input.profile
        assertEquals(ConstraintClamp.maxBasal(5.0, PatientType.ADULT, p.max_daily_basal, p.current_basal, p.max_daily_safety_multiplier, 2.5, step), s.profile.max_basal)
        assertFalse(s.approx)
        val noStep = Settings.build(input, listOf(KnobChange(Knobs.currentBasalMultiplier, Op.SET, 2.5)), phone.copy(tempBasalStep = null))
        assertEquals(listOf(Approx.MAX_BASAL_STEP), noStep.approxReasons)
    }

    /** E12 recomputes max_basal with the rounding of the row's build: 4.0 floors to the step, 3.4 rounded to the nearest. */
    @Test
    fun e12RoundsMaxBasalAsTheRowsBuild() {
        val phone = PhoneSettings(PatientType.ADULT, maxBasalSetting = 5.0, tempBasalStep = 0.05)
        val p = input.profile.copy(max_daily_basal = 1.2, current_basal = 1.0, max_daily_safety_multiplier = 3.0, current_basal_safety_multiplier = 4.0)
        val v40 = input.copy(profile = p.copy(max_basal = 3.55))
        val v34 = input.copy(profile = p.copy(max_basal = 3.6), build = BuildEra(EraKind.CROSS_VERSION, "3.4", null, null))
        assertTrue(VariantCompiler.phoneMismatches(phone, v40).isEmpty())
        assertTrue(VariantCompiler.phoneMismatches(phone, v34).isEmpty())
        assertEquals("max_basal_setting", VariantCompiler.phoneMismatches(phone, v40.copy(profile = p.copy(max_basal = 3.6))).single().field)
        assertEquals("max_basal_setting", VariantCompiler.phoneMismatches(phone, v34.copy(profile = p.copy(max_basal = 3.55))).single().field)
    }

    /** The loops store max_iob and max_basal after the constraint chain, so scale multiplies the phone's setting (review F7). */
    @Test
    fun scaleOnMaxIobAndMaxBasalMultipliesThePhoneSetting() {
        val phone = PhoneSettings(PatientType.ADULT, maxBasalSetting = 4.0, maxIobSetting = 8.0, tempBasalStep = 0.05)
        assertEquals(4.0, Settings.build(input, listOf(KnobChange(Knobs.maxIob, Op.SCALE, 0.5)), phone).profile.max_iob)
        val p = input.profile
        assertEquals(
            ConstraintClamp.maxBasal(2.0, PatientType.ADULT, p.max_daily_basal, p.current_basal, p.max_daily_safety_multiplier, p.current_basal_safety_multiplier, 0.05),
            Settings.build(input, listOf(KnobChange(Knobs.maxBasal, Op.SCALE, 0.5)), phone).profile.max_basal
        )
        assertFailsWith<IllegalStateException> { Settings.build(input, listOf(KnobChange(Knobs.maxIob, Op.SCALE, 0.5)), phone.copy(maxIobSetting = null)) }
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

    /** A target what-if that flips the activity monitor's `bg < target` condition (review F5), both ways. */
    @Test
    fun aTargetChangeCanChangeTheActivityCategory() {
        // BG +- 10 stays inside the target knobs' ranges and the hard limits
        val base = Fixtures.replayInputs.first { it.tempTarget == null && it.profile.out_units == "mg/dl" && it.glucoseStatus.glucose in 100.0..160.0 }
        val bg = base.glucoseStatus.glucose
        fun withActivity(category: ActivityCategory, ratio: Double, line: String, steps60: Int) = base.copy(
            activity = base.activity.copy(category = category, source = "watch", state = app.aaps.plugins.aps.openAPSAutoISF.ActivityState(ratio, ratio < 1, ratio > 1), line = line),
            profile = base.profile.copy(recent_steps_60_minutes = steps60)
        )
        fun target(t: Double, vararg more: KnobChange) = listOf(KnobChange(Knobs.targetLow, Op.SET, t), KnobChange(Knobs.targetHigh, Op.SET, t)) + more

        // stored inactivity (BG at or above the old target): a new target above BG disables it, exactly
        val inactive = withActivity(ActivityCategory.INACTIVITY, 1.2, "Activity monitor detected inactivity (watch steps), sensitivity ratio: 1.2", 10)
        val off = Settings.build(inactive, target(bg + 10), null)
        assertEquals(ActivityRecalc.BG_BELOW_TARGET, off.activity.line)
        assertEquals(1.0, off.activity.state.ratio)
        assertFalse(off.approx)
        assertEquals(inactive.activity, Settings.build(inactive, target(bg - 10), null).activity)

        // stored "bg < target": a new target at or below BG turns inactivity detection on; the ratio needs inactivity_scale_factor
        val below = withActivity(ActivityCategory.NEUTRAL_OR_DISABLED, 1.0, ActivityRecalc.BG_BELOW_TARGET, 10)
        val unknown = Settings.build(below, target(bg - 10), null)
        assertEquals(listOf(Approx.TARGET_INACTIVITY), unknown.approxReasons)
        assertEquals(below.activity, unknown.activity)
        val known = Settings.build(below, target(bg - 10, KnobChange(Knobs.inactivityScaleFactor, Op.SET, 0.5)), null)
        assertFalse(known.approx)
        assertEquals(ActivityCategory.INACTIVITY, known.activity.category)
        assertEquals(1 + 0.2 * 0.5, known.activity.state.ratio)
        val partial = Settings.build(withActivity(ActivityCategory.NEUTRAL_OR_DISABLED, 1.0, ActivityRecalc.BG_BELOW_TARGET, 120), target(bg - 10, KnobChange(Knobs.inactivityScaleFactor, Op.SET, 0.5)), null)
        assertEquals(ActivityCategory.PARTIAL_INACTIVITY, partial.activity.category)
        assertEquals(1 + 0.1 * 0.5, partial.activity.state.ratio)
        assertEquals(below.activity, Settings.build(below, target(bg + 10), null).activity)
    }

    /**
     * The same against the real invoke(): a loop recorded at one target, replayed with the target knobs, decides as the
     * real invoke() run at the new target, where the activity category flips off (inactivity -> bg < target) and on.
     */
    @Test
    fun aTargetWhatIfMatchesTheRealInvokeWhereTheActivityCategoryFlips() {
        val oracle = InvokeOracle()
        val engine = WhatIfEngine()
        val parity = OracleParity(oracle, engine)
        fun at(l: LoopInput, low: Double, high: Double) = l.copy(profile = l.profile.copy(min_bg = low, max_bg = high, target_bg = (low + high) / 2))
        fun target(low: Double, high: Double) = listOf(KnobChange(Knobs.targetLow, Op.SET, low), KnobChange(Knobs.targetHigh, Op.SET, high))
        var flippedOff = 0
        var flippedOn = 0
        for (j in 0 until 24) {
            val scenario = if (j % 2 == 0) SyntheticLoops.Scenario.INACTIVITY else SyntheticLoops.Scenario.PARTIAL_INACTIVITY
            val loop = SyntheticLoops.loop(scenario, SyntheticLoops.START + j * SyntheticLoops.STEP_MS, Random(500L + j))
            assertEquals(100.0, loop.profile.target_bg)

            // recorded at target 100, what-if 180..200 (target 190)
            val stored = parity.check(loop).also { assertTrue(it.identical, "replay: ${it.firstDiff}") }.replayInput
            val whatIf = engine.run(stored, Settings.build(stored, target(180.0, 200.0), null))
            val truth = oracle.invoke(at(loop, 180.0, 200.0))
            assertNull(parity.firstDiff(truth.profile.variable_sens, truth.rt, whatIf), "loop $j, target up")
            if (stored.activity.category != ActivityCategory.NEUTRAL_OR_DISABLED && whatIf.settings.activity.line == ActivityRecalc.BG_BELOW_TARGET) flippedOff++

            // recorded at target 190, what-if 100 with the inactivity_scale_factor the phone had (the default, 1.0)
            val high = parity.check(at(loop, 180.0, 200.0)).also { assertTrue(it.identical, "replay at 190: ${it.firstDiff}") }.replayInput
            val down = target(100.0, 100.0) + KnobChange(Knobs.inactivityScaleFactor, Op.SET, 1.0)
            val back = engine.run(high, Settings.build(high, down, null))
            val real = oracle.invoke(loop)
            if (high.activity.line == ActivityRecalc.BG_BELOW_TARGET && back.settings.activity.category != ActivityCategory.NEUTRAL_OR_DISABLED) flippedOn++
            // every decision field equal; the recomputed line has no step source ("(watch steps)"), text only
            val r = real.rt
            val b = back.rt
            assertEquals(real.profile.variable_sens, back.variableSens, "loop $j, target down")
            assertEquals(listOf(r.units, r.rate, r.duration?.toDouble(), r.insulinReq, r.eventualBG, r.sensitivityRatio, r.carbsReq?.toDouble()),
                listOf(b.units, b.rate, b.duration?.toDouble(), b.insulinReq, b.eventualBG, b.sensitivityRatio, b.carbsReq?.toDouble()), "loop $j, target down")
            assertEquals(r.autoIsf, b.autoIsf, "loop $j, target down")
            fun text(lines: List<String>?) = lines?.map { it.replace(" (watch steps)", "") }
            assertEquals(text(r.consoleError), text(b.consoleError), "loop $j, target down")
        }
        assertTrue(flippedOff > 0, "no loop flipped from inactivity to bg < target")
        assertTrue(flippedOn > 0, "no loop flipped from bg < target to inactivity")
    }
}
