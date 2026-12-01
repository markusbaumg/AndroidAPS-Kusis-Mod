# Calm home: the build rounds

> These testers are **simulated personas (AI), not real people; not a clinical or usability study.** Their scores
> are a structured design critique, not evidence. Every frame they judged is a render of the real code with
> synthetic data.

After the [mock-up panel](calm-home-mockups.md), the built Calm home went back to the same personas, in rounds of
five, on renders of the real code. Each round has a pass gate; a critical misreading always fails it. The design
changes that answered each round are in the
[design and build plan](../calm-home/DESIGN_AND_PLAN.md), in the section named below. Back to
[all panels](README.md).

| Round | What was judged | Result | Answered in |
|---|---|---|---|
| Ship round (28 Nov 2026) | Three panels of five on the first built screens | **Gate not passed:** one critical misreading; mean confidence 7,0 / 7,0 / 7,1 | [§11.6](../calm-home/DESIGN_AND_PLAN.md#116-fixer-round-28-nov-the-review-findings-what-changed), "Beta panels (merged)" |
| Re-panel of build 1603 (29 Nov) | The fixed build | **Passed** at 7,57, with two borderline must-fixes (BG flat, pod not reached) | [§11.7](../calm-home/DESIGN_AND_PLAN.md#117-re-panel-of-build-1603-29-nov-bg-flat-and-pod-not-reached-say-what-is-true) |
| Redesign (29 Nov) | The lit-number redesign | **Gate failed on render coverage only:** frames were missing, not wrong | [§11.8](../calm-home/DESIGN_AND_PLAN.md#118-redesign-29-nov-d-hero-light-rule-swappable-hero-device), "Build panel fixes" |
| The four designs (build 1608) | Family, Halo, Glass and Orbit | **Passed**, no critical misreading; mean confidence Family 7,7, Halo 7,9, Glass 7,7, Orbit 7,9 | [§11.13](../calm-home/DESIGN_AND_PLAN.md#1113-carbs-needed-ok-and-the-panel-nits-29-nov), "Panel nits" |
| Orbit like the watch (build 1609) | Five personas; see below | **Passed** in every design | [§11.21](../calm-home/DESIGN_AND_PLAN.md#1121-build-1609-30-nov-from-the-phone-back-to-the-design) |

## Build 1609: Orbit like the watch

Five personas judged the 1609 renders. Orbit was judged in full; Family, Halo and Glass on the S24 frames and the
contact sheet, where 1609 changed them (their safety frames passed in the panel of 1608).

| | Orbit | Family | Halo | Glass |
|---|---|---|---|---|
| Mean confidence / ease / calm (1–10) | 8,2 / 7,7 / 8,3 | 7,7 / 7,8 / 7,9 | 7,9 / 7,9 / 7,9 | 7,7 / 7,9 / 7,6 |
| Picks | 3 | – | – | 2 |

The gate passed in every design: no critical misreading, no must-fix, no score below 7. On the renders the five
points of the owner's phone check are fixed; how they feel on the phone, in its own font, is the owner's to judge,
since the renders draw Roboto (`CalmWideFontTest` covers a wider font in code). Open, not blocking (the owner's call):
Orbit's foot line says "IOB", not "Active insulin" (two personas would prefer the plain words; the watch says IOB
too, and "Active insulin" on its own line cost the tightest German frames their banner text); the lit BASAL ball is
the brightest of the four; the foot line wraps by width, not at its " · "; the compact balls are tight; and Orbit's
stations differ from the watch's, on purpose (see §11.21).
