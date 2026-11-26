package app.aaps.plugins.aps.kusi

import app.aaps.core.data.model.SC
import app.aaps.core.interfaces.automation.AutomationStateInterface
import app.aaps.core.interfaces.bgQualityCheck.BgQualityCheck
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.DoubleKey
import app.aaps.core.keys.IntKey
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.plugins.aps.openAPSAutoISF.GlucoseStatusCalculatorAutoIsf
import app.aaps.plugins.aps.openAPSAutoISF.MonitorSteps
import app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin
import app.aaps.plugins.aps.openAPSAutoISF.PHONE_STEPS_DEVICE
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_AUTOMATIC
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_PHONE
import app.aaps.plugins.aps.openAPSAutoISF.STEP_SOURCE_WATCH
import app.aaps.plugins.aps.openAPSAutoISF.watchSteps
import app.aaps.plugins.aps.openAPSSMB.PhoneMovementDetector
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn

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

    private fun record(ago: Long, device: String = "Galaxy Watch5 Pro", steps30: Int = 0, steps60: Int = 0, steps180: Int = 0, duration: Long = 5 * minute) =
        SC(duration = duration, timestamp = now - ago, steps5min = 0, steps10min = 0, steps15min = 0, steps30min = steps30,
           steps60min = steps60, steps180min = steps180, device = device, utcOffset = 0)

    /** A Wear OS watch sends every 40 seconds. */
    private fun sendingFor(minutes: Long): List<SC> = (0..minutes * 60 / 40).map { record(it * 40_000L) }

    /**
     * A Wear OS watch that has sent every 40 seconds for 75 minutes, and whose step listener was created
     * again [minutesAgo] minutes ago (watch app restarted; an even number, so a record falls on it): no break
     * in the records, but the windows start from 0. Before, the watch had counted a walk: 300 / 500 / 900
     * steps in 30 / 60 / 180 minutes.
     */
    private fun restarted(minutesAgo: Long): List<SC> = (0..75L * 60 / 40).map { i ->
        val ago = i * 40_000L
        if (ago <= minutesAgo * minute) record(ago, steps30 = 10, steps60 = 10, steps180 = 10)
        else record(ago, steps30 = 300, steps60 = 500, steps180 = 900)
    }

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
    fun `a watch restarted without a break in the records is not read as inactivity`() = runTest {
        // Wear OS sends again 40 seconds after the restart: the only sign is the windows starting from 0
        storedRecords(restarted(20))
        assertThat(plugin().ratioFor(watch(30, 0, 0, 30, 30))).isEqualTo(1.0)
        // an hour after the restart the windows are whole again
        storedRecords(restarted(70))
        assertThat(plugin().ratioFor(watch(30, 0, 0, 30, 30))).isWithin(1e-9).of(1.2)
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
        // The phone must count as carried, or its own guard ends the run before the start-up hook is reached.
        phoneMovedJustNow {
            // App started long ago (AppStart 0) and a phone without steps: the run reaches the inactivity
            // branch, so it went past the start-up hook, and that hook did not read the records.
            assertThat(plugin().ratioFor(phone(0, 0, 0, 0, 0))).isWithin(1e-9).of(1.2)
        }
        verify(persistenceLayer, never()).getStepsCountFromTimeToTime(any(), any())
    }

    /** Runs [block] while `PhoneMovementDetector.phoneMoved()` is true (its last movement is now). */
    private suspend fun phoneMovedJustNow(block: suspend () -> Unit) {
        val lastMovement = PhoneMovementDetector::class.java.getDeclaredField("lastUpdateTimestamp").apply { isAccessible = true }
        val before = lastMovement.getLong(null)
        lastMovement.setLong(null, System.currentTimeMillis())
        try {
            assertThat(PhoneMovementDetector.phoneMoved()).isTrue()
            block()
        } finally {
            lastMovement.setLong(null, before)
        }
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
        val anHour = sendingFor(75)
        // zero steps of a watch never replace non-zero steps of the phone
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, unworn, anHour, now)).isSameInstanceAs(walkingPhone)
        // nor zero steps of the phone: then the phone's own guards decide
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, idlePhone, unworn, anHour, now)).isSameInstanceAs(idlePhone)
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, worn, anHour, now)).isSameInstanceAs(worn)
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, null, anHour, now)).isSameInstanceAs(walkingPhone)
    }

    @Test
    fun `automatic takes the phone while the watch is in its first hour`() {
        val walkingPhone = phone(300, 300, 300, 1500, 3000)
        // more than 200 steps: the start-up guard would not stop it, but the windows lack the walk before the start
        val worn = watch(250, 0, 0, 250, 250)
        val logged = mutableListOf<String>()
        // after a break
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, worn, sendingFor(20), now, logged::add)).isSameInstanceAs(walkingPhone)
        assertThat(logged).containsExactly("KUSI: step source automatic: the watch has been counting for 20 of 60 minutes, the steps of the phone are used")
        // after a restart without a break
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, worn, restarted(20), now)).isSameInstanceAs(walkingPhone)
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, worn, restarted(58), now)).isSameInstanceAs(walkingPhone)
        // from the hour on, the watch
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, worn, restarted(60), now)).isSameInstanceAs(worn)
        // an unworn watch is passed over without a start-up line
        logged.clear()
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_AUTOMATIC, walkingPhone, watch(0, 0, 0, 0, 0), sendingFor(20), now, logged::add)).isSameInstanceAs(walkingPhone)
        assertThat(logged).isEmpty()
    }

    @Test
    fun `phone and watch source are as in the port`() {
        val p = phone(1, 2, 3, 4, 5)
        val unworn = watch(0, 0, 0, 0, 0)
        val worn = watch(250, 0, 0, 250, 250)
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_PHONE, p, unworn, emptyList(), now)).isSameInstanceAs(p)
        // watch only: the watch, and the not-worn and start-up guards of the activity monitor decide afterwards
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_WATCH, p, unworn, emptyList(), now)).isSameInstanceAs(unworn)
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_WATCH, p, worn, sendingFor(20), now)).isSameInstanceAs(worn)
        assertThat(KusiWatchSteps.choose(STEP_SOURCE_WATCH, p, null, emptyList(), now)).isNull()
    }

    // ----- through the hook in the private OpenAPSAutoISFPlugin.monitorSteps, which invoke() calls -----

    /** Calls the private suspend `monitorSteps()` of [this], the function that picks the steps of a loop run. */
    private suspend fun OpenAPSAutoISFPlugin.monitorStepsOfRun(): MonitorSteps? {
        val method = OpenAPSAutoISFPlugin::class.java.getDeclaredMethod("monitorSteps", Continuation::class.java).apply { isAccessible = true }
        return suspendCoroutineUninterceptedOrReturn<Any?> { continuation -> method.invoke(this, continuation) } as MonitorSteps?
    }

    /** Records of a worn watch with windows (the phone counts nothing in host tests). */
    private fun wornFor(minutes: Long): List<SC> = (0..minutes * 60 / 40).map { i ->
        SC(duration = 180 * minute, timestamp = now - i * 40_000L, steps5min = 40, steps10min = 60, steps15min = 80, steps30min = 120,
           steps60min = 150, steps180min = 400, device = "Galaxy Watch5 Pro", utcOffset = 0)
    }

    @Test
    fun `a loop run in automatic mode takes the phone while the watch is in its first hour`() = runTest {
        whenever(preferences.get(IntKey.ActivityMonitorStepSource)).thenReturn(STEP_SOURCE_AUTOMATIC)
        storedRecords(wornFor(20))
        assertThat(plugin().monitorStepsOfRun()!!.fromWatch).isFalse()
        storedRecords(wornFor(75))
        val steps = plugin().monitorStepsOfRun()!!
        assertThat(steps.fromWatch).isTrue()
        assertThat(steps.last60).isEqualTo(150)
    }

    @Test
    fun `a loop run in watch mode still takes a watch in its first hour, the activity monitor guards it`() = runTest {
        whenever(preferences.get(IntKey.ActivityMonitorStepSource)).thenReturn(STEP_SOURCE_WATCH)
        storedRecords(wornFor(20))
        assertThat(plugin().monitorStepsOfRun()!!.fromWatch).isTrue()
    }

    @Test
    fun `a loop run reads the step records of the last 75 minutes once`() = runTest {
        whenever(preferences.get(IntKey.ActivityMonitorStepSource)).thenReturn(STEP_SOURCE_AUTOMATIC)
        storedRecords(wornFor(75))
        plugin().monitorStepsOfRun()
        verify(persistenceLayer, times(1)).getStepsCountFromTimeToTime(any(), any())
        verify(persistenceLayer).getStepsCountFromTimeToTime(now - 75 * minute, now)
    }

    @Test
    fun `the steps of the watch are the same from 75 minutes of records as from 61`() {
        // A watch face that sends its day total: the windows are sums of the records, and an older record must not count.
        fun dayTotal(ago: Long, steps: Int) = SC(duration = 3 * minute, timestamp = now - ago, steps5min = steps, steps10min = 0, steps15min = 0,
                                                steps30min = 0, steps60min = 0, steps180min = 0, device = "Garmin", utcOffset = 0)
        val records = listOf(dayTotal(2 * minute, 10), dayTotal(40 * minute, 100), dayTotal(65 * minute, 1000), dayTotal(74 * minute, 1000))
        assertThat(watchSteps(records, now)).isEqualTo(watchSteps(records.filter { it.timestamp >= now - 61 * minute }, now))
        assertThat(watchSteps(records, now)!!.last60).isEqualTo(110)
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
    fun `minutes sending counts back to a counter reset when there is no break`() {
        assertThat(KusiWatchSteps.minutesSending(restarted(20), now)).isEqualTo(20L)
        assertThat(KusiWatchSteps.minutesSending(restarted(58), now)).isEqualTo(58L)
        assertThat(KusiWatchSteps.minutesSending(restarted(70), now)).isAtLeast(60)
        // windows that keep running give the whole run
        val running = (0..75L * 60 / 40).map { record(it * 40_000L, steps30 = 300, steps60 = 500, steps180 = 900) }
        assertThat(KusiWatchSteps.minutesSending(running, now)).isAtLeast(60)
        // a break that is newer than the reset wins
        val resetThenBreak = restarted(40).filterNot { (now - it.timestamp) in 15 * minute..30 * minute }
        assertThat(KusiWatchSteps.minutesSending(resetThenBreak, now)).isLessThan(16)
    }

    @Test
    fun `a counter reset is a newer window holding fewer steps than an older one it covers`() {
        val older = record(5 * minute, steps30 = 300, steps60 = 500, steps180 = 900)
        // the 30 minutes before lie inside the newer 60 minutes: fewer steps there is a reset
        assertThat(KusiWatchSteps.counterReset(older, record(4 * minute, steps30 = 10, steps60 = 299, steps180 = 900))).isTrue()
        assertThat(KusiWatchSteps.counterReset(older, record(4 * minute, steps30 = 10, steps60 = 300, steps180 = 900))).isFalse()
        // the 60 minutes before lie inside the newer 180 minutes
        assertThat(KusiWatchSteps.counterReset(older, record(4 * minute, steps30 = 0, steps60 = 300, steps180 = 499))).isTrue()
        // steps leaving the windows over time are no reset: 30 inside 60 holds only up to 25 minutes apart
        val walkLongAgo = record(30 * minute, steps30 = 300, steps60 = 300, steps180 = 300)
        assertThat(KusiWatchSteps.counterReset(walkLongAgo, record(0, steps30 = 0, steps60 = 0, steps180 = 300))).isFalse()
        // a watch whose older windows were empty lost nothing
        val idle = record(5 * minute)
        assertThat(KusiWatchSteps.counterReset(idle, record(4 * minute))).isFalse()
        // the walk of 30 to 60 minutes before the restart shows in 60 inside 180
        val walkedAnHourAgo = record(5 * minute, steps30 = 0, steps60 = 150, steps180 = 150)
        assertThat(KusiWatchSteps.counterReset(walkedAnHourAgo, record(4 * minute))).isTrue()
    }

    @Test
    fun `a counter reset is not concluded from windows a source does not fill`() {
        // a source that never fills the 180 minute window
        val no180 = record(5 * minute, steps30 = 0, steps60 = 150, steps180 = 0)
        assertThat(KusiWatchSteps.counterReset(no180, record(4 * minute, steps30 = 0, steps60 = 0, steps180 = 0))).isFalse()
        // nor the 60 minute window
        val no60 = record(5 * minute, steps30 = 100, steps60 = 0, steps180 = 0)
        assertThat(KusiWatchSteps.counterReset(no60, record(4 * minute, steps30 = 50, steps60 = 0, steps180 = 0))).isFalse()
        // a watch face that sends its day total stores steps5min only
        val dayTotal = SC(duration = 3 * minute, timestamp = now - 5 * minute, steps5min = 400, steps10min = 0, steps15min = 0,
                          steps30min = 0, steps60min = 0, steps180min = 0, device = "Garmin", utcOffset = 0)
        assertThat(KusiWatchSteps.counterReset(dayTotal, dayTotal.copy(timestamp = now, steps5min = 3))).isFalse()
        // another device, the same time or an older "newer" record
        val older = record(5 * minute, steps30 = 300, steps60 = 500, steps180 = 900)
        assertThat(KusiWatchSteps.counterReset(older, record(4 * minute, device = "Garmin"))).isFalse()
        assertThat(KusiWatchSteps.counterReset(older, record(5 * minute))).isFalse()
        assertThat(KusiWatchSteps.counterReset(older, record(6 * minute))).isFalse()
    }

    @Test
    fun `the longest record of a send time is the one compared`() {
        // An older Wear OS app fills only some windows in the shorter records of one send time (AAPS #5499).
        val before = listOf(
            record(5 * minute, steps30 = 0, steps60 = 0, steps180 = 0, duration = 5 * minute),
            record(5 * minute, steps30 = 300, steps60 = 500, steps180 = 900, duration = 180 * minute)
        )
        val after = listOf(
            record(0, steps30 = 0, steps60 = 0, steps180 = 0, duration = 5 * minute),
            record(0, steps30 = 300, steps60 = 500, steps180 = 900, duration = 180 * minute)
        )
        assertThat(KusiWatchSteps.minutesSending(before + after, now)).isEqualTo(5L)
        // and with the longest record of the newer time empty, the reset is seen
        val afterReset = listOf(record(0, duration = 180 * minute))
        assertThat(KusiWatchSteps.minutesSending(before + afterReset, now)).isEqualTo(0L)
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
