package app.aaps.kusi.widget

import android.app.Activity
import android.app.Application
import android.app.LocaleManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.text.Layout
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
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
import app.aaps.kusi.widget.WidgetLogic.Block
import app.aaps.kusi.widget.WidgetLogic.WizardBlock
import app.aaps.kusi.widgets.R
import app.aaps.core.ui.R as CoreR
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
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.timeout
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import org.robolectric.annotation.Config as RConfig

/**
 * The language of everything the kusi widgets show, rendered as 4.x runs them on a German phone with AAPS set to English
 * (the case it guards: the 3.4 lock widget read "jetzt · IOB 2,95 U", the 4.x one "now · IOB 2,80 U").
 *
 * The setting on the phone: the phone in German (de-CH or de-DE), AAPS set to English. 4.x hands the AAPS language to
 * Android as the app's language (MainApp.applyAppLanguage), so the application context the widgets get is English
 * (Android puts the app language in front of the phone's: [en, de-CH]) while LocaleManager.systemLocales and the host
 * that inflates the layout (launcher, LockStar) stay German. This test builds exactly that split: an English app
 * context with the phone's LocaleManager, and a host context in the phone's language that applies the RemoteViews.
 * The 12 / 24 h setting is left unset, as on a phone where nobody touched it: then the clock follows the language.
 *
 * Both real providers ([KusiWidget], [LockWidget]) render every state through their own code and are laid out with the
 * framework; the visible texts and the content descriptions are checked exactly, plus a list of words of the other
 * language that may appear nowhere. German phone: German like 3.4. English phone: English. A phone language without a
 * kusi translation (fr-CH): English throughout, the host labels too. PNGs of every render go to build/kusi-langaudit.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RConfig(sdk = [35], qualifiers = "de-rCH-w384dp-h832dp-450dpi")
class KusiWidgetLanguageRenderTest {

    private val min = 60_000L

    /** Sat 28 Nov 2026 14:03 in Zurich */
    private val now = 1_795_870_980_000L
    private val at1318 = 1_795_868_280_000L
    private val yesterday2340 = 1_795_819_200_000L
    private val twoDaysAgo2340 = 1_795_732_800_000L

    private val stats = WidgetStatsCache.Stats(93, 91, 89, 34.2, 30, 128.0, 6.1, 14)

    private val outDir = File("build/kusi-langaudit").also { it.mkdirs() }

    private lateinit var defaultZone: TimeZone
    private lateinit var defaultLocale: Locale

    @Before
    fun setUp() {
        defaultZone = TimeZone.getDefault()
        defaultLocale = Locale.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Zurich"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(defaultZone)
        Locale.setDefault(defaultLocale)
        LockWidget().onDeleted(RuntimeEnvironment.getApplication(), intArrayOf(1))
    }

    // ------------------------------------------------------------------------------------------------ the phone

    /**
     * A phone in [systemTags] (its LocaleManager.systemLocales, Resources.getSystem() and the widget host) running 4.x
     * AAPS with the app language [appLanguage] ("en" by default; null = AAPS follows the phone).
     * [localeService] replaces the phone's LocaleManager (a list the qualifiers cannot express, failures).
     */
    private inner class Phone(
        val systemTags: String,
        appLanguage: String? = "en",
        badge: String? = null,
        localeService: LocaleManager? = null
    ) {

        val system: LocaleList = LocaleList.forLanguageTags(systemTags)
        val tag: String = systemTags.substringBefore(',')
        val application: Application = RuntimeEnvironment.getApplication()

        /** The host (launcher, SystemUI for LockStar): resolves the layout labels in the phone's languages */
        val host: Context
        /** The application context 4.x gives the widgets: in the app language */
        val app: Context

        init {
            val first = system[0]
            RuntimeEnvironment.setQualifiers("+${first.language}" + (if (first.country.isNotEmpty()) "-r${first.country}" else ""))
            host = application.createConfigurationContext(Configuration(application.resources.configuration).apply { setLocales(system) })
            // Android puts the app language in front of the phone's (LocaleOverlayHelper), and moves the default locale to it
            val appLocales = appLanguage?.let { LocaleList(*(listOf(Locale.forLanguageTag(it)) + (0 until system.size()).map { i -> system[i] }).distinct().toTypedArray()) } ?: system
            Locale.setDefault(appLocales[0])
            val base = application.createConfigurationContext(Configuration(application.resources.configuration).apply { setLocales(appLocales) })
            app = AppContext(base, localeService, badge)
        }
    }

    /** The application context: its own LocaleManager when given, and the test app's "TEST" badge the way its build sets it (a resource value) */
    private class AppContext(base: Context, private val localeService: LocaleManager?, private val badge: String?) : ContextWrapper(base) {

        private val badgeResources: Resources? by lazy { badge?.let { BadgeResources(baseContext.resources, it) } }
        override fun getApplicationContext(): Context = this
        override fun getResources(): Resources = badgeResources ?: super.getResources()
        override fun getSystemService(name: String): Any? = if (name == Context.LOCALE_SERVICE && localeService != null) localeService else super.getSystemService(name)
        override fun createConfigurationContext(overrideConfiguration: Configuration): Context =
            AppContext(super.createConfigurationContext(overrideConfiguration), localeService, badge)
    }

    @Suppress("DEPRECATION")
    private class BadgeResources(base: Resources, private val badge: String) : Resources(base.assets, base.displayMetrics, base.configuration) {

        override fun getText(id: Int): CharSequence = if (id == R.string.kusi_widget_badge) badge else super.getText(id)
        override fun getString(id: Int): String = if (id == R.string.kusi_widget_badge) badge else super.getString(id)
    }

    // ------------------------------------------------------------------------------------------------ the states

    /** One state of the read-only data both widgets show */
    private data class S(
        val name: String,
        val bgMgdl: Double? = 115.0,
        val ageMin: Long = 0,
        val bgAt: Long? = null,
        val arrow: TrendArrow = TrendArrow.FLAT,
        val ttMinutesLeft: Int? = null,
        val mode: RM.Mode = RM.Mode.CLOSED_LOOP,
        val suspendLeftMin: Int = 0,
        val pumpSuspended: Boolean = false,
        /** absolute temp basal (U/h) started 25 min ago */
        val tbRate: Double? = null,
        val smbAgoMin: Long? = null,
        val bolusBlock: Block? = null,
        val wizardBlock: WizardBlock? = null,
        val loopAgoMin: Long? = 2,
        val badge: String? = null,
        /** KUSI HW07: the calculator pill's lock, every quick-bolus lock except LOW (WidgetWizard.calculatorBlock) */
        val calculatorBlock: Block? = bolusBlock?.takeUnless { it == Block.LOW }
    )

    private fun set(target: Any, name: String, value: Any?) {
        val f = target.javaClass.getDeclaredField(name)
        f.isAccessible = true
        f.set(target, value)
    }

    /** The injected sources of both providers (same field names), read-only mocks of [s] */
    private fun wire(w: Any, s: S, ctx: Context) {
        val bgAt = s.bgAt ?: (now - s.ageMin * min)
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
        whenever(lastBgData.lastBg()).thenReturn(s.bgMgdl?.let { InMemoryGlucoseValue(timestamp = bgAt, value = it, trendArrow = s.arrow) })
        val trend: TrendCalculator = mock()
        whenever(trend.getTrendArrow(anyOrNull())).thenReturn(s.arrow)
        val ui: UiInteraction = mock()
        whenever(ui.mainActivity).thenReturn(Activity::class)
        val dateUtil: DateUtil = mock()
        whenever(dateUtil.now()).thenReturn(now)
        val pump: PumpWithConcentration = mock()
        whenever(pump.isSuspended()).thenReturn(s.pumpSuspended)
        whenever(pump.isInitialized()).thenReturn(true)
        val activePlugin: ActivePlugin = mock()
        whenever(activePlugin.activePump).thenReturn(pump)
        val iob: IobCobCalculator = mock()
        iob.stub {
            onBlocking { calculateIobFromBolus() } doReturn IobTotal(now, iob = 2.45)
            onBlocking { calculateIobFromTempBasalsIncludingConvertedExtended() } doReturn IobTotal(now, basaliob = 0.5)
            onBlocking { getCobInfo(any()) } doReturn CobInfo(now, 25.0, 0.0)
        }
        whenever(iob.ads).thenReturn(mock())
        val loop: Loop = mock()
        loop.stub {
            onBlocking { runningMode() } doReturn s.mode
            onBlocking { minutesToEndOfSuspend() } doReturn s.suspendLeftMin
        }
        whenever(loop.lastRun).thenReturn(s.loopAgoMin?.let { ago -> Loop.LastRun().also { it.lastAPSRun = now - ago * min } })
        val config: Config = mock()
        whenever(config.appInitialized).thenReturn(true)
        whenever(config.APS).thenReturn(true)
        val statsCache: WidgetStatsCache = mock()
        whenever(statsCache.stats).thenReturn(stats)
        val smb: BS? = s.smbAgoMin?.let { ago ->
            mock<BS>().also {
                whenever(it.amount).thenReturn(0.35)
                whenever(it.timestamp).thenReturn(now - ago * min)
                whenever(it.isValid).thenReturn(true)
            }
        }
        val suspended = s.mode.pausesLoopExecution()
        val persistence: PersistenceLayer = mock()
        persistence.stub {
            onBlocking { getEffectiveProfileSwitchActiveAt(any()) } doReturn null
            onBlocking { getTemporaryTargetActiveAt(any()) } doReturn s.ttMinutesLeft?.let {
                TT(timestamp = now - 25 * min, reason = TT.Reason.ACTIVITY, highTarget = 99.0, lowTarget = 99.0, duration = (25L + it) * min)
            }
            onBlocking { getNewestBolusOfType(any()) } doReturn smb
            onBlocking { getRunningModeActiveAt(any()) } doReturn RM(
                timestamp = now - 5 * min, mode = s.mode, duration = if (suspended) (5L + s.suspendLeftMin) * min else 0L
            )
        }
        val tbr: ProcessedTbrEbData = mock()
        tbr.stub {
            onBlocking { getTempBasalIncludingConvertedExtended(any()) } doReturn s.tbRate?.let {
                TB(timestamp = now - 25 * min, type = TB.Type.NORMAL, isAbsolute = true, rate = it, duration = 30 * min)
            }
        }
        set(w, "profileFunction", profileFunction); set(w, "lastBgData", lastBgData); set(w, "trendCalculator", trend)
        set(w, "uiInteraction", ui); set(w, "dateUtil", dateUtil); set(w, "aapsLogger", mock<AAPSLogger>())
        set(w, "activePlugin", activePlugin); set(w, "iobCobCalculator", iob); set(w, "loop", loop); set(w, "config", config)
        set(w, "persistenceLayer", persistence); set(w, "statsCache", statsCache); set(w, "processedTbrEbData", tbr)
        set(w, "appContext", ctx)
        if (w is KusiWidget) {
            val wizard: WidgetWizard = mock()
            wizard.stub {
                onBlocking { quickBolusBlock(anyOrNull(), anyOrNull(), any()) } doReturn s.bolusBlock
                onBlocking { calculatorBlock(anyOrNull(), anyOrNull(), any()) } doReturn s.calculatorBlock
                onBlocking { block() } doReturn s.wizardBlock
            }
            set(w, "widgetWizard", wizard)
            set(w, "prefs", KusiWidgetPrefs(ctx))
        }
    }

    private fun manager(wDp: Int, hDp: Int): AppWidgetManager {
        val mgr: AppWidgetManager = mock()
        whenever(mgr.getAppWidgetIds(any<ComponentName>())).thenReturn(intArrayOf(1))
        whenever(mgr.getAppWidgetOptions(1)).thenReturn(Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, hDp)
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(wDp.toFloat(), hDp.toFloat())))
        })
        return mgr
    }

    /** What a host shows: the RemoteViews the provider sent, applied in the host's language and laid out at [wDp] x [hDp] */
    private class Shown(val view: View, val wPx: Int, val hPx: Int)

    private fun show(views: RemoteViews, phone: Phone, wDp: Int, hDp: Int): Shown {
        val d = phone.host.resources.displayMetrics.density
        val pw = Math.round(wDp * d)
        val ph = Math.round(hDp * d)
        val view = views.apply(phone.host, FrameLayout(phone.host))
        view.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, pw, ph)
        return Shown(view, pw, ph)
    }

    /** One broadcast: a new provider instance, as Android creates one per broadcast */
    private fun renderHome(phone: Phone, s: S, wDp: Int = 406, hDp: Int = 207): Shown {
        val w = KusiWidget()
        wire(w, s, phone.app)
        val mgr = manager(wDp, hDp)
        w.onUpdate(phone.app, mgr, intArrayOf(1))
        val cap = argumentCaptor<RemoteViews>()
        verify(mgr, timeout(15_000)).updateAppWidget(eq(1), cap.capture())
        return show(cap.firstValue, phone, wDp, hDp)
    }

    private fun renderLock(phone: Phone, s: S, wDp: Int = 192, hDp: Int = 99): Shown {
        val w = LockWidget()
        wire(w, s, phone.app)
        val mgr = manager(wDp, hDp)
        w.onUpdate(phone.app, mgr, intArrayOf(1))
        val cap = argumentCaptor<RemoteViews>()
        verify(mgr, timeout(15_000)).updateAppWidget(eq(1), cap.capture())
        return show(cap.firstValue, phone, wDp, hDp)
    }

    // ------------------------------------------------------------------------------------------------ reading the result

    private fun shown(v: View): Boolean = generateSequence(v) { it.parent as? View }.all { it.visibility == View.VISIBLE }

    /** NBSP, thin and narrow spaces as plain spaces, so the expectations stay readable */
    private fun norm(s: CharSequence?): String? = s?.toString()?.replace(' ', ' ')?.replace(' ', ' ')?.replace(' ', ' ')

    /** Visible texts ("id" -> text) and content descriptions ("desc:id" -> text) of the shown widget */
    private fun texts(shown: Shown): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var labels = 0
        fun walk(v: View) {
            if (!shown(v)) return
            val name = if (v.id == View.NO_ID) null else v.resources.getResourceEntryName(v.id)
            if (v is TextView && v.text.isNotEmpty()) out[name ?: "label${labels++}"] = norm(v.text)!!
            if (!v.contentDescription.isNullOrEmpty()) out["desc:${name ?: "view${labels++}"}"] = norm(v.contentDescription)!!
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(shown.view)
        return out
    }

    /**
     * What the shown widget draws ("id" -> text): each text up to the end of the last line it shows (maxLines), so an
     * item a one-line text leaves out at its break ("KEINE DATEN  ·  seit gestern 23:40" drawn as "KEINE DATEN") is not
     * counted as shown. [texts] has the whole text (what TalkBack reads).
     */
    private fun drawn(shown: Shown): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var labels = 0
        fun walk(v: View) {
            if (!shown(v)) return
            val id = if (v.id == View.NO_ID) null else v.resources.getResourceEntryName(v.id)
            if (v is TextView && v.text.isNotEmpty()) {
                val name = id ?: "label${labels++}"
                val layout = v.layout
                val lines = minOf(layout.lineCount, v.maxLines.takeIf { it > 0 } ?: Int.MAX_VALUE)
                for (i in 0 until lines) assertWithMessage("'$name' \"${v.text}\" line $i ellipsized").that(layout.getEllipsisCount(i)).isEqualTo(0)
                out[name] = norm(v.text.subSequence(0, layout.getLineEnd(lines - 1)))!!.trimEnd()
            }
            // the same names as in [texts], which also counts a described view without an id
            if (!v.contentDescription.isNullOrEmpty() && id == null) labels++
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(shown.view)
        return out
    }

    /** English words a German widget must never show (3.4 showed none), and the German ones an English widget must not */
    private val englishWords = listOf(
        "now", "ago", "since", "left", "for", "Target", "Time in range", "No data", "last", "LOW", "HIGH", "OLD", "NO DATA",
        "In range", "Temp target", "off", "stalled", "Carbs", "yesterday", "Paused", "Disconnected", "Pump stopped", "calculator",
        "locked", "Average", "Estimated", "Sensitivity", "PM", "AM", "d", "COB", "Glucose", "percent", "days", "min"
    ).map { Regex("(?<![\\p{L}])${Regex.escape(it)}(?![\\p{L}])") }

    private val germanWords = listOf(
        "jetzt", "vor", "seit", "noch", "Ziel", "Keine", "zuletzt", "TIEF", "HOCH", "ALT", "KEINE DATEN", "KH", "Glukose",
        "gesperrt", "Pausiert", "Getrennt", "T", "gestern", "Std", "Min.", "Prozent", "Zeit", "Pumpe", "Rechner", "aus", "steht",
        "Temp-Ziel", "Tage", "Durchschnittliche", "Geschätztes", "Empfindlichkeit"
    ).map { Regex("(?<![\\p{L}])${Regex.escape(it)}(?![\\p{L}.])") }

    private fun german(tag: String) = tag.startsWith("de")

    /** Every text and description in the phone's language: none of the other language's words */
    private fun assertOneLanguage(texts: Map<String, String>, phone: Phone, case: String) {
        val foreign = if (german(phone.tag)) englishWords else germanWords
        for ((k, v) in texts) for (r in foreign)
            assertWithMessage("$case ${phone.tag}: '$k' = \"$v\" has the word '${r.pattern}' of the other language").that(r.containsMatchIn(v)).isFalse()
    }

    /** [expected] values are exact; "!id" = must not be shown */
    private fun assertTexts(texts: Map<String, String>, expected: Map<String, String?>, phone: Phone, case: String) {
        for ((k, v) in expected) {
            if (v == null) assertWithMessage("$case ${phone.tag}: '$k' not shown, all: $texts").that(texts).doesNotContainKey(k)
            else assertWithMessage("$case ${phone.tag}: '$k', all: $texts").that(texts[k]).isEqualTo(v)
        }
    }

    // ------------------------------------------------------------------------------------------------ PNGs

    private fun png(shown: Shown, surface: String, state: String, phone: Phone) {
        val bmp = Bitmap.createBitmap(shown.wPx, shown.hPx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (surface.startsWith("home")) {
            // a mid-dark wallpaper behind the glass
            c.drawRect(0f, 0f, shown.wPx.toFloat(), shown.hPx.toFloat(), Paint().apply {
                shader = LinearGradient(0f, 0f, shown.wPx.toFloat(), shown.hPx.toFloat(), 0xFF35506B.toInt(), 0xFF1D2733.toInt(), Shader.TileMode.CLAMP)
            })
        } else c.drawColor(Color.BLACK)
        shown.view.draw(c)
        FileOutputStream(File(outDir, "${surface}_${state}_${phone.tag}.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ------------------------------------------------------------------------------------------------ expectations

    /** German like 3.4 on a German phone, English on an English one and on a phone language without a kusi translation */
    private inner class Lang(val phone: Phone) {

        val de = german(phone.tag)
        fun t(de: String, en: String) = if (this.de) de else en

        /** The clock: 24 h in German and fr-CH, 12 h in en-US (no explicit setting on the phone) */
        fun clock(h24: String, h12: String) = if (phone.tag == "en-US") h12 else h24
    }

    private val homeStates = listOf(
        S("inrange"),
        S("age3", ageMin = 3),
        // KUSI HW11: the age of a current reading turns amber from 6 min (the one table of every surface)
        S("age8", ageMin = 8),
        S("low", bgMgdl = 63.0, arrow = TrendArrow.FORTY_FIVE_DOWN, bolusBlock = Block.LOW),
        // KUSI HW07: the calculator pill is open in a low and warns; < 54 mg/dL or a double arrow is "very low"
        S("urgentlow", bgMgdl = 50.0, arrow = TrendArrow.DOUBLE_DOWN, bolusBlock = Block.LOW),
        S("high", bgMgdl = 225.0, arrow = TrendArrow.SINGLE_UP),
        S("stale", ageMin = 17, bolusBlock = Block.STALE),
        S("stalelow", bgMgdl = 63.0, ageMin = 17, bolusBlock = Block.STALE),
        S("stalehigh", bgMgdl = 225.0, ageMin = 17, bolusBlock = Block.STALE),
        S("nodata", bgAt = at1318, bolusBlock = Block.STALE),
        S("nodatalow", bgMgdl = 61.0, bgAt = at1318, bolusBlock = Block.STALE),
        S("nodatayesterday", bgAt = yesterday2340, bolusBlock = Block.STALE),
        S("nodataolder", bgAt = twoDaysAgo2340, bolusBlock = Block.STALE),
        S("never", bgMgdl = null, bolusBlock = Block.NO_BG),
        S("temptarget", ttMinutesLeft = 35),
        S("pumpsuspended", pumpSuspended = true, wizardBlock = WizardBlock.PUMP_SUSPENDED),
        S("disconnected", mode = RM.Mode.DISCONNECTED_PUMP, suspendLeftMin = 25, bolusBlock = Block.SUSPENDED),
        S("paused", mode = RM.Mode.SUSPENDED_BY_USER, suspendLeftMin = 25, bolusBlock = Block.SUSPENDED),
        S("loopoff", mode = RM.Mode.DISABLED_LOOP),
        S("zerotemp", tbRate = 0.0),
        S("hightemp", tbRate = 1.6),
        S("smb", smbAgoMin = 3),
        S("testbadge", badge = "TEST")
    )

    private fun homeExpected(s: S, l: Lang): Map<String, String?> {
        val common = mapOf(
            "tir1_label" to "24 h", "tir2_label" to l.t("7 T", "7 d"), "tir3_label" to l.t("30 T", "30 d"),
            "tir1" to "93 %", "tir2" to "91 %", "tir3" to "89 %",
            "desc:tir1" to l.t("Zeit im Zielbereich 24 h: 93 %", "Time in range 24 h: 93 %"),
            "desc:tir2" to l.t("Zeit im Zielbereich 7 T: 91 %", "Time in range 7 d: 91 %"),
            "desc:tir3" to l.t("Zeit im Zielbereich 30 T: 89 %", "Time in range 30 d: 89 %"),
            "mean_label" to l.t("Ø Glukose", "Ø Glucose"), "mean_value" to "7,1", "a1c_label" to "HbA1c", "a1c_value" to "6,1 %",
            "desc:mean_row" to l.t("Durchschnittliche Glukose, 14 Tage: 7,1 mmol/l", "Average glucose, 14 days: 7,1 mmol/L"),
            "desc:a1c_row" to l.t("Geschätztes HbA1c, 14 Tage: 6,1 Prozent", "Estimated HbA1c, 14 days: 6,1 percent"),
            // the labels without an id, in layout order
            "label0" to "IOB", "iob" to l.t("2,95 IE", "2,95 U"), "label1" to l.t("KH", "COB"), "cob" to "25 g", "label2" to "TDD", "tdd" to l.t("34,2 IE", "34,2 U"),
            "profile" to (if (s.badge != null) "${s.badge}  Generic ABC" else "Generic ABC")
        )
        // the calculator pill's lock: every quick-bolus lock except LOW (KUSI HW07)
        val bolusReason = when (s.calculatorBlock) {
            Block.LOW       -> error("the calculator is never locked by LOW")
            Block.STALE     -> l.t("Glukose-Daten zu alt", "Glucose data too old")
            Block.NO_BG     -> l.t("Keine Glukosedaten", "No glucose data")
            Block.SUSPENDED -> l.t("Loop pausiert oder Pumpe getrennt", "Loop suspended or pump disconnected")
            else            -> null
        }
        val wizardReason = if (s.wizardBlock == WizardBlock.PUMP_SUSPENDED) l.t("Pumpe pausiert oder getrennt", "Pump suspended or disconnected") else null
        val lowWarning = when (s.name) {
            "low"       -> l.t("Glukose tief: 3,5.", "Glucose is low: 3,5.")
            "urgentlow" -> l.t("Glukose sehr tief: 2,8.", "Glucose is very low: 2,8.")
            else        -> null
        }
        val carbs = (bolusReason ?: wizardReason)?.let { l.t("Bolus-Rechner gesperrt: $it", "Bolus calculator locked: $it") }
            ?: lowWarning?.let { l.t("Bolus-Rechner. $it", "Bolus calculator. $it") }
            ?: l.t("Bolus-Rechner", "Bolus calculator")
        val target = if (s.ttMinutesLeft != null) "5,5 " + l.t("noch 35′", "35′ left") else "5,0"
        val targetDesc = if (s.ttMinutesLeft != null) l.t("Ziel 5,5, noch 35′", "Target 5,5, 35′ left") else l.t("Ziel 5,0", "Target 5,0")
        val basal: String? = when (s.name) {
            "pumpsuspended" -> l.t("Pumpe gestoppt", "Pump stopped")
            "disconnected"  -> l.t("Getrennt noch 25′", "Disconnected 25′ left")
            "paused"        -> l.t("Pausiert noch 25′", "Paused 25′ left")
            "zerotemp"      -> l.t("0 IE/h seit 25′", "0 U/h for 25′")
            "hightemp"      -> l.t("1,60 IE/h", "1,60 U/h")
            "smb"           -> l.t("SMB 0,35 IE · vor 3′", "SMB 0,35 U · 3′ ago")
            else            -> null
        }
        val bg: Map<String, String?> = when (s.name) {
            "inrange", "testbadge", "temptarget", "pumpsuspended", "disconnected", "paused", "loopoff", "zerotemp", "hightemp", "smb" ->
                mapOf("bg" to "6,4", "age" to l.t("jetzt", "now"), "bg_status" to null)
            "age3"            -> mapOf("bg" to "6,4", "age" to l.t("vor 3′", "3′ ago"))
            "age8"            -> mapOf("bg" to "6,4", "age" to l.t("vor 8′", "8′ ago"))
            "low"             -> mapOf("bg" to "3,5", "age" to l.t("jetzt", "now"))
            "urgentlow"       -> mapOf("bg" to "2,8", "age" to l.t("jetzt", "now"))
            "high"            -> mapOf("bg" to "12,5", "age" to l.t("jetzt", "now"))
            "stale"           -> mapOf("bg" to "6,4", "age" to null, "bg_status" to l.t("vor 17 Min.", "17 min ago"), "desc:bg" to l.t("6,4, vor 17 Min.", "6,4, 17 min ago"))
            "stalelow"        -> mapOf("bg" to "3,5", "bg_status" to l.t("vor 17 Min. · zuletzt tief", "17 min ago · last: low"))
            "stalehigh"       -> mapOf("bg" to "12,5", "bg_status" to l.t("vor 17 Min. · zuletzt hoch", "17 min ago · last: high"))
            "nodata"          -> l.clock("13:18", "1:18 PM").let { mapOf("bg_status" to l.t("Keine Daten seit $it", "No data since $it"), "desc:bg" to l.t("Keine Daten seit $it", "No data since $it")) }
            "nodatalow"       -> l.clock("13:18", "1:18 PM").let {
                mapOf("bg_status" to l.t("Keine Daten seit $it\nzuletzt 3,4 tief", "No data since $it\nlast: 3,4 low"), "desc:bg" to l.t("Keine Daten seit $it · zuletzt 3,4 tief", "No data since $it · last: 3,4 low"))
            }
            "nodatayesterday" -> l.clock("23:40", "11:40 PM").let { mapOf("bg_status" to l.t("Keine Daten seit $it", "No data since $it")) }
            "nodataolder"     -> mapOf("bg_status" to when (l.phone.tag) {
                "en-US" -> "No data since 11/26, 11:40 PM"
                "fr-CH" -> "No data since 26.11. 23:40"
                else    -> "Keine Daten seit 26.11., 23:40"
            })
            "never"           -> mapOf("bg_status" to l.t("Keine Daten", "No data"), "desc:bg" to l.t("Keine Daten", "No data"))
            else              -> error(s.name)
        }
        return common + bg + mapOf(
            "target" to target, "desc:target" to targetDesc, "desc:carbs" to carbs,
            "basal_text" to basal, "desc:basal" to basal?.let { "Basal $it" }
        )
    }

    private val lockStates = listOf(
        S("inrange"),
        S("age4", ageMin = 4),
        S("age8", ageMin = 8),
        S("low", bgMgdl = 63.0, arrow = TrendArrow.FORTY_FIVE_DOWN, tbRate = 0.0),
        S("urgentlow", bgMgdl = 50.0, arrow = TrendArrow.DOUBLE_DOWN, tbRate = 0.0),
        S("high", bgMgdl = 225.0, arrow = TrendArrow.SINGLE_UP, tbRate = 1.6),
        S("stale", ageMin = 17),
        S("stalelow", bgMgdl = 63.0, ageMin = 17),
        S("stalehigh", bgMgdl = 225.0, ageMin = 17),
        S("nodata", bgAt = at1318),
        S("nodatalow", bgMgdl = 61.0, bgAt = at1318),
        S("nodatayesterday", bgAt = yesterday2340),
        S("nodataolder", bgAt = twoDaysAgo2340),
        S("never", bgMgdl = null),
        S("nodataloopstalled", bgAt = at1318, loopAgoMin = 45),
        S("loopoff", mode = RM.Mode.DISABLED_LOOP),
        // LW03: late (amber) from 6′, stalled (red) from 15′, as on Calm home and the watch
        S("looplate", loopAgoMin = 10),
        S("loopstalled", loopAgoMin = 35),
        S("pumpsuspended", pumpSuspended = true),
        S("disconnected", mode = RM.Mode.DISCONNECTED_PUMP, suspendLeftMin = 25),
        S("temptarget", ttMinutesLeft = 35),
        S("carbs"),
        S("testbadge", badge = "TEST"),
        S("nodatabadge", bgAt = at1318, badge = "TEST")
    )

    /** The state a badge state shows apart from the test app's "TEST" in front of the meta line */
    private fun base(s: S): String = when (s.name) {
        "testbadge"   -> "inrange"
        "nodatabadge" -> "nodata"
        else          -> s.name
    }

    /** "seit 13:18" etc.: the phone's clock and date format, the phone's language */
    private fun since(n: String, l: Lang): String? = when (n) {
        "nodata", "nodatalow", "nodataloopstalled" -> l.t("seit ", "since ") + l.clock("13:18", "1:18 PM")
        "nodatayesterday"                          -> l.t("seit gestern ", "since yesterday ") + l.clock("23:40", "11:40 PM")
        "nodataolder"                              -> when (l.phone.tag) {
            "en-US" -> "since 11/26 11:40 PM"
            "fr-CH" -> "since 26.11. 23:40"
            else    -> "seit 26.11. 23:40"
        }
        else                                       -> null
    }

    /** Lock widget texts at LockStar's default size 359 x 274 (tier L: pill, digits and three lines), exact */
    private fun lockExpected(s: S, l: Lang): Map<String, String?> {
        val n = base(s)
        val iob = l.t("IOB 2,95 IE", "IOB 2,95 U") // KUSI IF05
        val nowMeta = l.t("jetzt", "now") + "  ·  " + iob
        val pill: String? = when (n) {
            "low", "urgentlow"                                 -> l.t("TIEF", "LOW")
            "high"                                             -> l.t("HOCH", "HIGH")
            "stale", "stalelow", "stalehigh"                   -> l.t("ALT", "OLD")
            "nodata", "nodatalow", "nodatayesterday", "nodataolder", "never", "nodataloopstalled" -> l.t("KEINE DATEN", "NO DATA")
            else                                               -> null
        }
        val since = since(n, l)
        val loop: String? = when (n) {
            "loopoff", "pumpsuspended", "disconnected" -> l.t("Loop aus", "Loop off")
            "looplate"                                 -> l.t("Loop seit 10′", "Loop 10′ ago")
            "loopstalled"                              -> l.t("Loop steht seit 35′", "Loop stalled for 35′")
            else                                       -> null
        }
        val meta: String? = when (n) {
            "age4"                           -> l.t("vor 4′", "4′ ago") + "  ·  " + iob
            "age8"                           -> l.t("vor 8′", "8′ ago") + "  ·  " + iob
            "stale"                          -> l.t("vor 17′  ·  zuletzt im Ziel", "17′ ago  ·  last in range")
            "stalelow"                       -> l.t("vor 17′  ·  zuletzt tief", "17′ ago  ·  last low")
            "stalehigh"                      -> l.t("vor 17′  ·  zuletzt hoch", "17′ ago  ·  last high")
            "nodata", "nodatayesterday", "nodataolder", "nodatalow" -> since
            "nodataloopstalled"              -> since + "  ·  " + l.t("Loop steht", "Loop stalled")
            "never"                          -> null
            else                             -> nowMeta
        }?.let { (s.badge?.let { b -> "$b  " } ?: "") + it }
        val line3: String? = when (n) {
            "low", "urgentlow"                                   -> l.t("Basal 0 IE/h · Pause seit 25′", "Basal 0 U/h · paused for 25′")
            "high"                                               -> l.t("Basal 1,60 IE/h", "Basal 1,60 U/h")
            "stale", "stalelow", "stalehigh", "never"            -> iob
            "nodata", "nodatayesterday", "nodataolder", "nodataloopstalled" -> l.t("zuletzt im Ziel 6,4", "last in range 6,4")
            "nodatalow"                                          -> l.t("zuletzt tief 3,4", "last low 3,4")
            "loopoff", "pumpsuspended", "disconnected", "looplate", "loopstalled" -> loop
            "temptarget"                                         -> l.t("Temp-Ziel 5,5 · noch 35′", "Temp target 5,5 · 35′ left")
            else                                                 -> l.t("KH 25 g", "Carbs 25 g")
        }
        val line4: String? = when (n) {
            "nodata", "nodatalow", "nodatayesterday", "nodataolder", "nodataloopstalled" -> iob
            "low", "urgentlow", "stale", "stalelow", "stalehigh", "never" -> null
            else                                                 -> l.t("Im Ziel 24 h  93 %", "In range 24 h  93 %")
        }
        return mapOf("lock_pill" to pill, "lock_bg" to lockBg(n), "lock_meta" to meta, "lock_line3" to line3, "lock_line4" to line4)
    }

    private fun lockBg(n: String) = when (n) {
        "low", "stalelow"                                    -> "3,5"
        "urgentlow"                                          -> "2,8"
        "high", "stalehigh"                                  -> "12,5"
        "nodata", "nodatalow", "nodatayesterday", "nodataolder", "never", "nodataloopstalled" -> "– –"
        else                                                 -> "6,4"
    }

    /**
     * What LockStar's 192 x 99 slot draws, exactly: the digits and the one line of S (the meta line's text up to where it
     * breaks; a left-out item is not drawn). English keeps "NO DATA" as a pill next to "– –" and draws "since …" as the
     * line ("never": the IOB line of M). The German "KEINE DATEN" is too wide for a pill there and goes into the line;
     * "seit …" then gets the line below, as the width estimate cannot promise it room after the pill word (r8-language;
     * before, "seit gestern 23:40" and "seit 26.11. 23:40" were left out and only "KEINE DATEN" was drawn, as in 3.4).
     */
    private fun lockDrawn192(s: S, l: Lang): Map<String, String?> {
        val n = base(s)
        val b = s.badge?.let { "$it  " } ?: ""
        val since = since(n, l)
        val large = lockExpected(s, l)
        val noData = n.startsWith("nodata") || n == "never"
        val iob = l.t("IOB 2,95 IE", "IOB 2,95 U") // KUSI IF05
        val (meta, line3) = when (n) {
            "age4", "age8", "stale", "stalelow", "stalehigh"                      -> large["lock_meta"] to null
            "loopoff", "pumpsuspended", "disconnected", "looplate", "loopstalled" -> large["lock_line3"] to null
            // "zuletzt tief 3,4" / "last low 3,4" is short enough to be drawn after the time, "… im Ziel 6,4" is not
            "nodata", "nodatalow", "nodatayesterday", "nodataolder", "nodataloopstalled" -> when {
                l.de && n == "nodatalow" -> "${b}KEINE DATEN" to "$since  ·  zuletzt tief 3,4"
                l.de                     -> "${b}KEINE DATEN" to since
                n == "nodatalow"         -> "$b$since  ·  last low 3,4" to null
                else                     -> "$b$since" to null
            }
            "never"                                                               -> if (l.de) "KEINE DATEN" to null else null to iob
            else                                                                  -> b + l.t("jetzt", "now") + "  ·  " + iob to null
        }
        val pill = when {
            noData && l.de -> null
            n == "high"    -> null
            else           -> large["lock_pill"]
        }
        return mapOf("lock_pill" to pill, "lock_bg" to lockBg(n), "lock_meta" to meta, "lock_line3" to line3, "lock_line4" to null)
    }

    // ------------------------------------------------------------------------------------------------ tests

    private val phones = listOf("de-CH", "de-DE", "en-US", "fr-CH")

    @Test
    fun `home widget - every state in the phone's language, the app in English`() {
        for (tag in phones) for (s in homeStates) {
            val phone = Phone(tag, badge = s.badge)
            val shown = renderHome(phone, s)
            png(shown, "home", s.name, phone)
            val texts = texts(shown)
            assertTexts(texts, homeExpected(s, Lang(phone)), phone, "home ${s.name}")
            // every text drawn whole: no line left out, none ellipsized
            assertWithMessage("home ${s.name} ${phone.tag}: drawn").that(drawn(shown)).isEqualTo(texts.filterKeys { !it.startsWith("desc:") })
            assertOneLanguage(texts, phone, "home ${s.name}")
        }
    }

    /**
     * KUSI HW11: the home widget's age and old/no-data texts in the colours of the one table ([app.aaps.kusi.confirmcore.KusiAgeBands]):
     * grey under 6 min, amber 6 to 11, red once old (the age of a stale reading) and for "Keine Daten", as the lock widget
     * and the watch faces. Read from the real widget as the host shows it.
     */
    @Test
    fun `home widget - age colours follow the one age table`() {
        val phone = Phone("de-CH")
        fun view(s: S, id: Int): TextView = renderHome(phone, s).view.findViewById(id)
        val ctx = phone.app
        val grey = ctx.getColor(R.color.kusi_widget_glass_txt2)
        val amber = ctx.getColor(R.color.kusi_widget_glass_high)
        val red = ctx.getColor(R.color.kusi_widget_glass_low)
        assertThat(view(S("age3", ageMin = 3), R.id.age).currentTextColor).isEqualTo(grey)
        assertThat(view(S("age5", ageMin = 5), R.id.age).currentTextColor).isEqualTo(grey)
        assertThat(view(S("age6", ageMin = 6), R.id.age).currentTextColor).isEqualTo(amber)
        assertThat(view(S("age11", ageMin = 11), R.id.age).currentTextColor).isEqualTo(amber)
        // old (12..29 min): the age at the start of the status text is red (a span), the last range word keeps its colour
        for (m in listOf(12L, 17L, 29L)) {
            val status = view(S("stale$m", ageMin = m, bolusBlock = Block.STALE), R.id.bg_status).text as android.text.Spanned
            val first = status.getSpans(0, 1, android.text.style.ForegroundColorSpan::class.java).single()
            assertWithMessage("stale $m").that(first.foregroundColor).isEqualTo(red)
        }
        // no data: red, also when the last value was in range (it was amber)
        assertThat(view(S("nodata", bgAt = at1318, bolusBlock = Block.STALE), R.id.bg_status).currentTextColor).isEqualTo(red)
        assertThat(view(S("nodatalow", bgMgdl = 61.0, bgAt = at1318, bolusBlock = Block.STALE), R.id.bg_status).currentTextColor).isEqualTo(red)
    }

    @Test
    fun `lock widget - every state in the phone's language, the app in English, at LockStar's 192 x 99 size`() {
        for (tag in phones) for (s in lockStates) {
            val phone = Phone(tag, badge = s.badge)
            val shown = renderLock(phone, s)
            png(shown, "lock", s.name, phone)
            val texts = texts(shown)
            // what is drawn, not the whole text a one-line view holds (it leaves items out at its breaks)
            val drawn = drawn(shown)
            val expected = lockDrawn192(s, Lang(phone))
            for ((k, v) in expected)
                assertWithMessage("lock ${s.name} ${phone.tag}: '$k' drawn, all drawn: $drawn").that(drawn[k]).isEqualTo(v)
            assertOneLanguage(texts, phone, "lock ${s.name}")
            // TalkBack reads all of it, also what the line leaves out (without the test app's badge)
            val plain = listOfNotNull(texts["lock_pill"], texts["lock_bg"], texts["lock_meta"]?.removePrefix("TEST  "), texts["lock_line3"], texts["lock_line4"]).joinToString(", ")
            assertWithMessage("lock ${s.name} ${phone.tag}: description").that(texts["desc:lock_root"]).isEqualTo(plain)
            if (s.name == "nodatayesterday" && Lang(phone).de)
                assertThat(texts["desc:lock_root"]).isEqualTo("– –, KEINE DATEN, seit gestern 23:40  ·  zuletzt im Ziel 6,4")
        }
    }

    @Test
    fun `lock widget - every state in the phone's language at LockStar's large size (temp target, basal, carbs, time in range)`() {
        for (tag in phones) for (s in lockStates) {
            val phone = Phone(tag, badge = s.badge)
            val shown = renderLock(phone, s, 359, 274)
            png(shown, "lockL", s.name, phone)
            val texts = texts(shown)
            assertTexts(texts, lockExpected(s, Lang(phone)), phone, "lockL ${s.name}")
            // at this size every line is drawn whole
            assertWithMessage("lockL ${s.name} ${phone.tag}: drawn").that(drawn(shown)).isEqualTo(texts.filterKeys { !it.startsWith("desc:") })
            assertOneLanguage(texts, phone, "lockL ${s.name}")
        }
    }

    @Test
    fun `German lock screen with AAPS in English - jetzt, not now`() {
        for (tag in listOf("de-CH", "de-DE")) {
            val phone = Phone(tag, badge = "TEST")
            // the app context itself is English, as on the phone
            assertThat(phone.app.getString(R.string.kusi_lock_widget_now)).isEqualTo("now")
            assertThat(phone.app.getSystemService(LocaleManager::class.java).systemLocales[0].toLanguageTag()).isEqualTo(tag)
            val texts = texts(renderLock(phone, S("german-lock", bgMgdl = 187.0, arrow = TrendArrow.FORTY_FIVE_UP, badge = "TEST")))
            assertThat(texts["lock_bg"]).isEqualTo("10,4")
            assertThat(texts["lock_meta"]).isEqualTo("TEST  jetzt  ·  IOB 2,95 IE")
        }
    }

    @Test
    fun `the phone's 12 or 24 h setting wins over the language`() {
        ShadowSettings.set24HourTimeFormat(false)
        val de = Phone("de-CH")
        assertThat(drawn(renderLock(de, S("nodata", bgAt = at1318)))["lock_line3"]).isEqualTo("seit 1:18 PM")
        assertThat(texts(renderHome(de, S("nodata", bgAt = at1318)))["bg_status"]).isEqualTo("Keine Daten seit 1:18 PM")
        ShadowSettings.set24HourTimeFormat(true)
        val en = Phone("en-US")
        assertThat(drawn(renderLock(en, S("nodata", bgAt = at1318)))["lock_meta"]).isEqualTo("since 13:18")
        assertThat(texts(renderHome(en, S("nodata", bgAt = at1318)))["bg_status"]).isEqualTo("No data since 13:18")
    }

    @Test
    fun `AAPS following the phone (Simple mode) - the same German texts`() {
        val phone = Phone("de-CH", appLanguage = null)
        assertThat(phone.app.getString(R.string.kusi_lock_widget_now)).isEqualTo("jetzt")
        assertThat(texts(renderLock(phone, S("inrange")))["lock_meta"]).isEqualTo("jetzt  ·  IOB 2,95 IE")
        assertThat(texts(renderHome(phone, S("inrange")))["age"]).isEqualTo("jetzt")
    }

    @Test
    fun `AAPS in German on an English phone - the widgets follow the phone like the host labels`() {
        val phone = Phone("en-US", appLanguage = "de")
        assertThat(phone.app.getString(R.string.kusi_lock_widget_now)).isEqualTo("jetzt")
        val home = texts(renderHome(phone, S("inrange")))
        assertThat(home["age"]).isEqualTo("now")
        assertThat(home["label1"]).isEqualTo("COB")
        assertThat(texts(renderLock(phone, S("inrange")))["lock_meta"]).isEqualTo("now  ·  IOB 2,95 U")
    }

    @Test
    fun `two phone languages, the first without a kusi translation - English everywhere, as the host shows it`() {
        val lm: LocaleManager = mock()
        whenever(lm.systemLocales).thenReturn(LocaleList.forLanguageTags("fr-CH,de-CH"))
        val phone = Phone("fr-CH,de-CH", localeService = lm)
        val home = texts(renderHome(phone, S("inrange")))
        assertThat(home["label1"]).isEqualTo("COB")
        assertThat(home["age"]).isEqualTo("now")
        assertThat(home["tir2_label"]).isEqualTo("7 d")
        assertThat(texts(renderLock(phone, S("inrange")))["lock_meta"]).isEqualTo("now  ·  IOB 2,95 U")
    }

    @Test
    fun `the phone language changes while the widgets are placed - the next render switches`() {
        val de = Phone("de-CH")
        assertThat(texts(renderHome(de, S("inrange")))["age"]).isEqualTo("jetzt")
        assertThat(texts(renderLock(de, S("inrange")))["lock_meta"]).isEqualTo("jetzt  ·  IOB 2,95 IE")
        val en = Phone("en-US")
        assertThat(texts(renderHome(en, S("inrange")))["age"]).isEqualTo("now")
        assertThat(texts(renderLock(en, S("inrange")))["lock_meta"]).isEqualTo("now  ·  IOB 2,95 U")
    }

    /**
     * The lock widget skips a render whose state did not change (60 s tick). Without a reading its only words are the pill
     * ("KEINE DATEN") and "IOB": the skip must not keep the old language after the phone's changed.
     */
    @Test
    fun `the lock widget's unchanged-state skip does not keep the old language`() {
        val render = LockWidget::class.java.getDeclaredMethod("render", AppWidgetManager::class.java, IntArray::class.java, Boolean::class.javaPrimitiveType)
            .also { it.isAccessible = true }
        fun tick(phone: Phone): AppWidgetManager {
            val w = LockWidget()
            wire(w, S("never", bgMgdl = null), phone.app)
            val mgr = manager(359, 274)
            render.invoke(w, mgr, intArrayOf(1), false)
            return mgr
        }
        val de = Phone("de-CH")
        val first = tick(de)
        val cap = argumentCaptor<RemoteViews>()
        verify(first, timeout(15_000)).updateAppWidget(eq(1), cap.capture())
        assertThat(texts(show(cap.firstValue, de, 359, 274))["lock_pill"]).isEqualTo("KEINE DATEN")
        // the same state again in the same language: skipped
        val again = tick(de)
        Thread.sleep(1500)
        verify(again, never()).updateAppWidget(any<Int>(), any<RemoteViews>())
        // the phone is English now: rendered again
        val en = Phone("en-US")
        val after = tick(en)
        val cap2 = argumentCaptor<RemoteViews>()
        verify(after, timeout(15_000)).updateAppWidget(eq(1), cap2.capture())
        assertThat(texts(show(cap2.firstValue, en, 359, 274))["lock_pill"]).isEqualTo("NO DATA")
    }

    @Test
    fun `LocaleManager without an answer, and Android 12 - no crash, the app language`() {
        val empty: LocaleManager = mock()
        whenever(empty.systemLocales).thenReturn(LocaleList.getEmptyLocaleList())
        val phone = Phone("de-CH", localeService = empty)
        assertThat(texts(renderLock(phone, S("inrange")))["lock_meta"]).isEqualTo("now  ·  IOB 2,95 U")
        assertThat(texts(renderHome(phone, S("inrange")))["age"]).isEqualTo("now")

        val failing: LocaleManager = mock()
        whenever(failing.systemLocales).thenThrow(SecurityException("test"))
        assertThat(texts(renderLock(Phone("de-CH", localeService = failing), S("inrange")))["lock_meta"]).isEqualTo("now  ·  IOB 2,95 U")

        // Android 12 (minSdk 31) has no app language: the application context is in the phone's language, used as it is
        val sdk = Build.VERSION.SDK_INT
        try {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", Build.VERSION_CODES.S)
            val phone12 = Phone("de-CH", appLanguage = null)
            assertThat(KusiWidgetLanguage.context(phone12.app)).isSameInstanceAs(phone12.app)
            assertThat(texts(renderLock(phone12, S("inrange")))["lock_meta"]).isEqualTo("jetzt  ·  IOB 2,95 IE")
            assertThat(texts(renderHome(phone12, S("inrange")))["age"]).isEqualTo("jetzt")
        } finally {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", sdk)
        }
    }

    /**
     * Every translatable kusi widget string has German that de-CH and de-DE reach (values-de-rDE, no values-de: Android
     * 7+ falls back from de-CH to de and then to its other regions; checked here with the real resource tables). A string
     * that is the same in both languages must be one of the untranslatable ones (units, "IOB", the preview numbers).
     */
    @Test
    fun `every kusi widget string has German reachable from de-CH and de-DE`() {
        val sameInBoth = setOf(
            "kusi_widget_tir_24h", "kusi_widget_iob", "kusi_widget_tdd", "kusi_widget_unit_carbs", "kusi_widget_unit_insulin",
            "kusi_widget_hba1c", "kusi_widget_value_unknown", "kusi_widget_percent", "kusi_widget_isf", "kusi_widget_unit_rate",
            "kusi_widget_badge", "kusi_widget_name", "kusi_widget_bolus_label", "kusi_widget_basal_description", "kusi_widget_calc_low",
            "kusi_lock_widget_iob", "kusi_lock_widget_insulin", "kusi_lock_widget_basal", "kusi_lock_widget_basal_rate",
            "kusi_lock_widget_carbs_value", "kusi_lock_widget_percent", "kusi_lock_widget_preview_bg"
        )
        val app = RuntimeEnvironment.getApplication()
        fun ctx(tag: String) = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(tag)) })
        val en = ctx("en-US")
        val fields = R.string::class.java.fields.filter { it.name.startsWith("kusi_") }
        assertThat(fields.size).isGreaterThan(80)
        for (tag in listOf("de-CH", "de-DE", "de-AT", "de")) {
            val de = ctx(tag)
            for (f in fields) {
                val id = f.getInt(null)
                val e = en.resources.getString(id)
                val d = de.resources.getString(id)
                // the home preview's sample numbers (translatable="false", decimal comma in every language)
                if (f.name in sameInBoth || f.name.startsWith("kusi_widget_preview_")) continue
                assertWithMessage("$tag: ${f.name} (\"$e\") has German").that(d).isNotEqualTo(e)
            }
        }
        // the core strings the widgets use (KusiWidget: the unit in the mean glucose description)
        for (tag in listOf("de-CH", "de-DE")) {
            assertThat(ctx(tag).getString(CoreR.string.mmol)).isEqualTo("mmol/l")
            assertThat(ctx(tag).getString(CoreR.string.mgdl)).isEqualTo("mg/dl")
        }
        assertThat(en.getString(CoreR.string.mgdl)).isEqualTo("mg/dL")
    }

    // ------------------------------------------------------------------------------------------------ picker previews

    /**
     * Nothing of [shown] cut: every visible text fits its view (one line, full width and height), and every text and
     * icon lies inside all its parents (they clip their children, to their padding). The full-size glass and scrim
     * images straight under the root are background and may run past it.
     */
    private fun assertNothingCut(shown: Shown, case: String) {
        val root = shown.view
        fun rectInRoot(v: View): Rect {
            var x = 0
            var y = 0
            var p: View? = v
            while (p != null && p !== root) {
                x += p.left; y += p.top; p = p.parent as? View
            }
            return Rect(x, y, x + v.width, y + v.height)
        }
        var checked = 0
        fun walk(v: View) {
            if (!shown(v)) return
            if (v is ViewGroup) { for (i in 0 until v.childCount) walk(v.getChildAt(i)); return }
            if (v.parent === root || (v !is TextView && v !is ImageView)) return
            val name = if (v.id == View.NO_ID) v.javaClass.simpleName else v.resources.getResourceEntryName(v.id)
            if (v is TextView) {
                val need = ceil(Layout.getDesiredWidth(v.text, v.paint)).toInt()
                assertWithMessage("$case: '$name' \"${v.text}\" one line").that(v.layout.lineCount).isEqualTo(1)
                assertWithMessage("$case: '$name' \"${v.text}\" width").that(v.width - v.compoundPaddingLeft - v.compoundPaddingRight).isAtLeast(need)
                assertWithMessage("$case: '$name' \"${v.text}\" height").that(v.height - v.compoundPaddingTop - v.compoundPaddingBottom).isAtLeast(v.layout.height)
            } else assertWithMessage("$case: '$name' has a size").that(v.width > 0 && v.height > 0).isTrue()
            val r = rectInRoot(v)
            var p = v.parent as? ViewGroup
            while (p != null) {
                val pr = rectInRoot(p)
                if (p.clipToPadding) pr.set(pr.left + p.paddingLeft, pr.top + p.paddingTop, pr.right - p.paddingRight, pr.bottom - p.paddingBottom)
                assertWithMessage("$case: '$name' $r inside its parent ${pr}").that(pr.contains(r)).isTrue()
                if (p === root) break
                p = p.parent as? ViewGroup
            }
            checked++
        }
        walk(root)
        assertThat(checked).isAtLeast(5)
    }

    /**
     * The picker shows the previews and the widget names in the phone's language: the host inflates them in its own
     * language, as it does the layout labels. One UI's picker laid the home preview out unscaled in about 270 x 175 dp
     * (seen on a One UI phone, before: empty meters and a quick-bolus pill cut at the right). The lock preview is the unchanged
     * one (its layout belongs to the lock widget clipping audit), checked in the box LockStar's picker gave it on that
     * phone, about 270 x 139 dp, and at LockStar's default 359 x 274 dp. Not checked here: the
     * rounded corner of the picker box, which on that phone cut the lower ring of the last "%" (Robolectric has no host).
     */
    @Test
    fun `picker previews and widget names - in the phone's language, nothing cut`() {
        for (tag in listOf("de-CH", "de-DE", "en-US", "fr-CH")) {
            val phone = Phone(tag)
            val l = Lang(phone)
            assertThat(phone.host.getString(R.string.kusi_widget_name)).isEqualTo("AAPS kusi")
            assertThat(phone.host.getString(R.string.kusi_lock_widget_name)).isEqualTo(l.t("AAPS Sperrbildschirm", "AAPS lock screen"))
            assertThat(phone.host.getString(R.string.kusi_lock_widget_description)).startsWith(l.t("Glukose, Trend und IOB", "Glucose, trend and IOB"))
            assertThat(phone.host.getString(R.string.kusi_widget_description)).startsWith(l.t("AAPS kusi Glas-Widget: Glukose", "AAPS kusi glass widget: glucose"))
            for ((w, h) in listOf(270 to 175, 406 to 207)) {
                val home = show(RemoteViews(phone.host.packageName, R.layout.kusi_widget_preview), phone, w, h)
                val texts = texts(home)
                assertTexts(texts, mapOf(
                    "target" to "5,0", "bg" to "6,4", "age" to l.t("jetzt", "now"),
                    "tir1_label" to "24 h", "tir1" to "94 %", "tir2_label" to l.t("7 T", "7 d"), "tir2" to "92 %",
                    "tir3_label" to l.t("30 T", "30 d"), "tir3" to "91 %",
                    "mean_label" to l.t("Ø Glukose", "Ø Glucose"), "mean_value" to "7,1", "a1c_label" to "HbA1c", "a1c_value" to "6,1 %",
                    "iob_label" to "IOB", "iob" to l.t("1,20 IE", "1,20 U"), "cob_label" to l.t("KH", "COB"), "cob" to "25 g", "tdd_label" to "TDD", "tdd" to l.t("34,2 IE", "34,2 U"),
                    "desc:carbs" to l.t("Bolus-Rechner", "Bolus calculator")
                ), phone, "home preview ${w}x$h")
                assertThat(texts.size).isEqualTo(20)
                assertOneLanguage(texts, phone, "home preview ${w}x$h")
                assertNothingCut(home, "home preview ${w}x$h $tag")
                png(home, "homepreview", "${w}x$h", phone)
            }
            for ((w, h) in listOf(270 to 139, 359 to 274)) {
                val lock = show(RemoteViews(phone.host.packageName, R.layout.kusi_widget_lock_preview), phone, w, h)
                val texts = texts(lock)
                assertThat(texts).isEqualTo(mapOf(
                    "lock_bg" to "6,4", "lock_meta" to l.t("jetzt · IOB 1,20 IE", "now · IOB 1,20 U"), "lock_line4" to l.t("Im Ziel 24 h 94 %", "In range 24 h 94 %")
                ))
                assertOneLanguage(texts, phone, "lock preview ${w}x$h")
                assertNothingCut(lock, "lock preview ${w}x$h $tag")
                png(lock, "lockpreview", "${w}x$h", phone)
            }
        }
    }
}
