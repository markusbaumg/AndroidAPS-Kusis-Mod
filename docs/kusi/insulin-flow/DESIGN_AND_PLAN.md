# Calm home insulin flow: design and build record

How Calm home gives insulin: the design, why it looks the way it does, every rule behind it, and how it was built and
checked. Calm home itself is described in [`../calm-home/DESIGN_AND_PLAN.md`](../calm-home/DESIGN_AND_PLAN.md); this
record covers only the Insulin button's flow.

Status: **built, reviewed and verified off-device** on branch `kusi/4.0.0-insulin-flow` (30 Nov 2026), merged in
build 1611 (r16). The dosing review is done
([`DOSING_REVIEW_R8_insulin_flow.md`](../../../DOSING_REVIEW_R8_insulin_flow.md): ship for the pair build, no veto) and
the build panel passed its gate (§15). Insulin is dosed from this code, so it goes onto the phone only after **the
owner's go**, at a quiet moment, with phone and watch installed as a matched pair. Every picture in this
record is a render of the real Compose code with synthetic data (profile "Generic ABC"); none comes from a phone or an
emulator.

**Owner change (30 Nov 2026):** "do not lock the insulin button when you're low. I don't want this
restraint." Since then a LOW, an URGENT LOW, a stale low and a low fingerstick **warn and never lock**: a red line on
the sheet and on the confirm, and the dose goes through the same prepare, confirm and hold. It is the same rule and
wording as Calm home 1610 (`InsulinAvailability`, commit `3bd8c493b1` on `kusi/4.0.0-calm-polish`). Every other lock
stays (§6.8). The review round that followed is §14.

> The panel that helped choose the design: **simulated personas (AI), not real people; not a clinical or usability study.**
> Its scores are a structured design critique, not evidence.

<img src="../img/phone-insulin-flow.webp" width="100%"
     alt="Four phone screens of the insulin flow: the Insulin sheet with 45 g typed and AAPS suggesting 4.00 U, the confirm with AAPS's own lines, the hold button half filled, and the Sent sheet">

## Contents

1. [The brief](#1-the-brief)
2. [Where everything is](#2-where-everything-is)
3. [What was wrong with the stock flow](#3-what-was-wrong-with-the-stock-flow)
4. [How the design was chosen](#4-how-the-design-was-chosen)
5. [The approved design](#5-the-approved-design)
6. [Every state and rule](#6-every-state-and-rule)
7. [The owner's decisions (30 Nov)](#7-the-owners-decisions-30-nov)
8. [Safety lines and how each is kept](#8-safety-lines-and-how-each-is-kept)
9. [Hooks: what changed in which file](#9-hooks-what-changed-in-which-file)
10. [What stays stock](#10-what-stays-stock)
11. [Tests](#11-tests)
12. [Renders and the review against the mocks](#12-renders-and-the-review-against-the-mocks)
13. [Open points for the owner](#13-open-points-for-the-owner)
14. [Review round 2 (30 Nov 2026): the owner's low change and the review findings](#14-review-round-2-30-nov-2026-the-owners-low-change-and-the-review-findings)
15. [Build panel and dosing re-check (30 Nov 2026)](#15-build-panel-and-dosing-re-check-30-nov-2026)
16. [Build 1611: panel polish (30 Nov 2026)](#16-build-1611-panel-polish-30-nov-2026)

## 1. The brief

The owner asked for a better Insulin dialog: the Insulin menu that Calm home opened by default, and the stock AAPS 4
dialogs behind it, from the tap on Insulin to "sent". The brief covered both readings. The bar was the watch: the
watch bolus flow already asks with few taps, shows what a dose will do, and lets the phone decide.

The constraints were the ones every kusi change has, plus the ones that come with dosing:

- a new **front** on the existing AAPS paths only (the stock calculator, the stock prepare and commit, the stock
  limits, the stock protection, the pump queue), as the watch bolus flow and the widget quick bolus already are;
- no new dosing math, no new limit, no auto-bolus, nothing pre-filled, nothing hidden that changes the dose;
- additive code in `kusi/`, thin marked hooks in core files only where the front cannot read what it needs.

## 2. Where everything is

| What | Where |
|---|---|
| This design record | `docs/kusi/insulin-flow/DESIGN_AND_PLAN.md` |
| The owner's page: every screen and every UI/UX change (before, after, why), taps, accessibility | [`../calm-home/insulin-flow/README.md`](../calm-home/insulin-flow/README.md) |
| All renders (5 sets, 190 frames) with one line per frame, and contact sheets | [`renders/INDEX.md`](renders/INDEX.md) |
| README showcase section, ready to paste | [`README_SECTION.md`](README_SECTION.md) |
| Showcase images (phone-framed renders) | `docs/kusi/img/phone-insulin-{flow,guards,entry}.webp`, made by [`../showcase/tools/d_insulin.py`](../showcase/tools/d_insulin.py) |
| Core hooks, file by file | [`KUSI_PATCHES.md`](../../../KUSI_PATCHES.md), track insulin-flow (steps 1 to 5) |
| The dosing review (scope, hooks, paths, what was attacked, findings, tests, residual risks, verdict) | [`DOSING_REVIEW_R8_insulin_flow.md`](../../../DOSING_REVIEW_R8_insulin_flow.md) |
| Short summary of all kusi changes | [`KUSI_CHANGES.md`](../../../KUSI_CHANGES.md), "Phone: Calm home insulin flow" |
| Code | `kusi/calmhome/src/main/kotlin/app/aaps/kusi/calmhome/{model,ui}/insulin/`, `host/InsulinFlowDeps.kt`, `res/values{,-de}/strings_calm_insulin.xml`; the shared warnings in `kusi/confirmcore` |

The design sources (research brief, three design directions with their safety checks, the panel, the final spec with
the mocks `f01`–`f15`, and the engineering plan) were made during the design work and are not in the repository. This
record summarises them; section numbers such as "FINAL_SPEC §3.2" in code comments point there.

## 3. What was wrong with the stock flow

The research walked the flow from the tap on Insulin to "sent" (Calm home's menu, then the stock Bolus wizard or the
stock Insulin dialog) and found these problems, grouped:

**Order and duplication.** The facts that matter for a dose (active insulin, active carbs, the last bolus) were on
Calm home's menu, then moved or vanished in the dialog; the last bolus, the anti-stacking fact, was on no dosing
screen. The wizard put the answer above its questions and the glucose it depends on at the bottom. Names changed on
the way ("Calculator" became "Bolus wizard", "Any amount" became "Insulin"), and the same amount appeared three times
with no sentence saying what it was for.

**Words.** "TT", "COB", "eCarbs", "Missing 4 g", "Use percentage", "Bolus constraint applied: X U to Y U"; five
icon-only switches; a German typo and two names for the same dialog.

**Defaults that surprise.** With AutoISF and SMB every minute, the honest answer to "do I need insulin now?" is
usually "no", but the wizard said it as an orange "Missing 4 g" with a disabled OK. Which ISF the calculator used was
only named inside a collapsed breakdown. An active temporary target was counted silently. The bolus advisor asked in
a second dialog with a long paragraph, and its "Yes" quietly dropped the carbs. Max carbs capped quick-add silently;
the pen dose was capped at max bolus in the field although AAPS records it uncapped.

**Hidden or off-screen.** Collapsed rows kept live ± buttons (a stray tap changed the dose by 5 %). At 384 dp,
German, font 1,3, rows were cut.

**Safety framing.** Calm home's locks ran at the tap only: in an open dialog, a low, an old reading or a late loop
changed nothing. Two thresholds for "old glucose" (9 and 12 minutes) in one flow. The confirm could be passed by a
quick second tap, and "OK" was the same word for 0,5 U and 6 U, for the pod and for a pen.

## 4. How the design was chosen

1. **Research** (above), with the watch bolus flow as the model and the hard constraints from the code: the dosing
   path that must stay (`WizardExecutor`, `BatchExecutor`, `MasterActionExecutorImpl`, `ConstraintsChecker`,
   `CommandQueue`).
2. **Three directions**, each a full set of mocks with its own safety check: **meal-first** (the calculator is the
   entry), **one-screen** (pump, pen and amount on one screen) and **watch-family** (the watch's ask-then-confirm on
   the phone).
3. **A panel of six personas**, simulated personas (AI), not real people; not a clinical or usability study: an AutoISF power user, a 72-year-old reading German at font 1,3, a newly
   diagnosed teen, a red-green colour-blind engineer, a partner giving insulin to a child at 3 a.m., and a diabetes
   nurse. Each walked five tasks (meal 45 g, correction at 11,8, pen dose 4 U, a bolus while low, a meal with
   20-minute-old glucose) and scored speed, confidence, calm and error-proofness.

   | | meal-first | one-screen | watch-family |
   |---|---|---|---|
   | Mean of the four scores (1–10) | **7,6** | 6,1 | 7,5 |
   | Meal 45 g, taps from Calm home (today 7) | **5** | 7 | 6 |

4. **The winner, meal-first, narrowly**, on the condition that watch-family's best pieces were grafted in: a real
   correction path at 0 g, the Sent sheet, the watch's warning chips, quick amounts off in every "check first" state,
   the pen words and the calculator's source line. From one-screen came the confirm words ("Give this from the pod?",
   "Hold for about 1 second. A tap does nothing.") and the honest expiry line. Kept out, by the panel and all three
   safety checks: an "≈ after" glucose, an effect forecast on the confirm, pump and pen on one screen, add-chips next
   to the calculator's answer, and quick-wizard chips.
5. **The final spec** applied every must-change of the three safety checks and the panel's twelve critical issues,
   for example: the confirm's big number must be the dose AAPS parked, not a pre-cap value (C1); a pen dose must never
   be pumped (C2, C5); a correction at 0 g must not need token carbs (C3); a fingerstick typo must not dose during a
   hypo, and a low fingerstick must lock (C6; the owner replaced the lock with a red warning on 30 Nov, §6.3); a field must never clamp silently (C7); "was it sent?" must be answered
   (C11). Fifteen mocks (`f01`–`f15`) showed it in English and German at font 1,3, dark and light.
6. **The owner's decisions** on the four open questions (§7), then the build in two steps (§9) and this review round
   (§12).

## 5. The approved design

Tapping **Insulin** on Calm home opens the stock calculator itself, as one Calm sheet: **"Insulin · Nothing is given
yet"**. It asks one question, **"Carbs you eat"**, on Calm's own keypad, and answers it live with the stock
calculator's result. With nothing typed it answers "do I need insulin now?" in calculator words. Two quick amounts,
Own amount, Pen dose and Carbs only are one tap away. **Review** asks AAPS to prepare the dose, and **one confirm**
shows AAPS's own lines, the amount AAPS will really give, any limit in words, the watch's warning chips and how long
AAPS keeps the dose ready. Nothing is given until the button is **held for about 1 second** after a short lockout. A
**Sent** sheet says what happened, and Calm home's own delivery row takes over. Every lock stays, is shown in words
inside the sheet, is checked again live and at the end of the hold, and can only get stricter.

```
Calm home ──Insulin──▶ S1 Insulin sheet (= the calculator) ──Review──▶ S6 Confirm ──hold 1 s──▶ S8 Sent
   │ long press: stock calculator      │  ├─ counted line ─▶ S2 Why ─▶ S3 Adjust (rare inputs)
   │                                   │  ├─ 0,5 / 1,0 U ───────────────▶ S6 Confirm (fixed amount)
   │                                   │  ├─ Own amount ─▶ S4 ──Review──▶ S6 Confirm
   │                                   │  ├─ Pen dose ───▶ S5 ──Review──▶ S7 Pen confirm ──hold──▶ S8 Recorded
   │                                   │  └─ Carbs only ─▶ the stock carbs dialog
   │                                   └─ old glucose: S1-F fingerstick first
   ├─ low (LOW, URGENT LOW, stale low, low fingerstick): a red warning line on S1 and the confirm, never a lock
   └─ locked (pod, loop, bolus running …): S9 lock view in words ("Carbs eaten", "Record pen dose" where allowed)
```

| Screen | What it is |
|---|---|
| **S1** Insulin sheet | The calculator as the entry: header, the four-fact strip (glucose, active insulin, active carbs, last bolus), the question → answer card, the counted line (the calculator's own parts; the whole card opens Why), Calm's keypad, the quick row, Cancel and the primary button; in a low a red warning line under the header |
| **S1-F** Fingerstick first | Glucose 9 minutes or older, missing, frozen or flagged: "1 · Fingerstick" before "2 · Carbs you eat", the old value struck, a quiet "No meter? Calculate without glucose" row |
| **S2** Why | In place of the keypad: only `BolusWizard`'s own parts in words, the 24-h-average ISF named, Adjust and "Full AAPS calculator ›" |
| **S3** Adjust | The rare inputs (trend, active carbs, percentage, correction, eating now, carb type): the only place with ± buttons |
| **S4** Own amount | An empty field up to the max bolus, no calculator; the eating-soon target only when switched on |
| **S5** Pen dose | Record only by construction: dashed edge, hatched band "The pod gives nothing", crossed drop, outlined button; How much / Which insulin / When |
| **S6** Confirm | "Give this from the pod?": AAPS's offer as the big number, the purpose, AAPS's lines verbatim, warning chips, the limit card, the glucose source, the strip, "AAPS keeps this check ready 1:54 · SMBs wait until you decide", the hold, "Cancel · nothing is given" |
| **S7** Pen confirm | "Record this pen dose?": AAPS's record lines, no countdown, "Hold to record"; above max bolus an amber card and a second hold |
| **S8** Sent | "Sent 14:32 · AAPS gives 4.00 U from the pod …", closes by itself after 3 s |
| **S9** Lock view | Every lock in words, live: "Insulin is locked · Suspended", what happened to the typed carbs, "Carbs eaten" (the stock carbs dialog), "Record pen dose" where a pen record is still allowed. When the lock clears while it is open: "This has ended. Nothing was given." and "Back to the calculator". Never for a low |

<img src="../img/phone-insulin-guards.webp" width="100%"
     alt="Four guard screens: a red low warning after glucose went low while the sheet was open with 45 g typed, fingerstick first with old glucose, the confirm with AAPS's limit cut from 6,25 to 6,00 U, and a pen dose above the max bolus with a second hold">

## 6. Every state and rule

### 6.1 S1: the answer and the primary button

Every number is `BolusWizard`'s own result through the stock `WizardDialogViewModel`; the sheet computes nothing.

| State | Answer card | Counted line | Primary button |
|---|---|---|---|
| 0 g, calculator total ≤ 0 | "Without carbs · **0 U** · no insulin now" | "Active insulin 1,25 U is more than glucose 7,4 asks for (0,76 U). It even covers about 5 g of carbs." Below the target (BolusWizard's glucose part is negative): "Glucose 3,6 is below your target: no insulin now. About 11 g of carbs bring you back to target." (§15, M3; both numbers are BolusWizard's own) | off, dashed, two lines: "No insulin needed now / without carbs"; no "want insulin anyway?" prompt |
| 0 g, total > 0 (11,8) | "Without carbs · **1,25 U** · correction" | "+2,52 glucose · −1,25 active" | "Review correction 1,25 U" (the same calculator path with carbs 0) |
| Carbs typed, total > 0 | "AAPS suggests · **4,00 U** · for 45 g" | the three largest parts, then the source (IC, ISF 24-h average), the percentage and what is not counted, "Why ⌄" | "Review 4,00 U" |
| Carbs typed, total ≤ 0 | "AAPS suggests · **0 U** · for 4 g" | "Your active insulin 1,25 U already covers the 4 g: no insulin now." | "Review 4 g, no insulin" (carbs only, through the calculator path) |
| Above max carbs | the typed value stays, amber | "50 g is more than AAPS takes at once (48 g)" | off with those words; never clamped |
| Old glucose | S1-F | | "Fingerstick first" |
| SMB being delivered, preparing, not ready | unchanged | | off with its reason ("Waiting for an SMB to finish …", "Checking with AAPS …") |
| The pod cannot give (forced record only) | "Not given: the pod cannot give insulin now. Nothing was sent." + "Record pen dose ›" | | hidden |

Chips (amber words, never colour alone) appear on S1 and again on the confirm ("Also counted: …") for every input that
changes the dose, measured against neutral values: percentage ≠ 100, a counted temporary target, a fingerstick or
edited glucose, no glucose, counted active carbs, counted trend, an extra correction, a carb time, a carb type, a
profile that is not the active one.

### 6.2 Keypad and fields

The system keyboard never opens. The field shows exactly what goes in: a key is accepted or refused, a value is never
clamped, and the front calls the stock view model only with accepted values (`KeypadRules`).

| Field | Accepts | Refuses, in words |
|---|---|---|
| Carbs | whole grams, up to 3 digits | above max carbs (Review off, the value stays) |
| Own amount | one ",", decimals up to the pod step's precision, 2 integer digits; after a leading 0 only "," ("05" never becomes 5) | above max bolus, struck, Review off |
| Pen dose | one ",", 2 decimals, 2 integer digits | above the AAPS hard limit (17 U adult) refused; between max bolus and the hard limit allowed with the amber line (Q3) |
| Fingerstick mmol/L | one ",", one decimal, 2 integer digits | outside the stock range (up to 30,0) |
| Fingerstick mg/dL | whole numbers, 3 digits, no leading 0 | outside the stock range (up to 500) |

### 6.3 Fingerstick

- Empty on open; never pre-filled from the old reading or an older fingerstick.
- The field stays open while it is typed: S1-F, its focus and the "," key stay until the user taps Carbs or "Use 8,4
  mmol/L"; only then the value goes to the calculator, once. Review is on only when the calculator holds exactly the
  typed value (`fingerstickInCalculator`), so "8,4" can never become 8,0 and 4 g of carbs (§14, F1).
- **Below the LOW line (3,9 mmol/L, 70 mg/dL) a red warning** "Fingerstick is low: 3,4. Treat the low first. The
  calculator counts it, fixed amounts do not." on S1 and on the confirm. It no longer locks (owner, 30 Nov).
- More than 5,0 mmol/L from the last sensor value, or above 20,0: "25 is far from the last sensor value 7,4 (17 min).
  Is the comma right?" with "Yes, 25 is right"; Review stays off until it is tapped.
- The confirm says where the glucose came from: "Calculated with your fingerstick 8,0 mmol/L" or "Calculated without
  glucose".

### 6.4 Quick amounts (Q2)

Two pills, 0,5 and 1,0 U (IE in German), in one quick row of five: [0,5][1,0][Own amount][Pen dose][Carbs only].
A pill never gives on a tap: it prepares the same fixed-amount batch as the stock insulin dialog (floored to the pod
step, capped by AAPS) and opens the same confirm with the same hold. First match wins, and every "off" has words
(`QuickAmountRules`). Since build 1611 (§16) they sit in one cell in the place of the two pills: "Quick amounts off"
and the reason in two or three words; TalkBack reads the sentence below in full:

| Off when | Words |
|---|---|
| a "check first" state (loop late, pod not reached, client, paused …) | the state's own sentence |
| glucose 9 minutes or older, or none | "no fresh glucose" |
| the trend is unknown | "glucose trend unknown" |
| glucose falls fast (≤ −10 mg/dL per 5 min, the watch's FALLING FAST) | "glucose is falling fast" |
| the pod cannot give | "the pod cannot give insulin now" |
| carbs are typed | "carbs are typed, Review counts them" |
| the calculator is not ready, an SMB is being delivered, a request is running | as on the primary button |

A pill above max bolus is off with words. The pills are hidden where the insulin dialog is not allowed, when viewing
only, and in every lock (the lock view shows instead). **A low is no lock:** the pills stay offered, and a pill in a
low opens the confirm with the red line "This amount does not count it" (a fixed amount ignores glucose), the same
lockout and the same hold; when the sheet opens in a low the quick row comes before the keypad, so the pills are on
screen without scrolling (build 1611, §16; the place stays while the sheet is open, §16.1). The pills on Own amount
(S4) were removed.

### 6.5 The confirm and the hold (Q4)

- **One confirm.** The bolus advisor is folded in: at glucose above 10 with carbs, "Eat now" / "Give now, eat later",
  nothing preselected, the hold off ("Pick one first") until one is picked.
- **The big number is AAPS's offer** (`Prepared.offeredInsulin`), equal to AAPS's BOLUS line; if they ever differ the
  confirm refuses ("lines differ") instead of showing a number AAPS will not give.
- **The frame follows the action:** a pump request that comes back record-only, or a pen request that comes back as
  a pump bolus, is refused and discarded (`ConfirmFrame`).
- **A limit in words:** when AAPS cut the dose, an amber card "Limit · AAPS cut 6,25 U to 6,00 U: your max bolus.
  Glucose may stay higher than the calculator aims for." next to AAPS's own WARNING line and the LIMITED chip. It
  names the max bolus only when the offer is the max bolus floored to the pump step; any other cut (IOB, TDD, the
  hard limit) reads "your limits" (`ConfirmFrame.cutToMaxBolus`).
- **A low in words:** in a LOW, URGENT LOW, stale low or with a low fingerstick the confirm repeats the red line, with
  what the parked amount does with it, decided only by the glucose that went into the prepare
  (`FlowLowWarning.confirmBody`, §15): "The calculator counted it" when that glucose was itself below the LOW line;
  "Calculated with 7,4 from before this low: cancel and review again to count it" when the low came after the
  prepare; "This amount does not count it" for a fixed amount, the advisor's "Give now, eat later" and a calculator
  without glucose. On S1 the line says "The calculator counts it, fixed amounts do not", or "The calculator runs
  without glucose: no amount here counts it" after "No meter?". Pen and carbs-only confirms show none (nothing is
  given).
- **Warning chips** from the watch's builder (`kusi/confirmcore`, unchanged): RECENT BOLUS, FALLING / FALLING FAST,
  NEAR MAX, LIMITED, OLD DATA, LOW. Display only; they never block. On a pen dose above max bolus the NEAR MAX chip
  gives way to the amber card, which says more; LOW gives way to the red line when it shows.
- **Every line seen:** where the middle must scroll (German at font 1,3 on 745 dp), the hold stays off ("Scroll to
  AAPS's last line first") until AAPS's last line has been on screen.
- **The hold:** an 800 ms lockout after the confirm appears (the button is dimmed and says why), then about 1 s of
  holding with one finger inside the button while a darker sweep and a bottom bar fill. A tap does nothing; lifting
  early, a second finger, sliding out or a touch through another window cancels ("let go = nothing is given"). After a
  completed hold it never re-arms. TalkBack gets one custom action, only after the lockout, and each use counts as one
  hold.
- **Expiry:** AAPS keeps the prepared dose for 2 minutes and pauses SMBs meanwhile; the confirm counts it down
  ("AAPS keeps this check ready 1:54 · SMBs wait until you decide"). Pen and carbs-only confirms show no countdown (a
  record pauses no SMB) and expire at the same time.
- **Every exit discards at once:** Cancel, Back, a tap on the dimmed home, the expiry, a lock, an urgent alarm, the
  screen off, viewing only, closing. One prepared id at a time; a late prepare is discarded when it arrives.

### 6.6 Checked again at the end of the hold

When the hold completes, the flow reads a fresh snapshot from AAPS (the widget's read-only `readSnapshot`) and checks
every block the widget knows, not only the first (`HoldEndCheck`), except LOW: a low warns, it never refuses (owner,
30 Nov; `WidgetLogic.bolusBlock` is unchanged, the flow skips `Block.LOW`). It can only refuse: a lock or a "check
first" state that appeared, glucose that became old (for a dose that used it), a bolus that was given meanwhile, and
for a quick amount an unknown trend or a fast fall. A failed snapshot refuses too; nothing is committed blind.

### 6.7 Pen dose (Q3)

Its own entry only, never a mode of the pump screen. Record only by construction (six cues that are not colour:
icon, dashed edge, hatched band with a crossed drop, outlined button, the verb "record", the title). Between max
bolus and the AAPS hard limit (`HardLimits.maxBolus()`, the value the safety plugin caps every bolus with; 17 U for
adults) S5 and S7 show "More than your max bolus (6.00 U). Check the amount: AAPS counts all of it as active insulin.",
and S7 needs a **second hold** after a new lockout. Above the hard limit it is refused in words and Review stays off.
The pen batch is built in Calm home, so the stock insulin dialog's clamp never cuts the amount; AAPS records it as
typed.

### 6.8 Locks, live

Every `InsulinRules` reason is shown in words inside the sheet and watched while it is open (`FlowHomeEvents`). A lock
that appears while the sheet is open (pod fault or suspended, loop off, a bolus running …) turns it into the lock view
and says what happened to the typed carbs ("Nothing was given; the 45 g you typed were not saved"). The lock view is
live: a lock that changes is shown in its new words, and "Record pen dose" follows the live lock; a lock that clears
says "This has ended. Nothing was given." with "Back to the calculator".

**A low is not a lock (owner, 30 Nov 2026).** A LOW, URGENT LOW or stale low that appears while the sheet is open
keeps the sheet and the typed carbs, and adds the red line; on the confirm it adds the red line too and the hold stays
as it was. The words are Calm home 1610's (`kusi_calm_insulin_low_title`, `_very_low_title`, `_last_low_title`, with
the trend), followed by what the calculator does with the low. Kept exactly as before: the loop, pump, closed-loop,
stale-data, running-bolus and "AAPS dialogs only" locks, the pills off while glucose falls fast, the safety plugin and
constraints, the fingerprint and the hard limits.

## 7. The owner's decisions (30 Nov)

| | Question | Decision | Built as |
|---|---|---|---|
| Q1 | "U" or "IE" in German? | "IE" is fine | The flow uses AAPS's own `format_insulin_units` and `insulin_unit_shortname` ("IE" in German, "U" in English); AAPS's strings are not overridden |
| Q2 | Quick amounts on the sheet? | Yes | Two pills, 0,5 and 1,0, two compact rows, off with words as in §6.4; same confirm and hold |
| Q3 | Pen dose above max bolus? | Left to the design team | Allowed up to the AAPS hard limit with the amber line and a second hold; refused above. Kusi side only |
| Q4 | Hold timing? | Left to the design team | As drawn: 0,8 s lockout, about 1 s hold, a tap does nothing, never re-arms, every exit discards |

The owner also asked for a page of all UI/UX improvements (the owner's page, §2) and for this flow to be documented
like the watch (this record, the renders and the README section).

## 8. Safety lines and how each is kept

| Line | How | Tests |
|---|---|---|
| Existing AAPS paths only | Calculator: the stock view model's prepare / commit / discard (hook H8) → `WizardExecutor` → `MasterActionExecutorImpl.prepareWizard`. Quick, own, pen: `BatchExecutor.prepare/commit` with the stock insulin dialog's source and label | `InsulinFlowHookTest` (`:implementation`), `InsulinFlowControllerTest` |
| No new dosing math, no auto-bolus | Amounts are the view model's or AAPS's; nothing is prepared without Review, nothing committed without a completed hold | `InsulinFlowControllerTest`, `InsulinFlowUiTest` |
| Same limits | Max bolus, max carbs and the hard limit are read, never set; refused in words, never clamped silently | `KeypadRulesTest`, `PenAmountRuleTest`, `InsulinFlowUiTest` |
| Nothing pre-filled | S1 at 0 g, S4 and S5 empty; the answer is never put into a field | `InsulinFlowControllerTest`, `InsulinFlowUiTest` |
| Eating-soon target only when picked | Only on S4, off by default | `CalmBatchActionsTest`, `InsulinFlowControllerTest` |
| A record never becomes a pump bolus, a pump request never ends in "Hold to record" | Pen batches record-only by construction; the frame follows `Prepared.recordOnly` | `ConfirmFrameTest`, `InsulinFlowControllerTest` |
| Big number = BOLUS line = the dose AAPS parked | `ConfirmFrame.linesAgree`, else refused | `ConfirmFrameTest`, `InsulinFlowHookTest` |
| Locks at the tap, live, at the end of the hold; only stricter | `InsulinRules` + `PenLocks` live, `HoldEndCheck` on a fresh snapshot | `HoldEndCheckTest`, `PenLocksTest`, `FlowHomeEventsTest`, `InsulinFlowUiTest` |
| Old glucose never used | 9-minute rule (`FlowGlucose`), fingerstick first, checked again at the end of the hold | `FlowGlucoseTest`, `HoldEndCheckTest` |
| A fingerstick typo never doses | Out of range refused, far from the sensor asks; the calculator gets the value once, when the field is left, and Review needs calculator = field | `FingerstickRulesTest`, `InsulinFlowControllerTest` |
| A low warns, never locks (owner) | Same rule as Calm home 1610 (`InsulinAvailability`); `HoldEndCheck` and `FlowHomeEvents` skip LOW; every other lock stays | `InsulinAvailabilityTest`, `HoldEndCheckTest`, `FlowHomeEventsTest`, `QuickAmountRulesTest`, `InsulinFlowControllerTest`, `InsulinFlowUiTest` |
| An accidental tap cannot give | `HoldGesture`: lockout, fresh press, 1 s, cancels, never re-arms | `HoldGestureTest`, `InsulinFlowUiTest` |
| Every exit discards, exactly once | The controller owns one id | `InsulinFlowControllerTest`, `InsulinFlowUiTest` |
| The stock paths stay selectable | "Insulin opens" keeps menu, calculator and insulin dialog; a long press opens the stock calculator | `CalmActionsTest`, `CalmHomeKeysTest` |
| Same protection | The stock BOLUS protection before the sheet opens, and before "Record pen dose" in the lock view | `InsulinFlowUiTest` |

## 9. Hooks: what changed in which file

**Core (step 1), each marked `// KUSI: insulin flow`, display only.** No computed value, cap, parked dose, SMB pause,
confirmation line or delivery changes; the new fields are set from values AAPS had already computed, and nothing that
commits reads them. File-level detail and revert notes: [`KUSI_PATCHES.md`](../../../KUSI_PATCHES.md).

| | Where | What |
|---|---|---|
| H1 | `ActionProgress.Prepared` | 4 display fields, null by default: `offeredInsulin`, `requestedInsulin`, `offeredCarbs`, `recordOnly` |
| H2 | `MasterActionExecutor.PrepareResult.Preview` | the same 4 fields |
| H3 | `MasterActionExecutorImpl.prepareWizard` / `prepareBatch` | set them from existing locals |
| H4 | `RoleBranch.prepare` | copies them on a master |
| H5–H7 | `BolusPreview`, `ClientControlReceiver`, `ClientControlRoundTrip` | the same fields for a client phone; an older master sends none |
| H8 | `WizardDialogViewModel.deliverManualWizard` | split into `wizardInputs`, `prepareManualWizard`, `commitManualWizard`, `discardManualWizard` without a change, so the sheet sends exactly what the stock wizard sends |
| | `kusi/confirmcore` (new module) | the watch's confirm warnings and thresholds, moved unchanged, used by phone and watch (matched pair) |

**Calm home (steps 2 and 3), no core touch:** the pure rules in `model/insulin/`, the controller and screens in
`ui/insulin/`, the real backend in `host/InsulinFlowDeps.kt`, the strings; thin marked changes in `CalmActions`
("Insulin opens" = sheet by default), `CalmHomeKeys`, `CalmHome` (`CalmSheet.INSULIN_FLOW`), `CalmHomeScreen`
(`CalmCallbacks.insulinFlow`; the Insulin sheet may grow over row 1, §12), `CalmHomeHost`, `CalmHomePlugin`,
`CalmHomeState`; `WidgetLogic.bolusBlocks` in `:kusi:widgets` (all blocks, `bolusBlock` unchanged). No new setting
key: the prefs snapshot is unchanged.

## 10. What stays stock

- the calculator's math (`BolusWizard`, a fresh stock `WizardDialogViewModel` per open sheet), its ISF (24-h average);
- the prepare and commit (`WizardExecutor`, `BatchExecutor`, `MasterActionExecutorImpl`), the SMB pause, AAPS's
  lines, rounding, flooring and caps;
- every limit (`ConstraintsChecker`, `HardLimits`, max bolus, max carbs, the safety plugin);
- the protection (fingerprint or PIN for BOLUS) at the stock moment;
- the pump queue, delivery, Stop, the bolus progress and the reminders;
- the stock carbs dialog, calculator and insulin dialog, one tap or one setting away;
- the watch: phone and watch share the weardata contract and install as a pair.

Before the install, the dosing review walks the spec's checklist: every amount through the stock paths, the big number
equal to the BOLUS line, record-only frames, discards on every exit, the end-of-hold refusals, the fingerstick and
keypad refusals, and the renders below at both heights and fonts.

## 11. Tests

| Module | What | Result (30 Nov) |
|---|---|---|
| `:kusi:calmhome:testDebugUnitTest` | the pure rules (keypad, fingerstick, pen amount, quick amounts, batch actions, confirm frame, hold gesture, hold-end check, home events, flow model, pen locks, glucose age, chips), `InsulinFlowControllerTest` against a synthetic AAPS (45 tests, incl. the low warning and dosing through confirm + hold, "8,4" and "12,4" as typed, every non-low lock still locking, a new reading changing the answer unless the glucose was edited), `FlowLowWarningTest` (the red line says "counted" only when it is true), `InsulinFlowUiTest` (Robolectric: routing, protection, quick → confirm → hold, a tap does nothing, every exit discarding, the pen's second hold, TalkBack, "IE"/"U", the low warning on S1 and S6, the live lock view, German at font 1,3 in three palettes), `InsulinFlowRenderTest` (190 frames, each through the clip audit; S1's quick row and primary button checked fully on screen) | see §14 and §15 |
| `:implementation` | `InsulinFlowHookTest`: the real wizard and batch chain against goldens recorded before the hooks | step 1 |
| `:core:nssdk`, `:plugins:sync`, `:ui` | wire, client round trip, `WizardDialogViewModelTest` (the split mapping equals the old one for 576 states) | step 1 |
| `:kusi:confirmcore`, `:wear` | the moved warning builder and its thresholds | step 1 |
| `:app:testFullDebugUnitTest` | the full app suite with CI's known-failure list (Metro graph with the new constructor parameter) | run before each commit |

## 12. Renders and the review against the mocks

`InsulinFlowRenderTest` drives the real flow inside Calm home with a synthetic AAPS (`RenderInsulinBackend`, which
writes AAPS's lines with AAPS's own strings in the phone's language) and captures every screen and state in five
sets: English dark at 776 dp and font 1,0, German dark at 745 dp and at 776 dp with font 1,3, English light, and the
night palette. All 190 frames are in [`renders/`](renders/INDEX.md), with one contact sheet per set. Each frame passed Calm home's
clip audit (no text cut, ellipsized or wider than its box, no number split from its unit).

<img src="renders/contact_776_en_dark_f100.webp" width="100%"
     alt="Contact sheet of the 38 English dark frames: entry, meal, why, adjust, correction, the lockout, quick confirm, confirm, holding, released early, sent, limit, advisor, the low warning on the sheet and the confirm, the pod lock, fingerstick (old, far, low), own amount, pen dose and confirm, pen above max and its second hold, above the hard limit, carbs only, the dialogs-only states, the quick amounts off while falling fast, a low after the prepare, and a low without glucose on the sheet and the confirm">

The frames were compared with the approved mocks (`f01`–`f15`). Fixed in this round (display only, no rule changed
except the stricter-only fingerstick fix):

| # | Found | Fixed |
|---|---|---|
| 1 | **Fingerstick:** the first digit of a fingerstick from 10 mmol/L up (or 100 mg/dL up) is a low value on its own, and the sheet jumped to the LOW lock view on that keystroke: 12,4 or 25 could not be typed | The lock view opens only once a typed low is final (`FingerstickRules.lowIsFinal`); until then the value still counts as low and Review stays off. Unit test added. *Superseded in §14: a low fingerstick warns, and the field keeps every key until it is left* |
| 2 | The zero answer read "0.00 U"; the spec and `f01` say "0 U" | "0 U" for a zero answer; every other number stays AAPS's own two decimals |
| 3 | "No insulin needed now · / without carbs" broke after a dangling dot | Two lines, as drawn |
| 4 | The header's "Nothing is given yet" always sat under the title (22 dp) | On the title row when both fit, as drawn; under it otherwise (German, large fonts) |
| 5 | Line A of the counted card was all semibold and said "active insulin" (two lines) | Numbers semibold, words regular, "active" as in the spec: one line for a meal |
| 6 | The quick rows (owner decision Q2, after the mocks) pushed Pen dose and Carbs only off the screen at 776 dp | Compact cells (icon beside the label, 48 dp); no extra hint line while the pills are on (the confirm says "fixed amount, no calculator" before anything is given) |
| 7 | The sheet started below Calm home's row 1 (the capsule), 46 dp lower than the mocks | The Insulin sheet may grow over row 1 up to the status bar when its content needs the room, as `f01` and `f11` draw it; its height still comes from the content, and every other Calm sheet still starts below row 1 |
| 8 | The clip audit found "30 / g" and "45 / g" split across lines (advisor, German Sent) | Non-breaking spaces between every number and its g or h in the flow's strings |
| 9 | "Quick amounts off: quick amounts are without carbs: use Review" | "Quick amounts off: carbs are typed, Review counts them" |
| 10 | A pen dose of 8 U showed NEAR MAX next to the amber "More than your max bolus" card | The chip gives way to the card on a pen dose above max bolus |
| 11 | German at font 1,3: wide line spacing in the hold hint, the lines title and the expiry; "Was AAPS sendet · seine eigenen Zeilen" took two lines | Tighter line heights; "Was AAPS sendet · eigene Zeilen" |

The owner's page renders (`../calm-home/insulin-flow/renders/`) were regenerated with these fixes.

## 13. Open points for the owner

1. **German at font 1,3 on 745 dp (three-button navigation).** S1 at 0 g now fits: a compact mode from font 1,15
   (the counted line ends in "· Warum" on one card, a short glucose age in the strip, smaller quick cells, no cell
   icons on Own amount, Pen dose and Carbs only below 760 dp) keeps the quick row and the primary button on screen,
   and the render test checks it. With carbs typed or on S5, the keypad's last row can still need a short scroll
   there. When the sheet opens with the red low line on top the quick row now comes before the keypad (build 1611,
   §16), so it is on screen without scrolling in every set; the warning still comes first.
2. **Confirm at German font 1,3 on 745 dp.** With a limit, the advisor or the low line, AAPS's lines can sit below
   the fold; the hold then waits until they were on screen, as specified. The spec's target was that they fit
   without scrolling.
3. **The limit card** shows whenever AAPS's offer is below the amount asked for, not only when AAPS's WARNING line is
   present (the spec's wording). It is stricter and matches what was given; it names the max bolus only for a cut to
   it, else "your limits".
4. **Quick pills in a low** stay offered (the maintainer's reading of the owner's words, reversible in
   `QuickAmountRules`): the confirm says the fixed amount does not count the low, and the hold is the same.
5. **The build panel's should-fix items (§15): built in 1611 (§16).** A neutral line on the quick confirm when the
   calculator says 0 U; the ⌫ in the pen screen's amber card above max bolus; in a low the quick row before the
   keypad; the quick-off reason in the pills' place instead of a line under the chevron. All display only.
6. **URGENT LOW:** the quick pills keep a single hold there too. The nurse persona would add friction; the owner said
   "I don't want this restraint", so it stays, reversible in `QuickAmountRules`.

## 14. Review round 2 (30 Nov 2026): the owner's low change and the review findings

Four reviews read HEAD `7ed133e192`: two dosing reviews (the flow, and the math and hooks), a code review and a
design review against the mocks. None vetoed; the math and hooks review found no computed value that changes for an
existing caller (16 extra goldens identical before and after the hooks). Everything below is in the commit "Insulin
flow: review fixes". No dosing math, limit or core hook changed in this round; all changes are in `:kusi:calmhome`.

**The owner's change** (§6.3, §6.4, §6.8): no low lock anywhere in the flow (entry, sheet, pills, pen, confirm, the
live check, the end-of-hold check), a red warning instead, the same rule and words as Calm home 1610. The 1610 files
(`InsulinAvailability`, `ThumbButtons`, `InWindowSheet`, `InsulinSheets`, the `strings_calm_home` low titles and
their tests) are taken over unchanged from `3bd8c493b1`, so the merge with `kusi/4.0.0-calm-polish` adds nothing new
there.

| Finding | What was wrong | Fixed |
|---|---|---|
| Dosing F1 · code 1 | A mmol/L fingerstick was cut to its first accepted value ("8,4" → 8,0, the "4" went into Carbs as 4 g) | The fingerstick stays in its field until the user leaves it ("Use 8,4 mmol/L" or Carbs); the calculator gets it once; Review needs calculator = field. Tests type "8,4" and "12,4" |
| Dosing F2 | The confirm could say "sensor" while the stock calculator had no glucose (bg 0) | Review asks for a fingerstick while the calculator has no glucose of its own (`sensorMissing`), and refuses a sensor-based Review in that state |
| Dosing F3 | The newest bolus was noted after the prepare returned | Noted at the tap, before the prepare |
| Dosing F4 | A dialogs-only reason that came up during "Checking …" counted as seen | The reason at the tap is kept; a different one at the confirm refuses ("Changed") |
| Dosing F5 · code 3 | Keys worked while a prepare ran | Every key, switch and link is ignored while busy or closed |
| Dosing F6 | After "Give now, eat later" the Sent sheet said the carbs were recorded | It says "The carbs are not recorded yet: enter them when you eat." |
| Dosing F7 | Review did not re-check the lock at the tap | `startPrepare` checks the availability at the tap and after the prepare; a lock shows the lock view, viewing only discards |
| Dosing F8 · code 4 | The lock view kept its first reason and was not live | Live words and live "Record pen dose"; a cleared lock says so and offers "Back to the calculator" |
| Dosing F9 (pre-existing in AAPS) | A pen record with no insulin set up was reported as recorded | The pen batch is not built then (warning in the log); the flow says "AAPS has no insulin set up to record this with. Nothing was recorded." AAPS's own `MasterActionExecutorImpl` is unchanged |
| Code 2 | Carbs typed before the calculator was ready left "Checking …" stuck | Keys wait until the calculator is ready |
| Code 5 | Compose reads controller state it does not track | **Not changed in this round:** a structural refactor of a dosing screen right before the dosing review; every value the screens read is collected at the top of `InsulinFlow`, and the UI tests cover the recompositions. Kept for the Calm home polish track |
| Code 6 | `CalmBatchActions` copies the stock insulin dialog's `buildActions` with no drift test | **Not changed:** the stock function is private in `:ui`'s view model and a cross-module test needs a hook; `CalmBatchActionsTest` pins the copy's rules (floor, TT first, record only as typed) and `InsulinFlowHookTest` pins the batch through the real executor |
| Design 1 | S1 and S5 scrolled at the S24 heights; the quick buttons were not visible in German 1,3 | One quick row of five, tighter line heights (1,3 em), trimmed numerals, a compact mode from font 1,15; a German 1,3 set at 776 dp; the render test checks that the pills, Own amount, Pen dose, Carbs only and the primary button are fully on screen |
| Design 2 | Number and unit split in German ("6,00 / IE"), and the clip audit did not know "IE" | Non-breaking spaces in every flow amount and line; "IE" added to the clip audit |
| Design 3 | Decimal point in the flow next to Calm home's comma | The flow's own numbers use Calm home's decimal comma (decision #9); AAPS's lines stay verbatim |
| Design 4 | S8 Sent showed the old strip ("Last bolus 42 min") | No strip on Sent (its facts were from before the dose); Calm home's delivery row with Stop shows when Sent closes after 3 s |
| Design 5 | The limit card was all bold and the chips stacked | Only the numbers bold; chips in a flowing row |
| Design minors | The 0,8 s lockout and the pen's second hold were not rendered; the hold's haptic fired more than once; "· nothing was given" after an early release was unclear; a carbs-only hold looked like a dose; the advisor buttons had different heights; German "Min." could break | All rendered or fixed: `s6_lockout`, `s7_pen_second_hold`; the haptic only on the change to done; "Let go too early · nothing was given. Hold until the button is filled."; a neutral hold for carbs only; equal heights; "Min." kept with its number; the pen confirm with the short band and no purpose line; the switches in Calm's colours; an old glucose on S1-F in amber words ("17 Min. alt"); a refusal card neutral, the other notices amber |
| Code minors | Back during "Checking …" did nothing; the second hold could count as done after one; a leftover `\|\| true`; the dashed edge rebuilt every frame; TalkBack read the hold's state twice; an unused "falling fast" notice | Back returns where the request came from (the late result is discarded); done only after the required holds; removed; drawn from a cache; one state; removed |

Tests after the fixes (`gradle-locked.sh … --rerun`):

| Task | Tests | Failures |
|---|---|---|
| `:kusi:calmhome:testDebugUnitTest` (incl. `InsulinFlowControllerTest` 43, `InsulinFlowUiTest`, `InsulinFlowRenderTest` 175 frames) | 725 | 0 |
| `:app:testFullDebugUnitTest` (CI flags, `-I kusi/ci-known-failures.init.gradle`) | 222 | 0 |
| `:ui:testAndroidHostTest` | 957 | 0 |
| `:wear:testFullDebugUnitTest` | 857 (3 skipped) | 0 |
| `:kusi:widgets:testDebugUnitTest` | 213 (9 skipped) | 0 |
| `:kusi:confirmcore:jvmTest` | 17 | 0 |

No setting key was added; the prefs snapshot is unchanged (9 `kusi_calm_home*` lines).

## 15. Build panel and dosing re-check (30 Nov 2026)

After the review fixes (`a31919950d`) two more checks read the built flow; their must-fix items are fixed in the
commit "Insulin flow: dosing review and docs". The dosing review that sums up every round is
[`DOSING_REVIEW_R8_insulin_flow.md`](../../../DOSING_REVIEW_R8_insulin_flow.md).

**Dosing re-check (read-only, `a31919950d`): SHIP, no veto.** The owner's low change follows 1610 exactly
(`InsulinAvailability.kt`, `InWindowSheet.kt`, `InsulinSheets.kt`, `InsulinAvailabilityTest.kt` byte-identical to
`3bd8c493b1`); no low lock is left in the flow; every other lock still locks at the tap, during "Checking" and at the
end of the hold; every round-1 finding (F1–F9) is closed. One new display finding (N1) and three nits (N2–N4).

**Build panel (the same six personas as §4, role-plays over 30 renders;
simulated personas (AI), not real people; not a clinical or usability study): gate passed.** No critical misreading in the product, mean 8,0 (the design panel's
winner scored 7,6 before it was built), lowest persona mean 7,50, lowest single score 7.

| Persona | Speed · Confidence · Calm · Error-proofness | Mean |
|---|---|---|
| P1 AutoISF power user | 9 · 9 · 8 · 8 | 8,50 |
| P2 72, German, font 1,3, 745 dp | 7 · 8 · 8 · 8 | 7,75 |
| P3 Newly diagnosed teen | 9 · 8 · 8 · 7 | 8,00 |
| P4 Red-green colour-blind engineer | 8 · 8 · 8 · 8 | 8,00 |
| P5 Partner bolusing at night | 8 · 9 · 8 · 8 | 8,25 |
| P6 Diabetes nurse | 8 · 7 · 8 · 7 | 7,50 |
| **Mean** | **8,2 · 8,2 · 8,0 · 7,7** | **8,0** |

Taps from Calm home (protection off; +1 with the fingerprint): meal 45 g 5, correction at 11,8 3, quick 1,0 IE 3, pen
4 IE 5, pen 8 IE above max bolus 6 (DE 1,3 on 745 dp one scroll more), trying while LOW 3 plus one scroll, glucose 20
min old with a meal 9. The design panel's critical issues as built: C1, C3, C6, C7, C11 fixed; C2 cannot happen (the pen
has its own entry); C12 gone (no lock in a low); C4 and C5 in place by the spec, not rendered.

Fixed (display only; no dose, limit or lock changed; all in `:kusi:calmhome`):

| # | Found | Fixed |
|---|---|---|
| N1 (re-check, medium) | With "No meter? Calculate without glucose" in a (stale) low, the sheet said "The calculator counts it" and the confirm "The calculator counted it" right above the amber "Calculated without glucose": a user could believe the dose was reduced for the low | S1 says "The calculator runs without glucose: no amount here counts it"; the confirm says "This amount does not count it". Frames 37 and 38; `FlowLowWarningTest`, `InsulinFlowUiTest` |
| M2 (panel) | On a calculator confirm the red line always said "counted", also when the low arrived after the prepare (the parked dose used the reading before, up to 2 min older) | The Review notes the glucose it prepared with (`FlowIntent.Wizard.bgMgdl`); "counted" only when that glucose was itself low, otherwise "Calculated with 7,4 from before this low: cancel and review again to count it." No lock, no refusal (owner rule). Frame 36; `FlowLowWarningTest`, `InsulinFlowControllerTest`, `InsulinFlowUiTest` |
| M3 (panel) | Below the target the zero line said "glucose 3,6 asks for (0,00 U) … It even covers about 11 g of carbs": 0,30 U active is 3 g at IC 10, so the numbers disagreed, and "covers 11 g" reads as "no need to eat" | "Glucose 3,6 is below your target: no insulin now. About 11 g of carbs bring you back to target." (EN, DE); BolusWizard's own numbers. Frame 14; `InsulinFlowUiTest` |
| M1 (panel) | Frame 16 ("low while open") showed the calculator ignoring the new low (4,00 U, "+0,76 glucose") under "The calculator counts it". The app follows the reading (stock `followNewReading`); the render's test double did not, nor did the owner page's test double | Both doubles apply the stock `withNewReading` and recalculate: frame 16 shows 2,55 U with "−0,68 glucose"; the owner page's low frames show the calculator at the low. Test: a new reading on S1 changes the answer, an edited glucose does not |
| N2 (nit) | A fingerstick at or above LOW hides the card while the sensor shows URGENT LOW (only when the calculator has no sensor glucose) | Kept (the fingerstick is the glucose the calculator counts); the comment says so |
| N4 (nit) | `InsulinFlowModel.glucoseSource(s)` unused, mapping `bgEdited` to FINGERSTICK | Removed |

Three frames were added at the end of each set (36 low after the prepare, 37 low without glucose on S1, 38 its
confirm), so frames 1–35 keep their numbers: 190 frames in five sets. The panel's should-fix items are open point 5
and 6 in §13; N3 (a new "carbs required" row closes the flow once; a new LOW keeps it open, unlike the home menu) is
intended.

Tests on the commit "Insulin flow: dosing review and docs" (`gradle-locked.sh … --rerun`, CI's
`-I kusi/ci-known-failures.init.gradle`):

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

## 16. Build 1611: panel polish (30 Nov 2026)

The four should-fix items of the build panel (§15, open point 5 in §13), built. Display only: no amount, limit, lock,
hold, lockout or path changed; nothing new is sent to AAPS. All in `:kusi:calmhome`.

| Panel item | Built | Where |
|---|---|---|
| In a low the pills were one scroll down (two at DE 1,3 on 745 dp), although the owner asked for no restraint | While Calm home's hero is LOW or URGENT LOW (the rule of the red line, `FlowLowWarning.source` on the hero; a typed fingerstick does not move it, so nothing jumps while a key is pressed) the quick row comes **before** the keypad: warning, strip, field and answer, counted line, then 0,5 · 1,0 · Own amount · Pen dose · Carbs only, then the keypad. Outside a low the row stays under the keypad, as drawn | `EntryScreens.kt` (`rowFirst`); frame 14 (frame 16, a low that comes while the sheet is open, keeps the row under the keypad since §16.1); render test: every cell of the row fully on screen and clear of the "more below" chevron in all five sets, also DE 1,3 on 745 dp; UI test `in a low the quick row comes before the keypad, and neither a new reading nor typing carbs moves it` (place fixed when the sheet opens, §16.1) |
| At DE 1,3 on 745 dp the quick-off reason line faded under the chevron | While the quick amounts are off, **one cell in the place of the two pills** says "Quick amounts off" and the reason in two or three words ("glucose falling fast", "carbs typed", "loop late" …); TalkBack reads the whole sentence as before ("Quick amounts off: carbs are typed, Review counts them"). The line under the row is gone. The cell takes the row's height from the other cells and reports none of its own, so the row is exactly as tall offered or off and turning the pills off never moves anything by itself; in a low (row above the keypad) typing the first digit, which turns them off, moves no key | `EntryScreens.kt` (`QuickOffCell`, `quickOffShort`), strings EN/DE `kusi_ins_quick_off_cell`, `kusi_ins_quick_short_*`; frames 2, 16, 18–20, 29, 31–35, 37; render test: the cell clear of the chevron at frame 35 in every set; UI test: the row keeps its height, no pill to tap |
| On the pen screen above max bolus the ⌫ key was under the fold (the amber card pushes the keypad down; at DE 1,3 on 745 dp the whole keypad) | The amber card carries "Delete the last digit" with the ⌫ icon: one tap is exactly the keypad's ⌫ (`keyPen(Back)`), so the amount can be corrected without scrolling. The card, its words and the second hold above max bolus are unchanged | `EntryScreens.kt` (`PenScreen`), `FlowTags.PEN_DELETE`; frame 25; render test: on screen, clear of the chevron, in every set; UI test: the tap deletes the 8, the card goes |
| No word on the quick confirm when the calculator answers 0 U | A neutral line under "fixed amount, no calculator": "The calculator says no insulin now." (DE "Der Rechner sagt: jetzt kein Insulin."), in the secondary text colour, no warning colour, no lock. Only for a quick amount and only once the calculator is ready (`InsulinFlowModel.calculatorSaysZero`: `answer(wiz).insulin` ≤ 0, the same number S1 shows) | `ConfirmScreens.kt`, `FlowTags.QUICK_CALC_ZERO`; frames 6, 7 and 15; `InsulinFlowModelTest`, UI test `the quick confirm says so, neutral, when the calculator answers 0 U - never when it answers more` |

The renders in [`renders/`](renders/INDEX.md) and the three README images (`phone-insulin-flow.webp`,
`phone-insulin-guards.webp`, `phone-insulin-entry.webp`) were regenerated from this code with the commands in
`renders/INDEX.md`; every frame passed the clip audit.

### 16.1 Dosing review R9: the quick row keeps its place while the sheet is open

The integration review of build 1611 ([DOSING_REVIEW_R9_r16_integration.md](../../../DOSING_REVIEW_R9_r16_integration.md),
R9-3) found that the row order followed every reading: with 1-minute readings near 3,9 mmol/L the quick row could
swap places with the keypad while the entry screen was open, so a key could move by one row under the finger. Now the
order is fixed when the sheet opens (`InsulinFlow`, `quickRowFirst`, passed to `EntryScreen` as `rowFirst`): opened in
a low, the row stays before the keypad until the sheet closes; a low that comes while the sheet is open shows the red
line and keeps the row under the keypad (frame 16). The red line itself still follows every reading. Display only: no
amount, limit, lock, hold, lockout or path changed. UI test `in a low the quick row comes before the keypad, and
neither a new reading nor typing carbs moves it`; frame 16 and its INDEX line regenerated.
