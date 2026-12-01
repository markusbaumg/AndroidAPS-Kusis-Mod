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
        val lastBolusAgeMin: Long = 42
    )

    val calm = Story()
    val correction = Story(bg = 11.8, delta = 0.3, cob = 0.0, lastBolusAgeMin = 180)
    val limit = Story(bg = 9.6, delta = 0.2, bolusIob = 0.20, basalIob = 0.0, cob = 0.0, lastBolusAgeMin = 180)
    val low = Story(bg = 3.6, trend = TrendArrow.FORTY_FIVE_DOWN, delta = -0.2, bolusIob = 0.30, basalIob = 0.0, cob = 0.0, lastBolusAgeMin = 180)
    val fallingFast = Story(bg = 6.8, trend = TrendArrow.DOUBLE_DOWN, delta = -0.7)

    fun mmol(v: Double) = v * Constants.MMOLL_TO_MGDL

    fun input(s: Story, now: Long) = CalmInput(
        now = now,
        aps = true,
        mmol = true,
        bgMgdl = mmol(s.bg),
        bgTimestamp = now - MIN,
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
        val end = now - MIN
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

    /** Today's quick-amount state for [s]: the insulin chips are exactly these (X1) */
    fun quick(s: Story): QuickAmountRules.State = QuickAmountRules.state(
        availability = InsulinAvailability.Normal, needsFingerstick = false, deltaMgdl = mmol(s.delta), carbsTyped = false, vmInitialized = true,
        forcedRecordOnly = false, smbBeingDelivered = false, busy = false, anyAmountAllowed = true, maxBolus = 6.0
    ) { 0.05 }
}
