package app.aaps.wear.watchfaces.common

import app.aaps.core.interfaces.sharedPreferences.SP
import app.aaps.wear.R
import app.aaps.wear.watchfaces.HaloWatchface
import app.aaps.wear.watchfaces.glass.GlassWatchface
import app.aaps.wear.watchfaces.orbit.OrbitWatchface
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

/**
 * KUSI: watch faces. Which kusi face is the active one (the AAPS settings menu row) and which settings screen belongs
 * to a face class (the system's face editor), without the stock SelectedWatchFace enum.
 */
class KusiFacesTest {

    @Test
    fun `the face class names are the real service classes and the 3_4 manifest names`() {
        // Same names as in the 3.4.2.6 kusi build, so a face selected there stays selected after the in-place update.
        assertThat(KusiFaces.Face.HALO.className).isEqualTo(HaloWatchface::class.java.name)
        assertThat(KusiFaces.Face.GLASS.className).isEqualTo(GlassWatchface::class.java.name)
        assertThat(KusiFaces.Face.ORBIT.className).isEqualTo(OrbitWatchface::class.java.name)
        assertThat(KusiFaces.Face.entries.map { it.className }).containsExactly(
            "app.aaps.wear.watchfaces.HaloWatchface",
            "app.aaps.wear.watchfaces.glass.GlassWatchface",
            "app.aaps.wear.watchfaces.orbit.OrbitWatchface"
        )
    }

    @Test
    fun `each face has its own settings screen`() {
        assertThat(KusiFaces.Face.HALO.settingsXml).isEqualTo(R.xml.watch_face_configuration_halo)
        assertThat(KusiFaces.Face.GLASS.settingsXml).isEqualTo(R.xml.watch_face_configuration_glass)
        assertThat(KusiFaces.Face.ORBIT.settingsXml).isEqualTo(R.xml.watch_face_configuration_orbit)
    }

    @Test
    fun `a stock or unknown face class is not a kusi face`() {
        assertThat(KusiFaces.byClassName(null)).isNull()
        assertThat(KusiFaces.byClassName("")).isNull()
        assertThat(KusiFaces.byClassName("app.aaps.wear.watchfaces.CustomWatchface")).isNull()
        assertThat(KusiFaces.byClassName("app.aaps.wear.watchfaces.CircleWatchface")).isNull()
        assertThat(KusiFaces.byClassName(HaloWatchface::class.java.name)).isEqualTo(KusiFaces.Face.HALO)
        assertThat(KusiFaces.byClassName(GlassWatchface::class.java.name)).isEqualTo(KusiFaces.Face.GLASS)
        assertThat(KusiFaces.byClassName(OrbitWatchface::class.java.name)).isEqualTo(KusiFaces.Face.ORBIT)
    }

    @Test
    fun `a kusi face is selected only while the stock key says NONE`() {
        assertThat(KusiFaces.selected(KusiFaces.STOCK_NONE, "HALO")).isEqualTo(KusiFaces.Face.HALO)
        assertThat(KusiFaces.selected(KusiFaces.STOCK_NONE, "GLASS")).isEqualTo(KusiFaces.Face.GLASS)
        assertThat(KusiFaces.selected(KusiFaces.STOCK_NONE, "ORBIT")).isEqualTo(KusiFaces.Face.ORBIT)
        // a stock face (CUSTOM = 1, DIGITAL = 2, CIRCLE = 3) activated after the kusi face wins
        assertThat(KusiFaces.selected(1, "HALO")).isNull()
        assertThat(KusiFaces.selected(2, "ORBIT")).isNull()
        assertThat(KusiFaces.selected(3, "GLASS")).isNull()
    }

    @Test
    fun `nothing selected without a stored kusi face name`() {
        assertThat(KusiFaces.selected(KusiFaces.STOCK_NONE, "")).isNull()
        assertThat(KusiFaces.selected(KusiFaces.STOCK_NONE, "halo")).isNull()
        assertThat(KusiFaces.selected(KusiFaces.STOCK_NONE, "CUSTOM")).isNull()
    }

    @Test
    fun `a 3_4 ordinal of a kusi face (HALO 4, GLASS 5, ORBIT 6) selects nothing until the face starts again`() {
        // The 3.4 build stored its own enum ordinals in the stock key; 4.x has no such entries. The face writes
        // its name again when it becomes active (markSelected), so a stale ordinal only hides the menu row meanwhile.
        assertThat(KusiFaces.selected(4, "")).isNull()
        assertThat(KusiFaces.selected(5, "")).isNull()
        assertThat(KusiFaces.selected(6, "")).isNull()
    }

    @Test
    fun `markSelected stores the face name and sets the stock key to NONE`() {
        val sp = mock<SP>()
        KusiFaces.markSelected(sp, KusiFaces.Face.ORBIT)
        verify(sp).putString(KusiFaces.KEY_SELECTED, "ORBIT")
        verify(sp).putInt(R.string.key_last_selected_watchface, KusiFaces.STOCK_NONE)
    }

    @Test
    fun `selected reads both keys`() {
        val sp = mock<SP> {
            on { getInt(R.string.key_last_selected_watchface, KusiFaces.STOCK_NONE) } doReturn KusiFaces.STOCK_NONE
            on { getString(KusiFaces.KEY_SELECTED, "") } doReturn "GLASS"
        }
        assertThat(KusiFaces.selected(sp)).isEqualTo(KusiFaces.Face.GLASS)
        val stockActive = mock<SP> {
            on { getInt(R.string.key_last_selected_watchface, KusiFaces.STOCK_NONE) } doReturn 1
            on { getString(KusiFaces.KEY_SELECTED, "") } doReturn "GLASS"
        }
        assertThat(KusiFaces.selected(stockActive)).isNull()
    }
}
