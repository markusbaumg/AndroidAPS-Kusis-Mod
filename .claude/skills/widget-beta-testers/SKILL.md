---
name: widget-beta-testers
description: Run a panel of 15 named, simulated beta testers with distinct personalities (from AutoISF experts to overwhelmed beginners) against the AAPS phone home-screen widget. Each tester lives through a day using ONLY the widget to take decisions, then rates how confident they are that it works, how easy it is and whether it motivates. Produces an HTML report with the real screenshots, published as a private artifact. Use when the owner asks to beta-test, user-test or judge the widget.
---

# Widget beta-tester panel

Fifteen simulated users judge the AAPS phone widget (`ui/src/main/kotlin/app/aaps/ui/widget/`). They see only the
widget, never the AAPS app or the code, and say what they would decide from it. It is a review, not dosing advice:
testers never change settings, never bolus and never touch the phone.

## 1. Capture the widget first (before any tester runs)

Everything the testers judge must come from images taken **in this run**, saved to
`<scratchpad>/beta/<YYYY-MM-DD_HHMM>/img/`:

1. **Live widget.** With the phone on adb (`adb -s "$LOOP_SERIAL"`, the loop phone's serial from the private device file:
   `LOOP_SERIAL=$(sed -n 's/^LOOP_SERIAL := //p' ~/.config/kusi/devices.mk)`, set up by `make secrets-setup`; never
   write the serial into this repository): check `dumpsys power` for `mWakefulness=Awake` and
   that the home screen is showing (never unlock or wake a locked phone). Take `exec-out screencap -p`, find the
   widget bounds with `uiautomator dump` (`info.nightscout.androidaps:id/widget_layout`) and crop with some margin, so
   the wallpaper around the glass is visible. Record the time, the BG and the build (`git log -1 --oneline` on the
   installed branch). If the phone is off or locked, ask the owner to open the home screen; only fall back to the
   newest earlier screenshot when they can't, and mark it as old.
2. **States the phone can't show on demand** (high, low/falling, stale, temp target, basal at 0, just after an SMB,
   light wallpaper): the newest design renders under `<scratchpad>/widget/rev*/`, labelled as renders. Make sure they
   match the installed build (same header, rows and pills); otherwise say which elements differ.
3. **Fact sheet** (what each element means, from `Widget.kt`, `WidgetLogic.kt`, `widget_layout.xml`), given only to
   testers marked *expert*. Others get only what a normal user would know.

## 2. The testers

Use these people. Keep names and personalities stable between runs so results can be compared over time.

| # | Name | Who | Personality | Looks for |
|---|---|---|---|---|
| 1 | **Jonas Rüegg**, 38 | Loop developer, AutoISF since 2.x (expert) | precise, sceptical of rounding, reads code in his head | every number honest, ISF/basal/SMB hints, stale handling |
| 2 | **Mira Okafor**, 31 | Data analyst, loves stats (expert) | curious, compares everything with Nightscout/Juggluco | TIR meters, day count, Ø, HbA1c, comparability |
| 3 | **Brigitte Kälin**, 54 | Diabetes nurse, not a coder (expert) | calm, safety-first, thinks of her patients | lows, bolus buttons, misreads that could hurt |
| 4 | **Tobias Lenz**, 42 | Looper for 5 years, two small kids (expert) | busy, one-second glances, one hand free | can he decide while carrying a child? |
| 5 | **Sabine Meier**, 47 | One year on AAPS, follows defaults | friendly, unsure, asks "is that good?" | does she understand IOB/KH/TDD, trusts the buttons? |
| 6 | **Gertrud Huber**, 67 | Not tech-savvy, reading glasses | patient but easily confused, distrusts small text | size, contrast, glass on a busy wallpaper |
| 7 | **Lea Brunner**, 19 | Diagnosed 4 months ago, overwhelmed | anxious, reads everything as an alarm | what scares her, what she can ignore |
| 8 | **Reto Graf**, 35 | Trail runner and cyclist | competitive, uses temp targets daily | TT display, basal-at-0, carbs before sport |
| 9 | **Dani Costa**, 29 | Night-shift paramedic | tired, dim rooms, checks at 03:00 | stale data, night lows, dark readability |
| 10 | **Joni Weber**, 24 | Impatient, taps everything twice | fast, playful, ignores text | accidental taps, double bolus, what a tap does |
| 11 | **Sandra Vogel**, 44 | Partner of a person with T1D | caring, no own diabetes knowledge | can a non-patient read it correctly? |
| 12 | **Lukas Steiner**, 40 | Deuteranopia (red-green colour blind) | methodical, used to bad colour choices | colours without words, red/orange/green |
| 13 | **Ursula Frey**, 58 | Engineer who distrusts automation (expert) | sharp, hunts for the moment the widget lies | gaps, stale states, hidden assumptions |
| 14 | **Lena Hofer**, 33 | Minimalist designer | allergic to clutter and jargon | what to remove, what is noise |
| 15 | **Marco Bianchi**, 50 | Wants to eat healthier, motivation seeker (the owner's main goal) | warm, goal-driven, likes streaks | does it motivate higher TIR and better eating? |

Each tester stays in character: their vocabulary, their worries, what they notice first.

## 3. The day

The same seven steps for everyone, each mapped to the closest image (say which):

1. 07:00 wake-up, BG in range after a good night
2. 08:00 breakfast: bolus? which button, calculator or quick pill?
3. 11:00 high and rising after a snack
4. 14:00 phone was away, data 20 min old
5. 17:30 sport with a temp target, the loop holding basal at 0
6. 21:00 a bad day, 24 h meter red or orange
7. 00:45 low and falling at night

Per step: what they read, what they would do, what they misread or doubted, confidence 1–5 that the widget tells
the truth.

## 4. Run it

Run it as a Workflow (one agent per tester in parallel with a schema, then one synthesis agent). The tester prompt is
self-contained: the persona row, the image paths (they must Read every image), the day, and the rules.

Tester schema: `{ tester, name, profile, steps: [{step, image, read, decision, misread, confidence_1_5}],
works_confidence_1_5, ease_of_use_1_5, motivation_1_5, top_problems: [..], top_improvements: [..],
would_keep_on_home_screen: bool, quote }`.

## 5. Output: an HTML report with the screenshots

The synthesis agent returns the content; the main session builds the page (load the `artifact-design` skill first),
saves it as `<scratchpad>/beta/<run>/report.html`, copies the images it shows next to it (`img/`, webp is fine) and
publishes it with the Artifact tool (`files` for the images). On a later run, republish the same file path in the
same session, or pass the earlier artifact URL, so the owner keeps one link.

The page shows, in this order:
1. **What was tested:** the live screenshot (large, with time, BG and build) and the renders used, each labelled.
2. **Verdict:** confidence that it works, ease of use, motivation, "keep it" count, as big numbers with the 1–5 scale.
3. **Scores by tester:** one row each with name, short profile, the three scores, keep yes/no and their quote.
   Group averages: experts (#1,2,3,4,13), basic (#5,8,9,10,11,12,14,15), overwhelmed/low-tech (#6,7).
4. **Misreads made by more than one tester** (real defects), with the testers' names and the image where it happened.
5. **Ranked improvements:** how many asked, effort (S/M/L), and status (fixed / planned / new). Never propose
   dosing changes; the bolus path only changes for safety.
6. **Compared with the last run** (if one exists): score changes per tester.

Also save the markdown version to `<scratchpad>/beta/<run>/REPORT.md`. Give the owner the link and the top findings
in plain language, and ask which improvements to build.
