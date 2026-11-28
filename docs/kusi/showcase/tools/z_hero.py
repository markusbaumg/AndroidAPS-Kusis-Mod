"""Assembly step Z of the README showcase: the hero image (see docs/kusi/showcase/README.md).

    python3 -I docs/kusi/showcase/tools/z_hero.py <rawdir> <outdir>

<rawdir> is the parent of the batch folders and holds, all with the synthetic story of docs/kusi/showcase/README.md:
  A/hero_home_screen_en.png          the composed home screen of A1 (real widget render, profile "Default")
  B/<face>/show_hero_s1_en.png       Halo, Glass and Orbit at the same moment (WatchfaceRenderHarness): the watch in
                                     English, the numbers as a comma phone formats them (6,4), like the widget
Writes hero.webp (1600 x 900) into <outdir>. The phone is shown large and cut by the bottom edge, so the glass widget
reads at README width; the watches have no straps. No text except the provenance footnote.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kstyle as K  # noqa: E402
from PIL import Image  # noqa: E402

RAW, OUT = sys.argv[1], sys.argv[2]
W, H = 1600, 900


def load(rel):
    return Image.open(os.path.join(RAW, rel)).convert("RGBA")


def place_watch(img, face, diameter, centre):
    """A cased watch without straps whose round case is centred on `centre` (the crowns stick out to the right)."""
    dev = K.watch(face, diameter, straps=False)
    outer = diameter + 2 * (int(diameter * 0.075) + max(2, int(diameter * 0.012)))
    K.place(img, dev, (centre[0] - outer // 2, centre[1] - outer // 2))
    return outer


def main():
    img = K.stage(W, H)

    # the phone, large, its lower part cut by the stage edge (the widget sits in the upper part of the screen)
    phone = K.phone(load("A/hero_home_screen_en.png"), 1360)
    px, py = 80, 58
    K.place(img, phone, (px, py))

    # Halo, large, overlapping the phone's right edge below the widget; Glass and Orbit smaller, to the right
    right = px + phone.width
    place_watch(img, load("B/glass/show_hero_s1_en.png"), 256, (1205, 250))
    place_watch(img, load("B/orbit/show_hero_s1_en.png"), 256, (1398, 630))
    place_watch(img, load("B/halo/show_hero_s1_en.png"), 360, (right + 171, 662))

    K.footnote(img, "Rendered from the real code · synthetic data")
    # the phone's shadow reaches the bottom-left corner: keep everything inside the rounded card
    K.save_webp(K.round_corners(img, K.RADIUS), os.path.join(OUT, "hero.webp"))


if __name__ == "__main__":
    main()
