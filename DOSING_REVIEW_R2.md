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
construction, at the same moment: the trigger has no SMB interval formula of its own any more (the APS asks a
little later, see "Limit of x = 0").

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
   at the moment of the trigger (column "x" is 0 in every loop interval 1 row; `LoopTriggerSmbGateAgreementTest`
   proves it for every second). The APS decides a little later than the trigger; see "Limit" below.
2. **The tie at exactly 6 s.** `SmbIntervalGate` allows an SMB when the last bolus is exactly SMB interval - 6 s old
   (`>=`), the 3.4 build only when it is older (`>`). With whole seconds in the simulation, d = 6 s shows this as
   13 SMB-capable runs in the port against 7 in 3.4. In real time the boundary is the same to within 1 ms; it is
   the gate's rule (upstream, unchanged), already listed in round 1 (`REPLAY_RESULTS.md` section 5, "last bolus
   exactly SMB interval - 6 s ago").
3. **The upper edge moved by the same 6 s (a cost, not a gain).** The skip window is measured from the moment the
   gate opens, so it now ends 36 s instead of 30 s after the bolus record, relative to the next trigger. A bolus
   recorded 30 to 35 s after the trigger of a run now leaves out the next run too. In such a run no SMB is allowed
   at its trigger (the gate opens 24 to 29 s after it). In this table (readings exactly 60 s apart, no other
   database changes) it could only set or change a temp basal, and that decision comes with the next reading,
   about 60 s later: 7 instead of 13 runs (interval 1), 9 instead of 13 (2), 10 instead of 13 (3), SMB-capable runs
   unchanged. 3.4 ran there. **This holds only for this table.** With reading jitter the same 6 s hit at other bolus
   delays (readings 50 and 70 s apart, SMB interval 3, bolus +20.5 s: 61 -> 46 runs per hour, longest gap 70 ->
   120 s). With database changes that are not readings, the left-out reading is looped later in a calculation no
   reading started, with an SMB allowed, and the commit then raises the SMB-capable runs above 3.4 (change 40 s
   after each reading, SMB interval 1, bolus +30.5 s: 31 -> 37 per hour, 3.4 has 31). Numbers in the next
   subsection. Owner option (a) keeps the old upper edge; see "Owner decision before merging".
4. **Everything else in this table is unchanged**: delays 0 s, 7 to 29 s, 36 s and more, and every row with SMB
   disabled (the SMB rule is not asked then). At reading jitter more rows change, see the next subsection.

**Effect at reading jitter and with other database changes, loop interval 1** (measured after the review of this
commit). The model of section (2) (`LoopJitterCadenceTest`, 13 scenarios x 7 settings, 60 min each, shared
`HistoryChangeScheduler` model, trigger 15 s after a calculation starts, SMB in every run the rule allows, bolus
recorded `+n s` after the trigger of its run). Test `loop runs at reading jitter, trigger before and after the fix
and the owner options` runs it with the trigger's SMB rule before this commit (`0431e0736c^`: full interval, no
tolerance), after it (production), owner option (a) and owner option (b), and pins all 91 rows. The "before" rows
are a test copy of the old rule; with the production trigger set back to `0431e0736c^` the real
`PostCalculationRunner` gave exactly these rows (checked once; `build/kusi-r2/rules-on-prefix-code.log`), and the
test `the copy of the trigger gives what the real trigger gives` checks the copy against production in every
scenario. Full table: `kusi/replay/build/replay-results/loop-jitter-rules.md`.

Every row in which the commit changes something (37 of the 78 rows with SMB on; SMB off: no change). S = runs in
which `SmbIntervalGate` allows an SMB at the trigger, x = calculations in which the port left out an unused reading
although an SMB was allowed, "oldest reading" = age of the reading an SMB-capable run used, at its trigger (20 s
when such a run comes with its own reading). Runs and S values that the commit changes are in bold.

| readings | setting | runs before / after / 3.4 | S before / after / 3.4 | x before / after | runs not started by a reading before / after | longest gap (s) before / after / 3.4 | oldest reading of an S run (s) before / after / 3.4 | option (a): runs, S, not by a reading, gap |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| every-60s | 1 min, +3.5 s | 31 / **61** / 61 | 31 / **61** / 61 | 30 / 0 | 0 / 0 | 120 / 60 / 60 | 20 / 20 / 20 | = after |
| every-60s | 3 min, +3.5 s | 46 / **61** / 61 | 16 / **21** / 21 | 15 / 0 | 0 / 0 | 120 / 60 / 60 | 20 / 20 / 20 | = after |
| alternating-50-70s | 3 min, +20.5 s | 61 / **46** / 61 | 16 / 16 / 16 | 0 / 0 | 0 / 0 | 70 / 120 / 70 | 20 / 20 / 20 | **61, 16, 0, 70** (= before) |
| random-50-70s | 1 min, +3.5 s | 35 / **44** / 61 | 35 / **44** / 44 | 12 / 0 | 0 / 0 | 133 / 122 / 70 | 20 / 20 / 20 | = after |
| random-50-70s | 1 min, +10.5 s | 31 / **35** / 61 | 31 / **35** / 35 | 10 / 0 | 0 / 0 | 140 / 133 / 70 | 20 / 20 / 20 | = after |
| random-50-70s | 3 min, +3.5 s | 50 / **51** / 61 | 17 / 17 / 17 | 4 / 0 | 0 / 0 | 129 / 124 / 70 | 20 / 20 / 20 | = after |
| random-50-70s | 3 min, +20.5 s | 49 / **46** / 61 | 16 / 16 / 16 | 0 / 0 | 0 / 0 | 140 / 140 / 70 | 20 / 20 / 20 | **49, 16, 0, 140** (= before) |
| arrival-lag-0-20s | 1 min, +3.5 s | 35 / **42** / 61 | 35 / **42** / 42 | 11 / 0 | 0 / 0 | 130 / 128 / 77 | 39 / 39 / 39 | = after |
| arrival-lag-0-20s | 1 min, +10.5 s | 32 / **34** / 61 | 32 / **34** / 34 | 3 / 0 | 0 / 0 | 132 / 132 / 72 | 39 / 39 / 39 | = after |
| arrival-lag-0-20s | 1 min, +20.5 s | 32 / **31** / 61 | 31 / 31 / 31 | 1 / 0 | 0 / 0 | 136 / 133 / 78 | 38 / 39 / 39 | = after |
| arrival-lag-0-20s | 1 min, +30.5 s | 41 / **40** / 61 | 31 / 31 / 31 | 0 / 0 | 0 / 0 | 136 / 136 / 78 | 38 / 38 / 38 | **41, 31, 0, 136** (= before) |
| arrival-lag-0-20s | 3 min, +3.5 s | 51 / **54** / 61 | 17 / **18** / 18 | 2 / 0 | 0 / 0 | 131 / 134 / 78 | 38 / 39 / 39 | = after |
| arrival-lag-0-20s | 3 min, +20.5 s | 48 / **47** / 61 | 16 / 16 / 16 | 0 / 0 | 0 / 0 | 134 / 134 / 78 | 38 / 38 / 38 | **48, 16, 0, 134** (= before) |
| pair-8s | 1 min, +3.5 s | 35 / **61** / 70 | 35 / **61** / 61 | 26 / 0 | 0 / 0 | 120 / 60 / 60 | 32 / 20 / 20 | = after |
| pair-8s | 3 min, +3.5 s | 53 / **61** / 70 | 18 / **21** / 21 | 9 / 0 | 0 / 0 | 120 / 60 / 60 | 32 / 20 / 20 | = after |
| pair-8s | 3 min, +20.5 s | 46 / **61** / 70 | 16 / **18** / 18 | 3 / 0 | 0 / 0 | 120 / 80 / 60 | 20 / 32 / 32 | = after |
| pair-3s | 1 min, +3.5 s | 31 / **61** / 61 | 31 / **61** / 61 | 30 / 0 | 0 / 0 | 120 / 60 / 60 | 20 / 20 / 20 | = after |
| pair-3s | 3 min, +3.5 s | 46 / **61** / 61 | 16 / **21** / 21 | 15 / 0 | 0 / 0 | 120 / 60 / 60 | 20 / 20 / 20 | = after |
| early-extra-10s | 1 min, +3.5 s | 35 / **53** / 70 | 35 / **53** / 53 | 26 / 0 | 0 / 0 | 120 / 110 / 60 | 20 / 30 / 30 | = after |
| early-extra-10s | 1 min, +10.5 s | 35 / 35 / 70 | 35 / 35 / 35 | 1 / 0 | 0 / 0 | 130 / 120 / 60 | 30 / 20 / 20 | = after |
| early-extra-10s | 3 min, +3.5 s | 52 / **55** / 70 | 18 / **19** / 19 | 9 / 0 | 0 / 0 | 110 / 120 / 60 | 20 / 30 / 30 | = after |
| early-extra-10s | 3 min, +20.5 s | 48 / **46** / 68 | 16 / 16 / 16 | 0 / 0 | 0 / 0 | 130 / 130 / 60 | 20 / 20 / 20 | **48, 16, 0, 130** (= before) |
| gap-6min | 1 min, +3.5 s | 29 / **56** / 56 | 29 / **56** / 56 | 27 / 0 | 0 / 0 | 360 / 360 / 360 | 20 / 20 / 20 | = after |
| gap-6min | 3 min, +3.5 s | 43 / **56** / 56 | 15 / **19** / 19 | 13 / 0 | 0 / 0 | 360 / 360 / 360 | 20 / 20 / 20 | = after |
| gap-12min | 1 min, +3.5 s | 26 / **50** / 50 | 26 / **50** / 50 | 24 / 0 | 0 / 0 | 720 / 720 / 720 | 20 / 20 / 20 | = after |
| gap-12min | 3 min, +3.5 s | 38 / **50** / 50 | 14 / **17** / 17 | 12 / 0 | 0 / 0 | 720 / 720 / 720 | 20 / 20 / 20 | = after |
| gap-12min-backfill | 1 min, +3.5 s | 26 / **50** / 50 | 26 / **50** / 50 | 24 / 0 | 0 / 0 | 721 / 721 / 721 | 21 / 21 / 21 | = after |
| gap-12min-backfill | 3 min, +3.5 s | 38 / **50** / 50 | 14 / **17** / 17 | 12 / 0 | 0 / 0 | 721 / 721 / 721 | 21 / 21 / 21 | = after |
| long-calculation | 1 min, +10.5 s | 29 / **57** / 57 | 29 / **57** / 57 | 28 / 0 | 0 / 0 | 130 / 65 / 65 | 105 / 110 / 110 | = after |
| long-calculation | 3 min, +20.5 s | 43 / **57** / 57 | 15 / **19** / 19 | 14 / 0 | 0 / 0 | 130 / 65 / 65 | 95 / 100 / 100 | = after |
| other-change-25s | 1 min, +3.5 s | 61 / 61 / 61 | 49 / **61** / 61 | 12 / 0 | 36 / 0 | 85 / 60 / 60 | 52 / 20 / 20 | = after |
| other-change-25s | 1 min, +10.5 s | 61 / 61 / 61 | 41 / **46** / 41 | 20 / 0 | 20 / 15 | 85 / 80 / 65 | 45 / 45 / 25 | = after |
| other-change-25s | 1 min, +30.5 s | 61 / 61 / 61 | 37 / **41** / 31 | 12 / 0 | 24 / 20 | 90 / 90 / 70 | 50 / 50 / 20 | = after |
| other-change-25s | 3 min, +3.5 s | 53 / **61** / 61 | 18 / **21** / 21 | 17 / 0 | 9 / 0 | 120 / 60 / 60 | 45 / 20 / 20 | = after |
| other-change-40s | 1 min, +30.5 s | 61 / 61 / 61 | 31 / **37** / 31 | 0 / 0 | 0 / 12 | 60 / 100 / 60 | 20 / 60 / 20 | **61, 31, 0, 60** (= before) |
| other-change-40s | 3 min, +3.5 s | 61 / 61 / 61 | 18 / **21** / 21 | 9 / 0 | 9 / 0 | 100 / 63 / 63 | 60 / 20 / 20 | = after |
| other-change-40s | 3 min, +20.5 s | 61 / 61 / 61 | 16 / **18** / 16 | 14 / 0 | 15 / 9 | 100 / 100 / 60 | 60 / 60 / 20 | = after |

Scenario names: every-60s = a reading every 60 s; alternating-50-70s / random-50-70s = readings 50 and 70 s apart
alternating / 50 to 70 s random; arrival-lag-0-20s = timestamps every 60 s, each reaching the database 0 to 20 s
late; pair-8s / pair-3s = every 7th reading followed by a second one 8 / 3 s later; early-extra-10s = after every 7th
reading an extra one 50 s later; gap-6min / gap-12min (-backfill) = no readings for 6 / 12 min (missed readings
arriving after the gap); long-calculation = a calculation takes 65 s; other-change-25s / -40s = a database change
that is not a reading 25 / 40 s after every reading. The 3.4 column is the same in all variants.

What the commit does there, over the 78 rows with SMB on:

- **Lower edge, as intended.** Before, the trigger left out a reading in which an SMB was allowed in 31 rows (445
  such calculations in all, up to 30 per hour); after, in none. Before, the port had fewer SMB-capable runs than
  3.4 in 25 rows; after, in none.
- **Upper edge, a cost.** It changes 6 rows (the rows in which option (a) differs from "after"); in each the
  commit leaves out readings the old rule looped: alternating 50/70 s, SMB 3, +20.5 s: 61 -> 46 runs, longest gap
  70 -> 120 s; random 50-70 s, SMB 3, +20.5 s: 49 -> 46; arrival lag, SMB 1, +30.5 s: 41 -> 40; arrival lag, SMB 3,
  +20.5 s: 48 -> 47; early extra, SMB 3, +20.5 s: 48 -> 46 (in these five no SMB is allowed in the left-out run, S
  unchanged); and other-change-40s, SMB 1, +30.5 s (next point). One more row loses a run through the lower edge
  (arrival lag, SMB 1, +20.5 s: 32 -> 31 runs, S 31 both; option (a) gives 31 too).
- **SMB-capable runs above 3.4.** These come from the port's loop runs in calculations that no reading started
  (issue #5066, section (2)): a reading the SMB rule left out is looped when a non-BG change starts a calculation,
  25 or 40 s later than 3.4 loops a reading (change 25 or 40 s after the reading), with an SMB allowed; the
  reading it uses is then up to 45 or 60 s old (3.4: 20 to 34 s). 3.4 never loops there. Before the commit S was
  above 3.4 in 6 of the 12 "other change" rows with SMB on, after it in 9. The commit creates or enlarges the
  excess in 4 rows:

  | other change | SMB interval, bolus | S before / after / 3.4 | x before | cause |
  | --- | --- | --- | --- | --- |
  | 40 s after each reading | 1 min, +30.5 s | 31 / 37 / 31 | 0 | upper edge: 12 readings per hour are left out and looped 40 s later with an SMB allowed (runs not started by a reading 0 -> 12, longest gap 60 -> 100 s, reading used 60 s old instead of 20 s). Option (a): 31, as before |
  | 25 s after each reading | 1 min, +10.5 s | 41 / 46 / 41 | 20 | lower edge: before, 20 SMB-capable readings per hour were left out and S equalled 3.4 only through that loss; now they run, plus the #5066 runs. Option (a): 46 too |
  | 25 s after each reading | 1 min, +30.5 s | 37 / 41 / 31 | 12 | lower edge, as above (the excess was 6 before, 10 after). Option (a): 41 too |
  | 40 s after each reading | 3 min, +20.5 s | 16 / 18 / 16 | 14 | lower edge, as above. Option (a): 18 too |

  In the other 5 of the 9 rows (25 s: SMB 1 +20.5 s 41/31, SMB 3 +20.5 s 18/16; 40 s: SMB 1 +3.5 s 53/51, +10.5 s
  46/41, +20.5 s 41/31) the excess is the same before and after the commit: it is port behaviour that exists
  without it. The commit also removes a shortfall in 3 "other change" rows (25 s, SMB 1, +3.5 s: 49 -> 61, 3.4 61;
  25 s, SMB 3, +3.5 s: 18 -> 21; 40 s, SMB 3, +3.5 s: 18 -> 21; all equal to 3.4 after).

**Limit of "x = 0".** The trigger asks `SmbIntervalGate` at its own moment (`dateUtil.now()` when it fires). The
APS decides later: `LoopPlugin.invoke` first waits for `invokeMutex`, runs `runningModePreCheck` and waits for an
empty queue (`isEmptyQueue` polls every second for up to 2 min while a pump command, for example a DASH temp basal,
is running). When the gate opens in that gap, the trigger has left out a run in which determine_basal would have
allowed an SMB. With the APS d s after the trigger, bolus times in a window d s wide are hit: offsets 7 to 6 + d s at
loop interval 1 (before the commit: 1 to 6 + d s, 6 s more), pinned by `LoopTriggerSmbGateAgreementTest` "an APS that decides
later than the trigger can lose an SMB-capable run" for d = 0, 2, 5, 10, 20 s. All "x = 0" claims in this file and
in `REPLAY_RESULTS.md` assume d = 0, as the models do. The real d on the S24 with DASH is not measured (device).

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
skip (lower edge), and skips readings in which no SMB is allowed at the trigger and which it used to run (upper
edge). Each SMB is computed by determine_basal with the IOB of its moment and limited as before by
maxSMBBasalMinutes / maxUAMSMBBasalMinutes, max IOB, the SMB delivery ratio and the `SmbIntervalGate` checks in
`LoopPlugin` and the queue; the next run sees it in IOB. What changes is how often an SMB can be decided, not how
big one is:

- **Readings only, no other database changes between them** (fixed-delay tables above, and every jitter row except
  "other change"): after the commit the port has exactly as many SMB-capable runs as 3.4 in every measured row.
  Before it, up to 30 per hour fewer (every-60s, SMB 1, +3.5 s: 31 against 61). Example: SMB interval 1, d = 1 to
  5 s: 13 instead of 7 SMB opportunities in 13 minutes, the same as 3.4.
- **With database changes between readings that are not readings** (temp basal records, Nightscout sync): the
  port has more SMB-capable runs than 3.4 in 9 of 12 rows, up to 41 against 31 per hour, and the commit creates or
  enlarges that excess in 4 rows (31 -> 37 against 31; 41 -> 46 against 41; 37 -> 41 against 31; 16 -> 18 against
  16; table above). In a rise the port can then decide SMBs at shorter spacing than 3.4 did (the SMB interval
  rather than the next reading after it), on a reading up to 60 s old. That is more SMB decisions per hour, each
  capped as above, not a larger SMB.
- **A skipped temp-basal-only run** (upper edge) moves a temp basal change, up or down, to the next run the trigger
  lets through: one reading (about 60 s) with readings 60 s apart, up to 120 s with jitter (alternating 50/70 s,
  SMB 3, +20.5 s: longest gap 70 -> 120 s; 15 temp-basal-only readings per hour lost).

How often each window is hit on the phone depends on the time from the trigger to the bolus record (Omnipod DASH:
the driver's bolus entry, after determine_basal and the temp basal command of the same run). It was not measured;
the 3.4 logs on the phone (`/sdcard/Documents/aapsLogs`) would show it ("Calculation for" line of the trigger
against the bolus record of the same run). Needs the device; not done.

**Owner decision before merging.** This commit is not a pure parity restore: it removes every lost SMB-capable run
(lower edge) and, as a side effect of moving the whole window, costs temp-basal-only runs at jitter and adds
SMB-capable runs above 3.4 in one "other change" row (upper edge). Neither option below is implemented; all three
are measured in the jitter table (`loop-jitter-rules.md`, pinned by `LoopJitterCadenceTest`).

- **Keep this commit as it is.** Numbers: "after" columns above.
- **(a) Keep the old upper edge.** Leave a run out only when the gate refuses an SMB now (`now < F_gate`) and the
  full interval ends within W (`F_full < now + W`, `F_full = F_gate + 6 s`); at loop interval 1 that is a bolus
  recorded 7 to 29 s after the trigger. In code, as `LoopTriggerSmbRule.waitForNextRun`:
  `SmbIntervalGate.tooSoon(lastBolusTime, smbIntervalMinutes, now) && lastBolusTime +
  T.mins(smbIntervalMinutes.toLong()).msecs() < now + nextRunIn` (the test copy `PortRule.OPTION_A`). Measured: equal to
  "after" in 85 of 91 rows and equal to "before" in the 6 upper-edge rows, so it keeps every lower-edge gain (x = 0
  in all rows, S never below 3.4) and none of the upper-edge cost (alternating 50/70 s, SMB 3, +20.5 s: 61 runs,
  gap 70 s; other-change-40s, SMB 1, +30.5 s: S 31 = 3.4). It does not remove the excess of the other 8
  "other change" rows (for example 46 against 41, 18 against 16): that comes from the lower edge together with
  the #5066 runs, not from the window end. Cost: the "now" question uses the gate and the window end uses the full
  interval, two different "SMB free" times in one rule again (a future change to one of them must keep the other
  in mind); it needs its own `DOSING:` commit and a change of `LoopTriggerSmbGateAgreementTest` (left-out offsets
  7..29 instead of 7..35, its second check becomes "the full interval ends within W").
- **(b) No SMB skip at loop interval 1.** With readings about 60 s apart the skip never makes a later run come
  earlier there (the next reading passes the trigger either way, 60 s >= 30 s). Measured: SMB-capable runs never
  above 3.4 (0 of 78 rows), runs close to 3.4 (115 runs short of 3.4 over all 91 rows, against 1187 after the
  commit, 1165 with (a), 1512 before), but SMB-capable readings are lost when a reading follows a looped one within
  30 s, because the 30 s reading rule then blocks the later one: x = 5, 5, 3, 9, 7 per hour (pair-8s SMB 1 +10.5
  and +20.5 s: S 31 against 35; pair-8s SMB 3 +20.5 s: 16 against 18; early-extra SMB 1 +3.5 s: 52 against 53;
  SMB 3 +3.5 s: 18 against 19). How often such pairs occur on the owner's phone is not known (device).

**How to revert.** `git revert` this commit. Or by hand: in `isLoopRunDue` replace the `// KUSI: loop-timing` return
with the four old lines (`val smbInterval = ...; val now = dateUtil.now(); val smbFreeAt = lastBolusTime +
smbInterval; if (smbFreeAt <= now) return true; return smbFreeAt >= now + loopInterval - READING_JITTER`) and delete
`LoopTriggerSmbRule.kt`; then `LoopTriggerSmbGateAgreementTest` and `LoopCadenceTableTest` fail, as intended.
The later test commits of this track use `LoopTriggerSmbRule` (`LoopJitterCadenceTest`, the APS-delay test): revert
them first (`a21a942223`, `d1810a0532`), or keep `LoopTriggerSmbRule.kt` with no production caller and re-pin the
"after" rows of `LoopJitterCadenceTest` (they become the "before" rows).

**Tests.** Failed before the change, pass after (run on the parent commit with only the tests applied, then with
the change; logs in the track report):
- `workflow/src/androidHostTest/.../kusi/LoopTriggerSmbGateAgreementTest.kt`: through the real
  `PostCalculationRunner`, SMB interval 1, 2, 3, every offset 0 to 70 s (bolus that many seconds short of the full
  interval), loop interval 1 and 2: never a run left out in which the gate allows an SMB, and left out exactly when
  the gate refuses now and opens within W. Before the change it failed, for every SMB interval, at offsets 1 to 6 s
  (run left out although allowed) at loop interval 1 and 2, and at offsets 30 to 35 s (run although the gate opens
  within W) at loop interval 1 only: at loop interval 2 W is 90 s, and offsets up to 70 s never reach its end
  (`build/kusi-r2/build-before.log`). A second test pins the left-out offsets at loop interval 1 to 7..35 for every
  SMB interval (before: 1..29). Loop interval 5 test and the rule's own test passed before and after.
- `kusi/replay/.../LoopCadenceTableTest.kt` (both tests): new expected patterns above; before the change 13 rows of
  the first table and 24 delay rows of the sweep differed, exactly the rows marked as changed above.
- Added after the review of this commit (test only, no production change): `LoopJitterCadenceTest` "trigger before
  and after the fix and the owner options" (the jitter table above, 91 rows x before / after / (a) / (b) / 3.4) and
  "the copy of the trigger gives what the real trigger gives"; `LoopTriggerSmbGateAgreementTest` "an APS that
  decides later than the trigger can lose an SMB-capable run" (the limit above).
- Unchanged and passing: `PostCalculationRunnerTest` (all 20), all of `:workflow` (75 tests) and `:kusi:replay` (24).


## (2) Remaining cadence differences against 3.4 at reading jitter (analysis, no code change)

Measured by `LoopJitterCadenceTest` (test-only commit, real `PostCalculationRunner` with fix (1) against the 3.4.2.6
`InvokeLoopWorker` rule, loop interval 1); full table and the list with numbers in `REPLAY_RESULTS.md` section 4b.
In short: the port leaves out more readings than 3.4 (up to 30 of 61 per hour with readings 50 to 70 s apart or
arriving late, and every reading less than 30 s after a looped one), all of them runs in which no SMB is allowed at
the trigger; it never left out a reading in which an SMB was allowed at the trigger (x = 0 in all 91 rows; the APS
decides later, see "Limit" in (1)). When database changes that are not readings come between readings, the port
loops a left-out reading later with an SMB allowed and has up to a third more SMB-capable runs than 3.4 (41 against
31 per hour at SMB interval 1). Gaps of 6 to 12 min, backfill, readings less than 5 s apart and a reading during a
running calculation behave the same in both. Nothing of this is changed; the owner decides (see "Owner decision
before merging" in (1) and the track report).

**Which part of this comes from commit (1).** The jitter numbers in `REPLAY_RESULTS.md` 4b are measured with (1)
in place. Without it (`0431e0736c^`) the port left out SMB-capable readings in 31 of 78 rows (up to 30 per hour) and
had fewer SMB-capable runs than 3.4 in 25 rows. Of the 9 "other change" rows in which the port now has more
SMB-capable runs than 3.4, 5 have the same excess without (1) (port behaviour: the #5066 runs), and in 4 the commit
creates or enlarges it (31 -> 37 against 31 through the upper edge; 41 -> 46 against 41, 37 -> 41 against 31 and
16 -> 18 against 16 through the lower edge, where the old rule had kept S at or near 3.4 only by losing 20, 12 and
14 SMB-capable readings per hour). Of the readings the port leaves out at jitter, the upper edge of (1) adds some in
6 rows (for example alternating 50/70 s, SMB 3, +20.5 s: 46 instead of 61 runs). Table and option (a)/(b) numbers:
(1), "Effect at reading jitter".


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

| run (a local wrapper that runs one Gradle build at a time) | code | result |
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
