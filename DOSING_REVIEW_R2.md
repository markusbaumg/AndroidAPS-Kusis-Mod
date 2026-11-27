# Dosing review, round 2: track phone-battery (kusi on AAPS 4.0.0 + AutoISF 3.2.1)

Branch `kusi/4.0.0-r2-phone-battery`, based on `integration/kusi-4.0.0-r1`. Every section below belongs to one
commit whose subject starts with `DOSING:`. The commits do not depend on each other: each one can be merged or
left out alone. Nothing here was run on the phone; every "measured" number below is from the kusi 3.4.2.6 build
or from a unit test, and says so.

Each section says: what, why, effect on dose and timing, how to revert, and the test.


## (1) NSClient wake lock only around socket work

Commit subject: `DOSING: hold the NSClient wake lock only around socket work`

**What.** `NSClientV3Service` took its partial wake lock in `onCreate` without a timeout and held it for the life
of the service. On an APS build with Nightscout websockets on, that is all the time: the CPU never suspends. Now
(`plugins/sync/.../kusi/NsSocketWakeLock.kt`, three hook lines in the service) the lock is not reference counted
and is taken with a timeout:

| socket work | hold |
|---|---|
| connect (before `connect()`), the `connect` and `disconnect` events, the answer to `subscribe` | 30 s |
| a `create` / `update` frame of the collection `settings` (client control) | 30 s |
| every other `create` / `update` / `delete` frame, `announcement`, `alarm`, `urgent_alarm`, `clear_alarm` | 5 s |

The lock is taken before the listener runs. A hold is never shortened: an acquire that would end before the
running hold is skipped (3.4 did not have this; there a document right after a connect cut the 30 s to 5 s).
AAPSClient builds keep the permanent lock, as before. `onDestroy` releases as before.

Port of the kusi 3.4.2.6 commits 560442df0f and fc16c6e37c. Round 1 had it as b50aff8de2 and reverted it
(959f0396af) for two reasons; both are handled here:
- client control: a paired AAPSClient sends its commands to the master as `settings` documents, which the
  master handles on the app scope after the frame (`NSClientV3Plugin.handleClientControlSettingsEvent`:
  signature check, the command, a REST answer). The round 1 note proposed adding `"settings"` to the event
  switch; that does not work, because `settings` is not an event but the `colName` of a `create`/`update`
  frame. The payload is checked instead (`"colName":"settings"`, blanks allowed; a nested match only gives a
  longer hold).
- loop timing: see "Delayed work" below. The owner accepts it (task of 27 Nov), as on the installed 3.4 build.

**Why.** Battery. Measured on the kusi 3.4.2.6 phone (not on 4.x): the permanent lock was hours of kernel
suspend blocker; with a 30 s hold per document the lock was held 63-73 % of the screen-off time (the largest
partial wake lock on the phone, Nightscout echoes every upload, 78-195 documents an hour); with 5 s it was
projected from the log timestamps at 10-24 %. 4.x has the same permanent lock as stock 3.4 (verified:
`wakeLock?.acquire()` in `onCreate`).

**Mechanism of the saving.** The CPU can suspend between socket events. A packet arriving on an open socket
wakes the device; the listener then takes the lock before it handles the frame.

### Delayed work (what the permanent lock kept on time)

A coroutine `delay`, a flow `debounce`, a `Handler.postDelayed` and a `ScheduledExecutor` all count time the CPU
is awake only (Android's monotonic clock stops in suspend). With the permanent lock the CPU never slept, so every
such wait in the whole app was on time. Now a wait that is not inside some wake lock runs on only while the
device is awake for another reason: the next BG (Juggluco wakes the phone for every Libre 3 reading, once a
minute), a Nightscout frame (5 s), a pump command (the command queue holds its own lock during the command and
for `waitForDisconnectionInSeconds()` after the last one: 5 s for Omnipod Dash), WorkManager jobs, alarms.

Not affected (own wake lock, or wall-clock scheduling): BG intake and the calculation chain
(`CalculationWakeLock`, also over the wait between a BG and its run), pump commands (`CommandExecutor`, up to
10 min), the Nightscout REST load and upload rounds (WorkManager), KeepAlive (WorkManager, every 5 min), the
running-mode expiry (WorkManager), and the store of an incoming Nightscout document: the treatments store waits
300 ms per non-empty record type plus 300 ms once, so about 0.6-0.9 s for one document, inside its 5 s hold.

Dosing-relevant waits that can now run late. "Next wake" is at the latest the next CGM reading: about 1 min on
the owner's Libre 3, 5 min on a 5-minute CGM.

| wait | where | when it is exposed | bound |
|---|---|---|---|
| temp basal fallback after an SMB that was not enacted: `delay(1 s)`, then `invoke("tempBasalFallback")` | `LoopPlugin.scheduleSmbFallback` | only when neither the TBR step nor the SMB attempt sent a pump command in the 5 s before (TBR unchanged, and the SMB refused before the queue: SMB interval not over, pump suspended or not initialized, SMB paused for a bolus). Otherwise the command queue's 5 s linger covers the 1 s | at most 1 s after the next wake, so up to about 61 s late at 1-minute BG. The BG of that wake runs its own loop; the two runs are serialized by `invokeMutex`. Insulin: the fallback temp basal starts at most about 1 min later, i.e. at most (fallback rate - running rate) x 1/60 h; for example 2 U/h above the running rate gives at most 0.034 U, shifted by up to 61 s |
| loop run after a temp target change: `debounce(10 s)`, then `invoke("TempTargetChange")` | `LoopPlugin.onStart` | a temp target written with the screen off (automation rule, or a client command) | the run needs 10 s of awake time after the last TT write. The next BG's regular run uses the new target anyway, so the loop acts on it at most one BG interval after it was written (about 50 s later than the stock 10 s at 1-minute BG) |
| automation run after a calculation: `EventAutosensCalculationFinished` is sent after `delay(1000)` | `PrepareGraphDataRunner.publishAds` | when the loop phase of that calculation ends within 1 s (no pump command); otherwise the calculation lock is still held | at most 1 s after the next wake: the rules of one BG are checked at the next BG at the latest (1 min). The 150 s automation timer stretches the same way; the 4.x code says so itself (`AutomationRuntime`, comment citing issue #5137: the new-BG trigger is what keeps rules checked at CGM pace). The 3.4 kusi logs showed 174-191 s instead of 150 s in one screen-off window (commit fc16c6e37c) |
| end of a temporary profile switch, start of a future one: `delay(until then)` | `ProfileSwitchScheduler.reschedule` | always while the phone sleeps (the delay counts awake time only, so a 60 min switch can end hours late by this timer) | the KeepAlive worker (WorkManager, every 5 min) sends the same profile change request when the running switch has ended (`KeepAliveWorker.checkPump`). So at most about 5 min late, plus WorkManager deferral. The 3.4 build had no scheduler: KeepAlive was the only trigger there, so this is the installed behaviour |
| Omnipod Dash status checker: `postDelayed(60 s)`: resolves unacknowledged commands, pod warnings, the zero temp record without a pod | `OmnipodDashPumpPlugin.statusChecker` | always while the phone sleeps | 60 s of awake time; the 3.4 kusi logs showed 66-88 s in one screen-off window (commit fc16c6e37c). A command that needs an answer goes through the queue, which has its own lock |

Not dosing, also later now: the device status (`scheduleBuildAndStoreDeviceStatus`, 5 s debounce), the nsId
update after an upload (`StoreDataForDbImpl`, 10 s), the Nightscout tick loop (`NSClientV3Plugin`, `delay` of
5 min or 1 min; the 3.4 logs showed 369 s instead of 300 s), the master's settings documents for clients
(`RunningConfigurationPublisher`, debounced), the xDrip status line (2 s debounce). This list is what was read
for this review, not a proof that no other `delay` in the app matters. Where 3.4 has the same wait (the SMB
fallback is `handler?.postDelayed(..., 1000)` there, the device status 5 s), it ran the same way on the installed
3.4 build, which has had no permanent NSClient lock since 560442df0f.

Precondition, as on 3.4: AAPS on the battery-optimisation whitelist. In Doze a non-whitelisted app's wake locks
are ignored and the socket can be cut between maintenance windows.

**Client control, master side.** A command in a `settings` frame now keeps the CPU awake 30 s. If the master's
handling (signature check, command, REST answer) takes longer than 30 s and nothing else holds a lock (a bolus
does: the queue), its rest runs at the next wake and the client may time out. Only after a client is paired; the
list of authorized clients is empty by default. Not tested on a device.

**How to revert.** `git revert` this commit. The service is then stock again (permanent lock); the kusi class
and its tests go with it.

**Tests.** `plugins/sync/src/androidHostTest/.../kusi/NsWakeLockHookTest.kt` fails on the stock service (it
finds `wakeLock?.acquire()` and no wrapped sockets). `NsSocketWakeLockTest`: 30 s for connection work, 5 s for
documents and alarms, 30 s for `settings` frames on `create` and `update` (5 s on `delete`), a device status echo
1 s after a command does not cut the 30 s, a hold that ended is taken again, AAPSClient keeps the permanent lock,
the lock is taken before the listener runs.

**Needs the phone.** Battery statistics (partial wake lock `AndroidAPS:NSClientService` releasing about 5 s
after each echo), loop runs and SMBs with the screen off as before, and, with a paired client, a command from
the client with the master's screen off.
