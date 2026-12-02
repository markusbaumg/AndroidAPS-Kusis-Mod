package app.aaps.kusi.calmhome.nav

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import app.aaps.core.interfaces.clientcontrol.ClientControlActionDispatcher
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.interfaces.pump.BolusProgressData
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.ui.compose.navigation.NavigationRequest
import app.aaps.kusi.calmhome.CalmHomePlugin
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.TargetAvailability
import app.aaps.kusi.dbexport.KusiDbExportPlugin
import app.aaps.ui.compose.quickLaunch.QuickLaunchAction

/**
 * Where every control of Calm home goes (design §4.7). Navigation only: each control opens an existing AAPS screen or
 * dialog through the activity's own `handleNavigationRequest` (ElementNavigator, so the stock protection applies), or
 * is the stock Stop. Calm home has no action code of its own: nothing here starts a delivery, changes a running mode, a
 * target or a setting. The dosing dialogs (calculator, insulin, carbs) check, constrain and confirm by themselves; a
 * TT preset goes through the stock quick-launch path, which shows the one stock confirm.
 */
object CalmActions {

    /** Insulin → Calculator, and "Insulin opens: Calculator": the stock bolus wizard (BOLUS protection) */
    val CALCULATOR = NavigationRequest.Element(ElementType.BOLUS_WIZARD)

    /** Insulin → Any amount, "Record pen dose", "Insulin opens: AAPS dialog": the stock insulin dialog (BOLUS protection) */
    val ANY_AMOUNT = NavigationRequest.Element(ElementType.INSULIN)

    /** "Carbs eaten" on the low / carbs row: the stock carbs dialog (BOLUS protection; it can also set the Hypo target) */
    val CARBS = NavigationRequest.Element(ElementType.CARBS)

    /** Target → Custom target…, Change or end: the stock temp-target screen (BOLUS protection; its own confirm) */
    val TT_MANAGEMENT = NavigationRequest.Element(ElementType.TEMP_TARGET_MANAGEMENT)

    /** Open pod / Open pump, the pod segment: the pump screen (Dash dialogs) */
    val OPEN_POD = NavigationRequest.Element(ElementType.PUMP)

    /** Resume, Reconnect: the AAPS running-mode screen, which has its own confirm (the loop segment opens the Loop sheet) */
    val RUNNING_MODE = NavigationRequest.Element(ElementType.RUNNING_MODE)

    // ---- step 4: More → Actions, each one stock element
    val BG_CHECK = NavigationRequest.Element(ElementType.BG_CHECK)
    val NOTE = NavigationRequest.Element(ElementType.NOTE)
    val SENSOR_INSERT = NavigationRequest.Element(ElementType.SENSOR_INSERT)

    /** More → Scenes: the stock scene screen (BOLUS protection) */
    val SCENES = NavigationRequest.Element(ElementType.SCENE_MANAGEMENT)

    /** More → Profile %: the stock profile screen, which holds the profile switch with % (BOLUS protection) */
    val PROFILE = NavigationRequest.Element(ElementType.PROFILE_MANAGEMENT)

    /** More → Modes: the stock running-mode screen */
    val MODES = NavigationRequest.Element(ElementType.RUNNING_MODE)

    /**
     * More → gear: this plugin's preferences, the route the stock plugin screens use (`plugin::class.simpleName`).
     * Finding (d): from the class itself, never a hard-coded name, so a rename cannot break it silently.
     */
    val CALM_SETTINGS = NavigationRequest.PluginPreferences(CalmHomePlugin::class.simpleName.orEmpty())

    /**
     * KUSI: db-export. More → Database copy: the screen of the Database copy plugin (`:kusi:dbexport`), the route the
     * stock plugin list's open button uses (`plugin::class.simpleName`), from the class itself as for [CALM_SETTINGS].
     */
    val DB_COPY = NavigationRequest.Plugin(KusiDbExportPlugin::class.simpleName.orEmpty())

    /** CGM apps Calm home can open (declared in this module's manifest `<queries>`), first installed wins */
    val CGM_PACKAGES = listOf("tk.glucodata", "com.eveningoutpost.dexdrip")

    data class CgmApp(val packageName: String, val label: String)

    fun findCgmApp(pm: PackageManager): CgmApp? =
        CGM_PACKAGES.firstNotNullOfOrNull { pkg ->
            try {
                pm.getLaunchIntentForPackage(pkg) ?: return@firstNotNullOfOrNull null
                CgmApp(pkg, pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString())
            } catch (_: Exception) {
                null
            }
        }

    /** Starts the CGM app; false when it cannot be started (then nothing happens) */
    fun openCgmApp(context: Context, app: CgmApp): Boolean =
        try {
            val intent = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return false
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) {
            false
        }

    /**
     * Stop a running bolus: exactly the stock overview's onStopBolus (OverviewScreen in :ui). A client asks the master,
     * a master cancels through the queue. No confirm: stopping is always safe.
     */
    fun stopBolus(aapsClient: Boolean, dispatcher: ClientControlActionDispatcher, bolusProgressData: BolusProgressData, commandQueue: CommandQueue) {
        if (aapsClient) {
            dispatcher.stopBolus()
            bolusProgressData.stopPressed()
        } else {
            commandQueue.cancelAllBoluses(null)
        }
    }

    // ---------------------------------------------------------------- Insulin button (design §4.6)

    /** The setting "Insulin opens" (kusi_calm_home_insulin_opens): what a tap on an unlocked Insulin button opens */
    enum class InsulinOpens(val value: String) {
        /** the Insulin menu: Calculator and Any amount */
        MENU("menu"),

        /** the stock calculator directly */
        CALCULATOR("calculator"),

        /** the stock insulin dialog directly */
        INSULIN_DIALOG("insulin"),

        /**
         * KUSI: insulin flow. Calm home's insulin sheet (the default since 30 Nov 2026): the stock calculator first, quick
         * amounts, own amount, pen dose and carbs only, one confirm with a hold. Every amount goes through the stock paths.
         */
        SHEET("sheet");

        companion object {

            /** An unknown stored value opens the menu, the choice with the most explanation */
            fun of(value: String?): InsulinOpens = entries.firstOrNull { it.value == value } ?: MENU
        }
    }

    /**
     * KUSI: calm wizard (build 1614). The insulin sheet's first screen (setting "Insulin: first screen"): the calm sheet
     * B "Ein Blatt" (the default) or 1613's keypad (the switch back). Read once when the sheet opens
     */
    enum class InsulinEntry(val value: String) {
        CALM("calm"),
        KEYPAD("keypad");

        companion object {

            /** An unknown stored value is the default, the calm sheet */
            fun of(value: String?): InsulinEntry = entries.firstOrNull { it.value == value } ?: CALM
        }
    }

    /**
     * KUSI: calm wizard (build 1615). The calm sheet's first tab (setting "Insulin sheet opens on"): a tap opens it, the
     * hold the other one. Kohlenhydrate by default; in a low or with old or missing glucose the sheet always opens on
     * Kohlenhydrate ([app.aaps.kusi.calmhome.model.wizard.SheetBOpening.tab])
     */
    enum class InsulinFirstTab(val value: String) {
        CARBS("carbs"),
        INSULIN("insulin");

        companion object {

            /** An unknown stored value is the default, Kohlenhydrate */
            fun of(value: String?): InsulinFirstTab = entries.firstOrNull { it.value == value } ?: CARBS
        }
    }

    /** What a hold on the Insulin button does (KUSI: calm wizard) */
    enum class InsulinHold {
        /** the lock sheet: a locked button always explains first */
        LOCK_SHEET,

        /**
         * the calm sheet on the other tab than a tap's (owner, 1 Dec 2026: the Insulin tab; build 1615: the tab that is
         * not "Insulin sheet opens on", and Kohlenhydrate in a low or with old glucose)
         */
        SHEET,

        /** the stock calculator (the hold's job before 1614, and with the keypad first screen) */
        CALCULATOR,
        NONE
    }

    /**
     * KUSI: calm wizard. The hold opens the calm sheet (on the other tab than a tap) exactly where a tap would open the sheet
     * ([insulinTap] = SHEET) and the first screen is the calm sheet; else it is today's shortcut to the calculator.
     * Locked explains first; viewing only does nothing.
     */
    fun insulinHold(
        availability: InsulinAvailability, opens: InsulinOpens, calculatorAllowed: Boolean, anyAmountAllowed: Boolean, flowAvailable: Boolean,
        entry: InsulinEntry, low: Boolean = false
    ): InsulinHold = when (availability) {
        InsulinAvailability.ViewingOnly -> InsulinHold.NONE
        is InsulinAvailability.Locked   -> InsulinHold.LOCK_SHEET
        else                            -> when {
            entry == InsulinEntry.CALM && insulinTap(availability, opens, calculatorAllowed, anyAmountAllowed, flowAvailable, low) == InsulinTap.SHEET -> InsulinHold.SHEET
            calculatorAllowed -> InsulinHold.CALCULATOR
            else              -> InsulinHold.NONE
        }
    }

    /** What a tap on the Insulin button does */
    enum class InsulinTap { MENU, LOCK_SHEET, CALCULATOR, ANY_AMOUNT, NONE,

        /** KUSI: insulin flow. Calm home's own insulin sheet (the stock calculator view model, one confirm and a hold) */
        SHEET
    }

    /**
     * Locked always explains first (the lock sheet), whatever "Insulin opens" says. A direct target the phone's role
     * does not allow falls back to the menu, which then shows only what is allowed.
     *
     * In a low ([low]: the hero says LOW or URGENT LOW, also a stale low; owner, 30 Nov 2026: not locked) "Insulin opens
     * = Insulin dialog" goes through the menu (review 1610): the stock insulin dialog does not count glucose, so the
     * menu's low warning ("Any amount does not") is seen first. The calculator, which counts it, still opens directly.
     */
    fun insulinTap(
        availability: InsulinAvailability, opens: InsulinOpens, calculatorAllowed: Boolean, anyAmountAllowed: Boolean,
        /** KUSI: insulin flow. The flow is wired in (Calm home's host gave it its AAPS paths) */
        flowAvailable: Boolean = false,
        low: Boolean = false
    ): InsulinTap =
        when (availability) {
            InsulinAvailability.ViewingOnly -> InsulinTap.NONE
            is InsulinAvailability.Locked   -> InsulinTap.LOCK_SHEET
            InsulinAvailability.Normal,
            is InsulinAvailability.DialogsOnly -> when {
                !calculatorAllowed && !anyAmountAllowed                             -> InsulinTap.NONE
                // the sheet needs both stock elements (calculator and insulin dialog): else the menu, as for a forbidden choice.
                // In a low it still opens directly: its own first screen and confirm show the low warning
                opens == InsulinOpens.SHEET && calculatorAllowed && anyAmountAllowed && flowAvailable -> InsulinTap.SHEET
                opens == InsulinOpens.CALCULATOR && calculatorAllowed              -> InsulinTap.CALCULATOR
                opens == InsulinOpens.INSULIN_DIALOG && anyAmountAllowed && !low    -> InsulinTap.ANY_AMOUNT
                else                                                               -> InsulinTap.MENU
            }
        }

    // ---------------------------------------------------------------- Target button (design §4.1, step 3)

    /** What a tap on the Target button does */
    enum class TargetTap { SHEET, LOCK_SHEET, CHANGE_OR_END, NONE }

    /**
     * Locked explains first. A running TT goes straight to the stock temp-target screen ("Change or end"). Else the
     * Target sheet with the presets and "Custom target…", which needs the stock element ([managementAllowed]).
     */
    fun targetTap(availability: TargetAvailability, managementAllowed: Boolean): TargetTap = when (availability) {
        TargetAvailability.ViewingOnly -> TargetTap.NONE
        is TargetAvailability.Locked   -> TargetTap.LOCK_SHEET
        TargetAvailability.Running     -> if (managementAllowed) TargetTap.CHANGE_OR_END else TargetTap.NONE
        TargetAvailability.Normal      -> if (managementAllowed) TargetTap.SHEET else TargetTap.NONE
    }

    // ---------------------------------------------------------------- the router

    /**
     * Each control of Calm home → exactly one request to the activity's ElementNavigator ([onNavigate]), and only
     * when this phone's role allows its element ([allowed]: the stock `ElementType.isAvailable` rule and
     * `ElementAvailability.isAvailable`, as the stock UI hides an element). A control that is not allowed is null, so
     * the screen does not show it. Nothing else is reachable from here (finding a: also the pod and loop paths).
     */
    class Router(
        private val onNavigate: (NavigationRequest) -> Unit,
        private val allowed: (ElementType) -> Boolean,
        /** the activity's stock quick-launch handler (ElementNavigator.handleQuickLaunchAction) */
        private val onQuickLaunch: ((QuickLaunchAction) -> Unit)? = null
    ) {

        private fun go(request: NavigationRequest.Element): (() -> Unit)? =
            if (allowed(request.type)) ({ onNavigate(request) }) else null

        val calculator: (() -> Unit)? = go(CALCULATOR)
        val anyAmount: (() -> Unit)? = go(ANY_AMOUNT)
        val carbs: (() -> Unit)? = go(CARBS)
        val ttManagement: (() -> Unit)? = go(TT_MANAGEMENT)

        // step 4: More
        val bgCheck: (() -> Unit)? = go(BG_CHECK)
        val note: (() -> Unit)? = go(NOTE)
        val sensorInsert: (() -> Unit)? = go(SENSOR_INSERT)
        val scenes: (() -> Unit)? = go(SCENES)
        val profile: (() -> Unit)? = go(PROFILE)
        val modes: (() -> Unit)? = go(MODES)

        /** The pod segment and "Open pod": the pump screen, which the stock UI hides on a client (ElementType.PUMP) */
        val openPod: (() -> Unit)? = go(OPEN_POD)

        /** "Resume" / "Reconnect" in a row: the stock running-mode screen with its own confirm */
        val runningMode: (() -> Unit)? = go(RUNNING_MODE)

        /** The running-mode changes of More need the same role as the stock running-mode screen */
        val runningModeAllowed: Boolean = allowed(ElementType.RUNNING_MODE)

        /** More → gear: only where the settings element is available; ElementNavigator guards it with the SETTINGS protection */
        val calmSettings: (() -> Unit)? = if (allowed(ElementType.SETTINGS)) ({ onNavigate(CALM_SETTINGS) }) else null

        /**
         * KUSI: db-export. More → Database copy: only where the stock Maintenance element is available (the stock
         * exports live there). The screen asks first and then for Maintenance's protection before it exports anything.
         */
        val dbCopy: (() -> Unit)? = if (allowed(ElementType.MAINTENANCE)) ({ onNavigate(DB_COPY) }) else null

        /**
         * Target → a preset: exactly the stock quick-launch tile path, `QuickLaunchAction.TempTargetPreset(id)` →
         * `guarded(TEMP_TARGET_MANAGEMENT.protection)` → `MainViewModel.requestTempTargetPresetConfirmation`, which reads
         * the preset by id, prepares it on the master and shows the one stock OkCancel. Only where the role allows the
         * temp-target element.
         */
        val ttPreset: ((String) -> Unit)? =
            onQuickLaunch?.takeIf { allowed(ElementType.TEMP_TARGET_MANAGEMENT) }?.let { launch -> { id: String -> launch(ttPresetAction(id)) } }
    }

    /** The stock quick-launch action of a TT preset */
    fun ttPresetAction(presetId: String): QuickLaunchAction = QuickLaunchAction.TempTargetPreset(presetId)
}
