package app.aaps.kusi.calmhome.model.wizard

import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.util.TimeZone

/**
 * Build 1615, dosing review R11-1, R11-2, R11-6: the start values' rules, every boundary. A start value is the owner's own
 * setting, read by an exact match; these rules only ever withhold it (0 with the reason). Synthetic values only.
 */
class StartValueRulesTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L
    private val offered = QuickAmountRules.State.Offered(listOf(QuickAmountRules.Pill(0.5, 0.5, false), QuickAmountRules.Pill(1.0, 1.0, false)))

    /** A quiet afternoon: 7,0 mmol/L flat, 0,30 IE active, the last bolus 3 h ago, nothing else */
    private fun home(
        low: Boolean = false, availabilityNormal: Boolean = true, bg: Double? = 126.0, delta: Double? = 0.0, lastLowAt: Long? = null,
        iobKnown: Boolean = true, iob: Double = 0.30, iobBolus: Double? = 0.20, lastBolusAt: Long? = now - 180 * min, bolusOpen: Boolean = false,
        lastCarbsAt: Long? = now - 200 * min, carbsPending: Boolean = false, cobActive: Boolean = false, zeroTemp: Boolean = false,
        tt: Boolean = false, profile: Boolean = false, hour: Int = 14
    ) = StartValueRules.Home(
        now, hour, low, availabilityNormal, bg, delta, lastLowAt, iobKnown, iob, iobBolus, lastBolusAt, bolusOpen, lastCarbsAt, carbsPending,
        cobActive, zeroTemp, tt, profile
    )

    private fun facts(
        h: StartValueRules.Home = home(), notFresh: Boolean = false, quick: QuickAmountRules.State = offered, max: Double = 6.0, hard: Boolean = false,
        step: Double = 0.05, maxCarbs: Int = 100
    ) = StartValueRules.Facts(h, notFresh, quick, max, hard, step, maxCarbs)

    private fun ins(start: Double = 2.0, f: StartValueRules.Facts = facts()) = StartValueRules.insulin(start, f)
    private fun carbs(start: Int = 20, f: StartValueRules.Facts = facts()) = StartValueRules.carbs(start, f)
    private fun withheld(w: StartValueRules.Why) = StartValueRules.Result.Withheld(w)

    // ---- the settings: an exact match only (R11-6)

    @Test
    fun insulinSetting_isReadByAnExactMatchOnly() {
        assertThat(StartValueRules.INSULIN_CHOICES).containsExactly("0", "0.50", "1.00", "1.50", "2.00", "2.50", "3.00").inOrder()
        assertThat(StartValueRules.insulinStart("2.00")).isEqualTo(2.0)
        assertThat(StartValueRules.insulinStart("0.50")).isEqualTo(0.5)
        assertThat(StartValueRules.insulinStart("3.00")).isEqualTo(3.0)
        for (bad in listOf("2,00", "20", "2.0", "2", "abc", "", "5.00", "3.50", "-1.00", " 2.00", "0.5")) {
            assertWithMessage(bad).that(StartValueRules.insulinStart(bad)).isEqualTo(0.0)
        }
        assertThat(StartValueRules.insulinStart(null)).isEqualTo(0.0)
        assertThat(StartValueRules.insulinStart("0")).isEqualTo(0.0)
    }

    @Test
    fun carbsSetting_outsideZeroToSixty_isOff_neverClamped() {
        assertThat(StartValueRules.carbsStart(20)).isEqualTo(20)
        assertThat(StartValueRules.carbsStart(60)).isEqualTo(60)
        assertThat(StartValueRules.carbsStart(0)).isEqualTo(0)
        assertThat(StartValueRules.carbsStart(61)).isEqualTo(0)
        assertThat(StartValueRules.carbsStart(-5)).isEqualTo(0)
        assertThat(StartValueRules.carbsStart(null)).isEqualTo(0)
    }

    @Test
    fun noStartValue_isNone_onBothTabs() {
        assertThat(ins(0.0)).isEqualTo(StartValueRules.Result.None)
        assertThat(carbs(0)).isEqualTo(StartValueRules.Result.None)
        assertThat(StartValueRules.of(WizardMode.CARBS, SheetBStart(), facts())).isEqualTo(StartValueRules.Result.None)
        assertThat(StartValueRules.of(WizardMode.INSULIN, SheetBStart(), facts())).isEqualTo(StartValueRules.Result.None)
    }

    @Test
    fun quietAfternoon_appliesBoth() {
        assertThat(ins()).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(carbs()).isEqualTo(StartValueRules.Result.Apply(20.0))
        assertThat(StartValueRules.of(WizardMode.INSULIN, SheetBStart(20, 2.0), facts())).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(StartValueRules.of(WizardMode.CARBS, SheetBStart(20, 2.0), facts())).isEqualTo(StartValueRules.Result.Apply(20.0))
    }

    // ---- insulin, R11-1, in its order

    @Test
    fun insulin_lowAndOldGlucoseAndQuickOff_useTheSheetsOwnWords() {
        assertThat(ins(f = facts(home(low = true)))).isEqualTo(withheld(StartValueRules.Why.Low))
        assertThat(ins(f = facts(notFresh = true))).isEqualTo(withheld(StartValueRules.Why.GlucoseNotFresh))
        assertThat(ins(f = facts(quick = QuickAmountRules.State.Disabled(QuickAmountRules.Off.FallingFast))))
            .isEqualTo(withheld(StartValueRules.Why.Quick(QuickAmountRules.Off.FallingFast)))
        assertThat(ins(f = facts(quick = QuickAmountRules.State.Hidden))).isEqualTo(withheld(StartValueRules.Why.Quick(null)))
        for (w in listOf(StartValueRules.Why.Low, StartValueRules.Why.GlucoseNotFresh, StartValueRules.Why.Quick(null))) assertThat(w.ownWords).isFalse()
        // a low wins over everything after it
        assertThat(ins(f = facts(home(low = true, iob = 3.0, hour = 2), notFresh = true))).isEqualTo(withheld(StartValueRules.Why.Low))
    }

    @Test
    fun insulin_lowWithinTwoHours_119vs120min() {
        assertThat(ins(f = facts(home(lastLowAt = now - 119 * min)))).isEqualTo(withheld(StartValueRules.Why.LowBefore(119)))
        assertThat(ins(f = facts(home(lastLowAt = now - 120 * min)))).isEqualTo(StartValueRules.Result.Apply(2.0))
    }

    @Test
    fun insulin_below90_89vs90() {
        assertThat(ins(f = facts(home(bg = 89.0)))).isEqualTo(withheld(StartValueRules.Why.Below))
        assertThat(ins(f = facts(home(bg = 90.0)))).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(ins(f = facts(home(bg = null)))).isEqualTo(withheld(StartValueRules.Why.Below))
    }

    @Test
    fun insulin_falling_minus4_9vsMinus5_and_nearLow_minus1_9vsMinus2_at99vs100() {
        assertThat(ins(f = facts(home(delta = -4.9)))).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(ins(f = facts(home(delta = -5.0)))).isEqualTo(withheld(StartValueRules.Why.Falling))
        assertThat(ins(f = facts(home(bg = 99.0, delta = -1.9)))).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(ins(f = facts(home(bg = 99.0, delta = -2.0)))).isEqualTo(withheld(StartValueRules.Why.Falling))
        assertThat(ins(f = facts(home(bg = 100.0, delta = -2.0)))).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(ins(f = facts(home(bg = 100.0, delta = -4.9)))).isEqualTo(StartValueRules.Result.Apply(2.0))
    }

    @Test
    fun insulin_activeInsulin_0_99vs1_00_theLargerOfTotalAndBolus() {
        assertThat(ins(f = facts(home(iobKnown = false)))).isEqualTo(withheld(StartValueRules.Why.IobUnknown))
        assertThat(ins(f = facts(home(iob = 0.99, iobBolus = 0.5)))).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(ins(f = facts(home(iob = 1.00, iobBolus = 0.5)))).isEqualTo(withheld(StartValueRules.Why.Active(1.0)))
        // a negative basal IOB never hides a bolus: total 0,40 with 1,10 bolus IOB counts 1,10
        assertThat(ins(f = facts(home(iob = 0.40, iobBolus = 1.10)))).isEqualTo(withheld(StartValueRules.Why.Active(1.10)))
        assertThat(ins(f = facts(home(iob = 0.40, iobBolus = null)))).isEqualTo(StartValueRules.Result.Apply(2.0))
    }

    @Test
    fun insulin_bolusWithinTwoHours_119vs120_aFutureOneCounts_anOpenOneCounts() {
        assertThat(ins(f = facts(home(lastBolusAt = now - 119 * min)))).isEqualTo(withheld(StartValueRules.Why.RecentBolus(119)))
        assertThat(ins(f = facts(home(lastBolusAt = now - 120 * min)))).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(ins(f = facts(home(lastBolusAt = now + 5 * min)))).isEqualTo(withheld(StartValueRules.Why.RecentBolus(0)))
        assertThat(ins(f = facts(home(bolusOpen = true, lastBolusAt = null)))).isEqualTo(withheld(StartValueRules.Why.BolusOpen))
        assertThat(ins(f = facts(home(lastBolusAt = null)))).isEqualTo(StartValueRules.Result.Apply(2.0))
    }

    @Test
    fun insulin_carbs_119vs120_future_andActive() {
        assertThat(ins(f = facts(home(lastCarbsAt = now - 119 * min)))).isEqualTo(withheld(StartValueRules.Why.RecentCarbs(119)))
        assertThat(ins(f = facts(home(lastCarbsAt = now - 120 * min)))).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(ins(f = facts(home(carbsPending = true)))).isEqualTo(withheld(StartValueRules.Why.CarbsActive))
        assertThat(ins(f = facts(home(cobActive = true)))).isEqualTo(withheld(StartValueRules.Why.CarbsActive))
    }

    @Test
    fun insulin_zeroTempTargetProfile() {
        assertThat(ins(f = facts(home(zeroTemp = true)))).isEqualTo(withheld(StartValueRules.Why.ZeroTemp))
        assertThat(ins(f = facts(home(tt = true)))).isEqualTo(withheld(StartValueRules.Why.Target))
        assertThat(ins(f = facts(home(profile = true)))).isEqualTo(withheld(StartValueRules.Why.Profile))
    }

    @Test
    fun night_2259_2300_0559_0600_onBothTabs() {
        assertThat(ins(f = facts(home(hour = 22)))).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(ins(f = facts(home(hour = 23)))).isEqualTo(withheld(StartValueRules.Why.Night))
        assertThat(ins(f = facts(home(hour = 5)))).isEqualTo(withheld(StartValueRules.Why.Night))
        assertThat(ins(f = facts(home(hour = 6)))).isEqualTo(StartValueRules.Result.Apply(2.0))
        assertThat(carbs(f = facts(home(hour = 23)))).isEqualTo(withheld(StartValueRules.Why.Night))
        assertThat(carbs(f = facts(home(hour = 6)))).isEqualTo(StartValueRules.Result.Apply(20.0))
        // the minutes: 22:59 is hour 22, 23:00 hour 23, 05:59 hour 5, 06:00 hour 6
        val utc = TimeZone.getTimeZone("UTC")
        val day = 1_800_000_000_000L - 1_800_000_000_000L % 86_400_000L
        assertThat(StartValueRules.hourOf(day + (22 * 60 + 59) * min, utc)).isEqualTo(22)
        assertThat(StartValueRules.hourOf(day + 23 * 60 * min, utc)).isEqualTo(23)
        assertThat(StartValueRules.hourOf(day + (5 * 60 + 59) * min, utc)).isEqualTo(5)
        assertThat(StartValueRules.hourOf(day + 6 * 60 * min, utc)).isEqualTo(6)
        assertThat(StartValueRules.night(22)).isFalse()
        assertThat(StartValueRules.night(23)).isTrue()
        assertThat(StartValueRules.night(0)).isTrue()
        assertThat(StartValueRules.night(5)).isTrue()
        assertThat(StartValueRules.night(6)).isFalse()
    }

    @Test
    fun insulin_nearMax_0_8xMax_plusMinusOneStep() {
        // max 2,50: 0,8 × 2,50 = 2,00 → 2,00 withheld, 1,95 would be fine (not a choice, but the rule is the rule)
        assertThat(ins(2.0, facts(max = 2.5))).isEqualTo(withheld(StartValueRules.Why.NearMax(2.5, false)))
        assertThat(ins(1.95, facts(max = 2.5))).isEqualTo(StartValueRules.Result.Apply(1.95))
        assertThat(ins(2.05, facts(max = 2.5))).isEqualTo(withheld(StartValueRules.Why.NearMax(2.5, false)))
        assertThat(ins(2.0, facts(max = 2.5, hard = true))).isEqualTo(withheld(StartValueRules.Why.NearMax(2.5, true)))
        // above the max bolus: withheld, never clamped
        assertThat(ins(3.0, facts(max = 2.0))).isEqualTo(withheld(StartValueRules.Why.NearMax(2.0, false)))
    }

    @Test
    fun insulin_notOnThePumpStep() {
        assertThat(ins(1.5, facts(step = 0.5))).isEqualTo(StartValueRules.Result.Apply(1.5))
        assertThat(ins(1.5, facts(step = 1.0))).isEqualTo(withheld(StartValueRules.Why.NotOnStep(1.5)))
        for (v in listOf(0.5, 1.0, 1.5, 2.0, 2.5, 3.0)) for (step in listOf(0.025, 0.05, 0.1, 0.5)) {
            assertWithMessage("$v at $step").that(ins(v, facts(step = step))).isEqualTo(StartValueRules.Result.Apply(v))
        }
    }

    // ---- carbs, R11-2

    @Test
    fun carbs_inItsOrder() {
        assertThat(carbs(f = facts(home(low = true)))).isEqualTo(withheld(StartValueRules.Why.Low))
        assertThat(carbs(f = facts(notFresh = true))).isEqualTo(withheld(StartValueRules.Why.GlucoseNotFresh))
        assertThat(carbs(f = facts(home(availabilityNormal = false)))).isEqualTo(withheld(StartValueRules.Why.Dialogs))
        assertThat(carbs(f = facts(home(delta = -9.9)))).isEqualTo(StartValueRules.Result.Apply(20.0))
        assertThat(carbs(f = facts(home(delta = -10.0)))).isEqualTo(withheld(StartValueRules.Why.FallingFast))
        assertThat(carbs(f = facts(home(bolusOpen = true)))).isEqualTo(withheld(StartValueRules.Why.BolusOpen))
        assertThat(carbs(f = facts(home(lastBolusAt = now - 119 * min)))).isEqualTo(withheld(StartValueRules.Why.RecentBolus(119)))
        assertThat(carbs(f = facts(home(lastBolusAt = now - 120 * min)))).isEqualTo(StartValueRules.Result.Apply(20.0))
        assertThat(carbs(f = facts(home(lastCarbsAt = now - 119 * min)))).isEqualTo(withheld(StartValueRules.Why.RecentCarbs(119)))
        assertThat(carbs(f = facts(home(lastCarbsAt = now - 120 * min)))).isEqualTo(StartValueRules.Result.Apply(20.0))
        assertThat(carbs(f = facts(home(carbsPending = true)))).isEqualTo(withheld(StartValueRules.Why.CarbsActive))
        assertThat(carbs(f = facts(home(lastCarbsAt = now + 30 * min)))).isEqualTo(withheld(StartValueRules.Why.RecentCarbs(0)))
        // the carbs tab goes through the calculator: active insulin, a raised target, a falling trend above -10 do not withhold it
        assertThat(carbs(f = facts(home(iob = 2.4, delta = -6.0, tt = true, profile = true, cobActive = true)))).isEqualTo(StartValueRules.Result.Apply(20.0))
    }

    @Test
    fun carbs_aboveMaxCarbs_isWithheld_neverClamped() {
        assertThat(carbs(40, facts(maxCarbs = 40))).isEqualTo(StartValueRules.Result.Apply(40.0))
        assertThat(carbs(41, facts(maxCarbs = 40))).isEqualTo(withheld(StartValueRules.Why.AboveMaxCarbs(40)))
        assertThat(carbs(20, facts(maxCarbs = 0))).isEqualTo(withheld(StartValueRules.Why.AboveMaxCarbs(0)))
    }

    @Test
    fun theThresholds_areTheReviewedOnes() {
        assertThat(StartValueRules.RECENT_MS).isEqualTo(120 * min)
        assertThat(StartValueRules.IOB_MAX_U).isEqualTo(1.0)
        assertThat(StartValueRules.BELOW_MGDL).isEqualTo(90.0)
        assertThat(StartValueRules.FALLING_MGDL).isEqualTo(-5.0)
        assertThat(StartValueRules.FALLING_FAST_MGDL).isEqualTo(-10.0)
        assertThat(StartValueRules.NEAR_MAX_FRACTION).isEqualTo(0.8)
        assertThat(StartValueRules.APPLY_WINDOW_MS).isEqualTo(2_000L)
        assertThat(StartValueRules.TAP_AFTER_OPEN_MS).isEqualTo(1_420L)
        assertThat(StartValueRules.TAP_AFTER_SHOWN_MS).isEqualTo(SheetBDock.ROLE_LOCK_MS)
        assertThat(StartValueRules.CARBS_MAX_G).isEqualTo(60)
    }
}
