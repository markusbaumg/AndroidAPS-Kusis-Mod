# External research: minimal, glanceable AID / CGM home screens

Role: external researcher for the "Simple Home" start screen (optional alternative start screen for the
kusi AAPS 4 build). Date: 28 Nov 2026. All facts below are taken from the cited sources; everything marked
**Recommendation** or **Synthesis** is my own conclusion for this project and is not a source claim.

Scope: Loop, Trio/iAPS, Omnipod 5, Tandem Mobi / t:slim X2, CamAPS FX, Medtronic MiniMed app, Dexcom G7,
FreeStyle Libre 3, Sugarmate, Gluroo, xDrip+/Juggluco, AAPS itself (baseline); Apple HIG and Apple first-party
apps, Material 3 Expressive, Samsung One UI, Android accessibility / Live Updates; accessibility, colour-blind
safety, alarm and attention patterns.

---

## 0. TL;DR: twelve takeaways for the designers

1. **The closest commercial match to the owner's idea already exists: CamAPS FX.** Its home screen is a big
   glucose number, a trend circle coloured by range, a single glucose graph, **two mode buttons (Boost,
   Ease-off)** and an Auto-mode bar whose **whole background colour is the loop state** (green = running,
   orange = starting/attempting). Everything else (IOB, infusion rate, reservoir, battery, last pump contact,
   last sensor value) sits behind one "i" icon, the detailed insulin graph sits behind rotating to landscape,
   and the rest is in a side menu. ([CamAPS FX step-by-step guide, pp. 18-29](https://a.storyblok.com/f/287658439214273/x/42ef378952/lop_bro_stepbystep_mstr-en.pdf))
2. **Every serious loop UI has the same three-zone skeleton**: status/HUD on top, one graph in the middle,
   a short action bar at the bottom (Loop, Trio, iAPS, Omnipod 5, MiniMed, CamAPS). Simple Home should keep
   that skeleton and simply strip each zone down.
3. **Loop's "Status Row" is the best single pattern for a minimal screen**: one line under the HUD that shows
   only the highest-priority message, in a fixed priority order (bolus in progress > insulin suspended > no
   recent glucose > override > pre-meal), and **the line itself is the action** (tap to cancel bolus, tap to
   resume, tap to enter a fingerstick). ([LoopDocs Displays](https://github.com/LoopKit/loopdocs/blob/main/docs/setup/displays.md))
4. **Loop-state indicators are standardised across apps**: green ≤5 min since last loop, yellow 5-15 min
   (Loop) or 6-10 min (Trio), red beyond; open loop is drawn as a *different shape* (Loop: ring with a gap),
   not just a different colour. ([LoopDocs](https://github.com/LoopKit/loopdocs/blob/main/docs/setup/displays.md),
   [Trio docs](https://github.com/nightscout/trio-docs/blob/main/docs/usage/interface.md))
5. **Stale glucose must look stale**: Loop replaces the value with three dashes after 15 min and stops the
   prediction; the status row then says "No Recent Glucose, Tap to Add". Omnipod 5 shows "Limited" after
   20 min without CGM values. ([LoopDocs](https://github.com/LoopKit/loopdocs/blob/main/docs/setup/displays.md),
   [Omnipod 5 technical guide via search](https://www.omnipod.com/sites/default/files/Omnipod-5_iPhone-Technical-User-Guide_US_English.pdf))
6. **Hide by tap-depth, not by deleting**: Apple's rule for hidden menus is "Always make context menu items
   available in the main interface, too", and NN/g warns that more than two disclosure levels "typically have
   low usability". So: visible (level 0) → one tap/sheet (level 1) → full AAPS (level 2). No deeper.
   ([Apple HIG Context menus](https://developer.apple.com/design/human-interface-guidelines/context-menus),
   [NN/g Progressive disclosure](https://www.nngroup.com/articles/progressive-disclosure/))
7. **Never hide what a visible button depends on.** Loop shows Active Carbs and Active Insulin *above* the
   prediction on the bolus screen; Omnipod 5 puts IOB and Last Bolus on the home Dashboard next to the Bolus
   button; Trio puts IOB/COB right under the glucose bobble. IOB belongs on Simple Home if an insulin button
   is there. ([Loop bolus docs](https://loopkit.github.io/loopdocs/operation/features/bolus/),
   [Omnipod 5 caregiver guide](https://www.omnipod.com/sites/default/files/Omnipod_5_Caregiver_Guide_iOs.pdf))
8. **A running bolus is always on screen with its cancel control** (Loop status row, Trio adjustment row with
   ×, CamAPS 5-second countdown with Cancel before delivery). Active temp targets / boosts also show as a
   banner with remaining time and a cancel × (Trio, CamAPS).
9. **Temp target = one or two preset modes**, not a numeric editor, on the simple surface: CamAPS
   Boost/Ease-off (duration 10 min-12 h / 23 h 59 min, "now or later"), Omnipod 5 Activity (fixed 150 mg/dL,
   1-24 h), Loop Pre-Meal (1 h or until carbs). ([CamAPS guide](https://a.storyblok.com/f/287658439214273/x/42ef378952/lop_bro_stepbystep_mstr-en.pdf),
   [Omnipod Activity tips](https://omnipod.com/hcp/blog/tips-guidelines/activity-feature-tips))
10. **Colour is never the only cue.** Apple: "Avoid relying solely on color..."; Tidepool dropped red/green
    after users called it "judgmental and alarming" and because "over 10% of men are color blind"; Loop keeps
    the glucose number neutral (black/white) and colours only the arrow, except ≤3,0 mmol/L which turns red.
    ([Apple HIG Color](https://developer.apple.com/design/human-interface-guidelines/color),
    [Tidepool](https://www.tidepool.org/blog/colors-shapes-and-blood-sugars-a-look-into-our-process))
11. **Big, heavy, few** is measurably faster: Google's M3 Expressive eye-tracking found key elements spotted
    "up to four times faster" and erased age effects for 45+ users; Apple asks for "large, heavier-weight
    text" for glanceable surfaces. But "No amount of emotion can compensate for a lack of clarity", and a
    "strong minority" prefer calmer variants. ([Google Design](https://design.google/library/expressive-material-design-google-research),
    [Apple HIG Live Activities](https://developer.apple.com/design/human-interface-guidelines/live-activities))
12. **Alarm fatigue is a real discontinuation driver** (nightly alarms rose from ~3,3 to ~5,4 after switching to
    automated mode in a youth study; reviews call alarm fatigue the most common cause of stopping technology).
    Simple Home should *calm* the routine view and *escalate* only true safety states.
    ([PubMed 38756430](https://pubmed.ncbi.nlm.nih.gov/38756430/),
    [PMC12731774](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC12731774/))

---

## 1. Product survey: what each shows first, what it hides, what to copy

### 1.1 Loop (iOS, DIY) — the reference for status semantics
Source: [LoopDocs Displays (current, GitHub)](https://github.com/LoopKit/loopdocs/blob/main/docs/setup/displays.md),
[Loop 2 displays](https://itsmojo.github.io/loopdocs/operation/loop-settings/displays),
[Bolus](https://loopkit.github.io/loopdocs/operation/features/bolus/),
[Notifications](https://loopkit.github.io/loopdocs/operation/features/notifications).

- **First screen**: HUD with exactly 3 icons: Glucose (left), Loop status (middle), Pump status (right).
  Under them the **Status Row**. Then charts (glucose + prediction, active insulin, insulin delivery, active
  carbs). Toolbar at the bottom: Meal Entry, Pre-Meal, Bolus, Overrides, Settings.
- **Loop icon**: green = closed loop and a cycle completed in the last 5 min; yellow = 5-15 min ("not
  unusual ... a few per day"); red = >15 min, troubleshoot, and the glucose or pump icon then also shows an
  alert graphic. **Open loop = circle with a gap at the top** (shape change, same colour code). The icon pulses
  slightly while talking to the pump. Tap = modal with time of last cycle and explanation.
- **Glucose icon**: value only shown if <15 min old; otherwise **three dashes** and the prediction stops.
  Colour code: ≤3,0 mmol/L value turns **red**; otherwise the number stays black/white and only the **trend
  arrow** is coloured (yellow 3,1-4,4; blue 4,4-11,0; yellow ≥11,1).
- **Pump icon**: basal delta vs schedule ("+0.0 U"), reservoir graphic; alert states as words + glyph:
  "No Insulin" (red !), "No Pod", "Insulin Suspended" (yellow pause), "Manual Basal", "No Data" (>15 min no
  pump contact, red !). Tap = pump settings.
- **Status Row** (single line, priority ordered, tappable): Starting Bolus → "Bolused x of y U" (tap =
  cancel) → Canceling → "Insulin Suspended, Tap to Resume" → "No Recent Glucose, Tap to Add" (opens
  fingerstick/bolus) → Override name + until time (tap = edit) → Pre-meal + until time. Docs warn: keep the
  phone locked during a bolus "to ensure you do not accidentally cancel a bolus".
- **Bolus screen**: Active Carbs and Active Insulin shown above the prediction graph; graph updates live with
  the entered dose; recommendation limited by Glucose Safety Limit; a modal "Bolus Recommendation Updated"
  appears if a new CGM value arrives while on the screen. Bolus and therapy settings are protected by Face ID /
  fingerprint / passcode ([therapy settings](https://loopkit.github.io/loopdocs/loop-3/therapy-settings)).
- **Landscape** hides the HUD and shows longer history.
- **Copy**: 3-icon HUD; status-row priority list with the row itself as the action; gap-ring for open loop;
  dashes for stale; neutral number + coloured arrow; "Bolus Recommendation Updated" refresh guard.
- **Avoid**: four stacked charts (too much for Simple Home).

### 1.2 Trio (iOS, oref-based, closest algorithm relative of AAPS)
Source: [Trio docs, usage/interface.md](https://github.com/nightscout/trio-docs/blob/main/docs/usage/interface.md);
older iAPS: [iAPS interface](https://iaps.readthedocs.io/en/main/operate/interface.html).

- **Four sections**: Current Status | Graph & History | Adjustment Status | Action Buttons.
- **Current Status**: centred "bobble" with glucose, minutes since reading, delta, trend arrow.
  **Long-press the bobble = snooze CGM alerts.** Right of it: loop status + time since last loop + 4-hour
  forecast. **Pull down the status area = force a loop cycle.** Below: IOB, COB, adjusted basal.
- **Loop indicator**: green ≤5 min, yellow 6-10 min, red 10+ min, grey = no data.
- **Graph**: CGM points, boluses/SMBs, carbs, TT/override bars; option of a "Cone of Uncertainty" (one
  simplified band instead of oref's 4 prediction lines: IOB/ZT/COB/UAM); default 6 h, 4/6/12/24 selectable.
  Static range colours: above range orange `#fe9607`, in range green `#35c759`, below range red `#ff3131`;
  or "dynamic" colouring by distance to target.
- **Adjustment Status row** (only when something runs): bolus in progress with ×, active override with ×,
  active temp target with ×; otherwise a neutral "no active adjustment".
- **Tab bar (5)**: Main, History, **Carb & Bolus Entry (centre +)**, Adjustments (Overrides + Temp Targets,
  presets, start now/later), Settings.
- **Copy**: the cone of uncertainty as the *one* prediction visual for a minimal graph; the adjustment row
  that appears only when needed, each with ×; long-press-to-snooze; one centre "+" for treatments.

### 1.3 Omnipod 5 (Insulet app, iPhone + Android controller)
Sources: [Caregiver guide iOS](https://www.omnipod.com/sites/default/files/Omnipod_5_Caregiver_Guide_iOs.pdf),
[iPhone technical user guide](https://www.omnipod.com/sites/default/files/Omnipod-5_iPhone-Technical-User-Guide_US_English.pdf),
[Activity feature tips](https://omnipod.com/hcp/blog/tips-guidelines/activity-feature-tips),
[Insulet iPhone app release](https://investors.insulet.com/news/news-details/2024/Omnipod-5-App-for-iPhone-Now-Fully-Available-in-the-United-States/default.aspx).
(Full guides exceed the fetch limit; details below come from search excerpts of those guides.)

- **Home screen**: sensor graph, sensor glucose value + trend arrow, current system mode (upper right),
  tab views **Dashboard / Insulin / Pod Info**, pod status icon, **IOB, Last Bolus, Bolus button**, menu,
  history button.
- **Mode word as status**: "Automated", "Automated: Limited" (shown after 20 min without CGM values at the
  pod, or after an Automated Delivery Restriction alarm; alarm after 60 min), "Activity", "Manual".
- **Activity** (their temp target): only in Automated Mode, target fixed at 150 mg/dL, automated delivery
  reduced, 1-24 h in 1-h steps; a correction bolus during Activity still uses the normal target.
- **Hidden in menu**: bolus settings, pause/resume insulin, switch mode, pod change, etc.
- **Copy**: a **mode word** next to the glucose ("Automated / Limited / Activity / Manual") is more readable
  than an icon alone; IOB + last bolus adjacent to the bolus button; temp target as a named mode with a
  duration only.

### 1.4 Tandem Mobi / t:slim X2
Sources: [Tandem mobile apps](https://www.tandemdiabetes.com/products/software-apps/mobile-apps),
[Prevent accidental boluses](https://www.tandemdiabetes.com/support-center/software-and-apps/tandem-tslim-mobile-app/article/prevent-accidental-boluses),
[Mobi Control-IQ quick reference](https://www.tandemdiabetes.com/docs/default-source/quick-reference/quick-reference-control-iq-tandem-mobi-ml-1012939_a.pdf),
[t:slim X2 manual: screen lock](https://manualslib.com/manual/1593857/Tandem-T-Slim-X2.html?page=24),
"Tandem Mobi user usability report" (non-official, a third-party document).

- App: request, stop and cancel a bolus; Control-IQ status icon on Home. **Every phone bolus requires
  identity verification (passcode, Face ID or fingerprint).**
- Pump: unlock by tapping **1-2-3 in sequence**; after three taps on non-active areas the screen turns off
  "to prevent accidental button presses"; the pump returns to the lock screen after a bolus or temp basal.
- A user usability report criticises that glucose is visible only on Home and Bolus, and that the app
  reopens on the last screen instead of Home; it proposes a persistent top bar (glucose, IOB, Control-IQ
  state, battery, units left). (User opinion, not an official spec.)
- **Copy**: deliberate-input guards for insulin (biometric or deliberate gesture), "return to Home after
  inactivity", persistent glucose/IOB on every simple-mode sheet.

### 1.5 CamAPS FX (mylife Loop / YpsoPump, Dana, Libre 3) — the closest match to the request
Source: [mylife "Step by Step to myLoop" guide](https://a.storyblok.com/f/287658439214273/x/42ef378952/lop_bro_stepbystep_mstr-en.pdf)
(read pp. 18-35), [AGDT fact sheet (DE)](https://diabetes-technologie.de/wp-content/uploads/2025/11/AID-CamAPS-FX_steckbrief_251106.pdf).

- **Home (portrait)**: large glucose value (e.g. "5.7 mmol/L"), a **round trend indicator whose colour is
  the range** (grey arrow = in range, **red** circle = below low alert, **yellow** circle = above high alert),
  a small "personal target active" icon, one sensor-glucose graph with the 3,9-10,0 band, **two equal
  buttons "Boost" and "Ease-off"**, and an **Auto mode bar with an On/Off switch**. Bottom nav: Home,
  Bolus calculator (knife-and-fork), Calibration.
- **Whole-screen state colour**: during start-up the screen turns **orange** ("attempting"), and "as soon as
  Auto mode is activated, the background color turns green". A purple "CamAPS Liberty" badge is greyed when
  not working.
- **Hidden behind "i"** (Additional information): active insulin from bolus calculator, current infusion
  rate, reservoir, pump battery, last time connected to pump, last time sensor glucose received, average
  glucose today/yesterday, insulin today/yesterday.
- **Detailed graph = rotate to landscape** (insulin delivery steps, Boost/Ease-off spans, meals, boluses,
  Auto-mode status bar).
- **Boost / Ease-off**: tap → enter duration (Boost 10 min-12 h 59 min, Ease-off 10 min-23 h 59 min) → Now
  or Later → Confirm. While active: a **blue banner with remaining time and a × to cancel** sits above the
  Auto-mode bar. Can be scheduled up to 24 h ahead ("Set Ease-off for your evening gym session while packing
  your kit in the morning").
- **Bolus**: calculator → Next → Deliver → **5-second countdown with a big Cancel** before delivery starts.
- **Menu (side drawer)**: Add meal (carbs without insulin: meal/snack, hypo treatment, slowly absorbed meal),
  Alerts, Share, Statistics, pump/sensor info, Settings, About, Account, Help, stop/start sensor.
- **Alerts**: snooze all up to 2 h, but **Urgent low cannot be turned off and still sounds when snoozed or
  muted**.
- **Copy**: almost everything. Two equal-weight mode buttons; whole-surface loop-state colour; one "i" for
  pump/sensor facts; landscape for detail; 5-s cancellable countdown; banner-with-× for active modes;
  "now or later" scheduling; non-silenceable urgent low.
- **Watch out**: CamAPS hides IOB behind "i" (their IOB excludes algorithm insulin anyway). For AAPS with
  SMBs, IOB must stay visible next to the insulin button (see section 6).

### 1.6 Medtronic MiniMed app (780G / Simplera)
Source: [MiniMed app Home screen](https://www.minimed.com/en-us/support/product-support/minimed-app/minimed-app-home-screen),
[app icons](https://www.minimed.com/en-us/support/product-support/minimed-app/minimed-app-icons),
[SmartGuard](https://origin.medtronicdiabetes.com/node/1566).

- Home: device status icons (sensor, pump) with a **badge number = number of actions needed** (explicitly
  "does not indicate that anything is wrong"); five icon states (no action, action soon, action now, no
  communication, open alert requiring action); **status banners: above the device icons = alerts that need a
  response; below = status information**; SG value + trend arrows; SmartGuard **blue shield** replaces the
  suspend icon; active insulin; trend graph with green 70-180 band and event icons; one **Action button**
  (bolus, temp target, temp basal, suspend/resume, log event); bottom bar Home, Devices, Action, Settings,
  Alerts.
- **Time in range hidden behind a left swipe** on the therapy status card.
- **Copy**: the *position* of a banner encodes its urgency (above = act, below = info); "number of actions
  needed" badge as a calm, non-alarm way to show maintenance (pod/sensor age); single Action button that fans
  out into all treatments.

### 1.7 Dexcom G7 app
Sources: [G7 walkthrough](https://dexcom.com/en-us/all-access/dexcom-cgm-explained/g7-walkthrough),
[G7 user manual (reading colours)](https://www.manualslib.com/manual/2576156/Dexcom-G7.html?page=34),
[G7 how it works](https://www.dexcom.com/en-au/dexcom-g7/how-it-works),
[recommended iPhone settings](https://dexcom.com/en-au/faqs/what-are-the-recommended-dexcom-g7-iphone-settings).

- Home: reading inside a circle with the trend arrow on the circle, graph (3/6/12/24 h), a Clarity summary.
- Reading colour: **red** = Low, Urgent Low Soon, Urgent Low; **yellow** = High; **white** = between
  alert levels (neutral, not green).
- **Urgent Low Soon** = predictive warning ~20 min ahead of an urgent low (3,1 mmol/L). Critical alerts
  (Urgent Low Soon, Sensor Failure) play even with mute/DND; "Silence All" up to 6 h still shows visual
  notifications. Widget shows reading + arrow + graph and an Urgent Low / Urgent Low Soon banner.
- **Copy**: neutral in-range colour; predictive-low as its own named state; banner on the widget for the
  only two states that matter at a glance.

### 1.8 FreeStyle Libre 3 app
Sources: [Abbott UK: Information at a glance](https://www.freestyle.abbott/uk-en/products/connected-care/freestyle-libre-3-app.html),
[Libre 3 Plus getting-started brochure (via search)](https://www.freestyleprovider.abbott/content/dam/adc/freestyle/countries/us-en/documents/Brochure_FreeStyleLibre_3_Plus_Getting_Started_Guide.pdf).

- Home: up-to-the-minute reading, trend arrow, continuous 12-hour graph, updates every minute.
- The brochure says **the reading determines the background colour at the top of the screen** (green in
  target; yellow/orange between target and limits; orange high; red low). The brochure table was garbled in
  extraction, so treat the exact yellow/orange split as uncertain.
- **Synthesis**: the owner's sensor already updates every minute; a 1-min source means "stale" can be
  detected much earlier than the 15-min convention of 5-min CGMs (see section 6.4).

### 1.9 Sugarmate (Tandem) and Gluroo
Sources: [Sugarmate App Store](https://apps.apple.com/us/app/sugarmate/id1111093108),
[Dexcom: Sugarmate](https://www.dexcom.com/en-us/partnerships/digital-health-apps/sugarmate),
[Gluroo Dec 2024 release: HUD](https://gluroo.com/blog/releases/gluroo-dec-2024-feature-release-better-charts-heads-up-display-daily-view-and-health-care-provider-support/),
[Gluroo Apr 2025 release](https://gluroo.com/?p=4216).

- Sugarmate: 30+ customisable tiles, bedside display "designed to be easy to read", colour themes, readings
  in the car via calendar trick. (Tile walls are the opposite of minimal; the *bedside* mode is the relevant
  idea.)
- Gluroo **Heads-Up Display**: opens automatically when the phone is plugged in with Gluroo open; reading
  "big and bold in the center", chart at the bottom, **device expiry list above the reading** ("CGM Thu 1p"),
  COB + IOB, last meal photo. Built "to show all the relevant status in one simple format".
- Gluroo Apr 2025 **removed status tabs** ("functionality remains"): IOB/FOB detail = tap the pill top-left,
  chart detail = tap the glucose value, devices moved to the menu. **Trend arrow coloured by whether the
  trend is good for the current value**: green = in range and steady; orange/yellow = high-in-range and not
  yet falling; red = above range and moving the wrong way.
- **Copy**: "tap the number for detail, tap the pill for IOB detail" instead of tabs; an auto-shown
  bedside/charging variant; arrow colour that encodes "is this trend OK for this value".

### 1.10 xDrip+ and Juggluco (Android companions the owner knows)
Sources: [Juggluco README](https://github.com/j-kaltes/Juggluco/), [xDrip+ number icon](https://navid200.github.io/xDrip/docs/Display/NumIconNotifArea.html).

- Juggluco: home-screen widget, **floating glucose above other apps**, spoken values, Wear OS complications.
- xDrip+: number in the status bar / lock screen with configurable font size, colours and time schedule.
- **Synthesis**: these are the owner's current "minimal" surfaces; Simple Home should not duplicate a
  floating number but be the place you *act* from.

### 1.11 AAPS baseline (what Simple Home is an alternative view over)
Source: [AAPS docs: AAPS screens (latest = AAPS 4)](https://androidaps.readthedocs.io/en/latest/DailyLifeWithAaps/AapsScreens.html).

- BG circle with delta and age, colour green/yellow/red by range; loop icon states: green circle = closed
  loop, purple dotted = LGS, blue dotted = open loop, **red circle with cross = loop disabled, red pause =
  suspended (with remaining time, basal still flows), grey plug = pump disconnected (no insulin)**.
- **Tap loop icon = Loop dialog** (switch mode, suspend, disconnect, resume/reconnect; "the new duration
  starts from now"). → stop/suspend is reachable in 2 taps from any surface that exposes the loop icon.
- IOB/COB chips (tap IOB = bolus/basal split), basal button, sensitivity row (tap = effective ISF), status
  row with cannula/insulin/sensor/battery ages turning yellow/red, main graph with green target band and
  optional predictions, QuickLaunch toolbar (Insulin, Carbs, Wizard, Quick Wizard, CGM), bottom navigation
  (Treatments, Scenes, Manage, Objectives).
- **Synthesis**: all the needed *states* and *dialogs* already exist; Simple Home only needs to re-present
  them. The loop-icon semantics should be reused 1:1 so the two screens never disagree.

### 1.12 Comparison: what sits on the first screen

| Element on first screen | Loop | Trio | Omnipod 5 | CamAPS FX | MiniMed | Dexcom G7 | Libre 3 |
|---|---|---|---|---|---|---|---|
| Big glucose + arrow | yes | yes | yes | yes | yes | yes | yes |
| Delta / age | age via tap | yes | no | no | no | no | no |
| Loop / mode state | icon (colour + shape) | icon + time | mode word | whole-bar colour + switch | shield | n/a | n/a |
| IOB | chart | yes | yes | behind "i" | yes | n/a | n/a |
| COB | chart | yes | no | no | no | n/a | n/a |
| Graph | 4 charts | 1 + IOB/COB | 1 | 1 (detail in landscape) | 1 | 1 | 1 |
| Prediction | yes | 4 lines or cone | no | no | no | predictive alert only | no |
| Insulin button | toolbar | centre + | Bolus button | bottom nav | Action button | n/a | n/a |
| Temp-target-like | Pre-meal + Overrides | Adjustments tab | Activity (menu) | **Boost / Ease-off buttons** | via Action | n/a | n/a |
| Single status line | **Status Row** | adjustment row | mode word | banner | banners above/below | banner on widget | colour bar |

---

## 2. Platform guidance (Apple, Google, Samsung)

### 2.1 Apple HIG — charts ([Charts](https://developer.apple.com/design/human-interface-guidelines/charts))
- "Typically, you want the data itself to be most prominent, while letting the descriptions and axes provide
  additional context without competing with the data."
- "Too many grid lines can be visually overwhelming ...; too few grid lines can make it difficult to estimate
  a mark's value."
- "Consider using a fixed range when specific minimum and maximum values are meaningful" → glucose has
  meaningful bounds; a fixed y-axis keeps the curve shape comparable glance to glance.
- "In a compact environment, maximize the width of the plot area"; keep vertical-axis labels short; put units
  in the title.
- "**Let people interact with the data when it makes sense, but don't require interaction to reveal critical
  information.**" Consider making the whole plot the hit target for scrubbing.
- "Avoid relying solely on color to differentiate between different pieces of data"; supplement with shapes
  or patterns; describe charts for screen readers; "Summarize the main message of your chart".

### 2.2 Apple HIG — colour and accessibility ([Color](https://developer.apple.com/design/human-interface-guidelines/color), [Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility))
- "Avoid relying solely on color to differentiate between objects, indicate interactivity, or communicate
  essential information ... use text labels or glyph shapes".
- Supply light, dark **and increased-contrast** variants; check contrast in both appearances.
- Contrast minimums: text up to 17 pt 4.5:1; 18 pt+ or bold 3:1.
- Default control size 44×44 pt (minimum 28×28); ~12 pt padding around bezelled elements, ~24 pt around
  bezel-less ones. Text should scale to at least 200 %.
- "Keep actions simple and intuitive ... Prefer system gestures ... over creating custom gestures".
  "Offer alternatives to gestures." "Minimize use of time-boxed interface elements ... Prefer dismissing views
  with an explicit action." → do not auto-dismiss a confirm sheet on a timer (CamAPS-style countdown is a
  delay *before* delivery with a visible Cancel, not an auto-dismiss).
- Reduce Motion: replace slides with fades, avoid bounce and blur animations.

### 2.3 Apple HIG — glanceable surfaces ([Live Activities](https://developer.apple.com/design/human-interface-guidelines/live-activities))
- "Focus on important information that people need to see at a glance ... doesn't need to display
  everything ... When a person wants to learn more, they can tap".
- "Alert people only for essential updates that require their attention."
- "Update ... only when new content is available."
- "Use large, heavier-weight text — a medium weight or higher. Use small text sparingly".
- "Dynamically change the height ... When there's less information to show, reduce the height" → the status
  line and adjustment row should *collapse* when nothing is going on.
- "Avoid displaying sensitive information ... on the Lock Screen or in the Always-On display" (relevant if
  Simple Home ever shows over the lock screen).

### 2.4 Apple HIG — alerts, sheets, context menus
- [Alerts](https://developer.apple.com/design/human-interface-guidelines/alerts): "Use alerts sparingly";
  "Avoid using an alert merely to provide information"; for uncommon destructive actions that can't be undone,
  show an alert; "include a Cancel button"; "Avoid using OK as the default button title" — use a specific
  verb ("Deliver 2,40 U", "Start target").
- [Sheets](https://developer.apple.com/design/human-interface-guidelines/sheets): "A sheet helps people
  perform a scoped task that's closely related to their current context"; medium detent "to allow progressive
  disclosure"; include a grabber; pair Done with Cancel; "Display only one sheet at a time".
- [Context menus](https://developer.apple.com/design/human-interface-guidelines/context-menus): "**Always
  make context menu items available in the main interface, too.**" "it's hidden by default, so people might
  not know it's there"; keep menus short; destructive items last and marked.

### 2.5 Apple first-party analogies (Health, Weather, Fitness)
- **Health Summary**: user-chosen **Pinned** metrics on top, then **Highlights** (longer-range) and Trends;
  tap any to drill in ([Apple Support: Health app](https://support.apple.com/104997)). → Simple Home's hidden
  "more" sheet could let the owner pin 1-2 extra values (e.g. TDD, sensor age) instead of a fixed set.
- **Weather**: big current value, condition, and **severe-weather alerts placed directly under the
  temperature**, then modular cards ([AppleInsider](https://forums.appleinsider.com/discussion/240207),
  [MacRumors iOS 15 Weather](https://www.macrumors.com/guide/ios-15-weather-app)); iOS 27 reportedly brings
  the most relevant item first so "alerts appear immediately without requiring you to scroll"
  ([iGeeksBlog](https://www.igeeksblog.com/ios-27-weather-app-features/), preview-stage reporting). Critics
  call the grey-on-grey styling hard to read — a warning for glass/translucent designs.
- **Activity rings**: "Don't use Activity rings for ornamentation" and don't restyle them
  ([HealthKit HIG](https://developer.apple.com/design/human-interface-guidelines/healthkit)) → if a ring is
  used for the loop state (as in the owner's Halo/Orbit watch faces), keep it clearly distinct from any
  TIR/progress ring.

### 2.6 Material 3 Expressive and Android
- Google research (46 studies, 18 000+ participants): key elements found "**up to four times faster**";
  in a 48-person eye-tracking study users fixated the correct element 33 % faster and finished tasks 20 %
  faster; age effects for 45+ users largely disappeared. Levers: "color, shape, size, motion, and
  containment". Caveats: "No amount of emotion can compensate for a lack of clarity"; breaking basic
  interaction paradigms led to poor usability; "a strong minority of users preferred calmer, less intense
  versions". ([Google Design](https://design.google/library/expressive-material-design-google-research),
  [Google Research paper](https://research.google/pubs/usability-hasnt-peaked-exploring-how-expressive-design-overcomes-the-usability-plateau/))
- Relevant M3E components: **FAB menu** (a FAB that opens a handful of related actions), **floating
  toolbar** for frequent page actions, **button groups**, **split button** (primary action + attached menu of
  related actions) ([Compose FAB menu](https://developer.android.com/develop/ui/compose/components/fab-menu),
  [9to5Google toolbars](https://9to5google.com/2025/05/18/material-3-expressive-toolbars/)).
  → A split button "Insulin ▾" (main = wizard, menu = plain insulin / carbs only) or "Target ▾" (main = last
  preset, menu = other presets / cancel) gives two visible buttons with hidden depth.
- Android accessibility: touch targets **≥48×48 dp**; text contrast ≥4.5:1 below 18 sp (≥3:1 for larger or
  bold ≥14 sp) ([Android: Make apps more accessible](https://developer.android.com/guide/topics/ui/accessibility/apps)).
- **Android 16 Live Updates** (status-bar chip, top of lock screen) are meant for "ongoing, user-initiated,
  and time-sensitive" activities with a start and end; "inappropriate uses" include "alerts" and ambient info;
  chip max 96 dp, text shown only if it fits (<7 chars always) ([Live updates](https://developer.android.com/develop/ui/views/notifications/live-update)).
  → A running bolus or an active temp target *is* a legitimate Live Update ("TT 0:42", "1,2/2,4 U"); a
  permanent glucose chip is not. Out of scope for the start screen, but a natural "hard" step later.
- **Samsung One UI** (the owner's S24): screen split into a **viewing area (top, no touch components)** and
  an **interaction area (bottom, thumb reach)** ([One UI basic layout](https://developer.samsung.com/one-ui/layout/basic.html)).
  → glucose, status and graph on top; the two buttons in the bottom third.

### 2.7 Glanceability research
- Glanceability = "how quickly and easily the visual design conveys information after the user is paying
  attention"; "greatly affected by the amount and type of information being displayed" (Matthews, Forlizzi,
  Rohrbach, [UC Berkeley EECS-2006-113](https://www2.eecs.berkeley.edu/Pubs/TechRpts/2006/EECS-2006-113.html);
  [dissertation EECS-2007-56](https://www2.eecs.berkeley.edu/Pubs/TechRpts/2007/EECS-2007-56.html)).
- People misread CGM displays more than one expects: in an RCT with 86 T1D users/carers, adding a **short
  plain-language interpretation** next to the graphic raised correct decisions from 74,4 % to 85,2 %
  (p<0,001), with the largest gains in ambiguous cases (compression lows, low alerts); but 44 % still ranked
  the plain baseline display first and some found text-heavy layouts hard
  ([Kongdee et al., Ther Adv Endocrinol Metab 2025](https://pmc.ncbi.nlm.nih.gov/articles/PMC12420987)).
  → one short sentence in the status line ("Loop paused 0:25 left", "No glucose for 14 min") beats an icon
  that has to be decoded; keep it to one line.

---

## 3. Accessibility and colour

### 3.1 Colour-blind-safe range colours
- Red/green is the most common confusion; Tidepool avoided it and found red/green "judgmental and alarming";
  they chose **circles with different fills/strokes** so shape does not imply a trend (triangles were read
  as "going up/down") ([Tidepool](https://www.tidepool.org/blog/colors-shapes-and-blood-sugars-a-look-into-our-process)).
- Okabe & Ito Color Universal Design: "Do not convey information in color only"; use **vermilion** rather than
  pure red, avoid red text on dark backgrounds (dark red looks near-black to protanopes), use thick lines and
  bold elements, ensure **brightness** contrast, not only hue ([jfly CUD](https://jfly.uni-koeln.de/color/)).
- Consensus glucose bands (mmol/L): very low <3,0; low 3,0-3,8; target 3,9-10,0; high 10,1-13,9; very high
  >13,9 ([CGM metrics consensus table](https://pmc.ncbi.nlm.nih.gov/articles/6973648)). There is no single
  canonical colour set; the common pattern is red shades for low, green for target, yellow/orange for high
  ([example figure](https://eurjmedres.biomedcentral.com/articles/10.1186/s40001-023-01081-y/figures/1)).
- **Recommendation for Simple Home (dark theme, OLED)**:
  - In range: **neutral** number (white/near-white), no green flood — matches Loop and Dexcom ("white =
    between alert levels") and keeps the calm state calm.
  - High (>10,0): **amber/orange** number tint + the word "High" only when above the owner's high alarm.
  - Low (<3,9): **vermilion/light red** (not dark red) + a **second cue that is not colour**: the word
    "LOW", a filled badge/background block behind the number, and on the graph the point sits under the low
    line. Urgent low (≤3,0 or AAPS urgent-low alarm): full-width red banner with text, not just a tint.
  - Loop/pump state: shape first (ring / gapped ring / pause bars / plug / cross, as AAPS already uses), then
    colour.
  - Check every pair in deuteranopia/protanopia simulators and against 4,5:1 (small text) / 3:1 (big number,
    glyphs).

### 3.2 Type and size
- Big number: the hero value is the only large element (Apple: "large, heavier-weight text"; M3E: size and
  containment draw the eye). Use medium-to-bold weight, tabular figures, and support font scaling to 200 %
  without overlapping the graph (stack vertically, shrink the graph first).
- Secondary text (delta, age, IOB): at least ~14-16 sp, 4,5:1 contrast. Avoid thin weights on dark glass
  (Apple: thin custom fonts need larger sizes).
- Buttons: ≥48 dp tall (preferably 56-64 dp for the two primary actions), ≥8 dp apart, in the bottom third.

### 3.3 Motion and haptics
- Respect Reduce Motion / Android "Remove animations": fades instead of slides, no pulsing except for a true
  alarm state (Loop's subtle pulse while talking to the pump is the upper limit for routine motion).

---

## 4. Alarm and attention patterns

### 4.1 Priority ladders found in the wild
- **Loop Status Row** (single slot, highest wins): bolus in progress → canceling → insulin suspended (tap to
  resume) → no recent glucose (tap to add) → override (tap to edit) → pre-meal.
- **MiniMed**: banners **above** the device icons = need a response; **below** = information. Badge numbers
  for "actions needed" that are explicitly not errors.
- **Dexcom G7**: only Urgent Low / Urgent Low Soon (and sensor failure) break through mute/DND; others can be
  silenced up to 6 h but still appear visually.
- **CamAPS**: snooze all up to 2 h, urgent low never silenced; app recommends excluding it from DND.
- **IEC 60601-1-8** (medical alarm standard) defines high/medium/low priority alarms with distinct visual and
  auditory characteristics; I could not retrieve Table 2 (exact colours/flash rates) from a free source, so
  do not quote specific colour/flash values from it ([VDE preview](https://vde-verlag.de/iec-normen/preview-pdf/info_iec60601-1-8{ed2.2}en.pdf)).

### 4.2 Alarm fatigue evidence
- Youth on hybrid closed loop: nightly alarms rose from ~3,3 to ~5,4 after switching to automated mode;
  nocturnal alarm fatigue linked to disrupted sleep and device discontinuation ([PubMed 38756430](https://pubmed.ncbi.nlm.nih.gov/38756430/)).
- Narrative review: alarm fatigue named "the most common cause of discontinuation" of diabetes technology in
  young people ([PMC12731774](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC12731774/)).
- Calibration-free sensors reduced alarm burden in AID users ([Frontiers 2023](https://www.frontiersin.org/articles/10.3389/fendo.2023.1214975/full)).
- **Synthesis**: Simple Home must not add *new* alarms; it should present AAPS's existing alarms better
  (one banner, plain words, the action on the banner) and stay visually silent otherwise.

### 4.3 Recommended attention ladder for Simple Home (Synthesis)
| Level | Example AAPS states | Presentation on Simple Home |
|---|---|---|
| 0 Calm | closed loop OK, BG in range, nothing running | no status text at all, or a tiny "Loop · 1 min"; neutral colours |
| 1 Info (collapses when done) | temp target active, profile ≠100 %, bolus in progress, carbs entered | one adjustment row with remaining time / progress and **×** (cancel) — bolus row always shows **Stop** |
| 2 Attention (yellow/amber, persistent until resolved) | loop not run 5-15 min, glucose age > threshold, pod/sensor expiring soon, reservoir low, open loop / LGS, loop suspended with timer | status line with plain words + glyph; tap = the exact AAPS dialog that fixes it (e.g. Loop dialog, pod screen) |
| 3 Urgent (red banner, cannot be hidden) | urgent low / predicted low alarm, pump unreachable, pod fault/occlusion, loop disabled, pump disconnected, no glucose ≥15 min, any active AAPS alarm | full-width banner above the number, text + icon, primary action on the banner; same sound/vibration as AAPS already uses (no new sounds) |

---

## 5. Synthesis: what Simple Home should show, hide and how

### 5.1 The four-zone layout (top → bottom, matching One UI viewing vs interaction area)
1. **Status line** (thin, collapses to nothing when calm): Loop-style single slot with the highest-priority
   AAPS state in plain English; tapping it opens the relevant existing AAPS dialog. Includes a small,
   always-present **loop glyph** (AAPS loop icon semantics: ring / dotted ring / pause / plug / cross) — tap =
   AAPS Loop dialog → suspend/disconnect = **2 taps** (meets the safety rule).
2. **Hero**: glucose value (very large, neutral when in range), trend arrow, small delta and **age** ("1 min"),
   and directly beside or under it **IOB** (and COB only when >0). This is the "indicators and current level"
   the owner asked for.
3. **Curve**: one graph, last 3 h by default (Trio defaults to 6 h; the owner's 1-min data is dense), fixed
   y-axis (e.g. 2-16 mmol/L with auto-extend), target band 3,9-10,0 (or the owner's AAPS target range),
   faint low line, boluses as small marks, optional single prediction band (Trio-style cone) for the next
   30-60 min. No axis clutter. Scrub to read values is optional, never required (Apple).
   Rotate to landscape → full AAPS graph (CamAPS pattern), or tap graph → full AAPS overview.
4. **Actions** (bottom third, two large equal buttons):
   - **Insulin** → opens the existing AAPS wizard/insulin dialog (same constraints, same confirm). Optionally
     a split button whose menu holds "Insulin only", "Carbs only", "Quick Wizard <meal>".
   - **Target** → a medium-detent sheet with the owner's existing AAPS TT presets (Eating soon / Activity /
     Hypo) as 3 big tiles + "Cancel target" if one runs; each still goes through the AAPS TT confirm. Mirrors
     CamAPS Boost/Ease-off and Omnipod Activity.
   - A visible but quiet **"AAPS" / full-screen** escape (top-right or as the third, smaller element in the
     action bar) — never hidden in a gesture only.

### 5.2 Never hide (from the safety principles + sources)
- Active AAPS alarms and their acknowledge action; urgent low / predicted low.
- Loop state when not closed-loop-OK (open, LGS, suspended + remaining time, disabled, disconnected).
- Pump/pod unreachable, pod faults, occlusion, empty reservoir, pod expired.
- Stale / missing glucose (with age in minutes), sensor warm-up, sensor error.
- Running bolus with **Stop**; running temp target / profile switch with remaining time.
- IOB (because of the Insulin button); COB when >0 (because of carb-related decisions).
- The way back to full AAPS.

### 5.3 "What else could I need" — hidden-controls inventory
(Level 1 = one tap on Simple Home: a pull-up "More" sheet, the split-button menus, or a tap on a value.
Level 2 = full AAPS. Every Level-1 item also exists in full AAPS, per Apple's context-menu rule.)

| Need | Frequency | Where (recommendation) | Precedent |
|---|---|---|---|
| Carbs without insulin (hypo treatment, "eat now, loop handles it") | daily | Insulin split-button menu or More sheet → existing Carbs dialog | CamAPS "Add meal" (incl. hypo treatment) |
| Quick Wizard meal buttons | daily | Insulin split-button menu | AAPS Quick Wizard |
| Cancel temp target | daily | × on the adjustment row + in Target sheet | Trio ×, CamAPS × |
| Stop running bolus | rare, critical | always visible row during bolus | Loop status row |
| Suspend / disconnect pump (shower, sport) | weekly | loop glyph → AAPS Loop dialog (2 taps) | AAPS Loop dialog |
| Profile switch % (sick day, sport) | weekly | More sheet → existing Profile switch dialog | Loop Overrides, Trio Overrides |
| Snooze/acknowledge alarms | as needed | on the alarm banner; long-press number = snooze CGM alerts (Trio) only if AAPS supports it already | Trio, CamAPS, Dexcom |
| Pod change / sensor change / site & cartridge ages | every 2-3 days | small maintenance badge ("Pod 2 d 4 h") in More sheet; badge turns amber near expiry | Gluroo expiry list, MiniMed action badge, AAPS status row |
| Fingerstick BG / calibration | rare | status line action when glucose is stale ("No glucose for 15 min · Add BG") | Loop "No Recent Glucose, Tap to Add" |
| IOB split (bolus vs basal), COB detail, basal rate, sensitivity / AutoISF factor | curiosity | tap IOB → small sheet; tap number → detail | AAPS chips, Gluroo pill, CamAPS "i" |
| Predictions (IOB/ZT/UAM/COB lines) | expert | full AAPS (or a toggle in the More sheet) | Trio cone vs lines |
| TIR / TDD / averages | daily glance | More sheet "Today" card (TIR %, TDD, average) | MiniMed swipe-for-TIR, CamAPS "i" averages |
| Notes / exercise log | rare | full AAPS | — |
| Loop mode change (open/closed/LGS) | rare | loop glyph → AAPS Loop dialog | AAPS |
| Settings, objectives, history, Nightscout/client status | rare | full AAPS only | everyone hides these |

### 5.4 Interaction rules (iPhone-like, but honest Android)
- **Tap = detail, long-press = shortcuts, swipe-up = More sheet**; every hidden action also reachable by a
  visible path (Apple: "Offer alternatives to gestures").
- **One sheet at a time**, medium detent by default, grabber, Cancel + a specific verb button (Apple).
- **Confirm insulin through the existing AAPS confirmation**, using specific wording ("Deliver 2,40 U").
  Optional extras seen in the market: per-bolus biometric (Tandem, Loop/iAPS Face ID) or CamAPS's short
  cancellable countdown. These are front-end guards only; they never replace AAPS constraint checks.
- **Return to Simple Home after a completed action** and after inactivity (Tandem user complaint).
- **Calm by default**: no animation, no colour flood when everything is fine; colour and motion are spent
  only on Level 2-3 states.
- **Same truth as full AAPS**: reuse the AAPS loop-icon glyphs, colours and thresholds; never compute a
  separate "status" for Simple Home.

### 5.5 Stale-glucose presentation for a 1-minute sensor (Recommendation; thresholds must come from AAPS)
- Show age next to the value whenever it is ≥2-3 min (with 1-min data any age is meaningful).
- Dim the number and arrow once AAPS treats the value as old; replace the number with "--" plus "No glucose
  for N min" at Loop's 15-min convention (or AAPS's own stale threshold, whichever is lower).
- Never keep a confident big number on screen when the loop is no longer using it.

### 5.6 "Simple to hard" ladder (fits the owner's "start from simple")
1. **S0 Read-only**: status line + hero (BG, arrow, delta, age, IOB) + curve + "Full AAPS" button. Validates
   glanceability with zero new action paths.
2. **S1 + Insulin**: one button that opens the existing AAPS wizard/insulin dialog unchanged.
3. **S2 + Target**: preset sheet that calls the existing TT actions; adjustment row with ×.
4. **S3 + hidden More sheet**: carbs, Quick Wizard, profile %, maintenance badges, Today stats.
5. **S4 polish**: landscape → full graph, long-press shortcuts, bedside/charging variant (Gluroo HUD idea),
   optional Live Update chip for a running bolus/TT.

### 5.7 Anti-patterns to avoid (from sources)
- More than two disclosure levels (NN/g).
- Hiding critical info behind a scrub/tap (Apple charts).
- Colour-only states, red/green pairs, dark red on black (Apple, Tidepool, Okabe-Ito).
- Tile walls / dashboards of 30 widgets (Sugarmate tiles) — the opposite of the request.
- Four stacked charts (Loop's full screen) or four prediction lines on the simple graph.
- Grey-on-grey glass with low contrast (Weather critique) — relevant for the owner's "Luft" glass style:
  keep the hero number and status text on a solid enough backing to pass 4,5:1.
- New alarms or louder alarms only on the simple screen (alarm fatigue literature).
- Auto-dismissing confirmation dialogs (Apple accessibility: avoid time-boxed UI).

---

## 6. Questions to put to the beta testers (derived from the sources)
1. Can you tell in under 2 seconds whether the loop is running, whether the glucose is fresh, and whether
   insulin is on board? (Glanceability definition.)
2. With colour removed (greyscale screenshot), can you still tell low / in range / high and loop OK vs not?
3. Before tapping Insulin, did you look at IOB? Was it where your eyes already were?
4. Where would you look for "stop the loop for a shower"? How many taps did it take?
5. Did any hidden control feel *missing* during a simulated day (sport, meal, hypo, pod change, sensor gap)?
6. Does the calm state feel calm, and do the urgent states feel urgent, without becoming a second alarm
   system?
7. Would you prefer the expressive (bold, coloured) or the calm variant? (Google: a strong minority prefers
   calm.)

---

## 7. Source list
- LoopDocs Displays (current): https://github.com/LoopKit/loopdocs/blob/main/docs/setup/displays.md
- LoopDocs Loop 2 displays: https://itsmojo.github.io/loopdocs/operation/loop-settings/displays
- LoopDocs Bolus: https://loopkit.github.io/loopdocs/operation/features/bolus/
- LoopDocs Notifications: https://loopkit.github.io/loopdocs/operation/features/notifications
- LoopDocs Therapy settings (Face ID for bolus): https://loopkit.github.io/loopdocs/loop-3/therapy-settings
- Trio docs, interface: https://github.com/nightscout/trio-docs/blob/main/docs/usage/interface.md
- iAPS interface: https://iaps.readthedocs.io/en/main/operate/interface.html
- AAPS screens (latest): https://androidaps.readthedocs.io/en/latest/DailyLifeWithAaps/AapsScreens.html
- Omnipod 5 caregiver guide iOS: https://www.omnipod.com/sites/default/files/Omnipod_5_Caregiver_Guide_iOs.pdf
- Omnipod 5 iPhone technical user guide: https://www.omnipod.com/sites/default/files/Omnipod-5_iPhone-Technical-User-Guide_US_English.pdf
- Omnipod Activity feature tips: https://omnipod.com/hcp/blog/tips-guidelines/activity-feature-tips
- Insulet iPhone app release: https://investors.insulet.com/news/news-details/2024/Omnipod-5-App-for-iPhone-Now-Fully-Available-in-the-United-States/default.aspx
- FDA review K241777 (SmartAdjust states): https://www.accessdata.fda.gov/cdrh_docs/reviews/K241777.pdf
- Tandem mobile apps: https://www.tandemdiabetes.com/products/software-apps/mobile-apps
- Tandem prevent accidental boluses: https://www.tandemdiabetes.com/support-center/software-and-apps/tandem-tslim-mobile-app/article/prevent-accidental-boluses
- Tandem Mobi Control-IQ quick reference: https://www.tandemdiabetes.com/docs/default-source/quick-reference/quick-reference-control-iq-tandem-mobi-ml-1012939_a.pdf
- t:slim X2 training manual (screen lock): https://manualslib.com/manual/1593857/Tandem-T-Slim-X2.html?page=24
- "Tandem Mobi user usability report" (non-official, a third-party document)
- CamAPS FX / mylife Loop step-by-step guide: https://a.storyblok.com/f/287658439214273/x/42ef378952/lop_bro_stepbystep_mstr-en.pdf
- CamAPS FX AGDT fact sheet: https://diabetes-technologie.de/wp-content/uploads/2025/11/AID-CamAPS-FX_steckbrief_251106.pdf
- MiniMed app Home screen: https://www.minimed.com/en-us/support/product-support/minimed-app/minimed-app-home-screen
- MiniMed app icons: https://www.minimed.com/en-us/support/product-support/minimed-app/minimed-app-icons
- Dexcom G7 walkthrough: https://dexcom.com/en-us/all-access/dexcom-cgm-explained/g7-walkthrough
- Dexcom G7 manual (reading colours): https://www.manualslib.com/manual/2576156/Dexcom-G7.html?page=34
- Dexcom G7 how it works (AU): https://www.dexcom.com/en-au/dexcom-g7/how-it-works
- Abbott Libre 3 app: https://www.freestyle.abbott/uk-en/products/connected-care/freestyle-libre-3-app.html
- Libre 3 Plus getting-started brochure: https://www.freestyleprovider.abbott/content/dam/adc/freestyle/countries/us-en/documents/Brochure_FreeStyleLibre_3_Plus_Getting_Started_Guide.pdf
- Sugarmate App Store: https://apps.apple.com/us/app/sugarmate/id1111093108
- Dexcom: Sugarmate: https://www.dexcom.com/en-us/partnerships/digital-health-apps/sugarmate
- Gluroo HUD release (Dec 2024): https://gluroo.com/blog/releases/gluroo-dec-2024-feature-release-better-charts-heads-up-display-daily-view-and-health-care-provider-support/
- Gluroo April 2025 release: https://gluroo.com/?p=4216
- Juggluco README: https://github.com/j-kaltes/Juggluco/
- xDrip+ number icon: https://navid200.github.io/xDrip/docs/Display/NumIconNotifArea.html
- Apple HIG Charts: https://developer.apple.com/design/human-interface-guidelines/charts
- Apple HIG Color: https://developer.apple.com/design/human-interface-guidelines/color
- Apple HIG Accessibility: https://developer.apple.com/design/human-interface-guidelines/accessibility
- Apple HIG Live Activities: https://developer.apple.com/design/human-interface-guidelines/live-activities
- Apple HIG Alerts: https://developer.apple.com/design/human-interface-guidelines/alerts
- Apple HIG Sheets: https://developer.apple.com/design/human-interface-guidelines/sheets
- Apple HIG Context menus: https://developer.apple.com/design/human-interface-guidelines/context-menus
- Apple HIG HealthKit: https://developer.apple.com/design/human-interface-guidelines/healthkit
- Apple Support, Health app: https://support.apple.com/104997
- AppleInsider, Apple Weather: https://forums.appleinsider.com/discussion/240207
- MacRumors iOS 15 Weather: https://www.macrumors.com/guide/ios-15-weather-app
- iGeeksBlog iOS 27 Weather (preview): https://www.igeeksblog.com/ios-27-weather-app-features/
- Google Design, M3 Expressive research: https://design.google/library/expressive-material-design-google-research
- Google Research, "Usability Hasn't Peaked": https://research.google/pubs/usability-hasnt-peaked-exploring-how-expressive-design-overcomes-the-usability-plateau/
- Compose FAB menu: https://developer.android.com/develop/ui/compose/components/fab-menu
- 9to5Google M3E toolbars: https://9to5google.com/2025/05/18/material-3-expressive-toolbars/
- Android accessibility: https://developer.android.com/guide/topics/ui/accessibility/apps
- Android Live Updates: https://developer.android.com/develop/ui/views/notifications/live-update
- Samsung One UI basic layout: https://developer.samsung.com/one-ui/layout/basic.html
- NN/g Progressive disclosure: https://www.nngroup.com/articles/progressive-disclosure/
- Matthews et al., glanceable peripheral displays: https://www2.eecs.berkeley.edu/Pubs/TechRpts/2006/EECS-2006-113.html and https://www2.eecs.berkeley.edu/Pubs/TechRpts/2007/EECS-2007-56.html
- Kongdee et al. 2025 (text descriptions for CGM displays): https://pmc.ncbi.nlm.nih.gov/articles/PMC12420987
- Tidepool colours & shapes: https://www.tidepool.org/blog/colors-shapes-and-blood-sugars-a-look-into-our-process
- Okabe & Ito, Color Universal Design: https://jfly.uni-koeln.de/color/
- CGM metrics consensus table: https://pmc.ncbi.nlm.nih.gov/articles/6973648
- Example TIR colour figure: https://eurjmedres.biomedcentral.com/articles/10.1186/s40001-023-01081-y/figures/1
- IEC 60601-1-8 preview: https://vde-verlag.de/iec-normen/preview-pdf/info_iec60601-1-8{ed2.2}en.pdf
- Nocturnal alarms in youth on HCL (PubMed 38756430): https://pubmed.ncbi.nlm.nih.gov/38756430/
- Alarm fatigue review (children/adolescents): https://www.ncbi.nlm.nih.gov/pmc/articles/PMC12731774/
- Calibration-free sensors and alarm burden: https://www.frontiersin.org/articles/10.3389/fendo.2023.1214975/full

### Source caveats
- Omnipod 5 and Libre 3 details come from search excerpts of official PDFs too large to fetch in full.
- The Tandem usability report is a user document, not Tandem's.
- iOS 27 Weather details are preview-stage reporting.
- IEC 60601-1-8 colour/flash values were not verifiable from free sources; not used.
- Gluroo, Sugarmate and Google M3E claims are vendor statements.
