package app.aaps.wear.kusi

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * KUSI: wear battery. The thin hooks in the stock wear files are present and marked (KUSI_PATCHES.md, track wear2).
 * Source scans: the test runs with the module directory as working directory.
 */
class KusiBatteryWiringTest {

    private val root = File("src/main/kotlin/app/aaps/wear").absoluteFile
    private fun source(path: String) = File(root, path).readText()

    @Test
    fun `the repository stores through the change-only wrapper`() {
        val repo = source("data/ComplicationDataRepository.kt")
        assertThat(repo).contains("// KUSI: wear battery")
        assertThat(repo).contains("private val dataStore: DataStore<ComplicationData> = app.aaps.wear.kusi.KusiChangeOnlyStore.wrap(DataStoreFactory.create(")
        // the only DataStore of the file: every update goes through the wrapper
        assertThat(Regex("DataStoreFactory\\.create\\(").findAll(repo).count()).isEqualTo(1)
    }

    @Test
    fun `the stock faces rebuild the chart through the gate`() {
        val face = source("watchfaces/utils/BaseWatchFace.kt")
        assertThat(face).contains("private val kusiChartGate = app.aaps.wear.kusi.KusiChartGate()")
        assertThat(face).contains("                    kusiSetupChartsIfChanged() // KUSI: wear battery\n                    setDataFields()")
        assertThat(face).contains(
            "if (isRenderOnly || kusiChartGate.shouldRebuild(complicationData, lowResMode, simpleUi.isEnabled(currentWatchMode), app.aaps.wear.kusi.KusiChartGate.style(sp, pointSize, highColor, lowColor, midColor, gridColor, basalBackgroundColor, basalCenterColor, bolusColor, carbColor))) setupCharts()"
        )
        // the colours the style holds are the ones setupCharts hands to BgGraphBuilder
        val build = face.substringAfter("fun setupCharts() {").substringBefore("\n    }\n")
        listOf("pointSize", "highColor", "lowColor", "midColor", "gridColor", "basalBackgroundColor", "basalCenterColor", "bolusColor", "carbColor").forEach { assertThat(build).contains(it) }
        // the stock faces build their chart from setColorDark() (end of every setDataFields()) only through the gate
        for (path in listOf("watchfaces/DigitalStyleWatchface.kt", "watchfaces/CustomWatchface.kt")) {
            val src = source(path)
            assertThat(src).contains("kusiSetupChartsIfChanged() // KUSI: wear battery (was setupCharts(); this runs at the end of every setDataFields())")
            assertThat(Regex("(?m)^\\s*setupCharts\\(\\)").findAll(src).count()).isEqualTo(0)
        }
        // the only ungated setupCharts() calls left: the first layout and the time frame tap
        assertThat(Regex("(?m)^\\s*setupCharts\\(\\)").findAll(face).count()).isEqualTo(2)
    }

    @Test
    fun `resend requests to the phone go through the debounce`() {
        val service = source("comm/DataLayerListenerServiceWear.kt")
        assertThat(service).contains("private val kusiResendDebounce = app.aaps.wear.kusi.KusiResendDebounce() // KUSI: wear battery")
        assertThat(service).contains("if (kusiResendDebounce.skip(it.payload, nodeKnown = transcriptionNodeId != null))")
        // sendMessage drops a message without a node: that is what nodeKnown mirrors
        assertThat(service).contains("} ?: aapsLogger.debug(LTag.WEAR, \"sendMessage: Ignoring message. No node selected.\")")
    }
}
