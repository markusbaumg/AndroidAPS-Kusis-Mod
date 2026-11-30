package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.db.BuildEras
import app.aaps.kusi.whatif.input.db.VersionChange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Build eras (DESIGN 3.2): which phone build wrote a row. The phone stores a 7-character commit hash, the list
 * dosing-equivalent-builds.txt may hold longer prefixes; either may be the prefix of the other.
 */
class BuildErasTest {

    private fun vc(ts: Long, code: Int, name: String, commit: String?) = VersionChange(ts, code, name, commit)

    @Test
    fun shortPhoneHashMatchesLongerListedPrefixAndTheOtherWayRound() {
        val eras = BuildEras(listOf(vc(100, 1600, "4.0.0-aisf3.2.1", "2d30cc1"), vc(200, 1601, "4.0.0-aisf3.2.1", "02d83833a7ff")), listOf("2d30cc1ece", "02d8383"))
        assertEquals(EraKind.SAME_CODE, eras.at(150, legacy = false).kind)
        assertEquals(EraKind.SAME_CODE, eras.at(250, legacy = false).kind)
        assertEquals(1601, eras.at(250, legacy = false).versionCode)
    }

    @Test
    fun unlistedOrTooShortCommitIsUnknownBuild() {
        val eras = BuildEras(listOf(vc(100, 1602, "4.0.0-aisf3.2.1", "0306a1c"), vc(200, 1603, "4.0.0-aisf3.2.1", "524a")), listOf("2d30cc1ece", "524a"))
        assertEquals(EraKind.UNKNOWN_BUILD, eras.at(150, legacy = false).kind)
        assertEquals(EraKind.UNKNOWN_BUILD, eras.at(250, legacy = false).kind)
        assertEquals(EraKind.UNKNOWN_BUILD, eras.at(50, legacy = false).kind)
    }

    @Test
    fun threeFourBuildsAndLegacyRowsAreCrossVersion() {
        val eras = BuildEras(listOf(vc(100, 1500, "3.4.2.6dev+aisf3.2.1", "346a68550c"), vc(200, 1600, "4.0.0-aisf3.2.1", "2d30cc1")), listOf("2d30cc1ece"))
        assertEquals(EraKind.CROSS_VERSION, eras.at(150, legacy = false).kind)
        assertEquals(EraKind.CROSS_VERSION, eras.at(250, legacy = true).kind)
        assertEquals(EraKind.SAME_CODE, eras.at(250, legacy = false).kind)
    }

    /**
     * Every 4.0 build the phone ran (versionCode 1600 to 1609; 1604 and 1605 are not in its versionChanges) is listed, so
     * none of its rows is UNKNOWN_BUILD. checkDosingEquivalence proves each listed build has HEAD's dosing code.
     */
    @Test
    fun everyInstalledFourZeroBuildIsListed() {
        val listed = BuildEras.equivalentBuilds()
        val installed = mapOf(
            1600 to "2d30cc1", 1601 to "02d8383", 1602 to "0306a1c", 1603 to "524aae4",
            1606 to "72d2729", 1607 to "fe82967", 1608 to "7cd8115", 1609 to "4e17ce2"
        )
        val eras = BuildEras(installed.entries.mapIndexed { i, (code, commit) -> vc(i * 100L, code, "4.0.0-aisf3.2.1", commit) }, listed)
        installed.keys.forEachIndexed { i, code ->
            val era = eras.at(i * 100L + 50, legacy = false)
            assertEquals(code, era.versionCode)
            assertTrue(era.kind == EraKind.SAME_CODE, "build $code (${era.commit}) is not in dosing-equivalent-builds.txt")
        }
    }
}
