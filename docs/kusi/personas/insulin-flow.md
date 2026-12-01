# Calm home insulin flow: six personas

> These testers are **simulated personas (AI), not real people; not a clinical or usability study.** Their scores
> are a structured design critique, not evidence. Every value they saw is synthetic.

One panel of six personas judged the phone's insulin flow twice: first three competing design directions as mocks,
then the built flow as renders of the real code. The flow itself, every rule and every fix are in its
[design record](../insulin-flow/DESIGN_AND_PLAN.md); the dosing review is
[round 8](../reviews/DOSING_REVIEW_R8_insulin_flow.md). Back to [all panels](README.md).

## The personas

| | Persona |
|---|---|
| P1 | An AutoISF power user |
| P2 | A 72-year-old reading German at font size 1,3 on the smallest frame (745 dp) |
| P3 | A newly diagnosed teen |
| P4 | A red-green colour-blind engineer |
| P5 | A partner giving insulin to a child at 3 a.m. |
| P6 | A diabetes nurse |

Each walked five tasks: a meal of 45 g, a correction at 11,8, a pen dose of 4 U, a bolus while low, and a meal with
20-minute-old glucose. Each task was scored for speed, confidence, calm and error-proofness, from 1 to 10.

## Design panel: three directions

| | meal-first | one-screen | watch-family |
|---|---|---|---|
| Mean of the four scores (1–10) | **7,6** | 6,1 | 7,5 |
| Meal 45 g, taps from Calm home (today 7) | **5** | 7 | 6 |

meal-first won narrowly, on the condition that watch-family's best pieces were grafted in. The panel's twelve critical
issues went into the final spec, for example: the confirm's big number must be the dose AAPS parked (C1); a pen dose
must never be pumped (C2, C5); a correction at 0 g must not need token carbs (C3); a fingerstick typo must not dose
during a hypo (C6); a field must never clamp silently (C7); "was it sent?" must be answered (C11)
([design record §4](../insulin-flow/DESIGN_AND_PLAN.md#4-how-the-design-was-chosen)).

## Build panel (30 Nov 2026)

The same six personas, role-plays over 30 renders of the built flow. **Gate passed:** no critical misreading in the
product, mean 8,0 (the design panel's winner scored 7,6 before it was built), lowest persona mean 7,50, lowest single
score 7.

| Persona | Speed · Confidence · Calm · Error-proofness | Mean |
|---|---|---|
| P1 AutoISF power user | 9 · 9 · 8 · 8 | 8,50 |
| P2 72, German, font 1,3, 745 dp | 7 · 8 · 8 · 8 | 7,75 |
| P3 Newly diagnosed teen | 9 · 8 · 8 · 7 | 8,00 |
| P4 Red-green colour-blind engineer | 8 · 8 · 8 · 8 | 8,00 |
| P5 Partner bolusing at night | 8 · 9 · 8 · 8 | 8,25 |
| P6 Diabetes nurse | 8 · 7 · 8 · 7 | 7,50 |
| **Mean** | **8,2 · 8,2 · 8,0 · 7,7** | **8,0** |

Taps from Calm home (protection off; +1 with the fingerprint): meal 45 g 5, correction at 11,8 3, quick 1,0 U 3, pen
4 U 5, pen 8 U above max bolus 6 (German at 1,3 on 745 dp one scroll more), trying while LOW 3 plus one scroll,
glucose 20 min old with a meal 9. The design panel's critical issues as built: C1, C3, C6, C7, C11 fixed; C2 cannot
happen (the pen has its own entry); C12 gone (no lock in a low); C4 and C5 in place by the spec, not rendered.

The panel's three must-fix items (M1 to M3, all display only) were fixed right after it
([design record §15](../insulin-flow/DESIGN_AND_PLAN.md#15-build-panel-and-dosing-re-check-30-nov-2026)), and its four
should-fix items were built in 1611
([§16](../insulin-flow/DESIGN_AND_PLAN.md#16-build-1611-panel-polish-30-nov-2026)). One of them: in a low the quick
amounts now come before the keypad. The nurse (P6) would add friction in an urgent low; the owner kept the single
hold there ([design record §13](../insulin-flow/DESIGN_AND_PLAN.md#13-open-points-for-the-owner), point 6).
