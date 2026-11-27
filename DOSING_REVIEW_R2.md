# Dosing review, round 2: track phone-battery (kusi on AAPS 4.0.0 + AutoISF 3.2.1)

Branch `kusi/4.0.0-r2-phone-battery`, cut from `integration/kusi-4.0.0-r1` at b682499adf and merged with its tip
30e3c61bd2 (which includes the dosing-guards track) in 39b08c502b. Every section below belongs to one commit whose
subject starts with `DOSING:` (section 3 also has a follow-up commit that only reshapes its core hooks). The
sections do not depend on each other: each one can be merged or left out alone. Nothing here was run on the phone; every "measured" number below is from the kusi 3.4.2.6 build
or from a unit test, and says so.

Each section says: what, why, effect on dose and timing, how to revert, and the test.


## (1) NSClient wake lock only around socket work

Commit subject: `DOSING: hold the NSClient wake lock only around socket work`

**What.** `NSClientV3Service` took its partial wake lock in `onCreate` without a timeout and held it for the life
of the service. On an APS build with Nightscout websockets on, that is all the time: the CPU never suspends. Now
(`plugins/sync/.../kusi/NsSocketWakeLock.kt`; in the service a field, the `onCreate` line and the two socket wraps) the lock is not reference counted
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
  That acceptance was given for the case with CGM readings flowing; the CGM-gap case below has larger bounds
  and needs the owner's explicit confirmation as well.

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

Dosing-relevant waits that can now run late. Each one needs its time (1 s, 10 s, ...) in awake time, summed
over the wakes after it started. The phone is awake for:
- a CGM reading: Juggluco wakes the phone for every Libre 3 reading, and the calculation lock keeps it awake
  through the calculation (seconds), so a 1 s wait ends with the next reading at the latest;
- a Nightscout frame: 5 s (30 s for connection work and `settings` frames);
- a pump command: the command queue's lock during the command and 5 s after it (Omnipod Dash);
- a WorkManager job (KeepAlive, the NS REST rounds) while it runs. How long one KeepAlive run keeps the CPU
  awake is not measured.

**While CGM readings arrive**, the next wake is at the latest the next reading: about 1 min on the owner's
Libre 3, 5 min on a 5-minute CGM. The bounds in the table below are for this case.

**During a CGM gap** (sensor or Juggluco dropout, Bluetooth, warm-up) no reading wakes the phone; see "CGM gap"
after the table. The bounds there are larger.

| wait | where | when it is exposed | bound (CGM readings arriving) |
|---|---|---|---|
| temp basal fallback after an SMB that was not enacted: `delay(1 s)`, then `invoke("tempBasalFallback")` | `LoopPlugin.scheduleSmbFallback` | only when neither the TBR step nor the SMB attempt sent a pump command in the 5 s before (TBR unchanged, and the SMB refused before the queue: SMB interval not over, pump suspended or not initialized, SMB paused for a bolus). Otherwise the command queue's 5 s linger covers the 1 s | at the latest 1 s into the next reading's wake (its calculation keeps the phone awake longer than that), so up to about 61 s late at 1-minute BG. The BG of that wake runs its own loop; the two runs are serialized by `invokeMutex`. Insulin: the fallback temp basal starts at most about 1 min later, i.e. at most (fallback rate - running rate) x 1/60 h; for example 2 U/h above the running rate gives at most 0.034 U, shifted by up to 61 s |
| loop run after a temp target change: `debounce(10 s)`, then `invoke("TempTargetChange")` | `LoopPlugin.onStart` | a temp target written with the screen off (automation rule, or a client command) | the run needs 10 s of awake time after the last TT write. The next BG's regular run uses the new target anyway, so the loop acts on it at most one BG interval after it was written (about 50 s later than the stock 10 s at 1-minute BG) |
| automation run after a calculation: `EventAutosensCalculationFinished` is sent after `delay(1000)` | `PrepareGraphDataRunner.publishAds` | when the loop phase of that calculation ends within 1 s (no pump command); otherwise the calculation lock is still held | at most 1 s after the next wake: the rules of one BG are checked at the next BG at the latest (1 min). The 150 s automation timer stretches the same way; the 4.x code says so itself (`AutomationRuntime`, comment citing issue #5137: the new-BG trigger is what keeps rules checked at CGM pace). The 3.4 kusi logs showed 174-191 s instead of 150 s in one screen-off window (commit fc16c6e37c) |
| end of a temporary profile switch, start of a future one: `delay(until then)` | `ProfileSwitchScheduler.reschedule` | always while the phone sleeps (the delay counts awake time only, so a 60 min switch can end hours late by this timer) | the KeepAlive worker (WorkManager, every 5 min) sends the same profile change request when the running switch has ended (`KeepAliveWorker.checkPump`). So at most about 5 min late, plus WorkManager deferral. The 3.4 build had no scheduler: KeepAlive was the only trigger there, so this is the installed behaviour |
| Omnipod Dash status checker: `postDelayed(60 s)`: resolves unacknowledged commands, pod warnings, the zero temp record without a pod | `OmnipodDashPumpPlugin.statusChecker` | always while the phone sleeps | 60 s of awake time; the 3.4 kusi logs showed 66-88 s in one screen-off window (commit fc16c6e37c). A command that needs an answer goes through the queue, which has its own lock |

### CGM gap: the same waits without readings

Without readings the phone wakes for Nightscout frames (Nightscout echoes what the phone uploads), pump
commands, and KeepAlive. KeepAlive is WorkManager work: a 15-minute periodic job that also enqueues one-time runs
after 5 and 10 min (`KeepAliveWorker`, `KA_5` / `KA_10`), so nominally every 5 min; WorkManager or Doze can defer
it (not measured on the S24; AAPS must be on the battery-optimisation whitelist). When the last pump data is
older than 15 min, KeepAlive reads the pump status (`KeepAliveWorker.checkPump`), and that pump command holds the
queue's lock for the command and 5 s after it. So any of these waits that needs at most about 5 s of awake time
ends at the latest at the KeepAlive run about 15-20 min after the last pump contact, plus WorkManager deferral;
earlier if a KeepAlive run, a frame or another pump command gives it the awake time it lacks (likely the first
KeepAlive run after about 5 min, but how long a run keeps the CPU awake is not measured). This is not a bound
the code guarantees.

When a delayed loop run comes, it works on the newest BG, which is as old as the gap. With BG older than
12 min, `DetermineBasalAutoISF` sets no high temp ("BG data is too old": it replaces a running high temp by a
neutral one and shortens a long zero temp to 30 min, otherwise it does nothing). Stock 4.x with the permanent
lock ran these waits on time, so on fresher BG.

`maxSafeBasal` below is the APS cap `min(max_basal, 3 x max daily basal, 4 x current basal)`.

| wait | bound in a CGM gap | effect on insulin |
|---|---|---|
| SMB temp basal fallback (1 s) | 1 s of awake time: as above, at the latest about 15-20 min after the last pump contact, plus deferral | On the same data the fallback rate F is at least the running rate R: the SMB run either sets the same high temp as the fallback (`basal + 2 x insulinReq`, capped) or a low "SMB temp" (zero, or below basal) that the SMB was meant to make up for. So the delay holds insulin back and never adds any in total. (a) It runs d min late on BG not older than 12 min: the 30-min fallback temp starts d min later, so (F - R) x d/60 h less in those d min; it also ends d min later, which gives most of it back (net (basal - R) x d/60 h less). Example: F - R = 2 U/h: 0.17 U less in the first 5 min at d = 5, 0.33 U at d = 10. (b) The BG is older than 12 min when it runs: no high temp at all, R goes on, where stock set F for 30 min at once. Withheld (F - R) x 0.5 h, and when R is a 60-min SMB zero temp also the basal of its second half (stock was back on basal then): at most (maxSafeBasal + basal) x 0.5 h. Examples: F - R = 2 U/h with a 30-min SMB temp: 1.0 U; basal 0.8 U/h, F = 4 x 0.8 = 3.2 U/h, R = 0 for 60 min: 2.0 U. Only while the gap lasts: the first reading after it runs the loop in both builds |
| loop run after a temp target change (10 s debounce) | 10 s of awake time after the last TT write: as above, at the latest about 15-20 min after the last pump contact, plus deferral. A TT that a paired client sends in a `settings` frame is normally covered by that frame's 30 s hold (when the command is handled within 20 s) | Stock ran it 10 s after the write; the delayed run uses the same or older BG, and with BG older than 12 min neither build sets a high temp. The two temps differ by at most maxSafeBasal, for the time of the delay. Either direction: a higher TT (activity) that stock answered with a lower temp gives more insulin than stock until the run, e.g. a 1 U/h temp kept 15 min instead of a zero temp: 0.25 U; a lower TT gives less |
| automation: `EventAutosensCalculationFinished` after 1 s, and the 150 s timer | The 1 s: only for the last calculation before the gap, bounded as the SMB fallback. The timer needs 150 s of awake time; the 4.x code says itself that in deep sleep this "can take ten minutes and more" (`AutomationRuntime`, issue #5137). Charging, network, Bluetooth and location events still start a run at once. Otherwise at the latest the first reading after the gap. No bound from this code | Rules are checked late: a fixed-time rule's 5-minute window can close unchecked, a rule that sets a TT or switches a profile acts late (and its TT then waits for the row above). Not quantifiable in insulin without the owner's rules |
| end of a temporary profile switch | unchanged: KeepAlive, about 5 min plus deferral, as with readings | as above |
| Omnipod Dash status checker (60 s) | 60 s of awake time; no bound from this code | not a dose by itself; see the table above |

The installed 3.4 build has the same CGM-gap exposure: its fallback is `Handler.postDelayed(1000)` and its TT
debounce an RxJava `debounce(10 s)` (both on a clock that stops in suspend: uptime, and `System.nanoTime` of the
RxJava scheduler), it has no permanent NSClient lock since 560442df0f, and its KeepAlive has the same 5 / 10 /
15 min schedule.

Option, not done in this track: keep the CPU awake over the 1 s fallback wait (`CalculationWorkflow.keepAwake`
around the `delay` in `LoopPlugin.scheduleSmbFallback`, as the phone-safety note proposes). That removes the
SMB-fallback rows of both tables for about 1 s of wake lock per refused SMB. It is a core hook in LoopPlugin and
would be its own `DOSING:` commit.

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
the client with the master's screen off. For the CGM-gap bounds: the log of a real or provoked dropout with the
screen off (`KeepAlive received from` lines: how regular KeepAlive is and how far WorkManager defers it; the
`invoke from tempBasalFallback` and `invoke from TempTargetChange` lines against the SMB and TT times).


## (2) UKF smoother: write the learned state every 50 readings

Commit subject: `DOSING: write the UKF learned state every 50 readings instead of every pass`

**What.** `UnscentedKalmanFilterPlugin` wrote its five state keys (learned R, last processed reading, sensor
change time, session id, save time) to the preference store after every smoothing pass that had a new reading.
Now (`plugins/smoothing/.../kusi/UkfSaveThrottle.kt`, five hook lines in the plugin) it writes them:
- every 50 new readings;
- on every pass while the sensor session has at most 5 readings (so the state right after a first start or a
  sensor-change reset is written at once; this also holds for the first passes after every process start,
  because the session count is not stored);
- after a learning reset (unchanged, `resetLearning` writes);
- in `onStop`, when something is unsaved (the plugin is switched off or replaced).

Port of the kusi 3.4.2.6 commit 9426dc3c1e (same constants, same rule). Its save on the app exit (629a1a2d40)
is not ported: 4.x `ConfigBuilderImpl.exitApp` sends `EventAppExit` and calls `exitProcess` right after it; the
4.x bus delivers events asynchronously and the encrypted store writes in the background, so a save there would
usually not reach the disk. The app's own Exit therefore counts as an unplanned end below.

Only active when the UKF is the selected smoothing.

**Why (mechanism of the saving).** Every `preferences.put` changes the store in memory and asks its background
saver for a save of the whole store: all keys serialised and encrypted (AES-GCM), written to a `.tmp` file,
synced, moved over the old file (`EncryptedKeyValueStore`, `EncryptedStoreFile`). The five puts of one pass
come within microseconds, so they give one or two such saves per pass, about one per minute on the owner's
1-minute CGM. After this commit: one or two per 50 passes. If other keys are written at the same moment, they
share a save, and the saving is smaller. Not measured on a device; no battery number is claimed.

**Effect while the process runs: none.** The plugin reads the stored keys only when it is created
(`loadPersistedParameters` in `init`). The filter state in memory, the smoothed values and everything the loop
gets from them are unchanged. Test: `while the process runs the smoothed values do not depend on the writes`
(the same 61 passes with a plugin that writes after every pass give identical values).

**Effect after an unplanned end of the process (the worst case).** A crash, Android ending the process, a
reboot, the app's own Exit, and installing an update all end the process without `onStop`. The next process
then starts from a state up to 49 passes-with-new-data older than stock 4.x would have. Libre 3 (through
Juggluco) is in `RAW_OBSERVATION_SOURCES`, so on the owner's phone the smoother gets the 1-minute readings
themselves and one new reading per pass: at most 49 minutes of learning. Sources that are smoothed on the
5-minute grid: 49 grid points, about 4 hours. What is older:
- **learned R** (the measurement noise the filter starts each pass from). Measured with a synthetic day of BG in
  `UkfSaveThrottleTest` (24 h window, both as 1-minute readings and as the 5-minute grid; noise sd 8 mg/dL on
  every reading, three meals, a spike every 485 min; the calculation hands the smoother 34 h, so the shorter
  test window is the harder case). Compared: the first pass after a restart from the 49-readings-old state
  against the first pass after a restart from the current state, on the newest values of at most one hour (what
  the glucose status is computed from), as the largest change of a smoothed value and of a 5-minute delta. For
  comparison, the stock restart itself against no restart (the innovation history is not stored, with or
  without this commit):

  | data before the restart | 1-min readings: value / delta | 5-min grid: value / delta | stock restart vs none, worst of both |
  |---|---|---|---|
  | no gap in the 24 h window | < 0.0001 / < 0.0001 mg/dL | < 0.0001 / < 0.0001 mg/dL | < 0.0001 mg/dL |
  | 90 min sensor gap, then 3 readings | 0.052 / 0.052 | 0.057 / 0.052 | 0.045 / 0.024 |
  | 4 readings after the gap | 0.063 / 0.063 | 0.033 / 0.027 | 0.082 / 0.030 |
  | 6 readings | 0.303 / 0.282 | 0.034 / 0.023 | 0.123 / 0.058 |
  | 12 readings | 0.227 / 0.174 | 0.205 / 0.142 | 0.087 / 0.067 |
  | 24 readings | 0.024 / 0.015 | 0.458 / 0.236 | 0.164 / 0.090 |
  | 48 readings | 0.015 / 0.013 | 0.027 / 0.018 | 0.246 / 0.156 |

  Why the gap matters: a gap over 60 min starts a new segment, the newest segment is filtered first and starts
  from the learned R, and R adapts only after 12 innovations. Without a gap the 24 h before wash the start
  value out completely. The learned R in this data: 31.9 at the write and 30.0 to 42.6 at the restart on the
  5-minute grid, 48.4 and 39.5 to 47.3 with 1-minute readings. Any stale R lies between the filter's limits 16 and
  225: forcing those gives at most 8.5 mg/dL on a value and 3.7 mg/dL on a delta (5-minute grid, R = 225, 4
  readings after a gap; 1-minute readings: 4.2 and 3.6), and below 0.0001 without a gap. These are synthetic
  numbers, not a statement about every sensor; the test fails if a change makes the 49-readings case exceed
  0.6 mg/dL on a value or 0.3 mg/dL on a delta.
- **last processed reading**: decides which readings count as new (counters and log only), and the reset rules.
  It can make a reset happen that stock would not do: a downtime between 24 h minus 49 readings and 24 h looks
  longer than 24 h, so the learning is reset (R = 25, the first-start value). Measured: R forced to 25 changes
  the newest values by at most 1.1 mg/dL (delta 1.2, 1-minute readings, 6 after a gap), below 0.0001 without a
  gap. It can also keep a reset from happening that stock would do: "time went backwards" compares the newest
  reading with the stored time, and a newest reading between the older stored time and the stock one does not
  count as backwards. That needs a newest reading older than readings already processed (a clock change,
  deleted readings); the learned R is then kept instead of set to 25, a difference inside the range above.
- **sensor change time, session id**: written at once by every reset (unchanged), so not older than stock.

**Effect on dose, rough.** The loop sees a change only in the first passes after such a restart, and only when a
sensor gap of more than an hour lies in the newest data. 0.46 mg/dL on BG and 0.28 mg/dL on a 5-minute delta are
small against the CGM noise (sd 8 mg/dL in the test). As an order of magnitude only (the prediction uses the
deltas in several ways, AutoISF also fits a parabola): if the 0.28 mg/dL delta change carried through 30 min of
prediction (6 steps), about 1.7 mg/dL of eventual BG, which at ISF 50 mg/dL/U is about 0.03 U of insulin
requirement, before the SMB ratio. Loop timing is not touched.

**How to revert.** `git revert` this commit: the plugin writes after every pass again. The stored keys and their
format are unchanged, so nothing needs repair.

**Tests.** `plugins/smoothing/src/androidHostTest/.../kusi/UkfSaveThrottleTest.kt`: the rule (as on 3.4), the
counter, through the plugin: 120 passes with one new reading write 2 times instead of 120 more, a pass without a
new reading writes nothing, `onStop` writes what is unsaved and only then, the smoothed values do not depend on
the writes, and the restore measurements above. Four of its eight tests fail on the stock plugin (checked by
running them against the unpatched `UnscentedKalmanFilterPlugin.kt`). The stock `UnscentedKalmanFilterPluginTest`
(11 tests) passes unchanged.

**Needs the phone.** The effect numbers are from synthetic data only. On the phone: after the next install, the
log line `UKF: Loaded session ... (R=...)` against the last `UKF: Session ..., R=...` line before it (logged every
100 readings), and loop runs as usual. The saving itself (fewer store saves) is only visible in I/O statistics.


## (3) Phone step counter and accelerometer only when the activity monitor needs them

Commit subject: `DOSING: register the phone step counter and accelerometer only when the activity monitor needs them`

**What.** Stock 4.x registers the accelerometer (`PhoneMovementDetector`, `SENSOR_DELAY_NORMAL`, about 5 Hz) at
every start in `MainApp.doInit`, unconditionally, and the step counter (`StepService`) at start and on every resume
of the main screen once `ACTIVITY_RECOGNITION` is granted. Now `app/.../kusi/sensors/KusiPhoneSensors.kt` does
both. The stock code stays in both core files, unchanged, and is skipped by one guard line each (since commit
2ce823ba34; 1093d0b36e had replaced it): `if (kusiPhoneSensors.sync(context)) return` at the top of
`ActivityMonitoringRegistrar.registerIfPermitted`, and `if (!KusiPhoneSensors.REGISTERS_PHONE_SENSORS) try {` on
MainApp's accelerometer block.

| sensor | registered when | unregistered |
|---|---|---|
| step counter | `steps_graph_from_smartphone` on, or `activity_detection` on, or step source not "watch" (and the permission granted) | never in a running process (as stock) |
| accelerometer | `activity_detection` on and step source not "watch" | when that stops being true |

With the defaults of the integrated build (detection off, steps graph on, source phone; the dosing-guards track
made the phone the default, the branch base had "automatic") the step counter is registered exactly as before
and the accelerometer is not registered. The source does not matter for that: with detection off and the graph
on, every source gives the same two answers (test `... does not depend on the default step source`). Simple
mode reads the same defaults. The settings are read through `Preferences.get` as the AutoISF
plugin reads them (simple mode included), at start, on every resume, and on a change of any of the three keys or
of simple mode. Port of the kusi 3.4.2.6 commit 80d734ad9e, adapted: 4.x has the step source setting (3.4 did
not), and 4.x `StepService` cannot forget its last count (3.4 added `resetBaseline` to it, a core change), so the
step counter is never unregistered and is needed more widely than on 3.4.

**Why (mechanism of the saving).** An unneeded accelerometer listener keeps the sensor sampling at about 5 Hz,
and while the CPU is awake every sample is a callback on the main thread (registered without a handler). With
detection off (the default) that is now gone. The step counter is an on-change, low-rate sensor; it stays
registered in every case except "graph off, detection off, source watch". Not measured on a device.

**Who reads the sensors** (all in `OpenAPSAutoISFPlugin`, checked by reading every caller of `StepService` and
`PhoneMovementDetector`):
- `PhoneMovementDetector.phoneMoved()` decides the dose in one place only: in `activityMonitor`, inside the
  branch chain after `if (!activityDetection)`, as `else if (!steps.fromWatch && !phoneMoved)` ("phone seems not
  to be carried": ratio 1.0). With detection off that branch is never reached. With source "watch" the steps
  are from the watch whenever they exist, so it is not reached either. Otherwise `phone_moved` is only shown:
  the APS screen (`OpenAPSViewModel`), the profile JSON (`OapsProfileAutoIsf.phone_moved`, not read by
  `DetermineBasalAutoISF`) and the activity log line.
- `StepService` (phone steps): the "Smartphone" steps record when the graph setting is on; the steps of the run
  when the source is phone, or automatic without a fresh, worn watch that has counted for an hour
  (`KusiWatchSteps.choose`, from the dosing-guards track; re-read after the merge: it reads neither sensor
  itself, and "automatic" is not "watch", so both rules already cover its phone fallback). Those feed the activity ratio (detection on
  only), the `query_got_up` automation state while "Sleeping" is "True" (with detection off as well), the log and
  the APS screen. With the graph off and the source "watch" none of these reads the phone.

**Effect on dose and timing.**
- Steady state (no setting changed since the app started): none. Every reader that can change the dose sees
  the same values as stock: the accelerometer is registered whenever `phoneMoved` can decide, the step counter
  whenever phone steps can be read, and both from the same moment as stock (`doInit`, then every resume).
- Activity monitor off: nothing changes for the dose, in any case, including after setting changes: the ratio
  is 1.0 without reading `phoneMoved`, and the step counter runs whenever phone steps can be read. Only the
  displayed `phone_moved` is now false (no accelerometer), where stock showed whether the phone moved.
- After switching the accelerometer on while the app runs (detection on, or the source away from "watch", or a
  simple mode switch): `PhoneMovementDetector` keeps the time of its last movement while unregistered, so it
  reads "moved" only if it saw a movement in the 15 min before, while it was still registered; movements while
  it was unregistered are not seen (stock: it saw them all). In the worst case, until the phone first moves past
  its threshold, at most 15 min, a run with phone steps reads "phone seems not to be carried" and uses ratio 1.0
  where stock might have used the step ratio. The step ratios are
  `1 - 0.3 x activity_scale_factor` and `1 - 0.15 x ...` (activity, less insulin) and `1 + 0.2 x
  inactivity_scale_factor` and `1 + 0.1 x ...` (inactivity, more insulin). So for at most 15 min after such a
  switch the ratio is neutral instead of up to 0.3 x activity_scale_factor lower or 0.2 x inactivity_scale_factor
  higher. Carrying the phone ends it at once. Not on a restart (both register at start).
- After the step counter is registered while the app runs, which can only happen from "graph off, detection off,
  source watch": phone steps count from that moment (stock: from the start). For the phone steps to change the
  dose, detection must be on and the source not "watch", a second change. If that second change comes within
  60 min of the first, the phone's last-hour count is short for the rest of that hour: more "inactivity", less
  "activity" than stock would see. Bound: within 60 min of the first of two setting changes, ratio at most
  `0.2 x inactivity_scale_factor + 0.3 x activity_scale_factor` apart. The AutoISF "initialising" guard (60 min
  after the app start) does not cover it, as it does not after a permission grant in stock either.
- Loop timing: not touched.

**How to revert.** `git revert 2ce823ba34 1093d0b36e` (the guard-line commit first, then the `DOSING:` commit): the
core files are stock again; `KusiPhoneSensors` and its test go with it. Reverting 2ce823ba34 alone gives back the
form of 1093d0b36e (stock code deleted, same behaviour). Deleting just the two guard lines by hand gives stock
behaviour, because `KusiPhoneSensors` is then never called.

**Tests.** `app/src/test/.../kusi/sensors/KusiPhoneSensorsTest.kt`: the two rules over every combination of the
three settings, the defaults (step counter as stock, no accelerometer), detection with phone steps (both, as
stock), all off with the watch (nothing), settings changes (accelerometer on and off, step counter never
unregistered), a simple mode switch, the permission arriving on a later resume, five resumes register nothing
twice, a missing sensor, `sync` answering true, two tests through the real `ActivityMonitoringRegistrar` (kusi
registers and the stock code does not run; nothing is registered when nothing needs the sensors), and a source
scan of the two guard lines (the one accelerometer registration in MainApp lies inside the guarded block). With
the guard lines removed, 3 of the 16 tests fail (checked by running them, then restoring the files).

**Needs the phone.** `dumpsys sensorservice` with detection off: no AAPS accelerometer connection, the step
counter connection still there; with detection on: both. The activity monitor's log lines with detection on.
