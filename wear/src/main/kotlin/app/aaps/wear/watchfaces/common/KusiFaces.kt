package app.aaps.wear.watchfaces.common

import app.aaps.core.interfaces.sharedPreferences.SP
import app.aaps.wear.R

/**
 * KUSI: watch faces. The one place that names the three kusi faces for the stock wear app: which of them is the
 * active face, and which settings screen belongs to it.
 *
 * In 3.4 the faces were entries of the stock `SelectedWatchFace` enum. That enum stays untouched in 4.x: a kusi
 * face stores its own name under [KEY_SELECTED] and sets the stock "last selected watch face" to NONE (ordinal 0).
 * A stock face overwrites that with its own ordinal when it becomes active, so [selected] is only non-null while a
 * kusi face was the last one activated.
 */
object KusiFaces {

    enum class Face(val className: String, val settingsXml: Int, val label: Int, val icon: Int) {
        HALO("app.aaps.wear.watchfaces.HaloWatchface", R.xml.watch_face_configuration_halo, R.string.label_watchface_halo, R.drawable.watchface_halo),
        GLASS("app.aaps.wear.watchfaces.glass.GlassWatchface", R.xml.watch_face_configuration_glass, R.string.label_watchface_glass, R.drawable.watchface_glass),
        ORBIT("app.aaps.wear.watchfaces.orbit.OrbitWatchface", R.xml.watch_face_configuration_orbit, R.string.label_watchface_orbit, R.drawable.watchface_orbit)
    }

    /** Watch-only key: the name of the kusi face that was activated last. */
    const val KEY_SELECTED = "kusi_last_selected_face"

    /** Ordinal of the stock `SelectedWatchFace.NONE`. */
    const val STOCK_NONE = 0

    /** The face of a watch face service class name (as the system's editor passes it), or null for a stock face. */
    fun byClassName(className: String?): Face? = Face.entries.firstOrNull { it.className == className }

    /** [face] became the active watch face. */
    fun markSelected(sp: SP, face: Face) {
        sp.putString(KEY_SELECTED, face.name)
        sp.putInt(R.string.key_last_selected_watchface, STOCK_NONE)
    }

    /** The kusi face that is the last activated watch face, or null when a stock face was activated after it. */
    fun selected(sp: SP): Face? = selected(sp.getInt(R.string.key_last_selected_watchface, STOCK_NONE), sp.getString(KEY_SELECTED, ""))

    fun selected(stockOrdinal: Int, kusiName: String): Face? =
        if (stockOrdinal != STOCK_NONE) null else Face.entries.firstOrNull { it.name == kusiName }
}
