"""Calm home images of the README: the four designs, lit and unlit, and the safety states.

    python3 -I docs/kusi/showcase/tools/calm_home_images.py [RENDERS] [OUT] [options]

RENDERS  the output folder of CalmRedesignRenderTest (default: docs/kusi/calm-home/renders/redesign). Family's frames
         sit at its top, Halo's in A/, Glass's in B/ and Orbit's in C/, the test's own layout.
OUT      default docs/kusi/img. Writes calm-home-designs.webp and calm-home-safety.webp.

Options
  --only designs,safety      build only these images
  --lit NAME                 the lit row of calm-home-designs (default S1_in_range; S1n_…, S1l_… also have captions)
  --unlit NAME               the unlit row (default S19_carbs_needed: AAPS asks for carbs, the row with Carbs eaten
                             and OK, the light out; S1a_…, S2_… and S19b_… also have captions)
  --safety LIST              the frames of calm-home-safety, comma-separated, each NAME or DESIGN:NAME (default
                             halo:S4_urgent_low_night,orbit:S5_no_glucose,glass:S6_pod_fault,S8_tt_loop_not_running)
  --dirs LIST                design folders inside RENDERS (default family=.,halo=A,glass=B,orbit=C)
  --strings FILE             the app's strings_calm_home.xml; the designs' one-line descriptions come from the
                             "Design" setting there (default kusi/calmhome/src/main/res/values/strings_calm_home.xml)
  --stamp TEXT               a visible note in the bottom-left corner, e.g. "Provisional: build 1607 renders"

NAME is a file name in a design folder without ".png". Captions are keyed by the frame id, the name up to the first
"_" (ROW and SAFETY below), so a renamed frame keeps its caption; a frame id without a caption stops the script.

The renders are the app's real Compose screens (Robolectric, synthetic fixtures), 384 dp wide at 2 px per dp and
776 dp (gesture bar) or 745 dp (three buttons) tall, the content area between the system bars. Each one is put on a
1080 x 2340 px phone screen (384 x 832 dp at 2.8125): a 39 dp status bar on top, the rest of the 832 dp at the bottom,
both filled with the render's own edge rows, then framed with the shared style (kstyle.py). Nothing is drawn over the
app's pixels. Pillow only, no absolute paths.

Re-run on new renders:
    ./gradlew :kusi:calmhome:testDebugUnitTest --tests '*CalmRedesignRenderTest*' \\
        -Pkusi.calmhome.renderDir=$PWD/docs/kusi/calm-home/renders/redesign
    python3 -I docs/kusi/showcase/tools/calm_home_images.py
"""
import argparse
import os
import re
import sys
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import kstyle as K  # noqa: E402

from PIL import Image, ImageDraw  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, "..", "..", "..", ".."))
RENDERS_DEFAULT = os.path.join(ROOT, "docs", "kusi", "calm-home", "renders", "redesign")
OUT_DEFAULT = os.path.join(ROOT, "docs", "kusi", "img")
STRINGS_DEFAULT = os.path.join(ROOT, "kusi", "calmhome", "src", "main", "res", "values", "strings_calm_home.xml")

DESIGNS = ["family", "halo", "glass", "orbit"]          # the order of the setting
DIRS_DEFAULT = "family=.,halo=A,glass=B,orbit=C"
# used only when the strings file has no description for a design
DESCRIPTION_FALLBACK = {"family": "the lit number", "halo": "the watch ring", "glass": "a frosted card",
                        "orbit": "a lit lens rim"}

# Captions of the known frames, keyed by the frame id of CalmRedesignRenderTest (the name up to the first "_", so
# "S4" captions S4_urgent_low_night). A frame without a caption fails loudly: add it here.
ROW = {  # designs image: row label and its descriptor
    "S1": ("Lit", "fresh, in range, loop on time"),
    "S1n": ("Lit", "the same moment at night"),
    "S1l": ("Lit", "the light palette"),
    "S1a": ("Unlit", "the same reading, 8 minutes old"),
    "S2": ("Unlit", "above range"),
    "S19": ("Unlit", "AAPS asks for carbs: Carbs eaten or OK"),
    "S19b": ("Unlit", "after OK: the row is gone, the light stays out"),
}
SAFETY = {  # safety image: title and what the pump does now (or what the screen locks), in the render's own words
    "S3": ("Low, carbs needed", "Insulin locked"),
    "S4": ("Urgent low at night", "Insulin locked"),
    "S5": ("No glucose for 20 min", "Temp basal 0,60 U/h until 14:42"),
    "S6": ("Pod fault", "Insulin stopped"),
    "S7": ("Bolus running", "Stop in one tap"),
    "S8": ("Loop not running", "Temp basal 1,40 U/h until 14:46"),
    "S11": ("Readings look frozen", "Fingerstick first"),
    "S12": ("Pod not reached", "Temp basal 1,40 U/h until 14:46"),
    "S13": ("Loop paused by you", "Normal basal continues"),
    "S18": ("No glucose for 45 min", "Never the old value"),
}


def frame_id(name):
    return name.split("_", 1)[0]


def caption_of(table, name, table_name):
    key = frame_id(name)
    if key not in table:
        raise SystemExit(f"{name}: no caption for frame id {key}, add it to {table_name} in {os.path.basename(__file__)}")
    return table[key]
SAFETY_DEFAULT = "halo:S4_urgent_low_night,orbit:S5_no_glucose,glass:S6_pod_fault,S8_tt_loop_not_running"

DP = 2                      # render pixels per dp
FRAME_DP = (384, 832)       # the phone: PHONE_SCREEN at 2.8125 px per dp
STATUS_DP = 39              # status bar of the real phone (DESIGN_AND_PLAN 11.4)
CLOCK_DAY, CLOCK_NIGHT = "14:32", "03:12"   # the ship fixtures' "now" (CalmFixtures, ShipFixtures)


# ------------------------------------------------------------------------------------------------ inputs

def parse_dirs(s):
    out = {}
    for part in s.split(","):
        key, _, sub = part.partition("=")
        key = key.strip().lower()
        if key not in DESIGNS or not sub:
            raise SystemExit(f"--dirs: '{part}' is not DESIGN=FOLDER with DESIGN one of {', '.join(DESIGNS)}")
        out[key] = sub.strip()
    missing = [d for d in DESIGNS if d not in out]
    if missing:
        raise SystemExit(f"--dirs: no folder for {', '.join(missing)}")
    return out


def descriptions(path):
    """'Family (the lit number)' in the Design setting -> {'family': 'the lit number'}."""
    out = dict(DESCRIPTION_FALLBACK)
    if not os.path.isfile(path):
        print(f"note: {path} not found, built-in design descriptions used")
        return out
    for el in ET.parse(path).getroot().iter("string"):
        m = re.fullmatch(r"kusi_calm_home_pref_design_(\w+)", el.get("name", ""))
        if m and m.group(1) in out:
            d = re.search(r"\((.+)\)\s*$", "".join(el.itertext()))
            if d:
                out[m.group(1)] = d.group(1).strip()
    return out


def render_path(renders, dirs, design, name):
    folder = os.path.normpath(os.path.join(renders, dirs[design]))
    path = os.path.join(folder, name + ".png")
    if not os.path.isfile(path):
        same = sorted(f[:-4] for f in os.listdir(folder) if f.startswith(frame_id(name) + "_") and f.endswith(".png")) \
            if os.path.isdir(folder) else []
        hint = f"; frames with the same id: {', '.join(same)}" if same else ""
        raise SystemExit(f"{path}: render not found (design {design}, frame {name}){hint}")
    return path


# ------------------------------------------------------------------------------------------------ phone

def phone_screen(path):
    """The render on a full phone screen: status bar on top, the rest below, filled with the render's edge rows."""
    src = Image.open(path).convert("RGBA")
    if src.width != FRAME_DP[0] * DP:
        raise SystemExit(f"{path}: {src.width} px wide, expected {FRAME_DP[0] * DP} (384 dp at 2 px per dp)")
    h_dp = src.height / DP
    bottom_dp = FRAME_DP[1] - STATUS_DP - h_dp
    if bottom_dp < 0:
        raise SystemExit(f"{path}: {h_dp:.0f} dp tall, more than fits under the status bar")
    sw, sh = K.PHONE_SCREEN
    k = sw / FRAME_DP[0]                                  # 2.8125 px per dp
    app_h = int(round(h_dp * k))
    top = int(round(STATUS_DP * k))
    bottom = sh - top - app_h
    app = src.resize((sw, app_h), Image.LANCZOS)
    scr = Image.new("RGBA", (sw, sh))
    scr.paste(app.crop((0, 0, sw, 1)).resize((sw, top), Image.NEAREST), (0, 0))
    scr.paste(app, (0, top))
    scr.paste(app.crop((0, app_h - 1, sw, app_h)).resize((sw, bottom), Image.NEAREST), (0, top + app_h))
    edge = app.crop((0, 0, sw, 1)).convert("L").resize((1, 1), Image.BOX).getpixel((0, 0))
    ink = edge > 140                                      # a light palette gets dark status-bar ink
    clock = CLOCK_NIGHT if "night" in os.path.basename(path) else CLOCK_DAY
    K.status_bar(scr, ink=ink, time=clock)
    K.gesture_pill(scr, ink=ink)
    return scr


def phone(path, height):
    return K.phone(phone_screen(path), height)


def phone_size(width):
    probe = K.phone(Image.new("RGBA", K.PHONE_SCREEN), 1000)
    return width, int(round(width * probe.height / probe.width))


# ------------------------------------------------------------------------------------------------ drawing

def dot_label(img, xy, title, sub, dot):
    """Row label: a coloured dot, the title (Medium 26, TXT1) and a descriptor (Regular 22, TXT3) on one line."""
    x, y = xy
    r = 8
    ss = 4
    d = Image.new("RGBA", (2 * r * ss, 2 * r * ss), (0, 0, 0, 0))
    ImageDraw.Draw(d).ellipse((0, 0, 2 * r * ss - 1, 2 * r * ss - 1), fill=dot + (255,))
    img.alpha_composite(d.resize((2 * r, 2 * r), Image.LANCZOS), (int(x), int(y - r)))
    f_t, f_s = K.font(26, "Medium"), K.font(22)
    x += 2 * r + 14
    K.text(img, (x, y), title, f_t, K.TXT1, "lm")
    x += f_t.getlength(title) + 14
    K.text(img, (x, y), sub, f_s, K.TXT3, "lm")


def stamp(img, s):
    """A visible amber note in the bottom-left corner, on the footnote's line (for drafts; empty: nothing)."""
    if not s:
        return
    f = K.font(22, "Medium")
    pad, h = 18, 44
    w = int(f.getlength(s) + 2 * pad)
    x, y = int(K.PAD * 0.75), int(img.height - K.PAD * 0.55 - h + 10)
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).rounded_rectangle((x, y, x + w, y + h), h / 2, fill=K.HIGH + (40,),
                                            outline=K.HIGH + (255,), width=2)
    img.alpha_composite(layer)
    K.text(img, (x + pad, y + h / 2), s, f, K.HIGH, "lm")


# ------------------------------------------------------------------------------------------------ images

def designs_image(a, dirs, desc, out):
    """Four columns (Family, Halo, Glass, Orbit), two rows: lit on top, unlit below."""
    rows = [(name, caption_of(ROW, name, "ROW")) for name in (a.lit, a.unlit)]
    W = K.W_FULL
    pw, ph = phone_size(300)
    pitch = (W - 2 * K.PAD - pw) / 3
    cap_w = max(K.font(30, "Medium").getlength(d.title()) for d in DESIGNS)
    cap_w = max(cap_w, max(K.font(22).getlength(desc[d]) for d in DESIGNS))
    if cap_w > pitch - 24:
        raise SystemExit(f"designs: a caption is {cap_w:.0f} px wide for a {pitch:.0f} px pitch")
    head = K.PAD + 4                  # design names
    label1 = head + 42 + 26 + 44      # row label of the lit row
    row1 = label1 + 30
    label2 = row1 + ph + 58
    row2 = label2 + 30
    H = row2 + ph + 72
    img = K.stage(W, H)
    for i, d in enumerate(DESIGNS):
        cx = K.PAD + pw / 2 + i * pitch
        K.caption(img, cx, head, d.title(), desc[d])
        for name, top in ((a.lit, row1), (a.unlit, row2)):
            K.place(img, phone(render_path(a.renders, dirs, d, name), ph), (cx - pw / 2, top))
    for (name, (title, sub)), y in zip(rows, (label1, label2)):
        dot_label(img, (K.PAD, y), title, sub, K.IN_RANGE if title == "Lit" else K.MUTED)
    stamp(img, a.stamp)
    K.footnote(img, K.FOOT_CODE)
    K.save_webp(img, os.path.join(out, "calm-home-designs.webp"))


def safety_image(a, dirs, out):
    """One row of phones, each a state that is never hidden, captioned with what the pump does now. Frames from more
    than one design get the design's name above the phone."""
    items = []
    for part in [p.strip() for p in a.safety.split(",") if p.strip()]:
        design, _, name = part.rpartition(":")
        design = (design or "family").lower()
        if design not in DESIGNS:
            raise SystemExit(f"--safety: '{part}': unknown design '{design}'")
        items.append((design, name, caption_of(SAFETY, name, "SAFETY")))
    if not 2 <= len(items) <= 5:
        raise SystemExit("--safety: 2 to 5 frames")
    W, H = K.W_FULL, 1000
    n = len(items)
    pw = (W - 2 * K.PAD - (n - 1) * K.GAP) / n
    pitch = pw + K.GAP
    f_t, f_s = K.font(30, "Medium"), K.font(22)
    for d, name, (t, s) in items:
        if max(f_t.getlength(t), f_s.getlength(s)) > pitch - 24:
            raise SystemExit(f"safety: the caption of {name} is too wide for a {pitch:.0f} px pitch")
    named = len({d for d, _, _ in items}) > 1           # mixed designs: each phone says which one it is
    head = 26 + 18 if named else 0
    _, ph = phone_size(int(pw))
    block = head + ph + 16 + 42 + 26
    top = int((H - 24 - block) / 2)
    img = K.stage(W, H)
    cx0 = W / 2 - pitch * (n - 1) / 2
    for i, (d, name, (t, s)) in enumerate(items):
        cx = cx0 + i * pitch
        if named:
            K.label(img, (cx, top), d.title(), "ma")
        dev = phone(render_path(a.renders, dirs, d, name), ph)
        K.place(img, dev, (cx - dev.width / 2, top + head))
        K.caption(img, cx, top + head + ph + 16, t, s)
    stamp(img, a.stamp)
    K.footnote(img, K.FOOT_CODE)
    K.save_webp(img, os.path.join(out, "calm-home-safety.webp"))


# ------------------------------------------------------------------------------------------------ main

def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("renders", nargs="?", default=RENDERS_DEFAULT)
    ap.add_argument("out", nargs="?", default=OUT_DEFAULT)
    ap.add_argument("--only", default="", help="designs,safety")
    ap.add_argument("--lit", default="S1_in_range")
    ap.add_argument("--unlit", default="S19_carbs_needed")
    ap.add_argument("--safety", default=SAFETY_DEFAULT)
    ap.add_argument("--dirs", default=DIRS_DEFAULT)
    ap.add_argument("--strings", default=STRINGS_DEFAULT)
    ap.add_argument("--stamp", default="")
    a = ap.parse_args()
    dirs = parse_dirs(a.dirs)
    os.makedirs(a.out, exist_ok=True)
    jobs = {"designs": lambda: designs_image(a, dirs, descriptions(a.strings), a.out),
            "safety": lambda: safety_image(a, dirs, a.out)}
    only = [x.strip().lower() for x in a.only.split(",") if x.strip()] or list(jobs)
    for key in only:
        if key not in jobs:
            raise SystemExit(f"--only: unknown image '{key}' ({', '.join(jobs)})")
        jobs[key]()


if __name__ == "__main__":
    main()
