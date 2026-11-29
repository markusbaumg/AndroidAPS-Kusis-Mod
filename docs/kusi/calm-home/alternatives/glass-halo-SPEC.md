# Glass-Halo: Simple home for AAPS 4 (kusi)

Designer: glass-halo. This is an optional start screen, **off by default**. It is a view over the existing AAPS logic: it adds no dosing logic and no new alarms.
Canvas: Galaxy S24 portrait, 384 × 832 dp. All values are synthetic, in mmol/L with a decimal comma; labels are English.

**The idea in one line:** the owner's Halo watch face, grown to phone size. The glucose value sits inside its range halo, and below it are one soft curve and two glass buttons. Whatever is not needed right now is quiet or one tap away.

Mockups: `NN_name_{dark,light}.png` in this folder (16 screens × 2 themes). There are contact sheets `_sheet_dark.png` and `_sheet_light.png`, and a colour-vision check `_sheet_cvd.png`. Sources: `src/gen.py` (tokens and components), `src/render.sh`, `src/sheets.py`.

---

## 1. Layout (top to bottom; One UI: view at the top, act at the bottom)

| Zone | dp (calm) | Content | Tap |
|---|---|---|---|
| Status bar | 0–32 | System | – |
| Top row | 42–82 | **Full AAPS** glass pill, right, always visible | Swaps in the stock overview in place |
| Status row (contextual) | 92–136 | One amber row for level-2 states: "Sensor app silent since 16:20". The halo shrinks to make room | Opens the exact fix (BG source, Dash tab…) |
| Urgent banner (contextual) | 92–176 | Solid vermilion banner for any URGENT AAPS notification, with title, one-line body and an action pill ("Pod ›"). It cannot be dismissed here | Opens the fix or the notification sheet |
| **Halo** | ~106–370 | A 270° arc gauge, r = 132 dp, open at the bottom (as on the watch). A log scale from 2,2 to 22 puts in-range values at the top. The 3,9 and 10,0 ticks and a softly lit target zone sit on the track. The fill ramps from blue to the state colour, and a glowing bead marks the current value. Inside: the value (104 sp, 88 for 4 characters), the trend arrow in a glass circle (as on the Glass face), "delta · age" (17 sp), and the word pill when needed | Value → **Now** sheet (detail) |
| **Loop line** | in the halo gap | Glass chip: loop glyph + "Loop 1′". Only while the basal deviates or an SMB ran in the last 5 min, it adds what the loop is doing: "· Basal 1,80 U/h · SMB 0,40 U" or "· Basal 0 U/h". Loop states replace the text: "Loop 19′" (amber, gapped ring), "Loop suspended · 38′ left" (pause), "Loop · pump not ready" (cross) | **Loop sheet** (suspend, disconnect, modes) |
| Curve card | fills the rest | Glass card. 3 h back, 30 min forward. Fixed y-axis 2–14, extended only above 13,5. Target band 3,9–10 with a dashed low line. The line is drawn as a soft band (blurred 12 dp under a crisp 2,8 dp line), coloured by value. One muted dotted prediction. Bolus (blue) and carbs (cream) dots on the baseline. A running TT shows as a purple dotted line. "3 H" label at top left | Tap toggles 3 h / 9 h (night); press and hold scrubs |
| Context row (contextual) | above the facts | Only while true: **Carbs** action (low, predicted low, carbs required), or the **running bolus** with progress and **Stop** | Carbs dialog / Stop |
| Decision facts | ~628–672 | **IOB** (always, blue) · **COB** (only ≥ 5 g, cream) · **Last bolus** (amount · age, or "running") | IOB → Now sheet |
| Buttons | 684–752 | Two equal 68 dp glass buttons: **Insulin** and **Target**. Their meaning never changes. When locked, Insulin stays in place, greyed, with a lock icon and a one-word reason. A running TT shows inside Target: "Target 7,8 · 42′ left · auto", with a ring for the remaining time | Insulin sheet / Target sheet |
| More handle | 764–808 | "︿ More", visible and tappable; swiping up is an accelerator | More sheet |

The halo is the one large element. Everything else is either glass at low contrast (calm) or a word in a state colour (attention).

## 2. Type scale (system font: Roboto Flex on the device, tabular figures)

| Role | Size / weight |
|---|---|
| Glucose value | 104 sp / 600, −3,5 % tracking (88 sp for "13,2"; 96 sp in urgent) |
| Sheet title | 22 sp / 700 |
| Fact values | 21 sp / 600, unit 13,5 sp / 500 |
| Button label | 18 sp / 650; reason 13 sp / 600 |
| Delta · age | 17 sp / 500 |
| Row title | 16,5 sp / 600; row subtitle 13,5 sp |
| Loop line, tags | 14,5 / 13,5 sp / 600 |
| Labels (IOB, LAST BOLUS) | 12 sp / 600, caps, +7 % tracking |
| Axis labels, notes | 11,5–12,5 sp; the only text below 13 sp, never needed for a decision |

Font scaling up to 200 %: the curve card shrinks first, then the halo radius (minimum r = 104). Buttons and the facts row never wrap into each other; the facts row wraps to two lines.

## 3. Colour

Tokens come from the owner's widget and watch code (`#3DDC97`, `#FFB547`, `#FF5A6E`, `#D21F3C`, `#5AC8FA`, `#B388FF`, `#B4BED5` and the light inks `#0B8F5A`, `#8F4C00`, `#B8182F`, `#6A3FC8`), so a state means the same on wrist, lock screen, widget and app.

| State | Dark (OLED) | Light | Contrast (on bg) |
|---|---|---|---|
| In range value | near-white mint `#E6FAF0` (no green flood) | `#0F2A20` | 17,6 / 13,0 |
| High value | amber `#FFB547` | `#B86400` (large) · `#8F4C00` (small) | 10,9 / 3,7 large · 5,6 |
| Low value | vermilion `#FF5A6E` | `#D21F3C` (large) · `#B8182F` (small) | 6,3 / 4,5 · 5,6 |
| Urgent low | white on a filled disc `#A81B33` (deep, not glaring at 3 am) | white on `#D21F3C` | 7,3 / 5,3 |
| Stale | `#97A1B6`, struck through | `#6A7385` | 7,4 / 4,1 (large) |
| IOB · COB · TT | `#5AC8FA` · `#F2D29B` · `#B388FF` | `#0065A0` · `#8A5A00` · `#6A3FC8` | ≥ 7,2 / ≥ 5,0 |
| Secondary · tertiary text | `#B4BED5` · `#808A9E` | `#3A4354` · `#5B6476` | 10,3 · 5,5 / 8,5 · 5,1 |

Glass rules (lessons from the "Luft" glass widget and the Apple Weather critique): glass is only ever the container. Text sits on a near-solid backing and passes 4,5:1. Sheets are opaque (`#11151F` / `#F8FAFD`), so nothing from the screen behind bleeds through. The background bloom behind the halo takes the state colour at 10–34 % alpha: a peripheral cue, never the only one.

**Colour-blind safety.** No state is told by hue alone (checked in `_sheet_cvd.png`: Machado deuteranopia and protanopia, plus greyscale):
- **Position:** the bead sits left of the 3,9 tick (low), between the ticks (in range) or right of the 10 tick (high). The curve sits under, in or over the band.
- **Words:** URGENT LOW (white pill on a filled disc), LOW (filled pill), HIGH (outlined pill, from 13,9 as on the watch and lock widget), "No glucose · 20′".
- **Shape:** the filled disc only for urgent low; strike-through plus a hollow, dashed bead for stale; loop glyphs ring / gapped ring / pause / cross (the AAPS semantics); a lock icon on blocked buttons; the banner is a filled block with a warning triangle.
- No red/green pairs carry meaning. Vermilion is used instead of pure red, and there is no dark red text on black.

## 4. Motion and haptics

- **Calm:** nothing moves. On a new reading the bead glides along the arc (300 ms, ease-out) and the value cross-fades. No pulsing.
- **Urgent states only:** the urgent-low disc glow breathes (2 s period, 15 % amplitude). The banner slides in once. No new sounds or vibrations: AAPS and the CGM app keep their own alarms.
- **Sheets:** spring in (medium detent; More opens large). The scrim fades to 58 %. Swipe down or ✕ closes. Only one sheet at a time.
- **Hold to deliver:** the ring around the hand icon closes over 0,8 s, with light ticks at 0 / 50 % and a firm click at 100 %. Releasing early cancels silently. With TalkBack or Switch Access, the hold becomes a normal button: "Deliver 1,00 U, double-tap to confirm".
- Respect "Remove animations": cross-fades only. Nothing dismisses itself on a timer except the AAPS request expiry, which is shown as a countdown ("expires in 58 s").

## 5. Hidden controls (one level deep, each with a visible tap path)

| Control | Visible path | Accelerator |
|---|---|---|
| Suspend 1/2/3/10 h, disconnect 15′–2 h, resume, other modes | **Loop line** → Loop sheet (2 taps + AAPS confirm) | – |
| Insulin 0,5 / 1,0 U, Other… (stock Insulin dialog, including record only), Calculator | **Insulin** button → sheet | Long-press Insulin → Calculator |
| TT presets (Eating soon 5,0·45′, Activity 7,8·90′, Hypo 8,9·60′), Custom…, End | **Target** button → sheet | – |
| Carbs, Calculator, Insulin…, Scenes, Today (TIR ring 93 %, TDD, Ø), Pod and sensor life, Profile, Loop, BG check / note / sensor insert, Notifications, Full AAPS | **More** handle → sheet | Swipe up anywhere below the curve |
| Now: eventual BG, ISF, AutoISF factor, basal, target, profile, last SMB | Tap the **value** or **IOB** | – |
| Night view 9 h | Tap the **curve** | Press and hold to scrub values |
| Notification list | Banner tap; More → Notifications | – |

The tap counts: suspend for a shower takes 2 taps + confirm. A quick bolus takes Insulin → 1,0 → hold, three deliberate steps (the watch and widget remain the 2-step fast path). A TT preset takes Target → preset + AAPS confirm.

## 6. Code paths (no new dosing logic)

| Front | Existing path behind it |
|---|---|
| Insulin tiles + hold | `WidgetBolusFlow` → `BatchExecutor.prepare` (constraints, pump and running-mode checks, master-written confirmation lines shown verbatim) → hold = OK → `commit`. The same `WidgetLogic.bolusBlock` locks; the same gate `KUSI_QUICK_BOLUS`. **While that gate is off, the tiles are hidden and Insulin opens `Element(INSULIN)` unchanged.** The AAPS bolus protection (PIN/biometric) applies |
| Other… / Calculator / Carbs | `Element(INSULIN)` / `Element(BOLUS_WIZARD)` / `Element(CARBS)` (the hypo TT is ticked by the dialog itself below 4,0) |
| TT tiles / Custom / End | `QuickLaunchAction.TempTargetPreset(id)` with the master confirm / `Element(TEMP_TARGET_MANAGEMENT)` |
| Loop sheet | `Element(RUNNING_MODE)` actions and confirmations. Stage 1 opens the stock screen as is; the restyled sheet comes later and reuses the same view-model calls |
| Stop | Existing bolus-progress stop (manual) / pump-activity stop (SMB) |
| Banner | `NotificationManager` URGENT/IMPORTANT entries; auto-opens the notification sheet like the stock overview |

The host (thin `// KUSI: simple home` hook around the overview slot) must re-host what the stock overview hosts: the auth-failed `finish()`, the URGENT sheet auto-open, the SMB pump-activity Stop, and the scene/automation action confirmation. Only one of the two screens is composed at a time.

## 7. Empty, error and edge states

| State | Shows |
|---|---|
| In range, calm | Halo, value, "Loop 1′", curve, IOB + last bolus, two buttons. Nothing else |
| High (10–13,9) | Amber value, bead past the 10 tick, loop line with basal/SMB (the loop is acting, which reduces stacking). COB appears |
| Very high (≥ 13,9) | Same, plus the HIGH outlined pill |
| Low (< 3,9) | LOW filled pill, vermilion value, Carbs action row, Insulin locked "Low glucose" |
| Urgent low (≤ 3,0 or falling fast < 3,9; 54 mg/dL literal) | Filled disc, URGENT LOW, ⇊, "Basal 0 U/h" on the loop line, Carbs action, Insulin locked |
| Stale (≥ 12′) | Value struck through and dimmed, hollow dashed bead, "No glucose · 20′". A stale **low** keeps vermilion and reads "last LOW". The status row offers the sensor app; the loop line goes amber; Insulin is locked "No glucose" (the full Insulin dialog stays in More) |
| No data (≥ 30′) | The value becomes "– –", with "No glucose since 16:20". Curve gap |
| Loop late / stalled | Gapped ring, amber "Loop 7′" from the shared threshold; cross plus vermilion from the bad threshold (owner to pick 6′ vs 15′, used on all surfaces) |
| Suspended / disconnected / DST | The loop line in words with the time left; Insulin locked with the reason |
| Pod fault / pump unreachable / no pod | Urgent banner with "Pod ›"; "Loop · pump not ready"; Insulin locked "No pod" |
| Bolus running | Context row "Bolus 0,40 of 1,00 U" + **Stop**; Insulin locked "Bolus running"; Last bolus "running" |
| After restart | Loop line "Loop –" (never "1′"); all actions locked "AAPS starting…" until initialised |
| TT active | Inside the Target button: value, time left, source ("auto" = automation); purple dotted line on the curve |

## 8. Left out on purpose (all still in Full AAPS)

- **Clock and date:** the status bar has them (the owner's widget decision).
- **Profile name in the calm state:** it shows in Now and More, and appears on the loop line only when not 100 % or a temporary profile is active (open question Q4).
- **Four prediction lines, the IOB/BAS graph, secondary graphs:** analysis, not a glance. One muted line is enough to say "where it's heading".
- **Delta as a large number:** kept small next to the age; the arrow carries the trend.
- **ISF, autosens, AutoISF factors, TBR %:** in Now. The loop line shows the basal only when it deviates.
- **TIR/TDD on the face:** in More → Today. They motivate but decide nothing.
- **Status lights (pod, sensor, reservoir) in the calm state:** shown in More. They surface as a status row at WARNING or CRITICAL.
- **A visible pause button:** rejected by the owner on the watch (17 Oct). Suspend lives behind the loop line instead.
- **Temp basal, extended bolus, settings, history, objectives, automations, pod wizard:** Full AAPS only.
- **The word "Simple mode":** the stock key `simple_mode` exists and changes max IOB. This screen is "Simple home", with its own kusi key `kusi_simple_home`, default false.

## 9. Simple to hard

1. **S0 read only:** halo, loop line, curve, IOB/last bolus, banner and status row, Full AAPS pill, setting. Insulin and Target open the stock screens.
2. **S1:** the Target sheet with one-tap presets (existing quick-launch path) and the TT state in the button.
3. **S2:** the More sheet and the Now sheet; curve tap for 9 h.
4. **S3:** the Loop sheet front (same running-mode actions).
5. **S4, only after the supervised device test of the widget quick bolus:** Insulin tiles + hold-to-deliver over `WidgetBolusFlow`.

## 10. Open questions for the owner

1. Insulin button: tiles + hold (shown), or always the stock dialog?
2. Loop-late threshold for all surfaces: 6′ (watch) or 15′ (lock widget)?
3. Is the prediction line on by default?
4. Profile name: always, or only when modified?
5. Status words in English (as the app) or German (as the watch: TIEF / HOCH / Keine Daten)?
6. Remember "Full AAPS" across app starts, or always open Simple home?
