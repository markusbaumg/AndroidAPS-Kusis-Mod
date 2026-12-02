package app.aaps.kusi.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.lifecycle.lifecycleScope
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.RM
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.di.injectMetroMembers
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.protection.ProtectionResult
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.interfaces.ui.UiInteraction
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.core.ui.compose.navigation.NavigationRequest
import app.aaps.kusi.widget.WidgetLogic.Block
import app.aaps.kusi.widget.WidgetLogic.WizardBlock
import app.aaps.kusi.widgets.R
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.launch

/**
 * KUSI: phone widgets. The widget's calculator pill opens the normal AAPS bolus wizard in the main activity, through
 * the same navigation call as the wizard button of the overview (NavigationRequest.Element(BOLUS_WIZARD): BOLUS
 * authorization, then the wizard screen). No amount, no math here.
 *
 * The main activity is exported, so it only opens the wizard after this process armed a request: the tap goes through
 * the non-exported [WidgetWizardActivity], which arms [WidgetWizard] and brings the main activity to the front.
 *
 * The widget disables the calculator pill whenever its quick bolus is locked (old / no data, paused, pump, bolus
 * running, starting, ...), except for a low (KUSI HW07, owner 30 Nov 2026: the pill opens the wizard and warns): the
 * tap is refused on fresh data and again before the wizard opens, so a widget that rendered before the lock (or an
 * armed request) never opens the wizard while it is locked.
 */
@SingleIn(AppScope::class)
@Inject
class WidgetWizard(
    private val context: Context,
    private val aapsLogger: AAPSLogger,
    private val config: Config,
    private val profileFunction: ProfileFunction,
    private val activePlugin: ActivePlugin,
    private val loop: Loop,
    private val commandQueue: CommandQueue,
    private val lastBgData: LastBgData,
    private val dateUtil: DateUtil,
    /** KUSI HW07: the arrow the widget shows (the overview's), for the urgency of the low warning */
    private val trendCalculator: TrendCalculator,
    private val iobCobCalculator: IobCobCalculator
) {

    companion object {

        const val ACTION_OPEN_WIZARD = "app.aaps.kusi.widget.OPEN_WIZARD"

        /** What the calculator pill opens: the stock bolus wizard, as the overview's wizard button */
        val WIZARD_REQUEST: NavigationRequest = NavigationRequest.Element(ElementType.BOLUS_WIZARD)

        /**
         * One attempt to open the wizard through the main activity's navigation. false while the activity has no
         * navigation controller yet (cold start); [openIfRequested] then tries again.
         */
        fun <N : Any> openWizard(navController: () -> N?, navigate: (NavigationRequest, N) -> Unit): Boolean {
            val nc = navController() ?: return false
            navigate(WIZARD_REQUEST, nc)
            return true
        }

        /** How long a cold-started main activity may take to build its navigation */
        const val OPEN_RETRY_MS = 3_000L
        const val OPEN_RETRY_STEP_MS = 100L

        @StringRes fun blockText(block: WizardBlock): Int = when (block) {
            WizardBlock.NOT_SUPPORTED   -> R.string.kusi_widget_bolus_block_not_supported
            WizardBlock.NOT_INITIALIZED -> R.string.kusi_widget_bolus_block_not_initialized
            WizardBlock.NO_PROFILE      -> R.string.kusi_widget_wizard_block_no_profile
            WizardBlock.PUMP_NOT_READY  -> R.string.kusi_widget_bolus_block_pump_not_ready
            WizardBlock.PUMP_SUSPENDED  -> R.string.kusi_widget_wizard_block_pump_suspended
        }
    }

    /** elapsedRealtime of the last widget tap, until a main activity intent consumes it */
    private var armedAt: Long? = null

    /** elapsedRealtime of the tap behind the pending main activity request, null = nothing to open */
    private var requestedAt: Long? = null

    /** Same conditions as the overview's calculator button in 3.4 */
    suspend fun block(): WizardBlock? {
        val pump = activePlugin.activePump
        return WidgetLogic.wizardBlock(
            aps = config.APS,
            appInitialized = config.appInitialized,
            profileAvailable = profileFunction.getProfile() != null,
            pumpInitialized = pump.isInitialized(),
            pumpSuspendedOrDisconnected = loop.runningMode() == RM.Mode.DISCONNECTED_PUMP || pump.isSuspended()
        )
    }

    /** The quick-bolus lock's input as the widget renders it (no constraints, no bolus history) */
    private suspend fun bolusInput(bgMgdl: Double?, bgTimestamp: Long?, now: Long): WidgetLogic.BolusInput =
        WidgetLogic.BolusInput(
            aps = config.APS,
            appInitialized = config.appInitialized,
            pumpInitialized = activePlugin.activePump.isInitialized(),
            // RM.Mode.isSuspended() of 3.4 is pausesLoopExecution() in 4.x (the same five modes)
            suspended = loop.runningMode().pausesLoopExecution(),
            bolusInQueue = commandQueue.bolusInQueue(),
            bgMgdl = bgMgdl,
            bgTimestamp = bgTimestamp,
            now = now
        )

    /**
     * The quick-bolus lock as the widget renders it (no constraints, no bolus history). WidgetBolusActivity checks the
     * full lock again before and at the confirmation.
     */
    suspend fun quickBolusBlock(bgMgdl: Double?, bgTimestamp: Long?, now: Long): Block? = WidgetLogic.bolusBlock(bolusInput(bgMgdl, bgTimestamp, now))

    /** [quickBolusBlock] on the current BG */
    suspend fun quickBolusBlock(): Block? = lastBgData.lastBg().let { quickBolusBlock(it?.recalculated, it?.timestamp, dateUtil.now()) }

    /**
     * KUSI HW07 (owner, 30 Nov 2026): the calculator pill's lock, every quick-bolus lock except LOW
     * ([WidgetLowWarning.calculatorBlock]). A fresh low opens the wizard with a warning; a stale low stays STALE.
     */
    suspend fun calculatorBlock(bgMgdl: Double?, bgTimestamp: Long?, now: Long): Block? =
        WidgetLowWarning.calculatorBlock(bolusInput(bgMgdl, bgTimestamp, now))

    /** [calculatorBlock] on the current BG */
    suspend fun calculatorBlock(): Block? = lastBgData.lastBg().let { calculatorBlock(it?.recalculated, it?.timestamp, dateUtil.now()) }

    /**
     * KUSI HW07: the warning toast when the wizard opens in a fresh low ("Glucose is low: 3,6. The calculator counts
     * it."), null otherwise. Urgent by the arrow the widget shows (the overview's arrow, else the reading's own:
     * [WidgetLogic.trendArrow], as KusiWidget.updateBg), so the toast and the red pill name the same low. Text only: the
     * wizard opens either way.
     */
    suspend fun lowWarning(context: Context): String? {
        val bg = lastBgData.lastBg() ?: return null
        val arrow = WidgetLogic.trendArrow(trendCalculator.getTrendArrow(iobCobCalculator.ads), bg.trendArrow)
        val kind = WidgetLowWarning.kind(bg.recalculated, bg.timestamp, dateUtil.now(), arrow) ?: return null
        // KUSI HW10: the widget's words, in the phone's language as the widget's pill
        return WidgetLowWarning.toast(KusiWidgetLanguage.context(context), kind, WidgetLogic.glucose(bg.recalculated, profileFunction.getUnits() == GlucoseUnit.MMOL))
    }

    /**
     * Why the wizard may not open from the widget now (the calculator's lock first: every quick-bolus lock except LOW,
     * KUSI HW07), null = it may
     */
    suspend fun refusal(): String? {
        val texts = KusiWidgetLanguage.context(context) // KUSI HW10: the widget's words, in the phone's language as the widget's pill
        calculatorBlock()?.let { return texts.getString(R.string.kusi_widget_wizard_not_opened, texts.getString(WidgetBolusActivity.blockText(it))) }
        block()?.let { return texts.getString(R.string.kusi_widget_wizard_not_opened, texts.getString(blockText(it))) }
        return null
    }

    @Synchronized fun arm() {
        armedAt = SystemClock.elapsedRealtime()
    }

    /**
     * Every intent of the main activity (first one and onNewIntent). The first OPEN_WIZARD intent consumes the armed
     * tap, so a tap can never be reused by a later (external) intent; any other intent drops a pending request.
     */
    @Synchronized fun onIntent(intent: Intent?) {
        if (intent?.action == ACTION_OPEN_WIZARD) {
            requestedAt = armedAt?.takeIf { WidgetLogic.wizardRequestValid(it, SystemClock.elapsedRealtime()) }
            armedAt = null
        } else requestedAt = null
    }

    /**
     * Hook 1 of the main activity (onCreate): sees its first intent (not a restored one) and every later one.
     * Never throws into the activity.
     */
    fun attach(activity: ComponentActivity, savedInstanceState: Bundle?) {
        try {
            if (savedInstanceState == null) onIntent(activity.intent)
            activity.addOnNewIntentListener { onIntent(it) }
        } catch (e: Throwable) {
            aapsLogger.error(LTag.WIDGET, "Widget carbs: attach failed", e)
        }
    }

    /**
     * Hook 2 of the main activity: its own line after the APPLICATION protection of refreshOnResume answered, so the
     * core if / else stays as it is. Granted: opens the bolus wizard once per armed tap through the activity's own
     * navigation ([navigate] = its handleNavigationRequest, [navController] = its controller, null until the
     * composition built it), with the same NavigationRequest.Element(BOLUS_WIZARD) as the overview's wizard button,
     * which asks for the BOLUS authorization. Not granted: drops the request, so a later resume does not open the
     * wizard. Never throws into the activity.
     */
    fun <N : Any> afterAppProtection(activity: ComponentActivity, result: ProtectionResult, navController: () -> N?, navigate: (NavigationRequest, N) -> Unit) {
        try {
            if (result != ProtectionResult.GRANTED) return drop()
            openIfRequested(activity) { openWizard(navController, navigate) }
        } catch (e: Throwable) {
            aapsLogger.error(LTag.WIDGET, "Widget carbs: open hook failed", e)
        }
    }

    /** Drops a pending main activity request (its protection was not granted) */
    @Synchronized fun drop() {
        requestedAt = null
    }

    /**
     * After the main activity's APPLICATION protection was granted ([afterAppProtection]). Runs [open] once per armed
     * tap, unless the lock refuses it. [open] is the activity's own navigation to the bolus wizard, which asks for the
     * BOLUS authorization like the overview's wizard button. It returns false while the activity's navigation is not
     * built yet (cold start: the composition sets it on the first frame); then it is tried again for [OPEN_RETRY_MS].
     */
    fun openIfRequested(activity: ComponentActivity, open: () -> Boolean) {
        val valid = synchronized(this) {
            val v = WidgetLogic.wizardRequestValid(requestedAt, SystemClock.elapsedRealtime())
            requestedAt = null
            v
        }
        if (!valid) return
        activity.lifecycleScope.launch {
            try {
                val refusal = refusal()
                if (activity.isFinishing) return@launch
                if (refusal != null) {
                    Toast.makeText(activity, refusal, Toast.LENGTH_LONG).show()
                    KusiWidgets.update(activity, "WidgetWizard")
                    return@launch
                }
                // KUSI HW07: in a fresh low the wizard opens with a warning (the wizard shows the BG and its correction)
                lowWarning(activity)?.let { Toast.makeText(activity, it, Toast.LENGTH_LONG).show() }
                aapsLogger.debug(LTag.WIDGET, "Widget carbs: opening bolus wizard")
                val opened = WidgetLogic.retryUntil(OPEN_RETRY_MS, OPEN_RETRY_STEP_MS, { activity.isFinishing }) { open() }
                if (!opened) aapsLogger.warn(LTag.WIDGET, "Widget carbs: navigation not ready, wizard not opened")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                aapsLogger.error(LTag.WIDGET, "Widget carbs: open failed", e)
            }
        }
    }
}

/**
 * Entry point of the widget's calculator pill. Not exported, no intent filter: only the widget's PendingIntent starts it.
 * Arms [WidgetWizard] and brings the main activity to the front, which then opens the bolus wizard.
 */
class WidgetWizardActivity : ComponentActivity() {

    @Inject lateinit var aapsLogger: AAPSLogger
    @Inject lateinit var config: Config
    @Inject lateinit var uiInteraction: UiInteraction
    @Inject lateinit var widgetWizard: WidgetWizard

    companion object {

        const val ACTION_WIDGET_WIZARD = "app.aaps.kusi.widget.WIZARD"
        const val EXTRA_WIDGET_ID = "widget_id"

        private fun dataUri(widgetId: Int): Uri = Uri.parse("aaps-kusi-widget://wizard/$widgetId")

        fun pendingIntent(context: Context, widgetId: Int): PendingIntent {
            val intent = Intent(context, WidgetWizardActivity::class.java)
                .setAction(ACTION_WIDGET_WIZARD)
                .setData(dataUri(widgetId))
                .putExtra(EXTRA_WIDGET_ID, widgetId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            return PendingIntent.getActivity(context, 0x5C00 + widgetId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            applicationContext.injectMetroMembers(this)
        } catch (e: Throwable) {
            // AAPS could not start (settings unreadable): nothing to open
            return finish()
        }
        if (savedInstanceState != null) return finish()
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val ids = AppWidgetManager.getInstance(this)?.getAppWidgetIds(ComponentName(this, KusiWidget::class.java)) ?: IntArray(0)
        if (intent.action != ACTION_WIDGET_WIZARD || widgetId !in ids || intent.data != dataUri(widgetId)) {
            aapsLogger.warn(LTag.WIDGET, "Widget carbs: invalid request")
            return finish()
        }
        if (!config.APS) return finish()
        lifecycleScope.launch {
            try {
                // The pill may have rendered before a lock: refuse on fresh data, never arm a locked request
                val refusal = widgetWizard.refusal()
                if (refusal != null) {
                    aapsLogger.debug(LTag.WIDGET, "Widget carbs: locked")
                    Toast.makeText(applicationContext, refusal, Toast.LENGTH_LONG).show()
                    KusiWidgets.update(applicationContext, "WidgetWizard")
                } else {
                    widgetWizard.arm()
                    startActivity(
                        Intent(this@WidgetWizardActivity, uiInteraction.mainActivity.java)
                            .setAction(WidgetWizard.ACTION_OPEN_WIZARD)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    )
                }
            } catch (e: Throwable) {
                aapsLogger.error(LTag.WIDGET, "Widget carbs: failed", e)
            } finally {
                finish()
            }
        }
    }
}
