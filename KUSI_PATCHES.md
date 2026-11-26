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
