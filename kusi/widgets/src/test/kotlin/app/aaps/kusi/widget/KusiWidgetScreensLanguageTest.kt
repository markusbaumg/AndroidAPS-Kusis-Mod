package app.aaps.kusi.widget

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.os.LocaleList
import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.EffectiveProfile
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.pump.PumpWithConcentration
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.kusi.widgets.R
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config as RConfig

/**
 * KUSI HW10 (owner, Q9: yes): the screens the home widget opens speak the phone's language, as the widget itself
 * ([KusiWidgetLanguage]), not the AAPS language: its settings screen, the widget bolus confirmation and explanations,
 * and the calculator pill's refusal and low-warning toasts. The setting it guards: a German phone with AAPS in English
 * (the app context is English, LocaleManager.systemLocales German). The stock bolus wizard the pill opens stays in the
 * AAPS language (it is AAPS's own screen).
 */
@RunWith(RobolectricTestRunner::class)
@RConfig(sdk = [35], qualifiers = "en-rUS")
class KusiWidgetScreensLanguageTest {

    private val now = 1_700_000_000_000L
    private val min = 60_000L

    /** The app as Android runs it with the AAPS language English: its resources are English */
    private val app: Context get() = RuntimeEnvironment.getApplication()

    /** The same app on a phone whose own languages are [tags] */
    private fun onPhone(tags: String): Context {
        val localeManager: LocaleManager = mock()
        whenever(localeManager.systemLocales).thenReturn(LocaleList.forLanguageTags(tags))
        return object : ContextWrapper(app) {
            override fun getSystemService(name: String): Any? = if (name == Context.LOCALE_SERVICE) localeManager else super.getSystemService(name)
        }
    }

    /** [activity] attached to [base] the way Android attaches it (its own attachBaseContext, which kusi overrides) */
    private fun <A : Activity> attached(activity: A, base: Context): A {
        var c: Class<*>? = activity.javaClass
        while (c != null) {
            val m = c.declaredMethods.firstOrNull { it.name == "attachBaseContext" && it.parameterTypes.contentEquals(arrayOf(Context::class.java)) }
            if (m != null) {
                m.isAccessible = true
                m.invoke(activity, base)
                return activity
            }
            c = c.superclass
        }
        error("no attachBaseContext")
    }

    @Test
    fun `the widget settings screen - German on a German phone with AAPS in English`() {
        val screen = attached(KusiWidgetConfigureActivity(), onPhone("de-CH"))
        assertThat(screen.getString(R.string.kusi_widget_configuration)).isEqualTo("Widget-Einstellungen")
        // KUSI IF05: the amounts in AAPS's German unit word
        assertThat(screen.getString(R.string.kusi_widget_bolus_amount_1)).isEqualTo("Bolus-Knopf 1 (IE)")
        assertThat(screen.resources.configuration.locales[0].language).isEqualTo("de")
        // the app itself is not changed
        assertThat(app.getString(R.string.kusi_widget_configuration)).isEqualTo("Widget configuration")
    }

    @Test
    fun `the widget settings screen - English on an English phone, the phone's own list otherwise`() {
        assertThat(attached(KusiWidgetConfigureActivity(), onPhone("en-US")).getString(R.string.kusi_widget_configuration)).isEqualTo("Widget configuration")
        assertThat(attached(KusiWidgetConfigureActivity(), onPhone("en-US")).getString(R.string.kusi_widget_bolus_amount_1)).isEqualTo("Bolus button 1 (U)")
        // a phone language without a kusi translation: English, as the widget
        assertThat(attached(KusiWidgetConfigureActivity(), onPhone("fr-CH")).getString(R.string.kusi_widget_configuration)).isEqualTo("Widget configuration")
    }

    @Test
    fun `the widget bolus screen - German on a German phone with AAPS in English`() {
        val screen = attached(WidgetBolusActivity(), onPhone("de-DE"))
        assertThat(screen.getString(R.string.kusi_widget_bolus_title)).isEqualTo("Widget-Bolus")
        assertThat(screen.getString(R.string.kusi_widget_bolus_requested, "0,50")).isEqualTo("Angefragt: 0,50 IE")
        assertThat(attached(WidgetBolusActivity(), onPhone("en-US")).getString(R.string.kusi_widget_bolus_title)).isEqualTo("Widget bolus")
    }

    /** The real WidgetWizard on the app context of [phone]: pump ready, loop closed, a reading [ageMs] old */
    private fun wizard(phone: Context, bg: Double, ageMs: Long): WidgetWizard {
        val config: Config = mock { on { APS } doReturn true; on { appInitialized } doReturn true }
        val pump: PumpWithConcentration = mock { on { isInitialized() } doReturn true; on { isSuspended() } doReturn false }
        val activePlugin: ActivePlugin = mock { on { activePump } doReturn pump }
        val loop: Loop = mock()
        loop.stub { onBlocking { runningMode() } doReturn RM.Mode.CLOSED_LOOP }
        val commandQueue: CommandQueue = mock { on { bolusInQueue() } doReturn false }
        val lastBgData: LastBgData = mock()
        whenever(lastBgData.lastBg()).thenReturn(InMemoryGlucoseValue(timestamp = now - ageMs, value = bg, trendArrow = TrendArrow.FLAT))
        val dateUtil: DateUtil = mock { on { now() } doReturn now }
        val profileFunction: ProfileFunction = mock { on { getUnits() } doReturn GlucoseUnit.MMOL }
        profileFunction.stub { onBlocking { getProfile() } doReturn mock<EffectiveProfile>() }
        val ads: AutosensDataStore = mock()
        val iobCobCalculator: IobCobCalculator = mock { on { this.ads } doReturn ads }
        val trendCalculator: TrendCalculator = mock { on { getTrendArrow(ads) } doReturn null }
        return WidgetWizard(phone, mock<AAPSLogger>(), config, profileFunction, activePlugin, loop, commandQueue, lastBgData, dateUtil, trendCalculator, iobCobCalculator)
    }

    @Test
    fun `the calculator pill's toasts - in the phone's language`() = runTest {
        // a stale reading refuses the wizard
        assertThat(wizard(onPhone("de-CH"), 117.0, 13 * min).refusal()).isEqualTo("Bolus-Rechner nicht geöffnet: Glukose-Daten zu alt")
        assertThat(wizard(onPhone("en-US"), 117.0, 13 * min).refusal()).isEqualTo("Bolus wizard not opened: Glucose data too old")
        // a fresh low opens it with a warning, the context handed in is the (English) main activity
        assertThat(wizard(onPhone("de-CH"), 60.0, min).lowWarning(onPhone("de-CH"))).isEqualTo("Glukose tief: 3,3. Der Rechner berücksichtigt das.")
        assertThat(wizard(onPhone("en-US"), 60.0, min).lowWarning(onPhone("en-US"))).isEqualTo("Glucose is low: 3,3. The calculator counts it.")
    }
}
