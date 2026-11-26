#!/usr/bin/env python3
"""AAPS kusi home-screen widget, FINAL design: PIL renders at real Galaxy S24 pixel size.

Run:  python3 _docs/widget/render_final.py      (writes the PNGs next to this file)

All geometry is in dp and converted with D = 2.8125 px/dp (S24: 1080 px / 384 dp), so every number in
this file is the number that goes into the XML layouts (see widget_spec.md). SF Pro stands in for the
phone's sans-serif (One UI Sans / Roboto), so text widths on the device differ by a few percent.
Rendered at SS x supersampling and downsampled.
"""
import math
import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

OUT = os.path.dirname(os.path.abspath(__file__))
D = 2.8125
SS = 3
K = D * SS
SFNS = "/System/Library/Fonts/SFNS.ttf"

# ---------------------------------------------------------------- tokens (widget_spec.md §3)
T = {
    "card": (13, 16, 23),          # #0D1017 @ 90 %
    "line": (255, 255, 255, 20),   # hairline white 8 %
    "tray": (27, 31, 40),          # #1B1F28
    "track": (46, 52, 66),         # #2E3442
    "txt1": (238, 241, 247),       # #EEF1F7
    "txt2": (154, 166, 196),       # #9AA6C4
    "txt3": (111, 122, 153),       # #6F7A99
    "good": (61, 220, 151),        # #3DDC97
    "warn": (255, 181, 71),        # #FFB547
    "bad": (255, 90, 110),         # #FF5A6E
    "stale": (138, 147, 168),      # #8A93A8
    "ins": (90, 200, 250),         # #5AC8FA IOB value
    "carb": (242, 227, 198),       # #F2E3C6 KH value
    "ball": (120, 136, 255),       # #7888FF bolus outline
    "ballTxt": (214, 219, 255),    # #D6DBFF bolus amount
}
GOOD, WARN, BAD = T["good"], T["warn"], T["bad"]

_fc = {}


def font(sp, weight="Regular"):
    key = (round(sp * K), weight)
    if key not in _fc:
        f = ImageFont.truetype(SFNS, max(1, round(sp * K)))
        try:
            f.set_variation_by_name(weight)
        except Exception:
            pass
        _fc[key] = f
    return _fc[key]


def px(v):
    return round(v * K)


def A(c, a=255):
    return (c[0], c[1], c[2], a)


class Canvas:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.img = Image.new("RGBA", (px(w), px(h)), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img)

    def rrect(self, x, y, w, h, r, fill=None, outline=None, width=0):
        self.d.rounded_rectangle([px(x), px(y), px(x + w) - 1, px(y + h) - 1], radius=px(r),
                                 fill=fill, outline=outline, width=px(width) if width else 0)

    def tw(self, s, sp, weight="Regular"):
        return font(sp, weight).getlength(s) / K

    def text(self, x, yb, s, sp, color, weight="Regular", anchor="l"):
        w = self.tw(s, sp, weight)
        if anchor == "r":
            x -= w
        elif anchor == "m":
            x -= w / 2
        self.d.text((px(x), px(yb)), s, font=font(sp, weight), fill=color, anchor="ls")
        return w

    def line(self, x1, y1, x2, y2, color, width):
        self.d.line([px(x1), px(y1), px(x2), px(y2)], fill=color, width=max(1, px(width)))

    def circle(self, cx, cy, r, fill=None, outline=None, width=0):
        self.d.ellipse([px(cx - r), px(cy - r), px(cx + r), px(cy + r)], fill=fill, outline=outline,
                       width=px(width) if width else 0)


# ---------------------------------------------------------------- vector drawables
ANGLE = {"FLAT": 0, "UP45": -45, "UP": -90, "DOWN45": 45, "DOWN": 90, "UP2": -90, "DOWN2": 90}


def arrow(c, cx, cy, size, trend, color):
    """ic_widget_trend_* (7 vectors, tinted with setColorFilter)."""
    if trend not in ANGLE:
        return
    a = math.radians(ANGLE[trend])
    dx, dy = math.cos(a), math.sin(a)
    nx, ny = -dy, dx
    L, st = size * 0.42, size * 0.115
    heads = 2 if trend.endswith("2") else 1
    tail = (cx - dx * L, cy - dy * L)
    tip = (cx + dx * L, cy + dy * L)
    c.line(tail[0], tail[1], tip[0] - dx * st * 0.5, tip[1] - dy * st * 0.5, color, st)
    for i in range(heads):
        tx, ty = tip[0] - dx * i * size * 0.27, tip[1] - dy * i * size * 0.27
        h = size * 0.30
        for s in (1, -1):
            c.line(tx + dx * st * 0.25, ty + dy * st * 0.25, tx - dx * h + nx * h * s, ty - dy * h + ny * h * s, color, st)
        c.circle(tx, ty, st * 0.5, fill=color)
    c.circle(tail[0], tail[1], st * 0.5, fill=color)


def drop(c, cx, cy, h, color):
    """ic_widget_drop (same drop as the watch ball)."""
    r = h * 0.33
    by = cy + h * 0.5 - r
    c.circle(cx, by, r, fill=color)
    c.d.polygon([(px(cx), px(cy - h * 0.5)), (px(cx - r * 0.96), px(by - r * 0.28)),
                 (px(cx + r * 0.96), px(by - r * 0.28))], fill=color)


def pause_icon(c, x, cy, h, color):
    w = h * 0.24
    c.rrect(x, cy - h / 2, w, h, w / 2, fill=color)
    c.rrect(x + w * 2.3, cy - h / 2, w, h, w / 2, fill=color)


def dashed_rrect(c, x, y, w, h, r, color, width=1.4, dash=4.0, gap=3.0):
    """widget_bolus_bg_disabled.xml: <stroke android:dashWidth="4dp" android:dashGap="3dp"/>"""
    # walk the perimeter of a rounded rect
    pts = []
    n = 400
    per = []
    straight = [(x + r, y, x + w - r, y), (x + w, y + r, x + w, y + h - r), (x + w - r, y + h, x + r, y + h), (x, y + h - r, x, y + r)]
    corners = [(x + w - r, y + r, -90), (x + w - r, y + h - r, 0), (x + r, y + h - r, 90), (x + r, y + r, 180)]
    for i in range(4):
        x1, y1, x2, y2 = straight[i]
        for k in range(n):
            per.append((x1 + (x2 - x1) * k / n, y1 + (y2 - y1) * k / n))
        cx, cy, a0 = corners[i]
        for k in range(n // 4):
            a = math.radians(a0 + 90 * k / (n // 4))
            per.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    per.append(per[0])
    acc, on, seg = 0.0, True, [per[0]]
    for i in range(1, len(per)):
        p0, p1 = per[i - 1], per[i]
        acc += math.dist(p0, p1)
        if on:
            seg.append(p1)
        lim = dash if on else gap
        if acc >= lim:
            if on and len(seg) > 1:
                c.d.line([(px(a), px(b)) for a, b in seg], fill=color, width=max(1, px(width)))
            on, acc, seg = not on, 0.0, [p1]
    if on and len(seg) > 1:
        c.d.line([(px(a), px(b)) for a, b in seg], fill=color, width=max(1, px(width)))


# ---------------------------------------------------------------- rules (widget_spec.md §4)
def fmt(v, dec=1):
    """App DecimalFormatter: the owner's phone shows '6.5' (dot); a German-locale formatter gives '6,5'."""
    return f"{v:.{dec}f}"


def tir_color(pct, below=0.0):
    if pct is None:
        return T["txt3"]
    p = math.floor(pct)
    col = GOOD if p >= 90 else WARN if p >= 80 else BAD
    if col == GOOD and below >= 4.0:
        col = WARN  # hypo guard
    return col


def tdd_color(tdd, avg):
    if tdd is None or avg is None:
        return T["txt1"]
    r = tdd / avg
    return GOOD if r <= 1.05 else WARN if r <= 1.20 else BAD


def bg_state(st):
    if st["bg"] is None:
        return "none"
    if st.get("age", 1) >= 12:
        return "stale"
    if st["bg"] < 3.0:   # URGENT_LOW sgv < 54 mg/dL (states.md)
        return "urgent"
    if st["bg"] < 3.9:
        return "low"
    if st["bg"] > 10.0:
        return "high"
    return "in"


def bg_color(state):
    return {"in": GOOD, "high": WARN, "low": BAD, "urgent": BAD, "stale": T["stale"], "none": T["txt3"]}[state]


def bolus_state(st):
    """Hint only; WidgetBolusActivity decides (flow §3/§8)."""
    if not st.get("buttons", True) or st.get("client"):
        return "gone"
    s = bg_state(st)
    if s in ("stale", "none", "low", "urgent") or st.get("noprofile") or st.get("pump_off") \
            or st.get("trend") == "DOWN2":
        return "dimmed"
    return "ready"


def motivation(st):
    """4x3 only. First match wins, never red."""
    t24 = st.get("tir24")
    if t24 is None:
        return "Zu wenig Daten", T["txt3"]
    capped = st.get("below24", 0) >= 4
    if math.floor(t24) >= 90 and not capped and st.get("streak", 0) >= 2:
        return f"Serie: {st['streak']} Tage ≥ 90 %", GOOD
    if math.floor(t24) >= 90 and not capped:
        return "Weiter so!", GOOD
    return "Ziel ≥ 90 %", T["txt3"]


# ---------------------------------------------------------------- building blocks
def card(c, w, h, r=24):
    c.rrect(0, 0, w, h, r, fill=A(T["card"], 230), outline=T["line"], width=1)


def header(c, st, x0, x1, yb, sp=13):
    """Row 1: status slot (or profile · Ziel) left, TextClock right."""
    st_txt = None
    if st.get("noprofile"):
        st_txt = ("Kein Profil", WARN)
    if st_txt:
        c.text(x0, yb, st_txt[0], sp, A(st_txt[1]), "Semibold")
    else:
        x = x0 + c.text(x0, yb, st["profile"], sp, A(T["txt1"]), "Semibold")
        x += c.text(x, yb, "  ·  ", sp, A(T["txt3"]))
        c.text(x, yb, "Ziel " + fmt(st["target"]), sp, A(T["txt2"]), "Medium")
    cw = c.text(x1, yb, st["clock"], sp, A(T["txt1"]), "Semibold", anchor="r")
    chip = None
    if st.get("loop_off"):
        chip = "Loop aus"
    if st.get("pump_off"):
        chip = "Pumpe getrennt"
    if chip:
        lw = c.tw(chip, 11, "Semibold") + 26
        lx = x1 - cw - 10 - lw
        c.rrect(lx, yb - 13.5, lw, 18, 9, fill=A(WARN, 34), outline=A(WARN, 160), width=1)
        pause_icon(c, lx + 8.5, yb - 4.5, 8, A(WARN))
        c.text(lx + 19.5, yb - 0.6, chip, 11, A(WARN), "Semibold")


def hero(c, st, x, yb, sp, asz, age_sp=12):
    """BG digits (fixed dp) + trend arrow + age line. Returns right edge of the block."""
    s = bg_state(st)
    col = bg_color(s)
    very = s == "stale" and st.get("age", 0) >= 60
    txt = "---" if s == "none" or very else fmt(st["bg"])
    if len(txt) >= 4:
        sp = sp * 52 / 60            # 4 characters ("12.8"): setTextViewTextSize 52 dp
    digits_col = T["txt2"] if s == "stale" else col
    bw = c.text(x - 2, yb, txt, sp, A(digits_col), "Bold")
    cap = sp * 0.705
    if s == "stale" and not very:
        c.line(x - 4, yb - cap * 0.48, x + bw + 1, yb - cap * 0.48, A(T["txt2"]), 2.6)
    ax = x - 2 + bw + 8
    if s not in ("stale", "none"):
        arrow(c, ax + asz / 2, yb - cap + asz / 2 - 1, asz, st.get("trend"), A(col))
    # age line, baseline-aligned with the digits; "TIEF" word / badge before it
    xx = ax
    if s == "low":   # word TIEF before the age, so low never relies on colour alone
        xx += c.text(xx, yb, "TIEF", age_sp, A(BAD), "Heavy") + 6
    if s == "urgent":  # filled badge
        bw2 = c.tw("TIEF", age_sp, "Heavy") + 10
        c.rrect(xx, yb - age_sp * 0.95, bw2, age_sp * 1.25, 4, fill=A(BAD))
        c.text(xx + 5, yb, "TIEF", age_sp, A((20, 8, 12)), "Heavy")
        xx += bw2 + 6
    if s == "none":
        c.text(ax, yb, "Keine Daten", age_sp, A(T["txt3"]), "Medium")
    elif s == "stale":
        age = st["age"]
        a = f"vor {age // 60} Std" if age >= 60 else f"vor {age}′"
        c.text(ax, yb, a, age_sp, A(BAD), "Semibold")
    else:
        age = st.get("age", 1)
        c.text(xx, yb, f"vor {age}′", age_sp, A(WARN if age >= 6 else T["txt2"]), "Medium")
    return ax + asz


def value_col(c, rx, yb, label, value, unit, vcol, sp, lab_sp=10):
    """Right-aligned label over value + unit (IOB / KH)."""
    uw = c.tw(" " + unit, sp * 0.6, "Semibold") if value != "--" else 0
    if value != "--":
        c.text(rx, yb, " " + unit, sp * 0.6, A(T["txt2"]), "Semibold", anchor="r")
    c.text(rx - uw, yb, value, sp, A(vcol), "Semibold", anchor="r")
    c.text(rx, yb - sp * 0.74 - 6, label, lab_sp, A(T["txt3"]), "Bold", anchor="r")


def iob_kh(st):
    if st.get("noprofile"):
        return ("--", T["txt3"]), ("--", T["txt3"])
    iob = (fmt(st["iob"], 2), T["ins"] if abs(st["iob"]) >= 0.005 else T["txt3"])
    kh = (f"{st['cob']:.0f}", T["carb"] if st["cob"] > 0 else T["txt3"])
    return iob, kh


def bar(c, x, y, w, pct, col, h=6, tick=True):
    """ClipDrawable bar: track + fill(level = pct*100) + 90 % goal tick (weighted LinearLayout)."""
    c.rrect(x, y, w, h, h / 2, fill=A(T["track"]))
    if pct is not None and pct > 0:
        fw = max(h, w * min(pct, 100) / 100)
        c.rrect(x, y, fw, h, h / 2, fill=A(col))
    if tick:
        tx = x + w * 0.9
        c.rrect(tx - 0.75, y - 2, 1.5, h + 4, 0.75, fill=A(T["txt1"], 235))


def dots(c, x, y, days, dia=6.0, gap=2.4, stale=False):
    """7 ImageViews (oval), tinted via setColorFilter; hollow = second drawable. Oldest left."""
    for i, d in enumerate(days):
        cx = x + dia / 2 + i * (dia + gap)
        if d is None:
            c.circle(cx, y + dia / 2, dia / 2 - 0.5, outline=A(T["txt3"]), width=1)
        else:
            pct, below = d
            col = T["txt2"] if stale else tir_color(pct, below)
            c.circle(cx, y + dia / 2, dia / 2, fill=A(col))


def bolus_button(c, x, y, w, h, amount, state, big=False):
    """FrameLayout(56x48 dp) with shape bg + TextView amount + drop/U row."""
    r = 14
    if state == "ready":
        c.rrect(x, y, w, h, r, fill=A(T["ball"], 41), outline=A(T["ball"]), width=1.6)
        tcol, ucol = A(T["ballTxt"]), A(T["ball"])
    else:
        c.rrect(x, y, w, h, r, fill=A((255, 255, 255), 6))
        dashed_rrect(c, x + 0.7, y + 0.7, w - 1.4, h - 1.4, r - 0.7, A(T["txt3"], 200), 1.4)
        tcol, ucol = A(T["txt3"]), A(T["txt3"])
        c.line(x + w * 0.16, y + h * 0.84, x + w * 0.84, y + h * 0.16, A(T["txt3"], 90), 1.3)
    if big:
        aw = c.tw("+" + amount, 17, "Bold")
        uw = c.tw("U", 11, "Bold") + 13
        tx = x + (w - aw - 6 - uw) / 2
        c.text(tx, y + h / 2 + 6, "+" + amount, 17, tcol, "Bold")
        drop(c, tx + aw + 10, y + h / 2 + 0.5, 9, ucol)
        c.text(tx + aw + 16, y + h / 2 + 6, "U", 11, ucol, "Bold")
    else:
        c.text(x + w / 2, y + 23.5, "+" + amount, 16, tcol, "Bold", anchor="m")
        uw = c.tw("U", 10, "Bold")
        drop(c, x + w / 2 - uw / 2 - 2.5, y + 34.6, 8, ucol)
        c.text(x + w / 2 - uw / 2 + 3, y + 38.6, "U", 10, ucol, "Bold")


def stat_cells(c, st, x, y, w, h, big=False, with_week=True):
    """Stats tray: TIR 24 h (bar) | TIR 7 Tage (dots) | Insulin 24 h (Ø)."""
    c.rrect(x, y, w, h, 14, fill=A(T["tray"], 230))
    stale = bg_state(st) in ("stale", "none")
    pad = 10
    inner = w - 2 * pad
    widths = [0.34, 0.33, 0.33] if with_week else [0.5, 0, 0.5]
    vsp, lsp, usp = (22, 10.5, 12) if big else (18, 9.5, 10.5)
    hb, vb, gb = (y + 17, y + 41, y + 49) if big else (y + 15.5, y + 35.5, y + 42)
    cx = x + pad

    def label(xx, s, extra=None):
        c.text(xx, hb, s, lsp, A(T["txt2"]), "Semibold")

    def value(xx, txt, unit, col):
        vw = c.text(xx, vb, txt, vsp, A(col), "Bold")
        if unit:
            vw += 1.5 + c.text(xx + vw + 1.5, vb, unit, usp, A(col), "Semibold")
        return vw

    # TIR 24 h
    cw = inner * widths[0]
    t24, b24 = st.get("tir24"), st.get("below24", 0)
    col = T["txt2"] if stale and t24 is not None else tir_color(t24, b24)
    label(cx, "TIR 24 h")
    if t24 is None:
        value(cx, "--", None, T["txt3"])
        bar(c, cx, gb, cw - 10, None, col)
    else:
        vw = value(cx, f"{math.floor(t24)}", "%", col)
        if b24 >= 4:
            # hypo guard explains itself: red "5% tief" (time below 3.9). The 4x2 cell is ~63 dp wide, so the
            # text takes the bar's row (the bar is GONE in this state; the value colour already says "capped").
            c.text(cx, gb + 3.5, f"{b24:.0f}% tief", lsp, A(T["txt2"] if stale else BAD), "Bold")
        else:
            bar(c, cx, gb, cw - 10, t24, col)
    cx += cw
    # TIR 7 Tage
    if with_week:
        cw = inner * widths[1]
        t7, b7 = st.get("tir7"), st.get("below7", 0)
        col = T["txt2"] if stale and t7 is not None else tir_color(t7, b7)
        label(cx, "TIR 7 Tage")
        if t7 is None:
            value(cx, "--", None, T["txt3"])
            dots(c, cx, gb - 0.5, [None] * 7)
        else:
            value(cx, f"{math.floor(t7)}", "%", col)
            dots(c, cx, gb - 0.5, st["days"], stale=stale)
        cx += cw
    # Insulin 24 h
    cw = inner * widths[2]
    tdd, avg = st.get("tdd"), st.get("tdd_avg")
    col = T["txt2"] if stale and tdd is not None else tdd_color(tdd, avg)
    label(cx, "Insulin 24 h")
    if tdd is None:
        value(cx, "--", None, T["txt3"])
    else:
        value(cx, fmt(tdd), "U", col)
        if avg is not None:
            c.text(cx, gb + (6.5 if not big else 7.5), f"Ø {fmt(avg)}", lsp, A(T["txt3"]), "Semibold")


# ---------------------------------------------------------------- sizes
def widget_4x2(st, w=360, h=172):
    c = Canvas(w, h)
    card(c, w, h)
    L, R = 16, w - 16
    header(c, st, L, R, 28)
    hero(c, st, L, 92, 60, 26)
    (iv, ic), (kv, kc) = iob_kh(st)
    value_col(c, R, 92, "KH", kv, "g", kc, 22)
    value_col(c, R - 76, 92, "IOB", iv, "U", ic, 22)
    bs = bolus_state(st)
    ty, th = 106, 52
    if bs == "gone":
        stat_cells(c, st, L - 4, ty, R - L + 8, th)
    else:
        bw, bh, gap = 52, 48, 8
        b2 = R - bw
        b1 = b2 - gap - bw
        stat_cells(c, st, L - 4, ty, b1 - 10 - (L - 4), th)
        bolus_button(c, b1, ty + 2, bw, bh, fmt(0.5), bs)
        bolus_button(c, b2, ty + 2, bw, bh, fmt(1.0), bs)
    return c


def widget_4x1(st, w=360, h=84):
    c = Canvas(w, h)
    card(c, w, h, 22)
    L, R = 16, w - 16
    yb = 58
    hero(c, st, L, yb, 46, 22, age_sp=11)
    (iv, ic), (kv, kc) = iob_kh(st)
    # TIR 24 h mini cell at the right
    t24, b24 = st.get("tir24"), st.get("below24", 0)
    stale = bg_state(st) in ("stale", "none")
    col = T["txt2"] if stale else tir_color(t24, b24)
    cw = 62
    cx = R - cw
    c.text(cx, 32, "TIR 24 h", 9.5, A(T["txt2"]), "Semibold")
    vw = c.text(cx, 54, f"{math.floor(t24)}" if t24 is not None else "--", 20, A(col), "Bold")
    c.text(cx + vw + 2, 54, "%", 11, A(col), "Semibold")
    bar(c, cx, 61, cw, t24, col, h=5)
    value_col(c, cx - 14, yb, "KH", kv, "g", kc, 20, 9.5)
    value_col(c, cx - 14 - 66, yb, "IOB", iv, "U", ic, 20, 9.5)
    return c


WEEKDAYS = ["Do", "Fr", "Sa", "So", "Mo", "Di", "Mi"]


def widget_4x3(st, w=360, h=284):
    c = Canvas(w, h)
    card(c, w, h)
    L, R = 16, w - 16
    header(c, st, L, R, 28)
    hero(c, st, L, 100, 72, 30, age_sp=13)
    (iv, ic), (kv, kc) = iob_kh(st)
    value_col(c, R, 100, "KH", kv, "g", kc, 26, 10.5)
    value_col(c, R - 90, 100, "IOB", iv, "U", ic, 26, 10.5)
    # stats tray, full width, two columns
    ty, th = 112, 104
    x, wt = L - 4, R - L + 8
    c.rrect(x, ty, wt, th, 14, fill=A(T["tray"], 230))
    stale = bg_state(st) in ("stale", "none")
    pad = 12
    # left column: TIR 24 h and Insulin 24 h stacked
    lx = x + pad
    t24, b24 = st["tir24"], st.get("below24", 0)
    col = T["txt2"] if stale else tir_color(t24, b24)
    c.text(lx, ty + 18, "TIR 24 h", 10.5, A(T["txt2"]), "Semibold")
    vw = c.text(lx, ty + 42, f"{math.floor(t24)}", 24, A(col), "Bold")
    c.text(lx + vw + 2, ty + 42, "%", 12.5, A(col), "Semibold")
    bar(c, lx, ty + 50, 118, t24, col, h=7)
    tdd, avg = st["tdd"], st.get("tdd_avg")
    tcol = T["txt2"] if stale else tdd_color(tdd, avg)
    c.text(lx, ty + 74, "Insulin 24 h", 10.5, A(T["txt2"]), "Semibold")
    vw = c.text(lx, ty + 94, fmt(tdd), 20, A(tcol), "Bold")
    vw += c.text(lx + vw + 2, ty + 94, "U", 11.5, A(tcol), "Semibold") + 2
    if avg is not None:
        c.text(lx + vw + 10, ty + 94, f"Ø {fmt(avg)}", 11, A(T["txt3"]), "Semibold")
    # divider
    dx = x + 150
    c.line(dx, ty + 12, dx, ty + th - 12, A((255, 255, 255), 18), 1)
    # right column: TIR 7 Tage + week bars + motivation
    rx = dx + 14
    rw = x + wt - pad - rx
    t7, b7 = st["tir7"], st.get("below7", 0)
    col7 = T["txt2"] if stale else tir_color(t7, b7)
    c.text(rx, ty + 18, "TIR 7 Tage", 10.5, A(T["txt2"]), "Semibold")
    c.text(rx + rw, ty + 18, f"{math.floor(t7)} %", 13, A(col7), "Bold", anchor="r")
    # week bars: 7 vertical ClipDrawables, scale 50..100 %, goal line at 90 %
    by0, bh = ty + 27, 36
    n = 7
    bwid = 14
    gap = (rw - n * bwid) / (n - 1)
    gy = by0 + bh * (1 - (90 - 50) / 50)
    for i, d in enumerate(st["days"]):
        bx = rx + i * (bwid + gap)
        c.rrect(bx, by0, bwid, bh, 4, fill=A(T["track"]))
        if d is not None:
            pct, below = d
            hh = bh * max(0.06, min(1, (pct - 50) / 50))
            c.rrect(bx, by0 + bh - hh, bwid, hh, 4, fill=A(T["txt2"] if stale else tir_color(pct, below)))
        else:
            dashed_rrect(c, bx + 0.6, by0 + 0.6, bwid - 1.2, bh - 1.2, 3.4, A(T["txt3"]), 1)
        c.text(bx + bwid / 2, by0 + bh + 11, WEEKDAYS[i], 9, A(T["txt3"]), "Semibold", anchor="m")
    # 90 % goal line (a 1 dp View placed with layout weights 40/10)
    c.line(rx - 3, gy, rx + rw + 3, gy, A(T["txt1"], 150), 1)
    c.text(rx + rw + 2, gy - 3, "", 8, A(T["txt3"]))
    mt, mc = motivation(st)
    c.text(rx, ty + 94, mt, 11, A(mc), "Semibold")
    # button row
    bs = bolus_state(st)
    if bs != "gone":
        by = ty + th + 10
        bw, bh = 80, 44
        b2 = R - bw
        b1 = b2 - 10 - bw
        c.text(L, by + bh / 2 + 4.5, "Bolus · Bestätigung in AAPS", 11.5, A(T["txt3"]), "Medium")
        bolus_button(c, b1, by, bw, bh, fmt(0.5), bs, big=True)
        bolus_button(c, b2, by, bw, bh, fmt(1.0), bs, big=True)
    return c


# ---------------------------------------------------------------- wallpaper + compose
def wallpaper(wpx, hpx, seed=0):
    base = Image.new("RGB", (wpx, hpx), (10, 14, 26))
    glow = Image.new("RGB", (wpx, hpx), (0, 0, 0))
    g = ImageDraw.Draw(glow)
    blobs = [
        [(0.10, 0.05, 0.55, (42, 70, 120)), (0.95, 0.95, 0.65, (70, 36, 96)), (0.75, 0.15, 0.35, (20, 86, 96))],
        [(0.85, 0.05, 0.55, (90, 40, 70)), (0.05, 0.9, 0.6, (24, 64, 110)), (0.5, 0.5, 0.3, (30, 30, 60))],
    ][seed % 2]
    for fx, fy, fr, col in blobs:
        r = fr * max(wpx, hpx)
        g.ellipse([fx * wpx - r, fy * hpx - r, fx * wpx + r, fy * hpx + r], fill=col)
    glow = glow.filter(ImageFilter.GaussianBlur(max(wpx, hpx) * 0.18))
    return Image.blend(base, glow, 0.85).convert("RGBA")


def compose(c, name, caption, seed=0, margin=36):
    wd = c.img.resize((round(c.w * D), round(c.h * D)), Image.LANCZOS)
    W = max(1080, wd.width + 2 * margin)
    H = wd.height + 2 * margin + 64
    bg = wallpaper(W, H, seed)
    # launcher drop shadow
    sh = Image.new("RGBA", bg.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(sh)
    x0, y0 = (W - wd.width) // 2, margin
    sd.rounded_rectangle([x0, y0 + 10, x0 + wd.width, y0 + wd.height + 10], radius=round(24 * D), fill=(0, 0, 0, 120))
    sh = sh.filter(ImageFilter.GaussianBlur(22))
    bg = Image.alpha_composite(bg, sh)
    bg.alpha_composite(wd, (x0, y0))
    d = ImageDraw.Draw(bg)
    f = ImageFont.truetype(SFNS, 30)
    f.set_variation_by_name("Medium")
    d.text((W / 2, H - 40), caption, font=f, fill=(225, 230, 240, 230), anchor="ms")
    p = os.path.join(OUT, name)
    bg.convert("RGB").save(p, optimize=True)
    return p


# ---------------------------------------------------------------- bolus confirm screen (in the app)
def confirm_screen(name, blocked=False):
    Wd, Hd = 384, 560      # crop of the 384 x 832 dp S24 screen around the dialog
    base = wallpaper(round(Wd * D), round(Hd * D), 1)
    dim = Image.new("RGBA", base.size, (0, 0, 0, 150))
    base = Image.alpha_composite(base.filter(ImageFilter.GaussianBlur(18)), dim)
    c = Canvas(Wd, Hd)
    dw, dh = 328, 456 if not blocked else 290
    x, y = (Wd - dw) / 2, (Hd - dh) / 2 - 6
    c.rrect(x, y, dw, dh, 28, fill=A((24, 27, 38)), outline=A((255, 255, 255), 16), width=1)
    p = 24
    lx, rx = x + p, x + dw - p
    # header: drop in a ball tint + title
    c.circle(lx + 18, y + 40, 18, fill=A(T["ball"], 46), outline=A(T["ball"]), width=1.5)
    drop(c, lx + 18, y + 40, 16, A(T["ballTxt"]))
    c.text(lx + 48, y + 36, "Bolus " + fmt(0.5) + " U" if not blocked else "Bolus " + fmt(0.5) + " U", 24, A(T["txt1"]), "Bold")
    c.text(lx + 48, y + 55, "vom Widget · bitte bestätigen" if not blocked else "vom Widget", 12.5, A(T["txt2"]), "Medium")
    if blocked:
        # amount struck through
        tw = c.tw("Bolus " + fmt(0.5) + " U", 24, "Bold")
        c.line(lx + 46, y + 29.5, lx + 50 + tw, y + 29.5, A(BAD), 2.2)
        cy = y + 80
        c.rrect(lx, cy, dw - 2 * p, 120, 16, fill=A(BAD, 30), outline=A(BAD, 150), width=1.2)
        c.text(lx + 16, cy + 30, "Glukose tief", 18, A(BAD), "Bold")
        c.text(lx + 16, cy + 62, fmt(3.4), 30, A(BAD), "Bold")
        tw2 = c.tw(fmt(3.4), 30, "Bold")
        arrow(c, lx + 16 + tw2 + 18, cy + 51, 20, "DOWN45", A(BAD))
        c.text(lx + 16 + tw2 + 34, cy + 62, "mmol/L · vor 1′", 13, A(T["txt2"]), "Medium")
        c.text(lx + 16, cy + 94, "Unter 3.9 gibt das Widget keinen Bolus ab.", 12.5, A(T["txt1"]), "Medium")
        c.text(lx + 16, cy + 110, "Nichts abgegeben.", 12.5, A(T["txt2"]), "Medium")
        by = y + dh - 24 - 48
        c.rrect(lx, by, dw - 2 * p, 48, 24, fill=A((255, 255, 255), 20))
        c.text(x + dw / 2, by + 30, "Schliessen", 15, A(T["txt1"]), "Semibold", anchor="m")
        return _finish_confirm(base, c, name)
    # rows
    ry = y + 84
    rows = [
        ("Glukose", None),
        ("Wirkung", None),
        ("IOB", None),
        ("KH gedeckt", None),
    ]
    rh = 52
    for i in range(4):
        yy = ry + i * rh
        c.rrect(lx, yy, dw - 2 * p, rh - 6, 12, fill=A((255, 255, 255), 9))
    # row 1: Glukose 6.5 → · vor 1′
    yb = ry + 29
    c.text(lx + 14, yb, "Glukose", 13, A(T["txt2"]), "Medium")
    w1 = c.text(rx - 14, yb, "vor 1′", 12.5, A(T["txt3"]), "Medium", anchor="r")
    arrow(c, rx - 14 - w1 - 16, yb - 6.5, 16, "FLAT", A(GOOD))
    c.text(rx - 14 - w1 - 28, yb + 1, fmt(6.5), 20, A(GOOD), "Bold", anchor="r")
    # row 2: ≈ −1.2 → ≈ 5.3
    yb = ry + rh + 29
    c.text(lx + 14, yb, "Wirkung", 13, A(T["txt2"]), "Medium")
    s2 = "≈ " + fmt(5.3)
    w2 = c.text(rx - 14, yb + 1, s2, 20, A(T["txt1"]), "Bold", anchor="r")
    c.text(rx - 14 - w2 - 8, yb, "≈ −" + fmt(1.2) + "  →", 13, A(T["txt2"]), "Semibold", anchor="r")
    # row 3: IOB 3.85 → 4.35 U
    yb = ry + 2 * rh + 29
    c.text(lx + 14, yb, "IOB", 13, A(T["txt2"]), "Medium")
    w3 = c.text(rx - 14, yb + 1, fmt(4.35, 2) + " U", 20, A(T["ins"]), "Bold", anchor="r")
    c.text(rx - 14 - w3 - 8, yb, fmt(3.85, 2) + "  →", 13, A(T["txt2"]), "Semibold", anchor="r")
    # row 4: KH gedeckt ≈ 5 g (dose x IC, as on the approved watch confirm)
    yb = ry + 3 * rh + 29
    c.text(lx + 14, yb, "KH gedeckt", 13, A(T["txt2"]), "Medium")
    c.text(rx - 14, yb + 1, "≈ 5 g", 20, A(T["carb"]), "Bold", anchor="r")
    # footnote
    fy = ry + 4 * rh + 14
    c.text(lx + 2, fy, "≈ nur Anzeige: Dosis × ISF " + fmt(2.4) + " / IC 10 (Profil)", 11.5, A(T["txt3"]), "Medium")
    # warning pill example (amber, non-blocking)
    py = fy + 12
    pt = "Letzter Bolus " + fmt(0.5) + " U vor 9′"
    pw = c.tw(pt, 12, "Semibold") + 30
    c.rrect(lx, py, pw, 24, 12, fill=A(WARN, 30), outline=A(WARN, 140), width=1)
    c.circle(lx + 12, py + 12, 3, fill=A(WARN))
    c.text(lx + 21, py + 16.5, pt, 12, A(WARN), "Semibold")
    # buttons: Abbrechen (left, outline) | 0.5 U abgeben (indigo, input-locked 1 s)
    by = y + dh - 24 - 48 - 20
    bw = (dw - 2 * p - 10) / 2
    c.rrect(lx, by, bw, 48, 24, fill=A((255, 255, 255), 16), outline=A((255, 255, 255), 40), width=1)
    c.text(lx + bw / 2, by + 30, "Abbrechen", 15, A(T["txt1"]), "Semibold", anchor="m")
    c.rrect(lx + bw + 10, by, bw, 48, 24, fill=A((92, 108, 240)))
    c.text(lx + bw + 10 + bw / 2, by + 30, fmt(0.5) + " U abgeben", 15, A((255, 255, 255)), "Bold", anchor="m")
    c.text(x + dw / 2, y + dh - 16, "Läuft ab in 52 s", 11.5, A(T["txt3"]), "Medium", anchor="m")
    return _finish_confirm(base, c, name)


def _finish_confirm(base, c, name):
    layer = c.img.resize(base.size, Image.LANCZOS)
    out = Image.alpha_composite(base, layer)
    p = os.path.join(OUT, name)
    out.convert("RGB").save(p, optimize=True)
    return p


# ---------------------------------------------------------------- scenarios
def S(**kw):
    st = dict(profile="Profil", target=5.0, clock="14:07", bg=6.5, trend="FLAT", age=1,
              iob=3.85, cob=25, tir24=93.4, below24=1.2, tir7=91.6, below7=1.8,
              days=[(92, 1), (95, 1), (88, 2), (91, 1), (89, 1), (94, 1), (93, 1)],
              streak=2, tdd=34.2, tdd_avg=36.1, buttons=True)  # last two days 94, 93 >= 90 -> "Serie: 2 Tage"
    st.update(kw)
    return st


SCEN = {
    "normal": S(),
    "high_rising": S(bg=12.8, trend="UP45", age=2, iob=5.10, cob=48, tir24=86.9, below24=0.6, tdd=40.1,
                     clock="13:22", streak=0),
    "low_falling": S(bg=3.4, trend="DOWN45", age=1, iob=0.42, cob=0, tir24=91.3, below24=5.4, tdd=31.8,
                     clock="16:48", streak=0),
    "stale": S(bg=6.8, trend="FLAT", age=17, clock="09:31"),
    "bad_day": S(bg=9.1, trend="UP45", iob=2.20, cob=0, tir24=72.6, below24=2.1, tir7=84.3, below7=2.4,
                 days=[(88, 1), (81, 2), (92, 1), (76, 3), (85, 1), (90, 2), (78, 2)],
                 tdd=46.0, tdd_avg=36.1, streak=0, clock="22:14"),
    "loop_off": S(loop_off=True, iob=1.20, cob=0, clock="11:05"),
    "buttons_off": S(buttons=False),
}


def sheet(paths, name, cols=2):
    """Contact sheet; each row is as tall as its tallest render."""
    ims = [Image.open(p) for p in paths]
    w = max(i.width for i in ims)
    rows = [ims[i:i + cols] for i in range(0, len(ims), cols)]
    hs = [max(i.height for i in r) for r in rows]
    out = Image.new("RGB", (w * cols, sum(hs)), (8, 10, 16))
    y = 0
    for r, h in zip(rows, hs):
        for k, im in enumerate(r):
            out.paste(im, (k * w + (w - im.width) // 2, y + (h - im.height) // 2))
        y += h
    out.save(os.path.join(OUT, name), optimize=True)


def main():
    made = []
    made.append(compose(widget_4x2(SCEN["normal"]), "final_4x2_normal.png", "4x2 · im Ziel"))
    made.append(compose(widget_4x2(SCEN["high_rising"]), "final_4x2_high_rising.png", "4x2 · hoch, steigend", 1))
    made.append(compose(widget_4x2(SCEN["low_falling"]), "final_4x2_low_falling.png", "4x2 · tief, fallend (Knöpfe gesperrt, Hypo-Bremse)"))
    made.append(compose(widget_4x2(SCEN["stale"]), "final_4x2_stale.png", "4x2 · keine neuen Daten seit 17′", 1))
    made.append(compose(widget_4x2(SCEN["bad_day"]), "final_4x2_bad_day.png", "4x2 · schlechter Tag"))
    made.append(compose(widget_4x2(SCEN["loop_off"]), "final_4x2_loop_off.png", "4x2 · Loop aus (Knöpfe bleiben aktiv)", 1))
    made.append(compose(widget_4x2(SCEN["buttons_off"]), "final_4x2_buttons_off.png", "4x2 · Standard: Bolus-Knöpfe aus"))
    made.append(compose(widget_4x1(SCEN["normal"]), "final_4x1_compact.png", "4x1 · kompakt (ohne Knöpfe)", 1))
    made.append(compose(widget_4x3(SCEN["normal"]), "final_4x3_large.png", "4x3 · gross, mit Wochenbalken"))
    made.append(confirm_screen("final_confirm.png"))
    made.append(confirm_screen("final_confirm_blocked.png", blocked=True))
    sheet(made[:9], "final_sheet.png")
    for p in made:
        print(p)


if __name__ == "__main__":
    main()
