# KUSI_BACKPORTS: fixes hand-ported from nightscout/AndroidAPS `dev` (4.0.1-dev) onto the 4.0.0 port

Branch `kusi/4.0.0-upstream-fixes`, base `feature/kusi/4.0.0` (a381cd9108 = blaqone/aaps4-autoisf 592410f984 + Makefile).
Scanned range: `git log --no-merges 4.0.0..nightscout/dev` at nightscout/dev = 08ac1c2337 (2026-11-25, local ref, not
fetched again): 1176 commits, 900 of them "New translations" / "New Crowdin updates", **276 others**. Every one of the
276 has a decision below (sections 1 to 3; the bulk rows in section 3 name the rule, appendix A lists the hashes the
bulk rows cover). Once the port is rebased onto an official 4.0.1 tag, the ported commits can be dropped: each is
upstream code and is in 4.0.1-dev already. The kusi tests of section 1b are then kept as new files; the one marked
line in `CommandQueueImplementationTest` is dropped if upstream has fixed that race by then.

"cherry-pick -x" means the commit applied with `git cherry-pick -x` without conflict. Its patch is identical to
upstream (`git patch-id --stable` equal) unless the row says "context differs": then only context lines and hunk
offsets differ and the added and removed lines are identical. "hand-resolved" names what differs. No ported commit
mixes in a refactor or a kusi change; the kusi additions of this track (tests only) are listed in section 1b.

The branch was rebuilt on 26 Nov to drop the Dash bolus commit (dec98d6397, see section 2), so every commit hash
from `49d74de8cf` on differs from the earlier drafts of this file. The tree is otherwise unchanged (checked:
the old head `bd178e17ad` and the rebuilt one `f20d03eb38` differ only by that one patch, and the patch-ids of the
diff and of the dropped commit are equal). The test commits of section 1b and the doc update came after.

## 1. Ported (one commit per upstream fix, in branch order)

| Upstream | Subject | Our commit | How | Why it matters here |
|---|---|---|---|---|
| fafd426a62 | Queue and PumpSync wait for the app start, a pump record is no longer dropped before it | 02d203a704 | hand-resolved: code equal to upstream; the new test calls the 4.0.0 `CommandQueueImplementation` constructor (no `{ uiInteraction }`, added upstream by 159c1ce576, not ported) | Dash queues a status read from `onStart`, before the app has a profile. A history/status record it brought (a bolus, a TBR) was dropped by PumpSync for good. The queue now holds until `config.appInitialized`, and PumpSync waits up to 30 s (`Config.awaitInitialized`, already in 4.0.0). On Android `MainApp.doInit` calls `initCompleted()`; the queue also holds while a settings import rebuilds the plugins. Not loop timing: no loop run can happen before init either (`ProfileFunctionImpl.getProfile` returns no profile until then). **Loop input** (IOB), see "Loop inputs" below. **Known limitation**, see below. |
| e8076e8360 | Queue: an empty queue with a closed link ends the drain (upstream subject goes on: "; out-of-range scenario waits 30 s for the link") | 9045a56327 | hand-resolved: left out the pump-scenario e2e files (not in 4.0.0) and the `AppRootGraph.commandExecutor` accessor + its `GraphScopeStabilityTest` line, which only those scenarios use; test constructor as above | Empty queue and no BLE link: the drain ends instead of connecting only to disconnect; no Bluetooth watchdog toggle for no command. Dash has real connect state (`isConnected` = pod link CONNECTED), so this path is live for Dash. |
| 0231490d7f | Queue test: count the connect call, the queue may have disconnected already | 74e0b6e04e | cherry-pick -x | Test-only follow-up of e8076e8360 (a race in its test). |
| 712b8fa4b3 | Queue: an empty queue with no link ends the drain without a disconnect | 077b544cd8 | cherry-pick -x | Follow-up: no `disconnect()` on a link someone else is opening. |
| 9221bf3385 | Queue: the connection limit counts from the last command, so a long command does not drop the next one | 86f0f32578 | hand-resolved: test constructor as above only | After a long bolus, the next command with the pod briefly out of range was dropped at once as "timed out", without a connection attempt. `CommandExecutor.kt` is now byte-equal to dev. |
| 265d6ef6b7 | Settings: a setting stored as another type is read, not a crash | 49d74de8cf | cherry-pick -x | `SPImpl` is the watch's settings file and the phone's old 3.x file, read once at the migration. 343 crash reports upstream on 4.0.0. |
| 526bea14cc | Settings: a decimal read as a whole number is rounded, not lost | 0d5096f8f4 | cherry-pick -x | A 3.x setting stored as Float and read as Int in 4.x fell back to the default without a word. Matters for the 3.4 to 4.x settings takeover. |
| 2f05c314fb | Settings test: no comma in a test name, iOS does not accept it | 74b5809109 | cherry-pick -x | Test-name follow-up of 526bea14cc, kept so the files equal upstream. |
| 75098c6fa7 | Settings store: the whole file is synced before it replaces the old one, a Keystore failure is not taken for a missing key (#5562, #5412) | 3cb4e9bf24 | cherry-pick -x | Plan risk R17. The GCM tag at the end of the encrypted store (settings and Dash pod state) was written after the sync, so a hard reboot could leave zeros there and the store would not open. A Keystore hiccup was read as "no key", and "Start fresh" was then offered, which deletes the only key. Upstream added no test for the Keystore split; ours is `KusiKeystoreFailureTest` (section 1b). |
| 225288f1f9 | Import: add the insulin of a 3.x backup to the insulin list (#5453) | 9063a5e1ab | cherry-pick -x | Importing a 3.x export into a fresh 4.x install kept the install's default insulin silently. Now the backup's insulin is added to the insulin list and a notification says it is not active yet. It does not switch the running insulin. |
| 79fa9f69f5 | PumpSync: a record a little before the first profile takes that profile | 6482554e9c | cherry-pick -x | A pump record up to 60 s before the first profile ever was dropped. Only on a database with no earlier profile. **Loop input** (IOB), see below. |
| 1d19f437ff | NS food: a decimal value no longer loses the whole food list | ac1c7e8de1 | cherry-pick -x | NSClient v3 read: one decimal in the shared food collection lost the whole page. **Loop input** only through what the user then enters from the food list, see below. |
| 2b30ce14b0 | NSClient: "no end" durations survive Nightscout, one bad treatment no longer stops the sync | d657a9346a | cherry-pick -x | Nightscout returns Long.MAX_VALUE ("no end": permanent TT, scene without duration, forced running mode) rounded; reading it failed the whole page, and a first load took that for the end of the history. Upload of "no end" becomes 2^53-1; a forced OPEN_LOOP / LGS goes up with the open-ended mark 0. **Loop input** (temp targets, running modes, and carbs or boluses that came after a bad row now arrive), see below. |
| 4340d85e6a | Overview graph: a value that is not a number is not drawn and is reported, the main screen crashed on it | f79877fac2 | hand-resolved: conflict only in `SecondaryGraphScaleHelpersTest`, kept the port's AutoISF tests next to upstream's | Gap, by decision: the AutoISF series the port added to `OverviewDataCacheImpl` (acce/bg/pp/dura/final ISF, iobTH, BG parabola) are not routed through the new cache check, because that would be a kusi change to port code, not an upstream fix. The secondary-graph AutoISF series still pass the axis-level check (`axisRange`, `filterToRange`); the BG parabola does not. |
| 0782bf4d0e | Signature verifier: do not crash the app on a damaged revoked certs file | 514066d257 | cherry-pick -x | One bad download of `revoked_certs.txt` put the app into a restart loop (9.1K events upstream). Same code since 3.2.x. Upstream has no test for it; ours of the parser is `KusiRevokedCertsParserTest` (section 1b). That a download with no usable line is not saved stays untested (needs the network). |
| a7e3143204 | Keep SMS Communicator enabled after an upgrade from 3.x | d7d705d60f | cherry-pick -x | Settings loss at the 3.4 to 4.x takeover: the plugin moved from GENERAL to SYNC, so an SMS Communicator enabled in 3.4 came up disabled in 4.x without a word. The migration only carries the 3.x value over and never overwrites a choice stored by 4.x; if it is off in 3.4 nothing changes. |
| bac7e4a460 | Carousels: the pager is not scrolled before it has a page | 1e312ee73b | cherry-pick -x, **context differs**: patch-id 531841c420 against upstream 4125c6fb8a, because one context import line (`androidx.compose.ui.unit.dp` here, `LocalDensity` upstream) and the hunk offsets of `ProfileManagementScreen.kt` differ; the added and removed lines are identical (checked with a diff of the +/- lines) | "List is empty" crash on the first frame of the Profile management and Insulin management screens. Insulin management is where the insulin has to be checked right after the 3.4 to 4.x migration (plan blocker 1). Upstream has no test for it, and none was added here (a Compose UI test of the first frame). |

Patch-ids checked again after the rebuild, ours against upstream, for all 17 ported commits: equal for the 12 rows
marked "cherry-pick -x" without "context differs"; different for the 4 hand-resolved rows (fafd426a62, e8076e8360,
9221bf3385, 4340d85e6a, each says why) and for bac7e4a460 (context only).

### Loop inputs: these fixes need the loop-behaviour review before they ship

None of the ported commits changes dosing math, SMB/AutoISF logic, limits or loop timing. Four of them do change
what the loop reads, because they stop data from being lost:

- fafd426a62 and 79fa9f69f5: pump boluses and TBRs that PumpSync dropped (before the app start, or just before the
  first profile) are now stored. IOB then includes insulin that was really delivered and was missing before.
- 2b30ce14b0: Nightscout treatments after a row that failed to read are no longer lost, and "no end" temp targets,
  scenes and running modes now arrive. On a master that takes treatments or temp targets from Nightscout, this can
  change COB, IOB and the target.
- 1d19f437ff: the food list loads again. Food entries are not a loop input themselves; carbs reach the loop only
  when the user enters them from the list.

CLAUDE.md requires a review of loop behaviour for loop-input changes before they ship, so this is an owner/review
item, not only a device test: before this branch is merged into the master that gets installed, review these four,
and check the first loop runs after the install against the pod history (IOB equal to the delivered insulin, no
bolus or TBR record twice, no Nightscout carbs that were not eaten).

Why 646ed8b55b (section 2) was handled differently, although COB is a loop input too: the four above restore records
that the pump or Nightscout really holds, so the loop sees what happened. 646ed8b55b changes which carbs the app
itself stores after a failed or cancelled bolus, inside the bolus path, and it comes mixed with a refactor of that
path. Both are loop-input changes. The difference is that a data-loss fix cannot make the loop see a record that
does not exist. (Later ported on its own, without the refactor, after the owner's yes: see "P8 notes" at the end.)

### Known limitation of fafd426a62: a failed start keeps the queue held

Upstream dev has the same code; this is not a port error, and it is not changed here. The new hold
`queue.isHeld() || !config.appInitialized` in `CommandExecutor.drainOnce` has no bound. `appInitialized` is
`done && !reconfiguring`. If the start throws after `configBuilder.initialize()` has started the plugins (in the
running-mode reconciler start, the automation start, `dataMigrations()` with the 3.4 to 4.x insulin migration of plan
risk R11, or `doInit()` before `initCompleted()`), `MainApp` calls `config.initFailed()`, and
`ConfigImpl.initFailed` sets only `error`, never `done`. `appInitialized` then stays false for the whole process:

- The app stays on the splash screen with the error (the main screens are only composed once `done`).
- The loop does not run (`ProfileFunctionImpl.getProfile` returns no profile, and `LoopPlugin` stops at "no profile
  set"), and the watch handler, the automation
  runtime and the bolus executor refuse while `appInitialized` is false. That part was the same before this commit.
- New: commands that were queued directly, such as the Dash driver's start status read and the running-mode
  reconciler's `cancelTempBasal` or TBR, wait for ever with "waiting for the app to start" in the log, with no result
  and no alarm from the queue. Before this commit they drained and reached the pod.
- The pod keeps running what it runs (basal, or a TBR until it ends). A force stop and a new start is the way out.

If the owner wants it, a kusi follow-up in another track can fail the queue with a reason once
`initProgressFlow.value.error != null`. It is on the device-test list as "init failure leaves the queue held".

## 1b. Kusi additions of this track (tests only, no production code)

| Our commit | What | Why |
|---|---|---|
| 12cdae8f6e | `CommandQueueImplementationTest` "the queue does not reach the pump before the app has finished starting": the last check counts `connectCalls` instead of reading `connected`, marked `// KUSI: queue-test-race` | The same race upstream 0231490d7f fixed in the test above it: the test pump keeps the link 0 s, so the queue disconnects about 100 ms after the bolus, and the test polls every 100 ms. Found by reading, not seen failing. Upstream dev still reads `connected` there. |
| 717521b7ad, 3ca4cbae37 (mocks printable in a failure report) | new `app/src/test/kotlin/app/aaps/settingsstore/kusi/KusiKeystoreFailureTest.kt`, 6 tests | The Keystore split of 75098c6fa7 came without a test. An `InvalidKeyException` from `Cipher.init` with an `android.security.KeyStoreException` among its causes, or a `UserNotAuthenticatedException`, is tried 3 times and passed on; one without is unreadable at once. On the storage level a Keystore failure is no `StoreUnreadableException`, so "Start fresh" (which deletes the only key) is not offered, and the file and key stay. The tests reach the new branch through the JVM's own AES-GCM with a key whose bytes cannot be read; the real `AndroidKeystoreKeys.load` / `delete` need the Android Keystore and stay untested. Taking the check out of `decrypt` on purpose makes the 4 Keystore-failure tests fail (section 5). The two simpler cases the review suggested (a failing `Keys.load()`) already existed before this track: `KeystoreStoreCipherTest` "a Keystore that does not answer is not unreadable, and is tried three times" and `AndroidStorageTest` "a Keystore that does not answer is not unreadable". |
| 362f4261e4 | new `plugins/constraints/src/androidHostTest/.../signatureVerifier/kusi/KusiRevokedCertsParserTest.kt`, 7 tests | The parser of 0782bf4d0e came without a test. It is private, so the test calls it by reflection instead of changing upstream code: colons and spaces, comments, empty lines, CRLF, damaged lines, a captive portal page (empty list), null, and every hash of the shipped `revoked_certs.txt`. Taking the hex check out on purpose makes the damaged-line and captive-portal tests fail (section 5). |

## 2. Not ported: changes dosing, a delivery gate, loop inputs or loop timing (owner decides)

| Upstream | Subject | What it does | Why not ported |
|---|---|---|---|
| dec98d6397 | Omnipod Dash: a bolus of 16.15 U is no longer refused | In `ProgramBolusCommand.Builder.setNumberOfUnits` (the builder of the bolus command the pod gets) the step check and the stored amount use `roundToInt()` instead of `toInt()`. Adds `everyStepOf005UpTo30UIsTaken` (all 600 steps) and `anAmountOffTheStepIsStillRefused`. | **Changes what reaches the pod**, so it is outside this track (the brief: "anything that changes dosing ... is NOT ported"). It was ported in an earlier round as a `DOSING:` commit and dropped again on 26 Nov after review. The analysis, for the owner: computed over doubles, every 0.05 U step from 0.05 to 30.00 U formed five ways, the old check refused only 16.15 U (16.15 * 1000 = 16149.99...), which would be sent as 323 pulses. For every amount the old code accepted, the pulse count is the same with the new code (`numberOfPulses = round(units * 20)`; the old cut of the amount to 0.01 U is less than half a pulse). Off-step amounts within 0.0005 U of a step become accepted and rounded, for example 0.9996 U is sent as 1.00 U; every bolus reaches the builder already rounded to the 0.05 U step, and the pod-activation prime volumes go through `Round.roundTo` to the same step. The same bug is in the installed 3.4 build. To take it: `git cherry-pick -x dec98d6397` as its own `DOSING:` commit, after the owner says so. |
| 7e80f7c51b (PR #5506: 7ab90a395c, 33875af3af; only on branch `nightscout/o5`, not in `dev`) | TZ/DST Transition Handling for Omnipod DASH and Omnipod 5 | Dash: `canHandleDST()` becomes true once the pod's zone offset is known; the driver checks every minute and on a time event, then suspends the pod and reprograms the basal with the new clock by itself; the loop is blocked by a new constraint until that is confirmed; a running temp basal is lost; `baseBasalRate` is read with the pod's offset; new persisted pod-state fields; 1122 lines, about half for the Omnipod 5 driver that 4.0.0 does not have. | Changes delivery (automatic suspend and basal reprogram), a loop constraint, a loop input (base basal) and the persisted pod state. Not merged into `dev`; built on the o5 Dash/O5 split. See section 4. |
| 159c1ce576 | Insulin change: alarm and no doses while the pump has not written the new concentration (#5486) | Refuses bolus, SMB, TBR and extended bolus while a concentration change is pending and the profile write failed; alarm at every KeepAlive. | New dosing gate in the queue. Only matters when the insulin concentration is changed (U100 to U200). |
| 19f1586a49 | Insulin migration: an upgraded AAPSClient keeps the DIA of its records | `migration32to33` keeps a DIA that has no peak (marks the peak -1); `MainApp.dataMigrations` moves before the plugin start and the VACUUM, and first fills those peaks from the v3 insulin selection; Nightscout fallback insulin uses the profile JSON's DIA; `InsulinType.iCfg` removed; a client does not seed the insulin list. 19 files. | Changes the DB migration the owner will run and the insulin curve of migrated records, so IOB (plan risk R11). The reported bug is an AAPSClient's (3.x client switches carry DIA but peak 0). For a master the relevant part is the start-up order: `dataMigrations` before the plugins start would narrow the window of plan blocker 1 (old boluses on the placeholder insulin until stamped). The port also edits `DatabaseMigrations.kt` and `MainApp.kt`, so this needs a hand-merge. Review together with R11 before the real migration. |
| 6a7edf52cf | Treat xDrip's Li3 source as LIBRE_3 | Source strings "Li3" / "xDrip-Li3" resolve to LIBRE_3 instead of UNKNOWN; upstream says that turns SMB on for that source and decides the Libre 1-minute paths. | Changes whether SMB is allowed and which BG path runs for a source. Only matters if the phone's readings arrive tagged "Li3" (xDrip's own Libre 3 collector), not for Juggluco's BgEstimate broadcast; plan item "are Juggluco readings tagged LIBRE_3" is still open. |
| 224b782638 | APS: a non-finite report names the value, a basal of 0 is not reported | Edits `DetermineBasalAutoISF`, `DetermineBasalSMB`, `DetermineBasalAMA` (how non-finite values are reported, and the basal-0 path) plus tests. | Edits the dosing algorithm files; the port's AutoISF file differs from upstream's. |
| 646ed8b55b | Bolus wizard: the eCarbs are stored only when the carbs of the same meal are, a failed bolus left them alone | Moves eCarbs into `DetailedBolusInfo`, rewrites parts of `BolusWizard`, `MasterActionExecutorImpl`, `CommandQueueImplementation.bolus`; 427 lines with dead-code removal. | **Ported later** (2 Dec 2026, owner's yes of 30 Nov) as its own `DOSING:` commit `5b255fae89` on `kusi/4.0.0-p8-ecarbs-failed-bolus`, without the dead-code part; dosing review ship, no veto (`DOSING_REVIEW_P8_UP05-U1.md`); cherry-picked unchanged into build 1617 (`kusi/4.0.0-r22`), on the phone since 2 Dec 2026, the watch follows. See "P8 notes" at the end. Held back here because: safety-relevant (eCarbs of a failed bolus stayed as COB, and the loop doses for COB), but it changes the bolus path and when carbs are stored (COB is a loop input), and it is mixed with a refactor. Owner decision; a review should look at it first of this table. |
| 75fdcc27a9 | Overview graph: a live calculation moves the window on before it picks the readings (#5614) | Changes `CalculationWorkflowImpl`, `PostCalculationRunner`, `PrepareGraphDataRunner`. | Touches the calculation workflow, which the port's 1-minute BG path changed (plan risk R15, "no kusi hooks on `PostCalculationRunner`"). Upstream calls it a display bug. |
| 3d5cc30a4a | Prime/Fill works again while the pump is disconnected, it was refused like a bolus | New `PumpCommandGate.CommandKind.PRIME`, allowed in DISCONNECTED_PUMP and SUPER_BOLUS; used by executor, queue and the watch Fill pre-checks. | In the plan's R10 list, but it loosens a delivery gate and has no effect on this setup: Dash has no `Capability.Refill`, so no Prime/Fill is offered and no PRIMING bolus goes through the queue (pod priming runs inside the activation wizard). It also edits `DataHandlerMobile`. Take it only if a pump with Fill is ever used. |

### Not ported, o5 branch only (outside the scanned range, for the owner)

`nightscout/o5` (108 commits past `dev`) carries Dash driver fixes from 15 Nov that are not in `dev` and sit on the o5
split of Dash and Omnipod 5 (56ef7180aa "Extract dash+o5 logic into shared common layer", not in 4.0.0). They were
read, not ported: each changes what the driver reports as delivered or enacted, which feeds IOB, TBR history and the
loop, and none would apply without a hand-port.

| o5 commit | Subject | Note |
|---|---|---|
| a8f7121b2e, e13b3a91e9 | Dash: a bolus the pod stops with an alarm is not reported as given / a bolus given in full before the alarm is still a success | Result flag only; the delivered amount was already counted right. 4.0.0's Dash has the same success-on-alarm code. |
| f653737d87 | Dash: a temp basal the pod did not confirm is not reported as set | 4.0.0 answers success and enacted after an unconfirmed TBR; the loop then believes a TBR runs. Loop-input relevant. |
| 70b0f86b82 | Dash: a removed pod is not counted any more from the moment it is removed | The 0 U/h record is written at once instead of at the 60 s check. |
| 326d879e9d | Dash, Omnipod 5: an alert whose time is over is not sent to the pod as a negative timer | Pod alerts near the pod's end of life. |
| d5acb40111 | Fix missing Omnipod Dash fault alarms | Fixes a regression of the o5 refactor only; 4.0.0's `Session.kt` does not have it. Not needed. |

## 3. Not ported: not relevant for this setup, a feature, UI, a refactor, or already in the port

| Upstream | Subject | Reason |
|---|---|---|
| 4c1262f78e | Steps count: every row has all windows, 10 and 15 min are sums, the trigger reads the newest row (#5499) | **Already in the port** as 681b5e5225 (identical patch-id). Nothing to do. (The earlier draft of this file listed it as "not ported, loop input"; that was wrong.) |
| 08ac1c2337 | iOS settings store: the file is synced before it replaces the old one | iOS only. On Android and the JVM the new `storeFileSystem` is `FileSystem.SYSTEM`, as today. |
| 0b293e6cf0 | Bolus progress keeps the amount given when only the text changes | Dash records boluses from the pod state, not from this value, and no screen shows the number; display only. |
| 23c13a6445 | BolusProgressData.startIfIdle | New driver API; the Dash driver does not use it. |
| d25335c53c, 09822ddbb7, f8f99d0b3e | Reservoir "not known" as null; client watch reservoir; "50+ U" in Nightscout | Display and upload, 17 files incl. `DataHandlerMobile`. Dash keeps its own non-null 0.0 start value in dev too, so the automation part does not change Dash. f8f99d0b3e builds on d25335c53c; for Dash Nightscout would show "50+ U" instead of 75 U. |
| baf99640f5 | Pumps: a pump that does not answer can be removed | Emulator interface, Dana RS, Carelevo, Equil only. |
| 334cb664f2 | Widgets: the Glance trampoline activities are not in the app any more | Manifest removal of two Glance activities. Upstream says it is not a proven fix; it would break taps in any Glance widget with a list. Widget track decides. |
| 350a5337d2 | Preferences: an observer of a removed key sees its default | For the DanaR driver; changes observer behaviour for all keys. |
| db77196392 | BG values rounded, not truncated | Persistent notification number, Tidepool upload, SMS text, calibration chart. Display and upload only. |
| d0aa1b1eac, cc92680548 | Eat reminder countdown notification | Feature, cosmetic. |
| 12320a0609 | Links: do not crash when no browser can open them | Needs a phone without a browser (Family Link). |
| 542f1bd885, 19d59b6c67, 078982c100, 319b860759 | Setting summaries, key comment, English string fixes, site picker names | Text only. |
| 03666ebfcc, 0e4a0aedae, 855ff308ed, c552696476, 7e162846d1, 26846fd458 | Protection (password, PIN, biometric prompt) | Out of this track's scope; 0e4a0aedae is a 400-line rework the later ones build on. Owner question: is app protection in use? 03666ebfcc ("a custom password or PIN that was never entered is no protection") is the one to look at if so. |
| d891e61fe1, 11f05d3a6e, 9668ca4795, b5b3c1a402, 70f9e32ae9, a261d4fe46, 8a5bdfe12f | Time zone read once, Midnight object, plugin start wait, Metro containers, comments, warnings, a test of the time zone cache | Refactors. fafd426a62 does not need 9668ca4795: `Config.awaitInitialized` is already in 4.0.0. 8a5bdfe12f only fixes a test of d891e61fe1. |
| 9e4914bab2, 1d02a2c964, eb2da4a166, 3c0532092c, e30105f30d, 4399aeaf9b, 52eb9cd13e, aea1fd2395, 1c3209ff38, 67787b319a, 435425a5e2, 599eb061b5 | AAPSClient / iOS / desktop (the last five touch only `iosMain` / `iosTest` and tooling) | Not this setup (phone is a master, Android). |
| 81a0a614b2, 936f822917, 531a6600bb, 902d2d0de0 | Automation editor | Editor UI; the owner's automations are closed for changes. |
| 737e311200, 4f3594349f, 8b8a128dda, 7480b3f838, ea1ba4a9dc, 90e10b2d09, 7e701ce539, a37649c635, d4c9a47339, 9e9caaf031, c404a10fe6 | Stats PGR, virtual pump display, Eversense365, overview search, scenes, language, wiki, Autotune, AGP units, setup wizard close | Features, statistics or not this setup. |
| Overview and UI: d3e649db1a, c4aafe8cc6, ecde8526ec, 8af6144e20, 7599a6223f, fa920606aa, 9a66cee989, d98876e302, e360ec366a, bd2bf9cbda, 941cf407ad, 685a0be2c8, 761dc737ff, 1f3979104b, 6831f08416, 5ed96cffb4, 8faa1e851d, 0c593a4b09, 24fa02d9c4, 76a8513947, eb2d32e616, a4179fa506, de6ec37b54, 0ab19b45a8, 95c294b59b, 699f4e4d56, 2270821ab9 | Overview redesign of 23/24 Nov, graph zoom and icons, layout, theme, right-to-left | UI only, no crash fix; the port changed the same overview files heavily. |
| 5d42de3319, 9adf631b15, 4b65c25f4d | Test names, test races, Metro 1.6.0 graph test | Tests of code or toolchain not in this tree. |
| 84da08c557, 0cccead2ed, 71be655140, 9e80a104b2 | Leak reports (debug builds), crash-report remote, build info | Debug/build tooling. |
| 66e542067d, feac595780, d83b2cddf2, ab60bb9063, 0812c2ad0a, e5d9e9851d, f11a8e7929 | Diaconn, Dana, Medtrum, Equil | Other pumps; their core parts (`PumpSuspendSync` helper, emulator interface, `WizardScreen.askBeforeLeaving` defaulting to the old behaviour, capability lists) do not change Dash. |
| 74f81ffbfb, f9c7da1d1d, c56c00da43, 09de266a39, 6730b6cbfa, dee52f4771, 54fb5fffa5, 762dccb9e8, 61e26ce023, 09d8c5ca85 | Pump emulators and scenario engine | Test infrastructure (emulator interface in core, `shared/tests` BLE contract). |
| Build: 21c00e239b, 5ee2023eaa, 3636898a6e, a852a42e20 and the 140 commits in appendix A | Toolchain, other pumps, CI, iOS, desktop, docs | Stay on the port's toolchain until 4.0.1; not this pump or platform. |

Checked: in the range, no commit other than dec98d6397 touches `pump/omnipod` (code), none touches the loop plugin
(`plugins/aps/.../loop`) other than the refactors above, none the wear data contract (`rx/weardata`) or the watch app
other than 4c1262f78e (already in the port), none the Juggluco/xDrip/Libre source plugins (only 8b8a128dda,
Eversense), none `plugins/smoothing` / `plugins/sensitivity` / `plugins/main` / `workflow` other than the refactors
and 75fdcc27a9 (section 2), and in `database` only 19f1586a49, 224b782638 and 9e4914bab2 (all above). A script
checked that every one of the 276 hashes appears in this file.

## 4. Dash DST: the kusi fix against PR #5506

They are two different fixes.

- **Kusi fix** (3.4: e6cd3431a6, a port of upstream 1595ccee47, #2982): when a *manually sent* "Set time" is
  confirmed, the suspend temp basal and the pod's "delivery suspended" alert are ended (`SET_TIME` shares the
  `SET_BASAL_PROFILE` confirmation branch). **Already in 4.0.0**: 1595ccee47 is an ancestor of tag 4.0.0,
  `OmnipodDashPumpPlugin.handleCommandConfirmation` has the `SET_TIME` branch in this tree, and
  `OmnipodDashCommandConfirmationTest` covers it. Nothing to port.
- **PR #5506**: makes the Dash driver handle a DST or time zone change by itself (described in section 2).

Without #5506, 4.0.0 differs from 3.4 at a DST change **only in the phone's own treatment dialogs**. Both have
`canHandleDST()` false for Dash, so `DstHelperPlugin` warns 12 h before and, for the 3 hours after the change, sets
running mode `SUSPENDED_BY_DST`; the pod keeps its old clock until the user sends "Set time".

(Corrected 26 Nov after review: an earlier version said that in 3.4 this mode only stopped the loop. That was wrong.)

- **3.4 already refused** a lot in that window, because `RM.Mode.isSuspended()` includes `SUSPENDED_BY_DST`
  (`core/data/.../RM.kt:65` on feature/kusi/3.4.2.6): the watch bolus, wizard and quick wizard
  (`DataHandlerMobile.kt:723`, `:885`, `:958`), the kusi widget bolus and wizard (`WidgetBolusActivity.kt:254`,
  `WidgetWizardActivity.kt:101`), the SMS `BOLUS` command (`SmsCommunicatorPlugin.kt:322`), and the automation user
  buttons, which were hidden (`OverviewFragment.kt:690`). The loop stopped too.
- **3.4 allowed** the phone's own dialogs: `InsulinDialog` checks only `isPumpSuspended()` (DISCONNECTED_PUMP or
  SUSPENDED_BY_PUMP); the overview Treatment, Wizard and QuickWizard buttons and the Actions TBR and extended bolus
  check only DISCONNECTED_PUMP and the pump's own suspended flag; `TreatmentDialog`, `WizardDialog`,
  `TempBasalDialog` and `ExtendedBolusDialog` check no running mode; and the 3.4 queue has no running-mode gate.
- **4.0.0** adds `PumpCommandGate` at the queue, which refuses every pump command in `SUSPENDED_BY_DST` except
  cancelling a temp basal. So the regression against 3.4 is limited to the phone's manual bolus (Insulin, Treatment,
  Wizard and QuickWizard dialogs), manual TBR and extended bolus, which are refused for those 3 hours too
  (plan risk R12). Cancelling a TBR still works.

Next DST change: Sunday 28 March 2027. The owner decides between porting #5506 (delivery change, above), a kusi patch
of the DST window, or accepting that, once a year for 3 hours, the phone dialogs are refused as the watch, widget and
SMS bolus already were in 3.4.

## 5. Tests run

Through a local wrapper that runs one Gradle build at a time, JDK 21 (Temurin 21.0.13.1), 26 Nov 2026. Counts are read
from the JUnit XML files of each task, checked to be from that run (file times).

Two rounds. **Round 2** (after the review, code head 3ca4cbae37) ran every module whose code or tests changed in that
round. **Round 1** (old head 09de9c8d6b) covers the other modules: `git diff --stat 09de9c8d6b 3ca4cbae37` shows only
the two docs, the dropped Dash patch (`ProgramBolusCommand.kt`, `ProgramBolusCommandTest.kt`) and the three test
files of section 1b, so the round 1 results of all other modules still apply to the final tree.

| Gradle task | Round | Result | Covers |
|---|---|---|---|
| `:implementation:testAndroidHostTest` | 2 | 1365 tests, 0 failed | `CommandQueueImplementationTest` (88, incl. the `connectCalls` fix), `PreferenceMigrationsTest` (29, incl. the 5 SMS Communicator tests), `PreferenceImportApplierTest`, `PumpSyncConcentrationTest`, `PumpSyncNewPumpTest` |
| `:app:testFullDebugUnitTest --tests 'app.aaps.settingsstore.*' --tests 'app.aaps.di.*'` | 2 | 89 tests, 0 failed | `KusiKeystoreFailureTest` (6, new), `AndroidStorageTest`, `KeystoreStoreCipherTest`, `SharedPreferencesMigrationTest`, the Metro graph tests (`GraphScopeStabilityTest` and 13 more). Run again after 3ca4cbae37: 89, 0 failed. |
| `:plugins:constraints:testAndroidHostTest` | 2 | 130 tests, 0 failed | `KusiRevokedCertsParserTest` (7, new) and the module's 123 others |
| `:pump:omnipod:dash:testDebugUnitTest` | 2 | 127 tests, 0 failed | Dash code back at the base after the drop: `ProgramBolusCommandTest` (1, the base's own), `OmnipodDashCommandConfirmationTest` |
| `:pump:omnipod:common:testDebugUnitTest` | 2 | 78 tests, 0 failed | module of `ProgramBolusCommand` |
| `:app:compileFullReleaseKotlin` | 2 | compiles | Metro graph of the release app with the new `PreferenceImportApplier` and `PumpSyncImplementation` constructors |
| `:wear:compileFullReleaseKotlin` | 2 | compiles | the watch uses `SPImpl` |
| Mutation check, `KeystoreStoreCipher.decrypt` without `if (e.isKeystoreFailure()) throw e`, `:app:testFullDebugUnitTest --tests 'app.aaps.settingsstore.kusi.*'` | 2 | 6 tests, **4 failed as intended** | The 4 Keystore-failure tests fail ("expected InvalidKeyException but was SealedDataUnreadableException", "was StoreUnreadableException"), the 2 others pass. Source restored with `git checkout`, then the normal run above. |
| Mutation check, `parseRevokedCertsFile` without the hex check, `:plugins:constraints:testAndroidHostTest --tests '*KusiRevokedCertsParserTest'` | 2 | 7 tests, **2 failed as intended** | The damaged-line and captive-portal tests fail with the `DecoderException` the fix prevents. Restored, then the normal run above. |
| `:shared:impl:testAndroidHostTest --rerun` | 1 | 155 tests, 0 failed | `SPImplTest`, `EncryptedKeyValueStoreTest`, `StoreCodecTest`, `StoreFileSerializerTest` (commonTest runs here too) |
| `:core:nssdk:jvmTest --rerun` | 1 | 226 tests, 0 failed | `WireDurationTest`, `NsSdkResponseContractTest`, `JavaScriptJsonTest`, `FoodAndEntryToleranceTest`. `core/nssdk` has only a `jvm` target (the one Android uses) and iOS. |
| `:core:interfaces:testAndroidHostTest` | 1 | 192 tests, 0 failed | module of `ImportExportPrefs.ImportOutcome` and `NotificationId` (no test of those two in it) |
| `:plugins:sync:testAndroidHostTest` | 1 | 1244 tests, 0 failed | `RunningModeExtensionKtTest`, `LoadTreatmentsWorkerTest` |
| `:ui:testAndroidHostTest` | 1 | 926 tests, **2 failed** | `ImportViewModelTest`, `NonFiniteGraphValuesTest`, `SecondaryGraphScaleHelpersTest`, `OverviewDataCacheRunningModeTest` pass. The 2 failures are `OverviewScreenVariantsTest` "stacked layout shows BG value, delta and time ago once a reading arrives" and "split layout keeps the BG time ago line": **pre-existing**, the same 2 fail on the base a381cd9108 (run there with `--tests ...OverviewScreenVariantsTest`: 10 tests, 2 failed). Cause: the port's 9561b4c7d0 shows BG age in seconds only below 2 min, the fixture still expects "300s ago". |

Not run: the `jvmTest` (desktop) tasks of `ui` and `shared:impl`, any iOS task, instrumented tests, the full
`:app` unit test suite (only the two packages above). Nothing was installed or run on a device.

## 6. Device tests (cannot be done in unit tests)

- Dash queue at app start (fafd426a62): pod commands queued from `onStart` wait until the start is done and then
  run; the pod history and status read at the start is stored, not dropped.
- **Init failure leaves the queue held** (fafd426a62, known limitation above): only if a start ever fails after the
  plugins started. Expected: splash screen with the error, the queue log says "waiting for the app to start", no
  command reaches the pod until a force stop and a new start. Not to be provoked on a phone with a pod on.
- Dash with the pod briefly out of range right after a long bolus (9221bf3385): the next command is still tried and
  not dropped as "timed out".
- Empty queue with no pod link (e8076e8360, 712b8fa4b3): the drain ends with no Bluetooth watchdog toggle, and new
  commands still reach the pod.
- Settings store (75098c6fa7): settings and Dash pod state survive a hard reboot or power loss; "Start fresh" is
  offered only when the store really does not open with its key.
- 3.4 to 4.x takeover on the test device: settings stored with another type or as Float are read correctly
  (265d6ef6b7, 526bea14cc); SMS Communicator keeps its 3.x state (a7e3143204); importing a 3.x export adds its
  insulin to the list and shows the notification (225288f1f9).
- NSClient v3 first load against the real Nightscout (2b30ce14b0, 1d19f437ff): treatments after a permanent temp
  target, an endless scene or a forced running mode still arrive; the food list loads; running mode and temp target
  durations are not cut.
- First loop runs after the install, checked against the pod history (the loop-input review above): IOB equals the
  delivered insulin, no bolus or TBR record twice, no Nightscout carbs that were not eaten.
- Insulin management and Profile management screens open without a crash (bac7e4a460), also with several profiles
  and the active one not first.
- Watch app with the changed `SPImpl` (265d6ef6b7, 526bea14cc): watch settings read as before. Phone and watch are
  installed as a matched pair.

## Appendix A: the 140 commits that touch only other pumps, CI, iOS, desktop, docs or build files

Generated: every commit of the 276 whose changed paths are all under `pump/{dana,diaconn,equil,carelevo,medtrum,
combov2,insight,eopatch,virtual}/`, `app/src/androidTest*`, `.circleci/`, `.github/`, `.claude/`, `_docs/`, `ios/`,
`desktop/`, `gradle/`, `buildSrc/` or root tooling files.

- 3636898a6e Compose: no composeUi version, ui-test-manifest follows androidx Compose UI
- 7e8b639b6c Dana RS pair wizard test: the wizard's pairing work stops with each test, it failed the next test class on CI
- a0e8b24c58 Bump metro from 1.5.1 to 1.6.0
- eadf82e5a5 iOS CI: 90 minutes, and the Kotlin/Native cache is saved also after a failure or a timeout
- bcada9f790 Crowdin procedure: API only, the token read by one helper and never shown, no CLI
- 669ddf639f Claude config: agents and skills work in any checkout and on macOS, stale facts fixed, finished notes removed (#5600)
- 2498bdfd22 Dana RS/i: a second pump check answer on a connection that already got OK is ignored, the handshake goes on (#5571)
- fcc991f89c Dana RS/i: an unknown pump check answer closes the link and waits 30 s instead of clearing the pairing at once, and a BLE5 key that is not 6 digits is not used (#5571)
- b01bd142b8 Dana RS/i: the pair wizard removes the old bond of the selected pump, so a pump that no longer has it can be paired
- e969713959 Bump org.robolectric:robolectric from 4.17 to 4.18
- e9391d8f9b Bump com.google.devtools.ksp from 2.3.12 to 2.3.14
- 9c7e775437 Pump scenarios: a switch to another pump and back keeps the running temp basal
- c26db88030 Pump acceptance: Eros wizard talking to the pod directly is a known exception
- 0d96d5a103 CI: unit tests also for pull requests into o5
- 3d670e8bb5 Carelevo: insulin fill guide uses 1 mL, as in the official app
- 90a719aebe Pump tests: the end of a test leaves a pump elected
- 3d68099799 Skill: the order of work for a new pump, as done for the Diaconn G8
- 50c79615c2 CI: the pump scenario worker prints a line each minute while a test part runs
- fc7de2858c Carelevo: the stop and resume commands write the stop record, not the screen, follow-ups of a bolus queued in time
- 715793d49f Equil: the basal rate and the pump limits are no longer cut a step, follow-ups of a status read queued in time
- 951df2fa89 Medtrum: a disconnect closes our own gatt again, and an old gatt cannot kill a new connection
- e838d09022 Diaconn emulator: a new pump has a record in its log, as a real one
- 193f495074 Pumps: the requirements a driver must pass to count as done
- 3be88b8b62 Diaconn: the screen test reads a record into the pump history and saves a pump setting
- e4e1e62d5a Diaconn: the alarm setting is read as the pump sends it, and a saved setting is no longer lost to a status read
- 83989465a8 Diaconn: an extended bolus result report means the extended bolus has ended
- c5d54e533b Skill: scenario traps from the Diaconn and Dana work
- 4085e1be01 Dana RS: a cancelled extended bolus is reported as done, and its start is logged with its amount
- bd4f4a4b80 Scenarios: the amount scenario checks the percent a percent pump runs
- 7526c202fa Pumps: a shared scenario checks the amounts the pump gets, Dana drivers and emulators round instead of cut
- 7d4b003fc2 Diaconn emulator: the start of a written basal is refused until the pump is ready, as on the real G8
- 5b877b04a8 Scenarios: pairing waits until the pump gives the basal of the profile
- 0c42c1b533 Diaconn: the pump log read after a command is queued before the command ends
- 04ce53d7c4 Diaconn: System Back on a pump screen goes to the pump overview, a log page counts as read when its answer comes
- 422d5cc914 Diaconn: scenarios for the amounts sent to the pump and for a history read with new records
- 4aa436f164 Diaconn: a temp basal or extended bolus is read from the pump log once the pump has carried it out
- 2b93fc1078 Diaconn: the pump's answer to a setting is checked, and the bugs the emulator and the real pump showed are fixed
- 5969c8d9f4 Diaconn: the driver talks to the pump through a Bluetooth transport, as Dana RS, Equil and Carelevo
- 770d5d87e7 Diaconn: a temp basal the pump runs again after a stop on the pump is recorded, one it no longer runs is ended
- c9ca32d75b Diaconn: a pump clock that is no real time is set, an answer ends the wait, Refresh once paired, comments in English
- 089c9a55d6 DanaR: a write the pump did not answer is not done, a profile write with a lost answer is checked on the pump
- 586260357a CI: the APK install prints adb's answer and tries again while an emulator's package manager is not ready
- 1736acb3d7 Dana RS emulator: an answer goes out before what the pump sends after it, a history read lost its only event
- 39efa609b3 Pump scenarios: a lost temp basal may be sent again, a low one so the fault fires on a DanaR too
- 283cfc633d LoopTest: waits until the loop ran instead of a fixed 5 s
- 0d749810e0 DanaR tests: the pump test that called the drivers outside the queue is gone, the scenario classes cover it
- 814aaf0ae3 Dana UI tests: two minutes for the first app start, the pump history in a missing bolus record failure
- f5c2623341 DanaR emulator: the low reservoir warning is set in byte 27, as a real DanaRv2 takes it
- b36f76da6a CI: scenario part times from the green run, Korean 295 s
- 4fa712852f CI: a lost emulator takes no more scenario items and gives its item back
- b4826a9876 Pump tests: the loop's temp basals for every pump, the DanaR family scenarios and pump screens
- 1a69140de2 Pump emulators: DanaR extended bolus runs from its start, events made on the pump, Equil zero temp as a real pump runs it
- 3dec9745fe DanaR: a temp basal or extended bolus that starts within 3 s of the last one is read, one set on the pump gets its own pump id
- a6e2b8f1ff CI: the longest pump scenario parts first
- 2ca59e5b8c Dana UI tests: the treatment dialogs run once, the RSv1 and RSv3 handshakes through the queue
- 689c9c0a65 Dana UI test: a missing bolus record shows what the queue and the pump history did
- c196cd4c75 Korean DanaR: no 0 U record for a bolus the pump did not give
- f4c9855eb1 Dana: Refresh reads all again without clearing the pump
- b1f2f1f61b DanaR: pump history read ends when the pump is quiet, unknown messages are only logged, Korean bolus records
- 9e91612b2e Pump scenarios: suspend on the pump, lost extended bolus answers, no wait after pairing
- 3d2cc8a21d Equil: an extended bolus whose answer was lost is decided from the pump log
- 9d79d5bd53 Carelevo: a profile update within 30 s waits, an extended bolus is checked against the patch mode
- c01f2aae55 Desktop: a task that packs the client into a zip that runs without an installer
- 12020357f1 DanaR scenarios: no bolus import from the pump history on the DanaR and the Korean DanaR
- 3a38abc0a1 DanaR and Korean DanaR scenarios
- 0b1422523c Pump scenario skill: the CI work list, the restart pair before a push, traps found this week
- 50f71bd653 DanaR emulator: a bolus that runs when the app is killed goes on after the restart
- ac6908527b Pump scenarios: an extended bolus as the pump stores it, a temp basal cancel the driver sends again
- 68e253eea0 DanaR emulator: an APS temp basal in the status as the driver reads it; unit test waits for the bolus end
- ca8f770ceb DanaR emulator: scenario hooks, a bolus that runs and can be stopped, the pump clock; DanaR v2 scenarios
- fc56bee84f Pump scenarios: start after the first profile has run a while, wait long enough for a slow profile retry
- e3d7e0bd26 Pump scenarios: an alarm also counts as the alarm screen, and is stopped at the end
- f229be2df7 Pump scenarios: an alarm counts also as the full-screen alarm, the profile switch waits until the pump gives the basal
- b3d190a504 Pump scenarios: status and alarms read on a new connection, the profile switch waits for its basal; Dana RS pump screens
- 91f0073135 Pump scenarios: the extended bolus faults wait for driver changes
- c9191a06cd Pump scenarios: profile switch reaches the pump, occlusion and empty reservoir raise an alarm
- 766825296b Pump tests: drop Dana RS tests the scenarios cover, fast emulator, AAPS records checked in the Dana UI flow
- 31065b686c CI: keep the pump history lines in the dump of a failed scenario
- c299d12763 CI: the dump of a failed pump scenario leaves out packet chatter
- 41624edef2 CI: a failed pump scenario prints what the driver did, a crash its stack
- 0490bbadee CI: pump scenarios as a work list over six emulators
- a79041edf2 Scenario skill: faults in order, what STATUS covers, check that a fault fired, the base rate
- 36bdfe146f Equil: a status read ends the temp basal that the pump does not run
- 3ed80febc2 Equil emulator: a read is 6 bytes, so a status fault now reaches it
- f1ba688c08 Scenario: a lost cancel check is corrected by the next status read that gets an answer
- a1697972f2 Carelevo emulator: pump state 1 during a bolus, as a real patch reports it
- 7a90a8914a Carelevo: the temp basal check reads the mode only, a real patch reports pump state 0 while it gives basal
- 921c69428c Dana RS emulator: the current basal is the rate of the active profile, so a temp basal test sets a temp basal
- 7d67c69cf1 Carelevo: a status read ends the temp basal that the patch does not run
- 38f4b1e0ef Dana R, Dana RS: bolus progress of a bolus the driver does not follow is only logged, it ended the app
- f074a74677 Dana RS emulator: a pump read back after a kill sends its bolus to no link of the new process
- 618bfb6fde Dana RS emulator: a Dana-i answers its history in UTC from the start, as the real one
- 2e9627f279 Scenario: Dana RS adapter, the emulator as a Dana-i
- 33d5f4ba55 Dana RS emulator: a bolus step by step as a real Dana-i, logged at its end, test hooks, kept in PumpEmulators
- 89158c179c 4.0.1-dev-a
- 75dc64b291 Dana RS: queue the rest of a long message before its first part is written
- a353c2af82 Equil emulator: no guessed blockage during a bolus, its scenario is skipped with the reason
- d9a1c53dfe Equil: a blockage does not end a bolus of unknown outcome, only its end entry does
- a77b1cbf7c Scenario: a bolus the pump stops
- 545b814658 Scenario skill: the CI screen and how to copy it, the bolus alarm needs the user path
- 1e9a470fdf Pump UI tests: scroll to a text that is below the screen (CI emulators are 320x640); the screen is in the error
- a2d914fcf7 Carelevo: a bolus the patch stopped on its own counts what it gave; a bolus the pump cut short is not reported as given
- a9a059f431 Scenarios: user boluses go through the executor, so the alarm checks in fullRun count
- 8af207ac4b Equil: a stop without an answer is not shown as delivered successfully
- 1ee9ecb76a Equil: the pump log is read from index 1 too, also after it starts again
- 0ba159b3ff Equil: a stopped driver closes its link, a stop without an answer at the bolus end is decided from the pump log
- 2c953d00a1 Equil: emulator scanner without old advertisements, tests end after the running command, not given only on a fresh log
- fb393f16b6 Equil: whole pump steps, a bolus without an answer decided from the pump log, history speed in 16 bits
- fd634e7255 Equil emulator: log entries, link close and answer timing as a real pump does them
- 44d9cc10ff Equil emulator tests: boluses at speeds a real pump takes
- 32355f0d42 Equil: a command sent on an open link counts as sent, and a bolus is never faster than the speed setting
- 9f99b8fb6b Equil: a stopped bolus counts what was given until the stop, from the times and never less
- 77a4c4b55b Equil: the command wait waits for the answer, not for a wake-up that may have come already
- 2cf94ff41a Equil and Carelevo: a temp basal command without an answer is decided by what the pump runs
- ad26943188 Equil: a bolus command without an answer counts the whole amount, and the user must not bolus again
- 3cc0e203fb Pump scenarios: a link lost during a bolus, a pump out of range, lost stops and temp basal answers
- 0e7787c420 Equil: the emulator from PumpEmulators, and the pump scenarios on it
- c754fc02a7 Equil emulator: a bolus over time, the scenario test hooks, save and restore
- 3c937744fe Pump scenarios: fixes found by a second pump, and the procedure as a skill
- 0d5a3c36d9 CI shard D on a fourth emulator: the pump scenarios and their app restart
- 851da96bae Carelevo: a bolus start without an answer asks the patch whether it started
- adaf147bdf Carelevo: a first patch takes its basal from the requested profile, as Equil
- 41399d807c Bump gradlePlugin from 9.5.0 to 9.5.1
- 1e58e5818a Bump com.google.guava:guava from 33.7.2-jre to 33.8.0-jre
- 85d8bdaf16 KSP back to 2.3.12: 2.3.13 can skip a Room _Impl when KSP tasks run in parallel (google/ksp#3286)
- 4f3594349f Virtual pump: show TBR and extended bolus rates with the concentration applied once (#5488)
- 11681e46fe Equil: a pod reset is not overwritten by a load still running in the background (#5040)
- 8545844a26 iOS CI: prove the debug symbols went up, and never block the upload to testers
- 8a3f4d8532 iOS: each client gets its own Firebase config, a build without one still runs
- 2bef01c931 iOS: CI uploads the debug symbols, so a crash report has names and not addresses
- b03ccfede0 iOS: deleting the Firebase config really stops reporting, and the version is generated
- 502643d4c1 iOS: a crash report names the commit, the repository and whether the tree was clean
- d04a7fa1eb Bump com.google.devtools.ksp from 2.3.12 to 2.3.13
- 08a2ba84bc iOS: say that the app is locked and offer Retry after a refused unlock
- e912d7a636 Bump net.danlew:android.joda from 2.15.0 to 2.15.1
- fb28a85972 Bump metro from 1.5.0 to 1.5.1
- 61f52ce957 Bump ktor from 3.6.0 to 3.6.1
- e433c13454 Fix Node.js warning (set using use Node.js 24)
- bbfef61eca iOS: send logs through the share sheet instead of refusing
- a19598b2f0 iOS CI: run the Apple-only tests of three modules that ran on no machine

## Round 2 notes (track r2-dash-fixes, branch `kusi/4.0.0-r2-dash-fixes`)

Appended, the sections above are left as round 1 wrote them. Details in `DOSING_REVIEW_R2.md`.

- **dec98d6397 (section 2) is ported** in round 2 as its own `DOSING:` commit (d396447f84), as the round 2 brief
  asks, with `KusiProgramBolusPulsesTest`. It is on the track branch only; merging it is the owner's call. The two
  upstream files are byte-equal to upstream (patch-id of those two files equal). It is not a plain cherry-pick,
  unlike section 1 of this file: the upstream change, the kusi test and the docs are one commit under the owner's
  name (upstream author: Milos Kozak), so `git log --author` and blame do not show the upstream author, and a rebase
  does not skip the commit as a whole. Details and the split the owner can do before merging:
  `DOSING_REVIEW_R2.md` section 1, "Provenance".
  **Correction** of the analysis in section 2: "for every amount the old code accepted, the pulse count is the same"
  holds on the 0.05 U grid (re-checked for 3450 accepted amounts in six forms), not off it: the old code also took
  `[step + 0.0005, step + 0.001)` (e.g. 1.0007 U as 1.00 U), which the new code refuses. No caller sends an off-grid
  amount (every bolus is floored by `Round.floorTo` in `PumpWithConcentrationImpl.deliverTreatment` first).
- **PR #5506 (sections 2 and 4)**: the Dash half does **not** need the o5 Dash/O5 split. Of its 15 files, 4 are new
  and 7 are byte-equal in 4.0.0 and in the PR base dcd7c822da. The other 4: `BasalProgram.kt` (hand-merge),
  `BasalProgramTest.kt` (not in 4.0.0), `strings.xml` (common) and `DashOverviewViewModel.kt` (these two apply with
  a 1-line offset). A discarded dry run applied it, hand-merged
  `BasalProgram.rateAt`, and the Dash and common module tests passed (dash 152, common 91). Not ported: no part of it
  restores manual delivery while keeping the DST helper's loop pause; options in `DOSING_REVIEW_R2.md` section 2.
- **f653737d87 (o5 table)**: "the loop then believes a TBR runs" is true for IOB in 4.0.0 and in the installed 3.4
  build, but that comes from the PumpSync record written when the command is sent, which f653737d87 does not change.
  It changes only the result of the same loop run (no SMB attempt, no misleading "SMB delivery status uncertain"
  alarm). It applies here with offsets only. Not ported; `DOSING_REVIEW_R2.md` section 3.

## P8 notes (track p8-ecarbs-failed-bolus, branch `kusi/4.0.0-p8-ecarbs-failed-bolus`)

Appended, the sections above are left as they were written. Details in
[DOSING_REVIEW_P8_ecarbs_failed_bolus.md](reviews/DOSING_REVIEW_P8_ecarbs_failed_bolus.md) (author's evidence),
[DOSING_REVIEW_P8_UP05-U1.md](reviews/DOSING_REVIEW_P8_UP05-U1.md) (independent review: ship, no veto) and
[KUSI_PATCHES.md](KUSI_PATCHES.md) ("track p8-ecarbs-failed-bolus").

- **646ed8b55b (section 2) is ported** as its own `DOSING:` commit `5b255fae89`, from build 1614
  (`kusi/4.0.0-r19`, `287dc3d5fe`), after the owner's yes of 30 Nov ("each alone with a dosing review"). Not
  merged; installing it is the owner's call after the review. The whole upstream commit passes `git apply --check`
  on 1614; the port takes its hunks of `DetailedBolusInfo.kt`, `CommandQueueImplementation.kt` and
  `MasterActionExecutorImpl.kt` and their tests, under upstream's names. Like dec98d6397 in round 2 it is not a
  plain cherry-pick: the commit is under the owner's name (upstream author: Milos Kozak), so a rebase does not skip
  it as a whole; on a rebase onto 4.0.1 take upstream's version of the three files.
- **Left out, dead code:** `BolusWizard.executeNormal` to `executeRecordOnly` (and its five dependencies), the
  `MasterActionExecutor.deliverWizardBolus` removal, the wizard dialog's two error side effects, `AppNavGraph`,
  `CoreObjectsGraph` and `BolusWizardTest`. `BolusWizard.kt` is in the dosing paths; left alone, the dosing
  equivalence check stays at PASS. Upstream's rewrites of the two `deliverWizardBolus` tests are left out with it.
- **One kusi deviation, record only:** a record-only FIXED entry keeps storing its eCarbs at once through
  `deliverECarbs`, as in 1614 (same row, same user-entry lines); upstream moves them into the record. Marked
  `// KUSI: ecarbs-failed-bolus`. Record only has no pump answer to wait for, so it never had the bug.
- **Tests:** upstream's new tests (`DetailedBolusInfoCopyTest` +1 and the eCarbs field, `CommandQueueImplementationTest`
  +3 with its two helpers, `MasterActionExecutorImplTest` +5 with the wider wizard helper), plus the kusi
  `KusiECarbsWithBolusTest` (11, the real chain from the confirm through the queue to the database). Results and the
  run without the fix: in the review file.
- **Build 1617:** the three commits of the track are cherry-picked with `-x` onto build 1616 as
  `kusi/4.0.0-r22`, alone, so that the fix goes onto the phone on its own. The code is byte for byte the reviewed
  `5b255fae89` (KUSI_PATCHES, "integration r22"). On the phone since 2 Dec 2026; the watch follows.
