# DOSING review, round 9: integration r16 (build 1611)

**Verdict: ship. No veto, no blocker.** This is an independent review of `integration/kusi-4.0.0-r16` at `b4bd1cdb85`,
done on 30 Nov 2026 (the reviewer changed no code), followed by the fixes of its findings and those of the code and
visual reviews in commit `e27accaf92` "r16: review fixes" (section 6), and a re-run of every test. **Install only with
the owner's go.**

**About the commit ids.** The ids in this review are from the integration branch on which r16 was built and
reviewed; they are not on the public branch. On the public branch, build 1611 is the run of commits from
"Nightscout carbs: keep the carbs of a record-only insulin entry" to "README and docs: Calm home 1610, insulin flow,
one low rule, Nightscout carbs fix". The code is the same.

**Install conditions:**
- Phone and watch as a matched pair, both built from the same commit (the build 1611 commit, versionCode 1611).
- `make verify` must show cert `6ff302f5…cd4b166b` for both APKs.
- Install at a quiet moment: BG flowing, no bolus running.
- The NSClient upload queue shows 0, no carbs were entered in the last minutes, and no NSClient full sync is run on the
  master (R8-2 of the Nightscout carbs review).
- Afterwards check that the loop runs, that IOB is right, the widget and the watch picker.
- The first real use of the insulin flow is a small dose, watched in the AAPS log (prepare, commit, the bolus and its
  Nightscout upload).

## What is in it

r16 starts from calm-polish `29e0748e84` (Calm home 1610). Four merge commits follow, then four commits of its own, then
the review fixes.

| # | Commit | Source, and its review |
|---|---|---|
| 1 | `8d7e8a41f5` | B `kusi/4.0.0-insulin-flow` `cea8431713` (DOSING_REVIEW_R8_insulin_flow) |
| 2 | `84b9cec7da` | C `origin/feature/kusi/4.0.0` `2c37e4f5ba` (public 1609 and What-If). Merged against merge base `4e17ce2e27`, because C's production code equals 1609 |
| 3 | `dc41ec0c94` | D `kusi/4.0.0-ns-carbs` `6a6b9554b3` (DOSING_REVIEW_R8_ns_carbs) |
| 4 | `908d46bbc2` | E `kusi/4.0.0-nolowlock` `00a0aacb2f`, which contains lockwidget-rules `7d032317ab` (DOSING_REVIEW_R8_no_low_lock) |
| 5 | `a4bbf335d0` | URGENT LOW cannot be swiped away (owner decision) |
| 6 | `9dfd03d788` | Orbit setting text |
| 7 | `8f76c02401` | Insulin flow panel polish |
| 8 | `b4bd1cdb85` | Docs and KDoc: no low lock on any screen (the E merge condition) |
| 9 | `e27accaf92` | This review's R9-2, R9-3, R9-5 and the code and visual reviews' findings (section 6) |

All commits are by the owner's public identity and carry the Co-Authored-By trailer.

## 1. Every dosing path equals its reviewed branch

**Method.** For every non-doc file changed since the common base `d420d9b374`, the reviewer compared HEAD's blob with
each source tip that changed the file. It also did a three-way check of A against B over their base `a3431e96dd`, and
checked every file that a merge changed beyond both of its parents.

**Production files outside `kusi/`.** Between installed 1609 (`4e17ce2e27`) and HEAD, 18 production files outside
`kusi/` changed. Each is byte-identical to the one branch that changed it and reviewed it:

| Path | HEAD equals | What the hunks are |
|---|---|---|
| `core/interfaces/.../bolus/MasterActionExecutor.kt` | B (H2) | 4 trailing display-only fields on `Preview`, null by default |
| `core/interfaces/.../clientcontrol/ActionProgress.kt` | B (H1) | the same 4 fields on `Prepared` |
| `implementation/.../MasterActionExecutorImpl.kt` | B (H3) | `:444-449` wizard and `:640-648` batch fill the fields from values already computed. No other line changed |
| `implementation/.../RoleBranch.kt` | B (H4) | copies the fields |
| `core/nssdk/.../BolusPreview.kt` | B (H5) | wire fields, null fields not encoded |
| `plugins/sync/.../ClientControlReceiver.kt:797,831` | B (H6) | copies the fields |
| `plugins/sync/.../ClientControlRoundTrip.kt:458` | B (H7) | copies the fields |
| `ui/.../WizardDialogViewModel.kt` | B (H8) | `deliverManualWizard` split into `wizardInputs`, `prepareManualWizard`, `commitManualWizard`, `discardManualWizard`. Same mapping, the same `closeAt` (`SmbPause.MAX_DURATION`), the same reminder cleanup |
| `plugins/sync/.../CarbsExtension.kt:25-28` | D | carbs are always uploaded as "Carb Correction" |
| `core/nssdk/.../NSAndroidClientImpl.kt:456-459` | D | a carbs PATCH carries no eventType |
| `wear/.../QuickBolusPicker.kt`, `QuickBolusView.kt`, `strings_face_bolus.xml` (EN, DE) | E | no LOW lock on the watch picker, a warning instead |
| `wear/.../kusi/confirm/KusiConfirmDetails.kt`, `KusiConfirmText.kt`, `KusiConfirmUi.kt` | B | moved unchanged to `:kusi:confirmcore` |
| `wear/build.gradle.kts` | B | adds `:kusi:confirmcore` |

Nobody reads the H1–H7 fields on a delivery path. Checked with `git grep`: they are only written, copied and shown, and
commit and discard take the id.

**No change at all** in `database`, `workflow`, `pump`, `shared`, `plugins/aps`, `plugins/constraints` (SafetyPlugin,
ConstraintsCheckerImpl), `implementation/queue` (CommandQueueImplementation), `HardLimitsImpl`, `core/objects`
(BolusWizard), `core/keys`, `core/data`, `DataSyncSelectorV3`, `TreatmentMapper`, `SyncNs*Transaction` or
`BolusExtension`. This is empty against every tip: `d420d9b374`, A, B, C, D and E. The review fixes (section 6) touch
no file outside `kusi/calmhome` and docs either.

**Files under `kusi/` that differ from their source:**
- **D:** 0 of its 5 non-doc files differ in HEAD.
- **E:** only `WidgetLogic.kt` and its test. HEAD is E ∪ B: B's new `bolusBlocks` (`:321`) plus E's KDoc on `CalcPill`.
  `bolusBlock` (`:299`) is unchanged since the base.
- **B, five files:**
  - `kusi-ci.yml`: CI only.
  - `settings.gradle`: adds `:kusi:whatif`. That module is guarded so that no app module may depend on it.
  - `TestRoot.kt`: back to stock (R9-6).
  - `WidgetLogic.kt` and its test: as above.
  - B's calmhome files: see below.

**Calm home: the files both A and B changed.**

| File | How it was merged |
|---|---|
| `ThumbButtons`, `InWindowSheet`, `InsulinSheets` | the three-way merge is clean and equals HEAD. B's low changes are 3bd8c493b1's, already in A |
| `InsulinAvailability` | code A == B, byte-identical. HEAD differs only in KDoc (`908d46bbc2`, `b4bd1cdb85`) |
| `CalmStateMapper`, `CalmHomeState`, `CalmHomeScreen` | clean merge (the review fixes add the display-only `lastUrgent`, section 6) |
| `CalmActions.insulinTap` (`:142-160`) | resolved by hand; see below |
| `CalmHome.kt:201` | passes both arguments |
| `CalmHomeHost` | keeps `insulinFlow`, drops `onIobInfo` |
| `CalmHomePlugin` | import only |

The `insulinTap` resolution:
- Locked always goes to the lock sheet, as before.
- SHEET opens directly, also in a low (`:156`). Its own screens warn.
- "Insulin dialog" goes through the menu in a low (`:158`). This is 1610's rule, unchanged.
- Test: `CalmActionsTest` "merge r16".

**Interplay.** The dismissals (`CalmHomeHost.kt:356` `rowDismiss.applied`) set only `carbsAck` and `dismissals` on the
input. `InsulinRules.availability`, `InsulinFlowFacts` and `PenLocks` read the raw input fields. So swiping a row can
never unlock Insulin or the quick amounts.

**Per dosing path:**

| Path | Status in r16 |
|---|---|
| Bolus, CommandQueue | unchanged |
| Calculator (stock and flow) | B: H8 and `InsulinFlowController` |
| Quick amounts | B: `QuickAmountRules`, `CalmBatchActions.pump`. Plus 8f76c02401 and the R9-3 fix, display only (below) |
| Pen dose | B: `CalmBatchActions.pen:35`, `PenAmountRule`, `PenLocks`, `InsulinFlowDeps` |
| Record-only | B, display fields only. `ConfirmFrame.kt:94`: a pump request that comes back record-only is refused |
| Carbs and NS upload/import | D only |
| Widget calculator pill | E (`WidgetLowWarning.kt:40`, `WidgetWizard`, `KusiWidget`, `WidgetBolusActivity`) |
| Widget quick-bolus pills | still `bolusBlock` with LOW. Compiled off: `KUSI_QUICK_BOLUS`, and `make build` does not pass `kusi.widget.quickBolus` (only `build-test` does) |
| Watch picker | E. Watch confirm: B's move, unchanged |
| Hold to give | B (`HoldGesture`, `HoldToConfirm`, `HoldEndCheck`) |
| `closeAt` | B |
| Protection | B: `flowHooks.gate`, BOLUS_WIZARD before the sheet. The host keeps `insulinFlow` only when both stock elements are allowed (`CalmHomeHost.kt:472`). Widget: E |
| SafetyPlugin and constraints | unchanged |

**The commits after the merges** change only `kusi/calmhome` and docs.

- `a4bbf335d0`: rows and swipe only (section 2).
- `9dfd03d788`: one string, EN and DE.
- `b4bd1cdb85`: KDoc and docs.
- `8f76c02401`:
  - `InsulinFlowModel.calculatorSaysZero:246` is a pure read of the calculator state.
  - `ConfirmScreens.kt:211` adds a neutral line.
  - `FlowKit` adds test tags.
  - `EntryScreens`:
    - the row order in a low;
    - `QuickOffCell`, which is not clickable and replaces two disabled cells;
    - the above-max line moved under the keypad;
    - `PEN_DELETE` = `controller.keyPen(Back)`.
  - No amount, path, lock, hold or lockout changed.
- `e27accaf92` "r16: review fixes": section 6.

## 2. The low rule is the same on every surface, and no other lock got weaker

| Surface | In a LOW / URGENT LOW |
|---|---|
| Calm home button | `InsulinRules`: no LOW in `lock()` (`InsulinAvailability.kt:171`). The safety net is `bolusBlock(bolusInputLowBlind)` (`:134`, `:156`) |
| Calm home menu (A == B) | warns |
| Insulin flow sheet, Own amount, pump confirm (`FlowLowWarning`) | warns; the quick pills stay offered (owner) |
| End of the hold | `HoldEndCheck` ignores only `Block.LOW` (`:53-55`) |
| Flow kept open | a LOW keeps the flow open (`FlowHomeEvents.kt:54`) |
| Widget calculator pill | `calculatorBlock = bolusBlock(lowBlind)`, the same rule as `bolusInputLowBlind` |
| Watch picker | warns |

**What stays locked:**
- A low that falls fast stays locked as FALLING_FAST on the watch, and the flow's quick amounts are off.
- A stale low counts as old glucose on all three surfaces: dialogs only in Calm home, STALE on the widget and the watch.
- Every other lock is unchanged, and its tests pass: `InsulinAvailabilityTest` 15, `HoldEndCheckTest` 11,
  `QuickAmountRulesTest` 5, `PenLocksTest` 4, `WidgetLowWarningTest` 20 (sweep), `QuickBolusPickerTest` 44 (sweep),
  `QuickBolusActivityTest` 14, `CalmSheetsTest` 46, `InsulinFlowUiTest` 31, `InsulinFlowControllerTest` 45.

**URGENT LOW cannot be swiped away.**
- `kindOf` and `nameOf` return null for an urgent row (`RowDismiss.kt`), and since the review fixes also for "Last
  reading was low" from an old reading under 54 mg/dL (`ContextRow.Low.lastUrgent`, R9-2).
- `swipeable` is false, and there is no OK and no Hide (`CalmHomeScreen.kt:678`, `:693`).
- `ContextSlot.pick` never hides URGENT LOW, nor such an old very low reading.

**A LOW dismissal cannot hide an urgent low.**
- `back` returns WORSE on any URGENT LOW and on an old reading under 54 mg/dL (`RowDismiss.back`), and `settle` drops
  the dismissal.
- A running Undo strip ends as soon as its dismissal stops holding or a higher row comes.
- "Carbs entered" does not keep a LOW hidden through an URGENT LOW. URGENT LOW is checked before it, and the slot ignores
  dismissals for it anyway.
- Tests: `RowDismissTest` 24, `RowDismissSlotTest` 12, `RowDismissStoreTest` 5, `RowDismissUiTest` 21, `CarbsOkTest` 9.

## 3. Nightscout carbs fix and the insulin flow

- The flow's pen batch never carries carbs (`CalmBatchActions.kt:35`, carbs = 0). Carbs with a pen dose go through the
  stock carbs dialog as their own entry, at their own time.
- The flow's calculator path is a pump bolus. A record-only answer is refused (`ConfirmFrame.kt:94`).
- So the flow cannot create a record-only bolus and carbs in the same millisecond.
- Where that case exists (the stock treatment dialog forced to record-only, a remote batch with recordOnly), D's change
  keeps both documents, through the same `MasterActionExecutorImpl` that the flow uses. `KusiRecordOnlyCarbsNsTest`
  (4/4) runs the real executor in its H3 form, and `KusiBolusCarbsNsCollisionTest` (5/5) also passes.
- A pen record ("Meal Bolus") and a carbs entry ("Carb Correction") never share an eventType, so Nightscout's dedup
  cannot merge them.
- D's condition "ship no later than the flow" is met: both are in r16.

## 4. No dosing math, limit or loop timing change beyond the reviewed branches

`git diff 29e0748e84..HEAD` and `git diff 2c37e4f5ba..HEAD` on `core`, `plugins`, `implementation`, `database`,
`workflow`, `pump`, `shared`, `ui`, `app/src/main` and `wear/src/main` give the same 37 files, tests included.
- Their production lines are exactly the B and D hooks and the E and B wear changes in the table in section 1.
- `database` and `workflow` are empty.
- The SMB pause on prepare is the stock one (`pauseSmb`, unchanged), and every exit of the flow discards.

`:kusi:whatif:checkDosingEquivalence` covers `plugins/aps`, `core/data`, the aps interfaces, `core/interfaces` utils,
`plugins/constraints`, `core/keys` and `core/objects`. Its result: "same dosing code as HEAD" for every listed build,
including the installed 1609 (`4e17ce2e27`), 1600 to 1608 and the public `a54cef5e08`. Older builds differ only in
comment lines. Re-run after the review fixes: section 7.

## 5. Findings

- **R9-2, low (display and docs): a stale urgent low could still be swiped away.** **Fixed** (section 6).
  - `CalmStateMapper.lastRange` is used for every old reading and never gives URGENT_LOW (its trend is old).
  - So a reading under 54 mg/dL that was older than 12 minutes gave `ContextRow.Low(urgent = false, stale = true)`.
    That row was swipeable and had an OK.
  - `docs/kusi/UX_IMPROVEMENTS.md`, `KUSI_CHANGES.md` and the `RowDismiss` KDoc said "also as Last reading was low".
  - `RowDismissSlotTest` tested an input the mapper never built.
  - Not a regression: in 1610 every low row was swipeable. The reviewer left the choice (docs or code) to the owner.
    The owner chose the stricter option (30 Nov 2026): such an old reading under
    54 mg/dL is not swipeable and has no OK or Hide, like URGENT LOW, and a dismissed LOW comes back when such a
    reading appears. The fix makes the code do that (section 6).
- **R9-3, low (display): the keypad could move when a reading crossed the LOW line.** **Fixed** (section 6).
  - The row order followed `state.hero.range` with no hysteresis. With 1-minute readings near 3,9 mmol/L, the quick row
    moved above or below the keypad while the entry screen stayed open (`FlowHomeEvents.kt:54`).
  - The comment ("nothing moves while a key is pressed") held for typing, not for a new reading.
  - A mis-tap only prepares, or types a visible digit. Nothing is given without the confirm and the hold.
- **R9-4, information.** In a low, the 0,5 and 1,0 IE pills sit before the keypad, so they are more visible than in
  range. This is within the owner's decision. Carbs only also moves above the fold. (Since R9-3: when the sheet opens in
  a low.)
- **R9-5, docs nit.** **Fixed** with dated notes in the historical records:
  - `DOSING_REVIEW_R8_ns_carbs.md`: the flow's pen dose carries no carbs.
  - `DOSING_REVIEW_R8_insulin_flow.md`: the widget and the watch no longer keep a LOW lock in r16.
- **R9-6, information.** `TestRoot.kt` is stock again (the insulin-flow branch's test isolation is not kept). The graph
  tests use `KusiTestGraph`; `:app` passes 222 of 222.

## 6. Fixes after the review (commit `e27accaf92` "r16: review fixes")

All inside `:kusi:calmhome`, its tests, and docs. Display only: no amount, limit, lock, hold, lockout, path, loop input
or timing changed; no file outside `kusi/calmhome` and docs.

**R9-2: an old reading under 54 mg/dL cannot be swiped away.**
- `CalmStateMapper.lastUrgent(bg, fresh)`: an old reading (12 min or older) under `LockWidgetLogic.URGENT_LOW_MGDL`
  (54). The mapper passes it to the slot (`ContextSlot.Input.lastUrgent`, last parameter, default false), which puts it
  on the row (`ContextRow.Low.lastUrgent`, last parameter, default false).
- `RowDismiss.kindOf`/`nameOf` are null for that row (no swipe, no OK, no Hide); `ContextSlot.pick` never hides it;
  `RowDismiss.back` gives `WORSE` for a held LOW dismissal when such a reading comes in (a late upload that arrives
  already old). `RowDismiss.Now.lastUrgent` reads the same rule.
- Unchanged: the hero ("last LOW", grey, struck), the row's text "Last reading was low", its red tone, the light, the
  locks (old glucose: dialogs only), the facts and Insulin. No render shows an old reading under 3,0, so no frame
  changed.
- Tests: `CalmStateMapperTest` (a stale 50 stays last LOW, red, not swipeable; a stale 54 keeps its swipe; the rule's
  edges), `RowDismissTest` (no kind, no name, no snapshot; a held stale LOW comes back on a late 50, not on a late 55),
  `RowDismissSlotTest` (never hidden with every kind held; through the mapper: a stale LOW hidden, then a late 50 shows
  the row, drops the dismissal and cannot be dismissed itself).
- Docs say so: README ("Swipe a warning away"), `KUSI_CHANGES.md`, `docs/kusi/UX_IMPROVEMENTS.md`, the `RowDismiss`
  KDoc table, and the design record (`docs/kusi/calm-home/DESIGN_AND_PLAN.md` §11.19, §11.22 and the new §11.24).

**R9-3: the quick row keeps its place while the sheet is open.**
- `InsulinFlow` decides once, when the sheet opens (`quickRowFirst`, `remember`), whether the quick row comes before the
  keypad, and passes it to both `EntryScreen` call sites (`rowFirst`). Opened in a low, the row stays before the keypad
  until the sheet closes; a low that comes while it is open shows the red line and leaves the row under the keypad. The
  red line still follows every reading.
- Test: `InsulinFlowUiTest` `in a low the quick row comes before the keypad, and neither a new reading nor typing carbs
  moves it` (a low while open keeps the row under the keypad; reopened in a low it is first; typing moves no key; back
  above LOW while open the row stays first).
- Frame 16 (`s1_low_while_open_45g`) re-rendered in all five sets and its INDEX line says so; the other frames are the
  same as before.

**Code review.**
- Private folder paths in `docs/kusi/calm-home/DESIGN_AND_PLAN.md` §11.18 and §11.19 removed (finding 1).
- README: Insulin's default is the insulin sheet; the prepared insulin-flow section is pasted after Calm home with a
  build 1611 status line; "(in flight)" gone; Status no longer lists the Nightscout carbs fix as in progress; the "What
  is different from the port" table gains the phone insulin flow and the Nightscout carbs rows (finding 2).
- KUSI_CHANGES: the Settings line lists the insulin sheet; the at-a-glance table gains "Phone insulin flow" (finding 3).
- KUSI_PATCHES: the orphan TestRoot paragraph in insulin-flow step 3 and the "widget and watch keep their LOW lock"
  sentence in step 4 say what r16 does; the integration section lists the commits after the merges and these fixes
  (finding 4).
- Eight unused strings removed from `strings_calm_home.xml` (EN and DE): `kusi_calm_active_insulin`,
  `kusi_calm_active_insulin_carbs`, `kusi_calm_last_bolus`, `kusi_calm_a11y_iob_info`,
  `kusi_calm_row_then_normal_no_smb`, `kusi_calm_row_no_smb_no_tbr`, `kusi_calm_row_pump_not_reached_sub`,
  `kusi_calm_row_bolus_waiting` (finding 5).
- Unused imports removed (`EntryScreens`, `ConfirmScreens`, `CalmHomeScreen`, `RowSwipe`, `InsulinFlowUiTest`); the
  panel polish's inline layout names in `EntryScreens` are imports now (finding 6). The `FlowLowWarning` names stay
  fully qualified: the model object shares its name with the composable in the same file.
- Not changed: the three "ignore only LOW" rules (finding 7, each dosing-reviewed; later Calm home could call
  `WidgetLowWarning.lowBlind`). Finding 8 (the rows that cannot be swiped are more than the owner's literal list: a pod
  fault, a suspended pod and a running or finished bolus too, 1610's design and the safer direction) is for the owner
  to confirm.

**Visual review.**
- The insulin-flow INDEX no longer claims every quick cell is clear of the chevron in every frame: it names frame 14
  for that check and frames 18, 32, 33 and 37 where the off cell can sit under the chevron (the same reason is in the
  line at the top) (finding 1).
- The Calm home INDEX line for S3i says it shows the "Insulin menu" setting; the default since 1611 is the sheet
  (finding 3).
- Accepted as they are: the off cell's text shrinking to fit at DE 1,3 (finding 2, legible, TalkBack reads the full
  sentence), the empty space left of "KH gegessen" in the DE 1,3 urgent row (finding 4, optional layout), and the
  showcase widget's profile name "Default" (finding 5: pre-existing and identical to the public tip; changing it means
  re-rendering every home-widget image, left for a separate docs change).

## 7. Tests

Run on HEAD `b4bd1cdb85` by the reviewer with a clean tree, and again on the review fixes (the second column: the
code of `e27accaf92` "r16: review fixes", 30 Nov 2026 23:42–23:48; only docs were edited after the run). One run each:
`gradle-locked.sh --console=plain --continue -I kusi/ci-known-failures.init.gradle`, `--rerun` after every task.

| Task | at `b4bd1cdb85` | after the fixes |
|---|---:|---:|
| `:kusi:calmhome:testDebugUnitTest` | 851, 0 failed, 1 skipped | 854, 0 failed, 1 skipped (+3: the R9-2 tests) |
| `:kusi:confirmcore:jvmTest` | 17, 0 failed | 17, 0 failed |
| `:kusi:widgets:testDebugUnitTest` | 238, 0 failed, 10 skipped | 238, 0 failed, 10 skipped |
| `:kusi:safety:testDebugUnitTest` | 58, 0 failed | 58, 0 failed |
| `:core:nssdk:jvmTest` | 239, 0 failed | 239, 0 failed |
| `:plugins:sync:testAndroidHostTest` | 1312, 0 failed | 1312, 0 failed |
| `:implementation:testAndroidHostTest` | 1540, 0 failed | 1540, 0 failed |
| `:ui:testAndroidHostTest` | 957, 0 failed | 957, 0 failed |
| `:wear:testFullDebugUnitTest` | 874, 0 failed, 3 skipped | 874, 0 failed, 3 skipped |
| `:app:testFullDebugUnitTest` | 222, 0 failed | 222, 0 failed |
| **Total** | **6,308, 0 failed, 14 skipped** | **6,311, 0 failed, 14 skipped** |

The 14 skipped are gated renders: widgets 10, Calm home 1 (the README hero), wear 3 (the confirm showcase, all faces,
the picker). The other render tests of Calm home and the insulin flow ran (`CalmRedesignRenderTest` 12 of 13,
`InsulinFlowRenderTest` 5) and left the tree unchanged.

The dosing-relevant classes inside these, all green:
- Core hooks: `InsulinFlowHookTest` 29 (the goldens), `RoleBranchTest` 13, `WizardDialogViewModelTest` 19,
  `ClientControlRoundTripTest` 32, `ClientControlReceiverTest` 77, `BolusPreviewKusiWireTest` 4.
- Nightscout: `KusiCarbsUpdateEventTypeTest` 4, `KusiRecordOnlyCarbsNsTest` 4, `KusiBolusCarbsNsCollisionTest` 5.
- Confirm warnings: `KusiConfirmBuilderTest` 15, `KusiConfirmThresholdsTest` 2, `KusiConfirmMatchTest` 5.
- Widget: `WidgetLogicTest` 49, `WidgetWizardTest` 5, `LockWidgetLogicTest` 44.
- Calm home and flow: `CalmActionsTest` 15, `ConfirmFrameTest` 8, `CalmBatchActionsTest` 4, `HoldGestureTest` 9,
  `InsulinFlowModelTest` 9, `FlowLowWarningTest` 4, `InsulinFlowRenderTest` 5.
- Graph tests: `CalmHomeHookTest` 4, `KusiSettingsListGraphTest` 6.

`:kusi:whatif:checkDosingEquivalence --rerun` on the review fixes: "same dosing code as HEAD" for every listed build:
the installed 1609 (`4e17ce2e27`), `7cd8115633`, `fe82967bf6`, `72d272955f`, `524aae4c08` and the public `a54cef5e08`;
the older builds `2d30cc1ece`, `02d8383` and `0306a1cbd4` differ only in comment lines (`KusiHistoryKeys.kt`,
`KusiObjectives.kt`).

## Verdict

**Ship r16 (versionCode 1611) as the matched phone and watch pair. No veto.**
- Every dosing path is byte-identical to a reviewed branch, or is a display-only combination of reviewed branches.
- No dosing math, SMB or AutoISF logic, limit or loop timing changed. The dosing paths are proven equal to the installed
  1609.
- The low rule is the same on every surface, URGENT LOW cannot be swiped away (also as an old reading under 3,0), and no
  other lock got weaker.
- The review fixes are display and docs only.

**Needs the owner's go before install**, with the conditions at the top.

**Revert:** revert `e27accaf92` "r16: review fixes" and the four commits after the merges (newest first), then the
four merge commits in reverse order (KUSI_PATCHES, "integration r16"). On the public branch, revert the build 1611 commits
named at the top, newest first. Without a new build: set "Insulin opens" to the
menu, take the widget off the home screen, and switch the watch picker to the ball or off.
