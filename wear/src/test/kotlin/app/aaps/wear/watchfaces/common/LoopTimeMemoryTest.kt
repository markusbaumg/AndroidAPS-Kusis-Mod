package app.aaps.wear.watchfaces.common

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.wear.watchfaces.common.FaceState.LoopHealth
import app.aaps.wear.watchfaces.common.FaceState.LoopMode
import app.aaps.wear.watchfaces.common.FaceState.LoopRun
import app.aaps.wear.watchfaces.orbit.OrbitFaceLogic
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The loop time of the kusi faces with the stock 4.x phone, which sends openApsStatus = the enact time on a loop run
 * that changed something and -1 on every run that changed nothing (LoopPlugin resets lastTBREnact to 0 at the start of
 * each run; DataHandlerMobile sends 0 as -1). The family helpers Halo and Glass use ([FaceState.loopHealth]) and
 * Orbit's own ([OrbitFaceLogic.loopHealth], [OrbitFaceLogic.loopBall]) must age a stalled loop to WARN / BAD and never
 * fall back to the grey "never looped" state once a valid time was seen.
 */
class LoopTimeMemoryTest {

    private val min = 60_000L
    private val t0 = 1_800_000_000_000L
    private val labels = OrbitFaceLogic.Labels()

    private fun status(openApsStatus: Long) = EventData.Status(
        dataset = 0, externalStatus = "", iobSum = "1,25", iobDetail = "", cob = "0g", currentBasal = "0,85 U/h", battery = "78",
        rigBattery = "", openApsStatus = openApsStatus, bgi = "", batteryLevel = 1, tempTarget = "", tempTargetLevel = 0,
        reservoirString = "142U", reservoir = 142.0, reservoirLevel = 0
    )

    private fun memory(prefs: MutableMap<String, Long> = mutableMapOf()) =
        LoopTimeMemory({ prefs[LoopTimeMemory.KEY] ?: 0L }, { prefs[LoopTimeMemory.KEY] = it })

    /** Halo and Glass: the family loop health of the remembered time (4.x: no real run time, legacy limits). */
    private fun family(m: LoopTimeMemory, now: Long, mode: LoopMode = LoopMode.CLOSED) =
        FaceState.loopHealth(FaceState.loopAgeMinutes(m.time, now), LoopRun.RUNNING, mode, realRun = false)

    private fun orbit(m: LoopTimeMemory, now: Long, mode: LoopMode = LoopMode.CLOSED) =
        OrbitFaceLogic.loopHealth(FaceState.loopAgeMinutes(m.time, now), realRun = false, mode = mode)

    private fun orbitBall(m: LoopTimeMemory, now: Long, mode: LoopMode = LoopMode.CLOSED) =
        OrbitFaceLogic.loopBall(m.time, "", "1,25", now, labels, mode, realRun = false)

    @Test fun `an enact then minus one statuses age to warn and bad and never to never`() {
        val m = memory()
        m.onReceived(LoopRunTime.of(status(t0))) // a run that enacted a temp basal or SMB
        for (minute in 0..40) {
            val now = t0 + minute * min
            // runs at +5 and +10 change nothing (-1); then the loop stops, and the phone keeps sending its last -1 with
            // every new BG (lastRun stays as the run at +10 left it)
            if (minute > 0 && minute % 5 == 0) m.onReceived(LoopRunTime.of(status(-1L)))
            val expected = when {
                minute < FaceState.LEGACY_LOOP_WARN_MIN -> LoopHealth.OK
                minute < FaceState.LEGACY_LOOP_BAD_MIN  -> LoopHealth.WARN
                else                                    -> LoopHealth.BAD
            }
            assertThat(family(m, now)).isEqualTo(expected)
            assertThat(orbit(m, now).name).isEqualTo(expected.name)
            val ring = orbitBall(m, now).ring
            assertThat(ring).isEqualTo(
                when (expected) {
                    LoopHealth.OK   -> OrbitFaceLogic.Ring.GREEN
                    LoopHealth.WARN -> OrbitFaceLogic.Ring.AMBER
                    else            -> OrbitFaceLogic.Ring.RED
                }
            )
            assertThat(family(m, now)).isNotEqualTo(LoopHealth.NEVER)
        }
        assertThat(m.time).isEqualTo(t0)
    }

    @Test fun `a new enact after minus one statuses is ok at once`() {
        val m = memory()
        m.onReceived(t0)
        m.onReceived(-1L)
        assertThat(family(m, t0 + 25 * min)).isEqualTo(LoopHealth.BAD)
        assertThat(m.onReceived(t0 + 25 * min)).isTrue()
        assertThat(family(m, t0 + 26 * min)).isEqualTo(LoopHealth.OK)
        assertThat(orbitBall(m, t0 + 26 * min).ring).isEqualTo(OrbitFaceLogic.Ring.GREEN)
    }

    @Test fun `the remembered time survives the face being recreated`() {
        val prefs = mutableMapOf<String, Long>()
        memory(prefs).onReceived(t0)
        val recreated = memory(prefs)
        recreated.onReceived(-1L)
        assertThat(recreated.time).isEqualTo(t0)
        assertThat(family(recreated, t0 + 21 * min)).isEqualTo(LoopHealth.BAD)
        assertThat(orbit(recreated, t0 + 21 * min)).isEqualTo(OrbitFaceLogic.LoopHealth.BAD)
    }

    @Test fun `only minus one ever received stays never and stores nothing`() {
        val m = LoopTimeMemory({ 0L }, { error("must not store") })
        repeat(5) { assertThat(m.onReceived(LoopRunTime.of(status(-1L)))).isFalse() }
        assertThat(family(m, t0)).isEqualTo(LoopHealth.NEVER)
        assertThat(orbit(m, t0)).isEqualTo(OrbitFaceLogic.LoopHealth.NEVER)
        assertThat(orbitBall(m, t0).ring).isEqualTo(OrbitFaceLogic.Ring.DIM)
    }

    @Test fun `in open loop the growing enact age is no alarm`() {
        // open loop: the phone enacts nothing by itself, so every status after the last enact carries -1
        val m = memory()
        m.onReceived(t0)
        for (minute in listOf(5, 13, 20, 45, 120)) {
            m.onReceived(-1L)
            val now = t0 + minute * min
            assertThat(family(m, now, LoopMode.OPEN)).isEqualTo(LoopHealth.OPEN)
            // Orbit: no "Loop 23′" in the status slot (loopBad), the LOOP disc says "Offen"
            assertThat(orbit(m, now, LoopMode.OPEN)).isEqualTo(OrbitFaceLogic.LoopHealth.OK)
            assertThat(orbitBall(m, now, LoopMode.OPEN).value).isEqualTo(labels.loopOpen)
        }
        // never looped stays grey in open loop too
        assertThat(orbit(memory(), t0, LoopMode.OPEN)).isEqualTo(OrbitFaceLogic.LoopHealth.NEVER)
    }

    @Test fun `orbit keeps its closed loop limits outside open loop`() {
        for (mode in listOf(LoopMode.CLOSED, LoopMode.LGS, LoopMode.UNKNOWN)) {
            assertThat(OrbitFaceLogic.loopHealth(12L, realRun = false, mode = mode)).isEqualTo(OrbitFaceLogic.LoopHealth.OK)
            assertThat(OrbitFaceLogic.loopHealth(13L, realRun = false, mode = mode)).isEqualTo(OrbitFaceLogic.LoopHealth.WARN)
            assertThat(OrbitFaceLogic.loopHealth(20L, realRun = false, mode = mode)).isEqualTo(OrbitFaceLogic.LoopHealth.BAD)
            assertThat(OrbitFaceLogic.loopHealth(null, realRun = false, mode = mode)).isEqualTo(OrbitFaceLogic.LoopHealth.NEVER)
        }
    }

    @Test fun `a valid time always replaces the remembered one`() {
        assertThat(LoopTimeMemory.remembered(-1L, t0)).isEqualTo(t0)
        assertThat(LoopTimeMemory.remembered(0L, t0)).isEqualTo(t0)
        assertThat(LoopTimeMemory.remembered(-1L, -1L)).isEqualTo(0L)
        assertThat(LoopTimeMemory.remembered(t0 - min, t0)).isEqualTo(t0 - min)
    }
}
