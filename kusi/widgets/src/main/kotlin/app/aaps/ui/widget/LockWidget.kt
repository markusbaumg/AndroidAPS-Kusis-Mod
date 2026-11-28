package app.aaps.ui.widget

import android.app.PendingIntent
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import app.aaps.core.data.model.BS
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.RM
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.di.injectMetroMembers
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.db.ProcessedTbrEbData
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.Profile
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.ui.UiInteraction
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.core.objects.extensions.convertedToAbsolute
import app.aaps.core.objects.extensions.round
import app.aaps.kusi.widget.KusiWidgetLanguage
import app.aaps.kusi.widget.KusiWidgets
import app.aaps.kusi.widget.LockWidgetLogic
import app.aaps.kusi.widget.LockWidgetLogic.PaletteKind
import app.aaps.kusi.widget.LockWidgetRenderer
import app.aaps.kusi.widget.SerialRenderer
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.kusi.widget.WidgetLogic.BasalState
import app.aaps.kusi.widget.WidgetStatsCache
import app.aaps.kusi.widgets.R
import dev.zacsweers.metro.Inject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.concurrent.ConcurrentHashMap

/**
 * KUSI: lock-widget (phone widgets port). The class keeps its 3.4 name and package, app.aaps.ui.widget.LockWidget, on
 * purpose: the launcher / LockStar stores a placed widget by this component name, so a placed lock widget survives the
 * update to 4.x. It lives in the kusi widgets module, not in :ui.
 *
 * Lock-screen widget "AAPS Sperrbildschirm" for Samsung Good Lock > LockStar (also works on a home screen).
 * Type only, no card: BG + trend arrow, age · IOB, one conditional line (loop / temp target / unusual basal / carbs) and,
 * in size L, time in range 24 h. Display only: no bolus, no wizard, a tap opens AAPS. Reads the same read-only sources
 * as the kusi home widget; never reads ISF (nothing that runs AutoISF). Updated through KusiWidgetUpdater (new BG, loop, 60 s tick).
 * Every render runs off the main thread, whole and in start order ([SerialRenderer], 3.4: one handler thread), inside
 * try/catch, so a render error can never take down the AAPS process.
 */
class LockWidget : AppWidgetProvider() {

    @Inject lateinit var profileFunction: ProfileFunction
    @Inject lateinit var lastBgData: LastBgData
    @Inject lateinit var trendCalculator: TrendCalculator
    @Inject lateinit var uiInteraction: UiInteraction
    @Inject lateinit var dateUtil: DateUtil
    @Inject lateinit var aapsLogger: AAPSLogger
    @Inject lateinit var activePlugin: ActivePlugin
    @Inject lateinit var iobCobCalculator: IobCobCalculator
    @Inject lateinit var loop: Loop
    @Inject lateinit var config: Config
    @Inject lateinit var persistenceLayer: PersistenceLayer
    @Inject lateinit var statsCache: WidgetStatsCache
    @Inject lateinit var processedTbrEbData: ProcessedTbrEbData

    companion object {

        private const val TAG = "LockWidget"
        private const val EXTRA_FROM = "from"

        /** Off the main thread, one whole render after the other in start order, as 3.4's handler thread did, see [SerialRenderer] */
        private val renders = SerialRenderer()

        /** Last rendered state per widget id: an unchanged state is not sent to the host again */
        private val lastKeys = ConcurrentHashMap<Int, String>()

        /**
         * Fan-out from KusiWidgetUpdater. Returns at once when no lock widget is placed (the 60 s tick stays free).
         * Explicit broadcast to this provider only, so the home widget never receives lock widget ids.
         */
        fun updateWidget(context: Context, from: String) {
            try {
                val ids = AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, LockWidget::class.java))
                if (ids == null || ids.isEmpty()) return
                context.sendBroadcast(Intent(context, LockWidget::class.java).also {
                    it.action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    it.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    it.putExtra(EXTRA_FROM, from)
                })
            } catch (e: Throwable) {
                Log.e(TAG, "updateWidget failed", e)
            }
        }
    }

    private lateinit var appContext: Context

    /** [appContext] in the phone's language, for the texts: the same language as the home widget, see [KusiWidgetLanguage] */
    private val textContext: Context by lazy { KusiWidgetLanguage.context(appContext) }

    override fun onReceive(context: Context, intent: Intent?) {
        try {
            context.injectMetroMembers(this)
            appContext = context.applicationContext
            if (intent?.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
                // Only our own ids: an update broadcast meant for the home widget must never render lock views into it
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = KusiWidgets.ownIds(ownIds(manager), intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS))
                if (ids.isEmpty()) return
                // a system update (boot, host restart, app update) always redraws; our own refreshes skip unchanged states
                render(manager, ids, force = intent.getStringExtra(EXTRA_FROM) == null)
                return
            }
            super.onReceive(context, intent)
        } catch (e: Throwable) {
            // Throwable, not Exception: an OEM API mismatch (NoSuchMethodError ...) must not take down the loop process
            Log.e(TAG, "onReceive failed", e)
        }
    }

    /** The placed lock widgets: only these ever get lock views, see [KusiWidgets.ownIds] */
    private fun ownIds(manager: AppWidgetManager): IntArray? = manager.getAppWidgetIds(ComponentName(appContext, LockWidget::class.java))

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // not reached for updates (onReceive handles them), guarded like them anyway
        render(appWidgetManager, KusiWidgets.ownIds(ownIds(appWidgetManager), appWidgetIds), force = true)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) {
        render(appWidgetManager, KusiWidgets.ownIds(ownIds(appWidgetManager), intArrayOf(appWidgetId)), force = true)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        // Not filtered: a deleted widget is no longer listed as own. This only drops the cached render key.
        appWidgetIds.forEach { lastKeys.remove(it) }
    }

    private fun render(manager: AppWidgetManager, ids: IntArray, force: Boolean) {
        if (ids.isEmpty()) return
        val ctx = appContext
        renders.launch {
            try {
                if (!config.appInitialized) return@launch
                statsCache.refreshIfNeeded()
                val input = collect()
                val colors = wallpaper(ctx)
                val palette = LockWidgetLogic.palette(colors.first)
                val scrim = colors.second
                val texts = LockWidgetRenderer.texts(textContext)
                val fontScale = ctx.resources.configuration.fontScale
                val click = PendingIntent.getActivity(
                    ctx, 1, Intent(ctx, uiInteraction.mainActivity.java).also { it.action = "OpenAppLock" },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                for (id in ids) {
                    try {
                        val sizes = sizes(manager, id)
                        // per size the largest tier whose texts fit (estimated), so no digit is ever cut; a long pill
                        // word in the one line of S keeps the time below it ("KEINE DATEN" / "seit gestern 23:40")
                        val fitted = sizes.map {
                            LockWidgetLogic.itemsBelowPillWord(LockWidgetLogic.fit(input, it.width, it.height, fontScale, palette, texts), it.width, it.height, fontScale, texts)
                        }
                        // the texts too: the pill words are not in the model, so a new phone language could look unchanged
                        val key = "${palette.kind}|$scrim|$fontScale|$texts|$fitted"
                        if (!force && lastKeys[id] == key) continue
                        val views =
                            if (sizes.size == 1) LockWidgetRenderer.build(ctx, fitted[0].second, fitted[0].first, palette, texts, scrim, fontScale, click)
                            else RemoteViews(sizes.indices.associate { i ->
                                sizes[i] to LockWidgetRenderer.build(ctx, fitted[i].second, fitted[i].first, palette, texts, scrim, fontScale, click)
                            })
                        manager.updateAppWidget(id, views)
                        lastKeys[id] = key
                    } catch (e: Throwable) {
                        aapsLogger.error(LTag.WIDGET, "LockWidget render $id failed", e)
                    }
                }
            } catch (e: Throwable) {
                aapsLogger.error(LTag.WIDGET, "LockWidget render failed", e)
            }
        }
    }

    /** Sizes the host may show (portrait / landscape); without a list the portrait size (min width x max height) */
    private fun sizes(manager: AppWidgetManager, id: Int): List<SizeF> {
        val options = manager.getAppWidgetOptions(id)
        @Suppress("DEPRECATION")
        val list = options?.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.filter { it.width > 0 && it.height > 0 }?.distinct()?.take(16)
        if (!list.isNullOrEmpty()) return list
        val w = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
        val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
        // LockStar's default slot when the host tells nothing
        return listOf(SizeF(if (w > 0) w.toFloat() else 359f, if (h > 0) h.toFloat() else 274f))
    }

    /** Palette from the lock wallpaper (fallback: home wallpaper, then light) and the scrim strength. No permission needed. */
    private fun wallpaper(ctx: Context): Pair<PaletteKind, Int> =
        try {
            val wm = WallpaperManager.getInstance(ctx)
            val lock = wm.getWallpaperColors(WallpaperManager.FLAG_LOCK)
            val system = if (lock == null) wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) else null
            val kind = LockWidgetLogic.paletteKind(lock?.colorHints, system?.colorHints)
            kind to LockWidgetLogic.scrimAlpha((lock ?: system)?.primaryColor?.toArgb())
        } catch (e: Throwable) {
            PaletteKind.LIGHT to LockWidgetLogic.SCRIM_ALPHA_MID
        }

    /** Read-only state, the same sources as the kusi home widget (BG, trend, IOB, COB, basal, temp target, last loop run, TIR 24 h) */
    private suspend fun collect(): LockWidgetLogic.Input {
        val now = dateUtil.now()
        val bg = lastBgData.lastBg()
        val arrow = WidgetLogic.trendArrow(trendCalculator.getTrendArrow(iobCobCalculator.ads), bg?.trendArrow)
        val iob = iobCobCalculator.calculateIobFromBolus().round().iob + iobCobCalculator.calculateIobFromTempBasalsIncludingConvertedExtended().round().basaliob
        val cob = iobCobCalculator.getCobInfo("LockWidget COB").displayCob
        val profile = profileFunction.getProfile()
        val aps = config.APS
        // The record itself, read once for the mode and the suspend end. In 4.x Loop.runningMode() and
        // minutesToEndOfSuspend() are pure reads too (LoopPlugin.runningModeRecord, guarded by LoopPluginTest "reading
        // the running mode never writes"; the home widget calls them). In 3.4 they ran runningModePreCheck(), which
        // could insert running-mode records; that was why 3.4 read the record directly here.
        val rm = if (aps) persistenceLayer.getRunningModeActiveAt(now) else null
        val pumpSuspended = aps && activePlugin.activePump.isSuspended()
        val basal = if (rm != null && profile != null) basalState(profile, rm, pumpSuspended, now) else BasalState.None
        val tt = persistenceLayer.getTemporaryTargetActiveAt(now)
        val loopOff = LockWidgetLogic.loopOff(aps, rm?.mode, pumpSuspended)
        return LockWidgetLogic.Input(
            now = now,
            bgMgdl = bg?.recalculated,
            bgTimestamp = bg?.timestamp,
            arrow = arrow,
            mmol = profileFunction.getUnits() == GlucoseUnit.MMOL,
            iob = iob,
            cob = cob,
            aps = aps,
            loopOff = loopOff,
            lastLoopRun = if (aps) loop.lastRun?.lastAPSRun else null,
            ttMgdl = tt?.let { (it.lowTarget + it.highTarget) / 2.0 },
            ttMinutesLeft = tt?.let { WidgetLogic.ttMinutesLeft(it.timestamp, it.duration, now) },
            basal = basal,
            tir24h = statsCache.stats.tir24h,
            since = bg?.timestamp?.let { sinceText(it, now) }
        )
    }

    /**
     * "17:16", "gestern 23:40", older: "23.10. 23:40" (system 12 / 24 h setting; date and time apart, no comma). The
     * clock comes from [textContext] too: without an explicit 12 / 24 h setting Android takes it from the context's
     * language, and the English app context gave "5:16 PM" on a German phone.
     */
    private fun sinceText(timestamp: Long, now: Long): String {
        val locale = textContext.resources.configuration.locales[0]
        val time = if (DateFormat.is24HourFormat(textContext)) "HHmm" else "hmma"
        return when (LockWidgetLogic.sinceDays(timestamp, now)) {
            0L   -> SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, time), locale).format(Date(timestamp))
            1L   -> textContext.getString(
                R.string.kusi_lock_widget_yesterday,
                SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, time), locale).format(Date(timestamp))
            )

            else -> SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "dM"), locale).format(Date(timestamp)) + " " +
                SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, time), locale).format(Date(timestamp))
        }
    }

    /** Same read-only basal state as KusiWidget.basalState (pump / loop / DB), display only */
    private suspend fun basalState(profile: Profile, rm: RM, pumpSuspended: Boolean, now: Long): BasalState {
        val tb = processedTbrEbData.getTempBasalIncludingConvertedExtended(now)
        val rate = tb?.convertedToAbsolute(now, profile)
        val zeroSince = if (tb != null && rate != null && rate < WidgetLogic.ZERO_RATE)
            WidgetLogic.zeroStreakStart(now) { t ->
                processedTbrEbData.getTempBasalIncludingConvertedExtended(t)?.takeIf { it.convertedToAbsolute(t, profile) < WidgetLogic.ZERO_RATE }?.timestamp
            }
        else null
        val smb = persistenceLayer.getNewestBolusOfType(BS.Type.SMB)?.takeIf { it.isValid }
        return WidgetLogic.basalState(
            WidgetLogic.BasalInput(
                now = now,
                mode = rm.mode,
                pumpSuspended = pumpSuspended,
                suspendMinutesLeft = LockWidgetLogic.suspendMinutesLeft(rm.mode, rm.timestamp, rm.duration, now),
                tempBasal = tb != null,
                rate = rate,
                pct = tb?.let { WidgetLogic.tbrPercent(it.isAbsolute, it.rate, profile.getBasal(now)) },
                profileBasal = profile.getBasal(now),
                zeroSince = zeroSince,
                smbAmount = smb?.amount,
                smbAt = smb?.timestamp
            )
        )
    }
}
