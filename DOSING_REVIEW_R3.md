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



---

# Dosing review, round 3: track limits-history (kusi on AAPS 4.0.0 + AutoISF 3.2.1)

Branch `kusi/4.0.0-r3-limits-history`, base `integration/kusi-4.0.0-r2`. Each section belongs to one commit and can
be reverted alone. Nothing here is installed or merged before the owner approves it.

Each section says: what, why, effect with numbers, how to revert, and which test failed before and passes after.


## (1) SMB minutes: upper limit 600 instead of 120

Commit subject: `DOSING: SMB minutes limit 600 as in the kusi 3.4 build (was 120)`

**What.** `core/keys/.../IntKey.kt`: `max` of `ApsMaxMinutesOfBasalToLimitSmb` (`smbmaxminutes`) and of
`ApsUamMaxMinutesOfBasalToLimitSmb` (`uamsmbmaxminutes`) is 600 instead of 120. Two literals, each marked
`KUSI: smb-minutes`. Key names, lower limit (15), default (30), the simple mode rule and all dosing code are
untouched. The kusi 3.4 build has exactly this: `("smbmaxminutes", 30, 15, 600, defaultedBySM = true, ...)` and the
same for `uamsmbmaxminutes` (commit 028e5d39c7, audit row 4).

**Why.** The owner's stored value is 240 for both keys. Round 1 found (and pinned in
`KusiSmbMinutesUnclampedTest`) that the port reads a stored value above its limit unclamped, so the dose did not
change on the update. But the settings screen did not agree with that:

- with a limit of 120 the row is a slider (105 steps), and the slider showed 120 for a stored 240
  (`SliderWithButtons` draws `value.coerceIn(min, max)`): the screen showed a number the loop did not use;
- every value set on the screen goes through `PreferenceIntState`, which stores `value.coerceIn(key.min, key.max)`.
  The first touch of either slider stored at most 120, and 240 could not be set again.

So the cap of every SMB would have been halved by a touch on a settings row, without a message. With the limit at
600 the stored 240 is an ordinary value. The row also changes its form: 15 to 600 are 585 steps, more than the 200
`PreferenceSliderWithButtons` draws a slider for, so the row shows the value ("240") and a tap opens the value
dialog, where the number is typed. The dialog refuses a value outside 15 to 600 (it stays open with the range as
error text); `PreferenceIntState` behind it clamps as before. No slider means no accidental change by a swipe.

**Effect on dose.** `determine_basal` (unchanged, the same line in the kusi 3.4 build and in the port):

    maxBolus = round(smb_max_range_extension * current_basal * minutes / 60, 1)

with `maxUAMSMBBasalMinutes` when IOB is above the insulin the carbs on board need (and above 0), with
`maxSMBBasalMinutes` otherwise. In AutoISF mode the SMB is `min(insulinReq * smb_delivery_ratio, maxBolus)`, rounded
down to the bolus step.

For the owner's basal of 0.15 U/h and `smb_max_range_extension` 1.0:

| minutes | cap per SMB (`maxBolus`) | the cap binds when insulinReq is above (delivery ratio 0.2) |
| --- | --- | --- |
| 30 (default, simple mode) | 0.1 U | 0.5 U |
| 120 (stock limit) | 0.3 U | 1.5 U |
| **240 (owner)** | **0.6 U** | **3.0 U** |
| 600 (new limit) | 1.5 U | 7.5 U |

- **240 minutes, 3.4 build: `round(1.0 * 0.15 * 240 / 60, 1)` = 0.6 U. Port: 0.6 U.** The same number; shown by
  `KusiSmbMinutesMaxBolusTest`, which runs the port's `determine_basal` with basal 0.15, bolus step 0.05, delivery
  ratio 0.2 and gets an SMB of exactly 0.6 U at 240 minutes and 0.3 U at 120, for the SMB and for the UAM minutes.
- **On the update itself nothing changes for the owner**: 240 was read as 240 before this commit too (cap 0.6 U).
  What changes is that it stays 240 when the settings screen is used. Without this commit the cap would drop to
  0.3 U (half) at the first touch of the slider.
- The cap scales with the basal rate of the current hour (`profile.current_basal`, including a profile percentage)
  and with `smb_max_range_extension`: at 0.30 U/h the 240 minutes are 1.2 U, the 600 minutes 3.0 U.
- **What the wider limit newly allows:** values of 121 to 600 can now be set on the screen. At 600 one SMB can be up
  to 1.5 U at 0.15 U/h, five times the stock maximum of 0.3 U, every minute (SMB interval 1). Nobody sets that by
  itself; the stored values are not changed by this commit. The other limits are unchanged and still apply to every
  SMB: `insulinReq * 0.2`, max IOB 7 U (insulinReq is cut to `max_iob - iob`), the iobTH rule of AutoISF for
  full-loop SMBs, and the pump's bolus limits.
- Simple mode: both keys are `defaultedBySM`, the value is 30 whatever is stored. Unchanged
  (`KusiSmbMinutesUnclampedTest`, `KusiSmbMinutesLimitTest`).
- The same two keys are used by the SMB plugin (`OpenAPSSMBPlugin`, also dynamic ISF); the limit is raised for it
  too. The owner runs AutoISF.

**Not changed, to know.** Reading is still unclamped: a stored value above 600 (only possible by editing an export
file) is read as it is, as before for values above 120. A settings sync from a paired AAPS client
(`PreferencesImpl.putRemote`) stores the number it receives without a range check as well, as in stock; the owner
has no paired client.

**Not checked.** The screen was not run on a device (no device in this track). The row and its dialog were run
under Robolectric with the limits of the real keys (`KusiSmbMinutesRowTest`).

**Tests.**

| test | before (limit 120) | after |
| --- | --- | --- |
| `:core:keys` `KusiSmbMinutesLimitTest` (3) | 2 fail | pass |
| `:core:ui` `KusiSmbMinutesSettingsScreenTest` (4): 240 stored as 240, 600 accepted, 601 stored as 600, 14 stored as 15, stored 240 shown as 240 and nothing written on opening | 3 fail | pass |
| `:core:ui` `KusiSmbMinutesRowTest` (7, Robolectric, the row as the screen draws it): stored 240 shown as 240 with no slider, typing 240 and 600 accepted, typing 601 and 14 refused, for both keys | not run before (with 120 the row is a slider: the typing tests cannot pass) | pass |
| `:implementation` `KusiSmbMinutesUnclampedTest` (6): stored 240 read as 240 (typed and as text of an export), simple mode 30 | 1 fails (the limit pin, 120 -> 600) | pass |
| `:plugins:aps` `KusiSmbMinutesMaxBolusTest` (6): 0.6 U at 240, 0.3 U at 120, at most 1.5 U at 600 | pass (does not depend on the limit: it shows the numbers) | pass |

**Revert.** `git revert` the commit, or set the two literals back to 120. A stored 240 is then read as 240 again
until a slider is touched (the state of round 1 and 2). `KusiSmbMinutesRowTest` and the changed tests have to be
reverted with it (same commit).


## (2) History cleanup: records still in force are never deleted

Commit subject: `DOSING: history cleanup keeps the records still in force (profile, running mode, temp target)`

No dosing formula, limit or timing changes. It is listed here because the rows concerned are loop inputs: the
profile of a past moment (IOB of temporary basals, TDD), the running mode and the temporary target. The commit only
ever keeps rows that stock deletes; it never deletes a row stock keeps. It is the precondition for section (3),
which makes the history short: the first hole of the table (effective profile switch) needs a profile unchanged for
longer than the kept history, which is rare with six months and normal with 16 days.

*Corrected after review (27 Nov 2026).* The first version of this section said that a "loop disabled" older than the
cutoff is deleted and the loop would run again, and that a temporary profile switch in force is deleted. Both were
wrong; see "What is not a hole" below. The code is unchanged, the text and two tests were corrected.

**What.** `AppRepository.cleanupDatabase` (`database/impl`) deletes rows with `timestamp < than`. For four tables
the time to delete before now comes from the new `database/impl/.../kusi/KusiCleanupProtection`, at four call sites
marked `// KUSI: history-protection` (plus one line that reads the clock). The stock conditions around them are
unchanged.

| table | stock AAPS 4.0.0 (cited from `cleanupDatabase`) | hole | kusi: delete before the earliest of the cutoff and the start of ... |
| --- | --- | --- | --- |
| effective profile switch | `if (...getEffectiveProfileSwitchDataFromTime(than + 1).any { it.originalDuration == 0L }) deleteOlderThan(than)`: all rows stay until a permanent one starts after the cutoff | then the one that was in force from the cutoff until that newer one goes too: no profile for that stretch. **The real hole with a short history.** | the one in force at the cutoff |
| profile switch | `if (...getProfileSwitchDataFromTime(than + 1).any { it.duration == 0L }) deleteOlderThan(than)` | only when the permanent one after the cutoff is dated in the future: it is not in force yet, and the ones in force now (permanent, or a temporary one over it) are deleted | the permanent and the temporary one running now, and those at the cutoff |
| running mode | `if (...getRunningModeDataFromTime(than + 1).any { it.duration == 0L }) deleteOlderThan(than)` | the same, only with a permanent mode dated in the future: the mode in force now is deleted, no row is left for now and the app falls back to its default, "loop disabled" (`RM.DEFAULT_MODE`, `PersistenceLayerImpl.getRunningModeActiveAt`): the loop stops, it does not start | the permanent and the temporary one running now, and those at the cutoff |
| temporary target | `deleteOlderThan(than)`, no condition | one still running that started before the cutoff is deleted (a scene without an end stores `Long.MAX_VALUE`, `SceneExecutor`); the target falls back to the profile target | the oldest one still running now |

**What is not a hole (stock is right there).** The app reads, of the permanent and the temporary row, the one that
started later (`AppRepository.getProfileSwitchActiveAt` and `getRunningModeActiveAt`). Stock deletes only when a
permanent row starts after the cutoff. When that row is in force (not dated in the future) it started later than
every row older than the cutoff, so it already is what the app reads, before and after the cleanup; deleting an older
temporary row, also an open-ended one, changes nothing. In particular:

- A loop disabled by the user is a permanent row: `MasterActionExecutorImpl` calls `handleRunningModeChange`
  for `DISABLED_LOOP` without a duration (default 0) and `LoopPlugin` stores `T.mins(0)`. It is covered by the stock
  rule like any permanent mode. Open-ended temporary rows are only the modes forced by a constraint (`LoopPlugin`,
  `duration = Long.MAX_VALUE`) and "suspended by pump" (`Int.MAX_VALUE` minutes).
- **No stock cleanup can turn a disabled loop back on**, at any history length. Where stock loses the row in force
  (future-dated case), the result is "loop disabled".
- In these cases the kusi rule still keeps the old temporary row (it is "running" by its duration). That is a kept
  row without effect, shown by the two tests named "stock - a permanent ... inside the 14 days".

A permanent row dated in the future is not something the app's screens create in normal use; it needs a wrong phone
clock at the time of the entry or a record synced from another device. For the profile switch and the running mode
the kusi rule is therefore a guard for a rare case, not a fix of something the owner would meet.

The kusi 3.4 build had this rule for the effective profile switch (in force at the cutoff), the profile switch and
the running mode (in force now); commit 94e5736dbe, audit row 8. The temporary target and "at the cutoff" for
profile switch and running mode are new here.

**Why it matters for dosing.** `ProfileFunctionImpl.getProfile(time)` reads the effective profile switch in force
at `time` and returns null when there is none. `IobCobCalculatorPlugin` then leaves the record out:
`val profile = profileFunction.getProfile(t.timestamp) ?: continue` for every temporary basal in the DIA window
(`calculateIobToTimeFromTempBasalsIncludingConvertedExtended`, `getCalculationToTimeTempBasals`). So after a
cleanup that deleted the profile of "before the last profile switch", the basal IOB of all temporary basals that
started before that switch is missing until they are older than DIA: IOB too low after high temps (more insulin
than intended), too high after zero temps. `TddCalculatorImpl.sumInterval` returns null for a day with such a stretch
(`allowMissingData = false`), so the 7 day TDD of dynamic ISF is missing (the SMB plugin; the AutoISF plugin the
owner runs does not use the TDD).

When it happens: the previous effective profile switch is older than the kept history, a new permanent one is made
(a profile switch, also with a percentage or time shift), and the daily cleanup runs
while temporary basals from before the switch are still inside DIA (6 h for the owner), or within the 8 days the
TDD looks back. With six months of history that needs a profile unchanged for six months; with the 14 days of the
3.4 build or the 16 days of section (3) it needs one unchanged for about two weeks, which is the normal case. The
profile cache of `ProfileFunctionImpl` hides it for times already looked up, until the cache is cleared or the app
restarts.

**Effect, numbers.** Rows kept in addition: at most one effective profile switch, and the few profile switches,
running modes and temporary targets between the oldest protected start and the cutoff. No effect on any other
table. For the owner today, with nothing in force older than the cutoff apart from what stock already keeps: no row
more, no dose different. The difference appears only in the situations of the table, and there the loop gets the
input it had before the cleanup ran. The one the owner would really meet is the effective profile switch: a profile
switch after more than 16 days without one, then the daily cleanup.

`cleanupDatabase` has three callers: the daily automatic pass (`PeriodicMaintenance`), the "cleanup" button of the
maintenance screen (93 days, fixed) and the full-sync cleanup of the NSClient screen. All three get the protection.

**Checked and left as it is.**

- Boluses, temporary basals, extended boluses, carbs, glucose values, APS results, steps and heart rate have no
  "in force" form that outlives a short history: a temporary basal lasts at most hours, the others are points in
  time. Their lookbacks are listed in section (3).
- The "in force now" queries use the phone's clock (`Clock.System`), as the device status rule of the same function
  does. With a clock that jumped forward a temporary record can look expired; the clock-jump limit of
  `PeriodicMaintenance` (the cutoff moves at most 2 days per pass) still applies, and the "at the cutoff" queries
  do not depend on the clock.
- Not covered: a therapy event without an end (a scene without a duration stores one with `Long.MAX_VALUE`,
  `SceneExecutor`). It is deleted after the kept days like any therapy event. Whether the scene banner or the end of
  the scene needs that row was not traced. Only relevant for a scene without an end that runs longer than the
  history (16 days).
- Invalidated rows are not protected (the queries ask for `isValid = 1`); they are not in force.

**Tests.**

| test | before | after |
| --- | --- | --- |
| `:database:impl` jvmTest `KusiCleanupProtectionDbTest` (12, real SQLite file, through `AppRepository.cleanupDatabase` with a 14 day cutoff). Profile switch and running mode are asserted through `AppRepository.getProfileSwitchActiveAt` / `getRunningModeActiveAt` (what the app reads). Fail on stock: every time inside the window keeps its profile; with a permanent row dated in the future the 40 day old profile switch, the temporary profile switch over it, the permanent running mode and an open-ended forced mode stay in force; a temporary target without an end survives. Pass on stock too: the four in-force-and-nothing-newer cases and expired targets, and the two cases "permanent row inside the 14 days, older temporary one" where the row read is the same before and after | 6 fail, 6 pass (run with the four hooks taken out) | 12 pass |
| `:database:impl` `KusiCleanupProtectionTest` (6, androidHostTest, queries mocked): the rule alone, and that the result is never later than the cutoff | new | pass |

`jvmTest` of `:database:impl` is the only place where the cleanup SQL runs against a real SQLite (the module's own
comment calls them "desktop tests"; they are plain JVM unit tests of this one module, no desktop app is built).

**Revert.** `git revert` the commit: the four call sites go back to `deleteOlderThan(than)`. Do not revert it while
section (3) is in and the history is set below six months.



## (3) Database history: setting "keep history" (default 186 days = stock), and the owner's 3.4 value carried over

Commit subject: `History: kusi setting for the days the daily cleanup keeps, 3.4 value carried over`

Not a dosing change by itself: with the setting untouched the cleanup is the stock one, to the millisecond
(`PeriodicMaintenanceTest`, stock and unchanged, passes). It is reviewed here because the migration makes the
owner's short history effective on the update, and history is loop input. Needs section (2).

**What.**

- New setting `kusi_history_keep_days` (`core/keys/.../kusi/KusiHistoryKeys.kt`): default 186, limits **16** to 186,
  unit days, default in simple mode. Shown in Maintenance settings after "logs amount" (title "Keep history (kusi)",
  English text only), exported with the settings.
- `PeriodicMaintenance` (the daily pass) takes the days from `KusiHistoryKeep.keepDays` instead of the constant
  `KEEP_DAYS`: three places marked `// KUSI: history-days`. Whatever is stored, the result is inside 16..186; a
  stored value below 1 gives 186.
- One-time migration `KusiHistoryDaysMigration` (with the other preference migrations, at every start and on every
  settings import): the 3.4 key `maintenance_cleanup_days` (`IntKey.MaintenanceCleanupDays` of the kusi 3.4 build)
  is written to the new key, limited to 16..186, and removed. **The owner's 14 becomes 16.** A value already set in
  the port wins; a value that is no whole number is left alone and the default 186 applies.
- The clock-jump limit of stock (#5210: the cutoff moves forward at most 2 days per pass) is kept. One addition: when
  the setting was lowered since the last pass, the cutoff may also move by the number of days it was lowered, once
  (`KusiHistoryKeep.loweredByMs`). Without it, lowering 186 to 16 would take about 170 days to take effect. A clock
  jump on top is still held back (`KusiHistoryKeepTest`).
- **The margin of that limit shrinks with the history.** The limit slows a wrong clock down, it does not stop it:
  while the phone clock stays ahead, each daily pass moves the cutoff 2 days, one more than a real day. With 186
  days about 184 passes go by before the cutoff reaches the 30 hours of boluses and temporary basals the IOB needs.
  With 16 days: the first pass after the jump already cuts to 14 real days (the first two of the 14 statistics days
  are gone, the argument for the floor of 16 no longer holds), and after about 14 days of a wrong clock the cutoff
  reaches the loop inputs. The 3.4 build has no limit at all and deletes everything in the first pass; the round 2
  build (186 days) has the long margin. No code change was made for it; it needs a phone
  clock that is far ahead and stays so for two weeks. What the loop does meanwhile with such a clock was not traced.

**Why 16 and not the owner's 14 (or the 10 of the 3.4 build).** The loop needs much less (below). Two things the
owner looks at need more than 14 days:

- Mean glucose, HbA1c and "days with data" of the statistics screen and of the kusi widget come from
  `DexcomTirCalculatorImpl.calculate`: the glucose values from local midnight 14 days back to the last midnight. Read
  at 23:00 that reaches 14 days and 23 hours back. A cleanup that keeps 14 days cuts into the first of those 14 days
  as soon as it has run today; 15 days are enough except in the two weeks after the clocks go back (one hour of the
  first day, late in the evening); 16 days always are (`KusiHistoryFloorTest`, calendar of Europe/Zurich, 2026).
- The age of a 15 day sensor (Libre 3 Plus) is the time since its "sensor change" record. With 14 days the record
  is deleted on the sensor's last day (sensor age status light, sensor age automation trigger).

Effect of 16 instead of 14: two more days of rows, about 14 % more than the owner has now. To go back to 14, see
"Owner decision" below; it is one constant.

**What the loop needs, from the 4.x code.**

| input | how far back | where |
| --- | --- | --- |
| IOB from boluses, temporary basals, extended boluses | DIA of the running profile (owner: 6 h) | `IobCobCalculatorPlugin.range()`, `getBolusesFromTime(toTime - range())`, `getTemporaryBasalsStartingFromTimeToTime(toTime - range(), ...)` |
| autosens and COB (glucose, carbs, treatments) | 24 h + DIA | `IobCobCalculatorPlugin.calculateDetectionStart`: `from - (24 + dia) h` |
| AutoISF: steps for the activity monitor | 75 min | `OpenAPSAutoISFPlugin` with `KusiWatchSteps.HISTORY_MINUTES` |
| AutoISF: temporary target | the one running now | `getTemporaryTargetActiveAt(now)`; protected by section (2) |
| profile of a past moment | as far as the inputs above, plus the one in force | `ProfileFunctionImpl.getProfile(time)`; protected by section (2) |
| running mode, requested profile | the ones in force | protected by section (2) |
| TDD of 7 days (dynamic ISF of the SMB plugin; not used by the AutoISF plugin) | midnight 7 days back: up to 8 days | `OpenAPSSMBPlugin`: `tddCalculator.calculate(7, allowMissingDays = false)` |
| largest bolus of the last 7 days (default of max IOB in simple mode) | 7 days | `PreferencesImpl.recentMaxBolus` |

The longest is 8 days. The floor of 16 is twice that, and it cannot be undercut by a stored value: `keepDays`
limits on reading, the settings screen limits on writing, the migration limits what it carries over.

**What a 16 day history removes that stock (186 days) keeps.** Rows older than 16 days of: glucose values, boluses,
carbs, temporary and extended basals, temporary targets (expired), APS results, therapy events (care portal:
notes, site and sensor changes, announcements), bolus calculator results, user entries, the stored daily totals
(TDD), heart rate, steps, preference changes, and replaced profile switches / running modes. Not deleted at any
setting: foods, the version history, and the records in force (section 2). Device statuses keep 2 days at any setting.

What the owner sees of it:

- Statistics screen: time in range and time in tight range "30 days", and the TDD average of 28 days, are
  computed from the 16 to 17 days that exist. 7 days and the 14 day figures are complete.
- Kusi widget: the 24 h and 7 d meters and mean glucose / HbA1c (14 days) are complete. The third time-in-range meter
  ("30 d") shows what exists and is labelled with the real span: "16 d" or "17 d" (on the 3.4 build with 14 days:
  "14 d" or "15 d"). Its oldest day is always a partial one, at any history shorter than 31 days.
- History browser, treatments and care portal lists end 16 days back. The site rotation view (45 days) shows 16.
  The user entries export (90 days) holds 16. Autotune can use at most 16 days (the owner does not run it).
- Nightscout keeps everything that was uploaded. A row that could not be uploaded for 16 days is deleted on the
  phone without having reached Nightscout (stock: after 186 days).

**Effect for the owner on the update.** The 3.4 build keeps 14 days now, so the database holds 14 days. After the
update the first daily pass keeps 16: the history grows by two days over two days and stays there. No pass deletes
anything the 3.4 build would have kept. The first pass starts from `last_cleanup_run` of the 3.4 build (same key
name in both), so the clock-jump limit works from the first pass (`KusiHistoryKeepTest`).

**Not changed, to know.**

- The "cleanup" button of the maintenance screen (93 days and the tracked changes) and the NSClient full-sync cleanup
  (93 days) are stock. With a 16 day history they find nothing older to delete.
- The setting is not synced to an AAPS client (no `SyncSpec`).
- Text of the setting row is English only (`TextRef.Literal`, no string resource was added to a core file).

**Not checked.** No device in this track: that the 3.4 key reaches the migration on the phone (through the move of
the settings into the 4.x store at the first start) is assumed from the two existing kusi migrations, which read
3.4-only keys the same way; it was not seen on a device. The row on the maintenance settings screen was not
looked at; it is drawn by the generic renderer for `IntPreferenceKey` (a slider, 170 steps).

**Tests.**

| test | what |
| --- | --- |
| `:core:keys` `KusiHistoryKeysTest` (4) | default 186, limits 16..186, exported, last-pass days not exported |
| `:implementation` `KusiHistoryKeepTest` (14) | days from the setting inside 16..186, stored 14 keeps 16, first pass after the update from 3.4, lowering takes effect in one pass, raising, the clock-jump limit with a short history (alone, on the first pass, together with a lowered setting) |
| `:implementation` `KusiHistoryFloorTest` (4) | 16 days cover the 14 whole days at every hour, also around both clock changes; 14 do not; 15 fail only after 23:00 in the two weeks after 25 October |
| `:implementation` `KusiHistoryDaysMigrationTest` (14) | 14 becomes 16 in every stored form (number, text), the whole way through `PreferenceMigrations` and `PreferencesImpl` for an update in place and for an import, other values, runs once, a port value wins, exported |
| `:implementation` `PeriodicMaintenanceTest`, `KeepAliveWorkerTest` (stock, unchanged) | with the setting untouched: 186 days, the stock pass |
| `:ui` `KusiHistorySettingVisibleTest` (1) | the row is in the maintenance settings |
| `:database:impl` `KusiCleanupProtectionDbTest` (section 2) | an in-force profile switch older than the limit survives a 14 day cleanup |

These are new functions, so there is no "failed before": before this commit the keys do not exist and the pass
keeps 186 days whatever was stored in 3.4.

**Owner decision.** 16 days instead of the stored 14. To keep 14 (or the 10 of the 3.4 build): `FLOOR_DAYS` in
`KusiHistoryKeys.kt`; `KusiHistoryFloorTest` then fails and says what is cut (the first of the 14 days of mean
glucose / HbA1c, and the sensor change record on day 15).

**Revert.** `git revert` the commit: the pass keeps 186 days again and the history grows back by itself. The stored
`kusi_history_keep_days` is then an unused key. Or, without a revert: set the row to 186.
