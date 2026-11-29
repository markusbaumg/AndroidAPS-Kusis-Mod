# Simple home, design "Cards"

An optional extra start screen for the kusi AAPS 4 build. It looks like an Apple Wallet stack: three
cards (loop/pump, glucose, curve) and two large buttons (Insulin, Target). Each card is a drawer for its
own controls. Tap opens the card in place; press-and-hold is a shortcut to the same items. When something
needs attention, the card that owns the problem moves to the front by itself. When nothing is wrong, the
loop/pump card sits behind the glucose card as a thin strip.

It is a view over existing AAPS logic. Every action ends in an existing AAPS dialog or in the same
`BatchExecutor` prepare, confirm and commit path that dialog uses. It adds no dosing logic, no new
thresholds and no new alarms.

Files (all values synthetic; canvas 384 x 832 dp, rendered at 1080 x 2340 px):

| Screen | File (`png/<name>_dark.png` and `_light.png`; source `html/`) |
|---|---|
| 1 Normal, in range | `01_normal` |
| 2 High, rising after a meal | `02_high_rising` |
| 3 Urgent low, falling | `03_urgent_low` |
| 4 No glucose for 20 min | `04_stale_20min` |
| 5 Pod fault, loop off | `05_pod_fault` |
| 6 Insulin: amount sheet, confirm step, bolus running with Stop | `06a_insulin_sheet`, `06b_insulin_confirm`, `06c_insulin_running` |
| 7 Temp target: preset sheet, target running | `07a_target_sheet`, `07b_target_running` |
| 8 Hidden controls: loop card opened, long-press on Insulin, curve card opened | `08a_loop_card_open`, `08b_insulin_longpress`, `08c_curve_card_open` |
| 9 Way back: full AAPS with the return pill; the setting that turns it on | `09a_full_aaps`, `09b_setting` |
| Map of every hidden control | `png/00_hidden_map.png` |
| Overview sheets, colour-vision check | `sheets/all_dark.png`, `sheets/all_light.png`, `sheets/cvd_check_dark.png`, `sheets/cvd_check_light.png` |

Regenerate everything with `zsh _src/render.sh` (the generator is `_src/gen.py`).

## 1. Layout (dp, portrait, One UI viewing area on top, thumb area at the bottom)

| Zone | y (dp) | Content |
|---|---|---|
| Status bar | 0-36 | system |
| Header | 44-80 | right: **Full AAPS** pill, always visible (34 dp visible, 48 dp touch target). Left: empty when calm; a quiet "n notices" pill only while AAPS has non-urgent notifications |
| Loop/pump card | 92-140 visible | Peeks 48 dp from behind the glucose card. Loop glyph, mode word, loop age; on the right **one** contextual item: pod time left (calm), basal when it deviates (0 or high, U/h), or the problem's age |
| Glucose card | 140-384 | `GLUCOSE` label, age (top right), value 112 dp, trend arrow in a 60 dp disc with the 5-min delta under it, plain-language caption ("In range · steady", "HIGH Rising", "URGENT LOW Falling"), unit |
| Curve card | 396-636 | "Last 3 hours" + 30 min prediction. Fixed y-axis 2-13 mmol/L (extended only when data or prediction go higher), target band 3,9-10. Treatment track under the plot: blue dot = manual bolus with amount, sand dot = carbs, tiny ticks = SMBs. Hour labels and "now" |
| Decision row | 651-700 | IOB, COB (only from 5 g), last manual bolus with its age. Always directly above the buttons |
| Buttons | 712-784 | Insulin (filled blue) and Target (card surface), 72 dp tall, equal width, 12 dp apart |

When something comes to the front (screens 5 and 6c), the glucose card shrinks to 180-186 dp (value 88-92 dp)
and the curve card gives up the rest. The decision row and the buttons never move.

**Which card is in front (one slot, highest priority wins):**
1. Any URGENT AAPS notification (pod fault, occlusion, pump unreachable, bolus delivery failed, BG readings
   missed, ...): the loop/pump card becomes a filled vermilion card with the title in words, one sentence of
   consequence, and the fix as a button ("Open pod", "Alerts · n").
2. Loop not closed-loop OK (disabled, suspended with end time and Resume, disconnected, DST-suspended with
   "resumes at", open loop waiting): the loop/pump card comes forward, amber for "paused by you", vermilion for
   "off".
3. Manual bolus running: a blue live card with the delivered amount, a progress bar and a large **Stop**,
   above the glucose card (the strip stays visible above it). If 1 and 3 happen together, both stay on screen
   and the curve card collapses to its title line. Stop never needs scrolling.
4. Calm: the loop/pump card goes back behind the glucose card.

The glucose card carries its own states: in range (neutral), above range (amber value), HIGH from 13,9 (amber
value + word chip), LOW below 3,9 and URGENT LOW below 3,0 (whole card filled vermilion + word chip + "Log
carbs"), stale (12-30 min) and no data (30 min or more).

## 2. Type scale (system font: Samsung One UI Sans on device, SF in the mockups; tabular figures everywhere)

| Role | Size / weight | Notes |
|---|---|---|
| Glucose value | 112 dp / 600, tracking -4,5 % | 88-92 dp in compact cards; the only large element on screen |
| Amount in the insulin sheet | 68 dp / 650 | |
| Sheet titles, confirm question | 24-34 dp / 700 | "Deliver 1,00 U?" |
| Card titles in front (alert, loop card) | 22-23 dp / 700 | |
| Button labels | 18 dp / 620 | sub-line 12,5 dp / 550 ("Locked · low", "54 min · automation") |
| Caption, values in the decision row | 17-18,5 dp / 550-620 | |
| Body, rows | 15-16 dp | |
| Labels (`GLUCOSE`, `IOB`) | 11,5 dp / 650, caps, tracking 9 % | |
| Meta (age, axis) | 11,5-14 dp | at least 4,5:1 contrast |

Supports font scale up to 200 %: the curve card shrinks first (minimum 120 dp), then the glucose card wraps the
caption. The buttons keep 72 dp.

## 3. Colours

| Token | Dark (OLED) | Light | Use |
|---|---|---|---|
| bg | `#000000` | `#F2F2F7` | page |
| card | `#1E2128` to `#16181D` | `#FFFFFF` | cards (the loop strip is one step darker, so it reads as "behind") |
| text / text2 / text3 | `#F4F5F7` / `#A3A9B5` / `#858C99` | `#111318` / `#5C6370` / `#687080` | |
| in range accent | `#3DDC97` | `#11804F` | trend disc, curve line, loop glyph. The **value stays neutral** in range |
| high | `#FFB547` | `#B45F06` | value above 10,0, curve above the band, word HIGH |
| low | `#FF7A5C` text, `#CC3F25` to `#B9331E` fill | same fill, `#C8381F` text | vermilion, never dark red on black |
| insulin | `#2874EC` to `#1B63DB` | same | Insulin button, bolus dots, live bolus card |
| temp target | `#B9A2FF` | `#6A4FD6` | TT button state, TT line on the curve (same purple as the watch faces) |
| carbs | `#E9C98A` | `#B9822A` | carb dots only |

Measured contrast (WCAG): text on card 15,6:1 (dark) and 18,6:1 (light); text2 7,2:1 and 6,0:1; text3 5,0:1 and
5,0:1 (4,5:1 on the light page); amber 9,7:1 and 4,6:1; vermilion text 6,6:1 and 5,2:1; white on the low fill
4,9-5,9:1; white on the blue button 4,9:1 at the label (4,4:1 at the very top edge); purple 7,8:1 and 5,7:1;
locked label 7,0:1 and 4,9:1.

**Colour-blind safety: colour is never the only cue.**
- Low and urgent low fill the whole card, add the word (LOW / URGENT LOW) and the caption "Falling". High
  colours only the value and adds the word HIGH from 13,9. Between 10,0 and 13,9 the caption says "Above range".
  So filled means urgent, outline means attention and plain means fine, which also works in greyscale.
- Loop states differ by shape before colour: ring with arrow = running, ring with clock hand = late, dashed ring
  = waiting, ring with a cross = off, ring with bars = suspended (the AAPS loop-icon semantics).
- The curve's out-of-range parts are also outside the band, so they read by position as well as colour.
- A locked button has a lock icon and says why in words.
- Checked with Machado 2009 deuteranopia and protanopia simulation and with greyscale: `sheets/cvd_check_*.png`.
  Under deuteranopia vermilion and amber both turn olive or yellow. They still differ by fill versus number
  colour and by the word.

## 4. Motion and haptics

- Card open/close: a shared-element spring (about 280 ms, damping 0.85). The other cards slide down, and the
  glucose card shrinks to a live strip ("6,4 → In range · 1 min ago"), so the value never leaves the screen.
- Front card arrival: slides in 12 dp and fades in over 200 ms, once. An urgent card brightens once (1,2 s) and
  then stays still. Nothing pulses permanently. The value changes with a 150 ms crossfade, never a count-up
  (a count-up would show values that were never measured).
- Reduce motion or "Remove animations": crossfades only.
- Haptics: a light tick on card open and on a chip choice; the long-press haptic on press-and-hold; one firm
  confirm click only on "Deliver" and on a TT or suspend confirm; a reject buzz on Stop. **No haptic or sound for
  state changes made by the app itself.** Alarms stay where AAPS and the CGM app already raise them.

## 5. Hidden controls (one level only, every one also reachable by a visible tap)

| Element | Tap | Press and hold |
|---|---|---|
| Full AAPS pill | the stock overview, in place. Back or the "Simple home" pill returns | - |
| Loop/pump card | opens: last run, basal, profile + %, pod end ("2 d 6 h · Mo 20:40"), reservoir; **Suspend 1 / 2 / 3 / 10 h**, **Disconnect 15 / 30 min, 1 / 2 h**; Modes, Scenes, Profile, Pod | the same items as a context menu |
| Glucose card | opens: deltas 5/15/40 min, sensor source and day, last readings; BG check, Sensor insert, open the CGM app | BG check · Sensor insert · CGM app |
| Curve card | opens: range 3 / 6 / 12 / 24 h, prediction on/off, Today (in range %, average, insulin so far) | on the line: the value at that time |
| IOB / COB / last bolus | IOB detail: bolus vs basal IOB, COB, last carbs, current AutoISF ISF (read only) | - |
| Insulin | amount sheet: 0,5 / 1,0 / 1,5 / 2,0 (same as widget and watch), ± 0,05 U, Calculator, Carbs, More options → **Review** → confirm | Calculator · Carbs · Insulin dialog (other amount, time, pen record) · Quick wizard meals |
| Target | sheet with the AAPS presets (Eating soon, Activity, Hypo), Custom, Cancel while one runs | presets as a context menu |

**Loop suspend = 2 taps** + the AAPS confirm: tap the loop strip, then tap "1 h". When the alert card is in front,
tapping its body opens the same loop card. There is deliberately no visible pause button on the home screen
(the owner rejected one on the watch).

## 6. Where each action goes (existing code only)

| Action | Path |
|---|---|
| Full AAPS / back | kusi host around the `overview` slot shows the unchanged stock `OverviewScreen`; only one of the two is composed |
| Insulin (S1) | `NavigationRequest.Element(INSULIN)`: the stock dialog |
| Insulin sheet → Review → Deliver (S4) | the same `BatchExecutor.prepare` as the Insulin dialog and `WidgetBolusFlow`. The confirm screen shows the master's confirmation lines (constraint result, "SMBs pause ...") plus the decision values (BG and age, IOB now → after, ≈ effect, last bolus) and the expiry (`closeAt`). `commit` runs only on "Deliver 1,00 U". Same gate as the widget quick bolus until it is tested on the device |
| Calculator / Carbs / Insulin dialog / Quick wizard | `Element(BOLUS_WIZARD)` / `Element(CARBS)` / `Element(INSULIN)` / `NavigationRequest.QuickWizard(guid)` |
| Log carbs (low) | `Element(CARBS)`; the stock dialog ticks the Hypo TT itself below 4,0 |
| TT preset | `QuickLaunchAction.TempTargetPreset(id)` → `requestTempTargetPresetConfirmation` |
| TT custom / cancel | `Element(TEMP_TARGET_MANAGEMENT)` |
| Suspend / Disconnect chips, Modes | the `RunningModeManagementViewModel` actions behind `RunningModeScreen`, with its master confirm / `Element(RUNNING_MODE)` |
| Scenes / Profile / Pod / Alerts | `ScenesBottomSheet` / profile route / `Element(PUMP)` / `NotificationBottomSheet` |
| Stop | manual bolus: the stock bolus Stop; SMB: the `PumpActivityFab` Stop path |
| BG check / Sensor insert | the stock care dialogs |

All protections stay as they are (BOLUS protection on dosing, TT and loop mode; the client-role gates). The host
must re-host the APPLICATION-protection auth-failed dialog, the SMB pump-activity Stop and the scene/automation
action confirmation. Setting: its own kusi key (`kusi_simple_home`, default off), named "Start on Simple home".
It never touches AAPS `simple_mode` (`09b` says so on screen).

## 7. Empty and error states

| State | Rule | Shown as |
|---|---|---|
| App starting | not initialised | strip "AAPS starting…", value "–", both buttons locked "Starting" |
| Age | always shown, quiet; amber from 6 min | "1 min ago" top right of the glucose card |
| Stale | 12-30 min | value replaced by "No glucose for N min" (amber), last value struck through with its time, trend unknown; BG check + CGM app on the card; Insulin locked "Locked · no glucose" (More options → Insulin dialog stays reachable). **A stale low keeps its vermilion colour and the word LOW.** |
| No data | 30 min or more | "No glucose since 14:02", no last value; curve hatched from the last reading |
| Loop late / stopped | the one loop threshold the owner picks for all surfaces (Q10: 6 or 15 min) | amber clock glyph + age / vermilion and front card |
| Loop age unknown after restart | `lastRun` null | "Loop · age unknown", never shown as OK |
| No active pod / pod fault | pump state, URGENT notification | front card; Insulin "Locked · pod fault" or "Locked · no active pod"; no insulin path offered from this screen |
| Suspended, DST | RM mode | front card "Loop paused · resumes 05:12" (no Resume for DST); Insulin locked with that reason |
| Bolus running | queue | blue live card with Stop; Insulin "Bolus running" |
| Low | below 3,9 | filled card, LOW/URGENT LOW, "Loop has stopped basal" when TBR is 0, Log carbs; Insulin "Locked · low" (same rule as `WidgetLogic.bolusBlock`) |
| Pump not reached | short | strip right item "Pod not reached · 12′" (amber); becomes the front card when AAPS raises PUMP_UNREACHABLE |

Thresholds are the ones the watch faces and widgets already share (stale 12, no data 30 min, low 3,9, urgent
low 54 mg/dL, very high 250 mg/dL, COB from 5 g). They are read from the kusi `WidgetLogic` rules, not redefined here.

## 8. Deliberately left out, and why

- **Clock and date**: the status bar has the time, and the owner said he does not need one on the widget.
- **Profile name, ISF, autosens, AutoISF factor, TBR %**: none of these is needed to decide anything on this
  screen. They are one tap away in the loop card and the IOB detail. The basal appears by itself when it deviates.
- **Four prediction lines, IOB/COB/deviation graphs**: one soft 30-min band answers "where is it going". The
  stock graphs stay in full AAPS.
- **Status lights row**: pod time sits in the strip and reservoir in the loop card. Sensor age moves to the
  glucose card once AAPS knows the sensor start (Q8).
- **TIR / TDD on the face**: the widget already shows them. Here they are in the curve card ("Today").
- **A visible pause/suspend button**: rejected by the owner. Suspend is in the loop card, 2 taps away.
- **Two fixed bolus buttons (0,5 / 1,0) on the home screen**: a one-tap dose next to a two-tap "Target" invites
  the worst mis-tap. The same amounts are the first row of the sheet, so a dose is Insulin → 1,0 → Review →
  Deliver. Q2 stays open for the owner.
- **Carbs as a home-screen button**: it would sit where insulin is expected. It appears on the glucose card
  only when low (separate from the Insulin button), and otherwise lives in the Insulin long-press and sheet.
- **Navigation bar, quick-launch toolbar, search, settings, objectives, treatments list, version label**: full
  AAPS only.
- **New alarms or sounds**: alarm fatigue is the top reason people stop using diabetes tech. This screen only
  presents AAPS's existing alarms better.

## 9. Simple to hard

| Stage | Adds | Risk |
|---|---|---|
| S0 | setting, host hook, loop strip, glucose card, curve card, decision row, Full AAPS pill, front alert card; buttons open nothing yet (hidden) | read-only |
| S1 | Insulin → stock Insulin dialog, Target → stock TT screen, Log carbs → stock Carbs dialog | none new: stock dialogs |
| S2 | Target preset sheet; loop card with Suspend / Disconnect chips (stock running-mode actions + confirm); glucose / curve / IOB cards | existing actions |
| S3 | long-press menus, curve ranges, Today | none |
| S4 | Insulin amount sheet + Cards confirm layout over `BatchExecutor`; live bolus card | dosing entry point: own review + supervised device test, same gate as the widget quick bolus |

## 10. Self-check against the 14 needs checks

LOW: insulin locked, the word LOW is visible and Log carbs is shown (3). Suspend in 2 taps from every state and
Full AAPS always visible (8a, 5). An URGENT banner is the front card and cannot be covered (5). IOB and the last
bolus sit right above the buttons on every home state. A stale low keeps its colour and word (7). Nothing ever
replaces the Insulin button, it only locks. Stop is visible without scrolling (6c). A running TT shows its name,
value, minutes left and source (7b). No-pod is named on the button (5). Every hidden item has a tap path (00 map).
The 3 am test: an OLED-black theme, the value at 112 dp, a locked button when low; the urgent card is bright by
intent. The partner test: words on every state, Stop in white on blue. Thresholds and colours match the watch and
widgets. The setting carries a "not Simple mode" note.

## 11. Open points for the owner

Q2 one Insulin button with a sheet (this design) versus two fixed amounts; Q5 prediction band on by default;
Q6 SMB ticks on the curve or not at all; Q9 PIN or fingerprint on "Deliver" when the partner may hold the phone;
Q10 loop-late threshold (6 or 15 min); Q13 English words (as drawn) or the German words used on the watch ("TIEF",
"Keine Daten").
