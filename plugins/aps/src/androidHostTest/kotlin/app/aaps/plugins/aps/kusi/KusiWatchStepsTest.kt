package app.aaps.plugins.aps.kusi

import app.aaps.core.data.model.SC
import app.aaps.core.interfaces.automation.AutomationStateInterface
import app.aaps.core.interfaces.bgQualityCheck.BgQualityCheck
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.DoubleKey
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.plugins.aps.openAPSAutoISF.GlucoseStatusCalculatorAutoIsf
import app.aaps.plugins.aps.openAPSAutoISF.MonitorSteps
import app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin
import app.aaps.plugins.aps.openAPSAutoISF.PHONE_STEPS_DEVICE
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_AUTOMATIC
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_PHONE
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_WATCH
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * KUSI: the not-carried and start-up guards of AutoISF 3.2.1 apply to the steps of a watch too, and in
 * automatic mode a watch that is not worn never replaces the phone. See [KusiWatchSteps].
 */
class KusiWatchStepsTest : TestBaseWithProfile() {

    @Mock lateinit var constraintChecker: ConstraintsChecker
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var glucoseStatusProvider: GlucoseStatusProvider
    @Mock lateinit var determineBasal: DetermineBasalAutoISF
    @Mock lateinit var bgQualityCheck: BgQualityCheck

    private val minute = 60_000L

    /** No automation states at all: no sleep state, no got-up query. */
    private val noStates = object : AutomationStateInterface {
        override fun inState(stateName: String, state: String) = false
        override fun setState(stateName: String, state: String) = throw IllegalArgumentException("Invalid state name: $stateName")
        override fun getState(stateName: String) = ""
        override fun getAllStates(): List<Pair<String, String>> = emptyList()
        override fun getStateValues(stateName: String): List<String> = emptyList()
        override fun setStateValues(stateName: String, values: List<String>) {}
        override fun hasStateValues(stateName: String) = false
        override fun deleteState(stateName: String) {}
    }

    private fun plugin() = OpenAPSAutoISFPlugin(
        aapsLogger, rxBus, constraintChecker, rh, profileFunction, profileUtil, config, activePlugin,
        iobCobCalculator, hardLimits, preferences, dateUtil, processedTbrEbData, persistenceLayer, glucoseStatusProvider,
        bgQualityCheck, notificationManager, determineBasal,
        GlucoseStatusCalculatorAutoIsf(aapsLogger, iobCobCalculator, dateUtil, deltaCalculator, preferences), { apsResultProvider() }, ch
    ).also { it.automationStateService = noStates }

    @BeforeEach
    fun activityMonitorOn() {
        whenever(preferences.get(BooleanKey.ActivityMonitorDetection)).thenReturn(true)
        whenever(preferences.get(DoubleKey.ActivityScaleFactor)).thenReturn(1.0)
        whenever(preferences.get(DoubleKey.InactivityScaleFactor)).thenReturn(1.0)
    }

    private fun watch(last5: Int, before5: Int, before10: Int, last30: Int, last60: Int) =
        MonitorSteps(last5, before5, before10, last30, last60, fromWatch = true)

    private fun phone(last5: Int, before5: Int, before10: Int, last30: Int, last60: Int) =
        MonitorSteps(last5, before5, before10, last30, last60, fromWatch = false)

    private fun record(ago: Long, device: String = "Galaxy Watch5 Pro") =
        SC(duration = 5 * minute, timestamp = now - ago, steps5min = 0, steps10min = 0, steps15min = 0, steps30min = 0,
           steps60min = 0, steps180min = 0, device = device, utcOffset = 0)

    /** A Wear OS watch sends every 40 seconds. */
    private fun sendingFor(minutes: Long): List<SC> = (0..minutes * 60 / 40).map { record(it * 40_000L) }

    private suspend fun storedRecords(records: List<SC>) {
        whenever(persistenceLayer.getStepsCountFromTimeToTime(any(), any())).thenReturn(records)
    }

    private suspend fun OpenAPSAutoISFPlugin.ratioFor(steps: MonitorSteps?): Double =
        activityMonitor(steps, isTempTarget = false, bg = 120.0, target_bg = 100.0, now = 12)

    // ----- through the hooks in OpenAPSAutoISFPlugin.activityMonitor -----

    @Test
    fun `a watch that is not worn is not read as inactivity`() = runTest {
        storedRecords(sendingFor(75))
        assertThat(plugin().ratioFor(watch(0, 0, 0, 0, 0))).isEqualTo(1.0)
    }

    @Test
    fun `a watch that was just restarted is not read as inactivity`() = runTest {
        storedRecords(sendingFor(20))
        assertThat(plugin().ratioFor(watch(30, 0, 0, 30, 30))).isEqualTo(1.0)
    }

    @Test
    fun `a watch that came back after a break of more than 10 minutes starts again`() = runTest {
        storedRecords(sendingFor(75).filterNot { (now - it.timestamp) in 25 * minute..40 * minute })
        assertThat(plugin().ratioFor(watch(30, 0, 0, 30, 30))).isEqualTo(1.0)
    }

    @Test
    fun `a worn watch that has been sending for an hour still detects inactivity`() = runTest {
        storedRecords(sendingFor(75))
        assertThat(plugin().ratioFor(watch(30, 0, 0, 30, 30))).isWithin(1e-9).of(1.2)
        assertThat(plugin().ratioFor(watch(30, 30, 30, 90, 150))).isWithin(1e-9).of(1.1)
    }

    @Test
    fun `activity is still detected from a watch that was just restarted`() = runTest {
        storedRecords(sendingFor(10))
        assertThat(plugin().ratioFor(watch(350, 0, 0, 350, 350))).isWithin(1e-9).of(0.7)
        assertThat(plugin().ratioFor(watch(250, 0, 0, 250, 250))).isWithin(1e-9).of(0.85)
    }

    @Test
    fun `the steps of the phone do not ask for the watch records`() = runTest {
        plugin().ratioFor(phone(0, 0, 0, 0, 0))
        verify(persistenceLayer, never()).getStepsCountFromTimeToTime(any(), any())
    }

    // ----- the rules themselves -----

    @Test
    fun `not worn means no step of the watch in the last 15 minutes`() {
        assertThat(KusiWatchSteps.notWorn(watch(0, 0, 0, 0, 0))).isTrue()
        assertThat(KusiWatchSteps.notWorn(watch(0, 0, 0, 400, 900))).isTrue()
        assertThat(KusiWatchSteps.notWorn(watch(0, 0, 1, 1, 1))).isFalse()
        assertThat(KusiWatchSteps.notWorn(watch(5, 0, 0, 5, 5))).isFalse()
        // never for the phone, which has its own guard
        assertThat(KusiWatchSteps.notWorn(phone(0, 0, 0, 0, 0))).isFalse()
    }

    @Test
    fun `automatic takes the watch only when it is fresh and worn`() {
        val walkingPhone = phone(300, 300, 300, 1500, 3000)
        val idlePhone = phone(0, 0, 0, 0, 0)
        val unworn = watch(0, 0, 0, 0, 0)
        val worn = watch(20, 10, 0, 40, 60)
        // zero steps of a watch never replace non-zero steps of the phone
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, unworn)).isSameInstanceAs(walkingPhone)
        // nor zero steps of the phone: then the phone's own guards decide
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, idlePhone, unworn)).isSameInstanceAs(idlePhone)
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, worn)).isSameInstanceAs(worn)
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, null)).isSameInstanceAs(walkingPhone)
    }

    @Test
    fun `phone and watch source are as in the port`() {
        val p = phone(1, 2, 3, 4, 5)
        val unworn = watch(0, 0, 0, 0, 0)
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_PHONE, p, unworn)).isSameInstanceAs(p)
        // watch only: the watch, and the not-worn guard switches the monitor off afterwards
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_WATCH, p, unworn)).isSameInstanceAs(unworn)
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_WATCH, p, null)).isNull()
    }

    @Test
    fun `minutes sending counts back to the first break longer than 10 minutes`() {
        assertThat(KusiWatchSteps.minutesSending(sendingFor(75), now)).isAtLeast(60)
        assertThat(KusiWatchSteps.minutesSending(sendingFor(20), now)).isEqualTo(20L)
        val withBreak = sendingFor(75).filterNot { (now - it.timestamp) in 25 * minute..40 * minute }
        assertThat(KusiWatchSteps.minutesSending(withBreak, now)).isLessThan(26)
        // a break of exactly 10 minutes is not a break
        val tenMinutes = listOf(record(0), record(10 * minute), record(20 * minute), record(30 * minute),
                                record(40 * minute), record(50 * minute), record(60 * minute), record(70 * minute))
        assertThat(KusiWatchSteps.minutesSending(tenMinutes, now)).isEqualTo(70L)
    }

    @Test
    fun `minutes sending is 0 without a fresh watch record`() {
        assertThat(KusiWatchSteps.minutesSending(emptyList(), now)).isEqualTo(0L)
        assertThat(KusiWatchSteps.minutesSending(listOf(record(11 * minute), record(20 * minute)), now)).isEqualTo(0L)
        assertThat(KusiWatchSteps.minutesSending((0..100).map { record(it * minute, PHONE_STEPS_DEVICE) }, now)).isEqualTo(0L)
        // a record from the future is not counted
        assertThat(KusiWatchSteps.minutesSending(listOf(record(-5 * minute)), now)).isEqualTo(0L)
    }

    @Test
    fun `the start-up guard needs a watch, less than an hour of sending and at most 200 steps`() = runTest {
        val twenty: suspend (Long, Long) -> List<SC> = { _, _ -> sendingFor(20) }
        val fiftyNine: suspend (Long, Long) -> List<SC> = { _, _ -> sendingFor(59) }
        val anHour: suspend (Long, Long) -> List<SC> = { _, _ -> sendingFor(75) }
        assertThat(KusiWatchSteps.startUpLog(watch(30, 0, 0, 30, 30), now, twenty))
            .isEqualTo("Activity monitor initialising for 40 more minutes (watch steps): inactivity detection disabled")
        assertThat(KusiWatchSteps.startUpLog(watch(30, 0, 0, 30, 200), now, fiftyNine)).isNotNull()
        assertThat(KusiWatchSteps.startUpLog(watch(30, 0, 0, 30, 201), now, twenty)).isNull()
        assertThat(KusiWatchSteps.startUpLog(watch(30, 0, 0, 30, 30), now, anHour)).isNull()
        assertThat(KusiWatchSteps.startUpLog(watch(30, 0, 0, 30, 30), now) { _, _ -> emptyList() }).isNotNull()
    }

    @Test
    fun `the watch records are read for the last 75 minutes, and only when they can matter`() = runTest {
        var asked: Pair<Long, Long>? = null
        val load: suspend (Long, Long) -> List<SC> = { from, to -> asked = from to to; sendingFor(30) }
        assertThat(KusiWatchSteps.startUpLog(phone(1, 1, 1, 1, 1), now, load)).isNull()
        assertThat(asked).isNull()
        assertThat(KusiWatchSteps.startUpLog(watch(300, 0, 0, 300, 300), now, load)).isNull()
        assertThat(asked).isNull()
        assertThat(KusiWatchSteps.startUpLog(watch(1, 1, 1, 1, 1), now, load)).isNotNull()
        assertThat(asked).isEqualTo((now - 75 * minute) to now)
    }
}
