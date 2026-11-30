package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.golden.GoldenCases
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The jvm build of DetermineBasalAutoISF decides the 11 cases of kusi/replay as the androidHostTest build does. */
class GoldenCasesTest {

    @Test
    fun all11CasesDecideAsTheAndroidHostTestBuild() {
        assertEquals(11, GoldenCases.all.size)
        val failed = GoldenCases.check()
        assertTrue(failed.isEmpty(), failed.joinToString("\n"))
    }
}
