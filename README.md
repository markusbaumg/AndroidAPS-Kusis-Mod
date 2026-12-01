# ⚠️ Do not install this on a live system

> [!CAUTION]
> **This is my unofficial personal build of AndroidAPS. It is NOT a medical device, and it CAN dose insulin.**
>
> - The AAPS Objectives are switched off.
> - It has been tested on one setup only: mine.
> - **Nobody should install it on a phone that runs a real closed loop for a person:** not for yourself, not for
>   your child, not just to try it.
>
> It is published to read and to learn from. To loop, use the official
> [AndroidAPS](https://github.com/nightscout/AndroidAPS) instead. Read the [full safety notice](#safety-notice)
> before you build or install anything.

<h1 align="center">AndroidAPS · Kusi's Mod</h1>

<p align="center"><b>Calm home: a start screen for AAPS that shows what you need in one second.</b><br>
My personal take on how AAPS could look.</p>

<p align="center"><a href="https://github.com/markusbaumg/AndroidAPS-Kusis-Mod/actions/workflows/kusi-ci.yml"><img src="https://github.com/markusbaumg/AndroidAPS-Kusis-Mod/actions/workflows/kusi-ci.yml/badge.svg?branch=feature/kusi/4.0.0" alt="Kusi CI"></a></p>

<p align="center">
  <img src="docs/kusi/img/hero.webp" width="100%"
       alt="One synthetic moment on four devices, 14:27 on every clock, all showing glucose 6,4, steady and in range, active insulin 1,25 U and 12 g carbs. First and largest, Calm home on a phone in the Halo design: the status row with Loop 1 min, Pod 1d 4h left and Sensor 9d left, 6,4 lit in pale mint inside a teal-to-blue ring with a steady arrow under the digits, a 3-hour curve with a lunch bump, a small pill 1,25 U · 12 g above Insulin and Target 5,5 above Target, the Insulin and Target buttons, and Full AAPS and More at the bottom. Second, a phone home screen with the AAPS kusi widget: profile Default, target 5,5, ISF 3,2 ×1,1, 6,4 steady, 1 minute ago, time in range 94 % in 24 h, 92 % in 7 days and 88 % in 30 days, mean glucose 6,8, HbA1c 5,9 %, IOB 1,25 U, COB 12 g and TDD 31,6 U. Third, a phone lock screen: the padlock, the clock 14:27, Thursday 26 November, and under it the lock-screen widget with 6,4 steady, 1 minute ago and IOB 1,25 U. Last, the watch faces, Halo large on top, Glass and Orbit below it, each with 6,4 steady, +0,1, read 1 minute ago, the loop 1 minute ago, IOB 1,25 U and 12 g carbs; Glass and Orbit also show the date, Thu, Nov 26, and a small curve; Orbit also shows the basal, 0,75 U/h">
</p>

<p align="center">
An unofficial mod of AndroidAPS 4.0.0 with AutoISF 3.2.1. It changes what you meet when you open the app, on the
home screen, under the lock-screen clock and on your wrist, and keeps everything AAPS and AutoISF do. This page shows
build 1611.
</p>

<p align="center">
  <a href="#calm-home">Calm home</a> ·
  <a href="#insulin-flow">Insulin</a> ·
  <a href="#home-widget-aaps-kusi">Home widget</a> ·
  <a href="#lock-screen-widget">Lock screen</a> ·
  <a href="#watch-faces-halo-glass-and-orbit">Watch</a> ·
  <a href="#under-the-hood">Under the hood</a> ·
  <a href="#safety-notice">Safety</a> ·
  <a href="#build-it-yourself">Build</a> ·
  <a href="#more-documents">Docs</a>
</p>

<p align="center"><sub>Every image on this page uses synthetic data. Calm home, the widgets and the watch faces are
rendered from their real code; the device frames and status bars around them are drawn, and no image is a screenshot
of a real phone or watch (<a href="docs/kusi/showcase/README.md">how</a>).</sub></p>

---

## What it is

```
nightscout/AndroidAPS 4.0.0
 └─ AutoISF 3.2.1 on AAPS 4: the community port by bjr (blaqone/AAPS-autoISF, branch aaps4-autoisf)
     └─ this mod: Calm home and its insulin flow, widgets, watch faces, watch bolus flow, loop timing,
                  safety guards, settings carry-over from AutoISF 3.2.1 on AAPS 3.4, early upstream fixes
```

- **Everything the port does is still here:** AutoISF 3.2.1 on AAPS 4.0.0, 1-minute CGM values, the loop interval
  setting, UKF smoothing, the CGM slope/offset correction, scenes and automations for AutoISF, and the AutoISF chip
  ([the port's README](docs/README_AAPS4_AUTOISF.md), [AutoISF v4 guide](docs/AutoISF-v4-Guide.md)).
- **One meaning per colour, and never colour alone.** Green is in range, amber is high or "look soon", red is low or
  "act now", on every surface. Every warning also carries a word, a number or a shape.
- **Nothing doses on its own.** Every dose ends in a stock AAPS path: the bolus wizard, the stock prepare and commit,
  the stock watch pre-check and confirmation, the existing AAPS dialogs.
- **The new screens are opt-in.** Calm home and the watch bolus ball are off by default; the stock overview and the
  stock widgets stay.

⚠️ marks a change that can affect how much insulin is given, or when. Every UI and UX change, surface by surface,
with its default and where to switch it: **[UI/UX changes](docs/kusi/UX_IMPROVEMENTS.md)**.

## What it looks like

### Calm home

<img src="docs/kusi/img/calm-home-designs.webp" width="100%"
     alt="Calm home on four phones, one per design, all at the same synthetic moment, 14:32: glucose 7,1, steady and in range, the number lit in pale mint. Family, the lit number: a bare number on black. Halo, the watch ring: the number inside a teal-to-blue ring. Glass, a frosted card: the number and the 3-hour curve in one frosted card on a soft aurora. Orbit, a ring with satellites, like the watch: one ring like the Orbit watch face, the number with +0,1 · 1 min and the 3-hour curve inside it, and four balls on the ring, COB 0 and BASAL 0,85 at the top, IOB 1,25 lit blue over Insulin and TARGET 5,5 over Target. Every screen has the status row with Loop 1 min, Pod 1d 4h left and Sensor 9d left, the curve, a small pill 1,25 U active (Orbit: IOB 1,25 U) above Insulin and the quiet Target 5,5 above Target (Orbit: on its ball), the Insulin and Target buttons, and Full AAPS and More at the bottom">

An optional start screen for the phone, for the moments when you only want to know that all is well, or give
insulin without hunting for it. Settings → Calm home → **Show Calm home** (off by default), then **Design**: Family
(the default), Halo, Glass or Orbit.

- **Read at the top, act at the bottom.** A status row says how old the last loop run is and how long the pod and the
  sensor have left. The number and a quiet 3-hour curve fill the middle. **Insulin** and **Target** sit in the thumb
  zone; **Full AAPS** (the unchanged stock overview) and **More** sit under them.
- **Lit only when all is well.** The number glows only while the reading is fresh, in range, and nothing about
  glucose, the loop or the pump needs attention. The light only goes out; it never hides a word, a shape or a button.
- **Small facts on tap.** Quiet pills above the buttons say the active insulin and carbs, and the target or a running
  temp target. A tap grows a card with the last bolus, the split of active insulin or the temp target's end.
- **"Carbs needed" has an OK,** and a row that needs no action can be swiped away. It comes back when it matters.
- **Never hidden.** A low and an urgent low (by word and shape), old or missing glucose, a pod fault, a loop that
  stopped deciding, a pause and a running bolus with Stop stay on the screen in every design, with what the pump
  delivers right now. AAPS's own alarms and sounds work exactly as before.
- **Night, light and German.** It follows AAPS's light or dark theme and turns to a night palette from 22:00 to 07:00.
  In German at font size 1.3 it still fits the smallest frame checked.

<img src="docs/kusi/img/calm-home-safety.webp" width="100%"
     alt="Four Calm home screens, one per design, where trouble stays on screen: in Halo an urgent low of 2,9 at night as a filled red disc inside the closed ring with the words URGENT LOW, its row Glucose is very low with Carbs eaten and no OK (an urgent low cannot be swiped away), and Insulin not locked (a tap opens it with a red warning); in Orbit no glucose for 20 minutes, the old 7,1 struck through in grey inside a dashed ring with its four balls, NO DATA and last reading 14:12, and the temp basal the pump still runs; in Glass a red pod fault banner saying insulin stopped, with Change the pod, Record pen dose and both buttons locked; and in Family the loop not running for 16 minutes, with the temp basal it left running and Check loop">

Every state and every rule: [Calm home's design and build plan](docs/kusi/calm-home/DESIGN_AND_PLAN.md).

<a name="insulin-flow"></a>

### Insulin from Calm home: type what you eat, see what AAPS will give, then hold ⚠️

<img src="docs/kusi/img/phone-insulin-flow.webp" width="100%"
     alt="Insulin on the phone in four steps: the Insulin sheet with 45 g typed and AAPS suggesting 4,00 U, the confirm with AAPS's own lines Bolus 4.00 U and Carbs 45 g, the hold button half filled, and the Sent sheet">

- **AAPS's own calculator, live.** One question, "Carbs you eat", and the stock calculator answers as you type. With
  nothing typed it answers "do I need insulin now?" in plain words.
- **One confirm with AAPS's own lines, then a hold of about a second.** The big number is the dose AAPS will really
  give. A tap does nothing, and every way out drops the prepared dose at once.
- **Quick amounts, pen doses, carbs only.** 0,5 and 1,0 U through the same confirm and hold. A pen dose is only
  recorded, never given by the pod.
- **Every check runs again at the end of the hold and can only refuse.** Behind it are the stock AAPS calculator,
  prepare and commit, limits and protection: the flow changes how things are shown, not what is given. The stock
  calculator stays one long press away.

Every screen: [the insulin flow, screen by screen](docs/kusi/calm-home/insulin-flow/README.md). Dosing review:
[round 8](docs/kusi/reviews/DOSING_REVIEW_R8_insulin_flow.md).

### Home widget "AAPS kusi"

<img src="docs/kusi/img/home-widget-hero.webp" width="100%"
     alt="The AAPS kusi home widget on two phones: in range 6,4 on a dark wallpaper in English, and high 12,4 rising with a temp basal chip of 1,40 U/h on a bright wallpaper in German; on the right the widget enlarged">

A frosted-glass card that sits well on any wallpaper. You place it as **"AAPS kusi"** next to the stock AAPS
widgets, which stay.

- **One big number** with its trend and age, in the colour of its range.
- **What the loop works with:** profile and target, the ISF of the last loop run with its AutoISF factor, and a basal
  chip when basal differs from the profile.
- **How the last days went:** time in range for 24 h, 7 and 30 days (a bar turns green only from the 90 % goal), the
  14-day mean and an HbA1c estimate; IOB, carbs and insulin over 24 h.
- **An old reading never looks current:** it turns grey, loses its arrow, and its age turns amber.
- **Calculator ⚠️:** it opens the stock bolus wizard after app protection. A low does not lock it; it warns.

### Lock-screen widget

<img src="docs/kusi/img/lock-screen-hero.webp" width="100%"
     alt="Two lock screens with the AAPS widget under the clock: 6,4 steady with IOB 1,25 U on a dark wallpaper in English, and TIEF 3,4 falling with basal 0 U/h on a bright wallpaper in German; on the right size L, with carbs and time in range">

Glucose, trend and IOB under the clock, readable without unlocking.

- **No buttons,** so any treatment still needs an unlocked phone.
- **A word for every state that matters:** LOW, OLD and NO DATA at every size, a doubled outline for an urgent low,
  HIGH where the slot has room. An old value says what it was: "last in range" or "last low".
- **One extra line, only when it matters:** a late loop (amber from 6 minutes, red from 15), a temp target, an
  unusual basal or carbs on board.
- **It reads the wallpaper:** light or ink type, and a scrim that follows its brightness.
- Made for Samsung Good Lock LockStar, in sizes S, M and L. Other lock screens are untested.

### Watch faces: Halo, Glass and Orbit

<img src="docs/kusi/img/watch-faces.webp" width="100%"
     alt="The three watch faces Halo, Glass and Orbit, each showing 6.4 steady at 14:27 with IOB 1.25 U, 12 g carbs and the loop 1 minute ago">

- **Halo** is the calm one: a ring with a glucose gradient, the target band and a 30-minute trend tail.
- **Glass** is frosted: an aurora in the colour of the range behind a glass card, and a 3-hour sparkline.
- **Orbit** puts the loop, IOB, carbs and basal on discs around the dial, plus a temp target when one runs.
- All three are native faces that share one state model, so they can never disagree. A low carries a word, an old
  reading is struck through, a late loop is named with its age, and always-on keeps the time, the number, the arrow
  and a word when it matters.

### Ask for a bolus from the wrist, and let the phone decide ⚠️

<img src="docs/kusi/img/watch-bolus-flow.webp" width="100%"
     alt="Bolus request in five steps: the opt-in bolus ball on the face, the first tap arms it, a quick picker with 0.5, 1.0 and 1.5 U, the request is sent and the phone checks it, and the confirm screen with the expected effect">

- **Off by default.** Switched on, each face gets a bolus ball: a fixed amount, or a quick picker.
- **The watch only asks.** It sends the stock bolus pre-check; the phone applies its own limits and answers with the
  standard confirmation, so nothing is delivered from the watch alone.
- **The confirm screen shows what the dose will do,** marked approximate and display only: the BG drop, IOB before and
  after, the carbs it covers, and warning chips.

<a name="one-low-rule"></a>

### A low warns, it never locks ⚠️

On every screen that can start a dose (Calm home's Insulin button and sheet, the home widget's calculator, the watch
picker and bolus ball), a low or an urgent low warns, in red or with the watch confirm's LOW chip, and the dose still
goes through AAPS's own confirm; the calculator counts the low. The lock-screen widget has no buttons. **What still
locks, as before:** a low that falls fast (the watch picker, the sheet's quick amounts), old glucose (a fingerstick
first), a running or very recent bolus, a pod fault, a suspended or disconnected pump, a paused loop. AAPS's limits, constraints, alarms and sounds are unchanged.
Dosing reviews: [no low lock](docs/kusi/reviews/DOSING_REVIEW_R8_no_low_lock.md) and
[round 9](docs/kusi/reviews/DOSING_REVIEW_R9_r16_integration.md).

---

## Under the hood

- **A loop on every 1-minute reading ⚠️.** At loop interval 1, every reading at least 30 s after the last looped one
  runs the loop, as the AAPS 3.4 build did. At intervals 2 to 4 the trigger counts the SMB interval with the same 6 s
  tolerance as the SMB gate; 5 to 10 behave exactly as in the port.
- **Loop-not-running alarm.** An urgent alarm when BG keeps arriving but the loop has made no decision for 15 minutes
  (settable). It only reads data.
- **Nightscout keeps the insulin of a recorded dose with carbs ⚠️.** Carbs always go up as "Carb Correction", so they
  can no longer replace the record of their bolus in Nightscout, so followers and reports see that insulin again. The
  AAPS database always kept both, so the loop's IOB and COB were never wrong
  ([details](docs/kusi/KUSI_CHANGES.md#nightscout-carbs), [review](docs/kusi/reviews/DOSING_REVIEW_R8_ns_carbs.md)).
- **Additive by design.** New code lives in new modules (`:kusi:calmhome`, `:kusi:widgets`, `:kusi:safety`,
  `:kusi:replay`, `:kusi:testapp`, and the desktop tool `:kusi:whatif`). A core file gets at most a thin hook marked
  `// KUSI: <topic>`, each listed with its guarding test in [KUSI_PATCHES.md](docs/kusi/KUSI_PATCHES.md).
- **What can change dosing ⚠️.** The `determine_basal` code is unchanged apart from one display-only hook. Dosing can
  still change through defaults (including the Objectives switch), one-time migrations of stored settings, guards on
  two AutoISF inputs, loop timing at loop intervals 1 to 4, and a few pump, queue and history fixes. Each of these is
  marked ⚠️ in [KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md); the [dosing reviews](docs/kusi/reviews/README.md) cover
  this mod's own dosing code.
- **What if?** [What-If AutoISF](kusi/whatif/README.md) is a desktop tool that replays recorded loops through the
  phone's own AutoISF code with other settings. It is not part of the apps and never doses.

### Defaults that differ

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
| Home-widget quick bolus | – | **off** (build option) | The owner decided against it; doses from the widget go through the calculator |

Every change, grouped by area, with ⚠️ and its status: **[KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md)**.

## Status

- **Public, not released.** There is no release, no APK and no tag. The version name is still the port's
  `4.0.0-aisf3.2.1`, and the versionCode is 1600.
- **Tested with:** Omnipod DASH; FreeStyle Libre 3 through Juggluco (1-minute readings); a Samsung phone with One UI
  and Good Lock LockStar; a Samsung Galaxy Watch (3.4 line) and a Wear OS 4 emulator (4.x faces). Nothing else has
  been tried.
- **The 4.x line is new.** It replaces the 3.4 line on the maintainer's own setup from late November 2026. Nobody else
  has run it yet.
- **Build 1611** brings Calm home with its insulin flow, one low rule on every screen, the lock widget's loop age and
  the Nightscout carbs fix, as a matched phone and watch pair
  ([what each build brought](docs/kusi/KUSI_CHANGES.md#builds)).
- **Still in progress** (on a branch, not merged): running the loop right after the IOB/COB step ⚠️
  ([in flight](docs/kusi/KUSI_CHANGES.md#in-flight)).
- **Developed with AI assistance** (Claude). Changes to this mod's own dosing code, limits and loop timing are
  separate `DOSING:` commits with a written review and tests, merged only on the maintainer's decision. The Objectives
  switch, the history retention setting and the insulin-first watch input were decided by the maintainer without a
  dosing review; they are recorded in [KUSI_PATCHES.md](docs/kusi/KUSI_PATCHES.md).

<details>
<summary><b>Known limitations</b></summary>
<br>

- With Omnipod DASH, for 3 hours after a daylight-saving change, AAPS 4.0.0 refuses manual boluses and temp basals
  from the phone. Upstream's automatic DASH time handling (PR #5506) is not in this build.
- The faces are classic Wear OS watch faces. A Wear OS 5 emulator image did not accept them, so newer watches may not.
- The lock-screen widget is made for Samsung Good Lock LockStar. Other lock screens are untested.
- Calm home is fitted and checked for one phone (384 dp wide, 745 to 776 dp tall) and at 360 dp width. Other screen
  sizes are untested.
- The home-widget quick bolus has not been tested on a device; it is compiled in and stays off.
- The texts this mod adds exist in English and German only. Other languages fall back to English.
- The NSClient wake-lock change can delay the 1 s SMB-fallback temp basal to the next wake-up. While CGM readings
  arrive, that is at most about one reading later.
- This mod does not make the port identical to AutoISF 3.2.1. The remaining differences are measured and listed in
  [KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md#measured-not-changed).

</details>

---

<a name="safety-notice"></a>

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
- **Changes marked ⚠️** in [KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md) and in the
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

> ⚠️ **Do not install this on a live system.** It is an unofficial personal build that can dose insulin; read the [safety notice](#safety-notice) first.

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

> ⚠️ **Do not install this on a live system.** It is an unofficial personal build that can dose insulin; read the [safety notice](#safety-notice) first.

### Install, update and go back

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

## More documents

- [docs/kusi/KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md): what this mod changes, by area, with ⚠️ and status
- [docs/kusi/UX_IMPROVEMENTS.md](docs/kusi/UX_IMPROVEMENTS.md): every UI and UX change on one page, by surface, with
  defaults, switches and pictures
- [docs/kusi/reviews](docs/kusi/reviews/README.md): the dosing reviews, one per change that can affect dosing
- [docs/kusi/my-setup.md](docs/kusi/my-setup.md): my own setup on one page (one person's setup, not a
  recommendation)
- [docs/kusi/calm-home/DESIGN_AND_PLAN.md](docs/kusi/calm-home/DESIGN_AND_PLAN.md) and
  [docs/kusi/insulin-flow/DESIGN_AND_PLAN.md](docs/kusi/insulin-flow/DESIGN_AND_PLAN.md): Calm home and its insulin
  flow, every state and every rule
- [docs/kusi/showcase/README.md](docs/kusi/showcase/README.md): how the images on this page are rendered, and the
  synthetic data they use
- [docs/kusi/CI.md](docs/kusi/CI.md): what Kusi CI checks on every push, and why it publishes no APK
- [kusi/whatif/README.md](kusi/whatif/README.md): What-If AutoISF, the desktop replay tool
- Engineering records: [KUSI_PATCHES.md](docs/kusi/KUSI_PATCHES.md) (every core touch and its test),
  [KUSI_BACKPORTS.md](docs/kusi/KUSI_BACKPORTS.md) (every upstream fix considered) and
  [REPLAY_RESULTS.md](docs/kusi/REPLAY_RESULTS.md) (the port measured against AutoISF 3.2.1)
- The base port: [docs/README_AAPS4_AUTOISF.md](docs/README_AAPS4_AUTOISF.md) and its changelog
  [CHANGELOG-autoISF.md](CHANGELOG-autoISF.md) (German)
- **Design history:** how these screens were found, with the first concepts, the judges and the render audits, is in
  the [design record](docs/kusi/design-record.md); the test panels are in
  [docs/kusi/personas](docs/kusi/personas/README.md), and their testers are
  simulated personas (AI), not real people; not a clinical or usability study.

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
- **Roboto** by Google (Apache License 2.0), the typeface of the images on this page.

## License

Same as AndroidAPS: **GNU Affero General Public License v3.0** ([LICENSE.txt](LICENSE.txt)). This
mod is a modified version of AndroidAPS and of the AutoISF port, and is licensed as a whole under the
AGPL-3.0. The modifications are marked `// KUSI:` in core files and listed in
[KUSI_PATCHES.md](docs/kusi/KUSI_PATCHES.md) and [KUSI_BACKPORTS.md](docs/kusi/KUSI_BACKPORTS.md).

This program comes with ABSOLUTELY NO WARRANTY, to the extent permitted by applicable law (see
sections 15 and 16 of the license). AndroidAPS, AAPS and Nightscout are names of their projects. They
are used here only to describe what this mod is built on.
