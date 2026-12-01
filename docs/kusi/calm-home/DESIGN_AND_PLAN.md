# Calm home: design and build plan

An optional, simple start screen for the kusi AAPS 4 build. This is the final design after 5 competing designs, 3 judges and a beta panel of 15 simulated testers (simulated personas (AI), not real people; not a clinical or usability study).

Status (30 Nov): **in the build (1610; the insulin flow from 1611), off by default.** The screen as built is described from §11.8 on (the light rule, the four designs, the bottom row and the OK on "Carbs needed" in §11.10–11.14, Orbit with satellites and the 1609 fixes in §11.15–11.16, build 1609 from the phone back to the design in §11.21; build 1610 in §11.17–11.20: Insulin in a low, the compact facts, swiping a warning away and the review fixes); where an earlier section differs, the later one wins, except that §11.21 is older than §11.17–11.20 (there 1610 wins).

History (28 Nov): **steps 1–5 were built** (step 5: its essential parts) on branch `kusi/4.0.0-simple-home` (based on `integration/kusi-4.0.0-r7`). Off by default. Step 1 is the read-only Calm home; step 2 the Insulin button through the stock dialogs (menu: Calculator and Any amount) with the in-window sheets; step 3 the Target sheet with the owner's presets through the stock quick-launch path and its one confirm; step 4 the More sheet (Loop and pump through the stock running-mode view model and its confirm, actions, devices, today, Open full AAPS, gear), the Glance sheet (values of the last loop run), the 12 h / 24 h curve and the hold shortcuts; step 5 TalkBack order and labels, the 200 % font without clipping, 48 dp targets, no endless animation and a curve that redraws only on new data. Verified by unit and Robolectric tests and by renders from synthetic data (`docs/kusi/calm-home/renders/step1/`, `renders/step2-3/`, `renders/step4-5/`); no emulator. The defaults chosen for the open questions are in §11. Step 6 (quick amounts) is out of scope until the owner decides.

All values in the mockups are synthetic. They use mmol/L with a decimal comma, 24 h time, German date style and English labels, as the app is in English.

## 1. The owner's idea, in his words

> "A very good AAPS with minimal information, like we did for the watch. An extra start screen you can just enable; when you do, it looks totally different. It shows the indicators and the current glucose level, below it the curve, and one or two buttons only, very simple, for the insulin. Maybe one thing to set a temporary target. Super simple, minimal, iPhone-like, very good and intuitive. Review what else I could need and what other controls I need, but don't show them: make them hidden. Start from simple to hard."
>
> "This is my interpretation of how AAPS could look as a very simple, minimalistic display."

How the design answers this:

- **Indicators:** a labelled capsule at the top: Loop (minutes since the last run), Pod (time left) and Sensor (time left).
- **Current glucose:** one large neutral number with its arrow, and a plain word such as "In range".
- **The curve:** 3 hours of history and 30 minutes ahead, with insulin and carb marks.
- **Buttons:** two big ones, **Insulin** and **Target**, in the thumb zone.
- **Hidden controls:** everything else sits one level away, behind **More** or a tap on the thing it belongs to.
- **Way back:** the full AAPS screen is always one tap away from the home screen, through the **Full AAPS** chip
  (bottom row, left; §11.11).

It is only a **view** over AAPS. It adds no dosing logic, no thresholds of its own, no alarms and no sounds. Every action ends in an existing AAPS dialog or path, with that path's checks, protection and confirm.

## 2. Files

| What | Where (in this folder, `docs/kusi/calm-home/`) |
|---|---|
| Overview sheet: 18 screens, dark and light | `overview.webp` |
| Screens at half size, 540 × 1170 px (drawn for the Galaxy S24 at 1080 × 2340 px, 384 × 832 dp at 2,8125) | `img/<key>_{dark,light}.webp` |
| One self-contained HTML file per screen and theme | `html/<key>_{dark,light}.html` |
| Earlier rounds | `alternatives/` (the 5 alternatives with their specs), `research/*.md`; the refined round the beta panel tested, the generator and the review notes are in the private design record |

The briefs, specs (A–D and the distinct designs), judge and panel reports and review notes that later sections cite by
name (BRIEF, RESULT, A/SPEC to D/SPEC, DECISIONS) are kept in a private design record; they are not in this repository.

| Key | Screen |
|---|---|
| `01_in_range` | Calm, in range |
| `02_high_rising` | 14,6 ↑ after a meal. The loop line says what the loop is doing; a quiet "1 note" chip |
| `03_urgent_low_night` | 03:12, 2,9 ↓: filled URGENT LOW block, no forecast, "Carbs eaten", Insulin not locked, its menu warns (§11.17). In the light theme it renders dark (the "Dark at night" rule) |
| `04_no_glucose_20min` | No glucose for 20 min. One age everywhere, a smaller grey value with a red strike, what the pump delivers now, Open Juggluco |
| `05_pod_fault` | URGENT banner. The loop is "Stopped" and the pod shows "Fault". Open pod and Record pen dose. Both buttons locked |
| `06_insulin_confirm` | Review and hold (quick amounts, step 6 only). **Superseded:** step 6 is not built; the ship renders (`renders/ship/`) show what is built |
| `07_target_sheet` | Temporary-target presets; AAPS asks for the one confirm |
| `08_more` | The one hidden layer |
| `09_full_aaps` | The unchanged stock overview, with "‹ Calm home" as the way back |
| `01b_viewing_only` | Client phone: actions replaced by "Viewing only" |
| `03b_low_carbs_required` | LOW 3,6 ↘ in an outlined tile, with the carbs amount AAPS posted |
| `05b_loop_paused` | Loop paused by you. "Normal basal continues". Insulin limited to the AAPS dialogs, not padlocked |
| `05c_loop_not_running` | Watchdog banner, the temp basal still running, Check loop |
| `06a_insulin_menu` | Insulin menu: Calculator first, quick amounts, Any amount. **Superseded mockup:** the built menu has Calculator and Any amount only, no quick amounts (render `renders/ship/*_06a_insulin_menu.png`) |
| `06c_bolus_running` | Bolus progress with a large Stop |
| `06d_just_bolused` | For 15 min after a bolus, the Insulin button says "1,00 U · 2 min ago" |
| `07b_target_running` | Running TT "set by you": the loop line, the purple line, "Change or end" |
| `09b_setting` | The setting page, with the safety card. **Superseded mockup:** its "Quick amounts · Hold 1 s" row is step-6 material and not built |

## 3. How the design was chosen

Five designers each drew a full design. Three judges scored them for **safety** (weight 0,5), **UX** (0,3) and **feasibility** on the r6 code (0,2).

| Design | Idea in one line | Safety | UX | Feasibility | Weighted |
|---|---|---|---|---|---|
| **one-thumb** | Read at the top, act at the bottom. A fixed thumb zone, one context slot, hold to deliver | **8,5** (safety winner) | 8,3 | 8,5 | **8,44** |
| calm-number | iOS Weather/Health calm: neutral number, status capsule, two pills | 7,0 | **8,6** (UX winner) | **8,5** (feasibility winner, tied) | 7,78 |
| glass-halo | The Halo watch face grown to phone size: an arc gauge around the number, glass surfaces | 7,5 | 7,4 | 7,5 | 7,47 |
| curve-first | The curve is the screen. The number rides the "now" line, with a min/max forecast fan | 6,5 | 6,2 | 7,0 | 6,51 |
| cards | An Apple Wallet stack of cards that come forward when they own a problem | 6,0 | 7,0 | 6,0 | 6,30 |

**Chosen base: one-thumb, with the best parts of the others grafted on.** It has the highest weighted score. The judges disagreed: the UX and feasibility judges preferred calm-number, but by small margins (0,3 on UX, a tie on feasibility). Safety decided it, by 1,5 points:

- calm-number told the user that a loop suspend means "No insulin until then". In AAPS 4, normal basal continues during a suspend and a bolus is still allowed.
- calm-number delivered with a plain tap.
- calm-number had no loop-not-running state, which is the owner's known failure mode.

one-thumb's frame is the safest place to put a dose:

- Status sits at the top and actions at the bottom.
- The thumb zone never moves.
- Active insulin and the last bolus sit directly above the Insulin button.
- One context slot follows a fixed priority order.

**Grafts:**

- **calm-number:**
  - the indicator capsule (the "indicators" the owner asked for);
  - the calm neutral number;
  - the same context strip on every sheet;
  - the name "Calm home";
  - the client "Viewing only" state.
- **glass-halo:**
  - a loop line that says what the loop is doing;
  - the deep urgent fill that does not glare at night;
  - a running TT shown inside the Target button;
  - the setting's safety card;
  - a TalkBack alternative to the hold.
- **curve-first:**
  - Row 1 is never covered by a sheet;
  - the forecast comes only from AAPS predictions, with its source named;
  - an expired confirm offers "Check again";
  - a quiet notes chip;
  - a read-only first build stage.
- **cards:**
  - a one-sentence consequence on the fault banner;
  - the hidden-controls map used as the acceptance checklist.

**Declined:**

- curve-first's min/max fan and calm-number's 20-minute cone. Both look like a confidence interval that AAPS does not compute.
- calm-number's "lowers glucose by about 1,2 mmol/L". It is new ISF maths, and AutoISF changes the ISF every run.
- Fixed-dose buttons on the home screen (curve-first). A dose would be only 2 taps away.
- Long-press as the only path to a control (cards).

## 4. The screen

### 4.1 Layout (S24, 384 × 832 dp)

The y values below are those of the first 832 dp design frame; the contents and sizes are the build's (1609), and each
of the four designs draws the middle in its own way (§11.10–11.16, §11.21). On the phone the app is edge to edge, so the system
bars leave 776 dp (gestures) or 745 dp (three buttons), 747 dp on the S24 at 450 dpi; there row 1 and the thumb zone
keep their size and the middle gives way (§11.4).

| Zone | y (dp) | Content |
|---|---|---|
| Row 1 | 40–86 | **Capsule**, the whole row (full width, centred; §11.11), with three labelled segments: `Loop 1 min` · `Pod 1d 4h left` · `Sensor 9d left`. A red segment with an action carries a chevron. No sheet or scrim ever covers this row. Each segment is a tap target of at least 48 dp |
| URGENT banner | from 94, only when present | An AAPS URGENT notification as a filled banner with its consequence. It cannot be dismissed here. It pushes the content down, and the number takes its compact size (56 dp in Family; Orbit takes its compact form, §11.15) |
| Hero | from 100 | The glucose value in fixed dp (64 dp, weight 500 in Family; Halo 76 dp, Glass 72 dp, Orbit SemiBold up to 100 dp), lit in pale mint only while all is well (§11.8), with the arrow beside it (in Halo under it). LOW is an outlined tile (Halo and Orbit: the ring closes); URGENT LOW is a filled block (in Family its number at 72 dp). Stale and frozen are smaller (56 dp in Family) and grey; stale has a red strike |
| Meta line | under the hero, only while it says something | The state word or pill, none in range (Above range, HIGH, LOW, NO DATA, FROZEN?, last LOW; URGENT LOW's pill sits inside its block), the age from 6 min ("8 min ago"), or "last reading 14:12" for old or missing glucose. No delta: a tap on the number or this line opens Glance, whose first row is the change in 5 min (§11.8). Orbit keeps the watch's delta · age row under its number (§11.15) |
| Loop line | only while it says something | What the loop or pump is doing, in words (§4.4) |
| Curve | elastic | The quiet 3 h curve (§11.8): no chip, legend, axis labels or tier lines. The neutral 10 line and the dotted 3,9 line, insulin drops, carb diamonds and SMB ticks, a purple line for a running TT, and the AAPS forecast as a dotted line when it is on. A double tap cycles 3 / 12 / 24 h (also More → Curve, next to "What the marks mean"); press and hold for the value, the amount or the grams at a past time. Orbit draws it inside its ring |
| **Thumb zone, fixed** | | |
| Context slot | ends at 580 | At most one row: the highest-priority state with its fixing verb (§4.5) |
| Facts (pill row, 48 dp) | 12 dp under the slot | Two quiet pills (§11.18): left, above Insulin, **"1,25 U active"** (and "◇ 43 g" from 5 g of active carbs; Orbit "IOB 1,25 U"); right, above Target, the violet **"TT 7,8 · 1 h 12"**, "Target 5,5 · modified", or a quiet "Target 5,5" (no pill, its tap is Target's). A tap grows the pill's card over the screen: the last bolus, the split, active carbs, the carbs trace; the TT's source, end and the target after it |
| Buttons | 664–736 | **Insulin** and **Target**, 56 dp tall (72 dp in the first design frame). They never move and nothing takes their place |
| Bottom row | 746–792 | The add-on pair: **Full AAPS** on the left, **⌃ More** on the right, the same chip (32 dp drawn, 48 touched; 12 dp under Insulin and Target, 4 dp over the screen's edge). Their labels are measured in the app's own text style, so the pair is as wide as the wider label needs ("AAPS" only where "Full AAPS" or "Volles AAPS" does not fit; §11.21). Between them a quiet "n notes" chip while AAPS notifications are unread (amber with "!" when important) and the stock pump activity (§11.11) |

Sheets are in-window, not the M3 `ModalBottomSheet`, so Row 1 (the capsule) and the root bolus overlay stay visible and tappable. Their top edge starts below Row 1. A sheet covers the bottom row, Full AAPS with it: its Cancel sits there, out of the Insulin and Target spot. Full AAPS is one tap from the home screen in every state; Back, Cancel or a tap above closes any sheet, and More keeps "Open full AAPS" (§7, §11.11).

Under the spot where the home Insulin or Target button was (y 664–736), a sheet shows only text. The second tap of an impatient double tap therefore hits nothing. In addition, every touch that started before a sheet settled, and every touch in the 400 ms after, is ignored.

### 4.2 Colours and shapes (never colour alone)

| State | Colour | Second cue |
|---|---|---|
| In range | Pale-mint digits with a soft glow and a mint arrow while lit (fresh, in range, nothing abnormal, §11.8); neutral when unlit | No word: every other state carries its word or shape, and the light only goes out, it never hides one |
| Above range (10 to 13,9) | Amber number | The word **Above range** |
| HIGH (from 250 mg/dL) | Amber number | Outlined **HIGH** pill |
| LOW (< 3,9) | Vermilion number | **Outlined tile** (Halo and Orbit: the **closed ring**) + LOW pill. Insulin keeps its label; its menu opens with a red low warning (§11.17) |
| URGENT LOW (< 54 mg/dL, or below LOW while falling fast) | Deep urgent fill #A81B33 with a 2 dp vermilion edge (dark) | **Filled block** + filled URGENT LOW pill |
| Stale (12 to 30 min) | Grey number with a red strike, smaller (56 dp in Family) | NO DATA pill, hatched gap on the curve, hollow dot. A stale low keeps "last LOW" |
| No data (from 30 min) | – –, never the old value | NO DATA pill, "last reading 13:47" and the row "No glucose for 45 min" |
| Readings look frozen (AAPS flags them flat, §11.7) | Grey number at the stale size, no arrow, no delta, no strike (it is not old) | **FROZEN?** pill (German **FRAGLICH**), "last value 6,2 (looks frozen)", red row. A low keeps its tile and word |
| Loop states | Mint / amber / red | Glyph shape (full ring, broken ring, dashed ring, pause disc, stop disc, cross) **plus a word** |
| No insulin flowing (pod fault) | Arrow and now-dot turn grey; no "In range" word | Banner + "Stopped" + "Fault" |

**Dark at night:** from 22:00 to 07:00, Calm home uses the dark palette even when the phone is in light mode. This is the setting "Dark at night", on by default.

### 4.3 The capsule: one meaning everywhere

- **Loop:** minutes since the last loop run (`Loop.lastRun.lastAPSRun`). It is amber from 6 min and red from 15 min (the watch rule, and the LoopWatchdog default). The **same rule applies on every screen**. A restart shows "–", never a fake OK.
- **Pod and Sensor:** **time left**, always with the word "left". Time left is the stock status-light critical age minus the age:
  - Pod: 72 h − 1 d 20 h = 1 d 4 h left. Full AAPS shows the age (1 d 20 h), and the two always add up to 72 h. More shows both ("Pod · 50+ U / 1 d 20 h old · due So 18:40 / 1d 4h left").
  - Sensor: 15 d − 6 d = 9 d left. This needs the sensor critical age set to 360 h for the 15-day Libre 3 Plus (owner question).
- Amber and red follow the stock WARNING and CRITICAL levels, always with a word.
- The life bars are gone. Testers read them as reservoir level, or could not see them at all.

### 4.4 Loop words: one word per state, never "insulin stops" for a pause

| Running mode | Capsule (Loop) | Loop line / row | Tone |
|---|---|---|---|
| Closed loop, basal normal | ring, `1 min` | (none) | |
| Closed loop, adding insulin | ring | "**Loop is adding insulin**" / "Temp basal 2,10 U/h · SMB 0,40 U 2 min ago" | neutral |
| Closed loop, reducing | ring | "**Loop has stopped basal** · 0 U/h since 02:58" (or "has lowered basal") | neutral |
| Old glucose | dashed ring, red `20 min` | "**Pump: temp basal 0,60 U/h until 14:42** / then normal basal" | red |
| Loop not running (watchdog) | broken ring, red `16 min` | Row: "Pump: temp basal 1,40 U/h until 14:46 / Then normal basal · no new SMB" | red |
| Paused by you | pause disc, amber **Paused** | Row: "Loop paused by you until 15:32 / Normal basal continues · no SMB or temp basal" + Resume | amber |
| Paused after a clock change | pause disc, amber **Paused** | "Paused after clock change · resumes 05:12" | amber |
| Open loop / LGS | ring, amber `Open` / `LGS` | "Open loop · AAPS suggests, you accept" / "Low glucose suspend only" | amber |
| Pump disconnected | plug, red **Off** | "Pump disconnected until 15:02 · no insulin at all" | red |
| Pump or pod not delivering | stop disc, red **Stopped** | URGENT banner: "Pod fault · insulin stopped" | red |
| Loop disabled | cross, red **Off** | "Loop disabled · normal basal continues, no automatic dosing" | red |

The wording follows `PumpCommandGate` and `RunningModeReconcilerIntegrationTest:218`:

- **Pause/suspend:** no SMB and no temp basal (also no low temp); normal basal continues; a manual bolus is allowed.
- **Disconnect:** no insulin at all; a bolus is blocked.

The row and the loop line are de-duplicated: when the context row already states the mode, the loop line is not shown.

### 4.5 Context slot (one row, thumb reach, first match wins)

| # | State | Row | Verb |
|---|---|---|---|
| 1 | Manual bolus running | "Delivering 0,45 of 1,00 U" + progress | **Stop** (acts at once, no confirm: stopping is always safe) |
| 2 | Urgent fix | Pod fault: "Change the pod / Used a pen meanwhile? Record it." · Loop not running: what the pump delivers now · Pump not reached | **Open pod** + **Record pen dose** · **Check loop** |
| 3 | Low, urgent low, carbs required | "Glucose is very low / AAPS: 20 g carbs needed" (the amount only when AAPS posted it) | **Carbs eaten** (opens the stock Carbs dialog). After recording, the row reads "20 g recorded 03:13", so a second log is visible. "Carbs needed" (not low) also has a quiet **OK** beside it: no dialog, it hides the row until AAPS asks for 5 g more, glucose goes low, carbs are entered or 30 min pass (§11.13). A LOW row has its own **OK** left of Carbs eaten (amended 30 Nov, §11.19): it hides the row for 15 min at most and less on a further fall, URGENT LOW, lost data or 5 g more. An URGENT LOW row has no OK and cannot be swiped away (owner, 30 Nov, §11.22) |
| 4 | No glucose from 12 min | "No glucose for 20 min / The loop is not acting on old data" | **Open Juggluco** |
| 5 | Eat reminder | Stock `EatReminderBanner` state | Stop / +5 min |
| 6 | Paused, disconnected, clock-change pause | Mode in words with its end time | **Resume** |

The pill row (§11.18) sits 12 dp under the slot, the buttons 8 dp under it. The low row is red in an urgent low, so it matches the block above it. The verb is "Carbs eaten", not "Log carbs", so nobody reads it as paperwork before eating. The copy never invents a gram figure. While an OK holds, the slot goes to the next rung (often none: the screen is calm), but the number stays unlit as long as AAPS asks for carbs.

Swipe a warning away (§11.19, owner 30 Nov 2026): rows 3 to 6 and the optional "In range 24 h" line can be swiped away (or hidden with TalkBack's "Hide"); a 48 dp Undo strip holds the slot for 6 s, then the slot goes to the next rung. Rows 1 and 2 (a bolus, a pod fault, a suspended pod, the loop not running, the pump not reached) never move. Each dismissal comes back when it matters (`RowDismiss`), and More lists what is hidden with **Show**.

Said once (§11.9): the row never repeats the URGENT banner above it. Under a "Pod not reached" banner there is no pod row and under a "Loop not running" banner no loop row; the slot goes to the next state of the ladder (a low keeps its row with **Carbs eaten**), and the verb stays one tap away in row 1 (Pod segment, Loop segment). Behind a newer URGENT notification the row says it as before ("Pod not reached since 14:28" with what the pod runs). Under the missed-readings banner the no-glucose row keeps its age and **Open Juggluco** but not the banner's sentence; the pod-fault row is the next step, not a repeat (C23), and stays.

### 4.6 The Insulin button: locked only when no stock path makes sense

| Availability | When | Button | Opens |
|---|---|---|---|
| Normal | Everything fine; also a fresh LOW or URGENT LOW (owner, 30 Nov 2026, §11.17) | **Insulin** | Insulin menu (06a). In a low a red warning on top names the value and the trend: "Glucose is low: 3,6 and falling slowly. The calculator counts it. Any amount does not." From build 1611 the default is the insulin sheet ([insulin flow](../insulin-flow/DESIGN_AND_PLAN.md)): the same warning on its first screen, on Own amount and on the pump confirm, the quick amounts still offered (before the keypad when the sheet opens in a low), every dose through the confirm and the hold. A low locks no screen |
| **AAPS dialogs only** | Paused by you; glucose 12 min or older (a stale low too: its warning reads "Last reading was low: 3,6 at 14:12."); loop not run for 15 min or more, or not yet run after a restart; pump or pod not reached; readings flagged flat or doubled | **Insulin** (no padlock). The reason is in the menu (C22). Readings that look frozen and a pod not reached also name it on the button in amber: "Fingerstick first", "Check pod first" (§11.7) | Menu without quick amounts: Calculator (fingerstick possible) and Any amount |
| Locked | Bolus running; bolus less than 60 s ago; pod fault, no pod or pump not ready; pump disconnected; super bolus; clock-change lock; AAPS starting. Never for a low alone (§11.17) | Padlock + reason ("Pod fault", "Just given", …) | Tap: a short sheet with the full reason. More → Any amount (stock dialog, also record-only) stays reachable, except while a bolus runs |
| Just bolused | 60 s to 15 min after a manual bolus | **Insulin** · "1,00 U · 2 min ago" in blue | Menu, as normal |
| Client phone | `masterOrPairedClient` false | "Viewing only" | – |

These rules come from `WidgetLogic.bolusBlock`. Calm home adds one rule on top: **quick amounts are off while the loop is late**. That only makes it stricter than the widget, never looser, **except in a low**: the widget's LOW block is the one block Calm home leaves out (owner, 30 Nov 2026, §11.17). The safety net (`bolusInputLowBlind`) still locks on every other widget block. From build 1611 the home widget's calculator pill and the watch's quick-bolus picker follow the same rule (a warning, no LOW lock; `WidgetLowWarning.calculatorBlock` is the same low-blind rule); only the widget's quick-bolus pills (off in the real build) keep their LOW lock.

### 4.7 Actions: every control ends in an existing AAPS path

| Control | Calls | Confirm |
|---|---|---|
| Insulin → Calculator | `NavigationRequest.Element(BOLUS_WIZARD)` | Stock wizard |
| Insulin → Any amount / Record pen dose | `Element(INSULIN)` | Stock |
| Insulin → quick amount (step 6, gated) | The shared quick-bolus controller (`WidgetBolusFlow` → `BatchExecutor.prepare/commit`) | Review sheet + 1 s hold |
| Target → preset | `QuickLaunchAction.TempTargetPreset(id)` → `MainViewModel.requestTempTargetPresetConfirmation` | **Exactly one**: the stock master OkCancel |
| Target → Custom / Change or end | `Element(TEMP_TARGET_MANAGEMENT)` | Stock |
| Loop segment, More → Modes | `Element(RUNNING_MODE)` | Stock |
| More → Pause loop 1 h / Disconnect pump… | `RunningModeManagementViewModel.executeAction`, same arguments as the stock buttons | Stock master confirm |
| Resume | Same Resume action | Stock |
| Stop | The existing cancel used by `BolusProgressOverlay`. For SMB: the re-hosted `PumpActivityDialog` | none |
| Carbs eaten, More → Carbs | `Element(CARBS)` | Stock (it can also set the Hypo target) |
| OK on "Carbs needed" | `RowDismissStore.dismiss` → `CarbsAckStore` (in memory); the stock `NotificationManager.dismiss(CARBS_REQUIRED)` once the Undo strip ended without Undo, as a dismiss in AAPS's notification list does (§11.13, §11.19) | none (it gives no insulin or carbs and changes nothing the loop reads) |
| Swipe a row away, OK on LOW, TalkBack "Hide", Undo, More → Show | `RowDismissStore` (in memory, display only, §11.19) | none (nothing is sent, stored or logged; no alarm, sound or loop input changes) |
| Open pod | `Element(PUMP)` | Dash dialogs |
| Open Juggluco | Launch intent of the BG source app | – |
| n notes | The stock `NotificationBottomSheet`, in-window below Row 1 | – |
| Full AAPS / ‹ Calm home | Swaps the stock `OverviewScreen` in the same slot. Back returns. For 400 ms after the switch every touch over the stock screen is ignored (a double tap on Full AAPS never lands on the stock bottom bar's Treatments) | – |

Every protected element goes through `ElementNavigator` / `onNavigate`, so the BOLUS protection (PIN or biometrics) applies. With protection on, "pause in 2 taps" means 2 taps plus the PIN step, which is intended.

## 5. What is visible

- **Always, in calm:**
  - the capsule (Loop age, Pod left, Sensor left) and Full AAPS;
  - the glucose number and arrow (the state word only outside the range, the age from 6 min; Orbit also shows the
    delta and the age, as the watch does);
  - the 3 h curve with insulin and carb marks (and the AAPS forecast when allowed);
  - active insulin, and active carbs from 5 g, at rest; the last bolus one tap away (the IOB pill's card, §11.18);
  - a quiet "Target 5,5";
  - **Insulin** and **Target**;
  - More.
- **Only while true:**
  - the URGENT banner;
  - the loop line;
  - one context row with its fixing verb;
  - active carbs from 5 g;
  - the running TT (value, "TT", time left); its source and end one tap away;
  - lock reasons;
  - the just-bolused hint;
  - the notes chip;
  - "Viewing only" on a client phone.

## 6. What is hidden, and how it is reached

Rule: at most one level of hiding. Every gesture is only a shortcut for a visible tap path, and everything here also exists in Full AAPS. This table is the acceptance checklist.

| # | Hidden control | Visible tap path | Shortcut |
|---|---|---|---|
| 1 | Pause loop 1 h | More → Pause loop 1 h (2 taps + AAPS confirm) · Loop segment → Loop status sheet → Modes (the AAPS screen; ship round, Loop adoption 2) | – |
| 2 | Disconnect pump, other durations, modes, Resume | More → Disconnect pump… / Modes · Loop segment → Modes · row "Resume" · while paused More offers Resume with the pause's end, never a second "Pause loop 1 h" | – |
| 3 | Calculator | Insulin → Calculator · More → Calculator | Hold Insulin |
| 4 | Any amount, pen record-only | Insulin → Any amount · More → Any amount · pod-fault row "Record pen dose" | – |
| 5 | Carbs | More → Carbs · low row "Carbs eaten" | – |
| 6 | Custom target, end target | Target → Custom target… · Target while running ("Change or end") | Hold Target |
| 7 | Scenes | More → Scenes (the stock scene screen, every scene) | – |
| 8 | Profile switch / % | More → Profile % | – |
| 9 | BG check, note, sensor insert | More → BG check / Note | – |
| 10 | Notifications | Dock "n notes" chip · More → Notifications · tap the URGENT banner | – |
| 11 | Pod detail (end time, reservoir), Dash screen | Pod segment · More → Devices · Open pod | – |
| 12 | Sensor detail, CGM app | Sensor segment · More → Devices · Open Juggluco | – |
| 13 | Last 24 h: time in range 3,9–10, TDD, average (the widgets' numbers, C31) | More → Last 24 h · optional home line "In range 24 h" (C37) | – |
| 14 | Glance detail: the change in 5 min, eventual BG, ISF with the AutoISF factor **from the last loop run**, profile, basal, SMB list | Tap the number or the line under it | – |
| 15 | Active insulin split, last bolus, carbs detail | Tap the IOB pill (inline card, §11.18) · Orbit: the IOB disc | – |
| 16 | 12 h and 24 h curve (the night), the legend of the marks | More → Curve: 3 h, 12 h or 24 h, and What the marks mean (C34, Loop adoption 8) | Double tap the curve: 3 / 12 / 24 h, back to 3 h after 2 min or when you leave the app |
| 17 | Value at a past time | – (information only) | Press and hold the curve |
| 18 | Calm home settings | More → gear · AAPS settings → Calm home | – |
| 19 | Everything else (history, automations, profiles, pod activation, objectives) | Full AAPS (bottom row, left) · More → Open full AAPS | Back from Full AAPS returns |
| 20 | A context row the owner swiped away (§11.19) | More → "Hidden on home: Low · back by 14:47" → **Show** · Undo in the strip for 6 s · it comes back by itself when it matters | Swipe the row (or TalkBack "Hide") |

A dismissal hides only the row. The light, the Insulin and Target locks and warnings, the facts card's safety folds,
a running bolus and the sheets read the row before any dismissal (`CalmHomeState.rawContext`), so hiding a row never
changes what they show or allow (§11.19).

## 7. Never hidden (safety)

These are also listed on the setting page's "Always shown, cannot be turned off" card. They cannot be configured away.

- AAPS **URGENT notifications** as a filled banner that cannot be dismissed. The owner has turned off AAPS's Android notifications, so the app is his alarm surface. AAPS's own alarms and sounds are unchanged.
- **Pod and pump errors**, with the consequence in one sentence.
- **Loop state** in words, and the loop age, one rule on every screen.
- **What the pump delivers now** in any abnormal state (temp basal until …, then normal basal; or no insulin).
- **Old or missing glucose**, with one age.
- The words **LOW** and **URGENT LOW**, with their shapes, on the number: never hidden. Their row (with **Carbs eaten**
  and AAPS's grams) may be hidden by the owner (amended 30 Nov 2026, owner decision, §11.19): with its OK or a swipe,
  for 15 min at most, and it comes back at once on a further fall of 0,5 mmol/L (9 mg/dL), URGENT LOW after LOW, lost
  data or 5 g more carbs; the number stays red, the light out, Insulin's low warning on. The OK on the in-range "Carbs
  needed" row ends the moment glucose is low (§11.13).
- The rows that need action never move and have no Hide: a running or finished bolus, a pod fault, a suspended pod,
  the loop not running, the pump not reached (§11.19).
- A **running bolus** with **Stop**.
- **Active insulin directly above Insulin; the last bolus one tap away (IOB card), in the Insulin menu's strip, and for
  15 min on the Insulin button** (amended 30 Nov, the owner's input, §11.18). The review step repeats them with
  glucose, arrow, age and carbs.
- A **running temp target with its value, "TT" and time left on Target's side; source and end one tap away**
  (amended 30 Nov, §11.18).
- The **unread-notes chip**.
- **Full AAPS**, one tap from the home screen in every state (the bottom row's left chip, §11.11). An open sheet
  covers it, as it covers the unread-notes chip; Back, Cancel or a tap above closes the sheet, More keeps "Open full
  AAPS", and a safety state closes every sheet (below).
- **Pausing the loop** is at most 2 taps away (More → Pause loop 1 h), plus the AAPS confirm.
- No sheet stays over a safety state: an open sheet closes when the app stops and when a low, old or no glucose, a
  stopped loop, no insulin, a pod fault or suspension, or a context row of priority 1–4 starts (§11.4).

Calm home is composed **instead of** the stock overview, never beside it. So it must re-host everything the stock overview hosts:

- the `showAuthFailedDialog` OkDialog with `finish()`;
- the auto-open of the IMPORTANT and URGENT notification sheet;
- `PumpActivityDialog` (SMB Stop);
- `actionConfirmation` (scenes, automations);
- the eat reminder;
- the scene-expired state.

## 8. Research sources

External:

- **CamAPS FX** user guide: big value, a trend circle coloured by range, one graph, two equal mode buttons, details behind an "i", a 5 s bolus countdown. <https://a.storyblok.com/f/287658439214273/x/42ef378952/lop_bro_stepbystep_mstr-en.pdf>
- **LoopDocs, displays**: 3-icon HUD, a priority-ordered status row that is itself the action, loop ring green/yellow/red at 5/15 min, dashes after 15 min, neutral number. <https://github.com/LoopKit/loopdocs/blob/main/docs/setup/displays.md>
- **Trio docs, interface**: an oref relative; the adjustment row appears only while active. <https://github.com/nightscout/trio-docs/blob/main/docs/usage/interface.md>
- **Omnipod 5**: mode word, IOB, Last Bolus, Bolus button; Activity as a temp target. <https://www.omnipod.com/sites/default/files/Omnipod_5_Caregiver_Guide_iOs.pdf>
- **Tandem**: passcode or biometrics for every phone bolus; protection against accidental boluses. <https://www.tandemdiabetes.com/support-center/software-and-apps/tandem-tslim-mobile-app/article/prevent-accidental-boluses>
- **MiniMed app**: banner position shows urgency; badges are actions, not errors. <https://www.minimed.com/en-us/support/product-support/minimed-app/minimed-app-home-screen>
- **Dexcom G7**: a white (neutral) reading between the alert levels. <https://www.manualslib.com/manual/2576156/Dexcom-G7.html?page=34>
- **Gluroo**: tap the value or IOB for detail; HUD. <https://gluroo.com/?p=4216>
- **AAPS docs, AAPS 4 screens**: loop icon → Loop dialog; loop glyph shapes. <https://androidaps.readthedocs.io/en/latest/DailyLifeWithAaps/AapsScreens.html>
- **Apple HIG**:
  - charts: no interaction needed for critical information, fixed axis;
  - colour: never alone;
  - accessibility;
  - glanceable surfaces;
  - sheets: one at a time, a specific verb;
  - avoid self-dismissing UI.

  <https://developer.apple.com/design/human-interface-guidelines/charts> (also `/color`, `/accessibility`, `/sheets`, `/alerts`)
- **NN/g, progressive disclosure**: more than 2 levels usually means low usability. <https://www.nngroup.com/articles/progressive-disclosure/>
- **Google M3 Expressive research**: users found key elements faster, and a strong minority prefers calm designs. <https://design.google/library/expressive-material-design-google-research>
- **Samsung One UI**: viewing area on top, interaction area at the bottom. <https://developer.samsung.com/one-ui/layout/basic.html>
- **Android accessibility**: 48 dp targets and 4,5:1 contrast. <https://developer.android.com/guide/topics/ui/accessibility/apps>
- **Colour blindness**: Tidepool's shapes over red and green <https://www.tidepool.org/blog/colors-shapes-and-blood-sugars-a-look-into-our-process>; Okabe & Ito's palette <https://jfly.uni-koeln.de/color/>.
- **2025 RCT**: a plain-language interpretation next to the CGM graphic raised correct decisions from 74 % to 85 %. <https://pmc.ncbi.nlm.nih.gov/articles/PMC12420987>
- **Alarm fatigue** <https://pubmed.ncbi.nlm.nih.gov/38756430/>, and **Android 16 Live Updates** (later, for a running bolus or TT only) <https://developer.android.com/develop/ui/views/notifications/live-update>.

Internal (read-only, r6 = r3 for these paths):

- `ComposeMainActivity.kt:524`: the `overview = { OverviewScreen(…) }` slot, the single hook point.
- `AppNavGraph`, `AapsAppRoot` / `GlobalDialogHost` and `BolusProgressOverlay`.
- `MainViewModel`, `GraphViewModel`, `ChipsViewModel`, `StatusViewModel`.
- `BatchExecutor`, `ElementType` / `ElementNavigator`.
- `kusi/widgets`: `WidgetLogic`, `LockWidgetLogic`, `WidgetBolusFlow`, `WidgetStatsCache`.
- `kusi/safety`: the LoopWatchdog.
- `core/keys`: `IntKey.OverviewCageCritical` = 72 h, `OverviewSageCritical` = 240 h; `BooleanKey.GeneralSimpleMode` (`simple_mode`), which this feature never reads or writes.

Details are in `research/external.md`, `research/internal.md` and `research/needs.md`.

## 9. Beta panel

15 simulated testers in three panels of 5: simulated personas (AI), not real people; not a clinical or usability study. Each lived through a day (07:00, 08:00, 11:00, 14:00, 17:00, 03:00 and a pod error) using only the **refined** mockups. Scores run from 1 to 10.

| Tester | Profile | Confidence | Ease | Calm | Main finding |
|---|---|---|---|---|---|
| Jonas | 38, loop developer, AutoISF since 2.x | 7 | 8 | 7 | Loop age amber at 18 min but red at 16 min; pod life adds up to 96 h; forecast curls up in a low |
| Mira | 31, data analyst | 7 | 8 | 8 | Two pod numbers (age vs left); Today has no range or period; notes badge disagrees with home |
| Brigitte | 54, diabetes nurse | 8 | 8 | 7 | "Log carbs" reads as paperwork before treatment; padlock vs "Normal basal continues"; no pen-dose path in a pod fault |
| Tobias | 42, looper, two small kids | 8 | 9 | 8 | Meal bolus always Insulin → Calculator; light theme at night glares |
| Sabine | 47, one year on AAPS | 6 | 7 | 6 | Capsule numbers have no words; "Paused" sounds as if it resumes by itself; wants a sign for "all good" |
| Gertrud | 67, reading glasses | 6 | 6 | 7 | Read the struck 7,1 as 7,4; jargon (IOB, SMB, UAM); the countdown rushes her |
| Lea | 19, diagnosed 4 months ago | 7 | 7 | 5 | The pod fault shouts in four places; amber row under a red block; "Hypo" sounds like a treatment |
| Reto | 35, trail runner, daily TTs | 8 | 8 | 8 | Wants the loop line while a TT runs; the pod bar looks like the reservoir; "Paused" is wrong for a pod fault |
| Dani | 29, night-shift paramedic | 8 | 7 | 7 | Two ages on the stale screen; forecast in lows; no automatic dark at night; 12 h view not discoverable |
| Joni | 24, impatient, taps twice | 7 | 9 | 8 | A double tap lands on sheet rows; a short tap on Hold gives no feedback; a fresh bolus leaves little trace |
| Sandra | 44, partner, no diabetes knowledge | 7 | 7 | 7 | "Quick insulin is off" reads as "the insulin is off"; might tap Target → Hypo in a panic |
| Lukas | 40, deuteranopia | 7 | 8 | 8 | "Paused" with the same glyph for pump and user (only red vs amber); life bars and the TT ring invisible |
| Ursula | 58, engineer, distrusts automation | 6 | 8 | 7 | What does the pump deliver now? Hidden notifications; forecast draws a recovery that has not happened |
| Lena | 33, minimalist designer | 8 | 9 | 8 | Six signals for one pod fault; developer text in the setting; "CHECKED BY AAPS" shouts |
| Marco | 50, motivation seeker | 8 | 8 | 9 | No time in range on the home screen; Calculator should come first |
| **Mean** | | **7,2** | **7,8** | **7,3** | |

All three panels independently praised the same things, and these were kept:

- read at the top, act at the bottom;
- Active insulin and the last bolus directly above Insulin;
- no preselected amount, the AAPS lines verbatim, and hold to deliver;
- "Nothing is given yet";
- a big Stop;
- filled block vs outlined tile for URGENT LOW vs LOW, which works in greyscale;
- strike-through, hatched gap and hollow dot for stale data;
- Full AAPS always visible, and "‹ Calm home" found on the first try;
- the 07 target sheet with exactly one stock confirm.

### 9.1 What changed after the beta

| Top issue (testers) | Change in the final design | Screens |
|---|---|---|
| Capsule numbers without words; pod age and time left mixed up; 96 h pod (Jonas, Mira, Sabine, Reto, Ursula, Sandra, Gertrud, Lukas, Lena) | Labelled segments `Loop` / `Pod … left` / `Sensor … left`; life bars removed; synthetic pod corrected to 1 d 20 h old + 1 d 4 h left = 72 h; More shows both "old" and "left" | all, 08, 09 |
| Loop age amber at 18 min, red at 16 min (Jonas, Ursula, Lukas) | One rule everywhere: amber from 6 min, red from 15 min. 04 is now red | 04, 05c |
| Forecast curls upward in a low (Jonas, Brigitte, Dani, Lea, Ursula, Sandra) | Forecast hidden in LOW and URGENT LOW (as well as stale glucose, loop late or not run, pod not delivering, bolus running). Renamed "AAPS forecast" | 03, 03b |
| Padlock during a user suspend contradicts "Any amount"; "Quick insulin is off" read as "insulin off" (Brigitte, Sabine, Sandra, Ursula, Reto) | New availability "AAPS dialogs only": no padlock, and the button opens the menu without quick amounts. The row says "Loop paused by you until 15:32 / Normal basal continues". The same rule applies to old glucose and a loop stall, so the lock logic is consistent | 05b, 04, 05c |
| "Log carbs" as paperwork; amber row under a red block; no amount at 2,9; double logging (Brigitte, Sabine, Lea, Dani, Joni, Sandra) | Row in the urgent tone. The verb is "**Carbs eaten**", with an apple icon. The AAPS carbs amount is shown whenever AAPS posted one. After recording, the row shows "20 g recorded …" | 03, 03b |
| "Paused" for both a pod fault and a user suspend; four or six signals for one pod fault (Lukas, Lea, Ursula, Sandra, Lena, Reto) | "Paused" (pause disc, amber) only for a user pause. A pod fault is "**Stopped**" (stop disc, red) + Pod "Fault" + one banner + one row with Open pod. The duplicate loop line is removed | 05, 05b |
| No pen-dose path during a pod change (Brigitte) | "Record pen dose" in the pod-fault row (stock Insulin dialog, record only) | 05 |
| Calm green hero during a pod fault; Target active with no delivery (Dani, Ursula, Joni, Reto) | Arrow and now-dot turn grey, with no "In range" word. Target is locked "Pod fault". Active insulin reads "As reported before 14:27" | 05 |
| Two or three ages on the stale screen; struck 7,1 read as 7,4; the comma hits the pill (Gertrud, Dani, Lena, Sandra) | One age: capsule "20 min" = row "20 min"; the meta line shows the clock time "last reading 14:12". The hero is smaller (96 dp), grey, with a **red** strike and more space below | 04 |
| What does the pump deliver now? (Ursula, Jonas) | The loop line or row states it: "Pump: temp basal 0,60 U/h until 14:42, then normal basal" | 04, 05c |
| "BG check" suggests the phone measures or feeds the loop (Jonas, Sandra) | Removed from the stale row (still in More). One verb: Open Juggluco. A meal fallback goes through Insulin → Calculator with a fingerstick | 04 |
| Light theme glares at 03:00 (Brigitte, Tobias, Dani, Gertrud) | "Dark at night" 22:00–07:00, on by default. 03 renders dark in the light theme | 03, 09b |
| Notes count on home vs More disagree; the bell reads as an alarm (Mira, Ursula, Lea) | One rule: the chip shows whenever any are unread, and More shows the same count. The bell icon is removed (quiet count chip); IMPORTANT gets an amber outline | 02, 08 |
| Insulin default vs mockups; Calculator two taps deep (Tobias, Sabine, Marco, Lea) | The default "Opens: Insulin menu" matches 06a. **Calculator is the first and largest row**, with the hold-Insulin shortcut named. Quick amounts sit below it and only exist after step 6 | 06a, 09b |
| Double tap lands on sheet rows (Joni, Gertrud) | Under the home-button spot the sheets show only text; 400 ms input lockout on every sheet | 06a, 07 |
| A fresh bolus leaves little trace (Joni) | For 15 min the Insulin button reads "1,00 U · 2 min ago" | 06d |
| The countdown rushes; "SMBs paused" feels like guilt; "CHECKED BY AAPS" shouts (Gertrud, Lea, Sabine, Lena) | "Valid until 14:33 · after that: Check again". "The loop holds SMBs while this is open". Sentence-case "Checked by AAPS". The hint is in text2 | 06 |
| Loop line missing during sport; "by automation" for a self-set TT; the ring is invisible (Reto, Dani, Ursula, Gertrud, Lukas, Lena) | The loop line is shown while it says something (also during a TT): "Loop has lowered basal · 0 U/h since 14:20". 07b says "Activity · set by you". The ring is removed | 07b |
| Jargon: IOB, COB, SMB, UAM, "From profile"; ▼ marks read as "falling" (Gertrud, Sandra, Lea, Lena) | "Active insulin", "Active carbs", "AAPS forecast"; the loop line in words first ("Loop is adding insulin"). Insulin marks are drops with "4,2 U". "From profile" removed. The Hypo preset reads "Higher target after a low" | all |
| No "all good" sign; the delta has no basis (Sabine, Gertrud, Jonas, Mira) | The mint word "In range" (the number stays neutral); delta "+0,1 in 5 min" | all |
| Detail taps not discoverable; no 12 h hint; no gridline above 10 (Jonas, Dani, Mira, Marco) | A chevron after the meta line; a "3 h ⌄" chip; a 15 gridline when the axis extends to 18 | all, 02 |
| More → Today unlabelled; Average equals the current value (Mira) | "Today since 00:00 · range 3,9–10", "Insulin so far 21,6 U", "Average 6,8" | 08 |
| Developer text in the setting; "Off by default" next to an ON switch (Sabine, Gertrud, Lena) | Plain setting copy, no key names. Adds "Dark at night", "Today in range" (off) and "AAPS alarms and sounds work exactly as before" | 09b |
| External-link icon on Full AAPS (Lena) | "Full AAPS ›" (stays in the app) | all |
| The comma descender sticks out of the LOW and URGENT LOW block (Jonas) | Block padding fixed | 03, 03b |
| Motivation: time in range on the home screen (Marco) vs hide it (Lena) | Optional "Today in range" line, off by default (owner question) | 09b |

Not changed, with the reason:

- **Stop has no confirm.** Stopping a bolus is always safe, and a confirm would delay it.
- **Target is not hidden during an urgent low (Sandra).** The Hypo TT is a legitimate AAPS action. The preset now says what it does, and the red "Carbs eaten" row is the brightest control.
- **Carbs stay two taps away before sport (Reto).** One more big button would break the minimal brief. More → Carbs, or Carbs eaten when low.

The final screens were **not** re-tested. Before step 1, a short re-test of 03, 04, 05, 05b and 06a with 3 or 4 of the same testers is recommended.

## 10. Build plan: simple to hard

**Where:** its own branch `kusi/4.0.0-simple-home`, based on `integration/kusi-4.0.0-r6`, with one commit series per step. It is not merged into the integration line until the owner approves.

**Shape:** everything new lives in one new module, `kusi/calmhome`. There is **one thin hook** in core: the `overview = { … }` slot in `ComposeMainActivity` (about 8 lines, marked `// KUSI: calm home`).

**Wiring, no logic:**

- `settings.gradle` include;
- `app/build.gradle.kts` dependency;
- the `prefs-schema.txt` lines;
- a `KUSI_PATCHES.md` entry with a hook-present test.

**Rules for every step:**

- Run the unit tests of the affected modules before any build.
- Install only at a quiet moment and with the owner's go-ahead.
- This feature is phone-only, so the watch app and the weardata contract do not change.

**Module layout** (`kusi/calmhome/src/main/kotlin/app/aaps/kusi/calmhome/`):

- **Plugin and keys:**
  - `CalmHomePlugin.kt`: a `PluginBaseWithPreferences`, `@MetroIntKey(255)`.
  - `CalmHomeKeys.kt`: `kusi_calm_home` (false), `kusi_calm_home_remember_full` (false), `kusi_calm_home_dark_night` (true), `kusi_calm_home_forecast` (true), `kusi_calm_home_tir` (false).
- **Pure logic, `model/`** (no Android, unit-testable): `CalmHomeState`, `CalmStateMapper`, `LoopWords`, `ContextSlot`, `InsulinAvailability`, `DeviceLife`, `ForecastRule`.
- **Composables, `ui/`:** `CalmHomeScreen`, `StatusCapsule`, `Hero`, `CalmCurve` (Canvas), `FactsRow`, `ThumbButtons`, `ContextRow`, `Dock`, `CalmPalette` (including the night rule).
- **Sheets, `ui/sheets/`:** `InWindowSheet`, `InsulinMenuSheet`, `LockReasonSheet`, `TargetSheet`, `MoreSheet`, `GlanceSheet`.
- **Host, `host/`:** `CalmHomeHost` (calm vs Full AAPS, `BackHandler`, the way-back pill) and `ReHost` (auth-failed, notification auto-open, PumpActivity, actionConfirmation, eat reminder, scene expired).
- **Actions, `nav/`:** `CalmActions`, which maps every control to an existing `NavigationRequest` or action.

**Screenshot tests:** Robolectric with Compose (`createComposeRule`) and golden PNGs. Use Roborazzi in the kusi module's test scope if adding one version-catalog line is acceptable; otherwise use `captureToImage()` with a small golden-compare helper, which needs no new dependency. Each screenshot runs in dark, light and night, and at font scales 1,0 and 2,0.

| Step | Scope | Files | Tests | Dosing-relevant |
|---|---|---|---|---|
| **1. Read-only Calm home** | **Setting:** `kusi_calm_home`, off by default; never touches `simple_mode`. **Hook:** in the overview slot. **Screen:** capsule, hero, state words, meta line, curve with forecast rule, facts, URGENT banner, loop line, read-only context rows. Their fixes only navigate: Open pod, Open Juggluco, Check loop → `Element(RUNNING_MODE)`, the stock Stop. **Thumb zone:** one large "Full AAPS" button where Insulin and Target will go. **Also:** "Viewing only", Dark at night, Full AAPS ↔ "‹ Calm home" with Back, and **all re-hosts** | NEW `kusi/calmhome/**` (plugin, keys, `model/*`, `ui/*` except sheets, `host/*`) · HOOK `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` (overview slot) · `settings.gradle`, `app/build.gradle.kts`, `app/src/testFull/resources/prefs-schema.txt`, `KUSI_PATCHES.md` | **Unit:**<br>• `LoopWordsTest`: every running mode → word, glyph and line; never "insulin stops" for a pause<br>• `ContextSlotTest`: priority ladder<br>• `DeviceLifeTest`: age + left = critical age; 72 h pod<br>• `CalmStateMapperTest`: thresholds only from `WidgetLogic`/`LockWidgetLogic`, compared in mg/dL; stale 12/30 min; loop 6/15 min<br>• `ForecastRuleTest`: hidden in LOW, URGENT LOW, stale, loop late, pod not delivering, bolus running<br>• `CalmHomeKeysTest`: default off; exported; key guard<br>**Robolectric:**<br>• `CalmHomeHostTest`: off → stock only; on → calm; one screen composed at a time; Full AAPS and back; failed protection → `finish()`; URGENT auto-sheet consumed<br>• `HookPresentTest`<br>**Screenshots:** 01, 01b, 02, 03, 03b, 04, 05, 05b, 05c, 06c (read-only), 09 | **No.** Read-only, with no new action code. The re-hosts (auth-failed, SMB Stop) are safety-relevant, so they get a review |
| **2. Insulin button through the existing dialogs** | **Insulin menu** (06a, without quick amounts): Calculator → `Element(BOLUS_WIZARD)`, Any amount → `Element(INSULIN)`. **Availability:** Normal / AAPS dialogs only / Locked with reason, and the lock-reason sheet. **Context rows:** just-bolused hint, "Record pen dose" in a pod fault, "Carbs eaten" → `Element(CARBS)`. **Sheet infra:** in-window sheet (Row 1 stays live), 400 ms lockout, no control under the home-button spot, auto-close on bolus start or URGENT. **Setting:** "Insulin opens" (menu / Calculator / AAPS dialog) | `model/InsulinAvailability.kt`, `nav/CalmActions.kt`, `ui/sheets/InWindowSheet.kt`, `InsulinMenuSheet.kt`, `LockReasonSheet.kt`, `ui/ThumbButtons.kt` | **Unit:**<br>• `InsulinAvailabilityTest`: a table of every `bolusBlock` reason plus the loop-late rule. Property: every state that `bolusBlock` blocks is Locked or AAPS dialogs only, so Calm home is never looser<br>• `CalmActionsTest`: each control → exactly one `NavigationRequest`; protected ones only through `ElementNavigator`; client role → none<br>**Robolectric:**<br>• `InWindowSheetTest`: a touch before settle or within 400 ms is ignored; a double tap on Insulin opens the menu once and triggers nothing; Row 1 stays clickable while a sheet is open<br>**Screenshots:** 06a (gate off), 06d, lock sheet, 05 | **Yes, as an entry point only.** It opens the stock dosing dialogs with their own constraints and confirm, and adds no dosing code. Review: routing, protection, lock rules |
| **3. Temporary target** | **Target sheet** with the owner's presets: tap → `QuickLaunchAction.TempTargetPreset(id)` → the stock master OkCancel, **exactly one confirm**. **Custom target / Change or end** → `Element(TEMP_TARGET_MANAGEMENT)`. **Running TT:** outlined button, facts with source ("set by you" / "by automation") and end, purple curve line. **Pod fault:** Target locked | `ui/sheets/TargetSheet.kt`, additions to `CalmStateMapper` (TT text, reason, progress from `MainUiState`), `nav/CalmActions.kt` | **Unit:**<br>• `TtSourceTest`: manual vs automation vs scene<br>**Robolectric:**<br>• `TargetSheetTest`: a preset tap emits one request; Cancel emits none; no second confirm in kusi code<br>**Screenshots:** 07, 07b | **Yes, it changes a loop input** (the target). It uses only the stock quick-launch path and confirm; review that the preset ids and the single confirm are right |
| **4. Hidden controls** | **More sheet:** Loop and pump first (Pause loop 1 h and Disconnect through `RunningModeManagementViewModel.executeAction` with the stock arguments; Modes → `Element(RUNNING_MODE)`), the Actions grid, Devices (Dash end time with fallback to status-light age and level), Today (`WidgetStatsCache`), Open full AAPS, gear. **Notifications:** notes chip + in-window `NotificationBottomSheet`. **Glance sheet:** values from the **last loop run**, never recomputed. **Curve:** 12/24 h on the chip. **Shortcuts:** hold Insulin → Calculator, hold Target → Custom | `ui/sheets/MoreSheet.kt`, `GlanceSheet.kt`, `ui/Dock.kt`, `ui/CalmCurve.kt` (range), `nav/CalmActions.kt` | **Robolectric:**<br>• `MoreSheetTest`: Pause loop 1 h calls `executeAction` with exactly the stock arguments and the master confirm; Disconnect likewise<br>• `HiddenMapAcceptanceTest`: each of the 19 rows in §6 can be reached by taps only, at most 2 levels deep<br>• `GlanceSheetTest`: ISF and AutoISF factor are read from the last run<br>**Screenshots:** 08, glance, 12 h | **Partly.** Pause and Disconnect change the running mode, using the identical stock actions and confirm. Everything else is navigation or display |
| **5. Polish, accessibility, font scale, battery** | **TalkBack:** URGENT first in traversal; capsule labels ("Pod, 1 day 4 hours left"); hero caption ("7,1 millimoles, in range, steady, 1 minute ago"); curve summary; locked buttons announce their reason. **Size:** 200 % font scale with nonlinear scaling (hero in capped dp, the curve gives up height first, the thumb zone never scrolls); 48 dp targets. **Contrast:** greyscale and deuteranopia checks. **Motion and haptics:** "Remove animations" → cross-fade; haptics only for deliberate acts. **Battery:** no infinite animation; ages from the existing 30 s ticker; `collectAsStateWithLifecycle`; the curve redraws only on new data. **Options:** Today-in-range line, optional Halo hero style | `ui/*` (semantics, `CalmPalette`), `CalmCurve.kt` (draw cache) | **Robolectric:**<br>• accessibility checks (ATF) on every screen<br>• screenshots at font scale 1,0, 1,3 and 2,0 for 01, 03, 04, 05, 06a<br>• a recomposition-count test: the curve does not recompose on the age tick<br>**Device, later, with the owner:** one day with Battery Historian | **No** |
| **6. Quick amounts with hold to deliver** (optional, built last, gated) | **Controller:** extract the `WidgetBolusActivity` orchestration into **one shared controller** used by the widget and Calm home: APPLICATION + BOLUS protection before the sheet → `readSnapshot` + `bolusBlock` → `WidgetBolusFlow.prepare` → review sheet (06) → `acceptRefusal` → `commit` exactly once → **discard** on Cancel, swipe-down, Back, `onStop` and expiry. **Menu:** 0,5 / 1,0 / 1,5 tiles. **Review:** "Valid until … / Check again"; hold to deliver 1 s with a fresh touch-down; a TalkBack and Switch Access button with an explicit announcement. **Gate:** behind `KUSI_QUICK_BOLUS` | `kusi/widgets/.../QuickBolusController.kt` (moved out of `WidgetBolusActivity`), `kusi/calmhome/ui/sheets/ReviewSheet.kt`, `HoldToDeliverButton.kt` | **Unit:**<br>• `QuickBolusControllerTest`: protection before prepare; commit once; discard on every exit releases the SMB pause; expiry re-prepares; refusal on changed data<br>• `WidgetBolusFlowTest` unchanged and green<br>**Robolectric:**<br>• `HoldToDeliverTest`: early release sends nothing; a touch before settle is ignored; the TalkBack path asks for an explicit confirm<br>**Screenshots:** 06a with tiles, 06, 06c<br>**Device:** the **same supervised device test** as the widget quick bolus, and a **dosing review** | **YES.** This is the only step that starts a delivery from kusi code (through the existing `BatchExecutor` path). Separate dosing review, gate, supervised test |

**Effort (judges' estimate):**

- shared infrastructure about 5 d;
- steps 1–3 about 6–8 d;
- step 4 about 2 d;
- step 5 about 2–3 d;
- step 6 about 3–4 d plus the controller refactor and the device test.

In total, about 20 working days.

## 11. Open questions for the owner

1. **Number in range:** neutral white with the mint word "In range" (this design), or a green number as on the watch and widget?
2. **Quick amounts** on this screen at all (step 6)? If yes: 0,5 / 1,0 / 1,5 U, or 0,5 / 1,0 as on the watch? Hold 1 s, or a plain tap on "Deliver"?
3. **Target in calm:** a quiet "Target 5,5" (this design), or nothing until a TT runs?
4. **Forecast line** on by default (the AAPS UAM line, else IOB), or off?
5. **Loop-age colours:** watch 6/15 min (this design), or lock widget 15/30 min? One set for all surfaces.
6. **Sensor critical age** set to 360 h for the 15-day Libre 3 Plus, so that "9d left" is right? The stock 240 h fits 10-day sensors.
7. **Dark at night** 22:00–07:00 on by default: is that OK, or should it follow the phone's dark mode only?
8. **Today in range** on the home screen: off (this design) or on?
9. **State words** in English as in AAPS, or German as on the watch (TIEF, HOCH, Keine Daten)?
10. **Loop stall rule:** Calm home turns quick amounts off while the loop is 15 min late, which is stricter than the widget. Keep it, and should the widget follow?
11. **BOLUS protection** (PIN or biometrics) on, for when the partner holds the phone? Then "pause in 2 taps" becomes 2 taps plus the PIN step.
12. **Name:** is "Calm home" (described as "the simple start screen") fine? The key stays `kusi_calm_home`.

### 11.1 Chosen defaults for step 1 (28 Nov, until the owner decides)

Step 1 was built with these answers. Each one is a **chosen default**, not an owner decision; each can be changed
without touching dosing code.

| # | Question | Chosen default | Where |
|---|---|---|---|
| 1 | Number in range | **Chosen default:** neutral number with the mint word "In range" (this design) | `ui/Hero.kt` |
| 2 | Quick amounts | **Chosen default:** none. Step 6 is not built; no delivery code exists in Calm home. Step 1 has one large "Full AAPS" button where Insulin and Target will go | `ui/ThumbZone.kt` |
| 3 | Target in calm | **Chosen default:** a quiet "Target 5,5" (the stock target text), purple while a TT runs | `ui/ThumbZone.kt` |
| 4 | Forecast line | **Chosen default:** on (`kusi_calm_home_forecast` = true), UAM else IOB from the last run, hidden by `ForecastRule` | `model/ForecastRule.kt` |
| 5 | Loop-age colours | **Chosen default:** 6 / 15 min (watch rule, loop-watchdog default) | `model/LoopWords.kt` |
| 6 | Sensor critical age | **Chosen default:** the global AAPS setting is **not** changed. Calm home has its own display-only setting "Sensor life (Calm home)", `kusi_calm_home_sensor_life_h`, default 0 = follow the AAPS sensor critical age; 360 gives "9d left" for the 15-day Libre 3 Plus. Amber starts as many hours before the end as the stock levels have between warning and critical | `model/DeviceLife.kt`, `CalmHomeKeys.kt` |
| 7 | Dark at night | **Chosen default:** on, 22:00–07:00 (`kusi_calm_home_dark_night` = true) | `ui/CalmPalette.kt` |
| 8 | Today in range | **Chosen default:** off (`kusi_calm_home_tir` = false, reserved; the line comes with step 5) | `CalmHomeKeys.kt` |
| 9 | State words | **Chosen default:** follow the app's language through the string resources: English in an English app, German (TIEF, SEHR TIEF, HOCH, KEINE DATEN, Im Ziel) in a German app | `res/values*/strings_calm_home.xml` |
| 10 | Loop stall rule | **Chosen default:** not applicable in step 1 (no quick amounts). Calm home's loop-late rule stays in the design for step 2 and 6 | – |
| 11 | BOLUS protection | **Chosen default:** unchanged (whatever the owner has set). Every Calm home control goes through `handleNavigationRequest`, so the stock protection applies | `nav/CalmActions.kt` |
| 12 | Name | **Chosen default:** "Calm home", key `kusi_calm_home` | – |

Two more defaults step 1 needed:

- **Remember Full AAPS:** off (`kusi_calm_home_remember_full` = false): every start opens Calm home. With it on, the
  last screen is remembered on this phone only (`kusi_calm_home_last_full`, not exported).
- **Font size:** Calm home's text grows with the phone's font size up to 1,3 and then stops (the lock widget's cap),
  so the thumb zone stays on the screen; the hero is in dp. Full AAPS shows everything at the full size. Step 5
  replaces this with the planned nonlinear scaling.

### 11.2 Chosen defaults for steps 2 and 3 (28 Nov, until the owner decides)

Each one is a **chosen default**, not an owner decision. None changes a global AAPS preference; each can be changed
without touching dosing code.

| # | Question | Chosen default | Where |
|---|---|---|---|
| 2 | Quick amounts | **Chosen default:** none. The Insulin menu has only Calculator (`Element(BOLUS_WIZARD)`) and Any amount (`Element(INSULIN)`); no delivery code exists in Calm home | `ui/sheets/InsulinSheets.kt` |
| 3 | Target in calm | **Chosen default:** unchanged from step 1, a quiet "Target 5,5"; while a TT runs the facts show "Activity · set by you", the value in purple and "Until 15:44 · 1 h 12 min" | `ui/ThumbZone.kt` |
| 9 | State words | **Chosen default:** every new word follows the app's language through the string resources (English, German in `values-de`) | `res/values*/strings_calm_home.xml` |
| 10 | Loop stall rule | **Chosen default:** kept. A loop 15 min late (or not run since AAPS started) turns Insulin to "AAPS dialogs only", which is stricter than the widget, never looser. Since there are no quick amounts, the stock dialogs stay reachable | `model/InsulinAvailability.kt` |
| 11 | BOLUS protection | **Chosen default:** unchanged. Every Insulin, carbs and Target control goes through `handleNavigationRequest` or `handleQuickLaunchAction`, so the stock protection applies | `nav/CalmActions.kt` |

Further defaults steps 2 and 3 needed:

- **Insulin opens** (`kusi_calm_home_insulin_opens`, exported): **the menu** (Calculator + Any amount). The other
  choices open the stock calculator or the stock insulin dialog directly. An unknown value opens the menu. A locked
  button always shows the reason sheet first, whatever the setting says.
- **Lock reason sheet:** text only (reason, full sentence, context strip), no control. What fixes the lock lives in
  the context row (Stop, Open pod, Record pen dose, Carbs eaten) or in Full AAPS; More → Any amount comes with step 4.
- **Paired client:** Insulin is "AAPS dialogs only · the main phone checks them"; a control the phone's role does not
  allow (`ElementType.isAvailable`) is not shown, and Insulin then says "Not on this phone".
- **Just bolused:** "1,00 U · 2 min ago" on the button from 60 s to 15 min after a manual bolus; it wins over the
  "AAPS dialogs only" sub line.
- **Carbs recorded:** the low and carbs-required rows show the newest carbs entered in the last **30 min**
  ("20 g recorded 14:28").
- **Pod fault:** with "Record pen dose" offered, the row's sub line reads "Used a pen meanwhile? Record it.".
- **Double tap:** besides the 400 ms lockout, every navigation from Calm home is latched for **1 s**; the bolus Stop
  is never latched.
- **Auto-close:** a sheet closes on a bolus start, on a **new** URGENT notification (not the one it opened over), when
  its availability changes (the menu when Insulin locks, a lock sheet when the lock ends, the Target sheet when a TT
  starts), on Back, Cancel or a tap on the dimmed screen.
- **Thumb buttons:** fixed 72 dp; the dock below is 56 dp. The sheets mirror this: text only over the buttons, Cancel
  where the dock is.
- **Target while a TT runs:** the outlined button reads "Change or end" and opens the stock temp-target screen
  directly (no sheet). Without a TT, Target opens the sheet with the owner's presets and "Custom target…".
- **Preset sub line:** "Higher target after a low" for a Hypo preset; otherwise "Lower" / "Higher target" against the
  profile target (within 1 mg/dL: "Target"). Display only; the preset itself is read by id by the stock path.
- **TT source:** the active scene when its scoped TT is this one ("scene Sport"); reason Automation → "by automation";
  Wear → "from the watch"; anything else "set by you".
- **Target locked:** only on a pod fault (also while a TT runs) and where the role does not allow temp targets. It is
  not hidden during a low (the Hypo preset is a legitimate AAPS action).
- **German:** "Ändern, beenden" on the running Target button, so it fits the 72 dp button.

### 11.3 Chosen defaults for steps 4 and 5 (28 Nov, until the owner decides)

Each one is a **chosen default**, not an owner decision. None changes a global AAPS preference; each can be changed
without touching dosing code. No new delivery code: Pause and Disconnect run the stock running-mode action.

| # | Question | Chosen default | Where |
|---|---|---|---|
| 9 | State words | **Chosen default:** every new word follows the app's language through the string resources (English, German in `values-de`, "IE" for units). The mode name in More ("Now: Closed Loop") is the stock Translator's word from the running-mode view model | `res/values*/strings_calm_home.xml`, `ui/sheets/MoreSheet.kt` |
| 11 | BOLUS protection | **Chosen default:** unchanged. Pause, Resume, Disconnect and Reconnect ask the RUNNING_MODE protection (BOLUS), exactly as the stock `ElementNavigator` does for the running-mode screen; the gear asks the SETTINGS protection | `nav/LoopPump.kt`, `nav/CalmActions.kt` |

Further defaults steps 4 and 5 needed:

- **Loop and pump:** the buttons are the stock running-mode screen's own: Pause loop 1 h = `SUSPENDED_BY_USER` /
  `SUSPEND` / 60 min; Disconnect pump… opens the stock durations in place (15 and 30 min only where the pump allows
  them, then 1, 2, 3 h) = `DISCONNECTED_PUMP` / `DISCONNECT`; Resume and Reconnect = `RESUME`. A button shows only
  when the stock view model allows that mode now. Each tap calls `RunningModeManagementViewModel.executeAction` on the
  activity's own instance, which prepares the stock batch and shows the **stock OkCancel**; nothing changes before OK.
  While the stock state loads, no button is offered. On a client phone without a master, or where the role does not
  allow RUNNING_MODE, the section is not shown (Modes too). The context row's "Resume…" still opens the stock screen.
- **Actions grid:** Calculator, Carbs, Any amount, BG check, Note, Sensor change, Scenes, Profile %, Notifications.
  Each opens one stock element (`Element(...)`) through `handleNavigationRequest`. **Scenes** opens the stock scene
  screen unfiltered (it does not hide "Bathing"; the scene itself asks before it runs). **Profile %** opens the stock
  profile management. **Notifications** opens the stock notification sheet (the re-hosted `ModalBottomSheet`, not an
  in-window copy).
- **Devices:** the pod card shows the reservoir (`pump.reservoirLevel`, "50+ U" at or above the pump's maximum
  reading), the fault and "x old · y left" / "change due Sat 14:20" / "change overdue" from the status-light age and
  life; the Dash driver's own expiry is not read. The sensor card shows its life and "Open Juggluco". A tap opens the
  pump screen or the CGM app.
- **Today:** since 00:00 local time. Time in range 3,9–10 and the average come from the graph readings (the same
  `WidgetLogic.countTir` rule as the widget); insulin so far from the stock `TddCalculator.calculateToday()` (read
  only). It is not the widget's rolling 24 h `WidgetStatsCache`. No home line (the `kusi_calm_home_tir` setting stays
  reserved).
- **Glance:** a tap on the number or the meta line (chevron). Every value is read from `Loop.lastRun`: eventual BG,
  target, ISF (`variable_sens`), the AutoISF factor and its parts (`autoIsf`), autosens, IOB at the run, SMB on/off with
  the AutoISF reason, and what the run asked for after the constraints (temp basal, SMB, carbs). Nothing is computed.
  Without a run since AAPS started it says so.
- **Curve range:** 3 h by default; "3 h ⌄" and a tap on the curve step 3 → 12 → 24 → 3 h. The choice is remembered
  while Calm home is shown, not stored. At 12 h and 24 h the bolus and carb labels are left out (marks only).
  Press and hold the curve shows the value at that time, information only.
- **Hold shortcuts:** hold Insulin → the stock calculator, hold Target → the stock temp-target screen. On a locked
  button the hold shows the reason sheet, like a tap; viewing only, nothing.
- **Dock:** notes chip at the start, "⌃ More" at the end.
- **TalkBack:** the screen is one traversal group; the URGENT banner is read first, an urgent low second, then row 1.
  Spoken labels: "Loop, 1 minute", "Pod, 1 day 4 hours left", "7.1 millimoles per litre, In range, steady, 1 minute
  ago", a curve summary, "Curve, 3 hours. Tap for 12 hours.", locked buttons with their reason, hold actions named.
- **Font size:** the cap stays at 1,3 (the lock widget's), plus one-line texts that shrink to fit (autoSize) instead of
  being cut; two context verbs that do not fit side by side wrap. So the phone's 200 % font is never clipped and the
  thumb zone stays on the screen. Full AAPS shows everything at the full size.
- **Battery:** no endless animation; ages from the existing 30 s ticker; the curve's plot is a separate, skippable
  layer whose right edge moves in 5 min steps, so the age tick redraws only the now line, and the plot is drawn again
  only for new data or the next 5 min step. The forecast reaches the plot's right edge (up to 30 min ahead).
- **Gear:** opens Calm home's own settings page (`PluginPreferences`), behind the SETTINGS protection.

### 11.4 Chosen defaults from the review of steps 1–5 (28 Nov, until the owner decides)

An independent review ("fix-first") found that the 832 dp renders did not match the real S24: the app draws edge to
edge, so the status bar (about 39 dp) and the navigation bar (17 dp gestures, 48 dp three buttons) leave **776 dp** or
**745 dp**. More and the notes chip were squeezed to 0,5 dp, the curve was not drawn. It also found that an open sheet
could cover a new low, and that a suspended pod was called a pod fault. Each answer below is a **chosen default**, not
an owner decision. None changes a global AAPS preference or any dosing, loop, constraint or pump code.

| Topic | Chosen default | Where |
|---|---|---|
| Fit order | **Chosen default:** row 1 and the thumb zone (context row, facts, Insulin / Target 72 dp, dock) are measured first and never shrink. Only the middle gives way, in this order: the curve down to a strip, the hero number down to its comfort size (75 %), the curve strip goes, the hero down to 50 %, the banner's AAPS text to fewer lines (at least one). Only if even that does not fit, the middle scrolls (never seen in the tests) | `ui/CalmLayout.kt`, `ui/CalmHomeScreen.kt` |
| Curve strip | **Chosen default:** the full curve (chip, legend, labels, drop row) from 120 dp; from 40 dp a strip with the band, the readings, the forecast, the now dot, marks and boluses as blue ticks, no text; below 40 dp nothing. A strip is reserved (56 dp) before the hero grows back to full size | `ui/CalmCurve.kt`, `CalmFit` |
| Banner text | **Chosen default:** the banner's title and time never shrink; the AAPS text plus its consequence takes at most 4 lines and is cut with "…" when the screen is full. A chevron next to the time and a tap open the notes sheet with the whole text. The "+n more" line stays | `ui/ContextRow.kt` (`BannerTexts`) |
| Sheets over safety states | **Chosen default:** an in-window sheet closes when the app stops (screen off, another app), and when one of these starts while it is open: LOW, URGENT LOW (also from LOW), glucose 12 min old, no glucose, the loop segment red, the loop not running, no insulin flowing, a pod fault, a suspended pod, a context row of priority 1–4 (bolus, pod, loop, pump not reached, low, carbs, no glucose). A state that was there when the sheet was opened keeps it open (opened on purpose, e.g. More during a low); a high, a pause and the eat reminder do not close it. The sheet is never restored after a restart | `model/SheetGuard.kt`, `ui/CalmHome.kt` |
| Glucose on More and Glance | **Chosen default:** both sheets start with the glucose cell (value, arrow, state word and age; LOW outlined, URGENT LOW filled, old glucose struck through with the time of the last reading) next to active insulin, carbs and the last bolus | `ui/sheets/MoreSheet.kt`, `GlanceSheet.kt`, `StripCells.kt` |
| Pod suspended | **Chosen default:** a pod fault is only the OMNIPOD_POD_FAULT notification. A suspension without it (Dash `isSuspended`, mode SUSPENDED_BY_PUMP) is its own state: row "Pod suspended" / "Pod angehalten" (a tube pump: "Pump suspended" / "Pumpe angehalten"), "No insulin until delivery is resumed" / "Kein Insulin, bis die Abgabe fortgesetzt wird", **Open pod**; Insulin and Target locked "Suspended" / "Angehalten" with a reason sheet that says it is not a pod fault; More: "Delivery suspended" / "Abgabe unterbrochen". The capsule's pod word is "Stopped" / "Gestoppt" (like the loop): "Suspended" and "Angehalten" do not fit the capsule at font 1,3. A fault note wins over a suspension. Both still stop the loop segment (red) | `model/CalmStateMapper.kt`, `ContextSlot.kt`, `InsulinAvailability.kt`, `TargetModel.kt`, strings |
| Loading | **Chosen default:** until the first read of the AAPS state returns, Calm home shows the Full AAPS pill at once and "Reading AAPS…"; after 10 s "AAPS has not answered yet. Full AAPS shows everything." Never a made-up value | `ui/CalmLoading.kt`, `host/CalmHomeHost.kt` |
| Viewing only | **Chosen default:** the "This phone is an AAPS client…" line shrinks (down to 8 sp) on two lines before it is cut (German, font 1,3) | `ui/ThumbButtons.kt` |

Tests: `CalmFitTest` (every screen and a suspended pod at 776 and 745 dp, font 1,0 / 1,15 / 1,3, English and German:
Insulin / Target 72 dp, More / notes chip / Full AAPS ≥ 48 dp and on the screen, the middle without scrolling, no cut
text except the banner's AAPS text, the curve at least a strip on every screen but the fullest: a pod fault with its
banner from font 1,15), `CalmA11yTest` (font 2,0 at 745 dp), `SheetGuardTest`, the trigger tests in `CalmSheetsTest`
(each state, ON_STOP, no restore), `CalmPodSuspendedTest` (EN, DE), `CalmLoadingTest`. Renders:
`renders/review-fixes/` (`776dp_*`, `745dp_*`, German `*de_*`).

### 11.5 Ship round (28 Nov): what changed and why

The ship round builds the decision panel's change list (C01–C37, F1/F2, T3; private design record)
and the display and navigation adoptions 1–11 of the iOS Loop review (private design record),
and closes five minor findings of the review. Where the two disagree, **DECISIONS wins** (named below). All of it is
inside `:kusi:calmhome`: no new core touch (the hook still has 8 marked lines), no dosing, SMB/AutoISF, limit, loop
timing, pump, constraint or global AAPS setting change. Every control still opens an existing AAPS screen or dialog,
or the stock view-model action with its stock confirm. No quick amounts, no hold-to-deliver. Paths below are relative
to `kusi/calmhome/src/main/kotlin/app/aaps/kusi/calmhome/`.

**The change list (C01–C37)**

| # | What | Status | Where |
|---|---|---|---|
| C01 | Forecast off by default | done | `CalmHomeKeys.kt:58` (`Forecast` default false); `CalmHomeHostTest` "C01" |
| C02 | ForecastRule tightened (12 rows: near low < 100 mg/dL, falling ≤ −2, old from 6 min, modes) | done | `model/ForecastRule.kt:34`; `ForecastRuleTest` (every row) |
| C03 | Forecast line: UAM, else COB from 5 g, else IOB; from its first point; never rescales | done | `host/CalmHomeHost.kt:448`, `model/CurveModel.kt:148`; `ForecastLineTest`, `CurveModelTest` |
| C04 | Window follows the setting (+30 min on, +5 min off) | done | `model/CurveModel.kt:99`; `CurveModelTest` |
| C05 | BG quality FLAT / DOUBLED: no "In range", grey arrow and dot, red row with the CGM app | done | `model/CalmStateMapper.kt:173`, `host/CalmHomeSource.kt:220`, `ui/ContextRow.kt:387`; `CalmStateMapperShipTest`, `CalmShipUiTest`, renders 01q / 01r |
| C06 | Active profile switch in the facts (AAPS's own name, purple, two lines, shrinks before it is cut) | done | `ui/ThumbZone.kt:144`, `host/CalmHomeHost.kt:311`; render 01p |
| C07 | Lowering presets locked in a low (also a stale low), a tap explains and sends nothing | done | `model/TargetModel.kt:143`, `ui/sheets/TargetSheets.kt:60`; `CalmStateMapperShipTest`, `CalmShipUiTest`, render 03d |
| C08 | The curve plots the hero's smoothed value (bucketed data, filled gaps dropped) | done | `model/CurveModel.kt:135`; `CurveModelTest` |
| C09 | Axis tiers 2–13 / 2–18 / 2–28 from the readings only | done | `model/CurveModel.kt:112`; `CalmHomeKeysTest`, `CurveModelTest`, render 02b |
| C10 | Low tint always, the 3,0 line and label in a low | done | `ui/CalmCurve.kt:450`, `:469` (the 3,9 label moves above its line in a low so "3,0" fits); render 03 |
| C11 | Compact hero with a row; full curve only with an 88 dp value area, else the one-line summary | done, one deviation (below) | `ui/CalmLayout.kt:151` (`MiddleRules`), `ui/CalmHomeScreen.kt:248`; `CalmFitTest` |
| C12 | Gaps and the hatch use the stale rule (12 min) | done | `model/CurveModel.kt:96`, `ui/CalmCurve.kt:390`; `CurveModelTest` |
| C13 | One events lane: drops with amounts, SMB ticks merged, carb circles; label collisions | done, plus the overlap fix (finding c); fixer round: every glyph at its own time, no shift | `model/CurveModel.kt:229` (`laneLayout`), `ui/CalmCurve.kt` lane; `CurveModelTest`, renders 02, 07b |
| C14 | Line coloured by range, split exactly on 3,9 and 10 | done | `model/CurveModel.kt:172`; `CurveModelTest` |
| C15 | 10 line solid in `bandEdge` (≥ 3 : 1), 3,9 dashed | done | `ui/CalmPalette.kt:36`; `CalmShipRulesTest` (contrast) |
| C16 | TT line 1,5 dp with its value in the gutter | done | `ui/CalmCurve.kt` TT block, `model/CurveModel.kt:280` (`gutterPlace`); `CurveModelTest`, render 07b |
| C17 | A running bolus is a hollow unlabelled drop | done | `ui/CalmCurve.kt:171`, `:552`; render 06c |
| C18 | "3 h" plain text until it is a control | superseded by C34: it is a control now (plain text + chevron, 48 dp target) | `ui/CalmCurve.kt:262` |
| C19 | Decimal comma everywhere, "U" in German, numeric delta with a real minus, never "−0" | done (Calm home's own numbers) | `ui/CalmFormat.kt:21`, `:48`; `CalmShipRulesTest` |
| C20 | Nothing safety-relevant cut at large fonts (capsule fit levels, shrink before cut) | done | `ui/StatusCapsule.kt:83`, `ui/CalmA11y.kt:31`; clip audit in `CalmShipRenderTest` and `CalmFitTest` |
| C21 | "Stopped" only for a fault; the loop line "holds / has lowered basal" | done | `ui/ContextRow.kt:211`, strings; `CalmShipRulesTest` |
| C22 | No "AAPS dialogs only" under the Insulin button (reason in the menu) | done | `ui/ThumbButtons.kt:129`; render 06f |
| C23 | Pod fault row adds the next step (pen sub-line only with the pen verb) | done | `ui/ContextRow.kt:331`; renders 05 / 05v |
| C24 | No trailing "…" on verbs | done | strings; `CalmShipRulesTest` |
| C25 | Stop filled red with a square glyph, ink ≥ 4,5 : 1 | done | `ui/ContextRow.kt:477`; `CalmShipRulesTest`, `CalmShipUiTest` |
| C26 | Stale high says "last HIGH" (grey outlined, struck through) | done | `model/CalmStateMapper.kt:393`, `ui/Hero.kt:258`; render 04b |
| C27 | Setting copy | done | `CalmHomeKeys.kt`, `res/values*/strings_calm_home.xml` |
| C28 | Dark at night: no palette flip under an open sheet, 300 ms cross-fade | done | `ui/CalmHome.kt:103`, `ui/CalmPalette.kt:133`; `CalmShipUiTest` (pixel check) |
| C29 | Remember Full AAPS off: Calm home after 10 min away | done | `host/CalmHomeSwitch.kt:105`; `CalmShipRulesTest`, `CalmShipUiTest` (lifecycle + clock) |
| C30 | "‹ Calm home" pill above the stock bar and quick-launch row | done | `host/CalmHomeSwitch.kt:119`; `CalmShipRulesTest` |
| C31 | More → "Last 24 h" from the widgets' numbers | done | `model/MoreModel.kt:84`, `ui/sheets/MoreSheet.kt:92`; `MoreSheetTest` |
| C32 | Pause loop 1 h says what it does to a low temp | done | `ui/sheets/MoreSheet.kt:239`; `MoreSheetTest`, render 08d |
| C33 | Glance: header with the run's age, outdated / not running, eventual BG (estimate), ISF with the factor and the profile ISF, last SMBs | done | `ui/sheets/GlanceSheet.kt:38`; `GlanceSheetTest`, renders 09–09d |
| C34 | 12 h / 24 h from the range menu, hold snaps to a real reading, back to 3 h after 2 min or ON_STOP | done | `ui/sheets/LoopSheets.kt:221`, `model/CurveModel.kt:206`; `HiddenMapAcceptanceTest` row 16, `CalmShipUiTest`, renders 10 / 10b / 12 |
| C35 | Pod past its life shows when it stops | display ready, data not available | `model/CalmStateMapper.kt:321`, `ui/StatusCapsule.kt:89`; the host passes null (`host/CalmHomeHost.kt:296`), so the C35 fallback "3d old" applies (below) |
| C36 | Curve summary for TalkBack and the C11 fallback | done | `model/CurveModel.kt:293`, `ui/CalmCurve.kt:285`; `CurveModelTest`, `CalmA11yTest` |
| C37 | Optional "In range 24 h" (off by default), the last rung of the slot | done | `CalmHomeKeys.kt:70`, `model/ContextSlot.kt:16`; `ContextSlotTest`, render 01h |

**iOS Loop adoptions 1–11 (display and navigation only; 12, 13, 14 and §7 not built)**

| # | Adoption | Status | Where |
|---|---|---|---|
| 1 | Pod segment quiet until it matters (fault, none, not reached, suspended, empty, reservoir at the stock levels; a "50+" pod never low) | done | `model/PodRules.kt:39`; `PodTimersBolusTest`, renders 01e / 01e2 / 05d / 05e |
| 2 | The Loop segment opens a Loop status sheet (state, last run, pump now, cause with its verb, last decision grey at 6 / hidden at 15 min, Modes) | done | `ui/sheets/LoopSheets.kt:76`, `ui/CalmHome.kt:166`; `CalmShipUiTest`, renders 11–11d |
| 3 | Bolus row: Starting, Delivering, Stopping, then 60 s of the stored result | done | `model/BolusLifecycle.kt:17`, `model/CalmStateMapper.kt:292`; `PodTimersBolusTest`, `CalmShipUiTest`, renders 06g–06k |
| 4 | Gaps: break the line from 7 min | **DECISIONS wins:** C12 sets the stale rule (12 min) | `model/CurveModel.kt:96` |
| 5 | State changes at the exact moment (one timer to the next threshold, foreground only) | done | `model/CalmTimers.kt:40`, `host/CalmHomeHost.kt` (`repeatOnLifecycle(STARTED)`); `PodTimersBolusTest` |
| 6 | Carbs trace for 15 min | done | `model/CalmStateMapper.kt:271`, `ui/ThumbZone.kt:105`; render 01g |
| 7 | Open loop and LGS: a ring open at the top | done | `model/LoopWords.kt:92`, `ui/StatusCapsule.kt:431`; renders 01c / 01d |
| 8 | Chevrons after tappable facts, "What the marks mean" legend | done | `ui/ThumbZone.kt:140`, `ui/sheets/LoopSheets.kt:253`; renders 12b / 12c |
| 9 | Working-now: the loop glyph breathes while the queue runs a pump command, 60 s at most | done | `ui/StatusCapsule.kt:311`, `host/CalmHomeHost.kt:298`; `CalmShipUiTest` |
| 10 | "In range 24 h" lives in the empty context slot | done (with C37) | `model/ContextSlot.kt` |
| 11 | Words at the sensor's limits | **dropped by its own rule:** AAPS stores no floor or ceiling sentinel for Juggluco / Libre 3, and C09 already draws a Libre up to 27,8 | – |

**Minor findings of the review**

| # | Finding | Fix | Where, test |
|---|---|---|---|
| a | Navigation must respect `Router.allowed` / `ElementType.isAvailable` | the Router's `allowed` also asks the stock `ElementAvailability`; pod, running mode and the gear are gated like every element | `nav/CalmActions.kt:189`, `:192`, `:198`, `host/CalmHomeHost.kt:249`; `CalmActionsTest` "finding a" |
| b | While paused: Resume with the pause's end, never "Pause loop 1 h" | `pause1h` is null while the mode is SUSPENDED_BY_USER; More offers Resume "Paused until 15:32" | `nav/LoopPump.kt:29`, `ui/sheets/MoreSheet.kt:234`; `LoopPumpTest`, `MoreSheetTest`, render 08b |
| c | Render defects: carb / bolus labels overlapping, urgent-low curve squeezed | glyphs stay at their time (fixer round: a carb circle at its bolus no longer moves; it is hollow, so the drop shows through), a label never covers another glyph, labels sit under the SMB ticks (`laneLayout`); the squeeze is gone with C11 (88 dp value area or the summary), and in a low the 3,9 label moves above its line so "3,0" is labelled | `model/CurveModel.kt:229`, `ui/CalmCurve.kt`; `CurveModelTest`, renders 02, 03, 01g, 07b |
| d | The gear route hard-coded the class name | `PluginPreferences(CalmHomePlugin::class.simpleName)`; the stock graph matches `it::class.simpleName`, so it also survives R8 renaming | `nav/CalmActions.kt:61`; `CalmActionsTest` "finding d" |
| e | `CalmHomeHookTest` depended on the fork order | kusi test only: plugin matched by class name, sources found from the test class's own location; the upstream harness is untouched | `app/src/test/kotlin/app/aaps/kusi/CalmHomeHookTest.kt`; passes alone, in the kusi filter and in one fork with the di and implementations tests |

The ship renders' clip audit found two more cuts, fixed: the sheets' glucose cell puts its word and its time on lines
of their own ("KEINE DATEN" in a quarter-width cell, `ui/sheets/InWindowSheet.kt:308`, `StripCells.SUB_LINES`), and
the profile line shrinks before it is cut at font 1,3 (`ui/ThumbZone.kt:144`).

**Deviations and open points (for the owner)**

- **C12 over adoption 4:** the line breaks after 12 min, the stale rule, not 7 min.
- **C35 has no data source:** the Dash end time (expiry + 8 h) lives only inside the Dash driver
  (`OmnipodDashPodStateManager`, computed in its overview view model); no stock interface exposes it. The capsule, the
  More devices line and the red "stops 02:40" are built and tested, the host passes null, so the C35 fallback "3d old"
  shows. Calm home never computes 72 + 8 itself.
- **Adoption 11 dropped** (no sentinel in the stored readings).
- **The fullest screen (C11.3):** superseded by §11.6 (the summary line is reserved first; one frame left).
- **Target text:** superseded by §11.6 (the stock target text gets the decimal comma).
- **Row 1 of §6:** the Loop segment now opens the Loop status sheet (adoption 2); its Modes row is the stock screen, so
  the path stays two levels deep.

Tests (all green, no device): `:kusi:calmhome:testDebugUnitTest` 339 tests in 32 classes (new: `CurveModelTest`,
`PodTimersBolusTest`, `CalmStateMapperShipTest`, `CalmShipRulesTest`, `ForecastLineTest`, `CalmShipUiTest`,
`CalmShipRenderTest`; extended: `ContextSlotTest`, `CalmActionsTest`, `HiddenMapAcceptanceTest`, `ForecastRuleTest`,
`GlanceSheetTest`, `MoreSheetTest`, `CalmFitTest`); `:app:testFullDebugUnitTest --tests 'app.aaps.kusi.*'` 36 tests;
the same in one fork with `app.aaps.di.*` and `app.aaps.implementations.*`: 106 tests; `app.aaps.keys.*` 10 tests.

Renders: `renders/ship/` (268 PNGs, `INDEX.md` one line each), from `ShipFixtures` (1-min Libre-like synthetic data:
a calm day, an SMB-dense rise after a meal, a compression low at night, a stale high, BG flat), at 776 and 745 dp,
English and German, font 1,0 / 1,15 / 1,3, dark, light and night, the clock from each fixture (24 h). Every frame
passes the clip audit.

### 11.6 Fixer round (28 Nov): the review findings, what changed

Input: the safety and code review (2 majors, 8 minors), the compliance check (C11, C13, C17, C19, C20, C30, C35,
adoption 2, Q3/Q6/Q9/Q11/B partly) and three simulated beta panels (simulated personas, see §9; gate not passed: 1 critical misreading, mean
confidence 7,0 / 7,0 / 7,1). Still all inside `:kusi:calmhome`: no core touch, no dosing, SMB/AutoISF, limit, loop
timing, pump, constraint or global setting change; every control still opens a stock screen or the stock confirm.

**Safety review**

- **M1** Open loop and LGS keep the age rule: "LGS 7 min" amber from 6 min; from 15 min with fresh glucose a red
  broken ring, row "Loop not running" with Check loop, and SheetGuard closes sheets (`model/LoopWords.kt` `openRing`;
  `LoopWordsTest`, `SheetGuardTest`).
- **M2** The stock notification sheet and the pump-activity dialog are `remember` (not restored), close on ON_STOP and
  on a new safety state; the notes sheet keeps a 5 s grace after it opened, so AAPS's own URGENT auto-show is not
  closed by the snapshot that lags it (`host/CalmHomeHost.kt`, `NOTES_GRACE_MS`).
- **m1** `CalmFitTest` and the render audit check that the loop line stays in the middle; new worst case `07c` (TT with
  source and end, profile switch, stalled loop).
- **m2** T1 test: Stop takes no protection and cancels at once (`CalmActionsTest`). T2 (the client confirm hosted at
  the root) is not tested here: the confirm host is in `ComposeMainActivity`, outside the module.
- **m3** The threshold timer moves "now" only after the re-read has landed (no amber flash from a stale snapshot).
- **m4** The banner's consequence has its own line that never shrinks; only the AAPS text below it gives way.
- **m5** Row states count for SheetGuard from the inputs (`CalmHomeState.rowStates`), also behind a higher row.
- **m6** An open sheet is its own TalkBack traversal group, read first; the covered home is hidden from TalkBack.
- **m7** In a low with no profile target known, every preset but "After a low" is locked (`TtSourceTest`).
- **m8** not changed: the dock's SMB Stop under an open sheet. Sheets close when a bolus starts and the banner Stop
  and the stock bolus overlay stay on top.

**Compliance**

- **C11** The summary line is reserved before the banner's AAPS text or the hero grow (`MiddleRules.split`); when even
  the minimum does not fit, the hero number goes on from 50 % to a floor of 35 % (`CalmFit.HERO_FLOOR_SCALE`) before
  anything scrolls. `fullest` is narrowed to "the summary is in view" (`CalmFitTest`). **Open for the owner:** decision
  B asks for a hero fixed in dp; the 50 % shrink (§11.4) and the 35 % floor need his OK. **One frame** keeps neither
  curve nor summary: the pod fault at 745 dp and font 1,3 (EN and DE). Row 1, the banner's title and consequence, the
  hero at its floor and the row with "Change the pod", the pen line and both verbs fill it; the summary needs about
  40 dp more. Options for the owner: drop the pen line at font 1,3, or accept.
- **C13** Every glyph at its own time, no shift; the hollow carb circle lets an overlapping drop show through. Labels
  keep the precedence rule (bolus over carbs, larger over smaller, newer over older) with the 4 dp gap, which places
  the same labels as a time-ordered pass without ever covering a glyph.
- **C17** The running bolus's record is matched by its planned amount (`CurveData.runningPlanned`); no match, nothing
  is hollow.
- **C19 / Q3 / Q9** The stock target and profile texts get the decimal comma (`CalmFormat.stockNumbers`) and numbers
  keep their units (`keepUnits`, no-break spaces in the strings, word joiners in "U/h").
- **C20** New `ClipAudit` (render test and fit test): cut text, a line wider than its box, a break inside a word or
  between a number and its unit. Only the banner's verbatim AAPS text is exempt. New 360 dp runs (EN and DE).
  `hasVisualOverflow` is not used: it also counts the font's ascent over a trimmed line height on every text.
- **C30** not changed: a bounds check of the pill against the real stock OverviewScreen needs the full stock screen
  (or the phone). To check on the phone: look at the pill over the stock overview at font 1,0 and 1,3.
- **C35** not changed, accepted fallback "3d old": the Dash end time is private to the Dash overview view model
  (`POD_GRACE_PERIOD_HOURS`); reading it needs a pump-module or core touch.
- **Adoption 2** "Pod not reached since 14:28" in the row and the Loop sheet, from the notification's time.
- **Mockups 06, 06a, 09b** marked superseded in §2 (step-6 material).

**Beta panels (merged)**

- **Loop not running** in words: row "Loop not running · 16 min" with "Pump: temp basal 1,40 U/h until 14:46, then
  normal basal · no new SMB" and Check loop.
- **Stale value never "now"**: the summary says "last reading 7,1 at 14:12", TalkBack too, no trend.
- **Capsule**: natural widths, values wrap only at word breaks (explicit), "left" never dropped, a quiet sensor gives
  its room first while the loop or the pod shows an alarm word; "18 U left".
- **Unconfirmed bolus**: hourglass "1,00 U sent · waiting for the pod to confirm", facts "Bolus 1,00 U · not
  confirmed yet", Insulin locked "Waiting for pod"; "Bolus starting" while it starts.
- **Banner**: Calm home's consequence first, the AAPS text on its own quieter line; a Dash says "Pod not reached".
- **Glance**: ISF as the run reported it with the profile ISF beside it; target neutral unless a TT runs; header red
  from 15 min.
- **Copy**: "Sensor readings look stuck", "Paused by you until 15:32" in More, "Last decision:", Close on info sheets,
  German "Im Bereich", "reagiert nicht auf alte Werte", "Niedrigeres Ziel", "Pod angehalten", "Kohlenhydrate nötig",
  "unbestätigt".
- **Curve**: legend rows for every mark (hollow drop, SMB bar, 3,0 line, old last reading); the 12 h and 24 h night
  lows go to 3,3 and stay red (no downsampling; `ShipFixturesConsistencyTest`); scroll cue in long sheets; the
  Stopping spinner on a full track; the URGENT LOW pill no longer clipped.
- **Fixtures (rule F1)**: last bolus = newest drop, stored carbs = newest circle, the Loop sheet's pump state = the
  last decision, German preset names; client-mode renders 03v / 03bv / 04v; light 03:00 renders in the night palette
  (`lightnight`).
- **Not changed**: a distinct carb glyph (SF18 / S13: the lane and the legend tell them apart, nobody was confused);
  the profile text's "min" (AAPS's own string, verbatim); a TalkBack transcript (M6b: needs a device run; the order is
  asserted in `CalmA11yTest`); scrolled renders of the sheets.

### 11.7 Re-panel of build 1603 (29 Nov): BG flat and pod not reached say what is true

The re-panel (private design record) passed at 7,57 with two borderline must-fixes. Both are fixed, display
only, inside `:kusi:calmhome`; no dosing, SMB/AutoISF, limit, loop timing, pump or global setting change.

- **SF1, BG flat** (AAPS's BgQualityCheck FLAT on a fresh value that is not low, `CalmStateMapper` `frozen`):
  - The number is grey at the stale size (96 dp), with no arrow and no "±0,0 in 5 min", and no strike: it is not old.
    The meta line says **FROZEN?** (German **FRAGLICH**: "EINGEFROREN?" does not fit the sheets' quarter-width glucose
    cell at font 1,3) and keeps the one age.
  - The summary line says "Last 3 h: 6,1 to 7,0 · last value 6,2 (looks frozen)", never "now"; TalkBack reads "last
    value 6,2 millimoles per litre, looks frozen, 1 minute ago" and the curve "… last value 6,2, looks frozen".
  - The row says what to do and what the loop does: "Sensor readings look frozen / Do a fingerstick before you dose ·
    the loop gives no SMB or high temp meanwhile". The loop part comes from the active APS's type only (`FlatLoop.of`):
    SMB and AutoISF hold (DetermineBasal "CGM data is unchanged for the past ~45m" above 60 mg/dL: no SMB, a high temp
    is replaced by the normal basal), AMA has no such check ("the loop still acts on these readings"), a client phone
    or an unknown APS says nothing about the loop.
  - Insulin: new reason `BG_FROZEN` (doubled readings keep `BG_QUALITY`), "Fingerstick first" on the button in amber,
    the menu line "Readings look frozen · do a fingerstick before dosing", and the calculator row asks for a
    fingerstick.
  - A low keeps its tile and its word (§7); a stale value stays stale.
- **SF2, pod not reached** (§7: what the pump delivers now in any abnormal state):
  - The banner's consequence says it: "Pod: temp basal 1,40 U/h until 14:46, then normal basal. The loop cannot change
    it." ("Pod: normal basal. …" without a temp basal; "Pump: …" on a tube pump), from the temp basal AAPS has stored,
    the same record as the "Loop not running" row.
  - Said once: when a newer URGENT notification takes the banner, the row "Pod not reached since 14:28" says it instead.
    While the screen says it, the basal loop line ("Loop is adding insulin · Temp basal 1,40 U/h") is not shown: it
    would read as if the loop could still change it.
  - Insulin against §4.6: it stays "AAPS dialogs only", not locked. §4.6's "pump not ready" is the driver not
    initialized (`PUMP_NOT_READY`, `NO_POD`), which still locks; a pod that is out of reach is retried by the stock
    queue, whose dialog checks and confirms by itself. The button now says "Check pod first" in amber.
- **C22** stays for the other "AAPS dialogs only" reasons (paused, old glucose, loop late, client, doubled), where the
  capsule, the hero or a row already shows the state; SF6 of the re-panel (a reason on the button for those too) is
  open for the owner.

Tests: `CalmStateMapperShipTest`, `ContextSlotTest`, `InsulinAvailabilityTest`, `CalmShipUiTest` (new re-panel 1603
cases). Renders: the `01q_bg_flat` and `05e_pump_not_reached` frames in `renders/ship/` are regenerated, the rest are
unchanged.

### 11.8 Redesign (29 Nov): D hero, light rule, swappable hero device

The owner asked for a calm mode that is calm and "very nicely designed", like his watch faces and the widget glass
with the tiny glow behind the number (four directions A–D, private design record). He has not picked
one yet. What all four share is built, and D "Family" is the hero, with the device kept swappable. It is display
only, inside `:kusi:calmhome`: no dosing, SMB/AutoISF, limit, loop timing, pump or core change. Insulin still opens
the AAPS calculator and dialogs, and only Stop sends a command. Renders: `renders/redesign/` (see its INDEX.md).

**What all four share** (commit e5ce5c320b): `CalmScale` (one scale: 64 dp number, 20/15/13/11 sp, 56 dp
buttons, 44 dp capsule) and `CalmQuiet` (pure). No "In range" word and no delta under the number, the age from 6 min
only, and the loop's basal lines hidden while calm. The curve has no chip, legend, axis labels or tier lines, and a
double tap cycles 3/12/24 h. The controls are quiet.

**D's hero and material** (this step, D/SPEC Round 2):
- Lit number: pale-mint digits `#CFF5E4` (the Glass face's digit colour), a 12 dp glow at 30 % mint, and one soft
  bloom ellipse (252 × 180 dp, mint at 11 %, dithered, never animated) behind the number. By day a faint field
  vignette sits around it. Bloom and field are drawn behind the whole screen (`heroBackdrop`, centred on the number),
  so neither the scroll nor the hero's touch clip cuts them. Arrow and now-dot are mint only while lit; the dot's halo
  is drawn only while lit.
- Glass on the controls (`CalmGlass`): a vertical fill from 9 % to 3 % white, a 1 dp edge and a 1 dp top highlight
  that fades at both ends. No blur. It is used on the capsule, Insulin and Target (locked buttons get the edge only),
  the Full AAPS chip, the notes chip (amber edge when important) and the curve's range label. The running-TT Target
  button stays purple. The light palette keeps its flat fills, with no glass, glow or bloom.
- Night palette (`Night`, 22–07, any dark screen): black field, dimmer ink (text `#E4E7EC`), digits `#BADDCD`, glow
  16 %, bloom 5 %, no field, glass at half strength. Every text and alert colour stays ≥ 4.5:1 and the 10 line ≥ 3:1
  (`HeroDeviceTest`).
- Layout: the number and the curve form one group, and the air goes above them (74 %) and under the curve (26 %), not
  between them (`MiddlePolicy`, CURVE_GAP 12 dp, curve ≤ 220 dp). The band fill is gone. The 10 line is neutral
  `#5E6470` (3,4:1, C15) instead of green. The in-range trace fades in from the left (35 → 86 %), while amber and red
  stay whole. The 3,9 line is a faint dotted line.

**The light rule** (`model/CalmLight.kt`, one pure function `CalmLight.of(state)`: LIT/UNLIT; `out()` names the
first rule that fails). The number is lit only while it is fresh, in range and nothing abnormal is shown. "A lit
number always means fresh and fine."

| Out (first failing rule) | Unlit when |
|---|---|
| `STALE`, `NO_DATA` | the reading is 12 min old or older (30 min or more = no data), or there is none |
| `LOW`, `URGENT_LOW` | the LOW tile or the URGENT LOW block |
| `FROZEN` | AAPS flags the readings flat (1603) |
| `NOT_IN_RANGE` | above range or HIGH (amber number, no glow) |
| `READING_AGE` | the reading is 6 min or older, the same threshold as the "8 min ago" line (the graft from B) |
| `NOT_TRUSTED` | grey arrow: doubled readings, or no insulin flowing (suspended, no pod, not initialized) |
| `BANNER` | any URGENT banner: pod fault, pod not reached, loop not running, an URGENT notification |
| `ROW` | any context row except "In range 24 h": loop not running, bolus running or just ended (D/SPEC R2.1), carbs needed, eat reminder, paused, … (D's S8, the QA finding: temp target + loop not running is unlit) |
| `LOOP_LINE` | a loop line under the number: open loop, LGS, loop disabled |
| `LOOP` | the loop is not on time (late, paused, no run yet), except on a client phone, where the loop belongs to the main phone |
| `ROW1_RED` | a red word in row 1: pod problem, "stops 02:40", pod or sensor past its life, reservoir critical |
| `PUMP` | Insulin is locked for a device reason (AAPS starting, a tube pump not initialized, no pod, pod fault or suspended, disconnected, an unnamed lock); review fixes, safety nit 6 |

Stays lit on purpose (reminders, not a state of glucose or the loop): amber reservoir or device-life warnings, unread
notes that are not URGENT, a running temp target, a profile switch, an SMB, and "1,00 U · 2 min ago" on Insulin.
`CalmLightTest` covers every rule and checks that in the ship fixtures exactly the calm frames are lit.
`CalmRedesignRenderTest` checks mint pixels in the number only while lit.

**The seam** (`ui/HeroDevice.kt`): `enum HeroDevice { D_LIT, A_HALO, B_CARD }`, chosen in one place,
`CalmHeroDevice.SELECTED` (D_LIT), with no user setting. A and B are not built: `CalmHeroDevice.drawn()` draws them as
D. The device owns the backdrop (`heroBackdrop`) and the frame around a calm number (`HeroDeviceFrame`). The light
rule, the digit colour, the LOW/URGENT shapes and the glass are shared. To build A or B, set `built`, fill its branch
in both functions and switch `SELECTED`. *(Superseded by §11.10: the owner chose "all, selectable"; the setting
"Design" picks the device and all four are built.)*

**Owner switches** (`CalmPalette.kt`, `HeroLight`): `PALE_MINT_DIGITS = false` gives the neutral white digits (render
`S1w`). `BLOOM_PEAK = 0.08f` is the fallback if 11 % reads as a spotlight on the S24.

**§7 is unchanged** in every state: the light rule only removes light, it never hides a word, shape, row or button.
ClipAudit and the fit check pass at font 1,3 and 745 dp (`S10`, `S8`, `S1`, `S7` in German).

**Review fixes** (29 Nov, commit "Calm home redesign: review fixes"; safety, code and design reviews of the step above;
still display only inside `:kusi:calmhome`):
- Safety: `CalmQuiet.linePlace` drops "Pump: temp basal …" (`LoopLine.PumpNow`) while no insulin flows, so the pod
  fault window before the mode switch never says the pump runs a temp basal (m1). FROZEN keeps its one age at any age
  (m2). A tube pump that is not initialized, and every other device lock on Insulin, puts the light out
  (`Out.PUMP`, nit 6).
- The delta is back on the screen where a tap on the number leads: Glance's first row, "Glucose change +0,1 in 5 min"
  (`SheetTags.GLANCE_DELTA`, code review major 1). The strip arrow is mint only while lit.
- The seam: `HeroDeviceFrame(device, HeroDeviceInput(hero, light, size, tail))`; a frame scales with `size`, never
  fixed dp; `heroTail` gives a device the last 30 min. `heroBackdrop` takes a value (`BackdropLook`) and reads the
  number's centre at draw time, so its cache survives recomposition (m7).
- Dead code gone: the 15/20 lines, the lane labels, the `band` token and its legend icon. Tokens: the curve's look
  constants live in `CurveMetrics`, the summary uses BODY, the range chooser and pills use `CalmSize` tokens.
- Curve (design M1–M3): the 10 line, the calm 3,9 dots and the floor fade in from both ends (0 → colour over 20–80 %
  → 0); the 3,9 dots at 35 % of text3, the low 3,9 line stays whole and vermilion; the in-range trace 10 → 47 → 86 %;
  the night 10 line `#555A64` (3,0:1 on black). 12 h and 24 h are bucketed to 10 min (a low or high bucket keeps its
  extreme, the newest reading stays exact), then every trace is smoothed through quadratic midpoints with out-of-range
  readings passed exactly, so no low is smoothed away; C14's split runs on the smoothed trace, and hold reads the raw
  readings. An SMB is a 1,5 dp tick at 55 %, a run a thin line at 50 %.
- Hero (M5, m1, m2): URGENT LOW's inverted pill sits inside the filled block, the number at 72 dp, and the line under
  it leaves the word out. The digits sit on the screen's axis (a leading spacer as wide as the arrow group). The
  arrow is drawn: round caps, a stroke near the digits' stem, a 5 dp gap.
- Rows (M4, M6): the facts are two equal columns with the buttons' gap; the last bolus and an unconfirmed bolus wrap to
  two lines rather than shrink. A row's verb sits beside its title only when the title fits on one line beside it; a
  title (or banner title) that would wrap breaks at its " · " and the dot goes.
- Not redone: the ship renders in `renders/ship/` are from the ship round and show its look (band, bars, 15/20 lines,
  the delta line); `renders/redesign/` is current.

**Build panel fixes** (29 Nov, commit "Calm home redesign: panel fixes"; build panel on 78a621794a, gate failed on
render coverage only):
- M1: `renders/redesign/` now holds BG frozen (`S11`), pod not reached (`S12`) and loop paused (`S13`) in the new look,
  English at 776 dp and German at 745 dp font 1,3, all unlit, plus the two frames asked for before a build:
  `S14` URGENT banner + LOW (pod not reached during a LOW, the zero temp runs on) and `S15` URGENT banner + running
  bolus ("Missed BG readings" while a bolus runs, Stop at 48 dp). Each frame also checks its §7 texts on the screen
  (the 1604 frozen and not-reached sentences, the paused row with what the pump delivers).
- N1: the German pod-fault fixture says "Okklusion um 14:27.". N5: German "Abgabe 0,45 von 1,00 U" and "Stoppt · …"
  keep the amounts together (no-break spaces). N6: the render index names S2 by the pill it shows ("HIGH").
- Left for the owner (design calls, not blocking): N2 the word "target" on the temp-target fact, N3 a non-colour cue
  for the IMPORTANT notes chip, N4 a time cue on the 3 h curve, N7 a brighter "8 min ago", N8 the banner's last line.

### 11.9 Said once (29 Nov, QA of pair 1605): pod not reached shown once, LOW row keeps its slot

A QA of the 1605 renders found that the 1604 fix said what the pod runs once but still said *that* the
pod is not reached twice: under the "Pod not reached 14:28" banner the context row repeated "Pod not reached since
14:28" + Open pod (S12). Worse, during a LOW (S14) that row took the one context slot, so "Glucose is low / AAPS: 15 g
carbs needed" with **Carbs eaten** was not shown. Display only, inside `:kusi:calmhome` (`ContextSlot`,
`CalmStateMapper`, `ContextRowView`); no dosing, SMB/AutoISF, limit, loop timing, pump or core change.

`ContextSlot.Input.banner` now carries the kind of the URGENT banner, and a row never repeats it:

| Banner shows | Before | After |
|---|---|---|
| Pod (pump) not reached | row "Pod not reached since 14:28" + Open pod, rank 2, above LOW | no pod row: the slot goes to the next state of the ladder (S12: none; S14: the LOW row with Carbs eaten). Open pod = the red Pod segment "Not reached" (the same pump screen; a problem word is never dropped from the capsule) and More → Devices. A stalled loop's row keeps "Loop not running · 16 min" and Check loop but not what the pod runs (the banner says it) |
| Loop not running (kusi watchdog) | row "Loop not running · 16 min" + what the pump delivers + Check loop, above LOW | no loop row: the slot goes to the next state (S16: the LOW row). What the pump delivers stays as the loop line, as the row's foot or under the number (§7). Check loop = the Loop segment (the same Loop status sheet) |
| No glucose readings | row "No glucose for 20 min / The loop is not acting on old data" + Open Juggluco | the row keeps its age and Open Juggluco without the banner's sentence (S17). It is not removed: it ranks below LOW, so it frees no slot, and the sensor segment gives its room in an alarm at font 1,3 (S15, S17), so it is the one sure path to the CGM app on the screen |
| Pod fault | row "Change the pod" + Record pen dose + Open pod | unchanged: the next step, not the banner's words (C23) |
| A newer URGENT notification | row "Pod not reached since 14:28" + what the pod runs | unchanged |

"What the pod runs" ("Pump: temp basal … · then normal basal", the loop line) is also said once: it is not drawn while
the banner or the pod row says it, but only where the screen says the loop part of that line in words too (the "Loop
not running" banner for a stalled loop; the no-glucose row or the missed-readings banner while the loop waits for
glucose). This also covers pod and sensor lost together (Bluetooth off), whichever alarm holds the banner. A stale low
under the pod banner keeps the line, because nothing else says that the loop waits.

§7 is unchanged: the banner (never hidden) says the pod or loop alarm with its consequence, what the pump delivers is
always on the screen, the LOW word, tile and row stay, and an open sheet still closes when pod not reached or a stalled
loop starts (`SheetGuard` reads the row states from the inputs, not from the row shown).

Tests: `ContextSlotTest` and `CalmStateMapperShipTest` (said-once cases for each banner kind, both alarms together),
`CalmShipUiTest` (Robolectric: "Pod not reached" on the screen once, no row, the Pod segment opens the pod; S14's LOW
row with Carbs eaten; the loop banner with the LOW row, the foot line and the Loop segment; the no-glucose sentence
once), `CalmRedesignRenderTest` (frames can require a text once or absent). Renders: `S12_pod_not_reached`,
`S12_de_f130_745`, `S14_de_f130_745_banner_low` regenerated, `S16_de_f130_745_banner_loop_low` and
`S17_de_f130_745_banner_no_readings` new; every other frame is byte-identical.

Left as it is (rare, noted for the owner): under the pod banner, a running bolus together with a stalled loop keeps the
red "Pump: temp basal …" line under the number, the only line that marks the stall in that state.

### 11.10 Designs, selectable (29 Nov): Family, Halo, Glass, Orbit

The owner's answer to "which design?" was **"all, selectable."**, with the digits **"Pale mint"**. So all
four redesign directions are built and he picks one in the settings. Display only, inside `:kusi:calmhome`: no dosing,
SMB/AutoISF, limit, loop timing, pump or core change. In every design Insulin still opens only the stock AAPS dialogs and
Stop is the only command. Commits: "Calm home: design setting + Halo", "Calm home: Glass design", "Calm home: Orbit
design".

**The setting.** Calm home settings → **Design** (`kusi_calm_home_design`), right under the Calm home switch: Family
(the lit number, the default), Halo (the watch ring), Glass (a frosted card), Orbit (a lit lens rim; since build 1611
"a ring with satellites, like the watch", §11.15 and §11.23); EN and DE. The
host observes it like every Calm home setting, so a change shows on the next frame, without a restart
(`CalmDesignSettingTest`). An unknown stored value (an older or newer export) is Family. The value is a `HeroDevice`
(`ui/HeroDevice.kt`): `D_LIT` "family", `A_HALO` "halo", `B_CARD` "glass", `C_ORBIT` "orbit".

**The four designs.** Specs and target looks: the A–D specs (the Round 2 sections win; private design record).
Renders: `renders/redesign/` (Family) and `renders/redesign/{A,B,C}/`, each with its INDEX.md.

| Design | The device around the number | LOW | URGENT LOW | Stale, no data, frozen | Under an URGENT banner | Light (only while lit) |
|---|---|---|---|---|---|---|
| **Family** (D, default) | None: the lit number on the black field, by day a faint field vignette | outlined vermilion tile + LOW pill | filled deep-red block, white 72 dp number, inverted pill inside | grey number, struck when old, NO DATA / FROZEN? + "last reading" | the bare number (56 dp) | pale-mint digits, glow 30 %, one bloom 252 × 180 dp at 11 % |
| **Halo** (A) | One slim ring open at the bottom (270°, 1 dp track, a brighter arc where 3,9–10 lies, a silver knob at the value); words inside | the ring **closes** (crisp vermilion circle) | the ring **fills** (deep-red disc, vermilion edge) | the ring is **dashed**, grey, no knob | the calm ring steps aside (bare number); the safety shapes stay | pale mint, glow 26 %, bloom 7 %; the ring is never mint |
| **Glass** (B) | One frosted pane (272 × 112 dp, radius 16) holding the number and the bare arrow; the calm pane rests on its 3 h line | the pane becomes the **LOW tile** (darker, 2 dp vermilion edge) | the pane **fills** (deep red, vermilion edge) | the **grey pane**, words inside | the calm pane yields to the bare number (also under a red row such as loop not running); LOW and URGENT LOW stay; stale yields to Family's struck number | pale mint, glow 30 %, a bloom inside the pane (12 %), one teal aurora whisper top left (13 %, by day only); the controls get a quieter frost |
| **Orbit** (C) | One bare orbit (D 168, 1,25 dp), no lens fill, no discs: a faint grey-white rim, brightest at 10:30 and dying out toward the lower right, so calm reads as an **open** arc of light; arrow under the number, words under the arrow, inside | the rim **closes** (an even 2,5 dp vermilion ring, faint red tint inside) | the orbit **fills** (deep-red disc D 160, vermilion edge, 64 dp number with the arrow beside it) | the rim is **dashed**, grey, closed | the calm orbit goes **dark** (the light off: muted, still open, ends fading); the safety shapes stay | the highlight where light catches the rim at 10:30 (peak 46 %, 24 % at night), pale mint, glow 24 %, a small corona behind the digits (144 × 101 dp, 11 %); the rim is never mint |

The table is the first build of each design; their current looks (distinct designs, step 2) are in §11.12.

**Orbit and the judges' LOW finding.** In round 1 the calm orbit and the LOW orbit were the same closed circle, told apart
mostly by weight (1,25 → 2 dp, the safety judge's should-fix 2). Orbit now uses A's shape ladder made from light: calm
is open (no rim at all from 3 to 6 o'clock), LOW is an even closed ring, URGENT LOW a filled disc, old glucose a dashed
ring. The dark orbit under a banner keeps the calm's open shape, so "closed" always means LOW. Every Orbit frame checks
the shape on the screen (`CalmRedesignRenderTest`: no rim at the lower right and a rim at 10:30 for calm and dark; a rim
all round for LOW and URGENT LOW), and `OrbitTest` checks the ladder and the open side. Deviations from C/SPEC: the calm
base dies out to 0 at the lower right (the spec: 5,5 %), the dark orbit is open with fading ends (the spec: a solid
closed `#3A4250` ring), LOW has no rim glow (the light rule: nothing glows unless lit), LOW's ring is 2,5 dp (the spec:
2 dp), and the shared curve, rows and capsule stay as they are for all four designs (C's marks lane, hollow carb
diamond and row icons are not taken over).

**Shared rules, every design.**
- The calm budget (the redesign brief, §5): one focal point, at most 8 information items on S1, one signature device, glow only
  behind the number, at most 2 colours while all is fine, a faint curve.
- Never colour alone: LOW and URGENT LOW change the device's shape and keep their words (LOW pill, URGENT LOW pill,
  the row); old or missing glucose is grey, struck when old, with its word and one age, and never looks fresh.
- The safety shapes stay: LOW and URGENT LOW never give way, not under a banner and not in the fit (they are drawn
  smaller as a whole, as Family's tile and block). A calm ring gives way first: Halo's open ring and Orbit's calm or
  dark orbit step back to the bare number when the room is short (A/SPEC R2.5, C/SPEC §4 fit order); Glass's pane is
  drawn smaller as a whole and yields only by state (banner, red row). Halo's and Orbit's dashed rings give way only as
  the last step; Orbit's under an URGENT banner before the curve's summary line would.
- Shared and not owned by a design: the state (`CalmHomeState`), every word, the banner, the capsule, the rows, the
  facts, the buttons, the curve, More and the sheets. A design owns only the frame around the number (Halo, Glass and
  Orbit draw their own hero with the words inside: `HaloHero`, `GlassHero`, `OrbitHero`), the backdrop
  (`heroBackdrop`: field, bloom, corona, aurora) and, for Glass, the controls' frost and the pane-on-curve overlap.
- Font 1,3 at 745 dp fits in every design: ClipAudit, the fit check and the §7 texts pass in each design's German
  frames (Halo, Glass and Orbit: `S10`, `S1`, `S3`, `S4`, `S5`, `S7`, `S8`, `S11`, `S12`, `S13`, `S14`, `S15`, `S16`,
  `S17`; Family's set in `renders/redesign/INDEX.md`). `S10`, `S15` and `S16` also check that the banner's AAPS text
  is placed on the screen. English 776 dp adds `S18` (45 min without data) and the light palette (`S1l`, `S3l`, `S5l`)
  in every design.

**The light rule, every design.** One pure function, `CalmLight.of(state)` (§11.8), for all four: anything lit, mint or
glowing appears only while the number is LIT (fresh, in range, nothing abnormal shown). Family: the pale-mint digits,
the glow and the bloom. Halo: the same, weaker; the ring is never lit. Glass: the same with the bloom inside the pane
and the aurora corner. Orbit: the highlight on the rim, the digits' glow and the corona; unlit, the faint grey rim
alone. Every frame of every design checks mint pixels in the number only while lit (`CalmRedesignRenderTest`).

**§7 "Never hidden" holds in every design:** LOW and URGENT LOW by word and shape, never colour alone; stale, no data
and frozen never look fresh; loop not running or paused in words with what the pump delivers; a pod fault or pod not
reached with its consequence, said once; a running bolus with Stop; a temp target with its source and end; the notes
chip; Full AAPS; pausing the loop in at most 2 taps. Each design's render frames check these texts on the screen
(expected, said once, absent) besides the clip audit, the fit and the light.

Tests: `HeroDeviceTest` (all four built, the stored values), `CalmDesignSettingTest` (live switch, no restart),
`HaloTest`, `GlassTest`, `OrbitTest` (each design's state → form rule and fit), `CalmRedesignRenderTest` (two render
tests per design: English 776 dp, German 745 dp at font 1,3). Family's, Halo's and Glass's renders stayed
byte-identical when Orbit was added.

**Review fixes (29 Nov, "Calm home designs: review fixes").** Three reviews (safety, code, visual) of the four
designs. Display only, inside `:kusi:calmhome`; Family's renders stayed byte-identical (only `S18` is new).
- Halo showed an old reading at full size, unstruck, once data was 30 min old (the mapper's no-data hero still carries
  the value). All designs now share one number text (`heroNumberText`): "– –" for no data, never the old value. `S18`
  (45 min) checks it in every design (`7,1` absent).
- Orbit's `S10` in German lost the banner's "Okklusion um 14:27." while room stayed empty. The middle now measures the
  hero before the banner and gives the height an adaptive hero leaves to the banner's text first, then to the curve.
  A calm frame yields to that text (`HeroFrame.yieldsToBanner`: in practice Orbit's dark orbit, the one calm form that
  stays under a banner): it is handed its share less what the text lacks, so it gives way before the text does
  (C/SPEC §4). LOW, URGENT LOW and dashed forms never yield; Family's split is unchanged.
- The ring and orbit fit the digits' ink (cap height 0,72 em), not their line box's corners, and a centred stack may
  slide inside its circle. Halo's URGENT LOW disc is R 86 again (it had grown to about R 98); Orbit is D 168 at 7,1, with
  its age, at 14,0 with HIGH and in LOW (it swelled to R 97,5 at 14,0), its URGENT LOW disc D 160. `HaloTest`,
  `OrbitTest` and the render frames check the radii.
- Glass: the pane stays 112 dp when a word shows (it grew to 130); the short range chip sits centred between the pane
  and the 10 line, at least 8 dp above it (it sat 3,5 dp above the line).
- Halo: no halo on the curve's now-dot (A/SPEC R2.1). One place picks the drawn form (`HeroFrame.of`, `DeviceHero`);
  the number text, trend and digit colours are shared helpers; ring and orbit strokes and the Glass pane modifier are
  built once per look. TalkBack checks (caption, URGENT order, font 2 clip) run in every design.
- Decision: the Glass overlap strip belongs to the curve (B/SPEC O1). A single tap there does nothing, as anywhere on
  the curve; a double tap cycles the range, a hold reads a value; Glance stays a tap on the number.

Not changed, for the owner to decide: Orbit's calm rim fully open from 3 to 6 o'clock (C/SPEC: a 5,5 % base there);
the HIGH pill rather than the words "Above range" inside Halo, Glass and Orbit; words inside the Halo and Orbit rings
may be drawn smaller in the tightest frames (they are repeated in the row and in TalkBack's caption).

### 11.11 Distinct designs, step 1 (29 Nov): full-width status row, Full AAPS and More as add-ons, style slots

The owner: "the capsule goes on top, full width"; "aaps full and more are the add ons". Spec:
the distinct-designs spec §1–3 (private design record) with the spec check's must-changes 1, 3 and 4. Display only,
inside `:kusi:calmhome`: no dosing, SMB/AutoISF, limit, loop timing, pump or core change. Insulin still opens only the
stock dialogs, Stop is the only command. Family looks as before apart from the layout; Halo, Glass and Orbit keep
their current looks (their distinct looks, SPEC §4–7, come in the next commits). Commit "Calm home: full-width status
row, Full AAPS and More as matching add-ons, design style slots".

**Layout (384 dp wide, gutters 20 dp).**
- **Status row** (row 1): the capsule is the whole row, 344 dp, drawn 44 dp in the 48 dp row, radius 22, segments
  spaced evenly, 8 dp ends. CapsuleFit lost the pill and its `SHORT_PILL` level: small values (13 sp) → the alarm
  takes a quiet sensor's room → wrap → no quiet sensor → tiny (12 sp). German at font 1,3 now stays on one line (48 dp;
  beside the pill it wrapped to 63,5).
- **R1:** a red segment with an action gets a 12 dp chevron (`KeyboardArrowRight`, 2 dp after the value, in the
  value's colour): the Loop in red; Pod not reached, fault, suspended, no pod, empty, the critical reservoir and
  "stops 02:40"; a critical sensor. CapsuleFit measures it. Amber and neutral segments have none.
- **Bottom row** (`BottomRow`, the old dock's place and height, 48 dp): **Full AAPS** on the left gutter, **More** on
  the right one, the same chip: 36 dp drawn in a 48 dp target, pill radius 18, a 16 dp icon (Full AAPS a grid, More a
  chevron up) 6 dp before the label, 13 sp / 500 in text2, padding 12 / 14, the design's chip material (Family: the
  glass edge, no fill). Both as wide as the wider one, at least 104 dp. Clearly secondary to Insulin and Target (56 dp,
  15 sp / 600 in text). Between them, centred, 8 dp apart: the notes chip (32 dp drawn, 48 touched) and the stock pump
  activity. TalkBack: "Full AAPS", and More as before.
- **N3:** an important or urgent note gives the notes chip an amber 1 dp outline, amber text and a leading 14 dp "!"
  (`PriorityHigh`): a shape, not colour alone. Plain notes: the chips' edge and text2.
- **Fit, measured, never cut** (`BottomRowFit`, a `SubcomposeLayout` that measures the stock pump button first):
  equal widths → natural widths → Full AAPS says "AAPS" → both chips drop their icons together → the notes text 11 sp.
  Full AAPS, More and the notes chip never leave the row.
- The loading screen shows Full AAPS where the home screen has it (the bottom row's left chip).

**Sheets now cover Full AAPS (must-change 4, for the owner to confirm).** An in-window sheet's Cancel sits where the
bottom row is, so an open sheet covers Full AAPS. §4.1 said "the capsule and Full AAPS stay visible"; it is now "the
capsule stays visible". Why this is safe: Full AAPS is one tap from the home screen in every state (§7 "never hidden"
means on the home screen: the unread-notes chip was always under every sheet); Back, Cancel or a tap above closes any
sheet; More keeps "Open full AAPS"; a safety state closes every sheet. Cancel does not move: it stays out of the
Insulin and Target spot. The settings card says "Full AAPS stays one tap away, bottom left on the start screen".

**Double-tap guard (must-change 3).** Full AAPS now sits bottom left, where the stock screen's bottom bar has its
leftmost item (Treatments: bolus, carbs, QuickWizard). After a switch from Calm home every touch that starts within
400 ms (`SwitchRules.FULL_LOCKOUT_MS`, the sheets' `LOCKOUT_MS`) is ignored over the stock screen, the whole gesture,
the "‹ Calm home" pill included. A restored Full AAPS (a restart) has no guard.

**Opaque rows (must-change 1).** The context row's fill was see-through (`redSoft` at 14 %, `amberSoft` at 13 %), so on
Glass's aurora a red and an amber row read alike. `CalmColors.soft(tone)` is now the soft tone composited over
`rowBase`, the shared field (black at night), so the row's colour is the same in every design and red and amber stay
apart. Over the plain field it is the same colour as before (where Family's day vignette lay under a row, the row
is now a shade darker).

**Style slots, one skeleton.** `ui/CalmStyle.kt`: the setting "Design" picks a `CalmStyle` (`CalmStyles.of(device)`,
one per design) and the shared composables read its slots. Each slot type holds only the forms built today, so a new
form is an exhaustive `when` the compiler walks through.

| Slot | Type | Read by | Family (all four today) |
|---|---|---|---|
| `background` | `Backdrop(field, light)` of `BackdropLayer`s | `Modifier.heroBackdrop` | vignette; one bloom (Halo 7/11 of it, Orbit the corona, Glass the aurora corner) |
| `hero` | `HeroType(size, compact, urgent, weight, alarmWeight, tracking)` | every hero (`HeroView`, `HaloHero`, `GlassHero`, `OrbitHero`) | 64 / 56 / 72 dp, weight 500, tracking as before |
| `readGroup` | `ReadGroup.Stacked(airAbove)` | `CalmMiddle` | the air share as before |
| `curve` | `CurveFrame(valueMax, nowDot)` | `CalmMiddle`, the curve | 220 dp; now-dot halo while lit (Halo: plain) |
| `facts` | `FactsStyle.PLAIN` | the screen | the facts row |
| `control`, `chips`, `capsule` | `ControlStyle(radius, material, filled, labelWeight)`, `ControlMaterial.GLASS` | Insulin/Target, the bottom pair, the status row | glass 16 / glass edge 18 / glass 22 |
| `palette` | `PaletteSlot` | `CalmStyle.colorsFor` | the shared palette (Glass: its quieter frost) |

`colorsFor` puts the safety tones back after a design's palette (`SAFETY_TONES`: red, amber, urgent, urgentInk, text,
text2, text3, mint, blue, purple, the three soft tones and `rowBase`), so a design can never change them. Not slots,
shared by every design: the banner, the context row, the loop line, the capsule's content (words, glyphs, colours,
CapsuleFit, TalkBack), the light rule, the sheets and the thumb geometry (`ThumbMetrics`).

**Effect on the tightest frame.** At 745 dp, German, font 1,3, the one-line status row gives the middle 15,5 dp more.
URGENT LOW (`S4`) now shows the full curve at its smallest (113 dp) instead of its summary line, and the disc gives it
room: Halo R 82,75 (was 86), Orbit R 77,5 (was 80). It never grows beyond its R.

Tests: `CalmStyleTest` (one style per design; no palette changes a safety tone, in dark, night and light, even one that
tries; the row fill opaque and the same in every design, red and amber apart; banner, row, loop line and pills take no
style; the bottom fit's order), `CalmBottomRowTest` (the pair as two buttons, the same size, on the gutters; Insulin,
Target, Full AAPS and More at the same place in all four designs; every part whole at font 1,3 in EN and DE with 12
notes and a 48 dp pump activity; N3's glyph; R1's chevron), `CalmHomeHostTest` (the 400 ms guard over the stock screen
and the pill; none after a restore), `CalmSheetsTest` (the capsule stays live under a sheet; a sheet covers Full AAPS,
closed it is one tap), `HiddenMapAcceptanceTest` (Full AAPS one tap in nine states), `CalmFitTest` and `CalmA11yTest`
(Full AAPS and More one row under the buttons, whole, at least 48 × 48 dp, nothing overlapping, at font 2,0 too),
`CalmRedesignRenderTest` (every frame without a sheet: Full AAPS whole on the screen; the row's fill pixel is the
shared soft tone, in every design).

### 11.12 Designs: the four looks (29 Nov, distinct designs, step 2)

The setting Calm home → **Design** picks one of four looks of the one shared screen (`CalmStyles.of(device)`, the style
slots of §11.11). Spec: the distinct-designs spec (private design record); renders and the state ladder of each design:
`renders/redesign/` (Family) and `renders/redesign/{A,B,C}/`, each with its INDEX.md; the owner's contact sheet of
all four: `renders/redesign/COMPARE.png`. Shared by every design and never styled: the status row's content, the URGENT
banner, the context row (on the shared opaque base), the loop line, the safety shapes and words, the light rule
(`CalmLight`), the sheets, Insulin and Target (stock dialogs only), Stop as the only command, and the thumb geometry.

| Design | The look | Calm (lit) | Unlit | LOW / URGENT LOW / old |
|---|---|---|---|---|
| **Family** (D, the default) | The baseline: the lit number on the black field, the 3 h curve under it, plain facts, glass-edge controls | pale-mint digits, a tiny glow, one soft bloom, mint arrow and now-dot halo | the neutral number, nothing else changes | outlined vermilion tile + LOW pill / filled deep-red block, inverted pill / grey number, struck when old |
| **Halo** (A) | The owner's Halo watch face: one big ring open at the bottom (R 108, 10 dp track, round caps) around the 76 dp number, the 3,9–10 band arc with its two cuts, a value arc to a white knob; arrow and words inside. The curve is a short band lane (a soft moss strip, 2,5 dp trace). Facts are two centred complications; Insulin and Target are solid pills on a pure black field | the value arc's blue → mint sweep, the knob's mint dot, a mint backdrop in the ring, pale-mint digits | the arc neutral grey (amber when HIGH), the knob dot grey; the ring, the lane and the pills stay | the ring **closes** (the 10 dp track in vermilion with the two threshold cuts) / **fills** (deep-red disc inside the closed track, a 4 dp gap) / **beads** (grey beads, no knob); under an URGENT banner with no room, Family's tile or block at Family's size |
| **Glass** (B) | The home widget's look: a soft low-saturation aurora on the field and one large frosted read card (radius 28) with the 72 dp number, a round frosted trend chip, the loop line and the curve on a tinted band; a second frosted card for the facts; frosted tiles for Insulin and Target. The card is top-anchored (air above 24 dp at most, X3: nothing sits low); the free room sits between the read card and the facts | a bloom inside the card behind the digits, pale-mint digits, the band in mint, the chip's mint arrow | the aurora and both cards stay | the **LOW tile** in the card (2 dp vermilion edge) / the deep-red **block** / the **grey card** |
| **Orbit** (C) | The owner's Orbit watch face, **with its satellites** (§11.15, 30 Nov): one ring R 172 at the gutters around the SemiBold number (100 dp at R 172, §11.16) with the arrow beside it, the delta · age row under them and the 3 h curve inside the ring; four discs on the ring (COB 11 o'clock, BASAL 1, IOB 7 over Insulin, TARGET / TT 5 over Target) in the watch's ball look; the facts are a foot line (active insulin, the last bolus, the TT's source and end); Insulin and Target are outline pills with a sphere well | the highlight on the rim at 10:30, pale-mint digits; IOB lit blue, BASAL slate-blue, COB sand from 5 g, a TT violet | the ring, the discs and their values stay, without light | the ring **closes** (3 dp vermilion, every disc a dark well) / URGENT LOW: the compact form with Family's block, the disc row, the curve / the ring is **dashed** (or the struck grey number in the compact form); under an URGENT banner or where the ring does not fit, the compact form (line 1, a row of four discs, the curve) |

Under an URGENT banner each calm device steps back first (Halo's compact ring, Glass's compact card, Orbit's compact
form with its disc row, then the compact number); LOW, URGENT LOW and the old-data forms are safety shapes and stay.
Halo's LOW and URGENT LOW, and Orbit's LOW where its ring does not fit (R under 120 or the curve under its full size),
give way to Family's tile or block (the same safety shape, at Family's size) (§11.14); Orbit's URGENT LOW always shows
Family's block (§11.15). No design can change a safety tone
(`CalmStyle.colorsFor`, `CalmStyleTest`).

### 11.13 Carbs needed: OK, and the panel nits (29 Nov)

The owner: "right now it shows me carbs needed, I want an easy way of acking that". Display only, inside
`:kusi:calmhome`: no dosing, SMB/AutoISF, limit, loop timing, pump, wear or core change. Insulin still opens only the
stock dialogs and Stop is the only command. Commit "Calm home: one-tap OK for Carbs needed, panel nits".

**The OK.** The "Carbs needed" row (rung 3 of §4.5: AAPS's carbsReq while glucose is not low) has a quiet secondary
verb **OK** next to the primary **Carbs eaten** (EN and DE "OK", no dialog, at least 48 × 48 dp; TalkBack: "OK, hide
Carbs needed. It comes back after 30 minutes, when AAPS asks for 5 g more, when glucose goes low or when carbs are
entered."). A tap hides the row and dismisses AAPS's in-app CARBS_REQUIRED notification. One pure rule,
`model/CarbsAck.kt`, decides whether the OK still holds; the row comes back on the first match of:

| # | Condition | `CarbsAck.Back` |
|---|---|---|
| 1 | Glucose is LOW or URGENT LOW (fresh, or the last reading was low), or a reading the screen has (its 3 h) was below LOW since the OK, also a low that came and went while Calm home was not on the screen | `LOW` |
| 2 | A carbs entry appears that was not there at the OK (entered, synced, back-dated): the row is back as soon as AAPS asks again. An extended-carbs part falling due, an old entry leaving the screen's range or a deleted entry is no new entry | `CARBS_ENTERED` |
| 3 | AAPS asks for 5 g or more above the amount at the OK (7 g → 12 g) | `MORE_CARBS` |
| 4 | AAPS stopped asking (carbsReq 0): its next request is a new one | `REQUEST_ENDED` |
| 5 | 30 min have passed since the OK (or the clock went back by more than 1 min) | `TIME` |

An OK that ended is dropped for good (`CarbsAck.keep`): after a low, a carbs entry or a request that ended it never hides
the row again. AAPS asking for less than at the OK keeps it until one of the five. While the OK holds, the notes chip
does not count AAPS's CARBS_REQUIRED note, which the loop posts again on its next run (`CalmStateMapper`); the chip
counts it again once the OK ends.

**What stays.** The number stays **unlit** while AAPS asks for carbs (`CalmLight.Out.CARBS`, after the row's own reason),
so a calm screen after the OK is not a "fresh and fine" screen. The row's safety state (`ROW_CARBS`) stays, so the OK
closes no sheet and opens none. Glance and More keep showing the carbs suggestion ("Carbs 7 g" from the loop run). The
mapper's state is the same as without the OK but for the row (`CarbsAckTest`). A Calm home timer wakes the screen when
the 30 min end (`CalmTimers`).

**Where the side effect lives.** `host/CarbsAckStore.kt`: the ack in memory (Compose state, one per app process, held
by `CalmHomePlugin`, so it survives Full AAPS and back; after a restart the row is back) and `ok(input,
notificationManager)`, which stores the ack for the carbsReq the screen showed and calls the stock
`NotificationManager.dismiss(NotificationId.CARBS_REQUIRED)` once. It is wired in `CalmHomeHost` (`onCarbsOk`). This
dismiss is the only effect besides the screen.

Amended 30 Nov 2026 (§11.19): the OK now goes through `RowDismissStore.dismiss` (`CarbsAckStore.give`), an Undo strip
holds the slot for 6 s, and CARBS_REQUIRED is dismissed only once the strip ended without Undo
(`RowDismissStore.stripEnded`); `ok()` and `onCarbsOk` are gone. LOW rows now have their own OK (a separate
dismissal with its own return rules; URGENT LOW none since build 1611, §11.22); the carbs OK still never holds in a low.

**Why it is safe.**
- A low is never acknowledged away: LOW and URGENT LOW rows have no carbs OK, win the slot anyway, and end an OK given before.
- The OK hides for 30 min at most, and less when AAPS asks for 5 g more, stops asking, or carbs are entered.
- A low ends it even when Calm home was not on the screen during the low (the 3 h readings carry it).
- Nothing the loop reads changes: no setting, no "carbs suggestions suspended", no treatment, no suggestion. The dismiss
  is what a dismiss in AAPS's notification list does, and the loop posts CARBS_REQUIRED again on its next run while
  carbs are still required (`LoopPlugin`). Announcements and the watch are untouched.
- The light stays out and Glance keeps the number, so the request is still visible one tap away.
- In memory only, nothing logged (no new log line), stored or sent.

**The panel.** Panel of the four designs (simulated personas (AI), not real people; not a clinical or usability
study): mean confidence Family 7,7, Halo 7,9, Glass 7,7, Orbit 7,9; no critical misreading.

**Panel nits.**
- **X1, fixed:** the banner's AAPS text drops a leading "<title>:" (also "–", "—", "·"), so "Loop läuft nicht" is not
  said twice: "Seit 16 min keine Loop-Entscheidung, …" (`bannerMessage`, `BannerMessageTest`; render S16).
- **R3, fixed:** the missed-readings banner says it once: "Keine Glukosewerte" and "Der Loop reagiert nicht auf alte
  Werte.", without AAPS's "BZ-Werte fehlen" under it (renders S15, S17). The pod-not-reached banner likewise shows no
  AAPS text.
- **X3, in place:** Glass's read card is top-anchored (air above 24 dp at most); nothing sits low (renders S19b, S1).
- **N3, in place:** an important note gives the notes chip an amber outline, amber text and a leading "!" (§11.11).
- **R1, in place:** a red segment with an action carries a chevron, the Pod segment when the pod is not reached
  included (§11.11; render S12 in all four designs).
- **R2, not changed:** German FROZEN stays **FRAGLICH**. "EINGEFROREN?" fits the home screen but breaks inside the
  word ("EINGEFR|OREN?") in the sheets' quarter-width glucose cell at 745 dp and font 1,3 (tried with Glance, Insulin
  and More over S11 in Family; the cell is shared by every design).

**Renders** (all four designs; synthetic data): `S19_carbs_needed` (in range 5,0 falling, AAPS 7 g, before the OK),
`S19n_carbs_needed_night`, `S19b_carbs_ok` (after the OK: row gone, calm, still unlit), `S19c_carbs_ok_more` (OK at 7 g,
AAPS now 15 g: the row is back), `S19d_low_carbs_no_ok` (LOW with carbs: Carbs eaten, no OK) and `S19_de_f130_745`
(German, font 1,3, 745 dp; Orbit's calm lens gives way to the compact number there, as in S8 and S13). S19 and S19n
replace CR and CRn. `COMPARE.png` now has the rows S1, S1n, S1l, S19, S19b, S3, S12 and S19n. The render test's Full
AAPS and row-fill checks now really run in every frame without a sheet (a sheet test that was always false skipped
them).

**Tests.** `CarbsAckTest` (the rule: the ack, calm and unlit while it holds, each of the five returns with its edge
cases, first-match order, dropped for good, only the row differs), `CarbsOkTest` (Robolectric, the host's path: a tap
hides the row and dismisses CARBS_REQUIRED once, opens nothing; 11 g stays hidden, 15 g brings it back; carbs entered
brings it back; Carbs eaten still opens the stock dialog; LOW and URGENT LOW rows have no OK; a low ends the OK),
`ContextSlotTest` (an acked carbs row gives the slot to the next rung, never a LOW), `BannerMessageTest` (X1).

### 11.14 Polish review fixes (29 Nov)

Three reviews of the polish commits; display only, inside `:kusi:calmhome`. Commit "Calm home polish: review fixes".

- **Carbs OK (M1, M2, F1, finding 4):** the rule above gained the low from the readings (M1), only a new entry counts as
  carbs entered (M2), and the end of AAPS's request (`REQUEST_ENDED`). The notes chip leaves out the re-posted
  CARBS_REQUIRED note while the OK holds (F1; S19 shows "1 note", S19b none).
- **Halo lane (F2):** the band lane's alphas are the spec's 0,42 lit / 0,30 unlit / 0,55 light (they were about twice
  that).
- **Halo LOW (F3):** LOW closes the 10 dp track itself (vermilion, with the watch's two black threshold cuts, a red tint
  inside); URGENT LOW is a deep-red disc inside the closed 10 dp vermilion track at R 108, a 4 dp gap of the field
  between them. Orbit keeps its 3 dp rim and its plain disc, so the two no longer look alike in a low.
- **Shared alarm form (findings 1, 2, F4):** under an URGENT banner at 745 dp and font 1,3, Halo's and Orbit's LOW rings
  had to shrink their digits below Family's and cut the banner's AAPS text to one line. Now a closed or filled ring that
  would draw its digits smaller than Family's (measured in the shared `HaloPolicy`) gives way to Family's LOW tile or
  URGENT LOW block at Family's size (`SharedAlarmHero`), and such a frame yields to the banner's text like a calm one.
  So the banner says as much as in Family (the render test checks the banner text is not cut in S16 in every design)
  and the LOW digits are never smaller than Family's. Where the ring fits (S3, S4 without a banner) it stays.
- **Caps (finding 2):** Orbit's "last reading 14:12" and the frozen age are the shared 13 sp line, not 11 sp caps.
- **N1:** `HeroFrame.of` lost its unused row parameter.
- **Not changed:** §7's loosened words (finding 3 / O1) wait for the owner; word-boundary ellipsis for the banner (F4)
  is not needed while the banner is whole in every design and stays a follow-up.

### 11.15 Orbit with satellites (30 Nov): closer to the watch

The owner: "can we do the Orbit closer to the watch? I mean with the IOB, etc., in the satellites, and the temp target".
Spec: the Orbit-watch spec, V1 "watch-true" (private design record), with the spec check's must-changes M1–M12.
Display only, inside `:kusi:calmhome`; Family, Halo and Glass are unchanged (their renders are byte-identical). Built
through the style slots: `ReadGroup.Ring` (the middle hands the ring all its room, the ring owns the curve),
`FactsStyle.FOOT`, `CurveFrame.valueMin` (Orbit's curve inside the ring has a 34 dp value area); the ring itself is
`OrbitRingHero` (`OrbitRing.kt`), the discs `OrbitDisc.kt`. Commit "Calm home: Orbit with satellites like the watch".

| Disc | Shows | From (the mapped state, nothing new from AAPS) | Tap |
|---|---|---|---|
| **COB** (11 o'clock) | grams, "0" quiet under 5 g, "–" when AAPS has no COB yet | `Facts.cobAll` / `cobKnown` (the chips' COB) | none |
| **BASAL** (1 o'clock) | what the pump delivers now (U/h), the Loop sheet's pump line order (M3) | `BasalNow.of(loop status, temp basal, profile basal, pump initialized)`: stopped or disconnected "0" in text, a temp basal its rate (a zero temp "0"), no APS, no profile or the pump not initialized "–", else the profile basal | the Loop sheet |
| **IOB** (7 o'clock, over Insulin) | units, the sign kept (−1,25); "–" until the chips have a value | `Facts.iob` / `iobKnown` | the IOB split (as the facts row's IOB) |
| **TARGET** (5 o'clock, over Target) | the profile target, quiet; while a TT runs: **TT** in violet, its value (a range on two lines when one does not fit) | `Facts.tt` (running TT) or `Facts.target` | the Target action (as the Target button); none while viewing only |

- **Ring:** R from min(172, half the width) down to 120 in 2 dp steps, the largest that fits: the upper discs 2 dp over
  the digits' cap, the curve at its full size (`CurveMetrics.fullMinPx`, in px). The number Light 84 dp (R/2, 64–84)
  with its cap centre 0,42 R above the ring's centre (1609: SemiBold clamp(0,58 R, 64, 100) dp, 100 at R 172, its cap
  centre 0,44 R, see 11.16), the arrow beside it at 0,36 of the size. The delta · age row is at least 10 dp
  under the digits' lowest ink (the comma), from the font's real metrics and the laid-out baseline (M2; checked at font
  1,0 and 1,3: 11 dp). The curve ±0,68 R wide, down to 0,66 R under the centre; no fade at its right end (M4: the now
  dot, the forecast and the LOW lines keep full contrast). The air under the ring is at most 48 dp and never more
  than above it; the rest goes above (M10; 1609: split evenly, see 11.16).
- **Discs:** r = 30 R / 160 (26–32 dp, +2 at font 1,15 and more), 48 dp to touch, at clock 330°, 30°, 210°, 150°. The
  watch's ball (`OrbitWatchface.drawBall`): a dark body mixed toward the hue (stops 0,48 / 0,32 / 0,18 / 0,12), the
  light from the upper left, a specular at 68/255, a 1,5 dp rim (85 % lit, 55 % unlit, × 0,7 at night; on paper the
  hue at 10 %, the rim at 70 % lit). Lit only with the number (`CalmLight`, unchanged); in LOW every disc is a dark well
  with its value in text (a TT stays violet). No disc ever takes a safety tone (checked in all palettes, M12). The text
  is measured (`OrbitDiscFit`): the value 18 sp / 600 down to 12, the caption 10 sp / 500 caps down to 9 (tracking
  first); a range TT goes to two lines at 14 sp; where the floors do not fit (EN "TARGET" at font 1,3 with a wider
  font) the discs are drawn larger, never cut (M7; the spec's "68 dp" is 56 dp by its own formula). Unknown is "–" with
  a dark rim, never "0" (M6).
- **Compact form** (under an URGENT banner, URGENT LOW always (M1), or where the ring does not fit): line 1 (the calm
  number with its row, or the state's shared form: Family's LOW tile, URGENT LOW block or the struck grey number, M5),
  a row of four discs r 22 (COB, IOB, TARGET, BASAL, 84 dp apart), the curve full width under it. Line 1 goes down to
  the fit floor first so the banner keeps its whole AAPS text (S10 in German). There is no "drop the row" step (M8).
- **Facts → foot line:** the last bolus (a bolus running or starting in blue, the carbs trace) on the left (1609: after
  "IOB 1,25 U", see 11.16); the TT's source and end and a modified profile on the right (while a TT runs, a tap there
  is the Target action). "In range 24 h" (C37) stays a
  context row, unchanged.
- **TalkBack:** the ring is one traversal group: the number, COB, BASAL, the curve, IOB, TARGET. Each disc one node
  in words ("Active insulin, 1,25 units", "Temp target 7,8, <its source>, until 15:44, <time> left", "Carbs on board,
  not known yet"; German too). Taps are single taps on existing paths only (M11): no long press, no
  double tap, never Insulin, the calculator, any amount, carbs or a TT preset.
- **Tests:** `OrbitRingTest` (R 172, IOB and TARGET over their buttons within 8 dp, M2, M10, TalkBack words and order,
  the tap guard, LOW and URGENT LOW), `OrbitDiscsTest` (each disc per state, no safety tone), `BasalNowTest` (the order;
  every fixture agrees with the pump line), `CalmWideFontTest` (the discs' text at font 1,0 / 1,3, app style and wider
  font, EN and DE; the foot line through the clip audit), `CalmRedesignRenderTest` (all C frames; new S20 IOB/COB not
  known, S21 range TT, S22 negative IOB and a zero temp, S23 compact with a TT). Renders: `renders/redesign/C/`,
  `COMPARE.png`.
- **For the owner:** (M9) IOB sits above the context row, over Insulin, not directly above it: the last bolus stays
  in the foot line between them. The stations differ from the watch (the watch: LOOP at 10:30, IOB at 1:30, BASAL at
  4:30, KH at 7:30, the TT at 3 and the bolus ball at 9, the time and date top and bottom); on the phone the Loop is
  in the status row and the lower discs sit over the thumb buttons they belong to. The watch's LOOP ball and its
  bolus ball are not on the phone.

### 11.16 Orbit 1609: review fixes (30 Nov)

Three reviews of build 1609 (safety, design, watch-likeness). Display only, inside `:kusi:calmhome`; nothing in dosing,
the loop, the pump or the watch. Commit "Calm home 1609: review fixes".

- **BASAL disc and the context row agree (safety F1).** The zero-temp and high-temp fixtures (`f02`, `f03`, `f03b`,
  `07b`, `07c`) had a basal *state* but no temp basal, so the renders showed "BASAL 0,85" beside "Loop holds basal at
  0". Each fixture now carries the temp basal its state is read from (as `WidgetLogic.basalState` reads it on the
  phone). `BasalNowTest` checks every fixture's disc against the basal state too: a zero state shows 0 (stopped or a
  temp under 0,05 U/h), a high or quiet temp its rate, a stopped pump "0".
- **§7 in Orbit (safety F2, option b).** The IOB disc sits at 7 o'clock, above the context row; in a LOW the order was
  IOB disc, LOW row, last bolus, Insulin. The foot line now starts with "IOB 1,25 U" (the disc's own caption, short
  enough to share one line with the last bolus where both fit; "–" until AAPS has a value; a tap opens the IOB split,
  as the facts row), then the last bolus: active insulin and the last bolus stand directly above Insulin in every
  state, as in Family. The disc stays (the watch's satellite).
- **The number like the watch (review F4).** SemiBold (the watch's tf600), clamp(0,58 R, 64, 100) dp, 100 at R 172 (was
  Light, R/2 up to 84); its cap centre 0,44 R above the ring's centre. It gets smaller only where its cap would come
  within 2 dp of the upper discs or the unit's widest value ("88,8" / "888") with the arrow would reach within 8 dp of
  the rim; the same for every value, so the number never swells with it. Alarm digits are never lighter than calm ones.
- **Digits on their ink (review F2).** The digits' ink, not their tabular box, is centred on the axis, and the arrow's
  ink starts 0,15 × the size right of the digits' ink (the 1608 "7,1" had 35 dp of gap, "5,0" 20 dp; the spec says 13
  dp at 84). `NumberMetrics` reads the ink with the digits' own paint (weight, tracking, tabular figures).
- **The air split evenly (review F3, design item 3).** The ring's air was at most 48 dp under it and the rest over it
  (123 dp of black under the status row on the S24). Now the drawn discs sit as far under the status row as over the
  foot line (`ReadGroup.Ring.airTop`, M10 still holds: never more air under the ring than over it). `OrbitRingTest`
  measures it to the drawn discs.
- **The bottom row (design item 4, every design).** The drawn Full AAPS and More ended flush on the navigation bar.
  They are 32 dp now (was 36; the notes chip's height) in the same 48 dp targets: 12 dp under Insulin and Target and
  4 dp over the screen's edge, the notes chip on their centre line. A taller row (52 dp) was tried first; it took
  4 dp from the middle and the tightest frames (German, font 1,3, 745 dp) lost the banner's AAPS text and Halo's
  radius, so the pills got smaller instead. `CalmBottomRowTest` checks the margins in all four designs.
- **Forecast on (review F1).** New S24 frames for every design: `S1f_s24_747_forecast`, `S19pf_s24_747_forecast_carbs_tt`
  and `S8bf_s24_747_forecast_tt` (AAPS's forecast on, its line 30 min ahead). In Orbit the now line sits at 0,857 of
  the curve's width, inside the ring above the TARGET disc, which keeps its 2 dp clearance under the curve.
- **Cleanup (design item 2, 5).** The lens hero's code (moon, socket, the words in caps, the facts strip and the curve's
  bleed) is gone; C only ever draws `OrbitRingHero`. The discs' text fit searches its 1 dp steps by halves and is keyed
  on the texts only (about 5 fits instead of up to 22).

### 11.17 Insulin in a low: not locked, a warning instead (owner, 30 Nov 2026)

**The owner's decision (30 Nov 2026):** Insulin is not locked in a low. Commit "Calm home: Insulin is not locked in a low
(owner decision), warning instead".

**Why.** In a low the stock dialogs are the right path, not a padlock. The bolus calculator counts the low glucose and
its own constraints still apply, and "Any amount" is also how a pen dose is recorded. The lock made the owner go
through More → Any amount or Full AAPS for a record, and it told him something he already sees in the red hero above.
The home widget and the watch are different: they give a quick bolus without the calculator, so they keep their lock.

**What changed (`:kusi:calmhome` only, no dosing code).**
- `InsulinAvailability`: no `InsulinLock.LOW` any more. A fresh LOW or URGENT LOW is `Normal` unless another lock or
  AAPS-dialogs-only state applies; a stale low is `DialogsOnly(GLUCOSE_OLD)` (the old glucose, as before for any
  stale value). Every other lock and dialogs-only state is the same in a low as in range (table test over all enum values).
- The safety net is `bolusBlock(bolusInputLowBlind(i))`: the widget's rules with the glucose raised to the LOW line, so
  the net leaves out the LOW block only and still locks on every other widget block (`RECENT_BOLUS`, `SUSPENDED`, …).
  The property test is now "never looser than the widget lock except LOW".
- The Insulin button keeps its normal label ("Insulin"); TalkBack reads "Insulin", never "locked".
- The Insulin menu shows a non-blocking warning on top: a red-edged card with a falling icon, "Glucose is low: 3,6 and
  falling slowly." (or "Glucose is very low: …"), and "The calculator counts it. Any amount does not." A stale low:
  "Last reading was low: 3,6 at 14:12." with the old-glucose reason line. It is one TalkBack node with a polite live
  region. German: "Glukose tief: …", "Der Rechner berücksichtigt das, Beliebige Menge nicht."
- Unchanged: the Target low rule (lowering presets stay locked in a low, C07); the sheet still closes when a low starts
  (SheetGuard), so the warning is read on the next tap.

**"Insulin opens" in a low (1610 review).** With the setting "Insulin opens = Insulin dialog", a tap in a LOW, URGENT
LOW or stale low opens the Insulin menu with its warning first, not the stock insulin dialog directly: that dialog does
not count glucose, so the warning ("Any amount does not") must be seen before it. "Calculator" still opens directly (the
calculator counts the low), and so does the Insulin hold (Calculator). Out of a low nothing changed.

**Elsewhere, unchanged.** The home widget's quick bolus (`WidgetBolusActivity` via `WidgetLogic.bolusBlock` →
`Block.LOW`) is locked in a LOW. The watch's quick bolus (`QuickBolusPicker`, `Block.LOW` → `Why.LOW`, sentinel-low
readings included) is locked in a LOW. The lock widget has no bolus control; it shows the LOW / TIEF pill.

**Amended in build 1611 (owner, 30 Nov 2026: "Ja, überall gleich").** `kusi/4.0.0-nolowlock`, merged with 1610 in
r16, gives the home widget's calculator pill and the watch's quick-bolus picker the same rule: in a fresh LOW or URGENT
LOW they open and warn instead of locking (a low that falls fast stays locked on the watch, as falling fast; an old low
stays locked as old data). Only the widget's quick-bolus pills (`WidgetLogic.bolusBlock`, compiled off in the real
build) keep the LOW lock. Review: [DOSING_REVIEW_R8_no_low_lock.md](../reviews/DOSING_REVIEW_R8_no_low_lock.md).

**Renders:** `renders/redesign/S3_low_carbs.png`, `S4_urgent_low_night.png`, `S3i_low_insulin_menu.png` (new: the
menu with the warning) and the LOW frames of A, B and C.

### 11.18 Facts compact (30 Nov 2026): quiet pills that light up on tap

**The owner (30 Nov 2026):** "make them smaller and, on tap, show more information, but not in a dialog, just
that it lights up". Commit "Calm home: compact facts that light up on tap". The design's spec (Direction P, "quiet
pills"; "FINAL_SPEC §n" in the code comments) is summarised in this section.

**At rest.** The facts row is a 48 dp pill row (12 dp above, the 28 dp pill, 8 dp below; 51,6 dp at font 1,3, the
system's nonlinear font scaling). Left, over Insulin: "1,25 U active", from 5 g of active carbs "1,25 U · ◇ 43 g"
(Orbit "IOB 1,25 U", its discs carry COB). Right, over Target: a running TT "TT 7,8 · 1 h 12" in violet, a modified
profile "Target 5,5 · modified", else the quiet "Target 5,5" without a pill (its tap is Target's). A pill text that
does not fit steps down: 13 → 11 sp in 0,5 sp steps, then the ends' padding 12 → 6 dp, then the short form (only
measured case: English "Target 5,5 · modified" at 1,3 in a wide system font). Never an ellipsis, never two lines.

**On tap.** The pill lights (its accent, 120 ms) and its card grows upward from it over the screen (180 ms EaseOutCubic,
fold 150 ms EaseInCubic; instant with "Remove animations"); nothing below moves. IOB card: LAST BOLUS with the time,
"1,0 U · 42 min ago", the split Bolus / Basal, active carbs, the carbs trace. TT card: TEMPORARY TARGET, the source,
"Until 15:44", the time left, then the profile target. A modified profile: AAPS's name verbatim. Orbit: the IOB disc
and a running TT's disc toggle the same cards and glow while theirs is open.

**The room rule (`FactsRoom`, levels 0–5).** The card never covers row 1, the URGENT banner, the hero, the loop line
under the hero or the buttons. Over a context row it floats above the row with a caret. Level 0 is the full column
card; 1–2 drop lines; 3–4 are the 344 dp panel (4: one line); 5 opens nothing, the pill blinks lit for 600 ms (the
details stay in TalkBack, the Insulin menu's strip and the Target sheet). A title word wider than the column (German
"Szene Nachmittagsspaziergang" at 1,3) takes the panel, and so does an IOB card whose "LAST BOLUS" row or amount line
would wrap in the column (1610). Orbit: the open card's own disc is protected; when the card has no room beside it, it
floats above the disc with its caret on the lit disc (1610; it used to cover the disc). Every fixture, every design, EN at 776 dp and DE at 1,3 / 745 dp: a card opens.

**It folds** on a tap on the card or its pill, Back, Escape, 8 s after the last touch (or the phone's "Time to take
action"; never with TalkBack), a touch elsewhere (which still does its job), a sheet, a scroll, the app pausing, the
slot changing, or a safety state starting in the raw state (a low, stale or no glucose, a bolus, a new URGENT banner, a
priority 1–4 row). It survives new data. It is not saved: a rotation or a restart shows the rest state.

**TalkBack.** Each pill is one node: "Active insulin 1,25 units, …", state "Details shown / hidden", the card's text in
the pill's description (the card has no semantics of its own). The TT pill has the custom action "Change or end temp
target" (Target's action).

**The freed height goes to the curve** (`MiddleRules`): the hero keeps its comfort size until the whole curve fits, then
the curve grows to its cap (Family 260, Halo 180, Glass 330 since 1610, Orbit 180 dp), the rest is air (Glass: inside
its card, above the curve, so the card ends 12 dp above the pill row; 1610). Freed against 1609 (the
old facts row and foot line): English at 776 dp Family 37, Halo 36, Glass 66 (its frosted facts card is gone), Orbit
13 dp; German at 1,3 / 745 dp Family about 66, Halo 64, Glass 100, Orbit 37 dp. Halo at 1,3 / 745 keeps its ring in S8,
S13, S14 and S17 (it gave way in 1609); S4 (URGENT LOW at night) now shows the full curve with the hero at its minimum,
R 93 (1609: R 101,5 with the curve's summary line). Orbit's air under the ring is split evenly (the ring's extra 4 dp
below are gone).

**ThumbButtons.** Insulin's and Target's title and sub-line shrink together (to 0,7 at most) so neither wraps alone.

**What did not change.** No dosing math, no loop input, no lock: the cards show what the screen already knows. The
home widget, the lock widget and the watch are unchanged. `onIobInfo` (the stock IOB dialog from the facts row) is gone
from Calm home; the dialog stays in Full AAPS.

**Tests:** `FactsRevealTest`, `FactsMapperTest`, `FactsRoomTest`, `FactsFitTest`, `FactsCompactTest` (taps, discs,
timers, folds, Back, keys, the room in every fixture, TalkBack EN/DE), `CalmWideFontTest` (every pill at 1,3 in a wide
font), and the updated `CalmShipUiTest`, `OrbitRingTest`, `TargetSheetTest`, `HiddenMapAcceptanceTest`, `CalmStyleTest`.

**Renders:** `renders/redesign/F1_iob_open.png` … `F6_de_f130_745_iob_open.png`, `F2_s24_747_tt_open.png`,
`F3_s24_747_carbs_iob_open.png` and their A, B and C versions; every other frame regenerated (INDEX.md "Facts compact").

### 11.19 Swipe a warning away (30 Nov 2026): it comes back when it matters

**The owner (30 Nov 2026):** "I want to be able to swipe the carbs eaten or glucose low warnings, etc., away, like
dismiss. I can dismiss them like we did for the carbs required, or swipe them away if I'm okay about it." Commit "Calm
home: swipe a warning away, it comes back when it matters". Its spec ("FINAL_SPEC §14" and "DISMISS_SPEC" in the code
comments) is summarised in this section and in the `RowDismiss` KDoc. Display only, inside `:kusi:calmhome`: no
dosing, SMB/AutoISF, limit, loop timing, pump, wear or core change; no AAPS alarm or sound changes.

**What can be hidden, and how.** Every context row that needs no action: LOW and "Last reading was low" (with OK or
a swipe; URGENT LOW no longer, build 1611, §11.22), Carbs needed (OK or a swipe; the §11.13 rule), No glucose, frozen or doubled readings, the eat
reminder, Paused / Super bolus / Disconnected, and "In range 24 h" (a swipe or TalkBack's "Hide"). OK is only on Carbs
needed and on LOW, left of Carbs eaten (TalkBack: "OK, hide Low. It comes back after 15 minutes, or sooner
when glucose falls 0.5 mmol/L further, is very low or AAPS asks for 5 g more."). Never: a running or finished bolus, a
pod fault, a suspended pod, the loop not running, the pump not reached and, since build 1611, URGENT LOW, also as
"Last reading was low" from an old reading under 3,0 (§11.22, §11.24) (no movement, no OK, no Hide, a Reject
haptic).

**The gesture.** Left or right after the touch slop, locked to horizontal when |dx| ≥ 2 |dy| (a vertical drag never
moves the row). It commits at 40 % of the row's width, or with a fling of 1000 dp/s after 56 dp; else it springs back
in 200 ms. Behind the row, on the side it leaves: eye-off and "Hide", quiet under the threshold, the row's tone at 24 %
past it (GestureThresholdActivate haptic on the crossing). A drag on the row cancels the tap of its button (a swipe that
starts on Carbs eaten never opens the dialog); a swipe on the curve or a pill never reaches the row; a row that changes
under the finger (LOW → URGENT LOW) cancels the drag and records nothing. The drag reads its positions on the box that
stays put (the moving row's own frame would halve the velocity).

**The Undo strip.** 48 dp in the slot: "Low hidden · back by 14:47 [Undo]" (or "Hidden · back by …", or Undo below, as
it fits; Disconnected: "Pump disconnected hidden · back by …", a 15 min snooze). Polite live region; TalkBack's Hide
moves focus to Undo. It ends after 6 s or the phone's "Time to take action", when the app pauses, when the dismissed row
comes back, or when a higher row takes the slot; then the slot collapses. For Carbs needed AAPS's CARBS_REQUIRED note
is dismissed only once the strip ended without Undo. **This is the one effect beyond Calm home's display** (1610 review):
a swipe on Carbs needed, like its OK before (§11.13), dismisses AAPS's in-app CARBS_REQUIRED notification, which cancels
its system notification and refreshes the alarm sound (`CommonNotificationManager.removeMatching`). It is kept because
the owner asked for the swipe "like we did for the carbs required", and the loop posts the note again on its next run
while carbs are still required. No other kind touches AAPS's notifications.

**When it comes back** (`RowDismiss.back`, first match; an ended dismissal is dropped for good):

| Row | Back at once when | Hidden at most | Ends (dropped) when |
|---|---|---|---|
| LOW / Last reading low | URGENT LOW (always; it cannot be hidden itself, §11.22); any reading since then 9 mg/dL (0,5 mmol/L) or more below the one dismissed; fresh → stale or stale → no data; a stale low dismissed and fresh data back, still low (1610); AAPS asks 5 g more | 15 min | a fresh reading of 76 mg/dL (4,2) or more, or any reading since the dismissal of 76 or more (1610: also while Calm home was not drawn) |
| Carbs needed | §11.13 (`CarbsAck`): a low, carbs entered, 5 g more | 30 min | AAPS stops asking |
| No glucose | the age crosses 30 min (no data) | 30 min | a fresh reading, or any reading newer than the dismissed one (1610) |
| Frozen / doubled readings | the other kind | 30 min | quality OK on a fresh reading |
| Eat reminder | it rings; +5 min or a new reminder | 30 min | it is stopped |
| Paused / Super bolus | another mode or a new end | 60 min | the mode ends |
| Disconnected | another mode or a new end | 15 min (snooze) | the mode ends |
| In range 24 h | 5 points lower than dismissed | 6 h | the setting is off |

Every kind is dropped (its row shows again) when the phone's clock goes back by more than a minute. A carbs entry
keeps a LOW hidden (the owner is treating it). A Calm home timer redraws at each "back by" time.

**Family rules.** A hidden LOW (while glucose is LOW; never an URGENT LOW row, §11.22) also hides Carbs needed and, for
a stale low, No glucose: the slot never shows a lesser row of the same low. Out of the low a held LOW dismissal hides nothing.

**What does not change (the invariant, tested over every ship fixture and every dismissal sequence).** The number and
its words (LOW, URGENT LOW, the age), the banner, row 1, the facts and the notes count stay as they were; the light (it
stays out), the Insulin and Target locks and Insulin's low warning (§11.17), the facts card's safety folds and a running
bolus's Stop read the row before any dismissal (`CalmHomeState.rawContext`). Only the slot changes, and the loop line's place: a hidden
row's foot line moves under the number (a hidden LOW's "Loop holds basal at 0 U/h"), and a hidden mode row's line
shows under the number ("Loop paused by you until …"), so it never vanishes.

**Memory only.** `host/RowDismissStore.kt` (held by `CalmHomePlugin`, wraps `CarbsAckStore`): at most one dismissal per
kind; it refuses rows that need action. A restart, process death or update shows every row again. More lists what is
hidden ("Hidden on home: Low · back by 14:47 [Show]").

**Deviations from the spec.** The gesture is a hand-built pointer drag (`anchoredDraggable` has no 2:1 direction
lock). The strip's time does not pause while TalkBack focuses it; it uses the recommended timeout instead. Focus to Undo
is best effort. Carbs needed is not swipeable on a viewing-only phone (its OK dismisses an AAPS notification). The raw
row keeps today's carbs OK (the light's reason stays "carbs" while AAPS asks).

**The home widget, the lock widget and the watch are unchanged:** the widget's quick bolus and the watch's quick bolus
keep their LOW lock (§11.17), and no dismissal reaches them. (Build 1611: the watch's picker and the widget's
calculator pill warn in a low instead, see the amendment in §11.17; no dismissal reaches them either.)

**Tests:** `RowDismissTest` (every return rule with its edge: 9 vs 8 mg/dL, 76 vs 75, 15 min vs 14:59, +5 vs +4 g, 30
min, the clock), `RowDismissSlotTest` (the next rung, the family rules, rows 1–2 never hidden, the invariant over every
fixture, the loop line's place, the timers), `RowDismissStoreTest` (refused rows, Undo, the CARBS note only after the
strip), `RowDismissUiTest` (Robolectric: 40 % and the fling, the spring-back, a vertical drag, Carbs eaten vs the
swipe, the curve and the pills, rows that never move, the identity change, OK EN/DE, Hide on every other row, the
strip's 6 s and 20 s, a higher row, the row coming back, the facts card's folds, the CHANGE 2 warning with LOW hidden,
More → Show) and the adapted `CarbsOkTest`, `CarbsAckTest`.

**Renders:** `renders/redesign/D3_carbs_hidden_undo.png` (the strip after the carbs OK), `L1_low_hidden_undo.png` (the
strip after the LOW OK), `L2_low_hidden.png` (LOW hidden after the strip, the number still red),
`D2_swipe_past.png` (mid-swipe past 40 %), each in A, B and C; every LOW frame regenerated with the LOW row's OK;
`COMPARE.png` has L1 and L2 after S3.

### 11.20 Calm home 1610: review fixes (30 Nov 2026)

Three reviews of 1610 (logic, code, visual) found no veto and nothing outside `:kusi:calmhome`. Commit "Calm home 1610:
review fixes". Still no dosing, SMB/AutoISF, limit, loop timing, pump, wear, widget or core change.

**Swipe to dismiss (§11.19).**
- A LOW dismissal ends when any reading since it reached 76 mg/dL (4,2), not only the current one. Before, a new low
  that started while Calm home was not drawn (screen off, Full AAPS: nothing settles the dismissal) stayed hidden by
  the old one for up to 15 min. The host keeps 20 min of readings, longer than the 15 min hold.
- A stale low that was dismissed comes back when fresh data returns and is still low (`Back.CHANGED`): the row is then
  "Glucose is low" with Carbs eaten, which is new information.
- "No glucose" stores the reading's time; any newer reading ends the dismissal, so a new gap after data came back is
  shown at once.
- "In range 24 h" never stands in for a hidden row: behind a hidden LOW, No glucose, quality, eat or mode row the slot
  stays empty. Before, a hidden LOW let the cheerful "In range 24 h · 87 %" show under a red number.
- The CARBS swipe's one effect on AAPS (its CARBS_REQUIRED note) is named in §11.19.

**Insulin in a low (§11.17).** "Insulin opens = Insulin dialog" goes through the menu and its warning in a low. The
calculator path is unchanged.

**Facts compact (§11.18).**
- Orbit: a second tap on the lit IOB or TT disc folds its card. Before, the root's pointer watch folded it on the
  down and the disc's click opened it again.
- Orbit: the open card's own disc is protected. With no room beside it, the card floats above the disc with its caret
  on it (`F3_low_iob_open`, `F3_s24_747_carbs_iob_open`). Only where neither fits (the compact disc row right under the
  number, as in a pod fault under its banner at DE 1,3 / 745 dp) does it cover the disc as the last resort, so a card
  still opens; in a pod fault Insulin is locked and the card is the only place for the last bolus. The test checks
  every Orbit ring fixture: an open card never covers its own disc.
- Orbit: the lit disc's glow is drawn before the disc's clip, as a 12 dp ring at 14 % fading out from the edge (it was
  cut to 4 dp and nearly invisible).
- Glass: the curve's cap is 330 dp, and the air that is left goes inside the read card, between the number zone and the
  curve. The card ends at the middle's foot (12 dp above the pill row), with no empty band under it. The §6 acceptance
  checks Glass even at its cap. The IOB card no longer meets the read card's bottom edge.
- The IOB card takes the 344 dp panel when "LAST BOLUS" and its clock, or a part of the amount line, would wrap in the
  column (German at 1,3: no seven-line tower).
- The TT card keeps "target 5,5" together (no-break space). The profile name breaks before a " · ", never leaving the
  dot at a line's end. The TT pill reads "TT 7,8" in violet with the value bold, and the time left in grey at the normal
  weight, as in the mock.

**Performance and robustness.**
- The open card's own box is a plain field that only the pointer watch reads, so its writes no longer recompose the
  card's host on every frame.
- The card grows inside a box of its final size, so the room-rule layout is not measured again on every animation frame.
- The format regex is compiled once.
- The swipe's place is one float state that the drag writes directly. Composition reads it only through derived states
  (moved, side, past). The drag no longer launches one coroutine per move; tests read the row's place from its bounds.
- The motion settings are read once per screen and provided to all of it. They are read again on resume and when
  TalkBack turns on or off.
- A failure in the IOB split read leaves the split out instead of blanking the screen.

**Tests:** new cases in `RowDismissTest` (76 since the dismissal, stale → fresh, newer reading), `RowDismissStoreTest`
(a new low without a settle), `RowDismissSlotTest` (In range never as a stand-in), `CalmActionsTest` and
`CalmSheetsTest` (Insulin dialog in a low), `FactsCompactTest` (second tap on the lit disc, Orbit card vs its own disc
in every fixture, the Glass band at the cap) and `FactsFitTest` (the TT pill's colours).

**Renders:** every `renders/redesign` frame regenerated, including the A, B and C sets and the INDEX files.

### 11.21 Build 1609 (30 Nov): from the phone back to the design

(Written for the public 1609 docs; it describes build 1609, which came before §11.17–11.20. Numbered after them so
that the 1610 references stay valid.)

Build 1608 (the four designs with §11.13–11.14) ran on the maintainer's phone, the S24 of §4.1 (747 dp at 450 dpi,
gesture navigation, the phone's own system font). Its renders had passed; the phone showed five things they had not.
Build 1609 answers them. It is display only, inside `:kusi:calmhome`: no dosing, SMB/AutoISF, limit, loop timing,
pump, watch or core change, and no new setting or core hook. Commits "Calm home: arrow air, bottom row margin, measured
chip labels, no empty band", "Calm home: Orbit with satellites like the watch" and "Calm home 1609: review fixes".

**The owner's five points on 1608, and why they happened**

| # | On the phone (in short) | Root cause | In 1609 |
|---|---|---|---|
| 1 | Halo: the arrow under the glucose is too close | The arrow sat 0,39 R under the ring's centre and at least 4 dp under the digits (Orbit 6 dp): its ink only about 11 dp under the comma's tail | 0,445 R and at least 10 dp: its ink about 28 dp under the baseline, 17 dp under the comma's tail. Orbit's arrow sits beside the number (§11.15–11.16; the watch leads its delta row with it) |
| 2 | Full AAPS and More too close to the buttons above | The drawn 36 dp pills sat 6 dp under Insulin and Target; 6 dp lower, they ended flush on the navigation bar | 32 dp pills (the notes chip's height) in the same 48 dp targets: 12 dp under Insulin and Target, 4 dp over the screen's edge. A taller row was tried first; it took room the tightest frames need (§11.16). `CalmBottomRowTest` checks the margins in all four designs |
| 3 | "Can we do the Orbit closer to the watch?", with IOB and the rest in the satellites, and the temp target | – | Orbit with satellites (§11.15) and its review fixes (§11.16); in short below |
| 4 | "Full AAPS" cut at its end, in every design | The bottom row measured its labels with a bare 13 sp style, while the chips drew them in the app's Material text style (0,5 sp tracking per letter, in the phone's font), so the row chose the 104 dp pair and the label overflowed it. The Robolectric renders have no Material theme, so they never showed it | Full AAPS, More, the notes chip and the status capsule measure their labels in the style they are drawn in. `CalmWideFontTest` runs Calm home in the app's text setup, with extra tracking as a stand-in for a wider system font, at 384 dp, font 1,0 and 1,3, English and German, in all four designs: nothing cut, each label one whole line in its chip, Orbit's ball texts fit at their floors |
| 5 | An empty band above the "Carbs needed" card | The middle reserved the full curve in pixels (309 px for 110 dp at 450 dpi), but the curve tested its size in dp (109,87 < 110), fell back to its summary line and drew it in the full curve's box: about 95 dp stayed empty | Both use the same test in pixels (`CurveMetrics.fullMinPx`); a summary with enough room becomes the plot again, else the room goes to the air |

**New frames.** The S24 (747 dp at 450 dpi) in the app's text style, in every design: `S1_s24_747`, `S19_s24_747`,
`S19p_s24_747_carbs_zero_temp_tt` (a busy state, synthetic) and, with AAPS's forecast on, `S1f_s24_747_forecast`,
`S19pf_s24_747_forecast_carbs_tt` and `S8bf_s24_747_forecast_tt`. `COMPARE.png` now has 13 rows, the last three on the
S24. Every frame is rendered from the code with synthetic data (`renders/redesign/`, an INDEX.md per design).

**Orbit in short** (§11.15–11.16). One ring, as on the Orbit watch face: R 172 on the S24, the SemiBold number
(100 dp) with its arrow beside it, the delta · age row under it and the 3 h curve inside the ring. Four balls sit on
the ring in the watch's ball look: **COB** and **BASAL** (what the pump delivers now, in the Loop sheet's order) at the
top, **IOB** over Insulin and **TARGET** over Target, which turns violet and says **TT** while a temp target runs.
They are lit only with the number; in a LOW the ring closes and every ball becomes a quiet dark well with its value in
text; no ball ever takes a safety tone, and a value AAPS does not know yet is "–", never "0". URGENT LOW, an URGENT
banner or a screen without room give the compact form: line 1, a row of four balls, the curve. A tap on IOB opens the
IOB split, on BASAL the Loop sheet, on TARGET the Target button's action (the Target sheet, or Change or end while a TT runs); COB has none. The foot line "IOB 1,25 U · Last bolus
1,0 U · 42 min" keeps active insulin and the last bolus directly above Insulin (§7). It differs from the watch on
purpose: the Loop stays in the status row (no LOOP ball), IOB and TARGET sit over the buttons they belong to, TARGET is
always there, and there is no bolus ball. The arrow sits beside the number; the watch leads its delta row with it.

**The panel.** Five personas judged the 1609 renders: simulated personas (AI), not real people; not a clinical or
usability study. Orbit was judged in full; Family, Halo and Glass on the S24 frames and the contact sheet, where 1609
changed them (their safety frames passed in the panel of 1608).

| | Orbit | Family | Halo | Glass |
|---|---|---|---|---|
| Mean confidence / ease / calm (1–10) | 8,2 / 7,7 / 8,3 | 7,7 / 7,8 / 7,9 | 7,9 / 7,9 / 7,9 | 7,7 / 7,9 / 7,6 |
| Picks | 3 | – | – | 2 |

The gate passed in every design: no critical misreading, no must-fix, no score below 7. On the renders the five
points are fixed; how they feel on the phone, in its own font, is the owner's to judge, since the renders draw Roboto
(`CalmWideFontTest` covers a wider font in code). Open, not blocking (the owner's call): Orbit's foot line says "IOB",
not "Active insulin" (two personas would prefer the plain words; the watch says IOB too, and "Active insulin" on its
own line cost the tightest German frames their banner text); the lit BASAL ball is the brightest of the four; the foot
line wraps by width, not at its " · "; the compact balls are tight; and Orbit's stations differ from the watch's, on
purpose (above).

**On the phone.** Build 1609 has run on the maintainer's phone since 30 November.

### 11.22 Build 1611: URGENT LOW cannot be swiped away (owner, 30 Nov 2026)

**The owner (30 Nov 2026):** swipe to dismiss "for everything except Loop not running / Pump-Pod not reached and
URGENT LOW". LOW keeps its swipe and its OK, a dismissed LOW comes back by the rules of §11.19, and entering carbs does
not bring it back. Commit "Calm home: URGENT LOW cannot be swiped away (owner decision)". Display only, inside
`:kusi:calmhome`: no dosing, SMB/AutoISF, limit, loop timing, pump, watch, widget or core change; AAPS's alarms and
sounds are untouched.

**What changed.**
- `RowDismiss.kindOf` and `nameOf` are null for an URGENT LOW row, fresh or as "Last reading was low" (a stale
  urgent reading; an old reading is never classed URGENT LOW, so that case came only with §11.24). The row never moves; a horizontal drag gives one Reject haptic, as on Loop not running. It has no OK and
  no TalkBack "Hide"; Carbs eaten stays. `RowDismissStore.dismiss` refuses it.
- `ContextSlot.pick` never hides an URGENT LOW row, whatever dismissal is held. Before, a LOW dismissal also hid the
  URGENT LOW row until the store dropped it.
- `RowDismiss.back`: a LOW dismissal comes back (`Back.WORSE`) on any URGENT LOW, at every point of its 15 min and
  with carbs entered. The rule "an URGENT dismissal holds through URGENT → LOW" is gone with the urgent dismissal, and
  so are the "Very low" name, its strip text and its TalkBack label (`Snapshot.Low` no longer has `urgent`).
- Unchanged: a LOW dismissal ends for good at 76 mg/dL (4,2), and carbs entered keep a LOW hidden.

**Why it is safe.** It only removes something that could be hidden. The number, its words, the banner, the light and
Insulin's low warning (§11.17) already read the row before any dismissal (`rawContext`); now the slot always shows the
URGENT LOW row too.

**Tests.** `RowDismissTest` (URGENT LOW fresh, stale and with carbs recorded: no kind, no name, no snapshot; a fresh,
a stale and a carbs LOW dismissal at 1, 5 and 14 min of its hold, also with carbs entered: back, WORSE, on URGENT
LOW), `RowDismissSlotTest` (URGENT LOW shown with every kind held, fresh and stale; through the mapper: LOW hidden,
carbs entered keep it hidden, 2,9 four minutes later shows the urgent row and drops the dismissal), `RowDismissStoreTest`
(the 2,9 ship fixture is refused), `RowDismissUiTest` (Robolectric: no OK, no Hide, a slow drag and a full swipe each
way never move it, one Reject per gesture, Carbs eaten still opens the dialog; a LOW dismissal during the Undo strip
and after it, with carbs entered, never hides a later URGENT LOW; the rows that need action give one Reject per
gesture) and `CarbsOkTest` (the URGENT LOW row has no OK at all).

**Renders.** `S4_urgent_low_night` (Family, A, B, C) and `S4_de_f130_745` (A, B, C) regenerated: the row has Carbs
eaten only. `COMPARE.png` has no generator in the repo; its S4 row was rebuilt from the new frames at the same cell size
and filter (the old cells matched the old frames pixel for pixel). The INDEX files state the rule.

### 11.23 Build 1611: Orbit's name in the Design setting

Promised to the owner with 1610: the setting named Orbit by its first look, "Orbit (a lit lens rim)". Since §11.15 it
is the watch's ring with its satellites, so the entry now says **"Orbit (a ring with satellites, like the watch)"**,
German **"Orbit (ein Ring mit Satelliten, wie auf der Uhr)"** (`kusi_calm_home_pref_design_orbit`). The stored value
(`orbit`) is unchanged, so a chosen design stays chosen. Commit "Calm home: Orbit setting describes the watch-like
ring". The README's designs image takes its captions from this setting (`docs/kusi/showcase/tools/calm_home_images.py`);
it is rebuilt from the 1611 renders, and a caption too wide for one line now breaks after its comma.

### 11.24 Build 1611: an old reading under 3,0 cannot be swiped away either (dosing review R9)

The integration review of build 1611 ([DOSING_REVIEW_R9_r16_integration.md](../reviews/DOSING_REVIEW_R9_r16_integration.md),
R9-2) found a gap in §11.22: an old reading (12 min or older) is never classed as URGENT LOW, because its trend is old
(`CalmStateMapper.lastRange`). So a reading under 54 mg/dL (3,0 mmol/L) that had grown old showed "Last reading was
low" as a LOW row, with its swipe and its OK, although §11.22, the README and KUSI_CHANGES say an urgent low cannot be
swiped away "also as Last reading was low". The code now does what the text says:

- `CalmStateMapper.lastUrgent`: an old reading under 54 mg/dL. The hero, its word ("last LOW"), the row's text and
  its red tone are unchanged; only the row carries `ContextRow.Low.lastUrgent`.
- `RowDismiss.kindOf` and `nameOf` are null for that row: it never moves, has no OK and no Hide, like URGENT LOW.
- `ContextSlot.pick` never hides it, whatever is held, and `RowDismiss.back` ends a held LOW dismissal (`Back.WORSE`)
  when such a reading comes in (a late upload that arrives already old).

Display only, inside `:kusi:calmhome`: no dosing, SMB/AutoISF, limit, loop timing, pump, watch, widget or core change.
It only removes something that could be hidden. Tests: `CalmStateMapperTest` (a stale 50 stays last LOW and is not
swipeable; a stale 54 keeps its swipe), `RowDismissTest` (no kind, no name, no snapshot; a held stale LOW comes back on
a late reading of 50, not of 55) and `RowDismissSlotTest` (never hidden; through the mapper: a stale LOW hidden, then a
late 50 shows the row and drops the dismissal). No render shows an old reading under 3,0, so no frame changed.
