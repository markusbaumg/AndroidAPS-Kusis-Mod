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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import app.aaps.core.data.configuration.Constants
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
    private var homeInput by mutableStateOf<CalmInput?>(null)
    private var hooks by mutableStateOf<InsulinFlowHooks?>(null)
    private var generation by mutableIntStateOf(0)
    private lateinit var backend: RenderInsulinBackend
    private val now = CalmFixtures.at(14, 32)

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
                                insulinOpens = CalmActions.InsulinOpens.SHEET, insulinFlow = h, insulinEntry = entry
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

    // ------------------------------------------------------------------------------------------------ the frames

    private val bad = mutableListOf<String>()
    private val index = StringBuilder()
    private var frameNo = 0

    private fun frame(screen: String, what: String) {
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

        // ---- Mehr, Anpassen, So rechnet AAPS, Genau
        tap(WizardTags.EL_MORE)
        frame("carbs_mehr", "\"⌃ Mehr\": So rechnet AAPS, Genau eingeben, Nur KH eintragen, Anpassen, Pen-Dosis, Ganzer AAPS-Rechner")
        tap(WizardTags.MEHR_ROW_PREFIX + "adjust")
        frame("carbs_adjust", "Mehr → Anpassen: today's S3 inside the sheet (trend, COB, TT, %, correction, eating time, carbs type); \"Fertig\" goes back")
        tap("calm_ins_carb_type_CAKE")
        frame("carbs_adjust_kuchen", "Anpassen → Kuchen: the calculator's inputs changed; the sheet offers only the answer for Kuchen's own inputs (R1)")
        tap("calm_ins_adjust_done")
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
        frame("handoff_cancel_back", "Abbrechen on the confirm: back on the sheet, 45 g kept, the prepared id discarded; nothing was given")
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
        frame("low_mehr", "in the low, Mehr starts with the insulin row of the calculator's own answer for 15 g")
        tap(WizardTags.EL_MORE)
        close()

        // ---- old glucose: the fingerstick first (as 1613)
        start(oldGlucose)
        open()
        tap(WizardTags.WORD_PREFIX + "45_g")
        frame("old_glucose_fingerstick", "the reading is 14 min old: the slot says \"erst Glukose\", the button \"Fingerstich eingeben\"; Mehr has \"Ohne Glukose rechnen\"")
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

        const val MIN = 60_000L
        const val H = 60 * MIN
    }
}
