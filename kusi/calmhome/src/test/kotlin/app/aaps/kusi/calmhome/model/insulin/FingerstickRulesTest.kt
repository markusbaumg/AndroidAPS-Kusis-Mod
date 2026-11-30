package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.insulin.FingerstickRules.Result
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * FINAL_SPEC §3.2: a typed fingerstick only ever makes things stricter (far → ask, out of range → refuse). A low one is
 * the user's measured glucose and is used (owner, 30 Nov 2026: a low warns, it never locks)
 */
class FingerstickRulesTest {

    @Test
    fun `empty, out of range and zero`() {
        assertThat(FingerstickRules.check(null, true, null, false)).isEqualTo(Result.Empty)
        assertThat(FingerstickRules.check(0.0, true, null, false)).isEqualTo(Result.OutOfRange(30.0))
        assertThat(FingerstickRules.check(31.0, true, null, false)).isEqualTo(Result.OutOfRange(30.0))
        assertThat(FingerstickRules.check(501.0, false, null, false)).isEqualTo(Result.OutOfRange(500.0))
    }

    @Test
    fun `below the low line is a value like any other, the calculator counts it`() {
        // 3,6 mmol/L against a sensor 4,2 (75 mg/dL): Ok, the flow warns (FlowLowWarning), it does not lock
        val r = FingerstickRules.check(3.6, true, 75.0, false) as Result.Ok
        assertThat(r.mgdl).isWithin(0.05).of(64.86)
        assertThat(FingerstickRules.check(65.0, false, 70.0, true)).isEqualTo(Result.Ok(65.0))
        // far from the sensor still asks first, low or not
        assertThat(FingerstickRules.check(1.0, true, 133.0, false)).isEqualTo(Result.Far)
    }

    @Test
    fun `far from the sensor asks once, then it is used`() {
        // 18,0 mmol/L against a sensor 7,4 (133 mg/dL): a comma slip?
        assertThat(FingerstickRules.check(18.0, true, 133.0, false)).isEqualTo(Result.Far)
        assertThat(FingerstickRules.check(18.0, true, 133.0, true)).isInstanceOf(Result.Ok::class.java)
        // above 360 mg/dL always asks
        assertThat(FingerstickRules.check(400.0, false, null, false)).isEqualTo(Result.Far)
    }

    @Test
    fun `ok in mg per dL`() {
        val r = FingerstickRules.check(8.0, true, 140.0, false) as Result.Ok
        assertThat(r.mgdl).isWithin(0.05).of(144.12)
        assertThat(FingerstickRules.check(144.0, false, 140.0, false)).isEqualTo(Result.Ok(144.0))
    }
}
