"""Assembly step Z of the README showcase: the hero image (see docs/kusi/showcase/README.md).

    python3 -I docs/kusi/showcase/tools/z_hero.py [RENDERS] [OUT] [options]

The hero is Calm home in its four designs (Family, Halo, Glass, Orbit), lit, at the same synthetic moment, each
named with its line from the Design setting. It is drawn from the renders of CalmRedesignRenderTest by
calm_home_images.py together with the other Calm home images; this script is its `--only hero`. RENDERS, OUT and the
options are calm_home_images.py's (defaults: docs/kusi/calm-home/renders/redesign and docs/kusi/img), so
`--hero NAME` picks another frame. Writes hero.webp.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import calm_home_images  # noqa: E402

if __name__ == "__main__":
    calm_home_images.main(sys.argv[1:] + ["--only", "hero"])
