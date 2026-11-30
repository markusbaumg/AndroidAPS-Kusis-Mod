package app.aaps.kusi.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import app.aaps.core.data.iob.CobInfo
import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.BS
import app.aaps.core.data.model.EPS
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TB
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.aps.APSResult
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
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
import app.aaps.kusi.widget.WidgetLogic.Block
import app.aaps.kusi.widgets.R
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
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
import java.io.File
import java.util.Locale
import org.robolectric.annotation.Config as RConfig

/**
 * Renders the real [KusiWidget] RemoteViews and lays them out with the framework's own layout and text code, at the
 * sizes a One UI launcher reports (5 columns: 406 x 207 dp at 2 rows, 406 x 321 dp at 3 rows).
 *
 * Guards the 27 Nov finding: with a young database (no 14 day mean / HbA1c rows) the history column was only 51 dp
 * high and dictated the height of the BG row, so the 64 dp BG digits lost their lower part and the decimal comma
 * ("7 1" instead of "7,1"), and the stale state lost its age line ("vor 17 Min.").
 *
 * The clipping audit (tests `audit ...`, 28 Nov) renders every state at every launcher size, in German and English
 * and at the font scales 1.0 / 1.15 / 1.3, at 450 dpi (density 2.8125), and fails on any text that is
 * cut, ellipsized, squeezed or drawn over another one, see [HomeWidgetClipCheck]. With the quick bolus built in
 * (-Pkusi.widget.quickBolus=true, the test app) the same matrix runs with the pills and lock texts, plus the pill
 * amounts and every lock reason. -Pkusi.widget.renderDir=<dir> writes a PNG per case and a findings list there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RConfig(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-420dpi")
class KusiWidgetLayoutTest {

    private val now = 1_795_000_000_000L
    private val min = 60_000L

    /** Two weeks of history: all five history rows */
    private val grown = WidgetStatsCache.Stats(93, 91, 89, 34.2, 30, 128.0, 6.1, 14)

    /** Three days of history: no mean glucose / HbA1c rows */
    private val young = WidgetStatsCache.Stats(93, 91, 91, 34.2, 3, 128.0, 6.1, 3)

    /**
     * What the widget is fed. Defaults (test values): an everyday in-range state, 7,1 flat, closed loop with a fresh
     * AutoISF result (ISF 4,1 x1,15), IOB 3,85 U, 25 g, grown database, smoke glass.
     */
    data class Scenario(
        val name: String,
        val bgMgdl: Double? = 128.0,
        val ageMin: Long = 1,
        val arrow: TrendArrow = TrendArrow.FLAT,
        val stats: WidgetStatsCache.Stats,
        val mode: RM.Mode = RM.Mode.CLOSED_LOOP,
        val suspendLeftMin: Int = 0,
        val pumpSuspended: Boolean = false,
        /** variable ISF of the last loop run (mg/dL), null = no recent loop run */
        val isfMgdl: Double? = 74.0,
        /** profile ISF of that run: 85.1 / 74 = x1,15 */
        val profileIsfMgdl: Double = 85.1,
        val ttMgdl: Double? = null,
        val ttLeftMin: Long = 0,
        /** running absolute temp basal (U/h) and since when */
        val tbrRate: Double? = null,
        val tbrSinceMin: Long = 10,
        /** newest SMB: amount, minutes ago */
        val smb: Pair<Double, Long>? = null,
        val iobBolus: Double = 3.35,
        val iobBasal: Double = 0.5,
        val cob: Double? = 25.0,
        val black: Boolean = false,
        /** quick-bolus lock; null = the one WidgetLogic.bolusBlock gives for this state */
        val block: Block? = null,
        /** quick-bolus amounts (0.01 U), slot 1 and 2 */
        val bolusCu: Pair<Int, Int> = 50 to 100,
        /** percentage of the running profile switch ("Generic ABC 80 %"), null = 100 % (no switch shown) */
        val profilePct: Int? = null,
        /** only meaningful with the quick bolus built in */
        val quickBolusOnly: Boolean = false
    )

    private fun set(target: Any, name: String, value: Any?) {
        val f = target.javaClass.getDeclaredField(name)
        f.isAccessible = true
        f.set(target, value)
    }

    /** The widget as the launcher shows it: rendered by [KusiWidget], applied and laid out at [wDp] x [hDp] */
    private fun render(bgMgdl: Double?, ageMin: Long, stats: WidgetStatsCache.Stats, wDp: Int, hDp: Int): View =
        render(Scenario("legacy", bgMgdl = bgMgdl, ageMin = ageMin, stats = stats, isfMgdl = null), wDp, hDp)

    /**
     * The real provider binding for [s] at [wDp] x [hDp], applied like a launcher does it and laid out. [layoutLocale]:
     * the language the launcher resolves the layout's own labels in (the phone's), when it differs from the app's.
     */
    private fun render(s: Scenario, wDp: Int, hDp: Int, layoutLocale: Locale? = null): ViewGroup {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val w = KusiWidget()
        val bgTime = s.bgMgdl?.let { now - s.ageMin * min }
        val profile: EffectiveProfile = mock()
        whenever(profile.getTargetMgdl()).thenReturn(90.0)
        whenever(profile.getBasal(any<Long>())).thenReturn(0.8)
        val profileFunction: ProfileFunction = mock()
        profileFunction.stub {
            onBlocking { getProfileName() } doReturn "Generic ABC"
            onBlocking { getProfile() } doReturn profile
        }
        whenever(profileFunction.getUnits()).thenReturn(GlucoseUnit.MMOL)
        val lastBgData: LastBgData = mock()
        whenever(lastBgData.lastBg()).thenReturn(s.bgMgdl?.let { InMemoryGlucoseValue(timestamp = bgTime!!, value = it, trendArrow = s.arrow) })
        val trend: TrendCalculator = mock()
        whenever(trend.getTrendArrow(anyOrNull())).thenReturn(s.arrow)
        val ui: UiInteraction = mock()
        whenever(ui.mainActivity).thenReturn(Activity::class)
        val dateUtil: DateUtil = mock()
        whenever(dateUtil.now()).thenReturn(now)
        val pump: PumpWithConcentration = mock()
        whenever(pump.isSuspended()).thenReturn(s.pumpSuspended)
        val activePlugin: ActivePlugin = mock()
        whenever(activePlugin.activePump).thenReturn(pump)
        val iob: IobCobCalculator = mock()
        iob.stub {
            onBlocking { calculateIobFromBolus() } doReturn IobTotal(now, iob = s.iobBolus)
            onBlocking { calculateIobFromTempBasalsIncludingConvertedExtended() } doReturn IobTotal(now, basaliob = s.iobBasal)
            onBlocking { getCobInfo(any()) } doReturn CobInfo(now, s.cob, 0.0)
        }
        whenever(iob.ads).thenReturn(mock())
        val loop: Loop = mock()
        loop.stub {
            onBlocking { runningMode() } doReturn s.mode
            onBlocking { minutesToEndOfSuspend() } doReturn s.suspendLeftMin
        }
        if (s.isfMgdl != null) {
            val autoIsf: OapsProfileAutoIsf = mock()
            whenever(autoIsf.sens).thenReturn(s.profileIsfMgdl)
            whenever(autoIsf.variable_sens).thenReturn(s.isfMgdl)
            val request: APSResult = mock()
            whenever(request.variableSens).thenReturn(s.isfMgdl)
            whenever(request.oapsProfileAutoIsf).thenReturn(autoIsf)
            // the loop runs on each new BG: its last run is as old as the BG (ISF hidden from 15 min on)
            val run = Loop.LastRun().also { it.request = request; it.lastAPSRun = (bgTime ?: (now - 60 * min)) + 20_000L }
            whenever(loop.lastRun).thenReturn(run)
        }
        val config: Config = mock()
        whenever(config.appInitialized).thenReturn(true)
        whenever(config.APS).thenReturn(true)
        val smb = s.smb?.let { (amount, ago) ->
            mock<BS>().also { b ->
                whenever(b.isValid).thenReturn(true)
                whenever(b.amount).thenReturn(amount)
                whenever(b.timestamp).thenReturn(now - ago * min)
            }
        }
        val tt = s.ttMgdl?.let { TT(timestamp = now - 15 * min, reason = TT.Reason.CUSTOM, highTarget = it, lowTarget = it, duration = (s.ttLeftMin + 15) * min) }
        val eps = s.profilePct?.let { pct ->
            mock<EPS>().also { e ->
                whenever(e.originalProfileName).thenReturn("Generic ABC")
                whenever(e.originalPercentage).thenReturn(pct)
            }
        }
        val persistence: PersistenceLayer = mock()
        persistence.stub {
            onBlocking { getTemporaryTargetActiveAt(any()) } doReturn tt
            onBlocking { getNewestBolusOfType(any()) } doReturn smb
            onBlocking { getEffectiveProfileSwitchActiveAt(any()) } doReturn eps
        }
        val tbr: ProcessedTbrEbData = mock()
        tbr.stub {
            onBlocking { getTempBasalIncludingConvertedExtended(any()) } doReturn s.tbrRate?.let {
                TB(timestamp = now - s.tbrSinceMin * min, type = TB.Type.NORMAL, isAbsolute = true, rate = it, duration = (s.tbrSinceMin + 30) * min)
            }
        }
        val statsCache: WidgetStatsCache = mock()
        whenever(statsCache.stats).thenReturn(s.stats)
        val paused = s.pumpSuspended || s.mode in setOf(RM.Mode.DISCONNECTED_PUMP, RM.Mode.SUSPENDED_BY_USER, RM.Mode.SUSPENDED_BY_PUMP, RM.Mode.SUPER_BOLUS)
        val input = WidgetLogic.BolusInput(
            aps = true, appInitialized = true, pumpInitialized = true, suspended = paused, bolusInQueue = false,
            bgMgdl = s.bgMgdl, bgTimestamp = bgTime, now = now
        )
        val block = s.block ?: WidgetLogic.bolusBlock(input)
        // KUSI HW07: the calculator pill's lock, every quick-bolus lock except LOW (a given lock: that lock, LOW none)
        val calculatorBlock = if (s.block != null) s.block.takeUnless { it == Block.LOW } else WidgetLowWarning.calculatorBlock(input)
        val wizardBlock = if (s.pumpSuspended || s.mode == RM.Mode.DISCONNECTED_PUMP) WidgetLogic.WizardBlock.PUMP_SUSPENDED else null
        val wizard: WidgetWizard = mock()
        wizard.stub {
            onBlocking { quickBolusBlock(anyOrNull(), anyOrNull(), any()) } doReturn block
            onBlocking { calculatorBlock(anyOrNull(), anyOrNull(), any()) } doReturn calculatorBlock
            onBlocking { block() } doReturn wizardBlock
        }
        val prefs = KusiWidgetPrefs(ctx)
        prefs.setUseBlack(1, s.black)
        prefs.setBolusAmountCu(1, 1, s.bolusCu.first)
        prefs.setBolusAmountCu(1, 2, s.bolusCu.second)

        set(w, "profileFunction", profileFunction); set(w, "lastBgData", lastBgData); set(w, "trendCalculator", trend)
        set(w, "uiInteraction", ui); set(w, "dateUtil", dateUtil); set(w, "aapsLogger", mock<AAPSLogger>())
        set(w, "activePlugin", activePlugin); set(w, "iobCobCalculator", iob); set(w, "loop", loop); set(w, "config", config)
        set(w, "persistenceLayer", persistence); set(w, "statsCache", statsCache); set(w, "widgetWizard", wizard)
        set(w, "processedTbrEbData", tbr); set(w, "appContext", ctx); set(w, "prefs", prefs)

        val mgr: AppWidgetManager = mock()
        whenever(mgr.getAppWidgetIds(any<ComponentName>())).thenReturn(intArrayOf(1))
        whenever(mgr.getAppWidgetOptions(1)).thenReturn(Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp)
        })
        w.onUpdate(ctx, mgr, intArrayOf(1))
        val cap = argumentCaptor<RemoteViews>()
        verify(mgr, timeout(15_000)).updateAppWidget(eq(1), cap.capture())

        val d = ctx.resources.displayMetrics.density
        val pw = Math.round(wDp * d)
        val ph = Math.round(hDp * d)
        val hostContext = layoutLocale?.let { ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply { setLocale(it) }) } ?: ctx
        val view = cap.firstValue.apply(hostContext, FrameLayout(hostContext)) as ViewGroup
        view.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, pw, ph)
        return view
    }

    private fun shown(v: View): Boolean = generateSequence(v) { it.parent as? View }.all { it.visibility == View.VISIBLE }

    /** Top and bottom of [v] in the coordinates of the widget root */
    private fun span(root: View, v: View): IntRange {
        val r = Rect(0, 0, v.width, v.height)
        (root as ViewGroup).offsetDescendantRectToMyCoords(v, r)
        return r.top..r.bottom
    }

    /** Every visible text has the height its lines need and lies inside all of its parents: nothing is cut off */
    private fun assertNoTextCut(root: View, case: String) {
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is TextView && v.text.isNotEmpty()) {
                val name = if (v.id == View.NO_ID) "label" else v.resources.getResourceEntryName(v.id)
                assertWithMessage("$case: lines of '$name' (\"${v.text}\") fit its height")
                    .that(v.height).isAtLeast(v.layout.height + v.compoundPaddingTop + v.compoundPaddingBottom)
                val own = span(root, v)
                var p = v.parent
                while (p is View) {
                    val outer = span(root, p)
                    assertWithMessage("$case: '$name' (\"${v.text}\") inside ${p.javaClass.simpleName}")
                        .that(own.first >= outer.first && own.last <= outer.last).isTrue()
                    if (p === root) break
                    p = p.parent
                }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
    }

    private fun text(root: View, id: Int) = root.findViewById<TextView>(id)

    @Test
    fun `young database at 5 x 3 cells, the size of the 27 Nov report - the BG keeps its comma`() {
        val v = render(128.0, 1, young, 406, 321)
        assertThat(text(v, R.id.bg).text.toString()).isEqualTo("7,1")
        assertThat(shown(v.findViewById(R.id.longterm_group))).isFalse()
        assertNoTextCut(v, "young 406x321")
    }

    @Test
    fun `young database at 5 x 2 cells and at the smallest size`() {
        assertNoTextCut(render(128.0, 1, young, 406, 207), "young 406x207")
        assertNoTextCut(render(128.0, 1, young, 360, 170), "young 360x170")
    }

    @Test
    fun `young database, stale value - the age line under the BG is shown`() {
        val v = render(128.0, 17, young, 406, 207)
        assertThat(shown(text(v, R.id.bg_status))).isTrue()
        assertThat(text(v, R.id.bg_status).text.toString()).contains("17")
        assertNoTextCut(v, "young stale 406x207")
        assertNoTextCut(render(128.0, 17, young, 360, 170), "young stale 360x170")
    }

    @Test
    fun `young database, no data after a low - both status lines are shown`() {
        val v = render(61.0, 45, young, 406, 207)
        assertThat(shown(text(v, R.id.bg_status))).isTrue()
        assertNoTextCut(v, "young no data 406x207")
        assertNoTextCut(render(61.0, 45, young, 360, 170), "young no data 360x170")
    }

    @Test
    fun `grown database - every state fits at 2 rows, 3 rows and the smallest size`() {
        for ((w, h) in listOf(406 to 207, 406 to 321, 360 to 170)) {
            assertNoTextCut(render(128.0, 1, grown, w, h), "grown fresh ${w}x$h")
            assertNoTextCut(render(128.0, 17, grown, w, h), "grown stale ${w}x$h")
            assertNoTextCut(render(61.0, 45, grown, w, h), "grown no data ${w}x$h")
        }
    }

    /**
     * With all five history rows the history column is the tallest part of the BG row, so the row is exactly as high
     * as that column and the BG block shares that height: the everyday layout (the positions 3.4 has).
     */
    @Test
    fun `grown database - the history column still sets the row height`() {
        val v = render(128.0, 1, grown, 406, 207)
        val history = v.findViewById<ViewGroup>(R.id.history_block)
        val rows = (0 until history.childCount).map { history.getChildAt(it) }.filter { it.visibility == View.VISIBLE }
        val content = history.paddingTop + rows.sumOf { it.height + (it.layoutParams as ViewGroup.MarginLayoutParams).let { lp -> lp.topMargin + lp.bottomMargin } }
        assertThat(history.height).isEqualTo(content)
        assertThat(v.findViewById<View>(R.id.bg_block).height).isEqualTo(history.height)
        assertThat(shown(v.findViewById(R.id.longterm_group))).isTrue()
        println("BOUNDS " + listOf(R.id.bg, R.id.age, R.id.tir1, R.id.tir3, R.id.mean_value, R.id.a1c_value, R.id.iob).joinToString { "${v.resources.getResourceEntryName(it)}=${span(v, v.findViewById(it))}" })
    }

    /**
     * Pins the provider literals only; it cannot show what a launcher does with them. 170 dp put the widget at 5 x 3
     * on a One UI phone and it could not be made 2 rows high. 110 dp is the stock value: measured to give 2 rows on
     * the Pixel launcher, and what 3.4 declared until 24 Oct. That One UI gives 5 x 2 with it is an assumption.
     */
    @Test
    fun `provider heights are pinned at the stock 110 dp`() {
        val attrs = HashMap<String, String>()
        val xml = RuntimeEnvironment.getApplication().resources.getXml(R.xml.kusi_widget_info)
        while (xml.next() != org.xmlpull.v1.XmlPullParser.START_TAG) Unit
        assertThat(xml.name).isEqualTo("appwidget-provider")
        for (i in 0 until xml.attributeCount) attrs[xml.getAttributeName(i)] = xml.getAttributeValue(i)
        assertThat(attrs["minHeight"]).isEqualTo("110.0dip")
        assertThat(attrs["minResizeHeight"]).isEqualTo("110.0dip")
        assertThat(attrs["minWidth"]).isEqualTo("360.0dip")
        assertThat(attrs["minResizeWidth"]).isEqualTo("360.0dip")
        assertThat(attrs["targetCellWidth"]).isEqualTo("4")
        assertThat(attrs["targetCellHeight"]).isEqualTo("2")
        // horizontal | vertical
        assertThat(xml.getAttributeIntValue("http://schemas.android.com/apk/res/android", "resizeMode", 0)).isEqualTo(3)
        assertThat(attrs.keys).doesNotContain("maxResizeHeight")
    }

    /**
     * The provider declares 110 dp, less than the layout is drawn for. Measured here: from 130 dp up nothing is cut;
     * below that the bottom row (IOB / COB / TDD) leaves the card first, the BG value itself stays whole. Only a
     * launcher with a 1 row size between 110 and 130 dp could show that (One UI, 5 columns: 1 row 93 dp, 2 rows 207 dp).
     */
    @Test
    fun `below the declared rows - everything fits from 130 dp, the BG stays whole at 110 dp`() {
        for (stats in listOf(young, grown)) for (age in listOf(1L, 17L)) {
            assertNoTextCut(render(128.0, age, stats, 406, 130), "406x130 age $age")
            val v = render(128.0, age, stats, 406, 110)
            val bg = text(v, R.id.bg)
            assertThat(bg.text.toString()).isEqualTo("7,1")
            assertThat(bg.height).isAtLeast(bg.layout.height + bg.compoundPaddingTop + bg.compoundPaddingBottom)
            val own = span(v, bg)
            var p = bg.parent
            while (p is View) {
                val outer = span(v, p)
                assertWithMessage("bg inside ${p.javaClass.simpleName} at 406x110").that(own.first >= outer.first && own.last <= outer.last).isTrue()
                if (p === v) break
                p = p.parent
            }
        }
    }

    // ------------------------------------------------------------------------------------------- clipping audit

    /**
     * Launcher sizes (dp): One UI (5 columns) at 5 x 2 and 5 x 3, the Pixel launcher's 360 x 170,
     * 360 x 342 and 421 x 413, a wider landscape-like 450 x 207 and a narrower phone's 340 x 200 (below the declared
     * 360 dp minimum, which a narrow screen can force). The calculator pill shows from 396 dp.
     */
    private val sizes = listOf(406 to 207, 406 to 321, 360 to 170, 360 to 342, 421 to 413, 450 to 207, 340 to 200)

    /** Every state of the matrix; each in a young (no 14 day rows) and a grown database where that changes the layout */
    private fun scenarios(): List<Scenario> {
        val base = listOf(
            Scenario("in-range", stats = grown),
            Scenario("low", bgMgdl = 61.0, arrow = TrendArrow.SINGLE_DOWN, stats = grown),
            Scenario("high", bgMgdl = 256.0, arrow = TrendArrow.FORTY_FIVE_UP, smb = 0.35 to 3L, stats = grown),
            Scenario("very-high", bgMgdl = 400.0, arrow = TrendArrow.DOUBLE_UP, stats = grown),
            Scenario("stale", ageMin = 17, stats = grown),
            Scenario("stale-low", bgMgdl = 61.0, ageMin = 17, stats = grown),
            Scenario("no-data", ageMin = 45, stats = grown),
            Scenario("no-data-low", bgMgdl = 61.0, ageMin = 45, stats = grown),
            // older than 20 h: the time comes with the date ("Keine Daten seit 26.11., 14:21")
            Scenario("no-data-day", ageMin = 21 * 60, stats = grown),
            Scenario("no-data-day-low", bgMgdl = 61.0, ageMin = 21 * 60, stats = grown),
            Scenario("never", bgMgdl = null, isfMgdl = null, stats = grown),
            Scenario("loop-disabled", mode = RM.Mode.DISABLED_LOOP, isfMgdl = null, stats = grown),
            Scenario("pump-suspended", pumpSuspended = true, mode = RM.Mode.SUSPENDED_BY_PUMP, stats = grown),
            Scenario("loop-paused", mode = RM.Mode.SUSPENDED_BY_USER, suspendLeftMin = 90, stats = grown),
            Scenario("disconnected", mode = RM.Mode.DISCONNECTED_PUMP, suspendLeftMin = 90, stats = grown),
            Scenario("tt-long", ttMgdl = 144.1, ttLeftMin = 485, stats = grown),
            // a percentage profile switch: the name and " 80 %" share the profile view (maxWidth 110 dp)
            Scenario("profile-pct", profilePct = 80, stats = grown),
            // ... in a full header: temp target and a temp basal chip beside it
            Scenario("profile-pct-full", profilePct = 80, ttMgdl = 144.1, ttLeftMin = 485, tbrRate = 0.0, tbrSinceMin = 155, stats = grown),
            Scenario(
                "long-values", iobBolus = 11.85, iobBasal = 0.5, cob = 120.0, isfMgdl = 270.2, profileIsfMgdl = 81.06,
                tbrRate = 10.35, stats = grown.copy(tdd24h = 112.5)
            ),
            Scenario(
                "worst", bgMgdl = 400.0, arrow = TrendArrow.DOUBLE_UP, iobBolus = 11.85, iobBasal = 0.5, cob = 120.0,
                isfMgdl = 270.2, profileIsfMgdl = 81.06, ttMgdl = 144.1, ttLeftMin = 485, tbrRate = 0.0, tbrSinceMin = 155,
                stats = grown.copy(tdd24h = 112.5)
            )
        )
        val dbs = base.flatMap { listOf(it.copy(name = it.name + "-grown"), it.copy(name = it.name + "-young", stats = if (it.stats.tdd24h == 112.5) young.copy(tdd24h = 112.5) else young)) } +
            Scenario("never-empty", bgMgdl = null, isfMgdl = null, stats = WidgetStatsCache.Stats(tdd24h = 34.2))
        val glass = listOf(
            Scenario("in-range-grown-black", black = true, stats = grown),
            Scenario("low-grown-black", bgMgdl = 61.0, arrow = TrendArrow.SINGLE_DOWN, black = true, stats = grown)
        )
        // Quick bolus built in: the pill amounts and every lock reason (the bottom row only, so one database). The amounts
        // go from 0,05 to 3,0 U (WidgetLogic.MAX_AMOUNT) in 0,05 steps: "+2,75 U" is the widest text, as wide as the
        // "+10,0 U" that cannot be configured
        val qb = listOf(
            Scenario("qb-amounts-05-25", bolusCu = 50 to 250, stats = grown, quickBolusOnly = true),
            Scenario("qb-amounts-275-125", bolusCu = 275 to 125, stats = grown, quickBolusOnly = true)
        ) + listOf(
            Block.LOW, Block.STALE, Block.NO_BG, Block.SUSPENDED, Block.PUMP_NOT_READY, Block.BOLUS_RUNNING,
            Block.NOT_INITIALIZED, Block.RECENT_BOLUS, Block.SCREEN_LOCKED
        ).map { Scenario("qb-lock-" + it.name.lowercase().replace('_', '-'), block = it, stats = grown, quickBolusOnly = true) }
        return dbs + glass + qb.filter { KusiWidgets.QUICK_BOLUS_ENABLED }
    }

    /** -Pkusi.widget.renderDir=<dir>: a PNG per case and the findings list; nothing is written without it */
    private val renderDir: File? = System.getProperty("kusi.widget.renderDir")?.takeIf { it.isNotBlank() }?.let { File(it).also { d -> d.mkdirs() } }

    private fun writePng(root: ViewGroup, file: File, findings: List<HomeWidgetClipCheck.Finding>) {
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        // a mid-dark wallpaper behind the glass
        c.drawRect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), 0xFF1B3A5C.toInt(), 0xFF3A2A5E.toInt(), Shader.TileMode.CLAMP)
        })
        root.draw(c)
        val red = Paint().apply { color = 0xFFFF0000.toInt(); style = Paint.Style.STROKE; strokeWidth = 3f }
        findings.forEach { c.drawRect(it.rect, red) }
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }

    /**
     * Renders every scenario at every size and checks it. [lang] names the case in the files; [layoutLocale] lets the
     * launcher resolve the layout labels in another language than the app (the phone's mix).
     */
    private fun audit(lang: String, fontScale: Float, layoutLocale: Locale? = null) {
        val ctx: Context = RuntimeEnvironment.getApplication()
        assertThat(ctx.resources.displayMetrics.density).isEqualTo(2.8125f)
        assertThat(ctx.resources.configuration.fontScale).isEqualTo(fontScale)
        val scale = if (fontScale == 1f) "1.0" else fontScale.toString()
        val qb = if (KusiWidgets.QUICK_BOLUS_ENABLED) "qbon-" else ""
        val all = mutableListOf<String>()
        val accepted = mutableListOf<String>()
        var cases = 0
        for (s in scenarios()) for ((w, h) in sizes) {
            val root = render(s, w, h, layoutLocale)
            val findings = HomeWidgetClipCheck.check(root)
            val case = "$qb${s.name}_${w}x${h}_${lang}_$scale"
            renderDir?.let { writePng(root, File(it, "$case.png"), findings) }
            findings.forEach { if (byDesign(it, root, w)) accepted += "$case: $it" else all += "$case: $it" }
            cases++
        }
        renderDir?.let {
            File(it, "findings_$qb${lang}_$scale.txt").writeText(
                "$cases cases, ${all.size} findings, ${accepted.size} by design\n" + all.joinToString("\n") + "\n-- by design --\n" + accepted.joinToString("\n") + "\n"
            )
        }
        println("AUDIT $qb$lang $scale: $cases cases, ${all.size} findings, ${accepted.size} by design")
        assertWithMessage("$cases cases, ${all.size} findings:\n" + all.joinToString("\n")).that(all).isEmpty()
    }

    /**
     * The one cut that is designed: when the header line is too narrow for the basal chip (narrow widget, large font,
     * "Disconnected 1 h 30 left") the profile name gives way and is ellipsized, so the chip and the target stay whole.
     * Only on a narrow widget, one without the calculator pill (below 396 dp): from there on, One UI's 406 dp
     * included, a shortened profile name is a finding like any other.
     */
    private fun byDesign(f: HomeWidgetClipCheck.Finding, root: View, wDp: Int): Boolean =
        !WidgetLogic.showCarbsPill(wDp.toFloat()) && f.view == "profile" && f.problem.startsWith("ellipsized") && shown(root.findViewById(R.id.basal))

    private companion object {

        const val DE = "de-rDE-w384dp-h832dp-450dpi"
        const val EN = "en-rUS-w384dp-h832dp-450dpi"
    }

    @Test @RConfig(qualifiers = DE, fontScale = 1.0f)
    fun `audit de 1,0`() = audit("de", 1.0f)

    @Test @RConfig(qualifiers = DE, fontScale = 1.15f)
    fun `audit de 1,15`() = audit("de", 1.15f)

    @Test @RConfig(qualifiers = DE, fontScale = 1.3f)
    fun `audit de 1,3`() = audit("de", 1.3f)

    @Test @RConfig(qualifiers = EN, fontScale = 1.0f)
    fun `audit en 1,0`() = audit("en", 1.0f)

    @Test @RConfig(qualifiers = EN, fontScale = 1.15f)
    fun `audit en 1,15`() = audit("en", 1.15f)

    @Test @RConfig(qualifiers = EN, fontScale = 1.3f)
    fun `audit en 1,3`() = audit("en", 1.3f)

    /**
     * A mixed setup: app language English (AAPS setting), phone German. The code-set texts come in
     * English, the layout labels in German. Rendered to show the mix, checked like the rest.
     */
    @Test @RConfig(qualifiers = EN, fontScale = 1.0f)
    fun `audit mixed - app English, launcher German`() = audit("mixed", 1.0f, Locale.GERMANY)

    /** The clip check itself finds a cut, an ellipsis and an overlap (it would pass everything if it could not) */
    @Test @RConfig(qualifiers = DE)
    fun `clip check finds cut, ellipsized and overlapping texts`() {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val root = FrameLayout(ctx)
        val big = TextView(ctx).apply { id = R.id.bg; text = "7,1"; textSize = 64f; includeFontPadding = false }
        val box = FrameLayout(ctx).apply { addView(big, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)) }
        root.addView(box, FrameLayout.LayoutParams(600, 80))
        val ell = TextView(ctx).apply { id = R.id.profile; text = "Generic ABC Sport 80 %"; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        root.addView(ell, FrameLayout.LayoutParams(120, FrameLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 200 })
        val a = TextView(ctx).apply { id = R.id.iob; text = "12,35 U" }
        val b = TextView(ctx).apply { id = R.id.cob; text = "120 g" }
        root.addView(a, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 300 })
        root.addView(b, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 300; leftMargin = 20 })
        root.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 1000, 500)
        val found = HomeWidgetClipCheck.check(root).map { it.toString() }
        assertWithMessage(found.joinToString("\n")).that(found.any { it.startsWith("'bg'") && "glyphs cut by" in it && "at the bottom" in it }).isTrue()
        assertWithMessage(found.joinToString("\n")).that(found.any { it.startsWith("'profile'") && "ellipsized" in it }).isTrue()
        assertWithMessage(found.joinToString("\n")).that(found.any { it.startsWith("'iob'") && "overlaps 'cob'" in it }).isTrue()
    }

    /**
     * The rules added after the 28 Nov review, each on a purpose-built case that the plain clip rules let pass (nothing
     * cut, more than 3 dp / 2 dp apart), and each next to a case that keeps enough room and must not be reported.
     */
    @Test @RConfig(qualifiers = DE)
    fun `clip check finds a pill amount on the rounded end, texts that run together, a cramped bar label and an orphan`() {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val d = ctx.resources.displayMetrics.density
        fun px(dp: Float) = Math.round(dp * d)
        val root = FrameLayout(ctx)
        fun at(v: View, x: Int, y: Int, w: Int = FrameLayout.LayoutParams.WRAP_CONTENT, h: Int = FrameLayout.LayoutParams.WRAP_CONTENT) =
            root.addView(v, FrameLayout.LayoutParams(w, h).apply { leftMargin = x; topMargin = y })
        fun pill(bgId: Int, textId: Int, widthDp: Float, x: Int, y: Int) = FrameLayout(ctx).also { p ->
            p.addView(android.widget.ImageView(ctx).apply { id = bgId; setImageResource(R.drawable.kusi_widget_pill); scaleType = android.widget.ImageView.ScaleType.FIT_XY },
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, px(30f), android.view.Gravity.CENTER))
            p.addView(TextView(ctx).apply { id = textId; text = "+0,5 U"; textSize = 18f; gravity = android.view.Gravity.CENTER },
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER))
            at(p, x, y, px(widthDp), px(48f))
        }
        // "+0,5 U" (about 50 dp at 18 sp) in a 56 dp pill: 3 dp to each end; in an 80 dp pill: 15 dp
        pill(R.id.bolus1_bg, R.id.bolus1_text, 56f, 0, 0)
        pill(R.id.bolus2_bg, R.id.bolus2_text, 80f, px(200f), 0)
        // "34,2 U" and the lock text 5 dp apart at 20 sp (a word space is about 5 dp): more than 3 dp, but reads as one run;
        // 20 dp apart: more than the " · " inside the lock text (about 15 dp at 20 sp), clean
        fun pair(leftId: Int, rightId: Int, gapDp: Float, y: Int) {
            val a = TextView(ctx).apply { id = leftId; text = "34,2 U"; textSize = 20f }
            a.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            at(a, 0, y)
            at(TextView(ctx).apply { id = rightId; text = "gesperrt · Daten alt"; textSize = 20f }, a.measuredWidth + px(gapDp), y)
        }
        pair(R.id.tdd, R.id.bolus_locked_text, 5f, px(60f))
        // 11 dp: two word spaces, but less than the " · " inside the lock text (about 13 dp): "34,2 U gesperrt" reads as one
        pair(R.id.tir2, R.id.tir3, 11f, px(80f))
        pair(R.id.iob, R.id.cob, 20f, px(100f))
        // "30 T" at 15 sp 2.5 dp before its meter bar (more than 2 dp, less than a word space); "24 h" 10 dp before its bar
        fun bar(labelId: Int, label: String, barId: Int, gapDp: Float, y: Int) {
            val l = TextView(ctx).apply { id = labelId; text = label; textSize = 15f }
            l.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            at(l, 0, y)
            at(android.widget.ImageView(ctx).apply { id = barId; setImageResource(R.drawable.kusi_widget_meter_fill); scaleType = android.widget.ImageView.ScaleType.FIT_XY },
                l.measuredWidth + px(gapDp), y + l.measuredHeight / 2 - px(2f), px(60f), px(4f))
        }
        bar(R.id.tir3_label, "30 T", R.id.tir3_fill, 2.5f, px(140f))
        bar(R.id.tir1_label, "24 h", R.id.tir1_fill, 10f, px(170f))
        // "Keine Daten seit 17.11., 15:06" in a box just wide enough for "Keine Daten seit 17.11.,": "15:06" alone below
        val orphan = TextView(ctx).apply { id = R.id.bg_status; textSize = 13f; text = "Keine Daten seit 17.11., 15:06" }
        at(orphan, 0, px(200f), Math.ceil(orphan.paint.measureText("Keine Daten seit 17.11.,").toDouble()).toInt() + 4)
        // the same text balanced: "Keine Daten seit" | "17.11., 15:06"
        val balanced = TextView(ctx).apply { id = R.id.age; textSize = 13f; text = "Keine Daten seit 17.11., 15:06"; breakStrategy = android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED }
        at(balanced, px(200f), px(200f), Math.ceil(balanced.paint.measureText("Keine Daten seit 17.11.,").toDouble()).toInt() + 4)

        root.measure(View.MeasureSpec.makeMeasureSpec(px(400f), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(px(300f), View.MeasureSpec.EXACTLY))
        root.layout(0, 0, px(400f), px(300f))
        val found = HomeWidgetClipCheck.check(root).map { it.toString() }
        val all = found.joinToString("\n")
        assertWithMessage(all).that(found.any { it.startsWith("'bolus1_text'") && "inside the end of its 'bolus1_bg'" in it }).isTrue()
        assertWithMessage(all).that(found.any { it.startsWith("'tdd'") && "from 'bolus_locked_text'" in it }).isTrue()
        assertWithMessage(all).that(found.any { it.startsWith("'tir2'") && "from 'tir3'" in it }).isTrue()
        assertWithMessage(all).that(found.any { it.startsWith("'tir3_label'") && "from 'tir3_fill'" in it }).isTrue()
        assertWithMessage(all).that(found.any { it.startsWith("'bg_status'") && "orphan: \"15:06\"" in it }).isTrue()
        // the cases with room are clean
        for (clean in listOf("'bolus2_text'", "'iob'", "'cob'", "'tir1_label'", "'age'")) assertWithMessage(all).that(found.none { it.startsWith(clean) }).isTrue()
        assertWithMessage(all).that(found).hasSize(5)
    }

    /** Only with the quick bolus built in: the pills and the lock text are there (the matrix above checks their fit) */
    @Test @RConfig(qualifiers = DE)
    fun `quick bolus build - pills and lock text are rendered`() {
        assumeTrue(KusiWidgets.QUICK_BOLUS_ENABLED)
        val pills = render(Scenario("qb", bolusCu = 50 to 250, stats = grown), 406, 207)
        assertThat(shown(pills.findViewById(R.id.bolus1))).isTrue()
        assertThat(pills.findViewById<TextView>(R.id.bolus2_text).text.toString()).isEqualTo("+2,5 U")
        val locked = render(Scenario("qb", block = Block.BOLUS_RUNNING, stats = grown), 406, 207)
        assertThat(shown(locked.findViewById(R.id.bolus_locked))).isTrue()
        assertThat(locked.findViewById<TextView>(R.id.bolus_locked_text).text.toString()).isEqualTo("gesperrt · Bolus läuft")
    }
}
