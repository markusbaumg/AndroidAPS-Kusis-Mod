# Calm home, design "Orbit" (C) renders (29 Nov 2026)

The setting Calm home → Design = Orbit (`kusi_calm_home_design` = `orbit`; Family stays the default). Distinct designs,
step 2 (private design record): the owner's Orbit watch face on the phone. A space field
(`#05060A`, by day a faint glow behind the digits) and a lens: a dark disc R 106 around the 84 dp / 300 number with a
1,5 dp rim base, open from 3 to 6 o'clock (white 34 % → 10 % → 0). Editorial type: the thin numerals (−3 %), a 30 dp
arrow with a 2,2 dp stroke, the words in tracked caps (11 sp, +8 %). The 3 h curve runs full bleed without a frame
(180 dp at most): faint band lines edge to edge, a neutral area under the trace, the orbit now-dot (a ring around the
dot); its marks and labels stay inside the gutter. Facts are one quiet strip under a full-bleed hairline (the value
17 sp and its caps caption on one baseline). Insulin and Target are outline pills (radius 28) with a 28 dp sphere well
for the icon; the chips and the capsule are outlines too. Only while lit (`CalmLight`, unchanged): the highlight where
light catches the rim at 10:30 (2,6 dp, 62 %, 30 % at night), the mint moon at 225°, the corona behind the digits
(144 × 104 dp), the pale-mint digits and their glow. Unlit, the lens, the rim base and a grey socket at 225° stay, so
Orbit stays Orbit. Robolectric renders of `CalmRedesignRenderTest` from the ship fixtures, synthetic data only.

The shape ladder (never colour alone, DESIGN_AND_PLAN §7): calm is **open**; **LOW closes** the rim (an even 3 dp
vermilion circle, a 6 % tint, the LOW pill); **URGENT LOW fills** the lens (a deep-red disc R 104, a 2 dp vermilion
edge, the white 84 dp number with its arrow beside it, the inverted URGENT LOW pill); **stale, no data and frozen
dash** the rim (1,5 dp, 3/5, grey; the grey 60 dp / 400 number, struck when old). Under an URGENT banner the calm lens
goes **dark** (compact R 82: the rim base and the socket, no light) and yields to the banner's text first; with no room,
the compact form (number and arrow on one line). LOW, URGENT LOW and the dashed rim keep their shapes. The digits'
weight follows the state (spec check 9): Light while calm, 400 above range and when old, 500 when HIGH, the alarm
weight in LOW and URGENT LOW.

| File | State (brief) | Orbit | Light |
|---|---|---|---|
| `S1_in_range.png` | S1: in range 7,1 steady, 1 min (ship `01_in_range`) | open, highlight at 10:30 | lit |
| `S1a_reading_8min.png` | S1 with the reading 8 min old: "8 min ago" under the arrow inside the orbit (P2), highlight, glow and corona out | open | unlit (age) |
| `S1n_in_range_night.png` | S1 at night: highlight 30 %, corona 5 %, no field glow | open, highlight | lit |
| `S2_above_range.png` | S2: 14,0 rising, amber digits, ↑ and the HIGH pill under them (ship `02_high_rising`) | open | unlit |
| `S3_low_carbs.png` | S3: LOW 3,6, 15 g carbs needed, Insulin locked (ship `03b`) | closed | unlit |
| `S4_urgent_low_night.png` | S4: URGENT LOW 2,9 at 03:12, night palette (ship `03_urgent_low_night`) | filled | unlit |
| `S5_no_glucose.png` | S5: no glucose for 20 min, struck grey number, NO DATA and "last reading 14:12" inside (ship `04`) | dashed | unlit |
| `S6_pod_fault.png` | S6: pod fault, the URGENT banner owns the top (ship `05_pod_fault`) | dark | unlit |
| `S7_bolus_running.png` | S7: bolus running with Stop (ship `06c`) | open | unlit |
| `S8_tt_loop_not_running.png` | S8: temp target + loop not running 16 min (ship `07c` without the profile switch): the orbit stays, unlit | open | unlit |
| `S8b_tt_running_loop_fine.png` | Temp target running, loop fine (ship `07b`) | open, highlight | lit |
| `S9_curve_12h.png` | S9: 0,5 s after a double tap on the curve: the 12 h chip | open, highlight | lit |
| `S9b_curve_12h_caption.png` | S9b: the chip has faded, the settled "12 h" caption under the plot | open, highlight | lit |
| `S11_bg_frozen.png` | BG frozen (ship `01q_bg_flat`): grey number, FROZEN? inside | dashed | unlit |
| `S12_pod_not_reached.png` | Pod not reached in the banner, said once (ship `05e`) | dark | unlit |
| `S13_loop_paused.png` | Loop paused by you (ship `05b`) | open | unlit |
| `S18_no_data_45min.png` | No glucose for 45 min: "– –", NO DATA and "last reading 13:47" inside, never the old value (review fix) | dashed | unlit |
| `S1l_in_range_light.png` | S1 in the light palette: the rim and the highlight in the palette's ink, the light moon, no corona | open, highlight | lit |
| `S3l_low_carbs_light.png` | S3 in the light palette | closed | unlit |
| `S5l_no_glucose_light.png` | S5 in the light palette | dashed | unlit |
| `S10_de_f130_745.png` | S10: S6 in German at font 1,3 and 745 dp, the tightest frame: the dark orbit yields to the banner's AAPS text and gives way to the compact 8,4 (C/SPEC S10); the banner keeps all its texts, "Okklusion um 14:27." included (review fix, checked) | none (compact, fit) | unlit |
| `S1_de_f130_745.png` | S1 in German at font 1,3 and 745 dp | open, highlight | lit |
| `S3_de_f130_745.png` | S3 in German at font 1,3 and 745 dp | closed | unlit |
| `S4_de_f130_745.png` | S4 in German at font 1,3 and 745 dp, night | filled | unlit |
| `S5_de_f130_745.png` | S5 in German at font 1,3 and 745 dp: the dashed orbit drawn smaller as a whole | dashed | unlit |
| `S7_de_f130_745.png` | S7 in German at font 1,3 and 745 dp (Stop at 48 dp) | open | unlit |
| `S8_de_f130_745.png` | S8 in German at font 1,3 and 745 dp: the 3-line loop row and the activity target leave too little room, the calm orbit gives way (fit step 3) | none (compact, fit) | unlit |
| `S11_de_f130_745.png` | BG frozen in German at font 1,3 and 745 dp ("FRAGLICH") | dashed | unlit |
| `S14_de_f130_745_banner_low.png` | URGENT banner + LOW: the closed lens would draw its digits smaller than Family's, so the shared alarm form (Family's LOW tile, at Family's size) takes its place; the LOW row with KH gegessen | shared (LOW tile) | unlit |
| `S17_de_f130_745_banner_no_readings.png` | URGENT banner + no readings at 1,3 / 745: the dashed orbit gives way before the curve's summary line would; the struck grey number, KEINE DATEN beside "letzter Wert 14:12" (as Family) | none (compact, fit) | unlit |
| `S12_de_f130_745.png` | Pod not reached in German at 1,3 / 745: "Pod nicht erreicht" once with what the pod runs, no "Pod öffnen" row | dark | unlit |
| `S13_de_f130_745.png` | Loop paused in German at 1,3 / 745: "Loop von dir pausiert bis 15:32" with what the pump delivers; the 3-line row leaves too little room, the lens gives way to the compact form (fit) | none (compact, fit) | unlit |
| `S15_de_f130_745_banner_bolus.png` | URGENT banner + running bolus in German at 1,3 / 745: "Keine Glukosewerte" said once (R3: AAPS's "BZ-Werte fehlen" is not repeated under it), Stopp at 48 dp | dashed | unlit |
| `S16_de_f130_745_banner_loop_low.png` | "Loop läuft nicht" in the banner during the LOW: the shared alarm form (Family's LOW tile) in place of the lens, so the banner keeps its whole AAPS text without the repeated title (X1: "Seit 16 min keine Loop-Entscheidung, obwohl BZ-Werte ankommen"), as in Family (checked); the LOW row keeps its slot with what the pump delivers | shared (LOW tile) | unlit |
| `S19_carbs_needed.png` | S19: in range 5,0 falling, AAPS asks for 7 g; the "Carbs needed" row with Carbs eaten and the quiet OK puts the light out, the lens, the rim base and the socket stay | open | unlit (row) |
| `S19n_carbs_needed_night.png` | S19 at night | open | unlit (row) |
| `S19b_carbs_ok.png` | S19 two minutes after the OK: the row is gone and the screen is calm (no row, no loop line); the number stays unlit while AAPS still asks for carbs | open | unlit (carbs) |
| `S19c_carbs_ok_more.png` | The OK was given for 7 g ten minutes ago, AAPS now asks for 15 g (5 g or more above): the row is back, with its OK | open | unlit (row) |
| `S19d_low_carbs_no_ok.png` | LOW 3,6 asking for 15 g with an OK given before: the LOW row stays with Carbs eaten and has no OK (a low is never acknowledged away) | closed | unlit (LOW) |
| `S19_de_f130_745.png` | S19 in German at font 1,3 and 745 dp: "KH nötig" with OK and KH gegessen under the text, both whole, the OK at least 48 dp | none (compact, fit: the two verbs take the lens's room) | unlit (row) |
| `S8s_de_f130_745_scene_target.png` | A temp target set by a scene with a long name in German at 1,3 / 745: the caps caption wraps at word ends and shrinks before "NACHMITTAGSSPAZIERGANG" would split | open, highlight | lit |

Fit (C/SPEC §4, measured, never a per-state flag; A's ring geometry with the orbit's metrics: a closed rim, one
centred stack): the orbit shrinks first; then the calm or the dark orbit gives way to its compact form (number and
arrow on one line, no ring), whose number goes down to the fit floor (S8, S10 in German). Under a banner the dark
orbit yields to the banner's AAPS text: it is handed its share less what the text lacks, so it gives way before
the text does (S10 in German). LOW and URGENT LOW never
give way: they pack and are drawn smaller as a whole, as Family draws its LOW tile and URGENT LOW block (S14). The
dashed orbit is kept as A keeps its dashed ring, drawn smaller as a whole (S5 in German); under an URGENT banner it
gives way before the curve's summary line would (S17 in German, C/SPEC fit order: the strip before the compact
form). Every frame passes the clip audit, the fit check, the light check (mint only while lit, never on the rim)
and the orbit check (the form drawn is the state's, and its shape is on the screen).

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
