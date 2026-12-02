# How it is built

> ⚠️ **Do not install this on a live system.** It is an unofficial personal build that can dose insulin; read the [safety notice](../../README.md#safety-notice) first.

This page is for readers who want to know how this mod is made, or who want to build it themselves. What it is, what
it looks like and its status are in the [README](../../README.md).

- [Under the hood](#under-the-hood): loop timing, the alarm, the Nightscout fix, the modules and the core hooks, and
  what can change dosing ⚠️
- [Defaults that differ](#defaults-that-differ) ⚠️ from the AutoISF port it is built on
- [AI-assisted design and development](#ai-assisted-design-and-development): how dosing changes are handled, and how
  the screens were designed
- [Build it yourself](#build-it-yourself) and [Install, update and go back](#install-update-and-go-back)

## Under the hood

- **A loop on every 1-minute reading ⚠️.** At loop interval 1, every reading at least 30 s after the last looped one
  runs the loop, as the AAPS 3.4 build did. At intervals 2 to 4 the trigger counts the SMB interval with the same 6 s
  tolerance as the SMB gate; 5 to 10 behave exactly as in the port.
- **Loop-not-running alarm.** An urgent alarm when BG keeps arriving but the loop has made no decision for 15 minutes
  (settable). It only reads data.
- **Nightscout keeps the insulin of a recorded dose with carbs ⚠️.** Carbs always go up as "Carb Correction", so they
  can no longer replace the record of their bolus in Nightscout, so followers and reports see that insulin again. The
  AAPS database always kept both, so the loop's IOB and COB were never wrong
  ([details](KUSI_CHANGES.md#nightscout-carbs), [review](reviews/DOSING_REVIEW_R8_ns_carbs.md)).
- **Additive by design.** New code lives in new modules (`:kusi:calmhome`, `:kusi:widgets`, `:kusi:safety`,
  `:kusi:replay`, `:kusi:testapp`, and the desktop tool `:kusi:whatif`). A core file gets at most a thin hook marked
  `// KUSI: <topic>`, each listed with its guarding test in [KUSI_PATCHES.md](KUSI_PATCHES.md).
- **What can change dosing ⚠️.** The `determine_basal` code is unchanged apart from one display-only hook. Dosing can
  still change through defaults (including the Objectives switch), one-time migrations of stored settings, guards on
  two AutoISF inputs, loop timing at loop intervals 1 to 4, and a few pump, queue and history fixes. Each of these is
  marked ⚠️ in [KUSI_CHANGES.md](KUSI_CHANGES.md); the [dosing reviews](reviews/README.md) cover
  this mod's own dosing code.
- **What if?** [What-If AutoISF](../../kusi/whatif/README.md) is a desktop tool that replays recorded loops through the
  phone's own AutoISF code with other settings. It is not part of the apps and never doses.

## Defaults that differ

| Setting | AutoISF port (base) | This mod | Why |
|---|---|---|---|
| ⚠️ Objectives | on | **off** | A policy decision of the maintainer for experienced users, not a recommendation |
| ⚠️ Loop interval | 5 min | **1 min** | The same cadence as the 3.4 build on a 1-minute CGM |
| ⚠️ SMB delivery ratio | 0.5 | **0.2** | The AutoISF 3.2.1 default |
| ⚠️ Activity monitor step source | Automatic | **Phone** | AutoISF 3.2.1 behaviour. Watch steps are used only when the watch is worn and has been counting for an hour. |
| ⚠️ Max minutes of basal to limit SMB (and the UAM version): upper limit | 120 | **600** | The default is unchanged; only the allowed range is wider |
| Loop-not-running alarm | – | **on, 15 min** | New |
| Calm home | – | **off** | Opt-in; the stock overview stays the start screen |
| Watch-face bolus ball | – | **off** | Opt-in |
| Home-widget quick bolus | – | **off** (build option) | I decided against it; doses from the widget go through the calculator |

Every change, grouped by area, with ⚠️ and its status: **[KUSI_CHANGES.md](KUSI_CHANGES.md)**.

## AI-assisted design and development

This mod is developed and designed with AI assistance (Claude). I describe what I want in plain words, often by
voice; AI does much of the drafting, the coding and the checking, and I decide what ships, install it at a quiet
moment and live with it. Two rules keep that honest: a change that can affect dosing takes its own path, and a design
test run with AI is labelled as what it is.

### How dosing changes are handled

- **Changes to this mod's own dosing code, limits and loop timing** are separate `DOSING:` commits with a written
  review and tests, merged only on the maintainer's decision. Every review is listed in the
  [dosing reviews](reviews/README.md).
- **Decided without a dosing review:** the Objectives switch and the insulin-first watch input were decided by the
  maintainer without a dosing review; they are recorded in [KUSI_PATCHES.md](KUSI_PATCHES.md). The history retention
  setting has its review in [DOSING_REVIEW_R3.md](reviews/DOSING_REVIEW_R3.md), section (3); its value is the
  maintainer's decision.
- **A design panel never stands in for a dosing review.** Its scores are not evidence that a design is safe.

### How the screens were designed

- **Alternatives and judges.** AI design teams draw competing alternatives, never just one design. Three AI judges
  score them for safety, UX and feasibility, weighted 0.5, 0.3 and 0.2, and safety decides; every declined idea is
  written down with its reason.
- **Simulated persona panels.** AI personas, from a loop developer to a teen diagnosed four months ago, live through
  a day with the mock-ups or with renders of the real code, and score them; a critical misreading fails a round. They
  are simulated personas (AI), not real people; not a clinical or usability study.
- **Render audits.** The real code of Calm home, the widgets and the watch faces is rendered off-device in the states
  and sizes of each surface's catalogue (for the widgets and Calm home also in English and German and at several font
  sizes), and a test fails on text that is cut, overlapping or too close to an edge. The audits prove that nothing is cut off or overlapping; they do not prove that
  a design is safe.
- **Real use.** I install each build at a quiet moment and live with it; what bothers me becomes the next brief.

The whole story, with the first concepts, the judges' scores, the render audits and the records of each surface:
the [design record](design-record.md). Every panel, with its personas and what it found:
[simulated personas](personas/README.md).

> ⚠️ **Do not install this on a live system.** It is an unofficial personal build that can dose insulin; read the [safety notice](../../README.md#safety-notice) first.

## Build it yourself

No ready-made APK is provided. You build and sign it yourself.

1. Install Android Studio or a JDK 21, and clone this repository.
2. Build the phone app and the watch app together, signed with **your own** key. For an in-place
   update, use the same key as the AAPS you have installed now:

   ```sh
   ./gradlew :app:assembleFullRelease :wear:assembleFullRelease \
     -I kusi/version-code.init.gradle -PkusiVersionCode=1600 \
     -Pandroid.injected.signing.store.file=/path/to/your.keystore \
     -Pandroid.injected.signing.store.password=… \
     -Pandroid.injected.signing.key.alias=… \
     -Pandroid.injected.signing.key.password=…
   ```

   The init script sets the same versionCode on both APKs, without editing a build file. Use at
   least 1600 and raise it for every build you install. The `Makefile` in this tree is set up for
   the maintainer's machine and will be made generic before a release. Its `install-phone` and
   `install-watch` targets check the device type and the device's real serial before they install:
   the phone and the watch APK share the package name and the certificate, so Android would take
   either APK on either device. The serial comes from a private file, see
   [Private device file and push guard](#private-device-file-and-push-guard).
3. **Test app (optional):** `kusi/testapp` builds "AAPS 4 Test", a separate package that runs next
   to your real AAPS. It allows only the virtual pump and switches off Nightscout, SMS, cloud and
   watch. See [kusi/testapp/README.md](../../kusi/testapp/README.md).

### Private device file and push guard

The `Makefile` holds no device serial. The install targets read the loop phone's serial from a
private device file outside the repository, and a pre-push hook refuses a push that would publish a
serial, a key or a password.

1. **Keep the private values in a private repository of your own,** in a folder named like this
   repository (`AndroidAPS-Kusis-Mod/`), with two files: `devices.mk` with
   `LOOP_SERIAL := <the loop phone's serial>` (`adb shell getprop ro.serialno`; a `WATCH_SERIAL`
   line is optional) and `deny.txt` with the strings that must never be pushed, one per line (the
   serials). The maintainer keeps them in a private vault repository; clone yours to
   `~/dev/env-vault`, or pass `ENV_VAULT=/path/to/vault`.
2. **`make secrets-setup`** links both files into `~/.config/kusi/`. It prints paths, never
   contents, and refuses to overwrite a different file that is already there. Instead of the link,
   a gitignored `local.mk` in the work tree with `LOOP_SERIAL := …` works too, and
   `KUSI_DEVICES=/path/devices.mk` points to another file.
3. **`make hooks`** installs the pre-push hook into the clone's common git dir, so it guards every
   branch and every worktree, and copies the guard
   ([kusi/tools/prepush-guard.sh](../../kusi/tools/prepush-guard.sh)) to `~/.config/kusi/`, so it
   also runs when a branch without the script is pushed. Run it again after the guard changes.
   Every other clone of the repository needs its own hook:
   `make hooks HOOK_REPO=/path/to/that/clone`.

- **Fail-safe:** without the device file (`LOOP_SERIAL` empty), or with a `LOOP_SERIAL` that is not
  a plain serial (letters and digits only, so a left-over placeholder like `<serial>` does not
  count), `make install-phone` and `make install-test` treat every phone as the loop phone, refuse
  without `LOOP_PHONE=yes` and print how to set up the file. `make install-watch` still checks the
  hardware type, so it never installs on a phone.
- **What the guard scans:** for every pushed branch or tag, the commits the remote does not have yet
  (commits of the public upstream repositories this mod is built on are skipped): their added lines,
  file names and commit messages, the whole contents of added binary files (UTF-16 text too), the
  message of an annotated tag, and the pushed ref names.
- **What the guard refuses:** a term of `~/.config/kusi/deny.txt` (and of the What-If deny list when
  it exists; case-insensitive, and the term is never printed; in binary contents only terms of 6 or
  more characters); the signing passwords from your local `keystore.properties`, read at run time
  and never printed; a key or secret file, whatever the case of its name (`*.jks`, `*.keystore`,
  `*.p12`, `*.pfx`, `*.pem`, `*.key`, `*keystore.properties*`, `.env`, `.env.*`, `*.env`,
  `google-services.json`, `devices.mk`, `local.mk`, `id_rsa` and the like, except the upstream
  `_docs/demo_keystore.jks` and `app/google-services.json` and the test app's dummy
  `kusi/testapp/google-services.json`); a password or token assignment with a literal value (in
  code quoted, in config files also unquoted, in docs unquoted after `=`); and `adb -s` (also
  after other adb options) or `ANDROID_SERIAL=` followed by a literal device id. Without
  `deny.txt` it warns and still runs the other checks. Without the guard copy the hook refuses the
  push. Dry run: `bash kusi/tools/prepush-guard.sh --dry-run origin <branch>[:<remote branch>]`.
- **What it cannot stop:** `git push --no-verify`, edits on the GitHub web site, a
  `core.hooksPath` set later (git then never runs the hook; `make hooks` refuses to install while
  it is set) and the contents of Git LFS files.
- **Escape hatch:** `KUSI_PUSH_GUARD=off git push …` skips the guard for that one push and says so
  loudly. Use it only for a deliberate exception.

> ⚠️ **Do not install this on a live system.** It is an unofficial personal build that can dose insulin; read the [safety notice](../../README.md#safety-notice) first.

## Install, update and go back

- **Export your settings first.**
- **Install the phone app and the watch app as a matched pair.** They share the phone–watch data
  contract.
- **From AutoISF 3.2.1 on AAPS 3.4** (same package, same key): an in-place update keeps the database
  and carries over what you had, instead of falling back silently to AAPS 4 defaults: the SMB delivery
  ratio default 0.2, the exercise target converted once to mg/dL, the Libre slope/offset correction
  (only if 3.4 really applied it to the sensor in use) and, from the 3.4 build of this mod, an
  SMB-minutes value above 120, the history retention, the selected watch face, a placed lock-screen
  widget, the home widget's tint and amounts, the overview graph setup and buttons, and the loop on
  every reading. Place the home widget again as "AAPS kusi".
- **From the port (`4.0.0-aisf3.2.1`, signed with your key):** an in-place update is possible. The
  migrations are meant to do nothing there, but this path is untested. ⚠️ **The changed defaults do
  apply:** every setting you never saved takes this mod's default after the update. That is loop
  interval 1 instead of 5 (the loop then runs on every reading of a 1-minute CGM), SMB delivery ratio
  0.2 instead of 0.5 (in simple mode always), and step source phone instead of automatic. The
  Objectives are off for everyone. See [Defaults that differ](#defaults-that-differ), and check
  these settings before you close the loop.
- **Going back is a one-way door.** Because the versionCode is 1600, going back to an official AAPS
  or port build (1500) is a downgrade, which Android does not allow in place. You would have to
  export, deal with the running pod, uninstall (this wipes the database and the pod pairing),
  reinstall and import.
