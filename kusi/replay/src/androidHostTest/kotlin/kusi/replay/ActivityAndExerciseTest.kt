package kusi.replay

import app.aaps.core.interfaces.automation.AutomationStateInterface
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.DoubleKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.LongNonKey
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState
import app.aaps.plugins.aps.openAPSAutoISF.MonitorSteps
import app.aaps.plugins.aps.openAPSSMB.PhoneMovementDetector
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.lang.reflect.Modifier
import kotlin.math.abs
import kotlin.test.fail
import kusi.reference321.BooleanKey as RefBooleanKey
import kusi.reference321.DoubleKey as RefDoubleKey
import kusi.reference321.IntKey as RefIntKey
import kusi.reference321.LongKey as RefLongKey

/**
 * The activity monitor and exercise mode, port against 3.2.1.
 *
 * Contains the upstream `activityMonitor()` test and the "Activity mode" line of `withinISFLimitsTest` that
 * the port dropped (upstream/3.4.2.6+aisf3.2.1, plugins/aps/src/test/.../OpenAPSAutoISFPluginTest.kt), and
 * tables of the same step counts and temp targets through both sides.
 */
class ActivityAndExerciseTest : ReplayBase() {

    private val automationState: AutomationStateInterface = mock()

    @BeforeEach
    fun setUpActivity() {
        portPlugin.automationStateService = automationState
        whenever(automationState.hasStateValues("Sleeping")).thenReturn(false)
        whenever(automationState.inState("Sleeping", "True")).thenReturn(false)
        whenever(automationState.getState("Sleeping")).thenReturn("")
        whenever(automationState.getState("query_got_up")).thenReturn("")
        // upstream activityMonitor() settings
        setActivityPrefs(detection = false, overnight = false, idleStart = 22, idleEnd = 6, appStart = 0L)
    }

    @AfterEach
    fun phoneStill() = setPhoneMoved(false)

    private fun setActivityPrefs(detection: Boolean, overnight: Boolean, idleStart: Int, idleEnd: Int, appStart: Long) {
        whenever(preferences.get(DoubleKey.ActivityScaleFactor)).thenReturn(0.5)
        whenever(preferences.get(DoubleKey.InactivityScaleFactor)).thenReturn(1.5)
        whenever(preferences.get(BooleanKey.ActivityMonitorOvernight)).thenReturn(overnight)
        whenever(preferences.get(IntKey.ActivityMonitorIdleStart)).thenReturn(idleStart)
        whenever(preferences.get(IntKey.ActivityMonitorIdleEnd)).thenReturn(idleEnd)
        whenever(preferences.get(BooleanKey.ActivityMonitorDetection)).thenReturn(detection)
        whenever(preferences.get(BooleanKey.ActivityMonitorShowStepsFromSmartphone)).thenReturn(false)
        whenever(preferences.get(LongNonKey.AppStart)).thenReturn(appStart)
        refEnv.preferences.apply {
            put(RefDoubleKey.ActivityScaleFactor, 0.5)
            put(RefDoubleKey.InactivityScaleFactor, 1.5)
            put(RefBooleanKey.ActivityMonitorOvernight, overnight)
            put(RefIntKey.ActivityMonitorIdleStart, idleStart)
            put(RefIntKey.ActivityMonitorIdleEnd, idleEnd)
            put(RefBooleanKey.ApsActivityDetection, detection)
            put(RefBooleanKey.ActivityMonitorShowStepsFromSmartphone, false)
            put(RefLongKey.AppStart, appStart)
        }
    }

    /** PhoneMovementDetector reads the accelerometer; the test sets the time it last saw a movement. */
    private fun setPhoneMoved(moved: Boolean) {
        val field = PhoneMovementDetector::class.java.getDeclaredField("lastUpdateTimestamp").apply { isAccessible = true }
        val value = if (moved) System.currentTimeMillis() else 0L
        if (Modifier.isStatic(field.modifiers)) field.setLong(null, value) else field.setLong(PhoneMovementDetector, value)
        refEnv.phoneMoved = moved
    }

    private fun port(steps: MonitorSteps?, tt: Boolean, bg: Double, target: Double, hour: Int): Double =
        runBlocking { portPlugin.activityMonitor(steps, tt, bg, target, hour) }

    private fun reference(steps: MonitorSteps, tt: Boolean, bg: Double, target: Double, hour: Int): Double {
        refEnv.recentSteps5Minutes = steps.last5
        refEnv.recentSteps10Minutes = steps.before5
        refEnv.recentSteps15Minutes = steps.before10
        refEnv.recentSteps30Minutes = steps.last30
        refEnv.recentSteps60Minutes = steps.last60
        return refAutoIsf.activityMonitor(tt, bg, target, hour)
    }

    private fun phone(last5: Int = 0, before5: Int = 0, before10: Int = 0, last30: Int = 0, last60: Int = 0) =
        MonitorSteps(last5, before5, before10, last30, last60, fromWatch = false)

    /**
     * Upstream `activityMonitor()` (3.2.1), on both sides. The phone counts no steps and has not moved, so
     * every case answers 1.0 there as well; upstream left the cases with movement commented out because it
     * could not set the phone movement. Those follow in the next test.
     */
    @Suppress("KotlinConstantConditions")
    @Test
    fun `upstream activityMonitor test`() {
        val none = phone()
        assertThat(port(none, true, 80.0, 90.0, 2)).isEqualTo(1.0) // not selected in preferences
        assertThat(reference(none, true, 80.0, 90.0, 2)).isEqualTo(1.0)

        setActivityPrefs(detection = true, overnight = false, idleStart = 22, idleEnd = 6, appStart = 0L)
        assertThat(port(none, true, 80.0, 90.0, 2)).isEqualTo(1.0) // Temp Target
        assertThat(port(none, false, 80.0, 90.0, 2)).isEqualTo(1.0) // bg < target
        assertThat(port(none, false, 99.0, 90.0, 2)).isEqualTo(1.0) // bg > target
        assertThat(port(none, false, 99.0, 90.0, 2)).isEqualTo(1.0) // sleeping hours
        assertThat(reference(none, true, 80.0, 90.0, 2)).isEqualTo(1.0)
        assertThat(reference(none, false, 80.0, 90.0, 2)).isEqualTo(1.0)
        assertThat(reference(none, false, 99.0, 90.0, 2)).isEqualTo(1.0)
        assertThat(reference(none, false, 99.0, 90.0, 2)).isEqualTo(1.0)
    }

    /** A case of the activity monitor table. */
    class Case(val name: String, val steps: MonitorSteps, val tt: Boolean = false, val bg: Double = 140.0, val target: Double = 100.0, val hour: Int = 14, val moved: Boolean = true, val appStartMinAgo: Long = 24 * 60, val overnight: Boolean = false, val expectedPort: Double, val expectedRef: Double)

    /**
     * The same step counts through both activity monitors, with the phone carried. The two agree on every
     * phone case. They differ when the steps come from a watch: 3.2.1 has no watch steps and stops at
     * "phone not carried", the port uses the watch steps (new in the port, `IntKey.ActivityMonitorStepSource`).
     */
    @Test
    fun `activity monitor table`() {
        val cases = listOf(
            Case("activity: 400 steps in the last 5 min", phone(last5 = 400, last30 = 400, last60 = 400), expectedPort = 0.85, expectedRef = 0.85),
            Case("partial activity: 250 steps in the last 5 min", phone(last5 = 250, last30 = 250, last60 = 250), expectedPort = 0.925, expectedRef = 0.925),
            Case("activity: 1600 steps in 30 min", phone(last5 = 150, before5 = 150, before10 = 150, last30 = 1600, last60 = 1700), expectedPort = 0.85, expectedRef = 0.85),
            Case("inactivity: 20 steps in 60 min", phone(last60 = 20, last30 = 10), expectedPort = 1.3, expectedRef = 1.3),
            Case("partial inactivity: 150 steps in 60 min", phone(last60 = 150, last30 = 100), expectedPort = 1.15, expectedRef = 1.15),
            Case("neutral: 400 steps in 60 min", phone(last5 = 50, last30 = 300, last60 = 400), expectedPort = 1.0, expectedRef = 1.0),
            Case("inactivity, but bg below target", phone(last60 = 20), bg = 90.0, expectedPort = 1.0, expectedRef = 1.0),
            Case("inactivity in sleeping hours (23 h, ignore overnight)", phone(last60 = 20), hour = 23, overnight = true, expectedPort = 1.0, expectedRef = 1.0),
            Case("activity with a temp target", phone(last5 = 400, last60 = 400), tt = true, expectedPort = 1.0, expectedRef = 1.0),
            Case("inactivity 30 min after app start", phone(last60 = 20), appStartMinAgo = 30, expectedPort = 1.0, expectedRef = 1.0),
            Case("phone not carried, phone steps", phone(last5 = 400, last60 = 400), moved = false, expectedPort = 1.0, expectedRef = 1.0),
            Case(
                "phone not carried, 400 watch steps (port only: watch source)", MonitorSteps(400, 0, 0, 400, 400, fromWatch = true), moved = false,
                expectedPort = 0.85, expectedRef = 1.0
            ),
        )
        val rows = ArrayList<List<String>>()
        val problems = ArrayList<String>()
        for (c in cases) {
            setActivityPrefs(detection = true, overnight = c.overnight, idleStart = 22, idleEnd = 6, appStart = dateUtil.now() - c.appStartMinAgo * 60_000L)
            refEnv.nowMillis = dateUtil.now()
            setPhoneMoved(c.moved)
            val p = port(c.steps, c.tt, c.bg, c.target, c.hour)
            val r = reference(c.steps, c.tt, c.bg, c.target, c.hour)
            rows += listOf(c.name, ReplayReport.num(p, 3), ReplayReport.num(r, 3))
            if (abs(c.expectedPort - p) > 1e-9 || abs(c.expectedRef - r) > 1e-9) problems += "${c.name}: expected ${c.expectedPort} / ${c.expectedRef}, measured $p / $r"
        }
        ReplayReport.write(
            "activity-monitor", "Activity monitor ratio, same steps (activity scale 0.5, inactivity scale 1.5, idle 22-6 h)",
            listOf("case", "port", "3.2.1"), rows
        )
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    /** Upstream `withinISFLimitsTest`, including the "Activity mode" line the port dropped, on both sides. */
    @Suppress("KotlinConstantConditions")
    @Test
    fun `upstream withinISFLimitsTest with the activity mode line`() {
        val autoIsfMin = 0.7
        val autoIsfMax = 1.2
        var sens = 1.1  // from Autosens
        var exerciseModeActive = false
        val resistanceModeActive = false
        var stepActivityDetected = false
        val stepInactivityDetected = false
        fun both(lift: Double, expected: Double) {
            assertThat(portPlugin.withinISFlimits(lift, autoIsfMin, autoIsfMax, sens, exerciseModeActive, resistanceModeActive, stepActivityDetected, stepInactivityDetected)).isEqualTo(expected)
            assertThat(refAutoIsf.withinISFlimits(lift, autoIsfMin, autoIsfMax, sens, exerciseModeActive, resistanceModeActive, stepActivityDetected, stepInactivityDetected)).isEqualTo(expected)
        }
        both(1.7, 1.2) // upper limit
        both(0.5, 0.7) // lower limit
        sens = 1.5  // from Autosens
        both(1.7, 1.5) // autosens 1.5 wins
        sens = 0.5  // from Autosens
        both(0.5, 0.5) // autosens 0.5 wins
        exerciseModeActive = true
        both(0.5, 0.35) // exercise mode
        stepActivityDetected = true
        both(0.5, 0.35) // Activity mode
    }

    /**
     * Not upstream. The upstream "Activity mode" line above keeps exercise mode on, so it takes the exercise
     * branch again and never reaches the activity branch. Here each of the activity, inactivity and resistance
     * branches is reached on its own (all other flags off), on both sides. Each flagged case is chosen so
     * that the branch's product (limited lift * sensitivity ratio) differs from what the no-flag branch would
     * give (the larger of the two when the limited lift is at least 1, else the smaller), so a case that took
     * the wrong branch fails. The first case, without a flag, is the control. autoISF_min 0.7, autoISF_max 1.2
     * as upstream.
     */
    @Test
    fun `withinISFlimits activity, inactivity and resistance branches`() {
        class LimitCase(
            val name: String, val lift: Double, val sens: Double, val resistance: Boolean = false, val activity: Boolean = false, val inactivity: Boolean = false,
            val expected: Double, val noFlagBranch: Double
        )

        val cases = listOf(
            LimitCase("no flag: lift 0.5 limited to 0.7, sens 0.5", 0.5, 0.5, expected = 0.5, noFlagBranch = 0.5),
            LimitCase("activity: lift 0.5 limited to 0.7, sens 0.5", 0.5, 0.5, activity = true, expected = 0.35, noFlagBranch = 0.5),
            LimitCase("activity: lift 1.0, sens 0.85", 1.0, 0.85, activity = true, expected = 0.85, noFlagBranch = 1.0),
            LimitCase("inactivity: lift 1.7 limited to 1.2, sens 1.3", 1.7, 1.3, inactivity = true, expected = 1.56, noFlagBranch = 1.3),
            LimitCase("inactivity: lift 1.1, sens 1.15", 1.1, 1.15, inactivity = true, expected = 1.265, noFlagBranch = 1.15),
            LimitCase("resistance: lift 1.7 limited to 1.2, sens 1.5", 1.7, 1.5, resistance = true, expected = 1.8, noFlagBranch = 1.5),
        )
        val rows = ArrayList<List<String>>()
        val problems = ArrayList<String>()
        for (c in cases) {
            val p = portPlugin.withinISFlimits(c.lift, 0.7, 1.2, c.sens, false, c.resistance, c.activity, c.inactivity)
            val r = refAutoIsf.withinISFlimits(c.lift, 0.7, 1.2, c.sens, false, c.resistance, c.activity, c.inactivity)
            rows += listOf(c.name, ReplayReport.num(p, 3), ReplayReport.num(r, 3), ReplayReport.num(c.noFlagBranch, 3))
            if (abs(c.expected - p) > 1e-12 || abs(c.expected - r) > 1e-12) problems += "${c.name}: expected ${c.expected}, measured $p / $r"
        }
        ReplayReport.write(
            "within-isf-limits", "withinISFlimits per branch, autoISF_min 0.7, autoISF_max 1.2 (not upstream)",
            listOf("case", "port", "3.2.1", "no-flag branch would give"), rows
        )
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    /** A case of the sensitivity ratio table: what goes into autoISF besides the glucose status. */
    class RatioCase(
        val name: String, val tempTarget: Double? = null, val autosens: Double = 1.0, val activityRatio: Double = 1.0,
        val highTtRaisesSens: Boolean = true, val lowTtLowersSens: Boolean = true,
        val expectedPort: Double, val expectedRef: Double
    )

    /**
     * variable_sens of both sides for exercise mode, resistance mode and activity, on a glucose status both
     * sides compute identically (flat 110 mg/dL at 5 minute cadence, the last reading): every difference here
     * comes from the sensitivity ratio, not from the glucose status. Profile ISF 50, target 100, half basal
     * exercise target 160 mg/dL, autosens max 1.2, AutoISF example weights.
     *
     * Exercise and resistance mode agree. Activity differs where the port caps the activity ratio with
     * autosens (`activitySensitivityRatio`, issue #2 on blaqone/AAPS-autoISF):
     * - activity: the smaller of autosens and activity ratio (3.2.1: the activity ratio);
     * - inactivity: autosens when it is below 1, else the larger of the two but at most autosens max (3.2.1: the
     *   activity ratio, here 1.3 above autosens max 1.2). With inactivity 1.3 and autosens 0.7 the port's ISF is
     *   59.5, 3.2.1's 32.1: 3.2.1 gives 1.85 times the insulin per mg/dL.
     *
     * The 5.5 mmol/L temp target is normal on both sides (no exercise mode): 3.2.1 stores it as 99.0 mg/dL,
     * the port as 99.0857 and rounds to 99 (`Constants.isAboveNormalTarget`). The 0.1 difference is the
     * target value itself in bg_ISF and dura_ISF, from the mmol factor.
     *
     * Hand check, TT 120: exercise ratio 61 / (61 + 21) = 0.74; bg_ISF = 1 + 0.3 * (-0.3) = 0.91;
     * final 0.91 * 0.74; 50 / 0.6734 = 74.3.
     */
    @Test
    fun `exercise mode, resistance mode and activity through autoISF`() {
        val scenario = SeriesGenerator.all().first { it.name == "flat-5min" }
        val gs = replay(scenario).last().port.gs
        val cases = listOf(
            RatioCase("no temp target, autosens 1.0", expectedPort = 41.7, expectedRef = 41.7),
            RatioCase("no temp target, autosens 0.8", autosens = 0.8, expectedPort = 41.7, expectedRef = 41.7),
            RatioCase("exercise: TT 120, high TT raises sens", tempTarget = 120.0, expectedPort = 74.3, expectedRef = 74.3),
            RatioCase("exercise: TT 140", tempTarget = 140.0, expectedPort = 98.0, expectedRef = 98.0),
            RatioCase("exercise: TT 100 (above normal target 99)", tempTarget = 100.0, expectedPort = 42.5, expectedRef = 42.5),
            RatioCase("TT 120, high TT raises sens off", tempTarget = 120.0, highTtRaisesSens = false, expectedPort = 54.9, expectedRef = 54.9),
            RatioCase("resistance: TT 80, low TT lowers sens", tempTarget = 80.0, expectedPort = 23.8, expectedRef = 23.8),
            RatioCase("TT 5.5 mmol/L as each version stores it (port 99.0857, 3.2.1 99.0), autosens 0.8", tempTarget = 99.0857, autosens = 0.8, expectedPort = 41.0, expectedRef = 40.9),
            RatioCase("activity 0.85, autosens 1.0", activityRatio = 0.85, expectedPort = 49.0, expectedRef = 49.0),
            RatioCase("activity 0.85, autosens 0.8", activityRatio = 0.85, autosens = 0.8, expectedPort = 52.1, expectedRef = 49.0),
            RatioCase("inactivity 1.3, autosens 1.0", activityRatio = 1.3, expectedPort = 34.7, expectedRef = 32.1),
            RatioCase("inactivity 1.3, autosens 0.7", activityRatio = 1.3, autosens = 0.7, expectedPort = 59.5, expectedRef = 32.1),
            RatioCase("inactivity 1.3, autosens 1.1", activityRatio = 1.3, autosens = 1.1, expectedPort = 34.7, expectedRef = 32.1),
        )
        val rows = ArrayList<List<String>>()
        val problems = ArrayList<String>()
        for (c in cases) {
            applySettings(settings.copy(highTtRaisesSens = c.highTtRaisesSens, lowTtLowersSens = c.lowTtLowersSens))
            setTempTarget(c.tempTarget)
            // 3.2.1 stores a 5.5 mmol/L temp target as 99.0 mg/dL
            if (c.tempTarget == 99.0857) refEnv.tempTargetMgdl = 99.0
            val activity = ActivityState(ratio = c.activityRatio, activityDetected = c.activityRatio < 1, inactivityDetected = c.activityRatio > 1)
            refEnv.preferences.put(RefDoubleKey.ActivityMonitorRatio, c.activityRatio)
            refEnv.preferences.put(RefBooleanKey.ActivityMonitorStepsActive, c.activityRatio < 1)
            refEnv.preferences.put(RefBooleanKey.ActivityMonitorStepsInactive, c.activityRatio > 1)
            val p = portAutoIsf(gs, c.autosens, activity).variableSens
            val r = referenceAutoIsf(gs, c.autosens).variableSens
            rows += listOf(c.name, ReplayReport.num(p, 1), ReplayReport.num(r, 1), ReplayReport.num(p - r, 1))
            if (abs(c.expectedPort - p) > 1e-9 || abs(c.expectedRef - r) > 1e-9) problems += "${c.name}: expected ${c.expectedPort} / ${c.expectedRef}, measured $p / $r"
        }
        ReplayReport.write(
            "sensitivity-ratio", "variable_sens (mg/dL/U) for temp targets and activity, flat 110 mg/dL, profile ISF 50",
            listOf("case", "port", "3.2.1", "port - 3.2.1"), rows
        )
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }
}
