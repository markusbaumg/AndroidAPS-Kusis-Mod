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
| 10 | [DOSING_REVIEW_R10_calm_wizard.md](DOSING_REVIEW_R10_calm_wizard.md) | Build 1614 candidate: calm wizard B wired as Calm home's insulin sheet (hook H9, the sheet's hand-offs, the long press, the switch back to 1613's keypad) | Fix first, no veto: R10-1 (Anpassen live during a prepare) before the phone build; R10-2 to R10-4 display and test fixes. All fixed in "Calm wizard B wiring: review fixes". [Re-check of R10-1](DOSING_REVIEW_R10_calm_wizard.md#re-check-of-r10-1-commit-f7d35bc3c6) at `f7d35bc3c6`: ship, for the phone check G2 and the owner's go. Built as a signed pair at versionCode 1614; on the maintainer's phone for testing before 1616 |
| 11 | pre-code review of the plan; code: [DOSING_REVIEW_R11_sheet_prefs.md](DOSING_REVIEW_R11_sheet_prefs.md) | Build 1615 candidate: start values on the calm sheet (a pre-filled carbs or insulin amount), the first tab as a setting, the faster bar (7 dp), the §23.26 decisions and R10's optional hardening | Pre-code: **go with changes**, no veto. R11-1 to R11-9 set the rules for withholding a start value, applying and taking it back, the one hand-off (a start value is a fixed amount: the quick path with its checks), no blind taps, the settings, the words, additive facts and the hardening ([spec §25.5](../insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#255-where-each-pre-code-requirement-is-met-r11)). Code at `9dc854e66a`: **fix first, no veto**. R11-F1 (a bar touch that ends on the start value, or Genau and back, makes it an own amount, and its rules stop taking it back) before the phone build; R11-F2 (a test) and R11-F3 (a wording) with it; R11-F4 is information. All fixed in "Calm sheet preferences: review fixes" ([spec §25.11](../insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#2511-review-fixes-dosing-review-r11-ux-review-code-review)); [Re-check](DOSING_REVIEW_R11_sheet_prefs.md#re-check-commit-3b1eef07b8) at `3b1eef07b8`: **ship**, for the phone check G2 and the owner's go. Built as a signed pair at versionCode 1615; not installed on its own, it is part of 1616 |
| P8 UP05-U1 | [DOSING_REVIEW_P8_UP05-U1.md](DOSING_REVIEW_P8_UP05-U1.md) (author's evidence: [DOSING_REVIEW_P8_ecarbs_failed_bolus.md](DOSING_REVIEW_P8_ecarbs_failed_bolus.md)) | Upstream `646ed8b55b` on build 1614: the eCarbs of a failed, refused, dropped or replaced bolus are no longer stored (branch `kusi/4.0.0-p8-ecarbs-failed-bolus`, `5b255fae89`) | Ship, no veto. One KUSI_CHANGES sentence before the install (P8U1-2, added with build 1617), tests suggested (P8U1-7, open). Cherry-picked unchanged into build 1617 (`kusi/4.0.0-r22`, on top of 1616). Built as a signed pair at versionCode 1617 from `8b92cabe4e`; on the phone since 2 Dec 2026, the watch still runs 1616 and gets 1617 next |

Build 1612 (Calm home's Glass design with two glasses) has no review of its own: it is UI only, inside
`:kusi:calmhome`, and changes no dosing path, insulin flow, low rule, lock, warning or dismiss rule. The dosing
equivalence check passed on 1612: `checkDosingEquivalence` finds the same dosing code as the installed builds it
lists, and no file under the dosing paths differs from build 1611
([KUSI_CHANGES: Build 1612](../KUSI_CHANGES.md#build-1612)).

Build 1613 (Calm home's insulin sheet shows active insulin with the calculator's minus sign; Glass setting name) is
display only, inside `:kusi:calmhome`. The amount given is unchanged: it is still the calculator's result after
constraints. An independent dosing review found no veto (SHIP). `checkDosingEquivalence` passed, and no file under
the dosing paths differs from build 1612 or 1611 ([KUSI_CHANGES: Build 1613](../KUSI_CHANGES.md#build-1613)).

Build 1614 (the calm sheet as the insulin sheet's first screen, hook H9) had round 10 at `a73c334a7f`:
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
and was on the maintainer's phone for testing from 2 Dec 2026, before 1616. The pre-code review of the wiring plan
("go with changes") set R1 to R6; where each is met is in
[the calm wizard spec §24.3](../insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#243-the-pre-code-veto-r10-r1-to-r6-and-where-each-is-met)
and in section 4 of the review.

Build 1615 (branch `kusi/4.0.0-r20`, on top of 1614) had the pre-code review R11 of its plan: **go with
changes**, no veto. A start value puts a number on the sheet that the user did not choose on that screen, so it is
treated as a fixed amount: it is withheld (0 with the reason, never a lock) in a low or within 2 h of one, with old,
low (under 5,0) or falling glucose, with 1,00 IE or more active, within 2 h of a bolus or carbs, with active or pending
carbs, a zero temp, a raised target or a changed profile, at night and near the max bolus, and whenever the quick
amounts are off; the untouched insulin start value goes through the quick path (S6 "feste Menge, ohne Rechner", the
quick checks at the end of the hold) and takes no tap in the first 1,42 s. No dosing code changed
(`checkDosingEquivalence` passes, no file under the dosing paths differs from `origin/feature/kusi/4.0.0`), and every
amount still goes through today's prepare, confirm, hold and commit. **Dosing review R11 of the code is required
before the phone** ([KUSI_CHANGES: Build 1615](../KUSI_CHANGES.md#build-1615),
[the calm wizard spec §25](../insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#25-build-1615-candidate-faster-bar-first-tab-start-values)).

Round 11 of the code, at `9dc854e66a` ([DOSING_REVIEW_R11_sheet_prefs.md](DOSING_REVIEW_R11_sheet_prefs.md)): **fix
first, no veto**. No dosing code changed (`checkDosingEquivalence` passes, no file under the dosing paths differs from
`origin/feature/kusi/4.0.0` or build 1614). A start value never gives or records anything by itself; the untouched
insulin start value takes the quick path with its checks at the tap and at the end of the hold; a low or old glucose
always opens Kohlenhydrate and never locks Insulin; the faster bar keeps one detent per step, hard walls and no fling;
R10's hardening is in with a test. Before the phone build, R11-F1 must be fixed: a bar touch that ends on the start
value, or Genau and back, turns it into an own amount without a chosen value, and from then on its rules (active
insulin, falling, a recent low, bolus or carbs) no longer take it back. R11-F2 (a controller test) and R11-F3 (a
wording) should go with it. A short re-check of the fix is asked for, then the phone check G2 and the owner's go.

The fixes are in the commit "Calm sheet preferences: review fixes", all inside `:kusi:calmhome`
([spec §25.11](../insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#2511-review-fixes-dosing-review-r11-ux-review-code-review)):
R11-F1, the flag of an untouched start value is cleared only when the owner changes the value (a lift on another value,
a ± step that moves, a word, a key, a tab switch); a touch that ends on the start value and Genau keep it under its
rules, with four tests that fail on the old behaviour. R11-F2 adds the controller test, R11-F3 corrects the wording
(the optional stricter carbs rule is not added). With the UX and code reviews, each stricter or display only: every
insulin hand-off of the sheet counts only on the entry screen; Pen-Dosis opens S5 again while the calculator is not
ready (entry screen, not busy); "Fingerstich eingeben" also at 0 g with old glucose (a navigation); the quick-off words
come before a start value's words and say "kein Startwert". `checkDosingEquivalence` passes and no file under the
dosing paths changed. The reviewer re-checked the fixes at `3b1eef07b8`
([re-check](DOSING_REVIEW_R11_sheet_prefs.md#re-check-commit-3b1eef07b8)): R11-F1 holds, the tests fail without
each part of it, and the other changes are each stricter or display only; `checkDosingEquivalence` passes and the
dosing paths are unchanged. **Ship**, for the phone check G2 and the owner's go. Build 1615 is built as a signed phone
and watch pair at versionCode 1615 from `72f2246f2b` (the code of `3b1eef07b8`). It was not installed on its own; it
is part of 1616.

Build 1616 (branch `kusi/4.0.0-r21`, on top of 1615) merges two packages that were each built and
reviewed on their own branch first. It has no dosing review: neither package changes a dosing path, a lock or a
warning rule, `checkDosingEquivalence` passes and no file under the dosing paths differs from
`origin/feature/kusi/4.0.0` ([KUSI_CHANGES: Build 1616](../KUSI_CHANGES.md#build-1616)). Build 1616 is
built as a signed phone and watch pair at versionCode 1616 from `dc154fa8dd` and has been on the phone and the watch
since 2 Dec 2026.

- The Database copy (`:kusi:dbexport`, from `kusi/4.0.0-db-export`) reads the database over its own read-only
  connection and writes a file. What the copy holds, who can read it and what keeps it away from the loop are in
  [PRIVACY_REVIEW_DB_EXPORT.md](PRIVACY_REVIEW_DB_EXPORT.md). The independent review of the branch said **fix
  first**; its findings (part files left by a stop of AAPS, an error inside the export, the sync before close, the
  warning's words) are fixed in "P10-db-export: review fixes" on that branch.
- The surfaces package (from `kusi/4.0.0-surfaces`: one age and loop rule, "IE" and the decimal comma in German, the
  widget's screens in the phone's language) is display only. A review of every dose text it touches (the watch
  confirm and inputs, the phone's prime/fill confirm, the widget's bolus screens) said **fix first**: the stock watch
  screens still said "U" next to a confirm that said "IE", and the phone's prime/fill confirm kept its point and "U". All
  fixed in "P6-surfaces: review fixes" on that branch; the widget's quick-bolus confirm (compiled in, switched off)
  is recorded as a test-app-only gap. Nothing is parsed back, sent or dosed from these texts.
- Merged on top of 1615, the calm sheet and its confirm say the same unit: both take AAPS's own unit word ("IE" in
  German, "U" in English) with two decimals, as Calm home now does everywhere.

Build 1617 (branch `kusi/4.0.0-r22`, on top of 1616) is build 1616 plus exactly one `DOSING:` change, so
that it goes onto the phone alone: the eCarbs of a failed, refused, dropped or replaced bolus are no longer stored
(upstream `646ed8b55b`), reviewed in [DOSING_REVIEW_P8_UP05-U1.md](DOSING_REVIEW_P8_UP05-U1.md): **ship, no veto**.
The track's three commits are cherry-picked with `-x`; the code is byte for byte the reviewed `5b255fae89` (the same 8
files, the same hunks and blobs, the same patch id as `kusi/4.0.0-r19..5b255fae89`), so the review holds without a new
round. `checkDosingEquivalence` passes and no file under the dosing paths differs from `origin/feature/kusi/4.0.0` or
from 1616: the fix is in the bolus path, which the dosing paths do not cover, and the tests are its evidence. P8U1-2's
sentence is in [KUSI_CHANGES](../KUSI_CHANGES.md#ecarbs-failed-bolus); P8U1-7's extra tests are not added, because
they would change the reviewed diff ([KUSI_CHANGES: Build 1617](../KUSI_CHANGES.md#build-1617)). Build 1617
is built as a signed phone and watch pair at versionCode 1617 from `8b92cabe4e` and has been on the phone since 2 Dec
2026; the watch still runs 1616 and gets 1617 next (1617 changes nothing in the phone–watch data contract).

Each review names its branch and commit. Install a build only at a quiet moment, with the phone and the watch as a
matched pair, and check the loop runs and IOB afterwards.
