package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.calmhome.model.Note
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * MC3 (ENGINEERING_PLAN §7.5): a pen record is exempt only from the five "the pump cannot deliver" locks; every other
 * lock applies to it exactly as to a pump bolus. Grid parity with the stock availability.
 */
class PenLocksTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun input(
        bg: Double = 128.0,
        mode: RM.Mode? = RM.Mode.CLOSED_LOOP,
        pumpInitialized: Boolean = true,
        pumpSuspended: Boolean = false,
        patchPump: Boolean = true,
        podFault: Boolean = false,
        bolusInQueue: Boolean = false,
        lastBolusAgeSec: Long = 42 * 60,
        insulinAllowed: Boolean = true,
        appInitialized: Boolean = true
    ) = CalmInput(
        now = now, aps = true, bgMgdl = bg, bgTimestamp = now - min, trend = TrendArrow.FLAT, mode = mode, pumpSuspended = pumpSuspended,
        lastLoopRun = now - min, appInitialized = appInitialized, pumpInitialized = pumpInitialized, bolusInQueue = bolusInQueue,
        lastBolus = LastBolus(1.0, now - lastBolusAgeSec * 1000), insulinAllowed = insulinAllowed, patchPump = patchPump,
        notes = if (podFault) listOf(Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, "x", now)) else emptyList()
    )

    private fun both(i: CalmInput) = CalmStateMapper.map(i).let { it.insulin to it.flow.penAvailability }

    @Test
    fun `the five pump-only locks do not lock a pen record`() {
        listOf(
            input(podFault = true) to InsulinLock.POD_FAULT,
            input(pumpSuspended = true) to InsulinLock.POD_SUSPENDED,
            input(mode = RM.Mode.DISCONNECTED_PUMP) to InsulinLock.DISCONNECTED,
            input(pumpInitialized = false) to InsulinLock.NO_POD,
            input(pumpInitialized = false, patchPump = false) to InsulinLock.PUMP_NOT_READY
        ).forEach { (i, lock) ->
            val (pump, pen) = both(i)
            assertThat(pump).isEqualTo(InsulinAvailability.Locked(lock))
            assertThat(pen).isNotInstanceOf(InsulinAvailability.Locked::class.java)
        }
    }

    @Test
    fun `every other lock applies to the pen exactly as to the pump`() {
        listOf(
            input(bolusInQueue = true),
            input(lastBolusAgeSec = 20),
            input(insulinAllowed = false),
            input(appInitialized = false),
            input(mode = RM.Mode.SUPER_BOLUS),
            input(mode = RM.Mode.SUSPENDED_BY_DST),
        ).forEach { i ->
            val (pump, pen) = both(i)
            assertThat(pump).isInstanceOf(InsulinAvailability.Locked::class.java)
            assertThat(pen).isInstanceOf(InsulinAvailability.Locked::class.java)
            assertThat((pen as InsulinAvailability.Locked).reason).isNotIn(PenLocks.PUMP_ONLY)
        }
    }

    @Test
    fun `a low locks neither the pump nor the pen (owner, 30 Nov 2026), a pod fault in a low still locks the pump`() {
        listOf(60.0, 50.0).forEach { bg ->
            val (pump, pen) = both(input(bg = bg))
            assertThat(pump).isNotInstanceOf(InsulinAvailability.Locked::class.java)
            assertThat(pen).isNotInstanceOf(InsulinAvailability.Locked::class.java)
        }
        val (pump, pen) = both(input(podFault = true, bg = 60.0))
        assertThat(pump).isEqualTo(InsulinAvailability.Locked(InsulinLock.POD_FAULT))
        assertThat(pen).isNotInstanceOf(InsulinAvailability.Locked::class.java)
    }

    @Test
    fun `grid - the pen is never looser except for the pump-only locks`() {
        for (bg in listOf(60.0, 128.0)) for (fault in listOf(false, true)) for (susp in listOf(false, true)) for (init in listOf(false, true))
            for (queue in listOf(false, true)) for (recent in listOf(20L, 42 * 60L)) {
                val (pump, pen) = both(input(bg = bg, podFault = fault, pumpSuspended = susp, pumpInitialized = init, bolusInQueue = queue, lastBolusAgeSec = recent))
                val pumpLock = (pump as? InsulinAvailability.Locked)?.reason
                if (pumpLock != null && pumpLock !in PenLocks.PUMP_ONLY) assertThat(pen).isInstanceOf(InsulinAvailability.Locked::class.java)
                (pen as? InsulinAvailability.Locked)?.let { assertThat(it.reason).isNotIn(PenLocks.PUMP_ONLY) }
            }
    }

}
