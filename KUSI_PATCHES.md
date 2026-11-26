# KUSI_PATCHES: core files of the port touched by track `upstream-fixes`

This track adds **no kusi hook and no kusi code**. Every core touch below is an upstream fix from
nightscout/AndroidAPS `dev`, ported one commit per fix (decisions, upstream hashes and our commits:
`KUSI_BACKPORTS.md`). They are not additive by nature: they edit core files the way upstream does, so they
disappear, without a merge, when the port is rebased onto an official 4.0.1 tag. No `// KUSI:` markers were added,
because the code is upstream's and must stay equal to it; the `(cherry picked from commit ...)` line of each commit
is the marker.

Where our tree differs from upstream for a ported commit, the row says so in "kind".

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `implementation/src/commonMain/kotlin/app/aaps/implementation/queue/CommandExecutor.kt` | `drainOnce`, `maxConnectionSeconds` | upstream backport, file equal to dev (fafd426a62, e8076e8360, 712b8fa4b3, 9221bf3385) | Queue waits for the app start; empty queue with no link ends the drain; connection limit counts from the last command | `CommandQueueImplementationTest` (88 tests) |
| `implementation/src/commonMain/kotlin/app/aaps/implementation/pump/PumpSyncImplementation.kt` | `profileForRecord`, constructor (`config: Config`), `PUMP_CLOCK_BEHIND` | upstream backport (fafd426a62, 79fa9f69f5) | A pump record is not dropped before the app start or just before the first profile | `PumpSyncConcentrationTest`, `PumpSyncNewPumpTest` |
| `shared/tests/src/androidMain/kotlin/app/aaps/shared/tests/TestPumpPlugin.kt` | `connectCalls`, `lingerSeconds`, `duringBolus` | upstream backport, test helper (e8076e8360, 9221bf3385) | Needed by the upstream queue tests | used by `CommandQueueImplementationTest` |
| `implementation/src/androidHostTest/.../queue/CommandQueueImplementationTest.kt` | three new tests | upstream backport, **adapted**: the constructor call has no `{ uiInteraction }` argument (added upstream by 159c1ce576, not ported) | Tests of the queue fixes | itself |
| `pump/omnipod/common/src/main/kotlin/app/aaps/pump/omnipod/common/bledriver/pod/command/ProgramBolusCommand.kt` | `Builder.setNumberOfUnits` | upstream backport (dec98d6397), **bolus command of the Dash driver**, our commit is prefixed `DOSING:` | 16.15 U was refused; no accepted amount changes (see `KUSI_BACKPORTS.md`) | `ProgramBolusCommandTest` (all 600 steps to 30 U, off-step still refused) |
| `shared/impl/src/androidMain/kotlin/app/aaps/shared/impl/sharedPreferences/SPImpl.kt` | getters, `storedValue`, `doubleOf`, `intOf`, `longOf` | upstream backport (265d6ef6b7, 526bea14cc) | A setting stored as another type is read, a decimal is rounded | `SPImplTest` |
| `shared/impl/src/commonMain/kotlin/app/aaps/shared/impl/sharedPreferences/EncryptedKeyValueStore.kt` | `getDouble`, `getInt`, `getLong` | upstream backport (526bea14cc) | Same, for the phone's encrypted store | `EncryptedKeyValueStoreTest` |
| `shared/impl/src/commonMain/kotlin/app/aaps/shared/impl/sharedPreferences/EncryptedStoreFile.kt` | `StoreFileSerializer.writeTo` | upstream backport (75098c6fa7) | Flush before DataStore syncs the file | `StoreFileSerializerTest` |
| `shared/impl/src/commonMain/kotlin/app/aaps/shared/impl/sharedPreferences/StoreCodec.kt` | `decode`, `fileFacts` | upstream backport (75098c6fa7) | Log size and trailing zeros of a store that does not open | `StoreCodecTest` |
| `app/src/main/kotlin/app/aaps/settingsstore/KeystoreStoreCipher.kt` | `AndroidKeystoreKeys.load`, `delete`, `isKeystoreFailure` | upstream backport (75098c6fa7) | A Keystore failure is not taken for a missing key | `KeystoreStoreCipherTest` (existing, passes; upstream added no test for the Keystore path, which needs a real Android Keystore) |
| `app/src/main/kotlin/app/aaps/settingsstore/SettingsUnreadableActivity.kt`, `AndroidStorage.kt`, `SettingsUnreadableNotification.kt`, `app/src/main/kotlin/app/aaps/MainApp.kt` (comment only), `app/src/main/res/values/strings.xml` (`settings_unreadable_keystore_what_to_do`) | "Start fresh" only for a store that does not open with the key | upstream backport (75098c6fa7) | Starting fresh after a Keystore failure would delete the only key | `AndroidStorageTest` (existing, passes); the activity has no test |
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
| `plugins/constraints/src/androidMain/kotlin/app/aaps/plugins/constraints/signatureVerifier/SignatureVerifierPlugin.kt` | `onStart`, `loadLocalRevokedCerts`, `downloadAndSaveRevokedCerts`, `saveRevokedCerts`, `parseRevokedCertsFile` | upstream backport (0782bf4d0e) | A damaged revoked certs file put the app into a restart loop | **none** (upstream has none); module tests still pass |

## Overlap with other kusi 4.x tracks (seen in their worktrees on 26 Nov, uncommitted there)

- `PreferenceMigrations.migrate`: track `dosing-guards` appends a `// KUSI:` call
  (`KusiHalfBasalTargetMigration.migrate`) at the same place where a7e3143204 appends `smsCommunicatorType(sp)`.
  Textual conflict on merge; keep both lines. Order does not matter, they touch different keys.
- `NotificationId`: track `phone-safety` appends `LOOP_NOT_RUNNING` at the end of the enum; this track inserts
  `IMPORTED_INSULIN_ADDED` in the middle, as upstream does. No textual conflict expected, but every ordinal after the
  insertion moves by one, also `LOOP_NOT_RUNNING`'s; the ids are derived from ordinals (`fromOrdinal`). Harmless on a
  first 4.x install (no 4.x notification ids exist yet on the phone), but merge both before the first install.
