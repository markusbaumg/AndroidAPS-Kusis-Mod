package app.aaps.kusi.widget

import android.app.KeyguardManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.ui.ConfirmationLine
import app.aaps.core.data.ui.ConfirmationRole
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.clientcontrol.FailureReason
import app.aaps.core.interfaces.clientcontrol.isNotDeliveryError
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.interfaces.notifications.AlarmSound
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.protection.PasswordCheck
import app.aaps.core.interfaces.protection.PasswordHasher
import app.aaps.core.interfaces.protection.ProtectionCheck
import app.aaps.core.interfaces.protection.ProtectionResult
import app.aaps.core.interfaces.queue.SmbPause
import app.aaps.core.interfaces.resources.TextResolver
import app.aaps.core.interfaces.rx.bus.RxBus
import app.aaps.core.interfaces.ui.UiInteraction
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.clientcontrol.failText
import app.aaps.core.ui.compose.AapsTheme
import app.aaps.core.ui.compose.LocalPreferences
import app.aaps.core.ui.compose.MetroAppCompatActivity
import app.aaps.core.ui.compose.ProtectionHost
import app.aaps.core.ui.compose.dialogs.ElementConfirmationDialog
import app.aaps.core.ui.compose.dialogs.OkDialog
import app.aaps.core.ui.compose.dialogs.PasswordCheckHost
import app.aaps.implementation.protection.BiometricCheck
import app.aaps.kusi.widget.WidgetLogic.Block
import app.aaps.kusi.widgets.R
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * KUSI: phone widgets. Entry point of the widget's quick-bolus pills. Not exported, no intent filter: only the
 * widget's PendingIntent starts it. The intent carries the widget id and the slot (1 | 2), never a dose. The amount
 * comes from that widget's settings. Slots [SLOT_EXPLAIN] (the lock text) and [SLOT_EXPLAIN_CALC] (the disabled
 * calculator pill) only explain the current lock: no protection, no confirmation, never a bolus.
 *
 * Same path as the 4.x insulin dialog: ProtectionCheck (APPLICATION as the main activity asks it, then the BOLUS
 * authorization the navigation asks before the insulin dialog), then [WidgetBolusFlow]: BatchExecutor.prepare, the
 * master's confirmation lines in the stock confirmation dialog, BatchExecutor.commit. The kusi locks (low / stale BG,
 * pump or loop not ready, bolus running, recent bolus) are checked before the confirmation is shown and again on fresh
 * data when OK is pressed; they can only refuse.
 */
class WidgetBolusActivity : MetroAppCompatActivity() {

    /**
     * KUSI HW10: the widget's confirmation and explanations in the phone's language, as the widget that opened them
     * ([KusiWidgetLanguage]); AAPS's own texts in them (rh.gs: a pump's failure reason, the bolus alarm) stay in the
     * AAPS language.
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(KusiWidgetLanguage.context(newBase))
    }

    @Inject lateinit var aapsLogger: AAPSLogger
    @Inject lateinit var config: Config
    @Inject lateinit var preferences: Preferences
    @Inject lateinit var protectionCheck: ProtectionCheck
    @Inject lateinit var passwordCheck: PasswordCheck
    @Inject lateinit var passwordHasher: PasswordHasher
    @Inject lateinit var rxBus: RxBus
    @Inject lateinit var profileFunction: ProfileFunction
    @Inject lateinit var uiInteraction: UiInteraction
    @Inject lateinit var rh: TextResolver
    @Inject lateinit var widgetWizard: WidgetWizard
    @Inject lateinit var flow: WidgetBolusFlow

    // The app-wide scope: the delivery must not be cancelled when this activity finishes right after OK
    @Inject lateinit var appScope: CoroutineScope

    companion object {

        const val ACTION_WIDGET_BOLUS = "app.aaps.kusi.widget.BOLUS"
        const val EXTRA_WIDGET_ID = "widget_id"
        const val EXTRA_SLOT = "slot"

        /** Explanation only (lock text, disabled calculator pill): shows why the bolus is locked, never offers OK */
        const val SLOT_EXPLAIN = 0

        /**
         * KUSI HW07: explanation only, for the disabled calculator pill: its lock is every quick-bolus lock except LOW
         * ([WidgetWizard.calculatorBlock]), so a pill that is open again in a low does not read "locked: low". Never a
         * bolus slot: [onCreate] returns to [explain] before anything else.
         */
        const val SLOT_EXPLAIN_CALC = 3

        /** The slots that only explain (never protection, never a confirmation) */
        fun explainOnly(slot: Int): Boolean = slot == SLOT_EXPLAIN || slot == SLOT_EXPLAIN_CALC

        /** From tap to confirmation (protection included) */
        private const val REQUEST_CAP_MS = 120 * 1000L

        private fun dataUri(widgetId: Int, slot: Int): Uri = Uri.parse("aaps-kusi-widget://bolus/$widgetId/$slot")

        fun pendingIntent(context: Context, widgetId: Int, slot: Int): PendingIntent {
            val intent = Intent(context, WidgetBolusActivity::class.java)
                .setAction(ACTION_WIDGET_BOLUS)
                .setData(dataUri(widgetId, slot))
                .putExtra(EXTRA_WIDGET_ID, widgetId)
                .putExtra(EXTRA_SLOT, slot)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            return PendingIntent.getActivity(context, 0x5B00 + widgetId * 4 + slot, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        @StringRes fun blockText(block: Block): Int = when (block) {
            Block.NOT_SUPPORTED       -> R.string.kusi_widget_bolus_block_not_supported
            Block.NOT_INITIALIZED     -> R.string.kusi_widget_bolus_block_not_initialized
            Block.SCREEN_LOCKED       -> R.string.kusi_widget_bolus_block_screen_locked
            Block.PUMP_NOT_READY      -> R.string.kusi_widget_bolus_block_pump_not_ready
            Block.SUSPENDED           -> R.string.kusi_widget_bolus_block_suspended
            Block.BOLUS_RUNNING       -> R.string.kusi_widget_bolus_block_bolus_running
            Block.NO_BG               -> R.string.kusi_widget_bolus_block_no_bg
            Block.STALE               -> R.string.kusi_widget_bolus_block_stale
            Block.LOW                 -> R.string.kusi_widget_bolus_block_low
            Block.RECENT_BOLUS        -> R.string.kusi_widget_bolus_block_recent_bolus
            Block.INVALID_AMOUNT      -> R.string.kusi_widget_bolus_block_invalid_amount
            Block.CONSTRAINED_TO_ZERO -> R.string.kusi_widget_bolus_block_constrained
        }
    }

    private enum class Phase { NONE, PROTECTION, CONFIRM, DELIVERING, DONE }

    /** What the screen shows: nothing (protection prompt / loading), a message with OK, or the confirmation */
    private sealed class Ui {

        data object Empty : Ui()
        data class Message(val text: String) : Ui()
        data class Confirm(val bolusId: Long, val lines: List<ConfirmationLine>, val closeAt: TimeMark) : Ui()
    }

    private var ui by mutableStateOf<Ui>(Ui.Empty)
    private var phase = Phase.NONE
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var slot = 0
    private var requestStartedAt = 0L
    private var shownAt = 0L
    private var shown: WidgetBolusFlow.Snapshot? = null

    /** The prepared bolus the master holds (and pauses SMBs for) until it is committed or discarded */
    private var preparedId: Long? = null

    /** The protection prompts this activity asked for, cancelled in onDestroy while still open */
    private var ownRequests: OwnProtectionRequests? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // never restore a confirmation (rotation, process death)
        if (savedInstanceState != null) return done()
        // Other apps may not draw over the confirmation (as the main activity does)
        try {
            window.setHideOverlayWindows(true)
        } catch (e: Throwable) {
            aapsLogger.warn(LTag.WIDGET, "Widget bolus: overlays not hidden: $e")
        }
        widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        slot = intent.getIntExtra(EXTRA_SLOT, 0)
        val ids = AppWidgetManager.getInstance(this)?.getAppWidgetIds(ComponentName(this, KusiWidget::class.java)) ?: IntArray(0)
        if (intent.action != ACTION_WIDGET_BOLUS || slot !in SLOT_EXPLAIN..SLOT_EXPLAIN_CALC || widgetId !in ids || intent.data != dataUri(widgetId, slot)) {
            aapsLogger.warn(LTag.WIDGET, "Widget bolus: invalid request")
            return done()
        }
        if (!config.APS) return done()
        setContent { Content() }
        if (explainOnly(slot)) return explain(calculator = slot == SLOT_EXPLAIN_CALC)
        // Quick bolus switched off in this build: never ask for protection, never prepare
        if (!KusiWidgets.QUICK_BOLUS_ENABLED) return refuse(Block.NOT_SUPPORTED)
        if (!config.appInitialized) return refuse(Block.NOT_INITIALIZED)
        if (screenLocked()) return refuse(Block.SCREEN_LOCKED)
        requestStartedAt = SystemClock.elapsedRealtime()
        phase = Phase.PROTECTION
        // The main activity is bypassed, so its APPLICATION protection is asked here, then the BOLUS authorization
        // that the navigation asks before it opens the insulin dialog
        val requests = OwnProtectionRequests(protectionCheck).also { ownRequests = it }
        requests.requestProtection(ProtectionCheck.Protection.APPLICATION) { app ->
            if (app != ProtectionResult.GRANTED) done()
            else requests.requestAuthorization(ProtectionCheck.Protection.BOLUS) { bolus ->
                if (bolus.grantedLevel != null) prepare() else done()
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Content() {
        CompositionLocalProvider(LocalPreferences provides preferences) {
            AapsTheme {
                // The protection prompts of ProtectionCheck appear here while this activity is in front
                PasswordCheckHost(passwordCheck = passwordCheck)
                ProtectionHost(
                    protectionCheck = protectionCheck,
                    preferences = preferences,
                    checkPassword = passwordHasher::checkPassword,
                    showBiometric = { title, onGranted, onCancelled, onDenied ->
                        BiometricCheck.biometricPrompt(this, title, rxBus, onGranted, onCancelled, onDenied, passwordCheck)
                    },
                    showBiometricSimple = { title, onSuccess, onFallback, onCancel ->
                        BiometricCheck.biometricPromptSimple(this, title, rxBus, onSuccess, onFallback, onCancel)
                    }
                )
                when (val state = ui) {
                    Ui.Empty      -> Unit
                    is Ui.Message -> OkDialog(title = getString(R.string.kusi_widget_bolus_title), message = state.text, onDismiss = { done() })
                    // The stock confirmation of the insulin dialog, with the master's lines; it closes itself (= cancel)
                    // when the master's SMB pause for the prepared dose runs out
                    is Ui.Confirm -> ElementConfirmationDialog(
                        elementType = ElementType.INSULIN,
                        lines = state.lines,
                        onConfirm = { onOk() },
                        onDismiss = { cancelConfirmation() },
                        closeAt = state.closeAt
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // the amount never changes under the finger
        aapsLogger.debug(LTag.WIDGET, "Widget bolus: second request ignored")
    }

    override fun onStop() {
        super.onStop()
        // home, recents, screen off while the confirmation is open: cancel
        if (phase == Phase.CONFIRM && !isChangingConfigurations) cancelConfirmation()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Left during the protection (home, screen off: noHistory finishes this activity): its prompts end with it,
        // they must not show up later in the main activity's ProtectionHost (their callbacks get CANCELLED -> done())
        try {
            ownRequests?.cancelPending()
        } catch (e: Throwable) {
            aapsLogger.error(LTag.WIDGET, "Widget bolus: cancelling the protection prompt failed", e)
        }
        // whatever happened: a prepared bolus that was not committed is dropped, the SMB pause ends
        discardPrepared()
    }

    private fun discardPrepared() {
        preparedId?.let {
            preparedId = null
            try {
                flow.discard(it)
            } catch (e: Throwable) {
                aapsLogger.error(LTag.WIDGET, "Widget bolus: discard failed", e)
            }
        }
    }

    private fun cancelConfirmation() {
        if (phase != Phase.CONFIRM) return
        discardPrepared()
        done()
    }

    private fun done() {
        phase = Phase.DONE
        ui = Ui.Empty
        if (!isFinishing) finish()
    }

    private fun refuse(block: Block) = refuse(getString(blockText(block)))

    private fun refuse(reason: String) {
        discardPrepared()
        Toast.makeText(applicationContext, getString(R.string.kusi_widget_bolus_not_given, reason), Toast.LENGTH_LONG).show()
        done()
    }

    /**
     * Lock text / disabled calculator pill: the lock on fresh data, explained; the widget renders again either way.
     * [calculator]: the calculator pill's lock (no LOW, KUSI HW07), else the quick-bolus lock.
     */
    private fun explain(calculator: Boolean) {
        phase = Phase.DONE
        lifecycleScope.launch {
            try {
                val block = if (calculator) widgetWizard.calculatorBlock() else widgetWizard.quickBolusBlock()
                KusiWidgets.update(applicationContext, "WidgetBolusExplain")
                if (isFinishing) return@launch
                if (block != null) ui = Ui.Message(getString(R.string.kusi_widget_bolus_locked) + ": " + getString(blockText(block)))
                else {
                    Toast.makeText(applicationContext, getString(R.string.kusi_widget_bolus_unlocked), Toast.LENGTH_SHORT).show()
                    done()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                aapsLogger.error(LTag.WIDGET, "Widget bolus explain failed", e)
                done()
            }
        }
    }

    private fun screenLocked(): Boolean =
        (getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked || !(getSystemService(POWER_SERVICE) as PowerManager).isInteractive

    private fun amount(): Double = WidgetLogic.centiUnitsToUnits(KusiWidgetPrefs(this).bolusAmountCu(widgetId, slot))

    private fun prepare() {
        if (phase != Phase.PROTECTION || isFinishing) return
        if (SystemClock.elapsedRealtime() - requestStartedAt > REQUEST_CAP_MS) return refuse(getString(R.string.kusi_widget_bolus_expired))
        // Counted from before the prepare, as the insulin dialog does: the confirmation closes before the SMB pause ends
        val closeAt = TimeSource.Monotonic.markNow() + SmbPause.MAX_DURATION
        lifecycleScope.launch {
            try {
                val snap = flow.readSnapshot(amount(), screenLocked())
                if (phase != Phase.PROTECTION || isFinishing) return@launch
                WidgetLogic.bolusBlock(snap.input)?.let { block ->
                    phase = Phase.DONE
                    ui = Ui.Message(getString(R.string.kusi_widget_bolus_not_given, getString(blockText(block))))
                    return@launch
                }
                val amount = snap.input.amount ?: return@launch done()
                when (val prepared = flow.prepare(amount, getString(R.string.kusi_widget_bolus_title))) {
                    is ActionProgress.Prepared -> {
                        preparedId = prepared.id
                        if (phase != Phase.PROTECTION || isFinishing) return@launch discardPrepared()
                        showConfirmation(snap, prepared, closeAt)
                    }

                    is ActionProgress.Rejected -> {
                        phase = Phase.DONE
                        val reason = when {
                            prepared.reason == FailureReason.NoAction -> getString(R.string.kusi_widget_bolus_block_constrained)
                            prepared.detail != null                   -> prepared.detail!!
                            else                                      -> rh.gs(prepared.reason.failText())
                        }
                        ui = Ui.Message(getString(R.string.kusi_widget_bolus_not_given, reason))
                    }

                    else                       -> refuse(getString(R.string.kusi_widget_bolus_changed))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                aapsLogger.error(LTag.WIDGET, "Widget bolus prepare failed", e)
                refuse(getString(R.string.kusi_widget_bolus_changed))
            }
        }
    }

    private fun showConfirmation(snap: WidgetBolusFlow.Snapshot, prepared: ActionProgress.Prepared, closeAt: TimeMark) {
        val amount = snap.input.amount ?: return done()
        // The master's lines first (amount after constraints, constraint warning), then the widget's context
        val lines = prepared.lines.toMutableList()
        lines.add(ConfirmationLine(ConfirmationRole.NORMAL, getString(R.string.kusi_widget_bolus_requested, WidgetLogic.amountText(amount))))
        lines.add(ConfirmationLine(ConfirmationRole.NORMAL, getString(R.string.kusi_widget_bolus_iob_now, WidgetLogic.decimal(snap.iob, 2))))
        val bgMgdl = snap.input.bgMgdl
        val bgTimestamp = snap.input.bgTimestamp
        if (bgMgdl != null && bgTimestamp != null) {
            val age = WidgetLogic.ageMinutes(bgTimestamp, snap.input.now)
            val ageText = if (age < 1) getString(R.string.kusi_widget_age_now) else getString(R.string.kusi_widget_age_min, age.toInt())
            lines.add(
                ConfirmationLine(
                    ConfirmationRole.NORMAL,
                    getString(R.string.kusi_widget_bolus_glucose, WidgetLogic.glucose(bgMgdl, profileFunction.getUnits() == GlucoseUnit.MMOL), ageText)
                )
            )
        }
        shown = snap
        shownAt = SystemClock.elapsedRealtime()
        phase = Phase.CONFIRM
        ui = Ui.Confirm(prepared.id, lines, closeAt)
    }

    private fun onOk() {
        if (phase != Phase.CONFIRM) return
        phase = Phase.DELIVERING
        ui = Ui.Empty
        val shownSnap = shown ?: return refuse(getString(R.string.kusi_widget_bolus_changed))
        val id = preparedId ?: return refuse(getString(R.string.kusi_widget_bolus_changed))
        lifecycleScope.launch {
            try {
                val amount = shownSnap.input.amount ?: return@launch refuse(getString(R.string.kusi_widget_bolus_changed))
                val fresh = flow.readSnapshot(amount, screenLocked())
                WidgetLogic.bolusBlock(fresh.input)?.let { return@launch refuse(it) }
                when (WidgetLogic.acceptRefusal(shownAt, SystemClock.elapsedRealtime(), shownSnap.amountAfterConstraints, fresh.amountAfterConstraints, shownSnap.newestBolus, fresh.newestBolus)) {
                    WidgetLogic.Refusal.EXPIRED -> refuse(getString(R.string.kusi_widget_bolus_expired))
                    WidgetLogic.Refusal.CHANGED -> refuse(getString(R.string.kusi_widget_bolus_changed))
                    null                        -> deliver(id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                aapsLogger.error(LTag.WIDGET, "Widget bolus re-check failed", e)
                refuse(getString(R.string.kusi_widget_bolus_changed))
            }
        }
    }

    /**
     * Commit the prepared bolus (the insulin dialog's commit), then finish. A rejected commit: a plain message when
     * nothing went wrong on the pump (as the insulin dialog), otherwise the bolus error alarm of the insulin dialog
     * (here also when the master gave no detail text, so a failed widget bolus is never silent).
     */
    private fun deliver(id: Long) {
        if (phase != Phase.DELIVERING || isFinishing) return
        // handed to the master: must not be discarded in onDestroy
        preparedId = null
        val label = getString(R.string.kusi_widget_bolus_title)
        val appContext = applicationContext
        val flow = flow
        val rh = rh
        val uiInteraction = uiInteraction
        val aapsLogger = aapsLogger
        val client = config.AAPSCLIENT
        appScope.launch {
            try {
                val result = flow.commit(id, label)
                if (result is ActionProgress.Rejected) {
                    aapsLogger.warn(LTag.WIDGET, "Widget bolus: commit rejected ${result.reason} ${result.detail}")
                    if (result.reason.isNotDeliveryError() || result.reason == FailureReason.NoPendingBolus || result.reason == FailureReason.NoAction)
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            Toast.makeText(appContext, KusiWidgetLanguage.context(appContext).getString(R.string.kusi_widget_bolus_not_given, rh.gs(result.reason.failText())), Toast.LENGTH_LONG).show() // KUSI HW10
                        }
                    else if (!client) uiInteraction.runAlarm(result.detail ?: rh.gs(result.reason.failText()), rh.gs(CoreUiStrings.treatmentdeliveryerror), AlarmSound.BOLUS_ERROR)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                aapsLogger.error(LTag.WIDGET, "Widget bolus commit failed", e)
            } finally {
                KusiWidgets.update(appContext, "WidgetBolusDone")
            }
        }
        KusiWidgets.update(this, "WidgetBolus")
        done()
    }
}
