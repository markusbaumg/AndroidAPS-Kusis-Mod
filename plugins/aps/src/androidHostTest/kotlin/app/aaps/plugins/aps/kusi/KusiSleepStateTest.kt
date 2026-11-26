package app.aaps.plugins.aps.kusi

import app.aaps.core.interfaces.automation.AutomationStateInterface
import app.aaps.core.interfaces.bgQualityCheck.BgQualityCheck
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.DoubleKey
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.plugins.aps.openAPSAutoISF.GlucoseStatusCalculatorAutoIsf
import app.aaps.plugins.aps.openAPSAutoISF.MonitorSteps
import app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.whenever

/**
 * KUSI: the APS run with `Sleeping` = `True` but no `query_got_up` state defined.
 *
 * While asleep and without a step in the last half hour beyond the last 15 minutes, the activity monitor sets
 * `query_got_up` = `query_it`. The store accepts only defined states and throws for anything else, and that
 * exception went into the loop run. The run now logs it, skips the state and goes on with the same activity
 * ratio as with the state defined.
 */
class KusiSleepStateTest : TestBaseWithProfile() {

    @Mock lateinit var constraintChecker: ConstraintsChecker
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var glucoseStatusProvider: GlucoseStatusProvider
    @Mock lateinit var determineBasal: DetermineBasalAutoISF
    @Mock lateinit var bgQualityCheck: BgQualityCheck

    /** A state store with the rules of `AutomationStateStore`: only defined states and values can be set. */
    private class States(private val values: Map<String, List<String>>, current: Map<String, String>) : AutomationStateInterface {
        val current = current.toMutableMap()
        override fun inState(stateName: String, state: String) = current[stateName] == state
        override fun setState(stateName: String, state: String) {
            val allowed = values[stateName]
            require(allowed != null) { "Invalid state name: $stateName" }
            require(allowed.contains(state)) { "Invalid state value: $state" }
            current[stateName] = state
        }
        override fun getState(stateName: String) = current[stateName] ?: ""
        override fun getAllStates(): List<Pair<String, String>> = current.toList()
        override fun getStateValues(stateName: String): List<String> = values[stateName] ?: emptyList()
        override fun setStateValues(stateName: String, values: List<String>) {}
        override fun hasStateValues(stateName: String) = values.containsKey(stateName)
        override fun deleteState(stateName: String) {}
    }

    private val sleepingOnly = mapOf("Sleeping" to listOf("True", "False"))
    private val withGotUp = sleepingOnly + ("query_got_up" to listOf("query_it", "no"))

    private fun plugin(states: AutomationStateInterface) = OpenAPSAutoISFPlugin(
        aapsLogger, rxBus, constraintChecker, rh, profileFunction, profileUtil, config, activePlugin,
        iobCobCalculator, hardLimits, preferences, dateUtil, processedTbrEbData, persistenceLayer, glucoseStatusProvider,
        bgQualityCheck, notificationManager, determineBasal,
        GlucoseStatusCalculatorAutoIsf(aapsLogger, iobCobCalculator, dateUtil, deltaCalculator, preferences), { apsResultProvider() }, ch
    ).also { it.automationStateService = states }

    @BeforeEach
    fun activityMonitorOn() {
        whenever(preferences.get(BooleanKey.ActivityMonitorDetection)).thenReturn(true)
        whenever(preferences.get(DoubleKey.ActivityScaleFactor)).thenReturn(1.0)
        whenever(preferences.get(DoubleKey.InactivityScaleFactor)).thenReturn(1.0)
    }

    /** No step for half an hour: the condition for the got-up query. */
    private val still = MonitorSteps(last5 = 0, before5 = 0, before10 = 0, last30 = 0, last60 = 0, fromWatch = true)

    private suspend fun OpenAPSAutoISFPlugin.ratioFor(steps: MonitorSteps?) =
        activityMonitor(steps, isTempTarget = false, bg = 120.0, target_bg = 100.0, now = 3)

    @Test
    fun `sleeping without a query_got_up state does not break the run`() = runTest {
        val states = States(sleepingOnly, mapOf("Sleeping" to "True"))
        assertThat(plugin(states).ratioFor(still)).isEqualTo(1.0)
        assertThat(states.current).doesNotContainKey("query_got_up")
    }

    @Test
    fun `sleeping with a query_got_up state sets it and gives the same ratio`() = runTest {
        val states = States(withGotUp, mapOf("Sleeping" to "True"))
        assertThat(plugin(states).ratioFor(still)).isEqualTo(1.0)
        assertThat(states.current["query_got_up"]).isEqualTo("query_it")
    }

    @Test
    fun `a query_got_up state without the value query_it is skipped too`() = runTest {
        val states = States(sleepingOnly + ("query_got_up" to listOf("yes", "no")), mapOf("Sleeping" to "True", "query_got_up" to "no"))
        assertThat(plugin(states).ratioFor(still)).isEqualTo(1.0)
        assertThat(states.current["query_got_up"]).isEqualTo("no")
    }

    @Test
    fun `not sleeping, the query is not touched`() = runTest {
        val states = States(sleepingOnly, mapOf("Sleeping" to "False"))
        plugin(states).ratioFor(still)
        assertThat(states.current).doesNotContainKey("query_got_up")
    }
}
