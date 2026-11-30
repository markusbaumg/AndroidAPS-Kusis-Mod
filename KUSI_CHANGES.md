# What this mod changes

This page lists what this mod adds to, or changes in, its base: the AAPS 4.0.0 + AutoISF 3.2.1
community port by bjr ([blaqone/AAPS-autoISF](https://github.com/blaqone/AAPS-autoISF), branch
`aaps4-autoisf`, commit `592410f984`). It is grouped by area and written for users. The maintainer's
ledgers have the file-level detail: [KUSI_PATCHES.md](KUSI_PATCHES.md) lists every core touch,
[KUSI_BACKPORTS.md](KUSI_BACKPORTS.md) every upstream fix that was considered, and the
`DOSING_REVIEW*.md` files the review of each dosing change.

Everything the port itself added (AutoISF 3.2.1 on AAPS 4, the loop interval setting, UKF on 1-minute
data, the CGM slope/offset correction, scenes and automations for AutoISF, the AutoISF chip, the SMB
triangle, the basal chip as a number) is bjr's work. It is described in
[docs/README_AAPS4_AUTOISF.md](docs/README_AAPS4_AUTOISF.md) and
[CHANGELOG-autoISF.md](CHANGELOG-autoISF.md).

**Legend**

- ⚠️ This change can affect how much insulin is given, or when. Read it before you install.
- **4.x**: in this branch, the AAPS 4 line.
- **in flight**: on a work branch, not merged yet. It may change or be dropped.
- **3.4 only**: was in the 3.4 build of this mod and is not ported.
- **stock 4.0.0**: was a 3.4 change of this mod that AAPS 4.0.0 now has itself.

## At a glance

| Area | What is new or different | | Status |
|---|---|---|---|
| Start screen | Calm home: an optional, minimal start screen in four designs, off by default | | 4.x |
| Home widget | Glass widget "Luft": BG, ISF, basal, time in range, IOB/COB, 14-day mean | | 4.x |
| Lock screen | Text-only lock-screen widget for Good Lock LockStar | | 4.x |
| Watch faces | AAPS Halo, AAPS Glass, AAPS Orbit; real loop run time on the watch | | 4.x |
| Watch bolus | Opt-in bolus ball and picker on the faces; Insulin-first tile | ⚠️ | 4.x |
| Watch confirm | Effect, timing and warnings shown before you confirm | | 4.x |
| Widget bolus | Wizard pill on; quick-bolus pills compiled in, switched off | ⚠️ | 4.x |
| Calm home actions | Insulin, Target and pause only through the stock AAPS dialogs and confirms | ⚠️ | 4.x |
| Loop timing | Loop on every 1-minute reading; SMB interval tolerance in the trigger at intervals 2 to 4; loop interval default 1 | ⚠️ | 4.x |
| Loop health | Loop-not-running alarm | | 4.x |
| History | Cleanup keeps records still in force; retention setting | ⚠️ | 4.x |
| AutoISF inputs | SMB delivery ratio 0.2; exercise target unit and range; watch-step guards; SMB-minutes limit 600; automation states fail safe | ⚠️ | 4.x |
| Update from 3.4 | Libre correction, history days, face and widget names, widget tint and amounts, graph setup, overview buttons, versionCode 1600 | ⚠️ | 4.x |
| Upstream fixes | 17 upstream commits from AndroidAPS `dev`; DASH 16.15 U bolus | ⚠️ | 4.x |
| Battery | NSClient wake lock, UKF save rate, phone sensors, xDrip status line, watch | ⚠️ | 4.x |
| Logs | Token masking, log file fallback, 7 days / 500 MB, AUTOISF log tag | | 4.x |
| Overview | Zero-temp rate shown; unknown SMB state not drawn as allowed | | 4.x |
| Objectives | Switched off in this build | ⚠️ | 4.x |
| Tooling | Side-by-side virtual-pump test app; replay harness against AutoISF 3.2.1; render harnesses; What-If AutoISF, a desktop replay tool | | 4.x |

---

## 1. Look and feel

### Calm home (4.x)

An optional, minimal start screen, composed instead of the stock overview while it is on. **Off by default:**
Settings → Calm home → **Show Calm home**. Full AAPS, the unchanged stock overview, is one tap away, and Back returns.

- **The screen:** a full-width status row (loop age, pod and sensor time left, in words); the glucose number with
  its arrow; a quiet 3-hour curve (a double tap shows 12 h and 24 h); at most one context row, with the verb that
  fixes it; active insulin and the last bolus above **Insulin**, the target above **Target**; **Full AAPS** bottom
  left and **More** bottom right, a matching pair. An open sheet covers the pair; Back, Cancel or a tap above the
  sheet closes it. Everything else is one level away, behind More or a tap on the thing it belongs to.
- **Four designs** (Calm home → Design): Family (a lit number on black, the default), Halo (the Halo watch face's
  ring open at the bottom, with the in-range band and a value arc; solid pills on pure black), Glass (one frosted
  card with the number and the curve on a soft aurora; frosted tiles) and Orbit (the Orbit watch face with its
  satellites: one ring with the number, its change and age, and the 3-hour curve inside; four balls on the ring for
  carbs, basal (what the pump delivers now), active insulin over Insulin and the target over Target, violet "TT"
  while a temp target runs; a foot line "IOB 1,25 U · Last bolus …" above Insulin; outline pills). A design owns only
  the look: the background, the shape around the number, the curve's style and the material of the buttons and chips.
  The state, the alarms, the banner, the rows, the place and action of every control, the sheets and the safety colours
  are shared (Orbit's balls are extra taps onto the same paths; its foot line and captions say IOB). A change shows at once, without a restart.
- **Lows in every design:** an outlined tile for LOW and a filled block for URGENT LOW in Family and Glass; in Halo
  and Orbit the ring closes for LOW (Orbit's balls turn into quiet wells; no ball ever takes a safety colour). For
  URGENT LOW Halo's ring fills, and Orbit always shows Family's block with its balls in a row. Where a ring would draw
  the number smaller than Family's (an URGENT banner on a small screen), Family's tile or block takes its place at
  Family's size.
- **Build 1609** (from the maintainer's phone, display only): Orbit with satellites, like the watch (above); Full
  AAPS, More, the notes chip and the status row measure their labels in the app's own text style, so the phone's font
  no longer cuts "Full AAPS"; Halo's arrow sits further under the digits; the bottom pills are 32 dp, with 12 dp of
  air under Insulin and Target and 4 dp over the screen's edge; the curve's full-size test is in pixels, so no empty
  band is left above a card. It adds no setting and no core hook.
- **The light rule:** the number is lit (pale-mint digits, a small glow) only while the reading is under 6 minutes
  old, in range, and nothing about glucose, the loop or the pump needs attention; reminders such as an amber
  reservoir or sensor-life warning, unread notes or a running temp target leave it lit. One pure function
  (`CalmLight`) decides it for all four designs. The light only goes out; it never hides a word, a shape, a row or
  a button.
- **Never hidden:** AAPS URGENT notifications as a banner that cannot be dismissed here; pod and pump errors with
  their consequence; the loop state in words; what the pump delivers now in any abnormal state; old or missing
  glucose with one age; LOW and URGENT LOW by word and shape; a running bolus with Stop; a running temp target with
  its source and end; the unread-notes chip. An open sheet closes when a safety state starts. AAPS's own alarms and
  sounds are unchanged.
- **"Carbs needed" OK:** the amber row offers **OK** next to **Carbs eaten**. OK hides the row for up to 30 minutes.
  It ends at the first of: glucose LOW or URGENT LOW, also a low in the last 3 hours of readings that came and went
  while Calm home was not on the screen; a new carbs entry; AAPS asking for 5 g more; AAPS no longer asking; 30
  minutes. An OK that ended never comes back, so AAPS's next request shows the row again. The LOW and URGENT LOW rows
  never have an OK. OK also clears AAPS's own "carbs required" notification with the stock call; the loop posts it
  again on its next run, and the notes chip leaves it out while the OK holds. The number stays unlit while AAPS asks
  for carbs. One pure rule (`CarbsAck`); the OK lives in memory only, so after a restart the row is back.
- **Settings:** Design; Insulin opens (Insulin menu, AAPS calculator or AAPS insulin dialog); Dark at night
  (22:00 to 07:00, on); AAPS forecast (off); In range 24 h (off); Remember Full AAPS (off); Sensor life (Calm
  home only). They are display settings of this screen: no loop, dialog, constraint or stock screen reads them.
- **Additive:** module `:kusi:calmhome`. The core gets the module include, one dependency line, a hook of 8 marked
  lines in the overview slot of `ComposeMainActivity` and 2 lines in the settings list (`AllPreferencesScreen`),
  all listed in [KUSI_PATCHES.md](KUSI_PATCHES.md). With the switch off, AAPS composes exactly the stock overview.
- **Tests:** unit tests for the state mapper, the light rule, the context-row ladder, the loop words, the carbs OK,
  the design styles (no design can change a safety colour), the Insulin availability (never looser than the
  widget's bolus locks) and Orbit's basal ball (`BasalNowTest`: the same order as the pump line); Robolectric tests
  for the host, the carbs OK, the bottom row, the sheets, fit and TalkBack, Orbit's ring and balls (`OrbitRingTest`,
  `OrbitDiscsTest`) and the labels with a wider font (`CalmWideFontTest`); and renders of every design
  (`CalmRedesignRenderTest`) in English at 776 dp, on the S24 at 747 dp in the app's text style, and in German at
  745 dp and font size 1.3, each checked for cut text, fit, the safety texts and the light.
- Texts in English and German. Fitted and checked at 384 dp wide (745 to 776 dp tall) and at 360 dp.

See the [README](README.md#calm-home) and the
[design and build plan](docs/kusi/calm-home/DESIGN_AND_PLAN.md).

### Home widget "Luft" (4.x)

A frosted-glass home widget with an adjustable tint. On 4.x it is a separate widget called
**"AAPS kusi"** next to the stock AAPS 4 widgets. A widget placed on 3.4 turns into the stock widget
after the update, so you have to place "AAPS kusi" again.

- **Top line:** profile name; target or temp target with its remaining time; the ISF of the last loop
  run (with the AutoISF factor when it is not 1); and a basal chip that appears only when basal differs
  from the profile (pump stopped or disconnected, paused, zero temp with how long it has lasted, high
  temp, recent SMB).
- **Middle:** a large BG in the colour of its range, with trend arrow and age.
- **Statistics:** time-in-range bars for 24 h, 7 days and 30 days, with the same rule as the
  statistics screen and a 90 % goal tick; IOB, COB, insulin over 24 h; 14-day mean glucose and an
  HbA1c estimate. They are computed off the main thread, at most every 15 minutes.
- **States:** an old reading is greyed and smaller, without its arrow, and its age turns amber; a low
  always takes over the widget, and the no-data states stay calm.
- **Read-only:** the ISF shown comes from the last loop result. The widget never asks for a fresh ISF,
  because that would run AutoISF.

See the [README](README.md#home-widget-aaps-kusi) for the widget, its parts and its states.

### Lock-screen widget (4.x)

Called "AAPS lock screen" in the widget list. It is made for Samsung Good Lock LockStar and sits under
the lock-screen clock.

- BG with a trend arrow, then age and IOB, then **one** extra line only when it matters: a loop
  problem, a temp target, an unusual basal or carbs. Size L adds the 24-hour time in range.
- Pills: LOW (an urgent low gets a doubled outline), OLD and NO DATA at every size; HIGH when the
  widget has room for it (sizes M and L).
- It picks a light or ink palette from the wallpaper colours and sets the scrim strength from the
  wallpaper brightness. Sizes S, M and L.
- **No buttons.** Any treatment still needs an unlocked phone. It never reads ISF, renders on its own
  thread and skips states that have not changed.
- It keeps the 3.4 component name, so a lock-screen widget placed on 3.4 survives the update.

See the [README](README.md#lock-screen-widget) for the states on dark and bright wallpapers.

### Watch faces AAPS Halo, AAPS Glass, AAPS Orbit (4.x)

<img src="docs/kusi/img/watch-faces.webp" width="100%"
     alt="The three watch faces Halo, Glass and Orbit, each showing 6.4 steady with IOB 1.25 U, 12 g carbs and the loop 1 minute ago">

Three watch faces drawn natively on the canvas, built on one shared design system: BG age, range,
loop health, phone link and warnings look the same on all three.

- **Halo:** a calm ring with a BG gradient, the target band and a 30-minute trend tail, and a loop
  pill with IOB (and COB while carbs are on board).
- **Glass:** frosted cards, an aurora coloured by the BG range, and a 3-hour sparkline scaled for lows
  with a 45-minute forecast.
- **Orbit:** discs for loop, IOB, temp target, carbs and basal around a full-dial orbit.
- **Shared:** one black-and-white always-on look. LOW/HIGH captions (TIEF/HOCH in German), so low
  and high never rely on colour alone. A struck-through BG when the reading is old. A loop-late warning. A greyed bolus ball
  when the phone is out of reach.
- Each face has its own settings screen, reachable from the system face editor and from the AAPS
  watch menu.
- The faces keep their 3.4 class names, so a selected face survives the in-place update.
- The stock faces cannot draw a bolus tap or a real always-on design, and a custom watch face (CWF)
  cannot either. That is why these are native faces.

The faces are in English and German. See the
[README](README.md#watch-faces-halo-glass-and-orbit) for all states.

### Real loop run time on the watch (4.x)

The phone now also sends the time of its last loop run to the watch. This is a new field at the end of
the phone–watch message, so older apps simply ignore it. The faces age the loop with 6- and 15-minute
limits. Stock AAPS only sends the time of the last enacted temp basal, so a loop that runs without
changing anything looked stale on the wrist. An older phone app without the field still works: the
faces then fall back to the stock time with wider limits.

---

## 2. Bolus entry points

### Watch: bolus ball and quick picker ⚠️ (4.x)

- **Off by default.** It is never shown in always-on mode and never shown when Wear control is off on
  the phone.
- Two modes: **fixed amount** (a double tap asks for 0.5 or 1.0 U) and **picker** (a double tap opens
  a picker with 0.5 / 1.0 U, and 1.5 U behind its own switch).
- **Guards:** an 800 ms double-tap window and a 5 s cooldown. After the screen turns on, there is a
  1 s wake guard, and the picker locks input from its first frame. The ball is disabled when the phone
  is unreachable, the data or BG is old, max bolus has never been synced, or the amount is above max
  bolus. In the picker, every amount turns off while BG is low or falling fast.
- **The watch only asks.** Both modes send only the stock bolus pre-check
  (`ActionBolusPreCheck(amount, 0)`). The phone checks it against its limits, and the stock
  confirmation follows. On 4.x that confirmation uses a bolus id that can be used only once. Nothing
  can be delivered from the watch alone.

### Watch: confirm screen with effect, timing and warnings (4.x)

<img src="docs/kusi/img/watch-confirm.webp" width="240" align="right"
     alt="Watch confirm screen for a 0.50 U bolus: lowers BG by about 1.8 mmol/L, IOB 1.25 to 1.75 U, covers about 5 g of carbs">

- **Warning chips:** low, falling, old data, no BG, recent bolus, near max, limited. The confirm page
  names the top warning and tints the tick.
- **Effect card:** approximate BG drop (dose × profile ISF), IOB now and after, carbs covered
  (dose × IC), COB.
- **Timing card:** delivery time, peak, start, duration, last bolus.
- Everything is marked approximate. Wizard values follow its +/- correction.
- **Display only.** No warning blocks the confirm, and the confirm sends exactly the stock command.
  The ISF shown is the plain profile ISF: AutoISF is never run for display. The values are shown only
  when they belong to the same bolus id and kind. If any value cannot be encoded, it is dropped, so
  the stock confirm always gets through.
- Delivery time assumes 40 s/U for Omnipod and Medtronic.

<br clear="right">

### Watch: insulin first ⚠️ (4.x)

The user-action tile starts with an **Insulin** button, followed by at most two user actions. The watch
Treatment screen has no carbs page: you enter insulin, then confirm. The confirm is still the stock
bolus pre-check.

### Home widget: wizard pill and quick bolus ⚠️ (4.x: wizard on, quick bolus off)

- The **calculator pill** opens the stock bolus wizard after app protection.
- The **quick-bolus pills** (two per widget, 0.05 to 3.0 U) open a confirm screen that is not exported.
  That screen asks for app and bolus protection, applies constraints and shows a confirmation. At OK it
  checks every lock again on fresh data (low, old data, pump not ready or suspended, bolus running or
  recent, a 60 s time limit, changed amount) and delivers through the standard insulin path.
- On 4.x the quick bolus is compiled in, but **switched off** in the real build (build property
  `kusi.widget.quickBolus`). It is switched on only in the virtual-pump test app, until a supervised
  test on a device has been done. On 3.4 it was on.

### Calm home: Insulin, Target and pause through the stock paths ⚠️ (4.x)

Calm home adds entry points, not dosing code.

- **Insulin** opens the stock bolus wizard or the stock insulin dialog (setting "Insulin opens"), behind the AAPS
  bolus protection and with their own checks and confirm. There are no quick amounts. It is locked, with its
  reason, during LOW and URGENT LOW, a running or very recent bolus, a pod fault, a suspended or disconnected pump
  and the other stock bolus locks; it never allows what the widget's bolus locks block.
- **Target** presets go through the stock quick-launch temp-target path with exactly one stock confirm; a custom
  target and ending one through the stock temp-target dialog. A temp target is a loop input.
- **Pause loop 1 h** and **Disconnect pump** (in More) call the stock running-mode actions with the stock
  arguments and the stock confirm.
- **Stop** on a running bolus uses the stock cancel. It is the only pump command Calm home gives directly.
- **OK** on "Carbs needed" records nothing. Besides hiding the row, it clears AAPS's "carbs required" notification
  with the stock call that the loop itself uses when carbs are no longer needed.

---

## 3. Loop timing ⚠️

### The loop runs on every 1-minute reading (4.x) ⚠️

The port controls loop runs with the loop interval setting (1 to 10 minutes). Its README said that at
1 the loop runs on every new value. The replay harness showed that it did not: the trigger counted the
SMB interval without the 6 s tolerance the SMB gate uses, and it still left out the reading after a
bolus that was recorded late.

Now, at loop interval 1, every reading that arrives at least 30 s after the last looped one runs the
loop, as in the 3.4 build. At loop intervals 2 to 4, the trigger counts the SMB interval with the
gate's 6 s tolerance (`LoopTriggerSmbRule`), so it no longer leaves out a reading in which an SMB is
already allowed. That can change which readings run the loop, and so when the next SMB can come
(examples in `DOSING_REVIEW_R2.md`). Intervals 5 to 10 decide exactly as before: the SMB part of the
trigger is not reached there. SMB spacing is still enforced in the same three places as before (the
APS, the loop and the SMB command), and those are untouched. The cadence is pinned by tests at exact
timing and with reading jitter.

### Loop interval default 1 (4.x) ⚠️

AAPS 3.4 had no such setting. Without this change, an in-place update would silently drop 4 of 5 loop
runs on a 1-minute CGM. A new install also gets 1. See
[Defaults that differ](README.md#defaults-that-differ).

### The loop right after IOB/COB (in flight) ⚠️

On 3.4 the calculation chain runs: load BG, IOB/COB, **loop**, widget, then the graph work. With the
screen off, work only the graph needs is skipped and caught up when the screen turns on. The 4.x
version is on branch `kusi/4.0.0-r4-loop-before-graph`. It is not merged and not yet measured on a
device. A test shows that the loop inputs are identical at every reading.

---

## 4. Safety guards

### Loop-not-running alarm (4.x)

- An urgent notification with sound, plus a Nightscout announcement if "create announcements from
  errors" is on. It fires when the loop should run, BG is arriving, and no loop decision has been made
  for the threshold.
- The threshold defaults to 15 minutes. You can set 10 to 180, and it is never less than the loop
  interval plus 5 minutes. After an alarm it snoozes for one threshold.
- It checks on every new BG and on a 1-minute ticker. Time is measured from the first fresh reading
  the loop did not handle, so a CGM gap or a sensor warm-up does not cause a false alarm.
- It only reads data. It never starts the loop and never touches the pump or the queue.
- It keeps the 3.4 setting keys. Neither stock AAPS 3.4 nor AAPS 4 has this alarm; the missed-BG alarm
  does not cover a loop that is stuck while data still arrives.

### Database history: records in force are kept; retention setting (4.x) ⚠️

- The daily cleanup no longer deletes a profile, profile switch, running mode (for example "loop
  disabled") or temp target that is still in force at the cutoff. Without this fix, a short history
  could leave the loop without a profile for a while, so the IOB of those temp basals is lost, or let a
  "loop disabled" record vanish so the loop starts again. The cleanup never deletes more than stock
  does.
- A new setting in the maintenance settings sets how many days of history are kept: 16 to 186 days,
  with a default of 186 (stock). It is exported with the settings. The 3.4 cleanup-days setting of
  this mod is carried over, with a floor of 16.
- Tested on a real SQLite database.

### Automation states fail safe (4.x) ⚠️

Setting an automation state that is not defined (for example `query_got_up`) in the AutoISF activity
monitor, or through the "set state" automation action, now logs a warning and goes on. Before, the APS
run threw, and the loop made no decision for that reading.

---

## 5. AutoISF settings and inputs ⚠️

### SMB delivery ratio default 0.2 (4.x) ⚠️

The port took the AAPS 4 default of 0.5 for `openapsama_smb_delivery_ratio`. This mod restores 0.2,
the default of AutoISF 3.2.1. The key and the min/max are unchanged, and a stored value always wins.
Without this, AutoISF 3.2.1 users who never set the value could get SMBs up to 2.5× larger (still
within the max SMB limits) after the update, without noticing.

### Exercise target: unit and range (4.x) ⚠️

AutoISF 3.2.1 stored `half_basal_exercise_target` in the user's unit (mmol/L or mg/dL). The port reads
it as whole mg/dL. A one-time migration applies the 3.4 rule (a value below 36 is mmol/L, × 18) and
stores mg/dL. When the value is read, anything outside 120 to 200 mg/dL is replaced by 160 and logged.
Without this, an mmol value could be read as mg/dL and give a nonsense exercise target.

### Watch steps: not-worn and start-up guards; phone is the default step source (4.x) ⚠️

The port added watch steps to the activity monitor, with the source "automatic" by default. This mod
adds:

- **A not-worn guard:** a watch that has counted no steps for 15 minutes switches the activity monitor
  off for that run.
- **A start-up guard:** inactivity detection stays off until the watch has been counting for 60
  minutes. That is detected from gaps in its records and from counter resets.
- **The phone as default source,** as in AutoISF 3.2.1.

Without the guards, a watch on its charger, or one that was just put on, reads as "inactive", and the
inactivity factor raises insulin. Phone steps already had these guards. The setting's summary (EN/DE)
explains the rules.

### SMB-minutes limit 600 instead of 120 (4.x) ⚠️

This raises the **upper limit** of "max minutes of basal to limit SMB" and its UAM version from 120 to
600, as in the 3.4 build. The defaults, the lower limit and the dosing code are unchanged. The port
read higher stored values correctly, but the first touch of the settings slider silently stored 120.
With more than 200 steps, the row becomes a value you type in instead of a slider.

### Libre slope/offset correction carried over from AutoISF 3.2.1 (4.x) ⚠️

The port renamed the Libre correction keys (`fslCal_Slope` / `fslCal_Offset` became
`bgsource_correction_slope` / `_offset`) and dropped calibration. A one-time migration copies the old
values only when 3.4 really applied them to the sensor in use: not neutral, not in simple mode, a recent
raw value, and no new value set yet. From an imported settings file, nothing is copied; the values are
logged as a warning instead. Without this, a user with a correction would loop on uncorrected values
after the update, or a stale correction would be applied to a new sensor.

---

## 6. Updating in place from 3.4

- **versionCode 1600** (injected at build time; the port and official AAPS use 1500). Android then
  refuses a 3.4 APK over migrated 4.x data, an install that would otherwise wipe the database.
- **The same class names** for the three faces and the lock-screen widget, so they stay selected and
  placed.
- **One-time migrations:** loop interval default, SMB minutes, history days, exercise target, Libre
  correction (above). Each runs once, never overwrites a choice made on 4.x and never throws.
- **Upstream fixes that matter here:** the insulin of a 3.x backup is added on import, and an SMS
  Communicator that was enabled in 3.x stays enabled (section 7).
- **Also carried over (4.x, integration round 7):**
  - ⚠️ The new home widget starts with the 3.4 widget's tint and quick-bolus amounts. This is a
    dosing change because of the amounts (`kusi/4.0.0-r7-widget-carryover`).
  - Widget texts follow the phone language instead of the AAPS language (same branch, and
    `kusi/4.0.0-r8-language`).
  - The 3.4 overview graph setup, including the AutoISF factor graphs, becomes the 4.x graph setup
    once (`kusi/4.0.0-r7-display-settings`).
  - The 3.4 overview buttons (Insulin, Carbs, Wizard) become the 4.x quick-launch toolbar once
    (`kusi/4.0.0-r8-quicklaunch`).

---

## 7. Upstream fixes, early ⚠️ (4.x)

17 commits from nightscout/AndroidAPS `dev` (the 4.0.1 development line) are applied to the 4.0.0
port, each as its own commit and checked by patch id. 16 are by Milos Kozak and one is by Philoul.
Tests were added where upstream had none. All of them drop out on a rebase onto an official 4.0.1.

- **Queue:** waits for the app start; an empty queue with no pump link ends its drain; the connection
  time limit counts from the last command, so a long command does not drop the next one.
- **PumpSync** ⚠️: pump records from before the app start, or from just before the first profile, are
  kept. These records exist on the pump, so the loop now sees them.
- **Settings:** a value stored as another type is read instead of crashing; decimals are rounded; the
  encrypted settings file is synced before it replaces the old one; a Keystore failure is no longer
  taken for a missing key, which would have offered "start fresh" and deleted the only key
  (#5562, #5412).
- **Import:** the insulin of a 3.x backup is added (#5453). An SMS Communicator enabled in 3.x stays
  enabled.
- **Nightscout** ⚠️: one bad treatment no longer stops the sync; "no end" durations survive; a decimal
  food value no longer loses the whole food list.
- **Overview:** a graph value that is not a number no longer crashes the main screen.
- **Signature verifier:** a damaged revoked-certificates file no longer causes a restart loop.
- **Carousels:** a "list is empty" crash on the first frame is fixed.

---

## 8. Omnipod DASH

### A bolus of 16.15 U is no longer refused (4.x) ⚠️

This is upstream's fix `dec98d6397` by Milos Kozak. The bolus command builder truncated a float, so
16.15 U (16149.99… thousandths) was refused. It now rounds. A test compares the pulse count and the
command bytes for every 0.05 U step up to 30 U with the old code: they are identical for every amount
the old code accepted. The same bug is in AAPS 3.4.

### DASH fixes of the 3.4 build (stock 4.0.0)

On 3.4 this mod ported three DASH fixes that AAPS 4.0.0 now has:

- The queue stays off the BLE link while a pod is being activated (#5219).
- A confirmed "Set time" ends the suspend temp basal and the "delivery suspended" alert (#2982).
- A cancelled bolus is read again after 2 s instead of 2000 s (#5316).

### Daylight-saving change: a known limitation

Upstream's automatic DASH time-zone handling (PR #5506, only on the `o5` branch) was analysed and is
**not** ported, because it changes delivery. Until it is, AAPS 4.0.0 behaves as follows: for 3 hours
after a daylight-saving change, the loop pauses, and manual bolus, temp basal and extended bolus from
the phone are refused. On 3.4 the phone's own dialogs still worked; the watch, widget and SMS bolus
were already refused there. Cancelling a temp basal still works.

---

## 9. Battery

### Phone ⚠️ (4.x)

- **NSClient wake lock** ⚠️: NSClient held a partial wake lock for the whole life of its service, and
  upstream still does. Now it holds it only around socket work: 30 s for connection work and settings
  frames, 5 s for other frames. AAPSClient keeps the permanent lock. On 3.4 the old lock was measured
  as a large kernel suspend blocker.
  *Side effect (reviewed):* the 1 s SMB-fallback temp basal can be delayed to the next wake-up. While
  CGM readings arrive, that is at most about one reading later.
- **UKF smoother** ⚠️: writes its learned state every 50 readings instead of after every pass. It
  always writes in the first 5 readings, after a reset and on stop.
- **Phone sensors** ⚠️: the step counter and the accelerometer are registered only while the activity
  monitor settings need them.
- **xDrip+ status line:** an unchanged line is sent again only after 5 minutes. Each broadcast starts
  a foreground service in xDrip+.

### Watch (4.x)

- The watch data store writes, and wakes its collectors, only when the content has changed.
- The stock Digital and Custom faces rebuild their chart only when the graph, the style or the minute
  changed.
- Resend requests to the phone are limited to one per 3 s.
- Only complications that are actually on a face are refreshed.

---

## 10. Logs (4.x)

- Nightscout access tokens, refreshed JWTs and token and secret query parameters are masked in the
  Nightscout HTTP log. The settings export no longer logs the values of keys it does not export
  (cloud tokens, client-control secrets, signing keys). Other credential paths were not checked.
  **Logs still contain your health data, your Nightscout address and device details: share them only
  privately.**
- If the old log file is not writable (for example a file left over from an earlier install), logging
  falls back to `AndroidAPS_1..9.log`, so file logging never stops silently.
- Retention: 7 days of hourly archives, at most 500 MB.
- A new **AUTOISF** log tag, off by default, holds the verbose AutoISF traces, such as the full IOB
  array of every run (about 20 KB).

---

## 11. Overview display (4.x)

- The temp basal chip shows the rate of a zero temp. A "rate > 0" check had hidden it.
- The port's SMB triangle no longer draws an unknown SMB state as "allowed". That covers no run, a run
  older than 15 minutes, and a run that stopped at the CGM checks.
- AutoISF clears its SMB state at the start of each run, so an early return no longer shows the
  previous run's state. This is the one display-only line in `DetermineBasalAutoISF`; 107 pinned
  determine_basal results are unchanged.

---

## 12. Objectives are switched off ⚠️ (4.x)

In this build the seven Objectives constraints return their input unchanged
(`KusiObjectives.restrictionsOff = true`). Safety, max IOB and the pump limits are untouched. The stock
tests switch it back and still test the stock behaviour.

Why: **a policy decision of the maintainer for an experienced user's build, not an improvement.** It
removes the learning gate for everyone who uses this build. A community release would bring the stock
behaviour back as the default. (An earlier reason, that a settings import does not bring objective
progress, is not supported by the 4.x code: the progress keys are exported with the settings and
imported again. That has not been checked on a device.)

---

## 13. Nightscout: carbs uploaded as "Carb Correction" ⚠️ (in flight)

Carbs of 12 g and more were uploaded as "Meal Bolus", like the bolus itself. Nightscout v3 derives a
document's identifier from its date and event type, so carbs stamped at the same millisecond as their
bolus could replace the insulin record. They now go up as "Carb Correction", and a carbs update no
longer restates the event type. This matters for every follower or AAPSClient that reads treatments
from Nightscout. Branch `kusi/4.0.0-r6-ns-bolus`, not merged.

---

## 14. Tooling and tests (4.x)

- **"AAPS 4 Test"**: a separate package (`info.nightscout.androidaps.kusi4test`) built from the same
  code through an init script, with no core file edited. It allows only the virtual pump; any other
  pump stops it from starting. NSClient, SMS, Tidepool, xDrip, Garmin, Wear, cloud export and Firebase
  are forced off. An import drops the pump selection, pod state and secrets. It writes only to a
  folder with "test" in its name, has its own log folder, shows a permanent "TEST - virtual pump"
  notification and marks its widgets TEST. With it, a new build can run closed loop on real CGM
  readings next to the real AAPS, with no path to a pump, Nightscout or the cloud. See
  [kusi/testapp/README.md](kusi/testapp/README.md).
- **What-If AutoISF** (`:kusi:whatif`, desktop tool): runs the phone's own AutoISF pre-step and
  `determine_basal` (the jvm build of `:plugins:aps`) on loops from a phone database export. A control gate
  first replays every loop unchanged and compares it with what the phone decided; a loop that differs
  counts as a race (a temp target or glucose status change during the loop) only when the phone's record
  shows it and a replay with that state reproduces the phone. Then the variants of a strict YAML file
  (settings with time, day, date and temp target windows) show how each decision would change. Output:
  four CSV files and one self-contained HTML report in a private folder. Replay only: no dosing code
  changed, not part of the phone or watch app (a build guard enforces it). The database export still
  needs a short debuggable swap of the installed build; an in-app export is planned. See
  [kusi/whatif/README.md](kusi/whatif/README.md) and the results on a real export (counts only):
  [kusi/whatif/docs/M1B_RESULTS.md](kusi/whatif/docs/M1B_RESULTS.md).
- **Replay harness** (`:kusi:replay`, test-only): reference copies of the AutoISF 3.2.1 code. Synthetic
  1-minute Libre series are run through 3.2.1 and the port, reading by reading. It compares glucose
  status, AutoISF factors, the activity monitor and exercise mode, loop cadence, and `determine_basal`
  end to end on 2898 grid inputs. It also re-adds upstream's Libre golden test, which the port had
  dropped. 107 `determine_basal` results are pinned. Results: [REPLAY_RESULTS.md](REPLAY_RESULTS.md).
- **Render harnesses:** every watch-face state is drawn offline (Robolectric, native canvas), the
  real widget views are laid out at several sizes, and Calm home is drawn in all four designs
  (`CalmRedesignRenderTest`), each frame checked for cut text, fit, its safety texts and the light rule, and laid out
  with a wider font (`CalmWideFontTest`). They check design states without a device, and
  they make privacy-safe screenshots possible.
- **Additive ledger:** every core touch is a thin hook marked `// KUSI: <topic>`, listed in
  [KUSI_PATCHES.md](KUSI_PATCHES.md) with its guarding test. Every upstream port is listed in
  [KUSI_BACKPORTS.md](KUSI_BACKPORTS.md). Changes to this mod's own dosing code, limits and loop
  timing are `DOSING:` commits with a written review and tests. The Objectives switch, the history
  retention setting and the insulin-first watch input were decided by the maintainer without a dosing
  review and are recorded in `KUSI_PATCHES.md`. A rebase onto a newer port or AAPS release stays
  cheap.
- **Build helper:** signing and versionCode are injected on the Gradle command line, so no core build
  file is edited. There are targets for the AAPSClient (a follower or remote-control phone) and for
  the test app.

---

## Measured, not changed

These are differences between the **port** and AutoISF 3.2.1. This mod measured them with the replay
harness, on synthetic data, and did **not** change them. Each one is pinned by a test, so a change
shows up. So this mod does not make the port identical to AutoISF 3.2.1.

- **dura_ISF** is measured on the raw 1-minute readings, while 3.2.1 uses 5-minute buckets. The effect
  on the variable ISF is up to 0.2 mg/dL/U on smooth data, up to 8.4 on noisy data, and 17 after a
  12-minute gap on a high plateau.
- **SMB low-temp** (`smbLowTempReq`) is inverted, as in upstream AAPS #5082. On 2898 mg/dL grid
  inputs this is the only change to a decision: 277 decisions, the largest −0.47 U over 30 minutes.
- **mmol factor** 18.01559 instead of 18.0 (mmol/L profiles only): 132 of 2898 decisions differ,
  6 of them by more than 0.2 U (threshold flips; the largest −1.015 U over 30 minutes).
- **Activity and autosens:** the port caps the activity ratio with autosens, on purpose (blaqone
  issue #2): inactivity never overrules an autosens that says "more sensitive".
- **Edge cases:** with a temp target of exactly 100 mg/dL and "SMB with high temp target" off, the
  port gives no SMB. With the last bolus exactly at the SMB interval minus 6 s, only the port gives an
  SMB.
- **Equal:** glucose and deltas, the 5-minute series, the parabola and acce_ISF (apart from the 2
  readings right after a 6-minute gap), bg_ISF, pp_ISF, the activity monitor with phone steps, and
  exercise and resistance mode.

---

## Known limitations

- **Tested on one setup:** Omnipod DASH, FreeStyle Libre 3 through Juggluco, a Samsung One UI phone,
  a Samsung Galaxy Watch (3.4 line) and a Wear OS 4 emulator (4.x faces).
- **Watch faces** are classic Wear OS faces. A Wear OS 5 emulator image did not accept them, so
  newer watches may not.
- **Lock-screen widget** placement is specific to Samsung Good Lock LockStar.
- **Calm home** is fitted and checked for one phone size (384 dp wide, 745 to 776 dp tall) and at 360 dp width.
  Other screen sizes are untested.
- **Widget quick bolus** on 4.x has not been tested on a device and is off.
- **Language:** the texts this mod adds exist in English and German only; other languages fall back
  to English. This mod adds German for the stock AAPS 4 watch strings that the port had none for.
- **DASH and daylight saving:** see section 8.
- **NSClient wake lock:** see section 9.
- **Version check off:** inherited from the port. There is no notice when a newer build exists.

---

## In flight

Work branches that are not merged into this branch. The list will change.

| Branch | What | |
|---|---|---|
| `kusi/4.0.0-r4-loop-before-graph` | Loop right after IOB/COB; graph-only work only while someone looks | ⚠️ |
| `kusi/4.0.0-r6-ns-bolus` | Carbs uploaded to Nightscout as "Carb Correction" | ⚠️ |
| `kusi/4.0.0-r2-real-replay` | Replay of logged 3.4 loop runs (test only; reads data from outside the repo) | |

---

## The 3.4 line

This mod started as a build of AAPS 3.4.2.6 + AutoISF 3.2.1 (about 170 commits on the AutoISF fork).
This table shows where each of its changes is on 4.x. Items marked "stock 4.0.0" are history now, not
features of the 4.x build.

| 3.4 change | On 4.x |
|---|---|
| Glass home widget "Luft", quick-bolus and wizard pills | Ported as its own widget; quick bolus off |
| Lock-screen widget | Ported, same component name |
| Halo, Glass, Orbit with bolus ball and picker; render harness | Ported, same class names |
| Watch confirm screen with effect, timing, warnings | Ported |
| Real loop run time on the watch | Ported |
| Insulin-first tile, no carbs page | Ported |
| Loop-not-running alarm | Ported as its own plugin |
| History cleanup protection, cleanup-days setting | Ported and extended (open-ended records, 16-day floor) |
| Log fallback, 7 days / 500 MB, token masking, AUTOISF tag | Ported (masking rewritten for the new HTTP client) |
| NSClient wake lock, UKF save rate, phone sensors, xDrip status line | Ported |
| Watch battery and traffic | Partly ported; the rest is stock or not needed |
| SMB-minutes limit 600 | Ported |
| SMB interval with 6 s tolerance in loop and queue | Stock 4.0.0 (SMB interval gate); this mod applies it to the loop trigger too |
| Loop right after IOB/COB; graph work only with the screen on | In flight |
| Calculation chain and livelock fixes (backports from `dev`) | Stock 4.0.0 |
| Invalidate from the oldest profile switch in a change batch | 3.4 only, not re-checked on 4.x |
| APS concurrency and crash fixes | Stock 4.0.0 |
| DASH: activation, "Set time", cancelled bolus re-read | Stock 4.0.0 |
| Phone-side checks for watch treatments | Stock 4.0.0 (bolus id, Wear control gate) |
| Loop-state tile can resume and reconnect | Stock 4.0.0 (running-mode tile) |
| Automation after each calculation, one run at a time, change-only writes | Mostly stock; the charging and network run reduction is not ported (it would change when rules are evaluated) |
| Nightscout sync pointer written less often | 3.4 only (4.x partly coalesces these writes itself) |
| AutoISF division-by-zero fallbacks, mmol/L in console logs | 3.4 only. A 4.x test shows that the fallbacks cannot be reached in the port. |
| Persistent notification debounce, status-light runner, target line, range reads, activity resume | Mostly stock or not re-checked |
