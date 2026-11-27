package app.aaps.kusi.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import app.aaps.ActivityMonitoringRegistrar
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.interfaces.BooleanNonPreferenceKey
import app.aaps.core.keys.interfaces.IntNonPreferenceKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_AUTOMATIC
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_PHONE
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_WATCH
import app.aaps.plugins.aps.openAPSSMB.PhoneMovementDetector
import app.aaps.plugins.aps.openAPSSMB.StepService
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import java.io.File

/**
 * Kusi: the phone's step counter and accelerometer are registered only while the activity monitor's
 * settings need them (DOSING_REVIEW_R2.md section 3). The settings start from the keys' own defaults:
 * detection off, steps graph from the phone on, step source phone (0; the dosing-guards track changed it
 * from "automatic", pinned by `KusiStepSourceDefaultTest` in core/keys).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class KusiPhoneSensorsTest {

    private val detection = MutableStateFlow(BooleanKey.ActivityMonitorDetection.defaultValue)
    private val graph = MutableStateFlow(BooleanKey.ActivityMonitorShowStepsFromSmartphone.defaultValue)
    private val source = MutableStateFlow(IntKey.ActivityMonitorStepSource.defaultValue)
    private val simpleMode = MutableStateFlow(false)

    /** What get() answers in simple mode, which changes no stored value of the key itself. */
    private var detectionInSimpleMode: Boolean? = null

    private val preferences: Preferences = mock {
        on { get(BooleanKey.ActivityMonitorDetection) } doAnswer { detectionInSimpleMode?.takeIf { simpleMode.value } ?: detection.value }
        on { get(BooleanKey.ActivityMonitorShowStepsFromSmartphone) } doAnswer { graph.value }
        on { get(IntKey.ActivityMonitorStepSource) } doAnswer { source.value }
        on { observe(BooleanKey.ActivityMonitorDetection as BooleanNonPreferenceKey) } doReturn detection
        on { observe(BooleanKey.ActivityMonitorShowStepsFromSmartphone as BooleanNonPreferenceKey) } doReturn graph
        on { observe(IntKey.ActivityMonitorStepSource as IntNonPreferenceKey) } doReturn source
        on { observe(BooleanKey.GeneralSimpleMode as BooleanNonPreferenceKey) } doReturn simpleMode
    }

    private val stepSensor: Sensor = mock()
    private val accelerometerSensor: Sensor = mock()
    private val sensorManager: SensorManager = mock {
        on { getDefaultSensor(Sensor.TYPE_STEP_COUNTER) } doReturn stepSensor
        on { getDefaultSensor(Sensor.TYPE_ACCELEROMETER) } doReturn accelerometerSensor
        on { registerListener(any<SensorEventListener>(), anyOrNull<Sensor>(), any<Int>()) } doReturn true
    }

    private val scope = CoroutineScope(UnconfinedTestDispatcher())
    private var permitted = true
    private val sut = KusiPhoneSensors(preferences, scope, mock<AAPSLogger>())

    @AfterEach
    fun tearDown() = scope.cancel()

    private fun start() = sut.attach(sensorManager) { permitted }

    private fun verifyStepCounterRegistered(times: Int) =
        verify(sensorManager, times(times)).registerListener(eq(StepService), eq(stepSensor), eq(SensorManager.SENSOR_DELAY_NORMAL))

    private fun verifyAccelerometerRegistered(times: Int) =
        verify(sensorManager, times(times)).registerListener(eq(PhoneMovementDetector), eq(accelerometerSensor), eq(SensorManager.SENSOR_DELAY_NORMAL))

    private fun verifyStepCounterNeverUnregistered() {
        verify(sensorManager, never()).unregisterListener(eq(StepService))
        verify(sensorManager, never()).unregisterListener(eq(StepService), anyOrNull())
    }

    // ---------------------------------------------------------------- the rules

    @Test
    fun `the step counter is off only when nothing can read the phone's steps`() {
        for (graphOn in listOf(false, true)) for (detectionOn in listOf(false, true)) for (src in listOf(STEP_SOURCE_PHONE, STEP_SOURCE_WATCH, STEP_SOURCE_AUTOMATIC)) {
            val expected = !(src == STEP_SOURCE_WATCH && !graphOn && !detectionOn)
            assertThat(PhoneSensorNeed.stepCounter(graphOn, detectionOn, src)).isEqualTo(expected)
        }
    }

    @Test
    fun `the accelerometer is on only with detection on and steps that may come from the phone`() {
        for (detectionOn in listOf(false, true)) for (src in listOf(STEP_SOURCE_PHONE, STEP_SOURCE_WATCH, STEP_SOURCE_AUTOMATIC)) {
            assertThat(PhoneSensorNeed.accelerometer(detectionOn, src)).isEqualTo(detectionOn && src != STEP_SOURCE_WATCH)
        }
    }

    @Test
    fun `the step source values are those of the AutoISF setting`() {
        assertThat(IntKey.ActivityMonitorStepSource.min).isEqualTo(STEP_SOURCE_PHONE)
        assertThat(STEP_SOURCE_WATCH).isEqualTo(1)
        assertThat(IntKey.ActivityMonitorStepSource.max).isEqualTo(STEP_SOURCE_AUTOMATIC)
        // The default source itself is pinned by KusiStepSourceDefaultTest (core/keys); any source is in range.
        assertThat(IntKey.ActivityMonitorStepSource.defaultValue).isIn(listOf(STEP_SOURCE_PHONE, STEP_SOURCE_WATCH, STEP_SOURCE_AUTOMATIC))
    }

    // ---------------------------------------------------------------- registration

    @Test
    fun `with the defaults the step counter is registered as in stock 4_x, the accelerometer is not`() {
        assertThat(BooleanKey.ActivityMonitorDetection.defaultValue).isFalse()
        assertThat(BooleanKey.ActivityMonitorShowStepsFromSmartphone.defaultValue).isTrue()
        start()

        verifyStepCounterRegistered(1)
        verifyAccelerometerRegistered(0)
        assertThat(sut.stepCounterRegistered).isTrue()
        assertThat(sut.accelerometerRegistered).isFalse()
    }

    @Test
    fun `with detection and graph at their defaults the result does not depend on the default step source`() {
        // Detection off (no accelerometer) and graph on (step counter) decide alone, so the default source
        // phone of the integrated build gives the same registrations as "automatic" did on the branch base.
        for (src in listOf(STEP_SOURCE_PHONE, STEP_SOURCE_WATCH, STEP_SOURCE_AUTOMATIC)) {
            assertThat(PhoneSensorNeed.stepCounter(BooleanKey.ActivityMonitorShowStepsFromSmartphone.defaultValue, BooleanKey.ActivityMonitorDetection.defaultValue, src)).isTrue()
            assertThat(PhoneSensorNeed.accelerometer(BooleanKey.ActivityMonitorDetection.defaultValue, src)).isFalse()
        }
    }

    @Test
    fun `with detection on and steps from the phone both are registered, as in stock 4_x`() {
        detection.value = true
        for (src in listOf(STEP_SOURCE_PHONE, STEP_SOURCE_AUTOMATIC)) {
            source.value = src
            start()
        }

        verifyStepCounterRegistered(1)
        verifyAccelerometerRegistered(1)
    }

    @Test
    fun `steps from the watch only, no graph, no detection - nothing is registered`() {
        graph.value = false
        source.value = STEP_SOURCE_WATCH
        start()

        verify(sensorManager, never()).registerListener(any<SensorEventListener>(), anyOrNull<Sensor>(), any<Int>())
    }

    @Test
    fun `settings changes register and unregister the accelerometer, the step counter is never unregistered`() {
        graph.value = false
        source.value = STEP_SOURCE_WATCH
        start()
        verifyStepCounterRegistered(0)

        detection.value = true // the watch is the source: no accelerometer, but the step counter from now on
        verifyStepCounterRegistered(1)
        verifyAccelerometerRegistered(0)

        source.value = STEP_SOURCE_AUTOMATIC
        verifyAccelerometerRegistered(1)

        detection.value = false
        verify(sensorManager).unregisterListener(PhoneMovementDetector)
        assertThat(sut.accelerometerRegistered).isFalse()

        source.value = STEP_SOURCE_WATCH // nothing needs the step counter any more: it stays
        detection.value = true
        source.value = STEP_SOURCE_PHONE
        verifyAccelerometerRegistered(2)
        verifyStepCounterRegistered(1)
        verifyStepCounterNeverUnregistered()
    }

    @Test
    fun `a simple mode switch is seen although the activity keys themselves do not change`() {
        detectionInSimpleMode = true
        start()
        verifyAccelerometerRegistered(0)

        simpleMode.value = true
        verifyAccelerometerRegistered(1)

        simpleMode.value = false
        verify(sensorManager).unregisterListener(PhoneMovementDetector)
    }

    @Test
    fun `without the activity permission the step counter waits for a later resume, the accelerometer does not`() {
        permitted = false
        detection.value = true
        start()
        verifyStepCounterRegistered(0)
        verifyAccelerometerRegistered(1)

        permitted = true
        start() // the next resume
        verifyStepCounterRegistered(1)
        verifyAccelerometerRegistered(1)
    }

    @Test
    fun `every resume finds both registered and registers nothing twice`() {
        detection.value = true
        repeat(5) { start() }

        verifyStepCounterRegistered(1)
        verifyAccelerometerRegistered(1)
        verifyStepCounterNeverUnregistered()
    }

    @Test
    fun `a sensor the phone does not have is looked up once and never registered`() {
        val noSensors: SensorManager = mock()
        detection.value = true
        repeat(3) { sut.attach(noSensors) { true } }

        verify(noSensors, times(1)).getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        verify(noSensors, times(1)).getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        verify(noSensors, never()).registerListener(any<SensorEventListener>(), anyOrNull<Sensor>(), any<Int>())
    }

    // ---------------------------------------------------------------- the hooks

    /** A context whose sensor service is [sensorManager]. Build.VERSION.SDK_INT is 0 in these tests. */
    private val context: Context = mock {
        on { getSystemService(Context.SENSOR_SERVICE) } doReturn sensorManager
    }

    @Test
    fun `sync answers that it owns the registration`() {
        assertThat(sut.sync(context)).isTrue()
        assertThat(KusiPhoneSensors.REGISTERS_PHONE_SENSORS).isTrue()
    }

    @Test
    fun `the registrar registers through KusiPhoneSensors only, its stock step counter code does not run`() {
        val registrar = ActivityMonitoringRegistrar(sut, mock<AAPSLogger>())

        repeat(3) { registrar.registerIfPermitted(context) } // start and two resumes, defaults

        // Registered by KusiPhoneSensors (its state), and only once: the stock code below the guard would
        // register the step counter a second time.
        assertThat(sut.stepCounterRegistered).isTrue()
        verifyStepCounterRegistered(1)
        verifyAccelerometerRegistered(0)

        detection.value = true // the accelerometer, which the stock registrar never registers
        registrar.registerIfPermitted(context)
        verifyAccelerometerRegistered(1)
        verifyStepCounterRegistered(1)
    }

    @Test
    fun `the registrar registers nothing when nothing needs the phone sensors (stock registered the step counter)`() {
        graph.value = false
        source.value = STEP_SOURCE_WATCH
        val registrar = ActivityMonitoringRegistrar(sut, mock<AAPSLogger>())

        registrar.registerIfPermitted(context)

        verify(sensorManager, never()).registerListener(any<SensorEventListener>(), anyOrNull<Sensor>(), any<Int>())
    }

    @Test
    fun `the stock registrations stay in the core files and are skipped by the kusi guards`() {
        val mainApp = findSource("app/src/main/kotlin/app/aaps/MainApp.kt").readText()
        val registrar = findSource("app/src/main/kotlin/app/aaps/ActivityMonitoringRegistrar.kt").readText()

        // MainApp: the one accelerometer registration is inside the block the guard skips.
        val guard = "if (!KusiPhoneSensors.REGISTERS_PHONE_SENSORS) try {"
        assertThat(mainApp).contains("activityMonitoringRegistrar.registerIfPermitted(this)")
        assertThat(mainApp).contains(guard)
        assertThat(mainApp.split("registerListener(").size - 1).isEqualTo(1)
        assertThat(mainApp.substringAfter(guard).substringBefore("catch (e: Exception)")).contains("registerListener(PhoneMovementDetector")

        // Registrar: the guard is the first statement, before the stock step counter code.
        assertThat(registrar).contains(
            "fun registerIfPermitted(context: Context) {\n        if (kusiPhoneSensors.sync(context)) return // KUSI: phone-sensors"
        )
        assertThat(registrar.substringBefore("if (kusiPhoneSensors.sync(context)) return")).doesNotContain("registerListener(")
    }

    /** Test working directories differ between Gradle and IDE runs, so walk up to find the repository file. */
    private fun findSource(path: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, path)
            if (f.isFile) return f
            val inModule = File(dir, path.removePrefix("app/"))
            if (dir.name == "app" && inModule.isFile) return inModule
            dir = dir.parentFile
        }
        error("Cannot locate $path from ${File("").absolutePath}")
    }
}
