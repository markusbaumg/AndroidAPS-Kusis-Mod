package app.aaps.plugins.automation.actions.kusi

import app.aaps.core.keys.StringNonKey
import app.aaps.plugins.automation.AutomationStateStore
import app.aaps.plugins.automation.actions.ActionSetAutomationState
import app.aaps.plugins.automation.actions.ActionsTestBase
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.whenever

/**
 * KUSI: the automation action "set state" fails safe. A rule can name a state or a value that was renamed or
 * deleted since, or that a settings import does not have; the real store throws for that. The action now
 * logs it, reports a failed result and changes nothing, instead of throwing into the automation run.
 */
class KusiActionSetAutomationStateTest : ActionsTestBase() {

    private val stored = mutableMapOf<String, String>()
    private lateinit var states: AutomationStateStore

    @BeforeEach
    fun statesInPreferences() {
        whenever(preferences.get(any<StringNonKey>())).thenAnswer { stored[(it.arguments[0] as StringNonKey).key] ?: "{}" }
        doAnswer { stored[(it.arguments[0] as StringNonKey).key] = it.arguments[1] as String; null }
            .whenever(preferences).put(any<StringNonKey>(), any<String>())
        states = AutomationStateStore(preferences)
        states.setStateValues("Sleeping", listOf("True", "False"))
    }

    private fun action(name: String, value: String) =
        ActionSetAutomationState(aapsLogger, text, { pumpEnactResultProvider() }, states).apply {
            inputStateName.value = name
            inputStateValue.value = value
        }

    @Test
    fun `a defined state and value are set as before`() = runTest {
        val result = action("Sleeping", "True").doAction()
        assertThat(result.success).isTrue()
        assertThat(states.getState("Sleeping")).isEqualTo("True")

        assertThat(action(" Sleeping ", " False ").doAction().success).isTrue()
        assertThat(states.getState("Sleeping")).isEqualTo("False")
    }

    @Test
    fun `an undefined state is skipped without an exception`() = runTest {
        val result = action("query_got_up", "query_it").doAction()
        assertThat(result.success).isFalse()
        assertThat(states.getAllStates()).isEmpty()
    }

    @Test
    fun `an undefined value of a defined state is skipped and the state kept`() = runTest {
        states.setState("Sleeping", "False")
        val result = action("Sleeping", "maybe").doAction()
        assertThat(result.success).isFalse()
        assertThat(states.getState("Sleeping")).isEqualTo("False")
    }
}
