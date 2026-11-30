package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.widget.WidgetLogic
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The red low line (owner, 30 Nov 2026: a low warns, it never locks) says only what is true: which glucose it names, and
 * on a pump confirm whether the parked amount counted the low (build panel M2, dosing re-check N1). Words only.
 */
class FlowLowWarningTest {

    private val low = WidgetLogic.LOW_MGDL - 5.0
    private val inRange = 133.0

    @Test
    fun `the sensor's LOW and URGENT LOW warn, a fingerstick decides alone`() {
        assertThat(FlowLowWarning.source(GlucoseRange.LOW, null)).isEqualTo(FlowLowWarning.Source.SENSOR)
        assertThat(FlowLowWarning.source(GlucoseRange.URGENT_LOW, null)).isEqualTo(FlowLowWarning.Source.SENSOR)
        assertThat(FlowLowWarning.source(GlucoseRange.IN_RANGE, null)).isNull()
        assertThat(FlowLowWarning.source(GlucoseRange.IN_RANGE, low)).isEqualTo(FlowLowWarning.Source.FINGERSTICK)
        assertThat(FlowLowWarning.source(GlucoseRange.LOW, inRange)).isNull()
    }

    @Test
    fun `M2 - counted only when the prepared glucose was itself low`() {
        assertThat(FlowLowWarning.confirmBody(FlowIntent.Wizard(GlucoseSource.SENSOR, 2.0, 45, bgMgdl = low), null))
            .isEqualTo(FlowLowWarning.ConfirmBody.COUNTED)
        assertThat(FlowLowWarning.confirmBody(FlowIntent.Wizard(GlucoseSource.FINGERSTICK, 2.0, 45, bgMgdl = low), false))
            .isEqualTo(FlowLowWarning.ConfirmBody.COUNTED)
        // the low came after the prepare: the parked dose used the reading before it
        assertThat(FlowLowWarning.confirmBody(FlowIntent.Wizard(GlucoseSource.SENSOR, 4.0, 45, bgMgdl = inRange), null))
            .isEqualTo(FlowLowWarning.ConfirmBody.BEFORE)
        // exactly on the LOW line is not low (the hero's rule: below it)
        assertThat(FlowLowWarning.confirmBody(FlowIntent.Wizard(GlucoseSource.SENSOR, 4.0, 45, bgMgdl = WidgetLogic.LOW_MGDL), null))
            .isEqualTo(FlowLowWarning.ConfirmBody.BEFORE)
    }

    @Test
    fun `N1 - a calculator without glucose never says counted`() {
        assertThat(FlowLowWarning.confirmBody(FlowIntent.Wizard(GlucoseSource.NONE, 2.0, 20, bgMgdl = null), null))
            .isEqualTo(FlowLowWarning.ConfirmBody.NOT_COUNTED)
        // even if a glucose had been noted, NONE wins
        assertThat(FlowLowWarning.confirmBody(FlowIntent.Wizard(GlucoseSource.NONE, 2.0, 20, bgMgdl = low), null))
            .isEqualTo(FlowLowWarning.ConfirmBody.NOT_COUNTED)
        // an older intent without the glucose noted: never "counted"
        assertThat(FlowLowWarning.confirmBody(FlowIntent.Wizard(GlucoseSource.SENSOR, 2.0, 20), null))
            .isEqualTo(FlowLowWarning.ConfirmBody.NOT_COUNTED)
    }

    @Test
    fun `fixed amounts and the advisor's choice do not count it`() {
        assertThat(FlowLowWarning.confirmBody(FlowIntent.Quick(0.5), null)).isEqualTo(FlowLowWarning.ConfirmBody.NOT_COUNTED)
        assertThat(FlowLowWarning.confirmBody(FlowIntent.Own(1.0, null), null)).isEqualTo(FlowLowWarning.ConfirmBody.NOT_COUNTED)
        assertThat(FlowLowWarning.confirmBody(FlowIntent.Wizard(GlucoseSource.SENSOR, 2.0, 45, bgMgdl = low), true))
            .isEqualTo(FlowLowWarning.ConfirmBody.NOT_COUNTED)
    }
}
