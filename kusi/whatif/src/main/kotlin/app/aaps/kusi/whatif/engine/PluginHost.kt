package app.aaps.kusi.whatif.engine

import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.kusi.whatif.engine.fakes.ClampHardLimits
import app.aaps.kusi.whatif.engine.fakes.GlucoseStatusStub
import app.aaps.kusi.whatif.engine.fakes.MapPreferences
import app.aaps.kusi.whatif.engine.fakes.RunDateUtil
import app.aaps.kusi.whatif.engine.fakes.RunPersistence
import app.aaps.kusi.whatif.engine.fakes.StrictCallException
import app.aaps.kusi.whatif.engine.fakes.TextProfileUtil
import app.aaps.kusi.whatif.engine.fakes.quietLogger
import app.aaps.kusi.whatif.engine.fakes.strict
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.plugins.aps.openAPSAutoISF.OpenAPSAutoISFPlugin

/**
 * One real OpenAPSAutoISFPlugin and one real DetermineBasalAutoISF, with the 21 constructor dependencies
 * of the plugin faked (DESIGN 4.2). Both keep state between calls, so a host is used by one thread at a time.
 *
 * Active fakes: logger (quiet), profileUtil (text only), hardLimits (clamp), preferences (map), dateUtil
 * (run time), persistenceLayer (the run's temp target), the glucose-status calculator (stub-only mock) and
 * iobCobCalculator for the one text line the parabola-smoothing setting adds. Every other dependency is
 * strict and throws on any call, so a hidden input shows up as an error, not as a wrong number.
 */
class PluginHost {

    val clock = RunDateUtil()
    val tempTarget = RunPersistence()
    val preferences = MapPreferences()
    val glucoseStatus = GlucoseStatusStub()
    val profileUtil = TextProfileUtil()
    val hardLimits = ClampHardLimits()

    /** Whether the phone had UKF-smoothed 1-minute values when the parabola setting was on (text only). */
    @Volatile var smoothedReadingsPresent = false

    /**
     * The allow-list of iobCobCalculator: only `ads.smoothedReadings`, which OpenAPSAutoISFPlugin.parabolaSourceLine
     * reads for a console line when autoisf_parabola_smoothed is on. It never enters a number.
     */
    private val parabolaTextOnly: IobCobCalculator = object : IobCobCalculator by strict<IobCobCalculator>() {
        override var ads: AutosensDataStore
            get() = object : AutosensDataStore by strict<AutosensDataStore>() {
                override var smoothedReadings: List<InMemoryGlucoseValue>?
                    get() = if (smoothedReadingsPresent) emptyList() else null
                    set(_) = throw StrictCallException("what-if: unexpected write of smoothedReadings")
            }
            set(_) = throw StrictCallException("what-if: unexpected write of ads")
    }

    /** determine_basal reads no preference: any read fails the run. */
    val determineBasal = DetermineBasalAutoISF(profileUtil, strict<Preferences>())

    val plugin = OpenAPSAutoISFPlugin(
        aapsLogger = quietLogger(),
        rxBus = strict(),
        constraintsChecker = strict(),
        rh = strict(),
        profileFunction = strict(),
        profileUtil = profileUtil,
        config = strict(),
        activePlugin = strict(),
        iobCobCalculator = parabolaTextOnly,
        hardLimits = hardLimits,
        preferences = preferences,
        dateUtil = clock,
        processedTbrEbData = strict(),
        persistenceLayer = tempTarget,
        glucoseStatusProvider = strict(),
        bgQualityCheck = strict(),
        notificationManager = strict(),
        determineBasalAutoISF = determineBasal,
        glucoseStatusCalculatorAutoIsf = glucoseStatus.calculator,
        apsResultProvider = { throw StrictCallException("what-if: apsResultProvider is not used by route A") },
        ch = strict()
    )
}
