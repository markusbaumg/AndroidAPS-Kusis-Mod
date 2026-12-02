package app.aaps.kusi.calmhome.host

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaps.core.data.configuration.Constants
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.interfaces.notifications.AapsNotification
import app.aaps.core.interfaces.notifications.NotificationHandle
import app.aaps.core.interfaces.overview.graph.BgDataPoint
import app.aaps.core.interfaces.overview.graph.BgType
import app.aaps.core.interfaces.overview.graph.BolusType
import app.aaps.core.interfaces.overview.graph.TreatmentGraphData
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.protection.ProtectionCheck
import app.aaps.core.keys.StringNonKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.ui.compose.navigation.NavigationRequest
import app.aaps.core.ui.compose.pump.PumpActivityFab
import app.aaps.core.ui.compose.pump.PumpCommunicationStatus
import app.aaps.kusi.calmhome.CalmHomeBooleanKey
import app.aaps.kusi.calmhome.CalmHomeBooleanNonKey
import app.aaps.kusi.calmhome.CalmHomeIntKey
import app.aaps.kusi.calmhome.CalmHomePlugin
import app.aaps.kusi.calmhome.CalmHomeStringKey
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CarbsAck
import app.aaps.kusi.calmhome.model.CarbsRecord
import app.aaps.kusi.calmhome.model.ContextSlot
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.CurveData
import app.aaps.kusi.calmhome.model.CurveMark
import app.aaps.kusi.calmhome.model.CurveTt
import app.aaps.kusi.calmhome.model.CurvePoint
import app.aaps.kusi.calmhome.model.MoreData
import app.aaps.kusi.calmhome.model.BolusLifecycle
import app.aaps.kusi.calmhome.model.CalmTimers
import app.aaps.kusi.calmhome.model.CurveModel
import app.aaps.kusi.calmhome.model.Last24hRules
import app.aaps.kusi.calmhome.model.Note
import app.aaps.kusi.calmhome.model.RunningBolus
import app.aaps.kusi.calmhome.model.SheetGuard
import app.aaps.kusi.calmhome.model.wizard.SheetBStart
import app.aaps.kusi.calmhome.model.wizard.StartValueRules
import app.aaps.kusi.calmhome.nav.CalmActions
import app.aaps.kusi.calmhome.nav.LoopPump
import app.aaps.kusi.calmhome.ui.CalmCallbacks
import app.aaps.kusi.calmhome.ui.CalmFormat
import app.aaps.kusi.calmhome.ui.CalmHome
import app.aaps.kusi.calmhome.ui.CalmLoading
import app.aaps.kusi.calmhome.ui.CalmPalette
import app.aaps.kusi.calmhome.ui.CalmSheet
import app.aaps.kusi.calmhome.ui.HeroDevice
import app.aaps.kusi.calmhome.ui.insulin.InsulinFlowHooks
import app.aaps.ui.compose.main.MainViewModel
import app.aaps.ui.compose.main.TempTargetChipState
import app.aaps.ui.compose.overview.EatReminderBanner
import app.aaps.ui.compose.overview.chips.ChipsViewModel
import app.aaps.ui.compose.overview.graphs.GraphViewModel
import app.aaps.ui.compose.quickLaunch.QuickLaunchAction
import app.aaps.ui.compose.runningMode.RunningModeManagementViewModel
import app.aaps.ui.compose.scenes.ActiveSceneBanner
import app.aaps.ui.compose.tempTarget.toTTPresetsWithDisplayName
import java.util.Calendar

/**
 * KUSI: calm home. The one entry point the main activity's overview slot calls (the hook, see KUSI_PATCHES.md). It
 * wraps the unchanged stock overview ([stock]):
 *
 * - without the Calm home plugin, or with `kusi_calm_home` off (the default): [stock] only;
 * - on: Calm home, or Full AAPS (= [stock]) with the way back ([CalmHomeSwitch]).
 *
 * Everything it passes on is what the activity already passes to the stock OverviewScreen (step 3 adds the stock
 * quick-launch handler, which the OverviewScreen gets as `onQuickLaunchActionClick`).
 */
@Composable
fun CalmHomeHook(
    activePlugin: ActivePlugin,
    mainViewModel: MainViewModel,
    graphViewModel: GraphViewModel,
    chipsViewModel: ChipsViewModel,
    pumpCommunicationStatus: PumpCommunicationStatus,
    authorizationFailedMessage: String,
    autoShowNotificationSheet: Boolean,
    onAutoShowConsumed: () -> Unit,
    onAuthorizationFailed: () -> Unit,
    onNavigate: (NavigationRequest) -> Unit,
    onNotificationActionClick: (AapsNotification) -> Unit,
    onQuickLaunchActionClick: (QuickLaunchAction) -> Unit,
    stock: @Composable () -> Unit
) {
    val plugin = remember(activePlugin) { CalmHomePlugin.find(activePlugin) }
    if (plugin == null) {
        stock()
        return
    }
    val prefs = plugin.source.preferences
    val enabled by prefs.observe(CalmHomeBooleanKey.Enabled).collectAsStateWithLifecycle()
    val rememberFull by prefs.observe(CalmHomeBooleanKey.RememberFull).collectAsStateWithLifecycle()
    // C29: the last screen is read and written only while "Remember Full AAPS" is on
    val startFull = remember { prefs.get(CalmHomeBooleanKey.RememberFull) && prefs.get(CalmHomeBooleanNonKey.LastShownFull) }
    CalmHomeSwitch(
        enabled = enabled,
        startFull = startFull,
        rememberFull = rememberFull,
        onShowFullChanged = { full -> if (prefs.get(CalmHomeBooleanKey.RememberFull)) prefs.put(CalmHomeBooleanNonKey.LastShownFull, full) },
        calm = { onFullAaps ->
            CalmHomeHost(
                plugin = plugin,
                mainViewModel = mainViewModel,
                graphViewModel = graphViewModel,
                chipsViewModel = chipsViewModel,
                pumpCommunicationStatus = pumpCommunicationStatus,
                authorizationFailedMessage = authorizationFailedMessage,
                autoShowNotificationSheet = autoShowNotificationSheet,
                onAutoShowConsumed = onAutoShowConsumed,
                onAuthorizationFailed = onAuthorizationFailed,
                onNavigate = onNavigate,
                onNotificationActionClick = onNotificationActionClick,
                onQuickLaunchActionClick = onQuickLaunchActionClick,
                onFullAaps = onFullAaps
            )
        },
        stock = stock
    )
}

/**
 * Calm home with its data and the re-hosts (§7). Reads only: the activity's view models and stock flows, plus one
 * [app.aaps.kusi.calmhome.host.CalmHomeSource] snapshot on the stock 30 s tick and on each new reading, mode or bolus.
 */
@Composable
internal fun CalmHomeHost(
    plugin: CalmHomePlugin,
    mainViewModel: MainViewModel,
    graphViewModel: GraphViewModel,
    chipsViewModel: ChipsViewModel,
    pumpCommunicationStatus: PumpCommunicationStatus,
    authorizationFailedMessage: String,
    autoShowNotificationSheet: Boolean,
    onAutoShowConsumed: () -> Unit,
    onAuthorizationFailed: () -> Unit,
    onNavigate: (NavigationRequest) -> Unit,
    onNotificationActionClick: (AapsNotification) -> Unit,
    onQuickLaunchActionClick: (QuickLaunchAction) -> Unit,
    onFullAaps: () -> Unit
) {
    val source = plugin.source
    val context = LocalContext.current
    val ui by mainViewModel.uiState.collectAsStateWithLifecycle()
    val now by graphViewModel.nowTimestamp.collectAsStateWithLifecycle()
    val bgInfo by graphViewModel.bgInfoState.collectAsStateWithLifecycle()
    // C08: the smoothed values the hero shows (bucketed data: every 1-min reading smoothed, else the 5-min grid)
    val bucketed by graphViewModel.bucketedDataFlow.collectAsStateWithLifecycle()
    val bgQualityState by source.bgQualityCheck.stateFlow.collectAsStateWithLifecycle()
    val predictions by graphViewModel.predictionsFlow.collectAsStateWithLifecycle()
    val treatments by graphViewModel.treatmentGraphFlow.collectAsStateWithLifecycle()
    val iob by chipsViewModel.iobUiState.collectAsStateWithLifecycle()
    val cob by chipsViewModel.cobUiState.collectAsStateWithLifecycle()
    val notifications by source.notificationManager.notifications.collectAsStateWithLifecycle()
    val bolusState by source.bolusProgressData.state.collectAsStateWithLifecycle()
    val pumpBanner by pumpCommunicationStatus.statusBannerFlow.collectAsStateWithLifecycle()
    val queueStatus by pumpCommunicationStatus.queueStatusFlow.collectAsStateWithLifecycle()
    val confirmation by mainViewModel.actionConfirmation.collectAsStateWithLifecycle()
    val eatReminderState by mainViewModel.eatReminderState.collectAsStateWithLifecycle()
    val activeScene by mainViewModel.activeSceneState.collectAsStateWithLifecycle()
    val sceneExpired by mainViewModel.sceneExpired.collectAsStateWithLifecycle()
    val sceneChainTarget by mainViewModel.activeSceneChainTargetName.collectAsStateWithLifecycle()
    val masterReachable by mainViewModel.masterReachable.collectAsStateWithLifecycle()
    val masterOrPairedClient by mainViewModel.masterOrPairedClient.collectAsStateWithLifecycle()
    val forecastSetting by source.preferences.observe(CalmHomeBooleanKey.Forecast).collectAsStateWithLifecycle()
    val tirSetting by source.preferences.observe(CalmHomeBooleanKey.TodayInRange).collectAsStateWithLifecycle()
    val darkAtNight by source.preferences.observe(CalmHomeBooleanKey.DarkAtNight).collectAsStateWithLifecycle()
    val insulinOpens by source.preferences.observe(CalmHomeStringKey.InsulinOpens).collectAsStateWithLifecycle()
    // KUSI: calm wizard: the insulin sheet's first screen (the sheet reads it once when it opens)
    val insulinEntry by source.preferences.observe(CalmHomeStringKey.InsulinEntry).collectAsStateWithLifecycle()
    // KUSI: calm wizard (build 1615): the sheet's first tab and its two start values (read once by the sheet when it opens)
    val insulinFirstTab by source.preferences.observe(CalmHomeStringKey.InsulinFirstTab).collectAsStateWithLifecycle()
    val startCarbs by source.preferences.observe(CalmHomeIntKey.StartCarbs).collectAsStateWithLifecycle()
    val startInsulin by source.preferences.observe(CalmHomeStringKey.StartInsulin).collectAsStateWithLifecycle()
    val design = calmDesign(source.preferences)
    val ttPresetsJson by source.preferences.observe(StringNonKey.TempTargetPresets).collectAsStateWithLifecycle()
    val ttPresets = remember(ttPresetsJson) { ttPresetsJson.toTTPresetsWithDisplayName(source.rh) }

    var snapshot by remember { mutableStateOf<CalmHomeSource.Snapshot?>(null) }
    // step 4: which sheet Calm home shows, so More reads its extra state only while it is open
    var openSheet by remember { mutableStateOf(CalmSheet.NONE) }
    val moreOpen = openSheet == CalmSheet.MORE
    val lastBgAt = bgInfo.bgInfo?.timestamp
    // Loop adoption 5: besides the stock 30 s tick, one re-read at the next threshold (stale at 12 min, loop late at
    // 6 min, the end of a pause ...), while Calm home is in the foreground only
    // m3: the timer's time is applied only once the re-read for it has landed, so an age never jumps past a threshold
    // on the old snapshot (no amber or red flash, no sheet closed by a stale loop age)
    var timerTick by remember { mutableLongStateOf(0L) }
    var timerNow by remember { mutableLongStateOf(0L) }
    val effectiveNow = maxOf(now, timerNow)
    LaunchedEffect(now, timerTick, lastBgAt, ui.runningMode, bolusState == null, notifications.size, treatments, ui.tempTargetRecordId, ui.tempTargetState) {
        val tick = timerTick
        snapshot = source.read()
        if (tick > timerNow) timerNow = tick
    }
    // Loop adoption 3: follow a manual bolus to its end (the result line shows the stored amount for 60 s)
    var bolusTracking by remember { mutableStateOf(BolusLifecycle.Tracking()) }
    val manualProgress = bolusState?.takeIf { !it.isSMB && !it.isPriming }
        ?.let { RunningBolus(it.insulin, it.delivered.cU, it.percent, smb = false, stopping = it.stopPressed) }
    LaunchedEffect(manualProgress) { bolusTracking = BolusLifecycle.step(bolusTracking, manualProgress, source.dateUtil.now()) }

    // Safety review M2: the stock notification sheet and pump-activity dialog are not restored after recreation, close
    // when the app goes to the background, and close when a safety state starts while they are open (below)
    var showNotes by remember { mutableStateOf(false) }
    var showPumpActivity by remember { mutableStateOf(false) }
    var notesOpenedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(showNotes) { if (showNotes) notesOpenedAt = source.dateUtil.now() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        showNotes = false
        showPumpActivity = false
    }
    val aapsClient = source.config.AAPSCLIENT
    val stop = { CalmActions.stopBolus(aapsClient, source.clientControlActionDispatcher, source.bolusProgressData, source.commandQueue) }

    // ---- re-hosts (§7): exactly what the stock overview hosts
    ReHost.AuthFailed(ui.showAuthFailedDialog, authorizationFailedMessage) {
        mainViewModel.setShowAuthFailedDialog(false)
        onAuthorizationFailed()
    }
    ReHost.NotificationAutoShow(autoShowNotificationSheet, onShow = { showNotes = true }, onConsumed = onAutoShowConsumed)
    ReHost.Notifications(
        show = showNotes,
        notifications = notifications,
        onDismissSheet = { showNotes = false },
        onDismissNotification = { n -> source.notificationManager.dismiss(NotificationHandle(n.instanceKey)) },
        onNotificationActionClick = onNotificationActionClick
    )
    val pumpBusy = pumpBanner != null || (bolusState?.isSMB == true)
    ReHost.PumpActivity(
        show = showPumpActivity,
        pumpBusy = pumpBusy,
        bolusState = bolusState,
        pumpStatusText = pumpBanner?.text ?: "",
        queueStatusText = queueStatus,
        onStop = stop,
        onDismiss = { showPumpActivity = false }
    )
    ReHost.Confirmation(confirmation, onExecute = { mainViewModel.executeConfirmableAction(it) }, onDismiss = { mainViewModel.dismissActionConfirmation() })

    val appDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hour = remember(now) { Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY) }
    val colors = CalmPalette.pick(appDark, darkAtNight, hour)
    val snap = snapshot
    if (snap == null) {
        // The first read takes a moment: never a fake state, but Full AAPS at once, and after a while a line that AAPS
        // has not answered yet (a stalled read must not leave a blank screen without a way out)
        CalmLoading(colors = colors, onFullAaps = onFullAaps)
        return
    }
    // Each Insulin / Target / carbs control → one stock element, only where this phone's role allows it (cheap reads,
    // re-checked on every recomposition, so a role change shows at the next tick)
    // finding (a): the stock UI's two rules, the role / visibility rule and the configuration's availability
    val router = CalmActions.Router(
        onNavigate = onNavigate,
        allowed = { type -> type.isAvailable(source.visibilityContext) && source.elementAvailability.isAvailable(type) },
        onQuickLaunch = onQuickLaunchActionClick
    )
    val mmol = snap.mmol
    fun toMgdl(v: Double) = if (mmol) v * Constants.MMOLL_TO_MGDL else v
    val curveReadings = remember(bucketed, mmol) { CurveModel.readingsFrom(bucketed, mmol) }
    // C03: UAM, else COB while COB is at least 5 g, else IOB; from its first point
    val forecastPoints = predictions.forecastLine(cob.cobValue).map { CurvePoint(it.timestamp, toMgdl(it.value)) }
    val validCarbs = treatments.carbs.filter { it.isValid }.map { CarbsRecord(it.amount, it.timestamp) }
    // the OK on "Carbs needed" (CarbsAck): every carbs entry the graph has (future parts of extended carbs too, so a part
    // falling due is no new entry) and the newest reading below LOW in the readings (a low while the screen was off)
    val carbsEntries = remember(validCarbs) { validCarbs.map { it.at }.toSet() }
    val lastLowAt = remember(curveReadings) { CarbsAck.lastLowAt(curveReadings) }
    val smbMarks = treatments.marks(BolusType.SMB)
    val last24h = if (tirSetting || moreOpen) remember(now / CurveModel.ANCHOR_STEP_MS, moreOpen) { source.last24h() } else null
    val rawInput = CalmInput(
        now = effectiveNow,
        aps = snap.aps,
        viewingOnly = !masterOrPairedClient,
        mmol = mmol,
        bgMgdl = snap.bgMgdl,
        bgTimestamp = snap.bgTimestamp,
        trend = snap.trend,
        // C19: AAPS's numeric delta (user units) of this very reading, in mg/dL
        deltaMgdl = bgInfo.bgInfo?.takeIf { it.timestamp == snap.bgTimestamp }?.delta?.let { toMgdl(it) },
        bgQuality = source.bgQuality(bgQualityState),
        flatLoop = snap.flatLoop,
        mode = snap.mode,
        modeEndsAt = snap.modeEndsAt,
        pumpSuspended = snap.pumpSuspended,
        lastLoopRun = snap.lastLoopRun,
        appInitialized = snap.appInitialized,
        pumpInitialized = snap.pumpInitialized,
        bolusInQueue = snap.bolusInQueue,
        basal = snap.basal,
        tempBasal = snap.tempBasal,
        profileBasal = snap.profileBasal,
        iob = iob.iobTotal,
        // spec check M6: the chips' first value is not computed yet (app start: empty text), or AAPS has no COB ("n/a"):
        // unknown, drawn "–" on Orbit's discs, never "0"
        iobKnown = iob.text.isNotEmpty(),
        cob = cob.cobValue,
        cobKnown = cob.text.firstOrNull()?.isDigit() == true,
        carbsReq = cob.carbsReq,
        lastBolus = snap.lastBolus,
        bolus = bolusState?.takeIf { !it.isPriming && it.percent < 100 }?.let { RunningBolus(it.insulin, it.delivered.cU, it.percent, it.isSMB, stopping = it.stopPressed) },
        bolusEnd = bolusTracking.end,
        lastCarbs = validCarbs.filter { it.at <= effectiveNow + 60_000L }.maxByOrNull { it.at },
        recordedCarbs = ContextSlot.recordedCarbs(validCarbs, effectiveNow),
        insulinAllowed = router.calculator != null || router.anyAmount != null,
        patchPump = snap.patchPump,
        pod = snap.pod,
        sensor = snap.sensor,
        reservoir = snap.reservoir,
        resWarningU = snap.resWarningU,
        resCriticalU = snap.resCriticalU,
        // C35: the Dash end time is private to its driver; without it the capsule keeps "3d old"
        podStopsAt = null,
        // Loop adoption 9: the same state the stock overview shows its pump-activity button for
        queueWorking = pumpBanner != null,
        notes = notifications.map { Note(it.id, it.level, it.text, it.date) },
        eatReminder = eatReminderState != null,
        target = ui.tempTargetText,
        targetActive = ui.tempTargetState == TempTargetChipState.Active,
        // the scene's name when the active scene set this TT (its scoped record), as the stock chip detects it
        tt = snap.tt?.let { tt ->
            tt.copy(sceneName = activeScene?.takeIf { s -> tt.id > 0 && s.scopedRecords.ttId == tt.id }?.scene?.name)
        },
        ttAllowed = router.ttManagement != null,
        ttPresets = ttPresets,
        profileTargetMgdl = snap.profileTargetMgdl,
        // C06: AAPS's profile name verbatim, only while the stock flag marks the profile modified
        profileText = ui.profileName.takeIf { ui.isProfileModified && it.isNotBlank() },
        forecastSetting = forecastSetting,
        hasPrediction = forecastPoints.isNotEmpty(),
        tirSetting = tirSetting,
        tir24h = last24h?.tirPct,
        carbsEntries = carbsEntries,
        lastLowAt = lastLowAt,
        iobBolus = snap.iobBolus,
        iobBasal = snap.iobBasal,
        eatReminderStartedAt = eatReminderState?.startedAt,
        eatReminderEndsAt = eatReminderState?.endsAt,
        recentReadings = curveReadings.filter { it.t >= effectiveNow - CalmStateMapper.RECENT_READINGS_MS }
    )
    // the OK on "Carbs needed" (CarbsAck) and the dismissals (CHANGE 3, RowDismiss) that hold now, in memory; display only
    val input = plugin.rowDismiss.applied(rawInput)
    val state = remember(input) { CalmStateMapper.map(input) }
    // M2: like Calm home's own sheets ([CalmHome]), the stock notification sheet (full height, over row 1) and the
    // pump-activity dialog close when a safety state starts while they are open. A state that comes with the very
    // notification that opened the sheet (the snapshot lags it by a read) does not close it within NOTES_GRACE_MS.
    val safety = SheetGuard.states(state)
    var lastSafety by remember { mutableStateOf(safety) }
    LaunchedEffect(safety) {
        if (SheetGuard.startedSince(safety, lastSafety)) {
            if (showNotes && source.dateUtil.now() - notesOpenedAt > NOTES_GRACE_MS) showNotes = false
            showPumpActivity = false
        }
        lastSafety = safety
    }
    // Loop adoption 5: wait for the next threshold, then re-read; only while the screen is started (no polling)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val nextAt = CalmTimers.next(input, effectiveNow, ttEnd = state.target.running?.end)
    LaunchedEffect(nextAt, lifecycle) {
        val at = nextAt ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val wait = at - source.dateUtil.now()
            if (wait > 0) delay(wait + 50L)
            timerTick = source.dateUtil.now()
        }
    }
    val curve = CurveData(
        now = effectiveNow,
        readings = curveReadings,
        forecast = forecastPoints,
        boluses = treatments.marks(BolusType.NORMAL),
        smbs = smbMarks,
        carbs = validCarbs.map { CurveMark(it.at, it.grams) },
        tt = state.target.running?.let { CurveTt(it.start, it.end, it.lowMgdl, it.highMgdl) },
        forecastSetting = forecastSetting,
        bolusRunning = manualProgress != null && manualProgress.percent < 100,
        runningPlanned = manualProgress?.total
    )
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { CalmFormat(locale) { t -> source.dateUtil.timeString(t) } }
    val cgm = remember { CalmActions.findCgmApp(context.packageManager) }
    val viewingOnly = state.viewingOnly

    // ---- step 4: More → Loop and pump through the stock running-mode view model, the same instance the stock
    // RunningModeScreen gets (the activity's, by its default key and the activity's Metro factory)
    val activity = remember(context) { context.findComponentActivity() }
    val runningModeVm = remember(activity) {
        activity?.let { a -> lazy { ViewModelProvider(a)[RunningModeManagementViewModel::class.java] } }
    }
    val runningModeLazy = runningModeVm.takeIf { !viewingOnly && router.runningModeAllowed }
    val loopPump = if (moreOpen && runningModeLazy != null) {
        val vm = runningModeLazy.value
        LaunchedEffect(vm) { vm.loadState() }
        val rm by vm.uiState.collectAsStateWithLifecycle()
        LoopPump.offer(rm.currentMode, rm.currentModeText, rm.allowedNextModes, rm.tempDurationStep15mAllowed, rm.tempDurationStep30mAllowed, rm.isLoading)
    } else null
    // ---- More → Last 24 h (C31): the widgets' numbers; Pause 1 h's sub-line (C32); Glance's last SMBs (C33)
    val more = MoreData(
        loopPump = loopPump,
        reservoir = snap.reservoir,
        last24h = last24h,
        lowTemp = Last24hRules.lowTemp(snap.tempBasal, snap.profileBasal),
        recentSmbs = Last24hRules.recentSmbs(smbMarks, effectiveNow)
    )
    val ttAllowedForFlow = router.ttManagement != null
    val flowHooks = remember(ttAllowedForFlow) {
        InsulinFlowHooks(
            backend = plugin.insulinFlow,
            scope = plugin.insulinFlow.appScope,
            gate = protectionGate(source.protectionCheck, ElementType.BOLUS_WIZARD),
            penGate = protectionGate(source.protectionCheck, ElementType.INSULIN),
            ttAllowed = ttAllowedForFlow
        )
    }
    // finding (a): every path to a stock element goes through the router, so the stock UI's rules apply to all of them
    val callbacks = CalmCallbacks(
        onFullAaps = onFullAaps,
        // the Loop segment and "Check loop" open the Loop status sheet ([CalmHome]); Modes inside it is router.modes
        onLoop = {},
        onPod = router.openPod.takeUnless { viewingOnly },
        onSensor = cgm?.let { app -> { CalmActions.openCgmApp(context, app); Unit } },
        onOpenPod = router.openPod.takeUnless { viewingOnly },
        onCheckLoop = {},
        onResume = router.runningMode.takeUnless { viewingOnly },
        onOpenCgm = cgm?.let { app -> { CalmActions.openCgmApp(context, app); Unit } },
        cgmAppName = cgm?.label,
        onStopBolus = stop,
        stopEnabled = bolusState?.stopDeliveryEnabled != false && bolusState?.stopPressed != true,
        onOpenNotes = { showNotes = true },
        onCalculator = router.calculator.takeUnless { viewingOnly },
        onAnyAmount = router.anyAmount.takeUnless { viewingOnly },
        onCarbs = router.carbs.takeUnless { viewingOnly },
        // CHANGE 3: a swipe, the OK (Carbs needed, LOW) or TalkBack's Hide hides that row (RowDismiss, display only); the
        // CARBS kind dismisses AAPS's in-app CARBS_REQUIRED note once the Undo strip ended without Undo, nothing else
        onDismissRow = { row -> plugin.rowDismiss.dismiss(row, input) },
        onUndoDismiss = { kind -> plugin.rowDismiss.undo(kind) },
        onStripEnd = { kind -> plugin.rowDismiss.stripEnded(kind, source.notificationManager) },
        onShowHidden = { kind -> plugin.rowDismiss.undo(kind) },
        insulinOpens = CalmActions.InsulinOpens.of(insulinOpens),
        insulinEntry = CalmActions.InsulinEntry.of(insulinEntry),
        insulinFirstTab = CalmActions.InsulinFirstTab.of(insulinFirstTab),
        // R11-6: an exact match of the stored values only (an unknown or out-of-range value is off)
        insulinStart = SheetBStart(StartValueRules.carbsStart(startCarbs), StartValueRules.insulinStart(startInsulin)),
        onTtManagement = router.ttManagement.takeUnless { viewingOnly },
        onTtPreset = router.ttPreset.takeUnless { viewingOnly },
        onModes = router.modes.takeUnless { viewingOnly },
        onRunningMode = runningModeLazy?.let { lazyVm ->
            { cmd ->
                LoopPump.run(cmd, LoopPump.PROTECTION, source.protectionCheck::requestProtection) { mode, action, minutes ->
                    lazyVm.value.executeAction(mode, action, minutes)
                }
            }
        },
        onBgCheck = router.bgCheck.takeUnless { viewingOnly },
        onNote = router.note.takeUnless { viewingOnly },
        onSensorInsert = router.sensorInsert.takeUnless { viewingOnly },
        onScenes = router.scenes.takeUnless { viewingOnly },
        onProfile = router.profile.takeUnless { viewingOnly },
        onCalmSettings = router.calmSettings,
        onDbCopy = router.dbCopy, // KUSI: db-export
        // KUSI: insulin flow. Only where both stock elements are allowed; the stock protection runs at the same moments
        // as the stock calculator (BOLUS_WIZARD before the sheet) and insulin dialog (INSULIN before the lock view's pen)
        insulinFlow = flowHooks.takeUnless { viewingOnly || router.calculator == null || router.anyAmount == null }
    )
    CalmHome(
        state = state,
        curve = curve,
        colors = colors,
        format = format,
        callbacks = callbacks,
        eatReminder = {
            EatReminderBanner(
                state = eatReminderState,
                onStop = mainViewModel::stopEatReminder,
                onExtend = mainViewModel::extendEatReminder,
                controlsEnabled = masterReachable
            )
        },
        sceneBanner = {
            ActiveSceneBanner(
                activeState = activeScene,
                expired = sceneExpired,
                onEndClick = { mainViewModel.requestSceneDeactivation() },
                onDismiss = { mainViewModel.dismissExpiredScene() },
                formatDuration = mainViewModel::formatDuration,
                endEnabled = masterReachable,
                chainTargetName = sceneChainTarget
            )
        },
        pumpActivity = {
            PumpActivityFab(visible = pumpBusy, bolusState = bolusState, onClick = { showPumpActivity = true })
        },
        more = more,
        glance = snap.glance,
        onSheetChanged = { openSheet = it },
        device = design
    )
}

/**
 * The setting "Design" (`kusi_calm_home_design`), live: the stored value as the hero device, observed like every Calm
 * home setting, so a change in the settings shows on the next frame without a restart. An unknown value is Family.
 */
@Composable
internal fun calmDesign(preferences: Preferences): HeroDevice {
    val stored by preferences.observe(CalmHomeStringKey.Design).collectAsStateWithLifecycle()
    return HeroDevice.of(stored)
}

/** The activity behind a (possibly wrapped) context, null in a preview */
private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper    -> baseContext.findComponentActivity()
    else                 -> null
}

/**
 * The AAPS forecast line (C03): UAM if the last run has one, else COB while COB is at least [CalmStateMapper.COB_MIN_G]
 * g, else IOB. Never a line computed here.
 */
internal fun List<BgDataPoint>.forecastLine(cobGrams: Double?): List<BgDataPoint> {
    val uam = filter { it.type == BgType.UAM_PREDICTION }
    val cob = if ((cobGrams ?: 0.0) >= CalmStateMapper.COB_MIN_G) filter { it.type == BgType.COB_PREDICTION } else emptyList()
    return uam.ifEmpty { cob }.ifEmpty { filter { it.type == BgType.IOB_PREDICTION } }.sortedBy { it.timestamp }
}

private fun TreatmentGraphData.marks(type: BolusType): List<CurveMark> =
    boluses.filter { it.isValid && it.bolusType == type }.map { CurveMark(it.timestamp, it.amount) }

/** M2: a safety state within this long after the notification sheet opened does not close it (it came with the note) */
internal const val NOTES_GRACE_MS = 5_000L

/**
 * KUSI: insulin flow. The stock protection of [element], exactly as the stock `navigateProtected` asks for it: no
 * prompt for NONE, else the hierarchical authorization at the element's level; [open] runs only when it is granted.
 */
internal fun protectionGate(protectionCheck: ProtectionCheck, element: ElementType): (open: () -> Unit) -> Unit = { open ->
    val min = element.protection
    if (min == ProtectionCheck.Protection.NONE) open()
    else protectionCheck.requestAuthorization(min) { result -> if (result.grantedLevel != null) open() }
}
