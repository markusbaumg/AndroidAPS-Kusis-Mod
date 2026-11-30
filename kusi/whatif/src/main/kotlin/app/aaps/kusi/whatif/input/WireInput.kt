package app.aaps.kusi.whatif.input

import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusAutoIsf
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import app.aaps.plugins.aps.openAPSAutoISF.ActivityState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One [LoopInput] as a JSON record (DESIGN 3.1; `whatif show --json`, test fixtures, the M2 caches). The AAPS
 * data classes are @Serializable already, so the record is their composition plus the derived inputs.
 */
@Serializable
data class WireInput(
    val sourceId: String,
    val rowId: Long = -1L,
    val timestamp: Long,
    val utcOffsetMs: Long,
    val era: String,
    val versionName: String? = null,
    val versionCode: Int? = null,
    val commit: String? = null,
    val currentTime: Long,
    val glucoseStatus: GlucoseStatusAutoIsf,
    val currentTemp: CurrentTemp,
    val iob: List<IobTotal>,
    val profile: OapsProfileAutoIsf,
    val autosens: AutosensResult,
    val meal: MealData,
    val microBolusAllowed: Boolean,
    val flatBGsDetected: Boolean,
    val activity: WireActivity,
    val tempTarget: WireTempTarget? = null,
    val parabolaEcho: WireParabolaEcho? = null,
    val phone: RT? = null,
    val provenance: Map<String, String> = emptyMap(),
    val deviations: List<String> = emptyList(),
    val legacy: Boolean = false,
    val flags: List<String> = emptyList()
) {

    @Serializable
    data class WireActivity(val category: String, val source: String? = null, val ratio: Double, val activityDetected: Boolean, val inactivityDetected: Boolean, val line: String)

    @Serializable
    data class WireTempTarget(val low: Double, val high: Double)

    @Serializable
    data class WireParabolaEcho(val smoothed: Boolean, val shortestMinutes: Int? = null)

    fun toLoopInput(): LoopInput = LoopInput(
        key = LoopKey(sourceId, timestamp), timestamp = timestamp, utcOffsetMs = utcOffsetMs,
        build = BuildEra(EraKind.valueOf(era), versionName, versionCode, commit), currentTime = currentTime,
        glucoseStatus = glucoseStatus, currentTemp = currentTemp, iob = iob.toTypedArray(), profile = profile, autosens = autosens, meal = meal,
        microBolusAllowed = microBolusAllowed, flatBGsDetected = flatBGsDetected,
        activity = ActivityInput(
            ActivityCategory.valueOf(activity.category), activity.source,
            ActivityState(ratio = activity.ratio, activityDetected = activity.activityDetected, inactivityDetected = activity.inactivityDetected), activity.line
        ),
        tempTarget = tempTarget?.let { TempTargetAtRun(it.low, it.high) }, phone = phone,
        provenance = provenance.map { (k, v) -> InputField.valueOf(k) to Provenance.valueOf(v) }.toMap(LinkedHashMap()),
        deviations = deviations, legacy = legacy, flags = flags.map { InputFlag.valueOf(it) }.toSet(),
        parabolaEcho = parabolaEcho?.let { ParabolaEcho(it.smoothed, it.shortestMinutes) }, rowId = rowId
    )

    companion object {

        /** Like APSResultExtension.rtJson, plus defaults and pretty printing. */
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; allowSpecialFloatingPointValues = true; prettyPrint = true }

        fun from(i: LoopInput) = WireInput(
            sourceId = i.key.sourceId, rowId = i.rowId, timestamp = i.timestamp, utcOffsetMs = i.utcOffsetMs, era = i.build.kind.name,
            versionName = i.build.versionName, versionCode = i.build.versionCode, commit = i.build.commit, currentTime = i.currentTime,
            glucoseStatus = i.glucoseStatus, currentTemp = i.currentTemp, iob = i.iob.toList(), profile = i.profile, autosens = i.autosens, meal = i.meal,
            microBolusAllowed = i.microBolusAllowed, flatBGsDetected = i.flatBGsDetected,
            activity = WireActivity(i.activity.category.name, i.activity.source, i.activity.state.ratio, i.activity.state.activityDetected, i.activity.state.inactivityDetected, i.activity.line),
            tempTarget = i.tempTarget?.let { WireTempTarget(it.low, it.high) }, parabolaEcho = i.parabolaEcho?.let { WireParabolaEcho(it.smoothed, it.shortestMinutes) },
            phone = i.phone, provenance = i.provenance.map { (k, v) -> k.name to v.name }.toMap(LinkedHashMap()), deviations = i.deviations, legacy = i.legacy,
            flags = i.flags.map { it.name }.sorted()
        )

        fun encode(i: LoopInput): String = json.encodeToString(serializer(), from(i))
        fun decode(text: String): LoopInput = json.decodeFromString(serializer(), text).toLoopInput()
    }
}
