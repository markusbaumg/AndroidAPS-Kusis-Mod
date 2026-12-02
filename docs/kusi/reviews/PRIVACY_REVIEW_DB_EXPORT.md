# Privacy and loop review: Database copy (`:kusi:dbexport`)

Package P10 (DX04, What-If route B), branch `kusi/4.0.0-db-export`, on top of the build 1614 candidate. This is not a
dosing review: the change reads the database and writes a file, and touches no dosing path. It records what the copy
holds, who can read it, what keeps it away from the loop, and what is left for the owner to decide.

## What changes

- A new module `:kusi:dbexport`: one GENERAL plugin (Metro key 256, always enabled, no settings) with one screen.
- One row in Calm home's More sheet that opens that screen. It is shown only where the stock Maintenance element is
  allowed.
- One `settings.gradle` include, one `:app` dependency, one CI task. No core source file changes.
- No file under `kusi/whatif/dosing-paths.txt` changes, and `checkDosingEquivalence` passes.

## What the copy holds

Checked against the Room schema of this build (`36.json`, 21 tables):

| Kind | Where |
|---|---|
| Health data | glucose values, boluses, carbs, temp basals, extended boluses, profile switches (with the profiles), temp targets, therapy events, TDDs, calibrations, heart rate, steps, running modes |
| The loop's decisions | `apsResults` (glucose status, IOB, profile, autosens, meal data and the result of every run), `deviceStatus` |
| Free text | notes on boluses, carbs, therapy events and calculator results; food names; user entries (`note`, `values`). User entries of client control carry the name the owner gave each paired client device as their note, which may be another person's name. |
| Identifiers | the pump serial (`pumpSerial` on most tables), the Nightscout record ids (`nightscoutId`, `nightscoutSystemId`), the phone model (`deviceStatus.device`, `heartRate.device`, `stepsCount.device`), the git remote and commit of each installed build (`versionChanges`) |
| Settings history | `preferenceChanges` (key and value) exists in the schema, but nothing in this build writes it (no insert anywhere in the code) |

What it does **not** hold: passwords, the Nightscout URL and API secret, cloud tokens, client-control secrets, pod or
pump keys and pairing data. They live in the app's shared preferences and in `no_backup` files. The export never
opens those files. It opens only the database file that Room opens (`DatabaseConfig`), through SQLite.

The screen's warning says this in plain words, EN and DE: all the history, pump and sensor serials, no passwords, no
Nightscout login, no pod keys. It also says that the copy is not encrypted (the stock settings export is encrypted
with the master password; this copy is a plain SQLite file, which What-If needs).

## Where it goes and who can read it

- **Staging**: `no_backup/kusi_db_export/` inside the app's private storage, folder 700, copy 600. Android's backup
  leaves `no_backup` out. The staged copy is deleted after every run, and at the plugin's start if a run was cut
  short.
- **Result**: the AAPS folder the owner chose for the stock exports (Maintenance → AAPS directory), subfolder
  `exports`, through the Storage Access Framework. This folder is shared storage. It can be read by:
  - a computer on a USB cable while the phone is unlocked;
  - apps with "All files access";
  - a file sync or backup app that the owner has pointed at that folder.

  The warning names all three. Whether a sync app watches that folder is the owner's own setup (see "Left open").
- **Nothing else**: no network call, no share intent, no `FileProvider` and no content URI handed to another app. The
  log lines (`KUSI db-export: …`) carry the size, the time, the What-If id and the reason of a refusal, never a path
  or row content. A user entry `EXPORT DATABASES` records the file name.
- **How long**: each export keeps the newest 2 copies and deletes older ones and any part files. "Delete copies"
  deletes them all after a question. The screen lists the copies with size and date, so a forgotten copy stays
  visible.
- **A run cut short**: if AAPS is ended while it saves or reads back (an app update, a reboot, the system ending it),
  a nearly complete copy stays in `exports` as `androidaps-<date>.db.part`, which the list does not show. The screen
  deletes such part files each time it opens, and the next export deletes them too. The clean-up waits behind the
  same lock as an export, so it never deletes the part file of a running export (only this module writes these
  names). The private staged copy is deleted at the plugin's start.
- **On the storage**: the saved file is synced to the storage before it is closed, read back and only then renamed,
  so a power cut right after an export cannot leave a short file under the final name.

## Who can start it

- Only from the screen's button, after a yes in a question dialog that repeats the warning. Then AAPS asks for the
  Maintenance (preferences) protection, if one is set, as the stock exports do.
- The Calm home row is hidden where the phone's role does not allow the stock Maintenance element.
- No automation, no Quick Launch action that exports (a tile only opens the screen), no intent, no broadcast.

## The loop

The copy is made over a connection of its own, opened read-only, using the same bundled SQLite library that Room
uses. Using the same native library matters: a second SQLite library in the process could drop Room's POSIX locks
and corrupt the database. Room's own connections are never used, so the copy never takes a connection from the loop.

- **WAL only.** The copy is one read transaction. In WAL mode a reader never blocks a writer, so the loop, the CGM
  and the pump queue write as usual. The copy is the snapshot of the last commit. Tests show a write transaction that
  was open during the copy commits afterwards and is not in the copy, and a writer keeps committing while
  `VACUUM INTO` reads (the test times the copy and counts the commits inside it). A database not in WAL mode is
  refused, because there the copy would block writers.
- **One wait, at most about 3 s.** A `PRAGMA wal_checkpoint(TRUNCATE)` on Room's writer connection (the daily
  cleanup, Maintenance's cleanup and database reset) needs every reader gone. If it falls inside the copy, it holds
  the WAL write lock and waits for the copy's reader for up to Room's busy timeout (3 s in room-runtime 2.8.5). Loop
  and pump writes queue behind it for that time. The checkpoint then reports busy, no data is lost, and the WAL is
  truncated on its next pass. Outside that case no loop write waits for the copy.
- **Schema guard.** `user_version` must equal this build's schema (36). While Room has not opened the database, or
  is migrating it, the version differs and the export is refused.
- **Startup maintenance guard.** While the startup VACUUM flag is set, the export is refused.
- **Memory.** The bundled engine is built with `TEMP_STORE=3`: temporary data always stays in memory (the JVM build
  of the same version, 3.50.1, reports it; the Android build comes from the same sources). That is why the plain
  startup VACUUM, which builds a whole temporary database, needs memory the size of the database and ran out of it.
  `VACUUM INTO` builds no temporary database: it writes the copy straight into its file, table by table, with the
  page cache (2 MB by default) in memory.
- **Bolus guard.** While the command queue holds a bolus, the export is refused.
- **Space guard.** It refuses below 2 × (database + WAL) + 512 MiB free, so neither the copy nor the saved file can
  fill the phone.
- **Cost.** About a minute of IO on one background thread (an estimate, to be measured at the first export on the
  phone), once, when the owner asks. During that minute the WAL
  cannot be checkpointed past the copy's snapshot, so it grows by that minute's writes and is checkpointed after.
  Nothing runs in the background otherwise.
- **The live files are not changed.** A test compares the `.db` and `-wal` bytes before and after a copy.
- **Errors stay inside the feature.** The export runs in the process that runs the loop. Each job catches any
  `Throwable`, an `Error` such as `OutOfMemoryError` too (as the startup VACUUM does), logs it without paths, shows a
  failed export and frees the screen for the next try. The coroutine scope has a handler for anything that still gets
  through, so nothing from this optional feature ends the app.

## Tests

`:kusi:dbexport:testDebugUnitTest` runs on real SQLite (the JVM build of the same bundled engine) with the real
schema of this build, rows still in the WAL: see the module [README](../../../kusi/dbexport/README.md#tests). Robolectric
tests run the app's runner and folder code: the part-file clean-up, its lock against a running export, an `Error`
inside a job, and that a refused Maintenance protection runs and deletes nothing.
`:kusi:calmhome` tests the More row (role gating, route name, one tap closes the sheet). `:app` tests that the plugin
reaches the graph under 256 and that the wiring lines exist.

## Left open for the owner

1. **Keep 2 copies?** Fewer copies means less health data lying in shared storage. 2 lets one copy be compared with
   the next.
2. **Sync apps.** If a backup or sync app watches the AAPS folder, it uploads the copy. Exclude `exports` there, or
   delete the copies after taking them.
3. **First export on the phone.** At a quiet moment, with the owner's go: one export, then on the computer
   `sqlite3 <file> "PRAGMA integrity_check"` and `whatif import <file>` (the id must match the screen). Measure the
   time (the screen says "about a minute", which is an estimate) and the WAL size during the copy, and check that the
   loop ran on time during it.
4. **No wake lock.** While an export runs and its screen is shown, the screen stays on (the stock keep-screen-on
   effect of the pump wizards, which gives back only what it added). If the owner leaves the screen and the phone
   sleeps mid-copy, the copy may pause until the phone wakes. It is never left half-saved: the part file is renamed
   only after its read-back. A partial wake lock for the minute of the copy would be the next step if the first
   export on the phone shows pauses.
