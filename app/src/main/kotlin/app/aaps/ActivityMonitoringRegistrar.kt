package app.aaps

import android.content.Context
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.kusi.sensors.KusiPhoneSensors
import app.aaps.plugins.aps.openAPSSMB.StepService
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/**
 * Registers the step-counter sensor ([StepService]) that feeds the AutoISF activity monitor - including the existing
 * "steps_graph_from_smartphone" preference (BooleanKey.ActivityMonitorShowStepsFromSmartphone),
 * which is meant to let a user without a paired watch feed step data from the phone instead. Neither
 * worked because the sensor was never actually registered.
 *
 * It requires `ACTIVITY_RECOGNITION` on Android 10+. The app only asks for it through the
 * Permissions sheet, which the user can act on at any point in the app's lifetime - not only at
 * process start - so this is re-tried on every resume ([ComposeMainActivity.refreshOnResume])
 * rather than once in [MainApp.doInit], which would otherwise leave the sensors unregistered until
 * the process happens to restart after the grant.
 *
 * KUSI: phone-sensors. The registration itself is done by [KusiPhoneSensors], for the step counter and the
 * accelerometer (stock: the step counter here whenever permitted, the accelerometer unconditionally in
 * MainApp.doInit), and only while the activity monitor's settings need them.
 */
@Inject
@SingleIn(AppScope::class)
class ActivityMonitoringRegistrar(
    @Suppress("unused") private val aapsLogger: AAPSLogger,
    private val kusiPhoneSensors: KusiPhoneSensors // KUSI: phone-sensors
) {

    fun registerIfPermitted(context: Context) {
        kusiPhoneSensors.sync(context) // KUSI: phone-sensors (was: register the step counter once, when permitted)
    }
}
