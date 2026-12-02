package app.aaps.wear.kusi

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.preference.CheckBoxPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import app.aaps.core.interfaces.sharedPreferences.SP
import app.aaps.wear.R
import app.aaps.wear.watchfaces.HaloWatchface
import app.aaps.wear.watchfaces.common.BolusRequestPrefs
import app.aaps.wear.watchfaces.common.KusiFaces
import app.aaps.wear.watchfaces.glass.GlassWatchface
import app.aaps.wear.watchfaces.orbit.OrbitWatchface
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * KUSI: watch faces. The two entry points of the face settings in the stock wear app: the system's face editor
 * (ConfigurationActivity asks [KusiFaceSettings.fragmentFor] first) and the AAPS settings menu row of the active face.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KusiFaceSettingsTest {

    @Test
    fun editorGetsTheKusiScreenOfEachFace() {
        mapOf(
            HaloWatchface::class.java.name to R.xml.watch_face_configuration_halo,
            GlassWatchface::class.java.name to R.xml.watch_face_configuration_glass,
            OrbitWatchface::class.java.name to R.xml.watch_face_configuration_orbit
        ).forEach { (className, xml) ->
            val fragment = KusiFaceSettings.fragmentFor(className)
            assertThat(fragment).isInstanceOf(KusiFaceSettingsFragment::class.java)
            assertThat(fragment!!.arguments!!.getInt(KusiFaceSettingsFragment.ARG_XML)).isEqualTo(xml)
        }
    }

    @Test
    fun editorKeepsTheStockScreenOfStockFaces() {
        assertThat(KusiFaceSettings.fragmentFor(null)).isNull()
        assertThat(KusiFaceSettings.fragmentFor("app.aaps.wear.watchfaces.CustomWatchface")).isNull()
        assertThat(KusiFaceSettings.fragmentFor("app.aaps.wear.watchfaces.CircleWatchface")).isNull()
        assertThat(KusiFaceSettings.fragmentFor("app.aaps.wear.watchfaces.DigitalStyleWatchface")).isNull()
    }

    @Test
    fun menuShowsOnlyTheActiveKusiFace() {
        assertThat(KusiFaceSettings.menuFace(sp(stockOrdinal = 0, kusi = "ORBIT"))).isEqualTo(KusiFaces.Face.ORBIT)
        assertThat(KusiFaceSettings.menuFace(sp(stockOrdinal = 1, kusi = "ORBIT"))).isNull()
        assertThat(KusiFaceSettings.menuFace(sp(stockOrdinal = 0, kusi = ""))).isNull()
    }

    @Test
    fun menuRowOpensTheSettingsOfTheActiveFace() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val label = activity.getString(R.string.label_watchface_glass)
        assertThat(KusiFaceSettings.openFromMenu(activity, sp(stockOrdinal = 0, kusi = "GLASS"), label)).isTrue()
        val started = shadowOf(activity).nextStartedActivity
        assertThat(started.component?.className).isEqualTo(KusiFaceSettingsActivity::class.java.name)
        assertThat(started.getStringExtra(KusiFaceSettingsActivity.EXTRA_FACE)).isEqualTo("GLASS")
    }

    @Test
    fun otherMenuRowsOpenNothing() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        // a row of another face, or a kusi row while a stock face is active
        assertThat(KusiFaceSettings.openFromMenu(activity, sp(stockOrdinal = 0, kusi = "GLASS"), activity.getString(R.string.label_watchface_halo))).isFalse()
        assertThat(KusiFaceSettings.openFromMenu(activity, sp(stockOrdinal = 1, kusi = "GLASS"), activity.getString(R.string.label_watchface_glass))).isFalse()
        assertThat(KusiFaceSettings.openFromMenu(activity, sp(stockOrdinal = 0, kusi = "GLASS"), "Display")).isFalse()
        assertThat(shadowOf(activity).nextStartedActivity).isNull()
    }

    @Test
    fun settingsScreenInflatesEachFaceXmlWithTheKusiRow() {
        KusiFaces.Face.entries.forEach { face ->
            val intent = Intent(RuntimeEnvironment.getApplication(), KusiFaceSettingsActivity::class.java)
                .putExtra(KusiFaceSettingsActivity.EXTRA_FACE, face.name)
            val activity = Robolectric.buildActivity(KusiFaceSettingsActivity::class.java, intent).setup().get()
            val fragment = activity.supportFragmentManager.findFragmentById(R.id.preference_container) as KusiFaceSettingsFragment
            assertThat(fragment.requireArguments().getInt(KusiFaceSettingsFragment.ARG_XML)).isEqualTo(face.settingsXml)
            val screen = fragment.preferenceScreen
            // the shared bolus request switch, default off, on every face
            val enabled = screen.findPreference<Preference>(BolusRequestPrefs.KEY_ENABLED)
            assertThat(enabled).isNotNull()
            assertThat(enabled).isInstanceOf(CheckBoxPreference::class.java)
            assertThat((enabled as CheckBoxPreference).isChecked).isFalse()
            assertThat(screen.findPreference<Preference>(BolusRequestPrefs.KEY_MODE)).isNotNull()
            for (i in 0 until screen.preferenceCount)
                assertThat(screen.getPreference(i).layoutResource).isEqualTo(R.layout.kusi_preference_multiline)
        }
    }

    @Test
    fun amountEntriesUseTheWatchLocaleAndKeepTheStoredValues() {
        val values = arrayOf<CharSequence>("0.5", "1.0")
        assertThat(KusiFaceSettingsFragment.amountEntries(values, Locale.GERMANY, "U").map { it.toString() }).containsExactly("0,5\u00A0U", "1,0\u00A0U").inOrder()
        // KUSI WA11: de-CH with the comma, as the ball ("IE" is the German string's, passed in by the screen)
        assertThat(KusiFaceSettingsFragment.amountEntries(values, Locale.forLanguageTag("de-CH"), "IE").map { it.toString() }).containsExactly("0,5\u00A0IE", "1,0\u00A0IE").inOrder()
        assertThat(KusiFaceSettingsFragment.amountEntries(values, Locale.ENGLISH, "U").map { it.toString() }).containsExactly("0.5\u00A0U", "1.0\u00A0U").inOrder()
        assertThat(values.map { it.toString() }).containsExactly("0.5", "1.0").inOrder()
    }

    @Test
    @Config(qualifiers = "de-rDE")
    fun germanWatchShowsGermanAmountsAndCancel() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            val fragment = settingsFragment(KusiFaces.Face.HALO)
            val amount = fragment.preferenceScreen.findPreference<ListPreference>(BolusRequestPrefs.KEY_AMOUNT)!!
            assertThat(amount.entries.map { it.toString() }).containsExactly("0,5\u00A0IE", "1,0\u00A0IE").inOrder() // KUSI IF05
            // stored values unchanged: the gesture reads "0.5" / "1.0"
            assertThat(amount.entryValues.map { it.toString() }).containsExactly("0.5", "1.0").inOrder()
            assertThat(amount.negativeButtonText.toString()).isEqualTo("Abbrechen")
            assertThat(fragment.preferenceScreen.findPreference<Preference>(BolusRequestPrefs.KEY_ALLOW_1_5)!!.title.toString()).isEqualTo("1,5 IE erlauben")
            assertThat(fragment.preferenceScreen.findPreference<ListPreference>(BolusRequestPrefs.KEY_MODE)!!.negativeButtonText.toString()).isEqualTo("Abbrechen")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun listStartsAndEndsInsideTheRoundScreen() {
        val fragment = settingsFragment(KusiFaces.Face.GLASS)
        val density = fragment.resources.displayMetrics.density
        val list = fragment.listView
        assertThat(list.paddingTop).isEqualTo((KusiFaceSettingsFragment.LIST_TOP_DP * density).toInt())
        assertThat(list.paddingBottom).isEqualTo((KusiFaceSettingsFragment.LIST_BOTTOM_DP * density).toInt())
        assertThat(list.clipToPadding).isFalse()
    }

    @Test
    fun choiceDialogHasTheRoundTitle() {
        val fragment = settingsFragment(KusiFaces.Face.ORBIT)
        val amount = fragment.preferenceScreen.findPreference<ListPreference>(BolusRequestPrefs.KEY_AMOUNT)!!
        fragment.onDisplayPreferenceDialog(amount)
        fragment.parentFragmentManager.executePendingTransactions()
        val dialog = fragment.parentFragmentManager.fragments.filterIsInstance<KusiListPreferenceDialog>().single()
        assertThat(dialog.preference.key).isEqualTo(BolusRequestPrefs.KEY_AMOUNT)
        assertThat(dialog.dialog).isNotNull()
    }

    private fun settingsFragment(face: KusiFaces.Face): KusiFaceSettingsFragment {
        val intent = Intent(RuntimeEnvironment.getApplication(), KusiFaceSettingsActivity::class.java)
            .putExtra(KusiFaceSettingsActivity.EXTRA_FACE, face.name)
        val activity = Robolectric.buildActivity(KusiFaceSettingsActivity::class.java, intent).setup().get()
        return activity.supportFragmentManager.findFragmentById(R.id.preference_container) as KusiFaceSettingsFragment
    }

    private fun sp(stockOrdinal: Int, kusi: String): SP = mock {
        on { getInt(R.string.key_last_selected_watchface, KusiFaces.STOCK_NONE) } doReturn stockOrdinal
        on { getString(KusiFaces.KEY_SELECTED, "") } doReturn kusi
    }
}
