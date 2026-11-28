package app.aaps.implementation.maintenance.migration.kusi

import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.overview.graph.GraphConfig
import app.aaps.core.interfaces.overview.graph.SecondaryGraph
import app.aaps.core.interfaces.overview.graph.SeriesType
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.sharedPreferences.KeyValueStore
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.StringNonKey
import app.aaps.core.keys.interfaces.AppPlatform
import app.aaps.implementation.maintenance.migration.FileKeyValueStore
import app.aaps.implementation.maintenance.migration.PreferenceMigrations
import app.aaps.implementation.sharedPreferences.PreferencesImpl
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * KUSI: the overview graphs of AutoISF 3.2.1 on AAPS 3.4 (`graphconfig`) are carried over to the graph setup of the
 * port (`compose_graphconfig`) on the update in place and on a settings import. See [KusiGraphConfigMigration].
 * All setups here are made up.
 */
class KusiGraphConfigMigrationTest {

    private val old = KusiGraphConfigMigration.OLD_KEY
    private val new = KusiGraphConfigMigration.NEW_KEY
    private val logger = mock<AAPSLogger>()

    /** One 3.4 graph, as `OverviewMenusImpl` stored it: one flag per `CharType`, [on] set. */
    private fun graph(vararg on: String): List<Boolean> {
        on.forEach { require(it in KusiGraphConfigMigration.OLD_SERIES) { "no 3.4 series $it" } }
        return KusiGraphConfigMigration.OLD_SERIES.map { it in on }
    }

    /** The JSON Gson wrote for a list of graphs, BG graph first. */
    private fun stored(vararg graphs: List<Boolean>): String =
        graphs.joinToString(",", "[", "]") { flags -> flags.joinToString(",", "[", "]") }

    private fun migrated(vararg values: Pair<String, Any?>): FileKeyValueStore =
        FileKeyValueStore(mapOf(*values)).also { KusiGraphConfigMigration.migrate(it, logger) }

    private fun preferences(store: FileKeyValueStore): PreferencesImpl {
        val config = mock<Config>()
        whenever(config.APS).thenReturn(true)
        whenever(config.AAPSCLIENT).thenReturn(false)
        whenever(config.platform).thenReturn(AppPlatform.Android)
        return PreferencesImpl(store, { mock() }, { mock() }, { mock() }, mock(), config, mock())
    }

    private fun preferenceMigrations(): PreferenceMigrations {
        val config = mock<Config>()
        whenever(config.APS).thenReturn(true)
        val dateUtil = mock<DateUtil>()
        whenever(dateUtil.now()).thenReturn(1_700_000_000_000L)
        return PreferenceMigrations(logger, config, mock<PersistenceLayer>(), dateUtil, mock<ProfileUtil>())
    }

    /** A made-up AutoISF setup with one graph of every kind the conversion knows. */
    private val mixedSetup = stored(
        graph("PRE", "TREAT", "BAS", "ACT"),
        graph("FIN_ISF", "ACC_ISF", "BG_ISF"),
        graph("COB", "DEV"),
        graph("IOB", "IOB_TH"),
        graph("SEN", "HR", "STEPS")
    )

    private val mixedExpected = GraphConfig(
        bgOverlays = listOf(SeriesType.ACTIVITY, SeriesType.PREDICTIONS),
        iobOverlays = listOf(SeriesType.ACTIVITY, SeriesType.IOB_TH_EFFECTIVE),
        secondaryGraphs = listOf(
            SecondaryGraph(listOf(SeriesType.FINAL_ISF, SeriesType.ACCE_ISF, SeriesType.BG_ISF)),
            SecondaryGraph(listOf(SeriesType.COB, SeriesType.DEVIATIONS)),
            SecondaryGraph(listOf(SeriesType.SENSITIVITY, SeriesType.HEART_RATE))
        )
    )

    // ----- names and table -----

    @Test fun `the names are the 3_4 key and the key the port's graph repository reads`() {
        // OverviewStringKey.GraphConfig("graphconfig", "") of feature/kusi/3.4.2.6
        assertThat(old).isEqualTo("graphconfig")
        assertThat(new).isEqualTo("compose_graphconfig")
        assertThat(new).isEqualTo(StringNonKey.ComposeGraphConfig.key)
    }

    @Test fun `the 3_4 series are the 21 CharType entries of AutoISF 3_2_1, in their stored order`() {
        // OverviewMenus.CharType of feature/kusi/3.4.2.6 (and 3.4.0.0+aisf3.2.0), copied by hand
        assertThat(KusiGraphConfigMigration.OLD_SERIES).containsExactly(
            "PRE", "BG_PARAB", "TREAT", "BAS", "ABS", "IOB", "COB", "IOB_TH", "DEV", "BGI", "SEN",
            "VAR_SEN", "ACT", "DEVSLOPE", "HR", "STEPS", "FIN_ISF", "ACC_ISF", "BG_ISF", "PP_ISF", "DUR_ISF"
        ).inOrder()
    }

    @Test fun `every series of a 3_4 graph below BG becomes the same series of the port`() {
        val expected = mapOf(
            "ABS" to SeriesType.ABS_IOB, "COB" to SeriesType.COB, "DEV" to SeriesType.DEVIATIONS, "BGI" to SeriesType.BGI,
            "SEN" to SeriesType.SENSITIVITY, "VAR_SEN" to SeriesType.VAR_SENSITIVITY, "DEVSLOPE" to SeriesType.DEV_SLOPE,
            "HR" to SeriesType.HEART_RATE, "STEPS" to SeriesType.STEPS, "FIN_ISF" to SeriesType.FINAL_ISF,
            "ACC_ISF" to SeriesType.ACCE_ISF, "BG_ISF" to SeriesType.BG_ISF, "PP_ISF" to SeriesType.PP_ISF, "DUR_ISF" to SeriesType.DURA_ISF
        )
        for ((name, type) in expected) {
            val config = KusiGraphConfigMigration.convert(stored(graph(), graph(name)))!!.config
            assertThat(config.secondaryGraphs).containsExactly(SecondaryGraph(listOf(type)))
        }
    }

    @Test fun `the BG graph flags become the BG overlays of the port`() {
        assertThat(KusiGraphConfigMigration.convert(stored(graph("PRE")))!!.config.bgOverlays).containsExactly(SeriesType.PREDICTIONS)
        assertThat(KusiGraphConfigMigration.convert(stored(graph("BG_PARAB")))!!.config.bgOverlays).containsExactly(SeriesType.BG_PARABOLA)
        assertThat(KusiGraphConfigMigration.convert(stored(graph("ACT")))!!.config.bgOverlays).containsExactly(SeriesType.ACTIVITY)
        assertThat(KusiGraphConfigMigration.convert(stored(graph("BG_PARAB", "PRE", "ACT")))!!.config.bgOverlays)
            .containsExactly(SeriesType.ACTIVITY, SeriesType.PREDICTIONS, SeriesType.BG_PARABOLA).inOrder()
        assertThat(KusiGraphConfigMigration.convert(stored(graph()))!!.config.bgOverlays).isEmpty()
    }

    // ----- a whole setup -----

    @Test fun `a mixed setup comes over graph by graph`() {
        val converted = KusiGraphConfigMigration.convert(mixedSetup)!!
        assertThat(converted.config).isEqualTo(mixedExpected)
        assertThat(converted.notCarried).containsExactly("TREAT (always shown)", "BAS (always shown)", "STEPS (more than two in a graph)")
    }

    @Test fun `AutoISF factors share one graph, two of them like the others`() {
        val config = KusiGraphConfigMigration.convert(stored(graph("PRE", "BG_PARAB", "ACT"), graph("PP_ISF", "DUR_ISF"), graph("FIN_ISF")))!!.config
        assertThat(config.secondaryGraphs).containsExactly(
            SecondaryGraph(listOf(SeriesType.PP_ISF, SeriesType.DURA_ISF)),
            SecondaryGraph(listOf(SeriesType.FINAL_ISF))
        ).inOrder()
        assertThat(config.bgOverlays).containsExactly(SeriesType.ACTIVITY, SeriesType.PREDICTIONS, SeriesType.BG_PARABOLA).inOrder()
        assertThat(config.iobOverlays).containsExactly(SeriesType.ACTIVITY)
    }

    @Test fun `without graphs below BG in 3_4 the port shows none, not its COB default`() {
        val config = KusiGraphConfigMigration.convert(stored(graph("PRE", "ACT"), graph(), graph()))!!.config
        assertThat(config.secondaryGraphs).isEmpty()
    }

    @Test fun `activity switched off in 3_4 stays off, also on the IOB graph of the port`() {
        val config = KusiGraphConfigMigration.convert(stored(graph("PRE"), graph("COB")))!!.config
        assertThat(config.bgOverlays).containsExactly(SeriesType.PREDICTIONS)
        assertThat(config.iobOverlays).isEmpty()
    }

    @Test fun `heights are the port's default`() {
        val config = KusiGraphConfigMigration.convert(mixedSetup)!!.config
        assertThat(config.bgHeight).isEqualTo(GraphConfig.DEFAULT_GRAPH_HEIGHT_DP)
        assertThat(config.iobHeight).isEqualTo(GraphConfig.DEFAULT_GRAPH_HEIGHT_DP)
        assertThat(config.secondaryGraphs.map { it.height }.toSet()).containsExactly(GraphConfig.DEFAULT_GRAPH_HEIGHT_DP)
    }

    // ----- series the port has no place for -----

    @Test fun `IOB is the fixed graph of the port - a graph with IOB only is not repeated, IOB beside others is left out`() {
        val config = KusiGraphConfigMigration.convert(stored(graph("ACT"), graph("IOB"), graph("IOB", "COB")))!!.config
        assertThat(config.secondaryGraphs).containsExactly(SecondaryGraph(listOf(SeriesType.COB)))
        assertThat(config.secondaryGraphs.flatMap { it.series }).doesNotContain(SeriesType.IOB)
    }

    @Test fun `iobTH goes onto the IOB graph, wherever it was in 3_4`() {
        val config = KusiGraphConfigMigration.convert(stored(graph("ACT"), graph("FIN_ISF", "IOB_TH")))!!.config
        assertThat(config.iobOverlays).containsExactly(SeriesType.ACTIVITY, SeriesType.IOB_TH_EFFECTIVE).inOrder()
        assertThat(config.secondaryGraphs).containsExactly(SecondaryGraph(listOf(SeriesType.FINAL_ISF)))
    }

    @Test fun `flags 3_4 did not draw where they were set are not taken`() {
        // 3.4 drew only BG flags on the BG graph and only the other flags on the graphs below it
        val config = KusiGraphConfigMigration.convert(stored(graph("PRE", "COB", "FIN_ISF"), graph("ACT", "BG_PARAB", "TREAT", "BAS")))!!.config
        assertThat(config.bgOverlays).containsExactly(SeriesType.PREDICTIONS)
        assertThat(config.secondaryGraphs).isEmpty()
    }

    @Test fun `a graph with more than two series that are not all AutoISF keeps the first two, in the 3_4 order`() {
        val converted = KusiGraphConfigMigration.convert(stored(graph(), graph("STEPS", "COB", "HR", "DEV")))!!
        assertThat(converted.config.secondaryGraphs).containsExactly(SecondaryGraph(listOf(SeriesType.COB, SeriesType.DEVIATIONS)))
        assertThat(converted.notCarried).containsExactly("HEART_RATE (more than two in a graph)", "STEPS (more than two in a graph)")
    }

    // ----- what is not a 3.4 setup -----

    @Test fun `garbage is not converted - removed, the port's default graphs apply`() {
        val garbage = listOf<Any?>(
            "", "  ", "not json", "{}", "[]", "[1,2]", "{\"bgOverlays\":[]}", "[[true,false]]",
            stored(graph("PRE")).replaceFirst("true", "1"),            // a number for a flag
            stored(graph("PRE")).replaceFirst("true", "\"true\""),     // text for a flag
            stored(graph("PRE")).replaceFirst("true", "null"),
            stored(graph("PRE"), graph("COB")).dropLast(1),            // cut short
            stored(graph("PRE"), graph("COB").dropLast(1)),            // one graph a flag short
            5, true, 1.5, null
        )
        for (raw in garbage) {
            assertThat(KusiGraphConfigMigration.convert(raw)).isNull()
            val store = migrated(old to raw, "units" to "mmol")
            assertThat(store.contains(new)).isFalse()
            assertThat(store.contains(old)).isFalse()
            assertThat(store.getAll()["units"]).isEqualTo("mmol")
        }
    }

    @Test fun `a graph with a series 3_4 of AutoISF did not have is not read with this table`() {
        // 22 flags: a build with one more CharType. 3.4 itself threw such a setup away.
        val oneMore = stored(graph("PRE", "ACT") + true, graph("COB") + false)
        assertThat(KusiGraphConfigMigration.convert(oneMore)).isNull()
        assertThat(migrated(old to oneMore).contains(new)).isFalse()
    }

    @Test fun `a setup of stock AAPS 3_4 (14 flags, another order) is not read with the AutoISF table`() {
        // CharType of 3.4.2.6: PRE, TREAT, BAS, ABS, IOB, COB, DEV, BGI, SEN, VAR_SEN, ACT, DEVSLOPE, HR, STEPS
        val stock = "[[true,true,true,false,false,false,false,false,false,false,true,false,false,false],[false,false,false,false,true,false,false,false,false,false,false,false,false,false]]"
        assertThat(KusiGraphConfigMigration.convert(stock)).isNull()
    }

    // ----- once, and never over a choice made in the port -----

    @Test fun `without the 3_4 key nothing happens`() {
        assertThat(migrated().getAll()).isEmpty()
        val port = KusiGraphConfigMigration.toJson(GraphConfig())
        assertThat(migrated(new to port).getAll()).containsExactly(new, port)
        verify(logger, never()).info(any<LTag>(), any<String>())
        verify(logger, never()).warn(any<LTag>(), any<String>())
    }

    @Test fun `a setup made in the port wins - the 3_4 value is removed without use`() {
        val port = KusiGraphConfigMigration.toJson(GraphConfig(secondaryGraphs = listOf(SecondaryGraph(listOf(SeriesType.STEPS)))))
        val store = migrated(old to mixedSetup, new to port)
        assertThat(store.getAll()[new]).isEqualTo(port)
        assertThat(store.contains(old)).isFalse()
    }

    @Test fun `an empty value of the port counts as not set`() {
        val store = migrated(old to mixedSetup, new to "")
        assertThat(store.getAll()[new]).isEqualTo(KusiGraphConfigMigration.toJson(mixedExpected))
    }

    @Test fun `it runs once - a later change in the port is not overwritten on the next start`() {
        val store = migrated(old to mixedSetup)
        assertThat(store.getAll()[new]).isEqualTo(KusiGraphConfigMigration.toJson(mixedExpected))
        val changed = KusiGraphConfigMigration.toJson(GraphConfig())
        store.putString(new, changed)
        KusiGraphConfigMigration.migrate(store, logger)
        assertThat(store.getAll()[new]).isEqualTo(changed)
        assertThat(store.contains(old)).isFalse()
    }

    @Test fun `already converted - a second run changes nothing`() {
        val store = migrated(old to mixedSetup)
        val first = store.getAll()
        KusiGraphConfigMigration.migrate(store, logger)
        assertThat(store.getAll()).isEqualTo(first)
    }

    @Test fun `one log line for the converted setting, naming what came over and what did not`() {
        migrated(old to mixedSetup)
        val line = argumentCaptor<String>()
        verify(logger, times(1)).info(eq(LTag.CORE), line.capture())
        assertThat(line.firstValue).contains("'graphconfig'")
        assertThat(line.firstValue).contains("'compose_graphconfig'")
        assertThat(line.firstValue).contains("[FINAL_ISF+ACCE_ISF+BG_ISF] [COB+DEVIATIONS] [SENSITIVITY+HEART_RATE]")
        assertThat(line.firstValue).contains("not carried: TREAT (always shown), BAS (always shown), STEPS (more than two in a graph)")
        verify(logger, never()).warn(any<LTag>(), any<String>())
        verify(logger, never()).error(any<LTag>(), any<String>(), any<Throwable>())
    }

    // ----- an error never stops the app from starting -----

    /** A store that holds a 3.4 setup and nothing of the port, every call the migration makes stubbed. */
    private fun storeWithOldSetup(): KeyValueStore = mock<KeyValueStore>().also {
        whenever(it.contains(old)).thenReturn(true)
        whenever(it.getAll()).thenReturn(mapOf(old to mixedSetup))
        whenever(it.getString(new, "")).thenReturn("")
    }

    private fun verifyOneErrorLogged() {
        verify(logger, times(1)).error(eq(LTag.CORE), any<String>(), any<Throwable>())
    }

    @Test fun `a store that fails on reading - returns normally, logs the error, the old name is removed, nothing written`() {
        val store = storeWithOldSetup()
        whenever(store.getAll()).thenThrow(IllegalStateException("made-up read error"))
        KusiGraphConfigMigration.migrate(store, logger)
        verify(store).remove(old)
        verify(store, never()).putString(any(), any())
        verifyOneErrorLogged()
    }

    @Test fun `a store that fails on writing the port's setup - returns normally, logs the error, the old name is removed`() {
        val store = storeWithOldSetup()
        doThrow(IllegalStateException("made-up write error")).whenever(store).putString(eq(new), any())
        KusiGraphConfigMigration.migrate(store, logger)
        verify(store).remove(old)
        verifyOneErrorLogged()
    }

    @Test fun `a store that fails on removing the old name - returns normally, logs the error`() {
        val store = storeWithOldSetup()
        doThrow(IllegalStateException("made-up remove error")).whenever(store).remove(old)
        KusiGraphConfigMigration.migrate(store, logger)
        verifyOneErrorLogged()
    }

    @Test fun `a store that fails on asking for the old name - returns normally, logs the error`() {
        val store = mock<KeyValueStore>()
        whenever(store.contains(old)).thenThrow(IllegalStateException("made-up error"))
        KusiGraphConfigMigration.migrate(store, logger)
        verify(store, never()).putString(any(), any())
        verifyOneErrorLogged()
    }

    @Test fun `the stubbed store converts normally when nothing fails - the error tests test the error, not the stubs`() {
        val store = storeWithOldSetup()
        KusiGraphConfigMigration.migrate(store, logger)
        verify(store).putString(new, KusiGraphConfigMigration.toJson(mixedExpected))
        verify(store).remove(old)
        verify(logger, never()).error(any<LTag>(), any<String>(), any<Throwable>())
    }

    // ----- the whole way -----

    @Test fun `the whole way on an update in place - migrations at the start, then what Preferences hands the graph repository`() = runTest {
        val store = FileKeyValueStore(mapOf("simple_mode" to false, old to mixedSetup, "smbmaxminutes" to 240))
        preferenceMigrations().migrate(store)
        assertThat(preferences(store).get(StringNonKey.ComposeGraphConfig)).isEqualTo(KusiGraphConfigMigration.toJson(mixedExpected))
        assertThat(store.contains(old)).isFalse()
        assertThat(store.getAll()["smbmaxminutes"]).isEqualTo(240)
    }

    @Test fun `the whole way on an import of a 3_4 export file, where every value is text`() = runTest {
        val store = FileKeyValueStore(mapOf("simple_mode" to "false", old to mixedSetup))
        preferenceMigrations().migrate(store)
        assertThat(store.asTextMap()[new]).isEqualTo(KusiGraphConfigMigration.toJson(mixedExpected))
        assertThat(store.asTextMap().containsKey(old)).isFalse()
    }

    @Test fun `a user without a 3_4 setup gets the port's default graphs`() = runTest {
        val store = FileKeyValueStore(mapOf("simple_mode" to false))
        preferenceMigrations().migrate(store)
        assertThat(store.contains(new)).isFalse()
        assertThat(preferences(store).get(StringNonKey.ComposeGraphConfig)).isEmpty()
    }

    @Test fun `the setup is exported, the old name is not`() {
        val prefs = preferences(FileKeyValueStore(mapOf(new to KusiGraphConfigMigration.toJson(mixedExpected))))
        assertThat(prefs.isExportableKey(new)).isTrue()
        assertThat(prefs.isExportableKey(old)).isFalse()
    }
}
