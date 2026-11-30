package app.aaps.kusi.widget

import android.content.Context
import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.EffectiveProfile
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.pump.PumpWithConcentration
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.kusi.widget.WidgetLogic.Block
import app.aaps.kusi.widget.WidgetLogic.BolusInput
import app.aaps.kusi.widget.WidgetLogic.CalcPill
import app.aaps.kusi.widget.WidgetLogic.WizardBlock
import app.aaps.kusi.widget.WidgetLowWarning.Kind
import app.aaps.kusi.widgets.R
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyVararg
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever

/**
 * KUSI HW07 (owner, 30 Nov 2026: no insulin lock in a low, "Ja, überall gleich"): the home widget's calculator pill opens
 * the stock wizard in a fresh LOW and URGENT LOW and warns; every other lock still locks it; [WidgetLogic.bolusBlock]
 * (the quick-bolus pills, Calm home, the insulin flow) is unchanged.
 */
class WidgetLowWarningTest {

    private val now = 1_700_000_000_000L
    private val min = 60_000L

    /** What the widget renders from: no bolus history, no amount (WidgetWizard.bolusInput) */
    private val refresh = BolusInput(
        aps = true, appInitialized = true, pumpInitialized = true, suspended = false, bolusInQueue = false,
        bgMgdl = 117.0, bgTimestamp = now - min, now = now
    )
    private val low = refresh.copy(bgMgdl = 60.0)
    private val urgentLow = refresh.copy(bgMgdl = 50.0)

    // ------------------------------------------------------------------------------------------- in a low: open, warned

    @Test
    fun `in a fresh LOW and URGENT LOW the calculator pill opens the wizard`() {
        for (i in listOf(low, urgentLow, refresh.copy(bgMgdl = 39.0), refresh.copy(bgMgdl = 70.2))) {
            // the quick-bolus pills keep their LOW lock (unchanged)
            assertThat(WidgetLogic.bolusBlock(i)).isEqualTo(Block.LOW)
            assertThat(WidgetLowWarning.calculatorBlock(i)).isNull()
            assertThat(WidgetLogic.calcPill(WidgetLowWarning.calculatorBlock(i), null)).isEqualTo(CalcPill.OPEN)
        }
        // the line itself: 3,9 mmol/L is in range for both
        assertThat(WidgetLogic.bolusBlock(refresh.copy(bgMgdl = WidgetLogic.LOW_MGDL))).isNull()
        assertThat(WidgetLowWarning.calculatorBlock(refresh.copy(bgMgdl = WidgetLogic.LOW_MGDL))).isNull()
    }

    @Test
    fun `the warning names a fresh LOW or URGENT LOW only`() {
        assertThat(WidgetLowWarning.kind(60.0, now - min, now, TrendArrow.FLAT)).isEqualTo(Kind.LOW)
        assertThat(WidgetLowWarning.kind(70.2, now - min, now, TrendArrow.SINGLE_DOWN)).isEqualTo(Kind.LOW)
        // urgent: under 54 mg/dL, or a low with a double arrow (LockWidgetLogic.urgent, Calm home's rule)
        assertThat(WidgetLowWarning.kind(53.9, now - min, now, TrendArrow.FLAT)).isEqualTo(Kind.URGENT_LOW)
        assertThat(WidgetLowWarning.kind(39.0, now - min, now, null)).isEqualTo(Kind.URGENT_LOW)
        assertThat(WidgetLowWarning.kind(65.0, now - min, now, TrendArrow.DOUBLE_DOWN)).isEqualTo(Kind.URGENT_LOW)
        assertThat(WidgetLowWarning.kind(65.0, now - min, now, TrendArrow.TRIPLE_DOWN)).isEqualTo(Kind.URGENT_LOW)
        assertThat(WidgetLowWarning.kind(54.0, now - min, now, TrendArrow.SINGLE_DOWN)).isEqualTo(Kind.LOW)
        // not a low: in range, at the line, high, no glucose
        assertThat(WidgetLowWarning.kind(WidgetLogic.LOW_MGDL, now - min, now, TrendArrow.DOUBLE_DOWN)).isNull()
        assertThat(WidgetLowWarning.kind(117.0, now - min, now, TrendArrow.DOUBLE_DOWN)).isNull()
        assertThat(WidgetLowWarning.kind(null, null, now, null)).isNull()
        assertThat(WidgetLowWarning.kind(60.0, null, now, null)).isNull()
        // a stale low is no warning on the pill: the pill is locked as old data (STALE), as for any old reading
        assertThat(WidgetLowWarning.kind(60.0, now - 12 * min, now, TrendArrow.FLAT)).isNull()
        assertThat(WidgetLowWarning.kind(60.0, now + 2 * min, now, TrendArrow.FLAT)).isNull()
        assertThat(WidgetLowWarning.kind(60.0, now - 12 * min + 1, now, TrendArrow.FLAT)).isEqualTo(Kind.LOW)
    }

    // ------------------------------------------------------------------------------------------- every other lock stays

    private fun assertLocksInLow(block: Block, input: BolusInput) {
        for (bg in listOf(60.0, 50.0, 39.0)) {
            val i = input.copy(bgMgdl = bg)
            assertWithMessage("$block at $bg").that(WidgetLowWarning.calculatorBlock(i)).isEqualTo(block)
            assertWithMessage("$block at $bg").that(WidgetLogic.calcPill(WidgetLowWarning.calculatorBlock(i), null)).isEqualTo(CalcPill.BOLUS_LOCKED)
        }
        // ... and the same as in range
        assertThat(WidgetLowWarning.calculatorBlock(input.copy(bgMgdl = 117.0))).isEqualTo(block)
    }

    @Test fun `in a low an AAPSClient or no-APS build still locks`() = assertLocksInLow(Block.NOT_SUPPORTED, refresh.copy(aps = false))

    @Test fun `in a low AAPS starting still locks`() = assertLocksInLow(Block.NOT_INITIALIZED, refresh.copy(appInitialized = false))

    @Test fun `in a low a locked screen still locks`() = assertLocksInLow(Block.SCREEN_LOCKED, refresh.copy(screenLocked = true))

    @Test fun `in a low a pump that is not ready still locks`() = assertLocksInLow(Block.PUMP_NOT_READY, refresh.copy(pumpInitialized = false))

    @Test fun `in a low a paused loop or a suspended or disconnected pump still locks`() = assertLocksInLow(Block.SUSPENDED, refresh.copy(suspended = true))

    @Test fun `in a low a running bolus still locks`() = assertLocksInLow(Block.BOLUS_RUNNING, refresh.copy(bolusInQueue = true))

    @Test fun `in a low old data still locks - a stale low is STALE`() {
        assertLocksInLow(Block.STALE, refresh.copy(bgTimestamp = now - 15 * min))
        assertLocksInLow(Block.STALE, refresh.copy(bgTimestamp = now - 12 * min))
        assertLocksInLow(Block.STALE, refresh.copy(bgTimestamp = now + 2 * min))
    }

    @Test fun `no glucose still locks`() {
        assertThat(WidgetLowWarning.calculatorBlock(refresh.copy(bgMgdl = null))).isEqualTo(Block.NO_BG)
        assertThat(WidgetLowWarning.calculatorBlock(refresh.copy(bgMgdl = 60.0, bgTimestamp = null))).isEqualTo(Block.NO_BG)
    }

    @Test fun `in a low a bolus in the last minute still locks`() = assertLocksInLow(Block.RECENT_BOLUS, refresh.copy(lastBolusAt = now - 30_000L))

    @Test fun `in a low an invalid amount still locks`() = assertLocksInLow(Block.INVALID_AMOUNT, refresh.copy(amount = 5.0))

    @Test fun `in a low an amount constrained to zero still locks`() =
        assertLocksInLow(Block.CONSTRAINED_TO_ZERO, refresh.copy(amount = 0.5, amountAfterConstraints = 0.0))

    @Test
    fun `in a low the wizard's own conditions still block`() {
        for (w in WizardBlock.entries) assertThat(WidgetLogic.calcPill(WidgetLowWarning.calculatorBlock(low), w)).isEqualTo(CalcPill.WIZARD_BLOCKED)
    }

    // ------------------------------------------------------------------------------------------- sweep

    /**
     * The only condition HW07 changes is LOW: over a grid of every input, [WidgetLowWarning.calculatorBlock] is
     * [WidgetLogic.bolusBlock] wherever that is not LOW, and where it is LOW it is what [WidgetLogic.bolusBlock] gives
     * for the same input in range (the rules after LOW: a recent bolus, the amount). Never LOW. [WidgetLogic.bolusBlock]
     * is not touched by HW07 (its own tests in WidgetLogicTest).
     */
    @Test
    fun `sweep - the calculator differs from the quick-bolus lock only where that is LOW`() {
        var cases = 0
        var lowCases = 0
        var openedByHw07 = 0
        for (aps in listOf(true, false)) for (init in listOf(true, false)) for (locked in listOf(false, true))
            for (pump in listOf(true, false)) for (susp in listOf(false, true)) for (queue in listOf(false, true))
                for (bg in listOf(null, 20.0, 39.0, 50.0, 53.9, 54.0, 60.0, 70.0, 70.26, WidgetLogic.LOW_MGDL, 70.3, 117.0, 250.0))
                    for (ts in listOf(null, now - min, now - 12 * min + 1, now - 12 * min, now - 30 * min, now + 2 * min, now + 30_000L))
                        for (last in listOf(null, now - 30_000L, now - 2 * min)) for (amount in listOf(null, 0.0, 0.5, 4.0))
                            for (after in listOf(null, 0.0, 0.5)) {
                                val i = BolusInput(aps, init, pump, susp, queue, bg, ts, now, locked, last, amount, after)
                                val quick = WidgetLogic.bolusBlock(i)
                                val calc = WidgetLowWarning.calculatorBlock(i)
                                assertThat(calc).isNotEqualTo(Block.LOW)
                                if (quick == Block.LOW) {
                                    lowCases++
                                    assertThat(calc).isEqualTo(WidgetLogic.bolusBlock(i.copy(bgMgdl = 117.0)))
                                    if (calc == null) openedByHw07++
                                } else assertThat(calc).isEqualTo(quick)
                                cases++
                            }
        assertThat(cases).isGreaterThan(100_000)
        assertThat(lowCases).isGreaterThan(800)
        assertThat(openedByHw07).isGreaterThan(0)
    }

    @Test
    fun `low-blind only raises a glucose below the line`() {
        assertThat(WidgetLowWarning.lowBlind(low).bgMgdl).isEqualTo(WidgetLogic.LOW_MGDL)
        assertThat(WidgetLowWarning.lowBlind(low).copy(bgMgdl = 60.0)).isEqualTo(low)
        assertThat(WidgetLowWarning.lowBlind(refresh)).isEqualTo(refresh)
        assertThat(WidgetLowWarning.lowBlind(refresh.copy(bgMgdl = null))).isEqualTo(refresh.copy(bgMgdl = null))
    }

    @Test
    fun `the disabled calculator pill's slot only explains, it is never a bolus slot`() {
        assertThat(WidgetBolusActivity.explainOnly(WidgetBolusActivity.SLOT_EXPLAIN)).isTrue()
        assertThat(WidgetBolusActivity.explainOnly(WidgetBolusActivity.SLOT_EXPLAIN_CALC)).isTrue()
        assertThat(WidgetBolusActivity.explainOnly(1)).isFalse()
        assertThat(WidgetBolusActivity.explainOnly(2)).isFalse()
    }

    // ------------------------------------------------------------------------------------------- the real WidgetWizard

    private val context: Context = mock {
        on { getString(R.string.kusi_widget_low_title, "3,3") } doReturn "Glukose tief: 3,3."
        on { getString(R.string.kusi_widget_very_low_title, "2,8") } doReturn "Glukose sehr tief: 2,8."
        on { getString(R.string.kusi_widget_very_low_title, "3,3") } doReturn "Glukose sehr tief: 3,3."
        on { getString(R.string.kusi_widget_low_body) } doReturn "Der Rechner berücksichtigt das."
    }

    /**
     * The real WidgetWizard on mocked AAPS state: pump ready, loop closed, nothing queued, a profile. [arrow] = the
     * reading's own arrow, [overviewArrow] = the overview's (bucketed) arrow, null while there is none
     */
    private fun wizard(
        bg: Double?, ageMs: Long = min, arrow: TrendArrow = TrendArrow.FLAT, mode: RM.Mode = RM.Mode.CLOSED_LOOP, queue: Boolean = false, pumpReady: Boolean = true,
        overviewArrow: TrendArrow? = null
    ): WidgetWizard {
        val config: Config = mock { on { APS } doReturn true; on { appInitialized } doReturn true }
        val pump: PumpWithConcentration = mock { on { isInitialized() } doReturn pumpReady; on { isSuspended() } doReturn false }
        val activePlugin: ActivePlugin = mock { on { activePump } doReturn pump }
        val loop: Loop = mock()
        loop.stub { onBlocking { runningMode() } doReturn mode }
        val commandQueue: CommandQueue = mock { on { bolusInQueue() } doReturn queue }
        val lastBgData: LastBgData = mock()
        whenever(lastBgData.lastBg()).thenReturn(bg?.let { InMemoryGlucoseValue(timestamp = now - ageMs, value = it, trendArrow = arrow) })
        val dateUtil: DateUtil = mock { on { now() } doReturn now }
        val profileFunction: ProfileFunction = mock { on { getUnits() } doReturn GlucoseUnit.MMOL }
        profileFunction.stub { onBlocking { getProfile() } doReturn mock<EffectiveProfile>() }
        val ads: AutosensDataStore = mock()
        val iobCobCalculator: IobCobCalculator = mock { on { this.ads } doReturn ads }
        val trendCalculator: TrendCalculator = mock { on { getTrendArrow(ads) } doReturn overviewArrow }
        return WidgetWizard(context, mock<AAPSLogger>(), config, profileFunction, activePlugin, loop, commandQueue, lastBgData, dateUtil, trendCalculator, iobCobCalculator)
    }

    @Test
    fun `the real WidgetWizard - a low opens the wizard with the warning, the quick bolus stays locked`() = runTest {
        val w = wizard(60.0)
        assertThat(w.quickBolusBlock()).isEqualTo(Block.LOW)
        assertThat(w.calculatorBlock()).isNull()
        assertThat(w.block()).isNull()
        // nothing refuses: the tap arms, the main activity opens the stock wizard (its BOLUS authorization and confirm)
        assertThat(w.refusal()).isNull()
        assertThat(w.lowWarning(context)).isEqualTo("Glukose tief: 3,3. Der Rechner berücksichtigt das.")
        val urgent = wizard(50.0, arrow = TrendArrow.SINGLE_DOWN)
        assertThat(urgent.calculatorBlock()).isNull()
        assertThat(urgent.refusal()).isNull()
        assertThat(urgent.lowWarning(context)).isEqualTo("Glukose sehr tief: 2,8. Der Rechner berücksichtigt das.")
        // in range: no warning
        assertThat(wizard(117.0).lowWarning(context)).isNull()
    }

    @Test
    fun `the real WidgetWizard - the toast names the low by the arrow the widget shows`() = runTest {
        // the widget's pill uses the overview's arrow (KusiWidget.updateBg, WidgetLogic.trendArrow); the toast the same one
        assertThat(wizard(60.0, arrow = TrendArrow.FLAT, overviewArrow = TrendArrow.DOUBLE_DOWN).lowWarning(context))
            .isEqualTo("Glukose sehr tief: 3,3. Der Rechner berücksichtigt das.")
        assertThat(wizard(60.0, arrow = TrendArrow.DOUBLE_DOWN, overviewArrow = TrendArrow.FLAT).lowWarning(context))
            .isEqualTo("Glukose tief: 3,3. Der Rechner berücksichtigt das.")
        // no overview arrow yet: the reading's own, as the widget
        assertThat(wizard(60.0, arrow = TrendArrow.DOUBLE_DOWN).lowWarning(context))
            .isEqualTo("Glukose sehr tief: 3,3. Der Rechner berücksichtigt das.")
        // the same kind as the pill's WidgetLowWarning.kind on the shown arrow
        for (overview in listOf<TrendArrow?>(null) + TrendArrow.entries) for (own in TrendArrow.entries) {
            val shown = WidgetLogic.trendArrow(overview, own)
            val kind = WidgetLowWarning.kind(60.0, now - min, now, shown)
            val expected = if (kind == Kind.URGENT_LOW) "Glukose sehr tief: 3,3. Der Rechner berücksichtigt das." else "Glukose tief: 3,3. Der Rechner berücksichtigt das."
            assertWithMessage("overview $overview, own $own").that(wizard(60.0, arrow = own, overviewArrow = overview).lowWarning(context)).isEqualTo(expected)
        }
    }

    @Test
    fun `the real WidgetWizard - every other lock still refuses in a low`() = runTest {
        whenever(context.getString(any<Int>())).thenReturn("reason")
        whenever(context.getString(any<Int>(), anyVararg<Any>())).thenReturn("not opened")
        for ((w, block) in listOf(
            wizard(60.0, ageMs = 13 * min) to Block.STALE,
            wizard(60.0, mode = RM.Mode.SUSPENDED_BY_USER) to Block.SUSPENDED,
            wizard(60.0, mode = RM.Mode.DISCONNECTED_PUMP) to Block.SUSPENDED,
            wizard(60.0, mode = RM.Mode.SUPER_BOLUS) to Block.SUSPENDED,
            wizard(60.0, queue = true) to Block.BOLUS_RUNNING,
            wizard(60.0, pumpReady = false) to Block.PUMP_NOT_READY,
            wizard(null) to Block.NO_BG
        )) {
            assertThat(w.calculatorBlock()).isEqualTo(block)
            assertThat(w.refusal()).isNotNull()
        }
        // a stale low: locked as old data, and no low warning
        assertThat(wizard(60.0, ageMs = 13 * min).lowWarning(context)).isNull()
    }
}
