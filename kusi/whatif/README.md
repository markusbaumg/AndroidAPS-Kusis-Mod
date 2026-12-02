# What-If AutoISF (`:kusi:whatif`)

A desktop command line tool. It runs the phone's **own** AutoISF code on the JVM, over loops that the phone
recorded, and shows how each decision would change with other settings ("what if autoISF_max were 20 % lower
at night?"). It is replay only: it never doses, never talks to a pump, a phone or Nightscout, and no module of
the apps depends on it.

- **Real code, not a copy.** `OpenAPSAutoISFPlugin.autoISF()`, `loop_smb()`, `determine_varSMBratio()` and
  `DetermineBasalAutoISF.determine_basal()` are the classes of `:plugins:aps` (jvm variant). Only the ~25 lines
  of glue between them in `invoke()` are copied (`engine/InvokeGlue.kt`), and `GlueParityTest` checks the copy
  against the real `invoke()` on every field.
- **Inputs from the phone database.** Every loop is one `apsResults` row: glucose status, temp basal, IOB array,
  profile, autosens, meal data and the phone's result. Schema 32 (the AAPS 3.4 fork) and 36 (AAPS 4.0) are read;
  3.4 rows get two small patches (`runningDynamicIsf` added, `half_basal_exercise_target` converted from mmol/L).
- **Control first.** Every loop is replayed unchanged and compared with what the phone decided. Only loops that
  pass enter the variant statistics, and a run whose control gate fails writes no variant results.
- **Not in the apps.** A guard in `build.gradle.kts` fails every build in which another module depends on this
  one (see [Guard](#guard)).

Status: milestone 1 (replay of database exports). Nightscout as a source and a full rebuild of the inputs
(IOB, COB, parabola) are milestone 2. Results on a real 4.0 export (aggregates only): [docs/M1B_RESULTS.md](docs/M1B_RESULTS.md).

## Build

```
./gradlew --offline :kusi:whatif:installDist     # with other kusi builds running: wrap in gradle-locked.sh
alias whatif=$PWD/kusi/whatif/build/install/whatif/bin/whatif
whatif golden                                    # 11/11 golden cases, about 0.5 s
whatif selftest                                  # synthetic export end to end, about 2 s
```

JDK 21 builds it; the launcher also runs on 25.

## From the phone to a report

1. **Export.** With the Database copy (`:kusi:dbexport`, in flight on `kusi/4.0.0-db-export`, see
   [its README](../dbexport/README.md)): on the phone, **Configuration → General → Database copy** (or Calm home →
   More → Database copy) → **Export database copy**. It saves one checked, WAL-free file,
   `AAPS/exports/androidaps-<yyyy-MM-dd_HHmmss>.db`, and shows its What-If id. Copy that file to the computer
   (`chmod 600`, outside every repository), then delete it on the phone (**Delete copies**). `whatif import` takes the
   single `.db` file as it is and prints the same id.

   Until that build is installed, the export is a copy of `databases/androidaps.db`
   with its `-wal` and `-shm` files, taken once with the owner's go at a quiet moment (no bolus running, last
   loop finished, pump queue empty):
   - build a **debuggable** APK of the exact installed commit with the same signing key and version code;
   - install it over the running app (`adb install -r`), then
     `adb exec-out run-as info.nightscout.androidaps tar c databases/androidaps.db databases/androidaps.db-wal databases/androidaps.db-shm > export.tar`;
   - put the original APK back **at once**: while the debuggable build is installed, anyone with adb can read
     the pod keys. Check that the loop runs again.

   Copy only these three files (never `shared_prefs`, `files` or `no_backup`: pod keys and logins), and keep
   the tar outside every repository (`chmod 600`).
2. **Import.** `whatif import export.tar` copies `databases/androidaps.db` (and `-wal`/`-shm`) into the private
   home folder, checks it and prints the export id. Nothing else in the tar is extracted; a folder or a single
   `.db` file works too. Several exports may be imported; overlapping loops are kept once (`CONFLICT` when they
   differ). Exports are read oldest data first (by their newest row, then by import time), so the copy of the
   export with the newest rows is the one kept, whatever order they were imported in. An export folder whose
   `manifest.json` cannot be read is left out with a warning (`whatif forget <id>`, then import it again).
3. **Control.** `whatif control` replays every loop unchanged and writes `control.csv` and `report.html`.
   `PASS` or `WARN` means the tool reproduces the phone; `FAIL` means it does not (see
   [Control gate](#control-gate)).
4. **Variants.** Copy the sample file out of the repository, e.g. `cp kusi/whatif/src/main/resources/whatif/sample-variants.yaml
   ~/.local/share/whatif-autoisf/my.yaml`, edit it, and check it with `whatif check my.yaml`.
5. **Run.** `whatif run my.yaml` runs the gate and the variants in one pass and writes the four CSV files and
   `report.html` into `<home>/reports/<yyyyMMdd-HHmmss>-run/`. Two weeks of loops with 8 variants take about
   20 s on a laptop.
6. **One loop.** `whatif show <yyyy-MM-ddTHH:mm> --variants my.yaml` prints the loop nearest that local time
   (within 5 minutes): the inputs with their provenance, phone against replay per column, the reason and
   consoleError differences, the race evidence with its confirmation and every variant. `--json` prints the loop's inputs as JSON.

## Commands

```
whatif import <export.tar | folder | androidaps.db>   copy, verify, write the manifest; prints the export id
whatif info                                         imported exports, builds and eras
whatif control [--from D] [--to D]                  control gate only -> control.csv + report.html
whatif check <variants.yaml> [--from D] [--to D]    validate a variants file, also against the loops
whatif run <variants.yaml> [--from D] [--to D]      gate, then the variants -> 4 CSV files + report.html
whatif show <YYYY-MM-DDTHH:MM> [--variants F] [--json]   one loop in detail
whatif knobs                                        the settings a variant may change, by class
whatif selfcheck --oracle [--limit N]               route A against the real invoke() on imported rows
whatif golden | selftest                            synthetic checks (CI)
whatif forget <export-id>                           delete an imported export
```

| Option | Meaning |
|---|---|
| `--home DIR` | data folder; else `$WHATIF_HOME`, else `~/.local/share/whatif-autoisf` |
| `--out DIR` | output folder; else `<home>/reports/<yyyyMMdd-HHmmss>-<command>/` |
| `--tz ZONE` | else `$WHATIF_TZ`, else `Europe/Zurich`; set before any AAPS class loads. A loop whose stored UTC offset does not match is skipped (`TZ_MISMATCH`). |
| `--from D`, `--to D` | local dates, both inclusive |
| `--threads N` | worker threads, each with its own engine (1..64); the output does not depend on it |
| `--csv-sep ;` | `;` instead of `,` (Excel with Swiss settings); decimals stay `.` |
| `--force` | write the variant results even after a control gate FAIL (the report says so) |
| `--limit N` | the first N loops only |
| `--allow-dirty` | the dosing code changed since the build (development only) |
| `--help` | the usage, with any command; nothing runs |

Exit codes: 0 ok (PASS or WARN), 1 unexpected error, 2 usage or variants file error (E codes, E12 included),
3 control gate FAIL (or golden, selftest, selfcheck failed), 4 input error (no export, unreadable export,
integrity check, unknown schema, no loops, dosing tree changed since the build).

## Variants file

```yaml
version: 1
phone:                          # only for max_iob, max_basal and the two basal safety multipliers
  patient_type: adult           # child, teenage, adult, resistantadult, pregnant
  max_basal_setting: 2.5        # AAPS "Max U/h a temp basal can be set to" (openapsma_max_basal)
  max_iob_setting: 3            # AAPS "Maximum total IOB OpenAPS can't go over" (openapsmb_max_iob)
  temp_basal_step: 0.05         # the pump's temp basal step (Omnipod DASH 0.05 U/h); optional
variants:
  night-max-x0.8:
    note: autoISF_max 20 % lower at night
    scale: { autoISF_max: 0.8 }         # factor on the value stored in each loop
    when: { time: "22:00-06:00" }
  morning-target:
    rules:                              # applied in order; a later rule wins on the same knob
      - when: { time: "06:00-10:00", days: [mon..fri] }
        set: { target_low: "5.5 mmol/L", target_high: 110 }
      - when: { tt: true }
        set: { dura_ISF_weight: 0 }
```

(The `phone:` values above are an example; take yours from AAPS > Preferences.)

- `set` gives an absolute value, `scale` a factor (above 0, at most 100) on the loop's stored value; the result
  is clamped to the AAPS range of the knob (W04). BG values are mg/dL, or `"<n> mmol/L"` (× 18.01559 as AAPS).
  The loops store max_iob and max_basal after the constraint chain, so `scale` on them multiplies
  `phone.max_iob_setting` / `phone.max_basal_setting` and needs that value (E06).
- `when`: `time` `"HH:MM-HH:MM"` (local, start included, end not, may cross midnight), `days` (`[sat, sun]`,
  `[mon..fri]`; the loop's own local date), `dates` `"YYYY-MM-DD..YYYY-MM-DD"` (inclusive), `tt` true/false
  (only loops with / without a temp target). All given conditions must hold; no `when` means every loop.
- Variant names: lower case letters, digits, `.`, `_`, `-`, at most 40 characters; `control` is reserved.
- The `phone:` values are not stored in the loops and have no default. The tool checks them against every
  loop (the stored max_iob and max_basal must come out of them; max_basal with the rounding of the row's build:
  4.0 floors to the pump step, 3.4 rounded to the nearest); when they do not match, `check` and `run` stop with
  E12. A new max_basal goes through the chain as on the phone: AutoISF's limits (the setting, max daily basal ×
  multiplier, current basal × multiplier), the patient type's hard limit, then the pump step (4.0: floored). The
  pump's own maximum is left out (DASH 30 U/h, above every hard limit). Without `temp_basal_step` the step is not
  applied and those loops are APPROX. current_basal is the stored profile value; E12 checks it against the
  stored max_basal.
- `whatif knobs` lists every knob with its class, AAPS key and range:
  - **A** the AutoISF pre-step: autoISF(), the glue, loop_smb and determine_varSMBratio run again.
    `autosens_max` is exact only in loops where autosens was off; where it was on, the stored autosens ratio
    was limited with the phone's value, so those loops are APPROX (W03 gives their count).
  - **B** a determine_basal profile field (SMB switches, limits, targets). `use_smb: false` turns SMB off as
    the phone does: microBolusAllowed false (loop_smb answers "AAPS") and the five SMB switches off; it wins over
    a switch the same variant sets true. The phone stores each SMB switch AND-ed with use_smb, and
    `enableSMB_always` / `enableSMB_after_carbs` also with advanced filtering (the BG source): a switch set true
    where the row does not show those on is counted in W06. `enableUAM` is exact (its constraint chain is the
    preference alone). `target_low` / `target_high` apply only without a temp target; the activity monitor
    compares BG with the target (`bg < target` skips inactivity detection), so the category is recomputed for the
    new target: inactivity that BG below the new target turns off is exact; inactivity that a lower target turns
    on needs `inactivity_scale_factor` in the same variant, otherwise that loop is APPROX.
  - **C** the activity ratio, recomputed from the stored category.
  - **D** APPROX where they meet a stored input (`isf` in every loop it changes; `half_basal_exercise_target`
    and `high_temptarget_raises_sensitivity` only in a temp target that uses them): exact code, but some stored
    inputs keep the phone's value. Only those loops are labelled APPROX, with the reason (W03 counts them). An
    `isf` outside 2..1000 mg/dL is no result: the phone would not run the loop (W07).
  - Not supported (E02): settings that change IOB, COB, the parabola or autosens (profile, DIA, insulin,
    smoothing), and values the phone computes in every loop.

### Errors and warnings

Every error names the file, line and column, the problem and a fix, e.g.
`E01 my.yaml:9:12 unknown knob 'autoIsf_max' - did you mean 'autoISF_max'? (whatif knobs lists all)`.

| Code | Problem |
|---|---|
| E00 | not a YAML map (syntax error, empty file) |
| E01 | unknown knob or key (with a suggestion; also an AAPS preference key used as a knob name) |
| E02 | a setting v1 does not support, with the reason |
| E03 | wrong kind of value (number, true/false, map, list, whole number, patient type) |
| E04 | value outside the AAPS range of the knob, or a scale factor outside (0, 100] |
| E05 | the same knob twice in one rule (set and scale, or a repeated key) |
| E06 | scale on a switch, on a knob the loops do not store, or on max_iob/max_basal without the phone setting |
| E07 | time window not "HH:MM-HH:MM", or empty |
| E08 | dates not "YYYY-MM-DD..YYYY-MM-DD", or start after end |
| E09 | variant name: pattern, reserved `control`, used twice |
| E10 | a variant or rule changes nothing; no variants |
| E11 | a knob needs a `phone:` field that is missing |
| E12 | the `phone:` values (patient type, settings, temp basal step) do not reproduce the stored loops (count and first loop) |
| E13 | `version` missing or not 1 |
| E14 | BG unit not "mmol/L" or "mg/dL" |
| W01 | a rule's window matches no loop in the selected range |
| W02 | a knob equals the phone's value in every matching loop (no-op) |
| W03 | a class D knob is used; with loops: approximate in N loops, per reason (class D, `autosens_max` with autosens on, a target that turns inactivity on, max_basal without the pump step) |
| W04 | a scale result was clamped to the AAPS range in N loops |
| W05 | rules overlap on the same knob in N loops (the later rule wins) |
| W06 | an SMB switch set to true in N loops where the row does not show use_smb on (no switch on, microBolusAllowed false), or for `enableSMB_always` / `enableSMB_after_carbs` advanced filtering on (neither on) |
| W07 | no result in N loops, left out of the statistics: settings the phone refuses (an `isf` outside 2..1000), or the engine failed |

## Control gate

Each loop gets one status:

| Status | Meaning |
|---|---|
| OK | every gated column equal (4.0 rows: units, rate, duration, insulinReq, eventualBG, variable_sens, sensitivityRatio, carbsReq, carbsReqWithin, the autoISF factors, iobTH, smbOn, loop power level, SMB ratio) |
| NOT_COMPARABLE | a 3.4 row (`CROSS_VERSION`) whose pre-step agrees (variable_sens, loop power level, SMB ratio); its decisions came from 3.4 code and are not compared. Counts as gated OK. |
| RACE_TT | the pre-step differs, there is race evidence, and a replay in which autoISF() sees another temp target state reproduces the phone (alone, or together with the next glucose status) |
| RACE_GS | the pre-step differs, there is race evidence, and a replay in which autoISF() sees the next loop's glucose status reproduces the phone |
| ENGINE | differs with no race evidence, with evidence that no other state reproduces, or only the decision differs while the pre-step agrees: a real failure, listed first in the report |
| SKIPPED | not compared: decode error, non-finite input, time zone mismatch, conflicting exports |

The two RACE classes exist because autoISF() on the phone re-reads the glucose status and the temp target a
moment after `invoke()` stored its inputs. Such a race can only change what autoISF() computed (variable_sens
and the AutoISF factors), so a row can be RACE only when one of those differs. It then needs two things:

1. **Evidence** in the phone's own record: a temp target starts or ends between the glucose reading − 60 s
   and the loop + 10 s; autoISF() printed a target other than the stored one; or the lines autoISF() printed
   about the glucose status (parabola fit, extrapolation kind, low correlation, dura inputs; on 3.4 rows, which
   did not print the parabola fit, the printed acce_ISF) differ from the replay's for the stored status. A
   printed bg/pp/dura factor that differs on a 3.4 row is no evidence (3.4 code can compute it differently).
2. **Confirmation** by replay: the loop runs again with the states autoISF() may have read instead: the next
   loop's temp target state; no temp target at all (one ended, and an automation's next one was written only
   after autoISF() read; the profile target comes from the next or the last earlier loop without a temp
   target); the target autoISF() printed; the next loop's glucose status; then each temp target state together
   with that glucose status. The first replay that passes every gated column names the class and the change
   (`temp target ended`, `temp target started`, `temp target changed`, `new glucose reading`). If none does,
   the row is ENGINE. The last loop of the data has no next loop; if no other state confirms it, it keeps its
   evidence class with "not confirmed: no later loop". The pipeline reads one hour past `--to` and six hours
   before `--from` for these neighbours.

`control.csv` (`evidence`), the report and `show` give the evidence and the confirming state of every RACE row.
The verdict is per build era; the run takes the worst:

- **PASS**: ENGINE 0, every gated column ≥ 99.5 %, RACE ≤ 0.5 % of the rows, SKIPPED ≤ 0.1 %.
- **WARN**: 0 < ENGINE ≤ 0.1 %, or RACE ≤ 1 %. Report with a yellow banner, exit 0.
- **FAIL**: anything worse. `run` writes no variant results unless `--force`; exit 3.

The tables show each column's agreement over every row; the verdict leaves the RACE rows out of that check,
because they have their own limit. Info columns (reason, consoleError, consoleLog, predBGs, and on 3.4 rows the
printed factors) are shown but never decide a status. On 3.4 rows, a printed factor can differ while
variable_sens agrees (3.4 code printed some factors differently); such a row stays pre-step OK, and the console
and report count these rows separately.

**What the gate proves, and what it does not.** A few inputs are not stored as numbers and are read back from
the phone's own result: the loop time (`currentTime`), `microBolusAllowed`, the flat-BG flag, the activity
monitor line and the parabola-smoothing line (provenance `FROM_ECHO`, `show` lists them). In those fields
(`timestamp`, `deliverAt`, the first consoleError line) phone and replay agree by construction; the gate shows
that reading them back works, not that the tool would derive them on its own. Everything else is computed by the
real code from the stored inputs.

## Reading the report

`report.html` is one file with no external reference (no fonts, scripts or images from the web), readable on
a phone, in dark mode and on paper. It holds:

- the period, time zone, export ids, tool build and the phone builds with their eras;
- the **open-loop notice**: each loop is recomputed on the inputs the phone recorded. The report shows how
  that one decision would change, not how BG would have developed; later loops still see the phone's real
  IOB. Totals are sums of per-loop differences, and SMB and TBR are the algorithm's requests before pump and
  safety limits;
- the control gate per era (column agreement, statuses, the ENGINE rows and RACE examples);
- per variant: in how many loops what changed, SMB baseline → variant, the SMB difference by hour of day,
  the final ISF factor distribution, SMB per day, a per-day table and the 20 loops with the largest SMB change
  (a variant with APPROX loops carries a banner with their count and reasons);
- the warnings and the command line, with paths replaced by `<home>`, `<out>` or the file name.

Tables sort by a click on a column head.

## CSV files

UTF-8, a header row, `.` decimals with fixed places, ISO times, `NaN` as is, empty for a missing value. Two runs
over the same loops give identical bytes, in any input order and with any `--threads`.

- `control.csv`, one line per loop: `ts_utc, ts_local, export_id, row_id, era, build, status, first_diff,
  input_flags, bg, tt`, then phone/replay pairs of `smb, rate, dur, insreq, evbg, vsens, sensratio, acce, bgf,
  pp, dura, final, smbon, loop, smbratio`, then `reason_equal, console_equal, evidence` (the race evidence and
  its confirming state, or why a row is ENGINE).
- `runs.csv`, one line per variant × loop (variant order of the file, then time): `variant, ts_utc, ts_local,
  control_status, in_window, rules, approx, clamps, bg, delta, iob, cob, tt`, then base/variant pairs with
  the differences `d_smb`, `d_tbr_net30`, `d_insreq`, `d_vsens`, then `var_smboff_reason` and `changed`
  (e.g. `smb|tbr|insreq|isf|loop`). `tbr_net30` = (rate − current basal) × min(duration, 30)/60 for a new
  temp basal, else 0. `in_window` is 1 when a rule matched and at least one knob applies; `rules` holds the
  matched rule numbers; `approx` is 1 in the loops whose what-if is approximate (W03 has the reasons). A loop
  without a result (W07) has `in_window` 1 and empty variant columns.
- `summary.csv`, one line per variant: `variant, note, loops_total, loops_in_window, loops_gated_ok,
  smb_changed, tbr_changed, insreq_changed, isf_changed, loop_level_changed, base_smb_u, var_smb_u, d_smb_u,
  d_smb_pct, base_tbr_net30_u, var_tbr_net30_u, d_tbr_net30_u, mean_base_vsens, mean_var_vsens,
  mean_base_final, mean_var_final, approx, warnings`. Counts and totals cover the loops in the window whose
  control status is gated OK and that have a result; `approx` is 1 when at least one of them is approximate.
- `daily.csv`, one line per variant × local date (the loop's date in `--tz`, days in order): `variant, date`
  and the same 19 metrics as `summary.csv`, over that day's loops only. Days without loops are left out.

## Limits

- Replay only (open loop): IOB, COB and the BG curve are the phone's. A variant that would have dosed more
  does not lower the next loop's BG in the tool.
- Inputs the phone stores already computed (IOB array, COB, parabola fit, autosens ratio) cannot change in v1;
  knobs that would need them are refused (E02) until milestone 2.
- 3.4 rows are compared on the pre-step only (`CROSS_VERSION`); their variant results come from 4.0 code.
- SMB and TBR are requests before the pump's step and the constraints that run after the algorithm.

## Checks

| Check | What it guards |
|---|---|
| `GoldenCasesTest` | the jvm build decides the 11 cases of `kusi/replay` as the androidHostTest build does |
| `GlueParityTest` | the copied glue equals the real `invoke()` on every RT field, over every glue branch, and each branch shows in iobThEffective (iobTH 70 %, profile 80 %) |
| `ReflectionPointsTest` | the private fields and the internal function `AapsInternals` reaches still exist |
| `KnobRegistryTest`, `SettingsTest` | knob keys, ranges and profile fields; how a variant's settings are applied |
| `VariantFileTest`, `WindowTest` | every error E00-E14 with its place, the loop warnings, time windows over midnight, days, dates |
| `ControlGateTest` | row statuses, the race evidence and its confirmation by replay (temp target ended, started or in a gap, new glucose reading, not reproduced, lookahead past `--to` and before `--from`), the verdict thresholds |
| `ReportOutputTest` | exact CSV columns, byte-identical CSV files (shuffled input, 1 and 4 threads), self-contained report without path, user or host name, files 600 / folders 700, check, run and show on the CLI |
| `EchoParserTest` | each console text the tool reads, also against what the real code prints |
| `RowDecoderTest`, `ImportControlE2ETest` | 4.0 and 3.4 rows, tar and folder import, merge of overlapping exports |
| `BuildErasTest` | build eras: 7-character phone hashes against the listed prefixes, 3.4 and legacy rows, every installed 4.0 build listed |
| `DeterminismTest` | the order of the loops never changes a result |
| `:kusi:whatif:checkDosingEquivalence` | every build in `dosing-equivalent-builds.txt` has HEAD's dosing code (whole comment lines may differ); most listed builds are the maintainer's phone builds from local branches, which a public clone skips as "not in this clone" |
| `:kusi:whatif:privacyCheck` | no database, tar, file over 1 MB, home-folder path, user name or denied string is tracked here |
| `whatif selfcheck --oracle` | run after every AAPS upgrade, on real imported rows |

When the phone gets a new build: rebuild the tool from that commit, run `checkDosingEquivalence`, and add the
commit to `src/main/resources/whatif/dosing-equivalent-builds.txt`. Rows of builds not listed are
`UNKNOWN_BUILD` (gated like `SAME_CODE`, with a banner).

## Guard

To see the guard work, add `implementation(project(":kusi:whatif"))` to any other module and run
`./gradlew help`: the build stops with "... depends on :kusi:whatif. What-If AutoISF must stay out of the
apps." Remove the line again. `./gradlew -q :app:dependencies --configuration fullReleaseRuntimeClasspath |
grep -c whatif` prints 0. The guard sees every project dependency in any configuration (Android and
multiplatform modules alike); a dependency on the module's jar file, or a build with `--configure-on-demand`,
would get past it, and neither is used in this repository.

## Privacy

Exports are personal health data. They, the imported copies, the CSV files and the reports stay in the
private home folder (folders 700, files 600); `.gitignore` here also blocks databases, tars and other
archives, CSV files and reports in case `--out` points into the tree, and YAML files next to the module (keep
variant files with your `phone:` values in the home folder). Reports and manifests hold no file path, user or
host name. The console prints aggregates only (counts, percentages, totals), except `show`, which the owner
calls for one loop, and the first mismatching loop that an E12 names. Tests use fabricated loops only.
`privacyCheck` fails on a tracked database, tar, gzip or zip file or a file over 1 MB, on a YAML file outside
`src/`, on a home-folder path (macOS or Linux) or this machine's user name, and on any string of the deny list,
which it reads from `$WHATIF_DENY` (comma separated) or the untracked `~/.config/whatif-autoisf/deny.txt`, so
the check itself holds no personal string. Put the strings that identify you there (export ids, pump serial,
profile and device names, free-text notes, host names); without the file the deny part checks nothing. It also
fails when `git ls-files` fails or lists nothing. The shared files this module adds a line to (`README.md`,
`docs/kusi/KUSI_CHANGES.md`, the CI workflow) get the file and path checks too.

Code comments cite sections of the maintainer's design notes (`DESIGN x.y`) and review rounds. Those notes are
not published; what they define for users is in this README.

Licence: AGPL-3.0, as AAPS.
