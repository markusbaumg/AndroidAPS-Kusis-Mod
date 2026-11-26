# AAPS kusi home-screen widget: FINAL spec (v1, 23 Oct 2026)

Design only. No code has been changed. This spec is implementation-ready for `ui/.../widget/`.
Renders: `render_final.py` (run `python3 _docs/widget/render_final.py`). Every geometry number in the
script is in dp at the S24 density of 2.8125 px/dp, so the values carry over 1:1 into the XML.

| File | Shows |
|---|---|
| `final_4x2_normal.png` | 4x2 default, in range, bolus buttons on |
| `final_4x2_high_rising.png` | high + rising, BG with 4 characters at 52 dp, TIR and insulin orange |
| `final_4x2_low_falling.png` | low + falling: "TIEF", buttons dimmed, hypo guard turns a 91 % TIR orange with "5% tief" in the bar row |
| `final_4x2_stale.png` | no new data for 17′: struck grey BG, red age, stats dimmed, buttons dimmed |
| `final_4x2_bad_day.png` | TIR 72 red, 7 days 84 orange, insulin 46.0 against Ø 36.1 red |
| `final_4x2_loop_off.png` | "Loop aus" chip; buttons stay active |
| `final_4x2_buttons_off.png` | factory default: buttons off, the tray takes the full width |
| `final_4x1_compact.png` | 4x1 compact (no buttons) |
| `final_4x3_large.png` | 4x3 with week bars, motivation line and button row |
| `final_confirm.png` / `final_confirm_blocked.png` | the in-app bolus confirm and its blocked form |
| `final_sheet.png` | contact sheet of all widget renders |

## 0. Decision record

The base is the **"feasible"** concept (highest total over the three judge lenses, 24.5). It has no bitmaps, a TextClock,
large IOB and KH, and the smallest code footprint. The following runner-up ideas are grafted in:

| Graft | From | Why |
|---|---|---|
| 7 calendar-day **habit dots** under "TIR 7 Tage" (4x2) and **week bars** with weekday labels (4x3) | Ziel | The motivation the owner asked for; costs 7 tinted ImageViews and no bitmap |
| 7 days = the **last 7 whole calendar days**, the same numbers as AAPS → Statistik | Ziel | The owner can cross-check them, and the dots and the number always agree |
| Never-red **motivation line** ("Serie: 3 Tage ≥ 90 %", "Weiter so!", neutral "Ziel ≥ 90 %"), **4x3 only** | Ziel | Encourages without adding clutter to the 4x2 ("no bullshit") |
| TIR values are **floored** (89.6 shows "89", orange) | Ziel | Green has to be earned |
| **Hypo guard**: time below 3.9 ≥ 4 % caps green at orange, shown as a red "5% tief" | Glance / feasible | A high TIR bought with lows is never rewarded |
| Coverage counted in **5-min buckets, 70 %** | Family / Glance | Works for 1-min Libre and 5-min sensors alike |
| TDD baseline from **≥ 3 valid days** | Ziel / Glance | The colour comes back a few days after a gap or a DB reset |
| IOB value **blue**, KH value **cream**, hero size | Glance | The owner called them "super important" |
| **"TIEF"** word, and a filled badge for urgent low | Family / feasible | Low never relies on colour alone |
| **Bolus buttons off by default**, per-widget switch | Ziel / flow | Safest default for a widget that doses |
| Buttons **stay active when the loop is off**; dimmed only for stale or low BG, a fast fall, no profile, a pump that is not ready or suspended, max bolus, or a bolus already queued | Family / Glance / flow | A manual bolus is legitimate with the loop open or off |
| Disabled button = **dashed outline + slash**, not dimming alone | Ziel | Unambiguous |
| Button shape = the watch's **rounded-square indigo bolus ball with a drop + "U"** | watch faces | The same object on phone and watch |
| Stats **dimmed to grey while BG is stale** | clinical lens | On a stale widget the only saturated colour is the red age |
| Thicker 6 dp TIR bar with a 90 % tick | clinical lens | Readable at a glance |
| Hardened bolus flow (`flow-final.md`) embedded in §9 | flow review | 18 holes closed |

Rejected: the big 76 dp ring (too dense in the 4x2 and needs a bitmap), the radial glow (noise; the clinical lens objected),
the TDD ▲/▼ triangle (one more symbol), rolling 7×24 h (does not match Statistik), and the "▲ über Woche" line (it compares
unlike windows).

---

## 1. Sizes and responsive buckets

minSdk is 31, so `RemoteViews(Map<SizeF, RemoteViews>)` is always available. Buckets:

| Bucket | Trigger (launcher-reported size) | Layout | Buttons |
|---|---|---|---|
| `compact` (4x1, 3x1) | height < 110 dp | §2.3 | never |
| `normal` (4x2, 5x2, 3x2) | 110 ≤ h < 230 dp | §2.1; width < 300 dp → §2.4 narrow | if the switch is on |
| `large` (4x3, 5x3, 4x4) | h ≥ 230 dp | §2.2 | if the switch is on |

Pass five SizeF keys: `SizeF(180f, 60f)` compact, `SizeF(180f, 110f)` narrow, `SizeF(300f, 110f)` normal,
`SizeF(180f, 230f)` and `SizeF(300f, 230f)` large. The system picks the largest key that fits the reported size, so a key must exist
for every bucket in §1: with only 250-wide keys the narrow layout (§2.4) could never be chosen. A narrow but tall widget (3x3)
uses the large layout, whose button row already sits on its own line. Also set `minResizeWidth="180dp"`.
The 5-column variants use the same layouts: the tray and the gap between the BG and IOB absorb the extra width.

`widget_info.xml` changes: `minHeight` 110 → **60dp**, plus `minResizeHeight="60dp"`, `targetCellWidth="4"`,
`targetCellHeight="2"`, `previewLayout="@layout/widget_preview_4x2"` (static layout with sample values) and
`description` unchanged. `widgetCategory` stays `home_screen` (no lock-screen widget, see the bolus flow H13).
Keep `updatePeriodMillis`; refresh stays on the existing per-minute and per-BG path.

## 2. Layouts (RemoteViews trees)

Legend: **TV** TextView · **IV** ImageView · **LL** LinearLayout · **FL** FrameLayout · **TC** TextClock · **V** View.
No bitmaps in any state: everything is TextViews, shape drawables, tinted vector drawables or ClipDrawable levels.
Remotable setters used: `setTextViewText`, `setTextColor`, `setTextViewTextSize`, `setViewVisibility`, `setInt(id, "setImageLevel", l)`,
`setInt(id, "setColorFilter", c)`, `setInt(id, "setPaintFlags", f)`, `setContentDescription`, `setOnClickPendingIntent`; everything else
(letterSpacing, fontFeatureSettings, includeFontPadding, dashed strokes) is static XML.

**Every label is set at runtime with `rh.gs(...)`** ("IOB", "KH", "TIR 24 h", "Ziel", weekday letters, …), never as `android:text`
in the layout XML. Layout strings are resolved by the launcher in the *system* locale, while `rh.gs` follows the AAPS language setting;
mixing the two gives half-German, half-English widgets. The XML may hold placeholders for the preview layout only.

### 2.1 normal 4x2 (default 360 × 172 dp, S24 1012 × 484 px)

Card padding 16 dp left and right, 14 dp top and bottom. Coordinates are from the card's top-left (y = text baseline where noted).

```
FL widget_root  (bg @drawable/widget_card: #0D1017 @ opacity pref, 1dp #FFFFFF14 stroke,
                 radius @android:dimen/system_app_widget_background_radius; click -> open AAPS)
└ LL vertical, padding 16/14/16/14
  ├ LL header (h 20)                                           baseline y 28
  │   TV header_left    13sp Semibold txt1 "Profil" + Spannable "  ·  "(txt3) + "Ziel 5.0"(txt2 Medium)
  │                     ellipsize end, weight 1. Status text replaces it (§5).
  │   LL chip (GONE by default) h 18, bg widget_chip_warn (#FFB547 @13 %, 1dp #FFB547 @63 %, r 9)
  │       IV ic_widget_pause 8dp tint warn · TV 11sp Semibold warn "Loop aus"
  │   TC clock          13sp Semibold txt1, format12Hour "h:mm" / format24Hour "HH:mm"   margin-start 10
  ├ RL hero (h 62, margin-top 6)                               BG baseline y 92
  │   TV bg            60dp Bold (setTextViewTextSize COMPLEX_UNIT_DIP), letterSpacing -0.02, range colour,
  │                    includeFontPadding false; 4 characters ("12.8", "22.2") -> 52 dp
  │   IV arrow         26 dp, 8 dp right of bg, top aligned to cap height; vector ic_widget_trend_{flat,up45,up,
  │                    down45,down,up2,down2}, setColorFilter(range colour); GONE when stale/none/unknown
  │   LL age_row       below arrow, baseline-aligned with the bg digits:
  │       TV low_word  "TIEF" 12sp Heavy bad (GONE unless LOW); URGENT_LOW: bg widget_badge_bad, text #14080C
  │       TV age       12sp Medium txt2 "vor 1′" (6-11′ warn; stale: Semibold bad)
  │   LL iob (alignParentEnd, end margin 76 from KH right edge)  right-aligned:
  │       TV iob_label "IOB" 10sp Bold caps txt3, letterSpacing 0.04
  │       TV iob_value 22sp Semibold ins #5AC8FA + Spannable " U" 13sp txt2   baseline = bg baseline
  │   LL kh (alignParentEnd)
  │       TV kh_label  "KH" · TV kh_value 22sp Semibold carb #F2E3C6 + " g"
  └ LL bottom (h 52, margin-top 14, horizontal)
      LL tray (weight 1, bg widget_tray #1B1F28 r 14, padding 10/0, click -> AAPS Statistik screen)
      │ ├ LL cell_tir24 (weight 34)  TV "TIR 24 h" 9.5sp Semibold txt2 (y+15.5)
      │ │                            LL [TV value 18sp Bold verdict "93" + "%" 10.5sp]
      │ │                            TV hypo "5% tief" 9.5sp Bold bad (GONE; when hypo-capped it is VISIBLE and the bar FL is GONE:
      │ │                               the cell is only ~63 dp wide with buttons on, there is no room next to the value)
      │ │                            FL bar (h 6, y+42): IV track (shape #2E3442 r3)
      │ │                                                IV fill  (clip drawable, level = floor(pct)*100, tint verdict)
      │ │                                                LL weights 90/10 with V tick 1.5×10 dp txt1 @92 %
      │ ├ LL cell_tir7 (weight 33)   TV "TIR 7 Tage" · value as above · LL dots: 7 × IV 6 dp, gap 2.4 dp
      │ │                            (oval; filled = widget_dot tinted verdict; hollow = widget_dot_hollow txt3)
      │ └ LL cell_tdd (weight 33)    TV "Insulin 24 h" · TV value 18sp Bold "34.2" + "U" · TV avg "Ø 36.1" 9.5sp Semibold txt3
      V gap 10 dp (dead zone: no click handler)
      FL btn1 52×48 dp ┐ 8 dp gap   (GONE when the switch is off -> tray takes the full width)
      FL btn2 52×48 dp ┘ right edge = card padding
          bg widget_bolus_bg (#7888FF @16 % fill, 1.6dp #7888FF stroke, r 14) | widget_bolus_bg_disabled (white 2.4 % fill,
          1.4dp dashed txt3 @78 %, dash 4 / gap 3) + IV slash (vector, txt3 @35 %, behind the text)
          TV amount "+0.5" 16sp Bold #D6DBFF (y+23.5) · LL [IV ic_widget_drop 8dp tint #7888FF · TV "U" 10sp Bold #7888FF] (y+38.6)
          contentDescription "Bolus 0.5 Einheiten anfragen"
```

### 2.2 large 4x3 (360 × 284 dp)

- Header as in 4x2.
- Hero: BG 72 dp (4 characters: 62 dp), arrow 30 dp, age 13sp, IOB/KH 26sp with 10.5sp labels; the IOB column ends 90 dp left of the KH column. Baseline y 100.
- Tray (full width, y 112, h 104), two columns split by a 1 dp white @7 % divider at x 150:
  - Left: "TIR 24 h" 10.5sp, value 24sp Bold + "%" 12.5, bar 118×7 dp with the 90 % tick; "Insulin 24 h", value 20sp Bold + "U" and "Ø 36.1" 11sp txt3.
  - Right: "TIR 7 Tage" with the value "91 %" 13sp Bold verdict right-aligned on the same line, then **week bars**:
    7 × FL (14 × 36 dp, r 4): IV track + IV fill = vertical ClipDrawable (gravity bottom), level = clamp((pct−50)/50)×10000 (scale 50–100 %), tint verdict; a day without enough data = dashed outline drawable.
    Goal line: 1 dp V at 90 % (LL weights 20/80 in the bar area), txt1 @60 %. Weekday labels 9sp Semibold txt3 ("Mo"…"So", `SimpleDateFormat("EE", <AAPS locale from rh>)` with the trailing "." removed, oldest left, the rightmost is **yesterday**).
  - Motivation line 11sp Semibold (§4.4).
- Button row (y 226, h 44): TV "Bolus · Bestätigung in AAPS" 11.5sp Medium txt3 left; two buttons 80×44 dp, 10 dp apart, right-aligned: "+0.5" 17sp Bold, drop, "U" 11sp, in one line.

### 2.3 compact 4x1 (360 × 84 dp)

One row, padding 16: BG 46 dp + arrow 22 dp + age 11sp (no header, no clock, no profile). Then IOB and KH columns (20sp values, 9.5sp labels;
the KH column ends 14 dp left of the TIR cell, the IOB column 66 dp further left), then a TIR 24 h mini cell 62 dp wide ("TIR 24 h" 9.5sp, value 20sp,
bar 5 dp). **No bolus buttons** (no safe target at this size), no 7-day data, no insulin.
Status priority (§5) is shown by replacing the age text ("Loop aus", "Kein Profil").

### 2.4 narrow (width < 300 dp, e.g. 3x2)

Header: profile (ellipsized) + clock only, "Ziel" hidden. Hero unchanged (BG fixed in dp). Tray drops the insulin cell (TIR 24 h, TIR 7 Tage).
Buttons keep 52 dp. With buttons on, the tray holds only TIR 24 h and TIR 7 Tage. A narrow widget of height ≥ 230 dp uses the large layout
(buttons in their own row, §1); there is no other "second row" variant.

### 2.5 Tap targets

| Area | Action |
|---|---|
| header + hero | open AAPS MainActivity (existing `PendingIntent`, requestCode 0) |
| tray | open AAPS Statistik (TDD/TIR) screen: explicit intent to the existing stats activity, requestCode 1 |
| bolus buttons | §9 (requestCode `0x5B00 + widgetId*4 + slot`) |
| dead gap of 10 dp between the tray and the buttons | none |

## 3. Tokens

### 3.1 Colour (the same values as the watch family, `_docs/watchfaces/designsystem/states.md` §3)

| Token | Hex | Use |
|---|---|---|
| card | `#0D1017` @ opacity pref (default 90 %, min 70 %) | card; stays dark on light wallpapers on purpose |
| cardLine | `#FFFFFF` @ 8 % | 1 dp hairline |
| tray | `#1B1F28` | stats tray |
| track | `#2E3442` | bar and dot track |
| txt1 / txt2 / txt3 | `#EEF1F7` / `#9AA6C4` / `#6F7A99` | primary / secondary / dim (labels, Ø) |
| good | `#3DDC97` | BG in range, TIR ≥ 90, insulin ≤ 105 % |
| warn | `#FFB547` | BG high, TIR 80–89 or hypo-capped, insulin 105–120 %, age 6–11′, "Loop aus", "Kein Profil" |
| bad | `#FF5A6E` | BG low, TIR < 80, insulin > 120 %, stale age, "TIEF", "5% tief" |
| stale | `#8A93A8` (digits drawn in txt2) | stale BG |
| ins | `#5AC8FA` | IOB value |
| carb | `#F2E3C6` | KH value (cream: deliberately not amber, so it never reads as "warn") |
| ball | `#7888FF` stroke, 16 % fill; amount `#D6DBFF` | bolus buttons (indigo, never a status colour) |
| confirm OK | `#5C6CF0` | the filled "abgeben" button in the confirm |

The BG range uses the AAPS low and high marks (`OverviewLowMark`/`OverviewHighMark`, which the existing `lastBgData.isLow/isHigh` already use).
On the owner's settings these are 3.9 and 10.0. TIR always uses the fixed `Constants.STATS_RANGE_LOW_MMOL`/`STATS_RANGE_HIGH_MMOL`
(3.9–10.0 = 70–180 mg/dL). Urgent low = sgv < 54 mg/dL (states.md). Dynamic colour (Material You) is not used: the range colours must mean the same on phone and watch.

### 3.2 Type (Android `sans-serif` / `sans-serif-medium`, `fontFeatureSettings="tnum"` on every number)

| Role | 4x2 | 4x3 | 4x1 | Weight | Font scale |
|---|---|---|---|---|---|
| BG | 60 dp (4 chars 52) | 72 (62) | 46 (40) | Bold | **fixed in dp** |
| IOB / KH value | 22 | 26 | 20 | Semibold | ×min(fs, 1.15) |
| Stat value | 18 | 24 / 20 | 20 | Bold | capped 1.15 |
| Bolus amount | 16 | 17 | — | Bold | capped 1.15 |
| Header, clock | 13 | 13 | — | Semibold / Medium | capped 1.15 |
| Age | 12 | 13 | 11 | Medium | capped 1.15 |
| Motivation | — | 11 | — | Semibold | capped 1.15 |
| Labels (caps for IOB/KH) | 9.5–10 | 10.5 | 9.5 | Semibold/Bold | capped 1.15, autoSize min 8sp |

Font scale rule: the provider reads `configuration.fontScale`. Above 1.15 it sets every size explicitly in dp as `sp × 1.15`.
Numbers are never ellipsized.

## 4. Metrics

### 4.1 TIR 24 h ("TIR 24 h"), rolling

- Window: `now − 24 h … now`. This is not "today since midnight", which restarts at 00:00 with a handful of readings (100 % at 00:10) and in the morning measures mostly the night.
  The label never says "heute".
- Source: `persistenceLayer.getBgReadingsDataFromTimeToTime(now − 24h, now, true)`.
- Rule (identical to `TirCalculatorImpl` as called by Statistik): `low = Constants.STATS_RANGE_LOW_MMOL × Constants.MMOLL_TO_MGDL`
  = 3.9 × 18.0 = **70.2**, `high = STATS_RANGE_HIGH_MMOL × 18.0 = 180.0`. value < 39 is excluded (error), 39 ≤ v < 70.2 below,
  70.2 ≤ v ≤ 180 in range, > 180 above. Sensor values are integer mg/dL, so **70 counts as below** (as in Statistik). Use the constants,
  never the literals 70/180, or the widget and Statistik disagree on every reading of exactly 70.
  `pct = inRange / (below + inRange + above) × 100`, `belowPct` likewise.
- Coverage: count distinct 5-min buckets that hold at least one valid reading. Fewer than 70 % of 288 (202) → value "--", grey empty bar.
- Display: `floor(pct)` + "%".

### 4.2 TIR 7 Tage, last 7 whole calendar days

- Window: `MidnightTime.calcDaysBack(7) … MidnightTime.calc(now)`, so yesterday and the 6 days before; today is excluded.
  This is exactly what `tirCalculator.calculate(7, 70.0, 180.0)` and AAPS → Statistik use, so the owner can cross-check it.
- Implementation: one query over that window inside `WidgetStatsCache`, with the same counting rule as §4.1, grouped by `MidnightTime.calc(ts)`.
  It also counts 5-min buckets per day. A unit test asserts the counts equal `tirCalculator.calculate(7, 70.2, 180.0)` (the constants above) on a fixture,
  including readings of exactly 70 and 180.
- The value is pooled over all 7 days (as in Statistik). It is shown when ≥ 5 days have ≥ 70 % coverage (202 of 288 buckets); otherwise "--".
- Dots and bars: one per day, oldest left. A day below 70 % coverage is hollow (4x2) or dashed (4x3).
- The value changes once per day. That is intended: the week is the stable reference, and the 24 h number is the live one.

### 4.3 Verdict colour (24 h value, 7-day value, each dot and bar)

| floor(TIR) | Colour |
|---|---|
| ≥ 90 | good |
| 80–89 | warn |
| < 80 | bad |
| **Hypo guard:** belowPct ≥ 4 (consensus < 4 %) and the colour would be good | warn, plus "N% tief" in bad (4x2: in place of the bar; 4x3: right of the value, also for 7 days). Not "↓N%", which reads as "TIR fell by N" |
| no data / coverage too low | "--" in txt3, empty bar, hollow dot |
| BG stale or none | value text kept, colour → txt2, dots → txt2 (history stays readable, but only the age is red) |

Why 80: it is below the owner's 90 % bar but far above the 70 % consensus. Orange means "a bit off" and red means "a clearly bad day" for a closed loop
that normally runs at 88–95 %. One bad evening visibly changes the 24 h colour.

### 4.4 Motivation line (4x3 only; first match wins; never red, never nags)

| # | Condition | DE | EN | Colour |
|---|---|---|---|---|
| 1 | TIR 24 h unavailable | Zu wenig Daten | Not enough data | txt3 |
| 2 | floor(TIR24) ≥ 90, not hypo-capped, streak ≥ 2 (consecutive whole days ≥ 90 and not capped, ending yesterday) | Serie: %d Tage ≥ 90 % | Streak: %d days ≥ 90 % | good |
| 3 | floor(TIR24) ≥ 90, not capped | Weiter so! | Keep it up! | good |
| 4 | otherwise | Ziel ≥ 90 % | Goal ≥ 90 % | txt3 |

### 4.5 Insulin 24 h (TDD), lower is better

- Value: `tddCalculator.calculateDaily(-24, 0)?.totalAmount` (basal + bolus + SMB, rolling 24 h; the same window as TIR 24 h). Display "34.2" + "U".
- Reference: the average of the valid whole days among the last 7 (yesterday and the 6 days before), shown as "Ø 36.1".
  It needs ≥ 3 valid days; otherwise there is no Ø and no colour (value in txt1).
- **Read-only**: do **not** call `tddCalculator.calculate(7, …)`. It writes every day it computes into the DB's TDD cache
  (`insertOrUpdateCachedTotalDailyDose`, `PumpType.CACHE`), the same rows the loop side and Statistik read. Instead, per day:
  `persistenceLayer.getCalculatedTotalDailyDose(midnight) ?: tddCalculator.calculateInterval(midnight, nextMidnight, allowMissingData = false)`,
  with `nextMidnight = MidnightTime.calc(midnight + 27 h)` (DST-safe, as TddCalculatorImpl does), and average the non-null days by hand.
  Nothing is stored. A unit test verifies `insertOrUpdateCachedTotalDailyDose` and `tddCalculator.calculate` are never called by `WidgetStatsCache`.
- `calculateDaily(-24, 0)` and `calculateInterval` return null when a profile is missing for any 5-min step (e.g. right after a DB reset): show "--".
- `r = value / Ø`:

| r | Colour |
|---|---|
| ≤ 1.05 (any lower value included) | good |
| 1.05 < r ≤ 1.20 | warn |
| > 1.20 | bad |

- No percentages, no arrows. The Ø next to the value explains the colour.
- Why relative: absolute U/day depends on weight, profile, sport and season, so a fixed cut-off would be always red or never red.
  With FCL and Lyumjev, daily insulin mostly follows food, so "more than my own week" is an honest, simple "ate more" signal. The TIR hypo guard
  keeps "less insulin because I ran low" from looking good overall.
- A very low TDD (occlusion, pod failure) is for the pump and loop alarms, not this widget. The insulin value is display-only: nothing in the loop reads it.

## 5. States

Status slot (the header's left text) uses the watch priority. Only one shows at a time: **Keine Daten > Kein Profil > Pumpe getrennt / Loop pausiert > Loop aus**.
Loop states are shown as the warn chip next to the clock, and the profile text stays.

| State | Trigger | Treatment | Buttons |
|---|---|---|---|
| normal | age < 6′, in range | `final_4x2_normal.png` | READY |
| aging | age 6–11′ | age text warn | READY (the confirm shows an "older than 5 min" warning) |
| high | BG > high mark | BG + arrow warn; 4 characters at 52 dp (`final_4x2_high_rising.png`) | READY |
| very high | > 13.9 / 250 | as high, no extra element (keeps the hero narrow for "22.2 ⇈") | READY |
| low | BG < low mark | BG + arrow bad, word "TIEF" before the age (`final_4x2_low_falling.png`) | DIMMED |
| urgent low | sgv < 54 mg/dL | as low, "TIEF" in a filled bad badge | DIMMED |
| fast fall | DOUBLE_DOWN / TRIPLE_DOWN or delta ≤ −10 mg/dL/5 min | double arrow | DIMMED |
| stale | age ≥ 12′ (the watch family's STALE, so phone and watch flip at the same minute) | digits txt2 + strike (`setPaintFlags STRIKE_THRU`, as Widget.kt does today), arrow GONE, age "vor 17′" Semibold bad, stats → txt2 (`final_4x2_stale.png`) | DIMMED |
| very stale | ≥ 60′ | BG "---", age "vor 2 Std" | DIMMED |
| no data | no BG ever / first start | BG "---" txt3, age "Keine Daten", stats "--", hollow dots, empty bars | DIMMED |
| no profile | `profileFunction.getProfile() == null` | header "Kein Profil" warn, IOB/KH "--" txt3, "Ziel" hidden | DIMMED |
| loop off | `loop.runningMode` is DISABLED_LOOP or OPEN_LOOP (not running closed/LGS, not suspended) | warn chip "Loop aus" with the pause icon next to the clock (`final_4x2_loop_off.png`) | READY (a manual bolus is legitimate) |
| suspended / pump disconnected | `runningMode.isSuspended()` | chip "Loop pausiert" / "Pumpe getrennt" | DIMMED |
| pump not initialised | `!activePump.isInitialized()` | no extra visual | DIMMED |
| bolus running | `commandQueue.bolusInQueue()` | no extra visual | DIMMED |
| just sent | `widget_bolus_last_at` < 60 s | the tapped amount shows "✓" in txt2 instead of "+0.5" | SENT |
| IOB 0 / KH 0 | value 0 | value in txt3 | — |
| carbs required | `loop.lastRun?.constraintsProcessed?.carbsReq > 0` and `lastRun.lastAPSRun` < 10 min old (the old widget's "\| 15 req") | the "KH" label is replaced by "+15 g nötig" in bad (10sp Bold); KH value unchanged | READY, but the confirm shows the warning pill "Loop: 15 g KH nötig" (§9.6) |
| fresh BG | age < 1′ (normal with 1-min Libre data) | age text "jetzt", never "vor 0′" | — |
| temp target | TT active | "Ziel" shows the effective target (`loop.lastRun.constraintsProcessed.targetBG`, else the TT, else the profile target), no chip, no colour (the owner does not want TT shown) | — |
| AAPSClient | `config.AAPSCLIENT` | same layout. Loop chip from `processedDeviceStatusData`; TIR from the synced BG; insulin from synced treatments (shows "--" if missing). | **GONE** always |
| switch off | factory default | the tray takes the full width (`final_4x2_buttons_off.png`) | GONE |

Button states (hint only; the activity decides, §9.3): **GONE** (no view, no PendingIntent), **READY** (indigo), **DIMMED** (dashed + slash;
the tap still opens WidgetBolusActivity, which shows only the reason and "Schliessen"), **SENT** (✓, same tap behaviour as DIMMED).

## 6. Data path and caching

- **Live values** (BG, age, arrow, IOB, KH, profile, target, loop state, button state) stay on today's in-memory path in `Widget.updateAppWidget`
  (`lastBgData`, `iobCobCalculator`, `trendCalculator`, `profileFunction`, `loop.runningMode`). Refresh: on every BG and the existing
  `ScheduleEveryMin` update. Clock = TextClock (updates itself). Age is recomputed each minute.
- **`WidgetStatsCache`** (`@Singleton`, `ui` module) holds:
  `tir24 (pct, belowPct, coverageOk, computedAt)`, `tdd24 (U, computedAt)`, `week (pooled pct, belowPct, 7 × day(pct, belowPct, ok), streak, tddAvg, validTddDays, forDay)`.
  - `requestRefresh()` is called from `updateWidget()`. It is single-flight (`AtomicBoolean`), runs on `aapsSchedulers.io`, never on the main thread.
  - TIR 24 h: recompute if older than **5 min** (one query, about 1 440 rows with 1-min Libre data, count only).
  - TDD 24 h: recompute if older than **10 min**, and 60 s after a bolus delivered via the widget.
  - Week (TIR 7 Tage, days, streak, Ø TDD): recompute when `forDay != MidnightTime.calc(now)` (first refresh after midnight), at app start, and while
    null at most every **30 min**. About 10 000 rows, once a day.
  - On an exception: log, keep the last values, try again at the next cadence. Never throw into the widget.
  - When a value changes, call `Widget.updateWidget(context, "WidgetStatsCache")` once. Cache misses show "--".
- The provider **never** queries the DB in `onUpdate`/`updateAppWidget`. None of these values feeds the loop, dosing or limits.
- Bitmap budget: 0 bytes (all vector, shape and clip drawables).

## 7. Formatting

- Numbers use the app's own `DecimalFormatter` and `profileUtil.fromMgdlToStringInUnits`, so widget and app always agree. The owner's phone currently shows "6.5",
  so the renders show a dot; a German-locale formatter shows "6,5" automatically. Never hard-code the separator.
- mg/dL: integers ("117"); thresholds 70/180; the same layout ("400" fits the 60 dp slot).
- Age: "jetzt" below 1′, "vor N′" (minutes, floored), "vor N Std" from 60′. IOB 2 decimals, KH integer, TDD 1 decimal, TIR integer (floored).

## 8. Strings (`ui/src/main/res/values/strings.xml` EN, `ui/src/main/res/values-de-rDE/strings.xml` DE)

The repo keeps German in `values-de-rDE` (Crowdin layout), not `values-de`; Android 7+ also serves it for de-CH and de-AT.
Text follows the AAPS language setting via `rh.gs` (see §2). The owner's current widget shows English ("25s ago"), so check the
AAPS language before judging the German renders. "Schliessen" uses the Swiss spelling on purpose (owner).

| key | DE | EN |
|---|---|---|
| widget_target | Ziel %1$s | Target %1$s |
| widget_age_now | jetzt | now |
| widget_age_min | vor %1$d′ | %1$d′ ago |
| widget_age_hours | vor %1$d Std | %1$d h ago |
| widget_no_data | Keine Daten | No data |
| widget_low | TIEF | LOW |
| widget_iob | IOB | IOB |
| widget_cob | KH | COB |
| widget_carbs_req | +%1$d g nötig | +%1$d g needed |
| widget_tir_24h | TIR 24 h | TIR 24 h |
| widget_tir_7d | TIR 7 Tage | TIR 7 days |
| widget_tdd_24h | Insulin 24 h | Insulin 24 h |
| widget_tdd_avg | Ø %1$s | avg %1$s |
| widget_below | %1$d%% tief | %1$d%% low |
| widget_motiv_streak | Serie: %1$d Tage ≥ 90 %% | Streak: %1$d days ≥ 90 %% |
| widget_motiv_good | Weiter so! | Keep it up! |
| widget_motiv_goal | Ziel ≥ 90 %% | Goal ≥ 90 %% |
| widget_motiv_nodata | Zu wenig Daten | Not enough data |
| widget_loop_off | Loop aus | Loop off |
| widget_loop_suspended | Loop pausiert | Loop paused |
| widget_pump_disconnected | Pumpe getrennt | Pump disconnected |
| widget_no_profile | Kein Profil | No profile |
| widget_bolus_btn | +%1$s | +%1$s |
| widget_bolus_hint | Bolus · Bestätigung in AAPS | Bolus · confirm in AAPS |
| widget_bolus_cd | Bolus %1$s Einheiten anfragen | Request %1$s unit bolus |
| widget_bolus_cd_blocked | Bolus %1$s Einheiten gesperrt | %1$s unit bolus blocked |
| widget_bolus_pref | Bolus-Knöpfe anzeigen | Show bolus buttons |
| widget_bolus_pref_summary | 0.5 U und 1.0 U, jedes Mal mit Bestätigung in AAPS | 0.5 U and 1.0 U, always confirmed in AAPS |
| a11y_tir | Zeit im Ziel 24 Stunden %1$d Prozent, 7 Tage %2$d Prozent | Time in range 24 hours %1$d percent, 7 days %2$d percent |
| wb_title | Bolus %1$s U | Bolus %1$s U |
| wb_subtitle | vom Widget · bitte bestätigen | from widget · please confirm |
| wb_glucose | Glukose | Glucose |
| wb_effect | Wirkung | Effect |
| wb_iob | IOB | IOB |
| wb_carbs | KH gedeckt | Carbs covered |
| wb_footnote | ≈ nur Anzeige: Dosis × ISF %1$s / IC %2$s (Profil) | ≈ display only: dose × ISF %1$s / IC %2$s (profile) |
| wb_ok | %1$s U abgeben | Deliver %1$s U |
| wb_cancel | Abbrechen | Cancel |
| wb_close | Schliessen | Close |
| wb_expires | Läuft ab in %1$d s | Expires in %1$d s |
| wb_expired | Abgelaufen – nichts abgegeben | Expired – nothing delivered |
| wb_nothing | Nichts abgegeben: %1$s | Nothing delivered: %1$s |
| wb_already_open | Bestätigung ist schon offen | Confirmation already open |
| wb_warn_falling | fällt | falling |
| wb_warn_recent | Letzter Bolus %1$s U vor %2$d′ | Last bolus %1$s U %2$d′ ago |
| wb_warn_near_max | Nahe Max-Bolus | Close to max bolus |
| wb_warn_aging | Glukose %1$d′ alt | Glucose %1$d′ old |
| wb_warn_trend | Trend unbekannt | Trend unknown |
| wb_warn_carbsreq | Loop: %1$d g KH nötig | Loop: %1$d g carbs needed |
| wb_blk_starting | AAPS startet noch | AAPS is starting |
| wb_blk_unlock | Erst entsperren | Unlock first |
| wb_blk_pump | Pumpe nicht bereit / Loop pausiert | Pump not ready / loop paused |
| wb_blk_queue | Pumpe gibt gerade einen Bolus ab | Pump is delivering a bolus |
| wb_blk_recent | Gerade eben %1$s U abgegeben | %1$s U was just delivered |
| wb_blk_stale | Glukose-Daten zu alt | Glucose data too old |
| wb_blk_low | Glukose tief · %1$s | Glucose low · %1$s |
| wb_blk_low_body | Unter %1$s gibt das Widget keinen Bolus ab. | The widget gives no bolus below %1$s. |
| wb_blk_fastfall | Glukose fällt schnell | Glucose falling fast |
| wb_blk_noprofile | Kein Profil | No profile |
| wb_blk_limit | Begrenzung aktiv – nichts abgegeben | Limit active – nothing delivered |
| wb_blk_changed | Inzwischen wurde ein Bolus abgegeben | A bolus was given in the meantime |
| wb_blk_waited | Zu lange gewartet | Waited too long |

## 9. Bolus buttons (hardened flow; merged from `flow-final.md`, adjusted to this visual)

Scope: the two buttons (+0.5 U / +1.0 U) and the smallest app-side path that turns a tap into a confirmed, delivered bolus.
**No change** to dosing math, loop, SMB/AutoISF, limits, constraints, InsulinDialog, DataHandlerMobile, CommandQueue,
the `Sources` enum, the database or the wear/weardata contract (no matched phone+watch reinstall is needed for this feature alone).

### 9.1 Holes closed (from the adversarial review of flows A and B)

| # | Attack / failure | Fix |
|---|---|---|
| H1 | Stale or replayed PendingIntent asks for an old dose | Intent carries **slot only** (1 / 2); the dose comes from constants in the activity. Action, data URI and `EXTRA_WIDGET_ID` must agree, else silent finish |
| H2 | Another app starts the activity | `exported=false`, **no intent-filter**, verified in the merged manifest. The widget receiver gets no bolus action (no broadcast trampoline) |
| H3 | Deleted widget's PendingIntent still held by the launcher | Per-widget switch, default **OFF**; a missing key means OFF → finish. `onDeleted` removes the key |
| H4 | A constraint silently reduces the dose | **Block**. A quick button delivers exactly its label or nothing |
| H5 | Float rounding at the 0.05 U step | Compare with `abs(a−b) < 0.001`; display via `decimalFormatter.toPumpSupportedBolus(x, bolusStep)` |
| H6 | Watch or InsulinDialog bolus queued between our check and `commandQueue.bolus()` (which does `removeAll(BOLUS)`) | Final check and call inside `synchronized(commandQueue) { if (bolusInQueue()) refuse else bolus(...) }` (same monitor as the `@Synchronized` methods) |
| H7 | Watch and widget confirms open at the same time | Snapshot the newest NORMAL bolus (id, timestamp) at show; refuse at OK if it differs. Plus the 60 s repeat block |
| H8 | Habitual "0.5 then 0.5" / double delivery after process death | 60 s block = pref `widget_bolus_last_at` (written **before** queueing, `abs()` for clock jumps) **or** any valid NORMAL bolus < 60 s; warn < 15 min. The lock is not cleared on a failed bolus |
| H9 | Dialog appears under the finger; pocket taps | 1 s OK input lock from first draw; OK disabled on first click; OK not default-focused; `filterTouchesWhenObscured`; `isInteractive` and keyguard re-checked at OK |
| H10 | Rotation, theme change or process death restores a confirm | `configChanges` (rotation, fold, uiMode, fontScale, density, locale); `savedInstanceState != null` → finish; `noHistory` + `excludeFromRecents` |
| H11 | Slow biometric, user walks away | Request cap **120 s** from the tap **and** 60 s confirm TTL from show; both re-checked at OK (`elapsedRealtime`) |
| H12 | APPLICATION protection bypassed (MainActivity never runs) | Query APPLICATION if locked, then BOLUS (same call as InsulinDialog.onResume) |
| H13 | Launched while locked | **Block** "Erst entsperren"; no `showWhenLocked`; widget category stays `home_screen` |
| H14 | Cold start: old RemoteViews still show buttons | `!config.appInitialized` → "AAPS startet noch", finish |
| H15 | Low mark misconfigured (0) | `BG < lowMark` **or** `BG ≤ 54 mg/dL`, any age |
| H16 | Progress activity blocked by background-start rules | `commandQueue.bolus(context=null)` while our activity is still resumed, then `finish()` |
| H17 | `getIsfMgdl()` runs AutoISF and writes its cache (a loop input) | Display ISF = `profile.getProfileIsfMgdl()` only; a unit test verifies `getIsfMgdl` is never called |
| H18 | Two widgets, or a second tap while open | `singleTask` + own `taskAffinity`; `onNewIntent` ignored with the toast "Bestätigung ist schon offen" |

Accepted residual risks: process death after OK and before the pump runs loses the bolus (same as InsulinDialog; the uel entry exists and the 60 s lock holds);
an accessibility service with click rights can press OK (same for every AAPS dialog); the watch path does not see widget boluses (pre-existing DataHandlerMobile behaviour; the widget side is covered by H7/H8).

### 9.2 Widget side

```kotlin
// only when the button state != GONE
fun bolusIntent(ctx: Context, widgetId: Int, slot: Int): PendingIntent {
    val i = Intent(ctx, WidgetBolusActivity::class.java)
        .setAction(ACTION_WIDGET_BOLUS)                                  // "app.aaps.ui.widget.BOLUS"
        .setData(Uri.parse("aaps-widget://bolus/$widgetId/$slot"))       // distinct per widget+slot
        .putExtra(EXTRA_WIDGET_ID, widgetId).putExtra(EXTRA_SLOT, slot)  // slot 1 = 0.5, 2 = 1.0; never a dose
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    return PendingIntent.getActivity(ctx, 0x5B00 + widgetId * 4 + slot, i,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
```

Visual mapping of the button state (computed from in-memory data and prefs only, no DB read per refresh):

| State | When | Look (§2.1) | Tap |
|---|---|---|---|
| GONE | switch off (default), AAPSClient, `!config.APS`, `!appInitialized`, compact size | view GONE, tray full width | — |
| DIMMED | BG stale/none/low/fast fall, no profile, pump not initialised, `runningMode.isSuspended()`, max bolus < amount, `bolusInQueue` | dashed outline + slash, txt3 | activity shows the reason, never OK |
| SENT | `widget_bolus_last_at` < 60 s | "✓" txt2 in place of "+0.5" | activity says "Gerade eben 0.5 U abgegeben" |
| READY | otherwise | indigo #7888FF | confirm |

Placement against accidental taps: bottom-right corner only, 10 dp dead gap to the tray, 8 dp between the buttons, never next to the BG; hidden in 4x1.
WidgetConfigureActivity gets one switch, "Bolus-Knöpfe anzeigen" (key `WidgetBolusButtons_<widgetId>`, default OFF). Amounts are fixed at 0.5 / 1.0 (owner decision 1).

### 9.3 Component

New translucent `WidgetBolusActivity` in `ui` (base `TranslatedDaggerAppCompatActivity`), plus one `@ContributesAndroidInjector` line in `UiModule`.

```xml
<activity
    android:name=".widget.bolus.WidgetBolusActivity"
    android:exported="false"
    android:taskAffinity="app.aaps.widgetbolus"
    android:excludeFromRecents="true"
    android:noHistory="true"
    android:launchMode="singleTask"
    android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden|uiMode|density|fontScale|locale|layoutDirection"
    android:theme="@style/Theme.MaterialComponents.Translucent" />
<!-- no intent-filter, no showWhenLocked, no turnScreenOn -->
```

### 9.4 Activity flow

```
onCreate(saved, intent)
 1  saved != null                                     -> finish()            (never restore)
 2  action/data/extras mismatch, slot not 1|2         -> finish()            (silent)
 3  AAPSCLIENT / !APS / switch for widgetId off       -> finish()            (silent)
 4  !appInitialized                                   -> "AAPS startet noch" -> finish
 5  keyguard locked                                   -> "Erst entsperren"   -> finish
 6  requestStartedAt = elapsedRealtime(); phase = PROTECTION
 7  if isLocked(APPLICATION): queryProtection(APPLICATION) ; then queryProtection(BOLUS)
       cancel/fail -> finish ; ok -> prepare()  (ignored if isFinishing or lifecycle < STARTED)
prepare()          (reads on aapsSchedulers.io, result on main)
 8  elapsedRealtime - requestStartedAt > 120 s        -> "Zu lange gewartet" -> finish
 9  snap = Snapshot.read(); v = WidgetBolusGuard.check(snap)
       Blocked(reason) -> blocked dialog (final_confirm_blocked.png) -> finish
       Ok(warnings)    -> confirm dialog (final_confirm.png); phase = CONFIRM
10  shownAt = elapsedRealtime(); shownAmount = snap.amountAfterConstraints
    shownNewestBolus = snap.newestNormalBolus?.(id, timestamp); consumed = AtomicBoolean(false)
    OK disabled for 1000 ms; auto-close at shownAt + 60 s ("Abgelaufen – nichts abgegeben")
onOk()
11  if !consumed.compareAndSet(false,true) return; disable OK
12  fresh = Snapshot.read() (io)                         ; on main:
13  WidgetBolusGuard.accept(confirm, fresh, nowElapsed) -> Expired | Blocked | Changed | Accept
       anything but Accept -> toast "Nichts abgegeben: <reason>" -> finish
14  prefs.widget_bolus_last_at = dateUtil.now()          (before queueing)
15  deliver (9.5) while still resumed
16  uiInteraction.updateWidget(ctx, "WidgetBolus"); WidgetStatsCache.scheduleTddRefresh(60 s); finish()
onNewIntent        -> ignore + toast while phase != NONE or isFinishing
onStop             -> cancel (consumed = true), finish   (home, recents, screen off, other app)
Cancel/back/outside -> finish, nothing delivered
```

BiometricCheck uses BiometricPrompt with a negative button, and PasswordCheck is a dialog in this activity, so protection does not stop it.
Verify on the S24. If Samsung's prompt does stop it, the user taps again; a failure means "no bolus".

### 9.5 Delivery (a copy of InsulinDialog's non-record-only branch, nothing else)

```kotlin
val dbi = DetailedBolusInfo().apply {
    eventType = TE.Type.CORRECTION_BOLUS
    bolusType = BS.Type.NORMAL
    insulin   = shownAmount            // == fresh after-constraints amount (checked in accept, tolerance 0.001)
    timestamp = dateUtil.now()
    notes     = "Widget"
    context   = null                   // CommandQueue starts BolusProgressHelperActivity (as for a watch bolus)
}
synchronized(commandQueue) {
    if (commandQueue.bolusInQueue()) { refuse("Pumpe gibt gerade einen Bolus ab"); return }
    uel.log(Action.BOLUS, Sources.InsulinDialog, "Widget", ValueWithUnit.Insulin(shownAmount))
    commandQueue.bolus(dbi, object : Callback() {
        override fun run() {
            if (!result.success) uiInteraction.runAlarm(result.comment, rh.gs(R.string.treatmentdeliveryerror), R.raw.boluserror)
            else automation.removeAutomationEventBolusReminder()
        }
    })
}
```

Constraints are applied three times: at show, at OK, and inside `commandQueue.bolus`. There is no record-only, no carbs, no TT, no time offset and never an auto-retry.

### 9.6 Confirm dialog (`final_confirm.png`)

A MaterialAlertDialog-styled custom view (`widget_bolus_confirm.xml`), not `OKDialog.showConfirmation`, because that has no input lock and no expiry.
Card #181B26, radius 28, width 328 dp. Same visual language as the widget and the approved watch confirm. "≈" marks display-only values.

- Header: 36 dp indigo ball with a drop, title **"Bolus 0.5 U"** 24sp Bold (the amount after constraints, pump-step formatted), subtitle "vom Widget · bitte bestätigen".
- Three rows (white @3.5 % tiles, radius 12):
  - **Glukose** "6.5 →" in range colour with the arrow, "vor 1′".
  - **Wirkung** "≈ −1.2 → ≈ 5.3" (dose × `getProfileIsfMgdl()`, converted to units).
  - **IOB** "3.85 → 4.35 U" (`ins` colour for the result). IOB now = bolus IOB + basal IOB, the same as Widget.kt.
  - **KH gedeckt** "≈ 5 g" (dose × `profile.getIc()`, carb colour), as on the approved watch confirm (BG drop, IOB now → after, carbs covered).
    Hidden when IC is null. Same source as `WearConfirmDetails`.
- Footnote "≈ nur Anzeige: Dosis × ISF 2.4 / IC 10 (Profil)". Card height 456 dp (4 rows).
- Warning pills (warn, never blocking): fällt (delta ≤ −5 mg/dL/5 min) · Letzter Bolus X U vor N′ (NORMAL < 15 min) · Nahe Max-Bolus (≥ 80 %) · Glukose N′ alt (5–11′) · Trend unbekannt · Loop: N g KH nötig (`carbsReq > 0` from a loop run < 10 min old: the loop predicts a low).
- Buttons: **"Abbrechen"** (left, outlined, initial focus) | **"0.5 U abgeben"** (right, filled #5C6CF0, input-locked for 1 s, `filterTouchesWhenObscured`). Footer "Läuft ab in 52 s".
- Blocked form (`final_confirm_blocked.png`): title struck through in bad, a red card with one reason, its number and "Nichts abgegeben.", and only "Schliessen".

### 9.7 Inputs (`Snapshot.read()`; each read in try/catch → null; all read-only)

| Input | Source |
|---|---|
| amount | slot constant: 1 → 0.5, 2 → 1.0; `HARD_MAX = 1.0` |
| amountAfterConstraints | `constraintChecker.applyBolusConstraints(ConstraintObject(amount, aapsLogger)).value()` |
| maxBolus | `constraintChecker.getMaxBolusAllowed().value()` |
| bolusStep | `activePlugin.activePump.pumpDescription.bolusStep` (display only) |
| pumpInitialized | `activePlugin.activePump.isInitialized()` |
| runningMode | `loop.runningMode` (`isSuspended()` = DISCONNECTED_PUMP, SUSPENDED_BY_PUMP/USER/DST, SUPER_BOLUS) |
| bolusInQueue | `commandQueue.bolusInQueue()` |
| bg, bgTimestamp | `iobCobCalculator.ads.lastBg()` |
| delta | `glucoseStatusProvider.glucoseStatusData.delta`, only if its date is within 60 s of bgTimestamp |
| arrow | `trendCalculator.getTrendArrow(iobCobCalculator.ads)` |
| lowMark (mg/dL) | `profileUtil.convertToMgdl(preferences.get(UnitDoubleKey.OverviewLowMark), units)` |
| profile / ISF / IC | `profileFunction.getProfile()`; ISF via `getProfileIsfMgdl()` **only**; IC via `getIc()` (display only, as WearConfirmDetails) |
| carbsReq | `loop.lastRun?.constraintsProcessed?.carbsReq`, only if `lastRun.lastAPSRun` is < 10 min old (warning only) |
| iobNow | `calculateIobFromBolus().round().iob + calculateIobFromTempBasalsIncludingConvertedExtended().round().basaliob` |
| newestNormalBolus | `persistenceLayer.getNewestBolusOfType(BS.Type.NORMAL)?.takeIf { it.isValid }` |
| lastWidgetBolusAt | SharedPreferences `widget_bolus_last_at` |
| keyguardLocked, interactive | `KeyguardManager.isKeyguardLocked`, `PowerManager.isInteractive` |
| nowWall / nowElapsed | `dateUtil.now()` / `SystemClock.elapsedRealtime()` (injected clocks in the guard) |

### 9.8 `WidgetBolusGuard` (pure Kotlin, unit tested), `check(snap)`: first match wins

| # | Condition | Result |
|---|---|---|
| 1 | amount not in {0.5, 1.0}, > 1.0 or NaN | HIDDEN (finish) |
| 2 | !appInitialized | BLOCK "AAPS startet noch" |
| 3 | keyguardLocked or !interactive | BLOCK "Erst entsperren" |
| 4 | !pumpInitialized, runningMode null or `isSuspended()` | BLOCK "Pumpe nicht bereit / Loop pausiert" |
| 5 | bolusInQueue | BLOCK "Pumpe gibt gerade einen Bolus ab" |
| 6 | `abs(nowWall − lastWidgetBolusAt) < 60 s` or newest NORMAL bolus `abs(age) < 60 s` | BLOCK "Gerade eben X U abgegeben" |
| 7 | no BG, BG age ≥ 12 min, or BG > 60 s in the future | BLOCK "Glukose-Daten zu alt" |
| 8 | BG < lowMark or BG ≤ 54 mg/dL (any age) | BLOCK "Glukose tief · 3.4" |
| 9 | arrow DOUBLE_DOWN/TRIPLE_DOWN or delta ≤ −10 mg/dL/5 min | BLOCK "Glukose fällt schnell" |
| 10 | profile == null | BLOCK "Kein Profil" |
| 11 | maxBolus null/NaN/≤ 0, amount > maxBolus + 0.001, or `abs(amountAfterConstraints − amount) ≥ 0.001` | BLOCK "Begrenzung aktiv – nichts abgegeben" |
| — | otherwise | OK + warnings (§9.6) |

`accept(confirm, fresh, nowElapsed)` at OK runs `check(fresh)` again and then:
- `nowElapsed − shownAt` outside `0..60 000`, or `nowElapsed − requestStartedAt > 120 000` → Expired.
- `abs(fresh.amountAfterConstraints − shownAmount) ≥ 0.001` → Changed.
- Newest NORMAL bolus (id, timestamp) differs → Changed "Inzwischen wurde ein Bolus abgegeben".
- SMBs in between do not refuse.

Constants are copied with a comment naming their twins (`WearConfirmDetails`, `FaceState`, `BolusRequestGuard`, `WEAR_CONFIRM_TIMEOUT_MS`).
A test pins 12 min, −5, −10, 15 min, 0.8, 54, 60 s, 1 s and 120 s.

### 9.9 Tests and checks

- Unit (JVM): every guard row alone and its priority over its neighbours. Boundaries: 11:59/12:00, +59/+61 s future, delta −9.9/−10.0/−4.9, lowMark ±0.1,
  54/55 mg/dL, 59.999/60.000 s lock (pref and DB, clock set back), maxBolus NaN/0/0.45/0.5, after-constraints 0.4999999/0.45, each RM mode,
  slot 0/3/−1. Accept TTL at 59 999/60 001 ms, request cap at 120 001 ms, newer NORMAL bolus → Changed, newer SMB → Accept.
- Delivery (mockito): exactly one `uel.log` and one `commandQueue.bolus` (CORRECTION_BOLUS / NORMAL / x / context null); a second OK → zero calls;
  every refusal → zero calls; `bolusInQueue` true inside the lock → zero; `getIsfMgdl` is never called.
- Widget stats: TIR counts equal `tirCalculator.calculate(7, 70.2, 180.0)` on a fixture (with readings of 70 and 180); coverage 201/202 buckets; floor 89.99 → 89; hypo cap at 3.9/4.0 %;
  TDD ratio 1.05/1.0501/1.20/1.2001; Ø with 2/3 valid days; motivation table rows.
- Run `:ui:testFullDebugUnitTest` (and `:plugins:automation`; 3 `TriggerStepsCountTest` failures there are pre-existing).
- Build: the merged manifest shows WidgetBolusActivity `exported=false` with no intent-filter. `adb shell am start -n …/app.aaps.ui.widget.bolus.WidgetBolusActivity` is refused.
- Manual on the S24 (owner present, quiet moment, BG flowing, no bolus running): tap 0.5 → cancel; tap → wait 60 s; tap → OK → progress → IOB +0.5 on the widget;
  double tap a button; double tap OK; a second widget while the confirm is open; rotate; screen off while open; home during the biometric prompt; tap within 60 s after a bolus; tap with the switch off.
  Check the widget at 4x1/4x2/4x3, at font scale 1.15/1.3, on a light wallpaper, and on 1-min data for a full day (cache cadence in the log, no main-thread DB access in StrictMode).

### 9.10 Footprint

New files in `ui/.../widget/`: `WidgetStatsCache.kt`, `WidgetTir.kt` (pure counting + coverage + verdict + motivation), `bolus/WidgetBolusGuard.kt`,
`bolus/WidgetBolusSnapshot.kt`, `bolus/WidgetBolusActivity.kt`; layouts `widget_compact.xml`, `widget_normal.xml`, `widget_large.xml`, `widget_preview_4x2.xml`,
`widget_bolus_confirm.xml`; drawables (card, tray, chip, badge, bolus bg ready/disabled, slash, drop, dot, dot hollow, bar track/fill clip, week bar clip, 7 trend vectors, pause);
strings in `values/` and `values-de/`; tests `WidgetTirTest`, `WidgetBolusGuardTest`, `WidgetBolusDeliveryTest`.
Edited files: `Widget.kt` (new binding; the delta, basal and autosens code is removed from the widget only), `WidgetConfigureActivity.kt` + its layout (switch),
`widget_info.xml`, `ui/src/main/AndroidManifest.xml` (+1 activity), `UiModule` (+1 line).
Unchanged: everything else, in particular InsulinDialog, DataHandlerMobile, CommandQueue, constraints, the loop, AutoISF, Sources, the DB and wear.

---

## Owner decisions (defaults chosen)

1. **Bolus amounts** are fixed at 0.5 U and 1.0 U (the watch defaults; hard maximum 1.0). Configurable amounts are not offered.
2. **Bolus buttons are OFF by default**, one switch per widget in its settings ("Bolus-Knöpfe anzeigen").
3. **Loop off** keeps the buttons active. Pump suspended or disconnected, low BG (< low mark or ≤ 54 mg/dL), fast fall, stale data (≥ 12′), no profile and max bolus block them. These are blocks, not warnings.
4. **Stale threshold: 12 min**, as on the watch. With 1-min Libre data it could be stricter (5–10′); it is one constant.
5. **Repeat block: 60 s** after a widget or any NORMAL bolus. There is a warning pill under 15 min.
6. **Logging**: `Sources.InsulinDialog` with note "Widget". There is no new `Sources.Widget`, which would need 5 more files and a DB enum change.
7. **Protection**: the AAPS APPLICATION and BOLUS protection apply as configured. If BOLUS protection is "none", the unlocked phone and the confirm are the only gates. Forcing a biometric for the widget is not the default.
8. **Last day = rolling 24 h** ("TIR 24 h", "Insulin 24 h"), never "since midnight".
9. **7 days = the last 7 whole calendar days**, the same as AAPS Statistik. It changes once a day; the dots and bars are those days.
10. **TIR colours**: ≥ 90 green, 80–89 orange, < 80 red, floored. The hypo guard (≥ 4 % below 3.9) caps green at orange and shows "N% tief".
11. **Insulin colours**, relative to your own 7-day Ø (≥ 3 days): ≤ 105 % green (lower is always green), ≤ 120 % orange, above that red. No percentages are shown.
12. **Motivation line** only in 4x3; the 4x2 motivates with the 7 day dots. It is never red.
13. **Decimal separator** follows the app's formatter (the phone shows "6.5" today, so the renders use a dot).
14. **Card stays dark** on light wallpapers. Material You dynamic colour is off, so the range colours mean the same as on the watch.
15. **4x1 has no bolus buttons.** AAPSClient never shows them.
16. **Temp target is not shown** as a chip: "Ziel" is the effective target, with no colour.
17. **Phone and watch** do not need a matched reinstall for this feature (the weardata contract is untouched). The watch path will not see widget boluses in its own 60 s check (possible later change, separate review).

## Completeness check (critic pass, 23 Oct 2026)

Fixed in this pass: SizeF keys so the narrow layout is reachable; labels via `rh.gs` (AAPS language, not launcher locale);
TIR thresholds = Statistik's 70.2/180 constants; TDD path read-only (no writes to the DB TDD cache); hypo note "5% tief" instead of the
ambiguous "↓5%" (and it now fits the 63 dp cell); "jetzt" for age < 1′; carbs-required state and confirm warning; "KH gedeckt" row in the
confirm (parity with the approved watch confirm); `values-de-rDE`; EN "COB"; blocked-button contentDescription; 4x3 streak text now matches its bars.

Still open for the owner:
1. **AAPS language**: the current widget shows English strings, so the app may be set to English; the widget will then show "TIR 7 days", "COB", "now".
2. **Unit "U" vs "IE"** in German (watch default "U"; same decision applies here).
3. **Carbs required**: warning only (default). Making it a block would be stricter than the watch.
4. **"Ziel" during a temp target** shows the effective (TT) value without marking it; the owner said no TT, so confirm that a silently
   changed "Ziel" is fine, or show the profile target only.
5. Failure alarm after the confirm has closed uses `uiInteraction.runAlarm` (an activity, since AAPS notifications are off); on Android 14+
   background-start rules apply exactly as for a watch bolus. Verify on the S24 with a forced failure (e.g. pod out of range) before relying on it.
6. Not rendered: narrow 3x2, no data, no profile, carbs required, AAPSClient. Their rules are in §2.4 and §5.

