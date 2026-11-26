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
