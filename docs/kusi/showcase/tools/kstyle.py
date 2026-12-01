"""Shared look of every README showcase image (docs/kusi/img).

One stage, one type family, one set of device frames, so that images made by different scripts read as one set.
See docs/kusi/showcase/README.md. Pillow only. No absolute paths: fonts come from
KUSI_FONT_DIR or from the Roboto files that Robolectric's native runtime ships in the Gradle cache.

    import kstyle as K
    img = K.stage(1600, 900)
    K.text(img, (K.PAD, K.PAD), "Halo", K.font(30, "Medium"), K.TXT1)
    K.save_webp(img, "docs/kusi/img/example.webp")
"""
import glob
import io
import os
import tempfile
import zipfile

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

# ------------------------------------------------------------------------------------------------ tokens

W_FULL = 1600          # every full-width image; README shows it at width="100%"
W_HALF = 800           # images shown two side by side
PAD = 64               # outer padding of the stage
GAP = 40               # gap between devices / tiles
RADIUS = 36            # stage corner radius (corners outside are transparent)
TILE_RADIUS = 28       # radius of tiles inside a stage

STAGE_TOP = (13, 18, 34)        # #0D1222
STAGE_BOTTOM = (19, 23, 44)     # #13172C
STAGE_BORDER = (255, 255, 255, 22)

# text on the stage (the widget's glass text tokens)
TXT1 = (244, 246, 250)          # #F4F6FA titles, device names
TXT2 = (210, 217, 232)          # #D2D9E8 row and column labels
TXT3 = (180, 190, 213)          # #B4BED5 captions
MUTED = (138, 147, 168)         # #8A93A8 footnotes

# meaning colours, the same as widget and faces: one meaning per colour
IN_RANGE = (61, 220, 151)       # #3DDC97
HIGH = (255, 181, 71)           # #FFB547
LOW = (255, 122, 136)           # #FF7A88
TT = (124, 196, 255)            # #7CC4FF temp target
TBR = (207, 139, 254)           # #CF8BFE temp basal
IOB = (90, 200, 250)            # #5AC8FA insulin on board
ACCENT = (124, 92, 255)         # #7C5CFF process visuals, callout dots

# aurora glows of the stage: colour, alpha, centre (relative), radius (relative to the width)
AURORA = [
    (IN_RANGE, 0.13, (0.10, 0.05), 0.45),
    (ACCENT, 0.16, (0.92, 0.95), 0.50),
    ((64, 140, 255), 0.10, (0.62, 0.00), 0.40),
]

FOOT_CODE = "Rendered from the app's real code · synthetic data"   # widget and watch renders

SHOW_TIME = "14:27"                                  # the clock on every device
SHOW_DATE = {"en": "Thursday 26 November", "de": "Donnerstag, 26. November"}

# ------------------------------------------------------------------------------------------------ fonts

_FONT_DIR = None
_WEIGHTS = {"Light": "Roboto-Light.ttf", "Regular": "Roboto-Regular.ttf", "Medium": "Roboto-Medium.ttf",
            "Bold": "Roboto-Bold.ttf"}


def font_dir():
    """Roboto (Apache 2.0): KUSI_FONT_DIR, or extracted once from Robolectric's nativeruntime-dist-compat jar."""
    global _FONT_DIR
    if _FONT_DIR:
        return _FONT_DIR
    env = os.environ.get("KUSI_FONT_DIR")
    if env and os.path.isfile(os.path.join(env, _WEIGHTS["Regular"])):
        _FONT_DIR = env
        return env
    out = os.path.join(tempfile.gettempdir(), "kusi-showcase-fonts")
    if not os.path.isfile(os.path.join(out, _WEIGHTS["Regular"])):
        jars = sorted(glob.glob(os.path.expanduser(
            "~/.gradle/caches/modules-2/files-2.1/org.robolectric/nativeruntime-dist-compat/*/*/*.jar")))
        if not jars:
            raise SystemExit("Roboto not found: set KUSI_FONT_DIR, or run any Robolectric test once")
        os.makedirs(out, exist_ok=True)
        with zipfile.ZipFile(jars[-1]) as z:
            for name in _WEIGHTS.values():
                with z.open("fonts/" + name) as src, open(os.path.join(out, name), "wb") as dst:
                    dst.write(src.read())
    _FONT_DIR = out
    return out


def font(size, weight="Regular"):
    return ImageFont.truetype(os.path.join(font_dir(), _WEIGHTS[weight]), int(round(size)))


# ------------------------------------------------------------------------------------------------ basics

def lerp(a, b, t):
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))


def vgradient(w, h, top, bottom):
    """Opaque vertical gradient."""
    mask = Image.linear_gradient("L").resize((w, h), Image.BICUBIC)
    return Image.composite(Image.new("RGB", (w, h), bottom), Image.new("RGB", (w, h), top), mask).convert("RGBA")


def glows(img, blobs, scale=4):
    """Soft colour glows (blurred discs) over a smooth background (a gradient), drawn at 1/scale and scaled up.
    Each disc keeps its colour in the transparent part too, so the blur never mixes in black (no grey halos)."""
    w, h = img.size
    sw, sh = max(1, w // scale), max(1, h // scale)
    small = img.convert("RGBA").resize((sw, sh), Image.BICUBIC)
    for rgb, alpha, (cx, cy), rr in blobs:
        disc = Image.new("RGBA", (sw, sh), rgb + (0,))
        r = rr * sw
        ImageDraw.Draw(disc).ellipse((cx * sw - r, cy * sh - r, cx * sw + r, cy * sh + r),
                                     fill=rgb + (int(255 * alpha),))
        small.alpha_composite(disc.filter(ImageFilter.GaussianBlur(r * 0.45)))
    img.paste(small.resize((w, h), Image.BICUBIC), (0, 0))
    return img


def rounded_mask(size, r, ss=3):
    w, h = size
    m = Image.new("L", (w * ss, h * ss), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, w * ss - 1, h * ss - 1), r * ss, fill=255)
    return m.resize((w, h), Image.LANCZOS)


def circle_mask(d, ss=3):
    m = Image.new("L", (d * ss, d * ss), 0)
    ImageDraw.Draw(m).ellipse((0, 0, d * ss - 1, d * ss - 1), fill=255)
    return m.resize((d, d), Image.LANCZOS)


def round_corners(img, r):
    out = img.convert("RGBA")
    out.putalpha(ImageChops.multiply(out.getchannel("A"), rounded_mask(out.size, r)))
    return out


def shadow(img, blur=28, offset=(0, 18), alpha=0.55):
    """A soft shadow layer the size of img plus margins; returns (shadow, margin)."""
    m = blur * 3
    a = img.getchannel("A").point(lambda v: int(v * alpha))
    sh = Image.new("RGBA", (img.width + 2 * m, img.height + 2 * m), (0, 0, 0, 0))
    sh.paste(Image.new("RGBA", img.size, (0, 0, 0, 255)), (m + offset[0], m + offset[1]), a)
    return sh.filter(ImageFilter.GaussianBlur(blur)), m


def place(canvas, img, xy, with_shadow=True, **kw):
    """Pastes img (RGBA) at xy (top-left), with the shared drop shadow beneath it."""
    x, y = int(xy[0]), int(xy[1])
    if with_shadow:
        sh, m = shadow(img, **kw)
        canvas.alpha_composite(sh, (x - m, y - m))
    canvas.alpha_composite(img, (x, y))


# ------------------------------------------------------------------------------------------------ stage and text

def stage(w=W_FULL, h=900, glow=True):
    """The one background of every image: dark ink, soft aurora, 1 px hairline, transparent rounded corners.
    Reads as a card on GitHub's white page and blends into its dark page (#0D1117)."""
    img = vgradient(w, h, STAGE_TOP, STAGE_BOTTOM)
    if glow:
        glows(img, [(c, a, p, r * w / max(w, h)) for c, a, p, r in AURORA])
    border = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(border).rounded_rectangle((0, 0, w - 1, h - 1), RADIUS, outline=STAGE_BORDER, width=2)
    img.alpha_composite(border)
    return round_corners(img, RADIUS)


def text(img, xy, s, f, fill, anchor="la"):
    ImageDraw.Draw(img).text(xy, s, font=f, fill=fill, anchor=anchor)


def caption(img, cx, y, title, sub=None):
    """Device name (Medium 30, TXT1) and an optional descriptor (Regular 22, TXT3), centred on cx."""
    text(img, (cx, y), title, font(30, "Medium"), TXT1, "ma")
    if sub:
        text(img, (cx, y + 42), sub, font(22), TXT3, "ma")


def label(img, xy, s, anchor="la"):
    """Row or column label (Medium 26, TXT2)."""
    text(img, xy, s, font(26, "Medium"), TXT2, anchor)


def footnote(img, s):
    """Provenance line, bottom right (Regular 18, MUTED). Every image has one, e.g. FOOT_CODE."""
    text(img, (img.width - PAD * 0.75, img.height - PAD * 0.55), s, font(18), MUTED, "rs")


# ------------------------------------------------------------------------------------------------ wallpapers

def wallpaper(w, h, kind="dusk"):
    """Synthetic wallpapers, no photos. 'dusk' is dark (the widgets pick light type), 'paper' is bright (ink type)."""
    if kind == "dusk":
        img = vgradient(w, h, (11, 16, 34), (27, 20, 66))
        blobs = [((31, 138, 112), 0.55, (0.12, 0.22), 0.55), ((91, 63, 209), 0.50, (0.90, 0.55), 0.60),
                 ((30, 58, 138), 0.60, (0.35, 0.92), 0.60)]
    elif kind == "paper":
        img = vgradient(w, h, (250, 246, 238), (230, 238, 250))
        blobs = [((255, 205, 170), 0.60, (0.15, 0.25), 0.50), ((178, 212, 255), 0.65, (0.90, 0.58), 0.55),
                 ((196, 240, 220), 0.55, (0.28, 0.92), 0.50), ((226, 208, 255), 0.45, (0.75, 0.08), 0.40)]
    else:
        raise ValueError(kind)
    return glows(img, blobs)


# ------------------------------------------------------------------------------------------------ phone

PHONE_SCREEN = (1080, 2340)   # screen pixels of the mock-up (a 19.5:9 phone), widgets are placed in these pixels


def status_bar(screen, ink=False, time=SHOW_TIME):
    """Neutral status bar: time left; signal, wi-fi and battery as plain shapes (no brand)."""
    d = ImageDraw.Draw(screen)
    sw = screen.width
    k = sw / 1080
    c = (27, 34, 48, 230) if ink else (255, 255, 255, 235)
    d.text((70 * k, 62 * k), time, font=font(40 * k, "Medium"), fill=c, anchor="lm")
    x = sw - 70 * k
    # battery
    bw, bh = 56 * k, 28 * k
    d.rounded_rectangle((x - bw, 62 * k - bh / 2, x, 62 * k + bh / 2), 7 * k, outline=c, width=max(1, int(3 * k)))
    d.rounded_rectangle((x - bw + 6 * k, 62 * k - bh / 2 + 6 * k, x - bw + 6 * k + (bw - 12 * k) * 0.78,
                         62 * k + bh / 2 - 6 * k), 3 * k, fill=c)
    # wi-fi: three arcs
    wx = x - bw - 48 * k
    for i, r in enumerate((26, 18, 10)):
        d.arc((wx - r * k, 76 * k - r * k, wx + r * k, 76 * k + r * k), 225, 315, fill=c, width=max(1, int(4 * k)))
    # signal: four bars
    sx = wx - 70 * k
    for i in range(4):
        hh = (10 + 7 * i) * k
        d.rounded_rectangle((sx + i * 11 * k, 76 * k - hh, sx + i * 11 * k + 7 * k, 76 * k), 2 * k, fill=c)
    return screen


def phone(screen, height):
    """A generic phone (no brand): graphite body, thin bezel, punch-hole camera. screen: RGBA in PHONE_SCREEN
    proportions. Returns an RGBA device image `height` pixels tall."""
    ss = 2
    sw, sh = screen.size
    bez = int(sw * 0.034)
    bw, bh = sw + 2 * bez, sh + 2 * bez
    body_r, scr_r = int(sw * 0.14), int(sw * 0.115)
    dev = Image.new("RGBA", (bw * ss, bh * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(dev)
    d.rounded_rectangle((0, 0, bw * ss - 1, bh * ss - 1), body_r * ss, fill=(21, 23, 28, 255),
                        outline=(70, 75, 86, 255), width=4 * ss)
    d.rounded_rectangle((3 * ss, 3 * ss, bw * ss - 4 * ss, bh * ss - 4 * ss), (body_r - 3) * ss,
                        outline=(0, 0, 0, 255), width=2 * ss)
    dev = dev.resize((bw, bh), Image.LANCZOS)
    scr = round_corners(screen, scr_r)
    dev.alpha_composite(scr, (bez, bez))
    # punch-hole camera
    d = ImageDraw.Draw(dev)
    cx, cy, r = bw / 2, bez + sh * 0.026, sw * 0.016
    d.ellipse((cx - r - 3, cy - r - 3, cx + r + 3, cy + r + 3), fill=(30, 33, 40, 255))
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(5, 6, 8, 255))
    # side keys
    kx = bw - 2
    for y0, y1 in ((0.20, 0.27), (0.31, 0.36)):
        d.rounded_rectangle((kx - 1, bh * y0, kx + 5, bh * y1), 3, fill=(52, 56, 64, 255))
    scale = height / bh
    return dev.resize((int(bw * scale), height), Image.LANCZOS)


def gesture_pill(screen, ink=False):
    d = ImageDraw.Draw(screen)
    k = screen.width / 1080
    c = (27, 34, 48, 150) if ink else (255, 255, 255, 160)
    cx, y = screen.width / 2, screen.height - 34 * k
    d.rounded_rectangle((cx - 120 * k, y - 6 * k, cx + 120 * k, y + 6 * k), 6 * k, fill=c)
    return screen


def nav_buttons(screen, bar_h, ink=False):
    """Three-button navigation (back, home, recents) as plain outlines, centred in the bottom `bar_h` pixels."""
    ss = 3
    k = screen.width / 1080
    c = (27, 34, 48, 200) if ink else (255, 255, 255, 205)
    w, h = screen.width, int(round(bar_h))
    layer = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    cy, s, lw = h / 2 * ss, 19 * k * ss, max(2, int(round(4.5 * k * ss)))
    bx, hx, rx = w * 0.27 * ss, w * 0.5 * ss, w * 0.73 * ss
    d.polygon([(bx - s * 0.80, cy), (bx + s * 0.75, cy - s), (bx + s * 0.75, cy + s)], outline=c, width=lw)
    d.ellipse((hx - s, cy - s, hx + s, cy + s), outline=c, width=lw)
    d.rounded_rectangle((rx - s * 0.85, cy - s * 0.85, rx + s * 0.85, cy + s * 0.85), 4 * k * ss,
                        outline=c, width=lw)
    screen.alpha_composite(layer.resize((w, h), Image.LANCZOS), (0, screen.height - h))
    return screen


def dock(screen, ink):
    """A quiet dock: four translucent squircles, no logos."""
    layer = Image.new("RGBA", screen.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    size, gap = 168, 62
    sw, sh = PHONE_SCREEN
    x0 = (sw - (4 * size + 3 * gap)) // 2
    y = sh - 150 - size
    for i in range(4):
        x = x0 + i * (size + gap)
        if ink:
            d.rounded_rectangle((x, y, x + size, y + size), 52, fill=(255, 255, 255, 120), outline=(27, 34, 48, 28), width=2)
        else:
            d.rounded_rectangle((x, y, x + size, y + size), 52, fill=(255, 255, 255, 34), outline=(255, 255, 255, 56), width=2)
    screen.alpha_composite(layer)


def home_screen(widget, kind):
    """A phone home screen (PHONE_SCREEN) around a home-widget render: the wallpaper, the widget near the top, a quiet
    dock, the status bar and the gesture pill."""
    ink = kind == "paper"
    sw, sh = PHONE_SCREEN
    scr = wallpaper(sw, sh, kind)
    scr.alpha_composite(widget, ((sw - widget.width) // 2, round(sh * 0.11)))
    dock(scr, ink)
    status_bar(scr, ink=ink)
    gesture_pill(scr, ink=ink)
    return scr


LOCK_Y = 690    # top of the lock widget slot on the lock screen (screen px)


def ink_box(img, threshold=120):
    """Bounding box of what is really drawn (text, pill, arrow), without the soft scrim and shadows."""
    return img.getchannel("A").point(lambda v: 255 if v > threshold else 0).getbbox()


def lock_glyph(screen, cx, cy, c):
    """The padlock above the lock-screen clock, drawn on its own layer and blended in."""
    layer = Image.new("RGBA", screen.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.arc((cx - 17, cy - 40, cx + 17, cy - 4), 180, 360, fill=c, width=6)
    d.line((cx - 17, cy - 22, cx - 17, cy - 4), fill=c, width=6)
    d.line((cx + 17, cy - 22, cx + 17, cy - 4), fill=c, width=6)
    d.rounded_rectangle((cx - 27, cy - 8, cx + 27, cy + 32), 8, fill=c)
    screen.alpha_composite(layer)


def lock_screen(widget, kind, lang):
    """A phone lock screen (PHONE_SCREEN) around a lock-widget render: lock glyph, clock 14:27 (Roboto Light), date
    line, the widget centred under the clock, two shortcuts. Shared by a_widgets.py and z_hero.py."""
    ink = kind == "paper"
    sw, sh = PHONE_SCREEN
    scr = wallpaper(sw, sh, kind)
    status_bar(scr, ink=ink)
    c = (27, 34, 48, 235) if ink else (255, 255, 255, 240)
    lock_glyph(scr, sw // 2, 210, c)
    text(scr, (sw // 2, 300), SHOW_TIME, font(236, "Light"), c, "ma")
    text(scr, (sw // 2, 592), SHOW_DATE[lang], font(46), c, "ma")
    x0, _, x1, _ = ink_box(widget)        # the content sits at the end of its slot: centre what is drawn
    scr.alpha_composite(widget, (round(sw / 2 - (x0 + x1) / 2), LOCK_Y))
    layer = Image.new("RGBA", scr.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    for cx in (150, sw - 150):
        cy = sh - 230
        d.ellipse((cx - 72, cy - 72, cx + 72, cy + 72), fill=(255, 255, 255, 120) if ink else (255, 255, 255, 36))
        d.ellipse((cx - 14, cy - 14, cx + 14, cy + 14), outline=c, width=5)
    scr.alpha_composite(layer)
    gesture_pill(scr, ink=ink)
    return scr


# ------------------------------------------------------------------------------------------------ watch

def watch(face, diameter, straps=True):
    """A generic round watch (no brand) around a 450 x 450 face render. `diameter` is the face's diameter on the
    canvas; the bezel adds 15 %. Returns RGBA."""
    ss = 2
    f = face.convert("RGBA").resize((diameter, diameter), Image.LANCZOS)
    f.putalpha(ImageChops.multiply(f.getchannel("A"), circle_mask(diameter)))
    ring = int(diameter * 0.075)
    gap = max(2, int(diameter * 0.012))
    outer = diameter + 2 * (ring + gap)
    strap_w, strap_h = int(outer * 0.52), int(outer * 0.20) if straps else 0
    W, H = outer + int(outer * 0.05), outer + 2 * strap_h
    dev = Image.new("RGBA", (W * ss, H * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(dev)
    cx, cy = outer / 2 * ss, (strap_h + outer / 2) * ss
    if straps:
        for top in (True, False):
            y0 = 0 if top else (strap_h + outer * 0.8) * ss
            y1 = (strap_h + outer * 0.2) * ss if top else H * ss
            d.rounded_rectangle((cx - strap_w / 2 * ss, y0, cx + strap_w / 2 * ss, y1), 26 * ss, fill=(24, 26, 31, 255))
    r = outer / 2 * ss
    # two crown buttons on the right, attached to the case
    for dy in (-0.21, 0.21):
        y = cy + dy * outer * ss
        x_edge = (r * r - (dy * outer * ss) ** 2) ** 0.5
        d.rounded_rectangle((cx + x_edge - 14 * ss, y - outer * 0.05 * ss, cx + x_edge + outer * 0.03 * ss,
                             y + outer * 0.05 * ss), 6 * ss, fill=(50, 54, 62, 255))
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(44, 48, 56, 255))
    r2 = r - 3 * ss
    d.ellipse((cx - r2, cy - r2, cx + r2, cy + r2), fill=(28, 31, 37, 255))
    # highlight arc top-left
    d.arc((cx - r2, cy - r2, cx + r2, cy + r2), 190, 260, fill=(120, 126, 138, 255), width=3 * ss)
    r3 = (diameter / 2 + gap) * ss
    d.ellipse((cx - r3, cy - r3, cx + r3, cy + r3), fill=(0, 0, 0, 255))
    dev = dev.resize((W, H), Image.LANCZOS)
    dev.alpha_composite(f, (int(outer / 2 - diameter / 2), int(strap_h + outer / 2 - diameter / 2)))
    if straps:  # fade the strap ends into the stage
        fade = Image.linear_gradient("L").resize((W, strap_h), Image.BICUBIC)
        a = dev.getchannel("A")
        a.paste(ImageChops.multiply(a.crop((0, 0, W, strap_h)), fade.transpose(Image.FLIP_TOP_BOTTOM).point(lambda v: 255 - v)), (0, 0))
        a.paste(ImageChops.multiply(a.crop((0, H - strap_h, W, H)), fade.point(lambda v: 255 - v)), (0, H - strap_h))
        dev.putalpha(a)
    return dev


# ------------------------------------------------------------------------------------------------ output

def save_webp(img, path, max_kb=400, lossless_ok=False, qualities=(90, 85, 80, 75, 70)):
    """WebP without metadata. Lossy from the first of `qualities` down until it fits max_kb; with lossless_ok
    (charts, flat graphics) a smaller lossless file wins. Prints the result. Fails loudly when nothing fits."""
    limit = max_kb * 1024

    def encode(**kw):
        b = io.BytesIO()
        img.save(b, "WEBP", method=6, **kw)
        return b.getvalue()

    best = None
    for q in qualities:                  # the highest quality that fits
        data = encode(quality=q)
        if len(data) <= limit:
            best = data
            break
    if lossless_ok:
        data = encode(lossless=True)
        if len(data) <= limit and (best is None or len(data) <= len(best)):
            best = data
    if best is None:
        raise SystemExit(f"{path}: over {max_kb} KB even at quality {qualities[-1]}, make the image smaller")
    with open(path, "wb") as fh:
        fh.write(best)
    print(f"{path}: {img.width} x {img.height}, {len(best) // 1024} KB")
    return path
