package app.aaps.wear.kusi.confirm

import android.app.Application
import app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs
import app.aaps.kusi.confirmcore.KusiConfirmDetails
import app.aaps.kusi.confirmcore.KusiConfirmWarning
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** KUSI: watch confirm screen. Port of the 3.4.2.6 kusi ConfirmScreenTest (the texts; German, as on a watch set to German). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "de-rDE-w225dp-h225dp-round-xhdpi")
class KusiConfirmTextTest {

    private val text get() = KusiConfirmText(RuntimeEnvironment.getApplication())

    @Test
    @Config(sdk = [34], application = Application::class, qualifiers = "de-rCH-w225dp-h225dp-round-xhdpi")
    fun `a Swiss watch writes the comma too, and IE (KUSI WA11, IF05)`() {
        // the platform's de-CH writes "0.5"; the kusi watch screens write the comma in German, like the phone's
        assertThat(text.insulin(0.5)).isEqualTo("0,5")
        assertThat(text.insulin(1.25)).isEqualTo("1,25")
        assertThat(text.glucoseDelta(-22.5, unitsMgdl = false)).startsWith("−1,2")
        assertThat(RuntimeEnvironment.getApplication().getString(app.aaps.wear.R.string.kusi_confirm_insulin, "0,5")).isEqualTo("0,5\u00A0IE")
    }

    @Test fun `insulin is shown exactly, never rounded away`() {
        assertThat(text.insulin(0.5)).isEqualTo("0,5")
        assertThat(text.insulin(0.05)).isEqualTo("0,05")
        assertThat(text.insulin(1.25)).isEqualTo("1,25")
        assertThat(text.insulin(0.025)).isEqualTo("0,025")
        assertThat(text.insulin(3.0)).isEqualTo("3,0")
    }

    @Test fun `glucose changes carry sign and unit in both units`() {
        assertThat(text.glucoseDelta(-22.5, unitsMgdl = false)).isEqualTo("−1,2 mmol/L")
        assertThat(text.glucoseDelta(56.25, unitsMgdl = true)).isEqualTo("+56 mg/dL")
        assertThat(text.glucoseDelta(-0.1, unitsMgdl = true)).isEqualTo("0 mg/dL")
    }

    @Test fun `every warning has a word, unknown codes too`() {
        assertThat(text.warningWord(KusiConfirmWarning(KusiConfirmWarning.W_BG_LOW))).isEqualTo("TIEF")
        assertThat(text.warningWord(KusiConfirmWarning(KusiConfirmWarning.W_BG_FALLING, value = -12.0))).isEqualTo("FÄLLT SCHNELL")
        assertThat(text.warningWord(KusiConfirmWarning("something_new"))).isEqualTo("HINWEIS")
    }

    @Test fun `with carbs the covered carbs come first and the insulin-only drop last`() {
        val d = KusiConfirmDetails(
            kind = KusiConfirmInputs.KIND_BOLUS, insulin = 3.85, carbs = 45, unitsMgdl = false,
            bgEffectMgdl = -173.25, carbsCovered = 50.05, iobNow = 1.2, iobAfter = 5.05, cobNow = 0.0, cobAfter = 45.0
        )
        val rows = text.effectRows(d)
        assertThat(rows.map { it.label }).containsExactly("Deckt KH", "IOB", "Insulin allein", "COB").inOrder()
        // more than the carbs: not "≈ 50 von 45 g", which reads like an error
        assertThat(rows[0].value).isEqualTo("≈ 50 g für 45 g")
        assertThat(rows[0].emphasis).isEqualTo(KusiConfirmText.Emphasis.PRIMARY)
        assertThat(rows[1].emphasis).isEqualTo(KusiConfirmText.Emphasis.SECONDARY)
        assertThat(rows[2].value).isEqualTo("≈ −9,6 mmol/L")
        assertThat(rows[2].quiet).isTrue()
        // up to the carbs: "von"
        assertThat(text.effectRows(d.copy(carbsCovered = 39.0))[0].value).isEqualTo("≈ 39 von 45 g")
    }

    @Test fun `the wizard shows no IOB row of its own, the stock page has New IOB`() {
        // basal IOB excluded from the wizard: stock "New IOB" = bolus IOB + dose, ours would be bolus + basal IOB + dose
        val wizard = KusiConfirmDetails(
            kind = KusiConfirmInputs.KIND_WIZARD, insulin = 2.0, carbs = 30, unitsMgdl = false,
            bgEffectMgdl = -90.0, carbsCovered = 26.0, iobNow = 0.4, iobAfter = 2.4, cobNow = 5.0, cobAfter = 35.0
        )
        assertThat(text.effectRows(wizard).map { it.label }).containsExactly("Deckt KH", "Insulin allein", "COB").inOrder()
        // a plain bolus keeps it
        assertThat(text.effectRows(wizard.copy(kind = KusiConfirmInputs.KIND_BOLUS)).map { it.label }).containsExactly("Deckt KH", "IOB", "Insulin allein", "COB").inOrder()
    }

    @Test fun `the wizard's covered carbs are never compared with its carbs`() {
        // the wizard's dose nets correction, IOB, COB, trend and %: "≈ 29 von 45 g" would read as too little and invite a top-up
        val d = KusiConfirmDetails(kind = KusiConfirmInputs.KIND_WIZARD, insulin = 2.25, carbs = 45, unitsMgdl = false, carbsCovered = 29.25, bgEffectMgdl = -101.25)
        assertThat(text.effectRows(d)[0].label to text.effectRows(d)[0].value).isEqualTo("Deckt KH" to "≈ 29,2 g")
        assertThat(text.effectRows(d.copy(carbsCovered = 50.05))[0].value).isEqualTo("≈ 50 g")
    }

    @Test fun `durations are estimates without false precision`() {
        assertThat(text.duration(20)).isEqualTo("≈ 20 s")
        assertThat(text.duration(23)).isEqualTo("≈ 25 s")
        assertThat(text.duration(2)).isEqualTo("≈ 5 s")
        assertThat(text.duration(60)).isEqualTo("≈ 1 min")
        assertThat(text.duration(154)).isEqualTo("≈ 2½ min")
        assertThat(text.duration(180)).isEqualTo("≈ 3 min")
    }

    @Test fun `the quick wizard's carb delay and extended carbs are named`() {
        val d = KusiConfirmDetails(
            kind = KusiConfirmInputs.KIND_WIZARD, insulin = 3.85, carbs = 45, carbsDelayMin = 15, carbsAlarm = true,
            eCarbs = 20, eCarbsDurationH = 2, eCarbsOffsetMin = 30
        )
        assertThat(text.carbsTiming(d)).isEqualTo("in 15 min · mit Alarm")
        assertThat(text.eCarbsLines(d)).isEqualTo("+ 20 g verzögert" to "über 2 Std, ab in 30 min")
        assertThat(text.eCarbsLines(d.copy(eCarbsOffsetMin = 0))!!.second).isEqualTo("über 2 Std, ab jetzt")
        val plain = d.copy(carbsDelayMin = null, carbsAlarm = false, eCarbs = null)
        assertThat(text.carbsTiming(plain)).isNull()
        assertThat(text.eCarbsLines(plain)).isNull()
    }

    @Test fun `low and falling are one chip, counted once`() {
        val d = KusiConfirmDetails(
            kind = KusiConfirmInputs.KIND_BOLUS, insulin = 1.0, unitsMgdl = false, arrow = "↘",
            warnings = listOf(
                KusiConfirmWarning(KusiConfirmWarning.W_BG_LOW, KusiConfirmWarning.LEVEL_DANGER, 65.0),
                KusiConfirmWarning(KusiConfirmWarning.W_BG_FALLING, KusiConfirmWarning.LEVEL_CAUTION, -7.0),
                KusiConfirmWarning(KusiConfirmWarning.W_RECENT_BOLUS, KusiConfirmWarning.LEVEL_CAUTION, 6.0, 1.0)
            )
        )
        val shown = text.shownWarnings(d)
        assertThat(shown.map { it.code }).containsExactly(KusiConfirmWarning.W_LOW_FALLING, KusiConfirmWarning.W_RECENT_BOLUS).inOrder()
        assertThat(shown[0].level).isEqualTo(KusiConfirmWarning.LEVEL_DANGER)
        assertThat(text.warningWord(shown[0])).isEqualTo("TIEF · FÄLLT")
        assertThat(text.warningDetail(d, shown[0])).isEqualTo("BZ 3,6 mmol/L\n−0,4 mmol/L in 5 min")
        assertThat(text.warningWord(shown[1])).isEqualTo("NACH BOLUS")
        assertThat(text.warningDetail(d, shown[1])).isEqualTo("1,0 IE · vor 6 min") // KUSI IF05
        assertThat(text.warningsHeader(shown)).isEqualTo("2 WARNUNGEN")
        assertThat(text.warningsHeader(shown.take(1))).isNull()
        // one of them alone stays as it is
        assertThat(text.shownWarnings(d.copy(warnings = d.warnings.drop(1))).map { it.code })
            .containsExactly(KusiConfirmWarning.W_BG_FALLING, KusiConfirmWarning.W_RECENT_BOLUS).inOrder()
    }

    @Test fun `every estimate carries the approx sign, the plain sums do not`() {
        val d = KusiConfirmDetails(
            kind = KusiConfirmInputs.KIND_BOLUS, insulin = 0.5, unitsMgdl = false, bgEffectMgdl = -22.5, carbsCovered = 6.5, iobNow = 1.2, iobAfter = 1.7,
            deliverySeconds = 20, insulinPeakMin = 55, lastBolusMinAgo = 42, lastBolusAmount = 1.5, isfMgdl = 45.0, ic = 13.0
        )
        assertThat(text.effectRows(d).map { it.label to it.value }).containsExactly(
            "Senkt BZ" to "≈ −1,2 mmol/L", "IOB" to "1,20 → 1,70 IE", "Deckt KH" to "≈ 6,5 g"
        ).inOrder()
        assertThat(text.timingRows(d).map { it.label to it.value }).containsExactly(
            "Abgabe dauert" to "≈ 20 s", "Wirkgipfel in" to "≈ 55 min", "Letzter Bolus vor" to "42 min · 1,5 IE"
        ).inOrder()
        assertThat(text.sourceLine(d)).isEqualTo("Profil: ISF 2,5 · IC 13")
    }

    @Test fun `carbs alone raise BG and never show an insulin need`() {
        val d = KusiConfirmDetails(kind = KusiConfirmInputs.KIND_CARBS, carbs = 20, unitsMgdl = false, bgEffectMgdl = 69.2, cobNow = 12.0, cobAfter = 32.0)
        assertThat(text.effectRows(d).map { it.label }).containsExactly("Hebt BZ", "COB").inOrder()
        // extended carbs raise BG over their duration
        val e = KusiConfirmDetails(kind = KusiConfirmInputs.KIND_ECARBS, carbs = 30, unitsMgdl = false, bgEffectMgdl = 103.8, carbsDurationH = 3)
        assertThat(text.effectRows(e).single().label).isEqualTo("Hebt BZ über 3 Std")
    }

    @Test fun `warning details never break inside a number`() {
        val d = KusiConfirmDetails(kind = KusiConfirmInputs.KIND_BOLUS, insulin = 1.0, unitsMgdl = false, arrow = "↓")
        // the change carries its unit (never read as U); it may wrap only before "in"
        assertThat(text.warningDetail(d, KusiConfirmWarning(KusiConfirmWarning.W_BG_FALLING, value = -12.0))).isEqualTo("−0,7 mmol/L in 5 min")
        assertThat(text.warningDetail(d.copy(unitsMgdl = true), KusiConfirmWarning(KusiConfirmWarning.W_BG_FALLING, value = -12.0))).isEqualTo("−12 mg/dL in 5 min")
        // details start with a capital
        assertThat(text.warningDetail(d, KusiConfirmWarning(KusiConfirmWarning.W_BG_STALE, value = 18.0))).isEqualTo("Letzter BZ vor 18 min")
        assertThat(text.warningDetail(d, KusiConfirmWarning(KusiConfirmWarning.W_CONSTRAINT, value = 6.0))).isEqualTo("Angefragt 6,0 IE") // KUSI IF05
    }

    @Test fun `a calm bolus end to end, from the phone's values`() {
        val i = KusiConfirmInputs(
            bolusId = 1L, kind = KusiConfirmInputs.KIND_BOLUS, insulin = 0.5, unitsMgdl = false, now = 1_700_000_000_000L,
            bgMgdl = 115.0, bgTimestamp = 1_700_000_000_000L - 120_000L, isfMgdl = 45.0, ic = 13.0, iobNow = 1.2, secondsPerUnit = 40.0
        )
        val d = KusiConfirm.details(i, null)
        assertThat(text.shownWarnings(d)).isEmpty()
        assertThat(text.effectRows(d).first().value).isEqualTo("≈ −1,2 mmol/L")
        assertThat(text.timingRows(d).first().value).isEqualTo("≈ 20 s")
    }
}
