package app.aaps.wear.kusi

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import app.aaps.core.interfaces.sharedPreferences.SP
import app.aaps.wear.R
import app.aaps.wear.preference.WearPreferenceActivity
import app.aaps.wear.watchfaces.common.KusiFaces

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
 */
class KusiFaceSettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val xml = arguments?.getInt(ARG_XML) ?: 0
        if (xml == 0) return
        setPreferencesFromResource(xml, rootKey)
        applyRowLayout(preferenceScreen)
    }

    private fun applyRowLayout(group: PreferenceGroup?) {
        group ?: return
        for (i in 0 until group.preferenceCount) {
            val preference = group.getPreference(i)
            preference.layoutResource = R.layout.kusi_preference_multiline
            if (preference is PreferenceGroup) applyRowLayout(preference)
        }
    }

    companion object {

        @VisibleForTesting internal const val ARG_XML = "xml_res_id"

        fun newInstance(xml: Int): KusiFaceSettingsFragment =
            KusiFaceSettingsFragment().apply { arguments = Bundle().apply { putInt(ARG_XML, xml) } }
    }
}
