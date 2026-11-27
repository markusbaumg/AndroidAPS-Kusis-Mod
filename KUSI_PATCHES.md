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
- `EventData.Status` (phone-watch contract): no `lastLoopRunAt`. The faces use the stock `openApsStatus` fallback, see
  below.

Data contract fallbacks of the kusi faces (no core touch, but behaviour an AAPS update can change):
- Loop age: the stock 4.x phone sends `Status.openApsStatus` = `loop.lastRun.lastTBREnact`, and -1 when it is 0.
  `LoopPlugin` resets it to 0 at the start of every loop run and sets it only when the run asks for a temp basal or
  SMB (the temp basal step succeeding), so -1 follows every run that changes nothing, every open-loop run, and a phone
  app start until the first such change. The three faces keep the last valid time in
  `watchfaces/common/LoopTimeMemory.kt` (persisted, key `halo_last_loop_enact`, shared) and age it with the wider
  legacy limits (WARN 13′, BAD 20′; the 3.4 kusi `lastLoopRunAt` allowed 6′ / 15′). Consequences: a stalled loop turns
  red 20′ after the last enact; a long run of loop runs that change nothing can show amber from 13′ while the loop
  runs; open loop shows "Offen" (no age alarm); a watch that never received a valid time shows grey "--" until the
  first enact. Guarded by `LoopTimeMemoryTest` and `KusiLoopAgeFaceTest` (real faces, -1 statuses after an enact,
  loop stop, recreation, open loop). If the contract gets `lastLoopRunAt` (at the END of `Status`), the
  member takes over from the `Contract4x.kt` extension of that name by itself (a member shadows an extension; then
  delete the shadowed extension), and the faces switch to the real run time and the 6′ / 15′ limits.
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

Supersedes, for this branch, two statements of the round-1 section "core touches of the kusi 4.x line" above (not
rewritten there): `EventData.Status` now HAS `lastLoopRunAt`, and the faces age the loop with it (6′ / 15′); the
`openApsStatus` / `LoopTimeMemory` fallback with 13′ / 20′ applies only to a status from a phone without the field
(value 0).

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
  stock face (kept for the "now" label). The owner's Halo, Glass and Orbit faces do not extend BaseWatchFace and are
  not affected; this is battery for the stock Digital and Custom faces only.

Review fixes (round 2 review, 27 Nov): non-finite confirm values (`c6aab71a61`), `setColorDark` chart gate with the
minute rule instead of the 5-min bound (`fc5968da8e`), debounce counts only sendable requests (`dc68897bbb`), tile
Insulin + 2 as 3.4 (`b3b5c3984b`), no kusi IOB row on the wizard page (`523538c7cf`), smoke tests read the composed
texts (`c49e89d088`), unused `kusi_confirm_kind_*` strings removed (`416ed722b2`).
