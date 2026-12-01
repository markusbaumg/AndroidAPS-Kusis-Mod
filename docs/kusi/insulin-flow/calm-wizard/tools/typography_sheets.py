"""B calm's typography polish (CALM_WIZARD_SPEC.md §23.30): the compare sheet and the before/after sheet.

    python3 -I typography_sheets.py RAW DEST

RAW   the render folder of `CalmWizardRenderTest` (outside the repository), rendered with -Pkusi.calmhome.renderDir:
      RAW/calm_wizard/B2T_<option>_776_de_dark_f<font>_<nn>_<screen>.png and type_B2T_*.txt (the compare), and
      B2_776_de_dark_f100_*.png with type_B2_776_de_dark_f100.txt (the polished set)
DEST  docs/kusi/insulin-flow/calm-wizard/renders

Writes DEST/compare_B2_typography.webp (frames 02, 12, 17, 09 at 776 dp, font 1,0 and 1,3, dark, German: "heute" and
the options T1, T2, T3) and DEST/compare_B2_before_after.webp (frames 02, 12, 17, 23 at 776 dp / 1,0; "vorher" is the
frame of commit 7a03ec492c from git, "nachher" the new render). Every gap is measured in the pixels (2 px per dp): from
the number line's lowest ink (the comma's tail) to the quiet text's first ink, and from the number's baseline. Prints
the measures as a table. All values are synthetic (profile "Generic ABC").
"""
import io
import os
import re
import subprocess
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "..", "showcase", "tools"))
import kstyle as K  # noqa: E402

from PIL import Image, ImageDraw  # noqa: E402

PX = 2.0  # xhdpi
SUB = "calm_wizard"
BEFORE_COMMIT = "7a03ec492c"
RENDERS = "docs/kusi/insulin-flow/calm-wizard/renders"

OPTIONS = [
    ("heute", "heute", ["Zahl 56 sp SemiBold · IE 22 sp SemiBold", "Gramm 30 sp SemiBold", "4 dp bis zum Text · Beträge weiss"]),
    ("T1", "T1 leichter", ["Zahl 48 sp Medium · IE 20 sp Normal", "Gramm 26 sp Medium", "12 dp bis zum Text · Beträge text2 Medium"]),
    ("T2", "T2 luftig", ["Zahl 44 sp Normal · IE 18 sp, Blau 75 %", "Gramm 24 sp Normal", "16 dp bis zum Text · 14/20 sp, alles text2"]),
    ("T3", "T3 ruhig · gewählt", ["Zahl 50 sp Medium · IE 20 sp Medium", "Gramm 26 sp Medium", "14 dp bis zum Text · Beträge text2 Medium"]),
]
FRAMES = [
    ("02_carbs_45g_word", "02 · 45 g, Antwort 4,00 IE"),
    ("12_insulin_word_1_00", "12 · Insulin 1,00 IE"),
    ("17_carbs_low_15g", "17 · Tief, 15 g"),
    ("09_carbs_iob_off_45g", "09 · nahe Max-Bolus"),
]
FONTS = [("f100", "Schrift 1,0"), ("f130", "Schrift 1,3")]
BA_FRAMES = [
    ("02_carbs_45g_word", "02 · 45 g, Antwort 4,00 IE"),
    ("12_insulin_word_1_00", "12 · Insulin 1,00 IE"),
    ("17_carbs_low_15g", "17 · Tief, 15 g: Nur KH bleibt stark"),
    ("23_mehr_carbs_45g", "23 · Mehr bei 45 g"),
]


def de(x, nd=1):
    return f"{x:.{nd}f}".replace(".", ",")


def parse(path):
    """type_<set>.txt: one line per frame, every part "name top..bottom [base b]" in dp; "#" lines are findings"""
    out = {}
    for ln in open(path, encoding="utf-8"):
        if ln.startswith("#") or not ln.strip():
            continue
        f = ln.rstrip("\n").split("\t")
        d = {}
        for part in f[1:]:
            m = re.match(r"(\w+) (\S+)(?: base (\S+))?", part)
            key, span, base = m.group(1), m.group(2), m.group(3)
            if ".." in span:
                a, b = span.split("..")
                d[key] = (float(a), float(b))
            elif span != "-":
                d[key] = float(span)
            if base and base != "-":
                d[key + "_base"] = float(base)
        out[f[0]] = d
    return out


def ink_rows(im, y0, y1, bg, thr=48):
    px = im.load()
    rows = []
    for y in range(max(0, int(round(y0))), min(im.height, int(round(y1)))):
        rows.append(any(max(abs(px[x, y][0] - bg[0]), abs(px[x, y][1] - bg[1]), abs(px[x, y][2] - bg[2])) > thr for x in range(40, im.width - 40)))
    return rows


def measure(im, d):
    """the air under the number (dp): from the number line's lowest ink to the quiet text's first ink, and from the number's baseline"""
    line, quiet = d["line"], d["quiet"]
    bg = im.getpixel((8, int(quiet[0] * PX)))
    r = ink_rows(im, line[0] * PX, quiet[0] * PX, bg)
    ys = [i for i, h in enumerate(r) if h]
    top, bottom = line[0] * PX + ys[0], line[0] * PX + ys[-1]
    q = ink_rows(im, quiet[0] * PX, quiet[1] * PX, bg)
    qtop = quiet[0] * PX + q.index(True)
    base = d.get("hero_base") or d.get("grams_base")
    return {
        "air": (qtop - bottom - 1) / PX,
        "base_air": (qtop - base * PX) / PX,
        "cap": d["hero_base"] - top / PX if "hero_base" in d else None,
    }


def crop_box(d, pad_top=24, pad_bottom=8):
    top = d["number"][0] - pad_top
    if "cue" in d:
        top = min(top, d["cue"][0] - 4)
    return top, d["primary"][1] + pad_bottom


def compare(raw, dest):
    src = os.path.join(raw, SUB)
    meas = {}
    for font, _ in FONTS:
        meas.update(parse(os.path.join(src, f"type_B2T_776_de_dark_{font}.txt")))
    scale, cw, gap, lab_w = 0.6, int(768 * 0.6), 24, 230
    head = 250
    rows = []
    for font, fl in FONTS:
        for fr, frl in FRAMES:
            boxes = [crop_box(meas[f"B2T_{o}_776_de_dark_{font}_{fr}"]) for o, _, _ in OPTIONS]
            rows.append((font, fl, fr, frl, min(b[0] for b in boxes), max(b[1] for b in boxes)))
    cell_h = [int((b - t) * PX * scale) for _, _, _, _, t, b in rows]
    cap_h = 30
    W = lab_w + len(OPTIONS) * (cw + gap) + gap
    H = head + sum(h + cap_h + gap for h in cell_h) + 70
    img = Image.new("RGB", (W, H), K.STAGE_TOP)
    d = ImageDraw.Draw(img)
    d.text((gap, 22), "B calm · die Zahl und ihr Text: heute und drei Varianten", font=K.font(34, "Medium"), fill=K.TXT1)
    d.text((gap, 70), "776 dp · dunkel · Deutsch · Schrift 1,0 und 1,3 · gemessen: Luft von der Zahl (Komma) bis zum Text darunter, in dp",
           font=K.font(19), fill=K.TXT3)
    for i, (o, title, lines) in enumerate(OPTIONS):
        x = lab_w + gap + i * (cw + gap)
        d.text((x, 118), title, font=K.font(25, "Medium"), fill=K.TT if o == "T3" else K.TXT1)
        for j, ln in enumerate(lines):
            d.text((x, 154 + j * 25), ln, font=K.font(17), fill=K.TXT2)
    y = head
    table = []
    for (font, fl, fr, frl, top, bottom), h in zip(rows, cell_h):
        d.text((gap, y + 8), frl, font=K.font(19, "Medium"), fill=K.TXT1)
        d.text((gap, y + 36), fl, font=K.font(17), fill=K.TXT3)
        for i, (o, _, _) in enumerate(OPTIONS):
            name = f"B2T_{o}_776_de_dark_{font}_{fr}"
            im = Image.open(os.path.join(src, name + ".png")).convert("RGB")
            m = measure(im, meas[name])
            table.append((o, font, fr, m))
            c = im.crop((0, int(top * PX), im.width, int(bottom * PX))).resize((cw, h), Image.LANCZOS)
            x = lab_w + gap + i * (cw + gap)
            img.paste(c, (x, y))
            cap = f"Luft {de(m['air'])} dp · ab Grundlinie {de(m['base_air'])} dp" + (f" · Ziffern {de(m['cap'])} dp hoch" if m["cap"] else "")
            d.text((x, y + h + 6), cap, font=K.font(16), fill=K.TXT2)
        y += h + cap_h + gap
    d.text((gap, H - 52), "Gerendert aus dem echten Code (Robolectric), synthetische Daten · nur ein Prototyp, nicht in der App verdrahtet",
           font=K.font(16), fill=K.MUTED)
    K.save_webp(img, os.path.join(dest, "compare_B2_typography.webp"), max_kb=1800)
    return table


def git_png(path):
    """the frame at [path] (from the repository's root) in commit BEFORE_COMMIT; works from any current directory"""
    here = os.path.dirname(os.path.abspath(__file__))
    data = subprocess.run(["git", "show", f"{BEFORE_COMMIT}:{path}"], check=True, capture_output=True, cwd=here).stdout
    return Image.open(io.BytesIO(data)).convert("RGB")


def before_after(raw, dest):
    src = os.path.join(raw, SUB)
    meas = parse(os.path.join(src, "type_B2_776_de_dark_f100.txt"))
    half, gap, lab = 384, 16, 66
    block_w = 2 * half + gap
    zoom_h = {}
    for fr, _ in BA_FRAMES:
        n = meas[f"B2_776_de_dark_f100_{fr}"]["number"]
        zoom_h[fr] = (n[0] - 16, n[1] + 12)
    zh = max(int((b - t) * PX) for t, b in zoom_h.values())
    block_h = lab + 776 + gap + 2 * (24 + zh) + gap
    W = 2 * block_w + 3 * 32
    head = 120
    H = head + 2 * (block_h + 32) + 40
    img = Image.new("RGB", (W, H), K.STAGE_TOP)
    d = ImageDraw.Draw(img)
    d.text((32, 22), "B calm · vorher und nachher: leichtere Zahl, mehr Luft darunter", font=K.font(34, "Medium"), fill=K.TXT1)
    d.text((32, 70), f"776 dp · dunkel · Deutsch · Schrift 1,0 · vorher = Commit {BEFORE_COMMIT} · unten je der Ausschnitt in doppelter Größe",
           font=K.font(19), fill=K.TXT3)
    table = []
    for k, (fr, title) in enumerate(BA_FRAMES):
        bx = 32 + (k % 2) * (block_w + 32)
        by = head + (k // 2) * (block_h + 32)
        name = f"B2_776_de_dark_f100_{fr}"
        before = git_png(f"{RENDERS}/{name}.png")
        after = Image.open(os.path.join(src, name + ".png")).convert("RGB")
        d.text((bx, by), title, font=K.font(22, "Medium"), fill=K.TXT1)
        for j, (im, word) in enumerate(((before, "vorher"), (after, "nachher"))):
            x = bx + j * (half + gap)
            img.paste(im.resize((half, 776), Image.LANCZOS), (x, by + lab))
            d.text((x, by + 36), word, font=K.font(18, "Medium"), fill=K.TT if j else K.TXT2)
        t, b = zoom_h[fr]
        y = by + lab + 776 + gap
        if fr != "23_mehr_carbs_45g":
            m = measure(after, meas[name])
            table.append((fr, m))
        for j, (im, word) in enumerate(((before, "vorher"), (after, "nachher"))):
            d.text((bx, y), word, font=K.font(17), fill=K.TT if j else K.TXT2)
            c = im.crop((0, int(t * PX), im.width, int(t * PX) + zh))
            img.paste(c.resize((block_w, int(zh * block_w / im.width)), Image.LANCZOS), (bx, y + 24))
            y += 24 + zh
    d.text((32, H - 34), "Gerendert aus dem echten Code (Robolectric), synthetische Daten · nur ein Prototyp, nicht in der App verdrahtet",
           font=K.font(16), fill=K.MUTED)
    K.save_webp(img, os.path.join(dest, "compare_B2_before_after.webp"), max_kb=1600)
    return table


def main():
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    raw, dest = sys.argv[1], sys.argv[2]
    for o, font, fr, m in compare(raw, dest):
        print(f"compare\t{o}\t{font}\t{fr}\tair {de(m['air'])}\tbaseline {de(m['base_air'])}\tcap {de(m['cap']) if m['cap'] else '-'}")
    for fr, m in before_after(raw, dest):
        print(f"after\t{fr}\tair {de(m['air'])}\tbaseline {de(m['base_air'])}\tcap {de(m['cap']) if m['cap'] else '-'}")


if __name__ == "__main__":
    main()
