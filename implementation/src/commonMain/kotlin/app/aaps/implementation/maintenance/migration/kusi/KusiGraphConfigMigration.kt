package app.aaps.implementation.maintenance.migration.kusi

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.overview.graph.GraphConfig
import app.aaps.core.interfaces.overview.graph.SecondaryGraph
import app.aaps.core.interfaces.overview.graph.SeriesType
import app.aaps.core.interfaces.sharedPreferences.KeyValueStore
import app.aaps.core.keys.StringNonKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * KUSI: carries the overview graph setup of AutoISF 3.2.1 on AAPS 3.4 (`graphconfig`) over to the graph setup of
 * the port (`compose_graphconfig`, read by `GraphConfigRepositoryImpl`), once. Display only: nothing here is read
 * by the loop.
 *
 * ## What 3.4 stored
 *
 * `OverviewMenusImpl.storeGraphConfig` wrote, with Gson, one array of booleans per graph: the first is the BG
 * graph, the others are the graphs below it (at most four). Each array has one flag per `OverviewMenus.CharType`
 * of the AutoISF fork, 21, in the order of [OLD_SERIES]. The BG graph draws only its BG flags (predictions,
 * parabola, therapy events, basal, activity), a graph below only its other flags (`OverviewFragment.updateGraph`).
 * A config whose arrays are not all 21 long was thrown away by 3.4 itself (`loadGraphConfig`); stock AAPS 3.4
 * has 14 flags in another order, so the length also keeps a stock file from being read with this table.
 *
 * ## What the port has
 *
 * A fixed BG graph with overlays (activity, predictions, parabola), a fixed IOB graph (IOB, bolus marks, basal
 * as a flipped overlay) with overlays (activity, iobTH), and up to five graphs below, each with at most two
 * series, any number when all are AutoISF series (`GraphConfigRepositoryImpl.parseSeriesArray`).
 *
 * ## What this does
 *
 * When the old name is there it is removed in every case, so this runs once; the 3.4 settings file the port
 * keeps for one release still holds it. Then:
 *
 * - the new name holds a setup already: that is a choice made in the port (or this ran before), it wins.
 * - the old value is a 3.4 setup: it is converted and written, with one log line saying what came over.
 *   - BG graph: predictions, parabola and activity become the BG overlays. Therapy events and basal have no
 *     switch in the port: therapy events are always in the belt above the BG graph, basal always in the IOB graph.
 *   - graphs below: each one with the same series, in the 3.4 order. IOB is the fixed IOB graph of the port, so
 *     it is left out (a graph with IOB only is not repeated); iobTH goes onto the IOB graph, the only place the
 *     port offers it. A graph that keeps more than two series and is not all AutoISF keeps the first two (the
 *     port reads no more).
 *   - the activity overlay of the IOB graph (on by default in the port) follows the activity switch of 3.4: 3.4
 *     had no IOB graph, and whoever turned the activity curve off there does not get it back on this one.
 * - the old value is not a 3.4 setup (no JSON, not 21 flags per graph, not booleans): nothing is written, the
 *   port's default graphs apply, with a warning. 3.4 showed its default graphs for such a value too.
 *
 * It runs with the other preference migrations, on every start and on every settings import, guarded by its own
 * data. On an import it therefore also takes the graphs of a 3.4 export file.
 */
object KusiGraphConfigMigration {

    /** `OverviewStringKey.GraphConfig.key` of AAPS 3.4. */
    const val OLD_KEY = "graphconfig"
    val NEW_KEY = StringNonKey.ComposeGraphConfig.key

    /** `OverviewMenus.CharType` of AutoISF 3.2.1 on AAPS 3.4 (kusi 3.4.2.6, and the same in AutoISF 3.2.0), in stored order. */
    val OLD_SERIES = listOf(
        "PRE", "BG_PARAB", "TREAT", "BAS", "ABS", "IOB", "COB", "IOB_TH", "DEV", "BGI", "SEN",
        "VAR_SEN", "ACT", "DEVSLOPE", "HR", "STEPS", "FIN_ISF", "ACC_ISF", "BG_ISF", "PP_ISF", "DUR_ISF"
    )

    /** The flags 3.4 drew on the BG graph that are BG overlays of the port, in the order the port lists them. */
    private val BG_OVERLAYS = linkedMapOf("ACT" to SeriesType.ACTIVITY, "PRE" to SeriesType.PREDICTIONS, "BG_PARAB" to SeriesType.BG_PARABOLA)

    /** The flags 3.4 drew on the BG graph that have no switch in the port. */
    private val BG_FIXED = setOf("TREAT", "BAS")

    /** The flags 3.4 drew on a graph below that are series of a graph below in the port. */
    private val SECONDARY = mapOf(
        "ABS" to SeriesType.ABS_IOB,
        "COB" to SeriesType.COB,
        "DEV" to SeriesType.DEVIATIONS,
        "BGI" to SeriesType.BGI,
        "SEN" to SeriesType.SENSITIVITY,
        "VAR_SEN" to SeriesType.VAR_SENSITIVITY,
        "DEVSLOPE" to SeriesType.DEV_SLOPE,
        "HR" to SeriesType.HEART_RATE,
        "STEPS" to SeriesType.STEPS,
        "FIN_ISF" to SeriesType.FINAL_ISF,
        "ACC_ISF" to SeriesType.ACCE_ISF,
        "BG_ISF" to SeriesType.BG_ISF,
        "PP_ISF" to SeriesType.PP_ISF,
        "DUR_ISF" to SeriesType.DURA_ISF
    )

    /** The result of a conversion: the setup of the port, and the 3.4 series it has no place for. */
    data class Converted(val config: GraphConfig, val notCarried: List<String>)

    /**
     * Never throws. It runs inside `MainApp`'s start, where an exception would stop the plugins and the loop from
     * starting (`config.initFailed`), and the graph setup is not worth that: on any error it logs it, removes the
     * old name all the same (so it still runs once) and the port's default graphs apply.
     */
    fun migrate(sp: KeyValueStore, aapsLogger: AAPSLogger) {
        try {
            if (!sp.contains(OLD_KEY)) return
            try {
                migrateOnce(sp, aapsLogger)
            } finally {
                sp.remove(OLD_KEY)
            }
        } catch (e: Exception) {
            aapsLogger.error(LTag.CORE, "KUSI: '$OLD_KEY' of 3.4 not migrated because of an error, the graphs are the port's default", e)
        }
    }

    private fun migrateOnce(sp: KeyValueStore, aapsLogger: AAPSLogger) {
        val raw = sp.getAll()[OLD_KEY]
        if (sp.getString(NEW_KEY, "").isNotBlank()) {
            aapsLogger.info(LTag.CORE, "KUSI: '$NEW_KEY' is set already, '$OLD_KEY' of 3.4 removed without use")
            return
        }
        val converted = convert(raw)
        if (converted == null) {
            aapsLogger.warn(LTag.CORE, "KUSI: not migrating '$OLD_KEY': not a graph setup of AutoISF 3.2 on 3.4. Removed, the graphs are the port's default.")
            return
        }
        sp.putString(NEW_KEY, toJson(converted.config))
        aapsLogger.info(LTag.CORE, "KUSI: migrated '$OLD_KEY' of 3.4 to '$NEW_KEY': ${describe(converted)}")
    }

    /** The 3.4 setup in [raw] as the setup of the port, or null when [raw] is not one. */
    fun convert(raw: Any?): Converted? {
        val graphs = parse(raw) ?: return null
        val notCarried = mutableListOf<String>()
        val main = graphs.first()
        val bgOverlays = BG_OVERLAYS.filterKeys { it in main }.values.toList()
        notCarried += BG_FIXED.filter { it in main }.map { "$it (always shown)" }

        var iobTh = false
        val secondary = mutableListOf<SecondaryGraph>()
        for (flags in graphs.drop(1)) {
            if ("IOB_TH" in flags) iobTh = true
            val series = OLD_SERIES.mapNotNull { if (it in flags) SECONDARY[it] else null }
            if (series.isEmpty()) continue
            val kept = if (series.all { it in GraphConfig.ISF_COMPANION_TYPES }) series else series.take(2)
            notCarried += series.drop(kept.size).map { "${it.name} (more than two in a graph)" }
            secondary += SecondaryGraph(kept)
        }
        notCarried += secondary.drop(GraphConfig.MAX_SECONDARY_GRAPHS).flatMap { g -> g.series.map { "${it.name} (more than ${GraphConfig.MAX_SECONDARY_GRAPHS} graphs)" } }

        val iobOverlays = listOfNotNull(SeriesType.ACTIVITY.takeIf { "ACT" in main }, SeriesType.IOB_TH_EFFECTIVE.takeIf { iobTh })
        return Converted(
            GraphConfig(bgOverlays = bgOverlays, iobOverlays = iobOverlays, secondaryGraphs = secondary.take(GraphConfig.MAX_SECONDARY_GRAPHS)),
            notCarried
        )
    }

    /**
     * The flags of each 3.4 graph, as the names of [OLD_SERIES] that are on, or null when [raw] is no 3.4 setup.
     * At least one graph, the BG graph.
     */
    private fun parse(raw: Any?): List<Set<String>>? {
        val text = (raw as? String)?.takeIf { it.isNotBlank() } ?: return null
        val graphs = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonArray ?: return null
        if (graphs.isEmpty()) return null
        return graphs.map { graph ->
            val flags = graph as? JsonArray ?: return null
            if (flags.size != OLD_SERIES.size) return null
            flags.mapIndexedNotNull { index, flag ->
                val on = (flag as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: return null
                if (on) OLD_SERIES[index] else null
            }.toSet()
        }
    }

    /**
     * [config] in the stored form of the port. The same as `GraphConfigRepositoryImpl.toJson`, which `:implementation`
     * cannot reach; `KusiGraphConfigFormatTest` in `:app` reads it back with `GraphConfigRepositoryImpl.fromJson`.
     */
    fun toJson(config: GraphConfig): String =
        buildJsonObject {
            put("bgOverlays", buildJsonArray { config.bgOverlays.forEach { add(it.name) } })
            put("iobOverlays", buildJsonArray { config.iobOverlays.forEach { add(it.name) } })
            put("bgHeight", config.bgHeight)
            put("iobHeight", config.iobHeight)
            put("secondaryGraphs", buildJsonArray {
                for (graph in config.secondaryGraphs) addJsonObject {
                    put("series", buildJsonArray { graph.series.forEach { add(it.name) } })
                    put("height", graph.height)
                }
            })
        }.toString()

    private fun describe(converted: Converted): String {
        val config = converted.config
        val graphs = config.secondaryGraphs.joinToString(" ") { g -> g.series.joinToString("+", "[", "]") }.ifEmpty { "none" }
        val rest = if (converted.notCarried.isEmpty()) "" else "; not carried: ${converted.notCarried.joinToString()}"
        return "BG overlays ${config.bgOverlays}, IOB overlays ${config.iobOverlays}, graphs below $graphs$rest"
    }
}
