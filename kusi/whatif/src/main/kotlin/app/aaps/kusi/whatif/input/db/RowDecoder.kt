package app.aaps.kusi.whatif.input.db

import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusAutoIsf
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import kotlinx.serialization.builtins.ArraySerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** One apsResults row decoded into the 4.0 classes. */
class DecodedRow(
    val raw: RawRow,
    val glucoseStatus: GlucoseStatusAutoIsf,
    val currentTemp: CurrentTemp,
    val iob: Array<IobTotal>,
    val profile: OapsProfileAutoIsf,
    val autosens: AutosensResult,
    val meal: MealData,
    val result: RT,
    val legacy: Boolean,
    val profilePatched: Boolean,
    val deviations: List<String>
)

class RowDecodeException(val rowId: Long, message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Decodes apsResults rows with exactly the serializers of APSResultExtension.kt (database/persistence):
 * `rtJson = Json { allowSpecialFloatingPointValues; ignoreUnknownKeys }` for the glucose status and the result,
 * the plain `Json` for the other inputs. Missing keys mean the class defaults (encodeDefaults = false).
 */
object RowDecoder {

    /** APSResultExtension.rtJson */
    val rtJson = Json { allowSpecialFloatingPointValues = true; ignoreUnknownKeys = true }

    /** APSResultExtension uses the default Json for the input columns. */
    val plainJson: Json = Json

    fun decode(raw: RawRow): DecodedRow {
        try {
            val legacy = LegacyRowPatch.isLegacy(raw.resultJson)
            val deviations = mutableListOf<String>()
            var profileText = raw.profileJson ?: throw RowDecodeException(raw.id, "profileJson is NULL")
            var resultText = raw.resultJson
            var profilePatched = false
            if (legacy) {
                val p = LegacyRowPatch.profile(plainJson.parseToJsonElement(profileText).jsonObject)
                p.deviation?.let { deviations += it; profilePatched = true }
                profileText = p.json.toString()
                resultText = LegacyRowPatch.result(rtJson.parseToJsonElement(resultText).jsonObject).toString()
            }
            return DecodedRow(
                raw = raw,
                glucoseStatus = rtJson.decodeFromString(GlucoseStatusAutoIsf.serializer(), raw.glucoseStatusJson ?: throw RowDecodeException(raw.id, "glucoseStatusJson is NULL")),
                currentTemp = plainJson.decodeFromString(CurrentTemp.serializer(), raw.currentTempJson ?: throw RowDecodeException(raw.id, "currentTempJson is NULL")),
                iob = plainJson.decodeFromString(ArraySerializer(IobTotal.serializer()), raw.iobDataJson ?: throw RowDecodeException(raw.id, "iobDataJson is NULL")),
                profile = plainJson.decodeFromString(OapsProfileAutoIsf.serializer(), profileText),
                autosens = raw.autosensDataJson?.let { plainJson.decodeFromString(AutosensResult.serializer(), it) } ?: AutosensResult(),
                meal = raw.mealDataJson?.let { plainJson.decodeFromString(MealData.serializer(), it) } ?: MealData(),
                result = rtJson.decodeFromString(RT.serializer(), resultText),
                legacy = legacy,
                profilePatched = profilePatched,
                deviations = deviations
            )
        } catch (e: RowDecodeException) {
            throw e
        } catch (e: Exception) {
            throw RowDecodeException(raw.id, "${e::class.simpleName}: ${e.message?.lineSequence()?.firstOrNull()?.take(160)}", e)
        }
    }
}

/** Writes rows exactly as APSResultExtension.toDb() does (synthetic exports, oracle round trips). */
object RowEncoder {

    fun encode(
        id: Long, timestamp: Long, utcOffset: Long, gs: GlucoseStatusAutoIsf, ct: CurrentTemp, iob: Array<IobTotal>, p: OapsProfileAutoIsf,
        a: AutosensResult, m: MealData, rt: RT
    ): RawRow = RawRow(
        id = id, timestamp = timestamp, utcOffset = utcOffset, algorithm = "AUTO_ISF",
        glucoseStatusJson = RowDecoder.rtJson.encodeToString(GlucoseStatusAutoIsf.serializer(), gs),
        currentTempJson = Json.encodeToString(CurrentTemp.serializer(), ct),
        iobDataJson = Json.encodeToString(ArraySerializer(IobTotal.serializer()), iob),
        profileJson = Json.encodeToString(OapsProfileAutoIsf.serializer(), p),
        autosensDataJson = Json.encodeToString(AutosensResult.serializer(), a),
        mealDataJson = Json.encodeToString(MealData.serializer(), m),
        resultJson = RowDecoder.rtJson.encodeToString(RT.serializer(), rt)
    )
}
