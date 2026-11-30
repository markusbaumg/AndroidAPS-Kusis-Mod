# How it is designed: the record

This page backs the numbers in the README's [How it is designed](../../README.md#how-it-is-designed). It is a
short, public summary of the design records of this mod. Every value in a mock-up or render is synthetic, and every
tester is a **simulated persona (AI), not a real person**. The panels are not a clinical or usability study.

- [Calm home](#calm-home): the brief, the research, five competing designs, the judges, the tester panel and what
  it changed
- [Home and lock-screen widget](#home-and-lock-screen-widget): the render audits, with the tests that run them
- [Watch faces](#watch-faces): the state catalogue, the panel rounds and the render harness

## Calm home

An optional, minimal start screen for the phone, **in this build and off by default** (see the
[README](../../README.md#calm-home)). This section records how its design was found, on HTML mock-ups. The
screen as built, with the later rounds (re-panels of the builds, the light rule and the four designs), is in the
[design and build plan](calm-home/DESIGN_AND_PLAN.md).

### The brief

> "A very good AAPS with minimal information, like we did for the watch. An extra start screen you can just enable;
> when you do, it looks totally different. It shows the indicators and the current glucose level, below it the curve,
> and one or two buttons only, very simple, for the insulin. Maybe one thing to set a temporary target. Super simple,
> minimal, iPhone-like, very good and intuitive. Review what else I could need and what other controls I need, but
> don't show them: make them hidden. Start from simple to hard."

### Research

Three reports: other diabetes apps and platform guidelines, the AAPS 4 code, and user needs. The external report
drew on 17 groups of sources:

1. [CamAPS FX user guide](https://a.storyblok.com/f/287658439214273/x/42ef378952/lop_bro_stepbystep_mstr-en.pdf):
   a big value, a trend circle coloured by range, one graph, details behind an "i".
2. [LoopDocs, displays](https://github.com/LoopKit/loopdocs/blob/main/docs/setup/displays.md): a priority-ordered
   status row that is itself the action; a neutral number.
3. [Trio docs, interface](https://github.com/nightscout/trio-docs/blob/main/docs/usage/interface.md): an adjustment
   row that appears only while active.
4. [Omnipod 5 guide](https://www.omnipod.com/sites/default/files/Omnipod_5_Caregiver_Guide_iOs.pdf): a mode word,
   IOB, last bolus, one bolus button.
5. [Tandem](https://www.tandemdiabetes.com/support-center/software-and-apps/tandem-tslim-mobile-app/article/prevent-accidental-boluses):
   protection against accidental phone boluses.
6. [MiniMed app](https://www.minimed.com/en-us/support/product-support/minimed-app/minimed-app-home-screen): the
   banner position shows urgency.
7. [Dexcom G7](https://www.manualslib.com/manual/2576156/Dexcom-G7.html?page=34): a neutral reading between the
   alert levels.
8. [Gluroo](https://gluroo.com/?p=4216): tap the value or IOB for detail.
9. [AAPS docs, AAPS 4 screens](https://androidaps.readthedocs.io/en/latest/DailyLifeWithAaps/AapsScreens.html).
10. [Apple Human Interface Guidelines](https://developer.apple.com/design/human-interface-guidelines/charts): charts,
    colour (never alone), accessibility, sheets and alerts.
11. [Nielsen Norman Group, progressive disclosure](https://www.nngroup.com/articles/progressive-disclosure/): more
    than two levels usually means low usability.
12. [Google, Material 3 Expressive research](https://design.google/library/expressive-material-design-google-research).
13. [Samsung One UI layout](https://developer.samsung.com/one-ui/layout/basic.html): viewing area on top,
    interaction area at the bottom.
14. [Android accessibility](https://developer.android.com/guide/topics/ui/accessibility/apps): 48 dp targets, 4.5:1
    contrast.
15. Colour blindness: [Tidepool, colours and shapes](https://www.tidepool.org/blog/colors-shapes-and-blood-sugars-a-look-into-our-process)
    and [Okabe and Ito's palette](https://jfly.uni-koeln.de/color/).
16. [A 2025 randomised trial](https://pmc.ncbi.nlm.nih.gov/articles/PMC12420987): a plain-language interpretation
    next to the CGM graphic raised correct decisions from 74 % to 85 %.
17. [Alarm fatigue](https://pubmed.ncbi.nlm.nih.gov/38756430/), and
    [Android 16 Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update) for later.

### Five designs, three judges

Five designs were drawn independently. Three judges scored each from 1 to 10 for **safety** (weight 0.5), **UX**
(0.3) and **feasibility** on the AAPS 4 code (0.2).

| Design | The idea in one line | Safety | UX | Feasibility | Weighted |
|---|---|---|---|---|---|
| **one-thumb** | Read at the top, act at the bottom: a fixed thumb zone, one context slot, hold to deliver | **8.5** | 8.3 | 8.5 | **8.44** |
| calm-number | Calm like a weather app: a neutral number, a status capsule, two pills | 7.0 | **8.6** | 8.5 | 7.78 |
| glass-halo | The Halo watch face grown to phone size: an arc around the number, glass surfaces | 7.5 | 7.4 | 7.5 | 7.47 |
| curve-first | The curve is the screen; the number rides the "now" line, with a forecast fan | 6.5 | 6.2 | 7.0 | 6.51 |
| cards | A stack of cards that come forward when they own a problem | 6.0 | 7.0 | 6.0 | 6.30 |

**Safety decided it.** calm-number won on UX, but it told the user that a loop suspend means "no insulin until
then" (in AAPS 4, normal basal continues during a suspend and a bolus is still allowed), it delivered with a plain
tap, and it had no state for a loop that stopped running. one-thumb became the base and took the best ideas of the
others:

- from **calm-number**: the labelled indicator capsule, the calm neutral number, the name "Calm home", and a
  "Viewing only" state for a phone that only follows;
- from **glass-halo**: a loop line that says in words what the loop is doing, a deep urgent fill that does not glare
  at night, a running temp target inside the Target button, a TalkBack alternative to the hold;
- from **curve-first**: the top row is never covered by a sheet, the forecast comes only from AAPS predictions and
  names its source, an expired confirm offers "Check again", and a read-only first build step;
- from **cards**: a one-sentence consequence on the fault banner, and the map of hidden controls as the acceptance
  checklist.

**Declined, with the reason:**

- The forecast fan and the 20-minute cone: both look like a confidence interval that AAPS does not compute.
- "Lowers glucose by about 1.2 mmol/L" on the phone: that is new ISF maths, and AutoISF changes the ISF on every run.
- Fixed-dose buttons on the start screen: a dose would be only two taps away.
- Long-press as the only way to a control.

### Fifteen simulated testers

Three panels of five. Each persona lived through one day with the design in seven moments (07:00, 08:00, 11:00,
14:00, 17:00, 03:00 and a pod error) and scored it from 1 to 10.

| Tester | Age, role | Confidence | Ease | Calm | Main finding |
|---|---|---|---|---|---|
| Jonas | 38, loop developer | 7 | 8 | 7 | The loop age turned amber and red at inconsistent minutes; the forecast curled up in a low |
| Mira | 31, data analyst | 7 | 8 | 8 | Two pod numbers (age and time left); "Today" had no range or period |
| Brigitte | 54, diabetes nurse | 8 | 8 | 7 | "Log carbs" read as paperwork before treatment; no pen-dose path in a pod fault |
| Tobias | 42, looper with two small children | 8 | 9 | 8 | A meal bolus always needed Insulin → Calculator; the light theme glares at night |
| Sabine | 47, one year on AAPS | 6 | 7 | 6 | Capsule numbers without words; "Paused" sounded as if it resumes by itself |
| Gertrud | 67, reading glasses | 6 | 6 | 7 | Read a struck-through 7,1 as 7,4; jargon (IOB, SMB, UAM); the countdown rushed her |
| Lea | 19, diagnosed four months ago | 7 | 7 | 5 | The pod fault shouted in four places; "Hypo" sounded like a treatment |
| Reto | 35, trail runner, daily temp targets | 8 | 8 | 8 | Wanted the loop line while a temp target runs; "Paused" was wrong for a pod fault |
| Dani | 29, night-shift paramedic | 8 | 7 | 7 | Two ages on the stale screen; a forecast in lows; no automatic dark at night |
| Joni | 24, impatient, taps twice | 7 | 9 | 8 | A double tap landed on sheet rows; a short tap on Hold gave no feedback |
| Sandra | 44, partner, no diabetes knowledge | 7 | 7 | 7 | "Quick insulin is off" read as "the insulin is off" |
| Lukas | 40, deuteranopia | 7 | 8 | 8 | Two pauses told apart only by red versus amber; thin rings invisible |
| Ursula | 58, engineer, distrusts automation | 6 | 8 | 7 | What does the pump deliver now? The forecast drew a recovery that had not happened |
| Lena | 33, minimalist designer | 8 | 9 | 8 | Six signals for one pod fault; developer text in the setting |
| Marco | 50, looks for motivation | 8 | 8 | 9 | No time in range on the start screen; Calculator should come first |
| **Mean** | | **7.2** | **7.8** | **7.3** | |

All three panels praised the same things, and they were kept: read at the top and act at the bottom; active insulin
and the last bolus directly above Insulin; no preselected amount and hold to deliver; a big Stop; a filled block for
an urgent low and an outlined tile for a low, which works in greyscale; strike-through and a hollow dot for old data;
Full AAPS always one tap away. (Quick amounts with hold to deliver were later left out of the build: Insulin opens
only the stock AAPS dialogs.)

<details>
<summary><b>The 26 changes after the panel</b></summary>
<br>

| Issue raised by the testers | Change in the final design |
|---|---|
| Capsule numbers without words; pod age and time left mixed up | Labelled segments `Loop` / `Pod … left` / `Sensor … left`; life bars removed |
| The loop age turned amber and red at inconsistent minutes | One rule everywhere: amber from 6 min, red from 15 min |
| The forecast curls upward in a low | Forecast hidden in a low, an urgent low, with old glucose, a late loop, a pod not delivering and a running bolus; renamed "AAPS forecast" |
| A padlock during a user suspend; "Quick insulin is off" read as "insulin off" | "AAPS dialogs only": no padlock; the row says "Loop paused by you until … / Normal basal continues" |
| "Log carbs" read as paperwork; an amber row under a red block | The row takes the urgent tone; the verb is "Carbs eaten", with the amount AAPS posted |
| "Paused" for both a pod fault and a user suspend; many signals for one pod fault | "Paused" only for a user pause; a pod fault is "Stopped", with one banner and one row |
| No pen-dose path during a pod change | "Record pen dose" in the pod-fault row (the stock Insulin dialog, record only) |
| A calm green number during a pod fault | Arrow and dot turn grey, no "In range"; Target locked; active insulin "as reported before" |
| Two or three ages on the stale screen; a struck 7,1 read as 7,4 | One age; the clock time of the last reading; a smaller grey number with a red strike and more space |
| What does the pump deliver now? | The loop line states it: "Pump: temp basal … until …, then normal basal" |
| "BG check" suggests that the phone measures | Removed from the stale row; one verb, "Open Juggluco" |
| The light theme glares at 03:00 | "Dark at night" from 22:00 to 07:00, on by default |
| The notes count on the start screen and in More disagree; the bell reads as an alarm | One rule for the count; a quiet count chip instead of the bell |
| The Calculator is two taps deep | Calculator is the first and largest row of the Insulin menu |
| A double tap lands on sheet rows | Only text under the home-button spot; a 400 ms input lock on every sheet |
| A fresh bolus leaves little trace | For 15 min the Insulin button reads "1,00 U · 2 min ago" |
| The countdown rushes; "SMBs paused" feels like guilt; "CHECKED BY AAPS" shouts | "Valid until … · after that: Check again"; "The loop holds SMBs while this is open"; sentence case |
| The loop line is missing during sport; the temp-target ring is invisible | The loop line stays while it says something; "Activity · set by you"; the ring removed |
| Jargon: IOB, COB, SMB, UAM | "Active insulin", "Active carbs", "AAPS forecast"; the loop line in words first |
| No "all good" sign; the delta has no basis | The word "In range" (the number stays neutral); "+0,1 in 5 min" |
| Detail taps are not discoverable | A chevron after the meta line; a "3 h" chip; a gridline when the axis grows |
| "Today" is unlabelled; the average equals the current value | "Today since 00:00 · range 3,9–10", insulin so far, average |
| Developer text in the setting | Plain setting copy; "AAPS alarms and sounds work exactly as before" |
| An external-link icon on Full AAPS | "Full AAPS ›" (it stays in the app) |
| The comma descender sticks out of the low block | Block padding fixed |
| Time in range on the start screen (one tester wants it, another does not) | An optional "Today in range" line, off by default |

Not changed, with the reason:

- **Stop has no confirm.** Stopping a bolus is always safe, and a confirm would delay it.
- **Target stays available during an urgent low.** The hypo temp target is a legitimate AAPS action; the preset now
  says what it does, and the red "Carbs eaten" row is the brightest control.
- **Carbs stay two taps away before sport.** One more big button would break the minimal brief.

These mock-ups were not re-tested. The built screens went back to the panel later: one round failed because a tester
misread a critical state; the fixed build passed at 7.57 out of 10. The four designs of the final build then passed
with a mean confidence of 7.7 (Family), 7.9 (Halo), 7.7 (Glass) and 7.9 (Orbit), with no critical misreading.
After Orbit became like the watch (build 1609), a five-persona round of the panel gave Orbit 8.2, Halo 7.9, Family 7.7 and Glass 7.7, again
with no critical misreading ([design plan §11.17](calm-home/DESIGN_AND_PLAN.md#1117-build-1609-30-nov-from-the-phone-back-to-the-design)).

</details>

## Home and lock-screen widget

The real widget code is rendered off-device with [Robolectric](https://robolectric.org/) (Android's framework code
running on a computer) and checked for any text that is cut, overlapping or touching an edge, down to the last
anti-aliased pixel.

| Audit | Cases | Result | Test |
|---|---|---|---|
| Home widget | 43 states × 7 launcher sizes × 7 runs (German and English at font scale 1.0, 1.15 and 1.3, and an English app with a German launcher) = **2,107** | **0 findings**; the old layout had 371 findings in the German 1.0 run alone | [`KusiWidgetLayoutTest`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/KusiWidgetLayoutTest.kt), [`HomeWidgetClipCheck`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/HomeWidgetClipCheck.kt) |
| Lock-screen widget | 23 states × 9 sizes × 2 wallpapers × 2 languages × 3 font scales = **2,484** | **0 findings**; 1,010 cases failed on the old code | [`LockWidgetClipAuditTest`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/LockWidgetClipAuditTest.kt) |
| Language | Both widgets in every state, with the phone in de-CH, de-DE, en-US and fr-CH | The words follow the phone, also when AAPS is set to another language | [`KusiWidgetLanguageRenderTest`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/KusiWidgetLanguageRenderTest.kt) |

Each change behind these numbers is listed with its test in [KUSI_PATCHES.md](../../KUSI_PATCHES.md).

## Watch faces

- **One state model.** A catalogue of 120 states (65 that every face must design, 30 that it should, 25 nice to
  have) is the shared contract of the three faces. Its derived signals (the age of a reading, its range, the trend,
  the loop's health, the link to the phone) live in one shared helper,
  [`FaceState`](../../wear/src/main/kotlin/app/aaps/wear/watchfaces/common/FaceState.kt), so Halo, Glass and Orbit
  can never disagree about what is happening.
- **Native faces.** Each face is its own watch-face service drawn on the canvas, not a custom-watchface package: that
  format cannot do the bolus tap, a separate always-on design or the IOB arc.
- **Panel rounds.** Halo's size was chosen from three variants. Glass went through eight rounds; the final panel gave
  it 8.5 out of 10 three times. Orbit was redesigned and ended at 8.5, 8.6 and 8.5. The bolus confirm screen scored
  8.6 three times.
- **Render harness.** [`WatchfaceRenderHarness`](../../wear/src/test/kotlin/app/aaps/wear/watchfaces/render/WatchfaceRenderHarness.kt)
  draws the real face code in 112 states on each face, 47 of them always-on, plus 17 states of the bolus picker. It
  fails if anything comes within 14 px of the bezel, if the always-on look shows colour, or if it loses the time.
