# Calm home, design "Glass" (B) renders (1 Dec 2026)

The setting Calm home → Design = Glass (`kusi_calm_home_design` = `glass`; Family stays the default). The owner,
1 Dec 2026: "lets make 2 glasses, one for the glucose, one for the curve". A soft, low-saturation aurora on the
field (`#090B12`; teal top left, indigo right, blue low; × 0,2 at night, pale tints in the light palette) and two
frosted glasses in one column, both gutter to gutter (344 dp on a 384 dp screen), radius 24, 12 dp apart (8 under an
URGENT banner), the aurora in the gap:

- **G1, the glucose glass**, hugs its content: the 72 dp / 600 number with the round trend chip beside it (a 36 dp
  disc, the arrow in it; no chip without a trend, spec check 6) and the words under it, the delta with its unit
  and the age ("+0,1 mmol/L · 1 min", "[NO DATA] · last reading 14:12", "[FROZEN?] · 6 min"); under an URGENT
  banner the compact 56 dp number and the shared quiet line. When the loop line shows under the number it sits
  in G1 (L2). Pads 20 / 18 dp (compact 14 / 12, LOW and URGENT LOW 18 / 16): 136 dp at font 1,0.
- **G2, the curve glass**, takes the rest of the middle and ends at its foot: the plot inset 16 / 8 dp (the band
  runs 16 dp from both edges), 12 dp above it, 10 under it, and under the lane the scale row: the range chip
  ("3 h", "12 h", "24 h"; lit for 1,5 s after a double tap, then settled) and the full clock hours (every 1 h at
  3 h, 3 h at 12 h, 6 h at 24 h; a label is left out within 8 dp of the chip or another label, 16 dp of now).
  Family's floating range label and its caption are not drawn in Glass. Too little room for that: the pads go to
  6 dp above and under the plot, then the plot drops its scale row (Family's short label and settled caption then
  stand in for the chip), and only then G2 shows the summary line, centred in it. While a facts card is open the
  scale row steps back (nothing shows through the card) and comes back once it has folded.

Where the room goes once the value area has its comfort size of 260 dp (`GlassRules`): G1 grows by up to 32 dp
(its content centred), then up to 12 dp of air above G1 (none under a banner), then the value area to 330 dp,
the rest inside G2 above the plot. On the S24 (747 dp): G1 80–248 (168 dp), G2 260–595 (value area about 268).

The material (`Frost.pane`): smoke rgb(36,42,60) 66 % → rgb(16,19,30) 72 %, white frost 6 → 2 %, a 3 % sheen, a
1 dp white 18 % edge and a 40 % top highlight (night: halved, edge 12 %, highlight 22 %; light: white 78 → 60 %,
an ink 10 % edge). Only while lit (`CalmLight`): the bloom behind the digits (240 × 112 dp, 14 %, 6 % at night,
8 % in light; clipped to G1's rounded rectangle, never a cut edge), the pale-mint digits and their glow, the band
in mint (6 %, fading in from the left), the chip's mint arrow and the now-dot halo. Facts are the two quiet pills;
Insulin and Target are frosted tiles (radius 20, unchanged). The banner and the rows stand on the shared opaque
base, never on the aurora (spec check 1). Robolectric renders of `CalmRedesignRenderTest` from the ship
fixtures, synthetic data only.

G1 changes its form with the state, never its colour alone (DESIGN_AND_PLAN §7): **LOW** = G1 darker (black 40 %
over the frost) with a 2 dp vermilion edge, red digits, the LOW pill; **URGENT LOW** = G1 filled deep red (the
white number with its arrow beside it, the inverted pill, the words in white); **stale, no data and frozen** = a
dashed edge (6 / 4) in the old digits' grey (text3, at least 3 : 1 to the aurora and to the frost in every
palette), no highlight and no sheen, grey 56 dp digits (struck when old, no bloom). G2 never changes
its form. Under an URGENT banner G1 goes compact and yields to the banner's text first (spec check 11); the LOW
and URGENT LOW forms are safety shapes and stay.

| File | State (brief) | G1 | Light |
|---|---|---|---|
| `S1_in_range.png` | S1: in range 7,1 steady, 1 min (ship `01_in_range`) | calm | lit |
| `S1a_reading_8min.png` | S1 with the reading 8 min old: "+0,1 mmol/L · 8 min" under the number, glow and bloom out | calm | unlit (age) |
| `S1n_in_range_night.png` | S1 at night: the aurora at 20 %, the frost halved, bloom 6 % | calm | lit |
| `S2_above_range.png` | S2: 14,0 rising, amber digits, the HIGH pill in G1, no glow (ship `02_high_rising`) | calm | unlit |
| `S2r_rising_fast.png` | Rising fast in range: 8,4 ⇈, "+0,4 mmol/L · 1 min" (synthetic) | calm | lit |
| `S2f_falling.png` | Falling in range: 5,6 ↘, "−0,2 mmol/L · 1 min" (synthetic) | calm | lit |
| `S3_low_carbs.png` | S3: LOW 3,6, 15 g carbs needed, Insulin not locked, its normal label (owner, 30 Nov; ship `03b`) | LOW | unlit |
| `S4_urgent_low_night.png` | S4: URGENT LOW 2,9 at 03:12, night palette (ship `03_urgent_low_night`) | URGENT LOW | unlit |
| `S5_no_glucose.png` | S5: no glucose for 20 min, struck grey number, NO DATA and "last reading 14:12" (ship `04`) | old | unlit |
| `S18_no_data_45min.png` | No glucose for 45 min: "– –", NO DATA and "last reading 13:47", never the old value | old | unlit |
| `S6_pod_fault.png` | S6: pod fault, the URGENT banner owns the top, its text first; G1 compact, 8 dp to G2 (ship `05_pod_fault`) | calm (compact) | unlit |
| `S7_bolus_running.png` | S7: bolus running with Stop (ship `06c`) | calm | unlit |
| `S8_tt_loop_not_running.png` | S8: temp target + loop not running 16 min (ship `07c` without the profile switch) | calm | unlit |
| `S8b_tt_running_loop_fine.png` | Temp target running, loop fine (ship `07b`) | calm | lit |
| `S9_curve_12h.png` | S9: 0,5 s after a double tap on the curve: the lit "12 h" chip, the hours every 3 h | calm | lit |
| `S9b_curve_12h_caption.png` | S9b: the chip settled, "12 h" stays in the scale row | calm | lit |
| `S11_bg_frozen.png` | BG frozen (ship `01q_bg_flat`): grey number, FROZEN? in G1 | old | unlit |
| `S12_pod_not_reached.png` | Pod not reached in the banner, said once (ship `05e`) | calm (compact) | unlit |
| `S13_loop_paused.png` | Loop paused by you (ship `05b`) | calm | unlit |
| `S1l_in_range_light.png` | S1 in the light palette: the pale aurora, white frost, bloom 8 % | calm | lit |
| `S3l_low_carbs_light.png` | S3 in the light palette | LOW | unlit |
| `S5l_no_glucose_light.png` | S5 in the light palette: the dashed grey edge | old | unlit |
| `S10_de_f130_745.png` | S10: S6 in German at font 1,3 and 745 dp, the tightest frame; the banner keeps "Okklusion um 14:27.", G2 the summary | calm (compact) | unlit |
| `S1_de_f130_745.png` | S1 in German at font 1,3 and 745 dp | calm | lit |
| `S3_de_f130_745.png` | S3 in German at font 1,3 and 745 dp | LOW | unlit |
| `S4_de_f130_745.png` | S4 in German at font 1,3 and 745 dp, night | URGENT LOW | unlit |
| `S5_de_f130_745.png` | S5 in German at font 1,3 and 745 dp: "KEINE DATEN · letzter Wert 14:12" | old | unlit |
| `S7_de_f130_745.png` | S7 in German at font 1,3 and 745 dp (Stop at 48 dp) | calm | unlit |
| `S8_de_f130_745.png` | S8 in German at font 1,3 and 745 dp | calm | unlit |
| `S11_de_f130_745.png` | BG frozen in German at font 1,3 and 745 dp ("FRAGLICH") | old | unlit |
| `S14_de_f130_745_banner_low.png` | URGENT banner + LOW: the LOW form stays under the banner (its pads shrink); G2 in its tight form (6 dp pads, no scale row) keeps the falling line and the red 3,9 line (checked: a plot, never the summary); the LOW row with KH gegessen | LOW | unlit |
| `S17_de_f130_745_banner_no_readings.png` | URGENT banner + no readings: G1 old and compact; G2 the summary line, G1's pads shrink before the number does | old (compact) | unlit |
| `S12_de_f130_745.png` | Pod not reached in German at 1,3 / 745: "Pod nicht erreicht" once with what the pod runs, no "Pod öffnen" row | calm (compact) | unlit |
| `S13_de_f130_745.png` | Loop paused in German at 1,3 / 745: "Loop von dir pausiert bis 15:32" with what the pump delivers | calm | unlit |
| `S15_de_f130_745_banner_bolus.png` | URGENT banner + running bolus in German at 1,3 / 745: "Keine Glukosewerte" said once (R3), Stopp at 48 dp | old (compact) | unlit |
| `S16_de_f130_745_banner_loop_low.png` | "Loop läuft nicht" in the banner during the LOW: the LOW form stays, the banner keeps its whole AAPS text without the repeated title (X1), the LOW row keeps its slot | LOW | unlit |
| `S19_carbs_needed.png` | S19: in range 5,0 falling, AAPS asks for 7 g; the "Carbs needed" row with Carbs eaten and the quiet OK puts the light out | calm | unlit (row) |
| `S19n_carbs_needed_night.png` | S19 at night | calm | unlit (row) |
| `S19b_carbs_ok.png` | S19 two minutes after the OK: the row is gone, the number stays unlit while AAPS still asks for carbs | calm | unlit (carbs) |
| `S19c_carbs_ok_more.png` | The OK was given for 7 g ten minutes ago, AAPS now asks for 15 g (5 g or more above): the row is back, with its OK | calm | unlit (row) |
| `S19d_low_carbs_no_ok.png` | LOW 3,6 asking for 15 g with an OK given before: the LOW row stays with Carbs eaten and its own OK (CHANGE 3), never the carbs OK | LOW | unlit (LOW) |
| `D3_carbs_hidden_undo.png` | CHANGE 3: S19 just after the OK: the 48 dp Undo strip ("Carbs needed hidden · back by 15:02", Undo) for 6 s | calm | unlit (carbs) |
| `L1_low_hidden_undo.png` | CHANGE 3: S3 just after its OK: the strip "Low hidden · back by 14:47" with Undo; the number stays LOW | LOW | unlit (LOW) |
| `L2_low_hidden.png` | CHANGE 3: S3 after the strip: no row, the loop line in G1 under the words, the number still LOW | LOW | unlit (LOW) |
| `D2_swipe_past.png` | CHANGE 3: S19 mid-swipe past 40 % (the finger still down, the last frame): the row slides, behind it eye-off and "Hide" | calm | unlit (row) |
| `S19_de_f130_745.png` | S19 in German at font 1,3 and 745 dp: "KH nötig" with OK and KH gegessen, both whole, the OK at least 48 dp | calm | unlit (row) |
| `S8s_de_f130_745_scene_target.png` | A temp target set by a scene with a long name in German at 1,3 / 745: the TT card's caption shrinks before "Nachmittagsspaziergang" would split | calm | lit |
| `S1g_s24_747_growth.png` | The S24 stack, measured: 12 dp of air above G1, G1 168 dp (136 + 32), the 12 dp gap, G2 to the middle's foot | calm | lit |

Checked in every frame: the clip audit, the fit check, the light check (mint only while lit), the form check (G1's
form drawn is the state's; LOW's red edge and URGENT LOW's fill read from the pixels) and the glasses check (the
number and the loop line inside G1, the plot or the summary inside G2, both as wide as the middle, 12 dp apart or
8 under a banner, G2 ending at the middle's foot; no glass in another design). S9 and S9b check the range chip
(announced while lit, hidden from TalkBack once settled) and that Family's label and caption are absent.

## History

Two glasses (1 Dec 2026, the owner: "lets make 2 glasses, one for the glucose, one for the curve"): the one read
card (radius 28) became G1 and G2 (radius 24, 12 dp apart). It fixes the review of the card: no milky top (the
darker `Frost.pane`; text2, red and the grey old digits keep their contrast over the brightest aurora), no hard
bloom band (240 × 112, clipped to G1's full rounded rectangle), no box in a box for LOW and URGENT LOW (the form is
G1's own), a band that is no longer the largest tinted area (6 %, fading in from the left, symmetric 16 dp
insets), a range cue at 3 h (the chip and the hour labels), no void above the 12 h chip and no air between a
banner and G1 under the summary. New frames: S2r, S2f, S1g. The 120 px contact sheet `../COMPARE.png` still shows
the one-card Glass (the tests do not write it).

Review fixes (1 Dec 2026, "Calm home Glass: review fixes"): while a facts card is open the scale row steps back
(F1, F3 and F4 showed "13:00", cut at the card's edge, and the chip through the translucent card). The stale
form's dashed edge is drawn in text3 (in the frost's own edge colour it was about 1,1 : 1 to the light aurora,
S5l). G2's tight form comes before the summary glass: 6 dp pads, then no scale row (S14: the LOW line with the red
3,9 line is back under the URGENT banner at 1,3 / 745, as in build 1611; it was the summary line). The chip's
fade redraws only the chip, the hour labels are measured once per size and window.

Review fixes (29 Nov 2026, "Calm home designs: review fixes"): the pane stays 112 dp when a word shows (the
number's line box is trimmed to its size, 4 dp above it; it grew to 130 before); the short range chip sits centred
between the pane and the 10 line, at least 8 dp above the line (it sat 3,5 dp above it). The overlap strip belongs
to the curve (B/SPEC O1): a single tap there does nothing, a double tap cycles the range, a hold reads a value.
New: S18 (45 min without data), the light palette (S1l, S3l, S5l) and the German S12, S13, S15 and S16. The
pane's modifier is remembered per look.

## Distinct designs, step 1 (29 Nov 2026): the layout

The status row is the full-width top element (344 dp, one line in German at font 1,3); Full AAPS (left) and More
(right) are the bottom row's matching add-on pair, the notes chip between them (amber with "!" when important);
a red capsule segment with an action carries a chevron. Every frame without a sheet checks that Full AAPS is whole
on the screen and that the context row's fill is the shared, opaque soft tone.

## Distinct designs, step 2 (29 Nov 2026): Glass gets its own look

Built through the style slots (`CalmStyle`: backdrop, hero type, read group, curve frame, facts, controls, palette) on
the one shared screen; the status row, the banner and the rows (on the shared opaque base), the safety shapes, Insulin
and Target (stock dialogs only), Full AAPS and More are the shared ones, and the light rule is unchanged. New frames:
CR and CRn (the contact sheet's "carbs needed" rows, unlit) and S8s (a scene's long name in the facts, spec check 13).
The 120 px contact sheet of all four designs: `../COMPARE.png`.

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


## Facts compact (30 Nov 2026, "Calm home: compact facts that light up on tap")

The facts row became two quiet pills in a 48 dp zone (12 above, the 28 dp pill, 8 below; 51,6 dp at font 1,3):
"1,25 U active" (or "1,25 U · ◇ 43 g" from 5 g of active carbs; Orbit "IOB 1,25 U") over Insulin, and over Target
the violet TT pill "TT 7,8 · 1 h 12", "Target 5,5 · modified", or the quiet "Target 5,5" (its tap is Target's).
A tap lights the pill and grows its card upward over the screen (nothing moves); over a row it floats with a caret.
The card never covers row 1, the banner, the hero, the loop line, a row or the buttons (the room rule: fewer lines,
then the 344 dp panel). The freed height goes to the curve (caps: Family 260, Halo 180, Glass 330 and the rest inside G2, Orbit 180).
Review 1610: in Orbit a card never covers its own lit disc (with no room beside it, it floats above the disc, its
caret on it), the lit disc has a 12 dp glow, and the TT pill reads "TT 7,8" in violet with the time left in grey.

| File | State |
|---|---|
| `F1_iob_open.png` | The IOB card (Glass's frosted facts card is gone: the pills sit on the aurora); the scale row steps back while a card is open |
| `F2_tt_open.png` | The TT card |
| `F3_low_iob_open.png` | LOW: the IOB card floats above the LOW row over the curve glass, the glucose glass stays free |
| `F4_de_f130_745_tt_open.png` | German, 1,3, 745 dp: the TT card as the wide panel |
| `F2_s24_747_tt_open.png` | The S24: the TT card grows from its pill |
| `F3_s24_747_carbs_iob_open.png` | The S24: Carbs needed with OK, the IOB card floats above the row |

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
