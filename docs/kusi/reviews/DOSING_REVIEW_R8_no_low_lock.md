# DOSING review, round 8: no insulin lock in a low (home widget, lock widget, watch picker)

**Verdict: ship.** Independent review on 30 Nov 2026 of `kusi/4.0.0-nolowlock` at `4c3cf871d8` against `7d032317ab`
(the reviewed lock-widget rules branch). There was no veto and no blocker. The display and consistency review
approved it on one merge condition (see "Merge condition" below). The fixes made after the reviews change one text on
the widget and two on the watch, and regenerate one image. They are listed under "Fixes after the review" and change
no lock.

**Needs the owner's go before install.** It ships in build 1611 (round 9). Phone and watch go on as a **matched pair**,
because the watch APK changes. The weardata contract does not change. Install at a quiet moment, as always: BG
flowing and no bolus running. Afterwards check that the loop runs and that IOB is right, then check the widget and the
watch picker.

**Owner decision.** 30 Nov 2026: "do not lock the insulin button when you're low. I don't want this
restraint". Later, Q5: "Ja, überall gleich" (yes, the same everywhere). This is the rule of Calm home 1610 (calm-polish `3bd8c493b1`): no lock in
a LOW or URGENT LOW, a warning instead. Every other lock stays.

## What was unlocked, per surface

| Surface | Before | Now |
|---|---|---|
| Home widget, calculator pill (opens the stock bolus wizard) | locked by `bolusBlock`, LOW included; a tap explained "locked: glucose low" | locked by `calculatorBlock = bolusBlock(lowBlind(i))`. In a fresh LOW or URGENT LOW the pill opens the wizard. It has a red rim and glyph, TalkBack says "Bolus calculator. Glucose is low: 3,4." ("very low"), and a toast shows when the wizard opens: "Glucose is low: 3,4. The calculator counts it." |
| Home widget, quick-bolus pills | `bolusBlock`, compiled off (`kusi.widget.quickBolus` not set) | unchanged (decision D2) |
| Lock-screen widget | display only; a tap opens the app ("OpenAppLock") | unchanged; no file touched. It has no insulin action to unlock |
| Watch picker | `Block.LOW` / `Why.LOW` turned every amount off ("TIEF – kein Bolus") | no LOW lock. A red line warns, "Glukose tief: 3,6" / "Glukose sehr tief: 2,9", and the line under it says "Die Menge berücksichtigt das nicht". A low that falls fast stays locked as FALLING_FAST, with the pill "TIEF, fällt schnell – kein Bolus" |
| Watch fixed-amount ball, watch confirm screen | no low lock (`BolusRequestGuard.Reason` has none); the confirm screen shows the W_BG_LOW danger chip | unchanged |

**Proof that only LOW changed on the widget.** `lowBlind` touches only a glucose below `LOW_MGDL` (70.26 mg/dL,
3,9 mmol/L) and raises it to `LOW_MGDL`.

- Rules 1 to 8 of `bolusBlock` (`WidgetLogic.kt:299-307`) do not read the glucose value. NO_BG reads only whether it
  is null, and STALE reads only the timestamp. They therefore give the same result.
- `LOW_MGDL < LOW_MGDL` is false, so LOW (`:308`) never matches.
- The rules after LOW (`:309-311`) see an unchanged input whenever the glucose was already at or above the line.
- Result: `calculatorBlock(i) == bolusBlock(i)` whenever `bolusBlock(i) != LOW`, and `calculatorBlock` is never LOW.
- `WidgetLowWarningTest` ("sweep") checks this over about 210,000 inputs.
- `WidgetLogic.kt` changed only in comments, so `bolusBlock` and `Block.LOW` are untouched. Calm home's safety net
  and the quick-bolus pills keep reading the same function.

**Proof that only LOW changed on the watch.** `QuickBolusPicker.why()` (`:140`) keeps its order with the LOW line
removed. `block()` (`:236`) keeps only FALLING_FAST. `low()` (`:248`) classifies exactly the readings that were the old
LOW block: below the low mark, under 54 mg/dL, or the sensor's LO, at any age. `sweepOnlyTheLowChanged` compares
against a copy of the old `why()` / `block()` over every guard state, reading and age, more than 100,000 cases.

## Every other lock, with its proof

Home widget calculator pill (`WidgetLowWarningTest`):

| Lock | Code | Test in a low |
|---|---|---|
| no APS / AAPSClient | `bolusBlock` rule 1 | `:104` |
| AAPS starting | rule 2 | `:106` |
| screen locked | rule 3 | `:108` |
| pump not ready | rule 4; `WizardBlock.PUMP_NOT_READY` | `:110`, real `WidgetWizard` (`:261`) |
| loop paused / pump suspended / disconnected / super bolus / clock change (`pausesLoopExecution`) | rule 5 | `:112`, real `WidgetWizard` (`:261`) |
| pump reports suspended | `WizardBlock.PUMP_SUSPENDED` (`WidgetWizard.block()`) | `:135` (every `WizardBlock`) |
| bolus running | rule 6 | `:114`, real `WidgetWizard` (`:261`) |
| no glucose | rule 7 | `:122`, real `WidgetWizard` (`:261`) |
| old data, also an old low; a future timestamp | rule 8 (`isStale`) | `:116`, real `WidgetWizard` (`:261`, no warning) |
| recent bolus / amount / constrained (not in the widget's input; unchanged) | rules 10-12 | `:127-132` |
| no profile | `WizardBlock.NO_PROFILE` | `:135` |

The tap is checked again on fresh data in two places, both with `refusal()` (`calculatorBlock()`, then `block()`):
first in `WidgetWizardActivity`, before it arms the request; then in `WidgetWizard.openIfRequested`, after the app
protection and before the wizard opens. A widget drawn before a lock came on cannot open the wizard while the lock
holds, and neither can an armed request.

Watch picker (`QuickBolusPickerTest`, every case with a low reading):

| Lock | Test |
|---|---|
| falling fast (also a low that falls fast) | `inALowFallingFastStillLocks`, `fastFallBlocksEverything`; `QuickBolusActivityTest.aLowFallingFastStaysLocked` |
| old data (12 min), also an old low | `inALowOldDataStillLocks`, `aLowAtTheStaleBoundaryWarnsThenTheStaleLockTakesOver` |
| phone not reached / still asking | `inALowNoPhoneStillLocks`, `inALowCheckingThePhoneStillLocks` |
| a request pending (the shared 30 s lock) | `inALowPendingRequestStillLocks` |
| max bolus never synced | `inALowUnknownMaxBolusStillLocks` |
| ball off / first start | `inALowSwitchedOffStillLocks`, `inALowFirstStartStillLocks` |
| Wear control off on the phone | `inALowWearControlOffStillLocks` |
| an amount above the max bolus | `inALowAnAmountAboveMaxBolusStillLocks` |
| the input lock after opening | `inALowTheInputLockStillHolds` |

In a low one tap sends exactly one `ActionBolusPreCheck(amount, 0)`
(`aLowWarnsAndKeepsEveryAmountWithOneRequestToConfirm`, `QuickBolusActivityTest.inALowThePickerWarnsAndSendsOneRequest`).

## Why no dose can follow from it by itself

- The widget's calculator pill opens only the stock bolus wizard (`NavigationRequest.Element(BOLUS_WIZARD)`). Before
  that come the APPLICATION protection and the stock BOLUS authorization. The wizard then does its own BG / IOB / COB
  arithmetic, in which a low is a negative correction, and asks for its own confirm.
- The watch sends only the stock `ActionBolusPreCheck(amount, 0)`, one per tap. The phone applies its limits, and the
  stock confirmation (a bolus id that can be used once) must be accepted on the watch. That confirm screen is built
  from the phone's data and shows the LOW chip (`KusiConfirmDetails.kt:140-141`, W_BG_LOW, danger).
- No change to dosing math, SMB / AutoISF logic, limits, constraints, the SafetyPlugin, max bolus, biometric
  protection, the confirm dialogs, `WidgetLogic.bolusBlock`, `WidgetBolusFlow`, `BolusRequestGuard`, loop inputs or
  timing, or the weardata contract. No core, plugin or app file changed: every change is in `kusi/widgets` and in the
  kusi watch files of `:wear`.

**What the owner accepts with it.** In a low, a correction or meal bolus can be started from the widget's calculator
and from the watch picker. The stock confirm still has to be accepted, and the warning is the only extra signal.

## Findings

Dosing review (SHIP, no veto):

1. **D1, owner note: a stale low stays locked.** The owner's list names "stale-low" among the cases without a lock.
   On the widget and the watch a stale low stays locked as STALE, as any old reading.
   - It was already STALE before this change: the widget checks STALE at `WidgetLogic.kt:307`, before LOW at `:308`,
     and the watch's `why()` checks STALE before LOW. So there was no separate stale-low lock to remove.
   - Calm home 1610 does the same: a stale low there is "AAPS dialogs only, old glucose", like any old reading.
   - Unlocking it alone would make an old low looser than an old in-range value.
   - The widget's BG field already says "zuletzt tief".

   This is stricter than a literal reading of the owner's list. **Not changed; the owner should confirm D1.**
2. **Watch wording: the fixed amounts do not count the low.** Calm home warns "The calculator counts it. Any amount
   does not." The watch line said only "Glukose tief: 3,6". **Fixed:** the line under it now says "Die Menge
   berücksichtigt das nicht" / "The amount does not count it". When an amount is above the max bolus, that line names
   the max bolus instead, as before.
3. **Nit: a fast-falling low no longer said "low" on the watch.** It read "Fällt schnell – kein Bolus". **Fixed:** in a
   low the pill reads "TIEF, fällt schnell – kein Bolus" / "LOW, falling fast – no bolus". It is still locked. When the
   glucose is in range and falling fast, the pill reads as before.
4. **Nit: pill and toast could name a different urgency.** The pill used the overview's arrow and the toast used the
   reading's own arrow. So a 3,6 with an overview double arrow could read "very low" on the pill and "low" in the
   toast. **Fixed:** the toast now uses the arrow the widget shows (`WidgetLogic.trendArrow(overview arrow, reading's
   arrow)`). `WidgetWizard` gets `TrendCalculator` and `IobCobCalculator` by constructor injection. Both were in the
   app graph already, because the widget injects them. Text only.
5. **Nit, docs: "the phone's confirm screen".** **Fixed** in `QuickBolusPicker.kt`, `README.md` and
   `docs/kusi/UX_IMPROVEMENTS.md`, which now say "the confirm screen on the watch, built from the phone's data".
6. **Merge note.** See "Merge condition" below. **Documented**; nothing to change on this branch.
7. **Pre-existing, out of scope.** The German watch strings use "U", not "IE" (`quick_bolus_over_max` and the amount
   discs). The new strings carry no unit. **Not changed.**

Display and consistency review (APPROVE):

- The rule is the same as Calm home 1610. `calculatorBlock` is `bolusBlock(lowBlind(i))`, exactly
  `InsulinRules.bolusInputLowBlind`. URGENT LOW uses `LockWidgetLogic.urgent`, the function Calm home calls.
- The EN / DE wording matches Calm home. It is cut to "The calculator counts it." / "Der Rechner berücksichtigt das."
  because the widget has no "Any amount".
- The colours follow each surface's own low red.
- The renders were read and nothing is cut. The tests are meaningful.
- Medium, merge condition: see below.

## Merge condition

This branch does not contain calm-polish `3bd8c493b1`, so its Calm home still locks Insulin in a low
(`InsulinLock.LOW`, `kusi/calmhome/.../model/InsulinAvailability.kt:66, :150`). "Ja, überall gleich" holds on a device
only once both are in: **ship this branch and calm-polish `3bd8c493b1` in the same build.** After the merge, update
the texts that still describe Calm home's LOW lock:

- the KDoc of calm-polish `InsulinAvailability` ("The home widget, the lock widget and the watch keep their own LOW
  block");
- `README.md:107`: the alt text "Insulin locked" of the Halo urgent low, and its image `calm-home-safety.webp`;
- `docs/kusi/UX_IMPROVEMENTS.md`, section "Calm home Insulin locks, with the reason" ("Insulin is locked … while low").

*Note from round 9:* met in build 1611, which ships both, and these texts were updated there (KUSI_PATCHES,
"integration r16").

## Fixes after the review

Commit "No low lock: review fixes" on `kusi/4.0.0-nolowlock`:

- `WidgetWizard.kt`: the toast takes its urgency from the arrow the widget shows (finding 4).
- `QuickBolusView.kt`, `strings_face_bolus.xml` (EN, DE): `quick_bolus_low_amount`, `quick_bolus_low_falling`
  (findings 2 and 3).
- `QuickBolusPicker.kt` (KDoc), `README.md`, `docs/kusi/UX_IMPROVEMENTS.md`, `KUSI_CHANGES.md`, `KUSI_PATCHES.md`:
  the wording, the new watch texts, "Calm home 1610" and the merge condition (findings 5 and 6).
- `docs/kusi/img/watch-bolus-guards.webp`: tile 1 regenerated from the real picker render (B6 of `b_watch.py`). The
  other tiles are unchanged.

These fixes leave `QuickBolusPicker` (`why`, `block`, `low`, `screen`), `WidgetLowWarning`, `WidgetLogic`,
`KusiWidget` and every lock unchanged.

## Tests

After the fixes, each run with `gradle-locked.sh … --rerun`:

- `:kusi:widgets:testDebugUnitTest`: 237 tests, 0 failed, 10 skipped (the gated render tests).
  - `WidgetLowWarningTest` 20/20. New: the toast checked over every overview and reading arrow.
  - `WidgetWizardTest` 5/5, `WidgetLogicTest` 48/48, `KusiWidgetLanguageRenderTest` 13/13, `LockWidgetLogicTest` 44/44.
- `:wear:testFullDebugUnitTest`: 889 tests, 0 failed, 3 skipped (the gated renders; `WatchfaceRenderHarness` also ran
  once with its output folder set, for the renders below).
  - `QuickBolusPickerTest` 44/44.
  - `QuickBolusActivityTest` 14/14. New: the low note in DE / EN, the low falling-fast pill in DE / EN, and the
    in-range falling-fast pill unchanged.
- `:app:testFullDebugUnitTest`, as CI runs it (it compiles the whole app and its Metro graph, now with the two new
  `WidgetWizard` dependencies): 222 tests, 0 failed.

Renders read after the fixes (watch picker, 450 grid): `low`, `urgent_low` (falling fast, locked), `urgent_low_steady`,
`low_over_max`, `low_sent_waiting`, `en_low`, `en_urgent_low`, `falling_fast` and `show_picker_low_en`, plus the README
image `watch-bolus-guards.webp`. No text is cut, and none touches the edge. The widget renders do not change with these
fixes, because the toast is not drawn on the widget.

## Revert

Revert the commits "No low lock: review fixes" and "Widget, lock widget, watch: no insulin lock in a low (owner
decision), warning instead". Without a new build, the watch picker can be switched to the fixed-amount ball or off in
the face settings. The widget's calculator can be taken off the home screen by removing the widget or making it
narrower than 396 dp.
