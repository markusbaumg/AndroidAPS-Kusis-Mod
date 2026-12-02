# DOSING review, P8 UP05-U1: the eCarbs of a failed bolus (upstream 646ed8b55b)

**Verdict: SHIP. No veto.** The port does what upstream's fix intends: the eCarbs of a meal are now stored exactly
when its carbs are. After a successful bolus the stored rows and the user entry line are the same as in build 1614. A
failed, refused, dropped or replaced bolus no longer leaves its eCarbs behind. No dose, limit, SMB or AutoISF path
changes, and no loop run can see a different input. The findings below are documentation and test additions. None of
them blocks. This is an independent review, done on 2 Dec 2026. The reviewer did not write the change and changed no
code. **Nothing is built, merged or installed without the owner's go.** Install it alone, as its own matched pair.

## Scope

| | |
|---|---|
| Branch | `kusi/4.0.0-p8-ecarbs-failed-bolus`, from build 1614 (`kusi/4.0.0-r19`, `287dc3d5fe`) |
| Commits reviewed | `5b255fae89` "DOSING: eCarbs of a failed, dropped or refused bolus are no longer stored (upstream 646ed8b55b)" (code and tests); `0f61bc6374` (docs) |
| Upstream | nightscout/AndroidAPS `dev` `646ed8b55b` (#5491), Milos Kozak |
| Production files | `core/interfaces/.../pump/DetailedBolusInfo.kt`, `implementation/.../queue/CommandQueueImplementation.kt`, `implementation/.../bolus/MasterActionExecutorImpl.kt` |
| Dosing math, SMB, AutoISF, limits | not changed. No file in `kusi/whatif/dosing-paths.txt` differs from build 1614 |
| Loop input | COB: which carbs rows exist after a bolus that was not delivered, and when the eCarbs row is written |
| Weardata, settings, database schema | not changed. `ECarbs` is an in-memory field of `DetailedBolusInfo`; nothing stores or sends it |
| Owner decision | 30 Nov 2026: the recommended held-back upstream fixes, "yes, each alone with a dosing review" |

## Method

1. **Port against upstream.** The branch diff `kusi/4.0.0-r19..kusi/4.0.0-p8-ecarbs-failed-bolus`, hunk by hunk
   against `git show 646ed8b55b` for the three production files.
2. **Every entry path.** Each path traced from the screen to `confirm()` and on to the queue: the phone wizard
   (`deliverManualWizard`), Calm home's insulin sheet (`SheetBLive` into the stock view model), the phone QuickWizard
   (WIZARD and CARBS mode), the watch wizard, the watch QuickWizard and the watch eCarbs screen, a client's wizard and
   batch, the record-only paths, and the advisor branch.
3. **Loop behaviour.** When the loop may run and enact while a bolus is queued or running (`LoopPlugin`,
   `PostCalculationRunner`, `CommandQueueImplementation.bolusInQueue`), and what the DASH driver answers in each case
   (`OmnipodDashPumpPlugin.deliverTreatment`).
4. **Tests, in a clean checkout.** The branch tip checked out detached in a separate worktree, so the build worktree
   was not touched. The affected test classes were run, plus six reviewer probes (not committed). The same tests
   were then run with build 1614's `MasterActionExecutorImpl.kt` and `CommandQueueImplementation.kt` to see which fail
   without the fix. After that came the full `:implementation` suite, the client-control tests of `:plugins:sync` and
   `:kusi:whatif:checkDosingEquivalence --rerun`.
5. **Docs.** The KUSI rows and the author's evidence file, checked against the code. Also checked: no local paths,
   no private names, no chat links and no health data in the committed docs.

## 1. The port against upstream

- `DetailedBolusInfo.kt` and `CommandQueueImplementation.kt` are upstream's hunks byte for byte. In
  `MasterActionExecutorImpl.kt` every upstream hunk of the three paths is present. The only difference is the
  marked record-only line: `eCarbsWithBolus = if (p.recordOnly) null else eCarbsWithBolus(p.insulin, eCarbs)`, and
  the record-only branch keeps `deliver(...)`.
- That deviation is the conservative choice. A record-only FIXED entry with eCarbs stores them at once through
  `deliverECarbs`, as build 1614 does: the same row, `Action.CARBS` / `Sources.Database`, and the same
  `EXTENDED_CARBS` line. Record-only waits for no pump answer, so it never had the bug. `executeBolus`'s record-only
  branch also stores a `DetailedBolusInfo.eCarbs` (upstream's line). That line cannot be reached today, because
  nothing hands a record-only entry eCarbs.
- The upstream parts that were left out are dead code. They were checked:
  - `BolusWizard.executeNormal` has one caller, `WizardDialogViewModel.recordOnly()`, and it always passes
    `forcedRecordOnly = true`. So its `deliverWizardBolus` branch and its non-record `deliverECarbs` branch never
    run, and its record-only eCarbs code (direct `insertOrUpdateCarbs`) is unchanged.
  - `MasterActionExecutor.deliverWizardBolus` has no other production caller.
- The left-out parts do matter in one way: if a later change called `executeNormal(forcedRecordOnly = false)`, that
  branch would again store the eCarbs at once. Upstream's removal closes that door; the port leaves it ajar
  (finding P8U1-5).

## 2. Focus (1): after a successful bolus the eCarbs row is today's row

- **The row.** `createECarbs()` builds `CA(timestamp = eCarbs.timestamp, amount = grams, duration = hours→ms,
  notes = dbi.notes)`. Build 1614's `deliverECarbs` built a carbs-only `DetailedBolusInfo` with the same four values,
  and the queue's carbs-only path called `createCarbs()` on it. The other `CA` fields are defaults in both cases.
  `notes` is the same `notes` value of `confirm()` in both cases.
- **How it is stored.** `storeCarbs()` stores it with `Action.CARBS` and `Sources.Database`, as the carbs-only path
  of build 1614 did.
- **The timestamp.** The timestamp is taken at the confirm, not when the row is written:
  - Wizard paths: `eventTime = currentTime + delay`, read at the top of the wizard part of `confirm()` as before
    (`:848`).
  - FIXED paths: `dateUtil.now() + delay` is now read before the bolus is handed to the queue instead of right after.
    That is milliseconds earlier and the same as upstream (P8U1-6).
  - The value travels inside the `ECarbs` data class. The queue stores what it carries, so the row does not take
    the time of the bolus end.
- **Evidence.**
  - `KusiECarbsWithBolusTest` (success, stopped part-way, FIXED success) compares the row with the one `deliverECarbs`
    stored, with the same action, source and note.
  - Reviewer probe P1 lets the clock run on 7 minutes between the confirm and the pump's answer. Both rows keep the
    confirm time, 80 g at +0 and 35 g at +60 min. P1 passes on build 1614 code too, and that is the point: the final
    rows are identical. Only the moment they are written changed.
- **COB.** The rows that exist after the bolus are identical, so COB from then on is identical. The insert order is
  now carbs first, then eCarbs (before: eCarbs first). COB does not depend on the order. For Nightscout see focus (6).

## 3. Focus (2): the row is now written at the end of the bolus

- **The delay.** The eCarbs row is written when `CommandQueue.bolus()` gets the pump's success. On DASH that is
  about 1.5 U/min plus the pod round trips, so a few minutes after the confirm.
- **No enactment during the bolus.** While a bolus is queued or running, the loop decides but does not enact:
  `LoopPlugin.invoke` reaches `applyTBRRequest` and `applySMBRequest` only when `!commandQueue.bolusInQueue()`
  (`LoopPlugin.kt:689-691`), and `bolusInQueue()` is true while a BOLUS or SMB command is running or waiting. An SMB
  is refused by the queue too. So no temp basal and no SMB can come from a COB value seen between the confirm and the
  bolus end, whatever that value is.
- **When the eCarbs start before the bolus ends.**
  - Cake and pizza: the delay is 60 min plus the eating time. The stock view model clamps the eating time to
    -60…+60 (`updateCarbTime`), and Calm home's sheet uses that same function. So the eCarbs start between the confirm
    (eating time -60) and +120 min, never in the past.
  - QuickWizard: its eCarbs time is set by the user and may be 0.
  - In both cases the eCarbs may start before the bolus ends. Build 1614 had their first part in COB during the
    bolus. Now they arrive at the bolus end, with the confirm-time timestamp. The calculation then recomputes from
    that timestamp, as it already did for the meal carbs. A loop run during the bolus could not have enacted either way.
- **Reviewer probe P2** (manual wizard, eating time -60, pizza, so an eCarbs delay of 0): no row exists before the
  pump answers. After the answer, 7 minutes later, the rows are 80 g at -60 min and 35 g at the confirm time. There
  is one `EXTENDED_CARBS` line `[Timestamp(confirm), Gram 35, Hour 3]`, without a Minute value, as `deliverECarbs`
  writes it for a delay of 0. Probe P3, the same meal with a failed bolus, stores nothing.
- **The race window.** There is one: the command has completed (`performing = null`), and `storeCarbs()` has not yet
  written. This window is unchanged and already applied to the meal carbs in build 1614. A loop decision taken in
  that window has the bolus in IOB and the meal not in COB, so it asks for less insulin, not more. With the eCarbs
  in the future (cake, pizza) the window makes no difference at all.
- **Loop timing.** Not changed. `PostCalculationRunner.invokeLoop` runs the loop at most once per new BG, and only
  when that BG has not been used yet. A carbs insert starts a recalculation, but it adds no loop run. Build 1614's
  insert at the confirm could replace a running calculation chain during the bolus. That chain could not enact
  anyway.

## 4. Focus (3): every failure path

| Path | Build 1614 | This branch | How checked |
|---|---|---|---|
| Pump answers failure (pod error, no link, timeout) | eCarbs stored, carbs not | neither | `KusiECarbsWithBolusTest` failed bolus, FIXED fail; probe P3 |
| Refused by the running mode at the confirm (`executeBolus`, insulin > 0) | eCarbs stored, and their user entry line written | neither; no user entry line at all | `KusiECarbsWithBolusTest`; `MasterActionExecutorImplTest.confirm_wizardWithECarbs_bolusRefused_noECarbs` |
| Refused by the queue's running-mode gate (mode changed between the executor and the queue; DST suspend, disconnected pump, pump suspended, super bolus) | eCarbs stored | neither | probe P4 |
| Another bolus is being delivered (`executingNowError`) | eCarbs stored | neither | probe P5 |
| An SMB is being delivered (`smb_being_delivered`, cancelled) | eCarbs stored | neither | code: early return at `CommandQueueImplementation.kt:699`, before the store. The prepare already refuses while an SMB runs, and the pause refuses new SMBs, so this is a backstop |
| SMB pause ran out, or role lowered, at the confirm | nothing stored (returns before) | unchanged | code: `confirm()` returns before both paths |
| Replaced by a newer bolus (`removeAll(type, success = false)`) | eCarbs stored | neither | `KusiECarbsWithBolusTest` replaced |
| Dropped (settings import, pump not configured: `cancelAll`) | eCarbs stored | neither | `KusiECarbsWithBolusTest` dropped; `CommandQueueImplementationTest` |
| Stopped by the user, DASH answers success with the part given | both stored | both stored (carbs, then eCarbs) | `KusiECarbsWithBolusTest` stopped part-way |
| DASH "bolus delivery status uncertain" (answer success = false, but the pod may have given the bolus; the PumpSync record exists from the command send) | eCarbs stored, carbs not | neither | code: `OmnipodDashPumpPlugin.deliverTreatment` maps the error to `success(bolusCanceled)`. See P8U1-2 |
| App killed during the bolus | eCarbs stored, carbs lost | both lost (in memory only) | code. See P8U1-2 |
| A database error while storing | the eCarbs had their own carbs-only entry: a failed insert raised the delivery-error alarm | the carbs, then the eCarbs, inside the existing try/catch: a failed insert gives the "carbs not saved after bolus" notification (`CARBS_STORE_FAILED`), and a failed carbs insert also skips the eCarbs | code |

In every row the eCarbs now follow the carbs of the same meal. Where they differ from build 1614 the database holds
fewer future carbs, so the loop doses less, never more.

## 5. Focus (4): constraint to 0

- **Wizard.** `correctedInsulin = applyBolusConstraints(p.insulin + correctionU)`, and `eCarbsWithBolus` passes the
  eCarbs to the bolus only when that is above 0. At 0 the meal carbs go through the queue's carbs-only path, and
  `deliverECarbs` stores the eCarbs at once, as before.
- **FIXED.** Without insulin, the carbs go through `deliverECarbs` and the eCarbs through `deliverECarbs` after it,
  as before.
- **Evidence.** `KusiECarbsWithBolusTest` "no insulin after the constraints", the CARBS-mode QuickWizard test, and
  the two carbs-only cases in `MasterActionExecutorImplTest`. Reviewer probe P7: a watch correction of -2 U on a
  2 U wizard stores both rows at once and queues nothing for the pump.
- **The queue's second constraint pass.** The queue applies the bolus constraints again. If that pass cut a
  positive dose to 0 (only possible if the limit changed between the confirm and the queue), DASH refuses a 0 U
  bolus. Then neither row is stored, as for the carbs in build 1614.

## 6. Focus (5) and (6): one user entry line, Nightscout

- **(5)**
  - With insulin, `executeBolus` writes the bolus line and then one `EXTENDED_CARBS` (or `CARBS` for a duration of 0)
    line from `eCarbsUelValues`. That is the same list `deliverECarbs` writes.
  - Without insulin, only `deliverECarbs` writes it. The two cases exclude each other
    (`eCarbs != null && eCarbsWithBolus == null`).
  - Tests check `times(1)` for the success path and `never()` for a refusal at the confirm.
  - Like the bolus line, the eCarbs line is written when the bolus is queued. A bolus that later fails on the pump
    therefore keeps both lines and has no rows (P8U1-4, information).
- **(6)**
  - No timestamp moves (focus 1), and the rows are unchanged. So the R8 analysis (`DOSING_REVIEW_R8_ns_carbs.md`)
    still holds: same labels, same deterministic identifiers, the bolus and carbs documents never collide, and with
    import off the master's database is unaffected.
  - One detail changes, and only inside R8-3, the accepted case of two carbs rows in one millisecond. That needs an
    eCarbs delay equal to the eating time, which only a QuickWizard with both set to the same value can give; cake and
    pizza are 60 minutes apart. Nightscout keeps the document posted last. Before, that was the meal carbs (inserted
    after the bolus). Now it is the eCarbs (inserted right after the carbs). It is still Nightscout only and still
    one document (P8U1-3).
  - The eCarbs now reach Nightscout and the followers a few minutes later, at the bolus end. That is display only.

## 7. Focus (7): every entry path

| Path | Route | Result |
|---|---|---|
| Phone wizard | `deliverManualWizard` → `prepareManualWizard` → `commitManualWizard` → `confirm` (WIZARD, no entry, `p.eCarbsGrams > 0`) | eCarbs with the bolus; at once without insulin |
| Calm home's insulin sheet | `InsulinFlowDeps` → the stock `WizardDialogViewModel` (`wizardInputs`, `SheetBLive` with `eCarbsDelayMinutes = type delay + carbTime`) → same `confirm` | same as the phone wizard; probe P2 is this mapping at eating time -60 |
| Phone QuickWizard, WIZARD mode | `prepareQuickWizard` → `confirm` (entry, `useEcarbs`, delay `entry.time()`) | eCarbs with the bolus |
| Phone and watch QuickWizard, CARBS mode | FIXED batch, insulin 0 | both at once, unchanged (test) |
| Watch wizard | `DataHandlerMobile.handleWizardPreCheck` → `wizardExecutor.prepare` (meal type split, delay + carbTime) → `confirm` | as the phone wizard |
| Watch eCarbs screen (`ECarbActivity`) | FIXED batch, insulin 0, the carbs themselves extended, `eCarbsGrams` 0 | unchanged: no `ECarbs` object is ever built |
| Client wizard and client batch (`ClientControlReceiver`, `BatchActionMapping`) | the same `prepareWizard` / `prepareBatch` and `confirm` on the master | as the phone; a client batch with insulin and eCarbs takes the FIXED path with the eCarbs on the bolus |
| Record only (FIXED batch) | kusi deviation: `deliverECarbs` at once | unchanged (test) |
| Record only (phone wizard, `BolusWizard.executeNormal(forcedRecordOnly = true)`) | own direct inserts | unchanged; file not touched |
| Advisor ("correct now, eat later") | `executeBolusAdvisor`, returns before any eCarbs code | unchanged |
| `KusiConfirmDetails`, `KusiWearConfirm`, the master's confirmation lines | built at prepare from `PendingBolus` / `buildFixedLines` | unchanged: no prepare code is in the diff |

## 8. Focus (8): the R10 calm-wizard checks that concern the eCarbs line

R10 checked three things for the eCarbs:

- The sheet sends eCarbs from the same formula as the stock dialog (`SheetBLive.withOwnECarbs`, stock
  `wizardInputs`).
- The confirmation lists the master's eCarbs line.
- R10-5: the sheet counts a result as current only when its eCarbs, delay and duration match the grams and type on
  screen.

All three live before `confirm()`, in `:kusi:calmhome` and the prepare. This branch touches neither. What happens
after the tap is now safer: the eCarbs line on the confirm screen ends up in the database only if the bolus is
given. `InsulinFlowHookTest` (29, incl. `hooks_watchWizardWithECarbs` and `legacy_watchWizardWithECarbs`) passes. The
author ran `:kusi:calmhome:testDebugUnitTest` with 1013 tests and no failures.

## 9. Edge cases

- **DST.** Every time is epoch milliseconds plus minutes, read at the confirm. No wall-clock arithmetic is involved.
  A DST loop suspension refuses the bolus at a gate, and now leaves no orphan eCarbs.
- **Missing data.** Without eCarbs (bread, a QuickWizard without eCarbs, insulin-only entries, SMB, automation,
  SMS, the fill bolus) `eCarbs` stays null and the queue's `hasCarbs` is exactly build 1614's. `CommandQueueImplementation`
  is the only production `CommandQueue`. The pump drivers never see the field, because the queue clears it before the
  command is queued. DASH's `require(carbs == 0.0)` is unaffected.
- **Pod and CGM gaps.** The change makes no new readings and no new pump commands. With no pod link the bolus
  fails, and now no eCarbs remain.
- **Extremes.** The amounts are clamped at prepare as before. A meal of eCarbs only (carbs now 0, insulin > 0)
  stores just the eCarbs row after success; `storeCarbs` skips the carbs, and `createCarbs()` is never called on 0.

## Findings

- **P8U1-1, process, fixed by the reviewer: the build worktree was left with build 1614's code.**
  - The build report said the working tree was clean after the fail-without run. It was not.
    `MasterActionExecutorImpl.kt` and `CommandQueueImplementation.kt` in the build worktree were build 1614's
    versions, uncommitted, from 02:14 on.
  - The commits were not affected. But a build from that worktree would have produced 1614's behaviour under this
    branch's name.
  - Both files were byte-identical to `kusi/4.0.0-r19`, so the reviewer restored them to the branch's committed
    version, with nothing lost, before the review commit.
  - **Rule for the next items:** after a fail-without run, `git status` must be clean before the report.
- **P8U1-2, information, accepted: uncertain delivery and app kill now drop the eCarbs with the carbs.**
  - On DASH a "bolus delivery status uncertain" answers `success = false`, although the pod may have given the bolus.
    The PumpSync record from the command send keeps it in IOB.
  - Build 1614 kept the eCarbs there, but not the meal carbs. Now neither stays. The same holds when the app is
    killed during a bolus.
  - Direction: fewer carbs in COB, so less loop insulin and no added hypo risk. A meal that is not entered again runs
    higher.
  - This is upstream's behaviour and the same rule as for the carbs. It also ends the double count of eCarbs when the
    user enters the meal again after the alarm, as AAPS asks.
  - **Docs (should, before the install):** add one sentence to the KUSI_CHANGES entry: after a failed or uncertain
    bolus alarm, enter the whole meal again, including its eCarbs part.
- **P8U1-3, nit, Nightscout only.** In R8-3's one-millisecond case, Nightscout now keeps the eCarbs document instead
  of the meal carbs (section 6). Nothing to change; the R8 note may name it.
- **P8U1-4, information.** The `EXTENDED_CARBS` user entry line is written when the bolus is queued, like the bolus
  line. So a bolus that fails on the pump leaves both lines and no rows. The user entry log records what was
  entered, not what was stored. This is the same as upstream.
- **P8U1-5, nit, guard the dead branch.** `BolusWizard.executeNormal`'s delivery branch (non-record
  `deliverWizardBolus`, then `deliverECarbs` separately) is unreachable today, but would bring the bug back if
  called. Upstream deletes it. Keeping it out of this commit keeps `checkDosingEquivalence` meaningful, which is fine.
  Suggestion: a one-line test or comment that pins `recordOnly()` as the only caller. Or take upstream's
  `executeRecordOnly` on the 4.0.1 rebase, as KUSI_PATCHES already says.
- **P8U1-6, nit.** In the FIXED path the eCarbs time is now read a few milliseconds earlier: before the bolus is
  handed over, not after. The same as upstream, no effect.
- **P8U1-7, should (tests).** The committed tests use a fixed clock and the pizza delay of 60 min only. Three things
  are covered only by the reviewer's probes, and P2 to P5 fail on build 1614 code:
  - the confirm-time timestamp with a clock that moves (P1),
  - an eCarbs delay of 0 from eating time -60 (P2, P3),
  - the queue-side refusals: the running-mode gate and a bolus already running (P4, P5).

  Adding them to `KusiECarbsWithBolusTest` would pin focus (1) and (2) against a later refactor that reads the time
  in `storeCarbs`. Not a blocker: the code reads the time once, at the confirm, by construction.

## Tests run by the reviewer

All runs used `--offline`, in a separate detached checkout of `0f61bc6374`, through the locked Gradle wrapper.

| Run | Tests | Failed | Note |
|---|---|---|---|
| Branch tip: `KusiECarbsWithBolusTest`, `MasterActionExecutorImplTest`, `CommandQueueImplementationTest`, `InsulinFlowHookTest`, `DetailedBolusInfoCopyTest`, reviewer probes | 11 + 110 + 91 + 29 + 4 + 6 | 0 | |
| Same tests with build 1614's executor and queue (the branch's `DetailedBolusInfo.kt`, so the tests compile) | 247 | 17 | the author's 13 exactly (`KusiECarbsWithBolusTest` 8, `MasterActionExecutorImplTest` 3, `CommandQueueImplementationTest` 2), plus probes P2, P3, P4, P5. P1 and P7 pass on 1614 too: the final rows and the 0 U path are unchanged |
| Branch tip: `:implementation:testAndroidHostTest` (full) | 1565 | 0 | 1559 committed tests plus the 6 probes |
| Branch tip: `:plugins:sync:testAndroidHostTest` client control (`ClientControlRoundTripTest`, `BatchActionMappingTest`) | 32 + 27 | 0 | |
| `:kusi:whatif:checkDosingEquivalence --rerun` | | PASS | the same dosing code as `2d30cc1ece`, `02d8383`, `0306a1cbd4` (comment lines only in `KusiHistoryKeys.kt`, `KusiObjectives.kt`), `524aae4c08`, `72d272955f`, `fe82967bf6`, `7cd8115633`, `4e17ce2e27`, `a54cef5e08` |

**Equivalence explained.**

- `checkDosingEquivalence` fingerprints the files in `kusi/whatif/dosing-paths.txt`: the algorithm, its input
  code, the constraints and the keys. None of them differs from build 1614. So it reports the same dosing code as
  every listed installed build. That is the expected result.
- It says nothing about this change, which is in the bolus delivery path (`implementation/`,
  `core/interfaces/.../pump`). Upstream's full commit would have changed the fingerprint through `BolusWizard.kt`,
  which the port leaves alone.
- The change's own evidence is the tests above: the same rows after success, no rows after a failure.
- **Replay / What-If:** not applicable, as the author says. Milestone 1 replays recorded loop inputs and cannot take a
  carbs row out. For the same carbs rows the algorithm computes the same dose.

## Verdict

**SHIP, no veto**, as its own `DOSING:` change, after the owner's go:

- install it alone, at a quiet moment (BG flowing, no bolus running), as the usual matched phone and watch pair;
- add the one-sentence KUSI_CHANGES note of P8U1-2 before the install;
- consider P8U1-7's tests;
- after the install, one meal with the pizza or cake type: check that after the bolus the history shows the carbs
  row and the eCarbs row at the times the confirm screen named, and one `EXTENDED_CARBS` line in the user entry log.
