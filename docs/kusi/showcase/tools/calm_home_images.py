"""Calm home images of the README: phone-screenshot style, from the renders of its real screens.

    python3 -I docs/kusi/showcase/tools/calm_home_images.py [RENDERS] [OUT] [options]

RENDERS  the output folder of CalmRedesignRenderTest (default: docs/kusi/calm-home/renders/redesign). Family's frames
         sit at its top, Halo's in A/, Glass's in B/ and Orbit's in C/, the test's own layout.
OUT      default docs/kusi/img. Writes, all four by default:
           calm-home-designs.webp  the top of the Calm home section: its four designs, lit, named
           calm-home-lit.webp      the light rule and the "Carbs needed" OK: lit, then AAPS asks for carbs, OK, more
           calm-home-safety.webp   states that are never hidden, with what the pump does now
           calm-home-variants.webp night, light, and German at font size 1.3 on the smallest frame

Options
  --only designs,lit,safety,variants  build only these images
  --designs NAME             the frame of calm-home-designs, shown in every design (default S1_in_range)
  --lit LIST                 the frames of calm-home-lit (default halo:S1_in_range,halo:S19_carbs_needed,
                             halo:S19b_carbs_ok,halo:S19c_carbs_ok_more)
  --safety LIST              the frames of calm-home-safety (default halo:S4_urgent_low_night,orbit:S5_no_glucose,
                             glass:S6_pod_fault,S8_tt_loop_not_running)
  --variants LIST            the frames of calm-home-variants (default glass:S1n_in_range_night,
                             glass:S1l_in_range_light,orbit:S1_de_f130_745,S10_de_f130_745)
  --dirs LIST                design folders inside RENDERS (default family=.,halo=A,glass=B,orbit=C)
  --strings FILE             the app's strings_calm_home.xml; the designs' one-line descriptions come from the
                             "Design" setting there (default kusi/calmhome/src/main/res/values/strings_calm_home.xml)
  --stamp TEXT               a visible note in the bottom-left corner, e.g. "Provisional: build 1607 renders"

A LIST is comma-separated, each item NAME or DESIGN:NAME (no design: Family). NAME is a file name in a design folder
without ".png". Captions are keyed by the start of the name (LIT, SAFETY and VARIANTS below; the longest key that
is the name or starts it followed by "_" wins), so "S19" captions S19_carbs_needed and "S19_de" S19_de_f130_745. A
frame without a caption stops the script: add one. The captions repeat a few of the render's own words and values;
read them again when the render fixtures change.

The renders are the app's real Compose screens (Robolectric, synthetic fixtures), 384 dp wide at 2 px per dp and
776 dp (gesture navigation) or 745 dp (three-button navigation) tall: the content area between the system bars. Each
one is put on a 1080 x 2340 px phone screen (384 x 832 dp at 2.8125), like a phone screenshot: a 39 dp status bar
on top (a generic clock, signal, wi-fi and battery: no names, no apps, no carrier), below the app the gesture pill or
the three navigation buttons, both bars filled with the render's own edge rows; then framed with the shared style
(kstyle.py). Nothing is drawn over the app's pixels. Pillow only, no absolute paths.

The README hero (hero.webp) is z_hero.py's: Calm home there is a render at the widget's and the watch's moment.

Re-run on new renders (all four images):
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
DESCRIPTION_FALLBACK = {"family": "the lit number", "halo": "the watch ring", "glass": "two frosted glasses",
                        "orbit": "a ring with satellites, like the watch"}

DESIGNS_DEFAULT = "S1_in_range"
LIT_DEFAULT = "halo:S1_in_range,halo:S19_carbs_needed,halo:S19b_carbs_ok,halo:S19c_carbs_ok_more"
SAFETY_DEFAULT = "halo:S4_urgent_low_night,orbit:S5_no_glucose,glass:S6_pod_fault,S8_tt_loop_not_running"
VARIANTS_DEFAULT = "glass:S1n_in_range_night,glass:S1l_in_range_light,orbit:S1_de_f130_745,S10_de_f130_745"

# calm-home-lit: title, descriptor, lit (the number glows) and the word on the arrow from the frame before it
# (None: no arrow; frames of the other group get a divider instead). Lit and unlit frames are grouped under a header.
LIT = {
    "S1": ("All is well", "fresh, in range, loop on time", True, None),
    "S1a": ("8 minutes old", "no longer fresh", False, None),
    "S2": ("Above range", "the HIGH pill", False, None),
    "S19": ("AAPS asks for carbs", "the row offers\nCarbs eaten and OK", False, None),
    "S19b": ("After OK", "the row hides for up to 30 min,\nthe light stays out", False, "OK"),
    "S19c": ("AAPS asks for more", "5 g or more above the OK:\nthe row is back", False, "later"),
    "S19d": ("Low", "the LOW row has its own OK", False, None),
}
LIT_GROUPS = {True: ("Lit", "the number glows", K.IN_RANGE), False: ("Unlit", "no glow, nothing hidden", K.MUTED)}

# calm-home-safety: title and what the pump does now (or what the screen locks), in the render's own words
SAFETY = {
    "S3": ("Low, carbs needed", "Insulin not locked, a tap warns"),
    "S4": ("Urgent low at night", "Insulin not locked, a tap warns"),
    "S5": ("No glucose for 20 min", "Temp basal 0,60 U/h until 14:42"),
    "S6": ("Pod fault", "Insulin stopped"),
    "S7": ("Bolus running", "Stop in one tap"),
    "S8": ("Loop not running", "Temp basal 1,40 U/h until 14:46"),
    "S11": ("Readings look frozen", "Fingerstick first"),
    "S12": ("Pod not reached", "Temp basal 1,40 U/h until 14:46"),
    "S13": ("Loop paused by you", "Normal basal continues"),
    "S18": ("No glucose for 45 min", "Never the old value"),
}

# calm-home-variants: title and descriptor ("\n" breaks the descriptor's line, as in LIT)
VARIANTS = {
    "S1n": ("Night", "22:00 to 07:00:\nblack field, dimmer ink"),
    "S19n": ("Night", "AAPS asks for carbs"),
    "S1l": ("Light", "when AAPS uses its light theme"),
    "S1_de": ("German, font 1.3", "the smallest frame:\n745 dp, three buttons"),
    "S7_de": ("German, font 1.3", "a running bolus\nwith Stopp"),
    "S19_de": ("German, font 1.3", "Carbs needed: KH nötig,\nwith OK and KH gegessen"),
    "S10_de": ("German, font 1.3", "a pod fault, the tightest\nframe: nothing cut"),
}

DP = 2                      # render pixels per dp
FRAME_DP = (384, 832)       # the phone: PHONE_SCREEN at 2.8125 px per dp
STATUS_DP = 39              # status bar of the target phone (DESIGN_AND_PLAN 11.4)
NAV_BUTTONS_DP = 40         # a bottom bar at least this tall gets the three navigation buttons, else the pill
CLOCK_DAY, CLOCK_NIGHT = "14:32", "03:12"   # the ship fixtures' "now" (CalmFixtures, ShipFixtures)
QUALITIES = (82, 78, 74, 70)                # WebP quality, the first that fits 400 KB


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


def parse_frames(s, option):
    """'halo:S4_x,S8_y' -> [('halo', 'S4_x'), ('family', 'S8_y')]"""
    items = []
    for part in [p.strip() for p in s.split(",") if p.strip()]:
        design, _, name = part.rpartition(":")
        design = (design or "family").lower()
        if design not in DESIGNS:
            raise SystemExit(f"{option}: '{part}': unknown design '{design}'")
        items.append((design, name))
    return items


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


def frame_id(name):
    return name.split("_", 1)[0]


def caption_of(table, name, table_name):
    """The entry whose key is the name or starts it followed by '_'; the longest such key wins."""
    keys = [k for k in table if name == k or name.startswith(k + "_")]
    if not keys:
        raise SystemExit(f"{name}: no caption, add one to {table_name} in {os.path.basename(__file__)}")
    return table[max(keys, key=len)]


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

def phone_screen(path, clock=None):
    """The render as a phone screenshot: status bar on top, gesture pill or navigation buttons below, both bars
    filled with the render's own edge rows. The status bar's clock is `clock`, by default the fixtures' time."""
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

    def light(row):                                       # a light palette gets dark bar ink
        return row.convert("L").resize((1, 1), Image.BOX).getpixel((0, 0)) > 140

    clock = clock or (CLOCK_NIGHT if "night" in os.path.basename(path) else CLOCK_DAY)
    K.status_bar(scr, ink=light(app.crop((0, 0, sw, 1))), time=clock)
    ink_bottom = light(app.crop((0, app_h - 1, sw, app_h)))
    if bottom_dp >= NAV_BUTTONS_DP:
        K.nav_buttons(scr, bottom, ink=ink_bottom)
    else:
        K.gesture_pill(scr, ink=ink_bottom)
    return scr


def phone(path, height, clock=None):
    return K.phone(phone_screen(path, clock), height)


def phone_size(width):
    probe = K.phone(Image.new("RGBA", K.PHONE_SCREEN), 1000)
    return width, int(round(width * probe.height / probe.width))


# ------------------------------------------------------------------------------------------------ drawing

# caption type: title font, descriptor font, descriptor line pitch; the title's baseline-to-descriptor step is 1.4 x
# its size. The designs image's captions are larger: on a phone the README shows it about 360 px wide.
CAPTION = ((30, "Medium"), (22, "Regular"), 30)
CAPTION_LARGE = ((38, "Medium"), (28, "Regular"), 36)


def wrap(s, f, maxw):
    lines, cur = [], ""
    for word in s.split(" "):
        t = f"{cur} {word}".strip()
        if cur and f.getlength(t) > maxw:
            lines.append(cur)
            cur = word
        else:
            cur = t
    return lines + ([cur] if cur else [])


def caption_lines(title, sub, maxw, what, t=CAPTION):
    f_t, f_s = K.font(*t[0]), K.font(*t[1])
    lines = [x for part in (sub.split("\n") if sub else []) for x in wrap(part, f_s, maxw)]
    widest = max([f_t.getlength(title)] + [f_s.getlength(x) for x in lines])
    if widest > maxw or len(lines) > 2:
        raise SystemExit(f"{what}: the caption '{title} / {sub}' does not fit {maxw:.0f} px in two lines")
    return lines


def comma_break(sub, f, maxw):
    """A description too wide for one line breaks after its first comma (Orbit's "a ring with satellites, like the
    watch"), so no single word is left on the second line; one that fits, or has no comma, is unchanged."""
    if not sub or f.getlength(sub) <= maxw or ", " not in sub:
        return sub
    head, tail = sub.split(", ", 1)
    return head + ",\n" + tail


def caption(img, cx, y, title, lines, t=CAPTION):
    """Title (Medium, TXT1) and up to two descriptor lines (Regular, TXT3), centred on cx."""
    K.text(img, (cx, y), title, K.font(*t[0]), K.TXT1, "ma")
    for i, line in enumerate(lines):
        K.text(img, (cx, y + title_step(t) + i * t[2]), line, K.font(*t[1]), K.TXT3, "ma")


def title_step(t):
    return int(round(t[0][0] * 1.4))


def caption_height(n_lines, t=CAPTION):
    return title_step(t) + max(1, n_lines) * t[2] - 4


def dot_label(img, xy, title, sub, dot):
    """Group label: a coloured dot, the title (Medium 26, TXT1) and a descriptor (Regular 22, TXT3) on one line."""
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
    return x + f_s.getlength(sub)


def arrow(img, x0, x1, y, word):
    """A step arrow from x0 to x1 at y, the word (Medium 22, TXT2) above it."""
    ss = 4
    w, h = int(x1 - x0) + 8, 40
    layer = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    c = K.TXT2 + (255,)
    cy, lw, head = h / 2 * ss, 3 * ss, 9 * ss
    d.line((4 * ss, cy, (w - 6) * ss, cy), fill=c, width=lw)
    d.line(((w - 6) * ss - head, cy - head, (w - 6) * ss, cy), fill=c, width=lw)
    d.line(((w - 6) * ss - head, cy + head, (w - 6) * ss, cy), fill=c, width=lw)
    img.alpha_composite(layer.resize((w, h), Image.LANCZOS), (int(x0) - 4, int(y - h / 2)))
    if word:
        K.text(img, ((x0 + x1) / 2, y - 18), word, K.font(22, "Medium"), K.TXT2, "ms")


def divider(img, x, y0, y1):
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).line((x, y0, x, y1), fill=(255, 255, 255, 34), width=2)
    img.alpha_composite(layer)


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


def finish(img, a, out, name):
    stamp(img, a.stamp)
    K.footnote(img, K.FOOT_CODE)
    K.save_webp(img, os.path.join(out, name), qualities=QUALITIES)


def place_phone(img, path, cx, top, ph):
    dev = phone(path, ph)
    K.place(img, dev, (cx - dev.width / 2, top))
    return dev


# ------------------------------------------------------------------------------------------------ images

def designs_image(a, dirs, desc, out):
    """The four designs side by side at the same moment, each named with its line from the Design setting."""
    W = K.W_FULL
    pw, ph = phone_size(338)
    pitch = (W - 2 * K.PAD - pw) / 3
    maxw = pitch - 24
    lines = {d: caption_lines(d.title(), comma_break(desc[d], K.font(*CAPTION_LARGE[1]), maxw), maxw, "designs",
                              CAPTION_LARGE) for d in DESIGNS}
    top = 56
    cap_y = top + ph + 26
    H = cap_y + caption_height(max(len(x) for x in lines.values()), CAPTION_LARGE) + 72
    img = K.stage(W, H)
    for i, d in enumerate(DESIGNS):
        cx = K.PAD + pw / 2 + i * pitch
        place_phone(img, render_path(a.renders, dirs, d, a.designs), cx, top, ph)
        caption(img, cx, cap_y, d.title(), lines[d], CAPTION_LARGE)
    finish(img, a, out, "calm-home-designs.webp")


def lit_image(a, dirs, out):
    """Frames of one moment after another, grouped under Lit and Unlit; an arrow (with its word) between steps of a
    group, a divider between the groups."""
    items = [(d, n, caption_of(LIT, n, "LIT")) for d, n in parse_frames(a.lit, "--lit")]
    if not 2 <= len(items) <= 5:
        raise SystemExit("--lit: 2 to 5 frames")
    W, n, gap = K.W_FULL, len(items), 76
    pw = (W - 2 * K.PAD - (n - 1) * gap) / n
    pitch = pw + gap
    _, ph = phone_size(int(pw))
    maxw = pitch - 20
    caps = [caption_lines(t, s, maxw, n_) for _, n_, (t, s, _, _) in items]
    head_y = K.PAD + 6
    top = head_y + 40
    cap_y = top + ph + 24
    H = cap_y + caption_height(max(len(c) for c in caps)) + 84
    img = K.stage(W, H)
    x0 = K.PAD
    for i, (d, name, (t, _, lit, word)) in enumerate(items):
        left = x0 + i * pitch
        cx = left + pw / 2
        place_phone(img, render_path(a.renders, dirs, d, name), cx, top, ph)
        caption(img, cx, cap_y, t, caps[i])
        if i == 0 or items[i - 1][2][2] != lit:              # a new group: its header, and a divider before it
            g_title, g_sub, g_dot = LIT_GROUPS[lit]
            dot_label(img, (left + 6, head_y), g_title, g_sub, g_dot)
            if i:
                divider(img, left - gap / 2, head_y - 16, cap_y + caption_height(2))
        elif word is not None:
            arrow(img, left - gap + 14, left - 14, top + ph * 0.5, word)
    finish(img, a, out, "calm-home-lit.webp")


def row_image(a, dirs, spec, option, table, table_name, out_name):
    """One row of phones, each captioned; frames from more than one design get the design's name above the phone."""
    items = [(d, n, caption_of(table, n, table_name)) for d, n in parse_frames(spec, option)]
    if not 2 <= len(items) <= 5:
        raise SystemExit(f"{option}: 2 to 5 frames")
    W, n = K.W_FULL, len(items)
    pw = (W - 2 * K.PAD - (n - 1) * K.GAP) / n
    pitch = pw + K.GAP
    maxw = pitch - 24
    caps = [caption_lines(t, s, maxw, name) for _, name, (t, s) in items]
    named = len({d for d, _, _ in items}) > 1           # mixed designs: each phone says which one it is
    head = 26 + 18 if named else 0
    _, ph = phone_size(int(pw))
    top = K.PAD
    cap_y = top + head + ph + 22
    H = cap_y + caption_height(max(len(c) for c in caps)) + 84
    img = K.stage(W, H)
    cx0 = W / 2 - pitch * (n - 1) / 2
    for i, (d, name, (t, _)) in enumerate(items):
        cx = cx0 + i * pitch
        if named:
            K.label(img, (cx, top), d.title(), "ma")
        place_phone(img, render_path(a.renders, dirs, d, name), cx, top + head, ph)
        caption(img, cx, cap_y, t, caps[i])
    finish(img, a, a.out, out_name)


# ------------------------------------------------------------------------------------------------ main

def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("renders", nargs="?", default=RENDERS_DEFAULT)
    ap.add_argument("out", nargs="?", default=OUT_DEFAULT)
    ap.add_argument("--only", default="", help="designs,lit,safety,variants")
    ap.add_argument("--designs", default=DESIGNS_DEFAULT)
    ap.add_argument("--lit", default=LIT_DEFAULT)
    ap.add_argument("--safety", default=SAFETY_DEFAULT)
    ap.add_argument("--variants", default=VARIANTS_DEFAULT)
    ap.add_argument("--dirs", default=DIRS_DEFAULT)
    ap.add_argument("--strings", default=STRINGS_DEFAULT)
    ap.add_argument("--stamp", default="")
    a = ap.parse_args(argv)
    dirs = parse_dirs(a.dirs)
    os.makedirs(a.out, exist_ok=True)
    jobs = {
        "designs": lambda: designs_image(a, dirs, descriptions(a.strings), a.out),
        "lit": lambda: lit_image(a, dirs, a.out),
        "safety": lambda: row_image(a, dirs, a.safety, "--safety", SAFETY, "SAFETY", "calm-home-safety.webp"),
        "variants": lambda: row_image(a, dirs, a.variants, "--variants", VARIANTS, "VARIANTS",
                                      "calm-home-variants.webp"),
    }
    only = [x.strip().lower() for x in a.only.split(",") if x.strip()] or list(jobs)
    for key in only:
        if key not in jobs:
            raise SystemExit(f"--only: unknown image '{key}' ({', '.join(jobs)})")
    for key in only:
        jobs[key]()


if __name__ == "__main__":
    main()
