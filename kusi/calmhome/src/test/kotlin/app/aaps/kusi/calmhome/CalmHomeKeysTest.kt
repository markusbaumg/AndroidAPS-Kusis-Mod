package app.aaps.kusi.calmhome

import app.aaps.core.keys.PreferenceType
import app.aaps.core.keys.interfaces.NonPreferenceKey
import app.aaps.kusi.calmhome.model.CurveModel
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.wizard.StartValueRules
import app.aaps.kusi.calmhome.nav.CalmActions
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.HeroDevice
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** Calm home's settings: off by default, own key space, exported (except the per-phone screen memory). */
class CalmHomeKeysTest {

    private val all: List<NonPreferenceKey> =
        CalmHomeBooleanKey.entries + CalmHomeIntKey.entries + CalmHomeStringKey.entries + CalmHomeBooleanNonKey.entries

    @Test
    fun `calm home is off by default and nothing else is on that changes behaviour`() {
        assertThat(CalmHomeBooleanKey.Enabled.key).isEqualTo("kusi_calm_home")
        assertThat(CalmHomeBooleanKey.Enabled.defaultValue).isFalse()
        assertThat(CalmHomeBooleanKey.RememberFull.defaultValue).isFalse()
        assertThat(CalmHomeBooleanKey.TodayInRange.defaultValue).isFalse()
        // the design defaults
        assertThat(CalmHomeBooleanKey.DarkAtNight.defaultValue).isTrue()
        assertThat(CalmHomeBooleanKey.Forecast.defaultValue).isFalse()
        // 0 = follow the AAPS sensor critical age, the stock setting is never written
        assertThat(CalmHomeIntKey.SensorLifeHours.defaultValue).isEqualTo(0)
        // KUSI: insulin flow. Insulin opens Calm home's insulin sheet (owner, 30 Nov 2026); the menu and the stock dialogs stay selectable
        assertThat(CalmHomeStringKey.InsulinOpens.defaultValue).isEqualTo("sheet")
        // the design the owner has installed (1606): Family
        assertThat(CalmHomeStringKey.Design.defaultValue).isEqualTo("family")
    }

    @Test
    fun `Insulin opens - a list of the four choices, an unknown value falls back to the menu`() {
        val k = CalmHomeStringKey.InsulinOpens
        assertThat(k.key).isEqualTo("kusi_calm_home_insulin_opens")
        assertThat(k.preferenceType).isEqualTo(PreferenceType.LIST)
        assertThat(k.entries.keys).containsExactly("sheet", "menu", "calculator", "insulin").inOrder()
        assertThat(CalmActions.InsulinOpens.of("sheet")).isEqualTo(CalmActions.InsulinOpens.SHEET)
        assertThat(CalmActions.InsulinOpens.entries.map { it.value }).containsExactlyElementsIn(k.entries.keys)
        assertThat(CalmActions.InsulinOpens.of("menu")).isEqualTo(CalmActions.InsulinOpens.MENU)
        assertThat(CalmActions.InsulinOpens.of("calculator")).isEqualTo(CalmActions.InsulinOpens.CALCULATOR)
        assertThat(CalmActions.InsulinOpens.of("insulin")).isEqualTo(CalmActions.InsulinOpens.INSULIN_DIALOG)
        assertThat(CalmActions.InsulinOpens.of("quick")).isEqualTo(CalmActions.InsulinOpens.MENU)
        assertThat(CalmActions.InsulinOpens.of(null)).isEqualTo(CalmActions.InsulinOpens.MENU)
    }

    @Test
    fun `Design - a list of the four designs, Family by default, in Calm home's own settings once`() {
        val k = CalmHomeStringKey.Design
        assertThat(k.key).isEqualTo("kusi_calm_home_design")
        assertThat(k.key).startsWith("kusi_calm_")
        assertThat(k.defaultValue).isEqualTo("family")
        assertThat(HeroDevice.of(k.defaultValue)).isEqualTo(HeroDevice.D_LIT)
        assertThat(k.preferenceType).isEqualTo(PreferenceType.LIST)
        assertThat(k.entries.keys).containsExactly("family", "halo", "glass", "orbit").inOrder()
        // every entry is a device, every device an entry
        assertThat(k.entries.keys.map { HeroDevice.of(it) }).containsExactly(HeroDevice.D_LIT, HeroDevice.A_HALO, HeroDevice.B_CARD, HeroDevice.C_ORBIT).inOrder()
        assertThat(HeroDevice.entries.map { it.value }).containsExactlyElementsIn(k.entries.keys)
        assertThat(k.dependency).isEqualTo(CalmHomeBooleanKey.Enabled)
        assertThat(k.exportable).isTrue()
        // the plugin's own screen (key kusi_calm_home_settings) lists it once, right under the switch
        val items = CalmHomePlugin.SCREEN_ITEMS
        assertThat(items.count { it === k }).isEqualTo(1)
        assertThat(items.indexOf(k)).isEqualTo(items.indexOf(CalmHomeBooleanKey.Enabled) + 1)
        // every Calm home setting is on that screen exactly once
        (CalmHomeBooleanKey.entries + CalmHomeIntKey.entries + CalmHomeStringKey.entries).forEach { key ->
            assertThat(items.count { it === key }).isEqualTo(1)
        }
    }

    @Test
    fun `build 1615 - the first tab and the two start values, off by default, on Calm home's screen after Insulin entry`() {
        val first = CalmHomeStringKey.InsulinFirstTab
        assertThat(first.key).isEqualTo("kusi_calm_home_insulin_first_tab")
        assertThat(first.defaultValue).isEqualTo("carbs")
        assertThat(first.preferenceType).isEqualTo(PreferenceType.LIST)
        assertThat(first.entries.keys).containsExactly("carbs", "insulin").inOrder()
        assertThat(CalmActions.InsulinFirstTab.entries.map { it.value }).containsExactlyElementsIn(first.entries.keys)
        assertThat(CalmActions.InsulinFirstTab.of("insulin")).isEqualTo(CalmActions.InsulinFirstTab.INSULIN)
        assertThat(CalmActions.InsulinFirstTab.of("carbs")).isEqualTo(CalmActions.InsulinFirstTab.CARBS)
        assertThat(CalmActions.InsulinFirstTab.of("Insulin")).isEqualTo(CalmActions.InsulinFirstTab.CARBS)
        assertThat(CalmActions.InsulinFirstTab.of(null)).isEqualTo(CalmActions.InsulinFirstTab.CARBS)

        val carbs = CalmHomeIntKey.StartCarbs
        assertThat(carbs.key).isEqualTo("kusi_calm_home_start_carbs")
        assertThat(carbs.defaultValue).isEqualTo(0)
        assertThat(carbs.min).isEqualTo(0)
        assertThat(carbs.max).isEqualTo(60)

        val insulin = CalmHomeStringKey.StartInsulin
        assertThat(insulin.key).isEqualTo("kusi_calm_home_start_insulin")
        assertThat(insulin.defaultValue).isEqualTo("0")
        // a list, never a number field: the stored value is one of these strings or off
        assertThat(insulin.preferenceType).isEqualTo(PreferenceType.LIST)
        assertThat(insulin.entries.keys).containsExactly("0", "0.50", "1.00", "1.50", "2.00", "2.50", "3.00").inOrder()
        assertThat(insulin.entries.keys.toList()).isEqualTo(StartValueRules.INSULIN_CHOICES)
        // every value is drawn with two decimals and the unit ("%1$.2f IE"), "0" says off
        insulin.entries.forEach { (v, label) ->
            val res = label as app.aaps.core.keys.interfaces.TextRef.AndroidRes
            if (v == "0") assertThat(res.id).isEqualTo(R.string.kusi_calm_home_pref_start_insulin_off)
            else {
                assertThat(res.id).isEqualTo(R.string.kusi_calm_home_pref_start_insulin_entry)
                assertThat(res.args).containsExactly(v.toDouble())
            }
        }

        for (k in listOf(first, carbs, insulin)) {
            assertThat(k.dependency).isEqualTo(CalmHomeBooleanKey.Enabled)
            assertThat(k.exportable).isTrue()
        }
        val items = CalmHomePlugin.SCREEN_ITEMS
        val entry = items.indexOf(CalmHomeStringKey.InsulinEntry)
        assertThat(items.subList(entry + 1, entry + 4)).containsExactly(first, carbs, insulin).inOrder()
    }

    @Test
    fun `key guard - every key lives in the calm home key space and is unique`() {
        all.forEach { assertThat(it.key).startsWith("kusi_calm_home") }
        assertThat(all.map { it.key }.toSet()).hasSize(all.size)
        // never a stock key (simple mode, status lights)
        assertThat(all.map { it.key }).containsNoneOf("simple_mode", "statuslights_sage_critical", "statuslights_cage_critical")
    }

    @Test
    fun `settings are exported, the last shown screen stays on the phone`() {
        (CalmHomeBooleanKey.entries + CalmHomeIntKey.entries + CalmHomeStringKey.entries).forEach { assertThat(it.exportable).isTrue() }
        assertThat(CalmHomeBooleanNonKey.LastShownFull.exportable).isFalse()
    }

    @Test
    fun `the sub-settings depend on the switch`() {
        assertThat(CalmHomeBooleanKey.RememberFull.dependency).isEqualTo(CalmHomeBooleanKey.Enabled)
        assertThat(CalmHomeIntKey.SensorLifeHours.dependency).isEqualTo(CalmHomeBooleanKey.Enabled)
        assertThat(CalmHomeIntKey.SensorLifeHours.max).isAtLeast(360)
        assertThat(CalmHomeStringKey.InsulinOpens.dependency).isEqualTo(CalmHomeBooleanKey.Enabled)
    }

    @Test
    fun `dark at night is 22 to 07`() {
        assertThat(CalmPalette.isNight(21)).isFalse()
        assertThat(CalmPalette.isNight(22)).isTrue()
        assertThat(CalmPalette.isNight(3)).isTrue()
        assertThat(CalmPalette.isNight(6)).isTrue()
        assertThat(CalmPalette.isNight(7)).isFalse()
        // redesign (D): every dark screen at night is the night palette (the watch AOD's black field)
        assertThat(CalmPalette.pick(appDark = false, darkAtNight = true, hourOfDay = 3)).isEqualTo(CalmPalette.Night)
        assertThat(CalmPalette.pick(appDark = true, darkAtNight = false, hourOfDay = 3)).isEqualTo(CalmPalette.Night)
        assertThat(CalmPalette.pick(appDark = false, darkAtNight = false, hourOfDay = 3)).isEqualTo(CalmPalette.Light)
        assertThat(CalmPalette.pick(appDark = false, darkAtNight = true, hourOfDay = 12)).isEqualTo(CalmPalette.Light)
        assertThat(CalmPalette.pick(appDark = true, darkAtNight = false, hourOfDay = 12)).isEqualTo(CalmPalette.Dark)
        assertThat(CalmPalette.Night.dark).isTrue()
    }

    @Test
    fun `C01 - the forecast setting is off by default`() {
        assertThat(CalmHomeBooleanKey.Forecast.defaultValue).isFalse()
    }

    @Test
    fun `C09 - the axis has three tiers from the readings only`() {
        val p = { mmol: Double -> CurvePoint(0, mmol * 18.0182) }
        assertThat(CurveModel.axisTop(emptyList())).isEqualTo(CurveModel.AXIS_TOP_MGDL)
        assertThat(CurveModel.axisTop(listOf(p(11.9)))).isEqualTo(CurveModel.AXIS_TOP_MGDL)
        assertThat(CurveModel.axisTop(listOf(p(12.5)))).isEqualTo(CurveModel.AXIS_TOP_EXTENDED_MGDL)
        assertThat(CurveModel.axisTop(listOf(p(17.5)))).isEqualTo(CurveModel.AXIS_TOP_HIGH_MGDL)
    }

    @Test
    fun `C03 - the forecast keeps its first point, even before the newest reading`() {
        val now = 10_000_000_000L
        val m = 60_000L
        val readings = listOf(CurvePoint(now - 60 * m, 100.0), CurvePoint(now - 55 * m, 110.0), CurvePoint(now - 20 * m, 120.0), CurvePoint(now - 10 * m, 130.0))
        assertThat(CurveModel.segments(readings)).hasSize(2)
        val d = app.aaps.kusi.calmhome.model.CurveData(
            now = now, readings = readings + CurvePoint(now - 4 * 60 * m, 90.0),
            forecast = listOf(CurvePoint(now - 5 * m, 137.0), CurvePoint(now + 10 * m, 140.0), CurvePoint(now + 40 * m, 150.0))
        )
        assertThat(CurveModel.visibleReadings(d)).hasSize(4)
        assertThat(CurveModel.visibleForecast(d).first()).isEqualTo(CurvePoint(now - 5 * m, 137.0))
        assertThat(CurveModel.visibleForecast(d)).hasSize(2)
    }
}
