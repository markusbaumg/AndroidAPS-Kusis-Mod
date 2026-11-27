package app.aaps.wear.kusi

import androidx.datastore.core.DataStore
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.wear.data.ComplicationData
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.protobuf.ProtoBuf

/**
 * KUSI: wear battery. Change-only storage of the phone's sync data (port of 3.4.2.6 kusi fe418ea985).
 *
 * The phone resends its whole data set (BG, status, graph, treatments) several times per loop run, mostly unchanged.
 * The stock `ComplicationDataRepository` stamps [ComplicationData.lastUpdateTimestamp] with the current time on every
 * message, so the new value never equals the stored one: DataStore rewrites complication_data.pb (graph + treatments +
 * the custom watchface, measured ~140 KB per write on 3.4) and wakes every collector (the faces rebuild their chart)
 * for each message. DataStore already skips the write and the emission when the transform returns an equal value;
 * [wrap] makes it return the stored value when only the timestamp would change.
 *
 * The timestamp is the watch's "last data from the phone" (the complications' "no sync" after Constants.STALE_MS =
 * 12′, the kusi faces' phone link and the bolus guard's data freshness, both 12′). While the phone keeps sending equal
 * data it is still refreshed, at most once per [HEARTBEAT_MS], far below those 12′. Display data only: nothing here is
 * read by the phone or the loop.
 */
object KusiChangeOnlyStore {

    /** How often the timestamp is refreshed while the phone sends data equal to what is stored. */
    const val HEARTBEAT_MS = 60_000L

    /**
     * [store] with every update passed through [next]. The stock transforms stay as they are: the sync updates set
     * the timestamp to now, the custom watchface updates leave it alone.
     */
    fun wrap(store: DataStore<ComplicationData>): DataStore<ComplicationData> = object : DataStore<ComplicationData> {
        override val data: Flow<ComplicationData> get() = store.data
        override suspend fun updateData(transform: suspend (t: ComplicationData) -> ComplicationData): ComplicationData =
            store.updateData { current -> next(current, transform(current)) }
    }

    /**
     * What to store, given the stock transform's result [next] for the stored [current]: [next] when anything but the
     * timestamp changed; otherwise [current] itself (DataStore then skips the write and the emission), or [current]
     * with only the timestamp moved to [next]'s once that is [HEARTBEAT_MS] newer (or older, after the watch clock was
     * set back). The stock sync transforms set [next]'s timestamp to the current time.
     */
    fun next(current: ComplicationData, next: ComplicationData): ComplicationData {
        if (next === current) return current
        if (!sameContent(current, next.copy(lastUpdateTimestamp = current.lastUpdateTimestamp))) return next
        val now = next.lastUpdateTimestamp
        return if (now - current.lastUpdateTimestamp >= HEARTBEAT_MS || now < current.lastUpdateTimestamp) current.copy(lastUpdateTimestamp = now)
        else current
    }

    /**
     * Equal data, also in every BG value. `EventData.SingleBg.equals` compares only the time stamp and the colour (the
     * stock contract, used for sorting and sets), so `==` would call a reading, a graph or a prediction equal whose
     * value, delta or unit changed at the same time stamp (a unit switch on the phone, a loop run that changes the
     * predictions without moving their times). The parts that hold SingleBg values are therefore also compared by
     * their encoded form, when they are not the same instance.
     */
    fun sameContent(a: ComplicationData, b: ComplicationData): Boolean =
        a == b &&
            samePart(a.bgData, b.bgData, EventData.SingleBg.serializer()) &&
            samePart(a.bgData1, b.bgData1, EventData.SingleBg.serializer()) &&
            samePart(a.bgData2, b.bgData2, EventData.SingleBg.serializer()) &&
            sameGraph(a.graphData, b.graphData) &&
            sameTreatments(a.treatmentData, b.treatmentData)

    fun sameGraph(a: EventData.GraphData, b: EventData.GraphData): Boolean = a == b && samePart(a, b, EventData.GraphData.serializer())

    fun sameTreatments(a: EventData.TreatmentData, b: EventData.TreatmentData): Boolean = a == b && samePart(a, b, EventData.TreatmentData.serializer())

    @OptIn(ExperimentalSerializationApi::class)
    private fun <T> samePart(a: T, b: T, serializer: KSerializer<T>): Boolean =
        a === b || ProtoBuf.encodeToByteArray(serializer, a).contentEquals(ProtoBuf.encodeToByteArray(serializer, b))
}
