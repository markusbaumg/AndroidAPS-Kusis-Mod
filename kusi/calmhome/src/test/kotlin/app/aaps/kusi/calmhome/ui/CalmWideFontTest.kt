package app.aaps.kusi.calmhome.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone

/**
 * Build 1608 on the S24: "Full AAPS" was cut in every design ("Full AAP" and half an S) at font 1,0. The bottom row
 * measured its labels with a bare 13 sp style while the chips drew them with the app's Material text style, which adds
 * 0,5 sp tracking per letter (and the phone's own font), so the row chose the 104 dp pair and the label overflowed it.
 * The Robolectric renders have no Material theme, so they never showed it.
 *
 * Here Calm home runs inside the app's text setup ([AppTextTheme]) and, as a stand-in for a wider system font, with
 * [WIDER_FONT] tracking on top, at 384 dp and font 1,0 and 1,3, in English and German, in all four designs, with the
 * calm pair (equal widths) and the fullest bottom row (a pod fault, 12 notes, the pump activity). Nothing on the screen
 * is cut ([ClipAudit], which also reads the chips' labels), and the labels of Full AAPS and More are each one whole line
 * inside their chip. Orbit's discs draw their text on a canvas: their values and captions (a negative IOB, a range TT,
 * 124 g, a temp basal 10,25, EN "TARGET", DE "ZIEL") are measured at the disc's drawn radius and fit at their floors.
 * The foot line under Orbit's ring is a Text ([ClipAudit]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h745dp-xhdpi")
class CalmWideFontTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() {
        TimeZone.setDefault(CalmFixtures.ZONE)
    }

    private data class Shown(
        val fixture: String, val locale: Locale, val fontScale: Float, val design: HeroDevice, val tracking: TextUnit,
        val pump: Boolean, val transform: (CalmInput) -> CalmInput
    )

    private var shown by mutableStateOf<Shown?>(null)

    private class Probe(val tm: TextMeasurer, val base: TextStyle, val density: Density)

    private var probe: Probe? = null

    private fun show(s: Shown) {
        val first = shown == null
        shown = s
        if (first) compose.setContent {
            val now = shown!!
            val density = LocalDensity.current
            AppTextTheme(tracking = now.tracking) {
                CompositionLocalProvider(LocalDensity provides Density(density.density, now.fontScale)) {
                    // the text setup the discs measure with (Orbit's canvas text: no Text node for ClipAudit)
                    val tm = rememberTextMeasurer()
                    val base = LocalTextStyle.current
                    val d = LocalDensity.current
                    SideEffect { probe = Probe(tm, base, d) }
                    val (input, curve) = fixture(now.locale, now.fixture)
                    key(now) {
                        CalmHome(
                            state = CalmStateMapper.map(now.transform(input)),
                            curve = curve,
                            colors = CalmPalette.Dark,
                            format = CalmFormat(now.locale) { "14:00" },
                            callbacks = CalmFixtures.allCallbacks(mutableListOf()),
                            more = CalmFixtures.more(),
                            glance = CalmFixtures.GLANCE,
                            // the stock pump-activity button (40 dp in a 48 dp target): a stand-in
                            pumpActivity = { if (now.pump) Box(Modifier.size(48.dp).testTag(PUMP)) },
                            device = now.design
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(InWindowSheetDefaults.SETTLE_MS + InWindowSheetDefaults.LOCKOUT_MS + 200L)
        compose.waitForIdle()
    }

    /** A Calm fixture, else a ship screen (07b, a temp target running) */
    private fun fixture(l: Locale, name: String): Pair<CalmInput, app.aaps.kusi.calmhome.model.CurveData> =
        CalmFixtures.all(l).firstOrNull { it.name == name }?.let { it.input to it.curve }
            ?: ShipFixtures.screens(l).first { it.name == name }.let { it.input to it.curve }

    private fun node(tag: String): SemanticsNode? = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
    private fun dp(px: Float) = px / compose.density.density

    private fun SemanticsNode.firstText(): SemanticsNode? =
        if (config.getOrNull(SemanticsProperties.Text) != null) this else children.firstNotNullOfOrNull { it.firstText() }

    /** The chip [tag]'s label as laid out, with what is wrong with it (null = whole) */
    private fun label(tag: String): Pair<String, String?> {
        val chip = node(tag) ?: return "-" to "no chip $tag"
        val text = chip.firstText() ?: return "-" to "$tag has no label"
        val results = mutableListOf<TextLayoutResult>()
        text.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val r = results.firstOrNull() ?: return "-" to "$tag label has no layout"
        val words = r.layoutInput.text.text
        // the label's natural width with the style it is drawn with, against the box it got
        val natural = r.multiParagraph.intrinsics.maxIntrinsicWidth
        return words to when {
            r.multiParagraph.didExceedMaxLines || r.lineCount != 1 -> "\"$words\" is cut (${r.lineCount} lines)"
            natural > r.size.width + 1f                            -> "\"$words\" needs $natural px, its box is ${r.size.width} px"
            r.size.width > chip.size.width                         -> "\"$words\" is wider than its chip"
            else                                                   -> null
        }
    }

    /**
     * Orbit's discs (spec check M7): each disc's value and caption, as drawn on its canvas, fits the disc it got at its
     * floors (value 12 sp, caption 9 sp) or better: nothing cut, nothing outside the disc
     */
    private fun discs(s: Shown): List<String> {
        if (s.design != HeroDevice.C_ORBIT) return emptyList()
        val p = probe ?: return listOf("no text probe")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val state = CalmStateMapper.map(s.transform(fixture(s.locale, s.fixture).first))
        val discs = OrbitDiscs.of(state.facts, state.basalNow, state.hero, CalmLight.of(state), state.banner != null, state.hero.mmol, CalmFormat(s.locale) { "14:00" })
        return discs.mapNotNull { d ->
            val n = node(discTag(d.station)) ?: return@mapNotNull "no disc ${d.station}"
            val caption = ctx.getString(
                when (d.station) {
                    DiscStation.COB    -> R.string.kusi_calm_disc_cob
                    DiscStation.BASAL  -> R.string.kusi_calm_disc_basal
                    DiscStation.IOB    -> R.string.kusi_calm_disc_iob
                    DiscStation.TARGET -> if (d.tt != null) R.string.kusi_calm_disc_tt else R.string.kusi_calm_disc_target
                }
            )
            val r = n.size.width / 2f - with(p.density) { DISC_TOUCH.toPx() }
            val fit = OrbitDiscFit.fit(p.tm, p.density, p.base, d.value, d.range, caption, r)
            val valueSp = fit.value.minOf { it.layoutInput.style.fontSize.value }
            val captionSp = fit.caption?.layoutInput?.style?.fontSize?.value
            when {
                !fit.fits                                                -> "disc ${d.station} \"${d.value}\" / \"$caption\" does not fit r ${dp(r)} dp"
                valueSp < OrbitDiscFit.VALUE_MIN.value - 0.01f          -> "disc ${d.station} value at $valueSp sp"
                captionSp != null && captionSp < OrbitDiscFit.CAPTION_MIN.value - 0.01f -> "disc ${d.station} caption at $captionSp sp"
                else                                                     -> null
            }
        }
    }

    /** The values that need the most room: a negative IOB, a running range TT, 24 g, a temp basal 10,25 */
    private val widest: (CalmInput) -> CalmInput = { i ->
        val tt = fixture(Locale.ENGLISH, "07b_target_running").first.tt
        i.copy(
            iob = -1.25, cob = 124.0, tempBasal = app.aaps.kusi.calmhome.model.TempBasalNow(10.25, null), targetActive = true,
            tt = tt?.copy(start = i.now - 60_000L, lowMgdl = 140.0, highMgdl = 150.0)
        )
    }

    private fun notes(n: Int): (CalmInput) -> CalmInput = { i ->
        i.copy(notes = (1..n).map { Note(NotificationId.LOOP_NOT_RUNNING, NotificationLevel.NORMAL, "info $it", i.now - it * 60_000L) })
    }

    private fun check(locale: Locale) {
        val bad = mutableListOf<String>()
        listOf(1f, 1.3f).forEach { font ->
            listOf(TextUnit.Unspecified, WIDER_FONT).forEach { tracking ->
                HeroDevice.entries.forEach { design ->
                    listOf(
                        Triple("01_in_range", false) { i: CalmInput -> i },
                        Triple("05_pod_fault", true, notes(12)),
                        Triple("01_in_range", false, widest),
                        Triple("07b_target_running", false) { i: CalmInput -> i }
                    ).filter { (fixture, _, transform) -> design == HeroDevice.C_ORBIT || (fixture != "07b_target_running" && transform !== widest) }
                        .forEach { (fixture, pump, transform) ->
                        show(Shown(fixture, locale, font, design, tracking, pump, transform))
                        val where = "$locale font $font ${if (tracking == TextUnit.Unspecified) "app style" else "wider font"} $design $fixture"
                        ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).forEach { bad += "$where: $it" }
                        val (full, fullBad) = label(CalmTags.FULL_AAPS_PILL)
                        val (_, moreBad) = label(CalmTags.MORE)
                        listOfNotNull(fullBad, moreBad).forEach { bad += "$where: $it" }
                        discs(Shown(fixture, locale, font, design, tracking, pump, transform)).forEach { bad += "$where: $it" }
                        node(CalmTags.FULL_AAPS_PILL)?.let { if (dp(it.size.width.toFloat()) < 47.5f || dp(it.size.height.toFloat()) < 47.5f) bad += "$where: Full AAPS ${it.size}" }
                        println("CalmWideFont $where: Full AAPS says \"$full\", ${node(CalmTags.FULL_AAPS_PILL)?.size?.width?.let { "%.0f".format(dp(it.toFloat())) }} dp")
                    }
                }
            }
        }
        assertWithMessage("cut texts").that(bad).isEmpty()
    }

    /**
     * Facts compact (FINAL_SPEC §11): every pill text in every design, at font 1,0 and 1,3, with the app's text style
     * and the wider font: no ellipsis, no wrap ([ClipAudit]), at least 11 sp, never the short form (fit step 3; the ends'
     * padding 12 → 6 dp comes first), except English "Target 5,5 · modified" at 1,3 in the wider font
     */
    private fun pills(locale: Locale) {
        val bad = mutableListOf<String>()
        val tt = fixture(Locale.ENGLISH, "07b_target_running").first.tt!!
        val variants = listOf<Pair<String, (CalmInput) -> CalmInput>>(
            "IOB" to { i -> i },
            "IOB + COB" to { i -> i.copy(cob = 124.0, cobKnown = true) },
            "unknown" to { i -> i.copy(iobKnown = false) },
            "negative" to { i -> i.copy(iob = -12.25) },
            "TT" to { i -> i.copy(tt = tt.copy(start = i.now - 60_000L), targetActive = true) },
            "range TT" to { i -> i.copy(tt = tt.copy(start = i.now - 60_000L, lowMgdl = 140.0, highMgdl = 150.0), targetActive = true) },
            "open TT" to { i -> i.copy(tt = tt.copy(start = i.now - 60_000L, duration = 0L), targetActive = true) },
            "3 h TT" to { i -> i.copy(tt = tt.copy(start = i.now, duration = 3 * 3_600_000L), targetActive = true) },
            "modified profile" to { i -> i.copy(profileText = "Default (130%) · 1 h 20 min") }
        )
        listOf(1f, 1.3f).forEach { font ->
            listOf(TextUnit.Unspecified, WIDER_FONT).forEach { tracking ->
                HeroDevice.entries.forEach { design ->
                    variants.forEach { (name, transform) ->
                        show(Shown("01_in_range", locale, font, design, tracking, false, transform))
                        val where = "$locale font $font ${if (tracking == TextUnit.Unspecified) "app style" else "wider font"} $design $name"
                        ClipAudit.findings(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).forEach { bad += "$where: $it" }
                        val fits = compose.onAllNodes(SemanticsMatcher.keyIsDefined(FactsPillFitKey), useUnmergedTree = true).fetchSemanticsNodes()
                            .map { it.config[FactsPillFitKey] }
                        if (fits.isEmpty()) bad += "$where: no pill"
                        // the one exception, measured: English "Target 5,5 · modified" at font 1,3 in the wider font takes
                        // its short form "5,5 · modified" (above the Target button, violet: it still says modified)
                        val shortOk = locale.language == "en" && font == 1.3f && tracking != TextUnit.Unspecified && name == "modified profile"
                        fits.forEach { f ->
                            if (f.short && !shortOk) bad += "$where: a pill needed its short form"
                            if (f.sizeSp < FactsZone.MIN_SP - 0.01f) bad += "$where: a pill at ${f.sizeSp} sp"
                        }
                        println("CalmWideFont pills $where: ${fits.joinToString { "${if (it.icon) "icon " else ""}${it.sizeSp} sp" }}")
                    }
                }
            }
        }
        assertWithMessage("pills").that(bad).isEmpty()
    }

    @Test
    fun `facts compact - every pill text fits without its short form, English`() = pills(Locale.ENGLISH)

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `facts compact - every pill text fits without its short form, German`() = pills(Locale.GERMAN)

    @Test
    fun `the app's text style and a wider font cut nothing, English, font 1,0 and 1,3, all designs`() = check(Locale.ENGLISH)

    @Test
    @Config(qualifiers = "de-w384dp-h745dp-xhdpi")
    fun `the app's text style and a wider font cut nothing, German, font 1,0 and 1,3, all designs`() = check(Locale.GERMAN)

    private companion object {

        const val PUMP = "test_pump_activity"
    }
}
