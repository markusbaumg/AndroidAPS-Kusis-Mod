# DOSING review, round 8: Calm home insulin flow

**Status: reviewed; ships in build 1611 (round 9). Needs the owner's go before install.** Phone and watch are installed as a matched
pair (the watch now uses `:kusi:confirmcore`), at a quiet moment: BG flowing, no bolus running, then check the loop
runs and IOB.

**What.** Calm home's Insulin button opens a new insulin flow instead of the Insulin menu (branch
`kusi/4.0.0-insulin-flow`, from Calm home 1609 `a3431e96dd`; commits `f6a3a2e0c1` hooks, `a0d6ab89f9` sheet,
`1f998f9ec1` test isolation, `7ed133e192` renders, `a31919950d` review fixes and the owner's low change, and the
commit "Insulin flow: dosing review and docs" with this review). One sheet: the stock calculator answers "Carbs you
eat" live; quick amounts 0,5 and 1,0 IE, Own amount, Pen dose (record only) and Carbs only (the stock dialog). Review
asks AAPS to prepare; one confirm shows the amount AAPS will really give (equal to its BOLUS line and to the parked
dose), AAPS's lines verbatim, a limit in words, the watch's warning chips and the 2-minute expiry. Nothing is given
until the button is held about 1 s after a 0,8 s lockout. The stock menu, calculator and insulin dialog stay one
setting ("Insulin opens") or a long press away. Design record:
[docs/kusi/insulin-flow/DESIGN_AND_PLAN.md](docs/kusi/insulin-flow/DESIGN_AND_PLAN.md); every screen with before,
after and why: [docs/kusi/calm-home/insulin-flow](docs/kusi/calm-home/insulin-flow/README.md).

**Why.** The owner asked for a phone insulin flow like the watch's: few taps, the amount AAPS really gives on the
confirm, and nothing given by accident.

**Owner decisions (30 Nov).** Q1 German "IE" everywhere (AAPS's own strings). Q2 two quick amounts on the sheet,
never one tap: the same prepare, confirm and hold. Q3 (left to the team) a pen dose above max bolus is recorded as
injected, with an amber line and a second hold, and refused above the AAPS hard limit: capping the record would
under-count IOB, and the loop could then add insulin. Q4 the hold as specified. **Later that day: "do not lock the insulin
button when you're low. I don't want this restraint."** A LOW, URGENT LOW, stale low or low fingerstick warns (a red
line on the sheet and the pump confirm) and never locks; same rule and words as Calm home 1610 (`3bd8c493b1`). The
quick pills stay offered in a low (the maintainer's reading of the owner's words, reversible in `QuickAmountRules`).

## Scope

| | |
|---|---|
| Dosing math, SMB, AutoISF, loop timing | not changed |
| Limits (max bolus, max carbs, `HardLimits`, `SafetyPlugin`, `ConstraintsChecker`) | not changed; read only |
| Core | 8 display-only hooks (below), one test-infrastructure change, the module include |
| Kusi | `:kusi:calmhome` (the flow), `:kusi:confirmcore` (new: the watch's confirm warnings, moved unchanged), `WidgetLogic.bolusBlocks` in `:kusi:widgets` (`bolusBlock` unchanged) |
| Stock callers (stock dialogs, watch, widget, NS client) | every computed value unchanged (goldens) |
| Settings | no new key; "Insulin opens" keeps its key, its default becomes `sheet` |

## Hooks (each marked `// KUSI: insulin flow`, display only)

| | Where | What |
|---|---|---|
| H1 | `ActionProgress.Prepared` | 4 trailing fields, null by default: `offeredInsulin`, `requestedInsulin`, `offeredCarbs`, `recordOnly` |
| H2 | `MasterActionExecutor.PrepareResult.Preview` | the same 4 fields |
| H3 | `MasterActionExecutorImpl.prepareWizard` / `prepareBatch` | set them from values already computed (wizard: `insulinAfterConstraints`, the BOLUS line; batch: the capped dose, a record-only as typed) |
| H4 | `RoleBranch.prepare` | copies them on a master |
| H5 | `BolusPreview` (wire) | the same fields, only when set (`encodeDefaults` off: the old JSON otherwise) |
| H6, H7 | `ClientControlReceiver`, `ClientControlRoundTrip.payloadToPrepared` | send and read them for a client phone |
| H8 | `WizardDialogViewModel.deliverManualWizard` | split without a change into `wizardInputs`, `prepareManualWizard`, `commitManualWizard`, `discardManualWizard` |
| | `settings.gradle`, `wear/build.gradle.kts` | `:kusi:confirmcore`, used by the watch and Calm home |
| | `app/src/test/.../TestRoot.kt` (`// KUSI: test isolation`) | the graph tests' settings store is a subclass mock (an order-dependent `DisabledMockException`); test code only |

Nothing that commits or delivers reads H1–H7: commit and discard take the id. No hook in `InsulinDialogViewModel`
(Calm home builds its batch itself, `CalmBatchActions`). File-level detail and revert notes:
[KUSI_PATCHES.md](KUSI_PATCHES.md), track insulin-flow.

## Paths (every amount goes through an existing AAPS path)

- **Calculator (meal, correction, carbs only):** a fresh stock `WizardDialogViewModel` per open sheet →
  `prepareManualWizard()` (the stock `wizardInputs`) → `WizardExecutor.prepare(Manual)` → master `RoleBranch` →
  `MasterActionExecutorImpl.prepareWizard` (`BolusWizard.doCalc`, `buildConfirmationLines`,
  `applyBolusConstraints`, SMB pause / `closeAt`) → confirm → `commitManualWizard()` → `WizardExecutor.commit` →
  `CommandQueue.bolus`. The advisor ("Eat now" / "Give now, eat later") is the stock one; nothing is preselected.
- **Quick 0,5 / 1,0, Own amount:** `CalmBatchActions.pump` (floored to the pump step as the stock insulin dialog,
  the eating-soon TT only when switched on) → `BatchExecutor.prepare(Sources.InsulinDialog)` →
  `MasterActionExecutorImpl.prepareBatch` (`capFixed`) → confirm → `BatchExecutor.commit`.
- **Pen dose:** `CalmBatchActions.pen`: record only by construction → the same batch path, recorded as typed.
- **Gates around them:** the stock BOLUS protection (fingerprint) before the sheet opens and before "Record pen
  dose" in the lock view; `InsulinAvailability` / `InsulinRules` and `PenLocks` at the tap, after the prepare and live
  while open; `HoldGesture` (0,8 s lockout, a fresh one-finger press, 1 s, a tap does nothing, never re-arms, every
  content change restarts the lockout); `HoldEndCheck` on a fresh snapshot (`WidgetBolusFlow.readSnapshot` →
  `WidgetLogic.bolusBlocks`, `Block.LOW` skipped by the owner's rule) that can only refuse; `ConfirmFrame` (big number
  = BOLUS line = parked dose, a pump request that comes back record-only is refused, a pen request that comes back as a
  pump bolus or with another amount is refused, a pen record above the hard limit is refused); the master's 2-minute
  expiry; `RunningModeGuard` / `PumpCommandGate` and the constraints on the master, unchanged.

## What was attacked

Five reviews and a re-check read the branch (all read-only), then a build panel walked 30 renders: six
simulated personas (AI), not real people; not a clinical or usability study.

- **Dosing A (the flow), at `7ed133e192`:** a dose without the confirm and a completed hold; more than the big number
  or the BOLUS line; every exit (Cancel, Back, the dimmed home, rotation, `ON_STOP`, an urgent alarm, viewing only, a
  late prepare) discarding exactly once; record-only vs pump in both directions; the pen rule (Q3) against the stock
  dialog's field cap and the master's uncapped record; quick-amount conditions; the eating-soon target; the
  protection; fingerstick typing in mmol/L and mg/dL; a calculator without glucose; locks and "dialogs only" that
  change during "Checking"; a bolus that lands between the prepare and the hold.
- **Dosing B (math and hooks), at `7ed133e192`:** every core line; the 13 legacy goldens of `InsulinFlowHookTest`
  run on the merge-base (they pass there, so they were recorded before the hooks) and 16 new inputs (correction 250
  mg/dL, low with carbs, 120 % with a cap, carb time and alarm, IOB on and off, nothing needed, step 0,1, a batch below
  one step, a capped batch, carbs only, pen 2 U at −15 min, record-only with carbs, eating-soon TT with 0,5 U, 1,0 U,
  floor 1,25 → 1,2) dumped before and after: **identical** (insulin, carbs, lines, advisor lines, `wizardDetail`, for
  `Preview` and `Prepared`); wire compatibility both ways; where max bolus, hard limit and max carbs are read.
- **Code and design reviews, at `7ed133e192`:** state handling, the hold gesture, recomposition, the renders against
  the approved mocks.
- **Dosing re-check, at `a31919950d`:** the owner's low change against 1610 (`InsulinAvailability.kt`,
  `InWindowSheet.kt`, `InsulinSheets.kt`, `InsulinAvailabilityTest.kt` byte-identical to `3bd8c493b1`), that no
  low lock is left anywhere in the flow and that nothing else got weaker (`every non-low lock still locks` covers every
  `InsulinLock` at the tap, during "Checking" and at the end of the hold), and every round-1 finding.
- **Build panel (simulated personas (AI), not real people; not a clinical or usability study), at `a31919950d`:**
  30 renders in four sets, seven tasks, every frame that looked wrong checked in code.

## Findings and their fixes

Round 1 (fixed in `a31919950d`, all in `:kusi:calmhome`):

| # | Finding | Fix |
|---|---|---|
| A-F1 · important | A mmol/L fingerstick was cut after its first accepted value: "12,4" gave BG 12,0 and the "4" landed in Carbs as 4 g | The value stays in its field until the user leaves it, goes to the calculator once, and Review needs calculator = field; tests type "8,4" and "12,4" |
| A-F2 · medium | The confirm could say "sensor" while the stock calculator had no glucose (bg 0): calculated without the glucose part | No sensor-based Review while the calculator has no glucose of its own (`sensorMissing`); a fingerstick is asked first |
| A-F3 · low | The newest bolus was noted after the prepare | Noted at the tap; unreadable = every bolus at the end counts as new |
| A-F4 | A dialogs-only reason that came up during "Checking" counted as seen | The reason at the tap is kept; another one refuses |
| A-F5 | Keys worked during a prepare | Ignored while busy or before the calculator is ready |
| A-F6 | After "Give now, eat later" Sent said the carbs were recorded | Says they are not |
| A-F7 | No availability check at the tap | Checked at the tap and after the prepare |
| A-F8 | The lock view kept its first reason | Live, says when the lock has ended |
| A-F9 · pre-existing in AAPS | A record-only with no insulin configuration is reported as stored | No pen batch without one (kusi side); the flow says nothing was recorded. `MasterActionExecutorImpl` unchanged |
| B | No computed value changes; the flow still refused in a low, unlike 1610 | The owner's low change, taken from `3bd8c493b1` |
| Code, design | see [design record §14](docs/kusi/insulin-flow/DESIGN_AND_PLAN.md#14-review-round-2-30-nov-2026-the-owners-low-change-and-the-review-findings) | fixed there, except code 5 and 6 (below) |

Re-check and build panel (fixed in the commit with this review, all display only, all in `:kusi:calmhome`):

| # | Finding | Fix |
|---|---|---|
| N1 · medium | With the calculator set to "No meter? Calculate without glucose" in a (stale) low, the sheet said "The calculator counts it" and the confirm "The calculator counted it" above the amber "Calculated without glucose": the user could believe the dose was reduced for the low. It was not | The sheet says "The calculator runs without glucose: no amount here counts it"; the confirm says "This amount does not count it" (`FlowLowWarning.confirmBody`: NOT_COUNTED for `GlucoseSource.NONE`) |
| M2 | On a calculator confirm the red line always said "The calculator counted it", also when the low came after the prepare (the parked dose used the reading before, up to 2 min older) | The Review notes the glucose it prepared with (`FlowIntent.Wizard.bgMgdl`, from the same view model state the prepare reads). "Counted" only when that glucose was itself below the LOW line; otherwise "Calculated with 7,4 from before this low: cancel and review again to count it." No lock, no refusal (the owner's rule) |
| M3 | Below the target the zero answer said "glucose 3,6 asks for (0,00 U) … It even covers about 11 g of carbs": the numbers did not add up (the 11 g include the negative glucose part shown as 0), and in a low "covers 11 g" reads as "no need to eat" | Below the target (`insulinFromBG < 0`): "Glucose 3,6 is below your target: no insulin now. About 11 g of carbs bring you back to target." Both numbers are BolusWizard's own |
| M1 | Render 16 ("low while open") showed the calculator ignoring a new low (4,00 U, "+0,76 glucose") under "The calculator counts it". The app follows the reading (stock `followNewReading`); the render's test double did not, nor did the owner page's (its low frames showed "Review correction 0,76" at 3,3) | Both doubles apply the stock `withNewReading` and recalculate: frame 16 now shows 2,55 with "−0,68 glucose", the owner page's low frames 0 U with the below-target line. Test: a new reading on S1 changes the answer, an edited glucose does not; the German font test asserts that the quick confirm and the lock view really open |
| N2 · nit | A fingerstick at or above LOW hides the card while the sensor shows URGENT LOW (only when the calculator has no sensor glucose, F2) | Kept: the fingerstick is the glucose the calculator counts; the comment now says so |
| N4 · nit | `InsulinFlowModel.glucoseSource(s)` unused and maps `bgEdited` to FINGERSTICK | Removed |
| N3 · information | A new "carbs required" row still closes the open flow once; a new LOW keeps it open while the home menu closes (1610) | Intended; no change |

## Test runs

All through `gradle-locked.sh … --rerun` with CI's `-I kusi/ci-known-failures.init.gradle`, on the commit with this
review:

| Task | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| `:app:testFullDebugUnitTest` (CI's app-wear shard) | 222 | 0 | 0 | 0 |
| `:wear:testFullDebugUnitTest` | 857 | 0 | 0 | 3 (stock `@Ignore`) |
| `:kusi:calmhome:testDebugUnitTest` (incl. `FlowLowWarningTest` 4, `InsulinFlowControllerTest` 45, `InsulinFlowUiTest` 29, `InsulinFlowRenderTest` 5 with 190 frames through the clip audit) | 735 | 0 | 0 | 0 |
| `:kusi:confirmcore:jvmTest` | 17 | 0 | 0 | 0 |

One run, `BUILD SUCCESSFUL`, with `--rerun` on every task and `--continue`. This commit changes only `:kusi:calmhome`
and docs. The core hooks' own tests (`InsulinFlowHookTest` in `:implementation`, `WizardDialogViewModelTest` in `:ui`,
`ClientControlRoundTripTest` in `:plugins:sync`, the goldens before and after) ran green at the hook commits (design
record §14, KUSI_PATCHES steps 1 to 4) and are not touched here.

## Residual risks

- **The owner's low rule.** In a LOW or URGENT LOW the flow warns and doses after the same confirm and hold; the quick
  pills stay offered (the nurse persona would add friction in URGENT LOW). This is the owner's decision; it is
  reversible in `QuickAmountRules` (pills) and with Calm home 1610 (`InsulinAvailability`). The home widget and the
  watch keep their LOW lock. *Note from round 9 (r16, R9-5):* no longer so once `kusi/4.0.0-nolowlock` is merged in
  r16: the widget's calculator pill and the watch picker warn instead (DOSING_REVIEW_R8_no_low_lock); only the widget's
  quick-bolus pills keep the LOW block, and they are off.
- **The low line's timing.** On the sheet, "The calculator counts it" can be ahead of the stock view model for the
  seconds until it follows a new reading (`EventAutosensCalculationFinished`). On the confirm the glucose is noted at
  the Review; a reading that the view model takes between the Review tap and the prepare would make the line say
  "from before this low" although the dose counted it (the cautious direction). Display only; the number on the
  confirm is always AAPS's parked dose.
- **Code 5 and 6, not changed:** the screens read some controller state that Compose does not track (collected at the
  top of `InsulinFlow`, covered by the UI tests); `CalmBatchActions` copies the stock insulin dialog's private
  `buildActions` (pinned by `CalmBatchActionsTest` and, through the real executor, `InsulinFlowHookTest`).
- **A-F9 stays in AAPS** for the stock insulin dialog: a record-only without an insulin configuration is reported as
  stored. Only the flow's pen path is guarded.
- **Not on a device yet.** Everything above is JVM and Robolectric with synthetic data. The first real use should be a
  small dose at a quiet moment, watched in the AAPS log.
- **Merge with `kusi/4.0.0-calm-polish`:** the 1610 files are identical; keep one of `TestRoot.kt`
  (`MockMakers.SUBCLASS`) and calm-polish's `KusiTestGraph`; `CalmHomeHost.kt` and `strings_calm_home.xml` have
  side-by-side additions (KUSI_PATCHES, step 4). Re-run this review's test list after the merge.
- **Panel should-fix items (not blocking, display only):** a neutral line on the quick confirm when the calculator
  says 0; ⌫ under the fold on the pen screen above max bolus (DE 1,3 at 745 dp); the pills one scroll down in a low;
  a reason line under the chevron at DE 1,3 on 745 dp; AAPS's "4.00" next to Calm's "4,00" (decision #9 stands).

## Verdict

**SHIP for the matched pair build, no veto.** No dosing math, SMB/AutoISF logic, limit or loop timing changed; the
core hooks are display only and every computed value of the stock callers is unchanged (goldens, before and after).
Every amount goes through the stock prepare and commit, and nothing is given without the confirm and a completed hold.
The open items above are display-only or owner decisions.

**Needs the owner's go before install.** Build the phone and watch pair from the same commit, `make verify` the
certificate, install at a quiet moment, then check loop runs and IOB.

**Revert.** Without a new build: set "Insulin opens" to the menu, the calculator or the insulin dialog (Calm home
settings); a long press on Insulin always opens the stock calculator. In code: revert the insulin-flow commits (the
hooks H1–H7 are additive, H8 restores `deliverManualWizard`'s inline body, the three confirm classes move back to
`:wear`); see KUSI_PATCHES, track insulin-flow.
