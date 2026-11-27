# Replay results: port (AAPS 4.0.0 + AutoISF 3.2.1) against AutoISF 3.2.1

Measured by the test-only module `kusi/replay` on branch `kusi/4.0.0-replay-harness` (base `a381cd9108`).
The tables below are written by the test run. The tests assert the numbers that describe each difference
(count of differing readings, maximum, last values, doses, run patterns), so a change of those fails the
run. Reported but not asserted: the "at the max" columns of section 1, the mean and the example rows of
the two sweeps in section 5. Rerun from the worktree:

```
/Users/markus/dev/autoisf4-wt/gradle-locked.sh :kusi:replay:testAndroidHostTest
```

The raw tables land in `kusi/replay/build/replay-results/` (per-reading CSVs in `steps/`).

"3.2.1" is the AutoISF 3.2.1 code of `upstream/3.4.2.6+aisf3.2.1` (91e9e71a94), copied into the test package
`kusi.reference321` with only the adapters named in each file header (package, class names, DI, the 3.4
constants with the mmol factor 18.0, and preference shims). "port" is the production code of this worktree,
called directly. No production code is changed by this branch (see KUSI_PATCHES.md).

## Summary for dosing

| area | result |
| --- | --- |
| glucose, delta, short and long avg delta | equal in every scenario and every reading |
| 5 minute series | all 17 compared values equal in all 6 scenarios |
| parabola (a0..a2, bgAcceleration, corrSqu, parabolaMinutes), acce_ISF | equal, except the 2 readings right after a 6 minute gap (acce_ISF differs by at most 0.0041) |
| bg_ISF, pp_ISF | equal everywhere |
| duraISFminutes, duraISFaverage, dura_ISF | differ on every 1 minute series: the port measures dura on the raw 1 minute readings, 3.2.1 on the 5 minute buckets. Effect on variable_sens: up to 0.2 mg/dL/U on smooth data, up to 8.4 on noisy data, and 17 after a 12 minute gap on a high plateau (port 25, 3.2.1 42 mg/dL/U) |
| activity monitor | equal for phone steps; the port also takes watch steps (new) |
| activity in the sensitivity ratio | differs when autosens and activity disagree (`activitySensitivityRatio`): inactivity 1.3 with autosens 0.7 gives ISF 59.5 (port) against 32.1 (3.2.1) |
| exercise and resistance mode | equal |
| loop cadence, loop interval 1 | since the round 2 fix (`DOSING_REVIEW_R2.md` (1)) the port drops no run in which an SMB is allowed at the moment of its trigger (the APS decides later; with the APS d s after the trigger a bolus window d s wide is lost, `LoopTriggerSmbGateAgreementTest`) (round 1: a bolus recorded 1 to 6 s after the gate of a run cost the next SMB-capable run, 7 against 13 SMB-capable runs). It still leaves out runs in which no SMB is allowed when the gate opens within 30 s (bolus recorded 7 to 35 s after the gate), and readings less than 30 s after the last run. See section 4 |
| loop cadence at reading jitter, loop interval 1 | the port leaves out more readings in which no SMB is allowed than 3.4 (readings 50 to 70 s apart or arriving late: up to 30 of 61 per hour), never one in which an SMB is allowed at the trigger; readings less than 30 s after a looped one are never looped. With database changes between readings the port has up to a third more SMB-capable runs than 3.4 (41 against 31 per hour); in 4 of those 12 rows the round 2 fix creates or enlarges the excess (for example 31 -> 37 against 31). See section 4b and `DOSING_REVIEW_R2.md` (1) |
| loop cadence, loop interval 5 | the port runs on every 5th 1 minute reading; 3.4.2.6 ran on every reading |
| determine_basal, mg/dL profile | on 2898 grid inputs only the inverted smbLowTempReq changes a decision (277 decisions, largest -0.47 U over 30 min) |
| determine_basal, special cases | TT of exactly 100 mg/dL with "SMB with high TT" off: no SMB in the port (-0.5 U here); last bolus exactly SMB interval - 6 s ago: SMB in the port only |
| mmol factor 18.01559 against 18.0 | 132 of 2898 decisions differ, 6 by more than 0.2 U (threshold flips, largest -1.015 U over 30 min). Only for mmol/L profiles |

## Setup and limits

- Readings: deterministic synthetic series (`Series.kt`), Libre 3 source tag, 4 h of history, the last
  30 minutes replayed reading by reading, one loop run 20 s after each reading. No real owner data.
- No smoothing on either side (`ApsAutoIsfSmoothedBg` off) and no Libre calibration (the port removed it).
- AutoISF settings are example values, not the owner's: weights on, autoISF min 0.5 / max 2.0, bgAccel 0.1,
  bgBrake 0.1, pp 0.02, lower/higher range 0.3, dura 0.5, autosens max 1.2, half basal exercise target 160,
  parabola min minutes 10. Profile in mg/dL: ISF 50, target 100, basal 1 U/h, IC 10.
- 3.4.2.6 re-anchors the 5 minute bucket grid on the newest reading on every run; the harness models that
  with a fresh 3.2.1 bucketing per reading. The port keeps its grid and builds the status data from the
  newest reading.
- The port takes the raw 1 minute path only for trusted sources (Libre 2/3, Dexcom, SYAI, random BG,
  or raw estimators). If the owner's Juggluco readings carry another source tag, the port takes the 5 minute
  path and the dura and gap rows below do not apply. Not checked on the device.
- determine_basal: synthetic IOB array (exponential decay, 70 min), no carbs, AutoISF weights 0 so
  variable_sens equals the profile ISF; the AutoISF factors are compared separately.
- Loop cadence: readings exactly on the minute, a fixed delay from the gate of a run to the record of its
  bolus, the same calculation delay in every run, no chain cancellation, no reading jitter.

## 1. Glucose status and AutoISF factors, reading by reading

17 values compared per reading: glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2,
bgAcceleration, corrSqu, duraISFminutes, duraISFaverage, acce_ISF, bg_ISF, pp_ISF, dura_ISF, variable_sens.
Every value not listed here is equal on both sides within 1e-9. Test: `GlucoseStatusReplayTest`.
The differences table below is condensed from `glucose-status-differences.md` (cause text replaced by
letters, the "at min before end" column left out, port and 3.2.1 values merged per cell); the numbers are
the same. The equal-values table is a copy of `glucose-status-equal.md`.

| scenario | value | differing readings | max abs diff | port / 3.2.1 at the max | port / 3.2.1 at the last reading | cause |
| --- | --- | --- | --- | --- | --- | --- |
| flat-1min | duraISFminutes | 30 / 31 | 5.0000 | 210.0000 / 205.0000 | 240.0000 / 235.0000 | A |
| flat-1min | dura_ISF | 30 / 31 | 0.0042 | 1.1750 / 1.1708 | 1.2000 / 1.1958 | B |
| flat-1min | variable_sens | 26 / 31 | 0.2000 | 42.4000 / 42.6000 | 41.7000 / 41.8000 | B |
| steady-rise-1min | duraISFminutes | 31 / 31 | 8.0000 | 13.0000 / 5.0000 | 15.0000 / 10.0000 | C |
| steady-rise-1min | duraISFaverage | 31 / 31 | 4.0000 | 140.5000 / 144.5000 | 162.5000 / 165.0000 | C |
| steady-rise-1min | dura_ISF | 31 / 31 | 0.0493 | 1.0493 / 1.0000 | 1.0781 / 1.0542 | B |
| steady-fall-1min | duraISFminutes | 31 / 31 | 9.0000 | 14.0000 / 5.0000 | 13.0000 / 5.0000 | C |
| steady-fall-1min | duraISFaverage | 31 / 31 | 4.5000 | 154.0000 / 149.5000 | 146.5000 / 142.5000 | C |
| steady-fall-1min | dura_ISF | 31 / 31 | 0.0630 | 1.0630 / 1.0000 | 1.0504 / 1.0000 | B |
| meal-rise-1min | duraISFminutes | 31 / 31 | 212.0000 | 212.0000 / 0.0000 | 4.0000 / 0.0000 | C |
| meal-rise-1min | duraISFaverage | 31 / 31 | 11.6620 | 100.3380 / 112.0000 | 174.0000 / 181.0000 | C |
| meal-rise-1min | dura_ISF | 3 / 31 | 0.0063 | 1.0063 / 1.0000 | 1.0000 / 1.0000 | B |
| plateau-high-1min | duraISFminutes | 24 / 31 | 4.0000 | 214.0000 / 210.0000 | 240.0000 / 240.0000 | A |
| plateau-high-1min | duraISFaverage | 31 / 31 | 0.0845 | 179.8224 / 179.9070 | 180.0332 / 179.9796 | A |
| plateau-high-1min | dura_ISF | 31 / 31 | 0.0257 | 2.5940 / 2.5683 | 2.6007 / 2.5996 | B |
| noisy-1min | duraISFminutes | 31 / 31 | 90.0000 | 0.0000 / 90.0000 | 40.0000 / 80.0000 | D |
| noisy-1min | duraISFaverage | 31 / 31 | 8.2857 | 167.0000 / 158.7143 | 162.1220 / 160.0000 | D |
| noisy-1min | dura_ISF | 31 / 31 | 0.4441 | 1.0000 / 1.4441 | 1.2071 / 1.4000 | B |
| noisy-1min | variable_sens | 31 / 31 | 8.4000 | 43.0000 / 34.6000 | 41.4000 / 35.7000 | B |
| steady-rise-exact-1min | duraISFminutes | 31 / 31 | 8.0000 | 13.0000 / 5.0000 | 15.0000 / 10.0000 | C |
| steady-rise-exact-1min | duraISFaverage | 31 / 31 | 4.0000 | 140.5000 / 144.5000 | 162.5000 / 165.0000 | C |
| steady-rise-exact-1min | dura_ISF | 31 / 31 | 0.0493 | 1.0493 / 1.0000 | 1.0781 / 1.0542 | B |
| meal-rise-gap6-1min | parabolaMinutes | 2 / 26 | 2.9167 | 22.0833 / 25.0000 | 46.0667 / 46.0667 | E |
| meal-rise-gap6-1min | a0 | 2 / 26 | 0.1458 | 146.1403 / 145.9945 | 181.1707 / 181.1707 | E |
| meal-rise-gap6-1min | a1 | 2 / 26 | 0.1083 | 13.4793 / 13.5876 | 18.0001 / 18.0001 | E |
| meal-rise-gap6-1min | a2 | 2 / 26 | 0.0191 | 0.9834 / 1.0026 | 0.9974 / 0.9974 | E |
| meal-rise-gap6-1min | bgAcceleration | 2 / 26 | 0.0382 | 1.9669 / 2.0051 | 1.9949 / 1.9949 | E |
| meal-rise-gap6-1min | corrSqu | 2 / 26 | 0.0002 | 0.9995 / 0.9997 | 0.9999 / 0.9999 | E |
| meal-rise-gap6-1min | duraISFminutes | 25 / 26 | 212.0000 | 212.0000 / 0.0000 | 4.0000 / 0.0000 | C |
| meal-rise-gap6-1min | duraISFaverage | 25 / 26 | 11.6620 | 100.3380 / 112.0000 | 174.0000 / 181.0000 | C |
| meal-rise-gap6-1min | acce_ISF | 2 / 26 | 0.0041 | 1.2115 / 1.2157 | 1.1993 / 1.1993 | F |
| meal-rise-gap6-1min | dura_ISF | 3 / 26 | 0.0063 | 1.0063 / 1.0000 | 1.0000 / 1.0000 | B |
| meal-rise-gap12-1min | duraISFminutes | 18 / 20 | 212.0000 | 212.0000 / 0.0000 | 4.0000 / 0.0000 | C |
| meal-rise-gap12-1min | duraISFaverage | 18 / 20 | 11.6620 | 100.3380 / 112.0000 | 174.0000 / 181.0000 | C |
| meal-rise-gap12-1min | dura_ISF | 3 / 20 | 0.0063 | 1.0063 / 1.0000 | 1.0000 / 1.0000 | B |
| plateau-high-gap12-1min | duraISFminutes | 16 / 20 | 232.0000 | 232.0000 / 0.0000 | 240.0000 / 10.0000 | G |
| plateau-high-gap12-1min | duraISFaverage | 18 / 20 | 1.5942 | 179.9058 / 181.5000 | 179.9217 / 180.6667 | G |
| plateau-high-gap12-1min | dura_ISF | 18 / 20 | 1.5784 | 2.5784 / 1.0000 | 2.5984 / 1.0672 | B |
| plateau-high-gap12-1min | variable_sens | 11 / 20 | 17.0000 | 25.0000 / 42.0000 | 25.0000 / 42.0000 | B |
| meal-rise-duplicates-1min | duraISFminutes | 35 / 35 | 212.0000 | 212.0000 / 0.0000 | 4.0000 / 0.0000 | C |
| meal-rise-duplicates-1min | duraISFaverage | 35 / 35 | 11.5391 | 100.4609 / 112.0000 | 173.6667 / 181.0000 | C |
| meal-rise-duplicates-1min | dura_ISF | 3 / 35 | 0.0081 | 1.0081 / 1.0000 | 1.0000 / 1.0000 | B |

Causes:

- **A**: dura on raw 1 min readings (port) vs 5 min buckets (3.2.1): 3.2.1 ends at the oldest whole bucket, minutes in steps of 5
- **B**: follows from duraISFminutes / duraISFaverage
- **C**: dura on raw 1 min readings (port) vs 5 min buckets (3.2.1): the 5 % band average moves with every reading, so the port's plateau runs longer
- **D**: dura on raw 1 min readings (port) vs 5 min buckets (3.2.1): 5x more readings, one noisy reading outside the 5 % band ends the port's plateau earlier
- **E**: raw-fit switch after the gap: 3.2.1 fits raw readings only when the 3 newest span < 3 min, the port when they span < 8 min; for the 2 readings after the gap 3.2.1 fits the buckets, the port the raw readings
- **F**: follows from the parabola
- **G**: dura gap rule (> 13 min): the port measures the 12 min hole between real readings and goes on, 3.2.1 skips 2 gap-filled buckets (15 min) and stops

Values equal on both sides:

| scenario | series | readings | equal values |
| --- | --- | --- | --- |
| flat-1min | 110 mg/dL flat | 31 | glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2, bgAcceleration, corrSqu, duraISFaverage, acce_ISF, bg_ISF, pp_ISF |
| steady-rise-1min | +1 mg/dL/min for 60 min, 110 to 170 | 31 | glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2, bgAcceleration, corrSqu, acce_ISF, bg_ISF, pp_ISF, variable_sens |
| steady-fall-1min | -1 mg/dL/min for 60 min, 200 to 140 | 31 | glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2, bgAcceleration, corrSqu, acce_ISF, bg_ISF, pp_ISF, variable_sens |
| meal-rise-1min | accelerating rise for 45 min, 100 to 181 | 31 | glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2, bgAcceleration, corrSqu, acce_ISF, bg_ISF, pp_ISF, variable_sens |
| plateau-high-1min | 180 mg/dL with a slow 3 mg/dL wave | 31 | glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2, bgAcceleration, corrSqu, acce_ISF, bg_ISF, pp_ISF, variable_sens |
| noisy-1min | 140 mg/dL drifting up, 6 mg/dL noise | 31 | glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2, bgAcceleration, corrSqu, acce_ISF, bg_ISF, pp_ISF |
| flat-5min | 110 mg/dL flat | 7 | all 17 |
| steady-rise-5min | +1 mg/dL/min for 60 min, 110 to 170 | 7 | all 17 |
| steady-fall-5min | -1 mg/dL/min for 60 min, 200 to 140 | 7 | all 17 |
| meal-rise-5min | accelerating rise for 45 min, 100 to 181 | 7 | all 17 |
| plateau-high-5min | 180 mg/dL with a slow 3 mg/dL wave | 7 | all 17 |
| noisy-5min | 140 mg/dL drifting up, 6 mg/dL noise | 7 | all 17 |
| steady-rise-exact-1min | steady rise, timestamps exactly 60 s apart | 31 | glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2, bgAcceleration, corrSqu, acce_ISF, bg_ISF, pp_ISF, variable_sens |
| meal-rise-gap6-1min | meal rise, no readings between 18 and 12 minutes before the end | 26 | glucose, delta, shortAvgDelta, longAvgDelta, bg_ISF, pp_ISF, variable_sens |
| meal-rise-gap12-1min | meal rise, no readings between 24 and 12 minutes before the end | 20 | glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2, bgAcceleration, corrSqu, acce_ISF, bg_ISF, pp_ISF, variable_sens |
| plateau-high-gap12-1min | high plateau, no readings between 24 and 12 minutes before the end | 20 | glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2, bgAcceleration, corrSqu, acce_ISF, bg_ISF, pp_ISF |
| meal-rise-duplicates-1min | meal rise, every 7th reading arrives twice 8 s apart | 35 | glucose, delta, shortAvgDelta, longAvgDelta, parabolaMinutes, a0, a1, a2, bgAcceleration, corrSqu, acce_ISF, bg_ISF, pp_ISF, variable_sens |

## 2. Upstream golden tests the port had dropped

Re-added from `upstream/3.4.2.6+aisf3.2.1` (`GlucoseStatusTestAutoIsf`, `OpenAPSAutoISFPluginTest`), each run
on the 3.2.1 copy and on the port. Tests: `LibreGoldenTest`, `ActivityAndExerciseTest`.

| upstream test | value | upstream and 3.2.1 copy | port |
| --- | --- | --- | --- |
| calculateValidLibreGlucoseStatusAutoIsf | glucose, 3 deltas, date, parabolaMinutes, deltaPl, deltaPn, bgAcceleration, a0, a1, a2, corrSqu | upstream values | the same values |
| calculateValidLibreGlucoseStatusAutoIsf | duraISFminutes | 35 | 11 (dura on the raw readings) |
| calculateValidLibreGlucoseStatusAutoIsf | duraISFaverage | 221.5 | 116.1667 (dura on the raw readings) |
| calculateValidGlucoseStatusWith10mGap | all 10 asserted values | upstream values | the same values |
| early15mGapShouldReturnNoFit | corrSqu | 0 | 0 |
| recentCalibrationShouldReturnNoFit | corrSqu | 0 | 0.9430: the port has no Libre calibration (removed in e1969ebecf), so it fits |
| activityMonitor | all 5 cases | 1.0 | 1.0 |
| withinISFLimitsTest, incl. the "Activity mode" line | 6 cases, Activity mode 0.35 | upstream values | the same values |

The upstream "Activity mode" line keeps exercise mode on, so it takes the exercise branch again and does not
test the activity branch. The new test `withinISFlimits activity, inactivity and resistance branches` (not
upstream, section 3) reaches those branches one at a time.

The upstream Libre fixture's raw readings (113..124 mg/dL) are not the series its buckets were made from
(214..228 mg/dL), so the size of the dura difference there only shows which data each version measures on.
Section 1 measures it on consistent series.

## 3. Activity monitor and sensitivity ratio

Test: `ActivityAndExerciseTest`.

**Activity monitor ratio, same steps (activity scale 0.5, inactivity scale 1.5, idle 22-6 h)**

| case | port | 3.2.1 |
| --- | --- | --- |
| activity: 400 steps in the last 5 min | 0.850 | 0.850 |
| partial activity: 250 steps in the last 5 min | 0.925 | 0.925 |
| activity: 1600 steps in 30 min | 0.850 | 0.850 |
| inactivity: 20 steps in 60 min | 1.300 | 1.300 |
| partial inactivity: 150 steps in 60 min | 1.150 | 1.150 |
| neutral: 400 steps in 60 min | 1.000 | 1.000 |
| inactivity, but bg below target | 1.000 | 1.000 |
| inactivity in sleeping hours (23 h, ignore overnight) | 1.000 | 1.000 |
| activity with a temp target | 1.000 | 1.000 |
| inactivity 30 min after app start | 1.000 | 1.000 |
| phone not carried, phone steps | 1.000 | 1.000 |
| phone not carried, 400 watch steps (port only: watch source) | 0.850 | 1.000 |

**variable_sens (mg/dL/U) for temp targets and activity, flat 110 mg/dL, profile ISF 50**

| case | port | 3.2.1 | port - 3.2.1 |
| --- | --- | --- | --- |
| no temp target, autosens 1.0 | 41.7 | 41.7 | 0.0 |
| no temp target, autosens 0.8 | 41.7 | 41.7 | 0.0 |
| exercise: TT 120, high TT raises sens | 74.3 | 74.3 | 0.0 |
| exercise: TT 140 | 98.0 | 98.0 | 0.0 |
| exercise: TT 100 (above normal target 99) | 42.5 | 42.5 | 0.0 |
| TT 120, high TT raises sens off | 54.9 | 54.9 | 0.0 |
| resistance: TT 80, low TT lowers sens | 23.8 | 23.8 | 0.0 |
| TT 5.5 mmol/L as each version stores it (port 99.0857, 3.2.1 99.0), autosens 0.8 | 41.0 | 40.9 | 0.1 |
| activity 0.85, autosens 1.0 | 49.0 | 49.0 | 0.0 |
| activity 0.85, autosens 0.8 | 52.1 | 49.0 | 3.1 |
| inactivity 1.3, autosens 1.0 | 34.7 | 32.1 | 2.6 |
| inactivity 1.3, autosens 0.7 | 59.5 | 32.1 | 27.4 |
| inactivity 1.3, autosens 1.1 | 34.7 | 32.1 | 2.6 |

The port caps the activity ratio with autosens (`activitySensitivityRatio`, issue #2 on blaqone/AAPS-autoISF):
on activity the smaller of the two, on inactivity autosens when it is below 1, else the larger of the two
but at most autosens max. 3.2.1 uses the activity ratio alone. The 0.1 for the 5.5 mmol/L temp target is the
target value itself (99.0857 against 99.0 mg/dL).

**withinISFlimits per branch, autoISF_min 0.7, autoISF_max 1.2 (not upstream)**

Each flag on its own, all other flags off. The last column is what the no-flag branch would give (the larger
of limited lift and sensitivity ratio when the limited lift is at least 1, else the smaller), so a case that
took the wrong branch would fail. The first row is the control.

| case | port | 3.2.1 | no-flag branch would give |
| --- | --- | --- | --- |
| no flag: lift 0.5 limited to 0.7, sens 0.5 | 0.500 | 0.500 | 0.500 |
| activity: lift 0.5 limited to 0.7, sens 0.5 | 0.350 | 0.350 | 0.500 |
| activity: lift 1.0, sens 0.85 | 0.850 | 0.850 | 1.000 |
| inactivity: lift 1.7 limited to 1.2, sens 1.3 | 1.560 | 1.560 | 1.300 |
| inactivity: lift 1.1, sens 1.15 | 1.265 | 1.265 | 1.150 |
| resistance: lift 1.7 limited to 1.2, sens 1.5 | 1.800 | 1.800 | 1.500 |

The branches themselves are equal on both sides; the activity difference above comes from the sensitivity
ratio that goes into them.

## 4. Loop cadence on 1 minute readings

The real `PostCalculationRunner` gate of the port against the 3.4.2.6 rule (`InvokeLoopWorker`: every new
reading runs the loop). Minutes 0 to 12. Marks: R = loop run, S = loop run in which an SMB is possible,
x = no run although an SMB would have been allowed at that reading, - = no run. "SMB possible" is each
version's own rule: port `SmbIntervalGate` (last bolus at least SMB interval - 6 s ago), 3.4 the 3.2.1
determine_basal rule (more than SMB interval - 6 s ago). "run + n s" = the SMB is recorded n seconds after
the gate of the run that decided it. Test: `LoopCadenceTableTest`.

Updated in round 2 (track loop-timing): the tables below are measured with the `DOSING:` fix of
`DOSING_REVIEW_R2.md` (1), which makes the gate ask `SmbIntervalGate` itself. The round 1 tables (without the
fix) and the before/after comparison are in that section. Rows for loop interval 2 and the bolus delays 35 and
36 s were added.

| loop interval | SMB interval | event | bolus | port | 3.4.2.6 | runs port / 3.4 | S port / 3.4 | x port |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 1 | one SMB, by the run at minute 0 | run + 0 s | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 13 / 13 | 0 |
| 1 | 2 | one SMB, by the run at minute 0 | run + 0 s | `S R S S S S S S S S S S S` | `S R S S S S S S S S S S S` | 13 / 13 | 12 / 12 | 0 |
| 1 | 3 | one SMB, by the run at minute 0 | run + 0 s | `S R R S S S S S S S S S S` | `S R R S S S S S S S S S S` | 13 / 13 | 11 / 11 | 0 |
| 1 | 1 | one SMB, by the run at minute 0 | run + 3 s | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 13 / 13 | 0 |
| 1 | 2 | one SMB, by the run at minute 0 | run + 3 s | `S R S S S S S S S S S S S` | `S R S S S S S S S S S S S` | 13 / 13 | 12 / 12 | 0 |
| 1 | 3 | one SMB, by the run at minute 0 | run + 3 s | `S R R S S S S S S S S S S` | `S R R S S S S S S S S S S` | 13 / 13 | 11 / 11 | 0 |
| 1 | 1 | one SMB, by the run at minute 0 | run + 10 s | `S - S S S S S S S S S S S` | `S R S S S S S S S S S S S` | 12 / 13 | 12 / 12 | 0 |
| 1 | 2 | one SMB, by the run at minute 0 | run + 10 s | `S R - S S S S S S S S S S` | `S R R S S S S S S S S S S` | 12 / 13 | 11 / 11 | 0 |
| 1 | 3 | one SMB, by the run at minute 0 | run + 10 s | `S R R - S S S S S S S S S` | `S R R R S S S S S S S S S` | 12 / 13 | 10 / 10 | 0 |
| 1 | 1 | SMB on every possible run | run + 0 s | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 13 / 13 | 0 |
| 1 | 1 | SMB on every possible run | run + 3 s | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 13 / 13 | 0 |
| 1 | 2 | SMB on every possible run | run + 3 s | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | 13 / 13 | 7 / 7 | 0 |
| 1 | 3 | SMB on every possible run | run + 3 s | `S R R S R R S R R S R R S` | `S R R S R R S R R S R R S` | 13 / 13 | 5 / 5 | 0 |
| 1 | 1 | SMB on every possible run | run + 10 s | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 13 | 7 / 7 | 0 |
| 1 | 2 | SMB on every possible run | run + 10 s | `S R - S R - S R - S R - S` | `S R R S R R S R R S R R S` | 9 / 13 | 5 / 5 | 0 |
| 1 | 3 | SMB on every possible run | run + 10 s | `S R R - S R R - S R R - S` | `S R R R S R R R S R R R S` | 10 / 13 | 4 / 4 | 0 |
| 1 | 1 | one manual bolus in minute 0, no SMB | at 0:23 | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 13 / 13 | 0 |
| 1 | 3 | one manual bolus in minute 0, no SMB | at 0:23 | `S R R S S S S S S S S S S` | `S R R S S S S S S S S S S` | 13 / 13 | 11 / 11 | 0 |
| 1 | 1 | one manual bolus in minute 0, no SMB | at 0:30 | `S - S S S S S S S S S S S` | `S R S S S S S S S S S S S` | 12 / 13 | 12 / 12 | 0 |
| 1 | 2 | one manual bolus in minute 0, no SMB | at 0:30 | `S R - S S S S S S S S S S` | `S R R S S S S S S S S S S` | 12 / 13 | 11 / 11 | 0 |
| 1 | 3 | one manual bolus in minute 0, no SMB | at 0:30 | `S R R - S S S S S S S S S` | `S R R R S S S S S S S S S` | 12 / 13 | 10 / 10 | 0 |
| 1 | 1 | one manual bolus in minute 0, no SMB | at 0:55 | `S - S S S S S S S S S S S` | `S R S S S S S S S S S S S` | 12 / 13 | 12 / 12 | 0 |
| 1 | 3 | one manual bolus in minute 0, no SMB | at 0:55 | `S R R - S S S S S S S S S` | `S R R R S S S S S S S S S` | 12 / 13 | 10 / 10 | 0 |
| 1 | 1 | one manual bolus in minute 0, no SMB | at 0:56 | `S R S S S S S S S S S S S` | `S R S S S S S S S S S S S` | 13 / 13 | 12 / 12 | 0 |
| 1 | 3 | one manual bolus in minute 0, no SMB | at 0:56 | `S R R R S S S S S S S S S` | `S R R R S S S S S S S S S` | 13 / 13 | 10 / 10 | 0 |
| 2 | 1 | one SMB, by the run at minute 0 | run + 0 s | `S x S x S x S x S x S x S` | `S S S S S S S S S S S S S` | 7 / 13 | 7 / 13 | 6 |
| 2 | 3 | one SMB, by the run at minute 0 | run + 0 s | `S - - S x S x S x S x S x` | `S R R S S S S S S S S S S` | 6 / 13 | 6 / 11 | 5 |
| 2 | 2 | SMB on every possible run | run + 3 s | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 13 | 7 / 7 | 0 |
| 2 | 3 | SMB on every possible run | run + 3 s | `S - - S - - S - - S - - S` | `S R R S R R S R R S R R S` | 5 / 13 | 5 / 5 | 0 |
| 2 | 3 | SMB on every possible run | run + 10 s | `S - - - S - - - S - - - S` | `S R R R S R R R S R R R S` | 4 / 13 | 4 / 4 | 0 |
| 2 | 3 | one manual bolus in minute 0, no SMB | at 0:55 | `S - - - S x S x S x S x S` | `S R R R S S S S S S S S S` | 6 / 13 | 6 / 10 | 4 |
| 5 | 1 | one SMB, by the run at minute 0 | run + 0 s | `S x x x x S x x x x S x x` | `S S S S S S S S S S S S S` | 3 / 13 | 3 / 13 | 10 |
| 5 | 3 | one SMB, by the run at minute 0 | run + 0 s | `S - - x x S x x x x S x x` | `S R R S S S S S S S S S S` | 3 / 13 | 3 / 11 | 8 |
| 5 | 3 | SMB on every possible run | run + 10 s | `S - - - x S - - - x S - -` | `S R R R S R R R S R R R S` | 3 / 13 | 3 / 4 | 2 |
| 5 | 1 | one manual bolus in minute 0, no SMB | at 0:30 | `S - x x x S x x x x S x x` | `S R S S S S S S S S S S S` | 3 / 13 | 3 / 12 | 9 |
| 5 | 3 | one manual bolus in minute 0, no SMB | at 0:30 | `S - - - x S x x x x S x x` | `S R R R S S S S S S S S S` | 3 / 13 | 3 / 10 | 7 |

**Loop interval 1, SMB on every possible run, by the delay from the gate of a run to the record of its SMB**

| SMB interval | SMB recorded after the run (s) | port | 3.4.2.6 | S port / 3.4 | x port |
| --- | --- | --- | --- | --- | --- |
| 1 | 0 | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 0 |
| 1 | 1 | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 0 |
| 1 | 2 | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 0 |
| 1 | 3 | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 0 |
| 1 | 4 | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 0 |
| 1 | 5 | `S S S S S S S S S S S S S` | `S S S S S S S S S S S S S` | 13 / 13 | 0 |
| 1 | 6 | `S S S S S S S S S S S S S` | `S R S R S R S R S R S R S` | 13 / 7 | 0 |
| 1 | 7 | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 1 | 8 | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 1 | 10 | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 1 | 20 | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 1 | 29 | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 1 | 30 | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 1 | 35 | `S - S - S - S - S - S - S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 1 | 36 | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 2 | 0 | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 2 | 1 | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 2 | 2 | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 2 | 3 | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 2 | 4 | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 2 | 5 | `S R S R S R S R S R S R S` | `S R S R S R S R S R S R S` | 7 / 7 | 0 |
| 2 | 6 | `S R S R S R S R S R S R S` | `S R R S R R S R R S R R S` | 7 / 5 | 0 |
| 2 | 7 | `S R - S R - S R - S R - S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 2 | 8 | `S R - S R - S R - S R - S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 2 | 10 | `S R - S R - S R - S R - S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 2 | 20 | `S R - S R - S R - S R - S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 2 | 29 | `S R - S R - S R - S R - S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 2 | 30 | `S R - S R - S R - S R - S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 2 | 35 | `S R - S R - S R - S R - S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 2 | 36 | `S R R S R R S R R S R R S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 3 | 0 | `S R R S R R S R R S R R S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 3 | 1 | `S R R S R R S R R S R R S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 3 | 2 | `S R R S R R S R R S R R S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 3 | 3 | `S R R S R R S R R S R R S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 3 | 4 | `S R R S R R S R R S R R S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 3 | 5 | `S R R S R R S R R S R R S` | `S R R S R R S R R S R R S` | 5 / 5 | 0 |
| 3 | 6 | `S R R S R R S R R S R R S` | `S R R R S R R R S R R R S` | 5 / 4 | 0 |
| 3 | 7 | `S R R - S R R - S R R - S` | `S R R R S R R R S R R R S` | 4 / 4 | 0 |
| 3 | 8 | `S R R - S R R - S R R - S` | `S R R R S R R R S R R R S` | 4 / 4 | 0 |
| 3 | 10 | `S R R - S R R - S R R - S` | `S R R R S R R R S R R R S` | 4 / 4 | 0 |
| 3 | 20 | `S R R - S R R - S R R - S` | `S R R R S R R R S R R R S` | 4 / 4 | 0 |
| 3 | 29 | `S R R - S R R - S R R - S` | `S R R R S R R R S R R R S` | 4 / 4 | 0 |
| 3 | 30 | `S R R - S R R - S R R - S` | `S R R R S R R R S R R R S` | 4 / 4 | 0 |
| 3 | 35 | `S R R - S R R - S R R - S` | `S R R R S R R R S R R R S` | 4 / 4 | 0 |
| 3 | 36 | `S R R R S R R R S R R R S` | `S R R R S R R R S R R R S` | 4 / 4 | 0 |

What the two tables show, loop interval 1:

- No delay makes the port drop a run in which `SmbIntervalGate` allows an SMB at the trigger's moment: column "x
  port" is 0 in every loop interval 1 row (the APS decides a few seconds later, see section 4b, "Limits of the
  model"). For a delay of 0 to 5 s the port has as many SMB-capable runs as 3.4.
- At exactly 6 s the port allows the SMB and 3.4 does not (`>=` against `>`, the gate's own rule), so the port has
  more SMB-capable runs there (13 against 7 with SMB interval 1). In real time this tie is 1 ms wide.
- A bolus recorded 7 to 35 s after the gate: the port leaves out the next run, in which no SMB is allowed (the
  gate opens within 30 s after it); 3.4 runs it (R). From 36 s on the port runs it too. Before the fix the window
  was 1 to 29 s (and 1 to 6 s of it were x).
- A left-out run also sets no temp basal.

With loop interval 2 the x come from the loop interval itself (a reading 1 min after a run never runs). With loop
interval 5 the port runs on every 5th reading; the SMB rule of the gate is not reached (tables unchanged by the
fix).

### Finding of round 1, fixed in round 2

`isLoopRunDue` (`workflow/src/commonMain/kotlin/app/aaps/workflow/PostCalculationRunner.kt`) left a run out when
`smbFreeAt = lastBolusTime + smbInterval` was after `now` and less than `loopInterval - 30 s` after it, without
the 6 s tolerance of `SmbIntervalGate.tooSoon`. The gate is from the community port (`blaqone/aaps4-autoisf`);
the 4.0.0 tag and `nightscout/dev` have no loop interval gate. Fixed by the `DOSING:` commit of track loop-timing
(`LoopTriggerSmbRule`, `DOSING_REVIEW_R2.md` (1)); `LoopTriggerSmbGateAgreementTest` pins that the gate and
`SmbIntervalGate` agree for every second.

How often a real run falls into each window depends on the time from the gate to the bolus record (for
Omnipod DASH the driver's history entry, created after determine_basal and the temp basal command of the
same run) minus the change in calculation delay between the two runs. That time was not measured here.

## 4b. Loop cadence at reading jitter, loop interval 1 (round 2)

The port's real trigger (`PostCalculationRunner`, with the round 2 fix) against the 3.4.2.6 kusi trigger
(`InvokeLoopWorker`: a calculation started by a new reading loops when the newest reading is newer than the last
looped one and less than 9 min old), 60 minutes per scenario. Both builds share the scheduling of calculations
(`HistoryChangeScheduler`: 5 s debounce, changes merged while waiting, a calculation waits for the running one),
so it is modelled once: the trigger comes 15 s after a calculation starts, the calculation ends 5 s later.
Database changes: readings, SMB records (`bolus +n s` after the trigger of the run that decided the SMB), and in
two scenarios a change that is not a reading. SMB in every run in which the build's own rule allows one; a run
whose trigger comes while an earlier SMB is decided but not recorded yet allows none in either build. Test:
`LoopJitterCadenceTest` (analysis only, no production change); one log per scenario and setting in
`kusi/replay/build/replay-results/steps/loop-jitter/`.

Columns: runs, S = runs in which an SMB is allowed, x = calculations in which the port left out an unused reading
although `SmbIntervalGate` allowed an SMB, port runs from a calculation that no reading started, readings looped
by one build only, longest time between two runs.

| readings | setting | n | runs port / 3.4 | S port / 3.4 | x port | port runs not started by a reading | readings looped by 3.4 only | by the port only | longest gap between runs (s) port / 3.4 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| a reading every 60 s (control) | SMB 1 min, bolus +3.5 s | 61 | 61 / 61 | 61 / 61 | 0 | 0 | 0 | 0 | 60 / 60 |
| a reading every 60 s (control) | SMB 1 min, bolus +10.5 s | 61 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 120 / 60 |
| a reading every 60 s (control) | SMB 1 min, bolus +20.5 s | 61 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 120 / 60 |
| a reading every 60 s (control) | SMB 1 min, bolus +30.5 s | 61 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 120 / 70 |
| a reading every 60 s (control) | SMB 3 min, bolus +3.5 s | 61 | 61 / 61 | 21 / 21 | 0 | 0 | 0 | 0 | 60 / 60 |
| a reading every 60 s (control) | SMB 3 min, bolus +20.5 s | 61 | 46 / 61 | 16 / 16 | 0 | 0 | 15 | 0 | 120 / 60 |
| a reading every 60 s (control) | SMB off | 61 | 61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 60 / 60 |
| readings 50 s and 70 s apart, alternating | SMB 1 min, bolus +3.5 s | 61 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 120 / 70 |
| readings 50 s and 70 s apart, alternating | SMB 1 min, bolus +10.5 s | 61 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 120 / 69 |
| readings 50 s and 70 s apart, alternating | SMB 1 min, bolus +20.5 s | 61 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 120 / 60 |
| readings 50 s and 70 s apart, alternating | SMB 1 min, bolus +30.5 s | 61 | 61 / 61 | 31 / 31 | 0 | 0 | 0 | 0 | 70 / 70 |
| readings 50 s and 70 s apart, alternating | SMB 3 min, bolus +3.5 s | 61 | 46 / 61 | 16 / 16 | 0 | 0 | 15 | 0 | 120 / 70 |
| readings 50 s and 70 s apart, alternating | SMB 3 min, bolus +20.5 s | 61 | 46 / 61 | 16 / 16 | 0 | 0 | 15 | 0 | 120 / 70 |
| readings 50 s and 70 s apart, alternating | SMB off | 61 | 61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 70 / 70 |
| readings 50 to 70 s apart, random (seed 20261127) | SMB 1 min, bolus +3.5 s | 61 | 44 / 61 | 44 / 44 | 0 | 0 | 17 | 0 | 122 / 70 |
| readings 50 to 70 s apart, random (seed 20261127) | SMB 1 min, bolus +10.5 s | 61 | 35 / 61 | 35 / 35 | 0 | 0 | 26 | 0 | 133 / 70 |
| readings 50 to 70 s apart, random (seed 20261127) | SMB 1 min, bolus +20.5 s | 61 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 140 / 70 |
| readings 50 to 70 s apart, random (seed 20261127) | SMB 1 min, bolus +30.5 s | 61 | 37 / 61 | 31 / 31 | 0 | 0 | 24 | 0 | 140 / 70 |
| readings 50 to 70 s apart, random (seed 20261127) | SMB 3 min, bolus +3.5 s | 61 | 51 / 61 | 17 / 17 | 0 | 0 | 10 | 0 | 124 / 70 |
| readings 50 to 70 s apart, random (seed 20261127) | SMB 3 min, bolus +20.5 s | 61 | 46 / 61 | 16 / 16 | 0 | 0 | 15 | 0 | 140 / 70 |
| readings 50 to 70 s apart, random (seed 20261127) | SMB off | 61 | 61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 70 / 70 |
| timestamps every 60 s, each arrives 0 to 20 s late, random (seed 42) | SMB 1 min, bolus +3.5 s | 61 | 42 / 61 | 42 / 42 | 0 | 0 | 19 | 0 | 128 / 77 |
| timestamps every 60 s, each arrives 0 to 20 s late, random (seed 42) | SMB 1 min, bolus +10.5 s | 61 | 34 / 61 | 34 / 34 | 0 | 0 | 27 | 0 | 132 / 72 |
| timestamps every 60 s, each arrives 0 to 20 s late, random (seed 42) | SMB 1 min, bolus +20.5 s | 61 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 133 / 78 |
| timestamps every 60 s, each arrives 0 to 20 s late, random (seed 42) | SMB 1 min, bolus +30.5 s | 61 | 40 / 61 | 31 / 31 | 0 | 0 | 21 | 0 | 136 / 78 |
| timestamps every 60 s, each arrives 0 to 20 s late, random (seed 42) | SMB 3 min, bolus +3.5 s | 61 | 54 / 61 | 18 / 18 | 0 | 0 | 7 | 0 | 134 / 78 |
| timestamps every 60 s, each arrives 0 to 20 s late, random (seed 42) | SMB 3 min, bolus +20.5 s | 61 | 47 / 61 | 16 / 16 | 0 | 0 | 14 | 0 | 134 / 78 |
| timestamps every 60 s, each arrives 0 to 20 s late, random (seed 42) | SMB off | 61 | 61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 78 / 78 |
| every 60 s, every 7th reading followed by a second one 8 s later | SMB 1 min, bolus +3.5 s | 70 | 61 / 70 | 61 / 61 | 0 | 0 | 9 | 0 | 60 / 60 |
| every 60 s, every 7th reading followed by a second one 8 s later | SMB 1 min, bolus +10.5 s | 70 | 35 / 70 | 35 / 35 | 0 | 0 | 35 | 0 | 120 / 60 |
| every 60 s, every 7th reading followed by a second one 8 s later | SMB 1 min, bolus +20.5 s | 70 | 44 / 70 | 35 / 35 | 0 | 0 | 26 | 0 | 120 / 60 |
| every 60 s, every 7th reading followed by a second one 8 s later | SMB 1 min, bolus +30.5 s | 70 | 31 / 65 | 31 / 31 | 0 | 0 | 34 | 0 | 120 / 70 |
| every 60 s, every 7th reading followed by a second one 8 s later | SMB 3 min, bolus +3.5 s | 70 | 61 / 70 | 21 / 21 | 0 | 0 | 9 | 0 | 60 / 60 |
| every 60 s, every 7th reading followed by a second one 8 s later | SMB 3 min, bolus +20.5 s | 70 | 61 / 70 | 18 / 18 | 0 | 0 | 9 | 0 | 80 / 60 |
| every 60 s, every 7th reading followed by a second one 8 s later | SMB off | 70 | 61 / 70 | 0 / 0 | 0 | 0 | 9 | 0 | 60 / 60 |
| every 60 s, every 7th reading followed by a second one 3 s later | SMB 1 min, bolus +3.5 s | 70 | 61 / 61 | 61 / 61 | 0 | 0 | 0 | 0 | 60 / 60 |
| every 60 s, every 7th reading followed by a second one 3 s later | SMB 1 min, bolus +10.5 s | 70 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 120 / 60 |
| every 60 s, every 7th reading followed by a second one 3 s later | SMB 1 min, bolus +20.5 s | 70 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 120 / 60 |
| every 60 s, every 7th reading followed by a second one 3 s later | SMB 1 min, bolus +30.5 s | 70 | 31 / 61 | 31 / 31 | 0 | 0 | 30 | 0 | 120 / 70 |
| every 60 s, every 7th reading followed by a second one 3 s later | SMB 3 min, bolus +3.5 s | 70 | 61 / 61 | 21 / 21 | 0 | 0 | 0 | 0 | 60 / 60 |
| every 60 s, every 7th reading followed by a second one 3 s later | SMB 3 min, bolus +20.5 s | 70 | 46 / 61 | 16 / 16 | 0 | 0 | 15 | 0 | 120 / 60 |
| every 60 s, every 7th reading followed by a second one 3 s later | SMB off | 70 | 61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 60 / 60 |
| every 60 s, after every 7th reading an extra one 50 s later (10 s before the next) | SMB 1 min, bolus +3.5 s | 70 | 53 / 70 | 53 / 53 | 0 | 0 | 17 | 0 | 110 / 60 |
| every 60 s, after every 7th reading an extra one 50 s later (10 s before the next) | SMB 1 min, bolus +10.5 s | 70 | 35 / 70 | 35 / 35 | 0 | 0 | 35 | 0 | 120 / 60 |
| every 60 s, after every 7th reading an extra one 50 s later (10 s before the next) | SMB 1 min, bolus +20.5 s | 70 | 31 / 66 | 31 / 31 | 0 | 0 | 35 | 0 | 130 / 60 |
| every 60 s, after every 7th reading an extra one 50 s later (10 s before the next) | SMB 1 min, bolus +30.5 s | 70 | 35 / 70 | 31 / 31 | 0 | 0 | 35 | 0 | 130 / 70 |
| every 60 s, after every 7th reading an extra one 50 s later (10 s before the next) | SMB 3 min, bolus +3.5 s | 70 | 55 / 70 | 19 / 19 | 0 | 0 | 15 | 0 | 120 / 60 |
| every 60 s, after every 7th reading an extra one 50 s later (10 s before the next) | SMB 3 min, bolus +20.5 s | 70 | 46 / 68 | 16 / 16 | 0 | 0 | 22 | 0 | 130 / 60 |
| every 60 s, after every 7th reading an extra one 50 s later (10 s before the next) | SMB off | 70 | 61 / 70 | 0 / 0 | 0 | 0 | 9 | 0 | 70 / 60 |
| every 60 s, no readings from minute 21 to 25 (6 min gap) | SMB 1 min, bolus +3.5 s | 56 | 56 / 56 | 56 / 56 | 0 | 0 | 0 | 0 | 360 / 360 |
| every 60 s, no readings from minute 21 to 25 (6 min gap) | SMB 1 min, bolus +10.5 s | 56 | 29 / 56 | 29 / 29 | 0 | 0 | 27 | 0 | 360 / 360 |
| every 60 s, no readings from minute 21 to 25 (6 min gap) | SMB 1 min, bolus +20.5 s | 56 | 29 / 56 | 29 / 29 | 0 | 0 | 27 | 0 | 360 / 360 |
| every 60 s, no readings from minute 21 to 25 (6 min gap) | SMB 1 min, bolus +30.5 s | 56 | 29 / 56 | 29 / 29 | 0 | 0 | 27 | 0 | 360 / 360 |
| every 60 s, no readings from minute 21 to 25 (6 min gap) | SMB 3 min, bolus +3.5 s | 56 | 56 / 56 | 19 / 19 | 0 | 0 | 0 | 0 | 360 / 360 |
| every 60 s, no readings from minute 21 to 25 (6 min gap) | SMB 3 min, bolus +20.5 s | 56 | 43 / 56 | 15 / 15 | 0 | 0 | 13 | 0 | 360 / 360 |
| every 60 s, no readings from minute 21 to 25 (6 min gap) | SMB off | 56 | 56 / 56 | 0 / 0 | 0 | 0 | 0 | 0 | 360 / 360 |
| every 60 s, no readings from minute 21 to 31 (12 min gap) | SMB 1 min, bolus +3.5 s | 50 | 50 / 50 | 50 / 50 | 0 | 0 | 0 | 0 | 720 / 720 |
| every 60 s, no readings from minute 21 to 31 (12 min gap) | SMB 1 min, bolus +10.5 s | 50 | 26 / 50 | 26 / 26 | 0 | 0 | 24 | 0 | 720 / 720 |
| every 60 s, no readings from minute 21 to 31 (12 min gap) | SMB 1 min, bolus +20.5 s | 50 | 26 / 50 | 26 / 26 | 0 | 0 | 24 | 0 | 720 / 720 |
| every 60 s, no readings from minute 21 to 31 (12 min gap) | SMB 1 min, bolus +30.5 s | 50 | 26 / 50 | 26 / 26 | 0 | 0 | 24 | 0 | 720 / 720 |
| every 60 s, no readings from minute 21 to 31 (12 min gap) | SMB 3 min, bolus +3.5 s | 50 | 50 / 50 | 17 / 17 | 0 | 0 | 0 | 0 | 720 / 720 |
| every 60 s, no readings from minute 21 to 31 (12 min gap) | SMB 3 min, bolus +20.5 s | 50 | 38 / 50 | 14 / 14 | 0 | 0 | 12 | 0 | 720 / 720 |
| every 60 s, no readings from minute 21 to 31 (12 min gap) | SMB off | 50 | 50 / 50 | 0 / 0 | 0 | 0 | 0 | 0 | 720 / 720 |
| 12 min gap; the 11 missed readings arrive 1 s apart after the live one at minute 32 | SMB 1 min, bolus +3.5 s | 61 | 50 / 50 | 50 / 50 | 0 | 0 | 0 | 0 | 721 / 721 |
| 12 min gap; the 11 missed readings arrive 1 s apart after the live one at minute 32 | SMB 1 min, bolus +10.5 s | 61 | 26 / 50 | 26 / 26 | 0 | 0 | 24 | 0 | 721 / 721 |
| 12 min gap; the 11 missed readings arrive 1 s apart after the live one at minute 32 | SMB 1 min, bolus +20.5 s | 61 | 26 / 50 | 26 / 26 | 0 | 0 | 24 | 0 | 721 / 721 |
| 12 min gap; the 11 missed readings arrive 1 s apart after the live one at minute 32 | SMB 1 min, bolus +30.5 s | 61 | 26 / 50 | 26 / 26 | 0 | 0 | 24 | 0 | 721 / 721 |
| 12 min gap; the 11 missed readings arrive 1 s apart after the live one at minute 32 | SMB 3 min, bolus +3.5 s | 61 | 50 / 50 | 17 / 17 | 0 | 0 | 0 | 0 | 721 / 721 |
| 12 min gap; the 11 missed readings arrive 1 s apart after the live one at minute 32 | SMB 3 min, bolus +20.5 s | 61 | 38 / 50 | 14 / 14 | 0 | 0 | 12 | 0 | 721 / 721 |
| 12 min gap; the 11 missed readings arrive 1 s apart after the live one at minute 32 | SMB off | 61 | 50 / 50 | 0 / 0 | 0 | 0 | 0 | 0 | 721 / 721 |
| every 60 s, a calculation takes 65 s (trigger 50 s after start, end 15 s later) | SMB 1 min, bolus +3.5 s | 61 | 57 / 57 | 57 / 57 | 0 | 0 | 0 | 0 | 65 / 65 |
| every 60 s, a calculation takes 65 s (trigger 50 s after start, end 15 s later) | SMB 1 min, bolus +10.5 s | 61 | 57 / 57 | 57 / 57 | 0 | 0 | 0 | 0 | 65 / 65 |
| every 60 s, a calculation takes 65 s (trigger 50 s after start, end 15 s later) | SMB 1 min, bolus +20.5 s | 61 | 29 / 57 | 29 / 29 | 0 | 0 | 28 | 0 | 130 / 65 |
| every 60 s, a calculation takes 65 s (trigger 50 s after start, end 15 s later) | SMB 1 min, bolus +30.5 s | 61 | 29 / 57 | 29 / 29 | 0 | 0 | 28 | 0 | 130 / 65 |
| every 60 s, a calculation takes 65 s (trigger 50 s after start, end 15 s later) | SMB 3 min, bolus +3.5 s | 61 | 57 / 57 | 19 / 19 | 0 | 0 | 0 | 0 | 65 / 65 |
| every 60 s, a calculation takes 65 s (trigger 50 s after start, end 15 s later) | SMB 3 min, bolus +20.5 s | 61 | 57 / 57 | 19 / 19 | 0 | 0 | 0 | 0 | 65 / 65 |
| every 60 s, a calculation takes 65 s (trigger 50 s after start, end 15 s later) | SMB off | 61 | 57 / 57 | 0 / 0 | 0 | 0 | 0 | 0 | 65 / 65 |
| every 60 s, a database change that is not a reading 25 s after every reading (5 s after its trigger) | SMB 1 min, bolus +3.5 s | 61 | 61 / 61 | 61 / 61 | 0 | 0 | 0 | 0 | 60 / 60 |
| every 60 s, a database change that is not a reading 25 s after every reading (5 s after its trigger) | SMB 1 min, bolus +10.5 s | 61 | 61 / 61 | 46 / 41 | 0 | 15 | 0 | 0 | 80 / 65 |
| every 60 s, a database change that is not a reading 25 s after every reading (5 s after its trigger) | SMB 1 min, bolus +20.5 s | 61 | 61 / 61 | 41 / 31 | 0 | 20 | 0 | 0 | 85 / 65 |
| every 60 s, a database change that is not a reading 25 s after every reading (5 s after its trigger) | SMB 1 min, bolus +30.5 s | 61 | 61 / 61 | 41 / 31 | 0 | 20 | 0 | 0 | 90 / 70 |
| every 60 s, a database change that is not a reading 25 s after every reading (5 s after its trigger) | SMB 3 min, bolus +3.5 s | 61 | 61 / 61 | 21 / 21 | 0 | 0 | 0 | 0 | 60 / 60 |
| every 60 s, a database change that is not a reading 25 s after every reading (5 s after its trigger) | SMB 3 min, bolus +20.5 s | 61 | 61 / 61 | 18 / 16 | 0 | 9 | 0 | 0 | 85 / 65 |
| every 60 s, a database change that is not a reading 25 s after every reading (5 s after its trigger) | SMB off | 61 | 61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 60 / 60 |
| every 60 s, a database change that is not a reading 40 s after every reading | SMB 1 min, bolus +3.5 s | 61 | 61 / 61 | 53 / 51 | 0 | 8 | 0 | 0 | 86 / 63 |
| every 60 s, a database change that is not a reading 40 s after every reading | SMB 1 min, bolus +10.5 s | 61 | 61 / 61 | 46 / 41 | 0 | 15 | 0 | 0 | 89 / 70 |
| every 60 s, a database change that is not a reading 40 s after every reading | SMB 1 min, bolus +20.5 s | 61 | 61 / 61 | 41 / 31 | 0 | 20 | 0 | 0 | 100 / 60 |
| every 60 s, a database change that is not a reading 40 s after every reading | SMB 1 min, bolus +30.5 s | 61 | 61 / 61 | 37 / 31 | 0 | 12 | 0 | 0 | 100 / 60 |
| every 60 s, a database change that is not a reading 40 s after every reading | SMB 3 min, bolus +3.5 s | 61 | 61 / 61 | 21 / 21 | 0 | 0 | 0 | 0 | 63 / 63 |
| every 60 s, a database change that is not a reading 40 s after every reading | SMB 3 min, bolus +20.5 s | 61 | 61 / 61 | 18 / 16 | 0 | 9 | 0 | 0 | 100 / 60 |
| every 60 s, a database change that is not a reading 40 s after every reading | SMB off | 61 | 61 / 61 | 0 / 0 | 0 | 0 | 0 | 0 | 60 / 60 |

**Where the port runs less often than 3.4** (in every row the left-out runs are runs in which no SMB is allowed at
the trigger: x is 0 in all 91 rows, and S is equal in every row without "other change"):

1. SMB rule of the trigger (section 4, the "-"): a reading whose trigger finds the SMB interval ending within the
   next 30 s is left out; 3.4 runs it without an SMB. With a reading every 60 s and SMB interval 1: 30 of 61
   readings for a bolus recorded 10.5, 20.5 or 30.5 s after the trigger, none at 3.5 s; SMB interval 3, 20.5 s:
   15 of 61. The longest time between two runs grows from 60 to 120 s. The temp basal decision of that reading
   comes with the next one.
2. Readings 50 to 70 s apart: the same rule hits more often, because a reading 50 s after the last run comes
   before the SMB interval is over. Alternating 50/70 s, SMB interval 1: 30 of 61 readings at 3.5, 10.5 and
   20.5 s (none at 30.5 s: then the interval ends more than 30 s after the 50 s reading); SMB interval 3: 15.
   Random 50 to 70 s: 17, 26, 30, 24 of 61 (SMB interval 1, bolus 3.5, 10.5, 20.5, 30.5 s), 10 and 15 (SMB
   interval 3). Longest time between runs 120 to 140 s against 60 to 70 s. Part of this comes from the round 2
   fix (upper edge of the skip window, 6 s later): alternating, SMB interval 3, +20.5 s: 15 lost readings with
   the fix, 0 without it (longest gap 120 against 70 s); random, SMB interval 3, +20.5 s: 15 against 12. Owner
   option (a) gives the values without the fix there (`DOSING_REVIEW_R2.md` (1)).
3. Readings that reach the database 0 to 20 s late (random): 19, 27, 30, 21 of 61 (SMB interval 1), 7 and 14
   (SMB interval 3). The trigger counts the SMB interval in wall time, its 30 s window ahead from its own
   trigger, so a late reading followed by an on-time one shortens the time between two triggers. Longest time
   between runs 128 to 136 s against 72 to 78 s. From the fix's upper edge: one reading each at SMB interval 1
   +30.5 s and SMB interval 3 +20.5 s (21 and 14 lost, against 20 and 13 without the fix).
4. A second reading 8 s after a reading (every 7th): the port never loops it (less than 30 s after the looped
   one, `READING_JITTER`), 3.4 does (as a run without SMB): 9 readings in 60 min with SMB off. The port can use
   it when the first one was left out by the SMB rule (SMB interval 3, 20.5 s: longest gap 80 s, against 120 s
   with no second readings).
5. An extra reading 10 s before the regular one (every 7th): the port loops one of the two, 3.4 both. SMB off:
   61 against 70 runs, longest gap 70 against 60 s. With SMB on, together with case 1: 53 against 70 (SMB
   interval 1, 3.5 s) and 46 against 68 (SMB interval 3, 20.5 s; 48 without the round 2 fix, its upper edge).
6. A calculation that takes longer than the reading interval (65 s): 57 of 61 readings are looped in both builds
   (one calculation picks up two readings now and then); beyond that only case 1 (SMB interval 1, 20.5 and
   30.5 s: 29 against 57).

**Where the port runs more often, or with an SMB where 3.4 has none**

7. A database change that is not a reading (a temp basal record, a treatment or profile from Nightscout) between
   two readings: when the trigger left a reading out (case 1), the next calculation started by any change loops
   it, once the SMB interval is over, and with an SMB allowed. 3.4 never loops a calculation that no reading
   started (issue #5066 in the port). The number of runs is the same (61 against 61), but the run of such a
   reading comes 25 or 40 s later than 3.4 runs it (the change comes 25 or 40 s after the reading), on a reading
   up to 45 or 60 s old (3.4: 20 to 34 s), and in it an SMB is allowed. Last two columns: the same rows without
   the round 2 fix (`0431e0736c^`, `LoopJitterCadenceTest` "trigger before and after the fix"):

   | other change | SMB interval, bolus | S port / 3.4 | runs moved to such a calculation | longest gap (s) port / 3.4 | S port without the round 2 fix | x without the fix |
   | --- | --- | --- | --- | --- | --- | --- |
   | 25 s after each reading | 1 min, 10.5 s | 46 / 41 | 15 | 80 / 65 | 41 | 20 |
   | 25 s after each reading | 1 min, 20.5 s | 41 / 31 | 20 | 85 / 65 | 41 | 0 |
   | 25 s after each reading | 1 min, 30.5 s | 41 / 31 | 20 | 90 / 70 | 37 | 12 |
   | 25 s after each reading | 3 min, 20.5 s | 18 / 16 | 9 | 85 / 65 | 18 | 0 |
   | 40 s after each reading | 1 min, 3.5 s | 53 / 51 | 8 | 86 / 63 | 53 | 0 |
   | 40 s after each reading | 1 min, 10.5 s | 46 / 41 | 15 | 89 / 70 | 46 | 0 |
   | 40 s after each reading | 1 min, 20.5 s | 41 / 31 | 20 | 100 / 60 | 41 | 0 |
   | 40 s after each reading | 1 min, 30.5 s | 37 / 31 | 12 | 100 / 60 | 31 | 0 |
   | 40 s after each reading | 3 min, 20.5 s | 18 / 16 | 9 | 100 / 60 | 16 | 14 |

   Up to a third more runs in which an SMB is allowed (41 against 31 per hour at SMB interval 1): the port's SMBs
   come closer to the SMB interval, 3.4's wait for the next reading after the interval. Each SMB is limited as
   before (maxSMBBasalMinutes, max IOB, delivery ratio, `SmbIntervalGate` in the loop and the queue) and computed
   with the IOB that includes the previous one; but in a rise the port can give more SMBs per hour than 3.4
   gave. Whether the owner's phone has such changes between readings (each run's own temp basal record is one)
   needs the logs; in this model a run's own temp basal record is not included.

   **Part caused by the round 2 `DOSING:` commit.** In 5 of these 9 rows the excess is the same without the fix:
   port behaviour (#5066 runs plus the SMB skip). In 4 rows the fix creates or enlarges it: 40 s, SMB 1, +30.5 s:
   31 -> 37 (3.4: 31) through the upper edge of the skip window (it moved 6 s later; owner option (a) gives 31);
   25 s, SMB 1, +10.5 s: 41 -> 46 (3.4: 41), 25 s, SMB 1, +30.5 s: 37 -> 41 (3.4: 31) and 40 s, SMB 3, +20.5 s:
   16 -> 18 (3.4: 16) through the lower edge: without the fix these rows reached or approached 3.4 only by
   leaving out 20, 12 and 14 SMB-capable readings per hour (option (a) keeps 46, 41, 18). Owner decision:
   `DOSING_REVIEW_R2.md` (1), "Owner decision before merging".
8. By code, not in the table: a calculation started by a reading that is stopped and replaced before it loops
   (profile switch, a settings change): the port loops the reading in the replacing calculation, also when the
   loop step itself was stopped before it stored a decision; 3.4 loses that reading until the next one
   (issue #5066; its loop step, once started, runs to its end).

**Equal in both builds**: readings less than 5 s apart (one calculation in both; second reading 3 s later:
equal apart from case 1), a reading during a running calculation (it waits in both), gaps of 6 and 12 minutes
(both loop the first reading after the gap; the 9 minute age limit is the same), a burst of backfilled older
readings after a gap (neither loops them), and every row with SMB off except cases 4 and 5.

**Possible but not seen in these runs**: an x of the port (an SMB-capable reading left out) through the 30 s
reading rule, when a reading less than 30 s after a looped one gets its trigger more than 30 s after that run
(late arrival plus a busy calculator) and the SMB interval ends in between. With owner option (b) (no SMB skip at
loop interval 1) the 30 s reading rule does cost SMB-capable readings in the pair-8s and early-extra-10s rows (x =
3 to 9 per hour, `DOSING_REVIEW_R2.md` (1)); the production rule avoids that by skipping the first reading.

**Limits of the model**: trigger delay 15 s and calculation end 5 s after it are assumptions (the phone's real
values, and the time from the trigger to the bolus record on Omnipod DASH, are not measured); the loop's wait
for an empty queue is reduced to "no SMB while one is in flight"; temp basal records of the runs are not
modelled; determine_basal is not run (S = SMB allowed by the interval rule, not an SMB given). S and x are taken
at the trigger's moment. The APS decides later (`LoopPlugin.invoke`: invoke mutex, running mode check, wait for an
empty queue, polled every second for up to 2 min while a pump command runs). With the APS d s after the trigger,
a run the trigger left out would have been allowed an SMB for a bolus d s wide (offsets 7 to 6 + d s at loop
interval 1, `LoopTriggerSmbGateAgreementTest`), so x = 0 holds for d = 0 only. d on the phone is not measured.

## 5. determine_basal end to end

The same inputs through the port's `DetermineBasalAutoISF` and through the 3.2.1 copy. "insulin next 30 min"
= SMB + 30 minutes of the temp basal the run sets, or of the profile basal when it sets none. Test:
`DetermineBasalReplayTest`.

| case | SMB port | SMB 3.2.1 | temp port | temp 3.2.1 | eventualBG port | eventualBG 3.2.1 | insulinReq port | insulinReq 3.2.1 | insulin next 30 min port | 3.2.1 | port - 3.2.1 | cause |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| baseline: BG 160 +4, IOB 2.5 | 0.20 | 0.20 | 0.00 for 30 min | 0.00 for 30 min | 261.00 | 261.00 | 0.48 | 0.48 | 0.200 | 0.200 | 0.000 | equal: SMB with a 30 min zero temp |
| short low temp: BG 120 +6, IOB 1.5 | 0.15 | 0.15 | 0.03 for 30 min | 0.97 for 30 min | 244.00 | 244.00 | 0.32 | 0.32 | 0.165 | 0.635 | -0.470 | smbLowTempReq inverted (upstream AAPS #5082): port basal * (30 - durationReq) / 30, 3.2.1 basal * durationReq / 30 |
| short low temp: BG 110 +0, IOB 0.5 | 0.05 | 0.05 | 0.60 for 30 min | 0.40 for 30 min | 116.00 | 116.00 | 0.12 | 0.12 | 0.350 | 0.250 | 0.100 | smbLowTempReq inverted (upstream AAPS #5082): port basal * (30 - durationReq) / 30, 3.2.1 basal * durationReq / 30 |
| short low temp, no SMB (insulinReq < 0): BG 120 +0, IOB 1.0 | none | none | 0.20 for 30 min | 0.80 for 30 min | 133.00 | 133.00 | -0.04 | -0.04 | 0.100 | 0.400 | -0.300 | smbLowTempReq inverted (upstream AAPS #5082): port basal * (30 - durationReq) / 30, 3.2.1 basal * durationReq / 30 |
| mmol profile: BG 160 +4, IOB 1.0 | 0.50 | 0.50 | 3.00 for 30 min | 3.00 for 30 min | 243.00 | 243.00 | 1.94 | 1.94 | 2.000 | 2.000 | 0.000 | mmol factor: port 18.01559 (ISF 50.4437, target 99.0857), 3.2.1 18.0 (ISF 50.4, target 99.0); equal after rounding here, see the sweep |
| mmol profile, short low temp: BG 120 +6, IOB 1.5 | 0.15 | 0.15 | 0.07 for 30 min | 0.93 for 30 min | 244.00 | 244.00 | 0.34 | 0.34 | 0.185 | 0.615 | -0.430 | smbLowTempReq inverted (upstream AAPS #5082): port basal * (30 - durationReq) / 30, 3.2.1 basal * durationReq / 30 |
| TT 100 mg/dL, SMB with high TT off: BG 160 +4, IOB 1.0 | none | 0.50 | 3.00 for 30 min | 3.00 for 30 min | 243.00 | 243.00 | 1.94 | 1.94 | 1.500 | 2.000 | -0.500 | SMB with high TT: port off when round(target) > 99 (Constants.isAboveNormalTarget), 3.2.1 off when target > 100 |
| TT 101 mg/dL, SMB with high TT off: BG 160 +4, IOB 1.0 | none | none | 3.00 for 30 min | 3.00 for 30 min | 243.00 | 243.00 | 1.92 | 1.92 | 1.500 | 1.500 | 0.000 | equal: both disable SMB above 100 |
| TT 5.5 mmol/L, SMB with high TT off: BG 160 +4, IOB 1.0 | 0.50 | 0.50 | 3.00 for 30 min | 3.00 for 30 min | 243.00 | 243.00 | 1.94 | 1.94 | 2.000 | 2.000 | 0.000 | both keep SMB on (99.0857 rounds to 99, 99.0 is not above 100); the rest as in the mmol case |
| last bolus SMB interval - 6 s ago (2:54): BG 160 +4, IOB 1.0 | 0.50 | none | 3.00 for 30 min | 3.00 for 30 min | 243.00 | 243.00 | 1.94 | 1.94 | 2.000 | 1.500 | 0.500 | SMB interval: port SmbIntervalGate allows at interval - 6 s exactly, 3.2.1 needs more than interval - 6 s |
| inactivity 1.3, autosens 0.7: BG 140 +0, IOB 0.5 | 0.35 | 0.35 | 2.14 for 30 min | 2.74 for 30 min | 146.00 | 146.00 | 0.72 | 0.72 | 1.420 | 1.720 | -0.300 | inactivity: port sensitivity ratio = autosens 0.7 when autosens < 1 (activitySensitivityRatio), 3.2.1 = activity ratio 1.3 |

**Port against 3.2.1 over 2898 inputs (mg/dL profile, no TT, no activity)**

| decisions | count | insulin next 30 min, mean difference port - 3.2.1 | largest difference |
| --- | --- | --- | --- |
| equal | 2621 | 0 | 0 |
| differ by the smbLowTempReq formula only | 277 | 0.012 | -0.470 |
| differ for another reason | 0 |  |  |

**mmol factor alone (port algorithm, 18.01559 against 18.0): 132 of 2898 decisions differ (108 by at most 0.05 U, 18 by 0.05 to 0.2 U, 6 by more than 0.2 U over 30 min); largest -1.015 U at BG 140, delta 10, IOB 1.5**

| inputs | SMB 18.01559 | SMB 18.0 | temp 18.01559 | temp 18.0 | insulin next 30 min, difference |
| --- | --- | --- | --- | --- | --- |
| BG 80, delta 0, IOB 1.5 | none | none | 1.00 for 30 min | 0.00 for 60 min | 0.500 |
| BG 96, delta -2, IOB 3.0 | none | none | 1.00 for 30 min | 0.00 for 60 min | 0.500 |
| BG 140, delta 8, IOB 1.5 | 0.45 | 0.45 | 0.97 for 30 min | 2.86 for 30 min | -0.945 |
| BG 140, delta 10, IOB 1.5 | 0.50 | 0.50 | 0.97 for 30 min | 3.00 for 30 min | -1.015 |
| BG 144, delta -4, IOB 2.0 | none | none | 1.00 for 30 min | 0.00 for 60 min | 0.500 |
| BG 180, delta 0, IOB 2.0 | 0.50 | 0.50 | 0.97 for 30 min | 3.00 for 30 min | -1.015 |

The mmol sweep runs the port's algorithm twice, with the profile converted by 18.01559 and by 18.0, so only the
factor differs. The differences above 0.2 U are threshold flips (reasons in `mmol-factor-sweep-reasons.txt`):

- eventualBG 99 against target 99.0857 or 99.0: "99 < 99.0857" sets a neutral temp of 1 U/h, "99 >= 99" a
  60 minute zero temp (port +0.5 U over 30 min).
- durationReq 1 against 0: the slightly higher target makes the worst case insulin just positive, the SMB
  branch sets a 30 minute low temp of 0.97 U/h and returns before the high temp of 2.86 to 3 U/h (port up to
  1.015 U less over 30 min). With the 3.2.1 formula that low temp would be 0.03 U/h.

## Not covered

- Real recorded readings of the owner (aapsLogs, Juggluco export) were not replayed.
- Smoothing (`ApsAutoIsfSmoothedBg`, UKF) and the Libre calibration path.
- AutoISF factors and determine_basal in one chain (each is compared on its own), iobTH, SMB delivery ratio
  by BG range, and the plugin code that builds `OapsProfileAutoIsf`.
- Real reading spacing and arrival delays at the loop gate (section 4b models them with assumed timings).
- The real delay from the loop gate to the bolus record on the owner's pump (decides how often section 4's
  window is hit).
