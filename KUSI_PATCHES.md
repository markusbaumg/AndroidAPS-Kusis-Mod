# KUSI_PATCHES: core files of the port touched by track `upstream-fixes`

This track adds **no kusi hook and no kusi production code**. Every production-code touch below is an upstream fix
from nightscout/AndroidAPS `dev`, ported one commit per fix (decisions, upstream hashes and our commits:
`KUSI_BACKPORTS.md`). They are not additive by nature: they edit core files the way upstream does, so they
disappear, without a merge, when the port is rebased onto an official 4.0.1 tag. No `// KUSI:` markers were added to
that code, because it is upstream's and must stay equal to it; the `(cherry picked from commit ...)` line of each
commit is the marker.

The kusi additions are tests only (section 1b of `KUSI_BACKPORTS.md`): two new test files in `kusi` packages, and one
changed check in an upstream test, marked `// KUSI: queue-test-race`. On a rebase onto 4.0.1 the new files stay; the
marked line conflicts only if upstream changes that test, and can then be dropped if upstream fixed the race.

The Dash bolus command fix (dec98d6397) is **not** on this branch any more: it changes what reaches the pod, which
this track may not port. It was dropped on 26 Nov and is described for the owner in `KUSI_BACKPORTS.md` section 2.
`pump/omnipod` is equal to the base.

Where our tree differs from upstream for a ported commit, the row says so in "kind".

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `implementation/src/commonMain/kotlin/app/aaps/implementation/queue/CommandExecutor.kt` | `drainOnce`, `maxConnectionSeconds` | upstream backport, file equal to dev (fafd426a62, e8076e8360, 712b8fa4b3, 9221bf3385) | Queue waits for the app start; empty queue with no link ends the drain; connection limit counts from the last command | `CommandQueueImplementationTest` (88 tests) |
| `implementation/src/commonMain/kotlin/app/aaps/implementation/pump/PumpSyncImplementation.kt` | `profileForRecord`, constructor (`config: Config`), `PUMP_CLOCK_BEHIND` | upstream backport (fafd426a62, 79fa9f69f5) | A pump record is not dropped before the app start or just before the first profile | `PumpSyncConcentrationTest`, `PumpSyncNewPumpTest` |
| `shared/tests/src/androidMain/kotlin/app/aaps/shared/tests/TestPumpPlugin.kt` | `connectCalls`, `lingerSeconds`, `duringBolus` | upstream backport, test helper (e8076e8360, 9221bf3385) | Needed by the upstream queue tests | used by `CommandQueueImplementationTest` |
| `implementation/src/androidHostTest/.../queue/CommandQueueImplementationTest.kt` | three new tests | upstream backport, **adapted**: the constructor call has no `{ uiInteraction }` argument (added upstream by 159c1ce576, not ported) | Tests of the queue fixes | itself |
| same file | `the queue does not reach the pump before the app has finished starting`, last-but-one check | **kusi test change** (12cdae8f6e), marked `// KUSI: queue-test-race`: counts `connectCalls` instead of reading `connected`, as upstream 0231490d7f does in the test above it; upstream dev still reads `connected` | The test pump keeps the link 0 s, so the queue may have disconnected before the check runs (a race found by reading, not seen failing) | itself |
| `shared/impl/src/androidMain/kotlin/app/aaps/shared/impl/sharedPreferences/SPImpl.kt` | getters, `storedValue`, `doubleOf`, `intOf`, `longOf` | upstream backport (265d6ef6b7, 526bea14cc) | A setting stored as another type is read, a decimal is rounded | `SPImplTest` |
| `shared/impl/src/commonMain/kotlin/app/aaps/shared/impl/sharedPreferences/EncryptedKeyValueStore.kt` | `getDouble`, `getInt`, `getLong` | upstream backport (526bea14cc) | Same, for the phone's encrypted store | `EncryptedKeyValueStoreTest` |
| `shared/impl/src/commonMain/kotlin/app/aaps/shared/impl/sharedPreferences/EncryptedStoreFile.kt` | `StoreFileSerializer.writeTo` | upstream backport (75098c6fa7) | Flush before DataStore syncs the file | `StoreFileSerializerTest` |
| `shared/impl/src/commonMain/kotlin/app/aaps/shared/impl/sharedPreferences/StoreCodec.kt` | `decode`, `fileFacts` | upstream backport (75098c6fa7) | Log size and trailing zeros of a store that does not open | `StoreCodecTest` |
| `app/src/main/kotlin/app/aaps/settingsstore/KeystoreStoreCipher.kt` | `decrypt` (the `InvalidKeyException` branch), `AndroidKeystoreKeys.load`, `delete`, `isKeystoreFailure` | upstream backport (75098c6fa7) | A Keystore failure is not taken for a missing key | `KusiKeystoreFailureTest` (new, kusi: the `decrypt` branch and `isKeystoreFailure`, shown to fail when the check is taken out), `KeystoreStoreCipherTest` (existing). `AndroidKeystoreKeys.load` / `delete` need the real Android Keystore and stay untested. |
| `app/src/main/kotlin/app/aaps/settingsstore/SettingsUnreadableActivity.kt`, `AndroidStorage.kt`, `SettingsUnreadableNotification.kt`, `app/src/main/kotlin/app/aaps/MainApp.kt` (comment only), `app/src/main/res/values/strings.xml` (`settings_unreadable_keystore_what_to_do`) | "Start fresh" only for a store that does not open with the key | upstream backport (75098c6fa7) | Starting fresh after a Keystore failure would delete the only key | `KusiKeystoreFailureTest` (a Keystore failure at the start is no `StoreUnreadableException`, the file and key stay), `AndroidStorageTest` (existing); the activity itself has no test |
| `core/interfaces/src/commonMain/kotlin/app/aaps/core/interfaces/maintenance/ImportExportPrefs.kt` | `ImportOutcome.importedInsulins` | upstream backport (225288f1f9) | Insulin of a 3.x backup | `PreferenceImportApplierTest`, `ImportViewModelTest` |
| `core/interfaces/src/commonMain/kotlin/app/aaps/core/interfaces/notifications/NotificationId.kt` | `IMPORTED_INSULIN_ADDED` | upstream backport (225288f1f9), inserted where upstream inserts it (after `INSULIN_MIGRATION_DEFAULT_USED`), so the ordinals equal 4.0.1-dev, not 4.0.0 | Notification for it | `ImportViewModelTest` |
| `core/ui/src/androidMain/res/values/strings.xml` | `import_insulin_added` | upstream backport (225288f1f9), English only | Text of that notification | - |
| `implementation/src/commonMain/kotlin/app/aaps/implementation/maintenance/PreferenceImportApplier.kt` | `apply`, `legacyInsulinsOf`, constructor (`InsulinMigration`, `InsulinManager`) | upstream backport (225288f1f9) | Same | `PreferenceImportApplierTest`; Metro graph checked by `:app:compileFullReleaseKotlin` and the `app.aaps.di` tests |
| `implementation/src/commonMain/kotlin/app/aaps/implementation/maintenance/migration/PreferenceMigrations.kt` | `insulinPlugins` (one more `remove`), `migrate` (one more call), `smsCommunicatorType` (new) | upstream backport (225288f1f9, a7e3143204) | Same; an SMS Communicator enabled in 3.x stays enabled | `PreferenceImportApplierTest`, `PreferenceMigrationsTest` (5 new tests) |
| `ui/src/commonMain/kotlin/app/aaps/ui/compose/maintenance/ImportViewModel.kt` | `notifyImportedInsulin`, import apply | upstream backport (225288f1f9) | Same | `ImportViewModelTest` |
| `core/nssdk/src/commonMain/kotlin/app/aaps/core/nssdk/remotemodel/RemoteFood.kt`, `RoundedIntSerializer.kt` (new) | food fields | upstream backport (1d19f437ff) | A decimal food value lost the whole food list | `FoodAndEntryToleranceTest` |
| `core/nssdk/src/commonMain/kotlin/app/aaps/core/nssdk/NSAndroidClientImpl.kt`, `interfaces/NSAndroidClient.kt`, `networking/NightscoutApi.kt`, `networking/RowByRowListSerializer.kt` (new), `remotemodel/RemoteTreatment.kt`, `remotemodel/WireDurationSerializer.kt` (new) | treatment reads, `ReadResponse.unreadable`, durations | upstream backport (2b30ce14b0) | One bad treatment no longer stops the sync; "no end" durations | `WireDurationTest`, `NsSdkResponseContractTest`, `JavaScriptJsonTest` |
| `plugins/sync/src/commonMain/kotlin/app/aaps/plugins/sync/nsclientV3/extensions/RunningModeExtension.kt` | `RM.toNSOfflineEvent` | upstream backport (2b30ce14b0) | Forced OPEN_LOOP / LGS go up with the open-ended mark 0 | `RunningModeExtensionKtTest` |
| `plugins/sync/src/commonMain/kotlin/app/aaps/plugins/sync/nsclientV3/workers/LoadTreatmentsRunner.kt` | treatment load loop | upstream backport (2b30ce14b0) | Logs a skipped row | `LoadTreatmentsWorkerTest` |
| `ui/src/commonMain/kotlin/app/aaps/ui/compose/overview/OverviewDataCacheImpl.kt` | constructor (`fabricPrivacy`), `finite`, `finiteBg`, the `update*Graph` functions of upstream | upstream backport (4340d85e6a); **the port's AutoISF `update*Graph` functions are unchanged** | A non-finite graph value crashed the main screen | `NonFiniteGraphValuesTest`, `OverviewDataCacheRunningModeTest` |
| `ui/src/commonMain/kotlin/app/aaps/ui/compose/overview/NonFiniteGraphValues.kt` (new), `graphs/GraphUtils.kt` (`filterToRange`), `graphs/SecondaryGraphAxes.kt` (`axisRange`) | - | upstream backport (4340d85e6a) | Same | `NonFiniteGraphValuesTest`, `SecondaryGraphScaleHelpersTest` (port's AutoISF tests kept next to upstream's) |
| `ui/src/commonMain/kotlin/app/aaps/ui/compose/insulinManagement/InsulinManagementScreen.kt`, `ui/src/commonMain/kotlin/app/aaps/ui/compose/profileManagement/ProfileManagementScreen.kt` | the `LaunchedEffect` that scrolls the carousel | upstream backport (bac7e4a460) | "List is empty" crash on the first frame | **none** (upstream has none); `:ui` module tests still pass |
| `plugins/constraints/src/androidMain/kotlin/app/aaps/plugins/constraints/signatureVerifier/SignatureVerifierPlugin.kt` | `onStart`, `loadLocalRevokedCerts`, `downloadAndSaveRevokedCerts`, `saveRevokedCerts`, `parseRevokedCertsFile` | upstream backport (0782bf4d0e) | A damaged revoked certs file put the app into a restart loop | `KusiRevokedCertsParserTest` (new, kusi, by reflection: `parseRevokedCertsFile` only, shown to fail without the hex check). The rest (no save of a download without a usable line, delete and fall back to the assets) is untested: it needs the network or the plugin's files. |
| `app/src/test/kotlin/app/aaps/settingsstore/kusi/KusiKeystoreFailureTest.kt` (new) | - | **kusi test, new file** (717521b7ad, 3ca4cbae37) | Test of the Keystore split of 75098c6fa7 | itself |
| `plugins/constraints/src/androidHostTest/kotlin/app/aaps/plugins/constraints/signatureVerifier/kusi/KusiRevokedCertsParserTest.kt` (new) | - | **kusi test, new file** (362f4261e4); reaches the private parser by reflection, so a rename upstream fails it with `NoSuchMethodException` | Test of the parser of 0782bf4d0e | itself |

## Overlap with other kusi 4.x tracks (seen in their worktrees on 26 Nov, uncommitted there)

- `PreferenceMigrations.migrate`: track `dosing-guards` appends a `// KUSI:` call
  (`KusiHalfBasalTargetMigration.migrate`) at the same place where a7e3143204 appends `smsCommunicatorType(sp)`.
  Textual conflict on merge; keep both lines. Order does not matter, they touch different keys.
- `NotificationId`: track `phone-safety` appends `LOOP_NOT_RUNNING` at the end of the enum; this track inserts
  `IMPORTED_INSULIN_ADDED` in the middle, as upstream does. No textual conflict expected, but every ordinal after the
  insertion moves by one, also `LOOP_NOT_RUNNING`'s; the ids are derived from ordinals (`fromOrdinal`). Harmless on a
  first 4.x install (no 4.x notification ids exist yet on the phone), but merge both before the first install.


---

<!-- from track phone-safety -->

# KUSI patches: track phone-safety

Every touch of a core (non-kusi) file in branch `kusi/4.0.0-phone-safety`. New code lives in
`:kusi:safety` and in `kusi` packages of the modules that need it; the core files only get the hooks
below, each marked `// KUSI: <topic>` (XML `<!-- KUSI: <topic> -->`).

Ported from the kusi 3.4.2.6 build (AAPS 3.4.2.6 + AutoISF 3.2.1). Nothing here changes dosing math,
SMB/AutoISF logic, limits or loop timing. The NSClient wake lock port (`ns-wakelock`) would have
changed loop timing and is held back until the owner decides (see "Held back" below).

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `settings.gradle` | `include ':kusi:safety'` | build include | new module for the loop watchdog and the log file fallback | compile of `:app` |
| `app/build.gradle.kts` | `implementation(project(":kusi:safety"))` | dependency | the watchdog plugin registers itself through Metro; logback.xml names `WritableLogFileDefiner` | compile of `:app` |
| `app/src/main/assets/logback.xml` | `<define name="ACTIVE_LOG_FILE">`, `<file>${ACTIVE_LOG_FILE}</file>` | config | `log-file-fallback`: AndroidAPS_1..9.log when AndroidAPS.log is not writable (file of an earlier install), so file logging never stops silently | `WritableLogFileDefinerTest` (`logback can set directory and fileName as logback xml does`) |
| `app/src/main/assets/logback.xml` | `<maxHistory>168</maxHistory>`, `<totalSizeCap>500MB</totalSizeCap>` | config value | `log-retention`: 7 days of hourly archives, at most 500 MB (was 720 archives, no cap) | `WritableLogFileDefinerTest` (`logback xml keeps 7 days ...`), `KusiLogHooksTest` |
| `implementation/src/commonMain/.../maintenance/PeriodicMaintenance.kt` | `KEEP_LOG_FILES` | constant value | `log-retention`: 30 kept only 29 hourly archives; now `7 * 24 + 1` (deleteLogs keeps one less). Side effect, accepted: `MaintenanceImpl.deleteLogs` uses the same count for `autotune*.zip`, so 168 autotune archives are kept instead of 29 (3.4 kusi kept 719: `deleteLogs(30*24)`). Small files, no dosing relevance | `KusiLogHooksTest`, `KeepAliveWorkerTest` |
| `implementation/src/androidHostTest/.../receivers/KeepAliveWorkerTest.kt` | `deleteLogs(...)` verify | test line | follows the constant instead of the literal 30 | itself |
| `implementation/src/androidMain/.../maintenance/ImportExportPrefsImpl.kt` | "Not exportable key" log line | log text | `token-masking`: the value of a non-exportable key (NS client-control secrets, signing keys) was written to the log on every export | `KusiLogHooksTest` (`the settings export does not log the values ...`) |
| `core/interfaces/src/commonMain/.../notifications/NotificationId.kt` | `LOOP_NOT_RUNNING(URGENT, LOOP)` | enum entry, appended at the end | `loop-watchdog`: the alarm's notification; appended so no other id changes its ordinal | `LoopWatchdogTest` |
| `core/interfaces/src/commonMain/.../logging/LTag.kt` | `AUTOISF("AUTOISF", defaultValue = false)` | enum entry | `autoisf-log-tag`: own switch for verbose AutoISF traces (setting key `log_AUTOISF`, as on 3.4) | `AutoIsfLogTagTest` |
| `plugins/aps/src/commonMain/.../openAPSAutoISF/OpenAPSAutoISFPlugin.kt` | `invoke`, "IOB data" log lines | log statements only | `autoisf-log-tag`: the full IOB array (~20 KB a run, every minute) moved from APS to AUTOISF and built lazily; APS keeps size and `iobArray[0]` | `AutoIsfLogTagTest` |
| `core/nssdk/src/commonMain/.../networking/NsKtorClient.kt` | `build(logging, logger)` | logger wrap | `token-masking`: the request log line of the token refresh carries the access token | `NsLogRedactionTest` |
| `ui/src/commonMain/.../overview/chips/TbrChip.kt` | `TbrChip` rate condition | display condition | `tbr-chip-zero-temp`: `rate > 0.0` (the "no profile" marker) hid the rate of a zero temp | `TbrChipZeroTempTest`, `OverviewDisplayRulesTest` |
| `ui/src/commonMain/.../main/MainViewModel.kt` | `smbBlockedNow()` | display condition | `smb-triangle`: an unknown SMB state (no run, run older than 15 min, no SMB decision, run that stopped at the CGM checks) was drawn as "allowed" | `OverviewDisplayRulesTest`, `SmbTriangleHookTest` |

## New code (no core touch)

- `kusi/safety`: `loopwatchdog/` (KusiLoopWatchdogPlugin, plugin map key 254; LoopWatchdog;
  LoopWatchdogLogic; keys with the 3.4 names `enable_loop_not_running_alert`,
  `loop_not_running_threshold`, `nextLoopNotRunningAlarm`), `logging/WritableLogFileDefiner`.
- `core/nssdk/.../kusi/NsLogRedaction.kt`
- `ui/.../kusi/OverviewDisplayRules.kt`

## Held back: `ns-wakelock` (owner decision)

Implemented in `b50aff8de2` (NsSocketWakeLock: the NSClientService partial wake lock held 30 s for
connection work and 5 s per incoming document instead of for the life of the service; AAPSClient
keeps the permanent lock), reverted in `959f0396af`. On this branch `plugins/sync` is identical to
`feature/kusi/4.0.0`, so stock 4.x keeps the CPU awake while the NS websockets are on.

Why held back:
- Loop timing. `LoopPlugin.scheduleSmbFallback` re-runs the loop `delay(1.seconds)` after an SMB
  that was not enacted, on the app scope. A coroutine delay does not advance while the CPU sleeps,
  so without the permanent lock that temp-basal fallback can run late, at the next wake (at the
  latest the next BG, about 1 min on a 1-minute CGM). The 3.4 kusi build behaves that way
  (`Handler.postDelayed`); stock 4.x with NS websockets does not. Same for the 5 s device-status
  debounce and the 10 s nsId update (sync only). BG intake (WorkManager), the calculation
  (CalculationWakeLock) and pump commands (CommandExecutor) hold their own wake locks.
- Client control. Commands from a paired AAPSClient reach the master as `settings` frames and are
  handled asynchronously on plugin scope (`NSClientV3Plugin.handleClientControlSettingsEvent`:
  signature check, command, REST ack). With only the 5 s data hold they could stall until the next
  wake and time the client out. Only after a client is paired (the authorized-clients list is empty
  by default). 3.4 had no client control, so its measurements do not cover this path.

To re-apply after a go-ahead: `git revert 959f0396af`; add `"settings"` to the `WAKE_LOCK_TIMEOUT`
case of `NsSocketWakeLock.timeoutFor`, with a test (a master writes settings documents only on
config, plugin, authorized-client and scene/timer changes, debounced, so their echoes are rare);
and either accept the late fallback, or keep the CPU awake around the fallback delay
(e.g. `CalculationWorkflow.keepAwake` in `scheduleSmbFallback`: a core hook in LoopPlugin, its own
`DOSING:` commit with review and test). Then re-measure the partial wake lock on the phone.

## Notes

- `loop-watchdog` timing: the check runs on every new BG, before the loop has decided on it, and
  on a 1-minute ticker. "No decision" is measured from the first check that saw fresh BG newer than
  the last decision, without a break (`LoopWatchdogLogic.nextPendingBg`), so BG coming back after a
  CGM gap (sensor warm-up, dropout) gives the loop the full threshold. A stuck loop with BG arriving
  raises one threshold after the first reading it did not handle, at most one CGM interval later
  than "threshold after the last decision". The text counts minutes since the last decision.
- `smb-triangle` remainder: `DetermineBasalAutoISF.lastSmbOn` is never reset at the start of a run, so
  the two `abortNonFinite` returns carry the previous run's `smbOn`. The UI can not tell those runs
  apart (they set `eventualBG`). Fixing that needs a one-line reset in the AutoISF algorithm file,
  which this track does not touch.


---

<!-- from track replay-harness -->

# Kusi patches to core files (branch kusi/4.0.0-replay-harness)

Every change this branch makes to a file of the port that is not a kusi file. All kusi code of this
branch lives in the test-only module `kusi/replay` (no production sources, nothing depends on it).

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `settings.gradle` | `include ':kusi:replay'` | one include line, marked `// KUSI: replay harness (test-only module)` | makes the test-only replay module part of the build so `:kusi:replay:testAndroidHostTest` runs | `:kusi:replay:testAndroidHostTest` (the module only exists through this line) |

No production source, resource, manifest, DI graph or dosing code is changed by this branch.

## Findings this branch does not patch

This branch only measures. A finding in core code that needs a production change is listed here so that a
production track can pick it up with its own reviewed commit.

| file | symbol | finding | measured by |
|---|---|---|---|
| `workflow/src/commonMain/kotlin/app/aaps/workflow/PostCalculationRunner.kt` | `isLoopRunDue` | loop timing: compares `lastBolusTime + smbInterval` with `now` without `SmbIntervalGate.TOLERANCE_MS` (6 s), so with loop interval 1 a bolus recorded 1 to 6 s after a run's gate drops the next run although an SMB would be allowed in it (REPLAY_RESULTS.md section 4). A fix changes loop timing and needs a "DOSING:" commit with loop review | `LoopCadenceTableTest` (both tests) |


---

<!-- from track wear-faces -->

# KUSI patches: core touches of the kusi 4.x line

Every place where a file of the port (blaqone/aaps4-autoisf, AAPS 4.0.0) carries kusi code. Everything else kusi
lives in new files. Each hook is marked `// KUSI: <topic>` (XML `<!-- KUSI: <topic> -->`); on a port update, re-apply
these rows and run the guarding tests.

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `wear/src/main/AndroidManifest.xml` | `<application>`: block "KUSI: watch faces (begin/end)" | manifest entries | Declares the Halo, Glass and Orbit face services (same class names as in 3.4.2.6, so a selected face survives the in-place update), `QuickBolusActivity` and `KusiFaceSettingsActivity` (both not exported) | `wear` `KusiWiringTest` (manifest tests), `KusiFacesTest` |
| `wear/src/main/kotlin/app/aaps/wear/comm/DataHandlerWear.kt` | `triggerComplicationUpdates()` loop | one call | KUSI: active complications. Only complication data sources bound on a face are asked to update (port of 3.4 ee9238a811, battery: 4.x already refreshes once per sync instead of twice, but still asks all 23 data sources each time, also while a native kusi face that binds none is active). The list itself stays stock: a class added to it must register through the base class callbacks below, or it is never refreshed by a sync | `ActiveComplicationsTest`, `ActiveComplicationsWiringTest` (every listed class inherits the three registering callbacks unchanged; activate/deactivate changes `boundOnly`), `KusiWiringTest` (hook present) |
| `wear/src/main/kotlin/app/aaps/wear/complications/ModernBaseComplicationProviderService.kt` | `onComplicationActivated`, `onComplicationDeactivated` (new overrides), `onComplicationRequest` (one line) | two overrides + one call | KUSI: active complications. Data sources record their bound instances in `ActiveComplications` (each request also registers, so complications bound before the update are found within one update period). Note: stock `CwfFaceComplication` overrides all three without `super`, so it never registers; it is not in the refresh list (own pipeline) | `ActiveComplicationsTest`, `ActiveComplicationsWiringTest`, `KusiWiringTest` (hook present) |
| `wear/src/main/kotlin/app/aaps/wear/interaction/ConfigurationActivity.kt` | `createPreferenceFragment()` first line | one call | KUSI: watch faces. The system's face editor (long press) opens the kusi settings screen of a kusi face | `KusiFaceSettingsTest`, `KusiWiringTest` (hook present) |
| `wear/src/main/kotlin/app/aaps/wear/interaction/menus/PreferenceMenuActivity.kt` | `provideElements()` one line, `doAction()` `else` branch | two calls | KUSI: watch faces. The AAPS settings menu shows a row for the active kusi face and opens its settings | `KusiFaceSettingsTest`, `KusiFacesTest`, `KusiWiringTest` (hooks present) |

Not a core touch (new files only, listed for completeness):
- DI: `wear/src/main/kotlin/app/aaps/wear/kusi/KusiWearMemberInjectors.kt` contributes the member injectors of the
  three faces and `QuickBolusActivity` to the wear graph (`@ContributesTo(AppScope::class)`); the stock
  `WearMemberInjectors` is untouched. Guarded by `KusiWiringTest`.
- Base class: `wear/src/main/kotlin/app/aaps/wear/watchfaces/common/KusiWatchFace.kt` is the 3.4 kusi
  `utils/WatchFace.kt` (stock bridge plus `isLiveRender`, `isHeadless`, `latestEpochMillis`, offline render entry
  points) as its own class, because the renderer of the stock 4.x `utils/WatchFace` is private.
- Resources: own files only (`strings_face*.xml`, `strings_halo.xml`, `strings_glass_orbit.xml`,
  `strings_glass_status_short.xml`, `values-de/*`, `xml/watch_face_configuration_{halo,glass,orbit}.xml`,
  `layout/kusi_preference_multiline.xml`, `drawable/watchface_{halo,glass,orbit}.png`). `strings.xml` and the stock
  `preference_material_multiline.xml` stay stock.

Deliberately left stock (no core touch):
- `wear/src/main/res/layout/preference_material_multiline.xml`: the 3.4 kusi build added `@android:id/widget_frame` to
  this shared row, so the checkbox of every two-state preference showed on all watch settings screens. The port gives
  the widget frame only to the kusi face screens (`kusi_preference_multiline.xml`). On the stock screens (Display,
  Interface, Graph, Others, the stock faces) the checkbox box stays invisible; their state is still shown as the
  "An"/"Aus" summary (every stock two-state preference there has `summaryOn`/`summaryOff`) and a tap toggles it.
  Changing the stock layout is an owner decision (see the track report).
- `EventData.Status` (phone-watch contract): round 1 left it stock. Since round 2 (track wear2, below) it has the
  kusi trailing field `lastLoopRunAt`, filled by the phone's `KusiWearLoopRunAt`; the `openApsStatus` fallback below
  is only for a status without it (0).

Data contract of the kusi faces (behaviour an AAPS update can change):
- Loop age, current state (since round 2): the kusi phone sends `Status.lastLoopRunAt` (last field of `Status`) =
  `KusiWearLoopRunAt.of(...)`: `loop.lastRun.lastAPSRun`, the time of every loop run that got an APS result, also
  when nothing is enacted (on AAPSClient the master's suggestion time); 0 when unknown (no run since the phone app
  started). The faces read it through `watchfaces/common/LoopRunTime.kt` and age the loop with the 3.4 limits
  (WARN 6′, BAD 15′, `FaceState.LOOP_WARN_MIN` / `LOOP_BAD_MIN`), as the 3.4.2.6 kusi build did. The round-1
  `Contract4x.kt` extension of that name is deleted (the member replaced it).
- Loop age fallback, only when `lastLoopRunAt` is 0 (a phone without the field, or no run since the phone app
  started): the stock `Status.openApsStatus` = `loop.lastRun.lastTBREnact`, -1 when it is 0. `LoopPlugin` resets it
  to 0 at the start of every loop run and sets it only when the run asks for a temp basal or SMB (the temp basal
  step succeeding), so -1 follows every run that changes nothing, every open-loop run, and a phone app start until
  the first such change. The three faces keep the last valid time in `watchfaces/common/LoopTimeMemory.kt`
  (persisted, key `halo_last_loop_enact`, shared) and age a time from this source with the wider legacy limits
  (WARN 13′, BAD 20′, `FaceState.LEGACY_LOOP_WARN_MIN` / `LEGACY_LOOP_BAD_MIN`). Consequences, in this fallback
  only: a stalled loop turns red 20′ after the last enact; a long run of loop runs that change nothing can show
  amber from 13′ while the loop runs; open loop shows "Offen" (no age alarm); a watch that never received a valid
  time shows grey "--" until the first one. Guarded by `LoopTimeMemoryTest`, `KusiLoopAgeFaceTest` (real faces, -1
  statuses after an enact, loop stop, recreation, open loop), `core:interfaces` `KusiStatusLastLoopRunAtTest` and
  `plugins:sync` `KusiWearLoopRunAtTest`.
- Loop mode: from `Status.loopMode` (`Contract4x.loopMode`); CLOSED, OPEN, LGS map to themselves, every other mode is
  UNKNOWN; "loop off" comes from `Status.externalStatus` (the phone's "disabled" line ending in a newline).


---

<!-- from track phone-widgets -->

# KUSI patches: track phone-widgets

Every touch of a core (non-kusi) file in branch `kusi/4.0.0-phone-widgets`. The kusi phone widgets live in
the new module `:kusi:widgets` (`kusi/widgets`, packages `app.aaps.kusi.widget*`). Core files only get the
hooks below, each marked `// KUSI: <topic>`. Every hook is an added line: `git diff a381cd9108 -- app settings.gradle`
shows additions only, no changed core line.

Ported from the kusi 3.4.2.6 build (AAPS 3.4.2.6 + AutoISF 3.2.1). Nothing here changes dosing math,
SMB/AutoISF logic, limits or loop timing. The quick bolus is compiled in but switched off
(`KusiWidgets.QUICK_BOLUS_ENABLED = false`).

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `settings.gradle` | `include ':kusi:widgets'` | build include, `// KUSI: phone widgets` | new module for the kusi home widget, the lock-screen widget, the quick-bolus confirmation and the wizard entry | `:kusi:widgets:testDebugUnitTest`, compile of `:app` |
| `app/build.gradle.kts` | `implementation(project(":kusi:widgets"))` | one dependency line, `// KUSI: phone widgets` | puts the module (classes, manifest entries, Metro contributions) into the app | `:app` `KusiWidgetsGraphTest` |
| `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` | `@Inject lateinit var kusiWidgetWizard` | one DI field, `// KUSI: widget wizard` | the main activity reaches the armed calculator-pill request | `:app` `KusiWidgetsGraphTest` (hooks present), compile of `:app` |
| `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` | `onCreate`: `kusiWidgetWizard.attach(this, savedInstanceState)` | one call, `// KUSI: widget wizard` | sees the first intent and every `onNewIntent` (listener), so only an armed `OPEN_WIZARD` intent from `WidgetWizardActivity` opens the wizard | `KusiWidgetsGraphTest` (hooks present) |
| `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` | `refreshOnResume`: `kusiWidgetWizard.afterAppProtection(this, result, { navController }, ::handleNavigationRequest)` | one added call, its own line after the unchanged stock `if (result != GRANTED) { ... }` block in the callback of the APPLICATION protection, `// KUSI: widget wizard` | hands the protection result and the activity's own navigation (controller getter, its existing `handleNavigationRequest`) to kusi code. Granted: opens the bolus wizard once per armed tap through the stock `NavigationRequest.Element(ElementType.BOLUS_WIZARD)`, which asks the BOLUS authorization like the overview button; retries up to 3 s while `navController` is not built yet (cold start). Not granted: drops the armed tap. Never throws into the activity | `WidgetWizardTest`, `KusiWidgetPortTest` (`retryUntil`), `KusiWidgetsGraphTest` (hook present, after the unchanged stock block, no `else` added) |
| `app/src/test/kotlin/app/aaps/kusi/KusiWidgetsGraphTest.kt` | new test file | additive (new file in the `:app` tests) | guards the kusi member injectors in the real `AppRootGraph` (next to the stock widget injectors) and the three `ComposeMainActivity` hooks | itself (`:app:testFullDebugUnitTest --tests 'app.aaps.kusi.*'`) |

## Not a file edit, but a core behaviour change through DI

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `kusi/widgets/.../KusiWidgetUpdater.kt` | `@ContributesBinding(AppScope::class, replaces = [WidgetUpdaterImpl::class])` | Metro binding replacement | every `WidgetUpdater.update(from)` (MainApp minute tick and language change, `PostCalculationRunner`, stock `WidgetConfigureActivity`) first calls the stock `WidgetUpdaterImpl.update(from)` unchanged, on the caller's thread, then fans out to the kusi widgets on its own single thread (never on the loop workflow's thread, never throws into or blocks the caller) | `KusiWidgetUpdaterTest` (stock called exactly once per call with the same argument, before the kusi part; a throwing or blocked kusi part never reaches the caller), compile of `:app` (Metro fails on a duplicate `WidgetUpdater` binding) |
| `kusi/widgets/.../app/aaps/ui/widget/LockWidget.kt` | class `app.aaps.ui.widget.LockWidget` | kusi class in a core package name | the launcher and Good Lock LockStar store a placed widget by its component name: the 3.4 name keeps a placed lock-screen widget across the in-place update. No such class exists in 4.x `:ui` | `KusiWidgetPortTest` (component name), `KusiWidgetsGraphTest` (injector) |

## Resources and manifest

All kusi resources are new files in `kusi/widgets/src/main/res`, prefixed `kusi_` (3.4's `widget_layout` would
have silently overridden the stock 4.x `ui` layout of the same name in the resource merge). The receivers and
activities are declared in `kusi/widgets/src/main/AndroidManifest.xml`; the manifests of `:app` and `:ui` are not
edited. `WidgetBolusActivity` and `WidgetWizardActivity` are not exported and have no intent filter. The module
manifest also declares `HIDE_OVERLAY_WINDOWS` (used by `WidgetBolusActivity`), which `:app` already declares, so
the merged manifest keeps one entry; without it `:kusi:widgets:lintDebug` failed with `MissingPermission`.

## Guards inside the kusi module (no core touch)

- `KusiWidget` and `LockWidget` are exported `APPWIDGET_UPDATE` receivers. They render only into their own placed
  ids (`KusiWidgets.ownIds`), never into a stock widget id an update broadcast may carry.
- Renders run whole and in start order (`SerialRenderer`: a fair `Mutex`, as the stock `WidgetUpdaterImpl`'s
  `renderMutex`), so an older render that waits on the database can never put the previous BG back on a widget.
- `WidgetBolusActivity` (quick bolus, switched off) cancels its own open protection prompts in `onDestroy`
  (`OwnProtectionRequests`), so they never show up later in the main activity.

## What the 4.x stock widget keeps

`app.aaps.ui.widget.Widget` (the stock Glance widget) is untouched. In 3.4 the kusi glass widget *was*
`app.aaps.ui.widget.Widget`, so a placed 3.4 home widget turns into the stock 4.x widget after the update; the
kusi widget is placed again as "AAPS kusi".

## Before `QUICK_BOLUS_ENABLED` is switched on

Only after a supervised test on the phone: the PIN, password and biometric prompts in the translucent
`WidgetBolusActivity`; the master's confirmation lines and the `closeAt` auto-close; cancel, home and screen off
discarding the prepared bolus (SMB pause released) and cancelling an open prompt; commit, then IOB and the treatment
entry; the `BOLUS_ERROR` alarm on a failed delivery. One stock `ProtectionCheck` behaviour stays: it holds one
pending prompt per kind, so a widget prompt cancels a prompt the main activity had open at that moment (the main
activity then shows its "authorization failed" dialog). No bolus can follow from that.

---

<!-- from track dosing-guards -->

# Kusi patches to core files of the port (track dosing-guards)

Rule: kusi code lives in new files (packages named `kusi`). A core file of the port only gets a thin hook,
marked `// KUSI: <topic>`. Every such touch is listed here, one section per commit, so that a section can be
merged or dropped together with its commit.

Columns: file, symbol, kind, why, guarding test.


## (a) SMB delivery ratio default 0.2

Commit subject: `DOSING: restore the SMB delivery ratio default 0.2 of AutoISF 3.2.1`

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `core/keys/src/commonMain/kotlin/app/aaps/core/keys/DoubleKey.kt` | `ApsAutoIsfSmbDeliveryRatio.defaultValue` | value change 0.5 to 0.2, marked `// KUSI:` | default of AutoISF 3.2.1 and of the installed build | `core/keys/src/androidHostTest/kotlin/app/aaps/core/keys/kusi/KusiSmbDeliveryRatioDefaultTest.kt` |


## (b) half_basal_exercise_target: migration to mg/dL and range guard

Commit subject: `DOSING: migrate half_basal_exercise_target to mg/dL and guard its range on read` (with its
`fixup!` commit)

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `implementation/src/commonMain/kotlin/app/aaps/implementation/maintenance/migration/PreferenceMigrations.kt` | `migrate()` | one call, last line of the list, `// KUSI:` | runs `KusiHalfBasalTargetMigration` at start-up and on import | `implementation/src/androidHostTest/kotlin/app/aaps/implementation/maintenance/migration/kusi/KusiHalfBasalTargetMigrationTest.kt` |
| `plugins/aps/src/commonMain/kotlin/app/aaps/plugins/aps/openAPSAutoISF/OpenAPSAutoISFPlugin.kt` | `getHalfBasalExerciseTargetMgdl()` | read wrapped in one call, `// KUSI:` | range guard 120..200 mg/dL, else 160 and a log line | `plugins/aps/src/androidHostTest/kotlin/app/aaps/plugins/aps/kusi/KusiHalfBasalTargetTest.kt` |
| `app/src/testFull/kotlin/app/aaps/keys/RawPreferenceStoreScanTest.kt` | `allowed` | one allowlist entry (2 lines) after `InsulinMigration.kt`, `// KUSI:` | the new migration reads the raw store it is handed, like `PreferenceMigrations`; without the entry the scan fails | the scan test itself |

New files (no core touch): `implementation/.../migration/kusi/KusiHalfBasalTargetMigration.kt`,
`plugins/aps/.../kusi/KusiHalfBasalTarget.kt`.


## (c) Watch steps: not-worn and start-up guards, default source phone

Commit subject: `DOSING: guard watch steps like phone steps and make the phone the default step source` (with its
`fixup!` commits)

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `plugins/aps/src/commonMain/kotlin/app/aaps/plugins/aps/openAPSAutoISF/OpenAPSAutoISFPlugin.kt` | `monitorSteps()` | the query line reads 75 minutes (`KusiWatchSteps.HISTORY_MINUTES`) instead of 61 and keeps the records in a `val`; the `chooseSteps` call is replaced by one `KusiWatchSteps.choose` call that also gets the records (2 lines), `// KUSI:` | automatic takes only a fresh, worn watch that has been counting for an hour | `plugins/aps/src/androidHostTest/kotlin/app/aaps/plugins/aps/kusi/KusiWatchStepsTest.kt` (tests through `monitorSteps`) |
| same file | `activityMonitor()` | one `else if` branch (2 lines) after the not-carried branch, `// KUSI:` | not-worn guard for watch steps | same |
| same file | `activityMonitor()` | one `val` (one call) and one `else if` branch (2 lines) after the start-up branch, `// KUSI:` | start-up guard for watch steps | same |
| `core/keys/src/commonMain/kotlin/app/aaps/core/keys/IntKey.kt` | `ActivityMonitorStepSource.defaultValue` | value change 2 to 0, `// KUSI:` | default step source phone, as in AutoISF 3.2.1 | `core/keys/src/androidHostTest/kotlin/app/aaps/core/keys/kusi/KusiStepSourceDefaultTest.kt` |
| `core/keys/src/androidMain/res/values/strings.xml` | `activity_monitor_step_source_summary` | text rewritten in place, `<!-- KUSI: -->` | summary names the watch guards and the automatic rule | none (text) |
| `core/keys/src/androidMain/res/values-de-rDE/strings.xml` | `activity_monitor_step_source_summary` | text rewritten in place, `<!-- KUSI: -->` | German summary, same (the only other translation of this string) | none (text) |

New file (no core touch): `plugins/aps/.../kusi/KusiWatchSteps.kt`.

Deviations from "one thin hook", on purpose:
- `activityMonitor()` has three hook sites (5 lines) inside the decision chain: the two guards have to sit at the
  place where the phone's guards sit, and the start-up guard must switch off inactivity detection only, not the
  whole monitor, so it cannot be folded into the not-worn branch.
- The summary string is rewritten in place instead of adding a kusi string: `GenerateKeyStringsTask` builds
  `KeysStrings` from `res/values/strings.xml` only, so a string in a separate kusi file could not be named by
  the key. On a merge of a new upstream text of this string, keep the kusi text.


## (d) Automation states: set-state fails safe

Commit subject: `DOSING: let setting an undefined automation state fail safe in the APS run and in automations`

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `plugins/aps/src/commonMain/kotlin/app/aaps/plugins/aps/openAPSAutoISF/OpenAPSAutoISFPlugin.kt` | `activityMonitor()` | `setState` call replaced by one `KusiAutomationState.setIfDefined` call, `// KUSI:` | the APS run does not throw without `query_got_up` | `plugins/aps/src/androidHostTest/kotlin/app/aaps/plugins/aps/kusi/KusiSleepStateTest.kt` |
| `plugins/automation/src/commonMain/kotlin/app/aaps/plugins/automation/actions/ActionSetAutomationState.kt` | `doAction()` | `setState` call replaced by one `setIfDefined` call plus a failed-result return (2 lines), `// KUSI:` | the action does not throw for an undefined state or value | `plugins/automation/src/androidHostTest/kotlin/app/aaps/plugins/automation/actions/kusi/KusiActionSetAutomationStateTest.kt` |

New file (no core touch): `core/interfaces/src/commonMain/kotlin/app/aaps/core/interfaces/automation/kusi/KusiAutomationState.kt`.


## (e) SMB minutes above the max are read unclamped (test only)

Commit subject: `DOSING: pin that SMB minutes above the port's limit are read unclamped (test only)`

No core touch. New test file only:
`implementation/src/androidHostTest/kotlin/app/aaps/implementation/sharedPreferences/kusi/KusiSmbMinutesUnclampedTest.kt`.


## (f) AutoISF division-by-zero fallbacks

Commit subject: `DOSING: pin that the kusi division-by-zero fallbacks are not needed in the port (test only)` (with
its `fixup!` commit)

No core touch: no fallback is reachable in a run of the port, so none is ported. New test file only:
`plugins/aps/src/androidHostTest/kotlin/app/aaps/plugins/aps/kusi/KusiDivisionGuardsTest.kt`.


## (g) Libre correction keys fslCal_Slope / fslCal_Offset migration

Commit subject: `DOSING: migrate the Libre correction fslCal_Slope / fslCal_Offset of AutoISF 3.2.1 once` (with its
`fixup!` commits)

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `implementation/src/commonMain/kotlin/app/aaps/implementation/maintenance/migration/PreferenceMigrations.kt` | `migrate()` | one call after `tidepool(sp)`, with `dateUtil.now()` (already a constructor parameter), `// KUSI:` | runs `KusiLibreCorrectionMigration` at start-up and on import | `implementation/src/androidHostTest/kotlin/app/aaps/implementation/maintenance/migration/kusi/KusiLibreCorrectionMigrationTest.kt` |
| `app/src/testFull/kotlin/app/aaps/keys/RawPreferenceStoreScanTest.kt` | `allowed` | one allowlist entry (2 lines) after `FileKeyValueStore.kt`, `// KUSI:` | the new file reads the raw store it is handed, like `PreferenceMigrations`; without the entry the scan fails | the scan test itself |

New file (no core touch): `implementation/.../migration/kusi/KusiLibreCorrectionMigration.kt`.
<!-- from track loop-timing (round 2) -->

# KUSI patches: track loop-timing (round 2)

Every touch of a core (non-kusi) file in branch `kusi/4.0.0-r2-loop-timing`. The two code hooks are `DOSING:`
commits with their sections in `DOSING_REVIEW_R2.md`; the third row is a comment only. New code lives in `kusi`
packages.

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `workflow/src/commonMain/kotlin/app/aaps/workflow/PostCalculationRunner.kt` | `isLoopRunDue`, last statement (plus one import) | hook, `// KUSI: loop-timing`: the four lines that computed `smbFreeAt = lastBolusTime + smbInterval` become one call to `LoopTriggerSmbRule.waitForNextRun` | loop timing (owner-approved): the trigger counted the SMB interval without `SmbIntervalGate`'s 6 s tolerance and dropped runs in which an SMB was allowed (finding of track replay-harness, row above). Now both of its SMB questions go to `SmbIntervalGate.tooSoon`. Loop interval 5 and above: no effect (the rule is not reached). Side effects at loop interval 1 (upper edge of the skip window 6 s later, more SMB-capable runs than 3.4 with non-BG database changes): DOSING_REVIEW_R2.md (1), owner decision before merging | `LoopTriggerSmbGateAgreementTest` (5), `LoopCadenceTableTest` (2), `LoopJitterCadenceTest` (3), `PostCalculationRunnerTest` |
| `workflow/src/commonMain/kotlin/app/aaps/workflow/PostCalculationRunner.kt` | KDoc of `isLoopRunDue`, one sentence | comment only, `KUSI: loop-timing`: "With a loop interval of 1 minute this means a run on every new value" replaced by what the trigger does (values left out by the SMB rule and by the 30 s reading rule; the APS decides after the trigger) | the old sentence was false before and after the fix (`REPLAY_RESULTS.md` 4 and 4b) and is dosing-relevant timing a maintainer would rely on. No code change | none (comment) |
| `plugins/aps/src/commonMain/kotlin/app/aaps/plugins/aps/openAPSAutoISF/DetermineBasalAutoISF.kt` | `determine_basal`, first statements | hook, `// KUSI: smb-triangle`: `lastSmbOn = null; lastSmbOffReason = null` | display only: a run that returns before the SMB decision (CGM data checks, `abortNonFinite`) left the previous run's SMB state for the overview's SMB triangle. No dosing output changes. DOSING_REVIEW_R2.md (3) | `DetermineBasalAutoIsfGoldenTest` (4: 107 golden results, SMB state after early returns) |

New code (no core touch): `workflow/src/commonMain/kotlin/app/aaps/workflow/kusi/LoopTriggerSmbRule.kt`. Kusi file
updated: the KDoc of `ui/src/commonMain/kotlin/app/aaps/ui/kusi/OverviewDisplayRules.kt` (`smbBlocked`), which
described the stale `lastSmbOn`; its `stoppedEarly` rule stays as a second guard.

Note for a port update: plan risk R15 asked for no kusi hooks on the files of the port's BG path (#5148 proposal),
and `PostCalculationRunner` is one of them. This hook is the exception the owner approved for loop timing. On a
rebase that rewrites `isLoopRunDue`, re-apply the rule (both SMB questions to `SmbIntervalGate`) and run the two
guarding tests; if the new trigger has no SMB skip any more, drop the hook and `LoopTriggerSmbRule`.
<!-- from track r2-dash-fixes -->

# KUSI patches: track r2-dash-fixes (round 2)

Branch `kusi/4.0.0-r2-dash-fixes`. Pump-command changes for Omnipod Dash that the round 2 brief lists as approved, each a
`DOSING:` commit with its section in `DOSING_REVIEW_R2.md`; the owner reviews each before it is merged. The production
change is upstream code, byte-equal to dec98d6397, so it carries no `// KUSI:` marker (the `(cherry picked from
commit ...)` line is the marker, as in track upstream-fixes). This supersedes the note at the top of this file (track
upstream-fixes) that `pump/omnipod` is equal to the base.

Provenance, unlike track upstream-fixes: d396447f84 is not a plain cherry-pick. It holds the upstream change, the kusi
test and the doc lines in one commit, and its author is the owner, not the upstream author (Milos Kozak
<m.kozak@sysop.cz>); the upstream author was not kept. `git log --author` and `git blame` therefore do not show the
upstream origin; the cherry-pick line and this file do. The patch-id of the two upstream files equals upstream's, the
patch-id of the whole commit does not, so a rebase onto a release that has dec98d6397 does not skip the commit: its
two upstream files then merge as no-ops (checked with `git merge-tree`) and the kusi test and docs stay. To get the
round 1 form, split the commit before merging (`DOSING_REVIEW_R2.md` section 1, "Provenance").

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `pump/omnipod/common/src/main/kotlin/app/aaps/pump/omnipod/common/bledriver/pod/command/ProgramBolusCommand.kt` | `Builder.setNumberOfUnits` | upstream backport, byte-equal to dec98d6397; `DOSING:` (pump command) | A bolus of 16.15 U was refused (float tail cut by `toInt()`) | `ProgramBolusCommandTest` (upstream, 2 new tests), `KusiProgramBolusPulsesTest` |
| `pump/omnipod/dash/src/test/kotlin/app/aaps/pump/omnipod/common/bledriver/pod/command/ProgramBolusCommandTest.kt` | 2 new tests | upstream backport, byte-equal to dec98d6397 | Test of the fix | itself |
| `pump/omnipod/dash/src/test/kotlin/app/aaps/pump/omnipod/common/bledriver/pod/command/kusi/KusiProgramBolusPulsesTest.kt` (new) | - | **kusi test, new file** | Pulse count and command bytes before and after for every 0.05 U step to 30 U, against a frozen copy of the old lines | itself |

---

<!-- from track phone-battery -->

# KUSI patches: track phone-battery

Every touch of a core (non-kusi) file in branch `kusi/4.0.0-r2-phone-battery` (round 2). New code lives in `kusi`
packages; the core files only get the hooks below, each marked `// KUSI: <topic>`. Ported from the kusi 3.4.2.6
build. The items that change loop inputs or loop timing are `DOSING:` commits with a section in
`DOSING_REVIEW_R2.md`; the others change neither.

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `plugins/sync/src/androidMain/.../nsclientV3/services/NSClientV3Service.kt` | field `kusiWakeLock`, `onCreate` (`NsSocketWakeLock(wakeLock, permanent = config.AAPSCLIENT).also { it.start() }` in place of `wakeLock?.acquire()`), the two `nsSocketFactory.create(...)?.let { kusiWakeLock.wakeful(it) }` | `// KUSI: ns-wakelock`; three changed core lines (the acquire, the two socket creates), one field, one import | `ns-wakelock` (`DOSING:`, review section 1): the NSClient partial wake lock only around socket work (30 s connection work and `settings` frames, 5 s other frames) instead of for the life of the service; AAPSClient keeps the permanent lock | `NsWakeLockHookTest` (fails on the stock service), `NsSocketWakeLockTest`, `NSClientV3ServiceTest` |
| `plugins/smoothing/src/commonMain/.../UnscentedKalmanFilterPlugin.kt` | import, field `kusiSaveThrottle`, `savePersistedParameters` (`kusiSaveThrottle.saved()` and its KDoc line), `onStop` (save when unsaved), `smoothInternal` (`if (kusiSaveThrottle.afterPass(...)) savePersistedParameters()` in place of the unconditional save) | `// KUSI: ukf-save-throttle`; one changed core line (the save call) and one changed KDoc line | `ukf-save-throttle` (`DOSING:`, review section 2): write the learned state every 50 new readings (always in the first 5 of a session, after a reset, on stop) instead of after every pass | `UkfSaveThrottleTest` (4 of 8 fail on the stock plugin), `UnscentedKalmanFilterPluginTest` |
| `app/src/main/kotlin/app/aaps/ActivityMonitoringRegistrar.kt` | constructor (new first parameter `kusiPhoneSensors`), `registerIfPermitted` (new first statement `if (kusiPhoneSensors.sync(context)) return`), KDoc note, one import. The stock body and `registerStepCounter` are kept unchanged and are not run | `// KUSI: phone-sensors`; added lines only (since 2ce823ba34; 1093d0b36e had replaced the body) | `phone-sensors` (`DOSING:`, review section 3): both phone sensors are registered by `app/.../kusi/sensors/KusiPhoneSensors.kt`, only while the activity monitor settings need them | `KusiPhoneSensorsTest` (the two registrar tests and the source scan fail without the guard line) |
| `app/src/main/kotlin/app/aaps/MainApp.kt` | `doInit`: the accelerometer block's `try {` becomes `if (!KusiPhoneSensors.REGISTERS_PHONE_SENSORS) try {`, with two comment lines above it; one import. The stock block itself is unchanged and skipped | `// KUSI: phone-sensors`; one changed core line (since 2ce823ba34; 1093d0b36e had removed the block and four imports) | same | `KusiPhoneSensorsTest` (source scan: the one accelerometer registration lies inside the guarded block) |
| `plugins/sync/src/androidMain/.../xdrip/XdripPlugin.kt` | import, field `kusiStatusLineDedup`, `sendStatusLine` (`if (!kusiStatusLineDedup.shouldSend(status, dateUtil.now())) return` before the broadcast; `} else kusiStatusLineDedup.reset()` when sending is off), `onStop` (`reset()`) | `// KUSI: xdrip-status-dedup`; one changed core line (the closing brace gets the `else`) | `xdrip-status-dedup` (not dosing): an unchanged status line is broadcast again only after 5 min (`plugins/sync/.../kusi/StatusLineDedup.kt`); each broadcast starts xDrip+'s ExternalStatusService in the foreground | `StatusLineDedupTest` (its hook test fails on the stock plugin) |

Status of `ns-wakelock`: the phone-safety section above says it is held back and that nothing there changes loop
timing. With this track merged, that no longer holds: the held-back wake lock change is applied by `1ff99b3d1f`
(`DOSING:`, `DOSING_REVIEW_R2.md` section 1), on the owner's acceptance of 27 Nov for the case with CGM readings
arriving; the CGM-gap bounds in that section still need the owner's confirmation.

Note on the "Held back: `ns-wakelock`" text of track phone-safety above: it proposes adding `"settings"` to the
event switch of `timeoutFor`. `settings` is not a socket event; it is the `colName` of a `create`/`update` frame, so
this track checks the payload instead (`NsSocketWakeLock.isSettingsFrame`).

## phone-battery: not ported, with the reason

- `ns-pointer-writes` (kusi 3.4 4ae724fb56 + 53955413a9, "write the sync pointer per uploaded record, every 50
  skipped records otherwise"). Checked what the 4.x store does first: `shared/impl/src/commonTest/.../kusi/StoreWriteCoalescingTest.kt`.
  A put sends a request into a CONFLATED channel and one saver writes the whole map, so puts that arrive while
  a save runs give exactly one more save with the last value (1,000 puts during one save: 2 saves), but puts that
  arrive while no save runs each give their own save (no time debounce: 50 spaced puts, 50 saves). A skip walk
  that writes faster than a save takes is cut to about walk time / save time saves (1 ms per record against a
  5 ms save: 200 saves for 1,000 records, in virtual time); a walk with an upload per record saves once per record,
  which 3.4 kusi kept as well. So 4.x coalesces part of what the 3.4 commit saved, not all. What 4.x does not
  have at all is the cost that made the 3.4 commit urgent: a `SharedPreferences` commit with a main-thread
  listener callback and an `EventPreferenceChange` per write (`PreferencesImpl.put` of a `LongNonPreferenceKey`
  is a store put plus a flow value; no bus event). Porting the rest means rewriting the ten walk loops of
  `DataSyncSelectorV3` (a core file) with the full-sync generation lock of 53955413a9; that is not a thin hook,
  so it is left as an owner decision: accept the 4.x partial coalescing, or approve a core change of
  `DataSyncSelectorV3` as its own track. The real save time of `EncryptedKeyValueStore` on the phone (and so how many
  saves a "Cleanup databases" full sync still causes) is not measured; it needs the phone.
- `automation-charging-runs` (the run-reduction half of kusi 3.4 93fd158743). The other half, no write of the
  rules after every run, is already in 4.x (`AutomationRuntime.processActions`: "No persist here"). Part of the
  run reduction is in 4.x as well: `chargingStatusFlow` is a `StateFlow` of `ChargingStatus(isCharging,
  batteryLevel)`, so a battery broadcast where only temperature or voltage changed emits nothing (3.4 ran all
  rules on every broadcast, about 54 extra runs an hour while charging; how many of those were level changes was
  not counted). What is left: every 1 % change of the phone's
  battery level runs all rules, charging or not, although no 4.x trigger reads the phone's charging state or
  battery level (`TriggerPumpBatteryLevel` reads the pump). `networkStatusFlow` runs all rules on any change of
  its fields (also VPN, roaming, metered); `TriggerWifiSsid` reads wifi and SSID only. Not ported here: it changes when rules that set temp
  targets or profiles are evaluated (at the next calculation or the 150 s timer instead, so at most one BG
  interval later while readings arrive; in a CGM gap later, see `DOSING_REVIEW_R2.md` section 1), which is loop timing and was not one of the marked `DOSING:` items. Owner decision.
<!-- from track wear2 -->

# KUSI patches: track wear2 (round 2: loop run time, battery, insulin tile, confirm screen)

Branch `kusi/4.0.0-r2-wear2`. Every hook is marked `// KUSI: <topic>`. Phone and watch share the weardata contract:
install them as a matched pair (an older side decodes the newer messages and ignores the new fields; tested).

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `core/interfaces/src/commonMain/.../rx/weardata/EventData.kt` | `Status.lastLoopRunAt: Long = 0L` (last field) | new trailing field | KUSI: wear loop run time. The phone's real loop run time (`loop.lastRun.lastAPSRun`, the client's `openApsTimestamp`), so the faces age the loop with the 3.4 limits 6′ / 15′ instead of the legacy enact fallback 13′ / 20′. 0 = unknown | `core:interfaces` `KusiStatusLastLoopRunAtTest` (last field, both wire formats, old↔new) |
| same file | `ConfirmAction.kusiConfirm: KusiConfirmInputs? = null` (last field) | new trailing field | KUSI: watch confirm screen. Display-only values for the watch's estimates and warnings (class in the new file `KusiConfirmInputs.kt`). The confirm still sends `returnCommand` alone | `core:interfaces` `KusiConfirmInputsWireTest` |
| `plugins/sync/src/androidMain/.../wear/wearintegration/DataHandlerMobile.kt` | imports `KusiWearLoopRunAt`, `KusiWearConfirm`; `sendStatus` `Status(... lastLoopRunAt = ...)` | 2 imports + 1 argument | KUSI: wear loop run time | `plugins:sync` `KusiWearLoopRunAtTest` (incl. source scan) |
| same file | field `kusiWearConfirm`; `shipPrepared` (now `suspend`, new param `kusiRequest: BatchAction.Bolus? = null`, argument `kusiConfirm = kusiWearConfirm.inputs(...)`); `handleBolusPreCheck` and `sendBatchPreCheck` pass `kusiRequest` | 1 field, 1 signature, 1 argument, 2 call arguments | KUSI: watch confirm screen. The values are read after the master's prepare; a client sends none. The stock fields of the ConfirmAction (returnCommand, lines, deferConfirm, wizardDetail) are unchanged | `plugins:sync` `KusiWearConfirmTest` (incl. source scan), stock `DataHandlerMobileWearBolusTest` (34, unchanged, green) |
| `wear/src/main/kotlin/app/aaps/wear/data/ComplicationDataRepository.kt` | `dataStore` | wrapped in `KusiChangeOnlyStore.wrap(...)` | KUSI: wear battery. A sync that changes nothing is not written to flash and does not wake the collectors (faces, complications); content compared by ProtoBuf bytes because `SingleBg.equals` compares only timestamp and colour. `lastUpdateTimestamp` alone is refreshed at most once a minute | `KusiChangeOnlyStoreTest`, `KusiBatteryWiringTest` |
| `wear/src/main/kotlin/app/aaps/wear/watchfaces/utils/BaseWatchFace.kt` | field `kusiChartGate`; new `protected fun kusiSetupChartsIfChanged()` (calls `setupCharts()` when `isRenderOnly` or `kusiChartGate.shouldRebuild(data, lowRes, simpleUi, KusiChartGate.style(sp, <chart colours, pointSize>))`); the data collector calls it in place of `setupCharts()` | 1 field + 1 function (3 lines + comment) + 1 call | KUSI: wear battery. See the two face rows below: the gate only saves anything because `setColorDark()` goes through it too. `onWatchModeChanged` is stock (it reaches `setColorDark` through `setDataFields`) | `KusiChartGateTest`, `KusiChartGateFaceTest`, `KusiBatteryWiringTest` |
| `wear/src/main/kotlin/app/aaps/wear/watchfaces/DigitalStyleWatchface.kt`, `.../CustomWatchface.kt` | `setColorDark()`: `setupCharts()` → `kusiSetupChartsIfChanged()` | 1 line each | KUSI: wear battery. `setColorDark()` ends every `setDataFields()` (every DataStore emission, minute tick, mode change) and rebuilt the chart each time (3.4 replaced the CWF call with `rebuildChartIfDirty()`). Now the chart is rebuilt only when graph or treatments, the low-res mode or the chart style (colours, point size, time frame, the chart preferences BgGraphBuilder reads) changed, or the wall-clock minute changed (the x axis labels "now" with the time, so the chart stays as current as stock); never while the simple UI hides it. A render-only instance builds as stock | `KusiChartGateFaceTest` (drives the real faces under Robolectric, counts builds by the chart's `LineChartData` instance; fails with the stock calls), `KusiBatteryWiringTest` |
| `wear/src/main/kotlin/app/aaps/wear/comm/DataLayerListenerServiceWear.kt` | field `kusiResendDebounce`; Wear→phone message collector `if (kusiResendDebounce.skip(it.payload, nodeKnown = transcriptionNodeId != null))` | 1 field + 1 condition | KUSI: wear battery. At most one `ActionResendData` per 3 s reaches the phone (each one makes the phone send everything); every other message passes untouched. A request while no phone node is known (which `sendMessage` drops) is not counted, so the resend 4.x posts behind the capability lookup is never skipped | `KusiResendDebounceTest`, `KusiBatteryWiringTest` |
| `wear/src/main/kotlin/app/aaps/wear/tile/source/UserActionSource.kt` | `getSelectedActions()` return, `getResourceReferences()` | 2 lines | KUSI: insulin-only input. The user-action tile starts with an "Insulin" button (opens stock `BolusActivity`), then at most 2 user actions (3 buttons, as 3.4: `userList.size < 3`; stock 4.x: up to 4 user actions), without the "User Action Requested" toast | `KusiInsulinOnlyTest` (incl. source scan), stock `UserActionSourceTest` (adapted, marked KUSI) |
| `wear/src/test/kotlin/app/aaps/wear/tile/source/UserActionSourceTest.kt` | expectations | stock test adapted | KUSI: insulin-only input. Insulin button first, cap Insulin + 2, no toast message | itself |
| `wear/src/main/kotlin/app/aaps/wear/interaction/actions/TreatmentActivity.kt` | `rememberPagerState(pageCount = ...)`, `when (...)` page mapping | 2 lines | KUSI: insulin-only input. No carbs page: insulin, then confirm; the confirm sends the stock `ActionBolusPreCheck(insulin, carbs = 0)` | `KusiInsulinOnlyTest` |
| `wear/src/main/kotlin/app/aaps/wear/comm/DataHandlerWear.kt` | `ConfirmAction` handler | 1 line | KUSI: watch confirm screen. Puts `kusiConfirm` as JSON into the extra `KusiConfirm.KEY_INPUTS` | `KusiConfirmMatchTest` (source scan) |
| `wear/src/main/kotlin/app/aaps/wear/interaction/actions/AcceptActivity.kt` | `onCreate` (`val kusi = KusiConfirm.matching(...)`); lines page (sections under the lines); `WizardDetailPage` (new slot `kusiExtra`, called at the end of its column, call site passes it); `WizardConfirmPage` (new param `kusiTop`: title text, colour and size, tick tint) | 1 + 1 + 3 + 5 lines | KUSI: watch confirm screen. Shown only when the values' bolusId and kind match the returnCommand (wizard: also its result). `confirm()` is unchanged: it sends the stock actionKey or `ActionWizardConfirmed(bolusId, correctionU)` | `KusiConfirmMatchTest` (hooks, `confirm()` free of kusi code), `KusiAcceptActivitySmokeTest`, `KusiConfirmBuilderTest`, `KusiConfirmTextTest` |

New files (no core touch): `core/interfaces/.../rx/weardata/KusiConfirmInputs.kt`;
`plugins/sync/.../wear/wearintegration/kusi/KusiWearLoopRunAt.kt`, `KusiWearConfirm.kt`;
`wear/.../kusi/KusiChangeOnlyStore.kt`, `KusiChartGate.kt`, `KusiResendDebounce.kt`, `KusiInsulinOnly.kt`,
`wear/.../kusi/confirm/KusiConfirmDetails.kt`, `KusiConfirmText.kt`, `KusiConfirmUi.kt`;
`wear/src/main/res/values{,-de}/strings_kusi_confirm.xml` (names `kusi_confirm_*`).

Changed kusi files of round 1 (not core): `watchfaces/common/Contract4x.kt` (its `Status.lastLoopRunAt` extension is
deleted, the member replaces it), `LoopRunTime.kt` and `LoopTimeMemory.kt` (docs), `HaloWatchface.kt`,
`glass/GlassWatchface.kt`, `orbit/OrbitWatchface.kt` (the extension import removed).

Supersedes two statements of the round-1 section "core touches of the kusi 4.x line" above (rewritten there in
the wear-polish round, r8): `EventData.Status` now HAS `lastLoopRunAt`, and the faces age the loop with it
(6′ / 15′); the `openApsStatus` / `LoopTimeMemory` fallback with 13′ / 20′ applies only to a status from a phone
without the field (value 0).

Behaviour notes:
- Confirm values on the phone: the batch amount is capped with the same constraint calls as the master's
  `prepareBatch` (`applyBolusConstraints`, `applyCarbsConstraints`, the negative-carbs clamp) right after the prepare,
  so the estimate is for the offered dose; what the watch names as delivered stays the master's lines. ISF is
  `getProfileIsfMgdl()` (never `getIsfMgdl`, which runs AutoISF and writes its cache). Delivery speed: Omnipod and
  Medtronic 40 s/U (per pump unit, divided by the insulin concentration).
- The phone sends the ConfirmAction as JSON with the default `Json`, which throws on NaN / Infinity. `KusiWearConfirm`
  therefore sets every non-finite value to null (its row stays out), sends no values when the amount is not finite,
  and sends no values when the result still does not encode: a bad display value can never cost the stock confirm
  (`KusiWearConfirmTest`, round-trip through `serialize()` / `deserialize()`).
- The wizard's calculation page shows the stock "New IOB" (the IOB terms the wizard included plus the dose); the kusi
  effect card leaves its own IOB row out for wizard confirms, so the page never shows two "IOB after" values.
- Fill/prime confirms carry no values (they do not go through `shipPrepared`; the 3.4 fill details are not ported).
- Not ported from 3.4 battery work: the complication gating per sync (4.x refreshes once per Status and round 1 asks
  only bound sources), the loop-states tile rotation (4.x keeps the running-mode list token while the modes are
  unchanged), payload logging, `INTENT_NEW_DATA` (no receivers in 4.x), the Circle face history filter, and the CWF
  JSON parse of its definition on every `setDataFields()` (left stock). The `setColorDark` chart rebuild IS gated
  (rows above).
- The chart gate saves the rebuilds of the emissions between two minute ticks, not the once-a-minute rebuild of the
  stock face (kept for the "now" label). The kusi Halo, Glass and Orbit faces do not extend BaseWatchFace and are
  not affected; this is battery for the stock Digital and Custom faces only.

Review fixes (round 2 review, 27 Nov): non-finite confirm values (`c6aab71a61`), `setColorDark` chart gate with the
minute rule instead of the 5-min bound (`fc5968da8e`), debounce counts only sendable requests (`dc68897bbb`), tile
Insulin + 2 as 3.4 (`b3b5c3984b`), no kusi IOB row on the wizard page (`523538c7cf`), smoke tests read the composed
texts (`c49e89d088`), unused `kusi_confirm_kind_*` strings removed (`416ed722b2`).

# KUSI patches: track testapp (round 2)

"AAPS 4 Test" (`info.nightscout.androidaps.kusi4test`), the 4.x app with the virtual pump only, to run next to the
real AAPS on the loop phone. See `kusi/testapp/README.md`.

## Core touches

None in source or build files. The real build is unchanged: `:kusi:testapp` is not in `settings.gradle` and no core
file names it. Only `kusi/testapp/kusi4test.init.gradle` (passed by `make build-test`) includes it.

- `Makefile`: new targets `build-test`, `verify-test`, `install-test` (and `GRADLEW ?= ./gradlew`). The existing
  targets are unchanged.

## What the init script changes in the test build only (full variants of `:app`)

- applicationId, `app_name` resValue, `appIcon`/`appIconRound` placeholders, versionName suffix `-kusi4test`.
- Removes every `:pump:*` project from `fullImplementation` except `:pump:virtual` (fails if it finds none, so a
  changed `app/build.gradle.kts` is noticed) and adds `:kusi:testapp`.
- Overlay manifest `kusi/testapp/app-overlay/AndroidManifest.xml` (`tools:node="remove"`): Bluetooth and SMS
  permissions, `app.aaps.weardata.permission`, `SmsReceiver`, `DataLayerListenerServiceMobile`, `WearDataReceiver`,
  `OHLoginActivity`, `RedirectUriReceiverActivity`, `AuthFlowIn`, `IQGarminBindingService`; Firebase collection
  meta-data off; every widget receiver (`KusiWidget`, `LockWidget`, the five stock widgets) and the activities
  `KusiWidgetConfigureActivity`, `WidgetConfigureActivity`, `WidgetBolusActivity`, `WidgetWizardActivity`. If a
  component is renamed upstream, the merge does not fail, but `make verify-test` does (no `android.appwidget.provider`,
  no widget class name in the manifest).
- Asset `logback.xml` generated from `app/src/main/assets/logback.xml` with `EXT_FILES_DIR`
  `/storage/emulated/0/Documents/aapsLogs_kusi4test` (fails if the old path is not found; `verify-test` checks it).
- `processFull*GoogleServices` reads the dummy `kusi/testapp/google-services.json`.
- `:app` build directory `app/build/kusi4test`; `kusi/testapp/app-test` joins the full debug unit tests.
- In `testFull*UnitTest` it excludes six `:app` test classes that check the real build's pump driver wiring
  (`PumpDriverBucketTest`, `PumpViewModelsTest`, `PumpEntryPointInjectorsTest`, `GraphScopeStabilityTest`,
  `PluginLifetimeWorkScanTest`, `PreferenceKeySnapshotTest`; the last would rewrite the tracked `prefs-schema.txt`).
  The real build runs them.

## Core behaviour replaced through DI (test build only)

- `ConfigBuilder`: `KusiTestConfigBuilder` (`replaces = [ConfigBuilderImpl::class]`) runs `KusiTestInterlock` before
  `initialize()` and `applyConfiguration()`, then delegates. It refuses `performPluginSwitch`, `requestPluginSwitch`
  and `confirmPumpPluginSwitch` with `enabled = true` for the forbidden plugins and for any pump but the virtual one
  (the enforcement alone does not stop `PluginBase.setPluginEnabled` from running `onStart`). The interlock adds an
  `EnforcedState.Disabled` enforcement to NSClientV3, SmsCommunicator, Tidepool, OpenHumansUploader, Xdrip, Tizen,
  Garmin and Wear plugins (mutating their public `PluginDescription.enforcements`), writes their
  `ConfigBuilder_Enabled_*` keys false, and writes NS upload, client control, SMS remote commands/numbers, Firebase,
  the four cloud export switches off and the cloud storage type `local`. A pump plugin other than
  `VirtualPumpPlugin` makes it throw (app start fails, closed).
- `ImportExportPrefs`: `KusiTestImportExportPrefs` (`replaces = [ImportExportPrefsImpl::class]`) filters the
  imported values in decrypt, preview and execute (`KusiTestRules.filterImport`; it also drops `aaps_directory` and
  the `google_drive_*` keys and sets the virtual pump type to Omnipod Dash when the export selects the Dash). Before
  every export (manual, unattended, CSV) and after every destination change it writes the cloud switches off and
  local on, so the stock code never reaches the cloud provider; it lists no cloud import files.
- `CloudDirectoryManager`: `KusiTestCloudDirectoryManager` (`replaces = [CloudDirectoryManagerImpl::class]`) refuses
  the Google Drive sign-in, connection test and setup; `enableAllCloudExport` resets the export to local.
- `FileListProvider` and `PrefsFileInfo`: `KusiTestFileListProvider` (`replaces = [FileListProviderImpl::class]`)
  writes only when the AAPS directory's name contains "test" (exports, temp, extra, watch faces), names settings
  exports `<date>_<flavor>_kusi4test.json`, and moves the APS result dumps to `Documents/AAPS_kusi4test/results`.
  Reading the settings exports of any folder is delegated.
- `KusiTestEarlyInit` (content provider) sets the `disableFirebase` system property before `MainApp.onCreate`.

## Port updates

If upstream renames one of the plugins above or a replaced binding, `KusiTestAppGraphTest` fails (the names must be in
the graph, the four bindings must be the test build's). If the pump driver wiring in `app/build.gradle.kts` or the log
path in `logback.xml` changes, the init script fails the build. The decorators delegate with `by`, so a method
upstream adds to `ConfigBuilder`, `ImportExportPrefs`, `FileListProvider` or `CloudDirectoryManager` would pass to
the stock code unchecked: `KusiTestDecoratorsTest` pins the reviewed method names of the four interfaces, so a new
one fails there and gets a decision.

<!-- from track every-reading (round 3) -->

# KUSI patches: track every-reading (round 3)

Every touch of a core (non-kusi) file in branch `kusi/4.0.0-r3-every-reading`. One code hook, a `DOSING:` commit
with its section in `DOSING_REVIEW_R3.md` (1).

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `workflow/src/commonMain/kotlin/app/aaps/workflow/PostCalculationRunner.kt` | `isLoopRunDue`, after the reading rule (first `return false`) | hook, `// KUSI: every-reading`: 2 comment lines and `if (LoopTriggerSmbRule.runsOnEveryReading(loopInterval)) return true` | loop timing (owner-approved): at loop interval 1 the trigger has no SMB rule, every reading at least 30 s after the last looped one runs the loop, as the installed 3.4 build does. The SMB interval stays with `SmbIntervalGate` in the APS, `LoopPlugin` and `CommandSMBBolus` (untouched). Loop interval 2 to 10: no effect (pinned) | `EveryReadingTriggerTest` (6), `LoopTriggerSmbGateAgreementTest` (5), `EveryReadingSmbGateTest` (3), `LoopCadenceTableTest` (2), `LoopJitterCadenceTest` (3), `PostCalculationRunnerTest` |

New code (no core touch): `LoopTriggerSmbRule.runsOnEveryReading` and `EVERY_READING_LOOP_INTERVAL_MS` in the kusi file
`workflow/src/commonMain/kotlin/app/aaps/workflow/kusi/LoopTriggerSmbRule.kt`. New kusi tests:
`workflow/src/androidHostTest/kotlin/app/aaps/workflow/kusi/EveryReadingTriggerTest.kt`,
`kusi/replay/src/androidHostTest/kotlin/kusi/replay/EveryReadingSmbGateTest.kt`,
`kusi/replay/src/androidHostTest/kotlin/kusi/replay/EveryReadingTempBasalTest.kt` (what a run with the SMB gate
closed does with the temp basal; no production code behind it changed).

Known stale comment in a core file, not edited: the KDoc of `isLoopRunDue` keeps the round 2 sentence
("KUSI: loop-timing. With a loop interval of 1 minute this is not a run on every new value ...", second row of the
round 2 table above). Since this track it is wrong for loop interval 1; the hook comment under it says so. It can
only be corrected in the core file. The sentence is kusi's own text (that row), so correcting it changes an
existing touch and adds none; the proposed wording is in `DOSING_REVIEW_R3.md` (1) "Not done" and waits for the
owner's yes. Until then: do not take the KDoc as the rule, `EveryReadingTriggerTest` is.

Note for a port update: the hook sits on `PostCalculationRunner`, like the round 2 hook (plan risk R15). On a rebase
that rewrites `isLoopRunDue`: at loop interval 1 the function must return true for every `sinceLastRun` of at least
`loopInterval - READING_JITTER` before anything reads the last bolus; run `EveryReadingTriggerTest`. If upstream's
trigger has no SMB skip and no loop interval gate, drop both hooks and `LoopTriggerSmbRule`.

---

<!-- from track r3-limits-history -->

# KUSI patches: track r3-limits-history

Core touches of branch `kusi/4.0.0-r3-limits-history`. Dosing and history reviews: `DOSING_REVIEW_R3.md`.

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `core/keys/src/commonMain/.../IntKey.kt` | `ApsMaxMinutesOfBasalToLimitSmb`, `ApsUamMaxMinutesOfBasalToLimitSmb`: `max` | two literals, 120 -> 600, marked `KUSI: smb-minutes` | a stored 240 minutes (kusi 3.4 limit 600) stay settable; with 120 the first touch of the settings slider stored 120 and halved the SMB cap. Side effect: the row is a value with a typing dialog instead of a slider (more than 200 steps) | `KusiSmbMinutesLimitTest` (`:core:keys`), `KusiSmbMinutesSettingsScreenTest` and `KusiSmbMinutesRowTest` (`:core:ui`), `KusiSmbMinutesUnclampedTest` (`:implementation`), `KusiSmbMinutesMaxBolusTest` (`:plugins:aps`) |
| `database/impl/src/commonMain/.../AppRepository.kt` | `cleanupDatabase`: `kusiNow`, and the argument of `deleteOlderThan` for temporary targets, effective profile switches, profile switches, running modes | one local value + four call arguments, marked `// KUSI: history-protection`; rule in the new `database/impl/.../kusi/KusiCleanupProtection.kt` | a record still in force (profile at the cutoff, profile switch / running mode / temporary target in force now) is not deleted for being older than the cutoff; stock has holes that a short history makes real (DOSING_REVIEW_R3.md section 2) | `KusiCleanupProtectionDbTest` (`:database:impl:jvmTest`, real SQLite), `KusiCleanupProtectionTest` (`:database:impl:testAndroidHostTest`) |
| `implementation/src/commonMain/.../maintenance/PeriodicMaintenance.kt` | `cleanupDatabase` (two calls: `KusiHistoryKeep.keepDays`, `passDone`), `nextCutoff` (parameter `keepDays` in place of `KEEP_DAYS` twice, `KusiHistoryKeep.loweredByMs` added to the limit) | hook, marked `// KUSI: history-days`; logic in the new `implementation/.../maintenance/kusi/KusiHistoryKeep.kt` | the daily cleanup keeps the days of the kusi setting (default 186 = stock, 16..186) | `KusiHistoryKeepTest`; the stock `PeriodicMaintenanceTest` unchanged |
| `implementation/src/commonMain/.../sharedPreferences/PreferencesImpl.kt` | `prefsList` seed: `+ KusiHistoryIntKey.entries + KusiHistoryIntNonKey.entries` | one expression, marked `// KUSI: history-days`; keys in the new `core/keys/.../kusi/KusiHistoryKeys.kt` | a key must be registered to be exported (`isExportableKey`) | `KusiHistoryDaysMigrationTest` ("the setting is exported ...") |
| `implementation/src/commonMain/.../maintenance/migration/PreferenceMigrations.kt` | `migrate`: one call appended | hook, marked `// KUSI: history-days`; new `.../migration/kusi/KusiHistoryDaysMigration.kt` | the 3.4 key `maintenance_cleanup_days` (for example 14) is carried over to `kusi_history_keep_days` (as 16) | `KusiHistoryDaysMigrationTest` |
| `ui/src/commonMain/.../search/BuiltInSearchables.kt` | `maintenance.items`: one entry | list entry, marked `// KUSI: history-days` | the setting is a row of the maintenance settings (and searchable) | `KusiHistorySettingVisibleTest` |

Merge notes for this track:
- `PreferenceMigrations.migrate`: the new call is appended after the `KusiHalfBasalTargetMigration` line; order
  does not matter, the keys differ.
- The setting row has an English literal text (`TextRef.Literal`); no string resource of a core module was touched.
## Track objectives-off (round 3, owner decision 27 Nov 2026)

The Objectives never restrict this build (`KusiObjectives.restrictionsOff = true`). Reason: Objective progress is
device state that a settings import does not bring, so a fresh install would block closed loop, SMB and automations.
All other constraints (Safety, max IOB, pump limits) are unchanged.

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `plugins/constraints/.../objectives/ObjectivesPlugin.kt` | the 7 constraint functions, 1 import | hook: early return, marked `// KUSI: objectives-off` | switch applies | `ObjectivesPluginTest.kusiSwitchOnLeavesEveryConstraintUntouchedOnAFreshInstall`, `kusiSwitchIsOnByDefaultInThisBuild` |
| `plugins/constraints/.../ObjectivesPluginTest.kt`, `ConstraintsCheckerImplTest.kt` | `@BeforeEach` | 1 line each: switch off | the stock tests keep testing the stock restrictions | themselves |

Revert: set the initial value in `objectives/kusi/KusiObjectives.kt` to `false`.
## Track loop-default (round 3)

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `core/keys/.../IntKey.kt` | `ApsLoopInterval.defaultValue` 5 -> 1 | changed default, marked `// KUSI: loop-interval-default` | 3.4 has no such key; an in-place update would otherwise loop on every 5th reading | `KusiLoopIntervalDefaultTest` |

<!-- from track r6-widget -->

# KUSI patches: track r6-widget (27 Nov, home widget on a One UI phone)

Branch `kusi/4.0.0-r6-widget`. No core file is touched: every change is inside `kusi/widgets`.

| File | Change | Why | Test |
|---|---|---|---|
| `kusi/widgets/src/main/res/layout/kusi_widget_layout.xml` | `history_block`: `layout_height` `wrap_content` -> `match_parent`, `gravity="center_vertical"` | The BG row is `wrap_content` and `bg_block` is `match_parent`; LinearLayout ignores a `match_parent` child for the row height while a sibling is `wrap_content`, so the history column alone set it. Without the 14 day mean / HbA1c rows (database younger than 7 days, or a widget lower than 179 dp) that is 51 dp: the 64 dp BG lost its lower part and the decimal comma ("7 3" on a One UI phone at 5 x 3), the stale state its age line, the no-data state its second line. With both children `match_parent` the row takes the taller one. With all five history rows nothing moves (same pixel positions before and after) | `KusiWidgetLayoutTest` (real `KusiWidget` RemoteViews laid out by the framework code at 406 x 207, 406 x 321 and 360 x 170 dp; 5 of its cases fail on the old layout) |
| `kusi/widgets/src/main/res/xml/kusi_widget_info.xml` | `minHeight` and `minResizeHeight` 170 dp -> 110 dp (the stock value, and what 3.4 declared until 24 Oct) | 170 dp put the widget at 5 x 3 on a One UI phone with no way down to 2 rows. Measured on the Pixel launcher with a probe app: 170 dp and 140 dp -> 4 x 3, 110 dp -> 4 x 2, `previewImage` vs `previewLayout` no difference. **Assumption, not verified on One UI:** that it follows the same rule and that the 3.4 widget is 5 x 2 because it was placed before 24 Oct (placement date not recorded; plain cell arithmetic on One UI, 2 rows = 207 dp, would allow 170 dp too). If the widget still comes up 5 x 3 it is fully readable there. Side effect: the provider allows heights below the 130 dp the layout needs (bottom row cut, BG value whole); only reachable on a launcher with a 1 row size of 110 dp or more | `KusiWidgetLayoutTest` (`provider heights are pinned at the stock 110 dp` pins the literals only; `below the declared rows ...` covers 130 and 110 dp) |
| `kusi/widgets/build.gradle.kts` | `testImplementation(libs.org.robolectric)`, `testRuntimeOnly(libs.org.junit.vintage.engine)` | test only: `KusiWidgetLayoutTest` runs with the Robolectric JUnit4 runner next to the Jupiter tests | `:kusi:widgets:testDebugUnitTest` (135 tests) |

A widget that is already placed keeps its rows (seen on the Pixel launcher): after the update it has to be removed
and placed again ("AAPS kusi"). Whether One UI then gives 5 x 2 has to be read off the phone; also try to drag it
down to 1 row there (it should not be possible; if it is, raise `minResizeHeight`).

<!-- from track r7-display-settings -->

# KUSI patches: track r7-display-settings (27 Nov, display settings of 3.4 carried over)

Branch `kusi/4.0.0-r7-display-settings`. Display only: no dosing, loop, limit, target, pump or CGM setting is read
or written. Of the display settings of 3.4 only the overview graph setup had no reader in 4.x and a real
counterpart; it is converted once. The rest is carried by 4.x under the same names, has no counterpart, or already
matches 4.x (list in the track report).

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `implementation/src/commonMain/.../maintenance/migration/PreferenceMigrations.kt` | `migrate`: one call appended | hook, marked `// KUSI: graph-config`; logic in the new `.../migration/kusi/KusiGraphConfigMigration.kt` | the graph setup of AutoISF 3.2.1 on 3.4 (`graphconfig`, 21 flags per graph) is read by nothing in 4.x: after the update the AutoISF graphs were gone and a COB graph was shown. Converted once to `compose_graphconfig`; a setup made in 4.x wins; what is not a 21-flag setup is not read. Never throws: it runs inside `MainApp`'s start, where an exception would stop plugin start (`config.initFailed`); an error is logged, the old name is removed all the same and the port's default graphs apply | `KusiGraphConfigMigrationTest` (`:implementation`, 31 tests), `KusiGraphConfigFormatTest` (`:app`: the port's `GraphConfigRepositoryImpl` reads back what the migration writes, and its own `toJson` writes the same text) |
| `app/src/testFull/.../keys/RawPreferenceStoreScanTest.kt` | `allowed`: one entry | guard list entry, marked `// KUSI: graph-config migration` | the migration takes the raw store, like the other migrations | itself |

New files (no core touch): `implementation/.../migration/kusi/KusiGraphConfigMigration.kt`,
`implementation/src/androidHostTest/.../migration/kusi/KusiGraphConfigMigrationTest.kt`,
`app/src/testFull/kotlin/app/aaps/kusi/KusiGraphConfigFormatTest.kt`. No new key: `compose_graphconfig`
(`StringNonKey.ComposeGraphConfig`) is the port's own, registered and exported.

Merge notes for this track:
- `PreferenceMigrations.migrate`: the call is appended after the `KusiHistoryDaysMigration` line; order does not
  matter, the keys differ.
- Port update: `KusiGraphConfigMigration.toJson` copies the format of `GraphConfigRepositoryImpl.toJson`, which
  `:implementation` cannot reach. A format change upstream fails `KusiGraphConfigFormatTest`; adapt the copy. A new
  `SeriesType` needs nothing here. If upstream ever migrates `graphconfig` itself, drop this file and the hook.
- The 3.4 name is removed when the migration has run; the old SharedPreferences file that the port keeps for one
  release still has it.

<!-- from track r8-quicklaunch -->

# KUSI patches: track r8-quicklaunch (28 Nov, 3.4 overview buttons on the 4.x toolbar)

Branch `kusi/4.0.0-r8-quicklaunch` (from `kusi/4.0.0-r7-display-settings`). Display only: a toolbar button opens the
same dialog as the Treatments sheet; no dialog, bolus, wizard, loop or limit code is touched.

3.4 had one-tap buttons below the graphs, chosen by `show_*_button` (for example Insulin, Carbs, Wizard on; Treatment,
CGM, Calibration off). In 4.x the same switches only choose the buttons of the Treatments sheet (left as they are),
and the overview has the quick-launch toolbar `quick_launch_actions`. Its stock default names the type `wizard`, which
resolves to nothing (the wizard's type is `bolus_wizard`), so stock 4.x shows only the gear. The default and the type
are not changed. Instead, once, the switches that were on become toolbar actions in the 3.4 order, gear last. That
example gets `[{"type":"insulin"},{"type":"carbs"},{"type":"bolus_wizard"},{"type":"quick_launch_config"}]`
(Insulin, Carbs, Bolus wizard, gear; 3.4 layout order: treatment, insulin, carbs, wizard, calibration, cgm).

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `implementation/src/commonMain/.../maintenance/migration/PreferenceMigrations.kt` | `migrate`: one call appended | hook, marked `// KUSI: quick-launch`; logic in the new `.../migration/kusi/KusiQuickLaunchMigration.kt` | carries the 3.4 buttons onto the toolbar once. Taken only from a store holding the four switches 3.4 stored together (treatment, insulin, carbs, wizard; 4.x stores them one by one, only when changed), so an empty store gains nothing (stock `PreferenceMigrationsTest`) and a fresh 4.x install keeps the stock toolbar while at least one of the four has never been changed (see "Accepted limit" below). A store with some of the switches but not all four gets one debug line naming the missing ones. A toolbar already in the store is left as it is. All switches off: nothing written. Never throws (it runs inside `MainApp`'s start); an error is logged and the stock toolbar applies | `KusiQuickLaunchMigrationTest` (`:implementation`, 34 tests), `KusiQuickLaunchFormatTest` (`:app`, 7 tests: the port's `QuickLaunchSerializer.fromJson` reads the written text back as exactly Insulin, Carbs, Wizard, gear; `toJson` of those actions writes the same text; the toolbar's load validation keeps them) |
| `implementation/src/commonMain/.../sharedPreferences/PreferencesImpl.kt` | `prefsList` seed: `+ KusiQuickLaunchBooleanNonKey.entries` | one line, marked `// KUSI: quick-launch`; key in the new `core/keys/.../kusi/KusiQuickLaunchKeys.kt` | the done flag `kusi_quick_launch_migrated` must be registered to be exported: a settings file of this build carries it, so its import never converts Treatments-sheet switches; a 3.4 file does not, so its import brings the buttons like the update in place | `KusiQuickLaunchMigrationTest` ("the done flag and the toolbar are registered and exported") |
| `app/src/testFull/.../keys/RawPreferenceStoreScanTest.kt` | `allowed`: one entry | guard list entry, marked `// KUSI: quick-launch migration` | the migration takes the raw store, like the other migrations | itself |
| `app/src/testFull/resources/prefs-schema.txt` | one line `kusi_quick_launch_migrated\|KusiQuickLaunchBooleanNonKey\|true` | snapshot | the new key, exported | `PreferenceKeySnapshotTest` |

New files (no core touch): `core/keys/.../kusi/KusiQuickLaunchKeys.kt`,
`implementation/.../migration/kusi/KusiQuickLaunchMigration.kt`,
`implementation/src/androidHostTest/.../migration/kusi/KusiQuickLaunchMigrationTest.kt`,
`app/src/testFull/kotlin/app/aaps/kusi/KusiQuickLaunchFormatTest.kt`.

Log line after the update (AAPS log, tag CORE, once):
`KUSI: quick-launch: 3.4 overview buttons carried over to 'quick_launch_actions' = [{"type":"insulin"},{"type":"carbs"},{"type":"bolus_wizard"},{"type":"quick_launch_config"}]`
If instead the log shows `KUSI: quick-launch: not a 3.4 store (missing ...), the toolbar is left at the port's
default` (DEBUG, on every start), the store lacked one of the four switches and nothing was carried over.

The premise that a real 3.4 store holds all four switches was checked read-only on 28 Nov in a copy of 3.4 phone
data on an emulator (`shared_prefs/info.nightscout.androidaps_preferences.xml`, the 3.4 file the port moves into its
store on the first start): all six `show_*_button` stored as booleans (treatment false, insulin true, carbs true,
wizard true, calibration false, cgm false), no `quick_launch_actions`, `simple_mode` false.

Accepted limit: the 3.4 check is "all four switches stored, no done flag, no toolbar". A fresh 4.x install reaches the
same state once all four have been changed in the Treatments-sheet settings, because the port never writes the stock
toolbar (`MainViewModel.refreshQuickLaunch` writes only when its check drops an item). The next start then puts the
switches that are on onto the toolbar, once, and sets the flag. Display only (the same buttons as the Treatments
sheet; the toolbar setup changes them), and not the case of an update from 3.4. Not tightened with a 3.x-only key on
purpose: a wrong guess there would cost an updated 3.4 install its buttons. Pinned by `accepted limit - a fresh install that has changed all
four Treatments-sheet switches is taken for a 3_4 store, once`.

Merge notes for this track:
- `PreferenceMigrations.migrate`: the call is appended after the `KusiGraphConfigMigration` line; order does not
  matter, the keys differ.
- Port update: `KusiQuickLaunchMigration.toJson` and the type ids copy `QuickLaunchSerializer` / `QuickLaunchAction`
  of `:ui`, which `:implementation` cannot reach. A change there fails `KusiQuickLaunchFormatTest`; adapt the copy. If
  upstream fixes the stock default (`wizard` -> `bolus_wizard`), `the premise - the port's stock default reads as the
  gear alone` fails: the migration is then still correct for an update from 3.4, the test only asks to look again.
- Not handled: 3.4 simple mode (showed Insulin, Carbs, Wizard whatever was stored); the quick wizard button of 3.4
  (it showed the active QuickWizard entry, 4.x has one toolbar action per entry, to be added by hand).
<!-- from track r7-widget-carryover -->

# KUSI patches: track r7-widget-carryover (27 Nov, widget settings carried over from 3.4)

Branch `kusi/4.0.0-r7-widget-carryover`. One core test file gets an allowlist line; everything else is inside
`kusi/widgets`. Dosing review: `DOSING_REVIEW_R7_widget.md`.

| File | Change | Why | Test |
|---|---|---|---|
| `app/src/testFull/kotlin/app/aaps/keys/RawPreferenceStoreScanTest.kt` | allowlist entry for `KusiWidgetInheritance.kt`, `// KUSI: widget carry-over` | it opens the old plain settings file (`<package>_preferences`) with `getSharedPreferences`, read only, once | itself (`:app:testFullDebugUnitTest`) |
| `kusi/widgets/.../KusiWidgetInheritance.kt` (new) | reads `appwidget_<id>`, `appwidget_use_black_<id>`, `widget_bolus1_cu_<id>`, `widget_bolus2_cu_<id>` of the highest 3.4 widget id with a tint or an amount from the old file (4.x moves the settings into the encrypted store and keeps that file unchanged for one release) and stores them once as `inherited_*` in `kusi_widgets` | after the in-place update the placed 3.4 widget is the stock 4.x widget; the kusi widget is placed again with a new id, so a copy per id would never be read | `KusiWidgetInheritanceTest` |
| `kusi/widgets/.../KusiWidgetPrefs.kt` | `init` runs the inheritance; a widget id without its own value answers with the inherited tint / dark glass / amounts, otherwise the 4.x default. An inherited amount outside 0.05..3.0 U is ignored (4.x default, never clamped) | own values set in the configuration screen win; the stock keys and the stock widget are not touched | `KusiWidgetInheritanceTest` |
| `kusi/widgets/.../KusiWidgetLanguage.kt` (new), `KusiWidget.kt`, `app/aaps/ui/widget/LockWidget.kt` (kusi class) | the texts the widgets set from code (and the time format) come from a context in the phone's languages (`LocaleManager.systemLocales`, Android 13+) | 4.x makes the AAPS language the app's language through Android (`MainApp.applyAppLanguage`), so the application context, which 3.4 left in the phone's language, became English with AAPS set to "en" while the launcher still resolves the layout labels ("KH", "Ø Glukose") in the phone's language. The AAPS language setting is not changed | `KusiWidgetLanguageTest` |

The stock 4.x widget keeps the 3.4 tint of the placed widget (`appwidget_<id>` is still `IntComposedKey.WidgetOpacity`,
`appwidget_use_black_<id>` is moved to `widget_use_black_<id>` by `PreferenceMigrations.widgetUseBlack`). The
`widget_bolus*_cu_<id>` keys are moved into the store but no 4.x key reads them.

<!-- from track r8-language -->

# KUSI patches: track r8-language (28 Nov, widget texts in the phone's language)

Branch `kusi/4.0.0-r8-language`. Display only: no change to dosing, the quick-bolus switch, bolus or wizard
decisions, thresholds, data sources or timing. No core file is touched: every change is inside `kusi/widgets`.
Follows the r7 language change (`35ca8e69c1`): with the phone in German and AAPS set to "en" the 4.x lock widget read
"TEST  now  ·  IOB 2,80 U", the 3.4 one "jetzt  ·  IOB 2,95 U".

| File | Change | Why | Test |
|---|---|---|---|
| `kusi/widgets/.../KusiWidget.kt`, `app/aaps/ui/widget/LockWidget.kt` (kusi class) | `DateFormat.is24HourFormat(textContext)` instead of `(appContext)` in `timeOfDay` / `sinceText` | without an explicit 12 / 24 h setting on the phone Android takes the clock from the context's language: the English app context gave "Keine Daten seit 1:18 PM" / "seit 1:18 PM" on a German phone | `KusiWidgetLanguageRenderTest` (3 cases fail on `35ca8e69c1`) |
| `kusi/widgets/.../LockWidgetLogic.kt`, `LockWidgetRenderer.kt` | `Texts.badge` (default empty), read with the other texts; the renderer uses it instead of `ctx.getString` on the app context | every code-set text from one context; no visible change ("TEST" is the same in both languages) | same |
| `app/aaps/ui/widget/LockWidget.kt` (kusi class) | the unchanged-state key also holds the texts | the pill words (TIEF / HOCH / ALT / KEINE DATEN) are not in the model: after a phone language change an unchanged state was skipped and kept the old words until the glucose changed | same (`the lock widget's unchanged-state skip ...` fails on `35ca8e69c1`) |
| `kusi/widgets/.../KusiWidgetLanguage.kt` | KDoc only | what goes through the phone-language context, locale list fallback, read once per broadcast | |
| `kusi/widgets/src/main/res/layout/kusi_widget_preview.xml` (new), `drawable/kusi_widget_preview_meter_fill.xml` (new), `values/strings_kusi_widget_preview.xml` (new, numbers only, `translatable="false"`), `xml/kusi_widget_info.xml` `previewLayout` | picker preview of the home widget: sample values, the calculator pill, no quick-bolus pills, column widths by weight | the live layout as preview showed empty meters and an empty quick-bolus pill cut at the right; One UI lays the preview out unscaled in about 270 x 175 dp (One UI screenshot) | `picker previews and widget names ...` (270 x 175 and 406 x 207 dp, nothing cut, German / English words) |
| `kusi/widgets/.../LockWidgetLogic.kt` (new `itemsBelowPillWord`), `app/aaps/ui/widget/LockWidget.kt` (kusi class, calls it after `fit`) | when the pill word moved into the one line of S leaves no room for the next item, the items after it go to the line below, if the height has room | at 192 x 99 dp the German "KEINE DATEN" is too wide for a pill next to "– –"; "seit gestern 23:40" / "seit 26.11. 23:40" were then left out and only "KEINE DATEN" was drawn (3.4 had the same fit). English keeps the pill and showed the time. Now "– –" / "KEINE DATEN" / "seit …" (estimate errs wide: "seit 13:18" too) | `LockWidgetItemsBelowPillWordTest` (new); `KusiWidgetLanguageRenderTest` checks the drawn text of every line at 192 x 99 and fails without it |
| `kusi/widgets/src/main/res/values/strings_lock_widget.xml` | English preview numbers with the decimal comma ("6,4", "1,20 U") | the widget shows the decimal comma in every language | same |
| `kusi/widgets/src/test/.../KusiWidgetLanguageRenderTest.kt` (new) | renders the real `KusiWidget` and `LockWidget` in every state (21 home, 24 lock states, LockStar 192 x 99 and 359 x 274 dp) with an English app context and the phone in de-CH, de-DE, en-US, fr-CH; exact texts and content descriptions; at 192 x 99 the text each one-line view draws (up to its break), not its whole text; nothing left out at 359 x 274 and on the home widget; a list of the other language's words, 12 / 24 h, Simple mode, phone language change, `LocaleManager` empty or failing, Android 12, string coverage (kusi strings, core mmol / mg/dl), picker previews | guards all of the above; on the r6 code (`3f027ac025`) 8 of its 13 cases fail with "now" | itself |

The lock widget's picker preview (`layout/kusi_widget_lock_preview.xml`) is unchanged: `3bc97d5f93` shrank it for a
192 x 99 dp box, reverted in `8b3383ea59`. LockStar's picker on a One UI phone gives it about 270 x 139 dp (screenshot), where
it fits. On that phone the lower ring of the last "%" of "Im Ziel 24 h 94 %" is cut along an arc: the rounded corner of the
picker box (about 27 dp), with the last line about 4 dp above the box's bottom edge and 8 dp from its right edge. The fix
(about 8 dp clear at that corner) belongs to the lock widget clipping audit (r8-lockwidget), which edits this file; it
needs a look at the picker on the phone, Robolectric has no host corner.

Merges: with `kusi/4.0.0-r8-lockwidget` (at `25866829af`) and `kusi/4.0.0-r8-homewidget` (at `37800272c3`) without
conflict; all three merged: `:kusi:widgets:testDebugUnitTest` 203 tests, 0 failures, `LockWidgetClipAuditTest` included
(it renders the moved "seit …" line at 192 x 99 in German too). After that merge `itemsBelowPillWord` estimates with the
system font scale, also where r8-lockwidget's `fit` shrank the model (`Model.fontScale`): it then over-estimates, i.e.
moves the line rather than leave something out.

Not changed: the activities. The bolus explanation and the calculator follow the AAPS language, as in 3.4
(`TranslatedDaggerAppCompatActivity`): English with AAPS on "en". The configuration screen (`KusiWidgetConfigureActivity`,
a plain `Activity`) is English with AAPS on "en" too; in 3.4 it was German on a German phone (`DaggerActivity` without
the language wrap). Owner decision.

Not changed either (core, not kusi): the five stock 4.x widgets of the real build (`app.aaps.ui.widget.Widget`,
`BgGraphWidget`, `CompactBgWidget`, `GlucoseCircleWidget`, `SmallWidget`; the test app removes them). Their texts come
from `rh.gs` / `dateUtil.minAgo(rh, …)`, so they follow the AAPS language: English with AAPS on "en". A placed
3.4 home widget (component `app.aaps.ui.widget.Widget`) becomes the stock 4.x widget at the in-place update, so it is
English until "AAPS kusi" is placed (switch checklist step 13).
<!-- from track r8-lockwidget -->

# KUSI patches: track r8-lockwidget (28 Nov, lock-screen widget clip audit)

Branch `kusi/4.0.0-r8-lockwidget`. No core file is touched: every change is inside `kusi/widgets`. `LockWidget.kt`
(provider, language) is unchanged. Display only: no dosing, no data source, no threshold.

| File | Change | Why | Test |
|---|---|---|---|
| `kusi/widgets/src/main/res/layout/kusi_widget_lock_{l,m,s}_{light,ink}.xml`, `kusi_widget_lock_preview.xml` | `lock_column`: `clipChildren="false"`, `clipToPadding="false"`; in the ink layouts `lock_meta`, `lock_line3`, `lock_line4` get a transparent shadow (`#00FFFFFF`, radius 8); `lock_pill` (all): transparent shadow | TextView clips its text to its padded box widened by the shadow, and the column clipped each line at its bounds. In the Robolectric render (Roboto) the hook of the "j" in "jetzt" lost 2-3 px on the left (German, whenever the meta line is the widest line: 644 of 2484 audit cases), the last letter of the English pill "LOW" / "NO DATA" about 2 px at font scale 1.3. The layouts are the same as in 3.4.2.6, and a 3.4 screenshot from a phone draws the "j" whole: this is margin for other fonts and renderers, not a fix of something seen on the phone. The hook now draws into the column's 8dp padding, so no line loses width. A first try with `paddingStart="3dp"` on the lines (and 3 dp more in `lineWidthDp`) left out "·  zuletzt im Ziel 5,8" at 256 x 99 and was replaced. `#00000000` would not work: TextView ignores a shadow whose colour is 0 | `LockWidgetClipAuditTest` (`self check - a column that clips its lines cuts the j of jetzt`, `drawing the j whole costs no line width - ...`) |
| `kusi/widgets/.../LockWidgetLogic.kt` | `Model.fontScale`; `fit()` last resort: `shrinkToFit` (font scale down in 0.05 steps to at least 0.7 until hero row, height and first item of the S line fit by the estimate) and `dropTooWideItems` (a later item wider than the whole line is left out with the rest) | S at 160 x 72 from font scale 1.15 and at 192 x 80 at 1.3 is taller than the slot: the meta line was cut at the bottom; "since yesterday 11:39 PM" was broken inside ("since yesterd"). Only the last resort changes, and it goes by the estimate (`heightDp`: 1.2 em per line, Roboto draws 1.17 em): where S fits by the estimate, nothing moves. At 192 x 80 and font scale 1.15 the estimate puts S 0.5 dp over the slot although the Roboto render has 1.1 dp to spare, so those cases draw at 1.10 instead of 1.15: margin for Samsung's font, not a measured cut. In German at 192 x 99 and 1.0 no state shrinks; in English only "no data since yesterday" (0.95) | `LockWidgetLogicTest` (`the 192 x 99 LockStar slot keeps the system font size`, `the last resort shrinks the font until S fits`, `an item wider than the whole line is left out, not broken inside`) |
| `kusi/widgets/.../LockWidgetRenderer.kt` | `build()` draws with `model.fontScale ?: systemFontScale` | carries the shrink to the views | `LockWidgetClipAuditTest` |
| `kusi/widgets/src/test/.../LockWidgetClipAuditTest.kt` | new (Robolectric, test only) | Renders the real provider (`LockWidget.onUpdate` with read-only mocks, host size options min = max) through `RemoteViews.apply` at density 2.8125, 23 states x 9 sizes x 2 wallpapers (palettes) x de/en x font scale 1.0/1.15/1.3 = 2484 cases, and fails on any cut: ellipsis, a line hidden by maxLines unless whole items were left out at a " · ", a view lower than its lines, glyphs outside the view's clip, a clipping parent or the widget, the pill background or the arrow outside, overlapping texts. Also: component name and provider sizes as in 3.4, the initial layout after the update shows no value, the picker preview. PNGs and `summary.tsv` (with the font scale the digits and the meta line are drawn with, and the room left over) when `KUSI_CLIPAUDIT_OUT` is set. Glyphs must be inside to the last anti-aliased pixel (no tolerance): the 1 px tolerance of the first version let the column cut the edge of the "f" in "Loop off" | itself: 4 self checks (L digits at 160 x 72, M with line 3 at 192 x 99, overlapping texts, a column that clips its lines); on the old code 1010 of 2484 cases fail, with `fit()` stepping switched off 1438 |

Merging with `kusi/4.0.0-r7-widget-carryover`: both branches append a section at the end of this file, and this file
merges as a union, so both are kept (checked with `git merge-tree`: no conflict). r7 touches none of the other r8
files; it changes `LockWidget.kt` (texts in the phone's language), which `LockWidgetClipAuditTest` drives.
<!-- from track r8-wear-polish -->

# KUSI patches: track r8-wear-polish (28 Nov, watch text and fit before the 4.x switch)

Branch `kusi/4.0.0-r8-wear-polish`. Display and text only: no dosing, amount, gesture, SEND gate, timing or weardata
contract change. Ten stock lines in two files are touched (four in round 1, six after the review); everything else
is in kusi files.

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `wear/src/main/kotlin/app/aaps/wear/interaction/actions/AcceptActivity.kt` | `HorizontalPager` page content | 2 lines: an opening `Box(Modifier.fillMaxSize().padding(bottom = kusiPageDotsClearance(page, isError))) {` and its closing brace, both marked `// KUSI: watch confirm screen (page dots never on a line)`; the stock `when (page)` between them is not re-indented | The page dots (`HorizontalPageIndicator`, bottom centre) sat on the last visible line of the first page ("Profil: ISF 2,5 · IC 13" of the bolus confirm, "Total" of the wizard calculation). The first page now ends 22 dp above the bottom and scrolls there; the confirm page (page 1) and an error page keep their full height. `confirm()` and the confirm button are untouched | `KusiAcceptActivitySmokeTest` (`the page dots never sit on a line of the first page`), `KusiConfirmMatchTest` (hooks, `confirm()` free of kusi code) |
| same file | lines page `Column` modifier | 2 lines: `.padding(top = kusiCurvedTitleClearance(curvedTitle != null))` before `.verticalScroll(...)`, and the stock `.padding(horizontal = 24.dp, vertical = 16.dp)` as `.padding(horizontal = 24.dp).padding(top = kusiLinesTopPadding(...), bottom = 16.dp)`, both marked `// KUSI: watch confirm screen (lines never under the curved title)` | Scrolled, the master's lines ("Bolus: 0,50 U") ran over the curved title (the phone's, "Treatment" on a pair with AAPS in English; "Bestätigen" was the emulator injector's) (the title is drawn under the lines). With a title the scrolling area now starts 22 dp from the top, below the title's ink (~19 dp), and the lines drop their own 16 dp top padding, so the first line moves only 6 dp down. Without a title (error page path is separate): stock values | `KusiAcceptActivitySmokeTest` (same test: scroll area top >= 22 dp), `KusiConfirmMatchTest` |
| same file | `WizardDetailPage` calculation card: header `Row`, "IOB danach" `Text`, "IC \| ISF" `Text`, `WizardDetailRow` `Row` | 4 lines: each modifier gets `.then(app.aaps.wear.kusi.kusiRoundRowInset())` (the "IOB danach" Text gets it as its new `modifier =` line), marked `// KUSI: watch confirm screen (rows inside the round screen)` | Review: the round edge cut both ends of the calculation rows near the top and bottom of the screen ("'C: 13,0" with the card just opened, "·OB … +0,4" scrolled). The modifier (kusi file `KusiRoundRowInset.kt`) moves a row's content in by what the circle cuts at the row's height, capped so it stays on one line with 8 dp between label and value. Layout only: size, place and order of the rows, the ± buttons and the confirm page unchanged | `KusiRoundRowInsetTest` (geometry; the real page on a 454 px round screen, opened and scrolled in 20 px steps, every row inside the circle; fails with the modifier off), `KusiConfirmMatchTest` (4 marked lines) |
| `wear/src/main/kotlin/app/aaps/wear/interaction/activities/LoopStatusActivity.kt` | `HeaderCard` mode name | 1 line: the stock header `Text(` is `app.aaps.wear.kusi.KusiRoundHeaderText(` with the same arguments, marked `// KUSI: language / clipping (a long mode name fits the round top edge)` | The phone's German for LGS, "UNTERBRECHUNG BEI NIEDRIGEM BZ (LGS)", wrapped with "UNTERBRECHUNG BEI" as first line, which the round top edge cut on both sides at rest. `KusiRoundHeaderText` (kusi file `KusiRoundHeader.kt`) lays the name out where it rests and wraps it narrower or 1 sp smaller until every line is inside the circle, never breaking a word; names that fit keep 16 sp ("CLOSED LOOP") | `KusiRoundHeaderTest` (every German and English mode name inside the circle; fails without the fit; marked lines) |
| same file | `InfoRow` | 1 line: `Row(modifier = Modifier.fillMaxWidth().then(app.aaps.wear.kusi.kusiRoundRowInset()), …) { // KUSI: clipping (rows inside the round screen)` | Same round-edge cut as the wizard card for the label/value rows of Loop Status ("Letzte Abgabe   02:10" at the bottom of the first screen) | `KusiRoundHeaderTest` (marked line), `KusiRoundRowInsetTest` (the modifier) |

New kusi files: `wear/src/main/res/values-de/strings_kusi_stock_de.xml` (German for stock wear strings the port has
none for: wizard confirm "IOB danach", "KH (30 g)", "Zwischensumme", loop status, running mode, notifications; guarded
by `KusiGermanStringsTest`), `wear/src/debug/.../kusi/debug/KusiDebugInjectReceiver.kt` (debug source set only, not in
the release APK). Changed kusi files: `KusiFaceSettings.kt` (amounts in the watch locale, German cancel, round list
padding and dialog title), `kusi_preference_multiline.xml`, `strings_face_bolus.xml`, `kusi/confirm/KusiConfirmUi.kt`
(`kusiPageDotsClearance`), `halo/HaloLayout.kt` + `HaloWatchface.kt` (loop badge at 30 deg, ball rings with a top gap),
`common/FaceState.kt` (`deltaText`: "±0,0" on all three faces), `orbit/OrbitWatchface.kt` (`PAUSE_GAP` 5 -> 9).
After the review: `common/BolusAmountText.kt` (the Halo ball's amount text, keyed on amount and locale; guarded by
`BolusAmountTextTest`), `kusi/KusiRoundRowInset.kt`, `kusi/KusiRoundHeader.kt`; in `strings_kusi_stock_de.xml` the
LGS, DST and last-enact names are now the phone's German word for word ("Unterbrechung bei niedrigem BZ (LGS)", "Loop
wegen Zeitumstellung pausiert", "Letzte Abgabe"; `KusiGermanStringsTest.termsAreThePhonesGerman`).

Language on a pair with AAPS in English and the watch in German: the confirm screens mix languages, by design of the port, not by this track. The phone
writes the curved title, the master's lines and warnings and the error texts in the AAPS app language ("Treatment",
"Bolus: 0.50 U", "Carbs: 30 g", "Bolus constraint applied: …"; here AAPS is set to "en"). The watch writes its
own screens and the kusi confirm sections in the watch language (German). Changing the phone side is an owner
decision (AAPS language setting, or a phone change that writes watch-bound text in the watch's language).
<!-- from track r8-homewidget -->

# KUSI patches: track r8-homewidget (28 Nov, clipping audit of the home widget)

Branch `kusi/4.0.0-r8-homewidget`. No core file is touched: every change is inside `kusi/widgets` (layout XML and
tests). No string, threshold or data source changed; `KusiWidget.kt` untouched. `WidgetLogic.kt`: one display
constant in round 2 (the header width estimate, see below).

| File | Change | Why | Test |
|---|---|---|---|
| `kusi/widgets/src/main/res/layout/kusi_widget_layout.xml` | `bg_status`: `13sp` -> `13dp`, `maxLines` 2 -> 3; `bg_block`: `marginEnd` 6 dp | At font scale 1.3 (and at 360 / 340 dp already at 1.0) the date form "Keine Daten seit 17.11., 15:06" wrapped and "zuletzt 3,4 tief" was not shown; at 360 x 170 the extra line pushed IOB / KH / TDD into the padding. The status line now follows the BG block (dp, sized by the widget). English "...3:06 PM" came within 1.8 dp of "30 d" | `KusiWidgetLayoutTest` audit |
| same | header: profile / target / ISF in a weighted container, profile `layout_weight=1`; basal chip `marginStart` 12 dp; spacer removed | the basal chip ("Getrennt noch 1 h 30") ran past the right edge at 340 dp from 1.15 and at 360 dp in English at 1.3; now the profile name is ellipsized first | same |
| same | bottom row: right group weighted (`0dp`, weight 1, `marginStart` 6 dp, content `layout_gravity=end`); `bolus1`, `bolus2`, `bolus_locked` weighted; pill and lock texts autosized | quick-bolus build only (the real build shows no pills): the second pill was cut at 340 dp and with a long TDD at 1.3; the lock text lost its reason ("gesperrt · keine ...") at 1.15 / 1.3 | same, run with `-Pkusi.widget.quickBolus=true` |
| `kusi/widgets/src/test/.../KusiWidgetLayoutTest.kt`, new `HomeWidgetClipCheck.kt` | audit: 39 states x 7 sizes x de / en / app-en-launcher-de x font scale 1.0 / 1.15 / 1.3 (273 cases per run, 350 with the quick bolus) | the check measures lines, ellipsis, glyph ink against every clipping ancestor and text-to-text / text-to-pill distances; it fails on the old layout of 43536c6b76 (371 findings at de 1.0) | itself (synthetic self-test) |
| `kusi/widgets/build.gradle.kts` | `-Pkusi.widget.renderDir=<dir>` passed to the tests as a system property | PNG per case for looking at them; nothing is written without it | - |

Real build (no quick bolus), before / after pixel compare of 1911 renders: all 39 states at 406 x 207 in de at 1.0,
and every in-range / low / high render at every size, language and scale, are identical. What changed: the stale /
no-data / never renders at 1.15 / 1.3 (status line in dp), the date form on 340 / 360 dp widgets at 1.0, and the
disconnected / paused header at 340 / 360 dp at 1.15 / 1.3 (profile name ellipsized instead of the chip cut).

## Round 2 (28 Nov, after the review): texts that read badly without being cut

The review found renders that passed the clip check but read badly. The check got four rules (two texts on one line
keep two word spaces and at least a " · " of either; a text keeps a word space to a bar / chip / icon beside it; a text
over its own pill keeps 6 dp to the rounded ends; no one-word orphan line), each proven on the round 1 layout first.

| File | Change | Why | Test |
|---|---|---|---|
| `kusi_widget_layout.xml` | `profile` `maxWidth` 110 dp -> 140 dp | a percentage switch ("Generic ABC 80 %", 126 dp at 1.3) lost its "%" at 1.15 and its "80 %" at 1.3, at every width including 406 x 207 | audit, new states `profile-pct`, `profile-pct-full` |
| `WidgetLogic.kt` | `HEADER_PROFILE_MAX_DP` 110 -> 140 | the header width estimate uses the same cap as the layout; display only | `WidgetLogicTest` header guard (unchanged, passes) |
| `kusi_widget_layout.xml` | `bg_status` `breakStrategy="balanced"` | the date form wrapped "No data since 11/17, 3:06" / "PM" ("15:06" alone in German) at 340 / 360 dp | audit (orphan rule) |
| same | TIR labels: `paddingEnd` 4 dp, autosize 11.5 -> 10 sp, `maxLines` 1 | "30 T" / "30 d" came within 2.8 dp of its bar at 1.3; unchanged up to 1.15 | audit (shape gap rule) |
| same | IOB + KH in one 124 dp group; IOB column `wrap_content`, `minWidth` 66 dp, value `marginEnd` 8 dp; KH column weighted | "12,35 U" came within 6 dp of "120 g" at 1.3 (read "U120 g"); TDD and the right group do not move | audit (word gap rule) |
| same | quick bolus: pill texts `paddingHorizontal` 6 dp, autosize min 10 -> 8.5 sp; lock text `paddingStart` 6 dp, min 8.5 -> 8 sp | the amount filled the pill to its rounded ends; "34,2 U gesperrt · Daten alt" read as one phrase at 340 / 360 dp | audit with `-Pkusi.widget.quickBolus=true` |
| `HomeWidgetClipCheck.kt`, `KusiWidgetLayoutTest.kt` | the four rules; `+2,75 U` instead of the unconfigurable `+10,0 U`; by-design profile ellipsis only below 396 dp; second self-test | see above | itself |

Sp widths do not help: since Android 14 sp from 30 up does not grow with the font size (tried, no effect). Real build:
301 cases per run (43 states), 0 findings in all 7 runs; quick bolus 378 per run, 0 findings. At 406 x 207 and 1.0 all
39 old states are pixel-identical to r6 (de and en); at 1.0 and 1.15 the only changed renders at any size are the
re-wrapped "no data since yesterday" states at 340 / 360 dp.

---

<!-- from track calm-home -->

# KUSI patches: track calm-home (steps 1–5: Calm home, Insulin through the stock dialogs, temporary target, hidden controls, accessibility)

Every touch of a core (non-kusi) file in branch `kusi/4.0.0-simple-home`. Calm home, the optional simple start screen,
lives in the new module `:kusi:calmhome` (`kusi/calmhome`, packages `app.aaps.kusi.calmhome*`). Plan and design:
`docs/kusi/calm-home/DESIGN_AND_PLAN.md`. Every core touch is an added line marked `// KUSI: calm home`:
`git diff ff75d65fba -- app settings.gradle` shows additions only, no changed core line.

Display and navigation only. The setting `kusi_calm_home` is **off by default**; off, the overview slot composes the
stock `OverviewScreen` exactly as before. Nothing here changes dosing math, SMB/AutoISF logic, limits, loop inputs or
loop timing, `simple_mode` or any stock setting. Calm home has no action code: every control opens an existing AAPS
screen or dialog through the activity's own `handleNavigationRequest` (stock protection applies), is the stock bolus
Stop, or (step 3) hands a TT preset id to the activity's own `handleQuickLaunchAction`, the stock quick-launch tile
path with its BOLUS protection and its one stock master confirm.

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `settings.gradle` | `include ':kusi:calmhome'` | build include, `// KUSI: calm home` | new module | `:kusi:calmhome:testDebugUnitTest`, `CalmHomeHookTest` |
| `app/build.gradle.kts` | `implementation(project(":kusi:calmhome"))` | one dependency line, `// KUSI: calm home` | puts the module (plugin 255, composables, resources) into the app | `CalmHomeHookTest` (plugin 255 is `CalmHomePlugin` in the real graph) |
| `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` | `overview = { … }` slot of `AppNavGraph` | hook: 8 added lines, all marked (step 3 added `onQuickLaunchActionClick = { action -> handleQuickLaunchAction(action, navController) }`, the same handler the stock `OverviewScreen` call below gets). `app.aaps.kusi.calmhome.host.CalmHomeHook(…) { … }` wraps the **unchanged** stock `OverviewScreen(…)` call, whose arguments are not touched | Calm home is composed *instead of* the stock overview while on, never beside it; Full AAPS shows the stock overview with a "‹ Calm home" pill and Back returns. The hook passes only what the activity already passes to `OverviewScreen` (view models, `pumpCommunicationStatus`, `authorizationfailed`, `_autoShowNotifications`, `finish()`, `handleNavigationRequest`, `handleNotificationAction`, `handleQuickLaunchAction`) | `CalmHomeHookTest` (hook wraps the unchanged call, 8 marked lines, the quick-launch handler inside the hook call), `CalmHomeHostTest` (off → stock only, on → calm only, Full AAPS and back by pill and by Back), compile of `:app` |
| `app/src/test/kotlin/app/aaps/di/metro/ContributedPluginsTest.kt` | `255` in the expected plugin keys | test data | `CalmHomePlugin` registers itself under `@MetroIntKey(255)` (next free number of the fork block after 254, the kusi loop watchdog) | itself |
| `app/src/testFull/resources/prefs-schema.txt` | 8 `kusi_calm_home*` lines | test data | the seven settings (exported; step 2 added `kusi_calm_home_insulin_opens`, "Insulin opens": menu / calculator / insulin dialog) and `kusi_calm_home_last_full` (not exported: which screen this phone showed last) | `PreferenceKeySnapshotTest` |
| `app/src/test/kotlin/app/aaps/kusi/CalmHomeHookTest.kt` | new test file | additive | guards the hook, the wiring and plugin 255 | itself (`:app:testFullDebugUnitTest --tests 'app.aaps.kusi.*'`) |

## Re-hosted while Calm home is shown (design §7)

Calm home replaces the whole stock overview (`MainScreen`), so it hosts what that screen hosts, with the stock
composables and callbacks (`kusi/calmhome/.../host/ReHost.kt`, `CalmHomeHost.kt`): the failed-protection `OkDialog`
(`setShowAuthFailedDialog(false)` + `finish()`), the auto-open of the notification sheet for IMPORTANT / URGENT
(consumed once), the stock `NotificationBottomSheet` (dismiss by handle), `PumpActivityFab` + non-modal
`PumpActivityDialog` (SMB Stop) with the stock 3 s close, the shared `actionConfirmation` (OkCancel / ThreeButton),
`EatReminderBanner` (in the context slot) and `ActiveSceneBanner` (end / expired). The root `BolusProgressOverlay` is
outside the slot and unchanged. The re-hosts are safety-relevant and need the owner's review before step 1 ships.

## Inside the module (no core touch)

- `model/` (pure, unit-tested): `CalmStateMapper` (thresholds only from `WidgetLogic` / `LockWidgetLogic`, in mg/dL),
  `LoopWords` (one word per running mode, a pause is never worded as "insulin stops"), `ContextSlot` (priority
  ladder), `DeviceLife` (pod / sensor time left = life − age), `ForecastRule`, `CurveModel`.
- `host/CalmHomeSource`: one read-only snapshot (last BG, trend, running mode, last loop run, TBR, last bolus, therapy
  events, status-light ages) on the stock 30 s tick and on each new reading, mode or bolus change, the same reads as
  the kusi lock widget. It never invokes the loop, the queue or the pump and writes no setting.
- Sensor "left": `kusi_calm_home_sensor_life_h` (0 = follow `statuslights_sage_critical`) is a display rule of this
  screen only; the AAPS sensor critical age is never written.
- Text in Calm home grows with the phone font size up to 1.3, then stops (the lock widget's cap); the hero is in dp.
  Full AAPS (row 1) shows everything at the full font size. Step 5: one-line texts shrink to fit instead of being cut.
- Step 2, `model/InsulinAvailability`, `nav/CalmActions`, `ui/CalmHome`, `ui/sheets/`: the Insulin button opens only
  `Element(BOLUS_WIZARD)` (Calculator) and `Element(INSULIN)` (Any amount, Record pen dose); "Carbs eaten" opens
  `Element(CARBS)`. Availability is Normal / AAPS dialogs only / Locked with a reason and is never looser than the
  kusi widget's quick-bolus lock (`WidgetLogic.bolusBlock`, property test). In-window sheets below row 1 ignore every
  touch until 400 ms after they settled and show only text where the home buttons are; a 1 s latch opens a screen
  once on a double tap (the bolus Stop is never latched). A control the phone's role does not allow
  (`ElementType.isAvailable`) is not shown. No quick amounts, no delivery code.
- Step 3, `model/TargetModel`, `ui/sheets/TargetSheets`: Target → the owner's presets
  (`StringNonKey.TempTargetPresets`, read only) → `QuickLaunchAction.TempTargetPreset(id)` → the activity's
  `handleQuickLaunchAction` (`guarded(TEMP_TARGET_MANAGEMENT.protection)` → `requestTempTargetPresetConfirmation`, the
  one stock master OkCancel). Custom target… and Change or end → `Element(TEMP_TARGET_MANAGEMENT)`. The running TT
  (`getTemporaryTargetActiveAt`, read only) is shown on the button, in the facts with its source and end, and as a
  purple curve line. Target is locked on a pod fault. **This changes a loop input (the target) through the stock
  path; review the preset ids and the single confirm before it ships.**
- Steps 4 and 5 add **no core touch**: the hook, `settings.gradle`, `app/build.gradle.kts` and `prefs-schema.txt` are
  unchanged (`CalmHomeHookTest` still sees 8 marked lines). New stock reads inside the module:
  - `nav/LoopPump`, `host/CalmHomeHost`: More → Loop and pump uses the activity's own
    `RunningModeManagementViewModel` (`ViewModelProvider(activity)`, the instance `ComposeMainActivity` creates with
    `by viewModels()`): `loadState()` and its `uiState` for the allowed modes and durations, `executeAction(mode,
    action, minutes)` with exactly the stock screen's arguments (Pause 1 h = `SUSPENDED_BY_USER`/`SUSPEND`/60,
    Disconnect = `DISCONNECTED_PUMP`/`DISCONNECT`/n, Resume and Reconnect = `RESUME`), which prepares the stock
    `BatchExecutor` batch and shows the **stock OkCancel**; only its OK commits. Before that, `ProtectionCheck` asks the
    RUNNING_MODE protection (BOLUS), as `ElementNavigator` does for the stock screen. `LoopPumpTest` drives the real
    view model: no commit before OK, nothing on Cancel or denied protection. **This changes the running mode through
    the stock path; review it before it ships.**
  - `host/CalmHomeSource`: `TddCalculator.calculateToday()` (read only, on the IO dispatcher, only while More is open)
    for "insulin so far today"; `pump.reservoirLevel` for the reservoir; `Loop.lastRun` for the Glance sheet
    (`host/GlanceReader`: the run's own RT and the result after the constraints, nothing recomputed).
  - `nav/CalmActions`: new `Element` requests (BG check, Note, Sensor change, Scenes, Profile, Running mode) and
    `PluginPreferences("CalmHomePlugin")` for the gear, all through the activity's `handleNavigationRequest`.
  - Tests: `MoreSheetTest`, `GlanceSheetTest`, `GlanceReaderTest`, `HiddenMapAcceptanceTest` (the 19 rows of design §6
    by taps, at most 2 levels deep), `CalmA11yTest` (TalkBack order and labels, 48 dp targets, no clipped text at font
    scale 2, no endless animation, the curve plot not recomposed on the age tick), renders in
    `docs/kusi/calm-home/renders/step4-5/`.
- Review of steps 1–5 (fix-first, 28 Nov) adds **no core touch** either (`CalmHomeHookTest` unchanged, 8 marked lines).
  All inside `:kusi:calmhome`, display and sheet state only; no dosing, loop, constraint, pump or `simple_mode` code:
  - Fit on the real S24 (edge to edge: 776 dp with gesture bar, 745 dp with three buttons): row 1 and the thumb zone
    are measured first and keep their size; the middle (`ui/CalmLayout.kt`: `CalmMiddle`, `HeroGroup`) gives way in a
    fixed order (curve to a 40 dp strip, then off; the hero number down to half its size; the URGENT banner's AAPS text
    cut with "…" under its full title, a tap opens the notes). `CalmFitTest` checks every screen at 776 and 745 dp,
    font 1,0 / 1,15 / 1,3, English and German (More, notes chip, Full AAPS ≥ 48 dp, Insulin / Target 72 dp).
  - Sheets never stay over a safety state (`model/SheetGuard`, `ui/CalmHome`): a sheet closes on ON_STOP and when a
    LOW / URGENT LOW, old or no glucose, a red or not-running loop, no insulin, a pod fault or a suspended pod, or a
    context row of priority 1–4 starts while it is open; the sheet state is `remember`, never restored. More and
    Glance show the glucose (value, arrow, state word, age) in their header.
  - Pod suspended is not a pod fault (`CalmStateMapper.podFault` = the OMNIPOD_POD_FAULT notification only,
    `podSuspended` = `pump.isSuspended()` or SUSPENDED_BY_PUMP without it): row "Pod suspended · No insulin until
    delivery is resumed" with Open pod, Insulin / Target locked "Suspended". `notDelivering` is unchanged (both stop the
    loop segment red). Display words only.
  - Until the first read returns, `ui/CalmLoading` shows Full AAPS at once and, after 10 s, that AAPS has not answered.
  - Renders: `docs/kusi/calm-home/renders/review-fixes/`.
- Ship round (28 Nov, design §11.5) adds **no core touch**: the hook still has 8 marked lines, `settings.gradle`,
  `app/build.gradle.kts`, `prefs-schema.txt` and `ContributedPluginsTest` are unchanged (`app.aaps.keys.*` green). It
  builds the decision panel's C01–C37 and the iOS Loop display adoptions 1–10 inside `:kusi:calmhome`, display and
  navigation only; no dosing, SMB/AutoISF, limit, loop timing, pump, constraint, `simple_mode` or global setting code:
  - Defaults of Calm home's own settings: its forecast line is **off** (C01), the "In range 24 h" line stays off (C37).
    Calm home keys only; the AAPS prediction itself and every stock preference are untouched.
  - New stock reads (read only, nothing recomputed, nothing written): `BgQualityCheck.stateFlow` (C05, the flag behind
    the stock overview badge), the overview view model's `profileName` / `isProfileModified` (C06), the carbs records
    the screen already reads, for a 15 min trace (Loop adoption 6), the stock pump-activity banner state for "working"
    (Loop adoption 9), and `Loop.lastRun` (already read for Glance) for the Loop status sheet (adoption 2).
  - Navigation (finding a): every route also asks the stock `ElementAvailability` besides `ElementType.isAvailable`, so
    a phone never sees a control the stock UI hides. The gear's `PluginPreferences` key is
    `CalmHomePlugin::class.simpleName` (finding d), the same match the stock `AppNavGraph` uses.
  - Running mode (finding b): while the loop is paused More offers the stock Resume with the pause's end, never a second
    "Pause loop 1 h"; the view-model actions and the stock confirm are unchanged (`LoopPumpTest`).
  - Target (C07): presets that lower the target are locked in a LOW (also a stale one); a tap explains and sends
    nothing. This only narrows the stock path of step 3.
  - `app/src/test/kotlin/app/aaps/kusi/CalmHomeHookTest.kt` (kusi test file, finding e): the plugin is matched by its
    class name and the sources are found from the test class's own location, so it passes alone, in the kusi filter and
    in one fork after `app.aaps.di.*` / `app.aaps.implementations.*`. No harness or upstream test changed.
  - Tests: `:kusi:calmhome:testDebugUnitTest` 339 (new `CurveModelTest`, `PodTimersBolusTest`,
    `CalmStateMapperShipTest`, `CalmShipRulesTest`, `ForecastLineTest`, `CalmShipUiTest`, `CalmShipRenderTest`),
    `:app:testFullDebugUnitTest --tests 'app.aaps.kusi.*'` 36. Renders: `docs/kusi/calm-home/renders/ship/` (268,
    `INDEX.md`).
<!-- from track r9-objectives-badge -->

# KUSI patches: track r9-objectives-badge (28 Nov, no Objectives item in the bottom bar)

Branch `kusi/4.0.0-r9-objectives-badge` (from `integration/kusi-4.0.0-r7` at `2d30cc1ece`). Display only: the objective
counts, `ObjectivesPlugin`, its constraints, the Objectives screen, dosing and the loop are not touched. Owner request
after the r7 switch: the bottom bar of the main screen showed "Objectives 9/10" with a warning badge, although this
build never restricts anything through the Objectives (track objectives-off, `KusiObjectives.restrictionsOff = true`).

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `ui/src/commonMain/.../compose/main/OverviewScreen.kt` | `showObjectivesSetup` | hook: one and-term appended (`&& KusiObjectivesBadge.bottomBarItemAllowed()`, fully qualified, no import), marked `// KUSI: objectives-badge`; the stock line before it only gets a trailing `&&`; logic in the new `ui/.../kusi/KusiObjectivesBadge.kt` | the item, its "9/10" badge and its spoken progress all follow `showObjectivesSetup`, so one term hides all three. The port's own terms stay as they are | `KusiObjectivesBadgeTest` (`:ui:testAndroidHostTest`; its hook case fails without the hook) |

New files (no core touch): `ui/src/commonMain/kotlin/app/aaps/ui/kusi/KusiObjectivesBadge.kt`,
`ui/src/androidHostTest/kotlin/app/aaps/ui/kusi/KusiObjectivesBadgeTest.kt`.

Why a flag in `:ui`: `:ui` must not depend on `:plugins:constraints`, so it cannot read `KusiObjectives.restrictionsOff`.
`KusiObjectivesBadge.OBJECTIVES_NEVER_RESTRICT` mirrors it, and `KusiObjectivesBadgeTest` reads the switch's source
(`../plugins/constraints/.../objectives/kusi/KusiObjectives.kt`) and fails when the two differ. Moving the switch to a
core module both can see would have changed the constraints module; this way it stays as it is.

The Objectives screen stays reachable: Configuration (drawer) > Constraints > Objectives, the search, and the
quick-launch toolbar (which can carry it as a button).

Revert: set `OBJECTIVES_NEVER_RESTRICT` to `false` (stock condition alone decides), or drop the appended term. If the
stock restrictions come back (`restrictionsOff = false`), `KusiObjectivesBadgeTest` asks for the flag to follow.

Port update: if upstream renames `showObjectivesSetup` or moves the bottom-bar objectives logic out of `OverviewScreen`,
`KusiObjectivesBadgeTest` fails with "val showObjectivesSetup not found"; re-apply the term where the item's condition
now is.
<!-- from track r9-wear-capability -->

# KUSI patches: track r9-wear-capability (28 Nov, "phone not connected" on the watch)

Branch `kusi/4.0.0-r9-wear-capability`, from `integration/kusi-4.0.0-r7` (2d30cc1ece). No core file is touched, no
dosing, loop or weardata-contract change: one new resource file and one new test file.

Bug on an r7 phone and watch pair: "add bolus" on the watch said the phone is not connected, the Orbit face showed a
crossed-out phone and a disabled bolus ball, while phone-to-watch data flowed (watch log 10:46:34: `Nodes: ` empty,
`Selected node: null`, `sendMessage: Ignoring message. No node selected.`).

Cause: Wear OS reads the capabilities an app provides from its string-array resource `android_wear_capabilities`,
by name. The watch looks up the phone with `getCapability("androidaps_mobile", FILTER_REACHABLE)`
(`DataLayerListenerServiceWear.PHONE_CAPABILITY`; `PhoneReachability` for the faces and `QuickBolusActivity`).
Upstream 845f6ce844 ("Widget compose with glance") moved `app/src/main/res/values/wear.xml` to `res/xml/wear.xml`,
where it compiles to an XML file resource. `aapt2 dump resources`: the 3.4.2.6 phone APK has
`array/android_wear_capabilities ["androidaps_mobile"]`, the r7 phone APK only `xml/wear`. Upstream `dev`
(08ac1c2337, 25 Nov) still has the file under `res/xml` and the same watch lookup, so upstream has the bug too.
Phone-to-watch kept working: data items reach every node, and the phone finds the watch by `androidaps_wear`, which
the r7 watch APK still declares (`wear/src/main/res/values/wear.xml`).

| File | Change | Why | Test |
|---|---|---|---|
| `app/src/main/res/values/kusi_wear_capabilities.xml` (new) | `string-array android_wear_capabilities` = `androidaps_mobile`, as in 3.4 | the phone provides the capability again; upstream's `res/xml/wear.xml` is left alone (harmless, nothing reads it). If upstream moves it back to `res/values`, the build fails with a duplicate array: delete the kusi file then | `KusiWearCapabilityTest` |
| `app/src/test/kotlin/app/aaps/kusi/KusiWearCapabilityTest.kt` (new) | reads the merged, linked `resources.arsc` of the unit test variant (`test_config.properties` -> `android_resource_apk`, small ResTable reader) and checks the array is exactly the watch's `PHONE_CAPABILITY`, taken from a source scan of `DataLayerListenerServiceWear.kt`; a second test checks `wear/src/main/res/values` declares `DataLayerListenerServiceMobile.WEAR_CAPABILITY` | without the new file it fails ("array/android_wear_capabilities in the merged phone resources ... expected not to be: null") after its parser sanity check passed | itself (`:app:testFullDebugUnitTest --tests 'app.aaps.kusi.KusiWearCapabilityTest'`) |

Checked for the same kind of loss, nothing else found: the only file moved out of a `res/values*` directory since the
3.4.2.6 base (0be79ec709) is this one. Phone manifest wear entries equal 3.4 (`DataLayerListenerServiceMobile` with
`CHANNEL_EVENT`, `DATA_CHANGED`, `CAPABILITY_CHANGED`, `MESSAGE_RECEIVED` on `/rx_bridge` and `/rx_data_bridge`; r7 adds
a `foregroundServiceType`). Watch: capability array, `com.google.android.wearable.standalone=false`, the wearable
library and the two message paths as in 3.4. Watch `xml/tile_configuration_*` are gone on purpose (upstream
5aabe34c1b, the manifest now names `tile_settings_*`); every watch face with a configuration action is handled before
the `getIdentifier` fallback of `ConfigurationActivity`.

Install: the fix is in the phone APK. No watch file and no weardata-contract file changes on this branch; build and
install the pair from the same commit as always.

---

<!-- from track calm-settings-list -->

# KUSI patches: track calm-settings-list (28 Nov, Calm home missing from the Settings list)

Branch `kusi/4.0.0-calm-settings-list` (from `integration/kusi-4.0.0-r10` at `524aae4c08`). Display only: no setting,
default, dosing, SMB/AutoISF, limit or loop timing changes. Plugin state is unchanged on a full (APS) build; on an AAPS
client or pump-control build the loop watchdog is now forced off (see below).

Bug on the phone (r10): Settings (gear) did not list Calm home, so "Show Calm home" was reachable only through the top
search or Configuration. `AllPreferencesScreen` builds its plugin cards by plugin type (safety, BG source, LOOP, APS,
sensitivity, pump, SYNC) plus automation and autotune (by its interface); a GENERAL plugin has no block there. The kusi
plugins with their own screen are both GENERAL and register themselves: `CalmHomePlugin` (`kusi_calm_home_settings`)
and `KusiLoopWatchdogPlugin` (`kusi_loop_watchdog_settings`, "Alarm when the loop is not running"). Both were missing.

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `ui/src/commonMain/.../compose/preferences/AllPreferencesScreen.kt` | `pluginContents` | hook: 2 added lines after the SYNC block (one comment, one `addAll(app.aaps.ui.kusi.KusiSettingsList.extraScreens(activePlugin, this) { getPreferenceContentIfEnabled(it) })`), fully qualified, no import, both marked `// KUSI: settings-list`; no stock line changed | adds the cards of the GENERAL plugins whose screen key starts with `kusi_`, each through the screen's own `getPreferenceContentIfEnabled` (simple mode, enabled state), so they follow the stock rules. Order now: ... SYNC, loop watchdog, Calm home, automation, autotune | `KusiSettingsListTest` (`:ui:testAndroidHostTest`: selection, gate, no duplicates, hook position and markers), `KusiSettingsListGraphTest` (`:app`, real plugins and real search) |

New files (no core touch): `ui/src/commonMain/kotlin/app/aaps/ui/kusi/KusiSettingsList.kt` (the rule),
`ui/src/androidHostTest/kotlin/app/aaps/ui/kusi/KusiSettingsListTest.kt`,
`app/src/test/kotlin/app/aaps/kusi/KusiSettingsListGraphTest.kt`.

Nothing is listed twice:
- Screen keys starting with `kusi_` in the code base: `kusi_calm_home_settings` and `kusi_loop_watchdog_settings`, both
  GENERAL. No stock plugin screen and no built-in screen (`BuiltInSearchables`) has one.
- GENERAL plugins with a screen: autotune (`autotune_settings`, already listed by its interface; no `kusi_` key, so not
  picked), Calm home, loop watchdog. The other GENERAL plugins (persistent notification, automation state, DST helper,
  IOB/COB calculator) have no screen.
- A plugin has one type, so a kusi plugin of another type (none today) would be listed by its type block, not here.
- As a guard, a screen whose key is already in the list is not added again: the list's `LazyColumn` keys each card by
  screen key, and a second card with the same key would crash the screen.
- Search is unchanged: `SearchIndexBuilder` reads every plugin's screen itself, not this list. "Show Calm home" is found
  once (`KusiSettingsListGraphTest`).
- The loop watchdog's two settings (`enable_loop_not_running_alert`, `loop_not_running_threshold`) are on no other screen
  (the stock Alerts card has none of them), so no setting is shown twice.

Calm home's own More sheet gear (`PluginPreferences`) and Configuration's plugin gear are unchanged.

New on the phone besides Calm home: a second card, "Alarm when the loop is not running" (loop watchdog), between the
SYNC cards and Automation. Same bug, fixed on purpose.

Gate checks: `KusiSettingsListGraphTest` asserts that in the full APS graph both kusi plugins are forced on
(`enforcedState() == Enabled`, `isEnabled()`) and visible in simple mode (`preferencesVisibleInSimpleMode`), the facts
`getPreferenceContentIfEnabled` reads, and that its conditions in simple mode still pick both cards. The gate itself is a
local function of the composable, so the hook stays checked as source (`KusiSettingsListTest`).

Loop watchdog on other builds (kusi module only, no core touch): `KusiLoopWatchdogPlugin` declared
`.enforce(EnforcedState.Enabled) { config.APS }`, so on an AAPS client or pump-control build the user, or an imported
APS settings file (`ConfigBuilder_GENERAL_KusiLoopWatchdogPlugin_Enabled`), could turn it on. Its two settings are hidden
there (`showInNsClientMode` / `showInPumpControlMode` false), so the new block would show an empty card. It now declares
`.enforceEnabledOnlyWhen { config.APS }` (as `LoopPlugin`): forced on in a full build, as before; forced off and not
listed elsewhere, where `onStart` already did nothing. `config.APS` is the build flavour (`full`), so the owner's build
behaves exactly as before. Test: `KusiLoopWatchdogPluginTest` (`:kusi:safety`), `PluginEnforcementTest` unchanged.

Revert: drop the two marked lines. Port update: if upstream reorders `pluginContents` or renames
`getPreferenceContentIfEnabled`, `KusiSettingsListTest` fails on the hook position; re-add the line after the block
that lists the SYNC plugins. If upstream adds a GENERAL block of its own, check it does not list these plugins too.
