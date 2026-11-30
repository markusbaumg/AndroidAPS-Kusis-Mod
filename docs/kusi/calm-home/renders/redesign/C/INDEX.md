# Calm home, design "Orbit" (C) renders (30 Nov 2026)

The setting Calm home → Design = Orbit (`kusi_calm_home_design` = `orbit`; Family stays the default). **Orbit with
satellites** (30 Nov 2026, the Orbit-watch spec V1 "watch-true", private design record): the owner's Orbit watch
face on the phone. One ring R 172 at the gutters (R 120 at least, in 2 dp steps) holds the SemiBold number
(clamp(0,58 R, 64, 100) dp, 100 at R 172) with the arrow beside it (its cap 0,44 R above the centre; build 1609), the
delta · age row at least 10 dp under the comma's ink (real font
metrics, checked), and the 3 h curve inside the ring (±0,68 R, down to 0,66 R; no fade at its right end). Four discs
sit on the ring in the watch's ball look, at the phone's own places (the watch's differ, DESIGN_AND_PLAN §11.15):
**COB** at 11 o'clock, **BASAL** at 1, **IOB** at 7 (over Insulin), **TARGET** at 5
(over Target; **TT** in violet while a temp target runs, a range on two lines when one does not fit). A disc is
r 26–32 dp (+2 at font 1,15 and more, larger where its text needs it), 48 dp to touch, drawn with the watch's ball
recipe (a dark body mixed toward the hue, the light from the upper left, a specular, a 1,5 dp rim). Lit only with
the number (`CalmLight`, unchanged): IOB blue, BASAL slate-blue, COB sand from 5 g; under 5 g COB and the profile
target are quiet. Values AAPS does not know yet are "–" with a dark rim, never "0" (S20). BASAL follows the Loop
sheet's pump line (`BasalNow`): stopped or disconnected "0" in text, a temp basal its rate (also 0), no APS, no profile
or the pump not initialized "–", else the profile basal. The facts are the quiet pills (facts compact, 30 Nov
2026): "IOB 1,25 U" over Insulin, a running TT's violet pill over Target; the last bolus, the carbs trace and the
TT's source and end one tap away in the card. Taps: IOB and a running TT's disc toggle their cards, BASAL the Loop
sheet, TARGET the Target action (none while viewing only), COB none; single taps only.
Robolectric renders of `CalmRedesignRenderTest` from the ship fixtures, synthetic data only.

The shape ladder (never colour alone, DESIGN_AND_PLAN §7) stays: calm is **open** (the rim open at the lower right,
the highlight at 10:30 while lit); **LOW closes** the ring (3 dp vermilion, every disc a dark well, the TT still
violet); **URGENT LOW** is always the compact form with the shared alarm block (Family's URGENT LOW block at full
width), then the disc row, then the curve (M1); **stale, no data and frozen dash** the ring (grey, the struck grey
number). Under an URGENT banner, or where the ring does not fit (R under 120 or the curve under its full size), the
compact form: line 1 (the number with its row, or the shared tile, block or struck grey number of the state), a row
of four discs r 22 (COB, IOB, TARGET, BASAL, 84 dp apart), the curve full width under it; line 1 goes down to the
fit floor first so the banner keeps its text (S10 in German). No disc takes a safety tone. The ring's air is split
evenly: the drawn discs sit as far under the status row as over the foot line, never more air under the ring than
over it (build 1609).

| File | State (brief) | Orbit | Light |
|---|---|---|---|
| `S1_in_range.png` | S1: in range 7,1 steady, 1 min (ship `01_in_range`): IOB 1,25 lit, BASAL 0,85, COB 0 and TARGET 5,5 quiet | ring R 172, open | lit |
| `S1a_reading_8min.png` | S1 with the reading 8 min old: "+0,1 · 8 min" under the number, the discs keep their values unlit | ring, open | unlit (age) |
| `S1n_in_range_night.png` | S1 at night: the discs' rims at × 0,7 | ring, open | lit |
| `S2_above_range.png` | S2: 14,0 rising, amber digits, ↑ beside them, HIGH in the row; COB 32 in sand, unlit with the number (ship `02_high_rising`) | ring, open | unlit |
| `S3_low_carbs.png` | S3: LOW 3,6, 15 g carbs needed, Insulin not locked, its normal label (owner, 30 Nov; ship `03b`): every disc a well | ring, closed | unlit |
| `S4_urgent_low_night.png` | S4: URGENT LOW 2,9 at 03:12, night: the shared block, the disc row, the curve with 3,9 / 3,0 (M1) | compact, shared block | unlit |
| `S5_no_glucose.png` | S5: no glucose for 20 min, struck grey number, NO DATA and "last reading 14:12" (ship `04`) | ring, dashed | unlit |
| `S18_no_data_45min.png` | No glucose for 45 min: "– –", NO DATA and "last reading 13:47", never the old value | ring, dashed | unlit |
| `S6_pod_fault.png` | S6: pod fault, the URGENT banner owns the top (ship `05_pod_fault`): BASAL "0" in text (M3) | compact | unlit |
| `S7_bolus_running.png` | S7: bolus running, Stop in its row (ship `06c`); IOB 1,70 on the pill and the disc, "Bolus running · 1,00 U" in the IOB card and the pill's words | ring, open | unlit |
| `S8_tt_loop_not_running.png` | S8: temp target 7,8 (TT disc) + loop not running 16 min: BASAL 1,40, the temp basal the pod runs | ring, open | unlit |
| `S8b_tt_running_loop_fine.png` | Temp target running, loop fine (ship `07b`): the violet TT disc and the TT pill "TT 7,8 · 1 h 12"; "Activity · set by you / Until 15:44" in its card (F2) | ring, open | lit |
| `S9_curve_12h.png` | S9: 0,5 s after a double tap on the curve: the 12 h chip | ring, open | lit |
| `S9b_curve_12h_caption.png` | S9b: the chip has faded, the settled "12 h" caption | ring, open | lit |
| `S11_bg_frozen.png` | BG frozen (ship `01q_bg_flat`): grey number, FROZEN? in the row | ring, dashed | unlit |
| `S12_pod_not_reached.png` | Pod not reached in the banner, said once (ship `05e`): BASAL 1,40, the temp basal the pod runs | compact | unlit |
| `S13_loop_paused.png` | Loop paused by you (ship `05b`): BASAL the profile's 0,85 the pod delivers | ring, open | unlit |
| `S1l_in_range_light.png` | S1 in the light palette: the discs on paper (the hue at 10 %, the rim at 70 % lit) | ring, open | lit |
| `S3l_low_carbs_light.png` | S3 in the light palette: paper wells | ring, closed | unlit |
| `S5l_no_glucose_light.png` | S5 in the light palette | ring, dashed | unlit |
| `S19_carbs_needed.png` | S19: in range 5,0 falling, AAPS asks for 7 g; the "Carbs needed" row with OK puts the light out | ring, open | unlit (row) |
| `S19n_carbs_needed_night.png` | S19 at night | ring, open | unlit (row) |
| `S19b_carbs_ok.png` | S19 two minutes after the OK: the row is gone, the number stays unlit while AAPS asks | ring, open | unlit (carbs) |
| `S19c_carbs_ok_more.png` | The OK was for 7 g, AAPS now asks for 15 g: the row is back | ring, open | unlit (row) |
| `S19d_low_carbs_no_ok.png` | LOW 3,6 asking for 15 g with an OK given before: the LOW row stays with Carbs eaten and its own OK (CHANGE 3: it hides the LOW row for 15 min at most), never the carbs OK | ring, closed | unlit (LOW) |
| `D3_carbs_hidden_undo.png` | CHANGE 3: S19 just after the OK: the 48 dp Undo strip holds the slot ("Carbs needed hidden · back by 15:02", Undo) for 6 s; AAPS's note goes only when it ends without Undo | ring, open | unlit (carbs) |
| `L1_low_hidden_undo.png` | CHANGE 3: S3 (LOW 3,6, 15 g) just after its OK: the strip "Low hidden · back by 14:47" with Undo; the number stays LOW | ring, closed | unlit (LOW) |
| `L2_low_hidden.png` | CHANGE 3: S3 after the strip: no row, the loop line under the number, the number still LOW; the row is back after 15 min, a fall of 0,5 mmol/L, URGENT LOW, lost data or 5 g more | ring, closed | unlit (LOW) |
| `D2_swipe_past.png` | CHANGE 3: S19 mid-swipe past 40 % (the finger still down, the last frame): the row slides, behind it eye-off and "Hide" in the row's tone | ring, open | unlit (row) |
| `S20_app_start_iob_cob_unknown.png` | New: just after the app starts, IOB and COB not known yet: "–" with a dark rim, never "0" (M6) | ring, open | lit |
| `S21_tt_range.png` | New: a range temp target 7,8–8,3 on the TT disc | ring, open | lit |
| `S22_negative_iob_zero_temp.png` | New: IOB −1,25 after a zero temp that still runs: BASAL "0" (a known 0) | ring, open | lit |
| `S23_compact_tt_banner.png` | New: pod not reached (URGENT banner) while a TT runs: the compact form with the TT disc and the pod's temp basal | compact | unlit |
| `S10_de_f130_745.png` | S6 in German at font 1,3 and 745 dp, the tightest frame: the compact form yields to the banner's AAPS text ("Okklusion um 14:27." whole, checked), the number at the fit floor | compact | unlit |
| `S1_de_f130_745.png` | S1 in German at font 1,3 and 745 dp: KH, BASAL, IOB, ZIEL | ring, open | lit |
| `S3_de_f130_745.png` | S3 in German at font 1,3 and 745 dp | ring, closed | unlit |
| `S4_de_f130_745.png` | S4 in German at font 1,3 and 745 dp, night | compact, shared block | unlit |
| `S5_de_f130_745.png` | S5 in German at font 1,3 and 745 dp: the ring does not fit, the compact line keeps the struck grey number and KEINE DATEN (M5) | compact, shared | unlit |
| `S7_de_f130_745.png` | S7 in German at font 1,3 and 745 dp (Stopp at 48 dp) | ring, open | unlit |
| `S8_de_f130_745.png` | S8 in German at font 1,3 and 745 dp: the 3-line loop row; the ring keeps its place, smaller | ring, open | unlit |
| `S11_de_f130_745.png` | BG frozen in German at font 1,3 and 745 dp ("FRAGLICH") | ring, dashed | unlit |
| `S14_de_f130_745_banner_low.png` | URGENT banner + LOW: the compact form with Family's LOW tile (the shared alarm form), the LOW row with KH gegessen | compact, shared (LOW tile) | unlit |
| `S17_de_f130_745_banner_no_readings.png` | URGENT banner + no readings: the compact form, the struck grey number, KEINE DATEN beside "letzter Wert 14:12" | compact | unlit |
| `S12_de_f130_745.png` | Pod not reached in German at 1,3 / 745: "Pod nicht erreicht" once with what the pod runs | compact | unlit |
| `S13_de_f130_745.png` | Loop paused in German at 1,3 / 745: "Loop von dir pausiert bis 15:32" | ring, open | unlit |
| `S15_de_f130_745_banner_bolus.png` | URGENT banner + running bolus in German at 1,3 / 745: "Keine Glukosewerte" said once, Stopp at 48 dp | compact | unlit |
| `S16_de_f130_745_banner_loop_low.png` | "Loop läuft nicht" in the banner during the LOW: Family's LOW tile in the compact form, the banner's whole AAPS text (checked) | compact, shared (LOW tile) | unlit |
| `S19_de_f130_745.png` | S19 in German at font 1,3 and 745 dp: "KH nötig" with OK and KH gegessen, both whole | ring, open | unlit (row) |
| `S8s_de_f130_745_scene_target.png` | A temp target set by a scene with a long name in German at 1,3 / 745: the TT pill at rest; "Szene Nachmittagsspaziergang" in the pill's words and its card (F4) | ring, open | lit |
| `S1_s24_747.png`, `S19_s24_747.png`, `S19p_s24_747_carbs_zero_temp_tt.png` | The S24 (747 dp at 450 dpi) in the app's text style; S19p: 15 g needed, a zero temp, an automation's TT 7,9 | ring, open | lit / unlit |
| `S1f_s24_747_forecast.png`, `S19pf_s24_747_forecast_carbs_tt.png`, `S8bf_s24_747_forecast_tt.png` | The S24 with the forecast on (review 1609 F1): the now line at 0,857 of the curve, the band right of it, all inside the ring above the TARGET disc | ring, open | lit / unlit / lit |

Fit (measured, in px, never a per-state flag): the ring takes the largest even R from min(172, half the width) down
to 120 that fits the height, keeps its upper discs 2 dp over the digits' cap and the curve at its full size
(`CurveMetrics.fullMinPx`, Orbit's value area 34 dp); else the compact form. The discs' text is measured
(`OrbitDiscFit`: the value 18 sp down to 12, the caption 10 sp down to 9, tracking first); where the floors do not
fit, the discs are drawn larger, never cut (EN "TARGET" at font 1,3 with a wider font). Every frame passes the clip
audit, the fit check, the light check and the orbit check (the form drawn is the state's, its shape on the screen).

## History

Review fixes (29 Nov 2026, "Calm home designs: review fixes"): the orbit no longer swells with the content. The
digits' ink is fitted (cap height 0,72 em), not their line box's corners, and the centred stack may slide inside
the orbit: D 168 at 7,1, with its age, at 14,0 with HIGH and in LOW (S1, S1a, S2, S3 check r = 84 ± 0,5), the
URGENT LOW disc D 160 (S4 checks r ≤ 80,5; it was about D 170 and S2 R 97,5). S10 in German keeps the banner's
AAPS text (checked: placed, height > 0). New: S18 (45 min without data), the light palette (S1l, S3l, S5l) and the
German S12, S13, S15 and S16. The rim's strokes and sweeps are built once per look, not on every draw.

## Distinct designs, step 1 (29 Nov 2026): the layout

The status row is the full-width top element (344 dp, one line in German at font 1,3); Full AAPS (left) and More
(right) are the bottom row's matching add-on pair, the notes chip between them (amber with "!" when important);
a red capsule segment with an action carries a chevron. Every frame without a sheet checks that Full AAPS is whole
on the screen and that the context row's fill is the shared, opaque soft tone. In German at
745 dp the one-line row gives the middle 15,5 dp: URGENT LOW (S4) shows the full curve at 113 dp, the disc R 77,5.

## Distinct designs, step 2 (29 Nov 2026): Orbit gets its own look

Built through the style slots (`CalmStyle`: backdrop, hero type, read group, curve frame, facts, controls, palette) on
the one shared screen; the status row, the banner and the rows (on the shared opaque base), the safety shapes, Insulin
and Target (stock dialogs only), Full AAPS and More are the shared ones, and the light rule is unchanged. New frames:
CR and CRn (the contact sheet's "carbs needed" rows, unlit) and S8s (a scene's long name in the facts, spec check 13).
The orbit's radius is checked in S1, S1a, S2, S3 (R 106 ± 0,5) and S4 (the URGENT LOW disc R 104 ± 0,5). The 120 px
contact sheet of all four designs: `../COMPARE.png`.

## Carbs needed: OK, panel nits (29 Nov 2026, "Calm home: one-tap OK for Carbs needed, panel nits")

The "Carbs needed" row (AAPS's carbsReq while glucose is not low) has a quiet OK beside Carbs eaten (no dialog). The OK
hides the row and dismisses AAPS's in-app CARBS_REQUIRED notification, as a dismiss in AAPS does; the row comes back
after 30 min, when AAPS asks for 5 g more, when glucose goes LOW or URGENT LOW, or after a carbs entry once AAPS asks
again (`CarbsAck`). The light stays out while AAPS asks for carbs. LOW and URGENT LOW rows have no OK. New frames:
S19 (was CR), S19n (was CRn), S19b, S19c, S19d and S19 in German at font 1,3; each checks the OK on the screen or
its absence (at least 48 × 48 dp). Panel nits: the banner's AAPS text drops a leading "<title>:" (X1, S16); the
missed-readings banner no longer repeats AAPS's "BZ-Werte fehlen" under "Keine Glukosewerte" (R3, S15, S17). The
Full AAPS and row-fill checks now run in every frame without a sheet (before, a sheet test that was always false
skipped them).

## Polish review fixes (29 Nov 2026, "Calm home polish: review fixes")

- Carbs OK: the loop's re-posted CARBS_REQUIRED note does not bring the notes chip back while the OK holds (S19 has
  AAPS's note and "1 note"; S19b has the re-posted note and no chip, checked). The OK also ends when a reading the
  screen has was below LOW since the OK (a low while the screen was off), when AAPS stops asking, and only a new
  carbs entry ends it (an extended-carbs part falling due does not).
- Halo: the curve's band lane at the spec's 42 % / 30 % / 55 % (it was about twice as strong); LOW is the closed 10 dp
  track with its threshold cuts, URGENT LOW a disc inside the closed track (Halo and Orbit no longer look alike in
  a low).
- Halo and Orbit: a LOW or URGENT LOW ring that would draw its digits smaller than Family's gives way to the shared
  alarm form (Family's tile or block at Family's size), so under an URGENT banner the banner's AAPS text is as
  whole as in Family (S16 checks it in every design; S10 too). Orbit's "last reading 14:12" and the age of a
  frozen value are the shared 13 sp line, not 11 sp caps.

## Build 1608 review (30 Nov 2026, "Calm home: arrow air, bottom row margin, measured chip labels, no empty band")

- Full AAPS, More and the notes chip measure their labels with the style they are drawn with (the app's Material
  text style, 0,5 sp tracking): on the S24 "Full AAPS" was cut in every design. `CalmWideFontTest` checks it at
  384 dp, font 1,0 and 1,3, EN and DE, with a wider font too; "AAPS" only when the measured label does not fit.
- The bottom row's drawn pills sit 6 dp lower in their 48 dp targets: 12 dp of air under Insulin and Target for
  Full AAPS and More (6 before), 14 dp for the notes chip; no height taken from the middle.
- Halo: the arrow 0,445 R under the centre (0,39) and at least 10 dp under the digits (4): its ink about 28 dp under
  the baseline, 17 dp under the comma's tail (about 22 / 11 before). Orbit: 10 dp under the digits (6).
- No empty band: the curve's full-size test compared 309 px with 110 dp (309,375 px at 450 dpi), so on the S24
  the curve dropped to its summary line with about 95 dp empty above the Carbs card. Now in pixels, and a summary
  that has the room becomes the plot again (or the room goes to the air).
- `S1_s24_747`, `S19_s24_747`, `S19p_s24_747_carbs_zero_temp_tt`: the S24 (747 dp at 450 dpi) in the app's text
  style. S19p is a busy state, synthetic: 5,0 steady, 15 g needed, zero temp basal, an automation's temp target
  7,9. Checked: no cut text, the plot (never the summary) down to the middle's bottom above the Carbs card.
- `S1f_s24_747_forecast`, `S19pf_s24_747_forecast_carbs_tt`, `S8bf_s24_747_forecast_tt` (review 1609 F1): the same S24
  with AAPS's forecast on (its line 30 min ahead, synthetic): calm, the busy state of S19p with a rising line,
  and a running TT.
- The bottom row (review 1609, every design): Full AAPS and More drawn 32 dp (was 36) in their 48 dp targets, 12 dp
  under Insulin and Target and 4 dp over the screen's bottom edge (they ended flush on the navigation bar).
  `COMPARE.png` (renders/redesign) has S19, S19p and S19pf on the S24 as its last three rows.

## Orbit with satellites (30 Nov 2026, "Calm home: Orbit with satellites like the watch")

The lens R 106 with the words in caps and the full-bleed curve and strip gave way to the watch's layout: the ring
R 172 with the number, the row and the curve inside, IOB, COB, BASAL and the target as four discs on it, the facts
as a foot line (see above). The safety shapes, the light rule, the banner, the rows and the bottom row are
unchanged; LOW keeps the closed ring, URGENT LOW the shared block, stale the dashed ring or the struck grey number.
New frames S20–S23. Checked by `OrbitRingTest` (R 172, IOB over Insulin, TARGET over Target, the row ≥ 10 dp under
the comma at font 1,0 and 1,3, the air under the ring, TalkBack words and order, the tap guard), `OrbitDiscsTest`
(each disc per state, no safety tone), `BasalNowTest` (the pump line's order) and `CalmWideFontTest` (the discs'
text at font 1,3 with a wider font).

## Orbit 1609: review fixes (30 Nov 2026, "Calm home 1609: review fixes")

- The number like the watch's tf600: SemiBold, clamp(0,58 R, 64, 100) dp (100 at R 172, was Light 84), its cap
  centred 0,44 R above the centre, smaller only where its cap would come within 2 dp of the upper discs or the
  unit's widest value with the arrow would reach within 8 dp of the rim. The digits' ink (not their tabular box)
  on the axis, the arrow's ink 0,15 × the size right of it (the 1608 "7,1" had 35 dp of gap).
- The air split evenly: the drawn discs sit as far under the status row as over the pills (was: at most 48 dp
  under the ring, 123 dp of black over it on the S24).
- §7 (amended 30 Nov, facts compact): the IOB pill "IOB 1,25 U" stands directly above Insulin in every state, also
  with a LOW row under the IOB disc; the last bolus is one tap away (the IOB card).
- The BASAL disc and the context row read the same temp basal in every fixture (the zero-temp fixtures carry
  their zero temp; `BasalNowTest` checks the disc against the basal state).
- The old lens code (moon, socket, caps words, the strip and the bleed) is gone; the disc fit searches by halves.


## Facts compact (30 Nov 2026, "Calm home: compact facts that light up on tap")

The facts row became two quiet pills in a 48 dp zone (12 above, the 28 dp pill, 8 below; 51,6 dp at font 1,3):
"1,25 U active" (or "1,25 U · ◇ 43 g" from 5 g of active carbs; Orbit "IOB 1,25 U") over Insulin, and over Target
the violet TT pill "TT 7,8 · 1 h 12", "Target 5,5 · modified", or the quiet "Target 5,5" (its tap is Target's).
A tap lights the pill and grows its card upward over the screen (nothing moves); over a row it floats with a caret.
The card never covers row 1, the banner, the hero, the loop line, a row or the buttons (the room rule: fewer lines,
then the 344 dp panel). The freed height goes to the curve (caps: Family 260, Halo 180, Glass 330 and the rest inside its card, Orbit 180).
Review 1610: in Orbit a card never covers its own lit disc (with no room beside it, it floats above the disc, its
caret on it), the lit disc has a 12 dp glow, and the TT pill reads "TT 7,8" in violet with the time left in grey.

| File | State |
|---|---|
| `F1_iob_open.png` | The IOB card: the IOB disc lights in blue with its glow; the card grows from its pill under the disc, never over it |
| `F2_tt_open.png` | The TT card, the TT disc lit in violet |
| `F3_low_iob_open.png` | LOW: no room above the row beside the lit IOB disc, so the IOB card floats above the disc, its caret on it (1610) |
| `F4_de_f130_745_tt_open.png` | German, 1,3, 745 dp: the TT card as the wide panel |
| `F2_s24_747_tt_open.png` | The S24: the TT card grows from its pill |
| `F3_s24_747_carbs_iob_open.png` | The S24: Carbs needed with OK, the IOB card floats above its lit IOB disc (level 2), the disc stays free |

## Swipe a warning away (30 Nov 2026, "Calm home: swipe a warning away, it comes back when it matters")

Every context row that needs no action can be swiped away (left or right: past 40 % of its width, or a fling of
1000 dp/s after 56 dp; under that it springs back), hidden with TalkBack's "Hide", or, on Carbs needed and on LOW,
with its quiet OK left of Carbs eaten. A 48 dp Undo strip holds the slot for 6 s (or the phone's "Time to take
action"), then the slot collapses. The row comes back when it matters (`RowDismiss`): LOW after 15 min, a further
fall of 0,5 mmol/L (9 mg/dL), URGENT LOW, lost data or 5 g more carbs; Carbs needed as before (`CarbsAck`); the
other rows on a change, their end or a time limit. Rows that need action (a running or finished bolus, a pod fault,
a suspended pod, the loop not running, the pump not reached) and URGENT LOW, also as "Last reading was low", never
move and have no OK and no Hide (the owner, 30 Nov 2026: URGENT LOW cannot be swiped away; S4 shows its row with
Carbs eaten only). Display only: the number, the light, the locks, the facts and Insulin read the row before any
dismissal. More lists what is hidden ("Hidden on home: Low · back by 14:47 [Show]"). New frames: D3, L1, L2 and D2
(last, the finger stays down; the clip and fit audits skip it). S19d now shows the LOW row's own OK.
