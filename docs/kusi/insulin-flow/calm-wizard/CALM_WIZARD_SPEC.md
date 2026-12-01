# Calm wizard: final spec and build plan

Status: **design spec, 1 Dec 2026, with a render-only prototype.** The base is build 1611, which is
`feature/kusi/4.0.0` at `0ed8bc02c5` (`/Users/markus/dev/autoisf4-wt/r16-public`). The prototype is on the branch
`kusi/4.0.0-calm-wizard`. It contains the winner and both alternatives as composables in `kusi/calmhome`
(`ui/wizard/`, `model/wizard/`) and their render, gesture and rule tests. **Nothing in the app opens it.** The
shipped app behaves exactly as 1611: no core file changed, and no flow, controller, backend or dosing path calls the
new code.

What this covers: a new, calm entry front for the Calm home Insulin sheet. The user enters **either carbs or insulin**,
with chips and a detented value bar instead of a keypad. Everything else the stock bolus wizard shows becomes either a
quiet hint or one "Details" peek.

It is additive:
- the new code lives in `kusi/calmhome`;
- no core file changes;
- no dosing math, limit, path, confirm or hold changes;
- the stock AAPS wizard stays untouched and reachable from Full AAPS, from Details ("Ganzer AAPS-Rechner ›") and through the setting "Insulin opens = Calculator".

Insulin is dosed from this code. Before it goes on the phone it needs dosing review **R10** (§20) and **the owner's go**, then an install at a quiet moment, with phone and watch as a matched pair.

> Every panel result in this document comes from **simulated personas (AI), not real people; not a clinical or usability study**.
> The scores are a structured design critique, not evidence.

> **Where this text comes from.** §0 to §2 and the first rows of the table in §3 are the synthesis as it reached the
> prototype pass. That text was **cut off in the middle of §3** (in the Band row of the grafts table, at "the pip row
> as a m…"). The end of that row and everything after it, from the rest of §3 to §22, was **written in the prototype
> pass on 1 Dec 2026**. It draws on §0 to §2, the panels' must-fixes and the code as built. No panel has seen it, so it
> needs the owner's review, and the render re-panel (gate G2, §19) checks it.

## Contents

0. [The decision in one paragraph](#0-the-decision-in-one-paragraph)
1. [The brief](#1-the-brief)
2. [How it was chosen: four designs, three panels](#2-how-it-was-chosen-four-designs-three-panels)
3. [The final design: "Zwei Schritte" plus grafts](#3-the-final-design-zwei-schritte-plus-grafts)
4. [Invariants](#4-invariants)
5. [Flow map](#5-flow-map)
6. [Layout and dp](#6-layout-and-dp)
7. [Palette and type tokens](#7-palette-and-type-tokens)
8. [The value bar ("Wertleiste")](#8-the-value-bar-wertleiste)
9. [Chips](#9-chips)
10. [Hero, reasons and simple hints](#10-hero-reasons-and-simple-hints)
11. [Every state](#11-every-state)
12. [Haptics](#12-haptics)
13. [Accessibility](#13-accessibility)
14. [Limits](#14-limits)
15. [Must-fix traceability](#15-must-fix-traceability)
16. [Where it opens](#16-where-it-opens)
17. [Implementation plan](#17-implementation-plan)
18. [Tests](#18-tests)
19. [Renders](#19-renders)
20. [Dosing review R10](#20-dosing-review-r10)
21. [Two alternatives for the owner](#21-two-alternatives-for-the-owner)
22. [Open points for the owner](#22-open-points-for-the-owner)

## 0. The decision in one paragraph

The winner is **"Zwei Schritte, eine Reihe"** (two steps, one row), with grafts from the other three designs.

1. **Step 1** asks one question with two equal tiles: **Kohlenhydrate (g)** or **Insulin (IE)**. One quiet line above them gives AAPS's answer with no carbs. When that answer is a correction, the line is the one-tap path to "Korrektur 1,25 IE prüfen".
2. **Step 2** has no keypad:
   - a **row of chips** sets a common value in one tap (15/30/45/60 g, or 0,50/1,00 IE);
   - a **value bar** with − and + ends fine-tunes it. It is relative, has fixed gearing, a haptic detent per step, no momentum, no tap-to-jump, and a wall with words at the limit;
   - "genau ✎" opens the existing Calm keypad for exact values.
3. **The biggest number on the sheet is always insulin**, in blue with the drop and "IE":
   - in carbs mode it is AAPS's live answer, with at most two reasons;
   - in insulin mode it is your own amount.

   Grams are neutral ink with the fork, never hero size.
4. **Everything else** is either one quiet line, one amber line or the Details peek. That covers BG, trend, IOB, COB, TT, percentage, correction, carb time and type, profile and notes.
5. **Giving does not change:** "… prüfen", then AAPS's prepare, then the S6 confirm with AAPS's lines, then the 0,8 s lockout and the ~1 s hold. Choosing a number never gives anything.

## 1. The brief

The owner's words (1 Dec 2026):
1. "No more UX work when entering carbs. I don't want to press numbers, but have a slider or something similar that I can use to increase the value. Some modern UX design, maybe a row, maybe a turn wheel, maybe a slider, where I can either put the amount of carbs or put the amount of insulin that I want. Please spawn a whole team of UX designers that review this."
2. "The full bolus wizard screen needs to be way calmer. Calm it down, make different designs, and review it. Full review: UX panels for Sim[ulated personas]. And either it's carbs or insulin that you enter. Everything else should just be simple ideas."

**Context:**
- Phone: Galaxy S24. Renders are 384 dp wide (the phone's default zoom); the layout also holds at 412 dp.
- UI: German ("IE", decimal comma), dark, light and night palettes.
- Use: one hand, sometimes while eating or walking.
- Quasi-FCL user: usually no carbs, sometimes a manual bolus of about 1 IE.

**Hard rules this spec is held to:**
- Choosing a number never gives insulin. Giving stays the existing confirm plus hold.
- No fling to max and no 10x errors: "0,50" and "5,00" look different.
- The value is always clear, with haptic detents and a precise fallback.
- TalkBack, large font and a wet finger all work.
- Max bolus and the hard limits are visible and enforced.
- Carbs and insulin cannot be mistaken for each other.
- The low rule holds: a red warning, never a lock.
- Nothing in dosing math changes.
- The calculator's result and its main reasons stay visible before confirm.

## 2. How it was chosen: four designs, three panels

> **simulated personas (AI), not real people; not a clinical or usability study**

The full panel record, with the render pre-check of this prototype, is in [`PERSONA_RESULTS.md`](PERSONA_RESULTS.md).

### 2.1 The four concepts (1 Dec 2026, read-only on build 1611)

| Concept | Control | One line |
|---|---|---|
| **Das Band** (ruler) | horizontal tape with a fixed needle, 8 dp detents | "the big number is always insulin"; integer index; settle gate; pip row |
| **Drehrad** (wheel) | thumb dial, 6° per detent, relative, no inertia | the calmest single object, 8 targets, a gauge arc with amber near max |
| **Regler** (slider) | rail with non-linear absolute stops, ± nudges | one screen, opens on carbs, a per-mode re-skin of the whole control |
| **Zwei Schritte** (steps) | S0 mode tiles, then a chip row and a relative value bar | one question at a time; Back discards the value |

All four design texts and all three panel texts reached the synthesis cut off part-way. Rules that sat in the missing parts were written new in this spec (mainly §8, the bar's full gesture rules). They were not seen by any panel, so they are checked again in the render re-panel (§19, gate G2).

### 2.2 Panel 1: experienced users (6 simulated personas, AI)

The personas:
- P1: AutoISF looper, quasi-FCL
- P2: endocrinology nurse
- P3: parent of a T1D teen
- P4: low-vision user (TalkBack, font 1,3)
- P5: walking, one-handed, wet finger
- P6: human-factors engineer

Estimated time from open to "… prüfen", seated:

| Design | Snack 15 g | Meal 45 g | Correction 1,5 IE |
|---|---|---|---|
| Band | ~3 s | ~5 s | ~5 s |
| Drehrad | ~3,5 s | ~7 s | ~6 s |
| Regler | ~2,5 s | ~3 s | ~3,5 s |
| Zwei Schritte | ~2,5 s | ~2,5 s | ~2,5 s |

Scores (calm / confidence / speed, 1–10):
- **Band:** average 6,5 / 7,0 / 5,5.
- **Drehrad:** average 7,7 / 5,3 / 3,3.
- **Regler:** only P1 survived the hand-over (8 / 7 / 8, wants "Öffnen mit: Insulin").
- **Zwei Schritte:** only the times above survived. The remaining scores were cut off and are not reconstructed here.

Main findings:
- **Band:**
  - the full-width drag fights the Android back-gesture edge;
  - the tape direction (drag left = more) sent first drags the wrong way;
  - 45 g and 1,5 IE need long drags;
  - dense ticks look "like a measuring tool, not a calm screen";
  - at 8 dp detents the haptics blur;
  - P4 falls back to 45 taps of +.
- **Drehrad:**
  - the slowest design;
  - circular drags are impossible with TalkBack explore-by-touch;
  - the thumb arc is off-centre for one hand;
  - in KH mode the grams (44 sp) outrank AAPS's IE answer (40 sp);
  - good: the gauge with amber from NEAR_MAX_FRACTION, and clockwise = more.
- **Regler:**
  - the 20 dp insulin stops slip to 1,25 or 1,75;
  - 47 g needs nudges;
  - liked as "a volume slider".

### 2.3 Panel 2: newcomers (6 simulated personas, AI)

The personas:
- P1: newly diagnosed
- P2: teen, 16
- P3: 70 years old, with tremor, font 1,3
- P4: mostly-FCL user, like the owner
- P5: German only, reads labels literally
- P6: sceptic of automation

The tasks:
- T1: give exactly 1,00 IE of your own.
- T2: 45 g, read the answer, change to 42 g.
- T3: low 3,9 ↘, record 15 g, give no insulin.

Outcome ✓ = done without a slip, ~ = done after a slip. Ratings 1–5.

| Design | ✓ / ~ | Ruhe | Einfach | Vertrauen | Mean |
|---|---|---|---|---|---|
| Band | 13 / 5 | 4,0 | 3,3 | 3,5 | 3,6 |
| Drehrad | 14 / 4 | 3,3 | 2,8 | 3,5 | 3,2 |
| Regler | 16 / 2 | 4,5 | 4,2 | 3,7 | 4,1 |
| **Zwei Schritte** | **17 / 1** | **4,7** | **4,0** | **4,5** | **4,4** |

First choices:
- Zwei Schritte: P1, P3, P5, P6;
- Regler: P2 and P4 (the owner-like user, who dislikes "an extra screen on every bolus").

Nobody chose Band or Drehrad first.

Interactions to "prüfen":

| Task | Band | Drehrad | Regler | Zwei Schritte | 1611 today |
|---|---|---|---|---|---|
| T1 (1,00 IE) | 3 | 3 | 3 | 3 | 1 (the 1,0 pill) |
| T2 (45 → 42 g) | ~7 | ~7–8 | ~5 | ~4 | – |
| T3 (15 g, low) | 2 | 2–3 | 2 | 3 | – |

Notable remarks:
- Zwei Schritte: "one question at a time"; "AAPS jetzt, ohne KH" already answers "do I need insulin?"; full words on the tiles (P5); P3 prefers the 56 dp chips over the bar.
- Regler: tap-to-jump distrusted; "halfway is 2 IE, not 3: the scale misleads" (P6).
- Band: lift-off moved 1,00 to 1,05; a resting finger made the ticks chatter (P3).

### 2.4 Safety and human-factors judge (simulated persona, AI)

Scores, now and after each design's own must-fixes:

| Design | Now | After its must-fixes |
|---|---|---|
| Zwei Schritte | 7 | **9** |
| Band | 7 | 8,5 |
| Regler | 5 | 7 |
| Drehrad | 5 | 6,5 |

Cross-cutting must-fixes X1–X12 (each is traced in §15):
- X1: preset insulin chips keep Quick semantics.
- X2: a correction never becomes a fixed amount.
- X3: lift-off rule.
- X4: no accelerating auto-repeat.
- X5: Review only on a settled value.
- X6: the max-carbs wall never reads as "covered".
- X7: the mode at opening, reset on switch.
- X8: TalkBack and large font.
- X9: sheet-dismiss conflict.
- X10: today's features stay reachable.
- X11: the anti-stacking fact stays on the main screen.
- X12: haptics are never the only cue.

Band-specific: R1 no momentum in either mode, R2 12 dp insulin detents, R3 a sub-1 IE pip.

### 2.5 Verdict

- **Zwei Schritte** wins on confidence, newcomer success, speed for a meal and safety after fixes. Its weak points are the extra step for the quasi-FCL owner and the bar under tremor. Both are answered in this spec:
  - the long press opens the carbs step directly (§16);
  - the S0 correction row is a one-tap calculator path;
  - chips first, hysteresis, ± ends.

  Variant B (§21) removes the extra step entirely if the owner prefers.
- **Regler** is kept as the basis of Variant B (one sheet, tabs). Its absolute non-linear scale and tap-to-jump are dropped.
- **Band** is kept as Variant C (the "modern ruler"), with R1–R3 fixed.
- **Drehrad** is not offered. It was the slowest design, could not be used with TalkBack and was worst one-handed while walking. Its best ideas are grafted in: the near-max amber magnitude cue, fixed gearing with no inertia, and the "Warum ›" link.

## 3. The final design: "Zwei Schritte" plus grafts

| From | Grafted into the final design |
|---|---|
| Zwei Schritte | S0 with two tiles and no pre-selection; chip row plus relative value bar; Back discards the value; insulin is always the hero; the hero dims to "rechnet …" until the value has settled; the correction never sits in carbs-mode chips |
| Band | integer state (no float drift); settle gate (I5); reset on mode change (I6); walls with a bump and words; the answer always above the control; a fixed collapse order; direction lock against the sheet; ≥ 24 dp between the control and the primary; the pip row as a m… *(the synthesis is cut off here; completed in the prototype pass:)* magnitude cue under an insulin amount (R3); 12 dp detents in both modes (R2); no momentum (R1) |
| Regler | the − and + ends as one-step nudges; one sheet with tabs (Variant B) and the setting "Öffnen mit"; the gauge line as a plain linear "volume" cue. Dropped: the absolute non-linear scale and tap-to-jump |
| Drehrad | amber from `NEAR_MAX_FRACTION` (0,8 of the max bolus, the watch's NEAR MAX) on the pips and the gauge; fixed gearing with no inertia; "Warum ›" next to the reasons |

### 3.1 Step 1 (S0): one question

```
┌──────────────────────────────────────────┐
│ Insulin                Noch nichts abgegeben │
│ [red low card, only in a low]              │
│ AAPS jetzt, ohne KH: kein Insulin nötig    │   or a card: "Korrektur 1,25 IE prüfen ›"
│ Was gibst du ein?                          │
│ ┌────────────────┐ ┌────────────────┐      │
│ │      (G)       │ │      (T)       │      │   two equal tiles, 148 dp, no pre-selection
│ │ Kohlenhydrate  │ │    Insulin     │      │
│ │   in Gramm     │ │     in IE      │      │
│ │ AAPS rechnet   │ │ deine eigene   │      │
│ │  das Insulin   │ │     Menge      │      │
│ └────────────────┘ └────────────────┘      │
│ 7,4 ↗  1,25 IE aktiv · Bolus 1,00 IE vor 42 Min. │   the facts line (X11)
│ [Pen-Dosis erfassen]  [Ganzer AAPS-Rechner ›] │
│ [            Abbrechen             ]       │
└──────────────────────────────────────────┘
```

(G) and (T) stand for the fork and drop icons the sheet draws.

- A tile tap is the step. S0 has no primary button.
- The AAPS line is the stock calculator's answer with 0 g, in words. When that answer is a correction, the line becomes a card with a chevron, "Korrektur 1,25 IE prüfen". It goes to the calculator with 0 g, the same path as today's S1 Review at 0 g, and never becomes a fixed amount (X2).
- Pen dose and the full stock calculator are one tap away (X10).

### 3.2 Step 2: one value

```
┌──────────────────────────────────────────┐
│ (G) Kohlenhydrate                          │
│ Noch nichts abgegeben                      │
│ AAPS schlägt vor                           │
│ (T) 4,00 IE                                │   the hero: always insulin, 56 sp, blue
│ +4,50 KH · −1,25 aktiv   Warum ›           │   at most two reasons
│ 7,4 ↗  1,25 IE aktiv · Bolus 1,00 IE vor 42 Min. │
│ (G) Du isst 45 g                           │   neutral ink, 30 sp
│ [−]  [ ‖|‖  ─────────────── ]  [+]         │   the value bar, 64 dp
│ 0 bis 48 g                                 │   or the wall words, one line
│ [15 g] [30 g] [✓ 45 g] [60 g über Max.]    │   chips, 56 dp
│ [Genau] [(G) Nur KH] [Details ›]           │
│                                            │   ≥ 24 dp
│ [Zurück]   [      4,00 IE prüfen      ]    │
└──────────────────────────────────────────┘
```

In insulin mode the same frame has these differences:
- the label "Deine Menge · fest, ohne Rechner";
- your own amount as the hero, with the pip row under it;
- "Rechner jetzt: …" under the hero, which keeps the calculator's answer visible;
- no grams row;
- the two quick-amount chips;
- the links Genau and Details.

## 4. Invariants

These hold in every state and every variant. The prototype's tests check the ones marked (T).

| # | Invariant |
|---|---|
| I1 | **Choosing never gives.** A chip, the bar, the ends, the keypad and a tile only change the number on the sheet. The only way on is "… prüfen", which hands today's intent to today's prepare, then S6 and the hold (§17). (T: the wizard only reports actions; nothing in it calls the flow) |
| I2 | **Insulin is the hero.** The biggest number is always insulin, in blue with the drop and "IE". Grams are 30 sp neutral ink with the fork. (T: the hero number is taller than the grams in every frame) |
| I3 | **One mode on screen.** A screen shows either carbs or insulin, never both as inputs. The control, the chips and the step say which. |
| I4 | **Integer state.** The value is `index × step` with an integer index from 0 to the limit. Nothing accumulates floats. (T) |
| I5 | **Settle gate.** The hero is final, and "… prüfen" turns on, only when the finger is up, the value has been still for 500 ms and (carbs) the calculator's answer is for exactly these grams. Until then the hero dims and says "rechnet …". (T) |
| I6 | **Reset on mode change.** A new mode starts from 0 g or 0 IE. Back to S0 discards the value. (T) |
| I7 | **Limits are walls.** The scale ends at max carbs and at the max bolus. Nothing above can be chosen, a wall has words, and AAPS's own constraints still apply at prepare (§14). (T) |
| I8 | **A low warns and never locks.** The red line is on top in a low. Every path stays open. (T) |
| I9 | **No new math.** The carbs answer is the stock calculator's (`WizardDialogUiState`). The wizard computes no dose. |
| I10 | **The answer sits above the control,** with ≥ 24 dp between the control block and the primary. (T: hero, control, chips and links are on screen in every frame) |
| I11 | **Never one cue alone.** Every state that matters has words. Colour, haptics and the gauge only add to them (X12). |

## 5. Flow map

```
Calm home
 ├─ tap Insulin ("Insulin opens = Sheet", the default) ─▶ S0 "Was gibst du ein?"
 │    ├─ AAPS line, correction ──▶ Calculator(0 g) ──▶ prepare ─▶ S6 Confirm ─▶ hold ─▶ S8 Sent
 │    ├─ Kohlenhydrate ─▶ carbs step ──"4,00 IE prüfen"──▶ Calculator(g) ─▶ prepare ─▶ S6 ─▶ hold
 │    │                      ├─ Nur KH ─▶ today's Carbs only (no insulin)
 │    │                      ├─ Genau ─▶ Calm keypad in place of the bar ─▶ "Zurück zur Leiste"
 │    │                      ├─ Warum › / Details › ─▶ Details peek ─▶ "Ganzer AAPS-Rechner ›"
 │    │                      └─ Zurück ─▶ S0 (value discarded)
 │    ├─ Insulin ─▶ insulin step ──"1,00 IE prüfen"──▶ Quick(1,0) or Own(x) ─▶ prepare ─▶ S6 ─▶ hold
 │    │                      ├─ Genau ─▶ today's S4 Own amount screen (keypad, eating-soon option)
 │    │                      └─ Details › / Zurück as above
 │    ├─ Pen-Dosis erfassen ─▶ today's S5 ─▶ S7 ─▶ hold to record
 │    └─ Ganzer AAPS-Rechner › ─▶ the stock calculator, unchanged
 ├─ long press Insulin ─▶ the carbs step directly (proposal, §16; today: the stock calculator)
 ├─ old glucose: today's S1-F "Fingerstick first" stays in front of the carbs step
 └─ locked (pod, loop, bolus running …): today's S9 lock view, unchanged; never for a low
```

Everything right of "prepare" is build 1611 unchanged.

## 6. Layout and dp

Measured on the S24 at its default zoom, 384 × 776 dp with gesture navigation and 745 dp with three buttons, xhdpi.
The sheet is Calm home's in-window sheet (`FlowFrame`), with 16 dp side gutters.

| Element | Size | Note |
|---|---|---|
| Hero number | 56 sp, growth capped at font 1,15 | as the flow's numerals: big type does not grow past what fits |
| Grams | 30 sp, capped at 1,15 | neutral ink, never hero size (I2) |
| Value bar | 64 dp high; the ends 56 × 56 dp; 8 dp gaps | the track is what is left: 224 dp at 384 dp wide |
| Status line | one line, 13 sp, shrinks to 9 sp before it would wrap | the range ("0 bis 48 g") or the wall's words, same height in both |
| Chips | 56 dp high, equal widths, 8 dp gaps | 4 for carbs, 2 for insulin; panel 2 P3 prefers them over the bar |
| Links | 48 dp high, quiet outline | Genau, Nur KH (carbs), Details › |
| Control to primary | ≥ 24 dp | Band graft |
| S0 tiles | 148 dp high, equal widths | full words: "Kohlenhydrate in Gramm", "Insulin in IE" (panel 2 P5) |
| Primary and Back | the dock, today's `DockRow` | the primary never scrolls |

**Collapse order.** It is fixed, and a tighter screen (large font, 745 dp, a low card) gives way in this order and no other:
1. The words are short to begin with. The facts line says "Bolus 1,00 IE vor 42 Min.", and the reasons do not repeat the grams, which stand under the hero.
2. The facts line and the reasons wrap to a second line.
3. The status line shrinks its text and never wraps, so its slot keeps one height between the walls and at a wall.
4. Only then does the middle scroll under Calm home's "more below" chevron.

The header, the low card and the hero never collapse.

The hero, the control, the chips and the links stay on screen without scrolling in every rendered set, including DE at font 1,3 on 745 dp in a low (checked by the test). The Details peek and the Genau keypad may scroll; the dock never does.

## 7. Palette and type tokens

The wizard adds no colours. It uses Calm home's `LocalCalmColors` (dark, light and night) with one meaning per colour:

| Token | Used for |
|---|---|
| `blue` | insulin only: the hero number, the drop, "IE", insulin chips, the pips, the insulin bar's edge and gauge while moving, the primary |
| `text` (neutral ink) | grams, the carbs bar's edge and gauge, titles |
| `text2` / `text3` | quiet lines: labels, the facts line, the range, the dimmed hero while it settles, the "–" before a value is chosen |
| `amber` | near max (from 0,8 of the max bolus), the walls and their words, the limit chip, the hint line, quick amounts off |
| red (`FlowLowWarning`) | the low card only |
| `surface2`, `hair2` | the bar's track and lines, the chips' outlines |

Type is Calm home's `AppTextTheme`. Big numbers stop growing at font 1,15 (`cappedSp`). Words grow with the system font.

## 8. The value bar ("Wertleiste")

All numbers are in `ValueBarRules` (`model/wizard/CalmWizardRules.kt`), so the spec, the tests and a later build read
the same values.

### 8.1 Scale

- Carbs: 1 g a step, from 0 to AAPS's max carbs (48 g in the renders).
- Insulin: the pump's bolus step (0,05 IE on DASH), from 0 to the max bolus (6,00 IE = 120 steps).
- The state is an integer index. A value between two steps (for example a quick amount on a coarser pump step) goes down to the lower step, never up.

### 8.2 Gearing

| Rule | Value |
|---|---|
| Pitch | **12 dp of finger travel per step**, in both modes (R2: 8 dp blurred the haptics) |
| First step from rest | half a pitch plus the hysteresis = **10 dp** |
| Hysteresis | **4 dp**, a dead band of 8 dp between detents: a resting or trembling finger never chatters (panel 2, P3) |
| Momentum | **none**: nothing moves after the finger lifts (R1) |
| Tap | **does nothing**: no tap-to-jump (panel 2 on Regler) |
| Reach of one drag | about 18 steps across the track, about 30 across the whole screen: 18 g or 0,90 IE. No fling can reach the max bolus |

Examples: 45 → 42 g is about 36 dp to the left. 1,00 → 1,35 IE is 7 steps, 84 dp.

### 8.3 Gestures

1. **Direction lock (X9).** Until the finger passes the touch slop, nothing happens. The drag then belongs to the bar only when it is at least 1,5 times more sideways than up or down; otherwise it is the sheet's (scroll or dismiss), and the bar does nothing for the whole gesture.
2. **Relative.** The bar moves the value from wherever it is; where the finger lands does not matter.
3. **Lift-off (X3).** A step made in the last 100 ms before the finger lifts is the lift's roll, not a choice: it is undone. At most one step is undone.
4. **Walls.** At 0 and at the limit a push bumps once (one haptic, the words in §14) and keeps no stored travel, so pulling back answers after the same 10 dp as from rest.
5. **The ends.** − and + make one step per tap. Held, they make one step at once and then, after 500 ms, one every 200 ms (5 a second). The rate is fixed and never speeds up (X4). From 1,00 to 2,00 IE (20 steps) held that is about 4,1 s; a chip or Genau is quicker for big changes.
6. **Settle (X5, I5).** "… prüfen" stays off while the finger is on ("Loslassen, dann prüfen") and until the value has been still for 500 ms. In carbs mode it also waits for the calculator's answer for these exact grams ("AAPS rechnet …").

### 8.4 What the bar draws

- A grip of three short lines in the middle and faint detent ticks every third step (36 dp). They are texture and say "this moves sideways"; they are not a scale.
- The gauge line along the bottom shows where the value sits between 0 and the limit. It is linear, never stretched (panel 2 P6: "halfway is 2 IE, not 3"). The number, not the gauge, is the value.
- While the finger is on, the edge and grip light up in the mode's ink: neutral for carbs, blue for insulin.
- From 0,8 of the max bolus the gauge turns amber. At a wall a solid amber end cap appears and that end's button is off (dashed).

## 9. Chips

- **Carbs:** 15, 30, 45 and 60 g. A chip above max carbs is shown off with "über Max." (dashed). It is never hidden and never silently clamped to 48 (X6).
- **Insulin:** exactly today's two quick amounts, 0,50 and 1,00 IE, from `QuickAmountRules` with all of today's checks (X1):
  - offered: the two pills;
  - off: both drawn off, with one amber line saying why ("Schnellmengen aus: Glukose fällt schnell"). Every reason has words; a low is not a reason (owner, 30 Nov);
  - hidden: no chips, for the phone roles where today's quick row is hidden.
- **Semantics (X1):** an insulin value set by a chip goes as today's `FlowIntent.Quick` with the chip's nominal. Moving the bar off the chip's value deselects the chip and makes it an own amount (`FlowIntent.Own`). A carbs chip only sets grams; the calculator answers.
- A selected chip shows ✓ and a 2 dp edge; an insulin chip then drops its drop icon so the amount stays on one line.
- There is no correction chip in carbs mode. The correction lives in the S0 line only (X2).

## 10. Hero, reasons and simple hints

### 10.1 The hero

- **Carbs mode.** "AAPS schlägt vor", then AAPS's live answer in IE. Before a value is chosen it is a quiet "–" and there are no reasons. While the value moves, or the calculator has not yet answered for these grams, the label says "rechnet …" and the number dims. When AAPS caps the answer, the limit chip (GRENZE 6,00 IE) sits next to the number and the reasons say "gekappt von 6,25 IE".
- **Insulin mode.** "Deine Menge · fest, ohne Rechner", then your own amount: "–" before it is chosen, blue once it is. Under it the pip row, then "Rechner jetzt: kein Insulin" or "Rechner jetzt: Korrektur 1,25 IE", so the calculator's view stays visible before confirm.

### 10.2 Reasons

- At most two reasons, taken from the calculator's own parts (`InsulinFlowModel.parts`) in their order, for example "+4,50 KH · −1,25 aktiv".
- At max carbs the first reason is "für 48 g, das Maximum" (X6).
- "Warum ›" opens Details.

### 10.3 Pips (magnitude, R3)

- One slot per whole unit up to the max bolus, at most 10 slots (6 at a 6,00 max). Each slot fills by its share, so 0,50 is half a slot and 5,00 is five full ones. The two can never look alike.
- From 0,8 of the max bolus (`KusiConfirmBuilder.NEAR_MAX_FRACTION`, the watch's NEAR MAX) the pips turn amber and the line says "nahe deinem Max-Bolus".

### 10.4 The facts line and the hint line

- **Facts (X11),** one quiet line on S0 and step 2: glucose with its trend arrow, then "1,25 IE aktiv · Bolus 1,00 IE vor 42 Min." It is the anti-stacking fact and is never moved into Details.
- **Hints:** one amber line, only when the calculator counts something away from its neutral inputs. They are today's S1 chips (`InsulinFlowModel.chips`), joined with "·": a temp target, a profile percentage other than 100, another profile, an own correction, the trend or active carbs counted, active insulin not counted, a later carb time or a slow carb type, a fingerstick, or no glucose. It is never a toggle here. Toggles live in today's S3 Adjust and in the stock calculator.

### 10.5 Details

Details opens in place of the control, from "Warum ›" or "Details ›":
- "Was AAPS mitrechnet": glucose and its age, trend, active insulin, active carbs, each with "gezählt" or "nicht gezählt", temp target, profile percentage, own correction and eating time;
- "So kommt AAPS auf 4,00 IE": the calculator's own parts;
- "Ganzer AAPS-Rechner ›" and "Schließen".

In the wired build, Details also gets today's "Anpassen ›" (S3), so every rare input stays reachable without the stock dialog (X10).

## 11. Every state

The renders show the states marked with a frame number (set `A_776_de_dark_f100`, [renders/INDEX.md](renders/INDEX.md)).

| State | What the wizard shows | Frame |
|---|---|---|
| S0, no correction | "AAPS jetzt, ohne KH: kein Insulin nötig", two tiles | 01 |
| S0, correction | the card "Korrektur 1,25 IE prüfen ›" (Calculator 0 g) | 02 |
| Carbs, nothing chosen | "–" hero, "Menge wählen" off | 03 |
| Carbs by a chip | AAPS's answer, two reasons, "4,00 IE prüfen" | 04 |
| Carbs while dragging | "rechnet …", dimmed hero, "Loslassen, dann prüfen" off | 05 |
| Carbs settled | the new answer, the chip deselected | 06 |
| Carbs at max | the amber wall words, + off, 60 g off, "für 48 g, das Maximum" | 07 |
| AAPS caps the answer | GRENZE chip, "gekappt von 6,25 IE" | 08 |
| Insulin, nothing chosen | "–", empty pips, "Rechner jetzt: …" | 09 |
| Insulin by a chip | the amount, one pip, "1,00 IE prüfen" (Quick) | 10 |
| Insulin while dragging | the hero follows the bar, the primary waits | 11 |
| Insulin near max | amber pips and gauge, "nahe deinem Max-Bolus" | 12 |
| Insulin at max | the wall words, + off | 13 |
| Quick amounts off | both chips off, one line with the reason; the bar still works | 14 |
| Low, S0 | the red card on top; both tiles open | 15 |
| Low, carbs | the red card, AAPS's answer (it counts the low), "Nur KH" for carbs without insulin | 16 |
| Low, insulin | the red card ("Diese Menge berücksichtigt es nicht"), nothing locked | 17 |
| Details | what AAPS counts, its parts, the stock calculator link | 18 |
| Genau | the Calm keypad in place of the bar, "Zurück zur Leiste" | 19 |
| Old glucose | today's S1-F "Fingerstick first" in front of the carbs step | not rendered (today's screen) |
| Locked | today's S9 lock view | not rendered (today's screen) |
| Glucose goes low while open | the red card appears on top; values, chips and keys keep their places (today's R9-3 rule) | not rendered |
| Calculator not ready | "AAPS rechnet …", primary off | covered by 05 |

## 12. Haptics

| Event | Haptic | Words that carry the same meaning (X12) |
|---|---|---|
| One step on the bar | `SegmentFrequentTick`, one per detent | the number changes |
| Bump at a wall | `Reject`, once per push | the wall's words in the status line |
| − / + tap | the button's own click | the number changes |
| Chip | the button's own click | ✓ on the chip, the number |

If the phone has no fine haptics, the wizard works the same. The prototype sends the haptics; how they feel on the S24 is an open point (§22).

## 13. Accessibility

- **TalkBack (X8).** The bar is one node: "Kohlenhydrate, Wertleiste", state "45 Gramm, 0 bis 48 g". It has a range, and its adjust action is **one step per swipe**, never a jump to the target (tested). − and + say "Weniger, 1 g pro Schritt" and "Mehr, 0,05 IE pro Schritt". The hero and the wall words are polite live regions.
- **Explore by touch.** Nothing needs a circular or long drag: chips, ends and Genau reach every value.
- **Large font.** Rendered at font 1,3 on 776 and 745 dp. Words grow; big numbers stop at 1,15; the status line shrinks before it would wrap. The clip audit finds no cut text in any frame.
- **Wet finger, one hand.** 56 dp chips and ends, a 64 dp bar, the 8 dp dead band, the lift-off rule and the direction lock. The primary is in the thumb's dock.
- **Carbs vs insulin.** They differ in icon (fork or drop), unit word (g or IE), ink (neutral or blue), title and step. The insulin hero always says "IE".

## 14. Limits

| Limit | Where it comes from | What the wizard does |
|---|---|---|
| Max carbs | AAPS's carbs constraint (48 g in the renders) | the scale ends there; the wall says "Stopp: AAPS nimmt höchstens 48 g auf einmal."; a chip above is off with "über Max." |
| Max bolus | AAPS's applied max bolus, the same value the flow uses today (constraints applied, so never above the hard limit, 17 IE in the renders) | the scale ends there; the wall says "Stopp: dein Max-Bolus ist 6,00 IE."; the range line "0 bis 6,00 IE (dein Max-Bolus)" is always visible |
| AAPS caps the calculator's answer | the stock calculator and prepare | the GRENZE chip and "gekappt von …" on the hero; S6 shows AAPS's limit card as today |
| Near max | 0,8 of the max bolus | amber pips and gauge with words |
| At prepare | AAPS's constraints, unchanged | whatever the wizard chose, AAPS checks it again; S6 shows what AAPS will really give |

The wizard never raises or bypasses a limit. Above a limit nothing can be chosen, so nothing has to be cut.

## 15. Must-fix traceability

| Fix | How it is met | Where |
|---|---|---|
| X1 Quick semantics | insulin chips are today's `QuickAmountRules` pills with their checks and words; a chip value hands off as `Quick(nominal)` | `WizardChips.insulin`, `WizardHandOff.of`; `CalmWizardRulesTest` "X1 …", "… an insulin chip is Quick, a moved bar is Own" |
| X2 Correction never fixed | the S0 card is `Calculator(0)`; no correction chip | `WizardHandOff.correction`; test "X2 …"; render 02 |
| X3 Lift-off | a step in the last 100 ms is undone, at most one | `ValueBar.up`; three X3 tests; gesture test (lift keeps 42 g) |
| X4 No accelerating repeat | 1 step, then one per 200 ms after 500 ms, fixed | `ValueBarRules.stepsWhileHeld`; test "X4 …" |
| X5 Settled value | finger up and 500 ms still; carbs: the answer for these grams | `ValueBar.settled`, `WizardPrimary`; test "X5 …"; gesture test; renders 05, 11 |
| X6 Max-carbs wall | the wall words, "für 48 g, das Maximum", 60 g off and not clamped | renders 07, 08; test "carbs chips, 60 above max carbs is off …" |
| X7 Mode at opening | S0 has no pre-selection; the long press opens carbs; B opens on its "Öffnen mit" mode | §16; renders 01, B 01 |
| X8 TalkBack, large font | one-step adjust, words for every state, font 1,3 sets | gesture test "… TalkBack's adjust ask for one step"; f130 render sets |
| X9 Sheet dismiss | the direction lock, 1,5 : 1 | `ValueBarRules.isBarDrag`; test "X9 …"; gesture test (an up-and-down drag is the sheet's) |
| X10 Today's features | Pen dose and the stock calculator on S0; Nur KH; Genau (keypad, S4 in insulin mode); Details with S3 Adjust in the wired build | §5, §10.5 |
| X11 Anti-stacking fact | the facts line on S0 and step 2, never in Details only | `FactsLine`; every render |
| X12 Haptics never alone | every haptic has words (§12) | §12 |
| R1 No momentum | nothing moves after the lift | test "no tap-to-jump and no momentum …"; gesture test (2 s after the lift) |
| R2 12 dp detents | `PITCH_DP = 12` in both modes | test "fixed gearing …" |
| R3 Sub-1 IE cue | pips fill by share | `MagnitudePips`; test "0,50 and 5,00 never look alike"; renders 10, 12, 17 |

## 16. Where it opens

| Entry | 1611 today | With the calm wizard (proposal) |
|---|---|---|
| Tap Insulin, "Insulin opens = Sheet" (default) | S1, the calculator with the keypad | S0 (A, C) or the one sheet on its "Öffnen mit" tab (B) |
| Long press Insulin | the stock calculator | **the carbs step directly** (verdict §2.5); the stock calculator stays in S0, Details and Full AAPS |
| "Insulin opens = Menu / Calculator / Insulin dialog" | unchanged | unchanged |
| Full AAPS | the stock dialogs | unchanged |
| Watch | unchanged | unchanged: no weardata change |

A new setting chooses the entry front: "Insulin-Eingabe: Ruhig / Tastatur (1611)". It defaults to the 1611 keypad until R10 and the owner's go.

## 17. Implementation plan

The prototype (step P0) is done on `kusi/4.0.0-calm-wizard`. Wiring it in is a separate change, and it needs R10 first.

| Step | What | Files |
|---|---|---|
| P0 (done) | render-only prototype: model, composables, strings, tests, renders | `model/wizard/CalmWizardRules.kt`; `ui/wizard/CalmWizard.kt`, `CalmWizardKit.kt`; `res/values{,-de}/strings_calm_wizard.xml`; tests in `model/wizard/`, `ui/wizard/` |
| P1 | the setting (default 1611) and one thin hook: where the flow draws S1, draw `CalmWizardSheet` when the setting says "Ruhig" | `CalmHomeKeys.kt` (one key), the flow's S1 composable (one `when`) |
| P2 | map `WizardAction` to today's controller calls (below); the `ValueBar` lives in the flow's state holder; carbs go to the stock view model's `updateCarbs` once the value has settled | a new `ui/wizard/CalmWizardHost.kt` |
| P3 | Genau in insulin mode opens today's S4; Details gets "Anpassen ›" (S3); old glucose keeps S1-F | the host |
| P4 | EN renders, 412 dp renders, a gesture test on the host, a render re-panel (G2), then R10 | tests, docs |

The hand-off (`WizardHandOff`, already in the model) maps one-to-one onto today's intents:

| Hand-off | Today's intent | Then |
|---|---|---|
| `Calculator(g)` (carbs step, g > 0) | `FlowIntent.Wizard` with these carbs, exactly as S1's Review | prepare → S6 → hold |
| `Calculator(0)` (S0 correction card) | `FlowIntent.Wizard` at 0 g, as S1's Review with nothing typed | prepare → S6 → hold |
| `Quick(nominal)` (insulin chip) | `FlowIntent.Quick(nominal)` | prepare → S6 → hold |
| `Own(x)` (bar or keypad) | `FlowIntent.Own(x, eatingSoon = null)`; with the eating-soon option only through S4 | prepare → S6 → hold |
| Nur KH | today's Carbs only | the stock carbs path |
| `Nothing` | "Menge wählen" stays off | – |

## 18. Tests

In the prototype, all in `:kusi:calmhome:testDebugUnitTest`:

| Test | Count | What it proves |
|---|---|---|
| `CalmWizardRulesTest` (JUnit 5) | 23 | scale and float drift, gearing, hysteresis, no tap or momentum, walls, X1–X5, X9, chips, hand-off, X2, I6, pips, near max |
| `CalmWizardGestureTest` (Robolectric) | 4 | on the real composable: a 40 dp drag takes 45 to 42 g and the lift keeps it; the primary waits while the finger is on; a tap does nothing; an up-and-down drag is the sheet's; ends and TalkBack make one step |
| `CalmWizardRenderTest` (Robolectric, NATIVE graphics) | 7 sets, 106 frames | the clip audit, hero/control/chips/links on screen, the primary on screen, no keypad without Genau, the hero taller than the grams, no primary on S0, the correction card, primary on/off by state, the wall words, the low card and no lock in a low |

To add when it is wired: the host's mapping to `FlowIntent` (the same intent as the keypad path for the same inputs), the settle race (a calculator answer for 45 g never shows while 42 g is chosen), a glucose that goes low while the sheet is open, S1-F before the carbs step, the setting's default, and the long press.

## 19. Renders

[`renders/INDEX.md`](renders/INDEX.md): 106 frames in 7 sets, each with a contact sheet. They are all German: A in dark, light and night at font 1,0, A in dark at font 1,3 on 776 and 745 dp, and B and C in dark at 1,0 and 1,3. All values are synthetic (profile "Generic ABC").

**Gate G2, the render re-panel.** It runs the same 12 personas and the judge on these renders, as simulated personas (AI) and not real people. It looks hardest at the text written in this prototype pass, mainly §8. It is **not done**. The building agent's own walk-through of the renders through the same persona lenses is in [`PERSONA_RESULTS.md`](PERSONA_RESULTS.md) §4. It is not an independent panel.

## 20. Dosing review R10

R10 is needed before P1 ships. A reviewer checks:

1. **No new dose path.** Every hand-off is one of today's intents (§17), and prepare, S6, the lockout and the hold are untouched.
2. **The grams AAPS gets are the grams on the screen.** The settle gate (I5) holds, so a stale answer for other grams can never be reviewed.
3. **Quick and Own** keep today's checks: chips use `QuickAmountRules`, and a moved bar becomes Own.
4. **Limits.** The insulin scale's top is AAPS's applied max bolus from the same source as today, and the carbs scale's top is AAPS's max carbs. AAPS still checks everything at prepare.
5. **The low rule.** It warns and never locks, the same as 1610/1611.
6. **The S0 correction** is the calculator at 0 g with the same inputs as today's S1 Review at 0 g.
7. **The long press** opens the carbs step, not the stock calculator. That is a behaviour change on the home screen, and it needs the owner's go.
8. **TalkBack's adjust** makes one step and never a jump.
9. **Nothing on the watch changes.** The weardata contract is untouched. Phone and watch are still installed as a matched pair.

## 21. Two alternatives for the owner

### 21.1 B "Ein Blatt" (one sheet, tabs)

- There is no S0. The sheet opens on the tab the setting "Öffnen mit" names: Kohlenhydrate (default) or Insulin. Panel 1 P1 and panel 2 P4, the owner-like users, wanted that.
- The tabs are the title. "Noch nichts abgegeben" is one quiet line under them.
- The hero, the bar, the chips, the links and the rules are the same as A.
- At 0 g in carbs, the AAPS line sits above the hero, so "do I need insulin?" is answered without a tap.
- A tab switch resets the value (I6).
- It costs one tap less per bolus. In exchange, a mode is pre-selected, so the user must read the tab.
- At font 1,3 in a low, the red card, the tabs and the hero fill most of the screen. The chips and links still fit (checked), and the facts line joins onto one line.

Renders: `BC_776_*` frames 01 to 04.

### 21.2 C "Band" (A with a tape)

- C has A's two steps, with a tape under a fixed needle in place of the bar: a tick per step (12 dp, R2), a long tick every 5 steps (5 g or 0,25 IE), a number every 10, and the area past a wall hatched.
- The tape follows the finger (drag left = more), which panel 1 found unnatural at first. The − and + ends do the same without a drag.
- There is no momentum (R1).
- It is the most "modern ruler" look and the least calm: the ticks are a visible scale.
- In the prototype the tape only draws a value. Its drag would be the same `ValueBar` with the sign turned.

Renders: `BC_776_*` frames 05 to 08.

## 22. Open points for the owner

1. **Which front:** A (two steps, the panels' winner), B (one sheet with tabs, one tap less) or C (A with the tape)?
2. **Long press:** keep it on the stock calculator (1611), or open the carbs step directly as the verdict proposes?
3. **B only:** should "Öffnen mit" default to Kohlenhydrate or to Insulin?
4. **Carbs chips:** 15/30/45/60 g, or the owner's own four values (a setting)?
5. **Settle time:** 500 ms after the last change. Is that calm, or slow?
6. **Haptics on the S24:** whether `SegmentFrequentTick` is felt clearly at 12 dp. If not, use `TextHandleMove`. This can only be judged on the phone, after the owner's go.
7. **Pips above a 10 IE max bolus:** the row shows 10 slots of 1 IE, so amounts above 10 IE fill it. Is a coarser slot wanted there? It does not matter at the 6,00 used in the renders.
8. **"Nur KH" on the carbs step,** or only in Details?
9. **The setting's default** after R10: the calm front, or the 1611 keypad?
