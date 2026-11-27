# Dosing review, round 2: track dash-fixes (kusi on AAPS 4.0.0 + AutoISF 3.2.1)

Branch `kusi/4.0.0-r2-dash-fixes`, base `integration/kusi-4.0.0-r1` (b682499adf). Pump: Omnipod Dash.

Each `DOSING:` commit of this track has one section here: what, why, effect on dose and timing, how to revert.
Nothing here was run on a pod or a phone.


## 1. Dash bolus command: 16.15 U is no longer refused (upstream dec98d6397)

Commit subject: `DOSING: Omnipod Dash: a bolus of 16.15 U is no longer refused`

**What.** `ProgramBolusCommand.Builder.setNumberOfUnits` (`pump/omnipod/common`, the builder of the bolus command the
pod gets) rounds instead of cutting, in two lines:

| | before | after |
|---|---|---|
| step check | `(units * 1000).toInt() % 50 == 0` | `(units * 1000).roundToInt() % 50 == 0` |
| kept amount | `(units * 100).toInt() / 100.0` | `(units * 100).roundToInt() / 100.0` |

The pulse count is computed after that, unchanged: `numberOfPulses = Math.round(amount * 20)`. The two upstream files
(`ProgramBolusCommand.kt`, `ProgramBolusCommandTest.kt`) are byte-equal to nightscout/dev dec98d6397 (author Milos
Kozak, 12 Nov 2026). The kusi addition is a test file only.

**Provenance.** The commit is not a plain cherry-pick. It holds the upstream change, the kusi test and the doc lines
of this section in one commit under the owner's name, with the `(cherry picked from commit dec98d6397...)` line. So
`git log --author` and `git blame` on the two lines show the owner, not the upstream author. Round 1 did it
differently: in track upstream-fixes each upstream commit keeps its upstream author (e.g. 1e312ee73b, 514066d257:
Milos Kozak), and the kusi tests are separate commits. The patch-id of the two upstream files equals upstream's
(`git patch-id --stable`: ab1a9966... for both). The patch-id of the whole commit does not (3a9ae17f...), because the
commit also holds the kusi test and the docs. So a rebase does not skip this commit (see "How to revert"). Changing
only the author (`git commit --amend --author=...`) was not done: it would credit the kusi test and the docs to the
upstream author. If the owner
wants the round 1 form, split the commit before merging: the two upstream files as a commit with author
`Milos Kozak <m.kozak@sysop.cz>` and the `DOSING:` subject (its upstream test fails before and passes after), then
the kusi test and the docs as a second commit. The hashes in this file then change.

**Why.** 16.15 is stored as the double 16.149999999999998..., and `16.15 * 1000` is 16149.999999999998. The cut made
16149, which is not a multiple of 50, so the builder threw "Number of units must be dividable by 0.05". The
exception comes while the command is built, before anything is sent: the pod gets nothing, no bolus record is
written (`pumpSyncBolusStart` runs only once a command is sent), and the result is not successful (the active command
ends as `CommandSendingFailure`). The installed 3.4 build has the same line
(`ProgramBolusCommand.kt:70` on `feature/kusi/3.4.2.6`). A bolus of 16.15 U is possible only with a max bolus setting
of 16.15 U or more (the adult hard limit is 17 U).

**Effect on dose, verified independently of round 1.** Computed over every 0.05 U step from 0.05 to 30.00 U (1 to
600 pulses), each step formed six ways: `Round.floorTo(k * 0.05, 0.05)` (what `SafetyPlugin.applyBolusConstraints` and
`PumpWithConcentrationImpl.deliverTreatment` give every bolus and SMB before the driver), `Round.roundTo(k * 0.05, 0.05)`
(the pod activation's prime and cannula volumes), `k * 0.05`, `k / 20.0`, the decimal text parsed, and 0.05 added k
times (no driver path, a drifted float):

- The old code took 3450 of the 3600 amounts. For **every one of them** the new code gives the same pulse count (the
  step's own k), and so the same command: `buildCommand`, which the fix does not change, reads the amount only for
  the pulse count. The test also checks that all forms of a step give the byte-identical command, checksum included.
  The old code refused 16.15 U in four of the forms (not as `323 * 0.05` = 16.150000000000002) and 146 drifted sums.
- The new code takes all 3600 with k pulses. So the only change on the 0.05 U grid is: **16.15 U is delivered as 323
  pulses instead of being refused.**
- A float detail the test pins: the old cut kept some on-grid amounts one hundredth low (1.15, 2.05, 2.30, 2.55,
  4.10 U and more, as the nearest double: 1.15 was kept as 1.14); less than half a pulse, so the pod still got 23
  pulses. The new code keeps 1.15.
- Every amount from 0.050 to 30.000 U in 0.001 U steps, floored to the pump step with `Round.floorTo` as the driver
  path does, is taken with `floor(amount / 0.05)` pulses; the old code refused exactly the asked amounts 16.150 to
  16.199 U (they floor to 16.15).

Off the 0.05 U grid the accepted band moves by half a thousandth of a unit. Old: `[step, step + 0.001)` accepted and
sent as the step (and a float tail like 1.001, whose `* 1000` is 1000.9999999999999). New:
`[step - 0.0005, step + 0.0005)`. So 0.9996 U is now sent as 1.00 U (was refused), and 1.0007 U is now refused (was
sent as 1.00 U). **This corrects the round 1 analysis** (KUSI_BACKPORTS.md section 2, "for every amount the old code
accepted, the pulse count is the same"): that holds on the grid, not for an off-grid amount such as 1.0007 U, which
the old code accepted and the new code refuses. No caller sends an off-grid amount: every bolus and SMB reaches the
Dash driver through `PumpWithConcentrationImpl.deliverTreatment`, which floors it with `Round.floorTo(amount, 0.05)`
(the nearest double of a whole number of pulses), and the activation volumes go through `Round.roundTo(..., 0.05)`.
A priming bolus (`BS.Type.PRIMING`) skips that floor, but Dash has no Fill/Prime in AAPS (no `Capability.Refill`).

**Effect on timing.** None. No loop input, no loop timing, no limit changes.

**Tests.** `pump/omnipod/dash/src/test/.../pod/command/ProgramBolusCommandTest.kt` (upstream: all 600 steps and 16.15;
0.07 still refused) and `.../pod/command/kusi/KusiProgramBolusPulsesTest.kt` (8 tests, kusi: the before/after
comparison above against a frozen copy of the two old lines, the 0.001 U sweep through `Round.floorTo`, the off-grid
band, the 1.14 detail, 16.15 as 323 pulses).

| run (`/Users/markus/dev/autoisf4-wt/gradle-locked.sh`) | code | result |
|---|---|---|
| `:pump:omnipod:dash:testDebugUnitTest --tests '*ProgramBolusCommandTest' --tests '*KusiProgramBolusPulsesTest'` | old builder, new tests | **6 of 11 fail as intended**: upstream `everyStepOf005UpTo30UIsTaken`; kusi `sixteenPointFifteenIsSentAs323Pulses`, `everyStepIsTakenWithItsOwnPulseCount`, `everyAmountFlooredToThePumpStepIsTaken`, `everyStepTheOldCodeTookGetsTheSamePulsesAndTheSameCommand` (it builds 16.15 U as the reference of 323 pulses), `offTheGridTheAcceptedBandMovesByHalfAThousandth`. The 3 kusi tests that hold on both sides pass: `theFrozenCopyIsTheOldBuilderOnTheGrid` (the frozen copy and the old builder give the same pulses for all 3450 amounts the old builder took), `theOldCodeRefusedOnlySixteenPointFifteenOfTheStepsTheDriverForms`, `aStepTheOldCodeKeptOneHundredthLowStillHadItsPulses`. |
| `:pump:omnipod:dash:testDebugUnitTest :pump:omnipod:common:testDebugUnitTest` | fixed | dash 137 tests, 0 failed (127 before + 2 upstream + 8 kusi); common 78, 0 failed |

**How to revert.** `git revert` this commit (it holds the two upstream files, the kusi test, and the doc lines of
this section in `DOSING_REVIEW_R2.md` and `KUSI_PATCHES.md`). Or put `toInt()` back in the two lines. 16.15 U is then
refused again. On a rebase onto an AAPS release that has dec98d6397, the commit is not skipped as a whole (its
patch-id is not upstream's, see "Provenance"), but its two upstream files merge as no-ops. That was checked without a
checkout: `git merge-tree --write-tree` of this commit onto integration r1 plus dec98d6397 is clean, and its result
differs from that base only by the kusi test and the two doc files. The kusi test file stays; it tests code that is
then byte-equal to this branch.

**Device test.** Not required for the pulse count (the command bytes are compared in the unit test). Not tested on a
pod. If the owner wants proof on hardware: a 16.15 U bolus into a pod that is **not on the body**.


## 2. Dash daylight saving (upstream PR #5506): not implemented, owner decision

No commit. Nothing of #5506 is on this branch; `pump/omnipod` differs from the base only by section 1.

### What 3.4 and 4.0.0 do at a DST change (read on `feature/kusi/3.4.2.6` and in this tree)

- **Both**: Dash `canHandleDST()` is `false` (3.4 `OmnipodDashPumpPlugin.kt:1052`, here `:1095`) and
  `timezoneOrDSTChanged` only logs. `DstHelperPlugin.dstCheck` runs from KeepAliveWorker about every 5 min; it warns
  12 h before, and once the DST offset differs from 3 h ago it sets running mode `SUSPENDED_BY_DST` for 180 min (on
  28 March 2027 in Europe/Zurich: from the first check after 02:00 CET = 03:00 CEST, for 3 h from that check, so
  until 06:00 to 06:05 CEST). Entering
  it cancels a running TBR (3.4 `LoopPlugin.suspendLoop`; 4.x `RunningModeReconciler`, bucket `SuspendedNoTbr`). The
  loop does not run (`pausesLoopExecution`). The pod keeps its old clock, so its basal schedule runs one hour off, until
  the user presses "Set time" in the Dash tab; after the 3 h the loop runs again with the pod still off if nobody
  did. "Set time" is suspend + new basal program; the kusi fix e6cd3431a6 (3.4) that ends the suspend TBR and the
  suspended alert on its confirmation is upstream 1595ccee47 and already in 4.0.0 (`SET_TIME` shares the
  `SET_BASAL_PROFILE` branch of `handleCommandConfirmation`, covered by `OmnipodDashCommandConfirmationTest`).
- **The difference** (KUSI_BACKPORTS.md section 4): 3.4 refused the watch, widget and SMS bolus in that window but
  let the phone's Insulin, Treatment, Wizard, QuickWizard and TempBasal dialogs through (they check only
  `isPumpSuspended()` / DISCONNECTED_PUMP, and the 3.4 queue has no running-mode gate). 4.0.0 refuses every bolus
  and every TBR except a cancel in `SUSPENDED_BY_DST`, at the queue (`PumpCommandGate.kt:77`, used by
  `CommandQueueImplementation` and `RunningModeGuard`) and in the dialogs. The only next mode the user can pick is
  DISCONNECTED_PUMP (`LoopPlugin.kt:287`), which refuses boluses as well. Extended bolus is not a difference for Dash:
  the Omnipod capabilities have no `ExtendedBolus` and the driver answers "does not support extended boluses".

### Why nothing was ported

The brief asks for the minimal part of #5506 that restores manual delivery **while keeping the loop's own DST
safety behaviour**. #5506 has no such part:

- #5506 does not touch `PumpCommandGate` or `DstHelperPlugin`. Manual delivery comes back only as a side effect of
  `canHandleDST()` becoming `true` once the pod's offset is known: `DstHelperPlugin` then returns at once for Dash
  (`DstHelperPlugin.kt:68`), so no 12 h warning and no `SUSPENDED_BY_DST` at all. The loop's own DST behaviour is
  not kept, it is replaced by the driver's.
- `canHandleDST() = true` is safe only together with the rest of the Dash half: the driver corrects the pod clock by
  itself (automatic suspend + basal program), and a new loop constraint blocks the loop until that is confirmed.
  Taking `canHandleDST()` and the constraint without the automatic correction would block the loop from the change
  until somebody presses "Set time" (on 28 March: from 03:00 at night), and for every time zone change too; that is
  a kusi invention, not #5506, and no upstream test covers it.
- So the smallest coherent part is the whole Dash half of #5506. That is not minimal: it is a new automatic pump
  command flow. Porting it is a separate owner decision (option A below).

**Correction to round 1** (KUSI_BACKPORTS.md section 2 says #5506 is "built on the o5 Dash/O5 split"): the Dash half
does **not** need the split. Of the 15 files it changes, 4 are new and 7 are byte-equal in 4.0.0 and in the PR's
base dcd7c822da. The other 4 differ: `BasalProgram.kt` (o5 renamed the `segments` field for its Gson state;
hand-merge), `BasalProgramTest.kt` (not in 4.0.0), and `pump/omnipod/common/src/main/res/values/strings.xml` (blob
aca4a512 in the base, f9ee1d74 in 4.0.0) and `DashOverviewViewModel.kt` (bba909ba, 47496bdd). The last two apply with
a 1-line offset each: `git apply --check -v` of the patch below gives "Hunk #1 succeeded at 33 (offset -1 lines)"
and "at 270 (offset 1 line)", exit 0. (The round 2 text first said "byte-equal except `BasalProgram.kt`"; the
reviewer found the two other files, and the blob comparison above confirms it.)
Checked by a dry run on this branch, discarded afterwards (not committed, tree verified clean):
`git diff dcd7c822da 7e80f7c51b -- pump/omnipod/dash pump/omnipod/common` minus the two `BasalProgram` files applies
with offsets only; `BasalProgram.rateAt` and its imports were taken by hand; then
`gradle-locked.sh :pump:omnipod:common:testDebugUnitTest :pump:omnipod:dash:testDebugUnitTest` compiled and passed:
dash 152 tests, common 91, 0 failed (new or changed by #5506: `OmnipodDashTimeChangeTest` 11, `OmnipodTimeChangeTest`
8, `PodTimeChangePersistenceTest` 1, `NeedsBasalCorrectionTest` 22, `OmnipodDashCommandConfirmationTest` 7,
`OmnipodDashPumpPluginStateTest` 22). Not run in the dry run: `:app:compileFullReleaseKotlin`, any device test.

### What would be needed, per option

**Option A: port the Dash half of #5506** (7ab90a395c + 33875af3af, merge 7e80f7c51b; only on `nightscout/o5`, merged
there 10 Nov 2026, not in `dev`, not in a release). 15 files, +770 / -55, about 300 of them production code:
`OmnipodTimeChange.kt` (new, 72 lines), `OmnipodDashPumpPlugin.kt` (120 changed lines),
`OmnipodDashPodStateManager(Impl).kt` (75),
`OmnipodDashManagerImpl.kt`, `BasalProgram.kt` (hand-merge), `DashOverviewViewModel.kt`, two strings. One or two
`DOSING:` commits, a loop-behaviour review, and a device test. What changes:
1. Delivery: on a pod/phone offset mismatch (checked at start, every 60 s and on Android time events) the driver queues
   `CommandHandleTimeChange(false)`: status read, `timeChangeInProgress` persisted, then suspend + basal program with the
   new clock. Not while a bolus runs, a command is unconfirmed, the pod is suspended (unless by its own unfinished
   correction), an activation runs, or a time change, a suspend or a deactivation is queued. A running TBR is lost
   (the loop sets a new one). The suspend lasts one BLE exchange (seconds: about 0.003 U of basal at 1 U/h for 10 s).
   Also on a time zone change while travelling (new: today the pod keeps the old zone until "Set time").
2. Loop: `OmnipodDashPumpPlugin` becomes a `PluginConstraints` with `isLoopInvocationAllowed` = false while the offsets
   differ or a correction runs. In 4.x that turns into an auto-forced `DISABLED_LOOP` running mode with the reason
   "Waiting for the Pod time to update" (`LoopPlugin.kt:461`); the reconciler cancels a TBR on that entry; it reverts
   by itself once allowed (`LoopPlugin.kt:498`). With the pod in reach the gap is one to a few loop runs. If the
   correction fails (pod out of reach), the loop stays off and the driver retries every minute; only the first failure
   sounds (BOLUS_ERROR), then a silent notification. Manual bolus and TBR stay allowed (DISABLED_LOOP passes the gate).
3. Loop input: `baseBasalRate` (used by the loop, e.g. "basal set correctly") is read with the pod's offset
   (`BasalProgram.rateAt(date, podOffset)`); identical once the pod clock is right.
4. TBR records and basal drift (33875af3af): a PUMP_SUSPEND is tracked as a zero rate until delivery resumes, a TBR
   cancel confirmed while suspended no longer ends that record, a confirmed basal program clears it. By reading (not
   tested here): in 4.0.0 the expected basal keeps counting the scheduled rate while the pod is suspended, so after a
   resume `needsBasalCorrection` can see an under-delivery; it corrects only drifts between -0.025 and -0.10 U (1 or 2
   pulses) and resets larger ones.
5. Persisted pod state: new Gson fields `timeChangeInProgress`, `basalExpectedUpdatedAt`, `ActiveCommand.basalTimeZone`
   (old state reads with defaults; a downgrade ignores them). An o5 follow-up (fad05097e0, a 475-line refactor) adds
   `timeChangeHandler.reset()` when the plugin stops; it would have to be looked at as well.
Device tests for A (pod not on the body, by changing the phone's time zone): correction within about a minute,
loop back after it, "delivery suspended" alert not left on, no basal correction bolus after it, failure path with the
pod out of reach (loop stays off, one alarm, recovers when in reach), app restart in the middle of a correction.

**Option B: a kusi gate patch, not #5506** (restores the 3.4 phone behaviour, keeps `SUSPENDED_BY_DST` and the 3 h
loop pause). `PumpCommandGate.check`: `SUSPENDED_BY_DST` allows BOLUS and both TBR kinds (and EXTENDED_BOLUS, moot for
Dash). One `DOSING:` commit in a core file (`core/objects`, a `// KUSI: dst-manual-delivery` hook or a kusi gate the
check delegates to), with `PumpCommandGateTest` cases. The loop stays paused (`pausesLoopExecution`;
`applySMBRequest` checks it too) and the reconciler cancels TBRs only when the mode is entered (and at an app start),
so a manual TBR set in the window runs. Difference to 3.4: the gate cannot tell the phone dialogs from the watch, the
SMS command or the widgets, so those would be allowed too (3.4 refused them). Not done: outside "#5506".

**Option C: accept.** Once a year, 3 h at night, the phone refuses manual bolus and TBR, as 3.4 already refused the
watch, widget and SMS bolus; the loop pauses as in 3.4. In every option except A, press "Set time" in the Dash tab
after the change, as in 3.4. #5506 may reach `dev` or a 4.0.x release before 28 March 2027.


## 3. Dash: an unconfirmed temp basal is reported as set (o5 f653737d87): not ported, risk

**What f653737d87 does.** In `OmnipodDashPumpPlugin.setTempBasalAbsolute`, when the pod did not confirm the command
(`podStateManager.activeCommand` still set afterwards), the result becomes `success = false, enacted = false` with
"setting temp basal might have failed", instead of success and enacted. 13 lines, no test (upstream found it with an
emulator scenario that is not in this tree). It would apply here with offsets only (`git apply --check`).

**What this tree (= 4.0.0) does, by reading:** the TBR is written to PumpSync when the command is *sent*
(`isCommandSent()` = `CommandSent` or `CommandSendNotConfirmed`, `pumpSyncTempBasal` from `setTempBasalAbsolute`), so it
is in the AAPS database from that moment whether the pod got it or not. The command's error is swallowed
(`executeProgrammingCommand`, `.onErrorComplete()` at `OmnipodDashPumpPlugin.kt:1361`), so the result is success and
enacted, and `notifyOnUnconfirmed` posts "setting temp basal might have failed" with the BOLUS_ERROR sound. A status
read settles the record later: `refreshStatusOnUnacknowledgedCommands` (`:243`) runs every 60 s when the queue is
empty and idle; a confirmed TBR is kept, one the pod did not get is invalidated (`invalidateTemporaryBasalWithPumpId`).
The installed 3.4 build does exactly the same (`OmnipodDashPumpPlugin.kt:863-917` on `feature/kusi/3.4.2.6`), so this
is no regression of the move to 4.x.

**Risk for the owner's Dash, with the evidence:**
- IOB: between the unconfirmed send and the status read that gets an answer, AAPS counts the TBR. If the pod did not
  get it, IOB is off by (TBR rate - scheduled rate) x that time: a zero TBR the pod missed at 1.0 U/h scheduled makes
  IOB about 0.017 U too low per minute, so the loop sees less insulin than there is; a high TBR the pod missed makes it
  too high. The time is at least until the next 60 s check, longer while the pod stays out of reach. **f653737d87
  does not change this**: the record is still written at the send.
- No extra insulin in that time: every further programming command is refused while one is unconfirmed
  (`observeNoActiveCommand`, "the last command was not confirmed"; only a bolus cancel and a pod deactivation skip
  that check), with and without f653737d87.
- What f653737d87 does change is the same loop run. Today the loop takes the success, sets `lastTBREnact` and goes on
  to the SMB (`LoopPlugin.kt:727-741`). The driver refuses that SMB before it creates a record (nothing delivered),
  but raises "SMB delivery status uncertain" with BOLUS_ERROR (`OMNIPOD_UNCERTAIN_SMB`, `OmnipodDashPumpPlugin.kt:740`,
  because the TBR's command is the active one), although no SMB was sent; the loop then schedules the SMB fallback run
  1 s later, whose TBR is refused the same way. The watch faces count the TBR as a loop enact
  (`openApsStatus` = `lastTBREnact`). With f653737d87 the TBR is reported failed: no SMB attempt, no misleading SMB
  alarm, no fallback run.
- Conclusion: no dose is added or removed by porting it; today's cost is a misleading second alarm and a stale
  "enacted" state for up to a status read. Worth porting later as its own `DOSING:` commit (it changes the result the
  loop acts on), with a test that drives `setTempBasalAbsolute` with an unconfirmed command. Not urgent for the switch
  to 4.x.


## 4. Independent review of this track: findings and what was done

Docs only; no code or test changed after the review. Tests run again on this tree, forced past the Gradle cache:
`gradle-locked.sh :pump:omnipod:dash:testDebugUnitTest --rerun :pump:omnipod:common:testDebugUnitTest --rerun`,
BUILD SUCCESSFUL, dash 137 tests and common 78, 0 failed (counted from the JUnit XML files of that run).

- **"Byte-equal except `BasalProgram.kt`" (section 2, KUSI_BACKPORTS.md round 2 notes) was wrong.** Confirmed by
  comparing the blobs of the 15 files in dcd7c822da and 4.0.0: `strings.xml` (common) and `DashOverviewViewModel.kt`
  differ too. They apply with a 1-line offset (`git apply --check -v`, exit 0), so the conclusion stands. Both texts
  now name all 4 differing files.
- **Provenance of d396447f84.** Confirmed: its author is the owner, not Milos Kozak, and it also holds the kusi test
  and the docs, while the round 1 upstream commits keep the upstream author and keep kusi tests separate. The
  reviewer's note that "a rebase still drops it" holds for the two upstream files (they merge as no-ops), not for the
  commit: its whole patch-id (3a9ae17f...) differs from upstream's (ab1a9966...), so git does not skip it. The history
  was not rewritten: changing only the author would credit the kusi test and docs to the upstream author, and a split
  changes the hashes the docs and the round 2 report refer to. Section 1 "Provenance" and the KUSI_PATCHES.md track
  section now state this and describe the split the owner can do before merging.
