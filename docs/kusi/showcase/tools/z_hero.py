"""Assembly step Z of the README showcase: the hero image (see docs/kusi/showcase/README.md).

    python3 -I docs/kusi/showcase/tools/z_hero.py <rawdir> [OUT]

One synthetic moment on four devices, Thursday 26 November 2026, 14:27: 6,4 steady, +0,1, read 1 min ago, loop 1 min
ago, IOB 1,25 U, COB 12 g. Calm home leads (the largest, first), then the home widget on a phone home screen, the
lock-screen widget on a phone lock screen, then the Halo, Glass and Orbit watch faces. <rawdir> is the parent of the
batch folders and holds:

  H/calm_halo_s1_en.png          Calm home, design Halo, at that moment (CalmRedesignRenderTest, "README hero")
  A/home_en_S1_406x207_dusk.png  the home widget, S1 (ShowcaseRenderTest)
  A/lock_en_S1_192x99_dusk.png   the lock-screen widget, S1, LockStar's 192 x 99 dp slot (ShowcaseRenderTest)
  B/<face>/show_hero_s1_en.png   Halo, Glass and Orbit, S1 (WatchfaceRenderHarness): the watch in English, the
                                 numbers as a comma phone formats them (6,4), like the widget and Calm home

OUT defaults to docs/kusi/img; writes hero.webp. Calm home is shown like a phone screenshot (calm_home_images.py),
the widgets on the shared home and lock screens (kstyle.home_screen, kstyle.lock_screen), the watches without
straps. Every status bar, lock-screen clock and watch says 14:27. Nothing is drawn over the renders' pixels. Pillow
only, no absolute paths.
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import calm_home_images as C  # noqa: E402
import kstyle as K  # noqa: E402

from PIL import Image  # noqa: E402

OUT_DEFAULT = os.path.join(C.ROOT, "docs", "kusi", "img")

W = K.W_FULL
TOP = 44                     # top of the Calm home phone
CALM_H = 760                 # Calm home phone height: the largest device
WIDGET_H = 580               # home and lock screen phone height, bottom on Calm home's: clearly below Calm home
HALO_D, SMALL_D = 250, 160   # watch face diameters: Halo, then Glass and Orbit
WATCH_GAP = 16               # between Halo and the two below it, and between those two
CAPTION = ((32, "Medium"), (23, "Regular"), 31)    # caption type: title, descriptor, line pitch (calm_home_images)
CAPTION_W = 330              # widest caption line before it wraps
CAPTIONS = [                 # title, descriptor: one per device group, left to right
    ("Calm home", "start screen, Halo design"),
    ("Home widget", "AAPS kusi"),
    ("Lock screen", "LockStar widget"),
    ("Watch faces", "Halo, Glass and Orbit"),
]


def raw(rawdir, rel):
    path = os.path.join(rawdir, rel)
    if not os.path.isfile(path):
        raise SystemExit(f"{path}: render not found (see the module docstring for what makes it)")
    return path


def watch_outer(d):
    """The round case's diameter of K.watch(face, d) (the crowns stick out to the right of it)."""
    return d + 2 * (int(d * 0.075) + max(2, int(d * 0.012)))


def place_watch(img, face_path, d, centre):
    """A cased watch without straps, its round case centred on `centre`."""
    dev = K.watch(Image.open(face_path).convert("RGBA"), d, straps=False)
    outer = watch_outer(d)
    K.place(img, dev, (centre[0] - outer / 2, centre[1] - outer / 2))
    return outer


def main(argv=None):
    argv = sys.argv[1:] if argv is None else argv
    if not argv or argv[0] in ("-h", "--help"):
        raise SystemExit(__doc__)
    rawdir = argv[0]
    out = argv[1] if len(argv) > 1 else OUT_DEFAULT
    calm = raw(rawdir, "H/calm_halo_s1_en.png")
    widget = raw(rawdir, "A/home_en_S1_406x207_dusk.png")
    lock = raw(rawdir, "A/lock_en_S1_192x99_dusk.png")
    faces = {f: raw(rawdir, f"B/{f}/show_hero_s1_en.png") for f in ("halo", "glass", "orbit")}

    t = CAPTION
    lines = [C.caption_lines(title, sub, CAPTION_W, "hero", t) for title, sub in CAPTIONS]
    cap_y = TOP + CALM_H + 24
    H = cap_y + C.caption_height(max(len(x) for x in lines), t) + 74    # the footnote's line below the captions
    img = K.stage(W, H)

    dev = C.phone(calm, CALM_H, clock=K.SHOW_TIME)
    wdev = K.phone(K.home_screen(Image.open(widget).convert("RGBA"), "dusk"), WIDGET_H)
    ldev = K.phone(K.lock_screen(Image.open(lock).convert("RGBA"), "dusk", "en"), WIDGET_H)
    halo_outer, small_outer = watch_outer(HALO_D), watch_outer(SMALL_D)
    crown = int(small_outer * 0.03)                   # the crowns stick out to the right of the case
    watches_w = 2 * small_outer + WATCH_GAP + crown
    # the row centred: the same margin left and right, the same gap between the four groups
    gap = (W - 2 * (K.PAD + 12) - dev.width - wdev.width - ldev.width - watches_w) / 3
    bottom = TOP + CALM_H

    # 1 Calm home, the lead: the largest device, first
    x1 = K.PAD + 12
    K.place(img, dev, (x1, TOP))
    centres = [x1 + dev.width / 2]

    # 2 the home widget: a smaller phone, its bottom on the same line
    x2 = x1 + dev.width + gap
    K.place(img, wdev, (x2, bottom - WIDGET_H))
    centres.append(x2 + wdev.width / 2)

    # 3 the lock-screen widget: a phone of the same size, its bottom on the same line
    x3 = x2 + wdev.width + gap
    K.place(img, ldev, (x3, bottom - WIDGET_H))
    centres.append(x3 + ldev.width / 2)

    # 4 the watch faces, the smallest group, its bottom on the same line: Halo on top, Glass and Orbit below it
    cx = x3 + ldev.width + gap + (watches_w - crown) / 2
    halo_cy = bottom - small_outer - WATCH_GAP - halo_outer / 2
    small_cy = bottom - small_outer / 2
    dx = (small_outer + WATCH_GAP) / 2
    place_watch(img, faces["halo"], HALO_D, (cx, halo_cy))
    place_watch(img, faces["glass"], SMALL_D, (cx - dx, small_cy))
    place_watch(img, faces["orbit"], SMALL_D, (cx + dx, small_cy))
    centres.append(cx)
    print(f"hero: groups {dev.width}, {wdev.width}, {ldev.width}, {watches_w} px wide, {gap:.0f} px apart")

    for c, (title, _), ls in zip(centres, CAPTIONS, lines):
        C.caption(img, round(c), cap_y, title, ls, t)
    K.footnote(img, K.FOOT_CODE)
    K.save_webp(img, os.path.join(out, "hero.webp"), qualities=C.QUALITIES)


if __name__ == "__main__":
    main()
