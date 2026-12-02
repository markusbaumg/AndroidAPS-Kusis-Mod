package app.aaps.kusi.widget

import android.app.Activity
import android.app.PendingIntent
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import app.aaps.core.data.iob.CobInfo
import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TB
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.db.ProcessedTbrEbData
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.EffectiveProfile
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.pump.PumpWithConcentration
import app.aaps.core.interfaces.ui.UiInteraction
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.kusi.widget.LockWidgetLogic.PaletteKind
import app.aaps.kusi.widget.LockWidgetLogic.Tier
import app.aaps.kusi.widgets.R
import app.aaps.ui.widget.LockWidget
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.timeout
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowWallpaperManager
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.robolectric.annotation.Config as RConfig

/**
 * KUSI: lock-widget. Clip audit of the lock-screen widget ([LockWidget]) as the host shows it.
 *
 * Every case goes through the real provider: [LockWidget.onUpdate] with read-only mocks for the data sources, the
 * host's size options (One UI's lock screen sends one size, min = max), the palette from the lock wallpaper colours.
 * The captured RemoteViews are applied with the framework's own inflater, measured at exactly that size on the
 * density of a 450 dpi phone (2.8125) and then checked text by text:
 *  - no line hidden by maxLines, nothing ellipsized, every shown line as wide as the view lets it be,
 *  - the drawn glyphs (the layout drawn without clip, shadow off) inside the view and inside every clipping
 *    ancestor up to the widget bounds; the pill's background and the trend arrow inside them too,
 *  - no two shown texts (or a text and the arrow) overlap.
 * One PNG per case when KUSI_CLIPAUDIT_OUT is set (<state>-<wallpaper>_<w>x<h>_<lang>_<fontScale>.png, problems
 * framed red), plus summary.tsv with the tier the provider chose and the room left over.
 *
 * Display only: nothing here touches dosing; the mocks only feed what the widget reads.
 * The fonts are Robolectric's (Roboto). One UI draws "sans-serif" with Samsung's own font, so the room left over
 * (summary.tsv) is the margin for that difference.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RConfig(sdk = [35], qualifiers = "de-rDE-w384dp-h832dp-450dpi", shadows = [LockWidgetClipAuditTest.ShadowLockWallpaper::class])
class LockWidgetClipAuditTest {

    /** The lock wallpaper's colours as WallpaperManager reports them; null = none (LockWidget falls back to light) */
    @Implements(WallpaperManager::class)
    class ShadowLockWallpaper : ShadowWallpaperManager() {

        @Implementation
        protected fun getWallpaperColors(which: Int): WallpaperColors? = if (which == WallpaperManager.FLAG_LOCK) lockColors else null

        companion object {

            @JvmStatic var lockColors: WallpaperColors? = null
        }
    }

    enum class Wallpaper(val label: String, val colors: WallpaperColors, val top: Int, val bottom: Int) {
        /** black lock screen -> light type (palette LIGHT), weak scrim */
        DARK("darkwp", WallpaperColors(Color.valueOf(Color.BLACK), null, null, WallpaperColors.HINT_SUPPORTS_DARK_THEME), 0xFF000000.toInt(), 0xFF101418.toInt()),

        /** bright wallpaper -> ink type (palette INK) */
        LIGHT("lightwp", WallpaperColors(Color.valueOf(0xFFEFF1F4.toInt()), null, null, WallpaperColors.HINT_SUPPORTS_DARK_TEXT), 0xFFF4F1EA.toInt(), 0xFFD6E2F0.toInt())
    }

    /** One display state, everything the widget reads */
    data class State(
        val name: String,
        val bgMgdl: Double?,
        val ageMin: Long = 0,
        val arrow: TrendArrow? = TrendArrow.FLAT,
        val bolusIob: Double = 2.95,
        val cob: Double = 0.0,
        val mode: RM.Mode = RM.Mode.CLOSED_LOOP,
        val modeMinutes: Long = 0,
        val pumpSuspended: Boolean = false,
        val loopAgoMin: Long = 2,
        /** temp target (mg/dL) and its minutes left */
        val tt: Pair<Double, Long>? = null,
        /** a zero temp basal running for this many minutes */
        val zeroTempMin: Long? = null,
        val tir24h: Int? = 93
    )

    /** [cut] = a defect; false = an item the one-line text left out by design (reported, not failed) */
    data class Finding(val what: String, val rect: Rect?, val cut: Boolean = true)

    data class Rendered(val root: ViewGroup, val tier: Tier, val kind: PaletteKind, val views: RemoteViews)

    private val zone: ZoneId = ZoneId.of("Europe/Zurich")

    /** Fri 27 Nov 2026 23:51, a fixed test time */
    private val now = ZonedDateTime.of(2026, 11, 27, 23, 51, 0, 0, zone).toInstant().toEpochMilli()
    private val min = 60_000L
    private val outDir: File? = System.getenv("KUSI_CLIPAUDIT_OUT")?.takeIf { it.isNotBlank() }?.let { File(it).also { d -> d.mkdirs() } }
    private val summary = StringBuilder()

    private lateinit var savedZone: TimeZone

    @Before fun setUp() {
        savedZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
    }

    @After fun tearDown() {
        TimeZone.setDefault(savedZone)
        ShadowLockWallpaper.lockColors = null
        RuntimeEnvironment.setFontScale(1.0f)
    }

    // ------------------------------------------------------------------------------------------------ the matrix

    /** mmol/L as shown -> mg/dL that rounds to it with the 4.x factor (18.01559) */
    private fun mmol(v: Double) = v * 18.01559

    private val states = listOf(
        State("inrange71-flat", mmol(7.1)),
        State("rising99", mmol(9.9), arrow = TrendArrow.FORTY_FIVE_UP),
        // 9,9 ->, now, IOB 2,95 U as on a 3.4 lock screen; with carbs on board, which makes 192 x 99 fall back to S
        State("flat99", mmol(9.9)),
        State("flat99-cob", mmol(9.9), cob = 32.0),
        State("low34-falling", mmol(3.4), arrow = TrendArrow.SINGLE_DOWN, bolusIob = 0.4),
        State("low34-fallingfast", mmol(3.4), arrow = TrendArrow.DOUBLE_DOWN, bolusIob = 0.4),
        State("urgent28", mmol(2.8), arrow = TrendArrow.FORTY_FIVE_DOWN, bolusIob = 0.15),
        State("low34-zerobasal", mmol(3.4), arrow = TrendArrow.FORTY_FIVE_DOWN, bolusIob = 0.4, zeroTempMin = 65),
        State("high142", mmol(14.2), ageMin = 2, arrow = TrendArrow.FORTY_FIVE_UP, bolusIob = 3.46),
        State("veryhigh222-up2", mmol(22.2), arrow = TrendArrow.DOUBLE_UP, bolusIob = 8.4),
        State("stale17", mmol(9.9), ageMin = 17),
        State("stale17-loopstalled", mmol(9.9), ageMin = 17, loopAgoMin = 47),
        State("nodata45", mmol(9.9), ageMin = 45, loopAgoMin = 45),
        State("nodata45-afterlow", mmol(3.4), ageMin = 45, loopAgoMin = 3),
        State("nodata-yesterday", mmol(5.8), ageMin = 24 * 60 + 11, loopAgoMin = 24 * 60),
        State("neverbg", null, bolusIob = 0.0, tir24h = null),
        State("loopdisabled", mmol(7.1), mode = RM.Mode.DISABLED_LOOP),
        State("pumpsuspended", mmol(7.1), mode = RM.Mode.SUSPENDED_BY_PUMP, modeMinutes = 30, pumpSuspended = true),
        State("pumpdisconnected", mmol(7.1), mode = RM.Mode.DISCONNECTED_PUMP, modeMinutes = 60),
        State("loopstalled47", mmol(7.1), loopAgoMin = 47),
        State("temptarget", mmol(7.1), tt = mmol(8.0) to 65L),
        State("longiob1235", mmol(9.9), arrow = TrendArrow.FORTY_FIVE_UP, bolusIob = 12.35),
        State("cob45", mmol(7.1), cob = 45.0)
    )

    /** One UI lock screen (192 x 99, a 3 x 1 slot), the provider's minimum, LockStar's default, home screens */
    private val sizes = listOf(160 to 72, 192 to 80, 192 to 99, 256 to 99, 280 to 99, 250 to 110, 360 to 170, 406 to 207, 359 to 274)
    private val languages = listOf("de", "en")
    private val fontScales = listOf(1.0f, 1.15f, 1.3f)

    @Test
    fun `every state, size, wallpaper, language and font scale - nothing cut, nothing overlapping`() {
        val failures = mutableListOf<String>()
        var cases = 0
        summary.append("state\twallpaper\tsize\tlang\tfontScale\tlayout\tdrawnScale\ttextScale\tslackW_dp\tslackH_dp\tproblems\n")
        for (lang in languages) {
            setLanguage(lang)
            for (fs in fontScales) {
                RuntimeEnvironment.setFontScale(fs)
                for (s in states) for ((w, h) in sizes) for (wp in Wallpaper.entries) {
                    cases++
                    if (cases % 100 == 0) Runtime.getRuntime().let { rt -> println("LOCK CLIP AUDIT: $cases cases, heap used ${(rt.totalMemory() - rt.freeMemory()) / 1_048_576} MB") }
                    val name = "${s.name}-${wp.label}_${w}x${h}_${lang}_${fs}"
                    val r = renderReal(s, w, h, wp)
                    val found = audit(r.root)
                    png(r.root, wp, found, "$name.png")
                    val (slackW, slackH) = slack(r.views, w, h)
                    summary.append("${s.name}\t${wp.label}\t${w}x$h\t$lang\t$fs\t${r.tier}/${r.kind}\t${"%.2f".format(Locale.ROOT, drawnScale(r))}\t${"%.2f".format(Locale.ROOT, textScale(r))}\t${"%.1f".format(Locale.ROOT, slackW)}\t${"%.1f".format(Locale.ROOT, slackH)}\t${found.joinToString(" | ") { (if (it.cut) "CUT " else "LEFT OUT ") + it.what }}\n")
                    val cuts = found.filter { it.cut }
                    if (cuts.isNotEmpty()) failures += "$name (${r.tier}/${r.kind}): " + cuts.joinToString("; ") { it.what }
                }
            }
        }
        outDir?.let { File(it, "summary.tsv").writeText(summary.toString()) }
        println("LOCK CLIP AUDIT: $cases cases, ${failures.size} with problems")
        assertWithMessage("cut or overlapping texts in ${failures.size} of $cases cases:\n" + failures.joinToString("\n")).that(failures).isEmpty()
    }

    // ------------------------------------------------------------------------------------------------ the check proves itself

    /** A tier the fitter would never pick at this size, rendered anyway: the audit must see what is cut */
    private fun renderUnfitted(s: State, tier: Tier, wDp: Int, hDp: Int): ViewGroup {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val texts = LockWidgetRenderer.texts(ctx)
        val input = LockWidgetLogic.Input(
            now = now, bgMgdl = s.bgMgdl, bgTimestamp = now - s.ageMin * min, arrow = s.arrow, mmol = true, iob = s.bolusIob,
            cob = s.cob, aps = true, lastLoopRun = now - s.loopAgoMin * min, tir24h = s.tir24h
        )
        val model = LockWidgetLogic.build(input, tier, LockWidgetLogic.LIGHT, texts)
        val click = PendingIntent.getActivity(ctx, 1, Intent(ctx, Activity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val views = LockWidgetRenderer.build(ctx, model, tier, LockWidgetLogic.LIGHT, texts, LockWidgetLogic.SCRIM_ALPHA_DARK, 1f, click)
        return layOut(views.apply(ctx, FrameLayout(ctx)), wDp, hDp)
    }

    @Test
    fun `self check - L digits in the smallest slot are reported as cut`() {
        val root = renderUnfitted(State("x", mmol(22.2), arrow = TrendArrow.DOUBLE_UP), Tier.L, 160, 72)
        val found = audit(root)
        png(root, Wallpaper.DARK, found, "selfcheck-L-in-160x72.png")
        assertThat(found.filter { it.cut }.map { it.what }.any { it.contains("lock_bg") }).isTrue()
    }

    @Test
    fun `self check - M with a third line at 192 x 99 is reported as cut at the bottom`() {
        // 3.4 and 4.x step down to S here (the third line does not fit): this is what M would look like
        val root = renderUnfitted(State("x", mmol(9.9), cob = 32.0), Tier.M, 192, 99)
        val found = audit(root)
        png(root, Wallpaper.DARK, found, "selfcheck-M-line3-in-192x99.png")
        assertThat(found.filter { it.cut }.map { it.what }.any { it.contains("lock_line3") }).isTrue()
    }

    @Test
    fun `self check - overlapping texts are reported`() {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val root = FrameLayout(ctx)
        fun tv(t: String, top: Int) = TextView(ctx).apply {
            text = t; textSize = 20f; includeFontPadding = false; setTextColor(Color.WHITE)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = top }
        }
        root.addView(tv("9,9", 0))
        root.addView(tv("IOB 2,95 U", 20))
        layOut(root, 192, 99)
        val found = audit(root)
        assertThat(found.map { it.what }.any { it.startsWith("overlap") }).isTrue()
    }

    /**
     * The hook of the "j" in "jetzt" reaches left of the line's origin. The layouts let it draw into the column's padding
     * (lock_column: clipChildren / clipToPadding false). Clipped at the line's bounds again, as up to r6 (and 3.4), the
     * audit has to see the cut, in both palettes, in the 192 x 99 slot.
     */
    @Test
    fun `self check - a column that clips its lines cuts the j of jetzt`() {
        setLanguage("de")
        for (wp in Wallpaper.entries) {
            val r = renderReal(State("x", mmol(9.9)), 192, 99, wp)
            assertWithMessage("${wp.label} as shipped").that(audit(r.root).filter { it.cut }).isEmpty()
            val column = r.root.findViewById<ViewGroup>(R.id.lock_column)
            column.clipChildren = true
            column.clipToPadding = true
            val found = audit(r.root)
            png(r.root, wp, found, "selfcheck-clipping-column-${wp.label}_192x99_de_1.0.png")
            assertWithMessage(wp.label).that(found.filter { it.cut }.map { it.what }.any { it.startsWith("lock_meta \"jetzt") }).isTrue()
        }
    }

    /**
     * Drawing the "j" whole must not cost line width. A 3dp start padding on the lines (tried first in r8) left out
     * "·  zuletzt im Ziel 5,8" here, which fits whole without it.
     */
    @Test
    fun `drawing the j whole costs no line width - no data since yesterday at 256 x 99 shows its whole line`() {
        setLanguage("de")
        RuntimeEnvironment.setFontScale(1.0f)
        for (wp in Wallpaper.entries) {
            val r = renderReal(State("x", mmol(5.8), ageMin = 24 * 60 + 11, loopAgoMin = 24 * 60), 256, 99, wp)
            val found = audit(r.root)
            assertWithMessage(wp.label).that(found).isEmpty()
            val meta = r.root.findViewById<TextView>(R.id.lock_meta)
            assertThat(meta.text.toString().replace(' ', ' ')).contains("zuletzt im Ziel 5,8")
            for (id in listOf(R.id.lock_meta, R.id.lock_line3, R.id.lock_line4)) {
                val line = r.root.findViewById<TextView>(id)
                assertWithMessage("${name(line)} padding").that(line.paddingLeft + line.paddingRight).isEqualTo(0)
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ rules: review renders

    /** The text a one-line view draws: up to where its line breaks (a left-out item is not drawn); null = not shown */
    private fun drawnText(root: ViewGroup, id: Int): String? {
        val tv = root.findViewById<TextView>(id)?.takeIf { shown(it, root) && it.text.isNotEmpty() } ?: return null
        val layout = tv.layout ?: return tv.text.toString().replace(' ', ' ')
        val lines = minOf(layout.lineCount, tv.maxLines.takeIf { it > 0 } ?: Int.MAX_VALUE)
        return tv.text.substring(0, layout.getLineEnd(lines - 1)).trimEnd().replace(' ', ' ')
    }

    /** Colour of the first run of a line (its ForegroundColorSpan), null = not shown */
    private fun firstColor(root: ViewGroup, id: Int): Int? {
        val tv = root.findViewById<TextView>(id)?.takeIf { shown(it, root) && it.text.isNotEmpty() } ?: return null
        val sp = tv.text as? android.text.Spanned ?: return tv.currentTextColor
        return sp.getSpans(0, sp.length, android.text.style.ForegroundColorSpan::class.java).minByOrNull { sp.getSpanStart(it) }?.foregroundColor
    }

    /** The states of the lock widget rules: LW03 (loop age 6′ / 15′) and LW04 (German small slots keep "seit …") */
    private val ruleStates = listOf(
        State("loop05", mmol(7.1), loopAgoMin = 5),
        State("loop06", mmol(7.1), loopAgoMin = 6),
        State("loop14", mmol(7.1), loopAgoMin = 14),
        State("loop15", mmol(7.1), loopAgoMin = 15),
        State("loop23", mmol(7.1), loopAgoMin = 23),
        State("loop30", mmol(7.1), loopAgoMin = 30),
        State("stale17-loop17", mmol(9.9), ageMin = 17, loopAgoMin = 17),
        State("nodata45-loop20", mmol(9.9), ageMin = 45, loopAgoMin = 20)
    )

    /** LockStar's slot (192 x 99: S as soon as there is a third line), M and L (LockStar's default) at font scale 1 */
    private val ruleSizes = listOf(Triple(192, 99, 1.0f), Triple(280, 120, 1.0f), Triple(359, 274, 1.0f))

    /** No data since yesterday / the day before in small slots at a larger font (LW04) */
    private val lw04States = listOf(
        State("nodata-yesterday", mmol(5.8), ageMin = 24 * 60 + 11, loopAgoMin = 24 * 60),
        State("nodata-2days", mmol(5.8), ageMin = 2 * 24 * 60 + 11, loopAgoMin = 2 * 24 * 60)
    )
    private val lw04Sizes = listOf(Triple(160, 110, 1.15f), Triple(176, 110, 1.15f), Triple(192, 120, 1.3f), Triple(192, 99, 1.0f))

    /**
     * LW03 and LW04 as the real provider draws them (text up to its break, colour of the first run), nothing cut:
     *  - the loop age is amber from 6′ and red from 15′, as on Calm home and the watch (up to LW03 15′ / 30′); an old
     *    reading names the stalled loop from 15′, in M on its own line above the IOB, or on one line with the IOB where
     *    two lines do not fit (no data the other way round), so M stays M with the loop and the IOB;
     *  - German "no data since yesterday" in small slots at a larger font keeps "seit gestern 23:39" below "KEINE DATEN"
     *    (up to LW04 only "KEINE DATEN" was drawn there).
     */
    @Test
    fun `lock widget rules - the real provider draws loop age 6 and 15 minutes and keeps seit gestern (LW03, LW04)`() {
        val pal = LockWidgetLogic.LIGHT
        data class Case(val s: State, val w: Int, val h: Int, val fs: Float, val tier: Tier, val meta: String?, val metaColor: Int?,
                        val line3: String?, val line3Color: Int?, val line4: String? = null)

        val byName = (ruleStates + lw04States).associateBy { it.name }
        val de = listOf( // KUSI IF05: "IE" in German
            Case(byName.getValue("loop05"), 192, 99, 1f, Tier.M, "jetzt  ·  IOB 2,95 IE", pal.txt2, null, null),
            Case(byName.getValue("loop06"), 192, 99, 1f, Tier.S, "Loop seit 6′", pal.high, null, null),
            Case(byName.getValue("loop14"), 359, 274, 1f, Tier.L, "jetzt  ·  IOB 2,95 IE", pal.txt2, "Loop seit 14′", pal.high, "Im Ziel 24 h  93 %"),
            Case(byName.getValue("loop15"), 192, 99, 1f, Tier.S, "Loop steht seit 15′", pal.low, null, null),
            Case(byName.getValue("loop23"), 280, 120, 1f, Tier.M, "jetzt  ·  IOB 2,95 IE", pal.txt2, "Loop steht seit 23′", pal.low),
            Case(byName.getValue("stale17-loop17"), 359, 274, 1f, Tier.L, "vor 17′  ·  zuletzt im Ziel", pal.low, "Loop steht seit 17′", pal.low, "IOB 2,95 IE"),
            // M, short and wide: loop and IOB share line 3, so the slot stays M
            Case(byName.getValue("stale17-loop17"), 280, 120, 1f, Tier.M, "vor 17′  ·  zuletzt im Ziel", pal.low, "Loop steht seit 17′  ·  IOB 2,95 IE", pal.low),
            // M, narrow and tall: one line would be too wide, two lines fit (LW03 review F1: was S, without loop and IOB)
            Case(byName.getValue("stale17-loop17"), 210, 180, 1f, Tier.M, "vor 17′  ·  zuletzt im Ziel", pal.low, "Loop steht seit 17′", pal.low, "IOB 2,95 IE"),
            Case(byName.getValue("stale17-loop17"), 219, 240, 1f, Tier.M, "vor 17′  ·  zuletzt im Ziel", pal.low, "Loop steht seit 17′", pal.low, "IOB 2,95 IE"),
            Case(byName.getValue("nodata45-loop20"), 359, 274, 1f, Tier.L, "seit 23:05  ·  Loop steht", pal.txt1, "zuletzt im Ziel 9,9", pal.txt2, "IOB 2,95 IE"),
            // no data in M: one line where it fits (280 x 120), two where it is too wide (240 x 150; was S)
            Case(byName.getValue("nodata45-loop20"), 280, 120, 1f, Tier.M, "seit 23:05  ·  Loop steht", pal.txt1, "zuletzt im Ziel 9,9  ·  IOB 2,95 IE", pal.txt2),
            Case(byName.getValue("nodata45-loop20"), 240, 150, 1f, Tier.M, "seit 23:05  ·  Loop steht", pal.txt1, "zuletzt im Ziel 9,9", pal.txt2, "IOB 2,95 IE"),
            Case(byName.getValue("nodata-yesterday"), 160, 110, 1.15f, Tier.S, "KEINE DATEN", pal.txt1, "seit gestern 23:39", pal.txt1),
            Case(byName.getValue("nodata-yesterday"), 176, 110, 1.15f, Tier.S, "KEINE DATEN", pal.txt1, "seit gestern 23:39", pal.txt1),
            Case(byName.getValue("nodata-yesterday"), 192, 120, 1.3f, Tier.S, "KEINE DATEN", pal.txt1, "seit gestern 23:39", pal.txt1),
            Case(byName.getValue("nodata-2days"), 160, 110, 1.15f, Tier.S, "KEINE DATEN", pal.txt1, "seit 25.11. 23:39", pal.txt1)
        )
        val en = listOf(
            Case(byName.getValue("loop06"), 192, 99, 1f, Tier.S, "Loop 6′ ago", pal.high, null, null),
            Case(byName.getValue("loop15"), 192, 99, 1f, Tier.S, "Loop stalled for 15′", pal.low, null, null),
            Case(byName.getValue("stale17-loop17"), 359, 274, 1f, Tier.L, "17′ ago  ·  last in range", pal.low, "Loop stalled for 17′", pal.low, "IOB 2,95 U"),
            Case(byName.getValue("stale17-loop17"), 280, 120, 1f, Tier.M, "17′ ago  ·  last in range", pal.low, "Loop stalled for 17′  ·  IOB 2,95 U", pal.low),
            Case(byName.getValue("stale17-loop17"), 210, 180, 1f, Tier.M, "17′ ago  ·  last in range", pal.low, "Loop stalled for 17′", pal.low, "IOB 2,95 U")
        )
        val failures = mutableListOf<String>()
        for ((lang, cases) in listOf("de" to de, "en" to en)) {
            setLanguage(lang)
            for (c in cases) {
                RuntimeEnvironment.setFontScale(c.fs)
                val r = renderReal(c.s, c.w, c.h, Wallpaper.DARK)
                val name = "${c.s.name} ${c.w}x${c.h} $lang ${c.fs}"
                val cuts = audit(r.root).filter { it.cut }
                if (cuts.isNotEmpty()) failures += "$name: " + cuts.joinToString("; ") { it.what }
                assertWithMessage("$name tier").that(r.tier).isEqualTo(c.tier)
                assertWithMessage("$name meta").that(drawnText(r.root, R.id.lock_meta)).isEqualTo(c.meta)
                assertWithMessage("$name meta colour").that(firstColor(r.root, R.id.lock_meta)).isEqualTo(c.metaColor)
                assertWithMessage("$name line 3").that(drawnText(r.root, R.id.lock_line3)).isEqualTo(c.line3)
                assertWithMessage("$name line 3 colour").that(firstColor(r.root, R.id.lock_line3)).isEqualTo(c.line3Color)
                assertWithMessage("$name line 4").that(drawnText(r.root, R.id.lock_line4)).isEqualTo(c.line4)
            }
        }
        RuntimeEnvironment.setFontScale(1.0f)
        assertWithMessage(failures.joinToString("\n")).that(failures).isEmpty()
    }

    /**
     * Review renders of the lock widget rules through the real provider, only when KUSI_LOCKRULES_OUT is set:
     * <state>_<w>x<h>_<lang>_<fontScale>.png (dark wallpaper, every render audited, cuts framed red) and index.tsv with
     * the tier and the text and first colour of every drawn line. Renders whatever the code does, so the same test
     * renders the code before and after a change. Display only.
     */
    @Test
    fun `lock widget rules - review renders`() {
        val dir = System.getenv("KUSI_LOCKRULES_OUT")?.takeIf { it.isNotBlank() }?.let { File(it).also { d -> d.mkdirs() } }
        org.junit.Assume.assumeTrue("KUSI_LOCKRULES_OUT not set: the review renders are skipped", dir != null)
        val pal = LockWidgetLogic.LIGHT
        fun colorName(c: Int?): String = when (c) {
            null         -> "-"
            pal.high     -> "amber"
            pal.low      -> "red"
            pal.txt1     -> "txt1"
            pal.txt2     -> "txt2"
            pal.txt3     -> "txt3"
            pal.ins      -> "blue"
            else         -> "#%08X".format(c)
        }
        val index = StringBuilder("file\tstate\tsize\tlang\tfontScale\ttier\tpill\tbg\tmeta\tmetaColour\tline3\tline3Colour\tline4\tcuts\n")
        val cases = ruleStates.flatMap { s -> ruleSizes.map { s to it } } + lw04States.flatMap { s -> lw04Sizes.map { s to it } }
        for (lang in languages) {
            setLanguage(lang)
            for ((s, size) in cases) {
                val (w, h, fs) = size
                RuntimeEnvironment.setFontScale(fs)
                val r = renderReal(s, w, h, Wallpaper.DARK)
                val found = audit(r.root)
                val file = "${s.name}_${w}x${h}_${lang}_$fs.png"
                png(r.root, Wallpaper.DARK, found, file, dir)
                fun t(id: Int) = drawnText(r.root, id) ?: "-"
                index.append(
                    "$file\t${s.name}\t${w}x$h\t$lang\t$fs\t${r.tier}\t${t(R.id.lock_pill)}\t${t(R.id.lock_bg)}\t${t(R.id.lock_meta)}\t" +
                        "${colorName(firstColor(r.root, R.id.lock_meta))}\t${t(R.id.lock_line3)}\t${colorName(firstColor(r.root, R.id.lock_line3))}\t" +
                        "${t(R.id.lock_line4)}\t${found.filter { it.cut }.joinToString(" | ") { it.what }.ifEmpty { "-" }}\n"
                )
            }
        }
        RuntimeEnvironment.setFontScale(1.0f)
        File(dir, "index.tsv").writeText(index.toString())
    }

    // ------------------------------------------------------------------------------------------------ provider, update

    private val androidNs = "http://schemas.android.com/apk/res/android"

    private fun provider(): android.content.res.XmlResourceParser {
        val xml = RuntimeEnvironment.getApplication().resources.getXml(R.xml.kusi_widget_lock_info)
        while (xml.next() != org.xmlpull.v1.XmlPullParser.START_TAG) Unit
        assertThat(xml.name).isEqualTo("appwidget-provider")
        return xml
    }

    /**
     * The placed lock widget survives the update only under the same component and with sizes its slot still allows:
     * 3.4.2.6 (ui/src/main/AndroidManifest.xml, ui/src/main/res/xml/widget_lock_info.xml): app.aaps.ui.widget.LockWidget,
     * min 160 x 80, minResize 160 x 72, category home_screen | keyguard.
     */
    @Test
    fun `provider - the 3_4 component name and sizes`() {
        assertThat(LockWidget::class.java.name).isEqualTo("app.aaps.ui.widget.LockWidget")
        val xml = provider()
        val a = (0 until xml.attributeCount).associate { xml.getAttributeName(it) to xml.getAttributeValue(it) }
        assertThat(a["minWidth"]).isEqualTo("160.0dip")
        assertThat(a["minHeight"]).isEqualTo("80.0dip")
        assertThat(a["minResizeWidth"]).isEqualTo("160.0dip")
        assertThat(a["minResizeHeight"]).isEqualTo("72.0dip")
        // home_screen | keyguard
        assertThat(xml.getAttributeIntValue(androidNs, "widgetCategory", 0)).isEqualTo(3)
    }

    /**
     * Right after the app update the system drops the widget's last views and the host shows the provider's initial
     * (keyguard) layout until the new app renders. It must show no number: no stale BG, no preview "6,4".
     */
    @Test
    fun `first start after the update - the initial layout shows no value`() {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val xml = provider()
        for (key in listOf("initialKeyguardLayout", "initialLayout")) {
            val id = xml.getAttributeResourceValue(androidNs, key, 0)
            assertWithMessage(key).that(id).isEqualTo(R.layout.kusi_widget_lock_l_light)
            val root = layOut(RemoteViews(ctx.packageName, id).apply(ctx, FrameLayout(ctx)), 192, 99)
            png(root, Wallpaper.DARK, emptyList(), "firststart-$key-darkwp_192x99_de_1.0.png")
            val shownTexts = mutableListOf<String>()
            fun walk(v: View) {
                if (v.visibility != View.VISIBLE) return
                if (v is TextView && v.text.isNotEmpty()) shownTexts += v.text.toString()
                if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(root)
            assertWithMessage(key).that(shownTexts).isEmpty()
        }
    }

    /** The widget picker's preview (L tier, sample values) at One UI's 4 x 2 home cells and LockStar's default */
    @Test
    fun `picker preview - nothing cut`() {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val failures = mutableListOf<String>()
        for (lang in languages) {
            setLanguage(lang)
            for ((w, h) in listOf(325 to 207, 359 to 274)) {
                val root = layOut(RemoteViews(ctx.packageName, R.layout.kusi_widget_lock_preview).apply(ctx, FrameLayout(ctx)), w, h)
                val found = audit(root)
                png(root, Wallpaper.DARK, found, "preview-darkwp_${w}x${h}_${lang}_1.0.png")
                if (found.any { it.cut }) failures += "preview ${w}x$h $lang: " + found.filter { it.cut }.joinToString("; ") { it.what }
            }
        }
        assertWithMessage(failures.joinToString("\n")).that(failures).isEmpty()
    }

    // ------------------------------------------------------------------------------------------------ rendering

    private fun setLanguage(lang: String) {
        RuntimeEnvironment.setQualifiers(if (lang == "de") "+de-rDE" else "+en")
    }

    private fun set(target: Any, name: String, value: Any?) {
        val f = target.javaClass.getDeclaredField(name)
        f.isAccessible = true
        f.set(target, value)
    }

    /** The state the mocks answer with (the mocks are made once: thousands of fresh mocks run the test JVM out of heap) */
    private var cur = State("none", null)

    /** [LockWidget] wired to read-only mocks of everything it reads, answering from [cur] */
    private val widget: LockWidget by lazy {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val w = LockWidget()
        val profile: EffectiveProfile = mock()
        whenever(profile.getBasal(any<Long>())).thenReturn(0.8)
        val profileFunction: ProfileFunction = mock()
        profileFunction.stub { onBlocking { getProfile() } doReturn profile }
        whenever(profileFunction.getUnits()).thenReturn(GlucoseUnit.MMOL)
        val lastBgData: LastBgData = mock()
        whenever(lastBgData.lastBg()).thenAnswer {
            cur.bgMgdl?.let { InMemoryGlucoseValue(timestamp = now - cur.ageMin * min - 20_000L, value = it, trendArrow = cur.arrow ?: TrendArrow.NONE) }
        }
        val trend: TrendCalculator = mock()
        whenever(trend.getTrendArrow(anyOrNull())).thenAnswer { cur.arrow }
        val ui: UiInteraction = mock()
        whenever(ui.mainActivity).thenReturn(Activity::class)
        val dateUtil: DateUtil = mock()
        whenever(dateUtil.now()).thenReturn(now)
        val pump: PumpWithConcentration = mock()
        whenever(pump.isSuspended()).thenAnswer { cur.pumpSuspended }
        val activePlugin: ActivePlugin = mock()
        whenever(activePlugin.activePump).thenReturn(pump)
        val iob: IobCobCalculator = mock()
        iob.stub {
            onBlocking { calculateIobFromBolus() } doAnswer { IobTotal(now, iob = cur.bolusIob) }
            onBlocking { calculateIobFromTempBasalsIncludingConvertedExtended() } doAnswer { IobTotal(now, basaliob = 0.0) }
            onBlocking { getCobInfo(any()) } doAnswer { CobInfo(now, cur.cob, 0.0) }
        }
        whenever(iob.ads).thenReturn(mock())
        val loop: Loop = mock()
        whenever(loop.lastRun).thenAnswer { Loop.LastRun().also { it.lastAPSRun = now - cur.loopAgoMin * min } }
        val config: Config = mock()
        whenever(config.appInitialized).thenReturn(true)
        whenever(config.APS).thenReturn(true)
        val persistence: PersistenceLayer = mock()
        persistence.stub {
            onBlocking { getRunningModeActiveAt(any()) } doAnswer { RM(timestamp = now - 10 * min, mode = cur.mode, duration = cur.modeMinutes * min) }
            onBlocking { getTemporaryTargetActiveAt(any()) } doAnswer {
                cur.tt?.let { (mgdl, left) -> TT(timestamp = now - 10 * min, reason = TT.Reason.ACTIVITY, highTarget = mgdl, lowTarget = mgdl, duration = (left + 10) * min) }
            }
            onBlocking { getNewestBolusOfType(any()) } doReturn null
        }
        val tbr: ProcessedTbrEbData = mock()
        tbr.stub {
            onBlocking { getTempBasalIncludingConvertedExtended(any()) } doAnswer {
                cur.zeroTempMin?.let { TB(timestamp = now - it * min, type = TB.Type.NORMAL, isAbsolute = true, rate = 0.0, duration = 120 * min) }
            }
        }
        val statsCache: WidgetStatsCache = mock()
        whenever(statsCache.stats).thenAnswer { WidgetStatsCache.Stats(tir24h = cur.tir24h) }

        set(w, "profileFunction", profileFunction); set(w, "lastBgData", lastBgData); set(w, "trendCalculator", trend)
        set(w, "uiInteraction", ui); set(w, "dateUtil", dateUtil); set(w, "aapsLogger", mock<AAPSLogger>())
        set(w, "activePlugin", activePlugin); set(w, "iobCobCalculator", iob); set(w, "loop", loop); set(w, "config", config)
        set(w, "persistenceLayer", persistence); set(w, "statsCache", statsCache); set(w, "processedTbrEbData", tbr)
        set(w, "appContext", ctx)
        w
    }

    /** The size the host reports for [cur] */
    private var curW = 0
    private var curH = 0

    /** A host with one fixed slot, like One UI's lock screen: min = max, one entry in the size list */
    private val manager: AppWidgetManager by lazy {
        val mgr: AppWidgetManager = mock()
        whenever(mgr.getAppWidgetIds(any<ComponentName>())).thenReturn(intArrayOf(1))
        whenever(mgr.getAppWidgetOptions(1)).thenAnswer {
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, curW)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, curW)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, curH)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, curH)
                putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(curW.toFloat(), curH.toFloat())))
            }
        }
        mgr
    }

    /** The widget as the host shows it: rendered by [LockWidget] for a host that reports exactly [wDp] x [hDp] */
    private fun renderReal(s: State, wDp: Int, hDp: Int, wp: Wallpaper): Rendered {
        val ctx: Context = RuntimeEnvironment.getApplication()
        ShadowLockWallpaper.lockColors = wp.colors
        cur = s
        val w = widget
        val mgr = manager
        curW = wDp
        curH = hDp
        clearInvocations(mgr)
        w.onUpdate(ctx, mgr, intArrayOf(1))
        val cap = argumentCaptor<RemoteViews>()
        verify(mgr, timeout(15_000)).updateAppWidget(eq(1), cap.capture())
        val views = cap.firstValue
        val (tier, kind) = Tier.entries.flatMap { t -> PaletteKind.entries.map { k -> t to k } }
            .first { (t, k) -> LockWidgetRenderer.layout(t, k) == views.layoutId }
        return Rendered(layOut(views.apply(ctx, FrameLayout(ctx)), wDp, hDp), tier, kind, views)
    }

    private fun density() = RuntimeEnvironment.getApplication().resources.displayMetrics.density

    private fun layOut(view: View, wDp: Int, hDp: Int): ViewGroup {
        val d = density()
        val pw = (wDp * d).roundToInt()
        val ph = (hDp * d).roundToInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, pw, ph)
        return view as ViewGroup
    }

    // ------------------------------------------------------------------------------------------------ the audit

    private fun shown(v: View, root: View): Boolean {
        var c: View? = v
        while (c != null) {
            if (c.visibility != View.VISIBLE) return false
            if (c === root) return true
            c = c.parent as? View
        }
        return true
    }

    private fun name(v: View): String = if (v.id == View.NO_ID) v.javaClass.simpleName else v.resources.getResourceEntryName(v.id)

    /** [r] (in [v]'s coordinates) in [root]'s coordinates */
    private fun toRoot(root: ViewGroup, v: View, r: Rect): Rect {
        val out = Rect(r)
        if (v !== root) root.offsetDescendantRectToMyCoords(v, out)
        return out
    }

    private fun intersect(a: Rect, b: Rect): Rect {
        val r = Rect(a)
        return if (r.intersect(b)) r else Rect()
    }

    /**
     * What [v] can draw into, in widget coordinates: [own] (in [v]'s coordinates) cut by every ancestor - a parent with
     * clipChildren clips its child to the child's bounds, one with clipToPadding (and padding) to its padding box -
     * and by the widget bounds, where the host clips.
     */
    private fun drawArea(root: ViewGroup, v: View, own: Rect): Rect {
        var r = toRoot(root, v, own)
        var child: View = v
        var p = v.parent
        while (p is ViewGroup) {
            if (p.clipChildren) r = intersect(r, toRoot(root, child, Rect(0, 0, child.width, child.height)))
            if (p.clipToPadding && (p.paddingLeft or p.paddingTop or p.paddingRight or p.paddingBottom) != 0)
                r = intersect(r, toRoot(root, p, Rect(p.paddingLeft, p.paddingTop, p.width - p.paddingRight, p.height - p.paddingBottom)))
            if (p === root) break
            child = p
            p = p.parent
        }
        return intersect(r, Rect(0, 0, root.width, root.height))
    }

    /** The rectangle TextView.onDraw clips its text to (no scrolling): the padded box, widened by the text shadow */
    private fun textClip(tv: TextView): Rect {
        val layout = tv.layout
        val vspace = tv.height - tv.extendedPaddingTop - tv.extendedPaddingBottom
        val maxScrollY = layout.height - vspace
        var l = tv.compoundPaddingLeft.toFloat()
        var t = 0f
        var r = (tv.width - tv.compoundPaddingRight).toFloat()
        var b = (tv.height - if (maxScrollY == 0) 0 else tv.extendedPaddingBottom).toFloat()
        if (tv.shadowRadius != 0f) {
            l += min(0f, tv.shadowDx - tv.shadowRadius)
            r += max(0f, tv.shadowDx + tv.shadowRadius)
            t += min(0f, tv.shadowDy - tv.shadowRadius)
            b += max(0f, tv.shadowDy + tv.shadowRadius)
        }
        return Rect(floor(l).toInt(), floor(t).toInt(), ceil(r).toInt(), ceil(b).toInt())
    }

    /**
     * Where the glyphs of [tv] land (in [tv]'s coordinates): its layout drawn without clip and without shadow, split at
     * the bottom of line [shownLines] - 1 into the shown lines and the lines maxLines leaves out (null when none).
     */
    private fun ink(tv: TextView, shownLines: Int): Pair<Rect?, Rect?> {
        val layout = tv.layout ?: return null to null
        val m = max(64, layout.height)
        val bmp = Bitmap.createBitmap(max(1, layout.width) + 2 * m, layout.height + 2 * m, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.translate(m.toFloat(), m.toFloat())
        val paint = tv.paint
        paint.clearShadowLayer()
        try {
            layout.draw(c)
        } finally {
            if (tv.shadowRadius > 0f) paint.setShadowLayer(tv.shadowRadius, tv.shadowDx, tv.shadowDy, tv.shadowColor)
        }
        val bw = bmp.width
        val bh = bmp.height
        val px = IntArray(bw * bh)
        bmp.getPixels(px, 0, bw, 0, 0, bw, bh)
        bmp.recycle()
        val split = m + layout.getLineBottom(shownLines - 1)
        fun box(from: Int, to: Int): Rect? {
            var l = Int.MAX_VALUE
            var t = Int.MAX_VALUE
            var r = Int.MIN_VALUE
            var b = Int.MIN_VALUE
            for (y in from until to) for (x in 0 until bw) {
                if ((px[y * bw + x] ushr 24) > 8) {
                    l = min(l, x); r = max(r, x); t = min(t, y); b = max(b, y)
                }
            }
            if (l == Int.MAX_VALUE) return null
            val ox = tv.totalPaddingLeft - tv.scrollX - m
            val oy = tv.totalPaddingTop - tv.scrollY - m
            return Rect(l + ox, t + oy, r + 1 + ox, b + 1 + oy)
        }
        return box(0, split) to (if (shownLines < layout.lineCount) box(split, bh) else null)
    }

    /** Fully inside, to the last anti-aliased pixel */
    private fun inside(inner: Rect, outer: Rect) =
        inner.left >= outer.left && inner.top >= outer.top && inner.right <= outer.right && inner.bottom <= outer.bottom

    /**
     * Everything shown that is cut or overlaps ([Finding.cut]), and the items a one-line text left out because they did not
     * fit (cut = false). Leaving out whole items at a " · " is the lock widget's design (LockWidgetLogic.SEP); a line
     * broken anywhere else, or a left-out line that still shows a sliver, is a cut.
     */
    fun audit(root: ViewGroup): List<Finding> {
        val found = mutableListOf<Finding>()
        val marks = mutableListOf<Pair<String, Rect>>()
        fun text(tv: TextView) {
            val n = name(tv)
            val t = tv.text.toString().replace('\u00A0', ' ')
            val layout = tv.layout ?: run { found += Finding("$n \"$t\": not laid out", null); return }
            val maxLines = tv.maxLines.takeIf { it > 0 } ?: Int.MAX_VALUE
            val shownLines = minOf(layout.lineCount, maxLines)
            for (i in 0 until layout.lineCount) if (layout.getEllipsisCount(i) > 0) found += Finding("$n \"$t\": line $i ellipsized", null)
            val contentW = tv.width - tv.compoundPaddingLeft - tv.compoundPaddingRight
            for (i in 0 until shownLines) {
                if (layout.getLineLeft(i) < -0.5f || layout.getLineRight(i) > contentW + 0.5f)
                    found += Finding("$n \"$t\": line $i spans ${layout.getLineLeft(i)}..${layout.getLineRight(i)} px, the view has $contentW", null)
            }
            val needH = layout.getLineBottom(shownLines - 1) + tv.compoundPaddingTop + tv.compoundPaddingBottom
            if (tv.height < needH) found += Finding("$n \"$t\": ${tv.height} px high, its lines need $needH", null)
            val area = drawArea(root, tv, textClip(tv))
            val (shownInk, leftOutInk) = ink(tv, shownLines)
            val inkRect = shownInk?.let { toRoot(root, tv, it) }
            if (inkRect != null && !inside(inkRect, area)) found += Finding("$n \"$t\": glyphs $inkRect cut, drawn area $area", inkRect)
            if (layout.lineCount > shownLines) {
                val shown = t.substring(0, layout.getLineEnd(shownLines - 1)).trimEnd()
                val rest = t.substring(layout.getLineEnd(shownLines - 1)).trimStart()
                if (rest.startsWith("·")) found += Finding("$n left out \"$rest\" (shows \"$shown\")", null, cut = false)
                else found += Finding("$n \"$t\": broken inside an item, shows \"$shown\"", inkRect)
                val hidden = leftOutInk?.let { toRoot(root, tv, it) }
                if (hidden != null && Rect.intersects(hidden, area)) found += Finding("$n: the left-out \"$rest\" shows a sliver ${intersect(hidden, area)}", intersect(hidden, area))
            }
            if (tv.background != null) {
                val box = toRoot(root, tv, Rect(0, 0, tv.width, tv.height))
                val boxArea = drawArea(root, tv, Rect(0, 0, tv.width, tv.height))
                if (!inside(box, boxArea)) found += Finding("$n \"$t\": background $box cut, drawn area $boxArea", box)
                marks += "$n \"$t\"" to box
            } else if (inkRect != null) marks += "$n \"$t\"" to inkRect
        }

        fun image(iv: ImageView) {
            val d = iv.drawable ?: return
            val n = name(iv)
            val rf = RectF(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
            iv.imageMatrix.mapRect(rf)
            val r = toRoot(root, iv, Rect(floor(rf.left).toInt() + iv.paddingLeft, floor(rf.top).toInt() + iv.paddingTop, ceil(rf.right).toInt() + iv.paddingLeft, ceil(rf.bottom).toInt() + iv.paddingTop))
            val area = drawArea(root, iv, Rect(0, 0, iv.width, iv.height))
            if (!inside(r, area)) found += Finding("$n: drawn at $r, drawn area $area", r)
            if (iv.id == R.id.lock_arrow) marks += n to r
        }

        fun walk(v: View) {
            if (!shown(v, root)) return
            when {
                v is TextView && v.text.isNotEmpty()                           -> text(v)
                v is ImageView && v.id != R.id.lock_scrim && v.id != View.NO_ID -> image(v)
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        for (i in marks.indices) for (j in i + 1 until marks.size) {
            if (Rect.intersects(marks[i].second, marks[j].second))
                found += Finding("overlap: ${marks[i].first} ${marks[i].second} and ${marks[j].first} ${marks[j].second}", intersect(marks[i].second, marks[j].second))
        }
        return found
    }

    /** Font scale the digits are drawn with (LockWidgetLogic clamps it at 1.15, and shrinks it where even S would be cut) */
    private fun drawnScale(r: Rendered): Float {
        val bg = r.root.findViewById<TextView>(R.id.lock_bg) ?: return Float.NaN
        return bg.textSize / density() / LockWidgetLogic.spec(r.tier).heroDp
    }

    /** Font scale the meta line is drawn with (capped at 1.3; smaller than the system's where fit() shrank S); NaN = no meta line */
    private fun textScale(r: Rendered): Float {
        val meta = r.root.findViewById<TextView>(R.id.lock_meta)?.takeIf { it.visibility == View.VISIBLE } ?: return Float.NaN
        return meta.textSize / density() / LockWidgetLogic.spec(r.tier).metaSp
    }

    /**
     * Room left over (dp): the widget minus what the column would take with no limit. Measured on a fresh copy of the
     * views: measuring the shown tree again without limit would leave its texts with one-line layouts in the old frames.
     */
    private fun slack(views: RemoteViews, wDp: Int, hDp: Int): Pair<Float, Float> {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val column = views.apply(ctx, FrameLayout(ctx)).findViewById<View>(R.id.lock_column) ?: return 0f to 0f
        column.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val d = density()
        return wDp - column.measuredWidth / d to hDp - column.measuredHeight / d
    }

    // ------------------------------------------------------------------------------------------------ PNG

    private fun png(root: View, wp: Wallpaper, found: List<Finding>, file: String, into: File? = outDir) {
        val dir = into ?: return
        val d = density()
        val pad = (14 * d).roundToInt()
        val bmp = Bitmap.createBitmap(root.width + 2 * pad, root.height + 2 * pad, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, bmp.height.toFloat(), wp.top, wp.bottom, Shader.TileMode.CLAMP)
        })
        c.save()
        c.translate(pad.toFloat(), pad.toFloat())
        root.draw(c)
        // the widget bounds, dashed
        c.drawRect(-0.5f, -0.5f, root.width + 0.5f, root.height + 0.5f, Paint().apply {
            style = Paint.Style.STROKE; strokeWidth = 1f; pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
            color = if (wp == Wallpaper.DARK) 0x66FFFFFF else 0x66000000
        })
        val red = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = 0xFFFF1744.toInt() }
        for (f in found) if (f.cut) f.rect?.let { c.drawRect(it, red) }
        c.restore()
        File(dir, file).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }
}
