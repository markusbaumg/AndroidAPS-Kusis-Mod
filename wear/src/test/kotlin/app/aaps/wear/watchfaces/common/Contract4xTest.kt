package app.aaps.wear.watchfaces.common

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.LoopStatusData.LoopMode
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** KUSI: watch faces. The faces on the stock 4.x phone-watch contract (Status.loopMode, no lastLoopRunAt). */
class Contract4xTest {

    @Test
    fun `the three running modes keep their face mode`() {
        assertThat(Contract4x.loopMode(LoopMode.CLOSED)).isEqualTo(FaceState.LoopMode.CLOSED)
        assertThat(Contract4x.loopMode(LoopMode.OPEN)).isEqualTo(FaceState.LoopMode.OPEN)
        assertThat(Contract4x.loopMode(LoopMode.LGS)).isEqualTo(FaceState.LoopMode.LGS)
    }

    @Test
    fun `every other running mode is UNKNOWN (the off state comes from externalStatus)`() {
        val others = LoopMode.entries - setOf(LoopMode.CLOSED, LoopMode.OPEN, LoopMode.LGS)
        assertThat(others).isNotEmpty()
        others.forEach { assertThat(Contract4x.loopMode(it)).isEqualTo(FaceState.LoopMode.UNKNOWN) }
    }

    @Test
    fun `an older sender without loopMode decodes to UNKNOWN`() {
        assertThat(Contract4x.loopMode(status().loopMode)).isEqualTo(FaceState.LoopMode.UNKNOWN)
    }

    @Test
    fun `the stock status has no loop run time, so the faces fall back to openApsStatus`() {
        val s = status(openApsStatus = 123_000L)
        assertThat(s.lastLoopRunAt).isEqualTo(0L)
        assertThat(LoopRunTime.of(s)).isEqualTo(123_000L)
        assertThat(FaceState.loopTime(s.lastLoopRunAt, s.openApsStatus)).isEqualTo(FaceState.LoopTime(123_000L, false))
    }

    private fun status(openApsStatus: Long = -1L) = EventData.Status(
        dataset = 0, externalStatus = "", iobSum = "0.00", iobDetail = "", cob = "0g", currentBasal = "",
        battery = "80", rigBattery = "", openApsStatus = openApsStatus, bgi = "", batteryLevel = 1, tempTarget = "",
        tempTargetLevel = 0, reservoirString = "", reservoir = 0.0, reservoirLevel = 0
    )
}
