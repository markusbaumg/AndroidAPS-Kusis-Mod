package app.aaps.kusi.testapp

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.aaps.core.data.model.GV
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.di.ApplicationScope
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.rx.collectResilient
import app.aaps.core.interfaces.ui.IconsProvider
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import android.app.NotificationManager as AndroidNotificationManager

/**
 * KUSI: test app. The ongoing Android notification "TEST - virtual pump" on its own channel.
 *
 * Android 14 lets the user swipe away an ongoing notification that has no foreground service, so it is posted again on
 * every new glucose value: it is back within a minute or five.
 */
@SingleIn(AppScope::class)
@Inject
class KusiTestBanner(
    private val context: Context,
    private val iconsProvider: IconsProvider,
    private val persistenceLayer: PersistenceLayer,
    private val aapsLogger: AAPSLogger,
    @ApplicationScope private val appScope: CoroutineScope
) {

    private var job: Job? = null

    @Synchronized
    fun start() {
        post()
        if (job?.isActive == true) return
        job = persistenceLayer.observeChanges(GV::class).collectResilient(appScope, aapsLogger, LTag.CORE) { post() }
    }

    @SuppressLint("MissingPermission") // checked: areNotificationsEnabled covers POST_NOTIFICATIONS on API 33+
    fun post() {
        try {
            val manager = NotificationManagerCompat.from(context)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.kusi4test_channel), AndroidNotificationManager.IMPORTANCE_LOW)
            )
            if (!manager.areNotificationsEnabled()) return
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(iconsProvider.getNotificationIcon())
                .setContentTitle(context.getString(R.string.kusi4test_banner_title))
                .setContentText(context.getString(R.string.kusi4test_banner_text))
                .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.kusi4test_banner_text)))
                .setColor(BANNER_COLOR)
                .setColorized(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: RuntimeException) {
            aapsLogger.error(LTag.CORE, "KUSI test app: banner not posted", e)
        }
    }

    companion object {

        const val CHANNEL_ID = "kusi4test_banner"

        // Far away from the ids AAPS derives from NotificationId ordinals
        const val NOTIFICATION_ID = 4_040_404
        const val BANNER_COLOR = 0xFFE65100.toInt()
    }
}
