package app.aaps.wear.watchfaces.common

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.preference.PreferenceManager
import app.aaps.core.interfaces.rx.bus.RxBus
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.LoopStatusData
import app.aaps.core.interfaces.sharedPreferences.SP
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.shared.impl.sharedPreferences.SPImpl
import app.aaps.wear.AAPSLoggerTest
import app.aaps.wear.data.ComplicationData
import app.aaps.wear.watchfaces.HaloWatchface
import app.aaps.wear.watchfaces.common.FaceState.LoopHealth
import app.aaps.wear.watchfaces.glass.GlassWatchface
import app.aaps.wear.watchfaces.orbit.OrbitFaceLogic
import app.aaps.wear.watchfaces.orbit.OrbitWatchface
import app.aaps.wear.watchfaces.utils.SimpleUi
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The loop display of the REAL Halo, Glass and Orbit faces with the input a phone without Status.lastLoopRunAt sends
 * (and the kusi phone before its first loop run, see [realRunSequence] for the run time): openApsStatus =
 * the enact time after a loop run that changed something, -1 after every run that changed nothing (and on every later
 * status when the loop then stops). Each face must keep the last valid time: OK while the loop runs, WARN from 13′,
 * BAD (red, "Loop 20′" in the status slot) from 20′ after the last enact, and never the grey "never looped" state once
 * a valid time was seen, also after the face is recreated.
 */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = Application::class, qualifiers = "de-rDE-w225dp-h225dp-round-xhdpi")
class KusiLoopAgeFaceTest {

    private val min = 60_000L
    private lateinit var sp: SP
    private val context: Context get() = RuntimeEnvironment.getApplication()

    /** Start of the sequence, in the past of the real clock so every step is too (bolus guard, reachability). */
    private val t0 = System.currentTimeMillis() - 60 * min

    @Before fun setUp() {
        PhoneReachability.offlineAnswer = true
        val shared = PreferenceManager.getDefaultSharedPreferences(context)
        shared.edit().clear().commit()
        sp = SPImpl(shared, context)
    }

    @After fun tearDown() {
        PhoneReachability.offlineAnswer = null
    }

    /** What a face shows of the loop: the health in family terms and whether the status slot names the stalled loop. */
    private data class Shown(val health: LoopHealth, val loopWarning: Boolean)

    private interface Face {
        fun receive(d: ComplicationData)
        fun shown(now: Long): Shown
    }

    private fun preferences(): Preferences = mock { on { get(any<BooleanKey>()) } doReturn true }

    private fun frame(face: KusiWatchFace, now: Long) {
        val bmp = Bitmap.createBitmap(450, 450, Bitmap.Config.ARGB_8888)
        face.renderOffline(Canvas(bmp), ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault()), now, false, lowBit = false, burnIn = false, is24h = true)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun halo(): Face = object : Face {
        val wf = Robolectric.buildService(HaloWatchface::class.java).get().also {
            it.sp = sp
            it.preferences = preferences()
            it.aapsLogger = AAPSLoggerTest()
            it.rxBus = mock<RxBus>()
        }

        override fun receive(d: ComplicationData) {
            wf.prepareOffline(d).onReachAnswer(true)
        }

        override fun shown(now: Long): Shown {
            val (health, _, owner) = wf.loopOffline(now)
            return Shown(health, owner == FaceState.Warning.LOOP_BAD)
        }
    }

    private fun glass(): Face = object : Face {
        val wf = Robolectric.buildService(GlassWatchface::class.java).get().also {
            it.sp = sp
            it.preferences = preferences()
            it.aapsLogger = AAPSLoggerTest()
            it.rxBus = mock<RxBus>()
            it.simpleUi = SimpleUi(context, sp, mock<DateUtil>())
        }
        var first = true

        override fun receive(d: ComplicationData) {
            wf.prepareOffline(d).onReachAnswer(true)
            if (first) frame(wf, d.lastUpdateTimestamp).also { first = false }
        }

        override fun shown(now: Long): Shown {
            val (health, _, owner) = wf.loopOffline(now)
            return Shown(health, owner == FaceState.Warning.LOOP_BAD)
        }
    }

    private fun orbit(): Face = object : Face {
        val wf = Robolectric.buildService(OrbitWatchface::class.java).get().also {
            it.sp = sp
            it.preferences = preferences()
            it.aapsLogger = AAPSLoggerTest()
            it.rxBus = mock<RxBus>()
            it.simpleUi = SimpleUi(context, sp, mock<DateUtil>())
        }
        var first = true
        val labels = OrbitFaceLogic.Labels()

        override fun receive(d: ComplicationData) {
            wf.prepareOffline(d).onReachAnswer(true)
            if (first) frame(wf, d.lastUpdateTimestamp).also { first = false }
        }

        override fun shown(now: Long): Shown {
            val (ball, slot) = wf.loopOffline(now)
            assertThat(ball).isNotNull()
            val health = when {
                ball!!.pause                         -> LoopHealth.OFF
                ball.value == labels.loopOpen        -> LoopHealth.OPEN
                ball.ring == OrbitFaceLogic.Ring.DIM -> LoopHealth.NEVER
                ball.ring == OrbitFaceLogic.Ring.GREEN -> LoopHealth.OK
                ball.ring == OrbitFaceLogic.Ring.AMBER -> LoopHealth.WARN
                ball.ring == OrbitFaceLogic.Ring.RED   -> LoopHealth.BAD
                else                                 -> error("unexpected LOOP disc $ball")
            }
            return Shown(health, slot?.rank == FaceState.Warning.LOOP_BAD.rank)
        }
    }

    /** What the phone sends at [at]: a fresh BG (1′ old) and openApsStatus as the 4.x phone fills it. */
    private fun data(
        at: Long, openApsStatus: Long, mode: LoopStatusData.LoopMode = LoopStatusData.LoopMode.CLOSED, external: String = "",
        lastLoopRunAt: Long = 0L
    ): ComplicationData {
        val bg = EventData.SingleBg(
            dataset = 0, timeStamp = at - min, sgvString = "6,4", glucoseUnits = "mmol", slopeArrow = "→", delta = "+0,1",
            deltaDetailed = "+0,1", avgDelta = "+0,1", avgDeltaDetailed = "+0,1", sgvLevel = 0, sgv = 115.0, high = 180.0, low = 70.0,
            color = 0, deltaMgdl = 1.8, avgDeltaMgdl = 1.8
        )
        val st = EventData.Status(
            dataset = 0, externalStatus = external, iobSum = "1,25", iobDetail = "", cob = "0g", currentBasal = "0,85 U/h", battery = "78",
            rigBattery = "", openApsStatus = openApsStatus, bgi = "", batteryLevel = 1, patientName = "", tempTarget = "",
            tempTargetLevel = 0, reservoirString = "142U", reservoir = 142.0, reservoirLevel = 0, loopMode = mode,
            lastLoopRunAt = lastLoopRunAt
        )
        return ComplicationData(bgData = bg, statusData = st, lastUpdateTimestamp = at)
    }

    private fun at(minute: Int) = t0 + minute * min

    /** Enact at t0, runs that change nothing at +5 and +10, the loop stops, the face is recreated, the loop recovers. */
    private fun stallSequence(make: () -> Face) {
        val face = make()
        face.receive(data(at(0), openApsStatus = at(0)))
        assertThat(face.shown(at(1))).isEqualTo(Shown(LoopHealth.OK, false))
        for (minute in 2..30) {
            // every 5′ a new BG and status; the runs at +5 and +10 change nothing, then the loop stops and the phone keeps
            // sending the -1 its last run left
            if (minute % 5 == 0) face.receive(data(at(minute), openApsStatus = -1L))
            val expected = when {
                minute < 13 -> Shown(LoopHealth.OK, false)
                minute < 20 -> Shown(LoopHealth.WARN, false)
                else        -> Shown(LoopHealth.BAD, true)
            }
            assertThat(face.shown(at(minute))).isEqualTo(expected)
        }
        // the face is recreated (system, watch reboot): the persisted time keeps it red, not grey
        val recreated = make()
        recreated.receive(data(at(31), openApsStatus = -1L))
        assertThat(recreated.shown(at(31))).isEqualTo(Shown(LoopHealth.BAD, true))
        // the loop runs again and enacts: OK at once
        recreated.receive(data(at(32), openApsStatus = at(32)))
        assertThat(recreated.shown(at(33))).isEqualTo(Shown(LoopHealth.OK, false))
    }

    /**
     * KUSI: wear loop run time. The kusi phone sends the time of every loop run (Status.lastLoopRunAt), also of the
     * runs that change nothing (openApsStatus -1). A running loop stays OK however long nothing is enacted, and a
     * stalled one ages with the real-run limits: WARN from 6′, BAD from 15′ after the last run.
     */
    private fun realRunSequence(make: () -> Face) {
        val face = make()
        // runs every 5′ that change nothing, for 30′: the legacy enact time would be WARN from 13′
        face.receive(data(at(0), openApsStatus = at(0), lastLoopRunAt = at(0)))
        for (minute in 1..30) {
            if (minute % 5 == 0) face.receive(data(at(minute), openApsStatus = -1L, lastLoopRunAt = at(minute)))
            assertThat(face.shown(at(minute))).isEqualTo(Shown(LoopHealth.OK, false))
        }
        // the loop stops after the run at +30; the phone keeps sending that run's time
        for (minute in 31..50) {
            if (minute % 5 == 0) face.receive(data(at(minute), openApsStatus = -1L, lastLoopRunAt = at(30)))
            val expected = when {
                minute < 36 -> Shown(LoopHealth.OK, false)
                minute < 45 -> Shown(LoopHealth.WARN, false)
                else        -> Shown(LoopHealth.BAD, true)
            }
            assertThat(face.shown(at(minute))).isEqualTo(expected)
        }
    }

    /** Open loop: the phone enacts nothing by itself, so every status carries -1; the growing age is no alarm. */
    private fun openLoop(make: () -> Face) {
        val face = make()
        val open = LoopStatusData.LoopMode.OPEN
        face.receive(data(at(0), openApsStatus = at(0), mode = open))
        for (minute in listOf(5, 15, 25, 40)) {
            face.receive(data(at(minute), openApsStatus = -1L, mode = open))
            assertThat(face.shown(at(minute))).isEqualTo(Shown(LoopHealth.OPEN, false))
        }
    }

    /** Only -1 ever received (fresh watch, phone app restarted and not enacted yet): grey "never", not red. */
    private fun neverSeen(make: () -> Face) {
        val face = make()
        face.receive(data(at(0), openApsStatus = -1L))
        assertThat(face.shown(at(25))).isEqualTo(Shown(LoopHealth.NEVER, false))
    }

    /** The loop disabled on the phone: "off" from the status text, whatever the age. */
    private fun loopOff(make: () -> Face) {
        val face = make()
        face.receive(data(at(0), openApsStatus = at(0)))
        face.receive(data(at(25), openApsStatus = -1L, external = "Loop deaktiviert\n"))
        assertThat(face.shown(at(25)).health).isEqualTo(LoopHealth.OFF)
    }

    @Test fun haloAgesAStalledLoopToRed() = stallSequence(::halo)
    @Test fun glassAgesAStalledLoopToRed() = stallSequence(::glass)
    @Test fun orbitAgesAStalledLoopToRed() = stallSequence(::orbit)

    @Test fun haloUsesTheRealLoopRunTime() = realRunSequence(::halo)
    @Test fun glassUsesTheRealLoopRunTime() = realRunSequence(::glass)
    @Test fun orbitUsesTheRealLoopRunTime() = realRunSequence(::orbit)

    @Test fun haloOpenLoopIsNoAlarm() = openLoop(::halo)
    @Test fun glassOpenLoopIsNoAlarm() = openLoop(::glass)
    @Test fun orbitOpenLoopIsNoAlarm() = openLoop(::orbit)

    @Test fun haloNeverLoopedStaysGrey() = neverSeen(::halo)
    @Test fun glassNeverLoopedStaysGrey() = neverSeen(::glass)
    @Test fun orbitNeverLoopedStaysGrey() = neverSeen(::orbit)

    @Test fun haloLoopOff() = loopOff(::halo)
    @Test fun glassLoopOff() = loopOff(::glass)
    @Test fun orbitLoopOff() = loopOff(::orbit)
}
