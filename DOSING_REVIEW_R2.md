# Dosing review, round 2: track loop-timing (kusi on AAPS 4.0.0 + AutoISF 3.2.1)

Sections (1) and (3) each belong to one `DOSING:` commit on branch `kusi/4.0.0-r2-loop-timing` (base
`integration/kusi-4.0.0-r1`). The two commits are independent of each other: each one can be merged or reverted
alone. Section (2) changes no code; it lists the remaining cadence differences for the owner. Nothing here is
installed or merged before the owner approves it.

Each section says: what, why, effect on dose and timing with numbers, how to revert, and which test failed before
and passes after.


## (1) Loop trigger: the SMB interval counted as SmbIntervalGate counts it

Commit subject: `DOSING: loop trigger counts the SMB interval with the gate's 6 s tolerance`

**What.** `PostCalculationRunner.isLoopRunDue` (`workflow/.../PostCalculationRunner.kt`, the community port's loop
trigger) decides between the normal runs whether a run is left out for the SMB interval. Its last four lines are
replaced by one call to the new `workflow/.../kusi/LoopTriggerSmbRule.waitForNextRun`, marked
`// KUSI: loop-timing`. The rule asks `SmbIntervalGate.tooSoon` (the upstream rule that the APS, `LoopPlugin` and
`CommandSMBBolus` use) both of its questions: "is an SMB refused now?" and "is it still refused just before the next
normal run could come (loop interval - 30 s)?". The run is left out only when the first is yes and the second is
no. Nothing else in the trigger changes (loop interval check, the 30 s reading jitter, the 5 minute rule, SMB
disabled).

Before / after, as code (F = the moment an SMB becomes allowed, `now` = time of the trigger, W = loop interval - 30 s):

| | F | run is left out when |
| --- | --- | --- |
| before | `lastBolus + SMB interval` | `now < F < now + W` |
| after | `lastBolus + SMB interval - 6 s` (`SmbIntervalGate`) | `now < F < now + W` |

**Why.** The owner requires that the loop can run on every 1 minute Libre reading as on the installed 3.4 build.
Round 1 (`REPLAY_RESULTS.md` section 4, `LoopCadenceTableTest`) found that the trigger counted the SMB interval
without the 6 s tolerance of `SmbIntervalGate`: with loop interval 1, a bolus recorded 1 to 6 s after the trigger of
a run made the trigger drop the next run although an SMB was allowed in it. Its KDoc says such a run "could not
deliver an SMB (`LoopPlugin` and `CommandSMBBolus` ask the same question)"; they did not. Now they do, by
construction: the trigger has no SMB interval formula of its own any more.

**Effect on timing, loop interval 1** (the owner's setting for parity). Simulation with the real trigger: a reading
every minute, the trigger 20 s after it, SMB delivered in every run that allows one, recorded `d` s after the
trigger of its run; minutes 0 to 12 (13 readings). S = run in which an SMB is allowed, R = run in which none is,
x = no run although an SMB was allowed, - = no run, none allowed.

| SMB interval | d | port before | port after | 3.4.2.6 | S before / after / 3.4 | runs before / after / 3.4 |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 0 | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 / 13 | 13 / 13 / 13 |
| 1 | 1 to 5 | `S x S x S x S x S x S x S` | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 7 / 13 / 13 | 7 / 13 / 13 |
| 1 | 6 | `S x S x S x S x S x S x S` | `S S S S S S S S S S S S S` | `S R S R S R S R S R S R S` | 7 / 13 / 7 | 7 / 13 / 13 |
| 1 | 7 to 29 | `S - S - S - S - S - S - S` | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 7 / 7 | 7 / 7 / 13 |
| 1 | 30 to 35 | `S R S R S R S R S R S R S` | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 7 / 7 | 13 / 7 / 13 |
| 1 | 36 | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | 7 / 7 / 7 | 13 / 13 / 13 |
| 2 | 1 to 5 | `S R x S R x S R x S R x S` | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | 5 / 7 / 7 | 9 / 13 / 13 |
| 2 | 6 | `S R x S R x S R x S R x S` | `S R S R S R S R S R S R S` | `S R R S R R S R R S R R S` | 5 / 7 / 5 | 9 / 13 / 13 |
| 2 | 7 to 29 | `S R - S R - S R - S R - S` | `S R - S R - S R - S R - S` | `S R R S R R S R R S R R S` | 5 / 5 / 5 | 9 / 9 / 13 |
| 2 | 30 to 35 | `S R R S R R S R R S R R S` | `S R - S R - S R - S R - S` | `S R R S R R S R R S R R S` | 5 / 5 / 5 | 13 / 9 / 13 |
| 3 | 1 to 5 | `S R R x S R R x S R R x S` | `S R R S R R S R R S R R S` | `S R R S R R S R R S R R S` | 4 / 5 / 5 | 10 / 13 / 13 |
| 3 | 6 | `S R R x S R R x S R R x S` | `S R R S R R S R R S R R S` | `S R R R S R R R S R R R S` | 4 / 5 / 4 | 10 / 13 / 13 |
| 3 | 7 to 29 | `S R R - S R R - S R R - S` | `S R R - S R R - S R R - S` | `S R R R S R R R S R R R S` | 4 / 4 / 4 | 10 / 10 / 13 |
| 3 | 30 to 35 | `S R R R S R R R S R R R S` | `S R R - S R R - S R R - S` | `S R R R S R R R S R R R S` | 4 / 4 / 4 | 13 / 10 / 13 |

(d = 0 and d = 36 are unchanged for SMB interval 2 and 3 too; full sweep: `loop-cadence-bolus-delay` table,
`REPLAY_RESULTS.md` section 4.)

The same with a single bolus (table `loop-cadence`, loop interval 1):

| case | port before | port after | 3.4.2.6 |
| --- | --- | --- | --- |
| SMB interval 1, one SMB by the run at minute 0, recorded 3 s after it | `S x S S S S S S S S S S S` | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` |
| SMB interval 3, same | `S R R x S S S S S S S S S` | `S R R S S S S S S S S S S` | `S R R S S S S S S S S S S` |
| SMB interval 1, manual bolus at 0:23 (3 s after the run at 0:20) | `S x S S S S S S S S S S S` | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` |
| SMB interval 1, manual bolus at 0:55 (35 s after the run) | `S R S S S S S S S S S S S` | `S - S S S S S S S S S S S` | `S R S S S S S S S S S S S` |
| SMB interval 3, manual bolus at 0:55 | `S R R R S S S S S S S S S` | `S R R - S S S S S S S S S` | `S R R R S S S S S S S S S` |
| SMB interval 1 or 3, manual bolus at 0:56 (36 s after) | unchanged (`S R S ...` / `S R R R S ...`) | unchanged | same as port |

What this means:

1. **The lower edge (the reason for the change).** A bolus recorded 1 to 6 s after the trigger of a run no longer
   costs the next SMB-capable run. In these simulations the port now has as many SMB-capable runs as 3.4 for every
   delay from 0 to 5 s (before: 7 instead of 13 with SMB interval 1 and an SMB in every possible run, 5 instead of 7
   with interval 2, 4 instead of 5 with interval 3). The next SMB can come at the next reading instead of the one
   after, about 60 s earlier. After the change no delay leaves out a run in which `SmbIntervalGate` allows an SMB
   (column "x" is 0 in every loop interval 1 row; `LoopTriggerSmbGateAgreementTest` proves it for every second).
2. **The tie at exactly 6 s.** `SmbIntervalGate` allows an SMB when the last bolus is exactly SMB interval - 6 s old
   (`>=`), the 3.4 build only when it is older (`>`). With whole seconds in the simulation, d = 6 s shows this as
   13 SMB-capable runs in the port against 7 in 3.4. In real time the boundary is the same to within 1 ms; it is
   the gate's rule (upstream, unchanged), already listed in round 1 (`REPLAY_RESULTS.md` section 5, "last bolus
   exactly SMB interval - 6 s ago").
3. **The upper edge moved by the same 6 s (a cost, not a gain).** The skip window is measured from the moment the
   gate opens, so it now ends 36 s instead of 30 s after the bolus record, relative to the next trigger. A bolus
   recorded 30 to 35 s after the trigger of a run now leaves out the next run too. In such a run no SMB is allowed
   (the gate opens 24 to 29 s after it), so it could only set or change a temp basal; that decision comes with the
   next reading, about 60 s later. Count with an SMB in every possible run: 7 instead of 13 runs (interval 1), 9
   instead of 13 (2), 10 instead of 13 (3), SMB-capable runs unchanged. 3.4 ran there. Keeping the old upper edge
   would need a second, different "SMB free" time inside the trigger, which is what this change removes; it is an
   owner option, see "Not changed" below.
4. **Everything else at loop interval 1 is unchanged**: delays 0 s, 7 to 29 s, 36 s and more, and every row with
   SMB disabled (the SMB rule is not asked then).

**Effect on timing, loop interval 2 to 4.** The same rule applies between the normal runs, with W = loop
interval - 30 s (90 s at interval 2). Examples (loop interval 2, table `loop-cadence`):

| case | port before | port after | 3.4.2.6 |
| --- | --- | --- | --- |
| SMB interval 2, SMB in every possible run, recorded 3 s after | `S - x S - x S - x S - x S` (5 S) | `S - S - S - S - S - S - S` (7 S) | `S R S R S R S R S R S R S` (7 S) |
| SMB interval 3, same | `S - - x S - - x S - - x S` (4 S) | `S - - S - - S - - S - - S` (5 S) | `S R R S R R S R R S R R S` (5 S) |
| SMB interval 3, recorded 10 s after | `S - - - S - - - S - - - S` | unchanged | `S R R R S R R R S R R R S` |
| SMB interval 3, one SMB at minute 0 | `S - - S x S x S x S x S x` | unchanged | `S R R S S S S S S S S S S` |
| SMB interval 3, manual bolus at 0:55 | `S - R - S x S x S x S x S` (7 runs) | `S - - - S x S x S x S x S` (6 runs) | `S R R R S S S S S S S S S` |

The x that stay at loop interval 2 come from the loop interval itself (a reading 1 min after a run never runs), as
designed for that setting.

**Effect on timing, loop interval 5 (the default) and above: none.** A reading at least 4.5 min after the last run
always runs and an earlier one never does; the SMB part of the trigger is not reached at all
(`sinceLastRun >= 5 min - 30 s` returns first). All five loop interval 5 rows of `LoopCadenceTableTest` are
identical before and after:

| case (loop interval 5) | port before and after | 3.4.2.6 |
| --- | --- | --- |
| SMB interval 1, one SMB at minute 0 | `S x x x x S x x x x S x x` | `S S S S S S S S S S S S S` |
| SMB interval 3, one SMB at minute 0 | `S - - x x S x x x x S x x` | `S R R S S S S S S S S S S` |
| SMB interval 3, SMB in every possible run, recorded 10 s after | `S - - - x S - - - x S - -` | `S R R R S R R R S R R R S` |
| SMB interval 1, manual bolus at 0:30 | `S - x x x S x x x x S x x` | `S R S S S S S S S S S S S` |
| SMB interval 3, manual bolus at 0:30 | `S - - - x S x x x x S x x` | `S R R R S S S S S S S S S` |

`LoopTriggerSmbGateAgreementTest` "loop interval 5 - the SMB interval decides nothing" checks it for SMB interval
1, 2, 3, every offset 0 to 70 s and readings 1 to 5 min after the last run; it passed before the change too.

**Effect on dose.** The trigger only decides whether the loop runs at a reading; it computes no amount. With loop
interval 1 to 4 and SMB on, the change lets the loop run in readings in which an SMB is allowed and which it used to
skip (lower edge), and skips readings in which no SMB is allowed and which it used to run (upper edge). An SMB that
now comes one reading earlier is computed by determine_basal with the IOB of that moment, limited as before by
maxSMBBasalMinutes / maxUAMSMBBasalMinutes, max IOB, the SMB delivery ratio and the `SmbIntervalGate` checks in
`LoopPlugin` and the queue; the next run sees it in IOB. So the insulin of a rise is delivered in the same steps as
3.4 delivers it, not more per step; in the "SMB in every possible run" rows above (interval 1, d = 1 to 5 s) there
are up to 13 instead of 7 SMB opportunities in 13 minutes, the same as 3.4. A skipped temp-basal-only run
(upper edge) moves a temp basal change, up or down, by one reading (about 60 s) later.

How often each window is hit on the phone depends on the time from the trigger to the bolus record (Omnipod DASH:
the driver's bolus entry, after determine_basal and the temp basal command of the same run). It was not measured;
the 3.4 logs on the phone (`/sdcard/Documents/aapsLogs`) would show it ("Calculation for" line of the trigger
against the bolus record of the same run). Needs the device; not done.

**Not changed (owner options).** (a) Keep the old upper edge: leave a run out only when the gate refuses an SMB
now (`now < F_gate`) and the full interval ends within W (`F_full < now + W`, `F_full = F_gate + 6 s`); at loop
interval 1 that is a bolus recorded 7 to 29 s after the trigger. It keeps all of the gain and none of the cost
above, but puts two "SMB free" times into one rule again. (b) Turn the SMB skip off for loop interval 1: with
readings about 60 s apart the skip never makes a later run come earlier there (the next reading passes the trigger
either way, 60 s >= 30 s), so every skipped run is a lost temp-basal-only run. Numbers for (b): the "-" runs in
the tables above; at reading jitter (where the skip can also help) see the analysis commit of this track,
`REPLAY_RESULTS.md` section 4b. Neither is done here.

**How to revert.** `git revert` this commit. Or by hand: in `isLoopRunDue` replace the `// KUSI: loop-timing` return
with the four old lines (`val smbInterval = ...; val now = dateUtil.now(); val smbFreeAt = lastBolusTime +
smbInterval; if (smbFreeAt <= now) return true; return smbFreeAt >= now + loopInterval - READING_JITTER`) and delete
`LoopTriggerSmbRule.kt`; then `LoopTriggerSmbGateAgreementTest` and `LoopCadenceTableTest` fail, as intended.

**Tests.** Failed before the change, pass after (run on the parent commit with only the tests applied, then with
the change; logs in the track report):
- `workflow/src/androidHostTest/.../kusi/LoopTriggerSmbGateAgreementTest.kt`: through the real
  `PostCalculationRunner`, SMB interval 1, 2, 3, every offset 0 to 70 s (bolus that many seconds short of the full
  interval), loop interval 1 and 2: never a run left out in which the gate allows an SMB, and left out exactly when
  the gate refuses now and opens within W. Before the change it failed at offsets 1 to 6 s (run left out although
  allowed) and 30 to 35 s, for every SMB interval and both loop intervals. A second test pins the left-out offsets
  at loop interval 1 to 7..35 for every SMB interval (before: 1..29). Loop interval 5 test and the rule's own test
  passed before and after.
- `kusi/replay/.../LoopCadenceTableTest.kt` (both tests): new expected patterns above; before the change 13 rows of
  the first table and 24 delay rows of the sweep differed, exactly the rows marked as changed above.
- Unchanged and passing: `PostCalculationRunnerTest` (all 20), all of `:workflow` (74 tests) and `:kusi:replay` (21).


## (2) Remaining cadence differences against 3.4 at reading jitter (analysis, no code change)

Measured by `LoopJitterCadenceTest` (test-only commit, real `PostCalculationRunner` with fix (1) against the 3.4.2.6
`InvokeLoopWorker` rule, loop interval 1); full table and the list with numbers in `REPLAY_RESULTS.md` section 4b.
In short: the port leaves out more readings than 3.4 (up to 30 of 61 per hour with readings 50 to 70 s apart or
arriving late, and every reading less than 30 s after a looped one), all of them runs in which no SMB is allowed;
it never left out a reading in which an SMB was allowed (x = 0 in all 91 rows). When database changes that are not
readings come between readings, the port loops a left-out reading later with an SMB allowed and has up to a third
more SMB-capable runs than 3.4 (41 against 31 per hour at SMB interval 1). Gaps of 6 to 12 min, backfill, readings
less than 5 s apart and a reading during a running calculation behave the same in both. Nothing of this is changed;
the owner decides (see the options in (1) and the track report).


## (3) SMB triangle: the SMB state of a run is cleared at its start (display only)

Commit subject: `DOSING: clear the SMB state at the start of an AutoISF run (display only)`

**What.** `DetermineBasalAutoISF.determine_basal` sets `lastSmbOn = null` and `lastSmbOffReason = null` as its
first statements (marked `// KUSI: smb-triangle`). Before, both were only written at the SMB decision (line
"AutoISF fork: the SMB decision of this run"), so a run that returned earlier left the previous run's values: the
CGM data checks (BG old, flat, noisy, 38) and the two `abortNonFinite` returns (eventualBG or minGuardBG not
finite).

**Why.** `OpenAPSAutoISFPlugin` copies both into `AutoIsfFactors.smbOn` / `smbOffReason` of every result, and the
overview's SMB triangle (`OverviewDisplayRules.smbBlocked`, `MainViewModel`) draws "allowed" from it. After an
aborted run the triangle showed the previous run's "allowed", although the aborted run gives no SMB. The CGM
data check returns were already caught in the display rule (`stoppedEarly`), the abort was not: it has an eventual
BG, so it is not "stopped early" and its result is stored.

**Effect on dose: none.** Nothing that computes or delivers insulin reads `lastSmbOn`, `lastSmbOffReason`,
`AutoIsfFactors.smbOn` or `smbOffReason` (readers: the plugin line that copies them, `MainViewModel` and
`OverviewDisplayRules`). `determine_basal` never reads them either; the result object it returns does not contain
them (`autoIsf` is set by the plugin afterwards). Proof: `DetermineBasalAutoIsfGoldenTest` records, for 107 inputs
(BG 70 to 260 x delta -6 to +8 x IOB 0 to 2.5 with SMB allowed, plus high temp, SMB not allowed, a bolus a minute
ago, a temp target, carbs, flat BGs, BG 38, BG 15 min old, the non-finite abort with and without a high temp,
AutoISF mode), the SMB units, temp basal rate and duration, eventual BG, insulinReq, carbsReq and a SHA-256 of the
whole serialized result. The lines were recorded on the code before this commit (separate test-only commit) and
are identical after it, both when the cases run one after the other on one instance and each on a new one.

**Effect on display and records.** After a run that ends before the SMB decision, `smbOn` is null instead of the
previous run's value: the triangle shows "paused" (SMB not given now) instead of a stale "allowed" or a stale
"disabled" with the old reason; the stored APS result of an aborted run (and its JSON in the device status) carries
`smbOn` null. Runs that reach the SMB decision are unchanged.

**How to revert.** `git revert` this commit, or delete the two assignments under `// KUSI: smb-triangle` at the
start of `determine_basal`. Then the new SMB state test fails, the golden test stays green.

**Tests.** `DetermineBasalAutoIsfGoldenTest`: "a run that ends before the SMB decision leaves no SMB state of the
run before" failed before this change for all 8 pairs (an SMB-allowed or SMB-disabled run, then the abort with and
without high temp, flat BGs with and without high temp, BG 38, BG 15 min old: `lastSmbOn` stayed true or false
with the old reason) and passes after; "a run that reaches the SMB decision sets the SMB state" and the golden test
pass before and after. All 367 tests of `:plugins:aps` pass.

