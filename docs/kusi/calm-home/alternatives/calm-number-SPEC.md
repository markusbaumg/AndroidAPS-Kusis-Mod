# Calm home: design spec (team member "calm-number")

An optional start screen for the kusi AAPS 4 build, off by default. In the spirit of iOS Weather and Health:
one large neutral glucose number, a quiet status capsule, one curve, two pill buttons and a lot of empty
space. It is a **different view over the same AAPS logic**. There is no new dosing logic, no new alarm and no
status computed separately. Every action ends in an existing AAPS path with its own checks and confirmation.

Mockups (synthetic values, 384 x 832 dp, S24 at 2.8125x): `png/<screen>_dark.png` and `png/<screen>_light.png`.
Contact sheets: `png/sheet_states_*.png`, `png/sheet_flows_*.png`, colour-vision check `png/sheet_colourblind.png`.
Source: `src/build.py` (generator), `src/render.sh` (headless Chrome). Each `NN_*.html` is self-contained;
append `?light`, `?dark`, `?gray`, `?deut` or `?prot`.

## 1. Name and switch

- **Name: "Calm home"**, not "Simple home" or "Simple mode". Stock AAPS already has *Simple mode*
  (`simple_mode`, default on, changes max IOB).
  The new screen never reads or writes that key.
- Setting: own kusi `BooleanPreferenceKey` `kusi_calm_home` (default **off**) in a small kusi plugin. When it
  is off, AAPS behaves exactly as stock. When it is on, AAPS opens on Calm home, and "Full AAPS" swaps to the
  untouched stock overview in place (screen 9).

## 2. Build ladder, simple to hard

| Stage | Adds | Screens | Risk |
|---|---|---|---|
| S0 | Read-only: capsule, hero, curve, IOB/last bolus, banners, "Full AAPS", setting | 1, 2, 3*, 4, 5, 5b, 9 | none |
| S1 | Loop sheet over the existing running-mode actions (2-tap suspend) | 5c | low, existing actions plus confirm |
| S2 | Target: presets plus custom and end, through the existing TT path | 7a to 7c | low |
| S3 | Insulin: amounts, confirm, Stop, carbs action when low | 3, 6a to 6c | **highest**: needs a dosing review and the same supervised device test as the widget quick bolus (`KUSI_QUICK_BOLUS`) |
| S4 | More sheet, accelerators, landscape full graph | 8 | low |

\* In S0 the pills are absent. The Carbs action appears with S3.

## 3. Layout (portrait, 384 dp wide, gutter 20 dp)

Following One UI, top to bottom: information to look at sits high, controls sit low in thumb reach.

| Zone | Height | Content |
|---|---|---|
| Status capsule + Full AAPS | 56 | Three segments with **separate tap targets, 40 dp tall with a 48 dp hit area**: loop (glyph + loop age), pod (glyph + age, as the AAPS status light shows it), sensor (glyph + age). While a temporary loop mode runs (suspended, disconnected), the loop segment shows the **time left** with the mode glyph, as the AAPS running-mode chip does. Words never go into the capsule; they go into the banner, so the capsule keeps its width. Right side: "Full AAPS ⤢". |
| Banner (contextual) | 0 to ~110 | At most one banner, highest priority first (section 6). Pushes the hero down and shrinks the curve. It never covers the buttons. |
| Hero | flexible space above, ~180 | Number 124 dp, trend arrow 50 dp, word pill (HIGH / LOW / URGENT LOW), one meta line `mmol/L · ±delta · age`. |
| Adjustment chips | 0 or 48 | Only while true: target running (with ×), basal deviating (0 or high, U/h only, widget rule), profile % or scene. |
| Curve | 150 to 236 | 3 h, fixed axis 2,4 to 12 mmol/L (16 only when data exceeds 11). Target band 3,9 to 10. One muted prediction cone of 20 min. Manual bolus and carbs marks only (no SMB marks, Q6). "now" line. TT drawn as a purple line from its start. |
| Facts | 52 | IOB (always), Last bolus (amount · age), COB (only when 5 g or more). These sit directly above the buttons they inform. |
| Action row (contextual) | 0 or 68 | Running bolus with progress and a large **Stop**, or "Treat the low now · Log carbs". It always sits *above* the pills and never takes a pill's place. |
| Pills | 60 | Insulin and Target, equal width. A locked pill stays in place, drawn dashed, with a lock and its reason. |
| More handle | 46 | Chevron plus "More". It sits above the system gesture zone (a bottom-edge swipe is Android's Home gesture). |

## 4. Type scale (production: Roboto Flex / the app's M3 type; mockups render in the system font)

| Role | Size / weight | Notes |
|---|---|---|
| Hero value | 124 / 400, tracking −4 | Regular, not thin: glanceable surfaces call for medium weight or heavier (Apple HIG). Proportional digits. |
| Sheet amount | 44 / 600 | Confirm step. |
| Tile amount | 26 / 600 | Insulin sheet. |
| Fact value | 20 / 600 tabular | Unit 14 / 500 secondary. |
| Pill label | 17 / 650 | Sub-line 12.5 / 500. |
| Body / banner title | 15 to 15.5 / 500 to 700 | |
| Meta, captions | 15 / 400 secondary; 12.5 / 500 tertiary | |
| Axis | 11 / 400 tabular | Hour labels "12:00" and the band edges "10", "3,9". |

Numbers use a **decimal comma** (reuse `WidgetLogic.decimal`), 24 h time, minutes as `′`, German weekday
abbreviations ("So 08:32"). Labels are English, as in the app.

## 5. Colour

Tokens follow the watch and widget family, so a state looks the same on wrist, lock screen and phone.

| Token | Dark (OLED black) | Light (#F3F4F6) | Use |
|---|---|---|---|
| text / text2 / text3 | #F2F4F8 / #A9B1BF / #848C9B | #0D1015 / #4A5260 / #626A78 | text3 is still 4.9:1 or better |
| in range | #3DDC97 | #0B8F5A | **arrow, curve and loop glyph only**; the number stays neutral |
| high | #FFB547 | #A85A00 | number, arrow, curve above 10 |
| low | #FF5A6E | #C8102E | number, arrow, curve below 3,9, low tile |
| insulin | #5AC8FA | #0069A8 | drop icon, bolus marks, Deliver |
| target | #B79CFF | #6A3FC8 | target icon, chips, TT line, Start target |

- In range the number is **neutral** (Dexcom, Loop). Calm days look calm; there is no green flood. A soft radial
  glow of about 10 % behind the number takes the state colour (the "Luft" idea, CamAPS whole-screen colour, very low key).
- Measured contrast: all text pairs 4.9:1 or better in both themes. Light-theme green is 3.75:1 and is used only
  for graphics (3:1 needed). White on the light red pill: 5.9:1. Dark text on the dark red pill: 6.6:1.
- **Colour-blind safety, tested** (`?gray`, `?deut`, `?prot`, see `png/sheet_colourblind.png`). Under
  deuteranopia, high amber and low red both turn olive, so each state has a second, non-colour cue:

| State | Cue besides colour |
|---|---|
| High | word pill **HIGH**, up arrow, curve above the band |
| Low / urgent low | **framed tile** around the number (shape), word **LOW / URGENT LOW**, down arrow(s), insulin pill locked, "Treat the low now" row |
| Stale | number **struck through** (as on the watch faces), hatched gap on the curve, grey dot, words "No glucose for N min" |
| Loop state | glyph **shape**: ring arrow = running, ring with pause = suspended, ring with × = disabled, plug = disconnected (AAPS glyph semantics); age in minutes as text |
| Alarm | filled banner with a triangle glyph and words |

## 6. States, thresholds and banners

One rule set for all surfaces, taken from the existing kusi logic and never redefined here:
`WidgetLogic.freshness` (stale from 12 min, no data from 30 min), low 3,9, urgent low as the literal 54 mg/dL,
very high 250 mg/dL (word HIGH), COB from 5 g, basal chip only at 0 or high. Loop age uses one rule for every
surface, which the owner picks (Q10). The mockups use the watch rule (amber from 7′, red from 15′).

Banner levels (one at a time, highest first):

1. **Alarm, filled red** (screen 5): any URGENT AAPS notification (pod fault, occlusion, pump unreachable,
   readings missed, loop not running, bolus failed…). Its action opens the matching AAPS place (Dash tab,
   notifications). It cannot be dismissed here; it is acknowledged in AAPS. Several at once show "+2 more".
2. **Safety, red tint** (screen 4): stale or missing glucose, loop age at or above the red threshold. It clears by itself.
3. **Attention, amber tint**: loop late (amber), pod or sensor near its end, pump not reached before AAPS escalates.
4. **Chosen state, calm surface** (screen 5b): suspended or disconnected by the user (with end time and Resume),
   open-loop suggestion waiting, DST suspension ("resumes 05:12", no Resume).
   Lows are not a banner: the hero itself is the alarm surface, plus the Treat row.

Always visible, whatever the design does: glucose with age, the loop state, IOB, the last bolus, a running bolus
with Stop, a running target or scene with its end time, the banner and "Full AAPS".

## 7. Actions (each ends in an existing AAPS path)

| Control | Taps | Path (from the internal research) | Confirm |
|---|---|---|---|
| **Insulin** pill → amount tile (0,5 / 1,0 / 1,5 U, same amounts as the widget and watch) → **Deliver 0,50 U** | 3 | Same `BatchExecutor.prepare → commit` spine as the stock Insulin dialog (`WidgetBolusFlow` reuse). The confirm sheet shows the master's own lines plus glucose with age, IOB now → after, last bolus, and "lowers ≈ 1,2" (display only). | yes, plus BOLUS protection (PIN or fingerprint) if enabled (Q9). The confirm is refused when the amount or the newest bolus changed (existing 60 s rule). |
| Insulin sheet → Calculator / Other amount | 2 | `Element(BOLUS_WIZARD)` / `Element(INSULIN)` unchanged | stock |
| Stop (running bolus) | 1 | existing cancel (`cancelAllBoluses`); the root BolusProgressOverlay still shows first | no (Stop is safe) |
| **Target** pill → preset → **Start target** | 3 | `QuickLaunchAction.TempTargetPreset(id)` → master confirm. "Custom target" → `Element(TEMP_TARGET_MANAGEMENT)` | yes |
| End target: × on the chip, or Target → End | 2 | TT management cancel | yes |
| **Loop** segment → duration (Suspend 1/2/3/10 h, Disconnect 15′ to 3 h) | **2** | Phase 1: opens the stock `Element(RUNNING_MODE)` screen. Phase 2: this sheet, listing only `Loop.allowedNextModes()` and calling the same running-mode actions | yes |
| Log carbs (low only) | 1 | `Element(CARBS)`; the stock dialog ticks the Hypo TT itself below 4,0 | stock |
| Banner action | 1 | the exact place that fixes it (Dash tab, notifications sheet, running mode) | — |

Insulin locks, first match wins, worded on the locked pill: AAPS starting · No working pod · Loop suspended ·
Bolus running · No recent glucose · Low · Bolus < 60 s ago · Locked after time change until 05:12. When the lock
is about *data* (stale, no glucose), More → Insulin (the full stock dialog with its own checks) stays reachable,
exactly as on the stock overview. When it is about the *pump*, this screen offers no insulin path.

## 8. Hidden controls (one level only, all also reachable in Full AAPS)

**More sheet** (screen 8; tap "More" or swipe up from the button area). At its top is the same context strip
that every sheet carries (glucose with arrow and age, IOB, COB or last bolus), so a decision never loses its inputs.
- Grid, most frequent first: Calculator, Carbs, Insulin (full dialog: other amounts, record only for a pen), Scenes
  (Bathing hidden: it disconnects the pump, which is wrong for an IP28 pod), Profile (%), BG check, Sensor (insert note), Note.
- Today: time in range 24 h with a bar, average, insulin today.
- Devices: loop mode and last run, pod age, end time and reservoir, sensor age and days left, profile and %.

**Accelerators** (each one also has a visible tap path):

| Gesture | Does | Visible path |
|---|---|---|
| Tap the curve or "3 h" | 3 h ↔ 12 h (night view) | the "3 h" chip |
| Press and hold the curve | scrub the value at a time | none needed (detail only) |
| Tap the number | detail: delta, 15/40 min average delta, ISF (AutoISF), eventual BG | More → Devices |
| Tap IOB / COB | stock IOB/COB detail (bolus vs basal) | More |
| Swipe up on the pill area | More | "More" handle |
| Long-press Insulin | Calculator | Insulin sheet → Calculator |
| Rotate to landscape | full stock graph with predictions | Full AAPS |
| Pull down | refresh the view only (it never forces a loop run) | none needed |

## 9. Motion and haptics

- Calm by default. A new reading cross-fades the number (150 ms, no counting animation). The curve extends by one
  point without re-animating. Nothing pulses, nothing blinks, and there are no timers that dismiss things on their
  own (the 60 s confirm validity is shown, not counted down).
- Sheets: standard spring, medium detent for Insulin, Target and Loop, so the number stays visible above them. The
  large detent is used only for More. With Reduce Motion, sheets fade instead.
- A banner appears with a 200 ms slide from under the capsule and **one** haptic tick. It adds no sound:
  alarms stay with AAPS, Juggluco and the watch.
- Haptics: light tick on pill press; **confirm-type haptic on Deliver / Start target / Suspend**; heavy tick when a
  locked pill is pressed, which also shows the reason in a toast.
- Stop on a running bolus responds on touch-down.

## 10. Empty and error states

| Situation | Screen shows |
|---|---|
| AAPS starting / after reboot | last known values with their true age, capsule grey, pills locked "AAPS starting…" |
| No glucose 12 to 29 min | screen 4: struck-through value, red-tint banner, "No recent glucose" lock |
| No glucose 30 min or more, sensor warm-up | value replaced by "– –", "No data since 14:12"; sensor segment red; More → Sensor |
| No active pod (pod change) | pod segment "No pod", pills locked "No working pod", banner action "Pod" → Dash tab |
| Pump not reached (short) | amber pod segment with minutes; becomes a red alarm when AAPS raises it |
| Loop disabled / open loop waiting | calm banner with the AAPS words and "Open" → stock place |
| DST suspension (Dash build) | calm banner "Loop paused after clock change, resumes 05:12", no Resume |
| Phone as follower / client role | pills hidden, "Full AAPS" kept, banner "Viewing only" (respects `masterOrPairedClient`) |

## 11. Deliberately left out (and why)

- **Clock**: the status bar has one (the owner said the same for the widget).
- **Profile name, target and ISF when they are the usual ones**: they only matter when unusual. Profile % or a
  scene appears as a chip. Everything is under More → Devices (Q4, Q11).
- **SMB marks, basal graph, the four prediction lines, IOB/COB/deviation graphs**: these are for analysis, not a
  glance. One muted 20 min cone answers "where is it going" (Q5).
- **TIR, TDD and HbA1c on the main screen**: the home widget already shows them; here they are in More → Today.
- **A pause pill**: the owner rejected it on the watch. Suspend lives behind the loop segment (2 taps).
- **Delta as a hero element**: the arrow carries it; the delta is quiet in the meta line.
- **New alarms, sounds or notification channels**: this is a view, not an alarm system.
- **Fixed-amount one-tap bolus**: every insulin path has a visible confirm step.

## 12. Way back

- "Full AAPS ⤢" sits top right in every state, including alarms, and is never covered by an automatic sheet.
- The stock overview then shows unchanged, with one added floating pill "‹ Calm home" (bottom left, above the
  stock bottom navigation). System Back also returns. The screen remembers neither choice across restarts unless
  the owner wants that (open question).
- The kusi host must keep hosting what the stock overview hosts: the authorisation-failed dialog, auto-opening the
  notification sheet for URGENT items, the SMB activity Stop, and the action confirmation for scenes.

## 13. Open questions for the owner (short list)

1. Insulin sheet: amounts 0,5 / 1,0 / 1,5 as on the watch, or the widget's two?
2. Prediction cone on or off?
3. Loop age: amber from 7′ / red from 15′ (watch), or 15′ / 30′ (lock widget)? One rule for all surfaces.
4. Fingerprint for every Calm home bolus (partner holds the phone)?
5. Keep "Treat the low now · Fast carbs · recheck in 15′" or show just "Log carbs"?
6. Should the start screen remember "Full AAPS" across restarts?
