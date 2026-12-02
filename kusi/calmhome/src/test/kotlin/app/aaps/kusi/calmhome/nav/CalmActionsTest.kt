package app.aaps.kusi.calmhome.nav

import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.ui.compose.navigation.NavigationRequest
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.TargetAvailability
import app.aaps.kusi.calmhome.model.TargetLock
import app.aaps.kusi.calmhome.nav.CalmActions.InsulinOpens
import app.aaps.kusi.calmhome.nav.CalmActions.InsulinTap
import app.aaps.kusi.calmhome.nav.CalmActions.TargetTap
import app.aaps.ui.compose.quickLaunch.QuickLaunchAction
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * Where the controls go (design §4.7): only the stock AAPS elements, each through the activity's ElementNavigator
 * (with its BOLUS protection), and only where the phone's role allows it.
 */
class CalmActionsTest {

    @Test
    fun `each control opens exactly one stock element`() {
        assertThat(CalmActions.CALCULATOR.type).isEqualTo(ElementType.BOLUS_WIZARD)
        assertThat(CalmActions.ANY_AMOUNT.type).isEqualTo(ElementType.INSULIN)
        assertThat(CalmActions.CARBS.type).isEqualTo(ElementType.CARBS)
        assertThat(CalmActions.TT_MANAGEMENT.type).isEqualTo(ElementType.TEMP_TARGET_MANAGEMENT)
        assertThat((CalmActions.OPEN_POD as NavigationRequest.Element).type).isEqualTo(ElementType.PUMP)
        assertThat((CalmActions.RUNNING_MODE as NavigationRequest.Element).type).isEqualTo(ElementType.RUNNING_MODE)
    }

    @Test
    fun `the dosing dialogs keep the stock bolus protection`() {
        listOf(ElementType.BOLUS_WIZARD, ElementType.INSULIN, ElementType.CARBS, ElementType.TEMP_TARGET_MANAGEMENT).forEach {
            assertThat(it.protection.name).isEqualTo("BOLUS")
        }
    }

    @Test
    fun `the router sends one request per tap and hides what the role does not allow`() {
        val sent = mutableListOf<NavigationRequest>()
        val all = CalmActions.Router(onNavigate = { sent += it }, allowed = { true })
        all.calculator!!()
        all.anyAmount!!()
        all.carbs!!()
        all.ttManagement!!()
        assertThat(sent).containsExactly(CalmActions.CALCULATOR, CalmActions.ANY_AMOUNT, CalmActions.CARBS, CalmActions.TT_MANAGEMENT).inOrder()

        val caregiverOnly = CalmActions.Router(onNavigate = { sent += it }, allowed = { it == ElementType.TEMP_TARGET_MANAGEMENT })
        assertThat(caregiverOnly.calculator).isNull()
        assertThat(caregiverOnly.anyAmount).isNull()
        assertThat(caregiverOnly.carbs).isNull()
        assertThat(caregiverOnly.ttManagement).isNotNull()
    }

    @Test
    fun `a locked Insulin button always explains first`() {
        InsulinOpens.entries.forEach { opens ->
            InsulinLock.entries.forEach { lock ->
                assertThat(CalmActions.insulinTap(InsulinAvailability.Locked(lock), opens, true, true)).isEqualTo(InsulinTap.LOCK_SHEET)
            }
        }
    }

    @Test
    fun `Insulin opens - menu, calculator or the insulin dialog`() {
        val n = InsulinAvailability.Normal
        assertThat(CalmActions.insulinTap(n, InsulinOpens.MENU, true, true)).isEqualTo(InsulinTap.MENU)
        assertThat(CalmActions.insulinTap(n, InsulinOpens.CALCULATOR, true, true)).isEqualTo(InsulinTap.CALCULATOR)
        assertThat(CalmActions.insulinTap(n, InsulinOpens.INSULIN_DIALOG, true, true)).isEqualTo(InsulinTap.ANY_AMOUNT)
        // the same with "AAPS dialogs only"
        val d = InsulinAvailability.DialogsOnly(DialogsOnlyReason.GLUCOSE_OLD)
        assertThat(CalmActions.insulinTap(d, InsulinOpens.CALCULATOR, true, true)).isEqualTo(InsulinTap.CALCULATOR)
        assertThat(CalmActions.insulinTap(d, InsulinOpens.MENU, true, true)).isEqualTo(InsulinTap.MENU)
    }

    @Test
    fun `review 1610 - in a low Insulin dialog goes through the menu (its warning), the calculator still opens directly`() {
        val n = InsulinAvailability.Normal
        assertThat(CalmActions.insulinTap(n, InsulinOpens.INSULIN_DIALOG, true, true, low = true)).isEqualTo(InsulinTap.MENU)
        assertThat(CalmActions.insulinTap(n, InsulinOpens.CALCULATOR, true, true, low = true)).isEqualTo(InsulinTap.CALCULATOR)
        assertThat(CalmActions.insulinTap(n, InsulinOpens.MENU, true, true, low = true)).isEqualTo(InsulinTap.MENU)
        val d = InsulinAvailability.DialogsOnly(DialogsOnlyReason.GLUCOSE_OLD)
        assertThat(CalmActions.insulinTap(d, InsulinOpens.INSULIN_DIALOG, true, true, low = true)).isEqualTo(InsulinTap.MENU)
        // out of the low: directly, as before
        assertThat(CalmActions.insulinTap(n, InsulinOpens.INSULIN_DIALOG, true, true, low = false)).isEqualTo(InsulinTap.ANY_AMOUNT)
    }

    @Test
    fun `a direct choice the role does not allow falls back to the menu, nothing allowed does nothing`() {
        val n = InsulinAvailability.Normal
        assertThat(CalmActions.insulinTap(n, InsulinOpens.CALCULATOR, false, true)).isEqualTo(InsulinTap.MENU)
        assertThat(CalmActions.insulinTap(n, InsulinOpens.INSULIN_DIALOG, true, false)).isEqualTo(InsulinTap.MENU)
        assertThat(CalmActions.insulinTap(n, InsulinOpens.MENU, false, false)).isEqualTo(InsulinTap.NONE)
        assertThat(CalmActions.insulinTap(InsulinAvailability.ViewingOnly, InsulinOpens.MENU, true, true)).isEqualTo(InsulinTap.NONE)
    }

    @Test
    fun `Insulin opens the sheet only when the flow is wired in and both stock elements are allowed`() {
        val n = InsulinAvailability.Normal
        assertThat(CalmActions.insulinTap(n, InsulinOpens.SHEET, true, true, flowAvailable = true)).isEqualTo(InsulinTap.SHEET)
        // dialogs only: the sheet too (it uses the dialog paths and says why at the top)
        val d = InsulinAvailability.DialogsOnly(DialogsOnlyReason.LOOP_LATE)
        assertThat(CalmActions.insulinTap(d, InsulinOpens.SHEET, true, true, flowAvailable = true)).isEqualTo(InsulinTap.SHEET)
        // without the flow, or without the calculator or the insulin dialog: the menu, as for a forbidden choice
        assertThat(CalmActions.insulinTap(n, InsulinOpens.SHEET, true, true, flowAvailable = false)).isEqualTo(InsulinTap.MENU)
        assertThat(CalmActions.insulinTap(n, InsulinOpens.SHEET, false, true, flowAvailable = true)).isEqualTo(InsulinTap.MENU)
        assertThat(CalmActions.insulinTap(n, InsulinOpens.SHEET, true, false, flowAvailable = true)).isEqualTo(InsulinTap.MENU)
        // a lock explains first, viewing only does nothing
        assertThat(CalmActions.insulinTap(InsulinAvailability.Locked(InsulinLock.POD_FAULT), InsulinOpens.SHEET, true, true, true)).isEqualTo(InsulinTap.LOCK_SHEET)
        assertThat(CalmActions.insulinTap(InsulinAvailability.ViewingOnly, InsulinOpens.SHEET, true, true, true)).isEqualTo(InsulinTap.NONE)
    }

    @Test
    fun `merge r16 - in a low the sheet still opens directly (its own screens show the low warning), Insulin dialog goes through the menu`() {
        val n = InsulinAvailability.Normal
        assertThat(CalmActions.insulinTap(n, InsulinOpens.SHEET, true, true, flowAvailable = true, low = true)).isEqualTo(InsulinTap.SHEET)
        val d = InsulinAvailability.DialogsOnly(DialogsOnlyReason.GLUCOSE_OLD)
        assertThat(CalmActions.insulinTap(d, InsulinOpens.SHEET, true, true, flowAvailable = true, low = true)).isEqualTo(InsulinTap.SHEET)
        // without the flow the sheet choice falls back to the menu, low or not
        assertThat(CalmActions.insulinTap(n, InsulinOpens.SHEET, true, true, flowAvailable = false, low = true)).isEqualTo(InsulinTap.MENU)
        assertThat(CalmActions.insulinTap(n, InsulinOpens.INSULIN_DIALOG, true, true, flowAvailable = true, low = true)).isEqualTo(InsulinTap.MENU)
    }

    // ---------------------------------------------------------------- Target (step 3)

    @Test
    fun `a preset goes through the stock quick-launch path, once, with its id`() {
        val launched = mutableListOf<QuickLaunchAction>()
        val navigated = mutableListOf<NavigationRequest>()
        val r = CalmActions.Router(onNavigate = { navigated += it }, allowed = { true }, onQuickLaunch = { launched += it })
        r.ttPreset!!("activity")
        assertThat(launched).containsExactly(QuickLaunchAction.TempTargetPreset("activity"))
        assertThat(navigated).isEmpty()
        r.ttManagement!!()
        assertThat(navigated).containsExactly(CalmActions.TT_MANAGEMENT)
        assertThat(launched).hasSize(1)
    }

    @Test
    fun `no preset where the role does not allow temp targets or without the stock handler`() {
        assertThat(CalmActions.Router({}, allowed = { it != ElementType.TEMP_TARGET_MANAGEMENT }, onQuickLaunch = {}).ttPreset).isNull()
        assertThat(CalmActions.Router({}, allowed = { true }, onQuickLaunch = null).ttPreset).isNull()
    }

    @Test
    fun `Target tap - sheet, change or end, lock sheet`() {
        assertThat(CalmActions.targetTap(TargetAvailability.Normal, true)).isEqualTo(TargetTap.SHEET)
        assertThat(CalmActions.targetTap(TargetAvailability.Running, true)).isEqualTo(TargetTap.CHANGE_OR_END)
        assertThat(CalmActions.targetTap(TargetAvailability.Locked(TargetLock.POD_FAULT), true)).isEqualTo(TargetTap.LOCK_SHEET)
        assertThat(CalmActions.targetTap(TargetAvailability.Locked(TargetLock.NOT_ALLOWED), false)).isEqualTo(TargetTap.LOCK_SHEET)
        assertThat(CalmActions.targetTap(TargetAvailability.Normal, false)).isEqualTo(TargetTap.NONE)
        assertThat(CalmActions.targetTap(TargetAvailability.ViewingOnly, true)).isEqualTo(TargetTap.NONE)
    }

    @Test
    fun `review finding d - the gear route names the plugin by its class, not by a typed string`() {
        val route = CalmActions.CALM_SETTINGS as NavigationRequest.PluginPreferences
        assertThat(route.pluginKey).isEqualTo(app.aaps.kusi.calmhome.CalmHomePlugin::class.simpleName)
        assertThat(route.pluginKey).isEqualTo("CalmHomePlugin")
    }

    @Test
    fun `db-export - Database copy opens the plugin screen by its class, only where Maintenance is allowed`() {
        val route = CalmActions.DB_COPY as NavigationRequest.Plugin
        // the stock router finds the plugin by `it::class.simpleName == className`
        assertThat(route.className).isEqualTo(app.aaps.kusi.dbexport.KusiDbExportPlugin::class.simpleName)
        assertThat(route.className).isEqualTo("KusiDbExportPlugin")
        val sent = mutableListOf<NavigationRequest>()
        CalmActions.Router(onNavigate = { sent += it }, allowed = { true }).dbCopy!!()
        assertThat(sent).containsExactly(CalmActions.DB_COPY)
        assertThat(CalmActions.Router(onNavigate = {}, allowed = { false }).dbCopy).isNull()
        // only MAINTENANCE gates it
        assertThat(CalmActions.Router(onNavigate = {}, allowed = { it != ElementType.MAINTENANCE }).dbCopy).isNull()
        assertThat(CalmActions.Router(onNavigate = {}, allowed = { it == ElementType.MAINTENANCE }).dbCopy).isNotNull()
    }

    @Test
    fun `review finding a - pod, running mode and the gear follow the role like every stock element`() {
        val sent = mutableListOf<NavigationRequest>()
        val none = CalmActions.Router(onNavigate = { sent += it }, allowed = { false })
        assertThat(none.openPod).isNull()
        assertThat(none.runningMode).isNull()
        assertThat(none.calmSettings).isNull()
        assertThat(none.modes).isNull()
        assertThat(none.runningModeAllowed).isFalse()
        val all = CalmActions.Router(onNavigate = { sent += it }, allowed = { true })
        all.openPod!!()
        all.runningMode!!()
        all.calmSettings!!()
        assertThat(sent).containsExactly(CalmActions.OPEN_POD, CalmActions.RUNNING_MODE, CalmActions.CALM_SETTINGS).inOrder()
        // only SETTINGS gates the gear
        val noSettings = CalmActions.Router(onNavigate = { }, allowed = { it != ElementType.SETTINGS })
        assertThat(noSettings.calmSettings).isNull()
        assertThat(noSettings.openPod).isNotNull()
    }

    @Test
    fun `T1 - Stop is never behind protection - it cancels at once, a client asks its master`() {
        // the stop path takes no protection check at all: whatever BOLUS protection is set (biometric, PIN), Stop acts
        val stop = CalmActions::class.java.methods.single { it.name == "stopBolus" }
        assertThat(stop.parameterTypes.map { it.simpleName }.filter { "Protection" in it }).isEmpty()
        val queue = org.mockito.kotlin.mock<app.aaps.core.interfaces.queue.CommandQueue>()
        val dispatcher = org.mockito.kotlin.mock<app.aaps.core.interfaces.clientcontrol.ClientControlActionDispatcher>()
        val progress = org.mockito.kotlin.mock<app.aaps.core.interfaces.pump.BolusProgressData>()
        CalmActions.stopBolus(aapsClient = false, dispatcher = dispatcher, bolusProgressData = progress, commandQueue = queue)
        org.mockito.kotlin.verify(queue).cancelAllBoluses(null)
        org.mockito.kotlin.verifyNoInteractions(dispatcher)
        CalmActions.stopBolus(aapsClient = true, dispatcher = dispatcher, bolusProgressData = progress, commandQueue = queue)
        org.mockito.kotlin.verify(dispatcher).stopBolus()
        org.mockito.kotlin.verify(progress).stopPressed()
        org.mockito.kotlin.verifyNoMoreInteractions(queue)
    }

    // ---- KUSI: calm wizard (build 1614)

    @Test
    fun `the hold opens the calm sheet's Insulin tab only where a tap opens the sheet and the first screen is the calm sheet`() {
        val n = InsulinAvailability.Normal
        val calm = CalmActions.InsulinEntry.CALM
        val keypad = CalmActions.InsulinEntry.KEYPAD
        assertThat(CalmActions.insulinHold(n, InsulinOpens.SHEET, true, true, true, calm)).isEqualTo(CalmActions.InsulinHold.SHEET_INSULIN)
        // in a low too: the sheet warns in red, it never locks (owner, 30 Nov 2026)
        assertThat(CalmActions.insulinHold(n, InsulinOpens.SHEET, true, true, true, calm, low = true)).isEqualTo(CalmActions.InsulinHold.SHEET_INSULIN)
        assertThat(CalmActions.insulinHold(InsulinAvailability.DialogsOnly(DialogsOnlyReason.CLIENT), InsulinOpens.SHEET, true, true, true, calm))
            .isEqualTo(CalmActions.InsulinHold.SHEET_INSULIN)
        // the switch back to 1613's keypad, another "Insulin opens", no flow, or a missing stock element: today's calculator shortcut
        assertThat(CalmActions.insulinHold(n, InsulinOpens.SHEET, true, true, true, keypad)).isEqualTo(CalmActions.InsulinHold.CALCULATOR)
        assertThat(CalmActions.insulinHold(n, InsulinOpens.MENU, true, true, true, calm)).isEqualTo(CalmActions.InsulinHold.CALCULATOR)
        assertThat(CalmActions.insulinHold(n, InsulinOpens.SHEET, true, true, false, calm)).isEqualTo(CalmActions.InsulinHold.CALCULATOR)
        assertThat(CalmActions.insulinHold(n, InsulinOpens.SHEET, true, false, true, calm)).isEqualTo(CalmActions.InsulinHold.CALCULATOR)
        assertThat(CalmActions.insulinHold(n, InsulinOpens.SHEET, false, true, true, calm)).isEqualTo(CalmActions.InsulinHold.NONE)
        // locked explains first, viewing only does nothing
        InsulinLock.entries.forEach { lock ->
            assertThat(CalmActions.insulinHold(InsulinAvailability.Locked(lock), InsulinOpens.SHEET, true, true, true, calm)).isEqualTo(CalmActions.InsulinHold.LOCK_SHEET)
        }
        assertThat(CalmActions.insulinHold(InsulinAvailability.ViewingOnly, InsulinOpens.SHEET, true, true, true, calm)).isEqualTo(CalmActions.InsulinHold.NONE)
    }

    @Test
    fun `the first screen setting - the calm sheet unless the keypad is stored`() {
        assertThat(CalmActions.InsulinEntry.of("calm")).isEqualTo(CalmActions.InsulinEntry.CALM)
        assertThat(CalmActions.InsulinEntry.of("keypad")).isEqualTo(CalmActions.InsulinEntry.KEYPAD)
        assertThat(CalmActions.InsulinEntry.of(null)).isEqualTo(CalmActions.InsulinEntry.CALM)
        assertThat(CalmActions.InsulinEntry.of("other")).isEqualTo(CalmActions.InsulinEntry.CALM)
        assertThat(app.aaps.kusi.calmhome.CalmHomeStringKey.InsulinEntry.defaultValue).isEqualTo("calm")
        assertThat(app.aaps.kusi.calmhome.CalmHomeStringKey.InsulinEntry.key).isEqualTo("kusi_calm_home_insulin_entry")
    }
}
