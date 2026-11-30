# What-If AutoISF (`:kusi:whatif`)

A desktop command line tool. It runs the phone's **own** AutoISF code on the JVM, over loops that the phone
recorded, and shows what this code decides with the stored inputs. It is replay only: it never doses, never
talks to a pump, a phone or Nightscout, and no module of the apps depends on it.

- **Real code, not a copy.** `OpenAPSAutoISFPlugin.autoISF()`, `loop_smb()`, `determine_varSMBratio()` and
  `DetermineBasalAutoISF.determine_basal()` are the classes of `:plugins:aps` (jvm variant). Only the ~25 lines
  of glue between them in `invoke()` are copied (`engine/InvokeGlue.kt`), and `GlueParityTest` checks the copy
  against the real `invoke()` on every field.
- **Inputs from the phone database.** Every loop is one `apsResults` row: glucose status, temp basal, IOB array,
  profile, autosens, meal data and the phone's result. Schema 32 (the AAPS 3.4 fork) and 36 (AAPS 4.0) are read;
  3.4 rows get two small patches (DESIGN 3.2).
- **Not in the apps.** A guard in `build.gradle.kts` fails every build in which another module depends on this
  one. To see it work, add `implementation(project(":kusi:whatif"))` to any module and run `./gradlew help`:
  the build stops with "... depends on :kusi:whatif. What-If AutoISF must stay out of the apps."

Status: part 1 of milestone 1. Import, control (console), the oracle self-check and the CI checks are here.
Variant files (`check`, `run`), the control gate with race classes, CSV and the HTML report come in part 2.

## Build

```
./gradlew --offline :kusi:whatif:installDist     # with other kusi builds running: wrap in gradle-locked.sh
alias whatif=$PWD/kusi/whatif/build/install/whatif/bin/whatif
whatif golden                                    # 11/11 golden cases, about 0.5 s
```

JDK 21 builds it; the launcher also runs on 25.

## Use

```
whatif import <export.tar | folder | androidaps.db>   copy, verify, write the manifest; prints the export id
whatif info                                         imported exports, builds and eras
whatif control [--from D] [--to D] [--limit N]      replay every loop unchanged and compare with the phone
whatif selfcheck --oracle [--limit N]               route A against the real invoke() on imported rows
whatif knobs                                        the settings a variant may change, by class
whatif golden | selftest                            synthetic checks (CI)
whatif forget <export-id>                           delete an imported export
```

- **Where data goes.** `--home`, else `$WHATIF_HOME`, else `~/.local/share/whatif-autoisf` (folders 700, files
  600). An import copies only `databases/androidaps.db`, `-wal` and `-shm` out of a tar; nothing else in the tar
  is extracted. Never point `--home` into a repository.
- **Time zone.** `--tz`, else `$WHATIF_TZ`, else `Europe/Zurich`, set before any AAPS class loads. A row whose
  stored UTC offset does not match the zone is skipped (`TZ_MISMATCH`).
- **Build eras.** Each row is matched to the phone build that wrote it (`versionChanges`): `SAME_CODE` when its
  commit is listed in `src/main/resources/whatif/dosing-equivalent-builds.txt`, `CROSS_VERSION` for the 3.4 fork
  (only the pre-step is compared: variable_sens, loop power level, SMB ratio), `UNKNOWN_BUILD` otherwise.
- **Exit codes.** 0 ok, 1 unexpected error, 2 usage, 3 control or check failed, 4 input error (unreadable
  export, integrity check, unknown schema, no rows, dosing tree changed since the build).

## Checks

| Check | What it guards |
|---|---|
| `GoldenCasesTest` | the jvm build decides the 11 cases of `kusi/replay` as the androidHostTest build does |
| `GlueParityTest` | the copied glue equals the real `invoke()` on every RT field, over every glue branch |
| `ReflectionPointsTest` | the private fields and the internal function `AapsInternals` reaches still exist |
| `KnobRegistryTest` | knob keys, ranges and profile fields; every preference the pre-step reads is mirrored |
| `EchoParserTest` | each console text the tool reads, also against what the real code prints |
| `RowDecoderTest`, `ImportControlE2ETest` | 4.0 and 3.4 rows, tar and folder import, merge of overlapping exports |
| `DeterminismTest` | the order of the loops never changes a result |
| `:kusi:whatif:checkDosingEquivalence` | every build in `dosing-equivalent-builds.txt` has HEAD's dosing code (whole comment lines may differ) |
| `:kusi:whatif:privacyCheck` | no database, tar, file over 1 MB or denied string is tracked here |
| `whatif selfcheck --oracle` | run after every AAPS upgrade, on real imported rows |

When the phone gets a new build: rebuild the tool from that commit, run `checkDosingEquivalence`, and add the
commit to `dosing-equivalent-builds.txt`.

## Privacy

Exports are personal health data. They stay in the private home folder; the tool prints aggregates only
(counts and percentages, no loop values). `privacyCheck` reads its deny list from `$WHATIF_DENY` (comma
separated) or the untracked `~/.config/whatif-autoisf/deny.txt`, so the check itself holds no personal string.

Licence: AGPL-3.0, as AAPS.
