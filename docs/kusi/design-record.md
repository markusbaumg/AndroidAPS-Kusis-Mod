# How it is designed: the record

The [README](../../README.md) shows what ships in the current build. This page is the design history behind it: how I
work, the principles, the process with its first concepts, judges and render audits, and the records of each surface.
Every value in a mock-up or render is synthetic, and every tester is one of the
simulated personas (AI), not real people; not a clinical or usability study.
The panels themselves are in [personas](personas/README.md).

- [What I do](#what-i-do), [Principles](#principles), [The process](#the-process) and
  [Honest about the method](#honest-about-the-method)
- [Calm home](#calm-home): the brief, the research, five competing designs, the judges, and the tester panel (its
  personas are in [personas](personas/README.md))
- [Home and lock-screen widget](#home-and-lock-screen-widget): the render audits, with the tests that run them
- [Watch faces](#watch-faces): the state catalogue, the panel rounds and the render harness

## What I do

I build this mod for my own phone and watch, and I care how it feels to live with. I describe what I
want in plain words, often by voice. Then I run the design like a small studio, with AI doing the
drawing and the checking: design teams draw competing alternatives, judges score them, a panel of
simulated testers lives through a day with them, and render audits check every size and both
languages. I pick, install it at a quiet moment, live with it, and come back with the next round.

Calm home started as a few sentences:

> *"A very good AAPS with minimal information, like we did for the watch … Super simple, minimal …
> Review what else I could need …, but don't show them: make them hidden. Start from simple to hard."*

That was the whole brief. Everything in the README grew from briefs like it.

## Principles

- **Glanceable in one second.** The number, its arrow and its age come first, large. Everything else
  is smaller and quieter.
- **One meaning per colour.** Green is in range. Amber is high, or "look soon". Red is low, or "act
  now". The home widget, the lock screen and all three faces share these meanings.
- **Never colour alone.** Every warning also carries a word, a number or a shape: LOW, HIGH, OLD and
  NO DATA, a doubled outline for an urgent low, a strike-through for an old reading.

  <img src="img/colour-never-alone.webp" width="100%"
       alt="Five lock-screen states (HIGH at size M, the others at size S) in colour, in greyscale and as seen with simulated deuteranopia: the words LOW, HIGH and OLD, the doubled outline and the arrows keep them apart where the colours merge">

- **An old value never looks current.** Once a reading is old, it is dimmed or greyed and loses its
  arrow; the lock screen labels it OLD and the faces strike it through. An old low must not look
  current, and an old in-range value must not look safe.
- **Safety states are never hidden.** See [Calm home](../../README.md#calm-home) in the README.
- **Quiet until it matters.** Chips and extra lines appear only when they carry news: the basal chip
  when basal differs from the profile, one extra line on the lock screen, a status slot on the faces
  that is empty most of the time.
- **Display only.** Nothing here doses on its own. Every dose ends in a stock AAPS path: the bolus
  wizard, the stock prepare and commit behind the insulin sheet, the stock watch pre-check and
  confirmation, the existing AAPS dialogs.
- **The language follows the phone.** The widgets use the phone's language for their words, also when
  AAPS itself is set to another one (the widgets always use a decimal comma).

## The process

<img src="img/design-process.webp" width="100%"
     alt="The design process in seven steps: in my words, research, alternatives, judges, simulated testers, render audits and real use, then back to the start for the next round">

**1 · In my words.** A brief in plain language, spoken or typed.

**2 · Research.** For Calm home: three reports (other diabetes apps and platform guidelines, the AAPS 4
code, user needs), drawn from [17 groups of external sources](#research), from
CamAPS FX, Loop and Trio to Material 3, Nielsen Norman Group and work on colour blindness and alarm
fatigue.

**3 · Alternatives.** Never just one design. Calm home started from five competing designs, and later
four looks for the finished screen were all built, so you pick one. The home widget and each watch face
went through several rounds.

**4 · Judges.** Three judges score the alternatives for safety, UX and feasibility, weighted 0.5,
0.3 and 0.2. Safety decides. For Calm home, the design the UX judge liked best lost, partly because it
told the user that a loop suspend means no insulin, which is not true in AAPS 4. The winner then takes
the best ideas of the others, and every declined idea is written down with its reason. One example: a
forecast fan was declined because it looks like a confidence interval that AAPS does not compute. The
[scores, the grafts and the declined ideas](#five-designs-three-judges) are below.

<img src="img/judge-scores.webp" width="100%"
     alt="Judge scores of five competing Calm home designs for safety, UX and feasibility: one-thumb wins with a weighted 8.44 and becomes the base, ahead of calm-number 7.78, glass-halo 7.47, curve-first 6.51 and cards 6.30">

**5 · Simulated testers.** A panel of 15 AI personas (simulated personas (AI), not real people; not a clinical or usability study),
from a loop developer to a 67-year-old with reading glasses, a 19-year-old diagnosed four months ago, a night-shift
paramedic and a tester with deuteranopia. Each one lives through a day with the design, from 07:00 through the night
to a pod error, and scores confidence, ease and calm. For Calm home, 26 of their findings changed the design
([the panel and its changes](personas/calm-home-mockups.md)). The builds went back to the panel too: one round failed
because a tester misread a critical state; the fixed build passed at 7.57 out of 10. The four designs then passed
with a mean confidence of 7.7 to 7.9 each and no critical misreading, and Orbit 8.2 in a five-persona round once it
looked like the watch. Every persona and every panel: [personas](personas/README.md).

**6 · Render audits.** The real code of the widgets and the watch faces is rendered off-device with
Robolectric, which runs Android's framework code on a computer. For the widgets, a checker looks for
any text that is cut, overlapping or touching an edge, down to the last anti-aliased pixel. The home
widget is rendered in 43 states at seven launcher sizes, in German and English and at three font
sizes: **2,107 cases, 0 findings** ([`KusiWidgetLayoutTest`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/KusiWidgetLayoutTest.kt),
[`HomeWidgetClipCheck`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/HomeWidgetClipCheck.kt)); the
old layout had 371 findings in one run (German, normal font size). The lock widget is rendered in 23
states at nine sizes, on a dark and a bright wallpaper, in both languages and at three font sizes:
**2,484 cases, 0 findings**
([`LockWidgetClipAuditTest`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/LockWidgetClipAuditTest.kt)).
The watch faces are drawn in 112 states each, 47 of them always-on, plus 17 states of the bolus picker,
and the harness fails if anything comes within 14 px of the bezel
([`WatchfaceRenderHarness`](../../wear/src/test/kotlin/app/aaps/wear/watchfaces/render/WatchfaceRenderHarness.kt)).
Calm home is rendered in all four designs, in English and German, down to font size 1.3 on the smallest
frame; each frame must also fit without scrolling, carry its safety texts and be lit only when the light
rule says so
([`CalmRedesignRenderTest`](../../kusi/calmhome/src/test/kotlin/app/aaps/kusi/calmhome/ui/CalmRedesignRenderTest.kt)).
A second test lays it out in the app's own text style, also with a wider font, so a label that the phone's
font makes wider is not cut either
([`CalmWideFontTest`](../../kusi/calmhome/src/test/kotlin/app/aaps/kusi/calmhome/ui/CalmWideFontTest.kt)).

<img src="img/widget-clip-audit.webp" width="100%"
     alt="Contact sheet of the clipping audit: the widget at seven launcher sizes, three font sizes and two languages, all passing; next to it one deliberately broken case at 406 × 110 dp, 12 findings: the IOB, KH and TDD values cut off and the calculator pill outside the card, framed in red">

**7 · Real use, and the next round.** I install it at a quiet moment and live with it. What bothers
me becomes the next brief. The home widget went from a dense round with a clock and two bolus buttons
to "Luft", German for air: much more space, no clock, and glass like the Glass face.

<img src="img/home-widget-before-after.webp" width="100%"
     alt="An earlier, denser widget design with a clock, two bolus buttons and week dots, next to the chosen frosted-glass widget Luft at the same moment">

Each watch face went from a first concept to the shipped design over several panel rounds. Calm home's
four designs went through the same loop: my first verdict on the phone was *"The different designs all
look the same?!"*, and the next round made them four clearly different looks. Using that build on the
phone turned up five things: an arrow too close to the digits, the bottom pills too close to the buttons,
a "Full AAPS" label cut by the phone's wider font, an empty band above the "Carbs needed" card, and an
Orbit that was not yet like my watch. The next build answered all five
([what changed and why](calm-home/DESIGN_AND_PLAN.md#1121-build-1609-30-nov-from-the-phone-back-to-the-design)).

<img src="img/watch-concept-to-final.webp" width="100%"
     alt="First concept and shipped design of each face: Halo, size chosen from three variants; Glass, 8 rounds, final panel 8.5 out of 10; Orbit, redesigned, final panel about 8.5 out of 10">

## Honest about the method

> [!NOTE]
> This is AI-assisted design. The testers are simulated personas, not real people, and their panels
> are not a clinical or usability study. The render audits prove that nothing is cut off or overlapping;
> they do not prove that a design is safe. Changes that can affect dosing get their own written review
> and tests (the [dosing reviews](reviews/README.md)), and each one is merged only on my decision. The numbers on
> these pages are backed by the records below and by the [persona panels](personas/README.md).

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

Three panels of five simulated personas lived through one day with the design in seven moments (07:00, 08:00, 11:00,
14:00, 17:00, 03:00 and a pod error) and scored it from 1 to 10: mean confidence 7.2, ease 7.8, calm 7.3. Their
findings led to 26 changes, from labelled status segments and one loop-age rule everywhere to "Dark at night" and
plain words for IOB and COB. All three panels praised the same things, and they were kept: read at the top and act at
the bottom, active insulin and the last bolus directly above Insulin, a big Stop, a filled block for an urgent low and
an outlined tile for a low, strike-through for old data, Full AAPS always one tap away.

The built screens went back to the panel later: one round failed because a tester misread a critical state; the
fixed build passed at 7.57 out of 10. The four designs then passed with no critical misreading, and so did Orbit once
it looked like the watch (build 1609).

Every persona, their scores and findings, the 26 changes and the later rounds are in their own folder,
[personas](personas/README.md): [the mock-up panel](personas/calm-home-mockups.md) and
[the build rounds](personas/calm-home-builds.md). They are
simulated personas (AI), not real people; not a clinical or usability study.

## Home and lock-screen widget

The real widget code is rendered off-device with [Robolectric](https://robolectric.org/) (Android's framework code
running on a computer) and checked for any text that is cut, overlapping or touching an edge, down to the last
anti-aliased pixel.

| Audit | Cases | Result | Test |
|---|---|---|---|
| Home widget | 43 states × 7 launcher sizes × 7 runs (German and English at font scale 1.0, 1.15 and 1.3, and an English app with a German launcher) = **2,107** | **0 findings**; the old layout had 371 findings in the German 1.0 run alone | [`KusiWidgetLayoutTest`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/KusiWidgetLayoutTest.kt), [`HomeWidgetClipCheck`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/HomeWidgetClipCheck.kt) |
| Lock-screen widget | 23 states × 9 sizes × 2 wallpapers × 2 languages × 3 font scales = **2,484** | **0 findings**; 1,010 cases failed on the old code | [`LockWidgetClipAuditTest`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/LockWidgetClipAuditTest.kt) |
| Language | Both widgets in every state, with the phone in de-CH, de-DE, en-US and fr-CH | The words follow the phone, also when AAPS is set to another language | [`KusiWidgetLanguageRenderTest`](../../kusi/widgets/src/test/kotlin/app/aaps/kusi/widget/KusiWidgetLanguageRenderTest.kt) |

Each change behind these numbers is listed with its test in [KUSI_PATCHES.md](KUSI_PATCHES.md).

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
  8.6 three times ([the panel rounds](personas/watch-faces.md)).
- **Render harness.** [`WatchfaceRenderHarness`](../../wear/src/test/kotlin/app/aaps/wear/watchfaces/render/WatchfaceRenderHarness.kt)
  draws the real face code in 112 states on each face, 47 of them always-on, plus 17 states of the bolus picker. It
  fails if anything comes within 14 px of the bezel, if the always-on look shows colour, or if it loses the time.
