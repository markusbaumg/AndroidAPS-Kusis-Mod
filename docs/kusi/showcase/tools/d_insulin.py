"""Batch D of the README showcase: the phone's Insulin flow in Calm home, from the app's real code.

    python3 -I d_insulin.py RAW OUT [--renders DIR]

RAW   the render folder of `InsulinFlowRenderTest` (outside the repository); its frames are in
      RAW/insulin_flow_renders/<height>_<language>_<theme>_f<font %>_<nn>_<screen>.png, 384 dp wide at xhdpi
OUT   docs/kusi/img

The renders are the app area of a 384 x 776 dp screen (Galaxy S24 with gesture navigation). Each one gets a generic
40 dp status bar on top and the 16 dp gesture area below (384 x 832 dp, the phone's full screen), is scaled to
kstyle.PHONE_SCREEN and put in the shared phone frame. All values are synthetic (profile "Generic ABC").

With --renders DIR it also writes the review set: every frame palette-quantized into DIR, one contact sheet per set
and DIR/INDEX.md (one line per frame, from the test's index files).
"""
import argparse
import glob
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kstyle as K  # noqa: E402

from PIL import Image, ImageDraw  # noqa: E402

SUB = "insulin_flow_renders"
SET_EN = "776_en_dark_f100"
CLOCK = "14:32"                       # the story's clock (the renders say "Sent 14:32")
STATUS_DP, GESTURE_DP, APP_DP = 40, 16, 776


def frame_path(raw, set_name, screen):
    hits = sorted(glob.glob(os.path.join(raw, SUB, f"{set_name}_[0-9][0-9]_{screen}.png")))
    if len(hits) != 1:
        raise SystemExit(f"{set_name} {screen}: expected one render, found {len(hits)}")
    return hits[0]


def full_screen(raw, set_name, screen):
    """The app area with a generic status bar and the gesture area: the phone's whole 384 x 832 dp screen."""
    app = Image.open(frame_path(raw, set_name, screen)).convert("RGBA")
    k = app.width / 384
    if abs(app.height / k - APP_DP) > 1:
        raise SystemExit(f"{screen}: {app.height / k:.0f} dp tall, the phone images use the {APP_DP} dp set")
    top, bottom = int(round(STATUS_DP * k)), int(round(GESTURE_DP * k))
    scr = Image.new("RGBA", (app.width, top + app.height + bottom))
    # the status bar continues what is behind it (the dimmed home), the gesture area the sheet's surface
    scr.paste(app.getpixel((app.width // 2, 0)), (0, 0, app.width, top))
    scr.alpha_composite(app, (0, top))
    scr.paste(app.getpixel((app.width // 2, app.height - 1)), (0, top + app.height, app.width, scr.height))
    scr = scr.resize(K.PHONE_SCREEN, Image.LANCZOS)
    dark = sum(app.getpixel((app.width // 2, 0))[:3]) < 3 * 128
    K.status_bar(scr, ink=not dark, time=CLOCK)
    bottom_dark = sum(app.getpixel((app.width // 2, app.height - 1))[:3]) < 3 * 128
    K.gesture_pill(scr, ink=not bottom_dark)
    return scr


def phone_row(img, raw, items, top, ph=None):
    """Four (or fewer) phones across the stage, captions under each; checks that the captions fit their pitch."""
    n = len(items)
    pw = (K.W_FULL - 2 * K.PAD - 3 * K.GAP) / 4
    pitch = pw + K.GAP
    f_t, f_s = K.font(30, "Medium"), K.font(22)
    cap_w = max(max(f_t.getlength(t), f_s.getlength(s or "")) for _, t, s in items)
    if cap_w > pitch - 24:
        raise SystemExit(f"captions too wide ({cap_w:.0f} px for a {pitch:.0f} px pitch)")
    probe = K.phone(Image.new("RGBA", K.PHONE_SCREEN), 1000)
    ph = ph or int(pw * probe.height / probe.width)
    cx0 = img.width / 2 - pitch * (n - 1) / 2
    for i, (screen, title, sub) in enumerate(items):
        dev = K.phone(full_screen(raw, SET_EN, screen), ph)
        cx = cx0 + i * pitch
        K.place(img, dev, (cx - dev.width / 2, top))
        K.caption(img, cx, top + ph + 16, title, sub)
    return ph


def centred_top(ph, h):
    block = ph + 16 + 42 + 26            # phone, gap, title line, descriptor line
    return int((h - 24 - block) / 2)     # centred, a little above the footnote line


def d1(raw, out):
    """The everyday path: type the carbs, AAPS's own lines, hold, sent."""
    h = 1000
    img = K.stage(K.W_FULL, h)
    items = [("s1_meal_45g", "Type what you eat", "AAPS's calculator answers"),
             ("s6_confirm_meal_45g", "AAPS's own lines", "nothing is given yet"),
             ("s6_holding", "Hold about 1 s", "a tap does nothing"),
             ("s8_sent", "Sent", "the pod confirms it")]
    probe = K.phone(Image.new("RGBA", K.PHONE_SCREEN), 1000)
    ph = int((K.W_FULL - 2 * K.PAD - 3 * K.GAP) / 4 * probe.height / probe.width)
    phone_row(img, raw, items, centred_top(ph, h), ph)
    K.footnote(img, K.FOOT_CODE)
    K.save_webp(img, os.path.join(out, "phone-insulin-flow.webp"))


def d2(raw, out):
    """The guards: each one in words on the screen it concerns."""
    h = 1000
    img = K.stage(K.W_FULL, h)
    items = [("s1_low_while_open_45g", "Low while open", "a red warning, you decide"),
             ("s1f_old_glucose_fingerstick", "Old glucose", "fingerstick first"),
             ("s6_confirm_limit_cut", "Above max bolus", "AAPS cuts, you see it"),
             ("s7_pen_above_max_8", "Pen dose above max", "record only, a second hold")]
    probe = K.phone(Image.new("RGBA", K.PHONE_SCREEN), 1000)
    ph = int((K.W_FULL - 2 * K.PAD - 3 * K.GAP) / 4 * probe.height / probe.width)
    phone_row(img, raw, items, centred_top(ph, h), ph)
    K.footnote(img, K.FOOT_CODE)
    K.save_webp(img, os.path.join(out, "phone-insulin-guards.webp"))


def d3(raw, out):
    """One phone for the right column: the entry at 0 g, with the quick amounts, Own amount, Pen dose, Carbs only."""
    w, h = K.W_HALF, 1100
    img = K.stage(w, h)
    ph = 900
    dev = K.phone(full_screen(raw, SET_EN, "s1_entry_0g"), ph)
    top = int((h - 24 - (ph + 16 + 42 + 26)) / 2)
    K.place(img, dev, ((w - dev.width) / 2, top))
    K.caption(img, w / 2, top + ph + 16, "Zero is an answer too", "and the quick amounts are one tap")
    K.footnote(img, K.FOOT_CODE)
    K.save_webp(img, os.path.join(out, "phone-insulin-entry.webp"))


# ------------------------------------------------------------------------------------------------ the review set

SETS = [
    ("776_en_dark_f100", "776 dp · English · dark · font 1,0"),
    ("745_de_dark_f130", "745 dp · German · dark · font 1,3"),
    ("776_de_dark_f130", "776 dp · German · dark · font 1,3"),
    ("776_en_light_f100", "776 dp · English · light · font 1,0"),
    ("776_en_night_f100", "776 dp · English · night palette (03:12) · font 1,0"),
]

INDEX_HEAD = """# Insulin flow renders

The Insulin flow of Calm home (design: [`../DESIGN_AND_PLAN.md`](../DESIGN_AND_PLAN.md)), drawn by the app's real
code: Robolectric (GraphicsMode NATIVE), no device and no emulator. **Synthetic data only:** profile "Generic ABC"
(IC 10 g/U, calculator ISF 2,5 mmol/L/U, target 5,5, max bolus 6,00 U, max carbs 48 g, AAPS hard limit 17 U, pod step
0,05 U), a story at 14:32 with glucose 7,4 ↗, 0,90 U bolus and 0,35 U basal insulin active, 30 g carbs active and a
1,0 U bolus 42 minutes ago. The AAPS side is a test double (`RenderInsulinBackend`): it writes the confirmation lines
with AAPS's own strings, and its calculator only makes believable numbers for a picture; it never doses.

Generated by `InsulinFlowRenderTest`, then palette-quantized (256 colours, no dither) with the contact sheets:

```
./gradlew :kusi:calmhome:testDebugUnitTest --tests '*InsulinFlowRenderTest' -Pkusi.calmhome.renderDir=$RAW
python3 -I docs/kusi/showcase/tools/d_insulin.py $RAW docs/kusi/img --renders docs/kusi/insulin-flow/renders
```

File names: `<height>_<language>_<theme>_f<font %>_<nn>_<screen>.png`. Heights are the Galaxy S24 content heights:
776 dp with gesture navigation, 745 dp with three buttons (width 384 dp, xhdpi). `night` is a light phone at 03:12
with "Dark at night" on: the night palette, as the phone draws it. The flow writes every amount with Calm home's
decimal comma (`4,00 U`), as the strip does; only AAPS's own lines on the confirm keep AAPS's format (`Bolus: 4.00 U`).
In a LOW or URGENT LOW the flow is not locked (owner, 30 Nov 2026): a red warning line sits on the sheet and on the
confirm, and the dose goes through the same confirm and hold.

Every frame passed the clip audit (`ClipAudit`): no text cut or ellipsized, no line wider than its box, none broken
inside a word or between a number and its unit. On S1 at 0 g the quick row (0,5, 1,0, Own amount, Pen dose, Carbs
only) and the primary button are fully on screen in every set, also German at font 1,3 on 745 dp (checked by the
test). When the sheet opens in a low the quick row comes before the keypad, and its place stays while the sheet is
open, so a new reading moves no key (dosing review R9-3; a low that comes later keeps the row under the keypad, frame
16). On the low entry screen (frame 14) its five cells are on screen without scrolling, clear of the "more below"
chevron, in every set (checked by the test). While the quick amounts are off, one cell in their place says why (no
reason line under the row); where the row sits lower on a long sheet (frames 18, 32, 33, 37 in some sets) that cell can
be under the chevron, and the same reason is in the line at the top. Above max bolus the pen screen's amber card
carries the keypad's ⌫ (build panel §15: simulated personas (AI), not real people; not a clinical or usability study). Where the sheet's middle is taller than the screen (carbs typed at DE 1,3, a
low warning), it scrolls under Calm home's "more below" chevron, and on the confirm the hold stays inactive until
AAPS's last line has been on screen (the frames say so).

Contact sheets: """


def quantize(src, dst):
    im = Image.open(src).convert("RGB")
    im.quantize(256, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).save(dst, optimize=True)


def contact(files, title, path):
    cols, tw = 8, 192
    th = int(tw * Image.open(files[0]).height / Image.open(files[0]).width)
    lab, pad, head = 34, 16, 70
    rows = (len(files) + cols - 1) // cols
    W = cols * tw + (cols + 1) * pad
    H = head + rows * (th + lab + pad) + pad
    img = Image.new("RGB", (W, H), K.STAGE_TOP)
    d = ImageDraw.Draw(img)
    d.text((pad, 24), title, font=K.font(28, "Medium"), fill=K.TXT1)
    f = K.font(14)
    for i, p in enumerate(files):
        r, c = divmod(i, cols)
        x, y = pad + c * (tw + pad), head + r * (th + lab + pad)
        img.paste(Image.open(p).convert("RGB").resize((tw, th), Image.LANCZOS), (x, y))
        name = os.path.basename(p)[:-4].split("_", 4)[-1]
        d.text((x, y + th + 6), name, font=f, fill=K.TXT2)
    K.save_webp(img.convert("RGBA"), path, max_kb=900)


def review_set(raw, dest):
    os.makedirs(dest, exist_ok=True)
    for old in glob.glob(os.path.join(dest, "*.png")) + glob.glob(os.path.join(dest, "contact_*.webp")):
        os.remove(old)
    lines, sheets = [], []
    for set_name, title in SETS:
        idx = os.path.join(raw, SUB, f"index_{set_name}.txt")
        if not os.path.exists(idx):
            raise SystemExit(f"missing {idx}")
        entries = [ln.split("\t", 1) for ln in open(idx, encoding="utf-8").read().splitlines() if ln.strip()]
        files = []
        lines.append(f"\n## {title}\n")
        for name, what in entries:
            src = os.path.join(raw, SUB, name)
            quantize(src, os.path.join(dest, name))
            files.append(src)
            lines.append(f"- `{name}`: {what}")
        sheet = f"contact_{set_name}.webp"
        contact(files, title, os.path.join(dest, sheet))
        sheets.append(f"[`{sheet}`]({sheet})")
    with open(os.path.join(dest, "INDEX.md"), "w", encoding="utf-8") as out:
        out.write(INDEX_HEAD + ", ".join(sheets) + ".\n" + "\n".join(lines) + "\n")
    print(f"{dest}: {sum(1 for ln in lines if ln.startswith('- '))} frames, {len(sheets)} contact sheets")


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("raw")
    ap.add_argument("out")
    ap.add_argument("--renders", help="also write the quantized review set, contact sheets and INDEX.md here")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    for job in (d1, d2, d3):
        job(a.raw, a.out)
    if a.renders:
        review_set(a.raw, a.renders)


if __name__ == "__main__":
    main()
