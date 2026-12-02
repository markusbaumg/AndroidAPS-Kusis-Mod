# Calm wizard: persona results

> **simulated personas (AI), not real people; not a clinical or usability study**
>
> Every panel, persona, score and remark in this file is a structured design critique written by an AI. It is not
> evidence about real users. It helped choose a design, and it does not show that the design is safe or usable.

This file records the panels that chose the calm wizard design (1 Dec 2026). It also records the building agent's own
walk-through of the prototype renders, with what that walk-through changed. The design and its rules are in
[`CALM_WIZARD_SPEC.md`](CALM_WIZARD_SPEC.md), and the renders are in [`renders/INDEX.md`](renders/INDEX.md).

## Contents

1. [Sources and limits](#1-sources-and-limits)
2. [The three panels](#2-the-three-panels)
3. [Verdict](#3-verdict)
4. [Render walk-through of the prototype](#4-render-walk-through-of-the-prototype)
5. [Open for gate G2](#5-open-for-gate-g2)
6. [B calm (B2): render panel and review fixes](#6-b-calm-b2-render-panel-and-review-fixes)
7. [B calm typography polish (T3): render panel](#7-b-calm-typography-polish-t3-render-panel)

## 1. Sources and limits

- The four design concepts and the three panels ran on 1 Dec 2026, read-only on build 1611.
- **Their texts reached the synthesis cut off part-way.** Only what survived is reported here, and nothing missing has
  been reconstructed. For example, panel 1's scores for "Zwei Schritte" did not survive.
- The bar's full gesture rules (spec §8) and everything after the middle of spec §3 were written after the panels. No
  panel has seen them.
- Section 4 is **not a panel**. The agent that built the prototype looked at its own renders through the same persona
  lenses. It gives no scores. It can miss what an independent panel would find, so gate G2 (spec §19) stays open.

## 2. The three panels

### 2.1 The four concepts

| Concept | Control |
|---|---|
| Das Band (ruler) | a horizontal tape with a fixed needle, 8 dp detents |
| Drehrad (wheel) | a thumb dial, 6° per detent, relative, no inertia |
| Regler (slider) | a rail with non-linear absolute stops and ± nudges |
| Zwei Schritte (steps) | S0 mode tiles, then a chip row and a relative value bar |

### 2.2 Panel 1: experienced users (6 simulated personas (AI), not real people; not a clinical or usability study)

The personas were:
- P1, an AutoISF looper, quasi-FCL;
- P2, an endocrinology nurse;
- P3, the parent of a T1D teen;
- P4, a low-vision user (TalkBack, font 1,3);
- P5, walking, one-handed, wet finger;
- P6, a human-factors engineer.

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
- **Regler:** only P1's score survived (8 / 7 / 8). P1 wants "Öffnen mit: Insulin".
- **Zwei Schritte:** only the times above survived.

Main findings:
- **Band:**
  - the full-width drag fights the back-gesture edge;
  - drag left = more sent first drags the wrong way;
  - 45 g and 1,5 IE need long drags;
  - dense ticks look "like a measuring tool, not a calm screen";
  - at 8 dp the haptics blur;
  - P4 falls back to 45 taps of +.
- **Drehrad:**
  - the slowest design;
  - circular drags cannot be done with explore-by-touch;
  - the thumb arc is off-centre;
  - in carbs mode the grams (44 sp) outrank AAPS's answer (40 sp);
  - good: the amber gauge near max, and clockwise = more.
- **Regler:** the 20 dp insulin stops slip to 1,25 or 1,75, and 47 g needs nudges. It was liked as "a volume slider".

### 2.3 Panel 2: newcomers (6 simulated personas (AI), not real people; not a clinical or usability study)

The personas were:
- P1, newly diagnosed;
- P2, a teen of 16;
- P3, 70 years old, with tremor, font 1,3;
- P4, a mostly-FCL user like the owner;
- P5, German only, reads labels literally;
- P6, a sceptic of automation.

The tasks were:
- T1, give exactly 1,00 IE of your own;
- T2, enter 45 g, read the answer, then change to 42 g;
- T3, in a low of 3,9 ↘, record 15 g and give no insulin.

A ✓ means done without a slip, and ~ means done after a slip. Ratings are 1–5.

| Design | ✓ / ~ | Ruhe | Einfach | Vertrauen | Mean |
|---|---|---|---|---|---|
| Band | 13 / 5 | 4,0 | 3,3 | 3,5 | 3,6 |
| Drehrad | 14 / 4 | 3,3 | 2,8 | 3,5 | 3,2 |
| Regler | 16 / 2 | 4,5 | 4,2 | 3,7 | 4,1 |
| **Zwei Schritte** | **17 / 1** | **4,7** | **4,0** | **4,5** | **4,4** |

First choices:
- Zwei Schritte: P1, P3, P5 and P6.
- Regler: P2, and P4, who dislikes "an extra screen on every bolus".
- Nobody chose Band or Drehrad first.

Interactions needed to reach "prüfen":

| Task | Band | Drehrad | Regler | Zwei Schritte | 1611 today |
|---|---|---|---|---|---|
| T1 (1,00 IE) | 3 | 3 | 3 | 3 | 1 (the 1,0 pill) |
| T2 (45 → 42 g) | ~7 | ~7–8 | ~5 | ~4 | – |
| T3 (15 g, low) | 2 | 2–3 | 2 | 3 | – |

Remarks:
- **Zwei Schritte:**
  - "one question at a time";
  - "AAPS jetzt, ohne KH" already answers "do I need insulin?";
  - P5 wants full words on the tiles;
  - P3 prefers the 56 dp chips to the bar.
- **Regler:** tap-to-jump was distrusted. P6: "halfway is 2 IE, not 3: the scale misleads".
- **Band:** lift-off moved 1,00 to 1,05, and a resting finger made the ticks chatter (P3).

### 2.4 Safety and human-factors judge (simulated personas (AI), not real people; not a clinical or usability study)

| Design | Now | After its own must-fixes |
|---|---|---|
| Zwei Schritte | 7 | **9** |
| Band | 7 | 8,5 |
| Regler | 5 | 7 |
| Drehrad | 5 | 6,5 |

The judge set these cross-cutting must-fixes:
- X1: quick semantics for insulin chips;
- X2: a correction never becomes fixed;
- X3: the lift-off rule;
- X4: no accelerating repeat;
- X5: review only a settled value;
- X6: the max-carbs wall never reads as "covered";
- X7: the mode at opening and its reset;
- X8: TalkBack and large font;
- X9: the conflict with sheet dismiss;
- X10: today's features stay reachable;
- X11: the anti-stacking fact stays on the main screen;
- X12: haptics are never the only cue.

The Band-specific fixes were:
- R1: no momentum;
- R2: 12 dp detents;
- R3: a cue for amounts under 1 IE.

The spec traces every fix in §15.

## 3. Verdict

- **Zwei Schritte wins.** It came first on confidence, newcomer success (17 of 18 tasks without a slip), speed for a meal, and safety after its fixes.
  - Its weak points are the extra step for the quasi-FCL owner and the bar under tremor.
  - The answers are the long press straight to carbs, the one-tap S0 correction, chips first, hysteresis, and the ± ends.
- **Regler** becomes Variant B (one sheet with tabs), without its absolute scale and tap-to-jump.
- **Band** becomes Variant C (A with a tape), with R1 to R3 fixed.
- **Drehrad** is not offered. Its near-max amber cue, fixed gearing and "Warum ›" are grafted into the winner.

## 4. Render walk-through of the prototype

> **simulated personas (AI), not real people; not a clinical or usability study.** This walk-through was done by the
> building agent, not by an independent panel, and it gives no scores.

The prototype was rendered: 106 frames in 7 German sets, dark, light and night, at font 1,0 and 1,3, on 776 and 745 dp.
The building agent then went through them with the panels' persona lenses. It changed the prototype where a lens found a
problem, and rendered again.

| Lens | What the first renders showed | Change in the prototype |
|---|---|---|
| Panel 1 P5, walking (a glance) | the facts line wrapped to two lines at font 1,0 ("letzter Bolus … vor / 42 Min.") | shorter words, "Bolus 1,00 IE vor 42 Min.": one line at 1,0 |
| Panel 1 (Drehrad finding: grams outrank the answer) | while dragging, the grams turned the carbs colour and pulled the eye away from the insulin hero | the grams stay neutral ink always (spec I2) |
| Panel 2 P6, sceptic, and P1, newly diagnosed | before anything was chosen, insulin mode showed a big blue "0,00 IE", and carbs mode "rechnet …" at 0 g. Both read like an amount or like work going on | a quiet grey "–" and no reasons until a value is chosen |
| Panel 2 P5, literal reader | the reasons said "für 45 g" just above "Du isst 45 g" | the grams are said once; the reasons repeat them only at the max ("für 48 g, das Maximum", X6) |
| Panel 2 P3, tremor, and Panel 1 P6 | the carbs wall's words took two lines, so the status slot under the bar was kept two lines high on every screen, only so that the chips would not jump at the wall | one line ("Stopp: AAPS nimmt höchstens 48 g auf einmal."); the status line shrinks rather than wraps, so its slot is one line high everywhere and nothing moves at a wall |
| Panel 1 P4, low vision, font 1,3 | B in a low at font 1,3 pushed the chips under the fold (the test failed) | in B the tabs are the title, and the separate header is gone. Everything fits, and the test passes |
| Panel 1 P4, TalkBack | the tape (C) had no adjust action | one step per swipe, as on the bar |
| Panel 2 P2, teen | the selected insulin chip showed drop, ✓ and amount, which crowded it | the selected chip shows ✓ and the amount |
| All, the tightest phone | no set for three-button navigation | a 745 dp set at font 1,3: hero, control, chips and links on screen in every frame |

What held up in the walk-through:
- **Insulin is always the biggest number,** blue with the drop. The test checks this in every frame.
- **The two modes cannot be mistaken.** Each has its own title, icon, unit and ink.
- **The low card is on top** in S0, carbs and insulin, and nothing is locked.
- **The walls say in words why the value stops.**
- **0,50 and 5,00 look different** (half a pip against five amber pips with words), so a 10x slip is visible.

## 5. Open for gate G2

These are for the real render re-panel (spec §19). The walk-through did not settle them:

1. At font 1,3, "Loslassen, dann prüfen" wraps to two lines in the primary while dragging. It fits, but it is busy.
2. In carbs mode at 0 g, the reasons line keeps its slot empty, so nothing jumps when the answer comes. Is the gap read as calm, or as something missing?
3. At font 1,3, Details scrolls under the chevron. Is the "more below" cue found?
4. In the light theme, a selected carbs chip has a dark outline and a selected insulin chip a blue fill. Is that difference read as meaning, or as noise?
5. In B, is the quiet "Noch nichts abgegeben" under the tabs still seen?
6. Panel 1's remark on C ("a measuring tool") is probably still true of the tape.
7. The held − / + repeat is in the model and its tests, but the prototype's ends do not draw it yet.
8. Haptics, a wet finger and the real feel of 12 dp per step can only be judged on the phone, after the owner's go.

## 6. B calm (B2): render panel and review fixes

> **simulated personas (AI), not real people; not a clinical or usability study.** The panel below rated renders. It
> is not evidence about real users, and it does not show that the design is safe or usable.

After the owner's "Still super busy. I want it way calmer.", B was rebuilt as "B calm" (B2, spec §23). A render panel
of eight simulated personas (AI), not real people; not a clinical or usability study, then rated the old B and the B2 renders, from 1 to 10. The roles: P1 an AutoISF
looper, quasi-FCL (like the owner); P2 an endocrinology nurse; P3 the parent of a T1D teen; P4 low vision, TalkBack,
font 1,3; P5 walking, one-handed, wet finger; P6 a human-factors engineer; P7 newly diagnosed; P8 70 years old, tremor,
font 1,3.

| Mean of the eight | Calm | Clarity | Confidence |
|---|---|---|---|
| Old B | 2,9 | 4,6 | 5,3 |
| B2 | 7,9 | 7,0 | 6,9 |

| Set | Calm | Clarity | Confidence |
|---|---|---|---|
| Old B, 776/1,0 | 3,0 | 4,8 | 5,4 |
| Old B, 776/1,3 | 2,5 | 4,3 | 5,0 |
| B2, 776/1,0 dark | 8,1 | 7,1 | 7,0 |
| B2, 776/1,3 dark | 7,5 | 6,9 | 6,9 |
| B2, 745/1,3 dark (jumps, empty space, wraps) | 6,9 | 6,7 | 6,8 |
| B2, 412/1,0 | 8,4 | 7,3 | 7,0 |
| B2, light | 8,0 | 7,3 | 7,1 |
| B2, night | 8,2 | 7,1 | 7,0 |

The panel's findings, and a safety and code review of the same build, were then fixed (spec §23.29): the insulin
number no longer leads in a low, the start words sit at their values, the sheet keeps its height for the whole open
sheet and takes the content's height instead of an empty full height, the primary keeps one line at 1,3, no "·" hangs
at a line's end, falling fast looks the same on both tabs, and the insulin tab's red card leads to carbs. **The fixed
renders have not been rated again.** The scores above are for B2 before these fixes.

## 7. B calm typography polish (T3): render panel

simulated personas (AI), not real people; not a clinical or usability study

> The panel below rated renders. It is not evidence about real users, and it does not show that the design is safe or
> usable.

The owner, 1 Dec, on frame 02: "the text is a bit close to the bolus unit, and it looks a bit bulky, blocky, like a
bit too big". The polish chose T3 (spec §23.30). The same eight simulated personas (AI), not real people; not a clinical or usability study, as in section 6 then compared
the frames of commit 7a03ec492c ("before") with T3 ("after"), from 1 to 10, against the owner's words: is the text
still too close, is the number still bulky, and is the hero still the main thing and readable? They looked at
[`compare_B2_before_after.webp`](renders/compare_B2_before_after.webp),
[`compare_B2_typography.webp`](renders/compare_B2_typography.webp) and the six B2 contact sheets (frames 02, 03, 06,
10, 12, 14, 17, 18 and 25 at 776, 745 and 412 dp; dark, light and night; font 1,0 and 1,3).

| Persona (simulated personas (AI), not real people; not a clinical or usability study) | Calm | Clarity | Confidence | Remark |
|---|---|---|---|---|
| P1 AutoISF looper like the owner | 7 → 8,5 | 8 → 8,5 | 8 → 8,5 | Reads as "a number with its unit", not a block. |
| P2 Endocrinology nurse | 7 → 8 | 8 → 8 | 8 → 8 | The sum is complete with units; 0,50 and 5,00 still differ. |
| P3 Parent of a T1D teen | 7 → 8 | 8 → 8 | 7 → 8 | Less alarming; "Nur KH eintragen" still loud in a low. |
| P4 Low vision, TalkBack, font 1,3 | 7 → 8 | 8 → 8 | 8 → 7,5 | The air helps, but the digits at 1,3 went 36 → 32 dp: not smaller. |
| P5 One-handed walker | 7 → 8 | 8 → 8,5 | 8 → 8 | A quicker glance; targets, bar and dock unchanged. |
| P6 Human-factors engineer | 6,5 → 8 | 7,5 → 8,5 | 8 → 8 | ~20 dp to the reasons against ~50 dp to the bar; hero still by far the largest. |
| P7 Newly diagnosed adult | 6 → 7,5 | 7 → 7,5 | 7 → 7,5 | Less intimidating; "gerundet" and "aktiv" stay jargon. |
| P8 70 years old, tremor, font 1,3 | 7 → 7,5 | 7,5 → 7,5 | 7,5 → 7,5 | Medium strokes still read solid; do not shrink it further. |
| **Mean of the eight** | **6,9 → 8,0** | **7,8 → 8,1** | **7,8 → 7,9** | |

None of the eight found the text too close any more. Five said the number is no longer bulky; P1 said "much less",
P3 "less alarming" and P7 "less intimidating". All eight saw the hero first. The only dip is confidence at font 1,3 (P4), where the number is smaller: that is open point 11 of spec §23.26. The panel's
other note, that the glucose fact is now the one bright token in the quiet line, is kept on purpose and written into
spec §23.4 and §23.30.
