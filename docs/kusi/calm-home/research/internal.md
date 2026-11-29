# Simple home: internal inventory of the AAPS 4.x start screen

Role: internal inventory (read-only). What the 4.x overview shows and offers today, which data and action
APIs a second, optional "simple" start screen can use, which Compose parts can be reused, how such a screen
can be added additively, and a classification of every piece of information and every control.

## 0. Source

- Code read: branch `integration/kusi-4.0.0-r6`, HEAD `3f027ac025`. Compared with `integration/kusi-4.0.0-r3`
  (`953f410f54`): `git diff r3..r6` is empty for `ui/`, `appshell/`, `core/interfaces/` and
  `ComposeMainActivity.kt`, so everything below holds for both. Nothing was built, changed or committed.
- Not yet merged into r6, but relevant: `kusi/4.0.0-r8-quicklaunch` turns the owner's 3.4 overview buttons into
  the 4.x quick-launch toolbar once (Insulin, Carbs, Bolus wizard, toolbar config gear), and
  `kusi/4.0.0-r7-display-settings` carries the 3.4 graph setup over.
- All paths below are relative to the repository root.

## 1. Summary

1. The start screen is one route, `AppRoute.Main` ("main"). `ComposeMainActivity` hands it to the shared nav graph
   as a slot (`overview = { OverviewScreen(...) }`), and `startDestination = AppRoute.Main.route`. Nothing else in
   the app navigates *to* `main`. That makes the slot the natural place for a thin kusi hook.
2. Every insulin, carbs, temp target and loop-mode action already goes through one prepare, confirm and commit spine
   (`BatchExecutor` / `WizardExecutor`). The master caps the amount, applies constraints, checks the running mode
   and the pump, pauses SMBs and writes the confirmation lines. The simple screen can reuse it without writing any
   dosing code: it only needs `NavigationRequest`s and `QuickLaunchAction`s that already exist.
3. Several things a replacement screen must host itself because the stock overview hosts them, not the app root:
   the **authorization-failed dialog** (app protection; without it a failed PIN would not close the app), the
   **auto-open of the notification sheet** for IMPORTANT and URGENT notifications, the **SMB activity** button and
   dialog, and the **action confirmation dialog** (scenes, automations). The app root already hosts the global
   dialogs (all bolus and temp-target confirmations), the progress overlay for a manual bolus with Stop, protection
   prompts and snackbars. These stay on any screen.
4. The 4.x overview does **not show how old the last loop run is**. It shows only the running-mode icon. The owner's
   watch faces show "Loop 15'". The simple screen needs it, from `loop.lastRun?.lastAPSRun` (same rule as
   `KusiWearLoopRunAt`).
5. The kusi widgets module already contains pure, unit-tested logic the simple screen should share:
   `WidgetLogic` (freshness and stale rules, bolus locks, basal chip state, TT minutes left, decimal comma,
   current ISF), `WidgetBolusFlow` (quick bolus through `BatchExecutor`, switched off by build flag) and
   `WidgetStatsCache` (TIR and TDD).
6. Name clash: stock AAPS already has a **"Simple mode"** (`BooleanKey.GeneralSimpleMode`, key `simple_mode`,
   default true, synced in both directions with clients). It hides settings and fixes the graphs. The new screen
   must not be called "Simple mode". Use for example "Calm home" or "Kusi home".
7. Decimal separator: 4.x formats through `NumberFormat` with the current locale, so with AAPS set to English the
   full app probably shows "7.1". The kusi widget hardcodes `Locale.GERMANY` ("7,1"). The simple screen must pick
   one on purpose. The brief says comma. Check on the device.

## 2. What the current start screen shows (phone portrait)

Assembly chain: `ComposeMainActivity.AppContent` passes `overview = { OverviewScreen(...) }`
(`app/src/main/kotlin/app/aaps/ComposeMainActivity.kt:524`). That is
`ui/.../compose/main/OverviewScreen.kt` (assembly), then `main/MainScreen.kt` (drawer, top and bottom bars,
sheets), then `overview/OverviewScreen.kt` (layout switch), then `overview/OverviewScreenStacked.kt` on the S24
(384 x 832 dp, portrait). `ui/...` stands for `ui/src/commonMain/kotlin/app/aaps/ui/`.

From top to bottom, as on the device:

| # | Element | Content | Source |
|---|---|---|---|
| 1 | Top bar | Menu (drawer), search field, settings gear | `main/MainTopBar.kt` |
| 2 | Version label | e.g. "4.0.0-aisf3.2.1 (81dc)" in red, top right | `main/VersionOverlay.kt` |
| 3 | Scene banner | only while a scene runs: name, remaining time, End | `scenes/ActiveSceneBanner.kt` |
| 4 | "Time to eat" banner | only while the eat reminder runs: Stop, +5 min | `overview/EatReminderBanner.kt` |
| 5 | BG ring (126 dp) | BG value coloured by range (low, in range, high), trend as arc position with 1 to 3 triangles, delta above, age below ("33m ago", seconds below 2 min), struck through when older than 9 min | `overview/BgInfoSection.kt`, data `GraphViewModel.bgInfoState` |
| 6 | Running-mode chip | icon only (closed, LGS, open, disabled, suspended, disconnected, superbolus) with remaining time for temporary modes. AutoISF fork: SMB triangle, hollow when the last run blocked SMB | `chips/RunningModeChip.kt` |
| 7 | Profile chip | profile name, star when modified, progress for a timed switch | `chips/ProfileChip.kt` |
| 8 | Temp-target chip | target (profile target when no TT, "adjusted" when the APS moved it), remaining time, colour by reason | `chips/TempTargetChip.kt` |
| 9 | TBR chip | current basal U/h (AutoISF fork), high or low colour, % of profile when a TBR runs | `chips/TbrChip.kt` |
| 10 | IOB and COB chips | IOB (bolus + basal). COB only when > 0 or carbs are required ("16 g required", blinking icon) | `chips/IobCobChips.kt` |
| 11 | Sensitivity row | autosens ratio, ISF from and to with a step arrow, "AutoISF" label | `overview/SensitivityChipBlock.kt` |
| 12 | AutoISF chip | pinned factors (e.g. final, iobTH). Opens to acce, bg, pp, dura, final, iobTH and the version. Long press opens the APS screen | `chips/AutoIsfChip.kt` |
| 13 | Status lights row | cannula or patch (pod) age, insulin age (hidden for patch pumps), reservoir (Dash "50+ U" while it is at least 50), sensor age, pump battery (not for Dash). Coloured by warn and critical thresholds. Opens to rows with action buttons | `overview/OverviewStatusSection.kt`, `statusLights/StatusViewModel.kt` |
| 14 | Client status card | AAPSClient only | `aapsClient/AapsClientStatusCard.kt` |
| 15 | Treatment belt | markers for bolus, carbs, notes, running-mode segments | `graphs/TreatmentBeltGraphCompose.kt` |
| 16 | BG graph | readings, 5-min buckets coloured by range, target line, predictions (IOB, COB, aCOB, UAM, ZT), AutoISF BG parabola, activity overlay, treatment markers. Pinch zoom (30 min to 24 h, default 6 h), scroll, long press to inspect, edit pencil | `graphs/BgGraphCompose.kt`, `graphs/GraphsSection.kt` |
| 17 | IOB / BAS graph | IOB plus basal, flipped (fixed) | `graphs/GraphsSection.kt` |
| 18 | Secondary graphs | up to 5, user configured (COB, deviations, ratio, dev slope, var sens, HR, steps, AutoISF factors ...), "Add graph" | `graphs/SecondaryGraphCompose.kt` |
| 19 | Calculation progress | 4 dp bar at the top while IOB and graph data are recalculated | `overview/OverviewScreen.kt:288` |
| 20 | Pump activity button | floating, only while the pump communicates or an SMB is delivered. Opens a dialog with Stop | `core/ui/.../pump/PumpActivityFab`, `PumpActivityDialog` |
| 21 | Notifications button | floating bell, count, colour of the highest level. Opens the notification sheet (dismiss, action). Opens by itself on resume when something is IMPORTANT or URGENT | `notificationsSheet/NotificationFab.kt`, `NotificationBottomSheet.kt` |
| 22 | Quick-launch toolbar | user tiles. Owner after r8: Insulin, Carbs, Bolus wizard, gear | `quickLaunch/QuickLaunchToolbar.kt` |
| 23 | Bottom navigation | Treatments (badge = quick wizard count), Scenes (only if any), Manage, then conditional: pump setup (pump not initialised or suspended), BG source (BG quality FLAT or DOUBLED), Objectives (progress), Loop (open-loop suggestion waiting), Permissions (missing) | `main/MainNavigationBar.kt` |

Also there: the drawer (Treatments history, History browser, Statistics, Profile helper, Maintenance, Setup
wizard, Configuration, About, Exit) in `main/MainDrawer.kt`, search results as an overlay, and a short-window
"preview mode" (height below 500 dp) that hides the bars.

## 3. Every control on the start screen today

Protection: B = BOLUS protection (PIN or biometric if the user set one), P = PREFERENCES, none = no prompt.

| Control | What it opens or does | Protection | Path |
|---|---|---|---|
| Running-mode chip | Running-mode screen: Closed, LGS, Open, Disable loop; Suspend 1, 2, 3, 10 h; Disconnect pump 15, 30 min, 1, 2, 3 h; Resume, Reconnect. Master-authored confirm | B | `ElementType.RUNNING_MODE` → `runningMode/RunningModeScreen.kt` |
| Profile chip | Profile management, PLAY or EDIT by protection level. Activation is a separate screen with %, time shift, duration | B | `PROFILE_MANAGEMENT` |
| TT chip | TT management: preset carousel, editor, activate, cancel (each through `BatchExecutor` + confirm) | B | `TEMP_TARGET_MANAGEMENT` |
| TBR chip | info dialog (running TBR or profile basal) | none | `MainViewModel.showTbrInfo` |
| IOB chip | info dialog (bolus IOB, basal IOB, total) | none | `ChipsViewModel.showIobInfo` |
| AutoISF chip | tap opens or closes, tap a value to pin, long press opens the APS screen | none | `chips/AutoIsfChip.kt` |
| Status row | opens; settings gear (thresholds sheet); buttons Sensor insert, Pod or cannula change (fill), Insulin change, Battery change | fill, cannula B; others none | `OverviewStatusSection.kt` |
| Graph | pinch, scroll, long press inspect, edit series sheet, add graph | none | `GraphsSection.kt` |
| Pump activity button | dialog with progress and Stop (`commandQueue.cancelAllBoluses`) | none | `OverviewScreen.kt` |
| Notifications button | sheet: dismiss one, action (master password, identification, AAPS folder) | none | `handleNotificationAction` |
| Scene banner | End scene (confirm), dismiss expired | B via VM | `MainViewModel.requestSceneDeactivation` |
| Eat banner | Stop, +5 min | none | `MainViewModel.stopEatReminder` / `extendEatReminder` |
| Toolbar tiles | static element, quick wizard, automation, TT preset, profile, scene, plugin | as the element, TT preset B, profile B | `appshell/.../ElementNavigation.kt:205` |
| Treatments (nav) | sheet: CGM app, Calibration, Treatment (insulin + carbs), Insulin, Carbs, Calculator (bolus wizard), quick wizard entries | B for dosing | `treatmentsSheet/TreatmentBottomSheet.kt` |
| Scenes (nav) | sheet: scenes and user automations to run now (confirm), edit scenes | B | `scenesSheet/ScenesBottomSheet.kt` |
| Manage (nav) | sheet: Profile, Insulin, Temp target, Quick wizard, Scenes, Automation, Food, Site rotation, Pump, Authorized clients or Pair; device: Sensor insert, Fill, Battery change; basal: Temp basal / cancel, Extended bolus / cancel; careportal: BG check, Note, Exercise, Question, Announcement; pump custom actions | per element | `manageSheet/ManageBottomSheet.kt` |
| Pump setup (nav) | pump plugin screen (Dash: pod status, expiry, Silence alerts, pod activation and deactivation) | none | `NavigationRequest.Plugin` |
| BG source (nav) | BG source plugin screen | none | same |
| Objectives (nav) | objectives screen (restrictions are off in the kusi build) | none | same |
| Loop (nav) | open-loop accept sheet | B | `MainViewModel.performLoopAccept` |
| Permissions (nav) | permissions sheet | none | `PermissionsViewModel` |
| Top bar | drawer, search (settings, dialogs, plugins, wiki), settings | settings P | `MainTopBar.kt` |

## 4. Hosts: what stays on any screen, and what a replacement must re-host

App level, unaffected by which screen is shown:
- `appshell/.../AapsAppRoot.kt`: `GlobalDialogHost` (every `EventShowDialog`, including all master-authored
  bolus, quick wizard, TT and profile confirmations), `BolusProgressOverlay` (manual bolus progress with Stop,
  **returns early for SMB**), `ProtectionHost`, `GlobalSnackbarHost`, client pending dialog, splash, first-run
  setup wizard.
- `ComposeMainActivity`: `alarmNotificationManager.unansweredAlarmIntent()` in `onStart` (brings the full-screen
  alarm back), APPLICATION protection in `refreshOnResume`, the permissions sheet in `AppContent`, keep screen on
  (`BooleanKey.OverviewKeepScreenOn`), the kusi widget wizard hooks.

Hosted inside the stock overview (a replacement that does not compose the stock overview must host these too):

| Item | Where | Why it matters |
|---|---|---|
| Authorization-failed dialog (`state.showAuthFailedDialog`, then `finish()`) | `main/OverviewScreen.kt:176` | **Security.** Without it a failed or cancelled app PIN would leave the app open |
| Auto-open of the notification sheet (`autoShowNotificationSheet`, set on resume when any notification is IMPORTANT or higher) | `overview/OverviewScreen.kt:134` | important pump and loop notices must come up by themselves |
| Pump activity button and dialog (SMB running, pump communicating, Stop) | `overview/OverviewScreen.kt:305` | the global overlay skips SMB |
| Action confirmation dialog (`mainViewModel.actionConfirmation`: automations, scenes, scene end) | `main/MainScreen.kt:556` | only needed if the simple screen offers scenes or automations |
| Manage sheet delivery-error alarm (`onActionsError` → `runAlarm`) | `main/OverviewScreen.kt:166` | only if Manage actions are offered |
| Maintenance dialogs, About | `main/MainScreen.kt` | only reachable from the drawer, i.e. full screen |

## 5. State and data APIs a new screen can read

All of these already exist and are already computed for the overview. Reusing them costs nothing extra.
Activity-scoped view models must be **passed in**: inside the NavHost, `LocalViewModelStoreOwner` is the back stack
entry, so `metroViewModel()` there would make new instances (and `GraphViewModel` / `ChipsViewModel` are assisted
and need the `OverviewDataCache`).

| Data | API | Updates | Notes |
|---|---|---|---|
| BG, text, range, trend, delta, short and long average delta, timestamp, outdated | `GraphViewModel.bgInfoState: StateFlow<BgInfoUiState>` (`BgInfoData` + `timeAgoText`) | each reading + 1 s ticker | `isOutdated` = older than 9 min. `bgText` is already formatted in user units |
| BG readings, 5-min buckets, predictions | `GraphViewModel.bgReadingsFlow`, `bucketedDataFlow`, `predictionsFlow` (`List<BgDataPoint>`) | each calculation | 24 h window, `derivedTimeRange`, `nowTimestamp` (30 s) |
| Graph extras | `treatmentGraphFlow`, `targetLineFlow`, `basalGraphFlow`, `epsGraphFlow`, `runningModeGraphFlow`, `bgParabolaGraphFlow`, `chartConfigFlow` (high and low mark) | each calculation | |
| IOB | `ChipsViewModel.iobUiState` (`text`, `iobTotal`) | IOB graph + 2.5 min | bolus + basal IOB, already formatted ("3.85 U") |
| COB, carbs required | `ChipsViewModel.cobUiState` (`text`, `cobValue`, `carbsReq`) | same | carbsReq only after the last carbs entry |
| ISF, autosens | `ChipsViewModel.sensitivityUiState` (`asText`, `isfFrom`, `isfTo`, `isfStep`, `ratio`, `autoIsf`) | after each loop run | |
| AutoISF factors | `ChipsViewModel.autoIsfFactorsUiState` | 10 s + each calculation | display only |
| Running mode, remaining, progress | `MainViewModel.uiState`: `runningMode: RM.Mode?`, `runningModeText`, `runningModeRemaining`, `runningModeProgress` | 30 s ticker + DB | `RM.Mode`: CLOSED_LOOP, CLOSED_LOOP_LGS, OPEN_LOOP, DISABLED_LOOP, SUPER_BOLUS, DISCONNECTED_PUMP, SUSPENDED_BY_PUMP, SUSPENDED_BY_USER, SUSPENDED_BY_DST. `isLoopRunning()`, `pausesLoopExecution()` |
| Allowed next modes | `Loop.allowedNextModes()` (suspend) | on demand | the running-mode screen shows only these |
| Last loop run | `Loop.lastRun?.lastAPSRun` (in memory, **no flow**) | needs a ticker | null after an app start until the first run. Rule: `KusiWearLoopRunAt.of` (`plugins/sync/.../kusi/KusiWearLoopRunAt.kt`). Watch: warn 7', red 15' |
| Loop result | `Loop.lastRun?.request` as `RT`: `eventualBG`, `targetBG`, `carbsReq`, `units` (SMB), `variable_sens`, `predBGs`, `reason` | per run | for "predicted low" or current ISF (as in `WidgetLogic.currentIsf`) |
| SMB on, SMB blocked | `MainUiState.smbEnabled`, `smbBlocked` | | `OverviewDisplayRules.smbBlocked` |
| TBR | `MainUiState.tbrState` (NONE, HIGH, LOW), `tbrRate`, `tbrPercent` | 30 s + DB | `WidgetLogic.basalState` gives the owner's "only when deviating" chip (zero, high, low, paused, SMB hint) |
| Profile | `MainUiState.profileName` (with remaining time), `isProfileModified`, `profileProgress`, `isProfileLoaded` | | `ProfileDisplayData.percentage` in the cache |
| Temp target | `MainUiState.tempTargetText`, `tempTargetState` (None, Adjusted, Active), `tempTargetProgress`, `tempTargetReason` | 30 s + DB | text when Active, e.g. "6.5 (45')" |
| TT presets | `preferences.get(StringNonKey.TempTargetPresets).toTTPresetsWithDisplayName(rh)` → `TTPreset(id, reason, targetValue, duration, ...)` | | fixed presets: Eating Soon, Activity, Hypo |
| Quick wizard entries | `MainUiState.quickWizardItems` (`guid`, `buttonText`, `detail`, `isEnabled`, `disabledReason`) | 30 s + changes | already checked against constraints, pump state, time window |
| Pump state | `activePlugin.activePump`: `isInitialized()`, `isSuspended()`, `isConnected()`, `isBusy()`, `reservoirLevel`, `batteryLevel`, `lastBolusTime`, `lastBolusAmount`, `lastDataTime` (StateFlows) | | Dash expiry and hard end only in the Dash screen (`DashOverviewViewModel`, pump-internal state). No generic API |
| Status lights | `StatusViewModel.uiState`: `sensorStatus`, `insulinStatus`, `cannulaStatus` (pod), `batteryStatus` as `StatusItem` (age, `ageStatus`, level, `levelStatus` NORMAL, WARNING, CRITICAL) | 60 s + TE, pump levels | thresholds `IntKey.Overview*Warning/Critical` |
| Bolus running | `BolusProgressData.state: StateFlow<BolusProgressState?>` (`insulin`, `isSMB`, `percent`, `delivered`, `stopPressed`) | live | |
| Pump communication | `PumpCommunicationStatus.statusBannerFlow`, `queueStatusFlow` | live | built in the activity |
| Notifications, alarms | `NotificationManager.notifications: StateFlow<List<AapsNotification>>` (`id`, `text`, `level`, `sound`, `actions`) | live | levels URGENT (alarm, sound, full screen) < IMPORTANT < NORMAL < LOW < INFO < ANNOUNCEMENT. Posted with an alarm sound, for example: PUMP_UNREACHABLE, BG_READINGS_MISSED, LOOP_NOT_RUNNING (kusi watchdog), BOLUS_DELIVERY_FAILED; pod: OMNIPOD_POD_FAULT, OMNIPOD_POD_ALERTS, OMNIPOD_UNCERTAIN_SMB; CARBS_REQUIRED |
| BG quality | `BgQualityCheck.stateFlow` (UNKNOWN, FIVE_MIN_DATA, RECALCULATED, DOUBLED, FLAT = no change for 45 min), `stateDescription()` | | the overview warns only for FLAT or DOUBLED |
| Permissions | `PermissionsViewModel.uiState.hasAnyMissing` | | |
| Calculation progress | `MainViewModel.calcProgressFlow` (0..100) | | |
| Open-loop suggestion | `LoopActionViewModel.uiState.actionAvailable` | | |
| Scene, eat reminder | `MainViewModel.activeSceneState`, `sceneExpired`, `eatReminderState` | | |
| Client gating | `MainViewModel.masterOrPairedClient`, `masterReachable`, `LocalClientRole` | | always true on the owner's phone (master), keep the same gates |
| Plain BG helpers | `LastBgData` (`lastBg()`, `isLow()`, `isHigh()`, `isActualBg()`) | | used by the kusi widgets |
| Kusi pure logic | `kusi/widgets/.../WidgetLogic.kt` | | `freshness` (fresh, stale at 12 min, no data at 30 min), `lastRange`, `bolusBlock` (pump, suspended, bolus running, no BG, stale, low < 3.9, bolus < 60 s ago, amount), `wizardBlock`, `basalState`, `ttMinutesLeft`, `currentIsf`, `decimal` (German comma) |
| TIR, TDD | `kusi/widgets/.../WidgetStatsCache.kt` | | only for an optional "today" line |

## 6. Action paths: what each button may call (all existing, all with confirm)

| Action | Call from the simple screen | Path that runs | Protection | Confirm |
|---|---|---|---|---|
| Insulin (manual amount) | `onNavigate(NavigationRequest.Element(ElementType.INSULIN))` | `InsulinDialogScreen` (BG, IOB, COB header + increment buttons) → `BatchExecutor.prepare` (master caps, constraints, running mode, pump, SMB pause) → master lines → `commit` | B | yes, the master's lines, auto-close at the SMB pause end |
| Bolus wizard | `Element(BOLUS_WIZARD)` | `WizardDialogScreen` → `WizardExecutor` | B | yes |
| Carbs | `Element(CARBS)` | `CarbsDialogScreen` → `BatchExecutor` | B | yes |
| Insulin + carbs | `Element(TREATMENT)` | `TreatmentDialogScreen` | B | yes |
| Quick wizard entry (e.g. "Meal 40 g") | `NavigationRequest.QuickWizard(guid)` or `QuickLaunchAction.QuickWizardAction(guid)` | `MainViewModel.executeQuickWizard` → prepare, confirm, commit | B | yes |
| TT preset in one tap (Eating Soon, Activity, Hypo) | `onQuickLaunchActionClick(QuickLaunchAction.TempTargetPreset(presetId))` | `guarded(BOLUS)` → `MainViewModel.requestTempTargetPresetConfirmation` → `BatchExecutor` → `EventShowDialog.OkCancel` → `commit` | B | yes |
| TT custom or cancel | `Element(TEMP_TARGET_MANAGEMENT)` | `TempTargetManagementScreen` (`activateWithEditorValues`, `cancelActive`, both through `BatchExecutor`) | B | yes |
| Suspend, disconnect, resume, loop mode | `Element(RUNNING_MODE)` | `RunningModeScreen` → `RunningModeManagementViewModel.executeAction` → master-authored confirm | B | yes |
| Stop a bolus | manual: global overlay. SMB: `commandQueue.cancelAllBoluses(null)` as in `MainScreen` / `PumpActivityDialog` | | none | no (Stop is safe) |
| Silence pod alerts, pod change | `Element(PUMP)` (Dash screen) | `CommandSilenceAlerts` in the Dash plugin | none | Dash dialogs |
| Accept open-loop suggestion | `mainViewModel.performLoopAccept()` | `loop.acceptChangeRequest` | B | |
| Profile switch preset | `QuickLaunchAction.ProfileAction(name, %, minutes)` | `requestProfileConfirmation` → `BatchExecutor` | B | yes |
| Fixed-amount quick bolus (0.5 or 1.0 U) | kusi `WidgetBolusFlow` (same `BatchExecutor` path + kusi locks) | | own prompt | yes; **compiled off** (`KusiWidgets.QUICK_BOLUS_ENABLED` = `BuildConfig.KUSI_QUICK_BOLUS`, false unless built with `-Pkusi.widget.quickBolus=true`) until the supervised device test listed in `KUSI_PATCHES.md` "Before QUICK_BOLUS_ENABLED is switched on" |
| Open full AAPS | show the stock `OverviewScreen` (see 8) | | none | |

Tap counts from the simple screen: insulin is 1 tap to the stock dialog, then amount and confirm. A TT preset is
1 tap, then confirm. **Suspend the loop**: tap the loop indicator (1), protection prompt if set, then "1h" in the
Suspend card (2), then the master-authored confirm. That is two taps to the control plus the safety confirm,
which meets the "at most two taps" rule as long as the loop indicator itself is the entry point.

## 7. Reusable Compose parts

Public (usable from a kusi module):

| Part | File | Use on the simple screen |
|---|---|---|
| `BgInfoSection(bgInfo, timeAgoText, size, showTimeAgo)` | `overview/BgInfoSection.kt` | ring with value, delta, age. Size is a parameter. Strike-through for outdated |
| `BgGraphCompose(viewModel, bgOverlays, scrollState, zoomState, derivedTimeRange, nowTimestamp, ...)` | `graphs/BgGraphCompose.kt` | BG curve with chosen overlays (e.g. none, or PREDICTIONS) and its own scroll and zoom state |
| `GraphsSection(graphViewModel, isSimpleMode, ...)` | `graphs/GraphsSection.kt` | whole graph stack. `isSimpleMode = true` gives BG + IOB/BAS + COB (too much for this screen) |
| `TreatmentBeltGraphCompose` | `graphs/TreatmentBeltGraphCompose.kt` | markers, if wanted |
| `RunningModeChip`, `ProfileChip`, `TempTargetChip`, `TbrChip`, `IobCobChipsRow`, `SensitivityChipBlock`, `AutoIsfChip` | `overview/chips/` | detail sheet, or as models for a calmer style |
| `OverviewStatusSection` | `overview/OverviewStatusSection.kt` | status lights in a detail sheet |
| `NotificationFab`, `NotificationBottomSheet` | `notificationsSheet/` | notification list |
| `PumpActivityFab`, `PumpActivityDialog` | `core/ui/.../compose/pump/` | SMB running, Stop |
| `TreatmentBottomSheet`, `ManageSheetHost`, `ScenesBottomSheet`, `LoopActionBottomSheet` | `treatmentsSheet/`, `manageSheet/`, `scenesSheet/`, `loopSheet/` | ready-made "More" sheets |
| `EatReminderBanner`, `ActiveSceneBanner`, `OverviewBannerCard` | `overview/`, `scenes/` | banners |
| `QuickLaunchToolbar` | `quickLaunch/` | if the owner's toolbar should appear |
| `OkDialog`, `OkCancelDialog`, `ThreeButtonDialog` | `core/ui/.../compose/dialogs/` | re-hosted dialogs |
| Theme | `AapsTheme.generalColors` (bgLow, bgInRange, bgHigh, statusNormal, statusWarning, statusCritical), `AapsTheme.elementColors`, `AapsSpacing` | consistent colours |

Internal to `:ui` (not usable from a kusi module without a core change): `IobChip`, `CobChip`,
`SensitivityChip`, `StatusSectionContent`, `BolusProgressOverlay` (appshell). Use the public wrappers, or draw new
ones from the same `UiState` data.

Stock dialogs reachable as routes (they come back to `main` on Back): `InsulinDialog`, `WizardDialog`,
`CarbsDialog`, `TreatmentDialog`, `TempTargetManagement`, `RunningMode`, `Profile`, `CareDialog`, `FillDialog`,
`PluginContent` (pump screen).

## 8. Adding the optional start screen additively

The rule (`KUSI_PATCHES.md`): new code in kusi files and modules, only thin
hooks marked `// KUSI: <topic>`, each listed in `KUSI_PATCHES.md` with a guarding test.

### Option A (recommended): a kusi host around the overview slot

One hook in `ComposeMainActivity.AppContent`: the unchanged stock `OverviewScreen(...)` call moves inside a kusi
composable.

```kotlin
overview = {
    KusiHome( // KUSI: simple home
        mainViewModel, graphViewModel, chipsViewModel, statusViewModel, loopActionViewModel,
        notificationManager, bolusProgressData, commandQueue, pumpCommunicationStatus,
        autoShowNotificationSheet = _autoShowNotifications.value,
        onAutoShowConsumed = { _autoShowNotifications.value = false },
        onNavigate = { request -> handleNavigationRequest(request, navController) },
        onQuickLaunchActionClick = { action -> handleQuickLaunchAction(action, navController) },
        onAuthorizationFailed = { finish() },
    ) { OverviewScreen(/* stock call, unchanged */) }
},
```

- Setting off: `KusiHome` only calls the stock content, so the app behaves exactly as stock.
- Setting on: the simple screen is shown at `main`. "Full AAPS" switches to the stock content in place (saved
  state). Back, or a small "Simple" pill drawn over it, returns. The host wraps the stock overview, so it can put
  that pill on top without touching it. Inner back handlers (drawer, search, sheets) still win.
- Everything else keeps working: `startDestination`, all dialog routes, popping back to `main`, notification
  actions, the widget wizard hook (`afterAppProtection` navigates from `main`), protection.
- The host must re-host what the stock overview hosts (section 4): auth-failed dialog, auto notification sheet,
  SMB activity, and the action confirmation if scenes are offered.
- Only one of the two screens is composed at a time, so the graph is never drawn twice. The cache and workers run
  anyway.
- Android only. Desktop and iOS shells keep their own `OverviewScreen` call.

Size: one wrapper call (about 10 lines plus a closing brace) and, if the host is a class, one `@Inject` field.
Same shape as the existing `kusiWidgetWizard` hooks.

### Option B: a separate route as the start destination

Register `composable("kusi_home")` after `appNavGraph(...)` inside the `NavHost` lambda and choose
`startDestination` from the setting. Downsides: the start destination is read once, so a toggle needs an
activity recreate. The full overview becomes a pushed screen, so the back stack differs from stock. Two hooks
instead of one. No benefit over A.

### Option C (phase 0, zero core touch): a kusi plugin screen

A kusi `PluginBaseWithPreferences` with `.composeContent { ... }` (as `KusiLoopWatchdogPlugin` registers itself:
`@ContributesIntoMap(AppScope::class)`, `@MetroIntKey(n)`, n = next free number of the fork block after 254)
appears in Configuration. It opens through a quick-launch `QuickLaunchAction.PluginAction(className)` tile. Inside,
`LocalPluginNavigationRequest.current` dispatches `NavigationRequest.Element(INSULIN | BOLUS_WIZARD |
TEMP_TARGET_MANAGEMENT | RUNNING_MODE)` through the stock navigator, with protection.

Limits: it sits under a plugin top bar, it is not the start screen, and `QuickLaunchAction.TempTargetPreset` is
not reachable (only `NavigationRequest` is). A one-tap TT preset would need its own `BatchExecutor` call, the same
code as `requestTempTargetPresetConfirmation`. Good for trying the layout on the phone before any hook.

### Setting and module

- Toggle: a `BooleanPreferenceKey` enum in the kusi module, e.g. `kusi_home_enabled`, default **false**, in the
  plugin's `ownPreferences`. That way it is exported with the settings and passes the key checks. The 4.x key
  registry tests (prefix test, `prefs-schema.txt` snapshot, import resolver) need their usual one-line entries, as
  r8 did. The widget's own `SharedPreferences` file is the alternative, but it is not exported.
- Module: a new `:kusi:home` (two build hooks: `settings.gradle` include, `app/build.gradle.kts` dependency), or
  inside `:kusi:widgets`, which already depends on `:ui` and `:implementation` (zero build hooks, mixed concerns).
- Tests in the style of the existing ones: a "hook present" test like `KusiWidgetsGraphTest`, pure-logic unit
  tests like `WidgetLogicTest` (states, locks, classification), and Compose state tests for the host (off = stock
  content only, on = simple, auth-failed shown, auto sheet consumed).

## 9. Classification of every piece of information and every control

Classes:
- **MUST**: always drawn on the simple screen.
- **ON DEMAND**: appears by itself only when it is not normal, or one tap away on its indicator (detail sheet).
- **HIDDEN**: not drawn, but in the simple screen's hidden layer ("More" sheet, long press, swipe), at most 2 taps.
- **NEVER**: not part of the simple screen at all. Reached through "Full AAPS".

### Information

| Item | Class | Reason |
|---|---|---|
| BG value, range colour | MUST | the core of the screen |
| Trend arrow | MUST | direction decides every action |
| Data age, stale and no-data state (dimmed, struck through, "No data · 20'"); a stale low keeps its red and "last low" | MUST | never decide on old data. Thresholds differ today: overview 9 min, loop 9 min, kusi widget 12 and 30 min, watch "No data". Pick one rule (proposal: `WidgetLogic.freshness` for display, and the loop's 9 min as the "loop is not acting" cue) |
| Delta (small) | MUST (small) | the owner's watch faces show it next to the age. A designer may move it ON DEMAND if space is short |
| IOB | MUST | the insulin button depends on it (safety rule) |
| COB, carbs required | MUST when > 0 or required, otherwise nothing | "super important" to the owner. Also needed before insulin |
| Loop state (mode icon or ring + **age of last run**) | MUST | the one "is it working" cue. Age is missing in stock 4.x. Watch: warn 7', red 15'. After an app start, "Loop –" until the first run, never "OK" |
| Loop stopped, suspended, disconnected, superbolus, open, LGS (with remaining time) | MUST (as a loud state of the same indicator) | safety rule |
| URGENT and IMPORTANT notifications (pump unreachable, missed BG readings, loop not running, delivery failed, pod fault, pod alerts, uncertain SMB) | MUST (banner) | safety rule. A bell with a count is not enough for these |
| Pump or pod not ready, suspended, not initialised | MUST (banner) | no insulin is delivered |
| Running bolus (manual: global overlay; SMB: small pill) + Stop | MUST while it runs | safety rule: never offer insulin without showing a running bolus |
| Active temp target with remaining time ("TT 6.5 · 15'") | MUST while active | changes what the loop does; the owner's style |
| BG curve (last 3 to 6 h) | MUST | the owner asked for it |
| Low BG (below the low mark) or falling fast to low | MUST (red state, "LOW" pill, insulin buttons locked) | safety. AAPS has no own urgent-low alarm (Juggluco alarms), so the screen must make it obvious |
| BG quality FLAT or DOUBLED | MUST (banner) | the loop may act on bad data |
| Insulin button(s), TT button, way to full AAPS | MUST | the owner's request and the safety rule |
| Calculation in progress | ON DEMAND (thin line only while < 100 %) | numbers may be a moment old |
| Basal / TBR | ON DEMAND: only when it deviates (zero, high, low, paused) + "SMB 0.4" for ~5 min after an SMB | the owner's widget rule |
| Profile name | ON DEMAND, but MUST while modified (% ≠ 100 or timed switch) | a changed profile changes dosing. On the widget the owner wanted the name always: ask |
| Profile target when no TT; "adjusted" target | ON DEMAND | normal state, no decision depends on it |
| Current ISF, autosens ratio, AutoISF factors, iobTH | ON DEMAND (detail sheet) | the owner likes current ISF, but it is not needed for the 2 buttons |
| Predictions on the curve | ON DEMAND (toggle) or quiet default per the owner's graph setting | useful but busy |
| Eventual or predicted BG as a number | ON DEMAND (detail sheet) | "where am I heading" without reading the curve |
| Treatment markers (bolus, carbs, SMB) on the curve | ON DEMAND (quiet, or toggle) | explains the curve. Designers decide |
| Status lights: sensor age, pod age, reservoir, pump battery | ON DEMAND: only at WARNING or CRITICAL, otherwise in the detail sheet | they matter only near a change |
| Pod expiry and hard end countdown | ON DEMAND (near expiry) | only in the Dash screen today. No generic API; needs pod age from the status lights or a pump-specific read |
| Last bolus (time, amount) | ON DEMAND (detail sheet, or next to IOB for a few minutes) | prevents a double bolus (widget locks for 60 s) |
| Pump communicating ("Connecting…", queue) | ON DEMAND (small, while it lasts) | explains a waiting confirm |
| Non-urgent notifications (count) | ON DEMAND (small dot or count) | |
| Active scene, eat reminder timer | ON DEMAND (banner while running) | a scene changes TT, profile and mode |
| Open-loop suggestion waiting | ON DEMAND (only in open loop) | |
| Missing permissions | ON DEMAND (warning in the "More" sheet + dot) | a missing notification or battery permission can break alarms and the loop |
| Graph inspect values (long press) | HIDDEN (gesture) | |
| TIR today, TDD | HIDDEN or ON DEMAND (detail sheet) | motivation, not a decision. Exists in `WidgetStatsCache` |
| Secondary graphs (IOB/BAS, COB, deviations, ratio, dev slope, var sens, HR, steps, AutoISF factor graphs, activity, BGI, absolute IOB), BG parabola | NEVER | analysis, not a glance |
| Version label | NEVER | |
| AAPSClient status card | NEVER (master phone) | |
| Objectives progress | NEVER | restrictions are off in the kusi build |

### Controls

| Control | Class | Reason |
|---|---|---|
| Insulin (to the stock insulin dialog, or a quick wizard entry) | MUST (1 of the 2 buttons) | the request |
| Second button: Bolus wizard (carbs + correction) or Carbs | MUST (2nd button). Designers and owner pick | the owner's 3.4 toolbar had Insulin, Carbs, Wizard. The kusi widget has a calculator pill |
| Temp target (one-tap presets Eating Soon, Activity, Hypo + "custom / end" through TT management) | MUST (one control) | the request. Presets use the stock quick-launch path with confirm |
| Full AAPS | MUST (visible, small) | safety rule: always an obvious way back |
| Loop indicator → running-mode screen (suspend, disconnect, resume, mode) | MUST as tap target, screen behind it HIDDEN | stop or suspend within 2 taps + confirm |
| Stop bolus | MUST while a bolus runs | safety |
| Alert banner tap → its fix (pod screen to silence alerts, notification sheet, pump screen, BG source) | MUST while shown | safety. The Dash "Silence alerts" button lives only in the pump screen |
| Detail sheet (tap on BG or IOB area): ISF, profile, status lights, last bolus, eventual BG, TBR | ON DEMAND | |
| Disconnect pump (shower), 15 / 30 / 60 min | HIDDEN ("More" or loop indicator) | daily, but not on the face |
| Carbs (if not one of the 2 buttons), Treatment (insulin + carbs), quick wizard entries | HIDDEN ("More") | |
| TT custom and cancel | HIDDEN (behind the TT control) | |
| Profile switch | HIDDEN ("More") | |
| Pod change, fill, sensor insert, battery change, site rotation | HIDDEN ("More" → Manage parts) | weekly tasks |
| Careportal: BG check, note, exercise, question, announcement | HIDDEN ("More") | |
| Calibration, open CGM app (Juggluco) | HIDDEN ("More") | |
| Notifications list | HIDDEN / ON DEMAND | |
| Accept open-loop suggestion | ON DEMAND (open loop only) | |
| Scenes, automations | HIDDEN ("More"), if the host re-hosts the action confirmation | the owner has scenes defined (badge 2 in the screenshot) |
| Treatments history, statistics, history browser | HIDDEN ("More") or NEVER | look-up, not action |
| Temp basal, extended bolus | NEVER | closed loop with Dash; full AAPS has them |
| Graph edit, add graph, pinch zoom | NEVER (fixed window; optional 3 h / 6 h / 12 h tap toggle is ON DEMAND) | calm screen |
| Search, settings, drawer (Maintenance, Setup wizard, Configuration, Profile helper, About, Exit), quick-launch config, status-light thresholds, profile, insulin, quick wizard, food and automation management, authorized clients | NEVER (Full AAPS) | |
| Objectives, BG source shortcut (except via the FLAT or DOUBLED banner), permissions sheet (except via its warning) | NEVER as buttons | |

## 10. What else he might need (gaps found while reading)

1. **Loop age**: not on the 4.x overview at all. Without it a closed but stalled loop looks fine.
2. **Pod expiry / hard end** ("pod ends 18:40", grace to +8 h): only inside the Dash screen. The owner changes pods
   around expiry; a countdown near the end (e.g. last 8 h) is a real decision aid.
3. **Last bolus** time and amount: not on the overview; the insulin dialog shows BG, IOB, COB but not the last bolus.
4. **Hypo mode**: when BG is low or falling fast, lock the insulin buttons (as `WidgetLogic.bolusBlock` LOW) and
   bring "Hypo TT" and "Carbs" forward. This uses existing actions only.
5. **One freshness rule** across overview (9 min), widget (12 / 30 min), lock widget and watch.
6. **Decimal comma vs point**, and German vs English words: the kusi widget and watch use German ("TIEF", "Keine
   Daten"). The app UI is English. Decide per screen.
7. **Shower or disconnect** is a daily action. It is three screens deep today (chip → running mode → disconnect
   card), and it would be the most used hidden control.
8. **Keep screen on** (`OverviewKeepScreenOn`) and a night or dim style: the screen may be glanced at in the dark.
9. **Phone battery and CGM app alive**: neither is on the overview. `BG_READINGS_MISSED` covers a dead CGM link
   only after its alarm time.
10. Pending confirm auto-close: master confirmations close at the end of the SMB pause (`closeAt`). The screen
    should not hide that the request expired.

## 11. Pitfalls for designers and engineers

- Do not invent dosing: every button ends in a stock dialog, a stock quick-launch action or the same
  `BatchExecutor` call, always with the master-authored confirmation.
- Re-host the auth-failed dialog and the auto notification sheet (section 4). This is the easiest thing to forget
  in option A and it is a security hole.
- Pass the activity's view models into the host. Do not create new ones inside the NavHost entry.
- Keep the client gates (`masterOrPairedClient`, `LocalClientRole.allows(...)`) on every action, as the stock
  chips and navigation bar do, even if the owner's phone is a master.
- `loop.lastRun` is in memory only and null after a restart. Show unknown, not OK.
- The stock low and high marks are user preferences (`UnitDoubleKey.OverviewLowMark` / `OverviewHighMark`). The kusi
  widget uses fixed 3.9 / 10.0 mmol/L (TIR range). Colour and lock rules must not disagree on the same screen.
- Do not call it "Simple mode" (stock key `simple_mode`). Default the new setting to off.
- Only one of the two screens is composed at a time. Do not stack the simple screen over a live stock overview
  (doubles graph work, and both would take touches).
- On a cold start the simple screen must also come up after the splash with the same APPLICATION protection, and
  the widget-wizard hook must still be able to open the bolus wizard from `main`.

## 12. Open questions for the owner

1. Second button: Bolus wizard (as the widget's calculator pill) or Carbs?
2. TT control: one-tap presets (which ones; Eating Soon and Hypo?) or always the TT screen?
3. Profile name: always (as on the widget) or only when modified?
4. Predictions on the curve: on, off, or tap to show?
5. Comma or point; English or German status words on this screen?
6. Should the screen remember "Full AAPS" across app starts, or always open simple when enabled?
7. Fixed-amount quick bolus on this screen later (same lock rules and device test as the widget's), or always
   through the insulin dialog?
