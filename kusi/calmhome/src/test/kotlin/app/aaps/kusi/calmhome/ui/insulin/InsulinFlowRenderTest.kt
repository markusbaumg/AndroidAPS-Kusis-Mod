package app.aaps.kusi.calmhome.ui.insulin

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.model.CurveMark
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.DeviceLife
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.model.insulin.HoldGesture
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
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.sin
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The insulin flow's renders for its design record (docs/kusi/insulin-flow/renders): every screen and state of the flow,
 * drawn by the real Calm home code inside the real Calm home, against a synthetic AAPS ([RenderInsulinBackend], profile
 * "Generic ABC"), at the Galaxy S24's content heights. Four sets:
 *
 * - `776_en_dark_f100`: 776 dp (gesture navigation), English, dark, font 1,0
 * - `745_de_dark_f130`: 745 dp (three buttons), German, dark, font 1,3 (the tightest case)
 * - `776_de_dark_f130`: 776 dp, German, dark, font 1,3 (the owner's own setting)
 * - `776_en_light_f100`: light
 * - `776_en_night_f100`: the night palette, at 03:12
 *
 * Every frame is also a clip audit ([ClipAudit]): no text cut, wider than its box, or broken inside a word or between a
 * number and its unit. On S1 the five cells and the main button must be fully on screen without scrolling (viewport). With `-Pkusi.calmhome.renderDir=<dir>` each frame is written as
 * `<dir>/insulin_flow_renders/<set>_<nn>_<screen>.png` plus one `index_<set>.txt` line per frame. Synthetic data only,
 * no device, no emulator; nothing here doses.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class InsulinFlowRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it, "insulin_flow_renders").apply { mkdirs() } }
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

    /** One moment of the synthetic story: what Calm home shows and what the calculator starts from */
    private data class Story(
        val bg: Double = 7.4,
        val trend: TrendArrow = TrendArrow.FORTY_FIVE_UP,
        val delta: Double = 0.2,
        val bgAgeMin: Long = 1,
        val bolusIob: Double = 0.90,
        val basalIob: Double = 0.35,
        val cob: Double = 30.0,
        val lastBolusAgeMin: Long = 42,
        val loopAgeMin: Long = 1,
        val aps: Boolean = true,
        val mode: RM.Mode = RM.Mode.CLOSED_LOOP,
        val pumpNotReached: Boolean = false,
        val advisor: Boolean = false
    )

    private fun input(s: Story, now: Long) = CalmInput(
        now = now,
        aps = s.aps,
        mmol = true,
        bgMgdl = mmol(s.bg),
        bgTimestamp = now - s.bgAgeMin * MIN,
        trend = s.trend,
        deltaMgdl = mmol(s.delta),
        mode = s.mode,
        modeEndsAt = if (s.mode == RM.Mode.SUSPENDED_BY_USER) now + 90 * MIN else null,
        lastLoopRun = now - s.loopAgeMin * MIN,
        iob = s.bolusIob + s.basalIob,
        cob = s.cob,
        profileBasal = 0.85,
        lastBolus = LastBolus(1.0, now - s.lastBolusAgeMin * MIN),
        patchPump = true,
        pod = DeviceLife.of(now - 44 * H, now, 48, 72),
        sensor = DeviceLife.of(now - 6 * 24 * H, now, 216, 240, ownLifeHours = 360),
        target = "5.5",
        hasPrediction = true,
        ttPresets = CalmFixtures.presets(Locale.ENGLISH),
        profileTargetMgdl = mmol(5.5),
        notes = if (s.pumpNotReached) listOf(Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "Pump unreachable", now - 4 * MIN)) else emptyList()
    )

    /** 3 h of readings ending at the story's glucose, a bolus 42 min ago (behind the sheet: only its top row shows) */
    private fun curve(s: Story, now: Long): CurveData {
        val end = now - s.bgAgeMin * MIN
        val readings = (0 until 36).map { k ->
            val x = k / 35.0
            CurvePoint(end - k * 5 * MIN, mmol(s.bg + 0.9 * sin(x * 9.0) - 0.6 * sin(x * 3.1) - s.delta * 2 * x))
        }.reversed()
        return CurveData(now = now, readings = readings, boluses = listOf(CurveMark(now - s.lastBolusAgeMin * MIN, 1.0)))
    }

    // ------------------------------------------------------------------------------------------------ the sets

    private enum class Theme { DARK, LIGHT, NIGHT }

    private data class Variant(val set: String, val locale: Locale, val theme: Theme, val font: Float) {

        val colors: CalmColors
            get() = when (theme) {
                Theme.DARK  -> CalmPalette.Dark
                Theme.LIGHT -> CalmPalette.Light
                Theme.NIGHT -> CalmPalette.pick(appDark = false, darkAtNight = true, hourOfDay = 3)
            }

        /** the story's clock: 14:32, the night palette at 03:12 */
        val now: Long get() = if (theme == Theme.NIGHT) CalmFixtures.at(3, 12) else CalmFixtures.at(14, 32)
    }

    private var story by mutableStateOf(Story())
    private var variant by mutableStateOf(Variant("", Locale.ENGLISH, Theme.DARK, 1f))
    private var homeInput by mutableStateOf<CalmInput?>(null)
    private var hooks by mutableStateOf<InsulinFlowHooks?>(null)
    private var generation by mutableIntStateOf(0)
    private lateinit var backend: RenderInsulinBackend

    private fun format(locale: Locale) = CalmFormat(locale) { t -> SimpleDateFormat("HH:mm", locale).apply { timeZone = CalmFixtures.ZONE }.format(Date(t)) }

    private fun setUp() {
        compose.setContent {
            val input = homeInput ?: return@setContent
            val h = hooks ?: return@setContent
            val d = LocalDensity.current
            AppTextTheme {
                CompositionLocalProvider(LocalDensity provides Density(d.density, variant.font)) {
                    key(generation) {
                        CalmHome(
                            state = CalmStateMapper.map(input),
                            curve = curve(story, variant.now),
                            colors = variant.colors,
                            format = format(variant.locale),
                            callbacks = CalmFixtures.allCallbacks(sent).copy(insulinOpens = CalmActions.InsulinOpens.SHEET, insulinFlow = h)
                        )
                    }
                }
            }
        }
    }

    /** A fresh Calm home for [s]: a new synthetic AAPS, nothing open, nothing prepared */
    private fun start(s: Story) {
        val now = variant.now
        story = s
        backend = RenderInsulinBackend(
            context = compose.activity, clock = now, bgMmol = s.bg, bolusIob = s.bolusIob, basalIob = s.basalIob, cob = s.cob,
            lastBgAt = now - s.bgAgeMin * MIN, newestBolus = 7L to now - s.lastBolusAgeMin * MIN, advisor = s.advisor, client = !s.aps
        )
        homeInput = input(s, now)
        hooks = InsulinFlowHooks(backend = backend, scope = scope, gate = { it() }, penGate = { it() }, ttAllowed = true, monoMs = { compose.mainClock.currentTime })
        generation++
        compose.waitForIdle()
    }

    /** Changes the home while the flow is open (a live lock) */
    private fun home(f: (CalmInput) -> CalmInput) {
        homeInput = f(homeInput!!)
        compose.waitForIdle()
    }

    private fun advance(ms: Long) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    /** A tap on [tag], scrolled into view first when it sits in the sheet's scrolling middle (DE 1,3 at 745 dp) */
    private fun tap(tag: String) {
        val node = compose.onNodeWithTag(tag)
        runCatching { node.performScrollTo() }
        compose.waitForIdle()
        node.performClick()
        compose.waitForIdle()
    }

    /**
     * Back to the top of the sheet's middle (after typing at the bottom), as the user sees it right after the keys; then
     * [tag] scrolled into view when it is below the fold (DE 1,3 at 745 dp)
     */
    private fun scrollTop(tag: String? = null) {
        val scrollers = compose.onAllNodes(hasScrollAction() and hasAnyAncestor(hasTestTag(FlowTags.SHEET)), useUnmergedTree = true)
        scrollers.fetchSemanticsNodes().indices.forEach { i ->
            runCatching { scrollers[i].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100_000f) } }
        }
        compose.waitForIdle()
        if (tag != null && exists(tag)) runCatching { compose.onNodeWithTag(tag).performScrollTo() }
        compose.waitForIdle()
    }

    private fun keys(s: String) = s.forEach { ch -> tap(FlowTags.KEY_PREFIX + if (ch == ',') "sep" else ch.toString()) }

    private fun openFlow() {
        tap(CalmTags.BTN_INSULIN)
        advance(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 100L)
        compose.onNodeWithTag(FlowTags.SHEET).assertExists()
    }

    /** The confirm after its lockout and 6 s of its 2-minute expiry: "Hold to give …", "1:54" */
    private fun confirmReady() {
        compose.onNodeWithTag(FlowTags.CONFIRM_LINES).assertExists()
        advance(6_000L)
    }

    private fun exists(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** [tag] is drawn whole inside the window: not scrolled away under the fold, not cut by the sheet's middle */
    private fun fullyVisible(tag: String): Boolean {
        val n = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return false
        val shown = n.boundsInWindow
        return n.size.height > 0 && shown.height >= n.size.height - 1f && shown.width >= n.size.width - 1f
    }

    /** [tag] is fully on screen and not under the "more below" chevron (its gradient fades what is under it) */
    private fun clearOfChevron(tag: String): Boolean {
        if (!fullyVisible(tag)) return false
        val chevron = compose.onAllNodesWithTag(FlowTags.MORE_BELOW, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return true
        val n = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().first()
        return n.boundsInWindow.bottom <= chevron.boundsInWindow.top + 1f
    }

    // ------------------------------------------------------------------------------------------------ the frames

    private val bad = mutableListOf<String>()
    private val index = StringBuilder()
    private var frameNo = 0

    private fun frame(screen: String, what: String) {
        compose.waitForIdle()
        val file = "${variant.set}_%02d_$screen".format(++frameNo)
        ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).forEach { bad += "$file: $it" }
        renderDir?.let { dir ->
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            FileOutputStream(File(dir, "$file.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            index.append("$file.png\t$what\n")
        }
    }

    private val correction = Story(bg = 11.8, delta = 0.3, cob = 0.0, lastBolusAgeMin = 180)
    private val limit = Story(bg = 9.6, delta = 0.2, bolusIob = 0.20, basalIob = 0.0, cob = 0.0, lastBolusAgeMin = 180)
    private val advisor = Story(bg = 11.2, delta = 0.3, bolusIob = 0.40, basalIob = 0.0, cob = 0.0, lastBolusAgeMin = 180, advisor = true)
    private val low = Story(bg = 3.6, trend = TrendArrow.FORTY_FIVE_DOWN, delta = -0.2, bolusIob = 0.30, basalIob = 0.0, cob = 0.0, lastBolusAgeMin = 180)

    private fun runAll(v: Variant) {
        variant = v
        setUp()
        start(Story())

        // ---- S1: the calculator is the entry
        openFlow()
        frame("s1_entry_0g", "S1 on open at 7,4 ↗ with 1,25 active: the zero answer in calculator words, one row of five cells (0,5 · 1,0 · Own amount · Pen dose · Carbs only); the main button off: \"No insulin needed now\"")
        // the viewport: every way to give or record is on screen on open, no scrolling
        listOf(FlowTags.QUICK_PREFIX + 0.5, FlowTags.QUICK_PREFIX + 1.0, FlowTags.OWN, FlowTags.PEN, FlowTags.CARBS_ONLY, FlowTags.PRIMARY).forEach {
            if (!fullyVisible(it)) bad += "${v.set} s1_entry_0g: $it is not fully on screen"
        }
        keys("45")
        scrollTop()
        frame("s1_meal_45g", "S1 with 45 g: AAPS suggests 4,00 live, the counted line with the source, \"Review 4,00\"; the quick amounts off with the reason (carbs typed)")
        tap(FlowTags.COUNTED)
        scrollTop(FlowTags.ADJUST)
        frame("s2_why_45g", "S2 Why, in place of the keypad: only BolusWizard's own parts, the 24-h ISF named, Adjust and Full AAPS calculator")
        tap(FlowTags.ADJUST)
        scrollTop()
        frame("s3_adjust", "S3 Adjust: the rare inputs with the stock defaults, ± only here, labelled switches")

        start(correction)
        openFlow()
        frame("s1_correction_11_8", "S1 at 11,8 with 0 g: \"Without carbs · 1,25 correction\", \"Review correction 1,25\"")

        // ---- quick amount → one confirm → hold → Sent
        start(Story())
        openFlow()
        tap(FlowTags.QUICK_PREFIX + 1.0)
        frame("s6_lockout", "S6 right after it opened: the 0,8 s lockout, the hold button waits (\"Ready in a moment\"): a tap meant for the screen before gives nothing")
        confirmReady()
        frame("s6_quick_1_0_confirm", "Quick 1,0 → S6 \"Give this from the pod?\": the master's offer big, its lines verbatim, the expiry, \"Hold to give\" after the 0,8 s lockout (3 taps from home, never one); the calculator answers 0 U here (S1), so a neutral line says \"The calculator says no insulin now.\" (build panel §15)")

        start(Story())
        openFlow()
        keys("45")
        tap(FlowTags.PRIMARY)
        confirmReady()
        frame("s6_confirm_meal_45g", "S6 for the 45 g meal: big number = the BOLUS line = the parked dose, purpose, AAPS's lines, facts, expiry")
        // the clock stands still while the finger is down, so the frame shows the fill half way
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag(FlowTags.HOLD).performTouchInput { down(center) }
        repeat(11) {
            Snapshot.sendApplyNotifications()
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(50L)
        }
        compose.waitForIdle()
        frame("s6_holding", "S6 while holding: the fill sweeps with a bottom bar, \"Keep holding … let go = nothing is given\"")
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        frame("s6_released_early", "S6 after letting go early: \"Let go too early · nothing was given. Hold until the button is filled.\"; the hold works again only as a fresh press")
        compose.onNodeWithTag(FlowTags.HOLD).performTouchInput { down(center) }
        compose.waitForIdle()
        advance(HoldGesture.HOLD_MS + 150L)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertWithMessage("the meal was committed once").that(backend.committed).hasSize(1)
        frame("s8_sent", "S8 Sent: what AAPS gives, the time, the carbs recorded; no facts strip (it does not have this delivery yet); closes by itself in 3 s, then Calm home's own delivery row with Stop")

        // ---- a limit cut
        start(limit)
        openFlow()
        keys("48")
        tap(FlowTags.PRIMARY)
        confirmReady()
        frame("s6_confirm_limit_cut", "S6 with a max-bolus cut (48 g at 9,6): 6,00 big, the limit card \"AAPS cut 6,25 to 6,00: your max bolus\" (it says what the LIMITED and NEAR MAX chips would), the WARNING line verbatim")

        // ---- the bolus advisor, folded in
        start(advisor)
        openFlow()
        keys("30")
        tap(FlowTags.PRIMARY)
        confirmReady()
        frame("s6_advisor", "S6 with AAPS's bolus advisor (glucose above 10, carbs, eat now): \"Eat now\" / \"Give now, eat later\", nothing preselected, \"Pick one first\"")

        // ---- a low warns, it never locks (owner, 30 Nov 2026): the sheet and the pump confirm carry the red line
        start(low)
        openFlow()
        if (!exists(FlowTags.LOW_WARNING)) bad += "${v.set} s1_low: no low warning"
        // build panel §15: in a low the quick row comes before the keypad, every cell on screen without scrolling
        listOf(FlowTags.QUICK_PREFIX + 0.5, FlowTags.QUICK_PREFIX + 1.0, FlowTags.OWN, FlowTags.PEN, FlowTags.CARBS_ONLY).forEach {
            if (!clearOfChevron(it)) bad += "${v.set} s1_low_warning: $it is not on screen without scrolling"
        }
        frame("s1_low_warning", "S1 at 3,6 ↘: the red line \"Glucose is low: 3,6 and falling slowly. Treat the low first. The calculator counts it, fixed amounts do not.\"; nothing locked, the quick amounts still offered (only falling fast turns them off), the quick row before the keypad so it is on screen without scrolling (build panel §15)")
        tap(FlowTags.QUICK_PREFIX + 0.5)
        confirmReady()
        if (!exists(FlowTags.LOW_WARNING)) bad += "${v.set} s6_low: no low warning"
        if (!exists(FlowTags.QUICK_CALC_ZERO)) bad += "${v.set} s6_low: no neutral calculator line"
        frame("s6_low_quick_confirm", "S6 for quick 0,5 in a low: the red line on the confirm (\"This amount does not count it\"), the neutral line \"The calculator says no insulin now.\" (build panel §15); it still takes the confirm and the 1-s hold, never one tap")

        start(Story())
        openFlow()
        keys("45")
        val before = backend.wizardAnswer()
        // M1: the new reading reaches Calm home and the open calculator, as in the app (stock followNewReading)
        home { it.copy(bgMgdl = mmol(3.8), trend = TrendArrow.FORTY_FIVE_DOWN, deltaMgdl = mmol(-0.3)) }
        backend.newReading(3.8)
        compose.waitForIdle()
        if (exists(FlowTags.LOCK_VIEW)) bad += "${v.set} s1_low_while_open: a low opened the lock view"
        if (backend.wizardAnswer() >= before) bad += "${v.set} s1_low_while_open: the calculator did not count the new low ($before -> ${backend.wizardAnswer()})"
        scrollTop()
        frame("s1_low_while_open_45g", "A low that comes while the sheet is open: the sheet stays, the 45 g stay, the red line appears at the top; the calculator follows the new reading 3,8 (\"−0,68 glucose\", 2,55 instead of 4,00), as the stock calculator does unless the glucose was edited; the quick row keeps its place under the keypad (fixed when the sheet opened, dosing review R9-3: no key moves on a new reading)")

        // ---- a pump-only lock: the pen record stays
        start(Story())
        openFlow()
        home { it.copy(pumpSuspended = true) }
        compose.onNodeWithTag(FlowTags.LOCK_VIEW).assertExists()
        frame("s9_locked_pod_suspended", "S9 pod suspended while open: the lock in words and \"Record pen dose ›\" (a pump-only lock; after the protection)")

        // ---- old glucose: fingerstick first
        start(Story(bgAgeMin = 17))
        openFlow()
        frame("s1f_old_glucose_fingerstick", "S1-F at 17 min old: \"No fresh glucose: fingerstick first\", the old value struck, 1 · Fingerstick (empty), 2 · Carbs, the quiet \"No meter?\" row, \"Fingerstick first\"")
        keys("25")
        scrollTop()
        frame("s1f_fingerstick_far", "S1-F with 25 typed: \"Is the comma right?\" until \"Yes, 25 is right\"; Review stays off (stricter only)")
        start(Story(bgAgeMin = 17))
        openFlow()
        keys("3,4")
        scrollTop()
        frame("s1f_fingerstick_low", "S1-F with 3,4 typed: the red line \"Fingerstick is low: 3,4.\" (a warning, no lock), \"Use 3,4\" hands it to the calculator; the field keeps its \",\" until then")
        tap(FlowTags.FS_USE)
        keys("40")
        tap(FlowTags.PRIMARY)
        confirmReady()
        frame("s6_low_fingerstick_confirm", "S6 for 40 g with the fingerstick 3,4: the red line \"The calculator counted it\", the amber source card \"Calculated with your fingerstick 3,4\"")

        // ---- own amount
        start(Story())
        openFlow()
        tap(FlowTags.OWN)
        keys("1")
        scrollTop()
        frame("s4_own_amount_1", "S4 Own amount: an empty field (1 typed), up to the max bolus, no calculator, the eating-soon target only when switched on")

        // ---- pen dose: record only
        start(Story())
        openFlow()
        tap(FlowTags.PEN)
        keys("4")
        scrollTop()
        frame("s5_pen_dose_4", "S5 Pen dose: record only by construction (dashed edge, hatched band, crossed drop, outlined button), How much / Which insulin / When")
        tap(FlowTags.PRIMARY)
        confirmReady()
        frame("s7_pen_confirm_4", "S7 \"Record this pen dose?\": AAPS's record lines (recorded only, Fiasp), no countdown, \"Hold to record 4,00\"")

        start(Story())
        openFlow()
        tap(FlowTags.PEN)
        keys("8")
        scrollTop()
        if (!clearOfChevron(FlowTags.PEN_DELETE)) bad += "${v.set} s5_pen_above_max_8: the card's ⌫ is not on screen"
        frame("s5_pen_above_max_8", "S5 with 8 above the max bolus 6,00: the amber line \"More than your max bolus … AAPS counts all of it as active insulin\" (owner decision Q3), with the keypad's ⌫ in the card (\"Delete the last digit\", build panel §15: the keypad is under the fold here)")
        tap(FlowTags.PRIMARY)
        confirmReady()
        frame("s7_pen_above_max_8", "S7 above the max bolus: the amber card and \"Above your max bolus: hold a second time\"")
        runCatching { compose.onNodeWithTag(FlowTags.CONFIRM_LAST_LINE).performScrollTo() }
        compose.onNodeWithTag(FlowTags.HOLD).performTouchInput { down(center) }
        compose.waitForIdle()
        advance(HoldGesture.HOLD_MS + 150L)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        advance(HoldGesture.LOCKOUT_MS + 100L)
        assertWithMessage("one hold records nothing above the max bolus").that(backend.committed).isEmpty()
        scrollTop()
        frame("s7_pen_second_hold", "S7 after the first hold: nothing recorded yet, \"Hold again to record 8,00\" after a new lockout")
        start(Story())
        openFlow()
        tap(FlowTags.PEN)
        keys("18")
        scrollTop()
        frame("s5_pen_above_hard_18", "S5 with 18 above the AAPS hard limit 17: refused in words, Review off")

        // ---- carbs without insulin (Carbs only hands over to the stock carbs dialog, which is unchanged and not drawn here)
        start(Story())
        openFlow()
        keys("4")
        scrollTop()
        frame("s1_carbs_4g_no_insulin", "S1 with 4 g: active insulin already covers it, \"Review 4 g, no insulin\" (the wizard path records carbs only); the Carbs only cell opens the stock carbs dialog")
        tap(FlowTags.PRIMARY)
        confirmReady()
        frame("s6_carbs_only_confirm", "The carbs-only confirm: neutral frame (no blue edge, no drop), fork icon, \"Hold to record 4 g\"")

        // ---- dialogs-only states and the quick amounts' words
        start(Story(loopAgeMin = 23))
        openFlow()
        frame("s1_dialogs_loop_late", "S1 with the loop late (23 min): the amber reason line, quick amounts off with the reason; the calculator stays usable")
        start(Story(pumpNotReached = true))
        openFlow()
        frame("s1_dialogs_pump_not_reached", "S1 with the pod not reached: amber reason line, quick amounts off")
        start(Story(aps = false))
        openFlow()
        frame("s1_dialogs_client", "S1 on a client phone: \"The main phone checks every dose\" (neutral), quick amounts off")
        start(Story(mode = RM.Mode.SUSPENDED_BY_USER))
        openFlow()
        frame("s1_dialogs_paused", "S1 with the loop paused by the user: neutral reason line, quick amounts off")
        start(Story(bg = 6.8, trend = TrendArrow.DOUBLE_DOWN, delta = -0.7))
        openFlow()
        if (!clearOfChevron(FlowTags.QUICK_OFF)) bad += "${v.set} s1_quick_off_falling_fast: the reason is not on screen, clear of the chevron"
        frame("s1_quick_off_falling_fast", "S1 while glucose falls fast: the quick amounts off with the reason in their place (the watch's FALLING FAST line; build panel §15: never a line under the chevron)")

        // ---- build panel M2 and re-check N1: the low line says only what is true (added at the end: frames 1-35 keep their numbers)
        start(Story())
        openFlow()
        keys("45")
        tap(FlowTags.PRIMARY)
        confirmReady()
        home { it.copy(bgMgdl = mmol(3.8), trend = TrendArrow.FORTY_FIVE_DOWN, deltaMgdl = mmol(-0.3)) }
        backend.newReading(3.8)
        advance(HoldGesture.LOCKOUT_MS + 100L)
        if (!exists(FlowTags.LOW_WARNING)) bad += "${v.set} s6_low_after_prepare: no low warning"
        if (backend.discarded.isNotEmpty()) bad += "${v.set} s6_low_after_prepare: a low discarded the prepared dose"
        frame("s6_low_after_prepare", "S6 for 45 g, the low (3,8) came after the prepare: the parked 4,00 used 7,4, so the red line says \"Calculated with 7,4 from before this low: cancel and review again to count it\" (M2); no lock, the hold still works")
        start(Story(bg = 3.6, trend = TrendArrow.FORTY_FIVE_DOWN, delta = -0.2, bgAgeMin = 17, bolusIob = 0.30, basalIob = 0.0, cob = 0.0, lastBolusAgeMin = 180))
        openFlow()
        tap(FlowTags.NO_METER)
        keys("20")
        scrollTop()
        if (!exists(FlowTags.LOW_WARNING)) bad += "${v.set} s1_low_no_glucose: no low warning"
        frame("s1_low_no_glucose", "S1 with the last reading low and 17 min old, \"No meter? Calculate without glucose\" chosen, 20 g: the red line says the calculator runs without glucose, so no amount here counts the low (N1)")
        tap(FlowTags.PRIMARY)
        confirmReady()
        frame("s6_low_no_glucose_confirm", "S6 for 20 g without glucose in that low: \"This amount does not count it\" above the amber \"Calculated without glucose\" (N1; it said \"counted\" before)")

        renderDir?.let { File(it, "index_${v.set}.txt").writeText(index.toString()) }
        assertWithMessage("clip audit, ${v.set}").that(bad).isEmpty()
    }

    @Test
    fun `776 dp English dark font 1,0`() = runAll(Variant("776_en_dark_f100", Locale.ENGLISH, Theme.DARK, 1f))

    @Test
    @Config(qualifiers = "de-rDE-w384dp-h745dp-xhdpi")
    fun `745 dp German dark font 1,3`() = runAll(Variant("745_de_dark_f130", Locale.GERMANY, Theme.DARK, 1.3f))

    @Test
    @Config(qualifiers = "de-rDE-w384dp-h776dp-xhdpi")
    fun `776 dp German dark font 1,3`() = runAll(Variant("776_de_dark_f130", Locale.GERMANY, Theme.DARK, 1.3f))

    @Test
    fun `776 dp English light font 1,0`() = runAll(Variant("776_en_light_f100", Locale.ENGLISH, Theme.LIGHT, 1f))

    @Test
    fun `776 dp English night font 1,0`() = runAll(Variant("776_en_night_f100", Locale.ENGLISH, Theme.NIGHT, 1f))

    private companion object {

        const val MIN = 60_000L
        const val H = 60 * MIN
    }
}
