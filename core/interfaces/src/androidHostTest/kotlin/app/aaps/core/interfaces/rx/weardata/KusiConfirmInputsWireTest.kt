package app.aaps.core.interfaces.rx.weardata

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Test

/**
 * KUSI: watch confirm screen. `EventData.ConfirmAction.kusiConfirm` was added at the END of ConfirmAction. Phone and
 * watch are installed as a pair, but either may run the build before the field for a while: every direction must
 * decode, the old side ignoring the values and the new side seeing null (the stock confirm screen).
 */
@OptIn(ExperimentalSerializationApi::class)
class KusiConfirmInputsWireTest {

    /** ConfirmAction exactly as it was before the field (4.0.0), same order; the inherited `sourceNodeId` first. */
    @Serializable
    private data class ConfirmActionBefore(
        val sourceNodeId: String = "",
        val title: String,
        val message: String,
        val returnCommand: EventData?,
        val lines: List<EventData.ConfirmActionLine> = emptyList(),
        val deferConfirm: Boolean = false,
        val wizardDetail: EventData.WizardDetail? = null,
    )

    private val inputs = KusiConfirmInputs(
        bolusId = 42L, kind = KusiConfirmInputs.KIND_BOLUS, insulin = 1.0, carbs = 20, requestedInsulin = 1.2, requestedCarbs = 20,
        label = "Snack", unitsMgdl = false, now = 1_700_000_000_000L, bgMgdl = 65.0, bgTimestamp = 1_699_999_880_000L, deltaMgdl = -6.0,
        arrow = "↘", lowMarkMgdl = 70.0, isfMgdl = 45.0, ic = 13.0, iobNow = 1.2, cobNow = 12.0, secondsPerUnit = 40.0, insulinPeakMin = 55,
        lastBolusAt = 1_699_997_480_000L, lastBolusAmount = 1.5, maxBolus = 5.0, carbsStart = 1L, carbsDurationH = 2, carbsDelayMin = 15,
        carbsAlarm = true, eCarbs = 20, eCarbsDurationH = 2, eCarbsOffsetMin = 30
    )

    private val lines = listOf(EventData.ConfirmActionLine("BOLUS", "Bolus: 1.00 U"), EventData.ConfirmActionLine("CARBS", "Carbs: 20 g"))
    private val action = EventData.ConfirmAction("Treatment", "", EventData.ActionBolusConfirmed(42L), lines = lines, kusiConfirm = inputs)
    private val lenient = Json { ignoreUnknownKeys = true }

    @Test
    fun kusiConfirmIsTheLastField() {
        val names = EventData.ConfirmAction.serializer().descriptor.let { d -> (0 until d.elementsCount).map { d.getElementName(it) } }
        assertThat(names.last()).isEqualTo("kusiConfirm")
        val oldNames = ConfirmActionBefore.serializer().descriptor.let { d -> (0 until d.elementsCount).map { d.getElementName(it) } }
        assertThat(names.dropLast(1)).isEqualTo(oldNames)
    }

    @Test
    fun roundTripsThroughBothWireFormats() {
        assertThat(EventData.deserialize(action.serialize())).isEqualTo(action)
        assertThat(EventData.deserializeByte(action.serializeByte())).isEqualTo(action)
        // only the bolusId travels back: the values never reach the returnCommand
        assertThat((EventData.deserialize(action.serialize()) as EventData.ConfirmAction).returnCommand).isEqualTo(EventData.ActionBolusConfirmed(42L))
    }

    @Test
    fun anOlderWatchReadsTheStockConfirm() {
        val json = Json.encodeToString(EventData.ConfirmAction.serializer(), action)
        val fromJson = lenient.decodeFromString(ConfirmActionBefore.serializer(), json)
        val fromProto = ProtoBuf.decodeFromByteArray(ConfirmActionBefore.serializer(), ProtoBuf.encodeToByteArray(EventData.ConfirmAction.serializer(), action))
        for (old in listOf(fromJson, fromProto)) {
            assertThat(old.returnCommand).isEqualTo(EventData.ActionBolusConfirmed(42L))
            assertThat(old.lines).isEqualTo(lines)
            assertThat(old.title).isEqualTo("Treatment")
        }
    }

    @Test
    fun aConfirmFromAnOlderPhoneHasNoValues() {
        val old = ConfirmActionBefore(title = "Treatment", message = "", returnCommand = EventData.ActionBolusConfirmed(42L), lines = lines)
        val fromJson = lenient.decodeFromString(EventData.ConfirmAction.serializer(), Json.encodeToString(ConfirmActionBefore.serializer(), old))
        val fromProto = ProtoBuf.decodeFromByteArray(EventData.ConfirmAction.serializer(), ProtoBuf.encodeToByteArray(ConfirmActionBefore.serializer(), old))
        for (new in listOf(fromJson, fromProto)) {
            assertThat(new.kusiConfirm).isNull()
            assertThat(new.returnCommand).isEqualTo(EventData.ActionBolusConfirmed(42L))
            assertThat(new.lines).isEqualTo(lines)
        }
    }

    @Test
    fun absentValuesStayAbsent() {
        val bare = KusiConfirmInputs(bolusId = 7L, kind = KusiConfirmInputs.KIND_CARBS, carbs = 15)
        val a = EventData.ConfirmAction("t", "", EventData.ActionBolusConfirmed(7L), kusiConfirm = bare)
        assertThat(EventData.deserialize(a.serialize())).isEqualTo(a)
        assertThat(EventData.deserializeByte(a.serializeByte())).isEqualTo(a)
        assertThat((EventData.deserializeByte(a.serializeByte()) as EventData.ConfirmAction).kusiConfirm!!.bgMgdl).isNull()
    }
}
