# DOSING review, round 10: calm wizard B wired (build 1614 candidate)

**Verdict: FIX FIRST. No veto.** One finding must be fixed before build 1614 is built for the phone (R10-1: the
Anpassen page stays live while AAPS prepares a dose). Three small display and test findings should go with it, one
is information only. Every other path from the calm sheet to a bolus or a carbs entry is today's path, behind today's
confirm and hold, and no dosing code changed. This is an independent review, done on 1 Dec 2026. The reviewer changed
no code. **Nothing is built or installed without the owner's go.**

**Re-check of R10-1 on 2 Dec 2026, at `f7d35bc3c6`: SHIP** (ready for the phone check G2 and the owner's go). See
[the re-check section](#re-check-of-r10-1-commit-f7d35bc3c6) at the end.

## Scope

| | |
|---|---|
| Branch | `kusi/4.0.0-r19`, reviewed at `a73c334a7f` |
| New part | `kusi/4.0.0-r18..HEAD`: the 7 prototype commits (cherry-picked as `e1a9866c44` to `207f9c2ea5`), then `085d0c6b5d` (H9), `fba2a17db4` (`cappedSp`), `da39ea6628` (live rules, controller paths, host), `cc08f1924a` (the sheet as Calm home's insulin sheet, the setting, the long press), `ee3dbb7577` (renders), `a73c334a7f` (docs) |
| Whole diff | `origin/feature/kusi/4.0.0` (`1ca3a3444a`, build 1612) `..HEAD`: build 1613 (`kusi/4.0.0-r18`, `14a336c89b`) plus the new part |
| Dosing math, SMB, AutoISF, limits, loop inputs and timing | not changed (see Method, step 1) |
| Core | one hook, H9, in `ui/` (not a dosing path): 3 trailing display fields of `WizardDialogUiState` and 3 marked lines in `WizardDialogViewModel` |
| Kusi | `:kusi:calmhome` only. `:kusi:widgets`, `:kusi:confirmcore`, `wear/` and the weardata contract are untouched by the new part (the only `wear/` line in the whole diff is 1613's debug-only injector) |
| Settings | one new key, `kusi_calm_home_insulin_entry` (calm / keypad, default calm) |

## Method

1. **Dosing code.** `:kusi:whatif:checkDosingEquivalence --rerun`, and
   `git diff origin/feature/kusi/4.0.0 -- $(paths in kusi/whatif/dosing-paths.txt)` (and the same against
   `kusi/4.0.0-r18`). Then every production file outside `kusi/calmhome` and `docs/` in the whole diff, line by line.
2. **H9.** Every changed line of `WizardDialogViewModel` and `WizardDialogUiState`: what writes the new fields, what
   reads them, whether anything that prepares, commits or delivers reads them.
3. **Every path from the sheet.** Each `WizardAction` the calm sheet can send, through `CalmWizardHost.act` and
   `review`, the controller's new entry points (`sheetOpen`, `setCarbs`, `resultCurrent`, `reviewCalculator`,
   `sheetAmountEnabled`, `reviewSheetAmount`, `quickNominal`, the shared `prepareOwn`), down to `startPrepare`,
   `onPrepared`, `ConfirmFrame`, `holdDone`, `HoldEndCheck` and the commit. The Mehr rows, the Anpassen page, the
   fingerstick hand-off, Back, ✕ and the scrim, the long press, and the setting.
4. **Attacks.** A value that changes between the draw and the tap (new reading, IOB, a recalculation, a carbs type, a
   one-gram step that keeps `carbsNow` equal); two taps; a tap during "AAPS prüft …"; old and missing glucose; a low;
   carbs above max; quick amounts off; no own amount on this phone; record only; the SMB wait; close during a prepare.
5. **Tests.** The affected module tests fresh (below). For R10-1 a throwaway Robolectric test on the real Calm home
   and `InsulinFlow` with a held prepare (not committed).
6. **Renders.** The `W_` frames that show a dosing decision (02, 03, 04, 07, 09, 10, 11, 15, 16, 17, 18, 20, 21)
   against the code.

## 1. Dosing code: unchanged

- `checkDosingEquivalence` passes: the same dosing code as every installed build it lists (`2d30cc1ece`, `02d8383`,
  `0306a1cbd4`, `524aae4c08`, `72d272955f`, `fe82967bf6`, `7cd8115633`, `4e17ce2e27`, `a54cef5e08`; for the first
  three only comment lines differ, in `KusiHistoryKeys.kt` and `KusiObjectives.kt`).
- No file under `kusi/whatif/dosing-paths.txt` differs from `origin/feature/kusi/4.0.0` or from `kusi/4.0.0-r18`.
- Outside `kusi/calmhome` and `docs/` the whole diff touches only `README.md`, `app/src/testFull/resources/prefs-schema.txt`
  (the new key), the three `ui/` files of H9 and 1613's debug-only `KusiDebugInjectReceiver`. Nothing in
  `implementation/`, `plugins/`, `core/`, the command queue, the executors, the constraints or the pump drivers.
- 1613's active-insulin sign fix is kept: `kusi/calmhome/.../model/insulin/` and `ConfirmScreens.kt` are unchanged
  against `kusi/4.0.0-r18`.

## 2. H9 is display only

- `resultInputs = wizardInputs(state.copy(eCarbs = eCarbs, eCarbsDelayMinutes = …, eCarbsDurationHours = …))` and
  `resultReadingAt = state.readingAt` are written inside the existing result update of `recalculateSuspend`, from the
  state the calculation started from. `wizardInputs` is the pure H8 mapping; nothing new is computed.
- `readingAt` is set in `initialize` (`actualStatusBg()?.timestamp`) and in `followNewReading` (the reading it takes).
- `wizardInputs` does not read the new fields, so `prepareManualWizard`, `deliverManualWizard` and the stock dialog's
  OK send exactly what they sent before. Nothing that prepares, commits or delivers reads the new fields; only
  `SheetBLive.resultCurrent` and `waitsForReading` do.
- `percentageCorrection` is the input percentage (`state.percentage`) in `doCalc`, as §23.25 item 10 asks.
- `WizardDialogViewModelTest` covers the tag for bread, cake and pizza, a changed input that does not match, and
  `readingAt` that follows a new reading but not an edited BG.

## 3. Every path from the sheet

| On the sheet | Controller | Checked before anything is prepared | Then (today's path, unchanged) |
|---|---|---|---|
| Kohlenhydrate "x IE prüfen", "x g KH eintragen" (answer 0), Mehr "Insulin x IE prüfen" (low), Mehr "Korrektur x IE prüfen" | `reviewCalculator(drawn IE, drawn g)` → `review()` | carbs field = view model carbs = drawn grams; `resultCurrent` (H9 tag = `wizardInputs(state)`; with sensor glucose the result's reading = the field's reading and not older than Calm home's); `insulinAfterConstraints` = drawn ± 0,0005; 1613's `primary()` enabled; not busy | `FlowIntent.Wizard` → `prepareManualWizard()` (H8) → `WizardExecutor.prepare(Manual)` → master `prepareWizard` (`BolusWizard.doCalc`, constraints, SMB pause) → S6 → hold → `HoldEndCheck` on fresh data → `commitManualWizard` → `WizardExecutor.commit` → `CommandQueue.bolus` |
| Insulin, value from a start word | `quickNominal(nominal, drawn)` → `quick(pill)` | not busy or closed; `QuickAmountRules` offers that pill now, not above max, and its amount is the drawn amount | `CalmBatchActions.pump` → `BatchExecutor.prepare(Sources.InsulinDialog)` → master `prepareBatch` (`capFixed`) → S6 → hold → `commitBatch` |
| Insulin, any other value (bar, a step) | `reviewSheetAmount(x)` → `prepareOwn` | x > 0; on the pump grid (`floorTo(x) = x`, never floored silently); ≤ `maxBolusEffective()` (the lower of max bolus and hard limit); calculator ready; not record only; own amount allowed on this phone; not busy or closed | S4's own batch code, now a shared private function (`reviewOwn` calls it with the same arguments as before) |
| Genau (Insulin) / Pen-Dosis | `openOwn()` / `openPen()` | S4's / S5's own rules | 1613's S4 / S5 (pen: record only) |
| Nur KH eintragen (strong button in a low, Mehr row) | `onCarbs` | – | closes the flow (any prepared id is discarded), opens the stock carbs dialog empty: carbs only, no insulin |
| Ganzer AAPS-Rechner | `onCalculator` | – | closes the flow, opens the stock wizard |
| Fingerstich eingeben | `session.fingerstick = true` | `sheetOpen` | 1613's S1-F; Back returns to the sheet |
| Ohne Glukose rechnen | `withoutGlucose()` | `keysOpen` | stock `toggleBg(false)`; the confirm says "calculated without glucose" as in 1613 |
| Bar, start words, steps, tabs, Genau keys (carbs) | `setCarbs` / the session's amount | `sheetOpen` / `keysOpen`; carbs above max refused (bar goes back) or kept as typed (Genau) | nothing prepared |
| Anpassen (today's S3 inside the sheet) | `AdjustPanel` → the stock view model's setters | **none** (R10-1) | nothing prepared; it changes the calculator's inputs |

What holds on every path:
- **Choosing never gives.** No `WizardAction` except `Review` reaches a prepare, and `Review` only through the four
  checked entry points above. The render test asserts no prepare without its "… prüfen" on every frame.
- **One confirm, one hold, one commit.** `startPrepare` refuses while busy or with an id pending; the S6 confirm, the
  0,8 s lockout, the hold of about 1 s, `HoldEndCheck` and the consume-once commit are untouched. A late result after
  ✕, Back, a full-calculator or carbs jump is discarded (generation), so the SMB pause ends.
- **The amount given is the one on the confirm.** The confirm's big number is the master's offer and equals its BOLUS
  line (`ConfirmFrame`); "AAPS hat mit den neuesten Daten neu gerechnet …" shows when it differs from the sheet by a
  step (1613's `recalculated`).
- **Limits.** The insulin scale ends at `maxBolusEffective()`, the carbs scale at `maxCarbs`; the master still applies
  every constraint at prepare. The wall words name the hard limit when it is the scale's top (N7).
- **Low.** Calm home's rule as in 1613: a red card, never a lock. On Kohlenhydrate the strong button is "Nur KH
  eintragen" and the calculator's insulin is Mehr's first row (two taps); on Insulin the amount stays the primary;
  `HoldEndCheck` still skips the widget's LOW block. No gate, page or row is closed by a low.
- **Old or missing glucose.** "erst Glukose", "Fingerstich eingeben" → S1-F, or "Ohne Glukose rechnen"; no number.
- **Never a value for an older reading or other grams** on the sheet: H9's tag, the reading check against Calm home's
  newest reading, the role lock of 800 ms on the dock and on Mehr's amount rows, and R2's refusal at the tap. The one
  gap is R10-1 (inputs changed during a prepare); R10-5 is a millisecond window that leaves the insulin unchanged.
- **The switch back.** "Insulin: erster Bildschirm" = "Tastenfeld (Build 1613)" draws exactly 1613's `FlowFrame` and
  screens (the new session object is created but unused), and the hold opens the AAPS calculator again. The setting
  is read once when the sheet opens. "Insulin opens" (menu, calculator, insulin dialog) is unchanged, and so is
  everything reached from it.
- **The long press** opens the sheet on Insulin through the same BOLUS protection gate as the tap, only where a tap
  would open the sheet; locked explains first, viewing only does nothing (owner's decision of 1 Dec).

## 4. Pre-code veto R1 to R6 and the R10 checklist

| | Required | Found |
|---|---|---|
| R1 | Kuchen/Pizza results become current | met: the tag carries the calculation's own eCarbs |
| R2 | the drawn value travels with the tap, Quick and Own refused when it differs, no silent floor, role lock on Mehr | met (table above); the lock runs on the real clock, a stale lambda's old amount is refused by the controller |
| R3 | a start word never turns Quick into Own unseen | met: the word is recorded, QuickOff keeps the dock off, the role key includes the hand-off kind |
| R4 | Genau never clamps | met: carbs kept as typed with "Höchstens 48 g auf einmal"; insulin is S4 |
| R5 | one source, inert while not ready, preparing or closed | met for the bar, words, steps, tabs, keys and Mehr; **not for Anpassen** (R10-1) |
| R6 | a tab switch clears the tab you leave | met; refused while the keys are closed |
| §20.1 | no new dose path | met |
| §20.2 | the grams AAPS gets are the grams on screen | met for the dock and Mehr; R10-1 lets the carbs type (grams now, eCarbs) change during a prepare |
| §20.3–4 | Quick and Own keep today's checks; limits from today's sources | met |
| §20.5, §23.25-12 | low warns, never locks | met |
| §20.6 | the correction is the calculator at 0 g | met (`Calculator(0, x)` through the same review) |
| §20.8 | TalkBack's adjust is one step | covered by `CalmWizardGestureTest` (not dosing) |
| §20.9 | nothing on the watch changes | met |
| §23.25-10 | `WizardReasons` display only, percentage as `percentageCorrection` | met |
| §23.25-11 | 1613's sign fix | kept |
| §23.25-13 | long press on Insulin | met |
| §23.25-14 | role lock and no stale number, also for a new glucose | met (dock and Mehr) |
| §23.25-15 | `CarbsOnly` reaches today's carbs route | met; grams not carried (§23.26-3 default, no core change) |
| §23.25-16 | 1611/1613 renders unchanged | 1613's flow tests and render test pass; the builder's byte comparison stands |

## 5. Findings

### R10-1 · FIX FIRST (medium): Anpassen stays live while "AAPS prüft …"

**What.** The dock ("x IE prüfen") is drawn under Mehr, So rechnet AAPS and Anpassen too. A tap on it from Anpassen
starts today's prepare, and the sheet stays on Anpassen during `FlowScreen.Preparing`: `InsulinFlow`'s `onCalmSheet`
includes a prepare from the sheet, and `session.page` is not reset. `AdjustPanel`'s switches and steps call the stock
view model directly (`toggleTrend`, `toggleCOB`, `toggleTT`, `updatePercentage`, `updateDirectCorrection`,
`updateCarbTime`, `toggleAlarm`, `updateCarbsType`) and check neither `keysOpen` nor `sheetOpen`. In 1613 this cannot
happen: a prepare draws `EntryScreen(FlowScreen.Entry())`, whose sub page is the calculator, not S3.

**Reproduced** with a throwaway Robolectric test on the real Calm home and `InsulinFlow`, the render double with a
held prepare (synthetic data): 45 g Normal → Mehr → Anpassen → "4,00 IE prüfen". The dock read "AAPS prüft …" and
Anpassen was still on screen. A tap on "Langsam" (Kuchen) set the calculator to CAKE while the prepare had sent
BREAD's inputs; the confirm then opened with the dose parked for Normal 45 g. After Cancel the sheet shows Kuchen's
answer.

**Effect.** Nothing is given without the confirm and the hold, and the confirm's lines are the master's own, so no
dose is hidden. But the confirm offers an amount computed for inputs other than the ones the user has just set on the
sheet: carbs type (grams now and eCarbs), percentage, correction, trend, COB, TT, eating time. A user who just chose
Kuchen holds a Normal dose (more insulin now). This breaks R5 ("inert while preparing") and the rule that a value
computed for other inputs is never offered. The window is the prepare (short on this phone as master, longer on a
client phone).

**Fix** (`:kusi:calmhome` only, no core hook, no dosing path):
1. `AdjustPanel(…, enabled: Boolean = true)`: every handler does nothing and the controls are drawn disabled while
   `enabled` is false. The calm sheet passes `controller.sheetOpen`. 1613's S3 keeps the default, so its screens and
   renders do not change. (Equivalent: route the controls through controller methods that check `keysOpen`, as the
   carbs keys do.)
2. In `CalmWizardHost.review`, when a prepare has started, set `session.page = SheetBPage.MAIN`, so "AAPS prüft …"
   stands over the number as 1613 shows S1. Cancel then returns to the main page.
3. Tests: in `CalmSheetLiveTest` (or a small Compose test like the reviewer's), a held prepare started from Anpassen;
   a tap on Kuchen, %, correction or Trend changes nothing in the view model until the prepare ends or is cancelled,
   and the page is MAIN while it runs.

### R10-2 · should fix (low, display only): "Rechner wartet auf den neuen Wert" with old glucose

The real view model's `readingAt` is `actualStatusBg()?.timestamp`, which is null when the newest reading is older
than 9 minutes; Calm home's `bgTimestamp` is the reading's time at any age. So on the phone `SheetBLive.waitsForReading`
is true whenever the glucose is old, and the cue zone shows "Rechner wartet auf den neuen Wert" above the old-glucose
card, next to "Fingerstich eingeben". Waiting does not help there; a fingerstick or "Ohne Glukose rechnen" does. The
test doubles keep `readingAt` for an old reading, so frame 18 does not show what the phone will. No dosing effect: the
slot says "erst Glukose" and there is no number.

**Fix:** add the line only while `!glucoseMissing`. Let `RenderWizard` and `FakeWizard` follow the stock rule (no
`readingAt` for a reading older than 9 minutes), then re-render frame 18.

### R10-3 · should fix (low, display only): Mehr's insulin rows ignore the dock's gate

The dock gives the flow's reason ("Wartet, bis ein SMB fertig ist …", "Pod gibt kein Insulin ab", "AAPS prüft …"),
but Mehr's "Insulin x IE prüfen" (low) and "Korrektur x IE prüfen" stay offered. `reviewCalculator` refuses them
(1613's primary is not enabled, or the flow is busy), so the tap does nothing and says nothing. It is safe, but a
silent tap is the wrong feel, most of all in a low.

**Fix:** while the calculator's primary is not enabled or the flow is busy, draw these two rows disabled with the
same words as the dock, or leave them out.

### R10-4 · nit (tests and renders): the render double ignores the carbs type

`RenderWizard.calc` counts `s.carbs`; the stock view model counts `carbsType.carbsNow(carbs)`. Frame 07 ("Anpassen →
Kuchen … the answer for Kuchen's own inputs") shows the Normal amount (4,20 IE) on the dock, but on the phone Kuchen
at 45 g counts 40 g now, so the number is lower. A reader of the renders could conclude that Kuchen does not change
the dose.

**Fix:** use `carbsNow` in the double, then re-render frame 07 and update its line in `renders/INDEX.md`.

### R10-5 · information (a stock race, pre-existing): eCarbs of the last result

`wizardInputs` takes `eCarbs` from the state, and only a finished calculation writes it. When one gram more leaves
`carbsNow` equal (Pizza 45 → 46 g: 36 g now both, eCarbs 15 → 16 g), the tag still equals the inputs during the
recalculation. For those milliseconds the sheet counts the old result as current, and a tap would send the last
result's eCarbs (15 g instead of 16 g). The insulin is identical, because it depends on `carbsNow` only. The confirm
lists the master's eCarbs line, and the stock dialog has the same window. **Optional tightening** (kusi only): compare
the tag against inputs whose eCarbs, delay and duration come from the state's grams and type
(`carbsType.eCarbs(carbs)`, …), not from the last result.

## 6. Tests run by the reviewer (fresh, `--rerun`, CI's `-I kusi/ci-known-failures.init.gradle`)

| Task | Result |
|---|---|
| `:kusi:whatif:checkDosingEquivalence` | passes (section 1) |
| `git diff origin/feature/kusi/4.0.0 -- <dosing paths>` | empty; also against `kusi/4.0.0-r18` |
| `:kusi:calmhome:testDebugUnitTest` | 998 tests, 0 failures, 1 skipped (the README hero, needs `KUSI_SHOWCASE_OUT`; not new). Of these: `CalmSheetLiveTest` 21, `CalmWizardWiredRenderTest` 6, `CappedSpTest` 2, `CalmActionsTest` 17, `SheetBRulesTest` 23, `CalmWizardGestureTest` 15, 1613's `InsulinFlowControllerTest` 45, `InsulinFlowUiTest` 33, `InsulinFlowRenderTest` 5 |
| `:ui:testAndroidHostTest --tests …WizardDialogViewModelTest` | 22, 0 failures |
| `:app:testFullDebugUnitTest --tests *PreferenceKeySnapshotTest*` | 2, 0 failures (the new key) |
| The reviewer's throwaway test for R10-1 | fails as described: Anpassen changes the calculator during a prepare. Not committed |

Not re-run by the reviewer: the full `:ui:testAndroidHostTest` (the builder reports 962 tests with the 2 known
`OverviewScreenVariantsTest` failures), `:kusi:widgets`, `:wear:compileFullReleaseKotlin`. The new part does not
touch those modules beyond H9.

## 7. Residual risks (for gate G2 on the phone, with the owner's go)

- **The reading match (G2-5).** With a 1-minute sensor the calculator follows each reading after the autosens
  calculation; for those seconds the IE slot is "…" and the new amount is role-locked for 0,8 s. Check that the "…"
  always ends, and that the number is not "…" most of the time.
- **The sheet's number vs the confirm.** The master recomputes at prepare from the inputs at that moment (a reading the
  calculator followed in between counts). The confirm is always the master's number, with 1613's "recalculated" line
  when it differs by a step.
- **Not on a device yet.** Everything above is JVM and Robolectric with synthetic data. The first real use should be a
  small dose at a quiet moment, watched in the AAPS log.
- **Owner defaults of §23.26.** Item 2 (insulin behind Mehr in a low, two taps) and item 3 ("Nur KH eintragen" without
  grams) are the dosing-relevant ones; both follow the owner's low rule and need no core change. The others are
  display only.

## Verdict

**FIX FIRST, no veto.** Fix R10-1 with its test before build 1614 is built for the phone; R10-2 to R10-4 are display
and test fixes that should go in the same commit; R10-5 is optional. No dosing math, SMB/AutoISF logic, limit, loop
input or loop timing changed; H9 is display only; every amount goes through today's prepare, S6 confirm, hold, end
check and commit; a low warns and never locks; "Nur KH eintragen" records carbs only; the switch back to 1613's keypad
works.

**After the fix:** a short re-check of R10-1 by the reviewer (the fix and its test) is enough, as long as the fix
stays inside `:kusi:calmhome`, `checkDosingEquivalence` passes and the dosing paths stay unchanged. Then gate G2 and
the owner's go; build the phone and watch pair from one commit, `make verify` the certificate, install at a quiet
moment, check loop runs and IOB.

**Revert.** Without a new build: "Insulin: erster Bildschirm" = "Tastenfeld (Build 1613)" gives back 1613's keypad and
the long press on the AAPS calculator; "Insulin opens" still reaches the menu and the stock dialogs. In code: revert
`cc08f1924a` (the wiring) and `da39ea6628`; H9 (`085d0c6b5d`) can stay or go, it is display only.

## Re-check of R10-1 (commit f7d35bc3c6)

**Verdict for build 1614: SHIP**, ready for the phone check G2 (spec §24.8) and the owner's go. The fix closes R10-1.
Each of its three parts is enough on its own to stop the case the review reproduced, and the tests fail when any part
is taken out. The repair commit adds no dosing risk. R10-2, R10-3 and R10-5 are fixed as asked, each with a test that
fails without its fix. R10-4 is fixed in the test doubles and renders. This is the same independent reviewer, on 2 Dec
2026. The reviewer changed no code and installed nothing.

| | |
|---|---|
| Re-checked | `kusi/4.0.0-r19` at `f7d35bc3c6` "Calm wizard B wiring: review fixes"; the fix is `8d01a60334..f7d35bc3c6` |
| Fix commit, files | `:kusi:calmhome` (10 production Kotlin files, 4 string files, the two test doubles, 3 test classes), its renders, the docs and `README.md`. No core file, no hook, no file under the dosing paths |
| Candidate pair | `dist/app-full-release.apk` and `dist/wear-full-release.apk`, both built from `f7d35bc` (the build stamp in both is `f7d35bc-2026.12.02`). `make verify VERSION_CODE=1614`: versionCode 1614, versionName `4.0.0-aisf3.2.1`, certificate SHA-256 `6ff302f5…cd4b166b` for both. SHA-256 app `a362c9ee54206b34…`, wear `eb6c492f9a4bdb68…`. **Not installed** |

### Method

1. Read `git diff 8d01a60334..f7d35bc3c6` line by line, every production file and every test change.
2. Followed every path from the sheet while AAPS checks a dose. That is "AAPS prüft …" (`FlowScreen.Preparing`) and
   the check at the end of the hold (`FlowScreen.Committing`). The paths are the main page, Mehr, Anpassen, Genau, So
   rechnet AAPS, the start words, the bar, ±, the tabs, ✕, Back and the scrim. For each one: what it calls, and which
   gate refuses it.
3. **Mutation runs.** One part of the fix at a time was undone in the review's checkout. Then the targeted tests ran
   and the file was restored from git. Nothing was committed, and the tree was clean after each run.
4. Fresh runs with CI's `-I kusi/ci-known-failures.init.gradle`: `:kusi:whatif:checkDosingEquivalence --rerun` and the
   whole `:kusi:calmhome:testDebugUnitTest --rerun`.
5. `git diff origin/feature/kusi/4.0.0 -- <kusi/whatif/dosing-paths.txt>`, and the list of files outside
   `kusi/calmhome` and `docs/`.

### The fix: three parts, each enough alone

- **(a) Anpassen is inert while AAPS checks.** `InsulinFlow.kt:225` passes `adjustEnabled = wired.open` to
  `AdjustPanel` (`EntryScreens.kt:916`). `wired.open` is `controller.sheetOpen` = `keysOpen` = initialized, not busy
  and not closed (`InsulinFlowController.kt:220`, `:414`). Busy means Preparing or Committing (`:113`). With
  `enabled` false, every switch does nothing
  (`FlowSwitch(checked, enabled) { if (enabled) onChange(it) }`, `EntryScreens.kt:960`). The steps and the three
  carbs types get a null handler (`on { … }`, `EntryScreens.kt:919`), so they are drawn off and cannot be clicked. A
  handler that was drawn while the panel was off stays off, because it kept `enabled = false`, so a late tap does
  nothing either. 1613's S3 (`EntryScreens.kt:412`) keeps the default `true` and is unchanged. It cannot
  show during a prepare in 1613: `showAdjust` acts only on `FlowScreen.Entry`.
- **(b) A started review puts the sheet on its main page** (`CalmWizardHost.kt:193`). A review refused at the tap
  leaves the page alone. Cancel, and a refusal after the prepare started, come back to the main page.
- **(c) Anpassen has no "… prüfen"** (`CalmSheetB.kt:535`). So a prepare can no longer start from Anpassen at all.
  To see Anpassen during a check, the user must open Mehr → Anpassen after the tap. By then the panel is drawn off.

### Every path while AAPS checks

| On the sheet | What runs | Result |
|---|---|---|
| Bar | the bar has no drag gesture while the sheet is not open (`InsulinFlow.kt:222`, `CalmSheetB.kt:1088`). A lift only ends the touch; its value counts only while `sheetOpen` (`CalmWizardHost.kt:146`–`151`) | nothing changes |
| Start words, ± | `QuickWord` and `Nudge` only while `sheetOpen` (`CalmWizardHost.kt:155`, `:156`) | nothing changes |
| Tabs | `choose` refuses while not `sheetOpen` (`CalmWizardHost.kt:215`) | nothing changes |
| Genau | `Exact` only while `sheetOpen` (`CalmWizardHost.kt:158`). The carbs keys go through `keyCarbs`, which checks `keysOpen` (`InsulinFlowController.kt:222`) | nothing changes |
| The dock "… prüfen" | drawn as "AAPS prüft …" and off. A late tap: `reviewCalculator` refuses while busy (`InsulinFlowController.kt:443`), `quickNominal` too (`:465`), `sheetAmountEnabled` too, and `startPrepare` refuses while busy or with an id pending (`:492`) | no second prepare |
| Mehr: "Insulin x IE prüfen", "Korrektur x IE prüfen" | drawn off with "AAPS prüft …" (`calcRowGate`: busy → `Checking`; no `clickable`, `CalmSheetB.kt:1457`). A late tap is refused as above | no second prepare |
| Mehr: Anpassen | opens the page, inert (a) | nothing changes |
| Mehr: Ohne Glukose rechnen | `withoutGlucose` checks `keysOpen` (`InsulinFlowController.kt:284`) | nothing changes |
| Mehr: Pen-Dosis | `openPen` refuses while busy (`InsulinFlowController.kt:350`) | nothing |
| Mehr: Nur KH eintragen, Ganzer AAPS-Rechner; ✕, the scrim | the flow closes first (`close()`: the late prepared id is discarded when it arrives and the SMB pause ends). Then the stock carbs dialog (empty, carbs only, its own OK) or the stock calculator (its own confirm) opens, or nothing | no insulin from the sheet |
| Back | `cancelPreparing`: back to the sheet, the late result discarded | nothing given |
| So rechnet AAPS (Details), Fingerstich eingeben | text, and the Anpassen and calculator rows above; `Fingerstick` only while `sheetOpen` (`CalmWizardHost.kt:170`) | nothing changes |
| The confirm S6 and the check at the end of the hold | the calm sheet is not on screen: it is drawn only on the entry and while a prepare from the entry runs (`InsulinFlow.kt:148`–`151`) | today's S6, hold, `HoldEndCheck` and commit, unchanged |

So the case of R10-1 can no longer happen: the inputs the user sets on the sheet are the inputs the master gets. From
the tap on "… prüfen" until the confirm, a refusal or Cancel, nothing on the sheet changes the grams, the carbs type,
the percentage, the correction, trend, COB, TT or the eating time.

### The tests fail without the fix (mutation runs)

| Undone in the checkout | Fails | Where |
|---|---|---|
| (a), (b) and (c) together (the state R10 reviewed) | `CalmSheetLiveTest` "R10-1 - a review brings the sheet to its main page, and Anpassen does not count while AAPS checks" (page ADJUST instead of MAIN); `CalmWizardWiredRenderTest` "while AAPS checks Anpassen and Mehr's insulin row change nothing" (a "… prüfen" on Anpassen) | `CalmSheetLiveTest.kt:439`, `CalmWizardWiredRenderTest.kt:560` |
| (a) only | the render test: Anpassen's switch is enabled. With that one assertion also taken out, the next one fails with the calculator's inputs changed while AAPS checks: carbs now 15 → 13 g (Kuchen), eCarbs 0 → 3 g, COB and trend off → on. That is R10-1 itself | `CalmWizardWiredRenderTest.kt:579`; then `:584` |
| (b) only | `CalmSheetLiveTest` "R10-1 …"; the render test (the sheet stays on Mehr) | `CalmSheetLiveTest.kt:439`; `CalmWizardWiredRenderTest.kt:566` |
| (c) only | the render test; the seven `W_` stories assert the same at their Anpassen frame | `CalmWizardWiredRenderTest.kt:560`; `:342` |
| R10-5's check (`SheetBLive.kt:36`) | `CalmSheetLiveTest` "R10-5 - Pizza 45 to 46 g - the same carbs now but other later carbs is not the old result" | `CalmSheetLiveTest.kt:471` |
| R10-3's gate (`CalmWizardHost.kt:322`) | the render test: no gate words on Mehr's insulin row | `CalmWizardWiredRenderTest.kt:569` |
| R10-2's `!glucoseMissing` (`CalmWizardHost.kt:304`) | `CalmWizardWiredRenderTest` "776 dp German dark font 1,0" and "… 1,3" (old glucose: "Rechner wartet" shown) | `CalmWizardWiredRenderTest.kt:435` |

`CalmSheetLiveTest`'s R10-1 test covers (b) only. Part (a) is covered by the render test, which drives the real Calm
home, `InsulinFlow` and `AdjustPanel`. That is enough, because the render test runs in the module's normal unit test
task.

### The repair commit adds no dosing risk

- **Giving only through today's confirm, hold and command path.** There is no new path. `review()` makes the same
  calls as before and only sets the page afterwards. The confirm, the 0,8 s lockout, the hold, `HoldEndCheck`, the
  consume-once commit and `CommandQueue` are unchanged. `ConfirmScreens.kt` changes only the font size of the amount
  (`cappedSp(56)`), not its value.
- **No stale value, and no value for other grams, reaches the confirm.** Every change here makes the checks stricter.
  R10-5: the sheet counts a result as current only when the state's later carbs, delay and duration are what the
  grams and type on screen give (`SheetBLive.withOwnECarbs`, the stock formula of
  `WizardDialogViewModel.kt:532`–`537`). A start word now carries its quick nominal, and a word that went away
  between frame and tap does nothing; before, it became an own amount at that value. The R2 checks at the tap and
  the role locks are unchanged.
- **A low is a warning, never a lock.** No new gate depends on a low. `calcRowGate` reads 1613's primary, which has
  no low state (`InsulinFlowModel.primary`). Mehr's calculator rows are left out only for a fingerstick step or when
  there is nothing to give. Mehr's red low line is text. The dock is hidden only on Anpassen, where "Fertig" leads
  back to it. Frame 19 shows the low's insulin row going to today's S6 with its red warning.
- **Dosing paths.** No file under `kusi/whatif/dosing-paths.txt` differs from `origin/feature/kusi/4.0.0`
  (`1ca3a3444a`). The fix commit changes nothing outside `kusi/calmhome`, `docs/` and `README.md`.
- **Dosing math, limits, loop inputs, timing.** None of them changed. `checkDosingEquivalence --rerun` passes: the
  same dosing code as `2d30cc1ece`, `02d8383`, `0306a1cbd4`, `524aae4c08`, `72d272955f`, `fe82967bf6`, `7cd8115633`,
  `4e17ce2e27` and `a54cef5e08` (for the first three only comment lines differ, as in R10).
- **The rest is display.** The strip's last bolus has two decimals. The S1-F, S4 and S5 field digits use `cappedSp`.
  So rechnet AAPS names the grams counted now and the later ones. The TalkBack label and the sheet's top changed. The
  test doubles now count `carbsNow` and drop a reading older than 9 minutes, as the stock view model does.

### Tests run by the reviewer (fresh, `--rerun`, CI's init script)

| Task | Result |
|---|---|
| `:kusi:whatif:checkDosingEquivalence` | passes (above) |
| `git diff origin/feature/kusi/4.0.0 -- <dosing paths>` | empty |
| `:kusi:calmhome:testDebugUnitTest` | 1013 tests, 0 failures, 1 skipped (the README hero, as before). Of these: `CalmSheetLiveTest` 31, `CalmWizardWiredRenderTest` 10, `CappedSpTest` 3, `InsulinFlowControllerTest` 45, `InsulinFlowUiTest` 33, `InsulinFlowRenderTest` 5, `SheetBRulesTest` 23, `CalmWizardGestureTest` 15, `CalmActionsTest` 17, `CalmWizardRenderTest` 15 |
| The mutation runs | as in the table above; each restored, nothing committed |

Not re-run: `:ui`, `:app`, `:kusi:widgets` and `:wear`. The fix commit touches none of them, and H9 has not changed
since R10.

### A note (information, optional hardening; not a finding for 1614)

The sheet's actions check `sheetOpen` at the tap. That means "not busy", so the check is open again while the confirm
shows. The sheet is not on screen then. But a tap that lands in the one frame between the switch to the confirm and
the sheet leaving the screen could still reach a start word, ± or a tab. It cannot reach Anpassen, whose handlers were
drawn off, or the bar, which has no drag gesture while AAPS checks. Such a tap could change the calculator's grams
behind the confirm. It cannot change what is given: the confirm's amount and lines are the master's for the id it
holds, and the hold commits that id. 1613's keypad has the same one-frame window. This was not tested on a device. An
optional change later: let `sheetOpen` also require the entry screen.

### For the owner

- **G2 and the go are the owner's.** Install at a quiet moment, phone and watch as one pair from `f7d35bc3c6`. Run
  `make verify VERSION_CODE=1614` first: it must show code 1614 and certificate `6ff302f5…cd4b166b` for both. Afterwards
  check the loop runs and IOB. The first real use should be a small dose, watched in the AAPS log. G2 item 6 checks
  this fix on the phone.
- **Still open from §23.26:** the defaults are built. Items 2 (in a low, the calculator's insulin behind Mehr) and 3
  ("Nur KH eintragen" without grams) are the dosing-relevant ones. Both follow the low rule.
- **The note above:** whether to take the hardening in a later build.
