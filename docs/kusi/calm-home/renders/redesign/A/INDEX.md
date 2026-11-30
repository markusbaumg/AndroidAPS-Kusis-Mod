# Calm home, design "Halo" (A) renders (29 Nov 2026)

The setting Calm home → Design = Halo (`kusi_calm_home_design` = `halo`; Family stays the default). Distinct designs,
step 2 (private design record): the owner's Halo watch face on the phone. The hero is one big
ring open at the bottom (R 108 around the 76 dp / 500 number, a 10 dp track with round caps), the watch's 3,9–10 band
arc with its two threshold cuts, the value arc from 7:30 to the knob, and a white knob with a dot at the value. The
arrow and the words sit inside the ring. The 3 h curve is a short band lane (140 dp at most): the 3,9–10 band as a soft
moss strip (no 10 line, no 3,9 dots), a 2,5 dp trace, the knob as its now-dot. Facts are two centred complications
(value 22 sp, caps caption). Insulin and Target are solid pills (radius 28), chips and capsule solid too, on a pure
black field (light: `#F5F6F8`). Only while lit (`CalmLight`, unchanged): the value arc's blue → mint sweep, the knob's
mint dot, the ring's mint backdrop (10 %, 6 % at night), the pale-mint digits and their glow. Unlit, the arc is
neutral grey (amber when HIGH), the knob dot grey (amber above range, `text3` while no insulin flows), and the ring,
the lane and the pills stay: Halo stays Halo. Robolectric renders of `CalmRedesignRenderTest` from the ship fixtures,
synthetic data only.

The shape ladder (never colour alone, DESIGN_AND_PLAN §7): **LOW closes** the ring (the 10 dp track as a vermilion
circle with the watch's two black threshold cuts, a red tint inside, the LOW pill), **URGENT LOW fills** it (a
deep-red disc inside the closed 10 dp vermilion track at R 108, a 4 dp gap of the field between them, the white number
with its arrow on one line and the inverted URGENT LOW pill inside), **stale, no data and frozen bead** it (4 dp grey beads
along the arc, no band, arc or knob; the grey 56 dp number, struck when old). LOW digits are never smaller than the
calm ones (spec check 8). Under an URGENT banner the calm ring stays compact (R 84, 8 dp track, unlit) while the fit
gives it R 72 or more, and it yields to the banner's text first; a beaded ring stays. A closed or filled ring that
would draw its digits smaller than Family's gives way to the shared alarm form (Family's LOW tile or URGENT LOW block,
at Family's size; S14, S16).

| File | State (brief) | Ring | Light |
|---|---|---|---|
| `S1_in_range.png` | S1: in range 7,1 steady, 1 min (ship `01_in_range`) | open, knob on the arc | lit |
| `S1a_reading_8min.png` | S1 with the reading 8 min old: "8 min ago" inside the ring (P2) | open | unlit (age) |
| `S1n_in_range_night.png` | S1 at night: the night ring tones (track `#14171C`, arc `#1F5596` → `#3FAE83`), backdrop 6 %, glow halved | open | lit |
| `S2_above_range.png` | S2: 14,0 rising, amber digits and arc, the HIGH pill inside (ship `02_high_rising`) | open | unlit |
| `S3_low_carbs.png` | S3: LOW 3,6, 15 g carbs needed, Insulin not locked, its normal label (owner, 30 Nov; ship `03b`) | closed | unlit |
| `S4_urgent_low_night.png` | S4: URGENT LOW 2,9 at 03:12, night palette (ship `03_urgent_low_night`) | filled | unlit |
| `S5_no_glucose.png` | S5: no glucose for 20 min, struck grey number, "last reading 14:12" and NO DATA inside (ship `04`) | dashed | unlit |
| `S18_no_data_45min.png` | No glucose for 45 min: "– –" inside, never the old value (review fix: it drew 7,1 at full size, unstruck) | dashed | unlit |
| `S6_pod_fault.png` | S6: pod fault, the URGENT banner owns the top (ship `05_pod_fault`) | open (compact R 84) | unlit |
| `S7_bolus_running.png` | S7: bolus running with Stop (ship `06c`) | open | unlit |
| `S8_tt_loop_not_running.png` | S8: temp target + loop not running 16 min (ship `07c` without the profile switch) | open | unlit |
| `S11_bg_frozen.png` | BG frozen (ship `01q_bg_flat`): grey number, FROZEN? inside | dashed | unlit |
| `S12_pod_not_reached.png` | Pod not reached in the banner, said once (ship `05e`) | open (compact R 84) | unlit |
| `S13_loop_paused.png` | Loop paused by you (ship `05b`) | open | unlit |
| `S1l_in_range_light.png` | S1 in the light palette: the light ring tones (arc `#1866C8` → `#087F52`), the light moss lane, no glow | open | lit |
| `S3l_low_carbs_light.png` | S3 in the light palette | closed | unlit |
| `S5l_no_glucose_light.png` | S5 in the light palette | dashed | unlit |
| `S10_de_f130_745.png` | S10: S6 in German at font 1,3 and 745 dp, the tightest frame; the banner keeps "Okklusion um 14:27.", the compact ring gives way (fit) | none (bare number, fit) | unlit |
| `S1_de_f130_745.png` | S1 in German at font 1,3 and 745 dp | open | lit |
| `S3_de_f130_745.png` | S3 in German at font 1,3 and 745 dp | closed | unlit |
| `S4_de_f130_745.png` | S4 in German at font 1,3 and 745 dp, night: the freed height lets the full curve in (1609: its summary line), the hero at its minimum, R 93 | filled | unlit |
| `S5_de_f130_745.png` | S5 in German at font 1,3 and 745 dp | dashed | unlit |
| `S7_de_f130_745.png` | S7 in German at font 1,3 and 745 dp (Stop at 48 dp) | open | unlit |
| `S8_de_f130_745.png` | S8 in German at font 1,3 and 745 dp: the 3-line loop row and the activity target; with the facts compact the open ring keeps its place (it gave way in 1609) | open | unlit |
| `S11_de_f130_745.png` | BG frozen in German at font 1,3 and 745 dp ("FRAGLICH") | dashed | unlit |
| `S14_de_f130_745_banner_low.png` | URGENT banner + LOW: with the facts compact the closed ring fits at full size (1609: the shared alarm form); the LOW row with KH gegessen | closed | unlit |
| `S17_de_f130_745_banner_no_readings.png` | URGENT banner + no readings at 1,3 / 745: with the facts compact the dashed ring stays (1609: the struck grey number) | dashed | unlit |
| `S12_de_f130_745.png` | Pod not reached in German at 1,3 / 745: "Pod nicht erreicht" once with what the pod runs, no "Pod öffnen" row | open (compact) | unlit |
| `S13_de_f130_745.png` | Loop paused in German at 1,3 / 745: "Loop von dir pausiert bis 15:32" with what the pump delivers; with the facts compact the open ring keeps its place | open | unlit |
| `S15_de_f130_745_banner_bolus.png` | URGENT banner + running bolus in German at 1,3 / 745: "Keine Glukosewerte" said once (R3: AAPS's "BZ-Werte fehlen" is not repeated under it), Stopp at 48 dp | dashed | unlit |
| `S16_de_f130_745_banner_loop_low.png` | "Loop läuft nicht" in the banner during the LOW: the shared alarm form (Family's LOW tile) in place of the ring, so the banner keeps its whole AAPS text without the repeated title (X1: "Seit 16 min keine Loop-Entscheidung, obwohl BZ-Werte ankommen"), as in Family (checked); the LOW row keeps its slot with what the pump delivers | shared (LOW tile) | unlit |
| `S19_carbs_needed.png` | S19: in range 5,0 falling, AAPS asks for 7 g; the "Carbs needed" row with Carbs eaten and the quiet OK puts the light out, the grey arc and knob stay | open | unlit (row) |
| `S19n_carbs_needed_night.png` | S19 at night | open | unlit (row) |
| `S19b_carbs_ok.png` | S19 two minutes after the OK: the row is gone and the screen is calm (no row, no loop line); the number stays unlit while AAPS still asks for carbs | open | unlit (carbs) |
| `S19c_carbs_ok_more.png` | The OK was given for 7 g ten minutes ago, AAPS now asks for 15 g (5 g or more above): the row is back, with its OK | open | unlit (row) |
| `S19d_low_carbs_no_ok.png` | LOW 3,6 asking for 15 g with an OK given before: the LOW row stays with Carbs eaten and its own OK (CHANGE 3: it hides the LOW row for 15 min at most), never the carbs OK | closed | unlit (LOW) |
| `D3_carbs_hidden_undo.png` | CHANGE 3: S19 just after the OK: the 48 dp Undo strip holds the slot ("Carbs needed hidden · back by 15:02", Undo) for 6 s; AAPS's note goes only when it ends without Undo | open | unlit (carbs) |
| `L1_low_hidden_undo.png` | CHANGE 3: S3 (LOW 3,6, 15 g) just after its OK: the strip "Low hidden · back by 14:47" with Undo; the number stays LOW | closed | unlit (LOW) |
| `L2_low_hidden.png` | CHANGE 3: S3 after the strip: no row, the loop line under the number, the number still LOW; the row is back after 15 min, a fall of 0,5 mmol/L, URGENT LOW, lost data or 5 g more | closed | unlit (LOW) |
| `D2_swipe_past.png` | CHANGE 3: S19 mid-swipe past 40 % (the finger still down, the last frame): the row slides, behind it eye-off and "Hide" in the row's tone | open | unlit (row) |
| `S19_de_f130_745.png` | S19 in German at font 1,3 and 745 dp: "KH nötig" with OK and KH gegessen under the text, both whole, the OK at least 48 dp | open | unlit (row) |
| `S8s_de_f130_745_scene_target.png` | A temp target set by a scene with a long name in German at 1,3 / 745: the caps caption wraps at word ends and shrinks before "NACHMITTAGSSPAZIERGANG" would split | open | lit |

Fit (A/SPEC R2.5, measured, never a per-state flag): the ring shrinks to 0,76 of its radius (the compact ring under a banner to R 72); then the open ring
gives way to the bare number (number and arrow on one line, the words under it at full size, on one line when
they fit), whose number goes down to the fit floor. A safety ring stays: it packs number, arrow and words into one
centred stack, then is drawn smaller as a whole down to the floor, as Family draws its LOW tile and URGENT LOW
block (S5, S11, S14 in German). Only the dashed ring, when not even its floor form fits, gives way to the bare
number, struck or grey with its word beside the last reading (S17 in German); LOW and URGENT LOW never do. Every
frame passes the clip
audit, the fit check, the light check (mint only while lit, never on the ring) and the ring check (the shape
drawn is the state's).

## History

Review fixes (29 Nov 2026, "Calm home designs: review fixes"): from 30 min without data the ring shows "– –",
never the old value (S18). The digits' ink is fitted (cap height 0,72 em), not their line box's corners, so the
URGENT LOW disc is R 86 again (S4 checks it; it had grown to about R 98). No now-dot halo. New: the light palette
(S1l, S3l, S5l) and the German S12, S13, S15 and S16. The ring's strokes are built once per look.

## Distinct designs, step 1 (29 Nov 2026): the layout

The status row is the full-width top element (344 dp, one line in German at font 1,3); Full AAPS (left) and More
(right) are the bottom row's matching add-on pair, the notes chip between them (amber with "!" when important);
a red capsule segment with an action carries a chevron. Every frame without a sheet checks that Full AAPS is whole
on the screen and that the context row's fill is the shared, opaque soft tone. In German at
745 dp the one-line row gives the middle 15,5 dp: URGENT LOW (S4) shows the full curve at 113 dp, the disc R 82,75.

## Distinct designs, step 2 (29 Nov 2026): Halo gets its own look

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
then the 344 dp panel). The freed height goes to the curve (caps: Family 260, Halo 180, Glass 330 and the rest inside its card, Orbit 180).
Review 1610: in Orbit a card never covers its own lit disc (with no room beside it, it floats above the disc, its
caret on it), the lit disc has a 12 dp glow, and the TT pill reads "TT 7,8" in violet with the time left in grey.

| File | State |
|---|---|
| `S8b_tt_running_loop_fine.png` | A temp target alone at rest: the TT pill over Target |
| `F1_iob_open.png` | The IOB card over the curve, below the ring |
| `F2_tt_open.png` | The TT card |
| `F3_low_iob_open.png` | LOW: the IOB card floats above the LOW row, the closed ring stays free |
| `F4_de_f130_745_tt_open.png` | German, 1,3, 745 dp: the TT card as the wide panel (the scene's long name) |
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
