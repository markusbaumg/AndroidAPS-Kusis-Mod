package app.aaps.wear.kusi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.preference.DialogPreference
import androidx.preference.ListPreference
import androidx.preference.ListPreferenceDialogFragmentCompat
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import app.aaps.core.interfaces.sharedPreferences.SP
import app.aaps.wear.R
import app.aaps.wear.interaction.actions.QuickBolusPicker
import app.aaps.wear.preference.WearPreferenceActivity
import app.aaps.wear.watchfaces.common.BolusTapGesture
import app.aaps.wear.watchfaces.common.KusiFaces
import java.util.Locale

/**
 * KUSI: watch faces. Settings screens of the Halo, Glass and Orbit faces and the two thin entry points the stock
 * wear app calls:
 * - [fragmentFor]: the system's watch face editor (long press on the face) lands in the stock ConfigurationActivity,
 *   which asks here first;
 * - [menuFace] / [openFromMenu]: the AAPS settings menu shows one row for the kusi face that is active.
 */
object KusiFaceSettings {

    /** The settings fragment for a watch face service class name, or null when it is not a kusi face. */
    fun fragmentFor(watchFaceClassName: String?): PreferenceFragmentCompat? =
        KusiFaces.byClassName(watchFaceClassName)?.let { KusiFaceSettingsFragment.newInstance(it.settingsXml) }

    /** The active kusi face for the settings menu (label and icon), or null when a stock face is active. */
    fun menuFace(sp: SP): KusiFaces.Face? = KusiFaces.selected(sp)

    /** Opens the settings of the active kusi face when [label] is its menu row. True when it was. */
    fun openFromMenu(context: Context, sp: SP, label: String): Boolean {
        val face = KusiFaces.selected(sp) ?: return false
        if (context.getString(face.label) != label) return false
        context.startActivity(Intent(context, KusiFaceSettingsActivity::class.java).putExtra(KusiFaceSettingsActivity.EXTRA_FACE, face.name))
        return true
    }
}

/** KUSI: watch faces. Hosts [KusiFaceSettingsFragment] for the face named in [EXTRA_FACE] (AAPS settings menu). */
class KusiFaceSettingsActivity : WearPreferenceActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // same look as the stock settings screens (WatchfaceConfigurationActivity)
        val view = window.decorView as ViewGroup
        removeBackgroundRecursively(view)
        view.background = ContextCompat.getDrawable(this, R.drawable.settings_background)
        view.requestFocus()
        findViewById<ViewGroup>(android.R.id.content)?.setPadding(0, 50, 0, 50)
    }

    override fun createPreferenceFragment(): PreferenceFragmentCompat {
        val face = KusiFaces.Face.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_FACE) } ?: KusiFaces.Face.HALO
        return KusiFaceSettingsFragment.newInstance(face.settingsXml)
    }

    private fun removeBackgroundRecursively(parent: View) {
        if (parent is ViewGroup)
            for (i in 0 until parent.childCount)
                removeBackgroundRecursively(parent.getChildAt(i))
        parent.background = null
    }

    companion object {

        const val EXTRA_FACE = "app.aaps.wear.kusi.EXTRA_FACE"
    }
}

/**
 * KUSI: watch faces. A face's preference xml with the kusi row layout (multiline text plus a visible checkbox).
 * The values go to the default shared preferences; WearApp turns every change into an EventWearPreferenceChange,
 * which the faces listen to.
 *
 * Display only, on top of the xml (stored values and keys unchanged):
 * - the amounts read as on the ball and in the picker ("0,5 IE" in German, de-CH too since WA11 / IF05; "0.5 U" English);
 * - the choice dialogs have a German "Abbrechen" (the framework's "Cancel" is English on some watches) and a centred,
 *   wrapping title inside the round screen ([KusiListPreferenceDialog]);
 * - the list starts and ends inside the round screen ([LIST_TOP_DP], [LIST_BOTTOM_DP]).
 */
class KusiFaceSettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val xml = arguments?.getInt(ARG_XML) ?: 0
        if (xml == 0) return
        setPreferencesFromResource(xml, rootKey)
        applyRowLayout(preferenceScreen)
        applyLocale(preferenceScreen, Locale.getDefault())
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Round screen: the first row starts where the circle is wide enough for it, the last one can scroll up to the
        // middle. The activities' own padding on android.R.id.content does not reach the list.
        val density = resources.displayMetrics.density
        listView?.apply {
            setPadding(paddingLeft, (LIST_TOP_DP * density).toInt(), paddingRight, (LIST_BOTTOM_DP * density).toInt())
            clipToPadding = false
        }
    }

    @Suppress("DEPRECATION") // setTargetFragment: how PreferenceDialogFragmentCompat finds its preference
    override fun onDisplayPreferenceDialog(preference: Preference) {
        if (preference !is ListPreference) return super.onDisplayPreferenceDialog(preference)
        if (parentFragmentManager.findFragmentByTag(DIALOG_TAG) != null) return
        KusiListPreferenceDialog.newInstance(preference.key).also {
            it.setTargetFragment(this, 0)
            it.show(parentFragmentManager, DIALOG_TAG)
        }
    }

    private fun applyRowLayout(group: PreferenceGroup?) {
        group ?: return
        for (i in 0 until group.preferenceCount) {
            val preference = group.getPreference(i)
            preference.layoutResource = R.layout.kusi_preference_multiline
            if (preference is PreferenceGroup) applyRowLayout(preference)
        }
    }

    private fun applyLocale(group: PreferenceGroup?, locale: Locale) {
        group ?: return
        for (i in 0 until group.preferenceCount) {
            val preference = group.getPreference(i)
            if (preference is DialogPreference) preference.negativeButtonText = getString(R.string.kusi_settings_cancel)
            when (preference.key) {
                getString(R.string.key_face_bolus_request_amount)    -> (preference as? ListPreference)?.let { p ->
                    p.entries = amountEntries(p.entryValues, locale, getString(R.string.face_bolus_unit)) // KUSI IF05: "IE" in German
                }

                getString(R.string.key_face_bolus_request_allow_1_5) ->
                    preference.title = getString(R.string.pref_face_bolus_request_allow_amount, QuickBolusPicker.amountText(BolusTapGesture.AMOUNT_1_5, locale))
            }
            if (preference is PreferenceGroup) applyLocale(preference, locale)
        }
    }

    companion object {

        @VisibleForTesting internal const val ARG_XML = "xml_res_id"
        private const val DIALOG_TAG = "app.aaps.wear.kusi.KusiFaceSettingsFragment.DIALOG"

        /** Space above the first row: its title starts inside the circle (a 2-line title at 30 dp side padding). */
        @VisibleForTesting internal const val LIST_TOP_DP = 30f

        /** Space under the last row, so it can scroll up out of the narrow bottom of the round screen. */
        @VisibleForTesting internal const val LIST_BOTTOM_DP = 48f

        fun newInstance(xml: Int): KusiFaceSettingsFragment =
            KusiFaceSettingsFragment().apply { arguments = Bundle().apply { putInt(ARG_XML, xml) } }

        /**
         * The amount entries for the stored values ("0.5", "1.0", unchanged): "0,5 U" in German, "0.5 U" in English,
         * as the ball shows "+0,5". A value that is not a number is shown as stored.
         */
        @VisibleForTesting internal fun amountEntries(values: Array<CharSequence>, locale: Locale, unit: String): Array<CharSequence> =
            values.map { v -> v.toString().toDoubleOrNull()?.let { QuickBolusPicker.amountText(it, locale) + "\u00A0" + unit } ?: v }.toTypedArray()
    }
}

/**
 * KUSI: watch faces. The choice dialog of the face settings: the stock list dialog with a title that is centred and
 * wraps inside the round screen (the stock title starts at the left edge and is cut by the circle).
 */
class KusiListPreferenceDialog : ListPreferenceDialogFragmentCompat() {

    override fun onPrepareDialogBuilder(builder: AlertDialog.Builder) {
        super.onPrepareDialogBuilder(builder)
        val title = preference.dialogTitle ?: preference.title ?: return
        val context = requireContext()
        val density = context.resources.displayMetrics.density
        val side = (TITLE_SIDE_DP * density).toInt()
        builder.setCustomTitle(TextView(context).apply {
            text = title
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_SP)
            setTextColor(TITLE_COLOUR)
            maxLines = 3
            setPadding(side, (TITLE_TOP_DP * density).toInt(), side, (TITLE_BOTTOM_DP * density).toInt())
        })
    }

    companion object {

        /** Side padding of the title: the circle is ~150 dp wide at the title's height on a 227 dp screen. */
        @VisibleForTesting internal const val TITLE_SIDE_DP = 36f
        @VisibleForTesting internal const val TITLE_TOP_DP = 28f
        private const val TITLE_BOTTOM_DP = 4f
        private const val TITLE_SP = 16f
        private const val TITLE_COLOUR = 0xFFF2F4F8.toInt()

        fun newInstance(key: String): KusiListPreferenceDialog =
            KusiListPreferenceDialog().apply { arguments = Bundle().apply { putString("key", key) } }
    }
}
