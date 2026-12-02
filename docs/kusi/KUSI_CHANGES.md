# What this mod changes

This page lists what this mod adds to, or changes in, its base: the AAPS 4.0.0 + AutoISF 3.2.1
community port by bjr ([blaqone/AAPS-autoISF](https://github.com/blaqone/AAPS-autoISF), branch
`aaps4-autoisf`, commit `592410f984`). It is grouped by area and written for users. The maintainer's
ledgers have the file-level detail: [KUSI_PATCHES.md](KUSI_PATCHES.md) lists every core touch,
[KUSI_BACKPORTS.md](KUSI_BACKPORTS.md) every upstream fix that was considered, and the
[dosing reviews](reviews/README.md) the review of each dosing change.

Everything the port itself added (AutoISF 3.2.1 on AAPS 4, the loop interval setting, UKF on 1-minute
data, the CGM slope/offset correction, scenes and automations for AutoISF, the AutoISF chip, the SMB
triangle, the basal chip as a number) is bjr's work. It is described in
[docs/README_AAPS4_AUTOISF.md](../README_AAPS4_AUTOISF.md) and
[CHANGELOG-autoISF.md](../../CHANGELOG-autoISF.md).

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
| Every surface | One age and loop colour rule; "IE" and the decimal comma in German, the watch too; the widget's screens in the phone's language | | 4.x (1616: in flight) |
| Widget bolus | Wizard pill on (a low warns, it does not lock); quick-bolus pills compiled in, switched off | ⚠️ | 4.x |
| Calm home actions | Target and pause only through the stock AAPS dialogs and confirms; Insulin through the stock dialogs or the phone insulin flow | ⚠️ | 4.x |
| Phone insulin flow | Calm home's insulin sheet (from build 1611): the stock calculator live, quick amounts, pen dose (record only), one confirm with AAPS's own lines and a hold, through the stock prepare and commit; from build 1614 a calm first sheet (Kohlenhydrate \| Insulin), the keypad one setting away; from the 1615 candidate a faster bar, the first tab and start values as settings | ⚠️ | 4.x (1614, 1615: in flight) |
| Loop timing | Loop on every 1-minute reading; SMB interval tolerance in the trigger at intervals 2 to 4; loop interval default 1 | ⚠️ | 4.x |
| Loop health | Loop-not-running alarm | | 4.x |
| History | Cleanup keeps records still in force; retention setting | ⚠️ | 4.x |
| AutoISF inputs | SMB delivery ratio 0.2; exercise target unit and range; watch-step guards; SMB-minutes limit 600; automation states fail safe | ⚠️ | 4.x |
| Update from 3.4 | Libre correction, history days, face and widget names, widget tint and amounts, graph setup, overview buttons, versionCode 1600 | ⚠️ | 4.x |
| Upstream fixes | 17 upstream commits from AndroidAPS `dev`; DASH 16.15 U bolus | ⚠️ | 4.x |
| Battery | NSClient wake lock, UKF save rate, phone sensors, xDrip status line, watch | ⚠️ | 4.x |
| Logs | Token masking, log file fallback, 7 days / 500 MB, AUTOISF log tag | | 4.x |
| Nightscout | Carbs uploaded as "Carb Correction", so they cannot replace the record of their bolus | ⚠️ | 4.x |
| Overview | Zero-temp rate shown; unknown SMB state not drawn as allowed | | 4.x |
| Objectives | Switched off in this build | ⚠️ | 4.x |
| Tooling | Side-by-side virtual-pump test app; replay harness against AutoISF 3.2.1; render harnesses; What-If AutoISF, a desktop replay tool | | 4.x |
| Database copy | "Export database copy": a checked single-file copy of the AAPS database in AAPS/exports, for What-If; warns first, keeps 2 copies | | 4.x (1616: in flight) |

What each build brought: [Builds](#builds). The latest is build 1613; build 1614 (built as a signed pair) is on the
maintainer's phone for testing; build 1615 is a candidate on top of it (built as a signed pair, not installed); build
1616 is a candidate on top of 1615 (the Database copy and the surfaces package; built as a signed pair, not
installed); build 1617 is a candidate on top of 1616 (1616 plus the one `DOSING:` fix for the eCarbs of a failed
bolus, to be installed alone; built as a signed pair, not installed).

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
- **Four designs** (Calm home → Design): Family (a lit number on black, the default), Halo (the Halo watch face's ring
  open at the bottom, with the in-range band and a value arc; solid pills on pure black), Glass (two frosted glasses
  on a soft aurora, one for the number and one for the curve, from build 1612; frosted tiles) and Orbit (the Orbit
  watch face with its satellites: one ring with the number, its change and age, and the 3-hour curve inside; four
  balls on the ring for carbs, basal (what the pump delivers now), active insulin over Insulin and the target over
  Target, violet "TT" while a temp target runs; a foot line "IOB 1,25 U · Last bolus …" above Insulin; outline pills).
  A design owns only the look: the background, the shape around the number, the curve's style and the material of the
  buttons and chips. The state, the alarms, the banner, the rows, the place and action of every control, the sheets
  and the safety colours are shared (Orbit's balls are extra taps onto the same paths; its foot line and captions say
  IOB). A change shows at once, without a restart.
- **Lows in every design:** an outlined tile for LOW and a filled block for URGENT LOW in Family and Glass (in Glass
  the glucose glass itself takes that form); in Halo and Orbit the ring closes for LOW (Orbit's balls turn into quiet
  wells; no ball ever takes a safety colour). For URGENT LOW Halo's ring fills, and Orbit always shows Family's block
  with its balls in a row. Where a ring would draw the number smaller than Family's (an URGENT banner on a small
  screen), Family's tile or block takes its place at Family's size.
- **Build 1609** (from the maintainer's phone, display only): Orbit with satellites, like the watch (above); Full
  AAPS, More, the notes chip and the status row measure their labels in the app's own text style, so the phone's font
  no longer cuts "Full AAPS"; Halo's arrow sits further under the digits; the bottom pills are 32 dp, with 12 dp of
  air under Insulin and Target and 4 dp over the screen's edge; the curve's full-size test is in pixels, so no empty
  band is left above a card. It adds no setting and no core hook.
- **Facts compact** (Calm home 1610, in build 1611, display only): the facts are two quiet pills, "1,25 U active"
  above Insulin (with active carbs from 5 g; Orbit "IOB 1,25 U") and the target or a running temp target above
  Target. A tap lights the pill and grows its card over the screen, not a dialog: the last bolus, the split, active
  carbs and their trace, or the temp target's source, end and the target after it. It never covers the status row,
  the banner, the number, its loop line or the buttons (`FactsRoom`), folds on a second tap, Back, a touch elsewhere,
  after 8 s or when a safety state starts, and is not saved. The freed height goes to the curve. The stock IOB dialog
  stays in Full AAPS. [Design §11.18](calm-home/DESIGN_AND_PLAN.md#1118-facts-compact-30-nov-2026-quiet-pills-that-light-up-on-tap).
- **Glass with two glasses** (owner, 1 Dec 2026; build 1612, display only): Glass no longer has one read card
  around the number, the loop line and the curve, but two frosted glasses in one column, gutter to gutter. The
  **glucose glass** hugs the number with its round trend chip and its words, the delta with its unit and the age
  ("+0,1 mmol/L · 1 min"), and the loop line when it shows under the number; under an URGENT banner it goes compact.
  Its form follows the alarm, never its colour alone: darker with a red edge for LOW, filled deep red for URGENT LOW,
  a dashed grey edge for an old value or no data. The **curve glass** takes the rest of the middle: the curve, and
  under it a scale row with the range chip ("3 h", lit for a moment after a double tap) and the full clock hours.
  With too little room the scale row goes first, and only then the curve gives way to the summary line. While a facts
  card is open the scale row steps back. The extra height of a taller screen goes to the glucose glass first, then to
  some air above it, then to the curve (`GlassRules`). The glasses use a darker frost (`Frost.pane`), so the text
  keeps its contrast over the brightest aurora; the tiles keep their frost. Family, Halo and Orbit render
  byte-identical. [Design §11.25](calm-home/DESIGN_AND_PLAN.md#1125-glass-two-glasses-owner-1-dec-2026),
  [Glass renders](calm-home/renders/redesign/B/INDEX.md).
- **Pill columns** (owner, 2 Dec 2026; build 1615, display only): each pill sits on its column's outer
  edge, the edge it shares with its button and the bottom row's chip (`pillAlignment`). The active-insulin pill,
  Insulin and Full AAPS share the left edge; the target pill (a running TT, a modified profile or the quiet target),
  Target and More share the right edge, in all four designs and mirrored in RTL. Until then Family and Glass put the
  right pill at its column's start and Halo and Orbit centred both pills. The open TT or profile card's own lit pill
  is mirrored (the fold chevron on the column's inner edge, the icon and words on the outer edge), so the words stay
  where the resting pill shows them when the card opens or folds. A card that floats above a row points its caret at
  its pill. [Design §11.26](calm-home/DESIGN_AND_PLAN.md#1126-pill-columns-owner-2-dec-2026-each-column-lines-up-on-its-outer-edge),
  [compare sheets](calm-home/renders/pill-columns/INDEX.md).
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
  never have this OK (a LOW row has its own, below). OK also clears AAPS's own "carbs required" notification with the stock call; the loop posts it
  again on its next run, and the notes chip leaves it out while the OK holds. The number stays unlit while AAPS asks
  for carbs. One pure rule (`CarbsAck`); the OK lives in memory only, so after a restart the row is back.
- **Swipe a warning away** (build 1611, display only): a row that needs no action can be swiped left or right or
  hidden with TalkBack's "Hide" (a low, Carbs needed, no glucose, frozen or doubled readings, the eat reminder, a
  pause, a super bolus, a disconnected pump, "In range 24 h"); a LOW row also has its own OK. A 6-second Undo strip
  holds the place, More lists what is hidden. The row comes back when it matters (`RowDismiss`): a LOW after 15
  minutes at most, sooner on a further fall of 9 mg/dL, an urgent low (also an old reading under 54 mg/dL), lost
  data or 5 g more carbs asked; carbs
  entered keep it hidden. **Not swipeable:** URGENT LOW (also as "Last reading was low" from an old reading under
  54 mg/dL, dosing review R9-2; owner decision 30 Nov 2026), the loop not running, the pump or pod not reached, a pod
  fault, a suspended pod, a running or finished bolus. The number, the light, the banner, AAPS's alarms and Insulin's
  low warning read the row before any dismissal. Memory
  only (`RowDismissStore`). The one effect beyond the screen is the carbs OK's, as before: a swipe on Carbs needed
  clears AAPS's carbs-required note once the Undo strip ended.
- **Settings:** Design; Insulin opens (Insulin sheet, the default from build 1611; Insulin menu, AAPS calculator or
  AAPS insulin dialog); Dark at night (22:00 to 07:00, on); AAPS forecast (off); In range 24 h (off); Remember Full
  AAPS (off); Sensor life (Calm home only). They are display settings of this screen: no loop, dialog, constraint or
  stock screen reads them.
- **Additive:** module `:kusi:calmhome`. The core gets the module include, one dependency line, a hook of 8 marked
  lines in the overview slot of `ComposeMainActivity` and 2 lines in the settings list (`AllPreferencesScreen`),
  all listed in [KUSI_PATCHES.md](KUSI_PATCHES.md). With the switch off, AAPS composes exactly the stock overview.
- **Tests:** unit tests for the state mapper, the light rule, the context-row ladder, the loop words, the carbs OK,
  the design styles (no design can change a safety colour), the Insulin availability (never looser than the widget's
  bolus locks) and Orbit's basal ball (`BasalNowTest`: the same order as the pump line); Robolectric tests for the
  host, the carbs OK, the bottom row, the sheets, fit and TalkBack, Orbit's ring and balls (`OrbitRingTest`,
  `OrbitDiscsTest`), Glass's two glasses (`GlassTest`; `GlassRules` in `MiddleRulesTest`), the labels with a wider
  font (`CalmWideFontTest`) and the pill columns' shared edges (`PillColumnsTest`); and renders of every design (`CalmRedesignRenderTest`) in English at 776 dp, on the S24
  at 747 dp in the app's text style, and in German at 745 dp and font size 1.3, each checked for cut text, fit, the
  safety texts and the light.
- Texts in English and German. Fitted and checked at 384 dp wide (745 to 776 dp tall) and at 360 dp.

See the [README](../../README.md#calm-home) and the
[design and build plan](calm-home/DESIGN_AND_PLAN.md).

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
- **States:** an old reading is greyed and smaller, without its arrow, and its age turns red; a low
  always takes over the widget, and the no-data states stay calm.
- **One age rule** (build 1616 candidate, display only): the age of a current reading turns amber from 6
  minutes (it stayed grey up to 11 before); an old reading's age (from 12) and "Keine Daten" are red (they were amber,
  "Keine Daten" red only after a low), the same table as Calm home, the lock widget and the watch
  ([one age and loop rule](#one-age-and-loop-rule-on-every-surface-build-1616-candidate)).
- **Read-only:** the ISF shown comes from the last loop result. The widget never asks for a fresh ISF,
  because that would run AutoISF.

See the [README](../../README.md#home-widget-aaps-kusi) for the widget, its parts and its states.

### Lock-screen widget (4.x)

Called "AAPS lock screen" in the widget list. It is made for Samsung Good Lock LockStar and sits under
the lock-screen clock.

- BG with a trend arrow, then age and IOB, then **one** extra line only when it matters: a loop
  problem, a temp target, an unusual basal or carbs. Size L adds the 24-hour time in range.
- **Loop age 6 / 15 min** (build 1611, display only): the loop line is amber ("Loop seit 6′") from 6 minutes
  and red ("Loop steht seit 15′") from 15, the rule Calm home and the watch faces already used; before it was
  15 / 30, from the 3.4 build. No data adds "Loop steht" from 15 minutes, and an old reading names the stalled loop.
- **German small slots** (build 1611, display only): a long pill word such as "KEINE DATEN" moves the items after
  it to the line below before anything is left out, so "seit gestern 23:39" stays at larger font sizes. LockStar's
  192 x 99 at font size 1.0 looks as before. Before and after:
  [docs/kusi/lock-widget/renders](lock-widget/renders/INDEX.md).
- Pills: LOW (an urgent low gets a doubled outline), OLD and NO DATA at every size; HIGH when the
  widget has room for it (sizes M and L).
- It picks a light or ink palette from the wallpaper colours and sets the scrim strength from the
  wallpaper brightness. Sizes S, M and L.
- **No buttons.** Any treatment still needs an unlocked phone. It never reads ISF, renders on its own
  thread and skips states that have not changed.
- It keeps the 3.4 component name, so a lock-screen widget placed on 3.4 survives the update.

See the [README](../../README.md#lock-screen-widget) for the states on dark and bright wallpapers.

### Watch faces AAPS Halo, AAPS Glass, AAPS Orbit (4.x)

<img src="img/watch-faces.webp" width="100%"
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
[README](../../README.md#watch-faces-halo-glass-and-orbit) for all states.

### Real loop run time on the watch (4.x)

The phone now also sends the time of its last loop run to the watch. This is a new field at the end of
the phone–watch message, so older apps simply ignore it. The faces age the loop with 6- and 15-minute
limits. Stock AAPS only sends the time of the last enacted temp basal, so a loop that runs without
changing anything looked stale on the wrist. An older phone app without the field still works: the
faces then fall back to the stock time with wider limits.

---

### One age and loop rule on every surface (build 1616 candidate)

Built and reviewed on the branch `kusi/4.0.0-surfaces` (dose-text review: fix first, fixed), part of the build 1616
candidate ([Build 1616](#build-1616-candidate)). Display only. Phone and watch go on as a matched pair.

- **One table** (`KusiAgeBands` in `:kusi:confirmcore`, the one pure module phone and watch share) for Calm home,
  the home widget, the lock-screen widget and Halo, Glass and Orbit. Glucose: current up to 5 minutes, its age amber
  from 6, old from 12 (no range colour, no arrow, the age or warning red), no data from 30. Loop: amber from 6, red
  from 15; unknown is grey. It is the rule the watch and the lock widget already had, the strictest one, so no surface
  shows an old value or a late loop later than before. What changes: the home widget's age turns amber from 6 minutes
  (grey up to 11 before) and red once old (amber before), its "Keine Daten" is red (amber unless the last value was
  low); Calm home's age reads amber from 6 to 11 minutes (grey before); the lock widget's "KEINE DATEN" is red in its
  smallest layout too, where the word does not fit as a pill (in German at LockStar's 192 x 99 dp; it was white
  there, red only as the solid pill of the larger layouts). The watch keeps its own step at 60 minutes (the number
  hidden as "---") and the wider loop limits for an older phone app (13 / 20 minutes).
- **The locks are not moved.** The widget's stale lock, the watch ball's freshness lock, the confirm warning and Calm
  home's "AAPS dialogs only" also start at 12 / 15 minutes; they keep their own constants, and tests hold them equal
  to the table, so a later change of the table cannot move a lock.
- **"IE" in German** on every kusi surface, as AAPS's own German: Calm home, both widgets (also "IE/h"), the watch
  faces (IOB, the bolus ball, Orbit's basal disc), the quick picker, the face settings and the watch confirm. With
  AAPS set to English the phone sends "Bolus: 0.50 U"; a German watch shows "Bolus: 0,50 IE". The stock watch
  screens say "IE" too: the wizard page's adjusted total, "Insulin [IE]" above the bolus, treatment and prime inputs,
  the loop status screen, the QuickWizard and BG graph tiles and the IOB complications (one character longer; a
  realistic IOB such as "-0.35IE" or "12.35IE" stays within the 7 characters of a short complication). The stock
  watch faces keep the stock German "E". On Calm home the longer "IE/h" makes the urgent low's loop line ("Loop hält
  Basal bei 0 IE/h · seit 02:38") take two lines at font size 1.3, so on a 745 dp screen the urgent low shows in the
  shared red alarm box ("SEHR TIEF") instead of the filled disc; nothing is cut.
- **The decimal comma on a German watch,** also in de-CH, whose own number format writes a point: the faces' BG,
  delta, IOB, basal and reservoir, the bolus ball and picker, the confirm screen with the phone's lines, the phone's
  prime/fill confirm, the temp target on the wizard page, and the stock bolus, treatment and prime inputs. The phone's
  kusi screens already write the comma in every language (in English too: "1,20 U", unchanged). Conservative: a point
  becomes a comma only between two digits, a text that already has a comma between digits is left alone, and nothing
  on the watch is parsed back, sent or dosed from these texts. Not converted: the loop status screen, the tiles and
  the stock complications keep their number format (a point in de-CH, the phone's format for what the phone sends),
  and the phone's other plain messages (TDD, status) are shown as sent, because their dates ("01.12.") must stay
  dates.
- **Known gap, test app only:** the home widget's quick-bolus confirmation (compiled in, switched off in the release)
  shows AAPS's own line in the AAPS language ("Bolus: 0.50 U") above the widget's lines in the phone's language
  ("Angefragt: 0,5 IE"). To be aligned before the quick bolus is ever switched on.
- **The home widget's screens in the phone's language:** its settings screen, the widget bolus confirmation and
  explanations, and the calculator pill's "not opened" and low-warning messages now speak the language of the widget
  (the phone's), not the AAPS language. The stock bolus wizard it opens stays in the AAPS language.

## 2. Bolus entry points

### Watch: bolus ball and quick picker ⚠️ (4.x)

- **Off by default.** It is never shown in always-on mode and never shown when Wear control is off on
  the phone.
- Two modes: **fixed amount** (a double tap asks for 0.5 or 1.0 U) and **picker** (a double tap opens
  a picker with 0.5 / 1.0 U, and 1.5 U behind its own switch).
- **Guards:** an 800 ms double-tap window and a 5 s cooldown. After the screen turns on, there is a
  1 s wake guard, and the picker locks input from its first frame. The ball is disabled when the phone
  is unreachable, the data or BG is old, max bolus has never been synced, or the amount is above max
  bolus. In the picker, every amount turns off while BG is falling fast.
- **A low warns, it does not lock** (owner decision 30 Nov 2026, the same rule as Calm home 1610). In a low,
  an urgent low or the sensor's LO the picker keeps its amounts and shows a red line instead of the hint:
  "Glukose tief: 3,6" / "Glukose sehr tief: 2,9" (EN "Glucose is low / very low"), and under it "Die Menge
  berücksichtigt das nicht" (a fixed amount does not count the low). A low that falls fast stays locked as
  falling fast, its pill "TIEF, fällt schnell – kein Bolus"; old data stays locked. The fixed-amount ball
  had no low lock. Weardata unchanged (the picker decides on the watch).
  [Dosing review](reviews/DOSING_REVIEW_R8_no_low_lock.md).
- **The watch only asks.** Both modes send only the stock bolus pre-check
  (`ActionBolusPreCheck(amount, 0)`). The phone checks it against its limits, and the stock
  confirmation follows. On 4.x that confirmation uses a bolus id that can be used only once. Nothing
  can be delivered from the watch alone.

### Watch: confirm screen with effect, timing and warnings (4.x)

<img src="img/watch-confirm.webp" width="240" align="right"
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

- The **calculator pill** opens the stock bolus wizard after app protection. It is locked by every
  quick-bolus lock except a low: in a fresh LOW or URGENT LOW (owner decision 30 Nov 2026, the same rule as
  Calm home 1610) it opens and warns: a red rim and glyph, TalkBack "Bolus calculator. Glucose is low: 3,4.", and a
  toast when the wizard opens, "Glucose is low: 3,4. The calculator counts it." An old low stays locked as old
  data. `WidgetLogic.bolusBlock` (the quick-bolus pills) keeps its LOW lock; the pills are off in the real build
  (below; owner, 30 Nov 2026: they stay off), so no insulin control is locked by a low. The lock-screen widget has no
  buttons, so a low changes nothing there. [Dosing review](reviews/DOSING_REVIEW_R8_no_low_lock.md).
- The **quick-bolus pills** (two per widget, 0.05 to 3.0 U) open a confirm screen that is not exported.
  That screen asks for app and bolus protection, applies constraints and shows a confirmation. At OK it
  checks every lock again on fresh data (low, old data, pump not ready or suspended, bolus running or
  recent, a 60 s time limit, changed amount) and delivers through the standard insulin path.
- On 4.x the quick bolus is compiled in, but **switched off** in the real build (build property
  `kusi.widget.quickBolus`). It is switched on only in the virtual-pump test app. The owner decided on
  30 Nov 2026 to keep it off; a dose from the widget goes through the calculator. On 3.4 it was on.

### Calm home: Insulin, Target and pause through the stock paths ⚠️ (4.x)

Calm home adds entry points, not dosing code.

- **Insulin** opens Calm home's insulin sheet (the default from build 1611, see the insulin flow below), the stock
  bolus wizard or the stock insulin dialog (setting "Insulin opens"), behind the AAPS bolus protection and with their
  own checks and confirm. Quick amounts exist only on the sheet and go through the stock insulin path. It is **not
  locked in a LOW or URGENT LOW** (owner, 30 Nov 2026, build 1610): a red warning shows instead, on every screen (the
  Insulin menu, and from build 1611 the insulin sheet with its quick amounts, Own amount and the pump confirm), and
  "Insulin opens = AAPS insulin dialog" goes through the Insulin menu with that warning first. It is locked, with its reason, during a
  running or very recent bolus, a pod fault, a suspended or disconnected pump and the other stock bolus locks; apart
  from the low it never allows what the widget's bolus locks block.
- **Target** presets go through the stock quick-launch temp-target path with exactly one stock confirm; a custom
  target and ending one through the stock temp-target dialog. A temp target is a loop input.
- **Pause loop 1 h** and **Disconnect pump** (in More) call the stock running-mode actions with the stock
  arguments and the stock confirm.
- **Stop** on a running bolus uses the stock cancel. It is the only pump command Calm home gives directly.
- **OK** on "Carbs needed" records nothing. Besides hiding the row, it clears AAPS's "carbs required" notification
  with the stock call that the loop itself uses when carbs are no longer needed.

<a name="insulin-flow"></a>

### Phone: Calm home insulin flow ⚠️ (4.x, from build 1611)

Built on `kusi/4.0.0-insulin-flow`: Calm home gets its own insulin flow, with one confirm that shows the amount
AAPS offers, a hold to confirm, quick amounts and pen doses. Dosing review:
[DOSING_REVIEW_R8_insulin_flow.md](reviews/DOSING_REVIEW_R8_insulin_flow.md) (ship for the pair build, no veto; **needs the
owner's go before install**). Every screen, every UI/UX
change (before, after, why) and the tests are on its own page:
[docs/kusi/calm-home/insulin-flow](calm-home/insulin-flow/README.md). The design record (brief, how the
design was chosen, every rule, the owner's decisions, the review against the mocks, open points) and all renders:
[docs/kusi/insulin-flow](insulin-flow/DESIGN_AND_PLAN.md).

Step 2, the sheet (inside `:kusi:calmhome`, no core touch):

- **Insulin opens the calculator itself** as one Calm sheet ("Nothing is given yet"): carbs on Calm's keypad, the
  stock calculator's answer live, quick amounts 0,5 and 1,0 IE, Own amount, Pen dose (record only), Carbs only (the
  stock dialog). A long press on Insulin still opens the stock calculator; "Insulin opens" defaults to the sheet, and
  the menu and both stock dialogs stay selectable.
- **One confirm:** the big number is AAPS's offer (equal to its BOLUS line), AAPS's lines verbatim, a limit in words,
  the watch's warning chips, and how long AAPS keeps the dose ready.
- **Hold to give:** a 0,8 s lockout, then about 1 s holding; a tap does nothing, it never re-arms, every exit drops
  the prepared dose at once. At the end of the hold every lock is checked again on fresh data; it can only refuse.
- **Pen dose above max bolus:** recorded with an amber line and a second hold up to the AAPS hard limit, refused above.
- **A low warns, it does not lock** (owner, 30 Nov 2026: "do not lock the insulin button when you're low"): a LOW,
  URGENT LOW, stale low or low fingerstick shows a red line on the sheet and on the confirm ("Treat the low first",
  and whether the amount counts the low); the dose still needs the confirm and the hold. Same rule and words as Calm
  home 1610; the widget's calculator pill and the watch's quick-bolus picker warn the same way (build 1611), only the
  widget's quick-bolus pills keep their LOW lock (they are off in the real build and stay off, owner 30 Nov 2026).
  The line says only what is true: "the calculator counted it" only when the glucose that went into the prepare was
  itself low, "calculated with 7,4 from before this low" when the low came after it, "this amount does not count it"
  for a fixed amount or a calculator without glucose; below the target the zero answer says "below your target: no
  insulin now" with AAPS's carbs figure.
- **Every other lock in words, live,** inside the sheet (it updates when the lock changes, and says when it is over);
  from 9 min a fingerstick first (old glucose is never used), and the fingerstick reaches the calculator exactly as
  typed.
- German uses AAPS's own "IE"; every amount uses Calm home's decimal comma, never split from its unit.
- **Panel polish (build 1611, display only; the [build panel](personas/insulin-flow.md#build-panel-30-nov-2026) is simulated personas (AI), not real people; not a clinical or usability study):** when the sheet opens in a low the quick row sits before the keypad, so
  the pills are on screen without scrolling (the place stays while the sheet is open, so a new reading moves no key,
  dosing review R9-3); while the quick amounts are off one cell in their place says why (the line under the
  "more below" chevron is gone, the row keeps its height); above max bolus the pen screen's amber card carries the ⌫;
  a quick amount's confirm says "The calculator says no insulin now." when the calculator answers 0 U.
- **The calm sheet** (build 1614 candidate, **in flight**: built as a signed pair, on the maintainer's phone for testing; dosing review
  [R10](reviews/DOSING_REVIEW_R10_calm_wizard.md): fix first, no veto, fixed in the review-fix commit, the
  re-check of R10-1 says ship): the sheet's first screen becomes one
  calm sheet with two tabs, **Kohlenhydrate | Insulin**: one number, its reasons, a value bar, "⌃ Mehr" and one button
  "… IE prüfen", which goes to the same confirm and hold. A tap on Insulin opens Kohlenhydrate, holding Insulin opens
  Insulin. Settings → Calm home → **Insulin: first screen** switches back to build 1613's keypad. See
  [Build 1614](#build-1614-candidate) and
  [the calm wizard spec §24](insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#24-wired-build-1614-candidate).
  Build 1615 (candidate, **in flight**: built as a signed pair, not installed) makes the bar faster (7 dp a step), adds the settings "Insulin sheet opens on"
  and the start values for carbs and insulin, and decides the sheet's open points: see
  [Build 1615](#build-1615-candidate) and
  [the calm wizard spec §25](insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#25-build-1615-candidate-faster-bar-first-tab-start-values).
- **Active insulin with the calculator's sign** (fix, build 1613, display only): the counted line under the answer
  showed the active insulin with a plus ("+4,50 carbs · +1,25 active · +0,76 glucose"), as if it added to the dose.
  AAPS's calculator (`BolusWizard`) keeps the bolus and basal IOB as the positive active insulin and subtracts them (it
  has done so since AAPS 3.3, the 3.4 line too); the sheet, its render double and its test values took them as
  negative. The line now says "−1,25 active", and the Why row names AAPS's active insulin ("bolus 0,90 U, basal
  0,35 U") with "−1,25" as its amount (it showed "bolus -0,90 U, basal -0,35 U" with "+1,25"). One function gives
  both (`InsulinFlowModel.activePart` / `whyActive`: −(bolus + basal), as the calculator counts it; a negative basal
  IOB from a low temp adds), and the parts shown add up to the calculator's total before its percentage and limits.
  The label writes a negative basal IOB with the same minus as every amount ("basal −0,45 U", not the hyphen), and an
  amount that rounds to 0 shows "+0,00", never "−0,00". The
  zero and "already covers" lines name the active insulin itself and keep the home's positive IOB. The number offered,
  the confirm, the hold, the locks, the warnings and the low rule are unchanged: the amount is still the calculator's
  `insulinAfterConstraints`. The render double (`RenderInsulinBackend`) and the test values now count as AAPS 4 does
  (positive IOB, subtracted; the percentage on the suggestions only, never on the active insulin or the correction,
  AAPS #2561); the renders came out the same, because the old double's minus and the sheet's missing one cancelled.
  Tests: `ActiveInsulinSignTest` drives the real `BolusWizard` (it failed on the old code with "+1,25"), and
  `InsulinFlowUiTest` checks "−1,25 aktiv" and the Why row in German, also with a negative basal IOB ("Basal −0,45
  IE", "+0,25"). The watch, the widgets and the confirm screens
  read AAPS's IOB directly or show the stock watch page, which already counts it positive: nothing else on a screen
  had this sign (only the watch's debug-only data injector, now positive too).

The first step changed nothing on screen and nothing that is given:

- **AAPS states its offer.** The prepare that the stock wizard, the insulin dialog, the watch and the widget already
  use now also says, for display only, the amount it will give, the amount asked for before a limit, the carbs and
  whether it is only a pen record. A client phone gets the same values from the master; an older master sends none,
  and an older client ignores them. Tests pin every value the stock dialogs, the watch and the widget see to what it
  was before, and show that the stated amount is the BOLUS line and the dose given.
- **One wizard path.** The stock bolus wizard's "deliver" is split into its steps (inputs, prepare, commit, discard)
  without a change, so Calm home will send exactly what the stock wizard sends.
- **The watch's warnings, shared.** The watch's confirm warnings and thresholds (low, falling, old data, no BG,
  recent bolus, near max, limited) moved unchanged into a module that phone and watch both use.
- **Matched pair:** install phone and watch from the same build, as before.

Core hooks (each marked `// KUSI: insulin flow`; file-level detail in [KUSI_PATCHES.md](KUSI_PATCHES.md), track
insulin-flow):

| | Where | What |
|---|---|---|
| H1 | `ActionProgress.Prepared` | 4 display fields, null by default: `offeredInsulin`, `requestedInsulin`, `offeredCarbs`, `recordOnly` |
| H2 | `MasterActionExecutor.PrepareResult.Preview` | the same 4 fields |
| H3 | `MasterActionExecutorImpl.prepareWizard` / `prepareBatch` | set them from values already computed |
| H4 | `RoleBranch.prepare` | copies them on a master |
| H5 | `BolusPreview` (Nightscout client control) | the same 4 fields on the wire, only when set |
| H6 | `ClientControlReceiver` (wizard and batch prepare) | sends them to a client |
| H7 | `ClientControlRoundTrip.payloadToPrepared` | a client reads them |
| H8 | `WizardDialogViewModel.deliverManualWizard` | split into `wizardInputs`, `prepareManualWizard`, `commitManualWizard`, `discardManualWizard` |
| | `settings.gradle`, `wear/build.gradle.kts` | the new module `:kusi:confirmcore`, used by the watch |
| | (test isolation) | test code only: on its branch `TestRoot.kt` made the graph tests' settings store a subclass mock; in build 1611 the kusi graph tests use `app/src/test/.../kusi/KusiTestGraph.kt` instead (CI fix of build 1609), so `TestRoot.kt` is stock again |
| | `.github/workflows/kusi-ci.yml` | kusi-loop shard runs `:kusi:confirmcore:jvmTest` and `:kusi:calmhome:testDebugUnitTest` |

New and changed kusi modules: `:kusi:confirmcore` (new: `KusiConfirmDetails`, `KusiConfirmWarning`,
`KusiConfirmBuilder`, moved unchanged from `:wear`), `:kusi:calmhome` (the flow: `model/insulin/`, `ui/insulin/`,
`host/InsulinFlowDeps.kt`, `strings_calm_insulin.xml`, thin marked changes in `CalmActions`, `CalmHomeKeys`,
`CalmHome`, `CalmHomeScreen`, `ThumbButtons`, `CalmHomeHost`, `CalmHomePlugin`, `CalmHomeState`, `CalmStateMapper`,
`strings_calm_home.xml`; the 1610 low change in `InsulinAvailability`, `InWindowSheet`, `InsulinSheets`),
`:kusi:widgets` (`WidgetLogic.bolusBlocks` added, `bolusBlock` unchanged). "Insulin opens" gains the sheet as its
default choice; no new setting key.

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
[Defaults that differ](HOW_IT_IS_BUILT.md#defaults-that-differ).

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

<a name="ecarbs-failed-bolus"></a>

### The eCarbs of a failed bolus are not stored (build 1617 candidate) ⚠️

Upstream's fix `646ed8b55b` (#5491) by Milos Kozak, ported on branch `kusi/4.0.0-p8-ecarbs-failed-bolus` and
cherry-picked unchanged into [build 1617](#build-1617-candidate) (candidate, branch `kusi/4.0.0-r22`); dosing review:
ship, no veto ([DOSING_REVIEW_P8_UP05-U1.md](reviews/DOSING_REVIEW_P8_UP05-U1.md)).

With the cake or pizza carb type (Calm home's insulin sheet, the phone wizard, the watch wizard, a client's wizard)
or a QuickWizard with eCarbs, a meal is split into carbs now and eCarbs later: pizza, 100 g, is 80 g now and 35 g from
+60 min over 3 h. The carbs were stored only once the bolus had succeeded, the eCarbs at once. When the bolus then
failed, was refused, was dropped from the pump queue or was replaced by a newer one, the eCarbs stayed as future
carbs without their insulin: the loop counted them as COB and dosed for them, and entering the meal again counted
them twice.

Now the eCarbs are stored exactly when the carbs of the same meal are: after the bolus succeeded (a bolus you stop
part-way included, as for the carbs), or at once when there is no insulin. The stored rows and the user entry log
are the same as before. Carbs-only and record-only entries are unchanged. The dose itself is not changed.

After a failed or uncertain bolus alarm (on DASH "bolus delivery status uncertain"), enter the whole meal again,
including its eCarbs part: neither the carbs nor the eCarbs of that meal are stored any more (dosing review P8U1-2).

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

<a name="nightscout-carbs"></a>

## 13. Nightscout: carbs uploaded as "Carb Correction" ⚠️ (4.x, from build 1611)

AAPS uploads a bolus to Nightscout as "Meal Bolus" (an SMB as "Correction Bolus"). Upstream uploaded carbs
of 12 g and more as "Meal Bolus" too. Nightscout v3 takes two treatments with the same time and the same
event type for one document, and the second upload replaces the first. So when a bolus and its carbs had
the same millisecond, the carbs replaced the insulin record in Nightscout. The AAPS database always had
both, and the loop was not affected.

When it happened: a dose that is only recorded together with carbs (a pen dose, or the treatment dialog
while no pod is running or the running mode allows no bolus), and every bolus with carbs on the virtual
pump. With Omnipod DASH a normal bolus
is stamped when its pod command starts, after its carbs, so it was not seen there. Everything that reads
treatments from Nightscout (followers, AAPSClient, reports) was missing that insulin.

What changes:

- Carbs are always uploaded as "Carb Correction", whatever the amount, so a carbs document never has the
  event type of a bolus. Hook `// KUSI: ns-bolus` in `CA.toNSCarbs()`
  (`plugins/sync/.../nsclientV3/extensions/CarbsExtension.kt`).
- An update of carbs that are already in Nightscout no longer states the event type. Nightscout refuses an
  update that changes it (400), and the sync moves on, so the edit of carbs that 3.4 or an earlier 4.x build
  uploaded as "Meal Bolus" would never arrive. Hook `// KUSI: ns-bolus` in
  `NSAndroidClientImpl.updateTreatment` (`core/nssdk`).

What stays: the bolus upload, the carbs amount, time and duration, everything stored in the app, every
dose. Carbs of 12 g and more entered from now on are listed as "Carb Correction" in Nightscout; older ones
keep their label. Reading from Nightscout goes by content (insulin or carbs), not by label. The xDrip
broadcast keeps the upstream label.

Left as it is: two carbs entries in the same millisecond (meal carbs plus eCarbs with delay 0 and carb time
0) now share their label, and Nightscout keeps one of them. That loses carbs in Nightscout, never insulin,
and not in the app. Doses that collided before this change keep a single Nightscout record for their two
app records; the missing insulin is not uploaded again.

Review: [DOSING_REVIEW_R6.md](reviews/DOSING_REVIEW_R6.md) (the change) and
[DOSING_REVIEW_R8_ns_carbs.md](reviews/DOSING_REVIEW_R8_ns_carbs.md) (the port onto 4.x). Tests:
`KusiBolusCarbsNsCollisionTest` and `KusiRecordOnlyCarbsNsTest` (`:plugins:sync`),
`KusiCarbsUpdateEventTypeTest` (`:core:nssdk`).

---

## 14. Tooling and tests (4.x)

- **"AAPS 4 Test"**: a separate package (`info.nightscout.androidaps.kusi4test`) built from the same
  code through an init script, with no core file edited. It allows only the virtual pump; any other
  pump stops it from starting. NSClient, SMS, Tidepool, xDrip, Garmin, Wear, cloud export and Firebase
  are forced off. An import drops the pump selection, pod state and secrets. It writes only to a
  folder with "test" in its name, has its own log folder, shows a permanent "TEST - virtual pump"
  notification and marks its widgets TEST. With it, a new build can run closed loop on real CGM
  readings next to the real AAPS, with no path to a pump, Nightscout or the cloud. See
  [kusi/testapp/README.md](../../kusi/testapp/README.md).
- **What-If AutoISF** (`:kusi:whatif`, desktop tool): runs the phone's own AutoISF pre-step and
  `determine_basal` (the jvm build of `:plugins:aps`) on loops from a phone database export. A control gate
  first replays every loop unchanged and compares it with what the phone decided; a loop that differs
  counts as a race (a temp target or glucose status change during the loop) only when the phone's record
  shows it and a replay with that state reproduces the phone. Then the variants of a strict YAML file
  (settings with time, day, date and temp target windows) show how each decision would change. Output:
  four CSV files and one self-contained HTML report in a private folder. Replay only: no dosing code
  changed, not part of the phone or watch app (a build guard enforces it). The database export
  still needs a short debuggable swap of the installed build until the Database copy below ships. See
  [kusi/whatif/README.md](../../kusi/whatif/README.md) and the results on a real export (counts only):
  [kusi/whatif/docs/M1B_RESULTS.md](../../kusi/whatif/docs/M1B_RESULTS.md).
- **Database copy** (`:kusi:dbexport`, build 1616 candidate; built and reviewed on `kusi/4.0.0-db-export`):
  "Export database copy" in Configuration → General → Database copy and in Calm home's More. It writes one checked
  copy of the database (SQLite `VACUUM INTO`) as `AAPS/exports/androidaps-<date>.db`, What-If's input without the
  debuggable swap. It
  reads over its own read-only connection and only in WAL mode, so the loop's writes go on. It refuses while
  Room's schema differs from this build's, during the startup VACUUM, during a bolus and when space is low. It
  checks the copy (integrity, schema, a single file without WAL), reads the saved file back, keeps the newest 2
  copies and shows the What-If id. A warning comes first: the copy holds your health data and the pump and sensor
  serials, but no passwords, Nightscout login or pod keys, and it is not encrypted. Nothing is uploaded or shared. A
  part file that a stop of AAPS left during a save is deleted when the screen opens, and an error inside the export
  never ends the app. See
  [kusi/dbexport/README.md](../../kusi/dbexport/README.md) and
  [PRIVACY_REVIEW_DB_EXPORT.md](reviews/PRIVACY_REVIEW_DB_EXPORT.md).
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
  timing are `DOSING:` commits with a written review and tests. The Objectives switch and the
  insulin-first watch input were decided by the maintainer without a dosing review and are recorded in
  `KUSI_PATCHES.md`; the history retention setting is reviewed in
  [DOSING_REVIEW_R3.md](reviews/DOSING_REVIEW_R3.md), section (3). A rebase onto a newer port or AAPS release stays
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
- **Widget quick bolus** on 4.x has not been tested on a device; it is off and stays off (owner, 30 Nov 2026).
- **Language:** the texts this mod adds exist in English and German only; other languages fall back
  to English. This mod adds German for the stock AAPS 4 watch strings that the port had none for.
- **DASH and daylight saving:** see section 8.
- **NSClient wake lock:** see section 9.
- **Version check off:** inherited from the port. There is no notice when a newer build exists.

---

## Builds

The 4.x builds that go onto the maintainer's phone and watch, newest first. Each one is a matched phone and watch pair
with one versionCode. The sections above describe what this branch has now.

### Build 1617 (candidate)

**In flight:** on the branch `kusi/4.0.0-r22`, on top of 1616 (`kusi/4.0.0-r21`, `2da74b127d`). Built as a signed
phone and watch pair at versionCode 1617 (from `8b92cabe4e`, the commit "Docs: build 1617 candidate"), not
installed. It is build 1616 plus exactly one change, a `DOSING:` fix, so that it goes onto the phone alone: the first
loop change after 1616, as agreed with the owner (30 Nov, for the upstream fixes: "yes, each alone with a dosing
review"). Its
dosing review [P8 UP05-U1](reviews/DOSING_REVIEW_P8_UP05-U1.md) says **ship, no veto**. Everything of 1616 stays as
it is. Before it goes onto the phone it needs the phone check and the owner's go; phone and watch go on as a matched
pair as always (no watch source and no weardata message changes; the watch app compiles `core:interfaces`, which
holds `DetailedBolusInfo`, but does not use it).

- **[The eCarbs of a failed bolus are not stored](#ecarbs-failed-bolus)** ⚠️ (upstream `646ed8b55b`, a loop input:
  COB): with the cake or pizza carb type or a QuickWizard with eCarbs, the eCarbs are stored together with the carbs
  of the same meal, after the bolus succeeded (or at once without insulin). A failed, refused, dropped or replaced
  bolus leaves neither, so the loop no longer doses for eCarbs whose insulin never came, and entering the meal again
  no longer counts them twice. After a successful bolus the rows, their times and the user entry line are those of
  1616. The dose itself is not changed. After a failed or uncertain bolus alarm, enter the whole meal again,
  including its eCarbs part.
- Cherry-picked with `-x` from `kusi/4.0.0-p8-ecarbs-failed-bolus` (code `5b255fae89`, docs `0f61bc6374`, review
  `5f0bf71a48`). The code is byte for byte the reviewed diff: the 8 source and test files differ from 1616 exactly as
  `5b255fae89` differs from 1614 (same files, same hunks, same blobs, same patch id), and none of them changed
  between 1614 and 1616. Conflicts in docs only (the reviews index), both sides kept
  ([KUSI_PATCHES: integration r22](KUSI_PATCHES.md#kusi-patches-integration-r22-build-1617-candidate-2-dec-the-ecarbs-fix-alone-on-top-of-build-1616)).
- No other dosing or loop change; no limit, SMB or AutoISF logic. `checkDosingEquivalence` passes and no file under
  the dosing paths differs from `origin/feature/kusi/4.0.0` or from 1616: the fix is in the bolus path
  (`implementation/`, `core/interfaces/.../pump`), which the dosing paths do not cover; its own evidence is the tests.
- Tests: one fresh run on 2 Dec of build 1616's full list plus `:core:interfaces` (`--rerun`, fresh results only,
  on `8b92cabe4e`): 7 481 tests, 2 failed, 14 skipped. `:kusi:calmhome` 1 088, `:kusi:widgets` 248, `:kusi:dbexport`
  44, `:kusi:confirmcore` 22, `:wear` 891, `:app` 224, `:kusi:safety` 58, `:kusi:replay` 30, `:kusi:whatif` 112,
  `:plugins:sync` 1 312, `:plugins:aps` 409, `:core:nssdk` 239, `:core:interfaces` 202 (`DetailedBolusInfoCopyTest`
  4), `:workflow` 81, `:implementation` 1 559 (1616: 1 540; `KusiECarbsWithBolusTest` 11,
  `MasterActionExecutorImplTest` 110, `CommandQueueImplementationTest` 91, `InsulinFlowHookTest` 29), all 0 failed;
  `:ui` 962 with the 2 known `OverviewScreenVariantsTest` failures. `checkDosingEquivalence` and `privacyCheck` pass.
- After the install, one meal with the pizza or cake type: after the bolus the history shows the carbs row and the
  eCarbs row at the times the confirm screen named, and the user entry log one `EXTENDED_CARBS` line (the review's
  check).

### Build 1616 (candidate)

**In flight:** on the branch `kusi/4.0.0-r21`, on top of 1615 (`kusi/4.0.0-r20`). Built as a signed phone and watch
pair at versionCode 1616 (from `dc154fa8dd`, the commit "Docs: build 1616 candidate"), not installed. It brings the two
packages the owner asked for on 30 Nov and 2 Dec ("the rest cover it"), each built and reviewed on its own branch
from build 1614 first and then merged here with `git merge --no-ff`: the Database copy (`kusi/4.0.0-db-export`,
privacy review **fix first**, fixed) and the surfaces package (`kusi/4.0.0-surfaces`, dose-text review **fix
first**, fixed). Everything of 1615 stays as it is: the faster bar, the first tab and the start values, the pill
columns. It has no dosing review: no dosing path, lock or warning rule changes. Before it goes onto the phone it needs
the phone check and the owner's go; the watch code changes, so phone and watch go on as a matched pair.

- **[Database copy](#14-tooling-and-tests-4x)** (owner: build it, with a privacy review): "Export database copy"
  in Configuration → General → Database copy, and a "Database copy" row in Calm home's More above Open full AAPS
  (only where AAPS's Maintenance element is allowed). It writes one checked single-file copy of the database to
  `AAPS/exports` for What-If, after a red warning that it holds your health data and is not encrypted; it keeps the
  newest 2 copies, uploads nothing and reads over its own read-only connection, so the loop goes on. It replaces the
  debuggable build swap for the What-If export. New module `:kusi:dbexport`; in Calm home only the row and its route
  ([kusi/dbexport/README.md](../../kusi/dbexport/README.md),
  [PRIVACY_REVIEW_DB_EXPORT.md](reviews/PRIVACY_REVIEW_DB_EXPORT.md)).
- **[One age and loop rule](#one-age-and-loop-rule-on-every-surface-build-1616-candidate)** (HW11): one table
  for how old glucose and a late loop look on Calm home, both widgets and Halo, Glass and Orbit (amber from 6
  minutes, old and red from 12, no data from 30; the loop amber from 6, red from 15). Display only; the locks keep
  their own limits, which tests hold equal to the table.
- **"IE" and "IE/h" in German** (IF05) on Calm home, both widgets and the watch, the stock watch screens too, as
  AAPS's own German; in English it stays "U". With 1615 merged, the calm sheet, its start values, its reasons and its
  confirm all say AAPS's own unit word with two decimals, so nothing on the sheet shows another unit than its
  confirm.
- **The decimal comma on a German watch** (WA11), also in de-CH, for the faces, the bolus ball and picker, the confirm
  with the phone's lines, the prime/fill confirm and the stock inputs; nothing is parsed back, sent or dosed from
  these texts.
- **The home widget's screens in the phone's language** (HW10): its settings screen, its bolus confirmation and
  explanations and the calculator pill's messages follow the widget (the phone's language); the stock bolus wizard
  stays in the AAPS language.
- The merges: conflicts in docs only (README, UX_IMPROVEMENTS, reviews README); seven kusi source files changed by
  1615 and a package in other lines merged without a conflict and hold both sides' changes
  ([KUSI_PATCHES: integration r21](KUSI_PATCHES.md#kusi-patches-integration-r21-build-1616-candidate-2-dec-database-copy--surfaces-on-top-of-build-1615)).
  No new core hook beyond the two tracks' own; no dosing math, SMB or AutoISF logic, limit, loop input or timing
  changed; today's prepare, confirm, hold, end-of-hold check and commit are unchanged. `checkDosingEquivalence`
  passes and no file under the dosing paths differs from `origin/feature/kusi/4.0.0`.
- Tests: one fresh run on 2 Dec of the full list (`--rerun`, fresh results only): 7 260 tests, 2 failed, 14 skipped.
  `:kusi:calmhome` 1 088, `:kusi:widgets` 248, `:kusi:dbexport` 44, `:kusi:confirmcore` 22, `:wear` 891, `:app` 224,
  `:kusi:safety` 58, `:kusi:replay` 30, `:kusi:whatif` 112, `:plugins:sync` 1 312, `:plugins:aps` 409, `:core:nssdk`
  239, `:workflow` 81, `:implementation` 1 540, all 0 failed; `:ui` 962 with the 2 known `OverviewScreenVariantsTest`
  failures. `checkDosingEquivalence` and `privacyCheck` pass.

### Build 1615 (candidate)

**In flight:** on the branch `kusi/4.0.0-r20`, on top of 1614. Built as a signed phone and watch pair at versionCode
1615 (from `72f2246f2b`, the code of `3b1eef07b8` plus the review's docs), not installed. The pre-code dosing review
of the plan (R11) said **go with changes**; every required change is in the code
([spec §25.5](insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#255-where-each-pre-code-requirement-is-met-r11)). Dosing
review R11 of the code ([`DOSING_REVIEW_R11_sheet_prefs.md`](reviews/DOSING_REVIEW_R11_sheet_prefs.md)) gave **fix
first, no veto**; its findings and those of the UX and code reviews are fixed in the commit "Calm sheet preferences:
review fixes"
([spec §25.11](insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#2511-review-fixes-dosing-review-r11-ux-review-code-review)).
The reviewer's re-check of the fixes at `3b1eef07b8` says **ship**
([re-check](reviews/DOSING_REVIEW_R11_sheet_prefs.md#re-check-commit-3b1eef07b8)). Before it goes onto the phone it
needs the phone check G2 with the additions
of [§25.8](insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#258-gate-g2-additions-for-1615-only-with-the-owners-go) and the
owner's go; phone and watch then go on as a matched pair (the watch code is unchanged).

- **A faster bar** (owner, 2 Dec 2026: "dragging the bar is a bit slow"): 7 dp of finger travel a step instead of
  12 dp, 1,6 to 1,7 × less travel from 7 steps on (2,00 → 3,00 IE: 143 instead of 238 dp). The first step from rest
  stays at 10 dp, the dead band at 8 dp; no acceleration (the same travel always gives the same value), one detent and
  one haptic tick per step, no fling, hard walls with words; the lift undoes at most two steps of its last 100 ms.
- **"Insulin sheet opens on"** ("Insulin-Blatt öffnet mit"): Kohlenhydrate (default) or Insulin. A tap on Insulin
  opens that tab, holding it the other one; TalkBack names the tab. In a low or with old or missing glucose the sheet
  always opens on Kohlenhydrate; Insulin stays one tab away, never locked.
- **Start values** ("Startwert Kohlenhydrate (g)" 0 to 60, "Startwert Insulin (IE)" 0,50 to 3,00 in 0,50 steps; both
  off by default; only the calm sheet): the tab opens at that value, with the calculator's answer on the carbs tab and
  the quiet line "Startwert aus den Einstellungen" (and "Startwert, ohne Rechner" under the number). It stays a start
  value until he changes the number: a touch that ends on it or Genau and back keep it under its rules (dosing review
  R11-F1). A start value gives and records nothing by itself; "… prüfen",
  the confirm and the hold stay the only way. The untouched insulin start value goes the quick amounts' way (S6 "feste
  Menge, ohne Rechner", the quick checks at the end of the hold), and the button takes no tap in the first 1,4 s.
  **No start value** (0 with the reason, never a lock) in a low or within 2 h of one, with old glucose, below 5,0 or
  while glucose falls, with 1,00 IE or more active, within 2 h of a bolus or carbs, with active or pending carbs, a zero
  temp, a raised target or a changed profile, at night (23 to 6 h), near the max bolus, and whenever the quick amounts
  are off ("Kein Startwert · Schnellmengen aus."); the carbs start value has fewer rules (it goes through the
  calculator). On the first "no" while the sheet is open an untouched start value goes back to 0 and never comes back in
  that open. Every start value applied, withheld or taken back is one line in AAPS's log. In his quasi full closed loop
  expect "Kein Startwert" often (1,00 IE active, a bolus or carbs within 2 h, the night): that is the rules working.
- **The sheet's open points decided** (owner: "it is up to you"): in a low Insulin stays a tab and the carbs tab leads
  with "Nur KH eintragen" also at 0 g; "Nur KH eintragen" stays without grams (carrying them needs a core change);
  the air above the number is at most 96 dp; the warning card sits right under the tabs; falling fast at a large font
  is one amber helper line instead of a card; "gerundet", the falling-fast hint, the header count and the near-white
  carbs-only button stay.
- **R10's optional hardening:** the sheet's actions count only on the entry screen; on the confirm, the own-amount
  and pen screens no tap on the sheet changes anything. Pen-Dosis opens even while the calculator is not ready, as in
  1614.
- **Calm home: pill columns** (owner, 2 Dec 2026: "the more, target and tt are not in a row"; display only): each
  column of the thumb zone lines up on its outer edge. The active-insulin pill, Insulin and Full AAPS share the left
  edge; the target pill, Target and More share the right edge, in all four designs (Halo and Orbit had centred pills).
  An open target card keeps its words on the right edge, and a floating card points its caret at its pill
  (`PillColumnsTest`; [compare sheets](calm-home/renders/pill-columns/INDEX.md)).
- **Review fixes:** old glucose offers "Fingerstich eingeben" also at 0 g; the quick-off words come before a start
  value's words and say "kein Startwert"; TalkBack says "Grund der Sperre zeigen" for the hold on a locked Insulin
  button; the settings' "unter 5,0" names its unit; two shorter reasons ("Basal auf 0", "Bolus offen").
- No core file, no new hook; no dosing math, SMB or AutoISF logic, limit, loop input or timing changed. Today's
  prepare, confirm, hold, end-of-hold check and commit are unchanged. `checkDosingEquivalence` passes and no file
  under the dosing paths differs from `origin/feature/kusi/4.0.0`.
- Tests and renders: fresh runs on 2 Dec: `:kusi:calmhome:testDebugUnitTest` 1 062 tests, 0 failed
  (new `StartValueRulesTest`, `CalmSheetStartTest`); `:kusi:widgets` 238, 0 failed; `:app:testFullDebugUnitTest` 222,
  0 failed; `:ui:testAndroidHostTest` 962 with the 2 known `OverviewScreenVariantsTest` failures; `:wear` compiles;
  `checkDosingEquivalence` passes. After the review fixes: `:kusi:calmhome` 1 072, 0 failed, 1 skipped as before;
  `PreferenceKeySnapshotTest` passes; `checkDosingEquivalence` passes. Frames 24 to 37 in each of the seven `W_` sets
  ([renders](insulin-flow/calm-wizard/renders/INDEX.md#wired-the-calm-sheet-as-the-live-insulin-sheet-build-1615-candidate)).

### Build 1614 (candidate)

**In flight:** on the branch `kusi/4.0.0-r19`, on top of 1613. Built as a signed phone and watch pair at versionCode
1614 (from `f7d35bc3c6`); on the maintainer's phone for testing since 2 Dec. Dosing review R10 of the wired
code ([`DOSING_REVIEW_R10_calm_wizard.md`](reviews/DOSING_REVIEW_R10_calm_wizard.md)) gave **fix first, no veto**; its
findings and those of the UX and code reviews are fixed in the commit "Calm wizard B wiring: review fixes"
([spec §24.9](insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#249-review-fixes-2-dec-commit-calm-wizard-b-wiring-review-fixes)).
The reviewer's re-check of R10-1 at that commit says **ship**
([re-check](reviews/DOSING_REVIEW_R10_calm_wizard.md#re-check-of-r10-1-commit-f7d35bc3c6)). Since 2 Dec it is on the
maintainer's phone for the phone check G2 (the watch code is unchanged; phone and watch go as a matched pair); build
1615 answers his feedback from that test.

- **The calm sheet is the insulin sheet's first screen** (owner, 1 Dec 2026: variant B "Ein Blatt", "way calmer"):
  two tabs, Kohlenhydrate | Insulin; on Kohlenhydrate the grams (start words 15/30/45 g, a value bar, ± steps, Genau
  on keys) and the calculator's answer as the one big number with its summing reasons, the active insulin and the last
  bolus; on Insulin today's quick amounts and an own amount on the pump's step up to the max bolus. One button, "… IE
  prüfen", goes to today's prepare, today's confirm with AAPS's lines and the hold; choosing a number gives nothing.
  "⌃ Mehr": So rechnet AAPS, Genau eingeben, Nur KH eintragen, Anpassen (today's settings page), Pen-Dosis, Ganzer
  AAPS-Rechner.
- **A tap on Insulin opens Kohlenhydrate, holding Insulin opens Insulin** (through the same protection gate). Until
  1613 holding Insulin opened the stock calculator; it is now in Mehr ("Ganzer AAPS-Rechner").
- **No number for older inputs:** the number shows only while the calculator's result is for exactly the grams,
  settings and reading on the screen; with a newer reading on Calm home it says "…" and "Rechner wartet auf den neuen
  Wert". Old glucose: "Fingerstich eingeben" opens 1613's fingerstick screen.
- **A low warns, never locks:** the red card, "Nur KH eintragen" as the strong button, the calculator's insulin as the
  first Mehr row.
- **Font 1,3:** the sheet's numerals are never smaller than at 1,0 (the shared `cappedSp` rule now targets dp), and
  neither is the amount on today's confirm (S6) or the digits of the fingerstick, own-amount and pen fields; 1613's
  keypad screen (only with the setting) keeps its rule so its quick row and reasons stay above the fold.
- **Review fixes** (display and sheet behaviour only, inside `:kusi:calmhome`): while AAPS checks a dose the sheet
  shows its main page and Anpassen's switches and steps are off (R10-1); Anpassen has no "… prüfen", "Fertig" goes
  back to the number and its reasons; Mehr's calculator rows are off with the button's words or not offered (R10-3);
  with old glucose one message (the card), no "Rechner wartet" (R10-2); with Kuchen or Pizza the number counts as
  current only for the later carbs of the grams on screen (R10-5), and So rechnet AAPS counts the grams eaten now;
  a low keeps a red line on Mehr; the sheet returns to its main top after Genau and Abbrechen; a start word that went
  away between frame and tap does nothing; a lift always ends the touch; the last bolus shows two decimals; TalkBack
  calls the long press "Insulin-Tab öffnen".
- **Setting** "Insulin: first screen" / "Insulin: erster Bildschirm": calm sheet (default) or "Keypad (build 1613)".
- **One core hook, display only:** H9 in the stock wizard's view model tags each result with the inputs and the reading
  it was calculated from ([KUSI_PATCHES](KUSI_PATCHES.md), track calm-wizard). No dosing math, SMB or AutoISF logic,
  limit, loop input or timing changed; the amount given is still the calculator's `insulinAfterConstraints`, the quick
  amounts and own amounts go through today's checks. `checkDosingEquivalence` passes and no file under the dosing
  paths differs from `origin/feature/kusi/4.0.0`.
- Tests and renders: `:kusi:calmhome` 1013 tests (0 failures, 1 skipped as before), `:app` (with the preference
  snapshot), the H9 view model test, `checkDosingEquivalence`; in the wiring commit also `:kusi:widgets` and the
  watch's compile; 161 renders of the wired sheet in seven sets (dark, light, night; 776, 745 and 412 × 836 dp)
  ([`W_` frames](insulin-flow/calm-wizard/renders/INDEX.md#wired-the-calm-sheet-as-the-live-insulin-sheet-build-1615-candidate)).
  Every veto item of the pre-code review and where it is met:
  [spec §24.3](insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#243-the-pre-code-veto-r10-r1-to-r6-and-where-each-is-met).

### Build 1613

The pair after 1612. Display only: one fix on Calm home's insulin sheet and one setting name. The watch app's release
code is the same as in 1611, and phone and watch stay a matched pair.

- **Active insulin with the calculator's sign** (fix): the sheet's counted line says "−1,25 active" (it said "+1,25
  active" in builds 1611 and 1612), and the Why row names AAPS's active insulin (bolus, basal; a negative basal IOB
  with the real minus, "−0,45") with "−1,25" as its amount. The amount offered and given was always the calculator's
  own and does not change. See [the insulin flow](#insulin-flow).
- **Glass in the Design setting:** "Glass (two frosted glasses)", German "Glass (zwei Gläser)" (until build 1612 "a
  frosted card" / "eine Glaskarte"); the designs image of the README was rebuilt from the committed renders with
  `calm_home_images.py`.
- The code is inside `:kusi:calmhome` (`InsulinFlowModel.kt`, `EntryScreens.kt`, `strings_calm_home.xml` in English
  and German) and adds no setting and no core hook. Tests: `ActiveInsulinSignTest` (new, with the real `BolusWizard`),
  `InsulinFlowUiTest`, `InsulinFlowModelTest`; the render and test doubles count as AAPS 4's calculator; the watch's
  debug-only data injector sends the IOB terms positive, as the phone does. No render changed: a fresh run gives 185
  of the 190 insulin flow frames and all 232 Calm home redesign renders byte for byte; the other 5 (frame 04, Adjust,
  in each set) differ only in a click ripple on the counted card, as they do between two runs of the unchanged code.
- No dosing math, SMB or AutoISF logic, limit or loop timing changed. The dosing equivalence check passed on 1613:
  `checkDosingEquivalence` finds the same dosing code as the installed builds it lists.

### Build 1612

The pair after 1611. Only Calm home's Glass design changed; the watch app is the same code as in 1611, and phone and
watch stay a matched pair.

- **Calm home Glass: two glasses** (owner, 1 Dec 2026; display only): one glass for the glucose, one for the curve,
  with a scale row of the range chip and the clock hours under the curve, and the glucose glass changing its form for
  LOW, URGENT LOW and old data. See [Calm home](#calm-home-4x) and
  [Design §11.25](calm-home/DESIGN_AND_PLAN.md#1125-glass-two-glasses-owner-1-dec-2026). Family, Halo and Orbit
  render byte-identical.
- The code is inside `:kusi:calmhome` (`GlassHero.kt`, `CalmLayout.kt`, `CalmCurve.kt`, `CalmStyle.kt`,
  `CalmHomeScreen.kt`, `Hero.kt`, `HeroDevice.kt`, `OrbitRing.kt` and two unit strings) and adds no setting and no core
  hook. The insulin flow, the low rule, the dismiss rules, the locks and the warnings are unchanged.
- UI only, so no new dosing review: no dosing math, SMB or AutoISF logic, limit or loop timing changed. The dosing
  equivalence check passed on 1612: `checkDosingEquivalence` finds the same dosing code as the installed builds it
  lists, and no file under the dosing paths differs from build 1611 ([dosing reviews](reviews/README.md)).

### Build 1611 (r16)

The pair after 1609. Calm home 1610 was built and reviewed, but not installed on its own; it ships here, together with
the work below. Dosing review: [DOSING_REVIEW_R9_r16_integration.md](reviews/DOSING_REVIEW_R9_r16_integration.md) (ship, no
veto; installed only with the owner's go).

- **Calm home 1610, and the Calm home changes made in r16** (display only): the facts are two small pills that light up on tap and grow a card over the screen
  (the last bolus, the split, active carbs; a temp target's source and end), and the height they free goes to the
  curve. A warning row can be swiped away, or hidden with its OK or TalkBack's "Hide", and comes back when it matters:
  a LOW after 15 minutes at most, sooner on a further fall of 9 mg/dL, an urgent low, lost data or 5 g more carbs
  asked; carbs entered keep it hidden. The loop not running, the pump or pod not reached, a pod fault and a running
  bolus cannot be swiped away, and from r16 neither can URGENT LOW (also as "Last reading was low" from an old reading
  under 54 mg/dL; owner decision and dosing review R9-2). Also from r16: Orbit's name in the Design setting is "a ring
  with satellites, like the watch". See [Calm home](#calm-home-4x).
- **A low warns, it never locks, on every screen** ⚠️ (owner, 30 Nov 2026): Calm home's Insulin button and menu, the
  insulin sheet with its quick amounts, the home widget's calculator pill and the watch's quick-bolus picker open
  with a red warning in a LOW or URGENT LOW. A low that falls fast stays locked on the watch and turns the sheet's
  quick amounts off; an old low stays old data; every other lock is unchanged. Reviews:
  [DOSING_REVIEW_R8_no_low_lock.md](reviews/DOSING_REVIEW_R8_no_low_lock.md) and round 9.
- **The phone insulin flow** ⚠️: "Insulin opens" now defaults to Calm home's insulin sheet: carbs first with the stock
  calculator live, quick amounts 0,5 and 1,0 U, Own amount, a pen dose (record only; above max bolus with a second
  hold), one confirm with AAPS's own lines and a hold. See [the insulin flow](#insulin-flow) and
  [DOSING_REVIEW_R8_insulin_flow.md](reviews/DOSING_REVIEW_R8_insulin_flow.md).
- **Lock widget** (display only): the loop line is amber from 6 and red from 15 minutes (it was 15 / 30); German small
  slots keep the time after "KEINE DATEN". See [Lock-screen widget](#lock-screen-widget-4x).
- **Nightscout carbs** ⚠️: carbs go up as "Carb Correction", so a dose that is only recorded together with carbs (a
  pen dose with carbs, the treatment dialog without a running pod) keeps its insulin in Nightscout. See
  [section 13](#nightscout-carbs) and [DOSING_REVIEW_R8_ns_carbs.md](reviews/DOSING_REVIEW_R8_ns_carbs.md).
- **The public 1609 commits**: the CI fix (preferences snapshot, graph-test isolation), the hero render test, and
  What-If AutoISF with its README. Their app code is the same as the installed 1609.
- The home widget's quick bolus stays off (owner, 30 Nov 2026).
- No dosing math, SMB or AutoISF logic, limit or loop timing changed: `checkDosingEquivalence` finds the same dosing
  code as the installed 1609.

### Build 1609 and before

Everything above that builds 1613, 1612 and 1611 did not add: Calm home from its first build to Orbit with satellites and
the fixes from the phone (1609), the widgets, the watch faces, the loop timing and the other sections. The Calm home
steps are in its [design and build plan](calm-home/DESIGN_AND_PLAN.md), §11.

---

## In flight

Work branches that are not merged into this branch. The list will change.

| Branch | What | |
|---|---|---|
| `kusi/4.0.0-r4-loop-before-graph` | Loop right after IOB/COB; graph-only work only while someone looks | ⚠️ |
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
