package app.aaps.kusi.calmhome.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalAccessibilityManager
import app.aaps.core.ui.compose.stringResource
import app.aaps.core.interfaces.notifications.AapsNotification
import app.aaps.core.interfaces.pump.BolusProgressState
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.dialogs.OkCancelDialog
import app.aaps.core.ui.compose.dialogs.OkDialog
import app.aaps.core.ui.compose.dialogs.ThreeButtonDialog
import app.aaps.core.ui.compose.pump.PumpActivityDialog
import app.aaps.ui.compose.main.ActionConfirmation
import app.aaps.ui.compose.main.ConfirmableAction
import app.aaps.ui.compose.notificationsSheet.NotificationBottomSheet
import kotlinx.coroutines.delay

/**
 * What the stock overview hosts and Calm home must host too while it is composed instead (design §7). Each one is the
 * stock composable with the stock callbacks; nothing is re-implemented. Kept as small functions of plain values so
 * the Robolectric tests can drive them without the view models.
 */
object ReHost {

    /**
     * The failed-protection dialog of OverviewScreen (`showAuthFailedDialog`): OK closes the dialog and quits the app
     * ([onDismissed] = `setShowAuthFailedDialog(false)` + `finish()`), exactly as the stock overview.
     */
    @Composable
    fun AuthFailed(show: Boolean, message: String, onDismissed: () -> Unit) {
        if (show) OkDialog(title = "", message = message, onDismiss = onDismissed)
    }

    /**
     * The auto-open of the notification sheet when something IMPORTANT or URGENT arrives (`autoShowNotificationSheet`):
     * opens the sheet and consumes the request, so it neither fires twice nor waits for Full AAPS.
     */
    @Composable
    fun NotificationAutoShow(autoShow: Boolean, onShow: () -> Unit, onConsumed: () -> Unit) {
        LaunchedEffect(autoShow) {
            if (autoShow) {
                onShow()
                onConsumed()
            }
        }
    }

    /** The stock notification sheet (dismiss by handle, as MainScreen) */
    @Composable
    fun Notifications(
        show: Boolean,
        notifications: List<AapsNotification>,
        onDismissSheet: () -> Unit,
        onDismissNotification: (AapsNotification) -> Unit,
        onNotificationActionClick: (AapsNotification) -> Unit
    ) {
        if (show && notifications.isNotEmpty())
            NotificationBottomSheet(
                notifications = notifications,
                onDismissSheet = onDismissSheet,
                onDismissNotification = onDismissNotification,
                onNotificationActionClick = onNotificationActionClick
            )
    }

    /**
     * The stock pump-activity dialog (SMB with Stop, queue status), non-modal as in OverviewScreen, closed a moment
     * after the pump goes quiet (the stock timeout).
     */
    @Composable
    fun PumpActivity(
        show: Boolean,
        pumpBusy: Boolean,
        bolusState: BolusProgressState?,
        pumpStatusText: String,
        queueStatusText: androidx.compose.ui.text.AnnotatedString?,
        onStop: () -> Unit,
        onDismiss: () -> Unit
    ) {
        val accessibilityManager = LocalAccessibilityManager.current
        LaunchedEffect(pumpBusy) {
            if (!pumpBusy && show) {
                delay(
                    accessibilityManager?.calculateRecommendedTimeoutMillis(
                        originalTimeoutMillis = 3_000, containsIcons = true, containsText = true, containsControls = true
                    ) ?: 3_000
                )
                onDismiss()
            }
        }
        if (show) PumpActivityDialog(
            bolusState = bolusState,
            pumpStatus = pumpStatusText,
            queueStatus = queueStatusText,
            isModal = false,
            onStop = onStop,
            onDismiss = onDismiss
        )
    }

    /** The shared confirmation of MainScreen (scenes, automations, TT presets, scene end): 2 or 3 buttons */
    @Composable
    fun Confirmation(
        confirmation: ActionConfirmation?,
        onExecute: (ConfirmableAction) -> Unit,
        onDismiss: () -> Unit
    ) {
        val c = confirmation ?: return
        val secondaryAction = c.secondaryAction
        val secondaryLabel = c.secondaryLabel
        if (secondaryAction != null && secondaryLabel != null) {
            ThreeButtonDialog(
                title = c.title,
                message = c.message,
                icon = c.icon,
                primaryLabel = c.confirmLabel ?: stringResource(CoreUiStrings.ok),
                onPrimary = { onExecute(c.onConfirmAction) },
                secondaryLabel = secondaryLabel,
                onSecondary = { onExecute(secondaryAction) },
                onDismiss = onDismiss
            )
        } else {
            OkCancelDialog(
                title = c.title,
                message = c.message,
                icon = c.icon,
                onConfirm = { onExecute(c.onConfirmAction) },
                onDismiss = onDismiss
            )
        }
    }
}
