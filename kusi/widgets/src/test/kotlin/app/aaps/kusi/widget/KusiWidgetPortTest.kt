package app.aaps.kusi.widget

import app.aaps.kusi.widget.di.KusiWidgetMemberInjectors
import app.aaps.kusi.widget.WidgetLogic.Block
import app.aaps.ui.widget.LockWidget
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.lang.reflect.ParameterizedType

/** What the 4.x port added around the 3.4 widget logic (WidgetLogicTest / LockWidgetLogicTest are the 3.4 tests). */
class KusiWidgetPortTest {

    private val day = 24 * 60 * 60 * 1000L

    @Test
    fun `mean glucose and HbA1c as the 4_x statistics screen computes them`() {
        assertThat(WidgetLogic.meanMgdl(0, 120.0)).isNull()
        assertThat(WidgetLogic.meanMgdl(10, Double.NaN)).isNull()
        assertThat(WidgetLogic.meanMgdl(10, 128.4)).isEqualTo(128.4)
        // DexcomTirStatsCompose: (10 * (mean + 46.7) / 28.7).roundToInt() / 10.0
        assertThat(WidgetLogic.hbA1cPercent(null)).isNull()
        assertThat(WidgetLogic.hbA1cPercent(6.1 * 28.7 - 46.7)).isEqualTo(6.1)
        assertThat(WidgetLogic.hbA1cPercent(140.0)).isEqualTo(6.5)
        assertThat(WidgetLogic.hbA1cPercent(154.0)).isEqualTo(7.0)
    }

    @Test
    fun `stats are due each new day, every 15 min and after the clock went back`() {
        val today = 100 * day
        val at = today + 3_600_000L
        val ms = WidgetStatsCache.RECOMPUTE_MS
        assertThat(WidgetLogic.statsDue(at, at, today, today, ms)).isFalse()
        assertThat(WidgetLogic.statsDue(at + ms - 1, at, today, today, ms)).isFalse()
        assertThat(WidgetLogic.statsDue(at + ms, at, today, today, ms)).isTrue()
        assertThat(WidgetLogic.statsDue(at, at, today, today - day, ms)).isTrue()
        assertThat(WidgetLogic.statsDue(at - 1, at, today, today, ms)).isTrue()
        // never computed
        assertThat(WidgetLogic.statsDue(at, 0L, today, 0L, ms)).isTrue()
    }

    @Test
    fun `configuration slider positions of the quick-bolus amounts`() {
        val step = 0.05
        assertThat(WidgetLogic.amountToProgress(5, step)).isEqualTo(0)
        assertThat(WidgetLogic.amountToProgress(50, step)).isEqualTo(9)
        assertThat(WidgetLogic.amountToProgress(100, step)).isEqualTo(19)
        assertThat(WidgetLogic.amountToProgress(300, step)).isEqualTo(59)
        // out of range values are clamped first
        assertThat(WidgetLogic.amountToProgress(0, step)).isEqualTo(0)
        assertThat(WidgetLogic.amountToProgress(1000, step)).isEqualTo(59)
        assertThat(WidgetLogic.progressToAmount(0, step)).isWithin(1e-9).of(0.05)
        assertThat(WidgetLogic.progressToAmount(9, step)).isWithin(1e-9).of(0.5)
        assertThat(WidgetLogic.progressToAmount(59, step)).isWithin(1e-9).of(3.0)
        assertThat(WidgetLogic.progressToAmount(100, step)).isWithin(1e-9).of(3.0)
        // round trip of every slider position
        for (p in 0..59) assertThat(WidgetLogic.amountToProgress(WidgetLogic.unitsToCentiUnits(WidgetLogic.progressToAmount(p, step)), step)).isEqualTo(p)
    }

    @Test
    fun `quick-bolus defaults stay 0,5 U and 1,0 U`() {
        assertThat(KusiWidgetPrefs.defaultBolusCu(1)).isEqualTo(50)
        assertThat(KusiWidgetPrefs.defaultBolusCu(2)).isEqualTo(100)
        assertThat(WidgetLogic.bolusBlock(WidgetLogic.BolusInput(
            aps = true, appInitialized = true, pumpInitialized = true, suspended = false, bolusInQueue = false,
            bgMgdl = 120.0, bgTimestamp = 0L, now = 0L, amount = WidgetLogic.centiUnitsToUnits(100)
        ))).isNull()
        assertThat(WidgetLogic.bolusBlock(WidgetLogic.BolusInput(
            aps = true, appInitialized = true, pumpInitialized = true, suspended = false, bolusInQueue = false,
            bgMgdl = 120.0, bgTimestamp = 0L, now = 0L, amount = 3.05
        ))).isEqualTo(Block.INVALID_AMOUNT)
    }

    @Test
    fun `wizard navigation is retried until it is built, then given up`() = runTest {
        var calls = 0
        assertThat(WidgetLogic.retryUntil(3_000L, 100L, { false }) { ++calls >= 4 }).isTrue()
        assertThat(calls).isEqualTo(4)
        assertThat(currentTime).isEqualTo(300L)

        calls = 0
        val start = currentTime
        assertThat(WidgetLogic.retryUntil(3_000L, 100L, { false }) { calls++; false }).isFalse()
        assertThat(calls).isEqualTo(31)
        assertThat(currentTime - start).isEqualTo(3_000L)

        // first attempt runs at once, no delay
        val s2 = currentTime
        assertThat(WidgetLogic.retryUntil(3_000L, 100L, { false }) { true }).isTrue()
        assertThat(currentTime).isEqualTo(s2)

        // activity finishing: stop
        calls = 0
        assertThat(WidgetLogic.retryUntil(3_000L, 100L, { calls >= 2 }) { calls++; false }).isFalse()
        assertThat(calls).isEqualTo(2)
    }

    @Test
    fun `screen gate holds the home widget back while every display is off`() {
        val gate = KusiScreenGate()
        assertThat(gate.displayTurnedOn()).isFalse()
        assertThat(gate.request(true)).isTrue()
        assertThat(gate.displayTurnedOn()).isFalse()
        assertThat(gate.request(false)).isFalse()
        assertThat(gate.request(false)).isFalse()
        // one update when the display comes on, not one per held-back request
        assertThat(gate.displayTurnedOn()).isTrue()
        assertThat(gate.displayTurnedOn()).isFalse()
        // an update with the display on clears a held-back one
        assertThat(gate.request(false)).isFalse()
        assertThat(gate.request(true)).isTrue()
        assertThat(gate.displayTurnedOn()).isFalse()
    }

    @Test
    fun `every kusi receiver and activity with injected fields has a member injector`() {
        val registered = KusiWidgetMemberInjectors::class.java.declaredMethods
            .mapNotNull { (it.genericParameterTypes.firstOrNull() as? ParameterizedType)?.actualTypeArguments?.firstOrNull() as? Class<*> }
            .toSet()
        assertThat(registered).containsExactly(KusiWidget::class.java, LockWidget::class.java, WidgetBolusActivity::class.java, WidgetWizardActivity::class.java)
    }

    @Test
    fun `a widget renders only into its own placed ids`() {
        val own = intArrayOf(11, 12)
        // an update that carries a stock widget id (7) or the other kusi widget's id (20) never reaches it
        assertThat(KusiWidgets.ownIds(own, intArrayOf(7, 11, 20)).toList()).containsExactly(11)
        assertThat(KusiWidgets.ownIds(own, intArrayOf(7, 20)).toList()).isEmpty()
        assertThat(KusiWidgets.ownIds(own, intArrayOf(12, 11)).toList()).containsExactly(11, 12)
        // no ids in the update: all own ones; nothing placed / no widget manager: none
        assertThat(KusiWidgets.ownIds(own, null).toList()).containsExactly(11, 12)
        assertThat(KusiWidgets.ownIds(intArrayOf(), intArrayOf(11)).toList()).isEmpty()
        assertThat(KusiWidgets.ownIds(null, intArrayOf(11)).toList()).isEmpty()
        assertThat(KusiWidgets.ownIds(null, null).toList()).isEmpty()
    }

    @Test
    fun `the lock widget keeps its 3_4 component name`() {
        // a placed lock widget is stored by the launcher / LockStar under this class name
        assertThat(LockWidget::class.java.name).isEqualTo("app.aaps.ui.widget.LockWidget")
    }
}
