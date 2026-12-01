# Calm home: the insulin flow

**Status: built on the branch `kusi/4.0.0-insulin-flow`, reviewed, merged in build 1611.** Insulin is dosed from this code. The
dosing review is done ([DOSING_REVIEW_R8_insulin_flow.md](../../reviews/DOSING_REVIEW_R8_insulin_flow.md): ship for the
pair build, no veto) and the build panel (simulated personas (AI), not real people; not a clinical or usability study) passed; it goes onto the phone only after **the owner's go**, with phone and
watch installed as a matched pair. Every screen below is a render of the real Compose code with synthetic data (profile "Generic ABC"), made
by `InsulinFlowUiTest`, not a mock-up.

**Next, build 1614 candidate (built as a signed pair, not installed):** the first screen becomes the calm sheet, Kohlenhydrate |
Insulin, with the same confirm and hold; the keypad on this page stays one setting away ("Insulin: first screen" =
"Keypad (build 1613)"). See [the calm wizard spec §24](../../insulin-flow/calm-wizard/CALM_WIZARD_SPEC.md#24-wired-build-1614-candidate).

This page lists every UI/UX change of the flow: what it was before, what it is now, and why. The design record (the
brief, how the design was chosen, every rule, the owner's decisions, the review against the mocks and the open points)
is [docs/kusi/insulin-flow/DESIGN_AND_PLAN.md](../../insulin-flow/DESIGN_AND_PLAN.md), with all 190 renders in
[docs/kusi/insulin-flow/renders](../../insulin-flow/renders/INDEX.md); the core hooks are in
[KUSI_PATCHES.md](../../KUSI_PATCHES.md) (track insulin-flow).

- [In one paragraph](#in-one-paragraph)
- [The screens](#the-screens)
- [Every UI/UX improvement: before, after, why](#every-uiux-improvement-before-after-why)
- [What stays stock](#what-stays-stock)
- [Safety lines and how each is kept](#safety-lines-and-how-each-is-kept)
- [The owner's decisions (30 Nov)](#the-owners-decisions-30-nov)
- [Taps](#taps)
- [Accessibility, fonts, themes](#accessibility-fonts-themes)
- [Where the rules live](#where-the-rules-live)
- [Tests](#tests)
- [Where it differs from the spec](#where-it-differs-from-the-spec)

## In one paragraph

Tapping **Insulin** on Calm home opens the stock calculator itself, as one Calm sheet titled "Insulin · Nothing is given
yet". It asks one question, "Carbs you eat", and answers it live with the stock calculator's result. Two quick amounts
(0,5 and 1,0 IE), Own amount, Pen dose and Carbs only are one tap away. **Review** asks AAPS to prepare the dose, and
**one confirm** shows AAPS's own lines, the amount AAPS will really give, any limit in words, the watch's warning chips
and how long AAPS keeps the dose ready. Nothing is given until the button is **held for about 1 second** after a short
lockout. A **Sent** sheet then says what happened. Every lock stays, is shown in words inside the sheet, is checked again
live and at the end of the hold, and can only get stricter. **A low is not a lock** (owner, 30 Nov 2026: "do not lock
the insulin button when you're low"): the sheet and the confirm show a red warning line, and the dose needs the same
confirm and hold as always. A long press on Insulin still opens the stock calculator, and
the old menu and both stock dialogs stay selectable in the settings.

## The screens

| | English, dark | Swiss German, font 1,3 (light, dark, night) |
|---|---|---|
| **S1** Insulin sheet = the calculator. The answer at 0 g, the quick amounts, Own amount, Pen dose, Carbs only | <img src="renders/s1_entry_en_dark.webp" width="260"> | <img src="renders/de_f130_light_s1.webp" width="260"> |
| **S1** with 45 g: AAPS suggests, "Review" names the amount; the quick amounts are off with the reason | <img src="renders/s1_meal_en_dark.webp" width="260"> | <img src="renders/de_f130_dark_s1_meal.webp" width="260"> |
| **S4** Own amount: an empty field, the eating-soon target only when switched on | <img src="renders/s4_own_en_dark.webp" width="260"> | <img src="renders/de_f130_night_s4.webp" width="260"> |
| **S5** Pen dose: record only, its own look; above max bolus an amber line | <img src="renders/s5_pen_above_max_en_dark.webp" width="260"> | <img src="renders/de_f130_light_s5.webp" width="260"> |
| **S6** Confirm "Give this from the pod?": AAPS's offer, AAPS's lines, the hold | <img src="renders/s6_confirm_quick_en_dark.webp" width="260"> | <img src="renders/de_f130_dark_s6_meal.webp" width="260"> |
| **S7** Pen confirm "Record this pen dose?": above max bolus a second hold | <img src="renders/s7_pen_above_max_en_dark.webp" width="260"> | <img src="renders/de_f130_night_s7.webp" width="260"> |
| **S8** Sent, then Calm home's own delivery row | <img src="renders/s8_sent_en_dark.webp" width="260"> | |
| **Low** on S1: a red warning line, nothing locked; the calculator counts the low, fixed amounts do not | <img src="renders/s1_low_warning_en_dark.webp" width="260"> | <img src="renders/de_f130_dark_s1_low.webp" width="260"> |
| **Low** on the confirm: the red line again, the same lockout and hold | <img src="renders/s6_low_quick_en_dark.webp" width="260"> | <img src="renders/de_f130_night_s6_low.webp" width="260"> |
| **Low** after the prepare: the amount used the glucose from before, the line says so ("cancel and review again to count it"); without glucose ("No meter?") it says the amount does not count the low | <img src="renders/s6_low_after_prepare_en_dark.webp" width="260"> | <img src="renders/s6_low_no_glucose_en_dark.webp" width="260"> |
| **S9** A lock while the sheet was open (a bolus running; German: pod suspended): the lock view, "Carbs eaten", "Record pen dose" where allowed | <img src="renders/s9_lock_bolus_running_en_dark.webp" width="260"> | <img src="renders/de_f130_light_s9.webp" width="260"> |
| **S9** The lock cleared while the view was open: "This has ended. Nothing was given.", back to the calculator | <img src="renders/s9_lock_cleared_en_dark.webp" width="260"> | |

S2 (Why: the calculator's own parts) and S3 (Adjust: the rare inputs) open in place of the keypad from the counted line
on S1. The counted line and Why give each part the sign it has in the calculator's sum: active insulin is taken off,
"−1,25 active" (build 1613; builds 1611 and 1612 showed "+1,25 active", the amount was right). Renders of all three palettes (light, dark, night) in German at font 1,3 are in [renders/](renders/).

## Every UI/UX improvement: before, after, why

"Before" is Calm home 1609 on the phone: Insulin opened a menu (Calculator, Any amount), and each led to a stock AAPS
dialog with its own confirm.

### Getting to the dose

| # | Before | After | Why |
|---|---|---|---|
| 1 | Insulin → a menu → Calculator or Any amount → a stock dialog | Insulin opens the calculator itself, one Calm sheet "Insulin · Nothing is given yet" | No tool to choose. A 45 g meal is 5 taps instead of 7 (8 with the keyboard) |
| 2 | The stock wizard: many fields, the system keyboard, a value above max carbs clamped | One question, "Carbs you eat", with Calm's own keypad in the sheet. The field shows exactly what goes in; above max carbs it is refused in words, never clamped silently | The field and the dose cannot disagree (MC5); the thumb never leaves the bottom |
| 3 | "Missing 4 g" and a greyed OK when no insulin is needed | An honest answer in big type: "Without carbs · 0 U" or "Without carbs · 1,25 U correction" | "Do I need insulin now?" is answered on opening, in 1 tap |
| 4 | OK | The main button names what happens: "Review 4,00 U", "Review correction 1,25 U", "No insulin needed now" (off), "Checking with AAPS …" | The button says the amount before anything is prepared |
| 5 | The wizard's parts behind "Calculation" | One counted line under the answer (the calculator's own parts, largest first, and the source: IC, ISF); a tap opens **Why** (S2) in place of the keypad; **Adjust** (S3) holds the rare inputs (percentage, TT, trend, COB, correction, carb time, carb type, profile) | The reason for the number is one tap away, the rare switches are out of the way |
| 6 | Changed inputs visible only inside the stock dialog | A chip for every input that changes the dose (80 %, TT, fingerstick, COB, trend, IOB off, correction, carb time, carb type, other profile), on S1 and on the confirm | Nothing that changes the dose is hidden (MC7) |
| 7 | Old glucose (12 min) on the home; the stock wizard used the old value | From 9 min a fingerstick first, inside the sheet (S1-F). The value stays in its field until "Use 8,4 mmol/L" or Carbs, and Review needs the calculator to hold exactly that value. A value far from the sensor asks "Is the comma right?" until "Yes, 8,0 is right"; a low fingerstick shows the red warning; "No meter? Calculate without glucose" is a quiet way out | Old glucose is never used; "8,4" is never read as 8,0 |
| 8 | Quick amounts only on the watch and the widget | **0,5 IE** and **1,0 IE** on the sheet (Q2): Insulin, pill, hold = 3 taps. Same prepare, confirm and hold as every other dose | The common small dose is quick, and still never a one-tap dose |
| 9 | Quick amounts with no reason when off | A pill that is off says why: dialogs only, glucose 9 min old, trend unknown, falling fast, carbs typed, a request or an SMB running, the pod cannot give, above max bolus. From build 1611 one cell in the place of the two pills says "Quick amounts off" and the reason in two or three words (TalkBack reads the full sentence); the row keeps its height, so turning them off moves nothing | The user knows what to do instead; at German font 1,3 on 745 dp the old line under the row faded under the "more below" chevron (build panel) |
| 9a | In a low the pills were one scroll down (two at German font 1,3 on 745 dp) | From build 1611, while Calm home shows LOW or URGENT LOW, the quick row sits **before** the keypad, under the red line: 0,5, 1,0, Own amount, Pen dose and Carbs only are on screen without scrolling in every render set | The owner wants no restraint in a low; the warning still comes first |
| 10 | "Any amount" (the stock insulin dialog, with its own +0,5/+1/+2 buttons and the TT switch) | **Own amount** (S4): an empty field, floored to the pump step, above max bolus refused in words. The eating-soon target only when switched on, with its target and duration written | Nothing pre-filled; no surprise temp target |
| 11 | A pen dose was the insulin dialog's "record only" checkbox | **Pen dose** (S5): record only by construction, its own look (dashed edge, hatched band with a crossed drop, outlined button, the verb "record"), "How much did you inject?", "When?" (now, 15, 30 min ago, other), "Which insulin?" | A record can never look like or become a pump bolus |
| 12 | A pen dose above max bolus was cut to max bolus | Allowed between max bolus and the AAPS hard limit, with an amber line on S5 and S7 and a **second hold**; above the hard limit refused (Q3). From build 1611 the amber card on S5 carries "Delete the last digit" with the ⌫ (the keypad's own ⌫, which the card pushes under the fold) | A real pen dose is recorded as it was, and a "40" for "4,0" is caught and corrected without scrolling |
| 13 | Carbs only was not in the menu | **Carbs only** opens the stock carbs dialog | Carbs without insulin stay the stock path |

### The confirm and the hold

| # | Before | After | Why |
|---|---|---|---|
| 14 | Two confirms (the stock dialog, then AAPS's confirm) | **One confirm** (S6) "Give this from the pod?", Cancel at the dock | One decision, one place |
| 15 | The dialog's own number next to AAPS's lines | The big number **is** AAPS's offer (`Prepared.offeredInsulin`), equal to the BOLUS line; AAPS's lines verbatim and in order; if they differ, the confirm refuses | What you see is what AAPS gives |
| 16 | A max-bolus cut was a WARNING line | The WARNING line **plus** a limit card "Limit · AAPS cut 6,25 IE to 6,00 IE: your max bolus. …" ("your limits" when the cut is not the max bolus) and a LIMIT chip | A cut is impossible to miss |
| 17 | Warnings only on the watch | The watch's warning chips on the phone (low, falling, falling fast, old data, no glucose, recent bolus, near max, limited), one shared module | The same words on wrist and phone |
| 18 | The SMB pause was invisible | An expiry line: "AAPS keeps this check ready 1:54 · SMBs wait until you decide"; at 0 the dose is dropped and S1 says so | The user knows why SMBs wait and that the check runs out |
| 19 | The advisor asked in a second dialog | The advisor folded into the confirm: "Eat now" / "Give now, eat later", nothing preselected, the hold off until one is picked | One confirm, no default choice |
| 20 | A tap on OK gave the dose | **Hold to give** (Q4): 0,8 s lockout, then about 1 s holding while a fill and a bar run, with haptics. A tap does nothing; sliding off, a second finger or an overlay cancels; after the hold it never re-arms | An accidental tap cannot give insulin |
| 21 | — | The hold stays off until AAPS's last line has been on screen | Nothing is confirmed unseen |
| 21a | — | From build 1611 a quick amount's confirm says, neutral, "The calculator says no insulin now." when the calculator answers 0 U (no warning colour, no lock, the amount and the hold unchanged) | A fixed amount ignores the calculator; the user sees what it would have said (build panel) |
| 22a | — | The red low line says only what is true: "The calculator counted it" only when the glucose that went into the prepare was itself low; "Calculated with 7,4 from before this low: cancel and review again to count it" when the low came after the prepare; "This amount does not count it" for a fixed amount or a calculator without glucose. Below the target the zero answer reads "Glucose 3,6 is below your target: no insulin now. About 11 g of carbs bring you back to target." | A warning that is not true is worse than none (build panel M2, M3; re-check N1) |
| 22 | — | At the end of the hold everything is checked again on fresh data: every lock, the widget's blocks (bolus running or a minute ago, pump not ready or suspended; a low only warns), a bolus given meanwhile, glucose still under 9 min, for a quick amount the trend. It can only refuse | The world may change during the confirm |

### After, and when something is in the way

| # | Before | After | Why |
|---|---|---|---|
| 23 | The stock dialog closed | **Sent** (S8): "AAPS gives 0,50 IE from the pod." with the time, for 3 s, then Calm home's delivery row with Stop. Refused, not confirmed or replaced in words | It is clear that it went, and what next |
| 24 | A lock closed the sheet | **Lock view** (S9) inside the sheet, live: every lock in words, updated when it changes; "Carbs eaten" (the stock carbs dialog); for a pump-only lock (pod fault, no pod, suspended, disconnected, pump not ready) "Record pen dose ›" after the protection; when the lock clears "Back to the calculator". A low never opens it | The way forward is on the screen that stopped you |
| 25 | Dialogs-only states closed nothing | The reason at the top of S1; quick amounts off; an amber card on the confirm if it came up while open; loop late on the confirm sends you back | The stock paths stay usable, the reason is said |
| 26 | Calm home said "U" | The flow uses AAPS's own unit word: **IE** in German, **U** in English (Q1), with Calm home's decimal comma ("4,00 U"); a number never breaks from its unit | The big number and AAPS's lines name the same dose; the comma is the same everywhere in Calm home |
| 27 | Every exit of a stock dialog left a prepared dose to its timeout | Every exit discards the prepared dose at once: Cancel, Back, a tap on the dimmed home, the expiry, a lock, an urgent alarm, the screen off, viewing only, closing | SMBs resume at once, nothing waits in the background |
| 28 | Insulin opened the menu | "Insulin opens" defaults to the sheet; menu, calculator and insulin dialog stay selectable; a long press on Insulin opens the stock calculator | The new path is the default, the old ones are kept |

## What stays stock

The flow changes how things are shown, not what is given. These stay exactly as AAPS has them:

- the calculator's math (`BolusWizard`, the stock `WizardDialogViewModel`, a fresh one per open sheet);
- the prepare and commit (`WizardExecutor`, `BatchExecutor`, `MasterActionExecutorImpl`), the SMB pause, the master's
  lines, rounding, flooring and caps;
- every limit (`ConstraintsChecker`, `HardLimits`, max bolus, max carbs), read, never set;
- the protection (fingerprint/PIN for BOLUS) at the stock moment: before the sheet opens, and before "Record pen dose" in
  the lock view;
- the pump queue, delivery, Stop, the bolus progress and the reminders;
- the stock carbs dialog, the stock calculator and the stock insulin dialog (still one tap or one setting away);
- the watch: phone and watch still share the weardata contract and install as a pair.

## Safety lines and how each is kept

| Line | How | Test |
|---|---|---|
| Existing AAPS paths only | Calculator: the stock VM's `prepareManualWizard` / `commitManualWizard` (hook H8). Quick, own, pen: `BatchExecutor.prepare/commit` with the stock insulin dialog's source and label | `InsulinFlowHookTest` (`:implementation`), `InsulinFlowControllerTest` |
| No new dosing math, no auto-bolus | Amounts are the VM's or the master's; nothing is prepared without Review, nothing committed without a completed hold | `InsulinFlowControllerTest`, `InsulinFlowUiTest` |
| Nothing pre-filled | S1 opens at 0 g, S4 and S5 empty; the answer is never put into a field | `InsulinFlowControllerTest` (fresh calculator), `InsulinFlowUiTest` |
| Eating-soon target only when picked | Only S4, off by default; the TT action is added only when switched on | `CalmBatchActionsTest`, `InsulinFlowControllerTest` |
| A record-only never becomes a pump bolus | Pen batches are record-only by construction; the frame follows `Prepared.recordOnly`: a pump request that comes back record-only, or a pen request that comes back as a pump bolus, is refused and discarded | `ConfirmFrameTest`, `InsulinFlowControllerTest` |
| Big number = BOLUS line = `offeredInsulin` | `ConfirmFrame.linesAgree`, else refused | `ConfirmFrameTest`, `InsulinFlowHookTest` |
| Locks at the tap, live and at the end of the hold; only stricter | `InsulinRules` + `PenLocks` live; `HoldEndCheck` on the master's fresh snapshot | `HoldEndCheckTest`, `PenLocksTest`, `FlowHomeEventsTest`, `InsulinFlowUiTest` |
| Old glucose never used | 9-min rule (`FlowGlucose`), fingerstick first, re-checked at the end of the hold | `FlowGlucoseTest`, `HoldEndCheckTest` |
| An accidental tap cannot give | `HoldGesture`: lockout, fresh press, 1 s, never re-arms, cancels | `HoldGestureTest`, `InsulinFlowUiTest` |
| Every exit discards, exactly once | The controller owns one id; a late prepare is discarded when it arrives | `InsulinFlowControllerTest`, `InsulinFlowUiTest` |
| The stock menu and dialogs stay selectable | `CalmActions.insulinTap`, "Insulin opens" list | `CalmActionsTest`, `CalmHomeKeysTest` |

## The owner's decisions (30 Nov)

- **Q1 "IE":** the flow uses AAPS's own unit word (`insulin_unit_shortname`), with Calm home's decimal comma (Calm home
  decision #9); AAPS's strings are not overridden and AAPS's lines on the confirm stay verbatim.
- **Q2 quick amounts:** two pills, 0,5 and 1,0 IE, on S1: the same FIXED batch, floored to the step and capped by the
  master, the same confirm and hold, never a one-tap dose, never in a lock, off with words (list in #9). The S4 pills
  are gone. Layout: one row [0,5][1,0][Own amount][Pen dose][Carbs only]. In a low they stay offered, with the red
  warning on the sheet and on the confirm (owner change, 30 Nov).
- **Q3 pen dose above max bolus:** allowed up to `HardLimits.maxBolus()` with the amber line and a second hold, refused
  above. Kusi side only.
- **Q4 hold:** 0,8 s lockout, about 1 s hold, a tap does nothing, never re-arms, every exit discards.

## Taps

From Calm home, unlocked, bolus protection off (with protection one fingerprint more, at the same moment as before). A
hold counts as one tap.

| Task | Path | Now | Before |
|---|---|---|---|
| Meal 45 g | Insulin · 4 · 5 · Review · hold | 5 | 7 (8 by keyboard) |
| Meal, glucose above 10, advisor on | + "Eat now" in the confirm | 6 | 8 |
| "Do I need insulin now?" | Insulin, read | 1 | 2 |
| Correction 1,25 U | Insulin · Review correction · hold | 3 | 4 |
| 0,5 or 1,0 IE | Insulin · pill · hold | 3 | 5 |
| Own 1,0 U | Insulin · Own amount · 1 · Review · hold | 5 | 5 |
| Pen 4 U, now | Insulin · Pen dose · 4 · Review · hold | 5 | 7 |
| Carbs only | Insulin · Carbs only → stock carbs dialog | 2 + dialog | not in the menu |
| Low, 0,5 IE | Insulin · pill · hold, with the red warning on the sheet and the confirm | 3 | locked |

## Accessibility, fonts, themes

- **TalkBack:** headings, every field and cell read with its unit; the hold button has no click action (a double tap
  does nothing) and one custom action, "Give 0,50 units from the pod", only after the lockout; its state is a polite live region.
- **German at font 1,3 at 384 dp:** S1, S1 with carbs, S4, S5, S6, S7 and S9 cut no text and split no number from its
  unit (`ClipAudit`), in the light, dark and night palettes. Long texts scroll in the middle under Calm's "more below"
  chevron while the header and the hold stay fixed. The Insulin sheet may grow over Calm home's row 1 when its content
  needs the room (as the mocks draw it); every other Calm sheet starts below row 1.
- **Colour never alone:** the pump confirm has a solid blue edge, the pen a dashed edge, a hatched band, a crossed drop,
  an outlined button and the verb "record"; warnings carry ⚠ and a word.
- **Touch:** keys 46 dp (44 dp from font 1,15), the hold button 60 dp, a 24 dp strip of the dimmed home above the sheet
  (a tap there is Back); the sheet never covers the status bar.

## Where the rules live

Pure rules (no Android), in `kusi/calmhome/src/main/kotlin/app/aaps/kusi/calmhome/model/insulin/`:

| File | Rule |
|---|---|
| `InsulinFlowModel.kt` | S1 answer, the primary button, counted parts, chips, not counted, the confirm's purpose and recalculated note |
| `QuickAmountRules.kt` | which quick pills are offered, off (and why) or hidden |
| `KeypadRules.kt` | what each key does to a field (carbs, fingerstick mmol/mg/dL, insulin, pen) |
| `FingerstickRules.kt` | empty, out of range, far from the sensor, ok (a low fingerstick only warns) |
| `PenAmountRule.kt` | pen amount ok, above max bolus (2 holds), above the hard limit (refused) |
| `PenLocks.kt` | the five pump-only locks a pen record is exempt from |
| `CalmBatchActions.kt` | the pump batch (floored, TT first when picked) and the pen batch (record only) |
| `ConfirmFrame.kt` | the confirm frame from the master's result: pump, pen (holds), cannot deliver, mismatch, lines differ, above hard |
| `HoldGesture.kt` | the hold's state machine (lockout, hold, cancels, two holds, TalkBack) |
| `HoldEndCheck.kt` | the re-check at the end of the hold |
| `FlowHomeEvents.kt` | what a Calm home event does to an open flow |
| `InsulinFlowFacts.kt` (`FlowGlucose`) | the 9-min glucose rule |
| `ConfirmChips.kt` | the watch's warning chips for the confirm |
| `InsulinFlowState.kt` | screens, intents, notices |

The state machine is `ui/insulin/InsulinFlowController.kt`; the AAPS side is `host/InsulinFlowDeps.kt`; the screens are
`ui/insulin/InsulinFlow.kt`, `EntryScreens.kt`, `ConfirmScreens.kt`, `HoldToConfirm.kt`, `CalmKeypad.kt`, `FlowKit.kt`.
The words are `res/values/strings_calm_insulin.xml` and `res/values-de/strings_calm_insulin.xml`.

## Tests

`:kusi:calmhome:testDebugUnitTest` (in CI, kusi-loop shard):

| Test | What it pins |
|---|---|
| `KeypadRulesTest`, `FingerstickRulesTest`, `PenAmountRuleTest`, `QuickAmountRulesTest`, `CalmBatchActionsTest`, `ConfirmFrameTest`, `HoldGestureTest`, `HoldEndCheckTest`, `FlowHomeEventsTest`, `InsulinFlowModelTest`, `PenLocksTest`, `FlowGlucoseTest`, `ConfirmChipsTest`, `FlowLowWarningTest` | the pure rules above (`FlowLowWarningTest`: which glucose the red line names, and "counted" only when the prepared glucose was low) |
| `InsulinFlowControllerTest` | the state machine against a synthetic AAPS: every exit discards exactly once, a late prepare is discarded, the hold commits once, a record-only is never pumped, refusals at the end of the hold; a new reading on S1 changes the answer and an edited glucose does not; the Review notes the glucose it prepared with |
| `InsulinFlowUiTest` (Robolectric, 384 × 832 dp) | the real screens in Calm home: routing and the long press, the protection gate, quick → confirm → hold, a tap does nothing, Cancel / Back / dimmed home / viewing only discard, a low warns and still doses through confirm + hold, the low line says "counted" only when it is true (a low after the prepare, no glucose), the zero answer below the target, the live lock view, the pen's second hold, the hard limit, TalkBack's action, "IE" in de-CH and de-DE and "U" in English, German at font 1,3 in three palettes |
| `ActiveInsulinSignTest` (build 1613) | the real AAPS 4 `BolusWizard`: its IOB fields are the positive active insulin and it subtracts them; the counted line's active part is −(bolus + basal) ("−1,25"), a negative basal IOB adds, the parts add up to the calculator's total before its percentage, the Why row's label and amount come from one place (a negative basal IOB with the real minus, "−0,45"; nothing that rounds to 0 shows "−0,00"), the answer is still `insulinAfterConstraints`; `InsulinFlowUiTest` checks "−1,25 aktiv" and the Why row in German, also with a negative basal IOB |
| `InsulinFlowRenderTest` (Robolectric, 776 and 745 dp) | every screen and state in five sets (English 776 dp, German 745 and 776 dp at font 1,3, light, night), each frame through the clip audit, S1's quick row and primary button checked fully on screen; with a render folder it writes the [design record's renders](../../insulin-flow/renders/INDEX.md) |
| `CalmActionsTest`, `CalmHomeKeysTest` | the sheet as the default of "Insulin opens", the old choices kept |
| `WidgetLogicTest` (`:kusi:widgets`) | `bolusBlocks` lists every block, its first is always `bolusBlock` |

Renders: `./gradlew :kusi:calmhome:testDebugUnitTest --tests '*InsulinFlowUiTest' -Pkusi.calmhome.renderDir=<dir>`
writes the PNGs to `<dir>/insulin_flow/`; the WebP files here are those at half size.

## Where it differs from the spec

- The sheet has no swipe down (Calm's sheets have none); Back, Cancel and a tap on the dimmed home close it and discard.
- A bolus row appearing while the sheet is open shows the lock view (the plan said close), so the reason stays on screen.
- At the end of a quick amount's hold, an unknown trend refuses too, and a failed snapshot on the master refuses (never
  committed blind).
- The Sent sheet has no delivery row of its own; Calm home's row with Stop shows after its 3 s.
- "Which insulin?" on the pen dose cycles through AAPS's insulins on a tap instead of opening a list; "Other" time is
  0 to 720 min ago (no future time).
- The pen and carbs-only confirms show no countdown (a record pauses no SMB); they still expire at the same time.
- Between the pen's two holds the button reads "Ready in a moment" during the new lockout, then "Hold again …".
- The flow's context strip labels the last bolus "Bolus" in German (DE font 1,3 fits a quarter strip), "Last bolus" in
  English.
- No new setting key, so the prefs snapshot is unchanged; the default of "Insulin opens" is "sheet".
- The quick amounts (owner decision Q2) came after the mocks, which have one row of three cells: now one row of five
  compact cells, fully on screen at 0 g in every render set.
- A low warns instead of locking (owner, 30 Nov 2026), against the spec's S9 and C6: the same rule and words as
  Calm home 1610.

**Decimal separator (was an open point):** the flow's own numbers use Calm home's decimal comma, as decided for Calm
home (#9), so "1,25 U" in the strip and "4,00 U" on the confirm agree. Only AAPS's lines on the confirm keep AAPS's
own format ("Bolus: 4.00 U"); the confirm compares the numbers, not the text.
