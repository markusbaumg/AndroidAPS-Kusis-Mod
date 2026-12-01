"""The wired calm sheet's review set (build 1614), from the app's real Compose code: the `W_` frames.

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
    ("W_776_de_dark_f100", "W · verdrahtet (Build 1614) · 776 dp · Deutsch · dunkel · Schrift 1,0"),
    ("W_776_de_dark_f130", "W · verdrahtet (Build 1614) · 776 dp · Deutsch · dunkel · Schrift 1,3"),
    ("W_745_de_dark_f130", "W · verdrahtet (Build 1614) · 745 dp (drei Tasten) · Deutsch · dunkel · Schrift 1,3"),
    ("W_776_de_light_f100", "W · verdrahtet (Build 1614) · 776 dp · Deutsch · hell · Schrift 1,0"),
    ("W_776_de_night_f100", "W · verdrahtet (Build 1614) · 776 dp · Deutsch · Nacht · Schrift 1,0"),
    ("W_412_de_dark_f100", "W · verdrahtet (Build 1614) · 412 × 836 dp · Deutsch · dunkel · Schrift 1,0"),
    ("W_412_de_dark_f130", "W · verdrahtet (Build 1614) · 412 × 836 dp · Deutsch · dunkel · Schrift 1,3"),
]

BEGIN = "<!-- wired: begin -->"
END = "<!-- wired: end -->"

HEAD = """## Wired: the calm sheet as the live insulin sheet (build 1614 candidate)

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
