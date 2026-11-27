package app.aaps.plugins.aps.kusi

import app.aaps.core.interfaces.bgQualityCheck.BgQualityCheck
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.keys.IntKey
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.plugins.aps.openAPSAutoISF.GlucoseStatusCalculatorAutoIsf
import app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/** KUSI: a stored `half_basal_exercise_target` outside 120..200 mg/dL never reaches the loop. */
class KusiHalfBasalTargetTest : TestBaseWithProfile() {

    @Mock lateinit var constraintChecker: ConstraintsChecker
    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var glucoseStatusProvider: GlucoseStatusProvider
    @Mock lateinit var determineBasal: DetermineBasalAutoISF
    @Mock lateinit var bgQualityCheck: BgQualityCheck

    private fun plugin() = OpenAPSAutoISFPlugin(
        aapsLogger, rxBus, constraintChecker, rh, profileFunction, profileUtil, config, activePlugin,
        iobCobCalculator, hardLimits, preferences, dateUtil, processedTbrEbData, persistenceLayer, glucoseStatusProvider,
        bgQualityCheck, notificationManager, determineBasal,
        GlucoseStatusCalculatorAutoIsf(aapsLogger, iobCobCalculator, dateUtil, deltaCalculator, preferences), { apsResultProvider() }, ch
    )

    @Test
    fun `a value inside the limits is returned unchanged and nothing is logged`() {
        val logger = mock<AAPSLogger>()
        listOf(120, 121, 160, 162, 199, 200).forEach { assertThat(KusiHalfBasalTarget.guarded(it, logger)).isEqualTo(it) }
        verify(logger, never()).warn(any<LTag>(), any<String>())
    }

    @Test
    fun `a value outside the limits gives the default and a log line`() {
        val logger = mock<AAPSLogger>()
        listOf(9, 0, -5, 119, 201, 1801, Int.MAX_VALUE, Int.MIN_VALUE).forEach { assertThat(KusiHalfBasalTarget.guarded(it, logger)).isEqualTo(160) }
        verify(logger).warn(eq(LTag.APS), eq("KUSI: half_basal_exercise_target = 9 is outside 120..200 mg/dL, using the default 160 mg/dL"))
    }

    /** The hook: what the plugin hands to the IOB calculation and to determine_basal. */
    @Test
    fun `the plugin reads a stored mmol value of 9 as the default 160 and not as 9 mg per dL`() {
        whenever(preferences.get(IntKey.ApsAutoIsfHalfBasalExerciseTarget)).thenReturn(9)
        assertThat(plugin().getHalfBasalExerciseTargetMgdl()).isEqualTo(160)
    }

    @Test
    fun `the plugin hands a stored value inside the limits on unchanged`() {
        whenever(preferences.get(IntKey.ApsAutoIsfHalfBasalExerciseTarget)).thenReturn(140)
        assertThat(plugin().getHalfBasalExerciseTargetMgdl()).isEqualTo(140)
    }
}
