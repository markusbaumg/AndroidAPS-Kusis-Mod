package app.aaps.kusi.widget

import android.content.Context
import android.content.SharedPreferences
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config as RConfig
import java.io.File

/**
 * The kusi widget of 4.x starts with the tint, dark glass and quick-bolus amounts of the 3.4 widget
 * ([KusiWidgetInheritance]), and [KusiWidgetPrefs] puts a widget's own value first. All values here are made up.
 */
@RunWith(RobolectricTestRunner::class)
@RConfig(sdk = [35])
class KusiWidgetInheritanceTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    /** The 3.4 settings file of this package, as 4.x leaves it behind */
    private fun oldSettings(): SharedPreferences = ctx.getSharedPreferences(ctx.packageName + "_preferences", Context.MODE_PRIVATE)

    private fun oldFile() = File(File(ctx.dataDir, "shared_prefs"), ctx.packageName + "_preferences.xml")

    private fun writeOld(block: SharedPreferences.Editor.() -> Unit) {
        assertThat(oldSettings().edit().apply(block).commit()).isTrue()
        assertThat(oldFile().exists()).isTrue()
    }

    /** One 3.4 widget, id 4: tint 120, dark glass, 1.5 U and 2.0 U */
    private fun writeOldWidget4() = writeOld {
        putInt("appwidget_4", 120)
        putBoolean("appwidget_use_black_4", true)
        putInt("widget_bolus1_cu_4", 150)
        putInt("widget_bolus2_cu_4", 200)
    }

    private fun kusiFile(): SharedPreferences = ctx.getSharedPreferences(KusiWidgetPrefs.FILE, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- pick (no Android state)

    @Test
    fun `pick takes all four values of the only 3_4 widget`() {
        val old = mapOf("appwidget_4" to 120, "appwidget_use_black_4" to true, "widget_bolus1_cu_4" to 150, "widget_bolus2_cu_4" to 200, "language" to "en")
        assertThat(KusiWidgetInheritance.pick(old)).isEqualTo(KusiWidgetInheritance.Inherited(4, 120, true, 150, 200))
    }

    @Test
    fun `pick takes the highest id that has a tint or an amount`() {
        val old = mapOf(
            "appwidget_3" to 10, "widget_bolus1_cu_3" to 50,
            "appwidget_9" to 77, "widget_bolus2_cu_9" to 300,
            // id 12 has only the dark glass flag: no tint and no amount, so it is not the widget to inherit from
            "appwidget_use_black_12" to true
        )
        assertThat(KusiWidgetInheritance.pick(old)).isEqualTo(KusiWidgetInheritance.Inherited(9, 77, null, null, 300))
    }

    @Test
    fun `pick does not mix the values of two widgets`() {
        // id 8 has only a tint: its missing amounts are not filled from id 2
        val old = mapOf("widget_bolus1_cu_2" to 150, "widget_bolus2_cu_2" to 200, "appwidget_8" to 30)
        assertThat(KusiWidgetInheritance.pick(old)).isEqualTo(KusiWidgetInheritance.Inherited(8, 30, null, null, null))
    }

    @Test
    fun `pick ignores the other 3_4 settings, also widget-like names`() {
        val old = mapOf(
            "Monitor_total_WidgetConfigureActivity" to 1234L, "Monitor_start_WidgetBolusActivity" to 5678L, "log_WIDGET" to true,
            "smbmaxminutes" to 90, "key_widget_1" to 3, "appwidget_id_5" to 9, "bolus1_cu_5" to 120, "approved" to 0.5f,
            "widget_bolus1_cu_7" to 75, "appwidget_7" to 40
        )
        assertThat(KusiWidgetInheritance.pick(old)).isEqualTo(KusiWidgetInheritance.Inherited(7, 40, null, 75, null))
    }

    @Test
    fun `pick finds nothing without widget keys`() {
        assertThat(KusiWidgetInheritance.pick(mapOf("language" to "en", "appwidget_use_black_6" to false, "widget_use_black_6" to false))).isNull()
        assertThat(KusiWidgetInheritance.pick(emptyMap<String, Any>())).isNull()
    }

    @Test
    fun `pick ignores names that are not prefix plus widget id, and values of another type`() {
        val old = mapOf(
            "appwidget_" to 1, "appwidget_x7" to 2, "appwidget_-3" to 3, "appwidget_7 " to 4,
            "widget_bolus1_cu_5" to "150", "widget_bolus2_cu_5" to 2.0f, "appwidget_5" to true
        )
        assertThat(KusiWidgetInheritance.pick(old)).isNull()
    }

    @Test
    fun `pick drops an amount outside the allowed range and never clamps it`() {
        for (bad in listOf(0, 4, 301, 500, -100, Int.MAX_VALUE)) {
            val picked = KusiWidgetInheritance.pick(mapOf("widget_bolus1_cu_4" to bad, "widget_bolus2_cu_4" to 250))
            assertThat(picked).isEqualTo(KusiWidgetInheritance.Inherited(4, null, null, null, 250))
        }
        // the ends of the range are allowed: 0.05 U and 3.0 U
        assertThat(KusiWidgetInheritance.pick(mapOf("widget_bolus1_cu_4" to 5, "widget_bolus2_cu_4" to 300)))
            .isEqualTo(KusiWidgetInheritance.Inherited(4, null, null, 5, 300))
    }

    @Test
    fun `the allowed amounts are the range of the configuration slider and of the bolus lock`() {
        assertThat(KusiWidgetInheritance.validAmountCu(WidgetLogic.unitsToCentiUnits(WidgetLogic.MIN_AMOUNT))).isTrue()
        assertThat(KusiWidgetInheritance.validAmountCu(WidgetLogic.unitsToCentiUnits(WidgetLogic.MAX_AMOUNT))).isTrue()
        assertThat(KusiWidgetInheritance.validAmountCu(WidgetLogic.unitsToCentiUnits(WidgetLogic.MIN_AMOUNT) - 1)).isFalse()
        assertThat(KusiWidgetInheritance.validAmountCu(WidgetLogic.unitsToCentiUnits(WidgetLogic.MAX_AMOUNT) + 1)).isFalse()
        // every amount that is inherited passes the amount check of the bolus lock, every dropped one would not
        for (cu in listOf(4, 5, 100, 250, 300, 301)) {
            val u = WidgetLogic.centiUnitsToUnits(cu)
            val refused = u < WidgetLogic.MIN_AMOUNT - 0.0001 || u > WidgetLogic.MAX_AMOUNT + 0.0001
            assertThat(KusiWidgetInheritance.validAmountCu(cu)).isEqualTo(!refused)
        }
    }

    @Test
    fun `pick drops a tint outside 0 to 255`() {
        assertThat(KusiWidgetInheritance.pick(mapOf("appwidget_4" to 999, "widget_bolus1_cu_4" to 150)))
            .isEqualTo(KusiWidgetInheritance.Inherited(4, null, null, 150, null))
    }

    // ---------------------------------------------------------------- KusiWidgetPrefs

    @Test
    fun `a freshly placed widget starts with the 3_4 values`() {
        writeOldWidget4()
        val prefs = KusiWidgetPrefs(ctx)
        // 31: a new widget id, never configured
        assertThat(prefs.opacity(31)).isEqualTo(120)
        assertThat(prefs.useBlack(31)).isTrue()
        assertThat(prefs.bolusAmountCu(31, 1)).isEqualTo(150)
        assertThat(prefs.bolusAmountCu(31, 2)).isEqualTo(200)
        assertThat(kusiFile().getInt(KusiWidgetInheritance.KEY_FROM_ID, -1)).isEqualTo(4)
    }

    @Test
    fun `a value set for a widget wins over the inherited one, for that widget only`() {
        writeOldWidget4()
        val prefs = KusiWidgetPrefs(ctx)
        prefs.setOpacity(31, 60)
        prefs.setUseBlack(31, false)
        prefs.setBolusAmountCu(31, 1, 75)
        prefs.setBolusAmountCu(31, 2, 125)
        assertThat(prefs.opacity(31)).isEqualTo(60)
        assertThat(prefs.useBlack(31)).isFalse()
        assertThat(prefs.bolusAmountCu(31, 1)).isEqualTo(75)
        assertThat(prefs.bolusAmountCu(31, 2)).isEqualTo(125)
        // a second widget still starts with the inherited values
        assertThat(prefs.opacity(32)).isEqualTo(120)
        assertThat(prefs.useBlack(32)).isTrue()
        assertThat(prefs.bolusAmountCu(32, 1)).isEqualTo(150)
        assertThat(prefs.bolusAmountCu(32, 2)).isEqualTo(200)
        // also for a new KusiWidgetPrefs (every widget update creates one)
        assertThat(KusiWidgetPrefs(ctx).bolusAmountCu(31, 1)).isEqualTo(75)
    }

    @Test
    fun `a deleted widget loses its own values, the inherited ones stay for the next widget`() {
        writeOldWidget4()
        val prefs = KusiWidgetPrefs(ctx)
        prefs.setBolusAmountCu(31, 1, 75)
        prefs.remove(31)
        assertThat(prefs.bolusAmountCu(31, 1)).isEqualTo(150)
        assertThat(prefs.bolusAmountCu(40, 2)).isEqualTo(200)
    }

    @Test
    fun `the values are inherited once - a later change of the old settings changes nothing`() {
        writeOldWidget4()
        assertThat(KusiWidgetPrefs(ctx).bolusAmountCu(31, 1)).isEqualTo(150)
        writeOld { putInt("widget_bolus1_cu_4", 300); putInt("appwidget_4", 1); putInt("widget_bolus2_cu_99", 290) }
        val prefs = KusiWidgetPrefs(ctx)
        assertThat(prefs.bolusAmountCu(31, 1)).isEqualTo(150)
        assertThat(prefs.bolusAmountCu(31, 2)).isEqualTo(200)
        assertThat(prefs.opacity(31)).isEqualTo(120)
    }

    @Test
    fun `without 3_4 settings the 4_x defaults apply, and the old settings file is not created`() {
        val prefs = KusiWidgetPrefs(ctx)
        assertThat(prefs.opacity(31)).isEqualTo(WidgetLogic.OPACITY_DEFAULT)
        assertThat(prefs.useBlack(31)).isFalse()
        assertThat(prefs.bolusAmountCu(31, 1)).isEqualTo(50)
        assertThat(prefs.bolusAmountCu(31, 2)).isEqualTo(100)
        assertThat(oldFile().exists()).isFalse()
        assertThat(kusiFile().getBoolean(KusiWidgetInheritance.KEY_DONE, false)).isTrue()
        assertThat(kusiFile().contains(KusiWidgetInheritance.KEY_FROM_ID)).isFalse()
    }

    @Test
    fun `3_4 settings without a widget - defaults, and nothing is looked up again`() {
        writeOld { putString("language", "en") }
        assertThat(KusiWidgetPrefs(ctx).bolusAmountCu(31, 1)).isEqualTo(50)
        writeOldWidget4()
        assertThat(KusiWidgetPrefs(ctx).bolusAmountCu(31, 1)).isEqualTo(50)
    }

    @Test
    fun `only the backup of the 3_4 settings file is left - it is read as SharedPreferences restores it`() {
        // Written by hand and never opened before, so SharedPreferences really loads it from the backup
        val bak = File(oldFile().path + ".bak")
        bak.parentFile!!.mkdirs()
        bak.writeText(
            "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n" +
                "    <int name=\"appwidget_4\" value=\"120\" />\n    <int name=\"widget_bolus1_cu_4\" value=\"150\" />\n</map>\n"
        )
        assertThat(oldFile().exists()).isFalse()
        val prefs = KusiWidgetPrefs(ctx)
        assertThat(prefs.opacity(31)).isEqualTo(120)
        assertThat(prefs.bolusAmountCu(31, 1)).isEqualTo(150)
        assertThat(prefs.bolusAmountCu(31, 2)).isEqualTo(100)
    }

    @Test
    fun `an old amount outside the allowed range gives the 4_x default, not the nearest allowed amount`() {
        writeOld {
            putInt("appwidget_4", 120)
            putInt("widget_bolus1_cu_4", 500)   // 5.0 U: above the 3.0 U the widget allows
            putInt("widget_bolus2_cu_4", 0)
        }
        val prefs = KusiWidgetPrefs(ctx)
        assertThat(prefs.bolusAmountCu(31, 1)).isEqualTo(50)
        assertThat(prefs.bolusAmountCu(31, 2)).isEqualTo(100)
        assertThat(kusiFile().contains(KusiWidgetInheritance.bolusKey(1))).isFalse()
        assertThat(kusiFile().contains(KusiWidgetInheritance.bolusKey(2))).isFalse()
        // the tint of the same widget is still inherited
        assertThat(prefs.opacity(31)).isEqualTo(120)
    }

    @Test
    fun `an inherited amount that is out of range in the kusi file itself is ignored when read`() {
        kusiFile().edit()
            .putBoolean(KusiWidgetInheritance.KEY_DONE, true)
            .putInt(KusiWidgetInheritance.bolusKey(1), 900)
            .putInt(KusiWidgetInheritance.bolusKey(2), 3)
            .commit()
        val prefs = KusiWidgetPrefs(ctx)
        assertThat(prefs.bolusAmountCu(31, 1)).isEqualTo(50)
        assertThat(prefs.bolusAmountCu(31, 2)).isEqualTo(100)
    }

    @Test
    fun `the old settings are only read - no key is added, changed or removed`() {
        writeOldWidget4()
        writeOld { putInt("appwidget_2", 25); putBoolean("widget_use_black_2", false) }
        val before = HashMap(oldSettings().all)
        val prefs = KusiWidgetPrefs(ctx)
        prefs.setOpacity(31, 60)
        prefs.setUseBlack(31, false)
        prefs.setBolusAmountCu(31, 1, 75)
        prefs.remove(31)
        assertThat(oldSettings().all).isEqualTo(before)
    }

    @Test
    fun `the inherited keys cannot collide with the key of a widget id`() {
        val inherited = listOf(
            KusiWidgetInheritance.KEY_DONE, KusiWidgetInheritance.KEY_FROM_ID, KusiWidgetInheritance.KEY_OPACITY,
            KusiWidgetInheritance.KEY_USE_BLACK, KusiWidgetInheritance.bolusKey(1), KusiWidgetInheritance.bolusKey(2)
        )
        assertThat(inherited.toSet()).hasSize(6)
        val perWidget = listOf("opacity_", "use_black_", "bolus1_cu_", "bolus2_cu_")
        for (key in inherited) for (prefix in perWidget) assertThat(key.startsWith(prefix)).isFalse()
    }
}
