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
(`ProgramBolusCommand.kt`, `ProgramBolusCommandTest.kt`) are byte-equal to nightscout/dev dec98d6397 (12 Nov 2026,
`git cherry-pick -x`). The kusi addition is a test file only.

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
refused again. On a rebase onto an AAPS release that has dec98d6397, the two upstream files drop out by themselves;
the kusi test file stays and still passes.

**Device test.** Not required for the pulse count (the command bytes are compared in the unit test). Not tested on a
pod. If the owner wants proof on hardware: a 16.15 U bolus into a pod that is **not on the body**.
