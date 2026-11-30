package app.aaps.wear.kusi.confirm

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs
import app.aaps.kusi.confirmcore.KusiConfirmWarning
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * KUSI: watch confirm screen. The values are shown only for the confirm they were read for, the wizard's estimate
 * follows the dose on screen, and the confirm itself is the stock one.
 */
class KusiConfirmMatchTest {

    private val bolus = KusiConfirmInputs(bolusId = 42L, kind = KusiConfirmInputs.KIND_BOLUS, insulin = 1.0, carbs = 10, isfMgdl = 45.0, ic = 13.0, iobNow = 1.2, now = 1L)
    private val wizardDetail = EventData.WizardDetail(
        totalInsulin = 2.0, unclampedInsulin = 2.0, carbs = 30, insulinFromBG = 0.0, insulinFromTrend = 0.0, insulinFromCOB = 0.0,
        insulinFromCarbs = 2.0, insulinFromBolusIOB = 0.0, insulinFromBasalIOB = 0.0, includeBolusIOB = true, includeBasalIOB = true,
        percentageCorrection = 100, cob = 0.0, tempTargetLabel = null, ic = 15.0, sens = 2.5, maxBolus = 10.0, bolusStep = 0.1
    )
    private val wizard = KusiConfirmInputs(bolusId = 77L, kind = KusiConfirmInputs.KIND_WIZARD, insulin = 2.0, carbs = 30, isfMgdl = 45.0, ic = 15.0, iobNow = 0.5, maxBolus = 10.0, now = 1L)

    private fun key(e: EventData) = e.serialize()

    @Test
    fun `the values belong to the confirm with their bolusId and kind`() {
        assertThat(KusiConfirm.matching(bolus, key(EventData.ActionBolusConfirmed(42L)), null)).isEqualTo(bolus)
        val carbs = bolus.copy(kind = KusiConfirmInputs.KIND_CARBS, insulin = 0.0)
        assertThat(KusiConfirm.matching(carbs, key(EventData.ActionBolusConfirmed(42L)), null)).isEqualTo(carbs)
        val eCarbs = bolus.copy(kind = KusiConfirmInputs.KIND_ECARBS, insulin = 0.0)
        assertThat(KusiConfirm.matching(eCarbs, key(EventData.ActionECarbsConfirmed(42L)), null)).isEqualTo(eCarbs)
        assertThat(KusiConfirm.matching(wizard, key(EventData.ActionWizardConfirmed(77L)), wizardDetail)).isEqualTo(wizard)
    }

    @Test
    fun `values of another confirm, kind or wizard result are not shown`() {
        assertThat(KusiConfirm.matching(bolus, key(EventData.ActionBolusConfirmed(43L)), null)).isNull()
        assertThat(KusiConfirm.matching(bolus, key(EventData.ActionECarbsConfirmed(42L)), null)).isNull()
        assertThat(KusiConfirm.matching(bolus, key(EventData.ActionTempTargetConfirmed(42L)), null)).isNull()
        assertThat(KusiConfirm.matching(bolus, key(EventData.ActionWizardConfirmed(42L)), wizardDetail)).isNull()
        assertThat(KusiConfirm.matching(bolus, key(EventData.ActionBolusConfirmed(42L)), wizardDetail)).isNull()
        assertThat(KusiConfirm.matching(wizard, key(EventData.ActionWizardConfirmed(78L)), wizardDetail)).isNull()
        assertThat(KusiConfirm.matching(wizard, key(EventData.ActionWizardConfirmed(77L)), null)).isNull()
        assertThat(KusiConfirm.matching(wizard, key(EventData.ActionWizardConfirmed(77L)), wizardDetail.copy(unclampedInsulin = 2.1))).isNull()
        assertThat(KusiConfirm.matching(wizard, key(EventData.ActionWizardConfirmed(77L)), wizardDetail.copy(carbs = 40))).isNull()
        // an error screen, no command, garbage, no values
        assertThat(KusiConfirm.matching(bolus, key(EventData.Error(1L)), null)).isNull()
        assertThat(KusiConfirm.matching(bolus, "", null)).isNull()
        assertThat(KusiConfirm.matching(bolus, "{not json", null)).isNull()
        assertThat(KusiConfirm.matching(null, key(EventData.ActionBolusConfirmed(42L)), null)).isNull()
    }

    @Test
    fun `the wizard's estimate follows the corrected dose on screen`() {
        val base = KusiConfirm.details(wizard, 2.0)
        assertThat(base.bgEffectMgdl!!).isWithin(1e-9).of(-90.0)
        assertThat(base.iobAfter!!).isWithin(1e-9).of(2.5)
        val more = KusiConfirm.details(wizard, 2.5)
        assertThat(more.insulin).isEqualTo(2.5)
        assertThat(more.bgEffectMgdl!!).isWithin(1e-9).of(-112.5)
        assertThat(more.carbsCovered!!).isWithin(1e-9).of(37.5)
        assertThat(more.iobAfter!!).isWithin(1e-9).of(3.0)
        // corrected to nothing: no insulin effect and no dosing warnings, the carbs' rise instead
        val none = KusiConfirm.details(wizard, 0.0)
        assertThat(none.iobAfter).isNull()
        assertThat(none.bgEffectMgdl!!).isWithin(1e-9).of(30 * 45.0 / 15.0)
        // close to the max bolus after a correction up
        assertThat(KusiConfirm.details(wizard, 8.0).warnings.map { it.code }).contains(KusiConfirmWarning.W_NEAR_MAX_BOLUS)
        // the other confirms keep their amount
        assertThat(KusiConfirm.details(bolus, 5.0).insulin).isEqualTo(1.0)
    }

    @Test
    fun `the values travel as an intent extra and a bad extra gives none`() {
        assertThat(KusiConfirm.decode(KusiConfirm.encode(bolus))).isEqualTo(bolus)
        assertThat(KusiConfirm.decode(null)).isNull()
        assertThat(KusiConfirm.decode("")).isNull()
        assertThat(KusiConfirm.decode("{not json")).isNull()
    }

    @Test
    fun `the confirm screen hooks are marked and the confirm sends what stock sends`() {
        val root = File("src/main/kotlin/app/aaps/wear").absoluteFile
        val accept = File(root, "interaction/actions/AcceptActivity.kt").readText()
        assertThat(accept).contains(
            "val kusi = app.aaps.wear.kusi.confirm.KusiConfirm.matching(app.aaps.wear.kusi.confirm.KusiConfirm.decode(extras?.getString(app.aaps.wear.kusi.confirm.KusiConfirm.KEY_INPUTS)), actionKey, wizardDetail) // KUSI"
        )
        assertThat(accept).contains("if (kusi != null) app.aaps.wear.kusi.confirm.KusiConfirmSections(app.aaps.wear.kusi.confirm.KusiConfirm.details(kusi, null)) // KUSI")
        assertThat(accept).contains("kusiExtra(adjustedTotal) // KUSI")
        // r8: page dots and curved title never on a line (layout only)
        assertThat(accept).contains("padding(bottom = app.aaps.wear.kusi.confirm.kusiPageDotsClearance(page, isError))) { // KUSI")
        assertThat(accept).contains("} // KUSI: watch confirm screen (page dots never on a line)")
        assertThat(accept).contains(".padding(top = app.aaps.wear.kusi.confirm.kusiCurvedTitleClearance(curvedTitle != null)) // KUSI")
        assertThat(accept).contains("kusiTop = app.aaps.wear.kusi.confirm.kusiConfirmTop(kusi?.let { app.aaps.wear.kusi.confirm.KusiConfirm.details(it, adjustedTotal) }), // KUSI")
        // r8 review: the calculation card's rows inside the round screen (layout only), 4 marked lines
        assertThat(Regex(Regex.escape("app.aaps.wear.kusi.kusiRoundRowInset()") + ".*// KUSI: watch confirm screen \\(rows inside the round screen\\)").findAll(accept).count()).isEqualTo(4)
        // the stock confirm: the actionKey (bolusId) or the wizard's id with its correction, nothing from the values
        val confirm = accept.substringAfter("private fun confirm(correctionU: Double = 0.0) {").substringBefore("\n    }\n")
        assertThat(confirm).contains("EventData.ActionWizardConfirmed(wizardBolusId!!, correctionU).serialize()")
        assertThat(confirm).contains("else actionKey")
        assertThat(confirm).doesNotContain("kusi")
        assertThat(accept).contains("onConfirm = { confirmationSent = true; confirm(correctionU) },")
        val handler = File(root, "comm/DataHandlerWear.kt").readText()
        assertThat(handler).contains(
            "it.kusiConfirm?.let { k -> bundle.putString(app.aaps.wear.kusi.confirm.KusiConfirm.KEY_INPUTS, app.aaps.wear.kusi.confirm.KusiConfirm.encode(k)) } // KUSI"
        )
        assertThat(handler).contains("bundle.putString(DataLayerListenerServiceWear.KEY_ACTION_DATA, it.returnCommand?.serialize())")
    }
}
