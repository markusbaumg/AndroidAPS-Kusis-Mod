"""Batch B of the README showcase: watch faces and watch flows (see docs/kusi/showcase/README.md).

    python3 -I docs/kusi/showcase/tools/b_watch.py <rawdir> <outdir>

<rawdir> holds the raw renders, all with the synthetic story of docs/kusi/showcase/README.md:
  <face>/show_*.png       WatchfaceRenderHarness (the real Halo, Glass and Orbit drawing code, 450 x 450)
  picker/show_*.png       WatchfaceRenderHarness (the real quick-bolus picker)
  confirm/show_confirm_en.png   KusiConfirmShowcaseRender (the real confirm screen)
  concepts/<face>_interactive.png   the first Pillow concepts of the design record, re-run with the story and Roboto
Writes B1..B8 as WebP into <outdir> (no metadata, each < 400 KB).
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kstyle as K  # noqa: E402
from PIL import Image, ImageDraw  # noqa: E402

RAW, OUT = sys.argv[1], sys.argv[2]

FOOT_FACE = FOOT_APP = K.FOOT_CODE
FOOT_CONCEPT = "Concepts re-rendered from the design record · shipped faces rendered from the app's real code · synthetic data"
RING = (44, 48, 56, 255)          # #2C3038, the ring of a face without a case
CHEVRON = (138, 147, 168, 255)    # MUTED: process marks are grey or ACCENT, never a clinical colour


def caption(img, cx, y, title, sub=None):
    """K.caption at whole pixels: from a fractional x the hinted glyphs space unevenly ("30-m in")."""
    K.caption(img, round(cx), round(y), title, sub)


def label(img, xy, s, anchor="la"):
    K.label(img, (round(xy[0]), round(xy[1])), s, anchor)


def text(img, xy, s, f, fill, anchor="la"):
    K.text(img, (round(xy[0]), round(xy[1])), s, f, fill, anchor)


def raw(path):
    return Image.open(os.path.join(RAW, path)).convert("RGBA")


def ringed(img, d, ss=3):
    """Dense grids: the face as a circle of diameter d with a 2 px #2C3038 ring, no case. Returns (d + 6) square."""
    pad = 3
    size = d + 2 * pad
    ring = Image.new("RGBA", (size * ss, size * ss), (0, 0, 0, 0))
    ImageDraw.Draw(ring).ellipse(((pad - 2) * ss, (pad - 2) * ss, (pad + d + 2) * ss - 1, (pad + d + 2) * ss - 1),
                                 fill=(0, 0, 0, 255), outline=RING, width=2 * ss)
    out = ring.resize((size, size), Image.LANCZOS)
    f = img.resize((d, d), Image.LANCZOS)
    f.putalpha(K.circle_mask(d))
    out.alpha_composite(f, (pad, pad))
    return out


def case_geometry(d):
    """Outer case diameter and strap height of K.watch(face, d), to centre on the case (the crowns stick out right)."""
    outer = d + 2 * (int(d * 0.075) + max(2, int(d * 0.012)))
    return outer, int(outer * 0.20)


def badge(img, cx, cy, n, r=17, ss=4):
    """A step number: ACCENT disc, white digit."""
    size = 2 * r
    b = Image.new("RGBA", (size * ss, size * ss), (0, 0, 0, 0))
    ImageDraw.Draw(b).ellipse((0, 0, size * ss - 1, size * ss - 1), fill=K.ACCENT + (255,))
    b = b.resize((size, size), Image.LANCZOS)
    ImageDraw.Draw(b).text((r, r + 1), str(n), font=K.font(21, "Medium"), fill=(255, 255, 255, 255), anchor="mm")
    img.alpha_composite(b, (int(cx - r), int(cy - r)))


def chevron(img, cx, cy, down=False, h=26, w=13, ss=4):
    """A thin grey chevron between steps (right, or down)."""
    bw, bh = (h + 8, w + 8) if down else (w + 8, h + 8)
    c = Image.new("RGBA", (bw * ss, bh * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(c)
    if down:
        pts = [(4, 4), (4 + h / 2, 4 + w), (4 + h, 4)]
    else:
        pts = [(4, 4), (4 + w, 4 + h / 2), (4, 4 + h)]
    d.line([(x * ss, y * ss) for x, y in pts], fill=CHEVRON, width=4 * ss, joint="curve")
    for x, y in (pts[0], pts[2]):
        d.ellipse(((x - 2) * ss, (y - 2) * ss, (x + 2) * ss, (y + 2) * ss), fill=CHEVRON)
    c = c.resize((bw, bh), Image.LANCZOS)
    img.alpha_composite(c, (int(cx - bw / 2), int(cy - bh / 2)))


def caption_numbered(img, cx, y, n, title, sub):
    """K.caption with a step badge before the title; the group is centred on cx."""
    f = K.font(30, "Medium")
    tw = ImageDraw.Draw(img).textlength(title, font=f)
    r, gap = 17, 10
    x0 = cx - (2 * r + gap + tw) / 2
    badge(img, x0 + r, y + 17, n, r)
    text(img, (x0 + 2 * r + gap, y), title, f, K.TXT1, "la")
    if sub:
        text(img, (cx, y + 42), sub, K.font(22), K.TXT3, "ma")


# ------------------------------------------------------------------------------------------------ B1 the three faces

def b1():
    W, H = K.W_FULL, 820
    img = K.stage(W, H)
    d = 360
    outer, strap = case_geometry(d)
    col = (W - 2 * K.PAD) / 3
    top = 44
    caps = [("halo", "Halo", "ring, 30-min trend tail, loop pill"),
            ("glass", "Glass", "frosted card, aurora, 3 h sparkline"),
            ("orbit", "Orbit", "loop, IOB, carbs and basal on discs")]
    for i, (fid, name, sub) in enumerate(caps):
        cx = K.PAD + col * (i + 0.5)
        dev = K.watch(raw(f"{fid}/show_s1_en.png"), d)
        K.place(img, dev, (cx - outer / 2, top))
        caption(img, cx, top + dev.height + 16, name, sub)
    K.footnote(img, FOOT_FACE)
    return img


# ------------------------------------------------------------------------------------------------ B2 states grid

def b2():
    W = K.W_FULL
    d = 236
    cell = d + 6
    lw = 96                                   # row label column
    cols = [("s1", "In range", "6.4, steady"),
            ("s3", "Low, falling", "3.4 and the word LOW"),
            ("s2", "High, rising", "12.4 and rising"),
            ("s5", "Old reading", "struck through, 17′"),
            ("s7", "Loop late", "last loop run 23′ ago")]
    rows = [("halo", "Halo"), ("glass", "Glass"), ("orbit", "Orbit")]
    gx0 = K.PAD + lw
    gap = (W - K.PAD - gx0 - len(cols) * cell) / (len(cols) - 1)
    head_y = K.PAD - 8
    y0 = head_y + 92
    H = int(y0 + len(rows) * cell + (len(rows) - 1) * K.GAP + 78)
    img = K.stage(W, H)
    for j, (sid, title, sub) in enumerate(cols):
        cx = gx0 + j * (cell + gap) + cell / 2
        label(img, (cx, head_y), title, "ma")
        text(img, (cx, head_y + 38), sub, K.font(22), K.TXT3, "ma")
    for i, (fid, name) in enumerate(rows):
        y = y0 + i * (cell + K.GAP)
        label(img, (K.PAD, y + cell / 2), name, "lm")
        for j, (sid, _, _) in enumerate(cols):
            x = gx0 + j * (cell + gap)
            K.place(img, ringed(raw(f"{fid}/show_{sid}_en.png"), d), (x, y), blur=18, offset=(0, 10), alpha=0.45)
    K.footnote(img, FOOT_FACE)
    return img


# ------------------------------------------------------------------------------------------------ B3 always-on

def b3():
    W, H = K.W_FULL, 740
    img = K.stage(W, H)
    d = 290
    outer, strap = case_geometry(d)
    col = (W - 2 * K.PAD) / 3
    label(img, (W / 2, K.PAD - 16), "Always-on: one calm black-and-white layout on all three faces", "ma")
    top = K.PAD + 34
    items = [("halo", "show_aod_s1_en", "Halo", "in range, 6.4"),
             ("glass", "show_aod_s3_en", "Glass", "low, 3.4 and LOW"),
             ("orbit", "show_aod_s5_en", "Orbit", "old reading, struck through")]
    for i, (fid, sid, name, sub) in enumerate(items):
        cx = K.PAD + col * (i + 0.5)
        dev = K.watch(raw(f"{fid}/{sid}.png"), d)
        K.place(img, dev, (cx - outer / 2, top))
        caption(img, cx, top + dev.height + 12, name, sub)
    K.footnote(img, FOOT_FACE)
    return img


# ------------------------------------------------------------------------------------------------ B4 language

def b4():
    W, H = K.W_FULL, 620
    img = K.stage(W, H)
    d = 300
    cell = d + 6
    inner = K.GAP
    pair_w = 2 * cell + inner
    pair_gap = W - 2 * K.PAD - 2 * pair_w
    top = K.PAD + 46
    # the phone formats the numbers and the watch the words: each pair shows both in English, then both in German
    pairs = [("glass", "show_s3", "Glass · low, falling", [("English phone + watch", "LOW · 3.4"), ("German phone + watch", "TIEF · 3,4")]),
             ("orbit", "show_s5", "Orbit · old reading", [("English phone + watch", "No data · 17′"), ("German phone + watch", "Keine Daten · 17′")])]
    for p, (fid, sid, head, caps) in enumerate(pairs):
        px = K.PAD + p * (pair_w + pair_gap)
        label(img, (px + pair_w / 2, K.PAD - 10), head, "ma")
        for k, (lang, (name, sub)) in enumerate(zip(("en", "de"), caps)):
            x = px + k * (cell + inner)
            K.place(img, ringed(raw(f"{fid}/{sid}_{lang}.png"), d), (x, top), blur=20, offset=(0, 12), alpha=0.45)
            cx = round(x + cell / 2)
            text(img, (cx, top + cell + 18), name, K.font(25, "Medium"), K.TXT1, "ma")
            text(img, (cx, top + cell + 56), sub, K.font(22), K.TXT3, "ma")
    K.footnote(img, FOOT_FACE)
    return img


# ------------------------------------------------------------------------------------------------ B5 bolus flow

def b5():
    W, H = K.W_FULL, 560
    img = K.stage(W, H)
    d = 244
    cell = d + 6
    steps = [("orbit/show_ball_picker_en.png", "Opt-in ball", "off by default"),
             ("orbit/show_ball_picker_armed_en.png", "First tap arms it", "tap again within 0.8 s"),
             ("picker/show_picker_en.png", "Quick picker", "0.5 · 1.0 · 1.5 U"),
             ("picker/show_picker_sent_en.png", "Request sent", "the phone checks"),
             ("confirm/show_confirm_en.png", "Confirm", "with the expected effect")]
    gap = (W - 2 * K.PAD - len(steps) * cell) / (len(steps) - 1)
    top = K.PAD
    for i, (path, title, sub) in enumerate(steps):
        x = K.PAD + i * (cell + gap)
        K.place(img, ringed(raw(path), d), (x, top), blur=20, offset=(0, 12), alpha=0.45)
        caption_numbered(img, x + cell / 2, top + cell + 18, i + 1, title, sub)
        if i < len(steps) - 1:
            chevron(img, x + cell + gap / 2, top + cell / 2)
    K.footnote(img, FOOT_APP)
    return img


# ------------------------------------------------------------------------------------------------ B6 guards

def b6():
    W, H = K.W_FULL, 580
    img = K.stage(W, H)
    d = 300
    cell = d + 6
    items = [("picker/show_picker_low_en.png", "Blocked while low", "the picker says LOW – no bolus"),
             ("orbit/show_s11_ball_picker_en.png", "Phone out of reach", "the ball switches off"),
             ("picker/show_picker_over_max_en.png", "Above the max bolus", "1.5 U struck at max 1.0 U"),
             ("picker/show_picker_old_en.png", "Old reading", "No current BG · 17 min ago")]
    gap = (W - 2 * K.PAD - len(items) * cell) / (len(items) - 1)
    top = K.PAD
    for i, (path, title, sub) in enumerate(items):
        x = K.PAD + i * (cell + gap)
        K.place(img, ringed(raw(path), d), (x, top), blur=20, offset=(0, 12), alpha=0.45)
        caption(img, x + cell / 2, top + cell + 18, title, sub)
    K.footnote(img, FOOT_APP)
    return img


# ------------------------------------------------------------------------------------------------ B7 confirm screen

def b7():
    W = H = K.W_HALF
    img = K.stage(W, H)
    d = 580
    outer, _ = case_geometry(d)
    dev = K.watch(raw("confirm/show_confirm_en.png"), d, straps=False)
    K.place(img, dev, ((W - outer) / 2, (H - outer) / 2 - 22))
    K.footnote(img, FOOT_APP)
    return img


# ------------------------------------------------------------------------------------------------ B8 concept to shipped

def b8():
    W = K.W_FULL
    d = 280
    cell = d + 6
    lw = 200
    gx0 = K.PAD + lw
    col = (W - K.PAD - gx0) / 3
    row_gap = 64
    y1 = K.PAD
    y2 = y1 + cell + row_gap
    H = int(y2 + cell + 16 + 72 + 84)
    img = K.stage(W, H)
    label(img, (K.PAD, y1 + cell / 2), "First concept", "lm")
    label(img, (K.PAD, y2 + cell / 2), "Shipped", "lm")
    faces = [("halo", "Halo", "size chosen from three variants"),
             ("glass", "Glass", "8 rounds · final panel 8.5 / 10"),
             ("orbit", "Orbit", "redesigned · final panel about 8.5 / 10")]
    for i, (fid, name, sub) in enumerate(faces):
        cx = gx0 + col * (i + 0.5)
        K.place(img, ringed(raw(f"concepts/{fid}_interactive.png"), d), (cx - cell / 2, y1), blur=20, offset=(0, 12), alpha=0.45)
        chevron(img, cx, y1 + cell + row_gap / 2, down=True)
        K.place(img, ringed(raw(f"{fid}/show_s1_en.png"), d), (cx - cell / 2, y2), blur=20, offset=(0, 12), alpha=0.45)
        caption(img, cx, y2 + cell + 16, name, sub)
    K.footnote(img, FOOT_CONCEPT)
    return img


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for fn, name in ((b1, "watch-faces"), (b2, "watch-states"), (b3, "watch-aod"), (b4, "watch-language"),
                     (b5, "watch-bolus-flow"), (b6, "watch-bolus-guards"), (b7, "watch-confirm"),
                     (b8, "watch-concept-to-final")):
        K.save_webp(fn(), os.path.join(OUT, name + ".webp"))
