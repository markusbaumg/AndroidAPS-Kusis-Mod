package app.aaps.ui.kusi

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Kusi: the hook of [OverviewDisplayRules.smbBlocked] in MainViewModel.smbBlockedNow. The rule is
 * tested in OverviewDisplayRulesTest; this reads the source, so a merge that brings back the old
 * body (unknown drawn as "allowed") fails here.
 */
class SmbTriangleHookTest {

    private val body: String
        get() {
            val source = File("src/commonMain/kotlin/app/aaps/ui/compose/main/MainViewModel.kt").readText()
            val start = source.indexOf("private fun smbBlockedNow()")
            check(start >= 0) { "smbBlockedNow not found" }
            return source.substring(start, source.indexOf("\n    }\n", start))
        }

    @Test
    fun `smbBlockedNow goes through the kusi rule with every input`() {
        assertThat(body).contains("OverviewDisplayRules.smbBlocked(")
        assertThat(body).contains("autoIsfActive = activePlugin.activeAPS?.algorithm == APSResult.Algorithm.AUTO_ISF")
        assertThat(body).contains("lastApsRun = run?.lastAPSRun")
        assertThat(body).contains("stoppedEarly = run?.request?.stoppedEarly == true")
        assertThat(body).contains("smbOn = (run?.request?.rawData() as? RT)?.autoIsf?.smbOn")
    }

    @Test
    fun `no early return draws an unknown state as allowed`() {
        assertThat(body).doesNotContain("return false")
    }
}
