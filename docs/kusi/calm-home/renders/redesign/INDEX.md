# Calm home redesign renders (29 Nov 2026)

D "Family" hero with the light rule (`CalmLight`): the number is lit (pale-mint digits, the tiny glow, the soft
bloom, mint arrow and now-dot halo) only while it is fresh (under 6 min), in range and nothing abnormal is shown.
Robolectric renders of `CalmRedesignRenderTest` from the ship fixtures, synthetic data only. 384 dp wide at
xhdpi; 776 dp = gesture navigation, 745 dp = three buttons. Brief states: the redesign brief §6 (private design record).

| File | State (brief) | Light |
|---|---|---|
| `S1_in_range.png` | S1: in range 7,1 steady, 1 min, loop 1 min (ship `01_in_range`) | lit |
| `S1a_reading_8min.png` | S1 with the reading 8 min old: "8 min ago" under the number (P2) | unlit (age) |
| `S1n_in_range_night.png` | S1 in the night palette (black field, dimmer ink, bloom 5 %, half glass) | lit |
| `S1w_variant_white_digits.png` | S1 with the neutral white digits: the owner's alternative (`HeroLight.PALE_MINT_DIGITS = false`) | lit |
| `S2_above_range.png` | S2: above range, 14,0 rising after a meal, the outlined "HIGH" pill (ship `02_high_rising`) | unlit (not in range) |
| `S3_low_carbs.png` | S3: LOW 3,6 with 15 g carbs needed, LOW tile + pill, Insulin not locked, its normal label (owner, 30 Nov; ship `03b`) | unlit (LOW) |
| `S3i_low_insulin_menu.png` | S3 with Insulin tapped and "Insulin opens" set to Insulin menu (the default since 1611 is the Insulin flow sheet, see its frame 14): the menu opens with the red low warning on top (value, trend, "the calculator counts it"), Calculator and Any amount (owner, 30 Nov: no Insulin lock in a low) | unlit (LOW) |
| `S4_urgent_low_night.png` | S4: URGENT LOW 2,9 at 03:12, night palette, filled block (ship `03_urgent_low_night`) | unlit (URGENT LOW) |
| `S5_no_glucose.png` | S5: no glucose for 20 min, struck number, NO DATA, row with what the pump delivers (ship `04`) | unlit (stale) |
| `S6_pod_fault.png` | S6: pod fault, URGENT banner under row 1, pod row, both buttons locked (ship `05_pod_fault`) | unlit (no insulin) |
| `S7_bolus_running.png` | S7: bolus running 0,45 of 1,00 U with Stop (ship `06c`) | unlit (row) |
| `S8_tt_loop_not_running.png` | S8: temp target + loop not running 16 min, fresh in range (ship `07c` without the profile switch); the QA finding: unlit | unlit (row) |
| `S8b_tt_running_loop_fine.png` | A temp target alone (ship `07b`): not abnormal, the number stays lit | lit |
| `S9_curve_12h.png` | S9: after a double tap on the curve, 12 h, the short glass label 0,5 s after the tap | lit |
| `S9b_curve_12h_caption.png` | S9 after the label faded: the caption "12 h" under the plot at the left | lit |
| `S10_de_f130_745.png` | S10: S6 in German at font 1,3 and 745 dp, the tightest frame | unlit |
| `S8_de_f130_745.png` | S8 in German at font 1,3 and 745 dp (the brief's optional frame) | unlit |
| `S1_de_f130_745.png` | S1 in German at font 1,3 and 745 dp | lit |
| `S7_de_f130_745.png` | S7 in German at font 1,3 and 745 dp (Stop at 48 dp) | unlit |
| `S11_bg_frozen.png` | BG frozen (ship `01q_bg_flat`): grey number, "FROZEN?" pill, red row "Sensor readings look frozen" with the fingerstick sentence (1604) | unlit (frozen) |
| `S12_pod_not_reached.png` | Pod not reached (ship `05e_pump_not_reached`): banner "Pod not reached" with what the pod runs, "Pod: temp basal 1,40 U/h until 14:46, then normal basal. The loop cannot change it." (1604); said once: no row repeats it, Open pod is the red Pod segment "Not reached" | unlit (banner) |
| `S13_loop_paused.png` | Loop paused (ship `05b_loop_paused`): row "Loop paused by you until 15:32", "Normal basal continues · no SMB or temp basal", Resume | unlit (row) |
| `S11_de_f130_745.png` | S11 in German at font 1,3 and 745 dp ("FRAGLICH") | unlit |
| `S12_de_f130_745.png` | S12 in German at font 1,3 and 745 dp ("Pod nicht erreicht" once, no "Pod öffnen" row) | unlit |
| `S13_de_f130_745.png` | S13 in German at font 1,3 and 745 dp | unlit |
| `S14_de_f130_745_banner_low.png` | URGENT banner + LOW (asked for before a build): LOW 3,6 asking for 15 g while the pod is not reached; the zero temp runs on until 14:46 (the banner says it). Said once: the row is the LOW row "Glukose tief / AAPS: 15 g Kohlenhydrate nötig" with KH gegessen | unlit (LOW) |
| `S15_de_f130_745_banner_bolus.png` | URGENT banner + running bolus (asked for before a build): AAPS's missed-readings alarm for 20 min while a bolus runs, said once (R3: "Keine Glukosewerte" without AAPS's "BZ-Werte fehlen" under it), Stop at 48 dp | unlit (no data) |
| `S16_de_f130_745_banner_loop_low.png` | Said once: AAPS's "Loop läuft nicht" alarm in the banner during the LOW of S3, loop 16 min. The banner's AAPS text drops the repeated title (X1): "Seit 16 min keine Loop-Entscheidung, obwohl BZ-Werte ankommen". No "Loop läuft nicht · 16 Min." row: the LOW row keeps the slot, its foot line says what the pump delivers ("Pumpe: temp. Basal 0,00 U/h bis 14:46 · danach normales Basal"); Check loop = the Loop segment | unlit (LOW) |
| `S17_de_f130_745_banner_no_readings.png` | Said once: S5 with AAPS's "BZ-Werte fehlen" alarm in the banner. The banner says "Keine Glukosewerte" and "Der Loop reagiert nicht auf alte Werte." (R3: not AAPS's words again); the row keeps "Keine Glukose seit 20 Min." and Juggluco öffnen without that sentence, its foot what the pump delivers | unlit (stale) |
| `S18_no_data_45min.png` | No glucose for 45 min (the mapper's no-data hero, 30 min or older): "– –" with NO DATA and the last reading, never the old value | unlit (no data) |
| `S1l_in_range_light.png` | S1 in the light palette (the contact sheet's light row) | lit |
| `S19_carbs_needed.png` | S19: in range 5,0 falling, AAPS asks for 7 g; the "Carbs needed" row with Carbs eaten and the quiet OK puts the light out | unlit (row) |
| `S19n_carbs_needed_night.png` | S19 at night | unlit (row) |
| `S19b_carbs_ok.png` | S19 two minutes after the OK: the row is gone and the screen is calm (no row, no loop line); the number stays unlit while AAPS still asks for carbs | unlit (carbs) |
| `S19c_carbs_ok_more.png` | The OK was given for 7 g ten minutes ago, AAPS now asks for 15 g (5 g or more above): the row is back, with its OK | unlit (row) |
| `S19d_low_carbs_no_ok.png` | LOW 3,6 asking for 15 g with an OK given before: the LOW row stays with Carbs eaten and its own OK (CHANGE 3: it hides the LOW row for 15 min at most), never the carbs OK | unlit (LOW) |
| `D3_carbs_hidden_undo.png` | CHANGE 3: S19 just after the OK: the 48 dp Undo strip holds the slot ("Carbs needed hidden · back by 15:02", Undo) for 6 s; AAPS's note goes only when it ends without Undo | unlit (carbs) |
| `L1_low_hidden_undo.png` | CHANGE 3: S3 (LOW 3,6, 15 g) just after its OK: the strip "Low hidden · back by 14:47" with Undo; the number stays LOW | unlit (LOW) |
| `L2_low_hidden.png` | CHANGE 3: S3 after the strip: no row, the loop line under the number, the number still LOW; the row is back after 15 min, a fall of 0,5 mmol/L, URGENT LOW, lost data or 5 g more | unlit (LOW) |
| `D2_swipe_past.png` | CHANGE 3: S19 mid-swipe past 40 % (the finger still down, the last frame): the row slides, behind it eye-off and "Hide" in the row's tone | unlit (row) |
| `S19_de_f130_745.png` | S19 in German at font 1,3 and 745 dp: "KH nötig" with OK and KH gegessen under the text, both whole, the OK at least 48 dp | unlit (row) |
| `S8s_de_f130_745_scene_target.png` | A temp target set by a scene with a long name in German at 1,3 / 745 ("Aktivität · Szene Nachmittagsspaziergang"): wraps at the word, never cut | lit |

Every frame passes the clip audit and the fit check (`ClipAudit`, the hero and the banner's consequence inside the
middle, the curve or its summary in view), and the light check: mint pixels in the number only while it is lit.

## Review fixes (29 Nov 2026, "Calm home redesign: review fixes")

- Curve: the 10 line, the calm 3,9 dots and the floor fade in from both ends (0 → colour over 20–80 % → 0); the
  3,9 dots at 35 % of text3 (the low 3,9 line stays whole and vermilion); the trace fill 10 → 47 → 86 %; the night
  10 line `#555A64` (3 : 1 on black). 12 h and 24 h are bucketed to 10 min (a low or high bucket keeps its
  extreme, the newest reading stays exact) and every trace is smoothed through quadratic midpoints, out-of-range
  readings passed exactly; hold reads the raw readings. SMBs: a 1,5 dp tick at 55 %, a run a thin line at 50 %.
- Hero: the digits sit on the screen's axis (a leading spacer as wide as the arrow), a drawn arrow with round caps
  and a 5 dp gap; URGENT LOW draws its inverted pill inside the filled block, the number at 72 dp (S4).
- Rows: the verb sits beside the title only when the title fits on one line beside it; a title that would wrap
  breaks at its separator and the dot goes (S5, S6, S8). Facts: two equal columns with the buttons' gap.
- The delta is on no home line; a tap on the number shows it in Glance ("+0,1 in 5 min").

## Build panel fixes (29 Nov 2026, "Calm home redesign: panel fixes")

- M1: S11–S13 (BG frozen, pod not reached, loop paused) in the new look, English 776 dp and German 745 dp at
  font 1,3, plus the two frames asked for before a build (S14 URGENT banner + LOW, S15 URGENT banner +
  running bolus). Each frame also checks its section 7 texts on the screen.
- N1: the German pod-fault fixture says "Okklusion um 14:27." (S10). N5: German "Abgabe 0,45 von 1,00 U" keeps the
  amounts together (no-break spaces; also "Stoppt · …"). N6: S2 is described by the pill it shows ("HIGH").

## Said once (29 Nov 2026, "Calm home: pod not reached shown once, LOW row keeps its slot")

QA of pair 1605: under the "Pod not reached" banner the row repeated "Pod not reached since 14:28" + Open pod and, in
S14, took the one slot from the LOW row. The URGENT banner is now never repeated by the context row:

- Pod not reached in the banner: no pod row, the slot goes to the next rung (S12: none; S14: the LOW row with KH
  gegessen). Open pod stays one tap away: the red Pod segment "Nicht erreicht" (also More → Devices). Behind a
  newer URGENT notification the row still says "Pod not reached since 14:28" with what the pod runs.
- Loop not running in the banner: no loop row, the slot goes to the next rung, what the pump delivers stays as
  the loop line (S16). Check loop = the Loop segment.
- No glucose readings in the banner: the row keeps its age and Open Juggluco (the sensor segment gives its room
  in an alarm at font 1,3, so it is not a sure second path), not the banner's sentence (S17).
- Pod fault: unchanged, the row "Change the pod" + Record pen dose is the next step (C23, S6, S10).

Each of these frames checks it: the texts that must appear once, and the ones that must be gone.

## Designs review fixes (29 Nov 2026, "Calm home designs: review fixes")

Family's screens are unchanged, pixel for pixel. New: S18 (45 min without data), here and in every design; S10,
S15 and S16 in German also check that the banner's AAPS text is placed on the screen.

## Distinct designs, step 1 (29 Nov 2026): the layout

The status row is the full-width top element (344 dp, one line in German at font 1,3); Full AAPS (left) and More
(right) are the bottom row's matching add-on pair, the notes chip between them (amber with "!" when important);
a red capsule segment with an action carries a chevron. Every frame without a sheet checks that Full AAPS is whole
on the screen and that the context row's fill is the shared, opaque soft tone.

## Distinct designs, step 2 (29 Nov 2026): Halo, Glass and Orbit get their own look

Family is the unchanged baseline: its renders are the same, pixel for pixel. Halo (`A/`), Glass (`B/`) and Orbit
(`C/`) now differ in the field, the hero's form and size, the curve's presentation, the facts, the controls' material
and the type (see each design's INDEX.md). New here: S1l, CR, CRn and S8s.

`COMPARE.png` is the contact sheet for the owner: the rows S1 lit, S1n night, S1l light, CR carbs needed (unlit), S3
low, S12 pod not reached and CRn carbs needed at night; the columns Family, Halo, Glass and Orbit (240 px a cell; the
designs were also checked at 120 px a cell).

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

`COMPARE.png` now has the rows S1 lit, S1n night, S1l light, S19 carbs needed (unlit, with OK), S19b after the OK
(calm, still unlit), S3 low (no OK), S12 pod not reached and S19n carbs needed at night (240 px a cell; checked at
120 px a cell too).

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

`COMPARE.png` now has the rows S1 lit, S1n night, S1l light, S19 carbs needed (with AAPS's note: "1 note"), S19b
after the OK (the re-posted note, no chip), S3 low, S4 urgent low at night (Halo's disc in its closed track against
Orbit's plain disc), S12 pod not reached, S16 an URGENT banner over a low in German at font 1,3 (the banner whole
in every design, Halo and Orbit in the shared alarm form) and S19n (240 px a cell; checked at 120 px a cell too).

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
then the 344 dp panel). The freed height goes to the curve (caps: Family 260, Halo 180, Glass 330 and the rest inside its card, Orbit 180).
Review 1610: in Orbit a card never covers its own lit disc (with no room beside it, it floats above the disc, its
caret on it), the lit disc has a 12 dp glow, and the TT pill reads "TT 7,8" in violet with the time left in grey.

| File | State |
|---|---|
| `F1_iob_open.png` | The IOB card over the curve: LAST BOLUS 13:50, 1,0 U · 42 min ago, the split bolus 0,90 / basal 0,35, active carbs, the carbs trace (ship `01g` with the split) |
| `F2_tt_open.png` | The TT card: TEMPORARY TARGET, Activity · set by you, Until 15:44, 1 h 12 min left, then the profile target 5,5 |
| `F3_low_iob_open.png` | LOW 3,6 with its row: the IOB card floats above the row with a caret, the row and the hero stay free |
| `F5_profile_open.png` | A modified profile: the "Target 5,5 · modified" pill and its card with AAPS's name verbatim, broken before a " · " |
| `F4_de_f130_745_tt_open.png` | German, 1,3, 745 dp: the scene's long name does not fit the column, so the TT card takes the 344 dp panel (two lines) |
| `F6_de_f130_745_iob_open.png` | German, 1,3, 745 dp: "LETZTER BOLUS" and its clock do not fit the column, so the IOB card takes the 344 dp panel (1610) |
| `F2_s24_747_tt_open.png` | The S24: the TT card grows from its pill |
| `F3_s24_747_carbs_iob_open.png` | The S24: Carbs needed with OK, the IOB card floats above the row |

`COMPARE.png` now has the rows S1, S1n, S1l, F1 (the IOB card open), F2 (the TT card), S19, S19b, S3, F3 (LOW, the IOB
card above the row), S4, S12, S16, S19n and the S24 rows S19, S19p, S19pf (240 px a cell).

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
(last, the finger stays down; the clip and fit audits skip it). S19d now shows the LOW row's own OK. `COMPARE.png` gets the rows L1 (LOW after its OK,
the Undo strip) and L2 (LOW hidden) after S3.
