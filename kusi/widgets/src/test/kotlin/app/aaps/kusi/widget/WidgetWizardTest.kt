package app.aaps.kusi.widget

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.protection.ProtectionResult
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.core.ui.compose.navigation.NavigationRequest
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

/**
 * The main activity's hook for the calculator pill: one added line after the stock APPLICATION protection. It opens the
 * stock bolus wizard (NavigationRequest.Element(BOLUS_WIZARD), as the overview button) only for an armed widget tap and
 * a granted protection, and never throws into the activity.
 */
class WidgetWizardTest {

    private val aapsLogger: AAPSLogger = mock()

    private fun sut() = WidgetWizard(mock<Context>(), aapsLogger, mock<Config>(), mock<ProfileFunction>(), mock<ActivePlugin>(), mock<Loop>(), mock<CommandQueue>(), mock<LastBgData>(), mock<DateUtil>(), mock<TrendCalculator>(), mock<IobCobCalculator>())

    /** A widget tap: WidgetWizardActivity arms, then the main activity gets the OPEN_WIZARD intent */
    private fun WidgetWizard.tapped() {
        arm()
        onIntent(mock<Intent>().also { whenever(it.action).thenReturn(WidgetWizard.ACTION_OPEN_WIZARD) })
    }

    @Test
    fun `the wizard opens through the activity's navigation with the overview button's request`() {
        val navigated = mutableListOf<Pair<NavigationRequest, String>>()
        assertThat(WidgetWizard.openWizard({ "navController" }) { request, nc -> navigated += request to nc }).isTrue()
        assertThat(navigated).containsExactly(NavigationRequest.Element(ElementType.BOLUS_WIZARD) to "navController")
    }

    @Test
    fun `no navigation yet (cold start) means not opened, tried again later`() {
        var navigated = false
        assertThat(WidgetWizard.openWizard<String>({ null }) { _, _ -> navigated = true }).isFalse()
        assertThat(navigated).isFalse()
    }

    @Test
    fun `a protection that is not granted drops the armed request`() {
        for (result in listOf(ProtectionResult.DENIED, ProtectionResult.CANCELLED)) {
            val sut = sut()
            sut.tapped()
            val activity: ComponentActivity = mock()
            sut.afterAppProtection<String>(activity, result, { "nc" }) { _, _ -> error("must not navigate") }
            // a later granted resume (from recents, no new intent) finds nothing to open
            sut.afterAppProtection<String>(activity, ProtectionResult.GRANTED, { "nc" }) { _, _ -> error("must not navigate") }
            verifyNoInteractions(activity)
        }
    }

    @Test
    fun `without a widget tap a granted protection does nothing`() {
        val sut = sut()
        val activity: ComponentActivity = mock()
        sut.onIntent(mock<Intent>().also { whenever(it.action).thenReturn(Intent.ACTION_MAIN) })
        sut.afterAppProtection<String>(activity, ProtectionResult.GRANTED, { "nc" }) { _, _ -> error("must not navigate") }
        verifyNoInteractions(activity)
    }

    @Test
    fun `an armed tap with a granted protection starts the open, and a failure there never reaches the activity`() {
        val sut = sut()
        sut.tapped()
        // a bare mock has no lifecycle, so starting the open fails inside the hook
        val activity: ComponentActivity = mock()
        sut.afterAppProtection<String>(activity, ProtectionResult.GRANTED, { "nc" }) { _, _ -> }
        verify(activity, atLeastOnce()).lifecycle
        // consumed: a second resume does not start it again
        val second: ComponentActivity = mock()
        sut.afterAppProtection<String>(second, ProtectionResult.GRANTED, { "nc" }) { _, _ -> }
        verifyNoInteractions(second)
    }
}
