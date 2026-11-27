package app.aaps.wear.kusi

import app.aaps.core.interfaces.rx.weardata.CwfData
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.wear.AAPSLoggerTest
import app.aaps.wear.WearTestBase
import app.aaps.wear.data.ComplicationData
import app.aaps.wear.data.ComplicationDataRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.whenever
import java.io.File

/**
 * KUSI: wear battery. Change-only storage of the sync data: the pure rule ([KusiChangeOnlyStore.next]) and the real
 * repository on a real DataStore file (port of the 3.4.2.6 kusi ComplicationDataRepositoryTest; the 4.x update
 * functions return Unit, so the stored value and the flow emissions are checked instead of a returned flag).
 */
class KusiChangeOnlyStoreTest : WearTestBase() {

    @TempDir lateinit var filesDir: File

    private lateinit var repository: ComplicationDataRepository

    @BeforeEach
    fun setUpRepository() {
        whenever(context.applicationContext).thenReturn(context)
        whenever(context.filesDir).thenReturn(filesDir)
        repository = ComplicationDataRepository(context, AAPSLoggerTest(), sp)
    }

    private fun bg(sgv: Double, timeStamp: Long = 1_000L, dataset: Int = 0, units: String = "mg/dl") = EventData.SingleBg(
        dataset = dataset, timeStamp = timeStamp, sgvString = sgv.toString(), glucoseUnits = units, slopeArrow = "→",
        delta = "+1", deltaDetailed = "+1.0", avgDelta = "+1", avgDeltaDetailed = "+1.0", sgvLevel = 0L, sgv = sgv, high = 180.0, low = 70.0, color = 0
    )

    private fun status(iob: String, dataset: Int = 0, lastLoopRunAt: Long = 0L) = EventData.Status(
        dataset = dataset, externalStatus = "ok", iobSum = iob, iobDetail = iob, cob = "10g", currentBasal = "0.5U/h", battery = "80", rigBattery = "90",
        openApsStatus = 5_000L, bgi = "-1", batteryLevel = 1, patientName = "", tempTarget = "--", tempTargetLevel = 0, reservoirString = "100U",
        reservoir = 100.0, reservoirLevel = 1, lastLoopRunAt = lastLoopRunAt
    )

    private fun graph(vararg sgv: Double) = EventData.GraphData(ArrayList(sgv.mapIndexed { i, v -> bg(v, timeStamp = 1_000L + i) }))

    private fun treatments(vararg prediction: Double) =
        EventData.TreatmentData(arrayListOf(), arrayListOf(), arrayListOf(), ArrayList(prediction.mapIndexed { i, v -> bg(v, timeStamp = 10_000L + i) }))

    // ------------------------------------------------------------------ the rule

    @Test
    fun `an equal part keeps the stored instance, a changed one is stored with its time`() {
        val current = ComplicationData(statusData = status("1U"), lastUpdateTimestamp = 100_000L)
        assertThat(KusiChangeOnlyStore.next(current, current.copy(statusData = status("1U"), lastUpdateTimestamp = 110_000L))).isSameInstanceAs(current)
        val changed = current.copy(statusData = status("2U"), lastUpdateTimestamp = 110_000L)
        assertThat(KusiChangeOnlyStore.next(current, changed)).isSameInstanceAs(changed)
        // the stock transform ignored the message (unknown dataset): nothing to store
        assertThat(KusiChangeOnlyStore.next(current, current)).isSameInstanceAs(current)
    }

    @Test
    fun `equal data refreshes only the time, once a minute`() {
        val current = ComplicationData(statusData = status("1U"), lastUpdateTimestamp = 100_000L)
        val almost = KusiChangeOnlyStore.next(current, current.copy(lastUpdateTimestamp = 100_000L + KusiChangeOnlyStore.HEARTBEAT_MS - 1))
        assertThat(almost).isSameInstanceAs(current)
        val beat = KusiChangeOnlyStore.next(current, current.copy(lastUpdateTimestamp = 100_000L + KusiChangeOnlyStore.HEARTBEAT_MS))
        assertThat(beat.lastUpdateTimestamp).isEqualTo(100_000L + KusiChangeOnlyStore.HEARTBEAT_MS)
        assertThat(beat.copy(lastUpdateTimestamp = current.lastUpdateTimestamp)).isEqualTo(current)
        // watch clock set back: the time follows at once (else the data would look fresh from the future)
        assertThat(KusiChangeOnlyStore.next(current, current.copy(lastUpdateTimestamp = 50_000L)).lastUpdateTimestamp).isEqualTo(50_000L)
        // the heartbeat is far below the 12′ staleness limit of the complications and the faces
        assertThat(KusiChangeOnlyStore.HEARTBEAT_MS).isAtMost(app.aaps.wear.interaction.utils.Constants.STALE_MS / 10)
    }

    @Test
    fun `a BG value that changed at the same time stamp is a change`() {
        // SingleBg.equals compares only time stamp and colour
        assertThat(bg(100.0)).isEqualTo(bg(5.6, units = "mmol"))
        val current = ComplicationData(bgData = bg(100.0), graphData = graph(100.0, 110.0), treatmentData = treatments(120.0), lastUpdateTimestamp = 1L)
        val unit = current.copy(bgData = bg(5.6, units = "mmol"), lastUpdateTimestamp = 2L)
        assertThat(KusiChangeOnlyStore.next(current, unit)).isSameInstanceAs(unit)
        val graph = current.copy(graphData = graph(100.0, 111.0), lastUpdateTimestamp = 2L)
        assertThat(KusiChangeOnlyStore.next(current, graph)).isSameInstanceAs(graph)
        // a loop run that moves the predictions but not their times
        val predictions = current.copy(treatmentData = treatments(125.0), lastUpdateTimestamp = 2L)
        assertThat(KusiChangeOnlyStore.next(current, predictions)).isSameInstanceAs(predictions)
        // equal content in new instances is no change
        assertThat(KusiChangeOnlyStore.next(current, current.copy(bgData = bg(100.0), graphData = graph(100.0, 110.0), treatmentData = treatments(120.0), lastUpdateTimestamp = 2L)))
            .isSameInstanceAs(current)
    }

    @Test
    fun `the custom watchface updates pass unchanged`() {
        val current = ComplicationData(lastUpdateTimestamp = 7L)
        val cwf = current.copy(customWatchface = CwfData("{}", mutableMapOf(), mutableMapOf()))
        assertThat(KusiChangeOnlyStore.next(current, cwf)).isSameInstanceAs(cwf)
        assertThat(KusiChangeOnlyStore.next(cwf, cwf.copy())).isSameInstanceAs(cwf)
    }

    // ------------------------------------------------------------------ the repository

    @Test
    fun `an unchanged payload is not stored again`() = runBlocking {
        repository.updateGraphData(graph(100.0, 110.0))
        val stored = repository.complicationData.first()
        assertThat(stored.graphData.entries).hasSize(2)

        // equal content, new instance: no write, the time is untouched (heartbeat at most once a minute)
        repository.updateGraphData(graph(100.0, 110.0))
        val again = repository.complicationData.first()
        assertThat(again).isEqualTo(stored)
        assertThat(again.lastUpdateTimestamp).isEqualTo(stored.lastUpdateTimestamp)

        repository.updateGraphData(graph(100.0, 110.0, 120.0))
        assertThat(repository.complicationData.first().graphData.entries).hasSize(3)
    }

    @Test
    fun `each part is compared on its own and leaves the other parts alone`() = runBlocking {
        repository.updateGraphData(graph(100.0))
        repository.updateTreatmentData(treatments())
        val before = repository.complicationData.first()

        repository.updateBgData(bg(120.0))
        repository.updateBgData(bg(120.0))
        repository.updateStatusData(status("1.2U"))
        repository.updateStatusData(status("1.3U", lastLoopRunAt = 9L))
        repository.updateTreatmentData(treatments())

        val after = repository.complicationData.first()
        assertThat(after.graphData).isEqualTo(before.graphData)
        assertThat(after.treatmentData).isEqualTo(before.treatmentData)
        assertThat(after.bgData.sgv).isEqualTo(120.0)
        assertThat(after.statusData.iobSum).isEqualTo("1.3U")
        assertThat(after.statusData.lastLoopRunAt).isEqualTo(9L)
        assertThat(after.lastUpdateTimestamp).isAtLeast(before.lastUpdateTimestamp)
    }

    @Test
    fun `datasets are stored separately`() = runBlocking {
        repository.updateBgData(bg(100.0, dataset = 0))
        repository.updateBgData(bg(200.0, dataset = 1))
        repository.updateStatusData(status("2U", dataset = 2))
        repository.updateBgData(bg(100.0, dataset = 7)) // unknown dataset: ignored, as stock
        val data = repository.complicationData.first()
        assertThat(data.bgData.sgv).isEqualTo(100.0)
        assertThat(data.bgData1.sgv).isEqualTo(200.0)
        assertThat(data.statusData2.iobSum).isEqualTo("2U")
    }

    @Test
    fun `collectors are only woken for a change`() = runBlocking {
        repository.updateGraphData(graph(100.0))
        val emissions = ArrayList<ComplicationData>()
        val collector = launch(Dispatchers.Default) { repository.complicationData.collect { emissions.add(it) } }
        delay(300)
        val initial = emissions.size

        repeat(5) { repository.updateGraphData(graph(100.0)) }
        repeat(5) { repository.updateStatusData(status("1U")) }
        delay(300)
        // one emission for the first status, none for the four identical statuses and the five identical graphs
        assertThat(emissions.size - initial).isEqualTo(1)

        repository.updateGraphData(graph(100.0, 101.0))
        delay(300)
        assertThat(emissions.size - initial).isEqualTo(2)
        collector.cancel()
    }

    @Test
    fun `the stored file is the stock format`() = runBlocking {
        // the wrapper changes when it is written, not how: the file decodes with the stock serializer
        repository.updateStatusData(status("3U", lastLoopRunAt = 42L))
        val file = File(filesDir, "datastore/complication_data.pb")
        assertThat(file.exists()).isTrue()
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        val decoded = kotlinx.serialization.protobuf.ProtoBuf.decodeFromByteArray(ComplicationData.serializer(), file.readBytes())
        assertThat(decoded.statusData.iobSum).isEqualTo("3U")
        assertThat(decoded.statusData.lastLoopRunAt).isEqualTo(42L)
    }
}
