# README section: the phone's Insulin flow (ready to paste)

Pasted into `README.md` with build 1611 (after the Calm home section, with a new status sentence at its end); this
file keeps the block, between the two rules, as it was prepared, except that its image and review paths are
relative to this file here (in the README they are relative to the repository root). The images are made by [`docs/kusi/showcase/tools/d_insulin.py`](../showcase/tools/d_insulin.py) from
`InsulinFlowRenderTest` (synthetic data, generic status bar and phone frame); the design record is
[`DESIGN_AND_PLAN.md`](DESIGN_AND_PLAN.md).

---

### Type what you eat, see what AAPS will give, then hold ⚠️

<img src="../img/phone-insulin-flow.webp" width="100%"
     alt="Insulin on the phone in four steps: the Insulin sheet with 45 g typed and AAPS suggesting 4,00 U, the confirm with AAPS's own lines Bolus 4.00 U and Carbs 45 g, the hold button half filled, and the Sent sheet">

<img src="../img/phone-insulin-entry.webp" width="360" align="right"
     alt="The Insulin sheet at 0 g: without carbs 0 U, no insulin now, because active insulin 1,25 U is more than glucose 7,4 asks for; quick amounts 0,5 and 1,0 U, Own amount, Pen dose and Carbs only in one row below the keypad">

- **Insulin opens the calculator itself.** One question, "Carbs you eat", on a keypad that never covers the answer,
  and AAPS's own calculator answers live. With nothing typed it answers "do I need insulin now?" in plain words:
  "No insulin needed now", or "Review correction 1,25 U".
- **One confirm with AAPS's own lines.** The big number is the dose AAPS will really give, equal to its bolus line.
  A limit, a recent bolus or a falling glucose is said in words, with the watch's warning chips.
- **Hold for about a second.** A short lockout first, then a hold; a tap does nothing, and every way out drops the
  prepared dose at once, so SMBs resume.
- **Quick amounts, pen doses, carbs only.** 0,5 and 1,0 U through the same confirm and hold, off with a reason when
  glucose is old or falling fast. A pen dose is only recorded, never given by the pod, and looks different everywhere.

<br clear="right">

<img src="../img/phone-insulin-guards.webp" width="100%"
     alt="Four guards: glucose went low while the sheet was open, so a red warning says to treat the low first, the typed 45 g stay and AAPS's calculator counts the new low; old glucose asks for a fingerstick first; AAPS cut 6,25 U to 6,00 U at the max bolus and the confirm says so; a pen dose above the max bolus needs a second hold">

**A low warns, every lock stays, in words, live.** A low does not lock Insulin: a red line on the sheet and on the
confirm says "Treat the low first" and whether the amount counts the low; the dose still needs the confirm and the
hold. Every other lock (pod, loop, a bolus running …) is shown in words inside the sheet. From 9 minutes the old glucose is never used: a fingerstick first, and a value far from the sensor asks "Is the
comma right?". Every check runs again at the end of the hold and can only refuse. Behind it are the stock AAPS
calculator, prepare and commit, limits and protection: the flow changes how things are shown, not what is given. The
stock calculator stays one long press away, and the old menu stays selectable.

*Built and tested off the phone, dosing review done
([round 8](../reviews/DOSING_REVIEW_R8_insulin_flow.md)); it goes onto the phone with the owner's go.*

---
