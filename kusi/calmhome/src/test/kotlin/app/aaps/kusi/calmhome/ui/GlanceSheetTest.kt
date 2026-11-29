package app.aaps.kusi.calmhome.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import app.aaps.kusi.calmhome.ui.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.aaps.kusi.calmhome.ui.onNodeWithText
import androidx.compose.ui.test.performClick
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.Glance
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.SheetTags
import app.aaps.kusi.calmhome.ui.sheets.StripCells
import com.google.common.truth.Truth.assertThat
import androidx.compose.runtime.CompositionLocalProvider
import app.aaps.kusi.calmhome.ui.sheets.GlanceSheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The Glance sheet (design §10 step 4) shows what the last loop run reported, as [Glance] carries it (GlanceReaderTest
 * checks that it is read from `Loop.lastRun`); it is opened by a tap on the number or the meta line and has no control.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class GlanceSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sent = mutableListOf<String>()

    private fun glance(glance: Glance?, mmol: Boolean = true) {
        val f = CalmFixtures.all(Locale.ENGLISH).first { it.name == "01_in_range" }
        compose.setContent {
            CalmHome(
                state = CalmStateMapper.map(f.input.copy(mmol = mmol)),
                curve = f.curve,
                colors = CalmPalette.Dark,
                format = CalmFormat(Locale.ENGLISH) { "14:31" },
                callbacks = CalmFixtures.allCallbacks(sent),
                glance = glance
            )
        }
        compose.onNodeWithTag(CalmTags.HERO).performClick()
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
        compose.onNodeWithTag(SheetTags.GLANCE).assertIsDisplayed()
    }

    private fun row(tag: String, vararg texts: String) = texts.forEach { compose.onNodeWithTag(tag).assert(hasText(it, substring = true)) }
    private fun strip(vararg texts: String) = row(SheetTags.GLANCE_STRIP, *texts)

    @Test
    fun `the header shows the glucose first (review of steps 1–5)`() {
        glance(CalmFixtures.GLANCE)
        compose.onNodeWithTag(StripCells.GLUCOSE_TAG, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `the glucose header is there without a loop run too`() {
        glance(null)
        compose.onNodeWithTag(StripCells.GLUCOSE_TAG, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `redesign review fix - the delta left the home screen for this tap - Glance shows it, with and without a run`() {
        glance(CalmFixtures.GLANCE)
        compose.onNodeWithTag(SheetTags.GLANCE_DELTA).assertIsDisplayed()
            .assert(hasText("Glucose change", substring = true))
            .assert(hasText("+0,1 in 5 min", substring = true))
    }

    @Test
    fun `the delta is in Glance without a loop run too`() {
        glance(null)
        compose.onNodeWithTag(SheetTags.GLANCE_DELTA).assertIsDisplayed().assert(hasText("+0,1 in 5 min", substring = true))
    }

    @Test
    fun `eventual, target and the ISF of the last run, in mmol per litre`() {
        glance(CalmFixtures.GLANCE)
        // C33: the header names the run and its age; numbers with the decimal comma (C19)
        compose.onNodeWithText("From the loop run at 14:31 · 1 min ago").assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.GLANCE_OUTDATED).assertDoesNotExist()
        row(SheetTags.GLANCE_EVENTUAL, "AAPS eventual BG (estimate)", "6,8")
        strip("5,5")
        row(SheetTags.GLANCE_ISF, "1,9 mmol/L per U · AutoISF ×1,12", "Profile ISF 2,1")
        assertThat(sent).isEmpty()
    }

    @Test
    fun `the AutoISF factor and its parts, autosens, IOB and SMB from the run`() {
        glance(CalmFixtures.GLANCE)
        row(SheetTags.GLANCE_AUTOISF, "× 1,12", "acce 1,00 · bg 1,12 · pp 1,00 · dura 1,00")
        row(SheetTags.GLANCE_AUTOSENS, "× 1,00")
        row(SheetTags.GLANCE_IOB, "1,25 U")
        row(SheetTags.GLANCE_SMB_ON, "on")
    }

    @Test
    fun `what the run asked for after the constraints`() {
        glance(CalmFixtures.GLANCE)
        row(SheetTags.GLANCE_ASKED, "Temp basal 0,85 U/h for 30 min", "SMB 0,20 U")
    }

    @Test
    fun `no change asked, SMB off with the AutoISF reason, ISF in mg per dl`() {
        glance(
            CalmFixtures.GLANCE.copy(tbrRate = null, tbrMinutes = null, smbU = null, autoIsf = CalmFixtures.GLANCE.autoIsf!!.copy(smbOn = false, smbOffReason = "odd target")),
            mmol = false
        )
        row(SheetTags.GLANCE_ASKED, "No change")
        row(SheetTags.GLANCE_SMB_ON, "off", "off: odd target")
        row(SheetTags.GLANCE_ISF, "34 mg/dL per U")
    }

    @Test
    fun `without a loop run since AAPS started it says so and shows no value`() {
        glance(null)
        compose.onNodeWithTag(SheetTags.GLANCE_NONE).assertIsDisplayed()
        compose.onNodeWithText("No loop run since AAPS started").assertIsDisplayed()
        compose.onNodeWithTag(SheetTags.GLANCE_STRIP).assertDoesNotExist()
    }

    @Test
    fun `the glance sheet closes with Cancel and opens nothing`() {
        glance(CalmFixtures.GLANCE)
        compose.onNodeWithTag(SheetTags.CANCEL).performClick()
        compose.onNodeWithTag(SheetTags.GLANCE).assertDoesNotExist()
        assertThat(sent).isEmpty()
    }

    // ---------------------------------------------------------------- C33

    private fun glanceAt(runAgeMin: Long, g: Glance = CalmFixtures.GLANCE, smbs: List<app.aaps.kusi.calmhome.model.CurveMark> = emptyList()) {
        val f = CalmFixtures.all(Locale.ENGLISH).first { it.name == "01_in_range" }
        val state = CalmStateMapper.map(f.input)
        compose.setContent {
            CompositionLocalProvider(LocalCalmColors provides CalmPalette.Dark, LocalCalmFormat provides CalmFormat(Locale.ENGLISH) { "14:31" }) {
                GlanceSheet(state, g.copy(runAt = state.now - runAgeMin * 60_000L), onDismiss = {}, recentSmbs = smbs)
            }
        }
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.waitForIdle()
    }

    @Test
    fun `C33 - a run 1 min old is current`() {
        glanceAt(1)
        compose.onNodeWithTag(SheetTags.GLANCE_OUTDATED).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.GLANCE_EVENTUAL).assertExists()
        compose.onNodeWithTag(SheetTags.GLANCE_ASKED).assertExists()
    }

    @Test
    fun `C33 - a run 7 min old may be outdated, the values stay`() {
        glanceAt(7)
        compose.onNodeWithTag(SheetTags.GLANCE_OUTDATED).assert(hasText("may be outdated"))
        compose.onNodeWithTag(SheetTags.GLANCE_EVENTUAL).assertExists()
        compose.onNodeWithTag(SheetTags.GLANCE_ASKED).assertExists()
    }

    @Test
    fun `C33 - a run 16 min old says Loop not running and hides the estimate and what it asked`() {
        glanceAt(16)
        compose.onNodeWithTag(SheetTags.GLANCE_OUTDATED).assert(hasText("Loop not running"))
        compose.onNodeWithTag(SheetTags.GLANCE_EVENTUAL).assertDoesNotExist()
        compose.onNodeWithTag(SheetTags.GLANCE_ASKED).assertDoesNotExist()
    }

    @Test
    fun `C33 - the profile ISF on its own line, the last three SMBs as stored`() {
        glanceAt(
            1, CalmFixtures.GLANCE.copy(profileIsfMgdl = 2.1 * 18.0182),
            smbs = listOf(app.aaps.kusi.calmhome.model.CurveMark(1L, 0.2), app.aaps.kusi.calmhome.model.CurveMark(2L, 0.4))
        )
        // MF9: the ISF as the run reported it (variable_sens 2,1 / 1,12 = 1,9), the profile ISF beside it
        row(SheetTags.GLANCE_ISF, "1,9 mmol/L per U · AutoISF ×1,12", "Profile ISF 2,1 mmol/L per U")
        row(SheetTags.GLANCE_SMBS, "Last SMBs", "14:31 · 0,2 U", "14:31 · 0,4 U")
    }
}
