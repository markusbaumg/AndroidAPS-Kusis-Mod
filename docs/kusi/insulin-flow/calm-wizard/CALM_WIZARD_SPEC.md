# Calm wizard: final spec and build plan

Status: **wired as build 1614 (§24), 2 Dec 2026**: B calm is Calm home's insulin sheet on the branch
`kusi/4.0.0-r19`, built as a signed phone and watch pair at versionCode 1614 (from `f7d35bc3c6`). Dosing review R10 of
the wired code gave **fix first, no veto**; its findings and those of the UX and code reviews are fixed in the commit
"Calm wizard B wiring: review fixes" (§24.9). The reviewer's re-check of R10-1 at that commit says **ship**. It was
on the owner's phone for testing from 2 Dec 2026, before build 1616. **Build 1615 (§25)** on the branch
`kusi/4.0.0-r20`: a faster bar (7 dp a step), the first tab and two start values as settings, the open points of
§23.26 decided, and R10's optional hardening. Dosing review R11 of the code gave **fix first, no veto**; its findings
and those of the UX and code reviews are fixed in the commit "Calm sheet preferences: review fixes" (§25.11); the
reviewer's re-check at that commit says **ship**. Built as a signed phone and watch pair at versionCode 1615 (from
`72f2246f2b`). It was not installed on its own: it is part of build 1616, on the phone and the watch since 2 Dec 2026.

§0 to §23 are the design spec with the render-only prototype as it was before the wiring. **Their statements that
nothing in the app opens it and that no core file changes describe that prototype, not build 1614** (wired: §24, with
one display-only core hook, H9). The prototype's base was build 1611, which is `feature/kusi/4.0.0` at `0ed8bc02c5`.
The prototype is on the branch `kusi/4.0.0-calm-wizard`. It contains the winner and both alternatives as composables
in `kusi/calmhome` (`ui/wizard/`, `model/wizard/`) and their render, gesture and rule tests. In the prototype nothing
in the app opened it, no core file changed, and no flow, controller, backend or dosing path called the new code.

What this covers: a new, calm entry front for the Calm home Insulin sheet. The user enters **either carbs or insulin**,
with chips and a detented value bar instead of a keypad. Everything else the stock bolus wizard shows becomes either a
quiet hint or one "Details" peek.

It is additive:
- the new code lives in `kusi/calmhome`;
- no core file changes in the prototype (wired: one display-only hook, H9, §24.2);
- no dosing math, limit, path, confirm or hold changes;
- the stock AAPS wizard stays untouched and reachable from Full AAPS, from Details ("Ganzer AAPS-Rechner ›") and through the setting "Insulin opens = Calculator".

Insulin is dosed from this code. Before it goes on the phone it needs dosing review **R10** (§20; done for the wired code: fix first, no veto, fixed in §24.9, the re-check of R10-1 says ship) and **the owner's go**, then an install at a quiet moment, with phone and watch as a matched pair.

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
23. [B calm (1 Dec, after the owner's choice)](#23-b-calm-1-dec-after-the-owners-choice)
24. [Wired: build 1614 candidate](#24-wired-build-1614-candidate)
25. [Build 1615 candidate: faster bar, first tab, start values](#25-build-1615-candidate-faster-bar-first-tab-start-values)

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

### 2.2 Panel 1: experienced users (6 simulated personas (AI), not real people; not a clinical or usability study)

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

### 2.3 Panel 2: newcomers (6 simulated personas (AI), not real people; not a clinical or usability study)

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

### 2.4 Safety and human-factors judge (simulated personas (AI), not real people; not a clinical or usability study)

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

**Build 1615 (§25.1):** the pitch is **7 dp** (the first step from rest still 10 dp, the dead band still 8 dp, no
acceleration), and the lift undoes at most two steps of its last 100 ms. 45 → 42 g is 24 dp, 1,00 → 1,35 IE 52 dp,
2,00 → 3,00 IE 143 dp.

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

**Gate G2, the render re-panel.** It runs the same 12 personas and the judge on these renders, as simulated personas (AI), not real people; not a clinical or usability study. It looks hardest at the text written in this prototype pass, mainly §8. It is **not done**. The building agent's own walk-through of the renders through the same persona lenses is in [`PERSONA_RESULTS.md`](PERSONA_RESULTS.md) §4. It is not an independent panel.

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

## 23. B calm (1 Dec, after the owner's choice)

> **Status.** This is a spec only. B calm is render-only and is not wired into the app. No code was changed, nothing was committed and nothing was rendered in this step.
>
> **Build (1 Dec, same day).** B calm is now built and rendered, still render-only and not wired: see §23.28 for what was built, the measured values and every deviation from this spec.
>
> **What it replaces.**
> - It supersedes §21.1 for B.
> - For B, it replaces the rows "Tap Insulin" and "Long press" of §16 and §20 item 7.
> - It answers §22 points 2, 3 and 8.
> - A (§0–§20) and C (§21.2) stay as they are, in the code too. Only B is rendered in full.
>
> **Dosing math does not change.** B reads the calculator's results and shows them. The number on screen is always `insulinAfterConstraints`.
>
> **Sources:**
> - the calm concepts E1 "Eine Karte" (five things), E2 "B2 Ruhig" (number is control) and E3 "progressive";
> - the panel judgement;
> - the safety judgement. Its text ends after X-D; nothing after X-D was received;
> - the final review of the prototype.
>
> Every panel result named here comes from **simulated personas (AI), not real people; not a clinical or usability study**.

### 23.1 Owner decisions and the opening choice

| Decision | In B calm |
|---|---|
| Front: B "Ein Blatt" | One sheet with two underline tabs, "Kohlenhydrate" and "Insulin". |
| Long press on Calm home "Insulin" (owner, 1 Dec) | Opens the sheet on the **Insulin** tab. |
| Tap on Calm home "Insulin" | **My choice:** always opens on **Kohlenhydrate**, not on the last used tab. Reasons below. |
| Pen-Dosis and Ganzer AAPS-Rechner reachable but quiet | Both are text rows in Mehr, on both tabs. They are two taps away, never a box, never in the calm state. |
| "Insulin-Eingabe: Ruhig / Tastatur (1611)" (§16) | Unchanged. It defaults to 1611 until R10 and the owner's go. |

**Why tap opens a fixed tab and not the last used one:**
1. **One gesture, one result.** Tap opens the calculator; long press opens your own amount. With "last used", what a tap opens would depend on a meal hours ago. That is hidden state, and on most days tap and long press would do the same thing.
2. **The safer default.** The calculator counts active insulin and a low; a fixed amount does neither. A fixed dose stays behind the deliberate gesture.
3. **No setting.** The "Öffnen mit" setting (§16, §22.3) is dropped.

**Other opening rules:**
- The mapping lives in one function, `SheetBOpening.tab(entry)`. Switching to "last used" is a one-function change (the tab of the last bolus sent from the sheet, Kohlenhydrate by default). It is open point 23.26-1.
- The value starts at 0 on every open, on both tabs (I6).
- FlowFrame's slide-in and lockout (`SETTLE_MS` + `LOCKOUT_MS`, about 0,8 s) still block blind taps.

### 23.2 The calm state: five elements, one box

**Definitions:**
- **Calm state:** the finger is up, no state cue applies, the sheet is on its main page, and the value is 0 or a chosen value away from the wall and from near-max.
- **Box:** a filled or outlined shape whose sides are both ≥ 12 dp. Lines are not boxes: the tab underline, the gauge and the grip strokes.
- The render audit (23.23) enforces both definitions.

| # | Element | Kohlenhydrate (0 g) | Insulin (0,00 IE) | Box? |
|---|---|---|---|---|
| 1 | Header | underline tabs + bare ✕ | same | no (lines only) |
| 2 | Number element | number line "🍴 0 g → kein Insulin nötig" + the quiet text under it | "💧 0,00 IE" + the quiet text | no |
| 3 | Wertleiste | "−", start words "15 g · 30 g · 45 g", gauge, "+" | "−", "0,50 IE · 1,00 IE", segmented gauge, "+" | no (lines only) |
| 4 | "⌃ Mehr" | words with a chevron | same | no |
| 5 | Primary | "Menge wählen" (off, dashed) → "4,00 IE prüfen" | "Menge wählen" → "1,00 IE prüfen" | **the only box** |

Not counted: the FlowFrame grabber (sheet chrome), the empty cue zone and the empty helper slot. The cue zone and helper slot are reserved space that draws nothing in the calm state.

**Two counting calls for the owner (23.26):**
- The ✕ sits in the header band and counts as part of element 1. P6's "Where is Abbrechen?" is why it stays.
- The reasons and the anti-stacking fact are **one quiet text** (one element, one TalkBack node), counted as part of the number element. At 14 sp on a 352 dp column, the sum with units takes about 341 dp, so text and facts cannot share one visual line. The text wraps by whole terms over up to 3 reserved lines. It is never truncated (V4) and never shrunk to tiny type.

### 23.3 Wireframes (384 × 776 dp, font 1,0, dark)

Legend:
- (G) = fork icon, (T) = drop icon;
- ━ = filled gauge or underline, ─ = gauge base;
- ┌╌┐ = the dashed off primary, (███) = the blue primary, (▓▓▓) = the neutral primary.
- The frames are not to scale, and some empty rows are folded.
- The right column gives y in dp relative to the sheet top (264).
- Times and the low title are shown the way today's formatters render them.

```text
C1  Kohlenhydrate, just opened (tap): the calm state, 776 dp, font 1,0, sheet top 264
╭────────────────────────────────────────────────────────────╮
│                            ────                            │    0–20  grabber (FlowFrame chrome, not counted)
│  (G) Kohlenhydrate            (T) Insulin               ✕  │  20–68  1 header: underline tabs + ✕ 48 × 48
│  ━━━━━━━━━━━━━━━━━                                         │          3 dp underline, text ink
│                                                            │
│           (air: 68–187, empty in the calm state)           │          cue zone: cards and hints only in their state
│                                                            │
│              (G) 0 g   →   kein Insulin nötig              │  187–251  2 number line
│         0,76 IE Glukose − 1,25 IE aktiv = −0,49 IE         │  255–312    quiet text (part of 2), 3 lines reserved
│             Letzter Bolus 1,00 IE vor 42 Min.              │
│                                                            │
│  −          15 g       30 g       45 g                 +   │  332–396  3 Wertleiste, no box: ends, start words
│     ────────────────────────────────────────────────       │             gauge 6 dp, hair2
│                                                            │  396–416    helper slot, empty
│  ⌃ Mehr    ┌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌┐  │  432–500  4 Mehr (words) · 5 primary, off
│            ╎                Menge wählen                ╎  │
│            └╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌┘  │
╰────────────────────────────────────────────────────────────╯  776

C2  45 g by one tap on the word "45 g", settled
╭────────────────────────────────────────────────────────────╮
│                            ────                            │
│  (G) Kohlenhydrate            (T) Insulin               ✕  │
│  ━━━━━━━━━━━━━━━━━                                         │
│                                                            │
│                           (air)                            │
│                                                            │
│                  (G) 45 g  →  (T) 4,00 IE                  │  grams 26 sp text · IE 50 sp blue (§23.30)
│ 4,50 IE Essen + 0,76 IE Glukose − 1,25 IE aktiv, gerundet  │  4,50 + 0,76 − 1,25 = 4,01, shown 4,00
│             Letzter Bolus 1,00 IE vor 42 Min.              │
│                                                            │
│  −          15 g       30 g       45 g                 +   │  "45 g" in text ink, 2 dp underline
│                                    ‾‾‾‾                    │
│     ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━───       │  gauge 45 of 48, text ink
│  ⌃ Mehr    (██████████████ 4,00 IE prüfen ██████████████)  │  432–500  4 Mehr · 5 primary, blue fill
╰────────────────────────────────────────────────────────────╯

C3  dragging 45 → 42 g, finger still down
╭────────────────────────────────────────────────────────────╮
│                            ────                            │
│  (G) Kohlenhydrate            (T) Insulin               ✕  │
│  ━━━━━━━━━━━━━━━━━                                         │
│                                                            │
│                           (air)                            │
│                                                            │
│                       (G) 42 g  →  …                       │  IE slot "…": never a number for other grams
│     1,25 IE aktiv · Letzter Bolus 1,00 IE vor 42 Min.      │  the facts stay while dragging (X-D)
│                                                            │
│                                                            │
│  −                       ┃ ┃ ┃                         +   │  words fade out, grip in text ink
│     ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━──────       │  gauge 8 dp while touched
│                                                            │
│  ⌃ Mehr    ┌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌┐  │  primary off while the finger is down
│            ╎           Loslassen, dann prüfen           ╎  │
│            └╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌╌┘  │
╰────────────────────────────────────────────────────────────╯

I2  Insulin (long press), 1,00 IE by one tap on the word "1,00 IE"
╭────────────────────────────────────────────────────────────╮
│                            ────                            │
│  (G) Kohlenhydrate            (T) Insulin               ✕  │
│                               ━━━━━━━━━━━                  │          3 dp underline, blue
│                                                            │
│                           (air)                            │
│                                                            │
│                        (T) 1,00 IE                         │  one big number, 50 sp blue (§23.30)
│              Deine Menge · fest, ohne Rechner              │  quiet text: label (V5)
│                Rechner jetzt: kein Insulin                 │             calculator now (V5)
│         1,25 IE aktiv · Bolus 1,00 IE vor 42 Min.          │             anti-stacking fact
│  −             0,50 IE          1,00 IE                +   │  "1,00 IE" blue, underlined
│                                ‾‾‾‾‾‾‾                     │
│     ━━━━━━━ ─────── ─────── ─────── ─────── ───────        │  gauge: one segment per IE (1 of 6)
│                                                            │
│  ⌃ Mehr    (██████████████ 1,00 IE prüfen ██████████████)  │  4 Mehr · 5 primary, blue fill
╰────────────────────────────────────────────────────────────╯

L1  15 g at 3,6 ↘ (low): the red card takes the air; nothing below it moved
╭────────────────────────────────────────────────────────────╮
│                            ────                            │
│  (G) Kohlenhydrate            (T) Insulin               ✕  │
│  ━━━━━━━━━━━━━━━━━                                         │
│  ┌──────────────────────────────────────────────────────┐  │  red card (1611 FlowLowWarning, SHEET body)
│  │ ⚠ Glukose tief: 3,6 ↘                                │  │  only in a low
│  │   Behandle zuerst das Tief. Der Rechner              │  │
│  │   berücksichtigt es, feste Mengen nicht.             │  │
│  └──────────────────────────────────────────────────────┘  │
│                  (G) 15 g  →  (T) 0,45 IE                  │  AAPS counts the low
│ 1,50 IE Essen − 0,76 IE Glukose − 0,30 IE aktiv, gerundet  │  1,50 − 0,76 − 0,30 = 0,44, shown 0,45
│               Letzter Bolus 1,00 IE vor 3 h                │
│                                                            │
│  −          15 g       30 g       45 g                 +   │
│              ‾‾‾‾                                          │
│     ━━━━━━━━━━━━━━━──────────────────────────────────      │
│                                                            │
│  ⌃ Mehr    (▓▓▓▓▓▓▓▓▓▓ Nur 15 g KH eintragen ▓▓▓▓▓▓▓▓▓▓▓)  │  safe action under the thumb
╰────────────────────────────────────────────────────────────╯  Mehr, row 1: "Insulin 0,45 IE prüfen" (two taps, never a lock)

M1  Mehr at 45 g (the sheet grows on purpose: full height, top = capsule bottom + 8)
╭────────────────────────────────────────────────────────────╮
│                            ────                            │
│  Mehr                                                   ✕  │  header: page title + ✕
│                                                            │
│                  (G) 45 g  →  (T) 4,00 IE                  │  the number element stays
│ 4,50 IE Essen + 0,76 IE Glukose − 1,25 IE aktiv, gerundet  │
│             Letzter Bolus 1,00 IE vor 42 Min.              │
│                                                            │
│  ∑   So rechnet AAPS                                   ›   │  rows 56 dp: icon 20, 16 sp, no boxes
│  ⌨   Genau eingeben                                    ›   │
│  (G) Nur KH eintragen · 45 g                           ›   │
│  ⚙   Anpassen                                          ›   │
│  ✎   Pen-Dosis erfassen                                ›   │  quiet but reachable
│  ▦   Ganzer AAPS-Rechner                               ›   │  quiet but reachable
│                                                            │
│  ⌄ Zurück  (██████████████ 4,00 IE prüfen ██████████████)  │  the primary is unchanged
╰────────────────────────────────────────────────────────────╯
```

### 23.4 Layout and dp

All content is bottom-anchored. The free space ("air") sits between the header and the number. Nothing under the thumb moves (E3): anything that grows, grows upwards.

| Band | Font 1,0 | Font 1,3 |
|---|---|---|
| Grabber (FlowFrame) | 20 | 20 |
| Header | 48 | 56 |
| **Top stack** | **68** | **76** |
| Air (cue zone inside it) | 20 … 136 | 20 … 136 |
| Number line (§23.30: before 64 / 70) | 57 | 63 |
| Gap (§23.30: before 4) | 14 | 14 |
| Quiet text, 3 lines reserved | 57 | 74 |
| Gap (§23.30: before 20) | 17 | 17 |
| Wertleiste | 64 | 64 |
| Helper slot | 20 | 24 |
| Gap | 16 | 16 |
| Dock (DockRow 6 + 56 + 6) | 68 | 68 |
| Bottom padding | 12 | 12 |
| **Bottom stack** | **325** | **352** |

| Item | Value |
|---|---|
| Side gutters | 16 dp (FlowFrame). Content width W = 352 at 384 dp, 380 at 412 dp. |
| Tabs | Width W − 48. Weights 0,58 / 0,42, so 176 / 128 dp at 384. Icon 20 dp + 8 dp gap. Label 16 sp Medium with FitText down to 13 sp. ≥ 12 dp from the label to the tab edge on both sides. |
| Tab underline | 3 dp, radius 1,5. Width = icon + label + 8. Its bottom is the header's bottom. |
| ✕ | 24 dp glyph in text2, target 48 × 48, at the header's right edge. |
| Air | `AIR_MAX` 136, `AIR_MIN` 20. The cue stack sits 8 dp below the header and 12 dp above the number line. |
| Number line, carbs | The arrow "→" (20 sp, text3) is centred at 34 % of W (x 120 at 352). Grams group right-aligned to 12 dp before the arrow: fork 20 dp text2 · 4 · grams 26 sp Medium tabular · 2 · "g" 16 sp text2. IE group left-aligned from 12 dp after the arrow: drop 26 dp blue · 4 · number 50 sp Medium tabular blue · 6 · "IE" 20 sp Medium blue. First baselines aligned. Before the polish (§23.30): arrow 22 sp, fork 22 dp, grams 30 sp SemiBold, "g" 18 sp, drop 30 dp, number 56 sp SemiBold, 4 dp, "IE" 22 sp SemiBold. |
| Number line, insulin | Centred: drop 26 dp · 4 · number 50 sp Medium · 6 · "IE" 20 sp Medium, all blue (before: 30 dp, 56 sp SemiBold, 4 dp, 22 sp SemiBold). The number is text3 at 0,00. |
| Numerals at large font | `cappedSp`: the numbers grow only up to font 1,15. With Compose's non-linear font scaling they end up smaller at 1,3 than at 1,0 (the IE number's digits 36 dp at 1,0, 32 dp at 1,3; §23.30, open point §23.26 item 11). |
| IE slot words | 20 sp text2: "kein Insulin nötig", "💧 Korrektur 1,25 IE", "erst Glukose". |
| IE slot pending | "…" at 36 sp, text3 (before 40 sp). |
| Quiet text | 14 sp, 19 sp line height, centred. Words in text2, amounts in text2 Medium (one quiet colour, the weight marks the numbers; before: text, regular weight, §23.30). Apart from the amber words, the one exception is the glucose fact ("7,4 ↗", only while the sheet covers the hero, §23.5): it stays in text ink on purpose, because it stands in for the covered glucose hero. 3 lines reserved, top-aligned under the number. Breaks only at " + ", " − ", " = ", " · ", ", " before "gerundet"/"gekappt", with NBSP inside each term. 12 sp only if a single term is wider than the line. More than 3 lines grow the block upwards by whole lines. |
| Wertleiste | 64 dp tall. End zones 56 × 64 with "−"/"+" at 28 sp Medium text2 (text3 when off). Track zone W − 112 (240 at 384, 268 at 412). |
| Gauge | 6 dp (8 dp while touched), radius 3, y 46–52 inside the Wertleiste, inset 8 dp in the track (224 dp at 384). Base hair2, fill in the mode ink. Insulin: one segment per IE with 4 dp gaps. Amber end cap 3 × 14 dp at a wall. |
| Grip | 3 strokes of 2 × 16 dp, 6 dp apart, at the track centre, y 16–32. |
| Start words | 17 sp SemiBold text2 in the track zone under the gauge (y 16–64; the gauge line at y 12). Carbs: each word centred at its value (x = inset + w · g / max), its ≥ 48 × 48 target kept inside the track. Insulin: one centred row "0,50 IE · 1,00 IE" (targets ≥ 72 × 48), never on the gauge (§23.29 F2). Chosen word: mode ink plus a 2 dp underline 4 dp below the baseline. |
| Helper slot | 13 sp / 18 sp, 1 line reserved, centred. 12 sp only for an unbreakable phrase. |
| Dock | "⌃ Mehr": 20 dp chevron + 6 + "Mehr" 16 sp Medium text2, target ≥ 96 × 56. Then a 12 dp gap and the primary: 56 dp, radius 28, FitText 17 sp down to 11 sp, maxLines 2, inner padding 20. |
| Cue cards | Low: today's `LowWarningCard` (redSoft, 1,5 dp red border, ⚠, title 15 sp, body 14 sp). Old glucose: the same metrics in amberSoft and amber. 8 dp between cue items. |
| Hints line | 13 sp SemiBold amber, centred. Wraps and is never cut. |
| Mehr rows | 56 dp (60 at 1,3). Icon 20 dp in the mode ink or text2, 16 dp gap, label 16 sp text, chevron 20 dp text3. No dividers. |
| Details | Result 28 sp SemiBold blue. Equation rows ≥ 48 dp: sign in a 16 dp column, amount 16 sp tabular right-aligned in 88 dp, word 16 sp, sub-line 13 sp text2. |

Wireframe C1 at 776/1,0, y relative to the sheet top 264:
- header 20–68, air 68–187;
- number 187–251 (absolute 451–515);
- quiet 255–312, Wertleiste 332–396, helper 396–416;
- dock 432–500, primary 438–494 (absolute 702–758);
- from the Wertleiste's bottom to the primary is 42 dp (≥ 24 dp, `CONTROL_TO_PRIMARY`).

### 23.5 Where the sheet sits (fixes "slices the home and changes height")

Rule (`SheetBGeometry`, grid 4 dp):
- `topCalm = snap4(heroBottom + 12)`, where `heroBottom` is the bottom of Calm home's hero block, up to and including its line under the number (`CalmTags.HERO` / `CalmTags.META`).
- `top = max(topCalm, H − (topStack + bottomStack + AIR_MAX))`.
- When the content needs more than `H − topCalm` (cue, hints, block growth or a user page), the sheet covers the hero: at **content height** when Calm home's band between the capsule and the hero is empty (`top = min(H − needed, heroTop)`, on the grid, §23.29 F6), else **full height**: `top = capsuleBottom + 8`, where `capsuleBottom` is the bottom of row 1, `CalmTags.ROW1`. The capsule stays readable (V2). Mehr and Details are always full height.
- So the sheet either leaves the whole hero visible or covers all of it. It never cuts the number.
- While the sheet covers the hero, the quiet text's facts segment starts with the glucose and its arrow ("7,4 ↗ · …"), so glucose stays visible.
- The sheet grows only on purpose (cue, hints, block growth, user pages), animated over 200 ms (instant with reduced motion).
- It never shrinks while open. The one exception: leaving Mehr, Details or Genau returns it to the main page height.
- Switching tabs never changes the height: both tabs reserve the same bands, and the air is sized for the larger of the two tabs' cue stacks (the other tab's cues are measured, never drawn or read, §23.29 F3). The placement belongs to the open sheet, not to the view: a value, a word, a step or a tab never resets it.

| Set | heroBottom | topCalm | Top | Height | Air (calm) | Cue capacity (air − 20) |
|---|---|---|---|---|---|---|
| 384 × 776, 1,0 | 251 | 264 | 264 | 512 | 119 | 99 |
| 384 × 745, 1,0 | 251 | 264 | 264 | 481 | 88 | 68 |
| 384 × 776, 1,3 | ≈ 275 | 288 | 288 | 488 | 60 | 40 |
| 384 × 745, 1,3 | 274,5 | 288 | 288 | 457 | 29 | 9 |
| 412 × 836, 1,0 (S24 at small zoom) | 251 (to measure) | 264 | 307 | 529 | 136 | 116 |

Notes on the table:
- **Measured values:** heroBottom 251 at 776/1,0 and 745/1,0; capsule bottom 51 at 1,0 and 75 at 1,3 DE.
- **Assumed values:** DE 776/1,3 is taken to be like 745/1,3. The render test measures every value and asserts the rule (23.23).
- **Full-height top:** 59 at 1,0 and 83 at 1,3.
- **Which cue fits:**
  - The low card (about 80–90 dp, measured) fits only at 776/1,0.
  - The old-glucose card (about 67 dp) fits at 1,0.
  - Everything else goes full height. This happens only in a state, never in the calm state (P1: "Why does the whole home vanish?").
- **Scrim:** `SheetBColors.scrim` is `FlowColors.scrim` at 37 % alpha, not the 62 % of 0x9E. A rules test asserts that the capsule text keeps ≥ 4,5 : 1 contrast over it in the dark, light and night palettes (V2).

### 23.6 Palette tokens

| Token | Use in B calm |
|---|---|
| `surface` | the sheet |
| `text` | grams; the carbs tab ink (underline, gauge fill, chosen word); amounts in the quiet text; the NEUTRAL primary's fill |
| `text2` | quiet words; unselected tab; fork icon; ✕; "⌃ Mehr"; start words; ± |
| `text3` | arrow; "…"; values at 0; the grip at rest; ± when off; Mehr chevrons |
| `blue` | insulin only: drop icon, IE number and unit, insulin tab ink, segment fill, the PRIMARY fill |
| `FlowColors.onBlue` | the PRIMARY's ink |
| `surface` as ink | the NEUTRAL primary's ink |
| `hair2` | gauge base; the dashed border of the DISABLED primary |
| `amber`, `amberSoft` | state cues only: near max, wall, "nicht gezählt", "gekappt", hints line, old-glucose card |
| `red`, `redSoft` | the low card only |
| `SheetBColors.scrim` | the home behind the sheet |

`surface2`, `hair` and `blueSoft` are not used in the calm state. The dark, light and night palettes use the same tokens.

### 23.7 Header

- **Tabs:** "🍴 Kohlenhydrate" and "💧 Insulin" (`kusi_wiz_tab_carbs` / `_insulin`).
  - Selected: label in text plus the 3 dp underline in the tab's ink (text for carbs, blue for insulin).
  - Unselected: text2. The drop icon is always blue and the fork icon is always text2.
- **Tab switch:** a tap clears the value of the tab you leave, so what you see is what you set. Nothing is given.
- **No swipe between tabs:** horizontal drags belong to the Wertleiste.
- **✕:** closes the sheet. Its a11y label is "Schließen. Es wurde nichts abgegeben." ("Noch nichts abgegeben" is no longer a visible line; S6 still says it.)
- **Sub-pages:** the header shows the page title (16 sp SemiBold) and the ✕. The tabs come back with "⌄ Zurück". The number line keeps the mode clear (icon, unit, colour).

### 23.8 Number element

**The number line.** It shows the grams (carbs tab) and the IE slot. The IE slot has exactly these states (`IeSlot`):

| IE slot | When |
|---|---|
| **Pending "…"** | The finger is down, or the 500 ms settle has not passed, or there is no result yet, or the result was computed for other grams, or for a glucose value older than the newest one the sheet shows (a new reading while open). |
| **Number** `insulinAfterConstraints` | The result matches the shown grams and glucose, and it is > 0. |
| **"kein Insulin nötig"** | The result is 0 at grams > 0, or at 0 g with no correction. |
| **"💧 Korrektur 1,25 IE"** (words, not big blue) | 0 g, and the 0-g calculator gives > 0. It is never offered as the primary (P1 on E3: "My loop is already doing that"). |
| **"erst Glukose"** | `InsulinFlowModel.sensorMissing`, and the user has not chosen "Ohne Glukose rechnen". |

**No stale number, ever.** The prototype's dimmed old number is gone. On the insulin tab, the number is the user's own value, so it follows the finger live: nothing is computed, so nothing can go stale.

**Quiet text** (`QuietText`) is one text made of two segments: reasons, then facts. The facts segment is kept whole and starts a new line whenever the two segments do not fit on one. The active insulin (IOB) appears **exactly once per tab**.

| Tab and state | Reasons segment | Facts segment |
|---|---|---|
| Carbs, result shown, IOB counted | the summing line (23.9), IOB inside it as "− 1,25 IE aktiv" | "Letzter Bolus 1,00 IE vor 42 Min." or "Heute noch kein Bolus" |
| Carbs, IOB not counted (useIOB off, or clamped) | the summing line without "aktiv" | "1,25 IE aktiv, nicht gezählt" (amber) · "Letzter Bolus …" |
| Carbs, counted IOB is 0,00 | the summing line (the 0 term dropped) | "0,00 IE aktiv · Letzter Bolus …" |
| Carbs, pending, dragging or "erst Glukose" | (none) | "1,25 IE aktiv · Letzter Bolus 1,00 IE vor 42 Min." |
| Insulin, any state | "Feste Menge, ohne Rechner" · "Rechner jetzt: kein Insulin / 1,25 IE / erst Glukose / rechnet …" (the 0-g answer for the newest reading only, §23.29 F4) | "1,25 IE aktiv · Letzter Bolus 1,00 IE vor 42 Min." (worded as on the carbs tab) |
| Either tab, sheet covers the hero | as above | prefixed with the glucose and arrow: "7,4 ↗ · …" |

- The real IOB is `CalmHomeState.facts.iob`, the same source as A's FactsLine. It shows in every state, including while dragging (X-D).
- Whether the IOB was counted is decided from the flags (`useIOB`, the positive-only clamp), not by comparing numbers. A minute of IOB decay must never print "nicht gezählt".
- The last bolus time uses today's `agoText`.

### 23.9 The summing line: `WizardReasons` (X-A, V1)

`WizardReasons.of(state: WizardDialogUiState, realIob: Double, positiveIobOnly: Boolean = false)` is a pure display model. It mirrors `core/objects/.../wizard/BolusWizard.kt:228–298` exactly:

- **scaled** = Glukose (`insulinFromBG`) + Trend (`insulinFromTrend`) + Essen (`insulinFromCarbs`) + KH aktiv (`insulinFromCOB`);
- **aktiv** = −(`insulinFromBolusIOB` + `insulinFromBasalIOB`). In AAPS 4 these fields hold the active insulin as a **positive** number (BolusWizard.kt:244–248, copied unchanged by WizardDialogViewModel.kt:510–511). With `positiveIobOnly` and a negative sum, the term is 0 and shown as not counted;
- **unscaled** = aktiv + Korrektur (`insulinFromCorrection`);
- **raw** = scaled × p / 100 + unscaled, with p = the percentage the VM passes as `percentageCorrection`. The wired build verifies this (R10);
- **total**: if raw < 0 it becomes 0, and `carbsEquivalent` = −raw × IC. Then `Round.roundTo(total, bolusStep)` gives `totalInsulin`;
- **after cap**: `insulinAfterConstraints`. "Gekappt" shows whenever it differs from `totalInsulin` by ≥ 0,005, not only above one step as `constraintApplied` requires;
- a superbolus is not part of `calculatedTotalInsulin` in this core, and B never sets one.

**Line rules:**
1. **Fixed order:** Essen, Glukose, then Trend and KH aktiv. When both are non-zero they merge into one term, "Trend und KH aktiv" (§23.29 N5); when only one is, it is named. Then Korrektur, then **aktiv, pinned last**. Largest-remainder ordering is vetoed (V1).
2. **Every amount** is `units(|x|)`: 2 decimals + NBSP + "IE". The sign is the operator; the first term carries "−" only when it is negative.
3. **Terms** are rounded to 0,01 as computed. Terms below 0,005 are dropped, except as row 3 of the quiet text table says.
4. **p ≠ 100:** the scaled group goes in parentheses with "× 80 %".
5. **Endings:**
   - ", gerundet" when Σ shown ≠ `totalInsulin`;
   - " = −0,49 IE" when raw < 0 (the 0 is the number line's "kein Insulin nötig");
   - " = 6,24 IE, gekappt auf 6,00 IE (Max-Bolus)" when capped. The "=" value is Σ of the shown terms, so the line is arithmetically true.
6. **Details** shows every term apart, plus an exact "Rundung" term = `totalInsulin` − Σ shown.
7. **Negative IOB:** the line shows "+ 0,40 IE (aktiv −0,40 IE)".

Worked examples (Generic ABC profile: IC 10, ISF 2,5, target 5,5, max bolus 6,00, max carbs 48 g, step 0,05):

| Frame | Story | Quiet text, reasons segment | Raw → shown |
|---|---|---|---|
| B01 0 g | calm 7,4, IOB 0,90 + 0,35 | 0,76 IE Glukose − 1,25 IE aktiv = −0,49 IE | −0,49 → kein Insulin nötig (carbsEquivalent 4,9 g) |
| B02 45 g | calm | 4,50 IE Essen + 0,76 IE Glukose − 1,25 IE aktiv, gerundet | 4,01 → 4,00 |
| B04 42 g | calm | 4,20 IE Essen + 0,76 IE Glukose − 1,25 IE aktiv, gerundet | 3,71 → 3,70 |
| B05 48 g | calm | 4,80 IE Essen + 0,76 IE Glukose − 1,25 IE aktiv, gerundet | 4,31 → 4,30 |
| B06 48 g | limit 9,6, IOB 0,20 | 4,80 IE Essen + 1,64 IE Glukose − 0,20 IE aktiv = 6,24 IE, gekappt auf 6,00 IE (Max-Bolus) | 6,24 → 6,25 → 6,00 |
| B07 0 g | correction 11,8 | 2,52 IE Glukose − 1,25 IE aktiv, gerundet | 1,27 → 1,25 (words "Korrektur 1,25 IE") |
| B08 30 g | percent80 | (3,00 IE Essen + 0,76 IE Glukose) × 80 % − 1,25 IE aktiv, gerundet | 1,758 → 1,75 |
| B09 45 g | iobOff | 4,50 IE Essen + 0,76 IE Glukose, gerundet (facts: "1,25 IE aktiv, nicht gezählt") | 5,26 → 5,25 |
| B10 30 g | negativeIob −0,40 | 3,00 IE Essen + 0,76 IE Glukose + 0,40 IE (aktiv −0,40 IE), gerundet | 4,16 → 4,15 |
| B17 15 g | low 3,6, IOB 0,30 | 1,50 IE Essen − 0,76 IE Glukose − 0,30 IE aktiv, gerundet | 0,44 → 0,45 |
| B19 45 g | lowWhileOpen, before (4,4) | 4,50 IE Essen − 0,44 IE Glukose − 1,25 IE aktiv, gerundet | 2,81 → 2,80 |
| B20 45 g | lowWhileOpen, after (3,8) | 4,50 IE Essen − 0,68 IE Glukose − 1,25 IE aktiv, gerundet | 2,57 → 2,55 |
| B28 45 g | fallingFast 6,8 | 4,50 IE Essen + 0,52 IE Glukose − 1,25 IE aktiv, gerundet | 3,77 → 3,75 |

Estimated widths at 14 sp (Roboto advances), against a 352 dp line:
- the B02 sum is about 341 dp, so it fits one line at 1,0 and wraps at 1,3;
- the insulin tab's two label parts are 205 + 156 dp, so they take 2 lines;
- B06, B08 and B09 take 2 lines plus the facts line.

### 23.10 Wertleiste (bare value bar)

(Build 1615 changes the gearing to 7 dp a step and the lift's undo to at most two steps: §25.1.)

- **ValueBar rules are unchanged:**
  - pitch 12 dp, first step 10 dp, hysteresis 4 dp;
  - lift-off undo within 100 ms, settle 500 ms;
  - repeat after 500 ms, then every 200 ms;
  - direction lock 1,5 : 1;
  - no momentum, no fling, no tap-to-jump.
  - `WizardScale` steps are unchanged.
- **The drag surface is the track zone only.** The digits are never a drag surface (V3), and the number is not a control (no keypad on tap: P1 on E2).
- **New rule: a touch that starts in an end zone is tap or hold only, never a drag.** Tap = one step; hold = repeat. A drag that starts on a start word is a drag: the word's click is cancelled at the first step. A tap on a word sets that value (X1 semantics: choosing never gives). A tap elsewhere on the track does nothing. One gesture detector on the track decides tap or drag; the words carry their own a11y nodes.
- **Start words:** shown whenever the finger is up, under the gauge (carbs at their values, insulin as one row, §23.29 F2); while the finger is on, the grip shows in their place.
  - Carbs: 15 g · 30 g · 45 g, filtered to ≤ the max carbs. No dead word: 60 g is dropped. A's chip set stays 15/30/45/60.
  - Insulin: today's `QuickAmountRules` nominals 0,50 IE · 1,00 IE. Above max: not offered. `Disabled(reason)`: no words, and the reason goes in the helper slot. `Hidden`: no words.
- **Gauge:**
  - Carbs: a continuous fill, grams / max carbs, in text ink.
  - Insulin: one segment per whole IE up to the max. At most 10 segments, by the `MagnitudePips` rule; this merges §10.3's pips into the track, so there is no pips row. Segments fill blue, and turn amber from `KusiConfirmBuilder.NEAR_MAX_FRACTION` (0,8) × max.
  - 0,50 is half a blue segment; 5,00 is five amber segments plus amber words. They differ by far more than their digits (R3/R4).
  - At either wall: an amber end cap, "+" in text3, and the `Reject` haptic.

### 23.11 Helper slot

The helper slot shows one line, by priority, and is empty in the calm state:
1. **Wall:**
   - carbs: "Stopp: AAPS nimmt höchstens 48 g auf einmal." (`kusi_wiz_wall_carbs`);
   - insulin: "Stopp: dein Max-Bolus ist 6,00 IE." (`kusi_wiz_wall_insulin`).
   - Amber, polite live region, spoken once per push.
2. **Near max (insulin):** "Nahe deinem Max-Bolus (6,00 IE)." Amber.
3. **Quick amounts off:** "Schnellmengen aus: Glukose fällt schnell." (`kusi_wiz_chips_off`). text2.
4. **Genau page only, the range:** "0 bis 48 g" / "0 bis 6,00 IE (dein Max-Bolus)" (`kusi_wiz_range_*`). text2.

### 23.12 Cue zone (state-only, inside the air)

The cue zone is a stack inside the air, 12 dp above the number. In this order:
1. **The low card.** Today's `FlowLowWarning` and `LowWarningCard`:
   - carbs tab: `FlowLowBody.SHEET` ("Behandle zuerst das Tief. Der Rechner berücksichtigt es, feste Mengen nicht.");
   - insulin tab: `FIXED` ("… Diese Menge berücksichtigt es nicht.", V5/X-C);
   - `SHEET_NO_GLUCOSE` and `BEFORE` exactly as in 1611.
   - It shows only in a low and is never a lock.
2. **The old-glucose card** (amber, new `OldGlucoseCard` in ui/wizard), shown when `sensorMissing`:
   - title "Glukose 23 Min. alt: 7,4 um 14:09", or "Keine Glukose vom Sensor";
   - body, on the carbs tab only: "Der Rechner braucht einen frischen Wert.";
   - insulin tab: the title only;
   - actions: the primary "Fingerstich eingeben" (→ today's S1-F) and the first Mehr row, "Kein Messgerät? Ohne Glukose rechnen" (`kusi_ins_no_meter`).
3. **The hints line**, carbs tab only (V5/X-B: never behind Mehr):
   - today's `InsulinFlowModel.chips` with CobCounted only from 1 g;
   - minus `IobNotCounted`, which goes into the quiet text so the IOB appears once;
   - plus one new chip, "Glukose fällt schnell, Trend nicht gezählt": the same falling-fast rule as `QuickAmountRules`, shown when `useTrend` is off;
   - after a fingerstick or "ohne Glukose", today's Fingerstick and WithoutGlucose chips carry the state.

### 23.13 Dock

The dock has two parts: "⌃ Mehr" on the left (it becomes "⌄ Zurück" on sub-pages) and the primary. B draws its own `SheetBButton`, so `FlowKit.FlowButton` stays untouched. Its styles are PRIMARY (blue / onBlue), NEUTRAL (fill `text`, ink `surface`) and DISABLED (surface + dashed hair2, words always).

| Situation | Primary label | Style |
|---|---|---|
| Value 0 (either tab; also 0 g with a correction) | Menge wählen | DISABLED |
| Finger on the Wertleiste | Loslassen, dann prüfen | DISABLED |
| Carbs: IE slot pending | AAPS rechnet … | DISABLED |
| Carbs: result > 0, no low | 4,00 IE prüfen | PRIMARY |
| Carbs: result 0 at grams > 0 | 5 g KH eintragen | NEUTRAL |
| Carbs: low and grams > 0 | **Nur 15 g KH eintragen** (the insulin path becomes the first Mehr row, in blue) | NEUTRAL |
| Carbs: glucose old or missing | Fingerstich eingeben | NEUTRAL |
| Insulin: value > 0 (also in a low; the red card warns) | 1,00 IE prüfen | PRIMARY |

**Role-change lockout.** When the primary's role changes without a user action, the dock ignores taps for 800 ms (`ROLE_LOCK_MS`) after the new role appears. Examples: a low arrives, glucose goes old, a new reading changes the answer. A polite live region says "Glukose tief. Die Taste heißt jetzt: Nur 45 g KH eintragen." Role changes the user causes (drag, word, tab) are not locked out.

### 23.14 Mehr, So rechnet AAPS, Genau

**Mehr page** (M1):
- The header shows the title "Mehr" and the ✕.
- The number element stays visible, then come the text rows and the unchanged primary.
- The sheet grows on purpose (usually to full height) and scrolls with FlowBody's MORE_BELOW cue at 1,3.

| Row | Carbs tab | Insulin tab | Shown when |
|---|---|---|---|
| "Insulin 0,45 IE prüfen" (blue drop and label) | 1st | – | low, grams > 0, result > 0 |
| "Kein Messgerät? Ohne Glukose rechnen" | 1st | – | glucose old or missing |
| So rechnet AAPS | ✓ | ✓ (the calculator now, at 0 g) | a result exists |
| Genau eingeben | ✓ | ✓ | always |
| Nur KH eintragen · 45 g | ✓ | – | grams > 0, result > 0, no low |
| Korrektur 1,25 IE prüfen | ✓ (at 0 g) | ✓ | the 0-g calculator gives > 0 |
| Anpassen | ✓ | – | always (today's S3; wired build) |
| Pen-Dosis erfassen | ✓ | ✓ | always |
| Ganzer AAPS-Rechner | ✓ | ✓ | always |

**So rechnet AAPS** (Details), sum first:

```text
4,00 IE für 45 g

   4,50 IE   Essen      45 g ÷ 10 g/IE
 + 0,76 IE   Glukose    7,4 über Ziel 5,5 · ISF 2,5
 − 1,25 IE   aktiv      Bolus 0,90 + Basal 0,35
 − 0,01 IE   Rundung    auf 0,05-IE-Schritte
 = 4,00 IE

Was AAPS mitrechnet
 gezählt        Glukose, aktives Insulin
 nicht gezählt  Trend ↗, KH aktiv 30 g
```

The page also shows, when they apply:
- a "Zwischensumme × 80 %" row;
- a "Korrektur" row;
- "gekappt auf 6,00 IE · Max-Bolus" in amber;
- at raw < 0: "= −0,49 IE → 0,00 IE" and "Das aktive Insulin reicht für 4,9 g KH mehr.".

Then the rows Anpassen and Ganzer AAPS-Rechner. There are no boxes and no dividers. The confirm screen S6 stays unchanged and still carries the full breakdown.

**Genau eingeben** (both tabs):
- The number line becomes the field: a caret plus a 2 dp underline in the mode ink under the grams or the IE number.
- The helper shows the range.
- `CalmKeypad` takes the Wertleiste's place, with the same clamp and wall words as A's `ExactPanel`.
- The dock reads "⌄ Zurück" plus the primary.
- On the insulin tab, the value hands off as Own(x).
- The eating-soon temp target stays on Calm home's Ziel sheet (X10).

### 23.15 Every state (render frames)

The stories are from `CalmWizardFixtures`. "Calm" = 7,4 ↗, IOB 0,90 + 0,35, COB 30 (not counted), last bolus 1,00 IE 42 min ago. The locked view S9 and the confirm screen S6 are unchanged and not re-rendered.

| Frame | State | Number element | Wertleiste / helper | Cue | Primary |
|---|---|---|---|---|---|
| B01 | carbs_open_0g (tap) | 0 g → kein Insulin nötig; −0,49 sum | words, empty gauge | – | Menge wählen (off) |
| B02 | carbs_45g_word | 45 g → 4,00 IE | "45 g" chosen | – | 4,00 IE prüfen |
| B03 | carbs_dragging_42g | 42 g → …; facts only | grip, 8 dp gauge | – | Loslassen, dann prüfen |
| B04 | carbs_settled_42g | 42 g → 3,70 IE | grip at rest | – | 3,70 IE prüfen |
| B05 | carbs_wall_48g | 48 g → 4,30 IE | amber cap; wall words | – | 4,30 IE prüfen |
| B06 | carbs_capped_48g (limit) | 48 g → 6,00 IE; "gekappt" in amber | carbs wall words | – | 6,00 IE prüfen |
| B07 | carbs_0g_correction (11,8) | 0 g → 💧 Korrektur 1,25 IE (words) | words | – | Menge wählen (off); Mehr row "Korrektur 1,25 IE prüfen" |
| B08 | carbs_percent80_30g | 30 g → 1,75 IE; "× 80 %" | "30 g" chosen | hints line (80 %) | 1,75 IE prüfen |
| B09 | carbs_iob_off_45g | 45 g → 5,25 IE; "nicht gezählt" in amber | – | – | 5,25 IE prüfen |
| B10 | carbs_negative_iob_30g | 30 g → 4,15 IE | – | – | 4,15 IE prüfen |
| B11 | insulin_open_0 (long press) | 0,00 IE (text3); label · Rechner jetzt · facts | 0,50 · 1,00 IE, 6 empty segments | – | Menge wählen (off) |
| B12 | insulin_word_1_00 | 1,00 IE | "1,00 IE" chosen, 1 segment | – | 1,00 IE prüfen |
| B13 | insulin_dragging_1_35 | 1,35 IE (live) | grip, 1,35 segments | – | Loslassen, dann prüfen |
| B14 | insulin_near_max_5_00 | 5,00 IE | 5 amber segments; near-max words | – | 5,00 IE prüfen |
| B15 | insulin_wall_6_00 | 6,00 IE | 6 amber, cap; wall words | – | 6,00 IE prüfen |
| B16 | insulin_quick_off_falling_fast (6,8 ⇊) | 0,00 IE | no words; "Schnellmengen aus: Glukose fällt schnell." | – | Menge wählen (off) |
| B17 | carbs_low_15g (3,6 ↘) | 15 g → 0,45 IE | "15 g" chosen | red card, SHEET | **Nur 15 g KH eintragen** (neutral) |
| B18 | insulin_low_0_50 | 0,50 IE | as `QuickAmountRules` returns | red card, FIXED | 0,50 IE prüfen (blue) |
| B19 | carbs_low_while_open_before (4,4) | 45 g → 2,80 IE | – | – | 2,80 IE prüfen |
| B20 | carbs_low_while_open_after (3,8) | 45 g → 2,55 IE (after "…") | – | red card | Nur 45 g KH eintragen, 800 ms lockout |
| B21 | carbs_old_glucose_45g | 45 g → erst Glukose; facts only | – | amber card | Fingerstich eingeben (neutral) |
| B22 | insulin_old_glucose | 0,00 IE; "Rechner jetzt: erst Glukose" | words | amber title | Menge wählen (off) |
| B23 | mehr_carbs_45g | as B02 | rows | – | 4,00 IE prüfen |
| B24 | details_carbs_45g | sum first | – | – | 4,00 IE prüfen |
| B25 | genau_carbs_42g | field "42 g" → 3,70 IE | keypad; range | – | 3,70 IE prüfen |
| B26 | genau_insulin_1_35 | field "1,35 IE" | keypad; range | – | 1,35 IE prüfen |
| B27 | mehr_insulin | as B11 | rows | – | Menge wählen (off) |
| B28 | carbs_falling_fast_45g (6,8 ⇊) | 45 g → 3,75 IE | – | hints line "Glukose fällt schnell, Trend nicht gezählt" | 3,75 IE prüfen |

### 23.16 Interactions and haptics

- **Open:**
  - A tap on Calm home Insulin opens Kohlenhydrate; a long press opens Insulin. The value starts at 0.
  - The slide-in and its lockout are unchanged.
  - The long press gets a TalkBack custom action on the Calm home button, "Insulin-Tab öffnen" (wired build; until the review fixes it read "Insulin-Menge direkt"). This is a Calm home hook for the wired build.
- **Tabs:** tap only. The value of the tab you leave is cleared.
- **Wertleiste:** see 23.10.
- **Primary:** `Review(handOff)` → prepare → S6 → hold of about 1 s, all unchanged (23.19). Nothing else on the sheet ever gives insulin.
- **Mehr / Zurück:**
  - system Back on a sub-page goes to the main page; on the main page it closes the sheet;
  - ✕ and a scrim tap close the sheet; nothing is given.
- **New glucose while open:**
  - the IE slot goes to "…" and the host recalculates for the same grams (wired build);
  - until then the primary is "AAPS rechnet …";
  - the low card and old-glucose card come and go with the data;
  - if the wired host cannot recalculate, `FlowLowBody.BEFORE` applies and the IE slot stays "…".
- **Haptics:** as §12, plus:
  - a word tap gives the button's own click;
  - an end-zone hold gives one `SegmentFrequentTick` per step;
  - a wall gives `Reject` once per push;
  - a role change gives no haptic; the words and the live region carry it.

### 23.17 Accessibility

- **Order:** header → cue → number element → Wertleiste ("−", words, track, "+") → helper → Mehr → primary.
- **Tabs:** `selectableGroup`, each tab `Role.Tab` with `selected`. ✕ is `Role.Button` with "Schließen. Es wurde nichts abgegeben."
- **Number element:** one merged node with spoken units ("4,00 Einheiten"). Its polite live region updates only when the IE slot settles to a number or words, never on "…" and never per step.
- **Track:** one node.
  - contentDescription `kusi_wiz_bar_carbs_a11y` / `_insulin_a11y`;
  - stateDescription `kusi_wiz_bar_state_a11y` ("45 Gramm, 0 bis 48 g");
  - range info;
  - `setProgress` makes exactly one step and never a jump (R10-8).
- **Words, ±, Mehr:**
  - words are buttons, "15 g wählen"; hidden words are hidden from TalkBack too;
  - ± use `kusi_wiz_minus_a11y` / `kusi_wiz_plus_a11y`;
  - Mehr reads "Mehr: So rechnet AAPS, Genau eingeben, Pen-Dosis, Ganzer AAPS-Rechner".
- **Primary:** `kusi_ins_review_a11y`, unchanged. Disabled states are read as "nicht verfügbar".
- **Live regions:** the cue cards and the helper are polite live regions.
- **Font 1,3:**
  - numerals use `cappedSp` (1,15); with Compose's non-linear font scaling they end up smaller at 1,3 than at 1,0 (measured, §23.30);
  - labels use FitText with floors: tabs 13 sp, primary 11 sp, maxLines 2;
  - the quiet text is never truncated;
  - the tab margin stays ≥ 12 dp, measured;
  - the f130 sets render at 776 and 745 dp.
- **Wet finger:** every target is ≥ 48 dp; the end zones are tap or hold only; hysteresis and lift-off undo apply; the open lockout and the role-change lockout (800 ms) block stray taps.
- **Reduced motion:** growth and the cross-fades are instant.

### 23.18 Limits

- **Carbs:** 0 … AAPS max carbs (48 g in the fixtures). At the top: wall words, the amber cap and `Reject`. Words above the max are not offered.
- **Insulin:**
  - 0 … the applied max bolus (6,00), from the same source as today;
  - amber from 0,8 × max with words;
  - a hard wall at the max with words;
  - at most 10 segments.
- **Carbs result above the max bolus:** AAPS caps it. The quiet text says "gekappt auf 6,00 IE (Max-Bolus)", and the number is `insulinAfterConstraints`.
- **Genau:** A's `ExactPanel` clamp and words.
- **Prepare:** AAPS still checks everything at prepare, unchanged.

### 23.19 Hand-off (no new dose path)

| Trigger | `WizardHandOff` | Route (today's) |
|---|---|---|
| "x IE prüfen" on the carbs tab, or Mehr "Insulin x IE prüfen" in a low | `Calculator(g)` | FlowIntent.Wizard → prepare → S6 → hold |
| "x IE prüfen" on the insulin tab, value from a word, not moved | `Quick(nominal)` | FlowIntent.Quick |
| "x IE prüfen" on the insulin tab, any other value (moved or Genau) | `Own(x)` | FlowIntent.Own |
| Mehr "Korrektur x IE prüfen" | `Calculator(0)` (`WizardHandOff.correction()`, X2) | FlowIntent.Wizard |
| "x g KH eintragen" (result 0) | today's mapping for that answer, unchanged | unchanged |
| "Nur x g KH eintragen" (low), or Mehr "Nur KH eintragen · x g" | **new** `CarbsOnly(g)` | today's carbs route (`onCarbs`). Grams carried only if P2 can do so with no core change (23.26) |
| "Fingerstich eingeben" | – | today's S1-F |
| Mehr Pen-Dosis / Ganzer AAPS-Rechner / Anpassen | `WizardAction.Pen` / `.FullCalculator` / new `.Adjust` | today's pen route / stock calculator / S3 |
| ✕, Back, scrim | `Nothing` | close |

### 23.20 Grafts and what was left out

| Graft | From | Where in B calm |
|---|---|---|
| One number line "45 g → 4,00 IE" | E1 | 23.8 |
| One quiet text, IOB once | E1 | 23.8 |
| "…" while settling | E1 | IE slot |
| Underline tabs, 0,58 / 0,42, FitText to 13 sp | E1 | 23.7 |
| Start values inside the control at value 0 | E1 | start words |
| "⌃ Mehr" + primary dock (the Calm home idiom) | E1 | 23.13 |
| Constant height (R-H1); the top never cuts the home number (R-H2) | E1 | 23.5 |
| No outlined boxes; only the primary is a shape | E2 | 23.2 + audit |
| Bottom-anchored content | E2 | 23.4 |
| Safe action under the thumb in a low, neutral fill (P5) | E2 | 23.13 |
| ✕ in the header (P6, "Where is Abbrechen?") | E2 | 23.7 |
| A pure display model for the sum, with a test | E2 | `WizardReasons` |
| Nothing under the thumb moves; growth goes upwards | E3 | 23.4, 23.5 |
| Fixed-order summing, "aktiv" pinned | E3 | 23.9 |
| Special cases for "gekappt" and total ≤ 0 | E3 | 23.9 |
| Magnitude cue | E3 pips | merged into the segmented gauge |

Left out:
- E1's tonal pill: it is a filled box;
- E1's gauge as the only magnitude cue: too weak for 0,50 vs 5,00;
- E2's full height in the calm state (P1);
- E3's largest-remainder rounding (V1);
- E3's correction offered on open (P1);
- E3's always-visible pips row;
- E2's tap-on-number keypad (P1, V3).

### 23.21 Final review → fix

| Review finding | Fix |
|---|---|
| 12 stacked rows; the lower half is 4 rows of outlined boxes | 5 elements, one box (23.2), audited per calm frame |
| IOB shown twice | Once per tab (23.8); "IOB once" audit |
| Two AAPS lines at 0 g (also B's) | One: the IE slot's words plus their sum. NowLine is gone from B. |
| Links row "Genau · Nur KH · Details" drawn as boxes | Gone. These are text rows in Mehr (23.14). |
| Dead 60 g chip | Words filtered to ≤ max carbs (23.10); rules test |
| Reasons line does not sum and has no units (`CalmWizardKit.kt:253`, `REASONS_SHOWN = 2` at :288) | `WizardReasons`: all terms, fixed order, IE on every amount, rounding/cap/≤ 0 explicit (23.9); grid test |
| Stale dimmed number while settling | IE slot "…" plus the match rule (23.8); audit |
| "Nur KH" too quiet in a low | It becomes the primary (neutral, under the thumb); insulin is the first Mehr row (23.13) |
| Sheet slices the home and changes height | 23.5: top ≥ heroBottom + 12, or full height to the capsule; constant per set; grows only on purpose |
| Details puts the sum last | Sum first (23.14) |
| B lacks Pen-Dosis and Ganzer AAPS-Rechner (X10) | Mehr rows on both tabs |
| Tab label touches its edge at font 1,3 | Weights 0,58 / 0,42, FitText to 13 sp, margin ≥ 12 dp measured. At 1,3, "Kohlenhydrate" fits at about 15 sp. |
| `StatusLine` FitText down to 9 sp (:553) | B has no StatusLine; the helper's floor is 12 sp |
| Missing renders: Genau for insulin, old glucose (S1-F), going low while open, 412 dp | B26, B21/B22, B19/B20, the B_412 set |

### 23.22 Safety rules, vetoes and must-fixes → where

| Rule | In B calm | Proof |
|---|---|---|
| Choosing a number never gives insulin | Only the primary emits `Review` | gesture test "no hand-off without the primary" |
| Give path "… prüfen" → S6 → hold unchanged | 23.19 | R10-1 |
| 2 decimals + "IE" always | `units()` everywhere, also in quiet terms, rows and Details | audit regex `\d+,\d\d IE` |
| 0,50 vs 5,00 differ by more than digits | segments, amber from 0,8, words | B12 vs B14; audit |
| No fling; hard wall with words | ValueBar unchanged; end zones tap or hold only; helper words | B05, B15; gesture test |
| Carbs vs insulin unmistakable | tab title, icon, unit, colour (blue only for insulin) | renders |
| Result and summing reasons visible before confirm | number element (23.8–23.9) | `WizardReasonsTest` |
| Anti-stacking fact visible | IOB and last bolus in every state, including dragging | audit |
| Low: red warning, never a lock; "Nur KH" strong | red card, neutral primary, insulin two taps away; the insulin tab stays blue | `SheetBRulesTest` |
| Exact entry reachable | Mehr → Genau, both tabs | B25, B26 |
| TalkBack, font 1,3, wet finger | 23.17 | f130 sets, gesture tests |
| No dosing math change; old glucose called out | display only; amber card + "erst Glukose" | R10-10; B21, B22 |
| V1 no largest remainder | fixed order, aktiv pinned, exact Rundung | `WizardReasonsTest` |
| V2 scrim keeps the capsule readable | 37 % scrim; full height stops at capsule + 8 | contrast test, geometry audit |
| V3 no dragging over the digits | the track zone is the only drag surface | gesture test |
| V4 facts never truncated | wrap by terms; 12 sp only for an unbreakable term | ClipAudit + no-ellipsis audit |
| V5 / X-B / X-C hints, insulin labels, IOB, last bolus never behind Mehr | cue zone; insulin quiet text; the FIXED low body | audit |
| X-A summing models BolusWizard | 23.9 | grid test |
| X-D real IOB in every state; "nicht gezählt" | 23.8 | B03, B09 |
| Panel on E1: Nur KH in a low, Abbrechen, weak gauge, end-zone touch | dock, ✕, segments + words, tap-only end zones | renders, tests |

### 23.23 Code changes (render-only; paths under `kusi/calmhome/src/`)

**Main code** (`main/kotlin/app/aaps/kusi/calmhome/`):

1. **`model/wizard/WizardReasons.kt` (new, pure).** `WizardReasons.of(state, realIob, positiveIobOnly)` returns a `Line`:
   - `scaled: List<Shown>`, `percent: Int?`, `scaledResult: Double?`, `correction: Shown?`;
   - `active: Counted(x) | NotCounted(realIob)`;
   - `rounding`, `total`, `raw`, `capped: Double?`, `carbsEquivalent`;
   - `enum Term { CARBS, GLUCOSE, TREND, COB, MORE, CORRECTION, ACTIVE, ROUNDING }`;
   - `details()` for the sum-first page.
2. **`model/wizard/SheetBRules.kt` (new, pure):**
   - `SheetBOpening.tab(entry)`;
   - `SheetBGeometry` (`HERO_GAP` 12, `AIR_MAX` 136, `AIR_MIN` 20, `CAPSULE_GAP` 8, grid 4, `place(…)`, the grow-only `next(…)`);
   - `QuickWords` (carbs, insulin);
   - `IeSlot`, `QuietText` (segments, IOB once);
   - `SheetBHelper` (priority);
   - `SheetBDock` (label and style matrix, `ROLE_LOCK_MS` 800);
   - `SheetBMehr` (rows per state).
3. **`model/wizard/CalmWizardRules.kt`:** add `WizardHandOff.CarbsOnly(grams: Int)`. Nothing else changes: ValueBar, scales, A's chips and `MagnitudePips` stay.
4. **`ui/wizard/CalmWizard.kt`:**
   - `ONE_SHEET` routes to `CalmSheetB`;
   - `CalmWizardView` gains `page` (MAIN, MEHR, DETAILS, EXACT), `entry`, `heroBottom`, `capsuleBottom`;
   - new actions `Close`, `OpenMehr`, `BackPage`, `QuickWord(index)`, `Adjust`, `WithoutGlucose`;
   - B's branches in `StepTwo` are removed, and B no longer calls `ModeTabs`. `ModeTabs` stays only if C uses it.
5. **`ui/wizard/CalmSheetB.kt` (new):**
   - `CalmSheetB`;
   - `SheetHeader` (`UnderlineTabs`, `CloseGlyph`, page title);
   - `CueZone` (`FlowLowWarning`, `OldGlucoseCard`, `HintsLineB`);
   - `NumberElement` (`NumberLine`, `IeSlotView`, `QuietTextView`);
   - `BareValueBar` (`EndZone`, `StartWords`, `Gauge`, `Grip`, one track gesture detector over ValueBar);
   - `HelperSlot`;
   - `SheetBDock` (`MehrText`, `SheetBButton`);
   - `MehrPage`, `SumFirstDetails`, `ExactPage` (reuses `CalmKeypad` and A's exact rules);
   - `SheetBColors`.
6. **`ui/wizard/CalmWizardKit.kt`:**
   - new `WizardTags`: `EL_HEADER`, `EL_NUMBER`, `EL_CONTROL`, `EL_MORE`, `EL_PRIMARY` (`calm_wiz_el_*`), `CLOSE`, `CUE`, `OLD_GLUCOSE`, `QUIET`, `IE_SLOT`, `GAUGE`, `HELPER`, `WORD_PREFIX`, `MEHR_ROW_PREFIX`;
   - `Modifier.wizShape(kind)`: a semantics key that the audit reads for every drawn shape (`calm_wiz_shape_*`);
   - A's and C's composables are unchanged.
7. **`ui/insulin/FlowKit.kt`:** additive only. `FlowFrame` gains two optional parameters, `sheetTop: Dp? = null` and `scrim: Color? = null`; null keeps today's behaviour. The 1611 renders must stay identical.
8. **Calm home hook (wired build only, not now):** pass `heroBottom` and `capsuleBottom` (onGloballyPositioned on `CalmTags.HERO`/`META` and `ROW1`), the long-press entry, and its TalkBack action.

**New strings** (`res/values` EN, `res/values-de` DE). All are new; reused keys are listed after the table.

| Key | DE | EN |
|---|---|---|
| kusi_wizb_close_a11y | Schließen. Es wurde nichts abgegeben. | Close. Nothing was given. |
| kusi_wizb_back | Zurück | Back |
| kusi_wizb_term_carbs / _glucose / _trend / _cob / _more / _correction / _active | %1$s Essen / Glukose / Trend / KH aktiv / Trend und KH aktiv / Korrektur / aktiv | %1$s meal / glucose / trend / active carbs / trend and active carbs / correction / active |
| kusi_wizb_term_active_negative | %1$s (aktiv %2$s) | %1$s (active %2$s) |
| kusi_wizb_rounded | gerundet | rounded |
| kusi_wizb_percent | × %1$d %% | × %1$d %% |
| kusi_wizb_capped | gekappt auf %1$s (Max-Bolus) | capped at %1$s (max bolus) |
| kusi_wizb_not_counted | %1$s aktiv, nicht gezählt | %1$s active, not counted |
| kusi_wizb_last_bolus / kusi_wizb_no_bolus | Letzter Bolus %1$s vor %2$s / Heute noch kein Bolus | Last bolus %1$s, %2$s ago / No bolus today |
| kusi_wizb_correction_words | Korrektur %1$s | Correction %1$s |
| kusi_wizb_need_glucose / kusi_wizb_calc_now_no_bg | erst Glukose / Rechner jetzt: erst Glukose | glucose first / Calculator now: glucose first |
| kusi_wizb_near_max | Nahe deinem Max-Bolus (%1$s). | Close to your max bolus (%1$s). |
| kusi_wizb_low_carbs_only | Nur %1$d g KH eintragen | Carbs only: %1$d g |
| kusi_wizb_low_insulin_row | Insulin %1$s prüfen | Check insulin %1$s |
| kusi_wizb_carbs_only_row | Nur KH eintragen · %1$d g | Carbs only · %1$d g |
| kusi_wizb_correction_row | Korrektur %1$s prüfen | Check correction %1$s |
| kusi_wizb_how / _exact / _adjust / _full_calc | So rechnet AAPS / Genau eingeben / Anpassen / Ganzer AAPS-Rechner | How AAPS calculates / Enter exactly / Adjust / Full AAPS calculator |
| kusi_wizb_old_title / kusi_wizb_no_glucose_title | Glukose %1$d Min. alt: %2$s um %3$s / Keine Glukose vom Sensor | Glucose %1$d min old: %2$s at %3$s / No glucose from the sensor |
| kusi_wizb_old_body / kusi_wizb_fs_enter | Der Rechner braucht einen frischen Wert. / Fingerstich eingeben | The calculator needs a fresh value. / Enter fingerstick |
| kusi_wizb_falling_fast_hint | Glukose fällt schnell, Trend nicht gezählt | Glucose falling fast, trend not counted |
| kusi_wizb_role_changed_a11y | Glukose tief. Die Taste heißt jetzt: %1$s. | Glucose low. The button now says: %1$s. |
| kusi_wizb_word_a11y / kusi_wizb_mehr_a11y | %1$s wählen / Mehr: %1$s | Choose %1$s / More: %1$s |
| kusi_wizb_sum_for | %1$s für %2$d g | %1$s for %2$d g |
| kusi_wizb_d_rounding / _rounding_sub | Rundung / auf %1$s-Schritte | Rounding / to %1$s steps |
| kusi_wizb_d_carbs_sub / _glucose_above / _glucose_below / _active_sub | %1$d g ÷ %2$s g/IE / %1$s über Ziel %2$s · ISF %3$s / %1$s unter Ziel %2$s · ISF %3$s / Bolus %1$s + Basal %2$s | (same in EN) |
| kusi_wizb_d_carbs_eq | Das aktive Insulin reicht für %1$s g KH mehr. | The active insulin covers %1$s g more carbs. |

Reused keys: `kusi_wiz_tab_*`, `kusi_wiz_none_needed`, `kusi_wiz_own_label`, `kusi_wiz_calc_now(_none)`, `kusi_wiz_facts(_none)`, `kusi_wiz_wall_*`, `kusi_wiz_chips_off`, `kusi_wiz_choose`, `kusi_wiz_let_go`, `kusi_wiz_wait`, `kusi_wiz_range_*`, `kusi_wiz_pen`, `kusi_wiz_bar_*_a11y`, `kusi_wiz_minus_a11y`, `kusi_wiz_plus_a11y`, `kusi_wiz_d_counted` / `_not_counted`, `kusi_ins_low_*_body`, `kusi_ins_no_meter`, `kusi_ins_no_bg_source`, `kusi_ins_review_a11y`, `kusi_calm_more`.

**Tests** (`test/kotlin/app/aaps/kusi/calmhome/`):
- **`model/wizard/WizardReasonsTest.kt` (new)**, with **`BolusWizardReference.kt`**: a test-only line-by-line mirror of BolusWizard.kt:228–298 with the line range in a comment. It runs the X-A grid:
  - p 70 / 100 / 120 × IOB −0,40 / 0 / +1,25 × useIOB on/off × correction 0 / 0,50, plus the cap, raw < 0 and positiveIobOnly.
  - Each case asserts:
    - (a) the Σ of the exact terms equals the reference raw total (to 1e-9);
    - (b) Σ shown + rounding = `totalInsulin`, and |rounding| ≤ bolusStep/2 + 0,005 per shown term, which catches a dropped term;
    - (c) the shown number = `insulinAfterConstraints`;
    - (d) "gekappt" appears exactly when after ≠ total;
    - (e) raw < 0 gives "= raw" and `carbsEquivalent` = −raw × IC.
  - A sign-convention test: with phone fields bolus +0,90 and basal +0,35, the line reads "− 1,25 IE aktiv".
  - Golden strings for every row of the 23.9 table.
- **`model/wizard/SheetBRulesTest.kt` (new):**
  - opening;
  - the geometry table of 23.5 (all 5 rows, the full-height switch, grow-only, shrink only when leaving a page);
  - quick words (60 dropped at 48; insulin above the max; Disabled gives no words plus a helper);
  - the IE-slot match rule, including a new glucose while open;
  - QuietText with the IOB exactly once in every state;
  - the dock matrix of 23.13, including the low and the insulin tab in a low;
  - the role-change lockout (data-caused locks, user-caused does not);
  - helper priority;
  - Mehr rows per state (Pen and Ganzer always present; insulin first in a low);
  - scrim contrast ≥ 4,5 : 1 in all three palettes.
- **`model/wizard/CalmWizardRulesTest.kt`:** add `CarbsOnly`.
- **`ui/wizard/CalmWizardFixtures.kt`:**
  - stories `oldGlucose` (23 min), `percent80`, `iobOff`, `negativeIob` (−0,40), `lowWhileOpen` (4,4 → 3,8);
  - a `bolusWizardLike()` adapter: phone sign convention, IOB and correction unscaled by %, so the B renders match the phone (see F-1);
  - Calm home behind the sheet, from `CalmHomeScreenshotTest`'s fixture, for measuring `heroBottom` and `capsuleBottom`.
- **`ui/wizard/SheetBAudit.kt` (new)**, called by `CalmWizardRenderTest` per B frame:
  - ≤ 5 `calm_wiz_el_*` elements in calm frames;
  - the only box is `EL_PRIMARY`;
  - a constant sheet top across a set's main-page frames, otherwise exactly the full-height top;
  - top ≥ heroBottom + 12 unless full height;
  - the IE slot is "…" whenever pending (B03, B20 before its result);
  - IOB once;
  - the low primary is NEUTRAL and enabled, with an insulin row in Mehr;
  - tab label margin ≥ 12 dp;
  - insulin-number format;
  - no ellipsis, plus the existing ClipAudit and the "grams never outrank the IE number" check.
- **`ui/wizard/CalmWizardRenderTest.kt`:** `runA` unchanged; new `runB` and `runC`. The old `runBC` frames are removed.
- **`ui/wizard/CalmWizardGestureTest.kt`:** add these B tests:
  - a 40 dp drag gives 45 → 42;
  - a touch starting in an end zone never drags;
  - a drag starting on a word drags and does not pick the word;
  - a word tap sets the value;
  - a tap elsewhere does nothing;
  - TalkBack `setProgress` makes one step;
  - ✕ closes with no hand-off;
  - a tab switch clears the value;
  - no hand-off without the primary.
- **`ui/insulin/InsulinFlowRenderTest`:** re-run unchanged. The 1611 frames must be identical (the FlowFrame guard).

**Render sets** (`docs/kusi/insulin-flow/calm-wizard/renders/`, same format as the A sets):

| Set | Qualifiers | Frames |
|---|---|---|
| B_776_de_dark_f100 | de-rDE-w384dp-h776dp-xhdpi, font 1,0 | B01–B28 |
| B_776_de_dark_f130 | the same, font 1,3 | B01–B28 |
| B_745_de_dark_f130 | w384dp-h745dp, font 1,3 | B01–B28 |
| B_412_de_dark_f100 | w412dp-h836dp, font 1,0 | B01, B02, B03, B11, B12, B14, B17, B20, B21, B23 |
| B_776_de_light_f100 / B_776_de_night_f100 | light / night | B01, B02, B12, B15, B17, B21 |
| C_776_de_dark_f100 / _f130 | as today | C01–C04 (the old BC frames 05–08) |

The `BC_*` sets go. The A sets stay. `contact_B_*.webp`, `contact_C_*.webp` and `INDEX.md` are updated.

**Command** (from the repository root; the whole module first, as CLAUDE.md asks):

```text
./gradlew :kusi:calmhome:testDebugUnitTest
./gradlew :kusi:calmhome:testDebugUnitTest --tests '*wizard*' --tests '*InsulinFlowRenderTest*' -Pkusi.calmhome.renderDir=docs/kusi/insulin-flow/calm-wizard/renders
```

### 23.24 F-1: a pre-existing IOB sign mismatch (display only, not dosing)

- **Where:** `InsulinFlowModel.parts()` (`InsulinFlowModel.kt:161`) adds ACTIVE as `insulinFromBolusIOB + insulinFromBasalIOB`.
- **Why it is wrong:** in AAPS 4 these fields are the **positive** active insulin, and BolusWizard subtracts them (`BolusWizard.kt:244–248`). `WizardDialogViewModel.kt:510–511` copies them unchanged.
- **What it may show on the phone:**
  - the 1611 S1 counted line (`EntryScreens.kt:528–546`) may show "+1,25 aktiv", the wrong sign;
  - the Why row (`EntryScreens.kt:859`, `units(-wiz.insulinFromBolusIOB)`) may show a negative IOB.
- **Why the renders hide it:** the render fake builds these fields with the 3.x negative sign (`RenderInsulinBackend.kt:174–175`), and `InsulinFlowModelTest.kt:116` uses negative fixtures. The fake also scales IOB and correction by the percentage, which BolusWizard no longer does (#2561). So 1611/A renders at p ≠ 100 show numbers the phone would not.
- **Dose:** not affected. The dose comes from `insulinAfterConstraints`.
- **Action:**
  1. One look at S1 with IOB > 0 on the phone (if 1611 is installed), at a quiet moment and with the owner's go, or from a screenshot.
  2. Then a separate fix of `parts()`, the Why row, the fake and the fixtures, with tests.
- **Not part of B calm:** B uses the BolusWizard convention (23.9), and its fixtures go through `bolusWizardLike()`.

### 23.25 Additions to R10 (§20) and gate G2

These items are added to §20:
- **10.** `WizardReasons` mirrors BolusWizard.kt:228–298:
  - scaled × p, IOB and correction unscaled;
  - the positive-only clamp;
  - ≤ 0 → 0 with carbsEquivalent;
  - rounding to bolusStep, then the cap.
  It is display only; the number is `insulinAfterConstraints`. The reviewer confirms that the VM passes the input percentage as `percentageCorrection`.
- **11.** F-1 (23.24): check S1 on the phone; separate fix.
- **12.** In a low, the carbs primary becomes "Nur x g KH eintragen" and insulin moves to the first Mehr row: two taps, never a lock. Needs the owner's go.
- **13.** The long press opens the **Insulin** tab (owner, 1 Dec). This replaces item 7. A tap opens Kohlenhydrate; there is no "Öffnen mit".
- **14.** The role-change lockout (800 ms), and the "no stale number" rule including a new glucose while open.
- **15.** `CarbsOnly(g)` reaches today's carbs route. Whether the grams are carried is open (23.26).
- **16.** The `FlowFrame` optional parameters leave the 1611 renders identical.

**Gate G2 (§19):** a new panel on the B calm renders (simulated personas (AI), not real people; not a clinical or usability study) plus the owner's look. Not done in this step.

### 23.26 Open points for the owner

**Decided on 2 Dec 2026** (the owner: "it is up to you"): §25.2.

1. **Tap mapping:** always Kohlenhydrate (chosen), or the last used tab (a one-function swap)?
2. **In a low:** insulin goes behind Mehr (two taps), or stays the primary with "Nur KH" shown above it?
3. **"Nur KH" grams:** carry them into the carbs dialog (only if possible without a core change), or label it "Nur KH eintragen" without grams?
4. **Rounding cue:** the word "gerundet" at the end of the sum, or "≈" before it?
5. **The 412 dp screen:** 136 dp of air above the number on the S24 at small zoom. Accept it, or lower `AIR_MAX` (for example to 96)?
6. **The falling-fast hint text:** "Glukose fällt schnell, Trend nicht gezählt".
7. **Counting:** is the ✕ part of the header (5 elements), and is the quiet text's 2–3 line wrap one line in the owner's sense?
8. **The neutral fill:** in dark mode, the carbs-only primary is near-white. Keep it, or use a calmer neutral?
9. **The card in a covering state (§23.29 F6):** in the middle of the air (built), or right under the tabs with the air above the number?
10. **Falling fast at font 1,3 (§23.29 F7):** the amber cue makes the insulin tab cover the hero at 1,3 (B16). Keep the cue, or say it in the helper line only ("Glukose fällt schnell: Schnellmengen aus.", amber, no extra height)?
11. **The IE number at font 1,3 (§23.30):** with T3 its digits are 36 dp at 1,0 but 32 dp at 1,3, so at 1,3 the number is 21 % smaller than in the frame the owner liked at 1,0 (40,5 dp) and smaller than T3 at 1,0. The cause is the shared `cappedSp` rule under Compose's non-linear font scaling (A, B and C alike). Is the 1,3 size fine? Look at the 1,3 rows of [`renders/compare_B2_typography.webp`](renders/compare_B2_typography.webp) and at [`B2_776_de_dark_f130_02_carbs_45g_word.png`](renders/B2_776_de_dark_f130_02_carbs_45g_word.png) next to [`B2_776_de_dark_f100_02_carbs_45g_word.png`](renders/B2_776_de_dark_f100_02_carbs_45g_word.png). **Recommended before wiring** (both reviews of the polish): `cappedSp` targets dp, `target = base × min(fontScale, 1,15)` dp, turned into sp by the density's own converter (`with(LocalDensity.current) { target.dp.toSp() }`), so the number is never smaller at 1,3 than at 1,0; a render test asserts that the hero's digit height at 1,3 is ≥ the one at 1,0. This changes A, B and C, and at 1,3 it makes the number taller than its 63 dp line (the band at 1,3 then needs a new check), so it is not done in the polish.

### 23.27 Not done in this step

- No code, no commit and no renders.
- Gate G2 is not run.
- The safety judgement's text after X-D was not received; any must-fix after X-D still needs to be added.
- Panel results here are from **simulated personas (AI), not real people; not a clinical or usability study**.

### 23.28 Build notes and deviations (1 Dec)

B calm is built in `kusi/calmhome` (`ui/wizard/CalmSheetB.kt`, `model/wizard/SheetBRules.kt`, `model/wizard/WizardReasons.kt`, thin hooks in `CalmWizard.kt`, `CalmWizardKit.kt`, `CalmWizardRules.kt` and `FlowKit.kt`). It is **render-only and not wired**: nothing in the app opens it, and the live Insulin flow is build 1611's. The dosing math is not touched: B reads `insulinAfterConstraints` and the calculator's terms; choosing a number hands nothing on; only the primary hands on, and only to the unchanged review → confirm → hold (about 1 s).

**Renders.** `renders/` holds the sets `B2_776_de_dark_f100`, `B2_776_de_dark_f130`, `B2_745_de_dark_f130` (all of B01–B28 plus B20p), `B2_412_de_dark_f100` (10 frames), `B2_776_de_light_f100` and `B2_776_de_night_f100` (6 frames each), `C_776_de_dark_f100` and `C_776_de_dark_f130` (4 frames each), with contact sheets; `INDEX.md` lists them. The prefix is `B2_`, so the first B (boxed tabs, chips) cannot be mistaken for it; its `BC_*` sets were removed from `renders/` and stay in the history of the folder. The A sets are unchanged, byte for byte. The 1611 renders (`InsulinFlowRenderTest`) are identical by hash in 190 of 195 frames; the 5 `04_s3_adjust` frames also differ between two runs of the same code (anti-aliasing in the summary card, at most 29 of 255 in one channel), so that is render noise, not B.

**Element and box counts** (measured by `SheetBAudit` in every frame; before = the first B at commit 02b9ff99db, counted from its code):

| State | Before (rows / boxes) | B calm (elements / boxes) |
|---|---|---|
| Carbs open, 0 g | ≈ 11 / 14 (tab pill 2, bar 3, chips 4, links 3, dock 2) | 5 / 1 |
| Carbs 45 g | 10 / 14 | 5 / 1 |
| Insulin 1,00 IE | 9 / 11, plus the pips | 5 / 1 |
| Carbs in a low, 15 g | 11 / 15 | 6 / 2 (the red card) |
| Dragging, settling (B03, B13) | – | 5 / 1 |
| Wall, near max, × 80 %, quick off, falling fast | – | 6 / 1 (the helper or hints line) |
| Low, old glucose (B17–B22, B20p) | – | 6 / 2 (the card) |
| Mehr / So rechnet AAPS / Genau | – | 4 / 1, 3 / 1, 5 / 2 (the keypad) |

The ✕ counts as part of the header (§23.26 point 7). In a state, each cue item and the helper count as one more element. "Box" is a drawn shape with both sides ≥ 12 dp (tagged `wizShape`); the primary's kind is `primary_<style>` (`primary_primary` blue, `primary_neutral`, `primary_disabled` dashed), and the calm state has exactly one box, the primary.

**Measured geometry** (dp; `CalmWizardRenderTest` measures every frame and asserts the rule):

| Set | heroBottom (calm / low / old) | Curve top under the hero (calm) | Calm top | Low top | Old-glucose top | Full-height top |
|---|---|---|---|---|---|---|
| 384 × 776, 1,0 | 281,5 / 226,5 / 165,5 | 293,5 | 292 (11,8: 300) | 236 | 176 | 64 |
| 384 × 776, 1,3 | 276,5 / 197,5 / 173,5 | 288,5 | 288 | 208 (carbs: full) | 184 | 64 |
| 384 × 745, 1,3 | 253,5 / 191 / 173,5 | 265,5 | 264 | full | 184 (carbs: full) | 64 |
| 412 × 836, 1,0 | 326 / 271 / 196,5 | 338 | 336 | 280 | 208 | 64 |

- Calm home's hero is taller than §23.5 assumed (281,5, not 251, at 776/1,0) and differs between a calm value, a high (11,8 with "Über Ziel"), a low and an old value. So the top is **constant per home** (the same home gives the same top in every frame; the sheet's content never moves it), not one top per set. The render test groups by the measured home.
- The capsule's bottom is 56 at both font sizes (its height does not grow with the font), so the full-height top is 64, not 59 / 83.
- **Nothing half-sliced behind the sheet (new rule).** `SheetBGeometry.calmTop` takes the top of Calm home's next block under the hero (the curve, its summary or the loop line). When the top would leave a sliver of that block above the sheet, the sheet starts at the block's top (on the 4 dp grid) and covers it whole; the hero itself is never covered. At 776/1,0 this puts the calm top at 292 (10,5 dp under the hero, not 12), because the curve starts 12 dp under it. With a compact hero (a low, an old value) the air cap gives way (more air, never a cut): 236 and 176 instead of 247. `SheetBAudit` checks the backdrop in every frame: no home text, no hero, meta line, capsule, curve plot, curve summary or loop line straddles the sheet's top.
- The calm air above the number (sheet height − the two bands) is 91 dp at 776/1,0 (§23.5: 119) and 107 dp at 412 × 836 (§23.5: 136); point 5 of §23.26 stands with 107 dp.

**Deviations and choices**
1. **B20p, a new frame:** the moment the new low reading is in and AAPS has not answered yet. The low wins over "pending": the red card and "Nur 45 g KH eintragen" show at once, the IE slot shows "…", and no amount shows anywhere (also not in Mehr). While pending, Mehr has no "Insulin … prüfen" row (there is no answer to offer); it comes back with the answer (B20).
2. **The calculator in the B renders** is a test mirror of AAPS 4's BolusWizard (`BolusWizardReference`, lines 208–298, IOB fields positive, #2561 percentage on the scaled parts only), not `RenderInsulinBackend`, whose 3.x sign and scaled IOB would make the reasons not sum (F-1). The A and C renders keep the render double. `WizardReasonsTest` checks the summing line against the mirror over the X-A grid.
3. **Scrim:** 37 % as specified. The capsule's values (`text`) keep ≥ 4,5 : 1 in dark, light and night. Its quiet words (`text2`, "übrig", the labels) fall to 3,3 … 4,75 : 1 under the scrim (≥ 6,8 : 1 without it); the test asserts ≥ 3 : 1. **Open point for the owner:** keep 37 %, or a lighter scrim (≈ 30 %) so the quiet words keep 4,5 : 1.
4. **Old-glucose title:** "7,4 um 14:09" never breaks between the value and its time (a no-break space).
5. **Extra strings** beyond the §23.23 table: the Details rows' words (`kusi_wizb_w_*`: Essen, Glukose, Trend, KH aktiv, Korrektur, aktiv), "Zwischensumme × %d %" and "gekappt auf … · Max-Bolus" in Details, "… jetzt, ohne KH" (Details at 0 g), "Rechner jetzt: rechnet …", "%d g KH eintragen", "… aktiv" (the facts), and for TalkBack the spoken "… Einheiten" and "…, nicht verfügbar". German and English both exist; only German is rendered.
6. **A and C:** unchanged code. C keeps its 4 frames (`C_*`), re-rendered only under the new prefix; the old `ModeTabs` and B branches inside A's step 2 were removed (B is now its own sheet).

**Tests** (`:kusi:calmhome:testDebugUnitTest`):
- `WizardReasonsTest`: the §23.9 table word for word; the worked numbers are BolusWizard's; the sign convention; the X-A grid (p 70 / 100 / 120 × IOB −0,40 / 0 / 1,25 × IOB on / off × correction 0 / 0,5, the cap, raw < 0, positive IOB only): the reasons sum to the hero, with units; Details rows sum to the result; the hero has two decimals and "IE", and 0,50 and 5,00 differ by more than the digits.
- `SheetBRulesTest`: opening; the §23.5 table; nothing half-sliced; full height and grow-only; the scrim; start words; the IE slot never shows a stale value; the dock never offers a stale amount while settling; the active insulin said exactly once and the last bolus always; walls always have words; the hard wall at max bolus and max carbs; the dock matrix; "Nur KH" is the strong button in a low, never a lock; the 800 ms role lock; Mehr's rows; choosing never hands anything on.
- `CalmWizardRulesTest`: "Nur KH" hands on the grams only, never an amount of insulin.
- `CalmWizardGestureTest` (B): a 40 dp drag is 45 → 42 g; an end zone is one step, never a drag; a drag on a start word drags; a tap on a word sets the value and gives nothing; a tap elsewhere does nothing; one TalkBack adjust is one step; ✕ closes and gives nothing; a tab switch clears; only the primary hands on, and only to the review.
- `CalmWizardRenderTest` + `SheetBAudit` in every B frame: the calm state ≤ 5 elements and exactly 1 box; every text inside an element; the sheet's top (calm or full) and the backdrop; two decimals and "IE" on every amount; no ellipsis; the grams never outrank the IE number; "…" and no amount while pending; the active insulin once and "Bolus" always; in a low on the carbs tab "Nur … g KH eintragen" is the strong, neutral, enabled primary and the red warning is there; every wall starts "Stopp:"; the tab labels keep 12 dp; plus the clip audit.

**Still not done:** wiring, gate G2, a device or emulator check, and the safety judgement's text after X-D (§23.27).

### 23.29 Review fixes (1 Dec, after the B2 reviews)

Two read-only reviews looked at B2: a safety and code review (verdict "fix first") and a render panel (verdict "show the owner"; **simulated personas (AI), not real people; not a clinical or usability study**). This section lists what each finding changed. B stays render-only and not wired, and the dosing math is not touched: choosing a number gives nothing, and the one way on is still "… prüfen" → today's confirm screen → hold about 1 s.

**Fixed (the safety and code review)**

| Finding | Change |
|---|---|
| F1 "IE always": Details read "Bolus 0,90 + Basal 0,35" | Every amount has its unit ("Bolus 0,90 IE + Basal 0,35 IE"). Details now also shows the last bolus ("Letzter Bolus 1,00 IE vor 42 Min." / "Heute noch kein Bolus"). While its answer is not current, Details shows "AAPS rechnet …" and no stale sum. `SheetBAudit` now flags any two-decimal number without "IE" (glucose and the ISF have one decimal), and runs the active-insulin and last-bolus check on Details and Genau too. |
| F2 "0,50 vs 5,00 not only by digits" on the carbs tab | The amber "Nahe deinem Max-Bolus (6,00 IE)." also shows on the carbs tab when the answer is ≥ 0,8 × max bolus (B09: 5,25 IE). It shows only in that state, so the calm count stays 5 / 1. `SheetBHelper.of(…, carbsAnswer, maxBolus)`, a rules test, and an audit expectation for B09. |
| F3 the height changed on a tab switch and reset on every view | The placement belongs to the open sheet (`CalmWizardView.session`), not to the view. It grows only (`SheetBGeometry.next`), and leaving Mehr, Details or Genau is the one way back. The need is measured: chrome + header + the stack under the air + the larger of both tabs' cue stacks (`SheetBGeometry.need`). The other tab's cues are laid out invisibly (alpha 0, no semantics, no targets), so in a low both tabs get the same top. A gesture test covers it: in a low at 776/1,3, a tab switch, a start word, a + step and Mehr → back never move the top. |
| F4 stale amounts in Mehr's Korrektur row and "Rechner jetzt" | "Rechner jetzt" is the calculator's 0-g answer for the newest reading, or "rechnet …" (`QuietText.calcNow`). Mehr offers "Korrektur … prüfen" only as that answer on screen (`SheetBMehr.correction0g`): never the 45-g answer right after 45 → 0 g, and never right after a tab switch. "So rechnet AAPS" is offered only for a result on screen (`SheetBMehr.hasResult`). |
| W1 the Details target (wiring) | Details derives the target as bg − insulinFromBG × ISF, because the view model leaves `targetBGLow/High` at 0 (WizardDialogViewModel.kt:526-527). The test mirror now leaves them at 0 too, so the renders show what the phone would show. |
| W2 the stale-glucose check and the role lock | `IeSlot.of` and `QuietText.calcNow` require the result's reading time (`resultGlucoseAt`, no default): unknown means "…", unless no glucose is used. The role lock now also locks for 800 ms when the amount under the thumb changes without a user action ("2,80 IE prüfen" → "2,55 IE prüfen"). |
| N3 / F5 a "·" at a line's end | The quiet text keeps whole facts and packs them per line (`QuietText.packLines`): the dot stands only between two facts on one line. The audit checks every text line in the sheet. |
| N4 hard-coded German TalkBack words | "Einheiten", "Gramm" and "AAPS rechnet" are strings (de and en). |
| N5 "weitere" | "Trend und KH aktiv". |
| N6 the hand-written mirror | `BolusWizardPinTest` reads BolusWizard.kt and the view model and fails if a line the mirror copies changes (the #2561 formula, the positive IOB fields, the clamp, the rounding, the zero targets). |
| N2 the percentage sum | Details' rounding row is taken against the subtotal as shown (two decimals), so its rows sum by reading. The main line keeps "(…) × 80 % − …" without an extra "= 3,01 IE" (more text, less calm). |

**Fixed (the render panel)**

| Finding | Change |
|---|---|
| F1 in a low the blue IE number was the loudest thing | In a low the carbs tab says the answer in quiet words, "💧 Rechner: 0,45 IE". The grams and the strong "Nur 15 g KH eintragen" lead. The sum stays under it, and insulin is Mehr's first row. The audit checks that no big IE number shows in a low. |
| F2 the start words looked like ticks at the wrong values | The gauge line is on top of the track, and the words sit under it. Carbs words are centred at their values ("15 g" where the 15 g fill ends). The insulin words are one centred row, "0,50 IE · 1,00 IE", never on the six segments. The words show whenever the finger is up; the grip shows in their place while it is on. |
| F3 | as the safety review's F3 |
| F4 primary labels wrapped at 1,3 | At font ≥ 1,15, "Mehr" stands as a chevron over a short word (56 dp wide), and the primary keeps one line (it shrinks to 13 sp at most). The audit asserts one line, not cut, in every frame. |
| F5 | as N3 |
| F6 empty sheet in full-height states | A state that does not fit the calm air takes the content's height. Its top sits in Calm home's empty band above the hero (`min(H − needed, heroTop)`), so it covers the hero whole and never slices it. It goes full height only when that band is too small. Genau is content height. When the sheet covers the hero and still has air to spare, the cue card stands in the middle of the air, not under a band of empty sheet. |
| F7 falling fast looked different on the two tabs | The insulin tab shows the amber "Glukose fällt schnell" in its cue zone, and the helper then says only "Schnellmengen aus.". |
| F8 / N1 the insulin tab's red card gave no way to carbs | The card ends with "Kohlenhydrate eintragen ›", and the whole card (≥ 48 dp) switches to the carbs tab. It gives nothing. Thin, additive hooks in `LowWarningCard` (FlowKit.kt) and `FlowLowWarning` (EntryScreens.kt): `action` and `onAction`, both null by default, so the live flow's card is unchanged. |
| F9 "80 %" alone | "Rechner auf 80 %". |
| F10 the tab underline was off centre | It runs exactly under the icon and the label. |
| F11 the Genau caret touched the "g" | 8 dp between the digits and the unit while typing. |
| F12 wording and icons | "Letzter Bolus" on both tabs. "Genau eingeben" has the keypad icon and "Pen-Dosis erfassen" the pen. The Details label column is wider at 1,3 ("nicht gezählt" keeps one line). The insulin tab's label reads "Feste Menge, ohne Rechner". |

**Not fixed, and why**
- **N7, "Max-Bolus" when the hard limit caps:** rare. The confirm screen names the cap. It is left for the wiring step.
- **P-13, the drag's gearing (12 dp per step on a 224 dp track):** a render cannot judge it. It is for gate G2 on the phone, after the owner's go.
- **W3, the status-bar inset:** wiring. On the phone, the measured tops must be in window coordinates.
- **W2 / W4, the full derivation:** the prototype's host takes the fixture's reading time and `wiz.carbs`. The wired host must pass the view model's followed reading and the result's own grams (the view model writes `carbs` before the result arrives). Both need a view-model change, which is out of scope for a render-only step.
- **The red card's 4 lines at 1,3:** it is FlowKit's shared text, used by the live flow. It is not changed here.

**Measured geometry after the fixes** (dp, from the render test's measures):

| Set | Calm top (calm / low / old) | Low, both tabs | Genau (carbs / insulin) | Full |
|---|---|---|---|---|
| 384 × 776, 1,0 | 292 / 236 / 176 | 236, calm | 204 / 204, content | 64 |
| 384 × 776, 1,3 | 288 / 208 / 184 | 72, content (hero top 74,5) | 192 / 164, content | 64 |
| 384 × 745, 1,3 | 264 / 200 / 184 | 68, content | 160 / 136, content | 64 |

- The old-glucose card fits the calm air at 1,0 and at 776/1,3 (top 176 / 184). At 745/1,3 it takes the content's height (68).
- In a covering state the top is usually the hero's own top on the grid (a low's hero with its TIEF pill starts at 74,5 at 1,3), so the air keeps some room; the card then stands in its middle.
- Known limit: both tabs' cue stacks are measured in advance, but the stack under the air is measured per tab. On the insulin tab at 1,3, the quiet text can take one line more than on the carbs tab. Where the top is not held by the hero's top, the first visit of that tab may grow the sheet by that line, once (never back). This does not happen in any rendered state.

**Tests added or changed** (`:kusi:calmhome:testDebugUnitTest`):
- `SheetBRulesTest`: content placement in the band (never in the hero, never above the capsule); `need()` with both tabs' cues and the navigation bar; the start words at their values; the IE slot pending for an unknown reading; "Rechner jetzt" only for the 0-g answer of the newest reading; whole-fact line packing with no dangling dot; the carbs tab's near-max helper (5,25 of 6,00 IE); the short quick-off helper with the falling-fast cue; the falling-fast cue (not in a low); the role lock on a changed amount; Mehr's correction and "So rechnet AAPS" only for an answer on screen.
- `WizardReasonsTest`: "Trend und KH aktiv"; the Details rows sum against the two-decimal subtotal, and every row has two decimals.
- `BolusWizardPinTest` (new): the BolusWizard.kt and view-model lines the display mirror copies.
- `CalmWizardGestureTest`: in a low at 776/1,3, a tab switch, a start word, + and Mehr → back keep the sheet's top; the insulin tab's red card switches to the carbs tab and gives nothing; "a tap elsewhere" now taps the gauge line and the gap between words.
- `SheetBAudit` in every B frame, also: a content top only in the band above the hero; Mehr and Details full height; no two-decimal number without "IE"; no line that ends or starts with "·"; the primary on one line, not cut; the active insulin and the last bolus on Details and Genau; in a low no big IE number on the carbs tab; on the insulin tab the red card is a ≥ 48 dp target that leads to carbs; near the max bolus the amber words show.

### 23.30 Typography polish (1 Dec, after the owner looked at the B calm renders)

**Owner, 1 Dec, on `B2_776_de_dark_f100_02_carbs_45g_word.png`:** "Looks very good. The only thing is, the text is a bit close to the bolus unit, and it looks a bit bulky, blocky, like a bit too big. Maybe you can improve that a bit."

This is a typography and spacing polish of B calm's number element, nothing else. The calm card stays as it was. B stays render-only and not wired. The dosing math, what the number says, and every safety cue are untouched: two decimals and "IE", the blue drop, the six segments, the amber words near the max, the walls with words, the red low card with the strong "Nur … g KH eintragen", the sum with units, the active insulin and the last bolus.

**The compare** ([`renders/compare_B2_typography.webp`](renders/compare_B2_typography.webp)) shows "heute" and three options, rendered by the real code. It covers frames 02 (45 g), 12 (insulin 1,00 IE), 17 (low, 15 g) and 09 (near max), at 776 dp, dark, German, font 1,0 and 1,3.

| | heute | T1 "leichter" | T2 "luftig" | **T3 "ruhig" (chosen)** |
|---|---|---|---|---|
| IE number | 56 sp SemiBold | 48 sp Medium | 44 sp Normal | **50 sp Medium** |
| "IE" | 22 sp SemiBold, 4 dp after | 20 sp Normal, 6 dp | 18 sp Normal, blue at 75 %, 6 dp | **20 sp Medium, 6 dp** |
| Drop · fork | 30 · 22 dp | 26 · 20 dp | 24 · 20 dp | **26 · 20 dp** |
| Grams · "g" · arrow | 30 sp SemiBold · 18 · 22 sp | 26 sp Medium · 16 · 20 sp | 24 sp Normal · 16 · 20 sp | **26 sp Medium · 16 · 20 sp** |
| "…" (pending) | 40 sp | 36 sp | 34 sp | **36 sp** |
| Number line → quiet text | 4 dp | 12 dp | 16 dp | **14 dp** |
| Quiet text | 14 / 19 sp, amounts in text | 14 / 19 sp, amounts text2 Medium | 14 / 20 sp, all text2 | **14 / 19 sp, amounts text2 Medium** |
| Number line (min, 1,0 / 1,3) · to the bar · Mehr's first row | 64 / 70 · 20 · 12 dp | 54,75 / 60,75 · 21,25 · 13,25 dp | 50 / 56 · 20 · 12 dp | **57 / 63 · 17 · 9 dp** |

**Measured** in the pixels (2 px per dp), in dp.
- **Air:** from the number line's lowest ink (the comma's tail) to the first ink of the quiet text.
- **Baseline:** from the number's baseline to that ink.
- **Digits:** the digits' height.

The values are the same in frames 02, 12 and 09.

| | 1,0: air · baseline · digits | 1,3: air · baseline · digits | Frame 17 (low): air at 1,0 · 1,3 |
|---|---|---|---|
| heute | 11,0 · 20,0 · 40,5 | 17,0 · 25,0 · 36,0 | 24,5 · 28,5 |
| T1 | 18,0 · 26,0 · 34,5 | 24,0 · 31,0 · 31,0 | 30,0 · 32,0 |
| T2 | 22,5 · 29,0 · 32,0 | 28,5 · 34,0 · 28,5 (B12: 28,0 · 33,5) | 32,0 · 33,5 |
| **T3** | **20,5 · 28,5 · 36,0** | **26,5 · 33,5 · 32,0** | **33,0 · 35,0** |

**Why T3:**
1. **"A bit close to the bolus unit."** The air under the number almost doubles: 11 → 20,5 dp at 1,0, and 17 → 26,5 dp at 1,3. From the baseline it is 20 → 28,5 dp.
2. **"Bulky, blocky, a bit too big."**
   - The number is 11 % smaller (digits 40,5 → 36 dp) and one weight lighter (SemiBold → Medium).
   - "IE", the grams and the drop follow: 22 sp SemiBold → 20 sp Medium, 30 sp SemiBold → 26 sp Medium, and 30 → 26 dp.
   - The sum's amounts are no longer bright white: they are text2 Medium, one quiet colour, and the weight still marks them.
   - The one token that stays in text ink is the glucose fact ("7,4 ↗", "3,6 ↘"). It shows only while the sheet covers the hero (§23.5), and it stays bright on purpose: it stands in for the covered glucose hero. So in Mehr, Genau, the low frames and 06 at 1,3 it is the only bright token in the line. If the owner finds it pops, it can take the amounts' text2 Medium (except in a low); that needs a B2 re-render.
   - The line now reads as a number with its unit, not as a block.
3. **Still the hero at 1,3, with low vision and with a tremor.**
   - At 1,3 its digits are 32 dp, against 31 dp for T1 and 28,5 dp for T2 (T2 also has thinner Normal strokes).
   - It is still by far the biggest text on the sheet. The audit checks in every frame that the grams never outrank it, and `SheetBTypeTest` checks that it is ≥ 1,5 × the grams and ≥ 1,5 × the 28 sp "−"/"+".
4. **Against T1.** T3 is 2 sp bigger, which helps at 1,3. Its "IE" is Medium: T1's Normal "IE" looks thin and detached next to Medium digits, and the unit is a safety cue. T3 also has 2,5 dp more air.
5. **Against T2.** T2 is the airiest and the lightest, but it has three problems:
   - its "IE" in blue at 75 % has only 3,4 : 1 contrast on the light sheet, under the 4,5 : 1 an 18 sp Normal text needs (5,5 : 1 in dark);
   - the sum's amounts lose their mark;
   - its 20 sp lines move the number element 1 dp up when the quiet text takes 4 lines (B12 at 1,3). The render test writes this as a finding.

**Contrast of the quiet amounts** (text2 on the sheet): 8,1 : 1 dark, 7,9 : 1 light, 7,3 : 1 night. Before, they were text: 16,3 : 1 dark.

**The rhythm (fixed height rule).**
- Everything below the number element is bottom-anchored. The 10 dp of extra gap are taken out of the band, so the band keeps its height:
  - from the number line: its minimum goes 64 → 57 dp (1,3: 70 → 63). A one-line number's text box is 1,17 × its size, so the 50 sp number's own box is 58,5 dp, just as the 56 sp box was 65,5 dp over the 64 dp line;
  - from the gap to the bar: 20 → 17 dp;
  - on Mehr, from the gap to the first row: 12 → 9 dp.
- In every frame, the number element's top, the bar, the dock and the Mehr rows stay where they were.
- **Measured** over all 109 B calm frames (`measures_*.txt` from before and after):
  - the sheet's top, its kind, the calm top and the element and box counts are identical;
  - every changed pixel lies inside the number element;
  - 3 frames (So rechnet AAPS) are identical.
- The A and C renders and contact sheets are identical byte for byte.
- `CalmWizardRenderTest` checks this in both typography compare tests. With the chosen type, the sheet's top, the number element's top and the bar's top equal those of "heute" in frames 02, 12, 17 and 09, and on Mehr (frame 23) the first row's top does, at 1,0 and 1,3, with the full B audit on every frame.

**Before and after:** [`renders/compare_B2_before_after.webp`](renders/compare_B2_before_after.webp) shows frames 02, 12, 17 and 23 at 776 dp, font 1,0. "Before" is the frame of commit 7a03ec492c from git. Under each pair is the number element at twice the size. The whole B2 set was re-rendered in place under the same file names, with its contact sheets and `INDEX.md`. The old frames stay in the history of `renders/`.

**A finding, not changed here: `cappedSp` under Compose's non-linear font scaling.**
- `cappedSp(base)` divides by the font scale as if sp grew linearly. Compose's font scaling at 1,3 is not linear: large sizes grow less.
- So at 1,3 the numerals render smaller than at 1,0. Before this polish the digits were 40,5 dp at 1,0 and 36 dp at 1,3. The grams were 30 sp and became a 28 dp font at 1,3, where a linear 1,15 cap would give 34,5 dp.
- This was already so before this polish, in A, B and C alike. It is the wizard's shared numeral rule, so this polish keeps it: fixing it would make the number bigger at 1,3, against this request.
- With T3 the digits are 36 dp at 1,0 and 32 dp at 1,3: at 1,3 the number is 21 % smaller than in the frame the owner liked (40,5 dp at 1,0).
- **Open point** for the owner and the wiring step, now §23.26 item 11: is the 1,3 size fine, and should the cap target dp (base × min(font, 1,15)) through the density's own sp ↔ dp converter, with a render test that the digits at 1,3 are ≥ those at 1,0?

**Code** (render-only, `kusi/calmhome/src/`):
- `main/…/ui/wizard/SheetBType.kt` (new): the number element's sizes as one value, `SheetBType.CALM`, and `LocalSheetBType`. Only the render test swaps it, for the compare.
- `main/…/ui/wizard/CalmSheetB.kt`: the number line, the IE number, the pending "…", the gap, the quiet text's amounts and the gaps to the bar and to Mehr's rows read the type. `SheetBMetrics` loses its number-line and quiet-text constants.
- Tests:
  - `test/…/SheetBTypeOptions.kt`: heute, T1, T2 and T3;
  - `test/…/SheetBTypeTest.kt` (3 tests): the chosen option; every option fills the band of before, on the main page and on Mehr; lighter and a bit smaller, never a footnote ("IE" ≥ 20 sp Medium in full blue, the quiet text ≥ 14 sp, ≥ 8 dp more gap);
  - `CalmWizardRenderTest`: two typography compare tests. With a render folder they render all four options as `B2T_<option>_…`; without one they check heute against the chosen type. Every B frame also writes `type_<set>.txt` (where the number, the quiet text, the bar and the primary sit) for the sheets.
- `docs/…/calm-wizard/tools/typography_sheets.py` (new) makes both compare sheets and prints the measures. `review_set.py` has the new INDEX header.

**Tests** (`:kusi:calmhome:testDebugUnitTest`, whole module, fresh):
- 944 tests: 0 failures, 1 skipped. The skipped one is the README hero of `CalmRedesignRenderTest`, which needs `KUSI_SHOWCASE_OUT`; that skip is not new.
- The B audits pass in every B frame and in every compare frame: clip, ≤ 5 elements and exactly 1 box in the calm state, two decimals and "IE", no line that starts or ends with "·", and the primary on one line.

**Review fixes (1 Dec, after the panel and the safety and code review of the polish).** Both reviews said "show the owner", and nothing blocked. The panel's scores are in [`PERSONA_RESULTS.md`](PERSONA_RESULTS.md) §7 (simulated personas (AI), not real people; not a clinical or usability study). No pixel of any frame changed with these fixes, so no frame, contact sheet, compare sheet or `INDEX.md` was re-rendered.

Applied:
- **Open point §23.26 item 11:** the IE number at 1,3 (32 dp against 36 dp at 1,0), the frames to look at, and the recommended `cappedSp` fix before wiring.
- **The glucose fact stays bright on purpose:** one sentence in the §23.4 "Quiet text" row and in "Why T3" above.
- **Numerals at large font:** the §23.4 row and the `SheetBType` KDoc now say that they end up smaller at 1,3. The KDoc also names the settings that exist only for the compare (`unitAlpha`, `amountsQuiet`, `amountWeight`, `quietLineSp`, `LocalSheetBType`).
- **`CalmWizardRenderTest.runTypeCompare`:** frame 23 (Mehr) joins the check, which compares the first Mehr row's top with "heute" (a frame with neither a bar nor a Mehr row is a finding), and it requires "heute" to be the first option. The compare sheet still shows frames 02, 12, 17 and 09.
- **`typography_sheets.py`:** `git show` runs in the tool's own folder, so the tool works from any current directory.

Not applied, and why:
- **`cappedSp` as a dp target:** an owner decision (item 11), and it changes A, B and C and the 1,3 band. Before wiring.
- **The glucose fact in text2 Medium:** only if the owner finds that it pops (then a B2 re-render).
- **Weight-marking the totals after "=" ("= 6,24 IE", frame 06) and "(aktiv −0,40 IE)" (frame 10):** this was already so before the polish, and neither is a summand. The total before the cap is not the dose (the amber "gekappt auf 6,00 IE" says what is), and the parenthesis explains the term before it, whose amount is marked. They stay regular, so the eye stays on the summands and on the amber words.
- **Reducing `SheetBType` to T3's constants:** at wiring time (said in the KDoc).

**Tests and renders after the fixes** (`:kusi:calmhome:testDebugUnitTest`, whole module, fresh, with a render folder):
- 944 tests: 0 failures, 1 skipped (the README hero of `CalmRedesignRenderTest`, as before). The wizard's: `CalmWizardRenderTest` 15, `CalmWizardGestureTest` 15, `SheetBTypeTest` 3, all passing.
- Frame 23 in the compare: with T3 the first Mehr row stays where it was at 1,0 and 1,3 (the number element ends 3 dp lower, the 9 dp gap gives them back). T1 and T2 keep it too. The only finding of the compare is still T2's 1 dp move in frame 12 at 1,3.
- `review_set.py` and `typography_sheets.py` (run from outside the repository) remade all 207 frames, the 13 contact sheets, `INDEX.md` and both compare sheets byte for byte the same as the committed ones.

## 24. Wired: build 1614 candidate

Status (2 Dec 2026): **B calm is Calm home's insulin sheet on the branch `kusi/4.0.0-r19`** (on top of build 1613,
`kusi/4.0.0-r18`). It is **built as a signed phone and watch pair at versionCode 1614** (from `f7d35bc3c6`, the
certificate checked with `make verify`) and **not installed**. Before it goes onto the phone it needs:
- dosing review R10 of the wired code: [`DOSING_REVIEW_R10_calm_wizard.md`](../../reviews/DOSING_REVIEW_R10_calm_wizard.md),
  **fix first, no veto** (at `a73c334a7f`; the pre-code review of the wiring plan, "go with changes", set R1 to R6
  below). R10-1 to R10-5 are fixed in the commit "Calm wizard B wiring: review fixes" (§24.9), with the UX and code
  reviews' findings. Done: the reviewer's re-check of R10-1 at `f7d35bc3c6` says **ship**
  ([re-check](../../reviews/DOSING_REVIEW_R10_calm_wizard.md#re-check-of-r10-1-commit-f7d35bc3c6));
- the phone check G2 (§24.8) and **the owner's go**, then an install at a quiet moment, phone and watch as a matched pair.

Renders of the wired sheet: the `W_` sets in [`renders/INDEX.md`](renders/INDEX.md#wired-the-calm-sheet-as-the-live-insulin-sheet-build-1615-candidate).

### 24.1 What changes for the user

- **A tap on Insulin** opens the calm sheet on **Kohlenhydrate** (§23.1). **Holding Insulin** opens it on **Insulin**
  (owner, 1 Dec), through the same protection gate as the tap; TalkBack says "Insulin-Tab öffnen".
- **"… IE prüfen" is the only way on, and it is today's way:** today's prepare (H8 for the calculator, the batch prepare
  for an amount), today's confirm S6 with AAPS's own lines, the 0,8 s lockout and the hold of about 1 s, the check at
  the end of the hold on fresh data, today's commit. Choosing a number, a word, a step, a tab or a page gives nothing.
- **Mehr:** So rechnet AAPS, Genau eingeben, Nur KH eintragen (the stock carbs dialog), **Anpassen** (today's S3 in the
  sheet: trend, COB, TT, %, correction, eating time, carbs type), Pen-Dosis (today's S5), Ganzer AAPS-Rechner (the
  stock wizard). With old glucose also "Ohne Glukose rechnen". **Anpassen has no "… prüfen"**: its inputs change the
  dose, so "Fertig" goes back to the number and its summing reasons, and the button is there. While AAPS checks a
  dose, the sheet is on its main page and Anpassen's switches and steps are off (R10-1).
- **Mehr's calculator rows** ("Insulin x IE prüfen" in a low, "Korrektur x IE prüfen") follow the calculator's button:
  off with the same words ("AAPS prüft …", "Wartet, bis ein SMB fertig ist …", "Pod gibt kein Insulin ab", …), or not
  offered when a fingerstick comes first (R10-3). In a low Mehr keeps one red line, "Glukose tief: 3,6." (UX M3).
- **Old or missing glucose:** "Fingerstich eingeben" opens build 1613's fingerstick screen S1-F; Back returns to the
  calm sheet. The amber card says it once: no "Rechner wartet auf den neuen Wert" (waiting does not help, R10-2) and no
  second "dialogs only" line about the glucose (UX M2). A value computed for an older reading or other grams is never
  offered: while Calm home shows a newer reading than the calculator, the IE slot is "…" with "Rechner wartet auf den
  neuen Wert", and there is no button. With Kuchen or Pizza the number is current only for the later carbs that the
  grams on screen give (R10-5), and So rechnet AAPS counts the grams eaten now ("40 g ÷ 10 g/IE · 9 g später").
- **A low warns, never locks:** the red card on the sheet, "Nur KH eintragen" is the strong button on the carbs tab, the
  calculator's insulin is the first Mehr row (two taps); on the Insulin tab the amount stays the primary.
- **The insulin tab:** the start words are today's quick amounts (0,50 / 1,00 IE, with today's rules and their reason
  when off); the bar's amount is today's own amount on the pump's step, up to the effective max bolus; Genau is
  today's own-amount screen S4.
- **The flow's own reasons on the button** when it cannot go on: "Wird vorbereitet …", "AAPS prüft …", "Wartet, bis
  ein SMB fertig ist …", "Pod gibt kein Insulin ab", "Höchstens 48 g auf einmal", "Schnellmengen aus", "Eigene Menge nicht auf diesem
  Telefon"; the "AAPS dialogs only" reason and a refused or expired confirm appear in the cue zone.
- **The wall words name the right limit:** "dein Max-Bolus", or "die AAPS-Grenze" when the hard limit is the scale's
  top (N7).
- **Font 1,3:** the numerals are never smaller than at 1,0 (§23.26 item 11, §24.5): on the sheet, on today's confirm
  S6 (up to 1,15 ×, like the sheet's number) and in the fields of S1-F, S4 and S5 (held at their 1,0 size). Build
  1613's S1 (only with the Tastenfeld setting) keeps its rule, see §24.9.
- **The last bolus** in the flow's strip has two decimals ("1,00 IE"), as every other insulin amount (UX N1).
- **The switch back:** Settings → Calm home → **Insulin: erster Bildschirm**: "Ruhiges Blatt (Kohlenhydrate |
  Insulin)" (default) or "Tastenfeld (Build 1613)". With the keypad everything is build 1613's: a tap opens the keypad
  sheet, holding Insulin opens the AAPS calculator. "Insulin opens" (sheet, menu, the stock dialogs) stays as it is;
  the new setting only picks the first screen of the insulin sheet, read when the sheet opens.

### 24.2 Hooks

**One core touch, H9** (module `ui/`, not in `kusi/whatif/dosing-paths.txt`; commit 085d0c6b5d; row in
[KUSI_PATCHES.md](../../KUSI_PATCHES.md)): three trailing display fields of `WizardDialogUiState` (`resultInputs`,
`resultReadingAt`, `readingAt`) and three marked lines in `WizardDialogViewModel`. The result is tagged with
`wizardInputs()` of the state it was calculated from, with this calculation's eCarbs (R1), and that state's
`readingAt`; `initialize` and `followNewReading` set `readingAt`. No input, result field or calculation changes.

**Kusi side** (`kusi/calmhome/src/main/kotlin/app/aaps/kusi/calmhome/`, each marked `// KUSI: calm wizard`):

| File | What |
|---|---|
| `model/wizard/SheetBLive.kt` (new) | pure rules: `resultCurrent` (H9's tag equals the inputs now, and the later carbs the grams and type on screen give (R10-5); for a sensor glucose the result's reading is the state's and not older than Calm home's), `waitsForReading`, the dock `Gate` in 1613's order, `calcRowGate` for Mehr's calculator rows (R10-3), `wallIsHardLimit` |
| `model/wizard/SheetBRules.kt`, `CalmWizardRules.kt` | `SheetBPage.ADJUST`; `SheetBDock.of(…, gate)` and `Label.Gated`; every hand-off carries the amount drawn; the role lock's role includes the hand-off kind and can lock Mehr's rows; Mehr's rows only where the phone has the route |
| `ui/insulin/InsulinFlowController.kt` | additive: `sheetOpen`, `setCarbs`, `resultCurrent`, `reviewCalculator`, `sheetAmountEnabled`, `reviewSheetAmount`, `quickNominal`; `reviewOwn` now calls a private `prepareOwn` with the same calls |
| `ui/insulin/InsulinFlowBackend.kt`, `host/InsulinFlowDeps.kt` | `WizardPort.inputsOf(s)` = the view model's own `wizardInputs(s)` |
| `ui/wizard/CalmWizardHost.kt` (new) | the session (tab, insulin value, start word, page) and the host: B's inputs from live state, every `WizardAction` to a controller call |
| `ui/wizard/CalmSheetB.kt`, `CalmWizard.kt`, `CalmWizardKit.kt` | `CalmSheetBBody` with the live values (`SheetBWired`), the Anpassen page, the gate words, the cue lines; `WizardAction.Bar`; the `cappedSp` fix |
| `ui/insulin/InsulinFlow.kt` | `front` and `openOn`: on Entry (and Preparing from Entry) the calm sheet, everything else (S1-F, S4, S5, S6, the outcome, the lock view) unchanged in the same `FlowFrame` |
| `ui/insulin/EntryScreens.kt` | `AdjustPanel` and `checkFirst` internal; review fixes: `AdjustPanel(…, enabled)` (inert while the sheet is not open; 1613's S3 keeps the default), the field cells' numerals (S1-F, S4, S5 held at the 1,0 size; 1613's S1 and the prototype A keep the old rule), the strip's last bolus with two decimals |
| `ui/insulin/ConfirmScreens.kt` | review fix: S6's amount through `cappedSp(56)` (never smaller at 1,3 than at 1,0) |
| `ui/CalmSheetAnchors.kt` (new), `ui/CalmHomeScreen.kt`, `ui/Hero.kt`, `ui/CalmCurve.kt` | W3: Calm home reports where its hero, meta row, first row, curve and loop line sit, in window coordinates relative to the overlay, so the sheet's calm top is under the whole hero |
| `nav/CalmActions.kt`, `CalmHomeKeys.kt`, `CalmHomePlugin.kt`, `host/CalmHomeHost.kt`, `ui/CalmHome.kt`, `ui/ThumbButtons.kt` | the setting `kusi_calm_home_insulin_entry` (calm / keypad, default calm), `insulinHold(…)` for the long press, its TalkBack label |
| `res/values{,-de}/strings_calm_home.xml`, `strings_calm_wizard.xml` | the setting, the long-press label, "Nur KH eintragen" without grams, the gate words, "Rechner wartet auf den neuen Wert", the hard-limit words |
| `app/src/testFull/resources/prefs-schema.txt` | the new key in the preference snapshot |

### 24.3 The pre-code veto (R10, R1 to R6) and where each is met

| | Required | Met by | Tests |
|---|---|---|---|
| R1 | the result's tag holds this calculation's eCarbs, so Kuchen/Pizza do not stay "…" for good | H9 tags with `state.copy(eCarbs = eCarbs, …delay, …duration)` of the same calculation and `resultReadingAt = state.readingAt` | `WizardDialogViewModelTest` (bread, cake, pizza; a changed input does not match; `readingAt` follows a new reading); `CalmSheetLiveTest` "Kuchen …"; frame `W_…_07_carbs_adjust_kuchen` |
| R2 | the value drawn travels with the tap; Quick and Own are refused when it differs; no silent floor or swap; the role lock on Mehr's rows | `Calculator(carbs, insulin)`, `Quick(nominal, amount)`, `Own(amount)`; `reviewCalculator` refuses unless the field, the view model's carbs and the current result are the drawn grams and IE (±0,0005); `quickNominal` unless the offered pill gives the drawn amount; `reviewSheetAmount` unless the amount is on the pump's grid and ≤ the max; Mehr's LowInsulin and Correction rows carry their amount; the 800 ms role lock (real clock) on the dock and on Mehr's rows | `CalmSheetLiveTest` (R2 cases, hand-offs), `SheetBRulesTest`, `CalmWizardGestureTest`; frame 04 |
| R3 | a start word's value never turns Quick into Own unseen | the session records the word; while quick is off the dock is off with the QuickOff words until the bar, a step or Genau moves the value; the role key includes the hand-off kind | `CalmSheetLiveTest` "falling fast …", "the long press …, a step makes it an own amount"; frame 22 |
| R4 | Genau never clamps and then offers | carbs: the sheet's keys on the flow's carbs field (`keyCarbs`), above max kept as typed with "Höchstens 48 g auf einmal"; insulin: today's S4 (`openOwn`) with its rules | `CalmSheetLiveTest` "Genau …"; frame 10 |
| R5 | one source of truth; inert while not ready, preparing or closed; `withoutGlucose = !wiz.useBg`; grams = `s.carbs` under `resultCurrent` | the carbs value is `typedCarbs()` on every frame (also after S1-F, the lock view, S3, a cancelled, expired or refused confirm); a refused `setCarbs` puts the bar back; bar, words, steps, tabs, keys, **and since the review fixes Anpassen** (R10-1) only while `sheetOpen`; a started review puts the sheet on its main page; no session glucose flag; `resultInputs.carbs` is never shown or compared as grams | `CalmSheetLiveTest` (init, preparing, tab switch, setCarbs, R10-1); `CalmWizardWiredRenderTest` "while AAPS checks …"; frame 12 |
| R6 | (the received text ends at "A tab s…") | a tab switch clears the value of the tab you leave (I6): to Insulin the carbs field goes to 0 g (refused → no switch), back to Kohlenhydrate the insulin value and word reset; tabs inert like the bar | `CalmSheetLiveTest` "a tab switch clears …", "while a prepare runs …" |

The plan's dock gate (missing in the prototype) is `SheetBLive.gate`: not ready, AAPS checking, the SMB wait, pod
cannot give, carbs above max, quick off, own amount off; "dialogs only" and the entry notice in the cue zone.

### 24.4 Live sources (no dosing math in the sheet)

| On the sheet | From |
|---|---|
| IE number (carbs tab) | `wiz.insulinAfterConstraints`, only while `controller.resultCurrent(wiz)`; otherwise "…" |
| grams of the result | `wiz.carbs` under `resultCurrent` |
| summing reasons, So rechnet AAPS | `WizardReasons.of(wiz, iob)` (display only), `InsulinFlowModel.parts(wiz)` (1613's signs) |
| active insulin, last bolus | Calm home's facts |
| insulin scale top and step | `controller.maxBolusEffective()`, `controller.bolusStep(max)` |
| max carbs | `wiz.maxCarbs` |
| low | `FlowLowWarning.source(…)`, Calm home's rule as in 1613 |
| old or missing glucose | `controller.needsFingerstickNow()`; "Ohne Glukose" = `controller.withoutGlucose()` |
| quick words | `controller.quickState()` (`QuickAmountRules`) |
| a newer reading on home | Calm home's reading time against the view model's `readingAt` (H9) |

### 24.5 The open points of §23.26: the defaults taken

The owner has not answered §23.26; each recommended default is built and stays a one-line switch.

| | Default built | Switch |
|---|---|---|
| 1 | a tap opens Kohlenhydrate | `SheetBOpening.tab` |
| 2 | in a low the calculator's insulin is behind Mehr (two taps), "Nur KH eintragen" is the strong button | the `low ->` line of `SheetBDock.of` |
| 3 | "Nur KH eintragen" without grams: the stock carbs dialog opens empty (carrying the grams would need a core change) | `kusi_wizb_carbs_only_plain` in `dockText` |
| 4 | "gerundet" at the end of the sum | `kusi_wizb_rounded` |
| 5 | `AIR_MAX` 136 dp | `SheetBGeometry.AIR_MAX` |
| 6 | the falling-fast hint "Glukose fällt schnell, Trend nicht gezählt" | `kusi_wizb_falling_fast_hint` |
| 7 | the ✕ counts as part of the header (5 elements) | the B audit only |
| 8 | the neutral near-white carbs-only fill in dark | `SheetBButton`'s NEUTRAL colours |
| 9 | the covering card in the middle of the air | the cue zone in `CalmSheetB` |
| 10 | the amber falling-fast cue kept at font 1,3 | `SheetBCues` |
| 11 | `cappedSp` targets dp: size × min(font, 1,15) through the density's own converter | `CAPPED_FONT_SCALE` |
| §23.28-3 | the scrim at 37 % | `SheetBColors.SCRIM_ALPHA` |

**Item 11 in numbers:** under Android's non-linear font scaling the old rule drew 50 sp at font 1,3 smaller than at
1,0. Now the line box of every numeral the sheet draws with `cappedSp` (the IE number, the grams, "…", Details' result)
is never smaller at a larger font and at most 1,15 × its 1,0 size (`CappedSpTest`, fonts 0,85 to 2,0), and
`CalmWizardWiredRenderTest` measures the real IE number on the wired sheet at 1,3 ≥ 1,0. Since the review fixes the
hand-off keeps the rule (UX F1): S6's amount uses `cappedSp(56)`, and the field cells of S1-F, S4 and S5 hold their
1,0 size (`cappedSp(44, maxScale = 1)`); the wired render test measures S6's amount and S1-F's digits at 1,3 ≥ 1,0.
Build 1613's S1 (the Tastenfeld setting) keeps the old rule: with its cells at the 1,0 size the falling-fast reason
under its quick row moves under the "more below" chevron at 745 dp / 1,3 (clip audit). The B2 `f130` prototype
frames were re-rendered with it; their audits (viewport, clip, one box, the band) pass. A and C keep the old rule
(`cappedSpLinear`, render-only, never wired): with the fixed rule A's 745 dp low frame at 1,3 no longer showed its links
row without scrolling. The typography compare sheets of §23.30 are the record of 1 Dec and predate the fix.

### 24.6 Deviations from the plan and the prototype

- **Genau on the carbs tab edits the carbs field in place:** it starts at the current grams (⌫ deletes), not empty as
  in the prototype, so the field stays the one source (R5).
- **CalmCallbacks' own default is the keypad.** The host always passes the stored setting (default: the calm sheet);
  callers without it (the 1611 to 1613 screen tests) keep build 1613's screens, so their renders stay as they were.
- **The long press with "Tastenfeld"** opens the AAPS calculator, as in 1613; with the calm sheet it opens the Insulin
  tab and no longer the stock calculator ("Ganzer AAPS-Rechner" in Mehr, Full AAPS and "Insulin opens = AAPS
  calculator" reach it).
- **The wired frames' numbers** come from the flow's render double (a picture-only calculator, emulating H9's tag);
  the real view model's tag is tested in `WizardDialogViewModelTest`.

### 24.7 Tests (fresh, `--rerun`, after the review fixes, 2 Dec)

| Task | Result |
|---|---|
| `:kusi:calmhome:testDebugUnitTest` | 1013 tests, 0 failures, 1 skipped (the README hero of `CalmRedesignRenderTest`, which needs `KUSI_SHOWCASE_OUT`; not new) |
| of these: `CalmSheetLiveTest` | 31: the controller's sheet paths and the host against the flow's fakes (R1 to R6, W2, W4, the gate order, choosing never gives, the hand-offs, the hard-limit words); 10 of them for the review fixes (R10-1, R10-2, R10-3 twice, R10-5, code F2, F3, F5, N2, N6) |
| `CalmWizardWiredRenderTest` | 10: seven `W_` sets of 23 frames through the real Calm home and `InsulinFlow` (dark, light and night at 776 dp; dark at 1,3 on 776 and 745 dp; dark at 1,0 and 1,3 on 412 × 836 dp), each frame clip-audited, no prepare without its "… prüfen", no "… prüfen" on Anpassen, the sheet back at its main top after Genau and after Abbrechen, the low's S6; the IE number, S6's amount and S1-F's digits at 1,3 ≥ 1,0; the hold opens Insulin through the protection gate; while AAPS checks, Anpassen and Mehr's insulin row change nothing |
| `CappedSpTest` | 3: monotone, ≤ 1,15 ×, at 1,3 ≥ 1,0; held at the 1,0 size; why the old rule shrank |
| `CalmActionsTest` | 17 |
| `SheetBRulesTest`, `CalmWizardGestureTest`, `CalmWizardRenderTest`, `SheetBTypeTest` | 23, 15, 15, 3; the prototype's 207 frames (A, B2, C) byte for byte as committed |
| 1613's `InsulinFlowUiTest`, `InsulinFlowRenderTest`, `InsulinFlowControllerTest` | 33, 5, 45; 175 of the 190 insulin flow frames re-rendered: the strip's last bolus with two decimals (UX N1) and, at font 1,3, the digits of S1-F, S4 and S5 (UX F1); S1 keeps its cells; every audit passes |
| `:app:testFullDebugUnitTest` | 222 tests, 0 failures (with `PreferenceKeySnapshotTest`) |
| `:ui:testAndroidHostTest --tests '*WizardDialogViewModelTest*'` | 22, all passing (H9 unchanged) |
| `:kusi:whatif:checkDosingEquivalence` | passes: the same dosing code as the installed builds it lists; no file in `kusi/whatif/dosing-paths.txt` differs from `origin/feature/kusi/4.0.0` |
| `:kusi:widgets`, `:wear` | not affected: the review fixes change nothing outside `kusi/calmhome` and the docs (in the wiring commit: 238 tests, 0 failures, 10 skipped; the watch compiles) |

### 24.8 Gate G2: the phone check (only with the owner's go)

Install at a quiet moment (BG flowing, no bolus running), phone and watch as a matched pair; check the loop runs and
IOB afterwards. Then on the phone, without giving anything unless meant:
1. **Where the sheet sits (W3):** tap Insulin on the S24 at the owner's zoom and font: the sheet starts under the whole
   hero (number, arrow, meta row); the status bar does not shift it; the same with the forecast on and in Glass, Halo,
   Orbit and Family.
2. **The drag's gearing (P-13):** the bar follows the thumb at a calm speed, one detent per step, no jumps; 45 g and
   1,00 IE are easy to hit; a lift settles the value, a tap on a word or a step does not wait.
3. **The long press:** holding Insulin opens the Insulin tab; a tap opens Kohlenhydrate; TalkBack says "Insulin-Tab
   öffnen"; both pass the protection gate.
4. **The hand-off and the hold:** "… IE prüfen" shows today's confirm with AAPS's lines; the hold needs about 1 s
   after the lockout; Abbrechen returns to the sheet with the grams kept; nothing is given without the hold.
5. **A new reading while the sheet is open:** "…" with "Rechner wartet auf den neuen Wert" for a moment, then the new
   answer; the button's new amount ignores taps for 0,8 s. Check on the real view model that Calm home's reading time
   and the calculator's `readingAt` come from the same reading (no "…" that never ends).
6. **Kuchen/Pizza:** Mehr → Anpassen → Kuchen → Fertig, then 40 g: a current number appears (R1), lower than for
   Normal; So rechnet AAPS counts the grams now and names the later ones. Anpassen has no "… prüfen"; while "AAPS prüft
   …" runs, the sheet shows its main page (R10-1).
7. **The setting:** "Insulin: erster Bildschirm" = "Tastenfeld (Build 1613)" brings back 1613's keypad and the hold on
   the AAPS calculator; back to "Ruhiges Blatt".
8. **Font 1,3:** the IE number is not smaller than at 1,0 and stays inside its line, on the sheet and on S6; nothing
   clips. Genau → back and Abbrechen bring the sheet back to its main top (UX M1).
9. **The role lock's feel:** after a new answer or a changed row, taps in the first 0,8 s do nothing; it must not feel
   broken.
10. **A low and old glucose** (only if they happen; never provoke one): the red card and "Nur KH eintragen"; the
    fingerstick path to S1-F and back.

### 24.9 Review fixes (2 Dec, commit "Calm wizard B wiring: review fixes")

Three reviews of the wired sheet at `a73c334a7f`: dosing review R10
([`DOSING_REVIEW_R10_calm_wizard.md`](../../reviews/DOSING_REVIEW_R10_calm_wizard.md), **fix first, no veto**), a UX
review and a code review. Every fix is inside `kusi/calmhome` (no core file, no hook, no file under the dosing paths);
no dosing math, SMB/AutoISF logic, limit, loop input or timing changed. The dosing reviewer re-checked R10-1 at
`f7d35bc3c6` ([re-check](../../reviews/DOSING_REVIEW_R10_calm_wizard.md#re-check-of-r10-1-commit-f7d35bc3c6)):
**ship**. Each part of the fix (Anpassen off while AAPS checks, the main page on a started review, no "… prüfen" on
Anpassen) stops the case on its own, the tests below fail when it is taken out, and the commit adds no dosing risk.

**Fixed**

| Finding | Fix | Test |
|---|---|---|
| R10-1 (fix first) = code F1: Anpassen stayed live while "AAPS prüft …" | `AdjustPanel(…, enabled)`: the calm sheet passes `sheetOpen`, every switch, step and carbs type is drawn off and does nothing while AAPS checks (1613's S3 keeps the default); a started review puts the sheet on its main page, so Cancel and every refusal come back to it; Anpassen has no "… prüfen" (UX F2) | `CalmSheetLiveTest` "R10-1 …"; `CalmWizardWiredRenderTest` "while AAPS checks …" (Kuchen and both switches inert, one prepare, the confirm names the checked amount); frame 06 |
| R10-2 = code F6: "Rechner wartet auf den neuen Wert" with old glucose | the line only while the glucose counts (`!glucoseMissing`); the test doubles follow the stock rule (no `readingAt` for a reading older than 9 minutes) | `CalmSheetLiveTest` "R10-2 …"; the wired story checks frame 20 |
| R10-3 = code F4: Mehr's insulin rows ignored the dock's gate | `SheetBLive.calcRowGate`: from 1613's primary; the row is drawn off with the dock's words (not clickable, TalkBack "disabled"), or not offered when a fingerstick comes first or nothing is to give | `CalmSheetLiveTest` "R10-3 …" (the mapping; an SMB being delivered); `CalmWizardWiredRenderTest` "while AAPS checks …" |
| R10-4: the render double ignored the carbs type | `RenderWizard` and `FakeWizard` count `carbsType.carbsNow(carbs)`; So rechnet AAPS names the grams the calculator counts now and the later ones ("40 g ÷ 10 g/IE · 9 g später"); new frame 08 (Kuchen back on the main page) | the wired story asserts Kuchen's carbs counted now; frames 07 to 09 |
| R10-5 (optional, taken): eCarbs of the last result | `resultCurrent` also needs the tag to hold the later carbs, delay and duration that the grams and type on screen give (`SheetBLive.withOwnECarbs`, the stock formula); stricter only | `CalmSheetLiveTest` "R10-5 - Pizza 45 to 46 g …" |
| UX F1: the number shrank at font 1,3 after the hand-off | S6's amount through `cappedSp(56)` (up to 1,15 ×, like the sheet's number); the field cells of S1-F, S4 and S5 through `cappedSp(44, maxScale = 1)` (never smaller than at 1,0) | `CappedSpTest` "held …"; the wired font test measures S6's amount and S1-F's digits |
| UX F2: "… prüfen" under Anpassen | no dock on the wired Anpassen page; "Fertig", ✕ and Back stay | the wired story; frame 06 |
| UX F3: missing variants | the sets `W_776_de_night_f100`, `W_412_de_dark_f100`, `W_412_de_dark_f130` | 3 new render tests |
| UX M1: the sheet came back too high after Genau | the measured heights of the main page and Genau are each page's own (`remember(view.page)`), so Genau's keypad never counts as the main page's need | the wired story: the sheet's top after Genau → back and after Abbrechen equals the main page's (without the fix 226 instead of 314 dp) |
| UX M2: old glucose said twice | no "dialogs only" glucose line while the old-glucose card shows | the wired story checks frame 20 |
| UX M3: Mehr lost the low | Mehr keeps one red line in a low ("Glukose tief: 3,6.", the main card's title); new frame 19: the low's insulin row → today's S6 with its red warning | the wired story |
| UX N1: last bolus "1,0" next to "1,00 IE" | the flow's strip shows the last bolus with two decimals (display only; also on 1613's screens) | 1613's renders re-rendered |
| UX N4: the press ripple on the frames | each frame waits 500 ms before the picture | all `W_` frames |
| code F2: a start word's tap after it went away | `WizardAction.QuickWord` carries the word's quick nominal; on the Insulin tab the host takes it only while that word is offered at that value, otherwise the tap does nothing (never an own amount by surprise) | `CalmSheetLiveTest` "code F2 …" |
| code F3: a finger that never lifted | a lift always ends the touch (also while AAPS checks); a bar that leaves the screen ends it too | `CalmSheetLiveTest` "code F3 …" |
| code F5: the host kept the first callbacks | `CalmWizardHost.update(…)` from the flow's composition | `CalmSheetLiveTest` "code F5 …" |
| code N2: the tag's fields unpinned | a test pins `WizardInputs`' field names | `CalmSheetLiveTest` "code N2 …" |
| code N3: the TalkBack label | "Insulin-Tab öffnen" / "open the Insulin tab" | strings |
| code N4: stale words | this spec's header marks the prototype's "nothing opens it / no core file" as pre-§24; the render tools name `./gradle-locked.sh` | docs |
| code N6: a refused confirm's words stayed | a new amount on the Insulin tab clears them, as the carbs field does (`InsulinFlowController.clearNotice`) | `CalmSheetLiveTest` "code N6 …" |

**Not changed, and why**

| Finding | Why |
|---|---|
| UX F1 for build 1613's S1 | S1 shows only with the Tastenfeld setting (the calm sheet replaces it). With its two cells at the 1,0 size, the falling-fast reason under the quick row moves under the "more below" chevron at 745 dp / 1,3 (clip audit); S1 keeps 1613's rule and stays as reviewed. 1613's quick pills keep their labels "0,5 U" / "1,0 U"; on the calm sheet every amount has two decimals |
| UX M4 | an owner decision: §23.26 item 3 ("Nur KH eintragen" without grams; carrying them needs a core change) |
| UX M5 | S6's placement is build 1613's; a change needs a measured two-pass height of `FlowFrame` and its own review |
| UX N2 | S1-F's fold at 745 dp / 1,3 is 1613's; F1 makes its cells about 5 dp taller (44 instead of 39 dp digits) and the audit passes |
| UX N3 | the chevron is the flow's standard "more below" cue and clears on scroll |
| UX N5 | an owner point: §23.26 item 7 |
| UX N6 | the reviewer called it acceptable |
| code N1 | pumps with variable bolus steps: the DASH has one step (0,05 U); for the community release |
| code N5 | no new role lock after an automatic return to the sheet: a tap there only starts another prepare, confirm and hold |

**Still open for the owner (§23.26, the defaults built, §24.5; decided for build 1615 in §25.2):** 1 a tap opens Kohlenhydrate · 2 in a low the
calculator's insulin behind Mehr, "Nur KH eintragen" strong · 3 "Nur KH eintragen" without grams · 4 "gerundet" at the
end of the sum · 5 `AIR_MAX` 136 dp · 6 the falling-fast hint · 7 the ✕ as part of the header · 8 the neutral
near-white carbs-only fill in dark · 9 the covering card in the middle of the air · 10 the amber falling-fast cue at
1,3 · 11 numerals targeting dp, up to 1,15 × · §23.28-3 the scrim at 37 %.

## 25. Build 1615 candidate: faster bar, first tab, start values

Status (2 Dec 2026): **on the branch `kusi/4.0.0-r20`** (on top of build 1614, `kusi/4.0.0-r19`). **Built as a
signed phone and watch pair at versionCode 1615** (from `72f2246f2b`, the code of `3b1eef07b8`; the certificate
checked with `make verify`) and **not installed**. The pre-code review of the plan said "go with changes" and set
R11-1 to R11-9 (met below). **Dosing review R11 of the code**
([`DOSING_REVIEW_R11_sheet_prefs.md`](../../reviews/DOSING_REVIEW_R11_sheet_prefs.md), at `9dc854e66a`) gave **fix
first, no veto**: R11-F1 to R11-F3 are fixed with the UX and code reviews' findings in the commit "Calm sheet
preferences: review fixes" (§25.11). Done: the reviewer's re-check at `3b1eef07b8` says **ship**
([re-check](../../reviews/DOSING_REVIEW_R11_sheet_prefs.md#re-check-commit-3b1eef07b8)). Then the phone check G2
with the additions of §25.8 and **the owner's go**; phone and watch go on as a matched pair (the watch code is
unchanged).

The owner, 2 Dec 2026, after testing build 1614 on his phone: "Dragging the bar is a bit slow. Further, I want insulin
as default for my things, not carbs. That's just my personal preference. Make that preference. I usually don't start
at zero. Start somewhere about 20 carb grams and 2 units, and from there I go up and down. For the open sheet points,
it is up to you. Can you decide?"

What does not change: every amount still goes through "… prüfen" → today's prepare → today's confirm S6 with AAPS's
lines → the 0,8 s lockout and the hold → the check at the end of the hold → today's commit. No dosing math, SMB or
AutoISF logic, limit, loop input or timing changed; no core file and no new hook (H9 stays as it is); no file under
`kusi/whatif/dosing-paths.txt` changed. `QuickAmountRules`, `CalmBatchActions`, S6, the hold, `HoldEndCheck` and the
commit are unchanged. With the defaults (Kohlenhydrate, 0 g, 0,00 IE) a new install behaves like 1614, apart from the
gearing, the decisions of §25.2 and the R10 hardening (§25.6).

### 25.1 The bar's gearing (owner: "a bit slow")

A fixed pitch of **7 dp per step** (1614: 12 dp). The first step from rest still needs **10 dp**, so a finger that
lands and wobbles never steps and a tap stays a tap; the dead band between detents stays **8 dp** (hysteresis 4 dp:
after a step the next one comes 7 dp further, a step back needs 8 dp). There is **no velocity acceleration** (vetoed in
the pre-code review): the same finger travel always gives the same value. Constants in `ValueBarRules`
(`model/wizard/CalmWizardRules.kt`): `PITCH_DP = 7`, `FIRST_STEP_DP = 10`, `HYSTERESIS_DP = 4`, `LIFT_UNDO_MAX = 2`.

Measured by `CalmWizardRulesTest` (one move and 1 dp moves; finger travel for k steps from rest = 10 + (k − 1) × 7 dp):

| Steps | 1614 (dp) | 1615 (dp) | 1614 ÷ 1615 |
|---|---|---|---|
| 1 | 10 | 10 | 1,00 |
| 3 (45 → 42 g) | 34 | 24 | 1,42 |
| 7 (1,00 → 1,35 IE) | 82 | 52 | 1,58 |
| 10 | 118 | 73 | 1,62 |
| 20 (2,00 → 3,00 IE) | 238 | 143 | 1,66 |
| 40 | 478 | 283 | 1,69 |
| long drags (limit) | | | 1,71 |

- The 1,6 to 2 × target is met from 7 steps up; 3 steps is 1,42 × because the first step stays at 10 dp.
- One swipe across the 240 dp track (384 dp wide sheet) makes 33 steps (1614: 20), across the 268 dp track (412 dp)
  37 steps (1614: 22). From a 2,00 IE start one 240 dp swipe reaches 3,65 IE; a larger max bolus is never reached by a
  fling: there is no momentum, and a wall stops the drag with a bump and its words. One long drag on the carbs tab can
  reach the 48 g wall.
- Ticks at a thumb speed of 150 dp/s: about 21 a second (1614: 12,5). One `SegmentFrequentTick` per step, one `Reject`
  per bump, as before.
- **Lift-off (X3):** the steps made in the last 100 ms before the lift are undone, **at most two** (a lift that rolls
  the finger 10 to 15 dp can make two steps at 7 dp). The undo never crosses a wall and never goes past the value the
  bar had 100 ms before the lift; a step made more than 100 ms before the lift is kept.
- A wall keeps no stored travel and resets the first step: pulling back needs 10 dp, as from rest.
- Unchanged: settle 500 ms, ± one step per tap, held 500 ms then every 200 ms (never faster), direction lock 1,5 : 1,
  TalkBack one step per action.
- The faint ticks drawn by the render-only prototypes A and C keep their 1 Dec spacing
  (`ValueBarRules.DRAWN_PITCH_A_C_DP = 12`), so their committed frames stay byte for byte; B's bar draws no per-step
  marks.
- **Fallback** if the S24's ticks blur at 7 dp: `PITCH_DP = 8` (1,5 ×), one constant.

### 25.2 The open points of §23.26: decided (owner, 2 Dec: "it is up to you")

| | Decision | Code | Test |
|---|---|---|---|
| 1 | **The tap opens the tab of the new setting** "Insulin-Blatt öffnet mit" (Kohlenhydrate by default); the long press opens the other tab (§25.3) | `SheetBOpening.tab(entry, first, carbsFirst)` | `SheetBRulesTest` "the first tab, the hold the other one …", `CalmSheetStartTest` "the opening tab …", frames 24, 26 |
| 2 | **In a low insulin stays a tab** (one tap, never behind Mehr). The carbs tab leads with "Nur KH eintragen" (neutral, also at 0 g, the sheet opens there in a low); the calculator's insulin for grams stays the first Mehr row; the Insulin tab keeps its red card and its "… prüfen" (a warning, never a lock) | `SheetBDock.of(…, lowAtZero = true)` (wired only; the prototype keeps "Menge wählen" at 0 g); "Fingerstich eingeben" (old glucose) still comes first, since the review fixes also at 0 g (`fingerstickAtZero`, UX F1, §25.11) | `SheetBRulesTest` "in a low the carbs tab leads with Nur KH eintragen also at 0 g …", frames 28, 29 |
| 3 | **"Nur KH eintragen" without grams.** Carrying the grams needs a core change: `CarbsDialogViewModel.initialize` sets 0 g, and `NavigationRequest.Element` takes no argument. No label promises grams it does not carry; the TalkBack "role changed" line uses the same words | `kusi_wizb_carbs_only_plain` (dock and Mehr row) | `CalmWizardWiredRenderTest` asserts the plain label without digits (frame 28) |
| 4 | **Keep "gerundet"** at the end of the sum | no change (`kusi_wizb_rounded`) | as in 1614 |
| 5 | **`AIR_MAX` 96 dp** on the wired sheet. The prototype keeps 136 dp so its committed B2 frames stay byte for byte | `SheetBGeometry.AIR_MAX_WIRED = 96`, `calmTop`/`place(…, airMax)`, `sheetBPlacement(…, airMax)` | `SheetBRulesTest` "the wired air cap 96 dp, the prototype keeps 136"; the 412 dp `W_` sets |
| 6 | **Keep "Glukose fällt schnell, Trend nicht gezählt"** | no change (`kusi_wizb_falling_fast_hint`) | as in 1614 |
| 7 | **The ✕ counts as part of the header**; fine | no change (the B audit) | as in 1614 |
| 8 | **Keep the strong near-white carbs-only primary** in dark | no change (`SheetBButton` NEUTRAL) | as in 1614 |
| 9 | **The warning card right under the tabs**, in every state (one predictable place; TalkBack reads the warnings before the number). The whole cue slot moves: the one-line cues ("Rechner wartet auf den neuen Wert", Kuchen's "Langsam") sit there too | `CalmSheetB`: `cueAlign = TopCenter` when wired (the measured other tab's stack too) | `CalmWizardWiredRenderTest` `cueUnderHeader`: the card 8 dp ± 1 under the header (frames 28, 29, 31) |
| 10 | **Falling fast at a large font: the helper line only** (amber, one line, no extra height), no amber cue on the Insulin tab: "Glukose fällt schnell: Schnellmengen aus." (with a withheld start value "Glukose fällt schnell: kein Startwert", UX F2). Font 1,0 keeps the cue | `SheetBHelper.QuickOff(…, amber = true)` via `fallingLarge` (wired, the sheet's `large` = font ≥ 1,15) | `SheetBRulesTest` "the helper order …"; frames 22 and 30 at 1,3 |
| 11 | Done in 1614 (`cappedSp` targets dp, up to 1,15 ×) | — | `CappedSpTest` |

§23.28-3 (the scrim at 37 %) stays as built.

### 25.3 The first tab as a setting

**Settings → Calm home → "Insulin-Blatt öffnet mit"** (EN "Insulin sheet opens on"), key
`kusi_calm_home_insulin_first_tab` (`CalmHomeStringKey.InsulinFirstTab`), a list Kohlenhydrate | Insulin, default
**Kohlenhydrate**. A tap on Calm home's Insulin opens that tab; holding Insulin opens the other one (through the same
protection gate). The owner sets Insulin on his phone.

**Safety rule:** in a low (Calm home's red rule, also a stale low: `FlowLowWarning.source`) or with old, missing,
frozen or flagged glucose (the flow's 9-min rule: `FlowGlucose.needsFingerstick`) the sheet **always opens on
Kohlenhydrate**, by tap and by hold (`SheetBOpening.carbsFirst`). Insulin stays one tab tap away, never locked.

The tab is decided once, when the sheet opens; a changed setting or a new reading never moves an open sheet to another
tab. TalkBack's hold label comes from the same pure function (`SheetBOpening.tab`), so it always says what the hold
does: "Insulin-Tab öffnen", "Kohlenhydrate-Tab öffnen" (new), or "Rechner öffnen" when the hold opens the calculator;
on a locked button "Grund der Sperre zeigen" (the hold opens the lock sheet, as the tap; code review F6).
`CalmActions.InsulinHold.SHEET_INSULIN` is now `SHEET` ("the calm sheet on the tab a tap does not open"). Build 1613's
keypad (the setting "Insulin: erster Bildschirm" = Tastenfeld) uses neither this setting nor the start values.

### 25.4 Start values (owner: "about 20 carb grams and 2 units")

Two settings, both **off by default**, both **only for the calm sheet**:

| Setting | Key | Values | Read |
|---|---|---|---|
| "Startwert Kohlenhydrate (g)" | `kusi_calm_home_start_carbs` (`CalmHomeIntKey.StartCarbs`) | 0 to 60 g in the bar's 1 g steps; 0 = off | a stored value outside 0 to 60 is off, never clamped (`StartValueRules.carbsStart`) |
| "Startwert Insulin (IE)" | `kusi_calm_home_start_insulin` (`CalmHomeStringKey.StartInsulin`) | a list: "0" (shown "0,00 IE (aus)"), "0.50", "1.00", "1.50", "2.00", "2.50", "3.00" (shown "%1$.2f IE": "2,00 IE") | by an exact match against these strings only; anything else ("2,00", "20", "2.0", text, a value of another build) is off (`StartValueRules.insulinStart`). The key is exported and imported, so it is never parsed |

The owner sets 20 g and 2,00 IE. Why a list of 0,50 steps up to 3,00 IE (R11-6), not "0 to the max bolus": the stock
insulin slider shows one decimal in 0,1 steps and the two-decimal field allows amounts off the pump's step; multiples
of 0,50 lie on every pump step (0,025 / 0,05 / 0,1 / 0,5); 3,00 IE is the widget's quick-bolus maximum
(`WidgetLogic.MAX_AMOUNT`). The summaries say that nothing is given or recorded without "… prüfen", confirm and hold,
name the main reasons for no start value, and say "Nur beim ruhigen Blatt".

**What a start value is:** the sheet opens its tab at that value and, on the carbs tab, the calculator's answer for it,
and the owner goes up and down from there. It looks exactly like a chosen value (two decimals and "IE", the same
gauge and pips; the confirm is unchanged), with one quiet line in the helper slot: **"Startwert aus den
Einstellungen"** (text2, not amber, no extra height; TalkBack adds ", Startwert" to the bar's state), and, since the
review fixes, **"Startwert, ohne Rechner"** in place of "Feste Menge, ohne Rechner" right under the number (UX F4: the
2,00 next to "Rechner jetzt: 0,35 IE" is never read as the app's advice). A start value
**never gives or records anything by itself.** The carbs value goes in through `controller.setCarbs(g)` only (the same
field and view model call as a drag); closing the sheet records nothing, and "Nur KH eintragen" opens the stock carbs
dialog empty.

#### 25.4.1 When the insulin start value is withheld (R11-1)

First match wins. The result is **0,00 IE with words, never a lock**: the bar, the words, ±, Genau, the tabs and Mehr
work as in 1614. `StartValueRules.insulin`:

| # | Rule | Words (helper slot) |
|---|---|---|
| 1 | the stored value is not exactly one of the list's strings | none (off) |
| 2 | low now (the red card, also a typed fingerstick below LOW) | the red card only |
| 3 | glucose not fresh (Calm home's or the calculator's: `home.needsFingerstick` or `needsFingerstickNow()`) | the amber card only |
| 4 | the quick amounts are not offered now (`QuickAmountRules.state` not Offered): every "AAPS dialogs only" reason (client, paused, loop late, pump not reached, frozen or doubled readings), unknown trend, falling fast, pod cannot give, an SMB being delivered, busy, not ready, Hidden | the quick-off words with "Kein Startwert" ("Kein Startwert · Schnellmengen aus."; review fixes, UX F2) |
| 5 | a reading below LOW in the last 120 min (`lastLowAt`) | "Kein Startwert: Tief vor N Min." |
| 6 | glucose below 90 mg/dL (5,0 mmol/L), or none | "Kein Startwert: Glukose unter 5,0" |
| 7 | falling: delta ≤ −5 mg/dL per 5 min, or glucose < 100 mg/dL with delta ≤ −2 | "Kein Startwert: Glukose fällt" |
| 8 | active insulin unknown | "Kein Startwert: aktives Insulin unbekannt" |
| 9 | anti-stacking: max(total IOB, bolus IOB with SMBs) ≥ 1,00 IE (a negative basal IOB never hides bolus insulin) | "Kein Startwert: 1,20 IE aktiv" |
| 10 | a manual (NORMAL) bolus less than 120 min ago (a future time counts), or a bolus running or ended and not yet confirmed | "Kein Startwert: Bolus vor N Min." / "… Bolus eben erst" / "… Bolus offen" |
| 11 | carbs less than 120 min ago, any carbs entry more than 1 min in the future (pending eCarbs), or COB ≥ 5 g | "Kein Startwert: KH vor N Min." / "… KH aktiv" |
| 12 | a zero temp runs (temp rate < 0,05 U/h while the profile basal is ≥ 0,05) | "Kein Startwert: Basal auf 0" |
| 13 | a temp target above the profile target (Activity, Hypo, any higher one; an unknown profile target counts), or AAPS's "profile modified" flag | "Kein Startwert: Ziel erhöht" / "… Profil angepasst" |
| 14 | night, 23:00 to 05:59 local time | "Kein Startwert in der Nacht" |
| 15 | start ≥ 0,8 × the effective max bolus (never in the amber near-max zone, never a near-max line on S6, never clamped) | "Kein Startwert: nahe an deinem Max-Bolus" / "… nahe an der AAPS-Grenze" |
| 16 | not on the pump's step (never floored) | "Kein Startwert: nicht im Pumpenschritt" |
| 17 | otherwise | applied |

Thresholds and their precedents: `RECENT_MS` 120 min; `IOB_MAX_U` 1,00; `BELOW_MGDL` 90; `FALLING_MGDL` −5 and
`FALLING_FAST_MGDL` −10 (`KusiConfirmBuilder`); 100 mg/dL with −2 (`ForecastRule`); `NEAR_MAX_FRACTION` 0,8
(`KusiConfirmBuilder`); 0,05 U/h (`WidgetLogic.ZERO_RATE`).

#### 25.4.2 When the carbs start value is withheld (R11-2)

The carbs value goes through the calculator (which counts the glucose, the active insulin and the target; the trend
only when "Trend" is ticked, `wizard_include_trend_bg`, off by default: dosing review R11-F3), so it has fewer rules.
Falling fast withholds it (rule 5); a slower fall is S6's amber falling line. The result is **0 g with words**.
`StartValueRules.carbs`:

| # | Rule | Words |
|---|---|---|
| 1 | stored value outside 0 to 60 | none (off) |
| 2 | low now: the carbs tab leads with "Nur KH eintragen" | the red card only |
| 3 | glucose not fresh | the amber card and "Fingerstich eingeben" only (also at 0 g since the review fixes, UX F1) |
| 4 | Calm home's availability is not Normal (any "AAPS dialogs only" reason) | the dialogs-only line only |
| 5 | falling fast (delta ≤ −10) | the carbs tab's falling-fast hint only |
| 6 | a manual bolus less than 120 min ago, or one not yet confirmed | "Kein Startwert: Bolus vor N Min." |
| 7 | carbs less than 120 min ago or carbs pending in the future (no duplicate record: COB is a loop input) | "Kein Startwert: KH vor N Min." / "… KH aktiv" |
| 8 | night, 23:00 to 05:59 | "Kein Startwert in der Nacht" |
| 9 | start > AAPS's max carbs (or max carbs unknown) | "Kein Startwert: höchstens 48 g auf einmal" (never clamped) |
| 10 | otherwise | applied through `setCarbs(g)` |

The facts the rules read that were new in the flow (`InsulinFlowFacts`: `lastCarbsAt`, `carbsPending`, `lastLowAt`,
`zeroTemp`, `ttAboveProfile`, `profileModified`, R11-8) are filled by `CalmStateMapper` from what Calm home already
has. They are **only ever used to withhold a start value**, never to allow one or to compute an amount.

#### 25.4.3 When it is applied, and when it is taken back (R11-3)

- **At most once per open of the sheet, on the tab the sheet opens on** (tap or hold). The session that holds it is
  created with the open's controller and view model and dies with them; a reopen reads the settings and the rules anew.
- It is applied on the **first frame where the sheet is open** (`sheetOpen`: the calculator ready, the entry screen,
  nothing preparing) and its rules say apply, **within 2 000 ms of the open and before any action** on the sheet (any
  action spends it, Mehr and the pages too). Not ready in time: withheld for this open, "Kein Startwert: AAPS war nicht
  bereit".
- **A tab switch starts at 0** (I6 unchanged): the other tab's start value is never applied.
- **The provenance flag:** while the value is the untouched start value (`StartState.Applied`) the line "Startwert aus
  den Einstellungen" shows (and "Startwert, ohne Rechner" under the number, UX F4) and the hand-off is
  `WizardHandOff.Start`. **The flag goes only when the owner changes the value** (dosing review R11-F1): a lift on
  another value (a net step), a ± step that moves, a start word, a key or a tab switch clears it for good; the value is
  then the owner's (an own amount, or a word's quick amount, as in 1614). A touch that ends on the start value (a move
  under the first step, a flick the lift undoes) and Genau (S4 on the Insulin tab, the keys page on the carbs tab, and
  back) keep the flag, its time and its rules, with no `autoSeq` bump.
- **While the flag is set and no prepare runs, the rules run on every recomposition of the sheet** (a `SideEffect` of
  the flow, `InsulinFlow.kt`; every state change recomposes, and the tap re-checks the controller's live values; code
  review F7). On the first "no" the value goes back
  to 0 (insulin index 0; carbs `setCarbs(0)`), the reason's words show, and the start is spent for this open; it is
  never applied again (also not after S1-F, S4, S5, Mehr, Genau, Anpassen, a cancelled confirm or a refused prepare or
  hold). A reset, not "keep the value and turn the button off": the owner never chose this number, and two ± taps must
  not turn a withheld start into an own amount. Every "no" counts, also a passing one (an SMB being delivered).
- A cancelled or refused confirm keeps an untouched start value as it is, with its flag (it is still not the owner's
  choice): the next "… prüfen" goes the start value's way again, with its checks.

#### 25.4.4 The hand-off: a start value is a fixed amount (R11-4)

- The untouched insulin start value goes through **`WizardHandOff.Start(amount)` → `controller.reviewStartAmount(amount)`**.
  The host refuses (nothing prepared) unless the value on the sheet is the session's start amount and index, the tap
  lock has passed (§25.4.5) and the start value's rules allow exactly this amount at the tap (the newest frame's home
  facts, the flow's live values). The controller then needs `sheetOpen`, `sheetAmountEnabled(amount)` (pump step, max
  bolus, ready, not record-only, the role) and the quick amounts offered now.
- It prepares **`FlowIntent.Quick(amount)` with `CalmBatchActions.pump(amount, bolusStep(amount), null, now)`**: the
  same batch an own amount without eating soon builds (`prepareOwn(x, null)`) and the quick pills build, so there is
  no new dose path. S6 shows the fixed-amount confirm ("feste Menge, ohne Rechner", plus "Der Rechner sagt: jetzt kein
  Insulin." when that applies), and the end of the hold runs the quick checks (`HoldEndCheck.Kind.QUICK`: fresh sensor
  glucose, a known trend, not falling fast, quick not off). Nothing in S6 or the hold assumes a quick amount of 0,50 or
  1,00 IE (`InsulinFlowModel` reads only the intent's kind and the calculator's answer).
- An own amount (`Own`) or a word (`Quick`) is refused while the value is the untouched start value; a moved value is
  an own amount again, a word a quick amount, as in 1614.
- The untouched carbs start value re-runs its rules (§25.4.2) and the tap lock at the tap, then today's
  `reviewCalculator` with all its checks (H9's tag, the current result, the drawn grams and IE, the role lock).

#### 25.4.5 No blind taps on a pre-filled amount (R11-5)

- While the flag is set, "… prüfen" takes **no tap earlier than 1 420 ms after the open** (FlowFrame's 620 ms plus the
  800 ms role lock) **nor earlier than 800 ms after the start value was set** (`StartValueRules.TAP_AFTER_OPEN_MS`,
  `TAP_AFTER_SHOWN_MS`; the host's clock). This stops "tap Insulin, then tap again in the same place".
- A value the code set (a start value applied or taken back) bumps `CalmWizardSession.autoSeq`, and the dock's and
  Mehr's role lock count that change as **not the user's**: the 800 ms lock starts.

#### 25.4.6 Words in the helper slot (R11-7)

One line, in this order (review fixes: code review F3, UX F2): (1) the wall, the near-max words and Genau's range (and
"Loslassen, dann prüfen" on the button while the finger is on); (2) falling fast at a large font (§25.2-10); (3) the
quick-off words, which are live; (4) a withheld start value's own words; (5) the provenance line "Startwert aus den
Einstellungen". When a start value is set and withheld, (2) and (3) say so too: "Glukose fällt schnell: kein
Startwert" at a large font, "Kein Startwert · Schnellmengen aus." under the falling cue, "Kein Startwert ·
Schnellmengen aus: Glukosetrend unbekannt" otherwise. So the quick amounts going off later in the open always say why,
and a 0 is never left without words while they are off. A start value withheld because of a low or old glucose has no
line of its own while the quick amounts are offered: the red or amber card is the only message. Each start line fits
one line (it shrinks a little before it would wrap).

**Log** (recommended by the review): each start value applied, withheld or taken back is one line in AAPS's log (UI
tag, "KUSI calm wizard: start value 2.0 U on INSULIN taken back: Active(iob=1.2)"), for a read-only review of the
thresholds after one or two weeks. Any loosening needs a new dosing review.

### 25.5 Where each pre-code requirement is met (R11)

| | Required | Met by | Tests |
|---|---|---|---|
| R11-1 | the insulin start value's 17 rules, words, never a lock | `StartValueRules.insulin`, `startWhyText` | `StartValueRulesTest` (119 vs 120 min for bolus, carbs and low; IOB 0,99 vs 1,00 and total 0,40 with bolus 1,10; delta −4,9 vs −5,0 and −1,9 vs −2,0 at 99 vs 100 mg/dL; 89 vs 90; 22:59, 23:00, 05:59, 06:00; 0,8 × max ± one step; a future bolus and future carbs; every pump step) |
| R11-2 | the carbs start value's rules | `StartValueRules.carbs` | `StartValueRulesTest` `carbs_inItsOrder`, `carbs_aboveMaxCarbs_isWithheld_neverClamped` |
| R11-3 | once per open, opening tab, 2 s, before any action, taken back on the first "no", never again | `CalmWizardHost.startTick`, `StartState`, `userActed` (review fixes: only a changed value clears the flag, R11-F1) | `CalmSheetStartTest` (applied once; deferred and dropped after 2 s; any action spends it; taken back on both tabs; never again after Mehr, Anpassen, S1-F, S4, a cancelled or refused confirm; a tab switch gives 0; R11-F1: a touch and lift on the same index, a flick the lift undoes, Genau and back keep the flag and its rules; not while AAPS checks or the confirm shows, code review F2) |
| R11-4 | one hand-off with a check at the tap | `WizardHandOff.Start`, `CalmWizardHost.reviewStart`, `InsulinFlowController.reviewStartAmount` | `CalmSheetStartTest` (Quick with the batch of `prepareOwn(x, null)`; the rules turning "no" between frame and tap: no prepare; a moved value Own, a word Quick); `SheetBRulesTest` "… hands off as Start …" |
| R11-5 | no blind taps | `startTapOpen`, `autoSeq` in `SheetDock` and Mehr's `rowLock` | `CalmSheetStartTest` (taps at 1 419 and 1 421 ms; a start value drawn late: 800 ms after it showed); `CalmWizardWiredRenderTest` (a tap right after the open prepares nothing, frame 24) |
| R11-6 | the settings | `CalmHomeKeys`, `CalmHomePlugin.SCREEN_ITEMS`, `prefs-schema.txt`; their texts in `strings_calm_wizard.xml` (the sheet shows insulin as AAPS does, "IE" in German; Calm home's own texts say "U") | `CalmHomeKeysTest`, `StartValueRulesTest` (the whitelist: "2.00" works; "2,00", "20", "2.0", "2", "abc", "5.00", "3.50", " 2.00" give 0; 61 g gives 0), `PreferenceKeySnapshotTest`, `CalmShipRulesTest` |
| R11-7 | the words and their order | `SheetBHelper.of(…, startWhy, startShown)`, `HelperSlot` | `SheetBRulesTest` "the helper order …"; frames 24, 32, 33, 35 |
| R11-8 | additive facts only | `InsulinFlowFacts` (6 fields), `CalmStateMapper` | `CalmStateMapperTest` "build 1615 - the start values' withhold-only facts" |
| R11-9 | the R10 hardening | §25.6 | `CalmSheetStartTest` "sheetOpen needs the entry screen …" |

### 25.6 R10 hardening (R11-9)

`InsulinFlowController.sheetOpen` now also requires the entry screen (`keysOpen && screen is FlowScreen.Entry`).
`setCarbs` (used only by the sheet), applying a start value and the host's `Key` and `WithoutGlucose` actions check it
too; since the review fixes also every insulin hand-off (`Own`, `Quick`, `Calculator`, code review F8, stricter only).
Pen-Dosis checks `onEntry` (the entry screen, not busy, not closed) instead: it opens S5, which never needed the
calculator, so it works while the calculator is not ready, as in 1614 (code review F1). On the confirm, S4, S5, the lock view, the outcome and while committing no sheet action changes
anything, which closes the one-frame window of R10's note. `keysOpen` itself is unchanged (1613's keypad and S1-F use
it; S1-F is Entry). Test: on the confirm, a start word, ±, a tab, Genau, a key, "Ohne Glukose", Pen-Dosis, `setCarbs`
and `reviewStartAmount` change nothing; after Abbrechen they work again; on S4 and S5 `setCarbs` is refused.

### 25.7 Tests (fresh, `--rerun`, 2 Dec)

| Run (fresh, `--rerun`) | Result | What it covers |
|---|---|---|
| `:kusi:calmhome:testDebugUnitTest` | 1 062 tests, 0 failed, 1 skipped (the README hero's skip, as before) | new: `StartValueRulesTest` (18), `CalmSheetStartTest` (21); extended: `CalmWizardRulesTest` (27: the gearing table, 268 dp = 37 steps, the lift's undo at 7 dp), `SheetBRulesTest` (28, 5 new for 1615), `CalmWizardWiredRenderTest` (10: 245 frames, the clip audit, the card under the header, a blind tap after the open prepares nothing), `CalmWizardGestureTest` (15: 40 dp now 45 → 40 g), `CalmActionsTest` (17), `CalmHomeKeysTest` (11), `CalmStateMapperTest` (21: the withhold-only facts), `CalmShipRulesTest` (16) |
| `:kusi:widgets:testDebugUnitTest` | 238 tests, 0 failed, 10 skipped | unchanged module |
| `:app:testFullDebugUnitTest` | 222 tests, 0 failed | `PreferenceKeySnapshotTest` with the three new keys |
| `:ui:testAndroidHostTest` | 962 tests, 2 failed | the 2 known `OverviewScreenVariantsTest` failures ("300s ago", pre-existing on the port's base, see `KUSI_BACKPORTS.md`); no file under `ui/` changed |
| `:wear:compileFullReleaseKotlin` | compiles | the watch code is unchanged |
| `:kusi:whatif:checkDosingEquivalence` | passes ("same dosing code as HEAD" for every reference) | `git diff origin/feature/kusi/4.0.0 -- <kusi/whatif/dosing-paths.txt>` is empty |

The first calmhome run had one failure, `CalmShipRulesTest` "the insulin unit is U in German too": Calm home's own
texts say "U", and the new settings' "(IE)" sat in `strings_calm_home.xml`. The settings' texts moved to
`strings_calm_wizard.xml` (the sheet shows insulin as AAPS does, "2,00 IE"); the rule is unchanged.

After the review fixes (§25.11), fresh (`--rerun`, 2 Dec): `:kusi:calmhome:testDebugUnitTest` **1 072 tests, 0 failed,
1 skipped** (the README hero, as before; `CalmSheetStartTest` 29, `SheetBRulesTest` 30, `CalmWizardWiredRenderTest` 10
with 259 frames), `:app` `PreferenceKeySnapshotTest` 2, 0 failed (no key changed), `:kusi:whatif:checkDosingEquivalence`
passes, and `git diff origin/feature/kusi/4.0.0 -- <kusi/whatif/dosing-paths.txt>` is empty.

With the signed pair at versionCode 1615 (from `72f2246f2b`), the full test list of build 1614, fresh (`--rerun`,
2 Dec): **7 166 tests, 2 failed, 14 skipped**. The 2 failures are the known `:ui` `OverviewScreenVariantsTest` ones
(as in 1614); every other task has 0 failures: `:app` 222, `:wear` 874, `:kusi:calmhome` 1 072, `:kusi:confirmcore`
17, `:kusi:widgets` 238, `:kusi:safety` 58, `:kusi:replay` 30, `:kusi:whatif` 112, `:plugins:sync` 1 312,
`:plugins:aps` 409, `:core:nssdk` 239, `:workflow` 81, `:implementation` 1 540, `:ui` 962.
`:kusi:whatif:checkDosingEquivalence` passes ("same dosing code as HEAD" for every reference).

### 25.8 Gate G2 additions for 1615 (only with the owner's go)

Install at a quiet moment (BG flowing, no bolus running), phone and watch as a matched pair; check the loop runs and
IOB afterwards. In addition to §24.8:
1. **Drag:** at his normal speed 2,00 → 3,00 IE in about one thumb move (about 143 dp); one distinct tick per step on
   the S24 at 7 dp; a fast drag stops at the wall with a bump and its words; a lift never adds or jumps a step (20
   lifts at 1,00 IE and at 45 g); 45 g and 1,00 IE still easy to hit. If the ticks blur, say so: the fallback is 8 dp.
2. **Settings:** Calm home → "Insulin-Blatt öffnet mit" = Insulin, "Startwert Kohlenhydrate (g)" = 20, "Startwert
   Insulin (IE)" = 2,00 IE; the list shows "2,00 IE".
3. **Tap:** opens Insulin at 2,00 IE with "Startwert aus den Einstellungen"; taps in the first 1,4 s do nothing;
   "2,00 IE prüfen" → S6 with 2,00 IE, "feste Menge, ohne Rechner" and AAPS's lines. Tap Abbrechen (give nothing
   unless meant).
4. **Hold:** opens Kohlenhydrate at 20 g with a current answer; "…" never sticks (the real view model's `readingAt`);
   TalkBack says "Kohlenhydrate-Tab öffnen".
5. **A withheld start value** shows its reason (for example within 2 h of a real bolus: 0,00 IE and 0 g with "Kein
   Startwert: Bolus vor N Min."). Check it only when it happens naturally; never provoke a low, a fall or a bolus.
6. **The cue slot under the tabs** (cards and one-line cues such as "Rechner wartet auf den neuen Wert") and
   **`AIR_MAX` 96 dp** at his zoom and font, in Glass, Halo, Orbit and Family; whether the air above the number
   feels right on the S24. A low and
   old glucose only if they happen: the sheet opens on Kohlenhydrate at 0 g, "Nur KH eintragen" strong, Insulin one
   tab away with its red card.
7. **The role lock's feel** after the open and after a start value is taken back (0,8 s must not feel broken).
8. **R10 hardening:** no visible change; Abbrechen on S6 returns to the sheet with the value kept; S1-F works.
9. **Unchanged:** "Insulin: erster Bildschirm" = Tastenfeld still gives 1613's keypad (no start values, no first tab);
   the watch is unaffected.
10. **Tell the owner before G2 (dosing R11-F4, UX F3):** in his quasi full closed loop the insulin start value will
    often be 0,00 IE, and that is the rules working: 1,00 IE or more active (SMBs push IOB past 1 IE once glucose
    rises), a bolus or carbs within 2 h, active carbs, a raised target, an SMB being delivered while the sheet is open
    (it takes the value back for good) and the night (23:00 to 05:59; the rule follows Calm home's 30 s tick, so it can
    lag up to 30 s at 23:00). His 1614 test at about 01:00 would have shown "Kein Startwert in der Nacht". Any loosening
    needs a new dosing review; the log line per start value is the basis for a threshold review after one or two weeks.
11. **A touch that ends on the start value** (a short sideways touch, a quick flick that the lift undoes) keeps
    "Startwert aus den Einstellungen" and "Startwert, ohne Rechner"; a real step makes it his own amount (R11-F1).
12. **The tap lock** (1,42 s after the open, 0,8 s after a start value was set) refuses silently with the button blue
    (UX F5). If that feels broken, say so: the follow-up would dim the button during the lock or play a Reject tick.
13. **Old glucose at 0 g:** "Fingerstich eingeben" opens S1-F (UX F1). Only if it happens naturally.

### 25.9 Renders

Frames 24 to 37 of each of the seven `W_` sets (161 → 245 frames, 259 since the review fixes,
[`renders/INDEX.md`](renders/INDEX.md#wired-the-calm-sheet-as-the-live-insulin-sheet-build-1615-candidate)):
24 `first_insulin_tap_2_00`, 25 `start_handoff_confirm_2_00`, 26 `first_insulin_hold_carbs_20g`, 27
`start_carbs_20g_default_tap`, 28 `start_low_opens_carbs`, 29 `start_low_insulin_tab`, 30 `start_falling_insulin_0`, 31
`start_old_glucose_carbs`, 32 `start_recent_bolus_12min`, 33 `start_iob_2_40`, 34 `start_withdrawn_new_low`, 35
`start_near_max_2_40`; since the review fixes 36 `start_night_insulin_0` (23:40: "Kein Startwert in der Nacht"; the
night palette (22:00 to 07:00) frames 24, 26 and 27 stand for 22:00 to 22:59 and 06:00 to 06:59, when the night
rule, 23:00 to 05:59, still lets a start value through) and 37
`start_carbs_withheld_bolus_12min` (the hold 12 min after a bolus: Kohlenhydrate at 0 g, "Kein Startwert: Bolus vor 12
Min."), and three frames changed for the fixes: 24 ("Startwert, ohne Rechner" under the number), 30 ("Kein Startwert ·
Schnellmengen aus.", at 1,3 "Glukose fällt schnell: kein Startwert") and 31 ("Fingerstich eingeben" at 0 g). The new
render also gave frames 03, 04 and 15 a few pixels of render-timing noise (a press ripple not quite faded, the hero's
arrow tint behind the sheet, quantization), nothing the fixes touch; those frames are kept as they were. Of frames 01
to 23 only five changed for 1615 itself, in all seven sets, all for decision 9 or 10: the cue slot
under the tabs (03 "Rechner wartet auf den neuen Wert", 08 "Langsam", 17 the low's red card, 20 the old reading's amber
card, 22 falling fast at 1,0) and the amber helper line at 1,3 (22). Frames 04 and 15 differ by a few pixels of the
palette quantization, nothing visible. `AIR_MAX` 96 dp moved no frame: in these sets the sheet already sits right under
the glucose (the cap binds when Calm home's hero leaves more air; `SheetBRulesTest` covers it). The render-only
prototype's frames (A, B2, C) are byte for byte as committed. All values are synthetic.

### 25.10 Deviations from the plan and the pre-code review

- The words for rule 13 are split ("Ziel erhöht" / "Profil angepasst") instead of one "Ziel/Profil angepasst"; an
  unconfirmed bolus says "Bolus noch nicht bestätigt", a bolus less than a minute ago "Bolus eben erst".
- "Glukose unter 5,0" follows the owner's unit (5,0 mmol/L or 90 mg/dL).
- The helper slot put the quick-off words after a start value's own words and the provenance line last (R11-7 named
  only the first three ranks). Re-decided in the review fixes (code review F3, UX F2): the live quick-off words come
  before a start value's own words and say "kein Startwert" when one is withheld (§25.4.6).
- Decision 10 uses the sheet's existing large-font threshold (font ≥ 1,15), so it covers 1,3.
- No persona panel ran for the plan. The UX review of the code (§25.11) ran a panel of 8 personas on the renders:
  **simulated personas (AI), not real people; not a clinical or usability study**.

### 25.11 Review fixes (dosing review R11, UX review, code review)

Commit "Calm sheet preferences: review fixes" on `kusi/4.0.0-r20`. Everything is inside `:kusi:calmhome` (and the
render tool and docs). No dosing math, SMB/AutoISF logic, limit, loop input or timing changed; no core file; no file
under `kusi/whatif/dosing-paths.txt`; `QuickAmountRules`, `CalmBatchActions`, S6, the hold, `HoldEndCheck` and the
commit unchanged. Every change below only narrows what a tap can do, or changes words and labels.

> Panel remarks named here (P1 to P8) come from the UX review's panel: **simulated personas (AI), not real people; not
> a clinical or usability study**.

| Finding | Fix | Test |
|---|---|---|
| **R11-F1** (fix first): a bar touch that ends on the start value, or Genau and back, made it an own amount and its rules stopped | `CalmWizardHost`: the touch no longer clears the flag; the lift clears it only when `set` changed the value; a ± step only when it moved; `Exact` never clears it (S4 is its own path, Back returns to the untouched start value; on the carbs tab the first key clears it). Same `at`, no `autoSeq` bump | `CalmSheetStartTest`: touch and lift on the same index (flag kept, `Own` refused, `Start` → `FlowIntent.Quick`); a real `ValueBar` flick of two steps undone by the lift (flag kept, a later "no" takes it back to 0); Genau → S4 → Back (flag kept, `Own` refused, a "no" takes it back; `Start` → Quick); the carbs keys page; − at the wall keeps a withheld start's words. Mutations: the old touch-down, an always-clearing lift, a clearing Genau each fail 2 or 3 of these |
| **R11-F2** (test) | none in code (the controller's quick check stays, defence in depth) | `CalmSheetStartTest` "the controller refuses a start amount while the quick amounts are off on the controller only": an SMB being delivered, falling fast, then offered again → Quick. Fails when the check is removed |
| **R11-F3** (wording) | `StartValueRules.carbs` KDoc and §25.4.2: the trend only when "Trend" is ticked. The optional stricter "falling" rule for carbs is **not** added (see below) | — |
| **R11-F4** (information) | §25.8 item 10 | — |
| **UX F1** (fix first): old glucose opened Kohlenhydrate at 0 g with a dead "Menge wählen" | `SheetBDock.of(…, fingerstickAtZero)` (wired): "Fingerstich eingeben" also at 0 g; it only opens S1-F | `SheetBRulesTest` "UX F1 …"; render frame 31 asserts the label and that it opens S1-F with nothing prepared |
| **UX F2**: falling fast never said the start value was dropped | `SheetBHelper.QuickOff.noStart`: "Kein Startwert · Schnellmengen aus." / "Glukose fällt schnell: kein Startwert" / "Kein Startwert · Schnellmengen aus: …" | `SheetBRulesTest` helper order; frame 30 asserts it |
| **UX F3**: render gaps, owner note | frames 36 (night) and 37 (withheld carbs start); §25.8 item 10 | the render test asserts both |
| **UX F4** (polish): the provenance line sat far from the number | `QuietText.Reasons.Own.start`: "Startwert, ohne Rechner" under the number while untouched | `SheetBRulesTest` "UX F4 …"; frame 24 asserts it |
| **UX F7**: the longest reasons would shrink below 1,3 | "Kein Startwert: Basal auf 0" (was "AAPS gibt gerade kein Basal"), "… Bolus offen" (was "Bolus noch nicht bestätigt"); both now shorter than the rendered near-max line | — |
| **Code F1**: Pen-Dosis dead while the calculator is not ready (from the hardening) | `InsulinFlowController.onEntry`; `Pen` checks it | `CalmSheetStartTest` "Pen-Dosis opens S5 while the calculator is not ready, never on the confirm" |
| **Code F2**: test gap (a running prepare) | — | `CalmSheetStartTest` "never taken back while AAPS checks or the confirm shows …" |
| **Code F3**: a start reason outranked the live quick-off words | the helper order (§25.4.6), with UX F2 | `SheetBRulesTest` helper order |
| **Code F4**: "unter 5,0" in the settings summary | "unter 5,0 mmol/L (90 mg/dL)" (DE and EN) | — |
| **Code F5**: detached KDoc | `holdLabelRes` moved above the `ThumbButtons` KDoc | — |
| **Code F6**: the locked button's hold said "Rechner öffnen" | "Grund der Sperre zeigen" (`kusi_calm_a11y_hold_lock`) | `CalmA11yTest` (pod fault); `CalmWizardWiredRenderTest` asserts the hold labels before frames 26 to 28 |
| **Code F7**: docs | §25.4.3 "every recomposition"; KUSI_CHANGES' 1614 entry | — |
| **Code F8**: `Own`, `Quick`, `Calculator` hand-offs not gated by `sheetOpen` | `CalmWizardHost.review` refuses them unless `sheetOpen` (stricter only); "Nur KH eintragen" never waits | `CalmSheetStartTest` "every insulin hand-off counts only on the entry screen …" (on S4 nothing is prepared; Nur KH opens) |

**Not done, and why:**
- **R11-F3's optional stricter rule** (the insulin "falling" rule for the carbs start value): the carbs value goes
  through the calculator path with its own checks and S6's amber falling line; the agreed carbs rules (R11-2) already
  withhold it when falling fast. Adding it would make the owner's 20 g disappear more often; it is an owner and plan
  decision, not a fix. Open for the next round if the owner wants it.
- **UX F5** (the silent tap lock): a G2 observation (§25.8 item 12); no change before the owner has felt it.
- **UX F6** (7 dp with a tremor; a "Leiste ruhig | schnell" setting): right for the owner; ± and Genau stay the
  steady path. Noted for the community release.
- **UX F7 at 1,3**: not rendered (no story in the render test has a zero temp or an open bolus); the two words are
  shorter than the rendered near-max line instead.
- **UX F8 / P1, P7** (1,00 IE stays one tap away 12 min after a bolus while the start value is withheld): the quick
  amounts' rules are `QuickAmountRules`, byte for byte as in 1613 and 1614 and a dosing path; changing them needs its
  own plan and dosing review. Owner note.
- **UX F2's optional "Startwert zurückgenommen"** (frame 34): the red card already says why (all personas understood).

**What the dosing reviewer re-checks (R11-F1, short; done at `3b1eef07b8`: ship,
[re-check](../../reviews/DOSING_REVIEW_R11_sheet_prefs.md#re-check-commit-3b1eef07b8)):** the flag is cleared only in `userActed()`, now called from a
lift that changed the value, a ± step that moved, a start word, a key and a tab switch; never from the touch or Genau
(`CalmWizardHost.act`); `set` returns whether the value changed; the four R11-F1 tests. Also new since the review and
inside `:kusi:calmhome`, each stricter or display only: `review` refuses every insulin hand-off off the entry screen
(code F8); `Pen` checks `onEntry` instead of `sheetOpen` (code F1: back to 1614's reach plus the entry screen; S5 has its
own checks, confirm and hold); the dock's "Fingerstich eingeben" at 0 g (a navigation, hand-off `Nothing`); the helper's
words and order; "Startwert, ohne Rechner". `checkDosingEquivalence` passes and the dosing paths are unchanged.
