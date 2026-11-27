package app.aaps.kusi.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import app.aaps.core.data.iob.CobInfo
import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.RM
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
import app.aaps.kusi.widgets.R
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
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
import org.robolectric.annotation.Config as RConfig

/**
 * Renders the real [KusiWidget] RemoteViews and lays them out with the framework's own layout and text code, at the
 * sizes the owner's launcher reports (S24, 5 columns: 406 x 207 dp at 2 rows, 406 x 321 dp at 3 rows).
 *
 * Guards the 27 Nov finding: with a young database (no 14 day mean / HbA1c rows) the history column was only 51 dp
 * high and dictated the height of the BG row, so the 64 dp BG digits lost their lower part and the decimal comma
 * ("7 1" instead of "7,1"), and the stale state lost its age line ("vor 17 Min.").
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

    private fun set(target: Any, name: String, value: Any?) {
        val f = target.javaClass.getDeclaredField(name)
        f.isAccessible = true
        f.set(target, value)
    }

    /** The widget as the launcher shows it: rendered by [KusiWidget], applied and laid out at [wDp] x [hDp] */
    private fun render(bgMgdl: Double?, ageMin: Long, stats: WidgetStatsCache.Stats, wDp: Int, hDp: Int): View {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val w = KusiWidget()
        val profile: EffectiveProfile = mock()
        whenever(profile.getTargetMgdl()).thenReturn(90.0)
        whenever(profile.getBasal(any<Long>())).thenReturn(0.8)
        val profileFunction: ProfileFunction = mock()
        profileFunction.stub {
            onBlocking { getProfileName() } doReturn "Lyumjev FCL"
            onBlocking { getProfile() } doReturn profile
        }
        whenever(profileFunction.getUnits()).thenReturn(GlucoseUnit.MMOL)
        val lastBgData: LastBgData = mock()
        whenever(lastBgData.lastBg()).thenReturn(bgMgdl?.let { InMemoryGlucoseValue(timestamp = now - ageMin * min, value = it, trendArrow = TrendArrow.FLAT) })
        val trend: TrendCalculator = mock()
        whenever(trend.getTrendArrow(anyOrNull())).thenReturn(TrendArrow.FLAT)
        val ui: UiInteraction = mock()
        whenever(ui.mainActivity).thenReturn(Activity::class)
        val dateUtil: DateUtil = mock()
        whenever(dateUtil.now()).thenReturn(now)
        val pump: PumpWithConcentration = mock()
        whenever(pump.isSuspended()).thenReturn(false)
        val activePlugin: ActivePlugin = mock()
        whenever(activePlugin.activePump).thenReturn(pump)
        val iob: IobCobCalculator = mock()
        iob.stub {
            onBlocking { calculateIobFromBolus() } doReturn IobTotal(now, iob = 3.35)
            onBlocking { calculateIobFromTempBasalsIncludingConvertedExtended() } doReturn IobTotal(now, basaliob = 0.5)
            onBlocking { getCobInfo(any()) } doReturn CobInfo(now, 25.0, 0.0)
        }
        whenever(iob.ads).thenReturn(mock())
        val loop: Loop = mock()
        loop.stub {
            onBlocking { runningMode() } doReturn RM.Mode.CLOSED_LOOP
            onBlocking { minutesToEndOfSuspend() } doReturn 0
        }
        val config: Config = mock()
        whenever(config.appInitialized).thenReturn(true)
        whenever(config.APS).thenReturn(true)
        val statsCache: WidgetStatsCache = mock()
        whenever(statsCache.stats).thenReturn(stats)
        val wizard: WidgetWizard = mock()
        wizard.stub {
            onBlocking { quickBolusBlock(anyOrNull(), anyOrNull(), any()) } doReturn null
            onBlocking { block() } doReturn null
        }

        set(w, "profileFunction", profileFunction); set(w, "lastBgData", lastBgData); set(w, "trendCalculator", trend)
        set(w, "uiInteraction", ui); set(w, "dateUtil", dateUtil); set(w, "aapsLogger", mock<AAPSLogger>())
        set(w, "activePlugin", activePlugin); set(w, "iobCobCalculator", iob); set(w, "loop", loop); set(w, "config", config)
        set(w, "persistenceLayer", mock<PersistenceLayer>()); set(w, "statsCache", statsCache); set(w, "widgetWizard", wizard)
        set(w, "processedTbrEbData", mock<ProcessedTbrEbData>()); set(w, "appContext", ctx); set(w, "prefs", KusiWidgetPrefs(ctx))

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
        val view = cap.firstValue.apply(ctx, FrameLayout(ctx))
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
     * as that column and the BG block shares that height: the owner's everyday layout (the positions 3.4 has).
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
     * on the owner's S24 and it could not be made 2 rows high. 110 dp is the stock value: measured to give 2 rows on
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
     * launcher with a 1 row size between 110 and 130 dp could show that (S24: 1 row 93 dp, 2 rows 207 dp).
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
}
