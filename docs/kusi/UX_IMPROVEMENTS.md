# Every UI and UX change in this mod

This page lists every change you can see or touch in this mod, on the phone, the home and lock screens and the
watch. It is sorted by surface. Each item says what stock AAPS does (**Before**), what this mod does (**Now**), where
you switch it on and what the default is (**Setting**), and where to read more (**More**).

**Before** means stock AndroidAPS 4.0.0. A few items fix something the AutoISF port on AAPS 4 added; they say so.
⚠️ marks an item that opens a way to give insulin, or that touches a setting or input that can change dosing.
[KUSI_CHANGES.md](KUSI_CHANGES.md) explains each one.

Every image on this page uses synthetic data. Calm home, the widgets and the watch faces are rendered from their
real code; the device frames and status bars around them are drawn. No image is a screenshot of a real phone or
watch ([how the images are made](showcase/README.md)).

Numbers in plain text use a decimal point. Words quoted from a phone screen keep the decimal comma that the phone
pictures show.

> [!CAUTION]
> This is an unofficial personal build. It is not a medical device, and it can dose insulin. Read the
> [safety notice](../../README.md#safety-notice) before you build or install anything.

## Contents

| Surface | Item | Default | Image |
|---|---|---|---|
| **[Calm home](#calm-home)** | [Calm home, an optional start screen](#calm-home-an-optional-start-screen) | off | yes |
| | [Four designs: Family, Halo, Glass and Orbit](#four-designs-family-halo-glass-and-orbit), Orbit with satellites like the watch, Glass with two glasses | Family | yes |
| | [Status row: loop age, pod and sensor time left](#status-row-loop-age-pod-and-sensor-time-left) | on with Calm home | yes |
| | [Full AAPS one tap away](#full-aaps-one-tap-away) | Remember Full AAPS: off | yes |
| | [Sensor life for the countdown](#sensor-life-for-the-countdown) | 0 (follows AAPS) | – |
| | [Lit only when all is well](#lit-only-when-all-is-well) | on with Calm home | yes |
| | [Facts that light up on tap](#facts-that-light-up-on-tap) | on with Calm home | – |
| | ["Carbs needed" with an OK](#carbs-needed-with-an-ok) ⚠️ | on with Calm home | yes |
| | [Swipe a warning away](#swipe-a-warning-away) | on with Calm home | – |
| | [Unread-notes chip](#unread-notes-chip) | on with Calm home | yes |
| | [Never hidden: trouble stays on the screen](#never-hidden-trouble-stays-on-the-screen) | always | yes |
| | [One context row, with the verb that fixes it](#one-context-row-with-the-verb-that-fixes-it) ⚠️ | on with Calm home | yes |
| | [Insulin button that ends in the stock dialogs](#insulin-button-that-ends-in-the-stock-dialogs) ⚠️ | Insulin sheet | yes |
| | [Insulin sheet: type what you eat, then hold](#insulin-sheet-type-what-you-eat-then-hold) ⚠️ | Insulin sheet | yes |
| | [Calm insulin sheet: Kohlenhydrate or Insulin, one number, one button](#calm-insulin-sheet-kohlenhydrate-or-insulin-one-number-one-button) ⚠️ (build 1614; 1615 candidate) | calm sheet | yes |
| | [Target button with your presets](#target-button-with-your-presets) ⚠️ | on with Calm home | yes |
| | [More: everything else, one level away](#more-everything-else-one-level-away) ⚠️ | on with Calm home | yes |
| | [Glance: the last loop run, read back](#glance-the-last-loop-run-read-back) | on with Calm home | yes |
| | [Loop and pod states in plain words](#loop-and-pod-states-in-plain-words) | on with Calm home | yes |
| | [A running bolus with Stop, and what happened after](#a-running-bolus-with-stop-and-what-happened-after) | on with Calm home | yes |
| | [Readings that look frozen or doubled](#readings-that-look-frozen-or-doubled) | on with Calm home | yes |
| | [A quiet curve: 3 h, 12 h, 24 h and a legend](#a-quiet-curve-3-h-12-h-24-h-and-a-legend) | 3 h, forecast off | yes |
| | [Optional "In range 24 h" line](#optional-in-range-24-h-line) | off | yes |
| | [Night, light and dark](#night-light-and-dark) | Dark at night: on | yes |
| | [Viewing only on a client phone](#viewing-only-on-a-client-phone) | automatic | yes |
| | [Waiting for AAPS](#waiting-for-aaps) | on with Calm home | – |
| **[Home-screen widget](#home-screen-widget)** | ["AAPS kusi", a glass home widget](#aaps-kusi-a-glass-home-widget) | not placed | yes |
| | [Header: profile, target and the loop's ISF](#header-profile-target-and-the-loops-isf) | on | yes |
| | [Basal chip, only when basal differs](#basal-chip-only-when-basal-differs) | on | yes |
| | [Time in range for 24 h, 7 d and 30 d](#time-in-range-for-24-h-7-d-and-30-d) | on | yes |
| | [On board and the last two weeks](#on-board-and-the-last-two-weeks) | on | yes |
| | [Calculator pill](#calculator-pill) ⚠️ | on | yes |
| | [States in words; a low takes over](#states-in-words-a-low-takes-over) | on | yes |
| | [Four launcher sizes and a real preview](#four-launcher-sizes-and-a-real-preview) | automatic | yes |
| | [Glass tint and black glass](#glass-tint-and-black-glass) | stock tint, black off | – |
| | [Quick-bolus pills, built in and switched off](#quick-bolus-pills-built-in-and-switched-off) ⚠️ | off (build option) | – |
| **[Lock-screen widget](#lock-screen-widget)** | ["AAPS lock screen" under the clock](#aaps-lock-screen-under-the-clock) | not placed | yes |
| | [A word for every state that matters](#a-word-for-every-state-that-matters) | on | yes |
| | [One extra line, only when it matters](#one-extra-line-only-when-it-matters) | on | yes |
| | [An old value says what it was](#an-old-value-says-what-it-was) | on | yes |
| | [It reads the wallpaper](#it-reads-the-wallpaper) | automatic | yes |
| | [Fits every slot, font size and language](#fits-every-slot-font-size-and-language) | automatic | yes |
| **[Watch faces](#watch-faces)** | [Three native faces on one state model](#three-native-faces-on-one-state-model) | not selected | yes |
| | [Halo face](#halo-face) | not selected | yes |
| | [Glass face](#glass-face) | not selected, date on | yes |
| | [Orbit face](#orbit-face) | not selected | yes |
| | [Low, old and late in words and shapes](#low-old-and-late-in-words-and-shapes) | on | yes |
| | [The real loop run time on the watch](#the-real-loop-run-time-on-the-watch) | automatic | yes |
| | [Always-on: black and white, words kept](#always-on-black-and-white-words-kept) | automatic | yes |
| | [Watch language and the phone's number format](#watch-language-and-the-phones-number-format) | follows the watch | yes |
| | [Face settings from the face editor or the AAPS menu](#face-settings-from-the-face-editor-or-the-aaps-menu) | – | – |
| | [The watch finds the phone again](#the-watch-finds-the-phone-again) | automatic | – |
| **[Watch bolus and carbs](#watch-bolus-and-carbs)** | [Bolus ball on the faces](#bolus-ball-on-the-faces) ⚠️ | off | yes |
| | [Quick picker](#quick-picker) ⚠️ | off, 1.5 U off | yes |
| | [The watch only asks; the phone decides](#the-watch-only-asks-the-phone-decides) ⚠️ | always | yes |
| | [Guards before anything is sent](#guards-before-anything-is-sent) ⚠️ | always, with the ball | yes |
| | [Confirm screen shows what it will do](#confirm-screen-shows-what-it-will-do) | automatic | yes |
| | [Confirm screen fits the round screen](#confirm-screen-fits-the-round-screen) | automatic | – |
| | [Treatment screen: insulin, then confirm](#treatment-screen-insulin-then-confirm) ⚠️ | always | – |
| **[Watch tiles and screens](#watch-tiles-and-screens)** | [User-action tile starts with Insulin](#user-action-tile-starts-with-insulin) ⚠️ | always | – |
| | [Loop status screen fits the round screen](#loop-status-screen-fits-the-round-screen) | automatic | – |
| | [German for stock watch texts](#german-for-stock-watch-texts) | with a German watch | – |
| **[Phone screens and dialogs](#phone-screens-and-dialogs)** | [Calm home and Loop watchdog in the Settings list](#calm-home-and-loop-watchdog-in-the-settings-list) | automatic | – |
| | [No Objectives item in the bottom bar](#no-objectives-item-in-the-bottom-bar) ⚠️ | on (build switch) | – |
| | [Temp basal chip shows a zero temp's rate](#temp-basal-chip-shows-a-zero-temps-rate) | automatic | – |
| | [SMB triangle: unknown is not allowed](#smb-triangle-unknown-is-not-allowed) | automatic | – |
| | [Loop-not-running alarm](#loop-not-running-alarm) | on, 15 min | – |
| | [Keep history (kusi)](#keep-history-kusi) ⚠️ | 186 days | – |
| | [SMB-minutes row becomes a typed value](#smb-minutes-row-becomes-a-typed-value) ⚠️ | unchanged, max 600 | – |
| | ["Steps from" explains the watch guards](#steps-from-explains-the-watch-guards) ⚠️ | Phone | – |
| | [Overview toolbar keeps the 3.4 buttons](#overview-toolbar-keeps-the-34-buttons) | once, after 3.4 | – |
| | [Overview graphs carried over from 3.4](#overview-graphs-carried-over-from-34) | once, after 3.4 | – |
| | [Early upstream fixes you can see](#early-upstream-fixes-you-can-see) | automatic | – |
| | [Database copy for What-If](#database-copy-for-what-if) (build 1616 candidate) | only when you export | yes |
| **[Accessibility](#accessibility)** | [Colour is never alone](#colour-is-never-alone) | always | yes |
| | [Large text without cut words](#large-text-without-cut-words) | follows the font size | yes |
| | [TalkBack on Calm home](#talkback-on-calm-home) | with TalkBack | – |
| | [Touch targets of at least 48 dp](#touch-targets-of-at-least-48-dp) | always | – |
| | [Calm motion](#calm-motion) | follows "Remove animations" | – |
| | [English and German](#english-and-german) | follows the device | yes |
| | [Widget content descriptions](#widget-content-descriptions) | with TalkBack | – |
| | [Nothing cut by the round watch screen](#nothing-cut-by-the-round-watch-screen) | automatic | – |
| **[Safety UX](#safety-ux)** | [Every dose ends in a stock AAPS path](#every-dose-ends-in-a-stock-aaps-path) ⚠️ | always | – |
| | [A low warns on every screen, it never locks](#a-low-warns-on-every-screen-it-never-locks) ⚠️ | always | – |
| | [Calm home Insulin locks, with the reason](#calm-home-insulin-locks-with-the-reason) ⚠️ | always | yes |
| | [No lower target during a low](#no-lower-target-during-a-low) ⚠️ | always | yes |
| | [Pause and disconnect through the stock confirm](#pause-and-disconnect-through-the-stock-confirm) ⚠️ | always | yes |
| | [No sheet over trouble, no double taps](#no-sheet-over-trouble-no-double-taps) | always | – |
| | [An old value never looks current](#an-old-value-never-looks-current) | always | yes |
| | [One age and loop rule on every surface](#one-age-and-loop-rule-on-every-surface) (build 1616 candidate) | always | yes |
| | [Lock screen without buttons](#lock-screen-without-buttons) | always | yes |
| **[Test app only](#test-app-only)** | [AAPS 4 Test marks itself](#aaps-4-test-marks-itself) | test build only | – |

"On with Calm home" means: on whenever Calm home is shown, with no switch of its own. Calm home itself is off by
default. "Always" means it cannot be switched off. "Part of the widget" or "Part of the faces" means: on whenever
the widget or the face is in use.

What the last builds added: [New in build 1613](#new-in-build-1613), [New in build 1612](#new-in-build-1612) and
[New in build 1611](#new-in-build-1611). Next: [build 1614 (candidate)](#new-in-build-1614-candidate), on the maintainer's
phone for testing, [build 1615 (candidate)](#new-in-build-1615-candidate), built as a signed pair, not installed
yet, and [build 1616 (candidate)](#new-in-build-1616-candidate) on top of it, built as a signed pair, not installed.

---

## Calm home

An optional start screen for the phone. It shows what you need in one second, and puts Insulin and Target under
your thumb. Turn it on in **Settings → Calm home → Show Calm home**. Off, AAPS shows exactly the stock overview.

<img src="img/calm-home-designs.webp" width="100%"
     alt="Calm home on four phones, one per design, all at the same synthetic moment, 14:32: glucose 7,1, steady and in range, the number lit in pale mint. Family, the lit number: a bare number on black. Halo, the watch ring: the number inside a teal-to-blue ring. Glass, two frosted glasses: two glasses on a soft aurora, the upper one with the number, its round trend chip and +0,1 mmol/L · 1 min, the lower one with the 3-hour curve and a scale row with 3 h, 13:00 and 14:00. Orbit, a ring with satellites, like the watch: one ring like the Orbit watch face, the number with +0,1 · 1 min and the 3-hour curve inside it, and four balls on the ring, COB 0 and BASAL 0,85 at the top, IOB 1,25 lit blue over Insulin and TARGET 5,5 over Target. Every screen has the status row with Loop 1 min, Pod 1d 4h left and Sensor 9d left, the curve, a small pill 1,25 U active (Orbit: IOB 1,25 U) above Insulin and the quiet Target 5,5 above Target (Orbit: on its ball), the Insulin and Target buttons, and Full AAPS and More at the bottom">

### Calm home, an optional start screen

- **Before:** AAPS 4 opens on the full overview: chips, graphs, a toolbar and a bottom bar. The number and the next
  step take a search.
- **Now:** Calm home takes the overview's place. A status row sits at the top, the number and a quiet 3-hour curve
  in the middle, and Insulin and Target under the thumb. Switched off, AAPS shows exactly the stock overview.
- **Setting:** Settings → Calm home → **Show Calm home** (the settings search finds it too). Default: off.
- **More:** [README: Calm home](../../README.md#calm-home), [design plan §4](calm-home/DESIGN_AND_PLAN.md#4-the-screen)

### Four designs: Family, Halo, Glass and Orbit

- **Before:** The stock overview has one look.
- **Now:** Four looks for the same screen. Family is a lit number on black. Halo borrows the watch face's ring,
  with the arrow well under the digits. Glass puts the number and the curve in two frosted glasses. The alarms,
  warnings, rows and the paths of the controls are the same in all four (Orbit adds its balls as shortcuts to the
  same paths and says IOB), and a change shows at once.
- **Orbit, like the watch:** one ring, as on the Orbit watch face, with the number, its change and age, and the
  3-hour curve inside it. Four balls sit on the ring: carbs and basal (what the pump delivers now) at the top, active
  insulin over Insulin and the target over Target. While a temp target runs, the target ball turns violet and says
  TT. A low closes the ring and the balls turn into quiet wells; no ball takes a warning colour, and a value AAPS
  does not know yet shows "–", never "0". A tap on insulin, basal or the target opens the IOB split, the loop status
  or the Target button's action (the Target sheet, or Change or end while a temp target runs). Under an URGENT banner or in an urgent low, the balls move into a row with the curve below.
  The foot line under the ring, "IOB 1,25 U · Last bolus 1,0 U · 42 min", keeps active insulin right above Insulin.
- **Glass, two glasses** (build 1612; before it, one frosted card held the number and the curve): the upper glass
  holds the number with its round trend chip and its words, "+0,1 mmol/L · 1 min", and the loop line when it shows
  there. The lower glass holds the 3-hour curve and, under it, a scale row: the range chip "3 h" (lit for a moment
  after a double tap) and the full clock hours. The upper glass changes its form with the alarm, never its colour
  alone: darker with a red edge for LOW, filled deep red for URGENT LOW, a dashed grey edge for an old reading or no
  data. A taller screen gives its extra room to the upper glass first (up to 32 dp), then some air above it, then the curve; on a tight
  screen the scale row goes before the curve does.
- **Setting:** Settings → Calm home → **Design**. Default: Family. The setting names Orbit "a ring with satellites,
  like the watch" (German "ein Ring mit Satelliten, wie auf der Uhr"; until build 1610 "a lit lens rim", from its
  first look) and Glass "two frosted glasses" (German "zwei Gläser"; until build 1612 "a frosted card", "eine
  Glaskarte").
- **More:** [design plan §11.10](calm-home/DESIGN_AND_PLAN.md#1110-designs-selectable-29-nov-family-halo-glass-orbit),
  [Orbit with satellites §11.15](calm-home/DESIGN_AND_PLAN.md#1115-orbit-with-satellites-30-nov-closer-to-the-watch),
  [Orbit renders](calm-home/renders/redesign/C/INDEX.md),
  [Glass with two glasses §11.25](calm-home/DESIGN_AND_PLAN.md#1125-glass-two-glasses-owner-1-dec-2026),
  [Glass renders](calm-home/renders/redesign/B/INDEX.md),
  [contact sheet of all four](calm-home/renders/redesign/COMPARE.png) (it still shows Glass with one card)

### Status row: loop age, pod and sensor time left

- **Before:** The overview shows pod and sensor ages. The time left is mental arithmetic.
- **Now:** One full-width row: Loop 1 min · Pod 1d 4h left · Sensor 9d left, always with the word "left". The loop
  turns amber from 6 min and red from 15 min. Pod and sensor turn amber and red at AAPS's own warning levels, always
  with a word. The pod segment names its most urgent fact: Fault, Not reached, Suspended or a low reservoir. Each
  segment is a 48 dp tap target.
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [design plan §4.3](calm-home/DESIGN_AND_PLAN.md#43-the-capsule-one-meaning-everywhere)

### Full AAPS one tap away

- **Before:** – (new with Calm home: it replaces the overview, so the overview must stay close).
- **Now:** **Full AAPS** (bottom left) shows the unchanged stock overview with a "‹ Calm home" pill; Back returns.
  **More** (bottom right) is its twin. An open sheet covers both; Back, Cancel or a tap above closes it. With
  "Remember Full AAPS" off, a cold start or 10 minutes away brings Calm home back. Both labels are measured in the
  app's own text style and the phone's font, so a wider system font does not cut "Full AAPS". The pills are drawn
  32 dp tall in 48 dp touch targets, with 12 dp of air under Insulin and Target and 4 dp over the screen's edge.
- **Setting:** Settings → Calm home → **Remember Full AAPS**. Default: off.
- **More:** [design plan §4.7](calm-home/DESIGN_AND_PLAN.md#47-actions-every-control-ends-in-an-existing-aaps-path),
  [build 1609 §11.21](calm-home/DESIGN_AND_PLAN.md#1121-build-1609-30-nov-from-the-phone-back-to-the-design)

### Sensor life for the countdown

- **Before:** AAPS counts the sensor against its status-light critical age, which may not match a 15-day sensor.
- **Now:** Sets the hours Calm home counts the sensor down to, for example 360 for a 15-day sensor. 0 follows the
  AAPS sensor critical age. The AAPS status lights do not change.
- **Setting:** Settings → Calm home → **Sensor life (Calm home)**, 0 to 720 hours. Default: 0.
- **More:** [KUSI_CHANGES: Calm home](KUSI_CHANGES.md#calm-home-4x)

### Lit only when all is well

<img src="img/calm-home-lit.webp" width="100%"
     alt="Calm home in the Halo design on four phones. Lit, all is well: 7,1 steady inside a teal-to-blue ring, the digits pale mint with a soft glow. Unlit, AAPS asks for carbs: 5,0 falling in white digits inside a grey ring, with an amber Carbs needed row, AAPS: 7 g carbs needed, and the buttons OK and Carbs eaten. An arrow marked OK leads to the same screen without the row, still unlit. An arrow marked later leads to AAPS asking for 15 g: the Carbs needed row is back, with its OK. A quiet 1 note chip sits between Full AAPS and More">

- **Before:** A calm moment and a moment that needs a look use the same screen.
- **Now:** The number glows (pale-mint digits, a small glow) only while the reading is under 6 minutes old, in
  range, and nothing about glucose, the loop or the pump needs attention. Reminders, such as a reservoir warning or a
  running temp target, leave it lit. The light only goes out. It never hides a word or a button.
- **Setting:** Part of Calm home, no setting. Default: on with Calm home.
- **More:** [design plan §11.8](calm-home/DESIGN_AND_PLAN.md#118-redesign-29-nov-d-hero-light-rule-swappable-hero-device)

### Facts that light up on tap

- **Before:** The stock overview shows active insulin, carbs and the target as chips among many; the details are in
  dialogs.
- **Now:** Two quiet pills: "1,25 U active" above Insulin (with the active carbs from 5 g; Orbit "IOB 1,25 U") and
  the target above Target, a running temp target in violet with its time left ("TT 7,8 · 1 h 12"). A tap lights the
  pill and grows its card over the screen, not a dialog: the last bolus with its time, the split of active insulin,
  the active carbs and their trace, or the temp target's source, its end and the target after it. Nothing below
  moves, and the card never covers the status row, the banner, the number or the buttons. It folds on a second tap,
  Back, a touch elsewhere, after 8 seconds (not with TalkBack) or as soon as a safety state starts. TalkBack reads
  each pill as one item, with "Details shown" or "Details hidden". The height the small pills free goes to the curve.
  Calm home 1610, in build 1611.
- **Pill columns (build 1615, owner 2 Dec 2026):** each pill sits on its column's outer edge, so each
  column reads as one line: the active-insulin pill, Insulin and Full AAPS share the left edge; the target pill, Target
  and More share the right edge, in all four designs. Until then the right pill started under Target's left edge
  (Family, Glass) and Halo and Orbit centred both pills. The columns stay the pills' touch targets. An open TT or
  profile card keeps the pill's words on the right edge (its fold chevron sits on the inner edge), so they do not jump
  when you tap.
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [design plan §11.18](calm-home/DESIGN_AND_PLAN.md#1118-facts-compact-30-nov-2026-quiet-pills-that-light-up-on-tap),
  [§11.26 pill columns](calm-home/DESIGN_AND_PLAN.md#1126-pill-columns-owner-2-dec-2026-each-column-lines-up-on-its-outer-edge),
  [render: the active insulin card](calm-home/renders/redesign/F1_iob_open.png),
  [before | after compare sheets](calm-home/renders/pill-columns/INDEX.md)

### "Carbs needed" with an OK

- **⚠️ Dosing:** "Carbs eaten" opens the stock carbs dialog. Carbs are a loop input.
- **Before:** AAPS shows "carbs required" as a notification. The start screen has no one-tap answer.
- **Now:** The amber "Carbs needed" row ("AAPS: 7 g carbs needed") offers **Carbs eaten** and **OK**. OK hides the
  row for up to 30 minutes. It comes back sooner when AAPS asks for 5 g more, stops asking, new carbs are entered,
  or glucose goes low. OK also clears AAPS's own carbs-required note, as a dismiss there does. A low ends this OK,
  and the number stays unlit while AAPS asks. OK records nothing; after an app restart the row is back.
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [design plan §11.13](calm-home/DESIGN_AND_PLAN.md#1113-carbs-needed-ok-and-the-panel-nits-29-nov)

### Swipe a warning away

- **Before:** A warning row stays until its state ends, even when the owner already knows and acts on it.
- **Now:** A row that needs no action can be swiped left or right (past 40 % of its width, or a fling), or hidden with
  TalkBack's "Hide": a low, Carbs needed, no glucose, frozen or doubled readings, the eat reminder, a pause, a super
  bolus, a disconnected pump (a 15-minute snooze) and "In range 24 h". A LOW row also has its own OK. An Undo strip
  holds the place for 6 seconds; More lists what is hidden, with Show. The row comes back when it matters: a LOW after
  15 minutes at most, sooner on a further fall of 0,5 mmol/L (9 mg/dL), an urgent low (also an old reading under
  3,0 mmol/L), lost data or AAPS asking for 5 g more; entering carbs keeps a LOW hidden. **An urgent low** (also "Last
  reading was low" when that reading was under 3,0 mmol/L), the loop not running, the pump or pod not reached, a pod
  fault and a running bolus cannot be swiped away: the row stays put with a reject buzz, and has no OK and no Hide
  (owner decision, 30 Nov 2026). Only the row is hidden: the number, its words, the light, the banner, AAPS's alarms and
  Insulin's low warning stay. Nothing is stored or sent; a restart shows every row again. A swipe on Carbs needed acts
  like its OK and clears AAPS's carbs-required note once the Undo strip has ended.
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [design plan §11.19](calm-home/DESIGN_AND_PLAN.md#1119-swipe-a-warning-away-30-nov-2026-it-comes-back-when-it-matters),
  [§11.22](calm-home/DESIGN_AND_PLAN.md#1122-build-1611-urgent-low-cannot-be-swiped-away-owner-30-nov-2026),
  [§11.24](calm-home/DESIGN_AND_PLAN.md#1124-build-1611-an-old-reading-under-30-cannot-be-swiped-away-either-dosing-review-r9),
  [render: mid-swipe](calm-home/renders/redesign/D2_swipe_past.png),
  [render: LOW hidden with Undo](calm-home/renders/redesign/L1_low_hidden_undo.png). In build 1611.

### Unread-notes chip

- **Before:** The stock overview shows notifications among everything else. A minimal screen needs its own sign.
- **Now:** A quiet "1 note" chip sits between Full AAPS and More while AAPS notifications are unread. It turns amber
  with "!" when one is important. It opens the stock notification sheet. Important and urgent notes still open that
  sheet by themselves, as on the stock overview.
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [design plan §7](calm-home/DESIGN_AND_PLAN.md#7-never-hidden-safety)

### Never hidden: trouble stays on the screen

<img src="img/calm-home-safety.webp" width="100%"
     alt="Four Calm home screens, one per design, where trouble stays on screen: in Halo an urgent low of 2,9 at night as a filled red disc inside the closed ring with the words URGENT LOW, its row Glucose is very low with Carbs eaten and no OK (an urgent low cannot be swiped away), and Insulin not locked (a tap opens it with a red warning); in Orbit no glucose for 20 minutes, the old 7,1 struck through in grey inside a dashed ring with its four balls, NO DATA and last reading 14:12, and the temp basal the pump still runs; in Glass a red pod fault banner saying insulin stopped above the two glasses with 8,4 and its curve, then Change the pod with Record pen dose, and both buttons locked; and in Family the loop not running for 16 minutes, with the temp basal it left running and Check loop">

- **Before:** The stock overview shows trouble, but among much else. A minimal screen could hide it.
- **Now:** A low and an urgent low stay on the screen in every design, by word and shape. So do old or missing
  glucose, a pod fault, a stopped loop, a pause and a running bolus with Stop. Each shows what the pump delivers now.
  AAPS URGENT notifications show as a banner that cannot be dismissed here. AAPS's own alarms and sounds are
  unchanged.
- **Setting:** Cannot be switched off.
- **More:** [design plan §7](calm-home/DESIGN_AND_PLAN.md#7-never-hidden-safety)

### One context row, with the verb that fixes it

- **⚠️ Dosing:** "Record pen dose" opens the stock insulin dialog, and "Carbs eaten" opens the stock carbs dialog.
- **Before:** A state and the action that fixes it often sit in different places.
- **Now:** At most one row above the facts. It never repeats the URGENT banner above it. The first that applies
  wins, in this order:
  1. a running bolus (Stop), or one that just ended;
  2. a pod fault (Open pod, Record pen dose), then a suspended pod (Open pod);
  3. a stopped loop (Check loop), then a pod or pump that is not reached (Open pod);
  4. an urgent low or a low, then carbs needed (Carbs eaten);
  5. no glucose, then readings that look frozen or doubled (open your CGM app);
  6. the eat reminder;
  7. a running mode: a pause (Resume), a disconnected pump, a super bolus or a clock-change pause;
  8. the quiet "In range 24 h" line, when it is on.
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [design plan §4.5](calm-home/DESIGN_AND_PLAN.md#45-context-slot-one-row-thumb-reach-first-match-wins)

### Insulin button that ends in the stock dialogs

<img src="img/ux-calm-home-sheets.webp" width="100%"
     alt="Four Calm home sheets in the Family design at 14:32, glucose 7,1 steady. Insulin: a sheet titled Insulin, Nothing is given yet, a row of glucose 7,1, insulin 1,25 U active, carbs 0 g and last bolus 1,0 U 42 min, then Calculator, Meal with carbs or a correction, and Any amount, AAPS insulin dialog, also for a pen dose; AAPS checks every amount and shows it to you before anything is sent; Cancel. Target: Temporary target with the presets Eating soon, lower target 5,0, 45 min; Activity, higher target 7,8, 1 h 30 min; Hypo, higher target after a low 8,9, 1 h; and Custom target, AAPS temp target screen; Tap a target, AAPS asks you to confirm it. More: loop and pump, now Closed Loop, Modes, Pause loop 1 h with no SMB, no temp basal, normal basal continues, AAPS asks first, Disconnect pump, the curve range 3 h, 12 h or 24 h, and What the marks mean. Glance: Last loop run, glucose change +0,1 in 5 min, from the loop run at 14:31, AAPS eventual BG 6,8 as an estimate, target 5,5, ISF 1,9 mmol/L per U with AutoISF ×1,12 and profile ISF 2,1, AutoISF ×1,12 with its parts, autosens ×1,00; Values from the last loop run, nothing is computed here">

- **⚠️ Dosing:** A new way to open the stock bolus dialogs.
- **Before:** On the stock overview the calculator and the insulin dialog are toolbar or sheet items among many.
- **Now:** A large Insulin button that never moves. Up to build 1610 it opened a small menu: **Calculator** or **Any
  amount**, the stock AAPS dialogs with their own checks, protection and confirm (in the picture). From build 1611 it
  opens the [insulin sheet](calm-home/insulin-flow/README.md) by default: AAPS's calculator first, quick amounts 0,5
  and 1,0, Own amount, Pen dose and Carbs only, one confirm with AAPS's own lines and a hold. Hold Insulin to open
  the stock calculator. When it is locked, it shows a padlock and the reason, and a tap explains it (see
  [Insulin locks](#calm-home-insulin-locks-with-the-reason)); a low only warns.
- **Setting:** Settings → Calm home → **Insulin opens**: Insulin sheet, Insulin menu, AAPS calculator or AAPS insulin
  dialog. Default: Insulin sheet (build 1611).
- **More:** [design plan §4.6](calm-home/DESIGN_AND_PLAN.md#46-the-insulin-button-locked-only-when-no-stock-path-makes-sense),
  [KUSI_CHANGES: bolus entry points](KUSI_CHANGES.md#2-bolus-entry-points)

### Insulin sheet: type what you eat, then hold

<img src="img/phone-insulin-flow.webp" width="100%"
     alt="Insulin on the phone in four steps: the Insulin sheet with 45 g typed and AAPS suggesting 4,00 U, the confirm with AAPS's own lines Bolus 4.00 U and Carbs 45 g, the hold button half filled, and the Sent sheet">

- **⚠️ Dosing:** A new way to give insulin from the phone. It goes through the stock calculator, prepare and commit,
  with AAPS's own limits, constraints and protection.
- **Before:** Insulin opened a menu and then a stock dialog with its own confirm. The wizard put its answer above its
  questions, said "Missing 4 g" with a greyed OK when no insulin was needed, and one tap on OK gave the dose. A pen
  dose above max bolus was cut to max bolus.
- **Now:** Insulin opens one sheet, "Nothing is given yet", with one question, "Carbs you eat", on Calm home's own
  keypad, and AAPS's calculator answers live. With nothing typed it answers "do I need insulin now?": "No insulin
  needed now" or "Review correction 1,25 U". Quick amounts 0,5 and 1,0 U, Own amount, Pen dose (record only, with its
  own look) and Carbs only (the stock carbs dialog) sit in one row. One confirm: the big number is the dose AAPS will
  give, equal to its bolus line, with AAPS's lines word for word, a limit in words and the watch's warning chips. Then
  a hold: a 0.8 s lockout and about 1 s of holding; a tap does nothing, and every way out drops the prepared dose at
  once, so SMBs resume. At the end of the hold every check runs again, and it can only refuse. A pen dose above max
  bolus is recorded with an amber line and a second hold, up to the AAPS hard limit. From 9 minutes old glucose is
  never used: a fingerstick first. Every lock shows in words inside the sheet and updates live. A low only warns
  ([one rule on every screen](#a-low-warns-on-every-screen-it-never-locks)): the quick amounts stay, and when the
  sheet opens in a low they sit before the keypad; their place does not change while it is open.
- **Active insulin with its minus** (fix, build 1613): the line under the answer lists the calculator's parts with the
  sign they have in its sum, "+4,50 carbs · −1,25 active · +0,76 glucose": the active insulin is taken off the dose.
  Builds 1611 and 1612 showed "+1,25 active", as if it were added (AAPS's calculator keeps active insulin positive
  and subtracts it; the sheet took it as negative). Why names AAPS's active insulin, "Active insulin (bolus
  0,90 U, basal 0,35 U)", with "−1,25" as its amount. The amount AAPS offers and gives was always right and is
  unchanged.
- **Build panel:** six simulated personas (AI), not real people; not a clinical or usability study. No critical
  misreading, mean 8.0 out of 10
  ([the panel](personas/insulin-flow.md#build-panel-30-nov-2026),
  [design record §15](insulin-flow/DESIGN_AND_PLAN.md#15-build-panel-and-dosing-re-check-30-nov-2026)).
- **Setting:** Settings → Calm home → **Insulin opens**: Insulin sheet (the default from build 1611), Insulin menu,
  AAPS calculator or AAPS insulin dialog. A long press on Insulin opens the stock calculator.
- **More:** [the insulin flow, screen by screen](calm-home/insulin-flow/README.md),
  [design record](insulin-flow/DESIGN_AND_PLAN.md), [every render](insulin-flow/renders/INDEX.md),
  [README: insulin](../../README.md#insulin-flow), [dosing review](reviews/DOSING_REVIEW_R8_insulin_flow.md)

### Calm insulin sheet: Kohlenhydrate or Insulin, one number, one button

<img src="insulin-flow/calm-wizard/renders/contact_W_776_de_dark_f100.webp" width="100%"
     alt="Contact sheet of 35 renders of the calm insulin sheet, German, dark, synthetic data: the sheet under Calm home's glucose 7,4 with two tabs Kohlenhydrate and Insulin; 45 g chosen with AAPS's answer 4,00 IE in blue, its reasons and the last bolus, a value bar with 15 g, 30 g and 45 g and one button 4,00 IE prüfen; a new reading where the number is three dots and Rechner wartet auf den neuen Wert; Mehr with So rechnet AAPS, Genau eingeben, Nur KH eintragen, Anpassen, Pen-Dosis and Ganzer AAPS-Rechner; the stock confirm with Bolus and a hold button; the Insulin tab with 1,00 IE and 1,05 IE; a low with a red card and the button Nur KH eintragen; an old reading with Fingerstich eingeben; the keypad of build 1613 after the switch back; and build 1615's start values: the Insulin tab opening at 2,00 IE with the line Startwert aus den Einstellungen, the carbs tab at 20 g, and the cases without a start value, each at 0 with its reason">

- **⚠️ Dosing:** a new first screen for the insulin sheet. Giving still goes only through today's prepare, today's
  confirm with AAPS's own lines and the hold of about 1 s; AAPS's limits, constraints and protection are unchanged.
- **Before:** the sheet opened on a keypad, "Carbs you eat", with the quick amounts, Own amount, Pen dose and Carbs
  only in one row; holding Insulin opened the stock calculator.
- **Now (build 1614, on the maintainer's phone for testing):** one calm sheet under Calm home's glucose, with two tabs,
  **Kohlenhydrate | Insulin**. On Kohlenhydrate you pick the grams (start words, a value bar with ± steps, or Genau on
  keys), and AAPS's answer is the one big number in blue with "IE" and two decimals, the summing reasons with their
  units, the active insulin and the last bolus. On Insulin the start words are today's quick amounts and the bar sets
  an own amount on the pump's step, up to the max bolus. One button, "… IE prüfen", goes to the confirm; choosing a
  number gives nothing. The number shows only while AAPS has answered for exactly the grams, settings and reading on
  the screen; otherwise "…". "⌃ Mehr" has So rechnet AAPS, Genau eingeben, Nur KH eintragen, Anpassen, Pen-Dosis and
  Ganzer AAPS-Rechner. A tap on Insulin opens Kohlenhydrate, holding it opens Insulin. A low shows a red card and
  makes "Nur KH eintragen" the strong button; the insulin stays two taps away, never locked. Old glucose asks for a
  fingerstick first. Hard walls have words ("Höchstens 48 g auf einmal", "dein Max-Bolus" or "die AAPS-Grenze"). At
  font 1,3 the numbers are never smaller than at 1,0.
- **Build 1615 (candidate):** the bar is faster, 7 dp of finger travel a step instead of 12 (2,00 → 3,00 IE in one
  thumb move of about 143 dp), still one tick per step, no acceleration and no fling. **"Insulin sheet opens on"**
  picks the tab a tap opens (holding opens the other one; a low or old glucose always opens Kohlenhydrate). **Start
  values** for carbs (0 to 60 g) and insulin (0,50 to 3,00 IE) open the tab at that value with the quiet line
  "Startwert aus den Einstellungen"; nothing is given or recorded without "… prüfen", the confirm and the hold, and
  the button ignores taps in the first 1,4 s. When a start value would not be safe to offer (a low now or in the last
  2 h, old or falling glucose, 1,00 IE or more active, a bolus or carbs in the last 2 h, night, near the max bolus, the
  quick amounts off, and more) the tab opens at 0 with the reason. The warning card now sits right under the tabs,
  and in a low "Nur KH eintragen" leads also at 0 g while Insulin stays one tab away.
- **Why:** the owner's choice of 1 Dec 2026 (variant B "Ein Blatt", "way calmer"); build 1615 from his test of 1614 on
  2 Dec ("dragging the bar is a bit slow", "I want insulin as default", "I usually don't start at zero"). The design record is in the spec;
  its panels are simulated personas (AI), not real people; not a clinical or usability study.
- **Setting:** Settings → Calm home → **Insulin: first screen** ("Insulin: erster Bildschirm"): calm sheet (default)
  or "Keypad (build 1613)", which brings back the screen above unchanged. Build 1615: **Insulin sheet opens on**
  ("Insulin-Blatt öffnet mit", Kohlenhydrate by default), **Carbs start value (g)** and **Insulin start value (U)**
  ("Startwert Kohlenhydrate (g)", "Startwert Insulin (IE)", both off by default).
- **More:** [calm wizard spec §24](insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#24-wired-build-1614-candidate),
  [§25 (build 1615)](insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#25-build-1615-candidate-faster-bar-first-tab-start-values),
  [the renders](insulin-flow/calm-wizard/renders/INDEX.md#wired-the-calm-sheet-as-the-live-insulin-sheet-build-1615-candidate),
  [KUSI_CHANGES: Build 1614](KUSI_CHANGES.md#build-1614-candidate), [Build 1615](KUSI_CHANGES.md#build-1615-candidate);
  dosing review [round 10](reviews/DOSING_REVIEW_R10_calm_wizard.md) (ship), round 11 for 1615 pending

### Target button with your presets

- **⚠️ Dosing:** A temp target is a loop input.
- **Before:** A temp target takes the temp-target screen or a toolbar tile.
- **Now:** Target lists your temp-target presets in their stored order, plus **Custom target**. A preset goes
  through the stock quick-launch path with one stock confirm; Custom and End open the stock temp-target screen. A
  running target shows on the button, in the facts with its source and end, and as a purple line on the curve. Hold
  Target to open the temp-target screen. A temp target is a loop input; it always goes through the stock path.
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [design plan §4.7](calm-home/DESIGN_AND_PLAN.md#47-actions-every-control-ends-in-an-existing-aaps-path)

### More: everything else, one level away

- **⚠️ Dosing:** Opens the stock dosing dialogs (Calculator, Any amount, Carbs, Profile %) and the stock pause and
  disconnect actions.
- **Before:** Stock AAPS keeps these things on the overview, in its drawer or in sheets.
- **Now:** More opens one sheet. At the top are loop and pump (Modes, Pause loop 1 h, Disconnect pump, Resume), the
  curve range and "What the marks mean". Then come the actions (Calculator, Carbs, Any amount, BG check, Note, Sensor
  change, Scenes, Profile %, Notifications) and Devices. Last come Last 24 h (time in range, TDD and mean, the
  widgets' numbers), Calm home settings and Open full AAPS. From build 1616 (candidate): a
  [Database copy](#database-copy-for-what-if) row above Open full AAPS. Each action opens the AAPS screen or confirm you know.
  Scenes opens the stock scene screen.
- **Setting:** Part of Calm home (More, bottom right). Default: on with Calm home.
- **More:** [design plan §6](calm-home/DESIGN_AND_PLAN.md#6-what-is-hidden-and-how-it-is-reached)

### Glance: the last loop run, read back

- **Before:** The loop's result is spread over separate screens and chips.
- **Now:** A tap on the number opens Glance. It shows the values of the last loop run: AAPS's eventual BG (as an
  estimate), the ISF with the AutoISF factor and its parts, autosens, IOB at the run, SMB on or off with the reason,
  and the glucose change. Nothing is computed here. From 6 minutes the header turns amber and says the values may be
  outdated; from 15 minutes it says the loop is not running.
- **Setting:** Tap the number. Default: on with Calm home.
- **More:** [design plan §6](calm-home/DESIGN_AND_PLAN.md#6-what-is-hidden-and-how-it-is-reached)

### Loop and pod states in plain words

<img src="img/ux-calm-home-words.webp" width="100%"
     alt="Four Calm home screens in the Family design at 14:32. Loop paused: the Loop segment says Paused in amber, the number 7,4, and an amber row Loop paused by you until 15:32, Normal basal continues, no SMB or temp basal, with Resume. Pod not reached: a red banner Pod not reached, Pod: temp basal 1,40 U/h until 14:46, then normal basal, the loop cannot change it; the Pod segment says Not reached; the Insulin button says Check pod first; an amber 1 note chip. Bolus running: 9,8 rising and a blue row Delivering 0,45 of 1,00 U with a red Stop button and a progress bar; Insulin is locked, Bolus running. Readings look frozen: a grey 6,2 without an arrow, a FROZEN? pill, and a red row Sensor readings look frozen, Do a fingerstick before you dose, the loop gives no SMB or high temp meanwhile, with Open Juggluco; the Insulin button says Fingerstick first">

- **Before:** Running modes show as mode names and icons. What the pump does meanwhile is left to you.
- **Now:** Each state has one word and one sentence. A pause says "Normal basal continues · no SMB or temp basal",
  never that insulin stops. A disconnect says "no insulin at all". Pod words keep a fault (insulin stopped), a
  suspension ("No insulin until delivery is resumed", not a fault) and "Pod not reached" apart, with what the pod
  runs meanwhile. A tap on the Loop segment opens a loop status sheet with the mode, the last run, the running temp
  basal and its end, and the last decision (in the next picture).
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [design plan §4.4](calm-home/DESIGN_AND_PLAN.md#44-loop-words-one-word-per-state-never-insulin-stops-for-a-pause)

### A running bolus with Stop, and what happened after

- **Before:** A running bolus shows in the stock progress overlay only.
- **Now:** The row says "Delivering 0,45 of 1,00 U" with a filled **Stop**; stopping needs no confirm. Then it says
  what happened: starting, stopping, "1,00 U delivered", "Stopped · 0,45 of 1,00 U delivered" or "waiting for the
  pod to confirm". For 15 minutes the Insulin button shows "1,0 U · 2 min ago". Stop is the stock cancel, and the
  only pump command Calm home gives directly. The stock bolus overlay is unchanged.
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [design plan §4.5](calm-home/DESIGN_AND_PLAN.md#45-context-slot-one-row-thumb-reach-first-match-wins)

### Readings that look frozen or doubled

- **Before:** Flat or doubled readings get a small badge on the overview.
- **Now:** When AAPS flags readings as flat, the number turns grey without an arrow, gets a "FROZEN?" pill and a red
  row with a fingerstick hint. Doubled readings get the red row "Glucose readings come twice". Insulin still opens
  the AAPS dialogs. The Insulin menu (the default) names the reason first. With frozen readings the button also
  says "Fingerstick first".
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [design plan §11.7](calm-home/DESIGN_AND_PLAN.md#117-re-panel-of-build-1603-29-nov-bg-flat-and-pod-not-reached-say-what-is-true)

### A quiet curve: 3 h, 12 h, 24 h and a legend

<img src="img/ux-calm-home-views.webp" width="100%"
     alt="Four Calm home screens in the Family design. Loop status at 14:32: a sheet titled Loop, Closed loop running, last run 1 min ago, temp basal 0,85 U/h until 15:01, then normal basal, last decision temp basal 0,85 U/h and SMB 0,20 U, a Modes row that says AAPS asks first, and This sheet only explains. 12 h curve at 07:30: 7,4 steady over a 12-hour curve with an evening rise and a short dip drawn in red below 3,9, labelled 12 h. What the marks mean: a legend of every curve mark, from the bolus drop and the SMB tick to the purple temp target line, the 10 and 3,9 lines, hatching for no data and the hollow dot of an old last reading; Display only, nothing here changes a dose. In range 24 h: 7,1 lit and a quiet line In range 24 h · 87 % above the facts">

- **Before:** The overview graph is built for detail, not for a one-second look.
- **Now:** A quiet 3-hour curve with the range lines, insulin drops, carb marks, SMB ticks and the running target.
  A double tap on the curve switches to 12 h and 24 h (also in More → Curve, next to "What the marks mean"). It goes
  back to 3 h after 2 minutes or when you leave. Press and hold for the value at a past time. The AAPS forecast line
  is off by default. When on, it is never drawn in a low, on old glucose, with a late or paused loop, or during a
  bolus.
- **Setting:** Settings → Calm home → **AAPS forecast**. Default: 3 h, forecast off.
- **More:** [design plan §6](calm-home/DESIGN_AND_PLAN.md#6-what-is-hidden-and-how-it-is-reached)

### Optional "In range 24 h" line

- **Before:** Time in range sits on the statistics screen, not on the start screen.
- **Now:** A quiet line "In range 24 h · 87 %" in the empty row above the facts, the same number as the widgets.
  Any real state replaces it.
- **Setting:** Settings → Calm home → **In range 24 h**. Default: off.
- **More:** [KUSI_CHANGES: Calm home](KUSI_CHANGES.md#calm-home-4x)

### Night, light and dark

<img src="img/calm-home-variants.webp" width="100%"
     alt="Four Calm home screens. Glass at night, 03:12: the same 7,1 on a black field, with two dim glasses, the number in the upper one and the curve in the lower one, and dimmer digits. Glass in the light palette: dark digits in two pale glasses over a soft pastel aurora. Orbit in German at font size 1.3 with three navigation buttons: 7,1 lit inside the ring with the balls KH 0, BASAL 0,85, IOB 1,25 and ZIEL 5,5, +0,1 · 1 Min. under the number, the pill IOB 1,25 U, the status row 1 Min., 1T 4h übrig and 9T übrig, and the buttons Insulin, Ziel, AAPS and Mehr. Family in German at font size 1.3: a red Pod-Fehler banner saying Insulin gestoppt, the number 8,4, a Pod wechseln row with Pen-Dosis erfassen and Pod öffnen, and both buttons locked">

- **Before:** AAPS follows its light or dark theme at any hour.
- **Now:** Calm home follows AAPS's light or dark theme. From 22:00 to 07:00 a dark screen turns to a night palette:
  a black field with dimmer ink. With **Dark at night** it does so also when AAPS is light.
- **Setting:** Settings → Calm home → **Dark at night**. Default: on.
- **More:** [README: Calm home](../../README.md#calm-home)

### Viewing only on a client phone

- **Before:** – (new with Calm home: it has to follow the phone's role, as the stock screens do).
- **Now:** On an AAPS client phone that is not paired with a main phone, the Insulin and Target spots say "Viewing
  only". A paired client opens the AAPS dialogs, and the main phone checks every dose. A control that the phone's
  role or the stock screens do not allow is not shown. Picture: the right one under [Safety UX](#safety-ux).
- **Setting:** Follows the phone's AAPS role. Automatic.
- **More:** [design plan §4.6](calm-home/DESIGN_AND_PLAN.md#46-the-insulin-button-locked-only-when-no-stock-path-makes-sense)

### Waiting for AAPS

- **Before:** – (new with Calm home: it needs its first read before it can show anything).
- **Now:** Until the first read returns, Calm home shows "Reading AAPS…" and the Full AAPS button at once. After
  10 seconds it says that AAPS has not answered yet.
- **Setting:** Part of Calm home. Default: on with Calm home.
- **More:** [KUSI_PATCHES.md](KUSI_PATCHES.md), track `calm-home`

---

## Home-screen widget

<img src="img/home-widget-hero.webp" width="100%"
     alt="The AAPS kusi home widget on two phones: in range 6,4 on a dark wallpaper in English, and high 12,4 rising with a temp basal chip of 1,40 U/h on a bright wallpaper in German; on the right the widget enlarged">

### "AAPS kusi", a glass home widget

- **Before:** The stock 4.0.0 widgets show glucose, IOB and COB, target and loop state. They show no time in range,
  mean glucose, HbA1c estimate or TDD.
- **Now:** A frosted-glass card, added as **AAPS kusi** next to the stock widgets, which stay. One big number with
  its arrow and age. Around it: what the loop works with, how the last days went and what is on board.
- **Setting:** Add the widget "AAPS kusi" from the launcher's widget list. Default: not placed.
- **More:** [README: home widget](../../README.md#home-widget-aaps-kusi),
  [KUSI_CHANGES: home widget](KUSI_CHANGES.md#home-widget-luft-4x)

### Header: profile, target and the loop's ISF

<img src="img/home-widget-anatomy.webp" width="100%"
     alt="Anatomy of the home widget with eight numbered parts: 1 profile and target, a temp target turns blue; 2 ISF of the last loop run with the AutoISF factor; 3 basal chip, only when it differs; 4 glucose, arrow and age; 5 time in range 24 h, 7 d and 30 d; 6 IOB, carbs and insulin over 24 h; 7 mean glucose and HbA1c estimate over 14 days; 8 calculator, opens the bolus wizard">

- **Before:** The stock widget shows the step from the profile ISF to the last run's ISF, with no AutoISF factor and
  no age limit.
- **Now:** Profile name and target; a temp target turns blue and shows its time left. Then the ISF of the last loop
  run, with the AutoISF factor when it is not 1. It is read from the last loop result and hidden when that is older
  than 15 minutes. An old reading greys the ISF and drops the factor. The widget never runs AutoISF.
- **Setting:** Part of the widget. Default: on.
- **More:** [README: home widget](../../README.md#home-widget-aaps-kusi)

### Basal chip, only when basal differs

- **Before:** The stock widget shows a temp-basal icon whether it matters or not.
- **Now:** A chip appears only when basal differs from the profile in a way that matters: pump stopped, disconnected
  or paused (with time left), a zero temp with how long it has lasted, or a high temp. A recent SMB or a lowered temp
  shows as quiet text, not as a chip.
- **Setting:** Part of the widget. Default: on.
- **More:** [KUSI_CHANGES: home widget](KUSI_CHANGES.md#home-widget-luft-4x)

### Time in range for 24 h, 7 d and 30 d

- **Before:** The stock widgets show no time in range.
- **Now:** Three bars by the same rule as the statistics screen (3.9 to 10 mmol/L). A bar turns green only from the
  90 % goal: green has to be earned. They are worked out off the main thread, at most every 15 minutes.
- **Setting:** Part of the widget. Default: on.
- **More:** [README: home widget](../../README.md#home-widget-aaps-kusi)

### On board and the last two weeks

- **Before:** The stock widgets show IOB and COB, but no TDD, mean glucose or HbA1c estimate.
- **Now:** IOB, carbs and insulin over 24 h (TDD), and the 14-day mean glucose with an HbA1c estimate.
- **Setting:** Part of the widget. Default: on.
- **More:** [README: home widget](../../README.md#home-widget-aaps-kusi)

### Calculator pill

- **⚠️ Dosing:** A new way to open the stock bolus wizard.
- **Before:** – (new on the widget).
- **Now:** Opens the stock bolus wizard, after the app protection and the stock bolus authorization. It is dimmed
  while a bolus lock applies (old or no glucose, paused or disconnected, a bolus running, pump not ready), and a
  tap then explains why. Each tap opens the wizard once. An old tap cannot open it again later.
- **In a low (since 30 November 2026):** A low no longer dims it; it warns. In a low or an urgent low the pill gets
  a red rim and a red glyph, TalkBack says "Bolus calculator. Glucose is low: 3,4." ("very low" in an urgent low),
  and opening it shows a toast, "Glucose is low: 3,4. The calculator counts it." The wizard counts the low and has
  its own confirm. An old low stays locked as old data. The owner's choice: "do not lock the insulin button when
  you're low", for the widget, the lock widget and the watch as on Calm home 1610.
- **Setting:** Part of the widget. Default: on.
- **More:** [KUSI_CHANGES: bolus entry points](KUSI_CHANGES.md#2-bolus-entry-points)

### States in words; a low takes over

<img src="img/home-widget-states.webp" width="100%"
     alt="Six states of the home widget: in range 6,4 steady; high 12,4 rising with a temp basal chip of 1,40 U/h; low 3,4 falling with the chip 0 U/h for 25 minutes, muted meters and the calculator with a red rim; a 17-minute-old reading, greyed and smaller, no arrow, its age in amber; loop paused with 1 h 30 left; temp target 8,0 in blue with 1 h 05 left">

- **Before:** The stock widgets colour the number by range and strike an old value through.
- **Now:** In range is calm: a green number and nothing extra. A low turns the number red, the meters step back,
  the chip says the pump is at 0 U/h and for how long, and the calculator warns with a red rim (it is not locked). An old reading turns grey and smaller, loses its arrow,
  and its age turns red (amber before the [one age rule](#one-age-and-loop-rule-on-every-surface); a current
  reading's age is amber from 6 minutes). It also greys the ISF and drops the AutoISF factor. The ISF itself goes only once the
  loop result is older than 15 minutes. States are words: "Paused, 1 h 30 left".
- **Setting:** Part of the widget. Default: on.
- **More:** [README: home widget](../../README.md#home-widget-aaps-kusi)

### Four launcher sizes and a real preview

<img src="img/home-widget-sizes.webp" width="100%"
     alt="The same widget at four launcher sizes: 406 × 207 dp (5 × 2 cells), 406 × 321 dp (5 × 3 cells), 360 × 170 dp without the mean and the calculator, and 340 × 200 dp without the calculator">

- **Before:** A dense widget cuts text when the launcher makes it small.
- **Now:** The layout gives up the least important parts first. A short widget drops the 14-day mean and HbA1c
  rows. One narrower than 396 dp drops the calculator. The widget list shows a preview with sample values, not an
  empty layout.
- **Setting:** Resize the widget on the home screen. Automatic.
- **More:** [README: home widget](../../README.md#home-widget-aaps-kusi)

### Glass tint and black glass

- **Before:** The stock widget has its own background setting. The tint of a widget placed on the 3.4 build was lost
  after the update.
- **Now:** The widget's configuration screen sets the glass tint (a slider with its percentage) and "Use black
  color". A new widget starts once with the tint of a widget that was placed on the 3.4 build.
- **Setting:** The widget's configuration screen, when you place it or reconfigure it. Default: the stock tint
  default, black off.
- **More:** [KUSI_PATCHES.md](KUSI_PATCHES.md), track `r7-widget-carryover`

### Quick-bolus pills, built in and switched off

- **⚠️ Dosing:** Would be a new way to give insulin. It is off.
- **Before:** – (not in stock).
- **Now:** Two amount pills (0.05 to 3.0 U) that would open a confirm screen; at OK every lock is checked again on
  fresh data, and a locked screen refuses. They are switched off, and they stay off: the owner decided against them
  (30 November 2026). The configuration screen hides the amounts. The widget list's description still names
  "quick bolus"; that text is out of date.
- **Setting:** Build option `kusi.widget.quickBolus` only, not a setting. Default: off.
- **More:** [KUSI_CHANGES: bolus entry points](KUSI_CHANGES.md#2-bolus-entry-points)

---

## Lock-screen widget

<img src="img/lock-screen-hero.webp" width="100%"
     alt="Two lock screens with the AAPS widget under the clock: 6,4 steady with IOB 1,25 U on a dark wallpaper in English, and TIEF 3,4 falling with basal 0 U/h on a bright wallpaper in German; on the right size L, with carbs and time in range 24 h">

### "AAPS lock screen" under the clock

- **Before:** Stock 4.0.0's small widget can sit on a lock screen. It shows number, arrow, age, delta, IOB and COB
  in fixed colours; low and high are told only by colour.
- **Now:** Glucose, trend and IOB under the lock-screen clock, readable without unlocking. No treatment buttons: a
  tap only opens AAPS. Made for Samsung Good Lock LockStar, in sizes S, M and L. Other lock screens are untested.
- **Setting:** Add "AAPS lock screen" as a lock-screen widget in Good Lock LockStar. Default: not placed.
- **More:** [README: lock-screen widget](../../README.md#lock-screen-widget),
  [KUSI_CHANGES: lock-screen widget](KUSI_CHANGES.md#lock-screen-widget-4x)

### A word for every state that matters

<img src="img/lock-widget-states.webp" width="100%"
     alt="Lock-screen widget states, each labelled with its size. On a dark wallpaper: in range, LOW, urgent LOW with a doubled outline, OLD with last in range, NO DATA since 13:42 and the loop stalled for 23 minutes in red at size S; HIGH with a basal line and a temp target line at size M, with larger digits. On a bright wallpaper with ink type: in range, LOW, urgent LOW and OLD at size S">

- **Before:** The stock small widget has no state words. An urgent low looks like a low.
- **Now:** LOW, OLD and NO DATA at every size. An urgent low gets a doubled outline. HIGH where the slot has room:
  sizes M and L, which also have larger digits.
- **Setting:** Part of the widget. Default: on.
- **More:** [README: lock-screen widget](../../README.md#lock-screen-widget)

### One extra line, only when it matters

- **Before:** The stock small widget always shows the same rows.
- **Now:** A late loop, a temp target, an unusual basal or carbs on board get one extra line. Size L adds the
  24-hour time in range. The loop line turns amber from 6 min and red from 15 min, the same rule as Calm home's
  status row and the watch faces (build 1611; before it was 15 and 30 min, from the 3.4 build).
- **Setting:** Part of the widget. Default: on.
- **More:** [README: lock-screen widget](../../README.md#lock-screen-widget)

### An old value says what it was

- **Before:** The stock small widget strikes an old value through, but does not say whether it was low.
- **Now:** An old value is labelled OLD and says "last in range", "last low" or "last high". No data says since
  when.
- **Setting:** Part of the widget. Default: on.
- **More:** [README: lock-screen widget](../../README.md#lock-screen-widget)

### It reads the wallpaper

- **Before:** The stock small widget uses fixed colours on any wallpaper.
- **Now:** It picks light or ink type from the wallpaper colours, and sets a scrim from the wallpaper's brightness.
- **Setting:** Automatic.
- **More:** [README: lock-screen widget](../../README.md#lock-screen-widget)

### Fits every slot, font size and language

- **Before:** Small slots cut text at large font sizes or with long German words.
- **Now:** Each size picks the largest layout whose text fits. As a last resort it shrinks the font in steps, and a
  long state word moves the next item to the line below. From build 1611 it moves those items before it leaves
  anything out, so in German at a larger font "KEINE DATEN" keeps "seit gestern 23:39" on the line below. A render
  audit checks 2484 cases with 0 findings (picture: [Large text](#large-text-without-cut-words)).
- **Setting:** Automatic.
- **More:** [design record: widgets](design-record.md#home-and-lock-screen-widget),
  [lock widget renders, before and after](lock-widget/renders/INDEX.md)

---

## Watch faces

<img src="img/watch-faces.webp" width="100%"
     alt="The three watch faces Halo, Glass and Orbit, each showing 6.4 steady at 14:27 with IOB 1.25 U, 12 g carbs and the loop 1 minute ago; Glass and Orbit also show the date, Thu, Nov 26; Orbit also shows the basal, 0.75 U/h">

### Three native faces on one state model

- **Before:** The stock faces and custom watch faces cannot draw a bolus tap or a separate always-on design.
- **Now:** AAPS Halo, AAPS Glass and AAPS Orbit, drawn natively. They share one state model, designed from a
  catalogue of 120 states, so they never disagree about what is happening.
- **Setting:** Pick AAPS Halo, AAPS Glass or AAPS Orbit as the watch face. Default: not selected.
- **More:** [README: watch faces](../../README.md#watch-faces-halo-glass-and-orbit),
  [design record: watch faces](design-record.md#watch-faces)

### Halo face

- **Before:** See [Three native faces](#three-native-faces-on-one-state-model).
- **Now:** The calm one: a ring with a glucose gradient, the target band and a 30-minute trend tail. Below the
  number sit carbs, a loop pill and IOB.
- **Setting:** Pick AAPS Halo. Default: not selected.
- **More:** [README: watch faces](../../README.md#watch-faces-halo-glass-and-orbit)

### Glass face

- **Before:** See [Three native faces](#three-native-faces-on-one-state-model).
- **Now:** Frosted: an aurora in the colour of the range glows behind a glass card, and a 3-hour sparkline ends in a
  dotted 45-minute forecast. It shows the date.
- **Setting:** Pick AAPS Glass. Its settings have **Show Date**. Default: not selected, date on.
- **More:** [README: watch faces](../../README.md#watch-faces-halo-glass-and-orbit)

### Orbit face

- **Before:** See [Three native faces](#three-native-faces-on-one-state-model).
- **Now:** Puts the loop, IOB, carbs and basal on discs around the dial, plus a temp target while one runs.
- **Setting:** Pick AAPS Orbit. Default: not selected.
- **More:** [README: watch faces](../../README.md#watch-faces-halo-glass-and-orbit)

### Low, old and late in words and shapes

<img src="img/watch-states.webp" width="100%"
     alt="Grid of the three faces in five states: in range 6.4; low 3.4 falling with the word LOW; high 12.4 rising; an old reading struck through with no data for 17 minutes; and the last loop run 23 minutes ago">

- **Before:** On a small watch face, colour alone is easy to miss.
- **Now:** A low carries the word LOW (TIEF in German), an urgent low a filled badge. A very high reading, above
  250 mg/dL (13.9 mmol/L), carries HIGH. An old reading (12 minutes or more) is struck through and loses its
  colour. A late loop is named with its age.
- **Setting:** Part of the faces. Default: on.
- **More:** [README: watch faces](../../README.md#watch-faces-halo-glass-and-orbit)

### The real loop run time on the watch

- **Before:** Stock sends the watch only the time of the last enacted temp basal. A loop that runs without changing
  anything looks stale on the wrist.
- **Now:** The phone also sends the time of its last loop run, and the faces age the loop at 6 and 15 minutes. A
  phone app without this field still works: the faces then use the stock time with wider limits (13 and 20 minutes).
- **Setting:** Automatic. Install phone and watch as a matched pair.
- **More:** [KUSI_CHANGES: real loop run time](KUSI_CHANGES.md#real-loop-run-time-on-the-watch-4x)

### Always-on: black and white, words kept

<img src="img/watch-aod.webp" width="100%"
     alt="Always-on display on all three faces in black and white: Halo 6.4 with an arrow, Glass 3.4 with the word LOW, Orbit with an old reading struck through and no data for 17 minutes">

- **Before:** The stock faces have no separate always-on design.
- **Now:** Always-on drops every colour and glow. It keeps what you need in the dark: the time, the number, the
  arrow, and a word when it matters.
- **Setting:** Follows the watch's always-on setting.
- **More:** [README: watch faces](../../README.md#watch-faces-halo-glass-and-orbit)

### Watch language and the phone's number format

<img src="img/watch-language.webp" width="100%"
     alt="The same states with phone and watch in English and with phone and watch in German: Glass shows LOW 3.4 and TIEF 3,4, Orbit shows No data and Keine Daten">

- **Before:** A phone and a watch in different languages give mixed screens.
- **Now:** The faces' words follow the watch's language (English or German). A German watch writes the numbers of
  the faces and the bolus and confirm screens with the decimal comma, also in de-CH (whose number format has a point)
  and when AAPS on the phone is set to English: the BG, delta, IOB, basal and reservoir the phone sends, the bolus
  ball and picker, the confirm screen with the phone's lines, the phone's prime confirm and the temp target on the
  wizard page, and the stock bolus, treatment and prime inputs. The insulin unit reads "IE", on the stock watch
  screens too (the wizard page's total, "Insulin [IE]" above the inputs, the loop status, the tiles and the IOB
  complications). New in build 1616 (candidate); before, numbers arrived the way the phone formats them.
  Not converted: the loop status screen, the tiles and the stock complications keep their number format (a point in
  de-CH), the stock watch faces keep the stock German "E", and the phone's TDD and status messages are shown as sent
  (their dates "01.12." must stay dates). The words of the phone's confirm lines stay in the AAPS language, so a
  confirm screen can still mix words.
- **Setting:** Watch and phone language settings.
- **More:** [README: watch faces](../../README.md#watch-faces-halo-glass-and-orbit)

### Face settings from the face editor or the AAPS menu

- **Before:** – (new faces need their own settings).
- **Now:** Each face has its own settings screen. It opens from the system's face editor (long press on the face)
  and from a row in the AAPS watch settings menu.
- **Setting:** Long press on the face → settings, or AAPS watch menu → Settings → the face's row.
- **More:** [KUSI_CHANGES: watch faces](KUSI_CHANGES.md#watch-faces-aaps-halo-aaps-glass-aaps-orbit-4x)

### The watch finds the phone again

- **Before:** In AAPS 4.0.0 the phone app no longer declares the capability the watch looks for. "Add bolus" on the
  watch said the phone was not connected, while data still flowed.
- **Now:** The phone app declares it again, as on 3.4. Watch requests reach the phone, and the faces show the phone
  link correctly.
- **Setting:** Automatic (phone app).
- **More:** [KUSI_PATCHES: r9-wear-capability](KUSI_PATCHES.md#kusi-patches-track-r9-wear-capability-28-nov-phone-not-connected-on-the-watch)

---

## Watch bolus and carbs

Ask for a bolus from the wrist, and let the phone decide. Everything in this section is off until you switch on the
bolus ball, except the confirm screen and the Treatment screen, which change stock screens.

<img src="img/watch-bolus-flow.webp" width="100%"
     alt="Bolus request in five steps: the opt-in bolus ball on the face, off by default; the first tap arms it, tap again within 0.8 s; a quick picker with 0.5, 1.0 and 1.5 U; the request is sent and the phone checks it; and the confirm screen with the expected effect">

### Bolus ball on the faces

- **⚠️ Dosing:** A new way to ask for a bolus, from the watch.
- **Before:** The stock faces cannot take a bolus tap.
- **Now:** Switched on, each of the three faces gets a bolus ball. A double tap either asks for a fixed amount
  (0.5 or 1.0 U) or opens a quick picker. The ball is never shown in always-on mode or when Wear control is off on
  the phone.
- **Setting:** Face settings → **Double-tap bolus request** (one setting for all three faces), **Bolus ball**
  (Fixed amount or Choice), **Bolus request amount**. Default: off; Fixed amount; 0.5 U.
- **More:** [KUSI_CHANGES: bolus entry points](KUSI_CHANGES.md#2-bolus-entry-points)

### Quick picker

- **⚠️ Dosing:** Part of the watch bolus request.
- **Before:** – (not in stock).
- **Now:** Shows 0.5 and 1.0 U, and 1.5 U behind its own switch. Nothing is preselected, input is locked for a
  moment after it opens, and it closes after 10 seconds without a touch. Every amount turns off while glucose is
  falling fast. An amount above max bolus is struck through.
- **In a low (since 30 November 2026):** The amounts stay. A red line replaces the hint: "Glucose is low: 3.4", or
  "Glucose is very low: 2.9" in an urgent low (German: "Glukose tief", "Glukose sehr tief"). The line under it says
  "The amount does not count it" ("Die Menge berücksichtigt das nicht"): a fixed amount does not take the low into
  account. A tap sends one request as always, and the confirm screen on the watch, built from the phone's data, shows
  the low again. A low that falls fast stays locked as falling fast, and its pill says "LOW, falling fast – no bolus"
  ("TIEF, fällt schnell – kein Bolus"). The owner's choice, the same rule as the widget and Calm home 1610.
- **Setting:** Face settings → Bolus ball: **Choice**; **Allow 1.5 U**. Default: 1.5 U off.
- **More:** [README](../../README.md#watch-faces-halo-glass-and-orbit), section "Ask for a bolus from the wrist"

### The watch only asks; the phone decides

- **⚠️ Dosing:** Part of the watch bolus request.
- **Before:** The stock watch bolus screen sends a pre-check, and the phone confirms. The ball keeps that path.
- **Now:** Both modes send only the stock bolus pre-check, the same message as the AAPS watch bolus screen. The
  phone applies its own limits and answers with the stock confirmation, whose bolus id works once. Nothing is
  delivered from the watch alone.
- **Setting:** Cannot be switched off.
- **More:** [KUSI_CHANGES: bolus entry points](KUSI_CHANGES.md#2-bolus-entry-points)

### Guards before anything is sent

<img src="img/watch-bolus-guards.webp" width="100%"
     alt="Four guards: in a low the picker keeps its amounts and warns in red, Glucose is low: 3.4, with The amount does not count it under it; the ball switches off when the phone is out of reach; 1.5 U is struck through above a max bolus of 1.0 U; an old reading blocks the picker with No current BG">

- **⚠️ Dosing:** Part of the watch bolus request.
- **Before:** A tap on the wrist happens by accident: a sleeve, a palm.
- **Now:** An 800 ms double-tap window and a 5-second cooldown. Taps in the first second after the screen wakes are
  ignored. The ball is disabled while the phone is out of reach, the data is older than 12 minutes, max bolus has
  never been synced, the amount is above max bolus, or a request is already running.
- **Setting:** Cannot be switched off (part of the ball).
- **More:** [KUSI_CHANGES: bolus entry points](KUSI_CHANGES.md#2-bolus-entry-points)

<img src="img/watch-confirm.webp" width="360" align="right"
     alt="Watch confirm screen for a 0.50 U bolus: Effect, lowers BG by about 1.8 mmol/L, IOB 1.25 to 1.75 U, covers about 5 g of carbs">

### Confirm screen shows what it will do

- **Before:** The stock watch confirm shows only the phone's lines, such as "Bolus: 0.50 U".
- **Now:** It adds three things. An effect card: the BG drop as dose × profile ISF, IOB before and after, carbs
  covered as dose × IC, and COB. A timing card: delivery time, peak, start, duration and last bolus. Warning chips:
  LOW, FALLING, OLD DATA, NO BG, RECENT BOLUS, NEAR MAX and LIMITED. It works for bolus, carbs, extended carbs and
  wizard confirms. Everything is marked approximate and is display only. No warning blocks the confirm or changes
  what it sends. On the wizard's confirm page the most urgent warning replaces the word "Confirm" and tints the
  button. The ISF is the plain profile ISF; AutoISF is never run for display.
- **Setting:** Automatic (matched pair).
- **More:** [KUSI_CHANGES: watch confirm screen](KUSI_CHANGES.md#watch-confirm-screen-with-effect-timing-and-warnings-4x)

<br clear="right">

### Confirm screen fits the round screen

- **Before:** On the stock confirm, the page dots sat on the last line, scrolled lines ran under the curved title,
  and the round edge cut the calculation rows.
- **Now:** The first page ends above the page dots, lines start below the curved title, and each calculation row is
  moved in by what the circle cuts at its height. The confirm button and what it sends are unchanged.
- **Setting:** Automatic.
- **More:** [KUSI_PATCHES: r8-wear-polish](KUSI_PATCHES.md#kusi-patches-track-r8-wear-polish-28-nov-watch-text-and-fit-before-the-4x-switch)

### Treatment screen: insulin, then confirm

- **⚠️ Dosing:** Changes the stock watch bolus screen. Decided without a dosing review.
- **Before:** The stock watch Treatment screen has three pages: insulin, carbs, confirm.
- **Now:** No carbs page: you enter insulin, then confirm. The confirm still sends the stock bolus pre-check, with
  0 g carbs. This was the maintainer's decision.
- **Setting:** No setting.
- **More:** [KUSI_CHANGES: bolus entry points](KUSI_CHANGES.md#2-bolus-entry-points)

---

## Watch tiles and screens

The complications look as in stock. Only those that sit on a face are refreshed, which saves battery.

### User-action tile starts with Insulin

- **⚠️ Dosing:** Puts the watch insulin screen first.
- **Before:** The stock user-action tile shows up to four user actions and a "User Action Requested" toast.
- **Now:** The tile starts with an **Insulin** button (the stock watch insulin screen), then at most two user
  actions, without the toast.
- **Setting:** No setting. Add the user-action tile on the watch.
- **More:** [KUSI_CHANGES: bolus entry points](KUSI_CHANGES.md#2-bolus-entry-points)

### Loop status screen fits the round screen

- **Before:** Long mode names, such as the German name of low glucose suspend, were cut by the round top edge, and
  rows lost their ends at the bottom.
- **Now:** The mode name wraps, or steps down 1 sp, until every line is inside the circle, never breaking a word.
  The label and value rows are moved in by what the circle cuts.
- **Setting:** Automatic.
- **More:** [KUSI_PATCHES: r8-wear-polish](KUSI_PATCHES.md#kusi-patches-track-r8-wear-polish-28-nov-watch-text-and-fit-before-the-4x-switch)

### German for stock watch texts

- **Before:** The AutoISF port has no German for several stock watch screens: wizard confirm, loop status, running
  mode and notifications.
- **Now:** Adds German for them, word for word as on the phone (for example "Unterbrechung bei niedrigem BZ (LGS)").
- **Setting:** Watch language. On with a German watch.
- **More:** [KUSI_PATCHES: r8-wear-polish](KUSI_PATCHES.md#kusi-patches-track-r8-wear-polish-28-nov-watch-text-and-fit-before-the-4x-switch)

---

## Phone screens and dialogs

Small changes to stock AAPS screens, and one new screen (Database copy, the only one with a picture).

### Calm home and Loop watchdog in the Settings list

- **Before:** The Settings list shows plugin cards by plugin type. A general plugin with its own screen gets no card.
- **Now:** A card for each kusi plugin with its own screen, **Loop watchdog** and **Calm home**, after the sync
  cards. They follow the stock rules (simple mode, enabled state). The search is unchanged.
- **Setting:** Automatic.
- **More:** [KUSI_PATCHES: calm-settings-list](KUSI_PATCHES.md#kusi-patches-track-calm-settings-list-28-nov-calm-home-missing-from-the-settings-list)

### No Objectives item in the bottom bar

- **⚠️ Dosing:** Hiding the item is display only. The ⚠️ is for what it hides: this build switches the Objectives
  off.
- **Before:** Stock shows "Objectives 9/10" with a warning badge in the main screen's bottom bar until all
  objectives are done.
- **Now:** The item, its badge and its spoken progress are hidden, because this build never restricts anything
  through the Objectives. The Objectives screen stays reachable through Configuration → Constraints, the search and
  the toolbar.
- **Setting:** Build switch only. Default: on (the item is hidden).
- **More:** [How it is built: defaults that differ](HOW_IT_IS_BUILT.md#defaults-that-differ),
  [KUSI_CHANGES.md](KUSI_CHANGES.md), section 12 "Objectives are switched off"

### Temp basal chip shows a zero temp's rate

- **Before:** Stock 4.0.0's chip shows only an icon. The AutoISF port added the rate, but hid it exactly during a
  zero temp (0 U/h).
- **Now:** A running temp basal always shows its rate, also 0.00 U/h.
- **Setting:** Automatic.
- **More:** [KUSI_CHANGES: overview display](KUSI_CHANGES.md#11-overview-display-4x)

### SMB triangle: unknown is not allowed

- **Before:** The AutoISF port's SMB triangle drew an unknown state as "allowed": no run, a run older than
  15 minutes, or a run that stopped at the CGM checks.
- **Now:** With AutoISF active, only a run of the last 15 minutes that allowed SMBs shows the triangle as allowed.
  AutoISF also clears its SMB state at the start of each run, so an early stop no longer shows the previous run's
  state. This is display only.
- **Setting:** Automatic.
- **More:** [KUSI_CHANGES: overview display](KUSI_CHANGES.md#11-overview-display-4x)

### Loop-not-running alarm

- **Before:** Neither AAPS 3.4 nor 4 alarms when glucose keeps arriving but the loop makes no decision. The
  missed-BG alarm does not cover it.
- **Now:** An urgent notification with sound when the loop has made no decision for the set time while BG arrives,
  and a Nightscout announcement if "create announcements from errors" is on. It counts from the first reading the
  loop did not handle, so a sensor gap gives no false alarm. It only reads data.
- **Setting:** Settings → Loop watchdog → **Alert if loop is not running**, **Loop not running threshold** (10 to
  180 minutes, never below the loop interval + 5). Default: on, 15 minutes.
- **More:** [KUSI_CHANGES: loop-not-running alarm](KUSI_CHANGES.md#loop-not-running-alarm-4x)

### Keep history (kusi)

- **⚠️ Dosing:** The cleanup decides which records stay, among them profiles, running modes and temp targets
  that the loop reads.
- **Before:** Stock keeps a fixed 186 days of history, and its cleanup can delete a profile, running mode or temp
  target that is still in force.
- **Now:** A row in the maintenance settings sets the days of history the daily cleanup keeps: 16 to 186. Records
  still in force are kept, whatever the days. The row's title and summary are English only, also on a German phone.
- **Setting:** Maintenance settings → **Keep history (kusi)** (the search finds it too). Default: 186 days.
- **More:** [KUSI_CHANGES: safety guards](KUSI_CHANGES.md#4-safety-guards)

### SMB-minutes row becomes a typed value

- **⚠️ Dosing:** A limit of AutoISF's SMB dosing.
- **Before:** The AutoISF port's slider stopped at 120 minutes, and stored 120 at the first touch, which halved a
  larger stored value.
- **Now:** The upper limit of "max minutes of basal to limit SMB" (and the UAM version) is 600. With more than 200
  steps the row becomes a value you type, not a slider. The defaults are unchanged.
- **Setting:** APS settings → **Max minutes of basal to limit SMB**. Default: unchanged; upper limit 600.
- **More:** [KUSI_CHANGES.md](KUSI_CHANGES.md), section 5 "AutoISF settings and inputs", "SMB-minutes limit
  600 instead of 120"

### "Steps from" explains the watch guards

- **⚠️ Dosing:** Steps are an AutoISF input.
- **Before:** The AutoISF port's summary did not say when the watch counts as not worn or still starting.
- **Now:** The summary, in English and German, says that Automatic uses the watch only when it sent steps in the
  last 10 minutes, counted in the last 15 and has counted for an hour. A watch without steps for 15 minutes counts as
  not worn.
- **Setting:** Activity monitor settings → **Steps from**. Default: Phone.
- **More:** [KUSI_CHANGES.md](KUSI_CHANGES.md), section 5 "AutoISF settings and inputs", "Watch steps:
  not-worn and start-up guards"

### Overview toolbar keeps the 3.4 buttons

- **Before:** After an update, AAPS 4's quick-launch toolbar shows only the gear, so the 3.4 overview buttons are
  gone.
- **Now:** Once, on the first start after an update from 3.4, the 3.4 buttons that were on become toolbar actions
  in the 3.4 order, gear last. A toolbar already set up is left alone. A fresh install keeps the stock toolbar.
- **Setting:** No setting. Once, on an update from 3.4 only.
- **More:** [KUSI_PATCHES: r8-quicklaunch](KUSI_PATCHES.md#kusi-patches-track-r8-quicklaunch-28-nov-34-overview-buttons-on-the-4x-toolbar)

### Overview graphs carried over from 3.4

- **Before:** AAPS 4 does not read the 3.4 graph setup. After an update the AutoISF graphs were gone and a COB graph
  was shown.
- **Now:** Once, the 3.4 graph setup, including the AutoISF factor graphs, becomes the 4.x graph setup. A setup made
  in 4.x wins.
- **Setting:** No setting. Once, on an update from 3.4 only.
- **More:** [KUSI_PATCHES: r7-display-settings](KUSI_PATCHES.md#kusi-patches-track-r7-display-settings-27-nov-display-settings-of-34-carried-over)

### Early upstream fixes you can see

- **Before:** AAPS 4.0.0 has screen crashes and one misleading recovery dialog that upstream fixed after the
  release.
- **Now:** Ported unchanged from AndroidAPS `dev`, by its upstream authors: a graph value that is not a number no
  longer crashes the main screen; the profile and insulin carousels no longer crash on the first frame; a Keystore
  failure no longer offers "Start fresh", which would delete the only key; importing a 3.x backup adds its insulin
  and says so in a note (that note is English only).
- **Setting:** Automatic.
- **More:** [KUSI_BACKPORTS: ported fixes](KUSI_BACKPORTS.md#1-ported-one-commit-per-upstream-fix-in-branch-order)

### Database copy for What-If

<img src="img/db-export.webp" width="100%"
     alt="Renders of the Database copy screen and Calm home's More row, synthetic file names and sizes: a red warning card, This copy holds your health data, with what it holds (no passwords, no Nightscout login, no pod keys), where it is saved, that it is not encrypted and who can open it there, that AAPS never uploads or shares it and that it keeps the newest 2 copies; the full-width button Export database copy; the question Export a database copy? with Cancel and Export; a progress line Saving to AAPS/exports… 64 %; the result in German, Gespeichert: androidaps-2026-12-02_013012.db · 612 MB · 48 s with What-If-ID 3f2a9c81b0d4 and 1 ältere gelöscht, on the light theme; a refusal for low space; the list of copies with Delete copies; and the row Datenbank-Kopie, Für What-If · enthält deine Gesundheitsdaten, in Calm home's Mehr above Volles AAPS öffnen">

- **Before:** What-If needed the phone's database, and the only way to get it was a short swap to a debuggable build
  and `adb run-as`, with the pod keys readable while the swap lasted.
- **Now (build 1616 candidate, not installed):** **Configuration → General → Database copy** ("Datenbank-Kopie"), also from Calm
  home's More. A red card says first what the copy holds and what not, that it is not encrypted, where it goes and who
  can read it there, and that AAPS keeps the newest 2 copies. **Export database copy** asks once, then for the
  Maintenance protection if one is set. One line shows each step ("Copying the database… 12 s", "Saving to AAPS/exports…
  64 %"), then the file, its size, the time and the What-If id, or why nothing was exported (a bolus running, AAPS
  tidying after its start, low space, no AAPS folder). The loop keeps running. While the copy runs and this screen is
  shown, the screen stays on. The copies are listed with size and date, and **Delete copies** removes them after a
  question. A part file that a stop of AAPS left during a save is deleted the next time the screen opens.
- **Why:** What-If on a computer needs the history. A copy from the app needs no build swap and no adb, and it can be
  deleted on the phone.
- **Setting:** None. It runs only when you press the button.
- **More:** [kusi/dbexport/README.md](../../kusi/dbexport/README.md),
  [privacy review](reviews/PRIVACY_REVIEW_DB_EXPORT.md)

---

## Accessibility

<img src="img/colour-never-alone.webp" width="100%"
     alt="Five lock-screen states (HIGH at size M, the others at size S) in colour, in greyscale and as seen with simulated deuteranopia: the words LOW, HIGH and OLD, the doubled outline and the arrows keep them apart where the colours merge">

### Colour is never alone

- **Before:** Low, high and old are mostly told by colour, which fails in sunlight, on always-on and with colour
  blindness.
- **Now:** Every warning also carries a word, a number or a shape: LOW, HIGH, OLD, NO DATA and URGENT LOW, a doubled
  outline or a filled block for an urgent low, a strike-through for an old reading, ring shapes for loop states. The
  picture shows the lock widget's states in greyscale and with simulated deuteranopia.
- **Setting:** Cannot be switched off. Every surface.
- **More:** [design record: principles](design-record.md#principles),
  [design plan §4.2](calm-home/DESIGN_AND_PLAN.md#42-colours-and-shapes-never-colour-alone)

### Large text without cut words

<img src="img/widget-clip-audit.webp" width="100%"
     alt="Contact sheet of the clipping audit: the home widget at seven launcher sizes, three font scales and two languages, all passing; next to it one deliberately broken case at 406 × 110 dp with 12 findings framed in red; 2,107 home-widget cases and 2,484 lock-widget cases with 0 findings">

- **Before:** At a large font size, small widgets and dense screens cut text.
- **Now:** Calm home text grows with the phone's font size up to 1.3, then stops; the number is sized in dp. One-line
  texts shrink before they would be cut, and nothing is clipped at font size 2. Calm home measures its chip labels in
  the app's own text style, and a test lays it out with a wider font too, at font sizes 1.0 and 1.3, in English and
  German and in all four designs. Both widgets are audited at font sizes 1.0, 1.15 and 1.3, in English and German:
  2107 and 2484 cases, 0 findings. Calm home in German at 1.3 is in the [night and light picture](#night-light-and-dark).
- **Setting:** Android font size.
- **More:** [design record: the process](design-record.md#the-process),
  [design record: widgets](design-record.md#home-and-lock-screen-widget)

### TalkBack on Calm home

- **Before:** – (a new screen needs its own spoken words).
- **Now:** A set reading order, with an URGENT banner first. The number is read as one sentence with unit, state
  word, trend and age. Time spans are read as words ("1 day 4 hours"). A locked button says its reason. Hold actions
  have their own labels ("open the calculator").
- **Setting:** Android TalkBack.
- **More:** [KUSI_PATCHES.md](KUSI_PATCHES.md), track `calm-home`

### Touch targets of at least 48 dp

- **Before:** Small targets are hard to hit with a shaky hand or in a hurry.
- **Now:** Every Calm home tap target is at least 48 dp, on the screen and on the sheets. Insulin and Target are
  56 dp tall, and each status-row segment is a 48 dp target.
- **Setting:** Cannot be switched off.
- **More:** [design plan §4](calm-home/DESIGN_AND_PLAN.md#4-the-screen)

### Calm motion

- **Before:** Endless animations distract and drain the battery.
- **Now:** No endless animation on Calm home. The palette cross-fade and the loop glyph's "working" pulse are
  skipped when Android's "Remove animations" is on.
- **Setting:** Android → Remove animations.
- **More:** [KUSI_PATCHES.md](KUSI_PATCHES.md), track `calm-home`

### English and German

- **Before:** Texts a mod adds need their own translations. The AutoISF port also lacked German for some stock watch
  texts.
- **Now:** Every text this mod adds is in English and German; other languages fall back to English. The widgets use
  the phone's language, the faces the watch's (picture: [Watch language](#watch-language-and-the-phones-number-format)).
  In German every kusi screen writes the insulin unit as AAPS's German does, "IE" and "IE/h" (from the build 1616
  candidate; it was "U"). The widget's settings screen, its bolus confirmation and explanations and the
  calculator pill's messages follow the phone's language like the widget (build 1616; they followed the AAPS language);
  the stock bolus wizard the pill opens keeps the AAPS language. Exceptions: the "Keep history (kusi)" row and the
  note after importing a 3.x backup are English only.
- **Setting:** Phone and watch language.
- **More:** [design record: principles](design-record.md#principles),
  [KUSI_PATCHES: r8-language](KUSI_PATCHES.md#kusi-patches-track-r8-language-28-nov-widget-texts-in-the-phones-language)

### Widget content descriptions

- **Before:** Bars and short labels read badly with a screen reader.
- **Now:** The widgets' parts are spoken as sentences, for example "Time in range 7 d: 92 %" or "Bolus calculator
  locked:" with the reason. The lock widget speaks its whole state in one line.
- **Setting:** Android TalkBack.
- **More:** [KUSI_PATCHES: r8-language](KUSI_PATCHES.md#kusi-patches-track-r8-language-28-nov-widget-texts-in-the-phones-language)

### Nothing cut by the round watch screen

- **Before:** A round screen cuts the ends of rows near the top and the bottom.
- **Now:** Rows on the confirm and loop status screens are moved in by what the circle cuts, and long mode names
  wrap to fit. A render check keeps the faces' text and glyphs 14 px off the round edge, on a 450 px screen.
- **Setting:** Automatic.
- **More:** [design record: watch faces](design-record.md#watch-faces)

---

## Safety UX

How the mod keeps a new entry point from becoming a new way to make a mistake. The pictures are Calm home in its
default design, Family.

<img src="img/ux-safety-guards.webp" width="100%"
     alt="Four Calm home screens in the Family design. Old glucose at 14:32: the Insulin sheet over a struck-through 7,1 with NO DATA, last reading 14:12, and an amber line No fresh glucose, the calculator takes a fingerstick; Calculator says enter a fingerstick value. Target in a low: LOW 3,6 falling, and the Temporary target sheet with Eating soon greyed and locked with a padlock, Locked · low, while Activity, Hypo and Custom target stay open. More while paused: the Loop segment says Paused, More says Now: Paused by you until 15:32, and offers Resume loop, Paused until 15:32, AAPS asks first, and Disconnect pump, with no second pause. Client phone at 03:12: URGENT LOW 2,9 in a filled red block, the row Glucose is very low, AAPS: 20 g carbs needed, Loop holds basal at 0 U/h since 02:38, and in place of the Insulin and Target buttons Viewing only, This phone is an AAPS client, insulin and targets are set on the main phone">

### Every dose ends in a stock AAPS path

- **⚠️ Dosing:** About every entry point that can give insulin.
- **Before:** Any new entry point is a new way to dose by mistake.
- **Now:** Nothing here doses on its own. Calm home's insulin sheet uses the stock calculator, prepare and commit,
  and its menu opens the stock calculator and insulin dialog; its only direct pump command is Stop, the stock
  cancel. The widget's calculator opens the stock wizard. The watch sends the stock
  pre-check and gets the stock confirmation.
- **Setting:** Cannot be switched off.
- **More:** [design record: principles](design-record.md#principles),
  [KUSI_CHANGES: bolus entry points](KUSI_CHANGES.md#2-bolus-entry-points)

### A low warns on every screen, it never locks

- **⚠️ Dosing:** Decides whether insulin can be given in a low.
- **Before:** Stock AAPS does not lock its dialogs in a low. Up to build 1609, Calm home's Insulin button, the home
  widget's calculator and the watch's quick picker locked in a low, so a pen record, or a dose the calculator already
  lowers for the low, took a detour through More or Full AAPS.
- **Now:** The owner's rule of 30 November 2026: "do not lock the insulin button when you're low. I don't want this
  restraint.", and asked about the other screens: "Ja, überall gleich" (the same everywhere). In a LOW or an URGENT
  LOW, Calm home's Insulin button and menu, the insulin sheet with its quick amounts, the home widget's calculator pill
  and the watch's quick picker open, with a red warning that names the value and says whether the amount counts the
  low. The lock-screen widget has no buttons. What still locks: a low that falls fast (the watch picker; on the sheet
  the quick amounts turn off), an old low as old glucose, and every other lock, unchanged. Presets that would lower
  the target stay locked in a low. Every dose still takes AAPS's own confirm, and on the sheet the hold.
- **Setting:** Cannot be switched off.
- **More:** [README: a low warns, it never locks](../../README.md#one-low-rule),
  [Calm home Insulin locks](#calm-home-insulin-locks-with-the-reason), [calculator pill](#calculator-pill),
  [quick picker](#quick-picker), [dosing review](reviews/DOSING_REVIEW_R8_no_low_lock.md)

### Calm home Insulin locks, with the reason

- **⚠️ Dosing:** Decides when insulin can be given from Calm home.
- **Before:** A button that does nothing, or that opens a dialog at the wrong moment, is a trap.
- **Now:** Insulin is locked, with a padlock and the reason:
  - while a bolus runs or ran under a minute ago, and while the pod has not confirmed a bolus;
  - with a pod fault, a suspended pod, or a disconnected or not-ready pump;
  - during a super bolus or a clock-change pause, and while AAPS starts.

  A lock that starts while the insulin sheet is open shows there in words, live, and every lock is checked again at
  the end of the hold.
- **A low is a warning, never a lock, on every screen (owner decision 30 November 2026):** "do not lock the insulin
  button when you're low. I don't want this restraint." In a LOW, an URGENT LOW, a stale low or with a low fingerstick
  Insulin keeps its label and opens, and a red warning names the value and says whether the amount counts the low (the
  calculator does; a fixed amount, Any amount and Own amount do not):
  - on the Insulin menu (since Calm home 1610); "Insulin opens = AAPS insulin dialog" goes through the menu and its
    warning first;
  - on the insulin sheet (build 1611, the default): its first screen, Own amount and the pump confirm. The quick
    amounts 0,5 and 1,0 stay offered in a low (only glucose falling fast turns them off) and, when the sheet opens in
    a low, sit before the keypad (the place stays while it is open, so no key moves on a new reading); every dose
    still takes the confirm and the hold;
  - on the home widget's calculator pill and the watch's quick-bolus picker (build 1611).

  The widget's own quick-bolus pills are not built (owner: they stay off); a build that turns them on keeps their LOW
  lock.
- **Dialogs only:** On a pause, old glucose, a loop 15 minutes late, an unreachable pod or doubtful readings,
  Insulin still opens the AAPS dialogs. The Insulin menu names the reason first (left in the picture); the insulin
  sheet names it in its top line, keeps the calculator and turns the quick amounts off, with the reason in their place.
  Frozen readings and an unreachable pod are also named on the button.
- **Widget lock:** Whatever the widget's bolus lock blocks, except a low, is either locked here or offers only the
  AAPS dialogs with the reason. A lock no rule names stays locked.
- **Setting:** Cannot be switched off (part of Calm home).
- **More:** [design plan §4.6](calm-home/DESIGN_AND_PLAN.md#46-the-insulin-button-locked-only-when-no-stock-path-makes-sense),
  [the insulin flow](calm-home/insulin-flow/README.md)

### No lower target during a low

- **⚠️ Dosing:** Narrows a loop input.
- **Before:** A preset that lowers the target during a low pushes the loop the wrong way.
- **Now:** In a low, also an old low, Calm home locks the presets that would lower the target (second in the
  picture). A tap explains and sends nothing. This only narrows the stock path.
- **Setting:** Cannot be switched off (part of Calm home).
- **More:** [KUSI_PATCHES.md](KUSI_PATCHES.md), track `calm-home`

### Pause and disconnect through the stock confirm

- **⚠️ Dosing:** A pause or a disconnect changes what the pump delivers.
- **Before:** A shortcut to pause the loop must not skip the protection or the confirm.
- **Now:** More → Pause loop 1 h, Disconnect pump and Resume call the stock running-mode actions with the stock
  arguments, behind the stock protection and the stock confirm. While paused, More offers Resume with the pause's
  end, never a second pause (third in the picture).
- **Setting:** Cannot be switched off (part of Calm home).
- **More:** [design plan §4.7](calm-home/DESIGN_AND_PLAN.md#47-actions-every-control-ends-in-an-existing-aaps-path)

### No sheet over trouble, no double taps

- **Before:** A sheet left open can hide a new low. An impatient double tap can open a dialog twice.
- **Now:** An open sheet closes when the app stops, and when a low, old or no glucose, a stopped loop, a pod fault
  or another urgent row starts. A sheet ignores touches until 400 ms after it has settled. A navigation opens once
  per second; Stop is never held back.
- **Setting:** Cannot be switched off (part of Calm home).
- **More:** [design plan §7](calm-home/DESIGN_AND_PLAN.md#7-never-hidden-safety)

### An old value never looks current

- **Before:** An old low must not look current, and an old in-range value must not look safe.
- **Now:** Once a reading is old, every surface dims or greys it and drops its arrow. Calm home strikes it and says
  when it was read. The home widget greys it and turns its age red. The lock widget labels it OLD with what it was.
  The faces strike it through. When a reading counts as old is the same everywhere
  ([one age and loop rule](#one-age-and-loop-rule-on-every-surface)). Pictures: [Calm home](#never-hidden-trouble-stays-on-the-screen),
  [home widget](#states-in-words-a-low-takes-over), [lock widget](#a-word-for-every-state-that-matters),
  [faces](#low-old-and-late-in-words-and-shapes).
- **Setting:** Cannot be switched off.
- **More:** [design record: principles](design-record.md#principles)

### One age and loop rule on every surface

- **Before:** Each surface had its own minutes: the home widget kept a reading's age grey up to 11 minutes and amber
  after it, the lock widget and the watch turned it amber from 6 and red from 12, Calm home showed it grey from 6.
- **Now:** One table for Calm home, the home widget, the lock widget and the three faces. Glucose: current up to 5
  minutes, its age amber from 6, old from 12 (no range colour, no arrow, the age or the warning red), no data from
  30. Loop: amber from 6 minutes, red from 15; unknown is grey. It is the strictest rule the surfaces had, so nothing
  looks current for longer than before. Display only: the locks keep their own limits, held equal by tests.
- **Setting:** Cannot be switched off. New in build 1616 (candidate).
- **More:** [KUSI_CHANGES: one age and loop rule](KUSI_CHANGES.md#one-age-and-loop-rule-on-every-surface-build-1616-candidate)

### Lock screen without buttons

- **Before:** A treatment from a locked phone would skip your own check.
- **Now:** The lock-screen widget has no treatment buttons; a tap only opens AAPS. Any treatment needs an unlocked
  phone (picture: [lock-screen widget](#aaps-lock-screen-under-the-clock)).
- **Setting:** Cannot be switched off.
- **More:** [README: lock-screen widget](../../README.md#lock-screen-widget)

---

## Test app only

### AAPS 4 Test marks itself

- **Before:** A test build next to the real AAPS could be mistaken for it.
- **Now:** The separate test app shows a permanent "TEST - virtual pump" notification and an orange TEST mark on its
  home widget. In the real build neither appears.
- **Setting:** Only in the test app, which you build from `kusi/testapp`.
- **More:** [kusi/testapp/README.md](../../kusi/testapp/README.md)

---

## New in build 1616 (candidate)

On top of build 1615; built as a signed pair, not installed yet. Two packages, each built and reviewed on its own
branch first; it waits for the phone check and the owner's go (phone and watch as a matched pair, the watch code
changes):

- [Database copy for What-If](#database-copy-for-what-if): "Export database copy" in Configuration → General and in
  Calm home's More, after a red warning that the copy holds your health data (privacy review: fix first, fixed).
- [One age and loop rule on every surface](#one-age-and-loop-rule-on-every-surface): one table for how old glucose
  and a late loop look on Calm home, both widgets and the three faces (display only; the locks keep their limits).
- [English and German](#english-and-german): "IE" and "IE/h" in German on every kusi screen, and
  the home widget's settings and bolus screens in the phone's language.
- [Watch language and the phone's number format](#watch-language-and-the-phones-number-format): the decimal comma
  on a German watch, also in de-CH, and "IE" on the stock watch screens (dose-text review: fix first, fixed).

## New in build 1615 (candidate)

Built as a signed pair, not installed yet (dosing review round 11: ship after its re-check); it waits for the phone
check and the owner's go:

- [Calm insulin sheet](#calm-insulin-sheet-kohlenhydrate-or-insulin-one-number-one-button) ⚠️: a faster value bar
  (7 dp a step), the setting "Insulin sheet opens on", start values for carbs and insulin (off by default, withheld
  with the reason when they would not be safe to offer), the warning card under the tabs, and in a low "Nur KH
  eintragen" first with Insulin one tab away.

## New in build 1614 (candidate)

Built as a signed pair; on the maintainer's phone for testing since 2 Dec (dosing review round 10: ship):

- [Calm insulin sheet: Kohlenhydrate or Insulin, one number, one button](#calm-insulin-sheet-kohlenhydrate-or-insulin-one-number-one-button)
  ⚠️, the first screen of the insulin sheet, with the keypad of build 1613 one setting away.

## New in build 1613

Build 1613 fixes one line of the insulin sheet and one setting name; everything else is as in build 1612:

- [Active insulin with its minus](#insulin-sheet-type-what-you-eat-then-hold): the counted line and Why show the
  active insulin as the calculator counts it, "−1,25 active" (it showed "+1,25 active"). Display only: the amount, the
  confirm, the hold, the locks, the warnings and the low rule are unchanged.
- [Glass](#four-designs-family-halo-glass-and-orbit) in the Design setting: "two frosted glasses" ("zwei Gläser").

## New in build 1612

Build 1612 changes one design of Calm home; everything else is as in build 1611:

- [Glass, two glasses](#four-designs-family-halo-glass-and-orbit): one glass for the glucose, one for the curve, a
  scale row with the range chip and the clock hours, and the glucose glass changing its form for LOW, URGENT LOW and
  old data. Display only: no dosing path, lock, warning or dismiss rule changed.

## New in build 1611

These items waited on work branches and are in build 1611, which brings Calm home 1610 and the insulin flow together
(dosing review [round 9](reviews/DOSING_REVIEW_R9_r16_integration.md)):

- [Insulin sheet: type what you eat, then hold](#insulin-sheet-type-what-you-eat-then-hold) ⚠️, now the default of
  "Insulin opens"
- [Facts that light up on tap](#facts-that-light-up-on-tap)
- [Swipe a warning away](#swipe-a-warning-away); an urgent low, also an old reading under 3.0 mmol/L, cannot be
  swiped away
- [A low warns on every screen, it never locks](#a-low-warns-on-every-screen-it-never-locks) ⚠️: Calm home, the
  insulin sheet, the widget's [calculator pill](#calculator-pill) and the watch's [quick picker](#quick-picker)
- Lock-screen widget: the loop line amber from 6 and red from 15 minutes
  ([one extra line](#one-extra-line-only-when-it-matters)); German small slots keep their time
  ([fits every slot](#fits-every-slot-font-size-and-language))
- Orbit's name in the Design setting ([four designs](#four-designs-family-halo-glass-and-orbit))

Not a screen change, so not on this page: the Nightscout carbs fix
([KUSI_CHANGES §13](KUSI_CHANGES.md#nightscout-carbs)).

---

<sub>The images are rebuilt by the scripts in [showcase/tools](showcase/tools); the four Calm home pictures made for
this page come from `ux_page_images.py` ([how](showcase/README.md)). All changes, by area and with their status:
[KUSI_CHANGES.md](KUSI_CHANGES.md).</sub>
