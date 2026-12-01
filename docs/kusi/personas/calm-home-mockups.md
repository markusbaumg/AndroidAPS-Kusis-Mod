# Calm home: fifteen testers on the mock-ups

> These testers are **simulated personas (AI), not real people; not a clinical or usability study.** Their scores
> are a structured design critique, not evidence. All values on the mock-ups are synthetic.

The first tester panel of Calm home, before anything was built: 15 personas in three panels of five. Each one lived
through a day (07:00, 08:00, 11:00, 14:00, 17:00, 03:00 and a pod error) using only the **refined** HTML mock-ups of
the design that won the judges' round ([design record](../design-record.md#five-designs-three-judges)), and scored
confidence, ease and calm from 1 to 10. The screen numbers (01 to 09b) are the mock-up keys listed in the
[design plan, §2](../calm-home/DESIGN_AND_PLAN.md#2-files); the mock-ups kept there show the design after the changes
below. Back to [all panels](README.md).

## The testers and their main findings

| Tester | Profile | Confidence | Ease | Calm | Main finding |
|---|---|---|---|---|---|
| Jonas | 38, loop developer, AutoISF since 2.x | 7 | 8 | 7 | Loop age amber at 18 min but red at 16 min; pod life adds up to 96 h; forecast curls up in a low |
| Mira | 31, data analyst | 7 | 8 | 8 | Two pod numbers (age vs left); Today has no range or period; notes badge disagrees with home |
| Brigitte | 54, diabetes nurse | 8 | 8 | 7 | "Log carbs" reads as paperwork before treatment; padlock vs "Normal basal continues"; no pen-dose path in a pod fault |
| Tobias | 42, looper, two small kids | 8 | 9 | 8 | Meal bolus always Insulin → Calculator; light theme at night glares |
| Sabine | 47, one year on AAPS | 6 | 7 | 6 | Capsule numbers have no words; "Paused" sounds as if it resumes by itself; wants a sign for "all good" |
| Gertrud | 67, reading glasses | 6 | 6 | 7 | Read the struck 7,1 as 7,4; jargon (IOB, SMB, UAM); the countdown rushes her |
| Lea | 19, diagnosed 4 months ago | 7 | 7 | 5 | The pod fault shouts in four places; amber row under a red block; "Hypo" sounds like a treatment |
| Reto | 35, trail runner, daily TTs | 8 | 8 | 8 | Wants the loop line while a TT runs; the pod bar looks like the reservoir; "Paused" is wrong for a pod fault |
| Dani | 29, night-shift paramedic | 8 | 7 | 7 | Two ages on the stale screen; forecast in lows; no automatic dark at night; 12 h view not discoverable |
| Joni | 24, impatient, taps twice | 7 | 9 | 8 | A double tap lands on sheet rows; a short tap on Hold gives no feedback; a fresh bolus leaves little trace |
| Sandra | 44, partner, no diabetes knowledge | 7 | 7 | 7 | "Quick insulin is off" reads as "the insulin is off"; might tap Target → Hypo in a panic |
| Lukas | 40, deuteranopia | 7 | 8 | 8 | "Paused" with the same glyph for pump and user (only red vs amber); life bars and the TT ring invisible |
| Ursula | 58, engineer, distrusts automation | 6 | 8 | 7 | What does the pump deliver now? Hidden notifications; forecast draws a recovery that has not happened |
| Lena | 33, minimalist designer | 8 | 9 | 8 | Six signals for one pod fault; developer text in the setting; "CHECKED BY AAPS" shouts |
| Marco | 50, motivation seeker | 8 | 8 | 9 | No time in range on the home screen; Calculator should come first |
| **Mean** | | **7,2** | **7,8** | **7,3** | |

All three panels independently praised the same things, and these were kept:

- read at the top, act at the bottom;
- Active insulin and the last bolus directly above Insulin;
- no preselected amount, the AAPS lines verbatim, and hold to deliver;
- "Nothing is given yet";
- a big Stop;
- filled block vs outlined tile for URGENT LOW vs LOW, which works in greyscale;
- strike-through, hatched gap and hollow dot for stale data;
- Full AAPS always visible, and "‹ Calm home" found on the first try;
- the 07 target sheet with exactly one stock confirm.

## What changed after the panel

| Top issue (testers) | Change in the final design | Screens |
|---|---|---|
| Capsule numbers without words; pod age and time left mixed up; 96 h pod (Jonas, Mira, Sabine, Reto, Ursula, Sandra, Gertrud, Lukas, Lena) | Labelled segments `Loop` / `Pod … left` / `Sensor … left`; life bars removed; synthetic pod corrected to 1 d 20 h old + 1 d 4 h left = 72 h; More shows both "old" and "left" | all, 08, 09 |
| Loop age amber at 18 min, red at 16 min (Jonas, Ursula, Lukas) | One rule everywhere: amber from 6 min, red from 15 min. 04 is now red | 04, 05c |
| Forecast curls upward in a low (Jonas, Brigitte, Dani, Lea, Ursula, Sandra) | Forecast hidden in LOW and URGENT LOW (as well as stale glucose, loop late or not run, pod not delivering, bolus running). Renamed "AAPS forecast" | 03, 03b |
| Padlock during a user suspend contradicts "Any amount"; "Quick insulin is off" read as "insulin off" (Brigitte, Sabine, Sandra, Ursula, Reto) | New availability "AAPS dialogs only": no padlock, and the button opens the menu without quick amounts. The row says "Loop paused by you until 15:32 / Normal basal continues". The same rule applies to old glucose and a loop stall, so the lock logic is consistent | 05b, 04, 05c |
| "Log carbs" as paperwork; amber row under a red block; no amount at 2,9; double logging (Brigitte, Sabine, Lea, Dani, Joni, Sandra) | Row in the urgent tone. The verb is "**Carbs eaten**", with an apple icon. The AAPS carbs amount is shown whenever AAPS posted one. After recording, the row shows "20 g recorded …" | 03, 03b |
| "Paused" for both a pod fault and a user suspend; four or six signals for one pod fault (Lukas, Lea, Ursula, Sandra, Lena, Reto) | "Paused" (pause disc, amber) only for a user pause. A pod fault is "**Stopped**" (stop disc, red) + Pod "Fault" + one banner + one row with Open pod. The duplicate loop line is removed | 05, 05b |
| No pen-dose path during a pod change (Brigitte) | "Record pen dose" in the pod-fault row (stock Insulin dialog, record only) | 05 |
| Calm green hero during a pod fault; Target active with no delivery (Dani, Ursula, Joni, Reto) | Arrow and now-dot turn grey, with no "In range" word. Target is locked "Pod fault". Active insulin reads "As reported before 14:27" | 05 |
| Two or three ages on the stale screen; struck 7,1 read as 7,4; the comma hits the pill (Gertrud, Dani, Lena, Sandra) | One age: capsule "20 min" = row "20 min"; the meta line shows the clock time "last reading 14:12". The hero is smaller (96 dp), grey, with a **red** strike and more space below | 04 |
| What does the pump deliver now? (Ursula, Jonas) | The loop line or row states it: "Pump: temp basal 0,60 U/h until 14:42, then normal basal" | 04, 05c |
| "BG check" suggests the phone measures or feeds the loop (Jonas, Sandra) | Removed from the stale row (still in More). One verb: Open Juggluco. A meal fallback goes through Insulin → Calculator with a fingerstick | 04 |
| Light theme glares at 03:00 (Brigitte, Tobias, Dani, Gertrud) | "Dark at night" 22:00–07:00, on by default. 03 renders dark in the light theme | 03, 09b |
| Notes count on home vs More disagree; the bell reads as an alarm (Mira, Ursula, Lea) | One rule: the chip shows whenever any are unread, and More shows the same count. The bell icon is removed (quiet count chip); IMPORTANT gets an amber outline | 02, 08 |
| Insulin default vs mockups; Calculator two taps deep (Tobias, Sabine, Marco, Lea) | The default "Opens: Insulin menu" matches 06a. **Calculator is the first and largest row**, with the hold-Insulin shortcut named. Quick amounts sit below it and only exist after step 6 | 06a, 09b |
| Double tap lands on sheet rows (Joni, Gertrud) | Under the home-button spot the sheets show only text; 400 ms input lockout on every sheet | 06a, 07 |
| A fresh bolus leaves little trace (Joni) | For 15 min the Insulin button reads "1,00 U · 2 min ago" | 06d |
| The countdown rushes; "SMBs paused" feels like guilt; "CHECKED BY AAPS" shouts (Gertrud, Lea, Sabine, Lena) | "Valid until 14:33 · after that: Check again". "The loop holds SMBs while this is open". Sentence-case "Checked by AAPS". The hint is in text2 | 06 |
| Loop line missing during sport; "by automation" for a self-set TT; the ring is invisible (Reto, Dani, Ursula, Gertrud, Lukas, Lena) | The loop line is shown while it says something (also during a TT): "Loop has lowered basal · 0 U/h since 14:20". 07b says "Activity · set by you". The ring is removed | 07b |
| Jargon: IOB, COB, SMB, UAM, "From profile"; ▼ marks read as "falling" (Gertrud, Sandra, Lea, Lena) | "Active insulin", "Active carbs", "AAPS forecast"; the loop line in words first ("Loop is adding insulin"). Insulin marks are drops with "4,2 U". "From profile" removed. The Hypo preset reads "Higher target after a low" | all |
| No "all good" sign; the delta has no basis (Sabine, Gertrud, Jonas, Mira) | The mint word "In range" (the number stays neutral); delta "+0,1 in 5 min" | all |
| Detail taps not discoverable; no 12 h hint; no gridline above 10 (Jonas, Dani, Mira, Marco) | A chevron after the meta line; a "3 h ⌄" chip; a 15 gridline when the axis extends to 18 | all, 02 |
| More → Today unlabelled; Average equals the current value (Mira) | "Today since 00:00 · range 3,9–10", "Insulin so far 21,6 U", "Average 6,8" | 08 |
| Developer text in the setting; "Off by default" next to an ON switch (Sabine, Gertrud, Lena) | Plain setting copy, no key names. Adds "Dark at night", "Today in range" (off) and "AAPS alarms and sounds work exactly as before" | 09b |
| External-link icon on Full AAPS (Lena) | "Full AAPS ›" (stays in the app) | all |
| The comma descender sticks out of the LOW and URGENT LOW block (Jonas) | Block padding fixed | 03, 03b |
| Motivation: time in range on the home screen (Marco) vs hide it (Lena) | Optional "Today in range" line, off by default (owner question) | 09b |

Not changed, with the reason:

- **Stop has no confirm.** Stopping a bolus is always safe, and a confirm would delay it.
- **Target is not hidden during an urgent low (Sandra).** The Hypo TT is a legitimate AAPS action. The preset now says what it does, and the red "Carbs eaten" row is the brightest control.
- **Carbs stay two taps away before sport (Reto).** One more big button would break the minimal brief. More → Carbs, or Carbs eaten when low.

The changed mock-ups were **not** re-tested. The built screens went back to the panel later, round by round:
[Calm home: the build rounds](calm-home-builds.md). The quick amounts and the hold in these mock-ups were not built
then; the insulin flow of build 1611 has its own, designed and tested with its own panel
([insulin flow](insulin-flow.md)).
