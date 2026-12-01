<h1 align="center">AndroidAPS · Kusi's Mod</h1>

<p align="center"><b>Calm home: a start screen for AAPS that shows what you need in one second.</b><br>
My personal take on how AAPS could look.</p>

<p align="center"><a href="https://github.com/markusbaumg/AndroidAPS-Kusis-Mod/actions/workflows/kusi-ci.yml"><img src="https://github.com/markusbaumg/AndroidAPS-Kusis-Mod/actions/workflows/kusi-ci.yml/badge.svg?branch=feature/kusi/4.0.0" alt="Kusi CI"></a></p>

<p align="center">
  <img src="docs/kusi/img/hero.webp" width="100%"
       alt="One synthetic moment on three devices, 14:27 on every clock, all showing glucose 6,4, steady and in range, active insulin 1,25 U and 12 g carbs. Left and largest, Calm home on a phone in the Halo design: 6,4 lit in pale mint inside a teal-to-blue ring with a steady arrow well under the digits, the status row with Loop 1 min, Pod 1d 4h left and Sensor 9d left, a 3-hour curve with a lunch bump, active insulin 1,25 U and carbs 12 g, last bolus 1,0 U 42 min ago, target 5,5, the Insulin and Target buttons, and Full AAPS and More at the bottom. In the middle, a smaller phone home screen with the AAPS kusi widget: profile Default, target 5,5, ISF 3,2 ×1,1, 6,4 steady, 1 minute ago, time in range 94 % in 24 h, 92 % in 7 days and 88 % in 30 days, mean glucose 6,8, HbA1c 5,9 %, IOB 1,25 U, COB 12 g and TDD 31,6 U. Right, the watch faces, Halo large on top, Glass and Orbit below it, each with 6,4 steady, +0,1, read 1 minute ago, the loop 1 minute ago, IOB 1,25 U and 12 g carbs; Glass and Orbit also show the date, Thu, Nov 26, and a small curve; Orbit also shows the basal, 0,75 U/h">
</p>

<p align="center">
An unofficial mod of AndroidAPS 4.0.0 with AutoISF 3.2.1, designed screen by screen. It leads with
<b>Calm home</b>, an optional start screen in four designs: one number that glows only while all is
well, a quiet curve, and Insulin and Target under your thumb. Around it: a glass home widget, a
lock-screen widget, three native watch faces and a watch bolus flow that shows what a dose will do.
Underneath, the loop runs on every 1-minute reading.
</p>

<p align="center">
  <a href="#calm-home">Calm home</a> ·
  <a href="#insulin-flow">Insulin</a> ·
  <a href="#one-low-rule">Lows</a> ·
  <a href="#home-widget-aaps-kusi">Widgets</a> ·
  <a href="#watch-faces-halo-glass-and-orbit">Watch</a> ·
  <a href="docs/kusi/UX_IMPROVEMENTS.md">UI/UX changes</a> ·
  <a href="#how-it-is-designed">How it is designed</a> ·
  <a href="#under-the-hood">Under the hood</a> ·
  <a href="#what-if-replay-your-own-loops-with-other-autoisf-settings">What if?</a> ·
  <a href="#safety-notice">Safety</a> ·
  <a href="#build-it-yourself">Build</a> ·
  <a href="#credits">Credits</a>
</p>

<p align="center"><sub>Every image on this page uses synthetic data. Calm home, the widgets and the watch
faces are rendered from their real code; the device frames and status bars around them are drawn, and no
image is a screenshot of a real phone or watch (<a href="docs/kusi/showcase/README.md">how</a>).</sub></p>

> [!CAUTION]
> **This is an unofficial personal build. It is not a medical device, and it can dose insulin.**
> The AAPS Objectives are switched off, and it has been tested on one setup only.
> Read the [full safety notice](#safety-notice) before you build or install anything.

---

## The showcase

AAPS can do a great deal, and its screens show a great deal. This mod asks a different question:
**what do you need to see in one second?** It keeps everything AAPS and AutoISF do, and changes what
you meet when you open the app, on the home screen, under the lock-screen clock and on your wrist.
Every surface shares the same meanings: green is in range, amber and red warn, and every warning also
carries a word or a shape.

Every UI and UX change, surface by surface, with its default and where to switch it:
**[UI/UX changes](docs/kusi/UX_IMPROVEMENTS.md)**.

### Calm home

<img src="docs/kusi/img/calm-home-designs.webp" width="100%"
     alt="Calm home on four phones, one per design, all at the same synthetic moment, 14:32: glucose 7,1, steady and in range, the number lit in pale mint. Family, the lit number: a bare number on black. Halo, the watch ring: the number inside a teal-to-blue ring. Glass, a frosted card: the number and the 3-hour curve in one frosted card on a soft aurora. Orbit, a ring with satellites, like the watch: one ring like the Orbit watch face, the number with +0,1 · 1 min and the 3-hour curve inside it, and four balls on the ring, COB 0 and BASAL 0,85 at the top, IOB 1,25 lit blue over Insulin and TARGET 5,5 over Target. Every screen has the status row with Loop 1 min, Pod 1d 4h left and Sensor 9d left, the curve, a small pill 1,25 U active (Orbit: IOB 1,25 U) above Insulin and the quiet Target 5,5 above Target (Orbit: on its ball), the Insulin and Target buttons, and Full AAPS and More at the bottom">

An optional start screen for the phone, for the moments when you only want to know that all is well,
or give insulin without hunting for it.

**Switch it on, pick a design** (the four above): Settings → Calm home → **Show Calm home** (off
by default), then **Design**: Family (the default), Halo, Glass or Orbit.

- **Read at the top, act at the bottom.** A status row across the top says how old the last loop run
  is and how long the pod and the sensor have left. The number and a quiet 3-hour curve fill the
  middle. **Insulin** and **Target** sit in the thumb zone and never move.
- **Four designs, one meaning.** Each has its own background, number, curve and buttons; Halo and
  Orbit borrow the look of the watch faces of the same name. The alarms, warnings, rows and the paths
  of the controls are the same in all four; Orbit adds its balls as shortcuts to the same paths and
  says IOB, as the watch does. In a low, Halo's and Orbit's rings close. In an urgent low, Halo's ring
  fills and Orbit shows Family's block; where a ring would make the number smaller, Family's tile or
  block takes its place.
- **Orbit, like the watch.** Orbit is one ring, as on the Orbit watch face, with the number, its
  change and age, and the 3-hour curve inside it. Four balls sit on the ring: carbs and basal (what
  the pump delivers now) at the top, active insulin over **Insulin** and the target over **Target**;
  while a temp target runs, the target ball turns violet and says TT. A low closes the ring and the
  balls turn into quiet wells; no ball ever takes a warning colour. A tap on insulin, basal or the
  target opens what it belongs to: the IOB split, the loop status or the Target button's action (the
  Target sheet, or Change or end while a temp target runs).
- **Insulin starts with AAPS's own calculator.** By default it opens Calm home's insulin sheet (the
  next section): AAPS's calculator answers live, with quick amounts, a pen dose and one confirm with a
  hold. The setting **Insulin opens** can instead show a small menu (Calculator or Any amount) or go
  straight to the stock AAPS calculator or insulin dialog. Every way uses AAPS's own checks, limits,
  protection and confirm lines. A low does not lock Insulin: it opens with a red warning
  ([one low rule](#one-low-rule)). Target and pause also end in the existing AAPS paths. The only pump
  command Calm home gives directly is Stop on a running bolus.
- **Full AAPS is one tap away,** bottom left, with **More** as its twin bottom right. An open sheet
  covers both; Back or Cancel closes it. Everything else is one level away, behind More or a tap on
  the thing it belongs to.

<img src="docs/kusi/img/calm-home-lit.webp" width="100%"
     alt="Calm home in the Halo design on four phones. Lit, all is well: 7,1 steady inside a teal-to-blue ring, the digits pale mint with a soft glow. Unlit, AAPS asks for carbs: 5,0 falling in white digits inside a grey ring, with an amber Carbs needed row, AAPS: 7 g carbs needed, and the buttons OK and Carbs eaten. An arrow marked OK leads to the same screen without the row, still unlit. An arrow marked later leads to AAPS asking for 15 g: the Carbs needed row is back, with its OK">

**Lit only when all is well.** The number glows only while the reading is fresh, in range, and nothing
about glucose, the loop or the pump needs attention; anything of that kind puts the light out.
Reminders such as an amber reservoir or sensor-life warning, unread notes or a running temp target
leave it lit. The light only goes out; it never hides a word, a shape or a button.

**Small facts that light up on tap.** Above Insulin a quiet pill says "1,25 U active" (with the active
carbs from 5 g), above Target the target, or a running temp target in violet with its time left. A tap
lights the pill and grows a card out of it over the screen, not a dialog: the last bolus, the split of
active insulin and the active carbs, or the temp target's source and end. It folds on a second tap, Back,
a touch elsewhere, after 8 seconds, or as soon as a safety state starts, and it never covers the number,
the banner or the buttons. The height the small pills free goes to the curve
([render](docs/kusi/calm-home/renders/redesign/F1_iob_open.png),
[design §11.18](docs/kusi/calm-home/DESIGN_AND_PLAN.md#1118-facts-compact-30-nov-2026-quiet-pills-that-light-up-on-tap)).

**"Carbs needed" has an OK.** When AAPS asks for carbs, the row offers **Carbs eaten** and **OK**. OK
hides the row for up to 30 minutes. It ends sooner when AAPS asks for 5 g more, AAPS stops asking, new
carbs are entered, or glucose goes low, even a low that came and went while the app was in the
background. An OK that ended does not come back. OK also clears AAPS's own "Carbs required" note, as a
dismiss in its notification list does; the loop posts it again on its next run. A low ends this OK,
and the number stays unlit while AAPS asks.

**Swipe a warning away.** A row that needs no action can be swiped left or right, or hidden with
TalkBack's "Hide": a low, Carbs needed, no glucose, frozen or doubled readings, the eat reminder, a
pause, a super bolus, a disconnected pump and "In range 24 h". A LOW row also has its own OK. An Undo
strip holds the place for 6 seconds, and More lists what is hidden, with Show. The row comes back when
it matters: a LOW after 15 minutes at most, sooner on a further fall of 0,5 mmol/L, an urgent low (also
an old reading under 3,0 mmol/L), lost data or AAPS asking for 5 g more; entering carbs keeps it
hidden. An urgent low (also "Last reading was low" when that old reading was under 3,0 mmol/L), the
loop not running, the pump or pod not reached, a pod fault and a running bolus cannot be swiped away
(the row stays put, with a short buzz, and has no OK). Hiding a row changes only that row: the number,
the light, the banner, AAPS's alarms and Insulin's low warning stay. Nothing is stored; a restart shows
every row again ([mid-swipe](docs/kusi/calm-home/renders/redesign/D2_swipe_past.png),
[LOW hidden with Undo](docs/kusi/calm-home/renders/redesign/L1_low_hidden_undo.png),
[design §11.19](docs/kusi/calm-home/DESIGN_AND_PLAN.md#1119-swipe-a-warning-away-30-nov-2026-it-comes-back-when-it-matters)).

<img src="docs/kusi/img/calm-home-safety.webp" width="100%"
     alt="Four Calm home screens, one per design, where trouble stays on screen: in Halo an urgent low of 2,9 at night as a filled red disc inside the closed ring with the words URGENT LOW, its row Glucose is very low with Carbs eaten and no OK (an urgent low cannot be swiped away), and Insulin not locked (a tap opens it with a red warning); in Orbit no glucose for 20 minutes, the old 7,1 struck through in grey inside a dashed ring with its four balls, NO DATA and last reading 14:12, and the temp basal the pump still runs; in Glass a red pod fault banner saying insulin stopped, with Change the pod, Record pen dose and both buttons locked; and in Family the loop not running for 16 minutes, with the temp basal it left running and Check loop">

**Never hidden.** A minimal screen must not hide trouble. A low and an urgent low (by word and shape,
never by colour alone), old or missing glucose, a pod fault, a loop that stopped deciding, a pause and
a running bolus with Stop stay on the screen in every design, with what the pump delivers right now.
They cannot be configured away, and AAPS's own alarms and sounds work exactly as before.

<img src="docs/kusi/img/calm-home-variants.webp" width="100%"
     alt="Four Calm home screens. Glass at night, 03:12: the same 7,1 on a black field, with a dim card and dimmer digits. Glass in the light palette: dark digits on a pale card over a soft pastel aurora. Orbit in German at font size 1.3 with three navigation buttons: 7,1 lit in pale mint inside the ring with the balls KH 0, BASAL 0,85, IOB 1,25 and ZIEL 5,5, +0,1 · 1 Min. under the number, the pill IOB 1,25 U, the status row 1 Min., 1T 4h übrig and 9T übrig, and the buttons Insulin, Ziel, AAPS and Mehr. Family in German at font size 1.3: a red Pod-Fehler banner saying Insulin gestoppt, the number 8,4, a Pod wechseln row with Pen-Dosis erfassen and Pod öffnen, and both buttons locked">

**Night, light and German.** Calm home follows AAPS's light or dark theme. From 22:00 to 07:00 a dark
screen turns to the night palette, a black field with dimmer ink; with **Dark at night** (on by
default) also when AAPS is light. In German at font size 1.3 it still fits the smallest frame (745 dp,
three-button navigation), with nothing cut ([render audits](#the-process)).

**A view on the side.** Calm home lives in its own module, with thin hooks where AAPS draws its
overview and lists its settings; switched off, AAPS shows exactly the stock overview. The
[design and build plan](docs/kusi/calm-home/DESIGN_AND_PLAN.md) has every state and every rule; a
[contact sheet](docs/kusi/calm-home/renders/redesign/COMPARE.png) shows thirteen frames side by side in
all four designs, and [every render](docs/kusi/calm-home/renders/redesign) is in the repository.

*In build 1611: the small facts, the swipe and the Insulin button that is not locked in a low came with
Calm home 1610 and ship together with the insulin flow below.*

<a name="insulin-flow"></a>

### Type what you eat, see what AAPS will give, then hold ⚠️

<img src="docs/kusi/img/phone-insulin-flow.webp" width="100%"
     alt="Insulin on the phone in four steps: the Insulin sheet with 45 g typed and AAPS suggesting 4,00 U, the confirm with AAPS's own lines Bolus 4.00 U and Carbs 45 g, the hold button half filled, and the Sent sheet">

<img src="docs/kusi/img/phone-insulin-entry.webp" width="360" align="right"
     alt="The Insulin sheet at 0 g: without carbs 0 U, no insulin now, because active insulin 1,25 U is more than glucose 7,4 asks for; quick amounts 0,5 and 1,0 U, Own amount, Pen dose and Carbs only in one row below the keypad">

- **Insulin opens the calculator itself.** One question, "Carbs you eat", on a keypad that never covers the answer,
  and AAPS's own calculator answers live. With nothing typed it answers "do I need insulin now?" in plain words:
  "No insulin needed now", or "Review correction 1,25 U".
- **One confirm with AAPS's own lines.** The big number is the dose AAPS will really give, equal to its bolus line.
  A limit, a recent bolus or a falling glucose is said in words, with the watch's warning chips.
- **Hold for about a second.** A short lockout first, then a hold; a tap does nothing, and every way out drops the
  prepared dose at once, so SMBs resume.
- **Quick amounts, pen doses, carbs only.** 0,5 and 1,0 U through the same confirm and hold, off with a reason when
  glucose is old or falling fast. A pen dose is only recorded, never given by the pod, and looks different everywhere.
  A pen dose above your max bolus is recorded with an amber line and a second hold, up to the AAPS hard limit; above
  that it is refused. Carbs only opens the stock carbs dialog.

<br clear="right">

<img src="docs/kusi/img/phone-insulin-guards.webp" width="100%"
     alt="Four guards: glucose went low while the sheet was open, so a red warning says to treat the low first, the typed 45 g stay and AAPS's calculator counts the new low; old glucose asks for a fingerstick first; AAPS cut 6,25 U to 6,00 U at the max bolus and the confirm says so; a pen dose above the max bolus needs a second hold">

**A low warns, every lock stays, in words, live.** A low does not lock Insulin: a red line on the sheet and on the
confirm says "Treat the low first" and whether the amount counts the low; the dose still needs the confirm and the
hold. Every other lock (pod, loop, a bolus running …) is shown in words inside the sheet. From 9 minutes the old
glucose is never used: a fingerstick first, and a value far from the sensor asks "Is the comma right?". Every check
runs again at the end of the hold and can only refuse. Behind it are the stock AAPS calculator, prepare and commit,
limits and protection: the flow changes how things are shown, not what is given. The stock calculator stays one long
press away, and the old menu stays selectable.

**In a low the quick amounts stay.** 0,5 and 1,0 U are still offered, under the red warning, and when the sheet opens
in a low they come before the keypad, so they are on screen without scrolling. Their place is fixed when the sheet
opens: a new reading never moves a key under your finger. The low itself never turns them off; glucose falling fast,
old glucose and the other states that leave only the AAPS dialogs do, with the reason in their place.

*In build 1611. Dosing reviews: [round 8](docs/kusi/reviews/DOSING_REVIEW_R8_insulin_flow.md) for the flow,
[round 9](docs/kusi/reviews/DOSING_REVIEW_R9_r16_integration.md) for the build that brings it together with Calm home 1610. Every
screen and every change is on [its own page](docs/kusi/calm-home/insulin-flow/README.md); the brief, how the design
was chosen, every rule and the owner's decisions are in the [design record](docs/kusi/insulin-flow/DESIGN_AND_PLAN.md),
with [every render](docs/kusi/insulin-flow/renders/INDEX.md).*

### Home widget "AAPS kusi"

<img src="docs/kusi/img/home-widget-hero.webp" width="100%"
     alt="The AAPS kusi home widget on two phones: in range 6,4 on a dark wallpaper in English, and high 12,4 rising with a temp basal chip of 1,40 U/h on a bright wallpaper in German; on the right the widget enlarged">

A frosted-glass card that sits well on any wallpaper. One big number with its trend and age, and
around it only what helps you decide: what the loop is working with, how the last days went and what
is on board. You place it as **"AAPS kusi"** next to the stock AAPS widgets, which stay. The glass tint
is adjustable.

<img src="docs/kusi/img/home-widget-anatomy.webp" width="100%"
     alt="Anatomy of the home widget with eight numbered parts, listed in the text below">

1. **Profile and target.** A temp target turns blue and shows its time left.
2. **ISF of the last loop run**, with the AutoISF factor when it is not 1.
3. **Basal chip**, only when basal differs from the profile.
4. **Glucose, arrow and age**, large, in the colour of its range.
5. **Time in range** for 24 h, 7 days and 30 days, by the same rule as the statistics screen. A bar
   turns green only from the 90 % goal: green has to be earned.
6. **IOB, carbs and insulin over 24 h.**
7. **Mean glucose and HbA1c estimate** over 14 days.
8. **Calculator.** It opens the stock bolus wizard after app protection.

<img src="docs/kusi/img/home-widget-states.webp" width="100%"
     alt="Six states of the home widget: in range 6,4 steady; high 12,4 rising with a temp basal chip; low 3,4 falling with the chip 0 U/h for 25 minutes, muted meters and the calculator with a red rim; a 17-minute-old reading, greyed with its age in amber; loop paused with 1 h 30 left; temp target 8,0 in blue with 1 h 05 left">

- **In range is calm.** A green number, quiet glass, nothing extra.
- **A low takes over.** The number turns red, the meters step back, and the chip says that the pump
  is at 0 U/h and for how long.
- **A low does not lock the calculator; it warns.** In a low or an urgent low the calculator gets a red
  rim, TalkBack says "Bolus calculator. Glucose is low: 3,4.", and opening it shows "Glucose is low: 3,4.
  The calculator counts it." It opens the stock wizard, which counts the low and asks you to confirm, as
  always. Every other lock stays: old or no glucose, loop paused, pump suspended, disconnected or not
  ready, a bolus running. An old low stays locked as old data. This is the owner's choice of 30 November
  2026, the same rule as Calm home 1610 ([one low rule](#one-low-rule)).
- **An old reading never looks current.** It turns grey and smaller, loses its arrow, and its age
  turns amber. The ISF turns grey and loses its AutoISF factor; it goes once the loop result is older
  than 15 minutes.
- **States are said in words.** "Paused, 1 h 30 left" instead of an icon you have to learn.
- **Read-only.** The ISF comes from the last loop result; the widget never runs AutoISF for display.
- ⚠️ **A quick-bolus pill is compiled in, but switched off,** and it stays off: the owner decided against
  it on 30 November 2026. A dose from the widget goes through the calculator.

<details>
<summary><b>Four launcher sizes</b></summary>
<br>

<img src="docs/kusi/img/home-widget-sizes.webp" width="100%"
     alt="The same widget at four launcher sizes: 406 × 207, 406 × 321, 360 × 170 and 340 × 200 dp">

The layout gives up the least important parts first: a low widget drops the 14-day mean and HbA1c,
and one narrower than 396 dp drops the calculator.

</details>

### Lock-screen widget

<img src="docs/kusi/img/lock-screen-hero.webp" width="100%"
     alt="Two lock screens with the AAPS widget under the clock: 6,4 steady with IOB 1,25 U on a dark wallpaper in English, and TIEF 3,4 falling with basal 0 U/h on a bright wallpaper in German; on the right size L, with carbs and time in range">

Glucose, trend and IOB under the clock, readable without unlocking. It has **no buttons**, so any
treatment still needs an unlocked phone. A low changes nothing here: the widget says LOW (or doubles its
outline for an urgent low) and locks nothing, as before.

<img src="docs/kusi/img/lock-widget-states.webp" width="100%"
     alt="Lock-screen widget states, each labelled with its size. On a dark wallpaper: in range, LOW, urgent LOW with a doubled outline, OLD with last in range, NO DATA since 13:42 and the loop stalled for 23 minutes in red at size S; HIGH with a basal line and a temp target line at size M, with larger digits. On a bright wallpaper with ink type: in range, LOW, urgent LOW and OLD at size S">

- **A word for every state that matters.** LOW, OLD and NO DATA at every size; an urgent low gets a
  doubled outline; HIGH whenever the slot has room for it (sizes M and L, which also have larger
  digits).
- **One extra line, only when it matters:** a late loop (amber from 6 minutes, red from 15, as on Calm
  home and the watch; before build 1611 it was 15 and 30), a temp target, an unusual basal or carbs on
  board. The large slot adds the 24-hour time in range.
- **An old value says what it was:** "last in range" or "last low".
- **Small slots keep the time.** In German at a larger font, "KEINE DATEN" moves its "seit gestern
  23:39" to the line below instead of leaving it out (build 1611; LockStar's 192 × 99 at font size 1.0
  looks as before). [Before and after renders](docs/kusi/lock-widget/renders/INDEX.md).
- **It reads the wallpaper.** Light or ink type from the wallpaper colours, and a scrim that follows
  its brightness.
- Made for Samsung Good Lock LockStar, in sizes S, M and L. Other lock screens are untested.

### Watch faces: Halo, Glass and Orbit

<img src="docs/kusi/img/watch-faces.webp" width="100%"
     alt="The three watch faces Halo, Glass and Orbit, each showing 6.4 steady at 14:27 with IOB 1.25 U, 12 g carbs and the loop 1 minute ago">

**Halo** is the calm one: a ring with a glucose gradient, the target band and a 30-minute trend tail.
Below the number sit carbs, a loop pill and IOB.

**Glass** is frosted. An aurora in the colour of the range glows behind a glass card, and a 3-hour
sparkline ends in a dotted 45-minute forecast.

**Orbit** puts the loop, IOB, carbs and basal on discs around the dial, plus a temp target when one
runs.

All three are native faces drawn on the canvas. They share one state model
([`FaceState`](wear/src/main/kotlin/app/aaps/wear/watchfaces/common/FaceState.kt)), designed from a
catalogue of 120 states, so they can never disagree about what is happening.

<img src="docs/kusi/img/watch-states.webp" width="100%"
     alt="Grid of the three faces in five states: in range 6.4; low 3.4 falling with the word LOW; high 12.4 rising; an old reading struck through with no data for 17 minutes; and the last loop run 23 minutes ago">

A low carries a word, an old reading is struck through and loses its colour, and a late loop is
named with its age. The loop age comes from the phone's real loop run time, so a loop that
runs without changing anything still looks fresh.

<img src="docs/kusi/img/watch-aod.webp" width="100%"
     alt="Always-on display on all three faces in black and white: Halo 6.4 with an arrow, Glass 3.4 with the word LOW, Orbit with an old reading struck through and no data for 17 minutes">

Always-on drops every colour and glow, and keeps what you need to read in the dark: the time, the
number, the arrow, and a word when it matters.

<img src="docs/kusi/img/watch-language.webp" width="100%"
     alt="The same states with phone and watch in English and with phone and watch in German: Glass shows LOW 3.4 and TIEF 3,4, Orbit shows No data and Keine Daten">

Words follow the watch's language, and numbers arrive the way the phone formats them: in the pairs
above, phone and watch switch language together. Each face has its own settings screen, reachable
from the system face editor or from the AAPS watch menu.

### Ask for a bolus from the wrist, and let the phone decide ⚠️

<img src="docs/kusi/img/watch-bolus-flow.webp" width="100%"
     alt="Bolus request in five steps: the opt-in bolus ball on the face, the first tap arms it, a quick picker with 0.5, 1.0 and 1.5 U, the request is sent and the phone checks it, and the confirm screen with the expected effect">

<img src="docs/kusi/img/watch-confirm.webp" width="360" align="right"
     alt="Watch confirm screen for a 0.50 U bolus: lowers BG by about 1.8 mmol/L, IOB 1.25 to 1.75 U, covers about 5 g of carbs">

- **Off by default.** Switched on, each face gets a bolus ball. A double tap either asks for a fixed
  amount (0.5 or 1.0 U) or opens a quick picker (0.5 / 1.0 U, and 1.5 U behind its own switch).
- **The watch only asks.** It sends the stock bolus pre-check, the same message as the AAPS watch
  bolus screen. The phone applies its own limits and answers with the standard confirmation, so
  nothing is delivered from the watch alone.
- **The confirm screen shows what the dose will do:** the approximate BG drop (dose × profile ISF),
  IOB before and after, the carbs it covers (dose × IC), delivery time and peak, and warning chips.
  Everything is marked approximate, and the screen is display-only: it never blocks or changes the
  confirmation.

<br clear="right">

<img src="docs/kusi/img/watch-bolus-guards.webp" width="100%"
     alt="Four guards: in a low the picker warns in red, Glucose is low: 3.4, with The amount does not count it under it, and keeps its amounts; the ball switches off when the phone is out of reach; an amount above the max bolus is struck through; and an old reading blocks the picker">

**Guards before anything is sent:** an 800 ms double-tap window and a 5 s cooldown; no ball in
always-on mode or when Wear control is off on the phone; a disabled ball while the phone is out of
reach, the data is old or the amount is above max bolus; and in the picker, every amount turns off
while BG is falling fast.

**A low warns, it does not lock.** In a low the picker keeps its amounts and shows a red line instead
of the hint: "Glucose is low: 3.4", or "Glucose is very low: 2.9" in an urgent low. The line under it
says "The amount does not count it": a fixed amount, unlike the calculator, does not take the low into
account. A tap still only sends the request, and the confirm screen on the watch, built from the
phone's data, shows the low again (its LOW chip). A low that falls fast stays locked, and its pill says
"LOW, falling fast – no bolus". The fixed-amount ball already worked this way. This is the owner's
choice of 30 November 2026, the same rule as the widget and Calm home 1610.

<a name="one-low-rule"></a>

### A low warns, it never locks ⚠️

> *"Do not lock the insulin button when you're low. I don't want this restraint."* The owner, 30 November 2026,
> and asked whether that holds on every screen: *"Ja, überall gleich"* (yes, the same everywhere).

The calculator counts the low glucose and AAPS's own constraints still apply. A pen dose is recorded from the
same Insulin button. A padlock only sent the owner through More or Full AAPS to reach the same dialogs, while the
red number already said LOW. So from build 1611 a low is a warning on every screen, never a lock:

| Screen | In a LOW or URGENT LOW | What it says |
|---|---|---|
| Calm home: Insulin button and Insulin menu | opens; the button keeps its label | "Glucose is low: 3,6 and falling slowly.", the calculator counts it, Any amount does not. With "Insulin opens = AAPS insulin dialog" the menu and its warning come first |
| Calm home: insulin sheet | opens; the quick amounts 0,5 and 1,0 U stay | a red line on the sheet, on Own amount and on the confirm: "Treat the low first", and whether the amount counts the low |
| Home widget: calculator pill | opens the stock wizard | a red rim, TalkBack and a toast: "Glucose is low: 3,4. The calculator counts it." |
| Watch: quick-bolus picker | keeps its amounts | "Glucose is low: 3.4", "The amount does not count it"; the confirm shows its LOW chip |
| Watch: fixed-amount ball | as before: it never had a low lock | the confirm's LOW chip |
| Lock-screen widget | has no buttons, so nothing to lock | LOW, a doubled outline for an urgent low |

**What still locks.** A low that falls fast: the watch picker stays locked, and the sheet's quick amounts turn off,
with the reason. An old low counts as old glucose: only the AAPS dialogs in Calm home (the sheet asks for a
fingerstick first), locked on the widget and the watch. Every other lock and every "AAPS dialogs only" state is
unchanged: a running or very recent bolus, a pod fault, a suspended or disconnected pump, a paused loop, an unreachable
pod. Target presets that would lower the target stay locked in a low. Every dose still takes AAPS's own confirm, and on
the sheet the hold; AAPS's limits, constraints, alarms and sounds are unchanged. The widget's own quick-bolus pills
would keep their LOW lock, but they are not built.

*In build 1611. Dosing reviews: [no low lock](docs/kusi/reviews/DOSING_REVIEW_R8_no_low_lock.md) for the widget and the watch,
[round 9](docs/kusi/reviews/DOSING_REVIEW_R9_r16_integration.md) for the same rule on every screen.*

---

## How it is designed

### What I do

I build this mod for my own phone and watch, and I care how it feels to live with. I describe what I
want in plain words, often by voice. Then I run the design like a small studio, with AI doing the
drawing and the checking: design teams draw competing alternatives, judges score them, a panel of
simulated testers lives through a day with them, and render audits check every size and both
languages. I pick, install it at a quiet moment, live with it, and come back with the next round.

Calm home started as a few sentences:

> *"A very good AAPS with minimal information, like we did for the watch … Super simple, minimal …
> Review what else I could need …, but don't show them: make them hidden. Start from simple to hard."*

That was the whole brief. Everything on this page grew from briefs like it.

### Principles

- **Glanceable in one second.** The number, its arrow and its age come first, large. Everything else
  is smaller and quieter.
- **One meaning per colour.** Green is in range. Amber is high, or "look soon". Red is low, or "act
  now". The home widget, the lock screen and all three faces share these meanings.
- **Never colour alone.** Every warning also carries a word, a number or a shape: LOW, HIGH, OLD and
  NO DATA, a doubled outline for an urgent low, a strike-through for an old reading.

  <img src="docs/kusi/img/colour-never-alone.webp" width="100%"
       alt="Five lock-screen states (HIGH at size M, the others at size S) in colour, in greyscale and as seen with simulated deuteranopia: the words LOW, HIGH and OLD, the doubled outline and the arrows keep them apart where the colours merge">

- **An old value never looks current.** Once a reading is old, it is dimmed or greyed and loses its
  arrow; the lock screen labels it OLD and the faces strike it through. An old low must not look
  current, and an old in-range value must not look safe.
- **Safety states are never hidden.** See [Calm home](#calm-home) above.
- **Quiet until it matters.** Chips and extra lines appear only when they carry news: the basal chip
  when basal differs from the profile, one extra line on the lock screen, a status slot on the faces
  that is empty most of the time.
- **Display only.** Nothing here doses on its own. Every dose ends in a stock AAPS path: the bolus
  wizard, the stock prepare and commit behind the insulin sheet, the stock watch pre-check and
  confirmation, the existing AAPS dialogs.
- **The language follows the phone.** The widgets use the phone's language for their words, also when
  AAPS itself is set to another one (the widgets always use a decimal comma).

### The process

<img src="docs/kusi/img/design-process.webp" width="100%"
     alt="The design process in seven steps: in my words, research, alternatives, judges, simulated testers, render audits and real use, then back to the start for the next round">

**1 · In my words.** A brief in plain language, spoken or typed.

**2 · Research.** For Calm home: three reports (other diabetes apps and platform guidelines, the AAPS 4
code, user needs), drawn from [17 groups of external sources](docs/kusi/design-record.md#research), from
CamAPS FX, Loop and Trio to Material 3, Nielsen Norman Group and work on colour blindness and alarm
fatigue.

**3 · Alternatives.** Never just one design. Calm home started from five competing designs, and later
four looks for the finished screen were all built, so you pick one. The home widget and each watch face
went through several rounds.

**4 · Judges.** Three judges score the alternatives for safety, UX and feasibility, weighted 0.5,
0.3 and 0.2. Safety decides. For Calm home, the design the UX judge liked best lost, partly because it
told the user that a loop suspend means no insulin, which is not true in AAPS 4. The winner then takes
the best ideas of the others, and every declined idea is written down with its reason. One example: a
forecast fan was declined because it looks like a confidence interval that AAPS does not compute. The
[scores, the grafts and the declined ideas](docs/kusi/design-record.md#five-designs-three-judges) are
in the design record.

<img src="docs/kusi/img/judge-scores.webp" width="100%"
     alt="Judge scores of five competing Calm home designs for safety, UX and feasibility: one-thumb wins with a weighted 8.44 and becomes the base, ahead of calm-number 7.78, glass-halo 7.47, curve-first 6.51 and cards 6.30">

**5 · Simulated testers.** A panel of 15 AI personas, from a loop developer to a 67-year-old with
reading glasses, a 19-year-old diagnosed four months ago, a night-shift paramedic and a tester with
deuteranopia. Each one lives through a day with the design, from 07:00 through the night to a pod
error, and scores confidence, ease and calm. For Calm home, 26 of their findings changed the design
([the panel and its changes](docs/kusi/design-record.md#fifteen-simulated-testers)). The builds went
back to the panel too: one round failed because a tester misread a critical state; the fixed build
passed at 7.57 out of 10. The four designs then passed with a mean confidence of 7.7 to 7.9 each
and no critical misreading, and Orbit 8.2 in a five-persona round once it looked like the watch.

<img src="docs/kusi/img/persona-panel.webp" width="100%"
     alt="Fifteen simulated test personas (AI, not real people), each with first name, age, role, what they look for, and their confidence, ease and calm scores">

**6 · Render audits.** The real code of the widgets and the watch faces is rendered off-device with
Robolectric, which runs Android's framework code on a computer. For the widgets, a checker looks for
any text that is cut, overlapping or touching an edge, down to the last anti-aliased pixel. The home
widget is rendered in 43 states at seven launcher sizes, in German and English and at three font
sizes: **2,107 cases, 0 findings** ([`KusiWidgetLayoutTest`](kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/KusiWidgetLayoutTest.kt),
[`HomeWidgetClipCheck`](kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/HomeWidgetClipCheck.kt)); the
old layout had 371 findings in one run (German, normal font size). The lock widget is rendered in 23
states at nine sizes, on a dark and a bright wallpaper, in both languages and at three font sizes:
**2,484 cases, 0 findings**
([`LockWidgetClipAuditTest`](kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/LockWidgetClipAuditTest.kt)).
The watch faces are drawn in 112 states each, 47 of them always-on, plus 17 states of the bolus picker,
and the harness fails if anything comes within 14 px of the bezel
([`WatchfaceRenderHarness`](wear/src/test/kotlin/app/aaps/wear/watchfaces/render/WatchfaceRenderHarness.kt)).
Calm home is rendered in all four designs, in English and German, down to font size 1.3 on the smallest
frame; each frame must also fit without scrolling, carry its safety texts and be lit only when the light
rule says so
([`CalmRedesignRenderTest`](kusi/calmhome/src/test/kotlin/app/aaps/kusi/calmhome/ui/CalmRedesignRenderTest.kt)).
A second test lays it out in the app's own text style, also with a wider font, so a label that the phone's
font makes wider is not cut either
([`CalmWideFontTest`](kusi/calmhome/src/test/kotlin/app/aaps/kusi/calmhome/ui/CalmWideFontTest.kt)).

<img src="docs/kusi/img/widget-clip-audit.webp" width="100%"
     alt="Contact sheet of the clipping audit: the widget at seven launcher sizes, three font sizes and two languages, all passing; next to it one deliberately broken case at 406 × 110 dp, 12 findings: the IOB, KH and TDD values cut off and the calculator pill outside the card, framed in red">

**7 · Real use, and the next round.** I install it at a quiet moment and live with it. What bothers
me becomes the next brief. The home widget went from a dense round with a clock and two bolus buttons
to "Luft", German for air: much more space, no clock, and glass like the Glass face.

<img src="docs/kusi/img/home-widget-before-after.webp" width="100%"
     alt="An earlier, denser widget design with a clock, two bolus buttons and week dots, next to the chosen frosted-glass widget Luft at the same moment">

Each watch face went from a first concept to the shipped design over several panel rounds. Calm home's
four designs went through the same loop: my first verdict on the phone was *"The different designs all
look the same?!"*, and the next round made them four clearly different looks. Using that build on the
phone turned up five things: an arrow too close to the digits, the bottom pills too close to the buttons,
a "Full AAPS" label cut by the phone's wider font, an empty band above the "Carbs needed" card, and an
Orbit that was not yet like my watch. The next build answered all five
([what changed and why](docs/kusi/calm-home/DESIGN_AND_PLAN.md#1121-build-1609-30-nov-from-the-phone-back-to-the-design)).

<img src="docs/kusi/img/watch-concept-to-final.webp" width="100%"
     alt="First concept and shipped design of each face: Halo, size chosen from three variants; Glass, 8 rounds, final panel 8.5 out of 10; Orbit, redesigned, final panel about 8.5 out of 10">

### Honest about the method

> [!NOTE]
> This is AI-assisted design. The testers are simulated personas, not real people, and their panels
> are not a clinical or usability study. The render audits prove that nothing is cut off or overlapping;
> they do not prove that a design is safe. Changes that can affect dosing get their own written review
> and tests (the [dosing reviews](docs/kusi/reviews/README.md)), and each one is merged only on my decision. The numbers on
> this page are backed by the [design record](docs/kusi/design-record.md).

---

## Under the hood

```
nightscout/AndroidAPS 4.0.0
 └─ AutoISF 3.2.1 on AAPS 4: the community port by bjr (blaqone/AAPS-autoISF, branch aaps4-autoisf)
     └─ this mod: Calm home and its insulin flow, widgets, watch faces, watch bolus flow, loop timing,
                  safety guards, settings carry-over from AutoISF 3.2.1 on AAPS 3.4, early upstream fixes
```

**Everything the port does is still here:** AutoISF 3.2.1 on AAPS 4.0.0, 1-minute CGM values, the
loop interval setting, UKF smoothing, the CGM slope/offset correction, scenes and automations for
AutoISF, and the AutoISF chip. The port's own description is kept in
[docs/README_AAPS4_AUTOISF.md](docs/README_AAPS4_AUTOISF.md), with the
[AutoISF v4 guide](docs/AutoISF-v4-Guide.md). The defaults named there are the port's; this mod's are
in [Defaults that differ](#defaults-that-differ). The mod grew out of a personal build of AAPS 3.4.2.6
+ AutoISF 3.2.1 that ran as a daily closed loop.

**A loop on every 1-minute reading ⚠️.** At loop interval 1, every reading at least 30 s after the last
looped one runs the loop, as the AAPS 3.4 build did; the port still skipped some readings around SMBs.
At intervals 2 to 4, the trigger counts the SMB interval with the same 6 s tolerance as the SMB gate.
Intervals 5 to 10 behave exactly as in the port. The SMB interval is still enforced where it was
before, and tests pin the cadence at exact timing and with reading jitter.

**Loop-not-running alarm.** An urgent alarm with sound, and optionally a Nightscout announcement, when
BG keeps arriving but the loop has made no decision for 15 minutes (settable, never less than the loop
interval plus 5 minutes). It counts from the first reading the loop did not handle, so a sensor gap
does not cause a false alarm. Neither AAPS 3.4 nor AAPS 4 has it. It only reads data.

**Nightscout keeps the insulin of a recorded dose with carbs ⚠️ (build 1611).** AAPS uploads a bolus as "Meal Bolus",
and up to build 1609 carbs of 12 g and more went up as "Meal Bolus" too, as in stock AAPS and the port. Nightscout
takes two treatments with the same time and the same event type for one, and the second upload replaces the first. So
when a bolus and its carbs had the same millisecond, Nightscout kept only the carbs. That happened to a dose that is
only recorded, together with carbs: a pen dose with carbs, the treatment dialog while no pod runs or the running mode
allows no bolus, and every bolus with carbs on the virtual pump. A normal Omnipod DASH bolus is stamped later, when
its pod command starts, so it was not hit. The AAPS database always kept both, so the loop's IOB and COB were never
wrong; but everything that reads Nightscout (followers, AAPSClient, reports) was missing that insulin. Now carbs
always go up as "Carb Correction", and an edit of carbs already in Nightscout no longer states the event type, which
Nightscout refused. The bolus upload and every stored value are unchanged; doses that collided before are not
uploaded again. Details in [KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md#nightscout-carbs), reviews
[round 6](docs/kusi/reviews/DOSING_REVIEW_R6.md) and [round 8](docs/kusi/reviews/DOSING_REVIEW_R8_ns_carbs.md).

**Additive by design.** New code lives in new modules (`:kusi:calmhome`, `:kusi:widgets`,
`:kusi:safety`, `:kusi:replay`, `:kusi:testapp`, and the desktop tool `:kusi:whatif`) and in `kusi`
packages. A core file gets at most a thin hook marked `// KUSI: <topic>`, and every hook is listed with
its guarding test in [KUSI_PATCHES.md](docs/kusi/KUSI_PATCHES.md). `git grep "KUSI:"` shows them all. Upstream
fixes ported unchanged carry no marker; they are listed in [KUSI_BACKPORTS.md](docs/kusi/KUSI_BACKPORTS.md). On
top of the port, that is about 200 commits and 650 files outside the documentation, of which 550 are
new.

**Tests and records.** Render harnesses for both widgets and every watch-face state; a replay harness
that runs AutoISF 3.2.1 and the port side by side, reading by reading
([REPLAY_RESULTS.md](docs/kusi/REPLAY_RESULTS.md)); a written review for every change to this mod's own dosing
code (the [dosing reviews](docs/kusi/reviews/README.md)); and "AAPS 4 Test", a separate virtual-pump app that runs next to
the real AAPS ([kusi/testapp/README.md](kusi/testapp/README.md)).

**What can change dosing ⚠️.** The `determine_basal` code is unchanged apart from one display-only
hook. Dosing can still change through defaults (including the Objectives switch), one-time migrations
of stored settings, guards on two AutoISF inputs, loop timing at loop intervals 1 to 4, and a few
pump, queue and history fixes. Each of these is marked ⚠️.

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

<details>
<summary><b>What is different from the port</b></summary>
<br>

| Area | AAPS 4 + AutoISF port | This mod |
|---|---|---|
| Start screen | Stock overview | Optional Calm home in four designs, off by default. The stock overview stays, one tap away as Full AAPS. |
| Home screen | Stock widgets | Adds the "AAPS kusi" glass widget. The stock widgets stay. |
| Lock screen | – | Text-only lock-screen widget |
| ⚠️ Phone insulin | Stock calculator and insulin dialog | Also Calm home's insulin sheet: AAPS's calculator live, quick amounts, a pen dose (record only), one confirm with AAPS's own lines and a hold, through the stock prepare and commit. |
| Watch | Stock faces and screens | Adds Halo, Glass and Orbit, the bolus ball and picker, and a confirm screen with effect, timing and warnings. The tile starts with Insulin, and the watch Treatment screen has no carbs page. |
| ⚠️ Loop timing | At interval 1, some readings are skipped around SMBs. At 2 to 4, the trigger counts the SMB interval without the gate's 6 s tolerance. | Every reading at interval 1. At 2 to 4, the trigger uses the gate's 6 s tolerance. 5 to 10 unchanged. |
| Loop health | – | Loop-not-running alarm. The watch shows the real loop run time. |
| ⚠️ Database cleanup | Can delete a profile, running mode or temp target that is still in force. Fixed 186 days. | Records still in force are kept. Retention can be set from 16 to 186 days. |
| ⚠️ AutoISF inputs | Watch steps count even when the watch is not worn. An undefined automation state stops the APS run. | Not-worn and start-up guards for watch steps. An undefined state is logged and skipped. |
| ⚠️ Fixes | 4.0.0 | Plus 17 upstream commits from AndroidAPS `dev` (15 fixes for crashes, lost data, the queue and Nightscout sync, and 2 test fixes), and the Omnipod DASH 16.15 U bolus fix |
| ⚠️ Battery | NSClient keeps the CPU awake for the whole service life | Wake lock only around socket work. Fewer flash writes from UKF and on the watch. |
| Logs | Tokens can appear in log files | Nightscout tokens masked in the HTTP log; the settings export no longer logs secret values. 7 days / 500 MB of logs. Logs still hold health data: share them only privately. |
| ⚠️ Nightscout | Carbs of 12 g and more go up as "Meal Bolus", like their bolus; with the same millisecond Nightscout keeps only one of the two | Carbs go up as "Carb Correction", so they never replace the record of their bolus. The AAPS database always had both. |

</details>

<details>
<summary><b>Coming from AutoISF 3.2.1 on AAPS 3.4</b> ⚠️</summary>
<br>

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
- The home widget's tint and quick-bolus amounts: the new "AAPS kusi" widget starts with them (the
  quick bolus itself stays off).
- The overview graph setup and the overview buttons, carried over once.
- The loop on every reading (loop interval default 1).
- versionCode 1600, so Android refuses to put an older 3.4 APK over the migrated data.

</details>

All changes, grouped by area, with their status: **[KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md)**.

---

## What if? Replay your own loops with other AutoISF settings

<img src="kusi/whatif/docs/img/report-selftest.webp" width="100%"
     alt="Excerpt of a What-If AutoISF report in the dark theme, made from the tool's synthetic self-test data: 128 fabricated loops on 31 December 2025 and 1 January 2026. At the top the period, the time zone, the two synthetic export ids, the engine build and the two synthetic phone builds, then the open-loop notice: each loop is recomputed on the inputs the phone recorded, it shows how that decision would change, not how BG would have developed. Below, the control gate for the 4.0 rows, PASS: 64 rows, OK 64, RACE_GS 0, RACE_TT 0, ENGINE 0, SKIPPED 0, and every gated column (units, rate, duration, insulinReq, eventualBG, variable_sens, sensitivityRatio, carbsReq, carbsReqWithin, the AutoISF factors, iobTH, smbOn, loop power level, SMB ratio) agrees in 100 % of the rows. At the bottom the variants table with eight sample variants, for example smb-ratio-max-x1.5 changes the SMB in 12 loops, 44.55 to 45.25 U, and even-odd-off changes the loop power level in 18">

<p align="center"><sub>An excerpt of the report from the tool's synthetic self-test (<code>whatif selftest</code>),
not from real data. The 3.4 rows' gate and the charts per variant are left out.</sub></p>

"What would my loop have done last week with autoISF_max 20 % lower at night?" **What-If AutoISF**
answers that from your own phone's records, without touching the loop. It is a command-line tool for
the computer (macOS or Linux, Java 21), in [`kusi/whatif`](kusi/whatif/README.md).

- **The phone's real AutoISF code.** It runs the classes the app runs: the AutoISF pre-step of
  `OpenAPSAutoISFPlugin` (`autoISF()`, the SMB switch and the SMB ratio) and
  `DetermineBasalAutoISF.determine_basal()`, built for the desktop from the same source. Only about 25
  lines of glue between them are copied, and a test compares the copy with the real `invoke()` on
  every field.
- **A replay, not a simulation.** The phone stores one row per loop: glucose status, temp basal, IOB,
  profile, autosens, meal data and its own decision. The tool computes each of these loops again with
  other settings. It shows how that one decision would change; it does not predict how BG would have
  gone afterwards. Later loops still see the phone's real IOB and BG.
- **Control gate first.** Before any variant, every loop is replayed unchanged and compared with what
  the phone decided, column by column. Only loops that pass enter the results; if the gate fails, no
  variant results are written. A few loops differ because autoISF() reads the temp target and the
  glucose status a moment after the inputs were stored. Such a loop counts as a race only when the
  phone's record shows it and a replay with that other state reproduces the phone; otherwise it is a
  failure.
- **Variants in a YAML file.** Set a value or scale it, for every loop or in windows: time of day,
  weekdays, dates, with or without a temp target. The tool checks every name, value and window, refuses
  settings it cannot replay (DIA or insulin change the stored IOB), and marks the few loops where a
  result is approximate.
- **CSV files and an offline HTML report.** Four CSV files (per loop, per variant and loop, per variant,
  per day) and one report file that needs no internet: no fonts, scripts or images from the web. Both
  stay in a private folder on your computer.
- **Not part of the apps, no dosing code changed.** The tool never doses and never talks to a pump,
  a phone or Nightscout. A build guard stops any app module from depending on it, and it uses the
  dosing code exactly as it is; a Gradle check confirms that each phone build it accepts has the same
  dosing code.

```yaml
version: 1
variants:
  night-max-x0.8:
    note: autoISF_max 20 % lower at night
    scale: { autoISF_max: 0.8 }
    when: { time: "22:00-06:00" }
```

On my own export (about 23,000 loops from the 3.4 build and the first 4.0 builds), the control gate
passes. Every 4.0 loop is reproduced in every column the gate checks, except 7 races (0.2 %), each
confirmed by a replay; no loop differs without an explanation. The 3.4 loops pass on the AutoISF
pre-step. With autoISF_max 20 % lower, the algorithm's SMB requests, summed over all loops, would have
been about a third lower. Counts and percentages only:
[kusi/whatif/docs/M1B_RESULTS.md](kusi/whatif/docs/M1B_RESULTS.md).

**Getting the database today ⚠️.** AAPS has no menu item that exports its database yet; an "Export
database copy" action that does not touch dosing is planned. Until then the copy needs a debuggable
build of exactly the installed version (same commit, same signing key, same versionCode), installed
over the running app at a quiet moment: no bolus running, the last loop finished, the pump queue
empty. `adb run-as` then copies `androidaps.db` with its `-wal` and `-shm` files, and the original APK
goes back right away, because while the debuggable build is installed anyone with adb can read the
pod keys. Afterwards check that the loop runs and IOB looks right. Copy only those three files and keep
them outside every repository: they are your health data. Step by step:
[From the phone to a report](kusi/whatif/README.md#from-the-phone-to-a-report).

The tool is at milestone 1: replay of database exports. Nightscout as a source, and rebuilding IOB and
COB so that settings like DIA can change, come later.

---

## Status

- **Public, not released.** The repository is public, but there is no release, no APK and no tag. The
  version name is still the port's `4.0.0-aisf3.2.1`, and the versionCode is 1600. The planned public
  scheme is `4.0.0-aisf3.2.1-kusi.<n>`.
- **Tested with:** Omnipod DASH; FreeStyle Libre 3 through Juggluco (1-minute readings); a Samsung
  phone with One UI and Good Lock LockStar; a Samsung Galaxy Watch (3.4 line) and a Wear OS 4
  emulator (4.x faces). Nothing else has been tried.
- **The 4.x line is new.** It replaces the 3.4 line on the maintainer's own setup from late November
  2026. Nobody else has run it yet. Calm home came at the end of November 2026 and has run only on the
  maintainer's phone.
- **Build 1611** brings Calm home 1610 (small facts that light up, swipe a warning away, no Insulin lock in
  a low), the insulin flow, one low rule on every screen, the lock widget's loop age and the Nightscout carbs fix,
  as a matched phone and watch pair. What each build brought: [KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md#builds).
- **Still in progress** (on a branch, not merged): one dosing-relevant change ⚠️: running the loop
  right after the IOB/COB step. [KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md#in-flight) lists it.
- **Developed with AI assistance** (Claude). Changes to this mod's own dosing code, limits and loop
  timing are separate `DOSING:` commits with a written review and tests, merged only on the
  maintainer's decision. The Objectives switch, the history retention setting and the insulin-first
  watch input were decided by the maintainer without a dosing review; they are recorded in
  [KUSI_PATCHES.md](docs/kusi/KUSI_PATCHES.md). The upstream fixes keep their upstream authors
  ([KUSI_BACKPORTS.md](docs/kusi/KUSI_BACKPORTS.md)).

<details>
<summary><b>Known limitations</b></summary>
<br>

- With Omnipod DASH, for 3 hours after a daylight-saving change, AAPS 4.0.0 refuses manual boluses
  and temp basals from the phone. Upstream's automatic DASH time handling (PR #5506) is not in this
  build.
- The faces are classic Wear OS watch faces. A Wear OS 5 emulator image did not accept them, so newer
  watches may not.
- The lock-screen widget is made for Samsung Good Lock LockStar. Other lock screens are untested.
- Calm home is fitted and checked for one phone (384 dp wide, 745 to 776 dp tall) and at 360 dp width.
  Other screen sizes are untested.
- The home-widget quick bolus has not been tested on a device; it is compiled in and stays off.
- The texts this mod adds exist in English and German only. Other languages fall back to English.
- The NSClient wake-lock change can delay the 1 s SMB-fallback temp basal to the next wake-up. While
  CGM readings arrive, that is at most about one reading later.
- This mod does not make the port identical to AutoISF 3.2.1. The remaining differences are measured
  and listed in [KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md#measured-not-changed).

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

- [KUSI_CHANGES.md](docs/kusi/KUSI_CHANGES.md): what this mod changes, by area, with ⚠️ and status
- [docs/kusi/UX_IMPROVEMENTS.md](docs/kusi/UX_IMPROVEMENTS.md): every UI and UX change on one page, by surface
  (Calm home, widgets, watch, phone screens, accessibility, safety), with defaults, switches and pictures
- [docs/kusi/CI.md](docs/kusi/CI.md): what Kusi CI checks on every push, and why it publishes no APK
- [docs/kusi/my-setup.md](docs/kusi/my-setup.md): my own setup on one page: devices, loop and AutoISF
  values, automations and maintenance (one person's setup, not a recommendation)
- [docs/kusi/calm-home/DESIGN_AND_PLAN.md](docs/kusi/calm-home/DESIGN_AND_PLAN.md): Calm home's
  design and build plan: the layout, every state, what is hidden and what never is, the four designs
- [docs/kusi/design-record.md](docs/kusi/design-record.md): the design record behind "How it is
  designed" (research, judges, simulated testers, render audits)
- [docs/kusi/calm-home/insulin-flow](docs/kusi/calm-home/insulin-flow/README.md): Calm home's
  insulin flow: every screen and every UI/UX change, before and after, with the reason
- [docs/kusi/insulin-flow/DESIGN_AND_PLAN.md](docs/kusi/insulin-flow/DESIGN_AND_PLAN.md): the insulin flow's
  design and build record (the brief, how the design was chosen, every rule, the owner's decisions, the reviews),
  with [every render](docs/kusi/insulin-flow/renders/INDEX.md)
- [docs/kusi/lock-widget/renders/INDEX.md](docs/kusi/lock-widget/renders/INDEX.md): the lock widget's loop age
  (6 and 15 minutes) and German small slots, before and after
- [docs/kusi/showcase/README.md](docs/kusi/showcase/README.md): how the images on this page are
  rendered, and the synthetic data they use
- [kusi/whatif/README.md](kusi/whatif/README.md): What-If AutoISF, a desktop tool that replays recorded
  loops through the phone's own AutoISF code and shows how other settings would change each decision (replay
  only, not part of the apps); results on a real export, counts only:
  [kusi/whatif/docs/M1B_RESULTS.md](kusi/whatif/docs/M1B_RESULTS.md)
- [docs/README_AAPS4_AUTOISF.md](docs/README_AAPS4_AUTOISF.md): the README of the base port
  (features, branches, guide)
- [CHANGELOG-autoISF.md](CHANGELOG-autoISF.md): the base port's changelog (German)
- Engineering records: [KUSI_PATCHES.md](docs/kusi/KUSI_PATCHES.md) (every core touch and its test),
  [KUSI_BACKPORTS.md](docs/kusi/KUSI_BACKPORTS.md) (every upstream fix considered), the
  [dosing reviews](docs/kusi/reviews/README.md) (the latest: [round 9](docs/kusi/reviews/DOSING_REVIEW_R9_r16_integration.md), build 1611) and
  [REPLAY_RESULTS.md](docs/kusi/REPLAY_RESULTS.md) (the port measured against AutoISF 3.2.1)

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
