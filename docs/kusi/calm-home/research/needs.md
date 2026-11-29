# Simple Home: needs analysis (the owner's real days with a closed loop)

Role: needs analyst. Input for the UI/UX designers, the judge and the beta-test panel.
Scope: an optional extra START SCREEN for the owner's AAPS 4 build (kusi, AutoISF 3.2.1), off by default.
It is a VIEW over the existing AAPS logic. No new dosing logic anywhere in this document.

Legend used in every table

| Mark | Meaning |
|---|---|
| **V** | Visible on the simple screen all the time |
| **C** | Contextual: appears by itself only while the situation exists (and is then visible, never hidden) |
| **H** | Hidden: one tap on an element that is already visible (indicator, chip, curve), a long-press accelerator, or the single "More" sheet |
| **F** | Full AAPS screen only (one tap away via the always-visible "full view" control) |
| Freq. | Estimate for the user (full closed loop, 1-min loop), to be confirmed by him |

Values below are synthetic examples in mmol/L with decimal comma (7,1), 24 h time, German date style ("Sa 28. Nov"), English UI labels (the AAPS app language is English).

---

## 1. Ten findings that should shape every design

1. **The simple screen is an alarm surface, not only a calm view.** The owner switched AAPS's Android notifications off on purpose. AAPS alarms (pod fault, pump unreachable, loop not running, missed readings) therefore reach him only inside the app or on the watch. Every URGENT AAPS notification must appear on the simple screen as a banner that the minimal layout can never hide. Glucose lows themselves are alarmed by the CGM side (Juggluco / xDrip+), not by AAPS: that must be confirmed with him, see open question Q1.
2. **Most of the time the right action is "nothing".** He runs a full closed loop (profile "Generic ABC", AutoISF, loop and SMB every minute, SMB delivery ratio 0,2). The screen's main job is a 2-second answer to "is everything OK, and where is it going?". Manual actions are rare and small: a quick 0,5 / 1,0 U, sometimes the calculator, a temp target, hypo carbs.
3. **Three surfaces already exist and set the vocabulary.** Watch faces Halo/Glass/Orbit (quick-bolus picker 0,5 / 1,0 (/ 1,5) U, TIEF/HOCH tags, loop age), the "Luft" home widget (2 bolus pills + calculator pill, TIR, IOB/KH/TDD) and the lock-screen widget (view only). The simple screen must use the same amounts, the same lock rules, the same words, colours and thresholds, so that a state means the same thing on wrist, lock screen, home screen and in the app.
4. **"Quiet when fine, loud when not"** is the owner's own rule from the widget work: the basal chip appears only when the basal deviates (0 or high), SMB hint only for about 5 min. Indicators should be absent or grey when normal and turn into words when something needs him.
5. **The visible buttons are insulin, and they never change their meaning.** A slot that is "insulin" in one state and "carbs" in another invites the worst possible mis-tap. Carbs appear as a separate contextual action when low or predicted low, never in the place of an insulin button. In the low state the insulin buttons are locked (greyed with the reason), not replaced.
6. **Next to an insulin button he must always see what that decision depends on:** BG value, trend and age; IOB; the last manual bolus (amount and minutes ago); a running bolus; and, when locked, the reason. None of these may be hidden.
7. **Loop suspend must stay inside a sheet.** On 17 Oct he rejected a direct "pause" pill on the watch. The safety rule (suspend reachable in at most two taps) is met by: tap the loop indicator (1) and choose Suspend / Disconnect / Resume (2), followed by the existing AAPS confirmation.
8. **Naming hazard: never call it "Simple mode".** AAPS already has a preference "Simple mode" (`BooleanKey.GeneralSimpleMode`, key `simple_mode`, default true, synced). With simple mode on, AAPS recalculates max IOB, so "simple mode is on" is a stop condition for this build. The new screen needs its own kusi key, a distinct name ("Simple home", "Calm start screen") and must never read or write `simple_mode`.
9. **AAPS 4 "Scenes" already model most of the situations he could need** (exercise, sick day, sick day with vomiting, post-exercise night, pre-meal, alcohol, driving, sleep, hot weather, medical procedure). One hidden "Scenes" entry covers many "could need" items with zero new logic. Exception: the "Bathing" template sets DISCONNECTED_PUMP (zero basal), which is wrong for an IP28 pod that he wears in the shower. It must not be offered as a default shortcut.
10. **Hidden does not mean undiscoverable.** Use one hidden place (a "More" sheet opened by a small visible handle or icon AND by swipe-up). Long-press is only an accelerator, never the only path: a partner holding the phone, TalkBack, or the owner at 3 am must find everything by tapping visible things.

---

## 2. Facts about the owner that drive the needs

| Fact | Consequence for the simple screen | Source |
|---|---|---|
| Samsung Galaxy S24, 6,2", 384 x 832 dp, one-handed use | Buttons in the bottom third (thumb zone); BG readable at arm's length | task brief |
| Libre 3 Plus via Juggluco, 1-minute readings, xDrip+ in parallel for viewing | Curve is dense (60 points/h); stale after 12 min means 12 missed readings, which is significant | the user |
| AAPS 4 build, AutoISF 3.2.1, loop interval 1 min, SMB interval 1 min, max IOB 7,0 | SMBs happen often: they must not flash, toast or take over the screen (BolusProgressOverlay already skips SMBs) | the user's settings |
| Omnipod Dash, 72 h pod + grace (alerts at 78 h and 79 h, hard stop 80 h) | Pod time left matters every third day; a pod change leaves the screen with no pump at all for a few minutes | omnipod.com |
| AAPS Android notifications OFF by owner decision | The in-app banner is the only AAPS alarm surface on the phone | the user |
| 9 automation rules, "one TT slot, first rule wins" (by design, not to be reopened) | A TT on screen may have been set by an automation: show its reason/source, otherwise "Cancel" surprises him when the rule sets it again | the user |
| Watch quick bolus 0,5 / 1,0 (1,5 behind a switch); widget pills 0,5 / 1,0 (configurable, 0,05 to 3,0 U) | Same amounts and same lock rules on the simple screen | watch faces, WidgetLogic.kt |
| Widget decisions: profile name ALWAYS shown as is; basal chip U/h only, only when 0 or high; no clock; data age "vor 17 Min." kept | Starting point for the top line; the owner may want different rules on a "totally different" screen (Q4) | home widget |
| Rejected: loop "pause" pill on the watch; re-enabling AAPS notifications; automation changes | Do not put a pause button on the screen; do not propose notifications as the alarm fix | the user |
| Phone in a German regional locale, AAPS in English; widgets force `Locale.GERMANY` (some regional German locales print 7.1) | Use the widget formatter (`WidgetLogic.decimal`) so the comma matches the widget and watch | WidgetLogic.kt |
| Dash in this build: for 3 h after a DST change manual bolus and temp basal are refused; RM mode SUSPENDED_BY_DST cannot be resumed by hand | The lock reason must be shown in words, with the time it ends (next DST change: 28 Mar 2027) | RUNNING_MODE_SPEC.md |

---

## 3. What his words most likely mean

| He said | Most likely meaning | Notes for designers |
|---|---|---|
| "the indicators" | The small status cues he knows from his watch faces: loop state/age, data age, trend arrow, TT, IOB, COB. Possibly also the AAPS "status lights" (pod time, reservoir, sensor age). | Recommended: one quiet indicator line. Loop and data freshness are always present as tiny glyphs; pod, sensor, TT and basal appear only when they need attention or are active. |
| "the current AAPS level" | The current glucose value with trend arrow and age (voice typing of "glucose level") | The biggest element on the screen. |
| "below it, the curve" | The BG curve of the last hours with the target band | Short window by default; switching to the night view (about 8 to 12 h) is a hidden tap. |
| "one or two buttons only, very simple, for the insulin" | Quick bolus amounts (as on the widget and watch) and/or one "Insulin" button | Both must go through the existing confirm path; see §6. |
| "maybe one thing to set a temporary target" | One TT control that opens presets, and that also shows and cancels a running TT | Can be the TT chip itself (tap opens the sheet). |
| "other controls … don't show them, make them hidden" | Progressive disclosure: everything else is one tap away in one place | §5 lists what goes there. |
| "another start screen that you can just enable … looks totally different" | A setting (off by default) that makes AAPS open on this screen instead of the overview; full overview one tap away | A thin hook exists: `AppNavGraph(overview = …)` takes the home screen as a slot. |

---

## 4. Moment by moment

### 4.1 The ordinary day

| Moment | Freq. | Must SEE | Must DO | Placement |
|---|---|---|---|---|
| **Glance after unlocking** (opens the app to check) | 10 to 30/day (watch and widgets absorb the rest) | BG, arrow, age; is the loop running; anything wrong? | Nothing | V: BG block + quiet indicator line. Opening must not show a spinner; show the last known state with its true age at once |
| **Glance from the lock screen** | many/day | BG, arrow, LOW/HIGH word, IOB, loop cue | Nothing, or unlock to act | Not this screen: the lock widget (LockStar) and the watch already do it. Requirement: tapping the lock or home widget opens AAPS on the simple screen when it is enabled, and its words and colours match those widgets |
| **Wake-up** | 1/day | Value and trend now; how the night went (8 to 10 h curve); alarms during the night; "pod expires today 18:40"; sensor days left if near the end | Usually nothing; sometimes a small correction | V: BG, curve. H: tap the curve for the night range. C: pod/sensor line when close to the end; banner for unacknowledged alarms |
| **Breakfast / main meal** | 2 to 3/day | BG + trend, IOB, COB, last bolus | Full closed loop: often nothing, or a quick 0,5 / 1,0 U pre-bolus. Bigger or unusual meal: calculator with carbs | V: quick insulin buttons. H: Calculator (Bolus wizard), Carbs. C: AAPS 4 "time to eat" reminder banner while it runs |
| **Snack** | 1 to 3/day | BG, trend, IOB | Mostly nothing (AutoISF/UAM covers); sometimes 0,5 U | V: quick insulin |
| **Correction of a high** | 0 to 2/day | BG, trend (still rising?), IOB (stacking), last bolus (did I already?), whether the loop already raised basal or gave SMBs | Usually wait; sometimes a quick 1,0 U | V: IOB and last bolus next to the buttons. C: basal chip "1,80 U/h" while the basal is high (same rule as the widget) |
| **Pre-meal "eating soon"** | rare (FCL) | Current target | Eating-soon TT, optionally together with insulin | H: TT sheet preset; the AAPS Insulin dialog also offers the eating-soon TT checkbox |
| **Running bolus** (one he started) | each manual bolus | Amount delivered so far, Stop | Stop if it was a mistake | C: the existing BolusProgressOverlay (modal, root level, "shown above every screen"). After it is dismissed, the simple screen keeps a "Bolus 0,6 / 1,0 U · Stop" row until the end |
| **SMB delivered by the loop** | many/day | Ideally nothing; at most a quiet trace | Nothing | Not a chip or toast. Optional: tiny markers on the curve; the widget shows "SMB 0,4" for about 5 min, the owner may want the same (Q6) |
| **Evening glance before sleep** | 1/day | Trend, IOB, COB, active TT or scene, pod time left (will it expire tonight?) | Sometimes a scene (post-exercise night, alcohol) or a TT | V + C as above; H: Scenes |

### 4.2 Exercise

| Moment | Freq. | Must SEE | Must DO | Placement |
|---|---|---|---|---|
| **Before** (AAPS docs: activity TT about 1 to 2 h before; set it to end shortly before the activity) | 2 to 5/week | IOB (high IOB before sport means hypo risk), current TT | Activity TT (default 7,8 mmol/L, 90 min) or the Exercise scene (TT 7,8, profile 70 %, SMB off, 3 h) | H: TT sheet / Scenes. Automations may already have set it from step count; then the TT chip shows the automation as source |
| **During** | as above | BG, trend, falling fast? | Glance; snack if falling | Mostly the watch. If the phone is opened: C: Carbs action when low or predicted low |
| **After** | as above | TT still running, remaining minutes | Cancel or extend the TT or scene; maybe the post-exercise-night scene | C: TT/scene chip with remaining time; tap opens the sheet with Cancel |

### 4.3 Lows and the night

| Moment | Freq. | Must SEE | Must DO | Placement |
|---|---|---|---|---|
| **Hypo (BG below 3,9)** | 0 to 1/day | Value in large, the word LOW (not colour only), trend, minutes since the reading; that the loop already stopped the basal ("Basal 0 U/h") | Eat 15 g fast carbs and re-check after 15 min (ADA 15-15 rule). Optionally record the carbs: the AAPS 4 Carbs dialog ticks the Hypo TT itself below 4,0 (72 mg/dL), so the loop does not dose against the rescue carbs | C: Carbs action appears (opens the existing Carbs dialog). The insulin buttons stay where they are and are locked with "Low". C: basal 0 chip. Helpful: "Carbs 15 g · 12 min ago" so the 15-minute re-check needs no thinking |
| **Urgent low (below 3,0, or falling fast below 3,9)** | rare | Same, stronger; nothing else competing | Treat now | C: urgent state of the BG block (same rule as the lock widget: literal 54 mg/dL, not 3,0 x 18,01559) |
| **Predicted low / "carbs required"** | 0 to 1/day | AAPS "carbs required" notification (≈ 12 g within 25 min) | Eat or record carbs | C: banner with the amount and the Carbs action |
| **Compression low at night** (lying on the sensor) | occasional | Curve shape (sudden drop and V-shaped recovery), so he can judge whether it is real | Usually nothing; BG check by finger stick if unsure | V: curve. H: BG check (careportal) in the More sheet |
| **Night alarm at 3 am** | 0 to a few/week | Large value, word, trend, last 3 h, "loop is already acting" | Treat or go back to sleep; no insulin by accident | V/C as above. Dark, dim, no bright surfaces. Locked insulin buttons in the low state protect against a sleepy mis-tap |
| **Overnight high** | occasional | Rising since when, IOB, basal high? | Usually trust the loop; sometimes a correction | V + C basal chip |

### 4.4 Devices

| Moment | Freq. | Must SEE | Must DO | Placement |
|---|---|---|---|---|
| **Pod running out** (72 h + grace) | every 3 days | "Pod 6 h left" or expiry time, from the existing status-light thresholds (cannula age: warn 48 h, critical 72 h by default); reservoir when low | Plan the change | C: pod line in the indicators; amber at warn, red at critical or alert. Tap opens the Dash tab |
| **Pod change** (deactivate, fill, prime, attach, insert) | every 3 days | Step-by-step pod screens | Many steps with physical actions | F: the Dash tab and its wizard. The simple screen only shows "No active pod", locks the insulin buttons with that reason, and links to the Dash tab |
| **Site rotation / fill notes after the change** | every 3 days | n/a | AAPS 4 site rotation dialog | F |
| **Pod alert / pod fault / occlusion** | a few/year | Banner with what happened | Deactivate the pod, start a new one; bridge with a pen; record pen insulin as "record only" so IOB stays right | C: URGENT banner (cannot be hidden). Route: Dash tab (F). H: Insulin… (full dialog) for record only |
| **Pod not reachable** (phone in another room, shower) | daily, short | "Pod not reached · 12′" in amber, distinct from a fault | Usually nothing; it recovers | C: pod indicator. AAPS escalates to URGENT PUMP_UNREACHABLE after its configured time |
| **Sensor change** (Libre 3 Plus, 15 days, 60 min warm-up in Juggluco) | every 15 days | "No data · 25′" with the last time; sensor days left before the change (if AAPS knows the sensor start) | Start the sensor in Juggluco (outside AAPS); optionally log "Sensor insert" in AAPS so the sensor age is right | C: no-data state (same as the widget: stale from 12 min, "no data" from 30 min). H: Sensor insert note. Note: the AAPS default sensor-age thresholds (warn 216 h, critical 240 h) fit a 10-day sensor, not a 15-day one (Q8) |
| **Meal during sensor warm-up** | every 15 days | That the quick buttons are locked and why ("No glucose data") | Bolus anyway with care, or a finger-stick BG check first | H: Insulin… (the full AAPS dialog with its own checks) stays reachable from the More sheet, the same as from the full overview. The quick buttons stay locked (the owner decided the same for the widget calculator pill, 25 Oct) |
| **Shower / swimming** | daily | Nothing special (pod is IP28) | Nothing | Do not offer the "Bathing" scene (disconnects the pump, zero basal) as a default |

### 4.5 Rarer days

| Moment | Freq. | Must SEE | Must DO | Placement |
|---|---|---|---|---|
| **Travel: flight / airplane mode** | few/year | That the loop still runs (Bluetooth stays on) | Nothing | V: loop indicator |
| **Time zone change** | few/year | AAPS "time or time zone changed" notice; profile time shift advice | Profile time shift or re-select the profile (AAPS docs); take care with IOB | C: banner. F: profile switch |
| **DST change** (next 28 Mar 2027) | 2/year | "Loop paused after clock change, resumes 05:12" (SUSPENDED_BY_DST cannot be resumed by hand); "Bolus locked by the pod after time change until …" | Wait | C: loop indicator in words with end time; insulin buttons locked with this reason |
| **Sick day** | few/year | Persistently high BG, IOB, active scene or profile % | Sick-day scene (profile 150 %, 8 h) or "sick day, vomiting" (60 %, LGS, SMB off); more corrections; ketone checks (outside AAPS) | H: Scenes, Profile %. C: chip "Sick day · 150 % · 5 h left" while active |
| **Alcohol evening** | occasional | Active scene | Alcohol scene (TT 6,7, 80 %, LGS, SMB off, 12 h) | H: Scenes |
| **Driving** | occasional | BG and trend before driving | Driving scene (TT 6,0, 1 h) | H: Scenes |
| **Medical procedure / MRI / pod and sensor off** | rare | Loop mode | Open loop or disconnect the pump | H: loop indicator sheet (Disconnect, Open loop via full mode list), F |
| **Open loop waiting for acceptance** (e.g. during the medical-procedure scene) | rare | "Loop suggestion waiting" | Accept in AAPS | C: line with route to the full AAPS accept screen |
| **App starting / after reboot / after an update** | rare | "AAPS starting…" instead of buttons | Wait | C: all actions locked until initialised (WidgetLogic Block.NOT_INITIALIZED) |

### 4.6 Other people

| Moment | Freq. | Must SEE | Must DO | Placement |
|---|---|---|---|---|
| **Phone handed to the partner** | occasional | BG, trend, LOW in words, whether insulin is running | Give sugar; stop a running bolus if asked; never dose by accident | V: words, not colour alone. C: Stop on a running bolus, large. Insulin buttons: the existing confirmation, plus the existing AAPS bolus protection (`ProtectionCheck.Protection.BOLUS`, PIN or biometric) if he enables it (Q9). Optional H: an "If I am low" card (what to give, where the glucagon is). The emergency number belongs on Android's own lock-screen emergency info, not in AAPS |
| **Someone looks over his shoulder** | daily | n/a | n/a | Calm, non-medical look is a plus; no extra feature needed |

---

## 5. Control inventory

### 5.1 Visible (V): at most these

| Element | Why it must be visible | Notes |
|---|---|---|
| BG value + trend arrow + age | Answers "is it OK" | Fresh: plain age only when ≥ 6 min (lock widget AGE_WARN_MIN). Stale (≥ 12 min): smaller, dimmed, keeps its range colour plus a word ("last low"), never a harmless grey for a stale low. No data (≥ 30 min): "No data since 01:18" |
| Curve | "Where is it heading" and "how was the night" | Target band; LOW and HIGH lines; manual bolus and carbs markers. Prediction: open question (Q5) |
| IOB | Decision information for every insulin tap | Always next to or above the insulin buttons |
| 1 or 2 insulin buttons | His request | Same amounts as the widget and watch (default 0,5 / 1,0 U). Confirm path in §6 |
| Last manual bolus | Prevents stacking ("did I already?") | "1,0 U · 12 min ago"; quiet; can disappear after DIA or after a few hours (designer's choice) |
| Loop and data indicator (quiet glyph) | Lets him trust the screen | Tap opens the loop sheet (Suspend, Disconnect, Resume, mode list): the 2-tap rule |
| Way back to the full AAPS screen | Safety rule; partner; anything not here | One tap, always visible in every state, including error states |
| Handle / icon for "More" | Discoverability of the hidden controls | Swipe-up as an accelerator |

### 5.2 Contextual (C): visible only while true

| Element | Trigger | Tap does |
|---|---|---|
| Alarm banner | Any URGENT AAPS notification; NORMAL ones as a small counter | Opens the existing notifications sheet (acknowledge or snooze there) |
| LOW / URGENT LOW / HIGH words | BG below 3,9 / below 3,0 or falling fast below 3,9 / above 13,9 (watch and lock widget thresholds: 54 and 250 mg/dL) | n/a |
| Carbs action | BG low, predicted low, or "carbs required" | Opens the existing Carbs dialog (hypo TT logic included) |
| Carbs on board | COB ≥ 5 g (lock widget COB_MIN_G) | IOB/COB detail (existing chip dialogs) |
| TT chip | TT active: value, minutes left, reason or source (manual, automation, scene) | TT sheet: Cancel, other presets |
| Scene / profile chip | Scene active, or profile % ≠ 100, or a temporary profile | Scene banner actions (End) / profile screen |
| Basal chip | TBR 0 or high (widget rule, U/h only) | Loop detail |
| Running bolus row + Stop | Manual bolus in the queue or delivering | Stop (existing) |
| Loop words | Loop off, suspended, disconnected, DST-suspended, super bolus, open loop; loop late (amber) or stalled (red) | Loop sheet |
| Pod line | Within the warn threshold, alert, fault, no active pod, not reached | Dash tab |
| Sensor line | No data / warm-up; sensor near its end (if the age is known) | Sensor insert note / CGM source |
| Lock reason on the insulin buttons | Any `WidgetLogic.bolusBlock` result | Explains; where safe, offers "Open insulin dialog" (Q7) |
| "Time to eat" timer | AAPS 4 eat reminder running or rang | Stop / +5 min (existing banner) |
| Time-zone / DST notice | AAPS notification TIME_OR_TIMEZONE_CHANGE, RM SUSPENDED_BY_DST | Explanation |

### 5.3 Hidden (H): one "More" sheet, in order of how often he will need it

| # | Entry | Opens (existing AAPS code) | Freq. |
|---|---|---|---|
| 1 | Calculator | Bolus wizard (ElementType.BOLUS_WIZARD) | 0 to 2/day |
| 2 | Carbs | Carbs dialog | 0 to 2/day |
| 3 | Temp target | TT presets (AAPS defaults: Eating soon 5,0 / 45 min, Activity 7,8 / 90 min, Hypo 8,9 / 60 min; his own presets may differ), custom, Cancel | 0 to 2/day |
| 4 | Insulin… | Full Insulin dialog: other amounts, time offset, "record only" for a pen | rare |
| 5 | Scenes | Scene list (only the scenes he created; hide Bathing for Omnipod) | few/week |
| 6 | Profile | Profile switch / percentage | few/month |
| 7 | BG check / Sensor insert / Note | Careportal dialogs | few/month |
| 8 | Statistics (TIR, TDD) | Stats screen (the widget already shows them) | optional |
| 9 | Full AAPS | Same as the visible control | |

Element taps that are hidden accelerators (each also reachable another way):
tap loop indicator → loop sheet; tap IOB → IOB detail; tap TT chip → TT sheet; tap pod line → Dash tab; tap curve → time range (about 3 h ↔ 12 h); press and hold the curve → value at that time (the overview graph already does this); long-press an insulin button → calculator (optional).

### 5.4 Full AAPS only (F)

Pod activation and deactivation, priming, site rotation; settings and the simple-screen setting itself; profiles editor; automations; manual temp basal; extended bolus; calibration; notes, questions, announcements; history and treatments list; export and maintenance; objectives (never restrict this build); authorized clients; the open-loop accept screen.

---

## 6. Rules for the visible insulin buttons

1. **Same path as the widget and the Insulin dialog.** `WidgetBolusFlow` already delivers through the 4.x Insulin dialog path only (`BatchExecutor.prepare`: running mode and pump checks, bolus constraints, SMB pause, confirmation lines; then `commit` after the user confirmed). It never calls the command queue itself and never changes an amount. The simple screen should reuse it rather than build a third path.
2. **The same locks, first match wins** (`WidgetLogic.bolusBlock`): not an APS build, app not initialised, screen locked, pump not ready, loop/pump suspended or disconnected or super bolus, bolus running, no BG, stale BG (≥ 12 min), BG below 3,9, a bolus less than 60 s ago, invalid amount, amount constrained to zero. Add the DST pump lock as a readable reason. A locked button stays in place, greyed, with the reason in words.
3. **Confirm shows the decision information:** amount after constraints, BG and its age, IOB now and after, and the existing warnings (the watch confirm screen the owner approved on 17 Oct is the model: "≈" display-only values, warnings shown but not blocking). Confirmation expires after 60 s; refused when the amount or the newest bolus changed since it was shown (`acceptRefusal`).
4. **No escape trap.** When the lock is about data (no BG, stale), the full Insulin dialog stays reachable via More → Insulin…, as in the full overview. When the lock is about the pump (no pod, suspended, DST), no insulin path is offered from this screen.
5. **The widget quick bolus is switched off until it is tested on the device** (private design record). The simple-screen buttons should follow the same gate.

---

## 7. Always surface (never hidden, whatever the design)

| State | Detection (existing) | Shown as |
|---|---|---|
| Urgent low / low / very high | BG thresholds as watch and lock widget (54, 70, 250 mg/dL; falling fast) | BG block colour + word |
| Stale / no glucose | Age ≥ 12 min / ≥ 30 min | Dimmed value + "last low/high" or "No data since …" |
| Loop not running, late, stalled | LOOP_NOT_RUNNING notification; loop age. Existing thresholds differ: watch warns from 6′ (bad from 15′), lock widget amber from 15′ (red from 30′). Pick one and use it everywhere (Q10) | Loop words |
| Loop off / suspended / disconnected / DST / super bolus / open loop | RM mode | Loop words with end time |
| Pump/pod error, pod fault, pod alerts, bolus delivery failed, pump unreachable, pump driver not responding, zero delivery not set, carbs store failed | URGENT NotificationId entries | Alarm banner |
| Missed readings | BG_READINGS_MISSED (URGENT) | Alarm banner + no-data state |
| Running manual bolus | Bolus progress | Row with Stop |
| Carbs required | CARBS_REQUIRED | Banner + Carbs action |
| No active pod | Pump state | Pod line + insulin lock reason |
| AAPS not initialised | App state | All actions locked, "AAPS starting…" |

---

## 8. Information the decisions depend on (must sit next to the control)

| Control | Must be visible at the moment of the tap |
|---|---|
| Insulin buttons | BG + trend + age; IOB; last manual bolus; running bolus; lock reason |
| Carbs | BG + trend; COB; time since the last carbs; carbs required |
| Temp target | Active TT (value, minutes left, who set it); active scene |
| Loop suspend / disconnect | Current mode and its end time; IOB |
| Scene / profile % | Active scene or profile % and remaining time |

---

## 9. Deliberately left out of the simple screen (reachable in full AAPS)

Temp basal in % and the detailed basal line (only the basal chip when it deviates); autosens, AutoISF ratios and the current ISF (the owner wanted the ISF on the widget: candidate for a hidden detail, Q11); SMB detail; delta numbers next to the arrow (the arrow is enough; the watch shows the delta, so it can stay as an option); the four prediction lines; basal profile graph; secondary graphs (IOB, COB, deviations, activity); TDD, TIR, HbA1c (the widget shows them); a clock (owner: "I don't need this at all" for the widget; the status bar has one); profile name when it is the usual one (Q4); the normal target when no TT runs.

---

## 10. From simple to hard (suggested build ladder)

| Level | Adds | Risk |
|---|---|---|
| 0 | Pure view: BG block, curve, quiet indicators, alarm banner, "full view" control, setting to enable | None (read only) |
| 1 | Contextual states: LOW words, stale/no data, loop words, pod/sensor lines, running bolus + Stop, chips (TT, scene, basal, COB) | Low |
| 2 | Loop sheet from the indicator (existing running mode actions, 2-tap rule) and the TT sheet (existing presets, cancel) | Medium: existing logic with existing confirmations |
| 3 | Insulin buttons through `WidgetBolusFlow` + locks + confirm | Highest: dosing entry point, needs its own review and device test |
| 4 | More sheet: calculator, carbs (also contextual when low), Insulin…, scenes, profile, careportal, stats; gesture accelerators | Medium |

---

## 11. Checks the judge and beta testers can apply to every design

1. In the LOW state, no insulin control can be tapped, LOW is readable without colour, and a Carbs action is visible.
2. From every state, loop suspend is reachable in ≤ 2 taps (plus the existing confirm), and the "full view" control is visible.
3. With an URGENT notification active, the banner is visible on first sight and cannot be covered by a sheet that opens by itself.
4. IOB and the last manual bolus are on screen whenever an insulin button is.
5. A stale low never looks like a normal value.
6. Nothing jumps into the place of an insulin button when the state changes.
7. A running manual bolus shows Stop without scrolling.
8. A TT, scene or profile % that is active is visible, with minutes left and its source.
9. During "no active pod", the screen says so and the insulin buttons say why they are locked.
10. Every hidden control has a tap path through visible elements (no gesture-only path).
11. The 3 am test: dark, readable without glasses, one hand, no bright surface, nothing to mis-tap into insulin.
12. The partner test: someone who has never used AAPS can tell whether it is low and stop a running bolus.
13. Words, colours and thresholds match the watch faces and the widgets.
14. Nothing on the screen can be confused with the AAPS "Simple mode" preference.

---

## 12. Open questions for the owner

- **Q1** Which app wakes you for a low at night today: Juggluco, xDrip+, or the watch? (AAPS notifications are off, so AAPS itself cannot sound on the phone.)
- **Q2** One insulin button (opens a choice 0,5 / 1,0 / other) or two fixed buttons (0,5 and 1,0, like the widget)?
- **Q3** Should the TT control be a visible button, or only the TT chip (tap = presets) plus the More sheet?
- **Q4** Profile name: always visible as on the widget, or only when it is not the usual profile or not 100 %?
- **Q5** Curve: only measured values, or also the AAPS prediction (muted)? Default range 3 h? Night range 8 or 12 h?
- **Q6** SMBs: invisible, small curve markers, or the widget's "SMB 0,4" hint for 5 min?
- **Q7** When the quick buttons are locked because of missing or stale data: offer "Open insulin dialog" on the screen, or only via More?
- **Q8** Do you log "Sensor insert" in AAPS? If yes, the sensor-age thresholds need 15-day values (AAPS defaults are 9 / 10 days).
- **Q9** Should a bolus from the simple screen ask for PIN or fingerprint (existing AAPS bolus protection), for the times the partner holds the phone?
- **Q10** Loop warning: from 6 min (watch) or 15 min (lock widget)? One value for all surfaces.
- **Q11** Show the current AutoISF ISF anywhere (hidden detail on tap)?
- **Q12** Should TIR / TDD appear at all (the widget already has them), e.g. as one quiet line in the More sheet?
- **Q13** Words: English everywhere ("LOW", "No data"), or the German words of the watch and widgets ("TIEF", "Keine Daten")?

---

## 13. Sources

External
- AAPS docs, AAPS screens (AAPS 4 home screen, status lights yellow/red thresholds, QuickLaunch): https://androidaps.readthedocs.io/en/latest/DailyLifeWithAaps/AapsScreens.html
- AAPS docs, temp targets (activity TT timing, hypo TT set automatically with carbs when low, editable defaults): https://androidaps.readthedocs.io/en/latest/Usage/temptarget.html
- AAPS docs, time zone and DST with Omnipod Dash: https://androidaps.readthedocs.io/en/latest/DailyLifeWithAaps/TimezoneTraveling-DaylightSavingTime.html
- AAPS docs, Omnipod DASH (activation steps, keep spares, no recovery without spare pod): https://androidaps.readthedocs.io/en/latest/CompatiblePumps/OmnipodDASH.html
- LoopDocs, Loop status screen (HUD with loop status, glucose, pump; status row with bolus progress and alerts, tap to cancel a bolus; toolbar Carbs / Pre-Meal / Bolus / Overrides / Settings): https://itsmojo.github.io/loopdocs/operation/loop-settings/displays and https://itsmojo.github.io/loopdocs/faqs/safety-faqs
- Trio / iAPS user interface (status, graph, adjustment status for overrides and temp targets, action buttons; loop circle turns yellow after 5 min without a cycle): https://iaps.readthedocs.io/en/main/operate/interface.html and https://oiaps-tmhastings.readthedocs.io/en/dev/operate/interface.html
- Omnipod 5 app home screen (glucose + trend, sensor graph, IOB, last bolus, Bolus button greyed during a bolus or without a pod, mode indicator; Activity feature in a menu): https://www.omnipod.com/sites/default/files/Omnipod_5_Caregiver_Guide_iOs.pdf
- mylife CamAPS FX home screen (glucose, target range, Boost and Ease-off tabs, Auto mode switch): https://cumming.ucalgary.ca/sites/default/files/teams/90/mylife%20CamAPS%20FX%20app%20on%20your%20iPhone.pdf
- Tandem Control-IQ / Mobi quick reference (Sleep and Exercise behind an "Actions" item, an icon on the dashboard when on): https://www.tandemdiabetes.com/docs/default-source/quick-reference/quick-reference-control-iq-tandem-mobi-ml-1012939_a.pdf
- ADA 2025 hypoglycemia handout (15 g fast carbs, re-check after 15 min, repeat): https://professional.diabetes.org/sites/dpro/files/2025-05/hypoglycemia-hcp-5-27-25.pdf
- FreeStyle Libre 3 Plus (60 min warm-up, 15 days): https://consumerguide.diabetes.org/products/abbott-freestyle-libre-3
- Omnipod DASH (72 h, expiry alarms hourly from 72 h; IP28, bathing and swimming without disconnecting): https://www.omnipod.com/sites/default/files/2021-03/Beeping-Guide_UK_EN-GB_mmol_Omnipod-DASH.pdf and https://omnipod.com/about
- Alarm burden in CGM / AID users (JMIR Diabetes 2026 cross-sectional survey): https://diabetes.jmir.org/2026/1/e97122
- Dunn et al. 2018, flash glucose monitoring patterns (more frequent checking linked with better glucose metrics): https://pubmed.ncbi.nlm.nih.gov/29278709/
- NN/g, progressive disclosure (primary options visible, secondary on a subsidiary screen; simple, visible reveal mechanics): https://www.nngroup.com/articles/progressive-disclosure/
- Calm technology principles (smallest possible amount of attention; use the periphery): https://en.wikipedia.org/wiki/Calm_technology
- Apple HIG, widgets (glanceable; too dense is not glanceable): https://developer.apple.com/design/human-interface-guidelines/widgets
- Bottom sheet accessibility (do not rely on gestures alone; visible, labelled control): https://design.ovo.com/latest/components/bottom-sheet/accessibility-zW0zBTuq

Internal (read only; branch `integration/kusi-4.0.0-r6`)
- `kusi/widgets/.../WidgetLogic.kt` (bolus locks, stale 12 min / no data 30 min, low 3,9, German decimal comma)
- `kusi/widgets/.../WidgetBolusFlow.kt` (quick bolus through the Insulin dialog's BatchExecutor path)
- `kusi/widgets/.../LockWidgetLogic.kt` (urgent low 54, COB from 5 g, loop amber 15′ / red 30′, age warn 6′)
- `wear/.../watchfaces/common/FaceState.kt` (loop warn 6′ / bad 15′, urgent low 54, very high 250)
- `appshell/.../BolusProgressOverlay.kt` (modal bolus progress over every screen, SMBs excluded), `appshell/.../navigation/AppNavGraph.kt` (overview passed in as a slot)
- `ui/.../runningMode/RunningModeScreen.kt` (suspend 1/2/3/10 h, disconnect 15 min to 3 h, resume, reconnect)
- `ui/.../scenes/SceneTemplate.kt` (scene templates and their actions)
- `ui/.../carbsDialog/CarbsDialogViewModel.kt` (hypo TT ticked below 72 mg/dL)
- `core/data/.../Constants.kt` (default TT presets), `core/keys/.../BooleanKey.kt` (`GeneralSimpleMode`, key `simple_mode`), `core/keys/.../IntKey.kt` (status-light thresholds)
- `core/interfaces/.../notifications/NotificationId.kt` (URGENT and NORMAL notification ids)
- The switch checklist of 28 Nov (private design record: settings, DST lock, simple-mode stop condition, widget quick bolus off)
