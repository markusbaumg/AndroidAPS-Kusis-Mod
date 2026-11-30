package app.aaps.kusi.widget

import android.app.Activity
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import app.aaps.core.data.iob.CobInfo
import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.BS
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
import app.aaps.kusi.widget.LockWidgetLogic.PaletteKind
import app.aaps.kusi.widget.LockWidgetLogic.Tier
import app.aaps.kusi.widgets.R
import app.aaps.ui.widget.LockWidget
import com.google.common.truth.Truth.assertThat
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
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
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWallpaperManager
import java.io.File
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.TimeZone
import kotlin.math.roundToInt
import org.robolectric.annotation.Config as RConfig

/**
 * KUSI: README showcase. Renders the real home widget ([KusiWidget]) and lock-screen widget ([LockWidget]) with one
 * synthetic story (docs/kusi/showcase/README.md) for the README images. Test-only and additive: it runs only
 * when the environment variable KUSI_SHOWCASE_OUT names an output folder, and is skipped otherwise.
 *
 * Every value is set here from the story: Thursday 26 Nov 2026 14:27, mmol/L, profile "Default", target 5,5,
 * basal 0,75 U/h, ISF 3,5 (AutoISF 3,2 of the last loop run), TIR 94 / 92 / 88 %, mean 6,8, HbA1c 5,9 %, TDD 31,6 U.
 * Nothing here reuses the fixtures of the other widget tests.
 *
 * Each widget goes through its provider (onUpdate with read-only mocks and the launcher's size options), the captured
 * RemoteViews are applied, measured and laid out by the framework, and drawn onto a transparent bitmap, so the README
 * compositing puts the glass over its own synthetic wallpaper. Next to the PNGs: manifest JSON files with the tier the
 * lock widget chose, view bounds for the anatomy callouts, and the clip-check findings of the audit set.
 *
 * Display only: nothing here touches dosing; the mocks only feed what the widgets read.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RConfig(sdk = [35], qualifiers = "en-rUS-w411dp-h891dp-420dpi", shadows = [ShowcaseRenderTest.ShadowShowcaseWallpaper::class])
class ShowcaseRenderTest {

    /** Home and lock wallpaper colours as WallpaperManager reports them */
    @Implements(WallpaperManager::class)
    class ShadowShowcaseWallpaper : ShadowWallpaperManager() {

        @Implementation
        protected fun getWallpaperColors(which: Int): WallpaperColors? = colors

        companion object {

            @JvmStatic var colors: WallpaperColors? = null
        }
    }

    /** The two synthetic wallpapers of the showcase (kstyle.wallpaper "dusk" / "paper") */
    enum class Wallpaper(val label: String, val colors: WallpaperColors) {

        DUSK("dusk", WallpaperColors(Color.valueOf(0xFF1B1A3E.toInt()), Color.valueOf(0xFF1F6F62.toInt()), null, WallpaperColors.HINT_SUPPORTS_DARK_THEME)),
        PAPER("paper", WallpaperColors(Color.valueOf(0xFFF3EFEA.toInt()), Color.valueOf(0xFFD9E6F7.toInt()), null, WallpaperColors.HINT_SUPPORTS_DARK_TEXT))
    }

    /** One moment of the story; [mmol] is the value as the widgets show it */
    data class St(
        val id: String,
        val mmol: Double?,
        val ageMin: Long = 1,
        val arrow: TrendArrow = TrendArrow.FLAT,
        val iobBolus: Double,
        val iobBasal: Double = 0.0,
        val cob: Double?,
        val loopAgoMin: Long = 1,
        val mode: RM.Mode = RM.Mode.CLOSED_LOOP,
        val suspendLeftMin: Int = 0,
        val ttMmol: Double? = null,
        val ttLeftMin: Long = 0,
        /** absolute temp basal (U/h) running since [tbrSinceMin] */
        val tbrRate: Double? = null,
        val tbrSinceMin: Long = 0,
        /** newest SMB: amount (U), minutes ago */
        val smb: Pair<Double, Long>? = null
    )

    private val min = 60_000L

    /** Thursday 26 Nov 2026 14:27 (UTC as the phone's zone) */
    private val now = ZonedDateTime.of(2026, 11, 26, 14, 27, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

    /** mmol/L as shown -> mg/dL that rounds back to it (4.x factor) */
    private fun mgdl(mmol: Double) = mmol * 18.01559

    private val targetMgdl = 99.0
    private val profileBasal = 0.75
    private val profileIsfMgdl = 63.1
    private val autoIsfMgdl = 57.3
    private val stats = WidgetStatsCache.Stats(
        tir24h = 94, tir7d = 92, tir30d = 88, tdd24h = 31.6, spanDays = 30, meanMgdl = 122.5, hbA1c = 5.9, longTermDays = 14
    )

    private val s1 = St("S1", 6.4, iobBolus = 1.05, iobBasal = 0.20, cob = 12.0)
    private val states = listOf(
        s1,
        St("S2", 12.4, arrow = TrendArrow.FORTY_FIVE_UP, iobBolus = 2.10, cob = 30.0, tbrRate = 1.40, tbrSinceMin = 3, smb = 0.40 to 3L),
        St("S3", 3.4, arrow = TrendArrow.SINGLE_DOWN, iobBolus = 0.40, cob = 0.0, tbrRate = 0.0, tbrSinceMin = 25),
        St("S4", 2.6, arrow = TrendArrow.DOUBLE_DOWN, iobBolus = 0.15, cob = 0.0),
        s1.copy(id = "S5", ageMin = 17, loopAgoMin = 17),
        s1.copy(id = "S6", ageMin = 45, loopAgoMin = 45),
        s1.copy(id = "S7", loopAgoMin = 23),
        s1.copy(id = "S8", ttMmol = 8.0, ttLeftMin = 65),
        St("S9", 22.2, arrow = TrendArrow.DOUBLE_UP, iobBolus = 3.40, cob = 0.0),
        s1.copy(id = "S10", mode = RM.Mode.SUSPENDED_BY_USER, suspendLeftMin = 90),
        // the anatomy: S1 with a temp basal, so the basal chip is there
        s1.copy(id = "S1tbr", tbrRate = 1.10, tbrSinceMin = 10)
    ).associateBy { it.id }

    private val outDir: File? = System.getenv("KUSI_SHOWCASE_OUT")?.takeIf { it.isNotBlank() }?.let { File(it) }

    private lateinit var savedZone: TimeZone

    @Before fun setUp() {
        assumeTrue("KUSI_SHOWCASE_OUT not set: the showcase renders are skipped", outDir != null)
        outDir!!.mkdirs()
        savedZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        // the phone uses the 24 h clock, like the status bar of the mock-ups (14:27)
        ShadowSettings.set24HourTimeFormat(true)
    }

    @After fun tearDown() {
        if (outDir == null) return
        TimeZone.setDefault(savedZone)
        ShadowShowcaseWallpaper.colors = null
        RuntimeEnvironment.setFontScale(1.0f)
        LockWidget().onDeleted(RuntimeEnvironment.getApplication(), intArrayOf(1))
    }

    // ------------------------------------------------------------------------------------------------ wiring

    private fun set(target: Any, name: String, value: Any?) {
        val f = target.javaClass.getDeclaredField(name)
        f.isAccessible = true
        f.set(target, value)
    }

    /** The injected sources of both providers (same field names): read-only mocks answering with [s] */
    private fun wire(w: Any, s: St, ctx: Context) {
        val bgTime = now - s.ageMin * min
        val bgMgdl = s.mmol?.let { mgdl(it) }
        val profile: EffectiveProfile = mock()
        whenever(profile.getTargetMgdl()).thenReturn(targetMgdl)
        whenever(profile.getBasal(any<Long>())).thenReturn(profileBasal)
        val profileFunction: ProfileFunction = mock()
        profileFunction.stub {
            onBlocking { getProfileName() } doReturn "Default"
            onBlocking { getProfile() } doReturn profile
        }
        whenever(profileFunction.getUnits()).thenReturn(GlucoseUnit.MMOL)
        val lastBgData: LastBgData = mock()
        whenever(lastBgData.lastBg()).thenReturn(bgMgdl?.let { InMemoryGlucoseValue(timestamp = bgTime, value = it, trendArrow = s.arrow) })
        val trend: TrendCalculator = mock()
        whenever(trend.getTrendArrow(anyOrNull())).thenReturn(s.arrow)
        val ui: UiInteraction = mock()
        whenever(ui.mainActivity).thenReturn(Activity::class)
        val dateUtil: DateUtil = mock()
        whenever(dateUtil.now()).thenReturn(now)
        val paused = s.mode in setOf(RM.Mode.SUSPENDED_BY_USER, RM.Mode.DISCONNECTED_PUMP, RM.Mode.SUSPENDED_BY_PUMP)
        val pump: PumpWithConcentration = mock()
        whenever(pump.isSuspended()).thenReturn(s.mode == RM.Mode.SUSPENDED_BY_PUMP)
        whenever(pump.isInitialized()).thenReturn(true)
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
        // the last loop run with its AutoISF result: profile ISF 3,5 (63.1 mg/dL), variable ISF 3,2 (57.3 mg/dL)
        val autoIsf: OapsProfileAutoIsf = mock()
        whenever(autoIsf.sens).thenReturn(profileIsfMgdl)
        whenever(autoIsf.variable_sens).thenReturn(autoIsfMgdl)
        val request: APSResult = mock()
        whenever(request.variableSens).thenReturn(autoIsfMgdl)
        whenever(request.oapsProfileAutoIsf).thenReturn(autoIsf)
        whenever(loop.lastRun).thenReturn(Loop.LastRun().also { it.request = request; it.lastAPSRun = now - s.loopAgoMin * min })
        val config: Config = mock()
        whenever(config.appInitialized).thenReturn(true)
        whenever(config.APS).thenReturn(true)
        val statsCache: WidgetStatsCache = mock()
        whenever(statsCache.stats).thenReturn(stats)
        val smb = s.smb?.let { (amount, ago) ->
            mock<BS>().also { b ->
                whenever(b.isValid).thenReturn(true)
                whenever(b.amount).thenReturn(amount)
                whenever(b.timestamp).thenReturn(now - ago * min)
            }
        }
        val tt = s.ttMmol?.let { TT(timestamp = now - 25 * min, reason = TT.Reason.ACTIVITY, highTarget = mgdl(it), lowTarget = mgdl(it), duration = (25 + s.ttLeftMin) * min) }
        val persistence: PersistenceLayer = mock()
        persistence.stub {
            onBlocking { getEffectiveProfileSwitchActiveAt(any()) } doReturn null
            onBlocking { getTemporaryTargetActiveAt(any()) } doReturn tt
            onBlocking { getNewestBolusOfType(any()) } doReturn smb
            onBlocking { getRunningModeActiveAt(any()) } doReturn RM(
                timestamp = now - 5 * min, mode = s.mode, duration = if (paused) (5L + s.suspendLeftMin) * min else 0L
            )
        }
        val tbr: ProcessedTbrEbData = mock()
        tbr.stub {
            onBlocking { getTempBasalIncludingConvertedExtended(any()) } doReturn s.tbrRate?.let {
                TB(timestamp = now - s.tbrSinceMin * min, type = TB.Type.NORMAL, isAbsolute = true, rate = it, duration = (s.tbrSinceMin + 30) * min)
            }
        }
        set(w, "profileFunction", profileFunction); set(w, "lastBgData", lastBgData); set(w, "trendCalculator", trend)
        set(w, "uiInteraction", ui); set(w, "dateUtil", dateUtil); set(w, "aapsLogger", mock<AAPSLogger>())
        set(w, "activePlugin", activePlugin); set(w, "iobCobCalculator", iob); set(w, "loop", loop); set(w, "config", config)
        set(w, "persistenceLayer", persistence); set(w, "statsCache", statsCache); set(w, "processedTbrEbData", tbr)
        set(w, "appContext", ctx)
        if (w is KusiWidget) {
            val input = WidgetLogic.BolusInput(
                aps = true, appInitialized = true, pumpInitialized = true, suspended = paused, bolusInQueue = false,
                bgMgdl = bgMgdl, bgTimestamp = bgTime, now = now
            )
            val block = WidgetLogic.bolusBlock(input)
            val wizardBlock = if (s.mode == RM.Mode.SUSPENDED_BY_PUMP || s.mode == RM.Mode.DISCONNECTED_PUMP) WidgetLogic.WizardBlock.PUMP_SUSPENDED else null
            val wizard: WidgetWizard = mock()
            wizard.stub {
                onBlocking { quickBolusBlock(anyOrNull(), anyOrNull(), any()) } doReturn block
                // KUSI HW07: the calculator pill is not locked by a low
                onBlocking { calculatorBlock(anyOrNull(), anyOrNull(), any()) } doReturn WidgetLowWarning.calculatorBlock(input)
                onBlocking { block() } doReturn wizardBlock
            }
            set(w, "widgetWizard", wizard)
            // default glass tint, quick bolus as built (off)
            set(w, "prefs", KusiWidgetPrefs(ctx))
        }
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

    /** The home widget as a launcher shows it at [wDp] x [hDp] on the [wp] wallpaper */
    private fun renderHome(s: St, wDp: Int, hDp: Int, wp: Wallpaper = Wallpaper.DUSK): ViewGroup {
        val ctx: Context = RuntimeEnvironment.getApplication()
        ShadowShowcaseWallpaper.colors = wp.colors
        val w = KusiWidget()
        wire(w, s, ctx)
        val mgr: AppWidgetManager = mock()
        whenever(mgr.getAppWidgetIds(any<ComponentName>())).thenReturn(intArrayOf(1))
        whenever(mgr.getAppWidgetOptions(1)).thenReturn(Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp)
        })
        w.onUpdate(ctx, mgr, intArrayOf(1))
        val cap = argumentCaptor<RemoteViews>()
        verify(mgr, timeout(15_000)).updateAppWidget(eq(1), cap.capture())
        return layOut(cap.firstValue.apply(ctx, FrameLayout(ctx)), wDp, hDp)
    }

    class Lock(val root: ViewGroup, val tier: Tier, val kind: PaletteKind)

    /** The lock widget as the lock screen host shows it: one fixed slot (min = max) */
    private fun renderLock(s: St, wDp: Int, hDp: Int, wp: Wallpaper): Lock {
        val ctx: Context = RuntimeEnvironment.getApplication()
        ShadowShowcaseWallpaper.colors = wp.colors
        val w = LockWidget()
        wire(w, s, ctx)
        val mgr: AppWidgetManager = mock()
        whenever(mgr.getAppWidgetIds(any<ComponentName>())).thenReturn(intArrayOf(1))
        whenever(mgr.getAppWidgetOptions(1)).thenReturn(Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, hDp)
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(wDp.toFloat(), hDp.toFloat())))
        })
        w.onUpdate(ctx, mgr, intArrayOf(1))
        val cap = argumentCaptor<RemoteViews>()
        verify(mgr, timeout(15_000)).updateAppWidget(eq(1), cap.capture())
        val views = cap.firstValue
        val (tier, kind) = Tier.entries.flatMap { t -> PaletteKind.entries.map { k -> t to k } }
            .first { (t, k) -> LockWidgetRenderer.layout(t, k) == views.layoutId }
        return Lock(layOut(views.apply(ctx, FrameLayout(ctx)), wDp, hDp), tier, kind)
    }

    // ------------------------------------------------------------------------------------------------ output

    private fun png(root: View, file: File) {
        file.parentFile?.mkdirs()
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.TRANSPARENT)
        root.draw(Canvas(bmp))
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }

    private fun name(v: View): String = if (v.id == View.NO_ID) v.javaClass.simpleName else v.resources.getResourceEntryName(v.id)

    private fun shown(v: View, root: View): Boolean {
        var c: View? = v
        while (c != null) {
            if (c.visibility != View.VISIBLE) return false
            if (c === root) return true
            c = c.parent as? View
        }
        return true
    }

    private fun rect(r: Rect) = JSONArray(listOf(r.left, r.top, r.right, r.bottom))

    /** Bounds (root px) and text of every shown view with an id: anchors for the anatomy callouts */
    private fun bounds(root: ViewGroup): JSONObject {
        val out = JSONObject()
        fun walk(v: View) {
            if (!shown(v, root)) return
            if (v !== root && v.id != View.NO_ID) {
                val r = Rect(0, 0, v.width, v.height)
                root.offsetDescendantRectToMyCoords(v, r)
                out.put(name(v), JSONObject().put("rect", rect(r)).also { o -> if (v is TextView) o.put("text", v.text.toString()) })
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    /** Every shown text, for the batch report and the captions (quoted as shown) */
    private fun texts(root: ViewGroup): JSONObject {
        val out = JSONObject()
        fun walk(v: View) {
            if (!shown(v, root)) return
            if (v is TextView && v.text.isNotEmpty()) out.put(name(v), v.text.toString().replace(' ', ' ').replace(' ', ' '))
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    private fun write(file: String, json: JSONObject) = File(outDir, file).writeText(json.toString(2))

    private fun lang(): String = RuntimeEnvironment.getApplication().resources.configuration.locales[0].language

    // ------------------------------------------------------------------------------------------------ home widget

    /** Home widget sizes (dp): 5 x 2 and 5 x 3 on a 411 dp wide phone, the Pixel launcher's 4 x 2, a narrow phone */
    private val homeSizes = listOf(406 to 207, 406 to 321, 360 to 170, 340 to 200)

    private fun homeSet(manifest: JSONObject, ids: List<String>, sizes: List<Pair<Int, Int>>, wp: Wallpaper, dpi: String = "") {
        for (id in ids) for ((w, h) in sizes) {
            val root = renderHome(states.getValue(id), w, h, wp)
            val file = "home_${lang()}_${id}_${w}x${h}_${wp.label}$dpi.png"
            png(root, File(outDir, file))
            manifest.put(file, JSONObject().put("density", density()).put("w", root.width).put("h", root.height).put("texts", texts(root)).put("bounds", bounds(root)))
        }
    }

    @Test
    fun `home widget - English`() {
        assertThat(lang()).isEqualTo("en")
        assertThat(density()).isEqualTo(2.625f)
        val m = JSONObject()
        homeSet(m, listOf("S1", "S2", "S3", "S5", "S8", "S10"), listOf(406 to 207), Wallpaper.DUSK)
        homeSet(m, listOf("S1"), homeSizes.drop(1), Wallpaper.DUSK)
        homeSet(m, listOf("S1"), listOf(406 to 207), Wallpaper.PAPER)
        write("manifest_home_en.json", m)
    }

    @Test @RConfig(qualifiers = "de-rDE-w411dp-h891dp-420dpi")
    fun `home widget - German`() {
        assertThat(lang()).isEqualTo("de")
        val m = JSONObject()
        homeSet(m, listOf("S1", "S2"), listOf(406 to 207), Wallpaper.DUSK)
        homeSet(m, listOf("S1", "S2"), listOf(406 to 207), Wallpaper.PAPER)
        write("manifest_home_de.json", m)
    }

    /** The anatomy (A2): one crisp large render of S1 with a temp basal chip */
    @Test @RConfig(qualifiers = "en-rUS-w411dp-h891dp-560dpi")
    fun `home widget - anatomy at 560 dpi`() {
        assertThat(density()).isEqualTo(3.5f)
        val m = JSONObject()
        homeSet(m, listOf("S1tbr", "S1"), listOf(406 to 207), Wallpaper.DUSK, "_560")
        write("manifest_home_anatomy.json", m)
    }

    // ------------------------------------------------------------------------------------------------ lock widget

    private fun lockOne(m: JSONObject, id: String, w: Int, h: Int, wp: Wallpaper): Lock {
        val r = renderLock(states.getValue(id), w, h, wp)
        val file = "lock_${lang()}_${id}_${w}x${h}_${wp.label}.png"
        png(r.root, File(outDir, file))
        m.put(file, JSONObject().put("tier", r.tier.name).put("palette", r.kind.name).put("density", density())
            .put("w", r.root.width).put("h", r.root.height).put("texts", texts(r.root)))
        return r
    }

    /**
     * The smallest slot (by area, then width) where the provider picks tier M for [id]: at 99 dp the third line (HIGH
     * pill, basal, temp target) does not fit and the provider steps down to S. Widths 192..280, heights 99..165 dp.
     */
    private fun smallestM(id: String): Pair<Int, Int>? {
        val slots = listOf(192, 224, 256, 280).flatMap { w -> (99..165 step 6).map { h -> w to h } }.sortedWith(compareBy({ it.first * it.second }, { it.first }))
        return slots.firstOrNull { (w, h) -> renderLock(states.getValue(id), w, h, Wallpaper.DUSK).tier == Tier.M }
    }

    private fun lockSet(m: JSONObject) {
        val all = listOf("S1", "S2", "S3", "S4", "S5", "S6", "S7", "S8", "S10")
        // the states whose extra line (HIGH pill, basal line, temp target line) needs tier M
        val chosen = JSONObject()
        val mSlots = listOf("S2", "S3", "S8").associateWith { smallestM(it) }
        for ((id, slot) in mSlots) chosen.put(id, slot?.let { "${it.first}x${it.second}" } ?: JSONObject.NULL)
        for (wp in Wallpaper.entries) {
            for (id in all) {
                // LockStar's slot, LockStar's wider slot, and the large tier L (time in range 24 h) at its smallest size
                lockOne(m, id, 192, 99, wp)
                lockOne(m, id, 280, 99, wp)
                lockOne(m, id, 280, 170, wp)
            }
            for ((id, slot) in mSlots) slot?.let { (w, h) -> lockOne(m, id, w, h, wp) }
        }
        m.put("smallestM", chosen)
    }

    @Test @RConfig(qualifiers = "en-rUS-w384dp-h832dp-450dpi")
    fun `lock widget - English`() {
        assertThat(lang()).isEqualTo("en")
        assertThat(density()).isEqualTo(2.8125f)
        val m = JSONObject()
        lockSet(m)
        write("manifest_lock_en.json", m)
    }

    @Test @RConfig(qualifiers = "de-rDE-w384dp-h832dp-450dpi")
    fun `lock widget - German`() {
        assertThat(lang()).isEqualTo("de")
        val m = JSONObject()
        lockSet(m)
        write("manifest_lock_de.json", m)
    }

    // ------------------------------------------------------------------------------------------------ clip audit set (A9)

    /** The launcher sizes of the shipped clipping audit (KusiWidgetLayoutTest) */
    private val auditSizes = listOf(406 to 207, 406 to 321, 360 to 170, 360 to 342, 421 to 413, 450 to 207, 340 to 200)
    private val auditScales = listOf(1.0f, 1.15f, 1.3f)

    /** The one cut that is designed (KusiWidgetLayoutTest.byDesign): a narrow widget gives the profile name way for the basal chip */
    private fun byDesign(f: HomeWidgetClipCheck.Finding, root: View, wDp: Int): Boolean =
        !WidgetLogic.showCarbsPill(wDp.toFloat()) && f.view == "profile" && f.problem.startsWith("ellipsized") &&
            root.findViewById<View>(R.id.basal)?.let { shown(it, root) } == true

    private fun auditOne(cases: JSONArray, id: String, w: Int, h: Int, fs: Float, dir: String): List<HomeWidgetClipCheck.Finding> {
        val root = renderHome(states.getValue(id), w, h)
        val found = HomeWidgetClipCheck.check(root)
        val real = found.filterNot { byDesign(it, root, w) }
        val scale = if (fs == 1f) "1.0" else fs.toString()
        val file = "$dir/${id}_${w}x${h}_${lang()}_$scale.png"
        png(root, File(outDir, file))
        cases.put(JSONObject().put("file", file).put("state", id).put("w", w).put("h", h).put("lang", lang()).put("fontScale", fs)
            .put("pxW", root.width).put("pxH", root.height).put("byDesign", found.size - real.size)
            .put("findings", JSONArray(real.map { JSONObject().put("view", it.view).put("text", it.text).put("problem", it.problem).put("rect", rect(it.rect)) })))
        return real
    }

    private fun audit(language: String) {
        RuntimeEnvironment.setQualifiers(if (language == "de") "+de-rDE" else "+en-rUS")
        val cases = JSONArray()
        var findings = 0
        for (fs in auditScales) {
            RuntimeEnvironment.setFontScale(fs)
            assertThat(RuntimeEnvironment.getApplication().resources.configuration.fontScale).isEqualTo(fs)
            assertThat(lang()).isEqualTo(language)
            for (id in listOf("S1", "S2", "S8", "S10")) for ((w, h) in auditSizes) findings += auditOne(cases, id, w, h, fs, "audit").size
        }
        write("audit_$language.json", JSONObject().put("cases", cases.length()).put("findings", findings).put("list", cases))
        println("SHOWCASE AUDIT $language: ${cases.length()} cases, $findings findings")
        assertThat(findings).isEqualTo(0)
    }

    @Test @RConfig(qualifiers = "de-rDE-w384dp-h832dp-450dpi")
    fun `clip audit set - German`() = audit("de")

    @Test @RConfig(qualifiers = "en-rUS-w384dp-h832dp-450dpi")
    fun `clip audit set - English`() = audit("en")

    /**
     * Deliberate failures outside the shipped matrix, for the audit image: the largest system font (2.0, Android 14) and
     * a slot lower than the declared two rows. The clip check has to report them.
     */
    @Test @RConfig(qualifiers = "de-rDE-w384dp-h832dp-450dpi")
    fun `clip audit set - deliberate failures`() {
        val cases = JSONArray()
        RuntimeEnvironment.setFontScale(2.0f)
        val big = auditOne(cases, "S2", 406, 207, 2.0f, "fail") + auditOne(cases, "S1", 406, 207, 2.0f, "fail")
        RuntimeEnvironment.setFontScale(1.0f)
        val low = auditOne(cases, "S1", 406, 110, 1.0f, "fail") + auditOne(cases, "S2", 340, 120, 1.0f, "fail")
        write("fail_de.json", JSONObject().put("list", cases))
        assertThat(big.size + low.size).isGreaterThan(0)
    }
}
