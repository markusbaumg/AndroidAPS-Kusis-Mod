package app.aaps.kusi.widget

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.io.File

/**
 * KUSI: phone widgets. Carries the look and the quick-bolus amounts of the owner's 3.4 home widget over to the kusi
 * widget of 4.x, once.
 *
 * In 3.4 the kusi widget was the stock provider (app.aaps.ui.widget.Widget) and kept its settings in the AAPS
 * settings, per widget id: `appwidget_<id>` (glass tint 0..255), `appwidget_use_black_<id>`, `widget_bolus1_cu_<id>`
 * and `widget_bolus2_cu_<id>` (0.01 U). After the in-place update that placed widget is the stock 4.x widget; the kusi
 * widget is placed again and gets a new id, so a copy per id would never be read. The 3.4 values are therefore stored
 * once as "inherited defaults" in the kusi_widgets file, and [KusiWidgetPrefs] answers with them for a widget id that
 * has no value of its own.
 *
 * Source: the old plain settings file (`<package>_preferences.xml`). 4.x moves it into its encrypted store on the
 * first start and leaves the file itself unchanged (SharedPreferencesMigration), so it still holds the 3.4 values,
 * also `appwidget_use_black_<id>`, which the 4.x migration renames in its store. It is only read here. Nothing is
 * written to the AAPS settings, and the stock widget and its keys are not touched.
 *
 * Not the encrypted store: the amounts have no registered key in 4.x (only kusi 3.4 added them to a core enum), so
 * `Preferences` cannot read them, and the store is not read around `Preferences` (RawPreferenceStoreScanTest).
 *
 * When: the first [KusiWidgetPrefs], i.e. when the first kusi widget is placed or updated (no broadcast reaches
 * [KusiWidget] while none is placed). The old file is kept for one release after the move, so that is in time for
 * the update to 4.0.0. Without that file (a new installation, also one that imports a settings export) nothing is
 * inherited.
 */
object KusiWidgetInheritance {

    private const val TAG = "KusiWidgetInheritance"

    const val KEY_DONE = "inherited_done"
    const val KEY_FROM_ID = "inherited_from_id"
    const val KEY_OPACITY = "inherited_opacity"
    const val KEY_USE_BLACK = "inherited_use_black"

    fun bolusKey(slot: Int) = if (slot == 1) "inherited_bolus1_cu" else "inherited_bolus2_cu"

    private const val OLD_OPACITY = "appwidget_"
    private const val OLD_USE_BLACK = "appwidget_use_black_"
    private const val OLD_BOLUS1 = "widget_bolus1_cu_"
    private const val OLD_BOLUS2 = "widget_bolus2_cu_"

    /** What one 3.4 widget hands down. null = that value was not set, or is not usable: the 4.x default applies. */
    data class Inherited(val fromId: Int, val opacity: Int?, val useBlack: Boolean?, val bolus1Cu: Int?, val bolus2Cu: Int?)

    /**
     * A quick-bolus amount (0.01 U) the widget accepts: [WidgetLogic.MIN_AMOUNT]..[WidgetLogic.MAX_AMOUNT], the range
     * of the configuration slider and of [WidgetLogic.bolusBlock] (INVALID_AMOUNT outside it). An inherited amount
     * outside it is dropped, never clamped: a button must not show an amount nobody chose.
     */
    fun validAmountCu(cu: Int): Boolean =
        cu >= WidgetLogic.unitsToCentiUnits(WidgetLogic.MIN_AMOUNT) && cu <= WidgetLogic.unitsToCentiUnits(WidgetLogic.MAX_AMOUNT)

    /**
     * The values of the 3.4 widget to inherit from [old] (the 3.4 settings by name): the widget with the highest id
     * that has a tint or a bolus amount stored. null when there is none.
     */
    fun pick(old: Map<String, *>): Inherited? {
        val opacity = intsById(old, OLD_OPACITY)
        val bolus1 = intsById(old, OLD_BOLUS1)
        val bolus2 = intsById(old, OLD_BOLUS2)
        val id = (opacity.keys + bolus1.keys + bolus2.keys).maxOrNull() ?: return null
        return Inherited(
            fromId = id,
            opacity = opacity[id]?.takeIf { it in 0..255 },
            useBlack = old[OLD_USE_BLACK + id] as? Boolean,
            bolus1Cu = bolus1[id]?.takeIf { validAmountCu(it) },
            bolus2Cu = bolus2[id]?.takeIf { validAmountCu(it) }
        )
    }

    /** Whole-number values stored as `<prefix><widget id>`. `appwidget_use_black_6` is no `appwidget_<id>`. */
    private fun intsById(old: Map<String, *>, prefix: String): Map<Int, Int> =
        old.mapNotNull { (name, value) ->
            if (!name.startsWith(prefix)) return@mapNotNull null
            val idText = name.substring(prefix.length)
            if (idText.isEmpty() || !idText.all { it in '0'..'9' }) return@mapNotNull null
            val id = idText.toIntOrNull() ?: return@mapNotNull null
            val number = when (value) {
                is Int  -> value
                is Long -> value.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
                else    -> null
            } ?: return@mapNotNull null
            id to number
        }.toMap()

    /**
     * Stores the inherited defaults in [sp] (the kusi_widgets file) the first time it is called, and marks that it
     * was done, also when there was nothing to inherit. Later calls return at once, so the defaults never follow a
     * later change of the old keys. Never throws; after an error the next call tries again.
     */
    fun storeOnce(context: Context, sp: SharedPreferences) {
        if (sp.getBoolean(KEY_DONE, false)) return
        try {
            val inherited = readOld(context)?.let { pick(it) }
            store(sp, inherited)
            // Display values only (tint, dark glass, button amounts); "null" = not inherited, the 4.x default applies
            Log.i(TAG, inherited?.let { "Inherited from 3.4 widget ${it.fromId}: tint ${it.opacity}, dark ${it.useBlack}, amounts ${it.bolus1Cu} / ${it.bolus2Cu} (0.01 U)" } ?: "Nothing to inherit from 3.4")
        } catch (e: Throwable) {
            Log.e(TAG, "Could not read the 3.4 widget settings", e)
        }
    }

    internal fun store(sp: SharedPreferences, inherited: Inherited?) {
        sp.edit().apply {
            if (inherited != null) {
                putInt(KEY_FROM_ID, inherited.fromId)
                inherited.opacity?.let { putInt(KEY_OPACITY, it) }
                inherited.useBlack?.let { putBoolean(KEY_USE_BLACK, it) }
                inherited.bolus1Cu?.let { putInt(bolusKey(1), it) }
                inherited.bolus2Cu?.let { putInt(bolusKey(2), it) }
            }
            putBoolean(KEY_DONE, true)
        }.apply()
    }

    /**
     * The 3.4 settings file, read only. null when it does not exist (opening it would not create it either). The
     * `.bak` counts as well, as in SharedPreferencesMigration: SharedPreferences puts it back when the file is read.
     */
    private fun readOld(context: Context): Map<String, *>? {
        val name = context.packageName + "_preferences"
        val file = File(File(context.dataDir, "shared_prefs"), "$name.xml")
        if (!file.exists() && !File(file.path + ".bak").exists()) return null
        return context.getSharedPreferences(name, Context.MODE_PRIVATE).all
    }
}
