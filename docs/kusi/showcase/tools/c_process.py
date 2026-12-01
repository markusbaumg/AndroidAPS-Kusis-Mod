"""Batch C of the README showcase: the design-process figures.

    python3 -I c_process.py RAW OUT [--only C3,C5]

RAW   raw folder of this batch (outside the repository; not read by C3 to C5, kept for the shared call shape)
OUT   docs/kusi/img

Calm home's own images (calm-home-designs.webp, calm-home-lit.webp, calm-home-safety.webp, calm-home-variants.webp)
are made by calm_home_images.py from the renders of the real screens; the README hero is z_hero.py's. The two Calm home figures this script made from the HTML
design mock-ups (C1, C2) are gone with them.

Every figure in C3 to C5 comes from the Calm home design record (docs/kusi/calm-home/DESIGN_AND_PLAN.md, sections 3
and 8, summarised in docs/kusi/design-record.md), from its persona panel (docs/kusi/personas/calm-home-mockups.md) or
from the widget audits in docs/kusi/KUSI_PATCHES.md. Nothing is invented.
"""
import argparse
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kstyle as K  # noqa: E402

from PIL import Image, ImageDraw  # noqa: E402

FOOT_RECORD = "Design record figures"

GREY_BAR = (112, 121, 142)        # criteria bars in C5, persona tracks
TRACK = (255, 255, 255, 20)       # unfilled track of a 0-10 bar
ACCENT_SOFT = (167, 145, 255)     # a lighter step of ACCENT for strokes on the dark stage


# ------------------------------------------------------------------------------------------------ drawing helpers

def aa(size, fn, ss=4):
    """Draws fn(draw, ss) on a transparent layer ss times larger and scales it down: anti-aliased shapes."""
    w, h = int(size[0]), int(size[1])
    layer = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    fn(ImageDraw.Draw(layer), ss)
    return layer.resize((w, h), Image.LANCZOS)


def glass_card(img, box, radius=K.TILE_RADIUS):
    """Frosted glass tile on the stage: a faint white fill, a lighter top, a hairline edge."""
    x0, y0, x1, y1 = [int(round(v)) for v in box]
    w, h = x1 - x0, y1 - y0
    fill = Image.new("RGBA", (w, h), (255, 255, 255, 0))
    grad = Image.linear_gradient("L").resize((w, h), Image.BICUBIC).point(lambda v: int(22 - v * 12 / 255))
    fill.putalpha(grad)
    fill.putalpha(Image.composite(grad, Image.new("L", (w, h), 0), K.rounded_mask((w, h), radius)))
    img.alpha_composite(fill, (x0, y0))
    edge = aa((w, h), lambda d, s: d.rounded_rectangle((s, s, w * s - s - 1, h * s - s - 1), radius * s,
                                                         outline=(255, 255, 255, 40), width=int(1.5 * s)))
    img.alpha_composite(edge, (x0, y0))


NUM = re.compile(r"^\d[\d.,]*$")


def rich_lines(s, width, f_txt, f_num):
    """Wraps s (\\n forces a break) into lines of (word, is_number); numbers are set in f_num."""
    lines = []
    for para in s.split("\n"):
        cur, cur_w = [], 0.0
        for word in para.split(" "):
            is_num = bool(NUM.match(word))
            ww = (f_num if is_num else f_txt).getlength(word)
            sp = f_txt.getlength(" ") if cur else 0
            if cur and cur_w + sp + ww > width:
                lines.append(cur)
                cur, cur_w, sp = [], 0.0, 0
            cur.append((word, is_num))
            cur_w += sp + ww
        lines.append(cur)
    return lines


def rich_width(line, f_txt, f_num):
    sp = f_txt.getlength(" ")
    return sum((f_num if n else f_txt).getlength(w) for w, n in line) + sp * (len(line) - 1)


def draw_rich(img, cx, y, line, f_txt, f_num, c_txt=K.TXT3, c_num=K.TXT1, align="center"):
    x = cx - rich_width(line, f_txt, f_num) / 2 if align == "center" else cx
    sp = f_txt.getlength(" ")
    for w, n in line:
        f = f_num if n else f_txt
        K.text(img, (x, y), w, f, c_num if n else c_txt, "ls")
        x += f.getlength(w) + sp


def wrap(s, f, width):
    out, cur = [], ""
    for w in s.split(" "):
        t = (cur + " " + w).strip()
        if cur and f.getlength(t) > width:
            out.append(cur)
            cur = w
        else:
            cur = t
    return out + [cur]


# ------------------------------------------------------------------------------------------------ C3: the process

def icon(kind, size=60, color=K.TXT2):
    """Simple line icons, 2.5 px strokes, drawn anti-aliased."""
    c = color + (255,)

    def draw(d, s):
        S = size * s
        lw = int(2.6 * s)

        def P(x, y):
            return x * S, y * S

        if kind == "words":            # speech bubble with two text lines
            d.rounded_rectangle((*P(.10, .14), *P(.90, .70)), .16 * S, outline=c, width=lw)
            d.line((*P(.30, .70), *P(.24, .88), *P(.46, .70)), fill=c, width=lw, joint="curve")
            d.line((*P(.26, .36), *P(.74, .36)), fill=c, width=lw)
            d.line((*P(.26, .50), *P(.60, .50)), fill=c, width=lw)
        elif kind == "research":       # magnifier
            d.ellipse((*P(.12, .12), *P(.62, .62)), outline=c, width=lw)
            d.line((*P(.55, .55), *P(.88, .88)), fill=c, width=int(lw * 1.5))
        elif kind == "alternatives":   # a fan of design cards
            for off in (.24, .12, .0):     # back to front; each card clears the lines behind it
                d.rounded_rectangle((*P(.10 + off, .30 - off), *P(.54 + off, .88 - off)), .07 * S,
                                    outline=c, width=lw, fill=(0, 0, 0, 0))
        elif kind == "judges":         # balance
            d.line((*P(.50, .14), *P(.50, .84)), fill=c, width=lw)
            d.line((*P(.30, .86), *P(.70, .86)), fill=c, width=lw)
            d.line((*P(.14, .26), *P(.86, .26)), fill=c, width=lw)
            for x in (.22, .78):
                d.line((*P(x, .26), *P(x - .12, .52)), fill=c, width=int(lw * .7))
                d.line((*P(x, .26), *P(x + .12, .52)), fill=c, width=int(lw * .7))
                d.arc((*P(x - .14, .40), *P(x + .14, .64)), 0, 180, fill=c, width=lw)
        elif kind == "testers":        # two people, no faces
            d.ellipse((*P(.52, .16), *P(.76, .40)), outline=c, width=lw)
            d.arc((*P(.42, .46), *P(.86, .96)), 180, 360, fill=c, width=lw)
            d.ellipse((*P(.22, .24), *P(.46, .48)), outline=c, width=lw)
            d.arc((*P(.12, .54), *P(.56, 1.04)), 180, 360, fill=c, width=lw)
        elif kind == "audits":         # a widget in crop marks, with a check
            d.rounded_rectangle((*P(.20, .30), *P(.80, .70)), .08 * S, outline=c, width=lw)
            for (x, y, dx, dy) in ((.08, .18, 1, 1), (.92, .18, -1, 1), (.08, .82, 1, -1), (.92, .82, -1, -1)):
                d.line((*P(x, y), *P(x + .12 * dx, y)), fill=c, width=lw)
                d.line((*P(x, y), *P(x, y + .12 * dy)), fill=c, width=lw)
            d.line((*P(.36, .50), *P(.46, .60), *P(.65, .40)), fill=c, width=lw, joint="curve")
        elif kind == "use":            # a phone and a round watch
            d.rounded_rectangle((*P(.10, .12), *P(.48, .90)), .08 * S, outline=c, width=lw)
            d.line((*P(.24, .80), *P(.34, .80)), fill=c, width=lw)
            d.ellipse((*P(.56, .34), *P(.90, .68)), outline=c, width=lw)
            d.line((*P(.66, .24), *P(.80, .24)), fill=c, width=lw)
            d.line((*P(.66, .78), *P(.80, .78)), fill=c, width=lw)
    return aa((size, size), draw)


STEPS = [  # title, icon, facts (numbers from docs/kusi/design-record.md and the Calm home design record)
    ("In my words", "words", "plain words,\noften by voice"),
    ("Research", "research", "3 reports\n17 external\nsource groups"),
    ("Alternatives", "alternatives", "5 competing\ndesigns"),
    ("Judges", "judges", "3 judges\nsafety 0.5\nUX 0.3\nfeasibility 0.2"),
    ("Simulated testers", "testers", "15 personas\na day in\n7 moments"),
    ("Render audits", "audits", "2,107 + 2,484\nwidget cases\n0 findings"),
    ("Real use", "use", "installed at\na quiet moment,\nthen the\nnext round"),
]


def c3(raw, out):
    W, H = K.W_FULL, 640
    img = K.stage(W, H)
    n, gap = len(STEPS), 20
    cw = (W - 2 * K.PAD - gap * (n - 1)) / n
    inner = cw - 28
    f_title = K.font(26, "Medium")
    f_txt, f_num = K.font(20), K.font(20, "Medium")
    rail_y, card_top, card_h = 92, 136, 318
    xs = [K.PAD + i * (cw + gap) + cw / 2 for i in range(n)]

    # rail with the step numbers
    rail = aa((W, 8), lambda d, s: d.line((xs[0] * s, 4 * s, xs[-1] * s, 4 * s), fill=K.ACCENT + (150,), width=2 * s))
    img.alpha_composite(rail, (0, rail_y - 4))
    for i, x in enumerate(xs):
        r = 21
        dot = aa((2 * r + 8, 2 * r + 8), lambda d, s: (
            d.ellipse((0, 0, (2 * r + 8) * s - 1, (2 * r + 8) * s - 1), fill=K.STAGE_TOP + (255,)),
            d.ellipse((4 * s, 4 * s, (2 * r + 4) * s, (2 * r + 4) * s), fill=K.ACCENT + (255,))))
        img.alpha_composite(dot, (int(x - r - 4), int(rail_y - r - 4)))
        K.text(img, (x, rail_y + 1), str(i + 1), K.font(22, "Medium"), (255, 255, 255), "mm")

    for (title, kind, facts), x in zip(STEPS, xs):
        x0 = x - cw / 2
        glass_card(img, (x0, card_top, x0 + cw, card_top + card_h), radius=24)
        ic = icon(kind, 60)
        img.alpha_composite(ic, (int(x - 30), card_top + 26))
        tl = wrap(title, f_title, inner)
        if len(tl) > 2:
            raise SystemExit(f"C3: title too long: {title}")
        ty = card_top + 128 + (0 if len(tl) == 2 else 16)
        for j, line in enumerate(tl):
            K.text(img, (x, ty + j * 32), line, f_title, K.TXT1, "ms")
        lines = rich_lines(facts, inner, f_txt, f_num)
        if len(lines) > 4 or any(rich_width(l, f_txt, f_num) > inner for l in lines):
            raise SystemExit(f"C3: facts do not fit: {facts}")
        for j, line in enumerate(lines):
            draw_rich(img, x, card_top + 206 + j * 27, line, f_txt, f_num)

    # return path: from the last card back to the first, "next round"
    by, ry, rr = card_top + card_h, card_top + card_h + 58, 22
    label = "next round"
    f_lab = K.font(22, "Medium")
    lw = f_lab.getlength(label)
    mid = (xs[0] + xs[-1]) / 2
    col = ACCENT_SOFT + (230,)

    def path(d, s):
        w = 2 * s
        x1, x7 = xs[0] * s, xs[-1] * s
        d.line((x7, (by + 10) * s, x7, (ry - rr) * s), fill=col, width=w)
        d.arc((x7 - 2 * rr * s, (ry - 2 * rr) * s, x7, ry * s), 0, 90, fill=col, width=w)
        d.line((x7 - rr * s, ry * s, (mid + lw / 2 + 18) * s, ry * s), fill=col, width=w)
        d.line(((mid - lw / 2 - 18) * s, ry * s, x1 + rr * s, ry * s), fill=col, width=w)
        d.arc((x1, (ry - 2 * rr) * s, x1 + 2 * rr * s, ry * s), 90, 180, fill=col, width=w)
        d.line((x1, (ry - rr) * s, x1, (by + 14) * s), fill=col, width=w)
        d.polygon([(x1, (by + 6) * s), (x1 - 8 * s, (by + 20) * s), (x1 + 8 * s, (by + 20) * s)], fill=col)
    img.alpha_composite(aa((W, H), path, ss=3))
    K.text(img, (mid, ry), label, f_lab, K.TXT2, "mm")
    K.footnote(img, "Figures: Calm home design record and the widget audits")
    K.save_webp(img, os.path.join(out, "design-process.webp"))


# ------------------------------------------------------------------------------------------------ C4: personas

PERSONAS = [
    # first name, age, role (docs/kusi/personas/calm-home-mockups.md), looks for (beta-tester skill, shortened to 40
    # characters), confidence, ease, calm (1-10, Calm home mock-up panel, same page)
    ("Jonas", 38, "loop developer", "every number honest, stale handling", 7, 8, 7),
    ("Mira", 31, "data analyst", "TIR meters, HbA1c, comparability", 7, 8, 8),
    ("Brigitte", 54, "diabetes nurse", "lows, misreads that could hurt", 8, 8, 7),
    ("Tobias", 42, "looper, two small kids", "can he decide while carrying a child?", 8, 9, 8),
    ("Sabine", 47, "one year on AAPS", "understands IOB? trusts the buttons?", 6, 7, 6),
    ("Gertrud", 67, "reading glasses", "size, contrast, glass on busy wallpaper", 6, 6, 7),
    ("Lea", 19, "diagnosed 4 months ago", "what scares her, what she can ignore", 7, 7, 5),
    ("Reto", 35, "trail runner, daily TTs", "TT display, basal at 0, pre-sport carbs", 8, 8, 8),
    ("Dani", 29, "night-shift paramedic", "stale data, night lows, dark readability", 8, 7, 7),
    ("Joni", 24, "impatient, taps twice", "accidental taps, double bolus", 7, 9, 8),
    ("Sandra", 44, "partner, no diabetes knowledge", "can a non-patient read it correctly?", 7, 7, 7),
    ("Lukas", 40, "deuteranopia", "colours without words, red/orange/green", 7, 8, 8),
    ("Ursula", 58, "engineer, distrusts automation", "gaps, stale states, hidden assumptions", 6, 8, 7),
    ("Lena", 33, "minimalist designer", "what to remove, what is noise", 8, 9, 8),
    ("Marco", 50, "motivation seeker", "does it motivate higher TIR?", 8, 8, 9),
]
MEANS = (7.2, 7.8, 7.3)   # docs/kusi/personas/calm-home-mockups.md


def avatar(initial, i, n, d=56):
    """Monogram: the initial in a soft two-tone gradient circle. Hues spread, muted, so they read as identity
    and never as a glucose colour. No faces."""
    import colorsys
    h = (0.70 + i / n) % 1.0
    top = tuple(int(v * 255) for v in colorsys.hsv_to_rgb(h, 0.34, 0.78))
    bot = tuple(int(v * 255) for v in colorsys.hsv_to_rgb((h + 0.06) % 1.0, 0.48, 0.50))
    # diagonal gradient, light top left to deep bottom right
    lin = Image.linear_gradient("L").resize((d, d), Image.BICUBIC)
    g = Image.blend(lin, lin.transpose(Image.Transpose.ROTATE_90), 0.5)
    disc = Image.composite(Image.new("RGBA", (d, d), bot + (255,)), Image.new("RGBA", (d, d), top + (255,)), g)
    disc.putalpha(K.circle_mask(d))
    ring = aa((d, d), lambda dr, s: dr.ellipse((s, s, d * s - s - 1, d * s - s - 1), outline=(255, 255, 255, 60),
                                                width=int(1.5 * s)))
    disc.alpha_composite(ring)
    K.text(disc, (d / 2, d / 2 + 1), initial, K.font(26, "Medium"), (255, 255, 255), "mm")
    return disc


def c4(raw, out):
    W = K.W_FULL
    cols, rows, gap = 5, 3, 20
    cw = (W - 2 * K.PAD - gap * (cols - 1)) / cols
    pad, ad = 20, 56
    inner = cw - 2 * pad
    f_name, f_role = K.font(26, "Medium"), K.font(20)
    f_look, f_look_lab = K.font(18), K.font(18, "Medium")
    f_bar, f_val = K.font(17), K.font(18, "Medium")

    laid = []
    for p in PERSONAS:
        role = wrap(p[2], f_role, inner)
        look = wrap("Looks for: " + p[3], f_look, inner)
        if len(p[3]) > 40 or len(look) > 2 or len(role) > 2:
            raise SystemExit(f"C4: text too long for {p[0]}")
        laid.append((role, look))
    max_role = max(len(r) for r, _ in laid)
    max_look = max(len(lk) for _, lk in laid)
    bars_h = 3 * 22
    ch = int(pad + ad + 14 + max_role * 25 + 8 + max_look * 23 + 16 + bars_h + pad - 6)
    head = K.PAD + 40
    H = int(head + rows * ch + (rows - 1) * gap + K.PAD + 6)
    img = K.stage(W, H)

    # the label every persona page carries, word for word (docs/kusi/personas/README.md)
    K.label(img, (K.PAD, K.PAD + 4), "15 testers: simulated personas (AI), not real people; not a clinical or usability study", "ls")

    for i, (p, (role, look)) in enumerate(zip(PERSONAS, laid)):
        name, age, _, _, conf, ease, calm = p
        x0 = K.PAD + (i % cols) * (cw + gap)
        y0 = head + (i // cols) * (ch + gap)
        glass_card(img, (x0, y0, x0 + cw, y0 + ch), radius=22)
        img.alpha_composite(avatar(name[0], i, len(PERSONAS), ad), (int(x0 + pad), int(y0 + pad)))
        K.text(img, (x0 + pad + ad + 14, y0 + pad + ad / 2), f"{name}, {age}", f_name, K.TXT1, "lm")
        y = y0 + pad + ad + 14 + 18
        for line in role:
            K.text(img, (x0 + pad, y), line, f_role, K.TXT2, "ls")
            y += 25
        y += 8 - 25 + 23
        for j, line in enumerate(look):
            if j == 0 and line.startswith("Looks for:"):
                K.text(img, (x0 + pad, y), "Looks for:", f_look_lab, K.MUTED, "ls")
                K.text(img, (x0 + pad + f_look_lab.getlength("Looks for: "), y), line[len("Looks for: "):],
                       f_look, K.TXT3, "ls")
            else:
                K.text(img, (x0 + pad, y), line, f_look, K.TXT3, "ls")
            y += 23
        # three mini bars at the bottom of the card
        bx0, bx1 = x0 + pad + 92, x0 + cw - pad - 22
        for j, (lab, v) in enumerate((("Confidence", conf), ("Ease", ease), ("Calm", calm))):
            cy = y0 + ch - pad - bars_h + j * 22 + 11
            K.text(img, (x0 + pad, cy), lab, f_bar, K.MUTED, "lm")
            bw = bx1 - bx0

            def bar(d, s, v=v, bw=bw):
                d.rounded_rectangle((0, 0, bw * s - 1, 6 * s - 1), 3 * s, fill=(255, 255, 255, 24))
                d.rounded_rectangle((0, 0, bw * v / 10 * s - 1, 6 * s - 1), 3 * s, fill=K.ACCENT + (255,))
            img.alpha_composite(aa((bw, 6), bar), (int(bx0), int(cy - 3)))
            K.text(img, (x0 + cw - pad, cy), str(v), f_val, K.TXT1, "rm")

    K.footnote(img, "Calm home mock-up panel · scores 1–10 · means: confidence %.1f · ease %.1f · calm %.1f · %s"
               % (MEANS + (FOOT_RECORD.lower(),)))
    K.save_webp(img, os.path.join(out, "persona-panel.webp"))


# ------------------------------------------------------------------------------------------------ C5: judges

DESIGNS = [  # design record section 3: name, idea in one line (shortened), safety, UX, feasibility, weighted
    ("one-thumb", "read at the top, act at the bottom", 8.5, 8.3, 8.5, 8.44),
    ("calm-number", "neutral number, status capsule, two pills", 7.0, 8.6, 8.5, 7.78),
    ("glass-halo", "the Halo watch face grown to phone size", 7.5, 7.4, 7.5, 7.47),
    ("curve-first", "the curve is the screen", 6.5, 6.2, 7.0, 6.51),
    ("cards", "a stack of cards that come forward", 6.0, 7.0, 6.0, 6.30),
]


def c5(raw, out):
    W = K.W_FULL
    designs = sorted(DESIGNS, key=lambda d: -d[5])
    for name, _, s, u, f, w in designs:   # the weighted score is the record's, and it must add up
        if abs(0.5 * s + 0.3 * u + 0.2 * f - w) > 0.006:
            raise SystemExit(f"C5: weighted score of {name} does not add up")
    head_y, row0, rh = K.PAD + 8, K.PAD + 44, 80
    H = row0 + rh * len(designs) + 92
    img = K.stage(W, H)
    name_w = 430
    cols = [("Safety", "× 0.5"), ("UX", "× 0.3"), ("Feasibility", "× 0.2"), ("Weighted", "")]
    col_w = (W - 2 * K.PAD - 24 - name_w) / len(cols)
    unit = 19.0                                  # px per score point; bars start at 0
    bar_t = 18
    f_name, f_idea = K.font(28, "Medium"), K.font(19)
    f_head, f_head2 = K.font(26, "Medium"), K.font(22)
    f_val, f_valw = K.font(22, "Medium"), K.font(24, "Medium")
    cx = [K.PAD + 24 + name_w + i * col_w for i in range(len(cols))]

    for (t, wgt), x in zip(cols, cx):
        K.text(img, (x, head_y), t, f_head, K.TXT2, "ls")
        if wgt:
            K.text(img, (x + f_head.getlength(t) + 10, head_y), wgt, f_head2, K.MUTED, "ls")

    # baselines at 0, one hairline per column
    base = aa((W, H), lambda d, s: [d.line((x * s, (row0 + 12) * s, x * s, (row0 + rh * len(designs) - 12) * s),
                                           fill=(255, 255, 255, 34), width=s) for x in cx], ss=2)
    img.alpha_composite(base)

    for r, (name, idea, s, u, f, w) in enumerate(designs):
        y = row0 + r * rh
        cy = y + rh / 2
        if r == 0:   # the winner row
            box = (K.PAD, y + 4, W - K.PAD, y + rh - 4)
            ol = aa((box[2] - box[0], box[3] - box[1]), lambda d, k: d.rounded_rectangle(
                (k, k, (box[2] - box[0]) * k - k - 1, (box[3] - box[1]) * k - k - 1), 18 * k,
                fill=(124, 92, 255, 26), outline=K.ACCENT + (255,), width=2 * k))
            img.alpha_composite(ol, (box[0], int(box[1])))
        elif r > 1:  # hairline between the other rows (the outline already separates the winner)
            sw = W - 2 * K.PAD - 48
            sep = aa((sw, 2), lambda d, k: d.line((0, k, sw * k, k), fill=(255, 255, 255, 16), width=k))
            img.alpha_composite(sep, (K.PAD + 24, int(y)))
        K.text(img, (K.PAD + 24, cy - 4), name, f_name, K.TXT1, "ls")
        K.text(img, (K.PAD + 24, cy + 24), idea, f_idea, K.TXT3, "ls")
        if r == 0:
            tag = "chosen base + grafts"
            ft = K.font(18, "Medium")
            tx = K.PAD + 24 + f_name.getlength(name) + 16
            tw_, th = int(ft.getlength(tag) + 28), 30
            t_img = aa((tw_, th), lambda d, k: d.rounded_rectangle((0, 0, tw_ * k - 1, th * k - 1), th * k / 2,
                                                                     fill=K.ACCENT + (255,)))
            img.alpha_composite(t_img, (int(tx), int(cy - 4 - 21 - 1)))
            K.text(img, (tx + tw_ / 2, cy - 4 - 21 - 1 + th / 2), tag, ft, (255, 255, 255), "mm")
        for j, (v, x) in enumerate(zip((s, u, f, w), cx)):
            weighted = j == 3
            L = v * unit
            col = K.ACCENT if weighted else GREY_BAR

            def bar(d, k, L=L, col=col):     # square at the baseline, 4 px rounded data end
                d.rounded_rectangle((0, 0, L * k - 1, bar_t * k - 1), 4 * k, fill=col + (255,))
                d.rectangle((0, 0, 6 * k, bar_t * k - 1), fill=col + (255,))
            img.alpha_composite(aa((L + 1, bar_t), bar), (int(x) + 1, int(cy - bar_t / 2)))
            txt = f"{v:.2f}" if weighted else f"{v:.1f}"
            K.text(img, (x + L + 12, cy), txt, f_valw if weighted else f_val, K.TXT1, "lm")

    K.text(img, (K.PAD, H - K.PAD * 0.55), "3 judges · scores 1–10 · weighted = 0.5 × safety + 0.3 × UX + "
           "0.2 × feasibility", K.font(18), K.MUTED, "ls")
    K.footnote(img, FOOT_RECORD)
    K.save_webp(img, os.path.join(out, "judge-scores.webp"), lossless_ok=True)


# ------------------------------------------------------------------------------------------------ main

def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("raw")
    ap.add_argument("out")
    ap.add_argument("--only", default="", help="comma-separated ids, e.g. C3,C4")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    jobs = {"C3": c3, "C4": c4, "C5": c5}
    only = [x.strip().upper() for x in a.only.split(",") if x.strip()] or list(jobs)
    for key in only:
        if key not in jobs:
            raise SystemExit(f"--only: unknown id {key} ({', '.join(jobs)}; Calm home images: calm_home_images.py)")
        jobs[key](a.raw, a.out)


if __name__ == "__main__":
    main()
