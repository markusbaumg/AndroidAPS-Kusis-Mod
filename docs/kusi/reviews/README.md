# Dosing reviews

Every change of this mod that can change how much insulin is given, or when, has a written review: what changed,
why, its effect on the dose with numbers, the tests that failed before and pass after, and how to revert it. The
code changes are separate `DOSING:` commits, merged only on the maintainer's decision. The changes themselves, by
area and for users, are in [KUSI_CHANGES.md](../KUSI_CHANGES.md); every core file they touch is in
[KUSI_PATCHES.md](../KUSI_PATCHES.md).

| Round | Review | What it covers | Outcome |
|---|---|---|---|
| 1 | [DOSING_REVIEW.md](DOSING_REVIEW.md) | Track dosing-guards: SMB delivery ratio default 0.2, the exercise target in mg/dL with a range guard, watch-step guards and the phone as step source, automation states that fail safe, SMB minutes above 120 read unclamped, the AutoISF division-by-zero fallbacks, the Libre correction carried over from 3.4 | In the 4.x builds. Two items only add a test: SMB minutes and the division fallbacks (not needed in the port) |
| 2 | [DOSING_REVIEW_R2.md](DOSING_REVIEW_R2.md) | Three tracks. Loop-timing: the loop trigger counts the SMB interval with the gate's 6 s tolerance, and the SMB triangle is cleared at the start of a run. Dash-fixes: the DASH 16.15 U bolus fix. Phone-battery: the NSClient wake lock, the UKF save rate, the phone sensors | In the 4.x builds. Not ported, with the reason: DASH daylight-saving handling and an unconfirmed DASH temp basal reported as set |
| 3 | [DOSING_REVIEW_R3.md](DOSING_REVIEW_R3.md) | Two tracks. Every-reading: at loop interval 1 every reading runs the loop. Limits-history: the SMB-minutes upper limit 600, a history cleanup that keeps records still in force, the "keep history" setting | In the 4.x builds |
| 3 | [DOSING_REVIEW_R3_loop_default.md](DOSING_REVIEW_R3_loop_default.md) | Loop interval default 1 instead of 5 | In the 4.x builds |
| 6 | [DOSING_REVIEW_R6.md](DOSING_REVIEW_R6.md) | Track ns-bolus: carbs always go up to Nightscout as "Carb Correction", so they cannot replace the record of their bolus | Reviewed again on the 4.x tip in round 8 |
| 7 | [DOSING_REVIEW_R7_widget.md](DOSING_REVIEW_R7_widget.md) | The "AAPS kusi" home widget starts with the 3.4 widget's tint and quick-bolus amounts; the quick bolus stays off | In the 4.x builds |
| 8 | [DOSING_REVIEW_R8_insulin_flow.md](DOSING_REVIEW_R8_insulin_flow.md) | Calm home's insulin flow: hooks, paths, what was attacked, findings, tests, residual risks | Ship for the matched pair build, no veto. In build 1611 |
| 8 | [DOSING_REVIEW_R8_no_low_lock.md](DOSING_REVIEW_R8_no_low_lock.md) | No insulin lock in a low on the home widget, the lock widget and the watch picker; every other lock stays | Ship, no veto. In build 1611 |
| 8 | [DOSING_REVIEW_R8_ns_carbs.md](DOSING_REVIEW_R8_ns_carbs.md) | The round 6 Nightscout carbs fix on the 4.x tip | Ship, no veto. In build 1611 |
| 9 | [DOSING_REVIEW_R9_r16_integration.md](DOSING_REVIEW_R9_r16_integration.md) | Integration of build 1611: every dosing path equals its reviewed branch, the same low rule on every screen, no other lock weaker | Ship 1611 as the matched phone and watch pair, no veto |
| 10 | [DOSING_REVIEW_R10_calm_wizard.md](DOSING_REVIEW_R10_calm_wizard.md) | Build 1614 candidate: calm wizard B wired as Calm home's insulin sheet (hook H9, the sheet's hand-offs, the long press, the switch back to 1613's keypad) | Fix first, no veto: R10-1 (Anpassen live during a prepare) before the phone build; R10-2 to R10-4 display and test fixes. All fixed in "Calm wizard B wiring: review fixes". [Re-check of R10-1](DOSING_REVIEW_R10_calm_wizard.md#re-check-of-r10-1-commit-f7d35bc3c6) at `f7d35bc3c6`: ship, for the phone check G2 and the owner's go. Built as a signed pair at versionCode 1614, not installed |

Build 1612 (Calm home's Glass design with two glasses) has no review of its own: it is UI only, inside
`:kusi:calmhome`, and changes no dosing path, insulin flow, low rule, lock, warning or dismiss rule. The dosing
equivalence check passed on 1612: `checkDosingEquivalence` finds the same dosing code as the installed builds it
lists, and no file under the dosing paths differs from build 1611
([KUSI_CHANGES: Build 1612](../KUSI_CHANGES.md#build-1612)).

Build 1613 (Calm home's insulin sheet shows active insulin with the calculator's minus sign; Glass setting name) is
display only, inside `:kusi:calmhome`. The amount given is unchanged: it is still the calculator's result after
constraints. An independent dosing review found no veto (SHIP). `checkDosingEquivalence` passed, and no file under
the dosing paths differs from build 1612 or 1611 ([KUSI_CHANGES: Build 1613](../KUSI_CHANGES.md#build-1613)).

Build 1614 (candidate: the calm sheet as the insulin sheet's first screen, hook H9) had round 10 at `a73c334a7f`:
[DOSING_REVIEW_R10_calm_wizard.md](DOSING_REVIEW_R10_calm_wizard.md), **fix first, no veto**. No dosing code changed
(`checkDosingEquivalence` passes, no file under the dosing paths differs from build 1612 or 1613), and every amount
goes through today's prepare, confirm, hold and commit. Before the phone build, R10-1 must be fixed: the Anpassen page
stays live while AAPS prepares a dose, so the confirm can offer a dose for inputs the user has just changed. A short
re-check of that fix was asked for. R10-1 to R10-5 (R10-5 taken as an optional tightening) are fixed in the commit "Calm
wizard B wiring: review fixes" on the same branch, together with the UX and code reviews' findings, all inside
`:kusi:calmhome`; `checkDosingEquivalence` passes again and no file under the dosing paths differs
([the calm wizard spec §24.9](../insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#249-review-fixes-2-dec-commit-calm-wizard-b-wiring-review-fixes)).
The reviewer re-checked R10-1 at `f7d35bc3c6`
([re-check](DOSING_REVIEW_R10_calm_wizard.md#re-check-of-r10-1-commit-f7d35bc3c6)): each part of the fix stops the case
on its own, the tests fail when any part is taken out, and the commit adds no dosing risk; **ship**, for the phone
check G2 and the owner's go. Build 1614 is built as a signed phone and watch pair at versionCode 1614 from that commit
and is not installed. The pre-code review of the wiring plan ("go with changes") set R1 to R6; where each is
met is in
[the calm wizard spec §24.3](../insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#243-the-pre-code-veto-r10-r1-to-r6-and-where-each-is-met)
and in section 4 of the review.

The Database copy (`:kusi:dbexport`, in flight on `kusi/4.0.0-db-export`) has no dosing review: it reads the database
over its own read-only connection and writes a file, and no file under the dosing paths changes
(`checkDosingEquivalence` passes). What the copy holds, who can read it and what keeps it away from the loop are in
[PRIVACY_REVIEW_DB_EXPORT.md](PRIVACY_REVIEW_DB_EXPORT.md).

Each review names its branch and commit. Install a build only at a quiet moment, with the phone and the watch as a
matched pair, and check the loop runs and IOB afterwards.
