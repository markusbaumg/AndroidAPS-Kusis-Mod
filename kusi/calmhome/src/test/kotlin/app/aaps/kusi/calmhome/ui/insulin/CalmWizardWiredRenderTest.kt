package app.aaps.kusi.calmhome.ui.insulin

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.model.CarbsType
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.model.CurveMark
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.DeviceLife
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.calmhome.model.insulin.FlowScreen
import app.aaps.kusi.calmhome.model.wizard.SheetBDock
import app.aaps.kusi.calmhome.model.wizard.SheetBStart
import app.aaps.kusi.calmhome.nav.CalmActions
import app.aaps.kusi.calmhome.ui.AppTextTheme
import app.aaps.kusi.calmhome.ui.CalmColors
import app.aaps.kusi.calmhome.ui.CalmFixtures
import app.aaps.kusi.calmhome.ui.CalmFormat
import app.aaps.kusi.calmhome.ui.CalmHome
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.CalmTags
import app.aaps.kusi.calmhome.ui.ClipAudit
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.wizard.WizardTags
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.sin

/**
 * KUSI: calm wizard B, wired (build 1614, CALM_WIZARD_SPEC.md §24). The calm sheet as the live insulin sheet: the real
 * Calm home, its Insulin button, the real [InsulinFlow] with its controller and the calm sheet's host, against the
 * insulin flow's synthetic AAPS ([RenderInsulinBackend], profile "Generic ABC"). Nothing here is the prototype's
 * fixture: every value on the sheet is the flow's (the carbs field, the calculator's result and its tag, the quick
 * amounts, the effective max bolus, Calm home's anchors). The frames: the B2 states as the live flow draws them, the
 * hand-off to today's S6 confirm, and the switch back to build 1613's keypad. Every frame passes the clip audit;
 * choosing never prepares anything. With `-Pkusi.calmhome.renderDir=<dir>` each frame is written as
 * `<dir>/calm_wizard_wired/W_<set>_<nn>_<screen>.png` plus `index_W_<set>.txt`. Synthetic data only; nothing here doses.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "de-rDE-w384dp-h776dp-xhdpi")
class CalmWizardWiredRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it, "calm_wizard_wired").apply { mkdirs() } }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sent = mutableListOf<String>()

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    @After
    fun stop() {
        scope.cancel()
    }

    // ------------------------------------------------------------------------------------------------ the story

    private fun mmol(v: Double) = v * Constants.MMOLL_TO_MGDL

    /** One moment of the insulin flow's synthetic story (14:32: 7,4 ↗, 1,25 IE active, 30 g active, 1,00 IE 42 min ago) */
    private data class Story(
        val bg: Double = 7.4,
        val trend: TrendArrow = TrendArrow.FORTY_FIVE_UP,
        val delta: Double = 0.2,
        val bgAgeMin: Long = 1,
        val bolusIob: Double = 0.90,
        val basalIob: Double = 0.35,
        val cob: Double = 30.0,
        val lastBolusAgeMin: Long = 42
    )

    private fun input(s: Story, now: Long) = CalmInput(
        now = now,
        aps = true,
        mmol = true,
        bgMgdl = mmol(s.bg),
        bgTimestamp = now - s.bgAgeMin * MIN,
        trend = s.trend,
        deltaMgdl = mmol(s.delta),
        mode = RM.Mode.CLOSED_LOOP,
        lastLoopRun = now - MIN,
        iob = s.bolusIob + s.basalIob,
        cob = s.cob,
        profileBasal = 0.85,
        lastBolus = LastBolus(1.0, now - s.lastBolusAgeMin * MIN),
        patchPump = true,
        pod = DeviceLife.of(now - 44 * H, now, 48, 72),
        sensor = DeviceLife.of(now - 6 * 24 * H, now, 216, 240, ownLifeHours = 360),
        target = "5.5",
        hasPrediction = true,
        ttPresets = CalmFixtures.presets(Locale.GERMANY),
        profileTargetMgdl = mmol(5.5)
    )

    private fun curve(s: Story, now: Long): CurveData {
        val end = now - s.bgAgeMin * MIN
        val readings = (0 until 36).map { k ->
            val x = k / 35.0
            CurvePoint(end - k * 5 * MIN, mmol(s.bg + 0.9 * sin(x * 9.0) - 0.6 * sin(x * 3.1) - s.delta * 2 * x))
        }.reversed()
        return CurveData(now = now, readings = readings, boluses = listOf(CurveMark(now - s.lastBolusAgeMin * MIN, 1.0)))
    }

    private data class Variant(val set: String, val locale: Locale, val colors: CalmColors, val font: Float)

    private var story by mutableStateOf(Story())
    private var variant by mutableStateOf(Variant("", Locale.GERMANY, CalmPalette.Dark, 1f))
    private var font by mutableFloatStateOf(1f)
    private var entry by mutableStateOf(CalmActions.InsulinEntry.CALM)

    /** build 1615: the settings "Insulin-Blatt öffnet mit" and "Startwert …" (defaults: Kohlenhydrate, both off) */
    private var firstTab by mutableStateOf(CalmActions.InsulinFirstTab.CARBS)
    private var starts by mutableStateOf(SheetBStart())
    private var homeInput by mutableStateOf<CalmInput?>(null)
    private var hooks by mutableStateOf<InsulinFlowHooks?>(null)
    private var generation by mutableIntStateOf(0)
    private lateinit var backend: RenderInsulinBackend
    /** the story's clock: 14:32 (build 1615 review fixes: 23:40 for the night rule's frame, then back) */
    private var now = CalmFixtures.at(14, 32)

    private fun format(locale: Locale) = CalmFormat(locale) { t -> SimpleDateFormat("HH:mm", locale).apply { timeZone = CalmFixtures.ZONE }.format(Date(t)) }

    private fun setUp(v: Variant) {
        variant = v
        font = v.font
        compose.setContent {
            val input = homeInput ?: return@setContent
            val h = hooks ?: return@setContent
            val d = LocalDensity.current
            AppTextTheme {
                CompositionLocalProvider(LocalDensity provides Density(d.density, font)) {
                    key(generation) {
                        CalmHome(
                            state = CalmStateMapper.map(input),
                            curve = curve(story, now),
                            colors = variant.colors,
                            format = format(variant.locale),
                            callbacks = CalmFixtures.allCallbacks(sent).copy(
                                insulinOpens = CalmActions.InsulinOpens.SHEET, insulinFlow = h, insulinEntry = entry,
                                insulinFirstTab = firstTab, insulinStart = starts
                            )
                        )
                    }
                }
            }
        }
    }

    /** A fresh Calm home for [s]: a new synthetic AAPS, nothing open, nothing prepared */
    private fun start(s: Story) {
        story = s
        backend = RenderInsulinBackend(
            context = compose.activity, clock = now, bgMmol = s.bg, bolusIob = s.bolusIob, basalIob = s.basalIob, cob = s.cob,
            lastBgAt = now - s.bgAgeMin * MIN, newestBolus = 7L to now - s.lastBolusAgeMin * MIN
        )
        homeInput = input(s, now)
        hooks = InsulinFlowHooks(
            backend = backend, scope = scope, gate = { sent += "gate"; it() }, penGate = { it() }, ttAllowed = true,
            monoMs = { compose.mainClock.currentTime }
        )
        generation++
        reviews = 0
        compose.waitForIdle()
    }

    private fun advance(ms: Long) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag, useUnmergedTree = true).performClick()
        compose.waitForIdle()
    }

    /** The node whose test tag starts with [prefix] and contains [part] (the start words' tags carry their label) */
    private fun tagLike(prefix: String, part: String): String = compose.onAllNodes(
        androidx.compose.ui.test.SemanticsMatcher("tag $prefix*$part*") { n ->
            n.config.getOrNull(SemanticsProperties.TestTag)?.let { it.startsWith(prefix) && it.contains(part) } == true
        }, useUnmergedTree = true
    ).fetchSemanticsNodes().first().config[SemanticsProperties.TestTag]

    /**
     * The dock's role lock (§23.13, dosing review R2) runs on the phone's real clock: a role the user did not cause (a
     * result that arrives) ignores taps for 800 ms. The test waits it out as a user would.
     */
    private fun roleLockPassed() = Thread.sleep(SheetBDock.ROLE_LOCK_MS + 80L)

    private fun open() {
        tap(CalmTags.BTN_INSULIN)
        advance(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
    }

    private fun openByHold() {
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performTouchInput { longClick() }
        compose.waitForIdle()
        advance(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
    }

    private fun close() {
        tap(WizardTags.CLOSE)
        advance(500L)
    }

    private fun exists(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun text(tag: String): String = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let { n ->
        (n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "") +
            (n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") ?: "")
    } ?: ""

    private fun heroNumberHeightDp(): Float =
        compose.onAllNodesWithTag(WizardTags.HERO_NUMBER, useUnmergedTree = true).fetchSemanticsNodes().first().size.height / compose.density.density

    /** UX review F1: the height of the text [number] inside the node tagged [tag] (S6's amount, S1-F's field) */
    private fun numeralHeightDp(tag: String, number: String): Float {
        val root = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().first()
        fun find(n: SemanticsNode): SemanticsNode? =
            if (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == number } == true) n else n.children.firstNotNullOfOrNull { find(it) }
        val node = find(root) ?: error("no \"$number\" in $tag")
        return node.size.height / compose.density.density
    }

    /** UX review M1: where the sheet's body starts (dp from the window's top) */
    private fun sheetTopDp(): Float =
        compose.onAllNodesWithTag(WizardTags.B_SHEET, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.top / compose.density.density

    private fun shown(text: String): Boolean = compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun amountText(v: Double) = String.format(variant.locale, "%.2f", v)

    // ------------------------------------------------------------------------------------------------ the frames

    private val bad = mutableListOf<String>()
    private val index = StringBuilder()
    private var frameNo = 0

    private fun frame(screen: String, what: String) {
        // UX review N4: the press ripple of the last tap has faded before the picture
        compose.mainClock.advanceTimeBy(RIPPLE_MS)
        compose.waitForIdle()
        val file = "W_${variant.set}_%02d_$screen".format(++frameNo)
        ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).forEach { bad += "$file: $it" }
        renderDir?.let { dir ->
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            FileOutputStream(File(dir, "$file.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            index.append("$file.png\t$what\n")
        }
    }

    /** the prepares the primary started so far in this story (each one a tap on "… prüfen") */
    private var reviews = 0

    private fun noPrepare(at: String) {
        assertWithMessage("$at: choosing prepares nothing").that(backend.prepares).isEqualTo(reviews)
        assertWithMessage("$at: nothing given").that(backend.committed).isEmpty()
        assertWithMessage("$at: no confirm").that(exists(FlowTags.CONFIRM_LINES)).isFalse()
    }

    private val low = Story(bg = 3.6, trend = TrendArrow.FORTY_FIVE_DOWN, delta = -0.2, bolusIob = 0.30, basalIob = 0.0, cob = 0.0, lastBolusAgeMin = 180)
    private val oldGlucose = Story(bgAgeMin = 14)
    private val falling = Story(bg = 6.8, trend = TrendArrow.DOUBLE_DOWN, delta = -1.2, cob = 0.0, lastBolusAgeMin = 180)

    /** build 1615: a quiet afternoon for the start values (0,40 IE active, the last bolus 3 h ago, no active carbs) */
    private val quiet = Story(bolusIob = 0.30, basalIob = 0.10, cob = 0.0, lastBolusAgeMin = 180)

    /**
     * Build 1615 (R11-5): an untouched start value takes no tap before 1 420 ms after the open (the host's clock, Compose's
     * main clock here) nor before the dock's role lock (the phone's real clock) has passed
     */
    private fun startLockPassed() {
        advance(800L)
        roleLockPassed()
    }

    /** Code review F6 (build 1615): TalkBack's label for the hold on Calm home's Insulin says what the hold opens */
    private fun holdLabel(): String? =
        compose.onNodeWithTag(CalmTags.BTN_INSULIN, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsActions.OnLongClick)?.label

    private fun str(id: Int): String = compose.activity.getString(id)

    /** §25.2 decision 3: the wired carbs-only words never carry grams */
    private fun carbsOnlyHasNoDigits() {
        val t = text(WizardTags.PRIMARY_TEXT)
        assertWithMessage("\"$t\" is the plain carbs-only label").that(t).isEqualTo(compose.activity.getString(app.aaps.kusi.calmhome.R.string.kusi_wizb_carbs_only_plain))
        assertWithMessage("no grams in \"$t\"").that(t.any { it.isDigit() }).isFalse()
    }

    /** §25.2 decision 9: the wired cue card sits 8 dp under the header (tabs and ✕), in every state */
    private fun cueUnderHeader(at: String) {
        val header = compose.onAllNodesWithTag(WizardTags.EL_HEADER, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.bottom
        val cue = compose.onAllNodesWithTag(WizardTags.CUE, useUnmergedTree = true).fetchSemanticsNodes().first()
        val card = cue.children.firstOrNull()?.boundsInRoot?.top ?: (cue.boundsInRoot.top + 8f * compose.density.density)
        assertWithMessage("$at: the cue card 8 dp under the header").that((card - header) / compose.density.density).isWithin(1f).of(8f)
    }

    /** Build 1615 (§25): the first tab and the start values, frames 24 to 35 of every set */
    private fun startFrames() {
        val ie = compose.activity.getString(app.aaps.kusi.calmhome.R.string.kusi_wizb_start_shown)
        firstTab = CalmActions.InsulinFirstTab.INSULIN
        starts = SheetBStart(carbsG = 20, insulinU = 2.0)

        // ---- the setting "Insulin-Blatt öffnet mit: Insulin" with "Startwert Insulin 2,00 IE": a tap
        start(quiet)
        open()
        assertWithMessage("a tap opens the setting's tab at its start value").that(text(WizardTags.PRIMARY_TEXT)).contains(amountText(2.0))
        assertWithMessage("the provenance line").that(exists(WizardTags.START_SHOWN)).isTrue()
        // UX review F4: right under the number the label says where the amount comes from
        assertWithMessage("Startwert, ohne Rechner").that(shown(str(app.aaps.kusi.calmhome.R.string.kusi_wizb_start_label).replace(" ", app.aaps.kusi.calmhome.model.wizard.WizardReasons.NBSP))).isTrue()
        frame("first_insulin_tap_2_00", "\"Insulin-Blatt öffnet mit: Insulin\" and \"Startwert Insulin: 2,00 IE\": a tap opens Insulin at 2,00 IE, under the number \"Startwert, ohne Rechner\" (UX review F4), under the bar the quiet line \"$ie\"; nothing is prepared (choosing never gives)")
        noPrepare("start applied")
        // R11-5: "tap Insulin, tap again in the same place" reaches nothing (1 420 ms after the open, 800 ms after it showed)
        tap(WizardTags.EL_PRIMARY)
        advance(100L)
        noPrepare("a blind tap on the pre-filled amount")
        startLockPassed()
        tap(WizardTags.EL_PRIMARY)
        reviews++
        advance(400L)
        assertWithMessage("the untouched start value goes to today's confirm").that(exists(FlowTags.CONFIRM_LINES)).isTrue()
        advance(6_000L)
        frame("start_handoff_confirm_2_00", "\"2,00 IE prüfen\" on the untouched start value → the quick amounts' prepare (its rules again at the tap) → today's S6 confirm \"feste Menge, ohne Rechner\", hold to give")
        tap(FlowTags.CANCEL)
        advance(400L)
        assertThat(backend.committed).isEmpty()
        close()

        // ---- the hold: the other tab, its own start value
        assertWithMessage("TalkBack: the hold opens Kohlenhydrate").that(holdLabel()).isEqualTo(str(app.aaps.kusi.calmhome.R.string.kusi_calm_a11y_hold_carbs_direct))
        openByHold()
        assertWithMessage("the hold opens Kohlenhydrate at 20 g").that(backend.wizardState()!!.carbs).isEqualTo(20)
        frame("first_insulin_hold_carbs_20g", "holding Insulin with the first tab Insulin: Kohlenhydrate at 20 g (\"Startwert Kohlenhydrate: 20 g\") with the calculator's answer for exactly 20 g and the line \"$ie\"")
        noPrepare("hold carbs")
        close()

        // ---- the default first tab (Kohlenhydrate): a tap at 20 g
        firstTab = CalmActions.InsulinFirstTab.CARBS
        start(quiet)
        assertWithMessage("TalkBack: the hold opens Insulin").that(holdLabel()).isEqualTo(str(app.aaps.kusi.calmhome.R.string.kusi_calm_a11y_hold_insulin_direct))
        open()
        assertThat(backend.wizardState()!!.carbs).isEqualTo(20)
        frame("start_carbs_20g_default_tap", "the default first tab Kohlenhydrate with \"Startwert Kohlenhydrate: 20 g\": a tap opens 20 g and the calculator's answer for it; a touch of the bar, ± or a word makes it your own value")
        noPrepare("carbs start")
        close()

        // ---- a low: Kohlenhydrate whatever the setting, at 0 g, "Nur KH eintragen" leads
        firstTab = CalmActions.InsulinFirstTab.INSULIN
        start(low)
        assertWithMessage("TalkBack: in a low the hold opens Kohlenhydrate too").that(holdLabel()).isEqualTo(str(app.aaps.kusi.calmhome.R.string.kusi_calm_a11y_hold_carbs_direct))
        open()
        assertWithMessage("a low opens Kohlenhydrate").that(backend.wizardState()!!.carbs).isEqualTo(0)
        carbsOnlyHasNoDigits()
        cueUnderHeader("low")
        frame("start_low_opens_carbs", "3,6 ↘ with the first tab Insulin: the sheet opens on Kohlenhydrate at 0 g (no start value in a low), the red card right under the tabs, \"Nur KH eintragen\" leads (§25.2 decisions 2, 9)")
        noPrepare("low start")
        tap(WizardTags.TAB_INSULIN)
        assertWithMessage("a tab switch starts at 0").that(text(WizardTags.PRIMARY_TEXT)).doesNotContain(amountText(2.0))
        cueUnderHeader("low insulin")
        frame("start_low_insulin_tab", "in the low the Insulin tab stays a tab: 0,00 IE (a tab switch starts at 0), the red card warns, never a lock")
        noPrepare("low insulin")
        close()

        // ---- falling fast: no start value, the quick amounts' own words
        start(falling)
        open()
        assertWithMessage("falling fast: 0,00 IE").that(text(WizardTags.PRIMARY_TEXT)).doesNotContain(amountText(2.0))
        // UX review F2: the quick-off words say that the start value is not there
        assertWithMessage("the helper names the start value").that(text(WizardTags.HELPER)).contains("Startwert")
        frame("start_falling_insulin_0", "6,8 ⇊ with \"Startwert Insulin: 2,00 IE\": the Insulin tab at 0,00 IE, the helper line \"Kein Startwert · Schnellmengen aus.\" under the amber cue (at font 1,3 one amber line \"Glukose fällt schnell: kein Startwert\", §25.2 decision 10, UX review F2)")
        noPrepare("falling start")
        close()

        // ---- old glucose: Kohlenhydrate whatever the setting, the fingerstick first
        start(oldGlucose)
        open()
        assertWithMessage("old glucose opens Kohlenhydrate at 0 g").that(backend.wizardState()!!.carbs).isEqualTo(0)
        cueUnderHeader("old glucose")
        // UX review F1: the fingerstick also at 0 g (it only opens build 1613's S1-F)
        assertWithMessage("Fingerstich eingeben at 0 g").that(text(WizardTags.PRIMARY_TEXT)).isEqualTo(str(app.aaps.kusi.calmhome.R.string.kusi_wizb_fs_enter))
        frame("start_old_glucose_carbs", "the reading is 14 min old, first tab Insulin: the sheet opens on Kohlenhydrate at 0 g, the amber card under the tabs, \"Fingerstich eingeben\" also at 0 g (UX review F1; it opens build 1613's S1-F, nothing is given or recorded)")
        roleLockPassed()
        tap(WizardTags.EL_PRIMARY)
        assertWithMessage("1613's fingerstick field").that(exists(FlowTags.FS_FIELD)).isTrue()
        noPrepare("old glucose fingerstick")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertWithMessage("Back returns to the calm sheet").that(exists(WizardTags.B_SHEET)).isTrue()
        noPrepare("old glucose start")
        close()

        // ---- a bolus 12 min ago: 0,00 IE with the reason
        start(Story(bolusIob = 0.85, basalIob = 0.10, cob = 0.0, lastBolusAgeMin = 12))
        open()
        assertWithMessage("the reason").that(text(WizardTags.START_OFF)).contains("12")
        frame("start_recent_bolus_12min", "a bolus 12 min ago: the Insulin tab at 0,00 IE, \"Kein Startwert: Bolus vor 12 Min.\" in the helper line (no extra height)")
        noPrepare("recent bolus")
        close()

        // ---- 2,40 IE active: 0,00 IE with the reason
        start(Story(bolusIob = 2.0, basalIob = 0.4, cob = 0.0, lastBolusAgeMin = 150))
        open()
        assertWithMessage("the reason").that(text(WizardTags.START_OFF)).contains(amountText(2.4))
        frame("start_iob_2_40", "2,40 IE active: the Insulin tab at 0,00 IE, \"Kein Startwert: 2,40 IE aktiv\" (from 1,00 IE active no start value)")
        noPrepare("iob")
        close()

        // ---- a low arrives while the untouched start value shows: back to 0,00, the red card says why
        start(quiet)
        open()
        assertThat(text(WizardTags.PRIMARY_TEXT)).contains(amountText(2.0))
        homeInput = homeInput!!.copy(bgMgdl = mmol(3.6), bgTimestamp = now, deltaMgdl = mmol(-0.2), trend = TrendArrow.FORTY_FIVE_DOWN)
        compose.waitForIdle()
        assertWithMessage("withdrawn").that(text(WizardTags.PRIMARY_TEXT)).doesNotContain(amountText(2.0))
        assertWithMessage("the low says it once: the red card").that(exists(WizardTags.START_OFF)).isFalse()
        frame("start_withdrawn_new_low", "a new reading 3,6 while the untouched 2,00 IE showed: the start value goes back to 0,00 IE at once and never comes back in this open; the red card says why")
        noPrepare("withdrawn")
        close()

        // ---- a max bolus of 2,40 IE: 2,00 IE is 80 % of it, no start value
        start(quiet)
        backend.maxBolusValue = 2.4
        open()
        assertWithMessage("the reason").that(exists(WizardTags.START_OFF)).isTrue()
        frame("start_near_max_2_40", "max bolus 2,40 IE: 2,00 IE is 80 % of it, so the Insulin tab opens at 0,00 IE, \"Kein Startwert: nahe an deinem Max-Bolus\" (never the amber near-max zone, never clamped)")
        noPrepare("near max")
        close()

        // ---- UX review F3: the night rule (23:00 to 05:59): 0,00 IE with "Kein Startwert in der Nacht"
        now = CalmFixtures.at(23, 40)
        start(quiet)
        open()
        assertWithMessage("no start value at night").that(text(WizardTags.PRIMARY_TEXT)).doesNotContain(amountText(2.0))
        assertWithMessage("the night words").that(text(WizardTags.START_OFF).replace(app.aaps.kusi.calmhome.model.wizard.WizardReasons.NBSP, " ")).isEqualTo(str(app.aaps.kusi.calmhome.R.string.kusi_wizb_start_off_night))
        frame("start_night_insulin_0", "23:40, a quiet evening, \"Startwert Insulin: 2,00 IE\": the Insulin tab at 0,00 IE, \"Kein Startwert in der Nacht\" (23:00 to 05:59; the night palette's frames 24, 26 and 27 stand for 22:00 to 22:59 and 06:00 to 06:59)")
        noPrepare("night")
        close()
        now = CalmFixtures.at(14, 32)

        // ---- UX review F3: a withheld carbs start value: the hold 12 min after a bolus opens Kohlenhydrate at 0 g
        start(Story(bolusIob = 0.85, basalIob = 0.10, cob = 0.0, lastBolusAgeMin = 12))
        openByHold()
        assertWithMessage("the hold opens Kohlenhydrate at 0 g").that(backend.wizardState()!!.carbs).isEqualTo(0)
        assertWithMessage("the reason").that(text(WizardTags.START_OFF)).contains("12")
        frame("start_carbs_withheld_bolus_12min", "holding Insulin 12 min after a bolus (first tab Insulin, \"Startwert Kohlenhydrate: 20 g\"): Kohlenhydrate at 0 g, \"Kein Startwert: Bolus vor 12 Min.\" in the helper line; the bar, the words and Genau work as always")
        noPrepare("carbs withheld")
        close()

        firstTab = CalmActions.InsulinFirstTab.CARBS
        starts = SheetBStart()
    }

    private fun runAll(v: Variant) {
        setUp(v)
        start(Story())

        // ---- Kohlenhydrate (a tap): the calculator first
        open()
        assertThat(sent).contains("gate")
        assertWithMessage("a tap opens Kohlenhydrate").that(exists(WizardTags.B_SHEET)).isTrue()
        frame("carbs_open_0g", "a tap on Insulin: the calm sheet on Kohlenhydrate at 0 g, \"Menge wählen\" off; Calm home's hero stays visible above it (W3: the anchors are Calm home's own)")
        noPrepare("open")
        tap(WizardTags.WORD_PREFIX + "45_g")
        val amount45 = backend.wizardAnswer()
        assertWithMessage("the primary names the calculator's own amount").that(text(WizardTags.PRIMARY_TEXT)).contains(String.format(variant.locale, "%.2f", amount45))
        frame("carbs_45g_word", "the start word 45 g: the carbs field is 45 g, the calculator's answer %.2f IE for exactly these inputs (H9) with the summing reasons; the one button \"… IE prüfen\"".format(variant.locale, amount45))
        noPrepare("45 g")
        val digits = heroNumberHeightDp()

        // a newer reading on Calm home that the calculator has not followed yet: never the older value (W2)
        homeInput = homeInput!!.copy(bgMgdl = mmol(7.9), bgTimestamp = now)
        compose.waitForIdle()
        assertWithMessage("pending while the calculator follows").that(exists(WizardTags.HERO_NUMBER)).isFalse()
        frame("carbs_new_reading_waits", "a new reading 7,9 is on Calm home, the calculator still has 7,4: the IE slot is \"…\", no button, \"Rechner wartet auf den neuen Wert\" (W2: a value for an older reading is never offered)")
        backend.newReading(7.9, at = now)
        compose.waitForIdle()
        frame("carbs_new_reading_followed", "the calculator followed 7,9: its new answer %.2f IE (the button's new amount ignores taps for 800 ms, R2)".format(variant.locale, backend.wizardAnswer()))
        val mainTop = sheetTopDp()

        // ---- Mehr, Anpassen, So rechnet AAPS, Genau
        tap(WizardTags.EL_MORE)
        frame("carbs_mehr", "\"⌃ Mehr\": So rechnet AAPS, Genau eingeben, Nur KH eintragen, Anpassen, Pen-Dosis, Ganzer AAPS-Rechner")
        tap(WizardTags.MEHR_ROW_PREFIX + "adjust")
        assertWithMessage("Anpassen has no \"… prüfen\": Fertig is the way on (UX F2, R10-1)").that(exists(WizardTags.EL_PRIMARY)).isFalse()
        frame("carbs_adjust", "Mehr → Anpassen: today's S3 inside the sheet (trend, COB, TT, %, correction, eating time, carbs type); no \"… prüfen\" here: \"Fertig\" goes back to the number and its reasons (UX F2, R10-1)")
        tap("calm_ins_carb_type_CAKE")
        frame("carbs_adjust_kuchen", "Anpassen → Kuchen: the calculator's inputs changed; the sheet offers only the answer for Kuchen's own inputs (R1)")
        tap("calm_ins_adjust_done")
        // R10-4: the calculator counts Kuchen's carbs now (90 %); the rest is AAPS's eCarbs, not in this sum
        assertWithMessage("Kuchen: the carbs counted now").that(backend.wizardState()!!.insulinFromCarbs).isWithin(1e-9).of(CarbsType.CAKE.carbsNow(45) / 10.0)
        frame("carbs_kuchen_main", "back from Anpassen with Kuchen: the main page with the calculator's answer for 40 g now and 9 g later (AAPS's eCarbs); the reasons count the 40 g")
        // on a page, "⌄ Zurück" (the Mehr element) is the way back
        tap(WizardTags.EL_MORE)
        tap(WizardTags.MEHR_ROW_PREFIX + "how")
        frame("carbs_details", "Mehr → So rechnet AAPS: the sum first, every term with its unit (from carbs, from glucose, active insulin, COB)")
        tap(WizardTags.EL_MORE)
        tap(WizardTags.EL_MORE)
        tap(WizardTags.MEHR_ROW_PREFIX + "exact")
        // Genau edits the carbs field itself (one source, R5): ⌫ ⌫ 6 0
        listOf("back", "back", "6", "0").forEach { tap(FlowTags.KEY_PREFIX + it) }
        assertThat(backend.wizardAnswer()).isGreaterThan(0.0)
        frame("carbs_exact_above_max", "Genau eingeben, 60 g typed: kept as typed, never clamped (R4); the button says \"Höchstens 48 g auf einmal\" and stays off")
        noPrepare("exact")
        listOf("back", "back", "4", "5").forEach { tap(FlowTags.KEY_PREFIX + it) }
        tap(WizardTags.EL_MORE)
        assertWithMessage("after Genau the sheet is back at its main top (UX M1)").that(sheetTopDp()).isWithin(1f).of(mainTop)
        // back to Normal for the hand-off
        tap(WizardTags.EL_MORE)
        tap(WizardTags.MEHR_ROW_PREFIX + "adjust")
        tap("calm_ins_carb_type_BREAD")
        tap("calm_ins_adjust_done")

        // ---- the hand-off: the one button → today's prepare → today's S6 confirm and hold
        roleLockPassed()
        tap(WizardTags.EL_PRIMARY)
        reviews++
        advance(400L)
        assertWithMessage("the primary goes to today's confirm").that(exists(FlowTags.CONFIRM_LINES)).isTrue()
        advance(6_000L)
        frame("handoff_confirm", "\"… IE prüfen\" → today's prepare → today's S6 confirm (the master's own lines, Bolus %.2f IE + 45 g), hold about 1 s to give".format(variant.locale, backend.wizardAnswer()))
        tap(FlowTags.CANCEL)
        advance(400L)
        assertWithMessage("Cancel goes back to the sheet").that(exists(WizardTags.B_SHEET)).isTrue()
        assertWithMessage("after Abbrechen the sheet is back at its main top (UX M1)").that(sheetTopDp()).isWithin(1f).of(mainTop)
        frame("handoff_cancel_back", "Abbrechen on the confirm: back on the sheet at its main top, 45 g kept, the prepared id discarded; nothing was given")
        assertThat(backend.committed).isEmpty()
        assertThat(backend.discarded).hasSize(1)
        close()

        // ---- Insulin (the hold): your own amount
        sent.clear()
        openByHold()
        assertThat(sent).containsExactly("gate")
        frame("insulin_hold_open", "holding Insulin: the calm sheet on Insulin at 0,00 IE (owner, 1 Dec 2026); the calculator is one tab away")
        tap(tagLike(WizardTags.WORD_PREFIX, "1,00"))
        frame("insulin_word_1_00", "the start word 1,00 IE: today's quick amount, the button \"1,00 IE prüfen\" (R3: it stays a quick amount)")
        tap(WizardTags.PLUS)
        frame("insulin_own_1_05", "+ one step: an own amount now, 1,05 IE (two decimals and IE always); the button hands it to today's own-amount prepare")
        noPrepare("insulin")
        roleLockPassed()
        tap(WizardTags.EL_PRIMARY)
        reviews++
        advance(400L)
        assertWithMessage("the own amount goes to today's confirm").that(exists(FlowTags.CONFIRM_LINES)).isTrue()
        advance(6_000L)
        frame("insulin_confirm", "\"1,05 IE prüfen\" → today's own-amount prepare → today's S6 confirm (Bolus 1,05 IE), hold to give")
        tap(FlowTags.CANCEL)
        advance(400L)
        close()

        // ---- a low: a red warning, never a lock; "Nur KH eintragen" strong
        start(low)
        open()
        tap(WizardTags.WORD_PREFIX + "15_g")
        frame("low_carbs", "3,6 ↘ and 15 g: the red low card on the sheet, the strong button \"Nur KH eintragen\" (the stock carbs dialog); insulin stays two taps away in Mehr, never locked")
        noPrepare("low")
        tap(WizardTags.EL_MORE)
        assertWithMessage("Mehr keeps the low in one red line (UX M3)").that(exists(WizardTags.MEHR_LOW)).isTrue()
        frame("low_mehr", "in the low, Mehr keeps one red line \"Glukose tief: 3,6.\" and starts with the insulin row of the calculator's own answer for 15 g")
        val lowAmount = backend.wizardAnswer()
        tap(WizardTags.MEHR_ROW_PREFIX + "low_insulin")
        reviews++
        advance(400L)
        assertWithMessage("the low's insulin row goes to today's confirm").that(exists(FlowTags.CONFIRM_LINES)).isTrue()
        advance(6_000L)
        frame("low_confirm", "Mehr → \"Insulin %s IE prüfen\" in the low: today's S6 confirm with its own red low warning (never a lock), hold about 1 s to give".format(amountText(lowAmount)))
        tap(FlowTags.CANCEL)
        advance(400L)
        assertWithMessage("Cancel goes back to the sheet").that(exists(WizardTags.B_SHEET)).isTrue()
        assertThat(backend.committed).isEmpty()
        close()

        // ---- old glucose: the fingerstick first (as 1613)
        start(oldGlucose)
        open()
        tap(WizardTags.WORD_PREFIX + "45_g")
        assertWithMessage("old glucose: no \"waits for the new reading\" (R10-2)").that(shown(compose.activity.getString(app.aaps.kusi.calmhome.R.string.kusi_wizb_waits_reading))).isFalse()
        assertWithMessage("old glucose: one message, the card (UX M2)").that(shown(compose.activity.getString(app.aaps.kusi.calmhome.R.string.kusi_calm_dialogs_only_glucose_old))).isFalse()
        frame("old_glucose_fingerstick", "the reading is 14 min old: the amber card says it once, the slot says \"erst Glukose\", the button \"Fingerstich eingeben\" (no \"Rechner wartet\": R10-2); Mehr has \"Ohne Glukose rechnen\"")
        tap(WizardTags.EL_PRIMARY)
        assertWithMessage("1613's fingerstick field").that(exists(FlowTags.FS_FIELD)).isTrue()
        frame("old_glucose_s1f", "\"Fingerstich eingeben\" → build 1613's fingerstick field (S1-F) in the same sheet; Back returns to the calm sheet")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertWithMessage("Back returns to the calm sheet").that(exists(WizardTags.B_SHEET)).isTrue()
        close()

        // ---- falling fast: the quick amounts are off, the reason on the sheet
        start(falling)
        openByHold()
        frame("insulin_falling_quick_off", "6,8 ⇊ falling fast: no start words on the Insulin tab, the reason under the bar; an own amount still goes through today's checks")
        close()

        // ---- the switch back: the setting "Insulin: erster Bildschirm" = Tastenfeld (build 1613)
        entry = CalmActions.InsulinEntry.KEYPAD
        start(Story())
        open()
        assertWithMessage("1613's keypad").that(exists(FlowTags.CARBS_FIELD)).isTrue()
        assertWithMessage("no calm sheet").that(exists(WizardTags.B_SHEET)).isFalse()
        frame("switch_back_keypad", "the setting \"Insulin: erster Bildschirm\" = \"Tastenfeld (Build 1613)\": a tap opens build 1613's keypad, unchanged; holding Insulin opens the AAPS calculator again")
        tap(FlowTags.CANCEL)
        advance(500L)
        sent.clear()
        compose.onNodeWithTag(CalmTags.BTN_INSULIN).performTouchInput { longClick() }
        compose.waitForIdle()
        assertThat(sent).containsExactly("calculator")
        entry = CalmActions.InsulinEntry.CALM

        // ---- build 1615: the first tab and the start values
        startFrames()

        assertWithMessage("the IE number's digits measured").that(digits).isGreaterThan(0f)
        assertWithMessage("clip audit").that(bad).isEmpty()
        renderDir?.let { File(it, "index_W_${v.set}.txt").writeText(index.toString()) }
    }

    @Test
    fun `776 dp German dark font 1,0`() = runAll(Variant("776_de_dark_f100", Locale.GERMANY, CalmPalette.Dark, 1f))

    @Test
    fun `776 dp German dark font 1,3`() = runAll(Variant("776_de_dark_f130", Locale.GERMANY, CalmPalette.Dark, 1.3f))

    @Test
    @Config(qualifiers = "de-rDE-w384dp-h745dp-xhdpi")
    fun `745 dp German dark font 1,3`() = runAll(Variant("745_de_dark_f130", Locale.GERMANY, CalmPalette.Dark, 1.3f))

    @Test
    fun `776 dp German light font 1,0`() = runAll(Variant("776_de_light_f100", Locale.GERMANY, CalmPalette.Light, 1f))

    /** UX review F3: the night palette (21:00 to 07:00 with "dark at night") */
    @Test
    fun `776 dp German night font 1,0`() = runAll(Variant("776_de_night_f100", Locale.GERMANY, CalmPalette.Night, 1f))

    /** UX review F3: a wider phone (412 × 836 dp) */
    @Test
    @Config(qualifiers = "de-rDE-w412dp-h836dp-xhdpi")
    fun `412 dp German dark font 1,0`() = runAll(Variant("412_de_dark_f100", Locale.GERMANY, CalmPalette.Dark, 1f))

    @Test
    @Config(qualifiers = "de-rDE-w412dp-h836dp-xhdpi")
    fun `412 dp German dark font 1,3`() = runAll(Variant("412_de_dark_f130", Locale.GERMANY, CalmPalette.Dark, 1.3f))

    /** §23.30 item 11 on the wired sheet: the IE number's digits at the owner's font 1,3 are at least the 1,0 ones */
    @Test
    fun `the IE number is not smaller at font 1,3 than at 1,0`() {
        setUp(Variant("font", Locale.GERMANY, CalmPalette.Dark, 1f))
        start(Story())
        open()
        tap(WizardTags.WORD_PREFIX + "45_g")
        val at10 = heroNumberHeightDp()
        font = 1.3f
        compose.waitForIdle()
        val at13 = heroNumberHeightDp()
        assertWithMessage("digits at 1,3 ($at13 dp) ≥ at 1,0 ($at10 dp)").that(at13).isAtLeast(at10)
        assertWithMessage("digits at 1,3 stop at 1,15").that(at13).isAtMost(at10 * 1.15f + 1f)
        // and the sheet is still the calm sheet on the same value, nothing prepared
        assertThat(exists(WizardTags.B_SHEET)).isTrue()
        assertThat(backend.committed + backend.discarded).isEmpty()

        // UX review F1: the hand-off keeps the rule: S6's amount at 1,3 is not smaller than at 1,0
        font = 1f
        compose.waitForIdle()
        roleLockPassed()
        tap(WizardTags.EL_PRIMARY)
        advance(400L)
        val amount = amountText(backend.wizardAnswer())
        val s6at10 = numeralHeightDp(FlowTags.CONFIRM_AMOUNT, amount)
        font = 1.3f
        compose.waitForIdle()
        val s6at13 = numeralHeightDp(FlowTags.CONFIRM_AMOUNT, amount)
        assertWithMessage("S6 amount at 1,3 ($s6at13 dp) ≥ at 1,0 ($s6at10 dp)").that(s6at13).isAtLeast(s6at10)
        assertWithMessage("S6 amount at 1,3 stops at 1,15").that(s6at13).isAtMost(s6at10 * 1.15f + 1f)
        tap(FlowTags.CANCEL)
        advance(400L)
        close()

        // and 1613's fingerstick field (S1-F), the same rule
        font = 1f
        start(oldGlucose)
        open()
        tap(WizardTags.WORD_PREFIX + "45_g")
        tap(WizardTags.EL_PRIMARY)
        tap(FlowTags.KEY_PREFIX + "8")
        val fsAt10 = numeralHeightDp(FlowTags.FS_FIELD, "8")
        font = 1.3f
        compose.waitForIdle()
        val fsAt13 = numeralHeightDp(FlowTags.FS_FIELD, "8")
        assertWithMessage("S1-F digits at 1,3 ($fsAt13 dp) ≥ at 1,0 ($fsAt10 dp)").that(fsAt13).isAtLeast(fsAt10)
        assertThat(backend.committed).isEmpty()
    }

    /**
     * Dosing review R10-1: while AAPS checks the sheet shows its main page, and Anpassen (reachable through Mehr) changes
     * nothing; Mehr's calculator row is off with the words "wird geprüft" (R10-3). The confirm then shows the checked amount.
     */
    @Test
    fun `while AAPS checks Anpassen and Mehr's insulin row change nothing`() {
        setUp(Variant("checks", Locale.GERMANY, CalmPalette.Dark, 1f))
        start(low)
        open()
        tap(WizardTags.WORD_PREFIX + "15_g")
        val drawn = backend.wizardAnswer()
        tap(WizardTags.EL_MORE)
        tap(WizardTags.MEHR_ROW_PREFIX + "adjust")
        assertThat(exists(WizardTags.EL_PRIMARY)).isFalse()
        tap("calm_ins_adjust_done")
        tap(WizardTags.EL_MORE)
        backend.gate = kotlinx.coroutines.CompletableDeferred()
        tap(WizardTags.MEHR_ROW_PREFIX + "low_insulin")
        assertWithMessage("AAPS checks").that(exists(FlowTags.CONFIRM_LINES)).isFalse()
        assertWithMessage("the review brought the sheet to its main page").that(exists(WizardTags.MEHR_ROW_PREFIX + "adjust")).isFalse()
        // Mehr while it checks: the insulin row is off with its words, a tap does nothing
        tap(WizardTags.EL_MORE)
        assertThat(exists(WizardTags.MEHR_ROW_GATE)).isTrue()
        tap(WizardTags.MEHR_ROW_PREFIX + "low_insulin")
        // Anpassen while it checks: inert (Kuchen, 50 %, without trend stay as they were)
        tap(WizardTags.MEHR_ROW_PREFIX + "adjust")
        val before = backend.wizardState()!!
        tap("calm_ins_carb_type_CAKE")
        val switches = compose.onAllNodes(isToggleable() and hasAnyAncestor(hasTestTag(WizardTags.B_SHEET)), useUnmergedTree = true)
        val count = switches.fetchSemanticsNodes().size
        assertWithMessage("Anpassen's switches (trend, COB)").that(count).isAtLeast(2)
        for (i in 0 until count) {
            switches[i].assertIsNotEnabled()
            switches[i].performClick()
        }
        compose.waitForIdle()
        val after = backend.wizardState()!!
        assertWithMessage("Anpassen changed nothing while AAPS checks").that(H9Emulation.inputsOf(after)).isEqualTo(H9Emulation.inputsOf(before))
        assertThat(after.carbsType).isEqualTo(before.carbsType)
        tap("calm_ins_adjust_done")
        backend.gate!!.complete(Unit)
        advance(400L)
        assertWithMessage("the confirm").that(exists(FlowTags.CONFIRM_LINES)).isTrue()
        assertWithMessage("one prepare: the row's tap while it checked did nothing").that(backend.prepares).isEqualTo(1)
        assertWithMessage("the confirm names the checked amount").that(
            compose.onAllNodesWithTag(FlowTags.CONFIRM_AMOUNT).fetchSemanticsNodes().first().config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
        ).contains(amountText(drawn))
        tap(FlowTags.CANCEL)
        advance(400L)
        assertThat(backend.committed).isEmpty()
    }

    /** The long press with the calm sheet first: the same protection gate as the tap, then the Insulin tab */
    @Test
    fun `the hold opens the Insulin tab through the protection gate, the tap Kohlenhydrate`() {
        setUp(Variant("hold", Locale.GERMANY, CalmPalette.Dark, 1f))
        start(Story())
        openByHold()
        assertThat(sent).containsExactly("gate")
        assertThat(exists(WizardTags.B_SHEET)).isTrue()
        assertThat(text(WizardTags.TAB_LABEL_INSULIN)).isNotEmpty()
        // the Insulin tab: an insulin number 0,00 IE, the start words are today's quick amounts
        assertThat(exists(WizardTags.HERO_NUMBER)).isTrue()
        close()
        sent.clear()
        open()
        assertThat(sent).containsExactly("gate")
        assertThat(exists(WizardTags.GRAMS) || exists(WizardTags.NUMBER_LINE)).isTrue()
        // nothing was prepared by opening or choosing
        assertThat(backend.committed + backend.discarded).isEmpty()
        assertThat(exists(FlowTags.CONFIRM_LINES)).isFalse()
        // the flow's screen is the calculator screen under the sheet
        assertThat(FlowScreen.Entry::class.java).isNotNull()
    }

    private companion object {

        const val RIPPLE_MS = 500L
        const val MIN = 60_000L
        const val H = 60 * MIN
    }
}
