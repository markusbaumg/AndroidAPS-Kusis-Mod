package app.aaps.kusi.calmhome.host

import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.kusi.calmhome.CalmHomeStringKey
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.ui.CalmFixtures
import app.aaps.kusi.calmhome.ui.CalmFormat
import app.aaps.kusi.calmhome.ui.CalmHome
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.GlassPane
import app.aaps.kusi.calmhome.ui.HaloRing
import app.aaps.kusi.calmhome.ui.OrbitRim
import app.aaps.kusi.calmhome.ui.ShipFixtures
import app.aaps.kusi.calmhome.ui.glassTag
import app.aaps.kusi.calmhome.ui.haloTag
import app.aaps.kusi.calmhome.ui.orbitTag
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The setting "Design" (`kusi_calm_home_design`) is read live: the host observes it like every Calm home setting
 * ([calmDesign]), so a change in the settings redraws the hero on the next frame, in the same composition, without a
 * restart. Family draws no ring, pane or orbit, Halo its open ring, Glass its calm pane, Orbit its open orbit.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class CalmDesignSettingTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private val format = CalmFormat(Locale.ENGLISH) { t -> SimpleDateFormat("HH:mm", Locale.ENGLISH).apply { timeZone = CalmFixtures.ZONE }.format(Date(t)) }

    /** The ring shapes drawn now (tag present and the ring laid out at a real size) */
    private fun drawnRings(): List<HaloRing> = HaloRing.entries.filter { ring ->
        compose.onAllNodesWithTag(haloTag(ring), useUnmergedTree = true).fetchSemanticsNodes().any { it.size.height > 0 }
    }

    /** The Glass pane forms drawn now */
    private fun drawnPanes(): List<GlassPane> = GlassPane.entries.filter { pane ->
        compose.onAllNodesWithTag(glassTag(pane), useUnmergedTree = true).fetchSemanticsNodes().any { it.size.height > 0 }
    }

    /** The Orbit forms drawn now */
    private fun drawnOrbits(): List<OrbitRim> = OrbitRim.entries.filter { rim ->
        compose.onAllNodesWithTag(orbitTag(rim), useUnmergedTree = true).fetchSemanticsNodes().any { it.size.height > 0 }
    }

    @Test
    fun `switching the design takes effect at once, without a restart`() {
        val stored = MutableStateFlow("family")
        val prefs = mock<Preferences>()
        whenever(prefs.observe(CalmHomeStringKey.Design)).thenReturn(stored)
        val s = ShipFixtures.screens(Locale.ENGLISH).first { it.name == "01_in_range" }
        // what the screen remembers: one instance across every switch = the same composition, never restarted
        val remembered = mutableSetOf<Any>()
        compose.setContent {
            remembered += remember { Any() }
            CalmHome(
                state = CalmStateMapper.map(s.input),
                curve = s.curve,
                colors = CalmPalette.Dark,
                format = format,
                callbacks = CalmFixtures.allCallbacks(mutableListOf()),
                device = calmDesign(prefs)
            )
        }
        compose.waitForIdle()
        assertWithMessage("Family (default)").that(drawnRings()).isEmpty()
        assertWithMessage("Family (default): no pane").that(drawnPanes()).isEmpty()
        assertWithMessage("Family (default): no orbit").that(drawnOrbits()).isEmpty()

        stored.value = "halo"
        compose.waitForIdle()
        assertWithMessage("Halo").that(drawnRings()).containsExactly(HaloRing.OPEN)

        stored.value = "glass"
        compose.waitForIdle()
        assertWithMessage("Glass: no ring").that(drawnRings()).isEmpty()
        assertWithMessage("Glass").that(drawnPanes()).containsExactly(GlassPane.CALM)

        stored.value = "orbit"
        compose.waitForIdle()
        assertWithMessage("Orbit: no ring").that(drawnRings()).isEmpty()
        assertWithMessage("Orbit: no pane").that(drawnPanes()).isEmpty()
        assertWithMessage("Orbit").that(drawnOrbits()).containsExactly(OrbitRim.OPEN)

        stored.value = "halo"
        compose.waitForIdle()
        assertWithMessage("Halo again").that(drawnRings()).containsExactly(HaloRing.OPEN)
        assertWithMessage("Halo again: no orbit").that(drawnOrbits()).isEmpty()

        // an unknown stored value (an older or newer export) is Family
        stored.value = "aurora"
        compose.waitForIdle()
        assertWithMessage("unknown").that(drawnRings()).isEmpty()
        assertWithMessage("unknown: no pane").that(drawnPanes()).isEmpty()
        assertWithMessage("unknown: no orbit").that(drawnOrbits()).isEmpty()
        assertWithMessage("one composition, never restarted").that(remembered).hasSize(1)
    }
}
