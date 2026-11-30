# M1b: control on a real AAPS 4.0 export

Acceptance item 4 of milestone 1: the tool replays the loops of a real 4.0 phone database and reproduces what
the phone decided. Aggregates only: counts and percentages, no settings, values or dates of the owner.
The export and every output stay in the private home folder (`<home>` below).

The export is a copy of the phone database taken right after a build change. It holds the loops the phone still
kept: those written by the AAPS 3.4 fork before the switch (migrated by Room) and those written by the 4.0 builds.

## Import and build eras

`whatif import` read the export (schema 36) without an error: 21,578 loops, 18,431 of them written by 3.4
(`CROSS_VERSION`, both 3.4 patches applied) and 3,147 by eight 4.0 builds.

| versionCode | loops |
|---|---|
| 1600 | 40 |
| 1601 | 267 |
| 1602 | 514 |
| 1603 | 585 |
| 1606 | 378 |
| 1607 | 1,203 |
| 1608 | 159 |
| 1609 | 1 |

The first import put the 2,680 loops of 1602, 1603, 1606 and 1607 into `UNKNOWN_BUILD`: these builds were not
in `dosing-equivalent-builds.txt`. `checkDosingEquivalence` shows that all four have HEAD's dosing code (0306a1c
differs only in comment lines, like 1600 and 1601), so they are listed now and all 3,147 loops are `SAME_CODE`
(`BuildErasTest` checks that every installed 4.0 build is listed). Every `SAME_CODE` loop decodes without a patch
(no input flag).

## Control gate, 4.0 loops (`SAME_CODE`, 3,147 loops): PASS

OK 3,140, RACE_TT 7 (0.22 %), RACE_GS 0, ENGINE 0, SKIPPED 0.

| Column | Agreement, all loops | Without the 7 RACE loops |
|---|---|---|
| units, rate, duration | 100 % | 100 % |
| insulinReq | 99.968 % | 100 % |
| eventualBG | 99.905 % | 100 % |
| variable_sens | 99.809 % | 100 % |
| sensitivityRatio, carbsReq | 100 % | 100 % |
| autoISF factors | 99.778 % | 100 % |
| iobThEffective | 100 % | 100 % |
| smbOn / smbOffReason | 99.968 % | 100 % |
| loop power level, SMB ratio | 100 % | 100 % |
| reason (info) | 99.905 % | 100 % |
| consoleError (info) | 99.619 % | 99.841 % |
| predBGs (info) | 99.809 % | not split (control.csv has no predBGs column) |

- Each of the 7 RACE loops has its evidence: a temporary target ends (6) or starts (1) between the glucose
  reading and the loop. autoISF() reads the active temp target a moment after invoke() stored the inputs.
- The 5 OK loops whose consoleError differs show the same race without an effect: autoISF() printed another
  target in its "pp_ISF / dura_ISF by-passed" lines, the factors stayed the same on both sides.

## Control gate, 3.4 loops of the same export (`CROSS_VERSION`, 18,431 loops): PASS

Pre-step OK 18,385, RACE_TT 46 (0.25 %), RACE_GS 0, ENGINE 0, SKIPPED 0. variable_sens 99.750 %, loop power level
100 %, SMB ratio 100 %. The decisions came from 3.4 code and are not compared (units 99.978 %, rate 98.931 %).
Every RACE loop has temp target evidence.

## selfcheck --oracle: 100 %

Route A equals the real `invoke()` in every loop checked, with no error:

- every loop from the day of the switch on: 3,803 loops (all 3,147 `SAME_CODE` loops and 656 3.4 loops);
- every loop of both exports: 23,036 loops;
- the export alone, first 2,000 loops.

## Merge with the earlier 3.4 export: no CONFLICT

| | loops |
|---|---|
| earlier 3.4 export (schema 32) | 18,683 |
| 4.0 export | 21,578 |
| in both, identical in every column | 17,225 |
| in both, different (CONFLICT) | 0 |
| only in the 3.4 export (older than the 4.0 export's first loop: the phone's retention) | 1,458 |
| only in the 4.0 export (3.4 loops after the earlier export, and the 4.0 loops) | 4,353 |
| merged | 23,036 |

Control over the merged loops: `SAME_CODE` 3,147 PASS as above; `CROSS_VERSION` 19,889 PASS (RACE_TT 48,
0.24 %, every one with temp target evidence; ENGINE 0; variable_sens 99.759 %); 23,036 loops in about 17 s.

## Phone values (E11 / E12)

The `phone:` block the owner gave (patient type, `max_basal_setting`, `max_iob_setting`, `temp_basal_step`) was
checked against all 23,036 loops:

- patient type, `max_basal_setting` and the DASH step 0.05: reproduce every loop (also without the step). In every
  loop, though, the max daily basal × multiplier term is lower than the setting and decides, and neither hard
  limit of the patient type is reached. The loops therefore confirm only that the setting is at least that term,
  not its exact value; a variant that raises `max_daily_safety_multiplier` would rely on the value as given.
- `max_iob_setting`: reproduces **none** of the 23,036 loops (E12). The stored max_iob is one and the same value
  in every loop of both exports, 3.4 and 4.0 alike, above the value given and below the hard limit. The chain
  (AutoISF's setting, the hard limit, LGS) can only lower it, so the setting on the phone was another value for
  the whole period. Open with the owner; until then `check` and `run` stop with E12 for a file with that value.

## Variants: sample-variants.yaml over every loop

23,036 loops × 8 variants in 32 s (34 s with the JVM start), control PASS, no warning. SMB is the sum of the
algorithm's per-loop requests over the gated OK loops (22,981; the 55 RACE loops are left out).

| Variant | SMB, all loops | 3.4 loops | 4.0 loops |
|---|---|---|---|
| max-x0.8 (autoISF_max × 0.8) | −32.3 % | −33.0 % | −24.0 % |
| bgaccel-x2 | +17.0 % | +17.0 % | +16.7 % |
| no-dura | −17.2 % | −18.4 % | −4.3 % |
| pp-x2 | +17.1 % | +17.6 % | +12.5 % |
| iobth-100 | +5.7 % | +6.2 % | 0.0 % |
| smb-ratio-max-x1.5 | +60.7 % | +60.3 % | +65.8 % |
| even-odd-off | +39.6 % | +40.3 % | +31.5 % |
| night-max-x0.8 (22:00-06:00, 8,120 loops) | −41.3 % | −43.2 % | −12.1 % |

No variant changes direction between 3.4 and 4.0 loops (iobth-100 changes nothing, not even the loop power
level, in the 4.0 loops). `autoISF_max × 0.8` on the 3.4 loops (−33 %) matches the spike (about −34 %).

## What stays approximate

- Open loop: each loop is recomputed on the inputs the phone recorded; IOB, COB and BG stay the phone's.
- 3.4 loops: only the pre-step is compared; their variant results come from 4.0 code.
- Class D knobs (`isf`; `half_basal_exercise_target` and `high_temptarget_raises_sensitivity` inside a temp
  target that uses them), `autosens_max` where autosens was on, a lower target that turns inactivity on without
  `inactivity_scale_factor`, and max_basal without `temp_basal_step`: labelled APPROX per loop (W03).
- max_basal: the pump's own maximum is not modelled (DASH 30 U/h, above every hard limit); the current-basal
  multiplier uses the stored `current_basal`.
- The `phone:` values: see above; the max_basal setting is consistent with the loops but never decisive in them.
