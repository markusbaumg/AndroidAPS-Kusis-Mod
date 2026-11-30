package app.aaps.core.nssdk.networking

import app.aaps.core.nssdk.NSAndroidClientImpl
import app.aaps.core.nssdk.localmodel.treatment.EventType
import app.aaps.core.nssdk.localmodel.treatment.NSBolus
import app.aaps.core.nssdk.localmodel.treatment.NSCarbs
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * KUSI: ns-bolus.
 *
 * Nightscout API v3 refuses a PATCH that states an `eventType` other than the stored one
 * (400 "Field eventType cannot be modified by the client", lib/api3/generic/update/validate.js), and
 * NSClientV3Plugin moves past a 400, so the change would never reach Nightscout. Carbs of 12 g and more
 * were uploaded as "Meal Bolus" by 3.4 and by upstream 4.0.0 and are uploaded as "Carb Correction" now,
 * so an update of an older carbs record must not state the eventType at all: a PATCH keeps what it does
 * not mention.
 */
class KusiCarbsUpdateEventTypeTest {

    private lateinit var server: MockWebServer
    private lateinit var client: NSAndroidClientImpl

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = NSAndroidClientImpl(
            baseUrl = server.url("/").toString().trimEnd('/'),
            accessToken = "token",
            logging = false,
            logger = { },
            dispatcher = Dispatchers.Unconfined
        )
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    private fun carbs(identifier: String?, isValid: Boolean = true) = NSCarbs(
        date = 1795816225515, identifier = identifier, utcOffset = 60, isValid = isValid,
        eventType = EventType.CARBS_CORRECTION, notes = null, pumpId = null, endId = null, pumpType = null, pumpSerial = null,
        carbs = 20.0, duration = 0
    )

    private fun bolus(identifier: String?) = NSBolus(
        date = 1795816225515, identifier = identifier, utcOffset = 60, isValid = true,
        eventType = EventType.MEAL_BOLUS, notes = null, pumpId = null, endId = null, pumpType = null, pumpSerial = null,
        insulin = 1.1, type = NSBolus.BolusType.NORMAL, isBasalInsulin = false, iCfg = null
    )

    private fun ok() = server.enqueue(MockResponse.Builder().code(200).body("""{"status":200,"identifier":"abc","lastModified":1}""").build())

    private fun sentBody() = server.takeRequest().let { it.method to Json.parseToJsonElement(it.body!!.utf8()).jsonObject }

    @Test
    fun `a carbs update does not state the eventType`() = runTest {
        ok()
        client.updateTreatment(carbs("abc"))

        val (method, body) = sentBody()
        assertThat(method).isEqualTo("PATCH")
        assertThat(body.keys).doesNotContain("eventType")
        // what an update is for still goes out
        assertThat(body["carbs"]!!.jsonPrimitive.content.toDouble()).isEqualTo(20.0)
        // and the two fields upstream already leaves out for the same reason
        assertThat(body.keys).containsNoneOf("date", "utcOffset")
    }

    @Test
    fun `a carbs create states the eventType`() = runTest {
        ok()
        client.createTreatment(carbs(null))

        val (method, body) = sentBody()
        assertThat(method).isEqualTo("POST")
        assertThat(body["eventType"]!!.jsonPrimitive.content).isEqualTo("Carb Correction")
        assertThat(body["date"]!!.jsonPrimitive.content.toLong()).isEqualTo(1795816225515)
    }

    /** Only carbs changed their eventType, so only carbs are treated differently. */
    @Test
    fun `a bolus update still states the eventType`() = runTest {
        ok()
        client.updateTreatment(bolus("abc"))

        val (_, body) = sentBody()
        assertThat(body["eventType"]!!.jsonPrimitive.content).isEqualTo("Meal Bolus")
        assertThat(body["insulin"]!!.jsonPrimitive.content.toDouble()).isEqualTo(1.1)
    }

    /** Removing carbs is a DELETE on the identifier, as before. */
    @Test
    fun `invalidated carbs are deleted by identifier`() = runTest {
        ok()
        client.updateTreatment(carbs("abc", isValid = false))

        val request = server.takeRequest()
        assertThat(request.method).isEqualTo("DELETE")
        assertThat(request.target).endsWith("/treatments/abc")
    }
}
