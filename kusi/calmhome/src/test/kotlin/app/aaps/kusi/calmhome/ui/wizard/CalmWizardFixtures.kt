package app.aaps.kusi.calmhome.ui.wizard

import android.content.Context
import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.model.CurveMark
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.DeviceLife
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.calmhome.model.insulin.QuickAmountRules
import app.aaps.kusi.calmhome.model.wizard.BolusWizardReference
import app.aaps.kusi.calmhome.ui.CalmFixtures
import app.aaps.kusi.calmhome.ui.insulin.RenderInsulinBackend
import app.aaps.kusi.calmhome.ui.insulin.RenderWizard
import app.aaps.ui.compose.wizardDialog.WizardDialogUiState
import java.util.Locale
import kotlin.math.sin

/**
 * The calm wizard prototype's synthetic moments (the insulin flow's story: 7,4 ↗, 1,25 active, 30 g active, a 1,00
 * bolus 42 min ago) and the stock calculator's state for them from [RenderInsulinBackend] (picture arithmetic, never a
 * dose).
 */
internal object CalmWizardFixtures {

    const val MIN = 60_000L
    const val H = 60 * MIN

    data class Story(
        val bg: Double = 7.4,
        val trend: TrendArrow = TrendArrow.FORTY_FIVE_UP,
        val delta: Double = 0.2,
        val bolusIob: Double = 0.90,
        val basalIob: Double = 0.35,
        val cob: Double = 30.0,
        val lastBolusAgeMin: Long = 42,
        /** B calm: the age of the newest reading (from 9 min the stock calculator has no glucose: `actualStatusBg` is null) */
        val bgAgeMin: Long = 1,
        /** B calm: the calculator's IOB box */
        val useIob: Boolean = true,
        /** B calm: the calculator's percentage */
        val percent: Int = 100
    )

    val calm = Story()
    val correction = Story(bg = 11.8, delta = 0.3, cob = 0.0, lastBolusAgeMin = 180)
    val limit = Story(bg = 9.6, delta = 0.2, bolusIob = 0.20, basalIob = 0.0, cob = 0.0, lastBolusAgeMin = 180)
    val low = Story(bg = 3.6, trend = TrendArrow.FORTY_FIVE_DOWN, delta = -0.2, bolusIob = 0.30, basalIob = 0.0, cob = 0.0, lastBolusAgeMin = 180)
    val fallingFast = Story(bg = 6.8, trend = TrendArrow.DOUBLE_DOWN, delta = -0.7)

    // B calm (CALM_WIZARD_SPEC.md §23.15)
    val oldGlucose = Story(bgAgeMin = 23)
    val percent80 = Story(percent = 80)
    val iobOff = Story(useIob = false)
    val negativeIob = Story(bolusIob = -0.40, basalIob = 0.0)

    /** a low arrives while the sheet is open: 4,4 before, 3,8 after (the IOB and COB of the calm story) */
    val lowWhileOpenBefore = Story(bg = 4.4, trend = TrendArrow.FORTY_FIVE_DOWN, delta = -0.3)
    val lowWhileOpenAfter = Story(bg = 3.8, trend = TrendArrow.FORTY_FIVE_DOWN, delta = -0.3)

    fun mmol(v: Double) = v * Constants.MMOLL_TO_MGDL

    fun input(s: Story, now: Long) = CalmInput(
        now = now,
        aps = true,
        mmol = true,
        bgMgdl = mmol(s.bg),
        bgTimestamp = now - s.bgAgeMin * MIN,
        trend = s.trend,
        deltaMgdl = mmol(s.delta),
        mode = RM.Mode.CLOSED_LOOP,
        lastLoopRun = now - MIN,
        iob = s.bolusIob + s.basalIob,
        cob = s.cob,
        profileBasal = 0.85,
        lastBolus = LastBolus(1.0, now - s.lastBolusAgeMin * MIN),
        patchPump = true,
        pod = DeviceLife.of(now - 44 * H, now, 48, 72),
        sensor = DeviceLife.of(now - 6 * 24 * H, now, 216, 240, ownLifeHours = 360),
        target = "5.5",
        hasPrediction = true,
        ttPresets = CalmFixtures.presets(Locale.GERMANY),
        profileTargetMgdl = mmol(5.5)
    )

    /** 3 h of readings ending at the story's glucose, the bolus 42 min ago (behind the sheet) */
    fun curve(s: Story, now: Long): CurveData {
        val end = now - s.bgAgeMin * MIN
        val readings = (0 until 36).map { k ->
            val x = k / 35.0
            CurvePoint(end - k * 5 * MIN, mmol(s.bg + 0.9 * sin(x * 9.0) - 0.6 * sin(x * 3.1) - s.delta * 2 * x))
        }.reversed()
        return CurveData(now = now, readings = readings, boluses = listOf(CurveMark(now - s.lastBolusAgeMin * MIN, 1.0)))
    }

    /** The stock calculator's state for [carbs] in [s] */
    fun wizard(context: Context, s: Story, carbs: Int, now: Long): WizardDialogUiState {
        val backend = RenderInsulinBackend(
            context = context, clock = now, bgMmol = s.bg, bolusIob = s.bolusIob, basalIob = s.basalIob, cob = s.cob,
            lastBgAt = now - MIN, newestBolus = 7L to now - s.lastBolusAgeMin * MIN
        )
        val w = backend.newWizard() as RenderWizard
        if (carbs > 0) w.updateCarbs(carbs)
        return w.state.value
    }

    /**
     * B calm: the stock calculator's state for [carbs] in [s] the way AAPS 4's BolusWizard makes it (§23.9, F-1): the
     * active insulin as a positive number, the percentage on the scaled parts only (#2561), the story's IOB box and
     * percentage, and no glucose once the newest reading is 9 min old. The render fake ([RenderInsulinBackend]) keeps
     * the 3.x convention for the 1611 and A renders; B goes through [bolusWizardLike]. Picture arithmetic, never a dose.
     */
    fun wizardB(context: Context, s: Story, carbs: Int, now: Long): WizardDialogUiState {
        val fresh = s.bgAgeMin < 9
        val base = wizard(context, s, carbs, now)
        return base.copy(
            useIOB = s.useIob, percentage = s.percent, hasBgData = fresh, bg = if (fresh) s.bg else 0.0, bgAgeMinutes = if (fresh) s.bgAgeMin.toInt() else 0
        ).bolusWizardLike(s.bolusIob, s.basalIob)
    }

    /** The phone's convention for a state (see [BolusWizardReference]) */
    fun WizardDialogUiState.bolusWizardLike(bolusIob: Double, basalIob: Double, positiveIobOnly: Boolean = false): WizardDialogUiState =
        BolusWizardReference.apply(this, bolusIob, basalIob, positiveIobOnly)

    /** Today's quick-amount state for [s]: the insulin chips are exactly these (X1) */
    fun quick(s: Story): QuickAmountRules.State = QuickAmountRules.state(
        availability = InsulinAvailability.Normal, needsFingerstick = false, deltaMgdl = mmol(s.delta), carbsTyped = false, vmInitialized = true,
        forcedRecordOnly = false, smbBeingDelivered = false, busy = false, anyAmountAllowed = true, maxBolus = 6.0
    ) { 0.05 }
}
