<h1 align="center">AndroidAPS · Kusi's Mod</h1>

<p align="center"><b>This is how good AAPS could look.</b></p>

<p align="center">
An unofficial mod of AndroidAPS 4.0.0 with AutoISF 3.2.1. It adds a glass home widget, a lock-screen
widget, three native watch faces and a watch bolus flow that shows what a dose will do before you
confirm it. The loop runs on every 1-minute reading.
</p>

<p align="center">
  <img src="docs/kusi/img/watch-faces.webp" width="100%"
       alt="The three watch faces of this mod side by side: AAPS Halo, AAPS Glass and AAPS Orbit, each showing a glucose of 7.1 mmol/L, flat trend, IOB, carbs and loop age">
</p>
<p align="center"><sub>Wear OS emulator, synthetic data, watch set to German.</sub></p>

---

## ⚠️ READ THIS FIRST – SAFETY NOTICE

**This software can control an insulin pump. Wrong insulin doses can cause severe hypoglycemia,
diabetic ketoacidosis, loss of consciousness or death.**

- **This is an unofficial, experimental, personal build.** It is NOT an official AndroidAPS release.
  It is NOT supported, reviewed or approved by the AndroidAPS team, by the AutoISF authors or by the
  author of the AAPS 4 AutoISF port it is built on.
- **This is not a medical device.** It is not approved by any health authority (FDA, CE, MDR or
  any other). It is not medical advice.
- **You use it entirely at your own risk.** You alone are responsible for building it, installing
  it, choosing every setting and every insulin dose that results from it.
- **No warranty of any kind.** The software is provided "as is". The authors and contributors
  accept no liability for any harm, injury, damage or loss, direct or indirect, that results from
  using, building or sharing it (see the license, sections 15 and 16).
- **Test first, without risk:** use the virtual pump or **Open Loop** for several days. Only move
  to Closed Loop when every result has made sense to you. Then start with careful limits
  (max IOB, max SMB, AutoISF min/max).
- **This build removes a safety net.** The AAPS Objectives are switched off, so the app will not stop
  you from closing the loop or enabling SMB and automations on day one. You have to do those
  learning steps yourself.
- **Some defaults differ** from AAPS and from the AutoISF port (see
  [Defaults that differ](#defaults-that-differ)). They also apply after an in-place update to every
  setting you never saved. Check every setting after you install it.
- **Changes marked ⚠️** in [KUSI_CHANGES.md](KUSI_CHANGES.md) and in the
  [base changelog](CHANGELOG-autoISF.md) can change how much insulin is given. Read them before you
  install or update.
- **It has been tested on one setup only** (see [Status](#status)). Every other pump, CGM, phone and
  watch is untested.
- **Always keep a backup plan:** a blood glucose meter, fast carbs, an insulin pen and a way to stop
  the loop at any time.
- **Do not use it** if you do not understand how AndroidAPS, OpenAPS/SMB and AutoISF work, or if
  you cannot check and correct what the loop is doing.
- **Talk to your diabetes team** before you change your therapy.

**If you do not accept these terms, do not build, install or use this software.**

---

## What it is

```
nightscout/AndroidAPS 4.0.0
 └─ AutoISF 3.2.1 on AAPS 4: the community port by bjr (blaqone/AAPS-autoISF, branch aaps4-autoisf)
     └─ this mod: widgets, watch faces, watch bolus flow, loop timing, safety guards,
                  settings carry-over from AutoISF 3.2.1 on AAPS 3.4, early upstream fixes
```

- **Everything the port does is still here:** AutoISF 3.2.1 on AAPS 4.0.0, 1-minute CGM values, the
  loop interval setting, UKF smoothing, the CGM slope/offset correction, scenes and automations for
  AutoISF, and the AutoISF chip. The port's own description is kept in
  [docs/README_AAPS4_AUTOISF.md](docs/README_AAPS4_AUTOISF.md), with the
  [AutoISF v4 guide](docs/AutoISF-v4-Guide.md). The defaults named there are the port's; this mod's
  are in [Defaults that differ](#defaults-that-differ).
- **It grew out of a personal build** of AAPS 3.4.2.6 + AutoISF 3.2.1 that ran as a daily closed
  loop. That build's improvements were ported to AAPS 4, and gaps found during the port were fixed.
- **Additive by design.** New code lives in new modules (`:kusi:widgets`, `:kusi:safety`,
  `:kusi:replay`, `:kusi:testapp`) and in `kusi` packages. A core file gets at most a thin hook
  marked `// KUSI: <topic>`, and every hook is listed with its guarding test in
  [KUSI_PATCHES.md](KUSI_PATCHES.md). `git grep "KUSI:"` shows every hook of this mod. Upstream
  fixes ported unchanged carry no marker; they are listed in [KUSI_BACKPORTS.md](KUSI_BACKPORTS.md).
  On top of the port, that is about 150 commits and 430 files, of which 333 are new.
- **What can change dosing.** The `determine_basal` code is unchanged apart from one display-only
  hook. Dosing can still change through defaults (including the Objectives switch), one-time
  migrations of stored settings, guards on two AutoISF inputs, loop timing at loop intervals 1 to 4,
  and a few pump, queue and history fixes. Each of these is marked ⚠️.

## Highlights

### Three native watch faces: Halo, Glass and Orbit

<img src="docs/kusi/img/watch-states.webp" width="100%"
     alt="Grid of the three faces in five states: in range, low and falling fast, high and rising, a reading 20 minutes old (struck-through value), and the last loop 15 minutes ago; a fourth row shows the shared always-on display">

- Three faces drawn natively on the canvas. They share one design for every state: in range, low,
  high, old reading, loop late, loop off and phone out of reach.
- Low and high also carry a word (LOW/HIGH, or TIEF/HOCH in German as on these screenshots), so they
  never rely on colour alone. An old reading is struck through.
- One calm black-and-white always-on display, the same on all three faces.
- **AAPS Halo** has a gradient ring with the target band and a 30-minute trend tail, and a loop pill
  with IOB (and COB while carbs are on board). **AAPS Glass** has frosted cards, an aurora in the
  colour of the BG range and a 3-hour sparkline with a 45-minute forecast. **AAPS Orbit** puts loop,
  IOB, temp target, carbs and basal on discs around the dial.
- The loop age comes from the phone's real loop run time, so a loop that runs without changing
  anything still looks fresh.
- Each face has its own settings screen. You can open it from the system face editor or from the AAPS
  watch menu.

<img src="docs/kusi/img/watch-status.webp" width="100%"
     alt="Five faces showing loop disabled, open loop, low reservoir, long values with IOB 12.35 U and TBR 250 %, and a low with the last loop 15 minutes ago">

### Ask for a bolus from the wrist, and let the phone decide ⚠️

<img src="docs/kusi/img/watch-bolus.webp" width="100%"
     alt="Bolus request flow on the watch: opt-in ball, armed ball, quick picker with 0.5 / 1.0 / 1.5 U, request sent, confirm screen with the expected effect; guards: picker blocked while low, ball off when the phone is out of reach, no ball when wear control is off, wizard result and final confirmation">

- **Off by default.** When you switch it on, each face gets a bolus ball. A double tap either asks for
  a fixed amount (0.5 or 1.0 U) or opens a quick picker (0.5 / 1.0 U, and 1.5 U behind its own
  switch).
- **The watch only asks.** It sends the stock bolus pre-check, the same message as the AAPS watch
  bolus screen. The phone applies its own limits and answers with the standard confirmation, so
  nothing is delivered from the watch alone.
- **Guards before anything is sent:** an 800 ms double-tap window and a 5 s cooldown; no ball in
  always-on mode or when Wear control is off on the phone; a disabled ball while the phone is out of
  reach, the data is old or the amount is above max bolus; and in the picker, every amount turns off
  while BG is low or falling fast.
- **The confirm screen shows what the dose will do.** It shows the approximate BG drop (dose × profile
  ISF), IOB before and after, the carbs the dose covers (dose × IC), delivery time and peak, and
  warning chips (low, falling, old data, recent bolus, near max). Everything is marked approximate.
  The screen is display-only: it never blocks or changes the confirmation.

<p>
  <img src="docs/kusi/img/watch-confirm.webp" width="260" alt="Watch confirm screen for a 0.50 U bolus with the effect card: about −1.2 mmol/L, IOB 1.25 to 1.75 U, carbs covered about 6.5 g">
  <img src="docs/kusi/img/watch-picker.webp" width="260" alt="Quick-bolus picker on the watch with the buttons 0.5, 1.0 and 1.5 U, the current glucose and IOB">
</p>

### Lock-screen widget

<img src="docs/kusi/img/lock-widget-states.webp" width="100%"
     alt="Lock-screen widget in six states on a dark and on a bright wallpaper: low 3.4 falling, urgent low 2.8, high 14.2, very high 22.2 rising fast, no data, in range 9.9 with a long IOB value">

- Glucose, trend and IOB under the lock-screen clock, readable without unlocking. It has no buttons,
  so any treatment still needs an unlocked phone.
- One extra line appears only when it matters: a loop problem, a temp target, an unusual basal or
  carbs on board. The larger size adds the 24-hour time in range.
- It shows LOW (an urgent low gets a doubled outline), OLD and NO DATA pills at every size, and HIGH
  when the widget has room for it (sizes M and L). The tiles above fall back to size S, so their high
  values have no pill.
- It picks light or ink type from the wallpaper colours and sets the scrim from the wallpaper
  brightness.
- It is made for Samsung Good Lock LockStar, in sizes S, M and L. Other lock screens are untested.

### Home widget "Luft" ⚠️

*Screenshot to follow.*

- A frosted-glass home widget with an adjustable tint, placed as **"AAPS kusi"** next to the stock
  widgets.
- The top line shows the profile, the target or temp target with its remaining time, the current ISF
  from the last loop run (with the AutoISF factor when it is not 1), and a basal chip that appears
  only when basal differs from the profile.
- Below that: a large BG with trend and age, time-in-range bars for 24 h, 7 days and 30 days (the same
  rule as the statistics screen), IOB, COB, insulin over 24 h, and the 14-day mean with an HbA1c
  estimate.
- An old reading is greyed and struck through, and a low always takes over the widget. The widget
  only reads data and never runs AutoISF for display.
- A calculator pill opens the bolus wizard after app protection. A quick-bolus pill is compiled in,
  but it is **switched off** in this build until it has been tested on a device.

### A loop on every 1-minute reading ⚠️

At loop interval 1, the port still skipped some readings around SMBs. In this mod, every reading at
least 30 s after the last looped one runs the loop, as the AAPS 3.4 build did. At loop intervals 2 to
4, the trigger counts the SMB interval with the same 6 s tolerance as the SMB gate, so it no longer
leaves out a reading in which an SMB is already allowed. That can change which readings run the loop.
Loop intervals 5 to 10 behave exactly as in the port. The SMB interval is still enforced where it was
before (in the APS, the loop and the SMB command). Tests pin the cadence at exact timing and with
reading jitter.

### Loop-not-running alarm

An urgent alarm with sound, and optionally a Nightscout announcement, when BG is arriving but the loop
has made no decision for 15 minutes (you can set this, and it is never less than the loop interval
plus 5 minutes). It is measured from the first reading the loop did not handle, so a sensor gap or
warm-up does not cause a false alarm. Neither AAPS 3.4 nor AAPS 4 has this alarm. It only reads data.

### Coming from AutoISF 3.2.1 on AAPS 3.4 ⚠️

An in-place update keeps what you had, instead of falling back silently to AAPS 4 defaults:

- The SMB delivery ratio default goes back to 0.2, the AutoISF 3.2.1 default (the port used 0.5).
- The exercise target (`half_basal_exercise_target`) is converted from mmol/L to mg/dL once, and its
  value is range-checked when it is read.
- The Libre slope/offset correction is carried over, but only if 3.4 really applied it to the sensor
  in use.

Coming from the 3.4 build of this mod, you also keep these:

- An SMB-minutes value above 120 stays settable. It is no longer clamped to 120 the first time the
  settings slider is touched.
- The history retention setting, the selected watch face and a placed lock-screen widget.
- The loop on every reading (loop interval default 1).
- versionCode 1600, so Android refuses to put an older 3.4 APK over the migrated data.

## Defaults that differ

| Setting | AutoISF port (base) | This mod | Why |
|---|---|---|---|
| ⚠️ Objectives | on | **off** | A policy decision of the maintainer for experienced users, not a recommendation |
| ⚠️ Loop interval | 5 min | **1 min** | The same cadence as the 3.4 build on a 1-minute CGM |
| ⚠️ SMB delivery ratio | 0.5 | **0.2** | The AutoISF 3.2.1 default |
| ⚠️ Activity monitor step source | Automatic | **Phone** | AutoISF 3.2.1 behaviour. Watch steps are used only when the watch is worn and has been counting for an hour. |
| ⚠️ Max minutes of basal to limit SMB (and the UAM version): upper limit | 120 | **600** | The default is unchanged; only the allowed range is wider |
| Loop-not-running alarm | – | **on, 15 min** | New |
| Watch-face bolus ball | – | **off** | Opt-in |
| Home-widget quick bolus | – | **off** (build option) | Not yet device-tested |

## What is different from the port

| Area | AAPS 4 + AutoISF port | This mod |
|---|---|---|
| Home screen | Stock widgets | Adds the "Luft" glass widget. The stock widgets stay. |
| Lock screen | – | Text-only lock-screen widget |
| Watch | Stock faces and screens | Adds Halo, Glass and Orbit, the bolus ball and picker, and a confirm screen with effect, timing and warnings. The tile starts with Insulin, and the watch Treatment screen has no carbs page. |
| ⚠️ Loop timing | At interval 1, some readings are skipped around SMBs. At 2 to 4, the trigger counts the SMB interval without the gate's 6 s tolerance. | Every reading at interval 1. At 2 to 4, the trigger uses the gate's 6 s tolerance. 5 to 10 unchanged. |
| Loop health | – | Loop-not-running alarm. The watch shows the real loop run time. |
| ⚠️ Database cleanup | Can delete a profile, running mode or temp target that is still in force. Fixed 186 days. | Records still in force are kept. Retention can be set from 16 to 186 days. |
| ⚠️ AutoISF inputs | Watch steps count even when the watch is not worn. An undefined automation state stops the APS run. | Not-worn and start-up guards for watch steps. An undefined state is logged and skipped. |
| ⚠️ Fixes | 4.0.0 | Plus 17 upstream commits from AndroidAPS `dev` (15 fixes for crashes, lost data, the queue and Nightscout sync, and 2 test fixes), and the Omnipod DASH 16.15 U bolus fix |
| ⚠️ Battery | NSClient keeps the CPU awake for the whole service life | Wake lock only around socket work. Fewer flash writes from UKF and on the watch. |
| Logs | Tokens can appear in log files | Nightscout tokens masked in the HTTP log; the settings export no longer logs secret values. 7 days / 500 MB of logs. Logs still hold health data: share them only privately. |

All changes, grouped by area, with their status: **[KUSI_CHANGES.md](KUSI_CHANGES.md)**.

## Status

- **Not released.** This is a private repository and a personal build. There is no APK and no
  release tag.
  The version name is still the port's `4.0.0-aisf3.2.1`, and the versionCode is 1600. The planned
  public scheme is `4.0.0-aisf3.2.1-kusi.<n>`.
- **Tested with:** Omnipod DASH; FreeStyle Libre 3 through Juggluco (1-minute readings); a Samsung
  phone with One UI and Good Lock LockStar; a Samsung Galaxy Watch (3.4 line) and a Wear OS 4
  emulator (4.x faces). Nothing else has been tried.
- **The 4.x line is new.** It replaces the 3.4 line on the maintainer's own setup from late November
  2026. Nobody else has run it yet.
- **Still in progress** (on branches, not merged): carrying the 3.4 home-widget tint, the overview
  graph setup and the overview buttons over to 4.x; widget texts in the phone's language; clipping
  fixes for large fonts; German texts and polish on the watch. Three dosing-relevant changes ⚠️ are
  also waiting: starting the new home widget with the 3.4 widget's quick-bolus amounts, running the
  loop right after the IOB/COB step, and uploading carbs to Nightscout as "Carb Correction".
  [KUSI_CHANGES.md](KUSI_CHANGES.md#in-flight) lists them.
- **Known limitations:**
  - With Omnipod DASH, for 3 hours after a daylight-saving change, AAPS 4.0.0 refuses manual boluses
    and temp basals from the phone. Upstream's automatic DASH time handling (PR #5506) is not in this
    build.
  - The faces are classic Wear OS watch faces. A Wear OS 5 emulator image did not accept them, so
    newer watches may not.
  - The texts this mod adds exist in English and German only. Other languages fall back to English.
  - The NSClient wake-lock change can delay the 1 s SMB-fallback temp basal to the next wake-up. While
    CGM readings arrive, that is at most about one reading later.
  - This mod does not make the port identical to AutoISF 3.2.1. The remaining differences are
    measured and listed in [KUSI_CHANGES.md](KUSI_CHANGES.md#measured-not-changed).
- **Developed with AI assistance** (Claude). Changes to this mod's own dosing code, limits and loop
  timing are separate `DOSING:` commits with a written review and tests, merged only on the
  maintainer's decision. The Objectives switch, the history retention setting and the insulin-first
  watch input were decided by the maintainer without a dosing review; they are recorded in
  [KUSI_PATCHES.md](KUSI_PATCHES.md). The upstream fixes keep their upstream authors
  ([KUSI_BACKPORTS.md](KUSI_BACKPORTS.md)).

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
   the maintainer's machine and will be made generic before a release.
3. **Test app (optional):** `kusi/testapp` builds "AAPS 4 Test", a separate package that runs next
   to your real AAPS. It allows only the virtual pump and switches off Nightscout, SMS, cloud and
   watch. See [kusi/testapp/README.md](kusi/testapp/README.md).

### Install, update and go back

- **Export your settings first.**
- **Install the phone app and the watch app as a matched pair.** They share the phone–watch data
  contract.
- **From AutoISF 3.2.1 on AAPS 3.4** (same package, same key): an in-place update keeps the database,
  and the carry-over above applies. Place the home widget again as "AAPS kusi". The lock-screen
  widget and the selected watch face keep their place.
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

## More documents

- [KUSI_CHANGES.md](KUSI_CHANGES.md): what this mod changes, by area, with ⚠️ and status
- [docs/README_AAPS4_AUTOISF.md](docs/README_AAPS4_AUTOISF.md): the README of the base port
  (features, branches, guide)
- [CHANGELOG-autoISF.md](CHANGELOG-autoISF.md): the base port's changelog (German)
- Engineering records: [KUSI_PATCHES.md](KUSI_PATCHES.md) (every core touch and its test),
  [KUSI_BACKPORTS.md](KUSI_BACKPORTS.md) (every upstream fix considered), the `DOSING_REVIEW*.md`
  files and [REPLAY_RESULTS.md](REPLAY_RESULTS.md) (the port measured against AutoISF 3.2.1)

## Credits

This mod is a small layer on top of years of other people's work. Thank you:

- **The AndroidAPS team and contributors** ([nightscout/AndroidAPS](https://github.com/nightscout/AndroidAPS)),
  maintained by Milos Kozak. That includes the authors of the upstream fixes ported here (Milos Kozak,
  Philoul and, on the 3.4 line, Ruud van den Brink). Thanks also to **OpenAPS** (oref0/oref1), the
  algorithm base, and the **Nightscout** project.
- **AutoISF** by [ga-zelle](https://github.com/ga-zelle/autoISF) and
  [T-o-b-i-a-s](https://github.com/T-o-b-i-a-s/AndroidAPS), with the testers and contributors named
  there, among them [swissalpine](https://github.com/swissalpine).
- **bjr** ([blaqone/AAPS-autoISF](https://github.com/blaqone/AAPS-autoISF)) for the AAPS 4.0.0 +
  AutoISF 3.2.1 port this mod is built on, and **JetFoxy** for the `autoisf-3.2.1` branch that port
  started from.
- **Juggluco** (Jaap Korthals Altes) and **xDrip+**, the CGM data paths this was used with. No code
  was copied from them.

## License

Same as AndroidAPS: **GNU Affero General Public License v3.0** ([LICENSE.txt](LICENSE.txt)). This
mod is a modified version of AndroidAPS and of the AutoISF port, and is licensed as a whole under the
AGPL-3.0. The modifications are marked `// KUSI:` in core files and listed in
[KUSI_PATCHES.md](KUSI_PATCHES.md) and [KUSI_BACKPORTS.md](KUSI_BACKPORTS.md).

This program comes with ABSOLUTELY NO WARRANTY, to the extent permitted by applicable law (see
sections 15 and 16 of the license). AndroidAPS, AAPS and Nightscout are names of their projects. They
are used here only to describe what this mod is built on.
