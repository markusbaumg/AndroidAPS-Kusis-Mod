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
