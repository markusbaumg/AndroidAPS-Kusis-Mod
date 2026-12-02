"""The wired calm sheet's review set (build 1614, extended in build 1615), from the app's real Compose code: the `W_` frames.

    python3 -I wired_set.py RAW DEST

RAW   the render folder of `CalmWizardWiredRenderTest` (outside the repository); its frames are in
      RAW/calm_wizard_wired/W_<set>_<nn>_<screen>.png with one index_W_<set>.txt per set (file<TAB>what it shows)
DEST  docs/kusi/insulin-flow/calm-wizard/renders

Replaces only the W_ frames and their contact sheets in DEST (the prototype's A, B2 and C frames are review_set.py's),
palette-quantized (256 colours, no dither), and the "Wired" section of DEST/INDEX.md between its two markers.
All values are synthetic (profile "Generic ABC").
"""
import glob
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import review_set as R  # noqa: E402

SUB = "calm_wizard_wired"
SETS = [
    ("W_776_de_dark_f100", "W · verdrahtet (Build 1615) · 776 dp · Deutsch · dunkel · Schrift 1,0"),
    ("W_776_de_dark_f130", "W · verdrahtet (Build 1615) · 776 dp · Deutsch · dunkel · Schrift 1,3"),
    ("W_745_de_dark_f130", "W · verdrahtet (Build 1615) · 745 dp (drei Tasten) · Deutsch · dunkel · Schrift 1,3"),
    ("W_776_de_light_f100", "W · verdrahtet (Build 1615) · 776 dp · Deutsch · hell · Schrift 1,0"),
    ("W_776_de_night_f100", "W · verdrahtet (Build 1615) · 776 dp · Deutsch · Nacht · Schrift 1,0"),
    ("W_412_de_dark_f100", "W · verdrahtet (Build 1615) · 412 × 836 dp · Deutsch · dunkel · Schrift 1,0"),
    ("W_412_de_dark_f130", "W · verdrahtet (Build 1615) · 412 × 836 dp · Deutsch · dunkel · Schrift 1,3"),
]

BEGIN = "<!-- wired: begin -->"
END = "<!-- wired: end -->"

HEAD = """## Wired: the calm sheet as the live insulin sheet (build 1615 candidate)

`W_` frames: **the calm sheet B wired into the live insulin flow** (spec §24), drawn by `CalmWizardWiredRenderTest`:
the real Calm home, its Insulin button (tap and hold), the real `InsulinFlow` with its controller and the calm sheet's
host, against the flow's synthetic AAPS (`RenderInsulinBackend`, a picture-only calculator; test data, never used to
dose). Nothing on these frames is the prototype's fixture: the grams are the flow's carbs field, the IE number is the
calculator's `insulinAfterConstraints`, shown only while its result is tagged with exactly those inputs and that
reading (hook H9, emulated by the double as the view model tags it), the insulin words are today's quick amounts, the
insulin scale ends at the effective max bolus, and the sheet's top comes from Calm home's own measured blocks. The frames show the B2 states as the live flow draws
them, the hand-off to today's S6 confirm (hold about 1 s), Cancel back to the sheet, the long press on the Insulin
tab, a low (red card, "Nur KH eintragen" strong, never a lock), an old reading (the fingerstick on build 1613's S1-F),
falling fast (quick amounts off) and the switch back to build 1613's keypad. Since the review fixes: Anpassen has no
"… prüfen" (Fertig goes back to the number and its reasons), Kuchen's reasons count the carbs eaten now, Mehr keeps a
red line in a low, and the low's insulin row goes to today's S6 with its red warning. Every frame passed the clip
audit; choosing never prepared anything. At font 1,3 the numerals follow the fixed `cappedSp` (never smaller than at
1,0), on the sheet and on S6. Sets: dark, light and night at 776 dp, 745 dp (three buttons) and 412 × 836 dp.

Build 1615 (spec §25): the bar's gearing is 10 dp for the first step and 7 dp for each further one (1614: 12 dp); the
cue slot (the red and amber cards and the one-line cues such as "Rechner wartet auf den neuen Wert" or "Langsam") sits
right under the tabs in every state (§25.2 decision 9: frames 03, 08, 17, 20 and 22 changed for it), and at font 1,3
falling fast on the Insulin tab is one amber helper line instead of a card (decision 10, frame 22). The wired air cap
of 96 dp (decision 5) does not bind in these seven sets: the sheet already sits right under the glucose, so no frame
moved for it. Frames 24 to 35 of every set show the new settings
"Insulin-Blatt öffnet mit" and "Startwert Kohlenhydrate / Insulin": a tap on the first tab Insulin at its start value
2,00 IE with the quiet line "Startwert aus den Einstellungen", its hand-off to S6 ("feste Menge, ohne Rechner"), the
hold on Kohlenhydrate at 20 g, the default first tab at 20 g, and every case without a start value (a low and old
glucose open Kohlenhydrate at 0 g, falling fast, a bolus 12 min ago, 2,40 IE active, a low arriving while the start
value shows, a max bolus of 2,40 IE), each at 0 with its reason. Choosing or pre-filling never prepared anything.

Build 1615 review fixes (spec §25.11): the untouched start value says "Startwert, ohne Rechner" right under the number
(frame 24, UX F4); falling fast with a start value set says "Kein Startwert · Schnellmengen aus." (at font 1,3 "Glukose
fällt schnell: kein Startwert", frame 30, UX F2); old glucose offers "Fingerstich eingeben" also at 0 g (frame 31, UX
F1). Two new frames: 36, the night rule at 23:40 ("Kein Startwert in der Nacht"; the night palette's frames 24, 26 and
27 stand for 22:00 to 22:59 and 06:00 to 06:59), and 37, a withheld carbs start value (the hold 12 min after a bolus,
"Kein Startwert: Bolus vor 12 Min."). TalkBack's hold labels are asserted on frames 26 to 28.

```
./gradle-locked.sh :kusi:calmhome:testDebugUnitTest --tests 'app.aaps.kusi.calmhome.ui.insulin.CalmWizardWiredRenderTest' -Pkusi.calmhome.renderDir=$RAW
python3 -I docs/kusi/insulin-flow/calm-wizard/tools/wired_set.py $RAW docs/kusi/insulin-flow/calm-wizard/renders
```

Contact sheets: """


def section(raw, dest):
    lines, sheets = [], []
    for set_name, title in SETS:
        idx = os.path.join(raw, SUB, f"index_{set_name}.txt")
        if not os.path.exists(idx):
            raise SystemExit(f"missing {idx}")
        entries = [ln.split("\t", 1) for ln in open(idx, encoding="utf-8").read().splitlines() if ln.strip()]
        files = []
        lines.append(f"\n### {title}\n")
        for name, what in entries:
            src = os.path.join(raw, SUB, name)
            R.quantize(src, os.path.join(dest, name))
            files.append(src)
            lines.append(f"- [`{name}`]({name}): {what}")
        sheet = f"contact_{set_name}.webp"
        R.contact(files, title, os.path.join(dest, sheet))
        sheets.append(f"[`{sheet}`]({sheet})")
    return BEGIN + "\n" + HEAD + ", ".join(sheets) + ".\n" + "\n".join(lines) + "\n" + END + "\n", sum(1 for ln in lines if ln.startswith("- "))


def main():
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    raw, dest = sys.argv[1], sys.argv[2]
    os.makedirs(dest, exist_ok=True)
    for old in glob.glob(os.path.join(dest, "W_*.png")) + glob.glob(os.path.join(dest, "contact_W_*.webp")):
        os.remove(old)
    text, frames = section(raw, dest)
    index = os.path.join(dest, "INDEX.md")
    body = open(index, encoding="utf-8").read() if os.path.exists(index) else ""
    if BEGIN in body and END in body:
        body = body[: body.index(BEGIN)] + text + body[body.index(END) + len(END) + 1:]
    else:
        body = body.rstrip("\n") + "\n\n" + text
    with open(index, "w", encoding="utf-8") as out:
        out.write(body)
    print(f"{dest}: {frames} wired frames, {len(SETS)} contact sheets")


if __name__ == "__main__":
    main()
