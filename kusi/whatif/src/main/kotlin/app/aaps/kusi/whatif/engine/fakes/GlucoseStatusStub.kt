package app.aaps.kusi.whatif.engine.fakes

import app.aaps.core.interfaces.aps.GlucoseStatusAutoIsf
import app.aaps.plugins.aps.openAPSAutoISF.GlucoseStatusCalculatorAutoIsf
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.Mockito

/**
 * The only mock (a maintainer decision): GlucoseStatusCalculatorAutoIsf is a final class, so it cannot be faked
 * with a proxy. A stub-only Mockito mock (inline mock maker, no call recording) answers
 * getGlucoseStatusData(any) with the stored glucose status of the loop being replayed.
 */
class GlucoseStatusStub {

    /** The glucose status autoISF() reads from its calculator: the stored one. */
    @Volatile var value: GlucoseStatusAutoIsf? = null

    val calculator: GlucoseStatusCalculatorAutoIsf =
        Mockito.mock(GlucoseStatusCalculatorAutoIsf::class.java, Mockito.withSettings().stubOnly()).also { mock ->
            Mockito.doAnswer { value }.`when`(mock).getGlucoseStatusData(anyBoolean())
        }
}
