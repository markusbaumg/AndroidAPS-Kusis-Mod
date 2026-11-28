package app.aaps.plugins.sync.wear.wearintegration.kusi

import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.interfaces.aps.GlucoseStatus
import app.aaps.core.interfaces.aps.GlucoseStatusSMB
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.bolus.BatchExecutor
import app.aaps.core.interfaces.bolus.MasterActionExecutor
import app.aaps.core.interfaces.bolus.WizardExecutor
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.maintenance.ImportExportPrefs
import app.aaps.core.interfaces.nsclient.ProcessedDeviceStatusData
import app.aaps.core.interfaces.pump.PumpStatusProvider
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.interfaces.receivers.ReceiverStatusStore
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.ui.UiInteraction
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.core.keys.StringKey
import app.aaps.core.objects.runningMode.RunningModeGuard
import app.aaps.core.objects.wizard.QuickWizard
import app.aaps.plugins.sync.wear.wearintegration.DataHandlerMobile
import app.aaps.shared.tests.TestBaseWithProfile
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.whenever
import java.util.Locale

/**
 * KUSI: language (wear polish r8, item 8). A RECORD of current behaviour, not a test of a change: no phone code was
 * changed for item 8, so this passes on integration/kusi-4.0.0-r6 as well. It pins which decimal separator the 4.x
 * phone puts into the number strings it sends to the watch, so a later change to the phone's formatting or locale
 * handling that would change the faces fails here.
 *
 * What runs the phone's own code: [singleBg] calls DataHandlerMobile.buildSingleBg (sgvString, delta, deltaDetailed).
 * What uses the phone's formatters but is rebuilt here: [statusNumbers] repeats the calls of DataHandlerMobile
 * .sendStatus (DecimalFormatter.to2Decimal / to1Decimal, ProfileUtil.toTargetRangeString), because sendStatus needs the
 * whole loop and pump state. Not covered: the basal string ("0.35 U/h"), which sendStatus takes from rh.gs() in the
 * app resources' locale; a host test has no Android resources.
 *
 * The phone builds every number string of [EventData.SingleBg] (BG, delta, average delta) and of [EventData.Status]
 * (IOB, IOB detail, COB, BGI, target, reservoir) with `DecimalFormatter` / `ProfileUtil`, which format in the JVM
 * default locale ([Locale.getDefault]); the basal ("0.35 U/h", "120%") comes from `rh.gs(...)`, i.e. the app
 * resources' locale. With the owner's per-app language "en" (MainApp.applyAppLanguage, LocaleManager on Android 13+,
 * log "App language changed to en,de-CH") both are English, so the phone sends DOTS ("7.1", "+0.1", "1.25"). The same
 * holds for a de-CH default: CLDR de-CH uses "." as decimal separator. Only de-DE / de-AT would give commas.
 *
 * 3.4.2.6 sent dots too: its LocaleHelper.update set Locale("en") as default at app start (per-app "en"), and its
 * ResourceHelper used an "en" configuration context; the owner's real 3.4 logs and his watch photos show "3.00 U/h",
 * "4.6", "-0.1", "0.00 U/h". So nothing changes for him with 4.x: the faces show the phone strings as sent
 * (FaceState.display, design rule units.phone_locale) and the watch's own numbers (ball, picker, confirm values) in
 * the watch locale, which on his de-CH watch is also a dot.
 */
class KusiWearDecimalSeparatorTest : TestBaseWithProfile() {

    @Mock private lateinit var loop: Loop
    @Mock private lateinit var processedDeviceStatusData: ProcessedDeviceStatusData
    @Mock private lateinit var receiverStatusStore: ReceiverStatusStore
    @Mock private lateinit var quickWizard: QuickWizard
    @Mock private lateinit var trendCalculator: TrendCalculator
    @Mock private lateinit var commandQueue: CommandQueue
    @Mock private lateinit var uiInteraction: UiInteraction
    @Mock private lateinit var persistenceLayer: PersistenceLayer
    @Mock private lateinit var importExportPrefs: ImportExportPrefs
    @Mock private lateinit var pumpStatusProvider: PumpStatusProvider
    @Mock private lateinit var runningModeGuard: RunningModeGuard
    @Mock private lateinit var masterActionExecutor: MasterActionExecutor
    @Mock private lateinit var batchExecutor: BatchExecutor
    @Mock private lateinit var wizardExecutor: WizardExecutor
    private lateinit var sut: DataHandlerMobile
    private val saved: Locale = Locale.getDefault()

    @BeforeEach fun prepare() {
        sut = DataHandlerMobile(
            context, rxBus, aapsLogger, rh, preferences, config,
            iobCobCalculator, processedTbrEbData, smbGlucoseStatusProvider, profileFunction, profileUtil,
            loop, processedDeviceStatusData, receiverStatusStore, quickWizard, trendCalculator, dateUtil,
            constraintsChecker, activePlugin, commandQueue, fabricPrivacy, uiInteraction,
            persistenceLayer, importExportPrefs, decimalFormatter, pumpStatusProvider,
            ch, runningModeGuard, masterActionExecutor, batchExecutor, wizardExecutor
        )
        // the owner's unit
        whenever(preferences.get(StringKey.GeneralUnits)).thenReturn(GlucoseUnit.MMOL.asText)
    }

    @AfterEach fun restore() = Locale.setDefault(saved)

    /** The phone's own SingleBg for 128 mg/dL (7.1 mmol/L), delta +1.8 mg/dL, as sent to the watch. */
    private fun singleBg(): EventData.SingleBg {
        val build = DataHandlerMobile::class.java.getDeclaredMethod(
            "buildSingleBg", InMemoryGlucoseValue::class.java, GlucoseStatus::class.java, GlucoseUnit::class.java,
            Double::class.javaPrimitiveType, Double::class.javaPrimitiveType, String::class.java
        ).apply { isAccessible = true }
        val bg = InMemoryGlucoseValue(timestamp = 1_000_000L, value = 128.0)
        val status = GlucoseStatusSMB(glucose = 128.0, delta = 1.8, shortAvgDelta = 1.0, date = 1_000_000L)
        return build.invoke(sut, bg, status, GlucoseUnit.MMOL, 70.0, 180.0, "→") as EventData.SingleBg
    }

    /** The Status number strings, built as in DataHandlerMobile.sendStatus. */
    private fun statusNumbers(): List<String> = listOf(
        decimalFormatter.to2Decimal(1.25),                                                    // iobSum
        "(${decimalFormatter.to2Decimal(0.9)}|${decimalFormatter.to2Decimal(0.35)})",         // iobDetail
        "+" + decimalFormatter.to1Decimal(0.3),                                               // bgi
        profileUtil.toTargetRangeString(117.0, 117.0, GlucoseUnit.MGDL, GlucoseUnit.MMOL),    // tempTarget "6.5"
    )

    @Test fun `per-app en on a de-CH phone sends dots`() {
        Locale.setDefault(Locale.forLanguageTag("en"))
        val bg = singleBg()
        assertThat(bg.sgvString).isEqualTo("7.1")
        assertThat(bg.delta).isEqualTo("+0.1")
        assertThat(bg.deltaDetailed).isEqualTo("+0.10")
        assertThat(statusNumbers()).containsExactly("1.25", "(0.90|0.35)", "+0.3", "6.5").inOrder()
    }

    @Test fun `a de-CH default sends dots too`() {
        Locale.setDefault(Locale.forLanguageTag("de-CH"))
        val bg = singleBg()
        assertThat(bg.sgvString).isEqualTo("7.1")
        assertThat(bg.delta).isEqualTo("+0.1")
        assertThat(statusNumbers()).containsExactly("1.25", "(0.90|0.35)", "+0.3", "6.5").inOrder()
    }

    @Test fun `only a de-DE default would send commas`() {
        Locale.setDefault(Locale.GERMANY)
        val bg = singleBg()
        assertThat(bg.sgvString).isEqualTo("7,1")
        assertThat(bg.delta).isEqualTo("+0,1")
        assertThat(statusNumbers()).containsExactly("1,25", "(0,90|0,35)", "+0,3", "6,5").inOrder()
    }
}
