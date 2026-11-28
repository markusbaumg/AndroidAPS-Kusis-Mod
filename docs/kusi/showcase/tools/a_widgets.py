"""Batch A of the README showcase: home widget and lock-screen widget (see docs/kusi/showcase/README.md).

    python3 -I docs/kusi/showcase/tools/a_widgets.py <rawdir> <outdir> [A1 A2 ...]

<rawdir> holds the renders of ShowcaseRenderTest (KUSI_SHOWCASE_OUT) and the v1 re-render (v1_4x2_de.png);
<outdir> is docs/kusi/img. Every widget pixel comes from those renders (the real widget code, synthetic data); this
script only adds the stage, wallpapers, device frames, captions and callouts, with the shared style of kstyle.py.
Also writes the raw hero screens hero_home_screen_en.png and hero_lock_screen_en.png into <rawdir>.
"""
import json
import os
import sys

sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kstyle as K  # noqa: E402
from PIL import Image, ImageChops, ImageDraw  # noqa: E402

RAW, OUT = sys.argv[1], sys.argv[2]
ONLY = set(sys.argv[3:])
FOOT = K.FOOT_CODE
W = K.W_FULL
SCREEN_W, SCREEN_H = K.PHONE_SCREEN
FRAME_RED = (255, 69, 58)


# ------------------------------------------------------------------------------------------------ inputs

def raw(name):
    return Image.open(os.path.join(RAW, name)).convert("RGBA")


def manifest(name):
    with open(os.path.join(RAW, name)) as fh:
        return json.load(fh)


def scaled(img, w=None, h=None, s=None):
    if s is None:
        s = (w / img.width) if w else (h / img.height)
    return img.resize((max(1, round(img.width * s)), max(1, round(img.height * s))), Image.LANCZOS)


def tw(s, f):
    return f.getlength(s)


# ------------------------------------------------------------------------------------------------ building blocks

HOME_CY = round(SCREEN_H * 0.11 + 543 / 2)    # centre of the home widget on the phone screen (y, screen px)
LOCK_Y = 690                                  # top of the lock widget slot on the lock screen
LOCK_CY = LOCK_Y + 139                        # centre of a 192 x 99 dp slot there
_WALL = {}


def wall(kind):
    """The phone wallpaper (1080 x 2340), the one every tile is cut from."""
    if kind not in _WALL:
        _WALL[kind] = K.wallpaper(SCREEN_W, SCREEN_H, kind)
    return _WALL[kind]


def wall_crop(w, h, kind, cy):
    """A w:h crop of the phone wallpaper around screen row cy, scaled to w x h: the background the widget sits on."""
    bw, bh = SCREEN_W, round(SCREEN_W * h / w)
    if bh > SCREEN_H:
        bh, bw = SCREEN_H, round(SCREEN_H * w / h)
    x0 = (SCREEN_W - bw) // 2
    y0 = min(max(0, round(cy - bh / 2)), SCREEN_H - bh)
    return wall(kind).crop((x0, y0, x0 + bw, y0 + bh)).resize((w, h), Image.LANCZOS)


def overlay(img, draw_fn):
    """Draws translucent marks on their own layer and blends it in (drawing RGBA straight onto the stage would
    replace its alpha and punch holes into the card on GitHub's white page)."""
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    draw_fn(ImageDraw.Draw(layer))
    img.alpha_composite(layer)


def tile(w, h, kind="dusk", radius=K.TILE_RADIUS, cy=HOME_CY):
    """A wallpaper crop as a rounded tile with a hairline."""
    t = wall_crop(w, h, kind, cy)
    overlay(t, lambda d: d.rounded_rectangle((0, 0, w - 1, h - 1), radius,
                                             outline=(255, 255, 255, 30) if kind == "dusk" else (255, 255, 255, 110), width=2))
    return K.round_corners(t, radius)


def ink_box(img, threshold=120):
    """Bounding box of what is really drawn (text, pill, arrow), without the soft scrim and shadows."""
    return img.getchannel("A").point(lambda v: 255 if v > threshold else 0).getbbox()


def on_tile(widget, w, h, kind="dusk", cy=HOME_CY, centre_ink=False):
    t = tile(w, h, kind, cy=cy)
    if centre_ink:
        x0, y0, x1, y1 = ink_box(widget)
        x, y = round(w / 2 - (x0 + x1) / 2), round(h / 2 - (y0 + y1) / 2)
    else:
        x, y = (w - widget.width) // 2, (h - widget.height) // 2
    t.alpha_composite(widget, (x, y))
    return K.round_corners(t, K.TILE_RADIUS)


def save(img, name, **kw):
    """kstyle.save_webp, after checking that the card is opaque everywhere inside its rounded corners."""
    inner = img.getchannel("A").crop((40, 40, img.width - 40, img.height - 40))
    if inner.getextrema()[0] < 255:
        raise SystemExit(f"{name}: translucent pixels inside the stage")
    K.save_webp(img, os.path.join(OUT, name), **kw)


def caption2(img, cx, y, title, sub=None, size=(24, 20)):
    """Smaller two-line caption for tiles (Medium 24 TXT1 + Regular 20 TXT3), centred on cx."""
    K.text(img, (cx, y), title, K.font(size[0], "Medium"), K.TXT1, "ma")
    if sub:
        K.text(img, (cx, y + size[0] + 10), sub, K.font(size[1]), K.TXT3, "ma")


def dot(img, xy, n, r=17):
    """Numbered callout dot (ACCENT), white number."""
    x, y = xy
    ss = 4
    big = Image.new("RGBA", ((2 * r + 8) * ss, (2 * r + 8) * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    c = (r + 4) * ss
    d.ellipse((c - (r + 3) * ss, c - (r + 3) * ss, c + (r + 3) * ss, c + (r + 3) * ss), fill=(13, 18, 34, 200))
    d.ellipse((c - r * ss, c - r * ss, c + r * ss, c + r * ss), fill=K.ACCENT + (255,))
    small = big.resize((2 * r + 8, 2 * r + 8), Image.LANCZOS)
    img.alpha_composite(small, (round(x - r - 4), round(y - r - 4)))
    K.text(img, (x, y + 1), str(n), K.font(20, "Medium"), (255, 255, 255), "mm")


def hairline(img, pts, fill=(196, 184, 255, 200), width=2):
    overlay(img, lambda d: d.line(pts, fill=fill, width=width, joint="curve"))


def dashed_rect(img, box, fill, width=2, dash=8, gap=6):
    overlay(img, lambda d: _dashes(d, box, fill, width, dash, gap))


def _dashes(d, box, fill, width, dash, gap):
    x0, y0, x1, y1 = box

    def seg(a, b, horizontal, fixed):
        p = a
        while p < b:
            q = min(p + dash, b)
            if horizontal:
                d.line((p, fixed, q, fixed), fill=fill, width=width)
            else:
                d.line((fixed, p, fixed, q), fill=fill, width=width)
            p = q + gap
    seg(x0, x1, True, y0)
    seg(x0, x1, True, y1)
    seg(y0, y1, False, x0)
    seg(y0, y1, False, x1)


def check_badge(img, cx, cy, r=11):
    """Small mint check on a dark disc: 'checked, 0 findings'."""
    ss = 4
    big = Image.new("RGBA", ((2 * r + 6) * ss, (2 * r + 6) * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    c = (r + 3) * ss
    d.ellipse((c - (r + 2) * ss, c - (r + 2) * ss, c + (r + 2) * ss, c + (r + 2) * ss), fill=(13, 18, 34, 220))
    d.ellipse((c - r * ss, c - r * ss, c + r * ss, c + r * ss), fill=K.IN_RANGE + (255,))
    w = max(2, round(r * 0.28)) * ss
    d.line((c - r * 0.45 * ss, c + r * 0.02 * ss, c - r * 0.1 * ss, c + r * 0.38 * ss, c + r * 0.5 * ss, c - r * 0.35 * ss),
           fill=(13, 18, 34, 255), width=w, joint="curve")
    img.alpha_composite(big.resize((2 * r + 6, 2 * r + 6), Image.LANCZOS), (round(cx - r - 3), round(cy - r - 3)))


# ------------------------------------------------------------------------------------------------ screens

def dock(screen, ink):
    """A quiet dock: four translucent squircles, no logos."""
    layer = Image.new("RGBA", screen.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    size, gap = 168, 62
    x0 = (SCREEN_W - (4 * size + 3 * gap)) // 2
    y = SCREEN_H - 150 - size
    for i in range(4):
        x = x0 + i * (size + gap)
        if ink:
            d.rounded_rectangle((x, y, x + size, y + size), 52, fill=(255, 255, 255, 120), outline=(27, 34, 48, 28), width=2)
        else:
            d.rounded_rectangle((x, y, x + size, y + size), 52, fill=(255, 255, 255, 34), outline=(255, 255, 255, 56), width=2)
    screen.alpha_composite(layer)


def home_screen(widget, kind):
    ink = kind == "paper"
    scr = K.wallpaper(SCREEN_W, SCREEN_H, kind)
    scr.alpha_composite(widget, ((SCREEN_W - widget.width) // 2, round(SCREEN_H * 0.11)))
    dock(scr, ink)
    K.status_bar(scr, ink=ink)
    K.gesture_pill(scr, ink=ink)
    return scr


def lock_glyph(screen, cx, cy, c):
    def draw(d):
        d.arc((cx - 17, cy - 40, cx + 17, cy - 4), 180, 360, fill=c, width=6)
        d.line((cx - 17, cy - 22, cx - 17, cy - 4), fill=c, width=6)
        d.line((cx + 17, cy - 22, cx + 17, cy - 4), fill=c, width=6)
        d.rounded_rectangle((cx - 27, cy - 8, cx + 27, cy + 32), 8, fill=c)
    overlay(screen, draw)


def lock_screen(widget, kind, lang):
    """Lock screen: lock glyph, clock 14:27 (Roboto Light), date line, the widget centred under the clock, two shortcuts."""
    ink = kind == "paper"
    scr = K.wallpaper(SCREEN_W, SCREEN_H, kind)
    K.status_bar(scr, ink=ink)
    c = (27, 34, 48, 235) if ink else (255, 255, 255, 240)
    lock_glyph(scr, SCREEN_W // 2, 210, c)
    K.text(scr, (SCREEN_W // 2, 300), K.SHOW_TIME, K.font(236, "Light"), c, "ma")
    K.text(scr, (SCREEN_W // 2, 592), K.SHOW_DATE[lang], K.font(46), c, "ma")
    x0, _, x1, _ = ink_box(widget)        # the content sits at the end of its slot: centre what is drawn
    scr.alpha_composite(widget, (round(SCREEN_W / 2 - (x0 + x1) / 2), LOCK_Y))
    layer = Image.new("RGBA", scr.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    for cx in (150, SCREEN_W - 150):
        cy = SCREEN_H - 230
        d.ellipse((cx - 72, cy - 72, cx + 72, cy + 72), fill=(255, 255, 255, 120) if ink else (255, 255, 255, 36))
        d.ellipse((cx - 14, cy - 14, cx + 14, cy + 14), outline=c, width=5)
    scr.alpha_composite(layer)
    K.gesture_pill(scr, ink=ink)
    return scr


def phone_at(canvas, screen, x, y, height):
    dev = K.phone(screen, height)
    K.place(canvas, dev, (x, y))
    return dev


# ------------------------------------------------------------------------------------------------ A1 home widget hero

def a1():
    H = 1000
    img = K.stage(W, H)
    left = home_screen(raw("home_en_S1_406x207_dusk.png"), "dusk")
    left.save(os.path.join(RAW, "hero_home_screen_en.png"))
    right = home_screen(raw("home_de_S2_406x207_paper.png"), "paper")
    ph = 810
    y = (H - ph) // 2 - 6
    d1 = phone_at(img, left, K.PAD + 4, y, ph)
    x2 = K.PAD + 4 + d1.width + K.GAP
    d2 = phone_at(img, right, x2, y, ph)
    # right third: the S1 widget enlarged on the same wallpaper
    x3 = x2 + d2.width + K.GAP + 8
    tw_ = W - K.PAD - x3
    wid = scaled(raw("home_en_S1_406x207_dusk_560.png"), w=tw_ - 2 * 28)
    t = on_tile(wid, tw_, wid.height + 2 * 44)
    ty = (H - t.height - 96) // 2
    K.place(img, t, (x3, ty))
    K.caption(img, x3 + tw_ / 2, ty + t.height + 16, "5 × 2", "the text follows the phone's language")
    K.footnote(img, FOOT)
    save(img, "home-widget-hero.webp")


# ------------------------------------------------------------------------------------------------ A2 anatomy

ANATOMY = [
    # n, view ids (union of their bounds), side, label, descriptor
    (1, ["profile", "target_icon", "target"], "top", "Profile · target", "a temp target turns blue"),
    (2, ["isf"], "top", "ISF of the last loop run", "× AutoISF factor"),
    (3, ["basal"], "top", "Basal chip", "only when it differs"),
    (4, ["bg", "arrow", "age"], "left", "Glucose, arrow, age", None),
    (5, ["tir1_label", "tir1", "tir2", "tir3"], "right", "Time in range", "24 h · 7 d · 30 d"),
    (6, ["iob", "cob", "tdd"], "bottom", "IOB · carbs · insulin 24 h", None),
    (7, ["mean_row", "a1c_row"], "right", "Mean · HbA1c", "estimate, 14 days"),
    (8, ["carbs"], "bottom", "Calculator", "opens the bolus wizard"),
]


def a2():
    H = 1000
    img = K.stage(W, H)
    name = "home_en_S1tbr_406x207_dusk_560.png"
    info = manifest("manifest_home_anatomy.json")[name]["bounds"]
    wid = raw(name)
    s = 930 / wid.width
    ws = scaled(wid, s=s)
    m = 40
    tw_, th_ = ws.width + 2 * m, ws.height + 2 * m
    tx, ty = (W - tw_) // 2, 196
    K.place(img, on_tile(ws, tw_, th_), (tx, ty))
    ox, oy = tx + m, ty + m

    def box(ids):
        rs = [info[i]["rect"] for i in ids if i in info]
        x0, y0 = min(r[0] for r in rs), min(r[1] for r in rs)
        x1, y1 = max(r[2] for r in rs), max(r[3] for r in rs)
        return ox + x0 * s, oy + y0 * s, ox + x1 * s, oy + y1 * s

    f_label, f_sub = K.font(22, "Medium"), K.font(20)
    top_y, bottom_y = 70, ty + th_ + 56
    for n, ids, side, label, sub in ANATOMY:
        x0, y0, x1, y1 = box(ids)
        if side == "top":
            ax = (x0 + x1) / 2 if n != 1 else x0 + 30
            hairline(img, [(ax, y0 - 4), (ax, top_y + 78)])
            dot(img, (ax, top_y + 74), n)
            K.text(img, (ax, top_y), label, f_label, K.TXT2, "ma")
            if sub:
                K.text(img, (ax, top_y + 30), sub, f_sub, K.TXT3, "ma")
        elif side == "bottom":
            ax = (x0 + x1) / 2
            hairline(img, [(ax, y1 + 4), (ax, bottom_y - 26)])
            dot(img, (ax, bottom_y - 26), n)
            K.text(img, (ax, bottom_y + 6), label, f_label, K.TXT2, "ma")
            if sub:
                K.text(img, (ax, bottom_y + 36), sub, f_sub, K.TXT3, "ma")
        elif side == "left":
            ay = (y0 + y1) / 2
            lx = tx - 34
            hairline(img, [(x0 - 6, ay), (lx, ay)])
            dot(img, (lx, ay), n)
            K.text(img, (lx - 30, ay - 14), label, f_label, K.TXT2, "ra")
            if sub:
                K.text(img, (lx - 30, ay + 16), sub, f_sub, K.TXT3, "ra")
        else:  # right
            ay = (y0 + y1) / 2
            rx = tx + tw_ + 34
            hairline(img, [(x1 + 6, ay), (rx, ay)])
            dot(img, (rx, ay), n)
            K.text(img, (rx + 30, ay - 26), label, f_label, K.TXT2, "la")
            if sub:
                K.text(img, (rx + 30, ay + 4), sub, f_sub, K.TXT3, "la")
    K.footnote(img, FOOT)
    save(img, "home-widget-anatomy.webp")


# ------------------------------------------------------------------------------------------------ A3 states

STATES_A3 = [
    ("S1", "In range", "6,4 steady, 1′ ago"),
    ("S2", "High and rising", "temp basal chip 1,40 U/h"),
    ("S3", "Low: the low takes over", "meters step back, 0 U/h for 25′"),
    ("S5", "17 min old", "greyed and smaller, no arrow, age in amber"),
    ("S10", "Loop paused", "said in words, 1 h 30 left"),
    ("S8", "Temp target", "8,0 in blue, 1 h 05 left"),
]


def a3():
    cols, rows = 2, 3
    tw_ = (W - 2 * K.PAD - K.GAP) // cols
    wid_w = tw_ - 2 * 40
    sample = scaled(raw("home_en_S1_406x207_dusk.png"), w=wid_w)
    th_ = sample.height + 2 * 26
    cap_h = 16 + 24 + 10 + 20 + 8
    H = K.PAD + rows * (th_ + cap_h) + (rows - 1) * K.GAP + 72
    img = K.stage(W, H)
    for i, (sid, title, sub) in enumerate(STATES_A3):
        c, r = i % cols, i // cols
        x = K.PAD + c * (tw_ + K.GAP)
        y = K.PAD + r * (th_ + cap_h + K.GAP)
        wid = scaled(raw(f"home_en_{sid}_406x207_dusk.png"), w=wid_w)
        K.place(img, on_tile(wid, tw_, th_), (x, y))
        caption2(img, x + tw_ / 2, y + th_ + 16, title, sub)
    K.footnote(img, FOOT)
    save(img, "home-widget-states.webp")


# ------------------------------------------------------------------------------------------------ A4 sizes

SIZES_A4 = [((406, 207), "5 × 2 cells"), ((406, 321), "5 × 3 cells"), ((360, 170), "lower: no mean, no calculator"),
            ((340, 200), "narrow: no calculator")]


def a4():
    inner_gap, m = 44, 34
    avail = W - 2 * K.PAD - 2 * m - (len(SIZES_A4) - 1) * inner_gap
    s_dp = avail / sum(w for (w, _), _ in SIZES_A4)          # px per dp, the same for all four
    hmax = max(h for (_, h), _ in SIZES_A4) * s_dp
    th_ = round(hmax + 2 * m)
    tw_ = W - 2 * K.PAD
    H = K.PAD + th_ + 16 + 24 + 10 + 20 + 72
    img = K.stage(W, H)
    t = tile(tw_, th_)
    x = m
    centres = []
    for (w, h), _ in SIZES_A4:
        wid = scaled(raw(f"home_en_S1_{w}x{h}_dusk.png"), s=s_dp / 2.625)
        t.alpha_composite(wid, (round(x), round(m + hmax - wid.height)))
        centres.append(K.PAD + x + wid.width / 2)
        x += wid.width + inner_gap
    K.place(img, K.round_corners(t, K.TILE_RADIUS), (K.PAD, K.PAD))
    for ((w, h), sub), cx in zip(SIZES_A4, centres):
        caption2(img, cx, K.PAD + th_ + 16, f"{w} × {h} dp", sub)
    K.footnote(img, FOOT)
    save(img, "home-widget-sizes.webp")


# ------------------------------------------------------------------------------------------------ A5 before / after

def chevron(img, cx, cy, w=46, h=60, fill=(196, 184, 255, 230)):
    overlay(img, lambda d: d.line([(cx - w / 2, cy - h / 2), (cx + w / 2, cy), (cx - w / 2, cy + h / 2)], fill=fill, width=6, joint="curve"))


def pill_label(img, cx, y, s, f, pad=(18, 9)):
    w_ = tw(s, f) + 2 * pad[0]
    h_ = f.size + 2 * pad[1]
    overlay(img, lambda d: d.rounded_rectangle((cx - w_ / 2, y, cx + w_ / 2, y + h_), h_ / 2, fill=(124, 92, 255, 46),
                                               outline=(124, 92, 255, 170), width=2))
    K.text(img, (cx, y + h_ / 2 + 1), s, f, K.TXT1, "mm")
    return h_


def a5():
    v1 = raw("v1_4x2_de.png")                              # 360 x 172 dp at 2.8125 px/dp
    new = raw("home_de_S1_406x207_dusk.png")               # 406 x 207 dp at 2.625 px/dp
    mid = 300
    m = 30
    avail = W - 2 * K.PAD - mid - 4 * m
    s_dp = avail / (360 + 406)
    a = scaled(v1, s=s_dp / 2.8125)
    b = scaled(new, s=s_dp / 2.625)
    th_ = round(max(a.height, b.height) + 2 * m)
    top = K.PAD + 48
    H = top + th_ + 16 + 24 + 10 + 20 + 72
    img = K.stage(W, H)
    ta = on_tile(a, a.width + 2 * m, th_)
    tb = on_tile(b, b.width + 2 * m, th_)
    xa, xb = K.PAD, W - K.PAD - tb.width
    K.place(img, ta, (xa, top))
    K.place(img, tb, (xb, top))
    K.label(img, (xa + ta.width / 2, K.PAD - 4), "Earlier design", "ma")
    K.label(img, (xb + tb.width / 2, K.PAD - 4), "Chosen: Luft", "ma")
    cx = (xa + ta.width + xb) / 2
    f = K.font(22)
    quotes = ["“much more air”", "no clock", "glass, like the Glass face"]
    ph_ = 22 + 18
    block = 60 + 3 * ph_ + 2 * 14
    y0 = top + (th_ - block) / 2
    chevron(img, cx, y0 + 24)
    yq = y0 + 60
    for q in quotes:
        yq += pill_label(img, cx, yq, q, f) + 14
    caption2(img, xa + ta.width / 2, top + th_ + 16, "Clock, two bolus buttons, week dots", "dense, every value in its own box")
    caption2(img, xb + tb.width / 2, top + th_ + 16, "Frosted glass, one quiet grid", "the same moment, 6,4 in range")
    K.text(img, (img.width - K.PAD * 0.75, img.height - K.PAD * 0.55),
           "Earlier design re-rendered from the design record · Luft rendered from the app's real code · synthetic data",
           K.font(18), K.MUTED, "rs")
    save(img, "home-widget-before-after.webp")


# ------------------------------------------------------------------------------------------------ A6 lock screen hero

def a6(m_slots):
    H = 1000
    img = K.stage(W, H)
    left = lock_screen(raw("lock_en_S1_192x99_dusk.png"), "dusk", "en")
    left.save(os.path.join(RAW, "hero_lock_screen_en.png"))
    right = lock_screen(raw(f"lock_de_S3_{m_slots['S3']}_paper.png"), "paper", "de")
    ph = 810
    y = (H - ph) // 2 - 6
    d1 = phone_at(img, left, K.PAD + 4, y, ph)
    x2 = K.PAD + 4 + d1.width + K.GAP
    d2 = phone_at(img, right, x2, y, ph)
    x3 = x2 + d2.width + K.GAP + 8
    tw_ = W - K.PAD - x3
    big = raw("lock_en_S1_280x170_dusk.png")
    x0, y0, x1, y1 = ink_box(big)
    wid = scaled(big, s=(tw_ - 2 * 120) / (x1 - x0))
    ix0, iy0, ix1, iy1 = ink_box(wid)
    t = on_tile(wid, tw_, (iy1 - iy0) + 2 * 70, cy=LOCK_CY, centre_ink=True)
    ty = (H - t.height - 96) // 2
    K.place(img, t, (x3, ty))
    K.caption(img, x3 + tw_ / 2, ty + t.height + 16, "Size L", "one more line and time in range 24 h")
    K.footnote(img, FOOT)
    save(img, "lock-screen-hero.webp")


# ------------------------------------------------------------------------------------------------ A7 lock widget states

def lock_size(sid, m_slots, default="192x99"):
    return m_slots.get(sid, default) if sid in ("S2", "S8") else default


def lock_grid_scale(files, tile_w, tile_h_max, m):
    """One px-per-dp for a set of lock renders: the widest and the tallest ink both fit a tile."""
    boxes = [ink_box(raw(f)) for f in files]
    w = max(b[2] - b[0] for b in boxes) / 2.8125
    h = max(b[3] - b[1] for b in boxes) / 2.8125
    s_dp = min((tile_w - 2 * m) / w, (tile_h_max - 2 * m) / h)
    return s_dp, h * s_dp


def a7(m_slots, tiers):
    rows = [
        ("dusk", [("S1", "In range", "6,4 steady"), ("S3", "LOW", "falling"), ("S4", "Urgent LOW", "doubled outline"),
                  ("S2", "HIGH", "with the basal line")]),
        ("dusk", [("S5", "OLD", "17′, last in range"), ("S6", "NO DATA", "since 13:42"), ("S7", "Loop 23′ ago", "in amber"),
                  ("S8", "Temp target", "one extra line")]),
        ("paper", [("S1", "In range", "6,4 steady"), ("S3", "LOW", "falling"), ("S4", "Urgent LOW", "doubled outline"),
                   ("S5", "OLD", "17′, last in range")]),
    ]
    files = {(kind, sid): f"lock_en_{sid}_{lock_size(sid, m_slots)}_{kind}.png" for kind, r in rows for sid, _, _ in r}
    cols = 4
    tw_ = (W - 2 * K.PAD - (cols - 1) * K.GAP) // cols
    m = 26
    s_dp, ink_h = lock_grid_scale(files.values(), tw_, 230, m)
    th_ = round(ink_h + 2 * m)
    cap_h = 16 + 24 + 10 + 20 + 6
    lab_h = 46
    H = K.PAD + 2 * lab_h + 3 * (th_ + cap_h) + 2 * K.GAP + 64
    img = K.stage(W, H)
    y = K.PAD
    for ri, (kind, items) in enumerate(rows):
        if ri == 0:
            K.label(img, (K.PAD, y), "Dark wallpaper · light type")
            y += lab_h
        if ri == 2:
            K.label(img, (K.PAD, y), "Bright wallpaper · ink type")
            y += lab_h
        for ci, (sid, title, sub) in enumerate(items):
            x = K.PAD + ci * (tw_ + K.GAP)
            wid = scaled(raw(files[(kind, sid)]), s=s_dp / 2.8125)
            K.place(img, on_tile(wid, tw_, th_, kind, cy=LOCK_CY, centre_ink=True), (x, y))
            # every tile names its LockStar size: M has larger digits, room for the HIGH word and one extra line
            caption2(img, x + tw_ / 2, y + th_ + 16, title, f"{sub} · size {tiers[files[(kind, sid)]]}")
        y += th_ + cap_h + K.GAP
    K.footnote(img, FOOT)
    save(img, "lock-widget-states.webp")


# ------------------------------------------------------------------------------------------------ A8 never colour alone

def _lin(c):
    c = c / 255.0
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


def _srgb(v):
    v = min(1.0, max(0.0, v))
    return round(255 * (12.92 * v if v <= 0.0031308 else 1.055 * v ** (1 / 2.4) - 0.055))


# Machado, Oliveira and Fernandes (2009), deuteranomaly at severity 1.0 (deuteranopia), applied in linear RGB
MACHADO_DEUTAN = ((0.367322, 0.860646, -0.227968), (0.280085, 0.672501, 0.047413), (-0.011820, 0.042940, 0.968881))
_LIN = [_lin(i) for i in range(256)]
_SRGB = [_srgb(i / 4095) for i in range(4096)]


def deuteranopia(img):
    rgb = img.convert("RGB")
    r, g, b = [[_LIN[v] for v in ch.tobytes()] for ch in rgb.split()]
    chans = []
    for row in MACHADO_DEUTAN:
        data = bytes(_SRGB[min(4095, max(0, round((row[0] * rr + row[1] * gg + row[2] * bb) * 4095)))] for rr, gg, bb in zip(r, g, b))
        chans.append(Image.frombytes("L", rgb.size, data))
    res = Image.merge("RGB", chans).convert("RGBA")
    res.putalpha(img.getchannel("A"))
    return res


def greyscale(img):
    g = img.convert("L").convert("RGBA")
    g.putalpha(img.getchannel("A"))
    return g


def a8(m_slots, tiers):
    items = [("S1", "In range"), ("S3", "LOW"), ("S4", "Urgent LOW"), ("S2", "HIGH"), ("S5", "OLD")]
    files = {sid: f"lock_en_{sid}_{lock_size(sid, m_slots)}_dusk.png" for sid, _ in items}
    cols = len(items)
    gap = 28
    tw_ = (W - 2 * K.PAD - (cols - 1) * gap) // cols
    m = 18
    s_dp, ink_h = lock_grid_scale(files.values(), tw_, 150, m)
    th_ = round(ink_h + 2 * m)
    head_h = 76
    lab_h = 42
    rgap = 26
    rows = [("Colour", lambda t: t), ("Greyscale", greyscale), ("Deuteranopia, simulated (Machado et al. 2009)", deuteranopia)]
    H = K.PAD + head_h + 3 * (lab_h + th_) + 2 * rgap + 72
    img = K.stage(W, H)
    for ci, (sid, title) in enumerate(items):
        x = K.PAD + ci * (tw_ + gap)
        K.label(img, (x + tw_ / 2, K.PAD - 6), title, "ma")
        K.text(img, (x + tw_ / 2, K.PAD + 28), f"size {tiers[files[sid]]}", K.font(20), K.TXT3, "ma")
    y = K.PAD + head_h
    for label, fn in rows:
        K.label(img, (K.PAD, y), label)
        y += lab_h
        for ci, (sid, _) in enumerate(items):
            x = K.PAD + ci * (tw_ + gap)
            wid = scaled(raw(files[sid]), s=s_dp / 2.8125)
            K.place(img, fn(on_tile(wid, tw_, th_, "dusk", cy=LOCK_CY, centre_ink=True)), (x, y))
        y += th_ + rgap
    K.footnote(img, FOOT)
    save(img, "colour-never-alone.webp")


# ------------------------------------------------------------------------------------------------ A9 clip audit

AUDIT_SIZES = [(406, 207), (406, 321), (360, 170), (360, 342), (421, 413), (450, 207), (340, 200)]


def a9():
    H = 1000
    img = K.stage(W, H)
    cases = []
    for lang in ("de", "en"):
        cases += manifest(f"audit_{lang}.json")["list"]
    total = len(cases)
    findings = sum(len(c["findings"]) for c in cases)
    by = {(c["state"], c["w"], c["h"], c["lang"], c["fontScale"]): c for c in cases}
    states = ["S1", "S2", "S8", "S10"]
    rows = [("de", 1.0), ("en", 1.0), ("de", 1.15), ("en", 1.15), ("de", 1.3), ("en", 1.3)]
    lab_w, cell_w, cell_h, cgap, rgap = 112, 116, 106, 8, 12
    sx = K.PAD
    gx = sx + lab_w
    dp_px = min((cell_w - 10) / max(w for w, _ in AUDIT_SIZES), (cell_h - 10) / max(h for _, h in AUDIT_SIZES))
    K.label(img, (sx, K.PAD - 6), "4 states × 7 sizes × 3 font scales × 2 languages")
    hy = K.PAD + 46
    for ci, (w, h) in enumerate(AUDIT_SIZES):
        K.text(img, (gx + ci * (cell_w + cgap) + cell_w / 2, hy), f"{w}×{h}", K.font(20, "Medium"), K.TXT3, "ma")
    sy = hy + 36
    for ri, (lang, fs) in enumerate(rows):
        y = sy + ri * (cell_h + rgap)
        K.text(img, (sx, y + cell_h / 2), f"{lang.upper()} {'1.0' if fs == 1.0 else fs}", K.font(24, "Medium"), K.TXT2, "lm")
        for ci, (w, h) in enumerate(AUDIT_SIZES):
            c = by[(states[(ci + ri) % len(states)], w, h, lang, fs)]
            x = gx + ci * (cell_w + cgap)
            cell = tile(cell_w, cell_h, radius=12)
            th = scaled(raw(c["file"]), s=dp_px / 2.8125)          # one px-per-dp for the whole sheet
            cell.alpha_composite(th, (round((cell_w - th.width) / 2), round((cell_h - th.height) / 2)))
            img.alpha_composite(K.round_corners(cell, 12), (round(x), round(y)))
            if not c["findings"]:
                check_badge(img, x + cell_w - 11, y + 11, r=10)
    yb = sy + len(rows) * (cell_h + rgap) + 10
    K.text(img, (sx, yb), f"{total} cases rendered for this sheet, each checked · {findings} findings", K.font(22), K.TXT3, "la")

    # right: the deliberate failure, enlarged with its findings framed
    fail = [c for c in manifest("fail_de.json")["list"] if c["state"] == "S1" and c["h"] == 110][0]
    rx = gx + 7 * cell_w + 6 * cgap + 52
    rw = W - K.PAD - rx
    K.label(img, (rx, K.PAD - 6), "One case outside the matrix")
    fimg = raw(fail["file"])
    pad = 18
    s = (rw - 2 * pad) / fimg.width
    fs_ = scaled(fimg, s=s)
    extra = 52                       # room below the card for the frames of the glyphs that fall off it
    t = tile(rw, fs_.height + 2 * pad + extra, radius=K.TILE_RADIUS)
    t.alpha_composite(fs_, (pad, pad))
    dashed_rect(t, (pad, pad, pad + fs_.width - 1, pad + fs_.height - 1), (255, 255, 255, 130), width=2)
    seen = {}
    for f_ in fail["findings"]:
        key = "carbs" if f_["view"].startswith("carbs") else f_["view"]
        r = f_["rect"]
        o = seen.get(key)
        seen[key] = r if o is None else [min(o[0], r[0]), min(o[1], r[1]), max(o[2], r[2]), max(o[3], r[3])]
    d = ImageDraw.Draw(t)
    for r in seen.values():
        d.rectangle((pad + r[0] * s - 3, pad + r[1] * s - 3, pad + r[2] * s + 3, pad + r[3] * s + 3), outline=FRAME_RED + (255,), width=3)
    ty = sy - 36
    K.place(img, K.round_corners(t, K.TILE_RADIUS), (rx, ty))
    y = ty + t.height + 18
    K.text(img, (rx, y), f"406 × 110 dp, German · {len(fail['findings'])} findings", K.font(22, "Medium"), K.TXT1, "la")
    y += 34
    for line in ["too low for the layout:", "IOB, KH and TDD cut off at the bottom,", "calculator pill outside the card"]:
        K.text(img, (rx, y), line, K.font(20), K.TXT3, "la")
        y += 28
    # the two numbers of the full audits (KUSI_PATCHES.md)
    y += 30
    full = [("2,107", "home-widget cases · 0 findings", ["43 states × 7 sizes, 7 runs"]),
            ("2,484", "lock-widget cases · 0 findings", ["23 states × 9 sizes × 2 wallpapers", "× 2 languages × 3 font scales"])]
    for big, small, notes in full:
        K.text(img, (rx, y), big, K.font(56, "Medium"), K.TXT1, "la")
        bw = tw(big, K.font(56, "Medium"))
        check_badge(img, rx + bw + 26, y + 32, r=13)
        K.text(img, (rx, y + 66), small, K.font(22), K.TXT3, "la")
        yy = y + 98
        for n in notes:
            K.text(img, (rx, yy), n, K.font(20), K.MUTED, "la")
            yy += 26
        y = yy + 22
    K.footnote(img, FOOT)
    save(img, "widget-clip-audit.webp")


# ------------------------------------------------------------------------------------------------ main

def main():
    lock_en = manifest("manifest_lock_en.json")
    m_slots = {k: v for k, v in lock_en["smallestM"].items() if v}
    tiers = {k: v["tier"] for k, v in lock_en.items() if isinstance(v, dict) and "tier" in v}
    jobs = {"A1": a1, "A2": a2, "A3": a3, "A4": a4, "A5": a5, "A6": lambda: a6(m_slots), "A7": lambda: a7(m_slots, tiers),
            "A8": lambda: a8(m_slots, tiers), "A9": a9}
    for k, fn in jobs.items():
        if not ONLY or k in ONLY:
            fn()


if __name__ == "__main__":
    main()
