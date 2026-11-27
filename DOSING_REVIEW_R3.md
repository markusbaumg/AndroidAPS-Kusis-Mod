# Dosing review, round 3: track every-reading (kusi on AAPS 4.0.0 + AutoISF 3.2.1)

Section (1) belongs to one `DOSING:` commit on branch `kusi/4.0.0-r3-every-reading` (base
`integration/kusi-4.0.0-r2`). It is a loop timing change the owner asked for. Nothing here is installed, pushed or
merged before the owner approves it.

The section says: what, why, effect on dose and timing with numbers, cost, how to revert, and which test failed
before and passes after.


## (1) Loop interval 1: a loop run on every reading (no SMB rule in the trigger)

Commit subject: `DOSING: loop interval 1 runs the loop on every reading (no SMB skip in the trigger)`.

**What.** `PostCalculationRunner.isLoopRunDue` (`workflow/src/commonMain/kotlin/app/aaps/workflow/PostCalculationRunner.kt`,
the community port's loop trigger) gets one more early return, marked `// KUSI: every-reading`, right after the
reading rule:

```kotlin
if (sinceLastRun < loopInterval - READING_JITTER) return false
// KUSI: every-reading. ...
if (LoopTriggerSmbRule.runsOnEveryReading(loopInterval)) return true
```

`runsOnEveryReading` is new in the kusi file `workflow/.../kusi/LoopTriggerSmbRule.kt` and is true for a loop
interval of 1 minute only. So at loop interval 1 the trigger is: **a new reading that is at least 30 s newer than
the last looped reading runs the loop.** It no longer reads the last bolus or the SMB setting. The lines below the
hook (the 5 minute rule, the SMB switch, `LoopTriggerSmbRule.waitForNextRun` of round 2) are untouched and decide
loop interval 2 to 10 as before.

**Why.** The owner requires a run on every 1 minute reading, as the installed 3.4 build does
(`InvokeLoopWorker`: every new reading runs the loop; measured on 7 days of the owner's logs: a run on 99.96 % of
the readings). The round 2 trigger left a reading out when `SmbIntervalGate` refused an SMB at the trigger's
moment and would open within 30 s (a bolus recorded 7 to 35 s after the trigger of the run before). Replayed on
the owner's real timing (track r2-real-replay; numbers as given to this track, not rerun here and no phone data
read) that left 97.8 % of today's runs; without the SMB rule it is 100 % of the runs and of the SMBs. A left-out
reading had no loop decision at all: no temp basal update, no prediction, and when the gate opened between the
trigger and the APS, the SMB came one reading later.

**What does not change: how soon after a bolus an SMB can go out.** The trigger starts a loop run and gives it
nothing about the bolus (`loop.invoke("Calculation for ...", true)`, the same call in every case). The SMB interval
is enforced where it was, three times, each with the clock of its own moment:

| check | code | test |
| --- | --- | --- |
| the APS | `DetermineBasalAutoISF`: `SmbIntervalGate.tooSoon` -> "Waiting ... to microbolus again", no `units` | `DetermineBasalReplayTest` (row "last bolus SMB interval - 6 s ago") |
| the loop, before the SMB is queued | `LoopPlugin.applySMBRequest` | `LoopPluginTest` "no SMB and no SMB log entry when the last bolus is 7 s short of the interval" |
| the queue, before the pump gets it | `CommandSMBBolus.execute` | `CommandSMBBolusTest` "execute rejects when the last bolus is 7 s short of the interval" |

None of these files is touched. New test `kusi/replay/.../EveryReadingSmbGateTest.kt` puts the real trigger in
front of the worst loop there could be (an SMB asked for in every run, checked only by the real `CommandSMBBolus`,
in front of a mocked pump): for SMB interval 1, 2, 3, every second of the offset 0 to 70 s and a loop that decides
0, 2, 5, 10 or 20 s after the trigger, the pump gets the SMB exactly when `SmbIntervalGate` allows it at that
moment, and never less than SMB interval - 6 s after the bolus before it.

**Effect on runs** (`REPLAY_RESULTS.md` sections 4 and 4b, measured by `LoopCadenceTableTest` and
`LoopJitterCadenceTest` with the real `PostCalculationRunner`):

| loop interval 1 | round 2 | round 3 | 3.4.2.6 |
| --- | --- | --- | --- |
| readings every 60 s, SMB interval 1, an SMB in every possible run, bolus recorded 0 to 6 s after the trigger | `S S S S S S S` | `S S S S S S S` | `S S S S S S S` (6 s: `S R S R S R S`, the 1 ms tie) |
| same, bolus recorded 7 to 35 s after the trigger | `S - S - S - S` | `S R S R S R S` | `S R S R S R S` |
| same, 36 s and more | `S R S R S R S` | `S R S R S R S` | `S R S R S R S` |
| 60 min, readings 50 to 70 s apart (random), SMB 1 min, bolus +3.5 s: runs / SMB-capable runs / longest gap | 44 / 44 / 122 s | 61 / 44 / 70 s | 61 / 44 / 70 s |
| 60 min, readings arriving 0 to 20 s late, SMB 1 min, bolus +10.5 s | 34 / 34 / 132 s | 61 / 34 / 72 s | 61 / 34 / 72 s |
| 60 min, a database change that is not a reading 25 s after each reading, SMB 1 min, bolus +20.5 s | 61 / 41 / 85 s | 61 / 31 / 65 s | 61 / 31 / 65 s |

(S = run in which the gate allows an SMB at the trigger, R = run in which it refuses, - = no run.)

- Of the 91 rows of the jitter table, 77 are now equal to 3.4 in runs, SMB-capable runs and longest gap (round 2:
  29).
- The round 2 finding "with database changes between readings the port has up to a third more SMB-capable runs
  than 3.4" (41 against 31 per hour) is gone: a reading is looped by its own calculation, so no later calculation
  picks it up with the gate open. Port runs from a calculation that no reading started: 0 in all 91 rows (round 2:
  8 to 20 per hour in 9 rows).
- The 14 rows that still differ have two readings less than 30 s apart, see "Not changed" below.

**Effect on SMB timing against round 2** (honest version of "no SMB earlier than before"):

1. Decided at the trigger's moment, nothing moves: round 2 only left out runs in which the gate refuses, so the
   runs in which an SMB is allowed are the same set. `EveryReadingSmbGateTest` "30 readings": with the loop
   deciding at the trigger's moment the pump gets the same boluses at the same times with the round 2 and the
   round 3 trigger, in all 96 such cases (SMB interval 1 to 3, four reading patterns, bolus recorded 0 to 40 s
   after the pump got it).
2. The APS decides after the trigger (invoke mutex, running mode check, wait for an empty queue). When the gate
   opens in between, round 3 delivers the SMB in that run; round 2 had left the run out and delivered about one
   reading (60 s) later. That is the "limit" round 2 documented (offsets 7 to 6 + d s for an APS d s late) and it
   is the reason for the missing SMBs in the real-timing replay. In the same test, with the loop 1 to 10 s after
   the trigger, 77 of 384 cases have such an SMB. It is never less than SMB interval - 6 s after the bolus before
   it, its size is computed by the same run from the IOB that includes that bolus, and all limits apply as before
   (max SMB minutes 240, max IOB 7, iobTH 80 %, delivery ratio 0.2). 3.4 delivers that SMB at the same reading.
3. For readings at least 30 s apart, round 3 never delivers fewer SMBs than round 2, and in no case does an SMB
   come before the gate opens (same test; its four reading patterns have gaps of 50 to 70 s, like the owner's 7
   days with a smallest gap of 56.2 s).
4. With two readings less than 30 s apart, round 3 can deliver an SMB later than round 2 and than 3.4, so fewer
   SMBs per hour. Reading A comes with the gate still closed, reading B 8 s later with the gate open. Round 2
   left A out and looped B (SMB). Round 3 loops A (gate refuses), the 30 s rule then blocks B, and the SMB waits
   for the next reading, about 52 s. 3.4 loops both. Measured, SMB-capable runs per hour (`LoopJitterCadenceTest`,
   `REPLAY_RESULTS.md` 4b, rows "pair-8s" and "early-extra-10s"):

   | readings | SMB interval, bolus recorded | round 2 | round 3 | 3.4 |
   | --- | --- | --- | --- | --- |
   | pair-8s | 1 min, +10.5 s | 35 | 31 | 35 |
   | pair-8s | 1 min, +20.5 s | 35 | 31 | 35 |
   | pair-8s | 3 min, +20.5 s | 18 | 16 | 18 |
   | early-extra-10s | 1 min, +3.5 s | 53 | 52 | 53 |
   | early-extra-10s | 3 min, +3.5 s | 19 | 18 | 19 |

   That is less insulin, later; never more. It comes from the 30 s reading rule, not from the gate, and did not
   occur in the owner's 7 days. It is the argument for dropping the 30 s rule at loop interval 1 as well (owner
   decision, see "Not changed" below).

So: the smallest time between two boluses is unchanged; an SMB that round 2 pushed to the next reading comes on
the reading where the gate first allows it, as on the installed 3.4 build; only with readings less than 30 s
apart can an SMB come one reading later than in round 2.

**Effect on temp basal against round 2.** The SMB is not the only dose a run decides. The extra run (gate
refuses) is a full determine_basal run and can change the temp basal one reading, about 60 s, before round 2's
next run would have. From `DetermineBasalAutoISF` (untouched), after "Waiting ... to microbolus again":

- A zero or low temp is required (`durationReq > 0`): the SMB low temp is set (`rT.rate = smbLowTempReq`). That is
  less insulin, one reading earlier: at most the running rate x 1 min less.
- Otherwise the high temp rules apply. A running temp more than 20 % below the required rate (or with 20 min or
  less left, or none running) is replaced by the required rate for 30 min, capped at max safe basal
  (`setTempBasal`). A running temp at or above the required rate is left alone. One rule lowers: a running temp
  that would deliver at least twice the required insulin is replaced by the required rate.
- The temp basal is the one the same run would set with the gate open; the gate decides the bolus only.

So against round 2 an extra run can give more insulin: (new rate - running rate) x about 1 min, because round 2
would have set the same kind of temp on the next reading. New test `kusi/replay/.../EveryReadingTempBasalTest.kt`
runs it with the real `DetermineBasalAutoISF` (BG 160 +4, IOB 1.0, basal 1 U/h, max safe basal 3 U/h, last bolus
50 s ago, SMB interval 1):

| running temp (28 min left) | the extra run sets | insulin of that one minute against round 2 |
| --- | --- | --- |
| 0.0 U/h | 3.0 U/h for 30 min | +0.050 U |
| 1.0 U/h | 3.0 U/h for 30 min | +0.033 U |
| 1.5 U/h | 3.0 U/h for 30 min | +0.025 U |
| 2.0 U/h | 3.0 U/h for 30 min | +0.017 U |
| 2.5, 3.0, 3.5 U/h | nothing (within 20 %, or at or above the required rate) | 0 |
| 1.5 U/h, IOB 2.5 (zero temp required) | 0.0 U/h for 30 min | -0.025 U |

Bound: per extra run at most max safe basal x 1 min (max safe basal = the smallest of max basal, 3 x the highest
profile basal, 4 x the current basal; the owner's value was not read in this track). On about 32 extra runs per
day that is at most 32 x max safe basal / 60 U per day (1.6 U with 3 U/h) if every extra run went from a zero
temp to the maximum, which cannot happen run after run; the real amount is a small part of it and was not
measured. The insulin is not additional over the day in the sense of a new dose: the same temp would start one
reading later in round 2, and the next runs count it in the IOB. Max IOB, iobTH and max basal apply as before.
The installed 3.4 build makes this run on this reading and sets the same temp: more or earlier insulin than round
2 only, never than 3.4.

**Loop interval 2 to 10: unchanged.** `EveryReadingTriggerTest` "loop interval 2 to 10 - every decision is the one
of round 2": the real runner against the round 2 trigger written out again in plain arithmetic, for loop interval
2 to 10, SMB interval 1, 2, 3, SMB on and off, every second of the offset 0 to 70 s (plus 95, 96, 155, 156, 215,
216 s, both sides of the end of the skip window of loop interval 2, 3, 4) and up to 12 reading distances per loop
interval. It passes on `integration/kusi-4.0.0-r2` and after the commit. A second test gives the left-out offsets
as numbers (loop interval 2: 7 to 95 s; 3: 7 to 155 s; 4: 7 to 215 s; 5 and above: none).

**Not changed, and different from 3.4: the 30 s reading rule.** A reading less than 30 s after a looped one does
not run (`READING_JITTER`, core, kept as the task says). 3.4 runs every new reading. In the model, two readings 8
or 10 s apart every 7 minutes cost the port up to 9 SMB-capable readings per hour against 3.4 (52 against 53
SMB-capable runs, or 31 against 35), never add one; the SMB is possible again on the next reading. Round 2
happened to avoid part of that by leaving out the first of the two readings, so in these rows round 3 has fewer
SMB-capable runs than round 2 (point 4 under "Effect on SMB timing"). The owner's 7 days have no two
readings less than 56.2 s apart, so this did not occur. Owner decision whether loop interval 1 should drop the
30 s rule too.

**Cost: more APS calculations and pump commands than round 2, the same as 3.4.**

What an extra run is: the run on the reading after a bolus that round 2 left out. With SMB interval 1 that is at
most one run per bolus (the reading after it is SMB-capable and ran in round 2 too). From the numbers given to
this track: 2.2 % of the runs, about 32 of 1440 per day, which with about 196 SMBs per day is about 0.16 extra
runs per SMB. 3.4 runs on every reading, so against the installed build there is no extra run at all.

Per extra run, read from the code:

- Phone: one `loop.invoke`: constraints, one determine_basal, one APS result written to the database, device
  status build. The IOB/COB calculation of that reading ran in round 2 as well (the trigger sits at its end), so
  only the loop part is new. About 2 % more loop runs than round 2.
- Pod: at most one temp basal queue command, and no bolus (the gate refuses, that is what makes it an extra
  run). In such a run determine_basal usually is in its SMB branch, finds the gate closed ("Waiting ... to
  microbolus again") and then either asks for the SMB low temp (`rT.rate = smbLowTempReq`, 30 or 60 min, set
  directly) or goes on to the high temp rules (`setTempBasal`, which asks for nothing when the running temp is
  within 20 % and has more than 20 min left). `LoopPlugin.applyTBRRequest` sends nothing when the running temp has
  more than 5 min left, the asked duration is less than 30 min longer than what is left, and the rate differs by
  less than the pump's basal step (0.05 U/h on Dash): "let temp basal run". Otherwise it queues one
  `tempBasalAbsolute` (or `cancelTempBasal`). On Dash a new temp basal over a running one is two pod commands
  (`observeNoActiveTempBasal`: stop temp basal, then set temp basal), one when no temp is running.
- The extra run itself: at most 1 queue command = 2 pod commands.
- The run after it: the extra run can make the following run send a command round 2 did not need. Round 2: the
  run at reading R1 sets temp A, R2 is left out, the run at R3 wants A again and sends nothing ("let temp basal
  run"). Round 3: R1 sets A, the extra run at R2 sets B (2 pod commands), R3 sets A again (2 more). So one extra
  run can cost 2 queue commands = 4 pod commands. (An earlier version of this review counted only the extra run's
  own command and called 2 pod commands, about 64 per day, an upper bound. That was wrong.)
- Estimate of the upper end: 0.16 x 4 = about 0.65 extra pod commands per SMB, about 128 per day, on top of at
  least 196 bolus commands and the temp basal commands of the other 1400 runs. After the following run both
  builds have the same rate running, but with a different time left, so later renewals of a temp (5 min left,
  or asked duration 30 min longer than what is left) can fall on other readings; that shifts commands and is not
  counted. The figure is an estimate from the code, not a strict bound and not a measurement. The real number is
  lower: a temp basal the extra run sets is in many cases the one the next run (in round 2 the first to see the
  new data) would have set itself, so it is the same command a minute earlier and costs nothing extra. How many
  extra runs do send a command cannot be read from the code; it depends on how much the required rate moves from
  reading to reading. The 3.4 logs would show it (temp basal commands in runs less than SMB interval - 6 s after
  a bolus); not measured in this track.
- Pod battery and phone battery: no more than the installed 3.4 build uses today, which makes these runs
  already. Against round 2: about 2 % more loop runs and up to about 128 pod commands per day (radio traffic and
  battery only; the insulin side is under "Effect on temp basal" above).
- A run that starts while the SMB of the run before is still in the queue changes nothing new: `LoopPlugin`
  waits for an empty queue first and enacts nothing while a bolus is queued, in round 2 as in round 3.

**How to revert.** `git revert` the commit. By hand: delete the three hook lines in `isLoopRunDue` (the comment
and `if (LoopTriggerSmbRule.runsOnEveryReading(loopInterval)) return true`); `runsOnEveryReading` in the kusi file
can stay without a caller. Then `EveryReadingTriggerTest` (2 tests), `LoopTriggerSmbGateAgreementTest` (2),
`LoopCadenceTableTest` (2) and `LoopJitterCadenceTest` (2) fail, as intended; their round 2 expectations are in
the parent commit. There is no setting that brings the SMB rule back at loop interval 1.

**Tests.** Failed before the change, pass after (run on the base with the tests and the unused kusi function
applied, then with the hook):

- `workflow/src/androidHostTest/.../kusi/EveryReadingTriggerTest.kt` (new, real `PostCalculationRunner`):
  "loop interval 1 - every reading at least 30 s after the last looped one runs, whatever the last bolus" (SMB
  interval 1, 2, 3, SMB on and off, offsets as above, readings 30 s to 12 min after the last looped one) and
  "loop interval 1 - the trigger asks neither for the last bolus nor for the SMB setting" failed before. Passed
  before and after: the two loop interval 2 to 10 tests, "a reading less than 30 s after the last looped one does
  not run", the rule object's test.
- `workflow/.../kusi/LoopTriggerSmbGateAgreementTest.kt` (updated): loop interval 1 leaves out no offset (was 7 to
  35), and an APS that decides later than the trigger loses no SMB-capable run (was offsets 7 to 6 + d). Loop
  interval 2 and 5 tests as before.
- `kusi/replay/.../LoopCadenceTableTest.kt` (expectations updated by hand, then measured): loop interval 1 rows
  have no "-"; the sweep also asserts 13 runs for 13 readings and port = 3.4 for every delay but the 6 s tie.
  Rows of loop interval 2 and 5 untouched.
- `kusi/replay/.../LoopJitterCadenceTest.kt`: the production trigger now gives, row by row, the numbers round 2
  had measured for owner option (b) with a copy of the trigger (the test's rule table was only relabelled: "after"
  -> "round 2", "(b)" -> "round 3", no number changed), and the copy check passes with the new rule. The 58
  changed rows of the port-against-3.4 table were taken from the run and checked against that table.
- `kusi/replay/.../EveryReadingTempBasalTest.kt` (new, 3 tests, real `DetermineBasalAutoISF`): what a run with the
  gate closed does with the temp basal (table under "Effect on temp basal"). It describes code this track does
  not touch, so it passes before and after; it is there so the review's numbers come from a run.
- `kusi/replay/.../EveryReadingSmbGateTest.kt` (new): see above. Its two sweeps also assert a run for every
  reading, so they need the round 3 trigger; not run against the base on its own.
- Passing after the change: all of `:workflow` (81 tests) and `:kusi:replay` (30 tests).

**Not done.**

- No device, no install, no real-log replay in this track: the 97.8 % / 100 % numbers are the ones handed to the
  track. The replay harness of track r2-real-replay should be rerun on this branch before the owner decides.
- The number of extra pod commands and the insulin moved by earlier temp basals are estimates from the code and
  one modelled case, not measurements.
- The KDoc above `isLoopRunDue` (core file) still has the round 2 sentence "With a loop interval of 1 minute this
  is not a run on every new value ...". It is in the core file, so it was not rewritten; the hook comment says
  that it describes round 2, and the kusi file's KDoc has the current rule. The sentence is kusi's own round 2
  text (`KUSI_PATCHES.md`, round 2 table, "KDoc of `isLoopRunDue`, one sentence"), not upstream text, so
  rewriting it changes an already logged touch and adds no new one. Two statements that contradict each other
  sit in one function; a maintainer who believes the KDoc could bring the SMB skip back. If that happens,
  `EveryReadingTriggerTest` fails (2 tests). Proposed text, to be applied when the owner says yes: "KUSI:
  every-reading. With a loop interval of 1 minute the SMB rule is not asked: every value at least 30 s after a
  looped one runs. A value less than 30 s after a looped one never runs. With a loop interval of 2 to 4 minutes a
  value is left out when its trigger finds the SMB gate opening before the next normal run. See
  LoopTriggerSmbRule and REPLAY_RESULTS.md 4 and 4b."

