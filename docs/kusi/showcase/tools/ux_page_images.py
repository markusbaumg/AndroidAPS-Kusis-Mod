"""Images of the UI/UX page (docs/kusi/UX_IMPROVEMENTS.md): Calm home's sheets, words and guards in the current look.

    python3 -I docs/kusi/showcase/tools/ux_page_images.py RENDERS [OUT] [--only sheets,words,views,guards] [--stamp TEXT]

RENDERS  the output folder of CalmShipRenderTest's "776 dp English dark font 1,0 - every screen" (frames named
         776_en_<theme>_f100_<screen>.png). Raw renders stay outside the repository.
OUT      default docs/kusi/img. Writes, all four by default:
           ux-calm-home-sheets.webp  behind the buttons: the Insulin menu, Target, More and Glance
           ux-calm-home-words.webp   states said in words: loop paused, pod not reached, a running bolus, frozen readings
           ux-calm-home-views.webp   one level away: the loop status sheet, the 12 h curve, the legend, In range 24 h
           ux-safety-guards.webp     guards: old glucose, a target in a low, More while paused, a client phone

All frames are the Family design (the default), 384 x 776 dp at 2 px per dp: the app's real Compose screens rendered
with Robolectric from synthetic fixtures (ShipFixtures). Each frame is put on a phone screen with a generic status bar
and the gesture pill, exactly as calm_home_images.py does (its functions are reused); nothing is drawn over the app's
pixels. The captions repeat a few words of the renders: read them again when the fixtures change.

Re-run:
    ./gradlew :kusi:calmhome:testDebugUnitTest --tests '*CalmShipRenderTest*776 dp English dark font 1,0*' \\
        -Pkusi.calmhome.renderDir=$RAW/ship --rerun
    python3 -I docs/kusi/showcase/tools/ux_page_images.py $RAW/ship docs/kusi/img
"""
import argparse
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import kstyle as K  # noqa: E402
import calm_home_images as C  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, "..", "..", "..", ".."))
OUT_DEFAULT = os.path.join(ROOT, "docs", "kusi", "img")

# each image: file name and its frames as (render file name, title, descriptor, clock or None for the fixture's own)
# "\n" breaks the descriptor's line. The clock is the fixtures' "now": 14:32, 03:12 for night frames (from the file
# name), 07:30 for the 12 h view (ShipFixtures "10_curve_12h_night", drawn in the dark palette, not at night).
IMAGES = {
    "sheets": ("ux-calm-home-sheets.webp", [
        ("776_en_dark_f100_06a_insulin_menu", "Insulin", "Calculator or Any amount:\nthe AAPS dialogs", None),
        ("776_en_dark_f100_07_target_sheet", "Target", "your presets in their order,\none AAPS confirm", None),
        ("776_en_dark_f100_08_more", "More", "everything else,\none level away", None),
        ("776_en_dark_f100_09_glance", "Glance", "a tap on the number:\nthe last loop run", None),
    ]),
    "words": ("ux-calm-home-words.webp", [
        ("776_en_dark_f100_05b_loop_paused", "Loop paused", "normal basal continues,\nno SMB or temp basal", None),
        ("776_en_dark_f100_05e_pump_not_reached", "Pod not reached", "what the pod runs\nmeanwhile", None),
        ("776_en_dark_f100_06c_bolus_running", "Bolus running", "Stop in one tap", None),
        ("776_en_dark_f100_01q_bg_flat", "Readings look frozen", "grey, no arrow,\nfingerstick first", None),
    ]),
    "views": ("ux-calm-home-views.webp", [
        ("776_en_dark_f100_11_loop_sheet", "Loop status", "a tap on the Loop segment", None),
        ("776_en_dark_f100_10_curve_12h_night", "12 h curve", "a double tap on the curve", "07:30"),
        ("776_en_dark_f100_12b_legend", "What the marks mean", "every mark of the curve", None),
        ("776_en_dark_f100_01h_in_range_24h", "In range 24 h", "an optional line,\noff by default", None),
    ]),
    "guards": ("ux-safety-guards.webp", [
        ("776_en_dark_f100_06f_insulin_menu_dialogs_only", "Old glucose", "AAPS dialogs only,\nwith the reason", None),
        ("776_en_dark_f100_03d_target_sheet_low_locked", "Target in a low", "presets that lower\nthe target are locked", None),
        ("776_en_dark_f100_08b_more_paused", "More while paused", "Resume, never\na second pause", None),
        ("776_en_night_f100_03v_urgent_low_viewing_only", "Client phone", "Viewing only: insulin and\ntargets on the main phone", None),
    ]),
}

QUALITIES = C.QUALITIES


def row(renders, frames, out_path, stamp_text):
    """One row of four phones, each captioned (the layout of calm_home_images.row_image)."""
    W, n = K.W_FULL, len(frames)
    pw = (W - 2 * K.PAD - (n - 1) * K.GAP) / n
    pitch = pw + K.GAP
    maxw = pitch - 24
    caps = [C.caption_lines(t, s, maxw, name) for name, t, s, _ in frames]
    _, ph = C.phone_size(int(pw))
    top = K.PAD
    cap_y = top + ph + 22
    H = cap_y + C.caption_height(max(len(c) for c in caps)) + 84
    img = K.stage(W, H)
    cx0 = W / 2 - pitch * (n - 1) / 2
    for i, (name, t, _, clock) in enumerate(frames):
        path = os.path.join(renders, name + ".png")
        if not os.path.isfile(path):
            raise SystemExit(f"{path}: render not found; run CalmShipRenderTest with -Pkusi.calmhome.renderDir")
        cx = cx0 + i * pitch
        dev = C.phone(path, ph, clock)
        K.place(img, dev, (cx - dev.width / 2, top))
        C.caption(img, cx, cap_y, t, caps[i])
    C.stamp(img, stamp_text)
    K.footnote(img, K.FOOT_CODE)
    K.save_webp(img, out_path, qualities=QUALITIES)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("renders")
    ap.add_argument("out", nargs="?", default=OUT_DEFAULT)
    ap.add_argument("--only", default="", help=",".join(IMAGES))
    ap.add_argument("--stamp", default="")
    a = ap.parse_args(argv)
    only = [x.strip().lower() for x in a.only.split(",") if x.strip()] or list(IMAGES)
    for key in only:
        if key not in IMAGES:
            raise SystemExit(f"--only: unknown image '{key}' ({', '.join(IMAGES)})")
    os.makedirs(a.out, exist_ok=True)
    for key in only:
        name, frames = IMAGES[key]
        row(a.renders, frames, os.path.join(a.out, name), a.stamp)


if __name__ == "__main__":
    main()
