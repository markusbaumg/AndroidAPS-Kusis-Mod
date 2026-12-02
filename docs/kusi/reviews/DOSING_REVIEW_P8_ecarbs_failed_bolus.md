# DOSING review, P8: eCarbs of a failed bolus (upstream 646ed8b55b)

**Status: reviewed, SHIP, no veto.** The independent review is [DOSING_REVIEW_P8_UP05-U1.md](DOSING_REVIEW_P8_UP05-U1.md)
(verdict, findings, the reviewer's own test runs). This file holds the author's facts and evidence: what changed,
the paths it touches, the tests and their result before and after, and the dosing equivalence check. Nothing is
merged, built for the phone or installed without the review and the owner's go.

## Scope

| | |
|---|---|
| Branch | `kusi/4.0.0-p8-ecarbs-failed-bolus`, from build 1614 (`kusi/4.0.0-r19`, `287dc3d5fe`) |
| Commits | `5b255fae89` (code and tests), then the docs commit |
| Owner decision | 30 Nov 2026: the four recommended held-back upstream fixes, "yes, each alone with a dosing review". This one is the 646ed8b55b row of [KUSI_BACKPORTS section 2](../KUSI_BACKPORTS.md#2-not-ported-changes-dosing-a-delivery-gate-loop-inputs-or-loop-timing-owner-decides) |
| Upstream | nightscout/AndroidAPS `dev` `646ed8b55b` (#5491), by Milos Kozak, 10 Nov 2026 |
| Dosing math, SMB, AutoISF, limits, loop timing | not changed. No file under `kusi/whatif/dosing-paths.txt` changes |
| Loop input | **yes**: COB. Which carbs rows the app stores after a bolus that is not delivered |
| Weardata, settings, database schema | not changed (`ECarbs` is an in-memory field of `DetailedBolusInfo`, never stored or sent) |

## The bug

A meal with the cake or pizza carb type (Calm home's insulin sheet, the phone wizard, the watch wizard, a client's
wizard) or a QuickWizard with eCarbs is split into carbs now and eCarbs later. Pizza, 100 g: 80 g now and 35 g from
+60 min over 3 h. `confirm()` sent the bolus with the 80 g to the queue, and right after it a second, carbs-only entry
with the 35 g (`deliverECarbs`). The queue stores carbs only after a successful bolus (`CommandQueue.bolus`), but a
carbs-only entry has no bolus to wait for, so the 35 g were stored at once, before the pump had answered.

When the bolus then failed (pod error, no link), was refused (the running mode changed between the prepare and the
tap), dropped (a settings import, a pump that is not configured) or replaced by a newer bolus, the database held 35 g
of future carbs without their insulin and without their 80 g. From +60 min the loop counts them as COB for 3 h and
doses for them; entering the meal again stores the eCarbs a second time.

## The change

The eCarbs ride the bolus. `DetailedBolusInfo` gets `eCarbs: ECarbs?`, and `CommandQueue.bolus` stores them in the
same two places as the carbs: after a successful bolus, or at once when there is no insulin (`storeCarbs`). The
executor puts them into the bolus only when it has insulin (`eCarbsWithBolus`); without insulin it stores them at once
with `deliverECarbs`, as before.

| Path | Before | After |
|---|---|---|
| Wizard / QuickWizard with insulin, bolus succeeds (also stopped part-way: DASH answers success with the part given) | carbs after the bolus, eCarbs at once | carbs, then eCarbs, after the bolus. Same rows |
| same, bolus fails, is refused, dropped or replaced | eCarbs stored, carbs not | **neither** |
| Wizard / QuickWizard without insulin (calculated 0, or 0 after the constraints) | both at once | both at once (unchanged) |
| FIXED entry with insulin and eCarbs (a client's batch) | as the wizard | as the wizard |
| FIXED carbs only with eCarbs (CARBS-mode QuickWizard) | both at once | both at once (unchanged) |
| FIXED record only with eCarbs | eCarbs at once by `deliverECarbs` | unchanged (kusi deviation from upstream, below) |
| Phone wizard record only (`BolusWizard.executeNormal`, forced record only) | at once, own code | unchanged (file not touched) |

The stored eCarbs row is the same `CA` as before: timestamp entry time + delay, amount, duration in hours, the
entry's notes; stored with `Action.CARBS`, `Sources.Database`, like the carbs-only row of `deliverECarbs`. The user
entry log keeps one `EXTENDED_CARBS` line (timestamp, grams, delay, duration), written when the bolus is queued, as
the bolus line itself is.

### Where the port differs from upstream

- **Left out, dead code only:** `BolusWizard.executeNormal` → `executeRecordOnly` and its five dependencies,
  `MasterActionExecutor.deliverWizardBolus` removal, the wizard dialog's two error side effects, `AppNavGraph`,
  `CoreObjectsGraph`, `BolusWizardTest`. `BolusWizard.kt` is under the dosing paths (`core/objects/src/commonMain`);
  leaving it alone keeps `checkDosingEquivalence` at PASS. Its only live caller is the record-only path, which stores at
  once and has no pump answer to wait for.
- **Record only in the FIXED path (one marked line, `// KUSI: ecarbs-failed-bolus`):** upstream also moves a
  record-only entry's eCarbs into the record (stored by `executeBolus`'s record-only branch with `EXTENDED_CARBS`, the
  entry's source and the note "record"). Here a record-only entry keeps today's way: `deliverECarbs` at once, the same
  row and the same user-entry lines as build 1614. No shipped screen sends a record-only entry with eCarbs (the pen
  dose and the insulin dialog have no eCarbs); a paired client's batch could. Upstream's record-only lines in
  `executeBolus` are kept, so a `DetailedBolusInfo` that carries eCarbs is never stored without them.
- Comment lines that upstream changed only because of its dead-code removal are left as they were.

A rebase onto 4.0.1 takes upstream's version of the three files; the record-only line then becomes upstream's.

## Files

| File | What |
|---|---|
| `core/interfaces/.../pump/DetailedBolusInfo.kt` | `ECarbs`, `eCarbs`, `createECarbs()`, `copy()` carries it. Upstream code |
| `implementation/.../queue/CommandQueueImplementation.kt` | `bolus()`: `hasCarbs` counts eCarbs, they are taken off the queued command and restored after success; `storeCarbs()`. Upstream code |
| `implementation/.../bolus/MasterActionExecutorImpl.kt` | `confirm()` FIXED and wizard paths, `executeWizardBolus(eCarbs)`, `deliver` → private `executeTreatment(eCarbs)`, `executeBolus` (eCarbs UEL line; record-only branch stores eCarbs it carries), `deliverECarbs` through the helpers `eCarbsAction`, `eCarbsUelValues`, `eCarbsWithBolus`. Upstream code plus the record-only line |

## Evidence

**Tests that fail without the change.** With `DetailedBolusInfo.kt` of this branch (the field must exist for the tests
to compile) and `MasterActionExecutorImpl.kt` plus `CommandQueueImplementation.kt` of build 1614, the three test
classes ran 212 tests and **13 failed**:

| Test | Failure on 1614 code |
|---|---|
| `KusiECarbsWithBolusTest` failed bolus | the eCarbs row was stored at once, before the pump answered |
| `KusiECarbsWithBolusTest` refused by the running mode at the confirm | eCarbs stored although no bolus went to the queue |
| `KusiECarbsWithBolusTest` dropped from the queue (`cancelAll`) | eCarbs stored |
| `KusiECarbsWithBolusTest` replaced by a newer bolus | eCarbs stored |
| `KusiECarbsWithBolusTest` FIXED bolus with eCarbs that fails | eCarbs stored |
| `KusiECarbsWithBolusTest` success | eCarbs stored before the bolus was answered (expected nothing yet) |
| `KusiECarbsWithBolusTest` FIXED bolus with eCarbs that succeeds | same |
| `KusiECarbsWithBolusTest` stopped part-way | order 35 g, 80 g (eCarbs first) instead of 80 g, 35 g |
| `MasterActionExecutorImplTest` `confirm_wizardWithECarbs_sendsThemWithTheBolus` | two queue calls instead of one |
| `MasterActionExecutorImplTest` `confirm_fixedBolusWithECarbs_sendsThemWithTheBolus` | two queue calls instead of one |
| `MasterActionExecutorImplTest` `confirm_wizardWithECarbs_bolusRefused_noECarbs` | a queue call (the eCarbs) after the refusal |
| `CommandQueueImplementationTest` `eCarbs are stored with the carbs after a successful bolus` | one carbs row instead of two |
| `CommandQueueImplementationTest` `a carbs-only entry stores its eCarbs at once with the carbs` | one carbs row instead of two |

The other new tests pass on 1614 code too, as they should: they pin behaviour that does not change (0 U after the
constraints, CARBS-mode QuickWizard, record only, the two carbs-only MAE cases) or, for the queue's "dropped" case, a
queue that ignored the field. `DetailedBolusInfoCopyTest` needs the new field to compile.

**Tests with the change** (on the `DOSING:` commit, all with `--rerun`):

| Module task | Tests | Failed |
|---|---|---|
| `:implementation:testAndroidHostTest` | 1559 (incl. `KusiECarbsWithBolusTest` 11, `MasterActionExecutorImplTest` 110, `CommandQueueImplementationTest` 91, `InsulinFlowHookTest` 29) | 0 |
| `:core:interfaces:testAndroidHostTest` | 202 (incl. `DetailedBolusInfoCopyTest` 4) | 0 |
| `:kusi:calmhome:testDebugUnitTest` | 1013 (1 skipped: the README showcase render, which needs an output folder) | 0 |
| `:plugins:sync:testAndroidHostTest` | 1312 (incl. the client-control `ClientControlRoundTripTest` 32 and `BatchActionMappingTest`) | 0 |

**Dosing equivalence:** `:kusi:whatif:checkDosingEquivalence` on the `DOSING:` commit passes: all nine commits in
`dosing-equivalent-builds.txt` (builds 1600 to 1609 and `a54cef5e08`) report "same dosing code as HEAD" (the three oldest with the known
comment-only differences in `KusiHistoryKeys.kt` and `KusiObjectives.kt`). Expected: the change is in the bolus
delivery path (`implementation/`, `core/interfaces/.../pump`), which is not in `dosing-paths.txt`; the algorithm, its
inputs code, constraints and keys are untouched. Upstream's full commit would have made it differ, through
`core/objects/.../BolusWizard.kt`, which this port leaves out. So the check says nothing about this change itself:
it is a loop-input change (which carbs rows exist), and the tests above are its evidence.

**Replay / What-If:** not applicable. What-If AutoISF milestone 1 replays the loop inputs each loop recorded (meal
data included); a carbs row that should not have been stored cannot be taken out without the COB rebuild of
milestone 2. The change does not touch the algorithm: for the same carbs rows the loop computes the same dose.

## For the reviewer

Suggested attacks: a bolus refused in `executeBolus` (running mode) or in the queue (running-mode gate, SMB being
delivered, "executing right now"); `cancelAll`, `cancelAllBoluses`, a newer bolus replacing a queued one; a stop by the
user (success with a part delivered); carbs stored but eCarbs failing to store (the queue posts `CARBS_STORE_FAILED`
once; the eCarbs are then lost with the notification, as the carbs); a QuickWizard WIZARD-mode entry with
`useEcarbs`; a correction-only wizard (`carbs` 0) with eCarbs; `correctionU` from the watch that brings the dose to 0;
the "time to eat" timer and the eat reminder (unchanged: they follow the bolus result, not the eCarbs); the order of
the user-entry lines; NS upload of the two carbs rows (unchanged rows, see KUSI_CHANGES §13).
