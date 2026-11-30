package app.aaps.kusi.calmhome.model

import app.aaps.kusi.calmhome.ui.CalmFixtures
import app.aaps.kusi.calmhome.ui.ShipFixtures
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.kusi.widget.WidgetLogic.BasalState
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * Orbit's BASAL disc (spec check M3): one model for the disc and the Loop sheet's pump line, in the pump line's order:
 * stopped or disconnected "0"; a temp basal (also while paused or the pod is not reached); no APS, no profile or the
 * pump not initialized "–"; otherwise the profile basal. Pure.
 */
class BasalNowTest {

    private val now = 1_800_000_000_000L
    private val temp = TempBasalNow(1.4, now + 14 * 60_000L)

    @Test
    fun `the pump line's order - stopped first, then a temp basal, then unknown, then the profile basal`() {
        // 1. stopped or disconnected: "0", even with a temp basal stored
        assertThat(BasalNow.of(LoopStatusTitle.STOPPED, temp, 0.85, true)).isEqualTo(BasalNow.Stopped)
        assertThat(BasalNow.of(LoopStatusTitle.DISCONNECTED, temp, 0.85, true)).isEqualTo(BasalNow.Stopped)
        assertThat(BasalNow.of(LoopStatusTitle.DISCONNECTED, null, null, false)).isEqualTo(BasalNow.Stopped)
        // 2. a temp basal runs: its rate, also while paused, not run, late or with no profile / pump not initialized
        LoopStatusTitle.entries.filter { it != LoopStatusTitle.STOPPED && it != LoopStatusTitle.DISCONNECTED }.forEach { t ->
            assertWithMessage("$t").that(BasalNow.of(t, temp, null, false)).isEqualTo(BasalNow.Temp(1.4))
        }
        // 3. unknown: no APS, no loop status, no profile, the pump not initialized
        assertThat(BasalNow.of(LoopStatusTitle.NO_APS, null, 0.85, true)).isEqualTo(BasalNow.Unknown)
        assertThat(BasalNow.of(null, null, 0.85, true)).isEqualTo(BasalNow.Unknown)
        assertThat(BasalNow.of(LoopStatusTitle.RUNNING, null, null, true)).isEqualTo(BasalNow.Unknown)
        assertThat(BasalNow.of(LoopStatusTitle.RUNNING, null, 0.85, false)).isEqualTo(BasalNow.Unknown)
        // 4. the profile basal: what the pump delivers (also while the loop is paused: the pod runs its profile)
        assertThat(BasalNow.of(LoopStatusTitle.RUNNING, null, 0.85, true)).isEqualTo(BasalNow.Profile(0.85))
        assertThat(BasalNow.of(LoopStatusTitle.PAUSED, null, 0.85, true)).isEqualTo(BasalNow.Profile(0.85))
    }

    @Test
    fun `the disc's rate - 0 for stopped (never unknown), null only for unknown`() {
        assertThat(BasalNow.rate(BasalNow.Stopped)).isEqualTo(0.0)
        assertThat(BasalNow.rate(BasalNow.Temp(0.0))).isEqualTo(0.0)
        assertThat(BasalNow.rate(BasalNow.Temp(1.4))).isEqualTo(1.4)
        assertThat(BasalNow.rate(BasalNow.Profile(0.85))).isEqualTo(0.85)
        assertThat(BasalNow.rate(BasalNow.Unknown)).isNull()
    }

    /**
     * Every fixture of the ship and the step renders, in English and German: the state's BASAL value is what the loop
     * status (the Loop sheet's pump line reads the same status through [BasalNow.of]) and the loop line say the pump does
     */
    @Test
    fun `on every fixture the disc says what the pump line and the loop line say`() {
        listOf(Locale.ENGLISH, Locale.GERMAN).forEach { l ->
            val inputs = CalmFixtures.all(l).map { it.name to it.input } + ShipFixtures.screens(l).map { it.name to it.input }
            inputs.forEach { (name, input) ->
                val s = CalmStateMapper.map(input)
                val status = s.loopStatus
                val b = s.basalNow
                val why = "$name ($l): $b, status ${status?.title}, temp ${status?.tempBasal}"
                // the sheet's pump line: the same function on the same status
                assertWithMessage(why).that(BasalNow.of(status?.title, status?.tempBasal, input.profileBasal, input.pumpInitialized)).isEqualTo(b)
                when (status?.title) {
                    LoopStatusTitle.STOPPED, LoopStatusTitle.DISCONNECTED -> assertWithMessage(why).that(b).isEqualTo(BasalNow.Stopped)
                    LoopStatusTitle.NO_APS, null                          -> if (input.tempBasal == null) assertWithMessage(why).that(b).isEqualTo(BasalNow.Unknown)
                    else                                                  -> {
                        status.tempBasal?.let { assertWithMessage(why).that(b).isEqualTo(BasalNow.Temp(it.rate)) }
                            ?: assertWithMessage(why).that(b).isAnyOf(BasalNow.Unknown, input.profileBasal?.let { BasalNow.Profile(it) })
                    }
                }
                // the loop line's pump words ("Pod: temp basal 1,40 U/h …", "normal basal") carry the same rate
                (s.loopLine as? LoopLine.PumpNow)?.let { line ->
                    if (b != BasalNow.Stopped) assertWithMessage(why).that(line.tempBasal?.rate).isEqualTo((b as? BasalNow.Temp)?.rate)
                }
                // never "0" for not known: the disc's 0 is a stopped pump or a zero temp
                if (BasalNow.rate(b) == 0.0) assertWithMessage(why).that(b == BasalNow.Stopped || (b as? BasalNow.Temp)?.rate == 0.0).isTrue()
                // 1609 safety review F1: the disc agrees with the basal state the context row and the loop line are read
                // from ("Loop holds basal at 0 U/h", "adding insulin 2,10 U/h"), not only with the pump line (a fixture
                // with a zero or high state and no temp basal showed "BASAL 0,85" next to "holds basal at 0")
                assertWithMessage("$why, state ${input.basal}").that(agreesWithState(input.basal, b)).isTrue()
            }
        }
    }

    /** What [state] (WidgetLogic's basal state, the row's and the loop line's source) says the disc [b] must show */
    private fun agreesWithState(state: BasalState, b: BasalNow): Boolean = when (state) {
        is BasalState.Zero     -> b == BasalNow.Stopped || (b as? BasalNow.Temp)?.let { it.rate < WidgetLogic.ZERO_RATE } == true
        BasalState.PumpStopped -> b == BasalNow.Stopped
        is BasalState.High     -> b == BasalNow.Temp(state.rate)
        is BasalState.Quiet    -> b == BasalNow.Temp(state.rate)
        else                   -> true
    }

    @Test
    fun `the basal state's check itself - a zero or high state never passes with the profile basal`() {
        assertThat(agreesWithState(BasalState.Zero(18), BasalNow.Profile(0.85))).isFalse()
        assertThat(agreesWithState(BasalState.Zero(18), BasalNow.Temp(0.0))).isTrue()
        assertThat(agreesWithState(BasalState.High(2.1, 175), BasalNow.Profile(0.85))).isFalse()
        assertThat(agreesWithState(BasalState.High(2.1, 175), BasalNow.Temp(2.1))).isTrue()
        assertThat(agreesWithState(BasalState.Quiet(0.4, 47, lower = true), BasalNow.Temp(0.4))).isTrue()
        assertThat(agreesWithState(BasalState.PumpStopped, BasalNow.Temp(0.0))).isFalse()
        assertThat(agreesWithState(BasalState.PumpStopped, BasalNow.Stopped)).isTrue()
    }
}
