package app.aaps.kusi.calmhome.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.aaps.core.data.configuration.Constants
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import com.google.common.truth.Truth.assertWithMessage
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
import kotlin.math.abs

/**
 * Pill columns (owner, 2 Dec 2026, on Calm home: "or maybe left full left aligned and right full right aligned", "the
 * more, target and tt are not in a row"): each column of the thumb zone lines up on its outer edge. Left: the IOB pill,
 * Insulin and Full AAPS share the left edge; right: the target pill (a running TT, a modified profile or the quiet
 * label), Target and More share the right edge. Within 1 px, in every design (Family, Halo, Glass, Orbit: the bottom
 * row puts Full AAPS and More on the gutters in all four), state, font, palette, language and width; mirrored in RTL.
 *
 * Also: each column stays its pill's whole touch target and keeps its place in the tree (TalkBack's order); a pill sits
 * inside its column, [FactsZone.GAP_ABOVE] under its top; a lit pill does not move; the open column card spans its
 * column and ends on its pill's bottom, its own pill (with the fold chevron on the inner edge) spans the column too and
 * keeps the words on the column's outer edge, where the resting pill shows them (no jump when the card opens or folds);
 * a floating card's caret points at its pill.
 *
 * With `-Pkusi.calmhome.renderDir=<dir>` the named frames are written to `<dir>/pill-columns/<design>/<name>.png`, each
 * with `<name>.json` (the measured edges, px), for the before/after compare sheets (docs/kusi/calm-home/renders/pill-columns/).
 * Synthetic data only (the ship fixtures). Display only: nothing here doses or sets a target.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class PillColumnsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it, "pill-columns") }

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private data class Shown(
        val input: CalmInput, val curve: CurveData, val locale: Locale, val font: Float, val design: HeroDevice,
        val colors: CalmColors, val rtl: Boolean, val phone: Boolean
    )

    private var shown by mutableStateOf<Shown?>(null)
    private var generation by mutableIntStateOf(0)
    private var started = false

    private fun show(s: Shown) {
        shown = s
        generation++
        if (!started) {
            started = true
            compose.setContent {
                val now = shown!!
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, now.font),
                    LocalLayoutDirection provides if (now.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    key(generation) {
                        if (now.phone) AppTextTheme { Home(now) } else Home(now)
                    }
                }
            }
        }
        settle()
    }

    @androidx.compose.runtime.Composable
    private fun Home(now: Shown) {
        CalmHome(
            state = CalmStateMapper.map(now.input),
            curve = now.curve,
            colors = now.colors,
            format = CalmFormat(now.locale) { t -> SimpleDateFormat("HH:mm", now.locale).apply { timeZone = CalmFixtures.ZONE }.format(Date(t)) },
            callbacks = CalmFixtures.allCallbacks(mutableListOf()),
            device = now.design
        )
    }

    private fun settle(ms: Long = InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 200L) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode? =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { it.layoutInfo.isPlaced }

    /** The drawn pill under [n]: the node with its fit step (the column's own semantics are cleared, the unmerged tree keeps it) */
    private fun pillUnder(n: SemanticsNode): SemanticsNode? =
        if (n.config.getOrNull(FactsPillFitKey) != null) n else n.children.firstNotNullOfOrNull { pillUnder(it) }

    /** The pill's words under [n] (its text node) */
    private fun textUnder(n: SemanticsNode): SemanticsNode? =
        if (n.config.getOrNull(SemanticsProperties.Text) != null) n else n.children.firstNotNullOfOrNull { textUnder(it) }

    /** The places of the nodes tagged [tags] in the semantics tree's order (the order TalkBack gets them in), -1 = none */
    private fun treeOrder(vararg tags: String): List<Int> {
        val all = mutableListOf<SemanticsNode>()
        fun walk(n: SemanticsNode) {
            all += n
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return tags.map { t -> all.indexOfFirst { it.config.getOrNull(SemanticsProperties.TestTag) == t && it.layoutInfo.isPlaced } }
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        settle(400L)
    }

    // ---------------------------------------------------------------- the states

    private fun screen(name: String, l: Locale) = ShipFixtures.screens(l).first { it.name == name }

    /** The states of the right column (and a wider left pill): what the owner sees above Target */
    private enum class State { IOB_ONLY, QUIET, TT, TT_RANGE, PROFILE, CARBS, LOW_TT }

    /** The states whose right pill has chrome and a card (the others show the quiet label or nothing) */
    private val CHROME_RIGHT = setOf(State.TT, State.TT_RANGE, State.PROFILE, State.LOW_TT)

    private fun input(state: State, l: Locale): Pair<CalmInput, CurveData> {
        val calm = screen("01_in_range", l)
        val tt = screen("07b_target_running", l)
        return when (state) {
            // no target pill: AAPS has no target to show (and Orbit's calm screen, whose TARGET disc shows it)
            State.IOB_ONLY -> calm.input.copy(target = "") to calm.curve
            // the quiet label "Target 5,5", no chrome: its tap is Target's
            State.QUIET    -> calm.input to calm.curve
            State.TT       -> tt.input to tt.curve
            // the widest TT pill: a range
            State.TT_RANGE -> tt.input.copy(tt = tt.input.tt?.copy(lowMgdl = 7.8 * Constants.MMOLL_TO_MGDL, highMgdl = 8.3 * Constants.MMOLL_TO_MGDL)) to tt.curve
            State.PROFILE  -> screen("01p_profile_130", l).let { it.input to it.curve }
            // the widest IOB pill: "1,25 U · ◇ 43 g"
            State.CARBS    -> screen("01g_carbs_trace", l).let { it.input to it.curve }
            // a LOW row between the middle and the pills, a TT running: the TT card floats above the row with its caret
            State.LOW_TT   -> screen("03b_low_carbs_required", l).let { low -> low.input.copy(tt = tt.input.tt, target = tt.input.target, targetActive = tt.input.targetActive) to low.curve }
        }
    }

    private val designName = mapOf(HeroDevice.D_LIT to "family", HeroDevice.A_HALO to "halo", HeroDevice.B_CARD to "glass", HeroDevice.C_ORBIT to "orbit")

    // ---------------------------------------------------------------- the check

    private data class Edges(
        val iobPill: Rect, val iobZone: Rect, val insulin: Rect, val full: Rect,
        val targetPill: Rect?, val targetZone: Rect?, val target: Rect, val more: Rect
    )

    private class Report {

        val bad = mutableListOf<String>()
        var frames = 0
        var rightPills = 0
        var cards = 0
        var carets = 0

        /**
         * column cards whose own pill was checked for its words on the outer edge, of them with another fit step than the
         * resting pill (the end column), and start-column cards skipped as their fit differs
         */
        var words = 0
        var wordsOtherFit = 0
        var wordsSkipped = 0
    }

    /** [state] in [design]: the shared edges, the columns, a card when [card], a render when [render] names it */
    private fun frame(
        design: HeroDevice, state: State, r: Report, l: Locale = Locale.ENGLISH, font: Float = 1f, colors: CalmColors = CalmPalette.Dark,
        rtl: Boolean = false, phone: Boolean = false, card: Boolean = false, render: String? = null, openIob: String? = null, openTarget: String? = null
    ) {
        val (input, curve) = input(state, l)
        show(Shown(input, curve, l, font, design, colors, rtl, phone))
        val where = "${designName[design]} $state ${l.language} f$font${if (colors.dark) "" else " light"}${if (rtl) " RTL" else ""}${if (phone) " app-text" else ""}"
        val e = edges(where, r) ?: return
        r.frames++
        if (e.targetPill != null) r.rightPills++
        check(where, e, rtl, r)
        render?.let { write(design, it, e) }
        if (card) {
            cardCheck(where, CalmTags.FACTS_IOB, CalmTags.FACTS_CARD_IOB, rtl, r, openIob?.let { it to design })
            // only a pill with chrome has a card: the quiet label's tap is Target's
            if (e.targetPill != null && state in CHROME_RIGHT) cardCheck(where, CalmTags.FACTS_TARGET, CalmTags.FACTS_CARD_TARGET, rtl, r, openTarget?.let { it to design })
        }
    }

    private fun edges(where: String, r: Report): Edges? {
        val iobZone = node(CalmTags.FACTS_IOB)
        val iobPill = iobZone?.let { pillUnder(it) }
        val insulin = node(CalmTags.BTN_INSULIN)
        val target = node(CalmTags.BTN_TARGET)
        val full = node(CalmTags.FULL_AAPS_PILL)
        val more = node(CalmTags.MORE)
        if (iobZone == null || iobPill == null || insulin == null || target == null || full == null || more == null) {
            r.bad += "$where: missing (IOB column ${iobZone != null}, IOB pill ${iobPill != null}, Insulin ${insulin != null}, Target ${target != null}, Full AAPS ${full != null}, More ${more != null})"
            return null
        }
        val targetZone = node(CalmTags.FACTS_TARGET)
        return Edges(
            iobPill.boundsInRoot, iobZone.boundsInRoot, insulin.boundsInRoot, full.boundsInRoot,
            targetZone?.let { pillUnder(it) }?.boundsInRoot, targetZone?.boundsInRoot, target.boundsInRoot, more.boundsInRoot
        )
    }

    private fun check(where: String, e: Edges, rtl: Boolean, r: Report) {
        fun same(what: String, a: Float, b: Float) {
            if (abs(a - b) > 1f) r.bad += "$where: $what (${"%.1f".format(a)} vs ${"%.1f".format(b)} px, ${"%.1f".format(abs(a - b))} px apart)"
        }
        if (!rtl) {
            // left: IOB pill, Insulin, Full AAPS on one line
            same("IOB pill left = Insulin left", e.iobPill.left, e.insulin.left)
            same("Insulin left = Full AAPS left", e.insulin.left, e.full.left)
            // right: the target pill, Target, More on one line
            e.targetPill?.let { same("target pill right = Target right", it.right, e.target.right) }
            same("Target right = More right", e.target.right, e.more.right)
        } else {
            // mirrored: the IOB column (with Insulin) on the right, the target column on the left; the bottom row keeps its
            // chips where they are (Full AAPS left, More right), so each column still shares its outer edge with a chip
            val leftChip = if (e.full.left <= e.more.left) e.full else e.more
            val rightChip = if (e.full.right >= e.more.right) e.full else e.more
            same("RTL: IOB pill right = Insulin right", e.iobPill.right, e.insulin.right)
            same("RTL: Insulin right = the right chip's right", e.insulin.right, rightChip.right)
            e.targetPill?.let { same("RTL: target pill left = Target left", it.left, e.target.left) }
            same("RTL: Target left = the left chip's left", e.target.left, leftChip.left)
        }
        // each column stays its pill's whole touch target: the zone spans its button's column
        same("IOB column left = Insulin left", e.iobZone.left, e.insulin.left)
        same("IOB column right = Insulin right", e.iobZone.right, e.insulin.right)
        e.targetZone?.let {
            same("target column left = Target left", it.left, e.target.left)
            same("target column right = Target right", it.right, e.target.right)
        }
        // TalkBack's order: the IOB column before the target column in reading order (left to right, mirrored in RTL) and
        // in the semantics tree
        e.targetZone?.let { if ((e.iobZone.center.x < it.center.x) == rtl) r.bad += "$where: the columns' order changed" }
        if (e.targetZone != null) {
            val (iobAt, targetAt) = treeOrder(CalmTags.FACTS_IOB, CalmTags.FACTS_TARGET)
            if (iobAt < 0 || targetAt < 0 || iobAt > targetAt) r.bad += "$where: the columns' order in the semantics tree changed (IOB $iobAt, target $targetAt)"
        }
        // a pill inside its column, GAP_ABOVE under the column's top
        val gap = FactsZone.GAP_ABOVE.value * compose.density.density
        listOfNotNull(e.iobPill to e.iobZone, e.targetPill?.let { p -> e.targetZone?.let { z -> p to z } }).forEach { (p, z) ->
            if (p.left < z.left - 1f || p.right > z.right + 1f) r.bad += "$where: a pill leaves its column ($p in $z)"
            same("pill top = column top + 12 dp", p.top, z.top + gap)
        }
    }

    /** Opens the card of [pillTag] and checks its anchor; renders it when [render] names a frame; folds it again */
    private fun cardCheck(where: String, pillTag: String, cardTag: String, rtl: Boolean, r: Report, render: Pair<String, HeroDevice>?) {
        fun same(what: String, a: Float, b: Float) {
            if (abs(a - b) > 1f) r.bad += "$where $cardTag: $what (${"%.1f".format(a)} vs ${"%.1f".format(b)} px)"
        }
        val zone = node(pillTag)?.boundsInRoot ?: return
        val restNode = node(pillTag)?.let { pillUnder(it) } ?: return
        val rest = restNode.boundsInRoot
        val restFit = restNode.config.getOrNull(FactsPillFitKey)
        val restWords = textUnder(restNode)?.boundsInRoot
        tap(pillTag)
        val card = node(cardTag)
        if (card == null) {
            r.bad += "$where: the card of $pillTag did not open"
            return
        }
        r.cards++
        // the lit pill does not move
        val lit = node(pillTag)?.let { pillUnder(it) }?.boundsInRoot
        if (lit == null || abs(lit.left - rest.left) > 1f || abs(lit.right - rest.right) > 1f || abs(lit.top - rest.top) > 1f) r.bad += "$where: the lit pill moved ($rest → $lit)"
        val level = card.config.getOrNull(FactsCardLevelKey) ?: -1
        val c = card.boundsInRoot
        val caret = card.config.getOrNull(FactsCardCaretKey)
        if (level in 0..2) {
            same("card left = column left", c.left, zone.left)
            same("card right = column right", c.right, zone.right)
            if (caret == null) {
                same("card bottom = pill bottom", c.bottom, rest.bottom)
                // its own pill, with the fold chevron on the column's inner edge, spans the column
                val ownNode = pillUnder(card)
                val own = ownNode?.boundsInRoot
                if (own == null) r.bad += "$where $cardTag: no lit pill in the card"
                else {
                    same("the card's pill left = column left", own.left, zone.left)
                    same("the card's pill right = column right", own.right, zone.right)
                    // the card's own pill covers the resting one: its words stay on the column's outer edge, where the
                    // resting pill shows them, so nothing jumps when the card opens or folds (right edge in the end
                    // column, left edge in the start column, mirrored in RTL). In the end column the words are the
                    // pill's last item, so their outer edge holds whatever fit step the narrower card pill took (the
                    // icon dropped, a smaller size). In the start column they follow the icon: checked with the same
                    // fit only, skipped when the card pill took another step
                    val ownWords = textUnder(ownNode)?.boundsInRoot
                    val endColumn = pillTag == CalmTags.FACTS_TARGET
                    val sameFit = ownNode.config.getOrNull(FactsPillFitKey) == restFit
                    if (ownWords == null || restWords == null) r.bad += "$where $cardTag: no words in the pill (card ${ownWords != null}, resting ${restWords != null})"
                    else if (!endColumn && !sameFit) r.wordsSkipped++
                    else {
                        r.words++
                        if (!sameFit) r.wordsOtherFit++
                        val outerRight = endColumn != rtl
                        if (outerRight) same("the card's pill words right = the resting pill's words right", ownWords.right, restWords.right)
                        else same("the card's pill words left = the resting pill's words left", ownWords.left, restWords.left)
                    }
                }
            }
        }
        if (caret != null) {
            r.carets++
            val x = c.left + caret
            if (x < rest.left + 1f || x > rest.right - 1f) r.bad += "$where $cardTag: the caret at x ${"%.1f".format(x)} misses its pill (${"%.1f".format(rest.left)}–${"%.1f".format(rest.right)})"
        }
        render?.let { (name, design) -> write(design, name, null, cardLevel = level, caretX = caret?.let { c.left + it }) }
        tap(pillTag)
    }

    private fun write(design: HeroDevice, name: String, e: Edges?, cardLevel: Int? = null, caretX: Float? = null) {
        val dir = renderDir?.let { File(it, designName.getValue(design)).apply { mkdirs() } } ?: return
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val m = e ?: edges(name, Report())
        fun Rect?.json() = this?.let { "[%.1f, %.1f, %.1f, %.1f]".format(Locale.ROOT, it.left, it.top, it.right, it.bottom) } ?: "null"
        File(dir, "$name.json").writeText(
            """{"density": ${compose.density.density}, "iobPill": ${m?.iobPill.json()}, "insulin": ${m?.insulin.json()}, "full": ${m?.full.json()}, """ +
                """"targetPill": ${m?.targetPill.json()}, "target": ${m?.target.json()}, "more": ${m?.more.json()}, "cardLevel": ${cardLevel ?: "null"}, "caretX": ${caretX ?: "null"}}"""
        )
    }

    private fun done(r: Report, minFrames: Int, minWords: Int) {
        println("PillColumns: ${r.frames} frames, ${r.rightPills} with a right pill, ${r.cards} cards, ${r.carets} carets, ${r.words} card pills with their words on the outer edge (${r.wordsOtherFit} with another fit), ${r.wordsSkipped} skipped")
        assertWithMessage("pill columns").that(r.bad).isEmpty()
        assertWithMessage("frames checked").that(r.frames).isAtLeast(minFrames)
        assertWithMessage("column cards whose own pill's words were checked").that(r.words).isAtLeast(minWords)
    }

    // ---------------------------------------------------------------- the frames

    @Test
    fun `384 x 776 dp English - every design, every state, font 1,0 and 1,3, dark and light, RTL, the cards`() {
        val r = Report()
        HeroDevice.entries.forEach { d ->
            frame(d, State.IOB_ONLY, r, render = "01_iob_only")
            frame(d, State.TT, r, render = "02_iob_tt", card = true, openTarget = "05_tt_card_open")
            frame(d, State.PROFILE, r, render = "03_iob_profile", card = true)
            frame(d, State.QUIET, r, render = "04_quiet_label", card = true, openIob = "06_iob_card_open")
            frame(d, State.TT_RANGE, r)
            frame(d, State.CARBS, r, card = true)
            frame(d, State.LOW_TT, r, card = true, openTarget = "07_tt_card_floating")
            frame(d, State.TT, r, colors = CalmPalette.Light, render = "08_light_tt", card = true)
            frame(d, State.QUIET, r, colors = CalmPalette.Light)
            frame(d, State.TT, r, rtl = true, render = "09_rtl_tt", card = true)
            frame(d, State.QUIET, r, rtl = true)
            frame(d, State.TT, r, font = 1.3f, render = "10_f130_tt", card = true)
            State.entries.filter { it != State.TT }.forEach { s -> frame(d, s, r, font = 1.3f) }
        }
        done(r, minFrames = 4 * 18, minWords = 4 * 12)
    }

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `384 x 745 dp German - font 1,3 and 1,0, every state`() {
        val r = Report()
        val de = Locale.GERMAN
        HeroDevice.entries.forEach { d ->
            frame(d, State.TT, r, de, 1.3f, render = "11_de_f130_745_tt", card = true, openTarget = "13_de_f130_745_tt_card_open")
            frame(d, State.QUIET, r, de, 1.3f, render = "12_de_f130_745_quiet")
            frame(d, State.PROFILE, r, de, 1.3f, card = true)
            frame(d, State.TT_RANGE, r, de, 1.3f)
            frame(d, State.IOB_ONLY, r, de, 1.3f)
            frame(d, State.CARBS, r, de, 1.3f)
            frame(d, State.LOW_TT, r, de, 1.3f, card = true)
            State.entries.forEach { s -> frame(d, s, r, de, 1f) }
            frame(d, State.TT, r, de, 1.3f, colors = CalmPalette.Light)
        }
        done(r, minFrames = 4 * 15, minWords = 3 * 2)
    }

    @Test
    @Config(qualifiers = "w384dp-h747dp-450dpi")
    fun `384 dp S24 - 747 dp at 450 dpi in the app's text style`() {
        val r = Report()
        HeroDevice.entries.forEach { d ->
            frame(d, State.TT, r, phone = true, render = "14_s24_747_tt", card = true)
            frame(d, State.QUIET, r, phone = true)
            frame(d, State.PROFILE, r, phone = true)
            frame(d, State.TT_RANGE, r, phone = true, font = 1.3f)
        }
        done(r, minFrames = 4 * 4, minWords = 4 * 2)
    }

    @Test
    @Config(qualifiers = "w412dp-h836dp-xhdpi")
    fun `412 x 836 dp`() {
        val r = Report()
        HeroDevice.entries.forEach { d ->
            frame(d, State.TT, r, render = "15_412_tt", card = true)
            frame(d, State.QUIET, r)
            frame(d, State.PROFILE, r, font = 1.3f)
        }
        done(r, minFrames = 4 * 3, minWords = 4 * 2)
    }

    @Test
    @Config(qualifiers = "w776dp-h840dp-xhdpi")
    fun `776 dp wide`() {
        val r = Report()
        HeroDevice.entries.forEach { d ->
            frame(d, State.TT, r, render = "16_w776_tt", card = true)
            frame(d, State.QUIET, r)
            frame(d, State.LOW_TT, r, card = true)
        }
        done(r, minFrames = 4 * 3, minWords = 4 * 2)
    }

    @Test
    @Config(qualifiers = "w360dp-h776dp-xhdpi")
    fun `360 dp`() {
        val r = Report()
        HeroDevice.entries.forEach { d ->
            frame(d, State.PROFILE, r, render = "17_360_profile", card = true)
            frame(d, State.TT_RANGE, r)
            frame(d, State.QUIET, r, font = 1.3f)
        }
        done(r, minFrames = 4 * 3, minWords = 4 * 2)
    }
}
