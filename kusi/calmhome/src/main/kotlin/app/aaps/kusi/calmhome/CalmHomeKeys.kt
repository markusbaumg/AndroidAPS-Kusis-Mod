package app.aaps.kusi.calmhome

import app.aaps.core.keys.PreferenceType
import app.aaps.core.keys.UnitType
import app.aaps.core.keys.interfaces.BooleanNonPreferenceKey
import app.aaps.core.keys.interfaces.BooleanPreferenceKey
import app.aaps.core.keys.interfaces.IntPreferenceKey
import app.aaps.core.keys.interfaces.StringPreferenceKey
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.kusi.calmhome.ui.HeroDevice
import app.aaps.kusi.calmhome.nav.CalmActions.InsulinEntry as CalmActionsInsulinEntry
import app.aaps.kusi.calmhome.nav.CalmActions.InsulinOpens as CalmActionsInsulinOpens

/**
 * Settings of Calm home. All are display settings of this screen only: none of them is read by the loop, a dialog, a
 * constraint or any stock screen, and Calm home never writes a stock AAPS setting (sensor critical age, simple_mode,
 * ...). Exported with the other settings (the plugin's ownPreferences), shown on clients too (the client gets "Viewing
 * only").
 */
enum class CalmHomeBooleanKey(
    override val key: String,
    override val defaultValue: Boolean,
    override val title: TextRef,
    override val summary: TextRef? = null,
    override val dependency: BooleanPreferenceKey? = null,
    override val showInNsClientMode: Boolean = true,
    override val showInPumpControlMode: Boolean = true
) : BooleanPreferenceKey {

    /** The switch: off = the stock overview, exactly as without this module. Off by default. */
    Enabled(
        key = "kusi_calm_home",
        defaultValue = false,
        title = TextRef.AndroidRes(R.string.kusi_calm_home_pref_enabled),
        summary = TextRef.AndroidRes(R.string.kusi_calm_home_pref_enabled_summary)
    ),

    /** Off: every app start opens Calm home. On: the screen last chosen (Calm home or Full AAPS) comes back. */
    RememberFull(
        key = "kusi_calm_home_remember_full",
        defaultValue = false,
        title = TextRef.AndroidRes(R.string.kusi_calm_home_pref_remember_full),
        summary = TextRef.AndroidRes(R.string.kusi_calm_home_pref_remember_full_summary),
        dependency = Enabled
    ),

    /** 22:00 to 07:00 Calm home uses its dark colours, also when the phone is in light mode. */
    DarkAtNight(
        key = "kusi_calm_home_dark_night",
        defaultValue = true,
        title = TextRef.AndroidRes(R.string.kusi_calm_home_pref_dark_night),
        summary = TextRef.AndroidRes(R.string.kusi_calm_home_pref_dark_night_summary),
        dependency = Enabled
    ),

    /**
     * The AAPS forecast line (30 min) on the curve, where ForecastRule allows it. Off by default (DECISIONS Q4, C01): it
     * draws what has not happened yet.
     */
    Forecast(
        key = "kusi_calm_home_forecast",
        defaultValue = false,
        title = TextRef.AndroidRes(R.string.kusi_calm_home_pref_forecast),
        summary = TextRef.AndroidRes(R.string.kusi_calm_home_pref_forecast_summary),
        dependency = Enabled
    ),

    /**
     * "In range 24 h · 87 %" as the lowest-priority context row, only while no real state needs the slot (C37, Loop
     * adoption 10). The number is the widgets' own (WidgetStatsCache.tir24h). Off by default (DECISIONS Q8).
     */
    TodayInRange(
        key = "kusi_calm_home_tir",
        defaultValue = false,
        title = TextRef.AndroidRes(R.string.kusi_calm_home_pref_tir),
        summary = TextRef.AndroidRes(R.string.kusi_calm_home_pref_tir_summary),
        dependency = Enabled
    )
}

enum class CalmHomeIntKey(
    override val key: String,
    override val defaultValue: Int,
    override val min: Int,
    override val max: Int,
    override val title: TextRef,
    override val summary: TextRef? = null,
    override val dependency: BooleanPreferenceKey? = null,
    override val unitType: UnitType = UnitType.NONE,
    override val showInNsClientMode: Boolean = true,
    override val showInPumpControlMode: Boolean = true
) : IntPreferenceKey {

    /**
     * Sensor life Calm home counts "Sensor … left" down to, in hours. 0 (the default) = the AAPS sensor critical age
     * (statuslights_sage_critical), which stays as it is. A display-only rule of this screen: 360 fits a 15-day sensor
     * without changing the AAPS status lights.
     */
    SensorLifeHours(
        key = "kusi_calm_home_sensor_life_h",
        defaultValue = 0,
        min = 0,
        max = 720,
        title = TextRef.AndroidRes(R.string.kusi_calm_home_pref_sensor_life),
        summary = TextRef.AndroidRes(R.string.kusi_calm_home_pref_sensor_life_summary),
        dependency = CalmHomeBooleanKey.Enabled,
        unitType = UnitType.HOURS
    )
}

enum class CalmHomeStringKey(
    override val key: String,
    override val defaultValue: String,
    override val title: TextRef,
    override val summary: TextRef? = null,
    override val preferenceType: PreferenceType = PreferenceType.LIST,
    override val entries: Map<String, TextRef> = emptyMap(),
    override val dependency: BooleanPreferenceKey? = null,
    override val isPassword: Boolean = false,
    override val isPin: Boolean = false,
    override val showInNsClientMode: Boolean = true,
    override val showInPumpControlMode: Boolean = true
) : StringPreferenceKey {

    /**
     * What a tap on the (unlocked) Insulin button opens: Calm home's insulin sheet (default), the Insulin menu, the AAPS calculator or the AAPS
     * insulin dialog. Every choice is a stock dialog with its own checks and confirm; a locked button always shows
     * its reason first.
     */
    InsulinOpens(
        key = "kusi_calm_home_insulin_opens",
        // KUSI: insulin flow. The insulin sheet is the default (owner, 30 Nov 2026); the stock choices stay selectable
        defaultValue = CalmActionsInsulinOpens.SHEET.value,
        title = TextRef.AndroidRes(R.string.kusi_calm_home_pref_insulin_opens),
        summary = TextRef.AndroidRes(R.string.kusi_calm_home_pref_insulin_opens_summary),
        entries = mapOf(
            CalmActionsInsulinOpens.SHEET.value to TextRef.AndroidRes(R.string.kusi_calm_home_pref_insulin_opens_sheet),
            CalmActionsInsulinOpens.MENU.value to TextRef.AndroidRes(R.string.kusi_calm_home_pref_insulin_opens_menu),
            CalmActionsInsulinOpens.CALCULATOR.value to TextRef.AndroidRes(R.string.kusi_calm_home_pref_insulin_opens_calculator),
            CalmActionsInsulinOpens.INSULIN_DIALOG.value to TextRef.AndroidRes(R.string.kusi_calm_home_pref_insulin_opens_dialog)
        ),
        dependency = CalmHomeBooleanKey.Enabled
    ),

    /**
     * KUSI: calm wizard (build 1614). The insulin sheet's first screen: the calm sheet "Ein Blatt" (Kohlenhydrate |
     * Insulin, the default) or the keypad of build 1613. Both hand every amount to the same prepare, confirm and hold;
     * the sheet reads it when it opens, so a change never swaps the screen of an open sheet.
     */
    InsulinEntry(
        key = "kusi_calm_home_insulin_entry",
        defaultValue = CalmActionsInsulinEntry.CALM.value,
        title = TextRef.AndroidRes(R.string.kusi_calm_home_pref_insulin_entry),
        summary = TextRef.AndroidRes(R.string.kusi_calm_home_pref_insulin_entry_summary),
        entries = mapOf(
            CalmActionsInsulinEntry.CALM.value to TextRef.AndroidRes(R.string.kusi_calm_home_pref_insulin_entry_calm),
            CalmActionsInsulinEntry.KEYPAD.value to TextRef.AndroidRes(R.string.kusi_calm_home_pref_insulin_entry_keypad)
        ),
        dependency = CalmHomeBooleanKey.Enabled
    ),

    /**
     * How the number looks (the owner, 29 Nov 2026: "all, selectable"): Family (D, the default), Halo (A), Glass (B) or
     * Orbit (C), stored as [HeroDevice.value]. Display only: every design shows the same states, words and alarms (§7)
     * and the same light rule; the host reads it live, so a change shows without a restart. All four are built; an
     * unknown stored value is Family ([app.aaps.kusi.calmhome.ui.HeroDevice.of]).
     */
    Design(
        key = "kusi_calm_home_design",
        defaultValue = HeroDevice.D_LIT.value,
        title = TextRef.AndroidRes(R.string.kusi_calm_home_pref_design),
        summary = TextRef.AndroidRes(R.string.kusi_calm_home_pref_design_summary),
        entries = mapOf(
            HeroDevice.D_LIT.value to TextRef.AndroidRes(R.string.kusi_calm_home_pref_design_family),
            HeroDevice.A_HALO.value to TextRef.AndroidRes(R.string.kusi_calm_home_pref_design_halo),
            HeroDevice.B_CARD.value to TextRef.AndroidRes(R.string.kusi_calm_home_pref_design_glass),
            HeroDevice.C_ORBIT.value to TextRef.AndroidRes(R.string.kusi_calm_home_pref_design_orbit)
        ),
        dependency = CalmHomeBooleanKey.Enabled
    )
}

/**
 * Calm home's own state, not a setting: which screen the slot showed last ("Remember Full AAPS"). Kept on this phone
 * only (not exported): a settings file moved to another phone must not decide which screen it opens on.
 */
enum class CalmHomeBooleanNonKey(
    override val key: String,
    override val defaultValue: Boolean,
    override val exportable: Boolean = false
) : BooleanNonPreferenceKey {

    LastShownFull("kusi_calm_home_last_full", false)
}
