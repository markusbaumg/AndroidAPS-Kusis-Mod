package app.aaps.kusi.calmhome.host

import app.aaps.core.interfaces.aps.APSResult
import app.aaps.core.interfaces.aps.AutoIsfFactors
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.aps.RT
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * GlanceSheetTest's source half (design §10 step 4): the Glance values are read from `Loop.lastRun` (the request's
 * raw RT and the result after the constraints), never recomputed: ISF = the run's variable_sens, the AutoISF factor =
 * the run's finalIsf.
 */
class GlanceReaderTest {

    private fun run(rt: RT?, constrained: APSResult? = null, at: Long = 1_000L): Loop.LastRun {
        val request = mock<APSResult>()
        whenever(request.rawData()).thenReturn(rt ?: Any())
        whenever(request.targetBG).thenReturn(99.0)
        whenever(request.carbsReq).thenReturn(0)
        return Loop.LastRun().apply {
            this.request = request
            this.constraintsProcessed = constrained
            this.lastAPSRun = at
        }
    }

    @Test
    fun `ISF and the AutoISF factor come from the last run's own result`() {
        val rt = RT(
            runningDynamicIsf = false, eventualBG = 122.0, targetBG = 99.0, variable_sens = 43.2, sensitivityRatio = 0.95,
            autoIsf = AutoIsfFactors(acceIsf = 1.0, bgIsf = 1.12, ppIsf = 1.0, duraIsf = 1.0, finalIsf = 1.12, smbOn = true)
        )
        val g = GlanceReader.of(run(rt, at = 42L))
        assertThat(g.runAt).isEqualTo(42L)
        assertThat(g.isfMgdl).isEqualTo(43.2)
        assertThat(g.autoIsf?.finalFactor).isEqualTo(1.12)
        assertThat(g.autoIsf?.bg).isEqualTo(1.12)
        assertThat(g.autoIsf?.smbOn).isTrue()
        assertThat(g.eventualMgdl).isEqualTo(122.0)
        assertThat(g.targetMgdl).isEqualTo(99.0)
        assertThat(g.autosensRatio).isEqualTo(0.95)
    }

    @Test
    fun `what the run asked for is the result after the constraints`() {
        val done = mock<APSResult>()
        whenever(done.isTempBasalRequested).thenReturn(true)
        whenever(done.usePercent).thenReturn(false)
        whenever(done.rate).thenReturn(0.85)
        whenever(done.duration).thenReturn(30)
        whenever(done.smb).thenReturn(0.2)
        whenever(done.carbsReq).thenReturn(0)
        val g = GlanceReader.of(run(RT(runningDynamicIsf = false), done))
        assertThat(g.tbrRate).isEqualTo(0.85)
        assertThat(g.tbrMinutes).isEqualTo(30)
        assertThat(g.smbU).isEqualTo(0.2)
        assertThat(g.carbsReq).isNull()
    }

    @Test
    fun `no temp basal asked, no SMB, no AutoISF - nothing invented`() {
        val done = mock<APSResult>()
        whenever(done.isTempBasalRequested).thenReturn(false)
        whenever(done.smb).thenReturn(0.0)
        whenever(done.carbsReq).thenReturn(0)
        val g = GlanceReader.of(run(RT(runningDynamicIsf = false), done))
        assertThat(g.tbrRate).isNull()
        assertThat(g.tbrMinutes).isNull()
        assertThat(g.smbU).isNull()
        assertThat(g.autoIsf).isNull()
    }

    @Test
    fun `a run without a request has only its time`() {
        val g = GlanceReader.of(Loop.LastRun().apply { lastAPSRun = 7L })
        assertThat(g.runAt).isEqualTo(7L)
        assertThat(g.isfMgdl).isNull()
        assertThat(g.eventualMgdl).isNull()
    }
}
