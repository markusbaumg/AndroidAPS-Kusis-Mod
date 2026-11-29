# Simple home: "curve-first"

Designer: team member curve-first. This is an optional start screen for the kusi AAPS 4 build. It is off by default, and Full AAPS is always one tap away.
It is a view over existing AAPS logic only. No new dosing code, no new alarms, and no new thresholds beyond those the watch and widgets already use.

**Idea in one line:** the curve is the screen. The glucose value rides the "now" line at the end of the curve. The few indicators are quiet chips at the top. The only actions sit in a floating dock in the thumb zone.

All values in the mockups are synthetic, in mmol/L with a decimal comma. Labels are English because the AAPS app is in English.

## Files

| Screen | Dark / light PNG (1080 x 2340 = S24 at 2.8125) |
|---|---|
| S0: read-only stage (no actions) | `png/00_stage0_readonly_{dark,light}.png` |
| 1: in range, calm | `png/01_normal_*` |
| 2: high and rising after a meal | `png/02_high_rising_*` |
| 3: urgent low, falling fast | `png/03_urgent_low_*` |
| 4: stale, no data for 20 min | `png/04_stale_20min_*` |
| 5: pod fault (urgent) / 5b: loop suspended (attention) | `png/05_pod_fault_*`, `png/05b_loop_suspended_*` |
| 6a: insulin confirm with IOB / 6b: bolus running with Stop | `png/06a_insulin_confirm_*`, `png/06b_insulin_running_*` |
| 7a: Target sheet / 7b: target running | `png/07a_target_sheet_*`, `png/07b_target_running_*` |
| 8a: More sheet / 8b: Loop sheet (2-tap suspend) / 8c: value detail | `png/08a_more_sheet_*`, `png/08b_loop_sheet_*`, `png/08c_value_detail_*` |
| 9a: Full AAPS with the way back / 9b: the setting | `png/09a_full_aaps_*`, `png/09b_setting_*` |

Overviews: `board_dark.png`, `board_light.png`, `cvd_check.png` (deuteranopia, protanopia, greyscale).
Sources: `html/*.html` (self-contained, no network), `src/gen.py` (generator), `src/render.sh` (headless Chrome).

## 1. Layout (dp, 384 x 832, portrait)

Read from top to bottom, the screen follows One UI: you look at the top and act at the bottom.

| Zone | y (calm) | Content | Rules |
|---|---|---|---|
| Status bar | 0-32 | system | |
| **Row 1** | 34-80 | left: **loop chip** (AAPS loop glyph + age `1′`); right: **Full AAPS** pill | Fixed. Nothing else is ever placed in this row. No sheet and no scrim covers it, so stop/suspend and the way back stay live from every state. |
| Banner (contextual) | +58-72 | Level 2 (amber) or 3 (red) AAPS state: one line of what happened, one line of when/what, and one action verb | Highest priority only. Its action is the fix. Red banners cannot be hidden or swiped away. A sheet never covers it. |
| Status rail (contextual) | +38 | quiet chips, only while true: TT (value, time left, source), basal (only at 0 or high), profile % or scene, pod/sensor near end, `2 notes` | Absent when calm. Scrolls horizontally if crowded. Each chip is a tap target (48 dp hit area). |
| **Curve** (hero) | flex, about 500 calm | full-bleed, edge to edge. Past 3 h to the left of the now line (x = 288, 75 %), 60 min prediction fan to the right | See 1.1. Shrinks first when the banner, rail or dock grow. |
| **Dock** | bottom 30, 8 from the edges | floating glass card, radius 30: grabber, contextual row (Carbs or running bolus), **decision strip** (IOB, Last bolus, COB ≥ 5 g), lock line, **button row** | Anchored to the bottom. Contextual rows grow it upward. The button row never moves, and nothing ever takes the place of an insulin button. |
| Gesture bar | 806-832 | Android | The dock's grabber sits 30 dp above it, so swipe-up to More never conflicts with the home gesture. |

### 1.1 The curve

- Fixed linear y-axis 2,0-16,0 mmol/L; higher values are clipped. Band 3,9-10,0 is a faint fill with a hairline at 10. The 3,9 line is dashed in the low colour. Only two axis labels: `10` and `3,9`, placed on the left.
- The line is 3 dp, coloured by zone with clip paths: green in range, amber above, vermilion below. A faint area fill runs from the curve down to the 3,9 line, in the same zone colours. A dip below 3,9 therefore shows as a vermilion "pool".
- **Now dot:** a 6,5 dp dot with a 13 dp halo in the zone colour. A soft ambient glow in the zone colour sits behind it, the same idea as the "Luft" widget glow. It is strong only for urgent low.
- **Prediction fan:** the min/max envelope of the AAPS prediction lines that already exist (`predBGs`), drawn neutral grey at 16 % to 5 %, with a dotted median. Display only, no new maths. It is hidden when the data is stale. It can be switched off (Q5).
- **Marker lane** (22 dp, under the plot): manual bolus as a blue drop with its amount, SMBs as 1,8 dp dots (quiet trace, Q6), carbs as a ring on the curve with its grams. An active TT is a purple line with an 18 dp tinted band from its start to its end, running into the future.
- **Stale gap:** the curve stops at the last reading. From there to now the plot is hatched, with an amber edge, so a missing value looks missing.

### 1.2 Value bubble ("value at the end of the curve")

- Big value + trend arrow, and under it a subline: range tag + delta (5 min) + age (`+0,1 · 1′`).
- **Position rule** (three positions only, so the eye learns them):
  1. Default **top-right on the now line**. The now line is drawn as a dotted stem from the bubble down to the dot, and is cut around the number so nothing crosses it.
  2. **Top-left** when the curve end or the fan reaches the top third (highs). A rising high always comes from the lower left, so that sky is free.
  3. **Bottom-right** on a feathered background plate, only if both top positions collide (high for 3 h).
  The position changes with a 250 ms fade and never slides across the curve.
- The vertical position of the dot against the band is itself a non-colour range cue. Curve-first gets this for free.

### 1.3 Buttons

`[0,5 U] [1,0 U]  [◎ Target]`. All are 64 dp tall with a 22 dp radius, 8 dp apart, and the Target button is separated by a further 6 dp gap. Insulin buttons carry a blue drop and the Target button a purple ring: different icon, colour and position. The amounts are the same as on the watch and the widget (configurable).
A locked button stays in place, greyed to 38 %, with a lock glyph. The reason is written in words above the buttons (`Insulin locked · glucose low`).

## 2. Type scale

The mockups use SF. On the device, the system font (One UI Sans or Roboto Flex) with tabular figures.

| Role | Size / weight |
|---|---|
| Glucose value | 80 / 600, tracking −2,5, tabular (64 when stale or struck) |
| Trend arrow | 40 dp, 3 dp stroke, rounded |
| Bubble subline | 15 / 600 |
| Strip value / unit | 19 / 600, unit 13 / 600 |
| Strip label | 11 / 700, caps, +0,7 tracking |
| Insulin button amount | 21 / 650 (unit 14) |
| Banner title / detail | 15,5 / 700, 13 / 500 |
| Chips | 13 / 600 |
| Sheet title / subtitle | 21 / 700, 13,5 / 600 |
| Sheet rows | 15,5 / 600 |
| Axis, markers | 10,5 / 600-700 |
| Fine print | 12,5 / 600 |

At 200 % font scale the curve gives up height first and the strip wraps to two lines. The value never drops below 56.

## 3. Colour

| Token | Dark (OLED) | Light | Use | Contrast on bg (dark / light) |
|---|---|---|---|---|
| bg | #050608 | #F5F6F8 | screen | |
| surf / surf2 | #12161C / #1A1F27 | #FFFFFF / #EEF0F4 | dock, sheets, buttons | |
| ink / ink2 / ink3 | #F3F5F8 / 70 % / 52 % | #0E1217 / 74 % / 60 % | text tiers | ink3: 5,0 / 4,8 |
| in range | #3DDC97 | #0A7A50 | value, curve | 11,5 / 5,0 |
| high | #FFB547 | #9C5A00 | value, curve, HIGH tag | 11,5 / 5,0 |
| low (vermilion) | #FF5E6C | #C42F2F | value, curve, urgent block | 6,8 / 5,1 |
| on-low | #1C0508 | #FFFFFF | text on urgent block or red banner | 6,6 / 5,5 |
| IOB / insulin | #6CC4FF | #1E73C2 | drops, IOB, Deliver | 10,6 / 4,9 |
| target | #B9A0FF | #6A4BD6 | TT chip, line, button | 9,2 / 5,8 |
| carbs | #E9C38E | #93661E | carbs marker and action | |

- The green, amber and coral are the ones the Halo, Glass and Orbit watch faces and the widgets already use, so a state reads the same on wrist, lock screen and phone.
- No colour floods. Colour is spent only on the value, the curve, the dot glow and states at Level 2 or 3.
- **Colour-blind safety: never colour alone.** Every range state has at least two non-colour cues:
  - position of the dot against the band;
  - words: `HIGH` above 13,9, `LOW` below 3,9, `URGENT LOW` below 3,0 or falling fast below 3,9, `NO DATA · 20′`;
  - shape: a filled block for urgent low, a strike-through value plus hollow dot plus hatched gap for stale data, and the AAPS loop glyph shapes (ring, pause bars, plug, cross);
  - the trend arrow.
- Simulated with Machado 2009 (deuteranopia, protanopia) and greyscale in `cvd_check.png`. The urgent low stays a heavy filled block, and stale data stays struck and hatched.
- Known limit: in range and 10-13,9 (no word yet) differ mostly in brightness and position for deutans. That is acceptable because no action depends on that boundary. The HIGH word starts at the watch's 13,9.
- No dark red on black. Small red text appears only on a light fill. In the light theme every colour used as text reaches at least 4,5:1.

## 4. States and attention ladder

| Level | Example | Shown as |
|---|---|---|
| 0 calm | closed loop OK, data fresh, in range | loop chip `↻ 1′` + value + curve + dock. Nothing else. |
| 1 info | TT, scene, profile %, basal at 0 or high, COB, running bolus | rail chip, decision strip, or the running-bolus row with Stop |
| 2 attention (amber) | glucose stale ≥ 12′, loop late, loop suspended or disconnected (with end time), pod or sensor near its end, pod not reached | amber banner + verb (`BG check`, `Resume`, `Pod`); loop chip turns amber with words |
| 3 urgent (red) | any URGENT AAPS notification: pod fault, occlusion, pump unreachable, delivery failed, BG readings missed, loop not running; plus urgent low | red banner (cannot be hidden), or the urgent value block; insulin locked |

The colour rules for each state are in section 3. Here is what each state does to the layout:

- **Low:** the `LOW` tag appears and the insulin buttons lock. A **Carbs** row appears inside the dock, above the strip, so it never takes an insulin slot. The basal chip says `Basal stopped by loop · 0 U/h`.
- **Urgent low:** the bubble becomes a filled vermilion block with `URGENT LOW`. The low zone of the curve is tinted.
- **Stale (12-29′):** the value shrinks to 64, is struck through and dimmed, and gets the `NO DATA · n′` tag. The fan is hidden and the gap hatched. Quick insulin locks with `no current glucose`. The banner offers `BG check` (careportal), and the full Insulin dialog stays reachable via More.
- **No data (≥ 30′):** the value is replaced by `– –` with `No glucose since 21:10`.
- **Loop unknown after an app start** (`lastRun` is null): the chip shows `Loop –` in grey, not OK. All actions show `AAPS starting…`.
- **No active pod or pod fault:** a red banner with `Open` (Dash tab), and the loop chip shows `✕ No delivery`. Insulin is locked with `no working pod`, and no insulin path is offered from this screen. The Target button stays available because it doses nothing.
- **Running manual bolus:** a dock row reading `Delivering 0,40 of 1,00 U` with a progress bar and a big **Stop**. The insulin buttons lock until it ends. The stock root `BolusProgressOverlay` keeps working above everything.
- **NORMAL notifications:** a quiet rail chip (`2 notes`) that opens the stock notification sheet.

## 5. Actions: every button ends in an existing AAPS path

| Control | Calls (existing) | Confirm |
|---|---|---|
| `0,5 U` / `1,0 U` | kusi `WidgetBolusFlow` → `BatchExecutor.prepare` → master `confirmationLines` → `commit`. Locks come from `WidgetLogic.bolusBlock`. | Confirm sheet, see below |
| Same buttons while `KUSI_QUICK_BOLUS` is off (stage S3a) | the two buttons become `Insulin` → `Element(INSULIN)` and `Calculator` → `Element(BOLUS_WIZARD)`, the stock dialogs unchanged | stock |
| Target → tile | `QuickLaunchAction.TempTargetPreset(id)` with the owner's AAPS presets | master OkCancel |
| Target → Custom… / chip `×` | `Element(TEMP_TARGET_MANAGEMENT)` (activate or cancel) | master |
| Loop chip | `Element(RUNNING_MODE)`: suspend 1/2/3/10 h, disconnect 15′-3 h, mode | master. **2 taps:** chip → `1 h` |
| Banner action | the notification sheet, the Dash tab (`Element(PUMP)`), careportal, `Resume` via running mode | stock |
| Carbs (contextual, More) | `Element(CARBS)`. The stock dialog ticks the Hypo TT below 4,0 itself. | master |
| Stop | the existing cancel (`cancelAllBoluses`), the same as the stock overlay | none (stopping is safe) |
| Full AAPS | shows the stock `OverviewScreen` in the same slot | none |

**Insulin confirm sheet (6a)** is a medium detent of about 416 dp, so the curve end stays visible. It has:

- the title verb `Deliver 1,00 U?`;
- the decision lines: glucose with arrow and age, `IOB now → after` (≈, display only), last bolus with time ago, carbs on board;
- the master's confirmation line(s) verbatim, followed by the SMB pause note;
- `Cancel` and `Deliver 1,00 U` (the specific verb, never "OK").

While the sheet is open, the curve shows a dashed ghost drop at now. Expiry follows `WidgetBolusFlow` (60 s, and refused if anything changed). When it expires, the sheet does not dismiss itself: the verb turns into `Check again`, which prepares the bolus again. If the owner enables AAPS's existing bolus protection (fingerprint or PIN), it runs before `Deliver`.

## 6. Hidden controls: gestures, each with a visible tap path

| Gesture | Result | Visible tap alternative |
|---|---|---|
| Tap the value bubble | detail card: delta 5/15 min, eventual BG, ISF + AutoISF factor, sensitivity, basal, IOB bolus/basal, profile (8c) | the bubble is visible |
| Tap the curve | 3 h ↔ 12 h (night view) | the same tap; also 9b |
| Press and hold or drag on the curve | scrub: value and time at the finger | (accelerator) |
| Rotate to landscape | the full AAPS graph with all predictions | Full AAPS |
| Tap IOB in the strip | IOB detail (bolus/basal, last boluses) | the strip is visible |
| Tap a rail chip | its sheet: TT (cancel, change, source), scene (end), basal → loop detail, pod → Dash tab | the chip is visible |
| Swipe up on the dock or tap the grabber | **More sheet** (8a) | grabber (a11y label "More") |
| Long-press an insulin button | Calculator | More → Calculator |
| Long-press Target | Custom target | Target → Custom… |
| Back in Full AAPS | back to Simple home | `‹ Simple home` pill |

**More sheet**, most frequent first:

- Actions: Calculator, Carbs, Insulin… (the full dialog, including record-only for a pen), Target…, Scenes (without Bathing for the IP28 pod), Profile, BG check, Note.
- Devices: Pod (ends Mo 18:40 · 50+ U), Sensor (days left), Loop.
- Today: in range, TDD, average.
- Full AAPS and Simple home settings.

There is only one disclosure level. Everything else lives in Full AAPS.

## 7. Motion and haptics

- Calm by default. When a reading arrives the curve moves 1,6 dp left, the number cross-fades in 150 ms (no count-up), and nothing pulses.
- Sheets open in 300 ms (M3 emphasized decelerate) with one sheet at a time. With Remove animations they fade instead.
- Only two things move without a touch: the urgent-low block and a red banner, which breathe slowly (2 s, opacity 100 → 85 %). This stops with Remove animations.
- Haptics are used only on touch: a light tick on button press, `CONFIRM` on Deliver, a strong one on Stop, and `REJECT` on a locked button, which also flashes the lock reason for 600 ms.
- No new sounds or vibrations. The alarms remain those of AAPS, Juggluco and the watch.

## 8. Deliberately left out, and why

| Left out | Why |
|---|---|
| Four prediction lines, IOB/COB/deviation graphs, basal graph | One curve with one fan answers "where is it going". The rest is expert detail, available in landscape and Full AAPS. |
| TBR % and the basal line | Shown only when the basal deviates (the owner's widget rule) |
| ISF, autosens, AutoISF factors, eventual BG | One tap on the value (8c) |
| Profile name at 100 % | Shown only when modified or when a scene runs (Q4) |
| Clock | The status bar has one (the owner's widget decision) |
| TIR, TDD, HbA1c on the screen | The widget shows them. Today card in More. |
| A visible pause or suspend button | The owner rejected it on 17 Oct. Suspend takes 2 taps through the loop chip. |
| Treatment history, settings, automations, objectives, pod activation | Full AAPS only |
| Any new alarm or sound | Alarm fatigue is the top reason people stop using this technology. AAPS alarms are only presented better. |

## 9. Build ladder (simple to hard)

1. **S0, read-only** (`00`): row 1, curve, bubble, strip, and a `Full AAPS` button in the dock. Zero action paths. Validates the glance.
2. **S1, states:** banners, rail chips, stale and no-data handling, urgent low, the loop chip opening `RUNNING_MODE`, and the Stop row.
3. **S2, Target:** the preset sheet and running TT, with cancel through the stock confirm.
4. **S3a, Insulin via stock dialogs:** `Insulin` and `Calculator` buttons. **S3b:** the fixed `0,5 / 1,0 U` buttons through `WidgetBolusFlow`, only after the same supervised device test that the widget quick bolus needs.
5. **S4, More sheet and gesture accelerators.**
6. **S5, polish:** landscape full graph, night dimming and keep-screen-on, an optional Live Update chip for a running bolus or TT.

## 10. Implementation notes

- Thin hook (research option A): a kusi host around the `overview` slot in `ComposeMainActivity`. When the setting is off it renders the stock overview unchanged. The kusi key is `kusi_simple_home_enabled`, default false. The setting is named **"Simple home"** and never reads or writes the AAPS `simple_mode` setting (9b says so in words).
- The host must re-host what the stock overview hosts: the authorization-failed dialog with `finish()`, the URGENT/IMPORTANT notification sheet (it auto-opens, but its height stops below row 1 and the banner), the SMB activity with Stop, and the scene/automation confirmation.
- Pass in the activity's existing view models (`GraphViewModel.bgInfoState`, `ChipsViewModel`, `MainViewModel.uiState`, `StatusViewModel`, `BolusProgressData`, `NotificationManager`). Never compose both screens at once.
- Thresholds come from the shared kusi logic (`WidgetLogic`): stale at 12′, no data at 30′, low 3,9, urgent low at a literal 54 mg/dL or falling fast below 3,9, HIGH word above 250 mg/dL, COB from 5 g, decimal comma via `WidgetLogic.decimal`. The loop-late value is open (Q10). The mockups show amber at 19′.

## 11. Open questions for the owner (design-relevant)

- **Q2:** two fixed buttons (0,5 / 1,0 U, as mocked) or one `Insulin` plus one `Calculator`? S3a uses the latter until the device test.
- **Q5:** keep the prediction fan (on in the mocks; it can be switched off in 9b)?
- **Q6:** SMB dots in the marker lane: keep them, or make them invisible?
- **Q10:** loop amber from 7′ (watch) or 15′ (lock widget), one value for all surfaces.
- **Q13:** English words (`LOW`, `NO DATA`) or the watch's German (`TIEF`, `Keine Daten`)?
- **Q9:** bolus protection by fingerprint for the times the partner holds the phone?
