package app.aaps.kusi.sensors

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import app.aaps.core.interfaces.di.ApplicationScope
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.objects.extensions.observeChange
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_WATCH
import app.aaps.plugins.aps.openAPSSMB.PhoneMovementDetector
import app.aaps.plugins.aps.openAPSSMB.StepService
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach

/**
 * Kusi: which phone sensors the AutoISF activity monitor needs, from its three settings.
 *
 * Who reads them (`OpenAPSAutoISFPlugin`):
 * - the step counter ([StepService]): the steps graph from the phone (`steps_graph_from_smartphone`,
 *   stored as a "Smartphone" steps record), and the steps of a run when the step source is the phone
 *   (the default) or "automatic" (the phone unless a fresh, worn watch has counted for an hour:
 *   `KusiWatchSteps.choose`). Those steps feed the activity
 *   ratio (only with `activity_detection` on), the `query_got_up` automation state while "Sleeping"
 *   is set (also with detection off), the log and the APS screen.
 * - the accelerometer ([PhoneMovementDetector], about 5 Hz): only the activity monitor with detection
 *   on and steps that are not from the watch ("phone seems not to be carried for the last 15 min").
 *   Besides that only shown (`phone_moved` in the APS screen, its log line and the profile JSON).
 */
object PhoneSensorNeed {

    /**
     * Off only when nothing can read the phone's steps: no steps graph from the phone, no activity
     * detection, and the steps taken from the watch only. Detection counts although with the watch as
     * source it reads no phone step: a later switch of the source then finds the counter running, so
     * the phone's last hour of steps is complete when the monitor first reads it.
     */
    fun stepCounter(stepsGraphFromPhone: Boolean, activityDetection: Boolean, stepSource: Int): Boolean =
        stepsGraphFromPhone || activityDetection || stepSource != STEP_SOURCE_WATCH

    /** Only when the activity monitor runs and may take its steps from the phone. */
    fun accelerometer(activityDetection: Boolean, stepSource: Int): Boolean =
        activityDetection && stepSource != STEP_SOURCE_WATCH
}

/**
 * Kusi: registers the phone's step counter and accelerometer only while [PhoneSensorNeed] says so. Stock
 * 4.x registered the accelerometer at every start and the step counter whenever the permission was there.
 *
 * - The step counter is registered once needed (and `ACTIVITY_RECOGNITION` granted) and then stays
 *   registered until the process ends: [StepService] counts from the first event it gets and has no
 *   way to forget its last count, so a second registration would book every step taken in between into
 *   one 5-minute block, which reads as activity.
 * - The accelerometer is registered and unregistered as the settings change. [PhoneMovementDetector]
 *   only remembers the time of its last movement and keeps it while unregistered, so after a new
 *   registration it reads "moved" only if it saw a movement in the last 15 min while it was registered;
 *   otherwise it reads "not moved" until the phone moves again.
 *
 * Settings are read through [Preferences.get], as the AutoISF plugin reads them (simple mode included),
 * at start, on every resume of the main screen, and when one of the three settings or simple mode changes.
 *
 * Hooks (`// KUSI: phone-sensors`): `ActivityMonitoringRegistrar.registerIfPermitted` calls [sync] first and
 * returns when it answers true; MainApp's accelerometer block is skipped by [REGISTERS_PHONE_SENSORS]. The
 * stock code stays in both files, unchanged and not run.
 */
@Inject
@SingleIn(AppScope::class)
class KusiPhoneSensors(
    private val preferences: Preferences,
    @ApplicationScope private val appScope: CoroutineScope,
    private val aapsLogger: AAPSLogger
) {

    private var sensorManager: SensorManager? = null
    private var stepPermission: () -> Boolean = { false }
    private var observing = false
    private val unavailable = mutableSetOf<Int>()

    @Volatile var stepCounterRegistered = false
        private set
    @Volatile var accelerometerRegistered = false
        private set

    /**
     * At start and on every resume, in place of the stock registration. Returns [REGISTERS_PHONE_SENSORS]
     * (true): the caller's stock registration must not run as well, or the step counter would be registered
     * whenever permitted, as in stock.
     */
    fun sync(context: Context): Boolean {
        val app = context.applicationContext ?: context
        attach(app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager) {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(app, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        }
        return REGISTERS_PHONE_SENSORS
    }

    /** [sync] without the Android lookups, for tests. */
    @Synchronized
    internal fun attach(sensorManager: SensorManager?, stepPermission: () -> Boolean) {
        if (this.sensorManager == null) this.sensorManager = sensorManager
        this.stepPermission = stepPermission
        if (!observing) {
            observing = true
            merge(
                preferences.observeChange(BooleanKey.ActivityMonitorDetection),
                preferences.observeChange(BooleanKey.ActivityMonitorShowStepsFromSmartphone),
                preferences.observeChange(IntKey.ActivityMonitorStepSource),
                preferences.observeChange(BooleanKey.GeneralSimpleMode)
            ).onEach { apply() }.launchIn(appScope)
        }
        apply()
    }

    @Synchronized
    internal fun apply() {
        val detection = preferences.get(BooleanKey.ActivityMonitorDetection)
        val graph = preferences.get(BooleanKey.ActivityMonitorShowStepsFromSmartphone)
        val source = preferences.get(IntKey.ActivityMonitorStepSource)

        if (!stepCounterRegistered && PhoneSensorNeed.stepCounter(graph, detection, source) && stepPermission())
            stepCounterRegistered = register(StepService, Sensor.TYPE_STEP_COUNTER, "step counter")

        val accelerometer = PhoneSensorNeed.accelerometer(detection, source)
        if (accelerometer && !accelerometerRegistered)
            accelerometerRegistered = register(PhoneMovementDetector, Sensor.TYPE_ACCELEROMETER, "accelerometer")
        else if (!accelerometer && accelerometerRegistered) {
            sensorManager?.unregisterListener(PhoneMovementDetector)
            accelerometerRegistered = false
            aapsLogger.debug(LTag.CORE, "Accelerometer unregistered: the activity monitor does not use it")
        }
    }

    private fun register(listener: SensorEventListener, type: Int, name: String): Boolean {
        if (type in unavailable) return false
        return try {
            val manager = sensorManager ?: return false
            val sensor = manager.getDefaultSensor(type)
            if (sensor == null) {
                unavailable += type
                aapsLogger.warn(LTag.CORE, "Phone $name not available on this device")
                false
            } else {
                val ok = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                aapsLogger.debug(LTag.CORE, "Phone $name registered: $ok")
                ok
            }
        } catch (e: Exception) {
            aapsLogger.error(LTag.CORE, "Failed to register the phone $name", e)
            false
        }
    }

    companion object {

        /** This class registers both phone sensors; the stock registrations in the core files are skipped. */
        const val REGISTERS_PHONE_SENSORS = true
    }
}
