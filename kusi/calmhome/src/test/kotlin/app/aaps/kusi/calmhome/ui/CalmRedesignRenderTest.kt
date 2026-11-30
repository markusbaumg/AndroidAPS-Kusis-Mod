package app.aaps.kusi.calmhome.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.CarbsAck
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.model.CurveMark
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.CurveRange
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.model.TempBasalNow
import app.aaps.kusi.calmhome.model.Tone
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Assume.assumeTrue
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
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The redesign's review renders (29 Nov 2026, D "Family" with the light rule): the states of the design brief S1–S10,
 * plus S1 at 8 min (the light goes out), S1 at night, the white-digit variant (the one-line switch, HeroLight), and the
 * tightest frame (745 dp, German, font 1,3), from the ship fixtures (synthetic data only).
 *
 * Every frame is also checked: the clip audit (C20, [ClipAudit]), the fit (hero, loop line and banner consequence inside
 * the middle, the curve or its summary in view), the light rule against the expected state, and on the screen: mint
 * pixels in the number only while it is lit. With `-Pkusi.calmhome.renderDir=<dir>` each frame is written as
 * `<name>.png` plus `INDEX.md` (docs/kusi/calm-home/renders/redesign/).
 *
 * The setting "Design" (the owner: "all, selectable"): the same frames for A "Halo", B "Glass" and C "Orbit" go to
 * `A/`, `B/` and `C/`, each also checking its device's form (ring, pane, orbit) and, for C, the orbit's shape on the
 * screen (open in calm, closed in LOW and URGENT LOW).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h776dp-xhdpi")
class CalmRedesignRenderTest {

    @get:Rule
    val compose = createComposeRule()

    private val renderDir: File? = System.getProperty("kusi.calmhome.renderDir")?.let { File(it).apply { mkdirs() } }

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    /** One frame: the screen, the palette, the font, whether it should be lit, and an action before the capture */
    private class Frame(
        val name: String,
        val s: ShipFixtures.Screen,
        val colors: CalmColors,
        val fontScale: Float = 1f,
        val lit: Boolean,
        val curve: CurveData = s.curve,
        /** texts that must be on the screen (substring match), the section 7 facts of the state */
        val expect: List<String> = emptyList(),
        /** texts that must be on the screen exactly once (substring match, one text node): said once (QA of 1605) */
        val once: List<String> = emptyList(),
        /** texts that must not be on the screen (substring match) */
        val absent: List<String> = emptyList(),
        /** A "Halo": the ring shape drawn in this frame, null = none (the bare number) */
        val ring: HaloRing? = null,
        /** B "Glass": the number zone's form drawn in this frame, null = none (the bare number) */
        val pane: GlassPane? = null,
        /** C "Orbit": the orbit form drawn in this frame, null = none (it gave way to the compact number) */
        val orbit: OrbitRim? = null,
        /**
         * The URGENT banner keeps its AAPS text on the screen (placed, with a height): the text that gives way last
         * (review fix: in Orbit's S10 it was composed but not placed, which the `expect` check did not see)
         */
        val bannerText: Boolean = false,
        /**
         * The banner's AAPS text is whole: no line cut with "…" (review fix: the same lines in every design as in Family;
         * Halo and Orbit cut it to one line under a LOW)
         */
        val bannerWhole: Boolean = false,
        /** Halo or Orbit draw their LOW / URGENT LOW in the shared alarm form ([CalmTags.SHARED_ALARM]); null = not checked */
        val shared: Boolean? = null,
        /** A's ring or C's orbit has this radius, dp (the shape is the same size whatever the value: review M1, M2) */
        val radius: ClosedFloatingPointRange<Float>? = null,
        /** the OK on "Carbs needed" ([CalmTags.CARBS_OK]) is on the screen (true) or not (false); null = not checked */
        val okVerb: Boolean? = null,
        val act: (CalmRedesignRenderTest.() -> Unit)? = null
    )

    private fun format(locale: Locale) = CalmFormat(locale) { t ->
        SimpleDateFormat("HH:mm", locale).apply { timeZone = CalmFixtures.ZONE }.format(Date(t))
    }

    @Composable
    private fun Render(frame: Frame, locale: Locale, device: HeroDevice) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, frame.fontScale)) {
            key(frame.name) {
                CalmHome(
                    state = CalmStateMapper.map(frame.s.input),
                    curve = frame.curve,
                    colors = frame.colors,
                    format = format(locale),
                    callbacks = CalmFixtures.allCallbacks(mutableListOf()),
                    initialSheet = frame.s.sheet,
                    more = frame.s.more,
                    glance = frame.s.glance,
                    initialRange = frame.s.range,
                    device = device
                )
            }
        }
    }

    /** The Halo ring shapes drawn now (the tag present and the ring laid out at a real size) */
    private fun drawnRings(): List<HaloRing> = HaloRing.entries.filter { ring ->
        compose.onAllNodesWithTag(haloTag(ring), useUnmergedTree = true).fetchSemanticsNodes().any { it.size.height > 0 }
    }

    /** The Glass pane forms drawn now */
    private fun drawnPanes(): List<GlassPane> = GlassPane.entries.filter { pane ->
        compose.onAllNodesWithTag(glassTag(pane), useUnmergedTree = true).fetchSemanticsNodes().any { it.size.height > 0 }
    }

    /** The radius of A's ring or C's orbit drawn now, dp (its box less the knob's cut or the rim's margin), null = none */
    private fun deviceRadius(): Float? {
        HaloRing.entries.firstNotNullOfOrNull { ring -> compose.onAllNodesWithTag(haloTag(ring), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { it.size.height > 0 } }
            ?.let { return dp(it.size.width.toFloat()) / 2f - Halo.KNOB_CUT.value }
        OrbitRim.entries.firstNotNullOfOrNull { rim -> compose.onAllNodesWithTag(orbitTag(rim), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { it.size.height > 0 } }
            ?.let { return dp(it.size.width.toFloat()) / 2f - Orbit.CUT.value }
        return null
    }

    /** The Orbit forms drawn now */
    private fun drawnOrbits(): List<OrbitRim> = OrbitRim.entries.filter { rim ->
        compose.onAllNodesWithTag(orbitTag(rim), useUnmergedTree = true).fetchSemanticsNodes().any { it.size.height > 0 }
    }

    /**
     * C: whether the orbit [rim] has its rim drawn at [deg] (Compose degrees, 0 = 3 o'clock, clockwise): the pixel across
     * the rim that differs most from the field 8 dp inside it, on the screen as captured (the whole form may be drawn
     * smaller, so the radius is measured on the capture)
     */
    private fun orbitDrawnAt(rim: OrbitRim, deg: Float): Boolean {
        val node = compose.onAllNodesWithTag(orbitTag(rim), useUnmergedTree = true)[0]
        val laidOut = node.fetchSemanticsNode().size.width.toFloat()
        val bmp = node.captureToImage().asAndroidBitmap()
        val k = bmp.width / laidOut
        val density = compose.density.density
        val r = min(bmp.width, bmp.height) / 2f - Orbit.CUT.value * density * k
        val rad = Math.toRadians(deg.toDouble())
        fun lum(at: Float): Int {
            val x = (bmp.width / 2f + at * cos(rad).toFloat()).roundToInt().coerceIn(0, bmp.width - 1)
            val y = (bmp.height / 2f + at * sin(rad).toFloat()).roundToInt().coerceIn(0, bmp.height - 1)
            val p = bmp.getPixel(x, y)
            return maxOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
        }
        // the contrast either way: a light rim on the dark field, the palette's ink on the light one
        val field = lum(r - 8f * density * k)
        return (-3..3).maxOf { kotlin.math.abs(lum(r + it) - field) } > ORBIT_DRAWN
    }

    /**
     * C's shape ladder on the screen: the calm and the dark orbit are open at the lower right (no rim there) and drawn at
     * 10:30; LOW and URGENT LOW are closed (drawn at the lower right too). The dashed orbit is left out (a dash may fall
     * on a gap).
     */
    private fun orbitShape(rim: OrbitRim): String? {
        val lowerRight = orbitDrawnAt(rim, 45f)
        val upperLeft = orbitDrawnAt(rim, Orbit.LIGHT_AT)
        return when (rim) {
            OrbitRim.OPEN, OrbitRim.DARK     -> if (lowerRight || !upperLeft) "$rim orbit not open at the lower right (lower right $lowerRight, 10:30 $upperLeft)" else null
            OrbitRim.CLOSED, OrbitRim.FILLED -> if (!lowerRight || !upperLeft) "$rim orbit not closed (lower right $lowerRight, 10:30 $upperLeft)" else null
            OrbitRim.DASHED                  -> null
        }
    }

    /**
     * B: the read card holds the number, the loop line and the curve (or its summary line) whole, the plot inside its
     * frost (spec check 10: the loop line inside the card, in the order number, loop line, curve, never clipped)
     */
    private fun cardCheck(): String? {
        val card = node(CalmTags.GLASS_CARD)?.takeIf { it.size.height > 0 } ?: return "no read card"
        val inside = { n: SemanticsNode -> n.top() >= card.top() - 0.5f && n.bottom() <= card.bottom() + 0.5f }
        val hero = node(CalmTags.HERO) ?: return "no hero"
        if (!inside(hero)) return "the number is not inside the read card (${hero.top()}–${hero.bottom()} in ${card.top()}–${card.bottom()})"
        node(CalmTags.LOOP_LINE)?.let { l ->
            if (!inside(l)) return "the loop line is not inside the read card"
            if (l.top() < hero.bottom() - 0.5f) return "the loop line is not under the number"
        }
        val curve = node(CurveTags.PLOT)?.takeIf { it.size.height > 0 } ?: node(CurveTags.SUMMARY) ?: return null
        if (!inside(curve)) return "the curve is not inside the read card (${curve.top()}–${curve.bottom()} in ${card.top()}–${card.bottom()})"
        if (curve.top() < hero.bottom() - 0.5f) return "the curve is not under the number"
        return null
    }

    /** The context row's fill pixel against the shared palette's [CalmColors.soft] of its tone (null = right, or no row) */
    private fun rowFill(state: CalmHomeState, colors: CalmColors): String? {
        val tone = state.context?.tone ?: return null
        val row = compose.onAllNodesWithTag(CalmTags.CONTEXT_ROW, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return null
        val bmp = compose.onNodeWithTag(CalmTags.CONTEXT_ROW, useUnmergedTree = true).captureToImage().asAndroidBitmap()
        val k = bmp.width / row.size.width.toFloat()
        val px = bmp.getPixel((6 * compose.density.density * k).toInt(), bmp.height / 2)
        val want = (if (tone == Tone.URGENT) colors.urgent else colors.soft(tone)).toArgb()
        val off = listOf(16, 8, 0).maxOf { sh -> kotlin.math.abs(((px shr sh) and 0xFF) - ((want shr sh) and 0xFF)) }
        return if (off <= 2) null else "the row's fill is #${Integer.toHexString(px)}, expected #${Integer.toHexString(want)} ($tone)"
    }

    /** The banner's AAPS text cut ("…" on its last line, or lines left out), null = whole */
    private fun bannerCut(): String? {
        val n = node(CalmTags.BANNER_TEXT)?.takeIf { it.layoutInfo.isPlaced && it.size.height > 0 } ?: return "the banner's AAPS text is not on the screen"
        val results = mutableListOf<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val r = results.firstOrNull() ?: return "the banner's AAPS text has no layout"
        return if (r.isLineEllipsized(r.lineCount - 1)) "the banner's AAPS text is cut (${r.lineCount} lines)" else null
    }

    private fun node(tag: String): SemanticsNode? = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
    private fun dp(px: Float) = px / compose.density.density
    private fun SemanticsNode.bottom() = dp(positionInRoot.y + size.height)
    private fun SemanticsNode.top() = dp(positionInRoot.y)

    private fun fit(): List<String> {
        val middle = node(CalmTags.MIDDLE) ?: return listOf("no middle")
        val bad = mutableListOf<String>()
        node(CalmTags.HERO)?.let { if (it.bottom() > middle.bottom() + 0.5f) bad += "the hero ends below the middle" }
        node(CalmTags.LOOP_LINE)?.let { if (it.bottom() > middle.bottom() + 0.5f) bad += "the loop line ends below the middle" }
        node(CalmTags.BANNER_CONSEQUENCE)?.let { if (it.bottom() > middle.bottom() + 0.5f) bad += "the banner's consequence ends below the middle" }
        val plot = node(CurveTags.PLOT)?.takeIf { it.size.height > 0 && it.bottom() <= middle.bottom() + 0.5f }
        val summary = node(CurveTags.SUMMARY)?.takeIf { it.bottom() <= middle.bottom() + 0.5f && it.top() >= middle.top() - 0.5f }
        if (plot == null && summary == null) bad += "neither the curve nor its summary in view"
        return bad
    }

    /** Mint-ish pixels in the number (pale mint digits, the mint arrow): green clearly above red, bright */
    private fun mintPixels(): Int {
        val bmp = compose.onNodeWithTag(CalmTags.HERO, useUnmergedTree = true).captureToImage().asAndroidBitmap()
        var n = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y)
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            if (g > 170 && g - r > 25 && g >= b) n++
        }
        return n
    }

    /**
     * Renders and checks [frames] with the hero [device]; with a render dir ([root], by default the render dir), the PNGs go
     * to its [sub] folder (null = the dir itself) with [index] as its INDEX.md
     */
    private fun run(locale: Locale, frames: List<Frame>, device: HeroDevice = HeroDevice.D_LIT, sub: String? = null, index: String = INDEX, root: File? = renderDir) {
        val dir = root?.let { d -> sub?.let { File(d, it).apply { mkdirs() } } ?: d }
        var current by mutableStateOf(frames.first())
        compose.setContent { Render(current, locale, device) }
        val bad = mutableListOf<String>()
        frames.forEach { frame ->
            current = frame
            compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 400L)
            compose.waitForIdle()
            frame.act?.invoke(this)
            ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).forEach { bad += "${frame.name}: $it" }
            fit().forEach { bad += "${frame.name}: $it" }
            // the words in any case (Halo's and Orbit's captions are drawn in caps)
            frame.expect.forEach { t ->
                if (compose.onAllNodes(hasText(t, substring = true, ignoreCase = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) bad += "${frame.name}: \"$t\" not on the screen"
            }
            frame.once.forEach { t ->
                val n = compose.onAllNodes(hasText(t, substring = true, ignoreCase = true), useUnmergedTree = true).fetchSemanticsNodes().size
                if (n != 1) bad += "${frame.name}: \"$t\" on the screen $n times, expected once"
            }
            frame.absent.forEach { t ->
                if (compose.onAllNodes(hasText(t, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) bad += "${frame.name}: \"$t\" on the screen"
            }
            if (frame.bannerText) {
                val text = node(CalmTags.BANNER_TEXT)
                if (text == null || !text.layoutInfo.isPlaced || text.size.height <= 0) bad += "${frame.name}: the banner's AAPS text is not on the screen (${text?.let { "h=${it.size.height}, placed=${it.layoutInfo.isPlaced}" } ?: "none"})"
            }
            if (frame.bannerWhole) bannerCut()?.let { bad += "${frame.name}: $it" }
            frame.shared?.let { want ->
                val drawn = node(CalmTags.SHARED_ALARM)?.takeIf { it.layoutInfo.isPlaced && it.size.height > 0 } != null
                if (drawn != want) bad += "${frame.name}: the shared alarm form ${if (want) "missing" else "drawn"}"
            }
            frame.okVerb?.let { want ->
                val ok = node(CalmTags.CARBS_OK)?.takeIf { it.layoutInfo.isPlaced && it.size.height > 0 }
                if ((ok != null) != want) bad += "${frame.name}: the OK on Carbs needed ${if (want) "missing" else "on the screen"}"
                // a tap target of at least 48 × 48 dp
                if (ok != null && (dp(ok.size.width.toFloat()) < 47.5f || dp(ok.size.height.toFloat()) < 47.5f)) bad += "${frame.name}: the OK is ${ok.size}, under 48 dp"
            }
            frame.radius?.let { range ->
                val r = deviceRadius()
                if (r == null || r !in range) bad += "${frame.name}: the device's radius is $r dp, expected $range"
            }
            val state = CalmStateMapper.map(frame.s.input)
            // distinct designs (29 Nov 2026): with no sheet open Full AAPS is on the screen, whole, in every frame (§7: one
            // tap from the home screen; an open sheet covers it, its Cancel sits there)
            if (frame.s.sheet == CalmSheet.NONE && frame.act == null) {
                val full = node(CalmTags.FULL_AAPS_PILL)
                val rootH = dp(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().size.height.toFloat())
                if (full == null || !full.layoutInfo.isPlaced || full.top() < -0.5f || full.bottom() > rootH + 0.5f || dp(full.size.height.toFloat()) < 47.5f || dp(full.size.width.toFloat()) < 47.5f)
                    bad += "${frame.name}: Full AAPS is not whole on the screen (${full?.let { "top ${it.top()}, bottom ${it.bottom()}, ${it.size}" } ?: "none"})"
                // the context row's fill is opaque and the shared one in every design (review veto: Glass's see-through
                // row took the aurora's colour): the pixel 6 dp in from its left edge, half-way down, is soft(tone)
                rowFill(state, frame.colors)?.let { bad += "${frame.name}: $it" }
            }
            if (CalmLight.lit(state) != frame.lit) bad += "${frame.name}: light ${CalmLight.of(state)} (${CalmLight.out(state)}), expected lit=${frame.lit}"
            // on the screen: mint only while lit (the light palette has none; the white-digit variant keeps the mint arrow);
            // for A this covers the ring too (the hero node holds it): never mint, lit or not
            if (frame.colors.dark) {
                val mint = mintPixels()
                if (frame.lit && mint == 0) bad += "${frame.name}: lit, but no mint in the number"
                if (!frame.lit && mint > 0) bad += "${frame.name}: unlit, but $mint mint pixels in the number"
            }
            // A: the ring's shape is the state's (the shape ladder), and no other device draws a ring
            val rings = drawnRings()
            val expected = if (device == HeroDevice.A_HALO) listOfNotNull(frame.ring) else emptyList()
            if (rings != expected) bad += "${frame.name}: rings drawn $rings, expected $expected"
            // B: the zone's form is the state's, no other device draws one, and the read card holds number, line and curve
            val panes = drawnPanes()
            val expectedPanes = if (device == HeroDevice.B_CARD) listOfNotNull(frame.pane) else emptyList()
            if (panes != expectedPanes) bad += "${frame.name}: panes drawn $panes, expected $expectedPanes"
            if (device == HeroDevice.B_CARD) cardCheck()?.let { bad += "${frame.name}: $it" }
            else if (node(CalmTags.GLASS_CARD) != null) bad += "${frame.name}: a read card outside Glass"
            // C: the orbit's form is the state's, no other device draws an orbit, and the shape is on the screen (open
            // in calm, closed in LOW and URGENT LOW: the shape, not the weight, tells them apart)
            val orbits = drawnOrbits()
            val expectedOrbits = if (device == HeroDevice.C_ORBIT) listOfNotNull(frame.orbit) else emptyList()
            if (orbits != expectedOrbits) bad += "${frame.name}: orbits drawn $orbits, expected $expectedOrbits"
            if (device == HeroDevice.C_ORBIT) orbits.forEach { rim -> orbitShape(rim)?.let { bad += "${frame.name}: $it" } }
            dir?.let { d ->
                val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
                FileOutputStream(File(d, "${frame.name}.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        dir?.let { File(it, "INDEX.md").writeText(index) }
        assertWithMessage("redesign renders").that(bad).isEmpty()
    }

    private fun screens(l: Locale) = ShipFixtures.screens(l).associateBy { it.name }

    /** S1 with the reading 8 min old: the age under the number, the light out (the graft from B) */
    private fun s1a(l: Locale): Pair<ShipFixtures.Screen, CurveData> {
        val s = screens(l).getValue("01_in_range")
        val now = s.input.now
        val readings = ShipFixtures.oneMin(now, 180, seed = 11, end = 7.1, endAgeMin = 8) { m -> 7.1 + 1.3 * kotlin.math.exp(-((m - 125.0) / 30.0) * ((m - 125.0) / 30.0)) - 0.4 * kotlin.math.exp(-((m - 60.0) / 25.0) * ((m - 60.0) / 25.0)) }
        return s.copy(name = "S1a", input = s.input.copy(bgTimestamp = now - 8 * 60_000L)) to s.curve.copy(readings = readings)
    }

    /** S8: a temp target running and the loop not run for 16 min (the ship's 07c without the profile switch) */
    private fun s8(l: Locale): ShipFixtures.Screen = screens(l).getValue("07c_target_profile_loop_stalled").let { it.copy(input = it.input.copy(profileText = null)) }

    /** S9: S1 with a 24 h history, before the double tap (3 h) */
    private fun s9(l: Locale): ShipFixtures.Screen {
        val all = screens(l)
        return all.getValue("01_in_range").copy(curve = all.getValue("10b_curve_24h").curve, range = CurveRange.H3)
    }

    /**
     * Build panel M1 + RESULT.md "before a build": URGENT banner + LOW. The LOW 3,6 asking for 15 g while the pod is not
     * reached; the zero temp the loop set for the low runs on in the pod until 14:46 (the banner says so, 1604).
     */
    private fun lowNotReached(l: Locale): ShipFixtures.Screen {
        val s = screens(l).getValue("03b_low_carbs_required")
        val now = s.input.now
        return s.copy(
            name = "S14",
            input = s.input.copy(
                notes = listOf(Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "Pump unreachable", now - 4 * MIN)),
                tempBasal = TempBasalNow(0.0, now + 14 * MIN)
            )
        )
    }

    /**
     * Said once (QA of 1605): AAPS's "Loop not running" alarm (the kusi loop watchdog, URGENT) holds the banner during the
     * LOW of S3; the loop has not run for 16 min, the zero temp runs on until 14:46. The loop row gives the slot to the
     * LOW row, what the pump delivers is its foot line.
     */
    private fun loopBannerLow(l: Locale): ShipFixtures.Screen {
        val s = screens(l).getValue("03b_low_carbs_required")
        val now = s.input.now
        val text = if (l.language == "de") "Loop läuft nicht: seit 16 min keine Loop-Entscheidung, obwohl BZ-Werte ankommen"
        else "Loop not running: no loop decision for 16 min although BG data is arriving"
        return s.copy(
            name = "S16",
            input = s.input.copy(
                lastLoopRun = now - 16 * MIN, tempBasal = TempBasalNow(0.0, now + 14 * MIN),
                notes = listOf(Note(NotificationId.LOOP_NOT_RUNNING, NotificationLevel.URGENT, text, now - MIN))
            )
        )
    }

    /**
     * Said once (QA of 1605): S5 with AAPS's "Missed BG readings" alarm in the banner. The banner says the loop does not
     * act on old data; the row keeps "No glucose for 20 min" and Open Juggluco, not that sentence.
     */
    private fun noReadingsBanner(l: Locale): ShipFixtures.Screen {
        val s = screens(l).getValue("04_no_glucose_20min")
        val now = s.input.now
        val text = if (l.language == "de") "BZ-Werte fehlen" else "Missed BG readings"
        return s.copy(name = "S17", input = s.input.copy(notes = listOf(Note(NotificationId.BG_READINGS_MISSED, NotificationLevel.URGENT, text, now - 2 * MIN))))
    }

    /**
     * RESULT.md "before a build": URGENT banner + running bolus. A bolus runs while the sensor has sent nothing for 20 min
     * (AAPS "Missed BG readings", URGENT); the loop's last run is as old as the reading (like ship `04`).
     */
    private fun bolusNoReadings(l: Locale): ShipFixtures.Screen {
        val s = screens(l).getValue("06c_bolus_running")
        val now = s.input.now
        val text = if (l.language == "de") "BZ-Werte fehlen" else "Missed BG readings"
        val readings = ShipFixtures.oneMin(now, 180, seed = 79, end = 9.8, endAgeMin = 20) { m -> 9.8 - 2.4 * ((m - 20.0) / 160.0) }
        return s.copy(
            name = "S15",
            input = s.input.copy(
                bgTimestamp = now - 20 * MIN, lastLoopRun = now - 20 * MIN,
                notes = s.input.notes + Note(NotificationId.BG_READINGS_MISSED, NotificationLevel.URGENT, text, now - 2 * MIN)
            ),
            curve = s.curve.copy(readings = readings)
        )
    }

    /**
     * No glucose for 45 min (review fix): the mapper's no-data hero (30 min or older) still carries the old 7,1. Every
     * design shows "– –" with NO DATA and the last reading, never the old value (Halo drew it at full size, unstruck).
     */
    private fun noData45(l: Locale): ShipFixtures.Screen {
        val s = screens(l).getValue("04_no_glucose_20min")
        return s.copy(name = "S18", input = s.input.copy(bgTimestamp = s.input.now - 45 * MIN))
    }

    /**
     * S19 (and the contact sheet's "carbs needed" row, DISTINCT SPEC): in range, falling to 5,0 (↘), AAPS asks for 7 g;
     * the row with Carbs eaten and the quiet OK puts the light out (unlit), the number stays in range
     */
    private fun carbsNeeded(l: Locale): ShipFixtures.Screen {
        val s = screens(l).getValue("01_in_range")
        val now = s.input.now
        val readings = ShipFixtures.oneMin(now, 180, seed = 17, end = 5.0) { m -> 5.0 + 3.4 * (m / 180.0).let { it * it * (3 - 2 * it) } }
        val mgdl = 5.0 * app.aaps.core.data.configuration.Constants.MMOLL_TO_MGDL
        return s.copy(
            name = "S19",
            input = s.input.copy(
                bgMgdl = mgdl, deltaMgdl = -0.3 * app.aaps.core.data.configuration.Constants.MMOLL_TO_MGDL, trend = app.aaps.core.data.model.TrendArrow.FORTY_FIVE_DOWN, carbsReq = 7,
                // AAPS's own in-app note for the request (the loop posts it on each run while carbs are required)
                notes = listOf(carbsNote(l, now - 3 * MIN))
            ),
            curve = s.curve.copy(readings = readings, forecast = emptyList())
        )
    }

    /**
     * S19b: S19 two minutes after the OK (the ack for 7 g, [CarbsAck]): the row is gone and the screen calm (no row, no
     * loop line), the number stays unlit while AAPS asks for carbs
     */
    private fun carbsOk(l: Locale): ShipFixtures.Screen {
        val s = carbsNeeded(l)
        // review F1: the OK dismissed AAPS's note, the loop posted it again a minute later; the chip does not count it
        return s.copy(name = "S19b", input = s.input.copy(carbsAck = CarbsAck.Ack(s.input.now - 2 * MIN, 7, setOfNotNull(s.input.lastCarbs?.at)), notes = listOf(carbsNote(l, s.input.now - MIN))))
    }

    /** S19c: the OK for 7 g ten minutes ago, AAPS now asks for 15 g (5 g or more above it): the row is back, with its OK */
    private fun carbsOkMore(l: Locale): ShipFixtures.Screen {
        val s = carbsNeeded(l)
        return s.copy(name = "S19c", input = s.input.copy(carbsReq = 15, carbsAck = CarbsAck.Ack(s.input.now - 10 * MIN, 7, setOfNotNull(s.input.lastCarbs?.at))))
    }

    /**
     * S19d: LOW 3,6 asking for 15 g (S3) with an OK given five minutes before for the same amount: the LOW row stays, with
     * Carbs eaten and no OK (a low is never acknowledged away)
     */
    private fun lowCarbsOk(l: Locale): ShipFixtures.Screen {
        val s = screens(l).getValue("03b_low_carbs_required")
        return s.copy(name = "S19d", input = s.input.copy(carbsAck = CarbsAck.Ack(s.input.now - 5 * MIN, 15, setOfNotNull(s.input.lastCarbs?.at))))
    }

    /** AAPS's in-app CARBS_REQUIRED note (NORMAL), as LoopPlugin posts it */
    private fun carbsNote(l: Locale, at: Long) =
        Note(NotificationId.CARBS_REQUIRED, NotificationLevel.NORMAL, if (l.language == "de") "7 g Kohlenhydrate in 15 Minuten nötig" else "7 g additional carbs required within 15 minutes", at)

    /** A temp target set by a scene with a long name (spec check 13: the caps captions wrap, never cut a §7 text) */
    private fun sceneTarget(l: Locale): ShipFixtures.Screen {
        val s = screens(l).getValue("07b_target_running")
        return s.copy(name = "S8s", input = s.input.copy(tt = s.input.tt?.copy(sceneName = "Nachmittagsspaziergang")))
    }

    private fun doubleTap() {
        compose.onNodeWithTag(CurveTags.PLOT).performTouchInput { doubleClick() }
    }

    private val dark = CalmPalette.Dark
    private val night = CalmPalette.Night
    private val light = CalmPalette.Light

    /** The form a design draws in one frame (A's ring, B's number zone, C's orbit) */
    private data class Forms(val ring: HaloRing? = null, val pane: GlassPane? = null, val orbit: OrbitRim? = null, val shared: Boolean? = null)

    /**
     * Review minor 3: the §7 frames Family has at 745 dp, German, font 1,3, now for A, B and C as well: pod not reached
     * said once (S12), loop paused with what the pump delivers (S13), URGENT banner + running bolus with Stop (S15), the
     * loop banner over a LOW with what the pump delivers (S16)
     */
    private fun germanSafetyFrames(de: Locale, s12: Forms, s13: Forms, s15: Forms, s16: Forms): List<Frame> {
        val all = screens(de)
        fun frame(name: String, s: ShipFixtures.Screen, f: Forms, expect: List<String>, once: List<String> = emptyList(), absent: List<String> = emptyList(), bannerText: Boolean = false) =
            Frame(
                name, s, dark, fontScale = 1.3f, lit = false, expect = expect, once = once, absent = absent, ring = f.ring, pane = f.pane, orbit = f.orbit,
                bannerText = bannerText, bannerWhole = bannerText, shared = f.shared
            )
        return listOf(
            frame("S12_de_f130_745", all.getValue("05e_pump_not_reached"), s12, expect = listOf("Pod: temp. Basal 1,40"), once = listOf("Pod nicht erreicht"), absent = listOf("Pod öffnen")),
            frame("S13_de_f130_745", all.getValue("05b_loop_paused"), s13, expect = listOf("Loop von dir pausiert bis 15:32", "Basal")),
            // R3: the missed-readings banner says it once (no AAPS "BZ-Werte fehlen" under "Keine Glukosewerte")
            frame("S15_de_f130_745_banner_bolus", bolusNoReadings(de), s15, expect = listOf("Keine Glukosewerte", "Stopp"), absent = listOf("BZ-Werte fehlen")),
            // the banner keeps its whole AAPS text in every design (review fix: Halo and Orbit cut it to one line; their LOW
            // now gives way to the shared alarm form, so the banner says as much as in Family)
            frame(
                "S16_de_f130_745_banner_loop_low", loopBannerLow(de), s16,
                // X1: the AAPS text without the repeated title ("Loop läuft nicht: …")
                expect = listOf("Loop läuft nicht", "Glukose tief", "KH gegessen", "Pumpe: temp. Basal 0,00", "TIEF", "Seit 16 min keine Loop-Entscheidung"),
                absent = listOf("Loop prüfen", "kein neuer SMB", "Loop läuft nicht:"),
                bannerText = true
            )
        )
    }

    @Test
    fun `776 dp English - S1 to S9 with S1 at 8 min, S1 at night and the white-digit variant`() {
        val en = Locale.ENGLISH
        val all = screens(en)
        val (s1a, s1aCurve) = s1a(en)
        run(
            en, listOf(
                Frame("S1_in_range", all.getValue("01_in_range"), dark, lit = true),
                Frame("S1a_reading_8min", s1a, dark, lit = false, curve = s1aCurve),
                Frame("S1n_in_range_night", all.getValue("01_in_range"), night, lit = true),
                Frame("S1w_variant_white_digits", all.getValue("01_in_range"), dark.copy(litDigits = dark.text), lit = true),
                Frame("S2_above_range", all.getValue("02_high_rising"), dark, lit = false),
                Frame("S3_low_carbs", all.getValue("03b_low_carbs_required"), dark, lit = false),
                Frame("S4_urgent_low_night", all.getValue("03_urgent_low_night"), night, lit = false),
                Frame("S5_no_glucose", all.getValue("04_no_glucose_20min"), dark, lit = false),
                Frame("S6_pod_fault", all.getValue("05_pod_fault"), dark, lit = false),
                Frame("S7_bolus_running", all.getValue("06c_bolus_running"), dark, lit = false),
                Frame("S8_tt_loop_not_running", s8(en), dark, lit = false),
                Frame("S8b_tt_running_loop_fine", all.getValue("07b_target_running"), dark, lit = true),
                Frame("S9_curve_12h", s9(en), dark, lit = true) {
                    doubleTap()
                    compose.mainClock.advanceTimeBy(500L)
                    compose.waitForIdle()
                },
                Frame("S9b_curve_12h_caption", s9(en), dark, lit = true) {
                    doubleTap()
                    compose.mainClock.advanceTimeBy(RANGE_LABEL_MS + 600L)
                    compose.waitForIdle()
                },
                // build panel M1: the 1603 panel's two must-fix states and loop paused, in the new look
                Frame("S11_bg_frozen", all.getValue("01q_bg_flat"), dark, lit = false, expect = listOf("FROZEN?", "Sensor readings look frozen")),
                // said once (QA of 1605): the banner says pod not reached, no row repeats it (Open pod = the Pod segment)
                Frame(
                    "S12_pod_not_reached", all.getValue("05e_pump_not_reached"), dark, lit = false,
                    expect = listOf("Pod: temp basal 1,40", "The loop cannot change it.", "Not reached"), once = listOf("Pod not reached"), absent = listOf("Open pod")
                ),
                Frame("S13_loop_paused", all.getValue("05b_loop_paused"), dark, lit = false, expect = listOf("Loop paused by you until 15:32", "Normal basal continues")),
                Frame("S18_no_data_45min", noData45(en), dark, lit = false, expect = listOf("NO DATA", "last reading", NO_VALUE), absent = listOf("7,1")),
                // the contact sheet's rows (COMPARE.png): the light palette, and "carbs needed" by day and at night
                Frame("S1l_in_range_light", all.getValue("01_in_range"), light, lit = true),
                Frame("S19_carbs_needed", carbsNeeded(en), dark, lit = false, expect = listOf("Carbs needed", "7\u00A0g", "Carbs eaten", "1 note"), okVerb = true),
                Frame("S19n_carbs_needed_night", carbsNeeded(en), night, lit = false, expect = listOf("Carbs needed"), okVerb = true),
                // the OK on Carbs needed (CarbsAck): after the OK the row is gone and the screen calm, the light stays out
                Frame("S19b_carbs_ok", carbsOk(en), dark, lit = false, absent = listOf("Carbs needed", "Carbs eaten", "1 note"), okVerb = false),
                Frame("S19c_carbs_ok_more", carbsOkMore(en), dark, lit = false, expect = listOf("Carbs needed", "15\u00A0g"), okVerb = true),
                Frame("S19d_low_carbs_no_ok", lowCarbsOk(en), dark, lit = false, expect = listOf("Glucose is low", "Carbs eaten"), okVerb = false)
            )
        )
    }

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `745 dp German font 1,3 - S10 (the pod fault, the tightest), S8 and S1`() {
        val de = Locale.GERMAN
        val all = screens(de)
        run(
            de, listOf(
                Frame("S10_de_f130_745", all.getValue("05_pod_fault"), dark, fontScale = 1.3f, lit = false, expect = listOf("Okklusion um 14:27."), bannerText = true, bannerWhole = true),
                Frame("S8_de_f130_745", s8(de), dark, fontScale = 1.3f, lit = false),
                Frame("S1_de_f130_745", all.getValue("01_in_range"), dark, fontScale = 1.3f, lit = true),
                Frame("S7_de_f130_745", all.getValue("06c_bolus_running"), dark, fontScale = 1.3f, lit = false),
                // build panel M1: frozen, pod not reached and paused at the tightest size
                Frame("S11_de_f130_745", all.getValue("01q_bg_flat"), dark, fontScale = 1.3f, lit = false, expect = listOf("FRAGLICH")),
                Frame("S12_de_f130_745", all.getValue("05e_pump_not_reached"), dark, fontScale = 1.3f, lit = false, once = listOf("Pod nicht erreicht"), absent = listOf("Pod öffnen")),
                Frame("S13_de_f130_745", all.getValue("05b_loop_paused"), dark, fontScale = 1.3f, lit = false),
                // RESULT.md "before a build": URGENT banner + LOW, URGENT banner + running bolus
                // said once (QA of 1605): the LOW row with KH gegessen keeps its slot under the pod-not-reached banner
                Frame(
                    "S14_de_f130_745_banner_low", lowNotReached(de), dark, fontScale = 1.3f, lit = false,
                    expect = listOf("Glukose tief", "Kohlenhydrate nötig", "KH gegessen", "Pod: temp. Basal 0,00"), once = listOf("Pod nicht erreicht"), absent = listOf("Pod öffnen")
                ),
                // R3: said once, no AAPS "BZ-Werte fehlen" under the title
                Frame("S15_de_f130_745_banner_bolus", bolusNoReadings(de), dark, fontScale = 1.3f, lit = false, expect = listOf("Keine Glukosewerte", "Stopp"), absent = listOf("BZ-Werte fehlen")),
                // said once (QA of 1605): the other banner kinds
                Frame(
                    "S16_de_f130_745_banner_loop_low", loopBannerLow(de), dark, fontScale = 1.3f, lit = false,
                    // X1: the AAPS text without the repeated title
                    expect = listOf("Loop läuft nicht", "Glukose tief", "KH gegessen", "Pumpe: temp. Basal 0,00", "Seit 16 min keine Loop-Entscheidung"),
                    absent = listOf("Loop prüfen", "kein neuer SMB", "Loop läuft nicht:"),
                    bannerText = true, bannerWhole = true
                ),
                Frame(
                    "S17_de_f130_745_banner_no_readings", noReadingsBanner(de), dark, fontScale = 1.3f, lit = false,
                    expect = listOf("Keine Glukosewerte", "Keine Glukose seit 20", "Juggluco öffnen", "Pumpe: temp. Basal 0,60"),
                    once = listOf("Der Loop reagiert nicht auf alte Werte"), absent = listOf("BZ-Werte fehlen")
                ),
                Frame("S8s_de_f130_745_scene_target", sceneTarget(de), dark, fontScale = 1.3f, lit = true, expect = listOf("Szene Nachmittagsspaziergang")),
                // the OK beside KH gegessen at the tightest size: both verbs whole, the OK at least 48 dp
                Frame("S19_de_f130_745", carbsNeeded(de), dark, fontScale = 1.3f, lit = false, expect = listOf("KH nötig", "7\u00A0g", "KH gegessen", "1 Meldung"), okVerb = true)
            )
        )
    }

    // ---------------------------------------------------------------- A "Halo" (the setting "Design" = Halo)

    @Test
    fun `A Halo - 776 dp English - the shape ladder, S1 at 8 min and at night`() {
        val en = Locale.ENGLISH
        val all = screens(en)
        val (s1a, s1aCurve) = s1a(en)
        run(
            en, listOf(
                Frame("S1_in_range", all.getValue("01_in_range"), dark, lit = true, ring = HaloRing.OPEN),
                Frame("S1a_reading_8min", s1a, dark, lit = false, curve = s1aCurve, ring = HaloRing.OPEN, expect = listOf("8 min ago")),
                Frame("S1n_in_range_night", all.getValue("01_in_range"), night, lit = true, ring = HaloRing.OPEN),
                Frame("S2_above_range", all.getValue("02_high_rising"), dark, lit = false, ring = HaloRing.OPEN, expect = listOf("HIGH")),
                Frame("S3_low_carbs", all.getValue("03b_low_carbs_required"), dark, lit = false, ring = HaloRing.CLOSED, expect = listOf("LOW", "Carbs eaten")),
                // review F3: the disc inside the closed 10 dp track at the dial's R 108
                Frame("S4_urgent_low_night", all.getValue("03_urgent_low_night"), night, lit = false, ring = HaloRing.FILLED, expect = listOf("URGENT LOW"), radius = 107.5f..108.5f),
                Frame("S5_no_glucose", all.getValue("04_no_glucose_20min"), dark, lit = false, ring = HaloRing.DASHED, expect = listOf("NO DATA", "last reading")),
                // review fix: from 30 min the old value goes (it drew 7,1 at full size, unstruck): "– –" in the dashed ring
                Frame("S18_no_data_45min", noData45(en), dark, lit = false, ring = HaloRing.DASHED, expect = listOf("NO DATA", "last reading", NO_VALUE), absent = listOf("7,1")),
                // the URGENT banner owns the top: the calm ring steps aside (R2.2)
                // distinct designs: the calm ring stays compact and unlit under the URGENT banner (A/SPEC: while R ≥ 72)
                Frame("S6_pod_fault", all.getValue("05_pod_fault"), dark, lit = false, ring = HaloRing.OPEN, expect = listOf("Pod fault")),
                Frame("S7_bolus_running", all.getValue("06c_bolus_running"), dark, lit = false, ring = HaloRing.OPEN, expect = listOf("Stop")),
                Frame("S8_tt_loop_not_running", s8(en), dark, lit = false, ring = HaloRing.OPEN, expect = listOf("Loop not running")),
                Frame("S11_bg_frozen", all.getValue("01q_bg_flat"), dark, lit = false, ring = HaloRing.DASHED, expect = listOf("FROZEN?", "Sensor readings look frozen")),
                Frame(
                    "S12_pod_not_reached", all.getValue("05e_pump_not_reached"), dark, lit = false, ring = HaloRing.OPEN,
                    expect = listOf("Pod: temp basal 1,40", "The loop cannot change it.", "Not reached"), once = listOf("Pod not reached"), absent = listOf("Open pod")
                ),
                Frame("S13_loop_paused", all.getValue("05b_loop_paused"), dark, lit = false, ring = HaloRing.OPEN, expect = listOf("Loop paused by you until 15:32", "Normal basal continues")),
                // the light palette (nit 7): the same shapes, no mint, no glow anywhere
                Frame("S1l_in_range_light", all.getValue("01_in_range"), light, lit = true, ring = HaloRing.OPEN),
                Frame("S3l_low_carbs_light", all.getValue("03b_low_carbs_required"), light, lit = false, ring = HaloRing.CLOSED, expect = listOf("LOW")),
                Frame("S5l_no_glucose_light", all.getValue("04_no_glucose_20min"), light, lit = false, ring = HaloRing.DASHED, expect = listOf("NO DATA")),
                Frame("S19_carbs_needed", carbsNeeded(en), dark, lit = false, ring = HaloRing.OPEN, expect = listOf("Carbs needed", "7\u00A0g", "Carbs eaten", "1 note"), okVerb = true),
                Frame("S19n_carbs_needed_night", carbsNeeded(en), night, lit = false, ring = HaloRing.OPEN, expect = listOf("Carbs needed"), okVerb = true),
                // the OK on Carbs needed (CarbsAck): after the OK the row is gone and the screen calm, the light stays out
                Frame("S19b_carbs_ok", carbsOk(en), dark, lit = false, ring = HaloRing.OPEN, absent = listOf("Carbs needed", "Carbs eaten", "1 note"), okVerb = false),
                Frame("S19c_carbs_ok_more", carbsOkMore(en), dark, lit = false, ring = HaloRing.OPEN, expect = listOf("Carbs needed", "15\u00A0g"), okVerb = true),
                Frame("S19d_low_carbs_no_ok", lowCarbsOk(en), dark, lit = false, ring = HaloRing.CLOSED, expect = listOf("Glucose is low", "Carbs eaten"), okVerb = false)
            ),
            device = HeroDevice.A_HALO, sub = "A", index = INDEX_A
        )
    }

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `A Halo - 745 dp German font 1,3 - the tightest frames`() {
        val de = Locale.GERMAN
        val all = screens(de)
        run(
            de, listOf(
                Frame("S10_de_f130_745", all.getValue("05_pod_fault"), dark, fontScale = 1.3f, lit = false, ring = null, expect = listOf("Okklusion um 14:27."), bannerText = true, bannerWhole = true),
                Frame("S1_de_f130_745", all.getValue("01_in_range"), dark, fontScale = 1.3f, lit = true, ring = HaloRing.OPEN),
                Frame("S3_de_f130_745", all.getValue("03b_low_carbs_required"), dark, fontScale = 1.3f, lit = false, ring = HaloRing.CLOSED, expect = listOf("TIEF", "KH gegessen")),
                // review F3: the disc inside the closed track; the full curve fits at its smallest, the track shrinks to R 101,5
                Frame("S4_de_f130_745", all.getValue("03_urgent_low_night"), night, fontScale = 1.3f, lit = false, ring = HaloRing.FILLED, expect = listOf("SEHR TIEF"), radius = 101.0f..102.0f),
                Frame("S5_de_f130_745", all.getValue("04_no_glucose_20min"), dark, fontScale = 1.3f, lit = false, ring = HaloRing.DASHED, expect = listOf("KEINE DATEN", "letzter Wert")),
                Frame("S7_de_f130_745", all.getValue("06c_bolus_running"), dark, fontScale = 1.3f, lit = false, ring = HaloRing.OPEN, expect = listOf("Stopp")),
                // the loop row (3 lines at 1,3) and the activity target leave too little room: the open ring gives way to
                // the bare number (R2.5, measured), the words and the alarm row keep their size
                Frame("S8_de_f130_745", s8(de), dark, fontScale = 1.3f, lit = false, ring = null, expect = listOf("Loop läuft nicht", "kein neuer SMB")),
                Frame("S11_de_f130_745", all.getValue("01q_bg_flat"), dark, fontScale = 1.3f, lit = false, ring = HaloRing.DASHED, expect = listOf("FRAGLICH")),
                // URGENT banner + LOW (review fix): the closed ring would draw its digits smaller than Family's, so the shared
                // alarm form (Family's LOW tile) takes its place, at Family's size
                Frame(
                    "S14_de_f130_745_banner_low", lowNotReached(de), dark, fontScale = 1.3f, lit = false, ring = null, shared = true,
                    expect = listOf("TIEF", "Glukose tief", "KH gegessen", "Pod: temp. Basal 0,00"), once = listOf("Pod nicht erreicht"), absent = listOf("Pod öffnen")
                ),
                // URGENT banner + stale at 1,3 / 745: not even the dashed ring at the floor leaves room for the curve's
                // summary, so it gives way (its last step): the struck grey number, KEINE DATEN beside the last reading
                // (as Family; §7 stale never looks fresh)
                Frame(
                    "S17_de_f130_745_banner_no_readings", noReadingsBanner(de), dark, fontScale = 1.3f, lit = false, ring = null,
                    expect = listOf("Keine Glukosewerte", "Keine Glukose seit 20", "Juggluco öffnen", "Pumpe: temp. Basal 0,60"),
                    once = listOf("Der Loop reagiert nicht auf alte Werte"), absent = listOf("BZ-Werte fehlen")
                ),
                Frame("S8s_de_f130_745_scene_target", sceneTarget(de), dark, fontScale = 1.3f, lit = true, ring = HaloRing.OPEN, expect = listOf("Szene Nachmittagsspaziergang")),
                // the OK beside KH gegessen at the tightest size: both verbs whole, the OK at least 48 dp
                Frame("S19_de_f130_745", carbsNeeded(de), dark, fontScale = 1.3f, lit = false, ring = HaloRing.OPEN, expect = listOf("KH nötig", "7\u00A0g", "KH gegessen", "1 Meldung"), okVerb = true)
            ) + germanSafetyFrames(
                de, s12 = Forms(ring = HaloRing.OPEN), s13 = Forms(), s15 = Forms(ring = HaloRing.DASHED), s16 = Forms(shared = true)
            ),
            device = HeroDevice.A_HALO, sub = "A", index = INDEX_A
        )
    }

    // ---------------------------------------------------------------- B "Glass" (the setting "Design" = Glass)

    @Test
    fun `B Glass - 776 dp English - the pane's forms, S1 at 8 min and at night, the 12 h curve`() {
        val en = Locale.ENGLISH
        val all = screens(en)
        val (s1a, s1aCurve) = s1a(en)
        run(
            en, listOf(
                Frame("S1_in_range", all.getValue("01_in_range"), dark, lit = true, pane = GlassPane.CALM),
                Frame("S1a_reading_8min", s1a, dark, lit = false, curve = s1aCurve, pane = GlassPane.CALM, expect = listOf("8 min ago")),
                Frame("S1n_in_range_night", all.getValue("01_in_range"), night, lit = true, pane = GlassPane.CALM),
                Frame("S2_above_range", all.getValue("02_high_rising"), dark, lit = false, pane = GlassPane.CALM, expect = listOf("HIGH")),
                Frame("S3_low_carbs", all.getValue("03b_low_carbs_required"), dark, lit = false, pane = GlassPane.LOW, expect = listOf("LOW", "Carbs eaten")),
                Frame("S4_urgent_low_night", all.getValue("03_urgent_low_night"), night, lit = false, pane = GlassPane.URGENT, expect = listOf("URGENT LOW")),
                Frame("S5_no_glucose", all.getValue("04_no_glucose_20min"), dark, lit = false, pane = GlassPane.STALE, expect = listOf("NO DATA", "last reading")),
                Frame("S18_no_data_45min", noData45(en), dark, lit = false, pane = GlassPane.STALE, expect = listOf("NO DATA", "last reading", NO_VALUE), absent = listOf("7,1")),
                // distinct designs: the read card stays under the URGENT banner (compact, unlit), the banner's text first
                Frame("S6_pod_fault", all.getValue("05_pod_fault"), dark, lit = false, pane = GlassPane.CALM, expect = listOf("Pod fault"), bannerText = true),
                // a running bolus is a normal event: the pane stays (B/SPEC O5)
                Frame("S7_bolus_running", all.getValue("06c_bolus_running"), dark, lit = false, pane = GlassPane.CALM, expect = listOf("Stop")),
                // loop not running (a red row): the card stays, unlit; the loop line sits inside it (spec check 10)
                Frame("S8_tt_loop_not_running", s8(en), dark, lit = false, pane = GlassPane.CALM, expect = listOf("Loop not running")),
                Frame("S8b_tt_running_loop_fine", all.getValue("07b_target_running"), dark, lit = true, pane = GlassPane.CALM),
                Frame("S9_curve_12h", s9(en), dark, lit = true, pane = GlassPane.CALM) {
                    doubleTap()
                    compose.mainClock.advanceTimeBy(500L)
                    compose.waitForIdle()
                },
                Frame("S9b_curve_12h_caption", s9(en), dark, lit = true, pane = GlassPane.CALM) {
                    doubleTap()
                    compose.mainClock.advanceTimeBy(RANGE_LABEL_MS + 600L)
                    compose.waitForIdle()
                },
                Frame("S11_bg_frozen", all.getValue("01q_bg_flat"), dark, lit = false, pane = GlassPane.STALE, expect = listOf("FROZEN?", "Sensor readings look frozen")),
                Frame(
                    "S12_pod_not_reached", all.getValue("05e_pump_not_reached"), dark, lit = false, pane = GlassPane.CALM,
                    expect = listOf("Pod: temp basal 1,40", "The loop cannot change it.", "Not reached"), once = listOf("Pod not reached"), absent = listOf("Open pod")
                ),
                Frame("S13_loop_paused", all.getValue("05b_loop_paused"), dark, lit = false, pane = GlassPane.CALM, expect = listOf("Loop paused by you until 15:32", "Normal basal continues")),
                // the light palette (nit 7): the plain surface instead of glass, no mint, no bloom, no aurora
                Frame("S1l_in_range_light", all.getValue("01_in_range"), light, lit = true, pane = GlassPane.CALM),
                Frame("S3l_low_carbs_light", all.getValue("03b_low_carbs_required"), light, lit = false, pane = GlassPane.LOW, expect = listOf("LOW")),
                Frame("S5l_no_glucose_light", all.getValue("04_no_glucose_20min"), light, lit = false, pane = GlassPane.STALE, expect = listOf("NO DATA")),
                Frame("S19_carbs_needed", carbsNeeded(en), dark, lit = false, pane = GlassPane.CALM, expect = listOf("Carbs needed", "7\u00A0g", "Carbs eaten", "1 note"), okVerb = true),
                Frame("S19n_carbs_needed_night", carbsNeeded(en), night, lit = false, pane = GlassPane.CALM, expect = listOf("Carbs needed"), okVerb = true),
                // the OK on Carbs needed (CarbsAck): after the OK the row is gone and the screen calm, the light stays out
                Frame("S19b_carbs_ok", carbsOk(en), dark, lit = false, pane = GlassPane.CALM, absent = listOf("Carbs needed", "Carbs eaten", "1 note"), okVerb = false),
                Frame("S19c_carbs_ok_more", carbsOkMore(en), dark, lit = false, pane = GlassPane.CALM, expect = listOf("Carbs needed", "15\u00A0g"), okVerb = true),
                Frame("S19d_low_carbs_no_ok", lowCarbsOk(en), dark, lit = false, pane = GlassPane.LOW, expect = listOf("Glucose is low", "Carbs eaten"), okVerb = false)
            ),
            device = HeroDevice.B_CARD, sub = "B", index = INDEX_B
        )
    }

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `B Glass - 745 dp German font 1,3 - the tightest frames`() {
        val de = Locale.GERMAN
        val all = screens(de)
        run(
            de, listOf(
                Frame("S10_de_f130_745", all.getValue("05_pod_fault"), dark, fontScale = 1.3f, lit = false, pane = GlassPane.CALM, expect = listOf("Okklusion um 14:27."), bannerText = true, bannerWhole = true),
                Frame("S1_de_f130_745", all.getValue("01_in_range"), dark, fontScale = 1.3f, lit = true, pane = GlassPane.CALM),
                Frame("S3_de_f130_745", all.getValue("03b_low_carbs_required"), dark, fontScale = 1.3f, lit = false, pane = GlassPane.LOW, expect = listOf("TIEF", "KH gegessen")),
                Frame("S4_de_f130_745", all.getValue("03_urgent_low_night"), night, fontScale = 1.3f, lit = false, pane = GlassPane.URGENT, expect = listOf("SEHR TIEF")),
                Frame("S5_de_f130_745", all.getValue("04_no_glucose_20min"), dark, fontScale = 1.3f, lit = false, pane = GlassPane.STALE, expect = listOf("KEINE DATEN", "letzter Wert")),
                Frame("S7_de_f130_745", all.getValue("06c_bolus_running"), dark, fontScale = 1.3f, lit = false, pane = GlassPane.CALM, expect = listOf("Stopp")),
                Frame("S8_de_f130_745", s8(de), dark, fontScale = 1.3f, lit = false, pane = GlassPane.CALM, expect = listOf("Loop läuft nicht", "kein neuer SMB")),
                Frame("S11_de_f130_745", all.getValue("01q_bg_flat"), dark, fontScale = 1.3f, lit = false, pane = GlassPane.STALE, expect = listOf("FRAGLICH")),
                // URGENT banner + LOW: the LOW tile is the safety shape and stays under the banner
                Frame(
                    "S14_de_f130_745_banner_low", lowNotReached(de), dark, fontScale = 1.3f, lit = false, pane = GlassPane.LOW,
                    expect = listOf("TIEF", "Glukose tief", "KH gegessen", "Pod: temp. Basal 0,00"), once = listOf("Pod nicht erreicht"), absent = listOf("Pod öffnen")
                ),
                // spec check 11: URGENT banner + no readings: the grey card yields to the banner's text first (it shrinks,
                // the curve becomes its summary), KEINE DATEN with the last reading inside it (§7: never fresh)
                Frame(
                    "S17_de_f130_745_banner_no_readings", noReadingsBanner(de), dark, fontScale = 1.3f, lit = false, pane = GlassPane.STALE,
                    expect = listOf("Keine Glukosewerte", "Keine Glukose seit 20", "Juggluco öffnen", "Pumpe: temp. Basal 0,60", "KEINE DATEN"),
                    once = listOf("Der Loop reagiert nicht auf alte Werte"), absent = listOf("BZ-Werte fehlen")
                ),
                Frame("S8s_de_f130_745_scene_target", sceneTarget(de), dark, fontScale = 1.3f, lit = true, pane = GlassPane.CALM, expect = listOf("Szene Nachmittagsspaziergang")),
                // the OK beside KH gegessen at the tightest size: both verbs whole, the OK at least 48 dp
                Frame("S19_de_f130_745", carbsNeeded(de), dark, fontScale = 1.3f, lit = false, pane = GlassPane.CALM, expect = listOf("KH nötig", "7\u00A0g", "KH gegessen", "1 Meldung"), okVerb = true)
            ) + germanSafetyFrames(
                de, s12 = Forms(pane = GlassPane.CALM), s13 = Forms(pane = GlassPane.CALM), s15 = Forms(pane = GlassPane.STALE), s16 = Forms(pane = GlassPane.LOW)
            ),
            device = HeroDevice.B_CARD, sub = "B", index = INDEX_B
        )
    }

    // ---------------------------------------------------------------- C "Orbit" (the setting "Design" = Orbit)

    @Test
    fun `C Orbit - 776 dp English - the shape ladder, S1 at 8 min and at night, the 12 h curve`() {
        val en = Locale.ENGLISH
        val all = screens(en)
        val (s1a, s1aCurve) = s1a(en)
        run(
            en, listOf(
                // review M2: the orbit is D 168 at 7,1, with its age, at 14,0 with HIGH and in LOW (never a gauge that swells)
                Frame("S1_in_range", all.getValue("01_in_range"), dark, lit = true, orbit = OrbitRim.OPEN, radius = 105.5f..106.5f),
                Frame("S1a_reading_8min", s1a, dark, lit = false, curve = s1aCurve, orbit = OrbitRim.OPEN, expect = listOf("8\u00A0min ago"), radius = 105.5f..106.5f),
                Frame("S1n_in_range_night", all.getValue("01_in_range"), night, lit = true, orbit = OrbitRim.OPEN),
                Frame("S2_above_range", all.getValue("02_high_rising"), dark, lit = false, orbit = OrbitRim.OPEN, expect = listOf("HIGH"), radius = 105.5f..106.5f),
                Frame("S3_low_carbs", all.getValue("03b_low_carbs_required"), dark, lit = false, orbit = OrbitRim.CLOSED, expect = listOf("LOW", "Carbs eaten"), radius = 105.5f..106.5f),
                Frame("S4_urgent_low_night", all.getValue("03_urgent_low_night"), night, lit = false, orbit = OrbitRim.FILLED, expect = listOf("URGENT LOW"), radius = 103.5f..104.5f),
                Frame("S5_no_glucose", all.getValue("04_no_glucose_20min"), dark, lit = false, orbit = OrbitRim.DASHED, expect = listOf("NO DATA", "last reading")),
                Frame("S18_no_data_45min", noData45(en), dark, lit = false, orbit = OrbitRim.DASHED, expect = listOf("NO DATA", "last reading", NO_VALUE), absent = listOf("7,1")),
                // the URGENT banner owns the top: the calm orbit goes dark (the light off, still open)
                Frame("S6_pod_fault", all.getValue("05_pod_fault"), dark, lit = false, orbit = OrbitRim.DARK, expect = listOf("Pod fault")),
                Frame("S7_bolus_running", all.getValue("06c_bolus_running"), dark, lit = false, orbit = OrbitRim.OPEN, expect = listOf("Stop")),
                // loop not running: the calm orbit stays, unlit (no highlight, no glow: the row has the focus)
                Frame("S8_tt_loop_not_running", s8(en), dark, lit = false, orbit = OrbitRim.OPEN, expect = listOf("Loop not running")),
                Frame("S8b_tt_running_loop_fine", all.getValue("07b_target_running"), dark, lit = true, orbit = OrbitRim.OPEN),
                Frame("S9_curve_12h", s9(en), dark, lit = true, orbit = OrbitRim.OPEN) {
                    doubleTap()
                    compose.mainClock.advanceTimeBy(500L)
                    compose.waitForIdle()
                },
                Frame("S9b_curve_12h_caption", s9(en), dark, lit = true, orbit = OrbitRim.OPEN) {
                    doubleTap()
                    compose.mainClock.advanceTimeBy(RANGE_LABEL_MS + 600L)
                    compose.waitForIdle()
                },
                Frame("S11_bg_frozen", all.getValue("01q_bg_flat"), dark, lit = false, orbit = OrbitRim.DASHED, expect = listOf("FROZEN?", "Sensor readings look frozen")),
                Frame(
                    "S12_pod_not_reached", all.getValue("05e_pump_not_reached"), dark, lit = false, orbit = OrbitRim.DARK,
                    expect = listOf("Pod: temp basal 1,40", "The loop cannot change it.", "Not reached"), once = listOf("Pod not reached"), absent = listOf("Open pod")
                ),
                Frame("S13_loop_paused", all.getValue("05b_loop_paused"), dark, lit = false, orbit = OrbitRim.OPEN, expect = listOf("Loop paused by you until 15:32", "Normal basal continues")),
                // the light palette (nit 7): the rim in the palette's ink, no highlight, no corona, no mint
                Frame("S1l_in_range_light", all.getValue("01_in_range"), light, lit = true, orbit = OrbitRim.OPEN),
                Frame("S3l_low_carbs_light", all.getValue("03b_low_carbs_required"), light, lit = false, orbit = OrbitRim.CLOSED, expect = listOf("LOW")),
                Frame("S5l_no_glucose_light", all.getValue("04_no_glucose_20min"), light, lit = false, orbit = OrbitRim.DASHED, expect = listOf("NO DATA")),
                Frame("S19_carbs_needed", carbsNeeded(en), dark, lit = false, orbit = OrbitRim.OPEN, expect = listOf("Carbs needed", "7\u00A0g", "Carbs eaten", "1 note"), okVerb = true),
                Frame("S19n_carbs_needed_night", carbsNeeded(en), night, lit = false, orbit = OrbitRim.OPEN, expect = listOf("Carbs needed"), okVerb = true),
                // the OK on Carbs needed (CarbsAck): after the OK the row is gone and the screen calm, the light stays out
                Frame("S19b_carbs_ok", carbsOk(en), dark, lit = false, orbit = OrbitRim.OPEN, absent = listOf("Carbs needed", "Carbs eaten", "1 note"), okVerb = false),
                Frame("S19c_carbs_ok_more", carbsOkMore(en), dark, lit = false, orbit = OrbitRim.OPEN, expect = listOf("Carbs needed", "15\u00A0g"), okVerb = true),
                Frame("S19d_low_carbs_no_ok", lowCarbsOk(en), dark, lit = false, orbit = OrbitRim.CLOSED, expect = listOf("Glucose is low", "Carbs eaten"), okVerb = false)
            ),
            device = HeroDevice.C_ORBIT, sub = "C", index = INDEX_C
        )
    }

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `C Orbit - 745 dp German font 1,3 - the tightest frames`() {
        val de = Locale.GERMAN
        val all = screens(de)
        run(
            de, listOf(
                // C/SPEC S10: banner, pod row and facts at 1,3 leave too little room: the dark orbit gives way to the
                // compact number (fit step 3), and the room it leaves goes back to the banner, which keeps all its texts
                // (review fix: "Okklusion um 14:27." was composed but not placed)
                Frame("S10_de_f130_745", all.getValue("05_pod_fault"), dark, fontScale = 1.3f, lit = false, orbit = null, expect = listOf("Okklusion um 14:27."), bannerText = true, bannerWhole = true),
                Frame("S1_de_f130_745", all.getValue("01_in_range"), dark, fontScale = 1.3f, lit = true, orbit = OrbitRim.OPEN),
                Frame("S3_de_f130_745", all.getValue("03b_low_carbs_required"), dark, fontScale = 1.3f, lit = false, orbit = OrbitRim.CLOSED, expect = listOf("TIEF", "KH gegessen")),
                // distinct designs: row 1 one line (48 dp, was 63,5), the full curve fits at 113 dp, the disc R 77,5 (was 80)
                Frame("S4_de_f130_745", all.getValue("03_urgent_low_night"), night, fontScale = 1.3f, lit = false, orbit = OrbitRim.FILLED, expect = listOf("SEHR TIEF"), radius = 102.0f..103.0f),
                Frame("S5_de_f130_745", all.getValue("04_no_glucose_20min"), dark, fontScale = 1.3f, lit = false, orbit = OrbitRim.DASHED, expect = listOf("KEINE DATEN", "letzter Wert")),
                Frame("S7_de_f130_745", all.getValue("06c_bolus_running"), dark, fontScale = 1.3f, lit = false, orbit = OrbitRim.OPEN, expect = listOf("Stopp")),
                // the 3-line loop row and the activity target leave too little room: the calm orbit gives way (fit step 3)
                Frame("S8_de_f130_745", s8(de), dark, fontScale = 1.3f, lit = false, orbit = null, expect = listOf("Loop läuft nicht", "kein neuer SMB")),
                Frame("S11_de_f130_745", all.getValue("01q_bg_flat"), dark, fontScale = 1.3f, lit = false, orbit = OrbitRim.DASHED, expect = listOf("FRAGLICH")),
                // URGENT banner + LOW (review fix): the closed lens would draw its digits smaller than Family's, so the shared
                // alarm form (Family's LOW tile) takes its place, at Family's size
                Frame(
                    "S14_de_f130_745_banner_low", lowNotReached(de), dark, fontScale = 1.3f, lit = false, orbit = null, shared = true,
                    expect = listOf("TIEF", "Glukose tief", "KH gegessen", "Pod: temp. Basal 0,00"), once = listOf("Pod nicht erreicht"), absent = listOf("Pod öffnen")
                ),
                // URGENT banner + no readings at 1,3 / 745: the dashed orbit gives way before the curve's summary line would
                // (C/SPEC fit order): the struck grey number, KEINE DATEN beside the last reading (§7: never fresh)
                Frame(
                    "S17_de_f130_745_banner_no_readings", noReadingsBanner(de), dark, fontScale = 1.3f, lit = false, orbit = null,
                    expect = listOf("Keine Glukosewerte", "Keine Glukose seit 20", "Juggluco öffnen", "Pumpe: temp. Basal 0,60", "KEINE DATEN"),
                    once = listOf("Der Loop reagiert nicht auf alte Werte"), absent = listOf("BZ-Werte fehlen")
                ),
                Frame("S8s_de_f130_745_scene_target", sceneTarget(de), dark, fontScale = 1.3f, lit = true, orbit = OrbitRim.OPEN, expect = listOf("Szene Nachmittagsspaziergang")),
                // the OK beside KH gegessen at the tightest size: both verbs whole, the OK at least 48 dp
                // the two verbs (OK, KH gegessen) under the row's text at 1,3 leave too little room: the calm orbit gives way to
                // the compact number (fit step 3, as in S8 and S13), the row and both verbs keep their size
                Frame("S19_de_f130_745", carbsNeeded(de), dark, fontScale = 1.3f, lit = false, orbit = null, expect = listOf("KH nötig", "7\u00A0g", "KH gegessen", "1 Meldung"), okVerb = true)
            ) + germanSafetyFrames(
                de, s12 = Forms(orbit = OrbitRim.DARK), s13 = Forms(), s15 = Forms(orbit = OrbitRim.DASHED), s16 = Forms(shared = true)
            ),
            device = HeroDevice.C_ORBIT, sub = "C", index = INDEX_C
        )
    }

    // ---------------------------------------------------------------- the README hero (docs/kusi/showcase)

    /**
     * S1 at the README showcase's moment (docs/kusi/showcase/README.md, "The synthetic story"), the one the widget and the
     * watch faces show (ShowcaseRenderTest S1, WatchfaceRenderHarness show_s1), so the hero's three devices agree: Thursday
     * 26 Nov 2026 14:27, 6,4 steady, +0,1, read 1 min ago, loop 1 min ago, IOB 1,25 U, COB 12 g. The 3 h history is the
     * watch's (5 min apart: a lunch bump to 8,1, back to 6,4) as 1-min readings, the lunch's carbs and bolus where its
     * rise starts; the rest is S1 (`01_in_range`).
     */
    private fun showcaseS1(l: Locale): ShipFixtures.Screen {
        val s = screens(l).getValue("01_in_range")
        val now = Calendar.getInstance(CalmFixtures.ZONE).apply { clear(); set(2026, Calendar.NOVEMBER, 26, 14, 27, 0) }.timeInMillis
        val mgdl = app.aaps.core.data.configuration.Constants.MMOLL_TO_MGDL
        // WatchfaceRenderHarness.showCalm (wear tests): oldest first, 5 min apart, the last one read 1 min ago
        val watch = listOf(
            5.7, 5.8, 5.8, 5.7, 5.6, 5.6, 5.7, 5.8, 5.8, 5.9, 5.9, 6.0,
            6.2, 6.6, 7.1, 7.6, 7.9, 8.1, 8.0, 7.8, 7.5, 7.2, 6.9, 6.6,
            6.4, 6.3, 6.2, 6.1, 6.1, 6.0, 6.0, 6.1, 6.2, 6.3, 6.3, 6.4
        )
        val readings = ShipFixtures.oneMin(now, 180, seed = 11, end = 6.4) { m ->
            val x = (watch.size - 1 - (m - 1) / 5.0).coerceIn(0.0, watch.size - 1.0)
            val i = x.toInt().coerceAtMost(watch.size - 2)
            watch[i] + (watch[i + 1] - watch[i]) * (x - i)
        }
        val forecast = (0..7).map { k -> CurvePoint(now - MIN + k * 5 * MIN, (6.4 - 0.04 * k) * mgdl) }
        val boluses = listOf(CurveMark(now - 122 * MIN, 4.2), CurveMark(now - 42 * MIN, 1.0))
        val smbs = listOf(CurveMark(now - 105 * MIN, 0.3), CurveMark(now - 98 * MIN, 0.4), CurveMark(now - 25 * MIN, 0.2))
        return s.copy(
            name = "showcase_s1",
            input = s.input.copy(
                now = now, bgMgdl = 6.4 * mgdl, bgTimestamp = now - MIN, lastLoopRun = now - MIN, cob = 12.0, lastBolus = LastBolus(1.0, now - 42 * MIN)
            ),
            curve = CurveData(now, readings, forecast, boluses, smbs, listOf(CurveMark(now - 125 * MIN, 50.0)))
        )
    }

    /**
     * The README hero's Calm home: Halo at the showcase moment, beside the home widget and the Halo watch face of the same
     * moment. Like the other showcase renders it runs only when KUSI_SHOWCASE_OUT names a folder, and writes
     * `calm_halo_s1_en.png` there.
     */
    @Test
    fun `README hero - A Halo - S1 at the showcase moment, 6,4 at 1427`() {
        val out = System.getenv("KUSI_SHOWCASE_OUT")?.takeIf { it.isNotBlank() }?.let { File(it).apply { mkdirs() } }
        assumeTrue("KUSI_SHOWCASE_OUT not set: the showcase render is skipped", out != null)
        val en = Locale.ENGLISH
        run(
            en, listOf(
                Frame(
                    "calm_halo_s1_en", showcaseS1(en), dark, lit = true, ring = HaloRing.OPEN,
                    expect = listOf("6,4", "1,25", "12\u00A0g"), absent = listOf("7,1")
                )
            ),
            device = HeroDevice.A_HALO, index = INDEX_SHOWCASE, root = out
        )
    }

    companion object {

        private const val MIN = 60_000L

        /** KUSI_SHOWCASE_OUT/INDEX.md: the README hero's Calm home */
        val INDEX_SHOWCASE = """
            |# Calm home for the README hero (docs/kusi/showcase)
            |
            || File | State | Light |
            ||---|---|---|
            || `calm_halo_s1_en.png` | A "Halo", S1 at the showcase moment, Thu 26 Nov 2026 14:27: 6,4 steady, +0,1, 1 min, loop 1 min, IOB 1,25 U, COB 12 g, the watch's 3 h history | lit |
            |""".trimMargin()

        /** C: a rim brighter than the field inside it by more than this (max channel, 0–255) is drawn */
        private const val ORBIT_DRAWN = 12

        /** renders/redesign/C/INDEX.md: C "Orbit", file → state */
        val INDEX_C = """
            |# Calm home, design "Orbit" (C) renders (29 Nov 2026)
            |
            |The setting Calm home → Design = Orbit (`kusi_calm_home_design` = `orbit`; Family stays the default). Distinct designs,
            |step 2 (private design record): the owner's Orbit watch face on the phone. A space field
            |(`#05060A`, by day a faint glow behind the digits) and a lens: a dark disc R 106 around the 84 dp / 300 number with a
            |1,5 dp rim base, open from 3 to 6 o'clock (white 34 % → 10 % → 0). Editorial type: the thin numerals (−3 %), a 30 dp
            |arrow with a 2,2 dp stroke, the words in tracked caps (11 sp, +8 %). The 3 h curve runs full bleed without a frame
            |(180 dp at most): faint band lines edge to edge, a neutral area under the trace, the orbit now-dot (a ring around the
            |dot); its marks and labels stay inside the gutter. Facts are one quiet strip under a full-bleed hairline (the value
            |17 sp and its caps caption on one baseline). Insulin and Target are outline pills (radius 28) with a 28 dp sphere well
            |for the icon; the chips and the capsule are outlines too. Only while lit (`CalmLight`, unchanged): the highlight where
            |light catches the rim at 10:30 (2,6 dp, 62 %, 30 % at night), the mint moon at 225°, the corona behind the digits
            |(144 × 104 dp), the pale-mint digits and their glow. Unlit, the lens, the rim base and a grey socket at 225° stay, so
            |Orbit stays Orbit. Robolectric renders of `CalmRedesignRenderTest` from the ship fixtures, synthetic data only.
            |
            |The shape ladder (never colour alone, DESIGN_AND_PLAN §7): calm is **open**; **LOW closes** the rim (an even 3 dp
            |vermilion circle, a 6 % tint, the LOW pill); **URGENT LOW fills** the lens (a deep-red disc R 104, a 2 dp vermilion
            |edge, the white 84 dp number with its arrow beside it, the inverted URGENT LOW pill); **stale, no data and frozen
            |dash** the rim (1,5 dp, 3/5, grey; the grey 60 dp / 400 number, struck when old). Under an URGENT banner the calm lens
            |goes **dark** (compact R 82: the rim base and the socket, no light) and yields to the banner's text first; with no room,
            |the compact form (number and arrow on one line). LOW, URGENT LOW and the dashed rim keep their shapes. The digits'
            |weight follows the state (spec check 9): Light while calm, 400 above range and when old, 500 when HIGH, the alarm
            |weight in LOW and URGENT LOW.
            |
            || File | State (brief) | Orbit | Light |
            ||---|---|---|---|
            || `S1_in_range.png` | S1: in range 7,1 steady, 1 min (ship `01_in_range`) | open, highlight at 10:30 | lit |
            || `S1a_reading_8min.png` | S1 with the reading 8 min old: "8 min ago" under the arrow inside the orbit (P2), highlight, glow and corona out | open | unlit (age) |
            || `S1n_in_range_night.png` | S1 at night: highlight 30 %, corona 5 %, no field glow | open, highlight | lit |
            || `S2_above_range.png` | S2: 14,0 rising, amber digits, ↑ and the HIGH pill under them (ship `02_high_rising`) | open | unlit |
            || `S3_low_carbs.png` | S3: LOW 3,6, 15 g carbs needed, Insulin locked (ship `03b`) | closed | unlit |
            || `S4_urgent_low_night.png` | S4: URGENT LOW 2,9 at 03:12, night palette (ship `03_urgent_low_night`) | filled | unlit |
            || `S5_no_glucose.png` | S5: no glucose for 20 min, struck grey number, NO DATA and "last reading 14:12" inside (ship `04`) | dashed | unlit |
            || `S6_pod_fault.png` | S6: pod fault, the URGENT banner owns the top (ship `05_pod_fault`) | dark | unlit |
            || `S7_bolus_running.png` | S7: bolus running with Stop (ship `06c`) | open | unlit |
            || `S8_tt_loop_not_running.png` | S8: temp target + loop not running 16 min (ship `07c` without the profile switch): the orbit stays, unlit | open | unlit |
            || `S8b_tt_running_loop_fine.png` | Temp target running, loop fine (ship `07b`) | open, highlight | lit |
            || `S9_curve_12h.png` | S9: 0,5 s after a double tap on the curve: the 12 h chip | open, highlight | lit |
            || `S9b_curve_12h_caption.png` | S9b: the chip has faded, the settled "12 h" caption under the plot | open, highlight | lit |
            || `S11_bg_frozen.png` | BG frozen (ship `01q_bg_flat`): grey number, FROZEN? inside | dashed | unlit |
            || `S12_pod_not_reached.png` | Pod not reached in the banner, said once (ship `05e`) | dark | unlit |
            || `S13_loop_paused.png` | Loop paused by you (ship `05b`) | open | unlit |
            || `S18_no_data_45min.png` | No glucose for 45 min: "– –", NO DATA and "last reading 13:47" inside, never the old value (review fix) | dashed | unlit |
            || `S1l_in_range_light.png` | S1 in the light palette: the rim and the highlight in the palette's ink, the light moon, no corona | open, highlight | lit |
            || `S3l_low_carbs_light.png` | S3 in the light palette | closed | unlit |
            || `S5l_no_glucose_light.png` | S5 in the light palette | dashed | unlit |
            || `S10_de_f130_745.png` | S10: S6 in German at font 1,3 and 745 dp, the tightest frame: the dark orbit yields to the banner's AAPS text and gives way to the compact 8,4 (C/SPEC S10); the banner keeps all its texts, "Okklusion um 14:27." included (review fix, checked) | none (compact, fit) | unlit |
            || `S1_de_f130_745.png` | S1 in German at font 1,3 and 745 dp | open, highlight | lit |
            || `S3_de_f130_745.png` | S3 in German at font 1,3 and 745 dp | closed | unlit |
            || `S4_de_f130_745.png` | S4 in German at font 1,3 and 745 dp, night | filled | unlit |
            || `S5_de_f130_745.png` | S5 in German at font 1,3 and 745 dp: the dashed orbit drawn smaller as a whole | dashed | unlit |
            || `S7_de_f130_745.png` | S7 in German at font 1,3 and 745 dp (Stop at 48 dp) | open | unlit |
            || `S8_de_f130_745.png` | S8 in German at font 1,3 and 745 dp: the 3-line loop row and the activity target leave too little room, the calm orbit gives way (fit step 3) | none (compact, fit) | unlit |
            || `S11_de_f130_745.png` | BG frozen in German at font 1,3 and 745 dp ("FRAGLICH") | dashed | unlit |
            || `S14_de_f130_745_banner_low.png` | URGENT banner + LOW: the closed lens would draw its digits smaller than Family's, so the shared alarm form (Family's LOW tile, at Family's size) takes its place; the LOW row with KH gegessen | shared (LOW tile) | unlit |
            || `S17_de_f130_745_banner_no_readings.png` | URGENT banner + no readings at 1,3 / 745: the dashed orbit gives way before the curve's summary line would; the struck grey number, KEINE DATEN beside "letzter Wert 14:12" (as Family) | none (compact, fit) | unlit |
            || `S12_de_f130_745.png` | Pod not reached in German at 1,3 / 745: "Pod nicht erreicht" once with what the pod runs, no "Pod öffnen" row | dark | unlit |
            || `S13_de_f130_745.png` | Loop paused in German at 1,3 / 745: "Loop von dir pausiert bis 15:32" with what the pump delivers; the 3-line row leaves too little room, the lens gives way to the compact form (fit) | none (compact, fit) | unlit |
            || `S15_de_f130_745_banner_bolus.png` | URGENT banner + running bolus in German at 1,3 / 745: "Keine Glukosewerte" said once (R3: AAPS's "BZ-Werte fehlen" is not repeated under it), Stopp at 48 dp | dashed | unlit |
            || `S16_de_f130_745_banner_loop_low.png` | "Loop läuft nicht" in the banner during the LOW: the shared alarm form (Family's LOW tile) in place of the lens, so the banner keeps its whole AAPS text without the repeated title (X1: "Seit 16 min keine Loop-Entscheidung, obwohl BZ-Werte ankommen"), as in Family (checked); the LOW row keeps its slot with what the pump delivers | shared (LOW tile) | unlit |
            || `S19_carbs_needed.png` | S19: in range 5,0 falling, AAPS asks for 7 g; the "Carbs needed" row with Carbs eaten and the quiet OK puts the light out, the lens, the rim base and the socket stay | open | unlit (row) |
            || `S19n_carbs_needed_night.png` | S19 at night | open | unlit (row) |
            || `S19b_carbs_ok.png` | S19 two minutes after the OK: the row is gone and the screen is calm (no row, no loop line); the number stays unlit while AAPS still asks for carbs | open | unlit (carbs) |
            || `S19c_carbs_ok_more.png` | The OK was given for 7 g ten minutes ago, AAPS now asks for 15 g (5 g or more above): the row is back, with its OK | open | unlit (row) |
            || `S19d_low_carbs_no_ok.png` | LOW 3,6 asking for 15 g with an OK given before: the LOW row stays with Carbs eaten and has no OK (a low is never acknowledged away) | closed | unlit (LOW) |
            || `S19_de_f130_745.png` | S19 in German at font 1,3 and 745 dp: "KH nötig" with OK and KH gegessen under the text, both whole, the OK at least 48 dp | none (compact, fit: the two verbs take the lens's room) | unlit (row) |
            || `S8s_de_f130_745_scene_target.png` | A temp target set by a scene with a long name in German at 1,3 / 745: the caps caption wraps at word ends and shrinks before "NACHMITTAGSSPAZIERGANG" would split | open, highlight | lit |
            |
            |Fit (C/SPEC §4, measured, never a per-state flag; A's ring geometry with the orbit's metrics: a closed rim, one
            |centred stack): the orbit shrinks first; then the calm or the dark orbit gives way to its compact form (number and
            |arrow on one line, no ring), whose number goes down to the fit floor (S8, S10 in German). Under a banner the dark
            |orbit yields to the banner's AAPS text: it is handed its share less what the text lacks, so it gives way before
            |the text does (S10 in German). LOW and URGENT LOW never
            |give way: they pack and are drawn smaller as a whole, as Family draws its LOW tile and URGENT LOW block (S14). The
            |dashed orbit is kept as A keeps its dashed ring, drawn smaller as a whole (S5 in German); under an URGENT banner it
            |gives way before the curve's summary line would (S17 in German, C/SPEC fit order: the strip before the compact
            |form). Every frame passes the clip audit, the fit check, the light check (mint only while lit, never on the rim)
            |and the orbit check (the form drawn is the state's, and its shape is on the screen).
            |
            |## History
            |
            |Review fixes (29 Nov 2026, "Calm home designs: review fixes"): the orbit no longer swells with the content. The
            |digits' ink is fitted (cap height 0,72 em), not their line box's corners, and the centred stack may slide inside
            |the orbit: D 168 at 7,1, with its age, at 14,0 with HIGH and in LOW (S1, S1a, S2, S3 check r = 84 ± 0,5), the
            |URGENT LOW disc D 160 (S4 checks r ≤ 80,5; it was about D 170 and S2 R 97,5). S10 in German keeps the banner's
            |AAPS text (checked: placed, height > 0). New: S18 (45 min without data), the light palette (S1l, S3l, S5l) and the
            |German S12, S13, S15 and S16. The rim's strokes and sweeps are built once per look, not on every draw.
            |
            |## Distinct designs, step 1 (29 Nov 2026): the layout
            |
            |The status row is the full-width top element (344 dp, one line in German at font 1,3); Full AAPS (left) and More
            |(right) are the bottom row's matching add-on pair, the notes chip between them (amber with "!" when important);
            |a red capsule segment with an action carries a chevron. Every frame without a sheet checks that Full AAPS is whole
            |on the screen and that the context row's fill is the shared, opaque soft tone. In German at
            |745 dp the one-line row gives the middle 15,5 dp: URGENT LOW (S4) shows the full curve at 113 dp, the disc R 77,5.
            |
            |## Distinct designs, step 2 (29 Nov 2026): Orbit gets its own look
            |
            |Built through the style slots (`CalmStyle`: backdrop, hero type, read group, curve frame, facts, controls, palette) on
            |the one shared screen; the status row, the banner and the rows (on the shared opaque base), the safety shapes, Insulin
            |and Target (stock dialogs only), Full AAPS and More are the shared ones, and the light rule is unchanged. New frames:
            |CR and CRn (the contact sheet's "carbs needed" rows, unlit) and S8s (a scene's long name in the facts, spec check 13).
            |The orbit's radius is checked in S1, S1a, S2, S3 (R 106 ± 0,5) and S4 (the URGENT LOW disc R 104 ± 0,5). The 120 px
            |contact sheet of all four designs: `../COMPARE.png`.
            |
            |## Carbs needed: OK, panel nits (29 Nov 2026, "Calm home: one-tap OK for Carbs needed, panel nits")
            |
            |The "Carbs needed" row (AAPS's carbsReq while glucose is not low) has a quiet OK beside Carbs eaten (no dialog). The OK
            |hides the row and dismisses AAPS's in-app CARBS_REQUIRED notification, as a dismiss in AAPS does; the row comes back
            |after 30 min, when AAPS asks for 5 g more, when glucose goes LOW or URGENT LOW, or after a carbs entry once AAPS asks
            |again (`CarbsAck`). The light stays out while AAPS asks for carbs. LOW and URGENT LOW rows have no OK. New frames:
            |S19 (was CR), S19n (was CRn), S19b, S19c, S19d and S19 in German at font 1,3; each checks the OK on the screen or
            |its absence (at least 48 × 48 dp). Panel nits: the banner's AAPS text drops a leading "<title>:" (X1, S16); the
            |missed-readings banner no longer repeats AAPS's "BZ-Werte fehlen" under "Keine Glukosewerte" (R3, S15, S17). The
            |Full AAPS and row-fill checks now run in every frame without a sheet (before, a sheet test that was always false
            |skipped them).
            |
            |## Polish review fixes (29 Nov 2026, "Calm home polish: review fixes")
            |
            |- Carbs OK: the loop's re-posted CARBS_REQUIRED note does not bring the notes chip back while the OK holds (S19 has
            |  AAPS's note and "1 note"; S19b has the re-posted note and no chip, checked). The OK also ends when a reading the
            |  screen has was below LOW since the OK (a low while the screen was off), when AAPS stops asking, and only a new
            |  carbs entry ends it (an extended-carbs part falling due does not).
            |- Halo: the curve's band lane at the spec's 42 % / 30 % / 55 % (it was about twice as strong); LOW is the closed 10 dp
            |  track with its threshold cuts, URGENT LOW a disc inside the closed track (Halo and Orbit no longer look alike in
            |  a low).
            |- Halo and Orbit: a LOW or URGENT LOW ring that would draw its digits smaller than Family's gives way to the shared
            |  alarm form (Family's tile or block at Family's size), so under an URGENT banner the banner's AAPS text is as
            |  whole as in Family (S16 checks it in every design; S10 too). Orbit's "last reading 14:12" and the age of a
            |  frozen value are the shared 13 sp line, not 11 sp caps.
            |""".trimMargin()

        /** renders/redesign/INDEX.md: file → state */
        val INDEX = """
            |# Calm home redesign renders (29 Nov 2026)
            |
            |D "Family" hero with the light rule (`CalmLight`): the number is lit (pale-mint digits, the tiny glow, the soft
            |bloom, mint arrow and now-dot halo) only while it is fresh (under 6 min), in range and nothing abnormal is shown.
            |Robolectric renders of `CalmRedesignRenderTest` from the ship fixtures, synthetic data only. 384 dp wide at
            |xhdpi; 776 dp = gesture navigation, 745 dp = three buttons. Brief states: the redesign brief §6 (private design record).
            |
            || File | State (brief) | Light |
            ||---|---|---|
            || `S1_in_range.png` | S1: in range 7,1 steady, 1 min, loop 1 min (ship `01_in_range`) | lit |
            || `S1a_reading_8min.png` | S1 with the reading 8 min old: "8 min ago" under the number (P2) | unlit (age) |
            || `S1n_in_range_night.png` | S1 in the night palette (black field, dimmer ink, bloom 5 %, half glass) | lit |
            || `S1w_variant_white_digits.png` | S1 with the neutral white digits: the owner's alternative (`HeroLight.PALE_MINT_DIGITS = false`) | lit |
            || `S2_above_range.png` | S2: above range, 14,0 rising after a meal, the outlined "HIGH" pill (ship `02_high_rising`) | unlit (not in range) |
            || `S3_low_carbs.png` | S3: LOW 3,6 with 15 g carbs needed, LOW tile + pill, Insulin locked (ship `03b`) | unlit (LOW) |
            || `S4_urgent_low_night.png` | S4: URGENT LOW 2,9 at 03:12, night palette, filled block (ship `03_urgent_low_night`) | unlit (URGENT LOW) |
            || `S5_no_glucose.png` | S5: no glucose for 20 min, struck number, NO DATA, row with what the pump delivers (ship `04`) | unlit (stale) |
            || `S6_pod_fault.png` | S6: pod fault, URGENT banner under row 1, pod row, both buttons locked (ship `05_pod_fault`) | unlit (no insulin) |
            || `S7_bolus_running.png` | S7: bolus running 0,45 of 1,00 U with Stop (ship `06c`) | unlit (row) |
            || `S8_tt_loop_not_running.png` | S8: temp target + loop not running 16 min, fresh in range (ship `07c` without the profile switch); the QA finding: unlit | unlit (row) |
            || `S8b_tt_running_loop_fine.png` | A temp target alone (ship `07b`): not abnormal, the number stays lit | lit |
            || `S9_curve_12h.png` | S9: after a double tap on the curve, 12 h, the short glass label 0,5 s after the tap | lit |
            || `S9b_curve_12h_caption.png` | S9 after the label faded: the caption "12 h" under the plot at the left | lit |
            || `S10_de_f130_745.png` | S10: S6 in German at font 1,3 and 745 dp, the tightest frame | unlit |
            || `S8_de_f130_745.png` | S8 in German at font 1,3 and 745 dp (the brief's optional frame) | unlit |
            || `S1_de_f130_745.png` | S1 in German at font 1,3 and 745 dp | lit |
            || `S7_de_f130_745.png` | S7 in German at font 1,3 and 745 dp (Stop at 48 dp) | unlit |
            || `S11_bg_frozen.png` | BG frozen (ship `01q_bg_flat`): grey number, "FROZEN?" pill, red row "Sensor readings look frozen" with the fingerstick sentence (1604) | unlit (frozen) |
            || `S12_pod_not_reached.png` | Pod not reached (ship `05e_pump_not_reached`): banner "Pod not reached" with what the pod runs, "Pod: temp basal 1,40 U/h until 14:46, then normal basal. The loop cannot change it." (1604); said once: no row repeats it, Open pod is the red Pod segment "Not reached" | unlit (banner) |
            || `S13_loop_paused.png` | Loop paused (ship `05b_loop_paused`): row "Loop paused by you until 15:32", "Normal basal continues · no SMB or temp basal", Resume | unlit (row) |
            || `S11_de_f130_745.png` | S11 in German at font 1,3 and 745 dp ("FRAGLICH") | unlit |
            || `S12_de_f130_745.png` | S12 in German at font 1,3 and 745 dp ("Pod nicht erreicht" once, no "Pod öffnen" row) | unlit |
            || `S13_de_f130_745.png` | S13 in German at font 1,3 and 745 dp | unlit |
            || `S14_de_f130_745_banner_low.png` | URGENT banner + LOW (asked for before a build): LOW 3,6 asking for 15 g while the pod is not reached; the zero temp runs on until 14:46 (the banner says it). Said once: the row is the LOW row "Glukose tief / AAPS: 15 g Kohlenhydrate nötig" with KH gegessen | unlit (LOW) |
            || `S15_de_f130_745_banner_bolus.png` | URGENT banner + running bolus (asked for before a build): AAPS's missed-readings alarm for 20 min while a bolus runs, said once (R3: "Keine Glukosewerte" without AAPS's "BZ-Werte fehlen" under it), Stop at 48 dp | unlit (no data) |
            || `S16_de_f130_745_banner_loop_low.png` | Said once: AAPS's "Loop läuft nicht" alarm in the banner during the LOW of S3, loop 16 min. The banner's AAPS text drops the repeated title (X1): "Seit 16 min keine Loop-Entscheidung, obwohl BZ-Werte ankommen". No "Loop läuft nicht · 16 Min." row: the LOW row keeps the slot, its foot line says what the pump delivers ("Pumpe: temp. Basal 0,00 U/h bis 14:46 · danach normales Basal"); Check loop = the Loop segment | unlit (LOW) |
            || `S17_de_f130_745_banner_no_readings.png` | Said once: S5 with AAPS's "BZ-Werte fehlen" alarm in the banner. The banner says "Keine Glukosewerte" and "Der Loop reagiert nicht auf alte Werte." (R3: not AAPS's words again); the row keeps "Keine Glukose seit 20 Min." and Juggluco öffnen without that sentence, its foot what the pump delivers | unlit (stale) |
            || `S18_no_data_45min.png` | No glucose for 45 min (the mapper's no-data hero, 30 min or older): "– –" with NO DATA and the last reading, never the old value | unlit (no data) |
            || `S1l_in_range_light.png` | S1 in the light palette (the contact sheet's light row) | lit |
            || `S19_carbs_needed.png` | S19: in range 5,0 falling, AAPS asks for 7 g; the "Carbs needed" row with Carbs eaten and the quiet OK puts the light out | unlit (row) |
            || `S19n_carbs_needed_night.png` | S19 at night | unlit (row) |
            || `S19b_carbs_ok.png` | S19 two minutes after the OK: the row is gone and the screen is calm (no row, no loop line); the number stays unlit while AAPS still asks for carbs | unlit (carbs) |
            || `S19c_carbs_ok_more.png` | The OK was given for 7 g ten minutes ago, AAPS now asks for 15 g (5 g or more above): the row is back, with its OK | unlit (row) |
            || `S19d_low_carbs_no_ok.png` | LOW 3,6 asking for 15 g with an OK given before: the LOW row stays with Carbs eaten and has no OK (a low is never acknowledged away) | unlit (LOW) |
            || `S19_de_f130_745.png` | S19 in German at font 1,3 and 745 dp: "KH nötig" with OK and KH gegessen under the text, both whole, the OK at least 48 dp | unlit (row) |
            || `S8s_de_f130_745_scene_target.png` | A temp target set by a scene with a long name in German at 1,3 / 745 ("Aktivität · Szene Nachmittagsspaziergang"): wraps at the word, never cut | lit |
            |
            |Every frame passes the clip audit and the fit check (`ClipAudit`, the hero and the banner's consequence inside the
            |middle, the curve or its summary in view), and the light check: mint pixels in the number only while it is lit.
            |
            |## Review fixes (29 Nov 2026, "Calm home redesign: review fixes")
            |
            |- Curve: the 10 line, the calm 3,9 dots and the floor fade in from both ends (0 → colour over 20–80 % → 0); the
            |  3,9 dots at 35 % of text3 (the low 3,9 line stays whole and vermilion); the trace fill 10 → 47 → 86 %; the night
            |  10 line `#555A64` (3 : 1 on black). 12 h and 24 h are bucketed to 10 min (a low or high bucket keeps its
            |  extreme, the newest reading stays exact) and every trace is smoothed through quadratic midpoints, out-of-range
            |  readings passed exactly; hold reads the raw readings. SMBs: a 1,5 dp tick at 55 %, a run a thin line at 50 %.
            |- Hero: the digits sit on the screen's axis (a leading spacer as wide as the arrow), a drawn arrow with round caps
            |  and a 5 dp gap; URGENT LOW draws its inverted pill inside the filled block, the number at 72 dp (S4).
            |- Rows: the verb sits beside the title only when the title fits on one line beside it; a title that would wrap
            |  breaks at its separator and the dot goes (S5, S6, S8). Facts: two equal columns with the buttons' gap.
            |- The delta is on no home line; a tap on the number shows it in Glance ("+0,1 in 5 min").
            |
            |## Build panel fixes (29 Nov 2026, "Calm home redesign: panel fixes")
            |
            |- M1: S11–S13 (BG frozen, pod not reached, loop paused) in the new look, English 776 dp and German 745 dp at
            |  font 1,3, plus the two frames asked for before a build (S14 URGENT banner + LOW, S15 URGENT banner +
            |  running bolus). Each frame also checks its section 7 texts on the screen.
            |- N1: the German pod-fault fixture says "Okklusion um 14:27." (S10). N5: German "Abgabe 0,45 von 1,00 U" keeps the
            |  amounts together (no-break spaces; also "Stoppt · …"). N6: S2 is described by the pill it shows ("HIGH").
            |
            |## Said once (29 Nov 2026, "Calm home: pod not reached shown once, LOW row keeps its slot")
            |
            |QA of pair 1605: under the "Pod not reached" banner the row repeated "Pod not reached since 14:28" + Open pod and, in
            |S14, took the one slot from the LOW row. The URGENT banner is now never repeated by the context row:
            |
            |- Pod not reached in the banner: no pod row, the slot goes to the next rung (S12: none; S14: the LOW row with KH
            |  gegessen). Open pod stays one tap away: the red Pod segment "Nicht erreicht" (also More → Devices). Behind a
            |  newer URGENT notification the row still says "Pod not reached since 14:28" with what the pod runs.
            |- Loop not running in the banner: no loop row, the slot goes to the next rung, what the pump delivers stays as
            |  the loop line (S16). Check loop = the Loop segment.
            |- No glucose readings in the banner: the row keeps its age and Open Juggluco (the sensor segment gives its room
            |  in an alarm at font 1,3, so it is not a sure second path), not the banner's sentence (S17).
            |- Pod fault: unchanged, the row "Change the pod" + Record pen dose is the next step (C23, S6, S10).
            |
            |Each of these frames checks it: the texts that must appear once, and the ones that must be gone.
            |
            |## Designs review fixes (29 Nov 2026, "Calm home designs: review fixes")
            |
            |Family's screens are unchanged, pixel for pixel. New: S18 (45 min without data), here and in every design; S10,
            |S15 and S16 in German also check that the banner's AAPS text is placed on the screen.
            |
            |## Distinct designs, step 1 (29 Nov 2026): the layout
            |
            |The status row is the full-width top element (344 dp, one line in German at font 1,3); Full AAPS (left) and More
            |(right) are the bottom row's matching add-on pair, the notes chip between them (amber with "!" when important);
            |a red capsule segment with an action carries a chevron. Every frame without a sheet checks that Full AAPS is whole
            |on the screen and that the context row's fill is the shared, opaque soft tone.
            |
            |## Distinct designs, step 2 (29 Nov 2026): Halo, Glass and Orbit get their own look
            |
            |Family is the unchanged baseline: its renders are the same, pixel for pixel. Halo (`A/`), Glass (`B/`) and Orbit
            |(`C/`) now differ in the field, the hero's form and size, the curve's presentation, the facts, the controls' material
            |and the type (see each design's INDEX.md). New here: S1l, CR, CRn and S8s.
            |
            |`COMPARE.png` is the contact sheet for the owner: the rows S1 lit, S1n night, S1l light, CR carbs needed (unlit), S3
            |low, S12 pod not reached and CRn carbs needed at night; the columns Family, Halo, Glass and Orbit (240 px a cell; the
            |designs were also checked at 120 px a cell).
            |
            |## Carbs needed: OK, panel nits (29 Nov 2026, "Calm home: one-tap OK for Carbs needed, panel nits")
            |
            |The "Carbs needed" row (AAPS's carbsReq while glucose is not low) has a quiet OK beside Carbs eaten (no dialog). The OK
            |hides the row and dismisses AAPS's in-app CARBS_REQUIRED notification, as a dismiss in AAPS does; the row comes back
            |after 30 min, when AAPS asks for 5 g more, when glucose goes LOW or URGENT LOW, or after a carbs entry once AAPS asks
            |again (`CarbsAck`). The light stays out while AAPS asks for carbs. LOW and URGENT LOW rows have no OK. New frames:
            |S19 (was CR), S19n (was CRn), S19b, S19c, S19d and S19 in German at font 1,3; each checks the OK on the screen or
            |its absence (at least 48 × 48 dp). Panel nits: the banner's AAPS text drops a leading "<title>:" (X1, S16); the
            |missed-readings banner no longer repeats AAPS's "BZ-Werte fehlen" under "Keine Glukosewerte" (R3, S15, S17). The
            |Full AAPS and row-fill checks now run in every frame without a sheet (before, a sheet test that was always false
            |skipped them).
            |
            |`COMPARE.png` now has the rows S1 lit, S1n night, S1l light, S19 carbs needed (unlit, with OK), S19b after the OK
            |(calm, still unlit), S3 low (no OK), S12 pod not reached and S19n carbs needed at night (240 px a cell; checked at
            |120 px a cell too).
            |
            |## Polish review fixes (29 Nov 2026, "Calm home polish: review fixes")
            |
            |- Carbs OK: the loop's re-posted CARBS_REQUIRED note does not bring the notes chip back while the OK holds (S19 has
            |  AAPS's note and "1 note"; S19b has the re-posted note and no chip, checked). The OK also ends when a reading the
            |  screen has was below LOW since the OK (a low while the screen was off), when AAPS stops asking, and only a new
            |  carbs entry ends it (an extended-carbs part falling due does not).
            |- Halo: the curve's band lane at the spec's 42 % / 30 % / 55 % (it was about twice as strong); LOW is the closed 10 dp
            |  track with its threshold cuts, URGENT LOW a disc inside the closed track (Halo and Orbit no longer look alike in
            |  a low).
            |- Halo and Orbit: a LOW or URGENT LOW ring that would draw its digits smaller than Family's gives way to the shared
            |  alarm form (Family's tile or block at Family's size), so under an URGENT banner the banner's AAPS text is as
            |  whole as in Family (S16 checks it in every design; S10 too). Orbit's "last reading 14:12" and the age of a
            |  frozen value are the shared 13 sp line, not 11 sp caps.
            |
            |`COMPARE.png` now has the rows S1 lit, S1n night, S1l light, S19 carbs needed (with AAPS's note: "1 note"), S19b
            |after the OK (the re-posted note, no chip), S3 low, S4 urgent low at night (Halo's disc in its closed track against
            |Orbit's plain disc), S12 pod not reached, S16 an URGENT banner over a low in German at font 1,3 (the banner whole
            |in every design, Halo and Orbit in the shared alarm form) and S19n (240 px a cell; checked at 120 px a cell too).
            |""".trimMargin()

        /** renders/redesign/A/INDEX.md: A "Halo", file → state */
        val INDEX_A = """
            |# Calm home, design "Halo" (A) renders (29 Nov 2026)
            |
            |The setting Calm home → Design = Halo (`kusi_calm_home_design` = `halo`; Family stays the default). Distinct designs,
            |step 2 (private design record): the owner's Halo watch face on the phone. The hero is one big
            |ring open at the bottom (R 108 around the 76 dp / 500 number, a 10 dp track with round caps), the watch's 3,9–10 band
            |arc with its two threshold cuts, the value arc from 7:30 to the knob, and a white knob with a dot at the value. The
            |arrow and the words sit inside the ring. The 3 h curve is a short band lane (140 dp at most): the 3,9–10 band as a soft
            |moss strip (no 10 line, no 3,9 dots), a 2,5 dp trace, the knob as its now-dot. Facts are two centred complications
            |(value 22 sp, caps caption). Insulin and Target are solid pills (radius 28), chips and capsule solid too, on a pure
            |black field (light: `#F5F6F8`). Only while lit (`CalmLight`, unchanged): the value arc's blue → mint sweep, the knob's
            |mint dot, the ring's mint backdrop (10 %, 6 % at night), the pale-mint digits and their glow. Unlit, the arc is
            |neutral grey (amber when HIGH), the knob dot grey (amber above range, `text3` while no insulin flows), and the ring,
            |the lane and the pills stay: Halo stays Halo. Robolectric renders of `CalmRedesignRenderTest` from the ship fixtures,
            |synthetic data only.
            |
            |The shape ladder (never colour alone, DESIGN_AND_PLAN §7): **LOW closes** the ring (the 10 dp track as a vermilion
            |circle with the watch's two black threshold cuts, a red tint inside, the LOW pill), **URGENT LOW fills** it (a
            |deep-red disc inside the closed 10 dp vermilion track at R 108, a 4 dp gap of the field between them, the white number
            |with its arrow on one line and the inverted URGENT LOW pill inside), **stale, no data and frozen bead** it (4 dp grey beads
            |along the arc, no band, arc or knob; the grey 56 dp number, struck when old). LOW digits are never smaller than the
            |calm ones (spec check 8). Under an URGENT banner the calm ring stays compact (R 84, 8 dp track, unlit) while the fit
            |gives it R 72 or more, and it yields to the banner's text first; a beaded ring stays. A closed or filled ring that
            |would draw its digits smaller than Family's gives way to the shared alarm form (Family's LOW tile or URGENT LOW block,
            |at Family's size; S14, S16).
            |
            || File | State (brief) | Ring | Light |
            ||---|---|---|---|
            || `S1_in_range.png` | S1: in range 7,1 steady, 1 min (ship `01_in_range`) | open, knob on the arc | lit |
            || `S1a_reading_8min.png` | S1 with the reading 8 min old: "8 min ago" inside the ring (P2) | open | unlit (age) |
            || `S1n_in_range_night.png` | S1 at night: the night ring tones (track `#14171C`, arc `#1F5596` → `#3FAE83`), backdrop 6 %, glow halved | open | lit |
            || `S2_above_range.png` | S2: 14,0 rising, amber digits and arc, the HIGH pill inside (ship `02_high_rising`) | open | unlit |
            || `S3_low_carbs.png` | S3: LOW 3,6, 15 g carbs needed, Insulin locked (ship `03b`) | closed | unlit |
            || `S4_urgent_low_night.png` | S4: URGENT LOW 2,9 at 03:12, night palette (ship `03_urgent_low_night`) | filled | unlit |
            || `S5_no_glucose.png` | S5: no glucose for 20 min, struck grey number, "last reading 14:12" and NO DATA inside (ship `04`) | dashed | unlit |
            || `S18_no_data_45min.png` | No glucose for 45 min: "– –" inside, never the old value (review fix: it drew 7,1 at full size, unstruck) | dashed | unlit |
            || `S6_pod_fault.png` | S6: pod fault, the URGENT banner owns the top (ship `05_pod_fault`) | open (compact R 84) | unlit |
            || `S7_bolus_running.png` | S7: bolus running with Stop (ship `06c`) | open | unlit |
            || `S8_tt_loop_not_running.png` | S8: temp target + loop not running 16 min (ship `07c` without the profile switch) | open | unlit |
            || `S11_bg_frozen.png` | BG frozen (ship `01q_bg_flat`): grey number, FROZEN? inside | dashed | unlit |
            || `S12_pod_not_reached.png` | Pod not reached in the banner, said once (ship `05e`) | open (compact R 84) | unlit |
            || `S13_loop_paused.png` | Loop paused by you (ship `05b`) | open | unlit |
            || `S1l_in_range_light.png` | S1 in the light palette: the light ring tones (arc `#1866C8` → `#087F52`), the light moss lane, no glow | open | lit |
            || `S3l_low_carbs_light.png` | S3 in the light palette | closed | unlit |
            || `S5l_no_glucose_light.png` | S5 in the light palette | dashed | unlit |
            || `S10_de_f130_745.png` | S10: S6 in German at font 1,3 and 745 dp, the tightest frame; the banner keeps "Okklusion um 14:27.", the compact ring gives way (fit) | none (bare number, fit) | unlit |
            || `S1_de_f130_745.png` | S1 in German at font 1,3 and 745 dp | open | lit |
            || `S3_de_f130_745.png` | S3 in German at font 1,3 and 745 dp | closed | unlit |
            || `S4_de_f130_745.png` | S4 in German at font 1,3 and 745 dp, night | filled | unlit |
            || `S5_de_f130_745.png` | S5 in German at font 1,3 and 745 dp | dashed | unlit |
            || `S7_de_f130_745.png` | S7 in German at font 1,3 and 745 dp (Stop at 48 dp) | open | unlit |
            || `S8_de_f130_745.png` | S8 in German at font 1,3 and 745 dp: the 3-line loop row and the activity target leave too little room, the open ring gives way (R2.5) | none (bare number, fit) | unlit |
            || `S11_de_f130_745.png` | BG frozen in German at font 1,3 and 745 dp ("FRAGLICH") | dashed | unlit |
            || `S14_de_f130_745_banner_low.png` | URGENT banner + LOW: the closed ring would draw its digits smaller than Family's, so the shared alarm form (Family's LOW tile, at Family's size) takes its place; the LOW row with KH gegessen | shared (LOW tile) | unlit |
            || `S17_de_f130_745_banner_no_readings.png` | URGENT banner + no readings at 1,3 / 745: not even the dashed ring at the floor leaves room for the curve's summary, so it takes its last step: the struck grey number, KEINE DATEN beside "letzter Wert 14:12" (as Family) | none (bare number, fit) | unlit |
            || `S12_de_f130_745.png` | Pod not reached in German at 1,3 / 745: "Pod nicht erreicht" once with what the pod runs, no "Pod öffnen" row | open (compact) | unlit |
            || `S13_de_f130_745.png` | Loop paused in German at 1,3 / 745: "Loop von dir pausiert bis 15:32" with what the pump delivers; the 3-line row leaves too little room, the open ring gives way (fit) | none (bare number, fit) | unlit |
            || `S15_de_f130_745_banner_bolus.png` | URGENT banner + running bolus in German at 1,3 / 745: "Keine Glukosewerte" said once (R3: AAPS's "BZ-Werte fehlen" is not repeated under it), Stopp at 48 dp | dashed | unlit |
            || `S16_de_f130_745_banner_loop_low.png` | "Loop läuft nicht" in the banner during the LOW: the shared alarm form (Family's LOW tile) in place of the ring, so the banner keeps its whole AAPS text without the repeated title (X1: "Seit 16 min keine Loop-Entscheidung, obwohl BZ-Werte ankommen"), as in Family (checked); the LOW row keeps its slot with what the pump delivers | shared (LOW tile) | unlit |
            || `S19_carbs_needed.png` | S19: in range 5,0 falling, AAPS asks for 7 g; the "Carbs needed" row with Carbs eaten and the quiet OK puts the light out, the grey arc and knob stay | open | unlit (row) |
            || `S19n_carbs_needed_night.png` | S19 at night | open | unlit (row) |
            || `S19b_carbs_ok.png` | S19 two minutes after the OK: the row is gone and the screen is calm (no row, no loop line); the number stays unlit while AAPS still asks for carbs | open | unlit (carbs) |
            || `S19c_carbs_ok_more.png` | The OK was given for 7 g ten minutes ago, AAPS now asks for 15 g (5 g or more above): the row is back, with its OK | open | unlit (row) |
            || `S19d_low_carbs_no_ok.png` | LOW 3,6 asking for 15 g with an OK given before: the LOW row stays with Carbs eaten and has no OK (a low is never acknowledged away) | closed | unlit (LOW) |
            || `S19_de_f130_745.png` | S19 in German at font 1,3 and 745 dp: "KH nötig" with OK and KH gegessen under the text, both whole, the OK at least 48 dp | open | unlit (row) |
            || `S8s_de_f130_745_scene_target.png` | A temp target set by a scene with a long name in German at 1,3 / 745: the caps caption wraps at word ends and shrinks before "NACHMITTAGSSPAZIERGANG" would split | open | lit |
            |
            |Fit (A/SPEC R2.5, measured, never a per-state flag): the ring shrinks to 0,76 of its radius (the compact ring under a banner to R 72); then the open ring
            |gives way to the bare number (number and arrow on one line, the words under it at full size, on one line when
            |they fit), whose number goes down to the fit floor. A safety ring stays: it packs number, arrow and words into one
            |centred stack, then is drawn smaller as a whole down to the floor, as Family draws its LOW tile and URGENT LOW
            |block (S5, S11, S14 in German). Only the dashed ring, when not even its floor form fits, gives way to the bare
            |number, struck or grey with its word beside the last reading (S17 in German); LOW and URGENT LOW never do. Every
            |frame passes the clip
            |audit, the fit check, the light check (mint only while lit, never on the ring) and the ring check (the shape
            |drawn is the state's).
            |
            |## History
            |
            |Review fixes (29 Nov 2026, "Calm home designs: review fixes"): from 30 min without data the ring shows "– –",
            |never the old value (S18). The digits' ink is fitted (cap height 0,72 em), not their line box's corners, so the
            |URGENT LOW disc is R 86 again (S4 checks it; it had grown to about R 98). No now-dot halo. New: the light palette
            |(S1l, S3l, S5l) and the German S12, S13, S15 and S16. The ring's strokes are built once per look.
            |
            |## Distinct designs, step 1 (29 Nov 2026): the layout
            |
            |The status row is the full-width top element (344 dp, one line in German at font 1,3); Full AAPS (left) and More
            |(right) are the bottom row's matching add-on pair, the notes chip between them (amber with "!" when important);
            |a red capsule segment with an action carries a chevron. Every frame without a sheet checks that Full AAPS is whole
            |on the screen and that the context row's fill is the shared, opaque soft tone. In German at
            |745 dp the one-line row gives the middle 15,5 dp: URGENT LOW (S4) shows the full curve at 113 dp, the disc R 82,75.
            |
            |## Distinct designs, step 2 (29 Nov 2026): Halo gets its own look
            |
            |Built through the style slots (`CalmStyle`: backdrop, hero type, read group, curve frame, facts, controls, palette) on
            |the one shared screen; the status row, the banner and the rows (on the shared opaque base), the safety shapes, Insulin
            |and Target (stock dialogs only), Full AAPS and More are the shared ones, and the light rule is unchanged. New frames:
            |CR and CRn (the contact sheet's "carbs needed" rows, unlit) and S8s (a scene's long name in the facts, spec check 13).
            |The 120 px contact sheet of all four designs: `../COMPARE.png`.
            |
            |## Carbs needed: OK, panel nits (29 Nov 2026, "Calm home: one-tap OK for Carbs needed, panel nits")
            |
            |The "Carbs needed" row (AAPS's carbsReq while glucose is not low) has a quiet OK beside Carbs eaten (no dialog). The OK
            |hides the row and dismisses AAPS's in-app CARBS_REQUIRED notification, as a dismiss in AAPS does; the row comes back
            |after 30 min, when AAPS asks for 5 g more, when glucose goes LOW or URGENT LOW, or after a carbs entry once AAPS asks
            |again (`CarbsAck`). The light stays out while AAPS asks for carbs. LOW and URGENT LOW rows have no OK. New frames:
            |S19 (was CR), S19n (was CRn), S19b, S19c, S19d and S19 in German at font 1,3; each checks the OK on the screen or
            |its absence (at least 48 × 48 dp). Panel nits: the banner's AAPS text drops a leading "<title>:" (X1, S16); the
            |missed-readings banner no longer repeats AAPS's "BZ-Werte fehlen" under "Keine Glukosewerte" (R3, S15, S17). The
            |Full AAPS and row-fill checks now run in every frame without a sheet (before, a sheet test that was always false
            |skipped them).
            |
            |## Polish review fixes (29 Nov 2026, "Calm home polish: review fixes")
            |
            |- Carbs OK: the loop's re-posted CARBS_REQUIRED note does not bring the notes chip back while the OK holds (S19 has
            |  AAPS's note and "1 note"; S19b has the re-posted note and no chip, checked). The OK also ends when a reading the
            |  screen has was below LOW since the OK (a low while the screen was off), when AAPS stops asking, and only a new
            |  carbs entry ends it (an extended-carbs part falling due does not).
            |- Halo: the curve's band lane at the spec's 42 % / 30 % / 55 % (it was about twice as strong); LOW is the closed 10 dp
            |  track with its threshold cuts, URGENT LOW a disc inside the closed track (Halo and Orbit no longer look alike in
            |  a low).
            |- Halo and Orbit: a LOW or URGENT LOW ring that would draw its digits smaller than Family's gives way to the shared
            |  alarm form (Family's tile or block at Family's size), so under an URGENT banner the banner's AAPS text is as
            |  whole as in Family (S16 checks it in every design; S10 too). Orbit's "last reading 14:12" and the age of a
            |  frozen value are the shared 13 sp line, not 11 sp caps.
            |""".trimMargin()

        /** renders/redesign/B/INDEX.md: B "Glass", file → state */
        val INDEX_B = """
            |# Calm home, design "Glass" (B) renders (29 Nov 2026)
            |
            |The setting Calm home → Design = Glass (`kusi_calm_home_design` = `glass`; Family stays the default). Distinct
            |designs, step 2 (private design record): the home widget's look. A soft, low-saturation aurora on
            |the field (`#090B12`; teal top left, indigo right, blue low; × 0,2 at night, pale tints in the light palette) and one
            |large frosted read card (radius 28) holding the number zone, the loop line and the 3 h curve, in that order. The number
            |is 72 dp / 600 with the round trend chip beside it (a 36 dp frosted disc, the arrow in it; no chip without a trend,
            |spec check 6). The curve sits inside the card, inset 16 / 20, 200 dp at most, on a tinted band (3,9–10 with a dashed
            |10 edge). Facts are a second frosted card with a divider; Insulin and Target are frosted tiles (radius 20), the chips
            |and the capsule frost too. The card is top-anchored (air above 24 dp at most, X3: nothing sits low). Only while lit
            |(`CalmLight`): the bloom inside the card behind the digits (16 %, clipped to the card's top corners), the pale-mint
            |digits and their glow, the band in mint, the chip's mint arrow and the now-dot halo. Unlit, the aurora and both cards
            |stay. The banner and the rows stand on the shared opaque base, never on the aurora (spec check 1); red, amber and
            |`text2` keep 4,5 : 1 on the capsule's frost over the brightest aurora layer (spec check 2). Robolectric renders of
            |`CalmRedesignRenderTest` from the ship fixtures, synthetic data only.
            |
            |The number zone changes its form with the state, never its colour alone (DESIGN_AND_PLAN §7): **LOW** = the LOW tile
            |inset 8 dp in the card (a darker fill, a 2 dp vermilion edge, red digits, the LOW pill), **URGENT LOW** = the deep-red
            |block (the white number with its arrow beside it, the inverted pill), **stale, no data and frozen** = the grey card
            |(grey 56 dp digits, struck when old, no bloom, the word and "last reading 14:12" under them). The card stays under an
            |URGENT banner and a red row (compact 56 dp under a banner, unlit) and yields to the banner's text first (spec check
            |11); the LOW tile and the URGENT LOW block are safety shapes and stay.
            |
            || File | State (brief) | Pane | Light |
            ||---|---|---|---|
            || `S1_in_range.png` | S1: in range 7,1 steady, 1 min (ship `01_in_range`) | calm card | lit |
            || `S1a_reading_8min.png` | S1 with the reading 8 min old: "8 min ago" under the number inside the pane (P2), glow and bloom out | calm card | unlit (age) |
            || `S1n_in_range_night.png` | S1 at night: the aurora at 20 %, the frost halved, bloom 6 % | calm card | lit |
            || `S2_above_range.png` | S2: 14,0 rising, amber digits, the HIGH pill inside, no glow (ship `02_high_rising`) | calm card | unlit |
            || `S3_low_carbs.png` | S3: LOW 3,6, 15 g carbs needed, Insulin locked (ship `03b`) | LOW tile | unlit |
            || `S4_urgent_low_night.png` | S4: URGENT LOW 2,9 at 03:12, night palette (ship `03_urgent_low_night`) | URGENT LOW block | unlit |
            || `S5_no_glucose.png` | S5: no glucose for 20 min, struck grey number, NO DATA and "last reading 14:12" inside (ship `04`) | grey card | unlit |
            || `S18_no_data_45min.png` | No glucose for 45 min: "– –", NO DATA and "last reading 13:47" inside, never the old value | grey card | unlit |
            || `S6_pod_fault.png` | S6: pod fault, the URGENT banner owns the top, its text first (ship `05_pod_fault`) | calm card (compact) | unlit |
            || `S7_bolus_running.png` | S7: bolus running with Stop (ship `06c`) | calm card | unlit |
            || `S8_tt_loop_not_running.png` | S8: temp target + loop not running 16 min (ship `07c` without the profile switch); the loop line inside the card | calm card | unlit |
            || `S8b_tt_running_loop_fine.png` | Temp target running, loop fine (ship `07b`) | calm card | lit |
            || `S9_curve_12h.png` | S9: 0,5 s after a double tap on the curve: the 12 h chip over the plot inside the card | calm card | lit |
            || `S9b_curve_12h_caption.png` | S9b: the chip has faded, the settled "12 h" caption under the plot | calm card | lit |
            || `S11_bg_frozen.png` | BG frozen (ship `01q_bg_flat`): grey number, FROZEN? inside | grey card | unlit |
            || `S12_pod_not_reached.png` | Pod not reached in the banner, said once (ship `05e`) | calm card (compact) | unlit |
            || `S13_loop_paused.png` | Loop paused by you (ship `05b`) | calm card | unlit |
            || `S1l_in_range_light.png` | S1 in the light palette: the pale aurora, white frost, no bloom | calm card | lit |
            || `S3l_low_carbs_light.png` | S3 in the light palette | LOW tile | unlit |
            || `S5l_no_glucose_light.png` | S5 in the light palette | grey card | unlit |
            || `S10_de_f130_745.png` | S10: S6 in German at font 1,3 and 745 dp, the tightest frame; the banner keeps "Okklusion um 14:27." | calm card (compact) | unlit |
            || `S1_de_f130_745.png` | S1 in German at font 1,3 and 745 dp | calm card | lit |
            || `S3_de_f130_745.png` | S3 in German at font 1,3 and 745 dp | LOW tile | unlit |
            || `S4_de_f130_745.png` | S4 in German at font 1,3 and 745 dp, night | URGENT LOW block | unlit |
            || `S5_de_f130_745.png` | S5 in German at font 1,3 and 745 dp: "KEINE DATEN · letzter Wert 14:12" in the grey card | grey card | unlit |
            || `S7_de_f130_745.png` | S7 in German at font 1,3 and 745 dp (Stop at 48 dp) | calm card | unlit |
            || `S8_de_f130_745.png` | S8 in German at font 1,3 and 745 dp | calm card | unlit |
            || `S11_de_f130_745.png` | BG frozen in German at font 1,3 and 745 dp ("FRAGLICH") | grey card | unlit |
            || `S14_de_f130_745_banner_low.png` | URGENT banner + LOW: the LOW tile stays under the banner, the LOW row with KH gegessen | LOW tile | unlit |
            || `S17_de_f130_745_banner_no_readings.png` | URGENT banner + no readings: the grey card, compact; the curve is its summary line inside the card, the zone's pads shrink before the number does | grey card (compact) | unlit |
            || `S12_de_f130_745.png` | Pod not reached in German at 1,3 / 745: "Pod nicht erreicht" once with what the pod runs, no "Pod öffnen" row | calm card (compact) | unlit |
            || `S13_de_f130_745.png` | Loop paused in German at 1,3 / 745: "Loop von dir pausiert bis 15:32" with what the pump delivers; the pane stays (a normal event) | calm card | unlit |
            || `S15_de_f130_745_banner_bolus.png` | URGENT banner + running bolus in German at 1,3 / 745: "Keine Glukosewerte" said once (R3: AAPS's "BZ-Werte fehlen" is not repeated under it), Stopp at 48 dp | grey card (compact) | unlit |
            || `S16_de_f130_745_banner_loop_low.png` | "Loop läuft nicht" in the banner during the LOW: the LOW tile stays, the banner keeps its whole AAPS text, without the repeated title (X1: "Seit 16 min keine Loop-Entscheidung, obwohl BZ-Werte ankommen"), the LOW row keeps its slot with what the pump delivers | LOW tile | unlit |
            || `S19_carbs_needed.png` | S19: in range 5,0 falling, AAPS asks for 7 g; the "Carbs needed" row with Carbs eaten and the quiet OK puts the light out, the aurora and both cards stay | calm card | unlit (row) |
            || `S19n_carbs_needed_night.png` | S19 at night | calm card | unlit (row) |
            || `S19b_carbs_ok.png` | S19 two minutes after the OK: the row is gone and the screen is calm (no row, no loop line); the number stays unlit while AAPS still asks for carbs | calm card | unlit (carbs) |
            || `S19c_carbs_ok_more.png` | The OK was given for 7 g ten minutes ago, AAPS now asks for 15 g (5 g or more above): the row is back, with its OK | calm card | unlit (row) |
            || `S19d_low_carbs_no_ok.png` | LOW 3,6 asking for 15 g with an OK given before: the LOW row stays with Carbs eaten and has no OK (a low is never acknowledged away) | LOW tile | unlit (LOW) |
            || `S19_de_f130_745.png` | S19 in German at font 1,3 and 745 dp: "KH nötig" with OK and KH gegessen under the text, both whole, the OK at least 48 dp | calm card | unlit (row) |
            || `S8s_de_f130_745_scene_target.png` | A temp target set by a scene with a long name in German at 1,3 / 745: the card's caption takes three lines and shrinks before "Nachmittagsspaziergang" would split | calm card | lit |
            |
            |Read card (measured, never a per-state flag): the card is sized to the number zone, the loop line and the curve;
            |the plot keeps 10 dp under it. Fit: the curve becomes its summary line inside the card (4 dp under it) before the
            |number zone compacts; then the zone's pads and the words' gap shrink, then the number is drawn smaller down to the
            |fit floor (the words never shrink). The facts card sits 10 dp from the row above and the buttons below (its own
            |padding parts it). Every frame passes the clip audit, the fit check, the light check (mint only while lit), the
            |zone check (the form drawn is the state's) and the card check (number, loop line and curve or its summary inside
            |the card, in that order; no read card in another design).
            |
            |## History
            |
            |Review fixes (29 Nov 2026, "Calm home designs: review fixes"): the pane stays 112 dp when a word shows (the
            |number's line box is trimmed to its size, 4 dp above it; it grew to 130 before); the short range chip sits centred
            |between the pane and the 10 line, at least 8 dp above the line (it sat 3,5 dp above it). The overlap strip belongs
            |to the curve (B/SPEC O1): a single tap there does nothing, a double tap cycles the range, a hold reads a value.
            |New: S18 (45 min without data), the light palette (S1l, S3l, S5l) and the German S12, S13, S15 and S16. The
            |pane's modifier is remembered per look.
            |
            |## Distinct designs, step 1 (29 Nov 2026): the layout
            |
            |The status row is the full-width top element (344 dp, one line in German at font 1,3); Full AAPS (left) and More
            |(right) are the bottom row's matching add-on pair, the notes chip between them (amber with "!" when important);
            |a red capsule segment with an action carries a chevron. Every frame without a sheet checks that Full AAPS is whole
            |on the screen and that the context row's fill is the shared, opaque soft tone.
            |
            |## Distinct designs, step 2 (29 Nov 2026): Glass gets its own look
            |
            |Built through the style slots (`CalmStyle`: backdrop, hero type, read group, curve frame, facts, controls, palette) on
            |the one shared screen; the status row, the banner and the rows (on the shared opaque base), the safety shapes, Insulin
            |and Target (stock dialogs only), Full AAPS and More are the shared ones, and the light rule is unchanged. New frames:
            |CR and CRn (the contact sheet's "carbs needed" rows, unlit) and S8s (a scene's long name in the facts, spec check 13).
            |The 120 px contact sheet of all four designs: `../COMPARE.png`.
            |
            |## Carbs needed: OK, panel nits (29 Nov 2026, "Calm home: one-tap OK for Carbs needed, panel nits")
            |
            |The "Carbs needed" row (AAPS's carbsReq while glucose is not low) has a quiet OK beside Carbs eaten (no dialog). The OK
            |hides the row and dismisses AAPS's in-app CARBS_REQUIRED notification, as a dismiss in AAPS does; the row comes back
            |after 30 min, when AAPS asks for 5 g more, when glucose goes LOW or URGENT LOW, or after a carbs entry once AAPS asks
            |again (`CarbsAck`). The light stays out while AAPS asks for carbs. LOW and URGENT LOW rows have no OK. New frames:
            |S19 (was CR), S19n (was CRn), S19b, S19c, S19d and S19 in German at font 1,3; each checks the OK on the screen or
            |its absence (at least 48 × 48 dp). Panel nits: the banner's AAPS text drops a leading "<title>:" (X1, S16); the
            |missed-readings banner no longer repeats AAPS's "BZ-Werte fehlen" under "Keine Glukosewerte" (R3, S15, S17). The
            |Full AAPS and row-fill checks now run in every frame without a sheet (before, a sheet test that was always false
            |skipped them).
            |
            |## Polish review fixes (29 Nov 2026, "Calm home polish: review fixes")
            |
            |- Carbs OK: the loop's re-posted CARBS_REQUIRED note does not bring the notes chip back while the OK holds (S19 has
            |  AAPS's note and "1 note"; S19b has the re-posted note and no chip, checked). The OK also ends when a reading the
            |  screen has was below LOW since the OK (a low while the screen was off), when AAPS stops asking, and only a new
            |  carbs entry ends it (an extended-carbs part falling due does not).
            |- Halo: the curve's band lane at the spec's 42 % / 30 % / 55 % (it was about twice as strong); LOW is the closed 10 dp
            |  track with its threshold cuts, URGENT LOW a disc inside the closed track (Halo and Orbit no longer look alike in
            |  a low).
            |- Halo and Orbit: a LOW or URGENT LOW ring that would draw its digits smaller than Family's gives way to the shared
            |  alarm form (Family's tile or block at Family's size), so under an URGENT banner the banner's AAPS text is as
            |  whole as in Family (S16 checks it in every design; S10 too). Orbit's "last reading 14:12" and the age of a
            |  frozen value are the shared 13 sp line, not 11 sp caps.
            |""".trimMargin()
    }
}
