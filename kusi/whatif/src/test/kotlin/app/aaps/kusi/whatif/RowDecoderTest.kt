package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.golden.SyntheticExport
import app.aaps.kusi.whatif.input.db.LegacyRowPatch
import app.aaps.kusi.whatif.input.db.RawRow
import app.aaps.kusi.whatif.input.db.RowDecodeException
import app.aaps.kusi.whatif.input.db.RowDecoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Decoding of 4.0 rows and the two 3.4 patches (DESIGN 3.2). */
class RowDecoderTest {

    private val row40: RawRow get() = Fixtures.rows.first()

    @Test
    fun a40RowDecodesUnpatched() {
        val d = RowDecoder.decode(row40)
        assertFalse(d.legacy)
        assertFalse(d.profilePatched)
        assertEquals(48, d.iob.size)
        assertTrue(d.result.runningDynamicIsf)
        assertTrue(d.deviations.isEmpty())
    }

    @Test
    fun a34RowNeedsAndGetsBothPatches() {
        val legacy = SyntheticExport.toLegacy(row40)
        assertTrue(LegacyRowPatch.isLegacy(legacy.resultJson))
        // without the patches the 4.0 classes refuse the row
        assertFailsWith<Exception> { RowDecoder.plainJson.decodeFromString(app.aaps.core.interfaces.aps.OapsProfileAutoIsf.serializer(), legacy.profileJson!!) }
        val d = RowDecoder.decode(legacy)
        assertTrue(d.legacy)
        assertEquals(160, d.profile.half_basal_exercise_target)
        assertTrue(d.profilePatched)
        assertEquals(1, d.deviations.size)
        assertTrue(d.result.runningDynamicIsf)
        assertNull(d.result.autoIsf)
    }

    @Test
    fun halfBasalPatchRules() {
        fun patched(v: String): Pair<Int, String?> {
            val p = LegacyRowPatch.profile(JsonObject(mapOf("half_basal_exercise_target" to JsonPrimitive(v.toDouble()))))
            return p.json["half_basal_exercise_target"]!!.jsonPrimitive.content.toInt() to p.deviation
        }
        assertEquals(160, patched("8.9").first)            // mmol/L
        assertEquals(149, patched("8.3").first)            // round(149.4)
        assertEquals(161, patched("160.6").first)          // mg/dL, rounded
        assertEquals(160, patched("250.0").first)          // out of 120..200: default
        assertEquals(160, patched("5.0").first)            // 90 mg/dL: out of range, default
        assertTrue(patched("8.9").second!!.contains("-> 160"))
    }

    @Test
    fun runningDynamicIsfIsInjected() {
        val r = LegacyRowPatch.result(JsonObject(mapOf("runningAutoIsf" to JsonPrimitive(true))))
        assertEquals("true", r["runningDynamicIsf"]!!.jsonPrimitive.content)
        val none = LegacyRowPatch.result(JsonObject(emptyMap()))
        assertEquals("false", none["runningDynamicIsf"]!!.jsonPrimitive.content)
    }

    @Test
    fun brokenRowsFailWithTheRowId() {
        val bad = RawRow(77, 0, 0, "AUTO_ISF", "{", row40.currentTempJson, row40.iobDataJson, row40.profileJson, null, null, row40.resultJson)
        val e = assertFailsWith<RowDecodeException> { RowDecoder.decode(bad) }
        assertEquals(77, e.rowId)
        val nullGs = RawRow(78, 0, 0, "AUTO_ISF", null, row40.currentTempJson, row40.iobDataJson, row40.profileJson, null, null, row40.resultJson)
        assertEquals(78, assertFailsWith<RowDecodeException> { RowDecoder.decode(nullGs) }.rowId)
    }

    @Test
    fun missingAutosensAndMealMeanTheDefaults() {
        val r = RawRow(1, 0, 0, "AUTO_ISF", row40.glucoseStatusJson, row40.currentTempJson, row40.iobDataJson, row40.profileJson, null, null, row40.resultJson)
        val d = RowDecoder.decode(r)
        assertEquals(1.0, d.autosens.ratio)
        assertEquals(999.0, d.meal.slopeFromMinDeviation)
    }

    @Test
    fun nanInTheResultIsKept() {
        val o = RowDecoder.rtJson.parseToJsonElement(row40.resultJson).jsonObject
        val withNaN = JsonObject(o + ("eventualBG" to JsonPrimitive(Double.NaN)))
        val text = RowDecoder.rtJson.encodeToString(JsonObject.serializer(), withNaN)
        val d = RowDecoder.decode(RawRow(1, 0, 0, "AUTO_ISF", row40.glucoseStatusJson, row40.currentTempJson, row40.iobDataJson, row40.profileJson, null, null, text))
        assertTrue(d.result.eventualBG!!.isNaN())
    }
}
