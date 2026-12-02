# DOSING review, round 11: calm sheet preferences (build 1615 candidate)

**Verdict: FIX FIRST. No veto.** One finding must be fixed before build 1615 is built for the phone (R11-F1: an
untouched start value can turn into an own amount although the owner never chose a value, and then its rules stop
taking it back). The fix is small and stays inside `CalmWizardHost`. One test gap and one wording fix should go with
it; one point is information for the phone check. Every other path is sound: a start value never gives or records
anything by itself, the only way on is "… prüfen" → today's prepare → the S6 confirm → the hold → the check at the end
of the hold → today's commit, and no dosing code changed. This is an independent review of the code, done on 2 Dec
2026. The reviewer changed no code. **Nothing is built or installed without the owner's go.**

## Scope

| | |
|---|---|
| Branch | `kusi/4.0.0-r20`, reviewed at `9dc854e66a` |
| Reviewed diff | `kusi/4.0.0-r19` (`287dc3d5fe`, build 1614 as reviewed in round 10) `..9dc854e66a`: `6097a728d7` (faster bar), `b6f6615834` (first tab, start values, the §23.26 decisions, R10's hardening), `4d30eec7e8` (renders), `9dc854e66a` (docs) |
| Plan | The pre-code review of the plan ("go with changes", R11-1 to R11-9); where each is met: spec §25.5 |
| Dosing math, SMB, AutoISF, limits, loop inputs and timing | not changed (section 1) |
| Core | no file, no new hook (H9 unchanged) |
| Kusi | `:kusi:calmhome` only. `:kusi:widgets`, `:kusi:confirmcore`, `wear/` and the weardata contract are untouched |
| Outside `kusi/calmhome` and `docs/` | `README.md` and `app/src/testFull/resources/prefs-schema.txt` (3 rows, a test resource) |
| Settings | three new keys: `kusi_calm_home_insulin_first_tab` (carbs / insulin, default carbs), `kusi_calm_home_start_carbs` (0 to 60 g, default 0), `kusi_calm_home_start_insulin` (a list "0", "0.50" … "3.00", default "0") |

## Method

1. **Dosing code.** `:kusi:whatif:checkDosingEquivalence --rerun`; `git diff` of every path in
   `kusi/whatif/dosing-paths.txt` against `origin/feature/kusi/4.0.0` (`14a336c89b`) and against `kusi/4.0.0-r19`; the
   list of files outside `kusi/calmhome` and `docs/`.
2. **Every production line of the diff**, with the code it calls: `StartValueRules`, the host's `StartState`,
   `startTick`, `applyStart`, `withdrawStart`, `userActed`, `review`, `reviewStart`, `startTapOpen`, `startAllows`; the
   controller's `sheetOpen`, `setCarbs`, `reviewStartAmount`, `sheetAmountEnabled`, `startPrepare`, `onPrepared`,
   `holdDone`, `HoldEndCheck`; `SheetBOpening`, `SheetBDock`, the role lock; `ValueBar` and the bar's gestures; the
   new facts in `CalmStateMapper` and where Calm home's host reads them; the settings and their parsing.
3. **Attacks.** A pre-filled amount given without a deliberate tap (the same tap that opened the sheet, a double tap,
   TalkBack, a stale button after a take-back); stacking (a bolus, an SMB, carbs, IOB); a low now or within 2 h; old,
   missing, frozen glucose; falling; a lowered max bolus or hard limit; a value off the pump step; an imported
   setting; a wrong reading or other grams; a cancelled or refused confirm; a tab switch; Genau, Mehr, Anpassen, S1-F,
   S4, S5; a wall, a fast drag, a lift.
4. **Mutation runs.** One guard at a time undone in the review's checkout, the targeted tests run, the file restored
   from git (nothing committed, the tree clean after each run).
5. **Throwaway tests** for the findings, run once and deleted (not committed).
6. **Tests.** The affected module tests fresh (section 8).

## 1. Dosing code: unchanged

- `checkDosingEquivalence` passes: the same dosing code as every installed build it lists (`2d30cc1ece`, `02d8383`,
  `0306a1cbd4`, `524aae4c08`, `72d272955f`, `fe82967bf6`, `7cd8115633`, `4e17ce2e27`, `a54cef5e08`; for the first three
  only comment lines differ, in `KusiHistoryKeys.kt` and `KusiObjectives.kt`, as in round 10).
- No file under `kusi/whatif/dosing-paths.txt` differs from `origin/feature/kusi/4.0.0` or from `kusi/4.0.0-r19`.
- Nothing in `implementation/`, `plugins/`, `core/`, `ui/`, the command queue, the executors, the constraints or the
  pump drivers. `QuickAmountRules`, `CalmBatchActions`, `ConfirmFrame`, the S6 screens, `HoldEndCheck` and the commit
  are byte for byte as in 1614.
- The six new `InsulinFlowFacts` fields (`lastCarbsAt`, `carbsPending`, `lastLowAt`, `zeroTemp`, `ttAboveProfile`,
  `profileModified`) are filled by `CalmStateMapper` from what Calm home's host already reads (the newest NORMAL bolus,
  the valid carbs entries, the curve's readings, the temp basal, the running temp target, the profile-modified text).
  Their only reader is `StartValueRules`, and every rule that reads them can only withhold a start value.

## 2. Every path from a start value

A start value is the owner's setting, read by an exact match (`StartValueRules.insulinStart`: only "0.50" … "3.00";
`carbsStart`: only 0 to 60, never clamped). It is applied at most once per open, on the opening tab, on the first frame
where the sheet is open, within 2 s and before any action; a tab switch starts at 0.

| On the sheet | Path | Checked before anything is prepared | Then (unchanged) |
|---|---|---|---|
| Insulin tab, untouched start value, "x IE prüfen" | `WizardHandOff.Start(x)` → `CalmWizardHost.reviewStart` → `InsulinFlowController.reviewStartAmount` | the state is `Applied` on the Insulin tab; the sheet's index and value are exactly the applied ones; 1 420 ms after the open and 800 ms after the value was set; the 17 rules allow exactly x now (the last frame's Calm home facts, the flow's live values); `sheetOpen` (ready, entry screen, not busy, not closed); `sheetAmountEnabled` (on the pump step, never floored, at most the effective max bolus, not record only, own amounts allowed); the quick amounts offered now | `FlowIntent.Quick(x)` with `CalmBatchActions.pump(x, step, null, now)` (the batch the quick pills and an own amount without eating soon build) → master `prepareBatch` → S6 "feste Menge, ohne Rechner" (plus "Der Rechner sagt: jetzt kein Insulin." when it does) → hold → `HoldEndCheck.Kind.QUICK` (fresh sensor glucose, trend known, not falling fast, no dialogs-only reason, no bolus meanwhile, the widget's blocks) → `commitBatch` |
| Same value, as `Own` or a word's `Quick` | `review` | refused while the state is `Applied` | nothing prepared |
| Carbs tab, untouched start value, "x IE prüfen" or "20 g KH eintragen" | `WizardHandOff.Calculator(20, x)` → `review` | the tab is Kohlenhydrate; the grams are exactly the applied grams; the tap lock; the carbs rules allow it now; then today's `reviewCalculator` (H9's tag, the result current for the newest reading, the drawn grams and IE, 1613's primary) | today's calculator path (`prepareManualWizard` → S6 → hold → commit). Carbs are recorded only by that commit, after the confirm and the hold |
| Carbs tab, Mehr "Korrektur x IE prüfen" while 20 g are the untouched start value | `Calculator(0, x)` | refused (grams differ); it is refused in 1614 too while the field holds grams | nothing prepared |
| "Nur KH eintragen" | `onCarbs` | – | the stock carbs dialog, empty: no insulin, no grams carried (decision 3) |
| A rule says no (any frame, no prepare running, finger up) | `withdrawStart` | – | the value goes to 0 (insulin index 0, or `setCarbs(0)`), the reason's words, `autoSeq` starts the 800 ms role lock; never applied again in this open |
| A stale "x IE prüfen" after a take-back or after the user acted | `review` | `reviewStart` needs `Applied`; `Own` and `Quick` keep their 1614 checks | nothing prepared from a stale start hand-off |

What holds on every path:

- **Pre-filling never gives or records.** `applyStart` sets the session's index (insulin) or calls `setCarbs(g)` (the
  bar's own call: the field and `updateCarbs`). Closing the sheet records nothing; the calculator's view model lives in
  the flow's own store and is cleared with it, so the 20 g never reach the stock calculator or the carbs dialog.
- **No blind tap.** The tap that opens the sheet, a second tap in the same place and TalkBack's activation all go
  through `review`, which keeps the 1 420 ms / 800 ms lock; FlowFrame's 620 ms lockout and the dock's role lock stay.
- **No stacking at the moment of the tap.** Rules 5 to 13 (a low within 2 h, below 90 mg/dL, falling, IOB unknown,
  max(total IOB, bolus IOB) ≥ 1,00 IE, a NORMAL bolus within 2 h or one running or unconfirmed, carbs within 2 h or
  pending or COB ≥ 5 g, a zero temp, a raised target or a modified profile) run at the open, on every frame, and again
  at the tap. An SMB being delivered turns the quick amounts off and takes the value back for good. At the end of the
  hold the QUICK check refuses a bolus given meanwhile.
- **Max bolus.** Rule 15 withholds a start value at or above 0,8 × the effective max bolus (never the near-max zone);
  `sheetAmountEnabled` and the master's constraints apply at the tap and at prepare. A lowered max bolus between the
  frame and the tap refuses the tap (tested).
- **Never a value for an older reading or other grams.** The insulin start value is a fixed amount, re-checked with the
  live glucose state at the tap and at the end of the hold. The carbs start value goes through H9's tag and the
  newest-reading check exactly as a chosen value.
- **It looks exactly like a chosen value**: the same number element (two decimals and "IE"), the same gauge; one quiet
  line "Startwert aus den Einstellungen" (TalkBack: ", Startwert"); S6 is unchanged.
- **A low warns, never locks.** Rule 2 withholds both start values in a low; nothing is closed.

## 3. The first tab and the low override

- `SheetBOpening.tab(entry, first, carbsFirst)`: a tap opens the setting's tab, the hold the other one; in a low (Calm
  home's red rule, also a stale low) or with old, missing, frozen or flagged glucose (the flow's 9-minute rule) both
  open Kohlenhydrate. It is decided once at the open (`InsulinFlow.kt:157`); a new reading never moves an open sheet.
- In a low the carbs tab leads with "Nur KH eintragen" also at 0 g (a carbs-only route, no insulin); the Insulin tab
  stays one tab tap away with its red card and its "… prüfen" (a warning, never a lock). This is the owner's rule of
  30 Nov and round 8's.
- A tap always resets the hold's flag (`CalmHome.kt:208`), so after one hold the next tap opens the setting's tab again.
  TalkBack's hold label comes from the same function. The 1613 keypad uses neither the tab nor the start values.
- The unknown stored value is Kohlenhydrate (`InsulinFirstTab.of`).

## 4. The faster bar

- 7 dp a step after a first step of 10 dp from rest and after every wall; the 8 dp dead band stays; no velocity
  acceleration; no momentum: `up` only undoes, it never moves on. The measured table (spec §25.1) matches
  `ValueBarRules.travelFor` and `CalmWizardRulesTest`.
- **One detent per step, a haptic per detent**: every index change is one `BarEvent.Step` and one
  `SegmentFrequentTick`; a large move in one event makes several steps, each with its event.
- **Walls**: the loop stops at `maxIndex` / 0 with one bump, keeps no travel and resets the first step, so a fast drag
  never jumps over a wall and pulling back needs 10 dp. The insulin scale ends at the effective max bolus, the carbs
  scale at max carbs.
- **The lift** undoes at most two steps made in the last 100 ms (`LIFT_UNDO_MAX`), never past the value 100 ms before
  the lift and never outside 0 … max. A flick down onto 0 that lifts at once can come back up to two steps above 0;
  that value is shown, settles for 500 ms and needs "… prüfen" like any other. Not a dosing risk.
- The bar's drag only starts after the touch slop and a sideways decision (`barGestures`): a plain tap on the bar is
  never a value.

## 5. R10's hardening

`sheetOpen = keysOpen && screen is FlowScreen.Entry` (`InsulinFlowController.kt:421`). `setCarbs`, applying a start
value, the tabs, the bar, ±, the words, Genau, the keys, "Ohne Glukose" and Pen-Dosis check it. On the confirm, S4, S5,
the lock view, the outcome and while committing no sheet action changes anything. `keysOpen` is unchanged, so 1613's
keypad and S1-F (which is `Entry`) behave as before; `setCarbs` has no caller outside the sheet. Test:
`CalmSheetStartTest` "sheetOpen needs the entry screen …"; with the hardening undone it fails (section 8).

## 6. The pre-code requirements R11-1 to R11-9

| | Required | Found |
|---|---|---|
| R11-1 | the insulin start value's rules, words, never a lock | met: 17 rules in the agreed order, the thresholds pinned by `theThresholds_areTheReviewedOnes`, boundaries tested (119/120 min, 0,99/1,00 IE, −4,9/−5,0, 89/90, 22:59/23:00/05:59/06:00, 0,8 × max ± one step, every pump step) |
| R11-2 | the carbs start value's rules | met; see R11-F3 for one sentence of its rationale |
| R11-3 | once per open, opening tab, 2 s, before any action, taken back on the first no, never again | met for a value that was taken back; **not fully met** for the provenance flag (R11-F1) |
| R11-4 | one hand-off with a check at the tap | met: `Start` → quick path; `Own` and `Quick` refused while untouched; the rules again at the tap |
| R11-5 | no blind taps | met: 1 420 ms after the open, 800 ms after the value was set, `autoSeq` for the dock and Mehr |
| R11-6 | the settings | met: a list for insulin read by exact match; carbs 0 to 60, outside is off; the keys in the snapshot test |
| R11-7 | the words and their order | met (display) |
| R11-8 | additive facts only | met: six fields, withhold-only |
| R11-9 | R10's hardening | met, with a test that fails without it |

## 7. Findings

### R11-F1 · FIX FIRST (low): the start value can become an own amount without a chosen value

**What.** The provenance flag (`StartState.Applied`) is what keeps a start value under its rules: while it is set, the
rules run on every frame and the first "no" takes the value back to 0. Two actions clear it without changing the
value:

1. **A bar touch that ends on the start value.** `act(Bar(touching = true))` calls `userActed()` at the touch
   (`CalmWizardHost.kt:200`). A sideways move past the touch slop but under the first step (about 8 to 10 dp), or a
   quick one- or two-step flick that the lift undoes (two steps in the last 100 ms), leaves the index on the start
   value, now `Spent`.
2. **Genau on the Insulin tab, then back.** `Exact` calls `userActed()` (`:218`) and opens S4, whose field starts empty
   (`openOwn`). Back (`backToEntry`) returns to the sheet with the session's index still on the start value, `Spent`.

In both cases the sheet shows "2,00 IE prüfen" as an own amount, the line "Startwert aus den Einstellungen" is gone,
and no rule takes it back any more.

**Reproduced** with throwaway tests on the real host and controller (the flow's fake backend, synthetic data):
2,00 IE applied → a bar touch and lift on the same index (or Genau → S4 → Back) → `Spent`, index unchanged → the home
facts change to 1,50 IE active and falling −6 mg/dL per 5 min (both withhold a start value) → nothing takes the value
back → `review(Own(2.00))` prepares `FlowIntent.Own(2.0)`. A second test shows a two-step flick inside 100 ms coming
back to the start index on the lift.

**Effect.** Nothing is given without "… prüfen", S6 (AAPS's lines, the active insulin, the amber falling line) and the
hold, and the own-amount path is the one round 10 reviewed for any value on the bar. But the anti-stacking, falling,
low-within-2-h and carbs rules stop guarding a number the owner never chose on this screen, and the end of the hold
runs the OWN check (no freshness or trend check) instead of the QUICK one. The pre-code review's own reason for the
reset applies: "the owner never chose this number". The window is the time the sheet stays open after such a touch.

**Fix** (inside `CalmWizardHost`, no other file):
- The bar clears the flag only when the value changes: do not call `userActed()` at the touch; at the lift, clear it
  only if the lifted index differs from the applied index. While the finger is down the rules already pause
  (`session.touching`) and the dock is "Loslassen" (no hand-off). A lift back on the start value keeps `Applied`
  (same `at`, no `autoSeq` bump), so the rules run again on the next frame.
- Genau on the Insulin tab does not clear the flag (S4 starts empty; Back returns to the untouched start value under
  its rules). On the carbs tab the keys page edits the same field, so the first key clears it, as now.
- Tests: a touch and lift on the same index keeps `Applied` and a later "no" takes it back to 0; a flick undone by the
  lift, the same; Genau → S4 → Back keeps `Applied`, `Own` refused, `Start` goes the quick way, a "no" takes it back.
- Spec §25.4.3: "the flag goes only when the owner changes the value (a net step, a word, a key, a tab switch)".

### R11-F2 · should fix (nit, test): the controller's own quick check is untested

`reviewStartAmount` refuses when the quick amounts are not offered (`InsulinFlowController.kt:479`). With that line
removed no test fails, because the host's rule 4 (`startAllows`) refuses first. Keep the line (defence in depth) and
add a controller test: an applied start value with an SMB being delivered, or falling fast, set only on the
controller → `reviewStartAmount` false, nothing prepared.

### R11-F3 · should fix (nit, wording): "the calculator counts the trend"

`StartValueRules.carbs`' KDoc and spec §25.4.2 say the carbs start value needs fewer rules because the calculator
"counts the glucose, the trend and the active insulin". AAPS's calculator counts the trend only when "Trend" is ticked
(`wizard_include_trend_bg`, default off). Say "the glucose and the active insulin (the trend only when it is ticked)".
Optional, stricter only: add the insulin rule's "falling" (delta ≤ −5, or < 100 mg/dL with ≤ −2) to the carbs rules.

### R11-F4 · information (for the phone check): the insulin start value will often be 0

In his quasi full closed loop, 1,00 IE or more active, an SMB delivered while the sheet is open (it takes the value
back for good), a bolus or carbs in the last 2 h, a raised target and the night each withhold it. Expect "Kein
Startwert: …" often; that is the rules working. The log line per start value (applied, withheld, taken back, with its
reason) is the basis for any later change of a threshold, and any loosening needs a new dosing review. The night
rule's hour follows Calm home's 30 s tick, so it can lag by up to 30 s at 23:00.

## 8. Tests run by the reviewer (fresh, `--rerun`)

| Task | Result |
|---|---|
| `:kusi:whatif:checkDosingEquivalence` | passes (section 1) |
| `git diff <origin/feature/kusi/4.0.0 and kusi/4.0.0-r19> -- <dosing paths>` | empty |
| `:kusi:calmhome:testDebugUnitTest` | 1 062 tests, 0 failures, 1 skipped (the README hero, as before). New: `StartValueRulesTest` 18, `CalmSheetStartTest` 21 |
| `:app:testFullDebugUnitTest --tests *PreferenceKeySnapshotTest*` | 2, 0 failures (the three new keys) |
| Mutation: `sheetOpen` back to `keysOpen` | `CalmSheetStartTest` "sheetOpen needs the entry screen …" fails |
| Mutation: the tap lock off (`startTapOpen` always true) | 3 tests fail |
| Mutation: `Own` accepted while the start value is untouched | 1 test fails |
| Mutation: the rules not re-checked at the tap | 1 test fails |
| Mutation: the controller's quick check removed | no test fails (R11-F2) |
| The reviewer's throwaway tests for R11-F1 | pass as described (the flag lost, the value kept, `Own` prepared). Not committed |

Not re-run by the reviewer: the full `:ui:testAndroidHostTest` (no file under `ui/` changed; the builder reports the
2 known `OverviewScreenVariantsTest` failures), `:kusi:widgets` (unchanged), `:wear:compileFullReleaseKotlin`
(unchanged).

## 9. Residual risks (for gate G2 on the phone, with the owner's go)

- **7 dp on the S24.** One distinct tick per step at his speed, 45 g and 1,00 IE still easy to hit; if the ticks blur,
  `PITCH_DP = 8` is one constant.
- **The first real use of a start value** should be a check only: open, see 2,00 IE with its line, "2,00 IE prüfen" →
  S6 "feste Menge, ohne Rechner" → Abbrechen. Give nothing unless meant.
- **A withheld start value** is checked only when it happens naturally; never provoke a low, a fall or a bolus.
- **Not on a device yet.** Everything above is JVM and Robolectric with synthetic data.

## Verdict

**FIX FIRST, no veto.** Fix R11-F1 with its tests before build 1615 is built for the phone; R11-F2 and R11-F3 should go
in the same commit; R11-F4 is information. No dosing math, SMB/AutoISF logic, limit, loop input or loop timing
changed; `checkDosingEquivalence` passes and the dosing paths are unchanged. A start value never gives or records by
itself; the untouched insulin start value goes the quick path with its checks at the tap and at the end of the hold;
the tab preference opens Kohlenhydrate in a low or with old glucose and never locks Insulin; the faster bar keeps one
detent per step, hard walls with words, no fling and a settling lift; R10's hardening is in with a test.

**After the fix:** a short re-check by the reviewer (the fix and its tests) is enough, as long as the fix stays inside
`:kusi:calmhome`, only narrows when the flag is cleared, `checkDosingEquivalence` passes and the dosing paths stay
unchanged. Then gate G2 with the additions of spec §25.8 and the owner's go; build the phone and watch pair from one
commit, `make verify` the certificate, install at a quiet moment, check loop runs and IOB.

**Revert.** Without a new build: "Startwert Insulin" = "0,00 IE (aus)" and "Startwert Kohlenhydrate" = 0 switch the
start values off; "Insulin-Blatt öffnet mit" = Kohlenhydrate gives 1614's tabs; "Insulin: erster Bildschirm" =
Tastenfeld gives 1613's keypad. In code: revert `b6f6615834` (settings, start values, decisions, hardening) and
`6097a728d7` (gearing).
