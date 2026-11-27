package app.aaps.kusi.widget

import android.content.Context
import android.content.SharedPreferences

/**
 * Per-widget settings of the kusi home widget (glass tint, dark glass, quick-bolus amounts), keyed by app widget id.
 *
 * An own SharedPreferences file, not the AAPS Preferences: the kusi keys of 3.4 (IntComposedKey.WidgetBolusAmount1/2)
 * were additions to a core enum, and 4.x checks every registered key (prefix test, snapshot test, import resolver).
 * A separate file keeps the core key enums untouched. Consequence: these values are not part of the AAPS settings
 * export. They are display settings and button amounts; every bolus is constraint checked and confirmed anyway.
 *
 * A widget id without a value of its own answers with the value inherited from the owner's 3.4 widget, if there is
 * one ([KusiWidgetInheritance], stored once in this file), otherwise with the 4.x default. A value set in the
 * configuration screen is stored under the widget id and wins.
 */
class KusiWidgetPrefs(context: Context) {

    private val sp: SharedPreferences = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    init {
        KusiWidgetInheritance.storeOnce(context.applicationContext, sp)
    }

    /** Glass tint setting 0..255, same scale and default as the stock IntComposedKey.WidgetOpacity */
    fun opacity(widgetId: Int): Int =
        sp.getInt(KEY_OPACITY + widgetId, sp.getInt(KusiWidgetInheritance.KEY_OPACITY, WidgetLogic.OPACITY_DEFAULT)).coerceIn(0, 255)

    fun setOpacity(widgetId: Int, value: Int) = sp.edit().putInt(KEY_OPACITY + widgetId, value.coerceIn(0, 255)).apply()

    fun useBlack(widgetId: Int): Boolean = sp.getBoolean(KEY_USE_BLACK + widgetId, sp.getBoolean(KusiWidgetInheritance.KEY_USE_BLACK, false))

    fun setUseBlack(widgetId: Int, value: Boolean) = sp.edit().putBoolean(KEY_USE_BLACK + widgetId, value).apply()

    /**
     * Quick-bolus amount of [slot] (1 | 2) in 0.01 U. The widget's own value as stored (unchanged: the configuration
     * slider only stores amounts in range, and WidgetLogic.bolusBlock refuses any other). Without one: the amount
     * inherited from 3.4, otherwise 0.5 U and 1.0 U.
     */
    fun bolusAmountCu(widgetId: Int, slot: Int): Int = sp.getInt(bolusKey(widgetId, slot), fallbackBolusCu(slot))

    /**
     * The amount a widget without an own value gets. The inherited amount is checked again here, not only when it
     * was stored: outside the allowed range it is ignored and the 4.x default applies. It is never clamped.
     */
    private fun fallbackBolusCu(slot: Int): Int {
        val key = KusiWidgetInheritance.bolusKey(slot)
        if (!sp.contains(key)) return defaultBolusCu(slot)
        return sp.getInt(key, defaultBolusCu(slot)).takeIf { KusiWidgetInheritance.validAmountCu(it) } ?: defaultBolusCu(slot)
    }

    fun setBolusAmountCu(widgetId: Int, slot: Int, value: Int) = sp.edit().putInt(bolusKey(widgetId, slot), value).apply()

    /** Widget deleted: forget its settings (the inherited defaults stay for the next widget placed) */
    fun remove(widgetId: Int) =
        sp.edit().remove(KEY_OPACITY + widgetId).remove(KEY_USE_BLACK + widgetId).remove(bolusKey(widgetId, 1)).remove(bolusKey(widgetId, 2)).apply()

    companion object {

        const val FILE = "kusi_widgets"
        private const val KEY_OPACITY = "opacity_"
        private const val KEY_USE_BLACK = "use_black_"

        fun defaultBolusCu(slot: Int): Int = if (slot == 1) 50 else 100

        private fun bolusKey(widgetId: Int, slot: Int) = (if (slot == 1) "bolus1_cu_" else "bolus2_cu_") + widgetId
    }
}
