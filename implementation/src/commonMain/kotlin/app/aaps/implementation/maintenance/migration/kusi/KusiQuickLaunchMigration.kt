package app.aaps.implementation.maintenance.migration.kusi

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.sharedPreferences.KeyValueStore
import app.aaps.core.keys.StringNonKey
import app.aaps.core.keys.kusi.KusiQuickLaunchBooleanNonKey
import app.aaps.implementation.maintenance.migration.LegacyPreferenceValue
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

/**
 * KUSI: quick-launch. Puts the one-tap buttons of the 3.4 overview on the quick-launch toolbar of the port, once.
 * Display only: a toolbar button opens the same dialog as the Treatments sheet does; no dialog, bolus or wizard logic
 * is touched, and nothing here is read by the loop.
 *
 * ## What 3.4 had
 *
 * Buttons below the graphs, each behind a switch of the overview settings (`BooleanKey.OverviewShow*Button`), in the
 * order of `overview_buttons_layout.xml`: Treatment, Insulin, Carbs, Wizard (calculator), Calibration, CGM. For example
 * Insulin, Carbs and Wizard on, the other three off.
 *
 * ## What the port has
 *
 * The same six switches, but they only choose the buttons of the Treatments sheet now; that stays as it is. The
 * overview has a toolbar instead, `quick_launch_actions` (`StringNonKey.QuickLaunchActions`), read by
 * `QuickLaunchSerializer.fromJson` in `:ui`. Its stock default text names `wizard`, which is no action type (the
 * wizard's is `bolus_wizard`), so the stock toolbar shows only the gear. The default and the type are left as they are.
 *
 * ## Which store is a 3.4 store
 *
 * 3.4 wrote the switches of its settings screen all at once, the first time the screen was opened (its
 * `AdaptiveSwitchPreference` sets a default value, which androidx stores). 4.x writes one only when it is changed in
 * the Treatments-sheet settings. So a store holding the four switches 3.4 showed on every build ([SIGNATURE]:
 * Treatment, Insulin, Carbs, Wizard; CGM and calibration were hidden on a client) is taken for a 3.4 store. A fresh
 * 4.x install has none, and gets them only one by one. Nothing is written into a store without them, not even
 * [DONE_KEY]: like every migration of the list, this one is guarded by its own data, and an empty store gains nothing
 * (`PreferenceMigrationsTest`). A store that holds some of the switches but not all four gets one debug line naming
 * the missing ones, so the log says why nothing was carried over.
 *
 * Accepted limit: a fresh 4.x install keeps the stock toolbar only while at least one of the four has never been
 * changed in the Treatments-sheet settings. Once all four have been changed (and the toolbar never set, which the
 * port does not write for the stock default), that store looks like a 3.4 store, and the next start puts the switches
 * that are on onto the toolbar, once. Display only: the same buttons as the Treatments sheet, and the toolbar setup
 * changes them. Not the case of an update from 3.4: such a store holds all four, so [DONE_KEY] is set at the first start
 * after the update. Telling the two apart would need a 3.x-only key that every 3.4 store holds, and a wrong guess there
 * would cost an updated 3.4 install its buttons.
 *
 * ## What this does
 *
 * When [DONE_KEY] is absent and the store holds [SIGNATURE], and in that case it then sets [DONE_KEY], so this runs
 * once:
 *
 * - `quick_launch_actions` is in the store: the owner (or an import) has set the toolbar, it is left as it is.
 * - else the switches stored as on, in the 3.4 order, become toolbar actions, with the gear last (where the reader
 *   puts it anyway), in the text `QuickLaunchSerializer.toJson` writes. The example above: Insulin, Carbs, Bolus wizard, gear.
 * - all switches off: nothing is written, the stock toolbar stays. A switch that is not a boolean counts as off, with
 *   a warning.
 *
 * Simple mode of 3.4 (which showed Insulin, Carbs and Wizard whatever was stored) is not looked at; the owner does not
 * use it. It runs with the other preference migrations, on every start and on every settings import. A 3.4 settings
 * file does not carry [DONE_KEY], so an import of one brings its buttons as the update in place does; a file of this
 * build that held the switches carries it and is left alone.
 *
 * Never throws, like `KusiGraphConfigMigration`: it runs inside `MainApp`'s start, where an exception would keep the
 * plugins and the loop from starting (`config.initFailed`). An error is logged and the stock toolbar applies; once the
 * store has been read, [DONE_KEY] is set all the same.
 */
object KusiQuickLaunchMigration {

    val DONE_KEY = KusiQuickLaunchBooleanNonKey.Migrated.key
    val NEW_KEY = StringNonKey.QuickLaunchActions.key

    /** A one-tap button of the 3.4 overview: the name of its switch, and the type of the toolbar action of the port. */
    data class OldButton(val key: String, val typeId: String)

    /**
     * In the order of the 3.4 overview. The types are `QuickLaunchAction.typeId` (`ElementType.name.lowercase()`);
     * `KusiQuickLaunchFormatTest` in `:app` pins them against the port's actions.
     */
    val OLD_BUTTONS = listOf(
        OldButton("show_treatment_button", "treatment"),
        OldButton("show_insulin_button", "insulin"),
        OldButton("show_carbs_button", "carbs"),
        OldButton("show_wizard_button", "bolus_wizard"),
        OldButton("show_calibration_button", "calibration"),
        OldButton("show_cgm_button", "cgm_xdrip")
    )

    /** The switches 3.4 stored together on every build: a store holding all of them is a 3.4 store. */
    val SIGNATURE = listOf("show_treatment_button", "show_insulin_button", "show_carbs_button", "show_wizard_button")

    /** `QuickLaunchAction.QuickLaunchConfig.typeId`: the gear that opens the toolbar setup. */
    const val GEAR = "quick_launch_config"

    fun migrate(sp: KeyValueStore, aapsLogger: AAPSLogger) {
        try {
            if (sp.contains(DONE_KEY)) return
            val values = sp.getAll()
            val missing = SIGNATURE.filter { it !in values }
            if (missing.isNotEmpty()) {
                // Says why there is no carry-over line in a store that holds some of the switches; silent on an empty one.
                if (OLD_BUTTONS.any { it.key in values })
                    aapsLogger.debug(LTag.CORE, "KUSI: quick-launch: not a 3.4 store (missing ${missing.joinToString()}), the toolbar is left at the port's default")
                return
            }
            try {
                migrateOnce(sp, values, aapsLogger)
            } finally {
                sp.putBoolean(DONE_KEY, true)
            }
        } catch (e: Exception) {
            aapsLogger.error(LTag.CORE, "KUSI: quick-launch: 3.4 overview buttons not carried over because of an error, the toolbar is the port's default", e)
        }
    }

    private fun migrateOnce(sp: KeyValueStore, values: Map<String, *>, aapsLogger: AAPSLogger) {
        if (NEW_KEY in values) {
            aapsLogger.info(LTag.CORE, "KUSI: quick-launch: '$NEW_KEY' is set already, left as it is")
            return
        }
        val unreadable = OLD_BUTTONS.filter { it.key in values && LegacyPreferenceValue.asBoolean(values[it.key]) == null }
        if (unreadable.isNotEmpty())
            aapsLogger.warn(LTag.CORE, "KUSI: quick-launch: not on/off, counted as off: ${unreadable.joinToString { "'${it.key}' (${LegacyPreferenceValue.describeType(values[it.key])})" }}")
        val actions = convert(values)
        if (actions == null) {
            aapsLogger.info(LTag.CORE, "KUSI: quick-launch: no 3.4 overview button on, the toolbar stays the port's default")
            return
        }
        val json = toJson(actions)
        sp.putString(NEW_KEY, json)
        aapsLogger.info(LTag.CORE, "KUSI: quick-launch: 3.4 overview buttons carried over to '$NEW_KEY' = $json")
    }

    /** The toolbar types for the 3.4 switches in [values], gear last, or null when no switch is stored as on. */
    fun convert(values: Map<String, *>): List<String>? {
        val on = OLD_BUTTONS.filter { LegacyPreferenceValue.asBoolean(values[it.key]) == true }
        if (on.isEmpty()) return null
        return on.map { it.typeId } + GEAR
    }

    /**
     * [typeIds] in the stored form of the port: what `QuickLaunchSerializer.toJson` writes for static actions, which
     * `:implementation` cannot reach. `KusiQuickLaunchFormatTest` in `:app` compares the two texts and reads this one
     * back with `QuickLaunchSerializer.fromJson`.
     */
    fun toJson(typeIds: List<String>): String =
        buildJsonArray { typeIds.forEach { type -> addJsonObject { put("type", type) } } }.toString()
}
