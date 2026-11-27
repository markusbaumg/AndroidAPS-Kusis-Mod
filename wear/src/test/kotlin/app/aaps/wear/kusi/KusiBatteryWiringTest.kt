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
        assertThat(face).contains("if (kusiChartGate.shouldRebuild(data, lowResMode, simpleUi.isEnabled(currentWatchMode))) setupCharts() // KUSI: wear battery")
        assertThat(face).contains("if (kusiChartGate.shouldRebuild(complicationData, lowResMode, false)) setupCharts() // KUSI: wear battery")
    }

    @Test
    fun `resend requests to the phone go through the debounce`() {
        val service = source("comm/DataLayerListenerServiceWear.kt")
        assertThat(service).contains("private val kusiResendDebounce = app.aaps.wear.kusi.KusiResendDebounce() // KUSI: wear battery")
        assertThat(service).contains("if (kusiResendDebounce.skip(it.payload))")
    }
}
