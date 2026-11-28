package app.aaps.kusi

import app.aaps.core.interfaces.overview.graph.GraphConfig
import app.aaps.core.interfaces.overview.graph.SecondaryGraph
import app.aaps.core.interfaces.overview.graph.SeriesType
import app.aaps.core.keys.interfaces.NonPreferenceKey
import app.aaps.di.metro.AppRootGraph
import app.aaps.implementation.maintenance.migration.kusi.KusiGraphConfigMigration
import app.aaps.shared.tests.aapsClassesOnClasspath
import app.aaps.ui.compose.overview.graphs.GraphConfigRepositoryImpl
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI: graph-config. `KusiGraphConfigMigration` (`:implementation`) writes the graph setup of the port without
 * reaching its reader, `GraphConfigRepositoryImpl` (`:ui`). Only `:app` sees both, so only here can it be checked that
 * the port reads back exactly what the migration means, and that a port update that changes the format fails here.
 * The 3.4 setups are made up.
 */
class KusiGraphConfigFormatTest {

    private fun stored(vararg graphs: Set<String>): String =
        graphs.joinToString(",", "[", "]") { on -> KusiGraphConfigMigration.OLD_SERIES.joinToString(",", "[", "]") { (it in on).toString() } }

    private val configs = listOf(
        GraphConfig(),
        GraphConfig(bgOverlays = emptyList(), iobOverlays = emptyList(), secondaryGraphs = emptyList()),
        GraphConfig(
            bgOverlays = listOf(SeriesType.ACTIVITY, SeriesType.PREDICTIONS, SeriesType.BG_PARABOLA),
            iobOverlays = listOf(SeriesType.ACTIVITY, SeriesType.IOB_TH_EFFECTIVE),
            secondaryGraphs = listOf(
                SecondaryGraph(listOf(SeriesType.FINAL_ISF, SeriesType.ACCE_ISF, SeriesType.BG_ISF, SeriesType.PP_ISF)),
                SecondaryGraph(listOf(SeriesType.COB, SeriesType.DEVIATIONS)),
                SecondaryGraph(listOf(SeriesType.STEPS))
            )
        )
    )

    @Test fun `the migration writes the very text the port's repository writes`() {
        for (config in configs) assertThat(KusiGraphConfigMigration.toJson(config)).isEqualTo(GraphConfigRepositoryImpl.toJson(config))
    }

    @Test fun `the port reads back what the migration wrote`() {
        for (config in configs) assertThat(GraphConfigRepositoryImpl.fromJson(KusiGraphConfigMigration.toJson(config))).isEqualTo(config)
    }

    @Test fun `a converted 3_4 setup reaches the overview as converted`() {
        val setups = listOf(
            stored(setOf("PRE", "BG_PARAB", "TREAT", "BAS", "ACT"), setOf("PP_ISF", "DUR_ISF"), setOf("BG_ISF"), setOf("FIN_ISF")),
            stored(setOf("PRE", "ACT"), setOf("IOB", "COB"), setOf("IOB", "IOB_TH"), setOf("SEN", "HR", "STEPS", "DEV")),
            stored(setOf("PRE"))
        )
        for (setup in setups) {
            val converted = KusiGraphConfigMigration.convert(setup)!!.config
            assertThat(GraphConfigRepositoryImpl.fromJson(KusiGraphConfigMigration.toJson(converted))).isEqualTo(converted)
        }
    }

    @Test fun `the old name is no key of this build, the new one is`() {
        val keys = aapsClassesOnClasspath(listOf(AppRootGraph::class.java))
            .filter { NonPreferenceKey::class.java.isAssignableFrom(it) && it.isEnum }
            .flatMap { it.enumConstants.orEmpty().toList() }
            .filterIsInstance<NonPreferenceKey>()
            .map { it.key }
        assertThat(keys).contains(KusiGraphConfigMigration.NEW_KEY)
        assertThat(keys).doesNotContain(KusiGraphConfigMigration.OLD_KEY)
    }
}
