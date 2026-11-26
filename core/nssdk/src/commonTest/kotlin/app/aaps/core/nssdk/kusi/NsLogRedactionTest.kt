package app.aaps.core.nssdk.kusi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Ported from NetworkStackBuilderTest of the kusi 3.4.2.6 build, on the 4.x log line shapes. */
class NsLogRedactionTest {

    private val masked = NsLogRedaction.REDACTED

    @Test
    fun theAccessTokenInTheRefreshRequestPathIsMasked() {
        // the two lines the 4.x logger writes for the refresh call
        assertEquals(
            "--> GET https://ns.example.com/api/v2/authorization/request/$masked",
            NsLogRedaction.redactSecrets("--> GET https://ns.example.com/api/v2/authorization/request/my-secret-access-token")
        )
        assertEquals(
            "<-- 200 https://ns.example.com/api/v2/authorization/request/$masked",
            NsLogRedaction.redactSecrets("<-- 200 https://ns.example.com/api/v2/authorization/request/my-secret-access-token")
        )
        // the 3.4 shape, with the protocol behind the URL
        assertEquals(
            "--> GET https://ns.example.com/api/v2/authorization/request/$masked h2",
            NsLogRedaction.redactSecrets("--> GET https://ns.example.com/api/v2/authorization/request/my-secret-access-token h2")
        )
    }

    @Test
    fun aTokenOrSecretQueryParameterIsMasked() {
        assertEquals(
            "--> GET https://ns.example.com/api/v1/status.json?token=$masked&count=1",
            NsLogRedaction.redactSecrets("--> GET https://ns.example.com/api/v1/status.json?token=aaps-0123456789abcdef&count=1")
        )
        assertEquals(
            "--> GET https://ns.example.com/api/v1/entries?count=1&secret=$masked",
            NsLogRedaction.redactSecrets("--> GET https://ns.example.com/api/v1/entries?count=1&secret=0123456789abcdef")
        )
    }

    @Test
    fun theJwtInTheRefreshResponseBodyIsMasked() {
        val line = """{"status":200,"token":"eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ4In0.sig","sub":"x","exp":1}"""
        assertEquals("""{"status":200,"token":"$masked","sub":"x","exp":1}""", NsLogRedaction.redactSecrets(line))
    }

    @Test
    fun otherLinesAreUnchanged() {
        val lines = listOf(
            "--> GET https://ns.example.com/api/v3/entries?limit=10",
            "--> GET https://ns.example.com/api/v3/entries/history/1700000000000?limit=500 h2",
            """{"status":200,"result":[{"sgv":123,"device":"Libre3"}]}""",
            "<-- 200 https://ns.example.com/api/v3/treatments",
            "--> POST https://ns.example.com/api/v3/devicestatus",
            ""
        )
        for (line in lines) assertEquals(line, NsLogRedaction.redactSecrets(line))
    }

    @Test
    fun theWrappedLoggerNeverSeesTheToken() {
        val seen = mutableListOf<String>()
        val logger = NsLogRedaction.redacting { seen += it }

        logger("--> GET https://ns.example.com/api/v2/authorization/request/my-secret-access-token")
        logger("<-- 200 https://ns.example.com/api/v3/entries")

        assertEquals(2, seen.size)
        assertFalse(seen.any { it.contains("my-secret-access-token") })
        assertEquals("<-- 200 https://ns.example.com/api/v3/entries", seen[1])
    }
}
