package app.aaps.core.nssdk.localmodel.clientcontrol

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

/**
 * KUSI: insulin flow. The 4 display-only fields on [BolusPreview] (offeredInsulin, requestedInsulin, offeredCarbs,
 * recordOnly) must not change the wire for anyone who does not set them, and must work across versions: phone and a
 * client (or an older master) are not always updated together.
 *
 * The receiver encodes and the round trip decodes with `Json { ignoreUnknownKeys = true }` (encodeDefaults off).
 */
class BolusPreviewKusiWireTest {

    private val json = Json { ignoreUnknownKeys = true }

    /** The shape of [BolusPreview] before the hooks, as an older client or master has it. */
    @Serializable
    private data class LegacyBolusPreview(
        val bolusId: Long,
        val lines: List<ConfirmationLineDto> = emptyList(),
        val advisorApplies: Boolean = false,
        val advisorLines: List<ConfirmationLineDto> = emptyList(),
        val wizardDetail: WizardDetailDto? = null,
    )

    private val lines = listOf(ConfirmationLineDto("BOLUS", "Bolus: 1.00 U"), ConfirmationLineDto("CARBS", "Carbs: 10 g"))
    private val detail = WizardDetailDto(
        totalInsulin = 1.0, carbs = 10, insulinFromBG = 0.0, insulinFromTrend = 0.0, insulinFromCOB = 0.0, insulinFromCarbs = 1.0,
        insulinFromBolusIOB = 0.0, insulinFromBasalIOB = 0.0, includeBolusIOB = true, includeBasalIOB = true, percentageCorrection = 100,
        cob = 0.0, tempTargetLabel = null, ic = 10.0, sens = 45.0, maxBolus = 6.0, bolusStep = 0.05
    )

    @Test
    fun `without the new fields the JSON is byte for byte what it was before`() {
        // Golden: the encoding of these values before the fields existed (same as LegacyBolusPreview gives today).
        val golden = """{"bolusId":7,"lines":[{"role":"BOLUS","text":"Bolus: 1.00 U"},{"role":"CARBS","text":"Carbs: 10 g"}]}"""
        assertThat(json.encodeToString(BolusPreview.serializer(), BolusPreview(bolusId = 7, lines = lines))).isEqualTo(golden)
        assertThat(json.encodeToString(LegacyBolusPreview.serializer(), LegacyBolusPreview(bolusId = 7, lines = lines))).isEqualTo(golden)
        // With the advisor and a wizard detail too: the new encoding equals the legacy one.
        val full = BolusPreview(bolusId = 8, lines = lines, advisorApplies = true, advisorLines = lines.take(1), wizardDetail = detail)
        val legacy = LegacyBolusPreview(bolusId = 8, lines = lines, advisorApplies = true, advisorLines = lines.take(1), wizardDetail = detail)
        assertThat(json.encodeToString(BolusPreview.serializer(), full)).isEqualTo(json.encodeToString(LegacyBolusPreview.serializer(), legacy))
    }

    @Test
    fun `an older master's payload decodes with the new fields null`() {
        val legacy = LegacyBolusPreview(bolusId = 9, lines = lines, wizardDetail = detail)
        val decoded = json.decodeFromString(BolusPreview.serializer(), json.encodeToString(LegacyBolusPreview.serializer(), legacy))
        assertThat(decoded.bolusId).isEqualTo(9)
        assertThat(decoded.lines).isEqualTo(lines)
        assertThat(decoded.wizardDetail).isEqualTo(detail)
        assertThat(decoded.offeredInsulin).isNull()
        assertThat(decoded.requestedInsulin).isNull()
        assertThat(decoded.offeredCarbs).isNull()
        assertThat(decoded.recordOnly).isNull()
    }

    @Test
    fun `a newer master's payload decodes on an older client, which ignores the new fields`() {
        val preview = BolusPreview(
            bolusId = 10, lines = lines, wizardDetail = detail,
            offeredInsulin = 6.0, requestedInsulin = 6.25, offeredCarbs = 60, recordOnly = false
        )
        val wire = json.encodeToString(BolusPreview.serializer(), preview)
        val old = json.decodeFromString(LegacyBolusPreview.serializer(), wire)
        assertThat(old).isEqualTo(LegacyBolusPreview(bolusId = 10, lines = lines, wizardDetail = detail))
    }

    @Test
    fun `the new fields survive the wire`() {
        val preview = BolusPreview(
            bolusId = 11, lines = lines, offeredInsulin = 25.0, requestedInsulin = 25.0, offeredCarbs = 0, recordOnly = true
        )
        val wire = json.encodeToString(BolusPreview.serializer(), preview)
        assertThat(wire).contains(""""offeredInsulin":25.0""")
        assertThat(wire).contains(""""recordOnly":true""")
        assertThat(json.decodeFromString(BolusPreview.serializer(), wire)).isEqualTo(preview)
        // A record-only "false" and 0 g are stated values, not absent ones: they go on the wire.
        val zero = BolusPreview(bolusId = 12, offeredInsulin = 0.0, requestedInsulin = 0.0, offeredCarbs = 0, recordOnly = false)
        assertThat(json.decodeFromString(BolusPreview.serializer(), json.encodeToString(BolusPreview.serializer(), zero))).isEqualTo(zero)
    }
}
