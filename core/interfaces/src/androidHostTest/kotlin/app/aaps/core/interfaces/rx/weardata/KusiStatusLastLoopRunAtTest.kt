package app.aaps.core.interfaces.rx.weardata

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Test

/**
 * KUSI: wear loop run time. `EventData.Status.lastLoopRunAt` was added at the END of Status. Phone and watch are
 * installed as a pair, but either side may still run the build before the field for a while (and the watch keeps
 * the last Status in its DataStore file, ProtoBuf): every direction must decode, the old side seeing nothing new
 * and the new side seeing 0 ("unknown").
 */
@OptIn(ExperimentalSerializationApi::class)
class KusiStatusLastLoopRunAtTest {

    /**
     * Status exactly as it was before the field (4.0.0 + round 1), same property order: ProtoBuf numbers fields by
     * declaration order, the inherited `sourceNodeId` first.
     */
    @Serializable
    private data class StatusBeforeLastLoopRunAt(
        val sourceNodeId: String = "",
        val dataset: Int,
        val externalStatus: String,
        val iobSum: String,
        val iobDetail: String,
        val cob: String,
        val currentBasal: String,
        val battery: String,
        val rigBattery: String,
        val openApsStatus: Long,
        val bgi: String,
        val batteryLevel: Int,
        val patientName: String = "",
        val tempTarget: String,
        val tempTargetLevel: Int,
        val tempTargetDuration: Long = -1L,
        val reservoirString: String,
        val reservoir: Double,
        val reservoirLevel: Int,
        val cobValue: Double = -1.0,
        val loopMode: LoopStatusData.LoopMode = LoopStatusData.LoopMode.UNKNOWN,
        val modeEndTime: Long? = null,
        val modeFromScene: Boolean = false,
        val eatReminderStartedAt: Long? = null,
        val eatReminderEndsAt: Long? = null
    )

    private fun status(lastLoopRunAt: Long) = EventData.Status(
        dataset = 0, externalStatus = "st", iobSum = "1", iobDetail = "2", cob = "3", currentBasal = "4",
        battery = "5", rigBattery = "6", openApsStatus = -1L, bgi = "8", batteryLevel = 9, patientName = "p",
        tempTarget = "t", tempTargetLevel = 1, tempTargetDuration = 10L, reservoirString = "r",
        reservoir = 11.0, reservoirLevel = 0, cobValue = 12.0, loopMode = LoopStatusData.LoopMode.CLOSED,
        modeEndTime = 13L, modeFromScene = true, eatReminderStartedAt = 14L, eatReminderEndsAt = 15L,
        lastLoopRunAt = lastLoopRunAt
    )

    private val old = StatusBeforeLastLoopRunAt(
        dataset = 0, externalStatus = "st", iobSum = "1", iobDetail = "2", cob = "3", currentBasal = "4",
        battery = "5", rigBattery = "6", openApsStatus = -1L, bgi = "8", batteryLevel = 9, patientName = "p",
        tempTarget = "t", tempTargetLevel = 1, tempTargetDuration = 10L, reservoirString = "r",
        reservoir = 11.0, reservoirLevel = 0, cobValue = 12.0, loopMode = LoopStatusData.LoopMode.CLOSED,
        modeEndTime = 13L, modeFromScene = true, eatReminderStartedAt = 14L, eatReminderEndsAt = 15L
    )

    @Test
    fun lastLoopRunAtIsTheLastField() {
        val names = EventData.Status.serializer().descriptor.let { d -> (0 until d.elementsCount).map { d.getElementName(it) } }
        assertThat(names.last()).isEqualTo("lastLoopRunAt")
        // everything before it is the old shape, in the old order
        val oldNames = StatusBeforeLastLoopRunAt.serializer().descriptor.let { d -> (0 until d.elementsCount).map { d.getElementName(it) } }
        assertThat(names.dropLast(1)).isEqualTo(oldNames)
    }

    @Test
    fun roundTripsThroughTheWireFormats() {
        val s = status(1_700_000_000_000L)
        assertThat(EventData.deserialize(s.serialize())).isEqualTo(s)
        assertThat(EventData.deserializeByte(s.serializeByte())).isEqualTo(s)
    }

    @Test
    fun aStatusFromAnOlderPhoneDecodesToZero() {
        // JSON: the old phone does not know the key; a 0 status of the new build writes no key either (defaults are
        // not encoded), so its JSON is the old phone's message
        val json = status(0L).serialize()
        assertThat(json).doesNotContain("lastLoopRunAt")
        assertThat((EventData.deserialize(json) as EventData.Status).lastLoopRunAt).isEqualTo(0L)
        assertThat((EventData.deserializeByte(status(0L).serializeByte()) as EventData.Status).lastLoopRunAt).isEqualTo(0L)

        // the old shape itself, both formats, decoded by the new build: every other field unchanged
        val fromOldJson = Json.decodeFromString(EventData.Status.serializer(), Json.encodeToString(StatusBeforeLastLoopRunAt.serializer(), old))
        assertThat(fromOldJson).isEqualTo(status(0L))
        val fromOldProto = ProtoBuf.decodeFromByteArray(EventData.Status.serializer(), ProtoBuf.encodeToByteArray(StatusBeforeLastLoopRunAt.serializer(), old))
        assertThat(fromOldProto).isEqualTo(status(0L))
    }

    @Test
    fun anOlderWatchDecodesTheNewStatus() {
        val s = status(1_700_000_000_000L)
        // JSON: EventData.deserialize of the old build is lenient (ignoreUnknownKeys), it reads the old fields
        val lenient = Json { ignoreUnknownKeys = true }
        assertThat(lenient.decodeFromString(StatusBeforeLastLoopRunAt.serializer(), Json.encodeToString(EventData.Status.serializer(), s))).isEqualTo(old)
        // ProtoBuf (the watch's stored ComplicationData of a downgrade): the unknown trailing field is skipped
        assertThat(ProtoBuf.decodeFromByteArray(StatusBeforeLastLoopRunAt.serializer(), ProtoBuf.encodeToByteArray(EventData.Status.serializer(), s))).isEqualTo(old)
    }
}
