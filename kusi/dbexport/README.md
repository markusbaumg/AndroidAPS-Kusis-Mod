# Database copy (`:kusi:dbexport`)

**Export database copy** saves one checked copy of the AAPS database as a single file in the AAPS folder:
`AAPS/exports/androidaps-<yyyy-MM-dd_HHmmss>.db`. Take it to a computer for
[What-If AutoISF](../whatif/README.md) (`whatif import androidaps-….db`). This is What-If's route B (DESIGN D2, DX04).
Until now the only route was a short swap to a debuggable build plus `adb run-as`, which exposes the pod keys while
the swap lasts.

Nothing here computes anything for the loop, changes a setting, sends anything or opens a share sheet. The database
is read through a connection of its own, opened read-only. The loop keeps running while the copy is made.

## Where it is

- **Configuration → General → Database copy** (the plugin's screen; always on, no settings).
- **Calm home → More → Database copy**, one row above "Open full AAPS". It is shown only where the phone's role allows
  the stock Maintenance element.
- A Quick Launch tile, if you add one for the plugin.

The screen opens with a warning card. The export only starts from the screen's button, after a yes in a question
dialog. If Maintenance protection is set, AAPS then asks for it (PIN or biometric), exactly as the stock exports do.

## What one export does

1. **Refuses** while AAPS tidies the database after its start (the startup VACUUM flag), while a bolus is in the
   queue, without a database file, without an AAPS folder (or when AAPS may no longer write there), and when the
   phone has less free space than 2 × (database + WAL) + 512 MiB. In each case nothing is written.
2. **Copies** with SQLite's `VACUUM INTO` into a private staging folder in the app's `no_backup` folder (mode 700,
   the copy 600). The copy is made over its own read-only connection, using the same bundled SQLite that Room uses.
   Room's connections are never used. It runs only when:
   - the database is in WAL mode, so the copy does not block a loop write. A write that commits during the copy goes
     on and is not in the copy. One exception: if the WAL checkpoint of the daily cleanup (or of Maintenance's
     cleanup or reset) falls into the copy, it waits for the copy for up to Room's busy timeout, and writes wait
     behind it for up to about 3 s. The checkpoint then gives up and runs again next time.
   - `user_version` equals this build's schema (36). Any other value means Room has not opened the database or has
     not finished migrating it.
   `VACUUM INTO` builds no temporary database, unlike the plain VACUUM that ran out of memory at startup.
3. **Checks** the copy before anyone sees it: `PRAGMA integrity_check` = `ok`, the same `user_version`, a rollback
   journal in the file header (bytes 18 and 19 = 1), and no `-wal`, `-shm` or `-journal` file next to it. It also
   computes the sha256.
4. **Saves** it to `AAPS/exports` as `<name>.part`, syncs it to the storage, reads it back, and compares both sha256
   values with the checked copy. Only then is the file renamed to its final name. On any failure the part file is
   deleted. The staged copy is always deleted.
5. **Prunes**: it keeps the newest **2** copies and deletes older ones and any part files. Only exactly these names
   count (`androidaps-\d{4}-\d{2}-\d{2}_\d{6}\.db`). The stock exports (settings, user entries, logs) are never
   touched.
6. **Shows** one line: "Saved androidaps-….db · 612 MB · 48 s", the **What-If id** (the first 12 characters of the
   sha256, the id `whatif import` prints) and how many older copies were removed. A user entry `EXPORT DATABASES`
   (source Maintenance, the file name as note) records it.

While an export runs and its screen is shown, the screen stays on (the stock keep-screen-on effect of the pump
wizards; Overview's own "Keep screen on" setting stays as it is).

"Delete copies" deletes every copy and part file in `AAPS/exports`. It asks first, and the database in AAPS stays as
it is. At start the plugin deletes a staged copy that a stop of AAPS left behind. Each time the screen opens, it
deletes the part files that a stop of AAPS during a save left in `AAPS/exports` (a nearly complete copy the list
would not show). That clean-up waits behind the same lock as an export, so it never meets a running one. The log
lines start with `KUSI db-export:` and name no path.

An error inside an export, even an `Error` such as `OutOfMemoryError`, is caught, logged and shown as a failed
export, and the next export can start. Nothing from this module ends the process the loop runs in.

## What the copy holds

All the history AAPS keeps on the phone: glucose, insulin, carbs, notes, profiles, the loop's decisions (with the
values they used), user entries, device status, and the pump and sensor serial numbers. It does **not** hold
passwords, the Nightscout login or pod keys: those live in the app's preferences and `no_backup` files, which are
never read. The copy is not encrypted (What-If reads it as a plain SQLite file). The warning on the screen says this
in plain words, in English and German, and names who can read the folder: a computer on USB, apps with access to all
files, and sync or backup apps that watch the folder. Review:
[PRIVACY_REVIEW_DB_EXPORT.md](../../docs/kusi/reviews/PRIVACY_REVIEW_DB_EXPORT.md).

## Files

| File | What |
|---|---|
| `DbSnapshot.kt` | the engine: read-only connection, guards, `VACUUM INTO`, checks, cleanup (plain JVM code) |
| `DbExportJob.kt` | one export or delete: refusals, staging, save, read-back, rename, prune |
| `ExportNames.kt` | file names, which names count, pruning |
| `ExportFolder.kt` | the AAPS folder through the Storage Access Framework (`SafExportFolder`), a plain folder for tests, `SyncOnClose` (sync before close) |
| `ExportState.kt` | what the screen shows: idle, running step, done, failed with the reason |
| `DbExporter.kt` | the app-scoped runner: one job at a time on an IO thread behind one lock (export, delete, list with part-file clean-up), catches any `Throwable`, state flows, user entry, log lines |
| `ui/DbExportScreen.kt`, `ui/DbExportContent.kt` | the stateless screen and its plugin content (toolbar, protection) |
| `KusiDbExportPlugin.kt` | the GENERAL plugin, Metro map key 256, always enabled |

Wired in by one `settings.gradle` include and one `:app` dependency (KUSI_PATCHES.md, track db-export).

## Tests

`./gradlew :kusi:dbexport:testDebugUnitTest` runs on the build machine, on real SQLite (the JVM build of the same
bundled engine) and a database built from the real Room schema of this build (`36.json`, all 21 tables), in WAL
mode, with rows still in the `-wal` file:

- `DbSnapshotTest`:
  - the copy is checked, a single WAL-free file with the same `user_version` and every row, mode 600;
  - the live `.db` and `-wal` are byte for byte unchanged;
  - an open write transaction is neither blocked nor copied;
  - a writer keeps committing while `VACUUM INTO` reads (the writer runs before the copy starts, the copy is timed
    and commits inside it are counted), and the copy is one consistent snapshot;
  - another schema, a non-WAL database, a failed copy and a failed check leave nothing behind.
- `DbExportJobTest`: the order of the steps; the file under its final name; the What-If id; the staged copy gone;
  pruning to 2 with other files kept; every refusal before anything is written; a failed write, read-back or
  rename keeps nothing; Delete copies removes only our files; a left-over part file goes when the list is read.
- `DbExporterTest` (Robolectric, the app's `SafExportFolder` over a plain folder): the folder writes through a synced
  descriptor and reads back; opening the screen deletes left-over part files; that clean-up waits for a running
  export; a second export or a delete is refused while one runs; an `Error` inside a job is caught and frees the
  runner.
- `ui/DbExportContentTest` (Robolectric): after the yes, a refused Maintenance protection runs and deletes nothing;
  granted, the export runs.
- `ExportNamesTest`: names, which names count, pruning.
- `DbExportScreenTest` (Robolectric):
  - the warning sits above the button;
  - Export and Delete ask first, and Export runs once on yes;
  - no button acts while an export runs;
  - the result line and the decimal separator are right;
  - before the folder was read it says so, not "No AAPS folder chosen";
  - renders of every state in EN and DE, dark and light, and at font 1.3 (`-Pkusi.dbexport.renderDir=<dir>`).

`-Pkusi.dbexport.sampleDir=<dir>` keeps the synthetic copy of the job test, so you can feed it to `whatif import`
by hand.
