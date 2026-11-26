package app.aaps.wear.watchfaces.common

import app.aaps.core.interfaces.rx.weardata.EventData
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class LoopRunTimeTest {

    private fun status(openApsStatus: Long) = EventData.Status(
        dataset = 0, externalStatus = "ok", iobSum = "1.00", iobDetail = "", cob = "", currentBasal = "", battery = "80",
        rigBattery = "", openApsStatus = openApsStatus, bgi = "", batteryLevel = 1, tempTarget = "", tempTargetLevel = 0,
        reservoirString = "", reservoir = 0.0, reservoirLevel = 0
    )

    // The rule itself (a real loop run time wins over the last enact) is kept for a contract that carries one.
    @Test fun realRunTimeWinsOverEnact() {
        assertThat(LoopRunTime.of(lastLoopRunAt = 9_000L, openApsStatus = 1_000L)).isEqualTo(9_000L)
    }

    @Test fun realRunTimeWinsWhenNoEnact() {
        assertThat(LoopRunTime.of(lastLoopRunAt = 9_000L, openApsStatus = -1L)).isEqualTo(9_000L)
    }

    // AAPS 4.x stock contract: Status has no loop run time, so every status takes the documented fallback.
    @Test fun stock4xStatusHasNoLoopRunTime() {
        assertThat(status(openApsStatus = 1_000L).lastLoopRunAt).isEqualTo(0L)
    }

    @Test fun stock4xStatusFallsBackToOpenApsStatus() {
        assertThat(LoopRunTime.of(status(openApsStatus = 1_000L))).isEqualTo(1_000L)
        assertThat(LoopRunTime.of(status(openApsStatus = -1L))).isEqualTo(-1L)
    }

    @Test fun loopAgeOnAllFacesUsesTheFallbackTime() {
        val now = 20 * 60_000L
        val t = LoopRunTime.of(status(openApsStatus = now - 2 * 60_000L))
        assertThat(app.aaps.wear.watchfaces.halo.HaloFaceLogic.loopAgeMinutes(t, now)).isEqualTo(2L)
        assertThat(app.aaps.wear.watchfaces.glass.GlassFaceLogic.loopAgeMinutes(t, now)).isEqualTo(2L)
        assertThat(app.aaps.wear.watchfaces.orbit.OrbitFaceLogic.loopAgeMinutes(t, now)).isEqualTo(2L)
    }
}
