package app.aaps.kusi.calmhome.host

import app.aaps.core.data.model.BS
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TE
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.bgQualityCheck.BgQualityCheck
import app.aaps.core.interfaces.clientcontrol.ClientControlActionDispatcher
import app.aaps.core.interfaces.concurrent.aapsIoDispatcher
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.db.ProcessedTbrEbData
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.objects.extensions.round
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.Profile
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.protection.ProtectionCheck
import app.aaps.core.interfaces.pump.BolusProgressData
import app.aaps.core.interfaces.queue.CommandQueue
import app.aaps.core.interfaces.resources.ResourceHelper
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.keys.interfaces.VisibilityContext
import app.aaps.core.objects.extensions.convertedToAbsolute
import app.aaps.kusi.calmhome.CalmHomeIntKey
import app.aaps.kusi.calmhome.model.BgQuality
import app.aaps.kusi.calmhome.model.DeviceLife
import app.aaps.kusi.calmhome.model.FlatLoop
import app.aaps.kusi.calmhome.model.Last24h
import app.aaps.kusi.calmhome.model.Glance
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.calmhome.model.Reservoir
import app.aaps.kusi.calmhome.model.TempBasalNow
import app.aaps.kusi.calmhome.model.TtNow
import app.aaps.kusi.widget.LockWidgetLogic
import app.aaps.kusi.widget.WidgetLogic
import app.aaps.kusi.widget.WidgetLogic.BasalState
import app.aaps.kusi.widget.WidgetStatsCache
import app.aaps.ui.compose.navigation.ElementAvailability
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/**
 * Reads, never writes: the part of Calm home's state that has no flow of its own (the database, the pump, the last
 * loop run), the same sources and reads as the kusi lock-screen widget (LockWidget.collect / basalState). The rest
 * (IOB, COB, running bolus, notifications, the curve) comes from the activity's view models and the stock flows.
 *
 * It never invokes the loop, never touches the queue or the pump and changes no setting. A failed read returns the
 * previous snapshot's empty form (unknown values), never an OK.
 */
@SingleIn(AppScope::class)
@Inject
class CalmHomeSource(
    private val aapsLogger: AAPSLogger,
    val config: Config,
    private val loop: Loop,
    private val persistenceLayer: PersistenceLayer,
    private val processedTbrEbData: ProcessedTbrEbData,
    private val profileFunction: ProfileFunction,
    private val activePlugin: ActivePlugin,
    private val lastBgData: LastBgData,
    private val trendCalculator: TrendCalculator,
    private val iobCobCalculator: IobCobCalculator,
    val preferences: Preferences,
    val dateUtil: DateUtil,
    val notificationManager: NotificationManager,
    val bolusProgressData: BolusProgressData,
    val commandQueue: CommandQueue,
    val clientControlActionDispatcher: ClientControlActionDispatcher,
    /** the stock role / visibility rule of the AAPS elements (ElementType.isAvailable) */
    val visibilityContext: VisibilityContext,
    /** names of the fixed TT presets, as the stock preset list resolves them */
    val rh: ResourceHelper,
    /** step 4: the stock protection in front of More → Pause / Disconnect, as ElementNavigator.guarded asks it */
    val protectionCheck: ProtectionCheck,
    /** finding (a): the stock "is this element available here" rule, next to ElementType.isAvailable */
    val elementAvailability: ElementAvailability,
    /** C05: the stock BG quality badge's state (FLAT, DOUBLED) */
    val bgQualityCheck: BgQualityCheck,
    /** C31, C37: the kusi widgets' 24 h numbers, so More and the widgets never disagree */
    val widgetStats: WidgetStatsCache
) {

    /** The database / pump / loop part of a CalmInput */
    data class Snapshot(
        val now: Long,
        val aps: Boolean,
        val mmol: Boolean,
        val bgMgdl: Double?,
        val bgTimestamp: Long?,
        val trend: TrendArrow?,
        val mode: RM.Mode?,
        val modeEndsAt: Long?,
        val pumpSuspended: Boolean,
        val lastLoopRun: Long?,
        val basal: BasalState,
        val tempBasal: TempBasalNow?,
        val lastBolus: LastBolus?,
        val patchPump: Boolean,
        val pod: DeviceLife.Life?,
        val sensor: DeviceLife.Life?,
        /** AAPS has finished starting (Config.appInitialized) */
        val appInitialized: Boolean = true,
        /** the pump driver reports initialized (Dash: a pod is running); true on a client */
        val pumpInitialized: Boolean = true,
        /** a bolus waits in the command queue */
        val bolusInQueue: Boolean = false,
        /** the temp target active now (without the scene name, which the host adds), null = none */
        val tt: TtNow? = null,
        /** the profile target now, mg/dL */
        val profileTargetMgdl: Double? = null,
        /** step 4: the reservoir as the pump reports it, null on a client or without a profile */
        val reservoir: Reservoir? = null,
        /** step 4: the Glance sheet, from the last loop run only; null = no run since AAPS started */
        val glance: Glance? = null,
        /** Loop adoption 1: the stock status-light reservoir levels, U */
        val resWarningU: Int = 80,
        val resCriticalU: Int = 10,
        /** C32: the profile basal now, U/h, null = no profile */
        val profileBasal: Double? = null,
        /** re-panel 1603: what the active APS does on FLAT readings ([flatLoop]), null = unknown */
        val flatLoop: FlatLoop? = null,
        /** facts compact: bolus and basal IOB as the stock IOB dialog reads them (ChipsViewModel.showIobInfo), U */
        val iobBolus: Double? = null,
        val iobBasal: Double? = null
    ) {

        companion object {

            fun empty(now: Long, aps: Boolean) = Snapshot(
                now = now, aps = aps, mmol = true, bgMgdl = null, bgTimestamp = null, trend = null, mode = null, modeEndsAt = null,
                pumpSuspended = false, lastLoopRun = null, basal = BasalState.None, tempBasal = null, lastBolus = null,
                patchPump = true, pod = null, sensor = null,
                // unknown = not ready: the Insulin button locks instead of guessing
                appInitialized = false, pumpInitialized = false, bolusInQueue = false
            )
        }
    }

    suspend fun read(): Snapshot {
        val now = dateUtil.now()
        val aps = config.APS
        return try {
            withContext(aapsIoDispatcher) { readNow(now, aps) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            aapsLogger.error(LTag.UI, "Calm home: reading the state failed", e)
            Snapshot.empty(now, aps)
        }
    }

    private suspend fun readNow(now: Long, aps: Boolean): Snapshot {
        val bg = lastBgData.lastBg()
        val trend = WidgetLogic.trendArrow(trendCalculator.getTrendArrow(iobCobCalculator.ads), bg?.trendArrow)
        val profile = profileFunction.getProfile()
        val pump = activePlugin.activePump
        val pumpSuspended = aps && pump.isSuspended()
        val rm = if (aps) persistenceLayer.getRunningModeActiveAt(now) else null
        val tb = processedTbrEbData.getTempBasalIncludingConvertedExtended(now)
        val rate = if (tb != null && profile != null) tb.convertedToAbsolute(now, profile) else null
        val lastBolus = persistenceLayer.getNewestBolusOfType(BS.Type.NORMAL)?.takeIf { it.isValid }
        val cannula = persistenceLayer.getLastTherapyRecordUpToNow(TE.Type.CANNULA_CHANGE)
        val sensor = persistenceLayer.getLastTherapyRecordUpToNow(TE.Type.SENSOR_CHANGE)
        val tt = persistenceLayer.getTemporaryTargetActiveAt(now)
        return Snapshot(
            now = now,
            aps = aps,
            mmol = profileFunction.getUnits() == GlucoseUnit.MMOL,
            bgMgdl = bg?.recalculated,
            bgTimestamp = bg?.timestamp,
            trend = trend,
            mode = rm?.mode,
            modeEndsAt = rm?.takeIf { it.duration > 0 }?.let { it.timestamp + it.duration },
            pumpSuspended = pumpSuspended,
            lastLoopRun = if (aps) loop.lastRun?.lastAPSRun else null,
            basal = if (rm != null && profile != null) basalState(profile, rm, pumpSuspended, now) else BasalState.None,
            tempBasal = if (tb != null && rate != null) TempBasalNow(rate, tb.end.takeIf { tb.duration > 0 }) else null,
            lastBolus = lastBolus?.let { LastBolus(it.amount, it.timestamp) },
            patchPump = pump.pumpDescription.isPatchPump,
            pod = DeviceLife.of(
                cannula?.timestamp, now,
                preferences.get(IntKey.OverviewCageWarning), preferences.get(IntKey.OverviewCageCritical)
            ),
            sensor = DeviceLife.of(
                sensor?.timestamp, now,
                preferences.get(IntKey.OverviewSageWarning), preferences.get(IntKey.OverviewSageCritical),
                ownLifeHours = preferences.get(CalmHomeIntKey.SensorLifeHours)
            ),
            appInitialized = config.appInitialized,
            pumpInitialized = !aps || pump.isInitialized(),
            bolusInQueue = aps && commandQueue.bolusInQueue(),
            tt = tt?.let { TtNow(it.id, it.timestamp, it.duration, it.lowTarget, it.highTarget, it.reason) },
            profileTargetMgdl = profile?.getTargetMgdl(),
            reservoir = if (aps && !config.AAPSCLIENT && profile != null) {
                // as the stock status lights read it: a patch pump above its highest reading shows "50+"; 0 U only from
                // an initialized pump (Loop adoption 1: "Pod Empty"), otherwise unknown
                val level = pump.reservoirLevel.value.iU(profile.insulinConcentration())
                val max = pump.pumpDescription.maxReservoirReading.toDouble()
                when {
                    level <= 0.0 && pump.isInitialized()                 -> Reservoir(0.0, atLeast = false)
                    level <= 0.0                                         -> null
                    pump.pumpDescription.isPatchPump && level >= max     -> Reservoir(max, atLeast = true)
                    else                                                 -> Reservoir(level, atLeast = false)
                }
            } else null,
            glance = if (aps) loop.lastRun?.let { GlanceReader.of(it) }?.copy(profileIsfMgdl = profile?.getProfileIsfMgdl()) else null,
            resWarningU = preferences.get(IntKey.OverviewResWarning),
            resCriticalU = preferences.get(IntKey.OverviewResCritical),
            profileBasal = profile?.getBasal(now),
            // re-panel 1603: the active APS's type only (a read), for the flat-readings row
            flatLoop = FlatLoop.of(aps, activePlugin.activeAPS?.algorithm),
            // facts compact: the IOB card's split, the same two reads as the stock IOB dialog (ChipsViewModel.showIobInfo).
            // Review 1610: a display-only extra, so a failure leaves the split out, never the whole screen
            iobBolus = runCatching { iobCobCalculator.calculateIobFromBolus().round().iob }.getOrNull(),
            iobBasal = runCatching { iobCobCalculator.calculateIobFromTempBasalsIncludingConvertedExtended().round().basaliob }.getOrNull()
        )
    }

    /** C05: the stock BG quality state as Calm home flags it; RECALCULATED (the 1-min normal) is never flagged */
    fun bgQuality(state: BgQualityCheck.State): BgQuality = when (state) {
        BgQualityCheck.State.FLAT    -> BgQuality.FLAT
        BgQualityCheck.State.DOUBLED -> BgQuality.DOUBLED
        else                         -> BgQuality.OK
    }

    /** C31: the widgets' numbers, refreshed in the background when due (a read; nothing is stored) */
    fun last24h(): Last24h {
        widgetStats.refreshIfNeeded()
        val s = widgetStats.stats
        val meanDays = if (WidgetLogic.showLongTerm(s.meanMgdl, s.hbA1c, s.longTermDays)) s.longTermDays else 0
        return Last24h(tirPct = s.tir24h, tddU = s.tdd24h, meanMgdl = s.meanMgdl.takeIf { meanDays > 0 }, meanDays = meanDays)
    }

    /** Same read-only basal state as the lock-screen widget (LockWidget.basalState), display only */
    private suspend fun basalState(profile: Profile, rm: RM, pumpSuspended: Boolean, now: Long): BasalState {
        val tb = processedTbrEbData.getTempBasalIncludingConvertedExtended(now)
        val rate = tb?.convertedToAbsolute(now, profile)
        val zeroSince = if (tb != null && rate != null && rate < WidgetLogic.ZERO_RATE)
            WidgetLogic.zeroStreakStart(now) { t ->
                processedTbrEbData.getTempBasalIncludingConvertedExtended(t)?.takeIf { it.convertedToAbsolute(t, profile) < WidgetLogic.ZERO_RATE }?.timestamp
            }
        else null
        val smb = persistenceLayer.getNewestBolusOfType(BS.Type.SMB)?.takeIf { it.isValid }
        return WidgetLogic.basalState(
            WidgetLogic.BasalInput(
                now = now,
                mode = rm.mode,
                pumpSuspended = pumpSuspended,
                suspendMinutesLeft = LockWidgetLogic.suspendMinutesLeft(rm.mode, rm.timestamp, rm.duration, now),
                tempBasal = tb != null,
                rate = rate,
                pct = tb?.let { WidgetLogic.tbrPercent(it.isAbsolute, it.rate, profile.getBasal(now)) },
                profileBasal = profile.getBasal(now),
                zeroSince = zeroSince,
                smbAmount = smb?.amount,
                smbAt = smb?.timestamp
            )
        )
    }
}
